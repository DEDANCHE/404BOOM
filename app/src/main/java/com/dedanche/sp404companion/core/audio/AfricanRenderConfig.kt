package com.dedanche.sp404companion.core.audio

import kotlin.math.exp
import kotlin.math.pow

/** Explicit djembe strokes; other hand percussion keeps its existing articulation model. */
internal enum class DjembeStroke { BASS, TONE, SLAP, MUTE, FLAM }

/** AFR-specific receiver controls; ordinary renderer entry points retain their existing behavior. */
internal data class AfricanRenderConfig(
    val fundamentalHz: Float,
    val bendSemi: Float,
    val bendMs: Float,
    val bendUp: Boolean,
    val cutoffHz: Float,
    val resonanceQ: Float,
    val cavityHz: Float,
    val cavityMix: Float,
    val outputGain: Double = 1.0,
    val modeCount: Int = 12,
    val pruneSilentModes: Boolean = true,
    val djembeStroke: DjembeStroke? = null,
    val decayMs: Float? = null,
    val referenceCalibrated: Boolean = false,
    val acousticModes: AfricanAcousticModes? = null
)

/** Continuous ratio envelope: from the displaced pitch back to base, or base to destination. */
internal class AfricanPitchEnvelope(config: AfricanRenderConfig, sampleRate: Int) {
    private val displaced = 2.0.pow(config.bendSemi / 12.0)
    private val target = if (config.bendUp) displaced else 1.0
    private val pole = exp(-1.0 / (sampleRate * config.bendMs * 0.001 * 0.45))
    private var ratio = if (config.bendUp) 1.0 else displaced

    fun nextRatio(): Double {
        val result = ratio
        ratio = target + (ratio - target) * pole
        return result
    }
}
