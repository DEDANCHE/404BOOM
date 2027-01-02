package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class GlitchSynthTest {
    @Test
    fun allGenresGenerateSixteenValidGlitchPads() {
        for (genre in GlitchGenre.entries) {
            val pads = GlitchSynth.generateKit(
                genre = genre,
                rootNote = 60,
                scale = MusicalScale.NATURAL_MINOR,
                random = Random(2027)
            )
            assertEquals(16, pads.size)
            assertTrue(pads.all { it.glitchPatch != null })
            if (genre != GlitchGenre.ANY) {
                assertTrue(pads.all { it.glitchPatch!!.style in genre.styles })
            }
        }
    }

    @Test
    fun allGlitchStylesRenderFiniteAudibleAudioAt48kAnd96k() {
        for (style in GlitchStyle.entries) {
            val patch = GlitchPatch(style = style, seed = 99).validated()
            val buf48 = GlitchSynth.renderFloat(patch, sampleRate = 48000)
            assertTrue("Empty 48k render for $style", buf48.isNotEmpty())
            assertTrue("Non-finite 48k sample for $style", buf48.all { it.isFinite() })
            val peak48 = buf48.maxOf { abs(it) }
            assertTrue("Silent 48k render for $style", peak48 > 0.05f)
            assertTrue("Over-unity 48k render for $style: $peak48", peak48 <= 1.001f)

            val buf96 = GlitchSynth.renderFloat(patch, sampleRate = 96000)
            assertTrue("Non-finite 96k sample for $style", buf96.all { it.isFinite() })
            val peak96 = buf96.maxOf { abs(it) }
            assertTrue("Silent 96k render for $style", peak96 > 0.05f)
            assertTrue("Over-unity 96k render for $style: $peak96", peak96 <= 1.001f)
            val ratio = buf96.size.toDouble() / buf48.size.toDouble()
            assertTrue("Expected ~2x sample count at 96k for $style, got $ratio", ratio in 1.95..2.05)
        }
    }

    @Test
    fun knobsAndSimilaritySupportGlitchPatch() {
        val patch = GlitchPatch(style = GlitchStyle.MODEM_FSK, freqHz = 1270f, seed = 13).validated()
        val pad = KitPad(0, patch.formattedName(), ShortArray(0), glitchPatch = patch)
        assertTrue(SynthKnobBank.supportsPad(pad))
        val knobs = SynthKnobBank.knobsForPad(pad)
        assertEquals(8, knobs.size)
        val tweaked = SynthKnobBank.applyNormalized(pad, "glt.f0", 0.78f)
        assertNotNull(tweaked.glitchPatch)
        assertTrue(tweaked.glitchPatch!!.freqHz > patch.freqHz)

        val twin = KitPad(1, patch.formattedName(), ShortArray(0), glitchPatch = patch)
        assertTrue(pad.similarHit(twin))
        val separated = twin.separateStrike(listOf(pad))
        assertFalse(pad.similarHit(separated))
    }

    @Test
    fun renderEnergyIsConsistentBetween48kAnd96kAcrossGlitchFamilies() {
        fun rms(buf: FloatArray): Double {
            var acc = 0.0
            for (v in buf) acc += v.toDouble() * v.toDouble()
            return kotlin.math.sqrt(acc / buf.size.coerceAtLeast(1))
        }
        for (style in GlitchStyle.entries) {
            val patch = GlitchPatch(style = style, seed = 51).validated()
            val r48 = rms(GlitchSynth.renderFloat(patch, 48000))
            val r96 = rms(GlitchSynth.renderFloat(patch, 96000))
            val ratio = r96 / r48.coerceAtLeast(1e-9)
            assertTrue("48k vs 96k RMS drift for $style: $ratio", ratio in 0.72..1.38)
        }
    }

    @Test
    fun extremeCrushAndLowBitsStayFiniteAcrossAllGlitchStyles() {
        for (style in GlitchStyle.entries) {
            val extreme = GlitchPatch(
                style = style,
                crush = 1.0f,
                bits = 3,
                toneHz = 14000f,
                drive = 0.95f,
                seed = 23
            ).validated()
            val buf = GlitchSynth.renderFloat(extreme, 48000)
            assertTrue("Non-finite extreme output for $style", buf.all { it.isFinite() })
            val peak = buf.maxOf { abs(it) }
            assertTrue("Silent extreme output for $style", peak > 0.05f)
            assertTrue("Over-unity extreme output for $style: $peak", peak <= 1.001f)
        }
    }

    @Test
    fun externalCalibrationOrdersLongModemAboveCrispRadarAndGrittierStatic() {
        val modem = GlitchCalibration.apply(GlitchPatch(style = GlitchStyle.MODEM_FSK, seed = 10))
        val radar = GlitchCalibration.apply(GlitchPatch(style = GlitchStyle.RADAR_BEEP, seed = 10))
        val staticSlice = GlitchCalibration.apply(GlitchPatch(style = GlitchStyle.STATIC_SLICE, seed = 10))
        assertTrue("MODEM_FSK should last longer than RADAR_BEEP", modem.decayMs > radar.decayMs)
        assertTrue("STATIC_SLICE drive should exceed RADAR_BEEP", staticSlice.drive > radar.drive)
    }
}
