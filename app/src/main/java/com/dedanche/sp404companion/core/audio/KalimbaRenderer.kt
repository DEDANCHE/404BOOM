package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/**
 * Independent physical-modeling Kalimba / Mbira (`KAL`) voice:
 * clamped-free cantilever steel tines (`1 : ~6.08 : ~16.85 : ~33.2`),
 * asymmetric thumb-release pluck excitation, wooden soundbox Helmholtz/plate resonances,
 * sympathetic tine halo, and optional Mbira bottle-cap / shell buzz.
 */
internal object KalimbaRenderer {
    fun patch(
        style: MalletGenre,
        hz: Float,
        seed: Int,
        registerDecay: Float,
        regNorm: Float = 0.5f,
        hardnessOffset: Float = 0f,
        decayScale: Float = 1f,
        buzzOffset: Float = 0f,
        articulation: MalletArticulation = MalletArticulation.SINGLE
    ): MalletBarPatch {
        // [decayMs, hardness, resonatorMix, toneHz, woodDamping, resonatorQ, buzzAmount, buzzThreshold]
        val v = when (style) {
            MalletGenre.KAL_WARM -> floatArrayOf(1350f, 0.24f, 0.52f, 6800f, 0.44f, 4.4f, 0f, 0.16f)
            MalletGenre.KAL_BRIGHT -> floatArrayOf(1400f, 0.82f, 0.36f, 15200f, 0.18f, 3.6f, 0f, 0.16f)
            MalletGenre.KAL_DEEP -> floatArrayOf(2100f, 0.36f, 0.64f, 5800f, 0.34f, 5.4f, 0f, 0.16f)
            MalletGenre.KAL_MBIRA -> floatArrayOf(1550f, 0.64f, 0.48f, 11200f, 0.24f, 4.0f, 0.72f, 0.09f)
            else -> floatArrayOf(1250f, 0.52f, 0.46f, 10800f, 0.28f, 4.2f, 0f, 0.16f) // KAL_CLASSIC
        }
        val buzz = if (v[6] > 0.01f) (v[6] - regNorm * 0.14f + buzzOffset).coerceIn(0.20f, 0.95f) else 0f
        return MalletBarPatch(
            instrument = MalletInstrument.KALIMBA,
            fundamentalHz = hz,
            decayMs = v[0] * registerDecay * decayScale,
            malletHardness = v[1] + regNorm * 0.08f + hardnessOffset,
            resonatorMix = (v[2] - regNorm * 0.10f).coerceAtLeast(0.08f),
            resonatorQ = (v[5] - regNorm * 0.7f).coerceAtLeast(1.8f),
            buzzAmount = buzz,
            buzzThreshold = v[7],
            toneHz = v[3] + regNorm * 2000f,
            woodDamping = v[4],
            strikePosition = 0.22f + regNorm * 0.06f,
            drive = if (style == MalletGenre.KAL_MBIRA) 0.11f else 0.05f,
            driveCharacter = if (style == MalletGenre.KAL_MBIRA) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
            articulation = articulation,
            seed = seed,
            vintageMode = VintageMode.CLEAN_16BIT
        ).validated()
    }

    // Clamped-free cantilever tine ratios calibrated from VCSL Kenya/Tanzania Kalimba & Zimbabwe Mbira
    private val tineRatios = doubleArrayOf(1.000, 6.08, 16.85, 33.2)

    internal fun tineModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> =
        tineModes(p, p.malletHardness.toDouble())

