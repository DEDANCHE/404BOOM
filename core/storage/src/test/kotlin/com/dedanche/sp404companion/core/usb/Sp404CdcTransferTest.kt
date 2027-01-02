package com.dedanche.sp404companion.core.usb

import com.dedanche.sp404companion.core.audio.KitPad
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.ArrayDeque

class Sp404CdcTransferTest {
    private class InMemoryReceiptStore : Sp404ReceiptStore {
        private val map = linkedMapOf<String, Any?>()
        override val all: Map<String, Any?> get() = map.toMap()
        override fun getString(key: String, fallback: String?): String? = map[key] as? String ?: fallback
        override fun edit(): Sp404ReceiptEditor = object : Sp404ReceiptEditor {
            private val pending = linkedMapOf<String, Any?>()
            override fun putString(key: String, value: String): Sp404ReceiptEditor = apply { pending[key] = value }
            override fun remove(key: String): Sp404ReceiptEditor = apply { pending[key] = null }
            override fun commit(): Boolean {
                for ((k, v) in pending) {
                    if (v == null) map.remove(k) else map[k] = v
                }
                return true
            }
        }
    }

    private class FakeSp404Link : Sp404ByteLink {
        private val replies = ArrayDeque<ByteArray>()
        override var isOpen: Boolean = true

        private fun replyFrame(payload: ByteArray): ByteArray {
            val out = ByteArray(16 + payload.size)
            val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            buf.put(Sp404UsbProtocol.KIND_LONG)
            buf.put(Sp404UsbProtocol.ADDR_DEVICE)
            buf.put(Sp404UsbProtocol.ADDR_HOST)
            buf.put(Sp404UsbProtocol.CH_CONTROL)
            buf.putInt(0)
            buf.putInt(0)
            buf.putInt(payload.size)
            buf.put(payload)
            return out
        }

        private fun padBlockReply(padId: Int, name: String, fileSize: Int): ByteArray {
            val block = ByteArray(Sp404UsbProtocol.PAD_BLOCK_WRITE_LEN)
            val buf = ByteBuffer.wrap(block).order(ByteOrder.LITTLE_ENDIAN)
            block[0] = Sp404UsbProtocol.REPLY_PAD_BLOCK
            block[1] = (padId and 0xFF).toByte()
            block[2] = ((padId shr 8) and 0xFF).toByte()
            buf.putInt(3, fileSize)
            val nameBytes = name.toByteArray(Charsets.US_ASCII)
            System.arraycopy(nameBytes, 0, block, 175, minOf(nameBytes.size, 23))
            return replyFrame(block)
        }

        override fun write(data: ByteArray, offset: Int, length: Int): Int {
            val frame = data.copyOfRange(offset, offset + length)
            if (frame.size == 12 && frame[0] == Sp404UsbProtocol.KIND_SHORT) {
                when (frame[4]) {
                    0xFE.toByte() -> replies.addLast(replyFrame(byteArrayOf(Sp404UsbProtocol.REPLY_STATUS, 0x00)))
                    0x9E.toByte() -> {
                        val padId = (frame[5].toInt() and 0xFF) or ((frame[6].toInt() and 0xFF) shl 8)
                        replies.addLast(padBlockReply(padId, "PAD_${padId + 1}", 1024 + padId))
                    }
                }
            }
            return length
        }

        override fun read(buffer: ByteArray, maxLength: Int, timeoutMs: Int): Int {
            val next = replies.pollFirst() ?: return 0
            val count = minOf(next.size, maxLength)
            System.arraycopy(next, 0, buffer, 0, count)
            return count
        }

        override fun drain(framer: Sp404StreamFramer, checkActive: () -> Unit) {
            framer.clearQueues()
        }

        override fun close() {
            isOpen = false
        }
    }

    @Test
    fun inspectHardwareBankParsesAll16PadsViaSharedByteLink() = runBlocking {
        val opener = object : Sp404LinkOpener<String> {
            override fun deviceIdentity(device: String): String = device
            override suspend fun openLink(device: String): Result<Sp404ByteLink> = Result.success(FakeSp404Link())
        }
        val transfer = Sp404CdcBankTransfer(opener, InMemoryReceiptStore())
        val result = transfer.inspectHardwareBank("serial:TEST", projectNum1Based = 1, bankChar = 'A')
        assertTrue(result.isSuccess)
        val metadata = result.getOrThrow()
        assertEquals(16, metadata.size)
        assertEquals("PAD_1", metadata[0].name)
        assertEquals(1024, metadata[0].fileSize)
        assertEquals("PAD_16", metadata[15].name)
        assertEquals(1039, metadata[15].fileSize)
    }

    @Test
    fun sdFingerprintIsDeterministicAndSensitiveToPadEdits() {
        val opener = object : Sp404LinkOpener<String> {
            override fun deviceIdentity(device: String): String = device
            override suspend fun openLink(device: String): Result<Sp404ByteLink> = error("unused")
        }
        val transfer = Sp404CdcBankTransfer(opener, InMemoryReceiptStore())
        val padsA = List(16) { idx -> KitPad(idx, "KICK_$idx", shortArrayOf(100, -100, 50)) }
        val padsB = padsA.toMutableList().apply { set(0, KitPad(0, "KICK_0", shortArrayOf(101, -100, 50))) }
        val fp1 = transfer.sdFingerprint('A', "TEST", padsA, stereo = false)
        val fp2 = transfer.sdFingerprint('A', "TEST", padsA, stereo = false)
        val fp3 = transfer.sdFingerprint('A', "TEST", padsB, stereo = false)
        assertEquals(fp1, fp2)
        assertNotEquals(fp1, fp3)
    }
}
