package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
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
    val pulseWidth: Float = 0.5f
) {
    fun validated(): DubSirenPatch = copy(
        carrierHz = carrierHz.bounded(540f, 65f, 2400f),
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
        pulseWidth = pulseWidth.bounded(0.5f, 0.15f, 0.85f)
    )
}

/**
 * [SFX] Dub Siren, Spring-Reverb & Sound-System FX Engine.
 * Combines PolyBLEP siren/alarm oscillators, LFO/stepped/rewind pitch modulators,
 * a 6-tap dispersive spring-reverb tank, and an RE-201 style tape-echo delay line.
 */
object DubSirenSynth {
    private const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI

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
        val echoDelay = p.echoTimeMs * .001
        val echoTail = if (p.tapeEchoMix > 0f) {
            if (p.echoFeedback > 0f) echoDelay * maxOf(1.0, kotlin.math.ln(1e-5) / kotlin.math.ln(p.echoFeedback.toDouble())) + echoDelay
            else echoDelay + .08
        } else 0.0
        val springTail = if (p.springMix > 0f) 1.6 else 0.0
        val lastDelay = maxOf(if (p.tapeEchoMix > 0f) echoDelay + .002 else 0.0, if (p.springMix > 0f) .083 else 0.0)
        val quietWindow = maxOf(.05, lastDelay + .025)
        val tail = FxRenderTail(SAMPLE_RATE,
            (durSec + maxOf(.14, echoTail, springTail) + quietWindow + .12).coerceAtMost(16.0),
            durSec + lastDelay + .03, quietWindow)
        val totalOut = tail.maxFrames
        var usedOut = totalOut
        val activeRenderSamples = (durSec * renderRate).roundToInt().coerceAtLeast(256)
        val pcm = ShortArray(totalOut)

        val baseHz = p.carrierHz.toDouble()
        var oscPhase = rng.nextUnitDouble()
        var detuneUpPhase = rng.nextUnitDouble()
        var detuneDnPhase = rng.nextUnitDouble()
        var subPhase = 0.0
        var modPhase = rng.nextUnitDouble()
        val modInc = p.modRateHz.toDouble() / renderRate
        var smoothLfo = 0.0
        val lfoSmoothAlpha = 1.0 - exp(-TWO_PI * 160.0 / renderRate)
        val arpSmoothAlpha = 1.0 - exp(-TWO_PI * 380.0 / renderRate)
        val arpPattern = when ((p.seed and 3)) {
            0 -> doubleArrayOf(-1.0, -0.33, 0.33, 1.0, 0.33, -0.33, 0.67, 1.0)
            1 -> doubleArrayOf(-1.0, 0.0, -0.5, 0.5, 0.0, 1.0, 0.5, -0.5)
            2 -> doubleArrayOf(-1.0, -1.0, 0.33, 0.33, 1.0, 0.33, -0.33, 1.0)
            else -> doubleArrayOf(1.0, 0.33, -0.33, -1.0, -0.33, 0.33, 1.0, 0.0)
        }
        var smoothChirpGate = 1.0
        val chirpGateAlpha = 1.0 - exp(-TWO_PI * 240.0 / renderRate)

        val svf = ResonantSvf(p.cutoffHz.toDouble(), p.resonanceQ.toDouble(), renderRate)
        val springBand = if (p.springMix > 0f) ResonantSvf(1950.0, 1.35, renderRate) else null
        val scrubBand = if (p.mode == SirenWaveMode.TAPE_REWIND) ResonantSvf(3100.0, 1.6, renderRate) else null

