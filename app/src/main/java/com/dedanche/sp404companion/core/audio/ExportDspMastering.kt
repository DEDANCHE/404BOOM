package com.dedanche.sp404companion.core.audio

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
 * 3) Gentle TPDF dither for 24-bit PCM.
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
        val ch = channels
        val frames = pcm.size / ch
        if (frames <= 0) return pcm
        val ceiling = 10.0.pow(ceilingDb / 20.0)

        val framePeaks = OfflineFloatAdmission.doubles(frames)
        val hasNonFinite = pcm.any { !it.isFinite() }
        val sanitized = if (hasNonFinite) OfflineFloatAdmission.floats(pcm.size) { if (pcm[it].isFinite()) pcm[it] else 0f } else pcm
        val maxPeak = measurePeak(sanitized, ch, framePeaks)
        if (maxPeak <= ceiling) return sanitized

        val lookahead = (sampleRate * 0.002).roundToInt().coerceIn(8, 256) // 2 ms lookahead
        val releaseCoeff = exp(-1.0 / (sampleRate * 0.065).coerceAtLeast(1.0))

        // Lookahead minimum-gain envelope across the lookahead window
        val out = OfflineFloatAdmission.floats(pcm.size)
        val queue = OfflineFloatAdmission.ints(lookahead + 2)
        var head = 0
        var count = 0
        var next = 0
        var curGain = 1.0
        for (f in 0 until frames) {
            RenderCancellation.checkpoint(f)
            val endWin = min(frames - 1, f + lookahead)
            while (count > 0 && queue[head] < f) {
                head = (head + 1) % queue.size
                count--
            }
            while (next <= endWin) {
                while (count > 0 && framePeaks[queue[(head + count - 1) % queue.size]] <= framePeaks[next]) count--
                queue[(head + count) % queue.size] = next++
                count++
            }
            val peakIdx = queue[head]
            val pk = framePeaks[peakIdx]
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
            val immediateReq = if (framePeaks[f] > ceiling) ceiling / framePeaks[f] else 1.0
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
        require(channels in 1..2 && pcm.size % channels == 0)
        val ch = channels
        val out = OfflineFloatAdmission.shorts(pcm.size)
        var rng = (seed.toLong() and 0xFFFFFFFFL).let { if (it == 0L) 0x9E3779B9L else it }
        val errHist = OfflineFloatAdmission.doubles(ch)
        val silentRun = IntArray(ch)
        val shapeCoeff = if (noiseShape) 0.55 else 0.0

        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            val s = safeSample(pcm[i]).coerceIn(-1.0, 1.0)
            val c = i % ch
            if (abs(s) < 1e-6) {
                if (silentRun[c] < 64) silentRun[c]++
                if (silentRun[c] >= 64) {
                    errHist[c] *= 0.25
                    if (abs(errHist[c]) < 1e-7) errHist[c] = 0.0
                    out[i] = 0
                    continue
                }
            } else {
                silentRun[c] = 0
            }
            rng = nextRng32(rng)
            val u1 = (rng ushr 8).toDouble() / 16777216.0
            rng = nextRng32(rng)
            val u2 = (rng ushr 8).toDouble() / 16777216.0
            val tpdf = u1 - u2 // [-1.0, +1.0) LSB triangular PDF

            val scaled = s * 32767.0 - shapeCoeff * errHist[c]
            val q = kotlin.math.round(scaled + tpdf).coerceIn(-32768.0, 32767.0)
            errHist[c] = (q - scaled).coerceIn(-2.0, 2.0)
            out[i] = q.toInt().toShort()
        }
        return out
    }

    fun ditherFloatTo24BitInt(
        pcm: FloatArray,
        seed: Int = 0x404D24
    ): IntArray {
        val out = OfflineFloatAdmission.ints(pcm.size)
        var rng = (seed.toLong() and 0xFFFFFFFFL).let { if (it == 0L) 0x517CC1B7L else it }
        var silentRun = 0
        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            val s = safeSample(pcm[i]).coerceIn(-1.0, 1.0)
            if (abs(s) < 1e-8) {
                if (silentRun < 64) silentRun++
                if (silentRun >= 64) {
                    out[i] = 0
                    continue
                }
            } else {
                silentRun = 0
            }
            rng = nextRng32(rng)
            val u1 = (rng ushr 8).toDouble() / 16777216.0
            rng = nextRng32(rng)
            val u2 = (rng ushr 8).toDouble() / 16777216.0
            val tpdf = u1 - u2
            out[i] = kotlin.math.round(s * 8388607.0 + tpdf).toInt().coerceIn(-8388608, 8388607)
        }
        return out
    }

    /** Streams TPDF-dithered 24-bit little-endian samples directly into [buf] without an intermediate IntArray. */
    fun writeDithered24BitToBuffer(
        pcm: FloatArray,
        buf: java.nio.ByteBuffer,
        seed: Int = 0x404D24
    ) {
        var rng = (seed.toLong() and 0xFFFFFFFFL).let { if (it == 0L) 0x517CC1B7L else it }
        var silentRun = 0
        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            val s = safeSample(pcm[i]).coerceIn(-1.0, 1.0)
            val v24 = if (abs(s) < 1e-8 && (++silentRun >= 64)) {
                0
            } else {
                if (abs(s) >= 1e-8) silentRun = 0
                rng = nextRng32(rng)
                val u1 = (rng ushr 8).toDouble() / 16777216.0
                rng = nextRng32(rng)
                val u2 = (rng ushr 8).toDouble() / 16777216.0
                kotlin.math.round(s * 8388607.0 + (u1 - u2)).toInt().coerceIn(-8388608, 8388607)
            }
            buf.put((v24 and 0xFF).toByte())
            buf.put(((v24 shr 8) and 0xFF).toByte())
            buf.put(((v24 shr 16) and 0xFF).toByte())
        }
    }

    private fun measurePeak(pcm: FloatArray, channels: Int, peaks: DoubleArray? = null): Double {
        val frames = pcm.size / channels
        var maximum = 0.0
        for (channel in 0 until channels) {
            for (frame in -1 until frames) {
                RenderCancellation.checkpoint(frame + 1)
                val s0 = if (frame - 1 in 0 until frames) safeSample(pcm[(frame - 1) * channels + channel]) else 0.0
                val s1 = if (frame in 0 until frames) safeSample(pcm[frame * channels + channel]) else 0.0
                val s2 = if (frame + 1 in 0 until frames) safeSample(pcm[(frame + 1) * channels + channel]) else 0.0
                val s3 = if (frame + 2 in 0 until frames) safeSample(pcm[(frame + 2) * channels + channel]) else 0.0
                val peak = estimateSegmentTruePeak4x(s0, s1, s2, s3)
                val peakFrame = frame.coerceAtLeast(0)
                if (peaks != null) {
                    if (peak > peaks[peakFrame]) peaks[peakFrame] = peak
                    val nextFrame = frame + 1
                    if (nextFrame in 0 until frames && peak > peaks[nextFrame]) peaks[nextFrame] = peak
                }
                if (peak > maximum) maximum = peak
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
