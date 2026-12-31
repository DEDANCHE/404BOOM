package com.dedanche.sp404companion.core.audio

// Material measurements, not drum envelopes. Source groups and windows in docs/add-calibration.md.
internal class AdditiveMaterial(
    count: Int,
    private val t95Ms: Float,
    attackPct: Float,
    centroidHz: Float,
    centroidRatio: Float
) {
    private val confidence = count / (count + 18f)
    private val onset = ((attackPct - 10f) / 18f).coerceIn(-1f, 1f) * confidence
    private val brightness = ((centroidHz - 1400f) / 1800f).coerceIn(-1f, 1f) * confidence
    private val damping = ((.92f - centroidRatio) * 2.4f).coerceIn(-.4f, 1f) * confidence

    fun voice(source: AdditiveDrumPatch, slot: Int, previous: List<KitPad>): AdditiveDrumPatch = with(source) {
        val v = PadVariation.from(seed, slot, voice = voice)
        val ghost = slot == 12
        val tonal = slot == 10 || slot == 11 || slot == 14
        val hat = voice == DrumVoice.CLOSED_HAT || voice == DrumVoice.OPEN_HAT
        val metal = hat || voice == DrumVoice.CYMBAL || voice == DrumVoice.SHAKER
        val skin = voice == DrumVoice.SNARE || voice == DrumVoice.TOM
        val influence = when {
            tonal -> 1f
            voice == DrumVoice.TOM || voice == DrumVoice.RIMSHOT -> .65f
            voice == DrumVoice.KICK || ghost -> .24f
            else -> .42f
        }
        // Keep the drum's role on percussive slots, even for sustained organ or choir references.
        val timeScale = when (slot) {
            1 -> .80f  // alternate kick
            5 -> 1.28f // pedal
            9 -> .79f  // high tom
            11 -> 1.24f // resonator
            12 -> .64f // ghost
            14 -> .78f // answer to the main tuned percussion
            else -> 1f
        }
        val referenceMs = if (tonal) t95Ms else DrumReferences.machineMedian(voice).t95Ms.toFloat()
        val relativeTau = (timeScale * referenceMs / (1.498f * decayMs)).coerceIn(.30f, 1.70f)
        val pull = when {
            tonal -> (if (t95Ms > 700f) .38f else .32f) * confidence
            voice == DrumVoice.KICK || voice == DrumVoice.SNARE -> .26f
            articulation == VoiceArticulation.RIDE -> .10f
            else -> .19f
        }
        val spread = when {
            ghost -> .08f
            voice == DrumVoice.KICK -> .105f
            hat || voice == DrumVoice.SHAKER -> .185f
            else -> .145f
        }
        val duration = (1f + pull * (relativeTau - 1f)) * (1f + v.length * spread)
        // All 16 patches are prepared in order even for single-pad rolls. Compare only
        // parameters, never rendered PCM, to keep related articulations distinct.
        fun decay(index: Int) = requireNotNull(previous[index].additivePatch).decayMs
        val proposed = decayMs * duration
        val body = when (slot) {
            5 -> maxOf(proposed, decay(4) * 1.14f)
            6 -> maxOf(proposed, decay(5) * 1.50f)
            9 -> minOf(proposed, decay(8) * .93f)
            12 -> minOf(proposed, decay(2) * .80f)
            else -> proposed
        }.coerceIn(25f, 1800f)
        val contact = .72f * v.force + .38f * influence * onset
        val air = .68f * v.brightness + .46f * influence * brightness
        val noiseTime = noiseDecayMs * (body / decayMs) * (1f + .12f * v.texture)
        val noiseLimit = when {
            ghost -> .82f
            voice == DrumVoice.KICK -> .42f
            voice == DrumVoice.TOM -> .84f
            skin -> 1.05f
            hat -> 1.18f
            else -> 1.35f
        }
        val formant = spectralMode == AdditiveSpectralMode.FORMANT_RESONANT
        val comb = spectralMode == AdditiveSpectralMode.COMB_PHASER
        copy(
            decayMs = body,
            attackMs = attackMs * (1f - .32f * contact),
            transientPunch = transientPunch + contact * (if (ghost) .05f else .14f),
            malletHardness = malletHardness + .16f * contact + .04f * air,
            pitchDecayMs = if (skin || voice == DrumVoice.KICK) pitchDecayMs * (1f - .15f * contact) else pitchDecayMs,
            noiseDecayMs = minOf(noiseTime, body * noiseLimit),
            noiseMix = noiseMix * (1f + v.texture * (if (skin) .17f else .105f)),
            noiseHpHz = noiseHpHz * (1f + .13f * air),
            toneHz = toneHz * (1f + .16f * air),
            spectralTilt = spectralTilt + air * (if (voice == DrumVoice.KICK) .042f else .108f),
            highPartialDecayExp = highPartialDecayExp * (1f + .36f * influence * damping - .145f * v.length) *
                (if (voice == DrumVoice.TOM && !tonal) 1.08f + .055f * contact else 1f) *
                (if (metal && !formant && !comb) 1.065f - .045f * air else 1f),
            partialBloomMs = partialBloomMs * (1f + .25f * v.length - (if (skin) .18f else .13f) * contact) *
                (if (tonal && !comb) 1.06f else 1f),
            phaseCoupling = phaseCoupling * (1f + .17f * v.texture),
            oddEvenBalance = oddEvenBalance + (if (metal) .055f else .105f) * v.texture,
            formantCenter = if (formant) formantCenter * (1f + .13f * air) else formantCenter,
            formantDepth = if (formant) formantDepth * (1f + .08f * v.texture) else formantDepth,
            combRate = if (comb) combRate * (1f + .26f * v.texture) else combRate,
            // A ghost is a quieter stroke, even with full kit velocity.
            level = if (ghost) level * .68f else level
        ).validated()
    }
}

