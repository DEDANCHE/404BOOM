package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/**
 * Pure Kotlin spectral additive drum & metallic percussion renderer for `[ADD]`.
 */
object AdditiveVoiceRenderer {
    private val SAMPLE_RATE get() = OfflineRenderRate.current
    private const val TWO_PI = 2.0 * PI
    private const val MAX_PARTIALS = 24

    // True minor-third bronze church / drill bell eigenmodes (Prime, Minor-3rd Tierce, 5th Quint, Nominal...)
    private val BELL_CHURCH_RATIOS = doubleArrayOf(
        1.000, 1.189, 1.498, 2.000, 2.515, 2.997,
        3.556, 4.000, 4.756, 5.404, 6.082, 6.784
    )

    // Chladni circular bronze plate eigenmodes for cymbals, hi-hats, and temple gongs
    private val PLATE_CYMBAL_RATIOS = doubleArrayOf(
        1.000, 1.342, 1.665, 2.138, 2.511, 2.936,
        3.412, 3.889, 4.462, 5.091, 5.784, 6.492
    )

    // 2D Circular Bessel membrane eigenmodes normalized to J01 for drum shells
    private val BESSEL_DRUM_RATIOS = doubleArrayOf(
        1.000, 1.593, 2.135, 2.295, 2.652, 2.917,
        3.155, 3.599, 4.059, 4.601, 5.136, 5.654
    )

    // Euler–Bernoulli free-free wooden bar eigenmodes for hollow chimes / marimba blocks
    private val WOOD_BAR_RATIOS = doubleArrayOf(
        1.000, 2.756, 5.404, 8.933, 13.344, 18.637
    )

    fun spectralNormScale(energySumSq: Double): Double =
        if (energySumSq > 1e-12) 0.56 / sqrt(energySumSq) else 0.56

    // Hammond drawbar harmonic emphasis for HARMONIC_ORGAN
    private val DRAWBAR_WEIGHTS = doubleArrayOf(
        1.00, 0.78, 0.64, 0.56, 0.38, 0.44, 0.24, 0.36
    )

    fun render(patch: AdditiveDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = additiveCancellation(checkCancelled)
        checked()
        val validated = patch.validated()
        if (velocity <= 0 || validated.level <= 0f) {
            checked()
            return ShortArray(SAMPLE_RATE / 10)
        }
        return AdditiveSession(validated, velocity, checked).execute()
    }

    fun renderFloat(patch: AdditiveDrumPatch, velocity: Int, checkCancelled: () -> Unit): FloatArray {
        val checked = additiveCancellation(checkCancelled)
        checked()
        val validated = patch.validated()
        if (velocity <= 0 || validated.level <= 0f) return FloatArray(SAMPLE_RATE / 10)
        return FloatRenderCapture.captureNative { AdditiveSession(validated, velocity, checked, floatOnly = true).execute() }
    }

    private class AdditiveSession(
        private val patch: AdditiveDrumPatch,
        velocity: Int,
        private val checked: () -> Unit,
        private val floatOnly: Boolean = false
    ) {
        val rng = FastAudioRng(patch.seed.toLong() xor 0x6A09E667F3BCC909L)
        val noiseRng = FastAudioRng(patch.seed.toLong() xor 0x3C6EF372FE94F82BL)
        val clapRng = FastAudioRng(patch.seed.toLong() xor 0x13198A2E03707344L)
        val baseHz = patch.fundamentalHz.bounded(140f, 28f, 8000f).toDouble()
        val decaySec = patch.decayMs.bounded(260f, 25f, 1800f) / 1000.0
        val partialCount = patch.partialCount.coerceIn(4, MAX_PARTIALS)
        val stretch = patch.harmonicStretch.bounded(0f, -0.35f, 1.5f).toDouble()
        val oddEven = patch.oddEvenBalance.bounded(0f, -1f, 1f).toDouble()
        val rawTilt = patch.spectralTilt.bounded(0.55f, 0f, 1f).toDouble()
        val highDecayExp = patch.highPartialDecayExp.bounded(1.35f, 0.2f, 4.0f).toDouble()
        val formantCenter = patch.formantCenter.bounded(4f, 1f, 20f).toDouble()
        val formantDepth = patch.formantDepth.bounded(0f, 0f, 1f).toDouble()
        val formantSweep = patch.formantSweep.bounded(0f, -12f, 12f).toDouble()
        val combRate = patch.combRate.bounded(0f, 0f, 8f).toDouble()
        val combDepth = patch.combDepth.bounded(0f, 0f, 1f).toDouble()
        val shiftHz = patch.spectralShiftHz.bounded(0f, -350f, 700f).toDouble()
        val pitchSweepSemi = patch.pitchSweepSemi.bounded(0f, -24f, 48f).toDouble()
        val pitchDecaySec = patch.pitchDecayMs.bounded(25f, 2f, 400f) / 1000.0
        val noiseMix = patch.noiseMix.bounded(0.1f, 0f, 1f).toDouble()
        val noiseDecaySec = patch.noiseDecayMs.bounded(45f, 5f, 900f) / 1000.0
        val noiseHpHz = patch.noiseHpHz.bounded(1800f, 200f, 14000f).toDouble()
        val bloomMs = patch.partialBloomMs.bounded(0f, 0f, 180f).toDouble()
        val explicitCoupling = patch.phaseCoupling.bounded(0f, 0f, 1f).toDouble()
        val malletHardness = patch.malletHardness.bounded(0.55f, 0f, 1f).toDouble()

        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.25)
        // Velocity brightens upper partials, hardens mallet impact, and opens the tone filter
        val tilt = (rawTilt * (0.62 + 0.38 * dynamic)).coerceIn(0.0, 1.0)
        // Light contacts shed high partials sooner. Keep the fundamental duration.
        val upperLoss = if (SynthesisRenderProfile.current.expressive)
            .08 * (1.0 - dynamic) * (1.0 - .65 * malletHardness) else 0.0
        val effMalletHardness = (malletHardness * (0.68 + 0.32 * dynamic)).coerceIn(0.05, 1.0)
        val baseCutoffHz = patch.toneHz.bounded(12000f, 400f, 18500f).toDouble() * (0.72 + 0.28 * dynamic)
        val resonanceQ = patch.resonance.bounded(1f, 0.5f, 8f).toDouble()
        val drive = patch.drive.bounded(0.15f, 0f, 1f).toDouble()
        val attackSec = (patch.attackMs.bounded(0.8f, 0.2f, 40f) / 1000.0) * (1.0 + (1.0 - dynamic) * 1.1)
        val level = patch.level.bounded(0.88f, 0f, 1f).toDouble()

