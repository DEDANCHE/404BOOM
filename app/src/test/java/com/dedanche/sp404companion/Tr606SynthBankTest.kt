package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.OfflineRenderRate
import com.dedanche.sp404companion.core.audio.Tr606Hardware
import com.dedanche.sp404companion.core.audio.Tr606SynthBank
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumPatch
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.VintageMachineGroup
import kotlin.math.abs
import kotlin.math.log10
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Tr606SynthBankTest {
    @Test
    fun synthKitCoversAllSixteenVoicesWithNeutralControlsAndNoSynthInNames() {
        assertEquals(
            listOf(VintageDrumGenre.TR606_SYNTH),
            VintageDrumSynth.menuBanksFor(VintageMachineGroup.TR606_SYNTH)
        )
        assertEquals(
            Tr606SynthBank.FIRST_ID + Tr606SynthBank.VOICE_COUNT,
            VintageDrumSynth.PRESET_COUNT
        )
        val (resolved, pads) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.TR606_SYNTH,
            Random(606),
            setOf(0, 2, 4, 14)
        )
        assertEquals(VintageDrumGenre.TR606_SYNTH, resolved)
        assertEquals(16, pads.size)
        assertEquals(listOf(0, 2, 4, 14), pads.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
        val seen = mutableSetOf<Int>()
        for (pad in pads) {
            val patch = requireNotNull(pad.vintageDrumPatch)
            val info = VintageDrumSynth.presetInfo(patch.presetId)
            assertTrue(patch.isMachineVoice && patch.hasNativePitch && patch.hasNativeDecay)
            assertEquals(Tr606SynthBank.MACHINE, patch.machineId)
            assertEquals("TR-606 SYNTH", info.machineTag)
            assertEquals(0f, patch.pitchSemitones, 0f)
            assertEquals(1f, patch.decayScale, 0f)
            assertEquals(1f, patch.toneScale, 0f)
            assertEquals(0f, patch.drive, 0f)
            assertEquals(0f, patch.transientPunch, 0f)
            assertEquals(0f, patch.resonance, 0f)
            assertEquals(0f, patch.characterA, 0f)
            assertEquals(0f, patch.characterB, 0f)
            assertEquals(1f, patch.level, 0f)
            assertFalse("Voice name must not contain SYNTH: ${info.name}", info.name.contains("SYNTH", ignoreCase = true))
            assertFalse("Pad label must not contain SYNTH: ${info.padLabel}", info.padLabel.contains("SYNTH", ignoreCase = true))
            seen += patch.presetId
        }
        assertEquals(16, seen.size)
        assertTrue(seen.all(Tr606SynthBank::contains))
        assertTrue(seen.none(Tr606Hardware::contains))
        // Closed/Open hi-hat choke group 1
        assertEquals(1, pads[4].muteGroup)
        assertEquals(1, pads[5].muteGroup)
        assertEquals(1, pads[6].muteGroup)
        assertEquals(1, pads[13].muteGroup)
    }

    @Test
    fun nativePitchDecayAccentAndSnappyAffectRenderDeterministically() {
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val snareBase = VintageDrumPatch(
                presetId = Tr606SynthBank.FIRST_ID + 2,
                machineId = Tr606SynthBank.MACHINE,
                level = 1f
            )
            val a = VintageDrumSynth.renderFloat(snareBase)
            val b = VintageDrumSynth.renderFloat(snareBase.copy())
            assertTrue(a.isNotEmpty() && a.all { it.isFinite() && abs(it) <= 1f })
            assertArrayEquals(a, b, 0f)

            val pitched = VintageDrumSynth.renderFloat(snareBase.copy(pitchSemitones = 5f))
            val decayed = VintageDrumSynth.renderFloat(snareBase.copy(decayScale = 0.45f))
            val accented = VintageDrumSynth.renderFloat(snareBase.copy(characterA = 0.85f))
            val snappy = VintageDrumSynth.renderFloat(snareBase.copy(characterB = 0.85f))
            assertFalse(pitched.contentEquals(a))
            assertTrue(decayed.size < a.size)
            assertFalse(accented.contentEquals(a))
            assertFalse(snappy.contentEquals(a))

            val otherSeed = VintageDrumSynth.renderFloat(snareBase.copy(seed = 2026))
            assertNotEquals(a.toList(), otherSeed.toList())
            val energy = { x: FloatArray -> x.sumOf { it.toDouble() * it } }
            assertTrue(abs(10 * log10(energy(a) / energy(otherSeed))) < 1.5)
        }
    }

    @Test
    fun allSixteenVoicesRenderDistinctFiniteAudio() {
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val renders = (0 until Tr606SynthBank.VOICE_COUNT).map { idx ->
                val patch = VintageDrumPatch(
                    presetId = Tr606SynthBank.FIRST_ID + idx,
                    machineId = Tr606SynthBank.MACHINE,
                    level = 1f
                )
                val out = VintageDrumSynth.renderFloat(patch)
                assertTrue("Voice $idx empty", out.size >= 128)
                assertTrue("Voice $idx invalid sample", out.all { it.isFinite() && abs(it) <= 1f })
                out
            }
            for (i in renders.indices) {
                for (j in i + 1 until renders.size) {
                    assertFalse("TR-606 voices $i and $j are identical", renders[i].contentEquals(renders[j]))
                }
            }
        }
    }
}
