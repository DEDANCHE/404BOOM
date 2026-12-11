package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap

/**
 * DMX SYNTH: the 16-pad DMX kit rendered by pure synthesis.  Each voice model was calibrated
 * only against the matching bundled DMX EPROM voice at its hardware playback clock
 * (`tools/audio/calibrate_old_synth.py dmx`).  The synthesized signal is written to a virtual
 * 8-bit AM6070 EPROM and played through the same clock/DAC reconstruction as the DMX bank.
 */
internal object DmxSynthBank {
    const val FIRST_ID = Tr626SampleBank.FIRST_ID + Tr626SampleBank.VOICE_COUNT
    const val VOICE_COUNT = 16
    const val MACHINE = 13
    private const val MODEL_PATH = "/old/synth/dmx.osm"
    private const val DEFAULT_SEED = 1001

    /** Calibration source (DMX bank id) for every pad, in DMX kit order. */
    private val sources = intArrayOf(
        91, 92, 93, OberheimSampleBank.DMX_CLAP_ID, 95, 96, 97, 98, 99, 100, 101, 102, 103, 104, 105, 106
    )

    private val models: Map<Int, OldSynthModel> by lazy {
        checkNotNull(javaClass.getResourceAsStream(MODEL_PATH)) { "Missing DMX SYNTH model: $MODEL_PATH" }
            .use { OldMachineSynth.parse(it, "DMX") }
    }
    private val rendered = ConcurrentHashMap<Int, FloatArray>()

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun source(id: Int): Int? = sources.getOrNull(id - FIRST_ID)?.takeIf { contains(id) }

    fun info(id: Int): VintagePresetInfo? {
        val source = OberheimSampleBank.info(source(id) ?: return null) ?: return null
        val label = source.name.replaceFirst("DMX ", "DMX SYNTH ")
        return source.copy(id = id, name = label, padLabel = label, machineId = MACHINE)
    }

    fun drumVoice(id: Int): DrumVoice? = source(id)?.let(OberheimSampleBank::drumVoice)

    fun generateKit(activePadIndices: Set<Int>, checkCancelled: () -> Unit): List<KitPad> =
        (0 until VOICE_COUNT).map { index ->
            checkCancelled()
            val info = requireNotNull(info(FIRST_ID + index))
            val patch = VintageDrumPatch(presetId = FIRST_ID + index, machineId = MACHINE, level = 1f)
            KitPad(
                padIndex = index,
                name = info.name,
                pcm = if (index in activePadIndices) VintageDrumSynth.render(patch, checkCancelled = checkCancelled) else ShortArray(0),
                muteGroup = info.muteGroup,
                vintageDrumPatch = patch
            )
        }

    /** Virtual EPROM: synthesized voice at its playback clock, companded to 8-bit DAC levels. */
    internal fun eprom(id: Int, seed: Int = DEFAULT_SEED, checkCancelled: () -> Unit = {}): FloatArray {
        val model = requireNotNull(models[requireNotNull(source(id))])
        val voiceSeed = OldMachineSynth.voiceSeed(model, seed, DEFAULT_SEED)
        fun synthesize(): FloatArray {
            // Models are calibrated on the bank voice after its leading-silence trim: no trim here.
            val signal = OldMachineSynth.render(model, voiceSeed, checkCancelled)
            return FloatArray(signal.size) { OberheimEprom.decode(OberheimEprom.encode(signal[it])) }
        }
        return if (seed == DEFAULT_SEED) rendered.computeIfAbsent(id) { synthesize() } else synthesize()
    }

    fun clock(id: Int): Int = requireNotNull(models[requireNotNull(source(id))]).clock

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val family = requireNotNull(info(patch.presetId)).familyId
        val dac = eprom(patch.presetId, patch.seed, checkCancelled)
        return OberheimSampleBank.reconstruct(dac, clock(patch.presetId), family, patch, sampleRate, checkCancelled)
    }
}
