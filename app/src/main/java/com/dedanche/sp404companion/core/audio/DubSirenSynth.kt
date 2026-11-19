package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
    (if (isFinite()) this else fallback).coerceIn(min, max)

enum class DubSirenGenre(val shortLabel: String) {
    ANY("ANY"),
    ROOTS_DUB_SIREN("ROOTS DUB"),
    STEPPERS_ALARM("STEPPERS"),
    DANCEHALL_LASER("LASER FX"),
    SOUNDSYSTEM_DROP("SOUNDSYS"),
    SPACE_ECHO_SFX("SPACE ECHO"),
    JUNGLE_RUDEBOY("RUDEBOY");
    val label: String get() = shortLabel
}

enum class SirenWaveMode(val shortLabel: String) {
    CLASSIC_SIREN("SIREN"),
    STEPPED_ARP("STEPPED"),
    LASER_ZAP("LASER"),
    HORN_RISER("RISER"),
    SPACE_ECHO_CHIRP("CHIRP"),
    TAPE_REWIND("REWIND")
}

/** Analog Dual-555 / Benidub DS01 LFO modulation shapes. */
enum class SirenLfoShape(val shortLabel: String) {
    SINE("SIN"),
    TRIANGLE("TRI"),
    EXP_RAMP_DOWN("FALL"),
    EXP_RAMP_UP("RISE"),
    SQUARE_SLEW("SQR"),
    SAMPLE_HOLD("S&H")
}

/** Roland RE-201 Space Echo multi-head playback selector modes. */
enum class SpaceEchoMode(val shortLabel: String) {
    SINGLE_HEAD("1-HD"),
    DUAL_HEAD("2-HD"),
    TRIPLE_HEAD_DUB("3-HD"),
    PING_PONG_TRIPLET("TRIP")
}

data class DubSirenPatch(
    val mode: SirenWaveMode = SirenWaveMode.CLASSIC_SIREN,
    val carrierHz: Float = 540f,
    val modRateHz: Float = 4.2f,
    val modDepthSemi: Float = 9.5f,
    val durationMs: Float = 680f,
    val springMix: Float = 0.42f,
    val tapeEchoMix: Float = 0.48f,
    val echoTimeMs: Float = 185f,
    val cutoffHz: Float = 5200f,
    val resonanceQ: Float = 1.8f,
    val drive: Float = 0.28f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.LINEAR_PHASE_FIR,
    val level: Float = 0.86f,
    val seed: Int = 1979,
    val subMix: Float = 0.28f,
    val echoFeedback: Float = 0.62f,
    val pulseWidth: Float = 0.5f,
    val lfoShape: SirenLfoShape = SirenLfoShape.SINE,
    val filterEnvAmount: Float = 0.35f,
    val consoleHpfHz: Float = 120f,
    val echoMode: SpaceEchoMode = SpaceEchoMode.DUAL_HEAD,
    val springDrip: Float = 0.58f,
    val scaleSteps: List<Int> = emptyList()
) {
    fun validated(): DubSirenPatch = copy(
        carrierHz = carrierHz.bounded(540f, 52f, 2400f),
        modRateHz = modRateHz.bounded(4.2f, 0.25f, 38f),
        modDepthSemi = modDepthSemi.bounded(9.5f, -24f, 24f),
        durationMs = durationMs.bounded(680f, 110f, 2200f),
        springMix = springMix.bounded(0.42f, 0f, 0.9f),
        tapeEchoMix = tapeEchoMix.bounded(0.48f, 0f, 0.85f),
        echoTimeMs = echoTimeMs.bounded(185f, 45f, 420f),
        cutoffHz = cutoffHz.bounded(5200f, 320f, 16500f),
        resonanceQ = resonanceQ.bounded(1.8f, 0.5f, 6.0f),
        drive = drive.bounded(0.28f, 0f, 1f),
        level = level.bounded(0.86f, 0f, 1f),
        seed = if (seed == 0) 1979 else seed,
        subMix = subMix.bounded(0.28f, 0f, 0.85f),
        echoFeedback = echoFeedback.bounded(0.62f, 0f, 0.88f),
        pulseWidth = pulseWidth.bounded(0.5f, 0.15f, 0.85f),
        filterEnvAmount = filterEnvAmount.bounded(0.35f, -1f, 1f),
        consoleHpfHz = consoleHpfHz.bounded(120f, 20f, 1400f),
        springDrip = springDrip.bounded(0.58f, 0f, 1f),
        scaleSteps = scaleSteps.take(16).map { it.coerceIn(-24, 36) }
    )
}

/**
 * [SFX] Hardware-Modeled Dub Siren, Dispersive Spring Tank & RE-201 Space Echo Engine.
 *
 * Six bespoke sound-system synthesis architectures:
 * - [SirenWaveMode.CLASSIC_SIREN]: Dual-555 / Benidub DS01 analog siren with switchable LFO shapes,
 *   power-rail trigger droop, moving PWM, and compression-driver PA horn formant resonance.
 * - [SirenWaveMode.STEPPED_ARP]: Scale-quantized NJDs / Dub-Box arpeggiator with per-step staccato
 *   accent gates and subtle 555 clock transient ticks.
 * - [SirenWaveMode.LASER_ZAP]: Dual-regime Pollard Syndrum dancehall laser (exponential dive +
 *   audio-rate FM pew transient + self-oscillating tracking VCF) and clean phase-locked Sub-Bomb drops.
 * - [SirenWaveMode.HORN_RISER]: 4-reed pneumatic Jamaican airhorn / foghorn cluster with asymmetric
 *   brass-reed saturation, 3-band horn-flare formants, pressure scoop, and compressed-air valve hiss.
 * - [SirenWaveMode.SPACE_ECHO_CHIRP]: King Tubby / Scientist console aux-send staccato dub stab with
 *   clean mute-switch gating so the spring drip and multi-head tape echo bloom cleanly.
 * - [SirenWaveMode.TAPE_REWIND]: Technics SL-1200 vinyl pull-up / reel-to-reel wheel-up spinning a
 *   4-voice scale-locked dub chord & reversed-grain chops backward into a capstan platter stall,
 *   coupled with speed-tracked stylus/tape-head friction and motor brake thump.
 *
 * Effects chain:
 * - Dynamic envelope/LFO-modulated 2-pole Cytomic VCF + King Tubby console resonant HPF sweep.
 * - Accutronics / Fender 6G15 dual cross-coupled helical spring reverb tank with an 8-stage
 *   multi-sample dispersive allpass chirp chain (real metallic downward-chirping "spring drip").
 * - Roland RE-201 Space Echo 3-head tape loop with Catmull-Rom cubic Hermite fractional delay,
 *   coupled capstan wow + roller flutter, 185 Hz in-loop HPF, 340 Hz head-bump, 2.45 kHz oxide rolloff,
 *   and asymmetric JFET/tape hysteresis saturation.
 */
object DubSirenSynth {
    private const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI

