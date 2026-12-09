package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.DrumulatorSampleBank
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.VintageMachineGroup
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrumulatorSampleBankTest {
    @Test
    fun allDrumulatorPresetsGenerateSixteenBundledPads() {
        val cases = listOf(
            Triple(VintageDrumGenre.DRUMULATOR_STOCK, 136..151, "stock"),
            Triple(VintageDrumGenre.DRUMULATOR_ROCK, 152..167, "rock"),
            Triple(VintageDrumGenre.DRUMULATOR_JAZZ, 168..183, "jazz"),
            Triple(VintageDrumGenre.DRUMULATOR_ELECTRIC1, 184..199, "electric1"),
            Triple(VintageDrumGenre.DRUMULATOR_ELECTRIC2, 200..215, "electric2"),
            Triple(VintageDrumGenre.DRUMULATOR_ALTERNATIVE, 216..231, "alternative")
        )
        for ((genre, ids, folder) in cases) {
            val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                genre,
                Random(1985),
                activePadIndices = setOf(0)
            )
            assertEquals(genre, resolved)
            assertEquals((0..15).toList(), pads.map { it.padIndex })
            assertEquals(ids.toList(), pads.map {
                requireNotNull(it.vintageDrumPatch).presetId
            })
            assertTrue(pads.all {
                requireNotNull(it.vintageDrumPatch).usesSampleBank &&
                    requireNotNull(it.vintageDrumPatch).machineId == 6
            })
            assertTrue(pads[0].pcm.isNotEmpty())
            val resources = when (folder) {
                "stock" -> listOf(
                    "7470497986.dtc", "1856380323.dtc", "4781084384.dtc", "9317198589.dtc",
                    "4585216567.dtc", "9216725502.dtc", "7140902029.dtc",
                    "5512414139.dtc", "1302157775.dtc", "3665314945.dtc", "9061062556.dtc",
                    "9220300695.dtc", "8181144456.dtc", "1082732431.dtc", "1349157017.dtc", "5711374463.dtc"
                )
                "rock" -> listOf(
                    "7470497986.dtc", "1856380323.dtc", "4781084384.dtc", "9317198589.dtc",
                    "7412932519.dtc", "8181144456.dtc", "7140902029.dtc", "7941429108.dtc",
                    "1302157775.dtc", "3665314945.dtc", "7799899236.dtc", "9242094973.dtc",
                    "4463253969.dtc", "5711374463.dtc", "8907241080.dtc", "1707606557.dtc"
                )
                "jazz" -> listOf(
                    "4759576040.dtc", "4570938920.dtc", "3568649828.dtc", "4592395426.dtc",
                    "7412932519.dtc", "4446193718.dtc", "7140902029.dtc", "6560653051.dtc",
                    "1302157775.dtc", "3665314945.dtc", "9061062556.dtc", "7294535896.dtc",
                    "8660436126.dtc", "8907241080.dtc", "1707606557.dtc", "1937553597.dtc"
                )
                "electric1" -> listOf(
                    "4759576040.dtc", "2302169695.dtc", "8781773108.dtc", "9317198589.dtc",
                    "7412932519.dtc", "4446193718.dtc", "7140902029.dtc", "5047879539.dtc",
                    "1302157775.dtc", "3665314945.dtc", "9061062556.dtc", "9220300695.dtc",
                    "7625217868.dtc", "4446187293.dtc", "4004845409.dtc", "3568649828.dtc"
                )
                "electric2" -> listOf(
                    "7470497986.dtc", "1856380323.dtc", "4781084384.dtc", "8181144456.dtc",
                    "7412932519.dtc", "4463253969.dtc", "7140902029.dtc", "4004845409.dtc",
                    "1302157775.dtc", "3665314945.dtc", "9061062556.dtc", "4446187293.dtc",
                    "5711374463.dtc", "5533041985.dtc", "8907241080.dtc", "1937553597.dtc"
                )
                else -> listOf(
                    "4759576040.dtc", "3752310402.dtc", "3568649828.dtc", "9317198589.dtc",
                    "9538572691.dtc", "4446193718.dtc", "7140902029.dtc", "3399417000.dtc",
                    "1302157775.dtc", "3665314945.dtc", "5737800254.dtc", "4758244547.dtc",
                    "4111635605.dtc", "5008158710.dtc", "8907241080.dtc", "1707606557.dtc"
                )
            }
            assertTrue(resources.all { resource ->
                javaClass.getResourceAsStream("/old/drumulator/$folder/$resource") != null
            })
        }
    }

    @Test
    fun stockSetFactoryBankOffersAllSixteenBundledSamples() {
        assertEquals(VintageMachineGroup.DRUMULATOR,
            VintageDrumGenre.DRUMULATOR_STOCK.machineGroup)
        assertTrue(VintageDrumGenre.DRUMULATOR_STOCK.usesSampleBanks)
        assertFalse(VintageDrumGenre.DRUMULATOR_STOCK.isModern)

        val (resolved, pads) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.DRUMULATOR_STOCK,
            Random(1985)
        )
        assertEquals(VintageDrumGenre.DRUMULATOR_STOCK, resolved)
        assertEquals((0..15).toList(), pads.map { it.padIndex })
        assertEquals((136..151).toList(), pads.map {
            requireNotNull(it.vintageDrumPatch).presetId
        })
        assertTrue(pads.all { requireNotNull(it.vintageDrumPatch).usesSampleBank })
        assertTrue(pads.all { requireNotNull(it.vintageDrumPatch).machineId == 6 })
        assertTrue(pads.all { it.pcm.isNotEmpty() })
        assertTrue(pads.all { pad ->
            pad.pcm.any { it.toInt() != 0 } &&
                pad.pcm.none { it == Short.MIN_VALUE || it == Short.MAX_VALUE }
        })
    }

    @Test
    fun stockSetUsesOnlyBundledMuLawResources() {
        val names = listOf(
            "9317198589.dtc", "1082732431.dtc", "4585216567.dtc", "9216725502.dtc",
            "9220300695.dtc", "7470497986.dtc", "1856380323.dtc", "7140902029.dtc",
            "1349157017.dtc", "5512414139.dtc", "4781084384.dtc", "8181144456.dtc",
            "5711374463.dtc", "1302157775.dtc", "3665314945.dtc", "9061062556.dtc"
        )
        for (name in names) {
            assertTrue(
                name,
                javaClass.getResourceAsStream("/old/drumulator/stock/$name") != null
            )
        }
        assertEquals(232, DrumulatorSampleBank.FIRST_ID + DrumulatorSampleBank.VOICE_COUNT)

        val (_, pads) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.DRUMULATOR_STOCK,
            Random(1985),
            activePadIndices = emptySet()
        )
        val closedHat = pads[4]
        val openHat = pads[6]
        assertFalse(requireNotNull(closedHat.vintageDrumPatch).hasSampleHatDecay)
        assertFalse(requireNotNull(openHat.vintageDrumPatch).hasSampleHatDecay)
        assertEquals(1, closedHat.muteGroup)
        assertEquals(closedHat.muteGroup, openHat.muteGroup)
    }

    @Test
    fun factoryBanksStayOriginalWhileCuratedGenresKeepHardwareTuningLimits() {
        val factoryDrumulator = VintageDrumSynth.factoryBanks.filter {
            it.machineGroup == VintageMachineGroup.DRUMULATOR
        }
        assertEquals(6, factoryDrumulator.size)
        assertTrue(factoryDrumulator.none { it.isModern })

        val menuGenres = VintageDrumSynth.menuBanksFor(VintageMachineGroup.DRUMULATOR).filter { it.isModern }
        assertEquals(0, menuGenres.size)
        for (genre in menuGenres) {
            val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                genre,
                Random(1985),
                activePadIndices = emptySet()
            )
            assertEquals(genre, resolved)
            assertEquals(16, pads.size)
            assertEquals(0f, requireNotNull(pads[0].vintageDrumPatch).pitchSemitones, 0f)
        }
    }

    @Test
    fun stockSetTuningAndHatDecayStayInTheirSampleBankLimits() {
        val (_, pads) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.DRUMULATOR_STOCK,
            Random(1985),
            activePadIndices = emptySet()
        )
        val kick = requireNotNull(pads[0].vintageDrumPatch)
        assertTrue(kick.hasSampleTuning)
        assertEquals(5f, kick.copy(pitchSemitones = 5f).validated().pitchSemitones, 0f)

        val closed = requireNotNull(pads[4].vintageDrumPatch)
        assertTrue(closed.hasSampleTuning)
        assertFalse(closed.hasSampleHatDecay)
        assertEquals(0.1f, closed.copy(decayScale = 0f).validated().decayScale, 0f)
        assertEquals(5f, closed.copy(pitchSemitones = 5f).validated().pitchSemitones, 0f)
    }
}