internal fun additiveMaterial(genre: AdditiveDrumGenre): AdditiveMaterial = when (genre) {
    AdditiveDrumGenre.KALIMBA_MBIRA -> AdditiveMaterial(86, 334f, 14.24f, 544f, 0.864f)
    AdditiveDrumGenre.ANGKLUNG_BAMBOO -> AdditiveMaterial(33, 87f, 15.33f, 1748f, 0.929f)
    AdditiveDrumGenre.UDU_CLAY -> AdditiveMaterial(105, 132f, 14.89f, 177f, 0.779f)
    AdditiveDrumGenre.WATERPHONE -> AdditiveMaterial(11, 495f, 23.75f, 3476f, 0.737f)
    AdditiveDrumGenre.KAWAI_K5000 -> AdditiveMaterial(35, 1427f, 4.49f, 1937f, 0.992f)
    AdditiveDrumGenre.SYNCLAVIER_RESYN -> AdditiveMaterial(51, 252f, 9.59f, 3366f, 0.839f)
    AdditiveDrumGenre.SYNTH_ORGAN_BASS -> AdditiveMaterial(40, 1627f, 2.12f, 672f, 0.957f)
    AdditiveDrumGenre.CHURCH_CARILLON -> AdditiveMaterial(84, 846f, 3.72f, 1688f, 0.891f)
    AdditiveDrumGenre.GAMELAN_BRONZE -> AdditiveMaterial(45, 1142f, 4.69f, 627f, 1.0f)
    AdditiveDrumGenre.WOOD_MALLET_SPEC -> AdditiveMaterial(44, 68f, 35.31f, 1483f, 0.976f)
    AdditiveDrumGenre.HANDPAN_STEEL -> AdditiveMaterial(28, 335f, 5.81f, 767f, 0.974f)
    AdditiveDrumGenre.CRYSTAL_GLASS -> AdditiveMaterial(17, 71f, 31.38f, 1797f, 0.441f)
    AdditiveDrumGenre.VOCAL_FORMANT -> AdditiveMaterial(36, 1043f, 0.33f, 1371f, 0.995f)
    AdditiveDrumGenre.KOTO_PLUCK_SPEC -> AdditiveMaterial(80, 679f, 3.69f, 814f, 0.902f)
    AdditiveDrumGenre.DUB_CHORD_PARTIAL -> AdditiveMaterial(14, 217f, 9.05f, 696f, 0.958f)
    AdditiveDrumGenre.COMB_TECHNO -> AdditiveMaterial(97, 160f, 18.23f, 4783f, 0.913f)
    AdditiveDrumGenre.ANY -> error("Resolve the additive genre before selecting its material")
}
