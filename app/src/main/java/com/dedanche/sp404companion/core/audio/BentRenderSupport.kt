package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/**
 * Hardware-modeled DSP primitives for [CircuitBentSynth] ([BNT]):
 * - Texas Instruments TMS5100 / TMS5220 LPC-10 vowel formant table & dispersed glottal chirp
 * - Forrest Mims 556 Dual-Timer Atari Punk Console (Astable -> Monostable subharmonic divider)
 * - RAM/ROM data-bus pin-short bit corruption & voltage-starved CMOS rail saturation
 */
internal object BentLpcVowelTable {
    // 8 canonical LPC-10 vowel/rhotic formant triplets (F1, F2, F3 in Hz at nominal 1150 Hz center):
    // /AA/ (father), /AE/ (cat), /EH/ (bed), /IY/ (beet), /IH/ (bit), /OW/ (boat), /UW/ (boot), /ER/ (bird)
    private val F1_HZ = doubleArrayOf(730.0, 660.0, 530.0, 270.0, 390.0, 570.0, 300.0, 490.0)
    private val F2_HZ = doubleArrayOf(1090.0, 1720.0, 1840.0, 2290.0, 1990.0, 840.0, 870.0, 1350.0)
    private val F3_HZ = doubleArrayOf(2440.0, 2410.0, 2480.0, 3010.0, 2550.0, 2410.0, 2240.0, 1690.0)

    const val VOWEL_COUNT = 8

    fun f1(index: Int, formantScale: Double): Double =
        (F1_HZ[index and 7] * formantScale).coerceIn(220.0, 3800.0)

    fun f2(index: Int, formantScale: Double): Double =
        (F2_HZ[index and 7] * formantScale).coerceIn(520.0, 6600.0)

    fun f3(index: Int, formantScale: Double): Double =
        (F3_HZ[index and 7] * formantScale).coerceIn(1100.0, 8400.0)
}

/**
 * TI TMS5100 LPC-10 dispersed glottal chirp excitation:
 * Combines a band-limited sawtooth and PolyBLEP glottal pulse with phase-dispersed 2nd, 3rd,
 * and 4th vocal-cord harmonics so all three LPC formant resonators ring richly.
 */
internal fun bentGlottalChirp(
    phase: Double,
    dt: Double,
    sqPulse: Double
): Double {
    val saw = (2.0 * phase - 1.0) - SynthAudioCommon.polyBlep(phase, dt)
    val h2 = SynthAudioCommon.fastSinNorm(phase * 2.0 + 0.13)
    val h3 = SynthAudioCommon.fastSinNorm(phase * 3.0 + 0.31)
    val h4 = SynthAudioCommon.fastSinNorm(phase * 4.0 + 0.57)
    return saw * 0.48 + sqPulse * 0.24 + h2 * 0.15 + h3 * 0.09 + h4 * 0.04
}

/**
 * Forrest Mims 556 Dual-Timer Atari Punk Console (APC) core:
 * Timer 1 runs as an astable oscillator at [dtA], triggering Timer 2 (monostable one-shot)
 * on each falling edge whenever Timer 2 is not already in an active charge cycle.
 * When Timer 2's monostable pulse width exceeds Timer 1's period, it naturally locks into
 * integer subharmonic division (1/1, 1/2, 1/3, 1/4...) with dynamic pulse width and
 * parasitic capacitor feedback squeal.
 */
internal class BentApc556Core {
    private var astablePhase = 0.0
    private var monoRemaining = 0.0
    private var monoOut = -1.0
    private var feedbackState = 0.0
    private var meanTracker = 0.0

