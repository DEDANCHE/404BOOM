package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/** Symmetric 2:1 low-pass: cutoff is normalized to the input Nyquist frequency. */
internal class DecimationKernel(val radius: Int, cutoff: Double) {
    val taps = DoubleArray(2 * radius + 1) { i ->
        val x = i - radius
        val sinc = if (x == 0) cutoff else sin(PI * cutoff * x) / (PI * x)
        val u = x.toDouble() / (radius + 1)
        sinc * (0.42 + 0.5 * cos(PI * u) + 0.08 * cos(2.0 * PI * u))
    }.also { taps ->
        val sum = taps.sum()
        for (i in taps.indices) taps[i] /= sum
    }

    companion object {
        val legacy = DecimationKernel(31, .43)
        val steep = DecimationKernel(80, .455)
    }
}

/** Windowed-sinc design for fractional-rate PCM and Float32 conversion. */
internal class RateConversionKernel(ratio: Double, maxRadius: Int) {
    val radius = ceil(56 * maxOf(1.0, ratio)).toInt().coerceAtMost(maxRadius)
    private val cutoff = if (ratio > 1.0) .91 / ratio else .94

    fun weight(distance: Double): Double {
        if (abs(distance) >= radius) return 0.0
        val angle = PI * distance
        val u = angle / radius
        val sinc = if (angle == 0.0) cutoff else sin(angle * cutoff) / angle
        return sinc * (0.42 + 0.5 * cos(u) + 0.08 * cos(2 * u))
    }
}

/** Causal counterpart to the centered export converter; evaluate only on output ticks. */
internal class SynthesisDecimationFir(private val kernel: DecimationKernel = DecimationKernel.steep) {
    private val mask = Integer.highestOneBit(kernel.taps.size - 1) * 2 - 1
    private val buffer = DoubleArray(mask + 1)
    private var write = 0

    fun push(sample: Double) {
        buffer[write] = sample
        write = (write + 1) and mask
    }

    fun decimate(): Double {
        val radius = kernel.radius
        val center = write - 1 - radius
        var sum = kernel.taps[radius] * buffer[center and mask]
        for (i in 0 until radius) {
            val distance = radius - i
            sum += kernel.taps[i] * (buffer[(center - distance) and mask] + buffer[(center + distance) and mask])
        }
        return sum
    }
}
