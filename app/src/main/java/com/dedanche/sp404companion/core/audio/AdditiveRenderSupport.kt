package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.pow

internal fun additiveCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded ADD render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded ADD render")
}

/** Full legal signed pitch-sweep range (+ nonlinear glide margin), without pow in the render loop. */
internal object AdditivePitchRatio {
    private val table = DoubleArray(76 * 16 + 1) { 2.0.pow((it / 16.0 - 26.0) / 12.0) }
    fun at(semitones: Double): Double {
        val position = (semitones.coerceIn(-26.0, 50.0) + 26.0) * 16.0
        val index = position.toInt().coerceAtMost(table.lastIndex - 1)
        return table[index] + (table[index + 1] - table[index]) * (position - index)
    }
}

/** Conservative signed-frequency bounds including nonlinear glide and maximum drift. */
internal fun additivePartialMayEnterBand(baseHz: Double, shiftHz: Double, sweep: Double, dispersion: Double, limit: Double): Boolean {
    val low = baseHz * AdditivePitchRatio.at(minOf(0.0, sweep) - 0.56) * 0.994 + shiftHz
    val high = baseHz * AdditivePitchRatio.at(maxOf(0.0, sweep) + 0.56) * (1.0 + dispersion) * 1.006 + shiftHz
    return low < limit && high > -limit && !(low >= -22.0 && high <= 22.0)
}
