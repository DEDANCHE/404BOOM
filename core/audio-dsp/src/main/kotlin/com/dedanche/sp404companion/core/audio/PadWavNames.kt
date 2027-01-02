package com.dedanche.sp404companion.core.audio

import java.util.Locale

object PadWavNames {
    private val unsafeEngine = Regex("[^A-Z0-9]+")
    private val unsafeTitle = Regex("[^a-z0-9-]+")
    // Accept the old basename only when recovering an SD transaction interrupted during an update.
    private val stagedName = Regex(
        "(?:[A-Z0-9]{2,3}_[A-Z0-9]{1,24}_[a-z0-9_-]{1,16}_P[0-9]{2}|[0-9]{2}_[a-zA-Z0-9_-]{1,16})\\.wav"
    )

    fun fileName(pad: KitPad, fallbackEngine: String, suffix: String, maxTitleLength: Int = 150): String {
        val engine = (engineFor(pad) ?: fallbackEngine).uppercase(Locale.ROOT)
            .replace(unsafeEngine, "").take(24).ifEmpty { "PADS" }
        val title = pad.name.let { name ->
            if (name.substringBefore(' ').equals(engine, ignoreCase = true)) name.substringAfter(' ', name) else name
        }.lowercase(Locale.ROOT)
            .replace("#", "_sharp").replace(unsafeTitle, "_").trim('_').take(maxTitleLength).ifEmpty { "pad" }
        return "${voiceFor(pad)}_${engine}_${title}_$suffix.wav"
    }

    fun sdFileName(pad: KitPad, index: Int): String =
        fileName(pad, "PADS", padNumber(index), maxTitleLength = 16)

    fun isStagedSdName(name: String): Boolean = stagedName.matches(name)

    fun padNumber(index: Int): String = "P%02d".format(Locale.ROOT, index + 1)

    private fun engineFor(pad: KitPad): String? = when {
        pad.drumPatch != null -> "VA"
        pad.sub808Patch != null -> "808"
        pad.fmPatch != null -> "FM"
        pad.modalPatch != null -> "MDL"
        pad.hybridPatch != null -> "HYB"
        pad.chipPatch != null -> "CHP"
        pad.additivePatch != null -> "ADD"
        pad.percPatch != null -> "LAT"
        pad.membranePatch != null -> "PRC"
        pad.africanPercPatch != null -> "AFR"
        pad.asianPercPatch != null -> "ASI"
        pad.malletPatch != null -> "MLT"
        pad.skankPatch != null -> "SK"
        pad.sfxPatch != null -> "SFX"
        pad.arcadePatch != null -> "ARC"
        pad.glitchPatch != null -> "GLT"
        pad.vintageDrumPatch != null -> "OLD"
        else -> null
    }

    private fun voiceFor(pad: KitPad): String = when (pad.drumVoice()) {
        DrumVoice.KICK -> "BD"
        DrumVoice.SNARE -> "SN"
        DrumVoice.CLAP -> "HC"
        DrumVoice.CLOSED_HAT -> "CHH"
        DrumVoice.OPEN_HAT -> "OHH"
        DrumVoice.TOM -> "TOM"
        DrumVoice.COWBELL -> "CB"
        DrumVoice.RIMSHOT -> "RIM"
        DrumVoice.SHAKER -> "SHK"
        DrumVoice.CYMBAL -> "CYM"
        DrumVoice.PERC -> "PRC"
        null -> when {
            pad.membranePatch?.role == MembranePadRole.DEEP_TOM -> "TOM"
            pad.membranePatch?.role == MembranePadRole.RIM_CLICK -> "RIM"
            pad.membranePatch?.role == MembranePadRole.SNARE_MEMBRANE -> "SN"
            DrumHitBank.BASS_DRUM.accepts(pad) -> "BD"
            DrumHitBank.SNARE_DRUM.accepts(pad) -> "SN"
            DrumHitBank.COWBELL.accepts(pad) -> "CB"
            pad.sub808Patch != null -> "SUB"
            pad.malletPatch != null -> "MLT"
            pad.skankPatch != null -> "SK"
            pad.sfxPatch != null -> "SFX"
            pad.arcadePatch != null -> "ARC"
            pad.glitchPatch != null -> "GLT"
            pad.percPatch != null || pad.membranePatch != null ||
                pad.africanPercPatch != null || pad.asianPercPatch != null || pad.vintageDrumPatch != null -> "PRC"
            else -> "SMP"
        }
    }
}
