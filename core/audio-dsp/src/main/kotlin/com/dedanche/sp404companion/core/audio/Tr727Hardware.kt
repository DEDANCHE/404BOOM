package com.dedanche.sp404companion.core.audio

import kotlin.math.abs

/** TR-727 (1985) Latin percussion voice metadata and DAC reconstruction. */
object Tr727Hardware {
    const val FIRST_ID = 0
    const val VOICE_COUNT = 16
    const val MACHINE = 21
    const val PLAYBACK_HZ = 25_000

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice? = null,
        val nominalDecayMs: Float = 200f
    )

    // Standard 16-pad SP-404 layout for Latin percussion:
    // Mute groups: 0=independent, 3=Bongos, 4=Congas, 5=Timbales, 6=Whistles, 7=Agogos.
    private val voices = listOf(
        Voice(0, "TR-727 LOW CONGA", "727 CONGA LO", 2, 4, DrumVoice.PERC, 341f),
        Voice(1, "TR-727 LOW BONGO", "727 BONGO LO", 2, 3, DrumVoice.PERC, 188f),
        Voice(2, "TR-727 HI TIMBALE", "727 TIMBAL H", 2, 5, DrumVoice.PERC, 659f),
        Voice(3, "TR-727 QUIJADA", "727 QUIJADA", 6, 0, DrumVoice.PERC, 1309f),
        Voice(4, "TR-727 CABASA", "727 CABASA", 6, 0, DrumVoice.SHAKER, 157f),
        Voice(5, "TR-727 MARACAS", "727 MARACAS", 6, 0, DrumVoice.SHAKER, 105f),
        Voice(6, "TR-727 OPEN CONGA", "727 CONGA OP", 2, 4, DrumVoice.PERC, 176f),
        Voice(7, "TR-727 MUTE CONGA", "727 CONGA MT", 2, 4, DrumVoice.PERC, 164f),
        Voice(8, "TR-727 HI BONGO", "727 BONGO HI", 2, 3, DrumVoice.PERC, 211f),
        Voice(9, "TR-727 LOW TIMBALE", "727 TIMBAL L", 2, 5, DrumVoice.PERC, 661f),
        Voice(10, "TR-727 SHORT WHISTLE", "727 WHISTL S", 5, 6, DrumVoice.PERC, 139f),
        Voice(11, "TR-727 HI AGOGO", "727 AGOGO HI", 5, 7, DrumVoice.COWBELL, 144f),
        Voice(12, "TR-727 LOW AGOGO", "727 AGOGO LO", 5, 7, DrumVoice.COWBELL, 165f),
        Voice(13, "TR-727 LONG WHISTLE", "727 WHISTL L", 5, 6, DrumVoice.PERC, 270f),
        Voice(14, "TR-727 STAR CHIME", "727 CHIME", 3, 0, DrumVoice.CYMBAL, 1372f),
        Voice(15, "TR-727 OPEN CONGA 2", "727 CONGA O2", 2, 4, DrumVoice.PERC, 318f)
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
        // References are already full hardware-enveloped TR-727 outputs: keep anti-imaging DAC
        // filtering without a double-decay VCA so Congas, Timbales, Quijada and Star Chime ring naturally.
        val dacProfile = when (family) {
            2 -> VintageDacDsp.DacProfile(
                cutoffHz = 3_200f,
                envSweepHz = 7_600f,
                envDecayMs = 20f,
                poles = 2,
                resonance = 0.02f,
                drive = 0.02f
            )
            3 -> VintageDacDsp.DacProfile(
                cutoffHz = 12_000f,
                poles = 2,
                resonance = 0.015f,
                drive = 0.02f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = 11_200f,
                poles = 2,
                resonance = 0.02f,
                drive = 0.025f,
                asymmetry = 0.008f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)
        val voiceTrim = when (voiceId) {
            3, 14 -> 0.78f // Long quijada & star chime
            10, 13 -> 0.76f // Whistles cut sharply
            else -> 0.88f
        }
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val headroom = if (peak * voiceTrim > 0.94f) 0.94f / peak else voiceTrim
        val gain = patch.level * headroom
        val out = OfflineFloatAdmission.floats(audio.size) { audio[it] * gain }
        VintageDacDsp.applyCosineEdgeFadesInPlace(out, sampleRate, attackFadeMs = 0.5f, releaseFadeMs = 4.0f)
        return out
    }
}
