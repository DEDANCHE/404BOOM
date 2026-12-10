package com.dedanche.sp404companion.core.audio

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
        val srcFrames = input.size / channels
        if (srcFrames == 0) return input
        val dstFrames = (srcFrames.toLong() * dstRate / srcRate).coerceIn(1L, (Int.MAX_VALUE / channels).toLong()).toInt()
        return resampleFiltered(input, channels, srcFrames, dstFrames, srcRate.toDouble() / dstRate, checkCancelled)
    }

    fun resampleFiltered(
        input: ShortArray, channels: Int, sourceFrames: Int, targetFrames: Int, ratio: Double,
        checkCancelled: () -> Unit
    ): ShortArray {
        val design = RateConversionKernel(ratio, maxRadius = 256)
        val radius = design.radius
        val phases = 256
        val kernels = arrayOfNulls<DoubleArray>(phases + 1)
        fun kernel(phase: Int): DoubleArray {
            kernels[phase]?.let { return it }
            checkCancelled()
            val fractional = phase.toDouble() / phases
            val weights = OfflineFloatAdmission.doubles(2 * radius + 1) { tap ->
                design.weight(tap - radius - fractional)
            }
            val sum = weights.sum()
            for (tap in weights.indices) weights[tap] /= sum
            kernels[phase] = weights
            return weights
        }
        return OfflineFloatAdmission.shorts(targetFrames * channels).also { output ->
            for (frame in 0 until targetFrames) {
                if ((frame and 1023) == 0) {
                    RenderCancellation.checkpoint(frame)
                    checkCancelled()
                }
                val position = frame * ratio
                val center = position.toInt()
                val scaledPhase = (position - center) * phases
                val phase = scaledPhase.toInt().coerceIn(0, phases - 1)
                val fraction = scaledPhase - phase
                val weights = kernel(phase)
                val nextWeights = if (fraction > 0) kernel(phase + 1) else null
                val start = center - radius
                val interior = start >= 0 && start <= sourceFrames - weights.size
                for (channel in 0 until channels) {
                    var value = 0.0
                    for (tap in weights.indices) {
                        val source = if (interior) start + tap else
                            (start.toLong() + tap).coerceIn(0L, sourceFrames.toLong() - 1).toInt()
                        val weight = weights[tap]
                        val interpolated = if (nextWeights == null) weight else weight + (nextWeights[tap] - weight) * fraction
                        value += input[source * channels + channel] * interpolated
                    }
                    output[frame * channels + channel] = value.roundToInt().coerceIn(-32768, 32767).toShort()
                }
            }
        }
    }
}
