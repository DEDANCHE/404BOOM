package com.dedanche.sp404companion.core.audio

/**
 * Reject corrupt numbers before they reach UI formatting; normalize supported, finite patch values.
 * Note: newer engines (HandPercPatch) define `.validated()`
 * on their own patch classes using non-throwing `.bounded(...)` fallback clamping.
 */
private fun requireFinite(vararg values: Float) {
    require(values.all { it.isFinite() }) { "Preset contains non-finite numeric values" }
}

fun DrumPatch.validated(): DrumPatch {
    requireFinite(pitchHz, decayMs, sweep, noise, toneHz, drive, attackMs, level, pitchDecayMs,
        noiseDecayMs, velocityTone, velocityAttack, bellRatio, bellDamping, resonance,
        transientPunch, snareSnappy, analogDrift, sustainPunch, clapSpreadMs, clickLevel,
        filterEnvSemi, filterDecayMs, noiseColorQ, bridgeMix)
    val maxDecay = when (voice) {
        DrumVoice.KICK, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> 2200f
        DrumVoice.CLAP, DrumVoice.TOM -> 1200f
        else -> 600f
    }
    val tr606Info = if (rhythmModel == VaRhythmModel.TR606) Tr606Hardware.info(Tr606Hardware.voiceIndex(seed)) else null
    val effectiveMinDecay = if (tr606Info != null) maxOf(minimumDecayMs, tr606Info.nominalDecayMs * 0.1f) else minimumDecayMs
    val effectiveMaxDecay = if (tr606Info != null) tr606Info.nominalDecayMs * 1.8f else maxDecay
    val minTone = if (voice == DrumVoice.KICK || voice == DrumVoice.TOM || voice == DrumVoice.PERC) 180f else 800f
    val normalizedNoiseDecay = if (noiseDecayMs <= 0f) 0f else noiseDecayMs.coerceIn(5f, maxDecay)
    return copy(pitchHz = pitchHz.coerceIn(pitchRange), decayMs = decayMs.coerceIn(effectiveMinDecay, effectiveMaxDecay),
        sweep = sweep.coerceIn(0f, 1f), noise = noise.coerceIn(0f, 1f), toneHz = toneHz.coerceIn(minTone, 18000f),
        drive = drive.coerceIn(0f, 1f), attackMs = attackMs.coerceIn(.1f, 30f), level = level.coerceIn(0f, 1f),
        pitchDecayMs = pitchDecayMs.coerceIn(1f, 300f), noiseDecayMs = normalizedNoiseDecay,
        velocityTone = velocityTone.coerceIn(0f, 1f), velocityAttack = velocityAttack.coerceIn(0f, 1f),
        bellRatio = bellRatio.coerceIn(1f, 3f), bellDamping = bellDamping.coerceIn(0f, 1f),
        resonance = resonance.coerceIn(.5f, 8f), transientPunch = transientPunch.coerceIn(-1f, 1f),
        snareSnappy = snareSnappy.coerceIn(0f, 1f), analogDrift = analogDrift.coerceIn(0f, 1f),
        sustainPunch = sustainPunch.coerceIn(-1f, 1f), clapSpreadMs = clapSpreadMs.coerceIn(4f, 28f),
        clickLevel = clickLevel.coerceIn(0f, 1f),
        filterEnvSemi = filterEnvSemi.coerceIn(-36f, 48f),
        filterDecayMs = filterDecayMs.coerceIn(4f, 600f),
        noiseColorQ = noiseColorQ.coerceIn(0f, 6f),
        bridgeMix = bridgeMix.coerceIn(0f, 1f))
}

