package com.dedanche.sp404companion.ui.screens

import androidx.compose.ui.graphics.Color
import com.dedanche.sp404companion.core.audio.*
import kotlin.math.*

// Two one-pole crossovers at 220 Hz and 3 kHz. Accumulate energy independently per channel.
internal fun DecodedAudio.bandColors(check: () -> Unit): List<Color> {
    val safeChannels = channels.coerceAtLeast(1)
    val safeFrames = minOf(totalFrames, pcmData.size / safeChannels)
    if (safeFrames <= 0) return emptyList()
    val n = min(safeFrames, 16384)
    val slow = FloatArray(safeChannels)
    val fast = FloatArray(safeChannels)
    return List(n) { bin ->
        if (bin % 128 == 0) check()
        var bass = 0f
        var mid = 0f
        var high = 0f
        val startF = (bin.toLong() * safeFrames / n).toInt()
        val endF = ((bin + 1L) * safeFrames / n).toInt()
        for (f in startF until endF) {
            for (c in 0 until safeChannels) {
                val x = pcmData[f * safeChannels + c] / 32768f
                slow[c] += .0284f * (x - slow[c])
                fast[c] += .325f * (x - fast[c])
                bass += abs(slow[c])
                mid += abs(fast[c] - slow[c])
                high += abs(x - fast[c])
            }
        }
        val scale = .68f / maxOf(.00001f, bass, mid, high)
        Color(.3f + bass * scale, .3f + mid * scale, .3f + high * scale)
    }
}

// Semitone-spaced Goertzel probes over the first 85 ms, independent channel powers.
// This is a spectral peak estimate, not a note or fundamental detector.
internal fun DecodedAudio.strikePeak(first: Int, end: Int, check: () -> Unit): Int? {
    if (channels !in 1..2 || first < 0 || sampleRate <= 0) return null
    val n = minOf(4096, minOf(end, totalFrames, pcmData.size / channels) - first)
    if (n < 256) return null
    val precision = pcmFloat?.takeIf { it.size == pcmData.size }
    val window = DoubleArray(n) { .5 - .5 * cos(2 * PI * it / (n - 1)) }
    val power = DoubleArray(97)
    val samples = DoubleArray(n)
    for (ch in 0 until channels) {
        for (i in 0 until n) {
            val j = (first + i) * channels + ch
            val x = precision?.get(j)
            samples[i] = window[i] * (if (x != null && x.isFinite()) x.coerceIn(-1f, 1f) else pcmData[j] / 32768f)
        }
        for (k in power.indices) {
            check()
            val hz = 40.0 * 2.0.pow(k / 12.0)
            if (hz < sampleRate.toDouble() / n || hz >= sampleRate * .49) continue
            val coeff = 2 * cos(2 * PI * hz / sampleRate)
            var a = 0.0
            var b = 0.0
            for (x in samples) {
                val y = x + coeff * a - b
                b = a
                a = y
            }
            power[k] += a * a + b * b - coeff * a * b
        }
    }
    val best = power.indices.maxByOrNull { power[it] } ?: return null
    if (power[best] < 1e-9 * n * n) return null
    return (40.0 * 2.0.pow(best / 12.0)).roundToInt()
}
