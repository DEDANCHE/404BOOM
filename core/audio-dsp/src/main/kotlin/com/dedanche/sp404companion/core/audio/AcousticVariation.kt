package com.dedanche.sp404companion.core.audio

/** Keep calibration and performance in patch space. No audio analysis in the render loop. */
private class AcousticStrike(source: AcousticSource, seed: Int, slot: Int) {
    private val v = PadVariation.from(seed, slot)
    val hit = .76f * v.force + .30f * source.impact
    val color = .72f * v.brightness + .42f * source.brightness
    val body = .73f * v.length - .32f * source.damping
    val grain = .84f * v.texture + .16f * color.coerceIn(-1f, 1f)
    private val ms = source.targetDecayMs
    private val pull = .26f * source.confidence

    fun decay(current: Float, spread: Float = .15f): Float {
        // Recorded energy times include the room and multiple modes. Stay near the original stroke.
        val adjustment = (ms / current.coerceAtLeast(1f) - 1f).coerceIn(-.65f, .65f)
        return current * (1f + pull * adjustment) * (1f + spread * body)
    }
}

private fun AcousticSource.duration(center: Float): Float {
    val tau = targetDecayMs.coerceIn(center * .46f, center * 1.75f)
    return center + (tau - center) * confidence
}

internal fun MembraneDrumPatch.acousticStrike(
    slot: Int, source: AcousticSource
): MembraneDrumPatch {
    val v = AcousticStrike(source, seed, slot)
    val roll = role == MembranePadRole.MALLET_ROLL
    val bass = role == MembranePadRole.TAIKO_BOOM
    return copy(
        strikeRadius = strikeRadius + v.grain * (if (bass) .045f else .09f),
        malletHardness = malletHardness + .145f * v.hit,
        tensionBloom = tensionBloom * (1f + .16f * v.hit - .045f * v.grain),
        bloomMs = bloomMs * (1f - .14f * v.hit),
        shellResonance = shellResonance + .085f * v.body,
        wireBuzz = wireBuzz * (1f + .19f * v.grain),
        wireDecayMs = wireDecayMs * (1f + .16f * v.body),
        rollStrength = if (roll) rollStrength + .095f * v.hit else rollStrength,
        decayMs = v.decay(decayMs, if (roll || bass) .10f else .17f),
        cutoffHz = cutoffHz * (1f + .16f * v.color),
        resonanceQ = resonanceQ * (1f + .10f * v.grain)
    ).validated()
}

internal fun HandPercPatch.acousticStrike(slot: Int, source: AcousticSource): HandPercPatch {
    val v = AcousticStrike(source, seed, slot)
    val shaker = body == HandPercBody.SHAKER_GUIRO || body == HandPercBody.PANDEIRO_FRAME
    return copy(
        decayMs = v.decay(decayMs, if (shaker) .22f else .15f),
        slapSnap = slapSnap + .13f * v.hit,
        cavityMix = cavityMix + .085f * v.body,
        squeezeSemi = squeezeSemi * (1f + .19f * v.hit),
        beadDensity = if (shaker) beadDensity + .17f * v.grain else beadDensity,
        toneHz = toneHz * (1f + .17f * v.color),
        resonanceQ = resonanceQ * (1f + .12f * v.grain)
    ).validated()
}

internal fun AfricanPercPatch.acousticStrike(slot: Int, source: AcousticSource): AfricanPercPatch {
    val v = AcousticStrike(source, seed, slot)
    val shaker = voiceType == AfricanPercVoice.SHEKERE_RATTLE
    return copy(
        // Strokes of one djembe share the cavity frequency. Vary excitation instead.
        cavityMix = cavityMix + .08f * v.body,
        decayMs = v.decay(decayMs, if (shaker) .21f else .145f),
        pitchBendMs = pitchBendMs * (1f - .16f * v.hit),
        buzzAmount = buzzAmount * (1f + .22f * v.grain),
        rattleDensity = if (shaker) rattleDensity + .19f * v.grain else rattleDensity,
        cutoffHz = cutoffHz * (1f + .15f * v.color + .05f * v.hit),
        resonanceQ = resonanceQ * (1f + .11f * v.grain)
    ).validated()
}

internal fun AsianPercPatch.acousticStrike(slot: Int, source: AcousticSource): AsianPercPatch {
    val v = AcousticStrike(source, seed, slot)
    return copy(
        decayMs = v.decay(decayMs, if (supportsOmbak) .12f else .165f),
        // Keep the glide interval and direction, including the two opera gongs.
        pitchGlideMs = pitchGlideMs * (1f - .16f * v.hit),
        ombakBeatHz = if (supportsOmbak) ombakBeatHz * (1f + .13f * v.grain) else ombakBeatHz,
        barrelResonance = if (source == AcousticSource.GHATAM)
            (barrelResonance * (1f + .08f * v.body)).coerceAtLeast(.75f)
        else barrelResonance * (1f + .08f * v.body),
        brightness = brightness + .10f * v.hit + .05f * v.color,
        cutoffHz = cutoffHz * (1f + .14f * v.color),
        resonanceQ = resonanceQ * (1f + .10f * v.grain)
    ).validated()
}

