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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

class Sp404UsbMidiTrigger(
    private val context: Context,
    private val scope: CoroutineScope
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

    private val openLock = Any()
    private val sendLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val activeNoteJobs = ConcurrentHashMap<Int, Job>()

    fun triggerPad(padIndex: Int, bankIndex: Int, velocity: Int = 120) {
        if (padIndex !in 0..15 || bankIndex !in 0..9) return
        if (inputPort == null) {
            ensureConnected()
        }

        val channel = bankIndex and 0x0F
        val note = (36 + padIndex) and 0x7F
        val noteKey = (channel shl 8) or note
        val vel = velocity.coerceIn(1, 127)
        val noteOn = byteArrayOf((0x90 or channel).toByte(), note.toByte(), vel.toByte())
        val noteOff = byteArrayOf((0x80 or channel).toByte(), note.toByte(), 0x00)

        val prevJob: Job?
        val job: Job
        synchronized(activeNoteJobs) {
            prevJob = activeNoteJobs.remove(noteKey)
            prevJob?.cancel()
            job = scope.launch(Dispatchers.IO) {
                prevJob?.join()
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
                val ok = try {
                    synchronized(sendLock) {
                        if (inputPort !== activePort) return@synchronized
                        activePort.send(noteOn, 0, noteOn.size)
                        noteOnSent = true
                    }
                    delay(40)
                    synchronized(sendLock) {
                        if (inputPort === activePort) {
                            activePort.send(noteOff, 0, noteOff.size)
                        }
                    }
                    true
                } catch (c: CancellationException) {
                    // Send immediate NoteOff only if NoteOn was already sent; prevJob.join() serializes before next NoteOn.
                    if (noteOnSent) {
                        runCatching {
                            synchronized(sendLock) {
                                if (inputPort === activePort) {
                                    activePort.send(noteOff, 0, noteOff.size)
                                }
                            }
                        }
                    }
                    throw c
                } catch (_: Exception) {
                    false
                }

                if (!ok) {
                    close()
                    ensureConnected()
                }
            }
            activeNoteJobs[noteKey] = job
        }
    }

    fun ensureConnected() {
        val mgr = midiManager ?: return
        synchronized(openLock) {
            if (inputPort != null || isOpening) return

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
            val requestGen = openGeneration
            try {
                mgr.openDevice(
                    sp404Info,
                    { device ->
                        synchronized(openLock) {
                            isOpening = false
                            if (device == null) return@synchronized
                            if (requestGen != openGeneration) {
                                runCatching { device.close() }
                                return@synchronized
                            }
                            var port: MidiInputPort? = null
                            val inputCount = device.info?.inputPortCount ?: sp404Info.inputPortCount
                            for (pIdx in 0 until inputCount) {
                                port = device.openInputPort(pIdx)
                                if (port != null) break
                            }
                            if (port == null) {
                                runCatching { device.close() }
                            } else {
                                openDevice = device
                                inputPort = port
                            }
                        }
                    },
                    mainHandler
                )
            } catch (_: Throwable) {
                isOpening = false
            }
        }
    }

    fun close() {
        synchronized(activeNoteJobs) {
            activeNoteJobs.values.forEach { it.cancel() }
            activeNoteJobs.clear()
        }
        val p: MidiInputPort?
        val d: MidiDevice?
        synchronized(openLock) {
            openGeneration++
            p = inputPort
            d = openDevice
            inputPort = null
            openDevice = null
            isOpening = false
        }
        synchronized(sendLock) {
            runCatching { p?.close() }
            runCatching { d?.close() }
        }
    }
}