        val transientPunch = patch.transientPunch.bounded(0.15f, -1f, 1f)
        val oversampleShift = if (!OfflineRenderRate.isInteractivePreview && patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.30) 2 else 1
        val oversample = 1 shl oversampleShift
        val renderRate = SAMPLE_RATE * oversample
        val excitation = ExcitationNoise.forRender(patch.seed.toLong() xor 0x414444L, renderRate)
        val malletNoise = ExcitationNoise.forRender(patch.seed.toLong() xor 0x4D4C54L, renderRate)
        val invRenderRate = 1.0 / renderRate
        val spectralLimit = if (SAMPLE_RATE == OfflineRenderRate.HIGH) 44100.0 else 19700.0
        val spectralTransition = if (SAMPLE_RATE == OfflineRenderRate.HIGH) 6800.0 else 3400.0
        val controlInterval = renderRate / 1500 // 64 or 128 internal samples
        val invControlInterval = 1.0 / controlInterval
        val noiseActive = noiseMix > 0.0
        val bellTau = if (patch.articulation == VoiceArticulation.RIDE) (decaySec * 0.55).coerceIn(0.10, 0.28) else 0.0
        val tailDecay = maxOf(decaySec + bloomMs * 0.001, if (noiseActive) noiseDecaySec else 0.0, bellTau)
        val tail = PercussionRenderTail(
            rate = SAMPLE_RATE,
            decaySeconds = tailDecay,
            lastStrikeSeconds = if (patch.voice == DrumVoice.CLAP) 0.036 else 0.0,
            maximumSeconds = 18.0
        )
        val pcm = if (floatOnly) null else ShortArray(tail.maxFrames)
        var frames = tail.maxFrames

        // Voice acoustics classification
        val isLowGong = patch.voice == DrumVoice.CYMBAL &&
            patch.spectralMode == AdditiveSpectralMode.METALLIC_INHARMONIC && baseHz < 320.0
        val isShaker = patch.voice == DrumVoice.SHAKER
        val isHatOrCymbal = (patch.voice == DrumVoice.CLOSED_HAT ||
            patch.voice == DrumVoice.OPEN_HAT || patch.voice == DrumVoice.CYMBAL) && !isLowGong
        val isBellRole = patch.voice == DrumVoice.COWBELL ||
            (patch.voice == DrumVoice.PERC && patch.spectralMode == AdditiveSpectralMode.METALLIC_INHARMONIC &&
                abs(stretch) <= 0.12 && abs(pitchSweepSemi) <= 4.0)
        val isDrumShell = patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM ||
            patch.voice == DrumVoice.SNARE || patch.voice == DrumVoice.CLAP

        // Effective nonlinear gong/cymbal bloom and metallic cross-mode phase coupling
        val effBloomSec = bloomMs * 0.001
        val effPhaseCoupling = explicitCoupling.coerceIn(0.0, 1.0)

        // Precompute per-partial frequencies, spectral weights, bloom/decay steps, and drift LFOs
        val partialBaseInc = DoubleArray(partialCount)
        val partialShiftInc = DoubleArray(partialCount)
        val partialAmp = DoubleArray(partialCount)
        val partialDecayStep = DoubleArray(partialCount)
        val partialEnv = DoubleArray(partialCount) { 1.0 }
        val partialBloomState = DoubleArray(partialCount) { 0.0 }
        val partialBloomStep = DoubleArray(partialCount) { 0.0 }
        val partialBloomDepth = DoubleArray(partialCount) { 0.0 }
        val partialPhase = DoubleArray(partialCount)
        val partialCombGain = DoubleArray(partialCount) { 1.0 }
        val partialFormantGain = DoubleArray(partialCount) { 1.0 }
        val partialCombStep = DoubleArray(partialCount)
        val partialFormantStep = DoubleArray(partialCount)
        val partialProtected = BooleanArray(partialCount)
        val partialSpecHarm = DoubleArray(partialCount)
        val partialLogFreq = DoubleArray(partialCount)
        val partialDispersion = DoubleArray(partialCount)
        val partialDriftPhase = DoubleArray(partialCount)
        val partialDriftInc = DoubleArray(partialCount)
        val partialDriftDepth = DoubleArray(partialCount)

        val effFormantMix = formantDepth
        val formantNarrow = if (effFormantMix > 0.72) (1.0 - (effFormantMix - 0.72) * 1.45).coerceIn(0.55, 1.0) else 1.0
        val formantWidth = (1.45 + tilt * 2.65) * formantNarrow
        val sweepFormantActive = formantSweep != 0.0 && effFormantMix > 0.0
        // Late closed-hat energy falls faster than open-hat energy in the reference banks.
        val upperDecaySlope = if (!SynthesisRenderProfile.current.expressive) .19 else when (patch.voice) {
            DrumVoice.CLOSED_HAT -> .225
            DrumVoice.OPEN_HAT -> .175
            DrumVoice.CYMBAL -> if (patch.articulation == VoiceArticulation.RIDE) .17 else .19
            else -> .19
        }
        var activeCount = 0
        var energySumSq = 0.0
        val strikePos = (0.14 + (1.0 - effMalletHardness) * 0.28).coerceIn(0.10, 0.45)

        private fun evalDualFormant(specHarm: Double, center: Double): Double {
            val effCenter = (center * (0.88 + 0.12 * dynamic)).coerceIn(1.0, 20.0)
            val d1 = (specHarm - effCenter) / formantWidth
            val peak1 = exp(-0.5 * d1 * d1)
            val center2 = (effCenter * 2.15 + 1.4).coerceAtMost(22.0)
            val d2 = (specHarm - center2) / (formantWidth * 1.15)
            val peak2 = 0.78 * exp(-0.5 * d2 * d2)
            val center3 = (effCenter * 3.10 + 2.8).coerceAtMost(24.0)
            val d3 = (specHarm - center3) / (formantWidth * 1.30)
            val peak3 = 0.46 * exp(-0.5 * d3 * d3)
            val combinedPeak = maxOf(peak1, maxOf(peak2, peak3))
            return (1.0 - effFormantMix * 0.58) + effFormantMix * 1.68 * combinedPeak
        }

