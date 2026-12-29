package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

internal fun MalletBarPatch.strikeColor(): MalletBarPatch = when (articulation) {
    MalletArticulation.SOFT -> copy(
        malletHardness = malletHardness * .48f, toneHz = toneHz * .69f,
        strikePosition = .5f * strikePosition + .24f
    ).validated()
    MalletArticulation.HARD -> copy(
        malletHardness = .52f + .48f * malletHardness, toneHz = toneHz * 1.28f,
        strikePosition = strikePosition * .82f
    ).validated()
    MalletArticulation.MUTE -> copy(
        decayMs = decayMs * .42f, resonatorMix = resonatorMix * .38f,
        buzzAmount = buzzAmount * .45f, woodDamping = .54f + .4f * woodDamping,
        toneHz = toneHz * .8f
    ).validated()
    else -> this
}

// Reuse alternating hands for the tremolo (except when a running Vibraphone motor requires continuous phase).
internal fun renderMalletPhrase(
    p: MalletBarPatch, rate: Int, checked: () -> Unit, hit: (MalletBarPatch, Double) -> ShortArray
): ShortArray {
    val tremolo = p.articulation == MalletArticulation.TREMOLO
    val gliss = p.articulation == MalletArticulation.GLISS
    val times = when {
        tremolo -> intArrayOf(0, 76, 148, 221, 291, 358, 426, 496, 570, 648, 730, 816)
        gliss -> intArrayOf(0, 64, 122, 176, 226)
        else -> intArrayOf(0, 26)
    }
    val start = IntArray(times.size) { times[it] * rate / 1000 }
    val limit = MalletBarSynth.frameBudget(rate, Int.MAX_VALUE)
    val motorActive = p.instrument == MalletInstrument.VIBRAPHONE && p.motorHz > 0f
    val strikes = arrayOfNulls<FloatArray>(if (tremolo && !motorActive) 3 else times.size)
    var length = 0
    for (i in start.indices) {
        if (start[i] >= limit) break
        checked()
        val key = if (tremolo && !motorActive) (if (i == start.lastIndex) 2 else i % 2) else i
        val motorPhaseOffset = if (motorActive) (start[i].toDouble() / rate) * p.motorHz else 0.0
        val samples = strikes[key] ?: run {
            val ratio = if (gliss && i > 0) 2f.pow(p.glissSteps[i - 1] / 12f) else 1f
            val grace = !gliss && !tremolo && i == 0
            val bar = p.copy(
                articulation = MalletArticulation.SINGLE,
                fundamentalHz = p.fundamentalHz * ratio,
                lowerBarHz = p.lowerBarHz * ratio, upperBarHz = p.upperBarHz * ratio,
                seed = p.seed xor ((if (tremolo) i % 2 else i) * 7919), bodySeed = p.cabinetSeed,
                strikePosition = p.strikePosition + if (key % 2 == 1) .027f else -.019f,
                malletHardness = p.malletHardness * if (grace) .65f else if (key % 2 == 0) .94f else 1f,
                decayMs = if (i == start.lastIndex) p.decayMs else minOf(p.decayMs, 380f / p.decayFactor)
            ).validated()
            FloatRenderCapture.direct { hit(bar, motorPhaseOffset) }.also { strikes[key] = it }
        }
        length = maxOf(length, minOf(limit, start[i] + samples.size))
    }
    val mix = OfflineFloatAdmission.floats(length)
    for (i in start.indices) {
        if (start[i] >= length) break
        val key = if (tremolo && !motorActive) (if (i == start.lastIndex) 2 else i % 2) else i
        val samples = checkNotNull(strikes[key])
        val gain = when {
            tremolo -> (.76f - .035f * abs(i - 6)) * if (i % 2 == 0) 1f else .91f
            gliss -> .62f + .04f * i
            else -> if (i == 0) .36f else .88f
        }
        for (j in 0 until minOf(samples.size, length - start[i])) {
            if ((j and 1023) == 0) checked()
            mix[start[i] + j] += samples[j] * gain
        }
    }
    FloatRenderCapture.hintCapacity(length)
    for (i in mix.indices) {
        if ((i and 1023) == 0) checked()
        val x = mix[i].toDouble()
        val value = if (abs(x) <= .8) x else kotlin.math.sign(x) * (.8 + .2 * tanh((abs(x) - .8) * 5))
        FloatRenderCapture.record(value)
    }
    FloatRenderCapture.finishNative(length, exactLength = true, fadeEnd = false)
    return ShortArray(0)
}

