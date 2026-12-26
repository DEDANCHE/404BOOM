package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/**
 * Virtual-analog drum voice renderer (`[VA]`) extracted from [DrumSynth].
 */
object VaVoiceRenderer {
    private val SAMPLE_RATE get() = OfflineRenderRate.current
    private const val TWO_PI = 2 * PI

    fun render(patch: DrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = vaCancellation(checkCancelled)
        checked()
        if (velocity <= 0 || patch.level <= 0f) { checked(); return ShortArray(SAMPLE_RATE / 10) }
        return DrumSession(patch, velocity, checked).execute()
    }

    fun renderFloat(patch: DrumPatch, velocity: Int, checkCancelled: () -> Unit): FloatArray {
        val checked = vaCancellation(checkCancelled)
        checked()
        if (velocity <= 0 || patch.level <= 0f) return FloatArray(SAMPLE_RATE / 10)
        return FloatRenderCapture.captureNative { DrumSession(patch, velocity, checked, floatOnly = true).execute() }
    }

    private class DrumSession(
        private val patch: DrumPatch,
        velocity: Int,
        private val checked: () -> Unit,
        private val floatOnly: Boolean = false
    ) {
        val driftRng = FastAudioRng(patch.seed.toLong() xor 0x6A09E667F3BCC908UL.toLong())
        val metalRng = FastAudioRng(patch.seed.toLong() xor 0x243F6A8885A308D3L)
        val clapRng = FastAudioRng(patch.seed.toLong() xor 0x13198A2E03707344L)
        val noiseRng = FastAudioRng(patch.seed.toLong() xor 0x3C6EF372FE94F82BL)
        val is808 = patch.rhythmModel == VaRhythmModel.TR808
        val calibrated808 = is808 && patch.calibratedTr808
        val refined808Transients = calibrated808 && patch.refinedTr808Transients
        val is909 = patch.rhythmModel == VaRhythmModel.TR909
        val calibrated909 = is909 && patch.calibratedTr909
        val drift = patch.analogDrift.bounded(0f, 0f, 1f).toDouble()
        val driftPitch = if (drift > 0.0) 1.0 + driftRng.nextDouble(-0.015, 0.015) * drift else 1.0
        val driftCutoff = if (drift > 0.0) 1.0 + driftRng.nextDouble(-0.02, 0.02) * drift else 1.0
        val driftDecay = if (drift > 0.0) 1.0 + driftRng.nextDouble(-0.02, 0.02) * drift else 1.0
        val thermalFreqHz = 3.1 + driftRng.nextUnitDouble() * 2.4
        val thermalPhaseOffset = driftRng.nextUnitDouble() * TWO_PI

        val pitchRange = patch.pitchRange
        val basePitch = patch.pitchHz.bounded(DrumPatch.default(patch.voice).pitchHz, pitchRange.start, pitchRange.endInclusive)
        val pitch = (basePitch * driftPitch.toFloat()).bounded(basePitch, 30f, 16000f)
        val minimumDecayMs = patch.minimumDecayMs
        val maxDecay = when (patch.voice) {
            DrumVoice.KICK, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> 2200f
            DrumVoice.CLAP, DrumVoice.TOM -> 1200f
            else -> 600f
        }
        val minTone = if (patch.voice in setOf(DrumVoice.KICK, DrumVoice.TOM, DrumVoice.PERC)) 180f else 800f
        val decay = (patch.decayMs * driftDecay.toFloat()).bounded(150f, minimumDecayMs, maxDecay) / 1000.0
        val sweep = patch.sweep.bounded(0f, 0f, 1f)
        val noiseMix = patch.noise.bounded(0f, 0f, 1f)

        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.3)
        val velSweep = sweep * (0.88 + 0.12 * dynamic)
        val cutoff = (patch.toneHz * driftCutoff.toFloat()).bounded(8000f, minTone, 18000f) *
            (1.0 - patch.velocityTone.bounded(0f, 0f, 1f) * (1.0 - dynamic) * 0.85)
        val drive = patch.drive.bounded(0f, 0f, 1f).toDouble()
        val attackSeconds = patch.attackMs.bounded(0.8f, 0.1f, 30f) / 1000.0 *
            (1.0 + patch.velocityAttack.bounded(0f, 0f, 1f) * (1.0 - dynamic) * 8.0)
        val pitchDecay = patch.pitchDecayMs.bounded(25f, 1f, 300f) / 1000.0
        val noiseDecay = if (patch.noiseDecayMs <= 0f) decay else patch.noiseDecayMs.bounded(150f, 5f, maxDecay) / 1000.0
        val level = patch.level.bounded(0.85f, 0f, 1f)
        val clickLevel = patch.clickLevel.bounded(0f, 0f, 1f).toDouble()
        val tomDecayScale = if (patch.voice == DrumVoice.TOM) {
            sqrt(110.0 / pitch.toDouble().coerceAtLeast(35.0)).coerceIn(0.5, 2.0)
        } else {
            1.0
        }
        val actualPitchDecay = pitchDecay * tomDecayScale
        val isHat = patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT
        val isCymbal = patch.voice == DrumVoice.CYMBAL
        val isCowbell = patch.voice == DrumVoice.COWBELL
        val isRim = patch.voice == DrumVoice.RIMSHOT
        val isClap = patch.voice == DrumVoice.CLAP
        val isSnare = patch.voice == DrumVoice.SNARE
        val is808Maracas = is808 && patch.voice == DrumVoice.SHAKER
        val is808Clave = is808 && patch.voice == DrumVoice.PERC && patch.percMode == PercMode.WOODBLOCK
        val oversample = if (!OfflineRenderRate.isInteractivePreview && patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.55) 4 else 2
        val renderRate = SAMPLE_RATE * oversample
        val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decay, pitch.toDouble())
        val contact = if (is808 || is909) null else ContactNoise.forVoice(patch.voice, renderRate, pitch.toDouble(), decay)
        val excitation = if (is808 || is909) null else ExcitationNoise.forRender(patch.seed.toLong() xor 0x5641L, renderRate)
        val colorShaper = VaMachineColorProfiles.resolve(patch)?.let { profile ->
            val rawScale = (decay * 1000.0) / profile.refDecayMs.coerceAtLeast(10.0)
            val dScale = if (rawScale.isFinite()) rawScale.coerceIn(0.45, 2.5) else 1.0
            VaColorContourShaper(profile, renderRate, dScale)
        }
        val dt = 1.0 / renderRate
        val controlDt = dt * oversample
        val hpCutoff = when {
            isHat -> (patch.toneHz * 0.65f).bounded(7500f, 5500f, 12000f).toDouble()
            isCymbal -> (patch.toneHz * 0.45f).bounded(6000f, 4000f, 10000f).toDouble()
            else -> 1800.0
        }
        val highPassAlpha = 1.0 - exp(-TWO_PI * hpCutoff / renderRate)

        val postChain = PostChainProcessor(
            drive = drive,
            driveCharacter = patch.driveCharacter,
            vintageMode = patch.vintageMode,
            filterType = patch.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = (patch.voice == DrumVoice.KICK && drive > 0.0 && !is909),
            subCutoffHz = 95.0,
            dcCutoffHz = 4.0,
            applyVintageQuantize = true
        ).apply {
            outputHeadroom = 0.90
            // Decimation can overshoot on the calibrated TR-909 transients.
            limitOutputPeak = calibrated909
            if (patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM) limitVintageColorToTonalBand()
        }

        val resQ = patch.resonance.bounded(0.707f, 0.5f, 8.0f).toDouble()
        val filterEnvSemi = patch.filterEnvSemi.bounded(0f, -36f, 48f).toDouble()
        val filterDecaySec = patch.filterDecayMs.bounded(45f, 4f, 600f) / 1000.0
        val filterControlStep = exp(-controlDt / filterDecaySec)
        var filterEnv = 1.0
        var lastSvfCutoff = cutoff

        // Dual-stage 24 dB/oct OTA-saturated analog filter when resonance or envelope sweep is active
        val use24DbFilter = resQ > 1.65 || abs(filterEnvSemi) > 6.0
        val svfBaseCutoff = if (is808 && isSnare) 16500.0 else cutoff
        val resonantSvf1 = ResonantSvf(svfBaseCutoff, resQ, renderRate)
        val resonantSvf2 = if (use24DbFilter) ResonantSvf((svfBaseCutoff * 1.12).coerceAtMost(18000.0), 0.76, renderRate) else null

        // Authentic Roland TR-808 nonlinear Bridged-T resonator bank (Kick, Dual-Shell Snare, Tom, Dual-Hoop Rimshot, Perc)
        val bridgeMix = patch.bridgeMix.bounded(0.25f, 0f, 1f).toDouble()
        val usePrimaryBridge = (is909 && isRim) || (bridgeMix > 0.0 && (
            patch.voice == DrumVoice.KICK ||
                isSnare ||
                isRim ||
                patch.voice == DrumVoice.TOM ||
                (patch.voice == DrumVoice.PERC && patch.percMode != PercMode.AGOGO)
            ))
        val bridge2Ratio = when {
            isRim -> 3.62
            calibrated808 && isSnare -> 1.97
            is808 && isSnare -> 1.83
            else -> 1.74
        }
        val bridgePitchScale = if (is808Clave) 3.06 else 1.0
        val bridgeDecay = decay * when {
            is808 && isRim -> 0.36
            is808Clave -> 1.0
            calibrated808 && isSnare -> 1.0
            is808 && (patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM ||
                (patch.voice == DrumVoice.PERC && patch.percMode == PercMode.CONGA)) -> 1.15
            else -> 6.0
        }
        val bridge2DecayMult = when {
            is808 && isRim -> 0.31
            isRim -> 0.85
            is808 -> 0.72
            else -> 1.6
        }
        val bridgedT1 = if (usePrimaryBridge) BridgedTResonator(renderRate) else null
        val bridgedT2 = if ((is909 && isRim) || (bridgeMix > 0.0 && (isSnare || isRim))) BridgedTResonator(renderRate) else null
        val rim909T3 = if (is909 && isRim) BridgedTResonator(renderRate) else null
        val bridgeTrigSec = minOf(0.0014, 0.22 / pitch.toDouble().coerceAtLeast(50.0)).coerceAtLeast(0.00025)
        val bridgeTrigScale = PI / (2.0 * bridgeTrigSec * renderRate)
        val bridge2TrigSec = minOf(0.0011, 0.22 / (pitch.toDouble() * bridge2Ratio).coerceAtLeast(80.0)).coerceAtLeast(0.00018)
        val bridge2TrigScale = PI / (2.0 * bridge2TrigSec * renderRate)
        val bridgeDiodeDrive = (0.55 + 0.55 * bridgeMix + 0.30 * dynamic).coerceIn(0.45, 1.45)
        init {
            if (is909 && isRim) {
                bridgedT1?.set(pitch.toDouble(), decay * 0.42, 0.95)
                bridgedT2?.set((pitch.toDouble() * 2.20).coerceAtMost(3600.0), decay * 0.36, 0.90)
                rim909T3?.set((pitch.toDouble() * 7.55).coerceAtMost(4200.0), decay * 0.24, 0.85)
            } else {
                bridgedT1?.set(pitch * bridgePitchScale, bridgeDecay, bridgeDiodeDrive)
                bridgedT2?.set((pitch.toDouble() * bridge2Ratio).coerceAtMost(3600.0), decay * bridge2DecayMult, bridgeDiodeDrive * 0.9)
            }
        }
        var lastBridgeFreq = pitch * bridgePitchScale

        val transientPunch = patch.transientPunch.bounded(0f, -1f, 1f)
        val sustainPunch = patch.sustainPunch.bounded(0f, -1f, 1f)
        val snappy = patch.snareSnappy.bounded(0.5f, 0f, 1f).toDouble()

        // Authentic TR-808 6-oscillator Schmitt-trigger metallic pulse bank (hats + cymbal)
        val metal909 = if (is909 && (isHat || isCymbal)) {
            Va909MetalVoice(patch.voice, patch.articulation == VoiceArticulation.RIDE, pitch.toDouble(), renderRate, calibrated909)
        } else null
        val metal808 = if (is808 && (isHat || isCymbal)) {
            Va808MetalVoice(metalRng, drift, patch.voice, renderRate, SAMPLE_RATE, calibrated808, refined808Transients)
        } else null
        val nativeArticulation = (metal909 != null && patch.articulation == VoiceArticulation.RIDE) ||
            (is808Maracas && patch.articulation == VoiceArticulation.STANDARD)
        val noise909 = if (is909) Va909Noise(patch.seed, renderRate) else null
        val legacyMetal = (isHat || isCymbal) && metal909 == null && metal808 == null
        val metalBank = if (legacyMetal) {
            VaSixOscMetalBank(metalRng, drift, renderRate, SAMPLE_RATE)
        } else null
        val hatHpf = if (legacyMetal && isHat) ResonantSvf(5800.0, 0.72, renderRate) else null
        val hatBpf = if (legacyMetal && isHat) ResonantSvf((6400.0 + (pitch - 360.0) * 4.5 + 850.0 * dynamic).coerceIn(5200.0, 12200.0), 1.65, renderRate) else null
        val hatAirHpf = if (legacyMetal && isHat) ResonantSvf(9200.0, 0.90, renderRate) else null

        // TR-808 dual-VCA cymbal filters: bronze crash body + long sizzle sheen
        val cymbalCrashBpf = if (legacyMetal && isCymbal) ResonantSvf((pitch * 0.78).coerceIn(2200.0, 8800.0), 1.45, renderRate) else null
        val cymbalSizzleHpf = if (legacyMetal && isCymbal) ResonantSvf((pitch * 1.32).coerceIn(3600.0, 12000.0), 0.85, renderRate) else null

        // Dual-band snare wire bed + acoustic bottom-head coupling lag
        val snareWireBpf = if (isSnare && !is909 && !is808 && noiseMix > 0f) {
            ResonantSvf((pitch * (9.5 + 3.5 * snappy)).coerceIn(1500.0, 3800.0), 1.20, renderRate)
        } else null
        val snare808SnappyHpf = if (is808 && isSnare && noiseMix > 0f) {
            ResonantSvf(if (calibrated808) 1700.0 else 2600.0, 0.72, renderRate)
        } else null
        val snare808WireLowPass = if (calibrated808 && snare808SnappyHpf != null) {
            ResonantSvf(6500.0, 0.78, renderRate)
        } else null
        val snare808WireGain = (0.28 + 0.92 * snappy) * if (calibrated808) 2.6 else 1.0
        val snareWireAirHpf = if (isSnare && !is808 && noiseMix > 0f) ResonantSvf(5400.0, 0.95, renderRate) else null
        val snare909HighPass = if (is909 && isSnare) ResonantSvf(1500.0, 0.72, renderRate) else null
        val snare909SnapBpf = if (is909 && isSnare) {
            ResonantSvf(if (calibrated909) 6100.0 else 3100.0, 0.85, renderRate)
        } else null
        val kick909ClickBpf = if (is909 && patch.voice == DrumVoice.KICK && patch.clickType == Sub808Click.ANALOG_TICK) {
            ResonantSvf(2600.0, 0.85, renderRate)
        } else null
        val tom808NoiseLowPass = if (is808 && patch.voice == DrumVoice.TOM && noiseMix > 0f) {
            ResonantSvf(1150.0, 0.71, renderRate)
        } else null

        // TR-909 beater-attack bandpass on KICK / TOM noise keeps sub-bass 100% mud-free
        val beaterNoiseBpf = if (tom808NoiseLowPass == null &&
            (patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM) && noiseMix > 0f
        ) {
            ResonantSvf(if (is909 && patch.voice == DrumVoice.KICK) 2400.0 else if (patch.voice == DrumVoice.KICK) 1350.0 else 1600.0, 1.05, renderRate)
        } else null

        // Dual-formant cupped-palm + finger-slap handclap cavity resonators (per-burst ensemble shading)
        val legacyClap = isClap && !is808 && !is909
        val clapBpf1BaseHz = (pitch * 3.2).coerceIn(900.0, 1650.0)
        val clapCavityBpf = if (legacyClap) ResonantSvf(clapBpf1BaseHz, 2.25, renderRate) else null
        val clapBpf1 = if (legacyClap && noiseMix > 0f) ResonantSvf(clapBpf1BaseHz, 2.1, renderRate) else null
        val clapBpf2 = if (legacyClap && noiseMix > 0f) ResonantSvf((pitch * 6.8).coerceIn(2100.0, 3800.0), 1.45, renderRate) else null
        val clapBurstFormantMult = doubleArrayOf(0.94, 1.05, 0.98, 1.00)

        val noiseColorQ = patch.noiseColorQ.bounded(0f, 0f, 6f).toDouble()
        val noiseColorMix = noiseColorQ / (1.0 + noiseColorQ)
        val noiseColorBpf = if (noiseColorQ > 0.0 && (noiseMix > 0f || patch.voice == DrumVoice.SHAKER)) {
            ResonantSvf((cutoff * 0.72).coerceIn(400.0, 14000.0), noiseColorQ.coerceAtLeast(0.5), renderRate)
        } else null

        // TR-808 dual-formant nasal cowbell filters + asymmetric Schmitt pulse phases
        val cowbellHpf = if (isCowbell) ResonantSvf(if (is808) 420.0 else (pitch * 0.82).coerceIn(360.0, 560.0), 0.75, renderRate) else null
        val cowbellBodyLowPass = if (calibrated808 && isCowbell) ResonantSvf(1300.0, 0.72, renderRate) else null
        val cowbellBpf = if (isCowbell) {
            ResonantSvf(
                if (is808) 2640.0 else (pitch * 1.48).coerceIn(650.0, 1850.0),
                if (is808) 2.80 else 1.75,
                renderRate
            )
        } else null
        val cowbellUpperBpf = if (isCowbell) ResonantSvf((pitch * 2.65).coerceIn(1200.0, 4400.0), 1.55, renderRate) else null
        var cowbellPulsePhase0 = 0.0
        var cowbellPulsePhase1 = 0.0

        // Rimshot wooden/metallic hoop resonator & shaker/conga formants
        val rimBpf = if (isRim) ResonantSvf((pitch * 3.8).coerceIn(1200.0, 2800.0), 1.65, renderRate) else null
        val rim808Hpf = if (is808 && isRim) ResonantSvf(420.0, 0.72, renderRate) else null
        val rim909Hpf = if (is909 && isRim) ResonantSvf(if (calibrated909) 270.0 else 420.0, 0.75, renderRate) else null
        val shakerBodyBpf = if (patch.voice == DrumVoice.SHAKER && !is808Maracas) {
            ResonantSvf((pitch * 0.52).coerceIn(2400.0, 7200.0), 2.1, renderRate)
        } else null
        val maracas808HighPass = if (is808Maracas) ResonantSvf(pitch.toDouble().coerceIn(4200.0, 11500.0), 0.74, renderRate) else null
        val congaSlapBpf = if (!is808 && patch.voice == DrumVoice.PERC && patch.percMode == PercMode.CONGA) {
            ResonantSvf(1450.0, 1.4, renderRate)
        } else null

        // 2-tap zero-feedback studio early-reflection halo for clap, snare, rimshot, open hat, and cymbal
        val useErHalo = !is808 && !is909 &&
            (isClap || isSnare || isRim || patch.voice == DrumVoice.OPEN_HAT || isCymbal)
        val erTap1 = (when {
            isClap -> 0.0041
            isSnare -> 0.0034
            isRim -> 0.0028
            else -> 0.0029
        } * renderRate).roundToInt().coerceAtLeast(16)
        val erTap2 = (when {
            isClap -> 0.0076
            isSnare -> 0.0063
            isRim -> 0.0051
            else -> 0.0053
        } * renderRate).roundToInt().coerceAtLeast(erTap1 + 8)
        val erBuf = if (useErHalo) DoubleArray(erTap2 + 8) else null
        var erIdx = 0
        var erLp = 0.0
        val erLpHz = when {
            isClap -> 5800.0
            isSnare -> 6800.0
            isRim -> 7200.0
            else -> 9200.0
        }
        val erLpAlpha = 1.0 - exp(-TWO_PI * erLpHz / renderRate)
        val erWet = when {
            isClap -> 0.18
            isSnare -> 0.11
            isRim -> 0.10
            else -> 0.15
        }

        // Precomputed incremental decay multipliers (eliminates per-sample exp() calls)
        val mainDecayStep = exp(-dt / decay)
        val openHatFastStep = exp(-dt / 0.022)
        val closedHatFastStep = exp(-dt / 0.006)
        val cymbalFastStep = exp(-dt / minOf(decay * 0.25, if (calibrated808) 0.074 else 0.35))
        val cowbellFastStep = exp(-dt / 0.014)

        val pitchDecayStep = exp(-dt / actualPitchDecay)
        val kickFastPitchStep = exp(-dt / 0.0035)
        val kick808Accent = minOf(1.0, velSweep / .20) * (0.52 + 0.48 * dynamic * dynamic)
        val snareWireRiseStep = exp(-dt / if (calibrated909) 0.013 else 0.0014)

        val noiseDecayStep = exp(-dt / noiseDecay)
        // Velocity-coupled snare wire decay: soft ghost hits decay tighter, hard hits bloom open
        val snareWireNoiseStep = exp(-dt * (1.28 - 0.24 * dynamic) / noiseDecay)
        val snare909AirStep = exp(-dt / (noiseDecay * (0.36 + 0.32 * dynamic)))
        val openHatNoiseFastStep = exp(-dt / 0.018)
        val closedHatNoiseFastStep = exp(-dt / 0.005)
        val kickTomNoiseStep = exp(-dt / if (patch.voice == DrumVoice.KICK) minOf(decay * 0.08, 0.008) else minOf(decay * 0.22, 0.022))
        val metalNoiseStep = exp(-dt / minOf(decay * 0.14, 0.0045))

        val kickBodyHarmStep = exp(-dt / (decay * 0.38))
        val tomHarm1Step = exp(-dt / (decay * 0.38))
        val tomHarm2Step = exp(-dt / (decay * 0.18))
        val snareHarm1Step = exp(-dt / (decay * 0.48))
        val snareHarm2Step = exp(-dt / (decay * 0.20))
        val clapToneStep = exp(-dt / 0.018)
        val rimHarm1Step = exp(-dt / (decay * 0.52))
        val rimHarm2Step = exp(-dt / (decay * 0.24))
        val percWoodStep = exp(-dt / (decay * 0.32))
        val percConga1Step = exp(-dt / (decay * 0.24))
        val percConga2Step = exp(-dt / (decay * 0.12))
        val percAgogo1Step = exp(-dt / (decay * 0.55))
        val percAgogo2Step = exp(-dt / (decay * 0.28))
        val woodThudStep = exp(-dt / 0.001)

        var mainDecayEnv = 1.0
        var openHatFastEnv = 1.0
        var closedHatFastEnv = 1.0
        var cymbalFastEnv = 1.0
        var cowbellFastEnv = 1.0

        var pitchDecayEnv = 1.0
        var kickFastPitchEnv = 1.0
        var snareWireRiseEnv = 1.0

        var noiseDecayEnv = 1.0
        var snareWireNoiseEnv = 1.0
        var snare909AirEnv = 1.0
        var openHatNoiseFastEnv = 1.0
        var closedHatNoiseFastEnv = 1.0
        var kickTomNoiseEnv = 1.0
        var metalNoiseEnv = 1.0

        var kickBodyHarmEnv = 1.0
        var tomHarm1Env = 1.0
        var tomHarm2Env = 1.0
        var snareHarm1Env = 1.0
        var snareHarm2Env = 1.0
        var clapToneEnv = 1.0
        var rimHarm1Env = 1.0
        var rimHarm2Env = 1.0
        var percWoodEnv = 1.0
        var percConga1Env = 1.0
        var percConga2Env = 1.0
        var percAgogo1Env = 1.0
        var percAgogo2Env = 1.0
        var woodThudEnv = 1.0

        var lowNoise = 0.0
        var phase = 0.0
        var tomResPhase = 0.0
        var tomPhase1 = 0.0
        var headSlapPhase = 0.0
        var tomPhase2 = 0.0
        var snarePhase1 = 0.0
        var snarePhase2 = 0.0
        var rimPhase1 = 0.0
        var rimPhase2 = 0.0
        var percPhase1 = 0.0
        var percPhase2 = 0.0
        var clickPhase = 0.0
        var shakerLowNoise = 0.0
        var shakerAlpha = 1.0 - exp(-TWO_PI * (pitch.coerceIn(1000f, 18000f) * 0.85) / renderRate)
        val hat = isHat || isCymbal || patch.voice == DrumVoice.SHAKER

        val bellRatios = doubleArrayOf(1.0, patch.bellRatio.bounded(1.48f, 1f, 3f).toDouble())
        val bellDamping = patch.bellDamping.bounded(0f, 0f, 1f)
        val effBellDamping = 0.18 + bellDamping * 0.82
        val bellPhases = DoubleArray(bellRatios.size * 5)
        val bellUpperStep = DoubleArray(bellRatios.size) { rIdx ->
            val ratio = bellRatios[rIdx]
            if (ratio > 1.0) exp(-dt * (ratio - 1.0) * (4.0 + 14.0 * bellDamping)) else 1.0
        }
        val bellUpperEnv = DoubleArray(bellRatios.size) { 1.0 }
        val bellHarmStep = DoubleArray(5) { hIdx ->
            val harmonic = hIdx * 2 + 1
            exp(-dt * effBellDamping * (harmonic - 1) * 18.0)
        }
        val bellHarmEnv = DoubleArray(5) { 1.0 }

        // Humanized multi-clap: TR-808/909 3 pre-flams + main impact + RC reverberant bloom tail
        val spreadSec = patch.clapSpreadMs.bounded(12f, 4f, 28f) / 1000.0
        val machineClap = if (isClap && (is808 || is909)) {
            VaMachineClap(is808, spreadSec, maxOf(decay, noiseDecay), renderRate, calibrated808, calibrated909)
        } else null
        val clapStepSec = spreadSec * 0.74
        val clapBurstGain = DoubleArray(4) { if (isClap) 0.86 + clapRng.nextUnitDouble() * 0.26 else 1.0 }
        val clapBurstStart = DoubleArray(4) { b ->
            if (isClap && b > 0) {
                (b * clapStepSec + clapRng.nextDouble(-0.0015, 0.0015)).coerceAtLeast(0.0)
            } else {
                b * clapStepSec
            }
        }
        val clapBurstEnv = DoubleArray(4)
        val clapBurstStarted = BooleanArray(4)
        val clapBurstStep = exp(-dt / 0.0042)
        val clapTailStart = clapBurstStart[3]
        var clapTailEnv = 1.0
        var clapTailRiseEnv = 1.0
        val clapTailRiseStep = exp(-dt / 0.0038)
        val customNoiseDecay = patch.noiseDecayMs > 0f
        val clapTailStep = if (customNoiseDecay) noiseDecayStep else mainDecayStep

        val shakerPeakT = maxOf((if (customNoiseDecay) noiseDecay else decay) * 0.32, 0.008)
        val bellTau = if (patch.articulation == VoiceArticulation.RIDE) (decay * 0.55).coerceIn(0.10, 0.28) else 0.0
        val lastEvent = maxOf(
            when {
                machineClap != null -> machineClap.tailStart + 0.005
                isClap -> clapTailStart + 0.004
                else -> 0.0
            },
            if (useErHalo) 0.008 else 0.0,
            if (is808Maracas) 0.004 else if (patch.voice == DrumVoice.SHAKER) shakerPeakT else 0.0,
            attackSeconds,
            when (patch.articulation) {
                VoiceArticulation.FORWARD -> decay * 0.16
                VoiceArticulation.BACKWARD -> decay * 0.48
                else -> 0.0
            }
        )
        val tail = PercussionRenderTail(
            SAMPLE_RATE,
            maxOf(decay, if (noiseMix > 0f || patch.voice == DrumVoice.SHAKER) noiseDecay else 0.0, bellTau),
            lastEvent,
            maximumSeconds = 8.0
        )
        val length = tail.maxFrames
        val pcm = if (floatOnly) null else ShortArray(length)
        var frames = length
        var lastShakerPitch = pitch.toDouble()
        val shakerControlStride = renderRate / 1500

        private fun partialGain(frequency: Double): Double =
            vaPartialGain(frequency, SAMPLE_RATE)

        var oscPitch = pitch.toDouble()
        var dPhase = 0.0

        fun execute(): ShortArray {
            val whiteNoiseScale = if (SynthesisRenderProfile.current == SynthesisRenderProfile.ORIGINAL) 1.0 else kotlin.math.sqrt(renderRate / 96000.0)
            for (i in 0 until length * oversample) {
                RenderCancellation.checkpoint(i)
                if ((i and 1023) == 0) checked()
                val t = i * dt
                val envelope = when (patch.voice) {
                    DrumVoice.OPEN_HAT -> if (calibrated808) {
                        // Direct and integrated RC paths feeding the open-hat VCA.
                        mainDecayEnv * (1.0 + 1.25 * t / decay)
                    } else openHatFastEnv * 0.32 + mainDecayEnv * 0.68
                    DrumVoice.CLOSED_HAT -> mainDecayEnv * (0.78 + 0.22 * closedHatFastEnv)
                    DrumVoice.CYMBAL -> if (calibrated909 && patch.articulation != VoiceArticulation.RIDE) {
                        mainDecayEnv * (1.0 + 0.72 * t / decay)
                    } else cymbalFastEnv * 0.34 + mainDecayEnv * 0.66
                    DrumVoice.COWBELL -> cowbellFastEnv * 0.42 + mainDecayEnv * 0.58
                    DrumVoice.TOM -> if (calibrated909) mainDecayEnv * (1.0 + 2.8 * t / decay) else mainDecayEnv
                    else -> mainDecayEnv
                }

                if (i % oversample == 0) updateControlStep(t)
                if (patch.voice == DrumVoice.SHAKER && (i and (shakerControlStride - 1)) == 0 && abs(oscPitch - lastShakerPitch) > 4.0) {
                    shakerAlpha = 1.0 - exp(-TWO_PI * (oscPitch.coerceIn(1000.0, 18000.0) * 0.85) / renderRate)
                    lastShakerPitch = oscPitch
                }
                dPhase = TWO_PI * oscPitch / renderRate
                phase = (phase + dPhase).let { if (it >= TWO_PI) it % TWO_PI else it }
                val rawNoise = noise909?.process() ?: excitation?.next() ?: (noiseRng.nextSignedDouble() * whiteNoiseScale)
                val white = contact?.process(rawNoise) ?: rawNoise
                lowNoise += highPassAlpha * (white - lowNoise)
                val highNoise = white - lowNoise

                val toneNorm = ((cutoff - 3000.0) / 14000.0).coerceIn(0.0, 1.0)
                val tonal = metal909?.process() ?: metal808?.process(oscPitch, envelope, cymbalFastEnv, toneNorm)
                    ?: stepTonal(t, white, highNoise)
                val haloOutput = stepNoiseFilterAndHalo(t, envelope, tonal, white, highNoise)

                val frame = i / oversample
                val rawAttack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * (t / attackSeconds))) else 1.0
                val hasImpactTransient = patch.voice == DrumVoice.KICK || isSnare || isRim ||
                    patch.voice == DrumVoice.TOM || patch.voice == DrumVoice.PERC
                val attack = if (hasImpactTransient && t < 0.003 && attackSeconds <= 0.005) {
                    val clickFloor = 0.35 * (1.0 + cos(PI * (t / 0.003)))
                    maxOf(rawAttack, clickFloor * smoothSpectralTransition(t / 0.00015))
                } else rawAttack
                val release = tail.fade(frame)
                val punch = SynthAudioCommon.transientMultiplier(t, transientPunch, 0.015, sustainPunch)
                val baseSignal = if (nativeArticulation) haloOutput
                    else voiceRefinement.process(haloOutput, t, oscPitch)
                val signal = colorShaper?.process(baseSignal) ?: baseSignal
                if (postChain.step(i, signal, attack * release * level * velGain * punch)) {
                    val limited = postChain.outputSample
                    if (pcm != null) pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (tail.shouldStop(frame, pcm?.get(frame) ?: 0)) { frames = frame + 1; break }
                }

                advanceEnvelopes()
            }
            val result = if (pcm != null) tail.finish(pcm, frames) else {
                FloatRenderCapture.finishNative(frames)
                ShortArray(0)
            }
            checked()
            return result
        }

        private fun updateControlStep(t: Double) {
            val thermalMult = if (drift > 0.0 && !(patch.voice == DrumVoice.KICK && pitch < 90f)) {
                1.0 + 0.0022 * drift * SynthAudioCommon.fastSinRad(TWO_PI * thermalFreqHz * t + thermalPhaseOffset)
            } else 1.0
            oscPitch = if (velSweep <= 0.0) {
                (pitch * thermalMult).coerceIn(24.0, 16000.0)
            } else if (patch.voice == DrumVoice.KICK) {
                val semiDrop = when {
                    is808 -> 10.5 * kickFastPitchEnv * kick808Accent + 3.5 * velSweep * pitchDecayEnv
                    is909 -> {
                        val tHold = (t - 0.0022).coerceAtLeast(0.0)
                        val sw = if (t < 0.0022) 1.0 else exp(-tHold / actualPitchDecay)
                        val fs = if (t < 0.0022) 1.0 else exp(-tHold / 0.0035)
                        velSweep * (23.0 * sw + 11.0 * fs)
                    }
                    else -> velSweep * (26.0 * pitchDecayEnv + 16.0 * kickFastPitchEnv)
                }
                (pitch * VaPitchRatio.at(semiDrop) * thermalMult).coerceAtMost(1800.0)
            } else {
                val semiDrop = velSweep * when (patch.voice) {
                    DrumVoice.TOM -> (if (is909) 22.0 else 18.0) * pitchDecayEnv
                    DrumVoice.SNARE -> 12.0 * pitchDecayEnv
                    DrumVoice.CLAP -> 10.0 * pitchDecayEnv
                    DrumVoice.COWBELL -> 6.0 * pitchDecayEnv
                    DrumVoice.RIMSHOT -> 8.0 * pitchDecayEnv
                    DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> 0.45 * pitchDecayEnv
                    DrumVoice.SHAKER -> 10.0 * pitchDecayEnv
                    DrumVoice.PERC -> when (patch.percMode) {
                        PercMode.WOODBLOCK -> 7.0 * pitchDecayEnv
                        PercMode.CONGA -> 15.0 * pitchDecayEnv
                        PercMode.AGOGO -> if (sweep > 0.4f) 22.0 * pitchDecayEnv else 6.0 * pitchDecayEnv
                    }
                    else -> 0.0
                }
                (pitch * VaPitchRatio.at(semiDrop) * thermalMult).coerceAtMost(16000.0)
            }

            if (filterEnvSemi != 0.0) {
                val fMult = VaPitchRatio.at(filterEnvSemi * filterEnv)
                filterEnv *= filterControlStep
                val targetCut = (cutoff * fMult).coerceIn(120.0, 18000.0)
                if (abs(targetCut - lastSvfCutoff) > 4.0) {
                    resonantSvf1.setCutoff(targetCut)
                    resonantSvf2?.setCutoff((targetCut * 1.12).coerceAtMost(18000.0))
                    lastSvfCutoff = targetCut
                }
            }
            if (bridgedT1 != null && !(is909 && isRim)) {
                val targetBridgeHz = (oscPitch * bridgePitchScale).coerceIn(28.0, if (is808Clave) 3600.0 else 1400.0)
                if (abs(targetBridgeHz - lastBridgeFreq) > 0.08) {
                    bridgedT1.set(targetBridgeHz, bridgeDecay, bridgeDiodeDrive)
                    bridgedT2?.set((targetBridgeHz * bridge2Ratio).coerceAtMost(3600.0), decay * bridge2DecayMult, bridgeDiodeDrive * 0.9)
                    lastBridgeFreq = targetBridgeHz
                }
            }
        }

        private fun stepTonal(t: Double, white: Double, highNoise: Double): Double {
            return when (patch.voice) {
                DrumVoice.KICK -> {
                    val kickClick = if (patch.clickType != Sub808Click.NONE && clickLevel > 0.0 && t < 0.005) {
                        val pop = when (patch.clickType) {
                            Sub808Click.NONE -> 0.0
                            Sub808Click.ANALOG_TICK -> if (kick909ClickBpf != null) {
                                kick909ClickBpf.processBandPass(if (t < 0.0012) (1.0 - 0.5 * t / 0.0012) else 0.0) *
                                    clickLevel * (1.10 + 0.55 * dynamic)
                            } else if (t < 0.002) {
                                val win = 0.5 * (1.0 + cos(PI * t / 0.002))
                                win * sin(TWO_PI * 3400.0 * t) * clickLevel * 0.80
                            } else 0.0
                            Sub808Click.TOP_KICK -> if (t < 0.004) {
                                val fPop = 120.0 + 750.0 * kickFastPitchEnv
                                clickPhase = (clickPhase + TWO_PI * fPop / renderRate).let { if (it >= TWO_PI) it % TWO_PI else it }
                                val win = 0.5 * (1.0 + cos(PI * t / 0.004))
                                sin(clickPhase) * win * clickLevel * 0.90
                            } else 0.0
                            Sub808Click.WOOD_THUD -> if (t < 0.004) {
                                val win = 0.5 * (1.0 + cos(PI * t / 0.004))
                                (sin(TWO_PI * 1350.0 * t) + 0.35 * sin(TWO_PI * 2700.0 * t)) * woodThudEnv * win * clickLevel * 0.75
                            } else 0.0
                        }
                        val skinImpact = if (t < 0.0024) {
                            val skinEnv = 1.0 - t / 0.0024
                            lowNoise * skinEnv * skinEnv * clickLevel * 0.08 * dynamic
                        } else 0.0
                        pop + skinImpact
                    } else 0.0
                    // TR-909 triangle-core diode sine shaper + phase-locked TR-808 nonlinear Bridged-T resonator
                    val vcoWarmth = (0.12 + 0.42 * kickBodyHarmEnv) * (1.0 - bridgeMix * 0.45)
                    val airBloom = if (is909) 1.0 else 1.0 - 0.14 * kickFastPitchEnv
                    val bodyHarm = 0.06 * SynthAudioCommon.fastSinRad(2.0 * phase) * kickBodyHarmEnv
                    val sweptBody = (vaDiodeSineShaper(phase, vcoWarmth) * airBloom + bodyHarm) * 0.94
                    val bodyOut = if (bridgedT1 != null) {
                        val trig = if (t < bridgeTrigSec) sin(PI * t / bridgeTrigSec) * bridgeTrigScale else 0.0
                        val noiseTrig = if (t < 0.003) (1.0 - t / 0.003) * highNoise * 0.0035 else 0.0
                        val feedback = if (is808) {
                            if (t < 0.0009) 0.14 * kick808Accent * sin(PI * t / 0.0009) * bridgeTrigScale else 0.0
                        } else 0.016 * SynthAudioCommon.fastSinRad(phase) * mainDecayEnv
                        val bridgeBody = bridgedT1.process(trig + noiseTrig + feedback)
                        if (is808) sweptBody * (1.0 - bridgeMix) * mainDecayEnv + bridgeBody * bridgeMix
                        else sweptBody * (1.0 - bridgeMix * 0.48) + bridgeBody * (bridgeMix * 0.56)
                    } else sweptBody
                    val warmBody = if (is909) {
                        val s1 = tanh((bodyOut + 0.18 * bodyOut * bodyOut) * 1.38) * 0.86
                        tanh((s1 - 0.08 * s1 * s1) * 1.18) * 0.92
                    } else {
                        bodyOut + 0.08 * FastDspMath.fastTanh(bodyOut * 1.45) * mainDecayEnv
                    }
                    warmBody + kickClick
                }
                DrumVoice.TOM -> {
                    if (is909) {
                        // Authentic TR-909 3-VCO tom: fundamental + upper beating (1.045x) + shell overtone (1.54x).
                        tomResPhase = (tomResPhase + dPhase * 1.045) % TWO_PI
                        tomPhase1 = (tomPhase1 + dPhase * 1.54) % TWO_PI
                        val raw909Tom = 0.68 * vaDiodeSineShaper(phase, 0.44 * (0.35 + 0.65 * tomHarm1Env)) +
                            0.26 * vaDiodeSineShaper(tomResPhase, 0.28) +
                            0.20 * SynthAudioCommon.fastSinRad(tomPhase1) * tomHarm1Env
                        return tanh((raw909Tom + 0.10 * raw909Tom * raw909Tom) * 1.25)
                    }
                    tomResPhase = (tomResPhase + dPhase * 0.965).let { if (it >= TWO_PI) it % TWO_PI else it }
                    tomPhase1 = (tomPhase1 + dPhase * 1.593).let { if (it >= TWO_PI) it % TWO_PI else it }
                    tomPhase2 = (tomPhase2 + dPhase * 2.136).let { if (it >= TWO_PI) it % TWO_PI else it }
                    headSlapPhase = (headSlapPhase + dPhase * 3.5).let { if (it >= TWO_PI) it % TWO_PI else it }
                    val headSlap = if (t < 0.0035) {
                        val win = sin(PI * t / 0.0035)
                        SynthAudioCommon.fastSinRad(headSlapPhase + tomPhase1) * win * (0.15 + 0.14 * sweep) * dynamic
                    } else 0.0
                    val besselShell = 0.72 * vaDiodeSineShaper(phase, 0.24 * tomHarm1Env) +
                        0.14 * SynthAudioCommon.fastSinRad(tomResPhase) * mainDecayEnv +
                        0.24 * SynthAudioCommon.fastSinRad(tomPhase1) * tomHarm1Env +
                        0.11 * SynthAudioCommon.fastSinRad(tomPhase2) * tomHarm2Env
                    val bodyOut = if (bridgedT1 != null) {
                        val trig = if (t < bridgeTrigSec) sin(PI * t / bridgeTrigSec) * bridgeTrigScale else 0.0
                        val click808 = if (is808 && t < 0.0011) sin(PI * t / 0.0011) * 0.12 * dynamic * bridgeTrigScale else 0.0
                        val phaseLock = if (is808) 0.0 else 0.014 * SynthAudioCommon.fastSinRad(phase) * mainDecayEnv
                        val bridgeTom = bridgedT1.process(trig + click808 + phaseLock)
                        if (is808) besselShell * (1.0 - bridgeMix) * mainDecayEnv + bridgeTom * bridgeMix
                        else besselShell * (1.0 - bridgeMix * 0.40) + bridgeTom * (bridgeMix * 0.48)
                    } else besselShell
                    val warmBody = bodyOut + 0.06 * FastDspMath.fastTanh(bodyOut * 1.35) * mainDecayEnv
                    if (is808) warmBody else warmBody + headSlap
                }
                DrumVoice.SNARE -> {
                    if (is909) {
                        // The tuned body excites two VCOs ahead of the separate wire noise.
                        snarePhase1 = (snarePhase1 + dPhase * (if (calibrated909) 1.46 else 1.82)) % TWO_PI
                        val trigClick = if (t < 0.0009) (1.0 - t / 0.0009) * 0.22 * dynamic else 0.0
                        val upper = if (calibrated909) 0.61 else 0.44
                        val body909 = 0.74 * vaDiodeSineShaper(phase, 0.30) +
                            upper * vaDiodeSineShaper(snarePhase1, 0.22) * snareHarm1Env + trigClick
                        return tanh(body909 * 1.15)
                    }
                    if (is808 && bridgedT1 != null && bridgedT2 != null) {
                        // Tone balances the two independently triggered bridged-T resonances.
                        val trig1 = if (t < bridgeTrigSec) sin(PI * t / bridgeTrigSec) * bridgeTrigScale else 0.0
                        val trig2 = if (t < bridge2TrigSec) sin(PI * t / bridge2TrigSec) * bridge2TrigScale else 0.0
                        val tone = ((cutoff - 4200.0) / 8400.0).coerceIn(0.0, 1.0)
                        val low = bridgedT1.process(trig1)
                        val high = bridgedT2.process(trig2)
                        return low * (1.00 - 0.55 * tone) + high * (0.20 + 0.72 * tone)
                    }
                    // Coupled batter/resonant drumhead doublet (1.0x + 1.48x) + shell overtone (1.84x) + Dual Bridged-T
                    snarePhase1 = (snarePhase1 + dPhase * (1.48 + 0.14 * snareHarm2Env)).let { if (it >= TWO_PI) it % TWO_PI else it }
                    snarePhase2 = (snarePhase2 + dPhase * 1.84).let { if (it >= TWO_PI) it % TWO_PI else it }
                    val stickSnap = if (t < 0.0024) {
                        val win = 0.5 * (1.0 + cos(PI * t / 0.0024))
                        (sin(TWO_PI * 2400.0 * t) * 0.72 + sin(TWO_PI * 4100.0 * t) * 0.28) * win * 0.26 * (0.65 + 0.35 * dynamic)
                    } else 0.0
                    val upperExc = 0.65 + 0.35 * dynamic
                    val modalShell = 0.66 * vaDiodeSineShaper(phase, 0.28 * snareHarm1Env) +
                        0.38 * vaDiodeSineShaper(snarePhase1, 0.18 * snareHarm1Env) * snareHarm1Env * upperExc +
                        0.16 * SynthAudioCommon.fastSinRad(snarePhase2) * snareHarm2Env * upperExc
                    val bridgeShell = if (bridgedT1 != null && bridgedT2 != null) {
                        val trig1 = if (t < bridgeTrigSec) sin(PI * t / bridgeTrigSec) * bridgeTrigScale else 0.0
                        val trig2 = if (t < bridge2TrigSec) sin(PI * t / bridge2TrigSec) * bridge2TrigScale else 0.0
                        val b1 = bridgedT1.process(trig1 + 0.012 * SynthAudioCommon.fastSinRad(phase) * snareHarm1Env)
                        val b2 = bridgedT2.process(trig2 + b1 * 0.035)
                        val twin = b1 * 0.68 + b2 * 0.42 * upperExc
                        modalShell * (1.0 - bridgeMix * 0.44) + twin * (bridgeMix * 0.52)
                    } else modalShell
                    bridgeShell + stickSnap
                }
                DrumVoice.COWBELL -> {
                    if (is808 && cowbellBpf != null) {
                        // Two Schmitt oscillators summed into dual-envelope VCA before the 2.64 kHz resonant BPF.
                        val inc0 = oscPitch / renderRate
                        val inc1 = inc0 * bellRatios[1]
                        cowbellPulsePhase0 += inc0
                        cowbellPulsePhase1 += inc1
                        if (cowbellPulsePhase0 >= 1.0) cowbellPulsePhase0 -= 1.0
                        if (cowbellPulsePhase1 >= 1.0) cowbellPulsePhase1 -= 1.0
                        val low = vaPulse(cowbellPulsePhase0, inc0, 0.47)
                        val high = vaPulse(cowbellPulsePhase1, inc1, 0.49)
                        bellUpperEnv[1] *= bellUpperStep[1]
                        val envelope = if (cowbellBodyLowPass != null) {
                            cowbellFastEnv * 0.76 + mainDecayEnv * 0.24
                        } else cowbellFastEnv * 0.42 + mainDecayEnv * 0.58
                        val env = envelope * (0.60 + 0.40 * bellUpperEnv[1])
                        val oscillators = if (cowbellBodyLowPass != null) low * 0.20 + high else low + high
                        val mix = tanh(oscillators * env * 1.15)
                        val nasal = cowbellBpf.processBandPass(mix)
                        val body = cowbellHpf?.processHighPass(mix) ?: 0.0
                        return if (cowbellBodyLowPass != null) {
                            nasal * 0.23 + cowbellBodyLowPass.process(body)
                        } else nasal * 1.65 + body * 0.35
                    }
                    var bell0 = 0.0
                    var bell1 = 0.0
                    var pIdx = 0
                    val dPhaseNorm = oscPitch / renderRate
                    for (rIdx in bellRatios.indices) {
                        val ratio = bellRatios[rIdx]
                        val upperDamping = bellUpperEnv[rIdx]
                        var rSum = 0.0
                        for (hIdx in 0 until 5) {
                            val harmonic = hIdx * 2 + 1
                            val mult = ratio * harmonic
                            val bp = (bellPhases[pIdx] + dPhaseNorm * mult).let { if (it >= 1.0) it - floor(it) else it }
                            bellPhases[pIdx] = bp
                            rSum += SynthAudioCommon.fastSinNorm(bp) / harmonic * partialGain(oscPitch * mult) * bellHarmEnv[hIdx] * upperDamping
                            pIdx++
                        }
                        if (rIdx == 0) bell0 = rSum else bell1 = rSum
                        bellUpperEnv[rIdx] *= bellUpperStep[rIdx]
                    }
                    for (hIdx in 0 until 5) {
                        bellHarmEnv[hIdx] *= bellHarmStep[hIdx]
                    }
                    // Authentic TR-808 asymmetric Schmitt-pulse even-harmonic body (0.47 / 0.53 duty)
                    val inc0 = (oscPitch / renderRate).coerceAtMost(0.45)
                    val inc1 = ((oscPitch * bellRatios[1]) / renderRate).coerceAtMost(0.45)
                    cowbellPulsePhase0 = (cowbellPulsePhase0 + inc0).let { if (it >= 1.0) it - floor(it) else it }
                    cowbellPulsePhase1 = (cowbellPulsePhase1 + inc1).let { if (it >= 1.0) it - floor(it) else it }
                    val pulseMix = 0.34 * (1.0 - bellDamping * 0.65)
                    val sq0 = vaPulse(cowbellPulsePhase0, inc0, 0.47) * 0.62
                    val sq1 = vaPulse(cowbellPulsePhase1, inc1, 0.53) * 0.62 * bellUpperEnv[1]
                    val b0 = bell0 * (1.0 - pulseMix) + sq0 * pulseMix
                    val b1 = bell1 * (1.0 - pulseMix) + sq1 * pulseMix

                    val malletPing = if (t < 0.0014) {
                        sin(PI * t / 0.0014) * sin(TWO_PI * (pitch * 4.8).coerceIn(1800.0, 5200.0) * t) * 0.28 * dynamic
                    } else 0.0
                    // TR-808 intermodulation + pre-filter asymmetric diode clipping -> dual resonant nasal formants
                    val interMod = b0 * b1 * (0.30 * cowbellFastEnv + 0.09)
                    val preClip = (b0 * 0.54 + b1 * 0.50 + interMod) * 1.15
                    val diodeBell = (tanh(preClip * 1.35 + 0.06 * preClip * preClip) / 1.35) + malletPing
                    val hpBell = cowbellHpf?.processHighPass(diodeBell) ?: diodeBell
                    val midFormant = cowbellBpf?.processBandPass(hpBell) ?: hpBell
                    val upperWeight = 0.34 * (1.0 - bellDamping * 0.72)
                    val upperFormant = cowbellUpperBpf?.processBandPass(hpBell) ?: 0.0
                    hpBell * 0.44 + midFormant * 0.78 + upperFormant * upperWeight
                }
                DrumVoice.CLAP -> if (machineClap == null) {
                    (clapCavityBpf?.processBandPass(white) ?: white) * 0.42 * clapToneEnv
                } else 0.0
                DrumVoice.RIMSHOT -> {
                    if (is909 && bridgedT1 != null && bridgedT2 != null && rim909T3 != null) {
                        val trig909 = if (t < 0.0007) sin(PI * t / 0.0007) * (PI / (0.0014 * renderRate)) else 0.0
                        val r1 = bridgedT1.process(trig909 * 0.85)
                        val r2 = bridgedT2.process(trig909 * 0.72)
                        val r3 = rim909T3.process(trig909 * 0.55)
                        val s = r1 * 0.85 + r2 * 0.72 + r3 * 0.55
                        val clipped = tanh((s + 0.32 * s * s) * 3.4)
                        return rim909Hpf?.processHighPass(clipped) ?: clipped
                    }
                    if (is808 && bridgedT1 != null && bridgedT2 != null) {
                        val pulse1 = if (t < bridgeTrigSec) sin(PI * t / bridgeTrigSec) * bridgeTrigScale else 0.0
                        val pulse2 = if (t < bridge2TrigSec) sin(PI * t / bridge2TrigSec) * bridge2TrigScale else 0.0
                        val low = bridgedT1.process(pulse1 * 0.82)
                        val high = bridgedT2.process(pulse2 * 0.82)
                        val s = if (refined808Transients) low * 1.05 + high * 1.18
                        else low * 1.15 + high * 0.95
                        val clipped = tanh((s + 0.28 * s * s) * 1.65)
                        return rim808Hpf?.processHighPass(clipped) ?: clipped
                    }
                    // Exact TR-808 dual-bridged-T wood-shell (1.0x) + metallic-hoop (3.62x) + diode clipper
                    rimPhase1 = (rimPhase1 + dPhase * 1.84).let { if (it >= TWO_PI) it % TWO_PI else it }
                    rimPhase2 = (rimPhase2 + dPhase * 3.62).let { if (it >= TWO_PI) it % TWO_PI else it }
                    val stickClick = if (t < 0.0028) {
                        val win = 0.5 * (1.0 + cos(PI * t / 0.0028))
                        (sin(TWO_PI * 3650.0 * t) * 0.72 + sin(TWO_PI * 5900.0 * t) * 0.28) * win * 0.52 * (0.70 + 0.30 * dynamic)
                    } else 0.0
                    val rimModes = SynthAudioCommon.fastSinRad(phase) * 0.56 +
                        SynthAudioCommon.fastSinRad(rimPhase1) * 0.36 * rimHarm1Env +
                        SynthAudioCommon.fastSinRad(rimPhase2) * 0.28 * rimHarm2Env
                    val rimBody = if (bridgedT1 != null && bridgedT2 != null) {
                        val trig1 = if (t < bridgeTrigSec) sin(PI * t / bridgeTrigSec) * bridgeTrigScale else 0.0
                        val trig2 = if (t < bridge2TrigSec) sin(PI * t / bridge2TrigSec) * bridge2TrigScale else 0.0
                        val twinRim = bridgedT1.process(trig1) * 0.62 + bridgedT2.process(trig2) * 0.48
                        rimModes * (1.0 - bridgeMix * 0.45) + twinRim * (bridgeMix * 0.55)
                    } else rimModes
                    val diodeRim = tanh((rimBody + stickClick) * 1.28) / 1.18
                    val bpRim = rimBpf?.processBandPass(diodeRim) ?: diodeRim
                    diodeRim * 0.62 + bpRim * 0.58
                }
                DrumVoice.SHAKER -> 0.0
                DrumVoice.CYMBAL -> {
                    // TR-808 6-oscillator Schmitt cluster with CMOS rail-crosstalk shimmer + noise phase jitter + dual VCA
                    val clusterBaseHz = (oscPitch / 10.5).coerceIn(240.0, 950.0)
                    val metalRaw = metalBank!!.process(
                        clusterBaseHz,
                        ringAmount = 0.46,
                        cmosCrossTalk = 0.028,
                        noiseJitter = highNoise * noiseMix
                    )
                    val metal = FastDspMath.fastTanh(metalRaw * 1.18 + 0.04 * metalRaw * metalRaw) / 1.14
                    val crashBody = (cymbalCrashBpf?.processBandPass(metal) ?: metal) * cymbalFastEnv
                    val sizzleTail = (cymbalSizzleHpf?.processHighPass(metal) ?: metal) * mainDecayEnv
                    val shimmer = 1.0 + 0.07 * SynthAudioCommon.fastSinRad(TWO_PI * 5.7 * t) +
                        0.05 * SynthAudioCommon.fastSinRad(TWO_PI * 11.3 * t)
                    (crashBody * 1.55 + sizzleTail * (1.72 + 0.24 * dynamic)) * shimmer
                }
                DrumVoice.PERC -> {
                    when (patch.percMode) {
                        PercMode.WOODBLOCK -> {
                            if (is808Clave && bridgedT1 != null) {
                                val pulseLength = 0.00034
                                val pulse = if (t < pulseLength) sin(PI * t / pulseLength) * PI * 0.5 / (pulseLength * renderRate) else 0.0
                                return bridgedT1.process(pulse)
                            }
                            // TR-808 Clave / hollow wooden bar (1.0x + 2.756x + bridged-T wood cavity)
                            percPhase1 = (percPhase1 + dPhase * 2.756).let { if (it >= TWO_PI) it % TWO_PI else it }
                            val woodClick = if (t < 0.0026) {
                                val win = 0.5 * (1.0 + cos(PI * t / 0.0026))
                                sin(TWO_PI * 3150.0 * t) * win * 0.42 * (0.7 + 0.3 * dynamic)
                            } else 0.0
                            val bar = SynthAudioCommon.fastSinRad(phase) * 0.76 +
                                SynthAudioCommon.fastSinRad(percPhase1) * 0.30 * percWoodEnv
                            val body = if (bridgedT1 != null) {
                                val trig = if (t < bridgeTrigSec) sin(PI * t / bridgeTrigSec) * bridgeTrigScale else 0.0
                                bar * (1.0 - bridgeMix * 0.42) + bridgedT1.process(trig) * (bridgeMix * 0.48)
                            } else bar
                            tanh((body + woodClick) * 1.15) / 1.10
                        }
                        PercMode.CONGA -> {
                            // TR-808 Conga: Bessel membrane modes + bridged-T wooden shell + bandpassed palm slap
                            percPhase1 = (percPhase1 + dPhase * 1.593).let { if (it >= TWO_PI) it % TWO_PI else it }
                            percPhase2 = (percPhase2 + dPhase * 2.136).let { if (it >= TWO_PI) it % TWO_PI else it }
                            val rawSlap = if (!is808 && t < 0.007) (1.0 - t / 0.007) * white else 0.0
                            val slap = (congaSlapBpf?.processBandPass(rawSlap) ?: rawSlap) * 0.55 * dynamic
                            val skin = vaDiodeSineShaper(phase, 0.22 * percConga1Env) * 0.74 +
                                SynthAudioCommon.fastSinRad(percPhase1) * 0.28 * percConga1Env +
                                SynthAudioCommon.fastSinRad(percPhase2) * 0.14 * percConga2Env
                            val body = if (bridgedT1 != null) {
                                val trig = if (t < bridgeTrigSec) sin(PI * t / bridgeTrigSec) * bridgeTrigScale else 0.0
                                val ring = bridgedT1.process(trig)
                                if (is808) skin * (1.0 - bridgeMix) * mainDecayEnv + ring * bridgeMix
                                else skin * (1.0 - bridgeMix * 0.42) + ring * (bridgeMix * 0.48)
                            } else skin
                            body + slap
                        }
                        PercMode.AGOGO -> {
                            // Dual metallic bell + cross-ring-mod (and diode laser punch when sweep > 0.4)
                            percPhase1 = (percPhase1 + dPhase * 2.52).let { if (it >= TWO_PI) it % TWO_PI else it }
                            percPhase2 = (percPhase2 + dPhase * 4.65).let { if (it >= TWO_PI) it % TWO_PI else it }
                            val ping = if (t < 0.0028) {
                                val win = 0.5 * (1.0 + cos(PI * t / 0.0028))
                                sin(TWO_PI * 4400.0 * t) * win * 0.36 * dynamic
                            } else 0.0
                            val m0 = SynthAudioCommon.fastSinRad(phase)
                            val m1 = SynthAudioCommon.fastSinRad(percPhase1) * percAgogo1Env
                            val m2 = SynthAudioCommon.fastSinRad(percPhase2) * percAgogo2Env
                            val ring = m0 * m1 * 0.22
                            val raw = m0 * 0.60 + m1 * 0.32 + m2 * 0.16 + ring + ping
                            if (sweep > 0.4f) tanh(raw * 1.32) / 1.18 else raw
                        }
                    }
                }
                else -> {
                    // Authentic TR-808 6-oscillator Schmitt-trigger hi-hat cluster + noise phase jitter + VCA tick
                    val crossTalk = if (patch.voice == DrumVoice.OPEN_HAT) 0.018 else 0.006
                    val metalRaw = metalBank!!.process(
                        oscPitch,
                        ringAmount = 0.44,
                        cmosCrossTalk = crossTalk,
                        noiseJitter = highNoise * noiseMix
                    )
                    val metal = FastDspMath.fastTanh(metalRaw * 1.16 + 0.035 * metalRaw * metalRaw) / 1.12
                    val hpMetal = hatHpf?.processHighPass(metal) ?: metal
                    val bandpassed = hatBpf?.processBandPass(hpMetal) ?: hpMetal
                    val air = hatAirHpf?.processHighPass(hpMetal) ?: 0.0
                    val vcaTick = if (t < 0.0009) {
                        sin(PI * t / 0.0009) * sin(TWO_PI * 6800.0 * t) * 0.14 * dynamic
                    } else 0.0
                    val openShimmer = if (patch.voice == DrumVoice.OPEN_HAT) {
                        1.0 + 0.11 * SynthAudioCommon.fastSinRad(TWO_PI * 7.2 * t) +
                            0.06 * SynthAudioCommon.fastSinRad(TWO_PI * 13.7 * t)
                    } else 1.0
                    (bandpassed * 0.72 + hpMetal * 0.46 + air * (0.34 + 0.24 * dynamic)) * 2.55 * openShimmer + vcaTick
                }
            }
        }

        private fun stepNoiseFilterAndHalo(t: Double, envelope: Double, tonal: Double, white: Double, highNoise: Double): Double {
            val noiseEnvelope = when (patch.voice) {
                DrumVoice.CLAP -> if (machineClap != null) 0.0 else {
                    var bursts = 0.0
                    for (burst in 0..3) {
                        if (t >= clapBurstStart[burst]) {
                            if (!clapBurstStarted[burst]) {
                                clapBurstStarted[burst] = true
                                clapBurstEnv[burst] = 1.0
                                clapBpf1?.setCutoff((clapBpf1BaseHz * clapBurstFormantMult[burst]).coerceIn(850.0, 1800.0))
                            }
                            bursts += clapBurstEnv[burst] * 0.74 * clapBurstGain[burst]
                            clapBurstEnv[burst] *= clapBurstStep
                        }
                    }
                    val tailBurst = if (t >= clapTailStart) {
                        val bloom = 1.0 - clapTailRiseEnv
                        val microCluster = 1.0 + 0.18 * SynthAudioCommon.fastSinRad(TWO_PI * 112.0 * t + lowNoise * 2.2) * clapTailRiseEnv
                        val v = 0.54 * clapTailEnv * bloom * microCluster
                        clapTailEnv *= clapTailStep
                        clapTailRiseEnv *= clapTailRiseStep
                        v
                    } else 0.0
                    minOf(bursts + tailBurst, 1.18)
                }
                DrumVoice.SHAKER -> if (is808Maracas) {
                    if (refined808Transients) {
                        // The filtered noise opens gradually, then the maracas gate closes quickly.
                        val relativeTime = t / noiseDecay
                        val rise = 0.20 * smoothSpectralTransition(relativeTime / 0.30) +
                            0.80 * smoothSpectralTransition(relativeTime / 1.35)
                        rise * (1.0 - smoothSpectralTransition((relativeTime - 1.10) / 0.48))
                    } else smoothSpectralTransition(t / .0025) * noiseDecayEnv
                } else {
                    val x = t / shakerPeakT
                    val base = if (x > 0.0) x * (0.30 + 0.70 * sqrt(x)) * exp(1.35 * (1.0 - x)) else 0.0
                    val grain = 1.0 + 0.18 * highNoise * (0.38 + 0.62 * base) +
                        0.08 * SynthAudioCommon.fastSinRad(TWO_PI * 138.0 * t + lowNoise * 3.1)
                    (base * grain).coerceIn(0.0, 1.0)
                }
                DrumVoice.OPEN_HAT -> openHatNoiseFastEnv * 0.32 + noiseDecayEnv * 0.68
                DrumVoice.CLOSED_HAT -> noiseDecayEnv * (0.80 + 0.20 * closedHatNoiseFastEnv)
                DrumVoice.CYMBAL -> if (customNoiseDecay) noiseDecayEnv else (cymbalFastEnv * 0.34 + mainDecayEnv * 0.66)
                DrumVoice.KICK, DrumVoice.TOM ->
                    if (customNoiseDecay) noiseDecayEnv else kickTomNoiseEnv
                DrumVoice.COWBELL, DrumVoice.RIMSHOT, DrumVoice.PERC ->
                    if (customNoiseDecay) noiseDecayEnv else metalNoiseEnv
                else -> noiseDecayEnv
            }

            val baseNoise = if (hat || isSnare || isClap) highNoise else white
            val noiseSource = if (noiseColorBpf != null) {
                baseNoise * (1.0 - noiseColorMix) + noiseColorBpf.processBandPass(baseNoise) * noiseColorMix
            } else baseNoise

            val hasSelfDecaying808 = is808 && (
                isCowbell || (bridgedT1 != null && (
                    isRim || is808Clave || (isSnare && bridgedT2 != null) ||
                        patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM ||
                        (patch.voice == DrumVoice.PERC && patch.percMode == PercMode.CONGA)
                    ))
                )
            val tonalEnv = if (hasSelfDecaying808) 1.0 else envelope
            val signal = when {
                metal909 != null -> tonal * envelope * 1.45 + noiseSource * noiseMix * noiseEnvelope
                metal808 != null -> tonal + noiseSource * noiseMix * noiseEnvelope
                is909 && isSnare -> {
                    val body = tonal * envelope * (1.0 - 0.26 * snappy)
                    val hp = snare909HighPass?.processHighPass(noiseSource) ?: noiseSource
                    val snapBand = snare909SnapBpf?.processBandPass(hp) ?: hp
                    if (calibrated909) {
                        val rise = 1.0 - snareWireRiseEnv
                        val wire = (hp * 0.29 + snapBand * 0.91) * snareWireNoiseEnv * rise * rise
                        body + wire * noiseMix * (0.18 + 0.87 * snappy)
                    } else {
                        val air = snareWireAirHpf?.processHighPass(noiseSource) ?: 0.0
                        val wire = (hp * 0.55 + snapBand * 0.65) * (0.65 - 0.15 * snappy) * snareWireNoiseEnv
                        val snap = air * (0.25 + 1.25 * snappy) * (0.35 + 0.65 * dynamic) * snare909AirEnv
                        body + (wire + snap) * noiseMix * (0.28 + 0.82 * snappy)
                    }
                }
                is808 && isSnare -> {
                    val snappyHpf = snare808SnappyHpf?.processHighPass(white) ?: noiseSource
                    val wire = snare808WireLowPass?.process(snappyHpf) ?: snappyHpf
                    val shell = if (bridgedT1 != null && bridgedT2 != null) tonal else tonal * tonalEnv
                    shell + wire * noiseMix * snareWireNoiseEnv * snare808WireGain
                }
                isSnare -> {
                    val shell = tonal * (0.92 - snappy * 0.14) * envelope
                    val wireMid = snareWireBpf?.processBandPass(noiseSource) ?: noiseSource
                    val wireAir = snareWireAirHpf?.processHighPass(noiseSource) ?: 0.0
                    // Acoustic bottom-head coupling rise (1.4 ms) + half-wave contact rectification + tail rattle chatter
                    val wireRise = 1.0 - snareWireRiseEnv
                    val halfWaveContact = 1.0 + 0.28 * maxOf(0.0, SynthAudioCommon.fastSinRad(phase)) +
                        0.14 * abs(SynthAudioCommon.fastSinRad(snarePhase1))
                    val tailChatter = if (snareWireNoiseEnv < 0.22) {
                        1.0 + 0.32 * ((0.22 - snareWireNoiseEnv) / 0.22) * maxOf(0.0, highNoise)
                    } else 1.0
                    val wireMod = (0.35 + 0.65 * wireRise) * halfWaveContact * tailChatter
                    val wireSource = (wireMid * 0.54 + noiseSource * 0.34 + wireAir * (0.18 + 0.14 * dynamic)) * wireMod
                    shell + wireSource * noiseMix * snareWireNoiseEnv * (0.38 + snappy * 0.56)
                }
                machineClap != null -> machineClap.process(t, white, dynamic) * noiseMix
                isClap -> {
                    val palm = clapBpf1?.processBandPass(noiseSource) ?: noiseSource
                    val slap = clapBpf2?.processBandPass(noiseSource) ?: 0.0
                    val shapedNoise = tanh((palm * 0.76 + slap * 0.52 + noiseSource * 0.34) * 1.24) * 1.55
                    tonal * (1.0 - noiseMix * 0.80) * envelope + shapedNoise * noiseMix * noiseEnvelope
                }
                patch.voice == DrumVoice.SHAKER -> {
                    if (maracas808HighPass != null) {
                        val hp1 = maracas808HighPass.processHighPass(white)
                        tanh(hp1 * 1.15) * noiseEnvelope * noiseMix
                    } else {
                        shakerLowNoise += shakerAlpha * (noiseSource - shakerLowNoise)
                        val brightAir = noiseSource - shakerLowNoise
                        val gourd = shakerBodyBpf?.processBandPass(noiseSource) ?: 0.0
                        (noiseSource * (1.0 - noiseMix) * 0.55 + gourd * 0.48 + brightAir * (0.32 + 0.78 * noiseMix)) * noiseEnvelope * 1.48
                    }
                }
                isCymbal ->
                    tonal * (1.0 - noiseMix * 0.52) + noiseSource * (noiseMix * 0.88) * noiseEnvelope
                isHat ->
                    tonal * (1.0 - noiseMix * 0.45) * envelope + noiseSource * (noiseMix * 0.92) * noiseEnvelope
                tom808NoiseLowPass != null -> {
                    val body = tonal * tonalEnv
                    val wash = tom808NoiseLowPass.process(white)
                    body + wash * noiseMix * noiseEnvelope
                }
                beaterNoiseBpf != null ->
                    tonal * (1.0 - noiseMix) * tonalEnv + beaterNoiseBpf.processBandPass(noiseSource) * noiseMix * noiseEnvelope * (if (patch.voice == DrumVoice.KICK) 0.95 else 1.35)
                else -> tonal * (1.0 - noiseMix) * tonalEnv + noiseSource * noiseMix * noiseEnvelope
            }

            // Filter stage: 12/24 dB/oct Resonant SVF with inter-stage analog OTA soft clip
            val stage1 = resonantSvf1.process(signal)
            val filterOutput = if (resonantSvf2 != null) {
                resonantSvf2.process(tanh(stage1 * 1.14) / 1.14)
            } else stage1

            // 2-tap zero-feedback studio early-reflection halo for clap, open hat, and cymbal
            return if (erBuf != null) {
                val erSize = erBuf.size
                var t1 = erIdx - erTap1
                if (t1 < 0) t1 += erSize
                var t2 = erIdx - erTap2
                if (t2 < 0) t2 += erSize
                val tapSum = erBuf[t1] * 0.58 - erBuf[t2] * 0.42
                erLp += erLpAlpha * (tapSum - erLp)
                erBuf[erIdx] = filterOutput
                if (++erIdx == erSize) erIdx = 0
                filterOutput + erLp * erWet
            } else filterOutput
        }

        private fun advanceEnvelopes() {
            // Advance only this voice's active envelope state.
            mainDecayEnv *= mainDecayStep
            if (sweep > 0f) pitchDecayEnv *= pitchDecayStep
            if (patch.voice == DrumVoice.KICK) kickFastPitchEnv *= kickFastPitchStep
            if (isSnare) snareWireRiseEnv *= snareWireRiseStep
            if (noiseMix > 0f) noiseDecayEnv *= noiseDecayStep
            when (patch.voice) {
                DrumVoice.KICK -> {
                    kickBodyHarmEnv *= kickBodyHarmStep
                    if (!customNoiseDecay) kickTomNoiseEnv *= kickTomNoiseStep
                    if (patch.clickType == Sub808Click.WOOD_THUD) woodThudEnv *= woodThudStep
                }
                DrumVoice.SNARE -> {
                    snareWireNoiseEnv *= snareWireNoiseStep
                    if (is909) snare909AirEnv *= snare909AirStep
                    snareHarm1Env *= snareHarm1Step
                    snareHarm2Env *= snareHarm2Step
                }
                DrumVoice.CLAP -> clapToneEnv *= clapToneStep
                DrumVoice.CLOSED_HAT -> {
                    closedHatFastEnv *= closedHatFastStep
                    closedHatNoiseFastEnv *= closedHatNoiseFastStep
                }
                DrumVoice.OPEN_HAT -> {
                    openHatFastEnv *= openHatFastStep
                    openHatNoiseFastEnv *= openHatNoiseFastStep
                }
                DrumVoice.TOM -> {
                    tomHarm1Env *= tomHarm1Step
                    tomHarm2Env *= tomHarm2Step
                    if (!customNoiseDecay) kickTomNoiseEnv *= kickTomNoiseStep
                }
                DrumVoice.COWBELL -> {
                    cowbellFastEnv *= cowbellFastStep
                    if (!customNoiseDecay) metalNoiseEnv *= metalNoiseStep
                }
                DrumVoice.RIMSHOT -> {
                    rimHarm1Env *= rimHarm1Step
                    rimHarm2Env *= rimHarm2Step
                    if (!customNoiseDecay) metalNoiseEnv *= metalNoiseStep
                }
                DrumVoice.CYMBAL -> cymbalFastEnv *= cymbalFastStep
                DrumVoice.PERC -> {
                    if (!customNoiseDecay) metalNoiseEnv *= metalNoiseStep
                    when (patch.percMode) {
                        PercMode.WOODBLOCK -> percWoodEnv *= percWoodStep
                        PercMode.CONGA -> { percConga1Env *= percConga1Step; percConga2Env *= percConga2Step }
                        PercMode.AGOGO -> { percAgogo1Env *= percAgogo1Step; percAgogo2Env *= percAgogo2Step }
                    }
                }
                DrumVoice.SHAKER -> Unit
            }
        }
    }
}
