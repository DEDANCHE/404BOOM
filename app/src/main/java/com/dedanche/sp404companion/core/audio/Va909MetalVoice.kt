package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The strike, inharmonic modes, noise tail and low resonance feed a clocked,
 * low-resolution DAC. The voice's amplitude envelope is applied downstream
 * at the render rate.
 */
internal class Va909MetalVoice(
    voice: DrumVoice,
    ride: Boolean,
    pitch: Double,
    renderRate: Int
) {
    private val hat = voice != DrumVoice.CYMBAL
    private val response = when {
        voice == DrumVoice.CLOSED_HAT -> CLOSED_HAT
        voice == DrumVoice.OPEN_HAT -> OPEN_HAT
        ride -> RIDE
        else -> CRASH
    }
    private val cluster = response.modes
    private val referencePitch = if (hat) 360.0 else if (ride) 4200.0 else 4400.0
    private val clock = (30000.0 * pitch / referencePitch).coerceIn(17000.0, 42000.0)
    private val clockStep = clock / renderRate
    private val increments = DoubleArray(cluster.size) { 2.0 * PI * cluster[it] / 30000.0 }
    private val rng = FastAudioRng(when {
        hat -> 909L
        ride -> 9091L
        else -> 9092L
    })
    private val phases = DoubleArray(cluster.size) { rng.nextUnitDouble() * 2.0 * PI }
    private val modeGains = DoubleArray(cluster.size) { index ->
        response.modeGain * when {
            ride -> if (index < 2) 0.085 else 0.16 / (1.0 + (index - 2) * 0.06)
            hat -> 0.14 + index * 0.012
            else -> 0.14 / (1.0 + index * 0.06)
        }
    }
    private val modeDecay = DoubleArray(cluster.size) { index ->
        val relativeLoss = if (ride && index < 2) 1.6 else 1.0 + index * 0.08
        exp(-relativeLoss / (30000.0 * response.modeSeconds))
    }
    private val grainBand = ResonantSvf(response.grainHz, 0.72, 30000)
    private val strikeBand = ResonantSvf(response.strikeHz, 0.85, 30000)
    private val bodyBand = if (response.bodyGain > 0.0) ResonantSvf(320.0, 0.68, 30000) else null
    private val grainStep = decayStep(response.grainSeconds)
    private val strikeStep = decayStep(response.strikeSeconds)
    private val bodyStep = decayStep(if (hat) 0.054 else 0.32)
    private val bloomStep = response.bloomSeconds.takeIf { it > 0.0 }?.let(::decayStep) ?: 0.0
    private val dacFilter = ResonantSvf(if (hat) 16800.0 else 15800.0, 0.68, renderRate)
    private val subCleanHpf = ResonantSvf(response.highPassHz, 0.71, renderRate)
    private var grainEnvelope = 1.0
    private var strikeEnvelope = 1.0
    private var bodyEnvelope = 1.0
    private var bloom = if (bloomStep > 0.0) 1.0 else 0.0
    private var position = 1.0
    private var held = 0.0

    fun process(): Double {
        if (position >= 1.0) {
            position -= 1.0
            var modes = 0.0
            for (i in phases.indices) {
                modes += SynthAudioCommon.fastSinRad(phases[i]) * modeGains[i]
                modeGains[i] *= modeDecay[i]
                phases[i] += increments[i]
                if (phases[i] >= 2.0 * PI) phases[i] -= 2.0 * PI
            }
            val noise = rng.nextSignedDouble()
            val grain = grainBand.processBandPass(noise) * response.grainGain * grainEnvelope
            val strike = strikeBand.processBandPass(noise) * response.strikeGain * strikeEnvelope
            val body = (bodyBand?.processBandPass(noise) ?: 0.0) * response.bodyGain * bodyEnvelope
            grainEnvelope *= grainStep
            strikeEnvelope *= strikeStep
            bodyEnvelope *= bodyStep
            bloom *= bloomStep
            val source = ((modes + grain) * (1.0 - bloom) + strike + body).coerceIn(-1.0, 1.0)
            // Approximate the compressed digital source and its analog expansion.
            val encoded = sqrt(abs(source)) * if (source >= 0.0) 1.0 else -1.0
            val quantized = (encoded * 31.0).roundToInt() / 31.0
            held = quantized * abs(quantized)
        }
        position += clockStep
        return subCleanHpf.processHighPass(dacFilter.process(held))
    }

    private class MetalResponse(
        val modes: DoubleArray,
        val modeSeconds: Double,
        val grainHz: Double,
        val grainGain: Double,
        val grainSeconds: Double,
        val strikeHz: Double,
        val strikeGain: Double,
        val strikeSeconds: Double,
        val highPassHz: Double,
        val modeGain: Double = 1.0,
        val bodyGain: Double = 0.0,
        val bloomSeconds: Double = 0.0
    )

    private companion object {
        fun decayStep(seconds: Double) = exp(-1.0 / (30000.0 * seconds))

        private val hatModes = doubleArrayOf(5071.0, 5857.0, 5975.0, 6891.0, 7950.0, 8520.0, 9870.0, 11910.0)

        val CLOSED_HAT = MetalResponse(
            modes = hatModes, modeSeconds = 0.065,
            grainHz = 9800.0, grainGain = 0.84, grainSeconds = 0.22,
            strikeHz = 11400.0, strikeGain = 0.52, strikeSeconds = 0.022,
            highPassHz = 2600.0, bodyGain = 0.45
        )
        val OPEN_HAT = MetalResponse(
            modes = hatModes, modeSeconds = 0.28, modeGain = 0.70,
            grainHz = 10600.0, grainGain = 0.42, grainSeconds = 0.50,
            strikeHz = 11400.0, strikeGain = 0.52, strikeSeconds = 0.04,
            highPassHz = 1800.0, bodyGain = 0.45, bloomSeconds = 0.0004
        )
        val CRASH = MetalResponse(
            modes = doubleArrayOf(3230.0, 3690.0, 3941.0, 4595.0, 5620.0, 6680.0, 7840.0, 9120.0, 10650.0),
            modeSeconds = 3.30, modeGain = 0.50,
            grainHz = 8000.0, grainGain = 0.72, grainSeconds = 1.65,
            strikeHz = 9600.0, strikeGain = 0.52, strikeSeconds = 0.065,
            highPassHz = 800.0, bodyGain = 0.28, bloomSeconds = 0.0025
        )
        val RIDE = MetalResponse(
            modes = doubleArrayOf(4202.0, 4258.0, 7041.0, 7965.0, 8560.0, 9540.0, 10430.0, 10910.0, 12210.0),
            modeSeconds = 1.55,
            grainHz = 8950.0, grainGain = 0.36, grainSeconds = 0.95,
            strikeHz = 7200.0, strikeGain = 0.24, strikeSeconds = 0.027,
            highPassHz = 1800.0
        )
    }
}

/** Clocked shift-register noise for the TR-909 analog voice models. */
internal class Va909Noise(seed: Int, renderRate: Int) {
    private var state = if (seed != 0) seed.toUInt() else 1u
    private val step = 56000.0 / renderRate
    private var clock = 1.0

    fun process(): Double {
        if (clock >= 1.0) {
            clock -= 1.0
            val feedback = if ((state and 1u) != 0u) 0x80200003u else 0u
            state = (state shr 1) xor feedback
        }
        clock += step
        return if ((state and 1u) == 0u) -1.0 else 1.0
    }
}
