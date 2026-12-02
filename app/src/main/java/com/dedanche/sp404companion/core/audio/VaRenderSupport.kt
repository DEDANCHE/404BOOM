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
    private val hatHighPass = ResonantSvf(if (closed) 7600.0 else 6600.0, 0.78, renderRate)
    private val hatAir = ResonantSvf(if (closed) 10400.0 else 9300.0, 0.71, renderRate)
    private val hatSubClean = ResonantSvf(2800.0, 0.71, renderRate)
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
            // Calibrated to CH Combo 808 (8.4 kHz Cent, -7 dB Air) & OH 808 (8.3 kHz Cent, <-70 dB Low)
            val mixture = if (closed) band * 0.84 + air * 0.62 else band + air * 0.34
            return hatSubClean.processHighPass(vca(mixture, 1.0) * 4.6)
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

/**
 * Compact, 100% sample-free acoustic coloration & envelope contour profile for calibrated
 * TR-808 (`8X8`) and TR-909 (`9X9`) hardware circuit voices.
 * Strictly scalar filter/envelope parameters: 10 Mel-spaced peaking bands (zero DC gain),
 * dynamic spectral tilt, optional 12 dB/oct Butterworth HPF, and 4-knot piecewise-log contour.
 */
internal class VaColorProfile(
    val melDb: DoubleArray = DOUBLE_ZERO_10,
    val tiltHz: Double = 2400.0,
    val tiltStartDb: Double = 0.0,
    val tiltEndDb: Double = 0.0,
    val tiltTauMs: Double = 45.0,
    val postHpfHz: Double = 0.0,
    val envT0Ms: Double = 0.0,
    val envDb0: Double = 0.0,
    val envT1Ms: Double = 20.0,
    val envDb1: Double = 0.0,
    val envT2Ms: Double = 80.0,
    val envDb2: Double = 0.0,
    val envT3Ms: Double = 220.0,
    val envDb3: Double = 0.0,
    val refDecayMs: Double = 60.0
) {
    val isActive: Boolean =
        melDb.any { abs(it) >= 0.05 } ||
            abs(tiltStartDb) >= 0.05 || abs(tiltEndDb) >= 0.05 ||
            postHpfHz > 20.0 ||
            abs(envDb0) >= 0.05 || abs(envDb1) >= 0.05 ||
            abs(envDb2) >= 0.05 || abs(envDb3) >= 0.05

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
internal class VaColorContourShaper(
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

    private val hpf: BiquadFilter?

    private val envActive: Boolean
    private val invSrMs = 1000.0 / renderRate
    private val t0: Double
    private val t1: Double
    private val t2: Double
    private val t3: Double
    private val db0: Double
    private val db1: Double
    private val db2: Double
    private val db3: Double
    private val tailSlope: Double
    private var samplePos = 0
    private var envGain = 1.0
    private var envGainStep = 0.0
    private var envStride = 0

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

        hpf = if (profile.postHpfHz > 20.0) {
            BiquadFilter(profile.postHpfHz.coerceIn(25.0, minOf(2400.0, sr * 0.40)), renderRate, highPass = true)
        } else null

        db0 = profile.envDb0.coerceIn(-24.0, 6.0)
        db1 = profile.envDb1.coerceIn(-24.0, 12.0)
        db2 = profile.envDb2.coerceIn(-28.0, 12.0)
        db3 = profile.envDb3.coerceIn(-36.0, 12.0)
        envActive = abs(db0) >= 0.05 || abs(db1) >= 0.05 || abs(db2) >= 0.05 || abs(db3) >= 0.05
        t0 = profile.envT0Ms.coerceIn(0.0, 40.0)
        t1 = maxOf(t0 + 2.0, (profile.envT1Ms * dScale).coerceIn(2.0, 2000.0))
        t2 = maxOf(t1 + 4.0, (profile.envT2Ms * dScale).coerceIn(6.0, 4000.0))
        t3 = maxOf(t2 + 6.0, (profile.envT3Ms * dScale).coerceIn(12.0, 8000.0))
        tailSlope = if (db3 < db2) ((db3 - db2) / maxOf(1.0, t3 - t2)).coerceIn(-0.6, 0.0) else 0.0
        if (envActive) {
            envGain = evalEnvGain(0.0)
        }
    }

    private fun evalEnvGain(ms: Double): Double {
        val db = when {
            t0 > 0.05 && ms < t0 -> db0 + (0.0 - db0) * (ms / t0)
            ms < t1 -> {
                val start = if (t0 > 0.05) 0.0 else db0
                start + (db1 - start) * ((ms - t0) / maxOf(0.5, t1 - t0))
            }
            ms < t2 -> db1 + (db2 - db1) * ((ms - t1) / maxOf(0.5, t2 - t1))
            ms < t3 -> db2 + (db3 - db2) * ((ms - t2) / maxOf(0.5, t3 - t2))
            else -> maxOf(-48.0, db3 + (ms - t3) * tailSlope)
        }
        return 10.0.pow(db / 20.0).coerceIn(0.004, 3.8)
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
        if (hpf != null) {
            y = hpf.process(y)
        }
        if (envActive) {
            if (envStride == 0) {
                val nextMs = (samplePos + CONTROL_STRIDE) * invSrMs
                val target = evalEnvGain(nextMs)
                envGainStep = (target - envGain) / CONTROL_STRIDE
                envStride = CONTROL_STRIDE
            }
            val g = envGain
            envGain += envGainStep
            envStride--
            samplePos++
            y *= g
        }
        return if (y.isFinite()) y else 0.0
    }

    companion object {
        private const val CONTROL_STRIDE = 16
    }
}

