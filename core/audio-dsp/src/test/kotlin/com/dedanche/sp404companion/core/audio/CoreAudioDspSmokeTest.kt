package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test
    fun wavDecoderFallsBackToShortResamplingFor16BitOverFloatBudget() {
        val frames = 441
        val channels = 2
        val dataSize = frames * channels * 2
        val wav16 = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        wav16.put("RIFF".toByteArray(Charsets.US_ASCII))
        wav16.putInt(36 + dataSize)
        wav16.put("WAVE".toByteArray(Charsets.US_ASCII))
        wav16.put("fmt ".toByteArray(Charsets.US_ASCII))
        wav16.putInt(16)
        wav16.putShort(1)
        wav16.putShort(channels.toShort())
        wav16.putInt(44100)
        wav16.putInt(44100 * channels * 2)
        wav16.putShort((channels * 2).toShort())
        wav16.putShort(16)
        wav16.put("data".toByteArray(Charsets.US_ASCII))
        wav16.putInt(dataSize)
        for (i in 0 until frames * channels) wav16.putShort(((i % 64) * 200).toShort())

        val decoded = WavFileDecoder.decodeWithFloatBudgetOrNull(wav16.array(), maxFloatBytes = 1024L)
        assertNotNull(decoded)
        assertEquals(48000, decoded!!.sampleRate)
        assertEquals(2, decoded.channels)
        assertNull(decoded.pcmFloat)
        assertTrue(decoded.totalFrames in 478..482)

        val dataSize24 = frames * channels * 3
        val wav24 = ByteBuffer.allocate(44 + dataSize24).order(ByteOrder.LITTLE_ENDIAN)
        wav24.put("RIFF".toByteArray(Charsets.US_ASCII))
        wav24.putInt(36 + dataSize24)
        wav24.put("WAVE".toByteArray(Charsets.US_ASCII))
        wav24.put("fmt ".toByteArray(Charsets.US_ASCII))
        wav24.putInt(16)
        wav24.putShort(1)
        wav24.putShort(channels.toShort())
        wav24.putInt(44100)
        wav24.putInt(44100 * channels * 3)
        wav24.putShort((channels * 3).toShort())
        wav24.putShort(24)
        wav24.put("data".toByteArray(Charsets.US_ASCII))
        wav24.putInt(dataSize24)
        assertNull(WavFileDecoder.decodeWithFloatBudgetOrNull(wav24.array(), maxFloatBytes = 1024L))
    }
}