    internal fun tineModes(p: MalletBarPatch, effHardness: Double): List<ModalIdiophoneCore.Mode> {
        val dead = p.articulation == MalletArticulation.DEAD_STROKE
        val t60 = (p.decayMs / 1000.0) * (if (dead) 0.22 else 1.0)
        val regNorm = (ln(p.fundamentalHz / 196.0) / ln(2.0)).coerceIn(0.0, 2.5)
        val rng = kotlin.random.Random(p.seed xor 0x243F6A88)
        val releaseSec = (0.00007 + 0.00034 * (1.0 - effHardness)) * (1.0 - 0.14 * regNorm).coerceIn(0.60, 1.0)
        val out = ArrayList<ModalIdiophoneCore.Mode>(tineRatios.size + 2)

        tineRatios.forEachIndexed { i, r ->
            val dispersion = if (i == 0) 1.0 else 1.0 + rng.nextDouble(-0.022, 0.022)
            val f = p.fundamentalHz * r * dispersion
            val baseWeight = when (i) {
                0 -> 0.68
                1 -> 0.28 * (0.24 + 1.15 * effHardness)
                2 -> 0.16 * (0.16 + 1.20 * effHardness)
                else -> 0.055 * (0.10 + 1.15 * effHardness)
            }
            val fc = f * releaseSec
            val pluckRolloff = if (i == 0) 1.0 else exp(-0.11 * fc * fc).coerceIn(0.015, 1.0)
            val nyq = ((20500.0 - f) / 2800.0).coerceIn(0.0, 1.0)
            val modeT60 = if (i == 0) t60.coerceAtLeast(0.025)
            else (t60 / (1.0 + i.toDouble().pow(1.95) * (1.35 + p.woodDamping * 2.6))).coerceAtLeast(0.004)
            val spatial = if (p.refined && i > 0) {
                // Plucking nearer the clamp changes the signed participation of each bending mode.
                cos(PI * (i + 0.5) * p.strikePosition)
            } else 1.0
            out.add(ModalIdiophoneCore.Mode(f, modeT60, baseWeight * pluckRolloff * nyq * spatial))
        }

        // Subtle 2x bridge/clamp nonlinearity when plucked firmly
        val octGain = 0.062 * (0.30 + 0.70 * effHardness) * ((20500.0 - p.fundamentalHz * 2.0) / 2500.0).coerceIn(0.0, 1.0)
        if (octGain > 1e-4) {
            out.add(ModalIdiophoneCore.Mode(p.fundamentalHz * 2.0, (t60 * 0.42).coerceAtLeast(0.015), octGain))
        }

        // Subtle sympathetic adjacent-tine shimmer on open sustained notes
        if (!dead && p.decayMs >= 420f) {
            val haloAmt = ((p.decayMs - 420f) / 2200f).coerceIn(0.04f, 0.18f) * p.resonatorMix
            out.add(ModalIdiophoneCore.Mode(p.fundamentalHz * 1.0014, (t60 * 0.80).coerceAtLeast(0.05), 0.12 * haloAmt))
        }
        return out
    }

    internal fun bodyModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> {
        val rng = kotlin.random.Random(p.cabinetSeed xor 0x6A09E667)
        // VCSL Kalimba soundbox Helmholtz (~175 Hz) and top-plate (~395 Hz) resonances + tuned cavity
        val helmholtzHz = 178.0 + rng.nextDouble(-14.0, 14.0)
        val plateHz = 395.0 + rng.nextDouble(-25.0, 25.0)
        val cavityHz = if (p.refined) (310.0 + rng.nextDouble(-18.0, 18.0)) * p.resonatorDetune
        else (p.fundamentalHz * p.resonatorDetune.toDouble()).coerceIn(90.0, 2200.0)
        val regAtten = (1.0 - (ln(p.fundamentalHz / 196.0) / ln(2.0)).coerceIn(0.0, 2.5) * 0.22).coerceIn(0.45, 1.0)
        return listOf(
            ModalIdiophoneCore.Mode(cavityHz, (p.resonatorQ / (PI * cavityHz) * ln(1000.0)).coerceIn(0.012, 0.36), 0.24 * p.resonatorMix * regAtten),
            ModalIdiophoneCore.Mode(helmholtzHz, 0.095, 0.52 * p.resonatorMix),
            ModalIdiophoneCore.Mode(plateHz, 0.055, 0.42 * p.resonatorMix)
        )
    }

    internal fun thumbModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> {
        val rng = kotlin.random.Random(p.seed xor 0xBB67AE85.toInt())
        val padThumpHz = 310.0 + rng.nextDouble(-35.0, 35.0)
        val nailSnapHz = 2650.0 + rng.nextDouble(-300.0, 300.0)
        return listOf(
            ModalIdiophoneCore.Mode(padThumpHz, 0.016, 0.085 + 0.035 * (1.0 - p.malletHardness)),
            ModalIdiophoneCore.Mode(nailSnapHz, 0.0042, 0.022 + 0.055 * p.malletHardness)
        )
    }