fun Sub808Patch.validated(): Sub808Patch {
    requireFinite(tuneCents, attackMs, decayMs, sustainLevel, releaseMs, punchSemi, punchDecayMs,
        drive, toneHz, subOsc, secondHarmonic, velocitySens, level, resonance, glideMs,
        transientPunch, clickLevel, thirdHarmonic, sustainPunch, phaseStartDeg, lfoRate,
        lfoDepth, noiseGrit, detuneCents, filterEnvSemi, subHarmonicShape, filterDecayMs, waveShapeMix, tempoBpm, accent)
    return copy(rootNote = rootNote.coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE),
        tuneCents = tuneCents.coerceIn(-50f, 50f), attackMs = attackMs.coerceIn(.5f, 500f),
        decayMs = decayMs.coerceIn(50f, 3000f), sustainLevel = sustainLevel.coerceIn(0f, 1f),
        releaseMs = releaseMs.coerceIn(10f, 1000f), punchSemi = punchSemi.coerceIn(-24f, 24f),
        punchDecayMs = punchDecayMs.coerceIn(2f, 150f), drive = drive.coerceIn(0f, 1f),
        toneHz = toneHz.coerceIn(150f, 12000f), subOsc = subOsc.coerceIn(0f, 1f),
        secondHarmonic = secondHarmonic.coerceIn(0f, 1f), velocitySens = velocitySens.coerceIn(0f, 1f),
        level = level.coerceIn(0f, 1f), resonance = resonance.coerceIn(.5f, 8f),
        glideMs = glideMs.coerceIn(0f, 300f), transientPunch = transientPunch.coerceIn(-1f, 1f),
        clickLevel = clickLevel.coerceIn(0f, 1f), thirdHarmonic = thirdHarmonic.coerceIn(0f, 1f),
        sustainPunch = sustainPunch.coerceIn(-1f, 1f), phaseStartDeg = phaseStartDeg.coerceIn(0f, 360f),
        lfoRate = lfoRate.coerceIn(0f, 10f), lfoDepth = lfoDepth.coerceIn(0f, 1f),
        noiseGrit = noiseGrit.coerceIn(0f, 1f),
        detuneCents = detuneCents.coerceIn(0f, 40f),
        filterEnvSemi = filterEnvSemi.coerceIn(-24f, 36f),
        subHarmonicShape = subHarmonicShape.coerceIn(0f, 1f),
        glideFromNote = glideFromNote?.coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE),
        filterDecayMs = filterDecayMs.coerceIn(4f, 600f),
        waveShapeMix = waveShapeMix.coerceIn(0f, 1f), tempoBpm = tempoBpm.coerceIn(60f, 200f), accent = accent.coerceIn(0f, 1f))
}

fun FmDrumPatch.validated(): FmDrumPatch {
    require(renderVersion in 0..FmDrumSynth.REFINED_VERSION)
    require(filterStages in 0..2)
    requireFinite(op4FixedHz, metalBaseHz)
    fun operatorShape(shape: FmOperatorShape?): FmOperatorShape? = shape?.let {
        requireNotNull(it.waveform)
        requireFinite(it.attackMs, it.endLevel)
        it.copy(attackMs = it.attackMs.coerceIn(0f, 90f), endLevel = it.endLevel.coerceIn(0f, 1f))
    }
    fun snareGain(value: Float?): Float? = value?.let {
        requireFinite(it)
        it.coerceIn(0f, 1.6f)
    }
    requireFinite(
        carrierHz, decayMs, mod1Ratio, mod1Index, mod1DecayMs, mod2Ratio, mod2Index, mod2DecayMs,
        feedback, pitchSweepSemi, pitchDecayMs, noiseMix, noiseDecayMs, noiseHpHz, toneHz,
        resonance, drive, attackMs, transientPunch, level, phaseStartDeg, filterEnvSemi, filterDecayMs, fbDecayMs, modAttackMs,
        op4Ratio, op4Index, op4DecayMs, mod1FixedHz, mod2FixedHz,
        opDetuneCents, transientIndexBoost, modPitchSweepSemi, formantMix, vactrolLpg
    )
    val minDecay = if (voice == DrumVoice.CLOSED_HAT || voice == DrumVoice.RIMSHOT) 12f else 20f
    return copy(
        carrierHz = carrierHz.coerceIn(28f, 12000f),
        decayMs = decayMs.coerceIn(minDecay, 1400f),
        mod1Ratio = mod1Ratio.coerceIn(0.25f, 16f),
        mod1Index = mod1Index.coerceIn(0f, 14f),
        mod1DecayMs = mod1DecayMs.coerceIn(2f, 800f),
        mod2Ratio = mod2Ratio.coerceIn(0.25f, 24f),
        mod2Index = mod2Index.coerceIn(0f, 14f),
        mod2DecayMs = mod2DecayMs.coerceIn(2f, 600f),
        feedback = feedback.coerceIn(0f, 1f),
        pitchSweepSemi = pitchSweepSemi.coerceIn(-24f, 42f),
        pitchDecayMs = pitchDecayMs.coerceIn(1f, 300f),
        noiseMix = noiseMix.coerceIn(0f, 1f),
        noiseDecayMs = if (noiseDecayMs <= 0f) 0f else noiseDecayMs.coerceIn(5f, 1400f),
        noiseHpHz = noiseHpHz.coerceIn(300f, 14000f),
        toneHz = toneHz.coerceIn(400f, 18000f),
        resonance = resonance.coerceIn(0.5f, 8f),
        drive = drive.coerceIn(0f, 1f),
        attackMs = attackMs.coerceIn(0.1f, 30f),
        transientPunch = transientPunch.coerceIn(-1f, 1f),
        level = level.coerceIn(0f, 1f),
        phaseStartDeg = phaseStartDeg.coerceIn(0f, 360f),
        filterEnvSemi = filterEnvSemi.coerceIn(-36f, 48f),
        filterDecayMs = filterDecayMs.coerceIn(5f, 800f),
        fbDecayMs = fbDecayMs.coerceIn(4f, 600f),
        modAttackMs = modAttackMs.coerceIn(0f, 60f),
        op4Ratio = op4Ratio.coerceIn(0.25f, 32f),
        op4Index = op4Index.coerceIn(0f, 14f),
        op4DecayMs = op4DecayMs.coerceIn(2f, 600f),
        mod1FixedHz = mod1FixedHz.coerceIn(0f, 16000f),
        mod2FixedHz = mod2FixedHz.coerceIn(0f, 16000f),
        modPitchSweepSemi = modPitchSweepSemi.coerceIn(-36f, 48f),
        formantMix = formantMix.coerceIn(0f, 1f),
        vactrolLpg = vactrolLpg.coerceIn(0f, 1f),
        chordSemitones = normalizedFmChordSteps(chordSemitones),
        opDetuneCents = opDetuneCents.coerceIn(0f, 35f),
        transientIndexBoost = transientIndexBoost.coerceIn(0f, 1f),
        operator1 = operatorShape(operator1),
        operator2 = operatorShape(operator2),
        operator3 = operatorShape(operator3),
        operator4 = operatorShape(operator4),
        op4FixedHz = op4FixedHz.coerceIn(0f, 16000f),
        metalBaseHz = if (metalBaseHz <= 0f) 0f else metalBaseHz.coerceIn(800f, 3500f),
        snareShellGain = snareGain(snareShellGain),
        snareWireGain = snareGain(snareWireGain)
    )
}

