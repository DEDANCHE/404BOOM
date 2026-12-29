package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/**
 * Independent physical-modeling Music Box (`MUB`) voice:
 * clamped-free steel comb teeth (`1 : ~6.18 : ~17.2`),
 * cylinder-pin pluck release, comb bedplate & cedar/tin housing resonances,
 * seeded tooth detune/clockwork tick, and 7 styles (Classic..Muted).
 */
object MusicBoxRenderer {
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
            MalletGenre.MUB_ANTIQUE -> floatArrayOf(1750f, 0.58f, 0.48f, 9200f, 0.24f, 4.8f, 0.09f)
            MalletGenre.MUB_CRYSTAL -> floatArrayOf(2200f, 0.86f, 0.34f, 16500f, 0.14f, 5.2f, 0.03f)
            MalletGenre.MUB_DARK -> floatArrayOf(1550f, 0.34f, 0.54f, 4400f, 0.42f, 4.4f, 0.06f)
            MalletGenre.MUB_BROKEN -> floatArrayOf(1200f, 0.66f, 0.42f, 8400f, 0.36f, 3.2f, 0.16f)
            else -> floatArrayOf(1450f, 0.68f, 0.42f, 12800f, 0.22f, 4.5f, 0.04f) // MUB_CLASSIC
        }
        val detune = when (style) {
            MalletGenre.MUB_BROKEN -> {
                val rng = kotlin.random.Random(seed xor 0x517CC1B7)
                (1.0 + rng.nextDouble(-0.022, 0.022)).toFloat()
            }
            MalletGenre.MUB_ANTIQUE -> {
                val rng = kotlin.random.Random(seed xor 0x517CC1B7)
                (1.0 + rng.nextDouble(-0.006, 0.006)).toFloat()
            }
            else -> 1.0f
        }
        return MalletBarPatch(
            instrument = MalletInstrument.MUSIC_BOX,
            musicBoxProfile = when (style) {
                MalletGenre.MUB_ANTIQUE -> MusicBoxProfile.ANTIQUE
                MalletGenre.MUB_BROKEN -> MusicBoxProfile.BROKEN
                else -> MusicBoxProfile.STANDARD
            },
            fundamentalHz = (hz * detune).coerceIn(55f, 3520f),
            decayMs = v[0] * registerDecay * decayScale,
            malletHardness = v[1] + regNorm * 0.06f + hardnessOffset,
            resonatorMix = (v[2] - regNorm * 0.08f).coerceAtLeast(0.08f),
            resonatorQ = (v[5] - regNorm * 0.5f).coerceAtLeast(1.8f),
            resonatorDetune = 1.0f,
            buzzAmount = 0f,
            buzzThreshold = 0.16f,
            toneHz = v[3] + regNorm * 1800f,
            woodDamping = v[4],
            strikePosition = 0.16f + regNorm * 0.05f,
            drive = v[6],
            driveCharacter = if (style == MalletGenre.MUB_BROKEN) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
            articulation = articulation,
            seed = seed,
            vintageMode = if (style == MalletGenre.MUB_BROKEN) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
        ).validated()
    }

    private val combRatios = doubleArrayOf(1.000, 6.18, 17.20, 33.8)

    fun combModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> =
        combModes(p, p.malletHardness.toDouble())

    fun combModes(p: MalletBarPatch, effHardness: Double): List<ModalIdiophoneCore.Mode> {
        val dead = p.articulation == MalletArticulation.DEAD_STROKE
        val t60 = (p.decayMs / 1000.0) * (if (dead) 0.20 else 1.0)
        val regNorm = (ln(p.fundamentalHz / 523.25) / ln(2.0)).coerceIn(0.0, 2.5)
        val rng = kotlin.random.Random(p.seed xor 0x3C6EF372)
        val releaseSec = (0.00005 + 0.00022 * (1.0 - effHardness)) * (1.0 - 0.12 * regNorm).coerceIn(0.65, 1.0)
        val out = ArrayList<ModalIdiophoneCore.Mode>(combRatios.size + 2)

        combRatios.forEachIndexed { i, r ->
            val dispersion = if (i == 0) 1.0 else 1.0 + rng.nextDouble(-0.012, 0.012)
            val f = p.fundamentalHz * r * dispersion
            val baseWeight = when (i) {
                0 -> 0.72
                1 -> 0.26 * (0.30 + 1.05 * effHardness)
                2 -> 0.13 * (0.20 + 1.15 * effHardness)
                else -> 0.045 * (0.14 + 1.10 * effHardness)
            }
            val fc = f * releaseSec
            val pinRolloff = if (i == 0) 1.0 else exp(-0.10 * fc * fc).coerceIn(0.02, 1.0)
            val nyq = ((20500.0 - f) / 2800.0).coerceIn(0.0, 1.0)
            val modeT60 = if (i == 0) t60.coerceAtLeast(0.025)
            else (t60 / (1.0 + i.toDouble().pow(1.85) * (1.20 + p.woodDamping * 2.4))).coerceAtLeast(0.004)
            out.add(ModalIdiophoneCore.Mode(f, modeT60, baseWeight * pinRolloff * nyq))
        }

        // Subtle 2x comb-base nonlinearity
        val octGain = 0.048 * (0.30 + 0.70 * effHardness) * ((20500.0 - p.fundamentalHz * 2.0) / 2500.0).coerceIn(0.0, 1.0)
        if (octGain > 1e-4) {
            out.add(ModalIdiophoneCore.Mode(p.fundamentalHz * 2.0, (t60 * 0.40).coerceAtLeast(0.015), octGain))
        }

        // Adjacent comb-tooth sympathetic shimmer (widens into warped-tooth beating on MUB_BROKEN)
        if (!dead && p.decayMs >= 420f) {
            val isBroken = p.resolvedMusicBoxProfile == MusicBoxProfile.BROKEN
            val haloAmt = ((p.decayMs - 420f) / 2400f).coerceIn(0.04f, 0.22f) * p.resonatorMix
            val sympRatio = if (isBroken) 1.0038 else 1.0011
            val sympGain = (if (isBroken) 0.26 else 0.13) * haloAmt
            out.add(ModalIdiophoneCore.Mode(p.fundamentalHz * sympRatio, (t60 * 0.82).coerceAtLeast(0.05), sympGain))
            // Weak comb-bedplate fifth sympathetic ring excited through the brass base.
            if (p.fundamentalHz * 1.5 < 18000f) {
                out.add(ModalIdiophoneCore.Mode(p.fundamentalHz * 1.5, (t60 * 0.45).coerceAtLeast(0.03), 0.032 * haloAmt))
            }
        }
        return out
    }

    fun boxModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> {
        val rng = kotlin.random.Random(p.cabinetSeed xor 0x6A09E667)
        val isToy = p.resolvedMusicBoxProfile == MusicBoxProfile.TOY
        val isAntique = p.resolvedMusicBoxProfile == MusicBoxProfile.ANTIQUE
        val woodBoxHz = when {
            isToy -> 580.0
            isAntique -> 295.0
            else -> 410.0
        } + rng.nextDouble(-32.0, 32.0)
        val bedplateHz = when {
            isToy -> 1240.0
            isAntique -> 680.0
            else -> 980.0
        } + rng.nextDouble(-65.0, 65.0)
        val cavityHz = (0.60 * woodBoxHz + 0.22 * bedplateHz) * p.resonatorDetune
        val regAtten = (1.0 - (ln(p.fundamentalHz / 523.25) / ln(2.0)).coerceIn(0.0, 2.5) * 0.20).coerceIn(0.45, 1.0)
        return listOf(
            ModalIdiophoneCore.Mode(cavityHz, (p.resonatorQ / (PI * cavityHz) * ln(1000.0)).coerceIn(0.010, 0.30), 0.20 * p.resonatorMix * regAtten),
            ModalIdiophoneCore.Mode(woodBoxHz, 0.052, 0.36 * p.resonatorMix),
            ModalIdiophoneCore.Mode(bedplateHz, 0.028, 0.22 * p.resonatorMix)
        )
    }

    fun pinModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> {
        val rng = kotlin.random.Random(p.seed xor 0xBB67AE85.toInt())
        val gearTickHz = 1650.0 + rng.nextDouble(-180.0, 180.0)
        val pinSnapHz = 5200.0 + rng.nextDouble(-450.0, 450.0)
        val mechBoost = 1.0 + p.drive * 2.2
        return listOf(
            ModalIdiophoneCore.Mode(gearTickHz, 0.008, (0.022 + 0.024 * (1.0 - p.malletHardness)) * mechBoost),
            ModalIdiophoneCore.Mode(pinSnapHz, 0.0032, 0.024 + 0.048 * p.malletHardness)
        )
    }

    fun pinForce(duration: Double, sr: Int): DoubleArray {
        require(duration.isFinite() && duration > 0 && sr > 0)
        val len = ceil(duration * sr).toInt().coerceAtLeast(4)
        val peakIdx = (len * 0.86).roundToInt().coerceIn(1, len - 2)
        val out = DoubleArray(len)
        var sum = 0.0
        for (k in 0 until len) {
            val v = if (k <= peakIdx) {
                0.5 * (1.0 - cos(PI * k.toDouble() / peakIdx))
            } else {
                0.5 * (1.0 + cos(PI * (k - peakIdx).toDouble() / (len - 1 - peakIdx)))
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

    fun pinNoise(seed: Int, strike: Int, len: Int, sr: Int): DoubleArray {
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
        val velGain = 0.32 + 0.68 * vel.pow(1.18)
        val hard = (p.malletHardness * (0.48 + 0.52 * vel)).coerceIn(0.05, 1.0)
        val regNorm = (ln(p.fundamentalHz / 523.25) / ln(2.0)).coerceIn(0.0, 2.5)
        val dead = p.articulation == MalletArticulation.DEAD_STROKE
        val t60 = (p.decayMs / 1000.0 * if (dead) 0.20 else 1.0).coerceAtLeast(0.025)

        val bank = ModalIdiophoneCore(sr, p.withNeighbors(combModes(p, hard)))
        val box = ModalIdiophoneCore(sr, boxModes(p))
        val mech = ModalIdiophoneCore(sr, pinModes(p))
        val glide = ImpactPitchGlide(sr, p.fundamentalHz.toDouble(), 5.0 * hard * vel * vel, 0.018, 0.11 * hard * vel)
        // Subtle winding-spring / escapement clockwork whir during the first 110 ms.
        val whirLevel = when (p.resolvedMusicBoxProfile) {
            MusicBoxProfile.BROKEN -> 0.036
            MusicBoxProfile.ANTIQUE -> 0.022
            MusicBoxProfile.TOY -> 0.014
            MusicBoxProfile.STANDARD -> 0.008
        }
        val whirBpf = ResonantSvf(1950.0 + (p.seed and 63) * 18.0, 2.8, sr)
        val whirRng = kotlin.random.Random(p.seed xor 0x1A2B3C4D)
        val whirEnd = (sr * 0.110).toInt()
        val whirStep = (sr * 0.018).toInt().coerceAtLeast(1)

        val pinDur = ((0.00007 + 0.00028 * (1.0 - hard)) * (1.0 - 0.12 * regNorm) * (1.0 + 0.30 * (1.0 - vel))).coerceIn(0.00006, 0.00050)
        val bloomSamples = (((0.0024 - 0.0004 * regNorm).coerceIn(0.0014, 0.0026)) * sr).coerceAtLeast(1.0)
        val pinGeometry = (0.70 + 1.65 * p.strikePosition) * when (p.resolvedMusicBoxProfile) {
            MusicBoxProfile.STANDARD -> 1.0
            MusicBoxProfile.TOY -> 0.72
            MusicBoxProfile.ANTIQUE -> 1.28
            MusicBoxProfile.BROKEN -> 1.53
        }
        val force = pinForce((pinDur * pinGeometry).coerceIn(0.00004, 0.00072), sr)
        val contact = force.size
        val pulses = p.contacts(force, hard, if (p.articulation == MalletArticulation.ROLL) 4 else 1)
        val roll = p.articulation == MalletArticulation.ROLL
        val rollStepSec = (0.048 - 0.004 * regNorm).coerceIn(0.036, 0.052)
        val rollStarts = p.rollTicks(rollStepSec, sr)
        val noisePulses = Array(pulses.size) { pinNoise(p.seed, it, contact, sr) }
        p.prepareActions(pulses, noisePulses, hard)
        val release = MalletRelease(p, sr)
        val lastStrikeSec = if (roll) rollStarts[3].toDouble() / sr else 0.0

        val tail = PercussionRenderTail(rate, t60 / ln(1000.0), lastStrikeSec, 6.0)
        val frames = MalletBarSynth.frameBudget(rate, tail.maxFrames)
        FloatRenderCapture.hintCapacity(frames)
        val out = if (FloatRenderCapture.nativeOnly()) ShortArray(0) else OfflineFloatAdmission.shorts(frames)
        val post = PostChainProcessor(p.drive.toDouble(), p.driveCharacter, p.vintageMode, p.filter, rate, 2).apply {
            outputHeadroom = 0.62
            limitOutputPeak = true
        }
        val registerGain = 10.0.pow(regNorm * (0.3 + 0.9 * (1.0 - vel)) / 20.0)
        val tone = ResonantSvf(p.toneHz.toDouble(), p.resonance.toDouble(), sr)

        glide.trigger(if (roll) 0.55 else 1.0)
        var used = frames
        var strikeIdx = 0
        for (i in 0 until frames * 2) {
            RenderCancellation.checkpoint(i)
            if (i and 1023 == 0) checked()
            if (roll && strikeIdx < 3 && i >= rollStarts[strikeIdx + 1]) {
                strikeIdx++
                glide.trigger(0.65 + 0.10 * strikeIdx)
            }
            val k = i - rollStarts[strikeIdx]
            val excitation = if (k in 0 until contact) pulses[strikeIdx][k] else 0.0
            val actionPulse = release.action(noisePulses[strikeIdx], k)

            val combBloom = if (i < bloomSamples) 0.5 * (1.0 - cos(PI * (i / bloomSamples))) else 1.0
            val combOut = bank.step(excitation) * combBloom
            val boxOut = box.step(excitation)
            val mechOut = mech.step(actionPulse) * (if (dead) 1.30 else 1.0)
            val whirDrive = if (i < whirEnd && (i % whirStep) < 3) whirRng.nextDouble(-1.0, 1.0) * (1.0 - i.toDouble() / whirEnd) else 0.0
            val whirOut = whirBpf.processBandPass(whirDrive) * whirLevel
            val raw = combOut + boxOut + mechOut + whirOut + glide.step()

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
