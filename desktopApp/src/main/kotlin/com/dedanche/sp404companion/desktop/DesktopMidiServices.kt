package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.audio.AudioPlatformBridge
import com.dedanche.sp404companion.core.audio.DecodedAudio
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.NativeAudio
import com.dedanche.sp404companion.core.audio.PcmResampler
import com.dedanche.sp404companion.core.audio.PreviewAudioRouting
import com.dedanche.sp404companion.core.audio.WavFileDecoder
import com.dedanche.sp404companion.core.audio.generateWaveformPeaks
import com.dedanche.sp404companion.core.seq.PerformanceMidiInputBackend
import com.dedanche.sp404companion.core.seq.PerformanceMidiInputParser
import com.dedanche.sp404companion.core.storage.AudioDecoderBackend
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.storage.JvmAtomicFile
import com.dedanche.sp404companion.core.storage.KeyValueStore
import com.dedanche.sp404companion.core.storage.PcmStorageIo
import com.dedanche.sp404companion.core.storage.PlatformDocumentSink
import com.dedanche.sp404companion.core.storage.PlatformDocumentSource
import com.dedanche.sp404companion.core.storage.PlatformFolderDestination
import com.dedanche.sp404companion.core.storage.PlatformFolderSource
import com.dedanche.sp404companion.core.storage.PlatformPaths
import com.dedanche.sp404companion.core.storage.PlatformZipDestination
import com.dedanche.sp404companion.core.storage.PulledSmpBank
import com.dedanche.sp404companion.core.storage.Sp404MidiBackend
import com.dedanche.sp404companion.core.storage.Sp404UsbBackend
import com.dedanche.sp404companion.core.storage.UsbPowerBackend
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.Sp404FxBus
import com.dedanche.sp404companion.core.usb.Sp404LocalZipBuilder
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.core.trxs.KitData
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.trxs.TrXsAudioBackend
import com.dedanche.sp404companion.core.trxs.TrXsMidiBackend
import com.dedanche.sp404companion.core.trxs.TrXsMidiDevice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Properties
import java.util.Locale
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.sound.midi.MidiDevice
import javax.sound.midi.MidiMessage
import javax.sound.midi.MidiSystem
import javax.sound.midi.Receiver
import javax.sound.midi.Sequencer
import javax.sound.midi.ShortMessage
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.UnsupportedAudioFileException
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh


// A duplex port may return the same MidiDevice for input and output.
private object DesktopMidiDevices {
    private data class Use(var count: Int, var owned: Boolean)
    private val users = java.util.IdentityHashMap<MidiDevice, Use>()

    @Synchronized fun acquire(device: MidiDevice) {
        val use = users[device] ?: Use(0, false)
        if (!device.isOpen) {
            device.open()
            use.owned = true
        }
        use.count++
        users[device] = use
    }

    @Synchronized fun release(device: MidiDevice) {
        val use = users[device] ?: return
        if (--use.count == 0) {
            users.remove(device)
            if (use.owned) runCatching { device.close() }
        }
    }
}

class JvmMidiService {
    data class MidiPort(val name: String, val vendor: String, val info: MidiDevice.Info)

    fun listOutputPorts(): List<MidiPort> =
        MidiSystem.getMidiDeviceInfo().mapNotNull { info ->
            runCatching {
                val dev = MidiSystem.getMidiDevice(info)
                if (dev !is Sequencer && dev.maxReceivers != 0) MidiPort(info.name ?: "MIDI Out", info.vendor ?: "", info) else null
            }.getOrNull()
        }

    fun sendNoteOn(port: MidiPort, channel: Int, note: Int, velocity: Int): Boolean =
        runCatching {
            val dev = MidiSystem.getMidiDevice(port.info)
            DesktopMidiDevices.acquire(dev)
            try {
                val msg = ShortMessage(ShortMessage.NOTE_ON, channel.coerceIn(0, 15), note.coerceIn(0, 127), velocity.coerceIn(1, 127))
                dev.receiver.use { it.send(msg, -1L) }
                true
            } finally {
                DesktopMidiDevices.release(dev)
            }
        }.getOrDefault(false)
}

internal class DesktopPerformanceMidiReceiver(
    onPerformance: (Int, Int, Int) -> Unit
) : Receiver {
    private val parser = PerformanceMidiInputParser(onPerformance)
    @Volatile private var closed = false

    @Synchronized
    override fun send(message: MidiMessage, timeStamp: Long) {
        if (closed) return
        val bytes = message.message
        parser.feed(bytes, 0, bytes.size)
    }

    @Synchronized
    override fun close() { closed = true }
}