fun ModalDrumPatch.validated(): ModalDrumPatch {
    requireFinite(
        fundamentalHz, decayMs, resonanceQ, damping, malletHardness, pitchBendSemi,
        pitchBendMs, wireMix, wireDecayMs, wireHpHz, waveguideMix, waveguideFeedback,
        waveguideDamp, stiffness, shellRoomMix, toneHz, drive, attackMs, transientPunch, level,
        strikePosition
    )
    return copy(
        fundamentalHz = fundamentalHz.coerceIn(32f, 8000f),
        decayMs = decayMs.coerceIn(25f, 1600f),
        resonanceQ = resonanceQ.coerceIn(3f, 140f),
        damping = damping.coerceIn(0f, 1f),
        malletHardness = malletHardness.coerceIn(0f, 1f),
        pitchBendSemi = pitchBendSemi.coerceIn(-18f, 24f),
        pitchBendMs = pitchBendMs.coerceIn(4f, 400f),
        wireMix = wireMix.coerceIn(0f, 1f),
        wireDecayMs = wireDecayMs.coerceIn(10f, 800f),
        wireHpHz = wireHpHz.coerceIn(400f, 14000f),
        waveguideMix = waveguideMix.coerceIn(0f, 1f),
        waveguideFeedback = waveguideFeedback.coerceIn(0.75f, 0.997f),
        waveguideDamp = waveguideDamp.coerceIn(0.02f, 0.92f),
        stiffness = stiffness.coerceIn(0f, 0.15f),
        shellRoomMix = shellRoomMix.coerceIn(0f, 0.5f),
        toneHz = toneHz.coerceIn(500f, 18000f),
        drive = drive.coerceIn(0f, 1f),
        attackMs = attackMs.coerceIn(0.1f, 30f),
        transientPunch = transientPunch.coerceIn(-1f, 1f),
        level = level.coerceIn(0f, 1f),
        strikePosition = strikePosition.coerceIn(0.05f, 0.5f)
    )
}