        init {
        for (p in 0 until partialCount) {
            checked()
            // Fixed draws per candidate keep surviving partials deterministic when another is pruned.
            val ratioJitter = rng.nextSignedDouble()
            val initialPhase = rng.nextUnitDouble()
            val driftInit = rng.nextUnitDouble()
            val harmonicNum = p + 1
            val specIdx = if (patch.spectralMode == AdditiveSpectralMode.CLUSTER_STACK) (p / 2) else p
            val specHarm = specIdx + 1

            val rawRatio = when (patch.spectralMode) {
                AdditiveSpectralMode.HARMONIC_ORGAN -> {
                    if (effPhaseCoupling > 0.20 && stretch in 0.01..0.06 && patch.voice != DrumVoice.KICK) {
                        if (p <= 2) harmonicNum.toDouble()
                        else harmonicNum.toDouble() * (1.0 + ratioJitter * 0.0045)
                    } else {
                        harmonicNum.toDouble()
                    }
                }
                AdditiveSpectralMode.ODD_HOLLOW_SQUARE -> {
                    if (stretch > 0.06 && (patch.voice == DrumVoice.PERC || patch.voice == DrumVoice.RIMSHOT ||
                            patch.voice == DrumVoice.COWBELL || patch.voice == DrumVoice.TOM)
                    ) {
                        // Blend odd clarinet pipe harmonics with Euler-Bernoulli wooden bar eigenmodes
                        val barIdx = p / 2
                        val barR = if (barIdx < WOOD_BAR_RATIOS.size) WOOD_BAR_RATIOS[barIdx] else 18.6 + (barIdx - 5) * 5.8
                        val oddR = harmonicNum.toDouble()
                        val barBlend = ((stretch - 0.06) / 0.45).coerceIn(0.0, 0.75)
                        if ((p and 1) == 0) oddR * (1.0 - barBlend) + barR * barBlend else oddR
                    } else {
                        harmonicNum.toDouble()
                    }
                }
                AdditiveSpectralMode.METALLIC_INHARMONIC -> {
                    val table = when {
                        isHatOrCymbal || isLowGong || isShaker -> PLATE_CYMBAL_RATIOS
                        isBellRole -> BELL_CHURCH_RATIOS
                        isDrumShell -> BESSEL_DRUM_RATIOS
                        patch.voice == DrumVoice.PERC -> if (abs(pitchSweepSemi) > 4.0) BESSEL_DRUM_RATIOS else WOOD_BAR_RATIOS
                        else -> PLATE_CYMBAL_RATIOS
                    }
                    val baseR = if (p < table.size) table[p] else table.last() + (p - table.lastIndex) * (if (isBellRole) 0.78 else 0.72)
                    // Micro-detuned ombak beating on plate/gong modes; lathed bell tuning on Prime/Tierce/Quint/Nominal
                    val jitterScale = when {
                        isBellRole && p <= 3 -> 0.0016
                        isBellRole -> 0.008
                        else -> 0.016
                    }
                    val jitter = if (p == 0) 1.0 else 1.0 + ratioJitter * jitterScale
                    baseR * jitter
                }
                AdditiveSpectralMode.FORMANT_RESONANT -> {
                    if (p == 0 || patch.voice == DrumVoice.KICK) harmonicNum.toDouble()
                    else harmonicNum.toDouble() * (1.0 + ratioJitter * 0.004)
                }
                AdditiveSpectralMode.COMB_PHASER -> {
                    val beatOffset = if (p == 0) 0.0 else (if ((p and 1) == 0) 0.0048 else -0.0048)
                    harmonicNum.toDouble() * (1.0 + beatOffset)
                }
                AdditiveSpectralMode.CLUSTER_STACK -> {
                    if (p == 0) 1.0 else {
                        val octHarm = (p / 2) + 1
                        val detune = if ((p and 1) == 1) (0.0055 + 0.013 * combDepth) else -(0.0040 + 0.0085 * combDepth)
                        octHarm.toDouble() * (1.0 + detune)
                    }
                }
            }

            // Stretch partials above fundamental while preserving partial 0 pitch integrity;
            // blend stiff-bar Chladni dispersion on positive stretch for organic bell/wood partials.
            val stretchedRatio = if (p == 0 || rawRatio <= 1.0) {
                rawRatio
            } else if (stretch > 0.0) {
                val chladni = rawRatio * sqrt(1.0 + stretch * 0.015 * specIdx * specIdx)
                val powStretch = rawRatio.pow((1.0 + stretch * 0.40).coerceIn(1.0, 2.0))
                powStretch * 0.62 + chladni * 0.38
            } else {
                rawRatio.pow((1.0 + stretch * 0.55).coerceIn(0.45, 1.0))
            }

            // Keep kick/tom/snare/bass fundamental strictly anchored without spectral frequency shift
            val anchorFund = patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM ||
                patch.voice == DrumVoice.SNARE || baseHz < 120.0
            val pShift = if ((p == 0 || (patch.spectralMode == AdditiveSpectralMode.CLUSTER_STACK && specIdx == 0)) && anchorFund) {
                0.0
            } else {
                shiftHz * (1.0 + specIdx * 0.08)
            }
            val nominalHz = baseHz * stretchedRatio + pShift
            val dispersion = if ((specIdx == 0 && anchorFund) || patch.voice == DrumVoice.KICK) 0.0 else specIdx * (if (specIdx >= 2) 0.0042 else 0.0024)
            // Retain any partial that can enter the audible range during either sweep direction.
            if (!additivePartialMayEnterBand(baseHz * stretchedRatio, pShift, pitchSweepSemi, dispersion, spectralLimit)) continue

            // Spectral tilt, strike-position spatial weighting & mode-specific harmonic contour
            val tiltPower = 1.42 - tilt * 1.12
            var weight = 1.0 / (1.0 + specIdx).toDouble().pow(tiltPower)

            if (patch.spectralMode == AdditiveSpectralMode.HARMONIC_ORGAN && specIdx < DRAWBAR_WEIGHTS.size) {
                weight *= (0.55 + 0.55 * DRAWBAR_WEIGHTS[specIdx])
            }
            // Subtle strike-position spatial weighting for organic struck-body nulls (never suppresses fundamental)
            if (specIdx >= 1 && !isHatOrCymbal && patch.voice != DrumVoice.KICK) {
                val spatial = 0.62 + 0.38 * abs(sin(PI * strikePos * (specIdx + 1)))
                weight *= spatial
            }

            val isEven = (specHarm and 1) == 0
            weight *= when (patch.spectralMode) {
                AdditiveSpectralMode.ODD_HOLLOW_SQUARE -> {
                    if (isEven) 0.11 + oddEven * (if (oddEven < 0.0) 0.09 else 0.55) else 1.16 - oddEven * 0.25
                }
                else -> {
                    if (isEven) (1.0 + oddEven * 0.85).coerceIn(0.04, 1.85)
                    else (1.0 - oddEven * 0.50).coerceIn(0.15, 1.65)
                }
            }

            // Hat / Cymbal / Shaker voice shaping naturally attenuates the fundamental so upper shimmer/grains dominate
            if (isHatOrCymbal) {
                if (specIdx < 2) weight *= 0.20
                else weight *= 1.28
            } else if (isShaker) {
                weight *= when (specIdx) {
                    0 -> 0.05
                    1 -> 0.14
                    2 -> 0.34
                    else -> 1.18
                }
            } else if (patch.voice == DrumVoice.KICK) {
                weight *= when (specIdx) {
                    0 -> 1.55
                    1 -> 0.85
                    else -> 0.50 / (1.0 + (specIdx - 1) * 0.45)
                }
            } else if (patch.voice == DrumVoice.SNARE) {
                weight *= when {
                    specIdx == 0 -> 1.38
                    specIdx == 1 -> 1.12
                    specIdx >= 5 -> 0.62 / (1.0 + (specIdx - 4) * 0.20)
                    else -> 1.0
                }
            } else if (specIdx >= 4) {
                weight *= (0.48 + 0.72 * effMalletHardness)
            }

            if (weight <= 1e-4) continue

            partialBaseInc[activeCount] = (baseHz * stretchedRatio) / renderRate
            partialShiftInc[activeCount] = pShift / renderRate
            partialAmp[activeCount] = weight
            partialSpecHarm[activeCount] = specHarm.toDouble()
            partialLogFreq[activeCount] = ln((abs(nominalHz) / 40.0).coerceAtLeast(1.0))
            partialDispersion[activeCount] = dispersion
            partialProtected[activeCount] = specIdx == 0 && anchorFund
            if (effFormantMix > 0.0) {
                partialFormantGain[activeCount] = evalDualFormant(specHarm.toDouble(), formantCenter)
            }
            val referenceWeight = weight * partialFormantGain[activeCount]
            energySumSq += referenceWeight * referenceWeight

            // Individual partial decay rate + optional nonlinear gong/cymbal bloom rise
            val pTau = when (patch.voice) {
                DrumVoice.KICK -> (decaySec / (1.0 + specIdx * 0.40 * highDecayExp + specIdx * specIdx * 0.22 * highDecayExp)).coerceAtLeast(0.0025)
                DrumVoice.SNARE -> {
                    val upperDamp = if (specIdx >= 3) (specIdx - 2) * 0.16 * highDecayExp else 0.0
                    (decaySec / (1.0 + specIdx * 0.26 * highDecayExp + upperDamp)).coerceAtLeast(0.0025)
                }
                else -> (decaySec / (1.0 + specIdx * upperDecaySlope * highDecayExp)).coerceAtLeast(0.0025)
            }
            // Stagger upper modes without shifting the fundamental or changing the RNG stream.
            val contactLoss = when {
                specIdx < 3 -> .80
                abs(nominalHz) >= 4000.0 && patch.voice == DrumVoice.TOM -> 1.65
                abs(nominalHz) >= 4000.0 && patch.voice == DrumVoice.OPEN_HAT -> .72
                abs(nominalHz) >= 4000.0 && patch.voice == DrumVoice.CLOSED_HAT -> 1.38
                abs(nominalHz) >= 4000.0 && patch.voice == DrumVoice.CYMBAL -> .86
                specIdx % 2 == 0 -> .92
                else -> 1.18
            }
            val loss = if (specIdx == 0) 1.0 else 1.0 + upperLoss * contactLoss * minOf(1.0, specIdx / 5.0)
            partialDecayStep[activeCount] = exp(-loss / (renderRate * pTau))
            if (effBloomSec > 0.0 && specIdx >= 1) {
                val bloomTau = (effBloomSec * (0.18 + 0.82 * (specIdx.toDouble() / maxOf(1, partialCount - 1)))).coerceAtLeast(0.0015)
                partialBloomState[activeCount] = 1.0
                partialBloomStep[activeCount] = exp(-1.0 / (renderRate * bloomTau))
                partialBloomDepth[activeCount] = (0.38 + 0.52 * min(1.0, specIdx / 5.0)).coerceIn(0.0, 0.90)
            }

            // Organic thermal chorus & "ombak" micro-beating drift LFOs on clusters, bells, plates & gongs
            val driftHz = 0.45 + (p % 7) * 0.32
            partialDriftPhase[activeCount] = driftInit
            partialDriftInc[activeCount] = driftHz / renderRate
            partialDriftDepth[activeCount] = when {
                specIdx == 0 && anchorFund -> 0.0
                patch.spectralMode == AdditiveSpectralMode.CLUSTER_STACK -> 0.0024 + 0.0036 * combDepth
                isLowGong -> 0.0018
                (isBellRole || isHatOrCymbal) && p >= 2 -> 0.0011 + 0.0009 * (p % 3)
                else -> 0.0
            }

            // Keep sub/kick/snare fundamental phases aligned for clean transient punch without phase-smear hash
            val phaseZeroed = (patch.voice == DrumVoice.KICK && patch.spectralMode != AdditiveSpectralMode.METALLIC_INHARMONIC) ||
                (patch.voice == DrumVoice.SNARE && p <= 1) ||
                (p == 0 && (patch.voice == DrumVoice.TOM || baseHz < 160.0))
            partialPhase[activeCount] = if (phaseZeroed) 0.0 else initialPhase
            activeCount++
        }

        // Normalize spectral bank power with headroom for harmonic phase alignment & formant peak boost
        val normScale = spectralNormScale(energySumSq)
        for (p in 0 until activeCount) {
            partialAmp[p] *= normScale
        }
        }

