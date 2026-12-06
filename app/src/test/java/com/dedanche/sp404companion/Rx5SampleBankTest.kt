package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.Rx5SampleBank
import com.dedanche.sp404companion.core.audio.Tr505SampleBank
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.VintageMachineGroup
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Rx5SampleBankTest {
    @Test
    fun allSixRx5BanksRenderWithExpectedSlotsAndQuantizedRoms() {
        val expectedCounts = mapOf(
            VintageDrumGenre.RX5_WRC01A to 16,
            VintageDrumGenre.RX5_WRC01B to 12,
            VintageDrumGenre.RX5_WRC02A to 14,
            VintageDrumGenre.RX5_WRC02B to 11,
            VintageDrumGenre.RX5_WRC03 to 15,
            VintageDrumGenre.RX5_WRC04 to 16
        )

        assertEquals(84, expectedCounts.values.sum())
        assertEquals(
            Tr505SampleBank.FIRST_ID,
            Rx5SampleBank.FIRST_ID + Rx5SampleBank.VOICE_COUNT
        )

        val seenIds = mutableSetOf<Int>()
        for ((genre, nonEmptyCount) in expectedCounts) {
            assertEquals(VintageMachineGroup.RX5, genre.machineGroup)
            assertTrue(genre.usesSampleBanks)

            val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                genre,
                Random(1986),
                activePadIndices = (0..15).toSet()
            )
            assertEquals(genre, resolved)
            assertEquals(16, pads.size)

            val nonEmpty = pads.filter { it.vintageDrumPatch != null }
            assertEquals(genre.name, nonEmptyCount, nonEmpty.size)
            for (pad in nonEmpty) {
                val patch = requireNotNull(pad.vintageDrumPatch)
                assertEquals(Rx5SampleBank.MACHINE, patch.machineId)
                assertTrue(Rx5SampleBank.contains(patch.presetId))
                assertTrue(pad.name.length <= 16)
                assertTrue("${genre.name} pad ${pad.padIndex}", pad.pcm.isNotEmpty())
                assertTrue("Duplicate presetId ${patch.presetId}", seenIds.add(patch.presetId))
                assertFalse(Rx5SampleBank.isEmptyPad(genre.name, pad.padIndex))
            }

            for (pad in pads.filter { it.vintageDrumPatch == null }) {
                assertTrue(Rx5SampleBank.isEmptyPad(genre.name, pad.padIndex))
                assertTrue(pad.pcm.isEmpty())
            }
        }
        assertEquals(Rx5SampleBank.VOICE_COUNT, seenIds.size)
    }

    @Test
    fun rx5ClosedHatsAndSnapshotEmptySlotsRoundTrip() {
        val (_, pads02b) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.RX5_WRC02B,
            Random(1986),
            activePadIndices = setOf(4, 5)
        )
        assertTrue(requireNotNull(pads02b[4].vintageDrumPatch).isRx5Voice)
        assertFalse(requireNotNull(pads02b[4].vintageDrumPatch).hasSampleHatDecay)

        val edited = requireNotNull(pads02b[0].vintageDrumPatch).copy(
            pitchSemitones = -48f,
            attackMs = 250f,
            decayScale = 0.01f,
            pitchEnvSemitones = 36f,
            reverse = true
        ).validated()
        assertEquals(Rx5SampleBank.PITCH_MIN, edited.pitchSemitones)
        assertEquals(Rx5SampleBank.ATTACK_MAX_MS, edited.attackMs)
        assertEquals(Rx5SampleBank.DECAY_MIN, edited.decayScale)
        assertEquals(Rx5SampleBank.BEND_LIMIT, edited.pitchEnvSemitones)
        assertTrue(edited.reverse)
        assertTrue(VintageDrumSynth.render(edited).isNotEmpty())

        val negBend = VintageDrumSynth.renderFloat(requireNotNull(pads02b[4].vintageDrumPatch).copy(pitchEnvSemitones = -12f))
        val posBend = VintageDrumSynth.renderFloat(requireNotNull(pads02b[4].vintageDrumPatch).copy(pitchEnvSemitones = 12f))
        assertTrue(negBend.size > posBend.size)
        assertTrue(kotlin.math.abs(negBend.last()) < 0.02f)

        val slots = com.dedanche.sp404companion.core.audio.KitShaper.shapeKit(
            pads02b,
            com.dedanche.sp404companion.core.audio.KitDynamicsMode.HARD_127,
            com.dedanche.sp404companion.core.audio.TailLimitMode.FULL,
            1986,
            com.dedanche.sp404companion.core.audio.MasterColorMode.CLEAN
        ).map { PadSlotUi(it.padIndex, it) }
        val encoded = KitShareCodec.encodeSnapshot(
            engineTag = "OLD",
            genreEnumName = VintageDrumGenre.RX5_WRC02B.name,
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            bpm = 112,
            seedHex = "1986",
            pads = slots,
            shaping = KitShapingConfig()
        )
        val decoded = requireNotNull(KitShareCodec.decode(encoded))
        val snapshot = requireNotNull(decoded.padSnapshot)
        assertEquals(16, snapshot.size)
        assertTrue(snapshot[1].slot.kitPad.vintageDrumPatch == null)
        assertTrue(snapshot[4].slot.kitPad.vintageDrumPatch != null)
    }
}
