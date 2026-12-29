package com.dedanche.sp404companion.core.audio

import kotlin.math.*


object FastDspMath {
    private const val TAN_MAX_NORM = 0.455
    private const val TAN_STEPS = 1024
    private const val TAN_INV_STEP = TAN_STEPS / TAN_MAX_NORM
    private val TAN_LUT = DoubleArray(TAN_STEPS + 2) { i ->
        val norm = (i.toDouble() / TAN_STEPS) * TAN_MAX_NORM
        tan(PI * norm.coerceIn(0.0, 0.48))
    }

    private const val SEMI_MIN = -96.0
    private const val SEMI_MAX = 96.0
    private const val SEMI_STEPS = 2048
    private const val SEMI_INV_STEP = SEMI_STEPS / (SEMI_MAX - SEMI_MIN)
    private val POW2_SEMI_LUT = DoubleArray(SEMI_STEPS + 2) { i ->
        val semi = SEMI_MIN + (i.toDouble() / SEMI_STEPS) * (SEMI_MAX - SEMI_MIN)
        2.0.pow(semi / 12.0)
    }

    fun fastTanNorm(normCutoff: Double): Double {
        if (!normCutoff.isFinite() || normCutoff <= 0.0) return 0.0
        if (normCutoff >= 0.45) return TAN_LUT[(0.45 * TAN_INV_STEP).toInt()]
        val scaled = normCutoff * TAN_INV_STEP
        val idx = scaled.toInt()
        val frac = scaled - idx
        val v0 = TAN_LUT[idx]
        return v0 + (TAN_LUT[idx + 1] - v0) * frac
    }

    fun fastPow2Semi(semitones: Double): Double {
        if (!semitones.isFinite()) return 1.0
        if (semitones <= SEMI_MIN || semitones >= SEMI_MAX) {
            return 2.0.pow(semitones.coerceIn(-120.0, 120.0) / 12.0)
        }
        val scaled = (semitones - SEMI_MIN) * SEMI_INV_STEP
        val idx = scaled.toInt()
        val frac = scaled - idx
        val v0 = POW2_SEMI_LUT[idx]
        return v0 + (POW2_SEMI_LUT[idx + 1] - v0) * frac
    }

    fun fastTanh(x: Double): Double {
        if (!x.isFinite()) return 0.0
        if (x >= 4.2) return 1.0
        if (x <= -4.2) return -1.0
        val x2 = x * x
        return x * (10395.0 + x2 * (1260.0 + 21.0 * x2)) / (10395.0 + x2 * (4725.0 + x2 * (210.0 + x2)))
    }
}

/**
 * 2nd-order Butterworth biquad filter block (Q = 1/sqrt(2)), used for LR4 crossovers and AA IIR filtering.
 */
class BiquadFilter(
    cutoffHz: Double,
    sampleRate: Int,
    highPass: Boolean = false,
    q: Double = 1.0 / sqrt(2.0)
) {
    private val b0: Double
    private val b1: Double
    private val b2: Double
    private val a1: Double
    private val a2: Double
    private var z1 = 0.0
    private var z2 = 0.0

    init {
        require(sampleRate > 0) { "Invalid biquad sample rate: $sampleRate" }
        val maxCutoff = sampleRate * 0.45
        val safeCutoff = (if (cutoffHz.isFinite()) cutoffHz else 1000.0).coerceIn(minOf(15.0, maxCutoff), maxCutoff)
        val safeQ = if (q.isFinite()) q.coerceIn(.5, 8.0) else 1.0 / sqrt(2.0)
        val omega = 2.0 * PI * safeCutoff / sampleRate
        val cosW = cos(omega)
        val alpha = sin(omega) / (2.0 * safeQ)
        val norm = 1.0 + alpha
        if (highPass) {
            b0 = (1.0 + cosW) * 0.5 / norm
            b1 = -(1.0 + cosW) / norm
            b2 = b0
        } else {
            b0 = (1.0 - cosW) * 0.5 / norm
            b1 = 2.0 * b0
            b2 = b0
        }
        a1 = -2.0 * cosW / norm
        a2 = (1.0 - alpha) / norm
    }

    fun process(input: Double): Double = processFinite(if (input.isFinite()) input else 0.0)

    // Both the normal result and the reset result of a section are finite.
    fun processFinite(x: Double): Double {
        val y = b0 * x + z1
        if (!y.isFinite()) {
            z1 = 0.0
            z2 = 0.0
            return 0.0
        }
        val next1 = b1 * x - a1 * y + z2
        val next2 = b2 * x - a2 * y
        if (!next1.isFinite() || !next2.isFinite()) {
            z1 = 0.0
            z2 = 0.0
            return 0.0
        }
        z1 = if (abs(next1) < 1e-18) 0.0 else next1
        z2 = if (abs(next2) < 1e-18) 0.0 else next2
        return y
    }
}

