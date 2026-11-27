package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/** Independent linear modal bank. T60 is amplitude decay to -60 dB. */
internal class ModalIdiophoneCore(sampleRate: Int, modes: List<Mode>) {
    data class Mode(val hz: Double, val t60: Double, val gain: Double)
    init { require(sampleRate in 8000..192000) }
    private class State(val a: Double, val b: Double, val gain: Double) {
        var y1 = 0.0
        var y2 = 0.0
    }
    private val states = modes.mapNotNull { m ->
        require(m.hz.isFinite() && m.hz > 0 && m.t60.isFinite() && m.t60 > 0 && m.gain.isFinite())
        if (m.hz >= sampleRate * 0.45 || abs(m.gain) <= 1e-12) null else {
            val w = 2 * PI * m.hz / sampleRate
            val r = exp(-ln(1000.0) / (sampleRate * m.t60))
            // Normalize impulse response peak envelope independently of sample rate.
            State(2*r*cos(w), -r*r, m.gain*sin(w))
        }
    }.toTypedArray()
    fun step(excitation: Double): Double {
        var sum = 0.0
        for (s in states) {
            val y = s.a*s.y1 + s.b*s.y2 + s.gain*excitation
            s.y2 = s.y1
            s.y1 = y
            sum += y
        }
        return sum
    }
}
