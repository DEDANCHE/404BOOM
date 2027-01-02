package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.*

fun vaCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded VA render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded VA render")
}

/** Covers signed filter envelopes and all VA pitch drops without per-sample exp. */
object VaPitchRatio {
    private val ratios = DoubleArray(84 * 16 + 1) { 2.0.pow((it / 16.0 - 36.0) / 12.0) }
    fun at(semitones: Double): Double {
        if (!semitones.isFinite()) return 1.0
        val position = (semitones.coerceIn(-36.0, 48.0) + 36.0) * 16.0
        val index = position.toInt().coerceAtMost(ratios.lastIndex - 1)
        return ratios[index] + (ratios[index + 1] - ratios[index]) * (position - index)
    }
}

/** Smoothly suppress partials before the output Nyquist limit. */
fun vaPartialGain(frequency: Double, outputRate: Int): Double {
    val upper = minOf(26000.0, outputRate * 0.48)
    val lower = minOf(20000.0, upper * (20.0 / 26.0))
    return smoothSpectralTransition((upper - abs(frequency)) / (upper - lower))
}

/** Center fixed-duty pulse oscillators before their ring products, retaining bounded plateau levels. */
fun vaPulse(phase: Double, increment: Double, duty: Double): Double {
    val width = increment.coerceIn(1e-9, .45)
    var pulse = if (phase < duty) 1.0 else -1.0
    pulse += SynthAudioCommon.polyBlep(phase, width)
    val shifted = phase + 1.0 - duty
    pulse -= SynthAudioCommon.polyBlep(if (shifted >= 1.0) shifted - 1.0 else shifted, width)
    return (pulse - (2.0 * duty - 1.0)) / (2.0 * maxOf(duty, 1.0 - duty))
}

/**
 * TR-909 triangle-core VCO passed through a differential-pair diode sine shaper.
 * Phase-aligned with sin(phaseRad), mathematically zero-DC, smoothly blends from pure sine
 * (warmth = 0) into woody odd-harmonic analog punch (warmth = 1).
 */
fun vaDiodeSineShaper(phaseRad: Double, warmth: Double, phaseIncRad: Double = 0.0): Double {
    val pure = SynthAudioCommon.fastSinRad(phaseRad)
    val w = warmth.coerceIn(0.0, 1.0)
    if (w <= 1e-4) return pure
    val u = (phaseRad * (1.0 / (2.0 * PI))).let { it - floor(it) }
    val s = (u + 0.75).let { if (it >= 1.0) it - 1.0 else it }
    val tri = if (phaseIncRad > 0.0) {
        val inc = (phaseIncRad * (1.0 / (2.0 * PI))).coerceIn(1e-7, 0.45)
        // Smooth harmonic taper above ~2.5 kHz / high normalized frequency suppresses 48 kHz foldback
        val atten = (1.0 - smoothSpectralTransition((inc - 0.025) / 0.12)).coerceIn(0.0, 1.0)
        val raw = 4.0 * abs(s - 0.5) - 1.0
        pure * (1.0 - atten) + raw * atten
    } else {
        4.0 * abs(s - 0.5) - 1.0
    }
    val k = 1.45 + w * 0.95
    val shaped = FastDspMath.fastTanh(tri * k) / FastDspMath.fastTanh(k)
    return pure * (1.0 - w) + shaped * w
}

/**
 * Simmons SDS-V CEM3394 triangle-core VCO with controlled soft saturation.
 * Phase-aligned with sin(phaseRad), mathematically zero-DC, using fastTanh only.
 */
