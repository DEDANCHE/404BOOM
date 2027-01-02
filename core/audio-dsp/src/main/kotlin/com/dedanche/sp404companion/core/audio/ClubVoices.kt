package com.dedanche.sp404companion.core.audio

/** Keep the machine's tuning references and articulation, then shape each instrument. */
internal fun DrumPatch.shapeClubVoice(style: KitFlavor): DrumPatch {
    val result = when (style) {
        KitFlavor.HARDGROOVE -> when (voice) {
            DrumVoice.KICK -> copy(decayMs = decayMs.coerceIn(88f, 145f), drive = .53f, transientPunch = .8f, pitchDecayMs = 9f)
            DrumVoice.SNARE -> copy(decayMs = decayMs * .68f, noiseDecayMs = 46f, snareSnappy = .78f)
            DrumVoice.CLAP -> copy(clapSpreadMs = 7f, decayMs = decayMs * .7f)
            DrumVoice.TOM, DrumVoice.PERC -> copy(decayMs = decayMs * .71f, resonance = 1.48f, sweep = .33f, drive = .44f)
            else -> copy(decayMs = decayMs * .69f, toneHz = toneHz * 1.13f, noiseColorQ = 1.8f)
        }
        KitFlavor.TRANCE -> when (voice) {
            DrumVoice.KICK -> copy(decayMs = decayMs.coerceIn(190f, 295f), transientPunch = .79f, sweep = .83f, pitchDecayMs = 16f)
            DrumVoice.SNARE -> copy(noise = .8f, noiseDecayMs = 112f, snareSnappy = .84f)
            DrumVoice.CLAP -> copy(clapSpreadMs = 17f, decayMs = decayMs * 1.32f, toneHz = 7300f)
            DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> copy(decayMs = decayMs * 1.42f, toneHz = toneHz * 1.2f)
            else -> copy(toneHz = toneHz * 1.14f, transientPunch = .53f)
        }
        KitFlavor.BREAKS -> when (voice) {
            DrumVoice.KICK -> copy(decayMs = decayMs * .86f, pitchDecayMs = 7f, drive = .35f, transientPunch = .94f)
            DrumVoice.SNARE -> copy(noiseDecayMs = 91f, snareSnappy = .93f, pitchHz = pitchHz * .91f, drive = .42f)
            DrumVoice.CLAP -> copy(clapSpreadMs = 10f, noise = .68f)
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> copy(decayMs = decayMs * .63f, toneHz = toneHz * .82f)
            else -> copy(decayMs = decayMs * .85f, drive = .28f, toneHz = toneHz * .84f)
        }
        KitFlavor.ELECTRO_FUNK -> when (voice) {
            DrumVoice.KICK -> copy(decayMs = decayMs.coerceIn(115f, 175f), pitchDecayMs = 10f, transientPunch = .76f)
            DrumVoice.SNARE -> copy(snareSnappy = .86f, noiseDecayMs = 72f, toneHz = toneHz * 1.12f)
            DrumVoice.CLAP -> copy(clapSpreadMs = 16f, decayMs = decayMs * .84f)
            DrumVoice.COWBELL -> copy(bellRatio = 1.52f, bellDamping = .28f)
            DrumVoice.TOM, DrumVoice.PERC -> copy(sweep = .76f, pitchDecayMs = 36f)
            else -> copy(decayMs = decayMs * .85f, toneHz = toneHz * 1.08f)
        }
        KitFlavor.MICRO_HOUSE -> when (voice) {
            DrumVoice.KICK -> copy(decayMs = decayMs.coerceIn(95f, 140f), drive = .12f, pitchDecayMs = 7f)
            DrumVoice.SNARE -> copy(snareSnappy = .36f, noiseDecayMs = 34f, decayMs = decayMs * .65f)
            DrumVoice.CLAP -> copy(clapSpreadMs = 6f, decayMs = decayMs * .62f)
            else -> copy(decayMs = decayMs * .60f, toneHz = toneHz * .84f, drive = .09f)
        }
        KitFlavor.AFRO_TECH -> when (voice) {
            DrumVoice.KICK -> copy(pitchHz = pitchHz * .92f, decayMs = decayMs.coerceIn(190f, 270f), drive = .42f)
            DrumVoice.TOM, DrumVoice.PERC -> copy(decayMs = decayMs * 1.29f, resonance = 1.65f, sweep = .37f)
            DrumVoice.CLAP -> copy(clapSpreadMs = 21f, decayMs = decayMs * 1.16f)
            DrumVoice.SHAKER, DrumVoice.CLOSED_HAT -> copy(toneHz = toneHz * 1.18f, noiseColorQ = 1.6f)
            else -> copy(toneHz = toneHz * .81f)
        }
        else -> error("Missing club voicing for $style")
    }
    return result.validated()
}

/** Reuse the source kit's pitch and seed draws. Apply the voice design before operator
 * envelopes and shared hat tuning are resolved, including for partial rolls. */
