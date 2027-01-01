package com.dedanche.sp404companion.core.audio

/** Keep calibration and performance in patch space. No audio analysis in the render loop. */
private class AcousticStrike(source: AcousticSource, seed: Int, slot: Int) {
    private val v = PadVariation.from(seed, slot)
    // Measured E10/E50: wood 44/99, grain 3/81, bells 33/87, skin 30/82.
    private val wood = source == AcousticSource.CLAVES || source == AcousticSource.WOODBLOCK
    private val grainOnly = source == AcousticSource.SHAKERS
    private val bell = source.name.contains("BELL") || source.name.contains("AGOGO")
    private val onset = when {
        wood -> .19f
        grainOnly -> -.21f
        bell -> .05f
        else -> 0f
    }
    val hit = (.76f * v.force + .30f * source.impact + onset).coerceIn(-1f, 1f)
    // Pooled references: skin concentrates energy at 150–1000 Hz,
    // while grain instruments retain substantial energy above 8 kHz.
    // Tie a small part of the high-frequency contact to strike energy.
    val color = .68f * v.brightness + .42f * source.brightness +
        (if (grainOnly || bell) .025f else .075f) * hit +
        when { grainOnly -> .06f; wood -> -.045f; bell -> -.025f; else -> -.015f }
    val body = .73f * v.length - .32f * source.damping - when {
        wood -> .28f
        bell -> .06f
        grainOnly -> .04f
        else -> .045f * hit
    }
    // Wood and grain crest factors exceed 15 dB. Avoid amplifying their outliers.
    val grain = (if (wood || grainOnly) .72f else .84f) * v.texture + .16f * color.coerceIn(-1f, 1f)
    // A wide interquartile range reduces the influence of a mixed instrument bank.
    private val ms = source.supplementaryDecay()
    private val pull = .26f * source.confidence

    fun decay(current: Float, spread: Float = .15f): Float {
        // Recorded energy times include the room and multiple modes. Stay near the original stroke.
        val adjustment = (ms / current.coerceAtLeast(1f) - 1f).coerceIn(-.65f, .65f)
        return current * (1f + pull * adjustment) * (1f + spread * body)
    }
}

private fun AcousticSource.supplementaryDecay(): Float {
    fun blend(q1: Float, median: Float, q3: Float): Float {
        val confidenceWeight = .26f / (1f + (q3 - q1) / median)
        val change = (median / t95Ms - 1f).coerceIn(-.32f, .32f)
        return targetDecayMs * (1f + confidenceWeight * change)
    }
    return when (this) {
        AcousticSource.AGOGO_BELL, AcousticSource.AGOGO_BELLS -> blend(53.34f, 90.62f, 155.02f)
        AcousticSource.BALAFON -> blend(66.65f, 120.3f, 186.23f)
        AcousticSource.CAJON -> blend(44.46f, 61.39f, 85.17f)
        AcousticSource.CLAVES -> blend(12.63f, 18.06f, 29.48f)
        AcousticSource.DARBUKA -> blend(28.64f, 50.4f, 126.17f)
        AcousticSource.DJEMBE -> blend(60.18f, 91.9f, 130.53f)
        AcousticSource.GAMELAN -> blend(238.73f, 317.8f, 1050.51f)
        AcousticSource.REPINIQUE -> blend(48.03f, 60.51f, 91.83f)
        AcousticSource.SURDO -> blend(46.05f, 81.2f, 251.29f)
        AcousticSource.TAIKOS -> blend(24.96f, 184.44f, 342.04f)
        AcousticSource.TALKING_DRUM -> blend(85.12f, 114.05f, 161.69f)
        AcousticSource.TIMBAL, AcousticSource.TIMBALES -> blend(65.23f, 127.17f, 209.97f)
        else -> targetDecayMs
    }
}

private fun AcousticSource.duration(center: Float): Float {
    val tau = supplementaryDecay().coerceIn(center * .46f, center * 1.75f)
    return center + (tau - center) * confidence
}

internal fun MembraneDrumPatch.acousticStrike(
    slot: Int, source: AcousticSource
): MembraneDrumPatch {
    val v = AcousticStrike(source, seed, slot)
    val roll = role == MembranePadRole.MALLET_ROLL
    val bass = role == MembranePadRole.TAIKO_BOOM
    return copy(
        strikeRadius = strikeRadius + v.grain * (if (bass) .045f else .09f) -
            (if (roll || bass) 0f else .025f * v.hit),
        malletHardness = malletHardness + (if (roll || bass) .145f else .158f) * v.hit,
        tensionBloom = tensionBloom * (1f + .16f * v.hit - .045f * v.grain),
        bloomMs = bloomMs * (1f - .14f * v.hit + (if (roll) 0f else .045f * v.body)),
        shellResonance = shellResonance + .085f * v.body -
            (if (role == MembranePadRole.RIM_CLICK) .032f * v.hit.coerceAtLeast(0f) else 0f),
        wireBuzz = wireBuzz * (1f + .19f * v.grain),
        wireDecayMs = wireDecayMs * (if (!roll && wireBuzz > 0f) 1.035f else 1f) * (1f + .16f * v.body - (if (roll) 0f else .065f * v.hit)),
        rollStrength = if (roll) rollStrength + .095f * v.hit else rollStrength,
        decayMs = v.decay(decayMs, if (roll || bass) .10f else .17f),
        cutoffHz = cutoffHz * (1f + .16f * v.color),
        resonanceQ = resonanceQ * (1f + .10f * v.grain)
    ).validated()
}