        // Acoustic Mallet / Beater Strike Exciter (Hertzian contact impulse + felt/wood/glass chatter)
        val useMalletExciter = !isHatOrCymbal && patch.voice != DrumVoice.SHAKER
        val malletCenterHz = if (patch.voice == DrumVoice.KICK) {
            ((220.0 + effMalletHardness * effMalletHardness * 1400.0) * (0.85 + 0.15 * dynamic)).coerceIn(200.0, 1800.0)
        } else {
            ((380.0 + effMalletHardness * effMalletHardness * 5600.0) * (0.80 + 0.20 * dynamic)).coerceIn(320.0, 9500.0)
        }
        val malletQ = if (patch.voice == DrumVoice.KICK) {
            0.95 + 0.40 * effMalletHardness
        } else {
            1.45 + 1.55 * effMalletHardness
        }
        val malletSvf = if (useMalletExciter) ResonantSvf(malletCenterHz, malletQ, renderRate) else null
        val malletTau = when (patch.voice) {
            DrumVoice.KICK -> (0.0030 - effMalletHardness * 0.0018).coerceIn(0.0010, 0.0032)
            DrumVoice.SNARE -> (0.0036 - effMalletHardness * 0.0020).coerceIn(0.0014, 0.0038)
            else -> (0.0075 - effMalletHardness * 0.0052).coerceIn(0.0018, 0.008)
        }
        val malletDecayStep = exp(-1.0 / (renderRate * malletTau))
        var malletEnv = if (useMalletExciter) 1.0 else 0.0
        val contactDurSec = (0.0024 - effMalletHardness * 0.0019).coerceIn(0.00045, 0.0025)
        val invContactDurSec = 1.0 / contactDurSec
        val malletGain = when (patch.voice) {
            DrumVoice.KICK -> 0.04 + 0.055 * effMalletHardness
            DrumVoice.SNARE -> 0.15 + 0.15 * effMalletHardness
            DrumVoice.RIMSHOT -> 0.24 + 0.22 * effMalletHardness
            DrumVoice.COWBELL, DrumVoice.PERC -> 0.08 + 0.30 * effMalletHardness
            else -> 0.10 + 0.12 * effMalletHardness
        } * (0.65 + 0.35 * transientPunch).coerceIn(0.20, 1.0)
        val hertzianPulseScale = if (patch.voice == DrumVoice.KICK) 0.90 else 0.42

