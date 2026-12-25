package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.OfflineRenderRate
import com.dedanche.sp404companion.core.audio.Tr505Hardware
import com.dedanche.sp404companion.core.audio.Tr505SynthBank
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

class Tr505SynthBankTest {
    @Test
    fun refinedModelContainsAllSixteen25kHzVoices() {
        val model = javaClass.getResourceAsStream("/old/synth/tr505.osm")
            ?.bufferedReader()?.use { it.readText() }
        assertTrue(model?.startsWith("OSM1 TR505") == true)
        assertEquals(16, Regex("(?m)^voice ").findAll(requireNotNull(model)).count())
        assertEquals(16 * 32, model.lines().count { it.startsWith("n ") })
        for (index in 0 until Tr505SynthBank.VOICE_COUNT) {
            val id = Tr505SynthBank.FIRST_ID + index
            assertEquals(25_000, Tr505SynthBank.clock(id))
            assertTrue(Tr505SynthBank.eprom(id).isNotEmpty())
        }
    }

    @Test
    fun synthKitCoversAllSixteenVoicesAndKeepsSamplesSeparate() {
        assertEquals(
            listOf(VintageDrumGenre.TR505_SYNTH),
            VintageDrumSynth.menuBanksFor(VintageMachineGroup.TR505_SYNTH)
        )
        assertEquals(
            Tr606SynthBank.FIRST_ID + Tr606SynthBank.VOICE_COUNT,
            VintageDrumSynth.PRESET_COUNT
        )
        val (resolved, pads) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.TR505_SYNTH,
            Random(505),
            setOf(0, 5, 15)
        )
        assertEquals(VintageDrumGenre.TR505_SYNTH, resolved)
        assertEquals(16, pads.size)
        assertEquals(listOf(0, 5, 15), pads.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
        val seen = mutableSetOf<Int>()
        for (pad in pads) {
            val patch = requireNotNull(pad.vintageDrumPatch)
            assertTrue(patch.isMachineVoice)
            assertEquals(Tr505SynthBank.MACHINE, patch.machineId)
            assertEquals("TR-505 SYNTH", VintageDrumSynth.presetInfo(patch.presetId).machineTag)
            seen += patch.presetId
        }
        assertEquals(16, seen.size)
        assertTrue(seen.all(Tr505SynthBank::contains))
        assertTrue(seen.none(Tr505Hardware::contains))
    }

    @Test
    fun everyVoiceUsesTheEightBit25000HzVirtualEprom() {
        for (index in 0 until Tr505SynthBank.VOICE_COUNT) {
            val id = Tr505SynthBank.FIRST_ID + index
            val dac = Tr505SynthBank.eprom(id)
            assertTrue(dac.isNotEmpty())
            assertTrue(dac.all { it.isFinite() && abs(it) <= 1f })
            assertEquals(25_000, Tr505SynthBank.clock(id))
            assertTrue(dac.all { abs(it * 128f - kotlin.math.round(it * 128f).toFloat()) < 1e-4f })
        }
    }

    @Test
    fun seedAndHardwareDecayBehaviorRemainStable() {
        val patch = VintageDrumPatch(
            presetId = Tr505SynthBank.FIRST_ID,
            machineId = Tr505SynthBank.MACHINE,
            level = 1f
        )
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val base = VintageDrumSynth.renderFloat(patch)
            assertTrue(base.isNotEmpty())
        }
        val id = Tr505SynthBank.FIRST_ID + 5
        val a = Tr505SynthBank.eprom(id)
        val b = Tr505SynthBank.eprom(id, seed = 7)
        assertNotEquals(a.toList(), b.toList())
        val energy = { x: FloatArray -> x.sumOf { it.toDouble() * it } }
        assertTrue(abs(10 * log10(energy(a) / energy(b))) < 1.5)
    }
}
