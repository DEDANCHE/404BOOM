package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

enum class FmAlgorithm(val label: String) {
    SERIAL_3_2_1("3->2->1 Serial"),     // Cascaded FM for metallic bells, snares, clangs, zap kicks
    PARALLEL_23_1("(2+3)->1 Dual"),     // Dual-ratio modulator strike for woodblocks, cowbells, mallets
    DUAL_CARRIER_1_2("3->2 + 1 Body"),  // Clean fundamental body on Op1 + FM harmonic burst on Op2
    Y_BRANCH_3_TO_12("3 -> (1 + 2)"),   // Shared Op3 modulator driving Op1 sub body + Op2 metallic top
    RING_MOD_12_3("PM Body + 1*2 Ring") // Legacy ID: Op1 body plus an Op1*Op2 ring layer, colored by Op3.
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
    AFRO_LOG_FM("Afro & Amapiano Log FM", "Afro Log FM", "Woody hollow TX log kicks, talking drum pitch bends, shakers & rim clacks"),
    AMBIENT_BELL("Crystalline Bell & Glass", "Glass FM", "Pure inharmonic FM bells, glass shakers, dark ghosts & ride cymbals"),
    DANCEHALL_90S("90s Dancehall Digital FM", "90s Dancehall", "TX81Z bashment bass kicks, FM laser zaps, timbale rims & cabasa"),
    DIGITONE_CLUB("Digitone / Elektron Club", "Digitone", "Punchy FM kicks, tight ghost snares, cabasa shakers & metallic cymbals"),
    DUB_TECHNO_STAB("Dub Techno Percussion FM", "Dub FM", "Deep sub-FM kicks, dark ghost snares, talk perc & ride cymbals"),
    DX_80S_ELECTRO("DX7 / RX5 80s Electro", "DX Electro", "Classic 80s FM drums, digital ghosts, cabasa shakers & 80s crashes"),
    GABBER_DIST_FM("Gabber / Hardcore FM", "Gabber FM", "Clipped crunch FM kicks, screech clangs, harsh snares & trash hats"),
    GLITCH_IDM("Glitch & Micro-FM", "Glitch FM", "Laser zaps, break ghosts, bit shakers & high-index FM crashes"),
    HYPER_ZAP("Hyperpop / Laser FM", "Hyper FM", "Extreme pitch-drop zaps, zap ghosts, laser shakers & hyper crashes"),
    INDUSTRIAL_CLANG("Industrial Warehouse FM", "Industrial", "Hard distorted FM kicks, grit ghosts, pipe clangs & china trash"),
    LIQUID_DNB("Liquid DnB FM Breaks", "DnB FM", "Fast tight FM kicks, break ghosts, cabasa shakers & ride cymbals"),
    LOFI_TX81Z("Lo-Fi TX81Z / 12-Bit FM", "TX Lo-Fi", "Dusty 12-bit TX81Z kicks, warm tape ghosts, cabasa & mellow chimes"),
    PC98_ARCADE_FM("PC-98 / OPN2 Arcade", "PC-98 FM", "Punchy YM2608 arcade drums, digital ghosts, bit shakers & syn toms"),
    SY77_GARAGE("SY77 / UKG 2-Step FM", "UKG FM", "Tight skippy FM kicks, crisp 2-step rims, glass claps & pedal hats"),
    TRANCE_PSY_FM("Psy & Acid Zap FM", "Psy FM", "Resonant squelch kicks, extreme laser zaps, sci-fi rims & metallic sweeps"),
    VOLCA_METALLIC("Volca Drum Resonator", "Volca FM", "Waveguide-like inharmonic rims, agogo perc, grit shakers & china trash")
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
    val feedback: Float = 0.15f,         // 0.0..1.0 Op3 self-feedback (2-sample DX7 averaged)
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
    val mod2FixedHz: Float = 0f,
    val articulation: VoiceArticulation = VoiceArticulation.STANDARD,
    val opDetuneCents: Float = 0f,       // 0..35 cents Yamaha OPN2/DX7 DT1 operator micro-detune
    val transientIndexBoost: Float = 0f  // 0..1 Elektron Digitone fast 4.5 ms transient knock index boost
)

/**
 * Hardware-Modeled 4-Operator `[FM]` Percussion Synthesizer (DX7 / TX81Z / OPN2 / Elektron Digitone).
 *
 * - Band-limited TX81Z operator waveforms (`SINE`, DC-balanced cusp-smoothed `HALF_SINE`/`ABS_SINE`, Chebyshev 6-harmonic `FEEDBACK_SAW`).
 * - Authentic DX7 2-sample averaged Op3 feedback (up to 1.60 rad) with continuous Carson-rule Nyquist index limiting.
 * - Dual-stage Digitone percussion envelopes (fast 4.5 ms transient knock + 3.2 ms kick beater pitch whip).
 * - Yamaha OPN2/DX7 `DT1` operator micro-detune (`opDetuneCents`) for living bells, toms, and stabs.
 * - Dual-stage 24 dB/oct OTA-saturated resonant filter, 6-oscillator cross-FM Chladni bronze hats,
 *   2-mode Bessel snare shell + dual-band snare wires, and delay-compensated Volca resonator comb on rims/cowbells.
 */
object FmDrumSynth {
    const val SAMPLE_RATE = 48000
    private const val TWO_PI = 2.0 * PI
    private const val HALF_PI = 0.5 * PI
    private const val TRANSIENT_INDEX_GAIN = 0.65
    private const val TRANSIENT_FB_GAIN = 0.35

    private fun evalOperatorWave(phase: Double, wf: FmOperatorWaveform, freqNorm: Double): Double {
        return when (wf) {
            FmOperatorWaveform.SINE -> SynthAudioCommon.fastSinRad(phase)
            FmOperatorWaveform.HALF_SINE -> {
                val s = SynthAudioCommon.fastSinRad(phase)
                val eps = (0.002 + freqNorm * 0.65).coerceIn(0.002, 0.16)
                val rectified = 0.5 * (s + sqrt(s * s + eps * eps))
                val e2 = eps * eps
                val mean = 0.3183098861837907 * (1.0 + 0.5 * e2 * (ln(4.0 / eps) - 0.5 + 0.125 * e2))
                (rectified - mean) * 1.48
            }
            FmOperatorWaveform.ABS_SINE -> {
                val s = SynthAudioCommon.fastSinRad(phase)
                val eps = (0.002 + freqNorm * 0.70).coerceIn(0.002, 0.18)
                val e2 = eps * eps
                val mean = 0.6366197723675814 * (1.0 + 0.5 * e2 * (ln(4.0 / eps) - 0.5 + 0.125 * e2))
                (sqrt(s * s + eps * eps) - mean) * 1.65
            }
            FmOperatorWaveform.FEEDBACK_SAW -> {
                val s1 = SynthAudioCommon.fastSinRad(phase)
                if (freqNorm >= 0.22) return s1 * 0.78
                val c1 = SynthAudioCommon.fastSinRad(phase + HALF_PI)
                val s2 = 2.0 * s1 * c1
                var sum = s1 + s2 * (0.5 * ((0.44 - freqNorm * 2.0) * 12.5).coerceIn(0.0, 1.0))
                if (freqNorm < 0.1466667) {
                    val c2 = 2.0 * c1 * c1 - 1.0
                    val s3 = s2 * c1 + c2 * s1
                    sum += s3 * (0.3333333333333333 * ((0.44 - freqNorm * 3.0) * 12.5).coerceIn(0.0, 1.0))
                    if (freqNorm < 0.11) {
                        val s4 = 2.0 * s2 * c2
                        sum += s4 * (0.25 * ((0.44 - freqNorm * 4.0) * 12.5).coerceIn(0.0, 1.0))
                        if (freqNorm < 0.088) {
                            val c4 = 2.0 * c2 * c2 - 1.0
                            val s5 = s4 * c1 + c4 * s1
                            sum += s5 * (0.20 * ((0.44 - freqNorm * 5.0) * 12.5).coerceIn(0.0, 1.0))
                            if (freqNorm < 0.0733333) {
                                val c3 = c2 * c1 - s2 * s1
                                val s6 = 2.0 * s3 * c3
                                sum += s6 * (0.16666666666666666 * ((0.44 - freqNorm * 6.0) * 12.5).coerceIn(0.0, 1.0))
                            }
                        }
                    }
                }
                sum * 0.78
            }
        }
    }

    private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
        (if (isFinite()) this else fallback).coerceIn(min, max)

    fun resolveGenre(genre: FmDrumGenre, random: Random = Random.Default): FmDrumGenre {
        if (genre != FmDrumGenre.ANY) return genre
        val candidates = FmDrumGenre.entries.filter { it != FmDrumGenre.ANY }
        return candidates[random.nextInt(candidates.size)]
    }

    /**
     * Generates a single genre- and voice-aware 4-op [FmDrumPatch] with multi-archetype variation
     * (algorithms, TX81Z waveforms, fixed vs ratio modulators, and transient shaping).
     */
    fun randomPatch(
        voice: DrumVoice,
        genre: FmDrumGenre = FmDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default
    ): FmDrumPatch {
        val targetGenre = resolveGenre(genre, random)
        val kit = generateRandomFmKit(
            genre = targetGenre,
            rootNote = rootNote,
            scale = scale,
            random = random,
            activePadIndices = emptySet()
        )
        val matching = kit.mapNotNull { it.fmPatch }.filter { it.voice == voice }
        if (matching.isNotEmpty()) {
            return matching[random.nextInt(matching.size)]
        }
        return generateRandomFmKit(
            genre = targetGenre,
            rootNote = rootNote,
            scale = scale,
            random = random,
            activePadIndices = emptySet()
        ).first().fmPatch!!
    }

    /** Four-operator hardware-modeled FM drum renderer at adaptive 2x/4x rate to 48 kHz PCM. */
    fun render(patch: FmDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = fmCancellation(checkCancelled)
        checked()
        if (velocity <= 0 || patch.level.bounded(0.85f, 0f, 1f) <= 0f) {
            checked()
            return ShortArray(SAMPLE_RATE / 10)
        }
        return FmSession(patch, velocity, checked).execute()
    }

    private class FmSession(
        private val patch: FmDrumPatch,
        velocity: Int,
        private val checked: () -> Unit
    ) {
        val random = FastAudioRng(patch.seed.toLong() xor 0x3C6EF372FE94F82BUL.toLong())
        val clapRandom = FastAudioRng(patch.seed.toLong() xor 0x13198A2E03707344L)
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
        // Authentic DX7 2-sample averaged feedback up to 1.60 rad (coherent sawtooth & metallic grit)
        val feedback = patch.feedback.bounded(0f, 0f, 1f).toDouble() * 1.60
        val fbDecaySec = patch.fbDecayMs.bounded(38f, 4f, 600f) / 1000.0
        val modAttackSec = patch.modAttackMs.bounded(0f, 0f, 60f) / 1000.0
        val pitchSweepSemi = patch.pitchSweepSemi.bounded(0f, -24f, 42f).toDouble()
        val pitchDecaySec = patch.pitchDecayMs.bounded(20f, 1f, 300f) / 1000.0
        val noiseMix = patch.noiseMix.bounded(0f, 0f, 1f).toDouble()
        val noiseDecaySec = if (patch.noiseDecayMs <= 0f) decaySec else patch.noiseDecayMs.bounded(120f, 5f, 1400f) / 1000.0
        val noiseHpHz = patch.noiseHpHz.bounded(2200f, 300f, 14000f).toDouble()
        val explicitDetuneCents = patch.opDetuneCents.bounded(0f, 0f, 35f).toDouble()
        val explicitTransBoost = patch.transientIndexBoost.bounded(0f, 0f, 1f).toDouble()

        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.3)
        // DX7 Keyboard Level Scaling (KLS) + Deep Velocity-to-Index Scaling + Velocity-Coupled Feedback
        val kls = (440.0 / carrierHz.coerceIn(110.0, 3500.0)).pow(0.14).coerceIn(0.76, 1.0)
        val velModScale = (0.42 + 0.58 * dynamic.pow(1.15)) * kls
        val modRateScale = (1.18 - 0.18 * dynamic).coerceIn(0.95, 1.18)
        val fbVelScale = 0.50 + 0.50 * dynamic
        val baseCutoff = patch.toneHz.bounded(9500f, 400f, 18000f) * (0.72 + 0.28 * dynamic)
        val resonanceQ = patch.resonance.bounded(0.707f, 0.5f, 8.0f).toDouble()
        val filterEnvSemi = patch.filterEnvSemi.bounded(0f, -36f, 48f).toDouble()
        val filterDecaySec = patch.filterDecayMs.bounded(60f, 5f, 800f) / 1000.0
        val drive = patch.drive.bounded(0f, 0f, 1f).toDouble()
        val attackSeconds = (patch.attackMs.bounded(0.6f, 0.1f, 30f) / 1000.0) *
            (1.0 + (1.0 - dynamic) * 1.5)
        val invAttackSeconds = 1.0 / attackSeconds
        val level = patch.level.bounded(0.85f, 0f, 1f)

        val transientPunch = patch.transientPunch.bounded(0f, -1f, 1f)
        val chordSteps = normalizedFmChordSteps(patch.chordSemitones)
        val chordMultipliers = (if (chordSteps.isEmpty()) listOf(0) else chordSteps)
            .map { FmPitchRatio.at(it.toDouble()) }.toDoubleArray()
        val effMod1Idx = mod1Index * velModScale
        val effMod2Idx = mod2Index * velModScale
        val effOp4Idx = op4Index * velModScale
        val effFeedback = feedback * fbVelScale
        val isClap = patch.voice == DrumVoice.CLAP
        val isSnare = patch.voice == DrumVoice.SNARE
        val isCowbell = patch.voice == DrumVoice.COWBELL
        val isRim = patch.voice == DrumVoice.RIMSHOT
        val isHat = patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT
        val useResComb = isRim || isCowbell
        val op3Active = effMod2Idx > 0.0 ||
            (patch.algorithm == FmAlgorithm.Y_BRANCH_3_TO_12 && effMod1Idx > 0.0) ||
            isHat
        val oversample = if ((patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.55) ||
            (effMod1Idx + effMod2Idx + effOp4Idx) > 4.2 ||
            (op3Active && effFeedback > 0.55)
        ) 4 else 2
        val oversampleMask = oversample - 1
        val oversampleShift = if (oversample == 4) 2 else 1
        val renderRate = SAMPLE_RATE * oversample

