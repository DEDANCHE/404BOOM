package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlin.random.Random

private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
    (if (isFinite()) this else fallback).coerceIn(min, max)

enum class CircuitBentGenre(val shortLabel: String) {
    ANY("ANY"),
    SPEAK_BENT("SPEAK BENT"),
    CLOCK_STARVED_TOY("CLOCK STARVE"),
    DATA_CORRUPTION("DATA GLITCH"),
    ATARI_PUNK_ZAP("ATARI PUNK"),
    GLITCH_TOY_PERC("TOY PERC"),
    LOFI_MODEM_CHAOS("MODEM CHAOS");
    val label: String get() = shortLabel
}

enum class BentCircuitMode(val shortLabel: String) {
    CLOCK_DROOP("CLK DROOP"),
    XOR_RING_GLITCH("XOR RING"),
    FORMANT_TOY_SPEECH("SPEAK FORM"),
    STEPPED_NOISE_BURST("STEP NOISE"),
    CAPACITOR_SQUEAL("CAP SQUEAL"),
    BIT_CRUSH_ARP("BIT ARP")
}

data class CircuitBentPatch(
    val mode: BentCircuitMode = BentCircuitMode.CLOCK_DROOP,
    val carrierHz: Float = 260f,
    val clockStarve: Float = 0.55f,
    val bendIntensity: Float = 0.48f,
    val formantHz: Float = 1150f,
    val decayMs: Float = 240f,
    val cutoffHz: Float = 6800f,
    val resonanceQ: Float = 2.4f,
    val drive: Float = 0.32f,
    val driveCharacter: DriveCharacter = DriveCharacter.WAVEFOLD,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.LINEAR_PHASE_FIR,
    val level: Float = 0.85f,
    val seed: Int = 8008,
    val subMix: Float = 0.25f,
    val dutyCycle: Float = 0.5f,
    val sputter: Float = 0.35f,
    val glitchSlewMs: Float = 1.2f,
    val pitchSteps: List<Int> = listOf(0, 5, 7, 12, -5, 19)
) {
    fun validated(): CircuitBentPatch = copy(
        carrierHz = carrierHz.bounded(260f, 45f, 2200f),
        clockStarve = clockStarve.bounded(0.55f, 0f, 1f),
        bendIntensity = bendIntensity.bounded(0.48f, 0f, 1f),
        formantHz = formantHz.bounded(1150f, 240f, 4200f),
        decayMs = decayMs.bounded(240f, 40f, 1600f),
        cutoffHz = cutoffHz.bounded(6800f, 420f, 17500f),
        resonanceQ = resonanceQ.bounded(2.4f, 0.6f, 6.5f),
        drive = drive.bounded(0.32f, 0f, 1f),
        level = level.bounded(0.85f, 0f, 1f),
        seed = if (seed == 0) 8008 else seed,
        subMix = subMix.bounded(0.25f, 0f, 0.85f),
        dutyCycle = dutyCycle.bounded(0.5f, 0.1f, 0.9f),
        sputter = sputter.bounded(0.35f, 0f, 1f),
        glitchSlewMs = glitchSlewMs.bounded(1.2f, 0f, 20f),
        pitchSteps = pitchSteps.take(16).map { it.coerceIn(-24, 36) }.distinct().ifEmpty { listOf(0) }
    )
}

/**
 * [BNT] Circuit-Bent Toy & Clock-Starved Glitch Engine.
 * Models dynamic Vdd power-rail starvation & trigger-capacitor drum pitch snap,
 * 3-clock CMOS CD4070 XOR/ring-mod + RAM/ROM data-bus pin shorting,
 * Texas Instruments TMS5100 LPC-10 vowel formant tables with dispersed glottal chirp & frame freeze,
 * Forrest Mims 556 Dual-Timer Atari Punk Console astable->monostable subharmonic stepping,
 * high-clock sagged 15-bit/7-bit LFSR noise bursts, and deterministic bit-flipped ROM arpeggios.
 */
object CircuitBentSynth {
    private const val SAMPLE_RATE = 48_000

    fun render(patch: CircuitBentPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = fxCancellation(checkCancelled)
        checked()
        val p = patch.validated()
        if (p.level == 0f) return ShortArray(SAMPLE_RATE / 10)
        val pitchRng = FastAudioRng(p.seed.toLong() xor 0x9E3779B97F4A7C15uL.toLong())
        val vowelRng = FastAudioRng(p.seed.toLong() xor 0x243F6A8885A308D3L)
        val sputterRng = FastAudioRng(p.seed.toLong() xor 0x13198A2E03707344L)
        val noiseRng = FastAudioRng(p.seed.toLong() xor 0x3C6EF372FE94F82BL)
        val velScale = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)

        val oversample = if (
            p.mode == BentCircuitMode.XOR_RING_GLITCH ||
            p.mode == BentCircuitMode.CAPACITOR_SQUEAL ||
            p.drive > 0.25f ||
            p.carrierHz > 520f
        ) 4 else 2
        val renderRate = SAMPLE_RATE * oversample
        val decaySec = p.decayMs / 1000.0
        // Stop scheduling new source events before considering quiet output, then drain filter state.
        val sourceSeconds = decaySec * 8.3
        val sourceTicks = (sourceSeconds * renderRate).roundToInt()
        val sourceFadeTicks = minOf((.030 * renderRate).roundToInt(), sourceTicks / 4)
        val tail = FxRenderTail(SAMPLE_RATE, sourceSeconds + .30, sourceSeconds + .04, quietSeconds = .10)
        val totalOut = tail.maxFrames
        var usedOut = totalOut
        val pcm = ShortArray(totalOut)

