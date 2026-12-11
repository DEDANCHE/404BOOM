package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.math.exp

/** Reverses the two PCM transfer curves used by the bundled Oberheim WAV conversions. */
internal object OberheimEprom {
    // AM6070 chord/step magnitudes in 16-bit PCM units, with the WAV converter's rounding.
    private val piecewise = IntArray(128) { code ->
        val chord = code shr 4
        val step = code and 15
        ((((2 * step + 33) shl chord) - 33) * 4 - 1).coerceAtLeast(0)
    }

    // Electrongate DWAV also published a logarithmic decoder for the same EPROM byte layout.
    // https://www.electrongate.com/software/dwav.c
    private val logarithmic = IntArray(128) { (32767.0 * exp(it / 23.08) / 255.0).toInt() }

    fun recover(pcm: ShortArray, checkCancelled: () -> Unit = {}): ByteArray {
        fun matches(curve: IntArray): Boolean = pcm.indices.all { i ->
            if ((i and 4095) == 0) checkCancelled()
            curve.binarySearch(abs(pcm[i].toInt())) >= 0
        }
        val curve = when {
            matches(piecewise) -> piecewise
            matches(logarithmic) -> logarithmic
            else -> error("Oberheim WAV does not match the supported 8-bit EPROM transfer curves")
        }
        return ByteArray(pcm.size) { i ->
            if ((i and 4095) == 0) checkCancelled()
            val sample = pcm[i].toInt()
            val code = curve.binarySearch(abs(sample))
            (code or if (sample >= 0) 0x80 else 0).toByte()
        }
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