/** Lookup table of calibrated TR-808 & TR-909 coloration/contour profiles (100% sample-free scalars). */
internal object VaMachineColorProfiles {
    private val neutral = VaColorProfile()

    // Populated by Option C calibration against local 808 & 909 hardware measurements (zero samples stored)
    var bypassForCalibration: Boolean = false

    fun resolve(patch: DrumPatch): VaColorProfile? {
        if (bypassForCalibration) return null
        val p = when (patch.rhythmModel) {
            VaRhythmModel.TR808 -> resolve808(patch)
            VaRhythmModel.TR909 -> resolve909(patch)
            else -> null
        } ?: return null
        return if (p.isActive) p else null
    }

    private fun resolve808(patch: DrumPatch): VaColorProfile = when (patch.voice) {
        DrumVoice.KICK -> tr808BassDrum
        DrumVoice.SNARE -> tr808SnareDrum
        DrumVoice.CLOSED_HAT -> tr808ClosedHat
        DrumVoice.OPEN_HAT -> tr808OpenHat
        DrumVoice.SHAKER -> tr808Maracas
        DrumVoice.RIMSHOT -> tr808RimShot
        DrumVoice.CLAP -> tr808HandClap
        DrumVoice.COWBELL -> tr808Cowbell
        DrumVoice.CYMBAL -> tr808Cymbal
        DrumVoice.TOM -> when {
            patch.pitchHz < 125f -> tr808LowTom
            patch.pitchHz < 180f -> tr808MidTom
            else -> tr808HighTom
        }
        DrumVoice.PERC -> when (patch.percMode) {
            PercMode.CONGA -> when {
                patch.pitchHz < 275f -> tr808LowConga
                patch.pitchHz < 385f -> tr808MidConga
                else -> tr808HighConga
            }
            else -> tr808Clave
        }
    }

    private fun resolve909(patch: DrumPatch): VaColorProfile = when (patch.voice) {
        DrumVoice.KICK -> when {
            patch.decayMs < 51f -> tr909ShortBassDrum
            patch.decayMs < 77f -> tr909BassDrum
            else -> tr909LongBassDrum
        }
        DrumVoice.SNARE -> if (patch.level < 0.70f) tr909SoftSnare else tr909SnareDrum
        DrumVoice.CLOSED_HAT -> if (patch.decayMs < 30f) tr909TightClosedHat else tr909ClosedHat
        DrumVoice.OPEN_HAT -> tr909OpenHat
        DrumVoice.RIMSHOT -> if (patch.level < 0.70f) tr909SoftRimShot else tr909RimShot
        DrumVoice.CLAP -> tr909HandClap
        DrumVoice.TOM -> when {
            patch.pitchHz < 117f -> tr909LowTom
            patch.pitchHz < 151f -> tr909MidTom
            else -> tr909HighTom
        }
        DrumVoice.CYMBAL -> if (patch.articulation == VoiceArticulation.RIDE) tr909Ride else tr909Crash
        else -> neutral
    }

