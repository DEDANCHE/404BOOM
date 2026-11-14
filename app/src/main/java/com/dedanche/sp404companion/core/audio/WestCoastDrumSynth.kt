package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

/**
 * Analog wavefolder circuit model for the West-Coast Buchla/Serge percussion engine.
 */
enum class WavefolderTopology(val label: String) {
    BUCHLA_259("Buchla 259 Folder"),
    SERGE_WAVEFOLD("Serge Middle Slope"),
    LOCKHART_CASCADE("Lockhart BJT Fold"),
    CHEBYSHEV_WOOD("Hollow Wood Fold")
}

/**
 * Buchla 292 Vactrol Low-Pass Gate operating mode.
 */
enum class LpgMode(val label: String) {
    COMBO("LPG Combo (LP+VCA)"),
    FILTER_ONLY("LPG Low-Pass"),
    VCA_ONLY("LPG Vactrol VCA")
}

/**
 * 10 sound-design genres (+ ANY wildcard) for the [WST] West-Coast Wavefolder & LPG Engine.
 */
enum class WestCoastGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any West-Coast Style (Wildcard)", "Any WST", "Surprise Buchla & Serge wavefolder percussion roll"),
    BUCHLA_BONGO("Buchla 292 Bongo & Wood", "Buchla Bongo", "Vactrol bongo plonks, hollow woodblocks & warm kicks"),
    SERGE_MODULAR("Serge Wavefolder & Slope", "Serge Fold", "Asymmetric wavefolder kicks, slope zaps & kinetic perc"),
    WEST_INDUSTRIAL("West-Coast Industrial Clang", "WST Ind", "Through-zero FM metallics, folded snares & anvil gongs"),
    DON_CONGA("CalArts Organic & Conga", "CalArts Perc", "Multi-stage LPG congas, natural rim clicks, shakers & rides"),
    LIQUID_ACID_FOLD("Liquid Fold & Self-Osc LPG", "Liquid Fold", "Resonant LPG pings, squelch zaps & sharp folded hats"),
    TAPE_MODULAR_LOFI("12-Bit Tape Modular", "Tape Mod", "Dusty 12-bit Buchla strikes, soft brush ghosts & muted claps"),
    COMPLEX_LASER_TRAP("Complex Osc Laser & Trap", "Complex Zap", "Sub-folded kicks, rapid pitch-drop zaps & folded cowbells"),
    BRONZE_FOLD("Folded Bronze & Gamelan", "Bronze Fold", "Inharmonic ratio modulators feeding Lockharts & bronze crash"),
    DANCEHALL_90S("90s Dancehall Folded Riddim", "90s Dancehall", "Sub-blended yard kicks, folded timbale rims, laser zaps & 12-bit vactrols"),
    VACTROL_GLITCH("Vactrol Micro-Noise & Glitch", "Vactrol Gl", "Pinging resonant LPG bursts, stepped symmetry & razor hats"),
    CLUB_WEST_GROOVE("West-Coast Club 4x4", "WST Club", "Punchy folded 4x4 kicks, snappy LPG claps, open hats & blocks")
}

data class WestCoastDrumPatch(
    val voice: DrumVoice,
    val carrierHz: Float,
    val decayMs: Float,
    val topology: WavefolderTopology = WavefolderTopology.BUCHLA_259,
    val lpgMode: LpgMode = LpgMode.COMBO,
    val foldDrive: Float = 2.4f,         // 0.0..8.0 pre-folder wavefolding gain
    val foldSymmetry: Float = 0.12f,     // -0.6..0.6 DC bias before wavefolder (even vs odd harmonics)
    val foldEnvAmount: Float = 0.65f,    // 0.0..1.0 envelope modulation depth on wavefolder gain
    val symmetryModDepth: Float = 0.0f,  // 0.0..1.0 modulator-driven dynamic symmetry bias depth
    val modRatio: Float = 1.414f,        // 0.25..16.0 complex oscillator modulator ratio
    val modIndex: Float = 1.6f,          // 0.0..10.0 linear FM index into carrier
    val modDecayMs: Float = 42f,         // 4..600 ms modulator index decay
    val modFeedback: Float = 0.0f,       // 0.0..0.75 modulator operator self-feedback
    val subMix: Float = 0.0f,            // 0.0..0.80 Buchla 259 -1 octave sub-harmonic blend
    val steppedModRateHz: Float = 0.0f,  // 0.0..120.0 Hz Buchla 266 stepped sample-and-hold voltage rate
    val vactrolRingMs: Float = 95f,      // 15..900 ms slow secondary LDR optocoupler vactrol tail
    val lpgResonance: Float = 1.6f,      // 0.6..6.5 vactrol low-pass gate resonance (pings on impulse)
    val pitchSweepSemi: Float = 0f,      // -24..48 semitones strike pitch envelope
    val pitchDecayMs: Float = 26f,       // 2..300 ms pitch sweep decay
    val noiseMix: Float = 0.08f,         // 0.0..1.0 noise burst blend for snares/claps/hats/shakers
    val noiseDecayMs: Float = 50f,       // 5..800 ms noise burst decay
    val noiseHpHz: Float = 2200f,        // 200..14000 Hz noise high-pass
    val toneHz: Float = 9500f,           // 350..18500 Hz vactrol maximum open cutoff
    val drive: Float = 0.14f,            // 0..1 post-LPG output saturation
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val attackMs: Float = 0.5f,          // 0.1..30 ms vactrol opto turn-on
    val transientPunch: Float = 0.18f,   // -1..1 transient multiplier
    val level: Float = 0.88f,            // 0..1
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.BUTTERWORTH_IIR,
    val articulation: VoiceArticulation = VoiceArticulation.STANDARD,
    val seed: Int = 1
)

/**
 * Pure Kotlin [WST] West-Coast Wavefolder & Vactrol Low-Pass Gate Percussion Synthesizer.
 *
 * Models a Buchla 259 / Serge complex oscillator (linear FM + symmetry-biased multi-stage
 * wavefolder) routed through a dual-time-constant Buchla 292 Vactrol Low-Pass Gate.
 */
object WestCoastDrumSynth {
    const val SAMPLE_RATE = 48000

    private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
        (if (isFinite()) this else fallback).coerceIn(min, max)

    fun resolveGenre(genre: WestCoastGenre, random: Random = Random.Default): WestCoastGenre {
        if (genre != WestCoastGenre.ANY) return genre
        val candidates = WestCoastGenre.entries.filter { it != WestCoastGenre.ANY }
        return candidates[random.nextInt(candidates.size)]
    }

    private const val LN2 = 0.6931471805599453

    private fun logCosh(a: Double): Double {
        val absA = abs(a)
        return absA + ln(1.0 + exp(-2.0 * absA)) - LN2
    }

