package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

/** Bundled public-domain Roland TR-505 PCM voice samples. */
internal object Tr505SampleBank {
    const val FIRST_ID = 232
    const val VOICE_COUNT = 16
    const val MACHINE = 7
    const val PLAYBACK_HZ = 25_000

    private data class Voice(
        val id: Int,
        val name: String,
        val resource: String,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice?,
        val nominalDecayMs: Float
    )

    private val voices = listOf(
        Voice(232, "TR-505 KICK", "tr505-kick.wav", 0, 0, DrumVoice.KICK, 180f),
        Voice(233, "TR-505 TIMBAL", "tr505-timbal.wav", 2, 5, DrumVoice.PERC, 330f),
        Voice(234, "TR-505 SNARE", "tr505-snare.wav", 1, 0, DrumVoice.SNARE, 220f),
        Voice(235, "TR-505 HANDCLAP", "tr505-clap.wav", 4, 7, DrumVoice.CLAP, 190f),
        Voice(236, "TR-505 CLOSED HI-HAT", "tr505-hihat-closed.wav", 3, 1, DrumVoice.CLOSED_HAT, 80f),
        Voice(237, "TR-505 RIMSHOT", "tr505-rim.wav", 7, 7, DrumVoice.RIMSHOT, 120f),
        Voice(238, "TR-505 OPEN HI-HAT", "tr505-hihat-open.wav", 3, 1, DrumVoice.OPEN_HAT, 900f),
        Voice(239, "TR-505 RIDE", "tr505-ride.wav", 3, 8, DrumVoice.CYMBAL, 1600f),
        Voice(240, "TR-505 TOM HIGH", "tr505-tom-h.wav", 2, 5, DrumVoice.TOM, 300f),
        Voice(241, "TR-505 TOM MID", "tr505-tom-m.wav", 2, 5, DrumVoice.TOM, 350f),
        Voice(242, "TR-505 TOM LOW", "tr505-tom-l.wav", 2, 5, DrumVoice.TOM, 420f),
        Voice(243, "TR-505 COWBELL HIGH", "tr505-cowb-h.wav", 5, 6, DrumVoice.COWBELL, 220f),
        Voice(244, "TR-505 COWBELL LOW", "tr505-cowb-l.wav", 5, 6, DrumVoice.COWBELL, 240f),
        Voice(245, "TR-505 CONGA HIGH", "tr505-conga-h.wav", 2, 4, DrumVoice.PERC, 260f),
        Voice(246, "TR-505 CONGA LOW", "tr505-conga-l.wav", 2, 4, DrumVoice.PERC, 430f),
        Voice(247, "TR-505 CRASH", "tr505-crash.wav", 3, 8, DrumVoice.CYMBAL, 2400f)
    )

    private val voiceLookup = voices.associateBy { it.id }
    private val samples = ConcurrentHashMap<Int, FloatArray>()

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Voice? = voiceLookup[id]

    fun info(id: Int): VintagePresetInfo? = voice(id)?.let {
        VintagePresetInfo(
            id = it.id,
            name = it.name,
            padLabel = it.name.removePrefix("TR-505 "),
            machineId = MACHINE,
            familyId = it.family,
            muteGroup = it.muteGroup,
            nominalHz = 0f,
            nominalDecayMs = it.nominalDecayMs
        )
    }

    fun drumVoice(id: Int): DrumVoice? = voice(id)?.drumVoice

    fun generateKit(activePadIndices: Set<Int>, checkCancelled: () -> Unit): List<KitPad> =
        voices.mapIndexed { index, voice ->
            checkCancelled()
            val patch = VintageDrumPatch(presetId = voice.id, machineId = MACHINE, level = 1f)
            KitPad(
                padIndex = index,
                name = "505 ${voice.name.removePrefix("TR-505 ")}",
                pcm = if (index in activePadIndices) {
                    VintageDrumSynth.render(patch, checkCancelled = checkCancelled)
                } else ShortArray(0),
                muteGroup = voice.muteGroup,
                vintageDrumPatch = patch
            )
        }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val voice = requireNotNull(voice(patch.presetId))
        val source = samples.computeIfAbsent(voice.id) {
            val path = "/old/tr505/${voice.resource}"
            val bytes = checkNotNull(javaClass.getResourceAsStream(path)) {
                "Missing Roland TR-505 sample: $path"
            }.use { stream ->
                checkNotNull(WavFileDecoder.readRiff(stream, 256 * 1024, checkCancelled)) {
                    "Invalid Roland TR-505 WAV: $path"
                }
            }
            val wav = checkNotNull(WavFileDecoder.decodeAtSourceRate(bytes, checkCancelled)) {
                "Invalid Roland TR-505 WAV: $path"
            }
            check(wav.channels == 1 && wav.sampleRate == 44_100) {
                "Unexpected TR-505 WAV format: $path"
            }
            FloatArray(wav.pcmData.size) { i ->
                if ((i and 4095) == 0) checkCancelled()
                val signed = wav.pcmData[i] / 32768f
                ((signed * 128f).roundToInt().coerceIn(-128, 127) / 128f).coerceIn(-1f, 1f)
            }
        }
        val tunedClock = (PLAYBACK_HZ * 2.0.pow(patch.pitchSemitones / 12.0)).roundToInt()
        val nativeSource = WavFileDecoder.resampleFloat(
            source, 1, 44_100, tunedClock, checkCancelled
        )
        val audio = WavFileDecoder.resampleFloat(
            nativeSource, 1, tunedClock, sampleRate, checkCancelled
        )
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val level = patch.level * minOf(0.98f, 0.98f / peak)

        val release = if (voice.drumVoice == DrumVoice.CLOSED_HAT) {
            val resistance = 10.125 + 50 * patch.decayScale
            resistance / (1000.0 + resistance)
        } else 1.0
        if (release >= 0.999) {
            return OfflineFloatAdmission.floats(audio.size) { audio[it] * level }
        }
        val holdFrames = sampleRate / 200
        val decay = exp(-1.0 / (release * sampleRate)).toFloat()
        var gain = level
        return OfflineFloatAdmission.floats(audio.size) { index ->
            if (index >= holdFrames) gain *= decay
            audio[index] * gain
        }
    }
}
