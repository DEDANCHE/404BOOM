package com.dedanche.sp404companion.core.audio

import kotlin.math.abs

data class DecodedAudio(
    val pcmData: ShortArray,
    val channels: Int,
    val sampleRate: Int,
    val totalFrames: Int,
    val durationMs: Long,
    val peaks: FloatArray,
    val pcmFloat: FloatArray? = null
)

fun generateWaveformPeaks(pcm: ShortArray, channels: Int, targetPoints: Int): FloatArray {
    val ch = channels.coerceAtLeast(1)
    val totalFrames = pcm.size / ch
    if (totalFrames <= 0) return OfflineFloatAdmission.floats(0)
    val points = targetPoints.coerceAtMost(totalFrames).coerceAtLeast(1)
    val peaks = OfflineFloatAdmission.floats(points)

    for (p in 0 until points) {
        val startFrame = (p.toLong() * totalFrames / points).toInt()
        val endFrame = (((p + 1).toLong() * totalFrames / points).toInt()).coerceAtMost(totalFrames)
        var maxVal = 0

        for (f in startFrame until endFrame) {
            for (c in 0 until ch) {
                val s = abs(pcm[f * ch + c].toInt())
                if (s > maxVal) maxVal = s
            }
        }
        peaks[p] = (maxVal / 32768f).coerceIn(0f, 1f)
    }
    return peaks
}
