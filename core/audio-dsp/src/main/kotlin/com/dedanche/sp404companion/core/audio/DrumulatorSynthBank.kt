package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap

/**
 * DRUMULATOR SYNTH: pure-synthesis variants of all six bundled Drumulator factory kits.
 * Every voice is calibrated only against the matching Drumulator preset resource.
 */
object DrumulatorSynthBank {
    const val FIRST_ID = Lm2SynthBank.FIRST_ID + Lm2SynthBank.VOICE_COUNT
    const val PRESET_COUNT = 6
    const val PRESET_SIZE = 16
    const val VOICE_COUNT = PRESET_COUNT * PRESET_SIZE
    const val MACHINE = 17
    private const val MODEL_PATH = "/old/synth/drumulator.osm"
    private const val DEFAULT_SEED = 1001

    private val sourceIds = IntArray(VOICE_COUNT) { DrumulatorHardware.FIRST_ID + it }
    private val rendered = ConcurrentHashMap<Int, FloatArray>()

    private val models: Map<Int, OldSynthModel> by lazy {
        checkNotNull(javaClass.getResourceAsStream(MODEL_PATH)) { "Missing DRUMULATOR SYNTH model: $MODEL_PATH" }
            .use { OldMachineSynth.parse(it, "DRUMULATOR") }
    }

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun source(id: Int): Int? = sourceIds.getOrNull(id - FIRST_ID)?.takeIf { contains(id) }

    fun info(id: Int): VintagePresetInfo? {
        val sourceId = source(id) ?: return null
        val source = DrumulatorHardware.info(sourceId) ?: return null
        val name = "DRUMULATOR SYNTH " + source.name.removePrefix("DRUMULATOR ")
        val padLabel = "DRM SYNTH " + source.padLabel.removePrefix("DRM ")
        return source.copy(id = id, name = name, padLabel = padLabel, machineId = MACHINE)
    }

    fun drumVoice(id: Int): DrumVoice? = source(id)?.let(DrumulatorHardware::drumVoice)

    private fun presetIndex(genre: VintageDrumGenre): Int = when (genre) {
        VintageDrumGenre.DRUMULATOR_SYNTH_STOCK -> 0
        VintageDrumGenre.DRUMULATOR_SYNTH_ROCK -> 1
        VintageDrumGenre.DRUMULATOR_SYNTH_JAZZ -> 2
        VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC1 -> 3
        VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC2 -> 4
        VintageDrumGenre.DRUMULATOR_SYNTH_ALTERNATIVE -> 5
        VintageDrumGenre.DRUMULATOR_SYNTH_STOCK -> 0
        VintageDrumGenre.DRUMULATOR_SYNTH_ROCK -> 1
        VintageDrumGenre.DRUMULATOR_SYNTH_JAZZ -> 2
        VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC1 -> 3
        VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC2 -> 4
        VintageDrumGenre.DRUMULATOR_SYNTH_ALTERNATIVE -> 5
        else -> error("Not a DRUMULATOR SYNTH genre: ${genre.name}")
    }

    fun generateKit(
        genre: VintageDrumGenre,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val preset = presetIndex(genre)
        return (0 until PRESET_SIZE).map { index ->
            checkCancelled()
            val synthId = FIRST_ID + preset * PRESET_SIZE + index
            val info = requireNotNull(info(synthId))
            val patch = VintageDrumPatch(presetId = synthId, machineId = MACHINE, level = 1f)
            KitPad(
                padIndex = index,
                name = info.padLabel,
                pcm = if (index in activePadIndices) VintageDrumSynth.render(patch, checkCancelled = checkCancelled) else ShortArray(0),
                muteGroup = info.muteGroup,
                vintageDrumPatch = patch
            )
        }
    }

    fun eprom(id: Int, seed: Int = DEFAULT_SEED, checkCancelled: () -> Unit = {}): FloatArray {
        val sourceId = requireNotNull(source(id))
        val model = requireNotNull(models[sourceId])
        val voiceSeed = OldMachineSynth.voiceSeed(model, seed, DEFAULT_SEED)
        fun synthesize(): FloatArray {
            val signal = OldMachineSynth.render(model, voiceSeed, checkCancelled)
            return FloatArray(signal.size) { i ->
                DrumulatorHardware.encodeMuLaw(signal[i].toFloat())
            }
        }
        return if (seed == DEFAULT_SEED) rendered.computeIfAbsent(id) { synthesize() } else synthesize()
    }

    fun clock(id: Int): Int = DrumulatorHardware.clock(requireNotNull(source(id)))

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val sourceId = requireNotNull(source(patch.presetId))
        val family = DrumulatorHardware.family(sourceId)
        val dac = eprom(patch.presetId, patch.seed, checkCancelled)
        return DrumulatorHardware.reconstruct(dac, family, patch, sampleRate, checkCancelled)
    }
}
