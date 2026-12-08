package com.dedanche.sp404companion.core.audio

import kotlin.math.atan
import kotlin.math.pow
import kotlin.math.tan

/** Preserve an existing one-pole decay time when its processing rate increases. */
internal fun poleAtRenderRate(referencePole: Double, oversample: Int): Double =
    poleAtRenderRate(referencePole, oversample.toDouble())

/** Preserve an existing one-pole decay time for an arbitrary sample-rate ratio. */
internal fun poleAtRenderRate(referencePole: Double, rateRatio: Double): Double {
    require(rateRatio.isFinite() && rateRatio > 0.0 && referencePole.isFinite() && referencePole in 0.0..1.0)
    return referencePole.pow(1.0 / rateRatio)
}
/** Preserve the -90 degree frequency of y[n] = -a*x[n] + x[n-1] + a*y[n-1]. */
internal fun allPassAtRenderRate(reference: Double, oversample: Int): Double {
    require(oversample >= 1 && reference.isFinite() && reference > -1.0 && reference < 1.0)
    if (oversample == 1) return reference
    val warpedFrequency = tan(atan((1.0 - reference) / (1.0 + reference)) / oversample)
    return (1.0 - warpedFrequency) / (1.0 + warpedFrequency)
}
