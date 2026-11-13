package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

enum class FmAlgorithm(val label: String) {
    SERIAL_3_2_1("3->2->1 Serial"),     // Cascaded FM for metallic bells, snares, clangs, zap kicks
    PARALLEL_23_1("(2+3)->1 Dual"),     // Dual-ratio modulator strike for woodblocks, cowbells, mallets
    DUAL_CARRIER_1_2("3->2 + 1 Body"),  // Clean fundamental body on Op1 + FM harmonic burst on Op2
    Y_BRANCH_3_TO_12("3 -> (1 + 2)"),   // Shared Op3 modulator driving Op1 sub body + Op2 metallic top
    RING_MOD_12_3("(1 * 2) -> 3 Ring")  // Ring-modulated Op1*Op2 driving Op3 carrier for metallic clangs
}

enum class FmOperatorWaveform(val label: String) {
    SINE("Sine"),
    HALF_SINE("Half-Sine (TX)"),
    ABS_SINE("Abs-Sine (TX)"),
    FEEDBACK_SAW("Saw Stack (TX)")
}

enum class FmDrumGenre(
    val label: String,
    val shortLabel: String = label,
    val tagline: String = ""
) {
    ANY("Any FM Style (Wildcard)", "Any FM", "Surprise cross-style FM percussion roll"),
    AMBIENT_BELL("Crystalline Bell & Glass", "Glass FM", "Pure inharmonic FM bells, chimes & soft percussive hits"),
    DIGITONE_CLUB("Digitone / Elektron Club", "Digitone", "Punchy FM kicks, snappy feedback snares & metallic hats"),
    DUB_TECHNO_STAB("Dub Techno & Chord FM", "Dub FM", "Deep sub-FM kicks, metallic hats & warm FM minor stabs"),
    DX_80S_ELECTRO("DX7 / RX5 80s Electro", "DX Electro", "Classic 80s FM synth drums, cowbells & digital tom sweeps"),
    GLITCH_IDM("Glitch & Micro-FM", "Glitch FM", "Laser zaps, glassy micro-clicks & high-index FM bursts"),
    HYPER_ZAP("Hyperpop / Laser FM", "Hyper FM", "Extreme pitch-drop zaps, wavefold FM snares & bright hats"),
    INDUSTRIAL_CLANG("Industrial Warehouse FM", "Industrial", "Hard distorted FM kicks, anvil clangs & razor noise"),
    LIQUID_DNB("Liquid DnB FM Breaks", "DnB FM", "Fast tight FM kicks, crisp break snares & rubbery toms"),
    VOLCA_METALLIC("Volca Drum Resonator", "Volca FM", "Waveguide-like inharmonic rims, clangs & rubbery toms")
}

data class FmDrumPatch(
    val voice: DrumVoice,
    val carrierHz: Float,
    val decayMs: Float,
    val algorithm: FmAlgorithm = FmAlgorithm.SERIAL_3_2_1,
    val mod1Ratio: Float = 1.414f,
    val mod1Index: Float = 2.2f,
    val mod1DecayMs: Float = 45f,
    val mod2Ratio: Float = 3.50f,
    val mod2Index: Float = 1.1f,
    val mod2DecayMs: Float = 22f,
    val feedback: Float = 0.15f,         // 0.0..1.0 Op3 self-feedback (2-sample DX averaged)
    val pitchSweepSemi: Float = 0f,      // -24..+42 semitones carrier pitch envelope
    val pitchDecayMs: Float = 20f,
    val noiseMix: Float = 0f,            // 0.0..1.0 filtered noise burst blend
    val noiseDecayMs: Float = 0f,
    val noiseHpHz: Float = 2200f,
    val toneHz: Float = 9500f,
    val resonance: Float = 1.0f,
    val drive: Float = 0.15f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val attackMs: Float = 0.6f,
    val transientPunch: Float = 0.15f,
    val level: Float = 0.85f,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.BUTTERWORTH_IIR,
    val phaseStartDeg: Float = 0f,       // 0..360 degrees initial carrier phase
    val filterEnvSemi: Float = 0f,       // -36..+48 semitones resonant filter sweep
    val filterDecayMs: Float = 60f,
    val chordSemitones: List<Int> = emptyList(), // Optional stacked chord intervals (e.g. [0, 3, 7, 10])
    val fbDecayMs: Float = 38f,
    val modAttackMs: Float = 0f,
    val seed: Int = 404,
    val op4Ratio: Float = 5.14f,
    val op4Index: Float = 0f,
    val op4DecayMs: Float = 18f,
    val operatorWaveform: FmOperatorWaveform = FmOperatorWaveform.SINE,
    val mod1FixedHz: Float = 0f,
    val mod2FixedHz: Float = 0f
)

object FmDrumSynth {
    const val SAMPLE_RATE = 48000
    private const val TWO_PI = 2.0 * PI

    private fun evalOperatorWave(phase: Double, wf: FmOperatorWaveform): Double = when (wf) {
        FmOperatorWaveform.SINE -> sin(phase)
        FmOperatorWaveform.HALF_SINE -> {
            val s = sin(phase)
            ((if (s > 0.0) s else 0.0) - (1.0 / PI)) * 1.45
        }
        FmOperatorWaveform.ABS_SINE -> (abs(sin(phase)) - (2.0 / PI)) * 1.65
        FmOperatorWaveform.FEEDBACK_SAW -> (sin(phase) + 0.5 * sin(2.0 * phase) + 0.25 * sin(3.0 * phase)) * 0.72
    }

    private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
        (if (isFinite()) this else fallback).coerceIn(min, max)

    fun resolveGenre(genre: FmDrumGenre, random: Random = Random.Default): FmDrumGenre {
        if (genre != FmDrumGenre.ANY) return genre
        val candidates = FmDrumGenre.entries.filter { it != FmDrumGenre.ANY }
        return candidates[random.nextInt(candidates.size)]
    }

