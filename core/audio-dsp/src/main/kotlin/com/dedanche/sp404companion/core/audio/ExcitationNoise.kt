package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * One generator per excitation, clocked at 96 kHz before the engine's anti-alias filter.
 * A 2x/4x switch must not pick a different strike. Holding each value for the extra
 * substeps preserves its area, so this path needs no sqrt(rate) gain compensation.
 */
internal class ExcitationNoise(seed: Long, rate: Int) {
    private val source = FastAudioRng(seed * -7046029254386353131L + 0x23CA91B7L)
    private val stride = rate / 96000
    private var remaining = 0
    private var held = 0.0

    init { require(rate >= 96000 && rate % 96000 == 0) }

    fun next(): Double {
        if (remaining == 0) {
            held = source.nextSignedDouble()
            remaining = stride
        }
        remaining--
        return held
    }

    companion object {
        fun forRender(seed: Long, rate: Int): ExcitationNoise? =
            if (SynthesisRenderProfile.current.dynamicExcitation) ExcitationNoise(seed, rate) else null
    }
}

/** Spectral envelope on the exciter only. The voice's own filter, level and decay stay in control. */
internal class ContactNoise private constructor(
    private val tom: Boolean, rate: Int, crossover: Double, tau: Double,
    private val sustain: Double, private val accent: Double
) {
    private val alpha = 1.0 - exp(-2.0 * PI * crossover / rate)
    private val step = exp(-1.0 / (rate * tau))
    private var envelope = 1.0
    private var low = 0.0

    fun process(input: Double): Double {
        low += alpha * (input - low)
        val bright = sustain + accent * envelope
        val body = if (tom) .66 + .66 * envelope else 1.0
        envelope *= step
        return body * low + bright * (input - low)
    }

    companion object {
        fun forVoice(voice: DrumVoice, rate: Int, pitch: Double, decay: Double): ContactNoise? {
            if (!SynthesisRenderProfile.current.dynamicExcitation) return null
            return when (voice) {
                DrumVoice.TOM -> ContactNoise(true, rate, (pitch * 9).coerceIn(850.0, 2600.0),
                    (decay * .11).coerceIn(.004, .014), .22, 1.16)
                DrumVoice.CLOSED_HAT -> ContactNoise(false, rate, 5900.0, .009, .62, .49)
                DrumVoice.OPEN_HAT -> ContactNoise(false, rate, 5600.0, (decay * .27).coerceIn(.018, .065), .53, .52)
                DrumVoice.CYMBAL -> ContactNoise(false, rate, 4900.0, (decay * .29).coerceIn(.028, .125), .48, .54)
                else -> null
            }
        }
    }
}

/** A struck bell with a close pair of beating modes and two faster, inharmonic overtones. */
internal class RideBell(seed: Int, rate: Int, pitch: Double, decay: Double, spread: Boolean = false) {
    private class Mode(frequency: Double, rate: Int, tau: Double, gain: Double) {
        private val pole = exp(-1.0 / (rate * tau))
        private var remaining = (rate * tau * 13.0).toInt().coerceAtLeast(1)
        private val angle = 2 * PI * frequency / rate
        private val a = 2.0 * pole * cos(angle)
        private val b = pole * pole
        private var previous = 0.0
        private var current = gain * pole * sin(angle)
        fun next(): Double {
            if (remaining <= 0) return 0.0
            remaining--
            val value = current
            current = a * current - b * previous
            previous = value
            return value
        }
    }

    private val variation = FastAudioRng(seed.toLong() * 7919L + 0x4B454C4CL)
    private val hz = (2120.0 + pitch.coerceIn(80.0, 8500.0) * .14) * variation.nextDouble(.93, 1.07)
    private val tau = (decay * .44).coerceIn(.034, .23)
    private val bow = Mode(hz, rate, tau, .70)
    private val twin = Mode(hz + variation.nextDouble(9.0, 24.0), rate, tau * .71, .31)
    private val bell = Mode(hz * variation.nextDouble(1.48, 1.61), rate, tau * .50, .46)
    private val edge = Mode(hz * 2.37, rate, tau * .16, .32)

    private val travelStep = exp(-1.0 / (rate * .0032))
    private var travel = if (spread) 1.0 else 0.0

    fun next(): Double {
        if (travel < 1e-5) return bow.next() + twin.next() + bell.next() + edge.next()
        val wave = travel
        travel *= travelStep
        return (bow.next() + twin.next()) * (1.0 - .28 * wave) +
            bell.next() + edge.next() * (1.0 - .52 * wave)
    }
}
