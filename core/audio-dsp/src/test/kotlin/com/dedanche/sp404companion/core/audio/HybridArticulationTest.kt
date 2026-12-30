package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridArticulationTest {
    @Test fun trapSnaresUseTheHeadPitchWithoutASecondTransposition() {
        for (seed in 404..467) {
            val drill = patches(HybridDrumGenre.DRILL, seed)
            val jersey = patches(HybridDrumGenre.HOODTRAP_JERSEY, seed)
            assertTrue(drill[2].baseHz in 248f..288f)
            assertTrue(jersey[2].baseHz in 195f..225f)
            for (kit in listOf(drill, jersey)) {
                assertTrue(kit[10].baseHz / kit[2].baseHz in .99f..1.01f)
            }
        }
    }

    @Test fun cymbalsAndHatsKeepTheirArticulationAcrossStyles() {
        for (genre in HybridDrumGenre.entries - HybridDrumGenre.ANY) {
            for (seed in 404..412) {
                val kit = patches(genre, seed)
                val closed = kit[4]
                val pedal = kit[5]
                val open = kit[6]
                assertEquals(closed.baseHz, pedal.baseHz, 0f)
                assertEquals(closed.baseHz, open.baseHz, 0f)
                assertTrue(open.decayMs > maxOf(closed.decayMs, pedal.decayMs))
                if (genre != HybridDrumGenre.BOOM_BAP_NY) {
                    assertTrue(pedal.toneHz < closed.toneHz)
                    for (p in listOf(closed, pedal, open, kit[15])) {
                        assertEquals(HybridFilterMode.BP, p.filterMode)
                        assertTrue(p.toneHz in 1800f..11000f)
                    }
                }
            }
        }
    }

    @Test fun boomPercussionSharesTomShellAndVariesArticulations() {
        val shells = mutableSetOf<Float>()
        val hands = mutableSetOf<Float>()
        val rims = mutableSetOf<Float>()
        val plates = mutableSetOf<Float>()
        for (seed in 404..531) {
            val kit = patches(HybridDrumGenre.BOOM_BAP_NY, seed)
            assertEquals(kit[8].modalQ, kit[9].modalQ, 0f)
            assertTrue(kit[9].decayMs <= kit[8].decayMs * .94f + .01f)
            shells.add(kit[8].modalQ)
            hands.add(kit[3].microDelayMs)
            rims.add(kit[7].modalQ)
            plates.add(kit[15].baseHz)
        }
        for (choices in listOf(shells, hands, rims, plates)) assertTrue(choices.size >= 8)
    }

    @Test fun boomHatsShareThePairAndChokeGroupAcrossArticulations() {
        val plates = mutableSetOf<Float>()
        for (seed in 404..531) {
            val kit = HybridDrumSynth.generateRandomHybridKit(
                HybridDrumGenre.BOOM_BAP_NY, 36, MusicalScale.NATURAL_MINOR, Random(seed)
            )
            val hats = kit.slice(4..6)
            assertTrue(hats.all { it.muteGroup == 1 })
            val (closed, pedal, open) = hats.map { requireNotNull(it.hybridPatch) }
            assertEquals(closed.baseHz, pedal.baseHz, 0f)
            assertEquals(closed.baseHz, open.baseHz, 0f)
            assertTrue(open.decayMs > maxOf(closed.decayMs, pedal.decayMs))
            plates.add(closed.modalQ)
        }
        assertEquals(8, plates.size)
    }

    @Test fun boomBapPairsAreRepeatableAndCoverAllShells() {
        val kicks = mutableSetOf<Pair<HybridBodyMode, Float>>()
        val snares = mutableSetOf<Float>()
        for (seed in 404..531) {
            val kit = patches(HybridDrumGenre.BOOM_BAP_NY, seed)
            assertEquals(kit, patches(HybridDrumGenre.BOOM_BAP_NY, seed))
            val main = kit[0].bodyMode to kit[0].grit
            assertTrue(main != (kit[1].bodyMode to kit[1].grit))
            kicks.add(main)
            snares.add(kit[2].bodyMix)
            assertTrue(kit[10].baseHz / kit[2].baseHz in .99f..1.01f)
        }
        assertTrue(kicks.size >= 8)
        assertTrue(snares.size >= 8)
    }

    private fun patches(genre: HybridDrumGenre, seed: Int, root: Int = 36, scale: MusicalScale = MusicalScale.NATURAL_MINOR) =
        HybridDrumSynth.generateRandomHybridKit(genre, root, scale, Random(seed))
            .map { requireNotNull(it.hybridPatch) }

    @Test fun tomPairFollowsScaleAndKeepsLowAndHighDistinct() {
        for (genre in HybridDrumGenre.entries - HybridDrumGenre.ANY) {
            for (scale in MusicalScale.entries) {
                for (root in 36..47) {
                    val kit = patches(genre, 404, root, scale)
                    val low = kit[8]
                    val high = kit[9]
                    assertEquals(DrumVoice.TOM, low.voice)
                    assertEquals(DrumVoice.TOM, high.voice)
                    assertTrue("$genre $scale $root", high.baseHz / low.baseHz in 1.30f..1.74f)
                    assertTrue(low.pitchEnvSemis < 8f && high.pitchEnvSemis < 8f)
                    assertTrue(low.decayMs > high.decayMs)
                }
            }
        }
    }

    @Test fun ghostAndBackbeatShareTuningButHaveDifferentArticulation() {
        for (genre in HybridDrumGenre.entries - HybridDrumGenre.ANY) {
            for (seed in 404..408) {
                val kit = patches(genre, seed)
                val main = kit[2]
                val ghost = kit[10]
                val label = "$genre seed=$seed"
                assertEquals(DrumVoice.SNARE, main.voice)
                assertEquals(DrumVoice.SNARE, ghost.voice)
                assertTrue(label, ghost.baseHz / main.baseHz in .99f..1.01f)
                assertTrue(label, ghost.attackMix < main.attackMix)
                assertTrue(label, ghost.pitchEnvSemis < main.pitchEnvSemis)
                assertTrue(label, ghost.noiseDecayRatio * ghost.decayMs < main.noiseDecayRatio * main.decayMs)
                assertTrue(label, ghost.level < main.level)
                assertTrue(label, ghost.seed != main.seed)
            }
        }
    }

    @Test fun snareWireControlIsIndependentFromBodyAndStick() {
        for (genre in HybridDrumGenre.entries - HybridDrumGenre.ANY) {
            val snare = patches(genre, 404)[2]
            val wireOnly = snare.copy(bodyMix = 0f, attackMix = 0f)
            val wires = HybridDrumSynth.renderFloat(wireOnly)
            val dry = HybridDrumSynth.renderFloat(snare.copy(noiseMix = 0f))
            for (layer in listOf(wires, dry)) {
                assertTrue(genre.name, layer.all { it.isFinite() && abs(it) <= 1f })
                assertTrue(genre.name, layer.maxOf { abs(it) } > .01f)
                assertEquals(0f, layer.last(), 0f)
            }
            assertTrue(HybridDrumSynth.renderFloat(wireOnly.copy(noiseMix = 0f)).all { it == 0f })
        }
    }

    private fun energy(samples: FloatArray, start: Int, count: Int): Double =
        (start until minOf(start + count, samples.size)).sumOf { samples[it].toDouble() * samples[it] }

    @Test fun kickReleasesBeforeNextSixteenthAndDrySnareHasNoSustainedRing() {
        OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            val rate = OfflineRenderRate.current
            for (genre in HybridDrumGenre.entries - HybridDrumGenre.ANY) {
                val kit = patches(genre, 404)
                for (p in kit.filter { it.voice == DrumVoice.KICK }) {
                    val hit = HybridDrumSynth.renderFloat(p)
                    val start = rate * 15 / genre.suggestedBpm()
                    val level = energy(hit, 0, rate / 25)
                    assertTrue("$genre kick", level > 0 && energy(hit, start, rate / 25) < level * .025)
                }
            }
            for (seed in 404..408) {
                val kit = patches(HybridDrumGenre.BOOM_BAP_NY, seed)
                for (p in listOf(kit[2], kit[10])) {
                    val hit = HybridDrumSynth.renderFloat(p)
                    assertTrue(hit.maxOf { abs(it) } > .02f)
                    assertEquals(0f, hit.last(), 0f)
                    assertTrue(energy(hit, rate / 10, rate / 40) < energy(hit, 0, rate / 40) * .003)
                }
            }
        }
    }
}
