package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class FmDrumPhysicsTest {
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

    private fun highBandRatio(pcm: ShortArray, cutoffHz: Double, start: Int = 0, end: Int = pcm.size): Double {
        val lo = start.coerceIn(0, pcm.size)
        val hi = end.coerceIn(lo, pcm.size)
        if (hi <= lo) return 0.0
        val hp1 = BiquadFilter(cutoffHz, sr, highPass = true)
        val hp2 = BiquadFilter(cutoffHz, sr, highPass = true)
        var high = 0.0
        var total = 0.0
        for (i in 0 until hi) {
            val x = pcm[i] / 32768.0
            val y = hp2.process(hp1.process(x))
            if (i >= lo) {
                high += y * y
                total += x * x
            }
        }
        return if (total > 1e-12) sqrt(high / total) else 0.0
    }

    @Test fun allElevenGenresRenderClickFreeWithZeroLevelSilenceAndCancellation() {
        val rng = Random(7070)
        for (genre in FmDrumGenre.entries.filter { it != FmDrumGenre.ANY }) {
            val kit = FmDrumSynth.generateRandomFmKit(genre, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 4, 7, 11, 15))
            assertEquals(16, kit.size)
            for (idx in setOf(0, 2, 4, 7, 11, 15)) {
                val pcm = kit[idx].pcm
                assertTrue("$genre pad $idx empty", pcm.size >= 1200)
                assertEquals("$genre pad $idx start click", 0, pcm.first().toInt())
                assertTrue("$genre pad $idx end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
                assertTrue("$genre pad $idx too quiet", rms(pcm) > 0.008)
                val meanAbs = abs(pcm.sumOf { it.toLong() }.toDouble() / pcm.size)
                assertTrue("$genre pad $idx DC offset too high: $meanAbs", meanAbs < 32767.0 * 0.025)
            }
        }

        val silent = FmDrumSynth.render(FmDrumPatch(DrumVoice.KICK, 55f, 220f, level = 0f))
        assertTrue(silent.all { it.toInt() == 0 })

        var checkpoints = 0
        try {
            FmDrumSynth.render(FmDrumPatch(DrumVoice.PERC, 220f, 500f)) {
                if (++checkpoints == 2) throw CancellationException("fm cancel")
            }
            fail("FmDrumSynth ignored cancellation")
        } catch (_: CancellationException) {
            assertEquals(2, checkpoints)
        }
    }

    @Test fun bandLimitedTxWaveformsDx7FeedbackAndDetuneShapeSpectrumDistinctly() {
        val base = FmDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = 260f,
            decayMs = 260f,
            algorithm = FmAlgorithm.SERIAL_3_2_1,
            mod1Ratio = 2.0f,
            mod1Index = 2.8f,
            mod2Ratio = 3.0f,
            mod2Index = 1.6f,
            feedback = 0.05f,
            drive = 0f,
            seed = 404
        )
        val sine = FmDrumSynth.render(base.copy(operatorWaveform = FmOperatorWaveform.SINE))
        val half = FmDrumSynth.render(base.copy(operatorWaveform = FmOperatorWaveform.HALF_SINE))
        val absWf = FmDrumSynth.render(base.copy(operatorWaveform = FmOperatorWaveform.ABS_SINE))
        val saw = FmDrumSynth.render(base.copy(operatorWaveform = FmOperatorWaveform.FEEDBACK_SAW))
        assertFalse(sine.contentEquals(half))
        assertFalse(half.contentEquals(absWf))
        assertFalse(absWf.contentEquals(saw))

        val lowFb = FmDrumSynth.render(base.copy(feedback = 0f))
        val highFb = FmDrumSynth.render(base.copy(feedback = 0.95f))
        assertTrue(
            "High DX7 feedback should brighten spectrum cleanly",
            highBandRatio(highFb, 2200.0) > highBandRatio(lowFb, 2200.0) * 1.15
        )

        val locked = FmDrumSynth.render(base.copy(algorithm = FmAlgorithm.PARALLEL_23_1, opDetuneCents = 0f))
        val detuned = FmDrumSynth.render(base.copy(algorithm = FmAlgorithm.PARALLEL_23_1, opDetuneCents = 18f))
        assertFalse("opDetuneCents should animate operator beating", locked.contentEquals(detuned))
    }

    @Test fun allFiveAlgorithmsTransientBoostBronzeHatsAndFloat32ExportWorkCleanly() {
        for (alg in FmAlgorithm.entries) {
            val pcm = FmDrumSynth.render(
                FmDrumPatch(
                    voice = DrumVoice.PERC,
                    carrierHz = 210f,
                    decayMs = 200f,
                    algorithm = alg,
                    mod1Index = 3.2f,
                    mod2Index = 1.8f,
                    op4Index = 1.2f,
                    filterEnvSemi = 18f,
                    resonance = 2.4f,
                    transientIndexBoost = 0.65f,
                    seed = 808
                ).validated()
            )
            assertTrue("$alg RMS too quiet", rms(pcm) > 0.02)
            assertTrue("$alg end click", abs(pcm.last().toInt()) < 32)
        }

        val hatPatch = FmDrumPatch(
            voice = DrumVoice.OPEN_HAT,
            carrierHz = 680f,
            decayMs = 280f,
            algorithm = FmAlgorithm.SERIAL_3_2_1,
            mod1Ratio = 1.665f,
            mod1Index = 4.2f,
            mod2Ratio = 2.664f,
            mod2Index = 2.4f,
            feedback = 0.72f,
            noiseMix = 0.28f,
            seed = 909
        ).validated()
        val hatPcm = FmDrumSynth.render(hatPatch)
        assertTrue("FM Open Hat should project bright metallic energy", highBandRatio(hatPcm, 3200.0) > 0.45)

        val pad = KitPad(padIndex = 6, name = "FM Open Hat", pcm = hatPcm, fmPatch = hatPatch)
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 909,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export empty", floats.size >= 2400)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })
    }

    @Test fun velocityRateScalingKlsCombEarlyReflectionsAndRetroVintageModeWorkCleanly() {
        val bellPatch = FmDrumPatch(
            voice = DrumVoice.COWBELL,
            carrierHz = 540f,
            decayMs = 240f,
            algorithm = FmAlgorithm.PARALLEL_23_1,
            mod1Ratio = 1.481f,
            mod1Index = 3.8f,
            mod1DecayMs = 95f,
            mod2Ratio = 2.756f,
            mod2Index = 2.2f,
            mod2DecayMs = 65f,
            feedback = 0.65f,
            opDetuneCents = 8f,
            transientIndexBoost = 0.35f,
            seed = 515
        ).validated()
        val soft = FmDrumSynth.render(bellPatch, velocity = 36)
        val hard = FmDrumSynth.render(bellPatch, velocity = 127)
        assertTrue("Hard hit should be louder than soft hit", rms(hard) > rms(soft) * 1.6)
        assertTrue(
            "Hard velocity should brighten FM spectrum via velocity-coupled index & feedback",
            highBandRatio(hard, 2400.0) > highBandRatio(soft, 2400.0) * 1.05
        )
        assertEquals("Cowbell start click", 0, hard.first().toInt())
        assertTrue("Cowbell ER tail clean", abs(hard.last().toInt()) < 32)

        val rng = Random(8088)
        for (retroGenre in listOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.DANCEHALL_90S)) {
            val kit = FmDrumSynth.generateRandomFmKit(retroGenre, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 7, 11))
            assertEquals("$retroGenre should use VINTAGE_12BIT", VintageMode.VINTAGE_12BIT, kit[0].fmPatch!!.vintageMode)
            assertTrue("$retroGenre kick transientIndexBoost active", kit[0].fmPatch!!.transientIndexBoost > 0f)
            assertTrue("$retroGenre cowbell detune active", kit[11].fmPatch!!.opDetuneCents > 0f)
            assertEquals("$retroGenre kick start click", 0, kit[0].pcm.first().toInt())
        }
    }
}
