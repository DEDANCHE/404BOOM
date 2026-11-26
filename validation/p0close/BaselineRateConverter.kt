package com.dedanche.sp404companion.core.usb

import com.dedanche.sp404companion.core.audio.OfflineFloatAdmission
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Band-limited 2x interpolation of interleaved 48 kHz PCM. */
internal object BaselineRateConverter {
    private const val RADIUS = 16
    private val weights = DoubleArray(RADIUS * 2) { i ->
        val x = i - RADIUS + 0.5
        sin(PI * x) / (PI * x) * (0.5 + 0.5 * cos(PI * x / RADIUS))
    }.let { w -> val sum = w.sum(); DoubleArray(w.size) { w[it] / sum } }

    fun doubleRate(input: FloatArray, channels: Int): FloatArray {
        require(channels in 1..2 && input.size % channels == 0)
        require(input.size <= Int.MAX_VALUE / 2)
        val frames = input.size / channels
        val output = OfflineFloatAdmission.floats(input.size * 2)
        for (frame in 0 until frames) {
            if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException()
            for (ch in 0 until channels) {
                output[(frame * 2) * channels + ch] = input[frame * channels + ch]
                var sum = 0.0
                for (i in weights.indices) {
                    val source = (frame + i - RADIUS + 1).coerceIn(0, frames - 1)
                    sum += input[source * channels + ch] * weights[i]
                }
                output[(frame * 2 + 1) * channels + ch] = sum.toFloat()
            }
        }
        return output
    }
    /** Low-pass FIR before decimation; channels remain independent. */
    fun halfRate(input: FloatArray, channels: Int): FloatArray {
        require(channels in 1..2 && input.size % channels == 0)
        val frames = input.size / channels
        val output = OfflineFloatAdmission.floats((frames / 2 + frames % 2) * channels)
        val radius = 32
        val taps = DoubleArray(2 * radius + 1) { i ->
            val x = i - radius
            val sinc = if (x == 0) 0.46 else sin(PI * 0.46 * x) / (PI * x)
            sinc * (0.5 + 0.5 * cos(PI * x / radius))
        }
        val norm = taps.sum()
        for (frame in 0 until output.size / channels) {
            if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException()
            for (ch in 0 until channels) {
                var sum = 0.0
                for (i in taps.indices) {
                    val src = (frame * 2 + i - radius).coerceIn(0, frames - 1)
                    sum += input[src * channels + ch] * taps[i]
                }
                output[frame * channels + ch] = (sum / norm).toFloat()
            }
        }
        return output
    }
}
