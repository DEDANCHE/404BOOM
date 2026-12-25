package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.Ddd1Hardware
import com.dedanche.sp404companion.core.audio.Tr606SynthBank
import com.dedanche.sp404companion.core.audio.Ddd1SynthBank
import com.dedanche.sp404companion.core.audio.OfflineRenderRate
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

class Ddd1SynthBankTest {
    @Test
    fun calibratedModelContainsAllSixteen32kHzVoices() {
        val model = javaClass.getResourceAsStream("/old/synth/ddd1.osm")
            ?.bufferedReader()?.use { it.readText() }
        assertTrue(model?.startsWith("OSM1 DDD1") == true)
        assertEquals(16, Regex("(?m)^voice ").findAll(requireNotNull(model)).count())
        assertEquals(16 * 32, model.lines().count { it.startsWith("n ") })
        for (index in 0 until Ddd1SynthBank.VOICE_COUNT) {
            val id = Ddd1SynthBank.FIRST_ID + index
            assertEquals(32_000, Ddd1SynthBank.clock(id))
            assertTrue(Ddd1SynthBank.eprom(id).isNotEmpty())
        }
    }

    @Test
    fun synthKitCoversAllSixteenVoicesAndKeepsSamplesSeparate() {
        assertEquals(
            listOf(VintageDrumGenre.DDD1_SYNTH),
            VintageDrumSynth.menuBanksFor(VintageMachineGroup.DDD1_SYNTH)
        )
        assertEquals(
            Tr606SynthBank.FIRST_ID + Tr606SynthBank.VOICE_COUNT,
            VintageDrumSynth.PRESET_COUNT
        )
        val (resolved, pads) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.DDD1_SYNTH,
            Random(1986),
            setOf(0, 4, 15)
        )
        assertEquals(VintageDrumGenre.DDD1_SYNTH, resolved)
        assertEquals(16, pads.size)
        assertEquals(listOf(0, 4, 15), pads.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
        val seen = mutableSetOf<Int>()
        for (pad in pads) {
            val patch = requireNotNull(pad.vintageDrumPatch)
            assertTrue(patch.isMachineVoice)
            assertEquals(Ddd1SynthBank.MACHINE, patch.machineId)
            assertEquals("DDD-1 SYNTH", VintageDrumSynth.presetInfo(patch.presetId).machineTag)
            seen += patch.presetId
        }
        assertEquals(16, seen.size)
        assertTrue(seen.all(Ddd1SynthBank::contains))
        assertTrue(seen.none(Ddd1Hardware::contains))
    }

    @Test
    fun everyVoiceUsesClean32000HzVirtualDac() {
        for (index in 0 until Ddd1SynthBank.VOICE_COUNT) {
            val id = Ddd1SynthBank.FIRST_ID + index
            val dac = Ddd1SynthBank.eprom(id)
            assertTrue(dac.isNotEmpty())
            assertTrue(dac.all { it.isFinite() && abs(it) <= 1f })
            assertEquals(32_000, Ddd1SynthBank.clock(id))
        }
    }

    @Test
    fun seedAndRenderRemainStable() {
        val patch = VintageDrumPatch(
            presetId = Ddd1SynthBank.FIRST_ID,
            machineId = Ddd1SynthBank.MACHINE,
            level = 1f
        )
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val base = VintageDrumSynth.renderFloat(patch)
            assertTrue(base.isNotEmpty())
        }
        val id = Ddd1SynthBank.FIRST_ID + 6
        val a = Ddd1SynthBank.eprom(id)
        val b = Ddd1SynthBank.eprom(id, seed = 7)
        assertNotEquals(a.toList(), b.toList())
        val energy = { x: FloatArray -> x.sumOf { it.toDouble() * it } }
        assertTrue(abs(10 * log10(energy(a) / energy(b))) < 1.5)
    }
}