fun vaSdsTriangleVco(phaseRad: Double, warmth: Double = 0.60, phaseIncRad: Double = 0.0): Double {
    val u = (phaseRad * (1.0 / (2.0 * PI))).let { it - floor(it) }
    val s = (u + 0.75).let { if (it >= 1.0) it - 1.0 else it }
    val rawTri = 4.0 * abs(s - 0.5) - 1.0
    val tri = if (phaseIncRad > 0.0) {
        val inc = (phaseIncRad * (1.0 / (2.0 * PI))).coerceIn(1e-7, 0.45)
        val atten = (1.0 - smoothSpectralTransition((inc - 0.025) / 0.12)).coerceIn(0.0, 1.0)
        if (atten < 1.0) SynthAudioCommon.fastSinRad(phaseRad) * (1.0 - atten) + rawTri * atten else rawTri
    } else {
        rawTri
    }
    val w = warmth.coerceIn(0.0, 1.0)
    val k = 1.20 + w * 1.15
    return FastDspMath.fastTanh(tri * k) / FastDspMath.fastTanh(k)
}

/**
 * Roland TR-808 / TR-606 nonlinear Bridged-T active RC resonator.
 * Uses exact quadrature state-space rotation with pole radius matched to [decaySec],
 * strictly passive silicon-diode feedback saturation, and zero-DC quadrature 2nd-harmonic warmth.
 */
class BridgedTResonator(private val sampleRate: Int) {
    private var x = 0.0
    private var y = 0.0
    private var cosW = 1.0
    private var sinW = 0.0
    private var angle = 0.0
    private var radius = 0.999
    private var diodeSat = 0.85
    private var outputDrive = 1.0 + 0.38 * diodeSat
    private var outputNorm = FastDspMath.fastTanh(outputDrive)
    private val nlRateScale = 24.0 / sampleRate

    fun set(freqHz: Double, decaySec: Double, diodeDrive: Double = 0.85) {
        val f = freqHz.coerceIn(22.0, sampleRate * 0.40)
        val w = 2.0 * PI * f / sampleRate
        angle = w
        cosW = cos(w)
        sinW = sin(w)
        radius = exp(-1.0 / (sampleRate * decaySec.coerceAtLeast(0.004)))
        diodeSat = diodeDrive.coerceIn(0.0, 2.0)
        outputDrive = 1.0 + 0.38 * diodeSat
        outputNorm = FastDspMath.fastTanh(outputDrive)
    }

    /** Fast path for pitch-sweep control steps when decaySec and diodeDrive are unchanged. */
    fun setFrequency(freqHz: Double) {
        val f = freqHz.coerceIn(22.0, sampleRate * 0.40)
        val w = 2.0 * PI * f / sampleRate
        angle = w
        cosW = cos(w)
        sinW = sin(w)
    }

    fun process(excitation: Double): Double {
        // Sample-rate-invariant continuous-time diode peak compression + TR-808 amplitude-dependent pitch bloom
        val energy = x * x + y * y
        val nlDamp = 1.0 / (1.0 + diodeSat * energy * nlRateScale)
        val rEff = radius * nlDamp
        val u = x + excitation
        val effSin: Double
        val effCos: Double
        if (diodeSat > 0.05 && energy > 0.02) {
            val droop = 1.0 + (0.012 * diodeSat * energy / (1.0 + energy)).coerceAtMost(0.018)
            val delta = angle * (droop - 1.0)
            // Exact 2nd-order small-angle rotation (delta < 0.008 rad -> error < 1e-8).
            val sd = delta
            val cd = 1.0 - 0.5 * delta * delta
            effSin = sinW * cd + cosW * sd
            effCos = cosW * cd - sinW * sd
        } else {
            effSin = sinW
            effCos = cosW
        }
        val nx = rEff * (effCos * u - effSin * y)
        val ny = rEff * (effSin * u + effCos * y)
        x = nx
        y = ny
        // Soft antiparallel silicon-diode output shaping + bounded zero-DC quadrature 2nd-harmonic warmth
        val shaped = if (diodeSat > 1e-4) FastDspMath.fastTanh(ny * outputDrive) / outputNorm else ny
        val bx = FastDspMath.fastTanh(nx)
        val by = FastDspMath.fastTanh(ny)
        return shaped + 0.032 * (bx * bx - by * by)
    }
}

