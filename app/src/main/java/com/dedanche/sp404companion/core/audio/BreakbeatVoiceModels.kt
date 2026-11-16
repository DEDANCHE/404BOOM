package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

/** Small, seeded mode banks for BRK only; no state is shared between pad renders. */
internal object BreakbeatVoiceModels {
    fun body(p: BreakbeatPatch, rate: Int, velocity: Double, rng: FastAudioRng): BreakbeatModes? {
        val ratios: DoubleArray
        val weights: DoubleArray
        val damping: DoubleArray
        when (p.voice) {
            DrumVoice.KICK -> {
                ratios = doubleArrayOf(1.0, 1.58, 2.30, 3.1)
                weights = doubleArrayOf(.95, .12, .06, .025)
                damping = doubleArrayOf(1.0, .42, .20, .12)
            }
            DrumVoice.SNARE -> {
                ratios = doubleArrayOf(1.0, 1.52, 2.14, 2.75, 3.9, 5.1)
                weights = doubleArrayOf(.65, .26, .15, .09, .045, .02)
                damping = doubleArrayOf(1.0, .72, .38, .22, .14, .10)
            }
            DrumVoice.TOM -> {
                ratios = when (p.tomProfile) {
                    BreakbeatTomProfile.FLOOR -> doubleArrayOf(1.0, 1.38, 1.97, 2.47, 3.13, 3.83)
                    BreakbeatTomProfile.RACK -> doubleArrayOf(1.0, 1.50, 2.14, 2.81, 3.63, 4.2)
                    BreakbeatTomProfile.TIMBALE -> doubleArrayOf(1.0, 1.48, 2.04, 2.71, 3.44, 4.22)
                }
                weights = when (p.tomProfile) {
                    BreakbeatTomProfile.FLOOR -> doubleArrayOf(.90, .24, .12, .06, .025, .012)
                    BreakbeatTomProfile.RACK -> doubleArrayOf(.78, .32, .18, .10, .055, .025)
                    BreakbeatTomProfile.TIMBALE -> doubleArrayOf(.54, .48, .32, .21, .13, .07)
                }
                damping = doubleArrayOf(1.0, .74, .44, .28, .18, .12)
            }
            DrumVoice.RIMSHOT -> {
                ratios = if (p.rimProfile == BreakbeatRimProfile.CROSS_STICK) {
                    doubleArrayOf(1.0, 2.756, 5.404, 8.93)
                } else doubleArrayOf(1.0, 2.18, 3.4, 4.6)
                weights = doubleArrayOf(.70, .40, .16, .07)
                damping = doubleArrayOf(.65, .35, .18, .10)
            }
            DrumVoice.COWBELL -> {
                ratios = doubleArrayOf(1.0, 1.4815, 2.09, 3.32)
                weights = doubleArrayOf(.68, .60, .25, .11)
                damping = doubleArrayOf(1.0, .82, .46, .27)
            }
            DrumVoice.PERC -> {
                // Defined as a struck wood block, rather than an implicit TOM alias.
                ratios = doubleArrayOf(1.0, 2.756, 5.404, 8.93)
                weights = doubleArrayOf(.85, .30, .12, .045)
                damping = doubleArrayOf(.65, .30, .16, .09)
            }
            DrumVoice.CYMBAL -> {
                ratios = doubleArrayOf(3.11, 4.73, 6.39, 8.77, 11.21, 14.32, 17.13, 19.41)
                weights = when (p.cymbalProfile) {
                    BreakbeatCymbalProfile.BELL -> doubleArrayOf(.32, .22, .15, .11, .08, .055, .035, .02)
                    BreakbeatCymbalProfile.BOW -> doubleArrayOf(.19, .22, .21, .17, .13, .09, .055, .03)
                    BreakbeatCymbalProfile.EDGE -> doubleArrayOf(.11, .16, .21, .23, .21, .16, .11, .07)
                }
                damping = doubleArrayOf(1.0, .93, .82, .70, .56, .44, .34, .25)
            }
            else -> return null
        }
        return BreakbeatModes(p.carrierHz.toDouble(), ratios, weights, damping,
            p.decayMs / 1000.0, velocity, p.strikePosition.toDouble(), rate, rng)
    }
}

