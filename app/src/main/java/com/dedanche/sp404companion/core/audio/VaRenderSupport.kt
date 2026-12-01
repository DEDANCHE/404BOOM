package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.*

internal fun vaCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded VA render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded VA render")
}

/** Covers signed filter envelopes and all VA pitch drops without per-sample exp. */
internal object VaPitchRatio {
    private val ratios = DoubleArray(84 * 16 + 1) { 2.0.pow((it / 16.0 - 36.0) / 12.0) }
    fun at(semitones: Double): Double {
        val position = (semitones.coerceIn(-36.0, 48.0) + 36.0) * 16.0
        val index = position.toInt().coerceAtMost(ratios.lastIndex - 1)
        return ratios[index] + (ratios[index + 1] - ratios[index]) * (position - index)
    }
}

/** Smoothly suppress partials before the output Nyquist limit. */
internal fun vaPartialGain(frequency: Double, outputRate: Int): Double {
    val upper = minOf(26000.0, outputRate * 0.48)
    val lower = minOf(20000.0, upper * (20.0 / 26.0))
    return smoothSpectralTransition((upper - abs(frequency)) / (upper - lower))
}

/** Center fixed-duty pulse oscillators before their ring products, retaining bounded plateau levels. */
internal fun vaPulse(phase: Double, increment: Double, duty: Double): Double {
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
internal fun vaDiodeSineShaper(phaseRad: Double, warmth: Double): Double {
    val pure = SynthAudioCommon.fastSinRad(phaseRad)
    val w = warmth.coerceIn(0.0, 1.0)
    if (w <= 1e-4) return pure
    val u = (phaseRad * (1.0 / (2.0 * PI))).let { it - floor(it) }
    val s = (u + 0.75).let { if (it >= 1.0) it - 1.0 else it }
    val tri = 4.0 * abs(s - 0.5) - 1.0
    val k = 1.45 + w * 0.95
    val shaped = tanh(tri * k) / tanh(k)
    return pure * (1.0 - w) + shaped * w
}

/**
 * Roland TR-808 / TR-606 nonlinear Bridged-T active RC resonator.
 * Uses exact quadrature state-space rotation with pole radius matched to [decaySec],
 * strictly passive silicon-diode feedback saturation, and zero-DC quadrature 2nd-harmonic warmth.
 */
internal class BridgedTResonator(private val sampleRate: Int) {
    private var x = 0.0
    private var y = 0.0
    private var cosW = 1.0
    private var sinW = 0.0
    private var angle = 0.0
    private var radius = 0.999
    private var diodeSat = 0.85
    private var outputDrive = 1.0 + 0.38 * diodeSat
    private var outputNorm = tanh(outputDrive)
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
        outputNorm = tanh(outputDrive)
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
            val droop = 1.0 - (0.018 * diodeSat * energy / (1.0 + energy)).coerceAtMost(0.025)
            val delta = angle * (droop - 1.0)
            val sd = sin(delta)
            val cd = cos(delta)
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
        // Soft antiparallel silicon-diode output shaping + zero-DC quadrature 2nd-harmonic warmth
        val shaped = if (diodeSat > 1e-4) tanh(ny * outputDrive) / outputNorm else ny
        return shaped + 0.065 * (nx * nx - ny * ny)
    }
}

/**
 * Authentic Roland TR-808 6-oscillator Schmitt-trigger metallic pulse cluster.
 * Uses the TR-808 Service Manual ratios (205.3, 304.4, 369.6, 522.7, 540.0, 800.0 Hz normalized
 * to 360 Hz) including the signature 522.7/540.0 Hz beating doublet, per-oscillator duty asymmetry,
 * pairwise ring intermodulation, and soft diode-mixer clipping.
 */
