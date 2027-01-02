package com.dedanche.sp404companion.core.audio

import kotlin.math.*


class WavefoldAdaa {
    private var prevX = 0.0
    private var prevF = -2.0 / PI
    private var initialized = false

    fun reset() {
        prevX = 0.0
        prevF = -2.0 / PI
        initialized = false
    }

    private fun antiderivative(x: Double): Double =
        -(2.0 / PI) * cos(x * (PI * 0.5))

    fun process(sample: Double, drive: Double): Double {
        if (!sample.isFinite()) return 0.0
        if (drive <= 0.0 || !drive.isFinite()) return sample
        val gain = 1.0 + drive * 6.0
        val x = sample * gain
        val fX = antiderivative(x)
        val wet = if (!initialized) {
            initialized = true
            sin(x * (PI * 0.5))
        } else {
            val dx = x - prevX
            if (abs(dx) > 1e-6) {
                (fX - prevF) / dx
            } else {
                sin(0.5 * (x + prevX) * (PI * 0.5))
            }
        }
        prevX = x
        prevF = fX
        val autoGain = 1.0 / sqrt(1.0 + 0.6 * drive)
        val blended = sample * (1.0 - drive * 0.7) + wet * (drive * 0.7)
        return blended * autoGain
    }
}

/** Fixed patch drive constants are computed once, outside the sample loop. */
class FixedDriveSaturator(private val drive: Double, private val character: DriveCharacter) {
    private val autoGain = if (drive > 0 && drive.isFinite()) 1.0 / sqrt(1.0 + .6 * drive) else 1.0
    private val gain = 1.0 + drive * if (character == DriveCharacter.CLEAN) 2.0 else if (character == DriveCharacter.WAVEFOLD) 6.0 else 5.0
    private val norm = if (character == DriveCharacter.TAPE_WARMTH || character == DriveCharacter.TUBE_ASYMMETRIC) FastDspMath.fastTanh(gain) else 1.0
    fun process(sample: Double): Double {
        if (!sample.isFinite()) return 0.0
        if (drive <= 0 || !drive.isFinite()) return sample
        val value = when (character) {
            DriveCharacter.CLEAN -> SynthAudioCommon.softLimit(sample * gain)
            DriveCharacter.TAPE_WARMTH -> sample + drive * (FastDspMath.fastTanh(sample * gain) / norm - sample)
            DriveCharacter.TUBE_ASYMMETRIC -> {
                val x = sample * gain
                val bias = 0.14 * drive
                val asymGain = if (x >= 0.0) 1.0 + bias else 1.0 - bias
                val wet = FastDspMath.fastTanh(x * asymGain)
                sample + drive * (wet / (if (gain > 1) norm else 1.0) - sample)
            }
            DriveCharacter.WAVEFOLD -> sample * (1.0 - drive * .7) + sin(sample * gain * (PI * .5)) * (drive * .7)
        }
        return value * autoGain
    }
}

/**
 * Shared post-processing chain for the procedural synthesis engines:
 * LR4 Sub Crossover -> ADAA Wavefold / Saturation -> Optional Vintage DAC Quantizer ->
 * DC Blocker -> Butterworth IIR or Linear-Phase Half-Band FIR Anti-Aliasing -> 2x or 4x Decimation.
 */
