package com.dedanche.sp404companion.core.seq

import kotlin.math.pow
import kotlin.math.roundToInt

enum class StrikeCurve(val exponent: Double) {
    SOFT(.62), LINEAR(1.0), FIRM(1.45), HARD(2.0);
    fun apply(value: Int): Int = if (value <= 0) 0 else
        (127 * (value.coerceAtMost(127) / 127.0).pow(exponent)).roundToInt().coerceIn(1, 127)
}

data class LearnedKnob(val bank: Int, val pad: Int, val spec: String)

/** Keys include MIDI channel. A learned CC takes precedence over default CC 1..8. */
data class PerformanceProfile(
    val curve: StrikeCurve = StrikeCurve.LINEAR,
    val pedal: Boolean = false,
    val pressure: Boolean = true,
    val notes: Map<Int, Int> = emptyMap(),
    val knobs: Map<Int, LearnedKnob> = emptyMap()
) {
    fun pad(channel: Int, note: Int): Int? =
        notes[channel * 128 + note] ?: (note - 36).takeIf { it in 0..15 && channel in 0..9 }

    fun bindNote(key: Int, pad: Int) = copy(notes = notes.filterValues { it != pad } + (key to pad))
    fun bindKnob(key: Int, knob: LearnedKnob) = copy(knobs = knobs.filterValues { it != knob } + (key to knob))

    // CC4 convention: released = 0, closed = 127. A released pedal leaves the patch decay intact.
    fun fadeMs(position: Int): Int? {
        if (!pedal || position <= 0) return null
        val open = 1f - position.coerceAtMost(127) / 127f
        return 8 + (740f * open * open).roundToInt()
    }
}
