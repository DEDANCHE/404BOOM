package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/**
 * Independent physical-modeling Vibraphone (`VIB`) voice:
 * arch-tuned aluminum bars (`1 : 4.00 : ~9.8 : 17.5`, tapering to `~3.69x` in upper octave),
 * soft cord/yarn mallet contact, quarter-wave resonator tubes with motorized butterfly-valve
 * tremolo (`motorHz`), and 7 styles (Concert, Jazz, Soul, MotorOff, Bright, Dark, Muted).
 */
internal object VibraphoneRenderer {
    internal const val MOTOR_ON_TAG = 1.005f

    internal fun mutateMotorTag(current: Float, offset: Float): Float =
        if (current < MOTOR_ON_TAG) current else (current + offset).coerceAtLeast(MOTOR_ON_TAG)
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
            MalletGenre.VIB_JAZZ -> floatArrayOf(2800f, 0.30f, 0.62f, 7400f, 0.24f, 6.2f, 0.06f)
            MalletGenre.VIB_SOUL -> floatArrayOf(2500f, 0.36f, 0.66f, 8200f, 0.22f, 6.4f, 0.12f)
            MalletGenre.VIB_MOTOR_OFF -> floatArrayOf(2900f, 0.44f, 0.52f, 10800f, 0.20f, 5.4f, 0.04f)
            MalletGenre.VIB_DARK -> floatArrayOf(2700f, 0.18f, 0.68f, 3900f, 0.38f, 6.6f, 0.07f)
            else -> floatArrayOf(2400f, 0.42f, 0.58f, 9600f, 0.22f, 5.8f, 0.05f) // VIB_CONCERT
        }
        // Encode motor speed lightly in resonatorDetune (1.0 = motor off, 1.014..1.036 = slow..fast paddle tremolo)
        val motorTag = when (style) {
            MalletGenre.VIB_MOTOR_OFF -> 1.00f
            MalletGenre.VIB_DARK -> 1.014f
            MalletGenre.VIB_CONCERT -> 1.018f
            MalletGenre.VIB_JAZZ -> 1.024f
            MalletGenre.VIB_SOUL -> 1.036f
            else -> 1.018f
        }
        val strikeBase = when (style) {
            MalletGenre.VIB_DARK -> 0.43f
            else -> 0.38f
        }
        return MalletBarPatch(
            instrument = MalletInstrument.VIBRAPHONE,
            fundamentalHz = hz,
            decayMs = v[0] * registerDecay * decayScale,
            malletHardness = v[1] + regNorm * 0.08f + hardnessOffset,
            resonatorMix = (v[2] - regNorm * 0.12f).coerceAtLeast(0.10f),
            resonatorQ = (v[5] - regNorm * 0.8f).coerceAtLeast(2.0f),
            resonatorDetune = motorTag,
            buzzAmount = 0f,
            buzzThreshold = 0.16f,
            toneHz = v[3] + regNorm * 1800f,
            woodDamping = v[4],
            strikePosition = strikeBase - regNorm * 0.06f,
            drive = v[6],
            driveCharacter = if (style == MalletGenre.VIB_SOUL) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
            articulation = articulation,
            seed = seed,
            vintageMode = VintageMode.CLEAN_16BIT
        ).validated()
    }

    internal fun barModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> =
        barModes(p, p.malletHardness.toDouble())

    internal fun barModes(p: MalletBarPatch, effHardness: Double): List<ModalIdiophoneCore.Mode> {
        val dead = p.articulation == MalletArticulation.DEAD_STROKE
        val t60 = (p.decayMs / 1000.0) * (if (dead) 0.18 else 1.0)
        val regNorm = (ln(p.fundamentalHz / 174.61) / ln(2.0)).coerceIn(0.0, 2.5)
        // Upper-octave aluminum bar taper calibrated to VCSL E5 (1319 Hz -> 3.69x)
        val sop = ((p.fundamentalHz.toDouble() - 780.0) / 720.0).coerceIn(0.0, 1.0).let { it * it * (3.0 - 2.0 * it) }
        val ratios = doubleArrayOf(
            1.000,
            4.000 * (1.0 - sop) + 3.69 * sop,
            9.85 * (1.0 - sop) + 8.90 * sop,
            17.50,
            26.8
        )
        val contactSec = (0.00012 + 0.00048 * (1.0 - effHardness)) * (1.0 - 0.16 * regNorm).coerceIn(0.60, 1.0)
        val out = ArrayList<ModalIdiophoneCore.Mode>(ratios.size + 1)

        ratios.forEachIndexed { i, r ->
            val f = p.fundamentalHz * r
            val spatial = if (i == 0) 1.0 else (0.35 + 0.65 * abs(sin(PI * p.strikePosition * (i + 1))))
            val baseWeight = when (i) {
                0 -> 0.68
                1 -> 0.28 * (0.24 + 1.05 * effHardness)
                2 -> 0.20 * (0.14 + 1.15 * effHardness)
                else -> (0.06 / i) * (0.12 + 1.10 * effHardness)
            } * spatial
            val fc = f * contactSec
            val malletRolloff = if (i == 0) 1.0 else exp(-0.12 * fc * fc).coerceIn(0.015, 1.0)
            val nyq = ((20500.0 - f) / 2800.0).coerceIn(0.0, 1.0)
            val modeT60 = if (i == 0) t60.coerceAtLeast(0.030)
            else (t60 / (1.0 + i.toDouble().pow(1.90) * (1.35 + p.woodDamping * 2.4))).coerceAtLeast(0.006)
            out.add(ModalIdiophoneCore.Mode(f, modeT60, baseWeight * malletRolloff * nyq))
        }

        if (!dead && p.decayMs >= 450f) {
            val haloAmt = ((p.decayMs - 450f) / 2500f).coerceIn(0.04f, 0.20f) * p.resonatorMix
            out.add(ModalIdiophoneCore.Mode(p.fundamentalHz * 1.0010, (t60 * 0.84).coerceAtLeast(0.06), 0.12 * haloAmt))
        }
        return out
    }

    internal fun tubeModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> {
        val tubeHz = if (p.refined) p.fundamentalHz * p.resonatorDetune.toDouble()
        else p.fundamentalHz.toDouble().coerceIn(85.0, 2400.0)
        val regAtten = (1.0 - (ln(p.fundamentalHz / 174.61) / ln(2.0)).coerceIn(0.0, 2.5) * 0.24).coerceIn(0.40, 1.0)
        val rng = kotlin.random.Random(p.cabinetSeed xor 0x6A09E667)
        val frameHz = 240.0 + rng.nextDouble(-20.0, 20.0)
        return listOf(
            ModalIdiophoneCore.Mode(tubeHz, (p.resonatorQ / (PI * tubeHz) * ln(1000.0)).coerceAtMost(0.55), 0.34 * p.resonatorMix * regAtten),
            ModalIdiophoneCore.Mode(frameHz, 0.042, 0.045 * p.resonatorMix)
        )
    }

    internal fun cordMalletModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> {
        val rng = kotlin.random.Random(p.seed xor 0xBB67AE85.toInt())
        val cordThumpHz = 285.0 + rng.nextDouble(-30.0, 30.0)
        val coreClickHz = 1850.0 + rng.nextDouble(-180.0, 180.0)
        return listOf(
            ModalIdiophoneCore.Mode(cordThumpHz, 0.016, 0.052 + 0.025 * (1.0 - p.malletHardness)),
            ModalIdiophoneCore.Mode(coreClickHz, 0.005, 0.006 + 0.020 * p.malletHardness)
        )
    }

    internal fun contactForce(duration: Double, sr: Int): DoubleArray {
        require(duration.isFinite() && duration > 0 && sr > 0)
        val bins = duration * sr
        fun cumulative(x: Double): Double {
            val u = (x / bins).coerceIn(0.0, 1.0)
            return u - sin(2.0 * PI * u) / (2.0 * PI)
        }
        return DoubleArray(ceil(bins).toInt()) { k -> cumulative(k + 1.0) - cumulative(k.toDouble()) }
    }

    internal fun malletNoise(seed: Int, strike: Int, len: Int, sr: Int): DoubleArray {
        val rng = kotlin.random.Random(seed xor (strike * 0x45d9f3b))
        val knots = DoubleArray(ceil(len * 24000.0 / sr).toInt() + 2) { rng.nextDouble(-1.0, 1.0) }
        return DoubleArray(len) { k ->
            val x = k * 24000.0 / sr
            val j = x.toInt()
            val t = x - j
            knots[j] * (1.0 - t) + knots[j + 1] * t
        }
    }

    fun render(p: MalletBarPatch, velocity: Int, rate: Int, checked: () -> Unit): ShortArray {
        val sr = rate * 2
        val vel = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * vel.pow(1.22)
        val hard = (p.malletHardness * (0.40 + 0.60 * vel)).coerceIn(0.05, 1.0)
        val regNorm = (ln(p.fundamentalHz / 174.61) / ln(2.0)).coerceIn(0.0, 2.5)
        val dead = p.articulation == MalletArticulation.DEAD_STROKE
        val t60 = (p.decayMs / 1000.0 * if (dead) 0.18 else 1.0).coerceAtLeast(0.030)

        val bars = barModes(p, hard)
        val tubes = tubeModes(p)
        val barMode = bars.first()
        val tubeMode = tubes.first()
        val coupled = if (p.refined && p.resonatorMix > 0f) CoupledMalletModes(
            sr, barMode.hz, barMode.t60, tubeMode.hz, tubeMode.t60,
            barMode.hz * (0.002 + 0.014 * p.resonatorMix)
        ) else null
        val bank = ModalIdiophoneCore(sr, if (coupled == null) bars else bars.drop(1))
        val tube = ModalIdiophoneCore(sr, if (coupled == null) tubes else tubes.drop(1))
        val mech = ModalIdiophoneCore(sr, cordMalletModes(p))

        // Motorized butterfly-valve tremolo decoded from resonatorDetune tag (0 Hz when motor off / dead stroke)
        val motorDelta = (p.resonatorDetune - 1.0f).coerceAtLeast(0f)
        val motorHz = if (p.refined) p.motorHz.toDouble() else if (dead || p.resonatorDetune < MOTOR_ON_TAG) 0.0 else (motorDelta * 180.0).coerceIn(2.2, 8.5)
        val motorInc = motorHz / sr
        val motorDepth = if (p.refined) p.motorDepth.toDouble() else if (motorHz > 0.0) (0.38 + 0.34 * p.resonatorMix).coerceIn(0.25, 0.72) else 0.0
        var motorPhase = ((p.cabinetSeed and 63) / 63.0 - 0.5) * 0.14
        if (motorPhase < 0.0) motorPhase += 1.0
        val motorStepRad = 2.0 * PI * motorInc
        val motorCos = cos(motorStepRad)
        val motorSin = sin(motorStepRad)
        var motorX = cos(2.0 * PI * motorPhase)
        var motorY = sin(2.0 * PI * motorPhase)

        val bloomSamples = (((0.014 - 0.0045 * regNorm).coerceIn(0.0028, 0.014)) * sr).coerceAtLeast(1.0)
        val duration = ((0.00016 + 0.00062 * (1.0 - hard)) * (1.0 - 0.15 * regNorm) * (1.0 + 0.45 * (1.0 - vel))).coerceIn(0.00014, 0.0012)
        val force = contactForce(duration, sr)
        val contact = force.size

        val roll = p.articulation == MalletArticulation.ROLL
        val rollRng = kotlin.random.Random(p.seed xor 0x3C6EF372)
        val rollStepSec = (0.058 - 0.005 * regNorm).coerceIn(0.044, 0.062)
        val rollStarts = if (roll) intArrayOf(
            0,
            ((rollStepSec + rollRng.nextDouble(-0.002, 0.002)) * sr).roundToInt(),
            ((rollStepSec * 2.0 + rollRng.nextDouble(-0.0025, 0.0025)) * sr).roundToInt(),
            ((rollStepSec * 3.04 + rollRng.nextDouble(-0.0025, 0.0025)) * sr).roundToInt()
        ) else intArrayOf(0)
        val rollStrengths = doubleArrayOf(0.50, 0.60, 0.70, 0.80)
        val rollBright = doubleArrayOf(1.00, 0.92, 1.05, 0.97)
        val noisePulses = Array(if (roll) 4 else 1) { malletNoise(p.seed, it, contact, sr) }
        val lastStrikeSec = if (roll) rollStarts[3].toDouble() / sr else 0.0

        val tail = PercussionRenderTail(rate, t60 / ln(1000.0), lastStrikeSec, 6.0)
        val frames = MalletBarSynth.frameBudget(rate, tail.maxFrames)
        FloatRenderCapture.hintCapacity(frames)
        val out = if (FloatRenderCapture.nativeOnly()) ShortArray(0) else OfflineFloatAdmission.shorts(frames)
        val post = PostChainProcessor(p.drive.toDouble(), p.driveCharacter, p.vintageMode, p.filter, rate, 2).apply {
            outputHeadroom = 0.58
            limitOutputPeak = true
        }
        val registerGain = 10.0.pow(regNorm * (0.45 + 1.15 * (1.0 - vel)) / 20.0)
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

            val barBloom = if (i < bloomSamples) 0.5 * (1.0 - cos(PI * (i / bloomSamples))) else 1.0
            coupled?.step(excitation)
            val barOut = (bank.step(excitation) + (coupled?.bar ?: 0.0) * barMode.gain) * barBloom
            val tubeOut = (tube.step(excitation) + (coupled?.tube ?: 0.0) * tubeMode.gain * 2.5) * barBloom
            val mechOut = mech.step(actionPulse) * (if (dead) 1.30 else 1.0)

            val raw = if (motorDepth > 0.0) {
                val nextX = motorX * motorCos - motorY * motorSin
                motorY = motorX * motorSin + motorY * motorCos
                motorX = nextX
                val paddle = 0.5 * (1.0 - motorX)
                val tubeMod = 1.0 - motorDepth * paddle
                // Bar-to-tube acoustic radiation keeps tremolo audible (~3-5 dB) throughout the 2.5 s sustain
                val barMod = 1.0 - (motorDepth * if (p.refined) 0.20 else 0.48) * paddle
                barOut * barMod + tubeOut * tubeMod + mechOut
            } else {
                barOut + tubeOut + mechOut
            }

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