    /** Evaluates raw inner wavefolder shape `g(u)` for a biased input `u = x + symmetry`. */
    private fun rawFolderEval(u: Double, topology: WavefolderTopology): Double = when (topology) {
        WavefolderTopology.BUCHLA_259 ->
            sin(u * (PI * 0.5)) * 0.72 + sin(u * (PI * 1.15)) * 0.28
        WavefolderTopology.SERGE_WAVEFOLD ->
            sin(u * 1.45) + 0.35 * sin(u * 2.9 + 0.3)
        WavefolderTopology.LOCKHART_CASCADE ->
            u - 0.82 * tanh(u * 1.35) + 0.45 * sin(u * PI)
        WavefolderTopology.CHEBYSHEV_WOOD -> {
            val c = u.coerceIn(-1.5, 1.5)
            val t2 = 2.0 * c * c - 1.0
            val t3 = 4.0 * c * c * c - 3.0 * c
            val baseVal = c * 0.65 + t3 * 0.35 + t2 * 0.18
            baseVal - 0.85 * (u - c)
        }
    }

    /** Closed-form first antiderivative `G(u) = integral g(u) du` for ADAA-1 anti-aliased wavefolding. */
    private fun folderAntiderivative(u: Double, topology: WavefolderTopology): Double = when (topology) {
        WavefolderTopology.BUCHLA_259 ->
            -cos(u * (PI * 0.5)) * (0.72 / (PI * 0.5)) - cos(u * (PI * 1.15)) * (0.28 / (PI * 1.15))
        WavefolderTopology.SERGE_WAVEFOLD ->
            -cos(u * 1.45) / 1.45 - (0.35 / 2.9) * cos(u * 2.9 + 0.3)
        WavefolderTopology.LOCKHART_CASCADE ->
            0.5 * u * u - (0.82 / 1.35) * logCosh(u * 1.35) - (0.45 / PI) * cos(u * PI)
        WavefolderTopology.CHEBYSHEV_WOOD -> {
            val c = u.coerceIn(-1.5, 1.5)
            val c2 = c * c
            // integral of (-0.40 c + 0.36 c^2 + 1.40 c^3 - 0.18) plus smooth slope foldback past +/-1.5
            val poly = -0.20 * c2 + 0.12 * c2 * c + 0.35 * c2 * c2 - 0.18 * c
            val edgeVal = c * 0.65 + (4.0 * c2 * c - 3.0 * c) * 0.35 + (2.0 * c2 - 1.0) * 0.18
            val excess = u - c
            poly + edgeVal * excess - 0.425 * excess * excess
        }
    }

    private fun finalizeFold(innerDiff: Double, topology: WavefolderTopology): Double = when (topology) {
        WavefolderTopology.BUCHLA_259 -> innerDiff
        WavefolderTopology.SERGE_WAVEFOLD -> tanh(innerDiff * 0.85)
        WavefolderTopology.LOCKHART_CASCADE -> sin(innerDiff * 1.15)
        WavefolderTopology.CHEBYSHEV_WOOD -> tanh(innerDiff)
    }

    /**
     * Stateful 1st-order ADAA wavefolder evaluator helper that cleanly cancels DC bias (`g(symmetry)`)
     * while remaining aliasing-free even under rapid envelope or modulator-driven symmetry sweeps.
     */
    private class FolderAdaaState(initialU: Double, private val topology: WavefolderTopology) {
        private var uPrev: Double = initialU
        private var gPrev: Double = folderAntiderivative(initialU, topology)

        fun process(x: Double, symmetry: Double): Double {
            val u = x + symmetry
            val du = u - uPrev
            val gCur = folderAntiderivative(u, topology)
            val rawAvg = if (abs(du) > 1e-5) {
                (gCur - gPrev) / du
            } else {
                rawFolderEval(0.5 * (u + uPrev), topology)
            }
            uPrev = u
            gPrev = gCur
            val centerOffset = rawFolderEval(symmetry, topology)
            return finalizeFold(rawAvg - centerOffset, topology)
        }
    }

    /**
     * Renders a [WestCoastDrumPatch] at 2x oversampling (96 kHz) and decimates to 48 kHz mono 16-bit PCM.
     */
    fun render(patch: WestCoastDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val rng = FastAudioRng(patch.seed.toLong() xor 0x3C6EF372FE94F82AL)
        val carrierBaseHz = patch.carrierHz.bounded(120f, 24f, 10000f).toDouble()
        val fastDecaySec = patch.decayMs.bounded(180f, 20f, 1600f) / 1000.0
        val vactrolRingSec = patch.vactrolRingMs.bounded(95f, 15f, 900f) / 1000.0
        val foldDrive = patch.foldDrive.bounded(2.4f, 0f, 8f).toDouble()
        val symmetry = patch.foldSymmetry.bounded(0.12f, -0.6f, 0.6f).toDouble()
        val foldEnvAmt = patch.foldEnvAmount.bounded(0.65f, 0f, 1f).toDouble()
        val symModDepth = patch.symmetryModDepth.bounded(0f, 0f, 1f).toDouble()
        val modRatio = patch.modRatio.bounded(1.414f, 0.25f, 16f).toDouble()
        val modIndex = patch.modIndex.bounded(1.6f, 0f, 10f).toDouble()
        val modDecaySec = patch.modDecayMs.bounded(42f, 4f, 600f) / 1000.0
        val modFeedback = patch.modFeedback.bounded(0f, 0f, 0.75f).toDouble()
        val subMix = patch.subMix.bounded(0f, 0f, 0.8f).toDouble()
        val steppedModRate = patch.steppedModRateHz.bounded(0f, 0f, 120f).toDouble()
        val lpgQ = patch.lpgResonance.bounded(1.6f, 0.6f, 6.5f).toDouble()
        val pitchSweepSemi = patch.pitchSweepSemi.bounded(0f, -24f, 48f).toDouble()
        val pitchDecaySec = patch.pitchDecayMs.bounded(26f, 2f, 300f) / 1000.0
        val noiseMix = patch.noiseMix.bounded(0.08f, 0f, 1f).toDouble()
        val noiseDecaySec = patch.noiseDecayMs.bounded(50f, 5f, 800f) / 1000.0
        val noiseHpHz = patch.noiseHpHz.bounded(2200f, 200f, 14000f).toDouble()
        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.25)
        val openCutoffHz = patch.toneHz.bounded(9500f, 350f, 18500f).toDouble() * (0.68 + 0.32 * dynamic)
        val drive = patch.drive.bounded(0.14f, 0f, 1f).toDouble()
        val attackSec = (patch.attackMs.bounded(0.5f, 0.1f, 30f) / 1000.0) * (1.0 + (1.0 - dynamic) * 1.1)
        val level = patch.level.bounded(0.88f, 0f, 1f).toDouble()

        val oversample = 2
        val renderRate = SAMPLE_RATE * oversample
        val maxTailSec = max(max(fastDecaySec * 2.3, vactrolRingSec * 3.0), if (noiseMix > 0.04) noiseDecaySec * 2.3 else 0.0)
        val totalSec = (maxTailSec + 0.045).coerceIn(0.06, 2.0)
        val length = (totalSec * SAMPLE_RATE).roundToInt().coerceAtLeast(1)
        val renderLen = length * oversample
        val pcm = ShortArray(length)

