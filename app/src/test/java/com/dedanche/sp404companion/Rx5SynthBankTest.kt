package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.OfflineRenderRate
import com.dedanche.sp404companion.core.audio.Rx5Hardware
import com.dedanche.sp404companion.core.audio.Rx5SynthBank
import com.dedanche.sp404companion.core.audio.Tr606SynthBank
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

class Rx5SynthBankTest {
    @Test
    fun calibratedModelContainsAllFortyEight32kHzVoices() {
        val model = javaClass.getResourceAsStream("/old/synth/rx5.osm")
            ?.bufferedReader()?.use { it.readText() }
        assertTrue(model?.startsWith("OSM1 RX5") == true)
        assertEquals(48, Regex("(?m)^voice ").findAll(requireNotNull(model)).count())
        assertEquals(48 * 32, model.lines().count { it.startsWith("n ") })
        for (index in 0 until Rx5SynthBank.VOICE_COUNT) {
            val id = Rx5SynthBank.FIRST_ID + index
            assertEquals(32_000, Rx5SynthBank.clock(id))
            assertTrue(Rx5SynthBank.eprom(id).isNotEmpty())
        }
    }

    @Test
    fun synthKitsCoverAllThreeBanksAndKeepSamplesSeparate() {
        assertEquals(
            listOf(VintageDrumGenre.RX5_SYNTH, VintageDrumGenre.RX5_SYNTH_B, VintageDrumGenre.RX5_SYNTH_C),
            VintageDrumSynth.menuBanksFor(VintageMachineGroup.RX5_SYNTH)
        )
        assertEquals(
            Tr606SynthBank.FIRST_ID + Tr606SynthBank.VOICE_COUNT,
            VintageDrumSynth.PRESET_COUNT
        )
        for (genre in listOf(VintageDrumGenre.RX5_SYNTH, VintageDrumGenre.RX5_SYNTH_B, VintageDrumGenre.RX5_SYNTH_C)) {
            val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                genre,
                Random(1986),
                setOf(0, 4, 15)
            )
            assertEquals(genre, resolved)
            assertEquals(16, pads.size)
            assertEquals(listOf(0, 4, 15), pads.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
            val seen = mutableSetOf<Int>()
            for (pad in pads) {
                val patch = requireNotNull(pad.vintageDrumPatch)
                assertTrue(patch.isMachineVoice)
                assertEquals(Rx5SynthBank.MACHINE, patch.machineId)
                assertEquals("RX5 SYNTH", VintageDrumSynth.presetInfo(patch.presetId).machineTag)
                seen += patch.presetId
            }
            assertEquals(16, seen.size)
            assertTrue(seen.all(Rx5SynthBank::contains))
            assertTrue(seen.none(Rx5Hardware::contains))
        }
    }

    @Test
    fun everyVoiceUsesClean32000HzVirtualDac() {
        for (index in 0 until Rx5SynthBank.VOICE_COUNT) {
            val id = Rx5SynthBank.FIRST_ID + index
            val dac = Rx5SynthBank.eprom(id)
            assertTrue(dac.isNotEmpty())
            assertTrue(dac.all { it.isFinite() && abs(it) <= 1f })
            assertEquals(32_000, Rx5SynthBank.clock(id))
        }
    }

    @Test
    fun seedAndRenderRemainStable() {
        val patch = VintageDrumPatch(
            presetId = Rx5SynthBank.FIRST_ID,
            machineId = Rx5SynthBank.MACHINE,
            level = 1f
        )
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val base = VintageDrumSynth.renderFloat(patch)
            assertTrue(base.isNotEmpty())
        }
        val id = Rx5SynthBank.FIRST_ID + 6
        val a = Rx5SynthBank.eprom(id)
        val b = Rx5SynthBank.eprom(id, seed = 7)
        assertNotEquals(a.toList(), b.toList())
        val energy = { x: FloatArray -> x.sumOf { it.toDouble() * it } }
        assertTrue(abs(10 * log10(energy(a) / energy(b))) < 1.5)
    }
}
