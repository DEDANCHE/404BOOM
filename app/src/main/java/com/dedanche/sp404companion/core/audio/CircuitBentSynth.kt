package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.cos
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
 * Models voltage-starved sample-clock sag, dual-oscillator XOR/ring-mod bit-bending,
 * toy Speak-&-Spell formant bandpass resonance, and stochastic capacitor glitch jumps.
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

        val oversample = 2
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
        var subPhase = 0.0
        val ampStep = exp(-1.0 / (decaySec * renderRate))
        var ampEnv = 1.0

        val f1Q = (p.resonanceQ * 1.4).toDouble().coerceIn(0.8, 7.5)
        val f2Q = (p.resonanceQ * 1.25).toDouble().coerceIn(0.8, 7.0)
        val f3Q = (p.resonanceQ * 1.1).toDouble().coerceIn(0.8, 6.0)
        val speech = p.mode == BentCircuitMode.FORMANT_TOY_SPEECH
        val formantSvf = if (speech) ResonantSvf(p.formantHz.toDouble(), f1Q, renderRate) else null
        val formantSvf2 = if (speech) ResonantSvf((p.formantHz * 1.95).coerceIn(480.0, 6400.0), f2Q, renderRate) else null
        val formantSvf3 = if (speech) ResonantSvf((p.formantHz * 2.85).coerceIn(900.0, 8200.0), f3Q, renderRate) else null
        // ResonantSvf already normalizes bandpass center gain; avoid a second Q attenuation.
        val f1Weight = 1.15
        val f2Weight = .85
        val f3Weight = .45
        val toneSvf = ResonantSvf(p.cutoffHz * (.65 + .35 * velScale), p.resonanceQ.toDouble(), renderRate)
        var targetF1 = p.formantHz.toDouble()
        var targetF2 = (p.formantHz * 1.95).coerceIn(480.0, 6400.0)
        var smoothF1 = targetF1
        var smoothF2 = targetF2
        val formantAlpha = 1.0 - exp(-2.0 * PI * 90.0 / renderRate)
        var consonantEnv = 0.0
        val consonantDecay = exp(-1.0 / (0.012 * renderRate))

        // Variable clock-starve sample-and-hold, stepped LFSR and bass-preserving DC blocker
        var holdSample = 0.0
        var clockAccum = 1.0 // Capture sample 0 immediately on first tick
        val pitchSteps = p.pitchSteps.toIntArray()
        val initialPitchStep = if (p.mode == BentCircuitMode.BIT_CRUSH_ARP && p.bendIntensity > 0f && 0 !in pitchSteps) pitchSteps.first().toDouble() else 0.0
        var glitchTargetSemi = initialPitchStep
        var glitchSemi = initialPitchStep
        val glitchAlpha = if (p.glitchSlewMs == 0f) 1.0 else 1.0 - exp(-1.0 / (p.glitchSlewMs * .001 * renderRate))
        var glitchTimer = 0
        var arpStepIdx = -1
        var activeDuty = p.dutyCycle.toDouble()
        var smoothDuty = activeDuty
        val dutyAlpha = 1.0 - exp(-1.0 / (.001 * renderRate))
        var previousModSin = SynthAudioCommon.fastSinNorm(phaseB)
        var previousCapWidth = (p.dutyCycle + .32 * previousModSin * p.bendIntensity).coerceIn(.10, .90)
        val dutySteps = doubleArrayOf(.25, .5, 1.0, 1.0)
        var sputterGate = 1.0
        var smoothSputterGate = 1.0
        val sputterSlew = 1.0 - exp(-2.0 * PI * 420.0 / renderRate)
        var lfsr = (p.seed and 0x7FFF).coerceAtLeast(1)
        var lfsrSample = 1.0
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

                    // Capacitor / voltage droop pitch glitch & brownout sputter scheduler
                    if (glitchTimer <= 0) {
                        if (pitchRng.nextUnitDouble() < p.bendIntensity * (0.18 + p.bendIntensity * 0.65)) {
                            val semiJump = when (p.mode) {
                                BentCircuitMode.BIT_CRUSH_ARP -> pitchSteps[(pitchRng.nextUnitDouble() * pitchSteps.size).toInt().coerceAtMost(pitchSteps.lastIndex)].toDouble()
                                BentCircuitMode.CAPACITOR_SQUEAL -> pitchRng.nextSignedDouble() * 16.0 * p.bendIntensity
                                else -> pitchRng.nextSignedDouble() * (9.0 * p.bendIntensity)
                            }
                            glitchTargetSemi = semiJump
                            if (p.mode == BentCircuitMode.FORMANT_TOY_SPEECH) {
                                targetF1 = (p.formantHz * (0.65 + vowelRng.nextUnitDouble() * 0.9)).coerceIn(220.0, 4200.0)
                                targetF2 = (targetF1 * (1.65 + vowelRng.nextUnitDouble() * 0.75)).coerceIn(480.0, 6800.0)
                                consonantEnv = 0.55
                            }
                        } else if (p.mode != BentCircuitMode.BIT_CRUSH_ARP || p.bendIntensity == 0f) {
                            glitchTargetSemi = 0.0
                        }
                        if (p.mode == BentCircuitMode.BIT_CRUSH_ARP) {
                            arpStepIdx = (arpStepIdx + 1) and 3
                            activeDuty = (p.dutyCycle * dutySteps[arpStepIdx]).coerceIn(.10, .90)
                        } else {
                            activeDuty = p.dutyCycle.toDouble()
                        }
                        // Brownout contact-sputter drop when bendIntensity & sputter are high
                        sputterGate = if (p.sputter > 0f && sagProgress > 0.18 && sputterRng.nextUnitDouble() < (p.sputter * 0.28 * (0.3 + sagProgress))) {
                            0.12
                        } else {
                            1.0
                        }
                        glitchTimer = if (p.mode == BentCircuitMode.BIT_CRUSH_ARP) {
                            ((0.024 + (1.0 - p.bendIntensity) * 0.022) * renderRate).roundToInt().coerceAtLeast(128)
                        } else {
                            ((0.012 + (1.0 - p.bendIntensity) * 0.055) * renderRate).roundToInt().coerceAtLeast(64)
                        }
                    }
                    glitchTimer--
                    glitchSemi += glitchAlpha * (glitchTargetSemi - glitchSemi)
                    val previousDuty = smoothDuty
                    smoothDuty += dutyAlpha * (activeDuty - smoothDuty)
                    val dutyChange = smoothDuty - previousDuty
                    smoothSputterGate += sputterSlew * (sputterGate - smoothSputterGate)

                    if (p.mode == BentCircuitMode.FORMANT_TOY_SPEECH) {
                        smoothF1 += formantAlpha * (targetF1 - smoothF1)
                        smoothF2 += formantAlpha * (targetF2 - smoothF2)
                        if ((sampleIdx and 15) == 0) {
                            formantSvf!!.setCutoff(smoothF1)
                            formantSvf2!!.setCutoff(smoothF2)
                            formantSvf3!!.setCutoff((smoothF2 * 1.48).coerceIn(900.0, 8200.0))
                        }
                        consonantEnv *= consonantDecay
                    }

                    // Battery voltage sag slows down pitch & clock rate over the audible decay; CAPACITOR_SQUEAL adds RC sweep
                    val sagDepth = if (p.mode == BentCircuitMode.CLOCK_DROOP) 0.58 else 0.16
                    val sagMult = 1.0 - sagDepth * p.clockStarve * FxCurves.sag.at(sagProgress)
                    val capSweep = if (p.mode == BentCircuitMode.CAPACITOR_SQUEAL) {
                        FxPitchRatio.at(FxCurves.capacitor.at(sagProgress) * (16.8 * p.bendIntensity))
                    } else 1.0
                    val instHzA = (baseHz * FxPitchRatio.at(glitchSemi) * sagMult * capSweep).coerceIn(24.0, 14000.0)
                    val instHzB = if (needsSecondOscillator) (instHzA * (1.41 + p.bendIntensity * .95)).coerceIn(30.0, 16000.0) else 0.0
                    val dtA = instHzA / renderRate
                    val dtB = instHzB / renderRate
                    phaseA += dtA
                    phaseB += dtB
                    if (p.subMix > 0f) subPhase += dtA * 0.5
                    if (phaseA >= 1.0) phaseA -= floor(phaseA)
                    if (subPhase >= 1.0) subPhase -= floor(subPhase)
                    if (phaseB >= 1.0) {
                        phaseB -= floor(phaseB)
                        // Clock 15-bit stepped LFSR on B cycle
                        val bit = lfsr and 1
                        lfsr = (lfsr shr 1) xor (if (bit != 0) 0x4001 else 0)
                        lfsrSample = if (bit != 0) 1.0 else -1.0
                    }

                    val sqA = if (p.mode != BentCircuitMode.CAPACITOR_SQUEAL) fxPulse(phaseA, dtA, smoothDuty, dutyChange) else 0.0
                    val sqB = if (p.mode == BentCircuitMode.XOR_RING_GLITCH || p.mode == BentCircuitMode.CLOCK_DROOP) fxPulse(phaseB, dtB, .5) else 0.0
                    val modeOsc = when (p.mode) {
                        BentCircuitMode.XOR_RING_GLITCH -> {
                            val ring = sqA * sqB
                            // Restore bipolar pulse levels before the XOR-equivalent product; retain BLEP edges.
                            val xorComp = -(sqA + (2.0 * smoothDuty - 1.0)) * sqB * .85
                            (ring * (1.0 - 0.35 * p.bendIntensity) + xorComp * (0.35 * p.bendIntensity)) * 0.9
                        }
                        BentCircuitMode.STEPPED_NOISE_BURST -> {
                            val fine = noiseRng.nextSignedDouble() * 0.18
                            lfsrSample * (0.2 + 0.65 * sqA) + fine
                        }
                        BentCircuitMode.FORMANT_TOY_SPEECH -> {
                            val pulse = (2.0 * phaseA - 1.0) - SynthAudioCommon.polyBlep(phaseA, dtA)
                            val excite = pulse * .70 + sqA * .30 + noiseRng.nextSignedDouble() * consonantEnv * .45
                            val fSum = formantSvf!!.processBandPass(excite) * f1Weight +
                                formantSvf2!!.processBandPass(excite) * f2Weight +
                                formantSvf3!!.processBandPass(excite) * f3Weight
                            tanh(fSum * 0.72)
                        }
                        BentCircuitMode.CAPACITOR_SQUEAL -> {
                            // Continuous-phase FM/PM + 556 APC-style stepped pulse modulation (no discontinuous phase jumps)
                            val modSin = SynthAudioCommon.fastSinNorm(phaseB)
                            val apcPhase = (phaseA + modSin * (0.18 * p.bendIntensity)).let { it - floor(it) }
                            val modPw = (p.dutyCycle + .32 * modSin * p.bendIntensity).coerceIn(.10, .90)
                            val pmIncrement = dtA + (modSin - previousModSin) * (.18 * p.bendIntensity)
                            previousModSin = modSin
                            val capWidthChange = modPw - previousCapWidth
                            previousCapWidth = modPw
                            fxPulse(apcPhase, pmIncrement, modPw, capWidthChange) * .95
                        }
                        BentCircuitMode.BIT_CRUSH_ARP -> {
                            sqA
                        }
                        else -> {
                            sqA * (1.0 - p.bendIntensity * 0.55) + (sqA * sqB) * (p.bendIntensity * 0.55)
                        }
                    }
                    val sub = if (p.subMix == 0f) 0.0 else if (p.mode == BentCircuitMode.BIT_CRUSH_ARP) fxPulse(subPhase, dtA * .5, .5) else SynthAudioCommon.fastSinNorm(subPhase)
                    val rawOsc = (modeOsc * (1.0 - .22 * p.subMix) + sub * (.55 * p.subMix)) * smoothSputterGate

                    // Full internal-rate capture at zero starvation; reduction/quantization grow from zero.
                    val effClockHz = (renderRate * clockFactor * sagMult).coerceIn(640.0, renderRate.toDouble())
                    clockAccum += effClockHz / renderRate
                    if (clockAccum >= 1.0) {
                        clockAccum -= floor(clockAccum)
                        val levels = 4.0 + (1.0 - p.clockStarve) * 60.0
                        val quantized = floor(rawOsc * levels + .5) / levels
                        holdSample = rawOsc + (quantized - rawOsc) * p.clockStarve
                    }

                    dcHpState = dcHpAlpha * (dcHpState + holdSample - dcPrev)
                    dcPrev = holdSample
                    val sourceRemaining = sourceTicks - 1 - sampleIdx
                    val sourceRelease = if (sourceRemaining >= sourceFadeTicks) 1.0 else .5 * (1.0 - cos(PI * sourceRemaining / sourceFadeTicks))
                    toneSvf.process(dcHpState * ampEnv * sourceRelease)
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
        val rawScaleNotes = Sub808Synth.padNotes(musicalRoot, scale)
        val scaleNotes = listOf(rawScaleNotes.first()) + rawScaleNotes.drop(1).shuffled(random)
        val mainMode = when (targetGenre) {
            CircuitBentGenre.SPEAK_BENT -> BentCircuitMode.FORMANT_TOY_SPEECH
            CircuitBentGenre.CLOCK_STARVED_TOY -> BentCircuitMode.CLOCK_DROOP
            CircuitBentGenre.DATA_CORRUPTION -> BentCircuitMode.XOR_RING_GLITCH
            CircuitBentGenre.ATARI_PUNK_ZAP -> BentCircuitMode.CAPACITOR_SQUEAL
            CircuitBentGenre.GLITCH_TOY_PERC -> BentCircuitMode.STEPPED_NOISE_BURST
            else -> BentCircuitMode.BIT_CRUSH_ARP
        }

        fun vary(base: Float, pct: Float): Float =
            base * (1f + (random.nextFloat() * 2f - 1f) * pct)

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
        ) = CircuitBentPatch(
            mode = mode,
            carrierHz = fxCarrierInRegister(hz, 45f, 2200f),
            clockStarve = vary(starve, 0.16f),
            bendIntensity = vary(bend, 0.16f),
            formantHz = vary(formantHz, 0.16f),
            decayMs = vary(decayMs, 0.18f),
            cutoffHz = vary(cutoffHz, 0.14f),
            drive = random.nextDouble(0.22, 0.50).toFloat(),
            seed = nextSeed(),
            subMix = vary(subMix, 0.15f),
            dutyCycle = vary(dutyCycle, 0.15f),
            sputter = vary(sputter, 0.18f),
            pitchSteps = if (mode == BentCircuitMode.BIT_CRUSH_ARP) {
                val baseMidi = (69.0 + 12.0 * kotlin.math.log2(fxCarrierInRegister(hz, 45f, 2200f) / 440.0)).roundToInt()
                fxScaleSteps(baseMidi, musicalRoot, scale)
            } else listOf(0)
        ).validated()

        val pads = mutableListOf<KitPad>()
        // Pads 0..7: Scale-based carriers; deliberate circuit bends can move instantaneous pitch.
        for (i in 0..7) {
            val midi = scaleNotes[i]
            val hz = Sub808Synth.noteToHz(midi).toFloat()
            val patch = makeBent(
                mode = mainMode,
                hz = hz,
                starve = random.nextDouble(0.35, 0.82).toFloat(),
                bend = random.nextDouble(0.25, 0.78).toFloat(),
                decayMs = random.nextDouble(160.0, 340.0).toFloat(),
                formantHz = (hz * 3.5f).coerceIn(450f, 3200f)
            )
            pads.add(KitPad(i, "Bent ${Sub808Synth.noteName(midi)}", ShortArray(0), bentPatch = patch))
        }

        // Pads 8..15: Genre-Tailored Clock-Starved Zaps, Speak-Box & Glitch Percussion
        val extras = when (targetGenre) {
            CircuitBentGenre.SPEAK_BENT -> listOf(
                "Speak Vowel A" to makeBent(BentCircuitMode.FORMANT_TOY_SPEECH, 135f, 0.48f, 0.45f, 340f, 820f, 4400f),
                "Speak Vowel E" to makeBent(BentCircuitMode.FORMANT_TOY_SPEECH, 165f, 0.52f, 0.58f, 290f, 1540f, 5200f),
                "Speak Glitch" to makeBent(BentCircuitMode.FORMANT_TOY_SPEECH, 210f, 0.74f, 0.85f, 240f, 1180f, 5800f),
                "Clock Kick" to makeBent(BentCircuitMode.CLOCK_DROOP, 72f, 0.65f, 0.35f, 190f, 600f, 2400f),
                "Toy Noise" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, 480f, 0.78f, 0.75f, 110f, 2400f, 9400f),
                "XOR Snare" to makeBent(BentCircuitMode.XOR_RING_GLITCH, 210f, 0.72f, 0.85f, 165f, 1600f, 8200f),
                "Robot Chime" to makeBent(BentCircuitMode.BIT_CRUSH_ARP, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 0.45f, 0.68f, 360f, 1450f, 6400f),
                "Battery Die" to makeBent(BentCircuitMode.CLOCK_DROOP, 290f, 0.92f, 0.80f, 450f, 950f, 3600f)
            )
            CircuitBentGenre.ATARI_PUNK_ZAP -> listOf(
                "Atari Kick" to makeBent(BentCircuitMode.CLOCK_DROOP, 68f, 0.58f, 0.45f, 180f, 550f, 2600f),
                "Punk Snare" to makeBent(BentCircuitMode.XOR_RING_GLITCH, 240f, 0.68f, 0.90f, 155f, 1800f, 8600f),
                "Cap Zap 1" to makeBent(BentCircuitMode.CAPACITOR_SQUEAL, 540f, 0.42f, 0.94f, 220f, 1600f, 7800f),
                "Cap Zap 2" to makeBent(BentCircuitMode.CAPACITOR_SQUEAL, 780f, 0.50f, 0.96f, 270f, 2100f, 8800f),
                "Toy Noise" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, 520f, 0.72f, 0.82f, 120f, 2400f, 9400f),
                "Bit Arp Hit" to makeBent(BentCircuitMode.BIT_CRUSH_ARP, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 0.48f, 0.75f, 350f, 1450f, 6400f),
                "Modem Burst" to makeBent(BentCircuitMode.XOR_RING_GLITCH, 840f, 0.84f, 0.92f, 210f, 2100f, 9800f),
                "Battery Die" to makeBent(BentCircuitMode.CLOCK_DROOP, 310f, 0.90f, 0.80f, 420f, 950f, 3600f)
            )
            CircuitBentGenre.DATA_CORRUPTION -> listOf(
                "Data Kick" to makeBent(BentCircuitMode.CLOCK_DROOP, 66f, 0.72f, 0.55f, 180f, 520f, 2600f),
                "XOR Snare" to makeBent(BentCircuitMode.XOR_RING_GLITCH, 210f, 0.78f, 0.92f, 165f, 1600f, 8400f),
                "Parity Burst" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, 640f, 0.84f, 0.88f, 115f, 2400f, 9600f),
                "CRC Glitch" to makeBent(BentCircuitMode.XOR_RING_GLITCH, 430f, 0.88f, 0.95f, 190f, 1950f, 9200f),
                "Bit Crash" to makeBent(BentCircuitMode.BIT_CRUSH_ARP, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 0.76f, 0.86f, 310f, 1450f, 6800f),
                "Modem Spike" to makeBent(BentCircuitMode.CAPACITOR_SQUEAL, 920f, 0.65f, 0.94f, 200f, 2200f, 8800f),
                "Corrupt Vox" to makeBent(BentCircuitMode.FORMANT_TOY_SPEECH, 175f, 0.80f, 0.82f, 260f, 1320f, 5600f),
                "Bus Short" to makeBent(BentCircuitMode.CLOCK_DROOP, 340f, 0.94f, 0.90f, 380f, 950f, 3800f)
            )
            CircuitBentGenre.GLITCH_TOY_PERC -> listOf(
                "Toy Kick" to makeBent(BentCircuitMode.CLOCK_DROOP, 76f, 0.56f, 0.40f, 160f, 620f, 2400f),
                "Toy Snare" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, 310f, 0.68f, 0.72f, 145f, 1800f, 8200f),
                "Toy Hat Cls" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, 980f, 0.74f, 0.65f, 65f, 3200f, 11200f),
                "Toy Hat Opn" to makeBent(BentCircuitMode.XOR_RING_GLITCH, 760f, 0.70f, 0.78f, 220f, 2900f, 10800f),
                "Toy Tom" to makeBent(BentCircuitMode.CLOCK_DROOP, 145f, 0.54f, 0.48f, 190f, 820f, 3600f),
                "Bent Clap" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, 440f, 0.76f, 0.85f, 155f, 2100f, 8800f),
                "Toy Bell" to makeBent(BentCircuitMode.XOR_RING_GLITCH, 590f, 0.48f, 0.66f, 280f, 2400f, 9400f),
                "Battery Die" to makeBent(BentCircuitMode.CLOCK_DROOP, 290f, 0.92f, 0.80f, 420f, 950f, 3600f)
            )
            CircuitBentGenre.LOFI_MODEM_CHAOS -> listOf(
                "Modem Handshake" to makeBent(BentCircuitMode.XOR_RING_GLITCH, 980f, 0.82f, 0.94f, 240f, 2200f, 10200f),
                "FSK Carrier" to makeBent(BentCircuitMode.BIT_CRUSH_ARP, Sub808Synth.noteToHz(scaleNotes[0] + 12).toFloat(), 0.74f, 0.88f, 290f, 1850f, 8600f),
                "Baudot Burst" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, 720f, 0.86f, 0.84f, 130f, 2600f, 9800f),
                "Dial-Up Squeal" to makeBent(BentCircuitMode.CAPACITOR_SQUEAL, 1140f, 0.58f, 0.96f, 260f, 2400f, 9400f),
                "Modem Kick" to makeBent(BentCircuitMode.CLOCK_DROOP, 64f, 0.72f, 0.42f, 185f, 520f, 2400f),
                "Data Snare" to makeBent(BentCircuitMode.XOR_RING_GLITCH, 235f, 0.78f, 0.90f, 155f, 1750f, 8400f),
                "Fax Chirp" to makeBent(BentCircuitMode.FORMANT_TOY_SPEECH, 310f, 0.70f, 0.86f, 210f, 1650f, 7200f),
                "Line Drop" to makeBent(BentCircuitMode.CLOCK_DROOP, 380f, 0.94f, 0.88f, 410f, 1100f, 4200f)
            )
            else -> listOf(
                "Clock Kick" to makeBent(BentCircuitMode.CLOCK_DROOP, 72f, 0.65f, 0.35f, 190f, 600f, 2400f),
                "XOR Snare" to makeBent(BentCircuitMode.XOR_RING_GLITCH, 210f, 0.72f, 0.85f, 165f, 1600f, 8200f),
                "Toy Noise" to makeBent(BentCircuitMode.STEPPED_NOISE_BURST, 480f, 0.78f, 0.75f, 110f, 2400f, 9400f),
                "Speak Vowel" to makeBent(BentCircuitMode.FORMANT_TOY_SPEECH, 145f, 0.58f, 0.55f, 320f, 1280f, 4800f),
                "Cap Squeal" to makeBent(BentCircuitMode.CAPACITOR_SQUEAL, 620f, 0.45f, 0.92f, 260f, 1800f, 7600f),
                "Modem Burst" to makeBent(BentCircuitMode.XOR_RING_GLITCH, 840f, 0.86f, 0.94f, 210f, 2100f, 9800f),
                "Bit Arp Hit" to makeBent(BentCircuitMode.BIT_CRUSH_ARP, Sub808Synth.noteToHz(scaleNotes[0]).toFloat(), 0.52f, 0.70f, 380f, 1450f, 6400f),
                "Battery Die" to makeBent(BentCircuitMode.CLOCK_DROOP, 310f, 0.92f, 0.80f, 450f, 950f, 3600f)
            )
        }
        extras.forEachIndexed { idx, (label, patch) ->
            pads.add(KitPad(8 + idx, label, ShortArray(0), bentPatch = patch))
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