    // Asymmetric pluck-release excitation: smooth pre-tension ramp followed by crisp thumb snap-off
    internal fun pluckForce(duration: Double, sr: Int): DoubleArray {
        require(duration.isFinite() && duration > 0 && sr > 0)
        val len = ceil(duration * sr).toInt().coerceAtLeast(4)
        val peakIdx = (len * 0.84).roundToInt().coerceIn(1, len - 2)
        val out = DoubleArray(len)
        var sum = 0.0
        for (k in 0 until len) {
            val v = if (k <= peakIdx) {
                val u = k.toDouble() / peakIdx
                0.5 * (1.0 - cos(PI * u))
            } else {
                val u = (k - peakIdx).toDouble() / (len - 1 - peakIdx)
                0.5 * (1.0 + cos(PI * u))
            }
            out[k] = v
            sum += v
        }
        if (sum > 1e-12) {
            val inv = 1.0 / sum
            for (k in out.indices) out[k] *= inv
        }
        return out
    }

    internal fun thumbNoise(seed: Int, strike: Int, len: Int, sr: Int): DoubleArray {
        val rng = kotlin.random.Random(seed xor (strike * 0x45d9f3b))
        val knots = DoubleArray(ceil(len * 24000.0 / sr).toInt() + 2) { rng.nextDouble(-1.0, 1.0) }
        return DoubleArray(len) { k ->
            val x = k * 24000.0 / sr
            val j = x.toInt()
            val t = x - j
            knots[j] * (1.0 - t) + knots[j + 1] * t
        }
    }

    private fun softRect(x: Double): Double {
        val eps = 0.002
        return (0.5 * (x + sqrt(x * x + eps * eps)) - 0.5 * eps).coerceAtLeast(0.0)
    }

