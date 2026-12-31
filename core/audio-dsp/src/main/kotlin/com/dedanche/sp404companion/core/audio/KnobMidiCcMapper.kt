package com.dedanche.sp404companion.core.audio

/**
 * Pure-JVM mapper converting external MIDI Control Change messages (default CC 1..8) into
 * normalized [SynthKnobBank] updates for the currently selected pad.
 */
object KnobMidiCcMapper {
    const val DEFAULT_BASE_CC = 1
    const val KNOB_COUNT = 8

    data class KnobCcUpdate(val specId: String, val normalized: Float)

    /** Returns the mapped knob update for [ccNumber] (0..127) and [value] (0..127), or null if unmapped. */
    fun map(
        pad: KitPad?,
        ccNumber: Int,
        value: Int,
        baseCc: Int = DEFAULT_BASE_CC
    ): KnobCcUpdate? {
        if (ccNumber !in 0..127 || baseCc !in 0..127 || value !in 0..127) return null
        if (pad == null || !SynthKnobBank.supportsPad(pad)) return null
        val slot = ccNumber - baseCc
        if (slot !in 0 until KNOB_COUNT) return null
        val spec = SynthKnobBank.knobsForPad(pad).getOrNull(slot) ?: return null
        val norm = value / 127f
        return KnobCcUpdate(spec.id, norm)
    }
}
