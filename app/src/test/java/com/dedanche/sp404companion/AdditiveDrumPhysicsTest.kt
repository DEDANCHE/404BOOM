package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class AdditiveDrumPhysicsTest {
    private val sr = 48_000

    @Test fun sparseSpectralBanksUsePowerNormalization() {
        val lowEnergy = 0.04
        val highEnergy = 4.0
        val lowScale = AdditiveVoiceRenderer.spectralNormScale(lowEnergy)
        val highScale = AdditiveVoiceRenderer.spectralNormScale(highEnergy)
        assertEquals(0.56 / sqrt(lowEnergy), lowScale, 1e-12)
        assertEquals(0.56 / sqrt(highEnergy), highScale, 1e-12)
    }

    @Test fun directRenderRejectsNonFiniteAdditiveFields() {
        val patch = AdditiveDrumPatch(DrumVoice.KICK, 55f, 220f).copy(fundamentalHz = Float.NaN)
        assertThrows(IllegalArgumentException::class.java) {
            AdditiveDrumSynth.render(patch)
        }
    }

    @Test fun caribbeanRandomPatchFallbackTerminatesForEveryVoice() {
        for (genre in listOf(AdditiveDrumGenre.BELE, AdditiveDrumGenre.GWO_KA)) {
            for (voice in DrumVoice.entries) {
                val patch = AdditiveKitGenerator.randomPatch(
                    voice, genre, 36, MusicalScale.NATURAL_MINOR, Random(voice.ordinal + genre.ordinal * 97)
                )
                assertEquals("$genre $voice", voice, patch.voice)
            }
        }
    }

    private fun rms(pcm: ShortArray, start: Int = 0, end: Int = pcm.size): Double {
        val lo = start.coerceIn(0, pcm.size)
        val hi = end.coerceIn(lo, pcm.size)
        if (hi <= lo) return 0.0
        var sum = 0.0
        for (i in lo until hi) {
            val v = pcm[i] / 32768.0
            sum += v * v
        }
        return sqrt(sum / (hi - lo))
    }

    private fun dftMagnitude(pcm: ShortArray, hz: Double, start: Int, end: Int): Double {
        val lo = start.coerceIn(0, pcm.size)
        val hi = end.coerceIn(lo, pcm.size)
        if (hi <= lo) return 0.0
        var re = 0.0
        var im = 0.0
        for (i in lo until hi) {
            val x = pcm[i] / 32768.0
            val ph = 2.0 * PI * hz * i / sr
            re += x * cos(ph)
            im += x * sin(ph)
        }
        return 2.0 * hypot(re, im) / (hi - lo)
    }

    private fun highBandRms(pcm: ShortArray, cutoffHz: Double, start: Int, end: Int): Double {
        val lo = start.coerceIn(0, pcm.size)
        val hi = end.coerceIn(lo, pcm.size)
        if (hi <= lo) return 0.0
        val hp1 = BiquadFilter(cutoffHz, sr, highPass = true)
        val hp2 = BiquadFilter(cutoffHz, sr, highPass = true)
        var sum = 0.0
        for (i in 0 until hi) {
            val y = hp2.process(hp1.process(pcm[i] / 32768.0))
            if (i >= lo) sum += y * y
        }
        return sqrt(sum / (hi - lo))
    }

    @Test fun allFifteenGenresRenderClickFreeWithZeroLevelSilenceAndCancellation() {
        val rng = Random(5050)
        for (genre in AdditiveDrumGenre.entries.filter { it != AdditiveDrumGenre.ANY }) {
            val activePads = when (genre) {
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.BELE, AdditiveDrumGenre.GWO_KA ->
                    (0..15).toSet()
                else -> setOf(0, 2, 4, 10, 11, 15)
            }
            val kit = AdditiveDrumSynth.generateRandomAdditiveKit(
                genre, 36, MusicalScale.NATURAL_MINOR, rng, activePads
            )
            assertEquals(16, kit.size)
            for (idx in activePads) {
                val pcm = kit[idx].pcm
                assertTrue("$genre pad $idx empty", pcm.size >= 1200)
                assertEquals("$genre pad $idx start click", 0, pcm.first().toInt())
                assertTrue("$genre pad $idx end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
                assertTrue("$genre pad $idx too quiet", rms(pcm) > 0.01)
                val meanAbs = abs(pcm.sumOf { it.toLong() }.toDouble() / pcm.size)
                assertTrue("$genre pad $idx DC offset too high: $meanAbs", meanAbs < 32767.0 * 0.025)
            }
        }

        val silent = AdditiveDrumSynth.render(AdditiveDrumPatch(DrumVoice.KICK, 55f, 220f, level = 0f))
        assertTrue(silent.all { it.toInt() == 0 })

        var checkpoints = 0
        try {
            AdditiveDrumSynth.render(AdditiveDrumPatch(DrumVoice.CYMBAL, 440f, 600f)) {
                if (++checkpoints == 2) throw CancellationException("add cancel")
            }
            fail("AdditiveDrumSynth ignored cancellation")
        } catch (_: CancellationException) {
            assertEquals(2, checkpoints)
        }
    }

    @Test fun additiveCaribbeanVoicesKeepTibwaUntunedAndShattaKicksFollowRootNote() {
        val beleC = AdditiveDrumSynth.generateRandomAdditiveKit(
            AdditiveDrumGenre.BELE, 36, MusicalScale.NATURAL_MINOR, Random(414), emptySet()
        )
        val beleE = AdditiveDrumSynth.generateRandomAdditiveKit(
            AdditiveDrumGenre.BELE, 40, MusicalScale.NATURAL_MINOR, Random(414), emptySet()
        )
        assertEquals(beleC[8].additivePatch?.fundamentalHz, beleE[8].additivePatch?.fundamentalHz)
        assertNotEquals(beleC[0].additivePatch?.fundamentalHz, beleE[0].additivePatch?.fundamentalHz)

        val gwoKaC = AdditiveDrumSynth.generateRandomAdditiveKit(
            AdditiveDrumGenre.GWO_KA, 36, MusicalScale.NATURAL_MINOR, Random(414), emptySet()
        )
        val gwoKaE = AdditiveDrumSynth.generateRandomAdditiveKit(
            AdditiveDrumGenre.GWO_KA, 40, MusicalScale.NATURAL_MINOR, Random(414), emptySet()
        )
        assertEquals(gwoKaC[14].additivePatch?.fundamentalHz, gwoKaE[14].additivePatch?.fundamentalHz)
        assertNotEquals(gwoKaC[0].additivePatch?.fundamentalHz, gwoKaE[0].additivePatch?.fundamentalHz)

        val shattaC = AdditiveDrumSynth.generateRandomAdditiveKit(
            AdditiveDrumGenre.SHATTA, 36, MusicalScale.NATURAL_MINOR, Random(415), emptySet()
        )
        val shattaE = AdditiveDrumSynth.generateRandomAdditiveKit(
            AdditiveDrumGenre.SHATTA, 40, MusicalScale.NATURAL_MINOR, Random(415), emptySet()
        )
        val sub = checkNotNull(shattaC[0].additivePatch).fundamentalHz
        val punch = checkNotNull(shattaC[1].additivePatch).fundamentalHz
        assertTrue("Shatta sub kick outside natural sub register: $sub", sub in 38f..70f)
        assertTrue("Shatta punch kick outside club register: $punch", punch in 49f..82f)
        assertTrue("Shatta punch kick should sit above the sub kick: sub=$sub punch=$punch", punch > sub)
        assertNotEquals(sub, shattaE[0].additivePatch?.fundamentalHz)
        assertNotEquals(punch, shattaE[1].additivePatch?.fundamentalHz)
    }

    @Test fun bellEigenmodesProduceTrueMinorThirdTierceAndGongBloomDelaysUpperShimmer() {
        // 1. Church/Drill bell eigenmodes: fundamental 440 Hz + minor-third tierce at 440 * 1.189 = 523.2 Hz
        val bellPatch = AdditiveDrumPatch(
            voice = DrumVoice.COWBELL,
            fundamentalHz = 440f,
            decayMs = 450f,
            spectralMode = AdditiveSpectralMode.METALLIC_INHARMONIC,
            partialCount = 12,
            harmonicStretch = 0f,
            spectralTilt = 0.72f,
            noiseMix = 0f,
            drive = 0f,
            malletHardness = 0.25f,
            phaseCoupling = 0f,
            seed = 404
        ).validated()
        val bellPcm = AdditiveDrumSynth.render(bellPatch)
        val tierceMag = dftMagnitude(bellPcm, 440.0 * 1.189, (0.02 * sr).toInt(), (0.20 * sr).toInt())
        val tritoneMag = dftMagnitude(bellPcm, 440.0 * 1.414, (0.02 * sr).toInt(), (0.20 * sr).toInt())
        assertTrue(
            "Expected minor-third tierce eigenmode (1.189x) on metallic bell: tierce=$tierceMag tritone=$tritoneMag",
            tierceMag > tritoneMag * 2.0 && tierceMag > 0.01
        )

        // 2. Nonlinear gong bloom delays upper-partial energy relative to immediate attack
        val gongBase = AdditiveDrumPatch(
            voice = DrumVoice.CYMBAL,
            fundamentalHz = 180f,
            decayMs = 680f,
            spectralMode = AdditiveSpectralMode.METALLIC_INHARMONIC,
            partialCount = 20,
            harmonicStretch = 0.24f,
            spectralTilt = 0.85f,
            highPartialDecayExp = 0.55f,
            noiseMix = 0f,
            drive = 0f,
            malletHardness = 0.25f,
            phaseCoupling = 0f,
            seed = 777
        )
        val gongInstant = AdditiveDrumSynth.render(gongBase.copy(partialBloomMs = 0f))
        val gongBloomed = AdditiveDrumSynth.render(gongBase.copy(partialBloomMs = 120f))
        val instantLateToEarly = highBandRms(gongInstant, 1400.0, (0.05 * sr).toInt(), (0.16 * sr).toInt()) /
            highBandRms(gongInstant, 1400.0, 0, (0.02 * sr).toInt()).coerceAtLeast(1e-6)
        val bloomedLateToEarly = highBandRms(gongBloomed, 1400.0, (0.05 * sr).toInt(), (0.16 * sr).toInt()) /
            highBandRms(gongBloomed, 1400.0, 0, (0.02 * sr).toInt()).coerceAtLeast(1e-6)
        assertTrue(
            "Expected partialBloomMs=120 to shift upper gong energy later: instant=$instantLateToEarly bloomed=$bloomedLateToEarly",
            bloomedLateToEarly > instantLateToEarly * 1.15
        )
    }

    @Test fun phaseCouplingMalletHardnessAndFloat32ExportWorkCleanly() {
        val base = AdditiveDrumPatch(
            voice = DrumVoice.CYMBAL,
            fundamentalHz = 520f,
            decayMs = 360f,
            spectralMode = AdditiveSpectralMode.METALLIC_INHARMONIC,
            partialCount = 18,
            noiseMix = 0f,
            drive = 0f,
            seed = 808
        )
        val uncoupled = AdditiveDrumSynth.render(base.copy(phaseCoupling = 0f))
        val coupled = AdditiveDrumSynth.render(base.copy(phaseCoupling = 0.85f))
        assertFalse("Cross-mode phaseCoupling should alter metallic cymbal shimmer", uncoupled.contentEquals(coupled))

        val malletSoft = AdditiveDrumSynth.render(
            AdditiveDrumPatch(
                voice = DrumVoice.PERC,
                fundamentalHz = 280f,
                decayMs = 220f,
                spectralMode = AdditiveSpectralMode.ODD_HOLLOW_SQUARE,
                harmonicStretch = 0.18f,
                noiseMix = 0f,
                drive = 0f,
                malletHardness = 0.10f,
                seed = 909
            )
        )
        val malletHard = AdditiveDrumSynth.render(
            AdditiveDrumPatch(
                voice = DrumVoice.PERC,
                fundamentalHz = 280f,
                decayMs = 220f,
                spectralMode = AdditiveSpectralMode.ODD_HOLLOW_SQUARE,
                harmonicStretch = 0.18f,
                noiseMix = 0f,
                drive = 0f,
                malletHardness = 0.95f,
                seed = 909
            )
        )
        val softAtkHi = highBandRms(malletSoft, 2400.0, 0, (0.010 * sr).toInt())
        val hardAtkHi = highBandRms(malletHard, 2400.0, 0, (0.010 * sr).toInt())
        assertTrue(
            "Hard mallet should produce brighter attack transient: soft=$softAtkHi hard=$hardAtkHi",
            hardAtkHi > softAtkHi * 1.15
        )

        val pad = KitPad(padIndex = 11, name = "Bronze Gong", pcm = coupled, additivePatch = base.copy(phaseCoupling = 0.44f).validated())
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 808,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export empty", floats.size >= 2400)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })
    }

    @Test fun hatToneFilterLowRangeCarsonCouplingGuardAndGenreVoicingsHold() {
        // 1. Zero velocity renders strict silence
        val zeroVel = AdditiveDrumSynth.render(AdditiveDrumPatch(DrumVoice.KICK, 55f, 220f), velocity = 0)
        assertTrue("Zero velocity produced audio", zeroVel.all { it.toInt() == 0 })

        // 2. Hat/cymbal toneHz below 1800 Hz genuinely darkens output (no 1800 Hz floor override)
        val hatBase = AdditiveDrumPatch(
            voice = DrumVoice.OPEN_HAT,
            fundamentalHz = 520f,
            decayMs = 260f,
            spectralMode = AdditiveSpectralMode.METALLIC_INHARMONIC,
            partialCount = 20,
            noiseMix = 0.4f,
            drive = 0f,
            seed = 610
        )
        val dark700 = AdditiveDrumSynth.render(hatBase.copy(toneHz = 700f))
        val mid1600 = AdditiveDrumSynth.render(hatBase.copy(toneHz = 1600f))
        assertFalse("toneHz=700 and toneHz=1600 should not collapse to identical 1800 Hz output", dark700.contentEquals(mid1600))
        val darkHi = highBandRms(dark700, 2400.0, 0, (0.15 * sr).toInt())
        val midHi = highBandRms(mid1600, 2400.0, 0, (0.15 * sr).toInt())
        assertTrue("Expected toneHz=700 to darken open hat vs 1600 Hz: dark=$darkHi mid=$midHi", darkHi < midHi * 0.55)

        // 3. Extreme sweep (+48 semi) + max phaseCoupling + 4x wavefold stays click-free & bounded
        val extremeWavefold = AdditiveDrumSynth.render(
            AdditiveDrumPatch(
                voice = DrumVoice.CYMBAL,
                fundamentalHz = 1800f,
                decayMs = 220f,
                spectralMode = AdditiveSpectralMode.METALLIC_INHARMONIC,
                partialCount = 24,
                harmonicStretch = 0.8f,
                pitchSweepSemi = 48f,
                pitchDecayMs = 30f,
                phaseCoupling = 1.0f,
                drive = 0.7f,
                driveCharacter = DriveCharacter.WAVEFOLD,
                seed = 611
            )
        )
        assertTrue(extremeWavefold.size >= 1200)
        assertEquals(0, extremeWavefold.first().toInt())
        assertEquals(0, extremeWavefold.last().toInt())
        assertTrue("Extreme wavefold RMS out of range: ${rms(extremeWavefold)}", rms(extremeWavefold) in 0.01..0.95)

        // 4. Genre voicing authenticity & clean tuning checks
        val dhKit = AdditiveDrumSynth.generateRandomAdditiveKit(AdditiveDrumGenre.DANCEHALL_90S, 36, MusicalScale.NATURAL_MINOR, Random(5053), emptySet())
        assertEquals(AdditiveSpectralMode.ODD_HOLLOW_SQUARE, dhKit[0].additivePatch!!.spectralMode)
        assertEquals("Yard Rim", dhKit[7].name)
        assertTrue("Dancehall signature perc missing formant sweep", abs(dhKit[10].additivePatch!!.formantSweep) >= 2.0f)

        val organKit = AdditiveDrumSynth.generateRandomAdditiveKit(AdditiveDrumGenre.SYNTH_ORGAN_BASS, 36, MusicalScale.NATURAL_MINOR, Random(5054), emptySet())
        assertEquals(0f, organKit[8].additivePatch!!.combDepth, 0f)
        assertEquals(AdditiveSpectralMode.HARMONIC_ORGAN, organKit[11].additivePatch!!.spectralMode)
        assertEquals(AdditiveSpectralMode.HARMONIC_ORGAN, organKit[14].additivePatch!!.spectralMode)

        val glassKit = AdditiveDrumSynth.generateRandomAdditiveKit(AdditiveDrumGenre.CRYSTAL_GLASS, 36, MusicalScale.NATURAL_MINOR, Random(5055), emptySet())
        assertEquals("Crystal Bell", glassKit[11].name)
        assertEquals("Crystal Ping", glassKit[14].name)
        assertEquals(AdditiveSpectralMode.HARMONIC_ORGAN, glassKit[14].additivePatch!!.spectralMode)
    }
}
