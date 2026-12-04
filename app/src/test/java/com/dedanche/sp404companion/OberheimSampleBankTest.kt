package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.OberheimEprom
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OberheimSampleBankTest {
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
                assertTrue(patch.usesOberheimSample)
                assertFalse(patch.modernMode)
                assertEquals(0f, patch.pitchSemitones, 0f)
                assertEquals(1f, patch.level, 0f)
                assertTrue(pad.pcm.any { it != 0.toShort() })
            }
        }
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
    }
}
