package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/** Independent linear modal bank. T60 is amplitude decay to -60 dB. */
internal class ModalIdiophoneCore(sampleRate: Int, modes: List<Mode>) {
    data class Mode(val hz: Double, val t60: Double, val gain: Double)
    init { require(sampleRate in 8000..192000) }

    private val a: DoubleArray
    private val b: DoubleArray
    private val gain: DoubleArray
    private val y1: DoubleArray
    private val y2: DoubleArray
    private val count: Int
    private var silent = true

    init {
        val active = modes.mapNotNull { m ->
            require(m.hz.isFinite() && m.hz > 0 && m.t60.isFinite() && m.t60 > 0 && m.gain.isFinite())
            if (m.hz >= sampleRate * 0.45 || abs(m.gain) <= 1e-12) null else m
        }
        count = active.size
        a = DoubleArray(count)
        b = DoubleArray(count)
        gain = DoubleArray(count)
        y1 = DoubleArray(count)
        y2 = DoubleArray(count)
        for (i in 0 until count) {
            val m = active[i]
            val w = 2 * PI * m.hz / sampleRate
            val r = exp(-ln(1000.0) / (sampleRate * m.t60))
            // Normalize impulse response peak envelope independently of sample rate.
            a[i] = 2 * r * cos(w)
            b[i] = -r * r
            gain[i] = m.gain * sin(w)
        }
    }

    fun step(excitation: Double): Double {
        if (excitation != 0.0) silent = false
        if (silent || count == 0) return 0.0
        var sum = 0.0
        var maxAbs = 0.0
        for (i in 0 until count) {
            val y = a[i] * y1[i] + b[i] * y2[i] + gain[i] * excitation
            y2[i] = y1[i]
            y1[i] = y
            sum += y
            val ay = abs(y)
            if (ay > maxAbs) maxAbs = ay
        }
        if (excitation == 0.0 && maxAbs < 1e-12) {
            y1.fill(0.0)
            y2.fill(0.0)
            silent = true
        }
        return sum
    }
}