        // Yamaha OPN2 / DX7 DT1 micro-detune multipliers (strictly 1.0 on KICK fundamental)
        val effDetuneCents = if (explicitDetuneCents > 0.0) {
            explicitDetuneCents
        } else if (patch.voice != DrumVoice.KICK && patch.algorithm in setOf(
                FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.RING_MOD_12_3
            )
        ) {
            3.5
        } else 0.0
        val op2DetuneMult = 2.0.pow(effDetuneCents / 1200.0)
        val op3DetuneMult = 2.0.pow((-0.72 * effDetuneCents) / 1200.0)
        val op4DetuneMult = 2.0.pow((1.35 * effDetuneCents) / 1200.0)

        // Elektron Digitone fast transient knock boost (velocity-coupled; disabled when modAttackMs > 0 so bloom stays pure)
        val effTransientBoost = if (modAttackSec > 0.0) {
            0.0
        } else if (explicitTransBoost > 0.0) {
            explicitTransBoost * (0.35 + 0.65 * dynamic)
        } else if (patch.voice in setOf(DrumVoice.KICK, DrumVoice.TOM, DrumVoice.RIMSHOT)) {
            0.22 * dynamic
        } else 0.0

        val topDecay = when (patch.algorithm) {
            FmAlgorithm.DUAL_CARRIER_1_2 -> if (effMod1Idx > 0.0) mod1DecaySec * modRateScale else 0.0
            FmAlgorithm.Y_BRANCH_3_TO_12 -> mod2DecaySec * modRateScale
            else -> 0.0
        }
        val useMetallicEr = patch.voice == DrumVoice.CYMBAL ||
            patch.voice == DrumVoice.COWBELL ||
            (patch.voice == DrumVoice.PERC && carrierHz > 360.0 && decaySec > 0.22)
        val bellDecay = if (patch.articulation == VoiceArticulation.RIDE) (decaySec * 0.55).coerceIn(0.10, 0.28) else 0.0
        val tailDecay = maxOf(decaySec, topDecay, if (noiseMix > 0.0) noiseDecaySec else 0.0, bellDecay)
        val lastEvent = maxOf(
            if (isClap) 0.037 else 0.0,
            if (useMetallicEr) 0.006 else 0.0,
            if (useResComb) 0.012 else 0.0,
            modAttackSec,
            when (patch.articulation) {
                VoiceArticulation.FORWARD -> decaySec * 0.16
                VoiceArticulation.BACKWARD -> decaySec * 0.48
                else -> 0.0
            }
        )
        val tail = PercussionRenderTail(SAMPLE_RATE, tailDecay, lastEvent, maximumSeconds = 16.0)
        val length = tail.maxFrames
        val pcm = ShortArray(length)
        var frames = length