internal enum class FmArrangement(val genre: FmDrumGenre, val source: FmDrumGenre) {
    SWING(FmDrumGenre.NEW_JACK_SWING, FmDrumGenre.DX_80S_ELECTRO),
    GARAGE(FmDrumGenre.UK_GARAGE, FmDrumGenre.LIQUID_DNB),
    DUB(FmDrumGenre.DUB_TECHNO, FmDrumGenre.DIGITONE_CLUB),
    PIANO(FmDrumGenre.AMAPIANO_LOG, FmDrumGenre.DANCEHALL_90S);

    fun applyTo(pad: KitPad): KitPad {
        val p = requireNotNull(pad.fmPatch)
        val ghost = pad.padIndex == 12
        val primary = pad.padIndex == 0
        val (name, patch) = with(p) {
            when (this@FmArrangement) {
                SWING -> when (voice) {
                    DrumVoice.KICK -> (if (primary) "FM Swing BD" else "FM Knock") to copy(
                        algorithm = FmAlgorithm.DUAL_CARRIER_1_2, mod1Ratio = 2f, mod1Index = if (primary) 1.7f else 3.2f,
                        mod1DecayMs = 13f, transientPunch = .64f, decayMs = decayMs * .83f)
                    DrumVoice.SNARE -> (if (ghost) pad.name else "FM Swing SN") to copy(
                        mod1Ratio = 1.77f, feedback = .32f, noiseMix = if (ghost) .29f else .51f, noiseDecayMs = if (ghost) 42f else 91f)
                    DrumVoice.CLAP -> "FM Wide Clap" to copy(noiseDecayMs = 115f, opDetuneCents = 19f, toneHz = 6400f)
                    else -> pad.name to copy(
                        decayMs = decayMs * .81f,
                        mod2Ratio = if (voice == DrumVoice.TOM || voice == DrumVoice.COWBELL || voice == DrumVoice.PERC) 3.01f else mod2Ratio,
                        transientIndexBoost = .44f
                    )
                }
                GARAGE -> when (voice) {
                    DrumVoice.KICK -> (if (primary) "FM 2-Step BD" else "FM Skip BD") to copy(
                        algorithm = FmAlgorithm.PARALLEL_23_1, mod1Index = 1.18f, pitchSweepSemi = 23f, pitchDecayMs = 8f,
                        decayMs = decayMs * .76f, transientPunch = .60f)
                    DrumVoice.RIMSHOT -> "FM Glass Rim" to copy(mod1FixedHz = 0f, mod1Ratio = 4.73f, mod1Index = 4.4f, decayMs = 69f)
                    DrumVoice.SNARE -> (if (ghost) pad.name else "FM Snap SN") to copy(
                        noiseDecayMs = if (ghost) 26f else 55f, mod2Index = 2.8f, decayMs = decayMs * .75f)
                    else -> pad.name to copy(decayMs = decayMs * .72f, toneHz = toneHz * 1.11f)
                }
                DUB -> when (voice) {
                    DrumVoice.KICK -> (if (primary) "FM Deep BD" else "FM Echo BD") to copy(
                        mod1Ratio = 1f, mod1Index = .89f, mod2Index = .53f, pitchSweepSemi = 14f, toneHz = 1650f, drive = .19f)
                    DrumVoice.TOM, DrumVoice.PERC -> pad.name to copy(
                        algorithm = FmAlgorithm.Y_BRANCH_3_TO_12, mod1Ratio = 2.005f, feedback = .31f, decayMs = decayMs * 1.28f,
                        filterEnvSemi = -9f, filterDecayMs = 110f)
                    else -> pad.name to copy(toneHz = toneHz * .61f, noiseHpHz = noiseHpHz * .69f, mod1Index = mod1Index * .76f,
                        attackMs = attackMs + .6f, vintageMode = VintageMode.CLEAN_16BIT)
                }
                PIANO -> when (voice) {
                    DrumVoice.TOM -> (if (pad.padIndex == 8) "FM Log Low" else "FM Log High") to copy(
                        algorithm = FmAlgorithm.DUAL_STACK_43_21, mod1FixedHz = 0f, mod1Ratio = 1.99f, mod1Index = 2.25f,
                        op4Ratio = 3.01f, op4Index = .85f, op4DecayMs = 26f,
                        pitchSweepSemi = 11f, pitchDecayMs = 21f, mod1DecayMs = 49f, decayMs = decayMs * 1.44f,
                        toneHz = 2100f, noiseMix = .025f)
                    DrumVoice.KICK -> (if (primary) "FM Soft BD" else "FM Tap BD") to copy(
                        mod1Index = .82f, transientPunch = .21f, decayMs = decayMs * .71f, toneHz = 1730f)
                    DrumVoice.SHAKER -> pad.name to copy(noiseMix = .92f, noiseDecayMs = 73f, toneHz = 8900f)
                    else -> pad.name to copy(mod2Ratio = 2.67f, opDetuneCents = 6f, feedback = .12f, toneHz = toneHz * .88f)
                }
            }
        }
        return pad.copy(name = name, fmPatch = patch.validated())
    }
}
