package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

enum class DrumVoice(val label: String) {
    KICK("Kick"), SNARE("Snare"), CLAP("Clap"),
    CLOSED_HAT("Closed hat"), OPEN_HAT("Open hat"), TOM("Tom"), COWBELL("Cowbell"),
    RIMSHOT("Rimshot"), SHAKER("Shaker"), CYMBAL("Cymbal"), PERC("Perc")
}

val DrumVoice.pitchRange: ClosedFloatingPointRange<Float>
    get() = when (this) {
        DrumVoice.KICK -> 30f..180f
        DrumVoice.SNARE -> 80f..500f
        DrumVoice.TOM -> 40f..800f
        DrumVoice.RIMSHOT -> 200f..900f
        DrumVoice.SHAKER -> 4000f..16000f
        DrumVoice.CYMBAL -> 2000f..16000f
        DrumVoice.PERC -> 200f..1200f
        else -> 100f..1200f
    }

enum class AntiAliasFilter(val label: String) {
    BUTTERWORTH_IIR("IIR (Butterworth)"),
    LINEAR_PHASE_FIR("FIR (Linear Phase)")
}

data class DrumPatch(
    val voice: DrumVoice = DrumVoice.KICK,
    val pitchHz: Float = 55f,
    val decayMs: Float = 240f,
    val sweep: Float = 0f,
    val noise: Float = 0f,
    val toneHz: Float = 2000f,
    val drive: Float = 0f,
    val attackMs: Float = .8f,
    val level: Float = .85f,
    val seed: Int = 404,
    val pitchDecayMs: Float = 25f,
    val noiseDecayMs: Float = 0f,
    val velocityTone: Float = 0f,
    val velocityAttack: Float = 0f,
    val bellRatio: Float = 1.48f,
    val bellDamping: Float = 0f,
    val filter: AntiAliasFilter = AntiAliasFilter.BUTTERWORTH_IIR,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val resonance: Float = 1.0f,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val transientPunch: Float = 0f,
    val snareSnappy: Float = 0.5f,
    val analogDrift: Float = 0f,
    val sustainPunch: Float = 0f,
    val clapSpreadMs: Float = 12f,
    val clickType: Sub808Click = Sub808Click.NONE,
    val clickLevel: Float = 0f,
    val percMode: PercMode = PercMode.WOODBLOCK,
    val filterEnvSemi: Float = 0f,
    val filterDecayMs: Float = 45f,
    val noiseColorQ: Float = 0f,
    val bridgeMix: Float = 0.25f,
    val articulation: VoiceArticulation = VoiceArticulation.STANDARD,
    val rhythmModel: VaRhythmModel? = null,
    val calibratedTr808: Boolean = false,
    val calibratedTr909: Boolean = false,
    val refinedTr808Transients: Boolean = false
) {
    companion object {
        fun default(voice: DrumVoice): DrumPatch = when (voice) {
            DrumVoice.KICK -> DrumPatch(voice, 55f, 240f, .75f, .04f, 2400f, .2f)
            DrumVoice.SNARE -> DrumPatch(voice, 180f, 140f, .25f, .72f, 9000f, .15f)
            DrumVoice.CLAP -> DrumPatch(voice, 320f, 120f, 0f, .95f, 6500f, .1f)
            DrumVoice.CLOSED_HAT -> DrumPatch(voice, 360f, 35f, 0f, .35f, 14000f, .1f)
            DrumVoice.OPEN_HAT -> DrumPatch(voice, 360f, 260f, 0f, .45f, 15000f, .1f)
            DrumVoice.TOM -> DrumPatch(voice, 120f, 210f, .4f, .03f, 4000f, .1f)
            DrumVoice.COWBELL -> DrumPatch(voice, 540f, 110f, .05f, .02f, 11000f, .3f)
            DrumVoice.RIMSHOT -> DrumPatch(voice, 380f, 75f, .15f, .25f, 4500f, .15f, attackMs = .3f)
            DrumVoice.SHAKER -> DrumPatch(voice, 8500f, 90f, 0f, .95f, 12500f, .05f, attackMs = 12f)
            DrumVoice.CYMBAL -> DrumPatch(voice, 4200f, 550f, .02f, .65f, 14000f, .15f, attackMs = .5f)
            DrumVoice.PERC -> DrumPatch(voice, 480f, 140f, .55f, .05f, 3500f, .20f, attackMs = .4f)
        }
    }
}

val DrumPatch.pitchRange: ClosedFloatingPointRange<Float>
    get() = when {
        rhythmModel == VaRhythmModel.TR808 && voice == DrumVoice.PERC && percMode == PercMode.CONGA ->
            150f..voice.pitchRange.endInclusive
        rhythmModel == VaRhythmModel.SDSV && voice == DrumVoice.RIMSHOT ->
            200f..4000f
        rhythmModel == VaRhythmModel.TR606 && voice == DrumVoice.KICK ->
            25f..180f
        rhythmModel == VaRhythmModel.TR606 && voice == DrumVoice.RIMSHOT ->
            100f..500f
        rhythmModel == VaRhythmModel.TR606 && (voice == DrumVoice.CLOSED_HAT || voice == DrumVoice.OPEN_HAT) ->
            2000f..14000f
        rhythmModel == VaRhythmModel.TR606 && (voice == DrumVoice.COWBELL || voice == DrumVoice.CYMBAL) ->
            1000f..8000f
        rhythmModel == VaRhythmModel.TR909 && voice == DrumVoice.RIMSHOT ->
            175f..900f
        else -> voice.pitchRange
    }

val DrumPatch.minimumDecayMs: Float
    get() = when {
        rhythmModel == VaRhythmModel.SDSV && voice == DrumVoice.CLOSED_HAT -> 5f
        voice == DrumVoice.CLOSED_HAT -> 8f
        rhythmModel == VaRhythmModel.SDSV && voice == DrumVoice.RIMSHOT -> 6f
        rhythmModel == VaRhythmModel.TR808 && calibratedTr808 && when (voice) {
            DrumVoice.PERC -> percMode == PercMode.WOODBLOCK
            DrumVoice.RIMSHOT, DrumVoice.SHAKER -> true
            else -> false
        } -> 8f
        else -> 20f
    }

/** Oscillators, filtered noise and envelopes, rendered at adaptive 2x/4x rate before downsampling. */
object DrumSynth {
    const val SAMPLE_RATE = 48000

    /** checkCancelled is called periodically so superseded preview jobs stop promptly. */
    fun render(patch: DrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray =
        VaVoiceRenderer.render(patch, velocity, checkCancelled)

    fun resolveFlavor(
        flavor: KitFlavor,
        random: Random = Random.Default
    ): KitFlavor = KitGenerator.resolveFlavor(flavor, random)

    fun randomPatch(
        voice: DrumVoice,
        flavor: KitFlavor = KitFlavor.RANDOM,
        random: Random = Random.Default
    ): DrumPatch = VaPatchGenerator.randomPatch(voice, flavor, random)

}
