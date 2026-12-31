package com.dedanche.sp404companion.core.usb

import java.util.ArrayDeque

/** Incremental CDC decoder shared by Android bulk reads and Windows COM reads. */
open class Sp404StreamFramer {
    private var raw = ByteArray(4096)
    private var rawLen = 0
    private val controlQueue = ArrayDeque<ByteArray>()
    private val fileReplyQueue = ArrayDeque<Sp404UsbProtocol.FileApiReply>()
    private val deviceErrorQueue = ArrayDeque<Int>()
    private val queueLock = Any()

    fun clearQueues() {
        synchronized(queueLock) {
            controlQueue.clear()
            fileReplyQueue.clear()
            deviceErrorQueue.clear()
            rawLen = 0
        }
    }

    fun clearFileReplies() {
        synchronized(queueLock) {
            fileReplyQueue.clear()
        }
    }

    fun discardControl(predicate: (ByteArray) -> Boolean) {
        synchronized(queueLock) {
            val it = controlQueue.iterator()
            while (it.hasNext()) {
                if (predicate(it.next())) it.remove()
            }
        }
    }

    private fun enqueueControlLocked(payload: ByteArray) {
        val devErr = Sp404UsbProtocol.parseDeviceErrorCodeOrNull(payload)
        if (devErr != null) {
            if (deviceErrorQueue.size >= 32) deviceErrorQueue.removeFirst()
            deviceErrorQueue.addLast(devErr)
            return
        }
        if (payload.isNotEmpty() && payload[0] == Sp404UsbProtocol.REPLY_STATUS) {
            // Keep only the latest keepalive 0x7E status so background polls never crowd controlQueue
            val it = controlQueue.iterator()
            while (it.hasNext()) {
                val existing = it.next()
                if (existing.isNotEmpty() && existing[0] == Sp404UsbProtocol.REPLY_STATUS) it.remove()
            }
        }
        if (controlQueue.size >= 256) {
            controlQueue.removeFirst()
        }
        controlQueue.addLast(payload)
    }

    fun push(chunk: ByteArray, length: Int) {
        if (length <= 0) return
        require(length <= chunk.size) { "Invalid USB read length" }
        synchronized(queueLock) {
            check(length <= 1024 * 1024 - rawLen) { "SP-404 USB receive buffer exceeded" }
            val required = rawLen + length
            if (required > raw.size) {
                val newCap = maxOf(required, raw.size * 2)
                raw = raw.copyOf(newCap)
            }
            System.arraycopy(chunk, 0, raw, rawLen, length)
            rawLen = required
            parseFramesLocked()
        }
    }

    private fun parseFramesLocked() {
        var pos = 0
        while (pos < rawLen) {
            val kind = raw[pos]
            if ((kind != Sp404UsbProtocol.KIND_SHORT && kind != Sp404UsbProtocol.KIND_LONG) ||
                (pos + 1 < rawLen && raw[pos + 1] != Sp404UsbProtocol.ADDR_DEVICE)
            ) {
                pos++
                continue
            }
            if (pos + 4 > rawLen) break
            val channel = raw[pos + 3]
            // The destination is consistent on the file channel, but varies on control replies.
            if (channel != Sp404UsbProtocol.CH_CONTROL &&
                (channel != Sp404UsbProtocol.CH_FILE || raw[pos + 2] != Sp404UsbProtocol.ADDR_HOST)
            ) {
                pos++
                continue
            }

            if (kind == Sp404UsbProtocol.KIND_SHORT) {
                if (pos + 12 > rawLen) break
                val payloadLen = (raw[pos + 11].toInt() and 0xFF).coerceAtMost(7)
                val payload = raw.copyOfRange(pos + 4, pos + 4 + payloadLen)
                if (channel == Sp404UsbProtocol.CH_CONTROL) {
                    enqueueControlLocked(payload)
                }
                // Short CH_FILE frames are notifications, never replies (SparkyMK2 files.rs)
                pos += 12
            } else {
                if (pos + 16 > rawLen) break
                val payloadLen = (raw[pos + 12].toInt() and 255) or
                    ((raw[pos + 13].toInt() and 255) shl 8) or
                    ((raw[pos + 14].toInt() and 255) shl 16) or
                    (raw[pos + 15].toInt() shl 24)
                val maxPayload = if (channel == Sp404UsbProtocol.CH_CONTROL) 64 * 1024 else 256 * 1024
                if (payloadLen < 0 || payloadLen > maxPayload) {
                    pos++
                    continue
                }
                if (pos + 16 + payloadLen > rawLen) break
                val payload = raw.copyOfRange(pos + 16, pos + 16 + payloadLen)
                if (channel == Sp404UsbProtocol.CH_CONTROL) {
                    enqueueControlLocked(payload)
                } else {
                    Sp404UsbProtocol.parseFileApiReplyOrNull(payload)?.let {
                        if (fileReplyQueue.size == 128) fileReplyQueue.removeFirst()
                        fileReplyQueue.addLast(it)
                    }
                }
                pos += 16 + payloadLen
            }
        }
        if (pos > 0) {
            val remaining = rawLen - pos
            if (remaining > 0) {
                System.arraycopy(raw, pos, raw, 0, remaining)
            }
            rawLen = remaining
        }
    }

    fun pollDeviceError(): Int? = synchronized(queueLock) {
        if (deviceErrorQueue.isEmpty()) null else deviceErrorQueue.removeFirst()
    }

    fun pollFileReply(): Sp404UsbProtocol.FileApiReply? = synchronized(queueLock) {
        if (fileReplyQueue.isEmpty()) null else fileReplyQueue.removeFirst()
    }

    fun pollControl(predicate: (ByteArray) -> Boolean): ByteArray? = synchronized(queueLock) {
        val it = controlQueue.iterator()
        while (it.hasNext()) {
            val msg = it.next()
            if (predicate(msg)) {
                it.remove()
                return@synchronized msg
            }
        }
        null
    }
}
