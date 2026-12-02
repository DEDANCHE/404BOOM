package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Synthesized replacement for the TR-909 metal sound sources. Inharmonic modes
 * and filtered noise feed a clocked, low-resolution DAC model. The envelope
 * stays at the render rate, as it was applied downstream of the clocked source.
 */
internal class Va909MetalVoice(
    voice: DrumVoice,
    ride: Boolean,
    pitch: Double,
    renderRate: Int
) {
    private val hat = voice != DrumVoice.CYMBAL
    private val cluster = when {
        hat -> HAT_MODES
        ride -> RIDE_MODES
        else -> CRASH_MODES
    }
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
        when {
            ride -> if (index < 2) 0.085 else 0.16 / (1.0 + (index - 2) * 0.06)
            hat -> 0.14 + index * 0.012
            else -> 0.14 / (1.0 + index * 0.06)
        }
    }
    private val modeDecay = DoubleArray(cluster.size) { index ->
        val lifetime = if (hat) 0.28 else if (ride) 1.55 else 1.85
        val relativeLoss = if (ride && index < 2) 1.6 else 1.0 + index * 0.08
        exp(-relativeLoss / (30000.0 * lifetime))
    }
    private val grainBand = ResonantSvf(if (hat) 9800.0 else if (ride) 8950.0 else 7200.0, 0.72, 30000)
    private val strikeBand = ResonantSvf(if (hat) 11400.0 else if (ride) 7200.0 else 8800.0, 0.85, 30000)
    private val grainGain = if (hat) 0.84 else if (ride) 0.36 else 0.72
    private val strikeGain = if (hat) 0.52 else if (ride) 0.24 else 0.52
    private val grainStep = exp(-1.0 / (30000.0 * (if (hat) 0.38 else if (ride) 0.95 else 1.65)))
    private val strikeStep = exp(-1.0 / (30000.0 * (if (hat) 0.022 else if (ride) 0.027 else 0.065)))
    private val dacFilter = ResonantSvf(if (hat) 16800.0 else 15800.0, 0.68, renderRate)
    private val subCleanHpf = ResonantSvf(if (hat) 2600.0 else 1800.0, 0.71, renderRate)
    private var grainEnvelope = 1.0
    private var strikeEnvelope = 1.0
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
            val grain = grainBand.processBandPass(noise) * grainGain * grainEnvelope
            val strike = strikeBand.processBandPass(noise) * strikeGain * strikeEnvelope
            grainEnvelope *= grainStep
            strikeEnvelope *= strikeStep
            val source = (modes + grain + strike).coerceIn(-1.0, 1.0)
            // Approximate the compressed digital source and its analog expansion.
            val encoded = sqrt(abs(source)) * if (source >= 0.0) 1.0 else -1.0
            val quantized = (encoded * 31.0).roundToInt() / 31.0
            held = quantized * abs(quantized)
        }
        position += clockStep
        return subCleanHpf.processHighPass(dacFilter.process(held))
    }

    private companion object {
        // Calibrated to real TR-909 hardware Hat/Crash/Ride modal clusters (100% sample-free)
        val HAT_MODES = doubleArrayOf(5071.0, 5857.0, 5975.0, 6891.0, 7950.0, 8520.0, 9870.0, 11910.0)
        val CRASH_MODES = doubleArrayOf(3230.0, 3690.0, 3941.0, 4595.0, 5620.0, 6680.0, 7840.0, 9120.0, 10650.0)
        val RIDE_MODES = doubleArrayOf(4202.0, 4258.0, 7041.0, 7965.0, 8560.0, 9540.0, 10430.0, 10910.0, 12210.0)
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