class JvmPerformanceMidiInputBackend(
    private val onPerformance: (Int, Int, Int) -> Unit
) : PerformanceMidiInputBackend {
    private val _connectedDevices = MutableStateFlow<List<String>>(emptyList())
    override val connectedDevices: StateFlow<List<String>> = _connectedDevices.asStateFlow()
    private val inputs = mutableListOf<() -> Unit>()
    private var closed = false

    @Synchronized
    override fun start() {
        if (closed) return
        stopInputs()
        val names = mutableListOf<String>()
        for (info in MidiSystem.getMidiDeviceInfo()) {
            runCatching {
                val dev = MidiSystem.getMidiDevice(info)
                if (dev is Sequencer || dev.maxTransmitters == 0) return@runCatching
                val receiver = DesktopPerformanceMidiReceiver(onPerformance)
                DesktopMidiDevices.acquire(dev)
                var transmitter: javax.sound.midi.Transmitter? = null
                val cleanup = {
                    receiver.close()
                    runCatching { transmitter?.close() }
                    DesktopMidiDevices.release(dev)
                    Unit
                }
                try {
                    transmitter = dev.transmitter
                    transmitter.receiver = receiver
                    inputs += cleanup
                    names += (info.name ?: "MIDI In")
                } catch (failure: Exception) {
                    cleanup()
                    throw failure
                }
            }
        }
        _connectedDevices.value = names
    }

    private fun stopInputs() {
        inputs.forEach { it() }
        inputs.clear()
        _connectedDevices.value = emptyList()
    }

    @Synchronized
    override fun close() {
        closed = true
        stopInputs()
    }
}

