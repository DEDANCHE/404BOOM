package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

internal object ReggaeSkankLeveler {
    fun apply(
        samples: FloatArray,
        sampleRate: Int,
        patch: ReggaeSkankPatch,
        windowMs: Int = 150
    ) {
        if (samples.isEmpty()) return
        if (patch.articulation == ReggaeSkankArticulation.DOUBLE ||
            patch.articulation == ReggaeSkankArticulation.MUTED
        ) return
        val windowFrames = minOf(samples.size, (sampleRate * windowMs / 1000).coerceAtLeast(1))
        val referenceCrestDb = ReggaeSkankCalibration.curveFor(patch.style, patch.articulation)
            .crestDb
            .toDouble()
        repeat(3) {
            var sumSquares = 0.0
            var peak = 0.0
            for (index in 0 until windowFrames) {
                val value = samples[index].takeIf { it.isFinite() }?.toDouble() ?: 0.0
                sumSquares += value * value
                peak = maxOf(peak, abs(value))
            }
            val rms = kotlin.math.sqrt(sumSquares / windowFrames)
            if (peak <= 1e-8 || rms <= 1e-12) return
            val currentCrestDb = 20.0 * log10(peak / rms)
            val error = currentCrestDb - referenceCrestDb
            if (abs(error) < 0.05) return
            val exponent = (1.0 - error / 24.0).coerceIn(0.70, 1.30)
            val originalPeak = peak
            var leveledPeak = 0.0
            for (index in samples.indices) {
                val value = samples[index].takeIf { it.isFinite() }?.toDouble() ?: 0.0
                val magnitude = abs(value).pow(exponent)
                val leveled = value.sign() * magnitude
                samples[index] = leveled.toFloat()
                leveledPeak = maxOf(leveledPeak, abs(leveled))
            }
            if (leveledPeak > 1e-8) {
                val peakGain = (originalPeak / leveledPeak).toFloat()
                for (index in samples.indices) samples[index] *= peakGain
            }
        }
    }

    private fun Double.sign(): Double = when {
        this > 0.0 -> 1.0
        this < 0.0 -> -1.0
        else -> 0.0
    }
}
