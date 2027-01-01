package com.dedanche.sp404companion.core.audio

import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Offline mastering and quantization stage for WAV/hardware exports:
 * 1) Polyphase FIR true-peak lookahead limiter (-1.0 dBTP ceiling, linked stereo).
 * 2) Silence-gated TPDF dither + 1st-order psychoacoustic error-feedback noise shaping for 16-bit PCM.
 * 3) Silence-gated TPDF dither for 24-bit PCM.
 */
object ExportDspMastering {

    const val DEFAULT_DITHER_16_SEED = 0x404D17
    const val DEFAULT_DITHER_24_SEED = 0x404D24
    private const val PEAK_PHASES = 8
    private const val PEAK_RADIUS = 64
    // Reserve room for a peak between the interpolated points.
    private val peakGridMargin = 10.0.pow(-0.2 / 20.0)
    private val peakKernels = Array(PEAK_PHASES - 1) { phase ->
        val offset = (phase + 1).toDouble() / PEAK_PHASES
        val taps = DoubleArray(2 * PEAK_RADIUS) { tap ->
            val distance = tap - PEAK_RADIUS + 1 - offset
            val angle = PI * distance
            sin(angle) / angle * (0.5 + 0.5 * cos(angle / PEAK_RADIUS))
        }
        val sum = taps.sum()
        for (tap in taps.indices) taps[tap] /= sum
        taps
    }
    private val peakKernelGain = peakKernels.maxOf { taps -> taps.sumOf { abs(it) } }

    /**
     * Limits [pcm] (mono or interleaved stereo) using an 8x band-limited peak estimate
     * and a margin below [ceilingDb]. Returns [pcm] directly if the input needs no gain reduction.
     */
    fun limitTruePeakFloat(
        pcm: FloatArray,
        channels: Int = 1,
        sampleRate: Int = 48000,
        ceilingDb: Double = -1.0
    ): FloatArray {
        require(channels in 1..2 && pcm.size % channels == 0)
        require(sampleRate > 0 && ceilingDb.isFinite() && ceilingDb <= 0.0)
        return limitPeak(pcm, channels, sampleRate, 10.0.pow(ceilingDb / 20.0) * peakGridMargin)
    }

    fun limitWavPeak(pcm: FloatArray, channels: Int, sampleRate: Int, bits: Int): FloatArray {
        require(channels in 1..2 && pcm.size % channels == 0)
        require(sampleRate > 0)
        // Bound the reconstructed quantization error by the maximum absolute sum of a FIR phase.
        val margin = when (bits) {
            16 -> peakKernelGain * 2.6 / 32768.0 // 1.5 LSB for TPDF and rounding, plus 2 * 0.55 LSB feedback.
            24 -> peakKernelGain * 1.5 / 8388608.0
            32 -> 0.0
            else -> error("Unsupported WAV bit depth: $bits")
        }
        return limitPeak(pcm, channels, sampleRate, (10.0.pow(-1.0 / 20.0) - margin) * peakGridMargin)
    }

