package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * TR-727 SYNTH: 16 pure-synthesis Roland TR-727 Latin percussion voices calibrated at 25 kHz unsigned 8-bit PCM.
 */
object Tr727SynthBank {
    const val FIRST_ID = Tr707SynthBank.FIRST_ID + Tr707SynthBank.VOICE_COUNT
    const val VOICE_COUNT = 16
    const val MACHINE = 21
    private const val MODEL_PATH = "/old/synth/tr727.osm"
    private const val DEFAULT_SEED = 1986

    private val sources = IntArray(VOICE_COUNT) { Tr727Hardware.FIRST_ID + it }
    private val rendered = ConcurrentHashMap<Int, FloatArray>()

    private val models: Map<Int, OldSynthModel> by lazy {
        checkNotNull(javaClass.getResourceAsStream(MODEL_PATH)) { "Missing TR-727 SYNTH model: $MODEL_PATH" }
            .use { OldMachineSynth.parse(it, "TR727") }
    }

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun source(id: Int): Int? = sources.getOrNull(id - FIRST_ID)?.takeIf { contains(id) }

    fun info(id: Int): VintagePresetInfo? {
        val sourceId = source(id) ?: return null
        val source = Tr727Hardware.info(sourceId) ?: return null
        val name = "TR-727 SYNTH " + source.name.removePrefix("TR-727 ")
        val padLabel = "727 SYNTH " + source.padLabel.removePrefix("727 ")
        return source.copy(id = id, name = name, padLabel = padLabel, machineId = MACHINE)
    }

    fun drumVoice(id: Int): DrumVoice? = source(id)?.let(Tr727Hardware::drumVoice)

    fun generateKit(activePadIndices: Set<Int>, checkCancelled: () -> Unit): List<KitPad> =
        (0 until VOICE_COUNT).map { index ->
            checkCancelled()
            val synthId = FIRST_ID + index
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

    fun eprom(id: Int, seed: Int = DEFAULT_SEED, checkCancelled: () -> Unit = {}): FloatArray {
        val sourceId = requireNotNull(source(id))
        val model = requireNotNull(models[sourceId])
        val voiceSeed = OldMachineSynth.voiceSeed(model, seed, DEFAULT_SEED)
        fun synthesize(): FloatArray {
            val signal = OldMachineSynth.render(model, voiceSeed, checkCancelled)
            return FloatArray(signal.size) { i ->
                val code = (128.0 + signal[i] * 128.0).roundToInt().coerceIn(0, 255)
                (code - 128) / 128f
            }
        }
        return if (seed == DEFAULT_SEED) rendered.computeIfAbsent(id) { synthesize() } else synthesize()
    }

    fun clock(id: Int): Int = Tr727Hardware.clock(requireNotNull(source(id)))

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val sourceId = requireNotNull(source(patch.presetId))
        val family = Tr727Hardware.family(sourceId)
        val drumVoice = Tr727Hardware.drumVoice(sourceId)
        val dac = eprom(patch.presetId, patch.seed, checkCancelled)
        return Tr727Hardware.reconstruct(dac, sourceId, family, drumVoice, patch, sampleRate, checkCancelled)
    }
}
