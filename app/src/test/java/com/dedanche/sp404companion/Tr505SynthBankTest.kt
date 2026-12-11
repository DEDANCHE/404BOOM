package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.OfflineRenderRate
import com.dedanche.sp404companion.core.audio.Tr505SampleBank
import com.dedanche.sp404companion.core.audio.Tr505SynthBank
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
            Tr505SynthBank.FIRST_ID + Tr505SynthBank.VOICE_COUNT,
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
            assertTrue(patch.usesSampleBank)
            assertEquals(Tr505SynthBank.MACHINE, patch.machineId)
            assertEquals("TR-505 SYNTH", VintageDrumSynth.presetInfo(patch.presetId).machineTag)
            seen += patch.presetId
        }
        assertEquals(16, seen.size)
        assertTrue(seen.all(Tr505SynthBank::contains))
        assertTrue(seen.none(Tr505SampleBank::contains))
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
    fun revisedClapAndCrashKeepTheirReferenceEnvelopesAfterTheDac() {
        val references = Tr505SampleBank.generateKit(emptySet()) {}
        val models = Tr505SynthBank.generateKit(emptySet()) {}
        for (rate in listOf(48_000, 96_000)) OfflineRenderRate.at(rate) {
            for ((index, limitDb) in listOf(3 to 1.25, 15 to 0.41)) {
                val reference = VintageDrumSynth.renderFloat(requireNotNull(references[index].vintageDrumPatch))
                val result = VintageDrumSynth.renderFloat(requireNotNull(models[index].vintageDrumPatch))
                assertEquals(reference.size, result.size)
                val window = rate / 200
                fun envelope(pcm: FloatArray): DoubleArray {
                    val energy = DoubleArray(pcm.size + 1)
                    for (i in pcm.indices) energy[i + 1] = energy[i] + pcm[i].toDouble() * pcm[i]
                    return DoubleArray(pcm.size) { i ->
                        (energy[minOf(pcm.size, i + window / 2 + 1)] - energy[maxOf(0, i - window / 2)]) / window
                    }
                }
                val a = envelope(reference)
                val b = envelope(result)
                val floor = a.max() * 1e-5
                val live = a.indices.filter { a[it] > floor }
                val error = live.sumOf { a[it] * abs(10 * log10((a[it] + 1e-12) / (b[it] + 1e-12))) } /
                    live.sumOf { a[it] }
                assertTrue("${references[index].name} at $rate Hz has $error dB envelope error", error < limitDb)
            }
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
