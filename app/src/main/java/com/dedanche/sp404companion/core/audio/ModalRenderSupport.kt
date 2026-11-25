package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.*

internal fun modalCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded MDL render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded MDL render")
}

/** Signed bend ratios, interpolated without render-loop exp calls. */
internal object ModalPitchRatio {
    private val ratios = DoubleArray(42 * 16 + 1) { 2.0.pow((it / 16.0 - 18.0) / 12.0) }
    fun at(semitones: Double): Double {
        val position = (semitones.coerceIn(-18.0, 24.0) + 18.0) * 16.0
        val index = position.toInt().coerceAtMost(ratios.lastIndex - 1)
        return ratios[index] + (ratios[index + 1] - ratios[index]) * (position - index)
    }
}

/** Event-aware quiet stopping spans the longest waveguide period; the buffer has a hard ceiling. */
internal class ModalRenderTail(rate: Int, maximumSeconds: Double, lastEventSeconds: Double) {
    private val minimumFrames = ((lastEventSeconds + .05).coerceAtLeast(.12) * rate).roundToInt()
    val maxFrames = maximumSeconds.coerceAtLeast(minimumFrames.toDouble() / rate + .12)
        .coerceIn(.25, 18.0).times(rate).roundToInt()
    private val quietHold = (.05 * rate).roundToInt()
    private val fadeFrames = (.12 * rate).roundToInt()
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
