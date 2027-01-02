package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 4-operator hardware-modeled FM drum renderer for `[FM]` ([FmDrumSynth]).
 */
object FmVoiceRenderer {
    const val SAMPLE_RATE = 48000
    private val offlineRate get() = OfflineRenderRate.current
    private const val TWO_PI = 2.0 * PI
    private const val HALF_PI = 0.5 * PI
    private const val TRANSIENT_INDEX_GAIN = 0.65
    private const val TRANSIENT_FB_GAIN = 0.35

    private class FmVoiceScratch {
        val op1Phases = DoubleArray(4)
        val op2Phases = DoubleArray(4)
        val op3Phases = DoubleArray(4)
        val op4Phases = DoubleArray(4)
        val fbPrev1 = DoubleArray(4)
        val freqNorm1 = DoubleArray(4)
        val freqNorm2 = DoubleArray(4)
        val freqNorm3 = DoubleArray(4)
        val freqNorm4 = DoubleArray(4)
        val increments1 = DoubleArray(4)
        val increments2 = DoubleArray(4)
        val increments3 = DoubleArray(4)
        val increments4 = DoubleArray(4)
        val guards1 = DoubleArray(4)
        val guards2 = DoubleArray(4)
        val guards3 = DoubleArray(4)
        val guards4 = DoubleArray(4)
        val feedbackGuards = DoubleArray(4)
        val crossFbGuards = DoubleArray(4)
        val fbModBoosts = DoubleArray(4)
        val fbCarrierBoosts = DoubleArray(4)
        val carrierGuards = DoubleArray(4)
        val operator2Guards = DoubleArray(4)
        val op2CarrierGuards = DoubleArray(4)
        val ringGuards = DoubleArray(4)

        fun reset(count: Int, startPhaseRad: Double, staggerChord: Boolean) {
            for (i in 0 until count) {
                op1Phases[i] = if (staggerChord && i > 0) (startPhaseRad + i * 2.399963229728653) % TWO_PI else startPhaseRad
                op2Phases[i] = 0.0
                op3Phases[i] = 0.0
                op4Phases[i] = 0.0
                fbPrev1[i] = 0.0
                freqNorm1[i] = 0.0
                freqNorm2[i] = 0.0
                freqNorm3[i] = 0.0
                freqNorm4[i] = 0.0
                increments1[i] = 0.0
                increments2[i] = 0.0
                increments3[i] = 0.0
                increments4[i] = 0.0
                guards1[i] = 1.0
                guards2[i] = 1.0
                guards3[i] = 1.0
                guards4[i] = 1.0
                feedbackGuards[i] = 1.0
                crossFbGuards[i] = 1.0
                fbModBoosts[i] = 1.0
                fbCarrierBoosts[i] = 1.0
                carrierGuards[i] = 1.0
                operator2Guards[i] = 1.0
                op2CarrierGuards[i] = 1.0
                ringGuards[i] = 1.0
            }
        }
    }

    private val voiceScratch = ThreadLocal.withInitial { FmVoiceScratch() }
    private val SINGLE_CHORD = doubleArrayOf(1.0)
    private val INV_RECT_DENOM = doubleArrayOf(1.0 / 3.0, 1.0 / 15.0, 1.0 / 35.0, 1.0 / 63.0, 1.0 / 99.0, 1.0 / 143.0)

    private fun evalOperatorWave(phase: Double, wf: FmOperatorWaveform, freqNorm: Double): Double {
        return when (wf) {
            FmOperatorWaveform.SINE -> SynthAudioCommon.fastSinRad(phase)
            FmOperatorWaveform.HALF_SINE -> {
                val s = SynthAudioCommon.fastSinRad(phase)
                val f = (freqNorm - 0.05).coerceAtLeast(0.0)
                val eps = (0.002 + f * 0.65).coerceIn(0.002, 0.16)
                val rectified = 0.5 * (s + sqrt(s * s + eps * eps))
                val e2 = eps * eps
                val mean = 0.3183098861837907 * (1.0 + 0.5 * e2 * (ln(4.0 / eps) - 0.5 + 0.125 * e2))
                (rectified - mean) * 1.48
            }
            FmOperatorWaveform.ABS_SINE -> {
                val s = SynthAudioCommon.fastSinRad(phase)
                val f = (freqNorm - 0.05).coerceAtLeast(0.0)
                val eps = (0.002 + f * 0.70).coerceIn(0.002, 0.18)
                val e2 = eps * eps
                val mean = 0.6366197723675814 * (1.0 + 0.5 * e2 * (ln(4.0 / eps) - 0.5 + 0.125 * e2))
                (sqrt(s * s + eps * eps) - mean) * 1.65
            }
            FmOperatorWaveform.FEEDBACK_SAW -> {
                val s1 = SynthAudioCommon.fastSinRad(phase)
                if (freqNorm >= 0.22) return s1 * 0.78
                val c1 = SynthAudioCommon.fastSinRad(phase + HALF_PI)
                val s2 = 2.0 * s1 * c1
                var sum = s1 + s2 * (0.5 * ((0.44 - freqNorm * 2.0) * 12.5).coerceIn(0.0, 1.0))
                if (freqNorm < 0.1466667) {
                    val c2 = 2.0 * c1 * c1 - 1.0
                    val s3 = s2 * c1 + c2 * s1
                    sum += s3 * (0.3333333333333333 * ((0.44 - freqNorm * 3.0) * 12.5).coerceIn(0.0, 1.0))
                    if (freqNorm < 0.11) {
                        val s4 = 2.0 * s2 * c2
                        sum += s4 * (0.25 * ((0.44 - freqNorm * 4.0) * 12.5).coerceIn(0.0, 1.0))
                        if (freqNorm < 0.088) {
                            val c4 = 2.0 * c2 * c2 - 1.0
                            val s5 = s4 * c1 + c4 * s1
                            sum += s5 * (0.20 * ((0.44 - freqNorm * 5.0) * 12.5).coerceIn(0.0, 1.0))
                            if (freqNorm < 0.0733333) {
                                val c3 = c2 * c1 - s2 * s1
                                val s6 = 2.0 * s3 * c3
                                sum += s6 * (0.16666666666666666 * ((0.44 - freqNorm * 6.0) * 12.5).coerceIn(0.0, 1.0))
                            }
                        }
                    }
                }
                sum * 0.78
            }
            FmOperatorWaveform.QUARTER_SINE -> {
                // TX81Z W5/W6-inspired band-limited quarter-arc pulse (crisp odd+even transient edge).
                val s1 = SynthAudioCommon.fastSinRad(phase)
                val c1 = SynthAudioCommon.fastSinRad(phase + HALF_PI)
                val s2 = 2.0 * s1 * c1
                val c2 = 1.0 - 2.0 * s1 * s1
                val t2 = ((0.44 - 2.0 * freqNorm) * 12.5).coerceIn(0.0, 1.0)
                val t3 = ((0.44 - 3.0 * freqNorm) * 12.5).coerceIn(0.0, 1.0)
                val t4 = ((0.44 - 4.0 * freqNorm) * 12.5).coerceIn(0.0, 1.0)
                val s3 = s2 * c1 + c2 * s1
                val s4 = 2.0 * s2 * c2
                (s1 * 0.68 + s2 * 0.42 * t2 + s3 * 0.24 * t3 - s4 * 0.14 * t4) * 0.92
            }
            FmOperatorWaveform.DOUBLE_SINE -> {
                // TX81Z W7-inspired double-frequency sine arch (hollow bell / formant harmonic contour).
                val s1 = SynthAudioCommon.fastSinRad(phase)
                val c1 = SynthAudioCommon.fastSinRad(phase + HALF_PI)
                val s2 = 2.0 * s1 * c1
                val t2 = ((0.44 - 2.0 * freqNorm) * 12.5).coerceIn(0.0, 1.0)
                val t3 = ((0.44 - 3.0 * freqNorm) * 12.5).coerceIn(0.0, 1.0)
                val c2 = 1.0 - 2.0 * s1 * s1
                val s3 = s2 * c1 + c2 * s1
                (s2 * 0.78 * t2 + s1 * 0.34 - s3 * 0.18 * t3) * 1.04
            }
            FmOperatorWaveform.FOLDED_SINE -> {
                // West Coast / Buchla complex-oscillator sine fold with flat passband plateau and Nyquist taper.
                val s1 = SynthAudioCommon.fastSinRad(phase)
                val nyq = ((0.35 - freqNorm) * (1.0 / 0.27)).coerceIn(0.0, 1.0)
                val foldAmt = 1.0 + 1.15 * nyq
                SynthAudioCommon.fastSinRad(s1 * foldAmt * 1.45) * 0.96
            }
        }
    }

    private fun rectifiedOperator(phase: Double, freqNorm: Double, fullWave: Boolean): Double {
        val sine = SynthAudioCommon.fastSinRad(phase)
        val cosine = SynthAudioCommon.fastSinRad(phase + HALF_PI)
        val sin2 = 2.0 * sine * cosine
        val cos2 = 1.0 - 2.0 * sine * sine
        var sinHarm = sin2
        var cosHarm = cos2
        var even = 0.0
        // DC-free Fourier series. Remove partials before they can fold inside the operator.
        for (n in 0 until 6) {
            val harmonic = 2 * (n + 1)
            val taper = ((0.44 - harmonic * freqNorm) * 12.5).coerceIn(0.0, 1.0)
            if (taper == 0.0) break
            even -= cosHarm * taper * INV_RECT_DENOM[n]
            val nextCos = cosHarm * cos2 - sinHarm * sin2
            sinHarm = sinHarm * cos2 + cosHarm * sin2
            cosHarm = nextCos
        }
        return if (fullWave) (4.0 / PI * 1.65) * even else (sine * 0.5 + 2.0 / PI * even) * 1.48
    }

