package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.pow

internal fun additiveCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded ADD render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded ADD render")
}

/** Full legal signed pitch-sweep range, without pow in the render loop. */
internal object AdditivePitchRatio {
    private val table = DoubleArray(72 * 16 + 1) { 2.0.pow((it / 16.0 - 24.0) / 12.0) }
    fun at(semitones: Double): Double {
        val position = (semitones.coerceIn(-24.0, 48.0) + 24.0) * 16.0
        val index = position.toInt().coerceAtMost(table.lastIndex - 1)
        return table[index] + (table[index + 1] - table[index]) * (position - index)
    }
}
