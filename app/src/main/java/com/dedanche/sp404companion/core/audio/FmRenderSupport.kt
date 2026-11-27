package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.pow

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

/** Two feedback taps at fixed physical delays, referenced to 96 kHz. */
internal class FmFeedbackHistory(voices: Int, private val stride: Int) {
    private val size = 2 * stride
    private val samples = Array(voices) { DoubleArray(size) }
    private val cursor = IntArray(voices)
    fun average(voice: Int): Double {
        val c = cursor[voice]
        return 0.5 * (samples[voice][c] + samples[voice][(c + stride) % size])
    }
    fun push(voice: Int, value: Double) {
        val c = cursor[voice]
        samples[voice][c] = value
        cursor[voice] = (c + 1) % size
    }
}

/** Keep the fast branch faster than the patch-controlled decay. */
internal fun fmFastDecaySeconds(slowSeconds: Double): Double =
    minOf(0.014, slowSeconds.coerceAtLeast(1e-5) * 0.5)