    /**
     * Renders a 3-operator FM percussion patch at 96 kHz oversampled rate and decimates to 48 kHz.
     * Features:
     * - Control-rate (48 kHz) pitch sweep, Nyquist sideband guard, and resonant filter envelope updates
     * - DX-style 2-sample averaged Op3 self-feedback
     * - Active mod1Index scaling across all 3 FM algorithms (including DUAL_CARRIER_1_2)
     * - Raised-cosine attack & velocity-sensitive attack/index scaling
     * - Kick sub-bass crossover protection (< 95 Hz) and pre-decimation vintage quantization
     */
    fun render(patch: FmDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val random = Random(patch.seed)
        val carrierHz = patch.carrierHz.bounded(180f, 28f, 12000f).toDouble()
        val decaySec = patch.decayMs.bounded(160f, 20f, 1400f) / 1000.0
        val mod1Ratio = patch.mod1Ratio.bounded(1.414f, 0.25f, 16f).toDouble()
        val mod1Index = patch.mod1Index.bounded(2.0f, 0f, 14f).toDouble()
        val mod1DecaySec = patch.mod1DecayMs.bounded(45f, 2f, 800f) / 1000.0
        val mod2Ratio = patch.mod2Ratio.bounded(3.5f, 0.25f, 24f).toDouble()
        val mod2Index = patch.mod2Index.bounded(1.0f, 0f, 14f).toDouble()
        val mod2DecaySec = patch.mod2DecayMs.bounded(22f, 2f, 600f) / 1000.0
        val op4Ratio = patch.op4Ratio.bounded(5.14f, 0.25f, 32f).toDouble()
        val op4Index = patch.op4Index.bounded(0f, 0f, 14f).toDouble()
        val op4DecaySec = patch.op4DecayMs.bounded(18f, 2f, 600f) / 1000.0
        val opWf = patch.operatorWaveform
        val mod1FixedHz = patch.mod1FixedHz.bounded(0f, 0f, 16000f).toDouble()
        val mod2FixedHz = patch.mod2FixedHz.bounded(0f, 0f, 16000f).toDouble()
        val feedback = patch.feedback.bounded(0f, 0f, 1f).toDouble() * 1.45
        val fbDecaySec = patch.fbDecayMs.bounded(38f, 4f, 600f) / 1000.0
        val modAttackSec = patch.modAttackMs.bounded(0f, 0f, 60f) / 1000.0
        val pitchSweepSemi = patch.pitchSweepSemi.bounded(0f, -24f, 42f).toDouble()
        val pitchDecaySec = patch.pitchDecayMs.bounded(20f, 1f, 300f) / 1000.0
        val noiseMix = patch.noiseMix.bounded(0f, 0f, 1f).toDouble()
        val noiseDecaySec = if (patch.noiseDecayMs <= 0f) decaySec else patch.noiseDecayMs.bounded(120f, 5f, 900f) / 1000.0
        val noiseHpHz = patch.noiseHpHz.bounded(2200f, 300f, 14000f).toDouble()

        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.3)
        // Velocity modulates FM brightness (modulation index), filter cutoff, and transient attack time
        val velModScale = 0.55 + 0.45 * dynamic
        val baseCutoff = patch.toneHz.bounded(9500f, 400f, 18000f) * (0.72 + 0.28 * dynamic)
        val filterEnvSemi = patch.filterEnvSemi.bounded(0f, -36f, 48f).toDouble()
        val filterDecaySec = patch.filterDecayMs.bounded(60f, 5f, 800f) / 1000.0
        val drive = patch.drive.bounded(0f, 0f, 1f).toDouble()
        val attackSeconds = (patch.attackMs.bounded(0.6f, 0.1f, 30f) / 1000.0) *
            (1.0 + (1.0 - dynamic) * 1.5)
        val level = patch.level.bounded(0.85f, 0f, 1f)

        val effMod1Idx = mod1Index * velModScale
        val effMod2Idx = mod2Index * velModScale
        val effOp4Idx = op4Index * velModScale
        val oversample = if ((patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.35) ||
            (effMod1Idx + effMod2Idx + effOp4Idx) > 6.0
        ) 4 else 2
        val renderRate = SAMPLE_RATE * oversample

        val tailFactor = if (patch.voice == DrumVoice.SHAKER) 2.8 else 6.8
        val length = ((maxOf(decaySec, noiseDecaySec) * tailFactor + 0.03) * SAMPLE_RATE)
            .toInt()
            .coerceIn(SAMPLE_RATE / 16, SAMPLE_RATE * 3)
        val pcm = ShortArray(length)

        val dt = 1.0 / renderRate
        val controlDt = dt * oversample
        val carrierStep = exp(-dt / decaySec.coerceAtLeast(1e-5))
        val mod1Step = exp(-dt / mod1DecaySec.coerceAtLeast(1e-5))
        val mod2Step = exp(-dt / mod2DecaySec.coerceAtLeast(1e-5))
        val op4Step = exp(-dt / op4DecaySec.coerceAtLeast(1e-5))
        val fbStep = exp(-dt / fbDecaySec.coerceAtLeast(1e-5))
        val modAtkStep = if (modAttackSec > 0.0) exp(-dt / (modAttackSec * 0.35).coerceAtLeast(1e-5)) else 0.0
        val noiseStep = exp(-dt / noiseDecaySec.coerceAtLeast(1e-5))

        // Control-rate (48 kHz) exponential steps for pitch & filter envelopes
        val pitchControlStep = exp(-controlDt / pitchDecaySec.coerceAtLeast(1e-5))
        val filterControlStep = exp(-controlDt / filterDecaySec.coerceAtLeast(1e-5))

        var carrierEnv = 1.0
        var mod1Env = 1.0
        var mod2Env = 1.0
        var op4Env = 1.0
        var fbEnv = 1.0
        var modAtkEnv = if (modAttackSec > 0.0) 1.0 else 0.0
        var pitchEnv = 1.0
        var filterEnv = 1.0
        var noiseEnv = 1.0

        val pitchLn2Scale = (pitchSweepSemi / 12.0) * ln(2.0)
        val filterLn2Scale = (filterEnvSemi / 12.0) * ln(2.0)

