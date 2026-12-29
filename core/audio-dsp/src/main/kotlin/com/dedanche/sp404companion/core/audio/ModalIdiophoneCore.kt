package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/** Independent linear modal bank. T60 is amplitude decay to -60 dB. */
class ModalIdiophoneCore(sampleRate: Int, modes: List<Mode>) {
    data class Mode(val hz: Double, val t60: Double, val gain: Double)
    init { require(sampleRate in 8000..192000) }

    private val a: DoubleArray
    private val b: DoubleArray
    private val gain: DoubleArray
    private val y1: DoubleArray
    private val y2: DoubleArray
    private val count: Int
    private val expiry: IntArray
    private var running = 0
    private var quietTicks = 0

    init {
        val ordered = ArrayList<Mode>(modes.size)
        for (m in modes) {
            require(m.hz.isFinite() && m.hz > 0 && m.t60.isFinite() && m.t60 > 0 && m.gain.isFinite())
            if (m.hz < sampleRate * .45 && abs(m.gain) > 1e-12) ordered.add(m)
        }
        // Longest first so we can drop a contiguous suffix without scanning silent modes.
        ordered.sortByDescending { it.t60 }
        count = ordered.size
        expiry = IntArray(count)
        a = DoubleArray(count)
        b = DoubleArray(count)
        gain = DoubleArray(count)
        y1 = DoubleArray(count)
        y2 = DoubleArray(count)
        for (i in 0 until count) {
            val m = ordered[i]
            expiry[i] = ceil(m.t60 * sampleRate * 2.2).toInt()
            val w = 2 * PI * m.hz / sampleRate
            val r = exp(-ln(1000.0) / (sampleRate * m.t60))
            // Normalize impulse response peak envelope independently of sample rate.
            a[i] = 2 * r * cos(w)
            b[i] = -r * r
            gain[i] = m.gain * sin(w)
        }
    }

    fun step(excitation: Double): Double {
        if (excitation != 0.0) {
            quietTicks = 0
            running = count
        } else {
            if (running == 0) return 0.0
            quietTicks++
            // -132 dB after the last drive. Never truncate a zero crossing or the full pad.
            while (running > 0 && quietTicks >= expiry[running - 1]) {
                running--
                y1[running] = 0.0
                y2[running] = 0.0
            }
        }
        var sum = 0.0
        for (i in 0 until running) {
            val y = a[i] * y1[i] + b[i] * y2[i] + gain[i] * excitation
            y2[i] = y1[i]
            y1[i] = y
            sum += y
        }
        return sum
    }
}
