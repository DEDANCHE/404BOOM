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
        val position = (semitones.coerceIn(-36.0, 56.0) + 36.0) * 16.0
        val index = position.toInt().coerceAtMost(ratios.lastIndex - 1)
        return ratios[index] + (ratios[index + 1] - ratios[index]) * (position - index)
    }
}
