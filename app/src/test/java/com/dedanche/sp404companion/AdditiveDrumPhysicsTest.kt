package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class AdditiveDrumPhysicsTest {
    private val sr = 48_000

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

    @Test fun allElevenGenresRenderClickFreeWithZeroLevelSilenceAndCancellation() {
        val rng = Random(5050)
        for (genre in AdditiveDrumGenre.entries.filter { it != AdditiveDrumGenre.ANY }) {
            val kit = AdditiveDrumSynth.generateRandomAdditiveKit(genre, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 4, 10, 11, 15))
            assertEquals(16, kit.size)
            for (idx in setOf(0, 2, 4, 10, 11, 15)) {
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
}
