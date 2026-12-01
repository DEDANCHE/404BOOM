package com.dedanche.sp404companion.core.trxs

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class RolandUsbMidi(private val context: Context) {
    private val midiManager: MidiManager? = context.getSystemService(Context.MIDI_SERVICE) as? MidiManager

    companion object {
        const val MIDI_CLOCK = 0xF8
        const val MIDI_START = 0xFA
        const val MIDI_CONTINUE = 0xFB
        const val MIDI_STOP = 0xFC

        const val ROLAND_ID: Byte = 0x41
        const val DEFAULT_DEVICE_ID: Byte = 0x10
        const val CMD_RQ1: Byte = 0x11
        const val CMD_DT1: Byte = 0x12

        val MODEL_ID_TR8S = byteArrayOf(0x00, 0x00, 0x00, 0x45)
        val MODEL_ID_TR6S = byteArrayOf(0x00, 0x00, 0x00, 0x6D)

        val ACTIVE_KIT_BASE_ADDR = byteArrayOf(0x10, 0x54, 0x00, 0x00)

        data class VoiceMidiCc(
            val trackId: String,
            val name: String,
            val tuneCc: Int,
            val decayCc: Int,
            val levelCc: Int,
            val ctrlCc: Int,
            val defaultNote: Int,
            val noteName: String
        )

        data class MasterMidiCc(
            val name: String,
            val cc: Int,
            val description: String,
            val defaultValue: Int = 64
        )

        val TR6S_VOICE_CCS = listOf(
            VoiceMidiCc("BD", "Bass Drum", tuneCc = 20, decayCc = 23, levelCc = 24, ctrlCc = 96, defaultNote = 36, noteName = "C2"),
            VoiceMidiCc("SD", "Snare Drum", tuneCc = 25, decayCc = 28, levelCc = 29, ctrlCc = 97, defaultNote = 38, noteName = "D2"),
            VoiceMidiCc("LT", "Low Tom", tuneCc = 46, decayCc = 47, levelCc = 48, ctrlCc = 102, defaultNote = 43, noteName = "G2"),
            VoiceMidiCc("HC", "Hand Clap", tuneCc = 58, decayCc = 59, levelCc = 60, ctrlCc = 106, defaultNote = 39, noteName = "D#2"),
            VoiceMidiCc("CH", "Closed Hat", tuneCc = 61, decayCc = 62, levelCc = 63, ctrlCc = 107, defaultNote = 42, noteName = "F#2"),
            VoiceMidiCc("OH", "Open Hat", tuneCc = 80, decayCc = 81, levelCc = 82, ctrlCc = 108, defaultNote = 46, noteName = "A#2")
        )

        val TR8S_VOICE_CCS = listOf(
            VoiceMidiCc("BD", "Bass Drum", tuneCc = 20, decayCc = 23, levelCc = 24, ctrlCc = 96, defaultNote = 36, noteName = "C2"),
            VoiceMidiCc("SD", "Snare Drum", tuneCc = 25, decayCc = 28, levelCc = 29, ctrlCc = 97, defaultNote = 38, noteName = "D2"),
            VoiceMidiCc("LT", "Low Tom", tuneCc = 46, decayCc = 47, levelCc = 48, ctrlCc = 102, defaultNote = 43, noteName = "G2"),
            VoiceMidiCc("MT", "Mid Tom", tuneCc = 49, decayCc = 50, levelCc = 51, ctrlCc = 103, defaultNote = 47, noteName = "B2"),
            VoiceMidiCc("HT", "Hi Tom", tuneCc = 52, decayCc = 53, levelCc = 54, ctrlCc = 104, defaultNote = 50, noteName = "D3"),
            VoiceMidiCc("RS", "Rim Shot", tuneCc = 55, decayCc = 56, levelCc = 57, ctrlCc = 105, defaultNote = 37, noteName = "C#2"),
            VoiceMidiCc("HC", "Hand Clap", tuneCc = 58, decayCc = 59, levelCc = 60, ctrlCc = 106, defaultNote = 39, noteName = "D#2"),
            VoiceMidiCc("CH", "Closed Hat", tuneCc = 61, decayCc = 62, levelCc = 63, ctrlCc = 107, defaultNote = 42, noteName = "F#2"),
            VoiceMidiCc("OH", "Open Hat", tuneCc = 80, decayCc = 81, levelCc = 82, ctrlCc = 108, defaultNote = 46, noteName = "A#2"),
            VoiceMidiCc("CC", "Crash Cymbal", tuneCc = 83, decayCc = 84, levelCc = 85, ctrlCc = 109, defaultNote = 49, noteName = "C#3"),
            VoiceMidiCc("RC", "Ride Cymbal", tuneCc = 86, decayCc = 87, levelCc = 88, ctrlCc = 110, defaultNote = 51, noteName = "D#3")
        )

        val MASTER_FX_CCS = listOf(
            MasterMidiCc("Shuffle / Swing", 9, "Centered swing timing (0-127)", 64),
            MasterMidiCc("Master FX Param", 15, "Active Master FX parameter (0-127)", 64),
            MasterMidiCc("Delay Level", 16, "Global Delay return level (0-127)", 0),
            MasterMidiCc("Delay Time", 17, "Delay tap time (0-127)", 64),
            MasterMidiCc("Delay Feedback", 18, "Delay feedback amount (0-127)", 40),
            MasterMidiCc("Master FX Ctrl", 19, "Master FX Macro knob (0-127)", 64),
            MasterMidiCc("Reverb Level", 91, "Global Reverb send/return level (0-127)", 0)
        )

        private val UTILITY_BASE = intArrayOf(0x50, 0x00, 0x00, 0x00)
        private val PROGRESS_OFFSET = intArrayOf(0x01, 0x10)
        private const val CMD_PLAYING = 0x10
        private const val CMD_LOCK = 0x11
        private const val CMD_DISPLAY = 0x12
        private const val CMD_FREE_AREA = 0x21
        private const val CMD_FREE_TONE_COUNT = 0x22
        private const val CMD_FREE_TONE = 0x23
        private const val CMD_WRITE_KIT = 0x02
        private const val CMD_WRITE_TONE = 0x03
        private const val CMD_SEND_KIT = 0x50
        private const val CMD_SEND_TONE = 0x60
        private const val CMD_SEND_PCM_TONE = 0x70
        private const val CMD_SEND_SAMPLE = 0x72
        private const val CMD_GET_KIT = 0x51
        private const val MIN_USER_TONE = 624
        private const val MAX_USER_TONE = 1023
        private const val MAX_SAMPLE_ADDR = 0x03FFFFFF

        fun rolandChecksum(data: ByteArray): Byte {
            var sum = 0
            for (b in data) {
                sum += (b.toInt() and 0xFF)
            }
            return ((128 - (sum % 128)) and 0x7F).toByte()
        }

        /**
         * Pack 8-bit binary data into 7-bit MIDI bytes (each 7 bytes become 8 MIDI bytes),
         * where the header byte stores the MSBs of the following up-to-7 bytes in LSB-first order (bit j = byte j MSB).
         */
        fun pack7(raw: ByteArray): ByteArray {
            val out = ByteArrayOutputStream(raw.size + (raw.size + 6) / 7)
            var i = 0
            while (i < raw.size) {
                val chunkSize = (raw.size - i).coerceAtMost(7)
                var msb = 0
                for (j in 0 until chunkSize) {
                    val bit = (raw[i + j].toInt() ushr 7) and 1
                    msb = msb or (bit shl j)
                }
                out.write(msb and 0x7F)
                for (j in 0 until chunkSize) {
                    out.write(raw[i + j].toInt() and 0x7F)
                }
                i += chunkSize
            }
            return out.toByteArray()
        }

        fun unpack7(midiBytes: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            var i = 0
            while (i < midiBytes.size) {
                val head = midiBytes[i].toInt() and 0x7F
                val count = (midiBytes.size - (i + 1)).coerceAtMost(7)
                for (j in 0 until count) {
                    val b = midiBytes[i + 1 + j].toInt() and 0x7F
                    val msb = ((head ushr j) and 1) shl 7
                    out.write(b or msb)
                }
                i += 8
            }
            return out.toByteArray()
        }

        fun enc7(value: Int, numBytes: Int): ByteArray {
            val out = ByteArray(numBytes)
            for (i in 0 until numBytes) {
                out[i] = ((value ushr (7 * (numBytes - 1 - i))) and 0x7F).toByte()
            }
            return out
        }

        fun dec7(midiBytes: ByteArray): Int {
            var v = 0
            for (b in midiBytes) {
                v = (v shl 7) or (b.toInt() and 0x7F)
            }
            return v
        }

        fun addrOffset(baseAddr: IntArray, step: IntArray, count: Int = 1): ByteArray {
            val baseVal = dec7(ByteArray(baseAddr.size) { baseAddr[it].toByte() })
            val stepVal = dec7(ByteArray(step.size) { step[it].toByte() })
            return enc7(baseVal + stepVal * count, 4)
        }
    }

    data class ConnectedDevice(val info: MidiDeviceInfo, val name: String, val isRoland: Boolean)

    @Suppress("DEPRECATION")
    fun listMidiDevices(): List<ConnectedDevice> {
        val mm = midiManager ?: return emptyList()
        val rawDevices: Collection<MidiDeviceInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            mm.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
        } else {
            mm.devices.toList()
        }
        val list = mutableListOf<ConnectedDevice>()
        rawDevices.forEach { dev ->
            val name = dev.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "USB MIDI Device"
            val manufacturer = dev.properties.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER) ?: ""
            val isRoland = name.contains("TR-8S", ignoreCase = true) ||
                    name.contains("TR-6S", ignoreCase = true) ||
                    name.contains("Roland", ignoreCase = true) ||
                    manufacturer.contains("Roland", ignoreCase = true)
            list.add(ConnectedDevice(dev, name, isRoland))
        }
        return list
    }

    @Volatile private var activeMidiDevice: MidiDevice? = null
    @Volatile private var activeInputPort: MidiInputPort? = null
    @Volatile private var activeOutputPort: MidiOutputPort? = null
    private val liveSessionGeneration = AtomicInteger(0)
    private val transferInProgress = AtomicBoolean(false)
    @Volatile var activeConnectedDeviceInfo: ConnectedDevice? = null
        private set

    var onIncomingControlChange: ((channel: Int, cc: Int, value: Int) -> Unit)? = null
    var onPatternMotionCc: ((channel: Int, cc: Int, value: Int) -> Unit)? = null
    var onIncomingRealtime: ((statusByte: Int) -> Unit)? = null
    private val ccLastSentMs = java.util.concurrent.ConcurrentHashMap<Int, Long>()

    fun isLiveConnected(): Boolean = activeInputPort != null

    fun openLiveSession(device: ConnectedDevice, onComplete: (Boolean, String) -> Unit) {
        val mm = midiManager ?: run {
            onComplete(false, "MIDI Manager not available on this device")
            return
        }

        // Close any existing live session before opening the device again
        closeLiveSession()
        val gen = liveSessionGeneration.incrementAndGet()

        val handler = Handler(Looper.getMainLooper())
        mm.openDevice(device.info, { dev ->
            if (dev == null) {
                handler.post { onComplete(false, "Could not open USB MIDI device '${device.name}'") }
                return@openDevice
            }
            if (gen != liveSessionGeneration.get()) {
                try { dev.close() } catch (_: Exception) {}
                return@openDevice
            }
            try {
                val portInfo = device.info.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_INPUT }
                val portNumber = portInfo?.portNumber ?: 0
                val port = dev.openInputPort(portNumber)
                if (port == null) {
                    try { dev.close() } catch (_: Exception) {}
                    handler.post { onComplete(false, "Could not open MIDI input port on '${device.name}'") }
                    return@openDevice
                }
                val outPortInfo = device.info.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_OUTPUT }
                val outPort = outPortInfo?.let { dev.openOutputPort(it.portNumber) }
                outPort?.connect(object : MidiReceiver() {
                    override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                        var i = offset
                        val end = offset + count
                        while (i < end) {
                            val status = msg[i].toInt() and 0xFF
                            if (status == MIDI_CLOCK || status == MIDI_START || status == MIDI_CONTINUE || status == MIDI_STOP) {
                                handler.post { onIncomingRealtime?.invoke(status) }
                                i++
                            } else if (i + 2 < end && (status and 0xF0) == 0xB0) {
                                val ch = status and 0x0F
                                val cc = msg[i + 1].toInt() and 0x7F
                                val val7 = msg[i + 2].toInt() and 0x7F
                                handler.post {
                                    onIncomingControlChange?.invoke(ch, cc, val7)
                                    onPatternMotionCc?.invoke(ch, cc, val7)
                                }
                                i += 3
                            } else {
                                i++
                            }
                        }
                    }
                })
                if (gen != liveSessionGeneration.get()) {
                    try { outPort?.close() } catch (_: Exception) {}
                    try { port.close() } catch (_: Exception) {}
                    try { dev.close() } catch (_: Exception) {}
                    return@openDevice
                }
                activeMidiDevice = dev
                activeInputPort = port
                activeOutputPort = outPort
                activeConnectedDeviceInfo = device
                val bidir = if (outPort != null) " (Bidirectional)" else ""
                handler.post { onComplete(true, "Connected to ${device.name}$bidir") }
            } catch (e: Exception) {
                try { dev.close() } catch (_: Exception) {}
                handler.post { onComplete(false, "Connection error: ${e.message}") }
            }
        }, handler)
    }

    fun closeLiveSession() {
        liveSessionGeneration.incrementAndGet()
        try { activeOutputPort?.close() } catch (_: Exception) {}
        try { activeInputPort?.close() } catch (_: Exception) {}
        try { activeMidiDevice?.close() } catch (_: Exception) {}
        activeOutputPort = null
        activeInputPort = null
        activeMidiDevice = null
        activeConnectedDeviceInfo = null
        ccLastSentMs.clear()
    }

    fun sendControlChangeThrottled(channel: Int, cc: Int, value: Int, minIntervalMs: Long = 25L): Boolean {
        val key = ((channel and 0x0F) shl 8) or (cc and 0x7F)
        val now = android.os.SystemClock.uptimeMillis()
        val prev = ccLastSentMs[key] ?: 0L
        if (now - prev < minIntervalMs) return false
        ccLastSentMs[key] = now
        return sendControlChange(channel, cc, value)
    }

    fun sendControlChange(channel: Int, cc: Int, value: Int): Boolean {
        val port = activeInputPort ?: return false
        val status = (0xB0 or (channel.coerceIn(0, 15))).toByte()
        val msg = byteArrayOf(status, (cc and 0x7F).toByte(), (value and 0x7F).toByte())
        return try {
            port.send(msg, 0, msg.size)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun sendNoteOn(channel: Int, note: Int, velocity: Int = 100): Boolean {
        val port = activeInputPort ?: return false
        val status = (0x90 or (channel.coerceIn(0, 15))).toByte()
        val msg = byteArrayOf(status, (note and 0x7F).toByte(), (velocity.coerceIn(0, 127)).toByte())
        return try {
            port.send(msg, 0, msg.size)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun sendNoteOff(channel: Int, note: Int): Boolean {
        val port = activeInputPort ?: return false
        val status = (0x80 or (channel.coerceIn(0, 15))).toByte()
        val msg = byteArrayOf(status, (note and 0x7F).toByte(), 0)
        return try {
            port.send(msg, 0, msg.size)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun sendRealtime(statusByte: Int, timestampNs: Long = 0L): Boolean {
        val port = activeInputPort ?: return false
        val msg = byteArrayOf((statusByte and 0xFF).toByte())
        return try {
            if (timestampNs > 0L) {
                port.send(msg, 0, msg.size, timestampNs)
            } else {
                port.send(msg, 0, msg.size)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun sendRawSysEx(bytes: ByteArray): Boolean {
        val port = activeInputPort ?: return false
        return try {
            port.send(bytes, 0, bytes.size)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun buildDt1Packet(
        modelId: ByteArray,
        deviceId: Byte = DEFAULT_DEVICE_ID,
        address: ByteArray,
        payload: ByteArray
    ): ByteArray {
        val checkable = ByteArray(address.size + payload.size)
        System.arraycopy(address, 0, checkable, 0, address.size)
        System.arraycopy(payload, 0, checkable, address.size, payload.size)
        val checksum = rolandChecksum(checkable)

        val msg = ByteArray(1 + 1 + 1 + modelId.size + 1 + address.size + payload.size + 1 + 1)
        var p = 0
        msg[p++] = 0xF0.toByte()
        msg[p++] = ROLAND_ID
        msg[p++] = deviceId
        for (b in modelId) msg[p++] = b
        msg[p++] = CMD_DT1
        for (b in address) msg[p++] = b
        for (b in payload) msg[p++] = b
        msg[p++] = checksum
        msg[p++] = 0xF7.toByte()
        return msg
    }

    private class SysExReceiver(private val modelId: ByteArray) : MidiReceiver() {
        private val partial = ByteArrayOutputStream()
        private var inSysEx = false
        private val lock = Object()
        private val queue = ArrayDeque<Pair<ByteArray, ByteArray>>() // (address[4], payload)

        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            for (k in offset until (offset + count)) {
                val b = msg[k].toInt() and 0xFF
                // Per MIDI 1.0, System Real-Time bytes (0xF8..0xFF, e.g. Clock / Active Sensing)
                // may be interleaved anywhere inside a SysEx message and must be ignored.
                if (b >= 0xF8) continue
                if (b == 0xF0) {
                    partial.reset()
                    partial.write(b)
                    inSysEx = true
                } else if (inSysEx) {
                    if (b == 0xF7) {
                        partial.write(b)
                        inSysEx = false
                        val full = partial.toByteArray()
                        partial.reset()
                        parseIfValidRolandDt1(full)
                    } else if ((b and 0x80) != 0) {
                        // Unexpected non-realtime status byte aborts truncated SysEx
                        partial.reset()
                        inSysEx = false
                    } else {
                        partial.write(b)
                    }
                }
            }
        }

        private fun parseIfValidRolandDt1(pkt: ByteArray) {
            // Minimum: F0 41 dev model(4) 12 addr(4) cs F7 = 14 bytes
            if (pkt.size < 14) return
            if (pkt[1] != ROLAND_ID || pkt[2] != DEFAULT_DEVICE_ID || pkt[7] != CMD_DT1) return
            for (i in 0 until 4) {
                if (pkt[3 + i] != modelId[i]) return
            }
            val addrAndData = pkt.copyOfRange(8, pkt.size - 2)
            val expectedCs = rolandChecksum(addrAndData)
            if (pkt[pkt.size - 2] != expectedCs) return

            val addr = pkt.copyOfRange(8, 12)
            val payload = pkt.copyOfRange(12, pkt.size - 2)
            synchronized(lock) {
                queue.addLast(Pair(addr, payload))
                lock.notifyAll()
            }
        }

        fun clearQueue() {
            synchronized(lock) {
                queue.clear()
            }
        }

        fun awaitReply(timeoutMs: Long): Pair<ByteArray, ByteArray>? {
            val deadline = System.currentTimeMillis() + timeoutMs
            synchronized(lock) {
                while (queue.isEmpty()) {
                    val rem = deadline - System.currentTimeMillis()
                    if (rem <= 0) return null
                    lock.wait(rem)
                }
                return queue.removeFirst()
            }
        }
    }

    private fun askCommand(
        inputPort: MidiInputPort,
        receiver: SysExReceiver,
        modelId: ByteArray,
        cmdOffset: Int,
        data: ByteArray = byteArrayOf(0),
        timeoutMs: Long = 2000L
    ): ByteArray {
        val addr = addrOffset(UTILITY_BASE, intArrayOf(cmdOffset))
        receiver.clearQueue()
        val msg = buildSysExMessage(modelId, CMD_DT1, addr, data)
        inputPort.send(msg, 0, msg.size)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val rem = deadline - System.currentTimeMillis()
            if (rem <= 0) throw IllegalStateException("Timeout waiting for hardware reply to cmd 0x${cmdOffset.toString(16)}")
            val reply = receiver.awaitReply(rem) ?: continue
            if (reply.first.contentEquals(addr)) {
                return reply.second
            }
        }
    }

    private fun sendDataStream(
        inputPort: MidiInputPort,
        receiver: SysExReceiver?,
        modelId: ByteArray,
        sendCmdOffset: Int,
        params: IntArray,
        payloadData: ByteArray,
        onChunkSent: ((sentBytes: Int) -> Unit)? = null
    ) {
        val startAddr = addrOffset(UTILITY_BASE, intArrayOf(sendCmdOffset))
        val progAddr = addrOffset(UTILITY_BASE, PROGRESS_OFFSET)
        receiver?.clearQueue()
        val paramBytes = ByteArray(params.size * 4)
        for ((idx, p) in params.withIndex()) {
            val enc = enc7(p, 4)
            System.arraycopy(enc, 0, paramBytes, idx * 4, 4)
        }
        val startMsg = buildSysExMessage(modelId, CMD_DT1, startAddr, paramBytes)
        inputPort.send(startMsg, 0, startMsg.size)

        if (receiver == null) {
            Thread.sleep(20)
            var pos = 0
            while (pos < payloadData.size) {
                var chunkSz = 1024
                while (pos + chunkSz > payloadData.size && chunkSz > 1) {
                    chunkSz = chunkSz ushr 1
                }
                val end = (pos + chunkSz).coerceAtMost(payloadData.size)
                val slice = payloadData.copyOfRange(pos, end)
                val bitPow = 31 - Integer.numberOfLeadingZeros(chunkSz)
                val chunkAddr = addrOffset(UTILITY_BASE, intArrayOf(0x01, bitPow))
                val packed = pack7(slice)
                val chunkMsg = buildSysExMessage(modelId, CMD_DT1, chunkAddr, packed)
                inputPort.send(chunkMsg, 0, chunkMsg.size)
                pos = end
                onChunkSent?.invoke(slice.size)
                Thread.sleep(12)
            }
            return
        }

        var pos = 0
        while (true) {
            val (address, reply) = receiver.awaitReply(10000L)
                ?: throw IllegalStateException("Hardware stopped responding during transfer.")
            val statusByte = reply.firstOrNull()?.let { it.toInt() and 0xFF }
            if (address.contentEquals(progAddr) && statusByte != null) {
                if (statusByte > 100) {
                    throw IllegalStateException("Hardware rejected transfer (code $statusByte).")
                }
                if (statusByte == 100) return
            } else if (address.contentEquals(startAddr) && statusByte != null && statusByte != 0) {
                throw IllegalStateException("Hardware refused transfer (code $statusByte).")
            }
            if (pos < payloadData.size) {
                var chunkSz = 1024
                while (pos + chunkSz > payloadData.size && chunkSz > 1) {
                    chunkSz = chunkSz ushr 1
                }
                val end = (pos + chunkSz).coerceAtMost(payloadData.size)
                val slice = payloadData.copyOfRange(pos, end)
                val bitPow = 31 - Integer.numberOfLeadingZeros(chunkSz)
                val chunkAddr = addrOffset(UTILITY_BASE, intArrayOf(0x01, bitPow))
                val packed = pack7(slice)
                val chunkMsg = buildSysExMessage(modelId, CMD_DT1, chunkAddr, packed)
                Thread.sleep(12)
                inputPort.send(chunkMsg, 0, chunkMsg.size)
                pos = end
                onChunkSent?.invoke(slice.size)
            }
        }
    }

    fun uploadKitToHardware(
        deviceInfo: MidiDeviceInfo,
        sourceKit: KitData,
        targetSlot: Int, // 1 to 128
        progressCallback: (Float, String) -> Unit,
        completionCallback: (Boolean, String) -> Unit
    ) {
        val mm = midiManager ?: run {
            completionCallback(false, "MIDI Manager not available on this device")
            return
        }
        val kit = sourceKit.deepCopy()
        val oversized = kit.slots.take(kit.padCount).firstOrNull {
            it.isUserSample && it.allocatedBytes > KitData.MAX_SAMPLE_BYTES
        }
        if (oversized != null) {
            completionCallback(false, "Pad ${oversized.padId} exceeds 4 MB hardware limit. Trim or use [1BLK]/[22K].")
            return
        }
        if (kit.totalAllocatedBytes > KitData.MAX_KIT_BYTES) {
            completionCallback(false, "Kit exceeds 12 MB (96-block) hardware limit. Use [AUTO-FIT] or [->MONO].")
            return
        }

        if (!transferInProgress.compareAndSet(false, true)) {
            completionCallback(false, "Another USB MIDI transfer is already in progress.")
            return
        }

        val handler = Handler(Looper.getMainLooper())

        mm.openDevice(deviceInfo, { midiDevice: MidiDevice? ->
            if (midiDevice == null) {
                transferInProgress.set(false)
                handler.post { completionCallback(false, "Failed to open USB MIDI device") }
                return@openDevice
            }

            Thread {
                var inputPort: MidiInputPort? = null
                var outputPort: MidiOutputPort? = null
                try {
                    val portInfo = deviceInfo.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_INPUT }
                    val portNumber = portInfo?.portNumber ?: 0
                    inputPort = midiDevice.openInputPort(portNumber)

                    if (inputPort == null) {
                        handler.post { completionCallback(false, "Could not open MIDI input port") }
                        return@Thread
                    }

                    val modelId = if (kit.machine == MachineType.TR_6S) MODEL_ID_TR6S else MODEL_ID_TR8S
                    val outPortInfo = deviceInfo.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_OUTPUT }
                    outputPort = outPortInfo?.let { midiDevice.openOutputPort(it.portNumber) }
                    val receiver = if (outputPort != null) {
                        SysExReceiver(modelId).also { outputPort!!.connect(it) }
                    } else null

                    val slotIdx = (targetSlot - 1).coerceIn(0, 127)
                    val padIds = if (kit.machine == MachineType.TR_6S) KitData.TR6S_PADS else KitData.TR8S_PADS

                    if (receiver != null) {
                        val playing = askCommand(inputPort, receiver, modelId, CMD_PLAYING)
                        if ((playing.firstOrNull()?.toInt() ?: 0) != 0) {
                            throw IllegalStateException("Stop playback on the ${kit.machine.displayName} before transferring data.")
                        }
                    }

                    // 1. Lock panel and show transfer message on hardware display (guarded by try/finally unlock)
                    val lockAddr = addrOffset(UTILITY_BASE, intArrayOf(CMD_LOCK))
                    if (receiver != null) {
                        val lockAck = askCommand(inputPort, receiver, modelId, CMD_LOCK, byteArrayOf(1))
                        if ((lockAck.firstOrNull()?.toInt() ?: 0) != 0) {
                            throw IllegalStateException("The ${kit.machine.displayName} refused to lock its panel.")
                        }
                    } else {
                        val lockMsg = buildSysExMessage(modelId, CMD_DT1, lockAddr, byteArrayOf(1))
                        inputPort.send(lockMsg, 0, lockMsg.size)
                    }

                    try {
                        Thread.sleep(if (receiver != null) 250 else 60)
                        val dispAddr = addrOffset(UTILITY_BASE, intArrayOf(CMD_DISPLAY))
                        val dispText = FormatT8kT6k.formatAsciiName("LOAD ${kit.name.take(10)}", 32, false)
                        val dispMsg = buildSysExMessage(modelId, CMD_DT1, dispAddr, dispText)
                        inputPort.send(dispMsg, 0, dispMsg.size)
                        Thread.sleep(40)
                        val toneIds = mutableListOf<Int>()
                        var sampleAddr = kit.baseAddress
                        var userIdx = 0
                        val totalUser = kit.slots.take(kit.padCount).count { it.isUserSample }

                        var totalStreamBytes = 1312
                        for (s in kit.slots.take(kit.padCount)) {
                            if (s.isUserSample && s.audio != null) {
                                val ch = s.channels.coerceIn(1, 2)
                                val raw = (s.audio!!.size / ch) * ch * 2
                                val alloc = ((raw + KitData.BLOCK_SIZE - 1) / KitData.BLOCK_SIZE) * KitData.BLOCK_SIZE
                                totalStreamBytes += alloc + 36 + 64
                            }
                        }

                        val startTime = System.currentTimeMillis()
                        var bytesSentSoFar = 0

                        val onChunkSent: (Int) -> Unit = { addedBytes ->
                            bytesSentSoFar += addedBytes
                            val elapsedSec = (System.currentTimeMillis() - startTime) / 1000f
                            val speedKbS = if (elapsedSec > 0.3f) (bytesSentSoFar / 1024f) / elapsedSec else 0f
                            val prog = (bytesSentSoFar.toFloat() / totalStreamBytes.coerceAtLeast(1)).coerceIn(0f, 0.95f)
                            val speedStr = if (speedKbS > 0f) String.format(java.util.Locale.US, " • %.1f KB/s", speedKbS) else ""
                            handler.post {
                                progressCallback(
                                    prog,
                                    "Transferring ${bytesSentSoFar / 1024} KB / ${totalStreamBytes / 1024} KB$speedStr"
                                )
                            }
                        }

                        for (i in 0 until kit.padCount) {
                            val pid = padIds[i]
                            val slot = kit.slots[i]
                            if (!slot.isUserSample || slot.audio == null) {
                                toneIds.add(slot.romToneId ?: KitData.DEFAULT_ROM_TONE_IDS[pid] ?: 27)
                                continue
                            }

                            val currentNum = userIdx + 1
                            handler.post {
                                progressCallback(
                                    (bytesSentSoFar.toFloat() / totalStreamBytes.coerceAtLeast(1)).coerceIn(0f, 0.95f),
                                    "Uploading Pad ${slot.padId} '${slot.name}' ($currentNum/$totalUser)..."
                                )
                            }

                            // Query hardware free area & free tone slot when bidirectional MIDI is available
                            var targetAddr = sampleAddr
                            var toneId = KitData.USER_TONE_BASE + userIdx
                            if (receiver != null) {
                                val freeArea = askCommand(inputPort, receiver, modelId, CMD_FREE_AREA)
                                val longestFree = if (freeArea.size >= 8) dec7(freeArea.copyOfRange(4, 8)) else 0
                                val topFree = if (freeArea.size >= 12) dec7(freeArea.copyOfRange(8, 12)) else sampleAddr
                                val freeTonesReply = askCommand(inputPort, receiver, modelId, CMD_FREE_TONE_COUNT)
                                val freeTones = if (freeTonesReply.size >= 2) dec7(freeTonesReply.copyOfRange(0, 2)) else 0
                                val ch = slot.channels.coerceIn(1, 2)
                                val raw = (slot.audio!!.size / ch) * ch * 2
                                val alloc = ((raw + KitData.BLOCK_SIZE - 1) / KitData.BLOCK_SIZE) * KitData.BLOCK_SIZE
                                if (freeTones < 1 || alloc > longestFree || topFree + alloc - 1 > MAX_SAMPLE_ADDR) {
                                    throw IllegalStateException("Not enough free sample memory or slots on ${kit.machine.displayName} (run Optimize on hardware).")
                                }
                                targetAddr = topFree
                                val freeToneReply = askCommand(inputPort, receiver, modelId, CMD_FREE_TONE)
                                toneId = dec7(freeToneReply.copyOfRange(0, minOf(2, freeToneReply.size)))
                                if (toneId !in MIN_USER_TONE..MAX_USER_TONE) {
                                    throw IllegalStateException("No free user sample slots available on ${kit.machine.displayName}.")
                                }
                            }

                            val rec = FormatT8kT6k.encodeSampleRecord(
                                name = slot.name.ifEmpty { pid },
                                audio = slot.audio!!,
                                channels = slot.channels,
                                sampleRate = slot.sampleRate,
                                addr = targetAddr,
                                devId = kit.devId,
                                category = slot.category
                            )

                            // Stream sample audio blocks, TONE record, PCMT record, and commit write
                            sendDataStream(
                                inputPort,
                                receiver,
                                modelId,
                                CMD_SEND_SAMPLE,
                                intArrayOf(targetAddr, rec.paddedAudio.size),
                                rec.paddedAudio,
                                onChunkSent
                            )
                            sendDataStream(inputPort, receiver, modelId, CMD_SEND_TONE, intArrayOf(toneId, 1), rec.toneEntry, onChunkSent)
                            sendDataStream(inputPort, receiver, modelId, CMD_SEND_PCM_TONE, intArrayOf(toneId, 1), rec.pcmtEntry, onChunkSent)

                            val commitToneAddr = addrOffset(UTILITY_BASE, intArrayOf(CMD_WRITE_TONE))
                            val commitToneMsg = buildSysExMessage(modelId, CMD_DT1, commitToneAddr, enc7(toneId, 2))
                            inputPort.send(commitToneMsg, 0, commitToneMsg.size)
                            Thread.sleep(64)

                            toneIds.add(toneId)
                            userIdx++
                            sampleAddr = targetAddr + rec.paddedAudio.size
                        }

                        // 2. Build and send 1312-byte KIT body and commit to target slot
                        handler.post { progressCallback(0.95f, "Writing kit '${kit.name}' to Slot $targetSlot...") }
                        val kitBodyBytes = FormatT8kT6k.buildKitBody(kit, toneIds)
                        sendDataStream(inputPort, receiver, modelId, CMD_SEND_KIT, intArrayOf(slotIdx, 1), kitBodyBytes, onChunkSent)

                        val commitKitAddr = addrOffset(UTILITY_BASE, intArrayOf(CMD_WRITE_KIT))
                        val commitKitMsg = buildSysExMessage(modelId, CMD_DT1, commitKitAddr, enc7(slotIdx, 2))
                        inputPort.send(commitKitMsg, 0, commitKitMsg.size)
                        Thread.sleep(64)
                    } finally {
                        // Unlock panel
                        val unlockMsg = buildSysExMessage(modelId, CMD_DT1, lockAddr, byteArrayOf(0))
                        try { inputPort.send(unlockMsg, 0, unlockMsg.size) } catch (_: Exception) {}
                    }

                    handler.post { progressCallback(1.0f, "Upload complete!") }
                    handler.post {
                        completionCallback(
                            true,
                            "Successfully transferred '${kit.name}' to ${kit.machine.displayName} slot $targetSlot."
                        )
                    }
                } catch (e: Exception) {
                    handler.post { completionCallback(false, "Transfer error: ${e.message}") }
                } finally {
                    try { inputPort?.close() } catch (_: Exception) {}
                    try { outputPort?.close() } catch (_: Exception) {}
                    try { midiDevice.close() } catch (_: Exception) {}
                    transferInProgress.set(false)
                }
            }.start()
        }, Handler(Looper.getMainLooper()))
    }

    fun requestHardwareKit(
        deviceInfo: MidiDeviceInfo,
        machine: MachineType,
        targetSlot: Int,
        progressCallback: (Float, String) -> Unit,
        completionCallback: (Boolean, KitData?, String) -> Unit
    ) {
        val mgr = midiManager ?: run {
            completionCallback(false, null, "USB MIDI service unavailable on this device.")
            return
        }
        if (!transferInProgress.compareAndSet(false, true)) {
            completionCallback(false, null, "Another USB MIDI transfer is already in progress.")
            return
        }
        val mainHandler = Handler(Looper.getMainLooper())
        mgr.openDevice(deviceInfo, { midiDevice ->
            if (midiDevice == null) {
                transferInProgress.set(false)
                mainHandler.post { completionCallback(false, null, "Failed to open USB MIDI device.") }
                return@openDevice
            }

            Thread {
                var inputPort: MidiInputPort? = null
                var outputPort: MidiOutputPort? = null
                try {
                    val outPortInfo = deviceInfo.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_INPUT }
                    val inPortInfo = deviceInfo.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_OUTPUT }
                    if (outPortInfo == null || inPortInfo == null) {
                        mainHandler.post { completionCallback(false, null, "Device does not provide both MIDI input and output ports.") }
                        return@Thread
                    }

                    inputPort = midiDevice.openInputPort(outPortInfo.portNumber)
                    outputPort = midiDevice.openOutputPort(inPortInfo.portNumber)
                    if (inputPort == null || outputPort == null) {
                        mainHandler.post { completionCallback(false, null, "Could not open USB MIDI ports.") }
                        return@Thread
                    }

                    val slotIdx = (targetSlot - 1).coerceIn(0, 127)
                    mainHandler.post { progressCallback(0.1f, "Requesting Kit Slot $targetSlot from ${machine.displayName}...") }

                    val modelId = if (machine == MachineType.TR_6S) MODEL_ID_TR6S else MODEL_ID_TR8S
                    val startAddr = addrOffset(UTILITY_BASE, intArrayOf(CMD_GET_KIT))
                    val chunkAddrVals = (0..10).map { dec7(addrOffset(UTILITY_BASE, intArrayOf(0x01, it))) }.toSet()
                    val payload = ByteArray(8).apply {
                        System.arraycopy(enc7(slotIdx, 4), 0, this, 0, 4)
                        System.arraycopy(enc7(1, 4), 0, this, 4, 4)
                    }
                    val reqMsg = buildSysExMessage(modelId, CMD_DT1, startAddr, payload)

                    val receiver = SysExReceiver(modelId)
                    outputPort.connect(receiver)
                    inputPort.send(reqMsg, 0, reqMsg.size)

                    val kitBuffer = ByteArrayOutputStream()
                    val deadline = System.currentTimeMillis() + 10000L
                    while (kitBuffer.size() < 1312) {
                        val rem = deadline - System.currentTimeMillis()
                        if (rem <= 0) break
                        val (address, reply) = receiver.awaitReply(rem) ?: break
                        if (address.contentEquals(startAddr)) {
                            if ((reply.firstOrNull()?.toInt() ?: 0) != 0) {
                                throw IllegalStateException("Hardware refused to send kit slot $targetSlot.")
                            }
                        } else if (dec7(address) in chunkAddrVals) {
                            kitBuffer.write(unpack7(reply))
                        }
                    }

                    if (kitBuffer.size() >= 1312) {
                        val kitBody = kitBuffer.toByteArray().copyOf(1312)
                        val loadedKit = FormatT8kT6k.parseKitFromBody(kitBody, machine)
                        mainHandler.post {
                            progressCallback(1.0f, "Kit '${loadedKit.name}' downloaded successfully!")
                            completionCallback(true, loadedKit, "Kit '${loadedKit.name}' received from hardware.")
                        }
                    } else {
                        mainHandler.post {
                            completionCallback(false, null, "Hardware kit request timed out or device busy.")
                        }
                    }
                } catch (e: Exception) {
                    mainHandler.post { completionCallback(false, null, "USB error: ${e.message}") }
                } finally {
                    try { inputPort?.close() } catch (_: Exception) {}
                    try { outputPort?.close() } catch (_: Exception) {}
                    try { midiDevice.close() } catch (_: Exception) {}
                    transferInProgress.set(false)
                }
            }.start()
        }, Handler(Looper.getMainLooper()))
    }

    private fun buildSysExMessage(modelId: ByteArray, cmd: Byte, address: ByteArray, payload: ByteArray): ByteArray {
        val checkable = ByteArray(address.size + payload.size)
        System.arraycopy(address, 0, checkable, 0, address.size)
        System.arraycopy(payload, 0, checkable, address.size, payload.size)
        val checksum = rolandChecksum(checkable)

        val msg = ByteArray(1 + 1 + 1 + modelId.size + 1 + address.size + payload.size + 1 + 1)
        var p = 0
        msg[p++] = 0xF0.toByte() // Sysex start
        msg[p++] = ROLAND_ID
        msg[p++] = DEFAULT_DEVICE_ID
        for (b in modelId) msg[p++] = b
        msg[p++] = cmd
        for (b in address) msg[p++] = b
        for (b in payload) msg[p++] = b
        msg[p++] = checksum
        msg[p++] = 0xF7.toByte() // Sysex end
        return msg
    }
}