        val baseHz = p.carrierHz.toDouble()
        var phaseA = 0.0
        var phaseB = 0.25
        var phaseC = 0.50
        var subPhase = 0.0
        val ampStep = exp(-1.0 / (decaySec * renderRate))
        var ampEnv = 1.0

        // Trigger-capacitor discharge pitch snap on low/mid circuit-bent drum hits (kicks, toms, snares)
        val initialSnapSemi = when {
            baseHz < 125.0 && p.mode == BentCircuitMode.CLOCK_DROOP -> 19.0 + 7.5 * p.bendIntensity
            baseHz < 245.0 && p.mode in setOf(
                BentCircuitMode.CLOCK_DROOP,
                BentCircuitMode.XOR_RING_GLITCH,
                BentCircuitMode.STEPPED_NOISE_BURST
            ) -> 7.5 + 5.5 * p.bendIntensity
            else -> 0.0
        }
        var percSnapSemi = initialSnapSemi
        val percSnapDecay = exp(-1.0 / ((if (baseHz < 125.0) 0.019 else 0.013) * renderRate))
        var transientNoiseEnv = if (
            p.mode in setOf(BentCircuitMode.XOR_RING_GLITCH, BentCircuitMode.STEPPED_NOISE_BURST) ||
            baseHz < 125.0
        ) 1.0 else 0.0
        val transientNoiseDecay = exp(-1.0 / (0.014 * renderRate))

        // TI TMS5100 LPC-10 3-formant vocal tract + unvoiced sibilant & ROM frame-freeze buffer
        val f1Q = (p.resonanceQ * 1.45).toDouble().coerceIn(0.9, 7.8)
        val f2Q = (p.resonanceQ * 1.30).toDouble().coerceIn(0.9, 7.2)
        val f3Q = (p.resonanceQ * 1.15).toDouble().coerceIn(0.9, 6.2)
        val speech = p.mode == BentCircuitMode.FORMANT_TOY_SPEECH
        val formantScale = (p.formantHz / 1150.0).coerceIn(0.42, 2.35)
        var vowelIdx = (p.seed ushr 3) and 7
        var targetF1 = BentLpcVowelTable.f1(vowelIdx, formantScale)
        var targetF2 = BentLpcVowelTable.f2(vowelIdx, formantScale)
        var targetF3 = BentLpcVowelTable.f3(vowelIdx, formantScale)
        var smoothF1 = targetF1
        var smoothF2 = targetF2
        var smoothF3 = targetF3
        val formantSvf = if (speech) ResonantSvf(smoothF1, f1Q, renderRate) else null
        val formantSvf2 = if (speech) ResonantSvf(smoothF2, f2Q, renderRate) else null
        val formantSvf3 = if (speech) ResonantSvf(smoothF3, f3Q, renderRate) else null
        val f1Weight = 1.18
        val f2Weight = 0.88
        val f3Weight = 0.48
        val formantAlpha = 1.0 - exp(-2.0 * PI * 95.0 / renderRate)
        var consonantEnv = 0.0
        val consonantDecay = exp(-1.0 / (0.013 * renderRate))
        var sibilantLp = 0.0
        val sibilantAlpha = 1.0 - exp(-2.0 * PI * 2700.0 / renderRate)
        val lpcFreezeLen = (0.0014 * renderRate).roundToInt().coerceIn(32, 512)
        val lpcFreezeBuf = if (speech) DoubleArray(lpcFreezeLen) else DoubleArray(0)
        var lpcFreezeWrite = 0
        var lpcFreezeRead = 0
        var lpcFreezeRemaining = 0

        // Forrest Mims 556 Dual-Timer Atari Punk Console core
        val apcCore = if (p.mode == BentCircuitMode.CAPACITOR_SQUEAL) BentApc556Core() else null

        // Register-aware 2-inch toy mylar speaker & ABS plastic enclosure resonance (bypassed on sub kicks)
        val toySpeakerMix = ((baseHz - 115.0) / 220.0).coerceIn(0.0, 1.0) * 0.22
        val toyBoxBpf = if (toySpeakerMix > 0.01) ResonantSvf(720.0, 1.65, renderRate) else null
        val toyConeBpf = if (toySpeakerMix > 0.01) ResonantSvf(2250.0, 1.85, renderRate) else null

        val toneSvf = ResonantSvf(p.cutoffHz * (.65 + .35 * velScale), p.resonanceQ.toDouble(), renderRate)

        // Variable clock-starve sample-and-hold, high-clock stepped LFSR, and bass-preserving DC blocker
        var holdSample = 0.0
        var clockAccum = 1.0 // Capture sample 0 immediately on first tick
        val pitchSteps = p.pitchSteps.toIntArray()
        val initialPitchStep = if (p.mode == BentCircuitMode.BIT_CRUSH_ARP && p.bendIntensity > 0f && 0 !in pitchSteps) {
            pitchSteps.first().toDouble()
        } else 0.0
        var glitchTargetSemi = initialPitchStep
        var glitchSemi = initialPitchStep
        val glitchAlpha = if (p.glitchSlewMs == 0f) 1.0 else 1.0 - exp(-1.0 / (p.glitchSlewMs * .001 * renderRate))
        var glitchTimer = 0
        var arpStepIdx = -1
        var arpStepAccent = 0.0
        val arpAccentDecay = exp(-1.0 / (0.011 * renderRate))
        var dataBusMask = p.seed and 0xFF
        var activeDuty = p.dutyCycle.toDouble()
        var smoothDuty = activeDuty
        val dutyAlpha = 1.0 - exp(-1.0 / (.001 * renderRate))
        val dutySteps = doubleArrayOf(.25, .5, 1.0, .75)
        var sputterGate = 1.0
        var smoothSputterGate = 1.0
        val sputterSlew = 1.0 - exp(-2.0 * PI * 420.0 / renderRate)

