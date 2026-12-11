package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * DRUMTRAKS SYNTH: a pure-synthesis Drumtraks kit calibrated only against the bundled
 * SCI Drumtraks EPROM resources.  The 8-bit AM6070 EPROM bank remains available separately.
 */
internal object DrumtraksSynthBank {
    const val FIRST_ID = Sp12SynthBank.FIRST_ID + Sp12SynthBank.VOICE_COUNT
    const val VOICE_COUNT = 13
    const val MACHINE = 15
    private const val MODEL_PATH = "/old/synth/drumtraks.osm"
    private const val DEFAULT_SEED = 1001

    private val sources = IntArray(VOICE_COUNT) { DrumtraksSampleBank.FIRST_ID + it }

    private val kit = intArrayOf(
        0, 0, 1, 2, 3, 3, 4, 5, 6, 7, 7, 8, 9, 10, 11, 12
    )

    private val models: Map<Int, OldSynthModel> by lazy {
        checkNotNull(javaClass.getResourceAsStream(MODEL_PATH)) { "Missing DRUMTRAKS SYNTH model: $MODEL_PATH" }
            .use { OldMachineSynth.parse(it, "DRUMTRAKS") }
    }
    private val rendered = ConcurrentHashMap<Int, FloatArray>()

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun source(id: Int): Int? = sources.getOrNull(id - FIRST_ID)?.takeIf { contains(id) }

    fun info(id: Int): VintagePresetInfo? {
        val sourceId = source(id) ?: return null
        val sourceInfo = DrumtraksSampleBank.info(sourceId) ?: return null
        val name = "DRUMTRAKS SYNTH " + sourceInfo.name.removePrefix("DRUMTRAKS ")
        val padLabel = "SCI SYNTH " + sourceInfo.padLabel.removePrefix("SCI ")
        return sourceInfo.copy(id = id, name = name, padLabel = padLabel, machineId = MACHINE)
    }

    fun drumVoice(id: Int): DrumVoice? = source(id)?.let(DrumtraksSampleBank::drumVoice)

    fun generateKit(activePadIndices: Set<Int>, checkCancelled: () -> Unit): List<KitPad> =
        kit.mapIndexed { padIndex, sourceIndex ->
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

    internal fun eprom(id: Int, seed: Int = DEFAULT_SEED, checkCancelled: () -> Unit = {}): FloatArray {
        val sourceId = requireNotNull(source(id))
        val model = requireNotNull(models[sourceId])
        val voiceSeed = OldMachineSynth.voiceSeed(model, seed, DEFAULT_SEED)
        fun synthesize(): FloatArray {
            val signal = OldMachineSynth.render(model, voiceSeed, checkCancelled)
            return FloatArray(signal.size) { i ->
                OberheimEprom.decode(OberheimEprom.encode(signal[i].toDouble()))
            }
        }
        return if (seed == DEFAULT_SEED) rendered.computeIfAbsent(id) { synthesize() } else synthesize()
    }

    fun clock(id: Int): Int = source(id)?.let(DrumtraksSampleBank::clock)
        ?: requireNotNull(models[requireNotNull(source(id))]).clock

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val sourceId = requireNotNull(source(patch.presetId))
        val family = DrumtraksSampleBank.family(sourceId)
        val drumVoice = DrumtraksSampleBank.drumVoice(sourceId)
        val clock = DrumtraksSampleBank.clock(sourceId)
        val tunedClock = (clock * 2.0.pow(patch.pitchSemitones / 12.0)).roundToInt()
        val dac = eprom(patch.presetId, patch.seed, checkCancelled)
        return DrumtraksSampleBank.reconstruct(dac, tunedClock, family, drumVoice, patch, sampleRate, checkCancelled)
    }
}
