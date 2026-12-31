package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sqrt

fun fmCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded FM render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded FM render")
}

/** A single offset is a valid stack; repeated exact notes do not create useful unison voices. */
fun normalizedFmChordSteps(steps: List<Int>): List<Int> = steps.take(4).map { it.coerceIn(-24, 24) }.distinct()

/** Covers signed pitch/filter envelopes (including kick beater whip) and chord offsets without render-loop exponentials. */
object FmPitchRatio {
    private val ratios = DoubleArray(92 * 16 + 1) { 2.0.pow((it / 16.0 - 36.0) / 12.0) }
    fun at(semitones: Double): Double {
        if (!semitones.isFinite()) return 1.0
        val position = (semitones.coerceIn(-36.0, 56.0) + 36.0) * 16.0
        val index = position.toInt().coerceAtMost(ratios.lastIndex - 1)
        return ratios[index] + (ratios[index + 1] - ratios[index]) * (position - index)
    }
}

/** Output-rate guard, independent of internal oversampling. */
object FmSpectralGuard {
    fun carrier(hz: Double, ceiling: Double, width: Double): Double {
        if (!hz.isFinite() || !ceiling.isFinite() || ceiling <= 0.0) return 0.0
        val room = ceiling - kotlin.math.abs(hz)
        if (room <= 0.0) return 0.0
        if (!width.isFinite() || width <= 0.0 || room >= width) return 1.0
        return smoothSpectralTransition(room / width)
    }
}

fun fmModEnvelope(dual: Boolean, fast: Double, slow: Double): Double =
    if (dual) 0.55 * fast + 0.45 * slow else slow

/**
 * Crash attack curves computed via zero-allocation exponential recurrence.
 * Eliminates ~3.6 MB of permanent static lookup tables across 96/192/384 kHz.
 */
class FmCrashAttack private constructor(rate: Int) {
    private val plateStep = exp(-(1.0 / rate) / 0.010)
    private val washStep = exp(-(1.0 / rate) / 0.008)
    private val invPlateTau = 1.0 / (rate * 0.010)
    private val invWashTau = 1.0 / (rate * 0.008)
    private val plateLimit = rate * 38 / 100
    private val washLimit = rate * 30 / 100
    private var plateRem = 1.0
    private var washRem = 1.0
    var plate: Double = 0.45
        private set
    var wash: Double = 0.52
        private set

    fun step() {
        if (plateRem > 1e-12) {
            plate = 1.0 - 0.55 * plateRem
            plateRem *= plateStep
        } else {
            plate = 1.0
        }
        if (washRem > 1e-12) {
            wash = 1.0 - 0.48 * washRem
            washRem *= washStep
        } else {
            wash = 1.0
        }
    }

    fun plateAt(tick: Int): Double =
        if (tick < plateLimit) 0.45 + 0.55 * (1.0 - exp(-tick * invPlateTau)) else 1.0

    fun washAt(tick: Int): Double =
        if (tick < washLimit) 0.52 + 0.48 * (1.0 - exp(-tick * invWashTau)) else 1.0

    companion object {
        fun at(rate: Int): FmCrashAttack = when (rate) {
            96_000, 192_000, 384_000 -> FmCrashAttack(rate)
            else -> error("Unsupported FM crash render rate: $rate")
        }
    }
}

/** Physical two-sample feedback history, flattened into a single DoubleArray. */
class FmFeedbackHistory(voices: Int, delaySamples: Int) {
    private val stride = delaySamples.coerceAtLeast(1)
    private val size = 2 * stride
    private val samples = DoubleArray(voices * size)
    private val cursor = IntArray(voices)
    fun average(voice: Int): Double {
        val base = voice * size
        val c = cursor[voice]
        val latest = if (c == 0) size - 1 else c - 1
        val delayed = if (latest >= stride) latest - stride else latest + size - stride
        return 0.5 * (samples[base + latest] + samples[base + delayed])
    }
    fun push(voice: Int, value: Double) {
        val c = cursor[voice]
        samples[voice * size + c] = value
        cursor[voice] = if (c + 1 == size) 0 else c + 1
    }
}

class FmOperatorEnvelope(shape: FmOperatorShape?, dt: Double) {
    private val endLevel = shape?.endLevel?.toDouble() ?: 0.0
    private val attackSec = (shape?.attackMs ?: 0f) * .001
    private val attackStep = if (attackSec > 0.0) exp(-dt * 3.0 / attackSec) else 0.0
    private var attack = if (attackSec > 0.0) 1.0 else 0.0

    fun advance() { if (attack != 0.0) attack *= attackStep }

    fun settleAttack() {
        // Below half an ulp on the low side of 1, 1 - attack is exactly 1.
        if (attack <= 2.7755575615628914e-17) attack = 0.0
    }

    fun modulation(decay: Double): Double = if (endLevel == 0.0 && attack == 0.0) decay
        else (1.0 - attack) * (endLevel + (1.0 - endLevel) * decay)

    // A carrier always goes silent. Its end level sets the energy in the slower decay.
    fun carrier(decay: Double): Double = if (endLevel == 0.0 && attack == 0.0) decay
        else (1.0 - attack) * ((1.0 - endLevel) * decay + endLevel * sqrt(decay))
}

/** Keep the fast branch faster than the patch-controlled decay. */
fun fmFastDecaySeconds(slowSeconds: Double): Double =
    minOf(0.014, slowSeconds.coerceAtLeast(1e-5) * 0.5)