class ButterworthLowPass(cutoffHz: Double, sampleRate: Int, order: Int = 8) {
    private companion object {
        // Keep the original coefficients for byte-exact reconstruction of saved recipes.
        val eighthOrderQs = doubleArrayOf(.509795579, .601344887, .899976223, 2.562915448)
        fun sectionQs(order: Int) = DoubleArray(order / 2) { section -> 0.5 / cos(PI * (2 * section + 1) / (2 * order)) }
        val tenthOrderQs = sectionQs(10)
        val twelfthOrderQs = sectionQs(12)
        val sixteenthOrderQs = sectionQs(16)
        val twentiethOrderQs = sectionQs(20)
    }

    private val stages = when (order) {
        8 -> eighthOrderQs
        10 -> tenthOrderQs
        12 -> twelfthOrderQs
        16 -> sixteenthOrderQs
        20 -> twentiethOrderQs
        else -> error("Unsupported Butterworth order: $order")
    }.let { qs ->
        Array(qs.size) { BiquadFilter(cutoffHz, sampleRate, q = qs[it]) }
    }

    fun process(input: Double): Double {
        var sample = if (input.isFinite()) input else 0.0
        for (stage in stages) sample = stage.processFinite(sample)
        return sample
    }
}

/**
 * 63-tap Blackman half-band FIR with linear phase (31 internal samples of group delay, >78 dB stopband attenuation).
 * Pre-packs the 16 non-zero symmetric odd tap weights and decimates every 2nd tick.
 */
class HalfBandFir {
    companion object {
        private const val CENTER = 31
        private const val PAIRS = 16
        private val CENTER_TAP: Double
        private val ODD_TAPS: DoubleArray

        init {
            val raw = DoubleArray(63) { i ->
                val n = i - CENTER
                val ideal = if (n == 0) .5 else sin(PI * .5 * n) / (PI * n)
                val window = .42 - .5 * cos(2 * PI * i / 62) + .08 * cos(4 * PI * i / 62)
                ideal * window
            }
            val sum = raw.sum()
            for (i in raw.indices) raw[i] /= sum
            CENTER_TAP = raw[CENTER]
            ODD_TAPS = DoubleArray(PAIRS) { k ->
                val distance = (k shl 1) + 1
                raw[CENTER - distance]
            }
        }
    }
    private val buffer = DoubleArray(64)
    private var write = 0
    fun push(input: Double) { buffer[write] = if (input.isFinite()) input else 0.0; write = (write + 1) and 63 }
    fun decimate(): Double {
        val c = (write - 1 - CENTER) and 63
        var y = CENTER_TAP * buffer[c]
        val buf = buffer
        val odd = ODD_TAPS
        for (k in 0 until PAIRS) {
            val distance = (k shl 1) + 1
            y += odd[k] * (buf[(c + distance) and 63] + buf[(c - distance) and 63])
        }
        return y
    }
    fun process(input: Double): Double { push(input); return decimate() }
}

/**
 * Complementary 4th-order Linkwitz-Riley (24 dB/oct) crossover separating clean sub-bass (< 95 Hz)
 * from upper harmonic midrange with flat all-pass magnitude reconstruction.
 */
class CleanSubCrossover(cutoffHz: Double = 90.0, sampleRate: Int = 96000) {
    private val clampedCutoff = cutoffHz.coerceIn(20.0, minOf(2000.0, sampleRate * 0.25))
    private val lp1 = BiquadFilter(clampedCutoff, sampleRate, highPass = false)
    private val lp2 = BiquadFilter(clampedCutoff, sampleRate, highPass = false)
    private val hp1 = BiquadFilter(clampedCutoff, sampleRate, highPass = true)
    private val hp2 = BiquadFilter(clampedCutoff, sampleRate, highPass = true)

    /** Returns Pair(cleanSubLowPass, midHighPass) */
    var low: Double = 0.0
        private set
    var high: Double = 0.0
        private set

    fun split(input: Double) {
        val safeInput = if (input.isFinite()) input else 0.0
        val sub = lp2.process(lp1.process(safeInput))
        val upper = hp2.process(hp1.process(safeInput))
        low = sub
        high = upper
    }

    fun process(input: Double): Pair<Double, Double> {
        split(input)
        return low to high
    }
}

