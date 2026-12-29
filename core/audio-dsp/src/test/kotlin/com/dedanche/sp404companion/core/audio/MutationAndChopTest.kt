package com.dedanche.sp404companion.core.audio

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class MutationAndChopTest {
    private val source = KitPad(0, "Kick", shortArrayOf(1, 2), drumPatch =
        DrumPatch.default(DrumVoice.KICK).copy(rhythmModel = VaRhythmModel.SDSV, bridgeMix = 0f).validated())

    @Test fun targetedDecayPreservesExcitationAndTuning() {
        val edited = requireNotNull(PadMutation.edit(source, MutationTarget.TAIL, 2, Random(45), null))
        val q = requireNotNull(edited.drumPatch)
        val p = requireNotNull(source.drumPatch)
        assertNotEquals(p.decayMs, q.decayMs)
        assertEquals(p, q.copy(decayMs = p.decayMs, noiseDecayMs = p.noiseDecayMs))
        assertTrue(edited.pcm.isEmpty())
        assertNull(PadMutation.edit(edited, MutationTarget.RESTORE, 1, Random(1), null))
        val restored = requireNotNull(PadMutation.edit(edited, MutationTarget.RESTORE, 1, Random(1), source))
        assertArrayEquals(source.pcm, restored.pcm)
        assertNotSame(source.pcm, restored.pcm)
        val mid = requireNotNull(PadMutation.edit(edited, MutationTarget.MORPH, 2, Random(1), source))
        val decay = requireNotNull(mid.drumPatch).decayMs
        assertTrue(decay > minOf(p.decayMs, q.decayMs) && decay < maxOf(p.decayMs, q.decayMs))
    }

    @Test fun slicePlanPreservesOrderReverseGainAndBounds() {
        val samples = ShortArray(2400) { if (it < 1200) 1024 else 8192 }
        for (high in listOf(null, FloatArray(samples.size) { samples[it] / 32768f })) {
            val audio = DecodedAudio(samples, 1, 48000, samples.size, 50L, floatArrayOf(), high)
            val plan = SampleSlicer.Plan(audio, "cut", listOf(0, 1200, 2400), setOf(1),
                listOf(1, 0), MasterColorMode.CLEAN, 1, 0f, false)
            assertTrue(plan.markersCsv(123).contains("1,2,1200,2400,48000,true,123,false"))
            val loud = plan.render(0) {}.pcm
            val soft = plan.render(1) {}.pcm
            assertEquals(8192, loud[300].toInt())
            assertEquals(1024, soft[300].toInt())
            assertEquals(0, loud.first().toInt())
            assertEquals(0, soft.last().toInt())
        }
    }

    @Test fun quietOpeningSurvivesSliceLimit() {
        val audio = FloatArray(48000)
        for (hit in 0..7) for (j in 0 until 180)
            audio[hit * 6000 + j] = if (hit == 0) .25f else .9f
        val frames = SampleSlicer.detectTransientFrames(audio, maxSlices = 3)
        assertEquals(3, frames.size)
        assertEquals(0, frames.first())
    }
}