        // Role-aware Helmholtz Shell/Wood Cavity + 3-Tap Micro-Reflection Halo (bypassed on KICK/sub)
        val useCavityRes = !isHatOrCymbal && patch.voice != DrumVoice.KICK && baseHz >= 110.0 &&
            (patch.spectralMode == AdditiveSpectralMode.ODD_HOLLOW_SQUARE || patch.voice == DrumVoice.TOM || patch.voice == DrumVoice.SNARE)
        val cavitySvf = if (useCavityRes) ResonantSvf((baseHz * 1.48).coerceIn(130.0, 2200.0), 2.4, renderRate) else null
        val useMicroHalo = patch.voice != DrumVoice.KICK && baseHz >= 110.0 &&
            (isLowGong || isHatOrCymbal || isBellRole || patch.spectralMode == AdditiveSpectralMode.CLUSTER_STACK || patch.spectralMode == AdditiveSpectralMode.HARMONIC_ORGAN)
        val haloTap1 = (0.0027 * renderRate).roundToInt().coerceAtLeast(16)
        val haloTap2 = (0.0049 * renderRate).roundToInt().coerceAtLeast(haloTap1 + 8)
        val haloTap3 = (0.0083 * renderRate).roundToInt().coerceAtLeast(haloTap2 + 8)
        val haloBuf = if (useMicroHalo) DoubleArray(haloTap3 + 8) else DoubleArray(0)
        var haloIdx = 0
        var haloLp = 0.0
        val haloLpAlpha = 1.0 - exp(-TWO_PI * 6500.0 / renderRate)

        // Hammond 3rd-harmonic percussion ping (HARMONIC_ORGAN) + Gong boss-buckle pitch glide
        val useOrganPerc = patch.spectralMode == AdditiveSpectralMode.HARMONIC_ORGAN && !isHatOrCymbal && patch.voice != DrumVoice.KICK
        var organPercEnv = if (useOrganPerc) 1.0 else 0.0
        val organPercDecay = exp(-1.0 / (renderRate * 0.024))
        val gongGlideSign = if ((patch.seed and 1) == 0) -1.0 else 1.0
        var gongGlideEnv = if (isLowGong) 1.0 else 0.0
        val gongGlideDecay = exp(-1.0 / (renderRate * 0.085))
        val cymbalAirHpf = if (isHatOrCymbal || isShaker) ResonantSvf(7200.0, 0.95, renderRate) else null
        var kickPunchEnv = if (patch.voice == DrumVoice.KICK) 1.0 else 0.0
        val kickPunchStep = exp(-1.0 / (renderRate * 0.018))
        val shakerPeakSec = (noiseDecaySec * 0.30).coerceAtLeast(0.010)

        // Noise / Sympathetic Snare-Wire Transient Exciter setup
        val hatHpf = if (isHatOrCymbal || isShaker) {
            val hpfHz = when {
                isShaker -> 2800.0
                patch.voice == DrumVoice.CYMBAL -> 2400.0
                else -> 3200.0
            }
            ResonantSvf(hpfHz, 0.75, renderRate)
        } else null
        val useSnareWire = noiseActive && (patch.voice == DrumVoice.SNARE || patch.voice == DrumVoice.CLAP || patch.voice == DrumVoice.RIMSHOT)
        val snareWireHpf = if (useSnareWire) ResonantSvf(5400.0, 1.15, renderRate) else null
        val clapPalmBpf = if (noiseActive && patch.voice == DrumVoice.CLAP) ResonantSvf(1250.0, 1.85, renderRate) else null
        val noiseDecayStep = exp(-1.0 / (renderRate * noiseDecaySec.coerceAtLeast(0.002)))
        var noiseEnv = 1.0
        val noiseHpAlpha = 1.0 - exp(-TWO_PI * noiseHpHz / renderRate)
        val noiseUpperLpAlpha = 1.0 - exp(-TWO_PI * (if (isHatOrCymbal) 13200.0 else 10800.0) / renderRate)
        var noiseLpState = 0.0
        var noiseUpperLpState = 0.0
        val noiseBaseCutoff = (noiseHpHz * 1.45).coerceIn(600.0, 14000.0)
        val noiseFormantMix = if (isHatOrCymbal) 0.0 else effFormantMix
        private fun noiseCutoff(center: Double): Double {
            val target = (baseHz * center).coerceIn(max(600.0, noiseHpHz * 1.15).coerceAtMost(14000.0), 14000.0)
            return noiseBaseCutoff + (target - noiseBaseCutoff) * noiseFormantMix
        }
        var lastNoiseCutoff = noiseCutoff(formantCenter)
        val noiseBandFilter = if (noiseActive) ResonantSvf(
            cutoffHz = lastNoiseCutoff,
            resonanceQ = if (patch.voice == DrumVoice.CLAP) 1.45 else 0.85 + 1.30 * noiseFormantMix,
            sampleRate = renderRate
        ) else null

