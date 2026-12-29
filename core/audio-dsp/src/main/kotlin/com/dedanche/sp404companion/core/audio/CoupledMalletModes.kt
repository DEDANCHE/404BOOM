package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Reciprocal bar and air-column resonances with independent losses. */
class CoupledMalletModes(
    sampleRate: Int,
    barHz: Double,
    barT60: Double,
    tubeHz: Double,
    tubeT60: Double,
    couplingHz: Double
) {
    private val barMode = Resonance(sampleRate, barHz, barT60)
    private val tubeMode = Resonance(sampleRate, tubeHz, tubeT60)
    private val halfKick = 0.5 * (2.0 * PI) * (2.0 * PI) * sqrt(barHz * tubeHz) * couplingHz / sampleRate
    private val intoBar = halfKick / barMode.frequency
    private val intoTube = halfKick / tubeMode.frequency

    val bar: Double get() = barMode.displacement
    val tube: Double get() = tubeMode.displacement

    fun step(force: Double) {
        // Half coupling kicks around the exact damped free step keep the feedback stable.
        barMode.velocity += force + intoBar * tube
        tubeMode.velocity += intoTube * bar
        barMode.advance()
        tubeMode.advance()
        barMode.velocity += intoBar * tube
        tubeMode.velocity += intoTube * bar
    }

    private class Resonance(sampleRate: Int, hz: Double, t60: Double) {
        private val omega = 2.0 * PI * hz
        private val damping = minOf(ln(1000.0) / t60.coerceAtLeast(1e-4), omega * 0.995)
        val frequency = sqrt(omega * omega - damping * damping)
        private val radius = exp(-damping / sampleRate)
        private val cosine = radius * cos(frequency / sampleRate)
        private val sine = radius * sin(frequency / sampleRate)
        private val tilt = damping / frequency
        private val xx = cosine + tilt * sine
        private val vv = cosine - tilt * sine
        private val vx = -(1.0 + tilt * tilt) * sine
        var displacement = 0.0
            private set
        var velocity = 0.0

        fun advance() {
            val old = displacement
            displacement = xx * old + sine * velocity
            velocity = vx * old + vv * velocity
        }
    }
}

/** Fractionally integrated, unit-area contact force, shared by the wood and metal bars. */
fun malletContactForce(duration: Double, sampleRate: Int): DoubleArray {
    val width = duration * sampleRate
    fun cumulative(tick: Int): Double {
        val t = (tick / width).coerceIn(0.0, 1.0)
        return t - sin(2.0 * PI * t) / (2.0 * PI)
    }
    return DoubleArray(ceil(width).toInt()) { cumulative(it + 1) - cumulative(it) }
}

fun malletTubeT60(hz: Double, q: Double): Double = (ln(1000.0) * q / (PI * hz)).coerceIn(0.012, 0.65)

/** Hertzian contact force with velocity-dependent duration compression (duration ∝ v^-0.20). */
fun malletHertzianContact(
    duration: Double,
    sampleRate: Int,
    velocity: Double,
    exponent: Double = 1.5
): DoubleArray {
    require(duration.isFinite() && duration > 0 && sampleRate > 0)
    val effDur = (duration * velocity.coerceIn(0.08, 1.0).pow(-0.20)).coerceIn(0.00004, 0.0065)
    val len = ceil(effDur * sampleRate).toInt().coerceAtLeast(3)
    val out = DoubleArray(len)
    var sum = 0.0
    for (k in 0 until len) {
        val u = (k + 0.5) / len
        val v = sin(PI * u).coerceAtLeast(0.0).pow(exponent)
        out[k] = v
        sum += v
    }
    if (sum > 1e-12) {
        val inv = 1.0 / sum
        for (k in out.indices) out[k] *= inv
    }
    return out
}