fun ChipDrumPatch.validated(): ChipDrumPatch {
    val registerEngines = listOf(
        nesProgramVersion != 0 || nesExpansionProfile != NesExpansionProfile.NONE,
        ay38910,
        huc6280,
        sid8580,
        saa1099,
        amigaPaula,
        dmgApu,
        megaDrivePsg,
        sid6581,
        pokeyProgramVersion != 0
    ).count { it }
    require(registerEngines <= 1) { "Chip drum patch selects multiple register engines" }

    require(!pokeyXor || pokeyProgramVersion == AtariPokeyKit.VERSION)
    require(!ay38910 || ay38910ProgramVersion == Ay38910Kit.VERSION)
    require(!huc6280 || huc6280ProgramVersion == Huc6280Kit.VERSION)
    require(!sid8580 || sid8580ProgramVersion == Sid8580Kit.VERSION)
    require(!saa1099 || saa1099ProgramVersion == Saa1099Kit.VERSION)
    require(!amigaPaula || amigaPaulaProgramVersion == AmigaPaulaKit.VERSION)
    require(ay38910 || ay38910ProgramVersion == 0)
    require(huc6280 || huc6280ProgramVersion == 0)
    require(sid8580 || sid8580ProgramVersion == 0)
    require(saa1099 || saa1099ProgramVersion == 0)
    require(amigaPaula || amigaPaulaProgramVersion == 0)
    require(!ay38910 || (nesProgramVersion == 0 && nesExpansionProfile == NesExpansionProfile.NONE &&
        !dmgApu && !megaDrivePsg && !sid6581 && pokeyProgramVersion == 0))
    require(!ay38910 || Ay38910Kit.supports(waveform))
    require(!huc6280 || (nesProgramVersion == 0 && nesExpansionProfile == NesExpansionProfile.NONE &&
        !ay38910 && !dmgApu && !megaDrivePsg && !sid6581 && pokeyProgramVersion == 0))
    require(!huc6280 || Huc6280Kit.supports(waveform))
    require(!sid8580 || Sid8580Kit.supports(waveform))
    require(!saa1099 || Saa1099Kit.supports(waveform))
    require(!amigaPaula || AmigaPaulaKit.supports(waveform))
    val usesMmc5Pcm = nesProgramVersion == NesChipKit.MMC5_PCM_VERSION &&
        nesExpansionProfile == NesExpansionProfile.MMC5
    require(nesExpansionProfile == NesExpansionProfile.NONE || usesMmc5Pcm ||
        (nesProgramVersion == NesChipKit.CURRENT_VERSION && NesExpansionProfile.entries.contains(nesExpansionProfile)))
    require(pokeyProgramVersion == 0 || (pokeyProgramVersion == AtariPokeyKit.VERSION &&
        nesProgramVersion == 0 && !dmgApu && !megaDrivePsg && !sid6581 && AtariPokeyKit.supports(waveform)))
    require(!dmgApu || (nesProgramVersion == 0 && DmgChipKit.supports(waveform)))
    require(!megaDrivePsg || (!dmgApu && nesProgramVersion == 0 && MegaDrivePsgKit.supports(waveform)))
    require(!sid6581 || (!dmgApu && !megaDrivePsg && nesProgramVersion == 0 && Sid6581Kit.supports(waveform)))
    require(sidProgramVersion == 0 || usesRefinedSid)
    require(nesProgramVersion == 0 ||
        ((nesProgramVersion in NesChipKit.VERSION_1..NesChipKit.CURRENT_VERSION || usesMmc5Pcm) &&
            NesChipKit.supports(waveform)))
    requireFinite(
        baseHz, decayMs, pitchSweepSemi, pitchDecayMs, tickRateHz, dutyCycleEnd,
        noiseMix, lfsrRateHz, toneHz, resonance, filterEnvSemi, drive, attackMs, transientPunch, level,
        ringModRatio
    )
    val minimumPitch = when {
        dmgApu -> DmgChipKit.minimumPitch(waveform)
        megaDrivePsg && !waveform.isNoiseOnly -> MegaDrivePsgKit.MIN_TONE_HZ
        else -> 28f
    }
    return copy(
        baseHz = baseHz.coerceIn(minimumPitch, if (sid6581 || sid8580) Sid6581.frequencyHz(65535).toFloat() else 12000f),
        decayMs = decayMs.coerceIn(20f, 1200f),
        pitchSweepSemi = pitchSweepSemi.coerceIn(-24f, 42f),
        pitchDecayMs = pitchDecayMs.coerceIn(2f, 300f),
        tickRateHz = tickRateHz.coerceIn(0f, 240f),
        dutyCycleEnd = if (dutyCycleEnd < 0f) -1f else dutyCycleEnd.coerceIn(0.05f, 0.95f),
        noiseMix = noiseMix.coerceIn(0f, 1f),
        lfsrRateHz = when {
            dmgApu -> DmgChipKit.noiseClockHz(lfsrRateHz)
            megaDrivePsg -> MegaDrivePsgKit.noiseClockHz(lfsrRateHz)
            pokeyProgramVersion != 0 -> AtariPokeyKit.noiseClockHz(this)
            sid6581 -> Sid6581Kit.noiseClockHz(lfsrRateHz.coerceIn(300f, if (usesRefinedSid) Sid6581.MAX_NOISE_HZ else 48000f))
            else -> lfsrRateHz.coerceIn(300f, 48000f)
        },
        arpSemitones = arpSemitones.take(64).map { it.coerceIn(-24, 36) }.toIntArray().let { if (it.isEmpty()) intArrayOf(0) else it },
        arpTickDiv = arpTickDiv.coerceIn(1, 4),
        arpMode = arpMode.coerceIn(0, 2),
        bitDepth = bitDepth.coerceIn(3, 8),
        toneHz = if (sid6581) {
            Sid6581.cutoffHz(Sid6581.cutoffWord(toneHz.toDouble(), usesRefinedSid), usesRefinedSid)
        } else if (sid8580) {
            toneHz.coerceIn(Sid6581.MIN_CUTOFF_HZ, 18000f)
        } else toneHz.coerceIn(500f, 18000f),
        resonance = if (sid6581 || sid8580) Sid6581Kit.resonanceQ(resonance) else resonance.coerceIn(0.5f, 8f),
        filterEnvSemi = filterEnvSemi.coerceIn(-36f, 48f),
        drive = drive.coerceIn(0f, 1f),
        attackMs = attackMs.coerceIn(0.1f, 30f),
        transientPunch = transientPunch.coerceIn(-1f, 1f),
        level = level.coerceIn(0f, 1f),
        ringModRatio = ringModRatio.coerceIn(0.25f, 8f)
    )
}

