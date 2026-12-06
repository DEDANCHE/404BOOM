package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure stateless pad patch tweaking, mutation, and raw-PCM DSP processing extracted from
 * [RandomPadGeneratorViewModel]. Zero Android or ViewModel dependencies.
 */
internal object PadTweakEngine {
    fun applyPadTweak(
        kp: KitPad,
        pitchDeltaSemis: Float,
        decayMult: Float,
        toneMult: Float,
        driveDelta: Float,
        punchDelta: Float,
        resDelta: Float,
        articulation: VoiceArticulation?,
        handPercArticulation: HandPercArticulation?,
        checkCancel: () -> Unit
    ): KitPad {
        val pitchRatio = 2.0.pow(pitchDeltaSemis / 12.0).toFloat()
        val subDecayMult = sqrt(decayMult.toDouble()).toFloat()
        val subToneMult = sqrt(toneMult.toDouble()).toFloat()
        val toneTilt = toneMult - 1f
            val updatedKitPad: KitPad = when {
                kp.drumPatch != null -> {
                    val p = kp.drumPatch.copy(
                        articulation = articulation ?: kp.drumPatch.articulation,
                        pitchHz = kp.drumPatch.pitchHz * pitchRatio,
                        decayMs = kp.drumPatch.decayMs * decayMult,
                        noiseDecayMs = if (kp.drumPatch.noiseDecayMs > 0f) kp.drumPatch.noiseDecayMs * decayMult else 0f,
                        pitchDecayMs = kp.drumPatch.pitchDecayMs * subDecayMult,
                        filterDecayMs = kp.drumPatch.filterDecayMs * subDecayMult,
                        toneHz = kp.drumPatch.toneHz * toneMult,
                        filterEnvSemi = kp.drumPatch.filterEnvSemi + toneTilt * 10f,
                        drive = kp.drumPatch.drive + driveDelta,
                        bridgeMix = kp.drumPatch.bridgeMix + driveDelta * 0.25f,
                        transientPunch = kp.drumPatch.transientPunch + punchDelta,
                        snareSnappy = kp.drumPatch.snareSnappy + punchDelta * 0.6f,
                        sweep = kp.drumPatch.sweep + punchDelta * 0.35f,
                        resonance = kp.drumPatch.resonance + resDelta
                    ).validated()
                    kp.copy(drumPatch = p, pcm = ShortArray(0))
                }
                kp.sub808Patch != null -> {
                    val semiInt = pitchDeltaSemis.roundToInt()
                    val oldRoot = kp.sub808Patch.rootNote
                    val newRoot = (oldRoot + semiInt).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
                    val oldGlideFrom = kp.sub808Patch.glideFromNote
                    val newGlideFrom = oldGlideFrom?.let { (it + semiInt).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE) }
                    val p = kp.sub808Patch.copy(
                        rootNote = newRoot,
                        glideFromNote = newGlideFrom,
                        decayMs = kp.sub808Patch.decayMs * decayMult,
                        releaseMs = kp.sub808Patch.releaseMs * subDecayMult,
                        filterDecayMs = kp.sub808Patch.filterDecayMs * subDecayMult,
                        toneHz = kp.sub808Patch.toneHz * toneMult,
                        filterEnvSemi = kp.sub808Patch.filterEnvSemi + toneTilt * 10f,
                        secondHarmonic = kp.sub808Patch.secondHarmonic + toneTilt * 0.14f,
                        waveShapeMix = kp.sub808Patch.waveShapeMix + toneTilt * 0.12f,
                        drive = kp.sub808Patch.drive + driveDelta,
                        subHarmonicShape = (kp.sub808Patch.subHarmonicShape + driveDelta * 0.25f).coerceIn(0f, 1f),
                        transientPunch = kp.sub808Patch.transientPunch + punchDelta,
                        punchSemi = kp.sub808Patch.punchSemi + punchDelta * 12f,
                        clickLevel = kp.sub808Patch.clickLevel + punchDelta * 0.5f,
                        accent = if (kp.sub808Patch.accent > 0f || kp.sub808Patch.ladderFilter) {
                            (kp.sub808Patch.accent + punchDelta * 0.35f).coerceIn(0f, 1f)
                        } else kp.sub808Patch.accent,
                        resonance = kp.sub808Patch.resonance + resDelta
                    ).validated()
                    val updatedName = if (semiInt != 0) {
                        var nm = kp.name
                        if (oldGlideFrom != null && newGlideFrom != null) {
                            nm = nm.replace(
                                "${Sub808Synth.noteName(oldGlideFrom)}>${Sub808Synth.noteName(oldRoot)}",
                                "${Sub808Synth.noteName(newGlideFrom)}>${Sub808Synth.noteName(newRoot)}"
                            )
                        } else {
                            nm = nm.replace(Sub808Synth.noteName(oldRoot), Sub808Synth.noteName(newRoot))
                        }
                        nm
                    } else kp.name
                    kp.copy(name = updatedName, sub808Patch = p, pcm = ShortArray(0))
                }
                kp.fmPatch != null -> {
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(kp.fmPatch.carrierHz / 440.0)).roundToInt()
                    val namedNote = kp.name == "FMKick " + Sub808Synth.noteName(nominalMidi)
                    val p = kp.fmPatch.copy(
                        articulation = articulation ?: kp.fmPatch.articulation,
                        carrierHz = kp.fmPatch.carrierHz * pitchRatio,
                        decayMs = kp.fmPatch.decayMs * decayMult,
                        mod1DecayMs = kp.fmPatch.mod1DecayMs * subDecayMult,
                        mod2DecayMs = kp.fmPatch.mod2DecayMs * subDecayMult,
                        op4DecayMs = kp.fmPatch.op4DecayMs * subDecayMult,
                        fbDecayMs = kp.fmPatch.fbDecayMs * subDecayMult,
                        noiseDecayMs = if (subDecayMult == 1f) kp.fmPatch.noiseDecayMs
                            else (if (kp.fmPatch.noiseDecayMs > 0f) kp.fmPatch.noiseDecayMs else kp.fmPatch.decayMs) * subDecayMult,
                        toneHz = kp.fmPatch.toneHz * toneMult,
                        mod1Index = kp.fmPatch.mod1Index * subToneMult,
                        mod2Index = kp.fmPatch.mod2Index * subToneMult,
                        op4Index = if (kp.fmPatch.op4Index > 0f) kp.fmPatch.op4Index * subToneMult else 0f,
                        filterEnvSemi = kp.fmPatch.filterEnvSemi + toneTilt * 10f + resDelta * 2.5f,
                        drive = kp.fmPatch.drive + driveDelta,
                        feedback = kp.fmPatch.feedback + driveDelta * 0.25f,
                        transientPunch = kp.fmPatch.transientPunch + punchDelta,
                        transientIndexBoost = (kp.fmPatch.transientIndexBoost + punchDelta * 0.45f).coerceIn(0f, 1f),
                        pitchSweepSemi = if (kp.fmPatch.pitchSweepSemi >= 0f && punchDelta < 0f) {
                            (kp.fmPatch.pitchSweepSemi + punchDelta * 14f).coerceAtLeast(0f)
                        } else {
                            kp.fmPatch.pitchSweepSemi + punchDelta * 14f
                        },
                        resonance = kp.fmPatch.resonance + resDelta
                    ).validated()
                    val updatedName = if (namedNote && pitchRatio != 1f) {
                        val updatedMidi = (69.0 + 12.0 * kotlin.math.log2(p.carrierHz / 440.0)).roundToInt()
                        "FMKick " + Sub808Synth.noteName(updatedMidi)
                    } else kp.name
                    kp.copy(name = updatedName, fmPatch = p, pcm = ShortArray(0))
                }
                kp.modalPatch != null -> {
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(kp.modalPatch.fundamentalHz / 440.0)).roundToInt()
                    val notePrefix = listOf("MdlKick ", "Taiko ").firstOrNull {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val p = kp.modalPatch.copy(
                        articulation = articulation ?: kp.modalPatch.articulation,
                        fundamentalHz = kp.modalPatch.fundamentalHz * pitchRatio,
                        decayMs = kp.modalPatch.decayMs * decayMult,
                        wireDecayMs = kp.modalPatch.wireDecayMs * subDecayMult,
                        toneHz = kp.modalPatch.toneHz * toneMult,
                        malletHardness = kp.modalPatch.malletHardness + toneTilt * 0.35f + punchDelta * 0.6f,
                        damping = kp.modalPatch.damping - toneTilt * 0.25f,
                        resonanceQ = kp.modalPatch.resonanceQ * subDecayMult * (1f + resDelta * 0.45f).coerceIn(0.55f, 1.8f),
                        drive = kp.modalPatch.drive + driveDelta,
                        waveguideFeedback = kp.modalPatch.waveguideFeedback + driveDelta * 0.04f,
                        transientPunch = kp.modalPatch.transientPunch + punchDelta,
                        pitchBendSemi = kp.modalPatch.pitchBendSemi + punchDelta * 6f
                    ).validated()
                    val updatedName = if (notePrefix != null && pitchRatio != 1f) {
                        val updatedMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        notePrefix + Sub808Synth.noteName(updatedMidi)
                    } else kp.name
                    kp.copy(name = updatedName, modalPatch = p, pcm = ShortArray(0))
                }
                kp.chipPatch != null -> {
                    val orig = kp.chipPatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.baseHz / 440.0)).roundToInt()
                    val notePrefix = listOf("Shatta DPCM ", "Shatta TriKick ", "Shatta PulseKick ", "DPCM ", "TriKick ", "PulseKick ").firstOrNull {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val noiseOnly = orig.waveform.isNoiseOnly
                    val registerApu = orig.usesRegisterChip
                    val clockSteps = when {
                        noiseOnly -> pitchDeltaSemis.roundToInt()
                        orig.waveform == ChipWaveform.HYBRID_TRI_LFSR -> toneMult.compareTo(1f)
                        else -> 0
                    }
                    val noiseRate = when {
                        orig.sid6581 -> orig.lfsrRateHz * (if (noiseOnly) pitchRatio else 1f)
                        registerApu && clockSteps == 0 -> orig.lfsrRateHz
                        orig.dmgApu -> DmgChipKit.stepNoiseClock(orig.lfsrRateHz, clockSteps)
                        orig.megaDrivePsg -> MegaDrivePsgKit.stepNoiseClock(orig.lfsrRateHz, clockSteps)
                        orig.pokeyProgramVersion != 0 -> AtariPokeyKit.stepNoiseClock(orig, clockSteps)
                        orig.nesProgramVersion != 0 -> NesChipKit.stepNoiseClock(orig.lfsrRateHz, clockSteps)
                        orig.ay38910 -> Ay38910Kit.stepNoiseClock(orig.lfsrRateHz, clockSteps)
                        orig.huc6280 -> Huc6280Kit.stepNoiseClock(orig.lfsrRateHz, clockSteps)
                        else -> orig.lfsrRateHz * subToneMult * (if (noiseOnly) pitchRatio else 1f)
                    }
                    val nextSweep = if (orig.pokeyProgramVersion == 0 && punchDelta != 0f &&
                        (abs(orig.pitchSweepSemi) > 0.1f || orig.voice == DrumVoice.KICK || orig.voice == DrumVoice.TOM)
                    ) {
                        val sw = orig.pitchSweepSemi + punchDelta * 14f
                        when {
                            orig.pitchSweepSemi > 0f -> sw.coerceAtLeast(0f)
                            orig.pitchSweepSemi < 0f -> sw.coerceAtMost(0f)
                            else -> sw.coerceAtLeast(0f)
                        }
                    } else orig.pitchSweepSemi
                    val resEnvBoost = if (resDelta != 0f && (orig.sidNonlinearFilter || kotlin.math.abs(orig.filterEnvSemi) > 0.1f)) {
                        resDelta * 3.0f
                    } else 0f
                    val p = orig.copy(
                        articulation = articulation ?: orig.articulation,
                        baseHz = if (registerApu && noiseOnly) orig.baseHz else orig.baseHz * pitchRatio,
                        decayMs = orig.decayMs * decayMult,
                        pitchDecayMs = orig.pitchDecayMs * subDecayMult,
                        toneHz = if (registerApu && !orig.sid6581) orig.toneHz else orig.toneHz * toneMult,
                        lfsrRateHz = noiseRate,
                        noiseMix = if (orig.hasRegisterNoiseBlend) orig.noiseMix + driveDelta else orig.noiseMix,
                        filterEnvSemi = if (registerApu) orig.filterEnvSemi else orig.filterEnvSemi + toneTilt * 10f + resEnvBoost,
                        drive = if (registerApu || orig.hasRegisterNoiseBlend) orig.drive else orig.drive + driveDelta,
                        transientPunch = if (registerApu) orig.transientPunch else orig.transientPunch + punchDelta,
                        pitchSweepSemi = nextSweep,
                        resonance = if (registerApu && !orig.sid6581) orig.resonance else orig.resonance + resDelta
                    ).validated()
                    val updatedName = if (notePrefix != null && pitchRatio != 1f) {
                        val updatedMidi = (69.0 + 12.0 * kotlin.math.log2(p.baseHz / 440.0)).roundToInt()
                        notePrefix + Sub808Synth.noteName(updatedMidi)
                    } else kp.name
                    kp.copy(name = updatedName, chipPatch = p, pcm = ShortArray(0))
                }
                kp.additivePatch != null -> {
                    val orig = kp.additivePatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.fundamentalHz / 440.0)).roundToInt()
                    val namedNote = kp.name == "Add Kk " + Sub808Synth.noteName(nominalMidi)
                    val combCoupled = orig.combDepth > 0.02f || orig.spectralMode == AdditiveSpectralMode.COMB_PHASER
                    val formantCoupled = orig.formantDepth > 0.02f || orig.spectralMode == AdditiveSpectralMode.FORMANT_RESONANT
                    val stretchCoupled = orig.harmonicStretch > 0.05f || orig.spectralMode == AdditiveSpectralMode.COMB_PHASER
                    val nextStretch = if (stretchCoupled) {
                        val s = orig.harmonicStretch + driveDelta * 0.25f
                        if (orig.harmonicStretch >= 0f) s.coerceAtLeast(0f) else s
                    } else orig.harmonicStretch
                    val nextCoupling = if (orig.phaseCoupling > 0.01f || orig.spectralMode == AdditiveSpectralMode.METALLIC_INHARMONIC) {
                        (orig.phaseCoupling + driveDelta * 0.35f).coerceIn(0f, 1f)
                    } else orig.phaseCoupling
                    val nextSweep = if (kotlin.math.abs(orig.pitchSweepSemi) > 0.1f || orig.voice == DrumVoice.KICK || orig.voice == DrumVoice.TOM) {
                        val sw = orig.pitchSweepSemi + punchDelta * 12f
                        if (orig.pitchSweepSemi >= 0f) sw.coerceAtLeast(0f) else sw
                    } else orig.pitchSweepSemi
                    val p = orig.copy(
                        articulation = articulation ?: orig.articulation,
                        fundamentalHz = orig.fundamentalHz * pitchRatio,
                        decayMs = orig.decayMs * decayMult,
                        noiseDecayMs = orig.noiseDecayMs * subDecayMult,
                        toneHz = orig.toneHz * toneMult,
                        spectralTilt = orig.spectralTilt + toneTilt * 0.45f,
                        highPartialDecayExp = orig.highPartialDecayExp / subDecayMult.coerceIn(0.6f, 1.5f),
                        combDepth = if (combCoupled) orig.combDepth + resDelta * 0.14f else orig.combDepth,
                        formantCenter = if (formantCoupled) orig.formantCenter + resDelta * 1.1f else orig.formantCenter,
                        formantDepth = if (formantCoupled) orig.formantDepth + resDelta * 0.10f else orig.formantDepth,
                        drive = orig.drive + driveDelta,
                        harmonicStretch = nextStretch,
                        phaseCoupling = nextCoupling,
                        transientPunch = orig.transientPunch + punchDelta,
                        malletHardness = (orig.malletHardness + punchDelta * 0.45f).coerceIn(0f, 1f),
                        pitchSweepSemi = nextSweep,
                        resonance = orig.resonance + resDelta
                    ).validated()
                    val updatedName = if (namedNote && pitchRatio != 1f) {
                        val updatedMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        "Add Kk " + Sub808Synth.noteName(updatedMidi)
                    } else kp.name
                    kp.copy(name = updatedName, additivePatch = p, pcm = ShortArray(0))
                }
                kp.percPatch != null -> {
                    val p = kp.percPatch.copy(
                        articulation = handPercArticulation ?: kp.percPatch.articulation,
                        carrierHz = kp.percPatch.carrierHz * pitchRatio,
                        cavityHz = kp.percPatch.cavityHz * pitchRatio,
                        decayMs = kp.percPatch.decayMs * decayMult,
                        toneHz = kp.percPatch.toneHz * toneMult,
                        drive = kp.percPatch.drive + driveDelta,
                        slapSnap = kp.percPatch.slapSnap + punchDelta,
                        cavityMix = (kp.percPatch.cavityMix + resDelta * 0.08f).coerceIn(0f, 1f),
                        resonanceQ = kp.percPatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(kp.percPatch.carrierHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.carrierHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, percPatch = p, pcm = ShortArray(0))
                }
                kp.vintageDrumPatch != null -> {
                    val stored = kp.vintageDrumPatch
                    if (stored.usesSampleBank) {
                        val newDecay = when {
                            stored.hasSampleHatDecay ->
                                if (stored.decayScale <= 0.001f && decayMult > 1f) 0.15f else stored.decayScale * decayMult
                            stored.isRx5Voice || stored.isSp12Voice -> stored.decayScale * decayMult
                            else -> stored.decayScale
                        }
                        val patch = stored.copy(
                            pitchSemitones = stored.pitchSemitones + pitchDeltaSemis,
                            decayScale = newDecay
                        ).validated()
                        if (patch == stored) return kp
                        return kp.copy(vintageDrumPatch = patch, pcm = ShortArray(0), preserveRenderedAudio = false)
                    }
                    val enableModern = stored.modernMode || pitchDeltaSemis != 0f || decayMult != 1f ||
                        toneMult != 1f || driveDelta != 0f || punchDelta != 0f || resDelta != 0f
                    val orig = if (enableModern && !stored.modernMode) {
                        VintageDrumPatch(presetId = stored.presetId, level = stored.level, seed = stored.seed)
                    } else stored
                    val p = orig.copy(
                        modernMode = enableModern,
                        pitchSemitones = (orig.pitchSemitones + pitchDeltaSemis).coerceIn(-48f, 48f),
                        decayScale = (orig.decayScale * decayMult).coerceIn(0.05f, 6f),
                        damping = (orig.damping - toneTilt * 0.22f).coerceIn(0f, 1f),
                        saturation = (orig.saturation + driveDelta).coerceIn(0f, 1f),
                        transientShaper = (orig.transientShaper + punchDelta * 0.8f).coerceIn(-1f, 1f),
                        resonance = (orig.resonance + resDelta * 0.28f).coerceIn(0f, 1f)
                    ).validated()
                    kp.copy(vintageDrumPatch = p, pcm = ShortArray(0))
                }
                kp.sfx2Patch != null -> {
                    val p = kp.sfx2Patch.copy(
                        baseHz = kp.sfx2Patch.baseHz * pitchRatio,
                        drive = (kp.sfx2Patch.drive + driveDelta).coerceIn(0f, 1f),
                        modDepth = (kp.sfx2Patch.modDepth + punchDelta * 0.9f).coerceIn(0f, 1.5f),
                        durationMs = kp.sfx2Patch.durationMs * decayMult,
                        brightness = (kp.sfx2Patch.brightness + toneTilt * 0.25f).coerceIn(0.1f, 1f),
                        formantShift = (kp.sfx2Patch.formantShift * (1f + toneTilt * 0.14f)).coerceIn(0.65f, 1.55f),
                        resonanceQ = (kp.sfx2Patch.resonanceQ + resDelta).coerceIn(0.7f, 10f)
                    ).validated()
                    kp.copy(sfx2Patch = p, pcm = ShortArray(0))
                }
                kp.membranePatch != null -> {
                    val p = kp.membranePatch.copy(
                        fundamentalHz = kp.membranePatch.fundamentalHz * pitchRatio,
                        decayMs = kp.membranePatch.decayMs * decayMult,
                        wireDecayMs = if (kp.membranePatch.wireDecayMs > 0f) kp.membranePatch.wireDecayMs * decayMult else 0f,
                        cutoffHz = kp.membranePatch.cutoffHz * toneMult,
                        drive = kp.membranePatch.drive + driveDelta,
                        malletHardness = kp.membranePatch.malletHardness + punchDelta,
                        resonanceQ = kp.membranePatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(kp.membranePatch.fundamentalHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, membranePatch = p, pcm = ShortArray(0))
                }
                kp.africanPercPatch != null -> {
                    val p = kp.africanPercPatch.copy(
                        fundamentalHz = kp.africanPercPatch.fundamentalHz * pitchRatio,
                        cavityHz = kp.africanPercPatch.cavityHz * pitchRatio,
                        decayMs = kp.africanPercPatch.decayMs * decayMult,
                        cutoffHz = kp.africanPercPatch.cutoffHz * toneMult,
                        drive = kp.africanPercPatch.drive + driveDelta,
                        buzzAmount = kp.africanPercPatch.buzzAmount + punchDelta,
                        resonanceQ = kp.africanPercPatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(kp.africanPercPatch.fundamentalHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, africanPercPatch = p, pcm = ShortArray(0))
                }
                kp.asianPercPatch != null -> {
                    val p = kp.asianPercPatch.copy(
                        fundamentalHz = kp.asianPercPatch.fundamentalHz * pitchRatio,
                        decayMs = kp.asianPercPatch.decayMs * decayMult,
                        cutoffHz = kp.asianPercPatch.cutoffHz * toneMult,
                        drive = kp.asianPercPatch.drive + driveDelta,
                        resonanceQ = kp.asianPercPatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(kp.asianPercPatch.fundamentalHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, asianPercPatch = p.withPunchDelta(punchDelta), pcm = ShortArray(0))
                }
                kp.malletPatch != null -> {
                    val orig = kp.malletPatch
                    val toneTilt = if (toneMult != 1f && toneMult > 0f) kotlin.math.ln(toneMult.toDouble()).toFloat() else 0f
                    val p = orig.copy(
                        fundamentalHz = orig.fundamentalHz * pitchRatio,
                        decayMs = orig.decayMs * decayMult,
                        toneHz = orig.toneHz * toneMult,
                        woodDamping = orig.woodDamping - toneTilt * 0.16f,
                        drive = orig.drive + driveDelta,
                        malletHardness = orig.malletHardness + punchDelta,
                        resonatorMix = orig.resonatorMix + resDelta * 0.30f,
                        resonatorQ = orig.resonatorQ + resDelta * 1.4f
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(orig.fundamentalHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        val artSuffix = when {
                            kp.name.endsWith(" D") -> " D"
                            kp.name.endsWith(" R") -> " R"
                            else -> ""
                        }
                        val baseName = if (artSuffix.isNotEmpty()) kp.name.dropLast(artSuffix.length) else kp.name
                        replaceChordNoteToken(baseName, oldMidi, newMidi) + artSuffix
                    } else kp.name
                    kp.copy(name = newName, malletPatch = p, pcm = ShortArray(0))
                }
                else -> {
                    tweakPadChannels(kp) { pcm -> tweakRawPcm(pcm, pitchRatio, decayMult, toneMult, driveDelta, checkCancel, resDelta) }
                }
            }

        return updatedKitPad
    }

    fun mutatePad(
        kp: KitPad,
        tab: Int,
        canChangeArticulation: Boolean,
        rng: Random,
        newSeed: Int,
        checkCancel: () -> Unit
    ): KitPad {
        fun drift(lo: Double = 0.90, hi: Double = 1.10): Float = rng.nextDouble(lo, hi).toFloat()
        fun delta(span: Double = 0.08): Float = rng.nextDouble(-span, span).toFloat()
            val mutatedPad: KitPad = when {
                kp.drumPatch != null -> {
                    val orig = kp.drumPatch
                    val validArts = orig.voice.articulations()
                    val nextArt = if (canChangeArticulation && validArts.size > 1 && rng.nextInt(4) == 0) validArts[rng.nextInt(validArts.size)] else orig.articulation
                    val nextDriveChar = if (rng.nextInt(4) == 0) DriveCharacter.entries[rng.nextInt(DriveCharacter.entries.size)] else orig.driveCharacter
                    val nextClick = if (orig.voice == DrumVoice.KICK && rng.nextInt(4) == 0) Sub808Click.entries[rng.nextInt(Sub808Click.entries.size)] else orig.clickType
                    val p = orig.copy(
                        pitchHz = orig.pitchHz * drift(0.92, 1.08),
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        noiseDecayMs = if (orig.noiseDecayMs > 0f) orig.noiseDecayMs * drift(0.84, 1.18) else 0f,
                        sweep = orig.sweep + delta(0.11),
                        toneHz = orig.toneHz * drift(0.84, 1.18),
                        resonance = orig.resonance * drift(0.86, 1.16),
                        filterEnvSemi = orig.filterEnvSemi + rng.nextDouble(-5.0, 5.0).toFloat(),
                        bridgeMix = orig.bridgeMix + delta(0.12),
                        noiseColorQ = (orig.noiseColorQ + delta(0.45)).coerceIn(0f, 6f),
                        drive = orig.drive + delta(0.10),
                        driveCharacter = nextDriveChar,
                        clickType = nextClick,
                        clickLevel = if (nextClick != Sub808Click.NONE) (orig.clickLevel + delta(0.16)).coerceIn(0f, 1f) else orig.clickLevel,
                        transientPunch = orig.transientPunch + delta(0.12),
                        snareSnappy = orig.snareSnappy + delta(0.12),
                        clapSpreadMs = orig.clapSpreadMs * drift(0.88, 1.14),
                        bellRatio = orig.bellRatio * drift(0.95, 1.06),
                        articulation = nextArt,
                        seed = newSeed
                    ).validated()
                    kp.copy(drumPatch = p, pcm = ShortArray(0))
                }
                kp.sub808Patch != null -> {
                    val p = kp.sub808Patch.copy(
                        tuneCents = kp.sub808Patch.tuneCents + rng.nextDouble(-12.0, 12.0).toFloat(),
                        decayMs = kp.sub808Patch.decayMs * drift(0.86, 1.16),
                        releaseMs = kp.sub808Patch.releaseMs * drift(0.88, 1.14),
                        toneHz = kp.sub808Patch.toneHz * drift(0.86, 1.16),
                        resonance = kp.sub808Patch.resonance * drift(0.90, 1.12),
                        filterEnvSemi = kp.sub808Patch.filterEnvSemi + rng.nextDouble(-4.0, 4.0).toFloat(),
                        secondHarmonic = kp.sub808Patch.secondHarmonic + delta(0.08),
                        thirdHarmonic = kp.sub808Patch.thirdHarmonic + delta(0.06),
                        subOsc = kp.sub808Patch.subOsc + delta(0.08),
                        subHarmonicShape = kp.sub808Patch.subHarmonicShape + delta(0.08),
                        waveShapeMix = kp.sub808Patch.waveShapeMix + delta(0.10),
                        detuneCents = if (kp.sub808Patch.detuneCents > 0f) kp.sub808Patch.detuneCents * drift(0.85, 1.18) else 0f,
                        accent = if (kp.sub808Patch.accent > 0f || kp.sub808Patch.ladderFilter) kp.sub808Patch.accent + delta(0.10) else 0f,
                        drive = kp.sub808Patch.drive + delta(0.08),
                        punchSemi = kp.sub808Patch.punchSemi + rng.nextDouble(-2.5, 2.5).toFloat(),
                        transientPunch = kp.sub808Patch.transientPunch + delta(0.10)
                    ).validated()
                    kp.copy(sub808Patch = p, pcm = ShortArray(0))
                }
                kp.fmPatch != null -> {
                    val orig = kp.fmPatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.carrierHz / 440.0)).roundToInt()
                    val namedNote = listOf("FMKick ", "FMLog ").any { kp.name == it + Sub808Synth.noteName(nominalMidi) }
                    val validArts = orig.voice.articulations()
                    val nextArt = if (canChangeArticulation && validArts.size > 1 && rng.nextInt(4) == 0) validArts[rng.nextInt(validArts.size)] else orig.articulation
                    val nextWf = if (rng.nextInt(4) == 0) FmOperatorWaveform.entries[rng.nextInt(FmOperatorWaveform.entries.size)] else orig.operatorShape(2).waveform
                    val nextAlg = if (orig.voice != DrumVoice.KICK && rng.nextInt(5) == 0) FmAlgorithm.entries[rng.nextInt(FmAlgorithm.entries.size)] else orig.algorithm
                    val nextMod1Ratio = if (orig.voice != DrumVoice.KICK && rng.nextInt(4) == 0) {
                        orig.mod1Ratio * drift(0.82, 1.24)
                    } else orig.mod1Ratio
                    val nextMod2Ratio = if (orig.voice != DrumVoice.KICK && rng.nextInt(4) == 0) {
                        orig.mod2Ratio * drift(0.84, 1.22)
                    } else orig.mod2Ratio
                    val p = orig.copy(
                        carrierHz = if (namedNote) orig.carrierHz else orig.carrierHz * drift(0.94, 1.06),
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        algorithm = nextAlg,
                        operatorWaveform = if (orig.refined) orig.operatorWaveform else nextWf,
                        operator2 = if (orig.refined) orig.operatorShape(2).copy(waveform = nextWf) else orig.operator2,
                        mod1Ratio = nextMod1Ratio,
                        mod1Index = orig.mod1Index * drift(0.80, 1.24),
                        mod1DecayMs = orig.mod1DecayMs * drift(0.84, 1.18),
                        mod2Ratio = nextMod2Ratio,
                        mod2Index = orig.mod2Index * drift(0.80, 1.24),
                        mod2DecayMs = orig.mod2DecayMs * drift(0.84, 1.18),
                        op4Index = if (orig.op4Index > 0f) orig.op4Index * drift(0.82, 1.22) else 0f,
                        feedback = orig.feedback + delta(0.12),
                        pitchSweepSemi = if (orig.pitchSweepSemi != 0f ||
                            orig.voice in setOf(DrumVoice.KICK, DrumVoice.TOM, DrumVoice.SNARE, DrumVoice.PERC)
                        ) {
                            val drifted = orig.pitchSweepSemi + rng.nextDouble(-4.0, 4.0).toFloat()
                            if (orig.pitchSweepSemi >= 0f) drifted.coerceAtLeast(0f) else drifted
                        } else {
                            0f
                        },
                        toneHz = orig.toneHz * drift(0.84, 1.18),
                        resonance = orig.resonance * drift(0.90, 1.16),
                        filterEnvSemi = orig.filterEnvSemi + rng.nextDouble(-4.5, 4.5).toFloat(),
                        drive = orig.drive + delta(0.10),
                        driveCharacter = if (rng.nextInt(5) == 0) DriveCharacter.entries[rng.nextInt(DriveCharacter.entries.size)] else orig.driveCharacter,
                        opDetuneCents = (orig.opDetuneCents + rng.nextDouble(-3.0, 5.0).toFloat()).coerceIn(0f, 35f),
                        transientIndexBoost = (orig.transientIndexBoost + delta(0.18)).coerceIn(0f, 1f),
                        articulation = nextArt,
                        seed = newSeed
                    ).validated()
                    kp.copy(fmPatch = p, pcm = ShortArray(0))
                }
                kp.modalPatch != null -> {
                    val orig = kp.modalPatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.fundamentalHz / 440.0)).roundToInt()
                    val namedNote = listOf("MdlKick ", "Taiko ", "Bodhran ", "JazzBd ").any {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val validArts = orig.voice.articulations()
                    val nextArt = if (canChangeArticulation && validArts.size > 1 && rng.nextInt(4) == 0) validArts[rng.nextInt(validArts.size)] else orig.articulation
                    val nextGeo = if (orig.voice != DrumVoice.KICK && rng.nextInt(4) == 0) ModalGeometry.entries[rng.nextInt(ModalGeometry.entries.size)] else orig.geometry
                    val nextExciter = if (orig.voice != DrumVoice.KICK && rng.nextInt(5) == 0) ModalExciter.entries[rng.nextInt(ModalExciter.entries.size)] else orig.exciter
                    val p = orig.copy(
                        fundamentalHz = if (namedNote) orig.fundamentalHz else orig.fundamentalHz * drift(0.94, 1.06),
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        geometry = nextGeo,
                        exciter = nextExciter,
                        resonanceQ = orig.resonanceQ * drift(0.84, 1.18),
                        malletHardness = orig.malletHardness + delta(0.14),
                        damping = orig.damping + delta(0.12),
                        strikePosition = orig.strikePosition + delta(0.09),
                        stiffness = (orig.stiffness + delta(0.015)).coerceIn(0f, 0.15f),
                        pitchBendSemi = orig.pitchBendSemi + rng.nextDouble(-3.0, 3.0).toFloat(),
                        waveguideMix = when {
                            orig.waveguideMix > 0f -> orig.waveguideMix + delta(0.12)
                            nextExciter == ModalExciter.PLUCK_WAVEGUIDE -> rng.nextDouble(0.24, 0.44).toFloat()
                            else -> 0f
                        },
                        shellRoomMix = orig.shellRoomMix + delta(0.08),
                        toneHz = orig.toneHz * drift(0.84, 1.18),
                        drive = orig.drive + delta(0.10),
                        driveCharacter = if (rng.nextInt(5) == 0) DriveCharacter.entries[rng.nextInt(DriveCharacter.entries.size)] else orig.driveCharacter,
                        articulation = nextArt,
                        seed = newSeed
                    ).validated()
                    kp.copy(modalPatch = p, pcm = ShortArray(0))
                }
                kp.chipPatch?.usesRegisterChip == true -> {
                    val orig = checkNotNull(kp.chipPatch)
                    val noiseOnly = orig.waveform.isNoiseOnly
                    val hasNoise = noiseOnly || orig.waveform == ChipWaveform.HYBRID_TRI_LFSR
                    val p = orig.copy(
                        baseHz = if (noiseOnly) orig.baseHz else orig.baseHz * drift(0.96, 1.04),
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        pitchSweepSemi = orig.pitchSweepSemi * drift(0.88, 1.12),
                        pitchDecayMs = if (orig.pitchSweepSemi == 0f) orig.pitchDecayMs else orig.pitchDecayMs * drift(0.88, 1.12),
                        lfsrRateHz = if (hasNoise) {
                            val direction = if (rng.nextBoolean()) 1 else -1
                            when {
                                orig.megaDrivePsg -> MegaDrivePsgKit.stepNoiseClock(orig.lfsrRateHz, direction)
                                orig.pokeyProgramVersion != 0 -> AtariPokeyKit.stepNoiseClock(orig, direction)
                                orig.sid6581 -> orig.lfsrRateHz * if (direction > 0) 1.059463f else 0.943874f
                                orig.nesProgramVersion != 0 -> NesChipKit.stepNoiseClock(orig.lfsrRateHz, direction)
                                orig.ay38910 -> Ay38910Kit.stepNoiseClock(orig.lfsrRateHz, direction)
                                orig.huc6280 -> Huc6280Kit.stepNoiseClock(orig.lfsrRateHz, direction)
                                else -> DmgChipKit.stepNoiseClock(orig.lfsrRateHz, direction)
                            }
                        } else orig.lfsrRateHz,
                        noiseMix = if (orig.hasRegisterNoiseBlend) orig.noiseMix + delta(0.06) else orig.noiseMix,
                        toneHz = if (orig.sid6581) orig.toneHz * drift(0.88, 1.12) else orig.toneHz,
                        seed = newSeed
                    ).validated()
                    kp.copy(chipPatch = p, pcm = ShortArray(0))
                }
                kp.chipPatch != null -> {
                    val orig = kp.chipPatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.baseHz / 440.0)).roundToInt()
                    val namedNote = listOf("Shatta DPCM ", "Shatta TriKick ", "Shatta PulseKick ", "DPCM ", "TriKick ", "PulseKick ").any {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val nextSweep = if (kotlin.math.abs(orig.pitchSweepSemi) > 0.1f || orig.voice == DrumVoice.KICK || orig.voice == DrumVoice.TOM) {
                        val sw = orig.pitchSweepSemi + rng.nextDouble(-3.5, 3.5).toFloat()
                        when {
                            orig.pitchSweepSemi > 0f -> sw.coerceAtLeast(0f)
                            orig.pitchSweepSemi < 0f -> sw.coerceAtMost(0f)
                            else -> sw.coerceAtLeast(0f)
                        }
                    } else orig.pitchSweepSemi
                    val nextNoise = if (orig.noiseMix > 0.01f || orig.waveform == ChipWaveform.HYBRID_TRI_LFSR) {
                        (orig.noiseMix + delta(0.10)).coerceIn(0.05f, 0.95f)
                    } else orig.noiseMix
                    val nextDutyEnd = if (orig.dutyCycleEnd > 0f) {
                        (orig.dutyCycleEnd + delta(0.12)).coerceIn(0.10f, 0.85f)
                    } else orig.dutyCycleEnd
                    val validArts = orig.voice.articulations()
                    val nextArt = if (canChangeArticulation && validArts.size > 1 && rng.nextInt(4) == 0) {
                        validArts[rng.nextInt(validArts.size)]
                    } else orig.articulation
                    val p = orig.copy(
                        baseHz = if (namedNote || orig.waveform.isNoiseOnly) orig.baseHz else orig.baseHz * drift(0.94, 1.06),
                        decayMs = orig.decayMs * drift(0.86, 1.16),
                        pitchSweepSemi = nextSweep,
                        dutyCycleEnd = nextDutyEnd,
                        noiseMix = nextNoise,
                        lfsrRateHz = orig.lfsrRateHz * drift(0.86, 1.16),
                        ringModRatio = orig.ringModRatio * drift(0.92, 1.08),
                        filterEnvSemi = orig.filterEnvSemi + rng.nextDouble(-4.0, 4.0).toFloat(),
                        toneHz = orig.toneHz * drift(0.86, 1.16),
                        resonance = orig.resonance + delta(0.45),
                        drive = orig.drive + delta(0.08),
                        transientPunch = orig.transientPunch + delta(0.14),
                        articulation = nextArt,
                        seed = newSeed
                    ).validated()
                    kp.copy(chipPatch = p, pcm = ShortArray(0))
                }
                kp.additivePatch != null -> {
                    val orig = kp.additivePatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.fundamentalHz / 440.0)).roundToInt()
                    val namedNote = kp.name == "Add Kk " + Sub808Synth.noteName(nominalMidi)
                    val isTunedVoice = orig.voice == DrumVoice.COWBELL ||
                        orig.voice == DrumVoice.TOM ||
                        orig.voice == DrumVoice.PERC ||
                        (orig.voice == DrumVoice.CYMBAL && orig.fundamentalHz < 320f)
                    val nextHz = when {
                        namedNote -> orig.fundamentalHz
                        isTunedVoice -> orig.fundamentalHz * drift(0.985, 1.015)
                        else -> orig.fundamentalHz * drift(0.94, 1.06)
                    }
                    val nextMode = if (orig.voice != DrumVoice.KICK && rng.nextInt(4) == 0) {
                        AdditiveSpectralMode.entries[rng.nextInt(AdditiveSpectralMode.entries.size)]
                    } else orig.spectralMode
                    val validArts = orig.voice.articulations()
                    val nextArt = if (canChangeArticulation && validArts.size > 1 && rng.nextInt(4) == 0) validArts[rng.nextInt(validArts.size)] else orig.articulation
                    val nextStretch = when {
                        orig.voice == DrumVoice.KICK && kotlin.math.abs(orig.harmonicStretch) < 0.01f -> 0f
                        kotlin.math.abs(orig.harmonicStretch) < 0.08f -> (orig.harmonicStretch + delta(0.03)).coerceAtLeast(0f)
                        else -> orig.harmonicStretch + delta(0.11)
                    }
                    val formantActive = orig.formantDepth > 0.02f || nextMode == AdditiveSpectralMode.FORMANT_RESONANT
                    val combActive = orig.combDepth > 0.02f || nextMode == AdditiveSpectralMode.COMB_PHASER
                    val p = orig.copy(
                        fundamentalHz = nextHz,
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        spectralMode = nextMode,
                        partialCount = (orig.partialCount + rng.nextInt(-3, 4)).coerceIn(4, 24),
                        harmonicStretch = nextStretch,
                        oddEvenBalance = orig.oddEvenBalance + delta(0.22),
                        spectralTilt = orig.spectralTilt + delta(0.12),
                        highPartialDecayExp = orig.highPartialDecayExp * drift(0.82, 1.20),
                        formantCenter = if (formantActive) orig.formantCenter + rng.nextDouble(-1.4, 1.4).toFloat() else orig.formantCenter,
                        formantDepth = if (formantActive) orig.formantDepth + delta(0.18) else orig.formantDepth,
                        formantSweep = if (kotlin.math.abs(orig.formantSweep) > 0.05f || nextMode == AdditiveSpectralMode.FORMANT_RESONANT) {
                            orig.formantSweep + rng.nextDouble(-1.8, 1.8).toFloat()
                        } else 0f,
                        combRate = if (combActive) (orig.combRate + rng.nextDouble(-0.8, 0.9).toFloat()).coerceIn(0f, 8f) else orig.combRate,
                        combDepth = if (combActive) orig.combDepth + delta(0.14) else orig.combDepth,
                        spectralShiftHz = if (kotlin.math.abs(orig.spectralShiftHz) > 1f) orig.spectralShiftHz + rng.nextDouble(-22.0, 22.0).toFloat() else 0f,
                        toneHz = orig.toneHz * drift(0.84, 1.18),
                        resonance = orig.resonance * drift(0.88, 1.16),
                        drive = orig.drive + delta(0.10),
                        driveCharacter = if (rng.nextInt(5) == 0) DriveCharacter.entries[rng.nextInt(DriveCharacter.entries.size)] else orig.driveCharacter,
                        partialBloomMs = if (orig.partialBloomMs > 1f || orig.voice == DrumVoice.CYMBAL) {
                            (orig.partialBloomMs + rng.nextDouble(-12.0, 16.0).toFloat()).coerceIn(0f, 180f)
                        } else 0f,
                        phaseCoupling = if (orig.phaseCoupling > 0.01f || nextMode == AdditiveSpectralMode.METALLIC_INHARMONIC) {
                            (orig.phaseCoupling + delta(0.16)).coerceIn(0f, 1f)
                        } else 0f,
                        malletHardness = (orig.malletHardness + delta(0.18)).coerceIn(0f, 1f),
                        articulation = nextArt,
                        seed = newSeed
                    ).validated()
                    kp.copy(additivePatch = p, pcm = ShortArray(0))
                }
                kp.percPatch != null -> {
                    val isRigidTuned = kp.percPatch.body in setOf(
                        HandPercBody.CLAVE_WOOD, HandPercBody.CAMPANA_AGOGO, HandPercBody.SURDO_TAMBORA
                    )
                    val isSkinBend = kp.percPatch.body in setOf(
                        HandPercBody.CONGA, HandPercBody.BONGO, HandPercBody.SURDO_TAMBORA,
                        HandPercBody.CUICA, HandPercBody.PANDEIRO_FRAME, HandPercBody.TIMBALE, HandPercBody.CAJON
                    )
                    val pitchDrift = if (isRigidTuned) drift(0.97, 1.03) else drift(0.93, 1.07)
                    val isFixedGuiroScrape = tab == ClavesGuiroBank.TAB && kp.percPatch.body == HandPercBody.SHAKER_GUIRO
                    val nextArt = if (!isFixedGuiroScrape && rng.nextFloat() < 0.24f) {
                        val artPool = when (kp.percPatch.body) {
                            HandPercBody.CUICA -> listOf(HandPercArticulation.SQUEEZE_BEND, HandPercArticulation.OPEN)
                            HandPercBody.SHAKER_GUIRO -> listOf(HandPercArticulation.OPEN, HandPercArticulation.MUFFLED, HandPercArticulation.SCRAPE)
                            HandPercBody.CLAVE_WOOD, HandPercBody.CAMPANA_AGOGO -> listOf(HandPercArticulation.OPEN, HandPercArticulation.SLAP, HandPercArticulation.MUFFLED)
                            else -> listOf(HandPercArticulation.OPEN, HandPercArticulation.SLAP, HandPercArticulation.MUFFLED, HandPercArticulation.HEEL_TOE)
                        }
                        artPool[rng.nextInt(artPool.size)]
                    } else kp.percPatch.articulation
                    val nextDriveChar = if (rng.nextFloat() < 0.22f) DriveCharacter.entries[rng.nextInt(3)] else kp.percPatch.driveCharacter
                    val p = kp.percPatch.copy(
                        articulation = nextArt,
                        carrierHz = kp.percPatch.carrierHz * pitchDrift,
                        decayMs = kp.percPatch.decayMs * drift(0.84, 1.18),
                        cavityHz = kp.percPatch.cavityHz * pitchDrift,
                        cavityMix = kp.percPatch.cavityMix + delta(0.14),
                        squeezeSemi = if (kp.percPatch.squeezeSemi != 0f && isSkinBend) {
                            val drifted = kp.percPatch.squeezeSemi + rng.nextDouble(-2.0, 2.0).toFloat()
                            if (kp.percPatch.squeezeSemi > 0f) drifted.coerceAtLeast(0.2f) else drifted
                        } else kp.percPatch.squeezeSemi,
                        slapSnap = kp.percPatch.slapSnap + delta(0.18),
                        beadDensity = kp.percPatch.beadDensity + delta(0.16),
                        toneHz = kp.percPatch.toneHz * drift(0.84, 1.20),
                        resonanceQ = kp.percPatch.resonanceQ + delta(0.45),
                        drive = kp.percPatch.drive + delta(0.10),
                        driveCharacter = nextDriveChar,
                        seed = newSeed
                    ).validated()
                    kp.copy(percPatch = p, pcm = ShortArray(0))
                }
                kp.vintageDrumPatch != null -> {
                    val orig = kp.vintageDrumPatch
                    if (orig.usesSampleBank) return kp
                    val p = orig.copy(
                        modernMode = true,
                        pitchSemitones = (orig.pitchSemitones + rng.nextDouble(-3.0, 3.0).toFloat()).coerceIn(-48f, 48f),
                        decayScale = (orig.decayScale * drift(0.78, 1.32)).coerceIn(0.05f, 6f),
                        damping = (orig.damping + delta(0.18)).coerceIn(0f, 1f),
                        saturation = (orig.saturation + delta(0.18)).coerceIn(0f, 1f),
                        transientShaper = (orig.transientShaper + delta(0.24)).coerceIn(-1f, 1f),
                        resonance = (orig.resonance + delta(0.16)).coerceIn(0f, 1f),
                        seed = newSeed
                    ).validated()
                    kp.copy(vintageDrumPatch = p, pcm = ShortArray(0))
                }
                kp.sfx2Patch != null -> {
                    val p = kp.sfx2Patch.copy(
                        baseHz = kp.sfx2Patch.baseHz * drift(0.86, 1.16),
                        modRateHz = kp.sfx2Patch.modRateHz * drift(0.80, 1.25),
                        modDepth = kp.sfx2Patch.modDepth * drift(0.85, 1.20),
                        durationMs = kp.sfx2Patch.durationMs * drift(0.86, 1.18),
                        formantShift = kp.sfx2Patch.formantShift * drift(0.90, 1.12),
                        brightness = kp.sfx2Patch.brightness + delta(0.14),
                        resonanceQ = kp.sfx2Patch.resonanceQ * drift(0.85, 1.20),
                        drive = (kp.sfx2Patch.drive + delta(0.15)).coerceIn(0f, 1f),
                        seed = newSeed
                    ).validated()
                    kp.copy(sfx2Patch = p, pcm = ShortArray(0))
                }
                kp.membranePatch != null -> {
                    val orig = kp.membranePatch
                    val nextBloomDir = if (rng.nextFloat() < 0.22f) {
                        val dirs = listOf(-1f, 1f)
                        dirs[rng.nextInt(dirs.size)]
                    } else orig.bloomDirection
                    val nextDriveChar = if (rng.nextFloat() < 0.22f) DriveCharacter.entries[rng.nextInt(3)] else orig.driveCharacter
                    val wireFloor = if (tab == DrumHitBank.SNARE_DRUM.tab) DrumHitBank.MIN_SNARE_WIRE else 0f
                    val p = orig.copy(
                        fundamentalHz = orig.fundamentalHz * drift(0.92, 1.09),
                        strikeRadius = orig.strikeRadius + delta(0.16),
                        tensionBloom = orig.tensionBloom + delta(0.16),
                        bloomDirection = nextBloomDir,
                        syahiHarmonic = orig.syahiHarmonic + delta(0.15),
                        shellResonance = orig.shellResonance + delta(0.14),
                        wireBuzz = if (orig.wireBuzz > 0.02f) {
                            (orig.wireBuzz + delta(0.14)).coerceAtLeast(wireFloor)
                        } else orig.wireBuzz,
                        decayMs = orig.decayMs * drift(0.84, 1.20),
                        cutoffHz = orig.cutoffHz * drift(0.84, 1.20),
                        resonanceQ = orig.resonanceQ + delta(0.45),
                        drive = orig.drive + delta(0.10),
                        driveCharacter = nextDriveChar,
                        malletHardness = orig.malletHardness + delta(0.14),
                        seed = newSeed
                    ).validated()
                    kp.copy(membranePatch = p, pcm = ShortArray(0))
                }
                kp.africanPercPatch != null -> {
                    val orig = kp.africanPercPatch
                    val isPitchedAfr = orig.voiceType in setOf(
                        AfricanPercVoice.BALAFON_BAR, AfricanPercVoice.MBIRA_TINE,
                        AfricanPercVoice.GANKOGUI_BELL, AfricanPercVoice.LOG_DRUM
                    )
                    val pitchDrift = if (isPitchedAfr) drift(0.985, 1.015) else drift(0.94, 1.06)
                    val nextBendUp = if (orig.voiceType == AfricanPercVoice.TAMA_TALKING && rng.nextFloat() < 0.28f) {
                        !orig.pitchBendUp
                    } else orig.pitchBendUp
                    val nextDriveChar = if (rng.nextFloat() < 0.22f) DriveCharacter.entries[rng.nextInt(3)] else orig.driveCharacter
                    val p = orig.copy(
                        fundamentalHz = orig.fundamentalHz * pitchDrift,
                        cavityHz = orig.cavityHz * pitchDrift,
                        cavityMix = orig.cavityMix + delta(0.14),
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        pitchBendSemi = if (orig.pitchBendSemi != 0f) {
                            val d = orig.pitchBendSemi * drift(0.82, 1.18)
                            if (orig.pitchBendSemi > 0f) d.coerceAtLeast(0.2f) else d
                        } else 0f,
                        pitchBendMs = orig.pitchBendMs * drift(0.82, 1.20),
                        pitchBendUp = nextBendUp,
                        rattleDensity = if (orig.voiceType in setOf(AfricanPercVoice.SHEKERE_RATTLE, AfricanPercVoice.DJEMBE_FLAM)) {
                            orig.rattleDensity + delta(0.16)
                        } else orig.rattleDensity,
                        cutoffHz = orig.cutoffHz * drift(0.84, 1.20),
                        drive = orig.drive + delta(0.10),
                        driveCharacter = nextDriveChar,
                        buzzAmount = orig.buzzAmount + delta(0.16),
                        resonanceQ = orig.resonanceQ + delta(0.5),
                        seed = newSeed
                    ).validated()
                    kp.copy(africanPercPatch = p, pcm = ShortArray(0))
                }
                kp.asianPercPatch != null -> {
                    val orig = kp.asianPercPatch
                    val isTunedRigid = orig.voiceType in setOf(
                        AsianPercVoice.GAMELAN_BRONZE,
                        AsianPercVoice.MOKUGYO_WOOD,
                        AsianPercVoice.TAIKO_RIM,
                        AsianPercVoice.HYOSHIGI_CLACK
                    )
                    val pitchDrift = if (isTunedRigid) drift(0.985, 1.015) else drift(0.94, 1.06)
                    val nextGlide = if (kotlin.math.abs(orig.pitchGlideSemi) > 0.05f) {
                        val d = orig.pitchGlideSemi + delta(1.6)
                        if (orig.voiceType == AsianPercVoice.OPERA_GONG && rng.nextFloat() < 0.25f) {
                            -orig.pitchGlideSemi
                        } else if (orig.pitchGlideSemi > 0f) d.coerceAtLeast(0.2f) else d.coerceAtMost(-0.2f)
                    } else 0f
                    val nextDriveChar = if (rng.nextFloat() < 0.22f) DriveCharacter.entries[rng.nextInt(3)] else orig.driveCharacter
                    val p = orig.copy(
                        fundamentalHz = orig.fundamentalHz * pitchDrift,
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        cutoffHz = orig.cutoffHz * drift(0.84, 1.20),
                        drive = orig.drive + delta(0.10),
                        driveCharacter = nextDriveChar,
                        ombakBeatHz = if (orig.supportsOmbak) (orig.ombakBeatHz + delta(1.8)).coerceIn(0f, 16f) else orig.ombakBeatHz,
                        brightness = orig.brightness + delta(0.14),
                        barrelResonance = if (orig.barrelResonance > 0.02f) orig.barrelResonance + delta(0.14) else orig.barrelResonance,
                        pitchGlideSemi = nextGlide,
                        pitchGlideMs = orig.pitchGlideMs * drift(0.82, 1.22),
                        resonanceQ = orig.resonanceQ + delta(0.5),
                        seed = newSeed
                    ).validated()
                    kp.copy(asianPercPatch = p, pcm = ShortArray(0))
                }
                kp.malletPatch != null -> {
                    val orig = kp.malletPatch
                    val hasBuzz = orig.buzzAmount > 0.02f
                    val nextBuzz = if (hasBuzz) (orig.buzzAmount + delta(0.18)).coerceIn(0.14f, 0.96f) else 0f
                    val nextDriveChar = if (rng.nextInt(5) == 0) {
                        DriveCharacter.entries[rng.nextInt(DriveCharacter.entries.size)]
                    } else orig.driveCharacter
                    val p = orig.copy(
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        malletHardness = orig.malletHardness + delta(0.14),
                        strikePosition = orig.strikePosition + delta(0.08),
                        resonatorMix = orig.resonatorMix + delta(0.14),
                        resonatorQ = orig.resonatorQ * drift(0.88, 1.14),
                        resonatorDetune = if (orig.instrument == MalletInstrument.VIBRAPHONE && !orig.refined) {
                            VibraphoneRenderer.mutateMotorTag(orig.resonatorDetune, delta(0.012))
                        } else orig.resonatorDetune + delta(0.012),
                        vibMotorHz = orig.vibMotorHz?.let { if (it == 0f) it else (it + delta(0.9)).coerceAtLeast(1f) },
                        woodDamping = orig.woodDamping + delta(0.08),
                        buzzAmount = nextBuzz,
                        buzzThreshold = if (hasBuzz) orig.buzzThreshold + delta(0.025) else orig.buzzThreshold,
                        toneHz = orig.toneHz * drift(0.86, 1.16),
                        drive = orig.drive + delta(0.08),
                        driveCharacter = nextDriveChar,
                        seed = newSeed
                    ).validated()
                    kp.copy(malletPatch = p, pcm = ShortArray(0))
                }
                else -> {
                    val pitch = drift(0.95, 1.05)
                    val decay = drift(0.90, 1.10)
                    val tone = drift(0.90, 1.10)
                    val drive = delta(0.06)
                    tweakPadChannels(kp) { pcm -> tweakRawPcm(pcm, pitch, decay, tone, drive, checkCancel) }
                }
            }
        return mutatedPad
    }

    fun replaceChordNoteToken(name: String, oldMidi: Int, newMidi: Int): String {
        val oldFull = Sub808Synth.noteName(oldMidi)
        val newFull = Sub808Synth.noteName(newMidi)
        val oldStem = oldFull.takeWhile { !it.isDigit() && it != '-' }
        val newStem = newFull.takeWhile { !it.isDigit() && it != '-' }
        val tail = name.substringAfterLast(' ')
        val replacement = when (tail) {
            oldFull -> newFull
            oldStem -> newStem
            else -> return name
        }
        return name.dropLast(tail.length) + replacement
    }


    fun tweakPadChannels(pad: KitPad, process: (ShortArray) -> ShortArray): KitPad {
        val stereo = pad.stereoPcm ?: return pad.copy(pcm = process(pad.pcm))
        val frames = stereo.size / 2
        val lIn = ShortArray(frames) { stereo[it * 2] }
        val rIn = ShortArray(frames) { stereo[it * 2 + 1] }
        val lOut = process(lIn)
        val rOut = process(rIn)
        val outFrames = minOf(lOut.size, rOut.size)
        // Preserve stereo balance by matching joint stereo RMS rather than normalizing L/R independently.
        val interleaved = ShortArray(outFrames * 2) { if (it % 2 == 0) lOut[it / 2] else rOut[it / 2] }
        val mono = ShortArray(outFrames) { ((lOut[it].toInt() + rOut[it].toInt()) / 2).toShort() }
        return pad.copy(pcm = mono, stereoPcm = interleaved)
    }

    fun tweakRawPcm(
        pcm: ShortArray,
        pitchRatio: Float,
        decayMult: Float,
        toneMult: Float,
        driveDelta: Float,
        checkCancelled: () -> Unit,
        resDelta: Float = 0f
    ): ShortArray {
        if (pcm.isEmpty()) return pcm
        var buf = if (pitchRatio != 1f) {
            val srcRate = (DrumSynth.SAMPLE_RATE * pitchRatio).roundToInt().coerceIn(8000, 192000)
            AudioDecoder.resampleLinear(pcm, channels = 1, srcRate = srcRate, dstRate = DrumSynth.SAMPLE_RATE, checkCancelled = checkCancelled)
        } else {
            pcm.copyOf()
        }
        if (buf.isEmpty()) return pcm

        if (decayMult < 0.99f) {
            val newLen = (buf.size * decayMult).roundToInt().coerceIn(minOf(1200, buf.size), buf.size)
            buf = buf.copyOf(newLen)
            val fadeLen = (newLen * 0.28).roundToInt().coerceAtLeast(16).coerceAtMost(newLen)
            val start = newLen - fadeLen
            for (i in 0 until fadeLen) {
                val env = 0.5 * (1.0 + cos(PI * i.toDouble() / fadeLen))
                buf[start + i] = (buf[start + i] * env).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        } else if (decayMult > 1.01f) {
            for (i in buf.indices) {
                if (i % 2048 == 0) checkCancelled()
                val tNorm = i.toDouble() / buf.size
                val boost = 1.0 + (decayMult - 1.0) * 1.4 * tNorm
                val s = (buf[i] / 32768.0) * boost
                buf[i] = (SynthAudioCommon.softLimit(s) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (toneMult < 0.99f || toneMult > 1.01f) {
            val amount = kotlin.math.abs(toneMult - 1.0).coerceIn(0.02, 0.85)
            val cutoff = if (toneMult < 1f) {
                (14000.0 * toneMult.toDouble()).coerceIn(1200.0, 12000.0)
            } else {
                (220.0 + amount * 420.0).coerceIn(200.0, 900.0)
            }
            val filter = BiquadFilter(cutoff, DrumSynth.SAMPLE_RATE, highPass = toneMult >= 1f)
            val wet = (0.35 + amount * 0.65).coerceIn(0.25, 1.0)
            for (i in buf.indices) {
                if (i % 2048 == 0) checkCancelled()
                val x = buf[i] / 32768.0
                val f = filter.process(x)
                val y = if (toneMult < 1f) x + (f - x) * wet else x + f * (wet * 0.65)
                buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (driveDelta != 0f) {
            val drv = (driveDelta * 2.5).coerceIn(-0.4, 0.8)
            for (i in buf.indices) {
                if (i % 2048 == 0) checkCancelled()
                val x = buf[i] / 32768.0
                val y = if (drv > 0.0) {
                    SynthAudioCommon.saturate(x, drv, DriveCharacter.TAPE_WARMTH)
                } else {
                    x * (1.0 + drv * 0.5)
                }
                buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (abs(resDelta) > 0.01f) {
            if (resDelta > 0f) {
                val resFilter = ResonantSvf(1200.0, (1.1 + resDelta * 3.2).coerceIn(1.0, 5.0), DrumSynth.SAMPLE_RATE)
                val wet = (resDelta * 0.75).coerceIn(0.12, 0.55)
                for (i in buf.indices) {
                    if (i % 2048 == 0) checkCancelled()
                    val x = buf[i] / 32768.0
                    val y = x * (1.0 - wet * 0.4) + resFilter.process(x) * wet
                    buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            } else {
                val dampCut = (14000.0 + resDelta * 12000.0).coerceIn(2500.0, 13000.0)
                val dampFilter = BiquadFilter(dampCut, DrumSynth.SAMPLE_RATE, highPass = false)
                val wet = (-resDelta * 0.9).coerceIn(0.15, 0.85)
                for (i in buf.indices) {
                    if (i % 2048 == 0) checkCancelled()
                    val x = buf[i] / 32768.0
                    val y = x + (dampFilter.process(x) - x) * wet
                    buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            }
        }

        buf[0] = 0
        buf[buf.lastIndex] = 0
        return AudioDecoder.matchHeadroom(buf, targetRmsDbfs = -15f, checkCancelled = checkCancelled)
    }


    // === CUSTOM USER KIT VAULT & COMPACT PATCH SHARE CODES ===

}