internal class VaSixOscMetalBank(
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

    fun process(
        baseHz: Double,
        ringAmount: Double = 0.44,
        cmosCrossTalk: Double = 0.0,
        noiseJitter: Double = 0.0,
        linearMix: Boolean = false
    ): Double {
        var sum = 0.0
        var prevSq = 0.0
        for (idx in 0 until 6) {
            val freq = baseHz * RATIOS_808[idx] * detunes[idx]
            val pull = (if (idx > 0 && cmosCrossTalk > 0.0) prevSq * cmosCrossTalk else 0.0) + noiseJitter * 0.012
            val inc = ((freq * (1.0 + pull)) / renderRate).coerceIn(1e-6, 0.45)
            val p = (phases[idx] + inc).let { if (it >= 1.0) it - floor(it) else it }
            phases[idx] = p
            val sq = vaPulse(p, inc, duties[idx]) * 0.74
            val ring = if (idx > 0) sq * prevSq * ringAmount else 0.0
            val bandGuard = vaPartialGain(freq * (1.0 + pull), outputRate)
            sum += (sq * 0.84 + ring) * bandGuard
            prevSq = sq * bandGuard
        }
        val mixed = sum / 6.0
        return if (linearMix) mixed else tanh(mixed * 1.48) * 0.88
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
internal class Va808MetalVoice(
    rng: FastAudioRng,
    drift: Double,
    voice: DrumVoice,
    renderRate: Int,
    outputRate: Int
) {
    private val cymbal = voice == DrumVoice.CYMBAL
    private val closed = voice == DrumVoice.CLOSED_HAT
    private val oscillators = VaSixOscMetalBank(rng, drift, renderRate, outputRate)
    private val upperBand = ResonantSvf(7100.0, 0.97, renderRate)
    private val hatHighPass = ResonantSvf(if (closed) 7900.0 else 6600.0, 0.78, renderRate)
    private val hatAir = ResonantSvf(if (closed) 10800.0 else 9300.0, 0.71, renderRate)
    private val lowerBand = ResonantSvf(3440.0, 1.10, renderRate)
    private val upperHighPass = ResonantSvf(5700.0, 0.77, renderRate)
    private val lowerHighPass = ResonantSvf(2200.0, 0.71, renderRate)
    private val attackHighPass = ResonantSvf(7900.0, 0.72, renderRate)

    fun process(pitch: Double, decay: Double, transient: Double): Double {
        val raw = oscillators.process(if (cymbal) 360.0 else pitch, ringAmount = 0.0, linearMix = true)
        val high = upperBand.processBandPass(raw)
        if (!cymbal) {
            val band = hatHighPass.processHighPass(high)
            val air = hatAir.processHighPass(raw)
            val mixture = if (closed) band * 0.57 + air * 1.14 else band + air * 0.34
            return vca(mixture, 1.0) * 4.6
        }

        val low = lowerBand.processBandPass(raw)
        // The upper band feeds two paths with separate high-pass filters and time constants.
        val edge = attackHighPass.processHighPass(vca(high, transient))
        val sizzle = upperHighPass.processHighPass(vca(high, decay))
        val body = lowerHighPass.processHighPass(vca(low, decay * (0.40 + 0.60 * transient)))
        return edge * 1.62 + sizzle * 2.55 + body * 1.18
    }

    private fun vca(input: Double, envelope: Double): Double =
        tanh(input * envelope * 2.2) * 0.50
}

/** Filtered noise through a pulse train and a second, slower VCA. */
internal class VaMachineClap(
    tr808: Boolean,
    spread: Double,
    decay: Double,
    renderRate: Int
) {
    private val spacing = spread * (if (tr808) 0.76 else 0.70)
    private val burstCount = if (tr808) 3 else 4
    private val rise = if (tr808) 0.00050 else 0.00024
    private val shape = if (tr808) 3.0 else 5.5
    private val band = ResonantSvf(if (tr808) 1050.0 else 1220.0, if (tr808) 1.45 else 1.20, renderRate)
    private val tailBand = ResonantSvf(if (tr808) 1040.0 else 1150.0, if (tr808) 1.05 else 0.92, renderRate)
    private val edge = ResonantSvf(if (tr808) 3400.0 else 4200.0, if (tr808) 0.85 else 0.80, renderRate)
    private val edgeGain = if (tr808) 0.34 else 0.36
    private val tailDecayStep = exp(-1.0 / (renderRate * decay))
    private val tailRise = if (tr808) 0.005 else 0.002
    private val tailRiseStep = exp(-1.0 / (renderRate * tailRise))
    private val tailLevel = if (tr808) 0.50 else 0.36
    private var tailAttack = 1.0
    private var tailGain = 1.0
    val tailStart = spacing * (if (tr808) burstCount else burstCount - 1)

    fun process(t: Double, noise: Double, accent: Double): Double {
        val filtered = band.processBandPass(noise) + edge.processHighPass(noise) * edgeGain
        val wash = tailBand.processBandPass(noise)
        val burst = (t / spacing).toInt()
        val pulse = if (burst < burstCount) {
            val age = t - spacing * burst
            val attack = smoothSpectralTransition(age / rise)
            val fall = exp(-shape * age / spacing)
            tanh(filtered * (1.7 + 0.7 * accent)) * attack * fall
        } else 0.0
        if (t < tailStart) return pulse

        val tail = wash * tailLevel * (1.0 - tailAttack) * tailGain
        tailAttack *= tailRiseStep
        tailGain *= tailDecayStep
        return pulse + tail
    }
}
