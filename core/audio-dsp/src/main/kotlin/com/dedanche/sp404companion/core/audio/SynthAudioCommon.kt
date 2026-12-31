package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/** Shared BPM clamping helper used across storage, export, USB MIDI clock, and UI. */
object TempoLimits {
    fun clamp(bpm: Int): Int = bpm.coerceIn(40, 200)
}

class FastAudioRng(seed: Long) {
    private var state: Long = if (seed == 0L) -0x61c8864680b583ebL else seed

    fun nextLong(): Long {
        var x = state
        x = x xor (x shl 13)
        x = x xor (x ushr 7)
        x = x xor (x shl 17)
        state = x
        return x
    }

    /** Returns uniform Double in [0.0, 1.0). */
    fun nextUnitDouble(): Double = ((nextLong() ushr 11) * (1.0 / 9007199254740992.0))

    /** Returns uniform Double in [-1.0, 1.0). */
    fun nextSignedDouble(): Double = nextUnitDouble() * 2.0 - 1.0

    /** Alias for nextSignedDouble() used by physical/synth engines. */
    fun nextSigned(): Double = nextSignedDouble()

    fun nextDouble(min: Double, max: Double): Double = min + (max - min) * nextUnitDouble()

    fun nextBoolean(): Boolean = (nextLong() and 1L) != 0L
}

object SynthAudioCommon {
    /** Retain a short floor tail; avoid keeping multi-second buffers of inaudible resonator state. */
    fun trimRenderedTail(pcm: ShortArray): ShortArray {
        if (pcm.size <= OfflineRenderRate.current / 10) {
            FloatRenderCapture.finalizeWithTrim(pcm.size, trimmed = false)
            return pcm
        }
        val length = FloatRenderCapture.tailLength(pcm.size)
            ?: RenderTailPolicy.length(pcm.size, OfflineRenderRate.current) { abs(pcm[it].toDouble()) / 32768.0 }
        if (length == pcm.size) {
            FloatRenderCapture.finalizeWithTrim(pcm.size, trimmed = false)
            return pcm
        }
        val out = pcm.copyOf(length)
        val fade = minOf(OfflineRenderRate.current / 200, length / 4)
        for (i in 0 until fade) {
            val idx = out.lastIndex - i
            out[idx] = (out[idx] * (i.toDouble() / fade)).roundToInt().toShort()
        }
        out[0] = 0
        out[out.lastIndex] = 0
        FloatRenderCapture.finalizeWithTrim(length, trimmed = true)
        return out
    }


    private const val SIN_LUT_SIZE = 4096
    private const val SIN_LUT_MASK = SIN_LUT_SIZE - 1
    private const val INV_TWO_PI = 1.0 / (2.0 * PI)
    private val SIN_LUT = DoubleArray(SIN_LUT_SIZE) { i ->
        sin(2.0 * PI * i.toDouble() / SIN_LUT_SIZE)
    }

    /** Fast linearly interpolated sine for normalized phase in [0.0, 1.0) (~96 dB SNR). */
    fun fastSinNorm(phaseNorm: Double): Double {
        if (!phaseNorm.isFinite()) return 0.0
        if (phaseNorm >= 0.0 && phaseNorm < 1.0) return fastSinUnitPhase(phaseNorm)
        val wrapped = phaseNorm - floor(phaseNorm)
        return fastSinUnitPhase(if (wrapped >= 1.0) 0.0 else wrapped)
    }

    /** Same interpolation for oscillators whose phase is already in [0, 1). */
    fun fastSinUnitPhase(phase: Double): Double {
        val pos = phase * SIN_LUT_SIZE
        val rawIdx = pos.toInt()
        val i0 = rawIdx and SIN_LUT_MASK
        val i1 = (i0 + 1) and SIN_LUT_MASK
        val frac = pos - rawIdx
        return SIN_LUT[i0] + (SIN_LUT[i1] - SIN_LUT[i0]) * frac
    }

    /** Fast linearly interpolated sine for radian phase (~96 dB SNR). */
    fun fastSinRad(radians: Double): Double = fastSinNorm(radians * INV_TWO_PI)

