package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * TR-626 SYNTH: two pure-synthesis kits calibrated only against the bundled Roland TR-626
 * 25 kHz mono WAV voices.  The original TR-626 sample bank remains available separately.
 */
internal object Tr626SynthBank {
    const val FIRST_ID = DrumulatorSynthBank.FIRST_ID + DrumulatorSynthBank.VOICE_COUNT
    const val VOICE_COUNT = 30
    const val MACHINE = 18
    private const val MODEL_PATH = "/old/synth/tr626.osm"
    private const val DEFAULT_SEED = 1001

    private val sources = IntArray(VOICE_COUNT) { Tr626SampleBank.FIRST_ID + it }
    private val kitA = intArrayOf(0, 1, 2, 5, 7, 3, 8, 6, 9, 10, 11, 15, 16, 17, 19, 20)
    private val kitB = intArrayOf(1, 27, 4, 26, 7, 28, 18, 25, 12, 13, 14, 23, 29, 24, 21, 22)
    private val rendered = ConcurrentHashMap<Int, FloatArray>()

    private val models: Map<Int, OldSynthModel> by lazy {
        checkNotNull(javaClass.getResourceAsStream(MODEL_PATH)) { "Missing TR-626 SYNTH model: $MODEL_PATH" }
            .use { OldMachineSynth.parse(it, "TR626") }
    }

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun source(id: Int): Int? = sources.getOrNull(id - FIRST_ID)?.takeIf { contains(id) }

    fun info(id: Int): VintagePresetInfo? {
        val sourceId = source(id) ?: return null
        val source = Tr626SampleBank.info(sourceId) ?: return null
        val name = "TR-626 SYNTH " + source.name.removePrefix("TR-626 ")
        val padLabel = "626 SYNTH " + source.padLabel.removePrefix("626 ")
        return source.copy(id = id, name = name, padLabel = padLabel, machineId = MACHINE)
    }

    fun drumVoice(id: Int): DrumVoice? = source(id)?.let(Tr626SampleBank::drumVoice)

    fun generateKit(
        genre: VintageDrumGenre,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val layout = if (genre == VintageDrumGenre.TR626_SYNTH_LATIN) kitB else kitA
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

    internal fun eprom(id: Int, seed: Int = DEFAULT_SEED, checkCancelled: () -> Unit = {}): FloatArray {
        val sourceId = requireNotNull(source(id))
        val model = requireNotNull(models[sourceId])
        val voiceSeed = OldMachineSynth.voiceSeed(model, seed, DEFAULT_SEED)
        fun synthesize(): FloatArray {
            val signal = OldMachineSynth.render(model, voiceSeed, checkCancelled)
            return FloatArray(signal.size) { i ->
                val code = (128.0 + (signal[i] * 128.0)).roundToInt().coerceIn(0, 255)
                ((code - 128) / 128f)
            }
        }
        return if (seed == DEFAULT_SEED) rendered.computeIfAbsent(id) { synthesize() } else synthesize()
    }

    fun clock(id: Int): Int = Tr626SampleBank.clock(requireNotNull(source(id)))

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val sourceId = requireNotNull(source(patch.presetId))
        val family = Tr626SampleBank.family(sourceId)
        val drumVoice = Tr626SampleBank.drumVoice(sourceId)
        val tunedClock = (Tr626SampleBank.clock(sourceId) * 2.0.pow(patch.pitchSemitones / 12.0))
            .roundToInt()
            .coerceIn(4_000, 192_000)
        val dac = eprom(patch.presetId, patch.seed, checkCancelled)
        return Tr626SampleBank.reconstruct(dac, tunedClock, sourceId, family, drumVoice, patch, sampleRate, checkCancelled)
    }
}
