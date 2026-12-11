package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.DrumPatch
import com.dedanche.sp404companion.core.audio.DrumVoice
import com.dedanche.sp404companion.core.audio.ExportDspMastering
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.SynthAudioCommon
import com.dedanche.sp404companion.core.audio.SynthesisRenderProfile
import com.dedanche.sp404companion.core.usb.ExportRateConverter
import com.dedanche.sp404companion.core.usb.Sp404LocalZipExporter
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Test
import org.junit.Assert.*

class ExportRateRegressionTest {
    private fun encodeReference(pad: KitPad, samples: FloatArray, format: WavBitFormat, channels: Int): ByteArray =
        Sp404UsbProtocol.floatPcmToWav(
            samples, format, format.exportSampleRate, channels,
            Sp404LocalZipExporter.padDitherSeed(pad.name, pad.padIndex, format, "", null)
        )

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
                val output = SynthesisRenderProfile.at(SynthesisRenderProfile.WIDEBAND) {
                    ExportRateConverter.halfRate(input, channels)
                }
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

    @Test fun highRatePcmPreviewUsesTheSameFirAndKeepsTheOddLastFrame() {
        val pcm = ShortArray(957 * 2) { i -> (sin(i * .15) * 19500).roundToInt().toShort() }
        val expected = ExportRateConverter.halfRate(FloatArray(pcm.size) { pcm[it].toFloat() }, 2)
        val preview = ExportRateConverter.halfRatePcm16(pcm, 2)
        assertEquals(958, preview.size)
        for (i in preview.indices) assertTrue(abs(expected[i].roundToInt() - preview[i]) <= 1)
    }

