package com.dedanche.sp404companion.core.audio

fun KitPad.hatPriority(): Int {
    if (muteGroup != ChokeGroups.HATS) return 0
    val voice = drumPatch?.voice ?: fmPatch?.voice ?: modalPatch?.voice ?: hybridPatch?.voice ?: chipPatch?.voice ?: additivePatch?.voice
        ?: vintageDrumPatch?.let { VintageDrumSynth.drumVoice(it.presetId) }
    val articulation = drumPatch?.articulation ?: fmPatch?.articulation ?: modalPatch?.articulation
        ?: chipPatch?.articulation ?: additivePatch?.articulation
    val isPedalName = (vintageDrumPatch != null || (hybridPatch != null && renderRecipe?.profile?.expressive != true)) &&
        (name.contains("PHH", ignoreCase = true) || name.contains("PEDAL", ignoreCase = true))
    return when (voice) {
        DrumVoice.OPEN_HAT -> 1
        DrumVoice.CLOSED_HAT -> if (articulation == VoiceArticulation.PEDAL || isPedalName || hybridPatch?.stroke == 2) 3 else 2
        else -> 0
    }
}
