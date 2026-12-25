package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.AsciiGrooveSequencer
import com.dedanche.sp404companion.core.audio.GroovePattern
import com.dedanche.sp404companion.core.audio.Lm2Hardware
import com.dedanche.sp404companion.core.audio.Lm2SynthBank
import com.dedanche.sp404companion.core.audio.DrumulatorSynthBank
import com.dedanche.sp404companion.core.audio.Tr626SynthBank
import com.dedanche.sp404companion.core.audio.Tr606SynthBank
import com.dedanche.sp404companion.core.audio.Ddd1SynthBank
import com.dedanche.sp404companion.core.audio.Tr727SynthBank
import com.dedanche.sp404companion.core.audio.OfflineRenderRate
import com.dedanche.sp404companion.core.audio.OberheimEprom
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

class Lm2SynthBankTest {
    @Test
    fun lm2SynthKitMirrorsTheSixteenPadLayoutAndStaysSeparate() {
        assertEquals(
            listOf(VintageDrumGenre.LM2_SYNTH),
            VintageDrumSynth.menuBanksFor(VintageMachineGroup.LM2_SYNTH)
        )
        assertEquals(
            Tr606SynthBank.FIRST_ID + Tr606SynthBank.VOICE_COUNT,
            VintageDrumSynth.PRESET_COUNT
        )
        val (resolved, pads) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.LM2_SYNTH,
            Random(1982),
            setOf(0, 2, 10, 15)
        )
        assertEquals(VintageDrumGenre.LM2_SYNTH, resolved)
        assertEquals(16, pads.size)
        assertEquals(listOf(0, 2, 10, 15), pads.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
        val seen = mutableSetOf<Int>()
        for (pad in pads) {
            val patch = requireNotNull(pad.vintageDrumPatch)
            assertTrue(patch.isMachineVoice)
            assertEquals(Lm2SynthBank.MACHINE, patch.machineId)
            assertEquals("LM2 SYNTH", VintageDrumSynth.presetInfo(patch.presetId).machineTag)
            seen += patch.presetId
        }
        assertEquals(16, seen.size)
        assertTrue(seen.all(Lm2SynthBank::contains))
        assertTrue(seen.none(Lm2Hardware::contains))

        val remapped = AsciiGrooveSequencer.remapForVintageMachine(
            GroovePattern(name = "t", steps = List(16) { listOf(1) }),
            VintageDrumGenre.LM2_SYNTH
        )
        assertTrue(remapped.steps.all { it == listOf(0) })
    }

    @Test
    fun lm2SynthVoicesUseRecorded16BitOrAM6070RomLevels() {
        for (index in 0 until Lm2SynthBank.VOICE_COUNT) {
            val id = Lm2SynthBank.FIRST_ID + index
            val dac = Lm2SynthBank.eprom(id)
            assertTrue("LM2 synth voice $id must be non-empty", dac.isNotEmpty())
            assertTrue(dac.all { it.isFinite() && abs(it) <= 1f })
            val sourceId = Lm2Hardware.FIRST_ID + index
            if (Lm2Hardware.recorded(sourceId)) {
                assertTrue(dac.all {
                    val q = (it * 32768f).toInt()
                    abs(it * 32768f - q) < 1f
                })
            } else {
                assertTrue(dac.all {
                    OberheimEprom.decode(OberheimEprom.encode(it.toDouble())) == it
                })
            }
        }
    }

    @Test
    fun lm2SynthPitchDecayAndSeedBehaviorRemainNative() {
        val lowTom = VintageDrumPatch(
            presetId = Lm2SynthBank.FIRST_ID + 10,
            machineId = Lm2SynthBank.MACHINE,
            level = 1f
        )
        assertTrue(lowTom.hasNativePitch)
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val base = VintageDrumSynth.renderFloat(lowTom)
            val up = VintageDrumSynth.renderFloat(lowTom.copy(pitchSemitones = 5f))
            val down = VintageDrumSynth.renderFloat(lowTom.copy(pitchSemitones = -5f))
            assertTrue(base.isNotEmpty())
            assertTrue(up.size < base.size)
            assertTrue(down.size > base.size)
        }
        val closed = lowTom.copy(presetId = Lm2SynthBank.FIRST_ID + 4)
        assertTrue(closed.hasNativeDecay)
        assertTrue(closed.validated().decayScale == 1f)

        val a = Lm2SynthBank.eprom(Lm2SynthBank.FIRST_ID + 7)
        val b = Lm2SynthBank.eprom(Lm2SynthBank.FIRST_ID + 7, seed = 7)
        assertNotEquals(a.toList(), b.toList())
        val energy = { x: FloatArray -> x.sumOf { it.toDouble() * it } }
        assertTrue(abs(10 * log10(energy(a) / energy(b))) < 1.5)
    }
}