        // Pitch envelope setup
        val pitchDecayStep = exp(-1.0 / (renderRate * pitchDecaySec.coerceAtLeast(0.002)))
        var pitchEnv = if (pitchSweepSemi != 0.0) 1.0 else 0.0
        var bodyEnv = 1.0
        val bodyDecayStep = exp(-1.0 / (renderRate * decaySec))
        var cachedPitchRatio = 1.0

        // Clap multi-tap burst offsets in samples with seeded micro-timing jitter
        val isClap = patch.voice == DrumVoice.CLAP
        val tap1 = ((0.011 + clapRng.nextSignedDouble() * 0.0015) * renderRate).roundToInt().coerceAtLeast(1)
        val tap2 = ((0.022 + clapRng.nextSignedDouble() * 0.0015) * renderRate).roundToInt().coerceAtLeast(tap1 + 1)
        val tap3 = ((0.032 + clapRng.nextSignedDouble() * 0.0015) * renderRate).roundToInt().coerceAtLeast(tap2 + 1)

        val clapScale = (noiseDecaySec / 0.14).coerceIn(0.35, 2.0)
        val clapSteps = doubleArrayOf(0.0032 * clapScale, 0.0034 * clapScale, 0.0038 * clapScale, noiseDecaySec)
            .map { exp(-1.0 / (renderRate * it)) }.toDoubleArray()
        var clapSegment = 0

