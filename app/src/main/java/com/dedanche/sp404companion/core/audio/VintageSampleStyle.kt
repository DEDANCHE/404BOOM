package com.dedanche.sp404companion.core.audio

internal object VintageSampleStyle {
    private data class Profile(val pitch: List<Int>, val level: List<Float>, val closedHatDecay: Float)

    // Kick, snare, tom/conga, hat/cymbal, clap, cowbell, shaker, rim.
    private val profiles = listOf(
        Profile(listOf(-3, 1, -2, 0, 0, 0, 0, 0), listOf(1f, 0.90f, 0.74f, 0.68f, 1f, 0.65f, 0.66f, 0.74f), 0.64f),
        Profile(listOf(-1, 2, -1, 2, 1, 0, 0, 1), listOf(1f, 1f, 0.68f, 0.78f, 0.92f, 0.55f, 0.62f, 0.78f), 0.36f),
        Profile(listOf(-2, -1, -3, 0, -1, 0, -1, 0), listOf(1f, 0.96f, 0.86f, 0.72f, 1f, 0.78f, 0.69f, 0.82f), 0.82f),
        Profile(listOf(-2, -2, -2, -1, -1, 3, 0, -1), listOf(0.91f, 0.78f, 0.68f, 0.64f, 0.82f, 1f, 0.60f, 0.68f), 0.72f),
        Profile(listOf(-1, -3, -1, -2, -1, 0, -1, -1), listOf(0.96f, 1f, 0.77f, 0.78f, 0.74f, 0.64f, 0.78f, 0.79f), 1.26f)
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
        val channelFamilies = if (oberheim) families.groupBy { it.muteGroup }.mapValues { (_, voices) ->
            val first = voices.first().familyId
            if (genre.styleId == 4 && voices.any { it.familyId == 5 }) 5 else first
        } else emptyMap()

        return pads.map { pad ->
            checkCancelled()
            val original = pad.vintageDrumPatch ?: return@map pad
            val info = VintageDrumSynth.presetInfo(original.presetId)
            val levelFamily = channelFamilies[info.muteGroup] ?: info.familyId
            val pitchFamily = if (LinnDrumSampleBank.tuningKnob(info.id) == 1) 1 else levelFamily
            val patch = original.copy(
                pitchSemitones = profile.pitch[pitchFamily].toFloat(),
                level = profile.level[levelFamily],
                decayScale = if (original.hasSampleHatDecay) profile.closedHatDecay else 1f
            ).validated()
            pad.copy(
                vintageDrumPatch = patch,
                pcm = if (pad.padIndex in activePadIndices) VintageDrumSynth.render(patch, checkCancelled = checkCancelled)
                else ShortArray(0)
            )
        }
    }
}
