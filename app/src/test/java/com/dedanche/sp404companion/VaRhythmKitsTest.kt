package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.PadPatchStorage
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class VaRhythmKitsTest {
    private val titles = listOf(KitFlavor.TR808_CLASSIC, KitFlavor.TR909_CLASSIC)

    @Test fun everyStyleBelongsToAtLeastOneMachine() {
        val legacy = KitFlavor.entries.filter { it != KitFlavor.RANDOM && it.rhythmModel == VaRhythmModel.VA }
        val variants = KitFlavor.entries.filter { it.baseStyle != null }
        assertEquals(legacy.toSet(), variants.mapNotNull { it.baseStyle }.toSet())
        assertTrue(variants.isNotEmpty())

        for (variant in variants) {
            assertEquals(variant.baseStyle?.suggestedBpm(), variant.suggestedBpm())
            val pads = KitGenerator.generateRandomKit(variant, random = Random(123), activePadIndices = emptySet())
            assertEquals((0..15).toList(), pads.map { it.padIndex })
            assertTrue(pads.all { it.drumPatch?.rhythmModel == variant.rhythmModel && it.pcm.isEmpty() })
        }
        val wildcard = Random(404)
        val resolved = (1..30).map { KitGenerator.resolveFlavor(KitFlavor.RANDOM, wildcard) }
        assertTrue(resolved.all { it.rhythmModel == VaRhythmModel.TR808 || it.rhythmModel == VaRhythmModel.TR909 })
        assertTrue(resolved.any { it.rhythmModel == VaRhythmModel.TR808 })
        assertTrue(resolved.any { it.rhythmModel == VaRhythmModel.TR909 })
    }

    @Test fun machinePatchesRenderAllVoicesAndKeepTheirIdentity() {
        for (flavor in titles) {
            val kit = KitGenerator.generateRandomKit(flavor, random = Random(808909))
            val unrendered = KitGenerator.generateRandomKit(flavor, random = Random(808909), activePadIndices = emptySet())
            val reroll = KitGenerator.generateRandomKit(flavor, random = Random(909808), activePadIndices = emptySet())
            assertEquals(16, kit.size)
            assertEquals(kit.map { it.drumPatch }, unrendered.map { it.drumPatch })
            assertNotEquals(unrendered.map { it.drumPatch }, reroll.map { it.drumPatch })
            assertEquals(ChokeGroups.HATS, kit[4].muteGroup)
            assertEquals(ChokeGroups.HATS, kit[6].muteGroup)
            assertTrue("Open hat must ring longer", kit[6].pcm.size > kit[4].pcm.size)
            when (flavor) {
                KitFlavor.TR808_CLASSIC -> {
                    assertTrue("808 clave lost its upper resonance", highBandEnergyShare(kit[13].pcm, 1500.0) > 0.48)
                    assertTrue("808 rim should decay before the cowbell", energyTimeMs(kit[7].pcm) < energyTimeMs(kit[11].pcm))
                }
                KitFlavor.TR909_CLASSIC -> {
                    assertTrue("909 ride lost its upper modes", highBandEnergyShare(kit[11].pcm, 5500.0) > 0.35)
                    val kickTimes = listOf(kit[0], kit[2], kit[1]).map { energyTimeMs(it.pcm) }
                    assertTrue("909 kick decay settings should remain ordered", kickTimes.zipWithNext().all { (long, short) -> long > short })
                    assertTrue("909 main kick decay outside calibration range", kickTimes[1] in 53.0..104.0)
                }
                else -> error("Unexpected machine kit")
            }
            for (pad in kit) {
                val tag = "${flavor.name} ${pad.name}"
                assertTrue("$tag inaudible", pad.pcm.maxOf { abs(it.toInt()) } > 400)
                assertEquals("$tag start", 0, pad.pcm.first().toInt())
                assertTrue("$tag release", abs(pad.pcm.last().toInt()) < 32)
                assertEquals(flavor.rhythmModel, pad.drumPatch?.rhythmModel)
                assertNull(pad.sub808Patch)
                val restored = PadPatchStorage.restore(KitPad(pad.padIndex, pad.name, pad.pcm), PadPatchStorage.encode(pad).orEmpty())
                assertEquals(pad.drumPatch, restored.drumPatch)
            }
            val shaped = KitShaper.shapeKit(unrendered, KitDynamicsMode.HARD_127, TailLimitMode.FULL, 808909,
                activePadIndices = setOf(2, 4, 15))
            assertTrue(shaped.filter { it.padIndex in setOf(2, 4, 15) }.all { it.renderRecipe != null && it.pcm.isNotEmpty() })
        }
    }

    private fun energyTimeMs(pcm: ShortArray): Double {
        val targetEnergy = pcm.sumOf { it.toLong() * it } * 0.9
        var energy = 0L
        for ((i, sample) in pcm.withIndex()) {
            energy += sample.toLong() * sample
            if (energy >= targetEnergy) return i * 1000.0 / DrumSynth.SAMPLE_RATE
        }
        error("No energy in render")
    }

    private fun highBandEnergyShare(pcm: ShortArray, cutoff: Double): Double {
        val filter = BiquadFilter(cutoff, DrumSynth.SAMPLE_RATE, highPass = true)
        var total = 0.0
        var high = 0.0
        for (sample in pcm) {
            val x = sample / 32768.0
            val y = filter.process(x)
            total += x * x
            high += y * y
        }
        return high / total
    }

    @Test fun selectedGenreAffectsTheMachineControls() {
        fun kick(flavor: KitFlavor): DrumPatch = KitGenerator.generateRandomKit(
            flavor, random = Random(8765), activePadIndices = emptySet()
        )[2].drumPatch!!
        assertNotEquals(kick(KitFlavor.TR808_MIAMI_BASS).decayMs, kick(KitFlavor.TR808_BOOM_BAP).decayMs)
        assertNotEquals(kick(KitFlavor.TR909_ACID_RAVE).decayMs, kick(KitFlavor.TR909_UK_GARAGE).decayMs)
        assertEquals(0f, kick(KitFlavor.TR909_ACID_RAVE).bridgeMix, 0f)
        assertTrue(kick(KitFlavor.TR808_MIAMI_BASS).bridgeMix > .8f)
        val legacyPatch = DrumPatch.default(DrumVoice.KICK)
        val legacyPad = KitPad(0, "Kick", ShortArray(0), drumPatch = legacyPatch)
        assertEquals(legacyPatch, PadPatchStorage.restore(
            legacyPad.copy(drumPatch = null), PadPatchStorage.encode(legacyPad).orEmpty()
        ).drumPatch)
    }

    @Test fun machineFallbackVoicesPreserveTheirRhythmIdentity() {
        for (voice in listOf(DrumVoice.SHAKER, DrumVoice.COWBELL, DrumVoice.PERC)) {
            val absent909 = VaRhythmKits.randomPatch(voice, KitFlavor.TR909_CLASSIC, Random(909 + voice.ordinal))
            assertEquals(VaRhythmModel.TR909, absent909.rhythmModel)
            assertEquals(voice, absent909.voice)
        }
    }

    @Test fun tr909TomsAlwaysStayOrderedLowMidHigh() {
        for (seed in 1..20) {
            val kit = KitGenerator.generateRandomKit(
                KitFlavor.TR909_TECHNO_CLUB,
                random = Random(seed),
                activePadIndices = emptySet()
            )
            val lt = kit[9].drumPatch!!.pitchHz
            val mt = kit[13].drumPatch!!.pitchHz
            val ht = kit[10].drumPatch!!.pitchHz
            assertTrue("Seed $seed inverted 909 toms: LT=$lt MT=$mt HT=$ht", lt < mt && mt < ht)
        }
    }

    @Test fun tr808CowbellAndMaracasHaveHealthySpectraAndNoEnvelopeInversion() {
        val kit = KitGenerator.generateRandomKit(KitFlavor.TR808_CLASSIC, random = Random(808))
        val maracas = kit[5].pcm
        val cowbell = kit[11].pcm
        assertTrue("808 Maracas should keep bright energy > 4 kHz", highBandEnergyShare(maracas, 4000.0) > 0.35)
        assertTrue("808 Cowbell should sustain past 120 ms", energyTimeMs(cowbell) > 120.0)
        assertTrue("808 Cowbell should keep audible body < 1.2 kHz", highBandEnergyShare(cowbell, 1200.0) < 0.92)
    }
}