internal class BreakbeatModes(
    fundamental: Double,
    ratios: DoubleArray,
    weights: DoubleArray,
    damping: DoubleArray,
    decaySeconds: Double,
    velocity: Double,
    strikePosition: Double,
    private val rate: Int,
    rng: FastAudioRng
) {
    private val frequencies = DoubleArray(ratios.size) { fundamental * ratios[it] }
    private val phases = DoubleArray(ratios.size) { if (it == 0) 0.0 else rng.nextUnitDouble() }
    private val amplitudes = DoubleArray(ratios.size) {
        val contact = if (it == 0) 1.0 else .35 + .65 * abs(cos(PI * strikePosition * (it + 1)))
        weights[it] * contact * (.55 + .45 * velocity).pow(it * .35) * (.65 + .35 * velocity)
    }
    private val envelopes = DoubleArray(ratios.size) { 1.0 }
    private val poles = DoubleArray(ratios.size) {
        exp(-1.0 / ((decaySeconds * damping[it]).coerceAtLeast(.003) * rate))
    }

    fun step(pitchRatio: Double = 1.0): Double {
        var sum = 0.0
        for (i in phases.indices) {
            // There are no later re-excitations: a sub-quantization mode can stay asleep.
            if (envelopes[i] * abs(amplitudes[i]) < 1e-8) continue
            val rawFrequency = frequencies[i] * pitchRatio
            val attenuation = ((22000.0 - rawFrequency) / 2500.0).coerceIn(0.0, 1.0)
            if (attenuation > 0.0) {
                phases[i] += rawFrequency / rate
                if (phases[i] >= 1.0) phases[i] -= floor(phases[i])
                sum += SynthAudioCommon.fastSinNorm(phases[i]) * amplitudes[i] * envelopes[i] * attenuation
            }
            envelopes[i] *= poles[i]
        }
        return sum
    }
}

/** Four early reflections with a millisecond allpass diffuser, allocated only for a wet pad. */
internal class BreakbeatRoom(tone: BreakbeatRoomTone, private val rate: Int) {
    private val scale = when (tone) {
        BreakbeatRoomTone.STUDIO_TIGHT -> .55
        BreakbeatRoomTone.SOUL_70S_ROOM -> 1.0
        BreakbeatRoomTone.DUB_CHAMBER -> 1.45
        BreakbeatRoomTone.CONCRETE_GARAGE -> 1.85
    }
    private val taps = doubleArrayOf(.0095, .0173, .0261, .0358).map { (it * scale * rate).roundToInt() }.toIntArray()
    private val buffer = DoubleArray(taps.max() + 1)
    private var write = 0
    private val diffuser = DoubleArray((.0023 * scale * rate).roundToInt().coerceAtLeast(32))
    private var diffuseWrite = 0
    private val lpAlpha = 1.0 - exp(-2.0 * PI * (if (tone == BreakbeatRoomTone.CONCRETE_GARAGE) 5200.0 else 3100.0) / rate)
    private val hpPole = exp(-2.0 * PI * 55.0 / rate)
    private var lowPass = 0.0
    private var hpInput = 0.0
    private var highPass = 0.0
    val quietHoldSeconds: Double = (taps.max() + diffuser.size) * 2.0 / rate
    val tailSeconds: Double = (taps.max() + diffuser.size) * 10.0 / rate + .03

    fun process(input: Double): Double {
        var reflected = 0.0
        for (i in taps.indices) {
            var read = write - taps[i]
            if (read < 0) read += buffer.size
            reflected += buffer[read] * (.45 - .08 * i)
        }
        val diffused = diffuser[diffuseWrite] - .45 * reflected
        diffuser[diffuseWrite] = reflected + .45 * diffused
        if (++diffuseWrite == diffuser.size) diffuseWrite = 0
        lowPass += lpAlpha * (diffused - lowPass)
        highPass = hpPole * (highPass + lowPass - hpInput)
        hpInput = lowPass
        buffer[write] = input + highPass * .28
        if (++write == buffer.size) write = 0
        return highPass
    }
}