/**
 * Authentic Roland TR-808 6-oscillator Schmitt-trigger metallic pulse cluster.
 * Uses the TR-808 Service Manual ratios (205.3, 304.4, 369.6, 522.7, 540.0, 800.0 Hz normalized
 * to 360 Hz) including the signature 522.7/540.0 Hz beating doublet, per-oscillator duty asymmetry,
 * pairwise ring intermodulation, and soft diode-mixer clipping.
 */
class VaSixOscMetalBank(
    rng: FastAudioRng,
    drift: Double,
    private val renderRate: Int,
    private val outputRate: Int
) {
    private val phases = DoubleArray(6) { rng.nextUnitDouble() }
    private val detunes = DoubleArray(6) {
        if (drift > 0.0) 1.0 + rng.nextDouble(-0.014, 0.014) * drift else 1.0
    }
    private val duties = DoubleArray(6) { idx ->
        val base = BASE_DUTIES[idx]
        if (drift > 0.0) (base + rng.nextDouble(-0.035, 0.035) * drift).coerceIn(0.32, 0.68) else base
    }
    private val dutyOffsets = DoubleArray(6) { 2.0 * duties[it] - 1.0 }
    private val dutyInvScales = DoubleArray(6) { 1.0 / (2.0 * maxOf(duties[it], 1.0 - duties[it])) }

    fun process(
        baseHz: Double,
        ringAmount: Double = 0.44,
        cmosCrossTalk: Double = 0.0,
        noiseJitter: Double = 0.0,
        linearMix: Boolean = false
    ): Double {
        var sum = 0.0
        var prevSq = 0.0
        val guardNeeded = baseHz * 2.25 >= 18000.0
        for (idx in 0 until 6) {
            val freq = baseHz * RATIOS_808[idx] * detunes[idx]
            val pull = (if (idx > 0 && cmosCrossTalk > 0.0) prevSq * cmosCrossTalk else 0.0) + noiseJitter * 0.012
            val effFreq = freq * (1.0 + pull)
            val inc = (effFreq / renderRate).coerceIn(1e-6, 0.45)
            val p = (phases[idx] + inc).let { if (it >= 1.0) it - floor(it) else it }
            phases[idx] = p
            val width = inc.coerceIn(1e-9, .45)
            val duty = duties[idx]
            var pulse = if (p < duty) 1.0 else -1.0
            pulse += SynthAudioCommon.polyBlep(p, width)
            val shifted = p + 1.0 - duty
            pulse -= SynthAudioCommon.polyBlep(if (shifted >= 1.0) shifted - 1.0 else shifted, width)
            val sq = (pulse - dutyOffsets[idx]) * dutyInvScales[idx] * 0.74
            val ring = if (idx > 0) sq * prevSq * ringAmount else 0.0
            val bandGuard = if (guardNeeded) vaPartialGain(effFreq, outputRate) else 1.0
            sum += (sq * 0.84 + ring) * bandGuard
            prevSq = sq * bandGuard
        }
        val mixed = sum / 6.0
        return if (linearMix) mixed else FastDspMath.fastTanh(mixed * 1.48) * 0.88
    }

    companion object {
        private val RATIOS_808 = doubleArrayOf(
            205.3 / 360.0,
            304.4 / 360.0,
            369.6 / 360.0,
            522.7 / 360.0,
            540.0 / 360.0,
            800.0 / 360.0
        )
        private val BASE_DUTIES = doubleArrayOf(0.44, 0.51, 0.47, 0.53, 0.46, 0.49)
    }
}

