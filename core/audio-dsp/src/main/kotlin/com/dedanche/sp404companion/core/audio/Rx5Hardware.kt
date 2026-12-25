package com.dedanche.sp404companion.core.audio

import kotlin.math.abs

/**
 * Yamaha RX5 (1986) voice metadata and 32 kHz DAC reconstruction
 * (Kit A standard: 0..15, Kit B Heavy/E-Tom: 16..31, Kit C Latin/Perc: 32..47).
 */
object Rx5Hardware {
    const val FIRST_ID = 0
    const val VOICE_COUNT = 48
    const val MACHINE = 24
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
        // Kit A (Standard Factory Kit)
        Voice(0, "RX5 BASS DRUM 1", "RX5 BD 1", 0, 0, DrumVoice.KICK, 55f),
        Voice(1, "RX5 BASS DRUM 2", "RX5 BD 2", 0, 0, DrumVoice.KICK, 140f),
        Voice(2, "RX5 SNARE 1", "RX5 SD 1", 1, 0, DrumVoice.SNARE, 177f),
        Voice(3, "RX5 HAND CLAP", "RX5 CLAP", 4, 0, DrumVoice.CLAP, 139f),
        Voice(4, "RX5 CLOSED HH", "RX5 CHH", 3, 1, DrumVoice.CLOSED_HAT, 104f),
        Voice(5, "RX5 SNARE 2", "RX5 SD 2", 1, 0, DrumVoice.SNARE, 310f),
        Voice(6, "RX5 OPEN HH", "RX5 OHH", 3, 1, DrumVoice.OPEN_HAT, 707f),
        Voice(7, "RX5 RIM SHOT", "RX5 RIM", 7, 0, DrumVoice.RIMSHOT, 139f),
        Voice(8, "RX5 TOM HIGH", "RX5 TOM HI", 2, 3, DrumVoice.TOM, 196f),
        Voice(9, "RX5 TOM MID", "RX5 TOM MID", 2, 3, DrumVoice.TOM, 198f),
        Voice(10, "RX5 TOM LOW", "RX5 TOM LO", 2, 3, DrumVoice.TOM, 199f),
        Voice(11, "RX5 COWBELL", "RX5 COWBELL", 5, 0, DrumVoice.COWBELL, 180f),
        Voice(12, "RX5 SHAKER", "RX5 SHAKER", 6, 0, DrumVoice.SHAKER, 87f),
        Voice(13, "RX5 TAMBOURINE", "RX5 TAMB", 6, 0, DrumVoice.SHAKER, 235f),
        Voice(14, "RX5 RIDE", "RX5 RIDE", 3, 2, DrumVoice.CYMBAL, 791f),
        Voice(15, "RX5 CRASH", "RX5 CRASH", 3, 2, DrumVoice.CYMBAL, 856f),
        // Kit B (Heavy / E-Tom / FX)
        Voice(16, "RX5 HEAVY BD 1", "RX5 HVY BD1", 0, 0, DrumVoice.KICK, 165f),
        Voice(17, "RX5 HEAVY BD 2", "RX5 HVY BD2", 0, 0, DrumVoice.KICK, 303f),
        Voice(18, "RX5 HEAVY SD 1", "RX5 HVY SD1", 1, 0, DrumVoice.SNARE, 240f),
        Voice(19, "RX5 CLAPS", "RX5 CLAPS", 4, 0, DrumVoice.CLAP, 127f),
        Voice(20, "RX5 PEDAL HH", "RX5 PHH", 3, 1, DrumVoice.CLOSED_HAT, 89f),
        Voice(21, "RX5 HEAVY SD 2", "RX5 HVY SD2", 1, 0, DrumVoice.SNARE, 209f),
        Voice(22, "RX5 CHINA", "RX5 CHINA", 3, 2, DrumVoice.CYMBAL, 902f),
        Voice(23, "RX5 RIM SHOT 1", "RX5 RIM 1", 7, 0, DrumVoice.RIMSHOT, 62f),
        Voice(24, "RX5 E-TOM 1", "RX5 ETOM 1", 2, 3, DrumVoice.TOM, 187f),
        Voice(25, "RX5 E-TOM 2", "RX5 ETOM 2", 2, 3, DrumVoice.TOM, 168f),
        Voice(26, "RX5 E-TOM 3", "RX5 ETOM 3", 2, 3, DrumVoice.TOM, 180f),
        Voice(27, "RX5 E-TOM 4", "RX5 ETOM 4", 2, 3, DrumVoice.TOM, 205f),
        Voice(28, "RX5 COWBELL 2", "RX5 CB 2", 5, 0, DrumVoice.COWBELL, 89f),
        Voice(29, "RX5 FM PERC", "RX5 FM PERC", 5, 0, DrumVoice.PERC, 247f),
        Voice(30, "RX5 CONGA LOW", "RX5 CONGA", 2, 0, DrumVoice.TOM, 222f),
        Voice(31, "RX5 RIDE CUP", "RX5 CUP", 3, 2, DrumVoice.CYMBAL, 590f),
        // Kit C (Latin & Percussion)
        Voice(32, "RX5 TIMPANI", "RX5 TIMPANI", 2, 0, DrumVoice.TOM, 407f),
        Voice(33, "RX5 HEAVY TOM 1", "RX5 HVY TOM", 2, 3, DrumVoice.TOM, 275f),
        Voice(34, "RX5 CONGA HI 1", "RX5 CONGA H1", 2, 0, DrumVoice.TOM, 78f),
        Voice(35, "RX5 CONGA HI 2", "RX5 CONGA H2", 2, 0, DrumVoice.TOM, 157f),
        Voice(36, "RX5 CASTANET", "RX5 CASTNT", 7, 0, DrumVoice.RIMSHOT, 19f),
        Voice(37, "RX5 BONGO HI", "RX5 BONGO H", 2, 0, DrumVoice.TOM, 73f),
        Voice(38, "RX5 BONGO LO", "RX5 BONGO L", 2, 0, DrumVoice.TOM, 103f),
        Voice(39, "RX5 WHISTLE", "RX5 WHISTL", 5, 0, DrumVoice.PERC, 392f),
        Voice(40, "RX5 TIMBALE HI", "RX5 TIMB H", 2, 3, DrumVoice.TOM, 181f),
        Voice(41, "RX5 TIMBALE LO", "RX5 TIMB L", 2, 3, DrumVoice.TOM, 170f),
        Voice(42, "RX5 CUICA", "RX5 CUICA", 2, 0, DrumVoice.PERC, 118f),
        Voice(43, "RX5 AGOGO LO", "RX5 AGOGO L", 5, 0, DrumVoice.PERC, 162f),
        Voice(44, "RX5 AGOGO HI", "RX5 AGOGO H", 5, 0, DrumVoice.PERC, 141f),
        Voice(45, "RX5 GLASS FX", "RX5 GLASS", 5, 0, DrumVoice.PERC, 195f),
        Voice(46, "RX5 FM PERC 2", "RX5 FMP 2", 5, 0, DrumVoice.PERC, 194f),
        Voice(47, "RX5 MALLET CRASH", "RX5 MLT CRS", 3, 2, DrumVoice.CYMBAL, 1132f)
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
        // References are full hardware-enveloped Yamaha RX5 outputs: apply crisp 32 kHz
        // anti-imaging DAC reconstruction with the RX5's punchy upper-mid sheen.
        val dacProfile = when (family) {
            0 -> VintageDacDsp.DacProfile(
                cutoffHz = 12_800f,
                poles = 2,
                resonance = 0.03f,
                drive = 0.045f,
                eqFreqHz = 82f,
                eqGainDb = 0.9f,
                eqQ = 0.85f
            )
            1 -> VintageDacDsp.DacProfile(
                cutoffHz = 14_400f,
                poles = 2,
                resonance = 0.025f,
                drive = 0.035f,
                eqFreqHz = 3_400f,
                eqGainDb = 0.7f,
                eqQ = 0.9f
            )
            2 -> VintageDacDsp.DacProfile(
                cutoffHz = 4_200f,
                envSweepHz = 9_800f,
                envDecayMs = 22f,
                poles = 2,
                resonance = 0.02f,
                drive = 0.025f
            )
            3 -> VintageDacDsp.DacProfile(
                cutoffHz = 15_000f,
                poles = 2,
                resonance = 0.015f,
                drive = 0.02f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = 13_600f,
                poles = 2,
                resonance = 0.02f,
                drive = 0.03f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)
        val voiceTrim = when (family) {
            0 -> 0.90f
            2 -> 0.84f
            3 -> if (drumVoice == DrumVoice.CYMBAL && (voiceId == 15 || voiceId == 22 || voiceId == 47)) 0.78f else 0.92f
            else -> 0.90f
        }
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val headroom = if (peak * voiceTrim > 0.94f) 0.94f / peak else voiceTrim
        val gain = patch.level * headroom
        val out = OfflineFloatAdmission.floats(audio.size) { audio[it] * gain }
        VintageDacDsp.applyCosineEdgeFadesInPlace(out, sampleRate, attackFadeMs = 0.4f, releaseFadeMs = 3.5f)
        return out
    }
}
