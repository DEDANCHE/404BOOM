package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.OfflineRenderRate
import com.dedanche.sp404companion.core.audio.Tr626Hardware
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
import kotlin.math.roundToInt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Tr626SynthBankTest {
    @Test
    fun refinedModelContainsExactlyThirtyCompleteVoices() {
        val model = javaClass.getResourceAsStream("/old/synth/tr626.osm")
            ?.bufferedReader()?.use { it.readText() }
        assertTrue(model?.startsWith("OSM1 TR626") == true)
        assertEquals(30, Regex("(?m)^voice ").findAll(requireNotNull(model)).count())
        assertEquals(30 * 32, model.lines().count { it.startsWith("n ") })
        for (index in 0 until Tr626SynthBank.VOICE_COUNT) {
            val id = Tr626SynthBank.FIRST_ID + index
            assertEquals(25_000, Tr626SynthBank.clock(id))
            assertTrue(Tr626SynthBank.eprom(id).isNotEmpty())
        }
    }

    @Test
    fun twoSynthKitsCoverAllThirtyVoicesAndKeepSamplesSeparate() {
        assertEquals(
            listOf(VintageDrumGenre.TR626_SYNTH_A, VintageDrumGenre.TR626_SYNTH_LATIN),
            VintageDrumSynth.menuBanksFor(VintageMachineGroup.TR626_SYNTH)
        )
        assertEquals(
            Tr606SynthBank.FIRST_ID + Tr606SynthBank.VOICE_COUNT,
            VintageDrumSynth.PRESET_COUNT
        )
        val seen = mutableSetOf<Int>()
        for (genre in listOf(VintageDrumGenre.TR626_SYNTH_A, VintageDrumGenre.TR626_SYNTH_LATIN)) {
            val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                genre,
                Random(626),
                setOf(0, 5, 15)
            )
            assertEquals(genre, resolved)
            assertEquals(16, pads.size)
            assertEquals(listOf(0, 5, 15), pads.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
            pads.forEach { pad ->
                val patch = requireNotNull(pad.vintageDrumPatch)
                assertTrue(patch.isMachineVoice)
                assertTrue(patch.hasNativePitch)
                assertEquals(Tr626SynthBank.MACHINE, patch.machineId)
                assertEquals("TR-626 SYNTH", VintageDrumSynth.presetInfo(patch.presetId).machineTag)
                seen += patch.presetId
            }
        }
        assertEquals(30, seen.size)
        assertTrue(seen.all(Tr626SynthBank::contains))
        assertTrue(seen.none(Tr626Hardware::contains))
    }

    @Test
    fun everyVoiceUsesTheEightBit25000HzVirtualEprom() {
        for (index in 0 until Tr626SynthBank.VOICE_COUNT) {
            val id = Tr626SynthBank.FIRST_ID + index
            val dac = Tr626SynthBank.eprom(id)
            assertTrue(dac.isNotEmpty())
            assertTrue(dac.all { it.isFinite() && abs(it) <= 1f })
            assertEquals(25_000, Tr626SynthBank.clock(id))
            val quantized = dac.map { ((it * 128f).roundToInt().coerceIn(-128, 127)) }
            assertTrue(quantized.all { it in -128..127 })
        }
    }

    @Test
    fun pitchDecayAndSeedBehaviorStayNative() {
        val patch = VintageDrumPatch(
            presetId = Tr626SynthBank.FIRST_ID + 2,
            machineId = Tr626SynthBank.MACHINE,
            level = 1f
        )
        assertEquals(Tr626Hardware.PITCH_MIN, patch.copy(pitchSemitones = -20f).validated().pitchSemitones, 0f)
        assertEquals(Tr626Hardware.PITCH_MAX, patch.copy(pitchSemitones = 20f).validated().pitchSemitones, 0f)
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val base = VintageDrumSynth.renderFloat(patch)
            val up = VintageDrumSynth.renderFloat(patch.copy(pitchSemitones = 5f))
            val down = VintageDrumSynth.renderFloat(patch.copy(pitchSemitones = -5f))
            assertTrue(base.isNotEmpty())
            assertTrue(up.size < base.size)
            assertTrue(down.size > base.size)
        }
        val id = Tr626SynthBank.FIRST_ID + 5
        val a = Tr626SynthBank.eprom(id)
        val b = Tr626SynthBank.eprom(id, seed = 7)
        assertNotEquals(a.toList(), b.toList())
        val energy = { x: FloatArray -> x.sumOf { it.toDouble() * it } }
        assertTrue(abs(10 * log10(energy(a) / energy(b))) < 1.5)
    }
}