        val lpgFilter = ResonantSvf(openCutoffHz, lpgQ, renderRate, sidNonlinear = (lpgQ > 2.2))
        val vcaFlatFilter = ResonantSvf(openCutoffHz, 0.707, renderRate)
        val noiseBandFilter = ResonantSvf(
            (noiseHpHz * 1.4).coerceIn(500.0, 15000.0),
            if (patch.voice == DrumVoice.CLAP) 1.55 else 1.1,
            renderRate
        )
        val noiseHpAlpha = 1.0 - exp(-2.0 * PI * noiseHpHz / renderRate)
        var noiseLp = 0.0

        val fastStep = exp(-1.0 / (fastDecaySec * renderRate))
        val ringStep = exp(-1.0 / (vactrolRingSec * renderRate))
        val modStep = exp(-1.0 / (modDecaySec * renderRate))
        val pitchStep = exp(-1.0 / (pitchDecaySec * renderRate))
        val noiseStep = exp(-1.0 / (noiseDecaySec * renderRate))

        var fastEnv = 1.0
        var ringEnv = 1.0
        var modEnv = 1.0
        var pitchEnv = 1.0
        var noiseEnv = 1.0

        val isClap = patch.voice == DrumVoice.CLAP
        val isHatOrCymbal = patch.voice in setOf(DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL)

        var carPhase = 0.0
        var subPhase = 0.0
        var modPhase = if (isHatOrCymbal || modFeedback > 0.05) rng.nextUnitDouble() else 0.0
        var prevModSig = 0.0
        val folderAdaa = FolderAdaaState(symmetry, patch.topology)
        var dcXPrev = 0.0
        var dcYPrev = 0.0
        val dcBlockCoeff = exp(-2.0 * PI * 6.0 / renderRate) // 6 Hz DC block at 96 kHz oversample
        var vactrolSlew = 0.0
        val vactrolTurnOnAlpha = 1.0 - exp(-1.0 / (max(0.00045, attackSec * 0.45) * renderRate))
        val vactrolReleaseBaseAlpha = 1.0 - exp(-1.0 / (0.0022 * renderRate))
        val steppedSamples = if (steppedModRate > 0.5) (renderRate / steppedModRate).roundToInt().coerceAtLeast(32) else 0
        var steppedCounter = 0
        var steppedVal = if (steppedSamples > 0) rng.nextSignedDouble() else 0.0
        val tap1 = (0.011 * renderRate).roundToInt()
        val tap2 = (0.023 * renderRate).roundToInt()
        val tap3 = (0.036 * renderRate).roundToInt()

        val postChain = PostChainProcessor(
            drive = drive,
            driveCharacter = patch.driveCharacter,
            vintageMode = patch.vintageMode,
            filterType = patch.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = (patch.voice == DrumVoice.KICK && drive > 0.0)
        )
        val voiceRefinement = VoiceRefinement(
            voice = patch.voice,
            articulation = patch.articulation,
            seed = patch.seed,
            sampleRate = renderRate,
            decay = max(fastDecaySec, vactrolRingSec)
        )

        val closedCutoffHz = if (isHatOrCymbal) {
            (carrierBaseHz * 2.2).coerceIn(1400.0, max(1450.0, openCutoffHz * 0.72))
        } else {
            (carrierBaseHz * 1.25).coerceIn(55.0, min(520.0, openCutoffHz * 0.35))
        }
        val releaseSamples = minOf(240, length / 6).toDouble().coerceAtLeast(8.0)

        for (i in 0 until renderLen) {
            if ((i and 2047) == 0) checkCancelled()
            val t = i.toDouble() / renderRate

            if (steppedSamples > 0) {
                steppedCounter++
                if (steppedCounter >= steppedSamples) {
                    steppedCounter = 0
                    steppedVal = rng.nextSignedDouble()
                }
            }

            // Dual-stage vactrol LDR curve with fast opto attack and independent CdS LDR non-exponential release
            val rawVactrolCv = fastEnv * 0.68 + ringEnv * 0.32
            if (rawVactrolCv >= vactrolSlew) {
                vactrolSlew += vactrolTurnOnAlpha * (rawVactrolCv - vactrolSlew)
            } else {
                val cdsReleaseAlpha = vactrolReleaseBaseAlpha * (0.28 + 0.52 * (1.0 - sqrt(vactrolSlew.coerceIn(0.0, 1.0))))
                vactrolSlew += cdsReleaseAlpha * (rawVactrolCv - vactrolSlew)
            }
            val vactrolCv = vactrolSlew.coerceIn(0.0, 1.0)

            // Instantaneous pitch (carrier + linear FM modulator with optional self-feedback, 266 S&H, & -1 oct sub)
            val pitchRatio = 2.0.pow((pitchSweepSemi * pitchEnv + steppedVal * 0.45 * (if (steppedSamples > 0) modEnv else 0.0)) / 12.0)
            val instCarHz = (carrierBaseHz * pitchRatio).coerceIn(22.0, 14000.0)
            val carInc = instCarHz / renderRate
            val modInc = (instCarHz * modRatio).coerceIn(10.0, renderRate * 0.44) / renderRate

            val modSig = sin(2.0 * PI * modPhase + modFeedback * prevModSig)
            prevModSig = modSig
            // Through-zero / linear FM phase displacement
            val fmOffset = (modSig * modIndex * modEnv * 0.35)
            val subOsc = if (subMix > 1e-4) tanh(sin(2.0 * PI * subPhase) * 1.35) * subMix else 0.0
            val carRaw = (sin(2.0 * PI * (carPhase + fmOffset)) + subOsc) / (1.0 + subMix * 0.35)

            // Dynamic wavefolding with high-carrier Nyquist attenuation, ADAA-1, and optional modulator / 266 S&H bias sweep
            val nyquistFoldAtten = 1.0 - ((instCarHz - 1400.0) / 5200.0).coerceIn(0.0, 0.78)
            val effFoldDrive = foldDrive * nyquistFoldAtten
            val dynamicFoldGain = 1.0 + effFoldDrive * (1.0 - foldEnvAmt + foldEnvAmt * fastEnv) * (0.65 + 0.35 * dynamic)
            val dynamicSymmetry = (symmetry * (0.4 + 0.6 * fastEnv) + modSig * symModDepth * modEnv * 0.35 + steppedVal * 0.18).coerceIn(-0.75, 0.75)
            val foldedRaw = folderAdaa.process(carRaw * dynamicFoldGain, dynamicSymmetry)
            val folded = foldedRaw - dcXPrev + dcBlockCoeff * dcYPrev
            dcXPrev = foldedRaw
            dcYPrev = folded

            val noiseSig = if (noiseMix > 1e-4 && noiseEnv > 1e-5) {
                val white = rng.nextSignedDouble()
                noiseLp += noiseHpAlpha * (white - noiseLp)
                val hp = white - noiseLp
                val bp = noiseBandFilter.processBandPass(hp) * 0.62 + hp * 0.38
                val clapMult = if (!isClap) {
                    1.0
                } else {
                    when {
                        i < tap1 -> exp(-(i.toDouble()) / (0.0030 * renderRate))
                        i < tap2 -> exp(-((i - tap1).toDouble()) / (0.0033 * renderRate))
                        i < tap3 -> exp(-((i - tap2).toDouble()) / (0.0037 * renderRate))
                        else -> 0.85
                    }
                }
                val nOut = bp * noiseEnv * clapMult * noiseMix * 0.92
                noiseEnv *= noiseStep
                nOut
            } else 0.0

            val strikePing = if (patch.lpgMode != LpgMode.VCA_ONLY && lpgQ > 1.7 && !isHatOrCymbal) {
                (exp(-i.toDouble() / 10.0) - exp(-i.toDouble() / 28.0)) * ((lpgQ - 1.7) * 0.045)
            } else 0.0
            val sourceMix = folded * (1.0 - noiseMix * 0.45) + noiseSig + strikePing

            // Buchla 292 Vactrol LPG stage
            val gated = when (patch.lpgMode) {
                LpgMode.COMBO -> {
                    val lpgCutoff = closedCutoffHz + (openCutoffHz - closedCutoffHz) * vactrolCv.pow(1.45)
                    lpgFilter.setCutoff(lpgCutoff)
                    val lpOut = if (isHatOrCymbal) {
                        lpgFilter.processBandPass(sourceMix) * 0.55 + lpgFilter.processHighPass(sourceMix) * 0.45
                    } else {
                        lpgFilter.process(sourceMix)
                    }
                    lpOut * vactrolCv
                }
                LpgMode.FILTER_ONLY -> {
                    // Track vactrol optocoupler CV in FILTER_ONLY so vactrolSlew & LDR ring tail shape the cutoff sweep
                    val filterCv = (vactrolCv * 0.72 + ringEnv * 0.28).coerceIn(0.0, 1.0)
                    val lpgCutoff = closedCutoffHz + (openCutoffHz - closedCutoffHz) * filterCv.pow(1.25)
                    lpgFilter.setCutoff(lpgCutoff)
                    val lpOut = if (isHatOrCymbal) {
                        lpgFilter.processHighPass(sourceMix) * 0.72 + sourceMix * 0.28
                    } else {
                        lpgFilter.process(sourceMix)
                    }
                    lpOut * (0.22 * vactrolCv + 0.78 * ringEnv)
                }
                LpgMode.VCA_ONLY -> {
                    // Pure VCA mode: clean amplitude gate using flat-Q filter (no resonant LPF bump)
                    val shaped = if (isHatOrCymbal) vcaFlatFilter.processHighPass(sourceMix) else vcaFlatFilter.process(sourceMix)
                    shaped * vactrolCv
                }
            }

            val attackGain = if (t < attackSec) 0.5 * (1.0 - cos(PI * (t / attackSec))) else 1.0
            val frame = i / oversample
            val tailRelease = ((length - 1 - frame) / releaseSamples).coerceIn(0.0, 1.0)
            val punch = SynthAudioCommon.transientMultiplier(t, patch.transientPunch, 0.013, 0f)
            val totalGain = attackGain * tailRelease * level * velGain * punch

            if (postChain.step(i, voiceRefinement.process(gated, t, instCarHz), totalGain)) {
                val limited = postChain.outputSample
                pcm[frame] = (limited * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }

            carPhase = (carPhase + carInc).let { it - floor(it) }
            subPhase = (subPhase + carInc * 0.5).let { it - floor(it) }
            modPhase = (modPhase + modInc).let { it - floor(it) }
            fastEnv *= fastStep
            ringEnv *= ringStep
            modEnv *= modStep
            pitchEnv *= pitchStep
        }

        pcm[0] = 0
        pcm[pcm.lastIndex] = 0
        return SynthAudioCommon.trimRenderedTail(pcm)
    }