    /** Fast linearly interpolated cosine for normalized phase in [0.0, 1.0). */
    fun fastCosNorm(phaseNorm: Double): Double = fastSinNorm(phaseNorm + 0.25)

    /**
     * PolyBLEP (Polynomial Band-Limited Step) residual for anti-aliased rectangular/sawtooth edges.
     */
    /** Integrated BLEP corrects triangle slope changes without truncating its fundamental. */
    fun bandLimitedTriangle(phase: Double, dt: Double): Double {
        val p = phase - floor(phase)
        val shifted = (p + .25).let { it - floor(it) }
        val naive = 1.0 - 4.0 * abs(shifted - .5)
        fun blamp(t: Double): Double = when {
            t < dt -> (1.0 - t / dt).pow(3.0) / 3.0
            t > 1.0 - dt -> (1.0 + (t - 1.0) / dt).pow(3.0) / 3.0
            else -> 0.0
        }
        if (dt <= 0.0) return naive
        val valley = (p - .75).let { it - floor(it) }
        val peak = (p - .25).let { it - floor(it) }
        return naive + 4.0 * dt * (blamp(valley) - blamp(peak))
    }

    fun polyBlep(t: Double, dt: Double): Double {
        if (dt <= 0.0 || !dt.isFinite()) return 0.0
        return when {
            t < dt -> {
                val x = t / dt
                x + x - x * x - 1.0
            }
            t > 1.0 - dt -> {
                val x = (t - 1.0) / dt
                x * x + x + x + 1.0
            }
            else -> 0.0
        }
    }

    fun saturate(sample: Double, drive: Double, character: DriveCharacter): Double {
        if (!sample.isFinite()) return 0.0
        if (drive <= 0.0 || !drive.isFinite()) return sample
        val autoGain = 1.0 / sqrt(1.0 + 0.6 * drive)
        val sat = when (character) {
            DriveCharacter.CLEAN -> {
                val gain = 1.0 + drive * 2.0
                softLimit(sample * gain)
            }
            DriveCharacter.TAPE_WARMTH -> {
                val gain = 1.0 + drive * 5.0
                val wet = tanh(sample * gain) / tanh(gain)
                sample + drive * (wet - sample)
            }
            DriveCharacter.TUBE_ASYMMETRIC -> {
                // Smooth monotonic asymmetric soft-clipping curve producing even harmonics without foldback
                val gain = 1.0 + drive * 5.0
                val x = sample * gain
                val bias = 0.14 * drive
                val asymGain = if (x >= 0.0) 1.0 + bias else 1.0 - bias
                val wet = tanh(x * asymGain)
                val norm = if (gain > 1.0) tanh(gain) else 1.0
                val saturated = wet / norm
                sample + drive * (saturated - sample)
            }
            DriveCharacter.WAVEFOLD -> {
                // Sinusoidal wavefolding shaper for aggressive metallic drill bite
                val gain = 1.0 + drive * 6.0
                val x = sample * gain
                val wet = sin(x * (PI * 0.5))
                sample * (1.0 - drive * 0.7) + wet * (drive * 0.7)
            }
        }
        return sat * autoGain
    }

    fun quantizeVintage(sample: Double, mode: VintageMode): Double {
        if (!sample.isFinite()) return 0.0
        return when (mode) {
            VintageMode.CLEAN_16BIT -> sample
            VintageMode.VINTAGE_12BIT -> {
                val levels = 2048.0
                (sample * levels).roundToInt() / levels
            }
            VintageMode.LOFI_8BIT -> {
                val levels = 128.0
                (sample * levels).roundToInt() / levels
            }
        }
    }

    fun transientMultiplier(
        timeSeconds: Double,
        punch: Float,
        durationSeconds: Double = 0.015,
        sustainPunch: Float = 0f
    ): Double {
        if ((!punch.isFinite() || punch == 0f) && (!sustainPunch.isFinite() || sustainPunch == 0f)) return 1.0
        val attackMult = if (punch.isFinite() && punch != 0f && timeSeconds < durationSeconds) {
            val u = (timeSeconds / durationSeconds).coerceIn(0.0, 1.0)
            val window = 0.5 * (1.0 + cos(PI * u))
            (1.0 + punch.toDouble() * window * 1.5).coerceAtLeast(0.0)
        } else 1.0

        val sustainMult = if (sustainPunch.isFinite() && sustainPunch != 0f && timeSeconds > durationSeconds) {
            val tBody = timeSeconds - durationSeconds
            val u = (tBody / 0.02).coerceIn(0.0, 1.0)
            val fadeIn = 0.5 * (1.0 - cos(PI * u))
            (1.0 + sustainPunch.toDouble() * 0.8 * fadeIn).coerceAtLeast(0.0)
        } else 1.0

        return attackMult * sustainMult
    }