/** Bowed sustain articulation for Vibraphone, Marimba, Handpan and other [MLT] voices. */
internal fun renderBowedMallet(
    p: MalletBarPatch, velocity: Int, rate: Int, checked: () -> Unit
): ShortArray {
    val sr = rate * 2
    val dt = 1.0 / sr
    val vel = velocity.coerceIn(1, 127) / 127.0
    val velGain = 0.28 + 0.72 * vel.pow(1.18)
    val hard = (p.malletHardness * (0.45 + 0.55 * vel)).coerceIn(0.05, 1.0)
    val f0 = p.fundamentalHz.toDouble()
    val partialRatio = when (p.instrument) {
        MalletInstrument.HANDPAN -> 2.0
        MalletInstrument.XYLOPHONE -> 3.0
        MalletInstrument.CELESTA -> 2.756
        MalletInstrument.KALIMBA -> 6.08
        MalletInstrument.MUSIC_BOX -> 6.18
        else -> 4.0
    }
    val modeT60 = (p.decayT60Ms / 1000.0).coerceIn(0.35, 3.2)
    val modes = buildList {
        add(ModalIdiophoneCore.Mode(f0, modeT60, 0.72))
        add(ModalIdiophoneCore.Mode(f0 * 1.0012, modeT60 * 0.90, 0.14 * (0.35 + 0.65 * p.resonatorMix)))
        if (f0 * partialRatio < sr * 0.40) {
            add(ModalIdiophoneCore.Mode(f0 * partialRatio, modeT60 * 0.42, 0.11 * (0.25 + 0.75 * hard)))
        }
        when (p.instrument) {
            MalletInstrument.HANDPAN -> add(ModalIdiophoneCore.Mode(110.0 * p.resonatorDetune, 0.28, 0.14 * p.resonatorMix))
            MalletInstrument.VIBRAPHONE, MalletInstrument.MARIMBA -> add(ModalIdiophoneCore.Mode(f0 * p.resonatorDetune, 0.22, 0.16 * p.resonatorMix))
            MalletInstrument.CELESTA -> add(ModalIdiophoneCore.Mode(220.0, 0.14, 0.08 * p.resonatorMix))
            else -> {}
        }
    }
    val bank = ModalIdiophoneCore(sr, modes)
    val rosinBpf = ResonantSvf(f0.coerceIn(80.0, 5000.0), 7.5, sr)
    val airBpf = ResonantSvf((f0 * 2.5).coerceIn(280.0, 8000.0), 3.2, sr)
    val tone = ResonantSvf((p.toneHz * 0.78f).toDouble().coerceIn(800.0, 14000.0), p.resonance.toDouble(), sr)
    val rng = Random(p.seed xor 0xB01ED5)

    val attackSec = (0.14 + 0.18 * (1.0 - hard)).coerceIn(0.12, 0.35)
    val holdSec = (p.decayT60Ms * 0.00045).coerceIn(0.38, 1.40)
    val bowEndSec = attackSec + holdSec
    val totalSec = bowEndSec + (modeT60 * 0.72).coerceIn(0.45, 2.20)
    val totalFrames = (totalSec * rate).roundToInt().coerceAtLeast(rate / 4)
    val frames = MalletBarSynth.frameBudget(rate, totalFrames)
    FloatRenderCapture.hintCapacity(frames)
    val out = if (FloatRenderCapture.nativeOnly()) ShortArray(0) else OfflineFloatAdmission.shorts(frames)
    val post = PostChainProcessor(p.drive.toDouble(), p.driveCharacter, p.vintageMode, p.filter, rate, 2).apply {
        outputHeadroom = 0.60
        limitOutputPeak = true
    }

    val lfoHz = 0.92 + (p.seed and 63) / 110.0
    var lfoPhase = 0.0
    val motorInc = if (p.instrument == MalletInstrument.VIBRAPHONE) p.motorHz.toDouble() / sr else 0.0
    val motorDepth = if (p.instrument == MalletInstrument.VIBRAPHONE) p.motorDepth.toDouble() else 0.0
    val motorStepRad = 2.0 * PI * motorInc
    val motorCos = cos(motorStepRad)
    val motorSin = sin(motorStepRad)
    var motorX = 1.0
    var motorY = 0.0
    val noiseScale = kotlin.math.sqrt(sr / 96000.0)
    val tail = PercussionRenderTail(rate, modeT60 / ln(1000.0), bowEndSec, totalSec)

    var used = frames
    var prevModal = 0.0
    for (i in 0 until frames * 2) {
        RenderCancellation.checkpoint(i)
        if ((i and 1023) == 0) checked()
        val t = i * dt
        val bowEnv = when {
            t < attackSec -> {
                val u = t / attackSec
                0.5 * (1.0 - cos(PI * u))
            }
            t < bowEndSec -> 1.0
            else -> exp(-(t - bowEndSec) / 0.14)
        }
        lfoPhase += 2.0 * PI * lfoHz * dt
        if (lfoPhase >= 2.0 * PI) lfoPhase -= 2.0 * PI
        val breath = 0.88 + 0.12 * sin(lfoPhase)
        val white = rng.nextDouble(-1.0, 1.0) * noiseScale
        val rosin = rosinBpf.processBandPass(white) * 0.24
        val airNoise = airBpf.processBandPass(white)
        // Stick-slip feedback locks bow excitation cleanly onto the bar fundamental.
        val stickSlip = FastDspMath.fastTanh((rosin + prevModal * 0.42) * (1.8 + 1.4 * bowEnv)) * 0.14
        val slipDrive = (rosin * 0.65 + stickSlip + airNoise * 0.022) * bowEnv * breath
        val modal = bank.step(slipDrive) + airNoise * 0.010 * bowEnv * (0.35 + 0.65 * hard)
        prevModal = modal.coerceIn(-1.5, 1.5)
        val raw = if (motorDepth > 0.0) {
            val nextX = motorX * motorCos - motorY * motorSin
            motorY = motorX * motorSin + motorY * motorCos
            motorX = nextX
            val paddle = 0.5 * (1.0 - motorX)
            modal * (1.0 - motorDepth * 0.42 * paddle)
        } else modal

        val frame = i / 2
        if (post.step(i, tone.process(raw), tail.fade(frame) * p.level * velGain)) {
            if (out.isNotEmpty()) out[frame] = (post.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            if (t > bowEndSec + 0.05 && tail.shouldStopMagnitude(frame, abs(post.outputSample) * 32767.0)) {
                used = frame + 1
                break
            }
        }
    }
    checked()
    return if (FloatRenderCapture.nativeOnly()) {
        FloatRenderCapture.finishNative(used, exactLength = true, fadeEnd = !MalletBarSynth.prefixOnly())
        ShortArray(0)
    } else {
        val result = if (used == out.size) out else OfflineFloatAdmission.shorts(used).also { out.copyInto(it, endIndex = used) }
        val fade = minOf(rate / 100, used / 4)
        for (i in 0 until fade) {
            val idx = used - 1 - i
            result[idx] = (result[idx] * (i.toDouble() / fade)).roundToInt().toShort()
        }
        result[0] = 0
        result[result.lastIndex] = 0
        FloatRenderCapture.finalizeWithTrim(used, trimmed = true)
        result
    }
}
