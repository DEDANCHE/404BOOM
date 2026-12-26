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

    private fun evalOperatorWave(phase: Double, wf: FmOperatorWaveform, freqNorm: Double): Double {
        return when (wf) {
            FmOperatorWaveform.SINE -> SynthAudioCommon.fastSinRad(phase)
            FmOperatorWaveform.HALF_SINE -> {
                val s = SynthAudioCommon.fastSinRad(phase)
                val eps = (0.002 + freqNorm * 0.65).coerceIn(0.002, 0.16)
                val rectified = 0.5 * (s + sqrt(s * s + eps * eps))
                val e2 = eps * eps
                val mean = 0.3183098861837907 * (1.0 + 0.5 * e2 * (ln(4.0 / eps) - 0.5 + 0.125 * e2))
                (rectified - mean) * 1.48
            }
            FmOperatorWaveform.ABS_SINE -> {
                val s = SynthAudioCommon.fastSinRad(phase)
                val eps = (0.002 + freqNorm * 0.70).coerceIn(0.002, 0.18)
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
        for (n in 1..4) {
            val harmonic = 2 * n
            val taper = ((0.44 - harmonic * freqNorm) / 0.08).coerceIn(0.0, 1.0)
            if (taper == 0.0) break
            even -= cosHarm * taper / (harmonic * harmonic - 1.0)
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
        return OfflineFloatAdmission.run { renderModern(patch.validated(), velocity, rate, checked, frames) }
    }

    private fun renderModern(
        patch: FmDrumPatch, velocity: Int, rate: Int, checked: () -> Unit, prefixFrames: Int? = null
    ): FloatArray {
        val renderFrames = prefixFrames?.let { if (rate == SAMPLE_RATE) it + PREVIEW_ATTACK_LOOKAHEAD else it }
        val master = OfflineRenderRate.at(OfflineRenderRate.HIGH) {
            FloatRenderCapture.captureNative {
                FmSession(patch.validated(), velocity, checked, floatOnly = true, frameLimit = renderFrames?.times(2)).execute()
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
            patch.algorithm == FmAlgorithm.Y_BRANCH_3_TO_12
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
        val modRateScale = (1.18 - 0.18 * dynamic).coerceIn(0.95, 1.18)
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
        val chordMultipliers = (if (chordSteps.isEmpty()) listOf(0) else chordSteps)
            .map { FmPitchRatio.at(it.toDouble()) }.toDoubleArray()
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
            isHat
        val oversample = if (!OfflineRenderRate.isInteractivePreview && (
            (patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.55) ||
            (effMod1Idx + effMod2Idx + effOp4Idx) > 4.2 ||
            (op3Active && effFeedback > 0.55)
        )) 4 else 2
        val oversampleMask = oversample - 1
        val oversampleShift = if (oversample == 4) 2 else 1
        val renderRate = offlineRate * oversample

        // Yamaha OPN2 / DX7 DT1 micro-detune multipliers (strictly 1.0 on KICK fundamental)
        val effDetuneCents = if (explicitDetuneCents > 0.0) {
            explicitDetuneCents
        } else if (patch.voice != DrumVoice.KICK && patch.algorithm in setOf(
                FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.RING_MOD_12_3
            )
        ) {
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
        } else if (patch.voice in setOf(DrumVoice.KICK, DrumVoice.TOM, DrumVoice.RIMSHOT)) {
            0.22 * dynamic
        } else 0.0

        val topDecay = when (patch.algorithm) {
            FmAlgorithm.DUAL_CARRIER_1_2 -> if (effMod1Idx > 0.0) mod1DecaySec * modRateScale else 0.0
            FmAlgorithm.Y_BRANCH_3_TO_12 -> mod2DecaySec * modRateScale
            else -> 0.0
        }
        val useMetallicEr = patch.voice == DrumVoice.CYMBAL ||
            patch.voice == DrumVoice.COWBELL ||
            (patch.voice == DrumVoice.PERC && carrierHz > 360.0 && decaySec > 0.22)
        val bellDecay = if (patch.articulation == VoiceArticulation.RIDE) (decaySec * 0.55).coerceIn(0.10, 0.28) else 0.0
        val tailDecay = maxOf(decaySec, topDecay, if (noiseMix > 0.0) noiseDecaySec else 0.0, bellDecay)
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
        val useDualSlopeMod = patch.voice in setOf(DrumVoice.KICK, DrumVoice.TOM, DrumVoice.PERC, DrumVoice.COWBELL)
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

        val op1Phases = DoubleArray(chordCount) { startPhaseRad }
        val op2Phases = DoubleArray(chordCount)
        val op3Phases = DoubleArray(chordCount)
        val op4Phases = DoubleArray(chordCount)
        val fbPrev1 = DoubleArray(chordCount)
        val feedbackDelaySamples = ((renderRate * 2.0 / 96000.0).roundToInt()).coerceAtLeast(1)
        val feedbackHistory = FmFeedbackHistory(chordCount, feedbackDelaySamples)

        val hpAlpha = 1.0 - exp(-TWO_PI * noiseHpHz / renderRate)
        var lowNoise = 0.0

        // Dual-stage 24 dB/oct Elektron Digitone multimode resonant filter when resonance or sweep is active
        val use24DbFilter = if (refined) patch.filterStages == 2 else resonanceQ > 1.65 || abs(filterEnvSemi) > 8.0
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
        val snareShellStep = exp(-dt / (decaySec * (if (isTom) 0.42 else 0.48)).coerceIn(0.032, 0.14))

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

        val clapBurstStart = DoubleArray(4) { b ->
            if (isClap && b > 0) {
                (b * 0.0115 + clapRandom.nextDouble(-0.0016, 0.0016)).coerceAtLeast(0.0)
            } else {
                b * 0.0115
            }
        }
        val clapBurstEnv = DoubleArray(4)
        val clapBurstStarted = BooleanArray(4)
        val clapBurstStep = exp(-dt / 0.0042)

        private fun opWidth(waveform: FmOperatorWaveform) = when (waveform) {
            FmOperatorWaveform.SINE, FmOperatorWaveform.FEEDBACK_SAW -> 1.0
            FmOperatorWaveform.HALF_SINE, FmOperatorWaveform.ABS_SINE -> 2.0
        }
        private fun modWidth(waveform: FmOperatorWaveform) = when (waveform) {
            FmOperatorWaveform.SINE -> 1.0
            FmOperatorWaveform.HALF_SINE, FmOperatorWaveform.FEEDBACK_SAW -> 1.45
            FmOperatorWaveform.ABS_SINE -> 1.65
        }
        val width2 = opWidth(wave2)
        val width3 = opWidth(wave3)
        val width4 = opWidth(wave4)
        val modWidth2 = modWidth(wave2)
        val modWidth3 = modWidth(wave3)
        val modWidth4 = modWidth(wave4)
        private fun outputFundamental(frequency: Double, wave: FmOperatorWaveform): Double =
            if (refined && wave == FmOperatorWaveform.ABS_SINE) 2.0 * frequency else frequency

        private fun wave(phase: Double, waveform: FmOperatorWaveform, rate: Double): Double =
            if (refined && (waveform == FmOperatorWaveform.ABS_SINE || waveform == FmOperatorWaveform.HALF_SINE))
                rectifiedOperator(phase, rate, waveform == FmOperatorWaveform.ABS_SINE)
            else evalOperatorWave(phase, waveform, rate)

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

        val freqNorm1 = DoubleArray(chordCount)
        val freqNorm2 = DoubleArray(chordCount)
        val freqNorm3 = DoubleArray(chordCount)
        val freqNorm4 = DoubleArray(chordCount)
        val increments1 = DoubleArray(chordCount)
        val increments2 = DoubleArray(chordCount)
        val increments3 = DoubleArray(chordCount)
        val increments4 = DoubleArray(chordCount)
        val guards1 = DoubleArray(chordCount)
        val guards2 = DoubleArray(chordCount)
        val guards3 = DoubleArray(chordCount)
        val guards4 = DoubleArray(chordCount)
        val feedbackGuards = DoubleArray(chordCount)
        val fbModBoosts = DoubleArray(chordCount) { 1.0 }
        val fbCarrierBoosts = DoubleArray(chordCount) { 1.0 }
        val carrierGuards = DoubleArray(chordCount)
        val operator2Guards = DoubleArray(chordCount)
        val op2CarrierGuards = DoubleArray(chordCount)
        val ringGuards = DoubleArray(chordCount)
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
            if (modAtkEnv <= 2.7755575615628914e-17) modAtkEnv = 0.0
            env1.settleAttack()
            env2.settleAttack()
            env3.settleAttack()
            env4.settleAttack()
        }

        fun execute(): ShortArray {
            for (i in 0 until length * oversample) {
                RenderCancellation.checkpoint(i)
                if ((i and 1023) == 0) {
                    checked()
                    settleEnvelopes()
                }
                val t = i * dt

                if ((i and oversampleMask) == 0) updateControlStep()
                if (isSnare || isTom) snareShellPhase = wrapPhase(snareShellPhase + dPhase1Base * 1.593)
                if (isCowbell) cowbellMode2Phase = wrapPhase(cowbellMode2Phase + dPhase1Base * 1.4815 * op2DetuneMult)
                val shakerSwell = if (usesShakerSwell) {
                    val x = t / shakerPeakSec
                    val swell = if (x > 0.0) x * (0.35 + 0.65 * sqrt(x)) * exp(1.35 * (1.0 - x)) else 0.0
                    swell.coerceIn(0.0, 1.0)
                } else 0.0
                val fmSignal = stepFmAndShaping(i, shakerSwell)
                val rawMixed = stepNoiseAndClicks(i, t, fmSignal, shakerSwell)

                val stage1 = resonantSvf1.process(rawMixed)
                val filterOutput = if (resonantSvf2 != null) {
                    resonantSvf2.process(FastDspMath.fastTanh(stage1 * 1.12) / 1.12)
                } else stage1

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
                val attack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * t * invAttackSeconds)) else 1.0
                val release = tail.fade(frame)
                val punch = SynthAudioCommon.transientMultiplier(t, transientPunch, 0.015, 0f)
                if (postChain.step(i, voiceRefinement.process(preChain, t, instHz) * headroomScale, attack * release * level * velGain * punch)) {
                    val limited = postChain.outputSample
                    if (pcm != null) pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                    val sweepPending = anyCarrierGuarded && abs(pitchSweepSemi) * pitchEnv > 0.01
                    val fmAlive = carrierEnv > 1e-4 ||
                        (patch.algorithm == FmAlgorithm.DUAL_CARRIER_1_2 && effMod1Idx > 0.0 && mod1Env > 1e-4) ||
                        (patch.algorithm == FmAlgorithm.Y_BRANCH_3_TO_12 && mod2Env > 1e-4)
                    if (frameLimit == null && tail.shouldStop(frame, pcm?.get(frame) ?: 0) && !sweepPending && !(guardedModulation && fmAlive)) {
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

        private fun updateControlStep() {
            val totalSemi = pitchSweepSemi * pitchEnv + kickWhipSemi * fastPitchEnv
            val pitchMult = FmPitchRatio.at(totalSemi)
            pitchEnv *= pitchControlStep
            fastPitchEnv *= fastPitchControlStep
            if (isSnare) snareImpactEnv *= snareImpactControlStep

            instHz = (carrierHz * pitchMult).coerceIn(20.0, 20000.0)
            dPhase1Base = TWO_PI * instHz / renderRate

            if (filterEnvSemi != 0.0) {
                val fMult = FmPitchRatio.at(filterEnvSemi * filterEnv)
                filterEnv *= filterControlStep
                val targetCut = (baseCutoff * fMult).coerceIn(120.0, 18000.0)
                if (abs(targetCut - lastSvfCutoff) > maxOf(1.0, lastSvfCutoff * 0.004)) {
                    resonantSvf1.setCutoff(targetCut)
                    resonantSvf2?.setCutoff((targetCut * 1.15).coerceAtMost(18000.0))
                    lastSvfCutoff = targetCut
                }
            }
            if (hatClusterPhases != null) {
                val hatBaseHz = if (refined && isHat && patch.metalBaseHz > 0f) patch.metalBaseHz.toDouble() else if (isCymbal) {
                    (instHz * 1.95).coerceIn(1350.0, 2600.0)
                } else {
                    (instHz * 2.65).coerceIn(2100.0, 3500.0)
                }
                hatBaseInc = TWO_PI * hatBaseHz / renderRate
                hatClusterGuard = ((renderRate * 0.38 - hatBaseHz * 3.482) / (renderRate * 0.08)).coerceIn(0.0, 1.0)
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
            val hasTransientShear = !isHat && patch.voice != DrumVoice.CYMBAL && patch.voice != DrumVoice.SHAKER
            val shear2 = if (hasTransientShear) 1.0 + 0.14 * effTransientBoost * fastPitchEnv else 1.0
            val shear3 = if (hasTransientShear) 1.0 + 0.22 * effTransientBoost * fastPitchEnv else 1.0
            for (v in 0 until chordCount) {
                val f1 = instHz * chordMultipliers[v]
                val f2 = (if (mod1FixedHz > 0.0) mod1FixedHz else f1 * mod1Ratio * shear2) * op2DetuneMult
                val f3 = (if (mod2FixedHz > 0.0) mod2FixedHz else f1 * mod2Ratio * shear3) * op3DetuneMult
                val f4 = (if (op4FixedHz > 0.0) op4FixedHz else f1 * op4Ratio) * op4DetuneMult
                freqNorm1[v] = f1 / renderRate
                freqNorm2[v] = f2 / renderRate
                freqNorm3[v] = f3 / renderRate
                freqNorm4[v] = f4 / renderRate
                increments1[v] = TWO_PI * f1 / renderRate
                increments2[v] = TWO_PI * f2 / renderRate
                increments3[v] = TWO_PI * f3 / renderRate
                increments4[v] = TWO_PI * f4 / renderRate
                val op2Guard = operatorGuard(f2, width2)
                operator2Guards[v] = op2Guard
                if (hasSecondCarrier) {
                    op2CarrierGuards[v] = op2Guard *
                        FmSpectralGuard.carrier(outputFundamental(f2, wave2), outputGuardCeiling, outputGuardWidth)
                }
                guards3[v] = operatorGuard(f3, width3)
                guards4[v] = operatorGuard(f4, width4) * fmIndexGuard(f3, f4 * modWidth4, index4)

                val fbGuard = fmIndexGuard(f3, f3 * modWidth3 * 1.5, rawFbDrive * 1.8)
                feedbackGuards[v] = fbGuard
                val fbDriveSafe = rawFbDrive * fbGuard
                val fbModBoost = (1.0 + 1.45 * fbDriveSafe).coerceAtMost(3.0)
                val fbCarrierBoost = (1.0 + 0.75 * fbDriveSafe).coerceAtMost(2.1)
                fbModBoosts[v] = fbModBoost
                fbCarrierBoosts[v] = fbCarrierBoost

                val effIndex2 = index2 * fbModBoost
                val mod2Target = when (patch.algorithm) {
                    FmAlgorithm.PARALLEL_23_1 -> f1
                    FmAlgorithm.DUAL_CARRIER_1_2 -> f2
                    else -> maxOf(f1, f2)
                }
                val g2 = fmIndexGuard(mod2Target, f3 * modWidth3, effIndex2 + index4 * 0.5)
                guards2[v] = g2

                val g1 = when (patch.algorithm) {
                    FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.RING_MOD_12_3 -> 1.0
                    FmAlgorithm.Y_BRANCH_3_TO_12 -> fmIndexGuard(f1, f3 * modWidth3, index1 * fbCarrierBoost + index4 * 0.5)
                    FmAlgorithm.SERIAL_3_2_1 -> {
                        val op2EffModHz = f2 * modWidth2 + f3 * minOf(effIndex2 * g2, 4.0) * 0.25
                        fmIndexGuard(f1, op2EffModHz, index1 * fbCarrierBoost)
                    }
                    FmAlgorithm.PARALLEL_23_1 -> fmIndexGuard(f1, f2 * modWidth2, index1 + effIndex2 * g2 * 0.5)
                }
                guards1[v] = g1

                if ((g1 < 1.0 && index1 > 0.01) || (g2 < 1.0 && effIndex2 > 0.01) ||
                    (guards4[v] < 1.0 && index4 > 0.01) || (fbGuard < 1.0 && rawFbDrive > 0.01)
                ) guardedModulation = true

                val cg = FmSpectralGuard.carrier(outputFundamental(f1, wave1), outputGuardCeiling, outputGuardWidth)
                carrierGuards[v] = cg
                if (cg < 1.0 || (refined && hasSecondCarrier && op2CarrierGuards[v] < 1.0)) anyCarrierGuarded = true

                if (usesRingModulation) {
                    val rg = ((nyquistCeilingHz - (f1 + f2 * width2 + f3 * effIndex2 * g2 * 0.35)) / nyquistRampHz).coerceIn(0.0, 1.0)
                    ringGuards[v] = rg
                    if (rg < 1.0 && index1 > 0.01) guardedModulation = true
                }
            }
        }

        private fun stepFmAndShaping(tick: Int, shakerSwell: Double): Double {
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
                val dPhase4 = if (effOp4Idx > 0.0) increments4[v] else 0.0

                val p1 = wrapPhase(op1Phases[v] + dPhase1)
                val p2 = wrapPhase(op2Phases[v] + dPhase2)
                val p3 = wrapPhase(op3Phases[v] + dPhase3)
                val p4 = wrapPhase(op4Phases[v] + dPhase4)
                op1Phases[v] = p1
                op2Phases[v] = p2
                op3Phases[v] = p3
                op4Phases[v] = p4

                val op4Out = if (nyquistOp4 > 0.0 && op4Level > 1e-5) wave(p4, wave4, fn4) * nyquistOp4 * op4Level else 0.0

                // Op3 with DX7 2-sample averaged self-feedback + optional Op4 cascade
                val fbAvg = feedbackHistory.average(v)
                val fbDrive = nyquistFb * fbEnv
                val op3Out = wave(p3 + fbDrive * fbAvg + op4Out * modBloom, wave3, fn3) * guards3[v]
                feedbackHistory.push(v, op3Out)
                fbPrev1[v] = op3Out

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
                        val edgeEnv = if (patch.voice == DrumVoice.KICK) mod2Env * 0.34 else (voiceFmEnv * 0.35 + mod2Env * 0.65) * 0.44
                        val topEdge = wave(p2 + (nyquistMod2 * mod2Level * op3Out) * modBloom, wave2, fn2) *
                            env2.carrier(edgeEnv) * op2CarrierGuards[v]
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
                val upperMetal = if (refined && isCymbal) .14 + .86 * (cymbalHighEnv / voiceDecay.coerceAtLeast(1e-8)).coerceAtMost(1.0) else 1.0
                val clusterLow = s0 * 0.85 + s1 * 0.90 +
                        SynthAudioCommon.fastSinRad(c2 + s0 * 1.05 + pm * 0.50) +
                        SynthAudioCommon.fastSinRad(c3 - s1 * 0.92 + diffJitter)
                val metal4 = SynthAudioCommon.fastSinRad(c4 + s0 * 0.82 - s1 * 0.68)
                val metal5 = SynthAudioCommon.fastSinRad(c5 - s0 * 0.88 + pm * 0.38 - diffJitter)
                val cluster = (clusterLow + metal4 * upperMetal + metal5 * upperMetal) * (1.0 / 5.75) * voiceFmEnv
                val plateBloom = crashAttack?.plateAt(tick) ?: 1.0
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
                    voiceFmEnv * 0.34 * operator2Guards[0]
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
                var bursts = 0.0
                for (b in 0..3) {
                    if (t >= clapBurstStart[b]) {
                        if (!clapBurstStarted[b]) {
                            clapBurstStarted[b] = true
                            clapBurstEnv[b] = 1.0
                            if (b == 3) noiseEnv = 1.0
                        }
                        bursts += clapBurstEnv[b] * 0.72
                        clapBurstEnv[b] *= clapBurstStep
                    }
                }
                val tailFollow = if (t >= clapBurstStart[3]) 0.55 * noiseEnv else 0.0
                clapBurstGate = (bursts + tailFollow).coerceIn(0.0, 1.0)
                minOf(bursts + if (t >= clapBurstStart[3]) 0.50 * noiseEnv else 0.0, 1.15)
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
                    val crashSwell = crashAttack?.washAt(tick) ?: 1.0
                    (hpNoise * 0.54 + washBody + washAir * (if (refined) .30 + .70 * cymbalHighEnv else 1.0)) * crashSwell
                } else if (hatAirHpf != null) {
                    hpNoise * 0.68 + hatAirHpf.processHighPass(hpNoise) * 0.48
                } else hpNoise
            } else 0.0

            val hatStickTap = if ((isHat || isCymbal) && patch.articulation != VoiceArticulation.PEDAL && t < 0.0016) {
                val win = 0.5 * (1.0 + cos(PI * t / 0.0016))
                val tapGain = if (isRide) 0.16 else if (isCymbal) 0.11 else 0.13
                SynthAudioCommon.fastSinRad(TWO_PI * hatStickHz * t) * win * tapGain * dynamic
            } else 0.0

            val stickSnap = if (isSnare && t < 0.0022) {
                val win = 0.5 * (1.0 + cos(PI * t / 0.0022))
                SynthAudioCommon.fastSinRad(TWO_PI * 2200.0 * t) * win * stickSnapGain
            } else 0.0

            val kickClick = if (patch.voice == DrumVoice.KICK && pitchSweepSemi > 4.0 && t < 0.00065) {
                val win = SynthAudioCommon.fastSinRad(PI * t / 0.00065)
                SynthAudioCommon.fastSinRad(TWO_PI * kickClickHz * t) * win * 0.16 * dynamic
            } else 0.0

            val cowbellStickTap = if (isCowbell && t < 0.0014) {
                val win = 0.5 * (1.0 + cos(PI * t / 0.0014))
                SynthAudioCommon.fastSinRad(TWO_PI * cowbellStickHz * t) * win * 0.14 * dynamic * dynamic
            } else 0.0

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
