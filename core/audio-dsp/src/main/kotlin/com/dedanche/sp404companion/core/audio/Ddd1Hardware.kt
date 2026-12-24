package com.dedanche.sp404companion.core.audio

import kotlin.math.abs

/** Korg DDD-1 (1986) voice metadata and 32 kHz DAC reconstruction. */
object Ddd1Hardware {
    const val FIRST_ID = 0
    const val VOICE_COUNT = 16
    const val MACHINE = 22
    const val PLAYBACK_HZ = 32_000

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice? = null,
        val nominalDecayMs: Float = 180f
    )

    // Standard 16-pad SP-404 layout matching VintageDrumSynth:
    // 0=Kick1, 1=Kick2, 2=Snare1, 3=Clap, 4=CHH, 5=Snare2, 6=OHH, 7=Rim,
    // 8=HiTom, 9=MidTom, 10=LoTom, 11=Cowbell, 12=Cabasa, 13=Tamb, 14=Ride, 15=Crash.
    // Mute groups: 0=independent, 1=HH choke, 2=Ride/Crash, 3=Toms.
    private val voices = listOf(
        Voice(0, "DDD-1 BASS DRUM 1", "DDD1 BD 1", 0, 0, DrumVoice.KICK, 128f),
        Voice(1, "DDD-1 BASS DRUM 2", "DDD1 BD 2", 0, 0, DrumVoice.KICK, 102f),
        Voice(2, "DDD-1 SNARE 1", "DDD1 SD 1", 1, 0, DrumVoice.SNARE, 200f),
        Voice(3, "DDD-1 HAND CLAP", "DDD1 CLAP", 4, 0, DrumVoice.CLAP, 127f),
        Voice(4, "DDD-1 CLOSED HH", "DDD1 CHH", 3, 1, DrumVoice.CLOSED_HAT, 147f),
        Voice(5, "DDD-1 SNARE 2", "DDD1 SD 2", 1, 0, DrumVoice.SNARE, 313f),
        Voice(6, "DDD-1 OPEN HH", "DDD1 OHH", 3, 1, DrumVoice.OPEN_HAT, 817f),
        Voice(7, "DDD-1 RIM SHOT", "DDD1 RIM", 7, 0, DrumVoice.RIMSHOT, 53f),
        Voice(8, "DDD-1 TOM HIGH", "DDD1 TOM HI", 2, 3, DrumVoice.TOM, 503f),
        Voice(9, "DDD-1 TOM MID", "DDD1 TOM MID", 2, 3, DrumVoice.TOM, 787f),
        Voice(10, "DDD-1 TOM LOW", "DDD1 TOM LO", 2, 3, DrumVoice.TOM, 551f),
        Voice(11, "DDD-1 COWBELL", "DDD1 COWBELL", 5, 0, DrumVoice.COWBELL, 150f),
        Voice(12, "DDD-1 CABASA", "DDD1 CABASA", 6, 0, DrumVoice.SHAKER, 132f),
        Voice(13, "DDD-1 TAMBOURINE", "DDD1 TAMB", 6, 0, DrumVoice.SHAKER, 204f),
        Voice(14, "DDD-1 RIDE", "DDD1 RIDE", 3, 2, DrumVoice.CYMBAL, 1095f),
        Voice(15, "DDD-1 CRASH", "DDD1 CRASH", 3, 2, DrumVoice.CYMBAL, 1239f)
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
        // References are already full hardware-enveloped Korg DDD-1 outputs: apply crisp 32 kHz
        // anti-imaging DAC reconstruction without double-decay VCA.
        val dacProfile = when (family) {
            0 -> VintageDacDsp.DacProfile(
                cutoffHz = 12_800f,
                poles = 2,
                resonance = 0.03f,
                drive = 0.05f,
                asymmetry = 0.01f,
                eqFreqHz = 82f,
                eqGainDb = 0.8f,
                eqQ = 0.85f
            )
            1 -> VintageDacDsp.DacProfile(
                cutoffHz = 13_600f,
                poles = 2,
                resonance = 0.025f,
                drive = 0.04f,
                eqFreqHz = 2_800f,
                eqGainDb = 0.6f,
                eqQ = 0.9f
            )
            2 -> VintageDacDsp.DacProfile(
                cutoffHz = 3_400f,
                envSweepHz = 9_600f,
                envDecayMs = 24f,
                poles = 2,
                resonance = 0.02f,
                drive = 0.02f
            )
            3 -> VintageDacDsp.DacProfile(
                cutoffHz = 14_500f,
                poles = 2,
                resonance = 0.015f,
                drive = 0.02f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = 13_200f,
                poles = 2,
                resonance = 0.02f,
                drive = 0.03f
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