        // 6-tap dispersive spring-reverb tank + 3-stage in-loop allpass dispersion + in-loop damping/DC block
        val springTaps = intArrayOf(
            (0.0113 * renderRate).roundToInt().coerceAtLeast(24),
            (0.0197 * renderRate).roundToInt().coerceAtLeast(36),
            (0.0289 * renderRate).roundToInt().coerceAtLeast(48),
            (0.0411 * renderRate).roundToInt().coerceAtLeast(64),
            (0.0537 * renderRate).roundToInt().coerceAtLeast(80),
            (0.0683 * renderRate).roundToInt().coerceAtLeast(96)
        )
        val springBuf = if (p.springMix > 0f) DoubleArray(springTaps.max() + 8) else DoubleArray(0)
        var springIdx = 0
        var springLp = 0.0
        val springLpAlpha = 1.0 - exp(-TWO_PI * 3600.0 / renderRate)
        var springLoopLp = 0.0
        val springLoopLpAlpha = 1.0 - exp(-TWO_PI * 4400.0 / renderRate)
        var springLoopDcPrev = 0.0
        var springLoopHpState = 0.0
        var springDcPrev = 0.0
        var springHpState = 0.0
        val tankHpAlpha = exp(-TWO_PI * 45.0 / renderRate)

        // 3-stage short allpass diffuser for metallic spring-tank dispersion
        val spAp1Len = (0.0023 * renderRate).roundToInt().coerceAtLeast(12)
        val spAp2Len = (0.0039 * renderRate).roundToInt().coerceAtLeast(16)
        val spAp3Len = (0.0067 * renderRate).roundToInt().coerceAtLeast(24)
        val spAp1Buf = if (p.springMix > 0f) DoubleArray(spAp1Len) else DoubleArray(0)
        val spAp2Buf = if (p.springMix > 0f) DoubleArray(spAp2Len) else DoubleArray(0)
        val spAp3Buf = if (p.springMix > 0f) DoubleArray(spAp3Len) else DoubleArray(0)
        var spAp1Idx = 0
        var spAp2Idx = 0
        var spAp3Idx = 0

        // RE-201 Space Echo fractional-delay feedback tank + 180 Hz in-loop HPF + dual-head tap
        val echoSamples = ((p.echoTimeMs / 1000.0) * renderRate).roundToInt().coerceIn(64, renderRate)
        val echoHead2Samples = (echoSamples * 0.618).roundToInt().coerceAtLeast(32)
        val maxFlutterSamples = (0.0012 * renderRate).roundToInt() + 16
        val echoBufLen = echoSamples + maxFlutterSamples + 64
        val echoBuf = if (p.tapeEchoMix > 0f) DoubleArray(echoBufLen) else DoubleArray(0)
        var echoIdx = 0
        var echoLp = 0.0
        val echoLpAlpha = 1.0 - exp(-TWO_PI * 2200.0 / renderRate)
        var echoDcPrev = 0.0
        var echoHpState = 0.0
        var echoSendDcPrev = 0.0
        var echoSendHpState = 0.0
        val echoSendHpAlpha = exp(-TWO_PI * 180.0 / renderRate)
        var flutterPhase = rng.nextUnitDouble()
        val flutterInc = 1.9 / renderRate
        var echoWowPhase = rng.nextUnitDouble()
        val echoWowInc = 0.45 / renderRate

        val postChain = PostChainProcessor(
            drive = p.drive.toDouble(),
            driveCharacter = p.driveCharacter,
            vintageMode = p.vintageMode,
            filterType = p.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = baseHz < 120.0
        )

        val fadeIn = (0.004 * renderRate).roundToInt().coerceAtLeast(16)
        val fadeOut = (0.024 * renderRate).roundToInt().coerceAtLeast(32)
        val gainScale = p.level * velScale * 0.78
        val sourceForce = .55 + .45 * velScale
        val lfoAlpha = if (p.mode == SirenWaveMode.STEPPED_ARP) arpSmoothAlpha else lfoSmoothAlpha