    private fun limitPeak(input: FloatArray, channels: Int, sampleRate: Int, ceiling: Double): FloatArray {
        val ch = channels
        val frames = input.size / ch
        if (frames <= 0) return input
        var samplePeak = 0.0
        var needsSanitizing = false
        for (i in input.indices) {
            RenderCancellation.checkpoint(i)
            val x = input[i]
            if (x.isFinite()) samplePeak = max(samplePeak, abs(x.toDouble())) else needsSanitizing = true
        }
        val pcm = if (needsSanitizing) OfflineFloatAdmission.floats(input.size) { safeSample(input[it]).toFloat() } else input
        if (samplePeak <= ceiling &&
            (samplePeak * peakKernelGain <= ceiling || measurePeak(pcm, ch, ceiling) <= ceiling)
        ) return pcm

        val lookahead = (sampleRate * 0.002).roundToInt().coerceIn(8, 256) // 2 ms lookahead
        val releaseCoeff = exp(-1.0 / (sampleRate * 0.065).coerceAtLeast(1.0))

        // Keep only the peaks needed by the lookahead window, regardless of clip duration.
        val out = OfflineFloatAdmission.floats(pcm.size)
        val framePeaks = DoubleArray(lookahead + 1)
        val queue = OfflineFloatAdmission.ints(lookahead + 2)
        var head = 0
        var count = 0
        var next = 0
        var precedingPeak = segmentPeak(pcm, ch, -1, frames)
        var curGain = 1.0
        for (f in 0 until frames) {
            RenderCancellation.checkpoint(f)
            val endWin = min(frames - 1, f + lookahead)
            while (count > 0 && queue[head] < f) {
                head = (head + 1) % queue.size
                count--
            }
            while (next <= endWin) {
                val followingPeak = segmentPeak(pcm, ch, next, frames)
                val peak = max(precedingPeak, followingPeak)
                precedingPeak = followingPeak
                framePeaks[next % framePeaks.size] = peak
                while (count > 0 && framePeaks[queue[(head + count - 1) % queue.size] % framePeaks.size] <= peak) count--
                queue[(head + count) % queue.size] = next++
                count++
            }
            val peakIdx = queue[head]
            val pk = framePeaks[peakIdx % framePeaks.size]
            val minTargetGain = if (pk > ceiling) ceiling / pk else 1.0
            curGain = if (minTargetGain < curGain) {
                // True linear ramp over remaining lookahead frames to peak
                val framesToPeak = max(1, peakIdx - f)
                val step = (curGain - minTargetGain) / framesToPeak
                max(minTargetGain, curGain - step)
            } else {
                1.0 - (1.0 - curGain) * releaseCoeff
            }
            // Guarantee exact sample safety right at peak frame
            val framePeak = framePeaks[f % framePeaks.size]
            val immediateReq = if (framePeak > ceiling) ceiling / framePeak else 1.0
            if (immediateReq < curGain) curGain = immediateReq
            val g = curGain.coerceIn(0.0, 1.0)
            for (c in 0 until ch) {
                val idx = f * ch + c
                out[idx] = (pcm[idx] * g).toFloat()
            }
        }
        val renderedPeak = measurePeak(out, ch)
        if (renderedPeak > ceiling) {
            val correction = (ceiling / renderedPeak) * (1.0 - 1e-7)
            for (i in out.indices) {
                RenderCancellation.checkpoint(i)
                out[i] = (out[i] * correction).toFloat()
            }
        }
        return out
    }

    /**
     * Quantizes Float32 [-1.0, 1.0] samples to 16-bit PCM using Triangular PDF (TPDF) dither
     * and optional 1st-order error-feedback noise shaping. Gated near digital silence so zero tails
     * remain strictly zero without background hiss.
     */
    fun ditherFloatTo16Bit(
        pcm: FloatArray,
        channels: Int = 1,
        seed: Int = DEFAULT_DITHER_16_SEED,
        noiseShape: Boolean = true
    ): ShortArray {
        require(channels in 1..2 && pcm.size % channels == 0) { "Incomplete PCM frame" }
        val out = OfflineFloatAdmission.shorts(pcm.size)
        quantize16(pcm, channels, seed, noiseShape) { i, sample -> out[i] = sample }
        return out
    }

    fun writeDithered16BitToBuffer(pcm: FloatArray, buf: ByteBuffer, channels: Int, seed: Int) {
        require(buf.remaining() / 2 >= pcm.size) { "Insufficient 16-bit PCM buffer" }
        quantize16(pcm, channels, seed, noiseShape = true) { _, sample -> buf.putShort(sample) }
    }

