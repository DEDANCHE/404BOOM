package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.Tr505SampleBank
import com.dedanche.sp404companion.core.audio.Tr707SampleBank
import com.dedanche.sp404companion.core.audio.VintageDacDsp
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumPatch
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.WavFileDecoder
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqEvent
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqPatternBin
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VintageDacDspTest {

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
                    tailRms < attackRms * 0.45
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
}
