package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CoreAudioDspSmokeTest {
    private fun buildMonoPcm16Wav(sampleRate: Int, samples: ShortArray): ByteArray {
        val dataSize = samples.size * 2
        val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataSize)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1)
        buf.putShort(1)
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * 2)
        buf.putShort(2)
        buf.putShort(16)
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataSize)
        for (s in samples) buf.putShort(s)
        return buf.array()
    }

    @Test
    fun wavDecoderDecodesMinimalPcm16Wav() {
        val samples = ShortArray(256) { i -> ((i % 32) * 500).toShort() }
        val wav = buildMonoPcm16Wav(48000, samples)
        val decoded = WavFileDecoder.decodeOrNull(wav)
        assertNotNull(decoded)
        assertEquals(256, decoded!!.pcmData.size)
        assertEquals(48000, decoded.sampleRate)
    }

    @Test
    fun pcmResamplerScalesFrameCountProportionally() {
        val input = ShortArray(441) { i -> ((i * 37) % 10000).toShort() }
        val resampled = PcmResampler.resample(input, channels = 1, srcRate = 44100, dstRate = 48000)
        assertTrue(resampled.size in 478..482)
    }
}
