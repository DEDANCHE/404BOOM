package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.abs

/** Check entry, loop and completion without clearing a worker interruption. */
internal fun chipCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded CHP render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded CHP render")
}

/** Center PWM around zero; compensate both edges, including a moving duty threshold. */
internal fun chipPulse(phase: Double, increment: Double, width: Double, widthChange: Double = 0.0): Double {
    val risingWidth = abs(increment).coerceIn(1e-9, .45)
    val fallingWidth = abs(increment - widthChange).coerceIn(1e-9, .45)
    var pulse = if (phase < width) 1.0 else -1.0
    pulse += SynthAudioCommon.polyBlep(phase, risingWidth)
    val shifted = phase + 1.0 - width
    pulse -= SynthAudioCommon.polyBlep(if (shifted >= 1.0) shifted - 1.0 else shifted, fallingWidth)
    // Normalize after centering so narrow duties do not hit the downstream safety clamp.
    return (pulse - (2.0 * width - 1.0)) / (2.0 * maxOf(width, 1.0 - width))
}
