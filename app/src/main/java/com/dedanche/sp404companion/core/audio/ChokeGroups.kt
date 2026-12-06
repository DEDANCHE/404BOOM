package com.dedanche.sp404companion.core.audio

/** Independent families remain independent when engine kits are combined. */
object ChokeGroups {
    const val HATS = 1
    const val BASS = 2
}

internal fun KitPad.hatPriority(): Int {
    if (muteGroup != ChokeGroups.HATS) return 0
    when (vintageDrumPatch?.presetId) {
        68 -> return 2 // TR-707 closed hi-hat cuts the open hi-hat.
        69 -> return 1
    }
    val voice = drumPatch?.voice ?: fmPatch?.voice ?: modalPatch?.voice ?: chipPatch?.voice ?: additivePatch?.voice
        ?: vintageDrumPatch?.let { VintageDrumSynth.sampleDrumVoice(it.presetId) }
    val articulation = drumPatch?.articulation ?: fmPatch?.articulation ?: modalPatch?.articulation
        ?: chipPatch?.articulation ?: additivePatch?.articulation
    return when (voice) {
        DrumVoice.OPEN_HAT -> 1
        DrumVoice.CLOSED_HAT -> if (articulation == VoiceArticulation.PEDAL) 3 else 2
        else -> 0
    }
}
