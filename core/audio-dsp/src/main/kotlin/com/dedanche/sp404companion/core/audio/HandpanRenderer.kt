package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Independent physical-modeling Handpan / Steelpan (`HNP`) voice:
 * tuned harmonic dome tone-fields (`1.000 : 2.000 : 3.000` with subtle shoulder modes),
 * coupled Helmholtz `Gu` air cavity resonator (`95..135 Hz`),
 * soft finger/palm contact with Hertzian compression, and subtle dome tension pitch glide.
 */
object HandpanRenderer {
    fun patch(
        style: MalletGenre,
        hz: Float,
        seed: Int,
        registerDecay: Float,
        regNorm: Float = 0.5f,
        hardnessOffset: Float = 0f,
        decayScale: Float = 1f,
        articulation: MalletArticulation = MalletArticulation.SINGLE
    ): MalletBarPatch {
        // [decayMs, hardness, resonatorMix, toneHz, woodDamping, resonatorQ, drive]
        val v = when (style) {
            MalletGenre.HNP_CELTIC -> floatArrayOf(2200f, 0.34f, 0.58f, 9200f, 0.18f, 5.4f, 0.04f)
            MalletGenre.HNP_DEEP -> floatArrayOf(2600f, 0.24f, 0.72f, 5600f, 0.26f, 6.2f, 0.06f)
            MalletGenre.HNP_MUTED -> floatArrayOf(920f, 0.42f, 0.40f, 6400f, 0.44f, 3.8f, 0.07f)
            MalletGenre.HNP_AMBIENT -> floatArrayOf(3100f, 0.20f, 0.68f, 8400f, 0.14f, 6.0f, 0.04f)
            else -> floatArrayOf(1950f, 0.30f, 0.62f, 7800f, 0.22f, 5.6f, 0.05f) // HNP_KURD
        }
        val effectiveArt = if (style == MalletGenre.HNP_MUTED && articulation == MalletArticulation.SINGLE) {
            MalletArticulation.MUTE
        } else articulation
        return MalletBarPatch(
            instrument = MalletInstrument.HANDPAN,
            fundamentalHz = hz,
            decayMs = v[0] * registerDecay * decayScale,
            malletHardness = v[1] + regNorm * 0.06f + hardnessOffset,
            resonatorMix = (v[2] - regNorm * 0.08f).coerceAtLeast(0.14f),
            resonatorQ = (v[5] - regNorm * 0.6f).coerceAtLeast(2.0f),
            resonatorDetune = 1.0f,
            buzzAmount = 0f,
            buzzThreshold = 0.16f,
            toneHz = v[3] + regNorm * 1600f,
            woodDamping = v[4],
            strikePosition = 0.34f - regNorm * 0.05f,
            drive = v[6],
            driveCharacter = DriveCharacter.TAPE_WARMTH,
            articulation = effectiveArt,
            seed = seed,
            vintageMode = VintageMode.CLEAN_16BIT
        ).validated()
    }

    // Harmonic handpan tone-field eigenmodes: f0, octave (2f0), compound fifth (3f0), shoulder partials.
    private val domeRatios = doubleArrayOf(1.000, 2.000, 3.000, 4.02, 5.15)

