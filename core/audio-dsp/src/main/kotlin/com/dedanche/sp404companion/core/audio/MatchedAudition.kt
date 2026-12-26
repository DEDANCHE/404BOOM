package com.dedanche.sp404companion.core.audio

import kotlin.math.sqrt

/** Compare the strongest 80 ms, including both channels. Attenuate only the louder side.
 * Output is temporary PCM so live sample variations cannot reveal which side is playing. */
object MatchedAudition {
    private fun energy(pad: KitPad): Double {
        val x = pad.stereoPcm ?: pad.pcm
        val width = (if (pad.stereoPcm == null) 1 else 2) * 3840
        var energy = 0L
        var peak = 0L
        for (i in x.indices) {
            val value = x[i].toLong()
            energy += value * value
            if (i >= width) {
                val last = x[i - width].toLong()
                energy -= last * last
            }
            if (energy > peak) peak = energy
        }
        return peak.toDouble() / width
    }

    private fun copy(pad: KitPad, gain: Double): KitPad {
        fun scale(x: ShortArray) = if (gain == 1.0) x else ShortArray(x.size) { (x[it] * gain).toInt().toShort() }
        return KitPad(pad.padIndex, pad.name, scale(pad.pcm), pad.muteGroup,
            stereoPcm = pad.stereoPcm?.let(::scale), preserveRenderedAudio = true)
    }

    fun prepare(a: KitPad, b: KitPad, match: Boolean): Pair<KitPad, KitPad> {
        val x = if (match) energy(a) else 0.0
        val y = if (match) energy(b) else 0.0
        val ref = minOf(x, y)
        if (ref <= 0.0) return copy(a, 1.0) to copy(b, 1.0)
        return copy(a, sqrt(ref / x)) to copy(b, sqrt(ref / y))
    }
}
