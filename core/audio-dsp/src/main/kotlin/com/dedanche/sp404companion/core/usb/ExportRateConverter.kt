package com.dedanche.sp404companion.core.usb

import com.dedanche.sp404companion.core.audio.DecimationKernel
import com.dedanche.sp404companion.core.audio.NativeDsp
import com.dedanche.sp404companion.core.audio.OfflineFloatAdmission
import com.dedanche.sp404companion.core.audio.RenderCancellation
import com.dedanche.sp404companion.core.audio.SynthesisRenderProfile
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Band-limited conversion between the 96 kHz master and 48 kHz playback/export clocks. */
object ExportRateConverter {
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
        val steep = SynthesisRenderProfile.current.usesSteepFilters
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
                if (steep && frame >= radius - 1 && frame < frames - radius) {
                    // Interior FIR windows have no edge extension. Walk both sides in lockstep.
                    var left = (frame - radius + 1) * channels + ch
                    var right = (frame + radius) * channels + ch
                    for (i in 0 until radius) {
                        sum += (safe(input[left]) + safe(input[right])) * weights[i]
                        left += channels
                        right -= channels
                    }
                } else if (steep) {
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
        if (SynthesisRenderProfile.current.usesSteepFilters && NativeDsp.available && frames > 0 && allFinite(input, checkCancelled)) {
            val kernel = DecimationKernel.steep
            if (NativeDsp.decimateSteepToFloats(input, frames, channels, kernel.taps, kernel.radius, output)) {
                return output
            }
        }
        decimateFloat(input, channels, checkCancelled) { index, sample -> output[index] = sample }
        return output
    }

    /** Preserve the Float32 rounding and PCM truncation of the 48 kHz preview. */
    fun halfRatePreview(input: FloatArray, channels: Int, checkCancelled: () -> Unit): ShortArray {
        require(channels in 1..2 && input.size % channels == 0)
        val frames = input.size / channels
        val output = OfflineFloatAdmission.shorts((frames / 2 + frames % 2) * channels)
        if (SynthesisRenderProfile.current.usesSteepFilters && NativeDsp.available && frames > 0 && allFinite(input, checkCancelled)) {
            val kernel = DecimationKernel.steep
            if (NativeDsp.decimateSteepToShorts(input, frames, channels, kernel.taps, kernel.radius, output)) {
                return output
            }
        }
        decimateFloat(input, channels, checkCancelled) { index, sample ->
            val safe = if (sample.isFinite()) sample.coerceIn(-1f, 1f) else 0f
            output[index] = (safe * 32767f).toInt().toShort()
        }
        return output
    }

    private inline fun decimateFloat(
        input: FloatArray, channels: Int, noinline checkCancelled: () -> Unit, write: (Int, Float) -> Unit
    ) {
        val frames = input.size / channels
        // Most masters are finite. Validate once and keep the tap loop free of sample checks.
        if (allFinite(input, checkCancelled)) {
            decimate(frames, channels, checkCancelled, { input[it].toDouble() }) { index, sample ->
                write(index, finiteFloat(sample))
            }
        } else {
            decimate(frames, channels, checkCancelled, { safe(input[it]) }) { index, sample ->
                write(index, finiteFloat(sample))
            }
        }
    }

    private fun allFinite(input: FloatArray, checkCancelled: () -> Unit): Boolean {
        for (i in input.indices) {
            if ((i and 8191) == 0) {
                RenderCancellation.checkpoint(i)
                checkCancelled()
            }
            if (!input[i].isFinite()) return false
        }
        return true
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
        if (SynthesisRenderProfile.current.usesSteepFilters) {
            decimateSteep(frames, channels, checkCancelled, read, write)
        } else {
            decimateLegacy(frames, channels, checkCancelled, read, write)
        }
    }

    private inline fun decimateSteep(
        frames: Int, channels: Int, checkCancelled: () -> Unit, read: (Int) -> Double,
        write: (Int, Double) -> Unit
    ) {
        val outFrames = frames / 2 + frames % 2
        val kernel = DecimationKernel.steep
        val halfTaps = kernel.taps
        val radius = kernel.radius
        for (frame in 0 until outFrames) {
            if ((frame and 1023) == 0) {
                RenderCancellation.checkpoint(frame)
                checkCancelled()
            }
            val center = frame * 2
            val firstSource = center - radius
            val interior = firstSource >= 0 && firstSource <= frames - halfTaps.size
            if (interior) {
                val centerIndex = center * channels
                var left = firstSource * channels
                var right = (center + radius) * channels
                val centerTap = halfTaps[radius]
                if (channels == 1) {
                    var sum = read(centerIndex) * centerTap
                    for (i in 0 until radius) {
                        sum += (read(left++) + read(right--)) * halfTaps[i]
                    }
                    write(frame, sum)
                } else {
                    // Keep the tap order independent and identical for both channels.
                    var sumLeft = read(centerIndex) * centerTap
                    var sumRight = read(centerIndex + 1) * centerTap
                    for (i in 0 until radius) {
                        val tap = halfTaps[i]
                        sumLeft += (read(left) + read(right)) * tap
                        sumRight += (read(left + 1) + read(right + 1)) * tap
                        left += 2
                        right -= 2
                    }
                    write(frame * 2, sumLeft)
                    write(frame * 2 + 1, sumRight)
                }
                continue
            }
            for (ch in 0 until channels) {
                var sum = read(center * channels + ch) * halfTaps[radius]
                for (i in 0 until radius) {
                    val distance = radius - i
                    val left = (center - distance).coerceAtLeast(0)
                    val right = center + minOf(distance, frames - 1 - center)
                    sum += (read(left * channels + ch) + read(right * channels + ch)) * halfTaps[i]
                }
                write(frame * channels + ch, sum)
            }
        }
    }

    private inline fun decimateLegacy(
        frames: Int, channels: Int, checkCancelled: () -> Unit, read: (Int) -> Double,
        write: (Int, Double) -> Unit
    ) {
        val outFrames = frames / 2 + frames % 2
        val kernel = DecimationKernel.legacy
        val taps = kernel.taps
        val radius = kernel.radius
        for (frame in 0 until outFrames) {
            if ((frame and 1023) == 0) {
                RenderCancellation.checkpoint(frame)
                checkCancelled()
            }
            val firstSource = frame * 2 - radius
            val interior = firstSource >= 0 && firstSource <= frames - taps.size
            for (ch in 0 until channels) {
                var sum = 0.0
                if (interior) {
                    var source = firstSource * channels + ch
                    for (i in taps.indices) {
                        sum += read(source) * taps[i]
                        source += channels
                    }
                } else {
                    for (i in taps.indices) {
                        val src = (firstSource + i).coerceIn(0, frames - 1)
                        sum += read(src * channels + ch) * taps[i]
                    }
                }
                write(frame * channels + ch, sum)
            }
        }
    }
}