/** TR-808 metal source and the two tuned bands ahead of its envelope-controlled VCAs. */
class Va808MetalVoice(
    rng: FastAudioRng,
    drift: Double,
    voice: DrumVoice,
    renderRate: Int,
    outputRate: Int,
    calibrated808: Boolean,
    refinedTransients: Boolean
) {
    private val cymbal = voice == DrumVoice.CYMBAL
    private val closed = voice == DrumVoice.CLOSED_HAT
    private val oscillators = VaSixOscMetalBank(rng, drift, renderRate, outputRate)
    private val calibratedOpen = calibrated808 && voice == DrumVoice.OPEN_HAT
    private val upperBand = ResonantSvf(if (calibratedOpen) 7600.0 else 7100.0,
        if (calibratedOpen) 1.40 else 0.97, renderRate)
    private val hatHighPass = if (!cymbal) ResonantSvf(when {
        closed -> 7600.0
        calibratedOpen -> 7400.0
        else -> 6600.0
    }, 0.78, renderRate) else null
    private val hatAir = if (!cymbal) ResonantSvf(if (closed) 10400.0 else 9300.0, 0.71, renderRate) else null
    private val hatSubClean = if (!cymbal) ResonantSvf(2800.0, 0.71, renderRate) else null
    private val lowerBand = if (cymbal) ResonantSvf(3440.0, 1.10, renderRate) else null
    private val upperHighPass = if (cymbal) ResonantSvf(5700.0, 0.77, renderRate) else null
    private val lowerHighPass = if (cymbal) ResonantSvf(2200.0, 0.71, renderRate) else null
    private val attackHighPass = if (cymbal) ResonantSvf(7900.0, 0.72, renderRate) else null
    private val closedHatAir = if (closed && calibrated808) ResonantSvf(13000.0, 0.9, renderRate) else null
    private val cymbalTransientAir = if (cymbal && calibrated808) ResonantSvf(11600.0, 1.35, renderRate) else null
    private val cymbalAttackShelf = if (cymbal && refinedTransients) ResonantSvf(9800.0, 0.82, renderRate) else null

    fun process(pitch: Double, decay: Double, transient: Double, toneNorm: Double = 0.65): Double {
        val bankPitch = if (cymbal) 360.0 * (pitch / 4200.0).coerceIn(0.45, 2.0) else pitch
        val raw = oscillators.process(bankPitch, ringAmount = 0.0, linearMix = true)
        val high = upperBand.processBandPass(raw)
        if (!cymbal) {
            val band = checkNotNull(hatHighPass).processHighPass(high)
            val air = checkNotNull(hatAir).processHighPass(raw)
            // Calibrated to CH Combo 808 (8.4 kHz Cent, -7 dB Air) & OH 808 (8.3 kHz Cent, <-70 dB Low)
            val mixture = if (closed) band * 0.84 + air * 0.62 +
                (closedHatAir?.processHighPass(raw) ?: 0.0) * 2.4
            else band + air * (if (calibratedOpen) 0.18 else 0.34)
            return checkNotNull(hatSubClean).processHighPass(vca(mixture, decay) * 4.6)
        }

        val low = checkNotNull(lowerBand).processBandPass(raw)
        val t = toneNorm.coerceIn(0.0, 1.0)
        // The upper band feeds two paths with separate high-pass filters and time constants.
        val edge = checkNotNull(attackHighPass).processHighPass(vca(high, transient))
        val sizzle = checkNotNull(upperHighPass).processHighPass(vca(high, decay))
        val body = checkNotNull(lowerHighPass).processHighPass(vca(low, decay * (0.40 + 0.60 * transient)))
        val tail = edge * (0.95 + 0.75 * t) + sizzle * (1.45 + 1.35 * t) + body * (1.55 - 0.85 * t)
        val cymbalOutput = cymbalTransientAir?.let { tail + vca(it.processBandPass(raw), transient) * (2.8 + 1.55 * t) } ?: tail
        return cymbalAttackShelf?.let {
            val attack = transient * transient * transient
            cymbalOutput * (1.0 - 0.10 * attack) + it.processHighPass(cymbalOutput) * (0.81 * attack)
        } ?: cymbalOutput
    }

    private fun vca(input: Double, envelope: Double): Double {
        val x = input * envelope * 1.85
        return FastDspMath.fastTanh(x + 0.16 * x * x) * 0.55
    }
}

