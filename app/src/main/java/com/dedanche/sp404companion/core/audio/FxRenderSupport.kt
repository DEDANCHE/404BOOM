package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.*

internal fun fxCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded FX render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded FX render")
}

/** Bounded FX tails; the quiet window must span the longest possible delayed return. */
internal class FxRenderTail(
    rate: Int,
    maximumSeconds: Double,
    minimumSeconds: Double,
    quietSeconds: Double = .05
) {
    val maxFrames = (maximumSeconds.coerceIn(.18, 16.0) * rate).roundToInt()
    private val minimumFrames = (minimumSeconds * rate).roundToInt()
    private val quietHold = (quietSeconds.coerceAtLeast(.05) * rate).roundToInt()
    private val fadeFrames = minOf((.12 * rate).roundToInt(), maxFrames / 3)
    private var peak = 0
    private var quiet = 0

    fun fade(frame: Int): Double {
        val remaining = maxFrames - 1 - frame
        return if (remaining >= fadeFrames) 1.0 else .5 * (1.0 - cos(PI * remaining / fadeFrames))
    }

    fun shouldStop(frame: Int, sample: Short): Boolean {
        val magnitude = abs(sample.toInt())
        peak = maxOf(peak, magnitude)
        quiet = if (magnitude <= maxOf(2.0, peak * .0002511886)) quiet + 1 else 0
        return frame >= minimumFrames && quiet >= quietHold
    }

    fun finish(pcm: ShortArray, frames: Int): ShortArray {
        val result = if (frames < pcm.size) pcm.copyOf(frames) else pcm
        result[0] = 0
        result[result.lastIndex] = 0
        return SynthAudioCommon.trimRenderedTail(result)
    }
}

/** Interpolated pitch ratios cover all SFX/BNT modulation ranges without per-sample pow(). */
internal object FxPitchRatio {
    private const val STEPS = 16
    private const val RANGE = 60
    private val table = DoubleArray(RANGE * 2 * STEPS + 1) { 2.0.pow((it.toDouble() / STEPS - RANGE) / 12.0) }
    fun at(semitones: Double): Double {
        val position = (semitones.coerceIn(-RANGE.toDouble(), RANGE.toDouble()) + RANGE) * STEPS
        val i = position.toInt().coerceAtMost(table.lastIndex - 1)
        return table[i] + (table[i + 1] - table[i]) * (position - i)
    }
}

internal class FxCurve(function: (Double) -> Double) {
    private val table = DoubleArray(257) { function(it / 256.0) }
    fun at(progress: Double): Double {
        val position = progress.coerceIn(0.0, 1.0) * 256.0
        val i = position.toInt().coerceAtMost(255)
        return table[i] + (table[i + 1] - table[i]) * (position - i)
    }
}

internal object FxCurves {
    val sag = FxCurve { it.pow(1.35) }
    val capacitor = FxCurve { (1.0 - it).pow(1.6) }
    val laser = FxCurve { (1.0 - it).pow(2.2) }
    val riser = FxCurve { it.pow(1.6) }
    val rewindUp = FxCurve { it.pow(1.85) }
    val rewindBrake = FxCurve { (1.0 - it).pow(1.4) }
}

/** Generation preserves pitch class when fitting a carrier to an instrument register. */
internal fun fxCarrierInRegister(frequency: Float, minimum: Float, maximum: Float): Float {
    var hz = if (frequency.isFinite() && frequency > 0f) frequency else minimum
    while (hz < minimum) hz *= 2f
    while (hz > maximum) hz *= .5f
    return hz
}

/** Each pulse edge uses its own relative travel, including moving PWM and reversed PM. */
internal fun fxPulse(phase: Double, increment: Double, width: Double, widthChange: Double = 0.0): Double {
    val ph = phase - floor(phase)
    val risingWidth = abs(increment).coerceIn(1e-9, .45)
    val fallingWidth = abs(increment - widthChange).coerceIn(1e-9, .45)
    var pulse = if (ph < width) 1.0 else -1.0
    pulse += SynthAudioCommon.polyBlep(ph, risingWidth)
    val shifted = ph + 1.0 - width
    pulse -= SynthAudioCommon.polyBlep(if (shifted >= 1.0) shifted - 1.0 else shifted, fallingWidth)
    return pulse - (2.0 * width - 1.0)
}

/** Fractional read; current tape heads always stay within one buffer length of the write head. */
internal fun fxDelayRead(buffer: DoubleArray, write: Int, delay: Int, offset: Double): Double {
    var position = write - delay + offset
    if (position < 0.0) position += buffer.size
    if (position >= buffer.size) position -= buffer.size
    val i = position.toInt()
    val next = if (i + 1 == buffer.size) 0 else i + 1
    val fraction = position - i
    return buffer[i] + (buffer[next] - buffer[i]) * fraction
}

internal fun fxScaleSteps(baseMidi: Int, root: Int, scale: MusicalScale): List<Int> {
    val allowed = (-24..36).filter { Math.floorMod(baseMidi + it - root, 12) in scale.intervals }
    return listOf(-12, -7, -5, 0, 3, 5, 7, 12, 19).map { target ->
        allowed.minWith(compareBy<Int>({ abs(it - target) }, { it }))
    }.distinct()
}
