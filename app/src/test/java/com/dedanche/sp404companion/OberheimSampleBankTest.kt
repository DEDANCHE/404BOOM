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
        val originalBanks = listOf(VintageDrumGenre.DMX_SAMPLES, VintageDrumGenre.DX_SAMPLES, VintageDrumGenre.LM2_SAMPLES)
        val rolandStyles = listOf(
            VintageDrumGenre.TR707_TRAP, VintageDrumGenre.TR707_DRILL, VintageDrumGenre.TR707_HOODTRAP,
            VintageDrumGenre.TR707_PHONK, VintageDrumGenre.TR707_BOOMBAP
        )
        for (original in originalBanks) {
            val savedGenres = VintageDrumGenre.entries.filter {
                it.usesSampleBanks && it.machineGroup == original.machineGroup && it.isModern && it.styleId in 1..5
            }
            val expectedBpm = if (original == VintageDrumGenre.DX_SAMPLES) {
                rolandStyles.map { it.suggestedBpm() }
            } else {
                emptyList()
            }
            assertEquals(expectedBpm, savedGenres.map { it.suggestedBpm() })
            val (_, base) = VintageDrumSynth.generateRandomKit(original, Random(1), emptySet())
            val kitPatches = savedGenres.map { genre ->
                val (_, styled) = VintageDrumSynth.generateRandomKit(genre, Random(1), setOf(2))
                val patches = styled.map { it.vintageDrumPatch }
                assertEquals(base.map { it.vintageDrumPatch?.presetId }, patches.map { it?.presetId })
                assertEquals(listOf(2), styled.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
                assertTrue(patches.filterNotNull().all { it.usesSampleBank && !it.modernMode })
                patches
            }
            assertEquals(if (original == VintageDrumGenre.DX_SAMPLES) 5 else 0, kitPatches.distinct().size)
        }
    }

    @Test
    fun allBundledWavsRenderInTheirOwnBank() {
        for ((genre, machine, voices) in listOf(
            Triple(VintageDrumGenre.DMX_SAMPLES, 0, 16),
            Triple(VintageDrumGenre.DX_SAMPLES, 5, 12)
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
                assertFalse(patch.modernMode)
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
        val bytes = requireNotNull(javaClass.getResourceAsStream("/old/oberheim/DMX/DMX_Clap.wav")).use { it.readBytes() }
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

    @Test
    fun dxKeepsFourEmptyPadsWhenSharingAndOnlyTuningAndLevelAffectAudio() {
        val genre = VintageDrumGenre.DX_SAMPLES
        val (_, raw) = VintageDrumSynth.generateRandomKit(genre, Random(82), activePadIndices = emptySet())
        val patch = requireNotNull(raw[0].vintageDrumPatch)
        val original = VintageDrumSynth.renderFloat(patch)
        val edited = patch.copy(pitchSemitones = 12f, level = 0.5f, modernMode = true, modernStyle = 4, reverse = true)
        val validated = edited.validated()
        assertEquals(6f, validated.pitchSemitones, 0f)
        assertFalse(validated.modernMode)
        assertFalse(validated.reverse)
        val higher = VintageDrumSynth.renderFloat(edited)
        assertEquals(sqrt(2.0), original.size.toDouble() / higher.size, 0.002)
        val cfg = KitShapingConfig()
        val pads = KitShaper.shapeKit(
            raw, KitDynamicsMode.entries.last(), TailLimitMode.entries.last(), 144, MasterColorMode.entries.last()
        ).map { PadSlotUi(it.padIndex, it) }
        assertArrayEquals(VintageDrumSynth.render(patch), pads[0].kitPad.pcm)
        val share = KitShareCodec.encodeSnapshot("OLD", genre.name, 36, MusicalScale.CHROMATIC, 112, "1982", pads, cfg)
        val snapshot = requireNotNull(KitShareCodec.decode(share)?.padSnapshot)
        assertEquals(listOf(1, 5, 6, 9), snapshot.filter { it.slot.kitPad.vintageDrumPatch == null }.map { it.slot.index })
        assertEquals(patch, snapshot[0].slot.kitPad.vintageDrumPatch)
        val styledGenre = VintageDrumGenre.DX_SAMPLES_PHONK
        val (_, styled) = VintageDrumSynth.generateRandomKit(styledGenre, Random(82), activePadIndices = emptySet())
        val styledPads = KitShaper.shapeKit(
            styled, KitDynamicsMode.entries.last(), TailLimitMode.entries.last(), 144, MasterColorMode.entries.last()
        ).map { PadSlotUi(it.padIndex, it) }
        val styledShare = KitShareCodec.encodeSnapshot("OLD", styledGenre.name, 36, MusicalScale.CHROMATIC, 130, "1982", styledPads, cfg)
        val restored = requireNotNull(KitShareCodec.decode(styledShare)?.padSnapshot)
        assertEquals(listOf(1, 5, 6, 9), restored.filter { it.slot.kitPad.vintageDrumPatch == null }.map { it.slot.index })
        assertEquals(styled[0].vintageDrumPatch, restored[0].slot.kitPad.vintageDrumPatch)
    }
}
