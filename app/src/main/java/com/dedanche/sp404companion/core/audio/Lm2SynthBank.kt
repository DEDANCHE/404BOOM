package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * LM2 SYNTH: the 16-pad LinnDrum LM-2 kit rendered by pure synthesis.  Captures and ROM
 * voices are calibrated only against the matching bundled LM-2 resources.
 */
internal object Lm2SynthBank {
    const val FIRST_ID = DrumtraksSynthBank.FIRST_ID + DrumtraksSynthBank.VOICE_COUNT
    const val VOICE_COUNT = 16
    const val MACHINE = 16
    private const val MODEL_PATH = "/old/synth/lm2.osm"
    private const val DEFAULT_SEED = 1001

    private val sources = IntArray(VOICE_COUNT) { LinnDrumSampleBank.FIRST_ID + it }
    private val rendered = ConcurrentHashMap<Int, FloatArray>()

    private val models: Map<Int, OldSynthModel> by lazy {
        checkNotNull(javaClass.getResourceAsStream(MODEL_PATH)) { "Missing LM2 SYNTH model: $MODEL_PATH" }
            .use { OldMachineSynth.parse(it, "LM2") }
    }

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun source(id: Int): Int? = sources.getOrNull(id - FIRST_ID)?.takeIf { contains(id) }

    fun info(id: Int): VintagePresetInfo? {
        val sourceId = source(id) ?: return null
        val source = LinnDrumSampleBank.info(sourceId) ?: return null
        val name = "LM2 SYNTH " + source.name.removePrefix("LM2 ")
        val padLabel = "LM2 SYNTH " + source.padLabel.removePrefix("LM2 ")
        return source.copy(id = id, name = name, padLabel = padLabel, machineId = MACHINE)
    }

    fun drumVoice(id: Int): DrumVoice? = source(id)?.let(LinnDrumSampleBank::drumVoice)

    fun hasTuning(id: Int): Boolean = source(id)?.let(LinnDrumSampleBank::hasTuning) == true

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

    internal fun eprom(id: Int, seed: Int = DEFAULT_SEED, checkCancelled: () -> Unit = {}): FloatArray {
        val sourceId = requireNotNull(source(id))
        val model = requireNotNull(models[sourceId])
        val voiceSeed = OldMachineSynth.voiceSeed(model, seed, DEFAULT_SEED)
        fun synthesize(): FloatArray {
            val signal = OldMachineSynth.render(model, voiceSeed, checkCancelled)
            return if (LinnDrumSampleBank.recorded(sourceId)) {
                FloatArray(signal.size) { i ->
                    val quantized = (signal[i] * 32768.0).roundToInt().coerceIn(-32768, 32767)
                    quantized / 32768f
                }
            } else {
                FloatArray(signal.size) { i ->
                    OberheimEprom.decode(OberheimEprom.encode(signal[i].toDouble()))
                }
            }
        }
        return if (seed == DEFAULT_SEED) rendered.computeIfAbsent(id) { synthesize() } else synthesize()
    }

    fun clock(id: Int): Int = requireNotNull(source(id)).let {
        LinnDrumSampleBank.playbackClock(it)
    }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val sourceId = requireNotNull(source(patch.presetId))
        val clock = LinnDrumSampleBank.playbackClock(sourceId, patch.pitchSemitones)
        val recorded = LinnDrumSampleBank.recorded(sourceId)
        val family = LinnDrumSampleBank.family(sourceId)
        val drumVoice = LinnDrumSampleBank.drumVoice(sourceId)
        val dac = eprom(patch.presetId, patch.seed, checkCancelled)
        return LinnDrumSampleBank.reconstruct(dac, clock, recorded, family, drumVoice, patch, sampleRate, checkCancelled)
    }
}
