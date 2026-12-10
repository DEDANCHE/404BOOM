package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.AntiAliasFilter
import com.dedanche.sp404companion.core.audio.DriveCharacter
import com.dedanche.sp404companion.core.audio.PostChainProcessor
import com.dedanche.sp404companion.core.audio.Tr505SampleBank
import com.dedanche.sp404companion.core.audio.Tr707SampleBank
import com.dedanche.sp404companion.core.audio.VintageDacDsp
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumPatch
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.VintageMode
import com.dedanche.sp404companion.core.audio.WavFileDecoder
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqEvent
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqPatternBin
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VintageDacDspTest {

    @Test
    fun damagedSamplesCannotPoisonTheDacReconstructionOrSynthesisFilterState() {
        val original = FloatArray(4096) { (0.32 * sin(it * .14)).toFloat() }
        val damaged = original.copyOf().apply { set(503, Float.NaN); set(917, Float.POSITIVE_INFINITY) }
        val clean = original.copyOf().apply { set(503, 0f); set(917, 0f) }
        for (rate in listOf(48000, 96000)) {
            for (sweep in listOf(0f, 3600f)) {
                val profile = VintageDacDsp.DacProfile(6500f, envSweepHz = sweep, poles = 4, drive = .12f, eqGainDb = 2f, eqFreqHz = 750f)
                val expected = clean.copyOf()
                val actual = damaged.copyOf()
                VintageDacDsp.processMachineDacInPlace(expected, rate, profile)
                VintageDacDsp.processMachineDacInPlace(actual, rate, profile)
                assertArrayEquals(expected, actual, 0f)
                assertTrue(rms(actual, 1300, actual.size) > .05)
                VintageDacDsp.applyVelocityInPlace(actual, rate, 0)
                assertTrue(actual.all { it == 0f })
            }
            for (filter in AntiAliasFilter.entries) {
                fun render(input: FloatArray): DoubleArray {
                    val chain = PostChainProcessor(.4, DriveCharacter.WAVEFOLD, VintageMode.VINTAGE_12BIT, filter, rate, 4)
                    return input.indices.mapNotNull { i ->
                        if (chain.step(i, input[i].toDouble())) chain.outputSample else null
                    }.toDoubleArray()
                }
                assertArrayEquals(render(clean), render(damaged), 0.0)
            }
        }
    }

    private fun rms(samples: FloatArray, start: Int, end: Int): Double {
        val from = start.coerceIn(0, samples.size)
        val to = end.coerceIn(from, samples.size)
        if (to <= from) return 0.0
        var sum = 0.0
        for (i in from until to) {
            val v = samples[i].toDouble()
            sum += v * v
        }
        return sqrt(sum / (to - from))
    }

    @Test
    fun hardwareVcaDecayPreservesHoldWindowDecaysTailAndGuardsNonFiniteParams() {
        val sr = 48_000
        val pcm = FloatArray(sr) { 1f }
        VintageDacDsp.applyHardwareVcaDecayInPlace(pcm, sr, decayMs = 140f, holdMs = 10f)
        val holdEnd = (0.010f * sr).toInt()
        for (i in 0 until holdEnd) {
            assertEquals(1f, pcm[i], 1e-6f)
        }
        assertTrue(pcm[holdEnd + 100] < 1f)
        assertTrue(pcm.last() < 0.01f)
        assertTrue(pcm.all { it.isFinite() })

        val guarded = FloatArray(512) { 0.5f }
        VintageDacDsp.applyHardwareVcaDecayInPlace(guarded, sr, decayMs = Float.NaN, holdMs = Float.NaN)
        assertTrue(guarded.all { it == 0.5f })

        val nanHold = FloatArray(512) { 0.5f }
        VintageDacDsp.applyHardwareVcaDecayInPlace(nanHold, sr, decayMs = 100f, holdMs = Float.NaN)
        assertTrue(nanHold.all { it.isFinite() && it <= 0.5f })
    }

    @Test
    fun resampleFloatReturnsDefensiveCopyWhenSampleRateMatches() {
        val source = floatArrayOf(0.1f, -0.2f, 0.3f, -0.4f)
        val out = WavFileDecoder.resampleFloat(source, channels = 1, sourceRate = 48_000, targetRate = 48_000)
        assertFalse(source === out)
        out[0] = 0.99f
        assertEquals(0.1f, source[0], 0f)
    }

    @Test
    fun tr505TomsTimbaleAndCrashHaveHardwareVcaDecayAt48kAnd96k() {
        val voiceIds = listOf(321, 324, 325, 326, 331)
        for (rate in listOf(48_000, 96_000)) {
            for (id in voiceIds) {
                val patch = VintageDrumPatch(presetId = id, machineId = Tr505SampleBank.MACHINE).validated()
                val rendered = Tr505SampleBank.render(patch, rate) {}
                assertTrue("TR-505 $id @ $rate non-empty", rendered.isNotEmpty())
                assertTrue("TR-505 $id @ $rate finite & bounded", rendered.all { it.isFinite() && abs(it) < 1f })
                val attackRms = rms(rendered, 0, rendered.size / 4)
                val tailRms = rms(rendered, (rendered.size * 3) / 4, rendered.size)
                assertTrue("TR-505 $id @ $rate attack non-silent", attackRms > 0.01)
                assertTrue(
                    "TR-505 $id @ $rate tail ($tailRms) should decay below attack ($attackRms)",
                    tailRms < attackRms * 0.55
                )
            }
        }
    }

    @Test
    fun tr707LowClockTomsDecayCleanlyAt48kAnd96k() {
        val (_, pads707) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.TR707_SAMPLES,
            Random(707),
            activePadIndices = (0..15).toSet()
        )
        val lowTomPatch = requireNotNull(pads707[8].vintageDrumPatch)
        assertEquals(12_500, Tr707SampleBank.clockHz(lowTomPatch.presetId))
        for (rate in listOf(48_000, 96_000)) {
            val rendered = Tr707SampleBank.render(lowTomPatch, rate) {}
            assertTrue(rendered.isNotEmpty())
            assertTrue(rendered.all { it.isFinite() && abs(it) < 1f })
            val attackRms = rms(rendered, 0, rendered.size / 4)
            val tailRms = rms(rendered, (rendered.size * 3) / 4, rendered.size)
            assertTrue(attackRms > 0.01)
            assertTrue(tailRms < attackRms * 0.5)
        }
    }

    @Test
    fun withoutBarsNeverLeavesSingleTickGatedNoteForBinExport() {
        val barTicks = 1920
        val pattern = SeqPattern(
            bars = 2,
            beats = 4,
            events = listOf(
                SeqEvent(
                    tick = barTicks - 1,
                    sound = SeqAddress(0, 0),
                    velocity = 100,
                    duration = 240,
                    gate = true
                )
            )
        )
        val cropped = requireNotNull(pattern.withoutBars(setOf(1)))
        assertEquals(1, cropped.events.size)
        assertEquals(1, cropped.events[0].duration)
        assertFalse(cropped.events[0].gate)
        val encoded = SeqPatternBin.encode(cropped)
        assertTrue(encoded.isNotEmpty())
    }

    private fun twoPoleHpf2500Rms(samples: FloatArray, start: Int, sampleRate: Int): Double {
        if (start >= samples.size - 4) return 0.0
        val w0 = 2.0 * Math.PI * 2500.0 / sampleRate
        val cosW0 = kotlin.math.cos(w0)
        val alpha = kotlin.math.sin(w0) / (2.0 * 0.7071)
        val a0 = 1.0 + alpha
        val b0 = ((1.0 + cosW0) * 0.5) / a0
        val b1 = (-(1.0 + cosW0)) / a0
        val b2 = b0
        val a1 = (-2.0 * cosW0) / a0
        val a2 = (1.0 - alpha) / a0
        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0
        var sumSq = 0.0
        var count = 0
        for (i in samples.indices) {
            val x0 = samples[i].toDouble()
            val y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x0
            y2 = y1
            y1 = y0
            if (i >= start) {
                sumSq += y0 * y0
                count++
            }
        }
        return if (count > 0) sqrt(sumSq / count) else 0.0
    }

    @Test
    fun tonalOldBankTomsHaveCleanHighFrequencyBodyAt96k() {
        val sr = 96_000
        val bodyStart = (0.045 * sr).toInt()
        val cases = mutableListOf<Triple<String, FloatArray, Double>>()

        val (_, pads707) = VintageDrumSynth.generateRandomKit(VintageDrumGenre.TR707_SAMPLES, Random(707), (0..15).toSet())
        for (idx in listOf(8, 9, 10)) {
            val patch = requireNotNull(pads707[idx].vintageDrumPatch)
            cases.add(Triple("TR-707 pad $idx", Tr707SampleBank.render(patch, sr) {}, 0.016))
        }
        for (id in listOf(324, 325, 326)) {
            val patch = VintageDrumPatch(presetId = id, machineId = Tr505SampleBank.MACHINE).validated()
            cases.add(Triple("TR-505 $id", Tr505SampleBank.render(patch, sr) {}, 0.016))
        }
        cases.add(
            Triple(
                "TR-505 Timbale 321",
                Tr505SampleBank.render(VintageDrumPatch(presetId = 321, machineId = Tr505SampleBank.MACHINE).validated(), sr) {},
                0.11
            )
        )
        val (_, padsLm2) = VintageDrumSynth.generateRandomKit(VintageDrumGenre.LM2_SAMPLES, Random(82), (0..15).toSet())
        for (idx in listOf(8, 9, 10)) {
            val patch = requireNotNull(padsLm2[idx].vintageDrumPatch)
            cases.add(Triple("LM-2 pad $idx", com.dedanche.sp404companion.core.audio.LinnDrumSampleBank.render(patch, sr) {}, 0.025))
        }
        val (_, padsDmx) = VintageDrumSynth.generateRandomKit(VintageDrumGenre.DMX_SAMPLES, Random(81), (0..15).toSet())
        for (idx in listOf(8, 9)) {
            cases.add(
                Triple(
                    "DMX pad $idx",
                    com.dedanche.sp404companion.core.audio.OberheimSampleBank.render(requireNotNull(padsDmx[idx].vintageDrumPatch), sr) {},
                    0.025
                )
            )
        }
        val (_, padsRz1) = VintageDrumSynth.generateRandomKit(VintageDrumGenre.RZ1_SAMPLES, Random(86), (0..15).toSet())
        cases.add(
            Triple(
                "RZ-1 pad 8",
                com.dedanche.sp404companion.core.audio.Rz1SampleBank.render(requireNotNull(padsRz1[8].vintageDrumPatch), sr) {},
                0.035
            )
        )
        val (_, pads626) = VintageDrumSynth.generateRandomKit(VintageDrumGenre.TR626_SAMPLES, Random(626), (0..15).toSet())
        for (idx in listOf(8, 9, 10)) {
            cases.add(
                Triple(
                    "TR-626 pad $idx",
                    com.dedanche.sp404companion.core.audio.Tr626SampleBank.render(requireNotNull(pads626[idx].vintageDrumPatch), sr) {},
                    0.025
                )
            )
        }

        for ((label, audio, maxRatio) in cases) {
            assertTrue("$label non-empty", audio.isNotEmpty())
            assertTrue("$label finite & < 1f", audio.all { it.isFinite() && abs(it) < 1f })
            val bodyRms = rms(audio, bodyStart, audio.size)
            assertTrue("$label body non-silent ($bodyRms)", bodyRms > 0.01)
            val hpRms = twoPoleHpf2500Rms(audio, bodyStart, sr)
            val ratio = hpRms / bodyRms
            assertTrue("$label HF hiss ratio $ratio should be < $maxRatio", ratio < maxRatio)
        }
    }
}
