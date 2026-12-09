package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Bundled Roland TR-727 (1985) Latin percussion sample bank.
 * Clean hardware captures at 44,100 Hz with authentic 10-fader mute groups and fixed clocks.
 */
internal object Tr727SampleBank {
    const val FIRST_ID = Tr707SampleBank.FIRST_ID + Tr707SampleBank.VOICE_COUNT
    const val VOICE_COUNT = 15
    const val MACHINE = 4
    const val SOURCE_HZ = 44_100

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val resource: String,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice? = null,
        val nominalDecayMs: Float = 200f
    )

    private val bongoHi = Voice(352, "TR-727 HI BONGO", "727 BONGO HI", "3863732489.dtc", 2, 2, DrumVoice.PERC, 177f)

    private val slots: List<Voice> = listOf(
        Voice(347, "TR-727 LOW CONGA", "727 CONGA LO", "4483254835.dtc", 2, 0, DrumVoice.PERC, 327f),
        Voice(348, "TR-727 LOW BONGO", "727 BONGO LO", "3745381641.dtc", 2, 2, DrumVoice.PERC, 165f),
        Voice(349, "TR-727 HI CONGA OPEN", "727 CONGA OP", "4702138576.dtc", 2, 3, DrumVoice.PERC, 163f),
        Voice(350, "TR-727 HI CONGA MUTE", "727 CONGA MT", "8791519991.dtc", 2, 3, DrumVoice.PERC, 145f),
        Voice(351, "TR-727 CABASA", "727 CABASA", "4600779404.dtc", 6, 5, DrumVoice.SHAKER, 157f),
        bongoHi,
        Voice(353, "TR-727 MARACAS", "727 MARACAS", "3153883697.dtc", 6, 5, DrumVoice.SHAKER, 105f),
        bongoHi,
        Voice(354, "TR-727 HI TIMBALE", "727 TIMBAL H", "6916691232.dtc", 2, 0, DrumVoice.TOM, 656f),
        Voice(355, "TR-727 LOW TIMBALE", "727 TIMBAL L", "6546316678.dtc", 2, 0, DrumVoice.TOM, 658f),
        Voice(356, "TR-727 HI AGOGO", "727 AGOGO HI", "6112260019.dtc", 5, 4, DrumVoice.COWBELL, 141f),
        Voice(357, "TR-727 LOW AGOGO", "727 AGOGO LO", "8983715151.dtc", 5, 4, DrumVoice.COWBELL, 164f),
        Voice(358, "TR-727 SHORT WHISTLE", "727 WHISTL S", "4133219330.dtc", 7, 11, DrumVoice.PERC, 139f),
        Voice(359, "TR-727 LONG WHISTLE", "727 WHISTL L", "2260851889.dtc", 7, 11, DrumVoice.PERC, 269f),
        Voice(360, "TR-727 QUIJADA", "727 QUIJADA", "9850260738.dtc", 6, 0, DrumVoice.PERC, 1306f),
        Voice(361, "TR-727 STAR CHIME", "727 STARCHIM", "1910709865.dtc", 3, 0, DrumVoice.CYMBAL, 1313f)
    )

    private val voiceLookup = slots.associateBy { it.id }
    private val samples = ConcurrentHashMap<Int, FloatArray>()

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Voice? = voiceLookup[id]

    fun isEmptyPad(genreName: String, index: Int): Boolean = false

    fun info(id: Int): VintagePresetInfo? = voice(id)?.let { v ->
        VintagePresetInfo(
            v.id,
            v.name,
            v.padLabel,
            MACHINE,
            v.family,
            v.muteGroup,
            0f,
            v.nominalDecayMs
        )
    }

    fun drumVoice(id: Int): DrumVoice? = voice(id)?.drumVoice

    fun generateKit(activePadIndices: Set<Int>, checkCancelled: () -> Unit): List<KitPad> =
        slots.mapIndexed { index, voice ->
            checkCancelled()
            val patch = VintageDrumPatch(presetId = voice.id, machineId = MACHINE, level = 1f)
            KitPad(
                padIndex = index,
                name = voice.padLabel,
                pcm = if (index in activePadIndices) {
                    VintageDrumSynth.render(patch, checkCancelled = checkCancelled)
                } else ShortArray(0),
                muteGroup = voice.muteGroup,
                vintageDrumPatch = patch
            )
        }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val v = requireNotNull(voice(patch.presetId))
        val source = samples.computeIfAbsent(v.id) {
            val path = "/old/tr727/${v.resource}"
            val bytes = checkNotNull(javaClass.getResourceAsStream(path)) {
                "Missing Roland TR-727 sample: $path"
            }.use {
                checkNotNull(WavFileDecoder.readRiff(it, 256 * 1024, checkCancelled)) {
                    "Invalid Roland TR-727 WAV: $path"
                }
            }
            val wav = checkNotNull(WavFileDecoder.decodeAtSourceRate(bytes, checkCancelled)) {
                "Invalid Roland TR-727 WAV: $path"
            }
            check(wav.channels == 1 && wav.sampleRate == SOURCE_HZ) {
                "Unexpected TR-727 WAV format: $path"
            }
            FloatArray(wav.pcmData.size) { wav.pcmData[it] / 32768f }
        }
        val audio = WavFileDecoder.resampleFloat(source, 1, SOURCE_HZ, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio
        val dacProfile = when {
            v.id == 358 || v.id == 359 -> VintageDacDsp.DacProfile(
                cutoffHz = 16_000f,
                poles = 2,
                drive = 0f,
                eqFreqHz = 3_100f,
                eqGainDb = -1.5f,
                eqQ = 1.4f
            )
            v.family == 2 -> VintageDacDsp.DacProfile(
                cutoffHz = 3_400f,
                envSweepHz = 10_000f,
                envDecayMs = 26f,
                poles = 2,
                drive = 0f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = 16_000f,
                poles = 2,
                drive = 0f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val voiceTrim = when (v.id) {
            358 -> 0.74f // Whistle Short
            359 -> 0.62f // Whistle Long
            else -> if (peak in 0.01f..0.48f) minOf(2.0f, 0.72f / peak) else 1f
        }
        val headroom = if (peak * voiceTrim > 0.94f) 0.94f / peak else voiceTrim
        val gain = patch.level * headroom
        val out = OfflineFloatAdmission.floats(audio.size) { audio[it] * gain }
        VintageDacDsp.applyCosineEdgeFadesInPlace(out, sampleRate)
        return out
    }
}
