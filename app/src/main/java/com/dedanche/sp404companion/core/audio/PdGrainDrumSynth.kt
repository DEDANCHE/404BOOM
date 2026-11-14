package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

enum class PdCurve(val label: String) {
    RESONANT_SAW("CZ Resonant Saw"),
    DOUBLE_SINE("CZ Double-Sine"),
    FORMANT_PULSE("CZ Formant Pulse"),
    HARD_SYNC_SWEEP("Hard-Sync Phase")
}

enum class PdGrainGenre(
    val label: String,
    val shortLabel: String = label,
    val tagline: String = ""
) {
    ANY("Any PD/Grain Style (Wildcard)", "Any PD/Grn", "Surprise phase-distortion & micro-grain roll"),
    ACID_PHASE("Acid Phase-Resonance", "Acid PD", "Squelchy CZ resonant saw envelopes & snappy 303-like perc"),
    CASIO_CZ_CLASSIC("Casio CZ Phase-Distortion", "CZ Classic", "Resonant CZ phase kicks, formant snares & digital bells"),
    GLITCH_FOLEY("Glitch & Foley Texture", "Glitch Grn", "Dense micro-grain foley claps, scrapes & modulated phase"),
    IDM_MICRO_GRAIN("IDM Micro-Grain & Click", "IDM Grain", "Windowed micro-grain bursts, surgical clicks & sync zaps"),
    INDUSTRIAL_FORMANT("Industrial Formant", "Industrial", "Vocal formant kicks, metallic sync snares & heavy grit"),
    JUNGLE_GRAIN_BREAK("Jungle Granular Break", "Jungle Grn", "Chopped high-density granular break snares, fast hats & CZ sub"),
    RAGE_SYNC("Rage / Hyper-Sync Perc", "Rage Sync", "Aggressive hard-sync phase sweeps, wavefold & bright grains"),
    TAPE_GRAIN_CLOUD("Lo-Fi Tape Grain Cloud", "Tape Grain", "Warm dusty 12-bit granular clouds, soft phase kicks & foley hats"),
    WAREHOUSE_TECHNO("Warehouse Techno PD", "Techno PD", "Pounding phase-distorted kicks, dark grain hats & clangs")
}

data class PdGrainDrumPatch(
    val voice: DrumVoice,
    val carrierHz: Float,
    val decayMs: Float,
    val pdCurve: PdCurve = PdCurve.RESONANT_SAW,
    val pdAmount: Float = 0.65f,           // 0..1 phase distortion index
    val pdDecayMs: Float = 45f,            // Timbre envelope decay time
    val pdResonanceHarm: Float = 3.5f,     // 1..12 resonant harmonic multiplier for RESONANT_SAW / HARD_SYNC
    val pitchSweepSemi: Float = 0f,        // -24..+42 semitones carrier pitch envelope
    val pitchDecayMs: Float = 22f,
    val grainMix: Float = 0.25f,           // 0..1 micro-grain burst blend
    val grainDecayMs: Float = 95f,
    val grainSizeMs: Float = 16f,          // 4..50 ms Hann-windowed grain duration
    val grainDensityHz: Float = 180f,      // 20..650 grains/sec spawn rate
    val grainCenterHz: Float = 3800f,      // Bandpass filter center frequency for grain cloud
    val grainQ: Float = 2.2f,              // 0.6..8.0 grain bandpass resonance
    val grainSkew: Float = 0.5f,           // 0.08..0.85 grain envelope peak skew (0.08 = sharp IDM transient)
    val grainSweepSemi: Float = 0f,        // -24..+24 semitones grain bandpass frequency sweep
    val grainJitterHz: Float = 0f,         // 0..4000 Hz per-grain pitch scatter
    val grainFreeze: Boolean = false,      // Sustained granular freeze tail
    val toneHz: Float = 11000f,
    val resonance: Float = 1.1f,
    val drive: Float = 0.20f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val attackMs: Float = 0.5f,
    val transientPunch: Float = 0.20f,
    val level: Float = 0.85f,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val seed: Int = 404,
    val dualLineMix: Float = 0f,           // 0..1 CZ-101 dual-line detuned/cross-modulated PD layer
    val dualLineDetuneCents: Float = 14f,  // -100..+100 cents detune for Line 2
    val grainParallelBypass: Float = 0.25f,// 0..1 parallel bypass around narrow grainBpf for jittered tones
    val articulation: VoiceArticulation = VoiceArticulation.STANDARD,
    val grainScrubChirp: Float = 0f        // 0..1 intra-grain frequency chirp / wavetable scrub depth
)

object PdGrainDrumSynth {
    const val SAMPLE_RATE = 48000
    private const val TWO_PI = 2.0 * PI
    private const val MAX_GRAINS = 32

    private fun evalPdCurve(
        curve: PdCurve,
        phase: Double,
        dIndex: Double,
        maxHarm: Double
    ): Double = when (curve) {
        PdCurve.RESONANT_SAW -> {
            val cycles = 1.0 + dIndex * (maxHarm - 1.0)
            val twoPiC = TWO_PI * cycles
            val dcMean = (1.0 - sin(twoPiC) / twoPiC) / twoPiC
            val window = 1.0 - phase
            sin(twoPiC * phase) * window - dcMean * 6.0 * phase * window
        }
        PdCurve.DOUBLE_SINE -> {
            val knee = (0.5 - dIndex * 0.42).coerceIn(0.06, 0.5)
            val warped = if (phase < knee) 0.5 * (phase / knee) else 0.5 + 0.5 * ((phase - knee) / (1.0 - knee))
            -cos(TWO_PI * warped)
        }
        PdCurve.FORMANT_PULSE -> {
            val k1 = (0.25 - dIndex * 0.20).coerceIn(0.04, 0.25)
            val k2 = (0.75 + dIndex * 0.20).coerceIn(0.75, 0.96)
            val warped = when {
                phase < k1 -> 0.25 * (phase / k1)
                phase < k2 -> 0.25 + 0.50 * ((phase - k1) / (k2 - k1))
                else -> 0.75 + 0.25 * ((phase - k2) / (1.0 - k2))
            }
            sin(TWO_PI * warped)
        }
        PdCurve.HARD_SYNC_SWEEP -> {
            val syncRatio = 1.0 + dIndex * (maxHarm - 1.0)
            val slavePhase = (phase * syncRatio) % 1.0
            val zeroEdgeWin = sin(PI * phase).coerceAtLeast(0.0).pow(0.45)
            sin(TWO_PI * slavePhase) * zeroEdgeWin
        }
    }

