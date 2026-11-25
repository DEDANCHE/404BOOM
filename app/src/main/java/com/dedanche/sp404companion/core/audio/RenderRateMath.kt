package com.dedanche.sp404companion.core.audio

import kotlin.math.atan
import kotlin.math.pow
import kotlin.math.tan

/** Preserve an existing one-pole decay time when its processing rate increases. */
internal fun poleAtRenderRate(referencePole: Double, oversample: Int): Double {
    require(oversample >= 1 && referencePole.isFinite() && referencePole in 0.0..1.0)
    return referencePole.pow(1.0 / oversample)
}

/** Preserve the -90 degree frequency of y[n] = -a*x[n] + x[n-1] + a*y[n-1]. */
internal fun allPassAtRenderRate(reference: Double, oversample: Int): Double {
    require(oversample >= 1 && reference.isFinite() && reference > -1.0 && reference < 1.0)
    if (oversample == 1) return reference
    val warpedFrequency = tan(atan((1.0 - reference) / (1.0 + reference)) / oversample)
    return (1.0 - warpedFrequency) / (1.0 + warpedFrequency)
}

/** Preserve the time constant of a one-pole smoother at a higher processing rate. */
internal fun smoothingAtRenderRate(alpha: Double, rateScale: Int): Double =
    1.0 - poleAtRenderRate(1.0 - alpha, rateScale)
