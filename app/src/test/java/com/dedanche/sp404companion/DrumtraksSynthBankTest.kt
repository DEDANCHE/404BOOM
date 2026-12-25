package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.DrumtraksHardware
import com.dedanche.sp404companion.core.audio.DrumtraksSynthBank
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

class DrumtraksSynthBankTest {
    @Test
    fun synthKitKeepsTheDrumtraksLayoutAndOriginalBankSeparate() {
        assertEquals(
            listOf(VintageDrumGenre.DRUMTRAKS_SYNTH),
            VintageDrumSynth.menuBanksFor(VintageMachineGroup.DRUMTRAKS_SYNTH)
        )
        assertEquals(
            Tr606SynthBank.FIRST_ID + Tr606SynthBank.VOICE_COUNT,
            VintageDrumSynth.PRESET_COUNT
        )
        val (resolved, pads) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.DRUMTRAKS_SYNTH,
            Random(1984),
            setOf(0, 2, 10, 15)
        )
        assertEquals(VintageDrumGenre.DRUMTRAKS_SYNTH, resolved)
        assertEquals(16, pads.size)
        assertEquals(listOf(0, 2, 10, 15), pads.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
        val seen = mutableSetOf<Int>()
        for (pad in pads) {
            val patch = requireNotNull(pad.vintageDrumPatch)
            assertTrue(patch.isMachineVoice)
            assertTrue(patch.hasNativePitch)
            assertEquals(DrumtraksSynthBank.MACHINE, patch.machineId)
            assertEquals("DRUMTRAKS SYNTH", VintageDrumSynth.presetInfo(patch.presetId).machineTag)
            seen += patch.presetId
        }
        assertEquals(13, seen.size)
        assertTrue(seen.all(DrumtraksSynthBank::contains))
        assertTrue(seen.none(DrumtraksHardware::contains))
    }

    @Test
    fun everySynthVoiceUsesTheEightBitAM6070EpromAndNativeClock() {
        for (index in 0 until DrumtraksSynthBank.VOICE_COUNT) {
            val id = DrumtraksSynthBank.FIRST_ID + index
            val dac = DrumtraksSynthBank.eprom(id)
            assertTrue(dac.isNotEmpty())
            assertTrue(dac.all { OberheimEprom.decode(OberheimEprom.encode(it.toDouble())) == it })
            val sourceId = DrumtraksHardware.FIRST_ID + index
            assertEquals(DrumtraksHardware.clock(sourceId), DrumtraksSynthBank.clock(id))
        }
    }

    @Test
    fun pitchAndSeedBehaviorRemainIndependentOfOriginalSamples() {
        val patch = VintageDrumPatch(
            presetId = DrumtraksSynthBank.FIRST_ID,
            machineId = DrumtraksSynthBank.MACHINE,
            level = 1f
        )
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val base = VintageDrumSynth.renderFloat(patch)
            val up = VintageDrumSynth.renderFloat(patch.copy(pitchSemitones = 5f))
            val down = VintageDrumSynth.renderFloat(patch.copy(pitchSemitones = -5f))
            assertTrue(base.isNotEmpty())
            assertTrue(up.size < base.size)
            assertTrue(down.size > base.size)
        }
        val id = DrumtraksSynthBank.FIRST_ID + 3
        val a = DrumtraksSynthBank.eprom(id)
        val b = DrumtraksSynthBank.eprom(id, seed = 7)
        assertNotEquals(a.toList(), b.toList())
        val energy = { x: FloatArray -> x.sumOf { it.toDouble() * it } }
        assertTrue(abs(10 * log10(energy(a) / energy(b))) < 1.5)
    }
}
