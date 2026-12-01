package com.dedanche.sp404companion.core.seq

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.Closeable

/** Pure MIDI byte-stream parser mapping SP-404MKII channel/note events (ch 1..10, notes 36..51) to pads. */
internal class SeqMidiInputParser(
    private val onNoteOn: (address: SeqAddress, velocity: Int, timestampNs: Long) -> Unit
) {
    private var runningStatus = 0
    private var inSysEx = false
    private var expectedDataBytes = 0
    private var data1 = -1

    fun feed(data: ByteArray, offset: Int, count: Int, timestampNs: Long) {
        if (offset < 0 || count <= 0 || offset >= data.size) return
        val end = offset + minOf(count, data.size - offset)
        for (i in offset until end) {
            val b = data[i].toInt() and 0xFF
            if (b >= 0xF8) {
                // System Real-Time messages can appear anywhere without affecting running status.
                continue
            }
            if ((b and 0x80) != 0) {
                if (b == 0xF0) {
                    inSysEx = true
                    runningStatus = 0
                    expectedDataBytes = 0
                    data1 = -1
                    continue
                }
                if (b == 0xF7) {
                    inSysEx = false
                    runningStatus = 0
                    expectedDataBytes = 0
                    data1 = -1
                    continue
                }
                inSysEx = false
                if (b >= 0xF1) {
                    // System Common messages clear running status.
                    runningStatus = 0
                    expectedDataBytes = when (b) {
                        0xF2 -> 2
                        0xF1, 0xF3 -> 1
                        else -> 0
                    }
                    data1 = -1
                } else {
                    runningStatus = b
                    val kind = b and 0xF0
                    expectedDataBytes = if (kind == 0xC0 || kind == 0xD0) 1 else 2
                    data1 = -1
                }
                continue
            }

            if (inSysEx || expectedDataBytes == 0) continue

            if (expectedDataBytes == 1) {
                // 1-data-byte message (Program Change / Channel Pressure): consume and reset.
                data1 = -1
                continue
            }

            if (data1 < 0) {
                data1 = b
            } else {
                val note = data1
                val velocity = b
                data1 = -1
                if ((runningStatus and 0xF0) == 0x90 && velocity > 0) {
                    val channel = runningStatus and 0x0F
                    if (channel in 0 until SEQ_BANKS && note in 36 until 36 + SEQ_PADS) {
                        onNoteOn(SeqAddress(channel, note - 36), velocity.coerceIn(1, 127), timestampNs)
                    }
                }
            }
        }
    }
}

