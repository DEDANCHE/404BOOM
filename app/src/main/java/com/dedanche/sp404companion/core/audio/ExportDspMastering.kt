package com.dedanche.sp404companion.core.audio

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Offline mastering and quantization stage for WAV/hardware exports:
 * 1) 4x Catmull-Rom intersample true-peak lookahead limiter (-1.0 dBTP ceiling, linked stereo).
 * 2) Silence-gated TPDF dither + 1st-order psychoacoustic error-feedback noise shaping for 16-bit PCM.
 * 3) Silence-gated TPDF dither for 24-bit PCM.
 */
object ExportDspMastering {

    internal fun estimateSegmentTruePeak4x(
        sPrev: Double,
        s0: Double,
        s1: Double,
        s2: Double
    ): Double {
        var peak = max(abs(s0), abs(s1))
        val c0 = s0
        val c1 = 0.5 * (s1 - sPrev)
        val c2 = sPrev - 2.5 * s0 + 2.0 * s1 - 0.5 * s2
        val c3 = 0.5 * (s2 - sPrev) + 1.5 * (s0 - s1)
        for (sub in 1..3) {
            val t = sub * 0.25
            val v = ((c3 * t + c2) * t + c1) * t + c0
            val a = abs(v)
            if (a > peak) peak = a
        }
        return peak
    }

    /**
     * Limits [pcm] (mono or interleaved stereo) so 4x oversampled intersample true peaks do not
     * exceed [ceilingDb] (default -1.0 dBTP ~= 0.89125). Returns [pcm] directly if already below ceiling.
     */
    fun limitTruePeakFloat(
        pcm: FloatArray,
        channels: Int = 1,
        sampleRate: Int = 48000,
        ceilingDb: Double = -1.0
    ): FloatArray {
        require(channels in 1..2 && pcm.size % channels == 0)
        require(sampleRate > 0 && ceilingDb.isFinite() && ceilingDb <= 0.0)
        return limitPeak(pcm, channels, sampleRate, 10.0.pow(ceilingDb / 20.0))
    }

    internal fun limitWavPeak(pcm: FloatArray, channels: Int, sampleRate: Int, bits: Int): FloatArray {
        require(channels in 1..2 && pcm.size % channels == 0)
        require(sampleRate > 0)
        // Leave room for quantizer error and the interpolator's small overshoot on that error.
        val margin = when (bits) {
            16 -> 4.0 / 32768.0
            24 -> 2.0 / 8388608.0
            32 -> 0.0
            else -> error("Unsupported WAV bit depth: $bits")
        }
        return limitPeak(pcm, channels, sampleRate, 10.0.pow(-1.0 / 20.0) - margin)
    }

    private fun limitPeak(pcm: FloatArray, channels: Int, sampleRate: Int, ceiling: Double): FloatArray {
        val ch = channels
        val frames = pcm.size / ch
        if (frames <= 0) return pcm
        if (measurePeak(pcm, ch, ceiling) <= ceiling) {
            for (i in pcm.indices) {
                RenderCancellation.checkpoint(i)
                if (!pcm[i].isFinite()) {
                    return OfflineFloatAdmission.floats(pcm.size) { safeSample(pcm[it]).toFloat() }
                }
            }
            return pcm
        }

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
                out[idx] = (safeSample(pcm[idx]) * g).toFloat()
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
        seed: Int = 0x404D17,
        noiseShape: Boolean = true
    ): ShortArray {
        val out = OfflineFloatAdmission.shorts(pcm.size)
        quantize16(pcm, channels, seed, noiseShape) { i, sample -> out[i] = sample }
        return out
    }

    internal fun writeDithered16BitToBuffer(pcm: FloatArray, buf: ByteBuffer, channels: Int) {
        quantize16(pcm, channels, 0x404D17, noiseShape = true) { _, sample -> buf.putShort(sample) }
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
        val errHist = DoubleArray(ch)
        val silentRun = IntArray(ch) { 64 }
        val shapeCoeff = if (noiseShape) 0.55 else 0.0

        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            val s = safeSample(pcm[i]).coerceIn(-1.0, 1.0)
            val c = i % ch
            silentRun[c] = if (abs(s) < 1e-6) min(64, silentRun[c] + 1) else 0
            if (s == 0.0 || silentRun[c] == 64) {
                errHist[c] = 0.0
                write(i, 0)
                continue
            }
            rng = nextRng32(rng)
            val u1 = (rng ushr 8).toDouble() / 16777216.0
            rng = nextRng32(rng)
            val u2 = (rng ushr 8).toDouble() / 16777216.0
            val tpdf = u1 - u2 // [-1.0, +1.0) LSB triangular PDF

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
        seed: Int = 0x404D24
    ) {
        require(channels in 1..2 && pcm.size % channels == 0)
        var rng = (seed.toLong() and 0xFFFFFFFFL).let { if (it == 0L) 0x517CC1B7L else it }
        val silentRun = IntArray(channels) { 64 }
        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            val s = safeSample(pcm[i]).coerceIn(-1.0, 1.0)
            val c = i % channels
            silentRun[c] = if (abs(s) < 1e-8) min(64, silentRun[c] + 1) else 0
            val v24 = if (s == 0.0 || silentRun[c] == 64) {
                0
            } else {
                rng = nextRng32(rng)
                val u1 = (rng ushr 8).toDouble() / 16777216.0
                rng = nextRng32(rng)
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
        for (frame in -1 until frames) {
            RenderCancellation.checkpoint(frame + 1)
            maximum = max(maximum, segmentPeak(pcm, channels, frame, frames))
            if (maximum > stopAbove) break
        }
        return maximum
    }

    private fun segmentPeak(pcm: FloatArray, channels: Int, frame: Int, frames: Int): Double {
        var maximum = 0.0
        for (channel in 0 until channels) {
            val s0 = if (frame >= 1) safeSample(pcm[(frame - 1) * channels + channel]) else 0.0
            val s1 = if (frame >= 0) safeSample(pcm[frame * channels + channel]) else 0.0
            val s2 = if (frame < frames - 1) safeSample(pcm[(frame + 1) * channels + channel]) else 0.0
            val s3 = if (frame < frames - 2) safeSample(pcm[(frame + 2) * channels + channel]) else 0.0
            maximum = max(maximum, estimateSegmentTruePeak4x(s0, s1, s2, s3))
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
