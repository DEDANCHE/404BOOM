package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class ArcadeSynthTest {
    @Test
    fun allGenresGenerateSixteenValidArcadePads() {
        for (genre in ArcadeGenre.entries) {
            val pads = ArcadeSynth.generateKit(
                genre = genre,
                rootNote = 60,
                scale = MusicalScale.NATURAL_MINOR,
                random = Random(2027)
            )
            assertEquals(16, pads.size)
            assertTrue(pads.all { it.arcadePatch != null })
            if (genre != ArcadeGenre.ANY) {
                assertTrue(pads.all { it.arcadePatch!!.style in genre.styles })
            }
        }
    }

    @Test
    fun allArcadeStylesRenderFiniteAudibleAudioAt48kAnd96k() {
        for (style in ArcadeStyle.entries) {
            val patch = ArcadePatch(style = style, seed = 88).validated()
            val buf48 = ArcadeSynth.renderFloat(patch, sampleRate = 48000)
            assertTrue("Empty 48k render for $style", buf48.isNotEmpty())
            assertTrue("Non-finite 48k sample for $style", buf48.all { it.isFinite() })
            val peak48 = buf48.maxOf { abs(it) }
            assertTrue("Silent 48k render for $style", peak48 > 0.05f)
            assertTrue("Over-unity 48k render for $style: $peak48", peak48 <= 1.001f)

            val buf96 = ArcadeSynth.renderFloat(patch, sampleRate = 96000)
            assertTrue("Non-finite 96k sample for $style", buf96.all { it.isFinite() })
            val peak96 = buf96.maxOf { abs(it) }
            assertTrue("Silent 96k render for $style", peak96 > 0.05f)
            assertTrue("Over-unity 96k render for $style: $peak96", peak96 <= 1.001f)
            val ratio = buf96.size.toDouble() / buf48.size.toDouble()
            assertTrue("Expected ~2x sample count at 96k for $style, got $ratio", ratio in 1.95..2.05)
        }
    }

    @Test
    fun knobsAndSimilaritySupportArcadePatch() {
        val patch = ArcadePatch(style = ArcadeStyle.COIN_PICKUP, freqHz = 988f, seed = 11).validated()
        val pad = KitPad(0, patch.formattedName(), ShortArray(0), arcadePatch = patch)
        assertTrue(SynthKnobBank.supportsPad(pad))
        val knobs = SynthKnobBank.knobsForPad(pad)
        assertEquals(8, knobs.size)
        val tweaked = SynthKnobBank.applyNormalized(pad, "arc.f0", 0.78f)
        assertNotNull(tweaked.arcadePatch)
        assertTrue(tweaked.arcadePatch!!.freqHz > patch.freqHz)

        val twin = KitPad(1, patch.formattedName(), ShortArray(0), arcadePatch = patch)
        assertTrue(pad.similarHit(twin))
        val separated = twin.separateStrike(listOf(pad))
        assertFalse(pad.similarHit(separated))
    }

    @Test
    fun renderEnergyIsConsistentBetween48kAnd96kAcrossArcadeFamilies() {
        fun rms(buf: FloatArray): Double {
            var acc = 0.0
            for (v in buf) acc += v.toDouble() * v.toDouble()
            return kotlin.math.sqrt(acc / buf.size.coerceAtLeast(1))
        }
        for (style in ArcadeStyle.entries) {
            val patch = ArcadePatch(style = style, seed = 64).validated()
            val r48 = rms(ArcadeSynth.renderFloat(patch, 48000))
            val r96 = rms(ArcadeSynth.renderFloat(patch, 96000))
            val ratio = r96 / r48.coerceAtLeast(1e-9)
            assertTrue("48k vs 96k RMS drift for $style: $ratio", ratio in 0.72..1.38)
        }
    }

    @Test
    fun explosionShortAndLongLfsrModesAreBothDistinctAndFinite() {
        val shortBuf = ArcadeSynth.renderFloat(ArcadePatch(style = ArcadeStyle.EXPLOSION_8BIT, seed = 42).validated(), 48000)
        val longBuf = ArcadeSynth.renderFloat(ArcadePatch(style = ArcadeStyle.EXPLOSION_8BIT, seed = 43).validated(), 48000)
        assertTrue(shortBuf.all { it.isFinite() })
        assertTrue(longBuf.all { it.isFinite() })
        var diff = 0.0
        for (i in shortBuf.indices) diff += abs((shortBuf[i] - longBuf[i]).toDouble())
        assertTrue("Expected distinct 7-bit vs 15-bit LFSR explosions", diff > 50.0)
    }

    @Test
    fun extremeLowBitDepthStaysFiniteAndAudibleAcrossAllStyles() {
        for (style in ArcadeStyle.entries) {
            val lowBit = ArcadePatch(style = style, bits = 3, toneHz = 14000f, drive = 0.9f, seed = 17).validated()
            val buf = ArcadeSynth.renderFloat(lowBit, 48000)
            assertTrue("Non-finite 3-bit output for $style", buf.all { it.isFinite() })
            val peak = buf.maxOf { abs(it) }
            assertTrue("Silent 3-bit output for $style", peak > 0.05f)
            assertTrue("Over-unity 3-bit output for $style: $peak", peak <= 1.001f)
        }
    }

    @Test
    fun externalCalibrationOrdersBrightScoreAboveDarkExplosionAndLongerPowerUp() {
        val score = ArcadeCalibration.apply(ArcadePatch(style = ArcadeStyle.SCORE_DING, seed = 10))
        val boom = ArcadeCalibration.apply(ArcadePatch(style = ArcadeStyle.EXPLOSION_8BIT, seed = 10))
        val blip = ArcadeCalibration.apply(ArcadePatch(style = ArcadeStyle.MENU_BLIP, seed = 10))
        assertTrue("SCORE_DING cutoff should exceed EXPLOSION_8BIT", score.toneHz > boom.toneHz)
        assertTrue("EXPLOSION_8BIT drive should exceed SCORE_DING", boom.drive > score.drive)
        assertTrue("EXPLOSION_8BIT should last longer than MENU_BLIP", boom.decayMs > blip.decayMs)
    }
}