class JvmSp404MidiBackend(
    private val midiService: JvmMidiService = JvmMidiService(),
    private val prefs: KeyValueStore? = null
) : Sp404MidiBackend {
    @Volatile
    private var selectedPort: JvmMidiService.MidiPort? = null
    @Volatile
    private var preferredPortName: String? = (prefs?.all()?.get("midi_out_port") as? String)?.takeIf { it.isNotBlank() }
    private val deviceLock = Any()
    private var openDevice: MidiDevice? = null
    private var openReceiver: Receiver? = null
    private val clockExecutor = ScheduledThreadPoolExecutor(1) { r ->
        Thread(r, "404BOOM-MidiNotes").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
        }
    }.apply { removeOnCancelPolicy = true }

    // The device lock also protects queued note transitions and port changes.
    private var transportGeneration = 0L
    private fun drainLocked() {
        transportGeneration++
        noteOffTasks.values.forEach { it.cancel(false) }
        noteOffTasks.clear()
        openReceiver?.let { receiver ->
            for (key in activeNotes) runCatching {
                receiver.send(ShortMessage(ShortMessage.NOTE_OFF, key ushr 8, key and 127, 0), -1L)
            }
        }
        activeNotes.clear()
    }

    private fun closeDeviceLocked() {
        drainLocked()
        runCatching { openReceiver?.close() }
        openReceiver = null
        openDevice?.let(DesktopMidiDevices::release)
        openDevice = null
    }

    private fun openPortLocked(port: JvmMidiService.MidiPort): Receiver? {
        closeDeviceLocked()
        return runCatching {
            val dev = MidiSystem.getMidiDevice(port.info)
            DesktopMidiDevices.acquire(dev)
            openDevice = dev
            val receiver = dev.receiver
            openReceiver = receiver
            receiver
        }.getOrElse {
            closeDeviceLocked()
            null
        }
    }

    override fun ensureConnected() {
        val ports = midiService.listOutputPorts()
        val preferred = preferredPortName
        val chosen = if (preferred != null) {
            ports.firstOrNull { it.name == preferred }
        } else {
            ports.firstOrNull {
                it.name.contains("SP-404", ignoreCase = true) ||
                    it.name.contains("Roland", ignoreCase = true)
            } ?: ports.firstOrNull()
        }
        synchronized(deviceLock) {
            if (closed) return
            selectedPort = chosen
            if (chosen == null) {
                closeDeviceLocked()
            } else if (openDevice?.deviceInfo != chosen.info || openDevice?.isOpen != true || openReceiver == null) {
                openPortLocked(chosen)
            }
        }
    }

    override fun listOutputPorts(): List<String> = midiService.listOutputPorts().map { it.name }.distinct()

    override fun selectedOutputPortName(): String? = preferredPortName

    override fun selectOutputPort(portName: String?) {
        preferredPortName = portName?.takeIf { it.isNotBlank() }
        prefs?.commit(mapOf("midi_out_port" to preferredPortName))
        ensureConnected()
    }

    @Volatile private var closed = false
    private val activeNotes = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()

    override fun disconnect() {
        synchronized(deviceLock) {
            closeDeviceLocked()
            selectedPort = null
        }
    }

    private fun sendShortMessage(msg: ShortMessage) {
        if (closed) return
        if (selectedPort == null) ensureConnected()
        synchronized(deviceLock) {
            if (closed) return
            val port = selectedPort ?: return
            val receiver = openReceiver?.takeIf { openDevice?.isOpen == true }
                ?: openPortLocked(port)
                ?: return
            runCatching {
                receiver.send(msg, -1L)
            }.onFailure {
                closeDeviceLocked()
            }
        }
    }

    override fun sendCc(channel0Based: Int, ccNumber: Int, value: Int) {
        sendShortMessage(
            ShortMessage(
                ShortMessage.CONTROL_CHANGE,
                channel0Based.coerceIn(0, 15),
                ccNumber.coerceIn(0, 127),
                value.coerceIn(0, 127)
            )
        )
    }

    override fun setBusFxEnabled(bus: Sp404FxBus, enabled: Boolean) {
        sendCc(bus.midiChannel0, 19, if (enabled) 127 else 0)
    }

    override fun setBusFxParam(bus: Sp404FxBus, paramIndex1To6: Int, value: Int) {
        val cc = when (paramIndex1To6) {
            1 -> 16; 2 -> 17; 3 -> 18; 4 -> 80; 5 -> 81; 6 -> 82; else -> return
        }
        sendCc(bus.midiChannel0, cc, value)
    }

    override fun setBankVolume(bankIndex: Int, level0To127: Int) {
        if (bankIndex !in 0..9) return
        sendCc(bankIndex, 7, level0To127)
    }

    private val noteOffTasks = java.util.concurrent.ConcurrentHashMap<Int, java.util.concurrent.ScheduledFuture<*>>()

    private fun sendNoteWithAutoOff(channel: Int, note: Int, velocity: Int, durationMs: Long = 120L) {
        if (closed) return
        if (synchronized(deviceLock) { selectedPort == null && !closed }) ensureConnected()
        val key = (channel shl 8) or note
        synchronized(deviceLock) {
            if (closed) return
            val port = selectedPort ?: return
            if (openReceiver == null || openDevice?.isOpen != true) openPortLocked(port) ?: return
            noteOffTasks.remove(key)?.cancel(false)
            if (activeNotes.remove(key)) {
                sendShortMessage(ShortMessage(ShortMessage.NOTE_OFF, channel, note, 0))
            }
            activeNotes.add(key)
            sendShortMessage(ShortMessage(ShortMessage.NOTE_ON, channel, note, velocity))
            val futureRef = java.util.concurrent.atomic.AtomicReference<java.util.concurrent.ScheduledFuture<*>?>()
            val future = runCatching {
                clockExecutor.schedule({
                    synchronized(deviceLock) {
                        val f = futureRef.get()
                        if (f != null && !noteOffTasks.remove(key, f)) return@schedule
                        if (activeNotes.remove(key)) {
                            sendShortMessage(ShortMessage(ShortMessage.NOTE_OFF, channel, note, 0))
                        }
                    }
                }, durationMs, java.util.concurrent.TimeUnit.MILLISECONDS)
            }.getOrNull() ?: return
            futureRef.set(future)
            noteOffTasks[key] = future
        }
    }

    override fun triggerChromatic(note: Int, velocity: Int) {
        sendNoteWithAutoOff(15, note.coerceIn(24, 96), velocity.coerceIn(1, 127))
    }

    override fun triggerPad(padIndex: Int, bankIndex: Int, velocity: Int, presentationNs: Long) {
        val channel = bankIndex.coerceIn(0, 9)
        val note = 36 + padIndex.coerceIn(0, 15)
        val strength = velocity.coerceIn(1, 127)
        if (synchronized(deviceLock) { selectedPort == null && !closed }) ensureConnected()
        synchronized(deviceLock) {
            if (closed) return
            if (selectedPort == null) return
            val delayNs = presentationNs - System.nanoTime()
            if (presentationNs <= 0L || delayNs !in 1L..100_000_000L) {
                sendNoteWithAutoOff(channel, note, strength)
            } else {
                val generation = transportGeneration
                clockExecutor.schedule({
                    synchronized(deviceLock) {
                        if (!closed && generation == transportGeneration) sendNoteWithAutoOff(channel, note, strength)
                    }
                }, delayNs, TimeUnit.NANOSECONDS)
            }
        }
    }

    override fun close() {
        synchronized(deviceLock) {
            if (closed) return
            disconnect()
            closed = true
        }
        clockExecutor.shutdownNow()
    }
}

class JvmTrXsMidiBackend : TrXsMidiBackend {
    override fun listMidiDevices(): List<TrXsMidiDevice> = emptyList()

    override fun uploadKitToHardware(
        device: TrXsMidiDevice, sourceKit: KitData, targetSlot: Int, restartAfter: String?,
        progressCallback: (Float, String) -> Unit, completionCallback: (Boolean, String) -> Unit
    ) = completionCallback(false, "USE TR-XS SD KIT EXPORT ON DESKTOP")

    override fun requestHardwareKit(
        device: TrXsMidiDevice, machine: MachineType, targetSlot: Int,
        progressCallback: (Float, String) -> Unit, completionCallback: (Boolean, KitData?, String) -> Unit
    ) = completionCallback(false, null, "OPEN A .T8K OR .T6K KIT ON DESKTOP")
}

