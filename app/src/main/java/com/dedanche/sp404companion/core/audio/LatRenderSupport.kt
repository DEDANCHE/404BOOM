package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.pow

internal fun latCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded LAT render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded LAT render")
}

internal object LatPitchRatio {
    private val ratios = DoubleArray(32 * 16 + 1) { 2.0.pow((it / 16.0 - 14.0) / 12.0) }
    fun at(semitones: Double): Double {
        val position = (semitones.coerceIn(-14.0, 18.0) + 14.0) * 16.0
        val index = position.toInt().coerceAtMost(ratios.lastIndex - 1)
        return ratios[index] + (ratios[index + 1] - ratios[index]) * (position - index)
    }
}