    /**
     * Transparent soft-knee limiter ensuring synthesizer outputs never clip past the digital ceiling.
     * Linear up to [knee] (-1.4 dBFS by default), smoothly compressing higher transients with tanh
     * towards [ceiling] (0.95 by default) to preserve dynamic punch without hard flat-top clipping.
     */
    fun softLimit(sample: Double, ceiling: Double = 0.95, knee: Double = 0.85): Double {
        if (!sample.isFinite()) return 0.0
        val absVal = abs(sample)
        if (absVal <= knee) return sample
        val headroom = ceiling - knee
        val excess = absVal - knee
        val compressed = knee + headroom * tanh(excess / headroom)
        return if (sample >= 0.0) compressed else -compressed
    }

    /**
     * Unified kit-aware stereo renderer using LR4 120 Hz mono-sub phase lock, role panning,
     * complementary allpass decorrelation, and damped early-reflection stereo room staging.
     */
    private fun renderStereoCoreFloat(
        pad: KitPad, mono: FloatArray, sampleRate: Int, checkCancelled: () -> Unit = {}
    ): FloatArray {
        if (mono.isEmpty()) return OfflineFloatAdmission.floats(0)
        // [OLD] sample-bank pads are strictly 100% dry (no room reflection, no Haas delay, no allpass decorrelation)
        if (pad.vintageDrumPatch?.isMachineVoice == true) {
            return OfflineFloatAdmission.floats(mono.size * 2) { idx ->
                if ((idx and 1023) == 0) checkCancelled()
                val s = mono[idx ushr 1]
                if (s.isFinite()) s else 0f
            }
        }

        pad.malletPatch?.let { bar ->
            // Mid/side pair shared with AudioCore. Includes bar-width dipole decorrelation.
            // Summing to mono (L + R = 2*x) recovers the dry bar with zero phase cancellation.
            val out = OfflineFloatAdmission.floats(mono.size * 2)
            val a = sampleRate / 250
            val b = sampleRate / 125
            val pole = 1f - kotlin.math.exp(-1005.31f / sampleRate)
            val dipoleHz = (bar.fundamentalHz * 2.2f).coerceIn(380f, 3600f)
            val t = kotlin.math.tan(PI * dipoleHz / sampleRate).toFloat()
            val apCoeff = (t - 1f) / (t + 1f)
            var apX1 = 0f
            var apY1 = 0f
            var low = 0f
            val width = bar.stageWidth
            for (i in mono.indices) {
                if ((i and 1023) == 0) checkCancelled()
                val raw = mono[i]
                val x = if (raw.isFinite()) raw.coerceIn(-1f, 1f) else 0f
                val apOut = apCoeff * x + apX1 - apCoeff * apY1
                apX1 = x
                apY1 = apOut
                val dipole = (apOut - x) * 0.14f
                val eRaw = if (i >= a) mono[i - a] else 0f
                val lRaw = if (i >= b) mono[i - b] else 0f
                val early = if (eRaw.isFinite()) eRaw * .072f else 0f
                val late = if (lRaw.isFinite()) lRaw * .046f else 0f
                val image = .29f * bar.stagePosition * x + dipole + early - late
                low += pole * (image - low)
                val fade = minOf(1f, (mono.lastIndex - i).toFloat() / a.coerceAtLeast(1))
                val room = 1f - kotlin.math.abs(x)
                val side = ((image - low) * width * fade).coerceIn(-room, room)
                out[2 * i] = x - side
                out[2 * i + 1] = x + side
            }
            return out
        }
        val isVintageKick = pad.vintageDrumPatch?.let {
            VintageDrumSynth.hasActivePreset(it.presetId) && VintageDrumSynth.presetInfo(it.presetId).familyId == 0
        } == true
        val isLowAnchor = (
            pad.sub808Patch != null ||
                isVintageKick ||
                (pad.padIndex in 0..1 && pad.drumPatch?.rhythmModel == null) ||
                pad.voice == DrumVoice.KICK
            )
        if (isLowAnchor) {
            return OfflineFloatAdmission.floats(mono.size * 2) { idx ->
                if ((idx and 1023) == 0) checkCancelled()
                val s = mono[idx ushr 1]
                if (s.isFinite()) s else 0f
            }
        }

        val panTable = doubleArrayOf(
            0.0, 0.0, 0.06, -0.06,
            -0.22, 0.22, -0.32, 0.32,
            -0.16, 0.16, -0.26, 0.26,
            -0.12, 0.12, -0.34, 0.34
        )
        val worldPercussion = pad.isWorldPercussion()
        val pan = when {
            isLowAnchor -> 0.0
            else -> panTable[pad.padIndex and 15] * if (worldPercussion) 0.25 else 1.0
        }
        val clap = pad.hybridPatch?.takeIf { it.voice == DrumVoice.CLAP && SynthesisRenderProfile.current.expressive }
        val hybMetal = pad.hybridPatch?.voice in setOf(DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL)
        val hybSnarePerc = pad.hybridPatch?.voice in setOf(DrumVoice.SNARE, DrumVoice.RIMSHOT, DrumVoice.PERC)
        val fmWide = pad.fmPatch?.let { fm ->
            fm.chordSemitones.size >= 2 ||
                fm.algorithm == FmAlgorithm.DUAL_CARRIER_1_2 ||
                fm.algorithm == FmAlgorithm.DUAL_STACK_43_21 ||
                fm.algorithm == FmAlgorithm.PARALLEL_4_CARRIER ||
                fm.algorithm == FmAlgorithm.Y_BRANCH_3_TO_12
        } == true
        val fmMetal = pad.fmPatch?.voice in setOf(DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL)
        val width = when {
            isLowAnchor -> 0.0
            clap != null -> .17 + .105 * clap.stroke + .09 * clap.roughness
            hybMetal -> 0.38
            hybSnarePerc -> 0.26
            fmMetal -> 0.44
            fmWide -> 0.42
            else -> if (worldPercussion) 0.12 else 0.32
        }
        val roomMix = when {
            isLowAnchor -> 0.0
            worldPercussion -> 0.04
            fmWide -> 0.11
            fmMetal -> 0.10
            pad.padIndex >= 4 -> 0.08
            else -> 0.03
        }

        val angle = (pan + 1.0) * (PI * 0.25)
        val sqrt2 = sqrt(2.0)
        val leftGain = cos(angle) * sqrt2
        val rightGain = sin(angle) * sqrt2

        // 24 dB/oct Linkwitz-Riley sub crossover keeps bass <= 120 Hz strictly phase-locked center
        val subCrossover = CleanSubCrossover(120.0, sampleRate)
        val rateScale = (sampleRate / 48000).coerceAtLeast(1)
        val ap1Coeff = allPassAtRenderRate(0.42, rateScale)
        val ap2Coeff = allPassAtRenderRate(-0.34, rateScale)
        val haasDelay = (0.0065 * sampleRate).roundToInt().coerceIn(32, 768)
        val haasBuf = DoubleArray(haasDelay)
        var haasIdx = 0

        // Short prime early-reflection room taps (2.9 ms / 4.7 ms / 7.1 ms) damped above ~6.5 kHz
        val erLen = (0.0075 * sampleRate).roundToInt().coerceIn(48, 1024)
        val erTap1 = (0.0029 * sampleRate).roundToInt().coerceIn(8, erLen - 1)
        val erTap2 = (0.0047 * sampleRate).roundToInt().coerceIn(12, erLen - 1)
        val erTap3 = (0.0071 * sampleRate).roundToInt().coerceIn(16, erLen - 1)
        val erBuf = DoubleArray(erLen)
        var erIdx = 0
        val erDampAlpha = 1.0 - exp(-2.0 * PI * 6500.0 / sampleRate)
        var erLpState = 0.0

        var ap1X1 = 0.0
        var ap1Y1 = 0.0
        var ap2X1 = 0.0
        var ap2Y1 = 0.0

        val out = OfflineFloatAdmission.floats(mono.size * 2)
        val tailFade = minOf(32 * rateScale, mono.size / 4)
        for (i in mono.indices) {
            RenderCancellation.checkpoint(i)
            if ((i and 1023) == 0) checkCancelled()
            val s = if (mono[i].isFinite()) mono[i].toDouble() else 0.0
            subCrossover.split(s)
            val subMono = subCrossover.low
            val high = subCrossover.high

            val ap1Out = -ap1Coeff * high + ap1X1 + ap1Coeff * ap1Y1
            ap1X1 = high
            ap1Y1 = ap1Out
            val ap2Out = -ap2Coeff * ap1Out + ap2X1 + ap2Coeff * ap2Y1
            ap2X1 = ap1Out
            ap2Y1 = ap2Out

            val haasTap = haasBuf[haasIdx]
            haasBuf[haasIdx] = ap2Out
            haasIdx = if (haasIdx + 1 >= haasDelay) 0 else haasIdx + 1

            erLpState += erDampAlpha * (high - erLpState)
            erBuf[erIdx] = erLpState
            val t1 = erBuf[if (erIdx >= erTap1) erIdx - erTap1 else erIdx - erTap1 + erLen]
            val t2 = erBuf[if (erIdx >= erTap2) erIdx - erTap2 else erIdx - erTap2 + erLen]
            val t3 = erBuf[if (erIdx >= erTap3) erIdx - erTap3 else erIdx - erTap3 + erLen]
            erIdx = if (erIdx + 1 >= erLen) 0 else erIdx + 1

            val roomL = (t1 * 0.55 - t2 * 0.35 + t3 * 0.25) * roomMix
            val roomR = (-t1 * 0.35 + t2 * 0.55 - t3 * 0.25) * roomMix

            val transientCenterLock = (i.toDouble() / (0.0022 * sampleRate)).coerceIn(0.0, 1.0)
            val side = (haasTap * 0.55 + ap2Out * 0.45) * width * transientCenterLock
            val l = subMono + high * leftGain + side + roomL
            val r = subMono + high * rightGain - side + roomR

            val endWin = if (tailFade > 0 && i >= mono.size - tailFade) {
                0.5 * (1.0 - cos(PI * (mono.size - 1 - i).toDouble() / tailFade))
            } else {
                1.0
            }
            out[i * 2] = (softLimit(l, ceiling = 0.98, knee = 0.88) * endWin).toFloat()
            out[i * 2 + 1] = (softLimit(r, ceiling = 0.98, knee = 0.88) * endWin).toFloat()
        }
        return out
    }

