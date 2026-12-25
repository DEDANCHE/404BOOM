package com.dedanche.sp404companion.core.trxs

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TrXsAuditRegressionTest {

    private fun buildExtensibleWav(guidTail: ByteArray, dataChunkSize: Int = 8): ByteArray {
        val pcmBytes = ByteArray(8) { (it * 17).toByte() }
        val buf = ByteBuffer.allocate(12 + 48 + 8 + pcmBytes.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(buf.capacity() - 8)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(40) // WAVEFORMATEXTENSIBLE
        buf.putShort(0xFFFE.toShort())
        buf.putShort(1) // mono
        buf.putInt(44100)
        buf.putInt(44100 * 2)
        buf.putShort(2)
        buf.putShort(16)
        buf.putShort(22) // cbSize
        buf.putShort(16) // wValidBitsPerSample
        buf.putInt(4) // dwChannelMask
        buf.putShort(1) // SubFormat tag = PCM
        buf.put(guidTail) // 14 remaining GUID bytes
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataChunkSize)
        buf.put(pcmBytes)
        return buf.array()
    }

    @Test
    fun trDspProcessorValidatesFullExtensibleSubFormatGuid() {
        val validPcmGuidTail = byteArrayOf(
            0x00, 0x00, 0x00, 0x00, 0x10, 0x00,
            0x80.toByte(), 0x00, 0x00, 0xAA.toByte(), 0x00, 0x38, 0x9B.toByte(), 0x71
        )
        val validWav = buildExtensibleWav(validPcmGuidTail)
        assertNotNull(TrDspProcessor.parseWavInfo(validWav))

        val corruptGuidTail = validPcmGuidTail.copyOf().apply { this[13] = 0x72 }
        val invalidWav = buildExtensibleWav(corruptGuidTail)
        assertNull(TrDspProcessor.parseWavInfo(invalidWav))
    }

    @Test
    fun trDspProcessorRejectsRf64SentinelWithoutDs64Chunk() {
        val validPcmGuidTail = byteArrayOf(
            0x00, 0x00, 0x00, 0x00, 0x10, 0x00,
            0x80.toByte(), 0x00, 0x00, 0xAA.toByte(), 0x00, 0x38, 0x9B.toByte(), 0x71
        )
        val rf64WithoutDs64 = buildExtensibleWav(validPcmGuidTail, dataChunkSize = -1) // 0xFFFFFFFF
        assertNull(TrDspProcessor.parseWavInfo(rf64WithoutDs64))
    }
}
