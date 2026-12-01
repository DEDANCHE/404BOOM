package com.dedanche.sp404companion.core.usb

import com.dedanche.sp404companion.core.audio.OfflineFloatAdmission
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Band-limited 2x interpolation of interleaved 48 kHz PCM. */
internal object ExportRateConverter {
    private const val RADIUS = 16
    private val weights = DoubleArray(RADIUS * 2) { i ->
        val x = i - RADIUS + 0.5
        val u = x / RADIUS
        val window = 0.42 + 0.5 * cos(PI * u) + 0.08 * cos(2.0 * PI * u)
        sin(PI * x) / (PI * x) * window
    }.let { w -> val sum = w.sum(); DoubleArray(w.size) { w[it] / sum } }

    private fun safe(v: Float): Double = if (v.isFinite()) v.toDouble() else 0.0
    private fun finiteFloat(v: Double): Float = v.coerceIn(-Float.MAX_VALUE.toDouble(), Float.MAX_VALUE.toDouble()).toFloat()

    fun doubleRate(input: FloatArray, channels: Int): FloatArray {
        require(channels in 1..2 && input.size % channels == 0)
        require(input.size <= Int.MAX_VALUE / 2)
        val frames = input.size / channels
        val output = OfflineFloatAdmission.floats(input.size * 2)
        for (frame in 0 until frames) {
            if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException()
            for (ch in 0 until channels) {
                output[(frame * 2) * channels + ch] = safe(input[frame * channels + ch]).toFloat()
                var sum = 0.0
                for (i in weights.indices) {
                    val source = (frame + i - RADIUS + 1).coerceIn(0, frames - 1)
                    sum += safe(input[source * channels + ch]) * weights[i]
                }
                output[(frame * 2 + 1) * channels + ch] = finiteFloat(sum)
            }
        }
        return output
    }
    private const val HALF_RADIUS = 31
    private val halfTaps = DoubleArray(2 * HALF_RADIUS + 1) { i ->
        val x = i - HALF_RADIUS
        val sinc = if (x == 0) 0.43 else sin(PI * 0.43 * x) / (PI * x)
        val u = x.toDouble() / (HALF_RADIUS + 1)
        val window = 0.42 + 0.5 * cos(PI * u) + 0.08 * cos(2.0 * PI * u)
        sinc * window
    }.let { raw -> val s = raw.sum(); DoubleArray(raw.size) { raw[it] / s } }

    /** Low-pass FIR before decimation; channels remain independent. */
    fun halfRate(input: FloatArray, channels: Int): FloatArray {
        require(channels in 1..2 && input.size % channels == 0)
        val frames = input.size / channels
        val outFrames = frames / 2 + frames % 2
        val output = OfflineFloatAdmission.floats(outFrames * channels)
        for (frame in 0 until outFrames) {
            if ((frame and 1023) == 0 && Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException()
            val firstSource = frame * 2 - HALF_RADIUS
            val interior = firstSource >= 0 && firstSource <= frames - halfTaps.size
            for (ch in 0 until channels) {
                var sum = 0.0
                if (interior) {
                    var source = firstSource * channels + ch
                    for (i in halfTaps.indices) {
                        sum += safe(input[source]) * halfTaps[i]
                        source += channels
                    }
                } else {
                    for (i in halfTaps.indices) {
                        val src = (firstSource + i).coerceIn(0, frames - 1)
                        sum += safe(input[src * channels + ch]) * halfTaps[i]
                    }
                }
                output[frame * channels + ch] = finiteFloat(sum)
            }
        }
        return output
    }
}