class PostChainProcessor(
    private val drive: Double,
    private val driveCharacter: DriveCharacter,
    private val vintageMode: VintageMode,
    private val filterType: AntiAliasFilter,
    sampleRate: Int,
    private val oversample: Int = 2,
    subProtect: Boolean = false,
    subCutoffHz: Double = 95.0,
    dcCutoffHz: Double = 4.0,
    private val applyVintageQuantize: Boolean = true
) {
    var outputHeadroom: Double = 1.0
    var limitOutputPeak = false
    private val saturator = FixedDriveSaturator(drive, driveCharacter)
    private val renderRate = (sampleRate * oversample).also {
        require(oversample == 2 || oversample == 4) { "Unsupported synthesis oversampling: $oversample" }
        require(sampleRate in 1..Int.MAX_VALUE / oversample) { "Invalid synthesis sample rate: $sampleRate" }
    }
    private val vintageActive = applyVintageQuantize && vintageMode != VintageMode.CLEAN_16BIT
    private val subCrossover = if (subProtect && (drive > 0.0 || vintageActive)) CleanSubCrossover(subCutoffHz, renderRate) else null
    private val wavefoldAdaa = if (driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.0) WavefoldAdaa() else null
    private val dcCoeff = exp(-2.0 * PI * dcCutoffHz / renderRate)
    private var lastDcIn = 0.0
    private var lastDcOut = 0.0
    private var finalDcIn = 0.0
    private var finalDcOut = 0.0
    private var vintageEnv = 0.0
    private var lofiQuantLp = 0.0
    private val vintageReleaseCoeff = exp(-1.0 / (renderRate * 0.024))
    private val lofiLpAlpha = 1.0 - exp(-2.0 * PI * 6500.0 / renderRate)
    private val lofiQuantDecay = poleAtRenderRate(0.90 * 0.90, renderRate / 48000.0)
    // Authentic E-mu SP-1200 chain: pre-ADC emphasis -> 26.04 kHz 12-bit R-2R S&H -> 4-pole 24 dB/oct SSM2044 filter -> output transformer weight
    private val isSp12Mode = vintageActive && vintageMode == VintageMode.VINTAGE_12BIT
    private val sp12ClockStep = 26040.0 / renderRate
    private var sp12Phase = 1.0
    private var sp12Hold = 0.0
    private var sp12HeldError = 0.0
    private var sp12PreEmphLp = 0.0
    private val sp12PreEmphAlpha = 1.0 - exp(-2.0 * PI * 3600.0 / renderRate)
    private val profile = SynthesisRenderProfile.current
    private val steepFilters = profile.usesSteepFilters && !OfflineRenderRate.isInteractivePreview
    private val sp12Adc = if (isSp12Mode) {
        ButterworthLowPass(minOf(10_000.0, renderRate * 0.36), renderRate, order = if (steepFilters) 16 else 8)
    } else null
    private var sp12ErrorLp = 0.0
    private val sp12ErrorAlpha = 1.0 - exp(-2.0 * PI * 2800.0 / renderRate)
    private var sp12LowShelfLp = 0.0
    private val sp12LowShelfAlpha = 1.0 - exp(-2.0 * PI * 165.0 / renderRate)
    private val sp12Cutoff = minOf(9600.0, sampleRate * 0.38)
    private val sp12ReconStage1 = if (isSp12Mode) BiquadFilter(sp12Cutoff, renderRate, q = 0.62, highPass = false) else null
    private val sp12ReconStage2 = if (isSp12Mode) BiquadFilter(sp12Cutoff, renderRate, q = 1.38, highPass = false) else null
    private var tonalVintageFilter: Pair<BiquadFilter, BiquadFilter>? = null

    fun limitVintageColorToTonalBand() {
        if (!isSp12Mode) return
        val cutoff = minOf(3500.0, renderRate * 0.25)
        tonalVintageFilter = BiquadFilter(cutoff, renderRate, q = 0.5412) to
            BiquadFilter(cutoff, renderRate, q = 1.3066)
    }

    // At 192 kHz, reject the band that could fold below 48 kHz before reusing the 96 kHz IIR stage.
    private val aaIirFirst = if (filterType == AntiAliasFilter.BUTTERWORTH_IIR &&
        profile.usesMultistageIir && sampleRate == OfflineRenderRate.STANDARD && oversample == 4
    ) ButterworthLowPass(40_000.0, renderRate, order = 10) else null
    private val aaIir = if (filterType == AntiAliasFilter.BUTTERWORTH_IIR) {
        val wideband = sampleRate == OfflineRenderRate.HIGH && profile != SynthesisRenderProfile.ORIGINAL
        val cutoff = if (wideband) 30_000.0 else (sampleRate * 0.43).coerceIn(minOf(16000.0, sampleRate * 0.36), 20500.0)
        val order = when {
            steepFilters && wideband -> 16
            steepFilters -> 20
            wideband -> 12
            else -> 8
        }
        ButterworthLowPass(cutoff, if (aaIirFirst == null) renderRate else renderRate / 2, order)
    } else null
    private val useFir = filterType == AntiAliasFilter.LINEAR_PHASE_FIR
    private val firStage1 = if (useFir && (!steepFilters || oversample == 4)) HalfBandFir() else null
    private val firStage2 = if (useFir && !steepFilters && oversample == 4) HalfBandFir() else null
    private val steepFir = if (useFir && steepFilters) SynthesisDecimationFir() else null
    private val captureWriter = FloatRenderCapture.currentWriter()

    var outputSample: Double = 0.0
        private set

    fun step(tick: Int, inputSignal: Double, outputGain: Double = 1.0): Boolean {
        val input = if (inputSignal.isFinite()) inputSignal else 0.0
        val gain = if (outputGain.isFinite()) outputGain else 0.0
        val cleanSub: Double
        val upperDriven: Double
        if (subCrossover != null) {
            subCrossover.split(input)
            cleanSub = subCrossover.low
            val upperBody = subCrossover.high
            upperDriven = wavefoldAdaa?.process(upperBody, drive)
                ?: saturator.process(upperBody)
        } else {
            cleanSub = 0.0
            upperDriven = wavefoldAdaa?.process(input, drive)
                ?: saturator.process(input)
        }
        val driven = (cleanSub + upperDriven).let { if (it.isFinite()) it else 0.0 }

        val quantized = if (vintageActive) {
            val quantTarget = upperDriven
            val quantLevel = abs(quantTarget) * abs(gain)
            // Key the wet path from the band sent to the DAC. The bypassed sub cannot open it.
            vintageEnv = if (quantLevel > vintageEnv) {
                quantLevel
            } else {
                vintageEnv * vintageReleaseCoeff + quantLevel * (1.0 - vintageReleaseCoeff)
            }
            val quantizedUpper = if (isSp12Mode) {
                // 1. Pre-ADC high-frequency pre-emphasis (+2.2 dB above 3.6 kHz) + warm analog input saturation
                sp12PreEmphLp += sp12PreEmphAlpha * (quantTarget - sp12PreEmphLp)
                val emphasized = quantTarget + (quantTarget - sp12PreEmphLp) * 0.28
                val preWarm = FastDspMath.fastTanh(emphasized * 1.22) * 0.86
                // 2. Band-limit before the hardware clock to reduce aliasing into the audible band.
                val adcIn = requireNotNull(sp12Adc).process(preWarm)
                sp12Phase += sp12ClockStep
                if (sp12Phase >= 1.0) {
                    sp12Phase -= floor(sp12Phase)
                    val quantizedAdc = SynthAudioCommon.quantizeVintage(adcIn, VintageMode.VINTAGE_12BIT)
                    // Keep the ladder's harmonic coloration and filter only its quantization residual.
                    sp12Hold = adcIn + 0.0012 * quantizedAdc * abs(quantizedAdc)
                    sp12HeldError = quantizedAdc - adcIn
                }
                sp12ErrorLp += sp12ErrorAlpha * (sp12HeldError - sp12ErrorLp)
                // 3. 4-pole 24 dB/oct SSM2044 reconstruction LPF with inter-stage OTA warmth
                val st1 = requireNotNull(sp12ReconStage1).process(sp12Hold + sp12ErrorLp)
                val otaWarm = FastDspMath.fastTanh(st1 * 1.12) * 0.90
                val recon = requireNotNull(sp12ReconStage2).process(otaWarm)
                // 4. Output transformer low-mid punch (~165 Hz shelf) smoothly envelope-gated for dead-silent tails
                sp12LowShelfLp += sp12LowShelfAlpha * (recon - sp12LowShelfLp)
                val sp12Out = recon + sp12LowShelfLp * 0.14
                val fade = ((vintageEnv - 0.04) / 0.12).coerceIn(0.0, 1.0)
                val color = (sp12Out - quantTarget) * fade * fade * (3.0 - 2.0 * fade)
                // Filter the DAC contribution of a tonal drum while retaining its dry strike.
                val tonalFilter = tonalVintageFilter
                quantTarget + if (tonalFilter == null) color else tonalFilter.second.process(tonalFilter.first.process(color))
            } else if (vintageEnv > 0.06) {
                val qOut = SynthAudioCommon.quantizeVintage(quantTarget, vintageMode)
                val err = qOut - quantTarget
                lofiQuantLp += lofiLpAlpha * (err - lofiQuantLp)
                val fade = ((vintageEnv - 0.06) / 0.14).coerceIn(0.0, 1.0)
                quantTarget + lofiQuantLp * fade * fade * (3.0 - 2.0 * fade)
            } else {
                lofiQuantLp *= lofiQuantDecay
                quantTarget
            }
            cleanSub + quantizedUpper
        } else {
            driven
        }

        val safeQuantized = if (quantized.isFinite()) quantized else 0.0
        val dc = (safeQuantized - lastDcIn + dcCoeff * lastDcOut).let { if (it.isFinite()) it else 0.0 }
        lastDcIn = safeQuantized
        lastDcOut = dc

        // The safety nonlinearity must precede decimation, including envelope/gain boosts.
        val limited = SynthAudioCommon.softLimit(dc * gain)
        // Asymmetric clipping and time-varying gain can introduce a new mean after the first blocker.
        val gainStaged = limited - finalDcIn + dcCoeff * finalDcOut
        finalDcIn = limited
        finalDcOut = gainStaged
        val emitted = if (steepFir != null) {
            if (firStage1 != null) {
                firStage1.push(gainStaged)
                if ((tick and 1) == 1) steepFir.push(firStage1.decimate())
            } else {
                steepFir.push(gainStaged)
            }
            if ((tick and (oversample - 1)) == oversample - 1) {
                outputSample = steepFir.decimate()
                true
            } else false
        } else if (firStage1 != null) {
            firStage1.push(gainStaged)
            if (oversample == 4) {
                if ((tick and 1) == 1) {
                    requireNotNull(firStage2).push(firStage1.decimate())
                }
                if ((tick and 3) == 3) {
                    outputSample = requireNotNull(firStage2).decimate()
                    true
                } else {
                    false
                }
            } else {
                if ((tick and 1) == 1) {
                    outputSample = firStage1.decimate()
                    true
                } else {
                    false
                }
            }
        } else {
            val prefiltered = aaIirFirst?.process(gainStaged) ?: gainStaged
            if (aaIirFirst != null && (tick and 1) == 0) false else {
                val filtered = requireNotNull(aaIir).process(prefiltered)
                if ((tick and (oversample - 1)) == oversample - 1) {
                    outputSample = filtered
                    true
                } else false
            }
        }
        if (emitted) {
            outputSample *= outputHeadroom
            if (!outputSample.isFinite()) outputSample = 0.0
            if (limitOutputPeak) outputSample = SynthAudioCommon.softLimit(outputSample, ceiling = 0.999, knee = 0.97)
            captureWriter?.record(outputSample)
        }
        return emitted
    }
}

/**
 * Zero-allocation primitive XorShift64 PRNG for hot audio synthesis loops.
 */