        // Dedicated high-frequency LFSR clock accumulator so noise percussion has true 1.5..14 kHz snap
        var lfsr = (p.seed and 0x7FFF).coerceAtLeast(1)
        var lfsrSample = 1.0
        var lfsrClockAccum = 0.0
        var lfsrShortMode = false

        // Dynamic Vdd power-rail current follower
        var speakerCurrentDraw = 0.0
        val currentFollowAlpha = 1.0 - exp(-1.0 / (0.008 * renderRate))

        var dcPrev = 0.0
        var dcHpState = 0.0
        val dcHpAlpha = exp(-2.0 * PI * 4.0 / renderRate)

        val postChain = PostChainProcessor(
            drive = p.drive.toDouble(),
            driveCharacter = p.driveCharacter,
            vintageMode = p.vintageMode,
            filterType = p.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = baseHz < 120.0
        )

        val gainScale = p.level * velScale * 0.78
        val clockRemainder = 1.0 - p.clockStarve
        val clockFactor = .03 + .97 * clockRemainder * clockRemainder
        val needsSecondOscillator = p.mode != BentCircuitMode.FORMANT_TOY_SPEECH && p.mode != BentCircuitMode.BIT_CRUSH_ARP

        for (outIdx in 0 until totalOut) {
            if ((outIdx and 255) == 0) checked()
            for (os in 0 until oversample) {
                val sampleIdx = outIdx * oversample + os
                val filtered = if (sampleIdx < sourceTicks) {
                    val sagProgress = (sampleIdx.toDouble() / (decaySec * renderRate)).coerceIn(0.0, 1.0)
                    val timeSec = sampleIdx.toDouble() / renderRate

                    // Capacitor / voltage droop pitch glitch, ROM address counter & brownout sputter scheduler
                    if (glitchTimer <= 0) {
                        arpStepIdx++
                        dataBusMask = (dataBusMask * 1103515245 + 12345) ushr 16
                        if (p.mode == BentCircuitMode.BIT_CRUSH_ARP) {
                            if (p.bendIntensity > 0f && pitchSteps.isNotEmpty()) {
                                // Deterministic ROM address counter with bit-flipped glitch jumps
                                val flipBit = if (pitchRng.nextUnitDouble() < p.bendIntensity * 0.58) {
                                    1 shl ((dataBusMask and 3).coerceAtMost(2))
                                } else 0
                                val stepIndex = ((arpStepIdx xor flipBit).coerceAtLeast(0)) % pitchSteps.size
                                glitchTargetSemi = pitchSteps[stepIndex].toDouble()
                                arpStepAccent = 0.34 * p.bendIntensity
                            } else {
                                glitchTargetSemi = 0.0
                            }
                            activeDuty = (p.dutyCycle * dutySteps[arpStepIdx and 3]).coerceIn(.10, .90)
                        } else {
                            if (pitchRng.nextUnitDouble() < p.bendIntensity * (0.18 + p.bendIntensity * 0.65)) {
                                val semiJump = when (p.mode) {
                                    BentCircuitMode.CAPACITOR_SQUEAL -> pitchRng.nextSignedDouble() * 16.0 * p.bendIntensity
                                    else -> {
                                        if (pitchSteps.size > 1 && pitchRng.nextUnitDouble() < 0.65) {
                                            val picked = pitchSteps[(pitchRng.nextUnitDouble() * pitchSteps.size).toInt().coerceAtMost(pitchSteps.lastIndex)]
                                            picked * (0.55 + 0.45 * p.bendIntensity)
                                        } else {
                                            pitchRng.nextSignedDouble() * (9.0 * p.bendIntensity)
                                        }
                                    }
                                }
                                glitchTargetSemi = semiJump
                                if (speech) {
                                    // Step TI TMS5100 LPC vowel table + trigger unvoiced consonant or ROM bus freeze
                                    val stepOffset = 1 + (vowelRng.nextUnitDouble() * (BentLpcVowelTable.VOWEL_COUNT - 1)).toInt()
                                    vowelIdx = (vowelIdx + stepOffset) and 7
                                    val pitchJitter = 0.90 + vowelRng.nextUnitDouble() * 0.22
                                    targetF1 = BentLpcVowelTable.f1(vowelIdx, formantScale * pitchJitter)
                                    targetF2 = BentLpcVowelTable.f2(vowelIdx, formantScale * pitchJitter)
                                    targetF3 = BentLpcVowelTable.f3(vowelIdx, formantScale * pitchJitter)
                                    consonantEnv = 0.52 + 0.24 * p.bendIntensity
                                    if (p.bendIntensity > 0.42f && vowelRng.nextUnitDouble() < 0.30 * p.bendIntensity) {
                                        lpcFreezeRemaining = ((0.008 + 0.012 * p.bendIntensity) * renderRate).roundToInt()
                                        lpcFreezeRead = 0
                                    }
                                }
                            } else {
                                glitchTargetSemi = 0.0
                            }
                            activeDuty = p.dutyCycle.toDouble()
                        }
                        lfsrShortMode = p.bendIntensity > 0.45f && (dataBusMask and 3) == 1

                        // Brownout contact-sputter drop when bendIntensity & sputter are high
                        sputterGate = if (p.sputter > 0f && sagProgress > 0.16 && sputterRng.nextUnitDouble() < (p.sputter * 0.28 * (0.3 + sagProgress))) {
                            0.12
                        } else {
                            1.0
                        }
                        glitchTimer = if (p.mode == BentCircuitMode.BIT_CRUSH_ARP) {
                            ((0.022 + (1.0 - p.bendIntensity) * 0.022) * renderRate).roundToInt().coerceAtLeast(128)
                        } else {
                            ((0.012 + (1.0 - p.bendIntensity) * 0.055) * renderRate).roundToInt().coerceAtLeast(64)
                        }
                    }
                    glitchTimer--
                    glitchSemi += glitchAlpha * (glitchTargetSemi - glitchSemi)
                    arpStepAccent *= arpAccentDecay
                    percSnapSemi *= percSnapDecay
                    transientNoiseEnv *= transientNoiseDecay

                    // Dynamic Vdd rail sag combines thermal battery droop + instantaneous speaker current load
                    val dynamicRailSag = (FxCurves.sag.at(sagProgress) * 0.78 + speakerCurrentDraw * 0.28).coerceIn(0.0, 1.0)
                    val dutySkew = -0.07 * p.clockStarve * dynamicRailSag
                    val targetDuty = (activeDuty + dutySkew).coerceIn(0.10, 0.90)
                    val previousDuty = smoothDuty
                    smoothDuty += dutyAlpha * (targetDuty - smoothDuty)
                    val dutyChange = smoothDuty - previousDuty
                    smoothSputterGate += sputterSlew * (sputterGate - smoothSputterGate)

                    if (speech) {
                        smoothF1 += formantAlpha * (targetF1 - smoothF1)
                        smoothF2 += formantAlpha * (targetF2 - smoothF2)
                        smoothF3 += formantAlpha * (targetF3 - smoothF3)
                        if ((sampleIdx and 15) == 0) {
                            formantSvf!!.setCutoff(smoothF1)
                            formantSvf2!!.setCutoff(smoothF2)
                            formantSvf3!!.setCutoff(smoothF3)
                        }
                        consonantEnv *= consonantDecay
                    }

                    // Battery voltage sag slows down pitch & clock rate over the audible decay; CAPACITOR_SQUEAL adds RC sweep
                    val sagDepth = if (p.mode == BentCircuitMode.CLOCK_DROOP) 0.58 else 0.17
                    val sagMult = (1.0 - sagDepth * p.clockStarve * dynamicRailSag).coerceIn(0.28, 1.0)
                    val capCurve = FxCurves.capacitor.at(sagProgress)
                    val capSweep = if (p.mode == BentCircuitMode.CAPACITOR_SQUEAL) {
                        FxPitchRatio.at(capCurve * (16.8 * p.bendIntensity))
                    } else 1.0
                    val instHzA = (baseHz * FxPitchRatio.at(glitchSemi + percSnapSemi) * sagMult * capSweep).coerceIn(24.0, 14000.0)
                    val instHzB = if (needsSecondOscillator) (instHzA * (1.4142 + p.bendIntensity * .95)).coerceIn(30.0, 16000.0) else 0.0
                    val instHzC = if (p.mode == BentCircuitMode.XOR_RING_GLITCH) {
                        (instHzA * (2.236 + p.bendIntensity * 0.68)).coerceIn(45.0, 17500.0)
                    } else 0.0

                    val dtA = instHzA / renderRate
                    val dtB = instHzB / renderRate
                    val dtC = instHzC / renderRate
                    phaseA += dtA
                    phaseB += dtB
                    phaseC += dtC
                    if (p.subMix > 0f) subPhase += dtA * 0.5
                    if (phaseA >= 1.0) phaseA -= floor(phaseA)
                    if (phaseB >= 1.0) phaseB -= floor(phaseB)
                    if (phaseC >= 1.0) phaseC -= floor(phaseC)
                    if (subPhase >= 1.0) subPhase -= floor(subPhase)

                    // Clock 15-bit / 7-bit LFSR at dedicated high-frequency sagged clock rate
                    val lfsrRateHz = ((2600.0 + instHzA * 8.2) * (1.0 - 0.48 * p.clockStarve * dynamicRailSag)).coerceIn(1100.0, 16500.0)
                    lfsrClockAccum += lfsrRateHz / renderRate
                    if (lfsrClockAccum >= 1.0) {
                        lfsrClockAccum -= floor(lfsrClockAccum)
                        val bit = lfsr and 1
                        val tapMask = if (lfsrShortMode) 0x0060 else 0x4001
                        lfsr = (lfsr shr 1) xor (if (bit != 0) tapMask else 0)
                        if (lfsr == 0) lfsr = 0x5A3C
                        lfsrSample = if (bit != 0) 1.0 else -1.0
                    }

                    val sqA = if (p.mode != BentCircuitMode.CAPACITOR_SQUEAL) fxPulse(phaseA, dtA, smoothDuty, dutyChange) else 0.0
                    val sqB = if (p.mode == BentCircuitMode.XOR_RING_GLITCH || p.mode == BentCircuitMode.CLOCK_DROOP) fxPulse(phaseB, dtB, .5) else 0.0
                    val modeOsc = when (p.mode) {
                        BentCircuitMode.XOR_RING_GLITCH -> {
                            val sqC = fxPulse(phaseC, dtC, 0.38)
                            val ringAB = sqA * sqB
                            // 3-clock CD4070 CMOS XOR intermodulation + transient clock noise snap + data-bus pin short
                            val xorComp = -(sqA + (2.0 * smoothDuty - 1.0)) * sqB * (0.72 + 0.28 * sqC) * .85
                            val rawXor = (ringAB * (1.0 - 0.38 * p.bendIntensity) + xorComp * (0.38 * p.bendIntensity)) * 0.88 +
                                lfsrSample * transientNoiseEnv * (0.14 + 0.14 * p.bendIntensity)
                            bentDataBusCorrupt(rawXor, 0.34 * p.bendIntensity, dataBusMask)
                        }
                        BentCircuitMode.STEPPED_NOISE_BURST -> {
                            // Bent clap / toy drum multi-burst envelope on mid-register percussion
                            val multiBurst = if (p.bendIntensity > 0.35f && baseHz in 240.0..780.0 && timeSec < 0.028) {
                                0.72 + 0.28 * SynthAudioCommon.fastSinNorm(timeSec * 125.0)
                            } else 1.0
                            val fine = noiseRng.nextSignedDouble() * 0.18
                            val gatedLfsr = lfsrSample * (0.34 + 0.54 * sqA) + fine
                            bentDataBusCorrupt(gatedLfsr * multiBurst, 0.24 * p.bendIntensity, dataBusMask)
                        }
                        BentCircuitMode.FORMANT_TOY_SPEECH -> {
                            if (lpcFreezeRemaining > 0 && lpcFreezeBuf.isNotEmpty()) {
                                lpcFreezeRemaining--
                                val frozen = lpcFreezeBuf[lpcFreezeRead]
                                lpcFreezeRead = (lpcFreezeRead + 1) % lpcFreezeLen
                                frozen
                            } else {
                                // TI TMS5100 dispersed glottal chirp + high-passed unvoiced fricative sibilant
                                val glottal = bentGlottalChirp(phaseA, dtA, sqA)
                                val rawNoise = noiseRng.nextSignedDouble() * 0.55 + lfsrSample * 0.45
                                sibilantLp += sibilantAlpha * (rawNoise - sibilantLp)
                                val sibilantHp = rawNoise - sibilantLp
                                val excite = glottal * 0.84 + sibilantHp * consonantEnv * 0.52
                                val fSum = formantSvf!!.processBandPass(excite) * f1Weight +
                                    formantSvf2!!.processBandPass(excite) * f2Weight +
                                    formantSvf3!!.processBandPass(excite) * f3Weight +
                                    sibilantHp * consonantEnv * 0.16
                                val voiced = tanh(fSum * 0.74)
                                if (lpcFreezeBuf.isNotEmpty()) {
                                    lpcFreezeBuf[lpcFreezeWrite] = voiced
                                    lpcFreezeWrite = (lpcFreezeWrite + 1) % lpcFreezeLen
                                }
                                voiced
                            }
                        }
                        BentCircuitMode.CAPACITOR_SQUEAL -> {
                            val modSin = SynthAudioCommon.fastSinNorm(phaseB)
                            apcCore!!.step(
                                dtA = dtA,
                                modSin = modSin,
                                capEnvelope = capCurve,
                                dutyCycle = smoothDuty,
                                bendIntensity = p.bendIntensity.toDouble()
                            ) * 0.92
                        }
                        BentCircuitMode.BIT_CRUSH_ARP -> {
                            val harmonicChime = SynthAudioCommon.fastSinNorm(phaseA * 2.0) * (0.18 * arpStepAccent)
                            bentDataBusCorrupt(sqA + harmonicChime, 0.22 * p.bendIntensity, dataBusMask)
                        }
                        else -> {
                            // CLOCK_DROOP: voltage-starved CMOS oscillator + cross-clock bleed + percussive beater click
                            val beaterClick = if (baseHz < 130.0) lfsrSample * transientNoiseEnv * 0.16 else 0.0
                            sqA * (1.0 - p.bendIntensity * 0.52) + (sqA * sqB) * (p.bendIntensity * 0.52) + beaterClick
                        }
                    }
                    val sub = if (p.subMix == 0f) {
                        0.0
                    } else if (p.mode == BentCircuitMode.BIT_CRUSH_ARP) {
                        fxPulse(subPhase, dtA * .5, .5)
                    } else {
                        SynthAudioCommon.fastSinNorm(subPhase)
                    }
                    val preCmos = (modeOsc * (1.0 - .22 * p.subMix) + sub * (.55 * p.subMix)) *
                        (1.0 + arpStepAccent) * smoothSputterGate
                    val rawOsc = bentStarvedCmosClip(preCmos, p.clockStarve.toDouble(), dynamicRailSag)

                    // Full internal-rate capture at zero starvation; reduction/quantization grow from zero.
                    val effClockHz = (renderRate * clockFactor * sagMult).coerceIn(640.0, renderRate.toDouble())
                    clockAccum += effClockHz / renderRate
                    if (clockAccum >= 1.0) {
                        clockAccum -= floor(clockAccum)
                        val levels = 4.0 + (1.0 - p.clockStarve) * 60.0
                        val quantized = floor(rawOsc * levels + .5) / levels
                        holdSample = rawOsc + (quantized - rawOsc) * p.clockStarve
                    }
                    speakerCurrentDraw += currentFollowAlpha * (abs(holdSample * ampEnv) - speakerCurrentDraw)

                    dcHpState = dcHpAlpha * (dcHpState + holdSample - dcPrev)
                    dcPrev = holdSample
                    val sourceRemaining = sourceTicks - 1 - sampleIdx
                    val sourceRelease = if (sourceRemaining >= sourceFadeTicks) 1.0 else .5 * (1.0 - cos(PI * sourceRemaining / sourceFadeTicks))
                    val envShaped = dcHpState * ampEnv * sourceRelease
                    val speakerColored = if (toyBoxBpf != null && toyConeBpf != null) {
                        val box = toyBoxBpf.processBandPass(envShaped) * 0.55 + toyConeBpf.processBandPass(envShaped) * 0.45
                        envShaped * (1.0 - toySpeakerMix * 0.35) + box * toySpeakerMix
                    } else {
                        envShaped
                    }
                    toneSvf.process(speakerColored)
                } else toneSvf.process(0.0)
                val attackFade = if (sampleIdx < 16) sampleIdx / 16.0 else 1.0
                val endFade = tail.fade(outIdx)
                if (postChain.step(sampleIdx, filtered * (.65 + .35 * velScale), gainScale * attackFade * endFade)) {
                    pcm[outIdx] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }

                ampEnv *= ampStep
            }
            if (tail.shouldStop(outIdx, pcm[outIdx])) { usedOut = outIdx + 1; break }
        }
        checked()
        val result = tail.finish(pcm, usedOut)
        checked()
        return result
    }

    fun resolveGenre(genre: CircuitBentGenre, random: Random): CircuitBentGenre =
        if (genre == CircuitBentGenre.ANY) {
            CircuitBentGenre.entries.filter { it != CircuitBentGenre.ANY }.random(random)
        } else genre

    fun generateRandomBentKit(
        genre: CircuitBentGenre = CircuitBentGenre.ANY,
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
        val musicalRoot = 48 + Math.floorMod(rootNote, 12)
        val scaleNotes = Sub808Synth.padNotes(musicalRoot, scale)
        val mainMode = when (targetGenre) {
            CircuitBentGenre.SPEAK_BENT -> BentCircuitMode.FORMANT_TOY_SPEECH
            CircuitBentGenre.CLOCK_STARVED_TOY -> BentCircuitMode.CLOCK_DROOP
            CircuitBentGenre.DATA_CORRUPTION -> BentCircuitMode.XOR_RING_GLITCH
            CircuitBentGenre.ATARI_PUNK_ZAP -> BentCircuitMode.CAPACITOR_SQUEAL
            CircuitBentGenre.GLITCH_TOY_PERC -> BentCircuitMode.STEPPED_NOISE_BURST
            else -> BentCircuitMode.BIT_CRUSH_ARP
        }
        val altMode = when (targetGenre) {
            CircuitBentGenre.SPEAK_BENT -> BentCircuitMode.BIT_CRUSH_ARP
            CircuitBentGenre.CLOCK_STARVED_TOY -> BentCircuitMode.FORMANT_TOY_SPEECH
            CircuitBentGenre.DATA_CORRUPTION -> BentCircuitMode.BIT_CRUSH_ARP
            CircuitBentGenre.ATARI_PUNK_ZAP -> BentCircuitMode.XOR_RING_GLITCH
            CircuitBentGenre.GLITCH_TOY_PERC -> BentCircuitMode.CLOCK_DROOP
            else -> BentCircuitMode.XOR_RING_GLITCH
        }
        val genreDriveChar = when (targetGenre) {
            CircuitBentGenre.SPEAK_BENT,
            CircuitBentGenre.CLOCK_STARVED_TOY,
            CircuitBentGenre.GLITCH_TOY_PERC -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.WAVEFOLD
        }
        val genreVintage = when (targetGenre) {
            CircuitBentGenre.DATA_CORRUPTION -> VintageMode.LOFI_8BIT
            CircuitBentGenre.SPEAK_BENT,
            CircuitBentGenre.CLOCK_STARVED_TOY,
            CircuitBentGenre.GLITCH_TOY_PERC,
            CircuitBentGenre.LOFI_MODEM_CHAOS -> VintageMode.VINTAGE_12BIT
            CircuitBentGenre.ATARI_PUNK_ZAP,
            CircuitBentGenre.ANY -> VintageMode.CLEAN_16BIT
        }
        val genreResQ = when (targetGenre) {
            CircuitBentGenre.SPEAK_BENT -> 3.3f
            CircuitBentGenre.ATARI_PUNK_ZAP -> 3.5f
            CircuitBentGenre.LOFI_MODEM_CHAOS -> 3.1f
            CircuitBentGenre.DATA_CORRUPTION -> 2.8f
            CircuitBentGenre.CLOCK_STARVED_TOY -> 2.6f
            else -> 2.3f
        }
        val genreSlewMs = when (targetGenre) {
            CircuitBentGenre.DATA_CORRUPTION -> 0.25f
            CircuitBentGenre.LOFI_MODEM_CHAOS -> 0.35f
            CircuitBentGenre.ATARI_PUNK_ZAP -> 0.85f
            CircuitBentGenre.GLITCH_TOY_PERC -> 0.95f
            CircuitBentGenre.SPEAK_BENT -> 1.8f
            else -> 3.4f
        }

        fun vary(base: Float, pct: Float): Float =
            base * (1f + (random.nextFloat() * 2f - 1f) * pct)

        fun scaleHz(targetHz: Float, minHz: Float = 45f, maxHz: Float = 2200f): Float {
            val targetMidi = (69.0 + 12.0 * kotlin.math.log2(targetHz.coerceAtLeast(20f) / 440.0)).roundToInt()
            return percussionScaleHz(targetMidi, musicalRoot, scale, minHz, maxHz)
        }

        fun makeBent(
            mode: BentCircuitMode,
            hz: Float,
            starve: Float,
            bend: Float,
            decayMs: Float,
            formantHz: Float = 1150f,
            cutoffHz: Float = 6800f,
            subMix: Float = if (targetGenre == CircuitBentGenre.SPEAK_BENT) 0.34f else 0.25f,
            dutyCycle: Float = if (targetGenre == CircuitBentGenre.ATARI_PUNK_ZAP) 0.35f else 0.5f,
            sputter: Float = if (targetGenre in setOf(CircuitBentGenre.CLOCK_STARVED_TOY, CircuitBentGenre.DATA_CORRUPTION)) 0.55f else 0.32f
        ): CircuitBentPatch {
            val regHz = fxCarrierInRegister(hz, 45f, 2200f)
            val baseMidi = (69.0 + 12.0 * kotlin.math.log2(regHz / 440.0)).roundToInt()
            return CircuitBentPatch(
                mode = mode,
                carrierHz = regHz,
                clockStarve = vary(starve, 0.16f),
                bendIntensity = vary(bend, 0.16f),
                formantHz = vary(formantHz, 0.16f),
                decayMs = vary(decayMs, 0.18f),
                cutoffHz = vary(cutoffHz, 0.14f),
                resonanceQ = vary(genreResQ, 0.14f),
                drive = random.nextDouble(0.22, 0.50).toFloat(),
                driveCharacter = genreDriveChar,
                vintageMode = genreVintage,
                seed = nextSeed(),
                subMix = vary(subMix, 0.15f),
                dutyCycle = vary(dutyCycle, 0.15f),
                sputter = vary(sputter, 0.18f),
                glitchSlewMs = vary(genreSlewMs, 0.20f),
                pitchSteps = fxScaleSteps(baseMidi, musicalRoot, scale)
            ).validated()
        }

        val pads = mutableListOf<KitPad>()
        // Pads 0..7: Ascending scale-locked circuit-bent carriers (Pads 0..3 primary circuit, Pads 4..7 complementary bend).
        for (i in 0..7) {
            val midi = scaleNotes[i]
            val hz = Sub808Synth.noteToHz(midi).toFloat()
            val padMode = if (i < 4) mainMode else altMode
            val modeTag = when (padMode) {
                BentCircuitMode.FORMANT_TOY_SPEECH -> "Speak"
                BentCircuitMode.CLOCK_DROOP -> "Droop"
                BentCircuitMode.XOR_RING_GLITCH -> "XOR"
                BentCircuitMode.CAPACITOR_SQUEAL -> "Cap"
                BentCircuitMode.STEPPED_NOISE_BURST -> "Glitch"
                BentCircuitMode.BIT_CRUSH_ARP -> "BitArp"
            }
            val patch = makeBent(
                mode = padMode,
                hz = hz,
                starve = random.nextDouble(0.35, 0.82).toFloat(),
                bend = random.nextDouble(0.25, 0.78).toFloat(),
                decayMs = random.nextDouble(160.0, 340.0).toFloat(),
                formantHz = (hz * 3.5f).coerceIn(450f, 3200f)
            )
            pads.add(KitPad(i, "$modeTag ${Sub808Synth.noteName(midi)}", ShortArray(0), bentPatch = patch))
        }

        // Pads 8..15: Genre-Tailored Clock-Starved Zaps, Speak-Box & Glitch Percussion (Scale-Quantized)
        val extras = when (targetGenre) {
            CircuitBentGenre.SPEAK_BENT -> listOf(
                "Speak Vowel A" to makeBent(BentCircuitMode.FORMANT_TOY_SPEECH, scaleHz(135f, 90f, 220f), 0.48f, 0.45f, 340f, 820f, 4400f),
                "Speak Vowel E" to makeBent(BentCircuitMode.FORMANT_TOY_SPEECH, scaleHz(165f, 110f, 260f), 0.52f, 0.58f, 290f, 1540f, 5200f),
                "Speak Glitch" to makeBent(BentCircuitMode.FORMANT_TOY_SPEECH, scaleHz(210f, 140f, 320f), 0.74f, 0.85f, 240f, 1180f, 5800f),
                "Clock Kick" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(72f, 48f, 110f), 0.65f, 0.35f, 190f, 600f, 2400f),
                "Toy Noise" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, scaleHz(480f, 320f, 720f), 0.78f, 0.75f, 110f, 2400f, 9400f),
                "XOR Snare" to makeBent(BentCircuitMode.XOR_RING_GLITCH, scaleHz(210f, 140f, 320f), 0.72f, 0.85f, 165f, 1600f, 8200f),
                "Robot Chime" to makeBent(BentCircuitMode.BIT_CRUSH_ARP, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 0.45f, 0.68f, 360f, 1450f, 6400f),
                "Battery Die" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(290f, 180f, 420f), 0.92f, 0.80f, 450f, 950f, 3600f)
            )
            CircuitBentGenre.ATARI_PUNK_ZAP -> listOf(
                "Atari Kick" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(68f, 48f, 110f), 0.58f, 0.45f, 180f, 550f, 2600f),
                "Punk Snare" to makeBent(BentCircuitMode.XOR_RING_GLITCH, scaleHz(240f, 160f, 340f), 0.68f, 0.90f, 155f, 1800f, 8600f),
                "Cap Zap 1" to makeBent(BentCircuitMode.CAPACITOR_SQUEAL, scaleHz(540f, 360f, 760f), 0.42f, 0.94f, 220f, 1600f, 7800f),
                "Cap Zap 2" to makeBent(BentCircuitMode.CAPACITOR_SQUEAL, scaleHz(780f, 520f, 1120f), 0.50f, 0.96f, 270f, 2100f, 8800f),
                "Toy Noise" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, scaleHz(520f, 340f, 740f), 0.72f, 0.82f, 120f, 2400f, 9400f),
                "Bit Arp Hit" to makeBent(BentCircuitMode.BIT_CRUSH_ARP, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 0.48f, 0.75f, 350f, 1450f, 6400f),
                "Modem Burst" to makeBent(BentCircuitMode.XOR_RING_GLITCH, scaleHz(840f, 560f, 1200f), 0.84f, 0.92f, 210f, 2100f, 9800f),
                "Battery Die" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(310f, 200f, 440f), 0.90f, 0.80f, 420f, 950f, 3600f)
            )
            CircuitBentGenre.DATA_CORRUPTION -> listOf(
                "Data Kick" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(66f, 48f, 110f), 0.72f, 0.55f, 180f, 520f, 2600f),
                "XOR Snare" to makeBent(BentCircuitMode.XOR_RING_GLITCH, scaleHz(210f, 140f, 320f), 0.78f, 0.92f, 165f, 1600f, 8400f),
                "Parity Burst" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, scaleHz(640f, 420f, 880f), 0.84f, 0.88f, 115f, 2400f, 9600f),
                "CRC Glitch" to makeBent(BentCircuitMode.XOR_RING_GLITCH, scaleHz(430f, 280f, 620f), 0.88f, 0.95f, 190f, 1950f, 9200f),
                "Bit Crash" to makeBent(BentCircuitMode.BIT_CRUSH_ARP, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 0.76f, 0.86f, 310f, 1450f, 6800f),
                "Modem Spike" to makeBent(BentCircuitMode.CAPACITOR_SQUEAL, scaleHz(920f, 600f, 1320f), 0.65f, 0.94f, 200f, 2200f, 8800f),
                "Corrupt Vox" to makeBent(BentCircuitMode.FORMANT_TOY_SPEECH, scaleHz(175f, 115f, 260f), 0.80f, 0.82f, 260f, 1320f, 5600f),
                "Bus Short" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(340f, 220f, 480f), 0.94f, 0.90f, 380f, 950f, 3800f)
            )
            CircuitBentGenre.GLITCH_TOY_PERC -> listOf(
                "Toy Kick" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(76f, 48f, 115f), 0.56f, 0.40f, 160f, 620f, 2400f),
                "Toy Snare" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, scaleHz(310f, 200f, 440f), 0.68f, 0.72f, 145f, 1800f, 8200f),
                "Toy Hat Cls" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, scaleHz(980f, 680f, 1420f), 0.74f, 0.65f, 65f, 3200f, 11200f),
                "Toy Hat Opn" to makeBent(BentCircuitMode.XOR_RING_GLITCH, scaleHz(760f, 520f, 1100f), 0.70f, 0.78f, 220f, 2900f, 10800f),
                "Toy Tom" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(145f, 95f, 220f), 0.54f, 0.48f, 190f, 820f, 3600f),
                "Bent Clap" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, scaleHz(440f, 300f, 640f), 0.76f, 0.85f, 155f, 2100f, 8800f),
                "Toy Bell" to makeBent(BentCircuitMode.XOR_RING_GLITCH, scaleHz(590f, 400f, 860f), 0.48f, 0.66f, 280f, 2400f, 9400f),
                "Battery Die" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(290f, 180f, 420f), 0.92f, 0.80f, 420f, 950f, 3600f)
            )
            CircuitBentGenre.LOFI_MODEM_CHAOS -> listOf(
                "Modem Handshake" to makeBent(BentCircuitMode.XOR_RING_GLITCH, scaleHz(980f, 680f, 1420f), 0.82f, 0.94f, 240f, 2200f, 10200f),
                "FSK Carrier" to makeBent(BentCircuitMode.BIT_CRUSH_ARP, Sub808Synth.noteToHz(scaleNotes[0] + 12).toFloat(), 0.74f, 0.88f, 290f, 1850f, 8600f),
                "Baudot Burst" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, scaleHz(720f, 480f, 1040f), 0.86f, 0.84f, 130f, 2600f, 9800f),
                "Dial-Up Squeal" to makeBent(BentCircuitMode.CAPACITOR_SQUEAL, scaleHz(1140f, 780f, 1680f), 0.58f, 0.96f, 260f, 2400f, 9400f),
                "Modem Kick" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(64f, 48f, 105f), 0.72f, 0.42f, 185f, 520f, 2400f),
                "Data Snare" to makeBent(BentCircuitMode.XOR_RING_GLITCH, scaleHz(235f, 155f, 340f), 0.78f, 0.90f, 155f, 1750f, 8400f),
                "Fax Chirp" to makeBent(BentCircuitMode.FORMANT_TOY_SPEECH, scaleHz(310f, 200f, 440f), 0.70f, 0.86f, 210f, 1650f, 7200f),
                "Line Drop" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(380f, 240f, 540f), 0.94f, 0.88f, 410f, 1100f, 4200f)
            )
            else -> listOf(
                "Clock Kick" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(72f, 48f, 110f), 0.65f, 0.35f, 190f, 600f, 2400f),
                "XOR Snare" to makeBent(BentCircuitMode.XOR_RING_GLITCH, scaleHz(210f, 140f, 320f), 0.72f, 0.85f, 165f, 1600f, 8200f),
                "Toy Noise" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, scaleHz(480f, 320f, 720f), 0.78f, 0.75f, 110f, 2400f, 9400f),
                "Speak Vowel" to makeBent(BentCircuitMode.FORMANT_TOY_SPEECH, scaleHz(145f, 95f, 220f), 0.58f, 0.55f, 320f, 1280f, 4800f),
                "Cap Squeal" to makeBent(BentCircuitMode.CAPACITOR_SQUEAL, scaleHz(620f, 420f, 900f), 0.45f, 0.92f, 260f, 1800f, 7600f),
                "Modem Burst" to makeBent(BentCircuitMode.XOR_RING_GLITCH, scaleHz(840f, 560f, 1200f), 0.86f, 0.94f, 210f, 2100f, 9800f),
                "Bit Arp Hit" to makeBent(BentCircuitMode.BIT_CRUSH_ARP, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 0.52f, 0.70f, 380f, 1450f, 6400f),
                "Battery Die" to makeBent(BentCircuitMode.CLOCK_DROOP, scaleHz(310f, 200f, 440f), 0.92f, 0.80f, 450f, 950f, 3600f)
            )
        }
        extras.forEachIndexed { idx, (label, patch) ->
            val padIndex = 8 + idx
            val muteGrp = if (targetGenre == CircuitBentGenre.GLITCH_TOY_PERC && padIndex in 10..11) {
                ChokeGroups.HATS
            } else {
                ChokeGroups.NONE
            }
            pads.add(KitPad(padIndex, label, ShortArray(0), muteGroup = muteGrp, bentPatch = patch))
        }
        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            if (pad.padIndex in activePadIndices) pad.copy(pcm = render(pad.bentPatch!!, checkCancelled = checked)) else pad
        }
        val activeCount = pads.count { it.padIndex in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(pads, renderPad) else pads.mapIndexed(renderPad)
        checked()
        return result
    }
}
