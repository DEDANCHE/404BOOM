package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.*

internal fun bassCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded 808 render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded 808 render")
}

/** Immutable interpolated ratios cover the complete 72-semitone glide and transient range. */
internal object BassPitchRatio {
    private const val STEPS = 32
    private const val RANGE = 72
    private val ratios = DoubleArray(2 * RANGE * STEPS + 1) {
        2.0.pow((it.toDouble() / STEPS - RANGE) / 12.0)
    }

    fun at(semitones: Double): Double {
        val position = (semitones.coerceIn(-RANGE.toDouble(), RANGE.toDouble()) + RANGE) * STEPS
        val index = position.toInt().coerceAtMost(ratios.lastIndex - 1)
        return ratios[index] + (ratios[index + 1] - ratios[index]) * (position - index)
    }
}

/**
 * Phase-aligned fundamental morph: 0.0 = Sine, 0.5 = PolyBLEP Triangle, 1.0 = PolyBLEP Saw.
 * Shared by both the center core oscillator and the +-detuned Reese unison oscillators.
 */
internal fun bassMorphWave(phaseRad: Double, inc: Double, waveShape: Double): Double {
    if (waveShape <= 0.0) return SynthAudioCommon.fastSinRad(phaseRad)
    val pNorm = (phaseRad * (1.0 / (2.0 * PI))).let { it - floor(it) }
    val wInc = inc.coerceIn(1e-8, 0.45)
    val triWave = if (waveShape < 1.0) SynthAudioCommon.bandLimitedTriangle(pNorm, wInc) else 0.0
    return if (waveShape <= 0.5) {
        val m = waveShape * 2.0
        val sineWave = if (waveShape < 0.5) SynthAudioCommon.fastSinRad(phaseRad) else 0.0
        sineWave * (1.0 - m) + triWave * m
    } else {
        val m = (waveShape - 0.5) * 2.0
        val sawWave = (1.0 - 2.0 * pNorm) + SynthAudioCommon.polyBlep(pNorm, wInc)
        val sawGainComp = 1.0 + (PI / 2.0 - 1.0) * m
        triWave * (1.0 - m) + sawWave * m * sawGainComp
    }
}
