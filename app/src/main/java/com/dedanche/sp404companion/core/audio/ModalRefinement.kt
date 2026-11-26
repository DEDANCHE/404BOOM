package com.dedanche.sp404companion.core.audio

import kotlin.math.pow

internal object ModalRefinement {
    // Preserve the 48 kHz / 2x reference damping time constant.
    fun poleAtRate(pole: Double, rate: Int): Double {
        require(rate > 0 && pole in 0.0..1.0)
        return pole.pow(96000.0 / rate)
    }
    fun relativeGuard(parentGain: Double, baseGain: Double, detunedGuard: Double): Double {
        if (parentGain <= 0.0 || baseGain <= 0.0) return 0.0
        return (detunedGuard * baseGain / parentGain).coerceIn(0.0, 1.0)
    }
    // Preserve the 48 kHz reference bandwidth; scale with output rate, not oversampling.
    fun modeGuard(hz: Double, outputRate: Int = 48000): Double {
        require(outputRate > 0)
        val scale = outputRate / 48000.0
        val x = ((18500.0 * scale - hz) / (2500.0 * scale)).coerceIn(0.0, 1.0)
        return x * x * (3.0 - 2.0 * x)
    }
}
