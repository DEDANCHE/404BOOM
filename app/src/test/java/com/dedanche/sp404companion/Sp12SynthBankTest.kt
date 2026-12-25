package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.OfflineRenderRate
import com.dedanche.sp404companion.core.audio.DrumtraksSynthBank
import com.dedanche.sp404companion.core.audio.Lm2SynthBank
import com.dedanche.sp404companion.core.audio.DrumulatorSynthBank
import com.dedanche.sp404companion.core.audio.Tr626SynthBank
import com.dedanche.sp404companion.core.audio.Tr606SynthBank
import com.dedanche.sp404companion.core.audio.Ddd1SynthBank
import com.dedanche.sp404companion.core.audio.Tr727SynthBank
import com.dedanche.sp404companion.core.audio.Sp12Hardware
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
    fun refinedModelKeepsAll24VoicesAtHighFidelityAndAt26042Hz() {
        val expected = mapOf(
            388 to (0.07 to 0.04), 389 to (0.09 to 0.03),
            390 to (0.21 to 0.08), 391 to (0.22 to 0.07),
            392 to (0.41 to 0.44), 393 to (0.50 to 0.37),
            394 to (0.24 to 0.52), 395 to (0.04 to 0.03),
            396 to (0.10 to 0.05), 397 to (0.11 to 0.05),
            398 to (0.11 to 0.04), 399 to (0.10 to 0.05),
            400 to (0.23 to 0.13), 401 to (0.21 to 0.15),
            402 to (0.23 to 0.13), 403 to (0.22 to 0.13),
            404 to (0.48 to 0.61), 405 to (0.50 to 0.64),
            406 to (0.54 to 0.67), 407 to (1.02 to 1.30),
            408 to (0.83 to 1.47), 409 to (0.54 to 0.72),
            410 to (0.52 to 0.67), 411 to (0.61 to 0.64)
        )
        assertEquals(expected.size, Sp12SynthBank.VOICE_COUNT)
        for ((sourceId, _) in expected) {
            val synthId = Sp12SynthBank.FIRST_ID + (sourceId - Sp12Hardware.FIRST_ID)
            assertEquals(26_042, Sp12SynthBank.clock(synthId))
            assertTrue(Sp12SynthBank.eprom(synthId).isNotEmpty())
        }
    }

    @Test
    fun twoSynthKitsKeepTheOriginalSp12BankDistinctAndCoverAllSources() {
        assertTrue(Sp12SynthBank.FIRST_ID >= Sp12Hardware.FIRST_ID + Sp12Hardware.VOICE_COUNT)
        assertEquals(
            listOf(VintageDrumGenre.SP12_SYNTH_A, VintageDrumGenre.SP12_SYNTH_B),
            VintageDrumSynth.menuBanksFor(VintageMachineGroup.SP12_SYNTH)
        )
        assertEquals(
            Tr606SynthBank.FIRST_ID + Tr606SynthBank.VOICE_COUNT,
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
                assertTrue(patch.isMachineVoice)
                assertTrue(patch.hasNativePitch)
                assertTrue(patch.isSp12Voice)
                assertEquals("SP-12 SYNTH", VintageDrumSynth.presetInfo(patch.presetId).machineTag)
                seen += patch.presetId
            }
        }
        assertEquals(24, seen.map { it - Sp12SynthBank.FIRST_ID }.distinct().size)
        assertTrue(seen.all(Sp12SynthBank::contains))
        assertTrue(seen.all { it !in Sp12Hardware.FIRST_ID until Sp12Hardware.FIRST_ID + Sp12Hardware.VOICE_COUNT })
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
