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
        if (velocity <= 0 || patch.level == 0f) { checked(); return ShortArray(SAMPLE_RATE / 10) }
        val driftRng = FastAudioRng(patch.seed.toLong() xor 0x6A09E667F3BCC908UL.toLong())
        val metalRng = FastAudioRng(patch.seed.toLong() xor 0x243F6A8885A308D3L)
        val clapRng = FastAudioRng(patch.seed.toLong() xor 0x13198A2E03707344L)
        val noiseRng = FastAudioRng(patch.seed.toLong() xor 0x3C6EF372FE94F82BL)
        val drift = patch.analogDrift.bounded(0f, 0f, 1f).toDouble()
        val driftPitch = if (drift > 0) 1.0 + driftRng.nextDouble(-0.015, 0.015) * drift else 1.0
        val driftCutoff = if (drift > 0) 1.0 + driftRng.nextDouble(-0.02, 0.02) * drift else 1.0
        val driftDecay = if (drift > 0) 1.0 + driftRng.nextDouble(-0.02, 0.02) * drift else 1.0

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
        val oversample = if ((patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.35) || isHat || isCymbal || isCowbell) 4 else 2
        val renderRate = SAMPLE_RATE * oversample
        val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decay)
        val dt = 1.0 / renderRate
        val hpCutoff = when {
            isHat -> (patch.toneHz * 0.65f).bounded(7500f, 5500f, 12000f).toDouble()
            isCymbal -> (patch.toneHz * 0.45f).bounded(6000f, 4000f, 10000f).toDouble()
            else -> 1800.0
        }
        val highPassAlpha = 1.0 - exp(-2 * PI * hpCutoff / renderRate)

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

        val filterEnvSemi = patch.filterEnvSemi.bounded(0f, -36f, 48f).toDouble()
        val filterDecaySec = patch.filterDecayMs.bounded(45f, 4f, 600f) / 1000.0
        val filterControlStep = exp(-(dt * oversample) / filterDecaySec)
        var filterEnv = 1.0
        var lastSvfCutoff = cutoff

        // One consistent resonant filter topology throughout the control range.
        val resonantSvf = ResonantSvf(cutoff, patch.resonance.bounded(0.707f, 0.5f, 8.0f).toDouble(), renderRate)
        val bridgeMix = patch.bridgeMix.bounded(0.25f, 0f, 1f).toDouble()
        val bridgeQ = (if (patch.voice == DrumVoice.KICK) 4.5 + bridgeMix * 5.5 else 3.8 + bridgeMix * 4.2).coerceAtMost(8.0)
        // The BP returns unit center gain; Q restores impulse excitation scale, not steady-state makeup gain.
        val bridgeGainComp = bridgeQ * .45
        val twinTResonator = if (bridgeMix > 0.0 && (patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.SNARE)) {
            ResonantSvf(pitch.toDouble(), bridgeQ, renderRate)
        } else {
            null
        }
        var lastTwinTCutoff = pitch.toDouble()
        val transientPunch = patch.transientPunch.bounded(0f, -1f, 1f)
        val sustainPunch = patch.sustainPunch.bounded(0f, -1f, 1f)

        val snappy = patch.snareSnappy.bounded(0.5f, 0f, 1f).toDouble()
        val hatBpf = if (isHat) ResonantSvf((6800.0 + (pitch - 360.0) * 4.5).coerceIn(5200.0, 11500.0), 1.65, renderRate) else null
        val hatHpf = if (isHat) ResonantSvf(5800.0, 0.707, renderRate) else null
        val cymbalBpf = if (isCymbal) ResonantSvf((pitch * 1.15).coerceIn(2800.0, 14500.0), 1.45, renderRate) else null
        val cymbalHpf = if (isCymbal) ResonantSvf((pitch * 0.75).coerceIn(2000.0, 11000.0), 0.707, renderRate) else null
        // Snare wire resonance brightens as snareSnappy increases
        val snareWireBpf = if (patch.voice == DrumVoice.SNARE && noiseMix > 0f) {
            ResonantSvf((pitch * (11.5 + 4.5 * snappy)).coerceIn(1800.0, 4600.0), 1.35, renderRate)
        } else {
            null
        }
        val clapBpf = if (patch.voice == DrumVoice.CLAP && noiseMix > 0f) ResonantSvf((pitch * 3.4).coerceIn(850.0, 2200.0), 1.85, renderRate) else null
        val noiseColorQ = patch.noiseColorQ.bounded(0f, 0f, 6f).toDouble()
        val noiseColorMix = noiseColorQ / (1.0 + noiseColorQ)
        val noiseColorBpf = if (noiseColorQ > 0.0 && (noiseMix > 0f || patch.voice == DrumVoice.SHAKER))
            ResonantSvf((cutoff * .72).coerceIn(400.0, 14000.0), noiseColorQ.coerceAtLeast(.5), renderRate) else null
        val cowbellHpf = if (patch.voice == DrumVoice.COWBELL) ResonantSvf((pitch * 0.82).coerceIn(360.0, 560.0), 0.75, renderRate) else null
        val cowbellBpf = if (patch.voice == DrumVoice.COWBELL) ResonantSvf((pitch * 1.48).coerceIn(650.0, 1850.0), 1.65, renderRate) else null

        // Precomputed incremental decay multipliers (eliminates per-sample exp() calls)
        val mainDecayStep = exp(-dt / decay)
        val openHatFastStep = exp(-dt / 0.022)
        val closedHatFastStep = exp(-dt / 0.006)
        val cymbalFastStep = exp(-dt / minOf(decay * 0.25, 0.35))
        val cowbellFastStep = exp(-dt / 0.014)

        val pitchDecayStep = exp(-dt / actualPitchDecay)
        val kickFastPitchStep = exp(-dt / 0.0035)

        val noiseDecayStep = exp(-dt / noiseDecay)
        val snareWireNoiseStep = exp(-dt * 1.12 / noiseDecay)
        val openHatNoiseFastStep = exp(-dt / 0.018)
        val closedHatNoiseFastStep = exp(-dt / 0.005)
        val kickTomNoiseStep = exp(-dt / minOf(decay * 0.22, 0.022))
        val metalNoiseStep = exp(-dt / minOf(decay * 0.35, 0.032))

        val kickBodyHarmStep = exp(-dt / (decay * 0.4))
        val tomHarmStep = exp(-dt / (decay * 0.38))
        val snareHarm1Step = exp(-dt / (decay * 0.48))
        val snareHarm2Step = exp(-dt / (decay * 0.22))
        val clapToneStep = exp(-dt / 0.018)
        val rimHarm1Step = exp(-dt / (decay * 0.55))
        val rimHarm2Step = exp(-dt / (decay * 0.25))
        val percWoodStep = exp(-dt / (decay * 0.35))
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

        var noiseDecayEnv = 1.0
        var snareWireNoiseEnv = 1.0
        var openHatNoiseFastEnv = 1.0
        var closedHatNoiseFastEnv = 1.0
        var kickTomNoiseEnv = 1.0
        var metalNoiseEnv = 1.0

        var kickBodyHarmEnv = 1.0
        var tomHarmEnv = 1.0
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
        var tomPhase = 0.0
        var snarePhase = 0.0
        var snarePhase2 = 0.0
        var rimPhase1 = 0.0
        var rimPhase2 = 0.0
        var percPhase = 0.0
        var percPhase2 = 0.0
        var clickPhase = 0.0
        var shakerLowNoise = 0.0
        var shakerAlpha = 1.0 - exp(-2 * PI * pitch.coerceIn(1000f, 18000f).toDouble() / renderRate)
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

        // 808-style six-oscillator pulse cluster, normalized to the 360 Hz patch reference.
        val ratios = doubleArrayOf(245.0 / 360.0, 306.0 / 360.0, 384.0 / 360.0, 522.0 / 360.0, 638.0 / 360.0, 822.0 / 360.0)
        val hatPhases = DoubleArray(ratios.size)
        val cymbalRatios = doubleArrayOf(1.0, 1.342, 1.488, 1.821, 2.115, 2.455)
        val cymbalPhases = DoubleArray(cymbalRatios.size)
        val hatDetune = DoubleArray(ratios.size) { if (drift > 0) 1.0 + metalRng.nextDouble(-0.012, 0.012) * drift else 1.0 }
        val cymbalDetune = DoubleArray(cymbalRatios.size) { if (drift > 0) 1.0 + metalRng.nextDouble(-0.012, 0.012) * drift else 1.0 }

        // Humanized multi-clap: random palm strength + subtle timing jitter prevents metallic comb-filtering
        val spreadSec = patch.clapSpreadMs.bounded(12f, 4f, 28f) / 1000.0
        val clapStepSec = spreadSec * 0.75
        val clapBurstGain = DoubleArray(4) { if (patch.voice == DrumVoice.CLAP) 0.88 + clapRng.nextUnitDouble() * 0.24 else 1.0 }
        val clapBurstStart = DoubleArray(4) { b ->
            if (patch.voice == DrumVoice.CLAP && b > 0) {
                (b * clapStepSec + clapRng.nextDouble(-0.0016, 0.0016)).coerceAtLeast(0.0)
            } else {
                b * clapStepSec
            }
        }
        val clapBurstEnv = DoubleArray(4)
        val clapBurstStarted = BooleanArray(4)
        val clapBurstStep = exp(-dt / 0.0045)
        val clapTailStart = clapBurstStart[3]
        var clapTailEnv = 1.0
        var clapTailRiseEnv = 1.0
        val clapTailRiseStep = exp(-dt / 0.004)
        val customNoiseDecay = patch.noiseDecayMs > 0f
        val clapTailStep = if (customNoiseDecay) noiseDecayStep else mainDecayStep

        val shakerPeakT = maxOf((if (customNoiseDecay) noiseDecay else decay) * .32, .008)
        val bellTau = if (patch.articulation == VoiceArticulation.RIDE) (decay * .55).coerceIn(.10, .28) else 0.0
        val lastEvent = maxOf(if (patch.voice == DrumVoice.CLAP) clapTailStart + .004 else 0.0,
            if (patch.voice == DrumVoice.SHAKER) shakerPeakT else 0.0, attackSeconds,
            when (patch.articulation) {
                VoiceArticulation.FORWARD -> decay * .16
                VoiceArticulation.BACKWARD -> decay * .48
                else -> 0.0
            })
        val tail = PercussionRenderTail(SAMPLE_RATE,
            maxOf(decay, if (noiseMix > 0f || patch.voice == DrumVoice.SHAKER) noiseDecay else 0.0, bellTau),
            lastEvent, maximumSeconds = 8.0)
        val length = tail.maxFrames
        val pcm = ShortArray(length)
        var frames = length
        var lastShakerPitch = pitch.toDouble()
        val shakerControlStride = renderRate / 1500

        fun partialGain(frequency: Double): Double =
            ((26000.0 - frequency) / 6000.0).coerceIn(0.0, 1.0)

        var oscPitch = pitch.toDouble()
        for (i in 0 until length * oversample) {
            if (i % 1024 == 0) checked()
            val t = i * dt
            val envelope = when (patch.voice) {
                DrumVoice.OPEN_HAT -> openHatFastEnv * 0.32 + mainDecayEnv * 0.68
                DrumVoice.CLOSED_HAT -> mainDecayEnv * (0.78 + 0.22 * closedHatFastEnv)
                DrumVoice.CYMBAL -> cymbalFastEnv * 0.38 + mainDecayEnv * 0.62
                DrumVoice.COWBELL -> cowbellFastEnv * 0.42 + mainDecayEnv * 0.58
                else -> mainDecayEnv
            }

            if ((i and 7) == 0) {
                oscPitch = if (sweep <= 0f) {
                    pitch.toDouble()
                } else if (patch.voice == DrumVoice.KICK) {
                    // Musical exponential semitone sweep for analog kick drop
                    val semiDrop = sweep * (26.0 * pitchDecayEnv + 14.0 * kickFastPitchEnv)
                    (pitch * VaPitchRatio.at(semiDrop)).coerceAtMost(1800.0)
                } else {
                    // Exponential semitone sweep for acoustic membrane/percussion drop
                    val semiDrop = sweep * when (patch.voice) {
                        DrumVoice.TOM -> 18.0 * pitchDecayEnv
                        DrumVoice.SNARE -> 12.0 * pitchDecayEnv
                        DrumVoice.CLAP -> 10.0 * pitchDecayEnv
                        DrumVoice.COWBELL -> 6.0 * pitchDecayEnv
                        DrumVoice.RIMSHOT -> 8.0 * pitchDecayEnv
                        DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> 4.0 * pitchDecayEnv
                        DrumVoice.SHAKER -> 10.0 * pitchDecayEnv
                        DrumVoice.PERC -> when (patch.percMode) {
                            PercMode.WOODBLOCK -> 7.0 * pitchDecayEnv
                            PercMode.CONGA -> 14.0 * pitchDecayEnv
                            PercMode.AGOGO -> 6.0 * pitchDecayEnv
                        }
                        else -> 0.0
                    }
                    (pitch * VaPitchRatio.at(semiDrop)).coerceAtMost(16000.0)
                }
            }
            if (i % oversample == 0) {
                if (filterEnvSemi != 0.0) {
                    val fMult = VaPitchRatio.at(filterEnvSemi * filterEnv)
                    filterEnv *= filterControlStep
                    val targetCut = (cutoff * fMult).coerceIn(120.0, 18000.0)
                    if (abs(targetCut - lastSvfCutoff) > 4.0) {
                        resonantSvf.setCutoff(targetCut)
                        lastSvfCutoff = targetCut
                    }
                }
                if (twinTResonator != null) {
                    val targetBridgeCutoff = oscPitch.coerceIn(28.0, 1200.0)
                    if (abs(targetBridgeCutoff - lastTwinTCutoff) > .5) {
                        twinTResonator.setCutoff(targetBridgeCutoff)
                        lastTwinTCutoff = targetBridgeCutoff
                    }
                }

            }
            if (patch.voice == DrumVoice.SHAKER && (i and (shakerControlStride - 1)) == 0 && abs(oscPitch - lastShakerPitch) > 4.0) {
                shakerAlpha = 1.0 - exp(-2 * PI * oscPitch.coerceIn(1000.0, 18000.0) / renderRate)
                lastShakerPitch = oscPitch
            }
            val dPhase = TWO_PI * oscPitch / renderRate
            phase = (phase + dPhase).let { if (it >= TWO_PI) it % TWO_PI else it }
            val white = noiseRng.nextSignedDouble()
            lowNoise += highPassAlpha * (white - lowNoise)
            val highNoise = white - lowNoise

            val tonal = when (patch.voice) {
                DrumVoice.KICK -> {
                    val kickClick = if (patch.clickType != Sub808Click.NONE && clickLevel > 0.0 && t < 0.005) {
                        when (patch.clickType) {
                            Sub808Click.NONE -> 0.0
                            Sub808Click.ANALOG_TICK -> if (t < 0.002) {
                                val win = 0.5 * (1.0 + cos(PI * t / 0.002))
                                win * sin(TWO_PI * 3400.0 * t) * clickLevel * 0.8
                            } else 0.0
                            Sub808Click.TOP_KICK -> if (t < 0.004) {
                                val fPop = 120.0 + 750.0 * kickFastPitchEnv
                                clickPhase = (clickPhase + TWO_PI * fPop / renderRate).let { if (it >= TWO_PI) it % TWO_PI else it }
                                val win = 0.5 * (1.0 + cos(PI * t / 0.004))
                                sin(clickPhase) * win * clickLevel * 0.9
                            } else 0.0
                            Sub808Click.WOOD_THUD -> if (t < 0.004) {
                                val win = 0.5 * (1.0 + cos(PI * t / 0.004))
                                (sin(TWO_PI * 1350.0 * t) + 0.35 * sin(TWO_PI * 2700.0 * t)) * woodThudEnv * win * clickLevel * 0.75
                            } else 0.0
                        }
                    } else 0.0
                    val bodyHarm = 0.08 * SynthAudioCommon.fastSinRad(2.0 * phase) * kickBodyHarmEnv
                    val sweptBody = (SynthAudioCommon.fastSinRad(phase) + bodyHarm) * 0.95
                    val bodyOut = if (twinTResonator != null) {
                        val noiseExciter = if (t < 0.006) (1.0 - t / 0.006) * highNoise * 0.03 else 0.0
                        val trigger = (if (t < 0.002) sin(PI * t / 0.002) * 1.4 else 0.0) + noiseExciter
                        val bridgeBody = twinTResonator.processBandPass(trigger) * bridgeGainComp
                        sweptBody * (1.0 - bridgeMix * 0.35) + bridgeBody * (bridgeMix * 0.75)
                    } else sweptBody
                    bodyOut + kickClick
                }
                DrumVoice.TOM -> {
                    tomPhase = (tomPhase + dPhase * 1.58).let { if (it >= TWO_PI) it % TWO_PI else it }
                    0.82 * SynthAudioCommon.fastSinRad(phase) + 0.24 * SynthAudioCommon.fastSinRad(tomPhase) * tomHarmEnv
                }
                DrumVoice.SNARE -> {
                    snarePhase = (snarePhase + dPhase * 1.52).let { if (it >= TWO_PI) it % TWO_PI else it }
                    snarePhase2 = (snarePhase2 + dPhase * 2.14).let { if (it >= TWO_PI) it % TWO_PI else it }
                    val stickSnap = if (t < 0.0025) {
                        val win = 0.5 * (1.0 + cos(PI * t / 0.0025))
                        sin(TWO_PI * 2400.0 * t) * win * 0.25
                    } else 0.0
                    val modalShell = 0.72 * SynthAudioCommon.fastSinRad(phase) + 0.36 * SynthAudioCommon.fastSinRad(snarePhase) * snareHarm1Env +
                        0.16 * SynthAudioCommon.fastSinRad(snarePhase2) * snareHarm2Env
                    val bridgeShell = if (twinTResonator != null) {
                        val noiseExciter = if (t < 0.006) (1.0 - t / 0.006) * white * 0.04 else 0.0
                        val trigger = (if (t < 0.0018) sin(PI * t / 0.0018) * 1.35 else 0.0) + noiseExciter
                        val twin = twinTResonator.processBandPass(trigger) * bridgeGainComp
                        modalShell * (1.0 - bridgeMix * 0.35) + twin * (bridgeMix * 0.70)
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
                    // 808-inspired intermodulation between the two tunable bell banks.
                    val interMod = bell0 * bell1 * (0.28 * cowbellFastEnv + 0.08)
                    val rawBell = (bell0 * 0.54 + bell1 * 0.50 + interMod) * 0.85
                    val hpBell = cowbellHpf?.processHighPass(rawBell) ?: rawBell
                    hpBell * 0.58 + (cowbellBpf?.processBandPass(hpBell) ?: hpBell) * 0.72
                }
                DrumVoice.CLAP -> sin(phase) * 0.35 * clapToneEnv
                DrumVoice.RIMSHOT -> {
                    rimPhase1 = (rimPhase1 + dPhase * 1.84).let { if (it >= TWO_PI) it % TWO_PI else it }
                    rimPhase2 = (rimPhase2 + dPhase * 3.85).let { if (it >= TWO_PI) it % TWO_PI else it }
                    val stickClick = if (t < 0.0035) {
                        val win = 0.5 * (1.0 + cos(PI * t / 0.0035))
                        sin(TWO_PI * 3800.0 * t) * win * 0.55
                    } else 0.0
                    sin(phase) * 0.58 + sin(rimPhase1) * 0.34 * rimHarm1Env +
                        sin(rimPhase2) * 0.22 * rimHarm2Env + stickClick
                }
                DrumVoice.SHAKER -> 0.0
                DrumVoice.CYMBAL -> {
                    var cymbalMetal = 0.0
                    var prevPulse = 0.0
                    for (idx in cymbalRatios.indices) {
                        val r = cymbalRatios[idx]
                        val freq = oscPitch * r * cymbalDetune[idx]
                        val inc = (freq / renderRate).coerceAtMost(0.45)
                        val cp = (cymbalPhases[idx] + inc).let { if (it >= 1.0) it - floor(it) else it }
                        cymbalPhases[idx] = cp
                        val duty = 0.36
                        val pulse = vaPulse(cp, inc, duty) * .72
                        val ring = if (idx > 0) pulse * prevPulse * 0.38 else 0.0
                        cymbalMetal += (pulse * 0.8 + ring) * partialGain(freq)
                        prevPulse = pulse
                    }
                    cymbalMetal /= cymbalRatios.size
                    val bandpassed = cymbalBpf?.processBandPass(cymbalMetal) ?: cymbalMetal
                    (cymbalHpf?.processHighPass(bandpassed + cymbalMetal * 0.35) ?: bandpassed) * 2.8 * (1.0 + 0.06 * sin(TWO_PI * 6.3 * t))
                }
                DrumVoice.PERC -> {
                    when (patch.percMode) {
                        PercMode.WOODBLOCK -> {
                            percPhase = (percPhase + dPhase * 2.32).let { if (it >= TWO_PI) it % TWO_PI else it }
                            val woodClick = if (t < 0.0035) {
                                val win = 0.5 * (1.0 + cos(PI * t / 0.0035))
                                sin(TWO_PI * 3100.0 * t) * win * 0.45
                            } else 0.0
                            sin(phase) * 0.78 + sin(percPhase) * 0.32 * percWoodEnv + woodClick
                        }
                        PercMode.CONGA -> {
                            percPhase = (percPhase + dPhase * 1.59).let { if (it >= TWO_PI) it % TWO_PI else it }
                            percPhase2 = (percPhase2 + dPhase * 2.14).let { if (it >= TWO_PI) it % TWO_PI else it }
                            val slap = if (t < 0.006) (1.0 - t / 0.006) * highNoise * 0.38 else 0.0
                            sin(phase) * 0.76 + sin(percPhase) * 0.28 * percConga1Env +
                                sin(percPhase2) * 0.16 * percConga2Env + slap
                        }
                        PercMode.AGOGO -> {
                            percPhase = (percPhase + dPhase * 2.52).let { if (it >= TWO_PI) it % TWO_PI else it }
                            percPhase2 = (percPhase2 + dPhase * 4.65).let { if (it >= TWO_PI) it % TWO_PI else it }
                            val ping = if (t < 0.003) {
                                val win = 0.5 * (1.0 + cos(PI * t / 0.003))
                                sin(TWO_PI * 4400.0 * t) * win * 0.35
                            } else 0.0
                            sin(phase) * 0.62 + sin(percPhase) * 0.34 * percAgogo1Env +
                                sin(percPhase2) * 0.18 * percAgogo2Env + ping
                        }
                    }
                }
                else -> {
                    // PolyBLEP asymmetric Schmitt-trigger pulse cluster + ring intermodulation
                    var metal = 0.0
                    var prevSq = 0.0
                    for (idx in ratios.indices) {
                        val ratio = ratios[idx]
                        val baseF = oscPitch * ratio * hatDetune[idx]
                        val inc = (baseF / renderRate).coerceAtMost(0.45)
                        val hp = (hatPhases[idx] + inc).let { if (it >= 1.0) it - floor(it) else it }
                        hatPhases[idx] = hp
                        val duty = 0.42
                        val sq = vaPulse(hp, inc, duty) * .72
                        val ring = if (idx > 0) sq * prevSq * 0.42 else 0.0
                        metal += (sq * 0.85 + ring) * partialGain(baseF)
                        prevSq = sq
                    }
                    metal /= ratios.size
                    val hpMetal = hatHpf?.processHighPass(metal) ?: metal
                    val bandpassed = hatBpf?.processBandPass(hpMetal) ?: hpMetal
                    val openShimmer = if (patch.voice == DrumVoice.OPEN_HAT) (1.0 + 0.14 * sin(TWO_PI * 7.2 * t)) else 1.0
                    (bandpassed * 0.72 + hpMetal * 0.58) * 2.5 * openShimmer
                }
            }

            val noiseEnvelope = when (patch.voice) {
                DrumVoice.CLAP -> {
                    var bursts = 0.0
                    for (burst in 0..3) {
                        if (t >= clapBurstStart[burst]) {
                            if (!clapBurstStarted[burst]) { clapBurstStarted[burst] = true; clapBurstEnv[burst] = 1.0 }
                            bursts += clapBurstEnv[burst] * 0.72 * clapBurstGain[burst]
                            clapBurstEnv[burst] *= clapBurstStep
                        }
                    }
                    val tail = if (t >= clapTailStart) {
                        val bloom = 1.0 - clapTailRiseEnv
                        val v = 0.52 * clapTailEnv * bloom
                        clapTailEnv *= clapTailStep
                        clapTailRiseEnv *= clapTailRiseStep
                        v
                    } else 0.0
                    minOf(bursts + tail, 1.15)
                }
                DrumVoice.SHAKER -> {
                    val x = t / shakerPeakT
                    val base = if (x > 0.0) x.pow(1.35) * exp(1.35 * (1.0 - x)) else 0.0
                    val grain = 1.0 + 0.18 * sin(TWO_PI * 145.0 * t) * cos(TWO_PI * 83.0 * t)
                    (base * grain).coerceIn(0.0, 1.0)
                }
                DrumVoice.OPEN_HAT -> openHatNoiseFastEnv * 0.32 + noiseDecayEnv * 0.68
                DrumVoice.CLOSED_HAT -> noiseDecayEnv * (0.8 + 0.2 * closedHatNoiseFastEnv)
                DrumVoice.KICK, DrumVoice.TOM ->
                    if (customNoiseDecay) noiseDecayEnv else kickTomNoiseEnv
                DrumVoice.COWBELL, DrumVoice.RIMSHOT, DrumVoice.PERC ->
                    if (customNoiseDecay) noiseDecayEnv else metalNoiseEnv
                else -> noiseDecayEnv
            }

            val baseNoise = if (hat || patch.voice == DrumVoice.SNARE || patch.voice == DrumVoice.CLAP) highNoise else white
            val noiseSource = if (noiseColorBpf != null) baseNoise * (1.0 - noiseColorMix) + noiseColorBpf.processBandPass(baseNoise) * noiseColorMix else baseNoise
            val signal = when {
                patch.voice == DrumVoice.SNARE -> {
                    val shell = tonal * (0.85 - snappy * 0.22) * envelope
                    val wireMid = snareWireBpf?.processBandPass(noiseSource) ?: noiseSource
                    val wireMod = (1.0 - 0.38 * kickFastPitchEnv) * (1.0 + 0.24 * sin(phase))
                    val wireSource = (wireMid * 0.48 + noiseSource * 0.62) * wireMod
                    val wEnv = snareWireNoiseEnv
                    shell + wireSource * noiseMix * wEnv * (0.42 + snappy * 0.72)
                }
                patch.voice == DrumVoice.CLAP -> {
                    val palm = clapBpf?.processBandPass(noiseSource) ?: noiseSource
                    val clapNoise = (palm * 0.68 + noiseSource * 0.48) * 1.9
                    tonal * (1.0 - noiseMix * 0.8) * envelope + clapNoise * noiseMix * noiseEnvelope
                }
                patch.voice == DrumVoice.SHAKER -> {
                    shakerLowNoise += shakerAlpha * (noiseSource - shakerLowNoise)
                    val bright = noiseSource - shakerLowNoise
                    (noiseSource * (1 - noiseMix) * 0.75 + bright * (0.25 + 0.85 * noiseMix)) * noiseEnvelope * 1.5
                }
                patch.voice == DrumVoice.CYMBAL ->
                    tonal * (1.0 - noiseMix * 0.55) * envelope + noiseSource * (noiseMix * .90) * noiseEnvelope
                isHat ->
                    tonal * (1.0 - noiseMix * 0.45) * envelope + noiseSource * (noiseMix * .95) * noiseEnvelope
                else -> tonal * (1 - noiseMix) * envelope + noiseSource * noiseMix * noiseEnvelope
            }

            // Filter stage: Resonant SVF
            val filterOutput = resonantSvf.process(signal)

            val frame = i / oversample
            val attack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * (t / attackSeconds))) else 1.0
            val release = tail.fade(frame)
            val punch = SynthAudioCommon.transientMultiplier(t, transientPunch, 0.015, sustainPunch)
            if (postChain.step(i, voiceRefinement.process(filterOutput, t, oscPitch), attack * release * level * velGain * punch)) {
                val limited = postChain.outputSample
                pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                if (tail.shouldStop(frame, pcm[frame])) { frames = frame + 1; break }
            }

            // Advance only this voice's active envelope state.
            mainDecayEnv *= mainDecayStep
            if (sweep > 0f) pitchDecayEnv *= pitchDecayStep
            if (patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.SNARE) kickFastPitchEnv *= kickFastPitchStep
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
                    tomHarmEnv *= tomHarmStep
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
        val result = tail.finish(pcm, frames)
        checked()
        return result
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
                else -> DrumPatch(
                    voice = voice,
                    pitchHz = random.nextDouble(48.0, 62.0).toFloat(),
                    decayMs = random.nextDouble(180.0, 320.0).toFloat(),
                    sweep = random.nextDouble(0.70, 0.88).toFloat(),
                    noise = random.nextDouble(0.01, 0.05).toFloat(),
                    toneHz = random.nextDouble(1800.0, 3500.0).toFloat(),
                    drive = random.nextDouble(0.15, 0.35).toFloat(),
                    attackMs = random.nextDouble(0.5, 1.5).toFloat(),
                    pitchDecayMs = random.nextDouble(18.0, 30.0).toFloat(),
                    clickType = if (random.nextBoolean()) Sub808Click.TOP_KICK else Sub808Click.NONE,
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
            DrumVoice.CLAP -> DrumPatch(
                voice = voice,
                pitchHz = random.nextDouble(280.0, 420.0).toFloat(),
                decayMs = when (targetFlavor) {
                    KitFlavor.NEO_SOUL, KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS -> random.nextDouble(58.0, 98.0).toFloat()
                    KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM -> random.nextDouble(62.0, 112.0).toFloat()
                    KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK -> random.nextDouble(75.0, 128.0).toFloat()
                    KitFlavor.TRAP_DRILL, KitFlavor.DNB_JUNGLE, KitFlavor.RAGE_HYPER -> random.nextDouble(85.0, 145.0).toFloat()
                    KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON -> random.nextDouble(92.0, 155.0).toFloat()
                    KitFlavor.SYNTHWAVE_80S, KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.MIAMI_BASS -> random.nextDouble(160.0, 250.0).toFloat()
                    else -> random.nextDouble(115.0, 210.0).toFloat()
                },
                noise = random.nextDouble(0.88, 0.98).toFloat(),
                toneHz = when (targetFlavor) {
                    KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE -> random.nextDouble(4400.0, 7200.0).toFloat()
                    KitFlavor.NEO_SOUL, KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS, KitFlavor.DANCEHALL_90S -> random.nextDouble(5400.0, 8600.0).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.ACID_RAVE, KitFlavor.TRAP_DRILL, KitFlavor.DNB_JUNGLE, KitFlavor.RAGE_HYPER, KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM, KitFlavor.MIAMI_BASS -> random.nextDouble(7500.0, 12500.0).toFloat()
                    else -> random.nextDouble(5500.0, 9500.0).toFloat()
                },
                drive = when (targetFlavor) {
                    KitFlavor.RAGE_HYPER, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.BREAKCORE_IDM -> random.nextDouble(0.32, 0.58).toFloat()
                    KitFlavor.PHONK_DRIFT, KitFlavor.TRAP_DRILL, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.FOOTWORK_JUKE, KitFlavor.MIAMI_BASS -> random.nextDouble(0.22, 0.45).toFloat()
                    else -> random.nextDouble(0.08, 0.25).toFloat()
                },
                driveCharacter = if (targetFlavor in setOf(KitFlavor.RAGE_HYPER, KitFlavor.BREAKCORE_IDM)) DriveCharacter.WAVEFOLD else DriveCharacter.TAPE_WARMTH,
                clapSpreadMs = when (targetFlavor) {
                    KitFlavor.NEO_SOUL, KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS -> random.nextDouble(5.0, 10.0).toFloat()
                    KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT, KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM -> random.nextDouble(6.0, 13.0).toFloat()
                    KitFlavor.BOOM_BAP, KitFlavor.WEST_COAST, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON -> random.nextDouble(9.0, 17.0).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.SYNTHWAVE_80S, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.MIAMI_BASS -> random.nextDouble(15.0, 26.0).toFloat()
                    else -> random.nextDouble(12.0, 24.0).toFloat()
                },
                analogDrift = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.SYNTHWAVE_80S, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL)) random.nextDouble(0.18, 0.40).toFloat() else random.nextDouble(0.04, 0.14).toFloat(),
                vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.PHONK_DRIFT, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                velocityTone = 0.35f,
                velocityAttack = 0.20f,
                seed = seed
            )
            DrumVoice.CLOSED_HAT -> DrumPatch(
                voice = voice,
                pitchHz = when (targetFlavor) {
                    KitFlavor.ELECTRO_808, KitFlavor.TRAP_DRILL, KitFlavor.UK_GARAGE, KitFlavor.RAGE_HYPER, KitFlavor.FOOTWORK_JUKE, KitFlavor.BAILE_FUNK -> random.nextDouble(360.0, 495.0).toFloat()
                    else -> random.nextDouble(310.0, 440.0).toFloat()
                },
                decayMs = when (targetFlavor) {
                    KitFlavor.FOOTWORK_JUKE -> random.nextDouble(13.0, 22.0).toFloat()
                    KitFlavor.TRAP_DRILL, KitFlavor.DNB_JUNGLE, KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON -> random.nextDouble(16.0, 29.0).toFloat()
                    KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(23.0, 42.0).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB -> random.nextDouble(28.0, 52.0).toFloat()
                    else -> random.nextDouble(22.0, 48.0).toFloat()
                },
                noise = when (targetFlavor) {
                    KitFlavor.LOFI_CHILL, KitFlavor.NEO_SOUL -> random.nextDouble(0.35, 0.55).toFloat()
                    else -> random.nextDouble(0.24, 0.42).toFloat()
                },
                toneHz = when (targetFlavor) {
                    KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(8800.0, 12500.0).toFloat()
                    KitFlavor.PHONK_DRIFT, KitFlavor.SYNTHWAVE_80S -> random.nextDouble(10800.0, 14600.0).toFloat()
                    KitFlavor.RAGE_HYPER -> random.nextDouble(15000.0, 18000.0).toFloat()
                    else -> random.nextDouble(13800.0, 17800.0).toFloat()
                },
                drive = when (targetFlavor) {
                    KitFlavor.PHONK_DRIFT, KitFlavor.RAGE_HYPER, KitFlavor.TECHNO_CLUB -> random.nextDouble(0.20, 0.45).toFloat()
                    else -> random.nextDouble(0.05, 0.22).toFloat()
                },
                analogDrift = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.SYNTHWAVE_80S, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL)) random.nextDouble(0.20, 0.45).toFloat() else random.nextDouble(0.05, 0.20).toFloat(),
                vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.PHONK_DRIFT, KitFlavor.LOFI_CHILL, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                velocityTone = 0.30f,
                velocityAttack = 0.15f,
                seed = seed
            )
            DrumVoice.OPEN_HAT -> DrumPatch(
                voice = voice,
                pitchHz = random.nextDouble(320.0, 420.0).toFloat(),
                decayMs = when (targetFlavor) {
                    KitFlavor.FOOTWORK_JUKE -> random.nextDouble(130.0, 210.0).toFloat()
                    KitFlavor.UK_GARAGE, KitFlavor.NEO_SOUL, KitFlavor.REGGAETON -> random.nextDouble(145.0, 245.0).toFloat()
                    KitFlavor.DNB_JUNGLE -> random.nextDouble(160.0, 280.0).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB -> random.nextDouble(280.0, 480.0).toFloat()
                    else -> random.nextDouble(200.0, 400.0).toFloat()
                },
                noise = random.nextDouble(0.40, 0.65).toFloat(),
                toneHz = when (targetFlavor) {
                    KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(9200.0, 12800.0).toFloat()
                    else -> random.nextDouble(13500.0, 17500.0).toFloat()
                },
                drive = when (targetFlavor) {
                    KitFlavor.PHONK_DRIFT, KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER -> random.nextDouble(0.18, 0.38).toFloat()
                    else -> random.nextDouble(0.08, 0.22).toFloat()
                },
                vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.PHONK_DRIFT, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                velocityTone = 0.32f,
                velocityAttack = 0.18f,
                seed = seed
            )
            DrumVoice.TOM -> DrumPatch(
                voice = voice,
                pitchHz = when (targetFlavor) {
                    KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.REGGAETON, KitFlavor.AFROBEATS -> random.nextDouble(105.0, 215.0).toFloat()
                    KitFlavor.AMAPIANO_LOG -> random.nextDouble(82.0, 155.0).toFloat()
                    else -> random.nextDouble(75.0, 185.0).toFloat()
                },
                decayMs = when (targetFlavor) {
                    KitFlavor.DNB_JUNGLE, KitFlavor.TRAP_DRILL, KitFlavor.UK_GARAGE, KitFlavor.FOOTWORK_JUKE, KitFlavor.REGGAETON, KitFlavor.BREAKCORE_IDM -> random.nextDouble(115.0, 195.0).toFloat()
                    KitFlavor.SYNTHWAVE_80S, KitFlavor.HOUSE_909, KitFlavor.ACID_RAVE, KitFlavor.MIAMI_BASS, KitFlavor.DUB_REGGAE, KitFlavor.BAILE_FUNK, KitFlavor.AMAPIANO_LOG -> random.nextDouble(215.0, 355.0).toFloat()
                    else -> random.nextDouble(160.0, 320.0).toFloat()
                },
                sweep = when (targetFlavor) {
                    KitFlavor.SYNTHWAVE_80S, KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS, KitFlavor.ACID_RAVE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.FOOTWORK_JUKE -> random.nextDouble(0.45, 0.72).toFloat()
                    else -> random.nextDouble(0.26, 0.50).toFloat()
                },
                noise = random.nextDouble(0.01, 0.05).toFloat(),
                toneHz = random.nextDouble(2000.0, 4500.0).toFloat(),
                drive = if (targetFlavor in setOf(KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.RAGE_HYPER, KitFlavor.BAILE_FUNK, KitFlavor.BREAKCORE_IDM)) random.nextDouble(0.22, 0.45).toFloat() else random.nextDouble(0.08, 0.25).toFloat(),
                pitchDecayMs = random.nextDouble(18.0, 35.0).toFloat(),
                analogDrift = if (targetFlavor in setOf(KitFlavor.SYNTHWAVE_80S, KitFlavor.LOFI_CHILL, KitFlavor.NEO_SOUL, KitFlavor.AFROBEATS)) random.nextDouble(0.20, 0.40).toFloat() else 0f,
                vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.SYNTHWAVE_80S, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                velocityTone = 0.40f,
                velocityAttack = 0.25f,
                seed = seed
            )
            DrumVoice.COWBELL -> DrumPatch(
                voice = voice,
                pitchHz = when (targetFlavor) {
                    KitFlavor.PHONK_DRIFT, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.BREAKCORE_IDM -> random.nextDouble(580.0, 860.0).toFloat()
                    KitFlavor.BAILE_FUNK, KitFlavor.REGGAETON, KitFlavor.MIAMI_BASS -> random.nextDouble(540.0, 760.0).toFloat()
                    else -> random.nextDouble(480.0, 680.0).toFloat()
                },
                decayMs = random.nextDouble(65.0, 140.0).toFloat(),
                sweep = random.nextDouble(0.01, 0.08).toFloat(),
                noise = random.nextDouble(0.01, 0.04).toFloat(),
                toneHz = random.nextDouble(7500.0, 12000.0).toFloat(),
                drive = when (targetFlavor) {
                    KitFlavor.PHONK_DRIFT, KitFlavor.RAGE_HYPER, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.BAILE_FUNK, KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM -> random.nextDouble(0.32, 0.65).toFloat()
                    else -> random.nextDouble(0.12, 0.35).toFloat()
                },
                bellRatio = when (targetFlavor) {
                    KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.BREAKCORE_IDM -> random.nextDouble(1.54, 1.78).toFloat()
                    else -> random.nextDouble(1.42, 1.62).toFloat()
                },
                bellDamping = when (targetFlavor) {
                    KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.AFROBEATS -> random.nextDouble(0.35, 0.75).toFloat()
                    KitFlavor.FOOTWORK_JUKE, KitFlavor.BAILE_FUNK, KitFlavor.MIAMI_BASS -> random.nextDouble(0.0, 0.28).toFloat()
                    else -> random.nextDouble(0.0, 0.55).toFloat()
                },
                velocityTone = 0.25f,
                velocityAttack = 0.12f,
                seed = seed
            )
            DrumVoice.RIMSHOT -> DrumPatch(
                voice = voice,
                pitchHz = when (targetFlavor) {
                    KitFlavor.UK_GARAGE, KitFlavor.HOUSE_909, KitFlavor.TRAP_DRILL, KitFlavor.BAILE_FUNK, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON, KitFlavor.NEO_SOUL -> random.nextDouble(420.0, 560.0).toFloat()
                    KitFlavor.DUB_REGGAE -> random.nextDouble(390.0, 490.0).toFloat()
                    else -> random.nextDouble(330.0, 450.0).toFloat()
                },
                decayMs = when (targetFlavor) {
                    KitFlavor.UK_GARAGE, KitFlavor.DNB_JUNGLE, KitFlavor.NEO_SOUL, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON -> random.nextDouble(35.0, 65.0).toFloat()
                    else -> random.nextDouble(48.0, 88.0).toFloat()
                },
                sweep = random.nextDouble(0.10, 0.30).toFloat(),
                noise = random.nextDouble(0.12, 0.30).toFloat(),
                toneHz = random.nextDouble(4200.0, 6800.0).toFloat(),
                drive = when (targetFlavor) {
                    KitFlavor.PHONK_DRIFT, KitFlavor.WEST_COAST, KitFlavor.RAGE_HYPER, KitFlavor.BAILE_FUNK -> random.nextDouble(0.20, 0.42).toFloat()
                    else -> random.nextDouble(0.08, 0.24).toFloat()
                },
                attackMs = random.nextDouble(0.15, 0.40).toFloat(),
                vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                velocityTone = 0.38f,
                velocityAttack = 0.15f,
                seed = seed
            )
            DrumVoice.SHAKER -> DrumPatch(
                voice = voice,
                pitchHz = random.nextDouble(7500.0, 11000.0).toFloat(),
                decayMs = when (targetFlavor) {
                    KitFlavor.TRAP_DRILL, KitFlavor.DNB_JUNGLE, KitFlavor.UK_GARAGE, KitFlavor.FOOTWORK_JUKE -> random.nextDouble(42.0, 76.0).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.NEO_SOUL -> random.nextDouble(75.0, 132.0).toFloat()
                    else -> random.nextDouble(58.0, 105.0).toFloat()
                },
                noise = random.nextDouble(0.92, 0.99).toFloat(),
                toneHz = when (targetFlavor) {
                    KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(8800.0, 12000.0).toFloat()
                    else -> random.nextDouble(12000.0, 16200.0).toFloat()
                },
                drive = random.nextDouble(0.04, 0.15).toFloat(),
                attackMs = when (targetFlavor) {
                    KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(10.0, 22.0).toFloat()
                    else -> random.nextDouble(4.0, 12.0).toFloat()
                },
                vintageMode = if (targetFlavor in setOf(KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                velocityTone = 0.28f,
                velocityAttack = 0.35f,
                seed = seed
            )
            DrumVoice.CYMBAL -> DrumPatch(
                voice = voice,
                pitchHz = random.nextDouble(3800.0, 5200.0).toFloat(),
                decayMs = when (targetFlavor) {
                    KitFlavor.FOOTWORK_JUKE -> random.nextDouble(240.0, 390.0).toFloat()
                    KitFlavor.DNB_JUNGLE, KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB -> random.nextDouble(280.0, 450.0).toFloat()
                    else -> random.nextDouble(400.0, 600.0).toFloat()
                },
                noise = random.nextDouble(0.45, 0.75).toFloat(),
                toneHz = when (targetFlavor) {
                    KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(9200.0, 12500.0).toFloat()
                    else -> random.nextDouble(12800.0, 16800.0).toFloat()
                },
                drive = when (targetFlavor) {
                    KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER -> random.nextDouble(0.20, 0.38).toFloat()
                    else -> random.nextDouble(0.10, 0.22).toFloat()
                },
                attackMs = random.nextDouble(0.3, 0.8).toFloat(),
                vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.PHONK_DRIFT, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
                velocityTone = 0.34f,
                velocityAttack = 0.20f,
                seed = seed
            )
            DrumVoice.PERC -> {
                val mode = when (targetFlavor) {
                    KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT, KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB -> if (random.nextBoolean()) PercMode.WOODBLOCK else PercMode.AGOGO
                    KitFlavor.BOOM_BAP, KitFlavor.REGGAETON -> if (random.nextBoolean()) PercMode.CONGA else PercMode.WOODBLOCK
                    KitFlavor.LOFI_CHILL, KitFlavor.NEO_SOUL -> PercMode.CONGA
                    KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.BAILE_FUNK -> if (random.nextBoolean()) PercMode.CONGA else PercMode.AGOGO
                    KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER -> PercMode.AGOGO
                    KitFlavor.ELECTRO_808, KitFlavor.DNB_JUNGLE, KitFlavor.FOOTWORK_JUKE -> PercMode.WOODBLOCK
                    KitFlavor.HOUSE_909 -> if (random.nextBoolean()) PercMode.CONGA else PercMode.AGOGO
                    else -> PercMode.entries[random.nextInt(PercMode.entries.size)]
                }
                DrumPatch(
                    voice = voice,
                    pitchHz = when (mode) {
                        PercMode.CONGA -> random.nextDouble(200.0, 320.0).toFloat()
                        PercMode.WOODBLOCK -> random.nextDouble(420.0, 780.0).toFloat()
                        PercMode.AGOGO -> random.nextDouble(580.0, 880.0).toFloat()
                    },
                    decayMs = when (mode) {
                        PercMode.CONGA -> random.nextDouble(180.0, 320.0).toFloat()
                        PercMode.WOODBLOCK -> random.nextDouble(70.0, 140.0).toFloat()
                        PercMode.AGOGO -> random.nextDouble(140.0, 240.0).toFloat()
                    },
                    sweep = random.nextDouble(0.20, 0.58).toFloat(),
                    noise = random.nextDouble(0.02, 0.10).toFloat(),
                    toneHz = random.nextDouble(3200.0, 6800.0).toFloat(),
                    drive = if (targetFlavor in setOf(KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER)) random.nextDouble(0.25, 0.50).toFloat() else random.nextDouble(0.12, 0.28).toFloat(),
                    attackMs = random.nextDouble(0.2, 0.5).toFloat(),
                    percMode = mode,
                    velocityTone = 0.36f,
                    velocityAttack = 0.18f,
                    seed = seed
                )
            }
        }

        val enriched = when (voice) {
            DrumVoice.KICK -> {
                val bridge = when (targetFlavor) {
                    KitFlavor.ELECTRO_808, KitFlavor.TRAP_DRILL, KitFlavor.BOOM_BAP,
                    KitFlavor.WEST_COAST, KitFlavor.PHONK_DRIFT, KitFlavor.FOOTWORK_JUKE ->
                        random.nextDouble(0.45, 0.78).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.DNB_JUNGLE, KitFlavor.RAGE_HYPER ->
                        random.nextDouble(0.08, 0.22).toFloat()
                    else -> random.nextDouble(0.22, 0.45).toFloat()
                }
                val fEnv = if (targetFlavor in setOf(
                        KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.RAGE_HYPER,
                        KitFlavor.SYNTHWAVE_80S, KitFlavor.DNB_JUNGLE, KitFlavor.BAILE_FUNK
                    )
                ) random.nextDouble(10.0, 24.0).toFloat() else 0f
                val fDec = random.nextDouble(22.0, 55.0).toFloat()
                rawPatch.copy(bridgeMix = bridge, filterEnvSemi = fEnv, filterDecayMs = fDec)
            }
            DrumVoice.SNARE -> {
                val bridge = random.nextDouble(0.22, 0.52).toFloat()
                val nColorQ = random.nextDouble(1.1, 2.6).toFloat()
                val fEnv = if (targetFlavor in setOf(KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER, KitFlavor.DNB_JUNGLE)) {
                    random.nextDouble(8.0, 18.0).toFloat()
                } else 0f
                rawPatch.copy(bridgeMix = bridge, noiseColorQ = nColorQ, filterEnvSemi = fEnv, filterDecayMs = random.nextDouble(30.0, 65.0).toFloat())
            }
            DrumVoice.CLAP -> rawPatch.copy(
                noiseColorQ = random.nextDouble(1.6, 3.4).toFloat(),
                filterEnvSemi = random.nextDouble(6.0, 14.0).toFloat(),
                filterDecayMs = random.nextDouble(35.0, 75.0).toFloat()
            )
            DrumVoice.TOM -> {
                val fEnv = if (targetFlavor in setOf(KitFlavor.SYNTHWAVE_80S, KitFlavor.HOUSE_909, KitFlavor.ELECTRO_808, KitFlavor.TECHNO_CLUB)) {
                    random.nextDouble(10.0, 22.0).toFloat()
                } else 0f
                rawPatch.copy(filterEnvSemi = fEnv, filterDecayMs = random.nextDouble(35.0, 80.0).toFloat())
            }
            DrumVoice.SHAKER -> rawPatch.copy(
                noiseColorQ = random.nextDouble(1.4, 2.8).toFloat()
            )
            else -> rawPatch
        }
        return enriched.copy(vintageMode = VintageMode.CLEAN_16BIT).validated()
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