    @Test fun conversionPreserves20kHzAndRejectsNearNyquistImages() {
        val source = FloatArray(9600 * 2) { i ->
            val hz = if (i % 2 == 0) 20_000.0 else 24_500.0
            sin(2 * PI * hz * (i / 2) / 96000).toFloat()
        }
        val reduced = ExportRateConverter.halfRate(source, 2)
        val interior = 128 until reduced.size / 2 - 128
        fun rms(channel: Int) = sqrt(interior.sumOf {
            val x = reduced[it * 2 + channel].toDouble()
            x * x
        } / interior.count())
        assertEquals(1.0 / sqrt(2.0), rms(0), .002)
        assertTrue("24.5 kHz folded RMS ${rms(1)}", rms(1) < .00013)

        val input = FloatArray(4800) { sin(2 * PI * 22_000 * it / 48000).toFloat() }
        val expanded = ExportRateConverter.doubleRate(input, 1)
        fun amplitude(hz: Double): Double {
            val range = 192 until expanded.size - 192
            val sum = range.sumOf { expanded[it] * sin(2 * PI * hz * it / 96000) }
            return abs(2.0 * sum / range.count())
        }
        assertTrue(amplitude(22000.0) > .99)
        assertTrue(amplitude(26000.0) < .003)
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
        val direct16 = encodeReference(pad, source, WavBitFormat.PCM_16BIT, 1)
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

    @Test fun stereoExportsWidenTheFloatSourceWithoutFallingBackToMonoPcm() {
        val source = FloatArray(4096) { (0.000013 * sin(it * 0.7)).toFloat() }
        val pad = KitPad(7, "Mono float", ShortArray(source.size)).withFloatAudio(source)
        val stereo = SynthAudioCommon.renderStereoFromMonoFloat(pad, source)
        val wavs = Sp404LocalZipExporter.encodePadWavs(pad, listOf(pad), WavBitFormat.exportFormats, true, null)
        for (format in WavBitFormat.exportFormats) {
            val samples = if (format == WavBitFormat.PCM_24BIT) ExportRateConverter.doubleRate(stereo, 2) else stereo
            val wav = wavs.getValue(format)
            assertArrayEquals(encodeReference(pad, samples, format, 2), wav)
            assertTrue(wav.copyOfRange(44, wav.size).any { it != 0.toByte() })
        }

        val storedStereo = ShortArray(source.size * 2) { if (it % 2 == 0) -1000 else 330 }
        val realStereoPad = pad.copy(stereoPcm = storedStereo)
        val wav16 = Sp404LocalZipExporter.encodePadWavs(
            realStereoPad, listOf(realStereoPad), listOf(WavBitFormat.PCM_16BIT), true, null
        ).getValue(WavBitFormat.PCM_16BIT)
        assertArrayEquals(Sp404UsbProtocol.pcmToStandardWav(storedStereo, channels = 2), wav16)
    }

    @Test fun proceduralFilesComeFromTheSameNativeFloatMaster() {
        val pad = KitPad(3, "Snare", shortArrayOf(123), drumPatch = DrumPatch.default(DrumVoice.SNARE))
        val pads = listOf(pad)
        val (master, ch) = KitShaper.resolvePadFloatForExport(pad, pads, null, exportStereo = true)
        assertEquals(2, ch)
        assertTrue(master.size > 2 * pad.pcm.size)
        val wavs = Sp404LocalZipExporter.encodePadWavs(pad, pads, WavBitFormat.exportFormats, true, null)
        val wav24 = wavs.getValue(WavBitFormat.PCM_24BIT)
        val wav16 = wavs.getValue(WavBitFormat.PCM_16BIT)
        assertArrayEquals(encodeReference(pad, master, WavBitFormat.PCM_24BIT, ch), wav24)
        assertArrayEquals(
            encodeReference(pad, ExportRateConverter.halfRate(master, ch), WavBitFormat.PCM_16BIT, ch),
            wav16
        )
    }

    @Test fun identicalAudioHasRepeatableDitherPerPadAndDecorrelationAcrossPadsAndBanks() {
        val source = FloatArray(16384) { 0.125f }
        val pad = KitPad(0, "Identical pad", ShortArray(source.size), preserveRenderedAudio = true)
            .withFloatAudio(source)
        val formats = WavBitFormat.exportFormats
        fun encode(index: Int, bank: String, formats: List<WavBitFormat>) =
            Sp404LocalZipExporter.encodePadWavs(pad, listOf(pad), formats, false, null, bank, index)
        val first = encode(0, "A/MDL", formats)
        val nextPad = encode(1, "A/MDL", formats)
        val nextBank = encode(0, "B/MDL", formats)
        for (format in formats) {
            val wav = first.getValue(format)
            assertArrayEquals(wav, encode(0, "A/MDL", listOf(format)).getValue(format))
            val firstNoise = ditherResidual(wav, format)
            for (other in listOf(nextPad, nextBank)) {
                val secondNoise = ditherResidual(other.getValue(format), format)
                val firstMean = firstNoise.average()
                val secondMean = secondNoise.average()
                var cross = 0.0
                var powerA = 0.0
                var powerB = 0.0
                for (i in firstNoise.indices) {
                    val a = firstNoise[i] - firstMean
                    val b = secondNoise[i] - secondMean
                    cross += a * b
                    powerA += a * a
                    powerB += b * b
                }
                val correlation = cross / sqrt(powerA * powerB)
                assertTrue("$format dither correlation between distinct pads: $correlation", abs(correlation) < 0.05)
            }
        }
    }

    private fun ditherResidual(wav: ByteArray, format: WavBitFormat): DoubleArray {
        val data = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        val bytesPerSample = format.bitsPerSample / 8
        val fullScale = 1 shl (format.bitsPerSample - 1)
        return DoubleArray(data.getInt(40) / bytesPerSample) { frame ->
            val i = 44 + frame * bytesPerSample
            val sample = if (format == WavBitFormat.PCM_16BIT) data.getShort(i).toInt() else {
                (wav[i + 2].toInt() shl 16) or ((wav[i + 1].toInt() and 255) shl 8) or (wav[i].toInt() and 255)
            }
            sample - 0.125 * fullScale
        }
    }

    @Test fun limitingKeepsStereoLinkedAndLeavesQuantizerHeadroomAcrossLookaheadWindows() {
        val source = FloatArray(1800 * 2) { i ->
            val frame = i / 2
            val level = if (frame % 227 in 70..90 || frame == 1799) 0.94 else 0.19
            val sample = if (frame % 4 < 2) level else -level
            (if (i % 2 == 0) sample else -sample / 4).toFloat()
        }
        val limited = ExportDspMastering.limitTruePeakFloat(source, 2, 96000)
        for (i in limited.indices step 2) assertEquals(-limited[i] / 4, limited[i + 1], 0f)

        fun checkWavPeak(format: WavBitFormat) {
            val wav = Sp404UsbProtocol.floatPcmToWav(source, format, format.exportSampleRate, 2)
            val data = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
            fun at(frame: Int): Double {
                if (frame !in 0 until source.size / 2) return 0.0
                return if (format == WavBitFormat.PCM_16BIT) {
                    data.getShort(44 + frame * 4) / 32768.0
                } else {
                    val i = 44 + frame * 6
                    ((wav[i + 2].toInt() shl 16) or ((wav[i + 1].toInt() and 255) shl 8) or (wav[i].toInt() and 255)) / 8388608.0
                }
            }
            val peak = referenceTruePeak(source.size / 2, ::at)
            assertTrue("$format output peak was $peak", peak in 0.86..10.0.pow(-1.0 / 20.0))
        }
        WavBitFormat.exportFormats.forEach(::checkWavPeak)
    }

    @Test fun encodedWavLimitsTheIntersampleSineMissedByCubicInterpolation() {
        val ceiling = 10.0.pow(-1.0 / 20.0)
        for (format in WavBitFormat.exportFormats) {
            val rate = format.exportSampleRate
            val frames = rate / 20
            for (relativeFrequency in listOf(0.25, 0.375, 0.475)) {
                val signal = FloatArray(frames) { i ->
                    val fade = minOf(1.0, minOf(i, frames - 1 - i) / (rate * 0.01))
                    (0.99 * fade * sin(2 * PI * relativeFrequency * i + PI / 4)).toFloat()
                }
                val wav = Sp404UsbProtocol.floatPcmToWav(signal, format, rate, 1)
                val data = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
                val peak = referenceTruePeak(frames) { frame ->
                    if (format == WavBitFormat.PCM_16BIT) {
                        data.getShort(44 + 2 * frame) / 32768.0
                    } else {
                        val i = 44 + 3 * frame
                        ((wav[i + 2].toInt() shl 16) or
                            ((wav[i + 1].toInt() and 255) shl 8) or (wav[i].toInt() and 255)) / 8388608.0
                    }
                }
                assertTrue("$format at ${rate * relativeFrequency} Hz produced a peak of $peak",
                    peak in 0.86..ceiling)
            }
        }
    }
}

/** Independent, longer Blackman-sinc reconstruction on a finer grid than the production meter. */
internal fun referenceTruePeak(frames: Int, sampleAt: (Int) -> Double): Double {
    val radius = 96
    val phases = 16
    val samples = DoubleArray(frames, sampleAt)
    var peak = samples.maxOf { abs(it) }
    for (phase in 1 until phases) {
        val offset = phase.toDouble() / phases
        val weights = DoubleArray(2 * radius) { i ->
            val t = (i - radius + 1 - offset) * PI
            val window = 0.42 + 0.5 * cos(t / radius) + 0.08 * cos(2 * t / radius)
            sin(t) / t * window
        }
        val sum = weights.sum()
        for (i in weights.indices) weights[i] /= sum
        for (center in -radius until frames + radius - 1) {
            val start = center - radius + 1
            var value = 0.0
            for (i in maxOf(0, -start) until minOf(weights.size, frames - start)) {
                value += weights[i] * samples[start + i]
            }
            peak = maxOf(peak, abs(value))
        }
    }
    return peak
}
