package com.dedanche.sp404companion.core.audio

/** C1 continuous transition for moving spectral boundaries. */
internal fun smoothSpectralTransition(value: Double): Double {
    val x = value.coerceIn(0.0, 1.0)
    return x * x * (3.0 - 2.0 * x)
}

/** Output-band guard, independent of internal oversampling. */
internal fun percussionBandGain(frequency: Double, outputRate: Int): Double {
    val scale = outputRate / 48000.0
    return smoothSpectralTransition((22000.0 * scale - frequency) / (2500.0 * scale))
}
