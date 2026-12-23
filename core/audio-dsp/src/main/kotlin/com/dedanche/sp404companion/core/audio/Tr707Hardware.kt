package com.dedanche.sp404companion.core.audio

import kotlin.math.abs

/** TR-707 (1985) voice metadata and DAC reconstruction. */
object Tr707Hardware {
    const val FIRST_ID = 0
    const val VOICE_COUNT = 16
    const val MACHINE = 20
    const val PLAYBACK_HZ = 25_000

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice? = null,
        val nominalDecayMs: Float = 160f
    )

    // Standard 16-pad SP-404 layout matching VintageDrumSynth:
    // 0=Kick1, 1=Kick2, 2=Snare1, 3=Clap, 4=CHH, 5=Snare2, 6=OHH, 7=Rim,
    // 8=HiTom, 9=MidTom, 10=LoTom, 11=Cowbell, 12=CHH2, 13=Tamb, 14=Ride, 15=Crash.
    // Mute groups: 0=independent, 1=HH choke, 2=Ride/Crash, 3=Toms.
    private val voices = listOf(
        Voice(0, "TR-707 BASS DRUM 1", "707 BD 1", 0, 0, DrumVoice.KICK, 99f),
        Voice(1, "TR-707 BASS DRUM 2", "707 BD 2", 0, 0, DrumVoice.KICK, 104f),
        Voice(2, "TR-707 SNARE 1", "707 SD 1", 1, 0, DrumVoice.SNARE, 140f),
        Voice(3, "TR-707 HAND CLAP", "707 CLAP", 4, 0, DrumVoice.CLAP, 160f),
        Voice(4, "TR-707 CLOSED HH", "707 CHH", 3, 1, DrumVoice.CLOSED_HAT, 100f),
        Voice(5, "TR-707 SNARE 2", "707 SD 2", 1, 0, DrumVoice.SNARE, 144f),
        Voice(6, "TR-707 OPEN HH", "707 OHH", 3, 1, DrumVoice.OPEN_HAT, 326f),
        Voice(7, "TR-707 RIM SHOT", "707 RIM", 7, 0, DrumVoice.RIMSHOT, 69f),
        Voice(8, "TR-707 TOM HIGH", "707 TOM HI", 2, 3, DrumVoice.TOM, 651f),
        Voice(9, "TR-707 TOM MID", "707 TOM MID", 2, 3, DrumVoice.TOM, 660f),
        Voice(10, "TR-707 TOM LOW", "707 TOM LO", 2, 3, DrumVoice.TOM, 655f),
        Voice(11, "TR-707 COWBELL", "707 COWBELL", 5, 0, DrumVoice.COWBELL, 150f),
        Voice(12, "TR-707 CLOSED HH 2", "707 CHH 2", 3, 1, DrumVoice.CLOSED_HAT, 119f),
        Voice(13, "TR-707 TAMBOURINE", "707 TAMB", 6, 0, DrumVoice.SHAKER, 163f),
        Voice(14, "TR-707 RIDE", "707 RIDE", 3, 2, DrumVoice.CYMBAL, 1090f),
        Voice(15, "TR-707 CRASH", "707 CRASH", 3, 2, DrumVoice.CYMBAL, 1244f)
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
        // References are already full hardware-enveloped TR-707 outputs: keep anti-imaging DAC
        // filtering without a double-decay VCA so Toms, Open HH, Ride and Crash ring naturally.
        // The user's VCA (characterA) knob applies manual exponential tightening when desired.
        val dacProfile = when (family) {
            0 -> VintageDacDsp.DacProfile(
                cutoffHz = 9_600f,
                poles = 2,
                resonance = 0.04f,
                drive = 0.07f,
                asymmetry = 0.015f,
                eqFreqHz = 88f,
                eqGainDb = 1.0f,
                eqQ = 0.85f
            )
            1 -> VintageDacDsp.DacProfile(
                cutoffHz = 10_800f,
                poles = 2,
                resonance = 0.03f,
                drive = 0.05f,
                asymmetry = 0.01f,
                eqFreqHz = 2_400f,
                eqGainDb = 0.7f,
                eqQ = 0.9f
            )
            2 -> VintageDacDsp.DacProfile(
                cutoffHz = 2_200f,
                envSweepHz = 8_200f,
                envDecayMs = 26f,
                poles = 2,
                resonance = 0.02f,
                drive = 0.02f
            )
            3 -> VintageDacDsp.DacProfile(
                cutoffHz = 11_800f,
                poles = 2,
                resonance = 0.015f,
                drive = 0.03f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = 10_600f,
                poles = 2,
                resonance = 0.025f,
                drive = 0.04f,
                asymmetry = 0.01f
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