        val startPhaseRad = ((patch.phaseStartDeg.bounded(0f, 0f, 360f) % 360f) * (PI / 180.0))
        val chordMultipliers = if (patch.chordSemitones.size > 1) {
            patch.chordSemitones.take(4).map { semi -> 2.0.pow(semi.coerceIn(-24, 24) / 12.0) }.toDoubleArray()
        } else {
            doubleArrayOf(1.0)
        }
        val chordCount = chordMultipliers.size
        val chordNorm = 1.0 / sqrt(chordCount.toDouble())

        val op1Phases = DoubleArray(chordCount) { startPhaseRad }
        val op2Phases = DoubleArray(chordCount)
        val op3Phases = DoubleArray(chordCount)
        val op4Phases = DoubleArray(chordCount)
        val fbPrev1 = DoubleArray(chordCount)
        val fbPrev2 = DoubleArray(chordCount)

        val hpAlpha = 1.0 - exp(-2.0 * PI * noiseHpHz / renderRate)
        var lowNoise = 0.0

        val lpAlpha = 1.0 - exp(-2.0 * PI * baseCutoff / renderRate)
        var filtered = 0.0
        val useSvf = patch.resonance > 1.05f || patch.resonance < 0.95f || filterEnvSemi != 0.0
        val resonantSvf = if (useSvf) {
            ResonantSvf(baseCutoff, patch.resonance.bounded(1.0f, 0.5f, 8.0f).toDouble(), renderRate)
        } else null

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

        val releaseSamples = SAMPLE_RATE * 0.005

        // Seeded multi-burst jitter for FM claps prevents metallic comb-filtering
        val isClap = patch.voice == DrumVoice.CLAP
        val clapBurstStart = DoubleArray(4) { b ->
            if (isClap && b > 0) {
                (b * 0.0115 + random.nextDouble(-0.0016, 0.0016)).coerceAtLeast(0.0)
            } else {
                b * 0.0115
            }
        }
        val clapBurstEnv = DoubleArray(4)
        val clapBurstStep = exp(-dt / 0.0042)

        // Carson bandwidth-aware Nyquist guard prevents FM Bessel sidebands above 42 kHz from folding back
        fun fmIndexGuard(carrierFreqHz: Double, modFreqHz: Double, rawIndex: Double): Double {
            val estUpperSideband = carrierFreqHz + modFreqHz * (1.0 + rawIndex * 0.65)
            return ((42000.0 - estUpperSideband) / 14000.0).coerceIn(0.0, 1.0)
        }

        var instHz = carrierHz
        var dPhase1Base = TWO_PI * instHz / renderRate
        var effM1Freq = if (mod1FixedHz > 0.0) mod1FixedHz else instHz * mod1Ratio
        var effM2Freq = if (mod2FixedHz > 0.0) mod2FixedHz else instHz * mod2Ratio
        var nyquistMod1 = effMod1Idx * fmIndexGuard(instHz, effM1Freq, effMod1Idx)
        var nyquistMod2 = effMod2Idx * fmIndexGuard(instHz, effM2Freq, effMod2Idx)
        var nyquistOp4 = effOp4Idx * fmIndexGuard(instHz, instHz * op4Ratio, effOp4Idx)
        var nyquistFb = feedback * fmIndexGuard(instHz, effM2Freq * 1.5, feedback * 2.0)
        var lastSvfCutoff = baseCutoff

