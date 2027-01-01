package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class ReggaeSkankSynthTest {
    @Test
    fun allFourDryGenresGenerateSixteenVariedPadsForChosenInstrument() {
        val concrete = listOf(
            ReggaeSkankGenre.GUITAR,
            ReggaeSkankGenre.PIANO,
            ReggaeSkankGenre.ORGAN,
            ReggaeSkankGenre.NYABINGHI
        )
        for (genre in concrete) {
            val pads = ReggaeSkankSynth.generateKit(
                genre = genre,
                rootNote = 60,
                scale = MusicalScale.NATURAL_MINOR,
                random = Random(42)
            )
            assertEquals(16, pads.size)
            assertTrue(pads.all { it.skankPatch != null })
            assertTrue(pads.all { it.skankPatch!!.style == genre.style })
            val arts = pads.map { it.skankPatch!!.articulation }.toSet()
            assertTrue("Expected varied articulations for $genre", arts.size >= 5)
            val chords = pads.map { "${it.skankPatch!!.rootMidi}:${it.skankPatch!!.voicing}:${it.skankPatch!!.inversion}" }.toSet()
            assertTrue("Expected varied chords for $genre", chords.size >= 6)
        }
        val resolved = ReggaeSkankSynth.resolveGenre(ReggaeSkankGenre.ANY, Random(7))
        assertNotNull(resolved.style)
    }

    @Test
    fun allStylesAndArticulationsRenderFiniteAudioAt48kAnd96k() {
        for (style in ReggaeSkankStyle.entries) {
            for (art in ReggaeSkankArticulation.entries) {
                val patch = ReggaeSkankPatch(
                    style = style,
                    articulation = art,
                    rootMidi = 60,
                    voicing = 0,
                    inversion = 1,
                    seed = 123
                ).validated()
                val buf48 = ReggaeSkankSynth.renderFloat(patch, sampleRate = 48000)
                assertTrue("Empty 48k buffer for $style/$art", buf48.isNotEmpty())
                assertTrue("Non-finite sample for $style/$art", buf48.all { it.isFinite() })
                val peak48 = buf48.maxOf { abs(it) }
                assertTrue("Silent 48k render for $style/$art", peak48 > 0.01f)
                assertTrue("Over-unity 48k render for $style/$art: $peak48", peak48 <= 1.001f)

                if (art == ReggaeSkankArticulation.CHOP) {
                    val buf96 = ReggaeSkankSynth.renderFloat(patch, sampleRate = 96000)
                    assertTrue(buf96.isNotEmpty())
                    assertTrue(buf96.all { it.isFinite() })
                    val ratio = buf96.size.toDouble() / buf48.size.toDouble()
                    assertTrue("Expected ~2x sample count at 96k, got $ratio", ratio in 1.95..2.05)
                }
            }
        }
    }

    @Test
    fun hitSimilarityAndSeparationPreserveSkankHarmony() {
        val base = ReggaeSkankPatch(
            style = ReggaeSkankStyle.STRAT_CHOP,
            articulation = ReggaeSkankArticulation.CHOP,
            rootMidi = 62,
            voicing = 0,
            inversion = 0,
            decayMs = 120f,
            toneHz = 3600f,
            strumMs = 7.5f,
            seed = 99
        ).validated()
        val padA = KitPad(0, base.formattedName(), ShortArray(0), skankPatch = base)
        val padB = KitPad(1, base.formattedName(), ShortArray(0), skankPatch = base)
        val otherArt = KitPad(2, "OTHER", ShortArray(0), skankPatch = base.copy(articulation = ReggaeSkankArticulation.MUTED))
        assertTrue(padA.similarHit(padB))
        assertFalse(padA.similarHit(otherArt))

        val separated = padB.separateStrike(listOf(padA))
        val sep = separated.skankPatch!!
        assertEquals(base.style, sep.style)
        assertEquals(base.articulation, sep.articulation)
        assertEquals(base.rootMidi, sep.rootMidi)
        assertEquals(base.voicing, sep.voicing)
        assertEquals(base.inversion, sep.inversion)
        assertFalse(padA.similarHit(separated))
    }

    @Test
    fun wavResampleFloatIsolatesNaNAndUsesAdmission() {
        val input = FloatArray(1024) { i -> if (i == 100) Float.NaN else 0.25f * kotlin.math.sin(i * 0.05).toFloat() }
        val same = WavFileDecoder.resampleFloat(input, channels = 1, sourceRate = 48000, targetRate = 48000)
        assertEquals(input.size, same.size)
        assertTrue(same.all { it.isFinite() })
        assertEquals(0f, same[100], 0f)

        val resampled = WavFileDecoder.resampleFloat(input, channels = 1, sourceRate = 44100, targetRate = 48000)
        assertTrue(resampled.isNotEmpty())
        assertTrue(resampled.all { it.isFinite() })
    }
}
