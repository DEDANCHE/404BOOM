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
        val anyPads = ReggaeSkankSynth.generateKit(
            genre = ReggaeSkankGenre.ANY,
            rootNote = 60,
            scale = MusicalScale.NATURAL_MINOR,
            random = Random(7)
        )
        assertTrue(anyPads.all { it.skankPatch?.style == resolved.style })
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
                    for (sampleRate in listOf(16_000, 32_000, 44_100, 96_000, 192_000)) {
                        val rendered = ReggaeSkankSynth.renderFloat(patch, sampleRate = sampleRate)
                        assertTrue("Empty ${sampleRate}Hz render for $style", rendered.isNotEmpty())
                        assertTrue("Non-finite sample at ${sampleRate}Hz for $style", rendered.all { it.isFinite() })
                        val peak = rendered.maxOf { abs(it) }
                        assertTrue("Silent ${sampleRate}Hz render for $style", peak > 0.01f)
                        assertTrue("Over-unity ${sampleRate}Hz render for $style: $peak", peak <= 1.001f)
                        val ratio = rendered.size.toDouble() / buf48.size.toDouble()
                        val expected = sampleRate / 48_000.0
                        assertTrue(
                            "Unexpected sample count at ${sampleRate}Hz for $style: ratio=$ratio",
                            ratio in (expected * 0.98)..(expected * 1.02)
                        )
                        assertTrue(
                            "Non-deterministic render at ${sampleRate}Hz for $style",
                            rendered.contentEquals(ReggaeSkankSynth.renderFloat(patch, sampleRate = sampleRate))
                        )
                    }
                }
            }
        }
    }

    @Test
    fun allVoicingsAndInversionsProduceDistinctMusicalChordsAndArticulationContrast() {
        assertEquals(9, ReggaeSkankSynth.VOICING_NAMES.size)
        for (v in ReggaeSkankSynth.VOICING_NAMES.indices) {
            for (inv in 0..2) {
                val p = ReggaeSkankPatch(voicing = v, inversion = inv, rootMidi = 60).validated()
                val hz = ReggaeSkankSynth.chordNotesHz(p)
                assertTrue("Chord $v inv $inv should have >= 3 notes", hz.size >= 3)
                assertTrue("Chord $v inv $inv should be finite positive Hz", hz.all { it.isFinite() && it in 60.0..4000.0 })
            }
        }

        // Verify articulation acoustic contrast: MUTED decays faster than WIDE, SOFT < BRIGHT peak, DOUBLE has 2 hits.
        val base = ReggaeSkankPatch(style = ReggaeSkankStyle.STRAT_CHOP, rootMidi = 60, decayMs = 130f, seed = 77)
        val muted = ReggaeSkankSynth.renderFloat(base.copy(articulation = ReggaeSkankArticulation.MUTED), 48000)
        val wide = ReggaeSkankSynth.renderFloat(base.copy(articulation = ReggaeSkankArticulation.WIDE), 48000)
        assertTrue("WIDE should be longer than MUTED (${wide.size} vs ${muted.size})", wide.size > muted.size)

        val soft = ReggaeSkankSynth.renderFloat(base.copy(articulation = ReggaeSkankArticulation.SOFT), 48000)
        val bright = ReggaeSkankSynth.renderFloat(base.copy(articulation = ReggaeSkankArticulation.BRIGHT), 48000)
        assertTrue("SOFT peak should be lower than BRIGHT", soft.maxOf { abs(it) } < bright.maxOf { abs(it) })

        for (style in listOf(ReggaeSkankStyle.STRAT_CHOP, ReggaeSkankStyle.ORGAN_BUBBLE)) {
            val dbl = ReggaeSkankSynth.renderFloat(
                base.copy(style = style, articulation = ReggaeSkankArticulation.DOUBLE, bpm = 80),
                48000
            )
            val gapFrame = (48000 * (60.0 / 80.0 * 0.275)).toInt()
            val hit1Peak = (0 until gapFrame / 2).maxOf { abs(dbl[it]) }
            val hit2Peak = (gapFrame until minOf(dbl.size, gapFrame + 4800)).maxOf { abs(dbl[it]) }
            assertTrue("Expected audible first hit for $style DOUBLE ($hit1Peak)", hit1Peak > 0.15f)
            assertTrue("Expected audible second hit for $style DOUBLE ($hit2Peak)", hit2Peak > 0.15f)
        }

        val voicParam = EngineTweakRegistry.parameters(EngineTweakKind.SKANK).firstOrNull { it.unit == "skvoic" }
        assertNotNull("Expected skvoic parameter in EngineTweakRegistry", voicParam)
        assertEquals(ReggaeSkankSynth.VOICING_NAMES.lastIndex.toFloat(), voicParam!!.max, 1e-4f)
    }

    @Test
    fun padMutationSupportsSkankArticulationAttackColorAndTail() {
        val base = ReggaeSkankPatch(
            style = ReggaeSkankStyle.ORGAN_BUBBLE,
            articulation = ReggaeSkankArticulation.CHOP,
            rootMidi = 60,
            voicing = 7, // DOM7
            drive = 0.85f,
            seed = 55
        ).validated()
        val pad = KitPad(0, base.formattedName(), ShortArray(0), skankPatch = base)
        val targets = PadMutation.targets(pad, history = false)
        assertTrue(MutationTarget.ART in targets)
        assertTrue(MutationTarget.ATTACK in targets)
        assertTrue(MutationTarget.COLOR in targets)
        assertTrue(MutationTarget.TAIL in targets)

        val artMutated = PadMutation.edit(pad, MutationTarget.ART, intensity = 2, rng = Random(11), original = null)
        assertNotNull(artMutated)
        val newSkank = artMutated!!.skankPatch!!
        assertTrue(newSkank.articulation != base.articulation)
        assertEquals(newSkank.formattedName(), artMutated.name)

        // High drive + pre-speaker LPF produces finite, non-clipping audio across all 4 styles.
        for (style in ReggaeSkankStyle.entries) {
            val driven = ReggaeSkankSynth.renderFloat(base.copy(style = style, drive = 0.95f), 48000)
            assertTrue(driven.isNotEmpty())
            assertTrue(driven.all { it.isFinite() })
            assertTrue(driven.maxOf { abs(it) } <= 1.001f)
        }
    }

    @Test
    fun renderEnergyIsConsistentBetween48kAnd96kAcrossAllStylesAndMuted() {
        fun rms(buf: FloatArray): Double {
            var acc = 0.0
            for (v in buf) acc += v.toDouble() * v.toDouble()
            return kotlin.math.sqrt(acc / buf.size.coerceAtLeast(1))
        }
        val cases = ReggaeSkankStyle.entries.flatMapIndexed { styleIndex, style ->
            ReggaeSkankArticulation.entries.mapIndexed { artIndex, articulation ->
                ReggaeSkankPatch(
                    style = style,
                    articulation = articulation,
                    seed = 21 + styleIndex * ReggaeSkankArticulation.entries.size + artIndex
                )
            }
        }
        for (p in cases) {
            val r48 = rms(ReggaeSkankSynth.renderFloat(p, 48000))
            for (sampleRate in listOf(16_000, 32_000, 44_100, 96_000, 192_000)) {
                val rmsAtRate = rms(ReggaeSkankSynth.renderFloat(p, sampleRate))
                val ratio = rmsAtRate / r48.coerceAtLeast(1e-9)
                assertTrue(
                    "48k vs ${sampleRate / 1000}k RMS drift for ${p.style}/${p.articulation}: ratio=$ratio",
                    ratio in 0.72..1.35
                )
            }
        }
    }

    @Test
    fun externalBankCalibrationMatchesSpectralOrderingAndRegisterDecay() {
        // High-frequency energy ratio via first-difference energy (proxy for spectral brightness/centroid).
        fun hfProxy(buf: FloatArray): Double {
            var diffE = 0.0
            var totalE = 0.0
            val n = minOf(buf.size, 48000 * 120 / 1000)
            for (i in 1 until n) {
                val x = buf[i].toDouble()
                val d = x - buf[i - 1].toDouble()
                totalE += x * x
                diffE += d * d
            }
            return diffE / totalE.coerceAtLeast(1e-12)
        }

        val stratBright = ReggaeSkankCalibration.apply(
            ReggaeSkankPatch(style = ReggaeSkankStyle.STRAT_CHOP, articulation = ReggaeSkankArticulation.CHOP, rootMidi = 60, seed = 31)
        )
        val stratSoft = ReggaeSkankCalibration.apply(
            ReggaeSkankPatch(style = ReggaeSkankStyle.STRAT_CHOP, articulation = ReggaeSkankArticulation.SOFT, rootMidi = 60, seed = 31)
        )
        val nyab = ReggaeSkankCalibration.apply(
            ReggaeSkankPatch(style = ReggaeSkankStyle.NYABINGHI, articulation = ReggaeSkankArticulation.CHOP, rootMidi = 60, seed = 31)
        )
        val piano = ReggaeSkankCalibration.apply(
            ReggaeSkankPatch(style = ReggaeSkankStyle.PIANO_BANG, articulation = ReggaeSkankArticulation.CHOP, rootMidi = 60, seed = 31)
        )

        val stratHf = hfProxy(ReggaeSkankSynth.renderFloat(stratBright, 48000))
        val softHf = hfProxy(ReggaeSkankSynth.renderFloat(stratSoft, 48000))
        val nyabHf = hfProxy(ReggaeSkankSynth.renderFloat(nyab, 48000))
        val pianoHf = hfProxy(ReggaeSkankSynth.renderFloat(piano, 48000))

        assertTrue("Calibrated Strat should be brighter than Nylon ($stratHf vs $nyabHf)", stratHf > nyabHf)
        assertTrue("Calibrated Strat should be brighter than Upright Piano ($stratHf vs $pianoHf)", stratHf > pianoHf)
        assertTrue("Calibrated Strat SOFT should be warmer than loud CHOP ($softHf vs $stratHf)", softHf < stratHf)

        // Register decay from FreePats Upright KW (710/430/305 ms) and Spanish Nylon (1665/1240/605 ms).
        val lowPiano = ReggaeSkankCalibration.registerDecayScale(ReggaeSkankStyle.PIANO_BANG, ReggaeSkankArticulation.CHOP, 240.0)
        val highPiano = ReggaeSkankCalibration.registerDecayScale(ReggaeSkankStyle.PIANO_BANG, ReggaeSkankArticulation.CHOP, 820.0)
        assertTrue("Upright Piano low register should decay longer than high ($lowPiano vs $highPiano)", lowPiano > highPiano)

        val lowNyab = ReggaeSkankCalibration.registerDecayScale(ReggaeSkankStyle.NYABINGHI, ReggaeSkankArticulation.CHOP, 190.0)
        val highNyab = ReggaeSkankCalibration.registerDecayScale(ReggaeSkankStyle.NYABINGHI, ReggaeSkankArticulation.CHOP, 680.0)
        assertTrue("Nylon low register should decay longer than high ($lowNyab vs $highNyab)", lowNyab > highNyab)

        val baseOrgan = ReggaeSkankPatch(
            style = ReggaeSkankStyle.ORGAN_BUBBLE,
            articulation = ReggaeSkankArticulation.MUTED,
            toneHz = 2350f,
            brightness = 0.64f
        ).validated()
        val organMuted = ReggaeSkankCalibration.apply(baseOrgan)
        val organSoft = ReggaeSkankCalibration.apply(
            baseOrgan.copy(articulation = ReggaeSkankArticulation.SOFT)
        )
        assertTrue("MUTED organ should use the percussive calibration cutoff", organMuted.toneHz < 2050f)
        assertTrue("MUTED organ should use percussive attack brightness", organMuted.brightness < 0.58f)
        assertEquals(organSoft.toneHz, organMuted.toneHz, 1e-4f)
        assertEquals(organSoft.brightness, organMuted.brightness, 1e-4f)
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
