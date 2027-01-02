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

class RolandUsbMidi(private val context: Context) : TrXsMidiBackend {
    private val midiManager: MidiManager? = context.getSystemService(Context.MIDI_SERVICE) as? MidiManager

    companion object {
        const val ROLAND_ID: Byte = 0x41
        const val MIN_DEVICE_ID = 17
        const val MAX_DEVICE_ID = 32
        const val DEFAULT_DEVICE_ID_NUMBER = 17
        const val DEFAULT_DEVICE_ID: Byte = 0x10
        const val CMD_RQ1: Byte = 0x11
        const val CMD_DT1: Byte = 0x12

        fun deviceIdToByte(deviceId: Int): Byte =
            (deviceId.coerceIn(MIN_DEVICE_ID, MAX_DEVICE_ID) - 1).toByte()

        val MODEL_ID_TR8S = byteArrayOf(0x00, 0x00, 0x00, 0x45)
        val MODEL_ID_TR6S = byteArrayOf(0x00, 0x00, 0x00, 0x6D)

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
        private const val OPEN_DEVICE_TIMEOUT_MS = 5_000L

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

    override fun listMidiDevices(): List<TrXsMidiDevice> {
        val mm = midiManager ?: return emptyList()
        val rawDevices: Collection<MidiDeviceInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            mm.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
        } else {
            mm.devices.toList()
        }
        val list = mutableListOf<TrXsMidiDevice>()
        rawDevices.forEach { dev ->
            val name = dev.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "USB MIDI Device"
            val manufacturer = dev.properties.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER) ?: ""
            val isRoland = name.contains("TR-8S", ignoreCase = true) ||
                    name.contains("TR-6S", ignoreCase = true) ||
                    name.contains("Roland", ignoreCase = true) ||
                    manufacturer.contains("Roland", ignoreCase = true)
            list.add(TrXsMidiDevice(id = dev.id.toString(), name = name, isRoland = isRoland, platformHandle = dev))
        }
        return list
    }

    // The device exposes free slots, but no verified PCM readback for individual tones.
    // Never infer that a tone from an interrupted upload is safe to reuse.
    private val transfers by lazy { context.getSharedPreferences("trxs_uploads", Context.MODE_PRIVATE) }

    override fun interruptedUpload(machine: MachineType, targetSlot: Int): String? =
        transfers.getString("${machine.name}/$targetSlot", null)

    override fun savedDeviceId(): Int =
        transfers.getInt("midi_device_id", DEFAULT_DEVICE_ID_NUMBER).coerceIn(MIN_DEVICE_ID, MAX_DEVICE_ID)

    override fun saveDeviceId(deviceId: Int) {
        transfers.edit().putInt("midi_device_id", deviceId.coerceIn(MIN_DEVICE_ID, MAX_DEVICE_ID)).apply()
    }

    override fun uploadKitToHardware(
        device: TrXsMidiDevice,
        sourceKit: KitData,
        targetSlot: Int,
        restartAfter: String?,
        deviceId: Int,
        progressCallback: (Float, String) -> Unit,
        completionCallback: (Boolean, String) -> Unit
    ) {
        val info = device.platformHandle as? MidiDeviceInfo
        if (info == null) {
            completionCallback(false, "Invalid MIDI device handle")
            return
        }
        uploadKitToHardware(info, sourceKit, targetSlot, restartAfter, deviceId, progressCallback, completionCallback)
    }

    override fun requestHardwareKit(
        device: TrXsMidiDevice,
        machine: MachineType,
        targetSlot: Int,
        deviceId: Int,
        progressCallback: (Float, String) -> Unit,
        completionCallback: (Boolean, KitData?, String) -> Unit
    ) {
        val info = device.platformHandle as? MidiDeviceInfo
        if (info == null) {
            completionCallback(false, null, "Invalid MIDI device handle")
            return
        }
        requestHardwareKit(info, machine, targetSlot, deviceId, progressCallback, completionCallback)
    }

    private fun openDeviceWithTimeout(
        mm: MidiManager,
        deviceInfo: MidiDeviceInfo,
        handler: Handler,
        onFailure: (String) -> Unit,
        onOpened: (MidiDevice) -> Unit
    ) {
        val settled = AtomicBoolean(false)
        val timeoutRunnable = Runnable {
            if (settled.compareAndSet(false, true)) {
                transferInProgress.set(false)
                onFailure("Timed out opening USB MIDI device.")
            }
        }
        handler.postDelayed(timeoutRunnable, OPEN_DEVICE_TIMEOUT_MS)
        try {
            mm.openDevice(deviceInfo, { midiDevice: MidiDevice? ->
                handler.removeCallbacks(timeoutRunnable)
                if (!settled.compareAndSet(false, true)) {
                    if (midiDevice != null) runCatching { midiDevice.close() }
                    return@openDevice
                }
                if (midiDevice == null) {
                    transferInProgress.set(false)
                    handler.post { onFailure("Failed to open USB MIDI device.") }
                    return@openDevice
                }
                onOpened(midiDevice)
            }, handler)
        } catch (e: Exception) {
            handler.removeCallbacks(timeoutRunnable)
            if (settled.compareAndSet(false, true)) {
                transferInProgress.set(false)
                handler.post { onFailure("Failed to open USB MIDI device: ${e.message}") }
            }
        }
    }

    private val transferInProgress = AtomicBoolean(false)

    private class SysExReceiver(
        private val modelId: ByteArray,
        private val deviceIdByte: Byte = DEFAULT_DEVICE_ID
    ) : MidiReceiver() {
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
                    } else if ((b and 0x80) != 0 || partial.size() >= 8192) {
                        // Unexpected non-realtime status byte or oversized SysEx aborts truncated message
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
            if (pkt[1] != ROLAND_ID || pkt[2] != deviceIdByte || pkt[7] != CMD_DT1) return
            for (i in 0 until 4) {
                if (pkt[3 + i] != modelId[i]) return
            }
            val addrAndData = pkt.copyOfRange(8, pkt.size - 2)
            val expectedCs = rolandChecksum(addrAndData)
            if (pkt[pkt.size - 2] != expectedCs) return

            val addr = pkt.copyOfRange(8, 12)
            val payload = pkt.copyOfRange(12, pkt.size - 2)
            synchronized(lock) {
                if (queue.size >= 256) queue.removeFirst()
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
            val deadlineNs = System.nanoTime() + timeoutMs * 1_000_000L
            synchronized(lock) {
                while (queue.isEmpty()) {
                    val remNs = deadlineNs - System.nanoTime()
                    if (remNs <= 0L) return null
                    val waitMs = (remNs / 1_000_000L).coerceAtLeast(1L)
                    lock.wait(waitMs)
                }
                return queue.removeFirst()
            }
        }
    }

    private fun askCommand(
        inputPort: MidiInputPort,
        receiver: SysExReceiver,
        modelId: ByteArray,
        deviceIdByte: Byte,
        cmdOffset: Int,
        data: ByteArray = byteArrayOf(0),
        timeoutMs: Long = 2000L
    ): ByteArray {
        val addr = addrOffset(UTILITY_BASE, intArrayOf(cmdOffset))
        receiver.clearQueue()
        val msg = buildSysExMessage(modelId, deviceIdByte, CMD_DT1, addr, data)
        inputPort.send(msg, 0, msg.size)
        val deadlineNs = System.nanoTime() + timeoutMs * 1_000_000L
        while (true) {
            val remNs = deadlineNs - System.nanoTime()
            if (remNs <= 0L) throw IllegalStateException("Timeout waiting for hardware reply to cmd 0x${cmdOffset.toString(16)}")
            val remMs = ((remNs + 999_999L) / 1_000_000L).coerceAtLeast(1L)
            val reply = receiver.awaitReply(remMs) ?: continue
            if (reply.first.contentEquals(addr)) {
                return reply.second
            }
        }
    }

    private fun sendDataStream(
        inputPort: MidiInputPort,
        receiver: SysExReceiver?,
        modelId: ByteArray,
        deviceIdByte: Byte,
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
        val startMsg = buildSysExMessage(modelId, deviceIdByte, CMD_DT1, startAddr, paramBytes)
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
                val chunkMsg = buildSysExMessage(modelId, deviceIdByte, CMD_DT1, chunkAddr, packed)
                inputPort.send(chunkMsg, 0, chunkMsg.size)
                pos = end
                onChunkSent?.invoke(slice.size)
                Thread.sleep(12)
            }
            return
        }

        var pos = 0
        val streamDeadlineNs = System.nanoTime() + (60_000L + (payloadData.size.toLong() / 2048L) * 1_000L).coerceAtMost(300_000L) * 1_000_000L
        while (true) {
            val remStreamNs = streamDeadlineNs - System.nanoTime()
            if (remStreamNs <= 0L) {
                throw IllegalStateException("Overall timeout exceeded during transfer.")
            }
            val waitMs = minOf(10_000L, ((remStreamNs + 999_999L) / 1_000_000L).coerceAtLeast(1L))
            val (address, reply) = receiver.awaitReply(waitMs)
                ?: throw IllegalStateException("Hardware stopped responding during transfer.")
            val isProg = address.contentEquals(progAddr)
            val isStart = address.contentEquals(startAddr)
            if (!isProg && !isStart) continue
            val statusByte = reply.firstOrNull()?.let { it.toInt() and 0xFF }
            if (isProg && statusByte != null) {
                if (statusByte > 100) {
                    throw IllegalStateException("Hardware rejected transfer (code $statusByte).")
                }
                if (statusByte == 100) {
                    if (pos >= payloadData.size) return
                    throw IllegalStateException("Hardware terminated transfer early ($pos/${payloadData.size} bytes).")
                }
            } else if (isStart && statusByte != null && statusByte != 0) {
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
                val chunkMsg = buildSysExMessage(modelId, deviceIdByte, CMD_DT1, chunkAddr, packed)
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
        restartAfter: String?,
        deviceId: Int = savedDeviceId(),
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

        openDeviceWithTimeout(
            mm,
            deviceInfo,
            handler,
            onFailure = { msg -> completionCallback(false, msg) }
        ) { midiDevice ->
            try {
                Thread {
                    var inputPort: MidiInputPort? = null
                var outputPort: MidiOutputPort? = null
                var receiver: SysExReceiver? = null
                val journalKey = "${kit.machine.name}/$targetSlot"
                var journal = "${kit.machine.displayName} #$targetSlot · ${kit.name}"
                var archived = false
                fun saveProgress(detail: String) {
                    val edit = transfers.edit()
                    if (!archived && restartAfter != null) {
                        edit.putString("previous/$journalKey", restartAfter)
                    }
                    check(edit.putString(journalKey, "$journal · $detail").commit()) {
                        "Cannot record flash progress. Check storage before retrying."
                    }
                    archived = true
                }
                try {
                    val portInfo = deviceInfo.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_INPUT }
                    val portNumber = portInfo?.portNumber ?: 0
                    inputPort = midiDevice.openInputPort(portNumber)

                    if (inputPort == null) {
                        handler.post { completionCallback(false, "Could not open MIDI input port") }
                        return@Thread
                    }

                    val modelId = if (kit.machine == MachineType.TR_6S) MODEL_ID_TR6S else MODEL_ID_TR8S
                    val devIdByte = deviceIdToByte(deviceId)
                    val outPortInfo = deviceInfo.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_OUTPUT }
                    outputPort = outPortInfo?.let { midiDevice.openOutputPort(it.portNumber) }
                    receiver = outputPort?.let { port -> SysExReceiver(modelId, devIdByte).also { port.connect(it) } }
                    if (receiver == null) {
                        handler.post { completionCallback(false, "Device does not provide bidirectional USB MIDI output port") }
                        return@Thread
                    }

                    val slotIdx = (targetSlot - 1).coerceIn(0, 127)
                    val padIds = if (kit.machine == MachineType.TR_6S) KitData.TR6S_PADS else KitData.TR8S_PADS

                    val playing = askCommand(inputPort, receiver, modelId, devIdByte, CMD_PLAYING)
                    if ((playing.firstOrNull()?.toInt() ?: 0) != 0) {
                        throw IllegalStateException("Stop playback on the ${kit.machine.displayName} before transferring data.")
                    }
                    check(interruptedUpload(kit.machine, targetSlot) == restartAfter) {
                        "Transfer log changed. Review the slot before restarting."
                    }
                    // Pre-flight check total free memory and user sample slots before writing any pads to flash
                    val totalUser = kit.slots.take(kit.padCount).count { it.isUserSample }
                    if (totalUser > 0) {
                        val freeAreaPre = askCommand(inputPort, receiver, modelId, devIdByte, CMD_FREE_AREA)
                        if (freeAreaPre.size < 12) {
                            throw IllegalStateException("Truncated free-area reply from ${kit.machine.displayName}.")
                        }
                        val longestFreePre = dec7(freeAreaPre.copyOfRange(4, 8)).toLong()
                        val topFreePre = dec7(freeAreaPre.copyOfRange(8, 12)).toLong()
                        val freeTonesPreReply = askCommand(inputPort, receiver, modelId, devIdByte, CMD_FREE_TONE_COUNT)
                        val freeTonesPre = if (freeTonesPreReply.size >= 2) dec7(freeTonesPreReply.copyOfRange(0, 2)) else 0
                        val totalAllocLong = kit.totalAllocatedBytes.toLong()
                        if (freeTonesPre < totalUser || totalAllocLong > longestFreePre ||
                            topFreePre + totalAllocLong - 1L > MAX_SAMPLE_ADDR.toLong()
                        ) {
                            throw IllegalStateException("Not enough free sample memory or slots on ${kit.machine.displayName} (run Optimize on hardware).")
                        }
                    }

                    // 1. Lock panel and show transfer message on hardware display (guarded by try/finally unlock)
                    val lockAddr = addrOffset(UTILITY_BASE, intArrayOf(CMD_LOCK))
                    val lockAck = askCommand(inputPort, receiver, modelId, devIdByte, CMD_LOCK, byteArrayOf(1))
                    if ((lockAck.firstOrNull()?.toInt() ?: 0) != 0) {
                        throw IllegalStateException("The ${kit.machine.displayName} refused to lock its panel.")
                    }

                    try {
                        Thread.sleep(250)
                        val dispAddr = addrOffset(UTILITY_BASE, intArrayOf(CMD_DISPLAY))
                        val dispText = FormatT8kT6k.formatAsciiName("LOAD ${kit.name.take(10)}", 32, false)
                        val dispMsg = buildSysExMessage(modelId, devIdByte, CMD_DT1, dispAddr, dispText)
                        inputPort.send(dispMsg, 0, dispMsg.size)
                        Thread.sleep(40)
                        val toneIds = mutableListOf<Int>()
                        var userIdx = 0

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
                                val defaultRom = KitData.DEFAULT_ROM_TONE_IDS[pid] ?: 27
                                val romId = slot.romToneId?.takeIf { it in 0 until KitData.USER_TONE_BASE } ?: defaultRom
                                toneIds.add(romId)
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
                            val freeArea = askCommand(inputPort, receiver, modelId, devIdByte, CMD_FREE_AREA)
                            if (freeArea.size < 12) {
                                throw IllegalStateException("Truncated free-area reply from ${kit.machine.displayName}.")
                            }
                            val longestFree = dec7(freeArea.copyOfRange(4, 8)).toLong()
                            val topFree = dec7(freeArea.copyOfRange(8, 12)).toLong()
                            val freeTonesReply = askCommand(inputPort, receiver, modelId, devIdByte, CMD_FREE_TONE_COUNT)
                            val freeTones = if (freeTonesReply.size >= 2) dec7(freeTonesReply.copyOfRange(0, 2)) else 0
                            val ch = slot.channels.coerceIn(1, 2)
                            val raw = (slot.audio!!.size.toLong() / ch) * ch * 2L
                            val alloc = ((raw + KitData.BLOCK_SIZE - 1L) / KitData.BLOCK_SIZE) * KitData.BLOCK_SIZE
                            if (freeTones < 1 || alloc > longestFree || topFree + alloc - 1L > MAX_SAMPLE_ADDR.toLong()) {
                                throw IllegalStateException("Not enough free sample memory or slots on ${kit.machine.displayName} (run Optimize on hardware).")
                            }
                            val targetAddr = topFree.toInt()
                            val freeToneReply = askCommand(inputPort, receiver, modelId, devIdByte, CMD_FREE_TONE)
                            check(freeToneReply.size >= 2) { "Incomplete free tone reply" }
                            val toneId = dec7(freeToneReply.copyOfRange(0, 2))
                            if (toneId !in MIN_USER_TONE..MAX_USER_TONE) {
                                throw IllegalStateException("No free user sample slots available on ${kit.machine.displayName}.")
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
                                devIdByte,
                                CMD_SEND_SAMPLE,
                                intArrayOf(targetAddr, rec.paddedAudio.size),
                                rec.paddedAudio,
                                onChunkSent
                            )
                            sendDataStream(inputPort, receiver, modelId, devIdByte, CMD_SEND_TONE, intArrayOf(toneId, 1), rec.toneEntry, onChunkSent)
                            sendDataStream(inputPort, receiver, modelId, devIdByte, CMD_SEND_PCM_TONE, intArrayOf(toneId, 1), rec.pcmtEntry, onChunkSent)

                            saveProgress("$pid=$toneId ?")
                            val toneWriteAck = askCommand(inputPort, receiver, modelId, devIdByte, CMD_WRITE_TONE, enc7(toneId, 2))
                            if (toneWriteAck.firstOrNull()?.toInt() != 0) {
                                throw IllegalStateException("The ${kit.machine.displayName} rejected sample write for '${slot.name.ifEmpty { pid }}'.")
                            }

                            journal += " $pid=$toneId"
                            saveProgress("tones confirmed")
                            toneIds.add(toneId)
                            userIdx++
                        }

                        // 2. Build and send 1312-byte KIT body and commit to target slot
                        handler.post { progressCallback(0.95f, "Writing kit '${kit.name}' to Slot $targetSlot...") }
                        val kitBodyBytes = FormatT8kT6k.buildKitBody(kit, toneIds)
                        sendDataStream(inputPort, receiver, modelId, devIdByte, CMD_SEND_KIT, intArrayOf(slotIdx, 1), kitBodyBytes, onChunkSent)

                        saveProgress("kit write unconfirmed")
                        val kitWriteAck = askCommand(inputPort, receiver, modelId, devIdByte, CMD_WRITE_KIT, enc7(slotIdx, 2))
                        if (kitWriteAck.firstOrNull()?.toInt() != 0) {
                            throw IllegalStateException("The ${kit.machine.displayName} rejected kit write to Slot $targetSlot.")
                        }
                        check(transfers.edit().remove(journalKey).commit()) {
                            "Kit written. Could not clear local log. Verify hardware before retrying."
                        }
                    } finally {
                        // Unlock panel
                        val unlockMsg = buildSysExMessage(modelId, devIdByte, CMD_DT1, lockAddr, byteArrayOf(0))
                        runCatching { inputPort.send(unlockMsg, 0, unlockMsg.size) }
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
                    runCatching { receiver?.let { outputPort?.disconnect(it) } }
                    runCatching { inputPort?.close() }
                    runCatching { outputPort?.close() }
                    runCatching { midiDevice.close() }
                    transferInProgress.set(false)
                }
            }.start()
            } catch (t: Throwable) {
                transferInProgress.set(false)
                runCatching { midiDevice.close() }
                handler.post { completionCallback(false, "Failed to start USB MIDI transfer thread: ${t.message}") }
            }
        }
    }

    fun requestHardwareKit(
        deviceInfo: MidiDeviceInfo,
        machine: MachineType,
        targetSlot: Int,
        deviceId: Int = savedDeviceId(),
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
        openDeviceWithTimeout(
            mgr,
            deviceInfo,
            mainHandler,
            onFailure = { msg -> completionCallback(false, null, msg) }
        ) { midiDevice ->
            try {
                Thread {
                    var inputPort: MidiInputPort? = null
                var outputPort: MidiOutputPort? = null
                var receiver: SysExReceiver? = null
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
                    val devIdByte = deviceIdToByte(deviceId)
                    val startAddr = addrOffset(UTILITY_BASE, intArrayOf(CMD_GET_KIT))
                    val chunkAddrVals = (0..10).map { dec7(addrOffset(UTILITY_BASE, intArrayOf(0x01, it))) }.toSet()
                    val payload = ByteArray(8).apply {
                        System.arraycopy(enc7(slotIdx, 4), 0, this, 0, 4)
                        System.arraycopy(enc7(1, 4), 0, this, 4, 4)
                    }
                    val reqMsg = buildSysExMessage(modelId, devIdByte, CMD_DT1, startAddr, payload)

                    receiver = SysExReceiver(modelId, devIdByte)
                    outputPort.connect(receiver)
                    inputPort.send(reqMsg, 0, reqMsg.size)

                    val kitBuffer = ByteArrayOutputStream()
                    val deadlineNs = System.nanoTime() + 10_000_000_000L
                    while (kitBuffer.size() < 1312) {
                        val remNs = deadlineNs - System.nanoTime()
                        if (remNs <= 0L) break
                        val remMs = ((remNs + 999_999L) / 1_000_000L).coerceAtLeast(1L)
                        val (address, reply) = receiver.awaitReply(remMs) ?: break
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
                    runCatching { receiver?.let { outputPort?.disconnect(it) } }
                    runCatching { inputPort?.close() }
                    runCatching { outputPort?.close() }
                    runCatching { midiDevice.close() }
                    transferInProgress.set(false)
                }
            }.start()
            } catch (t: Throwable) {
                transferInProgress.set(false)
                runCatching { midiDevice.close() }
                mainHandler.post { completionCallback(false, null, "Failed to start USB MIDI transfer thread: ${t.message}") }
            }
        }
    }

    private fun buildSysExMessage(
        modelId: ByteArray,
        deviceIdByte: Byte,
        cmd: Byte,
        address: ByteArray,
        payload: ByteArray
    ): ByteArray {
        val checkable = ByteArray(address.size + payload.size)
        System.arraycopy(address, 0, checkable, 0, address.size)
        System.arraycopy(payload, 0, checkable, address.size, payload.size)
        val checksum = rolandChecksum(checkable)

        val msg = ByteArray(1 + 1 + 1 + modelId.size + 1 + address.size + payload.size + 1 + 1)
        var p = 0
        msg[p++] = 0xF0.toByte() // Sysex start
        msg[p++] = ROLAND_ID
        msg[p++] = deviceIdByte
        for (b in modelId) msg[p++] = b
        msg[p++] = cmd
        for (b in address) msg[p++] = b
        for (b in payload) msg[p++] = b
        msg[p++] = checksum
        msg[p++] = 0xF7.toByte() // Sysex end
        return msg
    }
}
