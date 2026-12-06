package com.dedanche.sp404companion.core.audio

/** Independent families remain independent when engine kits are combined. */
object ChokeGroups {
    const val HATS = 1
    const val BASS = 2
}

internal fun KitPad.hatPriority(): Int {
    if (muteGroup != ChokeGroups.HATS) return 0
    when (vintageDrumPatch?.presetId) {
        9, 10, 24, 46, 68 -> return 2 // Legacy DMX/LM-2/R-100/TR-707 closed hi-hat cuts open hi-hat.
        11, 25, 47, 69 -> return 1
        276 -> return 3 // RX5 WRC02B Pedal Hi-Hat cuts CHH & OHH.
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