internal fun HandPercPatch.acousticStrike(slot: Int, source: AcousticSource): HandPercPatch {
    val v = AcousticStrike(source, seed, slot)
    val shaker = body == HandPercBody.SHAKER_GUIRO || body == HandPercBody.PANDEIRO_FRAME
    val palm = body == HandPercBody.CONGA || body == HandPercBody.BONGO
    // External 40–80 ms window: conga has more low-band support than bongo.
    val cavityOffset = when (body) {
        HandPercBody.CONGA -> if (articulation == HandPercArticulation.OPEN) .038f else .015f
        HandPercBody.BONGO -> -.019f
        else -> 0f
    }
    val damping = if (!palm) 1f else when (articulation) {
        HandPercArticulation.MUFFLED -> .88f - .04f * v.hit.coerceAtLeast(0f)
        HandPercArticulation.HEEL_TOE -> .92f - .025f * v.hit.coerceAtLeast(0f)
        HandPercArticulation.SLAP -> .96f
        else -> 1f
    }
    return copy(
        decayMs = v.decay(decayMs, if (shaker) .26f else if (body == HandPercBody.CLAVE_WOOD) .12f else .17f) * damping *
            // Median T95 is 37 ms for bongos and 87 ms for congas.
            when {
                body == HandPercBody.BONGO -> .945f
                body == HandPercBody.CONGA && articulation == HandPercArticulation.OPEN -> 1.025f
                else -> 1f
            },
        slapSnap = slapSnap + .13f * v.hit - (if (shaker) 0f else .035f * v.body) +
            (if (body == HandPercBody.BONGO && articulation == HandPercArticulation.OPEN) .035f else 0f),
        cavityMix = cavityMix + cavityOffset + .085f * v.body - (if (shaker) 0f else .035f * v.hit),
        squeezeSemi = squeezeSemi * (1f + .19f * v.hit),
        beadDensity = if (shaker) beadDensity + .17f * v.grain + .035f * v.hit else beadDensity,
        toneHz = toneHz * (1f + .17f * v.color) * (if (body == HandPercBody.SHAKER_GUIRO) 1.035f else 1f),
        resonanceQ = resonanceQ * (1f + .12f * v.grain)
    ).validated()
}

internal fun AfricanPercPatch.acousticStrike(slot: Int, source: AcousticSource): AfricanPercPatch {
    val v = AcousticStrike(source, seed, slot)
    val shaker = voiceType == AfricanPercVoice.SHEKERE_RATTLE
    return copy(
        // Strokes of one djembe share the cavity frequency. Vary excitation instead.
        cavityMix = cavityMix + .08f * v.body - when (voiceType) {
            AfricanPercVoice.DJEMBE_MUTE -> .045f + .025f * v.hit
            AfricanPercVoice.DJEMBE_SLAP -> .05f * v.hit
            else -> if (shaker) 0f else .03f * v.hit
        },
        decayMs = v.decay(decayMs, if (shaker) .26f else .17f) * (if (shaker) 1f + .035f * v.grain else 1f),
        pitchBendMs = pitchBendMs * (1f - .16f * v.hit + .05f * v.body),
        buzzAmount = buzzAmount * (1f + .22f * v.grain + if (shaker) .06f * v.hit else .045f * v.hit),
        rattleDensity = if (shaker) rattleDensity + .16f * v.grain + .055f * v.hit else rattleDensity,
        cutoffHz = cutoffHz * (1f + .15f * v.color + .05f * v.hit),
        resonanceQ = resonanceQ * (1f + .11f * v.grain)
    ).validated()
}

internal fun AsianPercPatch.acousticStrike(slot: Int, source: AcousticSource): AsianPercPatch {
    val v = AcousticStrike(source, seed, slot)
    return copy(
        decayMs = v.decay(decayMs, if (supportsOmbak) .12f else .165f) * (if (supportsOmbak) 1f else 1f + .032f * v.body),
        // Keep the glide interval and direction, including the two opera gongs.
        pitchGlideMs = pitchGlideMs * (1f - .16f * v.hit + .05f * v.body),
        ombakBeatHz = if (supportsOmbak) ombakBeatHz *
            (1f + .075f * v.grain + .035f * v.body - .025f * v.hit).coerceIn(.92f, 1.08f)
            else ombakBeatHz,
        barrelResonance = if (source == AcousticSource.GHATAM)
            (barrelResonance * (1f + .08f * v.body)).coerceAtLeast(.75f)
        else barrelResonance * (1f + .08f * v.body + (if (voiceType == AsianPercVoice.TAIKO_BARREL) .035f * v.hit else 0f)),
        brightness = brightness + (if (supportsOmbak) .065f else .11f) * v.hit + .05f * v.color,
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
