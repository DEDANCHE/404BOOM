package com.dedanche.sp404companion.core.audio

import kotlin.math.abs

/** Compare recipes before rendering. Keep deliberate ghost/lead and open/closed pairs distinct. */
internal fun KitPad.similarHit(other: KitPad): Boolean {
    if (voice != other.voice || articulation != other.articulation) return false
    fun near(a: Float, b: Float, tolerance: Float) = abs(a - b) <= maxOf(a, b) * tolerance
    fun close(hz: Float, hz2: Float, ms: Float, ms2: Float, tone: Float, tone2: Float) =
        near(hz, hz2, .035f) && near(ms, ms2, .09f) && near(tone, tone2, .08f)
    vintageDrumPatch?.let { return it.presetId == other.vintageDrumPatch?.presetId }
    hybridPatch?.let { a ->
        val b = other.hybridPatch ?: return false
        return a.stroke == b.stroke && a.noiseMode == b.noiseMode && a.bodyMode == b.bodyMode &&
            abs(a.attackMix - b.attackMix) < .09f && abs(a.noiseMix - b.noiseMix) < .09f &&
            close(a.baseHz, b.baseHz, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    drumPatch?.let { a ->
        val b = other.drumPatch ?: return false
        return a.rhythmModel == b.rhythmModel && abs(a.noise - b.noise) < .08f &&
            close(a.pitchHz, b.pitchHz, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    fmPatch?.let { a ->
        val b = other.fmPatch ?: return false
        return a.algorithm == b.algorithm && abs(a.noiseMix - b.noiseMix) < .08f &&
            close(a.carrierHz, b.carrierHz, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    additivePatch?.let { a ->
        val b = other.additivePatch ?: return false
        return a.partialCount == b.partialCount && abs(a.noiseMix - b.noiseMix) < .08f &&
            close(a.fundamentalHz, b.fundamentalHz, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    return false
}