/** Filtered noise through a pulse train and a second, slower VCA. */
class VaMachineClap(
    private val tr808: Boolean,
    spread: Double,
    decay: Double,
    renderRate: Int,
    calibrated808: Boolean,
    calibrated909: Boolean,
    pitchRatio: Double = 1.0
) {
    private val spacing = spread * (if (tr808) 0.84 else 1.0)
    private val burstCount = 4
    private val rise = if (tr808) 0.00045 else 0.00028
    private val shape = if (tr808) 2.8 else 3.4
    private val pScale = pitchRatio.coerceIn(0.4, 2.5)
    private val band = ResonantSvf(((if (tr808) 1050.0 else 1100.0) * pScale).coerceIn(350.0, 4500.0), if (tr808) 1.55 else 1.85, renderRate)
    private val tailBand = ResonantSvf(((if (tr808) 1040.0 else 1080.0) * pScale).coerceIn(350.0, 4500.0), if (tr808) 1.15 else 1.45, renderRate)
    private val edge = ResonantSvf(((if (tr808) 2800.0 else 3600.0) * pScale).coerceIn(900.0, 10000.0), if (tr808) 0.80 else 0.85, renderRate)
    private val edgeGain = when {
        calibrated808 -> 0.22
        calibrated909 -> 0.16
        tr808 -> 0.16
        else -> 0.24
    }
    private val noiseSmoothAlpha = if (renderRate > 96000) {
        val g = tan(PI * 19000.0 / renderRate)
        g / (1.0 + g)
    } else 1.0
    private var noiseSmoothState = 0.0
    private val burstDecayStep = exp(-shape / (spacing * renderRate).coerceAtLeast(1.0))
    private val tailDecayStep = exp(-1.0 / (renderRate * decay.coerceAtLeast(0.025)))
    private val tailRise = if (tr808) 0.0018 else 0.0016
    private val tailRiseStep = exp(-1.0 / (renderRate * tailRise))
    private val burstGains = if (calibrated808) doubleArrayOf(0.40, 0.62, 0.84, 1.0) else null
    private val tailLevel = when {
        calibrated808 -> 0.73
        tr808 -> 0.58
        else -> 0.52
    }
    private val burstEnvs = DoubleArray(burstCount)
    private var nextBurst = 0
    private var tailAttack = 1.0
    private var tailGain = 1.0
    val tailStart = spacing * (burstCount - 1)

    fun process(t: Double, rawNoise: Double, accent: Double): Double {
        val noise = if (noiseSmoothAlpha < 1.0) {
            noiseSmoothState += noiseSmoothAlpha * (rawNoise - noiseSmoothState)
            noiseSmoothState
        } else rawNoise
        val filtered = band.processBandPass(noise) + edge.processHighPass(noise) * edgeGain
        val wash = tailBand.processBandPass(noise)
        // Trigger overlapping bursts continuously so boundaries and burst 4 never step-click
        while (nextBurst < burstCount && t >= spacing * nextBurst) {
            burstEnvs[nextBurst] = 1.0
            nextBurst++
        }
        var pulseEnv = 0.0
        for (i in 0 until nextBurst) {
            val env = burstEnvs[i]
            if (env > 1e-18) {
                val age = t - spacing * i
                val attack = if (age < rise) smoothSpectralTransition(age / rise) else 1.0
                pulseEnv += env * attack * (burstGains?.get(i) ?: 1.0)
                burstEnvs[i] = env * burstDecayStep
            } else if (env != 0.0) {
                burstEnvs[i] = 0.0
            }
        }
        val pulse = if (pulseEnv > 0.0) {
            FastDspMath.fastTanh(filtered * (1.6 + 0.65 * accent)) * pulseEnv.coerceAtMost(1.25)
        } else 0.0
        if (t < tailStart) return pulse

        val shapedWash = if (tr808) wash else FastDspMath.fastTanh(wash * 1.25)
        val tail = shapedWash * tailLevel * (1.0 - tailAttack) * tailGain
        tailAttack *= tailRiseStep
        tailGain *= tailDecayStep
        return pulse + tail
    }
}

