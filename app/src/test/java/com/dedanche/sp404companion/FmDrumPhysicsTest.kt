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

    @Test fun allNineteenGenresRenderClickFreeWithZeroLevelSilenceAndCancellation() {
        val rng = Random(7070)
        for (genre in FmDrumGenre.entries.filter { it != FmDrumGenre.ANY }) {
            val activePads = when (genre) {
                FmDrumGenre.BELE, FmDrumGenre.GWO_KA -> (0..15).toSet()
                else -> setOf(0, 2, 4, 7, 11, 15)
            }
            val kit = FmDrumSynth.generateRandomFmKit(
                genre, 36, MusicalScale.NATURAL_MINOR, rng, activePads
            )
            assertEquals(16, kit.size)
            for (idx in activePads) {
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

    @Test fun fmCaribbeanVoicesKeepTibwaUntunedAndShattaKicksInTheSubRegister() {
        val beleC = FmDrumSynth.generateRandomFmKit(
            FmDrumGenre.BELE, 36, MusicalScale.NATURAL_MINOR, Random(414), emptySet()
        )
        val beleE = FmDrumSynth.generateRandomFmKit(
            FmDrumGenre.BELE, 40, MusicalScale.NATURAL_MINOR, Random(414), emptySet()
        )
        assertNotEquals(beleC[0].fmPatch?.carrierHz, beleE[0].fmPatch?.carrierHz)
        assertEquals(beleC[8].fmPatch?.carrierHz, beleE[8].fmPatch?.carrierHz)
        assertEquals(beleC[15].fmPatch?.carrierHz, beleE[15].fmPatch?.carrierHz)

        val gwoKaC = FmDrumSynth.generateRandomFmKit(
            FmDrumGenre.GWO_KA, 36, MusicalScale.NATURAL_MINOR, Random(414), emptySet()
        )
        val gwoKaE = FmDrumSynth.generateRandomFmKit(
            FmDrumGenre.GWO_KA, 40, MusicalScale.NATURAL_MINOR, Random(414), emptySet()
        )
        assertNotEquals(gwoKaC[0].fmPatch?.carrierHz, gwoKaE[0].fmPatch?.carrierHz)
        assertEquals(gwoKaC[14].fmPatch?.carrierHz, gwoKaE[14].fmPatch?.carrierHz)
        assertEquals(gwoKaC[15].fmPatch?.carrierHz, gwoKaE[15].fmPatch?.carrierHz)

        val shattaC = FmDrumSynth.generateRandomFmKit(
            FmDrumGenre.SHATTA, 36, MusicalScale.NATURAL_MINOR, Random(415), emptySet()
        )
        val shattaE = FmDrumSynth.generateRandomFmKit(
            FmDrumGenre.SHATTA, 40, MusicalScale.NATURAL_MINOR, Random(415), emptySet()
        )
        val sub = checkNotNull(shattaC[0].fmPatch).carrierHz
        val punch = checkNotNull(shattaC[1].fmPatch).carrierHz
        assertTrue("FM Shatta sub kick outside natural sub register: $sub", sub in 38f..70f)
        assertTrue("FM Shatta punch kick outside club register: $punch", punch in 49f..82f)
        assertTrue("FM Shatta punch kick should sit above sub kick", punch > sub)
        assertNotEquals(sub, shattaE[0].fmPatch?.carrierHz)
        assertNotEquals(punch, shattaE[1].fmPatch?.carrierHz)
    }

    @Test fun fmCaribbeanRandomPatchPreservesEveryRequestedDrumVoice() {
        for (genre in listOf(FmDrumGenre.BELE, FmDrumGenre.GWO_KA)) {
            for (voice in DrumVoice.entries) {
                val patch = FmDrumSynth.randomPatch(
                    voice,
                    genre,
                    rootNote = 36,
                    scale = MusicalScale.NATURAL_MINOR,
                    random = Random(4040 + voice.ordinal)
                )
                assertEquals("$genre randomPatch(${voice.name})", voice, patch.voice)
                assertTrue("$genre $voice carrier", patch.carrierHz in 28f..12000f)
                assertTrue("$genre $voice finite decay", patch.decayMs in 20f..1400f)
                if (genre == FmDrumGenre.BELE && voice == DrumVoice.SHAKER) {
                    assertTrue("Bèlè shaker should be noise-rich: ${patch.noiseMix}", patch.noiseMix in 0.54f..0.80f)
                    assertTrue("Bèlè shaker carrier: ${patch.carrierHz}", patch.carrierHz in 760f..1180f)
                }
            }
        }

        val kickC = FmDrumSynth.randomPatch(
            DrumVoice.KICK,
            FmDrumGenre.BELE,
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            random = Random(414)
        )
        val kickE = FmDrumSynth.randomPatch(
            DrumVoice.KICK,
            FmDrumGenre.GWO_KA,
            rootNote = 40,
            scale = MusicalScale.NATURAL_MINOR,
            random = Random(414)
        )
        assertTrue("Bèlè/Gwo Ka kick fallback left Caribbean sub register: ${kickC.carrierHz}", kickC.carrierHz in 38f..70f)
        assertTrue("Bèlè/Gwo Ka kick fallback left Caribbean sub register: ${kickE.carrierHz}", kickE.carrierHz in 38f..70f)
        assertNotEquals(kickC.carrierHz, kickE.carrierHz)
    }

    @Test fun fmGenresRepeatAndRerollOnlyTheRequestedPad() {
        for (genre in FmDrumGenre.entries.filter { it != FmDrumGenre.ANY }) {
            val first = FmDrumSynth.generateRandomFmKit(
                genre, 36, MusicalScale.NATURAL_MINOR, Random(2026), emptySet()
            )
            val repeated = FmDrumSynth.generateRandomFmKit(
                genre, 36, MusicalScale.NATURAL_MINOR, Random(2026), emptySet()
            )
            assertEquals("$genre names repeat", first.map { it.name }, repeated.map { it.name })
            assertEquals("$genre patches repeat", first.map { it.fmPatch }, repeated.map { it.fmPatch })

            val rerolled = FmDrumSynth.generateRandomFmKit(
                genre, 36, MusicalScale.NATURAL_MINOR, Random(2026), setOf(11)
            )
            assertEquals("$genre reroll names repeat", first.map { it.name }, rerolled.map { it.name })
            assertEquals("$genre reroll patches repeat", first.map { it.fmPatch }, rerolled.map { it.fmPatch })
            for (idx in 0..15) {
                if (idx != 11) {
                    assertTrue("$genre reroll pad $idx should stay empty", rerolled[idx].pcm.isEmpty())
                }
            }
            assertTrue("$genre reroll pad 11 should render", rerolled[11].pcm.isNotEmpty())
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

    @Test fun continuousNyquistGuardAlgorithmPurityTxDcBalanceAndStereoKickAnchorHold() {
        // 1. Continuous Carson-rule guard keeps high-frequency ABS_SINE hat Op3/Op4 active (no cliff-to-zero mute)
        val absHatBase = FmDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            carrierHz = 820f,
            decayMs = 42f,
            algorithm = FmAlgorithm.SERIAL_3_2_1,
            mod1Ratio = 3.1416f,
            mod1Index = 7.5f,
            mod1DecayMs = 36f,
            mod2Ratio = 7.414f,
            mod2Index = 0f,
            mod2DecayMs = 30f,
            op4Ratio = 9.17f,
            op4Index = 0f,
            op4DecayMs = 24f,
            operatorWaveform = FmOperatorWaveform.ABS_SINE,
            feedback = 0.85f,
            noiseMix = 0f,
            seed = 777
        ).validated()
        val absHatNoOp34 = FmDrumSynth.render(absHatBase)
        val absHatWithOp3 = FmDrumSynth.render(absHatBase.copy(mod2Index = 6.5f))
        val absHatWithOp34 = FmDrumSynth.render(absHatBase.copy(mod2Index = 6.5f, op4Index = 3.6f))
        assertFalse("ABS_SINE hat Op3 should remain active under continuous Nyquist guard", absHatNoOp34.contentEquals(absHatWithOp3))
        assertFalse("ABS_SINE hat Op4 should remain active under continuous Nyquist guard", absHatWithOp3.contentEquals(absHatWithOp34))

        // 2. DUAL_CARRIER_1_2: when mod2Index == 0, Op3 feedback must not alter Op2 carrier amplitude
        val dualBase = FmDrumPatch(
            voice = DrumVoice.KICK,
            carrierHz = 55f,
            decayMs = 200f,
            algorithm = FmAlgorithm.DUAL_CARRIER_1_2,
            mod1Ratio = 2.0f,
            mod1Index = 4.5f,
            mod2Ratio = 4.0f,
            mod2Index = 0f,
            feedback = 0f,
            drive = 0f,
            seed = 303
        ).validated()
        val dualFb0 = FmDrumSynth.render(dualBase.copy(feedback = 0f))
        val dualFbHi = FmDrumSynth.render(dualBase.copy(feedback = 0.9f))
        assertTrue("DUAL_CARRIER_1_2 with mod2Index=0 should stay level-invariant to Op3 feedback", dualFb0.contentEquals(dualFbHi))
        val dualActiveFb0 = FmDrumSynth.render(dualBase.copy(mod2Index = 2.0f, feedback = 0f))
        val dualActiveFbHi = FmDrumSynth.render(dualBase.copy(mod2Index = 2.0f, feedback = 0.9f))
        assertFalse("DUAL_CARRIER_1_2 with mod2Index>0 should respond to Op3 feedback", dualActiveFb0.contentEquals(dualActiveFbHi))

        // 3. DC-balanced TX waveforms at high carrier/modulator frequencies stay centered with zero click
        for (wf in listOf(FmOperatorWaveform.HALF_SINE, FmOperatorWaveform.ABS_SINE, FmOperatorWaveform.FEEDBACK_SAW)) {
            val pcm = FmDrumSynth.render(
                FmDrumPatch(
                    voice = DrumVoice.PERC,
                    carrierHz = 1800f,
                    decayMs = 140f,
                    algorithm = FmAlgorithm.PARALLEL_23_1,
                    mod1Ratio = 2.5f,
                    mod1Index = 4.0f,
                    mod2Ratio = 4.5f,
                    mod2Index = 2.5f,
                    operatorWaveform = wf,
                    drive = 0f,
                    seed = 909
                ).validated()
            )
            val meanAbs = abs(pcm.sumOf { it.toLong() }.toDouble() / pcm.size)
            assertTrue("$wf high-freq DC offset too high: $meanAbs", meanAbs < 32767.0 * 0.01)
            assertEquals("$wf start click", 0, pcm.first().toInt())
            assertEquals("$wf end click", 0, pcm.last().toInt())
        }

        // 4. Stereo renderer keeps FM kick strictly mono-centered even on non-0/1 pad indices
        val kickPatch = FmDrumPatch(DrumVoice.KICK, 52f, 220f, pitchSweepSemi = 24f, seed = 101).validated()
        val kickPcm = FmDrumSynth.render(kickPatch)
        val kickPad = KitPad(padIndex = 8, name = "FM Kick Alt", pcm = kickPcm, fmPatch = kickPatch)
        val stereoKick = SynthAudioCommon.renderStereoFromMonoPad(kickPad)
        var maxSideDiff = 0
        for (i in 0 until stereoKick.size step 2) {
            val diff = abs(stereoKick[i].toInt() - stereoKick[i + 1].toInt())
            if (diff > maxSideDiff) maxSideDiff = diff
        }
        assertTrue("FM kick stereo anchor drifted L/R by $maxSideDiff", maxSideDiff <= 2)

        // 5. Dancehall 90s TX81Z bashment kick & timbale rim + PC-98 shaker/cymbal integrity
        val dhKit = FmDrumSynth.generateRandomFmKit(FmDrumGenre.DANCEHALL_90S, 36, MusicalScale.NATURAL_MINOR, Random(404), setOf(0, 7))
        assertEquals(FmOperatorWaveform.HALF_SINE, dhKit[0].fmPatch!!.operatorWaveform)
        assertEquals("FM Timbale Rim", dhKit[7].name)
        assertTrue(rms(dhKit[0].pcm) > 0.05)
        assertTrue(rms(dhKit[7].pcm) > 0.02)
    }
}
