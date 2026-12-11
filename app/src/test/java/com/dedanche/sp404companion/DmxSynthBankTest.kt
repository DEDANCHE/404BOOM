package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.AsciiGrooveSequencer
import com.dedanche.sp404companion.core.audio.DmxSynthBank
import com.dedanche.sp404companion.core.audio.GroovePattern
import com.dedanche.sp404companion.core.audio.OberheimEprom
import com.dedanche.sp404companion.core.audio.OberheimSampleBank
import com.dedanche.sp404companion.core.audio.DrumtraksSynthBank
import com.dedanche.sp404companion.core.audio.Lm2SynthBank
import com.dedanche.sp404companion.core.audio.DrumulatorSynthBank
import com.dedanche.sp404companion.core.audio.Tr626SynthBank
import com.dedanche.sp404companion.core.audio.Tr505SynthBank
import com.dedanche.sp404companion.core.audio.Sp12SynthBank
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

class DmxSynthBankTest {
    private val dmxPads = listOf(91, 92, 93, OberheimSampleBank.DMX_CLAP_ID, 95, 96, 97, 98, 99, 100, 101, 102, 103, 104, 105, 106)

    /** Energy-weighted 5 ms envelope error in dB (same measure as the calibrator's report). */
    private fun envelopeErrorDb(ref: FloatArray, out: FloatArray, clock: Int): Double {
        val win = clock / 200
        fun env(x: FloatArray) = DoubleArray(x.size) { i ->
            var sum = 0.0
            for (j in maxOf(0, i - win / 2) until minOf(x.size, i + win / 2 + 1)) sum += x[j].toDouble() * x[j]
            sum / win
        }
        val a = env(ref)
        val b = env(out.copyOf(ref.size))
        val floor = a.max() * 1e-5
        var err = 0.0
        var weight = 0.0
        for (i in a.indices) if (a[i] > floor) {
            err += abs(10 * log10((a[i] + 1e-12) / (b[i] + 1e-12))) * a[i]
            weight += a[i]
        }
        return err / weight
    }

    @Test
    fun everyVoiceMatchesItsDmxEpromVoiceAtThePlaybackClock() {
        for ((index, source) in dmxPads.withIndex()) {
            val id = DmxSynthBank.FIRST_ID + index
            val (ref, clock) = OberheimSampleBank.dacLevels(source)
            assertEquals(clock, DmxSynthBank.clock(id))
            val synth = DmxSynthBank.eprom(id)
            // Every synthesized sample sits on the AM6070 companding curve.
            assertTrue(synth.all { OberheimEprom.decode(OberheimEprom.encode(it.toDouble())) == it })
            val refEnergy = ref.sumOf { it.toDouble() * it }
            val synthEnergy = synth.sumOf { it.toDouble() * it }
            val levelDb = 10 * log10(synthEnergy / refEnergy)
            assertTrue("voice $source level $levelDb dB", abs(levelDb) < 1.5)
            val envDb = envelopeErrorDb(ref, synth, clock)
            assertTrue("voice $source envelope error $envDb dB", envDb < 1.5)
        }
    }

    @Test
    fun revisedNoiseEnvelopesMatchAfterDmxReconstruction() {
        val limits = mapOf(OberheimSampleBank.DMX_CLAP_ID to 0.82, 96 to 0.92, 98 to 0.56)
        val (_, references) = VintageDrumSynth.generateRandomKit(VintageDrumGenre.DMX_SAMPLES, Random(1), emptySet())
        val (_, models) = VintageDrumSynth.generateRandomKit(VintageDrumGenre.DMX_SYNTH, Random(1), emptySet())
        for (rate in listOf(OfflineRenderRate.STANDARD, OfflineRenderRate.HIGH)) OfflineRenderRate.at(rate) {
            for ((index, pad) in references.withIndex()) {
                val patch = requireNotNull(pad.vintageDrumPatch)
                val limit = limits[patch.presetId] ?: continue
                val reference = VintageDrumSynth.renderFloat(patch)
                val rendered = VintageDrumSynth.renderFloat(requireNotNull(models[index].vintageDrumPatch))
                assertEquals(reference.size, rendered.size)
                val error = envelopeErrorDb(reference, rendered, rate)
                assertTrue("${pad.name} at $rate Hz has $error dB envelope error", error < limit)
            }
        }
    }

    @Test
    fun kitMirrorsTheDmxLayoutAndRendersSynthesizedVoices() {
        assertEquals(VintageDrumGenre.DMX_SYNTH, VintageDrumSynth.factoryBanks[1])
        assertEquals(listOf(VintageDrumGenre.DMX_SYNTH), VintageDrumSynth.menuBanksFor(VintageMachineGroup.DMX_SYNTH))
        assertEquals(Tr505SynthBank.FIRST_ID + Tr505SynthBank.VOICE_COUNT, VintageDrumSynth.PRESET_COUNT)
        val (_, dmx) = VintageDrumSynth.generateRandomKit(VintageDrumGenre.DMX_SAMPLES, Random(1), emptySet())
        val (resolved, pads) = VintageDrumSynth.generateRandomKit(VintageDrumGenre.DMX_SYNTH, Random(1), setOf(0, 2, 14))
        assertEquals(VintageDrumGenre.DMX_SYNTH, resolved)
        assertEquals(16, pads.size)
        assertEquals(dmx.map { it.muteGroup }, pads.map { it.muteGroup })
        assertEquals(listOf(0, 2, 14), pads.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
        for ((index, pad) in pads.withIndex()) {
            val patch = requireNotNull(pad.vintageDrumPatch)
            assertEquals(DmxSynthBank.FIRST_ID + index, patch.presetId)
            assertEquals(DmxSynthBank.MACHINE, patch.machineId)
            assertTrue(patch.usesSampleBank && patch.hasNativePitch)
            assertEquals(patch, patch.validated())
            assertEquals("DMX SYNTH", VintageDrumSynth.presetInfo(patch.presetId).machineTag)
            assertTrue(pad.name.startsWith("DMX SYNTH "))
        }
        val remapped = AsciiGrooveSequencer.remapForVintageMachine(
            GroovePattern(name = "t", steps = List(16) { listOf(1) }), VintageDrumGenre.DMX_SYNTH
        )
        assertTrue(remapped.steps.all { it == listOf(0) })
    }

    @Test
    fun pitchMovesThePlaybackClockAndSeedsVaryOnlyTheNoise() {
        val kick = VintageDrumPatch(presetId = DmxSynthBank.FIRST_ID, machineId = DmxSynthBank.MACHINE)
        assertEquals(OberheimSampleBank.TUNING_LIMIT, kick.copy(pitchSemitones = 12f).validated().pitchSemitones, 0f)
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val base = VintageDrumSynth.renderFloat(kick)
            val up = VintageDrumSynth.renderFloat(kick.copy(pitchSemitones = 6f))
            assertTrue(up.size < base.size * 0.75)
            assertTrue(base.isNotEmpty() && base.all { it.isFinite() && abs(it) <= 1f })
        }
        val shaker = DmxSynthBank.FIRST_ID + 13
        val a = DmxSynthBank.eprom(shaker)
        val b = DmxSynthBank.eprom(shaker, seed = 7)
        assertNotEquals(a.toList(), b.toList())
        val energy = { x: FloatArray -> x.sumOf { it.toDouble() * it } }
        assertTrue(abs(10 * log10(energy(a) / energy(b))) < 1.5)
    }
}