        for (outIdx in 0 until totalOut) {
            if ((outIdx and 255) == 0) checked()
            for (os in 0 until oversample) {
                val sampleIdx = outIdx * oversample + os
                val filtered = if (sampleIdx < activeRenderSamples) {
                    val activeNorm = (sampleIdx.toDouble() / activeRenderSamples).coerceIn(0.0, 1.0)
                    val gateEnv = when {
                        sampleIdx >= activeRenderSamples -> 0.0
                        sampleIdx < fadeIn -> sampleIdx.toDouble() / fadeIn
                        sampleIdx > activeRenderSamples - fadeOut -> (activeRenderSamples - sampleIdx).toDouble() / fadeOut
                        else -> 1.0
                    }

                    val rawLfoMod = when (p.mode) {
                        SirenWaveMode.CLASSIC_SIREN -> SynthAudioCommon.fastSinNorm(modPhase)
                        SirenWaveMode.STEPPED_ARP -> {
                            val stepIdx = (modPhase * 8.0).toInt().coerceIn(0, 7)
                            arpPattern[stepIdx]
                        }
                        SirenWaveMode.LASER_ZAP -> FxCurves.laser.at(activeNorm) * 2.0 - .5 + .08 * SynthAudioCommon.fastSinNorm(modPhase) * (1.0 - activeNorm)
                        SirenWaveMode.HORN_RISER -> FxCurves.riser.at(activeNorm) * 2.0 - 0.8 + 0.14 * SynthAudioCommon.fastSinNorm(modPhase)
                        SirenWaveMode.SPACE_ECHO_CHIRP -> {
                            val burstGate = if (activeNorm < 0.48 && modPhase < 0.58) 1.0 else 0.18
                            SynthAudioCommon.fastSinNorm(modPhase) * burstGate
                        }
                        SirenWaveMode.TAPE_REWIND -> {
                            // Exponential backward spin-up then tape-brake drop
                            if (activeNorm < 0.72) {
                                FxCurves.rewindUp.at(activeNorm / .72) * 1.45 + .06 * SynthAudioCommon.fastSinNorm(modPhase)
                            } else {
                                val brakeU = (activeNorm - 0.72) / 0.28
                                FxCurves.rewindBrake.at(brakeU) * 2.45 - 1.0 + .06 * SynthAudioCommon.fastSinNorm(modPhase)
                            }
                        }
                    }
                    smoothLfo += lfoAlpha * (rawLfoMod - smoothLfo)
                    val lfoMod = smoothLfo
                    val instHz = (baseHz * FxPitchRatio.at(p.modDepthSemi * lfoMod)).coerceIn(28.0, 14500.0)
                    val dt = instHz / renderRate
                    oscPhase += dt
                    if (oscPhase >= 1.0) oscPhase -= floor(oscPhase)
                    val dtUp = (dt * 1.0052).coerceAtMost(0.45)
                    val dtDn = (dt * 0.9948).coerceAtMost(0.45)
                    if (p.mode == SirenWaveMode.HORN_RISER) {
                        detuneUpPhase += dtUp
                        if (detuneUpPhase >= 1.0) detuneUpPhase -= floor(detuneUpPhase)
                        detuneDnPhase += dtDn
                        if (detuneDnPhase >= 1.0) detuneDnPhase -= floor(detuneDnPhase)
                    }
                    subPhase += (dt * 0.5)
                    if (subPhase >= 1.0) subPhase -= floor(subPhase)

                    // PolyBLEP variable-PWM pulse + sawtooth hybrid siren oscillator (with true dual-detune on HORN_RISER)
                    val pw = p.pulseWidth.toDouble()
                    var sq = if (oscPhase < pw) 1.0 else -1.0
                    sq += SynthAudioCommon.polyBlep(oscPhase, dt)
                    sq -= SynthAudioCommon.polyBlep((oscPhase + (1.0 - pw)).let { if (it >= 1.0) it - 1.0 else it }, dt)
                    sq -= (2.0 * pw - 1.0) // DC-balance asymmetric pulse width
                    val saw = (2.0 * oscPhase - 1.0) - SynthAudioCommon.polyBlep(oscPhase, dt)
                    val hornDetune = if (p.mode == SirenWaveMode.HORN_RISER) {
                        val sUp = (2.0 * detuneUpPhase - 1.0) - SynthAudioCommon.polyBlep(detuneUpPhase, dtUp)
                        val sDn = (2.0 * detuneDnPhase - 1.0) - SynthAudioCommon.polyBlep(detuneDnPhase, dtDn)
                        (sUp + sDn) * 0.24
                    } else 0.0
                    val sub = SynthAudioCommon.fastSinNorm(subPhase)
                    val rewindNoise = if (p.mode == SirenWaveMode.TAPE_REWIND) {
                        val speedNorm = (instHz / baseHz).coerceIn(0.3, 3.0) / 3.0
                        scrubBand!!.processBandPass(rng.nextSignedDouble()) * (0.10 + 0.16 * speedNorm)
                    } else 0.0
                    val targetChirpGate = if (p.mode == SirenWaveMode.SPACE_ECHO_CHIRP && activeNorm < 0.48 && modPhase > 0.65) 0.18 else 1.0
                    smoothChirpGate += chirpGateAlpha * (targetChirpGate - smoothChirpGate)
                    val dryOsc = (sq * 0.55 + saw * 0.32 + hornDetune + sub * p.subMix + rewindNoise) * gateEnv * smoothChirpGate

                    modPhase += modInc
                    if (modPhase >= 1.0) modPhase -= floor(modPhase)
                    svf.process(dryOsc * sourceForce)
                } else svf.process(0.0)

                // 6-tap dispersive spring-reverb tank + 3-stage in-loop allpass + in-loop damping & 45 Hz DC-blocker
                val postSpring = if (p.springMix > 0f) {
                    val spLen = springBuf.size
                    var spSum = 0.0
                    for (t in springTaps.indices) {
                        var idx = springIdx - springTaps[t]
                        if (idx < 0) idx += spLen
                        val sign = if ((t and 1) == 0) 1.0 else -1.0
                        spSum += springBuf[idx] * sign * (0.34 - t * 0.035)
                    }
                    val spInLoop = filtered + spSum * 0.44
                    val spAp1Del = spAp1Buf[spAp1Idx]
                    val spAp1In = spInLoop + spAp1Del * 0.52
                    spAp1Buf[spAp1Idx] = spAp1In
                    val spAp1Out = spAp1Del - 0.52 * spAp1In
                    if (++spAp1Idx == spAp1Len) spAp1Idx = 0

                    val spAp2Del = spAp2Buf[spAp2Idx]
                    val spAp2In = spAp1Out + spAp2Del * 0.48
                    spAp2Buf[spAp2Idx] = spAp2In
                    val spAp2Out = spAp2Del - 0.48 * spAp2In
                    if (++spAp2Idx == spAp2Len) spAp2Idx = 0

                    val spAp3Del = spAp3Buf[spAp3Idx]
                    val spAp3In = spAp2Out + spAp3Del * 0.45
                    spAp3Buf[spAp3Idx] = spAp3In
                    val spDispersed = spAp3Del - 0.45 * spAp3In
                    if (++spAp3Idx == spAp3Len) spAp3Idx = 0

                    // In-loop 4.4 kHz damping + 45 Hz DC block prevents DC & metallic fizz buildup
                    springLoopLp += springLoopLpAlpha * (spDispersed - springLoopLp)
                    springLoopHpState = tankHpAlpha * (springLoopHpState + springLoopLp - springLoopDcPrev)
                    springLoopDcPrev = springLoopLp
                    springBuf[springIdx] = tanh(springLoopHpState)
                    if (++springIdx == spLen) springIdx = 0

                    springLp += springLpAlpha * (springBand!!.processBandPass(spSum) * 0.58 + spSum * 0.42 - springLp)
                    springHpState = tankHpAlpha * (springHpState + springLp - springDcPrev)
                    springDcPrev = springLp
                    filtered + springHpState * p.springMix
                } else {
                    filtered
                }

                // RE-201 Tape Echo fractional-delay feedback line with dual tape-head smear, wow/flutter & 180 Hz in-loop HPF
                val wet = if (p.tapeEchoMix > 0f) {
                    val flutterOffset = (0.0009 * renderRate) * (
                        0.68 * SynthAudioCommon.fastSinNorm(flutterPhase) +
                            0.32 * SynthAudioCommon.fastSinNorm(echoWowPhase)
                        )
                    val echoHead1 = fxDelayRead(echoBuf, echoIdx, echoSamples, flutterOffset)
                    val echoHead2 = fxDelayRead(echoBuf, echoIdx, echoHead2Samples, flutterOffset * .7)

                    val echoDel = (echoHead1 * .82 + echoHead2 * .24) / 1.06

                    echoLp += echoLpAlpha * (echoDel - echoLp)
                    // 180 Hz HPF inside the feedback loop thins out successive tape repeats authentically
                    echoHpState = echoSendHpAlpha * (echoHpState + echoLp - echoDcPrev)
                    echoDcPrev = echoLp

                    echoSendHpState = echoSendHpAlpha * (echoSendHpState + postSpring - echoSendDcPrev)
                    echoSendDcPrev = postSpring
                    val fbGain = p.echoFeedback.toDouble()
                    echoBuf[echoIdx] = tanh(echoSendHpState + echoHpState * fbGain)
                    if (++echoIdx == echoBufLen) echoIdx = 0
                    flutterPhase = (flutterPhase + flutterInc).let { it - floor(it) }
                    echoWowPhase = (echoWowPhase + echoWowInc).let { it - floor(it) }
                    postSpring + echoHpState * p.tapeEchoMix * 0.82
                } else {
                    postSpring
                }
                val endFade = tail.fade(outIdx)
                if (postChain.step(sampleIdx, wet, gainScale * endFade)) {
                    pcm[outIdx] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }

            }
            if (tail.shouldStop(outIdx, pcm[outIdx])) { usedOut = outIdx + 1; break }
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
        val scaleNotes = Sub808Synth.padNotes(60 + Math.floorMod(rootNote, 12), scale)
        val echoMs = when (targetGenre) {
            DubSirenGenre.SPACE_ECHO_SFX -> 240f
            DubSirenGenre.JUNGLE_RUDEBOY -> 135f
            DubSirenGenre.STEPPERS_ALARM -> 165f
            else -> 195f
        }
        val vintage = VintageMode.CLEAN_16BIT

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
            DubSirenGenre.DANCEHALL_LASER, DubSirenGenre.STEPPERS_ALARM -> 2.3f
            DubSirenGenre.SPACE_ECHO_SFX -> 1.5f
            else -> 1.8f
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
            echoFeedback: Float = if (targetGenre == DubSirenGenre.SPACE_ECHO_SFX) 0.74f else 0.60f,
            pulseWidth: Float = if (targetGenre == DubSirenGenre.DANCEHALL_LASER) 0.34f else 0.5f
        ) = DubSirenPatch(
            mode = mode,
            carrierHz = fxCarrierInRegister(hz, 65f, 2400f),
            modRateHz = vary(modRate * rateScale, 0.22f).coerceIn(0.25f, 38f),
            modDepthSemi = vary(modDepth, 0.18f),
            durationMs = vary(durMs, 0.16f),
            springMix = vary(spring * springBoost, 0.16f).coerceIn(0f, 0.9f),
            tapeEchoMix = vary(echo * echoBoost, 0.16f).coerceIn(0f, 0.85f),
            echoTimeMs = vary(echoMs, 0.12f),
            cutoffHz = vary(if (targetGenre == DubSirenGenre.ROOTS_DUB_SIREN) (cutoff * 0.84f).coerceAtLeast(320f) else cutoff, 0.15f),
            resonanceQ = vary(genreResQ, 0.18f),
            drive = random.nextDouble(0.18, 0.44).toFloat(),
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed(),
            subMix = vary(subMix, 0.15f),
            echoFeedback = vary(echoFeedback, 0.10f),
            pulseWidth = vary(pulseWidth, 0.15f)
        ).validated()