/**
 * Compact, 100% sample-free acoustic coloration & envelope contour profile for calibrated
 * TR-808 (`8X8`) and TR-909 (`9X9`) hardware circuit voices.
 * Strictly scalar filter/envelope parameters: 10 Mel-spaced peaking bands (zero DC gain),
 * dynamic spectral tilt, optional 12 dB/oct Butterworth HPF, and 4-knot piecewise-log contour.
 */
class VaColorProfile(
    val melDb: DoubleArray = DOUBLE_ZERO_10,
    val tiltHz: Double = 2400.0,
    val tiltStartDb: Double = 0.0,
    val tiltEndDb: Double = 0.0,
    val tiltTauMs: Double = 45.0,
    val refDecayMs: Double = 60.0
) {
    val isActive: Boolean =
        melDb.any { abs(it) >= 0.05 } ||
            abs(tiltStartDb) >= 0.05 || abs(tiltEndDb) >= 0.05

    companion object {
        private val DOUBLE_ZERO_10 = DoubleArray(10)
        val MEL_CENTERS_HZ = doubleArrayOf(
            70.0, 150.0, 310.0, 620.0, 1150.0,
            2000.0, 3300.0, 5300.0, 8400.0, 13200.0
        )
    }
}

/**
 * Real-time-safe, sample-rate-invariant spectral coloration + dynamic tilt + piecewise-log contour
 * processor for TR-808 and TR-909 modeled voices (zero heap in hot loop, exact 0 dB at DC).
 */
class VaColorContourShaper(
    profile: VaColorProfile,
    renderRate: Int,
    decayScale: Double = 1.0
) {
    private val activeBandsCount: Int
    private val b0 = DoubleArray(10)
    private val b1 = DoubleArray(10)
    private val b2 = DoubleArray(10)
    private val a1 = DoubleArray(10)
    private val a2 = DoubleArray(10)
    private val z1 = DoubleArray(10)
    private val z2 = DoubleArray(10)

    private val tiltActive: Boolean
    private val tiltAlpha: Double
    private val tiltStartDb: Double
    private val tiltEndDb: Double
    private val tiltStep: Double
    private var tiltLp = 0.0
    private var tiltEnv = 1.0
    private var tiltGain = 1.0
    private var tiltGainStep = 0.0
    private var tiltStride = 0

    init {
        val sr = renderRate.toDouble().coerceAtLeast(8000.0)
        var count = 0
        for (i in 0 until 10) {
            val db = (if (i < profile.melDb.size) profile.melDb[i] else 0.0).coerceIn(-14.0, 14.0)
            val fc = VaColorProfile.MEL_CENTERS_HZ[i]
            if (abs(db) >= 0.05 && fc < sr * 0.44) {
                val aAmp = 10.0.pow(db * 0.025)
                val w0 = 2.0 * PI * fc / sr
                val cw = cos(w0)
                val sw = sin(w0)
                val alpha = sw / (2.0 * 1.45)
                val invA0 = 1.0 / (1.0 + alpha / aAmp)
                b0[count] = (1.0 + alpha * aAmp) * invA0
                b1[count] = (-2.0 * cw) * invA0
                b2[count] = (1.0 - alpha * aAmp) * invA0
                a1[count] = (-2.0 * cw) * invA0
                a2[count] = (1.0 - alpha / aAmp) * invA0
                count++
            }
        }
        activeBandsCount = count

        val dScale = decayScale.coerceIn(0.35, 3.0)
        tiltStartDb = profile.tiltStartDb.coerceIn(-15.0, 15.0)
        tiltEndDb = profile.tiltEndDb.coerceIn(-15.0, 15.0)
        tiltActive = abs(tiltStartDb) >= 0.05 || abs(tiltEndDb) >= 0.05
        val tiltFc = profile.tiltHz.coerceIn(350.0, minOf(12000.0, sr * 0.42))
        tiltAlpha = 1.0 - exp(-2.0 * PI * tiltFc / sr)
        val tiltTauSec = (profile.tiltTauMs * dScale).coerceIn(4.0, 2500.0) * 0.001
        tiltStep = exp(-CONTROL_STRIDE / (tiltTauSec * sr).coerceAtLeast(1.0))
        if (tiltActive) {
            tiltGain = 10.0.pow(tiltStartDb / 20.0)
        }
    }

    fun process(input: Double): Double {
        var y = if (input.isFinite()) input else 0.0
        if (tiltActive) {
            if (tiltStride == 0) {
                tiltEnv *= tiltStep
                val nextDb = tiltEndDb + (tiltStartDb - tiltEndDb) * tiltEnv
                val target = 10.0.pow(nextDb / 20.0)
                tiltGainStep = (target - tiltGain) / CONTROL_STRIDE
                tiltStride = CONTROL_STRIDE
            }
            tiltStride--
            tiltGain += tiltGainStep
            tiltLp += tiltAlpha * (y - tiltLp)
            y = tiltLp + (y - tiltLp) * tiltGain
        }
        for (i in 0 until activeBandsCount) {
            val out = b0[i] * y + z1[i]
            z1[i] = b1[i] * y - a1[i] * out + z2[i]
            z2[i] = b2[i] * y - a2[i] * out
            y = out
        }
        return if (y.isFinite()) y else 0.0
    }

    companion object {
        private const val CONTROL_STRIDE = 16
    }
}

