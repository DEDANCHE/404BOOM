package com.dedanche.sp404companion.core.usb

import com.dedanche.sp404companion.core.audio.DecimationKernel
import com.dedanche.sp404companion.core.audio.OfflineFloatAdmission
import com.dedanche.sp404companion.core.audio.RenderCancellation
import com.dedanche.sp404companion.core.audio.SynthesisRenderProfile
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Band-limited conversion between the 96 kHz master and 48 kHz playback/export clocks. */
internal object ExportRateConverter {
    private val legacyWeights = interpolationWeights(16)
    private val steepWeights = interpolationWeights(48)
    private fun interpolationWeights(radius: Int) = DoubleArray(radius * 2) { i ->
        val x = i - radius + 0.5
        val u = x / radius
        val window = 0.42 + 0.5 * cos(PI * u) + 0.08 * cos(2.0 * PI * u)
        sin(PI * x) / (PI * x) * window
    }.let { w -> val sum = w.sum(); DoubleArray(w.size) { w[it] / sum } }

    private fun safe(v: Float): Double = if (v.isFinite()) v.toDouble() else 0.0
    private fun finiteFloat(v: Double): Float = v.coerceIn(-Float.MAX_VALUE.toDouble(), Float.MAX_VALUE.toDouble()).toFloat()

    fun doubleRate(input: FloatArray, channels: Int, checkCancelled: () -> Unit = {}): FloatArray {
        require(channels in 1..2 && input.size % channels == 0)
        require(input.size <= Int.MAX_VALUE / 2)
        val steep = SynthesisRenderProfile.current == SynthesisRenderProfile.STEEP_FILTERS
        val weights = if (steep) steepWeights else legacyWeights
        val radius = weights.size / 2
        val frames = input.size / channels
        val output = OfflineFloatAdmission.floats(input.size * 2)
        for (frame in 0 until frames) {
            if ((frame and 1023) == 0) {
                RenderCancellation.checkpoint(frame)
                checkCancelled()
            }
            for (ch in 0 until channels) {
                output[(frame * 2) * channels + ch] = safe(input[frame * channels + ch]).toFloat()
                var sum = 0.0
                if (steep) {
                    for (i in 0 until radius) {
                        val left = (frame + i - radius + 1).coerceAtLeast(0)
                        val right = frame + minOf(radius - i, frames - 1 - frame)
                        sum += (safe(input[left * channels + ch]) + safe(input[right * channels + ch])) * weights[i]
                    }
                } else {
                    for (i in weights.indices) {
                        val source = (frame + i - radius + 1).coerceIn(0, frames - 1)
                        sum += safe(input[source * channels + ch]) * weights[i]
                    }
                }
                output[(frame * 2 + 1) * channels + ch] = finiteFloat(sum)
            }
        }
        return output
    }

    /** Low-pass FIR before decimation; channels remain independent. */
    fun halfRate(input: FloatArray, channels: Int, checkCancelled: () -> Unit = {}): FloatArray {
        require(channels in 1..2 && input.size % channels == 0)
        val frames = input.size / channels
        val output = OfflineFloatAdmission.floats((frames / 2 + frames % 2) * channels)
        decimate(frames, channels, checkCancelled, { safe(input[it]) }) { index, sample ->
            output[index] = finiteFloat(sample)
        }
        return output
    }

    fun halfRatePcm16(input: ShortArray, channels: Int): ShortArray {
        require(channels in 1..2 && input.size % channels == 0)
        val frames = input.size / channels
        val output = OfflineFloatAdmission.shorts((frames / 2 + frames % 2) * channels)
        decimate(frames, channels, {}, { input[it].toDouble() }) { index, sample ->
            output[index] = sample.roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return output
    }

    private inline fun decimate(
        frames: Int, channels: Int, checkCancelled: () -> Unit, read: (Int) -> Double,
        write: (Int, Double) -> Unit
    ) {
        val outFrames = frames / 2 + frames % 2
        val steep = SynthesisRenderProfile.current == SynthesisRenderProfile.STEEP_FILTERS
        val kernel = if (steep) DecimationKernel.steep else DecimationKernel.legacy
        val halfTaps = kernel.taps
        val radius = kernel.radius
        for (frame in 0 until outFrames) {
            if ((frame and 1023) == 0) {
                RenderCancellation.checkpoint(frame)
                checkCancelled()
            }
            val firstSource = frame * 2 - radius
            val interior = firstSource >= 0 && firstSource <= frames - halfTaps.size
            for (ch in 0 until channels) {
                var sum = 0.0
                if (steep) {
                    val center = frame * 2
                    sum = read(center * channels + ch) * halfTaps[radius]
                    for (i in 0 until radius) {
                        val distance = radius - i
                        val left = if (interior) center - distance else (center - distance).coerceAtLeast(0)
                        val right = if (interior) center + distance else center + minOf(distance, frames - 1 - center)
                        sum += (read(left * channels + ch) + read(right * channels + ch)) * halfTaps[i]
                    }
                } else if (interior) {
                    var source = firstSource * channels + ch
                    for (i in halfTaps.indices) {
                        sum += read(source) * halfTaps[i]
                        source += channels
                    }
                } else {
                    for (i in halfTaps.indices) {
                        val src = (firstSource + i).coerceIn(0, frames - 1)
                        sum += read(src * channels + ch) * halfTaps[i]
                    }
                }
                write(frame * channels + ch, sum)
            }
        }
    }
}
