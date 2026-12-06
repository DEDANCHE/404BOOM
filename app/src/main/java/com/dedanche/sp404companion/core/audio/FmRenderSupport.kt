package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sqrt

internal fun fmCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded FM render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded FM render")
}

/** A single offset is a valid stack; repeated exact notes do not create useful unison voices. */
internal fun normalizedFmChordSteps(steps: List<Int>): List<Int> = steps.take(4).map { it.coerceIn(-24, 24) }.distinct()

/** Covers signed pitch/filter envelopes (including kick beater whip) and chord offsets without render-loop exponentials. */
internal object FmPitchRatio {
    private val ratios = DoubleArray(92 * 16 + 1) { 2.0.pow((it / 16.0 - 36.0) / 12.0) }
    fun at(semitones: Double): Double {
        if (!semitones.isFinite()) return 1.0
        val position = (semitones.coerceIn(-36.0, 56.0) + 36.0) * 16.0
        val index = position.toInt().coerceAtMost(ratios.lastIndex - 1)
        return ratios[index] + (ratios[index + 1] - ratios[index]) * (position - index)
    }
}

/** Output-rate guard, independent of internal oversampling. */
internal object FmSpectralGuard {
    fun carrier(hz: Double, ceiling: Double, width: Double): Double {
        return smoothSpectralTransition((ceiling - kotlin.math.abs(hz)) / width)
    }
}

internal fun fmModEnvelope(dual: Boolean, fast: Double, slow: Double): Double =
    if (dual) 0.55 * fast + 0.45 * slow else slow

/** Physical two-sample feedback history, scaled to the active oversampled clock. */
internal class FmFeedbackHistory(voices: Int, delaySamples: Int) {
    private val stride = delaySamples.coerceAtLeast(1)
    private val size = 2 * stride
    private val samples = Array(voices) { DoubleArray(size) }
    private val cursor = IntArray(voices)
    fun average(voice: Int): Double {
        val c = cursor[voice]
        val latest = if (c == 0) size - 1 else c - 1
        val delayed = if (latest >= stride) latest - stride else latest + size - stride
        return 0.5 * (samples[voice][latest] + samples[voice][delayed])
    }
    fun push(voice: Int, value: Double) {
        val c = cursor[voice]
        samples[voice][c] = value
        cursor[voice] = (c + 1) % size
    }
}

internal class FmOperatorEnvelope(shape: FmOperatorShape?, dt: Double) {
    private val endLevel = shape?.endLevel?.toDouble() ?: 0.0
    private val attackSec = (shape?.attackMs ?: 0f) * .001
    private val attackStep = if (attackSec > 0.0) exp(-dt * 3.0 / attackSec) else 0.0
    private var attack = if (attackSec > 0.0) 1.0 else 0.0

    fun advance() { attack *= attackStep }

    fun modulation(decay: Double): Double = if (endLevel == 0.0 && attack == 0.0) decay
        else (1.0 - attack) * (endLevel + (1.0 - endLevel) * decay)

    // A carrier always goes silent. Its end level sets the energy in the slower decay.
    fun carrier(decay: Double): Double = if (endLevel == 0.0 && attack == 0.0) decay
        else (1.0 - attack) * ((1.0 - endLevel) * decay + endLevel * sqrt(decay))
}

/** Keep the fast branch faster than the patch-controlled decay. */
internal fun fmFastDecaySeconds(slowSeconds: Double): Double =
    minOf(0.014, slowSeconds.coerceAtLeast(1e-5) * 0.5)
