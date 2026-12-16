package com.dedanche.sp404companion.core.audio

import kotlin.math.abs

/** AM6070 companding for synthesized voices. */
object OberheimEprom {
    // AM6070 chord/step magnitudes in 16-bit PCM units, with the WAV converter's rounding.
    private val piecewise = IntArray(128) { code ->
        val chord = code shr 4
        val step = code and 15
        ((((2 * step + 33) shl chord) - 33) * 4 - 1).coerceAtLeast(0)
    }

    /** Nearest AM6070 code for a DAC level in [-1, 1]; ties choose the smaller magnitude. */
    fun encode(sample: Double): Byte {
        val magnitude = minOf(abs(sample) * 32768.0, piecewise[127].toDouble())
        var hi = 1
        while (hi < 127 && piecewise[hi] < magnitude) hi++
        val lo = hi - 1
        val code = if (magnitude - piecewise[lo] <= piecewise[hi] - magnitude) lo else hi
        return (code or if (sample >= 0.0) 0x80 else 0).toByte()
    }

    fun decode(code: Byte): Float {
        val magnitude = piecewise[code.toInt() and 0x7f]
        return (if (code < 0) magnitude else -magnitude) / 32768f
    }
}
