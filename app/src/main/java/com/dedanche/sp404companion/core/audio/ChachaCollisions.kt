package com.dedanche.sp404companion.core.audio

import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.cos
import kotlin.math.PI

/** Time-varying Poisson collision process with three grain decay populations. */
internal class ChachaCollisions(private val rate: Double) {
    private val short = CollisionGrain(rate, 0.00022)
    private val long = CollisionGrain(rate, 0.00085)
    private val medium = CollisionGrain(rate, 0.00043)
    private var hazard = 0.0
    private var phase = 0.0
    private val phaseStep = 2.0 * PI * 7.0 / rate
    private var remaining = -1.0
    val value get() = short.value + medium.value + long.value
    var count = 0L
        private set
    fun step(hz: Double, rng: FastAudioRng) {
        val wall = cos(phase + phaseStep * 0.5)
        val intensity = (hz * (0.45 + 1.10 * wall * wall)).coerceIn(0.0, rate)
        phase += phaseStep
        if (phase >= 2.0 * PI) phase -= 2.0 * PI
        short.advance(); medium.advance(); long.advance()
        if (remaining < 0.0) remaining = -ln(rng.nextUnitDouble().coerceIn(1e-12, 1.0 - 1e-12))
        hazard += intensity / rate
        while (hazard >= remaining) {
            hazard -= remaining
            val age = if (intensity > 0.0) hazard / intensity else 0.0
            val strength = rng.nextUnitDouble()
            val amplitude = (0.25 + 1.25 * strength * strength) * if (rng.nextUnitDouble() < 0.5) -1.0 else 1.0
            val population = rng.nextUnitDouble()
            when {
                population < 0.58 -> short.add(amplitude * exp(-age / 0.00022))
                population < 0.88 -> medium.add(amplitude * 0.8 * exp(-age / 0.00043))
                else -> long.add(amplitude * 0.65 * exp(-age / 0.00085))
            }
            count++
            remaining = -ln(rng.nextUnitDouble().coerceIn(1e-12, 1.0 - 1e-12))
        }
    }

    fun step(hz: Double, random: () -> Double) {
        // Two wall-contact bursts per shake cycle, with unit mean intensity.
        val wall = cos(phase + phaseStep * 0.5)
        val intensity = (hz * (0.45 + 1.10 * wall * wall)).coerceIn(0.0, rate)
        phase += phaseStep
        if (phase >= 2.0 * PI) phase -= 2.0 * PI
        fun interval() = -ln(random().coerceIn(1e-12, 1.0 - 1e-12))
        short.advance(); medium.advance(); long.advance()
        if (remaining < 0.0) remaining = interval()
        hazard += intensity / rate
        while (hazard >= remaining) {
            hazard -= remaining
            // Exact fractional collision age at the end of this sample.
            val age = if (intensity > 0.0) hazard / intensity else 0.0
            val strength = random()
            // Many light contacts, fewer hard impacts; preserve RNG draw order.
            val amplitude = (0.25 + 1.25 * strength * strength) * if (random() < 0.5) -1.0 else 1.0
            val population = random()
            when {
                population < 0.58 -> short.add(amplitude * exp(-age / 0.00022))
                population < 0.88 -> medium.add(amplitude * 0.8 * exp(-age / 0.00043))
                else -> long.add(amplitude * 0.65 * exp(-age / 0.00085))
            }
            count++
            remaining = interval()
        }
    }
}
