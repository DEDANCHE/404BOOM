package com.dedanche.sp404companion.core.usb

import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.dedanche.sp404companion.core.audio.GrooveTempo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

enum class UsbMidiLiveTarget(val label: String, val bankIndex: Int?) {
    OFF("OFF", null),
    BANK_A("BANK A (CH 1)", 0),
    BANK_B("BANK B (CH 2)", 1),
    BANK_C("BANK C (CH 3)", 2),
    BANK_D("BANK D (CH 4)", 3),
    BANK_E("BANK E (CH 5)", 4),
    BANK_F("BANK F (CH 6)", 5),
    BANK_G("BANK G (CH 7)", 6),
    BANK_H("BANK H (CH 8)", 7),
    BANK_I("BANK I (CH 9)", 8),
    BANK_J("BANK J (CH 10)", 9)
}

enum class Sp404FxBus(val label: String, val shortLabel: String, val midiChannel0: Int) {
    BUS_1("BUS 1 (CH 1)", "BUS1", 0),
    BUS_2("BUS 2 (CH 2)", "BUS2", 1),
    BUS_3("BUS 3 (CH 3)", "BUS3", 2),
    BUS_4("BUS 4 (CH 4)", "BUS4", 3),
    INPUT_FX("INPUT FX (CH 5)", "INFX", 4)
}

