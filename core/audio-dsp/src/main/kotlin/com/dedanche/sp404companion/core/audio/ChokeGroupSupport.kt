package com.dedanche.sp404companion.core.audio

fun KitPad.hatPriority(): Int {
    if (muteGroup != ChokeGroups.HATS) return 0
    when (vintageDrumPatch?.presetId) {
        9, 31 -> return 2 // R-100/TR-707 closed hi-hat cuts open hi-hat.
        10, 32 -> return 1
    }
    val voice = drumPatch?.voice ?: fmPatch?.voice ?: modalPatch?.voice ?: hybridPatch?.voice ?: chipPatch?.voice ?: additivePatch?.voice
        ?: vintageDrumPatch?.let { VintageDrumSynth.drumVoice(it.presetId) }
    val articulation = drumPatch?.articulation ?: fmPatch?.articulation ?: modalPatch?.articulation
        ?: chipPatch?.articulation ?: additivePatch?.articulation
    return when (voice) {
        DrumVoice.OPEN_HAT -> 1
        DrumVoice.CLOSED_HAT -> if (articulation == VoiceArticulation.PEDAL) 3 else 2
        else -> 0
    }
}