/**
 * 2-Pole Resonant State Variable Filter (SVF) with trapezoidal integration (Cytomic SVF).
 * Unconditionally stable across all sample rates up to Nyquist, offering continuous cutoff frequency,
 * resonance Q factor control (0.5 to 8.0), and optional SID 6581 asymmetric integrator saturation.
 */
class ResonantSvf(
    cutoffHz: Double,
    resonanceQ: Double,
    private val sampleRate: Int = 96000,
    private val sidNonlinear: Boolean = false
) {
    private val invSampleRate = 1.0 / sampleRate
    private val maxCutoffHz = sampleRate * 0.45
    private var safeQ = if (resonanceQ.isFinite()) resonanceQ.coerceIn(0.5, 30.0) else 1.0
    private var k = 1.0 / safeQ
    private var g = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var a3 = 0.0
    private var ic1eq = 0.0
    private var ic2eq = 0.0
    private var lastCutoffHz = -1.0

    init {
        setCutoff(cutoffHz)
    }

    fun setCutoff(cutoffHz: Double) {
        val safeCutoff = if (cutoffHz.isFinite()) {
            if (cutoffHz < 20.0) 20.0 else if (cutoffHz > maxCutoffHz) maxCutoffHz else cutoffHz
        } else {
            1000.0
        }
        if (safeCutoff == lastCutoffHz) return
        lastCutoffHz = safeCutoff
        g = FastDspMath.fastTanNorm(safeCutoff * invSampleRate)
        a1 = 1.0 / (1.0 + g * (g + k))
        a2 = g * a1
        a3 = g * a2
    }

    fun setResonance(resonanceQ: Double) {
        safeQ = if (resonanceQ.isFinite()) resonanceQ.coerceIn(0.5, 30.0) else 1.0
        k = 1.0 / safeQ
        a1 = 1.0 / (1.0 + g * (g + k))
        a2 = g * a1
        a3 = g * a2
    }

    private fun clampState(v: Double): Double =
        if (v >= -16.0 && v <= 16.0) v else if (v > 16.0) 16.0 else if (v < -16.0) -16.0 else 0.0

    private fun clampOut(v: Double): Double =
        if (v >= -4.0 && v <= 4.0) v else if (v > 4.0) 4.0 else if (v < -4.0) -4.0 else 0.0

    private fun updateStates(raw1: Double, raw2: Double) {
        if (sidNonlinear) {
            // Strictly passive asymmetric MOS 6581 FET saturation: unity slope at 0, earlier positive clipping
            val g1 = if (raw1 >= 0.0) 0.86 else 0.58
            ic1eq = clampState(tanh(raw1 * g1) / g1)
            ic2eq = clampState(tanh(raw2 * 0.68) / 0.68)
        } else {
            ic1eq = clampState(raw1)
            ic2eq = clampState(raw2)
        }
    }

    fun processModes(v0: Double, modes: Int): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        updateStates(2.0 * v1 - ic1eq, 2.0 * v2 - ic2eq)
        var result = 0.0
        val resComp = if (sidNonlinear && safeQ > 1.35) (1.35 / safeQ).coerceAtLeast(0.48) else 1.0
        if (modes and 1 != 0) result += v2 * (0.5 + 0.5 * resComp)
        if (modes and 2 != 0) result += v1 * resComp
        if (modes and 4 != 0) result += input - k * v1 - v2
        if (sidNonlinear) {
            // Soft asymmetric 6581 output stage saturation preserves warmth without hard clipping on high-Q sweeps.
            val drive = if (result >= 0.0) 0.72 else 0.56
            result = tanh(result * drive) / drive
        }
        return clampOut(result)
    }

    fun process(v0: Double): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        updateStates(2.0 * v1 - ic1eq, 2.0 * v2 - ic2eq)
        return clampOut(v2) // Lowpass output with safety bound
    }

    fun processBandPass(v0: Double): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        updateStates(2.0 * v1 - ic1eq, 2.0 * v2 - ic2eq)
        // Normalize bandpass gain by k = 1 / Q so resonant center gain stays at 0 dB (unity)
        return clampOut(k * v1)
    }

    fun processHighPass(v0: Double): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        updateStates(2.0 * v1 - ic1eq, 2.0 * v2 - ic2eq)
        return clampOut(input - k * v1 - v2) // Highpass output with safety bound
    }
}


/**
 * 1st-Order Antiderivative Anti-Aliased (ADAA) Sinusoidal Wavefolder.
 * Eliminates high-order harmonic foldback aliasing on aggressive Drill 808s and FM clangs.
 */
