package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * SP-12 SYNTH: the two 16-pad SP-12 factory kits rendered by pure synthesis.
 * Both models were calibrated only against the matching slices of the bundled SP-12 ROM bank.
 */
internal object Sp12SynthBank {
    const val FIRST_ID = DmxSynthBank.FIRST_ID + DmxSynthBank.VOICE_COUNT
    const val VOICE_COUNT = 24
    const val MACHINE = 14
    const val PLAYBACK_HZ = 26_042
    private const val MODEL_PATH = "/old/synth/sp12.osm"
    private const val DEFAULT_SEED = 1001

    private val sources = IntArray(VOICE_COUNT) { Sp12SampleBank.FIRST_ID + it }

    private val kitA = intArrayOf(0, 1, 2, 19, 16, 17, 18, 6, 8, 9, 10, 7, 3, 11, 21, 23)
    private val kitB = intArrayOf(0, 1, 4, 20, 16, 17, 18, 6, 12, 13, 14, 7, 5, 15, 22, 23)

    private val models: Map<Int, OldSynthModel> by lazy {
        checkNotNull(javaClass.getResourceAsStream(MODEL_PATH)) { "Missing SP-12 SYNTH model: $MODEL_PATH" }
            .use { OldMachineSynth.parse(it, "SP12") }
    }
    private val rendered = ConcurrentHashMap<Int, FloatArray>()

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun source(id: Int): Int? = sources.getOrNull(id - FIRST_ID)?.takeIf { contains(id) }

    fun info(id: Int): VintagePresetInfo? {
        val sourceId = source(id) ?: return null
        val source = Sp12SampleBank.info(sourceId) ?: return null
        val name = "SP-12 SYNTH " + source.name.removePrefix("SP-12 ")
        val padLabel = "SP12 SYNTH " + source.padLabel.removePrefix("SP12 ")
        return source.copy(id = id, name = name, padLabel = padLabel, machineId = MACHINE)
    }

    fun drumVoice(id: Int): DrumVoice? = source(id)?.let(Sp12SampleBank::drumVoice)

    fun generateKit(
        genre: VintageDrumGenre,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val layout = if (genre == VintageDrumGenre.SP12_SYNTH_B) kitB else kitA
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

    /** Signed 12-bit SP-12 DAC level, nearest code and no ROM sample data. */
    internal fun eprom(id: Int, seed: Int = DEFAULT_SEED, checkCancelled: () -> Unit = {}): FloatArray {
        val sourceId = requireNotNull(source(id))
        val model = requireNotNull(models[sourceId])
        val voiceSeed = OldMachineSynth.voiceSeed(model, seed, DEFAULT_SEED)
        fun synthesize(): FloatArray {
            val signal = OldMachineSynth.render(model, voiceSeed, checkCancelled)
            return FloatArray(signal.size) { i ->
                val quantized = (signal[i] * 2048.0).roundToInt().coerceIn(-2048, 2047)
                quantized / 2048f
            }
        }
        return if (seed == DEFAULT_SEED) rendered.computeIfAbsent(id) { synthesize() } else synthesize()
    }

    fun clock(id: Int): Int = requireNotNull(models[requireNotNull(source(id))]).clock

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val sourceId = requireNotNull(source(patch.presetId))
        val family = requireNotNull(info(patch.presetId)).familyId
        val basePitch = Sp12SampleBank.basePitchSemitones(sourceId)
        val profile = requireNotNull(Sp12SampleBank.decayProfile(sourceId))
        val tunedClock = (PLAYBACK_HZ * 2.0.pow((basePitch + patch.pitchSemitones) / 12.0))
            .roundToInt()
            .coerceIn(4_000, 192_000)
        val dac = eprom(patch.presetId, patch.seed, checkCancelled)
        return Sp12SampleBank.reconstruct(dac, tunedClock, family, patch, profile, sampleRate, checkCancelled)
    }
}
