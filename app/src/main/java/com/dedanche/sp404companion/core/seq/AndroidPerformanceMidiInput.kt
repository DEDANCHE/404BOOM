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

/** Listens to external Android MIDI input ports and forwards performance events to [onPerformance]. */
internal class AndroidPerformanceMidiInput(
    context: Context,
    private val onPerformance: (status: Int, key: Int, value: Int) -> Unit
) : PerformanceMidiInputBackend {
    private val midiManager: MidiManager? = context.applicationContext.getSystemService(MidiManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val openDevices = mutableMapOf<Int, OpenMidiDevice>()
    private val openingDeviceIds = mutableMapOf<Int, Any>()
    private var started = false
    private var closed = false
    private var callbackRegistered = false

    private val _connectedDevices = MutableStateFlow<List<String>>(emptyList())
    override val connectedDevices: StateFlow<List<String>> = _connectedDevices.asStateFlow()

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

    override fun start() {
        val manager = midiManager ?: return
        val needsRegister = synchronized(lock) {
            if (closed) return
            if (started) {
                false
            } else {
                started = true
                true
            }
        }
        if (!needsRegister) {
            enumerateDevices(manager)
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.registerDeviceCallback(
                    MidiManager.TRANSPORT_MIDI_BYTE_STREAM,
                    { runnable -> mainHandler.post(runnable) },
                    deviceCallback
                )
            } else {
                @Suppress("DEPRECATION")
                manager.registerDeviceCallback(deviceCallback, mainHandler)
            }
        } catch (t: Throwable) {
            synchronized(lock) { started = false }
            throw t
        }
        val stillStarted = synchronized(lock) {
            if (started && !closed) {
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
        enumerateDevices(manager)
    }

    private fun enumerateDevices(manager: MidiManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
                .forEach(::openDeviceIfInput)
        } else {
            @Suppress("DEPRECATION")
            manager.devices.forEach(::openDeviceIfInput)
        }
    }

    private fun openDeviceIfInput(info: MidiDeviceInfo) {
        val manager = midiManager ?: return
        if (info.outputPortCount <= 0) return
        val request = Any()
        synchronized(lock) {
            if (!started || info.id in openDevices || info.id in openingDeviceIds) return
            openingDeviceIds[info.id] = request
        }
        // A late callback must not consume a new request for the same device ID.
        fun finishRequest(): Boolean = synchronized(lock) {
            openingDeviceIds.remove(info.id, request)
        }
        val label = deviceLabel(info)
        val listener = MidiManager.OnDeviceOpenedListener { device ->
            if (device == null) {
                finishRequest()
                return@OnDeviceOpenedListener
            }
            if (synchronized(lock) { !started || openingDeviceIds[info.id] !== request }) {
                runCatching { device.close() }
                return@OnDeviceOpenedListener
            }
            val ports = mutableListOf<MidiOutputPort>()
            val receivers = mutableListOf<MidiReceiver>()
            try {
                for (portIndex in 0 until info.outputPortCount) {
                    val port = device.openOutputPort(portIndex) ?: continue
                    val parser = PerformanceMidiInputParser(onPerformance)
                    val receiver = object : MidiReceiver() {
                        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                            parser.feed(msg, offset, count)
                        }
                    }
                    ports += port
                    receivers += receiver
                    port.connect(receiver)
                }
            } catch (_: Throwable) {
                finishRequest()
                closePortsAndDevice(device, ports, receivers)
                return@OnDeviceOpenedListener
            }
            if (ports.isEmpty()) {
                finishRequest()
                runCatching { device.close() }
                return@OnDeviceOpenedListener
            }
            val shouldClose = synchronized(lock) {
                val stillOpening = openingDeviceIds.remove(info.id, request)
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
        }
        try {
            manager.openDevice(info, listener, mainHandler)
        } catch (_: RuntimeException) {
            finishRequest()
        }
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
            closed = true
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