    fun domeModes(p: MalletBarPatch, effHardness: Double): List<ModalIdiophoneCore.Mode> {
        val dead = p.articulation == MalletArticulation.DEAD_STROKE
        val t60 = (p.decayMs / 1000.0) * (if (dead) 0.22 else 1.0)
        val regNorm = (ln(p.fundamentalHz / 146.83) / ln(2.0)).coerceIn(0.0, 2.5)
        // Low central Ding (<= 210 Hz) boosts warm octave & Gu coupling; upper fields favor crisp 3f0 fifth.
        val dingBlend = ((210.0 - p.fundamentalHz) / 90.0).coerceIn(0.0, 1.0)
        val rng = Random(p.seed xor 0x484E5001)
        val contactSec = (0.00038 + 0.00125 * (1.0 - effHardness)) * (1.0 - 0.14 * regNorm).coerceIn(0.62, 1.0)
        val out = ArrayList<ModalIdiophoneCore.Mode>(domeRatios.size + 1)

        domeRatios.forEachIndexed { i, r ->
            val detune = when (i) {
                0 -> 1.0
                1, 2 -> 1.0 + rng.nextDouble(-0.0018, 0.0018)
                else -> 1.0 + rng.nextDouble(-0.012, 0.012)
            }
            val f = p.fundamentalHz * r * detune
            val spatial = if (i == 0) 1.0 else (0.38 + 0.62 * abs(sin(PI * p.strikePosition * (i + 1))))
            val baseWeight = when (i) {
                0 -> 0.72
                1 -> 0.34 * (0.45 + 0.75 * effHardness) * (1.0 + 0.18 * dingBlend)
                2 -> 0.24 * (0.36 + 0.85 * effHardness) * (1.0 + 0.15 * (1.0 - dingBlend))
                3 -> 0.075 * (0.20 + 0.95 * effHardness)
                else -> 0.042 * (0.16 + 0.95 * effHardness)
            } * spatial
            val fc = f * contactSec
            val handRolloff = if (i == 0) 1.0 else exp(-0.14 * fc * fc).coerceIn(0.02, 1.0)
            val nyq = ((20500.0 - f) / 2800.0).coerceIn(0.0, 1.0)
            val modeT60 = when (i) {
                0 -> t60.coerceAtLeast(0.040)
                1 -> (t60 * (0.76 - 0.18 * p.woodDamping)).coerceAtLeast(0.020)
                2 -> (t60 * (0.58 - 0.20 * p.woodDamping)).coerceAtLeast(0.014)
                else -> (t60 / (1.0 + i.toDouble().pow(1.75) * (1.35 + p.woodDamping * 2.2))).coerceAtLeast(0.006)
            }
            out.add(ModalIdiophoneCore.Mode(f, modeT60, baseWeight * handRolloff * nyq))
        }

        // Subtle sympathetic shell halo between neighboring tone fields.
        if (!dead && p.decayMs >= 420f) {
            val haloAmt = ((p.decayMs - 420f) / 2600f).coerceIn(0.05f, 0.22f) * p.resonatorMix
            out.add(ModalIdiophoneCore.Mode(p.fundamentalHz * 1.0012, (t60 * 0.86).coerceAtLeast(0.06), 0.14 * haloAmt))
        }
        return out
    }

    fun guCavityModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> {
        val rng = Random(p.cabinetSeed xor 0x6A09E667)
        val dingBlend = ((210.0 - p.fundamentalHz) / 90.0).coerceIn(0.0, 1.0)
        val guHz = (108.0 + rng.nextDouble(-12.0, 14.0)) * p.resonatorDetune.toDouble()
        val shellHz = 310.0 + rng.nextDouble(-24.0, 24.0)
        val guT60 = (p.resonatorQ / (PI * guHz) * ln(1000.0)).coerceIn(0.08, 0.62)
        return listOf(
            ModalIdiophoneCore.Mode(guHz.coerceIn(85.0, 165.0), guT60, 0.42 * p.resonatorMix * (1.0 + 0.35 * dingBlend)),
            ModalIdiophoneCore.Mode(shellHz, 0.055, 0.12 * p.resonatorMix)
        )
    }

    fun handContactModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> {
        val rng = Random(p.seed xor 0xBB67AE85.toInt())
        val palmThumpHz = 210.0 + rng.nextDouble(-22.0, 22.0)
        val fingerSlapHz = 1850.0 + rng.nextDouble(-190.0, 190.0)
        val rimTakHz = 3350.0 + rng.nextDouble(-240.0, 240.0)
        val edgeAmt = ((0.28f - p.strikePosition) / 0.20f).coerceIn(0f, 1f)
        val hardAmt = ((p.malletHardness - 0.55f) / 0.45f).coerceIn(0f, 1f)
        val takGain = 0.004 + 0.052 * maxOf(edgeAmt, hardAmt * 0.85f)
        return listOf(
            ModalIdiophoneCore.Mode(palmThumpHz, 0.018, 0.068 + 0.032 * (1.0 - p.malletHardness)),
            ModalIdiophoneCore.Mode(fingerSlapHz, 0.0055, 0.012 + 0.028 * p.malletHardness),
            ModalIdiophoneCore.Mode(rimTakHz, 0.0042, takGain)
        )
    }

