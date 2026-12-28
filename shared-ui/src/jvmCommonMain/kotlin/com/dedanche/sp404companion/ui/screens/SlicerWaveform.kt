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
