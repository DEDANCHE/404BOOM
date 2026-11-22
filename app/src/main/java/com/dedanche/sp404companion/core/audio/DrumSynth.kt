package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

enum class DrumVoice(val label: String) {
    KICK("Kick"), SNARE("Snare"), CLAP("Clap"),
    CLOSED_HAT("Closed hat"), OPEN_HAT("Open hat"), TOM("Tom"), COWBELL("Cowbell"),
    RIMSHOT("Rimshot"), SHAKER("Shaker"), CYMBAL("Cymbal"), PERC("Perc")
}

val DrumVoice.pitchRange: ClosedFloatingPointRange<Float>
    get() = when (this) {
        DrumVoice.KICK -> 30f..180f
        DrumVoice.SNARE -> 80f..500f
        DrumVoice.TOM -> 40f..800f
        DrumVoice.RIMSHOT -> 200f..900f
        DrumVoice.SHAKER -> 4000f..16000f
        DrumVoice.CYMBAL -> 2000f..16000f
        DrumVoice.PERC -> 200f..1200f
        else -> 100f..1200f
    }

enum class AntiAliasFilter(val label: String) {
    BUTTERWORTH_IIR("IIR (Butterworth)"),
    LINEAR_PHASE_FIR("FIR (Linear Phase)")
}

data class DrumPatch(
    val voice: DrumVoice,
    val pitchHz: Float,
    val decayMs: Float,
    val sweep: Float = 0f,
    val noise: Float = 0f,
    val toneHz: Float = 2000f,
    val drive: Float = 0f,
    val attackMs: Float = .8f,
    val level: Float = .85f,
    val seed: Int = 404,
    val pitchDecayMs: Float = 25f,
    val noiseDecayMs: Float = 0f,
    val velocityTone: Float = 0f,
    val velocityAttack: Float = 0f,
    val bellRatio: Float = 1.48f,
    val bellDamping: Float = 0f,
    val filter: AntiAliasFilter = AntiAliasFilter.BUTTERWORTH_IIR,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val resonance: Float = 1.0f,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val transientPunch: Float = 0f,
    val snareSnappy: Float = 0.5f,
    val analogDrift: Float = 0f,
    val sustainPunch: Float = 0f,
    val clapSpreadMs: Float = 12f,
    val clickType: Sub808Click = Sub808Click.NONE,
    val clickLevel: Float = 0f,
    val percMode: PercMode = PercMode.WOODBLOCK,
    val filterEnvSemi: Float = 0f,
    val filterDecayMs: Float = 45f,
    val noiseColorQ: Float = 0f,
    val bridgeMix: Float = 0.25f,
    val articulation: VoiceArticulation = VoiceArticulation.STANDARD
) {
    companion object {
        fun default(voice: DrumVoice): DrumPatch = when (voice) {
            DrumVoice.KICK -> DrumPatch(voice, 55f, 240f, .75f, .04f, 2400f, .2f)
            DrumVoice.SNARE -> DrumPatch(voice, 180f, 140f, .25f, .72f, 9000f, .15f)
            DrumVoice.CLAP -> DrumPatch(voice, 320f, 120f, 0f, .95f, 6500f, .1f)
            DrumVoice.CLOSED_HAT -> DrumPatch(voice, 360f, 35f, 0f, .35f, 14000f, .1f)
            DrumVoice.OPEN_HAT -> DrumPatch(voice, 360f, 260f, 0f, .45f, 15000f, .1f)
            DrumVoice.TOM -> DrumPatch(voice, 120f, 210f, .4f, .03f, 4000f, .1f)
            DrumVoice.COWBELL -> DrumPatch(voice, 540f, 110f, .05f, .02f, 11000f, .3f)
            DrumVoice.RIMSHOT -> DrumPatch(voice, 380f, 75f, .15f, .25f, 4500f, .15f, attackMs = .3f)
            DrumVoice.SHAKER -> DrumPatch(voice, 8500f, 90f, 0f, .95f, 12500f, .05f, attackMs = 12f)
            DrumVoice.CYMBAL -> DrumPatch(voice, 4200f, 550f, .02f, .65f, 14000f, .15f, attackMs = .5f)
            DrumVoice.PERC -> DrumPatch(voice, 480f, 140f, .55f, .05f, 3500f, .20f, attackMs = .4f)
        }
    }
}

data class VelocityLayer(
    val velocity: Int,
    val sampleRate: Int = DrumSynth.SAMPLE_RATE,
    val pcm: ShortArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VelocityLayer) return false
        return velocity == other.velocity && sampleRate == other.sampleRate && pcm.contentEquals(other.pcm)
    }

    override fun hashCode(): Int {
        var result = velocity
        result = 31 * result + sampleRate
        result = 31 * result + pcm.contentHashCode()
        return result
    }
}

/** Oscillators, filtered noise and envelopes, rendered at adaptive 2x/4x rate before downsampling. */
object DrumSynth {
    const val SAMPLE_RATE = 48000
    private const val TWO_PI = 2 * PI

    internal fun saturate(sample: Double, drive: Double, character: DriveCharacter = DriveCharacter.TAPE_WARMTH): Double {
        return SynthAudioCommon.saturate(sample, drive, character)
    }

    private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
        (if (isFinite()) this else fallback).coerceIn(min, max)

    /** checkCancelled is called periodically so superseded preview jobs stop promptly. */
    fun render(patch: DrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = vaCancellation(checkCancelled)
        checked()
        if (velocity <= 0 || patch.level <= 0f) { checked(); return ShortArray(SAMPLE_RATE / 10) }
        return DrumSession(patch, velocity, checked).execute()
    }

