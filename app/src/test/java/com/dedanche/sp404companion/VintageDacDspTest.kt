package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.AntiAliasFilter
import com.dedanche.sp404companion.core.audio.DriveCharacter
import com.dedanche.sp404companion.core.audio.PostChainProcessor
import com.dedanche.sp404companion.core.audio.VintageDacDsp
import com.dedanche.sp404companion.core.audio.VintageMode
import com.dedanche.sp404companion.core.audio.WavFileDecoder
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqEvent
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqPatternBin
import kotlin.math.sin
import kotlin.math.sqrt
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


}
