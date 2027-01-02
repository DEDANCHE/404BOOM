package com.dedanche.sp404companion.core.seq

import com.dedanche.sp404companion.core.audio.*
import kotlin.math.pow
import kotlin.math.roundToInt

enum class StrikeCurve(val exponent: Double) {
    SOFT(.62), LINEAR(1.0), FIRM(1.45), HARD(2.0), TOUCH(1.0);

    fun forHit(value: Int, pad: KitPad, alternate: Boolean): Int {
        if (this != TOUCH || value !in 1..126 || pad.vintageDrumPatch != null ||
            pad.chipPatch != null || pad.sub808Patch != null ||
            pad.preserveRenderedAudio || pad.drumPatch?.rhythmModel != null) return apply(value)
        val power = when (pad.voice) {
            DrumVoice.KICK -> .91
            DrumVoice.TOM -> .96
            DrumVoice.SNARE, DrumVoice.RIMSHOT -> 1.17
            DrumVoice.CLOSED_HAT, DrumVoice.SHAKER -> 1.24
            DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> 1.11
            DrumVoice.CLAP, DrumVoice.PERC, DrumVoice.COWBELL -> 1.06
            null -> when {
                pad.malletPatch != null -> 1.12
                pad.skankPatch != null -> 1.14
                pad.sfxPatch != null -> 1.10
                pad.arcadePatch != null -> 1.12
                pad.glitchPatch != null -> 1.14
                pad.membranePatch != null || pad.percPatch != null ||
                    pad.africanPercPatch != null || pad.asianPercPatch != null -> 1.08
                else -> return apply(value)
            }
        }
        // Small alternating accent, vanishing at both ends of the velocity range.
        val x = (value / 127.0).pow(power)
        return (127 * x * (1.0 + (if (alternate) -.045 else .045) * (1.0 - x)))
            .roundToInt().coerceIn(1, 127)
    }
    fun apply(value: Int): Int = if (value <= 0) 0 else
        (127 * (value.coerceAtMost(127) / 127.0).pow(exponent)).roundToInt().coerceIn(1, 127)
}

data class LearnedKnob(val bank: Int, val pad: Int, val spec: String)

enum class ControllerMidiPreset(
    val id: String,
    val label: String,
    val shortTag: String,
    val matchKeywords: List<String>
) {
    SP404MK2("sp404mk2", "SP-404MKII", "SP404", listOf("sp-404", "sp404")),
    LAUNCHPAD("launchpad", "Launchpad", "LPAD", listOf("launchpad", "novation")),
    MPD("mpd", "Akai MPD", "MPD", listOf("mpd", "akai", "mpc")),
    CUSTOM("custom", "Custom", "CUST", emptyList());

    fun buildDefaultProfile(): PerformanceProfile = when (this) {
        SP404MK2 -> PerformanceProfile(
            curve = StrikeCurve.LINEAR,
            pedal = false,
            pressure = false,
            defaultChannel = 0,
            name = label,
            controllerKey = id
        )
        LAUNCHPAD -> PerformanceProfile(
            curve = StrikeCurve.SOFT,
            pedal = false,
            pressure = true,
            defaultChannel = 0,
            name = label,
            controllerKey = id
        )
        MPD -> PerformanceProfile(
            curve = StrikeCurve.FIRM,
            pedal = false,
            pressure = true,
            // Standard Akai MPD Bank A on MIDI Channel 10 (index 9)
            defaultChannel = 9,
            name = label,
            controllerKey = id
        )
        CUSTOM -> PerformanceProfile(
            curve = StrikeCurve.LINEAR,
            pedal = false,
            pressure = true,
            defaultChannel = null,
            name = label,
            controllerKey = id
        )
    }

    companion object {
        fun fromId(id: String?): ControllerMidiPreset? =
            if (id.isNullOrBlank()) null else entries.firstOrNull { it.id.equals(id, ignoreCase = true) }

        fun matchDevice(deviceNames: List<String>): Pair<ControllerMidiPreset, String>? {
            for (deviceName in deviceNames) {
                val lower = deviceName.lowercase()
                for (preset in entries) {
                    if (preset.matchKeywords.any { lower.contains(it) }) {
                        return preset to deviceName
                    }
                }
            }
            return null
        }
    }
}

/** Keys include MIDI channel. A learned CC takes precedence over default CC 1..8. */
data class PerformanceProfile(
    val curve: StrikeCurve = StrikeCurve.LINEAR,
    val pedal: Boolean = false,
    val pressure: Boolean = true,
    val notes: Map<Int, Int> = emptyMap(),
    val knobs: Map<Int, LearnedKnob> = emptyMap(),
    val name: String = "",
    val controllerKey: String = "",
    val defaultChannel: Int? = null
) {
    fun pad(channel: Int, note: Int): Int? {
        notes[channel * 128 + note]?.let { return it }
        val fallbackPad = (note - 36).takeIf { it in 0..15 } ?: return null
        if (fallbackPad in notes.values) return null
        val channelOk = defaultChannel?.let { channel == it } ?: (channel in 0..9)
        return fallbackPad.takeIf { channelOk }
    }

    fun knobKey(bank: Int, id: Int): Int = bank * 2048 + id
    fun knobFor(bank: Int, id: Int): LearnedKnob? =
        knobs[knobKey(bank, id)] ?: knobs[id]?.takeIf { it.bank == bank }

    fun bindNote(key: Int, pad: Int) = copy(notes = notes.filterValues { it != pad } + (key to pad))
    fun bindKnob(key: Int, knob: LearnedKnob) = copy(
        knobs = knobs.filter { (k, v) -> v != knob && !(k == key && v.bank == knob.bank) } + (knobKey(knob.bank, key) to knob)
    )
    fun unbindKnob(knob: LearnedKnob) = copy(knobs = knobs.filterValues { it != knob })

    // CC4 convention: released = 0, closed = 127. A released pedal leaves the patch decay intact.
    fun fadeMs(position: Int): Int? {
        if (!pedal || position <= 0) return null
        val open = 1f - position.coerceAtMost(127) / 127f
        return 8 + (740f * open * open).roundToInt()
    }
}