fun AdditiveDrumPatch.validated(): AdditiveDrumPatch {
    requireFinite(
        fundamentalHz, decayMs, harmonicStretch, oddEvenBalance,
        spectralTilt, highPartialDecayExp, formantCenter, formantDepth, formantSweep, combRate, combDepth,
        spectralShiftHz, pitchSweepSemi, pitchDecayMs, noiseMix,
        noiseDecayMs, noiseHpHz, toneHz, resonance, drive,
        attackMs, transientPunch, level,
        partialBloomMs, phaseCoupling, malletHardness
    )
    return copy(
        fundamentalHz = fundamentalHz.coerceIn(28f, 8000f),
        decayMs = decayMs.coerceIn(25f, 1800f),
        partialCount = partialCount.coerceIn(4, 24),
        harmonicStretch = harmonicStretch.coerceIn(-0.35f, 1.5f),
        oddEvenBalance = oddEvenBalance.coerceIn(-1f, 1f),
        spectralTilt = spectralTilt.coerceIn(0f, 1f),
        highPartialDecayExp = highPartialDecayExp.coerceIn(0.2f, 4.0f),
        formantCenter = formantCenter.coerceIn(1f, 20f),
        formantDepth = formantDepth.coerceIn(0f, 1f),
        formantSweep = formantSweep.coerceIn(-12f, 12f),
        combRate = combRate.coerceIn(0f, 8f),
        combDepth = combDepth.coerceIn(0f, 1f),
        spectralShiftHz = spectralShiftHz.coerceIn(-350f, 700f),
        pitchSweepSemi = pitchSweepSemi.coerceIn(-24f, 48f),
        pitchDecayMs = pitchDecayMs.coerceIn(2f, 400f),
        noiseMix = noiseMix.coerceIn(0f, 1f),
        noiseDecayMs = noiseDecayMs.coerceIn(5f, 900f),
        noiseHpHz = noiseHpHz.coerceIn(200f, 14000f),
        toneHz = toneHz.coerceIn(400f, 18500f),
        resonance = resonance.coerceIn(0.5f, 8f),
        drive = drive.coerceIn(0f, 1f),
        attackMs = attackMs.coerceIn(0.2f, 40f),
        transientPunch = transientPunch.coerceIn(-1f, 1f),
        level = level.coerceIn(0f, 1f),
        partialBloomMs = partialBloomMs.coerceIn(0f, 180f),
        phaseCoupling = phaseCoupling.coerceIn(0f, 1f),
        malletHardness = malletHardness.coerceIn(0f, 1f)
    )
}