    /** Cubic Hermite (Catmull-Rom) fractional delay read for glass-smooth tape wow/flutter. */
    private fun readCubicDelay(buffer: DoubleArray, write: Int, delaySamples: Double): Double {
        val n = buffer.size
        var pos = write - delaySamples
        while (pos < 0.0) pos += n
        while (pos >= n) pos -= n
        val i1 = pos.toInt()
        val t = pos - i1
        val i0 = if (i1 == 0) n - 1 else i1 - 1
        val i2 = if (i1 + 1 == n) 0 else i1 + 1
        val i3 = if (i2 + 1 == n) 0 else i2 + 1
        val y0 = buffer[i0]
        val y1 = buffer[i1]
        val y2 = buffer[i2]
        val y3 = buffer[i3]
        val c0 = y1
        val c1 = 0.5 * (y2 - y0)
        val c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3
        val c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2)
        return ((c3 * t + c2) * t + c1) * t + c0
    }

    /** Multi-sample 1st-order dispersive allpass H(z) = (a + z^-M) / (1 + a z^-M) for helical spring chirp. */
    private class DispersiveSpringAllpass(private val delaySamples: Int) {
        private val buf = DoubleArray(delaySamples.coerceAtLeast(2))
        private var idx = 0

        fun process(input: Double, coeff: Double): Double {
            val delayed = buf[idx]
            val w = input - coeff * delayed
            buf[idx] = w
            val out = coeff * w + delayed
            if (++idx == buf.size) idx = 0
            return out
        }
    }

    fun render(patch: DubSirenPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = fxCancellation(checkCancelled)
        checked()
        val p = patch.validated()
        if (p.level == 0f) return ShortArray(SAMPLE_RATE / 10)
        val rng = FastAudioRng(p.seed.toLong() xor 0x243F6A8885A308D3L)
        val velScale = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)

        val oversample = 2
        val renderRate = SAMPLE_RATE * oversample
        val durSec = p.durationMs / 1000.0
        val echoDelay = p.echoTimeMs * 0.001
        val isSubBomb = p.mode == SirenWaveMode.LASER_ZAP && p.carrierHz < 130f

        val echoTail = if (p.tapeEchoMix > 0f) {
            if (p.echoFeedback > 0.01f) {
                echoDelay * maxOf(1.2, ln(1e-5) / ln(p.echoFeedback.toDouble().coerceAtMost(0.92))) + echoDelay * 1.4
            } else {
                echoDelay + 0.12
            }
        } else 0.0
        val springTail = if (p.springMix > 0f) 1.75 + 0.45 * p.springDrip else 0.0
        val lastDelay = maxOf(
            if (p.tapeEchoMix > 0f) echoDelay * 1.06 + 0.004 else 0.0,
            if (p.springMix > 0f) 0.115 else 0.0
        )
        val quietWindow = maxOf(0.06, lastDelay + 0.025)
        val tail = FxRenderTail(
            SAMPLE_RATE,
            (durSec + maxOf(0.16, echoTail, springTail) + quietWindow + 0.14).coerceAtMost(16.0),
            durSec + lastDelay + 0.03,
            quietWindow
        )
        val totalOut = tail.maxFrames
        var usedOut = totalOut
        val activeRenderSamples = (durSec * renderRate).roundToInt().coerceAtLeast(256)
        val pcm = ShortArray(totalOut)

        val baseHz = p.carrierHz.toDouble()
        var oscPhase = rng.nextUnitDouble()
        var osc2Phase = rng.nextUnitDouble()
        var subPhase = 0.0
        var fmPhase = rng.nextUnitDouble()
        var modPhase = if (p.mode == SirenWaveMode.CLASSIC_SIREN && p.lfoShape == SirenLfoShape.EXP_RAMP_DOWN) {
            0.0
        } else {
            rng.nextUnitDouble() * 0.25
        }
        val modInc = p.modRateHz.toDouble() / renderRate

        // 4-oscillator cluster phases for HORN_RISER & TAPE_REWIND chord-scrub
        val clusterPhases = DoubleArray(4) { rng.nextUnitDouble() }
        val hornSemis = if (baseHz < 220.0) {
            // Heavy Jamaican Foghorn / Soundclash Brass cluster
            doubleArrayOf(0.0, 0.16, -0.19, 7.02)
        } else {
            // Classic Dancehall Airhorn 4-reed cluster (beating unison + piercing 4th/5th overtone)
            doubleArrayOf(0.0, 0.21, -0.24, 4.98)
        }
        val hornRatios = DoubleArray(4) { FxPitchRatio.at(hornSemis[it]) }

        // Scale-quantized arpeggio & rewind chord intervals
        val arpStepsSemi: DoubleArray = if (p.scaleSteps.size >= 3) {
            val src = p.scaleSteps
            DoubleArray(8) { idx ->
                val raw = src[idx % src.size].toDouble()
                if (idx >= src.size) raw + 12.0 else raw
            }
        } else {
            val scaleFactor = (abs(p.modDepthSemi).coerceAtLeast(3f) / 12.0).coerceIn(0.35, 1.5)
            val basePattern = when (p.seed and 3) {
                0 -> doubleArrayOf(0.0, 3.0, 7.0, 12.0, 7.0, 5.0, 10.0, 12.0)
                1 -> doubleArrayOf(0.0, 7.0, 3.0, 10.0, 5.0, 12.0, 7.0, 3.0)
                2 -> doubleArrayOf(0.0, 0.0, 5.0, 7.0, 12.0, 7.0, 3.0, 10.0)
                else -> doubleArrayOf(12.0, 7.0, 5.0, 3.0, 0.0, 5.0, 7.0, 10.0)
            }
            DoubleArray(8) { basePattern[it] * scaleFactor }
        }
        val rewindChordRatios = if (p.scaleSteps.size >= 4) {
            DoubleArray(4) { i -> FxPitchRatio.at(p.scaleSteps[i].toDouble()) }
        } else {
            doubleArrayOf(1.0, FxPitchRatio.at(3.0), FxPitchRatio.at(7.0), FxPitchRatio.at(10.0))
        }

        // LFO & analog circuit slew states
        var smoothLfo = 0.0
        val lfoSlewHz = when {
            p.mode == SirenWaveMode.STEPPED_ARP -> 420.0
            p.lfoShape == SirenLfoShape.SQUARE_SLEW -> 68.0
            p.lfoShape == SirenLfoShape.SAMPLE_HOLD -> 110.0
            else -> 185.0
        }
        val lfoAlpha = 1.0 - exp(-TWO_PI * lfoSlewHz / renderRate)
        var lastStepIdx = -1
        var stepGateEnv = 1.0
        var stepClickEnv = 0.0
        val stepGateDecay = exp(-1.0 / (renderRate * (0.045 / (p.modRateHz / 8.0).coerceIn(0.4, 3.5))))
        val stepClickDecay = exp(-1.0 / (renderRate * 0.0022))
        var shValue = rng.nextSignedDouble()
        var lastModHalf = -1

        // Power-rail trigger droop & transient air/impact envelopes
        var railDroopEnv = 1.0
        val railDroopDecay = exp(-1.0 / (renderRate * 0.026))
        var fmTransientEnv = 1.0
        val fmTransientDecay = exp(-1.0 / (renderRate * 0.022))
        var impactEnv = 1.0
        val impactDecay = exp(-1.0 / (renderRate * 0.0055))
        var airBurstEnv = 1.0
        val airBurstDecay = exp(-1.0 / (renderRate * 0.028))

        // Dynamic Dual-Stage 24 dB/oct Nonlinear Analog VCF + King Tubby Console High-Pass + Mode Formants
        val baseCutoff = p.cutoffHz.toDouble()
        val svf1 = ResonantSvf(baseCutoff, p.resonanceQ.toDouble(), renderRate)
        val svf2 = ResonantSvf((baseCutoff * 1.18).coerceAtMost(17800.0), 0.78, renderRate)
        val useConsoleHpf = !isSubBomb && p.consoleHpfHz > 35f
        val consoleHpf = if (useConsoleHpf) ResonantSvf(p.consoleHpfHz.toDouble(), 1.28, renderRate) else null
        val echoReturnHpf = if (useConsoleHpf && p.tapeEchoMix > 0f) ResonantSvf(p.consoleHpfHz.toDouble(), 1.32, renderRate) else null
        val paHornFormant = if (p.mode == SirenWaveMode.CLASSIC_SIREN || p.mode == SirenWaveMode.STEPPED_ARP) {
            ResonantSvf(1680.0, 1.85, renderRate)
        } else null
        val hornF1 = if (p.mode == SirenWaveMode.HORN_RISER) ResonantSvf(940.0, 2.4, renderRate) else null
        val hornF2 = if (p.mode == SirenWaveMode.HORN_RISER) ResonantSvf(2120.0, 2.8, renderRate) else null
        val hornF3 = if (p.mode == SirenWaveMode.HORN_RISER) ResonantSvf(3480.0, 2.2, renderRate) else null
        val scrubBand = if (p.mode == SirenWaveMode.TAPE_REWIND) ResonantSvf(2200.0, 2.1, renderRate) else null
        val rewindWhooshBand = if (p.mode == SirenWaveMode.TAPE_REWIND) ResonantSvf(5400.0, 1.4, renderRate) else null
        var brakeThumpPhase = 0.0
        var brakeThumpEnv = 0.0
        val brakeThumpDecay = exp(-1.0 / (renderRate * 0.048))
        var brakeTriggered = false
        val useDoubleHornPump = p.mode == SirenWaveMode.HORN_RISER && baseHz >= 220.0 && durSec >= 0.50 && ((p.seed and 1) == 0)
        var hornPump2Triggered = false
        var hornShockDc = 0.0
        val hornShockDcAlpha = exp(-TWO_PI * 35.0 / renderRate)
        var hornShockPrev = 0.0

        // --- Accutronics Type-8 3-Spring Householder Helical Reverb Tank ---
        val useSpring = p.springMix > 0f
        val spLenA = (0.0293 * renderRate).roundToInt().coerceAtLeast(128)
        val spLenB = (0.0367 * renderRate).roundToInt().coerceAtLeast(160)
        val spLenC = (0.0431 * renderRate).roundToInt().coerceAtLeast(192)
        val spBufA = if (useSpring) DoubleArray(spLenA + 32) else DoubleArray(0)
        val spBufB = if (useSpring) DoubleArray(spLenB + 32) else DoubleArray(0)
        val spBufC = if (useSpring) DoubleArray(spLenC + 32) else DoubleArray(0)
        var spIdxA = 0
        var spIdxB = 0
        var spIdxC = 0
        // 12-stage staggered multi-sample dispersive allpass cascade (4 per spring, f_c ~ 2.7..3.7 kHz)
        // creates the authentic downward-chirping metallic "spring drip" on every sharp attack.
        val spDripCoeff = (0.24 + 0.45 * p.springDrip).coerceIn(0.20, 0.70)
        val spAllpassA = if (useSpring) arrayOf(
            DispersiveSpringAllpass(13),
            DispersiveSpringAllpass(14),
            DispersiveSpringAllpass(15),
            DispersiveSpringAllpass(16)
        ) else emptyArray()
        val spAllpassB = if (useSpring) arrayOf(
            DispersiveSpringAllpass(14),
            DispersiveSpringAllpass(15),
            DispersiveSpringAllpass(16),
            DispersiveSpringAllpass(17)
        ) else emptyArray()
        val spAllpassC = if (useSpring) arrayOf(
            DispersiveSpringAllpass(15),
            DispersiveSpringAllpass(16),
            DispersiveSpringAllpass(17),
            DispersiveSpringAllpass(18)
        ) else emptyArray()
        val springBodyBand = if (useSpring) ResonantSvf(1880.0, 1.45, renderRate) else null
        val springBoingBand = if (useSpring) ResonantSvf(192.0, 4.2, renderRate) else null
        var spLpA = 0.0
        var spLpB = 0.0
        var spLpC = 0.0
        val spLoopLpAlpha = 1.0 - exp(-TWO_PI * 3650.0 / renderRate)
        var spHpA = 0.0
        var spHpPrevA = 0.0
        var spHpB = 0.0
        var spHpPrevB = 0.0
        var spHpC = 0.0
        var spHpPrevC = 0.0
        val spTankHpAlpha = exp(-TWO_PI * 155.0 / renderRate)
        var spOutLp = 0.0
        val spOutLpAlpha = 1.0 - exp(-TWO_PI * 4150.0 / renderRate)
        var spOutDc = 0.0
        var spOutDcPrev = 0.0
        val spDcAlpha = exp(-TWO_PI * 42.0 / renderRate)
        val spFeedbackGain = (0.62 + 0.16 * p.springMix + 0.04 * p.springDrip).coerceAtMost(0.80)
        var spModPhase = rng.nextUnitDouble()
        val spModInc = 1.35 / renderRate

        // --- Roland RE-201 Space Echo 3-Head Tape Loop with Cubic Hermite & Capstan Rate-Drift ---
        val useEcho = p.tapeEchoMix > 0f
        val echoSamples = ((p.echoTimeMs / 1000.0) * renderRate).coerceIn(96.0, renderRate.toDouble())
        val maxRateDriftSamples = echoSamples * 0.06
        val maxFlutterSamples = (0.0016 * renderRate) + 24.0
        val echoBufLen = (echoSamples + maxRateDriftSamples + maxFlutterSamples + 160.0).roundToInt()
        val echoBuf = if (useEcho) DoubleArray(echoBufLen) else DoubleArray(0)
        var echoIdx = 0
        var echoLp = 0.0
        val echoLpAlpha = 1.0 - exp(-TWO_PI * 2450.0 / renderRate)
        var echoHpState = 0.0
        var echoHpPrev = 0.0
        var echoSendHpState = 0.0
        var echoSendHpPrev = 0.0
        val echoHpAlpha = exp(-TWO_PI * 185.0 / renderRate)
        val echoHeadBump = if (useEcho) ResonantSvf(340.0, 1.15, renderRate) else null
        var flutterPhase = rng.nextUnitDouble()
        val flutterInc = 2.15 / renderRate
        var echoWowPhase = rng.nextUnitDouble()
        val echoWowInc = 0.42 / renderRate
        var splicePhase = rng.nextUnitDouble()
        val spliceInc = 5.7 / renderRate
        val useDubRateTwist = useEcho && (p.mode == SirenWaveMode.SPACE_ECHO_CHIRP || p.echoFeedback >= 0.72f)
        val dubRateSign = if ((p.seed and 2) == 0) 1.0 else -1.0
        var smoothRateDrift = 0.0
        val rateSlewAlpha = 1.0 - exp(-TWO_PI * 12.0 / renderRate)

        val postChain = PostChainProcessor(
            drive = p.drive.toDouble(),
            driveCharacter = p.driveCharacter,
            vintageMode = p.vintageMode,
            filterType = p.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = isSubBomb || baseHz < 120.0
        )

        val fadeIn = (0.0035 * renderRate).roundToInt().coerceAtLeast(16)
        val fadeOut = (0.022 * renderRate).roundToInt().coerceAtLeast(32)
        val gainScale = p.level * velScale * 0.80
        val sourceForce = 0.56 + 0.44 * velScale

        // Rewind grain-chop frequency (simulates rhythmic dub break/chord spinning backward)
        var grainPhase = 0.0

        for (outIdx in 0 until totalOut) {
            if ((outIdx and 255) == 0) checked()
            for (os in 0 until oversample) {
                val sampleIdx = outIdx * oversample + os
                val filtered = if (sampleIdx < activeRenderSamples) {
                    val activeNorm = (sampleIdx.toDouble() / activeRenderSamples).coerceIn(0.0, 1.0)
                    val gateEnv = when {
                        sampleIdx < fadeIn -> 0.5 * (1.0 - cos(PI * sampleIdx.toDouble() / fadeIn))
                        sampleIdx > activeRenderSamples - fadeOut -> {
                            0.5 * (1.0 - cos(PI * (activeRenderSamples - sampleIdx).toDouble() / fadeOut))
                        }
                        else -> 1.0
                    }

                    // 1. Analog LFO shape evaluation
                    val analogLfo = when (p.lfoShape) {
                        SirenLfoShape.SINE -> SynthAudioCommon.fastSinNorm(modPhase)
                        SirenLfoShape.TRIANGLE -> 1.0 - 4.0 * abs(modPhase - 0.5)
                        SirenLfoShape.EXP_RAMP_DOWN -> (1.0 - modPhase).pow(1.75) * 2.0 - 1.0
                        SirenLfoShape.EXP_RAMP_UP -> modPhase.pow(1.75) * 2.0 - 1.0
                        SirenLfoShape.SQUARE_SLEW -> if (modPhase < 0.5) 1.0 else -1.0
                        SirenLfoShape.SAMPLE_HOLD -> {
                            val half = if (modPhase < 0.5) 0 else 1
                            if (half != lastModHalf) {
                                lastModHalf = half
                                shValue = rng.nextSignedDouble()
                            }
                            shValue
                        }
                    }

                    // 2. Mode-specific pitch modulation & bespoke hardware synthesis
                    var dynFilterSemi = 0.0
                    val dryOsc: Double

                    when (p.mode) {
                        SirenWaveMode.CLASSIC_SIREN -> {
                            smoothLfo += lfoAlpha * (analogLfo - smoothLfo)
                            val droopSemi = -0.85 * railDroopEnv
                            val instHz = (baseHz * FxPitchRatio.at(p.modDepthSemi * smoothLfo + droopSemi)).coerceIn(28.0, 14500.0)
                            val dt = instHz / renderRate
                            oscPhase = (oscPhase + dt).let { if (it >= 1.0) it - floor(it) else it }
                            val dt2 = (dt * 1.0028).coerceAtMost(0.45)
                            osc2Phase = (osc2Phase + dt2).let { if (it >= 1.0) it - floor(it) else it }
                            subPhase = (subPhase + dt * 0.5).let { if (it >= 1.0) it - floor(it) else it }

                            val targetPw = (p.pulseWidth + 0.14 * smoothLfo).coerceIn(0.12, 0.88)
                            val pulse = fxPulse(oscPhase, dt, targetPw)
                            val saw = (2.0 * osc2Phase - 1.0) - SynthAudioCommon.polyBlep(osc2Phase, dt2)
                            val tri = SynthAudioCommon.bandLimitedTriangle(oscPhase, dt)
                            val sub = SynthAudioCommon.fastSinNorm(subPhase)
                            val rawVoice = pulse * 0.46 + saw * 0.26 + tri * 0.22 + sub * p.subMix
                            // Compression-driver PA horn projection
                            val hornProj = paHornFormant!!.processBandPass(rawVoice) * 0.34
                            dryOsc = (rawVoice + hornProj) * gateEnv
                            dynFilterSemi = p.filterEnvAmount * 14.0 * smoothLfo
                        }

                        SirenWaveMode.STEPPED_ARP -> {
                            val stepIdx = (modPhase * 8.0).toInt().coerceIn(0, 7)
                            if (stepIdx != lastStepIdx) {
                                lastStepIdx = stepIdx
                                stepGateEnv = 1.0
                                stepClickEnv = 1.0
                            } else {
                                stepGateEnv = 0.24 + (stepGateEnv - 0.24) * stepGateDecay
                                stepClickEnv *= stepClickDecay
                            }
                            val targetSemi = arpStepsSemi[stepIdx]
                            smoothLfo += lfoAlpha * (targetSemi - smoothLfo)
                            val instHz = (baseHz * FxPitchRatio.at(smoothLfo)).coerceIn(28.0, 14500.0)
                            val dt = instHz / renderRate
                            oscPhase = (oscPhase + dt).let { if (it >= 1.0) it - floor(it) else it }
                            subPhase = (subPhase + dt * 0.5).let { if (it >= 1.0) it - floor(it) else it }

                            val pw = (p.pulseWidth + if ((stepIdx and 1) == 0) 0.0 else -0.10).coerceIn(0.15, 0.85)
                            val pulse = fxPulse(oscPhase, dt, pw)
                            val saw = (2.0 * oscPhase - 1.0) - SynthAudioCommon.polyBlep(oscPhase, dt)
                            val sub = SynthAudioCommon.fastSinNorm(subPhase)
                            val clockTick = rng.nextSignedDouble() * stepClickEnv * 0.14
                            val stepAmp = (0.35 + 0.65 * stepGateEnv) * if (stepIdx == 0 || stepIdx == 4) 1.08 else 0.94
                            val rawVoice = (pulse * 0.58 + saw * 0.28 + sub * p.subMix + clockTick) * stepAmp
                            val hornProj = paHornFormant!!.processBandPass(rawVoice) * 0.28
                            dryOsc = (rawVoice + hornProj) * gateEnv
                            dynFilterSemi = p.filterEnvAmount * 16.0 * (stepGateEnv - 0.35)
                        }

                        SirenWaveMode.LASER_ZAP -> {
                            val laserCurve = FxCurves.laser.at(activeNorm)
                            if (isSubBomb) {
                                // Clean Soundsystem Sub-Bomb Drop (Scoop-Bin Weight)
                                val sweepSemi = p.modDepthSemi * (laserCurve * 1.45 - 0.15)
                                val instHz = (baseHz * FxPitchRatio.at(sweepSemi)).coerceIn(26.0, 480.0)
                                val dt = instHz / renderRate
                                oscPhase = (oscPhase + dt).let { if (it >= 1.0) it - floor(it) else it }
                                val sine1 = SynthAudioCommon.fastSinNorm(oscPhase)
                                val sine2 = SynthAudioCommon.fastSinNorm((oscPhase * 2.0).let { it - floor(it) })
                                val impactClick = (SynthAudioCommon.fastSinNorm((oscPhase * 5.0).let { it - floor(it) }) + rng.nextSignedDouble() * 0.25) * impactEnv * 0.32
                                val bodyEnv = (1.0 - activeNorm * 0.38).pow(0.75)
                                dryOsc = (sine1 * 0.84 + sine2 * (0.16 + 0.18 * laserCurve) + impactClick) * bodyEnv * gateEnv
                                dynFilterSemi = p.filterEnvAmount * 22.0 * laserCurve
                            } else {
                                // Authentic Dancehall Syndrum Laser Zap (steep dive + FM metallic pew + tracking VCF)
                                val sweepSemi = p.modDepthSemi * (laserCurve * 2.15 - 0.55) +
                                    1.2 * SynthAudioCommon.fastSinNorm(modPhase) * (1.0 - activeNorm)
                                val instHz = (baseHz * FxPitchRatio.at(sweepSemi)).coerceIn(32.0, 14500.0)
                                val dt = instHz / renderRate
                                fmPhase = (fmPhase + dt * 2.71).let { if (it >= 1.0) it - floor(it) else it }
                                val fmMod = SynthAudioCommon.fastSinNorm(fmPhase) * (1.85 * fmTransientEnv)
                                oscPhase = (oscPhase + dt).let { if (it >= 1.0) it - floor(it) else it }
                                subPhase = (subPhase + dt * 0.5).let { if (it >= 1.0) it - floor(it) else it }

                                val fmSine = SynthAudioCommon.fastSinNorm(oscPhase + fmMod * 0.22)
                                val pulse = fxPulse(oscPhase, dt, p.pulseWidth.toDouble())
                                val saw = (2.0 * oscPhase - 1.0) - SynthAudioCommon.polyBlep(oscPhase, dt)
                                val sub = SynthAudioCommon.fastSinNorm(subPhase)
                                val zapEnv = (1.0 - activeNorm * 0.55).pow(0.65)
                                dryOsc = (fmSine * 0.42 + pulse * 0.34 + saw * 0.24 + sub * p.subMix * 0.65) * zapEnv * gateEnv
                                dynFilterSemi = (0.45 + 0.55 * abs(p.filterEnvAmount)) * 28.0 * laserCurve
                            }
                        }

                        SirenWaveMode.HORN_RISER -> {
                            // 4-Reed Pneumatic Dancehall Airhorn (with selector double-pump) / Foghorn Shockwave Cluster
                            val pumpValveEnv = if (useDoubleHornPump) {
                                when {
                                    activeNorm in 0.21..0.28 -> {
                                        val u = (activeNorm - 0.21) / 0.07
                                        0.16 + 0.84 * (1.0 - sin(PI * u))
                                    }
                                    else -> 1.0
                                }
                            } else 1.0
                            if (useDoubleHornPump && !hornPump2Triggered && activeNorm >= 0.27) {
                                hornPump2Triggered = true
                                airBurstEnv = 0.85
                            }
                            val localSec = if (useDoubleHornPump && activeNorm >= 0.27) {
                                (activeNorm - 0.27) * durSec
                            } else {
                                activeNorm * durSec
                            }
                            val scoopSemi = -2.4 * exp(-localSec / 0.028)
                            val riserSemi = FxCurves.riser.at(activeNorm) * (p.modDepthSemi * 0.52) - (p.modDepthSemi * 0.18)
                            val vibrato = 0.22 * SynthAudioCommon.fastSinNorm(modPhase) * activeNorm
                            val instHz = (baseHz * FxPitchRatio.at(scoopSemi + riserSemi + vibrato)).coerceIn(36.0, 9500.0)
                            val dtBase = instHz / renderRate

                            var reedSum = 0.0
                            val reedWeights = doubleArrayOf(0.36, 0.26, 0.24, 0.20)
                            for (v in 0 until 4) {
                                val dtV = (dtBase * hornRatios[v]).coerceAtMost(0.45)
                                clusterPhases[v] = (clusterPhases[v] + dtV).let { if (it >= 1.0) it - floor(it) else it }
                                val sawV = (2.0 * clusterPhases[v] - 1.0) - SynthAudioCommon.polyBlep(clusterPhases[v], dtV)
                                val sqV = fxPulse(clusterPhases[v], dtV, 0.36)
                                reedSum += (sawV * 0.68 + sqV * 0.32) * reedWeights[v]
                            }
                            subPhase = (subPhase + dtBase * 0.5).let { if (it >= 1.0) it - floor(it) else it }
                            val sub = SynthAudioCommon.fastSinNorm(subPhase)
                            // Grey & Moorer pneumatic brass bloom + Foghorn Burgers-Fubini shockwave steepening
                            val brassBloom = (1.0 - exp(-localSec / 0.024)).coerceIn(0.0, 1.0)
                            val reedRaw = tanh(reedSum * 1.48 + 0.16 * reedSum * reedSum) * 0.85
                            val reedSat = if (baseHz < 220.0) {
                                val shocked = reedRaw + 0.26 * brassBloom * (reedRaw * reedRaw)
                                hornShockDc = hornShockDcAlpha * (hornShockDc + shocked - hornShockPrev)
                                hornShockPrev = shocked
                                hornShockDc
                            } else reedRaw
                            val airHiss = rng.nextSignedDouble() * airBurstEnv * 0.24
                            val formants = hornF1!!.processBandPass(reedSat) * 0.42 +
                                hornF2!!.processBandPass(reedSat) * (0.34 + 0.20 * brassBloom) +
                                hornF3!!.processBandPass(reedSat) * (0.18 + 0.22 * brassBloom)
                            val hornBody = reedSat * 0.48 + formants * 0.82 + sub * p.subMix * 0.72 + airHiss
                            val swellEnv = (0.78 + 0.22 * FxCurves.riser.at(activeNorm)) * pumpValveEnv
                            dryOsc = hornBody * swellEnv * gateEnv
                            dynFilterSemi = p.filterEnvAmount * (10.0 * FxCurves.riser.at(activeNorm) + 8.0 * brassBloom)
                        }

                        SirenWaveMode.SPACE_ECHO_CHIRP -> {
                            // King Tubby / Scientist Console Aux-Send Staccato Dub Ping
                            // Cuts dry signal cleanly at ~44% of durationMs so Spring & RE-201 Tape Echo bloom!
                            val auxCutNorm = 0.44
                            val auxMuteEnv = when {
                                activeNorm < auxCutNorm - 0.04 -> 1.0
                                activeNorm < auxCutNorm -> 0.5 * (1.0 + cos(PI * (activeNorm - (auxCutNorm - 0.04)) / 0.04))
                                else -> 0.0
                            }
                            if (auxMuteEnv > 1e-5) {
                                smoothLfo += lfoAlpha * (analogLfo - smoothLfo)
                                val instHz = (baseHz * FxPitchRatio.at(p.modDepthSemi * smoothLfo)).coerceIn(36.0, 14500.0)
                                val dt = instHz / renderRate
                                oscPhase = (oscPhase + dt).let { if (it >= 1.0) it - floor(it) else it }
                                subPhase = (subPhase + dt * 0.5).let { if (it >= 1.0) it - floor(it) else it }
                                val pulse = fxPulse(oscPhase, dt, p.pulseWidth.toDouble())
                                val saw = (2.0 * oscPhase - 1.0) - SynthAudioCommon.polyBlep(oscPhase, dt)
                                val sub = SynthAudioCommon.fastSinNorm(subPhase)
                                // Punchy double-pulse console stab envelope
                                val stabDecay = exp(-activeNorm * 3.2)
                                dryOsc = (pulse * 0.52 + saw * 0.32 + sub * p.subMix * 0.65) * (0.45 + 0.55 * stabDecay) * auxMuteEnv * gateEnv
                                dynFilterSemi = (0.35 + 0.65 * abs(p.filterEnvAmount)) * 22.0 * stabDecay
                            } else {
                                dryOsc = 0.0
                                dynFilterSemi = -6.0
                            }
                        }

                        SirenWaveMode.TAPE_REWIND -> {
                            // Technics SL-1200 Vinyl Wheel-Up / Reel-to-Reel Pull-Up
                            val speedSemi: Double
                            val speedNorm: Double
                            if (activeNorm < 0.68) {
                                val u = activeNorm / 0.68
                                val ramp = FxCurves.rewindUp.at(u)
                                speedSemi = ramp * p.modDepthSemi * 1.15 - p.modDepthSemi * 0.35
                                speedNorm = 0.25 + 0.75 * ramp
                            } else {
                                val brakeU = (activeNorm - 0.68) / 0.32
                                val brake = FxCurves.rewindBrake.at(brakeU)
                                speedSemi = (brake * 1.65 - 0.85) * p.modDepthSemi
                                speedNorm = brake
                                if (!brakeTriggered && brakeU > 0.72) {
                                    brakeTriggered = true
                                    brakeThumpEnv = 1.0
                                }
                            }
                            val instHz = (baseHz * FxPitchRatio.at(speedSemi)).coerceIn(28.0, 14500.0)
                            val dtBase = instHz / renderRate
                            // 4-voice scale-locked dub chord spinning backward with reversed-grain stutter!
                            var chordSum = 0.0
                            for (v in 0 until 4) {
                                val dtV = (dtBase * rewindChordRatios[v]).coerceAtMost(0.45)
                                clusterPhases[v] = (clusterPhases[v] + dtV).let { if (it >= 1.0) it - floor(it) else it }
                                val sawV = (2.0 * clusterPhases[v] - 1.0) - SynthAudioCommon.polyBlep(clusterPhases[v], dtV)
                                chordSum += sawV * (if (v == 0) 0.34 else 0.22)
                            }
                            // Reversed-grain amplitude chop + reversed snare/hat whoosh tracks platter speed
                            val grainRateHz = (6.5 + 34.0 * speedNorm).coerceIn(4.0, 48.0)
                            grainPhase = (grainPhase + grainRateHz / renderRate).let { if (it >= 1.0) it - floor(it) else it }
                            val revGrainEnv = 0.26 + 0.74 * grainPhase.pow(1.6)
                            val revWhoosh = rewindWhooshBand!!.processBandPass(rng.nextSignedDouble()) * grainPhase.pow(3.2) * (0.14 + 0.24 * speedNorm)

                            // Speed-tracked vinyl stylus / tape-head friction screech + sparse dubplate crackle ticks
                            val scrubHz = (420.0 + 4300.0 * speedNorm).coerceIn(280.0, 6200.0)
                            if ((sampleIdx and 7) == 0) scrubBand!!.setCutoff(scrubHz)
                            val scrubNoise = scrubBand!!.processBandPass(rng.nextSignedDouble()) * (0.13 + 0.24 * speedNorm)
                            val crackle = if (rng.nextUnitDouble() < (0.00018 + 0.0012 * speedNorm)) {
                                rng.nextSignedDouble() * (0.28 + 0.22 * speedNorm)
                            } else 0.0

                            // Platter-stall motor thump
                            val thump = if (brakeThumpEnv > 1e-4) {
                                brakeThumpPhase += (58.0 / renderRate)
                                if (brakeThumpPhase >= 1.0) brakeThumpPhase -= floor(brakeThumpPhase)
                                val t = SynthAudioCommon.fastSinNorm(brakeThumpPhase) * brakeThumpEnv * 0.42
                                brakeThumpEnv *= brakeThumpDecay
                                t
                            } else 0.0

                            dryOsc = (chordSum * revGrainEnv + revWhoosh + scrubNoise + crackle + thump) * gateEnv
                            dynFilterSemi = 18.0 * (speedNorm - 0.35)
                        }
                    }

                    // Advance common trigger/LFO states
                    railDroopEnv *= railDroopDecay
                    fmTransientEnv *= fmTransientDecay
                    impactEnv *= impactDecay
                    airBurstEnv *= airBurstDecay
                    modPhase += modInc
                    if (modPhase >= 1.0) modPhase -= floor(modPhase)

                    // 3. Dual-Stage 24 dB/oct Nonlinear Analog VCF (48 kHz smooth control) + Console HPF
                    if ((sampleIdx and 1) == 0) {
                        val effCut = (baseCutoff * FxPitchRatio.at(dynFilterSemi)).coerceIn(140.0, 17800.0)
                        svf1.setCutoff(effCut)
                        svf2.setCutoff((effCut * 1.18).coerceAtMost(17800.0))
                    }
                    val stage1 = svf1.process(dryOsc * sourceForce)
                    val vcfOut = if (!isSubBomb && (p.mode == SirenWaveMode.LASER_ZAP || p.mode == SirenWaveMode.SPACE_ECHO_CHIRP || p.mode == SirenWaveMode.CLASSIC_SIREN)) {
                        svf2.process(tanh(stage1 * 1.16) / 1.16)
                    } else {
                        stage1
                    }
                    if (consoleHpf != null) {
                        consoleHpf.processHighPass(vcfOut)
                    } else {
                        vcfOut
                    }
                } else {
                    val stage1 = svf1.process(0.0)
                    val vcfOut = svf2.process(stage1)
                    if (consoleHpf != null) consoleHpf.processHighPass(vcfOut) else vcfOut
                }

                // 4. Accutronics Type-8 3-Spring Householder Helical Reverb Tank + Longitudinal Spring Boing
                val postSpring = if (useSpring) {
                    spModPhase = (spModPhase + spModInc).let { if (it >= 1.0) it - floor(it) else it }
                    val spMod = SynthAudioCommon.fastSinNorm(spModPhase) * 2.2
                    val delA = readCubicDelay(spBufA, spIdxA, spLenA - 8.0 + spMod)
                    val delB = readCubicDelay(spBufB, spIdxB, spLenB - 8.0 - spMod * 0.85)
                    val delC = readCubicDelay(spBufC, spIdxC, spLenC - 8.0 + spMod * 0.55)

                    // Energy-preserving 3x3 Householder reflection coupling across all 3 helical springs
                    val mean2 = (2.0 / 3.0) * (delA + delB + delC)
                    val fbA = (mean2 - delA) * spFeedbackGain
                    val fbB = (mean2 - delB) * spFeedbackGain
                    val fbC = (mean2 - delC) * spFeedbackGain

                    // Hot transient spring-crash exciter for authentic metallic tank rattle
                    val crashBoost = if (abs(filtered) > 0.65) (filtered * 0.24) else 0.0
                    var sigA = filtered * 0.62 + crashBoost + fbA
                    var sigB = filtered * 0.58 - crashBoost + fbB
                    var sigC = filtered * 0.54 + crashBoost * 0.5 + fbC

                    // 12-stage dispersive allpass cascade (4 per spring) creates real downward-chirping "spring drip"
                    for (stage in spAllpassA) sigA = stage.process(sigA, spDripCoeff)
                    for (stage in spAllpassB) sigB = stage.process(sigB, spDripCoeff)
                    for (stage in spAllpassC) sigC = stage.process(sigC, spDripCoeff)

                    // In-loop spring damping (3.65 kHz LP) + tank 155 Hz HPF + coil soft saturation
                    spLpA += spLoopLpAlpha * (sigA - spLpA)
                    spHpA = spTankHpAlpha * (spHpA + spLpA - spHpPrevA)
                    spHpPrevA = spLpA
                    spBufA[spIdxA] = tanh(spHpA * 1.12) / 1.12
                    if (++spIdxA == spBufA.size) spIdxA = 0

                    spLpB += spLoopLpAlpha * (sigB - spLpB)
                    spHpB = spTankHpAlpha * (spHpB + spLpB - spHpPrevB)
                    spHpPrevB = spLpB
                    spBufB[spIdxB] = tanh(spHpB * 1.12) / 1.12
                    if (++spIdxB == spBufB.size) spIdxB = 0

                    spLpC += spLoopLpAlpha * (sigC - spLpC)
                    spHpC = spTankHpAlpha * (spHpC + spLpC - spHpPrevC)
                    spHpPrevC = spLpC
                    spBufC[spIdxC] = tanh(spHpC * 1.12) / 1.12
                    if (++spIdxC == spBufC.size) spIdxC = 0

                    val tankMix = (delA + delB + delC) * 0.42
                    // 192 Hz longitudinal coil "boing" mode excited by sharp dry attacks
                    val boingExc = if (abs(filtered) > 0.48) filtered else 0.0
                    val springBoing = springBoingBand!!.processBandPass(boingExc + tankMix * 0.35) * (0.20 * p.springDrip)
                    val shapedSpring = springBodyBand!!.processBandPass(tankMix) * 0.52 + tankMix * 0.48 + springBoing
                    spOutLp += spOutLpAlpha * (shapedSpring - spOutLp)
                    spOutDc = spDcAlpha * (spOutDc + spOutLp - spOutDcPrev)
                    spOutDcPrev = spOutLp
                    filtered + spOutDc * p.springMix
                } else {
                    filtered
                }

                // 5. Roland RE-201 Space Echo 3-Head Tape Loop with Cubic Hermite & Capstan Rate-Drift
                val wet = if (useEcho) {
                    // Subtle dub-engineer Repeat Rate knob drift during echo tail creates liquid Doppler repeats
                    val targetDrift = if (useDubRateTwist && sampleIdx > activeRenderSamples) {
                        val tailSec = (sampleIdx - activeRenderSamples).toDouble() / renderRate
                        dubRateSign * echoSamples * 0.032 * sin(TWO_PI * 0.55 * tailSec) * exp(-tailSec * 0.45)
                    } else 0.0
                    smoothRateDrift += rateSlewAlpha * (targetDrift - smoothRateDrift)

                    val wowFlutter = smoothRateDrift + (0.0011 * renderRate) * (
                        0.58 * SynthAudioCommon.fastSinNorm(flutterPhase) +
                            0.32 * SynthAudioCommon.fastSinNorm(echoWowPhase) +
                            0.10 * SynthAudioCommon.fastSinNorm(splicePhase)
                        )
                    val echoDel = when (p.echoMode) {
                        SpaceEchoMode.SINGLE_HEAD -> {
                            readCubicDelay(echoBuf, echoIdx, (echoSamples + wowFlutter).coerceAtLeast(16.0))
                        }
                        SpaceEchoMode.DUAL_HEAD -> {
                            val h2 = readCubicDelay(echoBuf, echoIdx, (echoSamples * 0.618 + wowFlutter * 0.72).coerceAtLeast(16.0))
                            val h3 = readCubicDelay(echoBuf, echoIdx, (echoSamples + wowFlutter).coerceAtLeast(16.0))
                            (h3 * 0.78 + h2 * 0.30) / 1.08
                        }
                        SpaceEchoMode.TRIPLE_HEAD_DUB -> {
                            val h1 = readCubicDelay(echoBuf, echoIdx, (echoSamples * 0.382 + wowFlutter * 0.52).coerceAtLeast(16.0))
                            val h2 = readCubicDelay(echoBuf, echoIdx, (echoSamples * 0.667 + wowFlutter * 0.76).coerceAtLeast(16.0))
                            val h3 = readCubicDelay(echoBuf, echoIdx, (echoSamples + wowFlutter).coerceAtLeast(16.0))
                            (h1 * 0.34 + h2 * 0.42 + h3 * 0.52) / 1.28
                        }
                        SpaceEchoMode.PING_PONG_TRIPLET -> {
                            val h1 = readCubicDelay(echoBuf, echoIdx, (echoSamples * 0.333 + wowFlutter * 0.48).coerceAtLeast(16.0))
                            val h2 = readCubicDelay(echoBuf, echoIdx, (echoSamples * 0.750 + wowFlutter * 0.82).coerceAtLeast(16.0))
                            val h3 = readCubicDelay(echoBuf, echoIdx, (echoSamples + wowFlutter).coerceAtLeast(16.0))
                            (h1 * 0.28 + h2 * 0.50 + h3 * 0.48) / 1.26
                        }
                    }

                    // Progressive tape-oxide wear: 2.45 kHz head-gap LP + 340 Hz head-bump + 185 Hz in-loop HPF
                    echoLp += echoLpAlpha * (echoDel - echoLp)
                    val headBumped = echoLp + echoHeadBump!!.processBandPass(echoLp) * 0.22
                    echoHpState = echoHpAlpha * (echoHpState + headBumped - echoHpPrev)
                    echoHpPrev = headBumped

                    echoSendHpState = echoHpAlpha * (echoSendHpState + postSpring - echoSendHpPrev)
                    echoSendHpPrev = postSpring
                    val fbGain = p.echoFeedback.toDouble()
                    val tapeIn = echoSendHpState + echoHpState * fbGain
                    // Asymmetric RE-201 JFET preamp + magnetic tape hysteresis saturation
                    val tapeSat = if (tapeIn >= 0.0) {
                        tanh(tapeIn * 1.12) / 1.06
                    } else {
                        tanh(tapeIn * 0.96) / 1.06
                    }
                    echoBuf[echoIdx] = tapeSat
                    if (++echoIdx == echoBufLen) echoIdx = 0

                    flutterPhase = (flutterPhase + flutterInc).let { it - floor(it) }
                    echoWowPhase = (echoWowPhase + echoWowInc).let { it - floor(it) }
                    splicePhase = (splicePhase + spliceInc).let { it - floor(it) }

                    // King Tubby Altec Big-Knob return HPF sweeps gracefully upward as the dub echo tail blooms
                    val echoReturn = if (echoReturnHpf != null) {
                        if ((sampleIdx and 15) == 0 && sampleIdx > activeRenderSamples) {
                            val tailProgress = ((sampleIdx - activeRenderSamples).toDouble() / (renderRate * 1.8)).coerceIn(0.0, 1.0)
                            val sweepHz = (p.consoleHpfHz * (1.0 + 1.35 * tailProgress)).coerceIn(40.0, 920.0)
                            echoReturnHpf.setCutoff(sweepHz)
                        }
                        echoReturnHpf.processHighPass(echoHpState)
                    } else {
                        echoHpState
                    }
                    postSpring + echoReturn * p.tapeEchoMix * 0.84
                } else {
                    postSpring
                }

                val endFade = tail.fade(outIdx)
                if (postChain.step(sampleIdx, wet, gainScale * endFade)) {
                    pcm[outIdx] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            }
            if (tail.shouldStop(outIdx, pcm[outIdx])) {
                usedOut = outIdx + 1
                break
            }
        }
        checked()
        val result = tail.finish(pcm, usedOut)
        checked()
        return result
    }

    fun resolveGenre(genre: DubSirenGenre, random: Random): DubSirenGenre =
        if (genre == DubSirenGenre.ANY) {
            DubSirenGenre.entries.filter { it != DubSirenGenre.ANY }.random(random)
        } else genre

    fun generateRandomSfxKit(
        genre: DubSirenGenre = DubSirenGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = fxCancellation(checkCancelled)
        checked()
        val targetGenre = resolveGenre(genre, random)
        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        val rootMidi = 60 + Math.floorMod(rootNote, 12)
        val scaleNotes = Sub808Synth.padNotes(rootMidi, scale)
        val echoMs = when (targetGenre) {
            DubSirenGenre.SPACE_ECHO_SFX -> 240f
            DubSirenGenre.JUNGLE_RUDEBOY -> 135f
            DubSirenGenre.STEPPERS_ALARM -> 165f
            else -> 195f
        }
        val vintage = when (targetGenre) {
            DubSirenGenre.JUNGLE_RUDEBOY, DubSirenGenre.DANCEHALL_LASER -> VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }

        val rateScale = when (targetGenre) {
            DubSirenGenre.JUNGLE_RUDEBOY, DubSirenGenre.DANCEHALL_LASER -> 1.25f
            DubSirenGenre.ROOTS_DUB_SIREN, DubSirenGenre.SPACE_ECHO_SFX -> 0.85f
            else -> 1.0f
        }
        val springBoost = when (targetGenre) {
            DubSirenGenre.SPACE_ECHO_SFX, DubSirenGenre.ROOTS_DUB_SIREN -> 1.22f
            DubSirenGenre.DANCEHALL_LASER -> 0.78f
            else -> 1.0f
        }
        val echoBoost = when (targetGenre) {
            DubSirenGenre.SPACE_ECHO_SFX -> 1.28f
            DubSirenGenre.SOUNDSYSTEM_DROP -> 0.85f
            else -> 1.0f
        }
        val driveChar = when (targetGenre) {
            DubSirenGenre.SOUNDSYSTEM_DROP -> DriveCharacter.TUBE_ASYMMETRIC
            DubSirenGenre.DANCEHALL_LASER, DubSirenGenre.JUNGLE_RUDEBOY -> DriveCharacter.WAVEFOLD
            else -> DriveCharacter.TAPE_WARMTH
        }
        val genreResQ = when (targetGenre) {
            DubSirenGenre.DANCEHALL_LASER, DubSirenGenre.STEPPERS_ALARM -> 2.4f
            DubSirenGenre.SPACE_ECHO_SFX -> 1.7f
            else -> 1.9f
        }
        val defaultEchoMode = when (targetGenre) {
            DubSirenGenre.SPACE_ECHO_SFX -> SpaceEchoMode.TRIPLE_HEAD_DUB
            DubSirenGenre.STEPPERS_ALARM, DubSirenGenre.JUNGLE_RUDEBOY -> SpaceEchoMode.PING_PONG_TRIPLET
            DubSirenGenre.SOUNDSYSTEM_DROP -> SpaceEchoMode.SINGLE_HEAD
            else -> SpaceEchoMode.DUAL_HEAD
        }
        val defaultSpringDrip = when (targetGenre) {
            DubSirenGenre.SPACE_ECHO_SFX, DubSirenGenre.ROOTS_DUB_SIREN -> 0.76f
            DubSirenGenre.STEPPERS_ALARM -> 0.64f
            DubSirenGenre.DANCEHALL_LASER -> 0.42f
            else -> 0.56f
        }

        fun vary(base: Float, pct: Float): Float =
            base * (1f + (random.nextFloat() * 2f - 1f) * pct)

        fun makeSfx(
            mode: SirenWaveMode,
            hz: Float,
            modRate: Float,
            modDepth: Float,
            durMs: Float,
            spring: Float = 0.45f,
            echo: Float = 0.52f,
            cutoff: Float = 5200f,
            subMix: Float = if (targetGenre == DubSirenGenre.SOUNDSYSTEM_DROP) 0.44f else 0.28f,
            echoFeedback: Float = if (targetGenre == DubSirenGenre.SPACE_ECHO_SFX) 0.76f else 0.62f,
            pulseWidth: Float = if (targetGenre == DubSirenGenre.DANCEHALL_LASER) 0.34f else 0.5f,
            lfoShape: SirenLfoShape = when (mode) {
                SirenWaveMode.CLASSIC_SIREN -> if (modRate > 11f) SirenLfoShape.SQUARE_SLEW else if (modRate < 5.5f) SirenLfoShape.EXP_RAMP_DOWN else SirenLfoShape.TRIANGLE
                SirenWaveMode.SPACE_ECHO_CHIRP -> SirenLfoShape.EXP_RAMP_DOWN
                else -> SirenLfoShape.SINE
            },
            echoMode: SpaceEchoMode = defaultEchoMode,
            springDrip: Float = defaultSpringDrip,
            consoleHpfHz: Float = if (mode == SirenWaveMode.LASER_ZAP && hz < 140f) 24f else if (mode == SirenWaveMode.SPACE_ECHO_CHIRP) 220f else 115f
        ): DubSirenPatch {
            val carrier = fxCarrierInRegister(hz, if (mode == SirenWaveMode.LASER_ZAP && hz < 140f) 52f else 65f, 2400f)
            val baseMidi = (69.0 + 12.0 * kotlin.math.log2(carrier / 440.0)).roundToInt()
            val steps = if (mode == SirenWaveMode.STEPPED_ARP || mode == SirenWaveMode.TAPE_REWIND) {
                fxScaleSteps(baseMidi, rootMidi, scale).filter { it in 0..19 }.ifEmpty { listOf(0, 3, 5, 7, 10, 12) }
            } else emptyList()
            return DubSirenPatch(
                mode = mode,
                carrierHz = carrier,
                modRateHz = vary(modRate * rateScale, 0.20f).coerceIn(0.25f, 38f),
                modDepthSemi = vary(modDepth, 0.16f),
                durationMs = vary(durMs, 0.15f),
                springMix = vary(spring * springBoost, 0.15f).coerceIn(0f, 0.9f),
                tapeEchoMix = vary(echo * echoBoost, 0.15f).coerceIn(0f, 0.85f),
                echoTimeMs = vary(echoMs, 0.10f),
                cutoffHz = vary(if (targetGenre == DubSirenGenre.ROOTS_DUB_SIREN) (cutoff * 0.84f).coerceAtLeast(320f) else cutoff, 0.14f),
                resonanceQ = vary(genreResQ, 0.16f),
                drive = random.nextDouble(0.18, 0.44).toFloat(),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed(),
                subMix = vary(subMix, 0.14f),
                echoFeedback = vary(echoFeedback, 0.08f),
                pulseWidth = vary(pulseWidth, 0.14f),
                lfoShape = lfoShape,
                filterEnvAmount = when (mode) {
                    SirenWaveMode.LASER_ZAP, SirenWaveMode.SPACE_ECHO_CHIRP -> 0.62f
                    SirenWaveMode.HORN_RISER -> 0.44f
                    else -> 0.34f
                },
                consoleHpfHz = vary(consoleHpfHz, 0.12f),
                echoMode = echoMode,
                springDrip = vary(springDrip, 0.12f),
                scaleSteps = steps
            ).validated()
        }

        val specs = when (targetGenre) {
            DubSirenGenre.JUNGLE_RUDEBOY -> listOf(
                "Rudeboy Siren" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 7.5f, 12f, 540f, 0.42f, 0.58f, lfoShape = SirenLfoShape.EXP_RAMP_DOWN),
                "Fast Alarm" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 15.0f, 8f, 420f, 0.36f, 0.52f, lfoShape = SirenLfoShape.SQUARE_SLEW),
                "Amen Arp FX" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[3]).toFloat(), 10.5f, 12f, 520f, 0.40f, 0.58f),
                "Laser Zap 1" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[4] + 12).toFloat(), 10.0f, 21f, 195f, 0.30f, 0.44f, 8800f),
                "Laser Zap 2" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[6] + 12).toFloat(), 14.0f, 24f, 165f, 0.28f, 0.38f, 9800f),
                "Jungle Chirp" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 12.5f, 9f, 340f, 0.52f, 0.68f),
                "Airhorn Riser" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 6.0f, 14f, 720f, 0.48f, 0.58f),
                "Wheel-Up 1" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[1]).toFloat(), 6.5f, 18f, 580f, 0.44f, 0.54f),
                "Sub Drop FX" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[0] - 24).toFloat(), 1.8f, 19f, 480f, 0.22f, 0.24f, 2600f),
                "Spring Boing" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 16.0f, 6f, 260f, 0.80f, 0.52f, 4200f, springDrip = 0.88f),
                "Rudeboy Stb" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 11.5f, 7f, 360f, 0.40f, 0.56f),
                "Wheel-Up 2" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[7]).toFloat(), 9.0f, 22f, 660f, 0.48f, 0.62f),
                "UFO Siren" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[3] + 12).toFloat(), 19.0f, 14f, 490f, 0.50f, 0.60f, 7800f, lfoShape = SirenLfoShape.SAMPLE_HOLD),
                "Echo Blast" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 8.0f, 11f, 310f, 0.56f, 0.76f, echoMode = SpaceEchoMode.TRIPLE_HEAD_DUB),
                "Soundclash" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[0] - 12).toFloat(), 4.5f, 10f, 680f, 0.58f, 0.54f, 4600f),
                "Soundman FX" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[6]).toFloat(), 14.5f, 15f, 440f, 0.48f, 0.64f)
            )
            DubSirenGenre.DANCEHALL_LASER -> listOf(
                "Dancehall Zap" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[0] + 12).toFloat(), 11.0f, 22f, 210f, 0.34f, 0.48f, 9200f),
                "Pew Pew Laser" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[4] + 12).toFloat(), 16.0f, 24f, 175f, 0.28f, 0.42f, 10400f),
                "Airhorn Blast" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 5.5f, 11f, 560f, 0.46f, 0.58f, 6800f),
                "Baddest Siren" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 8.5f, 12f, 520f, 0.42f, 0.54f, 6200f, lfoShape = SirenLfoShape.EXP_RAMP_DOWN),
                "Pull-Up Spin" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[3]).toFloat(), 7.5f, 20f, 540f, 0.38f, 0.46f, 7200f),
                "Bashment Arp" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 12.0f, 12f, 440f, 0.40f, 0.56f, 6600f),
                "Selector Chirp" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[6]).toFloat(), 14.0f, 9f, 290f, 0.48f, 0.66f, 7400f),
                "Bass Drop Zap" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[0] - 24).toFloat(), 2.2f, 20f, 460f, 0.20f, 0.22f, 2800f, subMix = 0.52f),
                "UFO Beam" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[4] + 12).toFloat(), 21.0f, 15f, 440f, 0.44f, 0.58f, 8600f, lfoShape = SirenLfoShape.TRIANGLE),
                "Spring Ray" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 18.0f, 7f, 250f, 0.74f, 0.50f, 5400f, springDrip = 0.85f),
                "Yard Alarm" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 15.0f, 8f, 380f, 0.36f, 0.52f, 6400f),
                "Wheel-Up Fast" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[7]).toFloat(), 10.5f, 24f, 490f, 0.42f, 0.56f, 8200f),
                "Foghorn Drop" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[0] - 12).toFloat(), 4.2f, 10f, 640f, 0.52f, 0.48f, 4200f, subMix = 0.48f),
                "Echo Sting" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 9.0f, 12f, 270f, 0.50f, 0.74f, 7800f),
                "Phaser Zap" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[3]).toFloat(), 13.5f, 18f, 230f, 0.36f, 0.48f, 8800f),
                "Clash Riser" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[1]).toFloat(), 6.8f, 16f, 720f, 0.50f, 0.58f, 6000f)
            )
            DubSirenGenre.STEPPERS_ALARM -> listOf(
                "Steppers Alarm" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 9.5f, 10f, 560f, 0.48f, 0.60f, 5400f, lfoShape = SirenLfoShape.SQUARE_SLEW),
                "Militant Pulse" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 8.0f, 12f, 580f, 0.46f, 0.62f, 5000f, pulseWidth = 0.28f),
                "Dub Sirens 1" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 5.5f, 14f, 680f, 0.56f, 0.64f, 4800f, lfoShape = SirenLfoShape.EXP_RAMP_DOWN),
                "UK Dub Chirp" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 11.0f, 8f, 340f, 0.58f, 0.72f, 5600f),
                "Sub Weight" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[0] - 24).toFloat(), 1.6f, 17f, 540f, 0.24f, 0.28f, 2200f, subMix = 0.56f),
                "Steppers Horn" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[3]).toFloat(), 4.8f, 13f, 780f, 0.56f, 0.58f, 4600f),
                "4-Step Dub" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[6]).toFloat(), 12.0f, 15f, 460f, 0.48f, 0.64f, 5800f),
                "Tape Brake" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[1]).toFloat(), 5.2f, 16f, 640f, 0.44f, 0.52f, 4800f),
                "Spring Whip" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 15.0f, 6f, 270f, 0.82f, 0.56f, 4200f, springDrip = 0.90f),
                "Laser Warning" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[4] + 12).toFloat(), 9.0f, 19f, 220f, 0.34f, 0.46f, 7600f),
                "Aba Shanti FX" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 13.5f, 9f, 490f, 0.52f, 0.62f, 5200f, lfoShape = SirenLfoShape.TRIANGLE),
                "Rewind Sirens" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[7]).toFloat(), 7.8f, 20f, 690f, 0.48f, 0.60f, 5800f),
                "Tower Horn" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[0] - 12).toFloat(), 3.6f, 9f, 820f, 0.62f, 0.54f, 3800f, subMix = 0.45f),
                "Echo Dub Hit" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 7.2f, 10f, 310f, 0.60f, 0.76f, 5000f, echoMode = SpaceEchoMode.TRIPLE_HEAD_DUB),
                "Rasta Arp" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[1]).toFloat(), 10.0f, 7f, 420f, 0.46f, 0.58f, 5200f),
                "High Alert" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[3] + 12).toFloat(), 17.0f, 12f, 520f, 0.50f, 0.60f, 6800f, lfoShape = SirenLfoShape.EXP_RAMP_UP)
            )
            DubSirenGenre.SPACE_ECHO_SFX -> listOf(
                "RE-201 Swell" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 6.2f, 9f, 460f, 0.62f, 0.78f, 4400f, echoFeedback = 0.80f, echoMode = SpaceEchoMode.TRIPLE_HEAD_DUB),
                "MultiHead Chp" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 11.5f, 11f, 340f, 0.56f, 0.76f, 5200f, echoFeedback = 0.78f, echoMode = SpaceEchoMode.PING_PONG_TRIPLET),
                "Spring Splash" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 16.0f, 6f, 260f, 0.84f, 0.66f, 3900f, echoFeedback = 0.72f, springDrip = 0.94f),
                "Tape Osc Sire" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 4.4f, 12f, 680f, 0.58f, 0.74f, 4200f, echoFeedback = 0.78f, lfoShape = SirenLfoShape.SINE),
                "Capstan Brake" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[1]).toFloat(), 4.8f, 18f, 660f, 0.52f, 0.70f, 4000f, echoFeedback = 0.76f),
                "Dub Arp Echo" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[3]).toFloat(), 7.5f, 12f, 540f, 0.58f, 0.75f, 4600f, echoFeedback = 0.77f),
                "Feedback Zap" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[4] + 12).toFloat(), 8.8f, 20f, 240f, 0.48f, 0.72f, 6800f, echoFeedback = 0.79f),
                "Spring Boing" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 14.5f, 5f, 280f, 0.85f, 0.62f, 3600f, echoFeedback = 0.72f, springDrip = 0.92f),
                "Dub Sub Drop" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[0] - 24).toFloat(), 1.5f, 18f, 540f, 0.30f, 0.52f, 2200f, subMix = 0.48f, echoFeedback = 0.70f),
                "Echo Horn Ris" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 4.2f, 13f, 780f, 0.64f, 0.74f, 4500f, echoFeedback = 0.76f),
                "Head-3 Flutter" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[6]).toFloat(), 13.0f, 8f, 480f, 0.55f, 0.76f, 5000f, echoFeedback = 0.79f, lfoShape = SirenLfoShape.TRIANGLE),
                "Rewind Dub" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[7]).toFloat(), 7.2f, 21f, 720f, 0.56f, 0.74f, 4800f, echoFeedback = 0.77f),
                "Cosmic Chirp" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[3] + 12).toFloat(), 17.5f, 14f, 360f, 0.64f, 0.78f, 6400f, echoFeedback = 0.81f),
                "Tank Whip" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 9.5f, 10f, 310f, 0.82f, 0.74f, 4100f, echoFeedback = 0.76f, springDrip = 0.90f),
                "King Tubby St" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 9.8f, 7f, 430f, 0.60f, 0.74f, 4400f, echoFeedback = 0.77f),
                "Runaway Tape" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 5.5f, 12f, 520f, 0.66f, 0.82f, 4700f, echoFeedback = 0.82f, echoMode = SpaceEchoMode.TRIPLE_HEAD_DUB)
            )
            DubSirenGenre.SOUNDSYSTEM_DROP -> listOf(
                "Sub Bomb Drop" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[0] - 24).toFloat(), 1.4f, 21f, 640f, 0.20f, 0.28f, 2100f, subMix = 0.60f),
                "Soundclash Hr" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[0] - 12).toFloat(), 3.6f, 12f, 840f, 0.56f, 0.56f, 3800f, subMix = 0.54f),
                "Yard Sub Dive" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[2] - 24).toFloat(), 1.9f, 19f, 560f, 0.22f, 0.30f, 2500f, subMix = 0.56f),
                "Heavy Siren" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 5.2f, 12f, 680f, 0.48f, 0.58f, 4600f, subMix = 0.48f, lfoShape = SirenLfoShape.EXP_RAMP_DOWN),
                "Wheel-Up Drop" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[1]).toFloat(), 5.8f, 20f, 680f, 0.46f, 0.54f, 4800f, subMix = 0.46f),
                "Foghorn Blast" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[3] - 12).toFloat(), 4.4f, 14f, 790f, 0.54f, 0.58f, 4200f, subMix = 0.50f),
                "Stack Shaker" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 7.8f, 12f, 560f, 0.46f, 0.58f, 4800f, subMix = 0.46f),
                "Laser Cannon" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[4] + 12).toFloat(), 9.5f, 23f, 230f, 0.34f, 0.46f, 8200f, subMix = 0.38f),
                "Scoop Bin Sub" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[4] - 24).toFloat(), 1.6f, 18f, 590f, 0.18f, 0.26f, 2300f, subMix = 0.58f),
                "Spring Shock" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 13.5f, 7f, 300f, 0.80f, 0.56f, 4100f, subMix = 0.42f, springDrip = 0.88f),
                "Jah Shaka Arp" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 10.5f, 9f, 440f, 0.48f, 0.60f, 5200f, subMix = 0.44f),
                "Pull-Up Heavy" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[7]).toFloat(), 8.0f, 22f, 740f, 0.50f, 0.62f, 5400f, subMix = 0.45f),
                "Clash Alarm" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 12.5f, 10f, 520f, 0.48f, 0.58f, 5600f, subMix = 0.42f, lfoShape = SirenLfoShape.SQUARE_SLEW),
                "Echo Chamber" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 7.5f, 11f, 330f, 0.58f, 0.74f, 5000f, subMix = 0.40f),
                "Dread Riser" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[1] - 12).toFloat(), 5.0f, 15f, 820f, 0.58f, 0.60f, 4400f, subMix = 0.50f),
                "Final Impact" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[0] - 12).toFloat(), 3.2f, 22f, 480f, 0.34f, 0.46f, 3600f, subMix = 0.54f)
            )
            else -> listOf(
                "Roots Siren" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 3.8f, 10f, 740f, 0.52f, 0.58f, lfoShape = SirenLfoShape.SINE),
                "Fast Alarm" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 11.5f, 7f, 520f, 0.38f, 0.48f, lfoShape = SirenLfoShape.SQUARE_SLEW),
                "Stepped Dub" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[3]).toFloat(), 6.5f, 12f, 640f, 0.48f, 0.55f),
                "Laser Zap 1" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[4] + 12).toFloat(), 8.0f, 19f, 240f, 0.32f, 0.42f, 8400f),
                "Laser Zap 2" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[6] + 12).toFloat(), 12.0f, 22f, 190f, 0.28f, 0.36f, 9600f),
                "Dub Chirp" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 9.2f, 8f, 380f, 0.58f, 0.68f),
                "Horn Riser" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 4.5f, 14f, 860f, 0.55f, 0.62f),
                "Tape Rewind" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[1]).toFloat(), 5.0f, 16f, 620f, 0.42f, 0.48f),
                "Sub Drop FX" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[0] - 24).toFloat(), 1.5f, 18f, 560f, 0.24f, 0.26f, 2400f),
                "Spring Boing" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 14.0f, 5f, 290f, 0.82f, 0.55f, 3800f, springDrip = 0.92f),
                "Rudeboy Stb" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 9.0f, 7f, 410f, 0.44f, 0.58f),
                "Wheel-Up" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[7]).toFloat(), 7.5f, 20f, 740f, 0.50f, 0.64f),
                "UFO Siren" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[3] + 12).toFloat(), 16.5f, 14f, 580f, 0.55f, 0.62f, 7600f, lfoShape = SirenLfoShape.SAMPLE_HOLD),
                "Echo Blast" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 6.0f, 11f, 320f, 0.62f, 0.78f, echoMode = SpaceEchoMode.TRIPLE_HEAD_DUB),
                "Yard Horn" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[0] - 12).toFloat(), 3.8f, 9f, 780f, 0.64f, 0.54f, 4200f),
                "Soundman FX" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[6]).toFloat(), 13.0f, 15f, 480f, 0.52f, 0.65f)
            )
        }
        val renderPad: (Int, Pair<String, DubSirenPatch>) -> KitPad = { idx, (label, patch) ->
            checked()
            val pcm = if (idx in activePadIndices) render(patch, checkCancelled = checked) else ShortArray(0)
            KitPad(idx, label, pcm, sfxPatch = patch)
        }
        val activeCount = specs.indices.count { it in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(specs, renderPad) else specs.mapIndexed(renderPad)
        checked()
        return result
    }
}