    /**
     * Renders a mono-compatible, engine-aware 48 kHz interleaved stereo [ShortArray] ([L0, R0, ...])
     * from any [KitPad]'s mono PCM using LR4 120 Hz mono-sub crossover and role-aware early reflections.
     */
    fun renderStereoFromMonoPad(pad: KitPad, sampleRate: Int = 48000): ShortArray {
        val mono = pad.pcm
        if (mono.isEmpty()) return ShortArray(0)
        val monoFloat = OfflineFloatAdmission.floats(mono.size) { mono[it] / 32768.0f }
        val stereoFloat = renderStereoCoreFloat(pad, monoFloat, sampleRate)
        val out = ShortArray(stereoFloat.size) { i ->
            (stereoFloat[i] * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return if (pad.isWorldPercussion()) reservePercussionHeadroom(out) else out
    }

    /**
     * Float32 counterpart to [renderStereoFromMonoPad] preserving full IEEE-754 dynamic range
     * without 16-bit intermediate quantization.
     */
    fun renderStereoFromMonoFloat(
        pad: KitPad, mono: FloatArray, sampleRate: Int = 48000, checkCancelled: () -> Unit = {}
    ): FloatArray {
        val out = renderStereoCoreFloat(pad, mono, sampleRate, checkCancelled)
        return if (pad.isWorldPercussion()) reservePercussionHeadroomFloat(out) else out
    }
}

fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
    (if (isFinite()) this else fallback).coerceIn(min, max)
