package com.dedanche.sp404companion.core.audio

import kotlin.math.exp

/** Linear superposition of exponentially decaying signed collision impulses. */
internal class CollisionGrain(rate: Double, tau: Double) {
    private val decay = exp(-1.0 / (rate * tau))
    var value = 0.0
        private set
    fun add(amplitude: Double) { value += amplitude }
    fun advance() { value *= decay }
}
