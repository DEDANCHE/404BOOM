package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.DrumulatorSampleBank
import com.dedanche.sp404companion.core.audio.Rx5SampleBank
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
                    "Kick-01.bin", "Kick-02.bin", "Snare-01.bin", "Clap.bin",
                    "Closed_Hi_Hat-01.bin", "Closed_Hi_Hat-02.bin", "Open_Hi_Hat.bin",
                    "Rim_Shot.bin", "Tom-01.bin", "Tom-02.bin", "Tom-03.bin",
                    "Cowbell.bin", "Snare-02.bin", "Clave.bin", "Ride-01.bin", "Snare-03.bin"
                )
                "rock" -> listOf(
                    "Kick-01.bin", "Kick-02.bin", "Snare-01.bin", "Clap.bin",
                    "Closed_Hi_Hat.bin", "Snare-02.bin", "Open_Hi_Hat.bin", "Snare-04.bin",
                    "Tom-01.bin", "Tom-02.bin", "T00.bin", "T01.bin",
                    "Kick-03.bin", "Snare-03.bin", "Ride.bin", "Crash.bin"
                )
                "jazz" -> listOf(
                    "Kick.bin", "K03.bin", "Snare.bin", "S04.bin",
                    "Closed_Hi_Hat.bin", "Rim.bin", "Open_Hi_Hat.bin", "S03.bin",
                    "Tom-01.bin", "Tom-02.bin", "Tom-03.bin", "K04.bin",
                    "Ride-02.bin", "Ride.bin", "Crash.bin", "China.bin"
                )
                "electric1" -> listOf(
                    "Kick.bin", "K01.bin", "S00.bin", "Clap.bin",
                    "Closed_Hi_Hat.bin", "Rim.bin", "Open_Hi_Hat.bin", "K02.bin",
                    "Tom-01.bin", "Tom-02.bin", "Tom-03.bin", "Cowbell.bin",
                    "S01.bin", "Tamb.bin", "Slap.bin", "Snare.bin"
                )
                "electric2" -> listOf(
                    "Kick-01.bin", "Kick-02.bin", "Snare-01.bin", "Snare-02.bin",
                    "Closed_Hi_Hat.bin", "Kick-03.bin", "Open_Hi_Hat.bin", "Slap.bin",
                    "Tom-01.bin", "Tom-02.bin", "Tom-03.bin", "Tamb.bin",
                    "Snare-03.bin", "Sync_Cym.bin", "Ride.bin", "China.bin"
                )
                else -> listOf(
                    "Kick.bin", "Electric_Kick.bin", "Snare.bin", "Clap.bin",
                    "Close_Hi_Hat.bin", "Rim.bin", "Open_Hi_Hat.bin", "Shot.bin",
                    "Tom-01.bin", "Tom-02.bin", "Car_Beep.bin", "Cabasa.bin",
                    "Dog.bin", "Gun_Fire.bin", "Ride.bin", "Crash.bin"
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
            "Clap.bin", "Clave.bin", "Closed_Hi_Hat-01.bin", "Closed_Hi_Hat-02.bin",
            "Cowbell.bin", "Kick-01.bin", "Kick-02.bin", "Open_Hi_Hat.bin",
            "Ride-01.bin", "Rim_Shot.bin", "Snare-01.bin", "Snare-02.bin",
            "Snare-03.bin", "Tom-01.bin", "Tom-02.bin", "Tom-03.bin"
        )
        for (name in names) {
            assertTrue(
                name,
                javaClass.getResourceAsStream("/old/drumulator/stock/$name") != null
            )
        }
        assertEquals(
            Rx5SampleBank.FIRST_ID,
            DrumulatorSampleBank.FIRST_ID + DrumulatorSampleBank.VOICE_COUNT
        )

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
        assertEquals(5, menuGenres.size)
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
        assertFalse(kick.hasSampleTuning)
        assertEquals(kick, kick.copy(pitchSemitones = 5f, modernMode = true).validated())

        val closed = requireNotNull(pads[4].vintageDrumPatch)
        assertFalse(closed.hasSampleTuning)
        assertFalse(closed.hasSampleHatDecay)
        assertEquals(closed, closed.copy(decayScale = 0f, pitchSemitones = 5f).validated())
    }
}
