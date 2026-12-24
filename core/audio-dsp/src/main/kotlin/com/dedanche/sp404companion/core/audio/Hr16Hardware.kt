package com.dedanche.sp404companion.core.audio

import kotlin.math.abs

/** Alesis HR-16 (1987) voice metadata and 32 kHz DAC reconstruction. */
object Hr16Hardware {
    const val FIRST_ID = 0
    const val VOICE_COUNT = 16
    const val MACHINE = 23
    const val PLAYBACK_HZ = 32_000

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice? = null,
        val nominalDecayMs: Float = 220f
    )

    // Standard 16-pad SP-404 layout matching VintageDrumSynth:
    // 0=Kick1, 1=Kick2, 2=Snare1, 3=Clap, 4=CHH, 5=Snare2, 6=OHH, 7=Rim,
    // 8=HiTom, 9=MidTom, 10=LoTom, 11=Cowbell, 12=Shaker, 13=Tamb, 14=Ride, 15=Crash.
    // Mute groups: 0=independent, 1=HH choke, 2=Ride/Crash, 3=Toms.
    private val voices = listOf(
        Voice(0, "HR-16 BASS DRUM 1", "HR16 BD 1", 0, 0, DrumVoice.KICK, 316f),
        Voice(1, "HR-16 BASS DRUM 2", "HR16 BD 2", 0, 0, DrumVoice.KICK, 340f),
        Voice(2, "HR-16 SNARE 1", "HR16 SD 1", 1, 0, DrumVoice.SNARE, 319f),
        Voice(3, "HR-16 HAND CLAP", "HR16 CLAP", 4, 0, DrumVoice.CLAP, 195f),
        Voice(4, "HR-16 CLOSED HH", "HR16 CHH", 3, 1, DrumVoice.CLOSED_HAT, 91f),
        Voice(5, "HR-16 SNARE 2", "HR16 SD 2", 1, 0, DrumVoice.SNARE, 403f),
        Voice(6, "HR-16 OPEN HH", "HR16 OHH", 3, 1, DrumVoice.OPEN_HAT, 726f),
        Voice(7, "HR-16 RIM SHOT", "HR16 RIM", 7, 0, DrumVoice.RIMSHOT, 149f),
        Voice(8, "HR-16 TOM HIGH", "HR16 TOM HI", 2, 3, DrumVoice.TOM, 775f),
        Voice(9, "HR-16 TOM MID", "HR16 TOM MID", 2, 3, DrumVoice.TOM, 764f),
        Voice(10, "HR-16 TOM LOW", "HR16 TOM LO", 2, 3, DrumVoice.TOM, 625f),
        Voice(11, "HR-16 COWBELL", "HR16 COWBELL", 5, 0, DrumVoice.COWBELL, 176f),
        Voice(12, "HR-16 SHAKER", "HR16 SHAKER", 6, 0, DrumVoice.SHAKER, 218f),
        Voice(13, "HR-16 TAMBOURINE", "HR16 TAMB", 6, 0, DrumVoice.SHAKER, 293f),
        Voice(14, "HR-16 RIDE", "HR16 RIDE", 3, 2, DrumVoice.CYMBAL, 683f),
        Voice(15, "HR-16 CRASH", "HR16 CRASH", 3, 2, DrumVoice.CYMBAL, 1703f)
    )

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

    fun family(id: Int): Int = voice(id)?.family ?: -1

    fun clock(id: Int): Int = PLAYBACK_HZ

    fun reconstruct(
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
        // References are already full hardware-enveloped Alesis HR-16 outputs: apply clean 32 kHz
        // anti-imaging DAC reconstruction without double-decay VCA.
        val dacProfile = when (family) {
            0 -> VintageDacDsp.DacProfile(
                cutoffHz = 13_400f,
                poles = 2,
                resonance = 0.025f,
                drive = 0.04f,
                eqFreqHz = 78f,
                eqGainDb = 0.7f,
                eqQ = 0.85f
            )
            1 -> VintageDacDsp.DacProfile(
                cutoffHz = 14_200f,
                poles = 2,
                resonance = 0.02f,
                drive = 0.03f,
                eqFreqHz = 3_100f,
                eqGainDb = 0.5f,
                eqQ = 0.9f
            )
            2 -> VintageDacDsp.DacProfile(
                cutoffHz = 3_800f,
                envSweepHz = 10_200f,
                envDecayMs = 24f,
                poles = 2,
                resonance = 0.015f,
                drive = 0.02f
            )
            3 -> VintageDacDsp.DacProfile(
                cutoffHz = 14_800f,
                poles = 2,
                resonance = 0.01f,
                drive = 0.015f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = 13_800f,
                poles = 2,
                resonance = 0.015f,
                drive = 0.025f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)
        val voiceTrim = when (family) {
            0 -> 0.88f
            2 -> 0.80f
            3 -> if (drumVoice == DrumVoice.CYMBAL && voiceId == 15) 0.76f else 0.92f
            else -> 0.90f
        }
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val headroom = if (peak * voiceTrim > 0.94f) 0.94f / peak else voiceTrim
        val gain = patch.level * headroom
        val out = OfflineFloatAdmission.floats(audio.size) { audio[it] * gain }
        VintageDacDsp.applyCosineEdgeFadesInPlace(out, sampleRate, attackFadeMs = 0.5f, releaseFadeMs = 4.0f)
        return out
    }
}
