package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.math.roundToInt

data class DecodedAudio(
    val pcmData: ShortArray,
    val channels: Int,
    val sampleRate: Int,
    val totalFrames: Int,
    val durationMs: Long,
    val peaks: FloatArray,
    val pcmFloat: FloatArray? = null,
    val sourceCuts: List<Int> = emptyList()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecodedAudio) return false
        return channels == other.channels &&
            sampleRate == other.sampleRate &&
            totalFrames == other.totalFrames &&
            durationMs == other.durationMs &&
            sourceCuts == other.sourceCuts &&
            pcmData.contentEquals(other.pcmData) &&
            peaks.contentEquals(other.peaks) &&
            ((pcmFloat == null && other.pcmFloat == null) ||
                (pcmFloat != null && other.pcmFloat != null && pcmFloat.contentEquals(other.pcmFloat)))
    }

    override fun hashCode(): Int {
        var result = pcmData.contentHashCode()
        result = 31 * result + channels
        result = 31 * result + sampleRate
        result = 31 * result + totalFrames
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + peaks.contentHashCode()
        result = 31 * result + (pcmFloat?.contentHashCode() ?: 0)
        result = 31 * result + sourceCuts.hashCode()
        return result
    }
}

fun generateWaveformPeaks(pcm: ShortArray, channels: Int, targetPoints: Int): FloatArray =
    generateWaveformPeaks(pcm, channels, targetPoints) {}

fun generateWaveformPeaks(pcm: ShortArray, channels: Int, targetPoints: Int, checkCancelled: () -> Unit): FloatArray {
    val ch = channels.coerceAtLeast(1)
    val totalFrames = pcm.size / ch
    if (totalFrames <= 0) return OfflineFloatAdmission.floats(0)
    val points = targetPoints.coerceAtMost(totalFrames).coerceAtLeast(1)
    val peaks = OfflineFloatAdmission.floats(points)

    for (p in 0 until points) {
        if ((p and 255) == 0) checkCancelled()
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

fun estimateAudioBpm(pcm: ShortArray, channels: Int, sampleRate: Int, checkCancelled: () -> Unit = {}): Float? {
    if (sampleRate <= 0 || pcm.isEmpty()) return null
    val ch = channels.coerceAtLeast(1)
    val totalFrames = pcm.size / ch
    if (totalFrames < sampleRate * 1.5) return null

    val step = (sampleRate / 200).coerceAtLeast(1)
    val actualEnvRate = sampleRate.toDouble() / step
    val envLen = totalFrames / step
    if (envLen < 200) return null
    val env = OfflineFloatAdmission.floats(envLen)
    for (i in 0 until envLen) {
        if (i % 256 == 0) checkCancelled()
        var sum = 0f
        val startF = i * step
        val endF = minOf(startF + step, totalFrames)
        for (f in startF until endF) {
            val base = f * ch
            for (c in 0 until ch) {
                sum += abs(pcm[base + c].toInt())
            }
        }
        env[i] = sum / ((endF - startF).coerceAtLeast(1) * ch)
    }

    val mean = env.average().toFloat()
    for (i in env.indices) env[i] -= mean

    val minLag = (actualEnvRate * 60.0 / 180.0).roundToInt().coerceAtLeast(1)
    val maxLag = (actualEnvRate * 60.0 / 60.0).roundToInt().coerceAtMost(envLen / 2)
    if (minLag > maxLag) return null

    var bestLag = -1
    var bestCorr = -Double.MAX_VALUE
    for (lag in minLag..maxLag) {
        checkCancelled()
        var corr = 0.0
        val n = envLen - lag
        for (i in 0 until n) {
            corr += env[i].toDouble() * env[i + lag].toDouble()
        }
        val normCorr = if (n > 0) corr / n else 0.0
        if (normCorr > bestCorr) {
            bestCorr = normCorr
            bestLag = lag
        }
    }

    if (bestLag > 0 && bestCorr > 0.0) {
        val estimated = ((actualEnvRate * 60.0) / bestLag).toFloat()
        var finalBpm = estimated
        while (finalBpm < 68f) finalBpm *= 2f
        while (finalBpm > 155f) finalBpm /= 2f
        return (kotlin.math.round(finalBpm * 10f) / 10f)
    }
    return null
}