    fun step(
        dtA: Double,
        modSin: Double,
        capEnvelope: Double,
        dutyCycle: Double,
        bendIntensity: Double
    ): Double {
        // Parasitic capacitor feedback pulls Timer 1 frequency slightly
        val effDtA = (dtA * (1.0 + 0.14 * bendIntensity * feedbackState)).coerceIn(1e-5, 0.42)
        astablePhase += effDtA
        val triggered = if (astablePhase >= 1.0) {
            astablePhase -= floor(astablePhase)
            true
        } else {
            false
        }

        // Monostable hold ratio in units of Timer 1 period (crosses 1..4 integer division thresholds)
        val holdRatio = (0.35 + dutyCycle * 1.35) * (
            1.0 + bendIntensity * (1.55 * capEnvelope + 0.48 * modSin)
            )
        val monoDecayStep = effDtA / holdRatio.coerceIn(0.18, 4.4)

        if (triggered && monoRemaining <= 0.0) {
            monoRemaining = 1.0
        }

        val edgeWidth = monoDecayStep.coerceIn(1e-4, 0.25)
        val rawMono = if (monoRemaining > 0.0) {
            val fallSmooth = if (monoRemaining < edgeWidth) (monoRemaining / edgeWidth) else 1.0
            monoRemaining = (monoRemaining - monoDecayStep).coerceAtLeast(0.0)
            -1.0 + 2.0 * fallSmooth
        } else {
            -1.0
        }
        monoOut += 0.45 * (rawMono - monoOut)

        // Blend 556 monostable stepped subharmonic pulse with astable carrier & feedback FM squeal
        val astablePulse = fxPulse(astablePhase, effDtA, dutyCycle.coerceIn(0.12, 0.88))
        val squealFm = SynthAudioCommon.fastSinNorm(
            astablePhase + (0.22 * bendIntensity) * (modSin + 0.45 * monoOut)
        )
        val combined = monoOut * 0.56 + astablePulse * 0.26 + squealFm * 0.28
        feedbackState = combined
        meanTracker += 0.004 * (combined - meanTracker)
        return (combined - meanTracker).coerceIn(-1.25, 1.25)
    }
}

/**
 * Simulates RAM/ROM data-bus pin shorting (e.g. D2 shorted to D5 or D3 XOR-folded into D6)
 * on an 8-bit internal waveform word during circuit-bent glitch states.
 */
internal fun bentDataBusCorrupt(sample: Double, amount: Double, pinMask: Int): Double {
    if (amount <= 0.001) return sample
    val clamped = sample.coerceIn(-1.0, 1.0)
    val word = ((clamped * 0.5 + 0.5) * 255.0).roundToInt().coerceIn(0, 255)
    val bitA = (word shr 2) and 1
    val bitB = (word shr 5) and 1
    val shortedBit = bitA or bitB
    var corrupted = (word and 0xDB.inv()) or (shortedBit shl 2) or (shortedBit shl 5)
    corrupted = corrupted xor (pinMask and 0x18)
    val glitched = (corrupted / 127.5) - 1.0
    return sample + (glitched - sample) * amount.coerceIn(0.0, 0.48)
}

/**
 * Voltage-starved CMOS 4069 / 40106 inverter rail clipping:
 * As the 9V battery rail sags under load, the positive Vdd headroom compresses earlier than
 * the substrate ground rail while threshold shift introduces subtle even-harmonic asymmetry.
 */
internal fun bentStarvedCmosClip(sample: Double, clockStarve: Double, dynamicSag: Double): Double {
    val starve = (clockStarve * (0.55 + 0.45 * dynamicSag)).coerceIn(0.0, 1.0)
    if (starve <= 0.02) return sample
    val posRail = (1.0 - 0.34 * starve).coerceIn(0.58, 1.0)
    val negRail = (1.0 - 0.16 * starve).coerceIn(0.75, 1.0)
    val gain = 1.0 + 0.55 * starve
    val x = sample * gain
    val clipped = if (x >= 0.0) {
        posRail * tanh(x / posRail)
    } else {
        -negRail * tanh(-x / negRail)
    }
    // Compensate static DC offset from rail asymmetry
    val biasComp = 0.045 * starve * (posRail - negRail)
    return (clipped - biasComp) / (1.0 + 0.18 * starve)
}