    private class DrumSession(
        private val patch: DrumPatch,
        velocity: Int,
        private val checked: () -> Unit
    ) {
        val driftRng = FastAudioRng(patch.seed.toLong() xor 0x6A09E667F3BCC908UL.toLong())
        val metalRng = FastAudioRng(patch.seed.toLong() xor 0x243F6A8885A308D3L)
        val clapRng = FastAudioRng(patch.seed.toLong() xor 0x13198A2E03707344L)
        val noiseRng = FastAudioRng(patch.seed.toLong() xor 0x3C6EF372FE94F82BL)
        val drift = patch.analogDrift.bounded(0f, 0f, 1f).toDouble()
        val driftPitch = if (drift > 0.0) 1.0 + driftRng.nextDouble(-0.015, 0.015) * drift else 1.0
        val driftCutoff = if (drift > 0.0) 1.0 + driftRng.nextDouble(-0.02, 0.02) * drift else 1.0
        val driftDecay = if (drift > 0.0) 1.0 + driftRng.nextDouble(-0.02, 0.02) * drift else 1.0
        val thermalFreqHz = 3.1 + driftRng.nextUnitDouble() * 2.4
        val thermalPhaseOffset = driftRng.nextUnitDouble() * TWO_PI

        val basePitch = patch.pitchHz.bounded(
            DrumPatch.default(patch.voice).pitchHz,
            patch.voice.pitchRange.start,
            patch.voice.pitchRange.endInclusive
        )
        val pitch = (basePitch * driftPitch.toFloat()).bounded(basePitch, 30f, 16000f)
        val minimumDecayMs = if (patch.voice == DrumVoice.CLOSED_HAT) 8f else 20f
        val decay = (patch.decayMs * driftDecay.toFloat()).bounded(150f, minimumDecayMs, 600f) / 1000.0
        val sweep = patch.sweep.bounded(0f, 0f, 1f)
        val noiseMix = patch.noise.bounded(0f, 0f, 1f)

        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.3)
        val velSweep = sweep * (0.88 + 0.12 * dynamic)
        val cutoff = (patch.toneHz * driftCutoff.toFloat()).bounded(8000f, 800f, 18000f) *
            (1.0 - patch.velocityTone.bounded(0f, 0f, 1f) * (1.0 - dynamic) * 0.85)
        val drive = patch.drive.bounded(0f, 0f, 1f).toDouble()
        val attackSeconds = patch.attackMs.bounded(0.8f, 0.1f, 30f) / 1000.0 *
            (1.0 + patch.velocityAttack.bounded(0f, 0f, 1f) * (1.0 - dynamic) * 8.0)
        val pitchDecay = patch.pitchDecayMs.bounded(25f, 1f, 300f) / 1000.0
        val noiseDecay = if (patch.noiseDecayMs <= 0f) decay else patch.noiseDecayMs.bounded(150f, 5f, 600f) / 1000.0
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
        val oversample = if (patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.55) 4 else 2
        val renderRate = SAMPLE_RATE * oversample
        val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decay)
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
            subProtect = (patch.voice == DrumVoice.KICK && drive > 0.0),
            subCutoffHz = 95.0,
            dcCutoffHz = 4.0,
            applyVintageQuantize = true
        )

        val resQ = patch.resonance.bounded(0.707f, 0.5f, 8.0f).toDouble()
        val filterEnvSemi = patch.filterEnvSemi.bounded(0f, -36f, 48f).toDouble()
        val filterDecaySec = patch.filterDecayMs.bounded(45f, 4f, 600f) / 1000.0
        val filterControlStep = exp(-controlDt / filterDecaySec)
        var filterEnv = 1.0
        var lastSvfCutoff = cutoff

        // Dual-stage 24 dB/oct OTA-saturated analog filter when resonance or envelope sweep is active
        val use24DbFilter = resQ > 1.65 || abs(filterEnvSemi) > 6.0
        val resonantSvf1 = ResonantSvf(cutoff, resQ, renderRate)
        val resonantSvf2 = if (use24DbFilter) ResonantSvf((cutoff * 1.12).coerceAtMost(18000.0), 0.76, renderRate) else null

        // Authentic Roland TR-808 nonlinear Bridged-T resonator bank (Kick, Dual-Shell Snare, Tom, Dual-Hoop Rimshot, Perc)
        val bridgeMix = patch.bridgeMix.bounded(0.25f, 0f, 1f).toDouble()
        val usePrimaryBridge = bridgeMix > 0.0 && (
            patch.voice == DrumVoice.KICK ||
                isSnare ||
                isRim ||
                patch.voice == DrumVoice.TOM ||
                (patch.voice == DrumVoice.PERC && patch.percMode != PercMode.AGOGO)
            )
        val bridge2Ratio = if (isRim) 3.62 else 1.74
        val bridge2DecayMult = if (isRim) 0.85 else 1.6
        val bridgedT1 = if (usePrimaryBridge) BridgedTResonator(renderRate) else null
        val bridgedT2 = if (bridgeMix > 0.0 && (isSnare || isRim)) BridgedTResonator(renderRate) else null
        val bridgeTrigSec = minOf(0.0014, 0.22 / pitch.toDouble().coerceAtLeast(50.0)).coerceAtLeast(0.00025)
        val bridgeTrigScale = PI / (2.0 * bridgeTrigSec * renderRate)
        val bridge2TrigSec = minOf(0.0011, 0.22 / (pitch.toDouble() * bridge2Ratio).coerceAtLeast(80.0)).coerceAtLeast(0.00018)
        val bridge2TrigScale = PI / (2.0 * bridge2TrigSec * renderRate)
        val bridgeDiodeDrive = (0.55 + 0.55 * bridgeMix + 0.30 * dynamic).coerceIn(0.45, 1.45)
        init {
            bridgedT1?.set(pitch.toDouble(), decay * 6.0, bridgeDiodeDrive)
            bridgedT2?.set((pitch.toDouble() * bridge2Ratio).coerceAtMost(3600.0), decay * bridge2DecayMult, bridgeDiodeDrive * 0.9)
        }
        var lastBridgeFreq = pitch.toDouble()

        val transientPunch = patch.transientPunch.bounded(0f, -1f, 1f)
        val sustainPunch = patch.sustainPunch.bounded(0f, -1f, 1f)
        val snappy = patch.snareSnappy.bounded(0.5f, 0f, 1f).toDouble()

        // Authentic TR-808 6-oscillator Schmitt-trigger metallic pulse bank (hats + cymbal)
        val metalBank = if (isHat || isCymbal) VaSixOscMetalBank(metalRng, drift, renderRate) else null
        val hatHpf = if (isHat) ResonantSvf(5800.0, 0.72, renderRate) else null
        val hatBpf = if (isHat) ResonantSvf((6400.0 + (pitch - 360.0) * 4.5 + 850.0 * dynamic).coerceIn(5200.0, 12200.0), 1.65, renderRate) else null
        val hatAirHpf = if (isHat) ResonantSvf(9200.0, 0.90, renderRate) else null

        // TR-808 dual-VCA cymbal filters: bronze crash body + long sizzle sheen
        val cymbalCrashBpf = if (isCymbal) ResonantSvf((pitch * 0.78).coerceIn(2200.0, 8800.0), 1.45, renderRate) else null
        val cymbalSizzleHpf = if (isCymbal) ResonantSvf((pitch * 1.32).coerceIn(3600.0, 12000.0), 0.85, renderRate) else null

        // Dual-band snare wire bed + acoustic bottom-head coupling lag
        val snareWireBpf = if (isSnare && noiseMix > 0f) {
            ResonantSvf((pitch * (11.0 + 5.0 * snappy)).coerceIn(1800.0, 4800.0), 1.38, renderRate)
        } else null
        val snareWireAirHpf = if (isSnare && noiseMix > 0f) ResonantSvf(5400.0, 0.95, renderRate) else null

        // TR-909 beater-attack bandpass on KICK / TOM noise keeps sub-bass 100% mud-free
        val beaterNoiseBpf = if ((patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM) && noiseMix > 0f) {
            ResonantSvf(if (patch.voice == DrumVoice.KICK) 1900.0 else 1600.0, 1.15, renderRate)
        } else null

        // Dual-formant cupped-palm + finger-slap handclap cavity resonators (per-burst ensemble shading)
        val clapBpf1BaseHz = (pitch * 3.2).coerceIn(900.0, 1650.0)
        val clapCavityBpf = if (isClap) ResonantSvf(clapBpf1BaseHz, 2.25, renderRate) else null
        val clapBpf1 = if (isClap && noiseMix > 0f) ResonantSvf(clapBpf1BaseHz, 2.1, renderRate) else null
        val clapBpf2 = if (isClap && noiseMix > 0f) ResonantSvf((pitch * 6.8).coerceIn(2100.0, 3800.0), 1.45, renderRate) else null
        val clapBurstFormantMult = doubleArrayOf(0.94, 1.05, 0.98, 1.00)

        val noiseColorQ = patch.noiseColorQ.bounded(0f, 0f, 6f).toDouble()
        val noiseColorMix = noiseColorQ / (1.0 + noiseColorQ)
        val noiseColorBpf = if (noiseColorQ > 0.0 && (noiseMix > 0f || patch.voice == DrumVoice.SHAKER)) {
            ResonantSvf((cutoff * 0.72).coerceIn(400.0, 14000.0), noiseColorQ.coerceAtLeast(0.5), renderRate)
        } else null

        // TR-808 dual-formant nasal cowbell filters + asymmetric Schmitt pulse phases
        val cowbellHpf = if (isCowbell) ResonantSvf((pitch * 0.82).coerceIn(360.0, 560.0), 0.75, renderRate) else null
        val cowbellBpf = if (isCowbell) ResonantSvf((pitch * 1.48).coerceIn(650.0, 1850.0), 1.75, renderRate) else null
        val cowbellUpperBpf = if (isCowbell) ResonantSvf((pitch * 2.65).coerceIn(1200.0, 4400.0), 1.55, renderRate) else null
        var cowbellPulsePhase0 = 0.0
        var cowbellPulsePhase1 = 0.0

        // Rimshot wooden/metallic hoop resonator & shaker/conga formants
        val rimBpf = if (isRim) ResonantSvf((pitch * 3.8).coerceIn(1200.0, 2800.0), 1.65, renderRate) else null
        val shakerBodyBpf = if (patch.voice == DrumVoice.SHAKER) ResonantSvf((pitch * 0.52).coerceIn(2400.0, 7200.0), 2.1, renderRate) else null
        val congaSlapBpf = if (patch.voice == DrumVoice.PERC && patch.percMode == PercMode.CONGA) {
            ResonantSvf(1450.0, 1.4, renderRate)
        } else null

        // 2-tap zero-feedback studio early-reflection halo for clap, snare, rimshot, open hat, and cymbal
        val useErHalo = isClap || isSnare || isRim || patch.voice == DrumVoice.OPEN_HAT || isCymbal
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
        val cymbalFastStep = exp(-dt / minOf(decay * 0.25, 0.35))
        val cowbellFastStep = exp(-dt / 0.014)

        val pitchDecayStep = exp(-dt / actualPitchDecay)
        val kickFastPitchStep = exp(-dt / 0.0035)
        val snareWireRiseStep = exp(-dt / 0.0014)

        val noiseDecayStep = exp(-dt / noiseDecay)
        // Velocity-coupled snare wire decay: soft ghost hits decay tighter, hard hits bloom open
        val snareWireNoiseStep = exp(-dt * (1.28 - 0.24 * dynamic) / noiseDecay)
        val openHatNoiseFastStep = exp(-dt / 0.018)
        val closedHatNoiseFastStep = exp(-dt / 0.005)
        val kickTomNoiseStep = exp(-dt / minOf(decay * 0.22, 0.022))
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
            if (isClap) clapTailStart + 0.004 else 0.0,
            if (useErHalo) 0.008 else 0.0,
            if (patch.voice == DrumVoice.SHAKER) shakerPeakT else 0.0,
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
        val pcm = ShortArray(length)
        var frames = length
        var lastShakerPitch = pitch.toDouble()
        val shakerControlStride = renderRate / 1500

        private fun partialGain(frequency: Double): Double =
            ((26000.0 - frequency) / 6000.0).coerceIn(0.0, 1.0)

        var oscPitch = pitch.toDouble()
        var dPhase = 0.0

        fun execute(): ShortArray {
            for (i in 0 until length * oversample) {
                if ((i and 1023) == 0) checked()
                val t = i * dt
                val envelope = when (patch.voice) {
                    DrumVoice.OPEN_HAT -> openHatFastEnv * 0.32 + mainDecayEnv * 0.68
                    DrumVoice.CLOSED_HAT -> mainDecayEnv * (0.78 + 0.22 * closedHatFastEnv)
                    DrumVoice.CYMBAL -> cymbalFastEnv * 0.34 + mainDecayEnv * 0.66
                    DrumVoice.COWBELL -> cowbellFastEnv * 0.42 + mainDecayEnv * 0.58
                    else -> mainDecayEnv
                }

                if (i % oversample == 0) updateControlStep(t)
                if (patch.voice == DrumVoice.SHAKER && (i and (shakerControlStride - 1)) == 0 && abs(oscPitch - lastShakerPitch) > 4.0) {
                    shakerAlpha = 1.0 - exp(-TWO_PI * (oscPitch.coerceIn(1000.0, 18000.0) * 0.85) / renderRate)
                    lastShakerPitch = oscPitch
                }
                dPhase = TWO_PI * oscPitch / renderRate
                phase = (phase + dPhase).let { if (it >= TWO_PI) it % TWO_PI else it }
                val white = noiseRng.nextSignedDouble()
                lowNoise += highPassAlpha * (white - lowNoise)
                val highNoise = white - lowNoise

                val tonal = stepTonal(t, white, highNoise)
                val haloOutput = stepNoiseFilterAndHalo(t, envelope, tonal, white, highNoise)

                val frame = i / oversample
                val rawAttack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * (t / attackSeconds))) else 1.0
                val hasImpactTransient = patch.voice == DrumVoice.KICK || isSnare || isRim ||
                    patch.voice == DrumVoice.TOM || patch.voice == DrumVoice.PERC
                val attack = if (hasImpactTransient && t < 0.003 && attackSeconds <= 0.005) {
                    val clickFloor = 0.35 * (1.0 + cos(PI * (t / 0.003)))
                    maxOf(rawAttack, clickFloor)
                } else rawAttack
                val release = tail.fade(frame)
                val punch = SynthAudioCommon.transientMultiplier(t, transientPunch, 0.015, sustainPunch)
                if (postChain.step(i, voiceRefinement.process(haloOutput, t, oscPitch), attack * release * level * velGain * punch)) {
                    val limited = postChain.outputSample
                    pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (tail.shouldStop(frame, pcm[frame])) { frames = frame + 1; break }
                }

                advanceEnvelopes()
            }
            val result = tail.finish(pcm, frames)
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
                val semiDrop = velSweep * (26.0 * pitchDecayEnv + 16.0 * kickFastPitchEnv)
                (pitch * VaPitchRatio.at(semiDrop) * thermalMult).coerceAtMost(1800.0)
            } else {
                val semiDrop = velSweep * when (patch.voice) {
                    DrumVoice.TOM -> 18.0 * pitchDecayEnv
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
            if (bridgedT1 != null) {
                val targetBridgeHz = oscPitch.coerceIn(28.0, 1400.0)
                if (abs(targetBridgeHz - lastBridgeFreq) > 0.4) {
                    bridgedT1.set(targetBridgeHz, decay * 6.0, bridgeDiodeDrive)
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
                            Sub808Click.ANALOG_TICK -> if (t < 0.002) {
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
                        val skinImpact = if (t < 0.0038) {
                            val skinEnv = 1.0 - t / 0.0038
                            (beaterNoiseBpf?.processBandPass(white) ?: highNoise) * skinEnv * skinEnv * clickLevel * 0.22 * dynamic
                        } else 0.0
                        pop + skinImpact
                    } else 0.0
                    // TR-909 triangle-core diode sine shaper + phase-locked TR-808 nonlinear Bridged-T resonator
                    val vcoWarmth = (0.12 + 0.42 * kickBodyHarmEnv) * (1.0 - bridgeMix * 0.45)
                    val airBloom = 1.0 - 0.14 * kickFastPitchEnv
                    val bodyHarm = 0.06 * SynthAudioCommon.fastSinRad(2.0 * phase) * kickBodyHarmEnv
                    val sweptBody = (vaDiodeSineShaper(phase, vcoWarmth) * airBloom + bodyHarm) * 0.94
                    val bodyOut = if (bridgedT1 != null) {
                        val trig = if (t < bridgeTrigSec) sin(PI * t / bridgeTrigSec) * bridgeTrigScale else 0.0
                        val noiseTrig = if (t < 0.003) (1.0 - t / 0.003) * highNoise * 0.0035 else 0.0
                        val phaseLock = 0.016 * SynthAudioCommon.fastSinRad(phase) * mainDecayEnv
                        val bridgeBody = bridgedT1.process(trig + noiseTrig + phaseLock)
                        sweptBody * (1.0 - bridgeMix * 0.48) + bridgeBody * (bridgeMix * 0.56)
                    } else sweptBody
                    val warmBody = bodyOut + 0.08 * FastDspMath.fastTanh(bodyOut * 1.45) * mainDecayEnv
                    warmBody + kickClick
                }
                DrumVoice.TOM -> {
                    tomResPhase = (tomResPhase + dPhase * 0.965).let { if (it >= TWO_PI) it % TWO_PI else it }
                    tomPhase1 = (tomPhase1 + dPhase * 1.593).let { if (it >= TWO_PI) it % TWO_PI else it }
                    tomPhase2 = (tomPhase2 + dPhase * 2.136).let { if (it >= TWO_PI) it % TWO_PI else it }
                    val headSlap = if (t < 0.0035) {
                        val win = sin(PI * t / 0.0035)
                        SynthAudioCommon.fastSinRad(phase * 3.5 + tomPhase1) * win * (0.15 + 0.14 * sweep) * dynamic
                    } else 0.0
                    val besselShell = 0.72 * vaDiodeSineShaper(phase, 0.24 * tomHarm1Env) +
                        0.14 * SynthAudioCommon.fastSinRad(tomResPhase) * mainDecayEnv +
                        0.24 * SynthAudioCommon.fastSinRad(tomPhase1) * tomHarm1Env +
                        0.11 * SynthAudioCommon.fastSinRad(tomPhase2) * tomHarm2Env
                    val bodyOut = if (bridgedT1 != null) {
                        val trig = if (t < bridgeTrigSec) sin(PI * t / bridgeTrigSec) * bridgeTrigScale else 0.0
                        val phaseLock = 0.014 * SynthAudioCommon.fastSinRad(phase) * mainDecayEnv
                        val bridgeTom = bridgedT1.process(trig + phaseLock)
                        besselShell * (1.0 - bridgeMix * 0.40) + bridgeTom * (bridgeMix * 0.48)
                    } else besselShell
                    val warmBody = bodyOut + 0.06 * FastDspMath.fastTanh(bodyOut * 1.35) * mainDecayEnv
                    warmBody + headSlap
                }
                DrumVoice.SNARE -> {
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
                DrumVoice.CLAP -> (clapCavityBpf?.processBandPass(white) ?: white) * 0.42 * clapToneEnv
                DrumVoice.RIMSHOT -> {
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
                            val rawSlap = if (t < 0.007) (1.0 - t / 0.007) * white else 0.0
                            val slap = (congaSlapBpf?.processBandPass(rawSlap) ?: rawSlap) * 0.55 * dynamic
                            val skin = vaDiodeSineShaper(phase, 0.22 * percConga1Env) * 0.74 +
                                SynthAudioCommon.fastSinRad(percPhase1) * 0.28 * percConga1Env +
                                SynthAudioCommon.fastSinRad(percPhase2) * 0.14 * percConga2Env
                            val body = if (bridgedT1 != null) {
                                val trig = if (t < bridgeTrigSec) sin(PI * t / bridgeTrigSec) * bridgeTrigScale else 0.0
                                skin * (1.0 - bridgeMix * 0.42) + bridgedT1.process(trig) * (bridgeMix * 0.48)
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
                DrumVoice.CLAP -> {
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
                DrumVoice.SHAKER -> {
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

            val signal = when {
                isSnare -> {
                    val shell = tonal * (0.84 - snappy * 0.20) * envelope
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
                    val wireSource = (wireMid * 0.48 + noiseSource * 0.44 + wireAir * (0.22 + 0.20 * dynamic)) * wireMod
                    shell + wireSource * noiseMix * snareWireNoiseEnv * (0.44 + snappy * 0.72)
                }
                isClap -> {
                    val palm = clapBpf1?.processBandPass(noiseSource) ?: noiseSource
                    val slap = clapBpf2?.processBandPass(noiseSource) ?: 0.0
                    val shapedNoise = tanh((palm * 0.76 + slap * 0.52 + noiseSource * 0.34) * 1.24) * 1.55
                    tonal * (1.0 - noiseMix * 0.80) * envelope + shapedNoise * noiseMix * noiseEnvelope
                }
                patch.voice == DrumVoice.SHAKER -> {
                    shakerLowNoise += shakerAlpha * (noiseSource - shakerLowNoise)
                    val brightAir = noiseSource - shakerLowNoise
                    val gourd = shakerBodyBpf?.processBandPass(noiseSource) ?: 0.0
                    (noiseSource * (1.0 - noiseMix) * 0.55 + gourd * 0.48 + brightAir * (0.32 + 0.78 * noiseMix)) * noiseEnvelope * 1.48
                }
                isCymbal ->
                    tonal * (1.0 - noiseMix * 0.52) + noiseSource * (noiseMix * 0.88) * noiseEnvelope
                isHat ->
                    tonal * (1.0 - noiseMix * 0.45) * envelope + noiseSource * (noiseMix * 0.92) * noiseEnvelope
                beaterNoiseBpf != null ->
                    tonal * (1.0 - noiseMix) * envelope + beaterNoiseBpf.processBandPass(noiseSource) * noiseMix * noiseEnvelope * 1.35
                else -> tonal * (1.0 - noiseMix) * envelope + noiseSource * noiseMix * noiseEnvelope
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

    fun resolveFlavor(
        flavor: KitFlavor,
        random: Random = Random.Default
    ): KitFlavor = KitGenerator.resolveFlavor(flavor, random)

    fun randomPatchWithFlavor(
        voice: DrumVoice,
        flavor: KitFlavor = KitFlavor.RANDOM,
        random: Random = Random.Default
    ): Pair<DrumPatch, KitFlavor> {
        val resolved = resolveFlavor(flavor, random)
        return randomPatch(voice, resolved, random) to resolved
    }

    fun randomPatch(
        voice: DrumVoice,
        flavor: KitFlavor = KitFlavor.RANDOM,
        random: Random = Random.Default
    ): DrumPatch {
        val targetFlavor = resolveFlavor(flavor, random)

        val seed = (random.nextLong() and 0x7FFFFFFF).toInt()

        val rawPatch = when (voice) {
            DrumVoice.KICK -> when (targetFlavor) {
                KitFlavor.TRAP_DRILL -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(54.0, 66.0).toFloat(),
                    decayMs = random.nextDouble(120.0, 210.0).toFloat(),
                    sweep = random.nextDouble(0.84, 0.94).toFloat(),
                    noise = random.nextDouble(0.02, 0.06).toFloat(),
                    toneHz = random.nextDouble(2800.0, 4500.0).toFloat(),
                    drive = random.nextDouble(0.35, 0.65).toFloat(),
                    driveCharacter = if (random.nextBoolean()) DriveCharacter.WAVEFOLD else DriveCharacter.TUBE_ASYMMETRIC,
                    attackMs = random.nextDouble(0.3, 0.8).toFloat(),
                    pitchDecayMs = random.nextDouble(14.0, 24.0).toFloat(),
                    clickType = if (random.nextBoolean()) Sub808Click.TOP_KICK else Sub808Click.ANALOG_TICK,
                    clickLevel = random.nextDouble(0.4, 0.8).toFloat(),
                    transientPunch = random.nextDouble(0.25, 0.60).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.PHONK_DRIFT -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(56.0, 70.0).toFloat(),
                    decayMs = random.nextDouble(110.0, 190.0).toFloat(),
                    sweep = random.nextDouble(0.88, 0.96).toFloat(),
                    noise = random.nextDouble(0.03, 0.08).toFloat(),
                    toneHz = random.nextDouble(3500.0, 6000.0).toFloat(),
                    drive = random.nextDouble(0.50, 0.85).toFloat(),
                    driveCharacter = if (random.nextBoolean()) DriveCharacter.WAVEFOLD else DriveCharacter.TUBE_ASYMMETRIC,
                    attackMs = random.nextDouble(0.2, 0.6).toFloat(),
                    pitchDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
                    clickType = Sub808Click.ANALOG_TICK,
                    clickLevel = random.nextDouble(0.5, 0.85).toFloat(),
                    transientPunch = random.nextDouble(0.40, 0.70).toFloat(),
                    vintageMode = if (random.nextBoolean()) VintageMode.LOFI_8BIT else VintageMode.VINTAGE_12BIT,
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.HOUSE_909 -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(50.0, 58.0).toFloat(),
                    decayMs = random.nextDouble(220.0, 320.0).toFloat(),
                    sweep = random.nextDouble(0.75, 0.86).toFloat(),
                    noise = random.nextDouble(0.01, 0.03).toFloat(),
                    toneHz = random.nextDouble(2500.0, 4200.0).toFloat(),
                    drive = random.nextDouble(0.12, 0.28).toFloat(),
                    attackMs = random.nextDouble(0.4, 0.9).toFloat(),
                    pitchDecayMs = random.nextDouble(16.0, 25.0).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.35, 0.65).toFloat(),
                    transientPunch = random.nextDouble(0.20, 0.45).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.DNB_JUNGLE -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(55.0, 72.0).toFloat(),
                    decayMs = random.nextDouble(100.0, 170.0).toFloat(),
                    sweep = random.nextDouble(0.86, 0.94).toFloat(),
                    noise = random.nextDouble(0.02, 0.05).toFloat(),
                    toneHz = random.nextDouble(3000.0, 5500.0).toFloat(),
                    drive = random.nextDouble(0.20, 0.45).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    attackMs = random.nextDouble(0.2, 0.5).toFloat(),
                    pitchDecayMs = random.nextDouble(10.0, 18.0).toFloat(),
                    transientPunch = random.nextDouble(0.35, 0.60).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.SYNTHWAVE_80S -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(52.0, 64.0).toFloat(),
                    decayMs = random.nextDouble(200.0, 340.0).toFloat(),
                    sweep = random.nextDouble(0.72, 0.85).toFloat(),
                    noise = random.nextDouble(0.02, 0.05).toFloat(),
                    toneHz = random.nextDouble(2200.0, 4000.0).toFloat(),
                    drive = random.nextDouble(0.18, 0.35).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    analogDrift = random.nextDouble(0.15, 0.35).toFloat(),
                    transientPunch = random.nextDouble(0.25, 0.50).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.WEST_COAST -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(48.0, 56.0).toFloat(),
                    decayMs = random.nextDouble(195.0, 290.0).toFloat(),
                    sweep = random.nextDouble(0.68, 0.80).toFloat(),
                    noise = random.nextDouble(0.01, 0.03).toFloat(),
                    toneHz = random.nextDouble(1800.0, 3000.0).toFloat(),
                    drive = random.nextDouble(0.15, 0.28).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    attackMs = random.nextDouble(0.6, 1.4).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.25, 0.50).toFloat(),
                    transientPunch = random.nextDouble(0.18, 0.38).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.ELECTRO_808 -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(44.0, 54.0).toFloat(),
                    decayMs = random.nextDouble(280.0, 430.0).toFloat(),
                    sweep = random.nextDouble(0.78, 0.88).toFloat(),
                    noise = random.nextDouble(0.01, 0.02).toFloat(),
                    toneHz = random.nextDouble(1400.0, 2600.0).toFloat(),
                    drive = random.nextDouble(0.12, 0.25).toFloat(),
                    attackMs = random.nextDouble(0.5, 1.0).toFloat(),
                    pitchDecayMs = random.nextDouble(18.0, 28.0).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.UK_GARAGE -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(58.0, 70.0).toFloat(),
                    decayMs = random.nextDouble(110.0, 175.0).toFloat(),
                    sweep = random.nextDouble(0.78, 0.88).toFloat(),
                    noise = random.nextDouble(0.02, 0.04).toFloat(),
                    toneHz = random.nextDouble(2200.0, 3800.0).toFloat(),
                    drive = random.nextDouble(0.18, 0.34).toFloat(),
                    attackMs = random.nextDouble(0.3, 0.7).toFloat(),
                    pitchDecayMs = random.nextDouble(12.0, 20.0).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.35, 0.60).toFloat(),
                    transientPunch = random.nextDouble(0.30, 0.55).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.JERSEY_CLUB -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(58.0, 74.0).toFloat(),
                    decayMs = random.nextDouble(115.0, 185.0).toFloat(),
                    sweep = random.nextDouble(0.85, 0.95).toFloat(),
                    noise = random.nextDouble(0.02, 0.05).toFloat(),
                    toneHz = random.nextDouble(2800.0, 4800.0).toFloat(),
                    drive = random.nextDouble(0.28, 0.52).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    attackMs = random.nextDouble(0.25, 0.65).toFloat(),
                    pitchDecayMs = random.nextDouble(11.0, 19.0).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.45, 0.75).toFloat(),
                    transientPunch = random.nextDouble(0.35, 0.65).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.RAGE_HYPER -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(56.0, 70.0).toFloat(),
                    decayMs = random.nextDouble(130.0, 220.0).toFloat(),
                    sweep = random.nextDouble(0.88, 0.97).toFloat(),
                    noise = random.nextDouble(0.03, 0.07).toFloat(),
                    toneHz = random.nextDouble(4200.0, 7500.0).toFloat(),
                    drive = random.nextDouble(0.60, 0.90).toFloat(),
                    driveCharacter = DriveCharacter.WAVEFOLD,
                    attackMs = random.nextDouble(0.2, 0.5).toFloat(),
                    pitchDecayMs = random.nextDouble(10.0, 18.0).toFloat(),
                    clickType = Sub808Click.ANALOG_TICK,
                    clickLevel = random.nextDouble(0.55, 0.90).toFloat(),
                    transientPunch = random.nextDouble(0.45, 0.80).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.TECHNO_CLUB -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(46.0, 55.0).toFloat(),
                    decayMs = random.nextDouble(260.0, 420.0).toFloat(),
                    sweep = random.nextDouble(0.78, 0.90).toFloat(),
                    noise = random.nextDouble(0.02, 0.05).toFloat(),
                    toneHz = random.nextDouble(2400.0, 4500.0).toFloat(),
                    drive = random.nextDouble(0.35, 0.65).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    attackMs = random.nextDouble(0.3, 0.8).toFloat(),
                    pitchDecayMs = random.nextDouble(14.0, 24.0).toFloat(),
                    clickType = Sub808Click.ANALOG_TICK,
                    clickLevel = random.nextDouble(0.35, 0.65).toFloat(),
                    sustainPunch = random.nextDouble(0.20, 0.45).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.DUB_REGGAE -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(48.0, 60.0).toFloat(),
                    decayMs = random.nextDouble(150.0, 230.0).toFloat(),
                    sweep = random.nextDouble(0.52, 0.68).toFloat(),
                    noise = random.nextDouble(0.01, 0.03).toFloat(),
                    toneHz = random.nextDouble(1100.0, 2000.0).toFloat(),
                    drive = random.nextDouble(0.08, 0.22).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    vintageMode = VintageMode.VINTAGE_12BIT,
                    attackMs = random.nextDouble(1.2, 3.0).toFloat(),
                    pitchDecayMs = random.nextDouble(20.0, 32.0).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.DANCEHALL_90S -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(54.0, 64.0).toFloat(),
                    decayMs = random.nextDouble(145.0, 220.0).toFloat(),
                    sweep = random.nextDouble(0.74, 0.88).toFloat(),
                    noise = random.nextDouble(0.02, 0.04).toFloat(),
                    toneHz = random.nextDouble(1900.0, 3400.0).toFloat(),
                    drive = random.nextDouble(0.22, 0.42).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    vintageMode = VintageMode.VINTAGE_12BIT,
                    attackMs = random.nextDouble(0.35, 0.90).toFloat(),
                    pitchDecayMs = random.nextDouble(15.0, 25.0).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.32, 0.56).toFloat(),
                    transientPunch = random.nextDouble(0.25, 0.50).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.BAILE_FUNK -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(58.0, 72.0).toFloat(),
                    decayMs = random.nextDouble(145.0, 230.0).toFloat(),
                    sweep = random.nextDouble(0.84, 0.95).toFloat(),
                    noise = random.nextDouble(0.02, 0.05).toFloat(),
                    toneHz = random.nextDouble(2400.0, 4400.0).toFloat(),
                    drive = random.nextDouble(0.35, 0.62).toFloat(),
                    driveCharacter = if (random.nextBoolean()) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.WAVEFOLD,
                    attackMs = random.nextDouble(0.25, 0.65).toFloat(),
                    pitchDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.45, 0.78).toFloat(),
                    transientPunch = random.nextDouble(0.35, 0.68).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.NEO_SOUL -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(45.0, 54.0).toFloat(),
                    decayMs = random.nextDouble(155.0, 240.0).toFloat(),
                    sweep = random.nextDouble(0.48, 0.64).toFloat(),
                    noise = random.nextDouble(0.01, 0.03).toFloat(),
                    toneHz = random.nextDouble(900.0, 1650.0).toFloat(),
                    drive = random.nextDouble(0.10, 0.22).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    vintageMode = VintageMode.VINTAGE_12BIT,
                    attackMs = random.nextDouble(1.6, 4.0).toFloat(),
                    pitchDecayMs = random.nextDouble(22.0, 34.0).toFloat(),
                    analogDrift = random.nextDouble(0.15, 0.35).toFloat(),
                    transientPunch = random.nextDouble(-0.10, 0.20).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.REGGAETON -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(56.0, 66.0).toFloat(),
                    decayMs = random.nextDouble(135.0, 195.0).toFloat(),
                    sweep = random.nextDouble(0.78, 0.88).toFloat(),
                    noise = random.nextDouble(0.01, 0.04).toFloat(),
                    toneHz = random.nextDouble(2000.0, 3400.0).toFloat(),
                    drive = random.nextDouble(0.20, 0.38).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    attackMs = random.nextDouble(0.3, 0.8).toFloat(),
                    pitchDecayMs = random.nextDouble(14.0, 22.0).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.40, 0.68).toFloat(),
                    transientPunch = random.nextDouble(0.25, 0.52).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.FOOTWORK_JUKE -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(54.0, 68.0).toFloat(),
                    decayMs = random.nextDouble(90.0, 150.0).toFloat(),
                    sweep = random.nextDouble(0.85, 0.95).toFloat(),
                    noise = random.nextDouble(0.02, 0.05).toFloat(),
                    toneHz = random.nextDouble(2600.0, 4600.0).toFloat(),
                    drive = random.nextDouble(0.25, 0.48).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    attackMs = random.nextDouble(0.2, 0.5).toFloat(),
                    pitchDecayMs = random.nextDouble(10.0, 17.0).toFloat(),
                    clickType = Sub808Click.ANALOG_TICK,
                    clickLevel = random.nextDouble(0.40, 0.72).toFloat(),
                    transientPunch = random.nextDouble(0.35, 0.65).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.BOOM_BAP -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(46.0, 56.0).toFloat(),
                    decayMs = random.nextDouble(180.0, 280.0).toFloat(),
                    sweep = random.nextDouble(0.60, 0.78).toFloat(),
                    noise = random.nextDouble(0.02, 0.05).toFloat(),
                    toneHz = random.nextDouble(1400.0, 2400.0).toFloat(),
                    drive = random.nextDouble(0.18, 0.38).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    vintageMode = VintageMode.VINTAGE_12BIT,
                    attackMs = random.nextDouble(0.8, 1.8).toFloat(),
                    pitchDecayMs = random.nextDouble(20.0, 32.0).toFloat(),
                    transientPunch = random.nextDouble(0.10, 0.40).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.LOFI_CHILL -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(44.0, 53.0).toFloat(),
                    decayMs = random.nextDouble(220.0, 360.0).toFloat(),
                    sweep = random.nextDouble(0.55, 0.72).toFloat(),
                    noise = random.nextDouble(0.01, 0.04).toFloat(),
                    toneHz = random.nextDouble(900.0, 1600.0).toFloat(),
                    drive = random.nextDouble(0.10, 0.25).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    vintageMode = if (random.nextBoolean()) VintageMode.LOFI_8BIT else VintageMode.VINTAGE_12BIT,
                    attackMs = random.nextDouble(2.0, 6.0).toFloat(),
                    pitchDecayMs = random.nextDouble(22.0, 38.0).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.AMAPIANO_LOG -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(52.0, 62.0).toFloat(),
                    decayMs = random.nextDouble(145.0, 225.0).toFloat(),
                    sweep = random.nextDouble(0.68, 0.82).toFloat(),
                    noise = random.nextDouble(0.01, 0.03).toFloat(),
                    toneHz = random.nextDouble(1600.0, 2800.0).toFloat(),
                    drive = random.nextDouble(0.18, 0.34).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    attackMs = random.nextDouble(0.6, 1.5).toFloat(),
                    pitchDecayMs = random.nextDouble(16.0, 26.0).toFloat(),
                    clickType = Sub808Click.WOOD_THUD,
                    clickLevel = random.nextDouble(0.35, 0.65).toFloat(),
                    transientPunch = random.nextDouble(0.25, 0.50).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.ACID_RAVE -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(48.0, 58.0).toFloat(),
                    decayMs = random.nextDouble(230.0, 350.0).toFloat(),
                    sweep = random.nextDouble(0.80, 0.92).toFloat(),
                    noise = random.nextDouble(0.02, 0.05).toFloat(),
                    toneHz = random.nextDouble(2800.0, 5200.0).toFloat(),
                    resonance = random.nextDouble(1.8, 3.0).toFloat(),
                    drive = random.nextDouble(0.35, 0.65).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    attackMs = random.nextDouble(0.25, 0.65).toFloat(),
                    pitchDecayMs = random.nextDouble(14.0, 24.0).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.45, 0.78).toFloat(),
                    transientPunch = random.nextDouble(0.35, 0.65).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.AFROBEATS -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(50.0, 60.0).toFloat(),
                    decayMs = random.nextDouble(160.0, 250.0).toFloat(),
                    sweep = random.nextDouble(0.65, 0.80).toFloat(),
                    noise = random.nextDouble(0.01, 0.04).toFloat(),
                    toneHz = random.nextDouble(1800.0, 3200.0).toFloat(),
                    drive = random.nextDouble(0.16, 0.32).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    attackMs = random.nextDouble(0.5, 1.4).toFloat(),
                    pitchDecayMs = random.nextDouble(16.0, 26.0).toFloat(),
                    clickType = Sub808Click.WOOD_THUD,
                    clickLevel = random.nextDouble(0.30, 0.55).toFloat(),
                    transientPunch = random.nextDouble(0.28, 0.52).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.MIAMI_BASS -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(44.0, 54.0).toFloat(),
                    decayMs = random.nextDouble(280.0, 440.0).toFloat(),
                    sweep = random.nextDouble(0.76, 0.90).toFloat(),
                    noise = random.nextDouble(0.02, 0.05).toFloat(),
                    toneHz = random.nextDouble(2200.0, 3800.0).toFloat(),
                    drive = random.nextDouble(0.20, 0.38).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    attackMs = random.nextDouble(0.3, 0.8).toFloat(),
                    pitchDecayMs = random.nextDouble(18.0, 30.0).toFloat(),
                    clickType = Sub808Click.ANALOG_TICK,
                    clickLevel = random.nextDouble(0.35, 0.65).toFloat(),
                    transientPunch = random.nextDouble(0.32, 0.58).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.BREAKCORE_IDM -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(54.0, 72.0).toFloat(),
                    decayMs = random.nextDouble(95.0, 175.0).toFloat(),
                    sweep = random.nextDouble(0.84, 0.96).toFloat(),
                    noise = random.nextDouble(0.03, 0.08).toFloat(),
                    toneHz = random.nextDouble(3400.0, 6800.0).toFloat(),
                    drive = random.nextDouble(0.38, 0.72).toFloat(),
                    driveCharacter = DriveCharacter.WAVEFOLD,
                    attackMs = random.nextDouble(0.15, 0.45).toFloat(),
                    pitchDecayMs = random.nextDouble(9.0, 18.0).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.50, 0.85).toFloat(),
                    transientPunch = random.nextDouble(0.45, 0.80).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
                KitFlavor.DRILL_UK_SLIDE -> {
                    val knocky = random.nextBoolean()
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(47.0, 58.0).toFloat(),
                        decayMs = random.nextDouble(115.0, 185.0).toFloat(),
                        sweep = random.nextDouble(0.76, 0.90).toFloat(),
                        noise = random.nextDouble(0.01, 0.04).toFloat(),
                        toneHz = random.nextDouble(2200.0, 4200.0).toFloat(),
                        drive = random.nextDouble(0.28, 0.56).toFloat(),
                        driveCharacter = if (knocky) DriveCharacter.WAVEFOLD else DriveCharacter.TUBE_ASYMMETRIC,
                        attackMs = random.nextDouble(0.2, 0.6).toFloat(),
                        pitchDecayMs = random.nextDouble(14.0, 26.0).toFloat(),
                        clickType = Sub808Click.TOP_KICK,
                        clickLevel = random.nextDouble(0.45, 0.80).toFloat(),
                        transientPunch = random.nextDouble(0.48, 0.82).toFloat(),
                        velocityTone = 0.42f,
                        velocityAttack = 0.28f,
                        seed = seed
                    )
                }
                KitFlavor.DUBSTEP_BROSTEP -> {
                    val chestCannon = random.nextBoolean()
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(46.0, 58.0).toFloat(),
                        decayMs = if (chestCannon) random.nextDouble(150.0, 240.0).toFloat() else random.nextDouble(105.0, 165.0).toFloat(),
                        sweep = random.nextDouble(0.84, 0.96).toFloat(),
                        noise = random.nextDouble(0.03, 0.09).toFloat(),
                        toneHz = random.nextDouble(3400.0, 6800.0).toFloat(),
                        drive = random.nextDouble(0.38, 0.68).toFloat(),
                        driveCharacter = if (chestCannon) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.WAVEFOLD,
                        attackMs = random.nextDouble(0.15, 0.5).toFloat(),
                        pitchDecayMs = random.nextDouble(20.0, 38.0).toFloat(),
                        clickType = Sub808Click.TOP_KICK,
                        clickLevel = random.nextDouble(0.55, 0.90).toFloat(),
                        transientPunch = random.nextDouble(0.58, 0.90).toFloat(),
                        resonance = random.nextDouble(1.4, 2.8).toFloat(),
                        velocityTone = 0.42f,
                        velocityAttack = 0.28f,
                        seed = seed
                    )
                }
                KitFlavor.SYNTH_FUNK_LINN -> {
                    val dmxPunch = random.nextBoolean()
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(50.0, 63.0).toFloat(),
                        decayMs = random.nextDouble(135.0, 225.0).toFloat(),
                        sweep = random.nextDouble(0.62, 0.78).toFloat(),
                        noise = random.nextDouble(0.03, 0.07).toFloat(),
                        toneHz = random.nextDouble(2400.0, 4400.0).toFloat(),
                        drive = random.nextDouble(0.22, 0.42).toFloat(),
                        driveCharacter = if (dmxPunch) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
                        vintageMode = VintageMode.VINTAGE_12BIT,
                        attackMs = random.nextDouble(0.35, 1.0).toFloat(),
                        pitchDecayMs = random.nextDouble(16.0, 30.0).toFloat(),
                        clickType = Sub808Click.ANALOG_TICK,
                        clickLevel = random.nextDouble(0.38, 0.68).toFloat(),
                        transientPunch = random.nextDouble(0.40, 0.70).toFloat(),
                        velocityTone = 0.42f,
                        velocityAttack = 0.28f,
                        seed = seed
                    )
                }
                KitFlavor.TECH_HOUSE_GROOVE -> {
                    val rolling = random.nextBoolean()
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(48.0, 59.0).toFloat(),
                        decayMs = if (rolling) random.nextDouble(145.0, 220.0).toFloat() else random.nextDouble(115.0, 170.0).toFloat(),
                        sweep = random.nextDouble(0.72, 0.86).toFloat(),
                        noise = random.nextDouble(0.015, 0.045).toFloat(),
                        toneHz = random.nextDouble(1800.0, 3400.0).toFloat(),
                        drive = random.nextDouble(0.18, 0.36).toFloat(),
                        driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                        attackMs = random.nextDouble(0.25, 0.75).toFloat(),
                        pitchDecayMs = random.nextDouble(14.0, 26.0).toFloat(),
                        clickType = Sub808Click.TOP_KICK,
                        clickLevel = random.nextDouble(0.35, 0.64).toFloat(),
                        transientPunch = random.nextDouble(0.36, 0.66).toFloat(),
                        velocityTone = 0.42f,
                        velocityAttack = 0.28f,
                        seed = seed
                    )
                }
                KitFlavor.DISCO_BOOGIE -> {
                    val tightAcoustic = random.nextBoolean()
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(50.0, 62.0).toFloat(),
                        decayMs = if (tightAcoustic) random.nextDouble(125.0, 195.0).toFloat() else random.nextDouble(160.0, 240.0).toFloat(),
                        sweep = if (tightAcoustic) random.nextDouble(0.52, 0.68).toFloat() else random.nextDouble(0.64, 0.80).toFloat(),
                        noise = random.nextDouble(0.02, 0.06).toFloat(),
                        toneHz = random.nextDouble(1900.0, 3400.0).toFloat(),
                        drive = random.nextDouble(0.14, 0.30).toFloat(),
                        driveCharacter = DriveCharacter.TAPE_WARMTH,
                        attackMs = random.nextDouble(0.6, 1.5).toFloat(),
                        pitchDecayMs = random.nextDouble(16.0, 28.0).toFloat(),
                        clickType = if (tightAcoustic) Sub808Click.TOP_KICK else Sub808Click.WOOD_THUD,
                        clickLevel = random.nextDouble(0.28, 0.56).toFloat(),
                        transientPunch = random.nextDouble(0.30, 0.55).toFloat(),
                        analogDrift = random.nextDouble(0.15, 0.32).toFloat(),
                        velocityTone = 0.42f,
                        velocityAttack = 0.28f,
                        seed = seed
                    )
                }
                KitFlavor.GABBER_HARD -> {
                    val arche = random.nextInt(3)
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(44.0, 56.0).toFloat(),
                        decayMs = when (arche) {
                            0 -> random.nextDouble(220.0, 360.0).toFloat()
                            1 -> random.nextDouble(140.0, 220.0).toFloat()
                            else -> random.nextDouble(280.0, 440.0).toFloat()
                        },
                        sweep = random.nextDouble(0.88, 0.98).toFloat(),
                        noise = random.nextDouble(0.02, 0.07).toFloat(),
                        toneHz = random.nextDouble(3800.0, 7800.0).toFloat(),
                        drive = random.nextDouble(0.62, 0.94).toFloat(),
                        driveCharacter = when (arche) {
                            0 -> DriveCharacter.WAVEFOLD
                            1 -> DriveCharacter.TUBE_ASYMMETRIC
                            else -> DriveCharacter.TAPE_WARMTH
                        },
                        attackMs = random.nextDouble(0.15, 0.45).toFloat(),
                        pitchDecayMs = random.nextDouble(24.0, 52.0).toFloat(),
                        clickType = Sub808Click.TOP_KICK,
                        clickLevel = random.nextDouble(0.55, 0.92).toFloat(),
                        transientPunch = random.nextDouble(0.55, 0.88).toFloat(),
                        resonance = random.nextDouble(1.8, 3.8).toFloat(),
                        velocityTone = 0.42f,
                        velocityAttack = 0.28f,
                        seed = seed
                    )
                }
                KitFlavor.INDUSTRIAL_EBM -> {
                    val metallic = random.nextBoolean()
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(45.0, 58.0).toFloat(),
                        decayMs = random.nextDouble(150.0, 260.0).toFloat(),
                        sweep = random.nextDouble(0.76, 0.92).toFloat(),
                        noise = if (metallic) random.nextDouble(0.05, 0.12).toFloat() else random.nextDouble(0.02, 0.06).toFloat(),
                        toneHz = random.nextDouble(2400.0, 5200.0).toFloat(),
                        drive = random.nextDouble(0.38, 0.70).toFloat(),
                        driveCharacter = if (metallic) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.WAVEFOLD,
                        attackMs = random.nextDouble(0.2, 0.7).toFloat(),
                        pitchDecayMs = random.nextDouble(18.0, 34.0).toFloat(),
                        clickType = if (metallic) Sub808Click.TOP_KICK else Sub808Click.ANALOG_TICK,
                        clickLevel = random.nextDouble(0.40, 0.78).toFloat(),
                        transientPunch = random.nextDouble(0.40, 0.72).toFloat(),
                        resonance = random.nextDouble(1.4, 3.0).toFloat(),
                        velocityTone = 0.42f,
                        velocityAttack = 0.28f,
                        seed = seed
                    )
                }
                KitFlavor.MINIMAL_MICRO -> {
                    val rubbery = random.nextBoolean()
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(49.0, 63.0).toFloat(),
                        decayMs = random.nextDouble(88.0, 148.0).toFloat(),
                        sweep = if (rubbery) random.nextDouble(0.68, 0.84).toFloat() else random.nextDouble(0.45, 0.64).toFloat(),
                        noise = random.nextDouble(0.005, 0.025).toFloat(),
                        toneHz = random.nextDouble(1200.0, 2600.0).toFloat(),
                        drive = random.nextDouble(0.08, 0.22).toFloat(),
                        driveCharacter = DriveCharacter.TAPE_WARMTH,
                        attackMs = random.nextDouble(0.25, 0.9).toFloat(),
                        pitchDecayMs = random.nextDouble(8.0, 18.0).toFloat(),
                        clickType = if (rubbery) Sub808Click.ANALOG_TICK else Sub808Click.WOOD_THUD,
                        clickLevel = random.nextDouble(0.25, 0.62).toFloat(),
                        transientPunch = random.nextDouble(0.25, 0.55).toFloat(),
                        velocityTone = 0.42f,
                        velocityAttack = 0.28f,
                        seed = seed
                    )
                }
                else -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(48.0, 62.0).toFloat(),
                    decayMs = random.nextDouble(180.0, 320.0).toFloat(),
                    sweep = random.nextDouble(0.70, 0.88).toFloat(),
                    noise = random.nextDouble(0.01, 0.05).toFloat(),
                    toneHz = random.nextDouble(1800.0, 3500.0).toFloat(),
                    drive = random.nextDouble(0.15, 0.35).toFloat(),
                    driveCharacter = DriveCharacter.entries[random.nextInt(DriveCharacter.entries.size)],
                    attackMs = random.nextDouble(0.5, 1.5).toFloat(),
                    pitchDecayMs = random.nextDouble(18.0, 30.0).toFloat(),
                    clickType = Sub808Click.entries[random.nextInt(Sub808Click.entries.size)],
                    clickLevel = random.nextDouble(0.2, 0.6).toFloat(),
                    velocityTone = 0.42f,
                    velocityAttack = 0.28f,
                    seed = seed
                )
            }
            DrumVoice.SNARE -> when (targetFlavor) {
                KitFlavor.TRAP_DRILL -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(195.0, 240.0).toFloat(),
                    decayMs = random.nextDouble(100.0, 150.0).toFloat(),
                    sweep = random.nextDouble(0.18, 0.32).toFloat(),
                    noise = random.nextDouble(0.70, 0.88).toFloat(),
                    toneHz = random.nextDouble(8500.0, 12500.0).toFloat(),
                    drive = random.nextDouble(0.18, 0.35).toFloat(),
                    snareSnappy = random.nextDouble(0.75, 0.95).toFloat(),
                    attackMs = random.nextDouble(0.3, 0.6).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.PHONK_DRIFT -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(210.0, 280.0).toFloat(),
                    decayMs = random.nextDouble(110.0, 170.0).toFloat(),
                    sweep = random.nextDouble(0.15, 0.30).toFloat(),
                    noise = random.nextDouble(0.75, 0.95).toFloat(),
                    toneHz = random.nextDouble(9000.0, 14000.0).toFloat(),
                    drive = random.nextDouble(0.35, 0.65).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    vintageMode = if (random.nextBoolean()) VintageMode.LOFI_8BIT else VintageMode.VINTAGE_12BIT,
                    snareSnappy = random.nextDouble(0.80, 0.98).toFloat(),
                    attackMs = random.nextDouble(0.2, 0.5).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.ELECTRO_808 -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(170.0, 205.0).toFloat(),
                    decayMs = random.nextDouble(120.0, 175.0).toFloat(),
                    sweep = random.nextDouble(0.16, 0.28).toFloat(),
                    noise = random.nextDouble(0.72, 0.88).toFloat(),
                    toneHz = random.nextDouble(8500.0, 12000.0).toFloat(),
                    drive = random.nextDouble(0.10, 0.24).toFloat(),
                    snareSnappy = random.nextDouble(0.70, 0.88).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.HOUSE_909 -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(180.0, 220.0).toFloat(),
                    decayMs = random.nextDouble(120.0, 180.0).toFloat(),
                    sweep = random.nextDouble(0.12, 0.25).toFloat(),
                    noise = random.nextDouble(0.65, 0.85).toFloat(),
                    toneHz = random.nextDouble(7500.0, 11000.0).toFloat(),
                    drive = random.nextDouble(0.10, 0.25).toFloat(),
                    snareSnappy = random.nextDouble(0.70, 0.90).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.DNB_JUNGLE -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(240.0, 340.0).toFloat(),
                    decayMs = random.nextDouble(85.0, 140.0).toFloat(),
                    sweep = random.nextDouble(0.18, 0.35).toFloat(),
                    noise = random.nextDouble(0.85, 0.98).toFloat(),
                    toneHz = random.nextDouble(9500.0, 15000.0).toFloat(),
                    drive = random.nextDouble(0.20, 0.40).toFloat(),
                    snareSnappy = random.nextDouble(0.85, 1.0).toFloat(),
                    attackMs = random.nextDouble(0.15, 0.4).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(215.0, 285.0).toFloat(),
                    decayMs = random.nextDouble(80.0, 125.0).toFloat(),
                    sweep = random.nextDouble(0.18, 0.32).toFloat(),
                    noise = random.nextDouble(0.62, 0.82).toFloat(),
                    toneHz = random.nextDouble(8500.0, 13000.0).toFloat(),
                    drive = random.nextDouble(0.15, 0.30).toFloat(),
                    snareSnappy = random.nextDouble(0.78, 0.95).toFloat(),
                    attackMs = random.nextDouble(0.2, 0.5).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.RAGE_HYPER -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(205.0, 265.0).toFloat(),
                    decayMs = random.nextDouble(105.0, 165.0).toFloat(),
                    sweep = random.nextDouble(0.20, 0.38).toFloat(),
                    noise = random.nextDouble(0.80, 0.96).toFloat(),
                    toneHz = random.nextDouble(10500.0, 16000.0).toFloat(),
                    drive = random.nextDouble(0.45, 0.75).toFloat(),
                    driveCharacter = DriveCharacter.WAVEFOLD,
                    snareSnappy = random.nextDouble(0.85, 1.0).toFloat(),
                    attackMs = random.nextDouble(0.15, 0.4).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.TECHNO_CLUB -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(220.0, 310.0).toFloat(),
                    decayMs = random.nextDouble(125.0, 210.0).toFloat(),
                    sweep = random.nextDouble(0.16, 0.32).toFloat(),
                    noise = random.nextDouble(0.82, 0.96).toFloat(),
                    toneHz = random.nextDouble(8000.0, 13500.0).toFloat(),
                    drive = random.nextDouble(0.35, 0.65).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    resonance = random.nextDouble(1.6, 2.8).toFloat(),
                    snareSnappy = random.nextDouble(0.75, 0.95).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.DUB_REGGAE -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(190.0, 255.0).toFloat(),
                    decayMs = random.nextDouble(110.0, 170.0).toFloat(),
                    sweep = random.nextDouble(0.12, 0.24).toFloat(),
                    noise = random.nextDouble(0.58, 0.80).toFloat(),
                    toneHz = random.nextDouble(5500.0, 8800.0).toFloat(),
                    drive = random.nextDouble(0.12, 0.26).toFloat(),
                    vintageMode = VintageMode.VINTAGE_12BIT,
                    snareSnappy = random.nextDouble(0.65, 0.88).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.DANCEHALL_90S -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(205.0, 260.0).toFloat(),
                    decayMs = random.nextDouble(90.0, 145.0).toFloat(),
                    sweep = random.nextDouble(0.18, 0.34).toFloat(),
                    noise = random.nextDouble(0.62, 0.84).toFloat(),
                    toneHz = random.nextDouble(6400.0, 10200.0).toFloat(),
                    drive = random.nextDouble(0.18, 0.36).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    vintageMode = VintageMode.VINTAGE_12BIT,
                    snareSnappy = random.nextDouble(0.72, 0.92).toFloat(),
                    attackMs = random.nextDouble(0.25, 0.55).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.BAILE_FUNK -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(215.0, 285.0).toFloat(),
                    decayMs = random.nextDouble(85.0, 135.0).toFloat(),
                    sweep = random.nextDouble(0.20, 0.36).toFloat(),
                    noise = random.nextDouble(0.68, 0.88).toFloat(),
                    toneHz = random.nextDouble(8200.0, 13000.0).toFloat(),
                    drive = random.nextDouble(0.22, 0.44).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    snareSnappy = random.nextDouble(0.78, 0.96).toFloat(),
                    attackMs = random.nextDouble(0.2, 0.5).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.NEO_SOUL -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(175.0, 220.0).toFloat(),
                    decayMs = random.nextDouble(90.0, 140.0).toFloat(),
                    sweep = random.nextDouble(0.10, 0.22).toFloat(),
                    noise = random.nextDouble(0.50, 0.72).toFloat(),
                    toneHz = random.nextDouble(4500.0, 7500.0).toFloat(),
                    drive = random.nextDouble(0.08, 0.20).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    vintageMode = VintageMode.VINTAGE_12BIT,
                    analogDrift = random.nextDouble(0.18, 0.38).toFloat(),
                    snareSnappy = random.nextDouble(0.40, 0.68).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.REGGAETON -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(215.0, 275.0).toFloat(),
                    decayMs = random.nextDouble(82.0, 128.0).toFloat(),
                    sweep = random.nextDouble(0.22, 0.38).toFloat(),
                    noise = random.nextDouble(0.58, 0.78).toFloat(),
                    toneHz = random.nextDouble(6500.0, 10200.0).toFloat(),
                    drive = random.nextDouble(0.15, 0.30).toFloat(),
                    snareSnappy = random.nextDouble(0.68, 0.88).toFloat(),
                    attackMs = random.nextDouble(0.25, 0.55).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.FOOTWORK_JUKE -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(195.0, 255.0).toFloat(),
                    decayMs = random.nextDouble(65.0, 108.0).toFloat(),
                    sweep = random.nextDouble(0.18, 0.32).toFloat(),
                    noise = random.nextDouble(0.72, 0.92).toFloat(),
                    toneHz = random.nextDouble(9000.0, 14500.0).toFloat(),
                    drive = random.nextDouble(0.20, 0.38).toFloat(),
                    snareSnappy = random.nextDouble(0.82, 0.98).toFloat(),
                    attackMs = random.nextDouble(0.15, 0.4).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.WEST_COAST -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(165.0, 200.0).toFloat(),
                    decayMs = random.nextDouble(130.0, 185.0).toFloat(),
                    sweep = random.nextDouble(0.14, 0.26).toFloat(),
                    noise = random.nextDouble(0.65, 0.82).toFloat(),
                    toneHz = random.nextDouble(6500.0, 9500.0).toFloat(),
                    drive = random.nextDouble(0.16, 0.32).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    snareSnappy = random.nextDouble(0.65, 0.85).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.SYNTHWAVE_80S -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(160.0, 210.0).toFloat(),
                    decayMs = random.nextDouble(190.0, 320.0).toFloat(),
                    sweep = random.nextDouble(0.10, 0.25).toFloat(),
                    noise = random.nextDouble(0.80, 0.95).toFloat(),
                    noiseDecayMs = random.nextDouble(200.0, 350.0).toFloat(),
                    toneHz = random.nextDouble(6500.0, 10000.0).toFloat(),
                    drive = random.nextDouble(0.18, 0.35).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    analogDrift = random.nextDouble(0.15, 0.35).toFloat(),
                    snareSnappy = random.nextDouble(0.60, 0.85).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.BOOM_BAP -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(170.0, 205.0).toFloat(),
                    decayMs = random.nextDouble(130.0, 190.0).toFloat(),
                    sweep = random.nextDouble(0.15, 0.28).toFloat(),
                    noise = random.nextDouble(0.65, 0.85).toFloat(),
                    toneHz = random.nextDouble(6500.0, 9500.0).toFloat(),
                    drive = random.nextDouble(0.15, 0.32).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    vintageMode = VintageMode.VINTAGE_12BIT,
                    snareSnappy = random.nextDouble(0.45, 0.70).toFloat(),
                    analogDrift = random.nextDouble(0.10, 0.30).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.AMAPIANO_LOG -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(195.0, 245.0).toFloat(),
                    decayMs = random.nextDouble(85.0, 130.0).toFloat(),
                    sweep = random.nextDouble(0.14, 0.28).toFloat(),
                    noise = random.nextDouble(0.60, 0.80).toFloat(),
                    toneHz = random.nextDouble(6500.0, 10200.0).toFloat(),
                    drive = random.nextDouble(0.12, 0.26).toFloat(),
                    snareSnappy = random.nextDouble(0.68, 0.88).toFloat(),
                    attackMs = random.nextDouble(0.25, 0.60).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.ACID_RAVE -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(190.0, 255.0).toFloat(),
                    decayMs = random.nextDouble(120.0, 190.0).toFloat(),
                    sweep = random.nextDouble(0.18, 0.34).toFloat(),
                    noise = random.nextDouble(0.75, 0.94).toFloat(),
                    toneHz = random.nextDouble(8500.0, 14000.0).toFloat(),
                    resonance = random.nextDouble(1.5, 2.5).toFloat(),
                    drive = random.nextDouble(0.28, 0.52).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    snareSnappy = random.nextDouble(0.78, 0.96).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.LOFI_CHILL -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(160.0, 195.0).toFloat(),
                    decayMs = random.nextDouble(140.0, 220.0).toFloat(),
                    noise = random.nextDouble(0.60, 0.85).toFloat(),
                    toneHz = random.nextDouble(5000.0, 7500.0).toFloat(),
                    drive = random.nextDouble(0.10, 0.25).toFloat(),
                    vintageMode = VintageMode.LOFI_8BIT,
                    attackMs = random.nextDouble(1.0, 3.5).toFloat(),
                    snareSnappy = random.nextDouble(0.50, 0.75).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.AFROBEATS -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(200.0, 250.0).toFloat(),
                    decayMs = random.nextDouble(90.0, 145.0).toFloat(),
                    sweep = random.nextDouble(0.15, 0.28).toFloat(),
                    noise = random.nextDouble(0.58, 0.78).toFloat(),
                    toneHz = random.nextDouble(6800.0, 10500.0).toFloat(),
                    drive = random.nextDouble(0.14, 0.28).toFloat(),
                    snareSnappy = random.nextDouble(0.65, 0.86).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.MIAMI_BASS -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(175.0, 220.0).toFloat(),
                    decayMs = random.nextDouble(135.0, 210.0).toFloat(),
                    sweep = random.nextDouble(0.18, 0.32).toFloat(),
                    noise = random.nextDouble(0.72, 0.90).toFloat(),
                    toneHz = random.nextDouble(8500.0, 13500.0).toFloat(),
                    drive = random.nextDouble(0.18, 0.36).toFloat(),
                    snareSnappy = random.nextDouble(0.75, 0.92).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.BREAKCORE_IDM -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(215.0, 285.0).toFloat(),
                    decayMs = random.nextDouble(85.0, 165.0).toFloat(),
                    sweep = random.nextDouble(0.24, 0.42).toFloat(),
                    noise = random.nextDouble(0.78, 0.96).toFloat(),
                    toneHz = random.nextDouble(9500.0, 15500.0).toFloat(),
                    drive = random.nextDouble(0.32, 0.62).toFloat(),
                    driveCharacter = DriveCharacter.WAVEFOLD,
                    snareSnappy = random.nextDouble(0.82, 0.98).toFloat(),
                    transientPunch = random.nextDouble(0.45, 0.80).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
                KitFlavor.DRILL_UK_SLIDE -> {
                    val razor = random.nextBoolean()
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(215.0, 295.0).toFloat(),
                        decayMs = random.nextDouble(72.0, 128.0).toFloat(),
                        sweep = random.nextDouble(0.18, 0.34).toFloat(),
                        noise = if (razor) random.nextDouble(0.76, 0.94).toFloat() else random.nextDouble(0.58, 0.78).toFloat(),
                        toneHz = random.nextDouble(8800.0, 14500.0).toFloat(),
                        drive = random.nextDouble(0.24, 0.48).toFloat(),
                        driveCharacter = DriveCharacter.WAVEFOLD,
                        snareSnappy = random.nextDouble(0.78, 0.96).toFloat(),
                        transientPunch = random.nextDouble(0.45, 0.78).toFloat(),
                        velocityTone = 0.48f,
                        velocityAttack = 0.22f,
                        seed = seed
                    )
                }
                KitFlavor.DUBSTEP_BROSTEP -> {
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(185.0, 225.0).toFloat(),
                        decayMs = random.nextDouble(145.0, 235.0).toFloat(),
                        sweep = random.nextDouble(0.28, 0.46).toFloat(),
                        noise = random.nextDouble(0.84, 0.98).toFloat(),
                        toneHz = random.nextDouble(9200.0, 15200.0).toFloat(),
                        drive = random.nextDouble(0.36, 0.64).toFloat(),
                        driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                        snareSnappy = random.nextDouble(0.84, 0.98).toFloat(),
                        transientPunch = random.nextDouble(0.55, 0.88).toFloat(),
                        velocityTone = 0.48f,
                        velocityAttack = 0.22f,
                        seed = seed
                    )
                }
                KitFlavor.SYNTH_FUNK_LINN -> {
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(175.0, 220.0).toFloat(),
                        decayMs = random.nextDouble(115.0, 185.0).toFloat(),
                        sweep = random.nextDouble(0.16, 0.30).toFloat(),
                        noise = random.nextDouble(0.72, 0.90).toFloat(),
                        toneHz = random.nextDouble(7200.0, 11800.0).toFloat(),
                        drive = random.nextDouble(0.20, 0.42).toFloat(),
                        driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                        vintageMode = VintageMode.VINTAGE_12BIT,
                        snareSnappy = random.nextDouble(0.72, 0.92).toFloat(),
                        velocityTone = 0.48f,
                        velocityAttack = 0.22f,
                        seed = seed
                    )
                }
                KitFlavor.TECH_HOUSE_GROOVE -> {
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(195.0, 255.0).toFloat(),
                        decayMs = random.nextDouble(85.0, 145.0).toFloat(),
                        sweep = random.nextDouble(0.14, 0.28).toFloat(),
                        noise = random.nextDouble(0.70, 0.88).toFloat(),
                        toneHz = random.nextDouble(8200.0, 13200.0).toFloat(),
                        drive = random.nextDouble(0.18, 0.38).toFloat(),
                        driveCharacter = DriveCharacter.TAPE_WARMTH,
                        snareSnappy = random.nextDouble(0.74, 0.92).toFloat(),
                        velocityTone = 0.48f,
                        velocityAttack = 0.22f,
                        seed = seed
                    )
                }
                KitFlavor.DISCO_BOOGIE -> {
                    val studioDry = random.nextBoolean()
                    DrumPatch(
                        voice = voice,
                        pitchHz = if (studioDry) random.nextDouble(185.0, 230.0).toFloat() else random.nextDouble(150.0, 190.0).toFloat(),
                        decayMs = if (studioDry) random.nextDouble(95.0, 145.0).toFloat() else random.nextDouble(145.0, 210.0).toFloat(),
                        sweep = random.nextDouble(0.14, 0.28).toFloat(),
                        noise = random.nextDouble(0.62, 0.84).toFloat(),
                        toneHz = random.nextDouble(6500.0, 10500.0).toFloat(),
                        drive = random.nextDouble(0.12, 0.28).toFloat(),
                        driveCharacter = DriveCharacter.TAPE_WARMTH,
                        snareSnappy = random.nextDouble(0.60, 0.88).toFloat(),
                        analogDrift = random.nextDouble(0.18, 0.36).toFloat(),
                        articulation = if (!studioDry && random.nextInt(4) == 0) VoiceArticulation.SLAP else VoiceArticulation.STANDARD,
                        velocityTone = 0.48f,
                        velocityAttack = 0.22f,
                        seed = seed
                    )
                }
                KitFlavor.GABBER_HARD -> {
                    val noisyClang = random.nextBoolean()
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(175.0, 250.0).toFloat(),
                        decayMs = random.nextDouble(130.0, 210.0).toFloat(),
                        sweep = random.nextDouble(0.22, 0.42).toFloat(),
                        noise = random.nextDouble(0.82, 0.96).toFloat(),
                        toneHz = random.nextDouble(9000.0, 14800.0).toFloat(),
                        drive = random.nextDouble(0.42, 0.72).toFloat(),
                        driveCharacter = if (noisyClang) DriveCharacter.WAVEFOLD else DriveCharacter.TUBE_ASYMMETRIC,
                        snareSnappy = random.nextDouble(0.80, 0.98).toFloat(),
                        transientPunch = random.nextDouble(0.45, 0.78).toFloat(),
                        velocityTone = 0.48f,
                        velocityAttack = 0.22f,
                        seed = seed
                    )
                }
                KitFlavor.INDUSTRIAL_EBM -> {
                    val gated = random.nextBoolean()
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(160.0, 225.0).toFloat(),
                        decayMs = if (gated) random.nextDouble(150.0, 240.0).toFloat() else random.nextDouble(95.0, 145.0).toFloat(),
                        sweep = random.nextDouble(0.16, 0.34).toFloat(),
                        noise = random.nextDouble(0.74, 0.94).toFloat(),
                        toneHz = random.nextDouble(7800.0, 13200.0).toFloat(),
                        drive = random.nextDouble(0.32, 0.58).toFloat(),
                        driveCharacter = DriveCharacter.WAVEFOLD,
                        vintageMode = if (random.nextInt(3) == 0) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                        snareSnappy = random.nextDouble(0.75, 0.95).toFloat(),
                        articulation = if (random.nextInt(4) == 0) VoiceArticulation.BACKWARD else VoiceArticulation.STANDARD,
                        velocityTone = 0.48f,
                        velocityAttack = 0.22f,
                        seed = seed
                    )
                }
                KitFlavor.MINIMAL_MICRO -> {
                    val clicky = random.nextBoolean()
                    DrumPatch(
                        voice = voice,
                        pitchHz = random.nextDouble(215.0, 290.0).toFloat(),
                        decayMs = random.nextDouble(55.0, 105.0).toFloat(),
                        sweep = random.nextDouble(0.10, 0.24).toFloat(),
                        noise = if (clicky) random.nextDouble(0.45, 0.68).toFloat() else random.nextDouble(0.72, 0.88).toFloat(),
                        toneHz = random.nextDouble(6200.0, 10200.0).toFloat(),
                        drive = random.nextDouble(0.06, 0.20).toFloat(),
                        snareSnappy = random.nextDouble(0.60, 0.88).toFloat(),
                        attackMs = random.nextDouble(0.15, 0.45).toFloat(),
                        articulation = if (clicky && random.nextBoolean()) VoiceArticulation.MUTED else VoiceArticulation.STANDARD,
                        velocityTone = 0.48f,
                        velocityAttack = 0.22f,
                        seed = seed
                    )
                }
                else -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(175.0, 215.0).toFloat(),
                    decayMs = random.nextDouble(120.0, 170.0).toFloat(),
                    noise = random.nextDouble(0.68, 0.82).toFloat(),
                    toneHz = random.nextDouble(7500.0, 10500.0).toFloat(),
                    drive = random.nextDouble(0.12, 0.25).toFloat(),
                    snareSnappy = random.nextDouble(0.55, 0.85).toFloat(),
                    velocityTone = 0.48f,
                    velocityAttack = 0.22f,
                    seed = seed
                )
            }
            DrumVoice.CLAP -> {
                val clapArche = random.nextInt(3)
                DrumPatch(
                    voice = voice,
                    pitchHz = when (clapArche) {
                        0 -> random.nextDouble(240.0, 340.0).toFloat()
                        1 -> random.nextDouble(330.0, 440.0).toFloat()
                        else -> random.nextDouble(410.0, 560.0).toFloat()
                    },
                    decayMs = when (targetFlavor) {
                        KitFlavor.NEO_SOUL, KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS, KitFlavor.MINIMAL_MICRO -> random.nextDouble(52.0, 96.0).toFloat()
                        KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM -> random.nextDouble(62.0, 112.0).toFloat()
                        KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.TECH_HOUSE_GROOVE -> random.nextDouble(75.0, 128.0).toFloat()
                        KitFlavor.TRAP_DRILL, KitFlavor.DRILL_UK_SLIDE, KitFlavor.DNB_JUNGLE, KitFlavor.RAGE_HYPER -> random.nextDouble(85.0, 145.0).toFloat()
                        KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON, KitFlavor.DISCO_BOOGIE, KitFlavor.SYNTH_FUNK_LINN -> random.nextDouble(95.0, 175.0).toFloat()
                        KitFlavor.SYNTHWAVE_80S, KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.MIAMI_BASS, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM, KitFlavor.DUBSTEP_BROSTEP -> random.nextDouble(160.0, 265.0).toFloat()
                        else -> random.nextDouble(110.0, 220.0).toFloat()
                    },
                    noise = random.nextDouble(0.82, 0.99).toFloat(),
                    toneHz = when (targetFlavor) {
                        KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.MINIMAL_MICRO -> random.nextDouble(4200.0, 7400.0).toFloat()
                        KitFlavor.NEO_SOUL, KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS, KitFlavor.DANCEHALL_90S, KitFlavor.DISCO_BOOGIE, KitFlavor.SYNTH_FUNK_LINN -> random.nextDouble(5400.0, 9200.0).toFloat()
                        KitFlavor.HOUSE_909, KitFlavor.TECH_HOUSE_GROOVE, KitFlavor.ACID_RAVE, KitFlavor.TRAP_DRILL, KitFlavor.DRILL_UK_SLIDE, KitFlavor.DUBSTEP_BROSTEP, KitFlavor.DNB_JUNGLE, KitFlavor.RAGE_HYPER, KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM, KitFlavor.MIAMI_BASS, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(7500.0, 13200.0).toFloat()
                        else -> random.nextDouble(5500.0, 9800.0).toFloat()
                    },
                    drive = when (targetFlavor) {
                        KitFlavor.RAGE_HYPER, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.BREAKCORE_IDM, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM, KitFlavor.DUBSTEP_BROSTEP -> random.nextDouble(0.32, 0.62).toFloat()
                        KitFlavor.PHONK_DRIFT, KitFlavor.TRAP_DRILL, KitFlavor.DRILL_UK_SLIDE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.FOOTWORK_JUKE, KitFlavor.MIAMI_BASS, KitFlavor.SYNTH_FUNK_LINN -> random.nextDouble(0.22, 0.45).toFloat()
                        else -> random.nextDouble(0.08, 0.28).toFloat()
                    },
                    driveCharacter = when {
                        targetFlavor in setOf(KitFlavor.RAGE_HYPER, KitFlavor.BREAKCORE_IDM, KitFlavor.GABBER_HARD) -> DriveCharacter.WAVEFOLD
                        targetFlavor == KitFlavor.INDUSTRIAL_EBM -> DriveCharacter.WAVEFOLD
                        clapArche == 2 -> DriveCharacter.TUBE_ASYMMETRIC
                        else -> DriveCharacter.TAPE_WARMTH
                    },
                    resonance = when (clapArche) {
                        2 -> random.nextDouble(2.0, 4.2).toFloat()
                        1 -> random.nextDouble(1.0, 2.2).toFloat()
                        else -> random.nextDouble(0.6, 1.3).toFloat()
                    },
                    clapSpreadMs = when (targetFlavor) {
                        KitFlavor.NEO_SOUL, KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS, KitFlavor.MINIMAL_MICRO -> random.nextDouble(4.5, 9.5).toFloat()
                        KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT, KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM -> random.nextDouble(6.0, 13.5).toFloat()
                        KitFlavor.BOOM_BAP, KitFlavor.WEST_COAST, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON, KitFlavor.DISCO_BOOGIE -> random.nextDouble(9.0, 18.0).toFloat()
                        KitFlavor.HOUSE_909, KitFlavor.SYNTHWAVE_80S, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.MIAMI_BASS, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(14.0, 26.5).toFloat()
                        else -> random.nextDouble(10.0, 24.0).toFloat()
                    },
                    analogDrift = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.SYNTHWAVE_80S, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) random.nextDouble(0.18, 0.42).toFloat() else random.nextDouble(0.04, 0.16).toFloat(),
                    vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.PHONK_DRIFT, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                    articulation = if (clapArche == 0 && random.nextInt(4) == 0) VoiceArticulation.SLAP else VoiceArticulation.STANDARD,
                    velocityTone = 0.35f,
                    velocityAttack = 0.20f,
                    seed = seed
                )
            }
            DrumVoice.CLOSED_HAT -> {
                val hatArche = random.nextInt(3)
                DrumPatch(
                    voice = voice,
                    pitchHz = when (targetFlavor) {
                        KitFlavor.ELECTRO_808, KitFlavor.TRAP_DRILL, KitFlavor.UK_GARAGE, KitFlavor.RAGE_HYPER, KitFlavor.FOOTWORK_JUKE, KitFlavor.BAILE_FUNK, KitFlavor.GABBER_HARD -> random.nextDouble(355.0, 520.0).toFloat()
                        KitFlavor.MINIMAL_MICRO -> random.nextDouble(410.0, 620.0).toFloat()
                        else -> random.nextDouble(290.0, 455.0).toFloat()
                    },
                    decayMs = when (targetFlavor) {
                        KitFlavor.FOOTWORK_JUKE, KitFlavor.MINIMAL_MICRO -> random.nextDouble(11.0, 24.0).toFloat()
                        KitFlavor.TRAP_DRILL, KitFlavor.DNB_JUNGLE, KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON -> random.nextDouble(16.0, 31.0).toFloat()
                        KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE -> random.nextDouble(22.0, 45.0).toFloat()
                        KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(26.0, 56.0).toFloat()
                        else -> random.nextDouble(20.0, 50.0).toFloat()
                    },
                    noise = when {
                        targetFlavor in setOf(KitFlavor.LOFI_CHILL, KitFlavor.NEO_SOUL) -> random.nextDouble(0.35, 0.58).toFloat()
                        hatArche == 2 -> random.nextDouble(0.45, 0.72).toFloat()
                        else -> random.nextDouble(0.20, 0.44).toFloat()
                    },
                    toneHz = when (targetFlavor) {
                        KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(8400.0, 12800.0).toFloat()
                        KitFlavor.PHONK_DRIFT, KitFlavor.SYNTHWAVE_80S, KitFlavor.DISCO_BOOGIE -> random.nextDouble(10800.0, 15200.0).toFloat()
                        KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD -> random.nextDouble(14500.0, 18000.0).toFloat()
                        else -> random.nextDouble(12800.0, 17800.0).toFloat()
                    },
                    drive = when (targetFlavor) {
                        KitFlavor.PHONK_DRIFT, KitFlavor.RAGE_HYPER, KitFlavor.TECHNO_CLUB, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(0.22, 0.52).toFloat()
                        else -> random.nextDouble(0.05, 0.25).toFloat()
                    },
                    driveCharacter = if (hatArche == 1 && targetFlavor in setOf(KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM, KitFlavor.RAGE_HYPER)) DriveCharacter.WAVEFOLD else DriveCharacter.TAPE_WARMTH,
                    resonance = when (hatArche) {
                        2 -> random.nextDouble(1.8, 3.6).toFloat()
                        else -> random.nextDouble(0.8, 1.8).toFloat()
                    },
                    noiseColorQ = random.nextDouble(0.8, 2.8).toFloat(),
                    analogDrift = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.SYNTHWAVE_80S, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) random.nextDouble(0.20, 0.45).toFloat() else random.nextDouble(0.05, 0.22).toFloat(),
                    vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.PHONK_DRIFT, KitFlavor.LOFI_CHILL, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                    articulation = if (hatArche == 0 && (targetFlavor in setOf(KitFlavor.DISCO_BOOGIE, KitFlavor.NEO_SOUL, KitFlavor.MINIMAL_MICRO) || random.nextInt(5) == 0)) VoiceArticulation.PEDAL else VoiceArticulation.STANDARD,
                    velocityTone = 0.30f,
                    velocityAttack = 0.15f,
                    seed = seed
                )
            }
            DrumVoice.OPEN_HAT -> DrumPatch(
                voice = voice,
                pitchHz = random.nextDouble(300.0, 445.0).toFloat(),
                decayMs = when (targetFlavor) {
                    KitFlavor.FOOTWORK_JUKE, KitFlavor.MINIMAL_MICRO -> random.nextDouble(115.0, 200.0).toFloat()
                    KitFlavor.UK_GARAGE, KitFlavor.NEO_SOUL, KitFlavor.REGGAETON, KitFlavor.DISCO_BOOGIE -> random.nextDouble(145.0, 260.0).toFloat()
                    KitFlavor.DNB_JUNGLE -> random.nextDouble(160.0, 290.0).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(280.0, 500.0).toFloat()
                    else -> random.nextDouble(195.0, 420.0).toFloat()
                },
                noise = random.nextDouble(0.36, 0.70).toFloat(),
                toneHz = when (targetFlavor) {
                    KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(9000.0, 12800.0).toFloat()
                    else -> random.nextDouble(12800.0, 17600.0).toFloat()
                },
                drive = when (targetFlavor) {
                    KitFlavor.PHONK_DRIFT, KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(0.20, 0.44).toFloat()
                    else -> random.nextDouble(0.08, 0.24).toFloat()
                },
                resonance = random.nextDouble(0.9, 2.6).toFloat(),
                noiseColorQ = random.nextDouble(0.8, 2.4).toFloat(),
                vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.PHONK_DRIFT, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                velocityTone = 0.32f,
                velocityAttack = 0.18f,
                seed = seed
            )
            DrumVoice.TOM -> {
                val tomArche = random.nextInt(3)
                DrumPatch(
                    voice = voice,
                    pitchHz = when (targetFlavor) {
                        KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.REGGAETON, KitFlavor.AFROBEATS -> random.nextDouble(105.0, 225.0).toFloat()
                        KitFlavor.AMAPIANO_LOG -> random.nextDouble(82.0, 155.0).toFloat()
                        KitFlavor.DISCO_BOOGIE -> random.nextDouble(120.0, 250.0).toFloat()
                        else -> random.nextDouble(72.0, 195.0).toFloat()
                    },
                    decayMs = when (targetFlavor) {
                        KitFlavor.DNB_JUNGLE, KitFlavor.TRAP_DRILL, KitFlavor.UK_GARAGE, KitFlavor.FOOTWORK_JUKE, KitFlavor.REGGAETON, KitFlavor.BREAKCORE_IDM, KitFlavor.MINIMAL_MICRO -> random.nextDouble(105.0, 195.0).toFloat()
                        KitFlavor.SYNTHWAVE_80S, KitFlavor.HOUSE_909, KitFlavor.ACID_RAVE, KitFlavor.MIAMI_BASS, KitFlavor.DUB_REGGAE, KitFlavor.BAILE_FUNK, KitFlavor.AMAPIANO_LOG, KitFlavor.DISCO_BOOGIE, KitFlavor.GABBER_HARD -> random.nextDouble(215.0, 380.0).toFloat()
                        else -> random.nextDouble(160.0, 330.0).toFloat()
                    },
                    sweep = when {
                        targetFlavor in setOf(KitFlavor.SYNTHWAVE_80S, KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS, KitFlavor.ACID_RAVE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.FOOTWORK_JUKE, KitFlavor.DISCO_BOOGIE) || tomArche == 2 -> random.nextDouble(0.46, 0.78).toFloat()
                        else -> random.nextDouble(0.22, 0.50).toFloat()
                    },
                    noise = random.nextDouble(0.01, 0.06).toFloat(),
                    toneHz = random.nextDouble(1800.0, 4800.0).toFloat(),
                    drive = if (targetFlavor in setOf(KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.RAGE_HYPER, KitFlavor.BAILE_FUNK, KitFlavor.BREAKCORE_IDM, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM)) random.nextDouble(0.24, 0.52).toFloat() else random.nextDouble(0.08, 0.26).toFloat(),
                    driveCharacter = if (tomArche == 1) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
                    pitchDecayMs = random.nextDouble(16.0, 38.0).toFloat(),
                    resonance = random.nextDouble(0.8, 2.4).toFloat(),
                    analogDrift = if (targetFlavor in setOf(KitFlavor.SYNTHWAVE_80S, KitFlavor.LOFI_CHILL, KitFlavor.NEO_SOUL, KitFlavor.AFROBEATS, KitFlavor.DISCO_BOOGIE)) random.nextDouble(0.20, 0.42).toFloat() else 0f,
                    vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.SYNTHWAVE_80S, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                    velocityTone = 0.40f,
                    velocityAttack = 0.25f,
                    seed = seed
                )
            }
            DrumVoice.COWBELL -> {
                val bellArche = random.nextInt(3)
                DrumPatch(
                    voice = voice,
                    pitchHz = when (targetFlavor) {
                        KitFlavor.PHONK_DRIFT, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.BREAKCORE_IDM, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(560.0, 900.0).toFloat()
                        KitFlavor.BAILE_FUNK, KitFlavor.REGGAETON, KitFlavor.MIAMI_BASS, KitFlavor.DISCO_BOOGIE -> random.nextDouble(520.0, 780.0).toFloat()
                        else -> random.nextDouble(460.0, 700.0).toFloat()
                    },
                    decayMs = when (bellArche) {
                        0 -> random.nextDouble(52.0, 96.0).toFloat()
                        1 -> random.nextDouble(95.0, 155.0).toFloat()
                        else -> random.nextDouble(125.0, 210.0).toFloat()
                    },
                    sweep = random.nextDouble(0.01, 0.09).toFloat(),
                    noise = random.nextDouble(0.01, 0.05).toFloat(),
                    toneHz = random.nextDouble(7200.0, 12800.0).toFloat(),
                    drive = when (targetFlavor) {
                        KitFlavor.PHONK_DRIFT, KitFlavor.RAGE_HYPER, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.BAILE_FUNK, KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(0.32, 0.68).toFloat()
                        else -> random.nextDouble(0.12, 0.36).toFloat()
                    },
                    driveCharacter = if (bellArche == 2) DriveCharacter.WAVEFOLD else DriveCharacter.TAPE_WARMTH,
                    bellRatio = when {
                        targetFlavor in setOf(KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.BREAKCORE_IDM, KitFlavor.INDUSTRIAL_EBM) || bellArche == 2 -> random.nextDouble(1.52, 1.88).toFloat()
                        bellArche == 0 -> random.nextDouble(1.36, 1.52).toFloat()
                        else -> random.nextDouble(1.44, 1.66).toFloat()
                    },
                    bellDamping = when (targetFlavor) {
                        KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.AFROBEATS, KitFlavor.MINIMAL_MICRO -> random.nextDouble(0.35, 0.78).toFloat()
                        KitFlavor.FOOTWORK_JUKE, KitFlavor.BAILE_FUNK, KitFlavor.MIAMI_BASS -> random.nextDouble(0.0, 0.28).toFloat()
                        else -> random.nextDouble(0.05, 0.58).toFloat()
                    },
                    resonance = random.nextDouble(0.8, 2.8).toFloat(),
                    velocityTone = 0.25f,
                    velocityAttack = 0.12f,
                    seed = seed
                )
            }
            DrumVoice.RIMSHOT -> {
                val rimArche = random.nextInt(3)
                DrumPatch(
                    voice = voice,
                    pitchHz = when (targetFlavor) {
                        KitFlavor.UK_GARAGE, KitFlavor.HOUSE_909, KitFlavor.TRAP_DRILL, KitFlavor.BAILE_FUNK, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE -> random.nextDouble(410.0, 585.0).toFloat()
                        KitFlavor.DUB_REGGAE -> random.nextDouble(380.0, 505.0).toFloat()
                        KitFlavor.MINIMAL_MICRO, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(460.0, 680.0).toFloat()
                        else -> random.nextDouble(325.0, 470.0).toFloat()
                    },
                    decayMs = when (targetFlavor) {
                        KitFlavor.UK_GARAGE, KitFlavor.DNB_JUNGLE, KitFlavor.NEO_SOUL, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON, KitFlavor.MINIMAL_MICRO -> random.nextDouble(28.0, 64.0).toFloat()
                        else -> random.nextDouble(44.0, 92.0).toFloat()
                    },
                    sweep = random.nextDouble(0.10, 0.34).toFloat(),
                    noise = random.nextDouble(0.10, 0.32).toFloat(),
                    toneHz = random.nextDouble(3800.0, 7400.0).toFloat(),
                    drive = when (targetFlavor) {
                        KitFlavor.PHONK_DRIFT, KitFlavor.WEST_COAST, KitFlavor.RAGE_HYPER, KitFlavor.BAILE_FUNK, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(0.22, 0.48).toFloat()
                        else -> random.nextDouble(0.08, 0.26).toFloat()
                    },
                    attackMs = random.nextDouble(0.12, 0.42).toFloat(),
                    resonance = random.nextDouble(0.8, 2.5).toFloat(),
                    vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                    articulation = when (rimArche) {
                        1 -> VoiceArticulation.SIDESTICK
                        2 -> VoiceArticulation.SLAP
                        else -> VoiceArticulation.STANDARD
                    },
                    velocityTone = 0.38f,
                    velocityAttack = 0.15f,
                    seed = seed
                )
            }
            DrumVoice.SHAKER -> {
                val shakerArche = random.nextInt(3)
                DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(6800.0, 11800.0).toFloat(),
                    decayMs = when (targetFlavor) {
                        KitFlavor.TRAP_DRILL, KitFlavor.DNB_JUNGLE, KitFlavor.UK_GARAGE, KitFlavor.FOOTWORK_JUKE, KitFlavor.MINIMAL_MICRO -> random.nextDouble(36.0, 76.0).toFloat()
                        KitFlavor.HOUSE_909, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE -> random.nextDouble(72.0, 140.0).toFloat()
                        else -> random.nextDouble(52.0, 112.0).toFloat()
                    },
                    noise = random.nextDouble(0.88, 0.99).toFloat(),
                    toneHz = when (targetFlavor) {
                        KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(8400.0, 12200.0).toFloat()
                        else -> random.nextDouble(11400.0, 16800.0).toFloat()
                    },
                    drive = random.nextDouble(0.04, 0.20).toFloat(),
                    attackMs = when {
                        targetFlavor in setOf(KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL) || shakerArche == 2 -> random.nextDouble(10.0, 24.0).toFloat()
                        shakerArche == 0 -> random.nextDouble(1.8, 5.5).toFloat()
                        else -> random.nextDouble(5.0, 12.0).toFloat()
                    },
                    resonance = random.nextDouble(0.8, 2.4).toFloat(),
                    vintageMode = if (targetFlavor in setOf(KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                    velocityTone = 0.28f,
                    velocityAttack = 0.35f,
                    seed = seed
                )
            }
            DrumVoice.CYMBAL -> {
                val cymArche = random.nextInt(3)
                DrumPatch(
                    voice = voice,
                    pitchHz = when (cymArche) {
                        0 -> random.nextDouble(3400.0, 4400.0).toFloat()
                        1 -> random.nextDouble(4300.0, 5600.0).toFloat()
                        else -> random.nextDouble(5200.0, 6800.0).toFloat()
                    },
                    decayMs = when (targetFlavor) {
                        KitFlavor.FOOTWORK_JUKE, KitFlavor.MINIMAL_MICRO -> random.nextDouble(220.0, 390.0).toFloat()
                        KitFlavor.DNB_JUNGLE, KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.DISCO_BOOGIE -> random.nextDouble(280.0, 480.0).toFloat()
                        else -> random.nextDouble(380.0, 600.0).toFloat()
                    },
                    noise = random.nextDouble(0.42, 0.78).toFloat(),
                    toneHz = when (targetFlavor) {
                        KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(8800.0, 12600.0).toFloat()
                        else -> random.nextDouble(12400.0, 17200.0).toFloat()
                    },
                    drive = when (targetFlavor) {
                        KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(0.22, 0.44).toFloat()
                        else -> random.nextDouble(0.08, 0.24).toFloat()
                    },
                    attackMs = if (cymArche == 1) random.nextDouble(1.2, 4.5).toFloat() else random.nextDouble(0.3, 0.9).toFloat(),
                    resonance = random.nextDouble(0.8, 2.5).toFloat(),
                    noiseColorQ = random.nextDouble(0.8, 2.2).toFloat(),
                    vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.PHONK_DRIFT, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                    articulation = if (cymArche == 0 && (targetFlavor in setOf(KitFlavor.DISCO_BOOGIE, KitFlavor.NEO_SOUL, KitFlavor.MINIMAL_MICRO) || random.nextInt(3) == 0)) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
                    velocityTone = 0.34f,
                    velocityAttack = 0.20f,
                    seed = seed
                )
            }
            DrumVoice.PERC -> {
                val mode = when (targetFlavor) {
                    KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT, KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB, KitFlavor.MINIMAL_MICRO -> if (random.nextBoolean()) PercMode.WOODBLOCK else PercMode.AGOGO
                    KitFlavor.BOOM_BAP, KitFlavor.REGGAETON, KitFlavor.DISCO_BOOGIE -> if (random.nextBoolean()) PercMode.CONGA else PercMode.WOODBLOCK
                    KitFlavor.LOFI_CHILL, KitFlavor.NEO_SOUL -> PercMode.CONGA
                    KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.BAILE_FUNK -> if (random.nextBoolean()) PercMode.CONGA else PercMode.AGOGO
                    KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> if (random.nextInt(3) == 0) PercMode.WOODBLOCK else PercMode.AGOGO
                    KitFlavor.ELECTRO_808, KitFlavor.DNB_JUNGLE, KitFlavor.FOOTWORK_JUKE -> PercMode.WOODBLOCK
                    KitFlavor.HOUSE_909 -> if (random.nextBoolean()) PercMode.CONGA else PercMode.AGOGO
                    else -> PercMode.entries[random.nextInt(PercMode.entries.size)]
                }
                val percArche = random.nextInt(3)
                DrumPatch(
                    voice = voice,
                    pitchHz = when (mode) {
                        PercMode.CONGA -> random.nextDouble(185.0, 345.0).toFloat()
                        PercMode.WOODBLOCK -> random.nextDouble(390.0, 820.0).toFloat()
                        PercMode.AGOGO -> random.nextDouble(540.0, 940.0).toFloat()
                    },
                    decayMs = when (mode) {
                        PercMode.CONGA -> random.nextDouble(160.0, 340.0).toFloat()
                        PercMode.WOODBLOCK -> random.nextDouble(58.0, 148.0).toFloat()
                        PercMode.AGOGO -> random.nextDouble(125.0, 260.0).toFloat()
                    },
                    sweep = random.nextDouble(0.16, 0.64).toFloat(),
                    noise = random.nextDouble(0.02, 0.12).toFloat(),
                    toneHz = random.nextDouble(2800.0, 7400.0).toFloat(),
                    drive = if (targetFlavor in setOf(KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM)) random.nextDouble(0.25, 0.56).toFloat() else random.nextDouble(0.10, 0.30).toFloat(),
                    driveCharacter = if (percArche == 2) DriveCharacter.WAVEFOLD else DriveCharacter.TAPE_WARMTH,
                    resonance = random.nextDouble(0.9, 2.8).toFloat(),
                    attackMs = random.nextDouble(0.18, 0.55).toFloat(),
                    percMode = mode,
                    articulation = when (percArche) {
                        1 -> VoiceArticulation.MUTED
                        2 -> VoiceArticulation.SLAP
                        else -> VoiceArticulation.STANDARD
                    },
                    velocityTone = 0.36f,
                    velocityAttack = 0.18f,
                    seed = seed
                )
            }
        }

        val enriched = when (voice) {
            DrumVoice.KICK -> {
                val bridge = when (targetFlavor) {
                    KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS, KitFlavor.TRAP_DRILL, KitFlavor.BOOM_BAP,
                    KitFlavor.WEST_COAST, KitFlavor.PHONK_DRIFT, KitFlavor.FOOTWORK_JUKE, KitFlavor.DISCO_BOOGIE ->
                        random.nextDouble(0.45, 0.82).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.DNB_JUNGLE,
                    KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM ->
                        random.nextDouble(0.08, 0.28).toFloat()
                    else -> random.nextDouble(0.22, 0.52).toFloat()
                }
                val fEnv = if (targetFlavor in setOf(
                        KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.RAGE_HYPER,
                        KitFlavor.SYNTHWAVE_80S, KitFlavor.DNB_JUNGLE, KitFlavor.BAILE_FUNK,
                        KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM
                    ) || random.nextInt(3) == 0
                ) random.nextDouble(10.0, 26.0).toFloat() else 0f
                val fDec = random.nextDouble(20.0, 58.0).toFloat()
                val res = if (fEnv > 0f) random.nextDouble(1.1, 2.8).toFloat() else rawPatch.resonance
                rawPatch.copy(bridgeMix = bridge, filterEnvSemi = fEnv, filterDecayMs = fDec, resonance = res)
            }
            DrumVoice.SNARE -> {
                val bridge = when (targetFlavor) {
                    KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS, KitFlavor.TRAP_DRILL, KitFlavor.FOOTWORK_JUKE ->
                        random.nextDouble(0.45, 0.72).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM ->
                        random.nextDouble(0.16, 0.36).toFloat()
                    else -> random.nextDouble(0.24, 0.55).toFloat()
                }
                val nColorQ = random.nextDouble(1.0, 3.0).toFloat()
                val fEnv = if (targetFlavor in setOf(KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER, KitFlavor.DNB_JUNGLE, KitFlavor.ACID_RAVE, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM) || random.nextInt(4) == 0) {
                    random.nextDouble(8.0, 20.0).toFloat()
                } else 0f
                rawPatch.copy(bridgeMix = bridge, noiseColorQ = nColorQ, filterEnvSemi = fEnv, filterDecayMs = random.nextDouble(28.0, 68.0).toFloat())
            }
            DrumVoice.CLAP -> rawPatch.copy(
                noiseColorQ = random.nextDouble(1.4, 3.6).toFloat(),
                filterEnvSemi = random.nextDouble(6.0, 16.0).toFloat(),
                filterDecayMs = random.nextDouble(32.0, 78.0).toFloat()
            )
            DrumVoice.TOM -> {
                val bridge = when (targetFlavor) {
                    KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS, KitFlavor.FOOTWORK_JUKE, KitFlavor.TRAP_DRILL ->
                        random.nextDouble(0.48, 0.78).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.GABBER_HARD ->
                        random.nextDouble(0.14, 0.32).toFloat()
                    else -> random.nextDouble(0.24, 0.50).toFloat()
                }
                val fEnv = if (targetFlavor in setOf(KitFlavor.SYNTHWAVE_80S, KitFlavor.HOUSE_909, KitFlavor.ELECTRO_808, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.DISCO_BOOGIE, KitFlavor.INDUSTRIAL_EBM) || random.nextInt(3) == 0) {
                    random.nextDouble(10.0, 24.0).toFloat()
                } else 0f
                rawPatch.copy(bridgeMix = bridge, filterEnvSemi = fEnv, filterDecayMs = random.nextDouble(35.0, 82.0).toFloat())
            }
            DrumVoice.PERC -> {
                val bridge = when (targetFlavor) {
                    KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS, KitFlavor.TRAP_DRILL, KitFlavor.FOOTWORK_JUKE ->
                        random.nextDouble(0.45, 0.75).toFloat()
                    else -> random.nextDouble(0.20, 0.48).toFloat()
                }
                rawPatch.copy(bridgeMix = bridge, noiseColorQ = random.nextDouble(1.0, 2.4).toFloat())
            }
            DrumVoice.SHAKER -> rawPatch.copy(
                noiseColorQ = random.nextDouble(1.3, 3.0).toFloat(),
                filterEnvSemi = if (random.nextInt(3) == 0) random.nextDouble(-10.0, 10.0).toFloat() else 0f
            )
            DrumVoice.COWBELL, DrumVoice.RIMSHOT -> rawPatch.copy(
                filterEnvSemi = if (random.nextInt(3) == 0) random.nextDouble(6.0, 16.0).toFloat() else 0f,
                filterDecayMs = random.nextDouble(25.0, 60.0).toFloat()
            )
            else -> rawPatch
        }
        return enriched.validated()
    }

    fun renderMultiVelocity(
        patch: DrumPatch,
        velocities: IntArray = intArrayOf(40, 80, 127),
        checkCancelled: () -> Unit = {}
    ): List<VelocityLayer> {
        require(velocities.isNotEmpty()) { "Velocities must not be empty" }
        val checked = vaCancellation(checkCancelled)
        checked()
        val result = velocities.copyOf().map { value ->
            val velocity = value.coerceIn(0, 127)
            val pcm = render(patch, velocity = velocity, checkCancelled = checked)
            VelocityLayer(velocity = velocity, sampleRate = SAMPLE_RATE, pcm = pcm)
        }
        checked()
        return result
    }
}
