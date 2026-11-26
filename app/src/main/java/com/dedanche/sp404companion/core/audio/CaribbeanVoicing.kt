package com.dedanche.sp404companion.core.audio

import kotlin.math.pow
import kotlin.random.Random

/** Provisional instrument targets, not measured acoustic references. */
internal object CaribbeanVoicing {
    data class Voice(val name: String, val hz: Float, val decay: Float, val kind: Int, val stroke: Int)

    fun semiJitter(hz: Float, maxSemis: Double, rng: Random): Float =
        (hz * 2.0.pow(rng.nextDouble(-maxSemis, maxSemis) / 12.0)).toFloat()

    fun jitter(base: Float, pct: Double, rng: Random): Float =
        (base * rng.nextDouble(1.0 - pct, 1.0 + pct)).toFloat()

    fun range(lo: Double, hi: Double, rng: Random): Float =
        rng.nextDouble(lo, hi).toFloat()

    /**
     * Symmetric [-5, +6] semitone transposition relative to C so acoustic drums
     * (Tanbou, Boula, Makè) follow [rootNote] while staying in their natural register.
     */
    fun rootMultiplier(rootNote: Int): Float {
        val pc = Math.floorMod(rootNote, 12)
        val semis = if (pc <= 6) pc else pc - 12
        return 2.0.pow(semis / 12.0).toFloat()
    }

    /** Anchors Shatta sub/punch kicks onto [rootNote] in the 40..78 Hz club sub register. */
    fun shattaKickHz(rootNote: Int, highPunch: Boolean, rng: Random): Float {
        val baseMidi = MusicalScale.subKickMidiNote(rootNote)
        val midi = if (highPunch) baseMidi + 4 else baseMidi
        val hz = Sub808Synth.midiToHz(midi).toFloat().coerceIn(if (highPunch) 52f else 41f, if (highPunch) 78f else 66f)
        return semiJitter(hz, 0.45, rng)
    }

    fun specs(bele: Boolean): List<Voice> {
        fun drum(name: String, hz: Float) = listOf(
            Voice("$name Bass", hz, 285f, 0, 0), Voice("$name Open", hz*1.16f, 255f, 0, 0),
            Voice("$name Slap", hz*1.30f, 92f, 0, 1), Voice("$name Mute", hz, 48f, 0, 2))
        return if (bele) drum("Tanbou", 105f) + listOf(
            Voice("Tanbou Heel", 105f, 260f, 0, 3), Voice("Tanbou Bend", 125f, 220f, 0, 3),
            Voice("Tanbou Ghost", 110f, 55f, 0, 2), Voice("Tanbou Edge", 145f, 90f, 0, 1)) +
            List(8) { i -> Voice("Tibwa ${i+1}", 780f+i*65f, 55f+i*5f, 1, i%3) }
        else drum("Boula 1", 85f) + drum("Boula 2", 105f) + drum("Makè", 165f) + listOf(
            Voice("Chacha Forward", 1200f, 145f, 2, 0), Voice("Chacha Short", 1450f, 58f, 2, 2),
            Voice("Tibwa Low", 820f, 65f, 1, 0), Voice("Tibwa High", 1150f, 50f, 1, 1))
    }
}