    private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
        (if (isFinite()) this else fallback).coerceIn(min, max)

    fun resolveGenre(genre: PdGrainGenre, random: Random = Random.Default): PdGrainGenre {
        if (genre != PdGrainGenre.ANY) return genre
        val candidates = PdGrainGenre.entries.filter { it != PdGrainGenre.ANY }
        return candidates[random.nextInt(candidates.size)]
    }

    /**
     * Renders a Casio CZ-style Phase-Distortion + 8-Voice Overlapping Micro-Grain percussion patch
     * at 96 kHz oversampled rate and decimates to 48 kHz.
     * Fixes & Refinements:
     * - Zero-endpoint power-sine window `sin(PI * masterPhase).pow(0.45)` on HARD_SYNC_SWEEP eliminates wrap discontinuities
     * - Expanded 8-voice micro-grain pool prevents grain starvation on dense foley claps and IDM bursts
     * - Velocity-scaled attack envelope `(1.0 + (1.0 - dynamic) * 1.4)` softens low-velocity hits
     * - Genre-calibrated phase curves, harmonic multipliers, and grain cloud densities across all 16 pads
     */
    fun render(patch: PdGrainDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val random = FastAudioRng(patch.seed.toLong() xor 0x9E3779B97F4A7C15UL.toLong())
        val carrierHz = patch.carrierHz.bounded(140f, 28f, 10000f).toDouble()
        val decaySec = patch.decayMs.bounded(170f, 20f, 1400f) / 1000.0
        val pdAmount = patch.pdAmount.bounded(0.65f, 0f, 1f).toDouble()
        val pdDecaySec = patch.pdDecayMs.bounded(45f, 3f, 800f) / 1000.0
        val pdResHarm = patch.pdResonanceHarm.bounded(3.5f, 1f, 12f).toDouble()
        val pitchSweepSemi = patch.pitchSweepSemi.bounded(0f, -24f, 42f).toDouble()
        val pitchDecaySec = patch.pitchDecayMs.bounded(22f, 1f, 300f) / 1000.0

        val grainMix = patch.grainMix.bounded(0f, 0f, 1f).toDouble()
        val grainDecaySec = patch.grainDecayMs.bounded(95f, 10f, 900f) / 1000.0
        val grainSizeSec = patch.grainSizeMs.bounded(16f, 4f, 50f) / 1000.0
        val grainDensityHz = patch.grainDensityHz.bounded(180f, 20f, 650f).toDouble()
        val grainCenterHz = patch.grainCenterHz.bounded(3800f, 300f, 15000f).toDouble()
        val grainQ = patch.grainQ.bounded(2.2f, 0.6f, 8.0f).toDouble()
        val grainJitterHz = patch.grainJitterHz.bounded(0f, 0f, 4000f).toDouble()
        val grainSkew = patch.grainSkew.bounded(0.5f, 0.08f, 0.85f).toDouble()
        val grainSweepSemi = patch.grainSweepSemi.bounded(0f, -24f, 24f).toDouble()
        val grainSweepLn2 = (grainSweepSemi / 12.0) * ln(2.0)
        var lastGrainBpfHz = grainCenterHz

        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.3)
        val effPdAmount = (pdAmount * (0.50 + 0.50 * dynamic)).coerceIn(0.0, 1.0)
        val cutoff = patch.toneHz.bounded(11000f, 400f, 18000f) * (0.72 + 0.28 * dynamic)
        val drive = patch.drive.bounded(0f, 0f, 1f).toDouble()
        val attackSeconds = (patch.attackMs.bounded(0.5f, 0.1f, 30f) / 1000.0) *
            (1.0 + (1.0 - dynamic) * 1.4)
        val level = patch.level.bounded(0.85f, 0f, 1f)

        val tailFactor = if (patch.voice == DrumVoice.SHAKER) 2.8 else 6.2
        val effGrainDecaySec = if (patch.grainFreeze) (grainDecaySec * 3.2).coerceAtMost(1.8) else grainDecaySec
        val length = ((maxOf(decaySec, effGrainDecaySec) * tailFactor + grainSizeSec + 0.025) * SAMPLE_RATE)
            .toInt()
            .coerceIn(SAMPLE_RATE / 16, SAMPLE_RATE * 12)
        val pcm = ShortArray(length)

        val dualLineMix = patch.dualLineMix.bounded(0f, 0f, 1f).toDouble()
        val dualDetuneRatio = 2.0.pow(patch.dualLineDetuneCents.bounded(14f, -100f, 100f).toDouble() / 1200.0)
        val grainParallelBypass = patch.grainParallelBypass.bounded(0.25f, 0f, 1f).toDouble()
        val grainScrubChirp = patch.grainScrubChirp.bounded(0f, 0f, 1f).toDouble()

        val oversample = if ((patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.35) ||
            patch.pdCurve == PdCurve.HARD_SYNC_SWEEP || pdResHarm > 6.0
        ) 4 else 2
        val renderRate = SAMPLE_RATE * oversample