class Sp404UsbMidiTrigger(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onCcFailure: (String) -> Unit = {}
) {
    private val midiManager: MidiManager? =
        if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_MIDI)) {
            context.getSystemService(Context.MIDI_SERVICE) as? MidiManager
        } else {
            null
        }

    @Volatile
    private var openDevice: MidiDevice? = null

    @Volatile
    private var inputPort: MidiInputPort? = null

    @Volatile
    private var isOpening = false
    private var openGeneration = 0L
    private var portOpening: CompletableDeferred<Unit>? = null

    private val openLock = Any()
    private val sendLock = Any()
    private val soundingNotes = mutableSetOf<Int>()
    private val stopMessage = byteArrayOf(0xFC.toByte())
    private var clockStarted = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val activeNoteJobs = ConcurrentHashMap<Int, Job>()

    @Volatile
    private var midiClockJob: Job? = null
    private val clockSession = Mutex()

    @Volatile
    private var clockBpm: Int = 120

    private data class QueuedCc(val generation: Long, val bytes: ByteArray)

    @Volatile
    private var ccGeneration = 0L
    @Volatile
    private var closed = false
    private val ccQueue = Channel<QueuedCc>(Channel.UNLIMITED)

    init {
        scope.launch(Dispatchers.IO) {
            for (message in ccQueue) sendQueuedCc(message)
        }.invokeOnCompletion { ccQueue.cancel() }
    }

    private suspend fun sendQueuedCc(message: QueuedCc) {
        if (closed) return
        val (connected, opening) = synchronized(openLock) {
            if (closed || message.generation != ccGeneration) return
            if (inputPort == null) ensureConnected()
            inputPort to portOpening
        }
        if (connected == null && opening != null) {
            val opened = withTimeoutOrNull(2_000L) {
                opening.await()
                true
            } == true
            if (!opened) {
                val timedOut = synchronized(openLock) {
                    if (message.generation != ccGeneration) return
                    if (portOpening === opening && inputPort == null) {
                        resetPort()
                        true
                    } else false
                }
                if (timedOut) {
                    reportCcFailure(message, "PORT OPEN TIMED OUT")
                    return
                }
            }
        }
        val activePort = connected ?: inputPort ?: run {
            reportCcFailure(message, "PORT UNAVAILABLE")
            return
        }
        val ok = try {
            synchronized(sendLock) {
                if (message.generation != ccGeneration || inputPort !== activePort) return
                activePort.send(message.bytes, 0, message.bytes.size)
            }
            true
        } catch (_: Exception) {
            false
        }
        if (!ok) {
            reportCcFailure(message, "SEND FAILED")
            resetPort(activePort, reconnect = true)
        }
    }

    private fun reportCcFailure(message: QueuedCc, reason: String) {
        val shouldReport = synchronized(sendLock) { message.generation == ccGeneration }
        if (shouldReport) onCcFailure(reason)
    }

    fun sendCc(channel0Based: Int, ccNumber: Int, value: Int) {
        if (closed) return
        val ch = channel0Based.coerceIn(0, 15)
        val cc = ccNumber.coerceIn(0, 127)
        val v = value.coerceIn(0, 127)
        ccQueue.trySend(QueuedCc(ccGeneration, byteArrayOf((0xB0 or ch).toByte(), cc.toByte(), v.toByte())))
    }

    fun setBusFxEnabled(bus: Sp404FxBus, enabled: Boolean) {
        sendCc(bus.midiChannel0, 19, if (enabled) 127 else 0)
    }

    fun setBusFxType(bus: Sp404FxBus, fxNumber: Int) {
        sendCc(bus.midiChannel0, 83, fxNumber.coerceIn(0, 127))
    }

    fun setBusFxParam(bus: Sp404FxBus, paramIndex1To6: Int, value: Int) {
        val cc = when (paramIndex1To6) {
            1 -> 16
            2 -> 17
            3 -> 18
            4 -> 80
            5 -> 81
            else -> 82
        }
        sendCc(bus.midiChannel0, cc, value)
    }

    fun setBankVolume(bankIndex: Int, level0To127: Int) {
        if (bankIndex !in 0..9) return
        sendCc(bankIndex, 7, level0To127)
    }

    /** Sends a Chromatic Mode trigger on SP-404MKII MIDI Channel 16 (zero-based 15). */
    fun triggerChromatic(note: Int, velocity: Int = 120) {
        val clampedNote = note.coerceIn(24, 96)
        val vel = velocity.coerceIn(1, 127)
        val ch = 15
        val noteKey = (ch shl 8) or clampedNote
        triggerNoteOnChannel(channel = ch, note = clampedNote, velocity = vel, noteKey = noteKey, gateMs = 140L)
    }

    @Synchronized
    fun startMidiClock(bpm: Int) {
        if (closed) return
        clockBpm = GrooveTempo.clamp(bpm)
        if (midiClockJob?.isActive == true) return
        if (inputPort == null) ensureConnected()
        midiClockJob = scope.launch(Dispatchers.IO) {
            clockSession.withLock {
                var port = inputPort
                if (port == null) {
                    for (attempt in 0 until 12) {
                        delay(25)
                        port = inputPort
                        if (port != null || !isOpening) break
                    }
                }
                val startMsg = byteArrayOf(0xFA.toByte())
                val clockMsg = byteArrayOf(0xF8.toByte())
                var startedPort: MidiInputPort? = null
                var nextTickNs = System.nanoTime()
                try {
                    while (isActive) {
                        val activePort = inputPort
                        if (activePort != null) {
                            val sent = runCatching {
                                synchronized(sendLock) {
                                    if (inputPort === activePort) {
                                        if (startedPort !== activePort) {
                                            clockStarted = true
                                            activePort.send(startMsg, 0, 1)
                                            startedPort = activePort
                                        }
                                        activePort.send(clockMsg, 0, 1)
                                    }
                                }
                            }.isSuccess
                            if (!sent) {
                                startedPort = null
                                resetPort(activePort, reconnect = true)
                            }
                        }
                        val curBpm = GrooveTempo.clamp(clockBpm)
                        val intervalNs = 60_000_000_000L / (curBpm * 24L)
                        nextTickNs += intervalNs
                        val remainingNs = nextTickNs - System.nanoTime()
                        if (remainingNs > 1_200_000L) {
                            delay(remainingNs / 1_000_000L)
                        } else if (remainingNs < -intervalNs * 4L) {
                            // Reset phase if thread stalled to prevent burst catch-up
                            nextTickNs = System.nanoTime()
                        } else {
                            delay(1L)
                        }
                    }
                } finally {
                    val activePort = inputPort
                    if (activePort != null) {
                        runCatching {
                            synchronized(sendLock) {
                                if (inputPort === activePort && startedPort === activePort && clockStarted) {
                                    activePort.send(stopMessage, 0, stopMessage.size)
                                    clockStarted = false
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun updateMidiClockBpm(bpm: Int) {
        clockBpm = GrooveTempo.clamp(bpm)
    }

    @Synchronized
    fun stopMidiClock() {
        midiClockJob?.cancel()
        midiClockJob = null
    }

    fun triggerPad(padIndex: Int, bankIndex: Int, velocity: Int = 120, presentationNs: Long = 0L) {
        if (padIndex !in 0..15 || bankIndex !in 0..9) return
        val channel = bankIndex and 0x0F
        val note = (36 + padIndex) and 0x7F
        val noteKey = (channel shl 8) or note
        triggerNoteOnChannel(channel, note, velocity.coerceIn(1, 127), noteKey, gateMs = 40L, presentationNs = presentationNs)
    }

    private fun triggerNoteOnChannel(
        channel: Int,
        note: Int,
        velocity: Int,
        noteKey: Int,
        gateMs: Long,
        presentationNs: Long = 0L
    ) {
        if (closed) return
        if (inputPort == null) {
            ensureConnected()
        }

        val noteOn = byteArrayOf((0x90 or channel).toByte(), note.toByte(), velocity.toByte())

        val prevJob: Job?
        val job: Job
        synchronized(activeNoteJobs) {
            if (closed) return
            prevJob = activeNoteJobs.remove(noteKey)
            prevJob?.cancel()
            job = scope.launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
                withContext(NonCancellable) { prevJob?.join() }
                ensureActive()
                kotlinx.coroutines.yield()
                var port = inputPort
                if (port == null) {
                    // Allow a brief window for async MidiManager.openDevice completion so the first hit isn't dropped
                    for (attempt in 0 until 10) {
                        delay(25)
                        port = inputPort
                        if (port != null || !isOpening) break
                    }
                }
                val activePort = port ?: return@launch

                var noteOnSent = false
                var noteOnTimestamp = 0L
                val ok = try {
                    synchronized(sendLock) {
                        if (inputPort !== activePort) return@synchronized
                        val now = System.nanoTime()
                        noteOnTimestamp = if (presentationNs in now..(now + 100_000_000L)) presentationNs else 0L
                        soundingNotes.add(noteKey)
                        activePort.send(noteOn, 0, noteOn.size, noteOnTimestamp)
                        noteOnSent = true
                    }
                    delay(gateMs + ((noteOnTimestamp - System.nanoTime()).coerceAtLeast(0L) + 999_999) / 1_000_000)
                    synchronized(sendLock) {
                        if (inputPort === activePort) {
                            sendNoteOff(activePort, noteKey)
                        }
                    }
                    true
                } catch (c: CancellationException) {
                    // Send immediate NoteOff only if NoteOn was already sent; prevJob.join() serializes before next NoteOn.
                    if (noteOnSent) {
                        withContext(NonCancellable) {
                            // A queued NoteOn cannot be recalled. Release it before another hit of this note.
                            val remaining = noteOnTimestamp - System.nanoTime()
                            if (remaining > 0) delay((remaining + 999_999) / 1_000_000)
                            runCatching {
                                synchronized(sendLock) {
                                    if (inputPort === activePort) {
                                        sendNoteOff(activePort, noteKey)
                                    }
                                }
                            }
                        }
                    }
                    throw c
                } catch (_: Exception) {
                    false
                }

                if (!ok) resetPort(activePort, reconnect = true)
            }
            activeNoteJobs[noteKey] = job
            job.invokeOnCompletion { activeNoteJobs.remove(noteKey, job) }
        }
    }

    fun ensureConnected() {
        if (closed) return
        val mgr = midiManager ?: return
        synchronized(openLock) {
            if (closed || inputPort != null || isOpening) return

            val devices: Collection<MidiDeviceInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Only request byte-stream MIDI 1.0 transports to match 3-byte NoteOn/NoteOff packets
                mgr.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
            } else {
                @Suppress("DEPRECATION")
                mgr.devices.toList()
            }

            val sp404Info = devices.firstOrNull { info ->
                info.inputPortCount > 0 && run {
                    val props = info.properties
                    val name = props.getString(MidiDeviceInfo.PROPERTY_NAME).orEmpty()
                    val product = props.getString(MidiDeviceInfo.PROPERTY_PRODUCT).orEmpty()
                    val mfg = props.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER).orEmpty()
                    name.contains("SP-404", ignoreCase = true) ||
                        product.contains("SP-404", ignoreCase = true) ||
                        (mfg.contains("Roland", ignoreCase = true) && product.contains("404", ignoreCase = true))
                }
            } ?: return

            isOpening = true
            val completion = CompletableDeferred<Unit>()
            portOpening = completion
            val requestGen = openGeneration
            try {
                mgr.openDevice(
                    sp404Info,
                    { device ->
                        val activeRequest = synchronized(openLock) { !closed && requestGen == openGeneration }
                        val port = if (activeRequest && device != null) {
                            runCatching {
                                val inputCount = device.info?.inputPortCount ?: sp404Info.inputPortCount
                                (0 until inputCount).firstNotNullOfOrNull { index ->
                                    runCatching { device.openInputPort(index) }.getOrNull()
                                }
                            }.getOrNull()
                        } else null
                        val published = synchronized(openLock) {
                            if (closed || requestGen != openGeneration) false else {
                                if (device != null && port != null) {
                                    openDevice = device
                                    inputPort = port
                                }
                                isOpening = false
                                portOpening = null
                                completion.complete(Unit)
                                port != null
                            }
                        }
                        if (!published) {
                            runCatching { port?.close() }
                            runCatching { device?.close() }
                        }
                    },
                    mainHandler
                )
            } catch (_: Throwable) {
                isOpening = false
                portOpening = null
                completion.complete(Unit)
            }
        }
    }

    // Caller holds sendLock.
    private fun sendNoteOff(port: MidiInputPort, noteKey: Int) {
        if (noteKey !in soundingNotes) return
        val message = byteArrayOf((0x80 or (noteKey shr 8)).toByte(), (noteKey and 0x7F).toByte(), 0)
        port.send(message, 0, message.size)
        soundingNotes.remove(noteKey)
    }

    private fun resetPort(expectedPort: MidiInputPort? = null, reconnect: Boolean = false) {
        synchronized(openLock) {
            if (expectedPort != null && inputPort !== expectedPort) return
            openGeneration++
            synchronized(sendLock) {
                ccGeneration++
                portOpening?.complete(Unit)
                portOpening = null
                val port = inputPort
                if (port != null) {
                    if (clockStarted) runCatching { port.send(stopMessage, 0, stopMessage.size) }
                    for (noteKey in soundingNotes.toList()) runCatching { sendNoteOff(port, noteKey) }
                }
                clockStarted = false
                soundingNotes.clear()
                inputPort = null
                runCatching { port?.close() }
                runCatching { openDevice?.close() }
                openDevice = null
                isOpening = false
            }
            if (reconnect) ensureConnected()
        }
    }

    /** Disconnects active USB MIDI port/clock without permanently shutting down this trigger instance. */
    @Synchronized
    fun disconnect() {
        stopMidiClock()
        synchronized(activeNoteJobs) {
            activeNoteJobs.values.forEach { it.cancel() }
            activeNoteJobs.clear()
        }
        resetPort()
    }

    /** Permanently closes this trigger instance when the owning ViewModel is cleared. */
    @Synchronized
    fun close() {
        closed = true
        disconnect()
        ccQueue.close()
    }
}
