package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * TR-909 hybrid metallic voice: 18-mode bronze cluster + LFSR noise grain & stick strike
 * quantized through a linear 6-bit PCM DAC (31.25 kHz nominal clock) and analog reconstruction
 * filter ahead of the downstream VCA envelope.
 */
class Va909MetalVoice(
    voice: DrumVoice,
    ride: Boolean,
    pitch: Double,
    renderRate: Int,
    calibrated: Boolean,
    seed: Int = 0
) {
    private val hat = voice != DrumVoice.CYMBAL
    private val response = when {
        voice == DrumVoice.CLOSED_HAT -> if (calibrated) CALIBRATED_CLOSED_HAT else CLOSED_HAT
        voice == DrumVoice.OPEN_HAT -> OPEN_HAT
        ride -> if (calibrated) CALIBRATED_RIDE else RIDE
        else -> if (calibrated) CALIBRATED_CRASH else CRASH
    }
    private val cluster = response.modes
    private val referencePitch = if (hat) 360.0 else if (ride) 4200.0 else 4400.0
    private val clock = (NOMINAL_CLOCK * pitch / referencePitch).coerceIn(10_000.0, 54_000.0)
    private val clockStep = clock / renderRate
    private val increments = DoubleArray(cluster.size) { 2.0 * PI * cluster[it] / NOMINAL_CLOCK }
    private val baseSeed = when {
        hat -> 909L
        ride -> 9091L
        else -> 9092L
    }
    private val rng = FastAudioRng(if (calibrated) baseSeed else baseSeed xor (seed.toLong() * 0x9E3779B9L))
    private val phases = DoubleArray(cluster.size) { rng.nextUnitDouble() * 2.0 * PI }
    private val modeGains = DoubleArray(cluster.size) { index ->
        response.modeGain * when {
            ride -> {
                val gain = if (index < 3) 0.11 else 0.13 / (1.0 + (index - 3) * 0.04)
                if (calibrated) gain * (cluster[index] / 9000.0).coerceIn(0.35, 1.20) else gain
            }
            hat -> {
                val gain = 0.09 + index * 0.008
                if (calibrated && voice == DrumVoice.CLOSED_HAT) {
                    gain * (8500.0 / cluster[index]).coerceAtMost(1.0)
                } else gain
            }
            else -> 0.11 / (1.0 + index * 0.045)
        }
    }
    private val modeDecay = DoubleArray(cluster.size) { index ->
        val relativeLoss = if (ride && index < 3) 1.35 else 1.0 + index * 0.045
        exp(-relativeLoss / (NOMINAL_CLOCK * response.modeSeconds))
    }
    private val grainBand = ResonantSvf(response.grainHz, 0.72, NOMINAL_CLOCK.toInt())
    private val strikeBand = ResonantSvf(response.strikeHz, 0.85, NOMINAL_CLOCK.toInt())
    private val midBand = ResonantSvf(response.midHz, 0.80, NOMINAL_CLOCK.toInt())
    private val grainStep = decayStep(response.grainSeconds)
    private val strikeStep = decayStep(response.strikeSeconds)
    private val midStep = decayStep(response.midSeconds ?: if (hat) 0.35 else 0.75)
    private val bloomStep = response.bloomSeconds.takeIf { it > 0.0 }?.let(::decayStep) ?: 0.0
    private val dacFilter = ResonantSvf(when {
        hat -> 14_800.0
        ride && calibrated -> 15_500.0
        else -> 14_200.0
    }, 0.68, renderRate)
    private val subCleanHpf = ResonantSvf(response.highPassHz, 0.71, renderRate)
    private var grainEnvelope = 1.0
    private var strikeEnvelope = 1.0
    private var midEnvelope = 1.0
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
            val mid = midBand.processBandPass(noise) * response.midGain * midEnvelope
            grainEnvelope *= grainStep
            strikeEnvelope *= strikeStep
            midEnvelope *= midStep
            bloom *= bloomStep
            if (bloom < 1e-18) bloom = 0.0
            // The crash starts with a low impact before its broadband wash opens.
            val metal = (modes + grain) * (1.0 - bloom) * (1.0 - response.attackDamping * strikeEnvelope)
            val source = (metal + strike + mid).coerceIn(-1.0, 1.0)
            // Authentic linear 6-bit PCM DAC (-31..+31) ahead of the analog reconstruction filter & VCA.
            held = (source * 31.0).roundToInt() / 31.0
        }
        position += clockStep
        return subCleanHpf.processHighPass(dacFilter.process(held))
    }

    private data class MetalResponse(
        val modes: DoubleArray,
        val modeSeconds: Double,
        val grainHz: Double,
        val grainGain: Double,
        val grainSeconds: Double,
        val strikeHz: Double,
        val strikeGain: Double,
        val strikeSeconds: Double,
        val midHz: Double,
        val midGain: Double,
        val highPassHz: Double,
        val modeGain: Double = 1.0,
        val bloomSeconds: Double = 0.0,
        val midSeconds: Double? = null,
        val attackDamping: Double = 0.0
    )

    private companion object {
        const val NOMINAL_CLOCK = 31_250.0
        fun decayStep(seconds: Double) = exp(-1.0 / (NOMINAL_CLOCK * seconds))

        private val hatModes = doubleArrayOf(
            2480.0, 2910.0, 3370.0, 3890.0, 4420.0, 4980.0, 5410.0, 5975.0, 6510.0,
            7080.0, 7640.0, 8210.0, 8790.0, 9380.0, 9960.0, 10680.0, 11420.0, 12180.0
        )

        val CLOSED_HAT = MetalResponse(
            modes = hatModes, modeSeconds = 0.45, modeGain = 0.72,
            grainHz = 9200.0, grainGain = 0.76, grainSeconds = 0.35,
            strikeHz = 11200.0, strikeGain = 0.56, strikeSeconds = 0.022,
            midHz = 4800.0, midGain = 0.34, highPassHz = 2400.0
        )
        val OPEN_HAT = MetalResponse(
            modes = hatModes, modeSeconds = 1.20, modeGain = 0.74,
            grainHz = 9600.0, grainGain = 0.54, grainSeconds = 1.40,
            strikeHz = 11200.0, strikeGain = 0.54, strikeSeconds = 0.036,
            midHz = 4800.0, midGain = 0.36, highPassHz = 1800.0, bloomSeconds = 0.0004
        )
        val CRASH = MetalResponse(
            modes = doubleArrayOf(
                1580.0, 1940.0, 2320.0, 2740.0, 3190.0, 3690.0, 4120.0, 4595.0, 5140.0,
                5680.0, 6240.0, 6820.0, 7450.0, 8110.0, 8860.0, 9680.0, 10650.0, 11850.0
            ),
            modeSeconds = 3.80, modeGain = 0.56,
            grainHz = 7800.0, grainGain = 0.72, grainSeconds = 1.95,
            strikeHz = 9600.0, strikeGain = 0.54, strikeSeconds = 0.060,
            midHz = 2800.0, midGain = 0.40, highPassHz = 850.0, bloomSeconds = 0.0022
        )
        val RIDE = MetalResponse(
            modes = doubleArrayOf(
                1820.0, 2260.0, 2680.0, 3420.0, 4210.0, 4890.0, 5620.0, 6340.0, 7041.0,
                7580.0, 8120.0, 8680.0, 9240.0, 9820.0, 10430.0, 11060.0, 11740.0, 12450.0
            ),
            modeSeconds = 2.80, modeGain = 0.78,
            grainHz = 8800.0, grainGain = 0.42, grainSeconds = 1.25,
            strikeHz = 7200.0, strikeGain = 0.28, strikeSeconds = 0.028,
            midHz = 3400.0, midGain = 0.30, highPassHz = 1400.0
        )

        val CALIBRATED_CLOSED_HAT = CLOSED_HAT.copy(
            grainHz = 7500.0, strikeHz = 8600.0, strikeGain = 0.45, midHz = 5100.0
        )
        val CALIBRATED_RIDE = RIDE.copy(
            modes = doubleArrayOf(
                1524.0, 4283.0, 4838.0, 6350.0, 6646.0, 7062.0, 7638.0, 7989.0, 8558.0,
                9040.0, 9694.0, 10418.0, 10918.0, 11606.0, 11952.0, 12487.0, 12609.0, 13470.0
            ),
            grainHz = 10400.0, grainGain = 0.72,
            strikeHz = 10750.0, strikeGain = 0.58, midHz = 7800.0
        )
        val CALIBRATED_CRASH = CRASH.copy(
            grainHz = 6800.0, strikeHz = 2400.0, strikeGain = 0.23, strikeSeconds = 0.031,
            midHz = 710.0, midGain = 1.64, highPassHz = 380.0, midSeconds = 0.023, bloomSeconds = 0.004,
            attackDamping = 0.70
        )
    }
}

/** Clocked shift-register noise for the TR-909 analog voice models. */
class Va909Noise(seed: Int, renderRate: Int) {
    private var state = if (seed != 0) seed.toUInt() else 1u
    private val step = 56000.0 / renderRate
    private var clock = 1.0
    private val smoothAlpha = if (renderRate > 96000) {
        val g = kotlin.math.tan(PI * 20000.0 / renderRate)
        g / (1.0 + g)
    } else 1.0
    private var smoothState = 0.0

    fun process(): Double {
        while (clock >= 1.0) {
            clock -= 1.0
            val feedback = if ((state and 1u) != 0u) 0x80200003u else 0u
            state = (state shr 1) xor feedback
        }
        clock += step
        val raw = if ((state and 1u) == 0u) -1.0 else 1.0
        if (smoothAlpha >= 1.0) return raw
        smoothState += smoothAlpha * (raw - smoothState)
        return smoothState
    }
}
