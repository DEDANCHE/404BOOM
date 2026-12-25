package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.DrumulatorHardware
import com.dedanche.sp404companion.core.audio.DrumulatorSynthBank
import com.dedanche.sp404companion.core.audio.OfflineRenderRate
import com.dedanche.sp404companion.core.audio.Tr626SynthBank
import com.dedanche.sp404companion.core.audio.Tr606SynthBank
import com.dedanche.sp404companion.core.audio.Ddd1SynthBank
import com.dedanche.sp404companion.core.audio.Tr727SynthBank
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumPatch
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.VintageMachineGroup
import kotlin.math.abs
import kotlin.math.log10
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrumulatorSynthBankTest {
    @Test
    fun allSixSynthKitGenresCoverNinetySixVoices() {
        val genres = listOf(
            VintageDrumGenre.DRUMULATOR_SYNTH_STOCK,
            VintageDrumGenre.DRUMULATOR_SYNTH_ROCK,
            VintageDrumGenre.DRUMULATOR_SYNTH_JAZZ,
            VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC1,
            VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC2,
            VintageDrumGenre.DRUMULATOR_SYNTH_ALTERNATIVE
        )
        assertEquals(genres, VintageDrumSynth.menuBanksFor(VintageMachineGroup.DRUMULATOR_SYNTH))
        assertEquals(96, DrumulatorSynthBank.VOICE_COUNT)
        assertEquals(
            Tr606SynthBank.FIRST_ID + Tr606SynthBank.VOICE_COUNT,
            VintageDrumSynth.PRESET_COUNT
        )
        val seen = mutableSetOf<Int>()
        genres.forEachIndexed { kit, genre ->
            val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                genre,
                Random(1985 + kit),
                setOf(0, 5, 15)
            )
            assertEquals(genre, resolved)
            assertEquals(16, pads.size)
            assertEquals(listOf(0, 5, 15), pads.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
            pads.forEach { pad ->
                val patch = requireNotNull(pad.vintageDrumPatch)
                assertTrue(patch.isMachineVoice)
                assertEquals(DrumulatorSynthBank.MACHINE, patch.machineId)
                assertEquals("DRUMULATOR SYNTH", VintageDrumSynth.presetInfo(patch.presetId).machineTag)
                seen += patch.presetId
            }
        }
        assertEquals(96, seen.size)
        assertTrue(seen.all(DrumulatorSynthBank::contains))
        assertTrue(seen.none(DrumulatorHardware::contains))
    }

    @Test
    fun everySynthVoiceUsesTheDrumulatorMuLawDACCurve() {
        for (index in 0 until DrumulatorSynthBank.VOICE_COUNT) {
            val id = DrumulatorSynthBank.FIRST_ID + index
            val dac = DrumulatorSynthBank.eprom(id)
            assertTrue(dac.isNotEmpty())
            assertTrue(dac.all { it.isFinite() && abs(it) <= 1f })
            assertTrue(dac.all {
                abs(DrumulatorHardware.encodeMuLaw(it) - it) < 1e-5f
            })
            assertEquals(26_042, DrumulatorSynthBank.clock(id))
        }
    }

    @Test
    fun seedAndStablePlaybackRemainIndependentOfOriginalPresets() {
        val patch = VintageDrumPatch(
            presetId = DrumulatorSynthBank.FIRST_ID,
            machineId = DrumulatorSynthBank.MACHINE,
            level = 1f
        )
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val base = VintageDrumSynth.renderFloat(patch)
            assertTrue(base.isNotEmpty())
        }
        val id = DrumulatorSynthBank.FIRST_ID + 3
        val a = DrumulatorSynthBank.eprom(id)
        val b = DrumulatorSynthBank.eprom(id, seed = 7)
        assertNotEquals(a.toList(), b.toList())
        val energy = { x: FloatArray -> x.sumOf { it.toDouble() * it } }
        assertTrue(abs(10 * log10(energy(a) / energy(b))) < 1.5)
    }
}
