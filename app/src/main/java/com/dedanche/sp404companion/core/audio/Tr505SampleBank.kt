package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Bundled Roland TR-505 (1986) IC11 ROM voice bank.
 * Fixed native 25,000 Hz 8-bit unsigned PCM playback with authentic 8-channel TDM mute groups.
 */
internal object Tr505SampleBank {
    const val FIRST_ID = 316
    const val VOICE_COUNT = 16
    const val MACHINE = 8
    const val PLAYBACK_HZ = 25_000

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val resource: String,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice? = null,
        val nominalDecayMs: Float = 160f
    )

    // Standard 16-pad layout with authentic TR-505 Owner's Manual mute groups:
    // 0=independent (BD, SD), 1=CHH/OHH, 2=Crash/Ride, 3=Toms+Timbale, 4=Congas, 5=Cowbells, 6=Rim/Clap.
    private val voices = listOf(
        Voice(316, "TR-505 BASS DRUM", "505 BASS DRUM", "9260431556.dtc", 0, 0, DrumVoice.KICK, 81f),
        Voice(317, "TR-505 CONGA LOW", "505 CONGA LOW", "4942605961.dtc", 2, 4, DrumVoice.PERC, 163f),
        Voice(318, "TR-505 SNARE", "505 SNARE", "2130071045.dtc", 1, 0, DrumVoice.SNARE, 163f),
        Voice(319, "TR-505 HAND CLAP", "505 HAND CLAP", "5265905551.dtc", 4, 6, DrumVoice.CLAP, 161f),
        Voice(320, "TR-505 CLOSED HH", "505 CLOSED HH", "3227370188.dtc", 3, 1, DrumVoice.CLOSED_HAT, 184f),
        Voice(321, "TR-505 TIMBALE", "505 TIMBALE", "8782538977.dtc", 2, 3, DrumVoice.PERC, 327f),
        Voice(322, "TR-505 OPEN HH", "505 OPEN HH", "7365802322.dtc", 3, 1, DrumVoice.OPEN_HAT, 325f),
        Voice(323, "TR-505 RIM SHOT", "505 RIM SHOT", "2375283542.dtc", 7, 6, DrumVoice.RIMSHOT, 82f),
        Voice(324, "TR-505 TOM HIGH", "505 TOM HIGH", "3077090591.dtc", 2, 3, DrumVoice.TOM, 326f),
        Voice(325, "TR-505 TOM MID", "505 TOM MID", "7178479115.dtc", 2, 3, DrumVoice.TOM, 325f),
        Voice(326, "TR-505 TOM LOW", "505 TOM LOW", "3466169793.dtc", 2, 3, DrumVoice.TOM, 322f),
        Voice(327, "TR-505 COWBELL HI", "505 COWBELL HI", "7464761649.dtc", 5, 5, DrumVoice.COWBELL, 163f),
        Voice(328, "TR-505 CONGA HIGH", "505 CONGA HIGH", "8881047705.dtc", 2, 4, DrumVoice.PERC, 123f),
        Voice(329, "TR-505 COWBELL LO", "505 COWBELL LO", "9500457257.dtc", 5, 5, DrumVoice.COWBELL, 163f),
        Voice(330, "TR-505 RIDE", "505 RIDE", "1158580836.dtc", 3, 2, DrumVoice.CYMBAL, 654f),
        Voice(331, "TR-505 CRASH", "505 CRASH", "1413894291.dtc", 3, 2, DrumVoice.CYMBAL, 1291f)
    )

    private val samples = ConcurrentHashMap<Int, FloatArray>()

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Voice? = voices.getOrNull(id - FIRST_ID)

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

    internal fun family(id: Int): Int = voice(id)?.family ?: -1

    internal fun clock(id: Int): Int = PLAYBACK_HZ

    fun generateKit(activePadIndices: Set<Int>, checkCancelled: () -> Unit): List<KitPad> =
        voices.mapIndexed { index, voice ->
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
            val path = "/old/tr505/${v.resource}"
            val bytes = checkNotNull(javaClass.getResourceAsStream(path)) {
                "Missing Roland TR-505 sample: $path"
            }.use {
                checkNotNull(WavFileDecoder.readRiff(it, 64 * 1024, checkCancelled)) {
                    "Invalid Roland TR-505 WAV: $path"
                }
            }
            val wav = checkNotNull(WavFileDecoder.decodeAtSourceRate(bytes, checkCancelled)) {
                "Invalid Roland TR-505 WAV: $path"
            }
            check(wav.channels == 1 && wav.sampleRate == PLAYBACK_HZ) {
                "Unexpected TR-505 WAV format: $path"
            }
            FloatArray(wav.pcmData.size) { wav.pcmData[it] / 32768f }
        }
        return reconstruct(source, v.id, v.family, v.drumVoice, patch, sampleRate, checkCancelled)
    }

    /** Shared TR-505 clock/DAC reconstruction for the sample and pure-synthesis banks. */
    internal fun reconstruct(
        dac: FloatArray,
        voiceId: Int,
        family: Int,
        drumVoice: DrumVoice?,
        patch: VintageDrumPatch,
        sampleRate: Int,
        checkCancelled: () -> Unit
    ): FloatArray {
        val audio = WavFileDecoder.resampleFloat(dac, 1, PLAYBACK_HZ, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio
        val expDecayMs = when (voiceId) {
            317 -> 135f
            321 -> 200f
            324, 325, 326 -> 220f
            322 -> 160f
            331 -> 520f
            else -> 0f
        }
        val expHoldMs = when (voiceId) {
            317 -> 15f
            321 -> 18f
            324, 325, 326 -> 20f
            331 -> 18f
            322 -> 10f
            else -> 8f
        }
        val dacProfile = when (family) {
            0 -> VintageDacDsp.DacProfile(
                cutoffHz = 8_800f,
                poles = 2,
                resonance = 0.04f,
                drive = 0.09f,
                asymmetry = 0.02f,
                eqFreqHz = 95f,
                eqGainDb = 1.0f,
                eqQ = 0.9f
            )
            2 -> VintageDacDsp.DacProfile(
                cutoffHz = when (voiceId) {
                    324, 325, 326 -> 1_050f
                    321 -> 1_650f
                    317 -> 1_750f
                    else -> 2_300f
                },
                envSweepHz = 7_000f,
                envDecayMs = 20f,
                poles = 4,
                resonance = 0.02f,
                drive = 0.01f,
                expVcaDecayMs = expDecayMs,
                expVcaHoldMs = expHoldMs
            )
            3 -> VintageDacDsp.DacProfile(
                cutoffHz = 10_800f,
                poles = 2,
                resonance = 0.02f,
                drive = 0.06f,
                expVcaDecayMs = expDecayMs,
                expVcaHoldMs = expHoldMs
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = 9_400f,
                poles = 2,
                resonance = 0.04f,
                drive = 0.08f,
                asymmetry = 0.015f,
                expVcaDecayMs = expDecayMs,
                expVcaHoldMs = expHoldMs
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)
        val voiceTrim = when (family) {
            2 -> 0.76f // Toms/Congas/Timbale sit hot in the raw TR-505 ROM
            0 -> 0.86f
            3 -> if (drumVoice == DrumVoice.CYMBAL && voiceId == 331) 0.74f else 0.94f
            else -> 0.90f
        }
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val headroom = if (peak * voiceTrim > 0.94f) 0.94f / peak else voiceTrim
        val gain = patch.level * headroom
        val out = OfflineFloatAdmission.floats(audio.size) { audio[it] * gain }
        VintageDacDsp.applyCosineEdgeFadesInPlace(out, sampleRate, attackFadeMs = 0.6f, releaseFadeMs = 4.0f)
        return out
    }
}