    fun render(p: MalletBarPatch, velocity: Int, rate: Int, checked: () -> Unit): ShortArray {
        val sr = rate * 2
        val dt = 1.0 / sr
        val vel = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.30 + 0.70 * vel.pow(1.22)
        val hard = (p.malletHardness * (0.42 + 0.58 * vel)).coerceIn(0.05, 1.0)
        val regNorm = (ln(p.fundamentalHz / 196.0) / ln(2.0)).coerceIn(0.0, 2.5)
        val dead = p.articulation == MalletArticulation.DEAD_STROKE
        val t60 = (p.decayMs / 1000.0 * if (dead) 0.22 else 1.0).coerceAtLeast(0.025)

        val bank = ModalIdiophoneCore(sr, tineModes(p, hard))
        val body = ModalIdiophoneCore(sr, bodyModes(p))
        val thumb = ModalIdiophoneCore(sr, thumbModes(p))

        val pluckDur = ((0.00010 + 0.00046 * (1.0 - hard)) * (1.0 - 0.14 * regNorm) * (1.0 + 0.35 * (1.0 - vel))).coerceIn(0.00009, 0.00085)
        val bloomSamples = (0.0038 * sr).coerceAtLeast(1.0)
        val force = pluckForce(pluckDur, sr)
        val contact = force.size
        val roll = p.articulation == MalletArticulation.ROLL
        val rollRng = kotlin.random.Random(p.seed xor 0x3C6EF372)
        val rollStepSec = (0.054 - 0.004 * regNorm).coerceIn(0.042, 0.058)
        val rollStarts = if (roll) intArrayOf(
            0,
            ((rollStepSec + rollRng.nextDouble(-0.002, 0.002)) * sr).roundToInt(),
            ((rollStepSec * 2.0 + rollRng.nextDouble(-0.0025, 0.0025)) * sr).roundToInt(),
            ((rollStepSec * 3.04 + rollRng.nextDouble(-0.0025, 0.0025)) * sr).roundToInt()
        ) else intArrayOf(0)
        val rollStrengths = doubleArrayOf(0.52, 0.62, 0.72, 0.82)
        val rollBright = doubleArrayOf(1.00, 0.92, 1.06, 0.98)
        val noisePulses = Array(if (roll) 4 else 1) { thumbNoise(p.seed, it, contact, sr) }
        val lastStrikeSec = if (roll) rollStarts[3].toDouble() / sr else 0.0

        // Mbira bottle-cap / snail-shell buzz state
        val useBuzz = p.buzzAmount > 0.005f
        val buzzRng = kotlin.random.Random(p.seed xor 0x7F4A7C15)
        val buzzBodyBpf = if (useBuzz) ResonantSvf((920.0 + p.fundamentalHz * 1.35).coerceIn(780.0, 2600.0), 1.85, sr) else null
        val buzzAirBpf = if (useBuzz) ResonantSvf((2350.0 + p.fundamentalHz * 1.55).coerceIn(1850.0, 4600.0), 1.35, sr) else null
        val buzzAtkAlpha = 1.0 - exp(-dt / 0.0018)
        val buzzRelAlpha = 1.0 - exp(-dt / 0.018)
        val buzzNoiseAlpha = 1.0 - exp(-2.0 * PI * 3600.0 / sr)
        val buzzFlutterAlpha = 1.0 - exp(-2.0 * PI * 38.0 / sr)
        val noiseRateScale = sqrt(sr / 96000.0)
        var buzzEnvTrack = 0.0
        var buzzNoiseLp = 0.0
        var buzzFlutter = 0.0

        val tail = PercussionRenderTail(rate, t60 / ln(1000.0), lastStrikeSec, 6.0)
        val frames = MalletBarSynth.frameBudget(rate, tail.maxFrames)
        FloatRenderCapture.hintCapacity(frames)
        val out = if (FloatRenderCapture.nativeOnly()) ShortArray(0) else OfflineFloatAdmission.shorts(frames)
        val post = PostChainProcessor(p.drive.toDouble(), p.driveCharacter, p.vintageMode, p.filter, rate, 2).apply {
            outputHeadroom = 0.62
            limitOutputPeak = true
        }
        val registerGain = 10.0.pow(regNorm * (0.4 + 1.1 * (1.0 - vel)) / 20.0)
        val tone = ResonantSvf(p.toneHz.toDouble(), p.resonance.toDouble(), sr)

        var used = frames
        var strikeIdx = 0
        for (i in 0 until frames * 2) {
            RenderCancellation.checkpoint(i)
            if (i and 1023 == 0) checked()
            if (roll && strikeIdx < 3 && i >= rollStarts[strikeIdx + 1]) {
                strikeIdx++
            }
            val k = i - rollStarts[strikeIdx]
            val strikeGain = if (roll) rollStrengths[strikeIdx] else 1.0
            val excitation = if (k in 0 until contact) force[k] * strikeGain else 0.0
            val actionScale = 0.25 + 0.75 * hard
            val actionPulse = if (k in 0 until contact) excitation * (0.42 + 0.58 * actionScale * noisePulses[strikeIdx][k]) * rollBright[strikeIdx] else 0.0
            val tineBloom = if (i < bloomSamples) 0.5 * (1.0 - cos(PI * (i / bloomSamples))) else 1.0
            val tineOut = bank.step(excitation) * tineBloom
            val boxOut = body.step(excitation)
            val thumbOut = thumb.step(actionPulse) * (if (dead) 1.35 else 1.0)

            val mbiraOut = if (useBuzz) {
                val pressure = (tineOut * 0.95 + boxOut * 0.75 + thumbOut * 0.35) * (0.55 + 0.45 * vel)
                val absP = abs(pressure)
                val alpha = if (absP > buzzEnvTrack) buzzAtkAlpha else buzzRelAlpha
                buzzEnvTrack += alpha * (absP - buzzEnvTrack)
                val normTrack = buzzEnvTrack * 2.5
                val thresh = p.buzzThreshold * 0.50
                val rawGate = ((normTrack - thresh) / (thresh * 1.15 + 0.05)).coerceIn(0.0, 1.0)
                val gated = if (rawGate <= 1e-4) {
                    0.0
                } else {
                    buzzFlutter += buzzFlutterAlpha * (buzzRng.nextDouble(-1.0, 1.0) * noiseRateScale - buzzFlutter)
                    buzzNoiseLp += buzzNoiseAlpha * (buzzRng.nextDouble(-1.0, 1.0) * noiseRateScale - buzzNoiseLp)
                    val normFlutter = (buzzFlutter * 18.0).coerceIn(-1.0, 1.0)
                    val gap = 0.016 + normFlutter * 0.009
                    val posSnap = softRect(pressure - gap)
                    val negSnap = softRect(-pressure - gap * 2.2)
                    val contactWave = posSnap - 0.35 * negSnap + 0.58 * (posSnap * posSnap * 5.0)
                    val buzzHarm = FastDspMath.fastTanh(contactWave * (10.0 + p.buzzAmount * 16.0))
                    (buzzHarm * (0.94 + 0.12 * normFlutter) + buzzNoiseLp * absP * 0.18) * rawGate.pow(1.5)
                }
                (buzzBodyBpf!!.processBandPass(gated) * 0.76 + buzzAirBpf!!.processBandPass(gated) * 0.24) * p.buzzAmount * 1.75
            } else 0.0

            val raw = tineOut + boxOut + thumbOut + mbiraOut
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
