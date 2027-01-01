package com.dedanche.sp404companion.core.audio

import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Compare the strongest 80 ms, including both channels. Attenuate only the louder side.
 * Output is temporary PCM so live sample variations cannot reveal which side is playing. */
object MatchedAudition {
    private fun energy(pad: KitPad, sampleRate: Int, checkCancelled: () -> Unit): Double {
        val x = pad.stereoPcm ?: pad.pcm
        val channels = if (pad.stereoPcm == null) 1 else 2
        val windowFrames = (sampleRate.toLong() * 80 / 1000).coerceAtLeast(1L).toInt()
        val width = channels * windowFrames
        val frameCount = x.size / channels
        if (frameCount <= 0) return 0.0
        var energy = 0L
        var peak = 0L
        for (frame in 0 until frameCount) {
            if ((frame and 4095) == 0) checkCancelled()
            val base = frame * channels
            for (c in 0 until channels) {
                val value = x[base + c].toLong()
                energy += value * value
            }
            if (frame >= windowFrames) {
                val oldBase = (frame - windowFrames) * channels
                for (c in 0 until channels) {
                    val last = x[oldBase + c].toLong()
                    energy -= last * last
                }
            }
            if (energy > peak) peak = energy
        }
        return peak.toDouble() / width
    }

    private fun copy(pad: KitPad, gain: Double, checkCancelled: () -> Unit): KitPad {
        fun scale(x: ShortArray) = if (gain == 1.0) x else ShortArray(x.size) {
            if ((it and 4095) == 0) checkCancelled()
            (x[it] * gain).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return KitPad(pad.padIndex, pad.name, scale(pad.pcm), pad.muteGroup,
            stereoPcm = pad.stereoPcm?.let(::scale), preserveRenderedAudio = true)
    }

    /** Materialize only the requested side and keep velocity out of the comparison. */
    fun side(a: KitPad, b: KitPad, original: Boolean, match: Boolean, checkCancelled: () -> Unit = {}): KitPad {
        val target = if (original) a else b
        if (!match) return copy(target, 1.0, checkCancelled)
        val x = energy(target, DrumSynth.SAMPLE_RATE, checkCancelled)
        val y = energy(if (original) b else a, DrumSynth.SAMPLE_RATE, checkCancelled)
        return copy(target, if (x > y && y > 0.0) sqrt(y / x) else 1.0, checkCancelled)
    }

    fun prepare(a: KitPad, b: KitPad, match: Boolean, sampleRate: Int = 48000, checkCancelled: () -> Unit = {}): Pair<KitPad, KitPad> {
        val x = if (match) energy(a, sampleRate, checkCancelled) else 0.0
        val y = if (match) energy(b, sampleRate, checkCancelled) else 0.0
        val ref = minOf(x, y)
        if (ref <= 0.0) return copy(a, 1.0, checkCancelled) to copy(b, 1.0, checkCancelled)
        return copy(a, sqrt(ref / x), checkCancelled) to copy(b, sqrt(ref / y), checkCancelled)
    }
}
