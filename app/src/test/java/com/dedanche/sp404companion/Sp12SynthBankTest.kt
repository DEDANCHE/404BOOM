package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.OfflineRenderRate
import com.dedanche.sp404companion.core.audio.Sp12SampleBank
import com.dedanche.sp404companion.core.audio.Sp12SynthBank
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

class Sp12SynthBankTest {
    @Test
    fun twoSynthKitsKeepTheOriginalSp12BankDistinctAndCoverAllSources() {
        assertTrue(Sp12SynthBank.FIRST_ID >= Sp12SampleBank.FIRST_ID + Sp12SampleBank.VOICE_COUNT)
        assertEquals(
            listOf(VintageDrumGenre.SP12_SYNTH_A, VintageDrumGenre.SP12_SYNTH_B),
            VintageDrumSynth.menuBanksFor(VintageMachineGroup.SP12_SYNTH)
        )
        assertEquals(
            Sp12SynthBank.FIRST_ID + Sp12SynthBank.VOICE_COUNT,
            VintageDrumSynth.PRESET_COUNT
        )

        val seen = mutableSetOf<Int>()
        for (genre in listOf(VintageDrumGenre.SP12_SYNTH_A, VintageDrumGenre.SP12_SYNTH_B)) {
            val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                genre,
                Random(1200),
                setOf(0, 2, 14)
            )
            assertEquals(genre, resolved)
            assertEquals(16, pads.size)
            assertEquals(listOf(0, 2, 14), pads.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
            for ((index, pad) in pads.withIndex()) {
                val patch = requireNotNull(pad.vintageDrumPatch)
                assertTrue(patch.usesSampleBank)
                assertTrue(patch.hasNativePitch)
                assertTrue(patch.isSp12Voice)
                assertEquals("SP-12 SYNTH", VintageDrumSynth.presetInfo(patch.presetId).machineTag)
                seen += patch.presetId
            }
        }
        assertEquals(24, seen.map { it - Sp12SynthBank.FIRST_ID }.distinct().size)
        assertTrue(seen.all(Sp12SynthBank::contains))
        assertTrue(seen.all { it !in Sp12SampleBank.FIRST_ID until Sp12SampleBank.FIRST_ID + Sp12SampleBank.VOICE_COUNT })
    }

    @Test
    fun everySp12SynthVoiceUsesA12BitVirtualDacAndNativeClock() {
        for (index in 0 until Sp12SynthBank.VOICE_COUNT) {
            val id = Sp12SynthBank.FIRST_ID + index
            val dac = Sp12SynthBank.eprom(id)
            assertTrue("voice $id must fit in signed 12-bit", dac.all {
                it.isFinite() && abs(it) <= 1f
                        && abs(it * 2048f - kotlin.math.round(it * 2048f).toFloat()) < 1e-4f
            })
            assertEquals(26_042, Sp12SynthBank.clock(id))
        }
    }

    @Test
    fun sp12SynthPitchAndSeedBehaviorStayIndependentFromTheOriginalSamples() {
        val bass = VintageDrumPatch(
            presetId = Sp12SynthBank.FIRST_ID,
            machineId = Sp12SynthBank.MACHINE,
            level = 1f
        )
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val base = VintageDrumSynth.renderFloat(bass)
            val up = VintageDrumSynth.renderFloat(bass.copy(pitchSemitones = 5f))
            val down = VintageDrumSynth.renderFloat(bass.copy(pitchSemitones = -5f))
            assertTrue(base.isNotEmpty())
            assertTrue(up.size < base.size)
            assertTrue(down.size > base.size)
        }

        val shakerId = Sp12SynthBank.FIRST_ID + 16
        val a = Sp12SynthBank.eprom(shakerId)
        val b = Sp12SynthBank.eprom(shakerId, seed = 7)
        assertNotEquals(a.toList(), b.toList())
        val energy = { x: FloatArray -> x.sumOf { it.toDouble() * it } }
        assertTrue(abs(10 * log10(energy(a) / energy(b))) < 1.5)
    }
}