    // 16 TR-808 calibrated profiles (100% sample-free scalars)
    // Conga Low B 808 09.wav: 82.17 -> 90.51
    private val tr808LowConga = VaColorProfile(
        melDb = doubleArrayOf(-6.652, 5.938, 4.763, -12.679, 2.237, 3.752, 2.445, -8.720, -4.177, -6.161),
        tiltHz = 8999.97,
        tiltStartDb = -6.308,
        tiltEndDb = -13.765,
        tiltTauMs = 33.56,
        envT0Ms = 5.348,
        envDb0 = 0.000,
        envT1Ms = 92.653,
        envDb1 = 3.560,
        envT2Ms = 240.898,
        envDb2 = 5.149,
        envT3Ms = 486.429,
        envDb3 = 0.000,
        refDecayMs = 77.0
    )
    // Conga Mid B 808 11.wav: 83.52 -> 89.20
    private val tr808MidConga = VaColorProfile(
        melDb = doubleArrayOf(-7.005, 3.264, 8.822, -10.208, -7.409, 4.523, 9.230, 0.153, 0.494, -2.114),
        tiltHz = 8999.97,
        tiltStartDb = -10.642,
        tiltEndDb = -13.634,
        tiltTauMs = 33.56,
        envT0Ms = 10.695,
        envDb0 = 0.000,
        envT1Ms = 47.918,
        envDb1 = 0.778,
        envT2Ms = 124.588,
        envDb2 = 2.877,
        envT3Ms = 251.571,
        envDb3 = 0.000,
        refDecayMs = 40.0
    )
    // BD B 808 Decay C 04.wav: 82.90 -> 86.96
    private val tr808BassDrum = VaColorProfile(
        melDb = doubleArrayOf(0.763, -3.297, -0.087, 0.234, 1.040, -4.582, -0.623, -5.023, -2.836, -2.416),
        tiltHz = 8999.97,
        tiltStartDb = -10.642,
        tiltEndDb = -13.765,
        tiltTauMs = 78.10,
        envT0Ms = 21.390,
        envDb0 = 1.969,
        envT1Ms = 120.000,
        envDb1 = 1.461,
        envT2Ms = 380.000,
        envDb2 = -0.714,
        envT3Ms = 839.905,
        envDb3 = 0.000,
        refDecayMs = 185.0
    )
    // SD B 808 Tone B 03.wav: 78.42 -> 88.04
    private val tr808SnareDrum = VaColorProfile(
        melDb = doubleArrayOf(2.672, 7.789, -4.237, -8.095, -6.406, -8.750, 0.276, 8.709, 2.430, 2.692),
        tiltHz = 744.51,
        tiltStartDb = 3.410,
        tiltEndDb = -5.364,
        tiltTauMs = 50.32,
        envT0Ms = 8.596,
        envDb0 = 0.922,
        envT1Ms = 39.483,
        envDb1 = -0.728,
        envT2Ms = 102.656,
        envDb2 = 0.344,
        envT3Ms = 207.286,
        envDb3 = 0.000,
        refDecayMs = 35.0
    )
    // CH Combo 808.wav: 74.03 -> 79.77
    private val tr808ClosedHat = VaColorProfile(
        melDb = doubleArrayOf(3.837, 7.638, -2.062, -2.881, -1.150, -2.522, -4.479, 0.826, 4.749, 2.685),
        tiltHz = 8999.97,
        tiltStartDb = -2.888,
        tiltEndDb = -12.001,
        tiltTauMs = 25.98,
        envT0Ms = 0.000,
        envDb0 = 0.000,
        envT1Ms = 20.780,
        envDb1 = 3.299,
        envT2Ms = 54.028,
        envDb2 = 3.110,
        envT3Ms = 109.095,
        envDb3 = 0.000,
        refDecayMs = 21.0
    )
    // Maracas B 808.wav: 56.15 -> 70.74
    private val tr808Maracas = VaColorProfile(
        melDb = doubleArrayOf(2.040, 3.936, -13.500, -11.700, -9.036, -1.862, 1.673, 5.301, 6.127, 3.018),
        tiltHz = 8999.97,
        tiltStartDb = 11.978,
        tiltEndDb = 5.238,
        tiltTauMs = 14.14,
        envT0Ms = 19.288,
        envDb0 = -15.313,
        envT1Ms = 12.032,
        envDb1 = 8.500,
        envT2Ms = 29.526,
        envDb2 = 8.500,
        envT3Ms = 59.619,
        envDb3 = 0.000,
        refDecayMs = 20.0
    )
    // OH 808 Decay 05.wav: 62.53 -> 70.00
    private val tr808OpenHat = VaColorProfile(
        melDb = doubleArrayOf(3.100, 3.100, 3.100, 0.000, -3.100, -3.100, -3.100, -0.900, 2.200, -0.900),
        tiltHz = 8999.97,
        tiltStartDb = 4.427,
        tiltEndDb = 6.377,
        tiltTauMs = 10.94,
        envT0Ms = 4.399,
        envDb0 = -0.660,
        envT1Ms = 120.000,
        envDb1 = 4.411,
        envT2Ms = 380.000,
        envDb2 = 6.302,
        envT3Ms = 890.381,
        envDb3 = 0.000,
        refDecayMs = 185.0
    )
    // Rim Shot A 808.wav: 63.93 -> 78.16
    private val tr808RimShot = VaColorProfile(
        melDb = doubleArrayOf(-11.700, -13.500, -13.500, -0.492, -3.987, 5.040, 4.422, 11.862, 10.350, 8.158),
        tiltHz = 5665.88,
        tiltStartDb = 11.973,
        tiltEndDb = 11.980,
        tiltTauMs = 499.97,
        postHpfHz = 260.00,
        envT0Ms = 6.610,
        envDb0 = 0.000,
        envT1Ms = 8.000,
        envDb1 = -0.789,
        envT2Ms = 24.000,
        envDb2 = 0.000,
        envT3Ms = 50.000,
        envDb3 = 0.000,
        refDecayMs = 20.0
    )
    // Clap A 808 Tape.wav: 57.50 -> 73.67
    private val tr808HandClap = VaColorProfile(
        melDb = doubleArrayOf(3.870, -3.813, -4.012, -1.374, 0.826, -2.370, 0.006, -0.583, 0.670, 6.317),
        tiltHz = 8999.97,
        tiltStartDb = 4.477,
        tiltEndDb = 0.316,
        tiltTauMs = 168.51,
        envT0Ms = 11.451,
        envDb0 = -3.995,
        envT1Ms = 120.000,
        envDb1 = 3.233,
        envT2Ms = 350.511,
        envDb2 = 0.000,
        envT3Ms = 707.762,
        envDb3 = 0.000,
        refDecayMs = 42.0
    )
    // Tom Low B 808 11.wav: 79.42 -> 85.69
    private val tr808LowTom = VaColorProfile(
        melDb = doubleArrayOf(2.200, 0.000, -1.300, 1.300, -3.100, -3.100, -3.100, -3.100, -3.100, 0.000),
        tiltHz = 8999.97,
        tiltStartDb = -6.464,
        tiltEndDb = -13.765,
        tiltTauMs = 50.57,
        envT0Ms = 21.390,
        envDb0 = -0.000,
        envT1Ms = 107.864,
        envDb1 = 3.373,
        envT2Ms = 280.446,
        envDb2 = 3.876,
        envT3Ms = 566.286,
        envDb3 = 0.000,
        refDecayMs = 92.0
    )
    // Tom Hi B 808 08.wav: 85.89 -> 90.48
    private val tr808HighTom = VaColorProfile(
        melDb = doubleArrayOf(-6.878, 5.518, -0.008, -1.305, 5.420, 6.220, 4.008, -9.756, -2.350, -2.947),
        tiltHz = 8999.97,
        tiltStartDb = -9.815,
        tiltEndDb = -2.933,
        tiltTauMs = 50.57,
        envT0Ms = 21.390,
        envDb0 = 0.000,
        envT1Ms = 54.322,
        envDb1 = 2.334,
        envT2Ms = 141.237,
        envDb2 = 3.974,
        envT3Ms = 285.191,
        envDb3 = 0.000,
        refDecayMs = 45.0
    )
    // Cowbell A 808.wav: 63.88 -> 77.98
    private val tr808Cowbell = VaColorProfile(
        melDb = doubleArrayOf(13.000, 3.745, -1.163, -3.159, 9.275, -10.554, -0.923, -2.549, 1.789, 1.165),
        tiltHz = 926.50,
        tiltStartDb = -6.025,
        tiltEndDb = 11.972,
        tiltTauMs = 154.56,
        postHpfHz = 1100.00,
        envT0Ms = 23.915,
        envDb0 = 0.000,
        envT1Ms = 120.000,
        envDb1 = 3.534,
        envT2Ms = 380.000,
        envDb2 = 8.500,
        envT3Ms = 800.000,
        envDb3 = 0.000,
        refDecayMs = 55.0
    )
    // Conga Hi B 808 08.wav: 81.92 -> 86.31
    private val tr808HighConga = VaColorProfile(
        melDb = doubleArrayOf(0.000, 0.000, 0.000, 3.100, -3.100, 3.100, 3.100, 0.000, 0.000, -3.100),
        tiltHz = 472.72,
        tiltStartDb = -9.819,
        tiltEndDb = 4.144,
        tiltTauMs = 61.08,
        envT0Ms = 17.305,
        envDb0 = 0.000,
        envT1Ms = 45.342,
        envDb1 = 2.500,
        envT2Ms = 117.890,
        envDb2 = 4.529,
        envT3Ms = 238.048,
        envDb3 = 0.000,
        refDecayMs = 38.0
    )
    // Claves A 808.wav: 74.07 -> 82.33
    private val tr808Clave = VaColorProfile(
        melDb = doubleArrayOf(1.425, -9.900, -9.900, -12.544, -2.195, 3.868, 2.318, -0.110, 9.950, 13.500),
        tiltHz = 492.99,
        tiltStartDb = 0.389,
        tiltEndDb = -7.938,
        tiltTauMs = 12.00,
        postHpfHz = 260.00,
        envT0Ms = 0.000,
        envDb0 = 0.000,
        envT1Ms = 9.170,
        envDb1 = 1.564,
        envT2Ms = 24.000,
        envDb2 = 1.262,
        envT3Ms = 50.000,
        envDb3 = 0.000,
        refDecayMs = 20.0
    )
    // Tom Mid B 808 11.wav: 81.35 -> 89.08
    private val tr808MidTom = VaColorProfile(
        melDb = doubleArrayOf(1.678, 6.606, -3.318, 2.892, 2.523, 1.353, 0.931, -7.128, -1.928, 0.999),
        tiltHz = 8999.97,
        tiltStartDb = -11.153,
        tiltEndDb = -5.018,
        tiltTauMs = 86.61,
        envT0Ms = 26.440,
        envDb0 = 0.824,
        envT1Ms = 70.068,
        envDb1 = 2.449,
        envT2Ms = 182.177,
        envDb2 = 3.997,
        envT3Ms = 367.857,
        envDb3 = 0.000,
        refDecayMs = 58.0
    )
    // Cym B 808 Decay A 01.wav: 59.94 -> 70.94
    private val tr808Cymbal = VaColorProfile(
        melDb = doubleArrayOf(7.284, 0.251, -6.988, -7.024, 0.228, -0.638, 2.437, -1.684, -0.812, 7.183),
        tiltHz = 8999.97,
        tiltStartDb = -11.973,
        tiltEndDb = -0.426,
        tiltTauMs = 225.07,
        envT0Ms = 6.610,
        envDb0 = 0.000,
        envT1Ms = 120.000,
        envDb1 = -1.322,
        envT2Ms = 380.000,
        envDb2 = 2.035,
        envT3Ms = 1100.000,
        envDb3 = 0.000,
        refDecayMs = 145.0
    )