        val specs = when (targetGenre) {
            DubSirenGenre.JUNGLE_RUDEBOY -> listOf(
                "Rudeboy Siren" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 7.5f, 12f, 540f, 0.42f, 0.58f),
                "Fast Alarm" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 15.0f, 8f, 420f, 0.36f, 0.52f),
                "Amen Arp FX" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[3]).toFloat(), 10.5f, 12f, 520f, 0.40f, 0.58f),
                "Laser Zap 1" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz((scaleNotes[4] + 12)).toFloat(), 10.0f, 21f, 195f, 0.30f, 0.44f, 8800f),
                "Laser Zap 2" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz((scaleNotes[6] + 12)).toFloat(), 14.0f, 24f, 165f, 0.28f, 0.38f, 9800f),
                "Jungle Chirp" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 12.5f, 9f, 320f, 0.52f, 0.68f),
                "Airhorn Riser" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 6.0f, 14f, 720f, 0.48f, 0.58f),
                "Wheel-Up 1" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[1]).toFloat(), 6.5f, 18f, 580f, 0.44f, 0.54f),
                "Sub Drop FX" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz((scaleNotes[0] - 12)).toFloat(), 1.8f, 19f, 480f, 0.32f, 0.28f, 2600f),
                "Spring Boing" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 16.0f, 6f, 260f, 0.78f, 0.52f, 4200f),
                "Rudeboy Stb" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 11.5f, 7f, 360f, 0.40f, 0.56f),
                "Wheel-Up 2" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[7]).toFloat(), 9.0f, 22f, 660f, 0.48f, 0.62f),
                "UFO Siren" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz((scaleNotes[3] + 12)).toFloat(), 19.0f, 14f, 490f, 0.50f, 0.60f, 7800f),
                "Echo Blast" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 8.0f, 11f, 290f, 0.56f, 0.76f),
                "Soundclash" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz((scaleNotes[0] - 5)).toFloat(), 4.5f, 10f, 680f, 0.58f, 0.54f, 4600f),
                "Soundman FX" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[6]).toFloat(), 14.5f, 15f, 440f, 0.48f, 0.64f)
            )
            DubSirenGenre.DANCEHALL_LASER -> listOf(
                "Dancehall Zap" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz((scaleNotes[0] + 12)).toFloat(), 11.0f, 22f, 210f, 0.34f, 0.48f, 9200f),
                "Pew Pew Laser" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz((scaleNotes[4] + 12)).toFloat(), 16.0f, 24f, 175f, 0.28f, 0.42f, 10400f),
                "Airhorn Blast" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 5.5f, 11f, 560f, 0.46f, 0.58f, 6800f),
                "Baddest Siren" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 8.5f, 12f, 520f, 0.42f, 0.54f, 6200f),
                "Pull-Up Spin" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[3]).toFloat(), 7.5f, 20f, 540f, 0.38f, 0.46f, 7200f),
                "Bashment Arp" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 12.0f, 12f, 440f, 0.40f, 0.56f, 6600f),
                "Selector Chirp" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[6]).toFloat(), 14.0f, 9f, 280f, 0.48f, 0.66f, 7400f),
                "Bass Drop Zap" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz((scaleNotes[0] - 12)).toFloat(), 2.2f, 20f, 460f, 0.30f, 0.26f, 2800f, subMix = 0.52f),
                "UFO Beam" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz((scaleNotes[4] + 12)).toFloat(), 21.0f, 15f, 440f, 0.44f, 0.58f, 8600f),
                "Spring Ray" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 18.0f, 7f, 240f, 0.72f, 0.50f, 5400f),
                "Yard Alarm" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 15.0f, 8f, 380f, 0.36f, 0.52f, 6400f),
                "Wheel-Up Fast" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[7]).toFloat(), 10.5f, 24f, 490f, 0.42f, 0.56f, 8200f),
                "Foghorn Drop" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz((scaleNotes[0] - 5)).toFloat(), 4.2f, 10f, 640f, 0.52f, 0.48f, 4200f, subMix = 0.48f),
                "Echo Sting" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 9.0f, 12f, 260f, 0.50f, 0.74f, 7800f),
                "Phaser Zap" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz(scaleNotes[3]).toFloat(), 13.5f, 18f, 230f, 0.36f, 0.48f, 8800f),
                "Clash Riser" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[1]).toFloat(), 6.8f, 16f, 720f, 0.50f, 0.58f, 6000f)
            )
            DubSirenGenre.STEPPERS_ALARM -> listOf(
                "Steppers Alarm" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 9.5f, 10f, 560f, 0.48f, 0.60f, 5400f),
                "Militant Pulse" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 8.0f, 12f, 580f, 0.46f, 0.62f, 5000f, pulseWidth = 0.28f),
                "Dub Sirens 1" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 5.5f, 14f, 680f, 0.56f, 0.64f, 4800f),
                "UK Dub Chirp" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 11.0f, 8f, 340f, 0.58f, 0.72f, 5600f),
                "Sub Weight" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz((scaleNotes[0] - 12)).toFloat(), 1.6f, 17f, 540f, 0.36f, 0.32f, 2200f, subMix = 0.56f),
                "Steppers Horn" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[3]).toFloat(), 4.8f, 13f, 780f, 0.56f, 0.58f, 4600f),
                "4-Step Dub" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[6]).toFloat(), 12.0f, 15f, 460f, 0.48f, 0.64f, 5800f),
                "Tape Brake" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[1]).toFloat(), 5.2f, 16f, 640f, 0.44f, 0.52f, 4800f),
                "Spring Whip" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 15.0f, 6f, 270f, 0.80f, 0.56f, 4200f),
                "Laser Warning" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz((scaleNotes[4] + 12)).toFloat(), 9.0f, 19f, 220f, 0.34f, 0.46f, 7600f),
                "Aba Shanti FX" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 13.5f, 9f, 490f, 0.52f, 0.62f, 5200f),
                "Rewind Sirens" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[7]).toFloat(), 7.8f, 20f, 690f, 0.48f, 0.60f, 5800f),
                "Tower Horn" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz((scaleNotes[0] - 5)).toFloat(), 3.6f, 9f, 820f, 0.62f, 0.54f, 3800f, subMix = 0.45f),
                "Echo Dub Hit" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 7.2f, 10f, 310f, 0.60f, 0.76f, 5000f),
                "Rasta Arp" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[1]).toFloat(), 10.0f, 7f, 420f, 0.46f, 0.58f, 5200f),
                "High Alert" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz((scaleNotes[3] + 12)).toFloat(), 17.0f, 12f, 520f, 0.50f, 0.60f, 6800f)
            )
            else -> listOf(
                "Roots Siren" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 3.8f, 10f, 740f, 0.52f, 0.58f),
                "Fast Alarm" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 11.5f, 7f, 520f, 0.38f, 0.48f),
                "Stepped Dub" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[3]).toFloat(), 6.5f, 12f, 640f, 0.48f, 0.55f),
                "Laser Zap 1" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz((scaleNotes[4] + 12)).toFloat(), 8.0f, 19f, 240f, 0.32f, 0.42f, 8400f),
                "Laser Zap 2" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz((scaleNotes[6] + 12)).toFloat(), 12.0f, 22f, 190f, 0.28f, 0.36f, 9600f),
                "Dub Chirp" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 9.2f, 8f, 380f, 0.58f, 0.68f),
                "Horn Riser" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 4.5f, 14f, 860f, 0.55f, 0.62f),
                "Tape Rewind" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[1]).toFloat(), 5.0f, 16f, 620f, 0.42f, 0.48f),
                "Sub Drop FX" to makeSfx(SirenWaveMode.LASER_ZAP, Sub808Synth.noteToHz((scaleNotes[0] - 12)).toFloat(), 1.5f, 18f, 560f, 0.35f, 0.30f, 2400f),
                "Spring Boing" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[2]).toFloat(), 14.0f, 5f, 290f, 0.82f, 0.55f, 3800f),
                "Rudeboy Stb" to makeSfx(SirenWaveMode.STEPPED_ARP, Sub808Synth.noteToHz(scaleNotes[5]).toFloat(), 9.0f, 7f, 410f, 0.44f, 0.58f),
                "Wheel-Up" to makeSfx(SirenWaveMode.TAPE_REWIND, Sub808Synth.noteToHz(scaleNotes[7]).toFloat(), 7.5f, 20f, 740f, 0.50f, 0.64f),
                "UFO Siren" to makeSfx(SirenWaveMode.CLASSIC_SIREN, Sub808Synth.noteToHz((scaleNotes[3] + 12)).toFloat(), 16.5f, 14f, 580f, 0.55f, 0.62f, 7600f),
                "Echo Blast" to makeSfx(SirenWaveMode.SPACE_ECHO_CHIRP, Sub808Synth.noteToHz(scaleNotes[4]).toFloat(), 6.0f, 11f, 320f, 0.62f, 0.78f),
                "Yard Horn" to makeSfx(SirenWaveMode.HORN_RISER, Sub808Synth.noteToHz((scaleNotes[0] - 5)).toFloat(), 3.8f, 9f, 780f, 0.64f, 0.54f, 4200f),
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