        for (i in 0 until length * oversample) {
            if (i % 1024 == 0) checkCancelled()
            val t = i * dt

            // Control-rate (48 kHz) updates for pitch sweep, Nyquist sideband guard, and filter envelope
            if (i % oversample == 0) {
                val pitchMult = if (pitchSweepSemi != 0.0) {
                    val m = exp(pitchLn2Scale * pitchEnv)
                    pitchEnv *= pitchControlStep
                    m
                } else 1.0

                instHz = (carrierHz * pitchMult).coerceIn(20.0, 20000.0)
                dPhase1Base = TWO_PI * instHz / renderRate
                effM1Freq = if (mod1FixedHz > 0.0) mod1FixedHz else instHz * mod1Ratio
                effM2Freq = if (mod2FixedHz > 0.0) mod2FixedHz else instHz * mod2Ratio

                nyquistMod1 = effMod1Idx * fmIndexGuard(instHz, effM1Freq, effMod1Idx)
                nyquistMod2 = effMod2Idx * fmIndexGuard(instHz, effM2Freq, effMod2Idx)
                nyquistOp4 = effOp4Idx * fmIndexGuard(instHz, instHz * op4Ratio, effOp4Idx)
                nyquistFb = feedback * fmIndexGuard(instHz, effM2Freq * 1.5, feedback * 2.0)

                if (resonantSvf != null && filterEnvSemi != 0.0) {
                    val fMult = exp(filterLn2Scale * filterEnv)
                    filterEnv *= filterControlStep
                    val targetCut = (baseCutoff * fMult).coerceIn(120.0, 18000.0)
                    if (abs(targetCut - lastSvfCutoff) > 4.0) {
                        resonantSvf.setCutoff(targetCut)
                        lastSvfCutoff = targetCut
                    }
                }
            }

            val modBloom = 1.0 - modAtkEnv
            var fmSignal = 0.0
            for (v in 0 until chordCount) {
                val dPhase1 = dPhase1Base * chordMultipliers[v]
                val dPhase2 = if (mod1FixedHz > 0.0) TWO_PI * mod1FixedHz / renderRate else dPhase1 * mod1Ratio
                val dPhase3 = if (mod2FixedHz > 0.0) TWO_PI * mod2FixedHz / renderRate else dPhase1 * mod2Ratio
                val dPhase4 = dPhase1 * op4Ratio

                val p1 = (op1Phases[v] + dPhase1).let { if (it >= TWO_PI) it % TWO_PI else it }
                val p2 = (op2Phases[v] + dPhase2).let { if (it >= TWO_PI) it % TWO_PI else it }
                val p3 = (op3Phases[v] + dPhase3).let { if (it >= TWO_PI) it % TWO_PI else it }
                val p4 = (op4Phases[v] + dPhase4).let { if (it >= TWO_PI) it % TWO_PI else it }
                op1Phases[v] = p1
                op2Phases[v] = p2
                op3Phases[v] = p3
                op4Phases[v] = p4

                val op4Out = if (nyquistOp4 > 0.0) evalOperatorWave(p4, opWf) * nyquistOp4 * op4Env else 0.0

                // Op3 with DX-style 2-sample averaged self-feedback + optional Op4 cascade
                val fbAvg = 0.5 * (fbPrev1[v] + fbPrev2[v])
                val op3Out = evalOperatorWave(p3 + nyquistFb * fbEnv * fbAvg + op4Out, opWf)
                fbPrev2[v] = fbPrev1[v]
                fbPrev1[v] = op3Out

                fmSignal += when (patch.algorithm) {
                    FmAlgorithm.SERIAL_3_2_1 -> {
                        val op2Out = evalOperatorWave(p2 + nyquistMod2 * mod2Env * op3Out, opWf)
                        evalOperatorWave(p1 + nyquistMod1 * mod1Env * op2Out, opWf) * carrierEnv
                    }
                    FmAlgorithm.PARALLEL_23_1 -> {
                        val op2Out = evalOperatorWave(p2, opWf)
                        val modSum = nyquistMod1 * mod1Env * op2Out + nyquistMod2 * mod2Env * op3Out + op4Out
                        evalOperatorWave(p1 + modSum, opWf) * carrierEnv
                    }
                    FmAlgorithm.DUAL_CARRIER_1_2 -> {
                        val body = sin(p1) * carrierEnv * 0.78
                        val topGain = (nyquistMod1 / 3.5).coerceIn(0.15, 1.35)
                        val topOp2 = evalOperatorWave(p2 + nyquistMod2 * mod2Env * op3Out + op4Out, opWf) *
                            (carrierEnv * 0.42 + mod1Env * 0.58) * 0.45 * topGain
                        body + topOp2
                    }
                    FmAlgorithm.Y_BRANCH_3_TO_12 -> {
                        val subBody = sin(p1 + nyquistMod1 * mod1Env * modBloom * op3Out) * carrierEnv * 0.76
                        val topEdge = evalOperatorWave(p2 + nyquistMod2 * mod2Env * modBloom * op3Out, opWf) *
                            (carrierEnv * 0.35 + mod2Env * 0.65) * 0.44
                        subBody + topEdge
                    }
                    FmAlgorithm.RING_MOD_12_3 -> {
                        val op2Mod = evalOperatorWave(p2, opWf) * (nyquistMod1 * 0.45 * mod1Env * modBloom)
                        val op3Mod = op3Out * (nyquistMod2 * 0.45 * mod2Env * modBloom)
                        // Anchor fundamental on p1 (carrierHz) while blending Op1*Op2 ring sidebands
                        val carrier = sin(p1 + op3Mod)
                        val ring = sin(p1) * evalOperatorWave(p2 + op3Mod * 0.5, opWf)
                        (carrier * 0.55 + ring * (0.45 + 0.15 * op2Mod.coerceIn(-1.0, 1.0))) * carrierEnv * 0.90
                    }
                }
            }
            fmSignal *= chordNorm

            // Optional filtered noise burst layer
            val noiseSig = if (noiseMix > 0.0) {
                val white = random.nextDouble(-1.0, 1.0)
                lowNoise += hpAlpha * (white - lowNoise)
                val hpNoise = white - lowNoise
                val nEnv = if (isClap) {
                    var bursts = 0.0
                    for (b in 0..3) {
                        if (t >= clapBurstStart[b]) {
                            if (clapBurstEnv[b] == 0.0) clapBurstEnv[b] = 1.0
                            bursts += clapBurstEnv[b] * 0.72
                            clapBurstEnv[b] *= clapBurstStep
                        }
                    }
                    minOf(bursts + if (t >= clapBurstStart[3]) 0.50 * noiseEnv else 0.0, 1.15)
                } else {
                    noiseEnv
                }
                hpNoise * nEnv
            } else 0.0

            val mixed = fmSignal * (1.0 - noiseMix * 0.55) + noiseSig * noiseMix

            val filterOutput = if (resonantSvf != null) {
                resonantSvf.process(mixed)
            } else {
                filtered += lpAlpha * (mixed - filtered)
                filtered
            }

            if (postChain.step(i, filterOutput)) {
                val frame = i / oversample
                val attack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * (t / attackSeconds))) else 1.0
                val release = ((length - 1 - frame) / releaseSamples).coerceIn(0.0, 1.0)
                val punch = SynthAudioCommon.transientMultiplier(t, patch.transientPunch, 0.015, 0f)
                val rawSample = postChain.outputSample.coerceIn(-1.0, 1.0) * attack * release * level * velGain * punch
                val limited = SynthAudioCommon.softLimit(rawSample)
                pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
            }

            carrierEnv *= carrierStep
            mod1Env *= mod1Step
            mod2Env *= mod2Step
            op4Env *= op4Step
            fbEnv *= fbStep
            if (modAtkEnv > 0.0) modAtkEnv *= modAtkStep
            noiseEnv *= noiseStep
        }

        pcm[0] = 0
        pcm[pcm.lastIndex] = 0
        return pcm
    }

    /**
     * Generates a complete 16-pad FM drum & melodic percussion kit tailored to [genre], [rootNote], and [scale].
     */
    fun generateRandomFmKit(
        genre: FmDrumGenre = FmDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val targetGenre = resolveGenre(genre, random)
        val scaleNotes = Sub808Synth.padNotes(rootNote, scale)
        val pads = ArrayList<KitPad>(16)

        val vintage = when (targetGenre) {
            FmDrumGenre.DX_80S_ELECTRO -> VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (targetGenre) {
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.HYPER_ZAP -> DriveCharacter.WAVEFOLD
            FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.LIQUID_DNB -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }

        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFF).toInt()

        // Pad 01: Genre-Calibrated FM Sub Kick
        val kick1 = when (targetGenre) {
            FmDrumGenre.INDUSTRIAL_CLANG -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = random.nextDouble(48.0, 58.0).toFloat(),
                decayMs = random.nextDouble(240.0, 380.0).toFloat(),
                algorithm = FmAlgorithm.SERIAL_3_2_1,
                modAttackMs = 0f,
                mod1Ratio = 1.414f,
                mod1Index = random.nextDouble(2.6, 4.4).toFloat(),
                mod1DecayMs = random.nextDouble(22.0, 42.0).toFloat(),
                mod2Ratio = 3.73f,
                mod2Index = random.nextDouble(1.8, 3.2).toFloat(),
                mod2DecayMs = random.nextDouble(12.0, 24.0).toFloat(),
                feedback = random.nextDouble(0.35, 0.65).toFloat(),
                pitchSweepSemi = random.nextDouble(20.0, 30.0).toFloat(),
                pitchDecayMs = random.nextDouble(18.0, 30.0).toFloat(),
                toneHz = random.nextDouble(3200.0, 6200.0).toFloat(),
                drive = random.nextDouble(0.55, 0.78).toFloat(),
                driveCharacter = DriveCharacter.WAVEFOLD,
                transientPunch = 0.45f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.LIQUID_DNB -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = random.nextDouble(52.0, 62.0).toFloat(),
                decayMs = random.nextDouble(115.0, 165.0).toFloat(),
                algorithm = FmAlgorithm.DUAL_CARRIER_1_2,
                mod1Ratio = 2.0f,
                mod1Index = random.nextDouble(2.2, 3.8).toFloat(),
                mod1DecayMs = random.nextDouble(10.0, 18.0).toFloat(),
                mod2Ratio = 4.0f,
                mod2Index = random.nextDouble(0.8, 1.8).toFloat(),
                mod2DecayMs = random.nextDouble(5.0, 10.0).toFloat(),
                pitchSweepSemi = random.nextDouble(22.0, 30.0).toFloat(),
                pitchDecayMs = random.nextDouble(14.0, 22.0).toFloat(),
                toneHz = random.nextDouble(3400.0, 5800.0).toFloat(),
                drive = random.nextDouble(0.22, 0.40).toFloat(),
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                transientPunch = 0.35f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = random.nextDouble(44.0, 52.0).toFloat(),
                decayMs = random.nextDouble(220.0, 340.0).toFloat(),
                algorithm = FmAlgorithm.DUAL_CARRIER_1_2,
                mod1Ratio = 1.0f,
                mod1Index = random.nextDouble(1.0, 2.2).toFloat(),
                mod1DecayMs = random.nextDouble(16.0, 32.0).toFloat(),
                mod2Ratio = 2.0f,
                mod2Index = random.nextDouble(0.4, 1.1).toFloat(),
                mod2DecayMs = random.nextDouble(8.0, 16.0).toFloat(),
                pitchSweepSemi = random.nextDouble(14.0, 22.0).toFloat(),
                pitchDecayMs = random.nextDouble(22.0, 38.0).toFloat(),
                toneHz = random.nextDouble(1400.0, 2800.0).toFloat(),
                drive = random.nextDouble(0.15, 0.30).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            else -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = random.nextDouble(46.0, 58.0).toFloat(),
                decayMs = random.nextDouble(170.0, 290.0).toFloat(),
                algorithm = FmAlgorithm.DUAL_CARRIER_1_2,
                mod1Ratio = listOf(1.0f, 1.5f, 2.0f)[random.nextInt(3)],
                mod1Index = random.nextDouble(1.8, 3.6).toFloat(),
                mod1DecayMs = random.nextDouble(14.0, 28.0).toFloat(),
                mod2Ratio = random.nextDouble(3.0, 5.5).toFloat(),
                mod2Index = random.nextDouble(0.6, 1.8).toFloat(),
                mod2DecayMs = random.nextDouble(6.0, 14.0).toFloat(),
                feedback = random.nextDouble(0.05, 0.25).toFloat(),
                pitchSweepSemi = random.nextDouble(18.0, 28.0).toFloat(),
                pitchDecayMs = random.nextDouble(18.0, 32.0).toFloat(),
                toneHz = random.nextDouble(2400.0, 4800.0).toFloat(),
                drive = random.nextDouble(0.18, 0.45).toFloat(),
                driveCharacter = driveChar,
                transientPunch = random.nextDouble(0.20, 0.45).toFloat(),
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
        }.validated()
        pads.add(KitPad(0, "FM Sub Kick", if (0 in activePadIndices) render(kick1, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, fmPatch = kick1))

        // Pad 02: FM Zap / Laser / Punch Kick
        val extremeLaser = targetGenre in setOf(FmDrumGenre.GLITCH_IDM, FmDrumGenre.HYPER_ZAP)
        val kick2 = FmDrumPatch(
            voice = DrumVoice.KICK,
            carrierHz = random.nextDouble(54.0, 72.0).toFloat(),
            decayMs = random.nextDouble(115.0, 210.0).toFloat(),
            algorithm = FmAlgorithm.SERIAL_3_2_1,
            mod1Ratio = if (extremeLaser) random.nextDouble(1.7, 3.2).toFloat() else random.nextDouble(1.2, 2.5).toFloat(),
            mod1Index = if (extremeLaser) random.nextDouble(3.8, 6.5).toFloat() else random.nextDouble(2.2, 4.6).toFloat(),
            mod1DecayMs = random.nextDouble(12.0, 24.0).toFloat(),
            mod2Ratio = random.nextDouble(4.1, 7.5).toFloat(),
            mod2Index = random.nextDouble(1.0, 2.5).toFloat(),
            mod2DecayMs = random.nextDouble(5.0, 12.0).toFloat(),
            feedback = random.nextDouble(0.10, 0.35).toFloat(),
            pitchSweepSemi = if (extremeLaser) random.nextDouble(34.0, 42.0).toFloat() else random.nextDouble(24.0, 34.0).toFloat(),
            pitchDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
            toneHz = random.nextDouble(3400.0, 7200.0).toFloat(),
            drive = random.nextDouble(0.25, 0.55).toFloat(),
            driveCharacter = driveChar,
            transientPunch = random.nextDouble(0.30, 0.55).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val kick2Name = if (extremeLaser) "FM Laser Kick" else "FM Zap Kick"
        pads.add(KitPad(1, kick2Name, if (1 in activePadIndices) render(kick2, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, fmPatch = kick2))

        // Pad 03: Genre-Calibrated FM Feedback Snare
        val snare = when (targetGenre) {
            FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.INDUSTRIAL_CLANG -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(195.0, 265.0).toFloat(),
                decayMs = random.nextDouble(120.0, 200.0).toFloat(),
                algorithm = FmAlgorithm.SERIAL_3_2_1,
                modAttackMs = 0f,
                mod1Ratio = 1.414f,
                mod1Index = random.nextDouble(4.8, 7.8).toFloat(),
                mod1DecayMs = random.nextDouble(55.0, 110.0).toFloat(),
                mod2Ratio = 4.65f,
                mod2Index = random.nextDouble(3.5, 6.2).toFloat(),
                mod2DecayMs = random.nextDouble(45.0, 95.0).toFloat(),
                feedback = random.nextDouble(0.75, 0.98).toFloat(),
                pitchSweepSemi = random.nextDouble(10.0, 18.0).toFloat(),
                pitchDecayMs = 12f,
                noiseMix = random.nextDouble(0.25, 0.45).toFloat(),
                noiseDecayMs = random.nextDouble(95.0, 160.0).toFloat(),
                noiseHpHz = 2600f,
                toneHz = random.nextDouble(9500.0, 15500.0).toFloat(),
                drive = random.nextDouble(0.30, 0.55).toFloat(),
                driveCharacter = driveChar,
                transientPunch = 0.35f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.DX_80S_ELECTRO -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(165.0, 210.0).toFloat(),
                decayMs = random.nextDouble(115.0, 175.0).toFloat(),
                algorithm = FmAlgorithm.PARALLEL_23_1,
                mod1Ratio = 2.0f,
                mod1Index = random.nextDouble(2.6, 4.4).toFloat(),
                mod1DecayMs = random.nextDouble(35.0, 70.0).toFloat(),
                mod2Ratio = 5.0f,
                mod2Index = random.nextDouble(2.0, 3.8).toFloat(),
                mod2DecayMs = random.nextDouble(40.0, 80.0).toFloat(),
                feedback = random.nextDouble(0.45, 0.72).toFloat(),
                pitchSweepSemi = random.nextDouble(7.0, 13.0).toFloat(),
                pitchDecayMs = 15f,
                noiseMix = random.nextDouble(0.42, 0.65).toFloat(),
                noiseDecayMs = random.nextDouble(105.0, 165.0).toFloat(),
                noiseHpHz = 1800f,
                toneHz = 9200f,
                drive = 0.25f,
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                vintageMode = vintage,
                seed = nextSeed()
            )
            else -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(175.0, 245.0).toFloat(),
                decayMs = random.nextDouble(110.0, 185.0).toFloat(),
                algorithm = FmAlgorithm.SERIAL_3_2_1,
                mod1Ratio = listOf(1.414f, 1.732f, 2.14f)[random.nextInt(3)],
                mod1Index = random.nextDouble(3.2, 6.2).toFloat(),
                mod1DecayMs = random.nextDouble(45.0, 95.0).toFloat(),
                mod2Ratio = random.nextDouble(3.8, 6.9).toFloat(),
                mod2Index = random.nextDouble(2.5, 5.2).toFloat(),
                mod2DecayMs = random.nextDouble(35.0, 85.0).toFloat(),
                feedback = random.nextDouble(0.55, 0.92).toFloat(),
                pitchSweepSemi = random.nextDouble(8.0, 16.0).toFloat(),
                pitchDecayMs = random.nextDouble(10.0, 20.0).toFloat(),
                noiseMix = random.nextDouble(0.35, 0.65).toFloat(),
                noiseDecayMs = random.nextDouble(95.0, 165.0).toFloat(),
                noiseHpHz = random.nextDouble(1800.0, 3400.0).toFloat(),
                toneHz = random.nextDouble(8500.0, 14500.0).toFloat(),
                drive = random.nextDouble(0.18, 0.42).toFloat(),
                driveCharacter = driveChar,
                transientPunch = 0.25f,
                vintageMode = vintage,
                seed = nextSeed()
            )
        }.validated()
        pads.add(KitPad(2, "FM Snare", if (2 in activePadIndices) render(snare, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, fmPatch = snare))

        // Pad 04: FM Metallic Clap
        val clap = FmDrumPatch(
            voice = DrumVoice.CLAP,
            carrierHz = random.nextDouble(280.0, 420.0).toFloat(),
            decayMs = random.nextDouble(120.0, 200.0).toFloat(),
            algorithm = FmAlgorithm.PARALLEL_23_1,
            mod1Ratio = if (targetGenre == FmDrumGenre.DX_80S_ELECTRO) 2.5f else 2.756f,
            mod1Index = random.nextDouble(4.0, 7.5).toFloat(),
            mod1DecayMs = random.nextDouble(40.0, 80.0).toFloat(),
            mod2Ratio = if (targetGenre == FmDrumGenre.DX_80S_ELECTRO) 5.0f else 5.404f,
            mod2Index = random.nextDouble(3.0, 6.0).toFloat(),
            mod2DecayMs = random.nextDouble(50.0, 95.0).toFloat(),
            feedback = random.nextDouble(0.65, 0.95).toFloat(),
            noiseMix = random.nextDouble(0.55, 0.80).toFloat(),
            noiseDecayMs = random.nextDouble(120.0, 190.0).toFloat(),
            noiseHpHz = random.nextDouble(1400.0, 2600.0).toFloat(),
            toneHz = random.nextDouble(7500.0, 13000.0).toFloat(),
            drive = random.nextDouble(0.15, 0.35).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(3, "FM Clap", if (3 in activePadIndices) render(clap, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, fmPatch = clap))

        // Pad 05: FM Closed Hat (Mute Group 1)
        val hatClosed = FmDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            carrierHz = random.nextDouble(340.0, 520.0).toFloat(),
            decayMs = random.nextDouble(24.0, 48.0).toFloat(),
            algorithm = FmAlgorithm.SERIAL_3_2_1,
            mod1Ratio = 3.1416f,
            mod1Index = random.nextDouble(5.5, 9.5).toFloat(),
            mod1DecayMs = random.nextDouble(20.0, 45.0).toFloat(),
            mod2Ratio = 7.414f,
            mod2Index = random.nextDouble(4.5, 8.5).toFloat(),
            mod2DecayMs = random.nextDouble(18.0, 40.0).toFloat(),
            feedback = random.nextDouble(0.75, 0.98).toFloat(),
            noiseMix = random.nextDouble(0.25, 0.50).toFloat(),
            noiseDecayMs = random.nextDouble(22.0, 44.0).toFloat(),
            noiseHpHz = random.nextDouble(6500.0, 9500.0).toFloat(),
            toneHz = if (targetGenre == FmDrumGenre.DUB_TECHNO_STAB) 8800f else random.nextDouble(13000.0, 17500.0).toFloat(),
            drive = 0.12f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(4, "FM Closed Hat", if (4 in activePadIndices) render(hatClosed, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, fmPatch = hatClosed))

        // Pad 06: FM Pedal Hat (Mute Group 1)
        val hatPedal = hatClosed.copy(
            decayMs = random.nextDouble(65.0, 120.0).toFloat(),
            mod1DecayMs = random.nextDouble(55.0, 100.0).toFloat(),
            noiseDecayMs = random.nextDouble(60.0, 110.0).toFloat(),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(5, "FM Pedal Hat", if (5 in activePadIndices) render(hatPedal, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, fmPatch = hatPedal))

        // Pad 07: FM Open Hat (Mute Group 1)
        val hatOpen = hatClosed.copy(
            voice = DrumVoice.OPEN_HAT,
            decayMs = random.nextDouble(220.0, 380.0).toFloat(),
            mod1DecayMs = random.nextDouble(180.0, 320.0).toFloat(),
            mod2DecayMs = random.nextDouble(150.0, 280.0).toFloat(),
            noiseDecayMs = random.nextDouble(200.0, 360.0).toFloat(),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(6, "FM Open Hat", if (6 in activePadIndices) render(hatOpen, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, fmPatch = hatOpen))

        // Pad 08: Glassy FM Rimshot / Micro-Click
        val rim = FmDrumPatch(
            voice = DrumVoice.RIMSHOT,
            carrierHz = if (targetGenre == FmDrumGenre.GLITCH_IDM) random.nextDouble(620.0, 900.0).toFloat() else random.nextDouble(360.0, 560.0).toFloat(),
            decayMs = if (targetGenre == FmDrumGenre.GLITCH_IDM) random.nextDouble(24.0, 48.0).toFloat() else random.nextDouble(45.0, 95.0).toFloat(),
            algorithm = FmAlgorithm.PARALLEL_23_1,
            mod1Ratio = if (targetGenre == FmDrumGenre.VOLCA_METALLIC) 2.73f else 1.732f,
            mod1Index = random.nextDouble(2.4, 5.2).toFloat(),
            mod1DecayMs = random.nextDouble(14.0, 30.0).toFloat(),
            mod2Ratio = 4.65f,
            mod2Index = random.nextDouble(1.5, 3.6).toFloat(),
            mod2DecayMs = random.nextDouble(8.0, 18.0).toFloat(),
            feedback = random.nextDouble(0.15, 0.45).toFloat(),
            pitchSweepSemi = random.nextDouble(4.0, 12.0).toFloat(),
            pitchDecayMs = 8f,
            toneHz = random.nextDouble(6500.0, 13000.0).toFloat(),
            drive = 0.18f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val rimName = if (targetGenre == FmDrumGenre.GLITCH_IDM) "FM Micro Rim" else "FM Glass Rim"
        pads.add(KitPad(7, rimName, if (7 in activePadIndices) render(rim, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, fmPatch = rim))

        // Pad 09: Rubbery FM Low Tom
        val tomLow = FmDrumPatch(
            voice = DrumVoice.TOM,
            carrierHz = random.nextDouble(75.0, 115.0).toFloat(),
            decayMs = random.nextDouble(180.0, 310.0).toFloat(),
            algorithm = FmAlgorithm.SERIAL_3_2_1,
            mod1Ratio = if (targetGenre == FmDrumGenre.VOLCA_METALLIC) 1.414f else 1.5f,
            mod1Index = random.nextDouble(1.6, 3.4).toFloat(),
            mod1DecayMs = random.nextDouble(35.0, 75.0).toFloat(),
            mod2Ratio = 3.0f,
            mod2Index = random.nextDouble(0.5, 1.4).toFloat(),
            mod2DecayMs = random.nextDouble(15.0, 30.0).toFloat(),
            pitchSweepSemi = if (targetGenre == FmDrumGenre.DX_80S_ELECTRO) random.nextDouble(14.0, 22.0).toFloat() else random.nextDouble(10.0, 18.0).toFloat(),
            pitchDecayMs = random.nextDouble(22.0, 42.0).toFloat(),
            toneHz = random.nextDouble(2800.0, 5600.0).toFloat(),
            drive = 0.16f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(8, "FM Low Tom", if (8 in activePadIndices) render(tomLow, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, fmPatch = tomLow))

        // Pad 10: Rubbery FM High Tom
        val tomHigh = tomLow.copy(
            carrierHz = (tomLow.carrierHz * random.nextDouble(1.45, 1.75)).toFloat(),
            decayMs = (tomLow.decayMs * 0.78f).coerceIn(90f, 260f),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(9, "FM High Tom", if (9 in activePadIndices) render(tomHigh, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, fmPatch = tomHigh))

        // Pad 11: Hollow FM Mallet / Marimba / Woodblock
        val mallet = FmDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = random.nextDouble(420.0, 680.0).toFloat(),
            decayMs = random.nextDouble(95.0, 190.0).toFloat(),
            algorithm = FmAlgorithm.PARALLEL_23_1,
            mod1Ratio = 2.0f,
            mod1Index = random.nextDouble(1.8, 3.6).toFloat(),
            mod1DecayMs = random.nextDouble(18.0, 40.0).toFloat(),
            mod2Ratio = 3.98f,
            mod2Index = random.nextDouble(1.2, 2.6).toFloat(),
            mod2DecayMs = random.nextDouble(8.0, 18.0).toFloat(),
            toneHz = random.nextDouble(4500.0, 9000.0).toFloat(),
            drive = 0.14f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val percName = "FM Woodblock"
        pads.add(KitPad(10, percName, if (10 in activePadIndices) render(mallet, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, fmPatch = mallet))

        // Pad 12: Inharmonic FM Cowbell / Anvil Clang
        val isClang = targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC)
        val cowbell = FmDrumPatch(
            voice = DrumVoice.COWBELL,
            carrierHz = if (isClang) random.nextDouble(380.0, 640.0).toFloat() else random.nextDouble(520.0, 740.0).toFloat(),
            decayMs = if (isClang) random.nextDouble(220.0, 440.0).toFloat() else random.nextDouble(120.0, 260.0).toFloat(),
            algorithm = if (isClang) FmAlgorithm.SERIAL_3_2_1 else FmAlgorithm.PARALLEL_23_1,
            mod1Ratio = if (isClang) 1.414f else 1.481f,
            mod1Index = if (isClang) random.nextDouble(4.5, 7.8).toFloat() else random.nextDouble(2.8, 5.2).toFloat(),
            mod1DecayMs = random.nextDouble(50.0, 140.0).toFloat(),
            mod2Ratio = if (isClang) 3.17f else 2.756f,
            mod2Index = random.nextDouble(1.8, 4.4).toFloat(),
            mod2DecayMs = random.nextDouble(30.0, 90.0).toFloat(),
            feedback = if (isClang) random.nextDouble(0.45, 0.80).toFloat() else random.nextDouble(0.15, 0.45).toFloat(),
            toneHz = random.nextDouble(7500.0, 14500.0).toFloat(),
            drive = if (isClang) 0.42f else 0.24f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val bellName = if (isClang) "FM Clang" else "FM Cowbell"
        pads.add(KitPad(11, bellName, if (11 in activePadIndices) render(cowbell, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, fmPatch = cowbell))

        // Pads 13..16: 4 Genre-Tailored Melodic FM Stabs / Bells / Plucks quantized to active Root Key & Scale
        val isDubChord = targetGenre == FmDrumGenre.DUB_TECHNO_STAB
        val baseMelodicPatch = FmDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = 261.63f,
            decayMs = when (targetGenre) {
                FmDrumGenre.AMBIENT_BELL -> random.nextDouble(460.0, 780.0).toFloat()
                FmDrumGenre.DUB_TECHNO_STAB -> random.nextDouble(320.0, 560.0).toFloat()
                else -> random.nextDouble(180.0, 340.0).toFloat()
            },
            algorithm = FmAlgorithm.SERIAL_3_2_1,
            mod1Ratio = when (targetGenre) {
                FmDrumGenre.DUB_TECHNO_STAB -> 1.5f
                FmDrumGenre.AMBIENT_BELL -> 2.756f
                else -> listOf(1.5f, 2.0f, 3.0f)[random.nextInt(3)]
            },
            mod1Index = when (targetGenre) {
                FmDrumGenre.AMBIENT_BELL -> random.nextDouble(1.4, 2.8).toFloat()
                FmDrumGenre.DUB_TECHNO_STAB -> random.nextDouble(2.4, 4.2).toFloat()
                else -> random.nextDouble(1.8, 4.4).toFloat()
            },
            mod1DecayMs = random.nextDouble(55.0, 150.0).toFloat(),
            mod2Ratio = when (targetGenre) {
                FmDrumGenre.AMBIENT_BELL -> 5.404f
                else -> listOf(3.0f, 4.0f, 5.18f)[random.nextInt(3)]
            },
            mod2Index = random.nextDouble(0.8, 2.4).toFloat(),
            mod2DecayMs = random.nextDouble(20.0, 65.0).toFloat(),
            feedback = random.nextDouble(0.05, 0.28).toFloat(),
            toneHz = when (targetGenre) {
                FmDrumGenre.DUB_TECHNO_STAB -> random.nextDouble(950.0, 1900.0).toFloat()
                else -> random.nextDouble(3400.0, 9200.0).toFloat()
            },
            resonance = if (isDubChord) 2.8f else 1.15f,
            drive = if (isDubChord) 0.28f else 0.16f,
            driveCharacter = driveChar,
            attackMs = if (targetGenre == FmDrumGenre.AMBIENT_BELL) random.nextDouble(4.0, 16.0).toFloat() else 0.8f,
            filterEnvSemi = if (isDubChord) 24f else if (targetGenre == FmDrumGenre.HYPER_ZAP) 30f else 0f,
            filterDecayMs = if (isDubChord) 160f else 70f,
            chordSemitones = if (isDubChord) listOf(0, 3, 7, 10) else emptyList(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()

        val melodicPrefix = when (targetGenre) {
            FmDrumGenre.DUB_TECHNO_STAB -> "CHRD"
            FmDrumGenre.AMBIENT_BELL -> "BELL"
            FmDrumGenre.HYPER_ZAP -> "ZAP"
            else -> "FM"
        }

        // Scale indices: Octave Root (7), Octave 3rd (9), Octave 5th (11), 2-Octave Root (14)
        listOf(7, 9, 11, 14).forEachIndexed { idx, scaleIdx ->
            checkCancelled()
            val note = scaleNotes.getOrElse(scaleIdx) {
                (rootNote + 12 + idx * 3).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
            }
            val hz = Sub808Synth.noteToHz(note).toFloat()
            val pNote = baseMelodicPatch.copy(carrierHz = hz, seed = nextSeed()).validated()
            val label = "$melodicPrefix ${Sub808Synth.noteName(note)}"
            pads.add(KitPad(12 + idx, label, if (12 + idx in activePadIndices) render(pNote, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, fmPatch = pNote))
        }

        return pads.map { pad ->
            if (pad.pcm.isEmpty()) pad else pad.copy(pcm = AudioDecoder.matchHeadroom(pad.pcm, targetRmsDbfs = -15f))
        }
    }
}
