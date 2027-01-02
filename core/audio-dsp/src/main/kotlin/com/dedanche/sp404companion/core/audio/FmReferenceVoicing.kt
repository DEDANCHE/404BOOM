package com.dedanche.sp404companion.core.audio

import kotlin.math.ln

/** Runs once on new refined patches. A saved patch already contains the full voicing. */
internal fun FmDrumPatch.calibrateFm(genre: FmDrumGenre, slot: Int): FmDrumPatch {
    if (referenceBalanced) return this
    val common = DrumReferences.machineMedian(voice)
    val style = DrumReferences.fm(genre, voice)
    val ref = style ?: common
    val weight = if (style == null || style.count < 3) 0f else style.count / (style.count + 8f)
    val t95 = common.t95Ms + weight * (ref.t95Ms - common.t95Ms)
    val front = (weight * (ref.first10Percent - common.first10Percent) / 30f).coerceIn(-1f, 1f)
    val color = (weight * ln((ref.centroidHz.toFloat() / common.centroidHz).coerceAtLeast(0.1f))).coerceIn(-.8f, .8f)
    val energy = (weight * (ref.weightedDbAtUnitPeak - common.weightedDbAtUnitPeak)).coerceIn(-4f, 4f)
    val v = PadVariation.from(seed, slot, voice = voice)
    val strike = if (ghost) .54f * v.force + .28f * front - .18f else .72f * v.force + .28f * front
    val air = if (articulation == VoiceArticulation.RIDE) .52f * v.brightness + .48f * color
        else .65f * v.brightness + .35f * color
    val hat = voice == DrumVoice.CLOSED_HAT || voice == DrumVoice.OPEN_HAT
    val metal = hat || voice == DrumVoice.CYMBAL || voice == DrumVoice.SHAKER
    val ringAmount = when (voice) {
        DrumVoice.TOM -> if (genre == FmDrumGenre.AMAPIANO_LOG || genre == FmDrumGenre.DUB_TECHNO) 1f else 0f
        DrumVoice.CYMBAL -> if (articulation == VoiceArticulation.RIDE) 1f else 0f
        DrumVoice.COWBELL, DrumVoice.PERC ->
            if (genre == FmDrumGenre.AMBIENT_BELL) 1f else ((decayMs - 160f) / 60f).coerceIn(0f, 1f)
        DrumVoice.KICK -> if (genre == FmDrumGenre.GABBER_DIST_FM || genre == FmDrumGenre.DUB_TECHNO) 1f else 0f
        else -> 0f
    }
    val ring = ringAmount >= 0.5f

    // For an exponential amplitude envelope, 95% of the energy lies within 1.498 tau.
    // Blend in that direction without replacing the original multi-operator envelope.
    val relative = when {
        ghost -> .62f
        articulation == VoiceArticulation.PEDAL -> 1.23f
        voice == DrumVoice.TOM && slot == 9 -> .78f
        voice == DrumVoice.KICK && slot == 1 -> .83f
        else -> 1f
    }
    val tau = (t95 * relative / 1.498f).coerceIn(20f, 1100f)
    val basePull = when (voice) {
        DrumVoice.KICK, DrumVoice.SNARE -> .41f
        DrumVoice.CLAP, DrumVoice.TOM -> .34f
        else -> .29f
    }
    val pull = basePull + ringAmount * (.14f - basePull)
    val anchor = (tau / decayMs).coerceIn(.24f, 1.65f)
    val spread = when {
        ghost -> .08f
        metal -> .18f
        voice == DrumVoice.KICK -> .105f
        else -> .14f
    }
    // Preserve pre-adjustment duration where the reference distance increased.
    val preserveLength = (genre == FmDrumGenre.DANCEHALL_90S && voice == DrumVoice.CLOSED_HAT) ||
        (genre == FmDrumGenre.DANCEHALL_90S && voice == DrumVoice.CYMBAL) ||
        (genre == FmDrumGenre.DX_80S_ELECTRO && voice == DrumVoice.CLOSED_HAT) ||
        (genre == FmDrumGenre.EFM_MINIMAL && voice == DrumVoice.CLAP) ||
        (genre == FmDrumGenre.FS1R_FORMANT && voice == DrumVoice.CLOSED_HAT) ||
        (genre == FmDrumGenre.FS1R_FORMANT && voice == DrumVoice.TOM) ||
        (genre == FmDrumGenre.GABBER_DIST_FM && voice == DrumVoice.SNARE) ||
        (genre == FmDrumGenre.LOFI_TX81Z && voice == DrumVoice.SNARE) ||
        (genre == FmDrumGenre.NEW_JACK_SWING && voice == DrumVoice.CLOSED_HAT) ||
        (genre == FmDrumGenre.UK_GARAGE && voice == DrumVoice.TOM) ||
        (genre == FmDrumGenre.VOLCA_METALLIC && voice == DrumVoice.KICK)
    val rawCorrection = when {
        ghost || style == null || ref.count < 4 -> 1f
        voice == DrumVoice.SNARE || voice == DrumVoice.CLOSED_HAT -> 1.065f
        voice == DrumVoice.RIMSHOT || voice == DrumVoice.COWBELL -> .86f
        voice == DrumVoice.SHAKER -> 1f
        else -> .91f
    }
    val correction = if (preserveLength) 1f else rawCorrection + ringAmount * (1f - rawCorrection)
    val length = (1f + pull * (anchor - 1f)) * (1f + spread * v.length) * correction
    val body = decayMs * length
    val noise = when {
        noiseDecayMs <= 0f -> 0f // inherited carrier time
        voice == DrumVoice.SNARE -> minOf(noiseDecayMs * length * (1f + .14f * v.texture),
            body * if (ghost) .84f else 1.14f)
        voice == DrumVoice.KICK -> minOf(noiseDecayMs * (1f - .17f * strike), body * .46f)
        voice == DrumVoice.TOM && !ring -> minOf(noiseDecayMs * length * (1f + .10f * v.texture), body * .67f)
        else -> noiseDecayMs * length * (1f + .10f * v.texture)
    }
    return copy(
        referenceBalanced = true,
        attackMs = attackMs * (1f - .30f * strike),
        transientPunch = transientPunch + strike * if (ghost) .05f else .14f,
        transientIndexBoost = transientIndexBoost * (1f + .24f * strike),
        pitchDecayMs = if (voice == DrumVoice.KICK || voice == DrumVoice.TOM)
            pitchDecayMs * (1f - .15f * strike + (if (ring) 0f else .045f * v.length)) else pitchDecayMs,
        decayMs = body,
        noiseDecayMs = noise,
        noiseMix = noiseMix * (1f + .13f * v.texture),
        noiseHpHz = noiseHpHz * (1f + .12f * air),
        toneHz = toneHz * (1f + .16f * air),
        mod1DecayMs = mod1DecayMs * when {
            voice == DrumVoice.KICK -> minOf(1f, length)
            voice == DrumVoice.SNARE && !ghost -> length * (1f - .065f * strike)
            else -> length
        },
        // Keep a brief bright contact above the sustained carrier on hats and rides.
        mod2DecayMs = mod2DecayMs * (1f - .18f * strike) * when {
            hat -> .87f
            metal && ring -> .94f
            voice == DrumVoice.TOM && !ring -> .89f
            voice == DrumVoice.SNARE && ghost -> .90f
            else -> 1f
        },
        op4DecayMs = op4DecayMs * (1f + .16f * v.texture),
        mod1Index = mod1Index * (1f + (if (metal && !ring) .095f else .13f) * air),
        // Avoid stacking a hard strike, bright upper operator and long metal tail.
        mod2Index = mod2Index * (if (metal && !ring && genre != FmDrumGenre.GABBER_DIST_FM)
            1f - .065f * (strike + air).coerceIn(0f, 1f) else 1f) * (1f + .18f * v.texture +
            (if (voice == DrumVoice.TOM && !ring) .08f * strike else 0f)),
        snareShellGain = snareShellGain?.times(1f - .15f * v.texture),
        snareWireGain = snareWireGain?.times(1f + .17f * v.texture),
        // Only a small density correction. Preserve the relative level of ghost notes.
        level = if (ghost) level else (level * (1f - .014f * energy)).coerceAtMost(1f)
    ).validated()
}
