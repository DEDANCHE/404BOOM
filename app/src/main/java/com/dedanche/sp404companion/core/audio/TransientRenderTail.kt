package com.dedanche.sp404companion.core.audio

import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.roundToInt

/** Bounded synthesis tail; the quiet window spans the longest delayed return. */
internal class TransientRenderTail(
    rate: Int,
    maximumSeconds: Double,
    minimumSeconds: Double,
    quietSeconds: Double = .05
) {
    val maxFrames = (maximumSeconds.coerceIn(.18, 16.0) * rate).roundToInt()
    private val minimumFrames = (minimumSeconds * rate).roundToInt()
    private val quietHold = (quietSeconds.coerceAtLeast(.05) * rate).roundToInt()
    private val fadeFrames = minOf((.12 * rate).roundToInt(), maxFrames / 3)
    private var peak = 0.0
    private var quiet = 0

    fun fade(frame: Int): Double {
        val remaining = maxFrames - 1 - frame
        return if (remaining >= fadeFrames) 1.0 else .5 * (1.0 - cos(PI * remaining / fadeFrames))
    }

    fun shouldStop(frame: Int, sample: Short): Boolean {
        val magnitude = FloatRenderCapture.magnitude(frame, sample)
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