        // Main resonant filter and spectral gains
        val svf = ResonantSvf(baseCutoffHz, resonanceQ, renderRate)
        val subProtect = (patch.voice == DrumVoice.KICK || baseHz < 110.0) && !isHatOrCymbal
        val postChain = PostChainProcessor(
            drive = drive,
            driveCharacter = patch.driveCharacter,
            vintageMode = patch.vintageMode,
            filterType = patch.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = subProtect,
            applyVintageQuantize = true
        ).apply {
            outputHeadroom = 0.90
            limitOutputPeak = true
            if (patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM) limitVintageColorToTonalBand()
        }
        val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decaySec, baseHz)
        val contact = ContactNoise.forVoice(patch.voice, renderRate, baseHz, decaySec)
        var lastCutoff = baseCutoffHz

        var combPhase = 0.0
        val combPhaseInc = combRate * invRenderRate
        val combActive = combDepth > 0.0
        private val movingComb = combActive && combRate > 0.0
        private val movingSpectrum = movingComb || sweepFormantActive
        val combDepthEff = if (patch.spectralMode == AdditiveSpectralMode.COMB_PHASER) combDepth else combDepth * 0.72
        private val combLogFreqScale = 2.55 / TWO_PI
        private fun evalCombGain(logFreq: Double, ph: Double): Double {
            val c = 0.5 + 0.5 * SynthAudioCommon.fastCosNorm(logFreq * combLogFreqScale + ph)
            val notch = c * c // Deep liquid phaser notch with resonant crest emphasis
            return (1.0 - combDepthEff) + combDepthEff * 1.24 * notch
        }
        init {
            if (combActive) {
                for (p in 0 until activeCount) {
                    partialCombGain[p] = if (partialProtected[p]) 1.0 else evalCombGain(partialLogFreq[p], combPhase)
                }
            }
        }

        val strikeDecayStep = exp(-1.0 / (0.0095 * renderRate))
        var strikeEnv = 1.0
        val earlyStrikeScale = 0.06 + effMalletHardness * 0.44 + transientPunch.coerceAtLeast(0f) * 0.22
        val headroomScale = 0.70 / (1.0 + maxOf(0.0, transientPunch.toDouble()) * 0.45)
        val partialCachedInc = DoubleArray(activeCount)
        val partialCachedGain = DoubleArray(activeCount)
        val partialNyquist = DoubleArray(activeCount)
        val partialCouplingGuard = DoubleArray(activeCount)
        val partialCanReturn = BooleanArray(activeCount)
        val partialModSrc = IntArray(activeCount) { if (it < 3) 0 else (it % 3) }
        val partialCouplingScale = DoubleArray(activeCount) { p ->
            if (p >= 2) effPhaseCoupling * 0.068 * min(1.0, p * 0.16) else 0.0
        }
        val lowModeOut = DoubleArray(3)
        val lowModeFreq = DoubleArray(3)
        var livePartials = activeCount
        val pitchUpdateMask = 7 // Smooth 12 kHz control rate for pitch sweeps & gong glide
        val noiseDrainReset = (0.032 * renderRate).roundToInt()
        var noiseDrainLeft = if (noiseActive) noiseDrainReset else 0
        var modulationCanReturn = false

        fun execute(): ShortArray {
            val totalTicks = tail.maxFrames * oversample
            for (i in 0 until totalTicks) {
                RenderCancellation.checkpoint(i)
                if ((i and 2047) == 0) checked()
                val t = i * invRenderRate
                if ((i and pitchUpdateMask) == 0) updatePitchControl()
                if ((i and (controlInterval - 1)) == 0) updateSpectralControl()

                val additiveSum = stepPartials()
                val filtered = stepExciterNoiseAndFilter(i, t, additiveSum)

                val pitchInstHz = (baseHz * cachedPitchRatio).coerceIn(24.0, 12000.0)
                val attackGain = if (t < attackSec) 0.5 * (1.0 - cos(PI * (t / attackSec))) else 1.0
                val frame = i ushr oversampleShift
                val tailRelease = tail.fade(frame)
                val punch = SynthAudioCommon.transientMultiplier(t, transientPunch, 0.014, 0f)
                val totalGain = attackGain * tailRelease * level * velGain * punch

                if (postChain.step(i, voiceRefinement.process(filtered, t, pitchInstHz) * headroomScale, totalGain)) {
                    val limited = postChain.outputSample
                    if (pcm != null) pcm[frame] = (limited * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (tail.shouldStop(frame, pcm?.get(frame) ?: 0) && !modulationCanReturn) {
                        frames = frame + 1
                        break
                    }
                }

                pitchEnv *= pitchDecayStep
                bodyEnv *= bodyDecayStep
                strikeEnv *= strikeDecayStep
                organPercEnv *= organPercDecay
                gongGlideEnv *= gongGlideDecay
                if (kickPunchEnv > 1e-5) kickPunchEnv *= kickPunchStep
                if (movingComb) {
                    combPhase += combPhaseInc
                    if (combPhase >= 1.0) combPhase -= 1.0
                }
            }

            val result = if (pcm != null) tail.finish(pcm, frames) else {
                FloatRenderCapture.finishNative(frames)
                ShortArray(0)
            }
            checked()
            return result
        }

        private fun updatePitchControl() {
            val nonlinearSemi = when {
                isLowGong -> gongGlideSign * 0.56 * gongGlideEnv
                isDrumShell && patch.voice != DrumVoice.KICK -> 0.38 * bodyEnv * bodyEnv * dynamic
                else -> 0.0
            }
            cachedPitchRatio = AdditivePitchRatio.at(pitchSweepSemi * pitchEnv + nonlinearSemi)
            while (livePartials > 0 && partialEnv[livePartials - 1] <= 1e-5) livePartials--
            val hasStrike = strikeEnv > 1e-4
            val hasSweep = pitchEnv > 1e-4 && pitchSweepSemi != 0.0
            for (p in 0 until livePartials) {
                if (partialEnv[p] <= 1e-5) continue
                val disp = if (hasStrike) (1.0 + partialDispersion[p] * strikeEnv) else 1.0
                val driftMult = if (partialDriftDepth[p] > 0.0) {
                    partialDriftPhase[p] += partialDriftInc[p] * (pitchUpdateMask + 1)
                    val drift = partialDriftPhase[p]
                    if (drift >= 1.0) partialDriftPhase[p] = drift - if (drift < 2.0) 1.0 else floor(drift)
                    1.0 + partialDriftDepth[p] * SynthAudioCommon.fastSinNorm(partialDriftPhase[p])
                } else 1.0
                val incRaw = partialBaseInc[p] * cachedPitchRatio * disp * driftMult + partialShiftInc[p]
                partialCachedInc[p] = incRaw
                val frequency = abs(incRaw) * renderRate
                val nyquistSoft = smoothSpectralTransition((spectralLimit - frequency) / spectralTransition) *
                    ((frequency - 22.0) * 0.125).coerceIn(0.0, 1.0)
                partialNyquist[p] = nyquistSoft
                if (p < 3) lowModeFreq[p] = frequency
                if (effPhaseCoupling > 0.0 && p >= 2) {
                    val modHz = lowModeFreq[partialModSrc[p]]
                    val carsonGuard = smoothSpectralTransition((spectralLimit - frequency - 2.0 * modHz) / spectralTransition)
                    partialCouplingGuard[p] = partialCouplingScale[p] * nyquistSoft * carsonGuard
                }
                partialCanReturn[p] = nyquistSoft < 1.0 && (hasSweep || (hasStrike && partialDispersion[p] > 0.0) || partialDriftDepth[p] > 0.0 || (isLowGong && gongGlideEnv > 1e-4) || (isDrumShell && bodyEnv > 1e-4))
                val strikeScale = if (patch.voice == DrumVoice.KICK) 0.20 else 1.0
                val strikeBloom = if (partialSpecHarm[p] == 1.0 || !hasStrike) 1.0 else (1.0 + strikeEnv * earlyStrikeScale * strikeScale * min(1.0, p * 0.14))
                val organPing = if (useOrganPerc && p == 2 && organPercEnv > 1e-4) (1.0 + 0.55 * organPercEnv) else 1.0
                val kickHarm2Boost = if (patch.voice == DrumVoice.KICK && p == 1 && kickPunchEnv > 1e-4) {
                    1.0 + 0.42 * kickPunchEnv * dynamic
                } else 1.0
                val gain = partialAmp[p] * nyquistSoft * strikeBloom * organPing * kickHarm2Boost
                // Keep the original multiplication order, but fold static filters at pitch control rate.
                partialCachedGain[p] = if (movingSpectrum) gain else gain * partialCombGain[p] * partialFormantGain[p]
            }
        }

        private fun updateSpectralControl() {
            if (movingComb) {
                for (p in 0 until livePartials) {
                    if (partialEnv[p] <= 1e-5 || partialProtected[p]) continue
                    val target = evalCombGain(partialLogFreq[p], combPhase)
                    partialCombStep[p] = (target - partialCombGain[p]) * invControlInterval
                }
            }
            if (sweepFormantActive) {
                val curFormant = (formantCenter + formantSweep * (1.0 - bodyEnv)).coerceIn(1.0, 20.0)
                if (noiseBandFilter != null && noiseFormantMix > 0.0) {
                    val targetNoiseCutoff = noiseCutoff(curFormant)
                    if (abs(targetNoiseCutoff - lastNoiseCutoff) > 4.0) {
                        noiseBandFilter.setCutoff(targetNoiseCutoff)
                        lastNoiseCutoff = targetNoiseCutoff
                    }
                }
                for (p in 0 until livePartials) {
                    if (partialEnv[p] <= 1e-5) continue
                    val target = evalDualFormant(partialSpecHarm[p], curFormant)
                    partialFormantStep[p] = (target - partialFormantGain[p]) * invControlInterval
                }
            }
            val envCutoff = when {
                isHatOrCymbal || isShaker -> baseCutoffHz.coerceIn(400.0, 18500.0)
                patch.voice == DrumVoice.KICK -> (baseCutoffHz * (0.24 + 0.76 * bodyEnv.coerceAtLeast(0.05))).coerceIn(180.0, 18500.0)
                else -> (baseCutoffHz * (0.45 + 0.55 * bodyEnv.coerceAtLeast(0.05))).coerceIn(220.0, 18500.0)
            }
            if (abs(envCutoff - lastCutoff) > 4.0) {
                svf.setCutoff(envCutoff)
                lastCutoff = envCutoff
            }
        }

        private fun stepPartials(): Double {
            var additiveSum = 0.0
            modulationCanReturn = false
            for (p in 0 until livePartials) {
                val env = partialEnv[p]
                if (env > 1e-5) {
                    if (partialCanReturn[p] ||
                        (movingComb && partialCombGain[p] < 0.02) ||
                        (partialBloomDepth[p] > 0.0 && partialBloomState[p] > 0.15)
                    ) {
                        modulationCanReturn = true
                    }
                    val bloomMult = if (partialBloomDepth[p] > 0.0) {
                        val b = 1.0 - partialBloomState[p] * partialBloomDepth[p]
                        partialBloomState[p] *= partialBloomStep[p]
                        b
                    } else 1.0
                    val gain = if (movingSpectrum) {
                        partialCachedGain[p] * partialCombGain[p] * partialFormantGain[p]
                    } else partialCachedGain[p]
                    val amp = gain * env * bloomMult
                    val phase = partialPhase[p]
                    val phaseMod = if (effPhaseCoupling > 0.0 && p >= 2) {
                        partialCouplingGuard[p] * lowModeOut[partialModSrc[p]]
                    } else 0.0
                    val angle = phase + phaseMod
                    val s = if (angle >= 0.0 && angle < 1.0) SynthAudioCommon.fastSinUnitPhase(angle)
                        else SynthAudioCommon.fastSinNorm(angle)
                    if (p < 3) lowModeOut[p] = s * env * partialNyquist[p]
                    additiveSum += s * amp
                    var nextPhase = phase + partialCachedInc[p]
                    if (nextPhase >= 1.0) nextPhase -= if (nextPhase < 2.0) 1.0 else floor(nextPhase)
                    else if (nextPhase < 0.0) nextPhase -= floor(nextPhase)
                    partialPhase[p] = nextPhase
                    partialEnv[p] = env * partialDecayStep[p]
                    if (movingComb) partialCombGain[p] += partialCombStep[p]
                    if (sweepFormantActive) partialFormantGain[p] += partialFormantStep[p]
                } else {
                    partialEnv[p] = 0.0
                    if (p < 3) lowModeOut[p] = 0.0
                }
            }
            return additiveSum
        }

        private fun stepExciterNoiseAndFilter(i: Int, t: Double, additiveSum: Double): Double {
            val hertzianPulse = if (useMalletExciter && t < contactDurSec) {
                val u = t * invContactDurSec
                SynthAudioCommon.fastSinNorm(u) * (1.0 - u) * malletGain * hertzianPulseScale
            } else 0.0
            val malletSig = hertzianPulse + if (malletEnv > 1e-4) {
                val burst = malletNoise?.next() ?: (noiseRng.nextSignedDouble() * kotlin.math.sqrt(renderRate / 96000.0))
                val exc = malletSvf!!.processBandPass(burst) * malletEnv * malletGain
                malletEnv *= malletDecayStep
                exc
            } else 0.0

            if (isClap && (i == tap1 || i == tap2 || i == tap3)) {
                clapSegment++
                noiseEnv = 1.0
                noiseDrainLeft = noiseDrainReset
            }
            val noiseSig = if (noiseActive && (noiseEnv > 1e-5 || noiseDrainLeft > 0 || isShaker)) {
                val effNoiseEnv = if (isShaker) {
                    val x = t / shakerPeakSec
                    val swell = if (x > 0.0) x * (0.35 + 0.65 * sqrt(x)) * exp(1.35 * (1.0 - x)) else 0.0
                    swell.coerceIn(0.0, 1.0)
                } else noiseEnv
                val white = if (effNoiseEnv > 1e-5) {
                    noiseDrainLeft = noiseDrainReset
                    val raw = excitation?.next() ?: (noiseRng.nextSignedDouble() * kotlin.math.sqrt(renderRate / 96000.0))
                    (contact?.process(raw) ?: raw) * effNoiseEnv
                } else {
                    if (noiseDrainLeft > 0) noiseDrainLeft--
                    0.0
                }
                noiseLpState += noiseHpAlpha * (white - noiseLpState)
                val hpNoise = white - noiseLpState
                noiseUpperLpState += noiseUpperLpAlpha * (hpNoise - noiseUpperLpState)
                val bodyNoise = when {
                    patch.voice == DrumVoice.KICK -> noiseBandFilter!!.processBandPass(noiseUpperLpState)
                    clapPalmBpf != null -> noiseBandFilter!!.processBandPass(noiseUpperLpState) * 0.65 + clapPalmBpf.processBandPass(hpNoise) * 0.78
                    else -> noiseBandFilter!!.processBandPass(noiseUpperLpState) * 0.78 + noiseUpperLpState * 0.22
                }
                val wireAir = if (snareWireHpf != null) {
                    val wireAirGain = if (isClap) 0.18 else (0.24 + 0.16 * bodyEnv)
                    snareWireHpf.processHighPass(hpNoise) * wireAirGain
                } else 0.0
                val cymAir = if (cymbalAirHpf != null) {
                    cymbalAirHpf.processHighPass(hpNoise) * (0.16 + 0.20 * bodyEnv)
                } else 0.0
                val shellCouple = if (patch.voice == DrumVoice.SNARE) {
                    (1.0 + 0.28 * abs(lowModeOut[0])) * (1.0 + 0.48 * strikeEnv)
                } else 1.0
                noiseEnv *= if (isClap) clapSteps[clapSegment] else noiseDecayStep
                (bodyNoise + wireAir + cymAir) * shellCouple * noiseMix * (if (isShaker) 1.05 else 0.84)
            } else {
                if (isClap) noiseEnv *= clapSteps[clapSegment]
                0.0
            }

            val shapedAdditive = when {
                isShaker -> additiveSum * 0.42
                isClap -> additiveSum * (0.14 + 0.86 * noiseEnv) * 0.55
                patch.voice == DrumVoice.KICK && kickPunchEnv > 1e-4 -> {
                    val satDrive = 1.0 + 0.32 * kickPunchEnv
                    FastDspMath.fastTanh(additiveSum * satDrive) / (1.0 + 0.24 * kickPunchEnv)
                }
                else -> additiveSum
            }
            val bodyRaw = shapedAdditive + malletSig + noiseSig
            val withCavity = if (cavitySvf != null) {
                bodyRaw + cavitySvf.processBandPass(additiveSum) * 0.18
            } else bodyRaw
            val preFilter = if (hatHpf != null) {
                hatHpf.processHighPass(withCavity) * 1.15
            } else {
                withCavity
            }
            val vcfSig = svf.process(preFilter)
            return if (useMicroHalo) {
                val hLen = haloBuf.size
                haloLp += haloLpAlpha * (vcfSig - haloLp)
                haloBuf[haloIdx] = haloLp
                var idx1 = haloIdx - haloTap1
                if (idx1 < 0) idx1 += hLen
                var idx2 = haloIdx - haloTap2
                if (idx2 < 0) idx2 += hLen
                var idx3 = haloIdx - haloTap3
                if (idx3 < 0) idx3 += hLen
                val t1 = haloBuf[idx1]
                val t2 = haloBuf[idx2]
                val t3 = haloBuf[idx3]
                if (++haloIdx == hLen) haloIdx = 0
                vcfSig + (t1 * 0.52 - t2 * 0.34 + t3 * 0.22) * 0.16
            } else vcfSig
        }
    }
}