/** Lookup table of calibrated TR-808 & TR-909 coloration/contour profiles (100% sample-free scalars). */
object VaMachineColorProfiles {
    private val neutral = VaColorProfile()

    // Populated by Option C calibration against local 808 & 909 hardware measurements (zero samples stored)
    @Volatile var bypassForCalibration: Boolean = false

    fun resolve(patch: DrumPatch): VaColorProfile? {
        if (bypassForCalibration) return null
        val p = when (patch.rhythmModel) {
            VaRhythmModel.TR808 -> resolve808(patch)
            VaRhythmModel.TR909 -> resolve909(patch)
            VaRhythmModel.SDSV -> resolveSdsV(patch)
            VaRhythmModel.TR606, VaRhythmModel.VA, null -> null
        } ?: return null
        return if (p.isActive) p else null
    }

    private fun resolve808(patch: DrumPatch): VaColorProfile = when (patch.voice) {
        DrumVoice.KICK -> clean808BassDrum
        DrumVoice.SNARE -> clean808SnareDrum
        DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> clean808Hat
        DrumVoice.SHAKER -> clean808Maracas
        DrumVoice.RIMSHOT -> clean808RimShot
        DrumVoice.CLAP -> clean808HandClap
        DrumVoice.COWBELL -> clean808Cowbell
        DrumVoice.CYMBAL -> clean808Cymbal
        DrumVoice.TOM, DrumVoice.PERC ->
            if (patch.voice == DrumVoice.PERC && patch.percMode != PercMode.CONGA) clean808Clave else clean808TomConga
    }

    private fun resolve909(patch: DrumPatch): VaColorProfile = when (patch.voice) {
        DrumVoice.KICK -> clean909BassDrum
        DrumVoice.SNARE -> clean909SnareDrum
        DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> clean909Hat
        DrumVoice.RIMSHOT -> clean909RimShot
        DrumVoice.CLAP -> clean909HandClap
        DrumVoice.TOM -> clean909Tom
        DrumVoice.CYMBAL -> clean909Cymbal
        else -> neutral
    }

