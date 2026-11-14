package com.dedanche.sp404companion.core.audio

/** Reject corrupt numbers before they reach UI formatting; normalize supported, finite patch values. */
private fun requireFinite(vararg values: Float) {
    require(values.all { it.isFinite() }) { "Preset contains non-finite numeric values" }
}

fun DrumPatch.validated(): DrumPatch {
    requireFinite(pitchHz, decayMs, sweep, noise, toneHz, drive, attackMs, level, pitchDecayMs,
        noiseDecayMs, velocityTone, velocityAttack, bellRatio, bellDamping, resonance,
        transientPunch, snareSnappy, analogDrift, sustainPunch, clapSpreadMs, clickLevel,
        filterEnvSemi, filterDecayMs, noiseColorQ, bridgeMix)
    return copy(pitchHz = pitchHz.coerceIn(voice.pitchRange), decayMs = decayMs.coerceIn(20f, 600f),
        sweep = sweep.coerceIn(0f, 1f), noise = noise.coerceIn(0f, 1f), toneHz = toneHz.coerceIn(800f, 18000f),
        drive = drive.coerceIn(0f, 1f), attackMs = attackMs.coerceIn(.1f, 30f), level = level.coerceIn(0f, 1f),
        pitchDecayMs = pitchDecayMs.coerceIn(1f, 300f), noiseDecayMs = noiseDecayMs.coerceIn(0f, 600f),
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
    requireFinite(
        carrierHz, decayMs, mod1Ratio, mod1Index, mod1DecayMs, mod2Ratio, mod2Index, mod2DecayMs,
        feedback, pitchSweepSemi, pitchDecayMs, noiseMix, noiseDecayMs, noiseHpHz, toneHz,
        resonance, drive, attackMs, transientPunch, level, phaseStartDeg, filterEnvSemi, filterDecayMs, fbDecayMs, modAttackMs,
        op4Ratio, op4Index, op4DecayMs, mod1FixedHz, mod2FixedHz
    )
    return copy(
        carrierHz = carrierHz.coerceIn(28f, 12000f),
        decayMs = decayMs.coerceIn(20f, 1400f),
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
        noiseDecayMs = noiseDecayMs.coerceIn(0f, 900f),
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
        mod2FixedHz = mod2FixedHz.coerceIn(0f, 16000f)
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
    requireFinite(
        baseHz, decayMs, pitchSweepSemi, pitchDecayMs, tickRateHz, dutyCycleEnd,
        noiseMix, lfsrRateHz, toneHz, resonance, filterEnvSemi, drive, attackMs, transientPunch, level,
        ringModRatio
    )
    return copy(
        baseHz = baseHz.coerceIn(28f, 12000f),
        decayMs = decayMs.coerceIn(20f, 1200f),
        pitchSweepSemi = pitchSweepSemi.coerceIn(-24f, 42f),
        pitchDecayMs = pitchDecayMs.coerceIn(2f, 300f),
        tickRateHz = tickRateHz.coerceIn(0f, 240f),
        dutyCycleEnd = if (dutyCycleEnd < 0f) -1f else dutyCycleEnd.coerceIn(0.05f, 0.95f),
        noiseMix = noiseMix.coerceIn(0f, 1f),
        lfsrRateHz = lfsrRateHz.coerceIn(300f, 48000f),
        arpTickDiv = arpTickDiv.coerceIn(1, 4),
        arpMode = arpMode.coerceIn(0, 2),
        bitDepth = bitDepth.coerceIn(3, 8),
        toneHz = toneHz.coerceIn(500f, 18000f),
        resonance = resonance.coerceIn(0.5f, 8f),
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
        attackMs, transientPunch, level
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
        level = level.coerceIn(0f, 1f)
    )
}

fun WestCoastDrumPatch.validated(): WestCoastDrumPatch {
    requireFinite(
        carrierHz, decayMs, foldDrive, foldSymmetry, symmetryModDepth, foldEnvAmount, modRatio, modIndex, modDecayMs,
        modFeedback, subMix, steppedModRateHz, vactrolRingMs, lpgResonance, pitchSweepSemi, pitchDecayMs, noiseMix, noiseDecayMs, noiseHpHz,
        toneHz, drive, attackMs, transientPunch, level
    )
    return copy(
        carrierHz = carrierHz.coerceIn(24f, 10000f),
        decayMs = decayMs.coerceIn(20f, 1600f),
        foldDrive = foldDrive.coerceIn(0f, 8f),
        foldSymmetry = foldSymmetry.coerceIn(-0.6f, 0.6f),
        symmetryModDepth = symmetryModDepth.coerceIn(0f, 1f),
        foldEnvAmount = foldEnvAmount.coerceIn(0f, 1f),
        modRatio = modRatio.coerceIn(0.25f, 16f),
        modIndex = modIndex.coerceIn(0f, 10f),
        modDecayMs = modDecayMs.coerceIn(4f, 600f),
        modFeedback = modFeedback.coerceIn(0f, 0.75f),
        subMix = subMix.coerceIn(0f, 0.8f),
        steppedModRateHz = steppedModRateHz.coerceIn(0f, 120f),
        vactrolRingMs = vactrolRingMs.coerceIn(15f, 900f),
        lpgResonance = lpgResonance.coerceIn(0.6f, 6.5f),
        pitchSweepSemi = pitchSweepSemi.coerceIn(-24f, 48f),
        pitchDecayMs = pitchDecayMs.coerceIn(2f, 300f),
        noiseMix = noiseMix.coerceIn(0f, 1f),
        noiseDecayMs = noiseDecayMs.coerceIn(5f, 800f),
        noiseHpHz = noiseHpHz.coerceIn(200f, 14000f),
        toneHz = toneHz.coerceIn(350f, 18500f),
        drive = drive.coerceIn(0f, 1f),
        attackMs = attackMs.coerceIn(0.1f, 30f),
        transientPunch = transientPunch.coerceIn(-1f, 1f),
        level = level.coerceIn(0f, 1f)
    )
}

fun ChordStabPatch.validated(): ChordStabPatch {
    requireFinite(
        decayMs, unisonDetuneCents, chorusMix, tapeEchoMix, tapeEchoMs, wowFlutter,
        strumMs, cutoffHz, resonance, filterEnvSemi, filterDecayMs, pitchSweepSemi, pitchDecayMs,
        attackMs, noiseMix, drive, transientPunch, level
    )
    return copy(
        rootMidi = rootMidi.coerceIn(24, 84),
        inversion = inversion.coerceIn(-3, 3),
        decayMs = decayMs.coerceIn(45f, 2200f),
        unisonDetuneCents = unisonDetuneCents.coerceIn(0f, 45f),
        chorusMix = chorusMix.coerceIn(0f, 1f),
        tapeEchoMix = tapeEchoMix.coerceIn(0f, 0.85f),
        tapeEchoMs = tapeEchoMs.coerceIn(40f, 450f),
        wowFlutter = wowFlutter.coerceIn(0f, 1f),
        strumMs = strumMs.coerceIn(0f, 28f),
        cutoffHz = cutoffHz.coerceIn(280f, 18500f),
        resonance = resonance.coerceIn(0.5f, 5.5f),
        filterEnvSemi = filterEnvSemi.coerceIn(-24f, 48f),
        filterDecayMs = filterDecayMs.coerceIn(8f, 1200f),
        pitchSweepSemi = pitchSweepSemi.coerceIn(-12f, 24f),
        pitchDecayMs = pitchDecayMs.coerceIn(4f, 300f),
        attackMs = attackMs.coerceIn(0.3f, 120f),
        noiseMix = noiseMix.coerceIn(0f, 0.6f),
        drive = drive.coerceIn(0f, 1f),
        transientPunch = transientPunch.coerceIn(-1f, 1f),
        level = level.coerceIn(0f, 1f)
    )
}
