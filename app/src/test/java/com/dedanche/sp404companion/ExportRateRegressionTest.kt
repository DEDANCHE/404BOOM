package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.usb.ExportRateConverter
import com.dedanche.sp404companion.core.usb.Sp404LocalZipExporter
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Test
import org.junit.Assert.*

class ExportRateRegressionTest {
    @Test fun downsamplingMatchesClampedFirAtBoundariesAndInTheInterior() {
        val radius = 31
        val taps = DoubleArray(2 * radius + 1) { i ->
            val x = i - radius
            val sinc = if (x == 0) 0.43 else sin(PI * 0.43 * x) / (PI * x)
            val u = x.toDouble() / (radius + 1)
            val window = 0.42 + 0.5 * cos(PI * u) + 0.08 * cos(2.0 * PI * u)
            sinc * window
        }.let { raw -> val sum = raw.sum(); DoubleArray(raw.size) { raw[it] / sum } }
        for (channels in 1..2) {
            for (frames in listOf(0, 1, 2, 31, 62, 63, 64, 65, 511, 2048)) {
                val input = FloatArray(frames * channels) { i ->
                    if (i % 67 == 0) Float.NaN else (sin(i * 0.17) * cos(i * 0.03)).toFloat()
                }
                val expected = IntArray((frames / 2 + frames % 2) * channels) { index ->
                    val center = (index / channels) * 2
                    val ch = index % channels
                    var sum = 0.0
                    for (tap in taps.indices) {
                        val src = (center + tap - radius).coerceIn(0, frames - 1)
                        val sample = input[src * channels + ch]
                        sum += (if (sample.isFinite()) sample.toDouble() else 0.0) * taps[tap]
                    }
                    sum.toFloat().toRawBits()
                }
                val output = ExportRateConverter.halfRate(input, channels)
                assertArrayEquals(expected, IntArray(output.size) { output[it].toRawBits() })
            }
        }
    }

    @Test fun supportedFormatsAndMigration() {
        assertEquals(listOf(WavBitFormat.PCM_16BIT, WavBitFormat.PCM_24BIT), WavBitFormat.exportFormats)
        assertEquals(setOf(WavBitFormat.PCM_24BIT), WavBitFormat.normalizeExports(setOf(WavBitFormat.FLOAT_32BIT)))
    }

    @Test fun floatDecimationRejectsFrequenciesAboveThe48kNyquistLimit() {
        val source = FloatArray(9600 * 2) { sample ->
            val hz = if (sample % 2 == 0) 12_000.0 else 31_000.0
            sin(2 * PI * hz * (sample / 2) / 96_000.0).toFloat()
        }
        val downsampled = ExportRateConverter.halfRate(source, 2)
        val interior = 64 until downsampled.size / 2 - 64
        val rms = (0..1).map { channel ->
            sqrt(interior.sumOf { frame -> downsampled[frame * 2 + channel].toDouble().let { it * it } } / interior.count())
        }
        assertEquals(1.0 / sqrt(2.0), rms[0], 0.001)
        assertTrue("31 kHz image RMS = ${rms[1]}", rms[1] < 0.0002)
    }
    @Test fun monoAndStereoPreserveDurationAndChannels() {
        for (ch in 1..2) {
            val input = FloatArray(480 * ch) { if (it % ch == 0) .2f else -.3f }
            val output = ExportRateConverter.doubleRate(input, ch)
            assertEquals(input.size * 2, output.size)
            output.forEachIndexed { i, sample -> assertEquals(input[i % ch], sample, 1e-6f) }
            val wav = Sp404UsbProtocol.floatPcmToWav(output, WavBitFormat.PCM_24BIT, 96000, ch)
            val header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(96000, header.getInt(24))
            assertEquals(24, header.getShort(34).toInt())
            assertEquals(ch, header.getShort(22).toInt())
            assertEquals(96000 * ch * 3, header.getInt(28))
            assertEquals(output.size * 3, header.getInt(40))
        }
    }

    @Test fun pcmDitherLeavesMutedChannelsAndDigitalSilenceAtZero() {
        val source = FloatArray(4096 * 2) { sample ->
            val frame = sample / 2
            if (sample % 2 == 0 && frame in 64 until 4000) {
                (0.25 * sin(frame * 0.11) + 0.0001).toFloat()
            } else if (sample % 2 == 1 && frame in 64 until 4000) 1e-10f else 0f
        }
        for (format in WavBitFormat.exportFormats) {
            val wav = Sp404UsbProtocol.floatPcmToWav(source, format, format.exportSampleRate, 2)
            val bytesPerSample = format.bitsPerSample / 8
            for (sample in source.indices) {
                if (abs(source[sample]) < 1e-8f) {
                    for (byte in 0 until bytesPerSample) assertEquals(0, wav[44 + sample * bytesPerSample + byte].toInt())
                }
            }
            assertTrue(wav.copyOfRange(44, wav.size).any { it != 0.toByte() })
        }
    }

    @Test fun storedFloatIsQuantizedDirectlyForBothPcmFiles() {
        val formats = WavBitFormat.exportFormats
        val source = FloatArray(4096) { (0.000013 * sin(it * 0.7)).toFloat() }
        val pad = KitPad(0, "Quiet float", ShortArray(source.size), preserveRenderedAudio = true).withFloatAudio(source)
        val both = Sp404LocalZipExporter.encodePadWavs(pad, listOf(pad), formats, false, null)
        for (format in formats) {
            val single = Sp404LocalZipExporter.encodePadWavs(pad, listOf(pad), listOf(format), false, null)
            assertArrayEquals(single.getValue(format), both.getValue(format))
        }
        val direct16 = Sp404UsbProtocol.floatPcmToWav(source, WavBitFormat.PCM_16BIT, 48000, 1)
        assertArrayEquals(direct16, both.getValue(WavBitFormat.PCM_16BIT))
        assertTrue(direct16.copyOfRange(44, direct16.size).any { it != 0.toByte() })
        val wav24 = both.getValue(WavBitFormat.PCM_24BIT)
        assertTrue((44 until wav24.size step 3).any { wav24[it] != 0.toByte() })
    }

    @Test fun stored16BitRemainsBitExactIn16BitExport() {
        val pcm = shortArrayOf(Short.MIN_VALUE, -1, 0, 1, Short.MAX_VALUE)
        val pad = KitPad(0, "PCM 16", pcm, preserveRenderedAudio = true)
        val wav = Sp404LocalZipExporter.encodePadWavs(
            pad, listOf(pad), listOf(WavBitFormat.PCM_16BIT), false, null
        ).getValue(WavBitFormat.PCM_16BIT)
        val data = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertArrayEquals(pcm, ShortArray(pcm.size) { data.getShort(44 + it * Short.SIZE_BYTES) })
    }
}
