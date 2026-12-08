package com.dedanche.sp404companion.core.audio

internal object VintageSampleStyle {
    private data class Profile(
        val pitch: List<Int>,
        val level: List<Float>,
        val closedHatDecay: Float
    )

    // Kick, snare, tom/conga, hat/cymbal, clap, cowbell, shaker, rim.
    private val profiles = listOf(
        // 1: Trap / Modern
        Profile(listOf(-3, 1, -2, 0, 0, 0, 0, 0), listOf(1f, 0.90f, 0.74f, 0.68f, 1f, 0.65f, 0.66f, 0.74f), 0.64f),
        // 2: Drill / Dark
        Profile(listOf(-1, 2, -1, 2, 1, 0, 0, 1), listOf(1f, 1f, 0.68f, 0.78f, 0.92f, 0.55f, 0.62f, 0.78f), 0.36f),
        // 3: Hoodtrap (Snappy, Hard & Tight)
        Profile(listOf(-2, 1, -2, 1, 1, 0, 0, 1), listOf(1f, 0.96f, 0.78f, 0.74f, 1f, 0.72f, 0.68f, 0.80f), 0.50f),
        // 4: Cowbell / 808 Phonk
        Profile(listOf(-2, -2, -2, -1, -1, 3, 0, -1), listOf(0.91f, 0.78f, 0.68f, 0.64f, 0.82f, 1f, 0.60f, 0.68f), 0.72f),
        // 5: Boom Bap
        Profile(listOf(-1, -3, -1, -2, -1, 0, -1, -1), listOf(0.96f, 1f, 0.77f, 0.78f, 0.74f, 0.64f, 0.78f, 0.79f), 1.26f),
        // 6: Dancehall
        Profile(listOf(-2, 2, 1, 1, 1, 1, 0, 2), listOf(1f, 1f, 0.78f, 0.74f, 0.88f, 0.76f, 0.70f, 0.86f), 0.48f),
        // 7: Reggae / Dub
        Profile(listOf(-4, 1, -2, -1, -2, 0, -1, 3), listOf(1f, 0.86f, 0.80f, 0.72f, 0.70f, 0.68f, 0.78f, 0.96f), 0.56f),
        // 8: Electro / Boogie
        Profile(listOf(0, 1, 2, 2, 2, 2, 1, 1), listOf(0.98f, 0.96f, 0.84f, 0.78f, 1f, 0.86f, 0.74f, 0.82f), 0.44f),
        // 9: Chicago House
        Profile(listOf(1, 0, 1, 1, 1, 0, 1, 2), listOf(1f, 0.90f, 0.82f, 0.84f, 0.98f, 0.74f, 0.80f, 0.84f), 0.52f),
        // 10: Synthpop
        Profile(listOf(1, -1, 0, 2, 0, 0, 1, 1), listOf(0.96f, 1f, 0.86f, 0.76f, 0.92f, 0.70f, 0.72f, 0.78f), 0.50f),
        // 11: Industrial
        Profile(listOf(-5, -4, -5, -3, -3, -4, -2, -3), listOf(1f, 1f, 0.88f, 0.82f, 0.94f, 0.84f, 0.76f, 0.88f), 1.18f),
        // 12: Latin / Percussion
        Profile(listOf(-1, 1, 2, 1, 0, 3, 2, 2), listOf(0.94f, 0.88f, 0.96f, 0.74f, 0.78f, 0.94f, 0.88f, 0.90f), 0.62f)
    )

    fun apply(
        genre: VintageDrumGenre,
        pads: List<KitPad>,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val profile = profiles.getOrNull(genre.styleId - 1) ?: return pads
        val families = pads.mapNotNull { it.vintageDrumPatch }.map { VintageDrumSynth.presetInfo(it.presetId) }
        val oberheim = genre.machineGroup == VintageMachineGroup.DMX || genre.machineGroup == VintageMachineGroup.DX
        val sharedChannel = oberheim ||
            genre.machineGroup == VintageMachineGroup.TR707 ||
            genre.machineGroup == VintageMachineGroup.TR727
        val channelFamilies = if (sharedChannel) {
            families.filter { it.muteGroup != 0 }.groupBy { it.muteGroup }.mapValues { (_, voices) ->
                voices.first().familyId
            }
        } else {
            emptyMap()
        }

        return pads.map { pad ->
            checkCancelled()
            val original = pad.vintageDrumPatch ?: return@map pad
            val info = VintageDrumSynth.presetInfo(original.presetId)
            val levelFamily = if (sharedChannel && info.muteGroup != 0) {
                channelFamilies[info.muteGroup] ?: info.familyId
            } else {
                info.familyId
            }
            val pitchFamily = if (LinnDrumSampleBank.tuningKnob(info.id) == 1) {
                1
            } else if (oberheim && info.muteGroup != 0) {
                channelFamilies[info.muteGroup] ?: info.familyId
            } else {
                info.familyId
            }
            val sharedLevel = if (genre.machineGroup == VintageMachineGroup.TR707 && info.muteGroup == 5) {
                minOf(profile.level[levelFamily], 0.88f)
            } else {
                profile.level[levelFamily]
            }
            val patch = original.copy(
                pitchSemitones = profile.pitch[pitchFamily].toFloat(),
                level = sharedLevel,
                decayScale = when {
                    original.hasSampleHatDecay -> profile.closedHatDecay
                    else -> 1f
                },
                attackMs = 0f,
                pitchEnvSemitones = 0f
            ).validated()
            pad.copy(
                vintageDrumPatch = patch,
                pcm = if (pad.padIndex in activePadIndices) VintageDrumSynth.render(patch, checkCancelled = checkCancelled)
                else ShortArray(0)
            )
        }
    }
}