// A substitute gets its own instrument settings. Retain the kit's color, gain and seed.
internal fun AcousticSeat<MembraneReference>.membrane(
    p: MembraneDrumPatch, root: Int, scale: MusicalScale
): MembraneDrumPatch {
    val hz = frequency(root, scale)
    val shell = model == MembraneReference.INDUSTRIAL_SHELL
    val brush = source == AcousticSource.BRUSHES
    return p.copy(
        reference = model, fundamentalHz = hz, decayMs = source.duration(if (hz < 150f) 188f else 105f),
        shellResonance = if (shell) .74f else .39f,
        malletHardness = if (brush) .18f else if (shell) .88f else .62f,
        strikeRadius = if (hz < 165f) .25f else .56f,
        tensionBloom = if (shell) .13f else .29f,
        wireBuzz = if (brush) .38f else if (shell) .19f else 0f,
        wireDecayMs = if (brush) 126f else 0f, syahiHarmonic = 0f
    )
}

internal fun AcousticSeat<LatReferenceVoice>.latin(
    p: HandPercPatch, root: Int, scale: MusicalScale
): HandPercPatch {
    val hz = frequency(root, scale)
    val beads = model.body == HandPercBody.SHAKER_GUIRO
    val stick = model == LatReferenceVoice.CLAVE
    val slap = model == LatReferenceVoice.CONGA || model == LatReferenceVoice.PANDEIRO
    return p.copy(
        body = model.body, latReferenceVoice = model, carrierHz = hz,
        articulation = when {
            model == LatReferenceVoice.GUIRO -> HandPercArticulation.SCRAPE
            stick || slap -> HandPercArticulation.SLAP
            model == LatReferenceVoice.BONGO -> HandPercArticulation.MUFFLED
            else -> HandPercArticulation.OPEN
        },
        decayMs = source.duration(if (stick) 49f else if (beads) 92f else 134f),
        cavityHz = (hz * .54f).coerceIn(72f, 550f), cavityMix = if (slap) .45f else .19f,
        squeezeSemi = if (slap) 2.4f else 0f, slapSnap = if (stick || slap) .8f else .38f,
        beadDensity = if (model == LatReferenceVoice.CABASA) .81f else .52f,
        toneHz = if (beads) 11400f else if (stick) 9200f else 7300f,
        caribbeanHeel = false, caribbeanChacha = name.startsWith("Chacha")
    )
}

internal fun AcousticSeat<AfricanPercVoice>.african(
    p: AfricanPercPatch, root: Int, scale: MusicalScale
): AfricanPercPatch {
    val hz = frequency(root, scale)
    val skin = model == AfricanPercVoice.KEBERO_SKIN
    val shaker = model == AfricanPercVoice.SHEKERE_RATTLE
    val tine = model == AfricanPercVoice.MBIRA_TINE
    val log = model == AfricanPercVoice.LOG_DRUM
    val center = when {
        tine -> 280f
        log || skin -> 136f
        model == AfricanPercVoice.KEBERO_RIM -> 55f
        else -> 108f
    }
    return p.copy(
        voiceType = model, referenceCalibrated = tine || shaker, fundamentalHz = hz,
        decayMs = source.duration(center), pitchBendSemi = if (skin) 3.2f else if (log) 1.6f else 0f,
        pitchBendMs = 28f, pitchBendUp = false,
        cavityHz = if (shaker) hz else hz * .58f, cavityMix = if (log || skin) .52f else .31f,
        buzzAmount = if (tine) .45f else .12f, rattleDensity = if (shaker) .72f else 0f,
        cutoffHz = if (log) 3600f else if (skin) 5300f else 9900f
    )
}

internal fun AcousticSeat<AsianPercVoice>.asian(
    p: AsianPercPatch, root: Int, scale: MusicalScale
): AsianPercPatch {
    val metal = model == AsianPercVoice.GAMELAN_BRONZE || model == AsianPercVoice.CHAPPA_CYMBAL
    val skin = model == AsianPercVoice.TAIKO_BARREL || model == AsianPercVoice.JANGGU_HEAD
    val bowl = source == AcousticSource.TIBETAN_SINGING_BOWLS
    return p.copy(
        voiceType = model, referenceVoice = null, fundamentalHz = frequency(root, scale),
        decayMs = source.duration(when {
            bowl -> 830f
            metal -> 355f
            skin -> 146f
            else -> 65f
        }),
        pitchGlideSemi = if (skin) 3.2f else 0f, pitchGlideMs = 48f,
        barrelResonance = if (skin || source == AcousticSource.GHATAM) .71f else .27f,
        brightness = if (metal) .75f else .53f, cutoffHz = if (metal) 11000f else 6900f,
        ombakBeatHz = if (bowl) 1.2f else if (metal) 3.6f else 0f
    )
}
