package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.*

/** Check entry, loop and completion without clearing a worker interruption. */
fun chipCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded CHP render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded CHP render")
}

/** Center PWM around zero; compensate both edges, including a moving duty threshold. */
fun chipPulse(phase: Double, increment: Double, width: Double, widthChange: Double = 0.0): Double {
    val risingWidth = abs(increment).coerceIn(1e-9, .45)
    val relativeIncrement = increment - widthChange
    val fallingWidth = abs(relativeIncrement).coerceAtMost(.45)
    var pulse = if (phase < width) 1.0 else -1.0
    pulse += SynthAudioCommon.polyBlep(phase, risingWidth)
    val shifted = phase + 1.0 - width
    if (fallingWidth > 1e-9) {
        val edgePhase = shifted - floor(shifted)
        // Reverse traversal mirrors the residual and reverses the temporal step.
        val edge = if (relativeIncrement > 0.0) edgePhase else (1.0 - edgePhase) % 1.0
        pulse -= (if (relativeIncrement > 0.0) 1.0 else -1.0) * SynthAudioCommon.polyBlep(edge, fallingWidth)
    }
    // Normalize after centering so narrow duties do not hit the downstream safety clamp.
    return (pulse - (2.0 * width - 1.0)) / (2.0 * maxOf(width, 1.0 - width))
}

/** 32-step triangle with a centered sample-aperture average across crossed steps.
 * Preserves discrete plateaus when the aperture lies within one step.
 */
fun chipTriangle4Bit(phase: Double, phaseInc: Double, table: DoubleArray): Double {
    val pos = (phase - floor(phase)) * 32.0
    val width = (abs(phaseInc) * 32.0).coerceIn(0.0, 16.0)
    if (width < 1e-6) return table[pos.toInt() and 31]
    var left = pos - width * 0.5
    val right = pos + width * 0.5
    val first = floor(left).toInt()
    if (right <= first + 1.0) return table[first and 31]
    // The usual low-register case spans only one DAC transition.
    if (right <= first + 2.0) {
        val edge = first + 1.0
        return (table[first and 31] * (edge - left) + table[(first + 1) and 31] * (right - edge)) / width
    }
    var sum = 0.0
    while (left < right) {
        val index = floor(left).toInt()
        val end = minOf(right, index + 1.0)
        sum += table[index and 31] * (end - left)
        left = end
    }
    return sum / width
}

private val chipDacScale = tanh(1.08)

/**
 * Hardware-calibrated NES 2A03 / Game Boy DMG resistor-ladder nonlinear DAC curve.
 * Models the Ricoh 2A03 rational resistor network 95.88 / (8128 / (15 * x) + 100) normalized
 * to unit scale, followed by symmetric soft saturation. This is a timbral approximation, not a circuit emulator.
 */
fun chipNonlinearDac(sample: Double): Double {
    if (!sample.isFinite()) return 0.0
    val a = abs(sample)
    if (a <= 1e-9) return 0.0
    // Normalized 2A03 rational resistor-ladder compression curve
    val ladder = (a * 1.484) / (1.0 + 0.484 * a)
    val signed = if (sample >= 0.0) ladder else -ladder
    return tanh(signed * 1.08) / chipDacScale
}
