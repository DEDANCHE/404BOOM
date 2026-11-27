package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.math.roundToInt

internal object PcmResampler {
    fun resample(
        input: ShortArray,
        channels: Int,
        srcRate: Int,
        dstRate: Int,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        require(channels > 0 && input.size % channels == 0 && srcRate > 0 && dstRate > 0)
        checkCancelled()
        if (srcRate == dstRate) return input
        val ch = channels
        val sRate = srcRate
        val dRate = dstRate
        val srcFrames = input.size / ch
        if (srcFrames <= 0) return ShortArray(0)
        val maxDstFrames = (Int.MAX_VALUE / ch).toLong().coerceAtLeast(1L)
        val dstFrames = (srcFrames.toLong() * dRate / sRate).coerceIn(1L, maxDstFrames).toInt()
        if (sRate > dRate) {
            return downsampleFiltered(input, ch, srcFrames, dstFrames, sRate.toDouble() / dRate, checkCancelled)
        }
        val output = OfflineFloatAdmission.shorts(dstFrames * ch)
        val ratio = sRate.toDouble() / dRate.toDouble()

        for (dstF in 0 until dstFrames) {
            if (dstF % 4096 == 0) checkCancelled()
            val srcPos = dstF * ratio
            val srcF0 = srcPos.toInt().coerceIn(0, srcFrames - 1)
            val srcF1 = (srcF0 + 1).coerceAtMost(srcFrames - 1)
            val frac = (srcPos - srcF0).toFloat().coerceIn(0f, 1f)

            for (c in 0 until ch) {
                val s0 = input[srcF0 * ch + c].toFloat()
                val s1 = input[srcF1 * ch + c].toFloat()
                val interpolated = s0 + frac * (s1 - s0)
                output[dstF * ch + c] = interpolated.roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return output
    }

    fun downsampleFiltered(
        input: ShortArray, channels: Int, sourceFrames: Int, targetFrames: Int, ratio: Double,
        checkCancelled: () -> Unit
    ): ShortArray {
        val cutoff = 0.94 / ratio
        val radius = (24 * ratio).roundToInt().coerceIn(24, 256)
        val phases = 256
        val kernels = arrayOfNulls<DoubleArray>(phases)
        fun kernel(phase: Int): DoubleArray {
            kernels[phase]?.let { return it }
            checkCancelled()
            val fractional = phase.toDouble() / phases
            val weights = OfflineFloatAdmission.doubles(2 * radius + 1) { tap ->
                val distance = tap - radius - fractional
                if (abs(distance) >= radius) 0.0 else {
                    val angle = Math.PI * distance
                    val sinc = if (angle == 0.0) cutoff else kotlin.math.sin(angle * cutoff) / angle
                    sinc * (0.5 + 0.5 * kotlin.math.cos(angle / radius))
                }
            }
            val sum = weights.sum()
            for (tap in weights.indices) weights[tap] /= sum
            kernels[phase] = weights
            return weights
        }
        return OfflineFloatAdmission.shorts(targetFrames * channels).also { output ->
            for (frame in 0 until targetFrames) {
                if (frame % 1024 == 0) checkCancelled()
                val position = frame * ratio
                val center = position.toInt()
                val phase = ((position - center) * phases).toInt().coerceIn(0, phases - 1)
                val weights = kernel(phase)
                for (channel in 0 until channels) {
                    var value = 0.0
                    for (tap in weights.indices) {
                        val source = (center.toLong() + tap - radius).coerceIn(0L, sourceFrames.toLong() - 1).toInt()
                        value += input[source * channels + channel] * weights[tap]
                    }
                    output[frame * channels + channel] = value.roundToInt().coerceIn(-32768, 32767).toShort()
                }
            }
        }
    }

}