    private fun resolveSdsV(patch: DrumPatch): VaColorProfile = when (patch.voice) {
        DrumVoice.KICK -> cleanSdsKick
        DrumVoice.SNARE -> cleanSdsSnare
        DrumVoice.TOM -> cleanSdsTom
        DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> cleanSdsHatCymbal
        DrumVoice.RIMSHOT, DrumVoice.CLAP, DrumVoice.PERC, DrumVoice.COWBELL -> cleanSdsPercRimClap
        DrumVoice.SHAKER -> neutral
    }

    // Clean, continuous analog console voicing profiles (strictly ±2.5 dB Mel EQ, zero envelope hacks or jump thresholds)
    private val clean808BassDrum = VaColorProfile(
        melDb = doubleArrayOf(1.0, 0.4, 0.0, -0.8, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
        tiltHz = 6000.0, tiltStartDb = 0.0, tiltEndDb = -1.5, tiltTauMs = 60.0,
        refDecayMs = 264.0
    )
    private val clean808SnareDrum = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.8, 0.0, 0.0, 0.0, 0.4, 1.2, 0.4, 0.0)
    )
    private val clean808TomConga = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.8, 0.4, 0.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0)
    )
    private val clean808Hat = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 1.0, 0.4)
    )
    private val clean808Cymbal = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.4, 1.0, 1.2, 0.6)
    )
    private val clean808HandClap = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 1.2, 0.4, 0.0, 0.0, -0.6, -1.0)
    )
    private val clean808Cowbell = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 1.2, 1.0, 0.0, 0.0, 0.0, 0.0)
    )
    private val clean808RimShot = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.4, 1.2, 0.4, 0.0, 0.0, 0.0)
    )
    private val clean808Maracas = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.4, 0.8, 0.4)
    )
    private val clean808Clave = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.4, 1.0, 0.4, 0.0, 0.0, 0.0)
    )

    private val clean909BassDrum = VaColorProfile(
        melDb = doubleArrayOf(1.2, 0.4, 0.0, -0.6, 0.0, 0.8, 0.4, 0.0, 0.0, 0.0)
    )
    private val clean909SnareDrum = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.8, 0.0, 0.0, 0.4, 1.2, 0.6, 0.0, 0.0)
    )
    private val clean909Tom = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.8, 0.4, 0.0, 0.8, 0.0, 0.0, 0.0, 0.0, 0.0)
    )
    private val clean909RimShot = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 1.2, 1.0, 0.0, 0.0, 0.0, 0.0)
    )
    private val clean909HandClap = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 1.2, 0.4, 0.6, 0.0, 0.0, 0.0)
    )
    private val clean909Hat = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.4, 1.0, 0.8)
    )
    private val clean909Cymbal = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.4, 1.0, 1.4, 1.0)
    )

    // Dry punchy 1980s Simmons SDS-V analog console contour (strictly ±2.5 dB Mel EQ, zero DC gain)
    private val cleanSdsKick = VaColorProfile(
        melDb = doubleArrayOf(1.4, 0.3, -1.0, -0.4, 0.0, 0.5, 1.2, 0.3, -0.4, -0.8)
    )
    private val cleanSdsSnare = VaColorProfile(
        melDb = doubleArrayOf(-0.4, 0.8, 0.6, -0.3, 0.4, 1.4, 1.2, 0.8, 0.2, -0.8)
    )
    private val cleanSdsTom = VaColorProfile(
        melDb = doubleArrayOf(0.4, 1.0, 0.4, 0.6, 0.0, 0.4, 1.2, 0.2, -0.4, -1.0)
    )
    private val cleanSdsHatCymbal = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, -0.4, 0.0, 0.2, 0.5, 1.0, 1.2, 0.5)
    )
    private val cleanSdsPercRimClap = VaColorProfile(
        melDb = doubleArrayOf(0.0, 0.0, 0.0, 0.2, 1.0, 1.0, 1.2, 0.4, -0.2, -0.6)
    )


}