/** Listens to external Android MIDI input ports and forwards SP-404MKII pad hits to [onNoteOn]. */
internal class SeqMidiInput(
    context: Context,
    private val onNoteOn: (address: SeqAddress, velocity: Int, timestampNs: Long) -> Unit
) : Closeable {
    private val midiManager: MidiManager? = context.applicationContext.getSystemService(MidiManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val openDevices = mutableMapOf<Int, OpenMidiDevice>()
    private val openingDeviceIds = mutableSetOf<Int>()
    private var started = false
    private var callbackRegistered = false

    private val _connectedDevices = MutableStateFlow<List<String>>(emptyList())
    val connectedDevices: StateFlow<List<String>> = _connectedDevices.asStateFlow()

    private class OpenMidiDevice(
        val name: String,
        val device: MidiDevice,
        val ports: List<MidiOutputPort>,
        val receivers: List<MidiReceiver>
    )

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: MidiDeviceInfo) {
            openDeviceIfInput(device)
        }

        override fun onDeviceRemoved(device: MidiDeviceInfo) {
            closeDevice(device.id)
        }
    }

    fun start() {
        val manager = midiManager ?: return
        synchronized(lock) {
            if (started) return
            started = true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.registerDeviceCallback(
                MidiManager.TRANSPORT_MIDI_BYTE_STREAM,
                { runnable -> mainHandler.post(runnable) },
                deviceCallback
            )
            val stillStarted = synchronized(lock) {
                if (started) {
                    callbackRegistered = true
                    true
                } else {
                    false
                }
            }
            if (!stillStarted) {
                runCatching { manager.unregisterDeviceCallback(deviceCallback) }
                return
            }
            manager.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
                .forEach(::openDeviceIfInput)
        } else {
            @Suppress("DEPRECATION")
            manager.registerDeviceCallback(deviceCallback, mainHandler)
            val stillStarted = synchronized(lock) {
                if (started) {
                    callbackRegistered = true
                    true
                } else {
                    false
                }
            }
            if (!stillStarted) {
                runCatching { manager.unregisterDeviceCallback(deviceCallback) }
                return
            }
            @Suppress("DEPRECATION")
            manager.devices.forEach(::openDeviceIfInput)
        }
    }

    private fun openDeviceIfInput(info: MidiDeviceInfo) {
        val manager = midiManager ?: return
        if (info.outputPortCount <= 0) return
        synchronized(lock) {
            if (!started || openDevices.containsKey(info.id) || !openingDeviceIds.add(info.id)) return
        }
        val label = deviceLabel(info)
        manager.openDevice(info, { device ->
            if (device == null) {
                synchronized(lock) { openingDeviceIds.remove(info.id) }
                return@openDevice
            }
            val ports = mutableListOf<MidiOutputPort>()
            val receivers = mutableListOf<MidiReceiver>()
            try {
                for (portIndex in 0 until info.outputPortCount) {
                    val port = device.openOutputPort(portIndex) ?: continue
                    val parser = SeqMidiInputParser { address, velocity, timestampNs ->
                        onNoteOn(address, velocity, timestampNs)
                    }
                    val receiver = object : MidiReceiver() {
                        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                            val atNs = if (timestamp > 0L) timestamp else System.nanoTime()
                            parser.feed(msg, offset, count, atNs)
                        }
                    }
                    ports += port
                    receivers += receiver
                    port.connect(receiver)
                }
            } catch (_: Throwable) {
                synchronized(lock) { openingDeviceIds.remove(info.id) }
                closePortsAndDevice(device, ports, receivers)
                return@openDevice
            }
            if (ports.isEmpty()) {
                synchronized(lock) { openingDeviceIds.remove(info.id) }
                runCatching { device.close() }
                return@openDevice
            }
            val shouldClose = synchronized(lock) {
                val stillOpening = openingDeviceIds.remove(info.id)
                if (!started || !stillOpening || openDevices.containsKey(info.id)) {
                    true
                } else {
                    openDevices[info.id] = OpenMidiDevice(label, device, ports, receivers)
                    updateConnectedLocked()
                    false
                }
            }
            if (shouldClose) {
                closePortsAndDevice(device, ports, receivers)
            }
        }, mainHandler)
    }

    private fun closeDevice(id: Int) {
        val removed = synchronized(lock) {
            openingDeviceIds.remove(id)
            val entry = openDevices.remove(id)
            if (entry != null) updateConnectedLocked()
            entry
        } ?: return
        closePortsAndDevice(removed.device, removed.ports, removed.receivers)
    }

    private fun updateConnectedLocked() {
        _connectedDevices.value = openDevices.values.map { it.name }.sorted()
    }

    private fun closePortsAndDevice(
        device: MidiDevice,
        ports: List<MidiOutputPort>,
        receivers: List<MidiReceiver>
    ) {
        ports.forEachIndexed { index, port ->
            receivers.getOrNull(index)?.let { runCatching { port.disconnect(it) } }
            runCatching { port.close() }
        }
        runCatching { device.close() }
    }

    private fun deviceLabel(info: MidiDeviceInfo): String {
        val props = info.properties
        val product = props.getString(MidiDeviceInfo.PROPERTY_PRODUCT)?.trim().orEmpty()
        val name = props.getString(MidiDeviceInfo.PROPERTY_NAME)?.trim().orEmpty()
        return product.ifEmpty { name }.ifEmpty { "MIDI ${info.id}" }
    }

    override fun close() {
        val manager = midiManager ?: return
        val (toClose, shouldUnregister) = synchronized(lock) {
            if (!started) return
            started = false
            val unregister = callbackRegistered
            callbackRegistered = false
            openingDeviceIds.clear()
            val entries = openDevices.values.toList()
            openDevices.clear()
            _connectedDevices.value = emptyList()
            entries to unregister
        }
        if (shouldUnregister) {
            runCatching { manager.unregisterDeviceCallback(deviceCallback) }
        }
        toClose.forEach { closePortsAndDevice(it.device, it.ports, it.receivers) }
    }
}