        val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decaySec)
        val dt = 1.0 / renderRate
        val controlDt = dt * oversample
        val carrierStep = exp(-dt / decaySec.coerceAtLeast(1e-5))
        val pdStep = exp(-dt / pdDecaySec.coerceAtLeast(1e-5))
        val grainStep = exp(-dt / effGrainDecaySec.coerceAtLeast(1e-5))
        val pitchControlStep = exp(-controlDt / pitchDecaySec.coerceAtLeast(1e-5))

        var carrierEnv = 1.0
        var pdEnv = 1.0
        var grainEnv = 1.0
        var pitchEnv = 1.0
        val pitchLn2Scale = (pitchSweepSemi / 12.0) * ln(2.0)

        var masterPhase = 0.0 // 0.0..1.0
        var dualPhase = 0.0

        // 8-voice overlapping Hann-windowed micro-grain cloud (randomized start phase avoids spawn clicks)
        val grainActive = BooleanArray(MAX_GRAINS)
        val grainAge = DoubleArray(MAX_GRAINS)
        val grainDur = DoubleArray(MAX_GRAINS)
        val grainPitch = DoubleArray(MAX_GRAINS)
        val grainPhase = DoubleArray(MAX_GRAINS)
        val grainPol = DoubleArray(MAX_GRAINS) { 1.0 }
        var spawnTimer = 0.0
        val spawnInterval = (1.0 / grainDensityHz).coerceAtLeast(0.001)
        val expectedOverlap = (grainDensityHz * grainSizeSec).coerceIn(1.0, MAX_GRAINS.toDouble())
        val grainPoolNorm = 1.0 / sqrt(expectedOverlap * 0.5)
        val grainBpf = if (grainMix > 0.0) ResonantSvf(grainCenterHz, grainQ, renderRate) else null
        val isHatVoice = patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT || patch.voice == DrumVoice.CYMBAL
        val hatPdHpf = if (isHatVoice) {
            val hpfHz = if (patch.voice == DrumVoice.CYMBAL) 2400.0 else 3200.0
            ResonantSvf(hpfHz, 0.85, renderRate)
        } else null
        val isOpenHat = patch.voice == DrumVoice.OPEN_HAT
        var openHatFastEnv = 1.0
        val openHatFastStep = exp(-dt / 0.026)
        val isSnare = patch.voice == DrumVoice.SNARE
        var snareBodyEnv = 1.0
        val snareBodyStep = exp(-dt / (decaySec * 0.45).coerceIn(0.025, 0.068))
        val isCowbell = patch.voice == DrumVoice.COWBELL
        val effDualMix = if (isCowbell) maxOf(dualLineMix, 0.52) else dualLineMix
        val effDualRatio = if (isCowbell) 1.4815 else dualDetuneRatio
        val cowbellPdHpf = if (isCowbell) {
            ResonantSvf((carrierHz * 0.78).coerceIn(320.0, 520.0), 0.75, renderRate)
        } else null
        val tonalGrainRatio = if (patch.voice == DrumVoice.PERC) 0.58 else 0.35
        val noiseGrainRatio = 1.0 - tonalGrainRatio

        val resonantSvf = ResonantSvf(cutoff, patch.resonance.bounded(1.1f, 0.5f, 8.0f).toDouble(), renderRate)
        val postChain = PostChainProcessor(
            drive = drive,
            driveCharacter = patch.driveCharacter,
            vintageMode = patch.vintageMode,
            filterType = AntiAliasFilter.BUTTERWORTH_IIR,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = (patch.voice == DrumVoice.KICK && drive > 0.0),
            subCutoffHz = 95.0,
            dcCutoffHz = 4.0,
            applyVintageQuantize = true
        )
        val releaseSamples = SAMPLE_RATE * 0.005

        // Seeded multi-burst clap timing if voice == CLAP
        val isClap = patch.voice == DrumVoice.CLAP
        val clapBurstStart = DoubleArray(4) { b ->
            if (isClap && b > 0) (b * 0.011 + random.nextDouble(-0.0016, 0.0016)).coerceAtLeast(0.0) else b * 0.011
        }
        val clapBurstEnv = DoubleArray(4)
        val clapBurstStarted = BooleanArray(4)
        val clapBurstStep = exp(-dt / 0.0042)

        var instHz = carrierHz
        var phaseInc = instHz / renderRate

        for (i in 0 until length * oversample) {
            if (i % 1024 == 0) checkCancelled()
            val t = i * dt

            if (i % oversample == 0) {
                val pMult = if (pitchSweepSemi != 0.0) {
                    val m = exp(pitchLn2Scale * pitchEnv)
                    pitchEnv *= pitchControlStep
                    m
                } else 1.0
                instHz = (carrierHz * pMult).coerceIn(24.0, 18000.0)
                phaseInc = instHz / renderRate
            }

            masterPhase += phaseInc
            if (masterPhase >= 1.0) masterPhase -= floor(masterPhase)
            if (effDualMix > 0.0) {
                dualPhase += phaseInc * effDualRatio
                if (dualPhase >= 1.0) dualPhase -= floor(dualPhase)
            }

            // 1. Casio CZ Dual-Line Phase-Distortion Oscillator
            val dIndex = effPdAmount * pdEnv
            val maxHarm = (24000.0 / instHz).coerceIn(1.0, pdResHarm)
            val line1 = evalPdCurve(patch.pdCurve, masterPhase, dIndex, maxHarm)
            val pdBody = if (effDualMix > 0.0) {
                val line2MaxHarm = (24000.0 / (instHz * effDualRatio)).coerceIn(1.0, pdResHarm)
                val line2 = evalPdCurve(patch.pdCurve, dualPhase, (dIndex * 0.88).coerceIn(0.0, 1.0), line2MaxHarm)
                val ringCross = line1 * line2
                line1 * (1.0 - effDualMix * 0.45) + (line2 * 0.65 + ringCross * 0.35) * effDualMix
            } else line1
            val pdEnvEff = when {
                isOpenHat -> openHatFastEnv * 0.28 + carrierEnv * 0.72
                isSnare -> snareBodyEnv
                else -> carrierEnv
            }
            val pdRaw = pdBody * pdEnvEff
            val pdOut = when {
                hatPdHpf != null -> pdRaw
                cowbellPdHpf != null -> cowbellPdHpf.processHighPass(pdRaw)
                else -> pdRaw
            }

            // 2. Micro-Grain Cloud (randomized phase + chirp scrubbing + parallel bypass for pitched jitter)
            val grainOut = if (grainMix > 0.0 && grainEnv > 0.002) {
                if (i % oversample == 0 && grainBpf != null && grainSweepSemi != 0.0) {
                    val targetGrainHz = (grainCenterHz * exp(grainSweepLn2 * grainEnv)).coerceIn(250.0, 15500.0)
                    if (abs(targetGrainHz - lastGrainBpfHz) > 8.0) {
                        grainBpf.setCutoff(targetGrainHz)
                        lastGrainBpfHz = targetGrainHz
                    }
                }
                spawnTimer -= dt
                if (spawnTimer <= 0.0) {
                    spawnTimer = spawnInterval * random.nextDouble(0.65, 1.35)
                    for (g in 0 until MAX_GRAINS) {
                        if (!grainActive[g]) {
                            grainActive[g] = true
                            grainAge[g] = 0.0
                            grainDur[g] = (grainSizeSec * random.nextDouble(0.7, 1.35)).coerceIn(0.003, 0.055)
                            val jitterOffset = if (grainJitterHz > 0.0) random.nextDouble(-grainJitterHz, grainJitterHz) else 0.0
                            grainPitch[g] = (grainCenterHz * random.nextDouble(0.75, 1.30) + jitterOffset).coerceIn(120.0, 16000.0)
                            grainPhase[g] = random.nextUnitDouble()
                            grainPol[g] = if (random.nextBoolean()) 1.0 else -1.0
                            break
                        }
                    }
                }

                var gSum = 0.0
                for (g in 0 until MAX_GRAINS) {
                    if (grainActive[g]) {
                        val u = grainAge[g] / grainDur[g]
                        if (u >= 1.0) {
                            grainActive[g] = false
                        } else {
                            val warpedU = if (u < grainSkew) {
                                0.5 * (u / grainSkew)
                            } else {
                                0.5 + 0.5 * ((u - grainSkew) / (1.0 - grainSkew))
                            }
                            val win = 0.5 * (1.0 - SynthAudioCommon.fastCosNorm(warpedU))
                            val chirpFactor = if (grainScrubChirp > 0.0) 1.0 + grainScrubChirp * (1.0 - 2.0 * u) * 0.65 else 1.0
                            grainPhase[g] += (grainPitch[g] * chirpFactor) / renderRate
                            if (grainPhase[g] >= 1.0) grainPhase[g] -= floor(grainPhase[g])
                            val noiseGrain = random.nextSignedDouble() * noiseGrainRatio +
                                SynthAudioCommon.fastSinNorm(grainPhase[g]) * tonalGrainRatio * grainPol[g]
                            gSum += noiseGrain * win
                            grainAge[g] += dt
                        }
                    }
                }

                val burstEnv = if (isClap) {
                    var bursts = 0.0
                    for (b in 0..3) {
                        if (t >= clapBurstStart[b]) {
                            if (!clapBurstStarted[b]) { clapBurstStarted[b] = true; clapBurstEnv[b] = 1.0 }
                            bursts += clapBurstEnv[b] * 0.72
                            clapBurstEnv[b] *= clapBurstStep
                        }
                    }
                    minOf(bursts + if (t >= clapBurstStart[3]) 0.45 * grainEnv else 0.0, 1.15)
                } else {
                    grainEnv
                }
                val normG = gSum * grainPoolNorm
                val bpfG = grainBpf?.processBandPass(normG) ?: normG
                // For hat voices, keep parallel bypass inside the high-passed path so low-end grain noise doesn't leak
                val pitchedBypassBlend = if (grainJitterHz > 0.0) (if (isHatVoice) grainParallelBypass * 0.35 else grainParallelBypass) else 0.0
                val blendedGrain = bpfG * (1.0 - pitchedBypassBlend * 0.6) + normG * pitchedBypassBlend
                val grainEnvEff = if (isOpenHat) (openHatFastEnv * 0.25 + burstEnv * 0.75) else burstEnv
                val snareCoupling = if (isSnare) (1.0 + 0.22 * line1 * snareBodyEnv) else 1.0
                blendedGrain * grainEnvEff * snareCoupling * 1.15
            } else 0.0

            val snareSnap = if (isSnare && t < 0.0024) {
                val snapEnv = 1.0 - t / 0.0024
                sin(TWO_PI * 2100.0 * t) * snapEnv * snapEnv * 0.26
            } else 0.0
            val mixed = pdOut * (1.0 - grainMix * 0.5) + grainOut * grainMix + snareSnap
            val filterOutput = resonantSvf.process(hatPdHpf?.processHighPass(mixed) ?: mixed)

            val frame = i / oversample
            val attack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * (t / attackSeconds))) else 1.0
            val release = ((length - 1 - frame) / releaseSamples).coerceIn(0.0, 1.0)
            val punch = SynthAudioCommon.transientMultiplier(t, patch.transientPunch, 0.015, 0f)
            if (postChain.step(i, voiceRefinement.process(filterOutput, t, instHz.toDouble()), attack * release * level * velGain * punch)) {
                val limited = postChain.outputSample
                pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
            }

            carrierEnv *= carrierStep
            pdEnv *= pdStep
            grainEnv *= grainStep
            if (isOpenHat) openHatFastEnv *= openHatFastStep
            if (isSnare) snareBodyEnv *= snareBodyStep
        }

        pcm[0] = 0
        pcm[pcm.lastIndex] = 0
        return SynthAudioCommon.trimRenderedTail(pcm)
    }

    /**
     * Generates a genre-calibrated 16-pad Phase-Distortion & Micro-Grain kit quantized to [rootNote] and [scale].
     */
    fun generateRandomPdGrainKit(
        genre: PdGrainGenre = PdGrainGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val targetGenre = resolveGenre(genre, random)
        val scaleNotes = Sub808Synth.padNotes(rootNote, scale)
        val pads = ArrayList<KitPad>(16)

        val vintage = if (targetGenre == PdGrainGenre.TAPE_GRAIN_CLOUD) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
        val driveChar = when (targetGenre) {
            PdGrainGenre.RAGE_SYNC, PdGrainGenre.INDUSTRIAL_FORMANT -> DriveCharacter.WAVEFOLD
            PdGrainGenre.WAREHOUSE_TECHNO, PdGrainGenre.ACID_PHASE, PdGrainGenre.JUNGLE_GRAIN_BREAK -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }
        val genreGrainBoost = when (targetGenre) {
            PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.GLITCH_FOLEY, PdGrainGenre.TAPE_GRAIN_CLOUD, PdGrainGenre.JUNGLE_GRAIN_BREAK -> 1.35f
            PdGrainGenre.ACID_PHASE, PdGrainGenre.CASIO_CZ_CLASSIC -> 0.65f
            else -> 1.0f
        }
        val primaryCurve = when (targetGenre) {
            PdGrainGenre.INDUSTRIAL_FORMANT -> PdCurve.FORMANT_PULSE
            PdGrainGenre.RAGE_SYNC, PdGrainGenre.JUNGLE_GRAIN_BREAK -> PdCurve.HARD_SYNC_SWEEP
            PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.GLITCH_FOLEY, PdGrainGenre.TAPE_GRAIN_CLOUD -> PdCurve.DOUBLE_SINE
            else -> PdCurve.RESONANT_SAW
        }

        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFF).toInt()

        // Pad 01: Genre-Calibrated Key-Locked PD Kick
        val subKickMidi = MusicalScale.subKickMidiNote(rootNote)
        val subKickBaseHz = Sub808Synth.noteToHz(subKickMidi).toFloat()
        val kick1 = PdGrainDrumPatch(
            voice = DrumVoice.KICK,
            carrierHz = (subKickBaseHz * random.nextDouble(0.985, 1.015).toFloat()).coerceIn(38f, 68f),
            decayMs = if (targetGenre == PdGrainGenre.WAREHOUSE_TECHNO) random.nextDouble(230.0, 360.0).toFloat() else random.nextDouble(160.0, 280.0).toFloat(),
            pdCurve = primaryCurve,
            pdAmount = random.nextDouble(0.55, 0.88).toFloat(),
            pdDecayMs = if (targetGenre == PdGrainGenre.ACID_PHASE) 65f else random.nextDouble(22.0, 48.0).toFloat(),
            pdResonanceHarm = if (targetGenre == PdGrainGenre.ACID_PHASE) 5.2f else random.nextDouble(2.5, 4.5).toFloat(),
            pitchSweepSemi = random.nextDouble(18.0, 28.0).toFloat(),
            pitchDecayMs = random.nextDouble(18.0, 30.0).toFloat(),
            grainMix = (0.12f * genreGrainBoost).coerceIn(0f, 0.45f),
            grainDecayMs = 18f,
            grainCenterHz = 2400f,
            dualLineMix = if (targetGenre in setOf(PdGrainGenre.CASIO_CZ_CLASSIC, PdGrainGenre.ACID_PHASE, PdGrainGenre.WAREHOUSE_TECHNO)) 0.42f else 0.18f,
            dualLineDetuneCents = random.nextDouble(10.0, 20.0).toFloat(),
            toneHz = 3800f,
            resonance = if (targetGenre == PdGrainGenre.ACID_PHASE) 2.6f else 1.2f,
            drive = random.nextDouble(0.24, 0.52).toFloat(),
            driveCharacter = driveChar,
            transientPunch = 0.35f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(0, "PDKick ${Sub808Synth.noteName(subKickMidi)}", if (0 in activePadIndices) render(kick1, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, pdGrainPatch = kick1))

        // Pad 02: Hard-Sync Phase Kick (5th or Octave Punch)
        val kick2Hz = (subKickBaseHz * if (targetGenre in setOf(PdGrainGenre.RAGE_SYNC, PdGrainGenre.JUNGLE_GRAIN_BREAK)) 1.33f else 1.18f).coerceIn(48f, 82f)
        val kick2 = PdGrainDrumPatch(
            voice = DrumVoice.KICK,
            carrierHz = kick2Hz,
            decayMs = random.nextDouble(130.0, 220.0).toFloat(),
            pdCurve = PdCurve.HARD_SYNC_SWEEP,
            pdAmount = random.nextDouble(0.65, 0.95).toFloat(),
            pdDecayMs = random.nextDouble(28.0, 60.0).toFloat(),
            pdResonanceHarm = if (targetGenre == PdGrainGenre.RAGE_SYNC) random.nextDouble(6.5, 9.5).toFloat() else random.nextDouble(4.0, 7.5).toFloat(),
            pitchSweepSemi = random.nextDouble(24.0, 36.0).toFloat(),
            pitchDecayMs = random.nextDouble(14.0, 24.0).toFloat(),
            grainMix = (0.15f * genreGrainBoost).coerceIn(0f, 0.50f),
            grainDecayMs = 24f,
            toneHz = 5200f,
            drive = 0.32f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(1, "PD Sync Kick", if (1 in activePadIndices) render(kick2, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, pdGrainPatch = kick2))

        // Pad 03: Phase-Distortion + Micro-Grain Snare
        val snare = PdGrainDrumPatch(
            voice = DrumVoice.SNARE,
            carrierHz = when (targetGenre) {
                PdGrainGenre.TAPE_GRAIN_CLOUD -> random.nextDouble(162.0, 205.0).toFloat()
                PdGrainGenre.JUNGLE_GRAIN_BREAK -> random.nextDouble(195.0, 238.0).toFloat()
                else -> random.nextDouble(175.0, 240.0).toFloat()
            },
            decayMs = when (targetGenre) {
                PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.JUNGLE_GRAIN_BREAK -> random.nextDouble(105.0, 165.0).toFloat()
                PdGrainGenre.TAPE_GRAIN_CLOUD -> random.nextDouble(140.0, 220.0).toFloat()
                else -> random.nextDouble(115.0, 195.0).toFloat()
            },
            pdCurve = when (targetGenre) {
                PdGrainGenre.INDUSTRIAL_FORMANT -> PdCurve.FORMANT_PULSE
                PdGrainGenre.RAGE_SYNC -> PdCurve.HARD_SYNC_SWEEP
                else -> PdCurve.DOUBLE_SINE
            },
            pdAmount = random.nextDouble(0.60, 0.90).toFloat(),
            pdDecayMs = if (targetGenre == PdGrainGenre.TAPE_GRAIN_CLOUD) 55f else random.nextDouble(38.0, 80.0).toFloat(),
            pdResonanceHarm = if (targetGenre in setOf(PdGrainGenre.RAGE_SYNC, PdGrainGenre.INDUSTRIAL_FORMANT)) 6.4f else 4.2f,
            pitchSweepSemi = if (targetGenre == PdGrainGenre.JUNGLE_GRAIN_BREAK) 13f else 11f,
            pitchDecayMs = 14f,
            grainMix = (random.nextDouble(0.45, 0.68).toFloat() * genreGrainBoost).coerceIn(0.28f, 0.90f),
            grainDecayMs = when (targetGenre) {
                PdGrainGenre.TAPE_GRAIN_CLOUD -> random.nextDouble(130.0, 205.0).toFloat()
                else -> random.nextDouble(105.0, 175.0).toFloat()
            },
            grainSizeMs = when (targetGenre) {
                PdGrainGenre.IDM_MICRO_GRAIN -> 7f
                PdGrainGenre.JUNGLE_GRAIN_BREAK -> 11f
                PdGrainGenre.TAPE_GRAIN_CLOUD -> 19f
                else -> 15f
            },
            grainDensityHz = when (targetGenre) {
                PdGrainGenre.IDM_MICRO_GRAIN -> 440f
                PdGrainGenre.JUNGLE_GRAIN_BREAK -> 380f
                else -> 280f
            },
            grainCenterHz = when (targetGenre) {
                PdGrainGenre.INDUSTRIAL_FORMANT -> 2400f
                PdGrainGenre.TAPE_GRAIN_CLOUD -> 2650f
                PdGrainGenre.JUNGLE_GRAIN_BREAK -> 3850f
                else -> 3400f
            },
            grainQ = if (targetGenre == PdGrainGenre.ACID_PHASE) 2.2f else 1.55f,
            grainSkew = if (targetGenre in setOf(PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.JUNGLE_GRAIN_BREAK)) 0.18f else 0.32f,
            grainJitterHz = if (targetGenre in setOf(PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.GLITCH_FOLEY)) 420f else 120f,
            grainParallelBypass = 0.20f,
            dualLineMix = 0.35f,
            dualLineDetuneCents = 18f,
            grainScrubChirp = if (targetGenre in setOf(PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.GLITCH_FOLEY)) 0.42f else 0.14f,
            toneHz = if (targetGenre == PdGrainGenre.TAPE_GRAIN_CLOUD) 8400f else 11800f,
            drive = if (targetGenre in setOf(PdGrainGenre.RAGE_SYNC, PdGrainGenre.INDUSTRIAL_FORMANT)) 0.38f else 0.28f,
            driveCharacter = driveChar,
            transientPunch = if (targetGenre == PdGrainGenre.JUNGLE_GRAIN_BREAK) 0.42f else 0.28f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(2, "PD Grain Snare", if (2 in activePadIndices) render(snare, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, pdGrainPatch = snare))

        // Pad 04: Foley Micro-Grain Clap
        val clap = PdGrainDrumPatch(
            voice = DrumVoice.CLAP,
            carrierHz = 310f,
            decayMs = random.nextDouble(125.0, 210.0).toFloat(),
            pdCurve = PdCurve.FORMANT_PULSE,
            pdAmount = 0.55f,
            grainMix = (0.72f * genreGrainBoost).coerceIn(0.45f, 0.95f),
            grainDecayMs = random.nextDouble(120.0, 200.0).toFloat(),
            grainSizeMs = if (targetGenre == PdGrainGenre.GLITCH_FOLEY) 22f else 12f,
            grainDensityHz = 360f,
            grainCenterHz = 2100f,
            grainQ = 1.8f,
            grainScrubChirp = if (targetGenre == PdGrainGenre.GLITCH_FOLEY) 0.45f else 0.22f,
            toneHz = 10500f,
            drive = 0.22f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(3, "Foley Grn Clap", if (3 in activePadIndices) render(clap, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, pdGrainPatch = clap))

        // Pad 05: Micro-Grain Closed Hat (Mute Group 1)
        val hatClosedDecayMs = when (targetGenre) {
            PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.JUNGLE_GRAIN_BREAK -> random.nextDouble(18.0, 38.0).toFloat()
            PdGrainGenre.TAPE_GRAIN_CLOUD -> random.nextDouble(32.0, 62.0).toFloat()
            else -> random.nextDouble(24.0, 48.0).toFloat()
        }
        val hatClosed = PdGrainDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            carrierHz = when (targetGenre) {
                PdGrainGenre.CASIO_CZ_CLASSIC -> random.nextDouble(520.0, 680.0).toFloat()
                PdGrainGenre.TAPE_GRAIN_CLOUD -> random.nextDouble(360.0, 460.0).toFloat()
                else -> random.nextDouble(440.0, 580.0).toFloat()
            },
            decayMs = hatClosedDecayMs,
            pdCurve = if (targetGenre == PdGrainGenre.CASIO_CZ_CLASSIC) PdCurve.RESONANT_SAW else PdCurve.HARD_SYNC_SWEEP,
            pdAmount = 0.85f,
            pdDecayMs = (hatClosedDecayMs * 0.90f).coerceIn(14f, 45f),
            pdResonanceHarm = if (targetGenre == PdGrainGenre.RAGE_SYNC) 10.5f else 8.5f,
            grainMix = (0.72f * genreGrainBoost).coerceIn(0.45f, 0.92f),
            grainDecayMs = (hatClosedDecayMs * 0.95f).coerceIn(18f, 58f),
            grainSizeMs = if (targetGenre == PdGrainGenre.IDM_MICRO_GRAIN) 5.5f else if (targetGenre == PdGrainGenre.TAPE_GRAIN_CLOUD) 12f else 7f,
            grainDensityHz = if (targetGenre == PdGrainGenre.IDM_MICRO_GRAIN) 620f else 480f,
            grainCenterHz = when (targetGenre) {
                PdGrainGenre.WAREHOUSE_TECHNO -> 7400f
                PdGrainGenre.TAPE_GRAIN_CLOUD -> 6400f
                else -> 9200f
            },
            grainQ = if (targetGenre == PdGrainGenre.ACID_PHASE) 3.4f else 2.4f,
            grainSkew = if (targetGenre in setOf(PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.JUNGLE_GRAIN_BREAK)) 0.14f else 0.24f,
            grainJitterHz = if (targetGenre in setOf(PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.GLITCH_FOLEY)) 650f else 180f,
            grainParallelBypass = 0.08f,
            grainScrubChirp = if (targetGenre in setOf(PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.GLITCH_FOLEY, PdGrainGenre.RAGE_SYNC)) 0.28f else 0.12f,
            toneHz = if (targetGenre == PdGrainGenre.TAPE_GRAIN_CLOUD) 11500f else 16000f,
            drive = 0.14f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(4, "Grain Cl Hat", if (4 in activePadIndices) render(hatClosed, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, pdGrainPatch = hatClosed))

        // Pad 06: Micro-Grain Pedal Hat (Mute Group 1 — heel-to-toe foot chick)
        val hatPedalDecayMs = random.nextDouble(58.0, 105.0).toFloat()
        val hatPedal = hatClosed.copy(
            articulation = VoiceArticulation.PEDAL,
            decayMs = hatPedalDecayMs,
            pdDecayMs = (hatPedalDecayMs * 0.65f).coerceIn(32f, 72f),
            pdAmount = (hatClosed.pdAmount * 0.85f).coerceIn(0.4f, 0.9f),
            pitchSweepSemi = -6f,
            pitchDecayMs = 24f,
            grainDecayMs = (hatPedalDecayMs * 0.92f).coerceIn(52f, 100f),
            grainCenterHz = (hatClosed.grainCenterHz * 0.84f).coerceIn(4600f, 10500f),
            grainSkew = 0.35f,
            grainSweepSemi = -5f,
            attackMs = random.nextDouble(2.0, 4.5).toFloat(),
            toneHz = (hatClosed.toneHz * 0.78f).coerceIn(6500f, 12500f),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(5, "Grain Pd Hat", if (5 in activePadIndices) render(hatPedal, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, pdGrainPatch = hatPedal))

        // Pad 07: Micro-Grain Open Hat (Mute Group 1)
        val hatOpen = hatClosed.copy(
            voice = DrumVoice.OPEN_HAT,
            decayMs = random.nextDouble(210.0, 380.0).toFloat(),
            pdDecayMs = random.nextDouble(120.0, 220.0).toFloat(),
            grainDecayMs = random.nextDouble(200.0, 360.0).toFloat(),
            grainSizeMs = (hatClosed.grainSizeMs * 1.45f).coerceIn(6f, 28f),
            grainSkew = 0.38f,
            grainSweepSemi = 3f,
            grainJitterHz = (hatClosed.grainJitterHz * 1.35f).coerceAtLeast(220f),
            dualLineMix = 0.28f,
            dualLineDetuneCents = 24f,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(6, "Grain Op Hat", if (6 in activePadIndices) render(hatOpen, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, pdGrainPatch = hatOpen))

        // Pad 08: CZ Rim Click
        val rim = PdGrainDrumPatch(
            voice = DrumVoice.RIMSHOT,
            carrierHz = random.nextDouble(390.0, 620.0).toFloat(),
            decayMs = random.nextDouble(40.0, 85.0).toFloat(),
            pdCurve = if (targetGenre == PdGrainGenre.RAGE_SYNC) PdCurve.HARD_SYNC_SWEEP else PdCurve.FORMANT_PULSE,
            pdAmount = 0.78f,
            pdDecayMs = 18f,
            grainMix = (0.22f * genreGrainBoost).coerceIn(0.10f, 0.55f),
            grainDecayMs = 25f,
            grainCenterHz = 4600f,
            grainScrubChirp = if (targetGenre in setOf(PdGrainGenre.GLITCH_FOLEY, PdGrainGenre.IDM_MICRO_GRAIN)) 0.45f else 0.15f,
            toneHz = 11500f,
            drive = 0.20f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(7, "CZ Rim Click", if (7 in activePadIndices) render(rim, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, pdGrainPatch = rim))

        // Pad 09: PD Resonant Low Tom (Scale-Root Tuned)
        val tomLowHz = Sub808Synth.noteToHz(scale.octaveNote(subKickMidi, 1)).toFloat().coerceIn(72f, 130f)
        val tomLow = PdGrainDrumPatch(
            voice = DrumVoice.TOM,
            carrierHz = tomLowHz,
            decayMs = random.nextDouble(170.0, 290.0).toFloat(),
            pdCurve = if (targetGenre == PdGrainGenre.ACID_PHASE) PdCurve.RESONANT_SAW else primaryCurve,
            pdAmount = 0.62f,
            pdDecayMs = 55f,
            pdResonanceHarm = if (targetGenre == PdGrainGenre.ACID_PHASE) 5.0f else 3.6f,
            pitchSweepSemi = if (targetGenre == PdGrainGenre.CASIO_CZ_CLASSIC) 16f else 12f,
            pitchDecayMs = 28f,
            grainMix = (0.10f * genreGrainBoost).coerceIn(0.04f, 0.35f),
            dualLineMix = 0.38f,
            dualLineDetuneCents = 14f,
            toneHz = 4600f,
            resonance = if (targetGenre == PdGrainGenre.ACID_PHASE) 2.5f else 1.2f,
            drive = 0.18f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(8, "PD Low Tom", if (8 in activePadIndices) render(tomLow, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, pdGrainPatch = tomLow))

        // Pad 10: PD Resonant High Tom (Scale-5th Tuned)
        val tomHighHz = Sub808Synth.noteToHz(scale.fifthNote(scale.octaveNote(subKickMidi, 1))).toFloat().coerceIn(108f, 240f)
        val tomHigh = tomLow.copy(
            carrierHz = tomHighHz,
            decayMs = (tomLow.decayMs * 0.78f).coerceIn(85f, 230f),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(9, "PD High Tom", if (9 in activePadIndices) render(tomHigh, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, pdGrainPatch = tomHigh))

        // Pad 11: IDM Micro-Grain Perc Burst
        val grainPerc = PdGrainDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = when (targetGenre) {
                PdGrainGenre.ACID_PHASE -> random.nextDouble(280.0, 440.0).toFloat()
                PdGrainGenre.IDM_MICRO_GRAIN -> random.nextDouble(380.0, 660.0).toFloat()
                else -> random.nextDouble(320.0, 560.0).toFloat()
            },
            decayMs = random.nextDouble(110.0, 220.0).toFloat(),
            pdCurve = when (targetGenre) {
                PdGrainGenre.ACID_PHASE -> PdCurve.RESONANT_SAW
                PdGrainGenre.RAGE_SYNC -> PdCurve.HARD_SYNC_SWEEP
                else -> PdCurve.DOUBLE_SINE
            },
            pdAmount = 0.72f,
            pdDecayMs = if (targetGenre == PdGrainGenre.TAPE_GRAIN_CLOUD) 85f else 52f,
            pdResonanceHarm = if (targetGenre == PdGrainGenre.ACID_PHASE) 6.2f else 4.0f,
            pitchSweepSemi = if (targetGenre in setOf(PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.RAGE_SYNC)) 14f else 6f,
            pitchDecayMs = 18f,
            grainMix = (0.76f * genreGrainBoost).coerceIn(0.42f, 0.95f),
            grainDecayMs = random.nextDouble(110.0, 210.0).toFloat(),
            grainSizeMs = when (targetGenre) {
                PdGrainGenre.IDM_MICRO_GRAIN -> 8.5f
                PdGrainGenre.TAPE_GRAIN_CLOUD -> 26f
                else -> 16f
            },
            grainDensityHz = when (targetGenre) {
                PdGrainGenre.IDM_MICRO_GRAIN -> 410f
                PdGrainGenre.TAPE_GRAIN_CLOUD -> 160f
                else -> 240f
            },
            grainCenterHz = random.nextDouble(2400.0, 5800.0).toFloat(),
            grainQ = if (targetGenre == PdGrainGenre.ACID_PHASE) 4.4f else 3.6f,
            grainSkew = if (targetGenre == PdGrainGenre.IDM_MICRO_GRAIN) 0.12f else 0.38f,
            grainSweepSemi = if (targetGenre in setOf(PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.RAGE_SYNC)) 16f else -8f,
            grainJitterHz = if (targetGenre in setOf(PdGrainGenre.GLITCH_FOLEY, PdGrainGenre.IDM_MICRO_GRAIN)) 980f else 280f,
            grainParallelBypass = 0.32f,
            grainScrubChirp = if (targetGenre in setOf(PdGrainGenre.GLITCH_FOLEY, PdGrainGenre.IDM_MICRO_GRAIN)) 0.62f else 0.30f,
            dualLineMix = 0.25f,
            dualLineDetuneCents = 16f,
            toneHz = if (targetGenre == PdGrainGenre.TAPE_GRAIN_CLOUD) 8800f else 12500f,
            resonance = if (targetGenre == PdGrainGenre.ACID_PHASE) 2.4f else 1.2f,
            drive = 0.24f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(10, "Micro Grn Perc", if (10 in activePadIndices) render(grainPerc, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, pdGrainPatch = grainPerc))

        // Pad 12: Metallic Scrape / Sync Clang
        val scrape = PdGrainDrumPatch(
            voice = DrumVoice.COWBELL,
            carrierHz = random.nextDouble(440.0, 720.0).toFloat(),
            decayMs = random.nextDouble(160.0, 320.0).toFloat(),
            pdCurve = PdCurve.HARD_SYNC_SWEEP,
            pdAmount = 0.90f,
            pdDecayMs = 140f,
            pdResonanceHarm = 6.8f,
            grainMix = 0.45f,
            grainDecayMs = 180f,
            grainCenterHz = 5200f,
            grainQ = 4.2f,
            grainFreeze = targetGenre in setOf(PdGrainGenre.GLITCH_FOLEY, PdGrainGenre.IDM_MICRO_GRAIN),
            grainScrubChirp = 0.42f,
            toneHz = 13500f,
            drive = 0.30f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(11, "PD Sync Scrape", if (11 in activePadIndices) render(scrape, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, pdGrainPatch = scrape))

        // Pads 13..16: 4 Pitched Casio CZ Resonant Saw / Formant Stabs quantized to Root Key & Scale
        val baseMelodicPd = PdGrainDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = 261.63f,
            decayMs = random.nextDouble(240.0, 460.0).toFloat(),
            pdCurve = if (targetGenre == PdGrainGenre.ACID_PHASE) PdCurve.RESONANT_SAW else PdCurve.FORMANT_PULSE,
            pdAmount = 0.82f,
            pdDecayMs = 130f,
            pdResonanceHarm = if (targetGenre == PdGrainGenre.ACID_PHASE) 5.5f else 3.8f,
            grainMix = 0.14f,
            grainDecayMs = 90f,
            grainCenterHz = 4200f,
            dualLineMix = 0.56f,
            dualLineDetuneCents = 19f,
            toneHz = if (targetGenre == PdGrainGenre.ACID_PHASE) 3200f else 8500f,
            resonance = if (targetGenre == PdGrainGenre.ACID_PHASE) 3.4f else 1.5f,
            drive = 0.24f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        )

        val melodicPrefix = when (targetGenre) {
            PdGrainGenre.ACID_PHASE -> "ACID"
            PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.GLITCH_FOLEY -> "GRN"
            else -> "CZ"
        }

        // Scale-quantized melodic stabs (Root, 3rd/Color, 5th, Octave) with per-pad articulation
        val stabMidiNotes = scale.stabNotes(rootNote, baseOctaveShift = 12)
        stabMidiNotes.forEachIndexed { idx, note ->
            checkCancelled()
            val hz = Sub808Synth.noteToHz(note).toFloat()
            val pNote = when (idx) {
                0 -> baseMelodicPd.copy(
                    carrierHz = hz,
                    decayMs = (baseMelodicPd.decayMs * 1.05f).coerceIn(160f, 700f),
                    seed = nextSeed()
                )
                1 -> baseMelodicPd.copy(
                    carrierHz = hz,
                    decayMs = (baseMelodicPd.decayMs * 0.76f).coerceIn(110f, 520f),
                    pdDecayMs = (baseMelodicPd.pdDecayMs * 0.75f).coerceIn(40f, 250f),
                    pdResonanceHarm = (baseMelodicPd.pdResonanceHarm * 1.25f).coerceIn(1.5f, 12f),
                    seed = nextSeed()
                )
                2 -> baseMelodicPd.copy(
                    carrierHz = hz,
                    dualLineMix = (baseMelodicPd.dualLineMix + 0.16f).coerceIn(0f, 1f),
                    dualLineDetuneCents = (baseMelodicPd.dualLineDetuneCents + 6f).coerceIn(-50f, 50f),
                    grainMix = (baseMelodicPd.grainMix + 0.12f).coerceIn(0f, 0.85f),
                    seed = nextSeed()
                )
                else -> baseMelodicPd.copy(
                    carrierHz = hz,
                    decayMs = (baseMelodicPd.decayMs * 1.22f).coerceIn(180f, 800f),
                    pdCurve = if (baseMelodicPd.pdCurve == PdCurve.RESONANT_SAW) PdCurve.DOUBLE_SINE else PdCurve.RESONANT_SAW,
                    grainMix = (baseMelodicPd.grainMix + 0.18f).coerceIn(0f, 0.85f),
                    grainParallelBypass = 0.45f,
                    seed = nextSeed()
                )
            }.validated()
            val label = "$melodicPrefix ${Sub808Synth.noteName(note)}"
            pads.add(KitPad(12 + idx, label, if (12 + idx in activePadIndices) render(pNote, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, pdGrainPatch = pNote))
        }

        return pads
    }
}