    fun render(p: MalletBarPatch, velocity: Int, rate: Int, checked: () -> Unit): ShortArray {
        val sr = rate * 2
        val vel = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * vel.pow(1.20)
        val hard = (p.malletHardness * (0.40 + 0.60 * vel)).coerceIn(0.05, 1.0)
        val regNorm = (ln(p.fundamentalHz / 146.83) / ln(2.0)).coerceIn(0.0, 2.5)
        val dead = p.articulation == MalletArticulation.DEAD_STROKE
        val t60 = (p.decayMs / 1000.0 * if (dead) 0.22 else 1.0).coerceAtLeast(0.040)

        val domes = domeModes(p, hard)
        val cavities = guCavityModes(p)
        val fundMode = domes.first()
        val guMode = cavities.first()
        val coupled = if (p.resonatorMix > 0f) CoupledMalletModes(
            sr, fundMode.hz, fundMode.t60, guMode.hz, guMode.t60,
            minOf(fundMode.hz, guMode.hz) * (0.004 + 0.016 * p.resonatorMix)
        ) else null

        val bank = ModalIdiophoneCore(sr, p.withNeighbors(if (coupled == null) domes else domes.drop(1)))
        val cavity = ModalIdiophoneCore(sr, if (coupled == null) cavities else cavities.drop(1))
        val hand = ModalIdiophoneCore(sr, handContactModes(p))
        val glide = ImpactPitchGlide(sr, fundMode.hz, 6.0 * hard * vel * vel, 0.032, 0.14 * hard * vel)

        val bloomSamples = (((0.009 - 0.0025 * regNorm).coerceIn(0.0024, 0.009)) * sr).coerceAtLeast(1.0)
        val duration = ((0.00028 + 0.00105 * (1.0 - hard)) * (1.0 - 0.14 * regNorm)).coerceIn(0.00020, 0.0022)
        val force = malletHertzianContact(duration, sr, vel)
        val contact = force.size
        val pulses = p.contacts(force, hard, if (p.articulation == MalletArticulation.ROLL) 4 else 1)

        val roll = p.articulation == MalletArticulation.ROLL
        val rollStepSec = (0.058 - 0.004 * regNorm).coerceIn(0.044, 0.062)
        val rollStarts = p.rollTicks(rollStepSec, sr)
        val noisePulses = Array(pulses.size) { VibraphoneRenderer.malletNoise(p.seed, it, contact, sr) }
        p.prepareActions(pulses, noisePulses, hard)
        val release = MalletRelease(p, sr)
        val lastStrikeSec = if (roll) rollStarts[3].toDouble() / sr else 0.0

        val tail = PercussionRenderTail(rate, t60 / ln(1000.0), lastStrikeSec, 6.0)
        val frames = MalletBarSynth.frameBudget(rate, tail.maxFrames)
        FloatRenderCapture.hintCapacity(frames)
        val out = if (FloatRenderCapture.nativeOnly()) ShortArray(0) else OfflineFloatAdmission.shorts(frames)
        val post = PostChainProcessor(p.drive.toDouble(), p.driveCharacter, p.vintageMode, p.filter, rate, 2).apply {
            outputHeadroom = 0.80
            limitOutputPeak = true
        }
        val registerGain = 10.0.pow(regNorm * (0.40 + 1.10 * (1.0 - vel)) / 20.0)
        val tone = ResonantSvf(p.toneHz.toDouble(), p.resonance.toDouble(), sr)

        glide.trigger(if (roll) 0.56 else 1.0)
        var used = frames
        var strikeIdx = 0
        for (i in 0 until frames * 2) {
            RenderCancellation.checkpoint(i)
            if (i and 1023 == 0) checked()
            if (roll && strikeIdx < 3 && i >= rollStarts[strikeIdx + 1]) {
                strikeIdx++
                glide.trigger(0.65 + 0.12 * strikeIdx)
            }
            val k = i - rollStarts[strikeIdx]
            val excitation = if (k in 0 until contact) pulses[strikeIdx][k] else 0.0
            val actionPulse = release.action(noisePulses[strikeIdx], k)

            val bloom = if (i < bloomSamples) 0.5 * (1.0 - cos(PI * (i / bloomSamples))) else 1.0
            coupled?.step(excitation)
            val domeOut = (bank.step(excitation) + (coupled?.bar ?: 0.0) * fundMode.gain) * bloom
            val guOut = (cavity.step(excitation) + (coupled?.tube ?: 0.0) * guMode.gain * 2.1) * bloom
            val handOut = hand.step(actionPulse) * (if (dead) 1.32 else 1.0)
            val raw = (domeOut + guOut + handOut + glide.step()) * 1.25

            val frame = i / 2
            if (post.step(i, tone.process(raw), tail.fade(frame) * p.level * velGain * registerGain)) {
                if (out.isNotEmpty()) out[frame] = (post.outputSample * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                if (tail.shouldStopMagnitude(frame, abs(post.outputSample) * 32767.0)) { used = frame + 1; break }
            }
        }
        checked()
        return if (FloatRenderCapture.nativeOnly()) {
            FloatRenderCapture.finishNative(used, exactLength = true, fadeEnd = !MalletBarSynth.prefixOnly())
            ShortArray(0)
        } else {
            val result = if (used == out.size) out else OfflineFloatAdmission.shorts(used).also { out.copyInto(it, endIndex = used) }
            val fade = minOf(rate / 200, used / 4)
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
}
