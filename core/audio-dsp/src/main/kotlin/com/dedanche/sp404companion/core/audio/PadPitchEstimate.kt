package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.math.sqrt

/** Optional mono 48 kHz readout for pitched pad bodies. Never changes the stored tuning. */
object PadPitchEstimate {
    /** Estimates fundamental frequency in Hz from mono 48 kHz PCM, or null if unstable/silent. */
    fun hz(pcm: ShortArray): Double? {
        // Locate the onset in the first half-second and omit the first 12 ms of impact.
        val limit = minOf(pcm.size, 24000)
        var peak = 0
        for (i in 0 until limit) peak = maxOf(peak, abs(pcm[i].toInt()))
        if (peak < 64) return null
        val start = (0 until limit).first { abs(pcm[it].toInt()) >= peak / 8 } + 576
        val count = minOf(720, (pcm.size - start) / 8)
        if (count < 180) return null
        val samples = DoubleArray(count) { i ->
            var sum = 0
            for (j in 0..7) sum += pcm[start + 8 * i + j].toInt()
            sum / 8.0
        }
        val mean = samples.average()
        var energy = 0.0
        for (i in samples.indices) {
            samples[i] -= mean
            energy += samples[i] * samples[i]
        }
        if (energy < count * 16.0 * 16.0) return null
        // At 6 kHz, lags 6–150 cover 1 kHz down to 40 Hz. Require three periods.
        val maxLag = minOf(150, count / 3)
        val scores = DoubleArray(maxLag + 2)
        var best = 0.0
        for (lag in 5 until scores.size) {
            var xy = 0.0
            var xx = 0.0
            var yy = 0.0
            for (i in lag until count) {
                val x = samples[i - lag]
                val y = samples[i]
                xy += x * y
                xx += x * x
                yy += y * y
            }
            if (minOf(xx, yy) < .04 * energy) continue
            val score = xy / sqrt(xx * yy)
            scores[lag] = score
            if (lag in 6..maxLag) best = maxOf(best, score)
        }
        if (best < .78) return null
        for (lag in 6..maxLag) {
            val a = scores[lag - 1]
            val b = scores[lag]
            val c = scores[lag + 1]
            if (b < maxOf(.78, best - .045) || b <= a || b < c) continue
            val offset = .5 * (a - c) / (a - 2 * b + c)
            val pitch = 6000.0 / (lag + offset.coerceIn(-.5, .5))
            return pitch.takeIf { it in 40.0..1000.0 }
        }
        return null
    }
}
