package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/** Provisional heel contact model; not a measured skin model. */
internal object CaribbeanHeel {
    fun pressure(t: Double, decay: Double): Double {
        val duration = (decay * 0.65).coerceIn(0.025, 0.35)
        val x = (t / duration).coerceIn(0.0, 1.0)
        return sin(PI * x).pow(2)
    }
    fun damping(pressure: Double, mode: Int, rate: Double): Double =
        exp(-pressure * (8.0 + 3.0 * mode) / rate)
}
