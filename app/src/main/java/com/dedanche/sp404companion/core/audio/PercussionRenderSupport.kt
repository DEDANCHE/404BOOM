package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.roundToInt

/** ASI/PRC entry, worker and loop checks preserve the thread interruption flag. */
internal fun percussionCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded percussion render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded percussion render")
}

/** Peak-relative quiet stop with a bounded buffer and a fade at the absolute ceiling. */
internal class PercussionRenderTail(
    rate: Int,
    decaySeconds: Double,
    lastStrikeSeconds: Double = 0.0,
    maximumSeconds: Double = 10.0
) {
    private val minimumFrames = ((lastStrikeSeconds + .10).coerceAtLeast(.12) * rate).roundToInt()
    private val quietHold = (.05 * rate).roundToInt()
    private val fadeFrames = (.12 * rate).roundToInt()
    val maxFrames = ((decaySeconds * 9.2 + lastStrikeSeconds + .14)
        .coerceAtLeast(minimumFrames.toDouble() / rate + .12)
        .coerceAtMost(maximumSeconds) * rate).roundToInt()
    private var peak = 0.0
    private var quiet = 0

    fun fade(frame: Int): Double {
        val remaining = maxFrames - 1 - frame
        return if (remaining >= fadeFrames) 1.0 else .5 * (1.0 - cos(PI * remaining / fadeFrames))
    }

    fun shouldStop(frame: Int, sample: Short): Boolean {
        return shouldStopMagnitude(frame, FloatRenderCapture.magnitude(frame, sample))
    }

    fun shouldStopMagnitude(frame: Int, magnitude: Double): Boolean {
        peak = maxOf(peak, magnitude)
        quiet = if (magnitude <= maxOf(0.8, peak * .0002511886)) quiet + 1 else 0
        return frame >= minimumFrames && quiet >= quietHold
    }

    fun finish(buffer: ShortArray, frames: Int): ShortArray {
        val result = if (frames < buffer.size) buffer.copyOf(frames) else buffer
        result[0] = 0
        result[result.lastIndex] = 0
        return SynthAudioCommon.trimRenderedTail(result)
    }
}