    /**
     * Generates a 16-pad West-Coast Wavefolder & Buchla LPG Drum/Percussion kit across Pads 1..16.
     */
    fun generateRandomWestCoastKit(
        genre: WestCoastGenre = WestCoastGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val targetGenre = resolveGenre(genre, random)
        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        fun renderPad(idx: Int, patch: WestCoastDrumPatch): ShortArray {
            checkCancelled()
            if (idx !in activePadIndices) return ShortArray(0)
            return AudioDecoder.matchHeadroom(render(patch, checkCancelled = checkCancelled), -15f)
        }

        val subKickMidi = MusicalScale.subKickMidiNote(rootNote)
        val subKickHz = Sub808Synth.noteToHz(subKickMidi).toFloat()
        val scaleNotes = Sub808Synth.padNotes(rootNote, scale)

        val vintage = when (targetGenre) {
            WestCoastGenre.TAPE_MODULAR_LOFI, WestCoastGenre.BUCHLA_BONGO, WestCoastGenre.DANCEHALL_90S -> VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (targetGenre) {
            WestCoastGenre.WEST_INDUSTRIAL, WestCoastGenre.VACTROL_GLITCH, WestCoastGenre.LIQUID_ACID_FOLD -> DriveCharacter.WAVEFOLD
            WestCoastGenre.SERGE_MODULAR, WestCoastGenre.COMPLEX_LASER_TRAP -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }
        val mainTopology = when (targetGenre) {
            WestCoastGenre.BUCHLA_BONGO, WestCoastGenre.CLUB_WEST_GROOVE, WestCoastGenre.BRONZE_FOLD, WestCoastGenre.DANCEHALL_90S -> WavefolderTopology.BUCHLA_259
            WestCoastGenre.SERGE_MODULAR, WestCoastGenre.LIQUID_ACID_FOLD, WestCoastGenre.VACTROL_GLITCH -> WavefolderTopology.SERGE_WAVEFOLD
            WestCoastGenre.WEST_INDUSTRIAL, WestCoastGenre.COMPLEX_LASER_TRAP -> WavefolderTopology.LOCKHART_CASCADE
            WestCoastGenre.DON_CONGA, WestCoastGenre.TAPE_MODULAR_LOFI -> WavefolderTopology.CHEBYSHEV_WOOD
            WestCoastGenre.ANY -> WavefolderTopology.BUCHLA_259
        }

        val pads = ArrayList<KitPad>(16)

        // Pad 0: Main West-Coast Kick
        val kick1 = WestCoastDrumPatch(
            voice = DrumVoice.KICK,
            carrierHz = when (targetGenre) {
                WestCoastGenre.CLUB_WEST_GROOVE, WestCoastGenre.COMPLEX_LASER_TRAP -> random.nextDouble(44.0, 56.0).toFloat()
                WestCoastGenre.DON_CONGA, WestCoastGenre.TAPE_MODULAR_LOFI -> random.nextDouble(52.0, 68.0).toFloat()
                else -> random.nextDouble(46.0, 62.0).toFloat()
            },
            decayMs = when (targetGenre) {
                WestCoastGenre.TAPE_MODULAR_LOFI, WestCoastGenre.DON_CONGA -> random.nextDouble(160.0, 250.0).toFloat()
                else -> random.nextDouble(210.0, 360.0).toFloat()
            },
            topology = mainTopology,
            lpgMode = LpgMode.FILTER_ONLY,
            foldDrive = when (targetGenre) {
                WestCoastGenre.WEST_INDUSTRIAL, WestCoastGenre.SERGE_MODULAR -> random.nextDouble(2.6, 4.8).toFloat()
                else -> random.nextDouble(1.1, 2.5).toFloat()
            },
            foldSymmetry = random.nextDouble(0.06, 0.28).toFloat(),
            foldEnvAmount = 0.85f,
            modRatio = if (targetGenre == WestCoastGenre.WEST_INDUSTRIAL) 1.5f else 1.0f,
            modIndex = random.nextDouble(0.4, 1.8).toFloat(),
            modDecayMs = 22f,
            modFeedback = if (targetGenre == WestCoastGenre.WEST_INDUSTRIAL) 0.34f else 0.08f,
            subMix = when (targetGenre) {
                WestCoastGenre.CLUB_WEST_GROOVE, WestCoastGenre.COMPLEX_LASER_TRAP, WestCoastGenre.SERGE_MODULAR, WestCoastGenre.DANCEHALL_90S -> 0.36f
                else -> 0.22f
            },
            vactrolRingMs = random.nextDouble(90.0, 180.0).toFloat(),
            lpgResonance = if (targetGenre == WestCoastGenre.LIQUID_ACID_FOLD) 2.6f else 1.35f,
            pitchSweepSemi = when (targetGenre) {
                WestCoastGenre.COMPLEX_LASER_TRAP, WestCoastGenre.SERGE_MODULAR -> random.nextDouble(24.0, 36.0).toFloat()
                else -> random.nextDouble(16.0, 26.0).toFloat()
            },
            pitchDecayMs = random.nextDouble(18.0, 34.0).toFloat(),
            noiseMix = 0.04f,
            noiseDecayMs = 12f,
            toneHz = when (targetGenre) {
                WestCoastGenre.WEST_INDUSTRIAL -> 3400f
                else -> random.nextDouble(1600.0, 2900.0).toFloat()
            },
            drive = if (targetGenre == WestCoastGenre.WEST_INDUSTRIAL) 0.34f else 0.16f,
            driveCharacter = driveChar,
            transientPunch = 0.30f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val kick1Name = when (targetGenre) {
            WestCoastGenre.BUCHLA_BONGO -> "292 Kick"
            WestCoastGenre.SERGE_MODULAR -> "Serge Kick"
            WestCoastGenre.WEST_INDUSTRIAL -> "Lockhart Kick"
            WestCoastGenre.LIQUID_ACID_FOLD -> "Ping Kick"
            WestCoastGenre.CLUB_WEST_GROOVE -> "WST Club Kk"
            else -> "Folded Kick"
        }
        pads.add(KitPad(0, kick1Name, renderPad(0, kick1), muteGroup = 0, westCoastPatch = kick1))

        // Pad 1: Complex Sub / Pitch-Drop Kick (root-note tracked in sub octave)
        val kick2 = kick1.copy(
            carrierHz = subKickHz.coerceIn(36f, 66f),
            decayMs = random.nextDouble(240.0, 420.0).toFloat(),
            lpgMode = LpgMode.COMBO,
            foldDrive = random.nextDouble(1.6, 3.6).toFloat(),
            symmetryModDepth = if (targetGenre in setOf(WestCoastGenre.SERGE_MODULAR, WestCoastGenre.WEST_INDUSTRIAL)) 0.32f else 0.12f,
            modRatio = 2.0f,
            modIndex = random.nextDouble(0.8, 2.2).toFloat(),
            vactrolRingMs = random.nextDouble(130.0, 260.0).toFloat(),
            pitchSweepSemi = random.nextDouble(22.0, 38.0).toFloat(),
            toneHz = random.nextDouble(1800.0, 3800.0).toFloat(),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(1, "259 Sub ${Sub808Synth.noteName(subKickMidi)}", renderPad(1, kick2), muteGroup = 0, westCoastPatch = kick2))

        // Pad 2: Wavefolded + Vactrol Snare
        val snare = WestCoastDrumPatch(
            voice = DrumVoice.SNARE,
            carrierHz = random.nextDouble(155.0, 225.0).toFloat(),
            decayMs = random.nextDouble(95.0, 175.0).toFloat(),
            topology = mainTopology,
            lpgMode = LpgMode.COMBO,
            foldDrive = random.nextDouble(2.4, 5.2).toFloat(),
            foldSymmetry = random.nextDouble(0.10, 0.35).toFloat(),
            foldEnvAmount = 0.72f,
            modRatio = 2.13f,
            modIndex = random.nextDouble(2.2, 4.6).toFloat(),
            modDecayMs = random.nextDouble(24.0, 52.0).toFloat(),
            modFeedback = if (targetGenre == WestCoastGenre.WEST_INDUSTRIAL) 0.28f else 0.10f,
            vactrolRingMs = random.nextDouble(65.0, 130.0).toFloat(),
            lpgResonance = 1.75f,
            pitchSweepSemi = random.nextDouble(8.0, 16.0).toFloat(),
            pitchDecayMs = 14f,
            noiseMix = random.nextDouble(0.42, 0.68).toFloat(),
            noiseDecayMs = random.nextDouble(95.0, 175.0).toFloat(),
            noiseHpHz = 1750f,
            toneHz = random.nextDouble(7500.0, 12800.0).toFloat(),
            drive = if (targetGenre == WestCoastGenre.WEST_INDUSTRIAL) 0.32f else 0.16f,
            driveCharacter = driveChar,
            transientPunch = 0.25f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val snareName = when (targetGenre) {
            WestCoastGenre.TAPE_MODULAR_LOFI -> "12Bit Fold Snr"
            WestCoastGenre.WEST_INDUSTRIAL -> "Clang Snare"
            WestCoastGenre.SERGE_MODULAR -> "Serge Snare"
            else -> "292 Snare"
        }
        pads.add(KitPad(2, snareName, renderPad(2, snare), muteGroup = 0, westCoastPatch = snare))

        // Pad 3: West-Coast Clap
        val clap = WestCoastDrumPatch(
            voice = DrumVoice.CLAP,
            carrierHz = random.nextDouble(280.0, 440.0).toFloat(),
            decayMs = if (targetGenre == WestCoastGenre.CLUB_WEST_GROOVE) random.nextDouble(140.0, 220.0).toFloat() else random.nextDouble(105.0, 185.0).toFloat(),
            topology = if (targetGenre == WestCoastGenre.WEST_INDUSTRIAL) WavefolderTopology.LOCKHART_CASCADE else WavefolderTopology.SERGE_WAVEFOLD,
            lpgMode = if (targetGenre == WestCoastGenre.CLUB_WEST_GROOVE || targetGenre == WestCoastGenre.BUCHLA_BONGO) LpgMode.COMBO else LpgMode.VCA_ONLY,
            foldDrive = random.nextDouble(2.2, 4.5).toFloat(),
            foldSymmetry = 0.22f,
            symmetryModDepth = if (targetGenre in setOf(WestCoastGenre.SERGE_MODULAR, WestCoastGenre.VACTROL_GLITCH)) 0.35f else 0.0f,
            modRatio = 3.17f,
            modIndex = random.nextDouble(2.6, 5.2).toFloat(),
            modDecayMs = 32f,
            vactrolRingMs = random.nextDouble(75.0, 145.0).toFloat(),
            lpgResonance = if (targetGenre == WestCoastGenre.LIQUID_ACID_FOLD) 2.5f else 1.55f,
            noiseMix = if (targetGenre == WestCoastGenre.TAPE_MODULAR_LOFI) 0.72f else 0.85f,
            noiseDecayMs = random.nextDouble(115.0, 185.0).toFloat(),
            noiseHpHz = if (targetGenre == WestCoastGenre.TAPE_MODULAR_LOFI) 1150f else 1450f,
            toneHz = random.nextDouble(6200.0, 11400.0).toFloat(),
            drive = 0.18f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            articulation = if (targetGenre == WestCoastGenre.TAPE_MODULAR_LOFI) VoiceArticulation.MUTED else VoiceArticulation.STANDARD,
            seed = nextSeed()
        ).validated()
        val clapName = when (targetGenre) {
            WestCoastGenre.CLUB_WEST_GROOVE -> "WST Club Clap"
            WestCoastGenre.TAPE_MODULAR_LOFI -> "12Bit Clap"
            else -> "LPG Clap"
        }
        pads.add(KitPad(3, clapName, renderPad(3, clap), muteGroup = 0, westCoastPatch = clap))

        // Pads 4, 5, 6: Wavefolded Hats in ChokeGroups.HATS (MuteGroup 1)
        val hatCarrier = random.nextDouble(420.0, 740.0).toFloat()
        val hatTag = when (targetGenre) {
            WestCoastGenre.LIQUID_ACID_FOLD -> "Acid"
            WestCoastGenre.VACTROL_GLITCH -> "Glitch"
            WestCoastGenre.TAPE_MODULAR_LOFI -> "Tape"
            WestCoastGenre.BRONZE_FOLD -> "Bronze"
            else -> "Fold"
        }
        val hatClosed = WestCoastDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            carrierHz = hatCarrier,
            decayMs = if (targetGenre in setOf(WestCoastGenre.COMPLEX_LASER_TRAP, WestCoastGenre.VACTROL_GLITCH)) {
                random.nextDouble(22.0, 42.0).toFloat()
            } else {
                random.nextDouble(30.0, 56.0).toFloat()
            },
            topology = if (targetGenre == WestCoastGenre.LIQUID_ACID_FOLD) WavefolderTopology.SERGE_WAVEFOLD else WavefolderTopology.LOCKHART_CASCADE,
            lpgMode = if (targetGenre in setOf(WestCoastGenre.LIQUID_ACID_FOLD, WestCoastGenre.CLUB_WEST_GROOVE)) LpgMode.COMBO else LpgMode.VCA_ONLY,
            foldDrive = random.nextDouble(4.0, 6.8).toFloat(),
            foldSymmetry = 0.25f,
            symmetryModDepth = if (targetGenre in setOf(WestCoastGenre.BRONZE_FOLD, WestCoastGenre.VACTROL_GLITCH)) 0.45f else 0.15f,
            modRatio = if (targetGenre == WestCoastGenre.BRONZE_FOLD) 4.19f else 3.73f,
            modIndex = random.nextDouble(4.2, 7.6).toFloat(),
            modDecayMs = 26f,
            vactrolRingMs = random.nextDouble(22.0, 42.0).toFloat(),
            lpgResonance = if (targetGenre == WestCoastGenre.LIQUID_ACID_FOLD) 2.9f else 1.85f,
            noiseMix = if (targetGenre == WestCoastGenre.BUCHLA_BONGO) 0.42f else 0.52f,
            noiseDecayMs = 38f,
            noiseHpHz = if (targetGenre == WestCoastGenre.TAPE_MODULAR_LOFI) 5800f else 7400f,
            toneHz = if (targetGenre == WestCoastGenre.TAPE_MODULAR_LOFI) 10800f else 15800f,
            drive = 0.14f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(4, "$hatTag Cl Hat", renderPad(4, hatClosed), muteGroup = ChokeGroups.HATS, westCoastPatch = hatClosed))

        val hatPedal = hatClosed.copy(
            decayMs = random.nextDouble(42.0, 68.0).toFloat(),
            articulation = VoiceArticulation.PEDAL,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(5, "$hatTag Pd Hat", renderPad(5, hatPedal), muteGroup = ChokeGroups.HATS, westCoastPatch = hatPedal))

        val hatOpen = hatClosed.copy(
            voice = DrumVoice.OPEN_HAT,
            decayMs = random.nextDouble(185.0, 360.0).toFloat(),
            vactrolRingMs = random.nextDouble(150.0, 290.0).toFloat(),
            noiseDecayMs = 260f,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(6, "$hatTag Op Hat", renderPad(6, hatOpen), muteGroup = ChokeGroups.HATS, westCoastPatch = hatOpen))

        // Pad 7: Vactrol Woodblock / Sidestick Rim
        val rim = WestCoastDrumPatch(
            voice = DrumVoice.RIMSHOT,
            carrierHz = random.nextDouble(340.0, 560.0).toFloat(),
            decayMs = random.nextDouble(36.0, 68.0).toFloat(),
            topology = WavefolderTopology.CHEBYSHEV_WOOD,
            lpgMode = LpgMode.COMBO,
            foldDrive = random.nextDouble(1.8, 3.8).toFloat(),
            foldSymmetry = 0.18f,
            modRatio = 2.414f,
            modIndex = random.nextDouble(1.6, 3.2).toFloat(),
            modDecayMs = 16f,
            vactrolRingMs = random.nextDouble(30.0, 60.0).toFloat(),
            lpgResonance = 2.4f,
            pitchSweepSemi = 8f,
            pitchDecayMs = 8f,
            noiseMix = 0.14f,
            noiseDecayMs = 18f,
            toneHz = 6200f,
            articulation = if (targetGenre in setOf(WestCoastGenre.DON_CONGA, WestCoastGenre.TAPE_MODULAR_LOFI)) {
                VoiceArticulation.SIDESTICK
            } else {
                VoiceArticulation.STANDARD
            },
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(7, "292 Rim/Wood", renderPad(7, rim), muteGroup = 0, westCoastPatch = rim))

        // Pads 8..9: Signature Buchla 292 Vactrol Bongos (Low & High Toms)
        val tomNoteLo = scaleNotes.getOrElse(0) { rootNote } + 12
        val tomNoteHi = scaleNotes.getOrElse(3) { rootNote + 5 } + 12
        val bongoLo = WestCoastDrumPatch(
            voice = DrumVoice.TOM,
            carrierHz = Sub808Synth.noteToHz(tomNoteLo).toFloat().coerceIn(75f, 175f),
            decayMs = random.nextDouble(125.0, 225.0).toFloat(),
            topology = mainTopology,
            lpgMode = LpgMode.COMBO,
            foldDrive = random.nextDouble(2.0, 4.4).toFloat(),
            foldSymmetry = random.nextDouble(0.12, 0.34).toFloat(),
            modRatio = if (targetGenre == WestCoastGenre.BRONZE_FOLD) 2.756f else 1.5f,
            modIndex = random.nextDouble(1.4, 3.2).toFloat(),
            modDecayMs = 34f,
            subMix = 0.18f,
            vactrolRingMs = random.nextDouble(110.0, 220.0).toFloat(),
            lpgResonance = random.nextDouble(1.8, 3.2).toFloat(),
            pitchSweepSemi = random.nextDouble(9.0, 17.0).toFloat(),
            pitchDecayMs = 28f,
            noiseMix = 0.04f,
            toneHz = random.nextDouble(3600.0, 7400.0).toFloat(),
            drive = 0.16f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(8, "292 Bongo Lo", renderPad(8, bongoLo), muteGroup = 0, westCoastPatch = bongoLo))

        val bongoHi = bongoLo.copy(
            carrierHz = Sub808Synth.noteToHz(tomNoteHi).toFloat().coerceIn(135f, 310f),
            decayMs = random.nextDouble(95.0, 185.0).toFloat(),
            foldDrive = random.nextDouble(2.4, 5.0).toFloat(),
            vactrolRingMs = random.nextDouble(85.0, 175.0).toFloat(),
            pitchSweepSemi = random.nextDouble(10.0, 19.0).toFloat(),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(9, "292 Bongo Hi", renderPad(9, bongoHi), muteGroup = 0, westCoastPatch = bongoHi))

        // Pad 10: Serge Slope Zap / Pinging LPG Perc
        val isPingGenre = targetGenre in setOf(
            WestCoastGenre.SERGE_MODULAR, WestCoastGenre.LIQUID_ACID_FOLD,
            WestCoastGenre.COMPLEX_LASER_TRAP, WestCoastGenre.VACTROL_GLITCH, WestCoastGenre.DANCEHALL_90S
        )
        val perc = WestCoastDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = random.nextDouble(240.0, 480.0).toFloat(),
            decayMs = random.nextDouble(85.0, 165.0).toFloat(),
            topology = if (isPingGenre) WavefolderTopology.SERGE_WAVEFOLD else WavefolderTopology.BUCHLA_259,
            lpgMode = if (isPingGenre) LpgMode.FILTER_ONLY else LpgMode.COMBO,
            foldDrive = random.nextDouble(3.2, 6.2).toFloat(),
            foldSymmetry = random.nextDouble(0.15, 0.45).toFloat(),
            symmetryModDepth = if (isPingGenre || targetGenre == WestCoastGenre.BRONZE_FOLD) 0.55f else 0.22f,
            modRatio = 1.618f,
            modIndex = random.nextDouble(2.8, 6.0).toFloat(),
            modDecayMs = 48f,
            vactrolRingMs = random.nextDouble(90.0, 190.0).toFloat(),
            lpgResonance = if (isPingGenre) random.nextDouble(3.8, 5.8).toFloat() else random.nextDouble(1.8, 3.0).toFloat(),
            pitchSweepSemi = if (isPingGenre) random.nextDouble(22.0, 40.0).toFloat() else random.nextDouble(10.0, 20.0).toFloat(),
            pitchDecayMs = random.nextDouble(20.0, 46.0).toFloat(),
            noiseMix = 0.05f,
            toneHz = random.nextDouble(4800.0, 10500.0).toFloat(),
            drive = 0.22f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val percName = when {
            targetGenre == WestCoastGenre.DANCEHALL_90S -> "Yard Zap"
            isPingGenre -> "Serge Zap"
            targetGenre == WestCoastGenre.DON_CONGA -> "CalArts Wood"
            else -> "292 Plonk"
        }
        pads.add(KitPad(10, percName, renderPad(10, perc), muteGroup = 0, westCoastPatch = perc))

        // Pad 11: Folded Metallic Bell / Cowbell
        val cowbell = WestCoastDrumPatch(
            voice = DrumVoice.COWBELL,
            carrierHz = when (targetGenre) {
                WestCoastGenre.BRONZE_FOLD -> random.nextDouble(440.0, 560.0).toFloat()
                WestCoastGenre.COMPLEX_LASER_TRAP -> random.nextDouble(540.0, 680.0).toFloat()
                else -> random.nextDouble(500.0, 620.0).toFloat()
            },
            decayMs = if (targetGenre == WestCoastGenre.BRONZE_FOLD) random.nextDouble(180.0, 320.0).toFloat() else random.nextDouble(110.0, 210.0).toFloat(),
            topology = if (targetGenre == WestCoastGenre.BUCHLA_BONGO) WavefolderTopology.BUCHLA_259 else WavefolderTopology.LOCKHART_CASCADE,
            lpgMode = LpgMode.COMBO,
            foldDrive = random.nextDouble(3.0, 5.6).toFloat(),
            foldSymmetry = 0.14f,
            symmetryModDepth = if (targetGenre in setOf(WestCoastGenre.BRONZE_FOLD, WestCoastGenre.WEST_INDUSTRIAL)) 0.42f else 0.15f,
            modRatio = if (targetGenre == WestCoastGenre.BRONZE_FOLD) 2.414f else 1.4815f,
            modIndex = random.nextDouble(2.6, 5.2).toFloat(),
            modDecayMs = 85f,
            modFeedback = if (targetGenre in setOf(WestCoastGenre.BRONZE_FOLD, WestCoastGenre.WEST_INDUSTRIAL)) 0.42f else 0.16f,
            vactrolRingMs = random.nextDouble(125.0, 260.0).toFloat(),
            lpgResonance = if (targetGenre == WestCoastGenre.LIQUID_ACID_FOLD) 3.4f else 2.4f,
            noiseMix = 0.06f,
            toneHz = random.nextDouble(7800.0, 13200.0).toFloat(),
            drive = 0.20f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val bellName = when (targetGenre) {
            WestCoastGenre.BRONZE_FOLD -> "Bronze Bell"
            WestCoastGenre.WEST_INDUSTRIAL -> "Anvil Clank"
            WestCoastGenre.COMPLEX_LASER_TRAP -> "Folded Bell"
            else -> "259 Cowbell"
        }
        pads.add(KitPad(11, bellName, renderPad(11, cowbell), muteGroup = 0, westCoastPatch = cowbell))

        // Pads 12..15: 4 West-Coast Drum & Percussion Voices (Ghost Snare, Folded Shaker, Talking Bongo/Zap, Folded Crash/Ride)
        val ghostSnare = snare.copy(
            carrierHz = (snare.carrierHz * random.nextDouble(1.24, 1.46).toFloat()).coerceIn(210f, 360f),
            decayMs = random.nextDouble(48.0, 88.0).toFloat(),
            vactrolRingMs = random.nextDouble(35.0, 72.0).toFloat(),
            noiseDecayMs = random.nextDouble(42.0, 82.0).toFloat(),
            foldDrive = (snare.foldDrive * 0.75f).coerceIn(0.8f, 6.0f),
            articulation = if (targetGenre in setOf(
                    WestCoastGenre.TAPE_MODULAR_LOFI, WestCoastGenre.DON_CONGA, WestCoastGenre.BUCHLA_BONGO
                )
            ) VoiceArticulation.MUTED else VoiceArticulation.SLAP,
            seed = nextSeed()
        ).validated()
        val ghostSnareName = when (targetGenre) {
            WestCoastGenre.TAPE_MODULAR_LOFI, WestCoastGenre.DON_CONGA -> "Mod Brush Ghst"
            WestCoastGenre.WEST_INDUSTRIAL -> "Fold Grit Ghst"
            WestCoastGenre.SERGE_MODULAR -> "Serge Ghost"
            else -> "292 Ghost Snr"
        }

        val shaker = WestCoastDrumPatch(
            voice = DrumVoice.SHAKER,
            carrierHz = random.nextDouble(1350.0, 2400.0).toFloat(),
            decayMs = random.nextDouble(62.0, 125.0).toFloat(),
            topology = if (targetGenre in setOf(WestCoastGenre.DON_CONGA, WestCoastGenre.BUCHLA_BONGO)) {
                WavefolderTopology.CHEBYSHEV_WOOD
            } else {
                WavefolderTopology.SERGE_WAVEFOLD
            },
            lpgMode = if (targetGenre == WestCoastGenre.LIQUID_ACID_FOLD) LpgMode.COMBO else LpgMode.VCA_ONLY,
            foldDrive = random.nextDouble(3.4, 6.2).toFloat(),
            foldSymmetry = 0.28f,
            symmetryModDepth = if (targetGenre == WestCoastGenre.VACTROL_GLITCH) 0.50f else 0.15f,
            modRatio = 4.31f,
            modIndex = random.nextDouble(4.6, 8.2).toFloat(),
            modDecayMs = 68f,
            vactrolRingMs = random.nextDouble(55.0, 115.0).toFloat(),
            lpgResonance = 1.6f,
            noiseMix = random.nextDouble(0.70, 0.88).toFloat(),
            noiseDecayMs = random.nextDouble(65.0, 125.0).toFloat(),
            noiseHpHz = random.nextDouble(6200.0, 9200.0).toFloat(),
            toneHz = random.nextDouble(11500.0, 16200.0).toFloat(),
            attackMs = random.nextDouble(6.0, 14.0).toFloat(),
            drive = 0.14f,
            vintageMode = vintage,
            articulation = if (random.nextBoolean()) VoiceArticulation.FORWARD else VoiceArticulation.BACKWARD,
            seed = nextSeed()
        ).validated()
        val shakerName = when (targetGenre) {
            WestCoastGenre.DON_CONGA, WestCoastGenre.BUCHLA_BONGO -> "292 Cabasa"
            WestCoastGenre.VACTROL_GLITCH, WestCoastGenre.SERGE_MODULAR -> "Serge Shaker"
            WestCoastGenre.TAPE_MODULAR_LOFI -> "Tape Shaker"
            else -> "Fold Shaker"
        }

        val upperPerc = WestCoastDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = random.nextDouble(320.0, 620.0).toFloat(),
            decayMs = random.nextDouble(95.0, 195.0).toFloat(),
            topology = mainTopology,
            lpgMode = LpgMode.COMBO,
            foldDrive = random.nextDouble(2.8, 5.4).toFloat(),
            foldSymmetry = random.nextDouble(-0.35, 0.35).toFloat(),
            symmetryModDepth = 0.35f,
            modRatio = 2.756f,
            modIndex = random.nextDouble(2.2, 5.0).toFloat(),
            modDecayMs = 46f,
            modFeedback = if (targetGenre in setOf(WestCoastGenre.WEST_INDUSTRIAL, WestCoastGenre.BRONZE_FOLD, WestCoastGenre.VACTROL_GLITCH)) 0.35f else 0.12f,
            steppedModRateHz = when (targetGenre) {
                WestCoastGenre.VACTROL_GLITCH -> random.nextDouble(22.0, 58.0).toFloat()
                WestCoastGenre.SERGE_MODULAR -> random.nextDouble(14.0, 32.0).toFloat()
                else -> 0f
            },
            vactrolRingMs = random.nextDouble(85.0, 180.0).toFloat(),
            lpgResonance = 2.8f,
            pitchSweepSemi = random.nextDouble(-10.0, 18.0).toFloat(),
            pitchDecayMs = random.nextDouble(22.0, 52.0).toFloat(),
            noiseMix = 0.06f,
            toneHz = random.nextDouble(5200.0, 11200.0).toFloat(),
            drive = 0.18f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val upperPercName = when (targetGenre) {
            WestCoastGenre.BUCHLA_BONGO, WestCoastGenre.DON_CONGA -> "Talk Bongo"
            WestCoastGenre.COMPLEX_LASER_TRAP, WestCoastGenre.LIQUID_ACID_FOLD -> "259 Squelch"
            WestCoastGenre.BRONZE_FOLD, WestCoastGenre.WEST_INDUSTRIAL -> "Folded Pipe"
            else -> "Wave Perc"
        }

        val isRide = targetGenre in setOf(
            WestCoastGenre.TAPE_MODULAR_LOFI, WestCoastGenre.DON_CONGA, WestCoastGenre.BRONZE_FOLD
        )
        val cymbal = WestCoastDrumPatch(
            voice = DrumVoice.CYMBAL,
            carrierHz = random.nextDouble(580.0, 920.0).toFloat(),
            decayMs = if (isRide) random.nextDouble(360.0, 620.0).toFloat() else random.nextDouble(240.0, 420.0).toFloat(),
            topology = WavefolderTopology.LOCKHART_CASCADE,
            lpgMode = LpgMode.VCA_ONLY,
            foldDrive = random.nextDouble(4.5, 7.2).toFloat(),
            foldSymmetry = 0.22f,
            modRatio = 5.41f,
            modIndex = random.nextDouble(5.8, 9.2).toFloat(),
            modDecayMs = random.nextDouble(120.0, 260.0).toFloat(),
            vactrolRingMs = if (isRide) random.nextDouble(340.0, 560.0).toFloat() else random.nextDouble(220.0, 390.0).toFloat(),
            lpgResonance = 2.0f,
            noiseMix = random.nextDouble(0.38, 0.62).toFloat(),
            noiseDecayMs = random.nextDouble(220.0, 460.0).toFloat(),
            noiseHpHz = 7600f,
            toneHz = if (targetGenre == WestCoastGenre.TAPE_MODULAR_LOFI) 11800f else 15800f,
            drive = if (targetGenre == WestCoastGenre.WEST_INDUSTRIAL) 0.28f else 0.14f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            articulation = if (isRide && random.nextBoolean()) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
            seed = nextSeed()
        ).validated()
        val cymbalName = when {
            targetGenre in setOf(WestCoastGenre.WEST_INDUSTRIAL, WestCoastGenre.BRONZE_FOLD) -> "Fold Gong Cym"
            isRide -> "292 Ride Cym"
            else -> "Fold Crash"
        }

        listOf(
            ghostSnare to ghostSnareName,
            shaker to shakerName,
            upperPerc to upperPercName,
            cymbal to cymbalName
        ).forEachIndexed { idx, (patch, label) ->
            checkCancelled()
            val padIdx = 12 + idx
            pads.add(KitPad(padIdx, label, renderPad(padIdx, patch), muteGroup = 0, westCoastPatch = patch))
        }

        return pads
    }
}
