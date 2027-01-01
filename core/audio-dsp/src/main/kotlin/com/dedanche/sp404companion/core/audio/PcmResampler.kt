package com.dedanche.sp404companion.core.audio

import kotlin.math.roundToInt
import kotlin.math.roundToLong

object PcmResampler {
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
        // Keep frame counts identical to WavFileDecoder.resampleFloat.
        val count = srcFrames.toLong() * dstRate / srcRate
        require(count <= Int.MAX_VALUE / channels) { "Resampled PCM is too large" }
        val dstFrames = count.coerceAtLeast(1L).toInt()
        return resampleFiltered(input, channels, srcFrames, dstFrames, srcRate.toDouble() / dstRate, checkCancelled)
    }

    fun resampleFiltered(
        input: ShortArray, channels: Int, sourceFrames: Int, targetFrames: Int, ratio: Double,
        checkCancelled: () -> Unit
    ): ShortArray {
        require(
            channels > 0 && sourceFrames > 0 && targetFrames > 0 && ratio.isFinite() && ratio > 0.0 &&
                sourceFrames.toLong() * channels <= input.size.toLong() &&
                targetFrames.toLong() * channels <= Int.MAX_VALUE.toLong()
        )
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
            if (sum > 1e-12) {
                for (tap in weights.indices) weights[tap] /= sum
            }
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
                // Both stereo channels share the phase, boundary and interpolation weights.
                if (channels == 2) {
                    var left = 0.0
                    var right = 0.0
                    for (tap in weights.indices) {
                        val src = if (interior) start + tap else
                            (start.toLong() + tap).coerceIn(0L, sourceFrames.toLong() - 1).toInt()
                        val w = weights[tap]
                        val gain = if (nextWeights == null) w else w + (nextWeights[tap] - w) * fraction
                        left += input[src * 2] * gain
                        right += input[src * 2 + 1] * gain
                    }
                    output[frame * 2] = left.roundToInt().coerceIn(-32768, 32767).toShort()
                    output[frame * 2 + 1] = right.roundToInt().coerceIn(-32768, 32767).toShort()
                    continue
                }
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

    fun pitchShiftPcm(
        pcm: ShortArray,
        channels: Int,
        semitones: Float,
        checkCancelled: () -> Unit = {},
        maxOutputFrames: Int = Int.MAX_VALUE
    ): ShortArray {
        checkCancelled()
        val ch = channels
        require(ch in 1..2 && pcm.size % ch == 0) { "Invalid PCM channel layout" }
        if (pcm.isEmpty() || !semitones.isFinite() || kotlin.math.abs(semitones) < 0.01f) return pcm
        val clampedSemitones = semitones.coerceIn(-48f, 48f)
        val ratio = Math.pow(2.0, (clampedSemitones / 12.0).toDouble())
        val srcFrames = pcm.size / ch
        if (srcFrames <= 0) return ShortArray(0)
        val maxDstFrames = minOf((Int.MAX_VALUE / ch).toLong(), (16_000_000L / ch), maxOutputFrames.toLong()).coerceAtLeast(1L)
        val dstFrames = (srcFrames / ratio).roundToLong().coerceIn(1L, maxDstFrames).toInt()
        if (ratio > 1.0) return resampleFiltered(pcm, ch, srcFrames, dstFrames, ratio, checkCancelled)
        val shifted = OfflineFloatAdmission.shorts(dstFrames * ch)

        for (dstF in 0 until dstFrames) {
            if (dstF % 4096 == 0) checkCancelled()
            val srcPos = dstF * ratio
            val f1 = srcPos.toInt().coerceIn(0, srcFrames - 1)
            val f0 = (f1 - 1).coerceIn(0, srcFrames - 1)
            val f2 = (f1 + 1).coerceIn(0, srcFrames - 1)
            val f3 = (f1 + 2).coerceIn(0, srcFrames - 1)
            val frac = (srcPos - f1).toFloat()

            for (c in 0 until ch) {
                val y0 = pcm[f0 * ch + c].toFloat()
                val y1 = pcm[f1 * ch + c].toFloat()
                val y2 = pcm[f2 * ch + c].toFloat()
                val y3 = pcm[f3 * ch + c].toFloat()

                val c0 = y1
                val c1 = 0.5f * (y2 - y0)
                val c2 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3
                val c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2)

                val interpolated = ((c3 * frac + c2) * frac + c1) * frac + c0
                shifted[dstF * ch + c] = interpolated.roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return shifted
    }
}
