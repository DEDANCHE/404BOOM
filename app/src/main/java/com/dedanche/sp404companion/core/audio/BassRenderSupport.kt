package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.pow

internal fun bassCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded 808 render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded 808 render")
}

/** Immutable interpolated ratios cover the complete 72-semitone glide and transient range. */
internal object BassPitchRatio {
    private const val STEPS = 32
    private const val RANGE = 72
    private val ratios = DoubleArray(2 * RANGE * STEPS + 1) {
        2.0.pow((it.toDouble() / STEPS - RANGE) / 12.0)
    }

    fun at(semitones: Double): Double {
        val position = (semitones.coerceIn(-RANGE.toDouble(), RANGE.toDouble()) + RANGE) * STEPS
        val index = position.toInt().coerceAtMost(ratios.lastIndex - 1)
        return ratios[index] + (ratios[index + 1] - ratios[index]) * (position - index)
    }
}
