package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.OfflineRenderRate
import com.dedanche.sp404companion.core.audio.Tr707Hardware
import com.dedanche.sp404companion.core.audio.Tr707SynthBank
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

class Tr707SynthBankTest {
    @Test
    fun calibratedModelContainsAllSixteen25kHzVoices() {
        val model = javaClass.getResourceAsStream("/old/synth/tr707.osm")
            ?.bufferedReader()?.use { it.readText() }
        assertTrue(model?.startsWith("OSM1 TR707") == true)
        assertEquals(16, Regex("(?m)^voice ").findAll(requireNotNull(model)).count())
        assertEquals(16 * 32, model.lines().count { it.startsWith("n ") })
        for (index in 0 until Tr707SynthBank.VOICE_COUNT) {
            val id = Tr707SynthBank.FIRST_ID + index
            assertEquals(25_000, Tr707SynthBank.clock(id))
            assertTrue(Tr707SynthBank.eprom(id).isNotEmpty())
        }
    }

    @Test
    fun synthKitCoversAllSixteenVoicesAndKeepsSamplesSeparate() {
        assertEquals(
            listOf(VintageDrumGenre.TR707_SYNTH),
            VintageDrumSynth.menuBanksFor(VintageMachineGroup.TR707_SYNTH)
        )
        assertEquals(
            Tr606SynthBank.FIRST_ID + Tr606SynthBank.VOICE_COUNT,
            VintageDrumSynth.PRESET_COUNT
        )
        val (resolved, pads) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.TR707_SYNTH,
            Random(707),
            setOf(0, 4, 15)
        )
        assertEquals(VintageDrumGenre.TR707_SYNTH, resolved)
        assertEquals(16, pads.size)
        assertEquals(listOf(0, 4, 15), pads.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
        val seen = mutableSetOf<Int>()
        for (pad in pads) {
            val patch = requireNotNull(pad.vintageDrumPatch)
            assertTrue(patch.isMachineVoice)
            assertEquals(Tr707SynthBank.MACHINE, patch.machineId)
            assertEquals("TR-707 SYNTH", VintageDrumSynth.presetInfo(patch.presetId).machineTag)
            seen += patch.presetId
        }
        assertEquals(16, seen.size)
        assertTrue(seen.all(Tr707SynthBank::contains))
        assertTrue(seen.none(Tr707Hardware::contains))
    }

    @Test
    fun everyVoiceUsesClean25000HzVirtualDac() {
        for (index in 0 until Tr707SynthBank.VOICE_COUNT) {
            val id = Tr707SynthBank.FIRST_ID + index
            val dac = Tr707SynthBank.eprom(id)
            assertTrue(dac.isNotEmpty())
            assertTrue(dac.all { it.isFinite() && abs(it) <= 1f })
            assertEquals(25_000, Tr707SynthBank.clock(id))
        }
    }

    @Test
    fun seedAndRenderRemainStable() {
        val patch = VintageDrumPatch(
            presetId = Tr707SynthBank.FIRST_ID,
            machineId = Tr707SynthBank.MACHINE,
            level = 1f
        )
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val base = VintageDrumSynth.renderFloat(patch)
            assertTrue(base.isNotEmpty())
        }
        val id = Tr707SynthBank.FIRST_ID + 6
        val a = Tr707SynthBank.eprom(id)
        val b = Tr707SynthBank.eprom(id, seed = 7)
        assertNotEquals(a.toList(), b.toList())
        val energy = { x: FloatArray -> x.sumOf { it.toDouble() * it } }
        assertTrue(abs(10 * log10(energy(a) / energy(b))) < 1.5)
    }
}
