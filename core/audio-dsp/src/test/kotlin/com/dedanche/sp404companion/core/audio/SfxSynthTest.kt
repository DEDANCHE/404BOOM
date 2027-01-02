package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class SfxSynthTest {
    @Test
    fun allGenresGenerateSixteenValidSfxPads() {
        for (genre in SfxGenre.entries) {
            val pads = SfxSynth.generateKit(
                genre = genre,
                rootNote = 60,
                scale = MusicalScale.NATURAL_MINOR,
                random = Random(123)
            )
            assertEquals(16, pads.size)
            assertTrue(pads.all { it.sfxPatch != null })
            if (genre != SfxGenre.ANY) {
                assertTrue(pads.all { it.sfxPatch!!.style in genre.styles })
            }
        }
    }

    @Test
    fun allSfxStylesRenderFiniteAudibleAudioAt48kAnd96k() {
        for (style in SfxStyle.entries) {
            val patch = SfxPatch(style = style, seed = 42).validated()
            val buf48 = SfxSynth.renderFloat(patch, sampleRate = 48000)
            assertTrue("Empty 48k render for $style", buf48.isNotEmpty())
            assertTrue("Non-finite 48k sample for $style", buf48.all { it.isFinite() })
            val peak48 = buf48.maxOf { abs(it) }
            assertTrue("Silent 48k render for $style", peak48 > 0.05f)
            assertTrue("Over-unity 48k render for $style: $peak48", peak48 <= 1.001f)

            val buf96 = SfxSynth.renderFloat(patch, sampleRate = 96000)
            assertTrue("Non-finite 96k sample for $style", buf96.all { it.isFinite() })
            val peak96 = buf96.maxOf { abs(it) }
            assertTrue("Silent 96k render for $style", peak96 > 0.05f)
            assertTrue("Over-unity 96k render for $style: $peak96", peak96 <= 1.001f)
            val ratio = buf96.size.toDouble() / buf48.size.toDouble()
            assertTrue("Expected ~2x sample count at 96k for $style, got $ratio", ratio in 1.95..2.05)
        }
    }

    @Test
    fun knobsAndSimilaritySupportSfxPatch() {
        val patch = SfxPatch(style = SfxStyle.DUB_SIREN, freqHz = 520f, endFreqHz = 1100f, seed = 7).validated()
        val pad = KitPad(0, patch.formattedName(), ShortArray(0), sfxPatch = patch)
        assertTrue(SynthKnobBank.supportsPad(pad))
        val knobs = SynthKnobBank.knobsForPad(pad)
        assertEquals(8, knobs.size)
        val tweaked = SynthKnobBank.applyNormalized(pad, "sfx.f0", 0.7f)
        assertNotNull(tweaked.sfxPatch)
        assertTrue(tweaked.sfxPatch!!.freqHz > patch.freqHz)

        val twin = KitPad(1, patch.formattedName(), ShortArray(0), sfxPatch = patch)
        assertTrue(pad.similarHit(twin))
        val separated = twin.separateStrike(listOf(pad))
        assertFalse(pad.similarHit(separated))
    }

    @Test
    fun renderEnergyIsConsistentBetween48kAnd96kAcrossSfxFamilies() {
        fun rms(buf: FloatArray): Double {
            var acc = 0.0
            for (v in buf) acc += v.toDouble() * v.toDouble()
            return kotlin.math.sqrt(acc / buf.size.coerceAtLeast(1))
        }
        for (style in SfxStyle.entries) {
            val patch = SfxPatch(style = style, seed = 91).validated()
            val r48 = rms(SfxSynth.renderFloat(patch, 48000))
            val r96 = rms(SfxSynth.renderFloat(patch, 96000))
            val ratio = r96 / r48.coerceAtLeast(1e-9)
            assertTrue("48k vs 96k RMS drift for $style: $ratio", ratio in 0.72..1.38)
        }
    }

    @Test
    fun externalCalibrationOrdersBrightAlarmAboveWarmDubAndSnapsZaps() {
        val dub = SfxCalibration.apply(SfxPatch(style = SfxStyle.DUB_SIREN, seed = 10))
        val alarm = SfxCalibration.apply(SfxPatch(style = SfxStyle.ALARM_SIREN, seed = 10))
        assertTrue("ALARM_SIREN cutoff should exceed DUB_SIREN", alarm.toneHz > dub.toneHz)
        assertTrue("DUB_SIREN drive should stay warmer than ALARM_SIREN", dub.drive > alarm.drive)
        val laserRapid = SfxCalibration.apply(SfxPatch(style = SfxStyle.LASER_RAPID, seed = 10))
        val police = SfxCalibration.apply(SfxPatch(style = SfxStyle.POLICE_SIREN, seed = 10))
        assertTrue("POLICE_SIREN should last longer than LASER_RAPID", police.decayMs > laserRapid.decayMs)
    }

    @Test
    fun zapArcCrestAndLaserAttackStayConsistent() {
        fun crestDb(buf: FloatArray): Double {
            var peak = 0.0
            var sq = 0.0
            for (v in buf) {
                val a = abs(v.toDouble())
                if (a > peak) peak = a
                sq += a * a
            }
            val rms = kotlin.math.sqrt(sq / buf.size.coerceAtLeast(1)).coerceAtLeast(1e-9)
            return 20.0 * kotlin.math.log10((peak / rms).coerceAtLeast(1e-9))
        }
        val arcPatch = SfxPatch(style = SfxStyle.ZAP_ARC, seed = 77).validated()
        val c48 = crestDb(SfxSynth.renderFloat(arcPatch, 48000))
        val c96 = crestDb(SfxSynth.renderFloat(arcPatch, 96000))
        assertTrue("ZAP_ARC crest drift 48k ($c48) vs 96k ($c96)", abs(c48 - c96) < 3.5)

        val beam = SfxSynth.renderFloat(SfxPatch(style = SfxStyle.LASER_BEAM, seed = 55).validated(), 48000)
        val quarter = beam.size / 4
        var headE = 0.0
        var tailE = 0.0
        for (i in 0 until quarter) headE += beam[i] * beam[i]
        for (i in beam.size - quarter until beam.size) tailE += beam[i] * beam[i]
        assertTrue("LASER_BEAM attack energy ($headE) should exceed tail ($tailE)", headE > tailE)
    }

    @Test
    fun tptSvfStaysFiniteAndStableAtHighCutoffAndResonance() {
        for (sr in listOf(48000, 96000)) {
            val extreme = SfxPatch(
                style = SfxStyle.POLICE_SIREN,
                freqHz = 2400f,
                endFreqHz = 5200f,
                toneHz = 12000f,
                resonance = 0.90f,
                drive = 0.95f,
                seed = 19
            ).validated()
            val buf = SfxSynth.renderFloat(extreme, sampleRate = sr)
            assertTrue("Non-finite TPT SVF output at $sr", buf.all { it.isFinite() })
            assertTrue("Runaway TPT SVF peak at $sr", buf.maxOf { abs(it) } <= 1.001f)
        }
    }
}
