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

fun PdGrainDrumPatch.validated(): PdGrainDrumPatch {
    requireFinite(
        carrierHz, decayMs, pdAmount, pdDecayMs, pdResonanceHarm, pitchSweepSemi, pitchDecayMs,
        grainMix, grainDecayMs, grainSizeMs, grainDensityHz, grainCenterHz, grainQ, grainSkew, grainSweepSemi, grainJitterHz,
        toneHz, resonance, drive, attackMs, transientPunch, level,
        dualLineMix, dualLineDetuneCents, grainParallelBypass, grainScrubChirp
    )
    return copy(
        carrierHz = carrierHz.coerceIn(28f, 10000f),
        decayMs = decayMs.coerceIn(20f, 1400f),
        pdAmount = pdAmount.coerceIn(0f, 1f),
        pdDecayMs = pdDecayMs.coerceIn(3f, 800f),
        pdResonanceHarm = pdResonanceHarm.coerceIn(1f, 12f),
        pitchSweepSemi = pitchSweepSemi.coerceIn(-24f, 42f),
        pitchDecayMs = pitchDecayMs.coerceIn(1f, 300f),
        grainMix = grainMix.coerceIn(0f, 1f),
        grainDecayMs = grainDecayMs.coerceIn(10f, 900f),
        grainSizeMs = grainSizeMs.coerceIn(4f, 50f),
        grainDensityHz = grainDensityHz.coerceIn(20f, 650f),
        grainCenterHz = grainCenterHz.coerceIn(300f, 15000f),
        grainQ = grainQ.coerceIn(0.6f, 8f),
        grainSkew = grainSkew.coerceIn(0.08f, 0.85f),
        grainSweepSemi = grainSweepSemi.coerceIn(-24f, 24f),
        grainJitterHz = grainJitterHz.coerceIn(0f, 4000f),
        toneHz = toneHz.coerceIn(400f, 18000f),
        resonance = resonance.coerceIn(0.5f, 8f),
        drive = drive.coerceIn(0f, 1f),
        attackMs = attackMs.coerceIn(0.1f, 30f),
        transientPunch = transientPunch.coerceIn(-1f, 1f),
        level = level.coerceIn(0f, 1f),
        dualLineMix = dualLineMix.coerceIn(0f, 1f),
        dualLineDetuneCents = dualLineDetuneCents.coerceIn(-100f, 100f),
        grainParallelBypass = grainParallelBypass.coerceIn(0f, 1f),
        grainScrubChirp = grainScrubChirp.coerceIn(0f, 1f)
    )
}
