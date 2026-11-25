package com.dedanche.sp404companion.core.audio

import kotlin.math.pow

internal object ModalRefinement {
    // Preserve the 48 kHz / 2x reference damping time constant.
    fun poleAtRate(pole: Double, rate: Int): Double {
        require(rate > 0 && pole in 0.0..1.0)
        return pole.pow(96000.0 / rate)
    }
    // Preserve the original acoustic bandwidth, with a C1 transition.
    fun modeGuard(hz: Double): Double {
        val x = ((18500.0 - hz) / 2500.0).coerceIn(0.0, 1.0)
        return x * x * (3.0 - 2.0 * x)
    }
}