        val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decaySec)
        val dt = 1.0 / renderRate
        val controlDt = dt * oversample
        val carrierStep = exp(-dt / decaySec.coerceAtLeast(1e-5))
        val openHatFastStep = exp(-dt / 0.024)
        val cowbellFastStep = exp(-dt / 0.016)
        val mod1Step = exp(-dt / (mod1DecaySec * modRateScale).coerceAtLeast(1e-5))
        val mod2Step = exp(-dt / (mod2DecaySec * modRateScale).coerceAtLeast(1e-5))
        val op4Step = exp(-dt / (op4DecaySec * modRateScale).coerceAtLeast(1e-5))
        val fbStep = exp(-dt / (fbDecaySec * modRateScale).coerceAtLeast(1e-5))
        val fastModStep = exp(-dt / 0.0045)
        val fastModSlopeStep = exp(-dt / 0.014)
        val useDualSlopeMod = patch.voice in setOf(DrumVoice.KICK, DrumVoice.TOM, DrumVoice.PERC, DrumVoice.COWBELL)
        val modAtkStep = if (modAttackSec > 0.0) exp(-dt / (modAttackSec * 0.35).coerceAtLeast(1e-5)) else 0.0
        val noiseStep = exp(-dt / noiseDecaySec.coerceAtLeast(1e-5))
        val useVintagePreEmph = patch.vintageMode != VintageMode.CLEAN_16BIT
        val vintagePreAlpha = 1.0 - exp(-TWO_PI * 3800.0 / renderRate)
        var vintagePreLp = 0.0

        // Control-rate (48 kHz) exponential steps for dual-stage pitch & filter envelopes
        val pitchControlStep = exp(-controlDt / pitchDecaySec.coerceAtLeast(1e-5))
        val fastPitchControlStep = exp(-controlDt / 0.0032)
        val filterControlStep = exp(-controlDt / filterDecaySec.coerceAtLeast(1e-5))
        val kickWhipSemi = if ((patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM) && pitchSweepSemi > 6.0) {
            minOf(10.0, pitchSweepSemi * 0.30) * dynamic
        } else 0.0
        val kickClickHz = (baseCutoff * 0.72).coerceIn(1400.0, 3200.0)
        val stickSnapGain = 0.22 * (0.35 + 0.65 * dynamic)

        var carrierEnv = 1.0
        var openHatFastEnv = 1.0
        var cowbellFastEnv = 1.0
        var mod1Env = 1.0
        var mod2Env = 1.0
        var op4Env = 1.0
        var fbEnv = 1.0
        var fastModEnv = 1.0
        var fastModSlopeEnv = 1.0
        var modAtkEnv = if (modAttackSec > 0.0) 1.0 else 0.0
        var pitchEnv = 1.0
        var fastPitchEnv = 1.0
        var filterEnv = 1.0
        var noiseEnv = 1.0

        val startPhaseRad = ((patch.phaseStartDeg.bounded(0f, 0f, 360f) % 360f) * (PI / 180.0))
        val chordCount = chordMultipliers.size
        val chordNorm = 1.0 / sqrt(chordCount.toDouble())

        val op1Phases = DoubleArray(chordCount) { startPhaseRad }
        val op2Phases = DoubleArray(chordCount)
        val op3Phases = DoubleArray(chordCount)
        val op4Phases = DoubleArray(chordCount)
        val fbPrev1 = DoubleArray(chordCount)
        val fbPrev2 = DoubleArray(chordCount)

        val hpAlpha = 1.0 - exp(-TWO_PI * noiseHpHz / renderRate)
        var lowNoise = 0.0

        // Dual-stage 24 dB/oct Elektron Digitone multimode resonant filter when resonance or sweep is active
        val use24DbFilter = resonanceQ > 1.65 || abs(filterEnvSemi) > 8.0
        val resonantSvf1 = ResonantSvf(baseCutoff, resonanceQ, renderRate)
        val resonantSvf2 = if (use24DbFilter) ResonantSvf((baseCutoff * 1.15).coerceAtMost(18000.0), 0.78, renderRate) else null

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

        val isShaker = patch.voice == DrumVoice.SHAKER
        val isTom = patch.voice == DrumVoice.TOM
        val shakerPeakSec = (noiseDecaySec * 0.30).coerceAtLeast(0.010)
        val hatFmHpf = if (isHat || patch.voice == DrumVoice.CYMBAL || isShaker) {
            val hpfHz = when {
                isShaker -> 3200.0
                patch.voice == DrumVoice.CYMBAL -> 2400.0
                else -> 3600.0
            }
            ResonantSvf(hpfHz, 0.85, renderRate)
        } else null
        val hatFmHpf2 = if (isHat) ResonantSvf(3800.0, 0.95, renderRate) else null
        val hatBronzeBpf = if (isHat) ResonantSvf(7600.0, 1.35, renderRate) else null
        val hatAirHpf = if (isHat || patch.voice == DrumVoice.CYMBAL || isShaker) ResonantSvf(7400.0, 1.0, renderRate) else null
        // 6-oscillator Chladni bronze cross-FM network for authentic FM hats
        val hatClusterPhases = if (isHat) DoubleArray(6) { random.nextUnitDouble() * TWO_PI } else null
        val clapBpf1 = if (isClap) ResonantSvf((carrierHz * 3.6).coerceIn(950.0, 1900.0), 1.65, renderRate) else null
        val clapBpf2 = if (isClap) ResonantSvf((carrierHz * 7.8).coerceIn(2200.0, 3800.0), 1.45, renderRate) else null
        val cowbellHpf = if (isCowbell) ResonantSvf((carrierHz * 0.78).coerceIn(320.0, 520.0), 0.75, renderRate) else null
        val cowbellBpf = if (isCowbell) ResonantSvf((carrierHz * 1.48).coerceIn(680.0, 1900.0), 1.55, renderRate) else null
        val snareFmHpf = if (isSnare) ResonantSvf((carrierHz * 1.85).coerceIn(300.0, 520.0), 0.75, renderRate) else null
        val snareWireBpf = if (isSnare) ResonantSvf((carrierHz * 14.0).coerceIn(2200.0, 4400.0), 1.25, renderRate) else null
        val snareWireAirHpf = if (isSnare) ResonantSvf(5800.0, 1.05, renderRate) else null
        var snareImpactEnv = if (isSnare) 1.0 else 0.0
        val snareImpactControlStep = exp(-controlDt / 0.0055)
        var snareShellPhase = 0.0
        var snareShellEnv = if (isSnare || isTom) 1.0 else 0.0
        val snareShellStep = exp(-dt / (decaySec * (if (isTom) 0.42 else 0.48)).coerceIn(0.032, 0.14))

        // LP-delay-compensated dual-tap fractional-delay Volca waveguide resonator comb (RIMSHOT / COWBELL) + 2-tap metallic ER
        val resCombLpCutoff = if (isRim) 6200.0 else 5200.0
        val resCombFeedback = if (isRim) 0.38 else 0.46
        val resCombLpAlpha = 1.0 - exp(-TWO_PI * resCombLpCutoff / renderRate)
        val resCombLpDelay = (1.0 - resCombLpAlpha) / resCombLpAlpha
        val resCombDelay = (renderRate / carrierHz.coerceIn(280.0, 2400.0) - resCombLpDelay).coerceIn(16.0, 720.0)
        val resCombInt = resCombDelay.toInt()
        val resCombFrac = resCombDelay - resCombInt
        val resCombTap2 = (resCombInt * 0.7071).toInt().coerceIn(8, (resCombInt - 1).coerceAtLeast(8))
        val resCombBuf = if (useResComb) DoubleArray(resCombInt + 4) else null
        var resCombIdx = 0
        var resCombLp = 0.0

        val erTap1 = (0.0031 * renderRate).roundToInt().coerceAtLeast(16)
        val erTap2 = (0.0057 * renderRate).roundToInt().coerceAtLeast(erTap1 + 8)
        val erBuf = if (useMetallicEr) DoubleArray(erTap2 + 8) else null
        var erIdx = 0
        var erLp = 0.0
        val erLpAlpha = 1.0 - exp(-TWO_PI * 6800.0 / renderRate)

        val clapBurstStart = DoubleArray(4) { b ->
            if (isClap && b > 0) {
                (b * 0.0115 + clapRandom.nextDouble(-0.0016, 0.0016)).coerceAtLeast(0.0)
            } else {
                b * 0.0115
            }
        }
        val clapBurstEnv = DoubleArray(4)
        val clapBurstStarted = BooleanArray(4)
        val clapBurstStep = exp(-dt / 0.0042)

        val opGuardWidth = when (opWf) {
            FmOperatorWaveform.SINE, FmOperatorWaveform.FEEDBACK_SAW -> 1.0
            FmOperatorWaveform.HALF_SINE, FmOperatorWaveform.ABS_SINE -> 2.0
        }
        val modBandWidth = when (opWf) {
            FmOperatorWaveform.SINE -> 1.0
            FmOperatorWaveform.HALF_SINE, FmOperatorWaveform.FEEDBACK_SAW -> 1.45
            FmOperatorWaveform.ABS_SINE -> 1.65
        }
        val nyquistCeilingHz = renderRate * 0.44
        val nyquistRampHz = renderRate * 0.10
        private fun fmIndexGuard(carrierFreqHz: Double, modFreqHz: Double, rawIndex: Double): Double {
            if (rawIndex <= 1e-6) return 1.0
            val safeMod = modFreqHz.coerceAtLeast(1.0)
            val headroomHz = nyquistCeilingHz - carrierFreqHz - safeMod
            if (headroomHz <= 0.0) return 0.0
            val maxSafeIndex = headroomHz / (safeMod * 0.65)
            return (maxSafeIndex / rawIndex).coerceIn(0.0, 1.0)
        }
        private fun operatorGuard(frequency: Double): Double =
            ((renderRate * 0.45 - frequency * opGuardWidth) / (renderRate * 0.08)).coerceIn(0.0, 1.0)

        var instHz = carrierHz
        var dPhase1Base = TWO_PI * instHz / renderRate
        var lastSvfCutoff = baseCutoff
        var hatBaseInc = TWO_PI * maxOf(carrierHz, 640.0) / renderRate
        var hatClusterGuard = 1.0

        val freqNorm1 = DoubleArray(chordCount)
        val freqNorm2 = DoubleArray(chordCount)
        val freqNorm3 = DoubleArray(chordCount)
        val freqNorm4 = DoubleArray(chordCount)
        val increments1 = DoubleArray(chordCount)
        val increments2 = DoubleArray(chordCount)
        val increments3 = DoubleArray(chordCount)
        val increments4 = DoubleArray(chordCount)
        val guards1 = DoubleArray(chordCount)
        val guards2 = DoubleArray(chordCount)
        val guards3 = DoubleArray(chordCount)
        val guards4 = DoubleArray(chordCount)
        val feedbackGuards = DoubleArray(chordCount)
        val fbModBoosts = DoubleArray(chordCount) { 1.0 }
        val fbCarrierBoosts = DoubleArray(chordCount) { 1.0 }
        val carrierGuards = DoubleArray(chordCount)
        val operator2Guards = DoubleArray(chordCount)
        val op2CarrierGuards = DoubleArray(chordCount)
        val ringGuards = DoubleArray(chordCount)
        var guardedModulation = false
        var anyCarrierGuarded = false
        val headroomScale = 0.72 / (1.0 + maxOf(0.0, transientPunch.toDouble()) * 0.48)
        var clapBurstGate = 1.0

        private fun wrapPhase(p: Double): Double =
            if (p < TWO_PI) p else if (p < 2.0 * TWO_PI) p - TWO_PI else p % TWO_PI

        fun execute(): ShortArray {
            for (i in 0 until length * oversample) {
                if ((i and 1023) == 0) checked()
                val t = i * dt

                if ((i and oversampleMask) == 0) updateControlStep()
                if (isSnare || isTom) snareShellPhase = wrapPhase(snareShellPhase + dPhase1Base * 1.593)
                val fmSignal = stepFmAndShaping(t)
                val rawMixed = stepNoiseAndClicks(t, fmSignal)

                val stage1 = resonantSvf1.process(rawMixed)
                val filterOutput = if (resonantSvf2 != null) {
                    resonantSvf2.process(FastDspMath.fastTanh(stage1 * 1.12) / 1.12)
                } else stage1

                val erOut = if (erBuf != null) {
                    val erSize = erBuf.size
                    var t1 = erIdx - erTap1
                    if (t1 < 0) t1 += erSize
                    var t2 = erIdx - erTap2
                    if (t2 < 0) t2 += erSize
                    val tapSum = erBuf[t1] * 0.62 - erBuf[t2] * 0.38
                    erLp += erLpAlpha * (tapSum - erLp)
                    erBuf[erIdx] = filterOutput
                    if (++erIdx == erSize) erIdx = 0
                    filterOutput + erLp * 0.15
                } else filterOutput

                val preChain = if (useVintagePreEmph) {
                    vintagePreLp += vintagePreAlpha * (erOut - vintagePreLp)
                    erOut + (erOut - vintagePreLp) * 0.22
                } else erOut
                val frame = i ushr oversampleShift
                val attack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * t * invAttackSeconds)) else 1.0
                val release = tail.fade(frame)
                val punch = SynthAudioCommon.transientMultiplier(t, transientPunch, 0.015, 0f)
                if (postChain.step(i, voiceRefinement.process(preChain, t, instHz) * headroomScale, attack * release * level * velGain * punch)) {
                    val limited = postChain.outputSample
                    pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                    val sweepPending = anyCarrierGuarded && abs(pitchSweepSemi) * pitchEnv > 0.01
                    val fmAlive = carrierEnv > 1e-4 ||
                        (patch.algorithm == FmAlgorithm.DUAL_CARRIER_1_2 && effMod1Idx > 0.0 && mod1Env > 1e-4) ||
                        (patch.algorithm == FmAlgorithm.Y_BRANCH_3_TO_12 && mod2Env > 1e-4)
                    if (tail.shouldStop(frame, pcm[frame]) && !sweepPending && !(guardedModulation && fmAlive)) {
                        frames = frame + 1
                        break
                    }
                }

                carrierEnv *= carrierStep
                openHatFastEnv *= openHatFastStep
                cowbellFastEnv *= cowbellFastStep
                if (isSnare || isTom) snareShellEnv *= snareShellStep
                mod1Env *= mod1Step
                mod2Env *= mod2Step
                op4Env *= op4Step
                fbEnv *= fbStep
                fastModEnv *= fastModStep
                fastModSlopeEnv *= fastModSlopeStep
                if (modAtkEnv > 0.0) modAtkEnv *= modAtkStep
                noiseEnv *= noiseStep
            }

            val result = tail.finish(pcm, frames)
            checked()
            return result
        }

        private fun updateControlStep() {
            val totalSemi = pitchSweepSemi * pitchEnv + kickWhipSemi * fastPitchEnv
            val pitchMult = FmPitchRatio.at(totalSemi)
            pitchEnv *= pitchControlStep
            fastPitchEnv *= fastPitchControlStep
            if (isSnare) snareImpactEnv *= snareImpactControlStep

            instHz = (carrierHz * pitchMult).coerceIn(20.0, 20000.0)
            dPhase1Base = TWO_PI * instHz / renderRate

            if (filterEnvSemi != 0.0) {
                val fMult = FmPitchRatio.at(filterEnvSemi * filterEnv)
                filterEnv *= filterControlStep
                val targetCut = (baseCutoff * fMult).coerceIn(120.0, 18000.0)
                if (abs(targetCut - lastSvfCutoff) > maxOf(1.0, lastSvfCutoff * 0.004)) {
                    resonantSvf1.setCutoff(targetCut)
                    resonantSvf2?.setCutoff((targetCut * 1.15).coerceAtMost(18000.0))
                    lastSvfCutoff = targetCut
                }
            }
            if (hatClusterPhases != null) {
                val hatBaseHz = maxOf(instHz, 640.0)
                hatBaseInc = TWO_PI * hatBaseHz / renderRate
                hatClusterGuard = ((renderRate * 0.36 - hatBaseHz * 3.241) / (renderRate * 0.08)).coerceIn(0.0, 1.0)
            }
            guardedModulation = false
            anyCarrierGuarded = false
            val bloom = 1.0 - modAtkEnv
            val transientScale = 1.0 + effTransientBoost * TRANSIENT_INDEX_GAIN * fastModEnv
            val fbTransientScale = 1.0 + effTransientBoost * TRANSIENT_FB_GAIN * fastModEnv
            val index1 = effMod1Idx * mod1Env * bloom * transientScale
            val index2 = effMod2Idx * mod2Env * bloom
            val index4 = effOp4Idx * op4Env * bloom
            val rawFbDrive = effFeedback * fbEnv * fbTransientScale
            val hasTransientShear = !isHat && patch.voice != DrumVoice.CYMBAL && patch.voice != DrumVoice.SHAKER
            val shear2 = if (hasTransientShear) 1.0 + 0.14 * effTransientBoost * fastPitchEnv else 1.0
            val shear3 = if (hasTransientShear) 1.0 + 0.22 * effTransientBoost * fastPitchEnv else 1.0
            for (v in 0 until chordCount) {
                val f1 = instHz * chordMultipliers[v]
                val f2 = (if (mod1FixedHz > 0.0) mod1FixedHz else f1 * mod1Ratio * shear2) * op2DetuneMult
                val f3 = (if (mod2FixedHz > 0.0) mod2FixedHz else f1 * mod2Ratio * shear3) * op3DetuneMult
                val f4 = (f1 * op4Ratio) * op4DetuneMult
                freqNorm1[v] = f1 / renderRate
                freqNorm2[v] = f2 / renderRate
                freqNorm3[v] = f3 / renderRate
                freqNorm4[v] = f4 / renderRate
                increments1[v] = TWO_PI * f1 / renderRate
                increments2[v] = TWO_PI * f2 / renderRate
                increments3[v] = TWO_PI * f3 / renderRate
                increments4[v] = TWO_PI * f4 / renderRate
                val op2Guard = operatorGuard(f2)
                operator2Guards[v] = op2Guard
                op2CarrierGuards[v] = op2Guard * ((23000.0 - f2) / 3000.0).coerceIn(0.0, 1.0)
                guards3[v] = operatorGuard(f3)
                guards4[v] = operatorGuard(f4) * fmIndexGuard(f3, f4 * modBandWidth, index4)

                val fbGuard = fmIndexGuard(f3, f3 * modBandWidth * 1.5, rawFbDrive * 1.8)
                feedbackGuards[v] = fbGuard
                val fbDriveSafe = rawFbDrive * fbGuard
                val fbModBoost = (1.0 + 1.45 * fbDriveSafe).coerceAtMost(3.0)
                val fbCarrierBoost = (1.0 + 0.75 * fbDriveSafe).coerceAtMost(2.1)
                fbModBoosts[v] = fbModBoost
                fbCarrierBoosts[v] = fbCarrierBoost

                val effIndex2 = index2 * fbModBoost
                val mod2Target = when (patch.algorithm) {
                    FmAlgorithm.PARALLEL_23_1 -> f1
                    FmAlgorithm.DUAL_CARRIER_1_2 -> f2
                    else -> maxOf(f1, f2)
                }
                val g2 = fmIndexGuard(mod2Target, f3 * modBandWidth, effIndex2 + index4 * 0.5)
                guards2[v] = g2

                val g1 = when (patch.algorithm) {
                    FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.RING_MOD_12_3 -> 1.0
                    FmAlgorithm.Y_BRANCH_3_TO_12 -> fmIndexGuard(f1, f3 * modBandWidth, index1 * fbCarrierBoost + index4 * 0.5)
                    FmAlgorithm.SERIAL_3_2_1 -> {
                        val op2EffModHz = f2 * modBandWidth + f3 * minOf(effIndex2 * g2, 4.0) * 0.25
                        fmIndexGuard(f1, op2EffModHz, index1 * fbCarrierBoost)
                    }
                    FmAlgorithm.PARALLEL_23_1 -> fmIndexGuard(f1, f2 * modBandWidth, index1 + effIndex2 * g2 * 0.5)
                }
                guards1[v] = g1

                if ((g1 < 1.0 && index1 > 0.01) || (g2 < 1.0 && effIndex2 > 0.01) ||
                    (guards4[v] < 1.0 && index4 > 0.01) || (fbGuard < 1.0 && rawFbDrive > 0.01)
                ) guardedModulation = true

                val cg = ((23000.0 - f1) / 3000.0).coerceIn(0.0, 1.0)
                carrierGuards[v] = cg
                if (cg < 1.0) anyCarrierGuarded = true

                val rg = ((nyquistCeilingHz - (f1 + f2 * opGuardWidth + f3 * effIndex2 * g2 * 0.35)) / nyquistRampHz).coerceIn(0.0, 1.0)
                ringGuards[v] = rg
                if (patch.algorithm == FmAlgorithm.RING_MOD_12_3 && rg < 1.0 && index1 > 0.01) guardedModulation = true
            }
        }

        private fun stepFmAndShaping(t: Double): Double {
            val modBloom = 1.0 - modAtkEnv
            val transientScale = 1.0 + effTransientBoost * TRANSIENT_INDEX_GAIN * fastModEnv
            val fbTransientScale = 1.0 + effTransientBoost * TRANSIENT_FB_GAIN * fastModEnv
            var fmSignal = 0.0
            val voiceFmEnv = when (patch.voice) {
                DrumVoice.OPEN_HAT -> openHatFastEnv * 0.30 + carrierEnv * 0.70
                DrumVoice.COWBELL -> cowbellFastEnv * 0.38 + carrierEnv * 0.62
                DrumVoice.SHAKER -> {
                    val x = t / shakerPeakSec
                    val swell = if (x > 0.0) x * (0.35 + 0.65 * sqrt(x)) * exp(1.35 * (1.0 - x)) else 0.0
                    swell.coerceIn(0.0, 1.0)
                }
                else -> carrierEnv
            }
            for (v in 0 until chordCount) {
                val nyquistMod1 = effMod1Idx * guards1[v] * transientScale
                val nyquistMod2 = effMod2Idx * guards2[v] * fbModBoosts[v]
                val nyquistOp4 = effOp4Idx * guards4[v]
                val nyquistFb = effFeedback * feedbackGuards[v] * fbTransientScale
                val fbCarrierBoost = fbCarrierBoosts[v]
                val carrierGuard = carrierGuards[v]
                val fn1 = freqNorm1[v]
                val fn2 = freqNorm2[v]
                val fn3 = freqNorm3[v]
                val fn4 = freqNorm4[v]
                val dPhase1 = increments1[v]
                val dPhase2 = increments2[v]
                val dPhase3 = increments3[v]
                val dPhase4 = if (effOp4Idx > 0.0) increments4[v] else 0.0

                val p1 = wrapPhase(op1Phases[v] + dPhase1)
                val p2 = wrapPhase(op2Phases[v] + dPhase2)
                val p3 = wrapPhase(op3Phases[v] + dPhase3)
                val p4 = wrapPhase(op4Phases[v] + dPhase4)
                op1Phases[v] = p1
                op2Phases[v] = p2
                op3Phases[v] = p3
                op4Phases[v] = p4

                val op4Out = if (nyquistOp4 > 0.0 && op4Env > 1e-5) evalOperatorWave(p4, opWf, fn4) * nyquistOp4 * op4Env else 0.0

                // Op3 with DX7 2-sample averaged self-feedback + optional Op4 cascade
                val fbAvg = 0.5 * (fbPrev1[v] + fbPrev2[v])
                val fbDrive = nyquistFb * fbEnv
                val op3Out = evalOperatorWave(p3 + fbDrive * fbAvg + op4Out * modBloom, opWf, fn3) * guards3[v]
                fbPrev2[v] = fbPrev1[v]
                fbPrev1[v] = op3Out

                val effMod1Env = if (useDualSlopeMod) (0.55 * fastModSlopeEnv + 0.45 * mod1Env) else mod1Env
                fmSignal += (when (patch.algorithm) {
                    FmAlgorithm.SERIAL_3_2_1 -> {
                        val op2Out = evalOperatorWave(p2 + nyquistMod2 * mod2Env * modBloom * op3Out, opWf, fn2) * operator2Guards[v]
                        evalOperatorWave(p1 + nyquistMod1 * fbCarrierBoost * effMod1Env * modBloom * op2Out, opWf, fn1) * voiceFmEnv
                    }
                    FmAlgorithm.PARALLEL_23_1 -> {
                        val op2Out = evalOperatorWave(p2, opWf, fn2) * operator2Guards[v]
                        val modSum = (nyquistMod1 * effMod1Env * op2Out + nyquistMod2 * mod2Env * op3Out) * modBloom
                        evalOperatorWave(p1 + modSum, opWf, fn1) * voiceFmEnv
                    }
                    FmAlgorithm.DUAL_CARRIER_1_2 -> {
                        val body = evalOperatorWave(p1, opWf, fn1) * voiceFmEnv * 0.78
                        val topIndex = nyquistMod1 * modBloom / 3.5
                        val topGain = 1.35 * topIndex / (0.72 + topIndex) * op2CarrierGuards[v]
                        val topEnv = effMod1Env * (if (patch.voice == DrumVoice.KICK) 0.34 else 0.45)
                        val topOp2 = evalOperatorWave(p2 + (nyquistMod2 * mod2Env * op3Out) * modBloom, opWf, fn2) *
                            topEnv * topGain
                        body + topOp2
                    }
                    FmAlgorithm.Y_BRANCH_3_TO_12 -> {
                        val subBody = evalOperatorWave(p1 + nyquistMod1 * fbCarrierBoost * effMod1Env * modBloom * op3Out, opWf, fn1) * voiceFmEnv * 0.76
                        val topEdge = evalOperatorWave(p2 + (nyquistMod2 * mod2Env * op3Out) * modBloom, opWf, fn2) *
                            (voiceFmEnv * 0.35 + mod2Env * 0.65) * 0.44 * op2CarrierGuards[v]
                        subBody + topEdge
                    }
                    FmAlgorithm.RING_MOD_12_3 -> {
                        val op3Mod = op3Out * (nyquistMod2 * 0.45 * mod2Env * modBloom)
                        val carrier = evalOperatorWave(p1 + op3Mod, opWf, fn1)
                        val ring = evalOperatorWave(p1 + op3Mod * 0.35, opWf, fn1) *
                            evalOperatorWave(p2 - op3Mod * 0.65, opWf, fn2) * operator2Guards[v]
                        val ringDrive = nyquistMod1 * mod1Env * modBloom * 0.32
                        val ringAmount = 0.88 * ringDrive / (0.85 + ringDrive) * ringGuards[v]
                        (carrier * (1.0 - ringAmount) + ring * ringAmount) * voiceFmEnv * 0.90
                    }
                }) * carrierGuard
            }
            fmSignal *= chordNorm

            // 6-Oscillator Chladni Bronze Cross-FM Network for CLOSED_HAT / OPEN_HAT
            if (hatClusterPhases != null) {
                val baseInc = hatBaseInc
                val rShift1 = ((mod1Ratio - 3.0) * 0.04).coerceIn(-0.08, 0.12)
                val rShift2 = ((mod2Ratio - 6.5) * 0.03).coerceIn(-0.10, 0.14)
                val c0 = wrapPhase(hatClusterPhases[0] + baseInc * 1.000)
                val c1 = wrapPhase(hatClusterPhases[1] + baseInc * (1.342 + rShift1 * 0.5))
                val c2 = wrapPhase(hatClusterPhases[2] + baseInc * (1.665 + rShift1))
                val c3 = wrapPhase(hatClusterPhases[3] + baseInc * (2.138 + rShift2 * 0.6))
                val c4 = wrapPhase(hatClusterPhases[4] + baseInc * (2.664 + rShift2))
                val c5 = wrapPhase(hatClusterPhases[5] + baseInc * 3.241)
                hatClusterPhases[0] = c0; hatClusterPhases[1] = c1; hatClusterPhases[2] = c2
                hatClusterPhases[3] = c3; hatClusterPhases[4] = c4; hatClusterPhases[5] = c5
                val pm = fbPrev1[0] * modBloom * (effMod2Idx * guards2[0] * mod2Env * 0.24 + effFeedback * feedbackGuards[0] * fbEnv * 0.42).coerceAtMost(2.5)
                val s0 = SynthAudioCommon.fastSinRad(c0 + pm)
                val s1 = SynthAudioCommon.fastSinRad(c1 - pm * 0.85)
                val cluster = (
                    s0 + s1 +
                        SynthAudioCommon.fastSinRad(c2 + s0 * 1.35 + pm * 0.65) +
                        SynthAudioCommon.fastSinRad(c3 - s1 * 1.15) +
                        SynthAudioCommon.fastSinRad(c4 + s0 * 0.95 - s1 * 0.75) +
                        SynthAudioCommon.fastSinRad(c5 - s0 * 1.10 + pm * 0.45)
                    ) * (1.0 / 6.0) * voiceFmEnv
                val openShimmer = if (patch.voice == DrumVoice.OPEN_HAT) (1.0 + 0.16 * SynthAudioCommon.fastSinRad(TWO_PI * 7.4 * t)) else 1.0
                val clusterMix = 0.56 * hatClusterGuard
                fmSignal = (fmSignal * (1.0 - 0.44 * hatClusterGuard) + cluster * clusterMix) * openShimmer
            }

            if (hatFmHpf != null) {
                val hp1 = hatFmHpf.processHighPass(fmSignal)
                val hp2 = hatFmHpf2?.processHighPass(hp1) ?: hp1
                val bronze = hatBronzeBpf?.processBandPass(hp2) ?: 0.0
                fmSignal = hp2 * 1.18 + bronze * 0.42
            } else if (cowbellBpf != null) {
                val hpCow = cowbellHpf?.processHighPass(fmSignal) ?: fmSignal
                fmSignal = cowbellBpf.processBandPass(hpCow) * 0.78 + hpCow * 0.52
            } else if (snareFmHpf != null) {
                // Phase-coherent 2-mode Bessel drumhead fundamental (J01 + J11=1.593) + high-passed chaotic FM wire sidebands
                val shellPm = 0.58 * SynthAudioCommon.fastSinRad(op2Phases[0]) * snareShellEnv
                val snareShell = (SynthAudioCommon.fastSinRad(op1Phases[0] + shellPm) * 0.76 +
                    SynthAudioCommon.fastSinRad(snareShellPhase + shellPm * 0.65) * 0.26 * mod1Env) * snareShellEnv * carrierGuards[0]
                val hpWires = snareFmHpf.processHighPass(fmSignal)
                val fmWires = hpWires * 0.74 + fmSignal * 0.26
                fmSignal = snareShell * 0.54 + fmWires * 0.72
            } else if (isTom) {
                // Phase-coherent 1.593x Bessel second drumhead mode for rounder acoustic-FM toms
                val tomMode11 = SynthAudioCommon.fastSinRad(snareShellPhase) * 0.16 * snareShellEnv * carrierGuards[0]
                fmSignal = fmSignal * 0.90 + tomMode11
            }

            // Delay-compensated dual-tap Volca-style physical waveguide resonator comb on RIMSHOT / COWBELL
            if (resCombBuf != null) {
                val bufSize = resCombBuf.size
                var r0 = resCombIdx - resCombInt
                if (r0 < 0) r0 += bufSize
                var r1 = r0 - 1
                if (r1 < 0) r1 += bufSize
                var r2 = resCombIdx - resCombTap2
                if (r2 < 0) r2 += bufSize
                val delayed1 = resCombBuf[r0] * (1.0 - resCombFrac) + resCombBuf[r1] * resCombFrac
                val delayed = delayed1 * 0.74 - resCombBuf[r2] * 0.26
                resCombLp += resCombLpAlpha * (delayed - resCombLp)
                resCombBuf[resCombIdx] = (fmSignal + resCombLp * resCombFeedback).coerceIn(-2.0, 2.0)
                if (++resCombIdx == bufSize) resCombIdx = 0
                fmSignal = fmSignal * 0.80 + resCombLp * 0.28
            }
            return fmSignal
        }

        private fun stepNoiseAndClicks(t: Double, fmSignal: Double): Double {
            clapBurstGate = 1.0
            val nEnv = if (isClap) {
                var bursts = 0.0
                for (b in 0..3) {
                    if (t >= clapBurstStart[b]) {
                        if (!clapBurstStarted[b]) {
                            clapBurstStarted[b] = true
                            clapBurstEnv[b] = 1.0
                            if (b == 3) noiseEnv = 1.0
                        }
                        bursts += clapBurstEnv[b] * 0.72
                        clapBurstEnv[b] *= clapBurstStep
                    }
                }
                val tailFollow = if (t >= clapBurstStart[3]) 0.55 * noiseEnv else 0.0
                clapBurstGate = (bursts + tailFollow).coerceIn(0.0, 1.0)
                minOf(bursts + if (t >= clapBurstStart[3]) 0.50 * noiseEnv else 0.0, 1.15)
            } else if (isShaker) {
                val x = t / shakerPeakSec
                val swell = if (x > 0.0) x * (0.35 + 0.65 * sqrt(x)) * exp(1.35 * (1.0 - x)) else 0.0
                swell.coerceIn(0.0, 1.0)
            } else noiseEnv

            val noiseSig = if (noiseMix > 0.0) {
                val white = if (nEnv > 1e-5) random.nextSignedDouble() * nEnv else 0.0
                lowNoise += hpAlpha * (white - lowNoise)
                val hpNoise = white - lowNoise
                if (snareWireBpf != null) {
                    val shellRattleMod = (1.0 - 0.42 * snareImpactEnv) * (1.0 + 0.24 * SynthAudioCommon.fastSinRad(op1Phases[0]))
                    val wireAir = snareWireAirHpf!!.processHighPass(hpNoise) * 0.34
                    (snareWireBpf.processBandPass(hpNoise) * 0.54 + hpNoise * 0.48 + wireAir) * shellRattleMod
                } else if (hatAirHpf != null) {
                    hpNoise * 0.78 + hatAirHpf.processHighPass(hpNoise) * 0.32
                } else hpNoise
            } else 0.0

            val stickSnap = if (isSnare && t < 0.0022) {
                val win = 0.5 * (1.0 + cos(PI * t / 0.0022))
                SynthAudioCommon.fastSinRad(TWO_PI * 2200.0 * t) * win * stickSnapGain
            } else 0.0

            val kickClick = if (patch.voice == DrumVoice.KICK && pitchSweepSemi > 4.0 && t < 0.00065) {
                val win = SynthAudioCommon.fastSinRad(PI * t / 0.00065)
                SynthAudioCommon.fastSinRad(TWO_PI * kickClickHz * t) * win * 0.16 * dynamic
            } else 0.0

            return if (isClap) {
                val gatedFm = fmSignal * (0.12 + 0.88 * clapBurstGate)
                val combined = gatedFm * (1.0 - noiseMix * 0.50) + noiseSig * noiseMix
                (clapBpf1!!.processBandPass(combined) * 0.85 + clapBpf2!!.processBandPass(combined) * 0.55) + combined * 0.32
            } else if (isShaker) {
                fmSignal * (1.0 - noiseMix * 0.65) * 0.68 + noiseSig * noiseMix * 1.15
            } else {
                fmSignal * (1.0 - noiseMix * 0.55) + noiseSig * noiseMix + stickSnap + kickClick
            }
        }
    }

    /**
     * Generates a complete 16-pad FM drum & percussion kit tailored to [genre], [rootNote], and [scale].
     */
    fun generateRandomFmKit(
        genre: FmDrumGenre = FmDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = fmCancellation(checkCancelled)
        checked()
        val targetGenre = resolveGenre(genre, random)
        val pads = ArrayList<KitPad>(16)

        val vintage = when (targetGenre) {
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.DANCEHALL_90S -> VintageMode.VINTAGE_12BIT
            FmDrumGenre.LOFI_TX81Z -> if (random.nextBoolean()) VintageMode.LOFI_8BIT else VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (targetGenre) {
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.HYPER_ZAP -> DriveCharacter.WAVEFOLD
            FmDrumGenre.GABBER_DIST_FM -> if (random.nextBoolean()) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.WAVEFOLD
            FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.LIQUID_DNB, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.DANCEHALL_90S, FmDrumGenre.TRANCE_PSY_FM -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }

        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFF).toInt()
        fun <T> pick(vararg items: T): T = items[random.nextInt(items.size)]

        // Pad 01: Genre-Calibrated Key-Locked FM Sub Kick (multi-archetype)
        val subKickMidi = MusicalScale.subKickMidiNote(36 + Math.floorMod(rootNote, 12))
        val subKickBaseHz = Sub808Synth.noteToHz(subKickMidi).toFloat()
        val kickArche = random.nextInt(3)
        val kick1 = when (targetGenre) {
            FmDrumGenre.INDUSTRIAL_CLANG -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(220.0, 390.0).toFloat(),
                algorithm = pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.RING_MOD_12_3),
                modAttackMs = 0f,
                mod1Ratio = pick(1.414f, 1.593f, 2.13f),
                mod1Index = random.nextDouble(1.8, 3.4).toFloat(),
                mod1DecayMs = random.nextDouble(16.0, 34.0).toFloat(),
                mod2Ratio = pick(3.73f, 4.41f),
                mod2Index = random.nextDouble(0.8, 2.0).toFloat(),
                mod2DecayMs = random.nextDouble(10.0, 20.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.SINE, FmOperatorWaveform.ABS_SINE),
                feedback = random.nextDouble(0.16, 0.36).toFloat(),
                pitchSweepSemi = random.nextDouble(18.0, 32.0).toFloat(),
                pitchDecayMs = random.nextDouble(16.0, 30.0).toFloat(),
                toneHz = random.nextDouble(3200.0, 6800.0).toFloat(),
                drive = random.nextDouble(0.38, 0.62).toFloat(),
                driveCharacter = DriveCharacter.WAVEFOLD,
                transientPunch = 0.45f,
                transientIndexBoost = 0.42f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.GABBER_DIST_FM -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(240.0, 440.0).toFloat(),
                algorithm = pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12),
                mod1Ratio = pick(1.0f, 1.5f, 2.0f),
                mod1Index = random.nextDouble(2.4, 4.4).toFloat(),
                mod1DecayMs = random.nextDouble(24.0, 48.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f, 3.73f),
                mod2Index = random.nextDouble(1.0, 2.4).toFloat(),
                mod2DecayMs = random.nextDouble(14.0, 28.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.FEEDBACK_SAW, FmOperatorWaveform.ABS_SINE),
                feedback = random.nextDouble(0.28, 0.52).toFloat(),
                pitchSweepSemi = random.nextDouble(24.0, 38.0).toFloat(),
                pitchDecayMs = random.nextDouble(24.0, 46.0).toFloat(),
                toneHz = random.nextDouble(4200.0, 8600.0).toFloat(),
                resonance = random.nextDouble(1.6, 3.2).toFloat(),
                filterEnvSemi = random.nextDouble(10.0, 22.0).toFloat(),
                filterDecayMs = random.nextDouble(40.0, 85.0).toFloat(),
                drive = random.nextDouble(0.62, 0.90).toFloat(),
                driveCharacter = driveChar,
                transientPunch = random.nextDouble(0.45, 0.78).toFloat(),
                transientIndexBoost = 0.52f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.AFRO_LOG_FM -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(180.0, 310.0).toFloat(),
                algorithm = pick(FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.Y_BRANCH_3_TO_12),
                mod1Ratio = pick(0.5f, 1.0f, 1.5f),
                mod1Index = random.nextDouble(1.5, 2.9).toFloat(),
                mod1DecayMs = random.nextDouble(28.0, 58.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f),
                mod2Index = random.nextDouble(0.5, 1.3).toFloat(),
                mod2DecayMs = random.nextDouble(10.0, 22.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.HALF_SINE, FmOperatorWaveform.SINE),
                feedback = random.nextDouble(0.06, 0.20).toFloat(),
                fbDecayMs = random.nextDouble(18.0, 36.0).toFloat(),
                pitchSweepSemi = random.nextDouble(12.0, 22.0).toFloat(),
                pitchDecayMs = random.nextDouble(16.0, 28.0).toFloat(),
                toneHz = random.nextDouble(1800.0, 3600.0).toFloat(),
                drive = random.nextDouble(0.18, 0.36).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientPunch = random.nextDouble(0.28, 0.48).toFloat(),
                transientIndexBoost = 0.30f,
                phaseStartDeg = 75f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.SY77_GARAGE -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(105.0, 165.0).toFloat(),
                algorithm = pick(FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.Y_BRANCH_3_TO_12),
                mod1Ratio = pick(1.0f, 1.5f, 2.0f),
                mod1Index = random.nextDouble(1.2, 2.4).toFloat(),
                mod1DecayMs = random.nextDouble(8.0, 16.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f),
                mod2Index = random.nextDouble(0.4, 1.1).toFloat(),
                mod2DecayMs = random.nextDouble(4.0, 9.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.SINE, FmOperatorWaveform.HALF_SINE),
                pitchSweepSemi = random.nextDouble(16.0, 26.0).toFloat(),
                pitchDecayMs = random.nextDouble(10.0, 18.0).toFloat(),
                toneHz = random.nextDouble(2200.0, 4200.0).toFloat(),
                drive = random.nextDouble(0.14, 0.30).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientPunch = random.nextDouble(0.25, 0.45).toFloat(),
                transientIndexBoost = 0.32f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.TRANCE_PSY_FM -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(135.0, 215.0).toFloat(),
                algorithm = FmAlgorithm.SERIAL_3_2_1,
                mod1Ratio = pick(1.0f, 2.0f),
                mod1Index = random.nextDouble(1.4, 2.8).toFloat(),
                mod1DecayMs = random.nextDouble(9.0, 17.0).toFloat(),
                mod2Ratio = 3.0f,
                mod2Index = random.nextDouble(0.5, 1.3).toFloat(),
                mod2DecayMs = random.nextDouble(4.0, 9.0).toFloat(),
                operatorWaveform = FmOperatorWaveform.SINE,
                pitchSweepSemi = random.nextDouble(26.0, 38.0).toFloat(),
                pitchDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
                toneHz = random.nextDouble(2600.0, 5200.0).toFloat(),
                resonance = random.nextDouble(1.5, 2.9).toFloat(),
                filterEnvSemi = random.nextDouble(12.0, 24.0).toFloat(),
                filterDecayMs = random.nextDouble(24.0, 50.0).toFloat(),
                drive = random.nextDouble(0.20, 0.38).toFloat(),
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                transientPunch = random.nextDouble(0.32, 0.56).toFloat(),
                transientIndexBoost = 0.46f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.LOFI_TX81Z -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(150.0, 260.0).toFloat(),
                algorithm = pick(FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.PARALLEL_23_1),
                mod1Ratio = pick(1.0f, 1.5f),
                mod1Index = random.nextDouble(1.0, 2.2).toFloat(),
                mod1DecayMs = random.nextDouble(12.0, 26.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f),
                mod2Index = random.nextDouble(0.25, 0.75).toFloat(),
                mod2DecayMs = random.nextDouble(5.0, 11.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.HALF_SINE, FmOperatorWaveform.ABS_SINE),
                feedback = random.nextDouble(0.06, 0.18).toFloat(),
                pitchSweepSemi = random.nextDouble(14.0, 22.0).toFloat(),
                pitchDecayMs = random.nextDouble(16.0, 28.0).toFloat(),
                toneHz = random.nextDouble(1500.0, 2900.0).toFloat(),
                drive = random.nextDouble(0.18, 0.36).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientPunch = random.nextDouble(0.20, 0.38).toFloat(),
                transientIndexBoost = 0.24f,
                phaseStartDeg = 60f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.LIQUID_DNB -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(115.0, 165.0).toFloat(),
                algorithm = if (kickArche == 0) FmAlgorithm.SERIAL_3_2_1 else FmAlgorithm.DUAL_CARRIER_1_2,
                mod1Ratio = pick(1.5f, 2.0f),
                mod1Index = random.nextDouble(2.0, 3.8).toFloat(),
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
                transientIndexBoost = 0.36f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(220.0, 340.0).toFloat(),
                algorithm = FmAlgorithm.DUAL_CARRIER_1_2,
                mod1Ratio = pick(1.0f, 1.5f),
                mod1Index = random.nextDouble(1.0, 2.2).toFloat(),
                mod1DecayMs = random.nextDouble(16.0, 32.0).toFloat(),
                mod2Ratio = 2.0f,
                mod2Index = random.nextDouble(0.4, 1.1).toFloat(),
                mod2DecayMs = random.nextDouble(8.0, 16.0).toFloat(),
                pitchSweepSemi = random.nextDouble(14.0, 22.0).toFloat(),
                pitchDecayMs = random.nextDouble(22.0, 38.0).toFloat(),
                toneHz = random.nextDouble(1400.0, 2800.0).toFloat(),
                resonance = if (targetGenre == FmDrumGenre.DUB_TECHNO_STAB) 1.25f else 1.0f,
                filterEnvSemi = if (targetGenre == FmDrumGenre.DUB_TECHNO_STAB) 8f else 0f,
                filterDecayMs = 85f,
                drive = random.nextDouble(0.15, 0.30).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientIndexBoost = 0.12f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.DANCEHALL_90S -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(210.0, 330.0).toFloat(),
                algorithm = FmAlgorithm.DUAL_CARRIER_1_2,
                mod1Ratio = 1.5f,
                mod1Index = random.nextDouble(1.4, 2.5).toFloat(),
                mod1DecayMs = random.nextDouble(12.0, 22.0).toFloat(),
                mod2Ratio = 3.0f,
                mod2Index = random.nextDouble(0.35, 0.85).toFloat(),
                mod2DecayMs = random.nextDouble(6.0, 12.0).toFloat(),
                operatorWaveform = FmOperatorWaveform.HALF_SINE,
                feedback = random.nextDouble(0.04, 0.14).toFloat(),
                fbDecayMs = random.nextDouble(14.0, 26.0).toFloat(),
                pitchSweepSemi = random.nextDouble(18.0, 26.0).toFloat(),
                pitchDecayMs = random.nextDouble(18.0, 30.0).toFloat(),
                toneHz = random.nextDouble(2400.0, 4400.0).toFloat(),
                drive = random.nextDouble(0.18, 0.34).toFloat(),
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                transientPunch = random.nextDouble(0.24, 0.40).toFloat(),
                transientIndexBoost = 0.34f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            else -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(155.0, 305.0).toFloat(),
                algorithm = when (kickArche) {
                    0 -> FmAlgorithm.Y_BRANCH_3_TO_12
                    1 -> FmAlgorithm.DUAL_CARRIER_1_2
                    else -> FmAlgorithm.SERIAL_3_2_1
                },
                mod1Ratio = pick(1.0f, 1.5f, 2.0f),
                mod1Index = random.nextDouble(0.95, 2.3).toFloat(),
                mod1DecayMs = random.nextDouble(9.0, 22.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f, 4.0f),
                mod2Index = random.nextDouble(0.25, 0.85).toFloat(),
                mod2DecayMs = random.nextDouble(4.0, 11.0).toFloat(),
                op4Ratio = pick(3.5f, 4.0f, 5.0f),
                op4Index = random.nextDouble(0.12, 0.48).toFloat(),
                op4DecayMs = random.nextDouble(4.0, 9.0).toFloat(),
                operatorWaveform = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM) && kickArche == 2) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
                feedback = random.nextDouble(0.01, 0.12).toFloat(),
                fbDecayMs = random.nextDouble(12.0, 24.0).toFloat(),
                pitchSweepSemi = if (targetGenre == FmDrumGenre.HYPER_ZAP) random.nextDouble(24.0, 36.0).toFloat() else random.nextDouble(16.0, 27.0).toFloat(),
                pitchDecayMs = random.nextDouble(14.0, 28.0).toFloat(),
                toneHz = random.nextDouble(2100.0, 4600.0).toFloat(),
                drive = random.nextDouble(0.10, 0.28).toFloat(),
                driveCharacter = driveChar,
                transientPunch = random.nextDouble(0.18, 0.42).toFloat(),
                transientIndexBoost = if (targetGenre == FmDrumGenre.HYPER_ZAP) 0.42f else 0.28f,
                phaseStartDeg = pick(45f, 65f, 90f),
                vintageMode = vintage,
                seed = nextSeed()
            )
        }.validated()
        val kick1Label = if (targetGenre == FmDrumGenre.AFRO_LOG_FM) "FMLog ${Sub808Synth.noteName(subKickMidi)}" else "FMKick ${Sub808Synth.noteName(subKickMidi)}"
        pads.add(KitPad(0, kick1Label, ShortArray(0), muteGroup = 0, fmPatch = kick1))

        // Pad 02: FM Zap / Laser / Punch Kick (scale-locked to 5th/root sub register)
        val extremeLaser = targetGenre in setOf(FmDrumGenre.GLITCH_IDM, FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM)
        val warmSubKick2 = targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z, FmDrumGenre.AFRO_LOG_FM)
        val kick2 = FmDrumPatch(
            voice = DrumVoice.KICK,
            carrierHz = percussionScaleHz(scale.fifthNote(subKickMidi), subKickMidi, scale, 48f, 78f),
            decayMs = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) random.nextDouble(190.0, 320.0).toFloat() else random.nextDouble(105.0, 220.0).toFloat(),
            algorithm = pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.DUAL_CARRIER_1_2),
            mod1Ratio = if (extremeLaser) pick(1.5f, 2.0f, 2.5f) else pick(0.5f, 1.0f, 1.5f, 2.0f),
            mod1Index = if (extremeLaser) random.nextDouble(1.4, 2.7).toFloat() else random.nextDouble(0.9, 2.1).toFloat(),
            mod1DecayMs = random.nextDouble(8.0, 18.0).toFloat(),
            mod2Ratio = pick(2.0f, 3.0f, 4.0f),
            mod2Index = random.nextDouble(0.2, 0.72).toFloat(),
            mod2DecayMs = random.nextDouble(4.0, 9.0).toFloat(),
            op4Ratio = 4.0f,
            op4Index = if (extremeLaser || targetGenre in setOf(FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.SY77_GARAGE)) random.nextDouble(0.22, 0.56).toFloat() else 0f,
            op4DecayMs = random.nextDouble(5.0, 10.0).toFloat(),
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.LOFI_TX81Z, FmDrumGenre.AFRO_LOG_FM)) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            feedback = random.nextDouble(0.02, 0.14).toFloat(),
            pitchSweepSemi = when {
                extremeLaser -> random.nextDouble(28.0, 37.0).toFloat()
                targetGenre == FmDrumGenre.GABBER_DIST_FM -> random.nextDouble(22.0, 32.0).toFloat()
                warmSubKick2 -> random.nextDouble(12.0, 20.0).toFloat()
                else -> random.nextDouble(19.0, 29.0).toFloat()
            },
            pitchDecayMs = random.nextDouble(10.0, 22.0).toFloat(),
            toneHz = if (warmSubKick2) random.nextDouble(2000.0, 4200.0).toFloat() else random.nextDouble(3000.0, 6800.0).toFloat(),
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) random.nextDouble(0.45, 0.75).toFloat() else random.nextDouble(0.12, 0.28).toFloat(),
            driveCharacter = driveChar,
            transientPunch = random.nextDouble(0.22, 0.44).toFloat(),
            transientIndexBoost = if (extremeLaser) 0.48f else if (warmSubKick2) 0.22f else 0.36f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val kick2Name = when {
            targetGenre == FmDrumGenre.AFRO_LOG_FM -> "FM Talking Sub"
            targetGenre == FmDrumGenre.GABBER_DIST_FM -> "FM Crunch Kick"
            extremeLaser -> "FM Laser Kick"
            else -> "FM Zap Kick"
        }
        pads.add(KitPad(1, kick2Name, ShortArray(0), muteGroup = 0, fmPatch = kick2))

        // Pad 03: Genre-Calibrated FM Feedback Snare
        val snareArche = random.nextInt(3)
        val snare = when (targetGenre) {
            FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(185.0, 275.0).toFloat(),
                decayMs = random.nextDouble(120.0, 215.0).toFloat(),
                algorithm = pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.RING_MOD_12_3),
                modAttackMs = 0f,
                mod1Ratio = pick(1.414f, 1.732f, 2.21f),
                mod1Index = random.nextDouble(4.2, 7.2).toFloat(),
                mod1DecayMs = random.nextDouble(28.0, 62.0).toFloat(),
                mod2Ratio = pick(4.65f, 5.41f),
                mod2Index = random.nextDouble(3.5, 6.6).toFloat(),
                mod2DecayMs = random.nextDouble(48.0, 102.0).toFloat(),
                op4Ratio = 7.42f,
                op4Index = random.nextDouble(1.8, 3.8).toFloat(),
                op4DecayMs = random.nextDouble(16.0, 36.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.ABS_SINE, FmOperatorWaveform.FEEDBACK_SAW),
                feedback = random.nextDouble(0.75, 0.98).toFloat(),
                fbDecayMs = random.nextDouble(40.0, 88.0).toFloat(),
                pitchSweepSemi = random.nextDouble(10.0, 19.0).toFloat(),
                pitchDecayMs = 12f,
                noiseMix = random.nextDouble(0.28, 0.52).toFloat(),
                noiseDecayMs = random.nextDouble(95.0, 165.0).toFloat(),
                noiseHpHz = 2600f,
                toneHz = random.nextDouble(9500.0, 16000.0).toFloat(),
                drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) random.nextDouble(0.45, 0.72).toFloat() else random.nextDouble(0.30, 0.55).toFloat(),
                driveCharacter = driveChar,
                transientPunch = 0.35f,
                transientIndexBoost = 0.34f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.LOFI_TX81Z -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(160.0, 225.0).toFloat(),
                decayMs = random.nextDouble(110.0, 185.0).toFloat(),
                algorithm = pick(FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.SERIAL_3_2_1),
                mod1Ratio = pick(1.5f, 2.0f),
                mod1Index = random.nextDouble(2.4, 4.4).toFloat(),
                mod1DecayMs = random.nextDouble(35.0, 72.0).toFloat(),
                mod2Ratio = pick(4.0f, 5.0f),
                mod2Index = random.nextDouble(2.4, 4.6).toFloat(),
                mod2DecayMs = random.nextDouble(45.0, 88.0).toFloat(),
                op4Ratio = 7.0f,
                op4Index = random.nextDouble(1.2, 2.8).toFloat(),
                op4DecayMs = random.nextDouble(14.0, 30.0).toFloat(),
                operatorWaveform = FmOperatorWaveform.HALF_SINE,
                feedback = random.nextDouble(0.45, 0.76).toFloat(),
                fbDecayMs = random.nextDouble(32.0, 70.0).toFloat(),
                pitchSweepSemi = random.nextDouble(8.0, 15.0).toFloat(),
                pitchDecayMs = 14f,
                noiseMix = random.nextDouble(0.42, 0.68).toFloat(),
                noiseDecayMs = random.nextDouble(105.0, 170.0).toFloat(),
                noiseHpHz = 1800f,
                toneHz = if (targetGenre == FmDrumGenre.LOFI_TX81Z) random.nextDouble(6200.0, 8800.0).toFloat() else 9800f,
                drive = random.nextDouble(0.20, 0.36).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientIndexBoost = 0.28f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.SY77_GARAGE, FmDrumGenre.AFRO_LOG_FM -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(195.0, 280.0).toFloat(),
                decayMs = random.nextDouble(75.0, 130.0).toFloat(),
                algorithm = pick(FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.PARALLEL_23_1),
                mod1Ratio = pick(1.593f, 2.0f, 2.41f),
                mod1Index = random.nextDouble(2.2, 4.2).toFloat(),
                mod1DecayMs = random.nextDouble(18.0, 42.0).toFloat(),
                mod2Ratio = pick(3.61f, 4.91f),
                mod2Index = random.nextDouble(1.8, 3.8).toFloat(),
                mod2DecayMs = random.nextDouble(28.0, 58.0).toFloat(),
                op4Ratio = 6.32f,
                op4Index = random.nextDouble(1.1, 2.4).toFloat(),
                op4DecayMs = random.nextDouble(12.0, 24.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.SINE, FmOperatorWaveform.HALF_SINE),
                feedback = random.nextDouble(0.32, 0.62).toFloat(),
                pitchSweepSemi = random.nextDouble(6.0, 14.0).toFloat(),
                pitchDecayMs = 10f,
                noiseMix = random.nextDouble(0.32, 0.56).toFloat(),
                noiseDecayMs = random.nextDouble(65.0, 118.0).toFloat(),
                noiseHpHz = 2400f,
                toneHz = random.nextDouble(7800.0, 12800.0).toFloat(),
                drive = random.nextDouble(0.16, 0.32).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientIndexBoost = 0.30f,
                articulation = if (snareArche == 2) VoiceArticulation.SLAP else VoiceArticulation.STANDARD,
                vintageMode = vintage,
                seed = nextSeed()
            )
            else -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(175.0, 255.0).toFloat(),
                decayMs = random.nextDouble(105.0, 190.0).toFloat(),
                algorithm = if (targetGenre in setOf(FmDrumGenre.LIQUID_DNB, FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.TRANCE_PSY_FM)) {
                    pick(FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.SERIAL_3_2_1)
                } else FmAlgorithm.SERIAL_3_2_1,
                mod1Ratio = pick(1.414f, 1.732f, 2.0f, 2.414f),
                mod1Index = random.nextDouble(2.6, 5.6).toFloat(),
                mod1DecayMs = random.nextDouble(22.0, 54.0).toFloat(),
                mod2Ratio = random.nextDouble(3.6, 7.2).toFloat(),
                mod2Index = random.nextDouble(2.4, 5.4).toFloat(),
                mod2DecayMs = random.nextDouble(40.0, 92.0).toFloat(),
                op4Ratio = pick(6.41f, 7.42f, 8.17f),
                op4Index = random.nextDouble(1.3, 3.4).toFloat(),
                op4DecayMs = random.nextDouble(12.0, 30.0).toFloat(),
                mod1FixedHz = if (snareArche == 2 && targetGenre != FmDrumGenre.DANCEHALL_90S) random.nextDouble(380.0, 820.0).toFloat() else 0f,
                operatorWaveform = when {
                    targetGenre in setOf(FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM) -> FmOperatorWaveform.FEEDBACK_SAW
                    snareArche == 1 -> FmOperatorWaveform.HALF_SINE
                    else -> FmOperatorWaveform.SINE
                },
                feedback = random.nextDouble(0.38, 0.74).toFloat(),
                fbDecayMs = random.nextDouble(32.0, 72.0).toFloat(),
                pitchSweepSemi = random.nextDouble(8.0, 17.0).toFloat(),
                pitchDecayMs = random.nextDouble(10.0, 20.0).toFloat(),
                noiseMix = random.nextDouble(0.36, 0.68).toFloat(),
                noiseDecayMs = random.nextDouble(90.0, 170.0).toFloat(),
                noiseHpHz = random.nextDouble(1700.0, 3600.0).toFloat(),
                toneHz = if (targetGenre == FmDrumGenre.DUB_TECHNO_STAB) random.nextDouble(4800.0, 7800.0).toFloat() else random.nextDouble(8500.0, 14800.0).toFloat(),
                resonance = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.TRANCE_PSY_FM)) 1.55f else 1.0f,
                filterEnvSemi = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.TRANCE_PSY_FM)) 12f else 0f,
                filterDecayMs = 75f,
                drive = random.nextDouble(0.18, 0.44).toFloat(),
                driveCharacter = driveChar,
                transientPunch = 0.25f,
                transientIndexBoost = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL)) 0.12f else 0.28f,
                vintageMode = vintage,
                seed = nextSeed()
            )
        }.validated()
        pads.add(KitPad(2, "FM Snare", ShortArray(0), muteGroup = 0, fmPatch = snare))

        // Pad 04: Genre-Calibrated FM Metallic Clap
        val clapArche = random.nextInt(3)
        val clap = FmDrumPatch(
            voice = DrumVoice.CLAP,
            carrierHz = when (targetGenre) {
                FmDrumGenre.LIQUID_DNB, FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM -> random.nextDouble(340.0, 470.0).toFloat()
                FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z -> random.nextDouble(235.0, 340.0).toFloat()
                else -> random.nextDouble(275.0, 425.0).toFloat()
            },
            decayMs = when (targetGenre) {
                FmDrumGenre.LIQUID_DNB, FmDrumGenre.SY77_GARAGE, FmDrumGenre.AFRO_LOG_FM -> random.nextDouble(80.0, 138.0).toFloat()
                FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL -> random.nextDouble(150.0, 250.0).toFloat()
                else -> random.nextDouble(110.0, 205.0).toFloat()
            },
            algorithm = when {
                targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM) -> FmAlgorithm.RING_MOD_12_3
                clapArche == 2 -> FmAlgorithm.Y_BRANCH_3_TO_12
                else -> FmAlgorithm.PARALLEL_23_1
            },
            mod1Ratio = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.LOFI_TX81Z)) pick(2.0f, 2.5f) else pick(2.756f, 3.14f),
            mod1Index = random.nextDouble(3.8, 7.8).toFloat(),
            mod1DecayMs = random.nextDouble(36.0, 82.0).toFloat(),
            mod2Ratio = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM)) 5.0f else pick(5.404f, 6.13f),
            mod2Index = random.nextDouble(2.8, 6.2).toFloat(),
            mod2DecayMs = random.nextDouble(45.0, 95.0).toFloat(),
            op4Ratio = 6.83f,
            op4Index = random.nextDouble(1.4, 3.2).toFloat(),
            op4DecayMs = random.nextDouble(22.0, 50.0).toFloat(),
            operatorWaveform = when {
                targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.LOFI_TX81Z) -> FmOperatorWaveform.HALF_SINE
                clapArche == 1 -> FmOperatorWaveform.ABS_SINE
                else -> FmOperatorWaveform.SINE
            },
            feedback = random.nextDouble(0.60, 0.96).toFloat(),
            fbDecayMs = random.nextDouble(45.0, 98.0).toFloat(),
            noiseMix = random.nextDouble(0.55, 0.84).toFloat(),
            noiseDecayMs = when (targetGenre) {
                FmDrumGenre.LIQUID_DNB, FmDrumGenre.SY77_GARAGE -> random.nextDouble(82.0, 138.0).toFloat()
                else -> random.nextDouble(118.0, 195.0).toFloat()
            },
            noiseHpHz = random.nextDouble(1350.0, 2750.0).toFloat(),
            toneHz = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z)) 6400f else random.nextDouble(8200.0, 14000.0).toFloat(),
            resonance = if (clapArche == 2) random.nextDouble(1.4, 2.6).toFloat() else 1.0f,
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) random.nextDouble(0.35, 0.58).toFloat() else random.nextDouble(0.16, 0.38).toFloat(),
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(3, "FM Clap", ShortArray(0), muteGroup = 0, fmPatch = clap))

        // Pad 05: Genre-Calibrated FM Closed Hat (Mute Group 1)
        val hatArche = random.nextInt(3)
        val hatClosed = FmDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            carrierHz = when (targetGenre) {
                FmDrumGenre.GLITCH_IDM, FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM -> random.nextDouble(740.0, 1120.0).toFloat()
                FmDrumGenre.LOFI_TX81Z, FmDrumGenre.AFRO_LOG_FM -> random.nextDouble(560.0, 820.0).toFloat()
                else -> random.nextDouble(640.0, 980.0).toFloat()
            },
            decayMs = when (targetGenre) {
                FmDrumGenre.LIQUID_DNB, FmDrumGenre.HYPER_ZAP, FmDrumGenre.SY77_GARAGE -> random.nextDouble(17.0, 34.0).toFloat()
                FmDrumGenre.DUB_TECHNO_STAB -> random.nextDouble(28.0, 56.0).toFloat()
                else -> random.nextDouble(21.0, 46.0).toFloat()
            },
            algorithm = if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM) || hatArche == 2) FmAlgorithm.RING_MOD_12_3 else FmAlgorithm.SERIAL_3_2_1,
            mod1Ratio = pick(2.756f, 3.1416f, 3.61f),
            mod1Index = random.nextDouble(5.2, 9.6).toFloat(),
            mod1DecayMs = random.nextDouble(20.0, 46.0).toFloat(),
            mod2Ratio = if (targetGenre == FmDrumGenre.PC98_ARCADE_FM) 6.32f else pick(6.83f, 7.414f, 8.21f),
            mod2Index = random.nextDouble(4.2, 8.6).toFloat(),
            mod2DecayMs = random.nextDouble(18.0, 42.0).toFloat(),
            op4Ratio = 9.17f,
            op4Index = random.nextDouble(2.4, 5.0).toFloat(),
            op4DecayMs = random.nextDouble(16.0, 36.0).toFloat(),
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.PC98_ARCADE_FM) || hatArche == 1) FmOperatorWaveform.ABS_SINE else FmOperatorWaveform.SINE,
            feedback = random.nextDouble(0.72, 0.98).toFloat(),
            fbDecayMs = random.nextDouble(22.0, 50.0).toFloat(),
            noiseMix = random.nextDouble(0.28, 0.56).toFloat(),
            noiseDecayMs = random.nextDouble(22.0, 46.0).toFloat(),
            noiseHpHz = random.nextDouble(6200.0, 9800.0).toFloat(),
            toneHz = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z)) 8400f else random.nextDouble(11000.0, 14800.0).toFloat(),
            attackMs = 0.4f,
            transientPunch = 0.28f,
            drive = if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) 0.28f else 0.12f,
            opDetuneCents = when (targetGenre) {
                FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> 9f
                FmDrumGenre.AMBIENT_BELL -> 7f
                else -> 4f
            },
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(4, "FM Closed Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, fmPatch = hatClosed))

        // Pad 06: FM Pedal Hat (Mute Group 1) - Foot-closed chick articulation
        val hatPedal = hatClosed.copy(
            articulation = VoiceArticulation.PEDAL,
            decayMs = random.nextDouble(48.0, 82.0).toFloat(),
            mod1DecayMs = random.nextDouble(38.0, 68.0).toFloat(),
            mod2DecayMs = random.nextDouble(32.0, 58.0).toFloat(),
            op4Index = (hatClosed.op4Index * 0.68f).coerceIn(0.8f, 3.8f),
            op4DecayMs = random.nextDouble(24.0, 48.0).toFloat(),
            fbDecayMs = random.nextDouble(32.0, 62.0).toFloat(),
            noiseDecayMs = random.nextDouble(44.0, 76.0).toFloat(),
            pitchSweepSemi = -6f,
            pitchDecayMs = 18f,
            filterEnvSemi = -14f,
            filterDecayMs = 36f,
            attackMs = random.nextDouble(2.4, 4.2).toFloat(),
            transientPunch = 0.12f,
            toneHz = (hatClosed.toneHz * 0.82f).coerceIn(6500f, 14000f),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(5, "FM Pedal Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, fmPatch = hatPedal))

        // Pad 07: FM Open Hat (Mute Group 1) - Extended metallic shimmer & feedback tail
        val hatOpen = hatClosed.copy(
            voice = DrumVoice.OPEN_HAT,
            decayMs = random.nextDouble(240.0, 420.0).toFloat(),
            mod1DecayMs = random.nextDouble(190.0, 340.0).toFloat(),
            mod2DecayMs = random.nextDouble(160.0, 300.0).toFloat(),
            op4DecayMs = random.nextDouble(130.0, 250.0).toFloat(),
            fbDecayMs = random.nextDouble(150.0, 290.0).toFloat(),
            noiseDecayMs = random.nextDouble(220.0, 380.0).toFloat(),
            resonance = 1.35f,
            filterEnvSemi = 6f,
            filterDecayMs = 140f,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(6, "FM Open Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, fmPatch = hatOpen))

        // Pad 08: Glassy FM Rimshot / Timbale Rim / Micro-Click / Clack
        val isTimbaleRim = targetGenre == FmDrumGenre.DANCEHALL_90S
        val rim = FmDrumPatch(
            voice = DrumVoice.RIMSHOT,
            carrierHz = when {
                targetGenre in setOf(FmDrumGenre.GLITCH_IDM, FmDrumGenre.TRANCE_PSY_FM) -> random.nextDouble(600.0, 920.0).toFloat()
                isTimbaleRim || targetGenre == FmDrumGenre.SY77_GARAGE -> random.nextDouble(420.0, 640.0).toFloat()
                targetGenre == FmDrumGenre.AFRO_LOG_FM -> random.nextDouble(340.0, 520.0).toFloat()
                else -> random.nextDouble(360.0, 580.0).toFloat()
            },
            decayMs = when {
                targetGenre in setOf(FmDrumGenre.GLITCH_IDM, FmDrumGenre.SY77_GARAGE) -> random.nextDouble(24.0, 50.0).toFloat()
                isTimbaleRim -> random.nextDouble(65.0, 115.0).toFloat()
                else -> random.nextDouble(45.0, 98.0).toFloat()
            },
            algorithm = if (targetGenre in setOf(FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) FmAlgorithm.RING_MOD_12_3 else FmAlgorithm.PARALLEL_23_1,
            mod1Ratio = when {
                targetGenre == FmDrumGenre.VOLCA_METALLIC -> 2.73f
                isTimbaleRim -> 1.593f
                targetGenre == FmDrumGenre.AFRO_LOG_FM -> 1.5f
                else -> pick(1.414f, 1.732f, 2.13f)
            },
            mod1Index = random.nextDouble(2.4, 5.4).toFloat(),
            mod1DecayMs = random.nextDouble(14.0, 32.0).toFloat(),
            mod2Ratio = pick(4.12f, 4.65f, 5.41f),
            mod2Index = random.nextDouble(1.5, 3.8).toFloat(),
            mod2DecayMs = random.nextDouble(8.0, 19.0).toFloat(),
            mod1FixedHz = if (targetGenre in setOf(FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.SY77_GARAGE)) random.nextDouble(1450.0, 2400.0).toFloat() else 0f,
            mod2FixedHz = if (targetGenre in setOf(FmDrumGenre.GLITCH_IDM, FmDrumGenre.TRANCE_PSY_FM)) random.nextDouble(3200.0, 5800.0).toFloat() else 0f,
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.DANCEHALL_90S, FmDrumGenre.LOFI_TX81Z)) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            feedback = random.nextDouble(0.15, 0.48).toFloat(),
            pitchSweepSemi = if (isTimbaleRim || targetGenre == FmDrumGenre.TRANCE_PSY_FM) random.nextDouble(8.0, 16.0).toFloat() else random.nextDouble(4.0, 12.0).toFloat(),
            pitchDecayMs = if (isTimbaleRim) 14f else 8f,
            toneHz = random.nextDouble(6200.0, 13400.0).toFloat(),
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) 0.34f else 0.18f,
            opDetuneCents = if (targetGenre in setOf(FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) 9f else 4f,
            transientIndexBoost = 0.45f,
            articulation = if (targetGenre == FmDrumGenre.AFRO_LOG_FM || random.nextInt(4) == 0) VoiceArticulation.SIDESTICK else VoiceArticulation.STANDARD,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val rimName = when (targetGenre) {
            FmDrumGenre.GLITCH_IDM -> "FM Micro Rim"
            FmDrumGenre.DANCEHALL_90S -> "FM Timbale Rim"
            FmDrumGenre.AFRO_LOG_FM -> "FM Wood Clack"
            FmDrumGenre.GABBER_DIST_FM -> "FM Anvil Rim"
            FmDrumGenre.SY77_GARAGE -> "FM 2-Step Rim"
            FmDrumGenre.LOFI_TX81Z -> "FM Tape Rim"
            FmDrumGenre.TRANCE_PSY_FM -> "FM Psy Ping"
            else -> "FM Glass Rim"
        }
        pads.add(KitPad(7, rimName, ShortArray(0), muteGroup = 0, fmPatch = rim))

        // Pad 09: Scale-Root Tuned Rubbery FM Low Tom
        val tomLowHz = Sub808Synth.noteToHz(scale.octaveNote(subKickMidi, 1)).toFloat()
        val tomLow = FmDrumPatch(
            voice = DrumVoice.TOM,
            carrierHz = tomLowHz,
            decayMs = when (targetGenre) {
                FmDrumGenre.AFRO_LOG_FM -> random.nextDouble(220.0, 360.0).toFloat()
                FmDrumGenre.SY77_GARAGE, FmDrumGenre.LIQUID_DNB -> random.nextDouble(135.0, 230.0).toFloat()
                else -> random.nextDouble(175.0, 320.0).toFloat()
            },
            algorithm = when {
                targetGenre in setOf(FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.SY77_GARAGE) -> FmAlgorithm.DUAL_CARRIER_1_2
                targetGenre == FmDrumGenre.GABBER_DIST_FM -> FmAlgorithm.RING_MOD_12_3
                else -> pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12)
            },
            mod1Ratio = when (targetGenre) {
                FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> pick(1.414f, 1.732f)
                FmDrumGenre.PC98_ARCADE_FM -> 2.0f
                FmDrumGenre.AFRO_LOG_FM -> pick(0.5f, 1.5f)
                else -> pick(1.0f, 1.5f)
            },
            mod1Index = random.nextDouble(1.6, 3.8).toFloat(),
            mod1DecayMs = random.nextDouble(32.0, 78.0).toFloat(),
            mod2Ratio = pick(2.5f, 3.0f, 3.5f),
            mod2Index = random.nextDouble(0.45, 1.6).toFloat(),
            mod2DecayMs = random.nextDouble(14.0, 34.0).toFloat(),
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.LOFI_TX81Z, FmDrumGenre.AFRO_LOG_FM)) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            pitchSweepSemi = when {
                targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.TRANCE_PSY_FM) -> random.nextDouble(15.0, 25.0).toFloat()
                targetGenre == FmDrumGenre.AFRO_LOG_FM -> random.nextDouble(12.0, 21.0).toFloat()
                else -> random.nextDouble(9.0, 19.0).toFloat()
            },
            pitchDecayMs = random.nextDouble(22.0, 44.0).toFloat(),
            toneHz = if (targetGenre == FmDrumGenre.LOFI_TX81Z) random.nextDouble(2200.0, 3800.0).toFloat() else random.nextDouble(2800.0, 6200.0).toFloat(),
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) 0.44f else 0.16f,
            driveCharacter = driveChar,
            opDetuneCents = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM)) 6f else 3f,
            transientIndexBoost = 0.30f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(8, "FM Low Tom", ShortArray(0), muteGroup = 0, fmPatch = tomLow))

        // Pad 10: Scale-5th Tuned Rubbery FM High Tom
        val tomHighHz = Sub808Synth.noteToHz(scale.fifthNote(scale.octaveNote(subKickMidi, 1))).toFloat()
        val tomHigh = tomLow.copy(
            carrierHz = tomHighHz,
            decayMs = (tomLow.decayMs * 0.78f).coerceIn(90f, 260f),
            pitchDecayMs = (tomLow.pitchDecayMs * 0.78f).coerceIn(10f, 38f),
            mod1DecayMs = (tomLow.mod1DecayMs * 0.78f).coerceIn(16f, 65f),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(9, "FM High Tom", ShortArray(0), muteGroup = 0, fmPatch = tomHigh))

        // Pad 11: Hollow FM Mallet / Marimba / Woodblock / Organ Stab (scale-tuned)
        val malletMidi = scale.octaveNote(subKickMidi, 2).let { scale.quantizeSemitoneOffset(it, listOf(0, 3, 5, 7).random(random)) }
        val mallet = FmDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = Sub808Synth.noteToHz(malletMidi).toFloat().let { if (it < 260f) it * 2f else it },
            decayMs = if (targetGenre in setOf(FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z)) random.nextDouble(140.0, 250.0).toFloat() else random.nextDouble(90.0, 200.0).toFloat(),
            algorithm = when (targetGenre) {
                FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> FmAlgorithm.RING_MOD_12_3
                FmDrumGenre.SY77_GARAGE, FmDrumGenre.AFRO_LOG_FM -> FmAlgorithm.Y_BRANCH_3_TO_12
                else -> pick(FmAlgorithm.PARALLEL_23_1, FmAlgorithm.SERIAL_3_2_1)
            },
            mod1Ratio = when (targetGenre) {
                FmDrumGenre.AMBIENT_BELL -> 2.756f
                FmDrumGenre.AFRO_LOG_FM, FmDrumGenre.SY77_GARAGE -> pick(1.0f, 2.0f)
                else -> pick(1.5f, 2.0f, 2.414f)
            },
            mod1Index = random.nextDouble(1.8, 3.8).toFloat(),
            mod1DecayMs = random.nextDouble(18.0, 44.0).toFloat(),
            mod2Ratio = if (targetGenre in setOf(FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM)) 5.13f else pick(3.0f, 3.98f, 4.41f),
            mod2Index = random.nextDouble(1.1, 2.8).toFloat(),
            mod2DecayMs = random.nextDouble(8.0, 20.0).toFloat(),
            op4Ratio = 5.404f,
            op4Index = if (targetGenre in setOf(FmDrumGenre.AMBIENT_BELL, FmDrumGenre.SY77_GARAGE)) 0.72f else 0f,
            op4DecayMs = 14f,
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.AFRO_LOG_FM, FmDrumGenre.LOFI_TX81Z)) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            toneHz = random.nextDouble(4200.0, 9600.0).toFloat(),
            resonance = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.TRANCE_PSY_FM)) 1.85f else 1.0f,
            filterEnvSemi = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.TRANCE_PSY_FM)) 16f else 0f,
            filterDecayMs = 95f,
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) 0.34f else 0.14f,
            opDetuneCents = if (targetGenre in setOf(FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z)) 8f else 4f,
            transientIndexBoost = 0.38f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val percName = when (targetGenre) {
            FmDrumGenre.AMBIENT_BELL -> "FM Marimba"
            FmDrumGenre.VOLCA_METALLIC -> "FM Ring Bar"
            FmDrumGenre.AFRO_LOG_FM -> "FM Kalimba"
            FmDrumGenre.SY77_GARAGE -> "FM Hollow Stab"
            FmDrumGenre.LOFI_TX81Z -> "FM Vibe Hit"
            FmDrumGenre.GABBER_DIST_FM -> "FM Harsh Bar"
            FmDrumGenre.TRANCE_PSY_FM -> "FM Psy Mallet"
            else -> "FM Woodblock"
        }
        pads.add(KitPad(10, percName, ShortArray(0), muteGroup = 0, fmPatch = mallet))

        // Pad 12: Genre-tailored Inharmonic FM Cowbell / Anvil Clang (carrier quantized in-key)
        val isClang = targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM)
        val isElectroCowbell = targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.LOFI_TX81Z)
        val isDubBell = targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.SY77_GARAGE)
        val isZappyCowbell = targetGenre in setOf(FmDrumGenre.HYPER_ZAP, FmDrumGenre.GLITCH_IDM, FmDrumGenre.TRANCE_PSY_FM)
        val cowbellTargetMidi = scale.fifthNote(scale.octaveNote(subKickMidi, 3))
        val rawCowbellHz = when {
            isClang -> random.nextDouble(380.0, 620.0).toFloat()
            isElectroCowbell -> random.nextDouble(520.0, 610.0).toFloat()
            isDubBell -> random.nextDouble(430.0, 580.0).toFloat()
            else -> random.nextDouble(500.0, 740.0).toFloat()
        }
        val cowbellMinHz = (rawCowbellHz * 0.88f).coerceIn(360f, 680f)
        val cowbellMaxHz = (rawCowbellHz * 1.14f).coerceIn(cowbellMinHz + 40f, 790f)
        val cowbell = FmDrumPatch(
            voice = DrumVoice.COWBELL,
            carrierHz = percussionScaleHz(cowbellTargetMidi, subKickMidi, scale, cowbellMinHz, cowbellMaxHz),
            decayMs = when {
                isClang -> random.nextDouble(210.0, 440.0).toFloat()
                isDubBell -> random.nextDouble(170.0, 340.0).toFloat()
                isElectroCowbell -> random.nextDouble(135.0, 260.0).toFloat()
                else -> random.nextDouble(115.0, 240.0).toFloat()
            },
            pitchSweepSemi = if (isZappyCowbell) random.nextDouble(4.0, 10.0).toFloat() else 0f,
            pitchDecayMs = if (isZappyCowbell) 22f else 30f,
            algorithm = when {
                isClang -> FmAlgorithm.RING_MOD_12_3
                isDubBell -> FmAlgorithm.Y_BRANCH_3_TO_12
                else -> FmAlgorithm.PARALLEL_23_1
            },
            mod1Ratio = when {
                isClang -> pick(1.414f, 1.593f)
                isElectroCowbell -> pick(1.448f, 1.481f)
                isDubBell -> pick(1.502f, 2.0f)
                else -> pick(1.414f, 1.448f, 1.732f)
            },
            mod1Index = when {
                isClang -> random.nextDouble(4.5, 7.8).toFloat()
                isElectroCowbell -> random.nextDouble(3.4, 5.6).toFloat()
                isDubBell -> random.nextDouble(2.0, 3.8).toFloat()
                else -> random.nextDouble(2.6, 5.2).toFloat()
            },
            mod1DecayMs = random.nextDouble(42.0, 135.0).toFloat(),
            mod2Ratio = when {
                isClang -> 3.17f
                isElectroCowbell -> 2.756f
                else -> 3.41f
            },
            mod2Index = if (isDubBell) random.nextDouble(1.0, 2.5).toFloat() else random.nextDouble(1.8, 4.6).toFloat(),
            mod2DecayMs = random.nextDouble(24.0, 82.0).toFloat(),
            op4Ratio = if (isClang) 5.41f else 4.91f,
            op4Index = if (isClang) random.nextDouble(2.0, 4.2).toFloat() else random.nextDouble(0.9, 2.4).toFloat(),
            op4DecayMs = random.nextDouble(16.0, 44.0).toFloat(),
            operatorWaveform = when {
                isClang -> FmOperatorWaveform.FEEDBACK_SAW
                isElectroCowbell -> FmOperatorWaveform.HALF_SINE
                isZappyCowbell -> FmOperatorWaveform.ABS_SINE
                else -> FmOperatorWaveform.SINE
            },
            feedback = when {
                isClang -> random.nextDouble(0.45, 0.80).toFloat()
                isElectroCowbell -> random.nextDouble(0.22, 0.46).toFloat()
                else -> random.nextDouble(0.14, 0.40).toFloat()
            },
            fbDecayMs = random.nextDouble(40.0, 115.0).toFloat(),
            modAttackMs = if (targetGenre == FmDrumGenre.AMBIENT_BELL) 6f else 0f,
            toneHz = if (isDubBell) random.nextDouble(4200.0, 7800.0).toFloat() else random.nextDouble(7500.0, 14800.0).toFloat(),
            drive = if (isClang) 0.44f else if (isDubBell) 0.18f else 0.26f,
            driveCharacter = driveChar,
            opDetuneCents = if (isClang) 14f else if (isDubBell) 9f else 6f,
            transientIndexBoost = if (isClang) 0.48f else 0.28f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val bellName = when {
            targetGenre == FmDrumGenre.GABBER_DIST_FM -> "FM Screech Bell"
            targetGenre == FmDrumGenre.AFRO_LOG_FM -> "FM Agogo Bell"
            isClang -> "FM Clang"
            isDubBell -> "FM Dub Bell"
            else -> "FM Cowbell"
        }
        pads.add(KitPad(11, bellName, ShortArray(0), muteGroup = 0, fmPatch = cowbell))

        // Pads 13..16: 4 Genre-Tailored 4-Op FM Drum & Percussion Voices (Ghost Snare, Cabasa/Shaker, Laser Zap/Bongo, Ride/Crash Cymbal)
        val ghostSnare = snare.copy(
            carrierHz = (snare.carrierHz * random.nextDouble(1.26, 1.54).toFloat()).coerceIn(220f, 385f),
            decayMs = random.nextDouble(50.0, 98.0).toFloat(),
            noiseDecayMs = random.nextDouble(46.0, 90.0).toFloat(),
            mod1DecayMs = random.nextDouble(16.0, 36.0).toFloat(),
            feedback = (snare.feedback * 0.72f).coerceIn(0.05f, 0.75f),
            drive = (snare.drive * 0.68f).coerceIn(0f, 0.8f),
            transientIndexBoost = (snare.transientIndexBoost * 0.5f).coerceIn(0f, 1f),
            articulation = if (targetGenre in setOf(
                    FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LIQUID_DNB, FmDrumGenre.LOFI_TX81Z
                )
            ) VoiceArticulation.MUTED else VoiceArticulation.SLAP,
            seed = nextSeed()
        ).validated()
        val ghostSnareName = when (targetGenre) {
            FmDrumGenre.LIQUID_DNB, FmDrumGenre.GLITCH_IDM -> "FM Break Ghost"
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM -> "FM Electro Ghost"
            FmDrumGenre.DANCEHALL_90S -> "FM Yard Ghost"
            FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL -> "FM Dark Ghost"
            FmDrumGenre.DIGITONE_CLUB -> "FM Tight Ghost"
            FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM -> "FM Zap Ghost"
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM -> "FM Grit Ghost"
            FmDrumGenre.VOLCA_METALLIC -> "FM Wave Ghost"
            FmDrumGenre.AFRO_LOG_FM -> "FM Wood Ghost"
            FmDrumGenre.SY77_GARAGE -> "FM 2-Step Ghost"
            FmDrumGenre.LOFI_TX81Z -> "FM Tape Ghost"
            FmDrumGenre.ANY -> "FM Ghost Snr"
        }

        val shakerArche = random.nextInt(3)
        val shaker = FmDrumPatch(
            voice = DrumVoice.SHAKER,
            carrierHz = random.nextDouble(860.0, 1580.0).toFloat(),
            decayMs = if (shakerArche == 0) random.nextDouble(52.0, 96.0).toFloat() else random.nextDouble(82.0, 148.0).toFloat(),
            algorithm = if (shakerArche == 2) FmAlgorithm.SERIAL_3_2_1 else FmAlgorithm.RING_MOD_12_3,
            mod1Ratio = pick(2.414f, 2.756f, 3.14f),
            mod1Index = random.nextDouble(5.2, 8.8).toFloat(),
            mod1DecayMs = random.nextDouble(42.0, 98.0).toFloat(),
            mod2Ratio = pick(4.17f, 4.65f, 5.23f),
            mod2Index = random.nextDouble(3.6, 7.0).toFloat(),
            mod2DecayMs = random.nextDouble(34.0, 82.0).toFloat(),
            op4Ratio = 7.17f,
            op4Index = random.nextDouble(1.8, 4.4).toFloat(),
            op4DecayMs = random.nextDouble(28.0, 65.0).toFloat(),
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.GABBER_DIST_FM) || shakerArche == 1) FmOperatorWaveform.ABS_SINE else FmOperatorWaveform.SINE,
            feedback = random.nextDouble(0.62, 0.92).toFloat(),
            fbDecayMs = random.nextDouble(42.0, 98.0).toFloat(),
            noiseMix = random.nextDouble(0.50, 0.74).toFloat(),
            noiseDecayMs = random.nextDouble(65.0, 138.0).toFloat(),
            noiseHpHz = random.nextDouble(4000.0, 6600.0).toFloat(),
            toneHz = if (targetGenre == FmDrumGenre.LOFI_TX81Z) random.nextDouble(6200.0, 8800.0).toFloat() else random.nextDouble(7800.0, 11400.0).toFloat(),
            attackMs = random.nextDouble(5.0, 18.0).toFloat(),
            drive = if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM)) 0.28f else 0.12f,
            opDetuneCents = if (targetGenre == FmDrumGenre.AMBIENT_BELL) 10f else 5f,
            vintageMode = vintage,
            articulation = if (random.nextBoolean()) VoiceArticulation.FORWARD else VoiceArticulation.BACKWARD,
            seed = nextSeed()
        ).validated()
        val shakerName = when (targetGenre) {
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.LIQUID_DNB, FmDrumGenre.DANCEHALL_90S, FmDrumGenre.AFRO_LOG_FM -> "FM Cabasa"
            FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.GLITCH_IDM -> "FM Bit Shaker"
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> "FM Grit Shaker"
            FmDrumGenre.AMBIENT_BELL -> "FM Glass Shk"
            FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z -> "FM Dark Shaker"
            FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM -> "FM Laser Shk"
            FmDrumGenre.SY77_GARAGE -> "FM Skip Shk"
            FmDrumGenre.ANY -> "FM Shaker"
        }

        val isZapPerc = targetGenre in setOf(
            FmDrumGenre.HYPER_ZAP, FmDrumGenre.GLITCH_IDM, FmDrumGenre.DX_80S_ELECTRO,
            FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.DANCEHALL_90S, FmDrumGenre.TRANCE_PSY_FM
        )
        val isMetallicPerc = targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM)
        val fmPercTargetMidi = scale.quantizeSemitoneOffset(subKickMidi, if (isZapPerc) 24 else 31)
        val percVoice = FmDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = percussionScaleHz(fmPercTargetMidi, subKickMidi, scale, if (isZapPerc) 170f else 260f, if (isZapPerc) 330f else 510f),
            decayMs = when {
                isMetallicPerc -> random.nextDouble(135.0, 265.0).toFloat()
                isZapPerc -> random.nextDouble(92.0, 190.0).toFloat()
                else -> random.nextDouble(125.0, 250.0).toFloat()
            },
            algorithm = when {
                isMetallicPerc -> if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) FmAlgorithm.RING_MOD_12_3 else FmAlgorithm.PARALLEL_23_1
                isZapPerc -> FmAlgorithm.SERIAL_3_2_1
                else -> FmAlgorithm.Y_BRANCH_3_TO_12
            },
            mod1Ratio = when {
                isMetallicPerc -> if (targetGenre == FmDrumGenre.INDUSTRIAL_CLANG) 1.414f else 1.732f
                isZapPerc -> 2.0f
                targetGenre == FmDrumGenre.AFRO_LOG_FM -> 1.0f
                else -> 1.5f
            },
            mod1Index = when {
                isMetallicPerc -> random.nextDouble(2.6, 4.6).toFloat()
                isZapPerc -> random.nextDouble(0.8, 1.8).toFloat()
                else -> random.nextDouble(1.3, 2.7).toFloat()
            },
            mod1DecayMs = random.nextDouble(18.0, 62.0).toFloat(),
            mod2Ratio = if (isMetallicPerc) 4.65f else 3.0f,
            mod2Index = when {
                isMetallicPerc -> random.nextDouble(1.8, 3.8).toFloat()
                isZapPerc -> random.nextDouble(0.15, 0.55).toFloat()
                else -> random.nextDouble(0.3, 1.05).toFloat()
            },
            mod2DecayMs = random.nextDouble(10.0, 38.0).toFloat(),
            op4Ratio = if (isMetallicPerc) 7.42f else 4.0f,
            op4Index = if (isMetallicPerc) 1.4f else if (isZapPerc) 0.20f else 0.35f,
            op4DecayMs = 18f,
            operatorWaveform = when {
                isMetallicPerc -> FmOperatorWaveform.ABS_SINE
                isZapPerc -> FmOperatorWaveform.SINE
                else -> FmOperatorWaveform.HALF_SINE
            },
            feedback = if (isMetallicPerc) random.nextDouble(0.42, 0.74).toFloat() else random.nextDouble(0.02, 0.12).toFloat(),
            pitchSweepSemi = when {
                isMetallicPerc -> random.nextDouble(0.0, 5.0).toFloat()
                isZapPerc -> random.nextDouble(20.0, 32.0).toFloat()
                targetGenre == FmDrumGenre.AFRO_LOG_FM -> random.nextDouble(6.0, 14.0).toFloat()
                else -> random.nextDouble(9.0, 18.0).toFloat()
            },
            pitchDecayMs = if (isZapPerc) random.nextDouble(24.0, 54.0).toFloat() else random.nextDouble(20.0, 42.0).toFloat(),
            filterEnvSemi = if (isZapPerc) 18f else 10f,
            filterDecayMs = 75f,
            resonance = if (isZapPerc) 1.25f else 1.2f,
            toneHz = random.nextDouble(4200.0, 9200.0).toFloat(),
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) 0.32f else if (isZapPerc) 0.14f else 0.12f,
            driveCharacter = driveChar,
            opDetuneCents = if (targetGenre == FmDrumGenre.AMBIENT_BELL) 10f else 4f,
            transientIndexBoost = if (isZapPerc) 0.42f else 0.25f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val percVoiceName = when (targetGenre) {
            FmDrumGenre.HYPER_ZAP, FmDrumGenre.GLITCH_IDM, FmDrumGenre.TRANCE_PSY_FM -> "FM Laser Zap"
            FmDrumGenre.DANCEHALL_90S -> "FM Yard Zap"
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM -> "FM Syn Tom"
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM -> "FM Pipe Clang"
            FmDrumGenre.VOLCA_METALLIC -> "FM Agogo"
            FmDrumGenre.DIGITONE_CLUB -> "FM Mod Perc"
            FmDrumGenre.DUB_TECHNO_STAB -> "FM Dub Perc"
            FmDrumGenre.AMBIENT_BELL -> "FM Glass Perc"
            FmDrumGenre.LIQUID_DNB -> "FM Liquid Perc"
            FmDrumGenre.AFRO_LOG_FM -> "FM Talk Drum"
            FmDrumGenre.SY77_GARAGE -> "FM UKG Perc"
            FmDrumGenre.LOFI_TX81Z -> "FM Tape Bongo"
            FmDrumGenre.ANY -> "FM Talk Perc"
        }

        val isRideGenre = targetGenre in setOf(
            FmDrumGenre.LIQUID_DNB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z
        )
        val cymArche = random.nextInt(3)
        val cymbal = FmDrumPatch(
            voice = DrumVoice.CYMBAL,
            carrierHz = random.nextDouble(580.0, 1020.0).toFloat(),
            decayMs = if (isRideGenre) random.nextDouble(410.0, 680.0).toFloat() else random.nextDouble(250.0, 440.0).toFloat(),
            algorithm = if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM) || cymArche == 2) FmAlgorithm.RING_MOD_12_3 else FmAlgorithm.SERIAL_3_2_1,
            mod1Ratio = pick(2.414f, 2.756f, 3.14f),
            mod1Index = random.nextDouble(5.8, 9.8).toFloat(),
            mod1DecayMs = random.nextDouble(110.0, 265.0).toFloat(),
            mod2Ratio = if (targetGenre == FmDrumGenre.PC98_ARCADE_FM) 4.91f else pick(5.41f, 6.32f, 7.17f),
            mod2Index = random.nextDouble(4.8, 8.8).toFloat(),
            mod2DecayMs = random.nextDouble(90.0, 225.0).toFloat(),
            op4Ratio = if (targetGenre == FmDrumGenre.PC98_ARCADE_FM) 6.83f else pick(8.17f, 9.83f),
            op4Index = random.nextDouble(2.5, 5.4).toFloat(),
            op4DecayMs = random.nextDouble(70.0, 185.0).toFloat(),
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.GABBER_DIST_FM)) FmOperatorWaveform.ABS_SINE else FmOperatorWaveform.SINE,
            feedback = random.nextDouble(0.75, 0.97).toFloat(),
            fbDecayMs = random.nextDouble(105.0, 265.0).toFloat(),
            noiseMix = random.nextDouble(0.32, 0.62).toFloat(),
            noiseDecayMs = random.nextDouble(135.0, 295.0).toFloat(),
            noiseHpHz = random.nextDouble(6800.0, 10800.0).toFloat(),
            toneHz = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z)) 10800f else random.nextDouble(12800.0, 17400.0).toFloat(),
            drive = if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) 0.34f else 0.14f,
            driveCharacter = driveChar,
            opDetuneCents = if (isRideGenre) 11f else 15f,
            vintageMode = vintage,
            articulation = if (isRideGenre && random.nextBoolean()) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
            seed = nextSeed()
        ).validated()
        val cymbalName = when (targetGenre) {
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> "FM China Trash"
            FmDrumGenre.LIQUID_DNB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z -> "FM Ride Cym"
            FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.GLITCH_IDM -> "FM Bit Cymbal"
            FmDrumGenre.DIGITONE_CLUB -> "FM Digitone Cym"
            FmDrumGenre.DANCEHALL_90S -> "FM Yard Crash"
            FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM -> "FM Hyper Crash"
            FmDrumGenre.DX_80S_ELECTRO -> "FM 80s Crash"
            FmDrumGenre.AFRO_LOG_FM -> "FM Afro Wash"
            FmDrumGenre.SY77_GARAGE -> "FM UKG Splash"
            FmDrumGenre.ANY -> "FM Crash Cym"
        }

        val upperFmPads = listOf(
            ghostSnare to ghostSnareName,
            shaker to shakerName,
            percVoice to percVoiceName,
            cymbal to cymbalName
        )
        upperFmPads.forEachIndexed { idx, (patch, label) ->
            checked()
            val padIdx = 12 + idx
            pads.add(
                KitPad(
                    padIndex = padIdx,
                    name = label,
                    pcm = ShortArray(0),
                    muteGroup = 0,
                    fmPatch = patch
                )
            )
        }

        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            if (pad.padIndex in activePadIndices) pad.copy(pcm = render(pad.fmPatch!!, checkCancelled = checked)) else pad
        }
        val activeCount = pads.count { it.padIndex in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(pads, renderPad) else pads.mapIndexed(renderPad)
        checked()
        return result
    }
}
