package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.AsciiGrooveSequencer
import com.dedanche.sp404companion.core.audio.DmxSynthBank
import com.dedanche.sp404companion.core.audio.GroovePattern
import com.dedanche.sp404companion.core.audio.DmxHardware
import com.dedanche.sp404companion.core.audio.Hr16SynthBank
import com.dedanche.sp404companion.core.audio.Ddd1SynthBank
import com.dedanche.sp404companion.core.audio.Tr727SynthBank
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
    private val dmxPads = listOf(91, 92, 93, DmxHardware.DMX_CLAP_ID, 95, 96, 97, 98, 99, 100, 101, 102, 103, 104, 105, 106)

    @Test
    fun kitMirrorsTheDmxLayoutAndRendersSynthesizedVoices() {
        assertEquals(VintageDrumGenre.DMX_SYNTH, VintageDrumSynth.factoryBanks.first())
        assertEquals(listOf(VintageDrumGenre.DMX_SYNTH), VintageDrumSynth.menuBanksFor(VintageMachineGroup.DMX_SYNTH))
        assertEquals(Hr16SynthBank.FIRST_ID + Hr16SynthBank.VOICE_COUNT, VintageDrumSynth.PRESET_COUNT)
        val (resolved, pads) = VintageDrumSynth.generateRandomKit(VintageDrumGenre.DMX_SYNTH, Random(1), setOf(0, 2, 14))
        assertEquals(VintageDrumGenre.DMX_SYNTH, resolved)
        assertEquals(16, pads.size)
        assertEquals(dmxPads.map { requireNotNull(DmxHardware.info(it)).muteGroup }, pads.map { it.muteGroup })
        assertEquals(listOf(0, 2, 14), pads.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
        for ((index, pad) in pads.withIndex()) {
            val patch = requireNotNull(pad.vintageDrumPatch)
            assertEquals(DmxSynthBank.FIRST_ID + index, patch.presetId)
            assertEquals(DmxSynthBank.MACHINE, patch.machineId)
            assertTrue(patch.isMachineVoice && patch.hasNativePitch)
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
        assertEquals(DmxHardware.TUNING_LIMIT, kick.copy(pitchSemitones = 12f).validated().pitchSemitones, 0f)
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
