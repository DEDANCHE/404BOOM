package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class HybridPerformanceTest {
    private fun kit(g: HybridDrumGenre, seed: Int = 404) = HybridDrumSynth.generateRandomHybridKit(
        g, 36, MusicalScale.NATURAL_MINOR, Random(seed), emptySet()
    )

    @Test fun familyAndStrokeTrackKitRatherThanRenderOrder() {
        for (genre in HybridDrumGenre.entries - HybridDrumGenre.ANY) {
            val pads = kit(genre)
            val patches = pads.map { checkNotNull(it.hybridPatch) }
            assertEquals(patches, kit(genre).map { it.hybridPatch })
            assertEquals(1, patches.slice(4..6).map { it.familySeed }.distinct().size)
            assertEquals(patches[8].familySeed, patches[9].familySeed)
            assertEquals(listOf(0, 1), patches.slice(8..9).map { it.stroke })
            assertEquals(2, patches[5].stroke)
            assertEquals(listOf(2, 3, 1), pads.slice(4..6).map { it.hatPriority() })
            assertEquals(2, patches[10].stroke)
            assertFalse(pads[2].similarHit(pads[10]))
            assertTrue(pads[2].similarHit(pads[2].copy(name = "duplicate")))
        }
    }

    @Test fun eachGestureChangesTheHitAndObeysLayerMute() {
        for (pad in kit(HybridDrumGenre.BOOM_BAP_NY)) {
            val p = checkNotNull(pad.hybridPatch)
            val hits = p.strokes.indices.map { stroke ->
                val selected = p.copy(stroke = stroke)
                val x = HybridDrumSynth.renderFloat(selected)
                assertTrue(x.all { it.isFinite() && abs(it) <= 1f })
                assertTrue(x.any { abs(it) > .001f })
                assertTrue(HybridDrumSynth.renderFloat(selected.copy(bodyMix = 0f, noiseMix = 0f, attackMix = 0f)).all { it == 0f })
                x.contentHashCode()
            }
            assertEquals(pad.name, hits.size, hits.distinct().size)
        }
    }

    @Test fun previousRecipesIgnoreNewGestures() {
        val p = checkNotNull(kit(HybridDrumGenre.BOOM_BAP_NY)[15].hybridPatch)
        SynthesisRenderProfile.at(SynthesisRenderProfile.DYNAMIC_EXCITATION) {
            assertArrayEquals(HybridDrumSynth.renderFloat(p), HybridDrumSynth.renderFloat(
                p.copy(stroke = 3, roughness = 1f, density = .1f)), 0f)
        }
    }

    @Test fun platePreviewUsesSameMasterAsExport() {
        val pad = KitPad(15, "ride", ShortArray(0), drumPatch = DrumPatch.default(DrumVoice.CYMBAL))
        fun render(rate: Int) = KitShaper.resolvePadFloatForExport(pad, listOf(pad), null, false, sampleRate = rate).first
        val reduced = com.dedanche.sp404companion.core.usb.ExportRateConverter.halfRate(render(96000), 1)
        assertArrayEquals(reduced, render(48000), 0f)
    }

    @Test fun lockedMainSnareKeepsItsGhostTuningOnReroll() {
        for (genre in HybridDrumGenre.entries - HybridDrumGenre.ANY) {
            val held = kit(genre, 404)
            val rerolled = HybridDrumSynth.generateAtTempo(
                genre = genre,
                rootNote = 36,
                scale = MusicalScale.NATURAL_MINOR,
                random = Random(999),
                activePadIndices = emptySet(),
                tempo = null,
                locked = mapOf(2 to held[2])
            )
            assertEquals(held[2], rerolled[2])
            assertEquals(
                "$genre ghost snare retuned against a locked main snare",
                rerolled[2].hybridPatch?.baseHz,
                rerolled[10].hybridPatch?.baseHz
            )
        }
    }

    @Test fun rawGeneratedSnaresDoNotHardClipAtFullVelocity() {
        SynthesisRenderProfile.at(SynthesisRenderProfile.EXPRESSIVE) {
            for (genre in listOf(HybridDrumGenre.HOODTRAP_JERSEY, HybridDrumGenre.BAILE_FUNK)) {
                val snare = checkNotNull(kit(genre)[2].hybridPatch)
                val rendered = HybridDrumSynth.renderFloat(snare, velocity = 127)
                assertTrue("$genre", rendered.all { it.isFinite() && abs(it) < 1f })
            }
        }
    }

    @Test fun liveKickPreviewUsesDistinctRoundRobinAttacks() {
        val raw = kit(HybridDrumGenre.UK_GARAGE)[0]
        val pad = KitShaper.shapeKit(
            pads = listOf(raw),
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 404,
            previewStandardRate = true
        ).single()
        val sample = requireNotNull(HybridPreviewSample.build(pad))
        for (layer in 0 until 3) {
            val first = layer * 2 * sample.frames
            val second = first + sample.frames
            assertFalse(
                "HYB kick velocity layer $layer has duplicate round-robin attacks",
                sample.attacks.sliceArray(first until first + sample.frames)
                    .contentEquals(sample.attacks.sliceArray(second until second + sample.frames))
            )
        }
    }
}
