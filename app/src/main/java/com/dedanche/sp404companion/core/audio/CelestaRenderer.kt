package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/**
 * Independent Celesta voice based on measured-style free-bar partials, felt-hammer
 * excitation, sympathetic plate response and wooden cabinet modes.
 */
internal object CelestaRenderer {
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
        val v = when (style) {
            MalletGenre.CEL_SOFT -> floatArrayOf(1450f,.16f,.52f,6200f,.38f)
            MalletGenre.CEL_BRIGHT -> floatArrayOf(1500f,.78f,.38f,16000f,.18f)
            MalletGenre.CEL_DREAMY -> floatArrayOf(3200f,.28f,.70f,10500f,.14f)
            MalletGenre.CEL_VINTAGE -> floatArrayOf(1150f,.40f,.44f,6000f,.34f)
            else -> floatArrayOf(1350f,.34f,.48f,9800f,.28f) // CEL_CONCERT
        }
        return MalletBarPatch(
            instrument = MalletInstrument.CELESTA,
            fundamentalHz = hz,
            decayMs = v[0] * registerDecay * decayScale,
            malletHardness = v[1] + regNorm * 0.08f + hardnessOffset,
            resonatorMix = v[2] - regNorm * 0.08f,
            toneHz = v[3] + regNorm * 2200f,
            woodDamping = v[4],
            strikePosition = 0.42f - regNorm * 0.06f,
            resonatorQ = 5f - regNorm * 0.6f,
            drive = if (style == MalletGenre.CEL_VINTAGE) 0.14f else 0.05f,
            driveCharacter = if (style == MalletGenre.CEL_VINTAGE) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
            articulation = articulation,
            seed = seed,
            vintageMode = if (style == MalletGenre.CEL_VINTAGE) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
        ).validated()
    }
    private val roots = doubleArrayOf(4.73004,7.85320,10.99561,14.13717,17.27876,20.42035,23.56194,26.70354)
    internal fun shape(mode: Int, x: Double): Double {
        val b = roots[mode]
        val sigma = (cosh(b)-cos(b))/(sinh(b)-sin(b))
        val z = b*x
        return cosh(z)+cos(z)-sigma*(sinh(z)+sin(z))
    }
    private val ratios=doubleArrayOf(1.0,2.756,5.404,8.933,13.344,18.64,24.82,31.87)
    internal fun barModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> =
        barModes(p, p.malletHardness.toDouble())

    internal fun barModes(p: MalletBarPatch, effHardness: Double): List<ModalIdiophoneCore.Mode> {
        val dead = p.articulation == MalletArticulation.DEAD_STROKE
        val t60 = (p.decayMs / 1000.0) * (if (dead) 0.24 else 1.0)
        // Orient bar eigenmode signs so mode 0 aligns in-phase with bodyModes (avoids f0 cancellation).
        val sign0 = if (shape(0, p.strikePosition.toDouble()) < 0.0) -1.0 else 1.0
        val regNorm = (ln(p.fundamentalHz / 261.625) / ln(2.0)).coerceIn(0.0, 2.0)
        // Acoustic felt-hammer spectral rolloff: thick piano felt naturally warms upper modes (> 2.75x).
        val estContactSec = (0.00055 + 0.00145 * (1.0 - effHardness)) * (1.0 - 0.18 * regNorm)
        val out = ArrayList<ModalIdiophoneCore.Mode>(ratios.size + 1)
        val rng = kotlin.random.Random(p.seed xor 0xCA5E1A)
        ratios.forEachIndexed { i, r ->
            val detune = if (p.refined && i > 0) {
                1.0 + rng.nextDouble(-0.0034, 0.0034) * (i.toDouble() / ratios.size)
            } else 1.0
            val f = p.fundamentalHz * r * detune
            // Calibrated against UCLA/Mustel acoustic recordings: strong pure f0 sustain, crystalline yet controlled 2.76x/5.4x shimmer.
            val regOvertoneTame = if (i == 0) 1.0 else (1.0 - 0.24 * regNorm).coerceIn(0.45, 1.0)
            val baseWeight = when (i) {
                0 -> 0.62
                1 -> 0.105 * (0.45 + 0.85 * effHardness)
                2 -> 0.058 * (0.40 + 0.90 * effHardness)
                else -> (0.075 / (i + 1)) * (0.28 + 0.95 * effHardness)
            } * regOvertoneTame
            val fc = f * estContactSec
            val feltRolloff = if (i == 0) 1.0 else exp(-0.20 * fc * fc).coerceIn(0.05, 1.0)
            val gain = baseWeight * feltRolloff * (shape(i, p.strikePosition.toDouble()) * sign0 / 2.0)
            // Acoustic celesta overtones decay 4-8x faster than fundamental due to felt dampers & box coupling.
            val modeT60 = if (i == 0) t60.coerceAtLeast(0.022) else (t60 / (1.0 + i.toDouble().pow(1.65) * (1.25 + p.woodDamping * 2.2))).coerceAtLeast(0.004)
            out.add(ModalIdiophoneCore.Mode(f, modeT60, gain * ((20500 - f) / 2500).coerceIn(0.0, 1.0)))
        }
        // Subtle sympathetic adjacent-plate halo on open sustained celestas (eliminated on muted/dead notes).
        if (!dead && p.decayMs >= 420f) {
            val haloAmt = ((p.decayMs - 420f) / 2600f).coerceIn(0.04f, 0.20f) * p.resonatorMix
            val sympDetune = if (p.decayMs > 1800f) 1.0016 else 1.0009
            out.add(ModalIdiophoneCore.Mode(p.fundamentalHz * sympDetune, (t60 * 0.78).coerceAtLeast(0.05), 0.14 * haloAmt))
        }
        return out
    }
    internal fun bodyModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> {
        val bodyHz = p.fundamentalHz * p.resonatorDetune.toDouble()
        val regAtten = (1.0 - ((ln(p.fundamentalHz / 261.625) / ln(2.0)).coerceIn(0.0, 2.0)) * 0.28).coerceIn(0.45, 1.0)
        val rng = kotlin.random.Random(p.cabinetSeed xor 0x6A09E667)
        val cabLowHz = 215.0 + rng.nextDouble(-10.0, 10.0)
        val cabMidHz = 595.0 + rng.nextDouble(-18.0, 18.0)
        return listOf(
            ModalIdiophoneCore.Mode(bodyHz, (p.resonatorQ / (PI * bodyHz) * ln(1000.0)).coerceIn(0.008, 0.55), 0.22 * p.resonatorMix * regAtten),
            ModalIdiophoneCore.Mode(bodyHz * 2.00, 0.036, 0.022 * p.resonatorMix * regAtten),
            ModalIdiophoneCore.Mode(cabLowHz, 0.038, 0.036 * p.resonatorMix),
            ModalIdiophoneCore.Mode(cabMidHz, 0.022, 0.024 * p.resonatorMix)
        )
    }
    internal fun mechanicalModes() = listOf(
        ModalIdiophoneCore.Mode(850.0, 0.012, 0.008),
        ModalIdiophoneCore.Mode(2350.0, 0.007, 0.004)
    )
    internal fun mechanicalModes(p: MalletBarPatch): List<ModalIdiophoneCore.Mode> {
        val rng = kotlin.random.Random(p.seed xor 0xBB67AE85.toInt())
        val feltThumpHz = 235.0 + rng.nextDouble(-30.0, 30.0)
        val escapementHz = 2050.0 + rng.nextDouble(-220.0, 220.0)
        return listOf(
            ModalIdiophoneCore.Mode(feltThumpHz, 0.018, 0.055 + 0.025 * (1.0 - p.malletHardness)),
            ModalIdiophoneCore.Mode(escapementHz, 0.006, 0.008 + 0.018 * p.malletHardness)
        )
    }
    // Fixed 24 kHz noise knots, linearly interpolated in physical time.
    internal fun hammerNoise(seed:Int, strike:Int, contact:Int, sr:Int): DoubleArray {
        val rng=kotlin.random.Random(seed xor (strike * 0x45d9f3b))
        val knots=DoubleArray(ceil(contact*24000.0/sr).toInt()+2){rng.nextDouble(-1.0,1.0)}
        return DoubleArray(contact){ k ->
            val x=k*24000.0/sr; val j=x.toInt(); val t=x-j
            knots[j]*(1-t)+knots[j+1]*t
        }
    }
    // Integrate the continuous raised-cosine force over each sample bin.
    internal fun contactForce(duration:Double,sr:Int):DoubleArray {
        require(duration.isFinite() && duration>0 && sr>0)
        val bins=duration*sr
        fun cumulative(x:Double):Double {
            val u=(x/bins).coerceIn(0.0,1.0)
            return u-sin(2*PI*u)/(2*PI)
        }
        return DoubleArray(ceil(bins).toInt()){ k -> cumulative(k+1.0)-cumulative(k.toDouble()) }
    }
    fun render(p: MalletBarPatch, velocity: Int, rate: Int, checked: () -> Unit): ShortArray {
        val sr = rate * 2
        val vel = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * vel.pow(1.25)
        val hard = p.malletHardness * (.35 + .65 * vel)
        val registerNorm = (ln(p.fundamentalHz / 261.625) / ln(2.0)).coerceIn(0.0, 2.0)
        val t60 = (p.decayMs / 1000.0 * if (p.articulation == MalletArticulation.DEAD_STROKE) .24 else 1.0).coerceAtLeast(0.022)
        val modes = barModes(p, hard)
        val bank = ModalIdiophoneCore(sr, modes)
        val body = ModalIdiophoneCore(sr, bodyModes(p))
        val mechanical = ModalIdiophoneCore(sr, mechanicalModes(p))
        // Acoustic resonator-aperture bloom (~2..5 ms) preserves felt action at t=0 while swelling plate sustain naturally.
        val bloomSamples = (((0.0052 - 0.0014 * registerNorm) * (1.15 - 0.42 * hard)).coerceIn(0.0018, 0.0062) * sr).coerceAtLeast(1.0)
        // Authentic piano-felt hammer contact duration (~0.45..2.0 ms) scales inversely with register & strike velocity.
        val duration = ((0.00045 + 0.00145 * (1.0 - hard)) * (1.0 - 0.16 * registerNorm) * (1.0 + 0.45 * (1.0 - vel))).coerceIn(0.00030, 0.0024)
        val force = contactForce(duration, sr)
        val contact = force.size
        val roll = p.articulation == MalletArticulation.ROLL
        // Humanized L/R crescendo roll (attenuates modal stacking while building organically across 4 strikes).
        val rollRng = kotlin.random.Random(p.seed xor 0x3C6EF372)
        val rollStepSec = (0.056 - 0.005 * registerNorm).coerceIn(0.044, 0.060)
        val rollStarts = if (roll) intArrayOf(
            0,
            ((rollStepSec + rollRng.nextDouble(-0.002, 0.002)) * sr).roundToInt(),
            ((rollStepSec * 2.0 + rollRng.nextDouble(-0.0025, 0.0025)) * sr).roundToInt(),
            ((rollStepSec * 3.04 + rollRng.nextDouble(-0.0025, 0.0025)) * sr).roundToInt()
        ) else intArrayOf(0)
        val rollStrengths = doubleArrayOf(0.56, 0.68, 0.78, 0.88)
        val rollBright = doubleArrayOf(1.00, 0.91, 1.07, 0.98)
        val noisePulses = Array(if (roll) 4 else 1) { hammerNoise(p.seed, it, contact, sr) }
        val lastStrikeSec = if (roll) rollStarts[3].toDouble() / sr else 0.0
        val tail = PercussionRenderTail(rate, t60 / ln(1000.0), lastStrikeSec, 6.0)
        val frames = MalletBarSynth.frameBudget(rate, tail.maxFrames)
        FloatRenderCapture.hintCapacity(frames)
        val out = if (FloatRenderCapture.nativeOnly()) ShortArray(0) else OfflineFloatAdmission.shorts(frames)
        val post = PostChainProcessor(p.drive.toDouble(), p.driveCharacter, p.vintageMode, p.filter, rate, 2).apply {
            outputHeadroom = 0.74
            limitOutputPeak = true
        }
        // Bounded register voicing, stronger for soft strikes; no peak normalization.
        val registerGain = 10.0.pow(registerNorm * (0.6 + 1.4 * (1.0 - vel)) / 20.0)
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
            // Felt key-action thump excites cabinet action even on soft hits while escapement scatter scales with hardness.
            val actionScale = 0.25 + 0.75 * hard
            val actionPulse = if (k in 0 until contact) excitation * (0.45 + 0.55 * actionScale * noisePulses[strikeIdx][k]) * rollBright[strikeIdx] else 0.0
            val plateBloom = if (i < bloomSamples) 0.5 * (1.0 - cos(PI * (i / bloomSamples))) else 1.0
            val raw = (bank.step(excitation) + body.step(excitation)) * plateBloom + mechanical.step(actionPulse)
            val frame = i / 2
            if (post.step(i, tone.process(raw), tail.fade(frame) * p.level * velGain * registerGain)) {
                if (out.isNotEmpty()) out[frame] = (post.outputSample * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                if (tail.shouldStopMagnitude(frame, abs(post.outputSample) * 32767.0)) { used = frame + 1; break }
            }
        }
        checked()
        return if(FloatRenderCapture.nativeOnly()){FloatRenderCapture.finishNative(used, exactLength = true, fadeEnd = !MalletBarSynth.prefixOnly());ShortArray(0)} else {
            val result = if (used == out.size) out else OfflineFloatAdmission.shorts(used).also { out.copyInto(it, endIndex = used) }
            val fade = minOf(rate / 200, used / 4)
            for (i in 0 until fade) { val idx = used - 1 - i; result[idx] = (result[idx] * (i.toDouble() / fade)).roundToInt().toShort() }
            result[0] = 0; result[result.lastIndex] = 0
            FloatRenderCapture.finalizeWithTrim(used, trimmed = true)
            result
        }
    }
}
