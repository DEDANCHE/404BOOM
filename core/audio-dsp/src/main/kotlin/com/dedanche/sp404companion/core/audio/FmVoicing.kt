package com.dedanche.sp404companion.core.audio

enum class FmPadParameter { ALGORITHM, FILTER, WAVE, ATTACK, END, RATIO, FIXED, INDEX, SHELL, WIRES, FORMANT, LPG, MOD_GLIDE }

fun FmDrumPatch.operatorShape(operator: Int): FmOperatorShape = (when (operator) {
    1 -> operator1
    2 -> operator2
    3 -> operator3
    else -> operator4
}) ?: FmOperatorShape(operatorWaveform)

fun FmDrumPatch.withOperatorShape(operator: Int, shape: FmOperatorShape): FmDrumPatch = when (operator) {
    1 -> copy(operator1 = shape)
    2 -> copy(operator2 = shape)
    3 -> copy(operator3 = shape)
    else -> copy(operator4 = shape)
}

enum class FmHeadroom(val targetDbfs: Float, val peak: Float) {
    KICK(-17.5f, .31f),
    SNARE(-19.5f, .24f),
    GHOST(-26f, .09f),
    METAL(-22f, .16f),
    PERCUSSION(-20f, .23f),
    // Kick + snare + closed hat + ghost stay below .85 even with aligned peaks.
    BALANCED_KICK(-16.5f, .33f),
    BALANCED_SNARE(-17.5f, .255f),
    BALANCED_HAT(-19.5f, .17f),
    BALANCED_METAL(-20f, .21f),
    BALANCED_PERCUSSION(-18.5f, .28f)
}

val FmDrumPatch.previewHeadroom: FmHeadroom
    get() = when {
        ghost -> FmHeadroom.GHOST
        referenceBalanced -> when (voice) {
            DrumVoice.KICK -> FmHeadroom.BALANCED_KICK
            DrumVoice.SNARE, DrumVoice.CLAP -> FmHeadroom.BALANCED_SNARE
            DrumVoice.CLOSED_HAT -> FmHeadroom.BALANCED_HAT
            DrumVoice.OPEN_HAT, DrumVoice.CYMBAL, DrumVoice.SHAKER -> FmHeadroom.BALANCED_METAL
            else -> FmHeadroom.BALANCED_PERCUSSION
        }
        voice == DrumVoice.KICK -> FmHeadroom.KICK
        voice == DrumVoice.SNARE || voice == DrumVoice.CLAP -> FmHeadroom.SNARE
        voice == DrumVoice.CLOSED_HAT || voice == DrumVoice.OPEN_HAT ||
            voice == DrumVoice.CYMBAL || voice == DrumVoice.SHAKER -> FmHeadroom.METAL
        else -> FmHeadroom.PERCUSSION
    }

/** Preserve the genre parameters while separating pitched bodies, transients and residual color. */
fun FmDrumPatch.refinedVoicing(isGhost: Boolean, hatAnchor: FmDrumPatch?): FmDrumPatch {
    val isHat = voice == DrumVoice.CLOSED_HAT || voice == DrumVoice.OPEN_HAT
    val isKick = voice == DrumVoice.KICK
    val isSnare = voice == DrumVoice.SNARE
    val sustainedBell = (voice == DrumVoice.PERC || voice == DrumVoice.COWBELL) && decayMs > 190f
    val bodyWave = when (voice) {
        DrumVoice.KICK, DrumVoice.TOM, DrumVoice.COWBELL, DrumVoice.PERC -> FmOperatorWaveform.SINE
        else -> operatorWaveform
    }
    val dcBalancedModulator = if (operatorWaveform == FmOperatorWaveform.SINE && isHat) FmOperatorWaveform.ABS_SINE else operatorWaveform
    return copy(
        renderVersion = FmDrumSynth.REFINED_VERSION,
        filterStages = if (resonance > 1.65f || kotlin.math.abs(filterEnvSemi) > 8f) 2 else 1,
        operator1 = FmOperatorShape(bodyWave),
        operator2 = FmOperatorShape(operatorWaveform, endLevel = if (sustainedBell) .12f else 0f),
        operator3 = FmOperatorShape(dcBalancedModulator, attackMs = if (sustainedBell) 1.2f else 0f,
            endLevel = if (sustainedBell) .09f else 0f),
        operator4 = FmOperatorShape(if (isKick) FmOperatorWaveform.SINE else operatorWaveform,
            endLevel = if (sustainedBell) .06f else 0f),
        mod1DecayMs = if (isKick) mod1DecayMs.coerceAtMost(if (carrierHz < 90f) 42f else 68f) else mod1DecayMs,
        ghost = isGhost,
        metalSeed = if (isHat) hatAnchor?.seed ?: seed else seed,
        metalBaseHz = if (isHat) ((hatAnchor?.carrierHz ?: carrierHz) * 2.65f).coerceIn(2100f, 3500f) else 0f,
        snareShellGain = if (isSnare) if (isGhost) .54f else .82f else null,
        snareWireGain = if (isSnare) if (isGhost) .82f else 1.05f else null
    ).validated()
}
