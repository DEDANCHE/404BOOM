package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test

class ExcitationNoiseTest {
    @Test fun pedalAndSlapAllowDirectAndOversampledRenderClocks() {
        for (rate in listOf(48000, 96000, 192000, 384000)) {
            for (art in listOf(VoiceArticulation.PEDAL, VoiceArticulation.SLAP)) {
                val voice = if (art == VoiceArticulation.PEDAL) DrumVoice.CLOSED_HAT else DrumVoice.TOM
                val filter = VoiceRefinement(voice, art, 404, rate, .1)
                val output = DoubleArray(rate / 100) { filter.process(0.0, it.toDouble() / rate, 240.0) }
                assertTrue(output.all { it.isFinite() })
                assertTrue(output.any { abs(it) > .001 })
            }
        }
    }

    @Test fun excitationKeepsItsClockAndSeparatesLayers() {
        val standard = ExcitationNoise(404L, 96000)
        val high = ExcitationNoise(404L, 192000)
        val folded = ExcitationNoise(404L, 384000)
        val second = ExcitationNoise(405L, 96000)
        var dc = 0.0
        var energy = 0.0
        var cross = 0.0
        repeat(32768) {
            val x = standard.next()
            repeat(2) { assertEquals(x, high.next(), 0.0) }
            repeat(4) { assertEquals(x, folded.next(), 0.0) }
            dc += x
            energy += x * x
            cross += x * second.next()
        }
        assertTrue(abs(dc / 32768) < .02)
        assertTrue(energy / 32768 in 0.31..0.35)
        assertTrue(abs(cross / energy) < .03)
    }

    @Test fun contactDampsTrebleAfterImpactAndNeverGeneratesSoundByItself() {
        for (voice in listOf(DrumVoice.TOM, DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL)) {
            val contact = checkNotNull(ContactNoise.forVoice(voice, 96000, 212.0, .14))
            assertEquals(0.0, contact.process(0.0), 0.0)
            var attack = 0.0
            var tail = 0.0
            repeat(24000) { i ->
                val y = contact.process(if (i % 2 == 0) 1.0 else -1.0)
                if (i < 240) attack += y * y
                if (i >= 23760) tail += y * y
            }
            assertTrue(voice.name, tail < attack * .6)
        }
    }

    @Test fun rideTracksPitchAndSeedAndIsRepeatableAcrossSampleRates() {
        fun ring(seed: Int, pitch: Double, rate: Int): DoubleArray {
            val bell = RideBell(seed, rate, pitch, .18)
            return DoubleArray(4800) {
                repeat(rate / 48000 - 1) { bell.next() }
                bell.next()
            }
        }
        val a = ring(404, 1200.0, 96000)
        assertArrayEquals(a, ring(404, 1200.0, 192000), 1e-8)
        assertFalse(a.contentEquals(ring(405, 1200.0, 96000)))
        assertFalse(a.contentEquals(ring(404, 1800.0, 96000)))
    }

    @Test fun hybridTextureRemainsAudibleAndMutedLayersStaySilent() {
        val patch = HybridDrumPatch(voice = DrumVoice.CYMBAL, baseHz = 3200f, decayMs = 95f,
            bodyMix = 0f, attackMix = 0f, noiseMix = .7f, seed = -404, voicingId = HybridVoicing.JAZZ.id)
        for (rate in listOf(48000, 96000)) OfflineRenderRate.at(rate) {
            assertTrue(HybridDrumSynth.renderFloat(patch.copy(noiseMix = 0f)).all { it == 0f })
            for (mode in HybridNoiseMode.entries) {
                val p = patch.copy(noiseMode = mode)
                val audio = HybridDrumSynth.renderFloat(p)
                assertTrue(audio.all { it.isFinite() && abs(it) <= 1f })
                assertTrue(audio.any { abs(it) > .001f })
                assertArrayEquals(audio, HybridDrumSynth.renderFloat(p), 0f)
            }
        }
    }

    @Test fun olderRecipesRetainThePreviousExcitation() {
        for (profile in SynthesisRenderProfile.entries.filterNot { it.dynamicExcitation }) {
            SynthesisRenderProfile.at(profile) {
                assertNull(ExcitationNoise.forRender(404L, 96000))
                assertNull(ContactNoise.forVoice(DrumVoice.TOM, 96000, 180.0, .12))
            }
        }
    }
}
