package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.pow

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

/** Center fixed-duty pulse oscillators before their ring products, retaining bounded plateau levels. */
internal fun vaPulse(phase: Double, increment: Double, duty: Double): Double {
    val width = increment.coerceIn(1e-9, .45)
    var pulse = if (phase < duty) 1.0 else -1.0
    pulse += SynthAudioCommon.polyBlep(phase, width)
    val shifted = phase + 1.0 - duty
    pulse -= SynthAudioCommon.polyBlep(if (shifted >= 1.0) shifted - 1.0 else shifted, width)
    return (pulse - (2.0 * duty - 1.0)) / (2.0 * maxOf(duty, 1.0 - duty))
}