    fun render(patch: FmDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = fmCancellation(checkCancelled)
        checked()
        val validated = patch.validated()
        if (velocity <= 0 || validated.level <= 0f) {
            checked()
            return ShortArray(offlineRate / 10)
        }
        if (!validated.refined) return FmSession(validated, velocity, checked).execute()
        return OfflineFloatAdmission.run {
            val samples = renderModern(validated, velocity, offlineRate, checked)
            OfflineFloatAdmission.shorts(samples.size) { i ->
                if ((i and 1023) == 0) checked()
                (samples[i] * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun renderFloat(patch: FmDrumPatch, velocity: Int, checkCancelled: () -> Unit): FloatArray {
        val checked = fmCancellation(checkCancelled)
        checked()
        val validated = patch.validated()
        if (velocity <= 0 || validated.level <= 0f) return FloatArray(offlineRate / 10)
        return if (validated.refined) OfflineFloatAdmission.run { renderModern(validated, velocity, offlineRate, checked) }
        else FloatRenderCapture.captureNative { FmSession(validated, velocity, checked, floatOnly = true).execute() }
    }

    fun renderPreviewAttack(
        patch: FmDrumPatch, velocity: Int, frames: Int, rate: Int = SAMPLE_RATE, checkCancelled: () -> Unit
    ): FloatArray {
        require(patch.refined && frames in 1..4096)
        require(rate == SAMPLE_RATE || rate == OfflineRenderRate.HIGH)
        val checked = fmCancellation(checkCancelled)
        checked()
        val validated = patch.validated()
        // The prefix length is expressed in 48 kHz frames even for the HD master.
        if (velocity <= 0 || validated.level <= 0f) return FloatArray(frames * (rate / SAMPLE_RATE))
        return OfflineFloatAdmission.run { renderModern(validated, velocity, rate, checked, frames) }
    }

    private fun renderModern(
        patch: FmDrumPatch, velocity: Int, rate: Int, checked: () -> Unit, prefixFrames: Int? = null
    ): FloatArray {
        val renderFrames = prefixFrames?.let { if (rate == SAMPLE_RATE) it + PREVIEW_ATTACK_LOOKAHEAD else it }
        val master = OfflineRenderRate.at(OfflineRenderRate.HIGH) {
            FloatRenderCapture.captureNative {
                FmSession(patch, velocity, checked, floatOnly = true, frameLimit = renderFrames?.times(2)).execute()
            }
        }
        checked()
        val samples = if (rate == OfflineRenderRate.HIGH) master else
            com.dedanche.sp404companion.core.usb.ExportRateConverter.halfRate(master, 1, checked)
        if (samples.isNotEmpty()) {
            samples[0] = 0f
            if (prefixFrames == null) samples[samples.lastIndex] = 0f
        }
        checked()
        return if (prefixFrames != null && samples.size > prefixFrames && rate == SAMPLE_RATE) {
            OfflineFloatAdmission.copy(samples, prefixFrames)
        } else samples
    }

    private class FmSession(
        private val patch: FmDrumPatch,
        velocity: Int,
        private val checked: () -> Unit,
        private val floatOnly: Boolean = false,
        private val frameLimit: Int? = null
    ) {
        val refined = patch.refined
        private val hasSecondCarrier = patch.algorithm == FmAlgorithm.DUAL_CARRIER_1_2 ||
            patch.algorithm == FmAlgorithm.Y_BRANCH_3_TO_12 ||
            patch.algorithm == FmAlgorithm.PARALLEL_4_CARRIER
        private val hasOp3Carrier = patch.algorithm == FmAlgorithm.DUAL_STACK_43_21 ||
            patch.algorithm == FmAlgorithm.PARALLEL_4_CARRIER
        private val hasOp4Carrier = patch.algorithm == FmAlgorithm.PARALLEL_4_CARRIER
        private val usesRingModulation = patch.algorithm == FmAlgorithm.RING_MOD_12_3
        val random = FastAudioRng(patch.seed.toLong() xor 0x3C6EF372FE94F82BUL.toLong())
        val clapRandom = FastAudioRng(patch.seed.toLong() xor 0x13198A2E03707344L)
        val carrierHz = patch.carrierHz.bounded(180f, 28f, 12000f).toDouble()
        val decaySec = patch.decayMs.bounded(160f, 20f, 1400f) / 1000.0
        val mod1Ratio = patch.mod1Ratio.bounded(1.414f, 0.25f, 16f).toDouble()
        val mod1Index = patch.mod1Index.bounded(2.0f, 0f, 14f).toDouble()
        val mod1DecaySec = patch.mod1DecayMs.bounded(45f, 2f, 800f) / 1000.0
        val mod2Ratio = patch.mod2Ratio.bounded(3.5f, 0.25f, 24f).toDouble()
        val mod2Index = patch.mod2Index.bounded(1.0f, 0f, 14f).toDouble()
        val mod2DecaySec = patch.mod2DecayMs.bounded(22f, 2f, 600f) / 1000.0
        val op4Ratio = patch.op4Ratio.bounded(5.14f, 0.25f, 32f).toDouble()
        val op4Index = patch.op4Index.bounded(0f, 0f, 14f).toDouble()
        val op4DecaySec = patch.op4DecayMs.bounded(18f, 2f, 600f) / 1000.0
        val wave1 = if (refined) patch.operator1?.waveform ?: patch.operatorWaveform else patch.operatorWaveform
        val wave2 = if (refined) patch.operator2?.waveform ?: patch.operatorWaveform else patch.operatorWaveform
        val wave3 = if (refined) patch.operator3?.waveform ?: patch.operatorWaveform else patch.operatorWaveform
        val wave4 = if (refined) patch.operator4?.waveform ?: patch.operatorWaveform else patch.operatorWaveform
        val op4FixedHz = if (refined) patch.op4FixedHz.toDouble() else 0.0
        val mod1FixedHz = patch.mod1FixedHz.bounded(0f, 0f, 16000f).toDouble()
        val mod2FixedHz = patch.mod2FixedHz.bounded(0f, 0f, 16000f).toDouble()
        // Authentic DX7 2-sample averaged feedback up to 1.60 rad (coherent sawtooth & metallic grit)
        val feedback = patch.feedback.bounded(0f, 0f, 1f).toDouble() * 1.60
        val fbDecaySec = patch.fbDecayMs.bounded(38f, 4f, 600f) / 1000.0
        val modAttackSec = patch.modAttackMs.bounded(0f, 0f, 60f) / 1000.0
        val pitchSweepSemi = patch.pitchSweepSemi.bounded(0f, -24f, 42f).toDouble()
        val modPitchSweepSemi = patch.modPitchSweepSemi.bounded(0f, -36f, 48f).toDouble()
        val formantMix = patch.formantMix.bounded(0f, 0f, 1f).toDouble()
        val vactrolLpg = patch.vactrolLpg.bounded(0f, 0f, 1f).toDouble()
        val useOpDacQuant = patch.vintageMode == VintageMode.VINTAGE_12BIT
        val pitchDecaySec = patch.pitchDecayMs.bounded(20f, 1f, 300f) / 1000.0
        val noiseMix = patch.noiseMix.bounded(0f, 0f, 1f).toDouble()
        val noiseDecaySec = if (patch.noiseDecayMs <= 0f) decaySec else patch.noiseDecayMs.bounded(120f, 5f, 1400f) / 1000.0
        val noiseHpHz = patch.noiseHpHz.bounded(2200f, 300f, 14000f).toDouble()
        val explicitDetuneCents = patch.opDetuneCents.bounded(0f, 0f, 35f).toDouble()
        val explicitTransBoost = patch.transientIndexBoost.bounded(0f, 0f, 1f).toDouble()

        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.3)
        // DX7 Keyboard Level Scaling (KLS) + Deep Velocity-to-Index Scaling + Velocity-Coupled Feedback
        val kls = (440.0 / carrierHz.coerceIn(110.0, 3500.0)).pow(0.14).coerceIn(0.76, 1.0)
        val velModScale = (0.42 + 0.58 * dynamic.pow(1.15)) * kls
        // Avoid extending upper modes on ghost toms while retaining the tuned carrier.
        val modRateScale = if (refined && patch.voice == DrumVoice.TOM &&
            patch.vintageMode == VintageMode.CLEAN_16BIT && patch.drive < .75f)
            1.0 - .06 * (1.0 - dynamic)
        else (1.18 - 0.18 * dynamic).coerceIn(0.95, 1.18)
        val fbVelScale = 0.50 + 0.50 * dynamic
        val baseCutoff = patch.toneHz.bounded(9500f, 400f, 18000f) * (0.72 + 0.28 * dynamic)
        val resonanceQ = patch.resonance.bounded(0.707f, 0.5f, 8.0f).toDouble()
        val filterEnvSemi = patch.filterEnvSemi.bounded(0f, -36f, 48f).toDouble()
        val filterDecaySec = patch.filterDecayMs.bounded(60f, 5f, 800f) / 1000.0
        val drive = patch.drive.bounded(0f, 0f, 1f).toDouble()
        val attackSeconds = (patch.attackMs.bounded(0.6f, 0.1f, 30f) / 1000.0) *
            (1.0 + (1.0 - dynamic) * 1.5)
        val invAttackSeconds = 1.0 / attackSeconds
        val level = patch.level.bounded(0.85f, 0f, 1f)

        val transientPunch = patch.transientPunch.bounded(0f, -1f, 1f)
        val chordSteps = normalizedFmChordSteps(patch.chordSemitones)
        val chordMultipliers = if (chordSteps.isEmpty()) SINGLE_CHORD
        else DoubleArray(chordSteps.size) { FmPitchRatio.at(chordSteps[it].toDouble()) }
        val effMod1Idx = mod1Index * velModScale
        val effMod2Idx = mod2Index * velModScale
        val effOp4Idx = op4Index * velModScale
        val effFeedback = feedback * fbVelScale
        val isClap = patch.voice == DrumVoice.CLAP
        val isSnare = patch.voice == DrumVoice.SNARE
        val isCowbell = patch.voice == DrumVoice.COWBELL
        val isRim = patch.voice == DrumVoice.RIMSHOT
        val isHat = patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT
        val useResComb = isRim || isCowbell
        val op3Active = effMod2Idx > 0.0 ||
            (patch.algorithm == FmAlgorithm.Y_BRANCH_3_TO_12 && effMod1Idx > 0.0) ||
            patch.algorithm == FmAlgorithm.DUAL_STACK_43_21 ||
            patch.algorithm == FmAlgorithm.PARALLEL_4_CARRIER ||
            patch.algorithm == FmAlgorithm.CROSS_FB_METAL ||
            isHat
        val hasRichWave =
            wave1 == FmOperatorWaveform.FEEDBACK_SAW || wave1 == FmOperatorWaveform.QUARTER_SINE || wave1 == FmOperatorWaveform.FOLDED_SINE ||
                wave2 == FmOperatorWaveform.FEEDBACK_SAW || wave2 == FmOperatorWaveform.QUARTER_SINE || wave2 == FmOperatorWaveform.FOLDED_SINE ||
                wave3 == FmOperatorWaveform.FEEDBACK_SAW || wave3 == FmOperatorWaveform.QUARTER_SINE || wave3 == FmOperatorWaveform.FOLDED_SINE ||
                wave4 == FmOperatorWaveform.FEEDBACK_SAW || wave4 == FmOperatorWaveform.QUARTER_SINE || wave4 == FmOperatorWaveform.FOLDED_SINE
        val oversample = if (!OfflineRenderRate.isInteractivePreview && (
            (patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.55) ||
            (effMod1Idx + effMod2Idx + effOp4Idx) > 4.2 ||
            (hasRichWave && (effMod1Idx + effMod2Idx) > 2.5) ||
            (op3Active && effFeedback > 0.55)
        )) 4 else 2
        val oversampleMask = oversample - 1
        val oversampleShift = if (oversample == 4) 2 else 1
        val renderRate = offlineRate * oversample
        val invRenderRate = 1.0 / renderRate
        val twoPiOverRate = TWO_PI * invRenderRate

        // Yamaha OPN2 / DX7 DT1 micro-detune multipliers (strictly 1.0 on KICK fundamental)
        val isDetuneAlgo = when (patch.algorithm) {
            FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.RING_MOD_12_3,
            FmAlgorithm.DUAL_STACK_43_21, FmAlgorithm.PARALLEL_4_CARRIER, FmAlgorithm.CROSS_FB_METAL -> true
            else -> false
        }
        val effDetuneCents = if (explicitDetuneCents > 0.0) {
            explicitDetuneCents
        } else if (patch.voice != DrumVoice.KICK && isDetuneAlgo) {
            3.5
        } else 0.0
        val op2DetuneMult = 2.0.pow(effDetuneCents / 1200.0)
        val op3DetuneMult = 2.0.pow((-0.72 * effDetuneCents) / 1200.0)
        val op4DetuneMult = 2.0.pow((1.35 * effDetuneCents) / 1200.0)

        // Elektron Digitone fast transient knock boost (velocity-coupled; disabled when modAttackMs > 0 so bloom stays pure)
        val effTransientBoost = if (modAttackSec > 0.0) {
            0.0
        } else if (explicitTransBoost > 0.0) {
            explicitTransBoost * (0.35 + 0.65 * dynamic)
        } else if (patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM || patch.voice == DrumVoice.RIMSHOT) {
            if (!patch.refined || !SynthesisRenderProfile.current.expressive) .22 * dynamic
            else when (patch.voice) {
                DrumVoice.RIMSHOT -> .25 * dynamic
                DrumVoice.TOM -> .18 * dynamic
                else -> .22 * dynamic
            }
        } else 0.0

        val op1TailScale = if (refined && (patch.operator1?.endLevel ?: 0f) > 0f) 2.0 else 1.0
        val op2TailScale = if (refined && (patch.operator2?.endLevel ?: 0f) > 0f) 2.0 else 1.0
        val op3TailScale = if (refined && (patch.operator3?.endLevel ?: 0f) > 0f) 2.0 else 1.0
        val op4TailScale = if (refined && (patch.operator4?.endLevel ?: 0f) > 0f) 2.0 else 1.0
        val topDecay = when (patch.algorithm) {
            FmAlgorithm.DUAL_CARRIER_1_2 -> if (effMod1Idx > 0.0) mod1DecaySec * modRateScale * op2TailScale else 0.0
            FmAlgorithm.Y_BRANCH_3_TO_12 -> mod2DecaySec * modRateScale * op2TailScale
            FmAlgorithm.DUAL_STACK_43_21 -> mod2DecaySec * modRateScale * op3TailScale
            FmAlgorithm.PARALLEL_4_CARRIER -> maxOf(mod1DecaySec * op2TailScale, mod2DecaySec * op3TailScale, op4DecaySec * op4TailScale) * modRateScale
            else -> 0.0
        }
        val useMetallicEr = patch.voice == DrumVoice.CYMBAL ||
            patch.voice == DrumVoice.COWBELL ||
            (patch.voice == DrumVoice.PERC && carrierHz > 360.0 && decaySec > 0.22)
        val bellDecay = if (patch.articulation == VoiceArticulation.RIDE) (decaySec * 0.55).coerceIn(0.10, 0.28) else 0.0
        val tailDecay = maxOf(decaySec * op1TailScale, topDecay, if (noiseMix > 0.0) noiseDecaySec else 0.0, bellDecay)
        val lastEvent = maxOf(
            if (isClap) 0.037 else 0.0,
            if (useMetallicEr) 0.006 else 0.0,
            if (useResComb) 0.012 else 0.0,
            modAttackSec,
            when (patch.articulation) {
                VoiceArticulation.FORWARD -> decaySec * 0.16
                VoiceArticulation.BACKWARD -> decaySec * 0.48
                else -> 0.0
            }
        )
        val tail = PercussionRenderTail(offlineRate, tailDecay, lastEvent, maximumSeconds = 16.0)
        val length = minOf(tail.maxFrames, frameLimit ?: tail.maxFrames)
        val pcm = if (floatOnly) null else ShortArray(length)
        var frames = length

        val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decaySec, carrierHz)
        val contact = ContactNoise.forVoice(patch.voice, renderRate, carrierHz, decaySec)
        val dt = 1.0 / renderRate
        val controlDt = dt * oversample
        val env1 = FmOperatorEnvelope(patch.operator1.takeIf { refined }, dt)
        val env2 = FmOperatorEnvelope(patch.operator2.takeIf { refined }, dt)
        val env3 = FmOperatorEnvelope(patch.operator3.takeIf { refined }, dt)
        val env4 = FmOperatorEnvelope(patch.operator4.takeIf { refined }, dt)
        val carrierStep = exp(-dt / decaySec.coerceAtLeast(1e-5))
        val openHatFastStep = exp(-dt / 0.024)
        val cowbellFastStep = exp(-dt / 0.018)
        val mod1Step = exp(-dt / (mod1DecaySec * modRateScale).coerceAtLeast(1e-5))
        val mod2Step = exp(-dt / (mod2DecaySec * modRateScale).coerceAtLeast(1e-5))
        val op4Step = exp(-dt / (op4DecaySec * modRateScale).coerceAtLeast(1e-5))
        val fbStep = exp(-dt / (fbDecaySec * modRateScale).coerceAtLeast(1e-5))
        val fastModStep = exp(-dt / 0.0045)
        val fastModSlopeStep = exp(-dt / fmFastDecaySeconds(mod1DecaySec * modRateScale))
        val useDualSlopeMod = patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM ||
            patch.voice == DrumVoice.PERC || patch.voice == DrumVoice.COWBELL
        val modAtkStep = if (modAttackSec > 0.0) exp(-dt / (modAttackSec * 0.35).coerceAtLeast(1e-5)) else 0.0
        val noiseStep = exp(-dt / noiseDecaySec.coerceAtLeast(1e-5))
        val useVintagePreEmph = patch.vintageMode != VintageMode.CLEAN_16BIT
        val vintagePreAlpha = 1.0 - exp(-TWO_PI * 3800.0 / renderRate)
        var vintagePreLp = 0.0

        // Control-rate (48 kHz) exponential steps for dual-stage pitch & filter envelopes
        val pitchControlStep = exp(-controlDt / pitchDecaySec.coerceAtLeast(1e-5))
        val fastPitchControlStep = exp(-controlDt / 0.0032)
        val filterControlStep = exp(-controlDt / filterDecaySec.coerceAtLeast(1e-5))
        val kickWhipSemi = if ((patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM) && pitchSweepSemi > 6.0) {
            minOf(10.0, pitchSweepSemi * 0.30) * dynamic
        } else 0.0
        val kickClickHz = (baseCutoff * 0.72).coerceIn(1400.0, 3200.0)
        val stickSnapGain = 0.22 * (0.35 + 0.65 * dynamic)

        var carrierEnv = 1.0
        var openHatFastEnv = 1.0
        var cowbellFastEnv = 1.0
        var mod1Env = 1.0
        var mod2Env = 1.0
        var op4Env = 1.0
        var fbEnv = 1.0
        var fastModEnv = 1.0
        var fastModSlopeEnv = 1.0
        var modAtkEnv = if (modAttackSec > 0.0) 1.0 else 0.0
        var pitchEnv = 1.0
        var fastPitchEnv = 1.0
        var filterEnv = 1.0
        var noiseEnv = 1.0

        val startPhaseRad = ((patch.phaseStartDeg.bounded(0f, 0f, 360f) % 360f) * (PI / 180.0))
        val chordCount = chordMultipliers.size
        val chordNorm = 1.0 / sqrt(chordCount.toDouble())

        val scratch = voiceScratch.get()!!
        init { scratch.reset(chordCount, startPhaseRad, staggerChord = patch.voice != DrumVoice.KICK) }
        val op1Phases = scratch.op1Phases
        val op2Phases = scratch.op2Phases
        val op3Phases = scratch.op3Phases
        val op4Phases = scratch.op4Phases
        val fbPrev1 = scratch.fbPrev1
        val feedbackDelaySamples = ((renderRate * 2.0 / 96000.0).roundToInt()).coerceAtLeast(1)
        val feedbackHistory = if (effFeedback > 0.0) {
            FmFeedbackHistory(chordCount, feedbackDelaySamples)
        } else null
        val crossFbHistory = if (patch.algorithm == FmAlgorithm.CROSS_FB_METAL && effFeedback > 0.0) {
            FmFeedbackHistory(chordCount, feedbackDelaySamples)
        } else null
        val needOp3 = op3Active || effFeedback > 0.0 || effOp4Idx > 0.0 || isHat || isCowbell

        // Optional FS1R parallel dual-formant vowel bank (swept by filterEnv)
        val useFormants = formantMix > 0.01
        val vowelF1 = doubleArrayOf(730.0, 530.0, 270.0, 570.0, 300.0)
        val vowelF2 = doubleArrayOf(1090.0, 1840.0, 2290.0, 840.0, 870.0)
        val vowelStart = (patch.seed and 7) % 5
        val vowelEnd = (vowelStart + 1 + ((patch.seed ushr 3) and 3)) % 5
        val formantStart1 = vowelF1[vowelStart]
        val formantEnd1 = vowelF1[vowelEnd]
        val formantStart2 = vowelF2[vowelStart]
        val formantEnd2 = vowelF2[vowelEnd]
        val formantSvf1 = if (useFormants) ResonantSvf(formantStart1, 4.2, renderRate) else null
        val formantSvf2 = if (useFormants) ResonantSvf(formantStart2, 5.0, renderRate) else null

        // Optional Buchla / West Coast vactrol low-pass gate state
        val useVactrol = vactrolLpg > 0.01
        val vactrolAtkAlpha = 1.0 - exp(-controlDt / 0.0012)
        val vactrolRelFast = exp(-controlDt / (decaySec * 0.35).coerceIn(0.018, 0.22))
        val vactrolRelSlow = exp(-controlDt / (decaySec * 0.95).coerceIn(0.055, 0.65))
        var vactrolFast = 0.78
        var vactrolSlow = 0.78
        var vactrolEnv = 1.0

        val hpAlpha = 1.0 - exp(-TWO_PI * noiseHpHz / renderRate)
        var lowNoise = 0.0

        // Dual-stage 24 dB/oct Elektron Digitone multimode resonant filter when resonance or sweep is active
        val use24DbFilter = if (refined && patch.filterStages != 0) patch.filterStages == 2 else resonanceQ > 1.65 || abs(filterEnvSemi) > 8.0
        val resonantSvf1 = ResonantSvf(baseCutoff, resonanceQ, renderRate)
        val resonantSvf2 = if (use24DbFilter) ResonantSvf((baseCutoff * 1.15).coerceAtMost(18000.0), 0.78, renderRate) else null

        val postChain = PostChainProcessor(
            drive = drive,
            driveCharacter = patch.driveCharacter,
            vintageMode = patch.vintageMode,
            filterType = patch.filter,
            sampleRate = offlineRate,
            oversample = oversample,
            subProtect = patch.voice == DrumVoice.KICK && (drive > 0.0 || refined && useVintagePreEmph),
            subCutoffHz = 95.0,
            dcCutoffHz = 4.0,
            applyVintageQuantize = true
        ).apply {
            outputHeadroom = 0.90
            if (patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM) limitVintageColorToTonalBand()
        }

        val isShaker = patch.voice == DrumVoice.SHAKER
        val isTom = patch.voice == DrumVoice.TOM
        val isCymbal = patch.voice == DrumVoice.CYMBAL
        val isRide = isCymbal && patch.articulation == VoiceArticulation.RIDE
        val crashAttack = if (isCymbal && !isRide) FmCrashAttack.at(renderRate) else null
        val shakerPeakSec = (noiseDecaySec * 0.30).coerceAtLeast(0.010)
        val hatFmHpf = if (isHat || isCymbal || isShaker) {
            val hpfHz = when {
                isShaker -> 3200.0
                isCymbal -> 2400.0
                else -> 4800.0
            }
            ResonantSvf(hpfHz, if (isShaker) 0.80 else 0.72, renderRate)
        } else null
        val hatFmHpf2 = when {
            isHat -> ResonantSvf(5400.0, 0.72, renderRate)
            isRide -> ResonantSvf(2200.0, 0.70, renderRate)
            isCymbal -> ResonantSvf(3200.0, 0.70, renderRate)
            else -> null
        }
        val hatBronzeBpf = when {
            isHat -> ResonantSvf(9400.0, 0.95, renderRate)
            isCymbal -> ResonantSvf(8200.0, 0.85, renderRate)
            else -> null
        }
        val cymWashBpf = if (isCymbal) ResonantSvf(4200.0, 0.75, renderRate) else null
        val hatAirHpf = if (isHat || isCymbal || isShaker) ResonantSvf(8800.0, 0.80, renderRate) else null
        // 6-oscillator Chladni bronze cross-FM network for authentic FM hats & B20 cymbals
        val hatClusterPhases = if (isHat || isCymbal) DoubleArray(6) { random.nextUnitDouble() * TWO_PI } else null
        val metalRatios = hatClusterPhases?.let {
            val ratios = if (isCymbal) doubleArrayOf(1.0, 1.291, 1.637, 2.089, 2.713, 3.482)
            else doubleArrayOf(1.0, 1.342, 1.665, 2.138, 2.664, 3.241)
            if (refined) {
                val metalSeed = if (patch.metalSeed != 0) patch.metalSeed else patch.seed
                val metalRandom = FastAudioRng(metalSeed.toLong() xor 0x6A09E667L)
                for (i in 1 until ratios.size) ratios[i] *= 1.0 + .025 * metalRandom.nextSignedDouble()
            } else {
                val rShift1 = ((mod1Ratio - 3.0) * 0.035).coerceIn(-0.07, 0.10)
                val rShift2 = ((mod2Ratio - 6.5) * 0.025).coerceIn(-0.08, 0.11)
                ratios[1] += rShift1 * 0.5
                ratios[2] += rShift1
                ratios[3] += rShift2 * 0.6
                ratios[4] += rShift2
            }
            ratios
        }
        val noiseOversampleGain = sqrt(renderRate / 96000.0)
        val excitation = ExcitationNoise.forRender(patch.seed.toLong() xor 0x464DL, renderRate)
        val diffusion = if (isHat || isCymbal) ExcitationNoise.forRender(patch.seed.toLong() xor 0x44494646L, renderRate) else null
        val usesShakerSwell = isShaker && patch.articulation == VoiceArticulation.STANDARD
        val cymbalHighStep = exp(-dt / (decaySec * if (isRide) .30 else .52))
        var cymbalHighEnv = 1.0
        val shellGain = if (refined) patch.snareShellGain?.toDouble() ?: 0.66 else 0.66
        val wireGain = if (refined) patch.snareWireGain?.toDouble() ?: 1.0 else 1.0
        val hatStickHz = if (isHat) 4200.0 else if (isRide) 3400.0 else 2900.0
        val clapBpf1 = if (isClap) ResonantSvf((carrierHz * 3.6).coerceIn(950.0, 1900.0), 1.65, renderRate) else null
        val clapBpf2 = if (isClap) ResonantSvf((carrierHz * 7.8).coerceIn(2200.0, 3800.0), 1.45, renderRate) else null
        val cowbellHpf = if (isCowbell) ResonantSvf((carrierHz * 0.82).coerceIn(340.0, 560.0), 0.80, renderRate) else null
        val cowbellBpf = if (isCowbell) ResonantSvf((carrierHz * 1.24).coerceIn(580.0, 1650.0), 1.65, renderRate) else null
        var cowbellMode2Phase = 0.0
        val cowbellStickHz = (carrierHz * 5.2).coerceIn(2400.0, 3800.0)
        val snareFmHpf = if (isSnare) ResonantSvf((carrierHz * 1.85).coerceIn(300.0, 520.0), 0.75, renderRate) else null
        val snareWireBpf = if (isSnare) ResonantSvf((carrierHz * 11.5).coerceIn(1800.0, 3800.0), 1.15, renderRate) else null
        val snareWireAirHpf = if (isSnare) ResonantSvf(5800.0, 1.05, renderRate) else null
        var snareImpactEnv = if (isSnare) 1.0 else 0.0
        val snareImpactControlStep = exp(-controlDt / 0.0055)
        var snareShellPhase = 0.0
        var snareShellEnv = if (isSnare || isTom) 1.0 else 0.0
        // The measured tom tail retains more low-band than mid-band energy.
        val shellRatio = when {
            isTom && refined -> .34 + .07 * dynamic
            isTom -> .42
            else -> .48
        }
        val snareShellStep = exp(-dt / (decaySec * shellRatio).coerceIn(0.032, 0.14))

        // LP-delay-compensated dual-tap fractional-delay Volca waveguide resonator comb (RIMSHOT / COWBELL) + 2-tap metallic ER
        val resCombLpCutoff = if (isRim) 6200.0 else 3400.0
        val resCombFeedback = if (isRim) 0.38 else 0.28
        val resCombLpAlpha = 1.0 - exp(-TWO_PI * resCombLpCutoff / renderRate)
        val resCombLpDelay = (1.0 - resCombLpAlpha) / resCombLpAlpha
        val resCombDelay = (renderRate / carrierHz.coerceIn(280.0, 2400.0) - resCombLpDelay)
            .coerceIn(16.0, 720.0 * (renderRate / 96000.0))
        val resCombInt = resCombDelay.toInt()
        val resCombFrac = resCombDelay - resCombInt
        val resCombTap2 = (resCombInt * (if (isCowbell) 0.675 else 0.7071)).toInt().coerceIn(8, (resCombInt - 1).coerceAtLeast(8))
        val resCombBuf = if (useResComb) DoubleArray(resCombInt + 4) else null
        var resCombIdx = 0
        var resCombLp = 0.0

        val erTap1 = (0.0031 * renderRate).roundToInt().coerceAtLeast(16)
        val erTap2 = (0.0057 * renderRate).roundToInt().coerceAtLeast(erTap1 + 8)
        val erBuf = if (useMetallicEr) DoubleArray(erTap2 + 8) else null
        var erIdx = 0
        var erLp = 0.0
        val erLpAlpha = 1.0 - exp(-TWO_PI * 6800.0 / renderRate)

        val clapBurstStart = if (isClap) DoubleArray(4) { b ->
            if (b > 0) (b * 0.0115 + clapRandom.nextDouble(-0.0016, 0.0016)).coerceAtLeast(0.0) else 0.0
        } else null
        val clapBurstEnv = if (isClap) DoubleArray(4) else null
        val clapBurstStarted = if (isClap) BooleanArray(4) else null
        val clapBurstStep = exp(-dt / 0.0042)

        private fun opWidth(waveform: FmOperatorWaveform) = when (waveform) {
            FmOperatorWaveform.SINE, FmOperatorWaveform.FEEDBACK_SAW -> 1.0
            FmOperatorWaveform.HALF_SINE, FmOperatorWaveform.ABS_SINE, FmOperatorWaveform.DOUBLE_SINE -> 2.0
            FmOperatorWaveform.QUARTER_SINE -> 2.2
            FmOperatorWaveform.FOLDED_SINE -> 2.5
        }
        private fun modWidth(waveform: FmOperatorWaveform) = when (waveform) {
            FmOperatorWaveform.SINE -> 1.0
            FmOperatorWaveform.HALF_SINE, FmOperatorWaveform.FEEDBACK_SAW, FmOperatorWaveform.DOUBLE_SINE -> 1.45
            FmOperatorWaveform.ABS_SINE, FmOperatorWaveform.QUARTER_SINE -> 1.65
            FmOperatorWaveform.FOLDED_SINE -> 1.85
        }
        val width2 = opWidth(wave2)
        val width3 = opWidth(wave3)
        val width4 = opWidth(wave4)
        val modWidth2 = modWidth(wave2)
        val modWidth3 = modWidth(wave3)
        val modWidth4 = modWidth(wave4)
        private fun outputFundamental(frequency: Double, wave: FmOperatorWaveform): Double =
            if (refined && wave == FmOperatorWaveform.ABS_SINE) 2.0 * frequency else frequency

        private fun wave(phase: Double, waveform: FmOperatorWaveform, rate: Double): Double {
            val raw = if (refined && (waveform == FmOperatorWaveform.ABS_SINE || waveform == FmOperatorWaveform.HALF_SINE))
                rectifiedOperator(phase, rate, waveform == FmOperatorWaveform.ABS_SINE)
            else evalOperatorWave(phase, waveform, rate)
            return if (useOpDacQuant) kotlin.math.round(raw * 512.0) / 512.0 else raw
        }

        val outputGuardCeiling = offlineRate * (23.0 / 48.0)
        val outputGuardWidth = offlineRate * (3.0 / 48.0)
        val nyquistCeilingHz = renderRate * 0.44
        val nyquistRampHz = renderRate * 0.10
        private fun fmIndexGuard(carrierFreqHz: Double, modFreqHz: Double, rawIndex: Double): Double {
            if (rawIndex <= 1e-6) return 1.0
            val safeMod = modFreqHz.coerceAtLeast(1.0)
            val headroomHz = nyquistCeilingHz - carrierFreqHz - safeMod
            if (headroomHz <= 0.0) return 0.0
            val maxSafeIndex = headroomHz / (safeMod * 0.65)
            return (maxSafeIndex / rawIndex).coerceIn(0.0, 1.0)
        }
        private fun operatorGuard(frequency: Double, width: Double): Double =
            smoothSpectralTransition((renderRate * 0.45 - frequency * width) / (renderRate * 0.08))

        var instHz = carrierHz
        var dPhase1Base = TWO_PI * instHz / renderRate
        var lastSvfCutoff = baseCutoff
        var hatBaseInc = TWO_PI * maxOf(carrierHz, 640.0) / renderRate
        var hatClusterGuard = 1.0
        var bellMouth2Guard = 1.0
        val punchEndTick = (0.015 * renderRate).toInt()
        val stickEndTick = (0.0022 * renderRate).toInt()
        val invPunchSec = 1.0 / 0.015

        val freqNorm1 = scratch.freqNorm1
        val freqNorm2 = scratch.freqNorm2
        val freqNorm3 = scratch.freqNorm3
        val freqNorm4 = scratch.freqNorm4
        val increments1 = scratch.increments1
        val increments2 = scratch.increments2
        val increments3 = scratch.increments3
        val increments4 = scratch.increments4
        val guards1 = scratch.guards1
        val guards2 = scratch.guards2
        val guards3 = scratch.guards3
        val guards4 = scratch.guards4
        val feedbackGuards = scratch.feedbackGuards
        val crossFbGuards = scratch.crossFbGuards
        val fbModBoosts = scratch.fbModBoosts
        val fbCarrierBoosts = scratch.fbCarrierBoosts
        val carrierGuards = scratch.carrierGuards
        val operator2Guards = scratch.operator2Guards
        val op2CarrierGuards = scratch.op2CarrierGuards
        val ringGuards = scratch.ringGuards
        var controlTick = 0
        var currentShakerSwell = 0.0
        var guardedModulation = false
        var anyCarrierGuarded = false
        val headroomScale = 0.72 / (1.0 + maxOf(0.0, transientPunch.toDouble()) * 0.48)
        var clapBurstGate = 1.0

        private fun wrapPhase(p: Double): Double =
            if (p < TWO_PI) p else if (p < 2.0 * TWO_PI) p - TWO_PI else p % TWO_PI

        private fun settleEnvelopes() {
            // Exponential tails below this floor cannot contribute to Float PCM, but can enter slow subnormal arithmetic.
            val floor = 1e-100
            if (openHatFastEnv < floor) openHatFastEnv = 0.0
            if (cowbellFastEnv < floor) cowbellFastEnv = 0.0
            if (snareShellEnv < floor) snareShellEnv = 0.0
            if (snareImpactEnv < floor) snareImpactEnv = 0.0
            if (carrierEnv < floor) carrierEnv = 0.0
            if (mod1Env < floor) mod1Env = 0.0
            if (mod2Env < floor) mod2Env = 0.0
            if (op4Env < floor) op4Env = 0.0
            if (fbEnv < floor) fbEnv = 0.0
            if (fastModEnv < floor) fastModEnv = 0.0
            if (fastModSlopeEnv < floor) fastModSlopeEnv = 0.0
            if (pitchEnv < floor) pitchEnv = 0.0
            if (fastPitchEnv < floor) fastPitchEnv = 0.0
            if (filterEnv < floor) filterEnv = 0.0
            if (noiseEnv < floor) noiseEnv = 0.0
            if (cymbalHighEnv < floor) cymbalHighEnv = 0.0
            if (vactrolFast < floor) vactrolFast = 0.0
            if (vactrolSlow < floor) vactrolSlow = 0.0
            if (modAtkEnv <= 2.7755575615628914e-17) modAtkEnv = 0.0
            env1.settleAttack()
            env2.settleAttack()
            env3.settleAttack()
            env4.settleAttack()
        }

        val hasTransientShear = !isHat && patch.voice != DrumVoice.CYMBAL && patch.voice != DrumVoice.SHAKER
        val isStaticPitch = pitchSweepSemi == 0.0 && modPitchSweepSemi == 0.0 && kickWhipSemi == 0.0 &&
            (!hasTransientShear || effTransientBoost <= 0.0)
        fun execute(): ShortArray {
            if (floatOnly) FloatRenderCapture.hintCapacity(length)
            for (i in 0 until length * oversample) {
                RenderCancellation.checkpoint(i)
                if ((i and 1023) == 0) {
                    checked()
                    settleEnvelopes()
                }
                val t = i * dt

                if ((i and oversampleMask) == 0) updateControlStep(t)
                crashAttack?.step()
                if (isSnare || isTom) snareShellPhase = wrapPhase(snareShellPhase + increments1[0] * 1.593)
                if (isCowbell) cowbellMode2Phase = wrapPhase(cowbellMode2Phase + increments1[0] * 1.4815 * op2DetuneMult)
                val fmSignal = stepFmAndShaping(currentShakerSwell)
                val rawMixed = stepNoiseAndClicks(i, t, fmSignal, currentShakerSwell)

                val stage1 = resonantSvf1.process(rawMixed)
                val baseFiltered = if (resonantSvf2 != null) {
                    resonantSvf2.process(FastDspMath.fastTanh(stage1 * 1.12) / 1.12)
                } else stage1
                val withFormants = if (useFormants) {
                    val fOut = (formantSvf1!!.processBandPass(baseFiltered) * 0.62 +
                        formantSvf2!!.processBandPass(baseFiltered) * 0.48) * 1.45
                    baseFiltered * (1.0 - formantMix) + fOut * formantMix
                } else baseFiltered
                val filterOutput = if (useVactrol) {
                    withFormants * ((1.0 - vactrolLpg) + vactrolLpg * vactrolEnv)
                } else withFormants

                val erOut = if (erBuf != null) {
                    val erSize = erBuf.size
                    var t1 = erIdx - erTap1
                    if (t1 < 0) t1 += erSize
                    var t2 = erIdx - erTap2
                    if (t2 < 0) t2 += erSize
                    val tapSum = erBuf[t1] * 0.62 - erBuf[t2] * 0.38
                    erLp += erLpAlpha * (tapSum - erLp)
                    erBuf[erIdx] = filterOutput
                    if (++erIdx == erSize) erIdx = 0
                    filterOutput + erLp * 0.15
                } else filterOutput

                val preChain = if (useVintagePreEmph) {
                    vintagePreLp += vintagePreAlpha * (erOut - vintagePreLp)
                    erOut + (erOut - vintagePreLp) * 0.22
                } else erOut
                val frame = i ushr oversampleShift
                val attack = if (t < attackSeconds) 0.5 * (1.0 - SynthAudioCommon.fastSinRad(PI * t * invAttackSeconds + HALF_PI)) else 1.0
                val release = tail.fade(frame)
                val punch = if (transientPunch != 0f && i < punchEndTick) {
                    val env = 0.5 * (1.0 + SynthAudioCommon.fastSinRad(PI * t * invPunchSec + HALF_PI))
                    val mult = if (transientPunch >= 0f) 1.0 + transientPunch * 1.35 * env else 1.0 / (1.0 + (-transientPunch) * 1.8 * env)
                    mult.coerceIn(0.1, 3.0)
                } else 1.0
                if (postChain.step(i, voiceRefinement.process(preChain, t, instHz) * headroomScale, attack * release * level * velGain * punch)) {
                    val limited = postChain.outputSample
                    if (pcm != null) pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                    val sweepPending = anyCarrierGuarded && (
                        abs(pitchSweepSemi) * pitchEnv > 0.01 ||
                        ((hasSecondCarrier || hasOp3Carrier) && abs(modPitchSweepSemi) * pitchEnv > 0.01)
                    )
                    val carrierFloor = if (env1.hasEndLevel) 1e-8 else 1e-4
                    val mod1Floor = if (env2.hasEndLevel) 1e-8 else 1e-4
                    val mod2Floor = if (env3.hasEndLevel) 1e-8 else 1e-4
                    val op4Floor = if (env4.hasEndLevel) 1e-8 else 1e-4
                    val fmAlive = carrierEnv > carrierFloor ||
                        (patch.algorithm == FmAlgorithm.DUAL_CARRIER_1_2 && effMod1Idx > 0.0 && mod1Env > mod1Floor) ||
                        (patch.algorithm == FmAlgorithm.Y_BRANCH_3_TO_12 && mod2Env > mod1Floor) ||
                        (patch.algorithm == FmAlgorithm.DUAL_STACK_43_21 && mod2Env > mod2Floor) ||
                        (patch.algorithm == FmAlgorithm.PARALLEL_4_CARRIER && (mod1Env > mod1Floor || mod2Env > mod2Floor || op4Env > op4Floor))
                    val shouldStop = if (pcm != null) tail.shouldStop(frame, pcm[frame])
                        else tail.shouldStopMagnitude(frame, abs(limited) * 32767.0)
                    if (frameLimit == null && shouldStop && !sweepPending && !(guardedModulation && fmAlive)) {
                        frames = frame + 1
                        break
                    }
                }

                carrierEnv *= carrierStep
                openHatFastEnv *= openHatFastStep
                cowbellFastEnv *= cowbellFastStep
                if (isSnare || isTom) snareShellEnv *= snareShellStep
                mod1Env *= mod1Step
                mod2Env *= mod2Step
                op4Env *= op4Step
                fbEnv *= fbStep
                fastModEnv *= fastModStep
                fastModSlopeEnv *= fastModSlopeStep
                if (modAtkEnv > 0.0) modAtkEnv *= modAtkStep
                noiseEnv *= noiseStep
                if (refined) {
                    env1.advance()
                    env2.advance()
                    env3.advance()
                    env4.advance()
                    if (isCymbal) cymbalHighEnv *= cymbalHighStep
                }
            }

            val result = if (pcm != null) tail.finish(pcm, frames) else {
                FloatRenderCapture.finishNative(frames, exactLength = frameLimit != null, fadeEnd = false)
                ShortArray(0)
            }
            checked()
            return result
        }

        private fun updateControlStep(t: Double) {
            val ct = controlTick++
            val doSlow = (ct and 7) == 0
            val totalSemi = pitchSweepSemi * pitchEnv + kickWhipSemi * fastPitchEnv
            val pitchMult = FmPitchRatio.at(totalSemi)
            val modPitchMult = if (modPitchSweepSemi != 0.0) FmPitchRatio.at(modPitchSweepSemi * pitchEnv) else 1.0
            pitchEnv *= pitchControlStep
            fastPitchEnv *= fastPitchControlStep
            if (isSnare) snareImpactEnv *= snareImpactControlStep
            if (usesShakerSwell) {
                val x = t / shakerPeakSec
                val swell = if (x > 0.0) x * (0.35 + 0.65 * sqrt(x)) * exp(1.35 * (1.0 - x)) else 0.0
                currentShakerSwell = swell.coerceIn(0.0, 1.0)
            }

            instHz = (carrierHz * pitchMult).coerceIn(20.0, 20000.0)
            dPhase1Base = instHz * twoPiOverRate

            val shear2 = if (hasTransientShear) 1.0 + 0.14 * effTransientBoost * fastPitchEnv else 1.0
            val shear3 = if (hasTransientShear) 1.0 + 0.22 * effTransientBoost * fastPitchEnv else 1.0
            if (!isStaticPitch || ct == 0) {
                for (v in 0 until chordCount) {
                    val f1 = instHz * chordMultipliers[v]
                    val f2 = (if (mod1FixedHz > 0.0) mod1FixedHz else f1 * mod1Ratio * shear2 * modPitchMult) * op2DetuneMult
                    val f3 = (if (mod2FixedHz > 0.0) mod2FixedHz else f1 * mod2Ratio * shear3 * modPitchMult) * op3DetuneMult
                    val f4 = (if (op4FixedHz > 0.0) op4FixedHz else f1 * op4Ratio) * op4DetuneMult
                    freqNorm1[v] = f1 * invRenderRate
                    freqNorm2[v] = f2 * invRenderRate
                    freqNorm3[v] = f3 * invRenderRate
                    freqNorm4[v] = f4 * invRenderRate
                    increments1[v] = f1 * twoPiOverRate
                    increments2[v] = f2 * twoPiOverRate
                    increments3[v] = f3 * twoPiOverRate
                    increments4[v] = f4 * twoPiOverRate
                }
            }

            if (useVactrol) {
                val target = if (carrierEnv > 0.08) carrierEnv.coerceIn(0.0, 1.0) else 0.0
                vactrolFast = if (target > vactrolFast) vactrolFast + vactrolAtkAlpha * (target - vactrolFast) else vactrolFast * vactrolRelFast
                vactrolSlow = if (target > vactrolSlow) vactrolSlow + vactrolAtkAlpha * 0.55 * (target - vactrolSlow) else vactrolSlow * vactrolRelSlow
                vactrolEnv = (0.62 * vactrolFast + 0.38 * vactrolSlow).coerceIn(0.0, 1.0)
            }

            if (doSlow && (filterEnvSemi != 0.0 || useVactrol || useFormants)) {
                val fEnvNow = filterEnv
                val fMult = if (filterEnvSemi != 0.0) FmPitchRatio.at(filterEnvSemi * fEnvNow) else 1.0
                val baseTarget = (baseCutoff * fMult).coerceIn(120.0, 18000.0)
                val targetCut = if (useVactrol) {
                    val vSqrt = sqrt(vactrolEnv)
                    val v075 = vSqrt * sqrt(vSqrt)
                    val lpgCut = (160.0 + (baseTarget - 160.0) * v075).coerceIn(120.0, 18000.0)
                    baseTarget * (1.0 - vactrolLpg) + lpgCut * vactrolLpg
                } else baseTarget
                if (abs(targetCut - lastSvfCutoff) > maxOf(1.0, lastSvfCutoff * 0.004)) {
                    resonantSvf1.setCutoff(targetCut)
                    resonantSvf2?.setCutoff((targetCut * 1.15).coerceAtMost(18000.0))
                    lastSvfCutoff = targetCut
                }
                if (useFormants) {
                    val morph = (1.0 - fEnvNow).coerceIn(0.0, 1.0)
                    formantSvf1!!.setCutoff((formantStart1 + (formantEnd1 - formantStart1) * morph).coerceIn(220.0, 1200.0))
                    formantSvf2!!.setCutoff((formantStart2 + (formantEnd2 - formantStart2) * morph).coerceIn(650.0, 3200.0))
                }
            }
            if (filterEnvSemi != 0.0 || useFormants) filterEnv *= filterControlStep
            if (!doSlow) return
            if (hatClusterPhases != null) {
                val hatBaseHz = if (refined && isHat && patch.metalBaseHz > 0f) patch.metalBaseHz.toDouble() else if (isCymbal) {
                    (instHz * 1.95).coerceIn(1350.0, 2600.0)
                } else {
                    (instHz * 2.65).coerceIn(2100.0, 3500.0)
                }
                hatBaseInc = hatBaseHz * twoPiOverRate
                hatClusterGuard = ((renderRate * 0.38 - hatBaseHz * 3.482) / (renderRate * 0.08)).coerceIn(0.0, 1.0)
            }
            if (isCowbell) {
                bellMouth2Guard = FmSpectralGuard.carrier(
                    1.4815 * instHz * chordMultipliers[0] * op2DetuneMult, outputGuardCeiling, outputGuardWidth
                )
            }
            guardedModulation = false
            anyCarrierGuarded = false
            val bloom = 1.0 - modAtkEnv
            val transientScale = 1.0 + effTransientBoost * TRANSIENT_INDEX_GAIN * fastModEnv
            val fbTransientScale = 1.0 + effTransientBoost * TRANSIENT_FB_GAIN * fastModEnv
            val index1 = effMod1Idx * env2.modulation(fmModEnvelope(useDualSlopeMod, fastModSlopeEnv, mod1Env)) * bloom * transientScale
            val index2 = effMod2Idx * env3.modulation(mod2Env) * bloom
            val index4 = effOp4Idx * env4.modulation(op4Env) * bloom
            val rawFbDrive = effFeedback * fbEnv * fbTransientScale
            for (v in 0 until chordCount) {
                val f1 = freqNorm1[v] * renderRate
                val f2 = freqNorm2[v] * renderRate
                val f3 = freqNorm3[v] * renderRate
                val f4 = freqNorm4[v] * renderRate
                val op2Guard = operatorGuard(f2, width2)
                operator2Guards[v] = op2Guard
                if (hasSecondCarrier) {
                    op2CarrierGuards[v] = op2Guard *
                        FmSpectralGuard.carrier(outputFundamental(f2, wave2), outputGuardCeiling, outputGuardWidth)
                }
                val op3BaseGuard = operatorGuard(f3, width3)
                guards3[v] = if (patch.algorithm == FmAlgorithm.DUAL_STACK_43_21 || patch.algorithm == FmAlgorithm.PARALLEL_4_CARRIER) {
                    op3BaseGuard * FmSpectralGuard.carrier(outputFundamental(f3, wave3), outputGuardCeiling, outputGuardWidth)
                } else op3BaseGuard
                val op4BaseGuard = operatorGuard(f4, width4)
                guards4[v] = if (patch.algorithm == FmAlgorithm.PARALLEL_4_CARRIER) {
                    op4BaseGuard * FmSpectralGuard.carrier(outputFundamental(f4, wave4), outputGuardCeiling, outputGuardWidth)
                } else {
                    op4BaseGuard * fmIndexGuard(f3, f4 * modWidth4, index4)
                }

                val fbGuard = fmIndexGuard(f3, f3 * modWidth3 * 1.5, rawFbDrive * 1.8)
                feedbackGuards[v] = fbGuard
                crossFbGuards[v] = if (crossFbHistory != null) fmIndexGuard(f3, f2 * modWidth2, rawFbDrive * 0.55) else 1.0
                val fbDriveSafe = rawFbDrive * fbGuard
                val fbModBoost = (1.0 + 1.45 * fbDriveSafe).coerceAtMost(3.0)
                val fbCarrierBoost = (1.0 + 0.75 * fbDriveSafe).coerceAtMost(2.1)
                fbModBoosts[v] = fbModBoost
                fbCarrierBoosts[v] = fbCarrierBoost

                val effIndex2 = index2 * fbModBoost
                val mod2Target = when (patch.algorithm) {
                    FmAlgorithm.PARALLEL_23_1 -> f1
                    FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.CROSS_FB_METAL -> f2
                    FmAlgorithm.DUAL_STACK_43_21, FmAlgorithm.PARALLEL_4_CARRIER -> f3
                    else -> maxOf(f1, f2)
                }
                val g2 = fmIndexGuard(mod2Target, f3 * modWidth3, effIndex2 + index4 * 0.5)
                guards2[v] = g2

                val g1 = when (patch.algorithm) {
                    FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.RING_MOD_12_3, FmAlgorithm.PARALLEL_4_CARRIER -> 1.0
                    FmAlgorithm.Y_BRANCH_3_TO_12 -> fmIndexGuard(f1, f3 * modWidth3, index1 * fbCarrierBoost + index4 * 0.5)
                    FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.CROSS_FB_METAL -> {
                        val op2EffModHz = f2 * modWidth2 + f3 * minOf(effIndex2 * g2, 4.0) * 0.25
                        fmIndexGuard(f1, op2EffModHz, index1 * fbCarrierBoost)
                    }
                    FmAlgorithm.PARALLEL_23_1 -> fmIndexGuard(f1, f2 * modWidth2, index1 + effIndex2 * g2 * 0.5)
                    FmAlgorithm.DUAL_STACK_43_21 -> fmIndexGuard(f1, f2 * modWidth2, index1)
                }
                guards1[v] = g1

                val g2Relevant = hatClusterPhases != null ||
                    (patch.algorithm != FmAlgorithm.DUAL_STACK_43_21 && patch.algorithm != FmAlgorithm.PARALLEL_4_CARRIER)
                if ((g1 < 1.0 && index1 > 0.01) || (g2Relevant && g2 < 1.0 && effIndex2 > 0.01) ||
                    (guards4[v] < 1.0 && index4 > 0.01) || (fbGuard < 1.0 && rawFbDrive > 0.01)
                ) guardedModulation = true

                val cg = FmSpectralGuard.carrier(outputFundamental(f1, wave1), outputGuardCeiling, outputGuardWidth)
                carrierGuards[v] = cg
                if (cg < 1.0 ||
                    (refined && hasSecondCarrier && op2CarrierGuards[v] < 1.0) ||
                    (refined && hasOp3Carrier && guards3[v] < 1.0) ||
                    (refined && hasOp4Carrier && guards4[v] < 1.0)
                ) anyCarrierGuarded = true

                if (usesRingModulation) {
                    val rg = ((nyquistCeilingHz - (f1 + f2 * width2 + f3 * effIndex2 * g2 * 0.35)) / nyquistRampHz).coerceIn(0.0, 1.0)
                    ringGuards[v] = rg
                    if (rg < 1.0 && index1 > 0.01) guardedModulation = true
                }
            }
        }

        private fun stepFmAndShaping(shakerSwell: Double): Double {
            val modBloom = 1.0 - modAtkEnv
            val transientScale = 1.0 + effTransientBoost * TRANSIENT_INDEX_GAIN * fastModEnv
            val fbTransientScale = 1.0 + effTransientBoost * TRANSIENT_FB_GAIN * fastModEnv
            var fmSignal = 0.0
            val voiceDecay = when (patch.voice) {
                DrumVoice.OPEN_HAT -> openHatFastEnv * 0.30 + carrierEnv * 0.70
                DrumVoice.COWBELL -> cowbellFastEnv * 0.42 + carrierEnv * 0.58
                DrumVoice.SHAKER -> if (usesShakerSwell) shakerSwell else carrierEnv
                else -> carrierEnv
            }
            val voiceFmEnv = env1.carrier(voiceDecay)
            val mod2Level = env3.modulation(mod2Env)
            val op4Level = env4.modulation(op4Env)
            val mod1Decay = fmModEnvelope(useDualSlopeMod, fastModSlopeEnv, mod1Env)
            val effMod1Env = env2.modulation(mod1Decay)
            for (v in 0 until chordCount) {
                val nyquistMod1 = effMod1Idx * guards1[v] * transientScale
                val nyquistMod2 = effMod2Idx * guards2[v] * fbModBoosts[v]
                val nyquistOp4 = effOp4Idx * guards4[v]
                val nyquistFb = effFeedback * feedbackGuards[v] * fbTransientScale
                val fbCarrierBoost = fbCarrierBoosts[v]
                val carrierGuard = carrierGuards[v]
                val bodyGuard = if (refined) carrierGuard else 1.0
                val fn1 = freqNorm1[v]
                val fn2 = freqNorm2[v]
                val fn3 = freqNorm3[v]
                val fn4 = freqNorm4[v]
                val dPhase1 = increments1[v]
                val dPhase2 = increments2[v]
                val dPhase3 = increments3[v]
                val dPhase4 = if (effOp4Idx > 0.0 || patch.algorithm == FmAlgorithm.PARALLEL_4_CARRIER) increments4[v] else 0.0

                val p1 = wrapPhase(op1Phases[v] + dPhase1)
                val p2 = wrapPhase(op2Phases[v] + dPhase2)
                val p3 = if (needOp3) wrapPhase(op3Phases[v] + dPhase3) else 0.0
                val p4 = if (dPhase4 != 0.0) wrapPhase(op4Phases[v] + dPhase4) else 0.0
                op1Phases[v] = p1
                op2Phases[v] = p2
                if (needOp3) op3Phases[v] = p3
                if (dPhase4 != 0.0) op4Phases[v] = p4

                val op4Out = if (!hasOp4Carrier && nyquistOp4 > 0.0 && op4Level > 1e-5) wave(p4, wave4, fn4) * nyquistOp4 * op4Level else 0.0

                // Op3 with DX7 2-sample averaged self-feedback + optional Op4 cascade / Op2 cross-FB
                val fbAvg = feedbackHistory?.average(v) ?: 0.0
                val fbDrive = nyquistFb * fbEnv
                val op3Out = if (needOp3) {
                    val crossMod = if (crossFbHistory != null) {
                        crossFbHistory.average(v) * (effFeedback * fbEnv * fbTransientScale * crossFbGuards[v] * 0.55)
                    } else 0.0
                    val op4IntoOp3 = if (hasOp4Carrier) 0.0 else op4Out * modBloom
                    val y3 = wave(p3 + fbDrive * fbAvg + crossMod + op4IntoOp3, wave3, fn3) * guards3[v]
                    feedbackHistory?.push(v, y3)
                    fbPrev1[v] = y3
                    y3
                } else 0.0

                fmSignal += (when (patch.algorithm) {
                    FmAlgorithm.SERIAL_3_2_1 -> {
                        val op2Out = wave(p2 + nyquistMod2 * mod2Level * modBloom * op3Out, wave2, fn2) * operator2Guards[v]
                        wave(p1 + nyquistMod1 * fbCarrierBoost * effMod1Env * modBloom * op2Out, wave1, fn1) * voiceFmEnv * bodyGuard
                    }
                    FmAlgorithm.PARALLEL_23_1 -> {
                        val op2Out = wave(p2, wave2, fn2) * operator2Guards[v]
                        val modSum = (nyquistMod1 * effMod1Env * op2Out + nyquistMod2 * mod2Level * op3Out) * modBloom
                        wave(p1 + modSum, wave1, fn1) * voiceFmEnv * bodyGuard
                    }
                    FmAlgorithm.DUAL_CARRIER_1_2 -> {
                        val body = wave(p1, wave1, fn1) * voiceFmEnv * 0.78 * bodyGuard
                        val topIndex = nyquistMod1 * modBloom / 3.5
                        val topGain = 1.35 * topIndex / (0.72 + topIndex) * op2CarrierGuards[v]
                        val topEnv = env2.carrier(mod1Decay) * (if (patch.voice == DrumVoice.KICK) 0.34 else 0.45)
                        val topOp2 = wave(p2 + (nyquistMod2 * mod2Level * op3Out) * modBloom, wave2, fn2) *
                            topEnv * topGain
                        body + topOp2
                    }
                    FmAlgorithm.Y_BRANCH_3_TO_12 -> {
                        val subBody = wave(p1 + nyquistMod1 * fbCarrierBoost * effMod1Env * modBloom * op3Out, wave1, fn1) * voiceFmEnv * 0.76 * bodyGuard
                        val edgeDecay = if (patch.voice == DrumVoice.KICK) mod2Env else (voiceFmEnv * 0.35 + mod2Env * 0.65)
                        val edgeScale = if (patch.voice == DrumVoice.KICK) 0.34 else 0.44
                        val topEdge = wave(p2 + (nyquistMod2 * mod2Level * op3Out) * modBloom, wave2, fn2) *
                            env2.carrier(edgeDecay) * edgeScale * op2CarrierGuards[v]
                        subBody + topEdge
                    }
                    FmAlgorithm.RING_MOD_12_3 -> {
                        val op3Mod = op3Out * (nyquistMod2 * 0.45 * mod2Level * modBloom)
                        val carrier = wave(p1 + op3Mod, wave1, fn1) * bodyGuard
                        val ring = wave(p1 + op3Mod * 0.35, wave1, fn1) *
                            wave(p2 - op3Mod * 0.65, wave2, fn2) * operator2Guards[v]
                        val ringDrive = nyquistMod1 * env2.modulation(mod1Env) * modBloom * 0.32
                        val ringAmount = 0.88 * ringDrive / (0.85 + ringDrive) * ringGuards[v]
                        (carrier * (1.0 - ringAmount) + ring * ringAmount) * voiceFmEnv * 0.90
                    }
                    FmAlgorithm.DUAL_STACK_43_21 -> {
                        val op2Out = wave(p2, wave2, fn2) * operator2Guards[v]
                        val stackA = wave(p1 + nyquistMod1 * effMod1Env * modBloom * op2Out, wave1, fn1) * voiceFmEnv * bodyGuard
                        val op3Gain = 0.24 + 0.18 * effMod2Idx / (0.8 + effMod2Idx)
                        val stackB = op3Out * env3.carrier(mod2Env) * op3Gain
                        stackA * 0.68 + stackB
                    }
                    FmAlgorithm.PARALLEL_4_CARRIER -> {
                        val c1 = wave(p1, wave1, fn1) * voiceFmEnv * bodyGuard
                        val c2Gain = 0.22 + 0.28 * effMod1Idx / (0.8 + effMod1Idx)
                        val c2 = wave(p2, wave2, fn2) * env2.carrier(mod1Decay) * op2CarrierGuards[v] * c2Gain
                        val op3Gain = 0.24 + 0.18 * effMod2Idx / (0.8 + effMod2Idx)
                        val c3 = op3Out * env3.carrier(mod2Env) * op3Gain
                        val c4Gain = 0.20 + 0.12 * effOp4Idx / (0.6 + effOp4Idx)
                        val c4 = wave(p4, wave4, fn4) * env4.carrier(op4Env) * guards4[v] * c4Gain
                        (c1 * 0.58 + c2 + c3 + c4) * 0.92
                    }
                    FmAlgorithm.CROSS_FB_METAL -> {
                        val op2Out = wave(p2 + nyquistMod2 * mod2Level * modBloom * op3Out, wave2, fn2) * operator2Guards[v]
                        crossFbHistory?.push(v, op2Out)
                        wave(p1 + nyquistMod1 * fbCarrierBoost * effMod1Env * modBloom * op2Out, wave1, fn1) * voiceFmEnv * bodyGuard
                    }
                }) * (if (refined) 1.0 else carrierGuard)
            }
            fmSignal *= chordNorm

            // 6-Oscillator Chladni Bronze Cross-FM Network for CLOSED_HAT / OPEN_HAT / CYMBAL
            if (hatClusterPhases != null && metalRatios != null) {
                val baseInc = hatBaseInc
                val c0 = wrapPhase(hatClusterPhases[0] + baseInc)
                val c1 = wrapPhase(hatClusterPhases[1] + baseInc * metalRatios[1])
                val c2 = wrapPhase(hatClusterPhases[2] + baseInc * metalRatios[2])
                val c3 = wrapPhase(hatClusterPhases[3] + baseInc * metalRatios[3])
                val c4 = wrapPhase(hatClusterPhases[4] + baseInc * metalRatios[4])
                val c5 = wrapPhase(hatClusterPhases[5] + baseInc * metalRatios[5])
                hatClusterPhases[0] = c0; hatClusterPhases[1] = c1; hatClusterPhases[2] = c2
                hatClusterPhases[3] = c3; hatClusterPhases[4] = c4; hatClusterPhases[5] = c5
                // Micro-phase diffusion dissolves static metallic ringing into silky B20 bronze shimmer
                val diffJitter = (diffusion?.next() ?: random.nextSignedDouble()) * (if (isCymbal) 0.11 else 0.07) * (0.35 + 0.65 * mod2Env)
                val pm = fbPrev1[0] * modBloom * (effMod2Idx * guards2[0] * mod2Env * 0.18 + effFeedback * feedbackGuards[0] * fbEnv * 0.30).coerceAtMost(1.8)
                val s0 = SynthAudioCommon.fastSinRad(c0 + pm)
                val s1 = SynthAudioCommon.fastSinRad(c1 - pm * 0.80)
                val upperMetal = when {
                    !refined -> 1.0
                    isCymbal -> .10 + .90 * (cymbalHighEnv / voiceDecay.coerceAtLeast(1e-8)).coerceIn(0.0, 1.0)
                    patch.voice == DrumVoice.CLOSED_HAT -> .74 + .26 * voiceDecay.coerceIn(0.0, 1.0)
                    else -> 1.0
                }
                val clusterLow = s0 * 0.85 + s1 * 0.90 +
                        SynthAudioCommon.fastSinRad(c2 + s0 * 1.05 + pm * 0.50) +
                        SynthAudioCommon.fastSinRad(c3 - s1 * 0.92 + diffJitter)
                val metal4 = SynthAudioCommon.fastSinRad(c4 + s0 * 0.82 - s1 * 0.68)
                val metal5 = SynthAudioCommon.fastSinRad(c5 - s0 * 0.88 + pm * 0.38 - diffJitter)
                val cluster = (clusterLow + metal4 * upperMetal + metal5 * upperMetal) * (1.0 / 5.75) * voiceFmEnv
                val plateBloom = crashAttack?.plate ?: 1.0
                val clusterMix = (if (isCymbal) 0.58 else 0.62) * hatClusterGuard
                fmSignal = (fmSignal * (1.0 - (if (isCymbal) 0.46 else 0.50) * hatClusterGuard) + cluster * clusterMix * plateBloom)
            }

            if (hatFmHpf != null) {
                val hp1 = hatFmHpf.processHighPass(fmSignal)
                val hp2 = hatFmHpf2?.processHighPass(hp1) ?: hp1
                val bronze = hatBronzeBpf?.processBandPass(hp2) ?: 0.0
                fmSignal = if (isCymbal) {
                    hp2 * 0.72 + bronze * 0.34
                } else if (isHat) {
                    hp2 * 0.80 + bronze * 0.30
                } else {
                    hp2 * 1.05
                }
            } else if (cowbellBpf != null) {
                // Phase-coherent secondary trapezoidal cowbell mouth mode (1.4815x, classic 540/800 Hz pair)
                val bellMouth2 = SynthAudioCommon.fastSinRad(cowbellMode2Phase + 0.32 * mod1Env * SynthAudioCommon.fastSinRad(op3Phases[0])) *
                    voiceFmEnv * 0.34 * bellMouth2Guard
                val bellRaw = fmSignal * 0.80 + bellMouth2
                val hpCow = cowbellHpf?.processHighPass(bellRaw) ?: bellRaw
                fmSignal = cowbellBpf.processBandPass(hpCow) * 0.82 + hpCow * 0.36
            } else if (snareFmHpf != null) {
                // Phase-coherent 2-mode Bessel drumhead fundamental (J01 + J11=1.593) + high-passed chaotic FM wire sidebands
                val shellPm = 0.58 * SynthAudioCommon.fastSinRad(op2Phases[0]) * snareShellEnv
                val snareShell = (SynthAudioCommon.fastSinRad(op1Phases[0] + shellPm) * 0.76 +
                    SynthAudioCommon.fastSinRad(snareShellPhase + shellPm * 0.65) * 0.26 * mod1Env) * snareShellEnv * carrierGuards[0]
                val hpWires = snareFmHpf.processHighPass(fmSignal)
                val fmWires = hpWires * 0.74 + fmSignal * 0.26
                fmSignal = snareShell * shellGain + fmWires * 0.62 * wireGain
            } else if (isTom) {
                // Phase-coherent 1.593x Bessel second drumhead mode for rounder acoustic-FM toms
                val tomMode11 = SynthAudioCommon.fastSinRad(snareShellPhase) * 0.16 * snareShellEnv * carrierGuards[0]
                fmSignal = fmSignal * 0.90 + tomMode11
            }

            // Delay-compensated dual-tap Volca-style physical waveguide resonator comb on RIMSHOT / COWBELL
            if (resCombBuf != null) {
                val bufSize = resCombBuf.size
                var r0 = resCombIdx - resCombInt
                if (r0 < 0) r0 += bufSize
                var r1 = r0 - 1
                if (r1 < 0) r1 += bufSize
                var r2 = resCombIdx - resCombTap2
                if (r2 < 0) r2 += bufSize
                val delayed1 = resCombBuf[r0] * (1.0 - resCombFrac) + resCombBuf[r1] * resCombFrac
                val delayed = delayed1 * 0.74 - resCombBuf[r2] * 0.26
                resCombLp += resCombLpAlpha * (delayed - resCombLp)
                resCombBuf[resCombIdx] = (fmSignal + resCombLp * resCombFeedback).coerceIn(-2.0, 2.0)
                if (++resCombIdx == bufSize) resCombIdx = 0
                fmSignal = if (isCowbell) {
                    fmSignal * 0.84 + resCombLp * 0.20
                } else {
                    fmSignal * 0.80 + resCombLp * 0.28
                }
            }
            return fmSignal
        }

        private fun stepNoiseAndClicks(tick: Int, t: Double, fmSignal: Double, shakerSwell: Double): Double {
            clapBurstGate = 1.0
            val nEnv = if (isClap) {
                val bStart = clapBurstStart!!
                val bEnv = clapBurstEnv!!
                val bStarted = clapBurstStarted!!
                var bursts = 0.0
                for (b in 0..3) {
                    if (t >= bStart[b]) {
                        if (!bStarted[b]) {
                            bStarted[b] = true
                            bEnv[b] = 1.0
                            if (b == 3) noiseEnv = 1.0
                        }
                        // Drop the exponential tail below -180 dB before it can become subnormal.
                        if (bEnv[b] > 1e-9) {
                            bursts += bEnv[b] * 0.72
                            bEnv[b] *= clapBurstStep
                        }
                    }
                }
                val tailFollow = if (t >= bStart[3]) 0.55 * noiseEnv else 0.0
                clapBurstGate = (bursts + tailFollow).coerceIn(0.0, 1.0)
                minOf(bursts + if (t >= bStart[3]) 0.50 * noiseEnv else 0.0, 1.15)
            } else if (usesShakerSwell) shakerSwell else noiseEnv

            val noiseSig = if (noiseMix > 0.0) {
                val rawNoise = if (nEnv <= 1e-5) 0.0 else if (excitation != null) excitation.next() * nEnv
                    else random.nextSignedDouble() * nEnv * noiseOversampleGain
                val white = contact?.process(rawNoise) ?: rawNoise
                lowNoise += hpAlpha * (white - lowNoise)
                val hpNoise = white - lowNoise
                if (snareWireBpf != null) {
                    val shellRattleMod = (1.0 - 0.42 * snareImpactEnv) * (1.0 + 0.24 * SynthAudioCommon.fastSinRad(op1Phases[0]))
                    val wireAir = snareWireAirHpf!!.processHighPass(hpNoise) * 0.24
                    (snareWireBpf.processBandPass(hpNoise) * 0.56 + hpNoise * 0.42 + wireAir) * shellRattleMod * wireGain
                } else if (cymWashBpf != null) {
                    val washBody = cymWashBpf.processBandPass(hpNoise) * 0.46
                    val washAir = hatAirHpf!!.processHighPass(hpNoise) * 0.52
                    val crashSwell = crashAttack?.wash ?: 1.0
                    (hpNoise * 0.54 + washBody + washAir * (if (refined) .30 + .70 * cymbalHighEnv else 1.0)) * crashSwell
                } else if (hatAirHpf != null) {
                    hpNoise * 0.68 + hatAirHpf.processHighPass(hpNoise) * 0.48
                } else hpNoise
            } else 0.0

            var hatStickTap = 0.0
            var stickSnap = 0.0
            var kickClick = 0.0
            var cowbellStickTap = 0.0
            if (tick < stickEndTick) {
                if ((isHat || isCymbal) && patch.articulation != VoiceArticulation.PEDAL && t < 0.0016) {
                    val win = 0.5 * (1.0 + SynthAudioCommon.fastSinRad(PI * t / 0.0016 + HALF_PI))
                    val tapGain = if (isRide) 0.16 else if (isCymbal) 0.11 else 0.13
                    hatStickTap = SynthAudioCommon.fastSinRad(TWO_PI * hatStickHz * t) * win * tapGain * dynamic
                } else if (isSnare && t < 0.0022) {
                    val win = 0.5 * (1.0 + SynthAudioCommon.fastSinRad(PI * t / 0.0022 + HALF_PI))
                    stickSnap = SynthAudioCommon.fastSinRad(TWO_PI * 2200.0 * t) * win * stickSnapGain
                } else if (patch.voice == DrumVoice.KICK && pitchSweepSemi > 4.0 && t < 0.00065) {
                    val win = SynthAudioCommon.fastSinRad(PI * t / 0.00065)
                    kickClick = SynthAudioCommon.fastSinRad(TWO_PI * kickClickHz * t) * win * 0.16 * dynamic
                } else if (isCowbell && t < 0.0014) {
                    val win = 0.5 * (1.0 + SynthAudioCommon.fastSinRad(PI * t / 0.0014 + HALF_PI))
                    cowbellStickTap = SynthAudioCommon.fastSinRad(TWO_PI * cowbellStickHz * t) * win * 0.14 * dynamic * dynamic
                }
            }

            return if (isClap) {
                val gatedFm = fmSignal * (0.12 + 0.88 * clapBurstGate)
                val combined = gatedFm * (1.0 - noiseMix * 0.50) + noiseSig * noiseMix
                (clapBpf1!!.processBandPass(combined) * 0.95 + clapBpf2!!.processBandPass(combined) * 0.62) + combined * 0.18
            } else if (isShaker) {
                fmSignal * (1.0 - noiseMix * 0.65) * 0.68 + noiseSig * noiseMix * 1.15
            } else if (isHat || isCymbal) {
                fmSignal * (1.0 - noiseMix * 0.58) + noiseSig * noiseMix * 1.28 + hatStickTap
            } else {
                fmSignal * (1.0 - noiseMix * 0.55) + noiseSig * noiseMix + stickSnap + kickClick + cowbellStickTap
            }
        }
    }
}
