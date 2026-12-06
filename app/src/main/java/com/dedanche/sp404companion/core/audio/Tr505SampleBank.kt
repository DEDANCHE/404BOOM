package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Bundled Roland TR-505 (1986) IC11 ROM voice bank.
 * Fixed native 25,000 Hz 8-bit unsigned PCM playback with authentic 8-channel TDM mute groups.
 */
internal object Tr505SampleBank {
    const val FIRST_ID = Rx5SampleBank.FIRST_ID + Rx5SampleBank.VOICE_COUNT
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
        Voice(316, "TR-505 BASS DRUM", "505 BASS DRUM", "05_Bass_Drum.wav", 0, 0, DrumVoice.KICK, 81f),
        Voice(317, "TR-505 CONGA LOW", "505 CONGA LOW", "06_Low_Conga.wav", 2, 4, DrumVoice.PERC, 163f),
        Voice(318, "TR-505 SNARE", "505 SNARE", "07_Snare_Drum.wav", 1, 0, DrumVoice.SNARE, 163f),
        Voice(319, "TR-505 HAND CLAP", "505 HAND CLAP", "09_Hand_Clap.wav", 4, 6, DrumVoice.CLAP, 161f),
        Voice(320, "TR-505 CLOSED HH", "505 CLOSED HH", "16_Closed_HiHat.wav", 3, 1, DrumVoice.CLOSED_HAT, 184f),
        Voice(321, "TR-505 TIMBALE", "505 TIMBALE", "01_Timbale.wav", 2, 3, DrumVoice.PERC, 327f),
        Voice(322, "TR-505 OPEN HH", "505 OPEN HH", "15_Open_HiHat.wav", 3, 1, DrumVoice.OPEN_HAT, 325f),
        Voice(323, "TR-505 RIM SHOT", "505 RIM SHOT", "11_Rim_Shot.wav", 7, 6, DrumVoice.RIMSHOT, 82f),
        Voice(324, "TR-505 TOM HIGH", "505 TOM HIGH", "03_High_Tom.wav", 2, 3, DrumVoice.TOM, 326f),
        Voice(325, "TR-505 TOM MID", "505 TOM MID", "04_Mid_Tom.wav", 2, 3, DrumVoice.TOM, 325f),
        Voice(326, "TR-505 TOM LOW", "505 TOM LOW", "02_Low_Tom.wav", 2, 3, DrumVoice.TOM, 322f),
        Voice(327, "TR-505 COWBELL HI", "505 COWBELL HI", "12_High_Cowbell.wav", 5, 5, DrumVoice.COWBELL, 163f),
        Voice(328, "TR-505 CONGA HIGH", "505 CONGA HIGH", "08_High_Conga.wav", 2, 4, DrumVoice.PERC, 123f),
        Voice(329, "TR-505 COWBELL LO", "505 COWBELL LO", "10_Low_Cowbell.wav", 5, 5, DrumVoice.COWBELL, 163f),
        Voice(330, "TR-505 RIDE", "505 RIDE", "14_Ride_Cymbal.wav", 3, 2, DrumVoice.CYMBAL, 654f),
        Voice(331, "TR-505 CRASH", "505 CRASH", "13_Crash_Cymbal.wav", 3, 2, DrumVoice.CYMBAL, 1291f)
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
        val audio = WavFileDecoder.resampleFloat(source, 1, PLAYBACK_HZ, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio
        val expDecayMs = when (v.id) {
            317 -> 135f
            321 -> 200f
            324, 325, 326 -> 220f
            322 -> 160f
            331 -> 520f
            else -> 0f
        }
        val expHoldMs = when (v.id) {
            317 -> 15f
            321 -> 18f
            324, 325, 326 -> 20f
            331 -> 18f
            322 -> 10f
            else -> 8f
        }
        val dacProfile = when (v.family) {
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
                cutoffHz = when (v.id) {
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
        val voiceTrim = when (v.family) {
            2 -> 0.76f // Toms/Congas/Timbale sit hot in the raw TR-505 ROM
            0 -> 0.86f
            3 -> if (v.drumVoice == DrumVoice.CYMBAL && v.id == 331) 0.74f else 0.94f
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
