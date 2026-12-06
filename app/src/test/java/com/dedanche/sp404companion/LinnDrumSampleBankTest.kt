package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.DrumVoice
import com.dedanche.sp404companion.core.audio.LinnDrumSampleBank
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.hatPriority
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinnDrumSampleBankTest {
    @Test
    fun factoryKitPlaysAllSixteenPadsWithStableRecipes() {
        val genre = VintageDrumGenre.LM2_SAMPLES
        val (_, pads) = VintageDrumSynth.generateRandomKit(genre, Random(1))
        val (_, recipes) = VintageDrumSynth.generateRandomKit(genre, Random(2), emptySet())
        assertEquals(16, pads.size)
        pads.zip(recipes).forEach { (pad, recipe) ->
            val patch = requireNotNull(pad.vintageDrumPatch)
            assertTrue(patch.usesSampleBank)
            assertEquals(1, patch.machineId)
            assertEquals(0f, patch.pitchSemitones, 0f)
            assertEquals(1f, patch.level, 0f)
            assertEquals(patch, recipe.vintageDrumPatch)
            assertTrue(pad.pcm.any { abs(it.toInt()) > 100 })
            assertTrue(pad.pcm.none { it == Short.MIN_VALUE || it == Short.MAX_VALUE })
            assertTrue(recipe.pcm.isEmpty())
        }
        assertTrue(pads[0].name.endsWith("KICK"))
        assertTrue(pads[3].name.endsWith("CLAP"))
        assertEquals(2, pads[4].hatPriority())
        assertEquals(1, pads[6].hatPriority())
        assertEquals(DrumVoice.COWBELL, VintageDrumSynth.sampleDrumVoice(pads[11].vintageDrumPatch!!.presetId))
    }

    @Test
    fun tuningChangesOnlyTheOriginalVariableClocks() {
        val genre = VintageDrumGenre.LM2_SAMPLES
        val (_, pads) = VintageDrumSynth.generateRandomKit(genre, Random(1), emptySet())
        val patches = pads.map { requireNotNull(it.vintageDrumPatch) }
        assertEquals(listOf(1, 2, 5, 8, 9, 10, 12), patches.indices.filter { patches[it].hasSampleTuning })
        assertEquals(LinnDrumSampleBank.tuningKnob(patches[2].presetId), LinnDrumSampleBank.tuningKnob(patches[5].presetId))
        assertFalse(LinnDrumSampleBank.sharesLevel(patches[2].presetId, patches[5].presetId))
        val kick = patches[0]
        assertEquals(kick, kick.copy(pitchSemitones = 5f, modernMode = true, reverse = true).validated())
        val lowTom = patches[10]
        assertEquals(LinnDrumSampleBank.TUNING_LIMIT, lowTom.copy(pitchSemitones = 20f).validated().pitchSemitones, 0f)
        assertEquals(-LinnDrumSampleBank.TUNING_LIMIT, lowTom.copy(pitchSemitones = -20f).validated().pitchSemitones, 0f)
        assertTrue(VintageDrumSynth.render(lowTom.copy(pitchSemitones = 5f)).size < VintageDrumSynth.render(lowTom).size)
        assertEquals(genre, VintageDrumSynth.factoryBank(VintageDrumGenre.LM2_TRAP.machineGroup))
        assertFalse(VintageDrumGenre.LM2_TRAP in VintageDrumSynth.factoryBanks)
    }

    @Test
    fun closedHatHasTheOriginalDecayControl() {
        val (_, pads) = VintageDrumSynth.generateRandomKit(VintageDrumGenre.LM2_SAMPLES, Random(1), emptySet())
        val closed = requireNotNull(pads[4].vintageDrumPatch)
        val open = requireNotNull(pads[6].vintageDrumPatch)
        assertTrue(closed.hasSampleHatDecay)
        assertFalse(open.hasSampleHatDecay)
        val short = VintageDrumSynth.renderFloat(closed.copy(decayScale = 0f))
        val long = VintageDrumSynth.renderFloat(closed.copy(decayScale = 2f))
        assertEquals(short.size, long.size)
        val afterAttack = short.size / 4
        assertTrue(long.drop(afterAttack).sumOf { abs(it).toDouble() } > short.drop(afterAttack).sumOf { abs(it).toDouble() })
        assertEquals(1f, open.copy(decayScale = 2f).validated().decayScale, 0f)
    }
}
