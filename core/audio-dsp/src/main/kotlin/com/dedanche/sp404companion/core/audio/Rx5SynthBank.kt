package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap

/**
 * Yamaha RX5: 48 pure-synthesis voices (Kit A standard, Kit B Heavy/E-Tom/FX, Kit C Latin/Perc)
 * calibrated at 32 kHz clean float.
 */
object Rx5SynthBank {
    const val FIRST_ID = Hr16SynthBank.FIRST_ID + Hr16SynthBank.VOICE_COUNT
    const val VOICE_COUNT = 48
    const val MACHINE = 24
    private const val MODEL_PATH = "/old/synth/rx5.osm"
    private const val DEFAULT_SEED = 1001

    private val sources = IntArray(VOICE_COUNT) { Rx5Hardware.FIRST_ID + it }
    private val kitA = IntArray(16) { it }
    private val kitB = intArrayOf(16, 17, 18, 19, 20, 21, 6, 23, 24, 25, 26, 28, 27, 29, 31, 22)
    private val kitC = intArrayOf(32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45, 46, 47)
    private val rendered = ConcurrentHashMap<Int, FloatArray>()

    private val models: Map<Int, OldSynthModel> by lazy {
        checkNotNull(javaClass.getResourceAsStream(MODEL_PATH)) { "Missing Yamaha RX5 model: $MODEL_PATH" }
            .use { OldMachineSynth.parse(it, "RX5") }
    }

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun source(id: Int): Int? = sources.getOrNull(id - FIRST_ID)?.takeIf { contains(id) }

    fun info(id: Int): VintagePresetInfo? {
        val sourceId = source(id) ?: return null
        val source = Rx5Hardware.info(sourceId) ?: return null
        return source.copy(id = id, name = source.name, padLabel = source.padLabel, machineId = MACHINE)
    }

    fun drumVoice(id: Int): DrumVoice? = source(id)?.let(Rx5Hardware::drumVoice)

    fun generateKit(
        genre: VintageDrumGenre,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val layout = when (genre) {
            VintageDrumGenre.RX5_SYNTH_B -> kitB
            VintageDrumGenre.RX5_SYNTH_C -> kitC
            else -> kitA
        }
        return layout.mapIndexed { padIndex, sourceIndex ->
            checkCancelled()
            val synthId = FIRST_ID + sourceIndex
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
    }

    fun eprom(id: Int, seed: Int = DEFAULT_SEED, checkCancelled: () -> Unit = {}): FloatArray {
        val sourceId = requireNotNull(source(id))
        val model = requireNotNull(models[sourceId])
        val voiceSeed = OldMachineSynth.voiceSeed(model, seed, DEFAULT_SEED)
        fun synthesize(): FloatArray {
            val signal = OldMachineSynth.render(model, voiceSeed, checkCancelled)
            return FloatArray(signal.size) { i -> signal[i].coerceIn(-1.0, 1.0).toFloat() }
        }
        return if (seed == DEFAULT_SEED) rendered.computeIfAbsent(id) { synthesize() } else synthesize()
    }

    fun clock(id: Int): Int = Rx5Hardware.clock(requireNotNull(source(id)))

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val sourceId = requireNotNull(source(patch.presetId))
        val family = Rx5Hardware.family(sourceId)
        val drumVoice = Rx5Hardware.drumVoice(sourceId)
        val dac = eprom(patch.presetId, patch.seed, checkCancelled)
        return Rx5Hardware.reconstruct(dac, sourceId, family, drumVoice, patch, sampleRate, checkCancelled)
    }
}
