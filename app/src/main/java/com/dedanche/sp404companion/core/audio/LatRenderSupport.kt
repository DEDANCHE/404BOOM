package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.*

internal fun latCancellation(callback: () -> Unit): () -> Unit = {
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded LAT render")
    callback()
    if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded LAT render")
}

internal object LatPitchRatio {
    private val ratios = DoubleArray(32 * 16 + 1) { 2.0.pow((it / 16.0 - 14.0) / 12.0) }
    fun at(semitones: Double): Double {
        val position = (semitones.coerceIn(-14.0, 18.0) + 14.0) * 16.0
        val index = position.toInt().coerceAtMost(ratios.lastIndex - 1)
        return ratios[index] + (ratios[index + 1] - ratios[index]) * (position - index)
    }
}

/**
 * Band-limited asymmetric stick-slip friction waveform for the Brazilian Cuíca.
 * Models a damp-cloth-rubbed bamboo stick pulling and snapping the goatskin head:
 * PolyBLEP sawtooth blended with a rounded membrane fundamental so it excites the
 * dual vocal-tract formants richly without aliasing.
 */
internal fun latCuicaStickSlip(phaseNorm: Double, inc: Double, grip: Double): Double {
    val w = inc.coerceIn(1e-7, 0.44)
    val saw = (1.0 - 2.0 * phaseNorm) + SynthAudioCommon.polyBlep(phaseNorm, w)
    val sine = SynthAudioCommon.fastSinUnitPhase(phaseNorm)
    val slip = saw * (0.48 + 0.34 * grip) + sine * (0.52 - 0.18 * grip)
    return FastDspMath.fastTanh(slip * (1.25 + 0.85 * grip)) * 0.82
}

/**
 * Smooth raised-cosine / Hertzian impact pulse for hand-palm air pumping,
 * felt mallet strikes (Surdo/Alfaia), and Cajón flat-palm bass thumps.
 */
internal fun latHertzianPulse(t: Double, durationSec: Double): Double {
    if (t <= 0.0 || t >= durationSec) return 0.0
    val u = t / durationSec
    val s = SynthAudioCommon.fastSinNorm(0.5 * u).coerceAtLeast(0.0)
    return s * sqrt(s)
}