    // 16 TR-909 calibrated profiles (100% sample-free scalars)
    // TR-909Kick 10.wav: 71.65 -> 78.74
    private val tr909LongBassDrum = VaColorProfile(
        melDb = doubleArrayOf(-10.658, -9.865, 4.004, 2.214, 1.239, -2.527, 0.439, 0.667, 2.256, 1.143),
        tiltHz = 8999.97,
        tiltStartDb = -2.803,
        tiltEndDb = -1.408,
        tiltTauMs = 122.64,
        envT0Ms = 26.522,
        envDb0 = 0.000,
        envT1Ms = 73.941,
        envDb1 = 5.367,
        envT2Ms = 192.247,
        envDb2 = 3.605,
        envT3Ms = 388.190,
        envDb3 = 0.000,
        refDecayMs = 92.0
    )
    // TR-909Kick 05.wav: 74.07 -> 80.64
    private val tr909ShortBassDrum = VaColorProfile(
        melDb = doubleArrayOf(-12.001, -5.139, 6.465, 4.092, 2.357, 0.193, -1.029, -2.762, -2.977, -6.085),
        tiltHz = 8999.97,
        tiltStartDb = -11.153,
        tiltEndDb = -13.778,
        tiltTauMs = 33.53,
        envT0Ms = 0.000,
        envDb0 = 0.000,
        envT1Ms = 64.073,
        envDb1 = 8.500,
        envT2Ms = 166.589,
        envDb2 = 8.500,
        envT3Ms = 336.381,
        envDb3 = 0.000,
        refDecayMs = 40.0
    )
    // TR-909Kick 10.wav: 76.72 -> 81.68
    private val tr909BassDrum = VaColorProfile(
        melDb = doubleArrayOf(-5.470, -8.137, 0.367, 3.320, 3.879, -1.679, 0.783, -0.235, 0.391, -2.659),
        refDecayMs = 62.0
    )
    // TR-909Snare 27.wav: 69.24 -> 72.91
    private val tr909SnareDrum = VaColorProfile(
        melDb = doubleArrayOf(9.765, -3.814, 6.334, -4.492, -6.387, -5.109, 3.640, 0.174, 2.729, -4.396),
        tiltHz = 8999.97,
        tiltStartDb = 5.598,
        tiltEndDb = -2.039,
        tiltTauMs = 121.05,
        envT0Ms = 21.390,
        envDb0 = 0.000,
        envT1Ms = 46.621,
        envDb1 = -2.675,
        envT2Ms = 121.215,
        envDb2 = 3.883,
        envT3Ms = 244.762,
        envDb3 = 0.000,
        refDecayMs = 44.0
    )
    // TR-909Hat C 02.wav: 49.99 -> 66.28
    private val tr909ClosedHat = VaColorProfile(
        melDb = doubleArrayOf(13.500, 13.500, 13.500, 13.500, 3.446, -4.933, -5.769, -6.465, -12.600, -13.500),
        tiltHz = 3970.66,
        tiltStartDb = 3.171,
        tiltEndDb = -13.919,
        tiltTauMs = 21.29,
        envT0Ms = 0.000,
        envDb0 = 0.000,
        envT1Ms = 35.964,
        envDb1 = 2.747,
        envT2Ms = 93.506,
        envDb2 = 5.057,
        envT3Ms = 188.810,
        envDb3 = 0.000,
        refDecayMs = 36.0
    )
    // TR-909Hat C 01.wav: 50.51 -> 65.62
    private val tr909TightClosedHat = VaColorProfile(
        melDb = doubleArrayOf(13.500, 13.500, 13.500, 13.500, 6.727, -0.891, -4.417, -7.021, -12.712, -10.759),
        tiltHz = 5734.22,
        tiltStartDb = -11.975,
        tiltEndDb = -13.958,
        tiltTauMs = 26.46,
        envT0Ms = 0.000,
        envDb0 = 0.000,
        envT1Ms = 21.170,
        envDb1 = 0.605,
        envT2Ms = 55.042,
        envDb2 = 2.244,
        envT3Ms = 111.143,
        envDb3 = 0.000,
        refDecayMs = 24.0
    )
    // TR-909Hat O 03.wav: 47.88 -> 66.72
    private val tr909OpenHat = VaColorProfile(
        melDb = doubleArrayOf(13.500, 13.500, 13.500, 12.600, 4.278, -0.319, -5.832, -6.772, -11.003, -7.019),
        tiltHz = 5339.80,
        tiltStartDb = -11.978,
        tiltEndDb = -12.952,
        tiltTauMs = 156.49,
        envT0Ms = 11.451,
        envDb0 = -1.428,
        envT1Ms = 120.000,
        envDb1 = 6.160,
        envT2Ms = 325.489,
        envDb2 = 8.500,
        envT3Ms = 657.238,
        envDb3 = 0.000,
        refDecayMs = 115.0
    )
    // TR-909Rim.wav: 61.82 -> 75.11
    private val tr909RimShot = VaColorProfile(
        melDb = doubleArrayOf(8.892, 6.251, 0.605, -5.233, 8.997, 7.823, 2.844, 0.990, 0.274, -9.850),
        tiltHz = 8999.97,
        tiltStartDb = 11.510,
        tiltEndDb = 5.914,
        tiltTauMs = 18.95,
        postHpfHz = 1100.00,
        envT0Ms = 26.440,
        envDb0 = -0.000,
        envT1Ms = 11.211,
        envDb1 = 8.500,
        envT2Ms = 29.148,
        envDb2 = 0.000,
        envT3Ms = 58.857,
        envDb3 = 0.000,
        refDecayMs = 20.0
    )
    // TR-909Clap.wav: 57.49 -> 65.88
    private val tr909HandClap = VaColorProfile(
        melDb = doubleArrayOf(-2.007, -2.863, -3.147, -1.222, 3.422, -1.713, -0.467, -0.527, -0.429, 6.004),
        tiltHz = 8999.97,
        tiltStartDb = 11.203,
        tiltEndDb = -0.482,
        tiltTauMs = 35.73,
        envT0Ms = 0.000,
        envDb0 = 0.000,
        envT1Ms = 27.392,
        envDb1 = 4.586,
        envT2Ms = 71.220,
        envDb2 = 1.645,
        envT3Ms = 143.810,
        envDb3 = 0.000,
        refDecayMs = 48.0
    )
    // TR-909Tom Low 02.wav: 66.62 -> 74.02
    private val tr909LowTom = VaColorProfile(
        melDb = doubleArrayOf(-4.433, -13.000, 5.951, 6.852, -3.416, -5.197, 0.095, 0.285, -1.126, 0.968),
        tiltHz = 6848.85,
        tiltStartDb = 11.831,
        tiltEndDb = -10.834,
        tiltTauMs = 167.19,
        envT0Ms = 2.525,
        envDb0 = -3.657,
        envT1Ms = 120.000,
        envDb1 = 8.500,
        envT2Ms = 337.682,
        envDb2 = 8.500,
        envT3Ms = 681.857,
        envDb3 = 0.000,
        refDecayMs = 82.0
    )
    // TR-909Tom Hi 01.wav: 70.88 -> 79.87
    private val tr909HighTom = VaColorProfile(
        melDb = doubleArrayOf(-9.287, -13.500, -2.142, 10.205, 4.037, -1.473, -2.383, 0.535, 4.704, -0.102),
        tiltHz = 8999.97,
        tiltStartDb = 11.825,
        tiltEndDb = -8.236,
        tiltTauMs = 120.31,
        envT0Ms = 0.592,
        envDb0 = -0.000,
        envT1Ms = 73.243,
        envDb1 = 8.500,
        envT2Ms = 190.431,
        envDb2 = 8.500,
        envT3Ms = 384.524,
        envDb3 = 0.000,
        refDecayMs = 62.0
    )
    // TR-909Ride.wav: 49.91 -> 63.88
    private val tr909Ride = VaColorProfile(
        melDb = doubleArrayOf(13.500, 13.500, 13.325, 13.500, 5.213, -1.477, -3.105, -2.633, -9.450, -4.541),
        tiltHz = 2468.40,
        tiltStartDb = 11.972,
        tiltEndDb = -2.712,
        tiltTauMs = 180.00,
        envT0Ms = 0.000,
        envDb0 = 0.000,
        envT1Ms = 120.000,
        envDb1 = 1.103,
        envT2Ms = 380.000,
        envDb2 = 2.602,
        envT3Ms = 1100.000,
        envDb3 = 0.000,
        refDecayMs = 295.0
    )
    // TR-909Snare 22.wav: 68.27 -> 73.02
    private val tr909SoftSnare = VaColorProfile(
        melDb = doubleArrayOf(3.100, 0.900, 1.300, -3.100, -3.100, -3.100, -0.900, 0.900, 3.100, 0.900),
        tiltHz = 8999.97,
        tiltStartDb = 0.692,
        tiltEndDb = -0.719,
        tiltTauMs = 66.37,
        envT0Ms = 21.390,
        envDb0 = 0.000,
        envT1Ms = 53.778,
        envDb1 = 1.734,
        envT2Ms = 139.822,
        envDb2 = 8.500,
        envT3Ms = 282.333,
        envDb3 = 0.000,
        refDecayMs = 28.0
    )
    // TR-909Tom Mid 01.wav: 67.43 -> 75.88
    private val tr909MidTom = VaColorProfile(
        melDb = doubleArrayOf(-13.408, -13.500, 10.128, 8.153, 3.849, -0.906, -2.320, -0.218, 1.386, -0.180),
        tiltHz = 8999.97,
        tiltStartDb = 11.705,
        tiltEndDb = -13.296,
        tiltTauMs = 111.95,
        envT0Ms = 2.525,
        envDb0 = -0.479,
        envT1Ms = 88.880,
        envDb1 = 8.500,
        envT2Ms = 231.088,
        envDb2 = 8.500,
        envT3Ms = 466.619,
        envDb3 = 0.000,
        refDecayMs = 68.0
    )
    // TR-909Rim.wav: 62.58 -> 75.73
    private val tr909SoftRimShot = VaColorProfile(
        melDb = doubleArrayOf(11.188, -1.129, -5.564, -13.500, 8.793, 13.500, 3.224, -1.533, -1.881, -13.500),
        tiltHz = 8999.97,
        tiltStartDb = 11.510,
        tiltEndDb = 5.689,
        tiltTauMs = 23.01,
        postHpfHz = 680.00,
        envT0Ms = 3.492,
        envDb0 = -0.000,
        envT1Ms = 11.211,
        envDb1 = 7.796,
        envT2Ms = 29.148,
        envDb2 = 0.000,
        envT3Ms = 58.857,
        envDb3 = 0.000,
        refDecayMs = 20.0
    )
    // TR-909Crash.wav: 49.42 -> 64.34
    private val tr909Crash = VaColorProfile(
        melDb = doubleArrayOf(13.500, 13.500, 13.000, 13.500, -3.276, -4.834, -7.590, -6.412, -9.306, -9.833),
        tiltHz = 8777.27,
        tiltStartDb = 2.667,
        tiltEndDb = -1.373,
        tiltTauMs = 180.00,
        envT0Ms = 10.181,
        envDb0 = -3.140,
        envT1Ms = 120.000,
        envDb1 = 3.209,
        envT2Ms = 380.000,
        envDb2 = 5.692,
        envT3Ms = 1100.000,
        envDb3 = 0.000,
        refDecayMs = 350.0
    )
}
