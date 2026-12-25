package com.dedanche.sp404companion.core.audio

/**
 * Roland TR-606 Drumatix (1981): 16 pure analog circuit-modeled voices
 * (bridged-T drum bodies + HD14584B 6-oscillator metallic bank).
 */
object Tr606SynthBank {
    const val FIRST_ID = Rx5SynthBank.FIRST_ID + Rx5SynthBank.VOICE_COUNT
    const val VOICE_COUNT = Tr606Hardware.VOICE_COUNT
    const val MACHINE = Tr606Hardware.MACHINE

    private val sources = IntArray(VOICE_COUNT) { Tr606Hardware.FIRST_ID + it }

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun source(id: Int): Int? = sources.getOrNull(id - FIRST_ID)?.takeIf { contains(id) }

    fun info(id: Int): VintagePresetInfo? {
        val sourceId = source(id) ?: return null
        val source = Tr606Hardware.info(sourceId) ?: return null
        return source.copy(id = id, machineId = MACHINE)
    }

    fun drumVoice(id: Int): DrumVoice? = source(id)?.let(Tr606Hardware::drumVoice)

    fun generateKit(
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> = sources.mapIndexed { padIndex, _ ->
        checkCancelled()
        val synthId = FIRST_ID + padIndex
        val info = requireNotNull(info(synthId))
        val patch = VintageDrumPatch(presetId = synthId, machineId = MACHINE, level = 1f)
        KitPad(
            padIndex = padIndex,
            name = info.padLabel,
            pcm = if (padIndex in activePadIndices) VintageDrumSynth.render(patch, checkCancelled = checkCancelled) else ShortArray(0),
            muteGroup = info.muteGroup,
            vintageDrumPatch = patch
        )
    }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val sourceId = requireNotNull(source(patch.presetId))
        return Tr606Hardware.render(sourceId, patch, sampleRate, checkCancelled)
    }
}
