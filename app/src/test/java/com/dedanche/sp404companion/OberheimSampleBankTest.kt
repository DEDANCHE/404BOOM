package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.OberheimEprom
import com.dedanche.sp404companion.core.audio.OberheimSampleBank
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.WavFileDecoder
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OberheimSampleBankTest {
    @Test
    fun retainedSampleBankStylesStillRenderWhileRemovedPresetsStayHidden() {
        val originalBanks = listOf(VintageDrumGenre.DMX_SAMPLES, VintageDrumGenre.LM2_SAMPLES)
        for (original in originalBanks) {
            val savedGenres = VintageDrumSynth.menuBanksFor(requireNotNull(original.machineGroup))
                .filter { it.isModern && it.styleId in 1..5 }
            assertTrue(savedGenres.isEmpty())
            val (_, base) = VintageDrumSynth.generateRandomKit(original, Random(1), emptySet())
            val kitPatches = savedGenres.map { genre ->
                val (_, styled) = VintageDrumSynth.generateRandomKit(genre, Random(1), setOf(2))
                val patches = styled.map { it.vintageDrumPatch }
                assertEquals(base.map { it.vintageDrumPatch?.presetId }, patches.map { it?.presetId })
                assertEquals(listOf(2), styled.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
                assertTrue(patches.filterNotNull().all { it.usesSampleBank })
                patches
            }
            assertTrue(kitPatches.isEmpty())
        }
    }

    @Test
    fun allBundledWavsRenderInTheirOwnBank() {
        for ((genre, machine, voices) in listOf(
            Triple(VintageDrumGenre.DMX_SAMPLES, 0, 16)
        )) {
            val (_, pads) = VintageDrumSynth.generateRandomKit(genre, Random(1981))
            val sounding = pads.filter { it.pcm.isNotEmpty() }
            assertEquals(16, pads.size)
            assertEquals(voices, sounding.size)
            assertEquals(voices, sounding.map { it.vintageDrumPatch?.presetId }.distinct().size)
            for (pad in sounding) {
                val patch = requireNotNull(pad.vintageDrumPatch)
                assertEquals(machine, patch.machineId)
                assertTrue(patch.usesSampleBank)
                assertEquals(0f, patch.pitchSemitones, 0f)
                assertEquals(1f, patch.level, 0f)
                assertTrue(pad.pcm.any { it != 0.toShort() })
            }
        }
    }

    @Test
    fun dmxPadFourUsesTheNewClapAndKeepsTheOldRecipePlayable() {
        val (_, kit) = VintageDrumSynth.generateRandomKit(VintageDrumGenre.DMX_SAMPLES, Random(1981), emptySet())
        val clap = requireNotNull(kit[3].vintageDrumPatch)
        assertEquals(135, clap.presetId)
        assertEquals(8, kit[3].muteGroup)
        val bytes = requireNotNull(javaClass.getResourceAsStream("/old/oberheim/DMX/7139595696.dtc")).use { it.readBytes() }
        val wav = requireNotNull(WavFileDecoder.decodeAtSourceRate(bytes) {})
        assertEquals(24_000, wav.sampleRate)
        val current = OberheimSampleBank.render(clap, wav.sampleRate) {}
        assertArrayEquals(FloatArray(wav.pcmData.size) { wav.pcmData[it] / 32768f }, current, 0f)
        for (rate in listOf(48_000, 96_000)) {
            val rendered = OberheimSampleBank.render(clap, rate) {}
            assertTrue(rendered.isNotEmpty())
            assertTrue(rendered.all { it.isFinite() && abs(it) < 1f })
            assertTrue(rendered.any { abs(it) > 0.01f })
        }
        val previous = OberheimSampleBank.render(clap.copy(presetId = 94), wav.sampleRate) {}
        assertFalse(previous.contentEquals(current))
    }

    @Test
    fun recoversTheSameEpromCodeFromBothPublishedWavCurves() {
        val piecewise = OberheimEprom.recover(shortArrayOf(7, -7, 32123, -32123))
        val logarithmic = OberheimEprom.recover(shortArrayOf(134, -134, 31524, -31524))
        assertArrayEquals(byteArrayOf(0x81.toByte(), 1, 0xff.toByte(), 0x7f), piecewise)
        assertArrayEquals(piecewise, logarithmic)
        assertEquals(7f / 32768f, OberheimEprom.decode(piecewise[0]), 0f)
        assertEquals(-7f / 32768f, OberheimEprom.decode(piecewise[1]), 0f)
    }

}
