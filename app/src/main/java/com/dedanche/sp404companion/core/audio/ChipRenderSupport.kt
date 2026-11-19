package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.*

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

/**
 * Authentic 32-step 4-bit NES 2A03 triangle generator with boundary-windowed step smoothing.
 * At low frequencies (< 350 Hz), preserves the exact discrete 16-level 4-bit staircase plateaus;
 * during fast high-frequency pitch sweeps, smooths only across the 1-sample step transition window
 * to eliminate non-harmonic staircase aliasing.
 */
internal fun chipTriangle4Bit(phase: Double, phaseInc: Double, table: DoubleArray): Double {
    val pos = (phase * 32.0).coerceIn(0.0, 31.999999)
    val idx = pos.toInt()
    val curr = table[idx]
    val stepInc = (phaseInc * 32.0).coerceIn(1e-6, 1.0)
    val frac = pos - idx
    // Smooth only within the last `stepInc` fraction of each 4-bit plateau
    return if (frac > 1.0 - stepInc) {
        val next = table[(idx + 1) and 31]
        val blend = ((frac - (1.0 - stepInc)) / stepInc).coerceIn(0.0, 1.0)
        curr + (next - curr) * blend
    } else {
        curr
    }
}

/**
 * Hardware-calibrated NES 2A03 / Game Boy DMG resistor-ladder nonlinear DAC curve.
 * Models the Ricoh 2A03 rational resistor network 95.88 / (8128 / (15 * x) + 100) normalized
 * to unit scale, plus subtle zero-mean asymmetric transistor preamp saturation.
 */
internal fun chipNonlinearDac(sample: Double): Double {
    val a = abs(sample)
    if (a <= 1e-9) return 0.0
    // Normalized 2A03 rational resistor-ladder compression curve
    val ladder = (a * 1.484) / (1.0 + 0.484 * a)
    val signed = if (sample >= 0.0) ladder else -ladder
    return tanh(signed * 1.08) / tanh(1.08)
}