    private inline fun quantize16(
        pcm: FloatArray,
        channels: Int,
        seed: Int,
        noiseShape: Boolean,
        write: (Int, Short) -> Unit
    ) {
        require(channels in 1..2 && pcm.size % channels == 0)
        val ch = channels
        var rng = (seed.toLong() and 0xFFFFFFFFL).let { if (it == 0L) 0x9E3779B9L else it }
        // Keep separate dither streams so a silent right channel cannot
        // change the next left-channel noise sample. Mono retains its seed.
        val streams = longArrayOf(rng, (rng xor 0xA511E9B3L).let { if (it == 0L) 1L else it })
        val errHist = DoubleArray(ch)
        val silentRun = IntArray(ch) { 64 }
        val shapeCoeff = if (noiseShape) 0.55 else 0.0

        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            val s = safeSample(pcm[i]).coerceIn(-1.0, 1.0)
            val c = i and (ch - 1)
            silentRun[c] = if (abs(s) < 1e-6) min(64, silentRun[c] + 1) else 0
            if (s == 0.0 || silentRun[c] == 64) {
                errHist[c] = 0.0
                write(i, 0)
                continue
            }
            rng = nextRng32(streams[c])
            val u1 = rng ushr 8
            rng = nextRng32(rng)
            streams[c] = rng
            val tpdf = (u1 - (rng ushr 8)) / 16777216.0 // triangular, +/- one LSB

            val scaled = s * 32768.0 - shapeCoeff * errHist[c]
            val q = kotlin.math.round(scaled + tpdf).coerceIn(-32768.0, 32767.0)
            errHist[c] = (q - scaled).coerceIn(-2.0, 2.0)
            write(i, q.toInt().toShort())
        }
    }

    /** Streams TPDF-dithered 24-bit little-endian samples directly into [buf] without an intermediate IntArray. */
    fun writeDithered24BitToBuffer(
        pcm: FloatArray,
        buf: ByteBuffer,
        channels: Int = 1,
        seed: Int = DEFAULT_DITHER_24_SEED
    ) {
        require(channels in 1..2 && pcm.size % channels == 0)
        require(buf.remaining() / 3 >= pcm.size) { "Insufficient 24-bit PCM buffer" }
        val initial = (seed.toLong() and 0xFFFFFFFFL).let { if (it == 0L) 0x517CC1B7L else it }
        val streams = longArrayOf(initial, (initial xor 0xA511E9B3L).let { if (it == 0L) 1L else it })
        val silentRun = IntArray(channels) { 64 }
        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            val s = safeSample(pcm[i]).coerceIn(-1.0, 1.0)
            val c = i % channels
            silentRun[c] = if (abs(s) < 1e-8) min(64, silentRun[c] + 1) else 0
            val v24 = if (s == 0.0 || silentRun[c] == 64) {
                0
            } else {
                var rng = nextRng32(streams[c])
                val u1 = (rng ushr 8).toDouble() / 16777216.0
                rng = nextRng32(rng)
                streams[c] = rng
                val u2 = (rng ushr 8).toDouble() / 16777216.0
                kotlin.math.round(s * 8388608.0 + (u1 - u2)).toInt().coerceIn(-8388608, 8388607)
            }
            buf.put((v24 and 0xFF).toByte())
            buf.put(((v24 shr 8) and 0xFF).toByte())
            buf.put(((v24 shr 16) and 0xFF).toByte())
        }
    }

    private fun measurePeak(pcm: FloatArray, channels: Int, stopAbove: Double = Double.POSITIVE_INFINITY): Double {
        val frames = pcm.size / channels
        var maximum = 0.0
        // Include ringing outside the file boundaries, treating absent samples as digital silence.
        for (frame in -PEAK_RADIUS until frames + PEAK_RADIUS - 1) {
            RenderCancellation.checkpoint(frame + PEAK_RADIUS)
            maximum = max(maximum, segmentPeak(pcm, channels, frame, frames))
            if (maximum > stopAbove) break
        }
        return maximum
    }

    private fun segmentPeak(pcm: FloatArray, channels: Int, frame: Int, frames: Int): Double {
        var maximum = 0.0
        val first = frame - PEAK_RADIUS + 1
        val startTap = max(0, -first)
        val endTap = min(2 * PEAK_RADIUS, frames - first)
        if (channels == 2) {
            if (frame in 0 until frames) {
                maximum = max(abs(pcm[frame * 2].toDouble()), abs(pcm[frame * 2 + 1].toDouble()))
            }
            // Reuse the FIR coefficients for both channels in the same pass.
            for (kernel in peakKernels) {
                var left = 0.0
                var right = 0.0
                var index = (first + startTap) * 2
                for (tap in startTap until endTap) {
                    val weight = kernel[tap]
                    left += pcm[index] * weight
                    right += pcm[index + 1] * weight
                    index += 2
                }
                maximum = maxOf(maximum, abs(left), abs(right))
            }
            return maximum
        }
        for (channel in 0 until channels) {
            if (frame in 0 until frames) maximum = max(maximum, abs(pcm[frame * channels + channel].toDouble()))
            for (kernel in peakKernels) {
                var sample = 0.0
                var index = (first + startTap) * channels + channel
                for (tap in startTap until endTap) {
                    sample += pcm[index] * kernel[tap]
                    index += channels
                }
                maximum = max(maximum, abs(sample))
            }
        }
        return maximum
    }

    private fun safeSample(v: Float): Double = if (v.isFinite()) v.toDouble() else 0.0

    private fun nextRng32(state: Long): Long {
        var x = state
        x = (x xor (x shl 13)) and 0xFFFFFFFFL
        x = (x xor (x ushr 17)) and 0xFFFFFFFFL
        x = (x xor (x shl 5)) and 0xFFFFFFFFL
        return if (x == 0L) 0x9E3779B9L else x
    }
}
