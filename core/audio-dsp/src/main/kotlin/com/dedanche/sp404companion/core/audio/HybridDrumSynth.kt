package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Layer 1 body synthesis mode for `[HYB]`. */

object HybridDrumSynth {
    private val SAMPLE_RATE get() = OfflineRenderRate.current
    private const val TWO_PI = 2.0 * PI
    private val plateRatios = doubleArrayOf(.42, .61, .83, 1.07, 1.39, 1.72)
    private val SEED_MIX: Long = 0x9E3779B97F4A7C15uL.toLong()

    fun resolveGenre(genre: HybridDrumGenre, random: Random = Random.Default): HybridDrumGenre =
        if (genre != HybridDrumGenre.ANY) genre
        else CuratedGenreSets.hybrid.random(random)


    fun render(patch: HybridDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val floats = renderFloat(patch, velocity, checkCancelled)
        return OfflineFloatAdmission.shorts(floats.size) { i ->
            if ((i and 4095) == 0) checkCancelled()
            (floats[i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
        }
    }

    fun renderFloat(rawPatch: HybridDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): FloatArray =
        renderFloatInternal(rawPatch, velocity, frameLimit = null, checkCancelled = checkCancelled)

    fun renderPreviewAttack(
        rawPatch: HybridDrumPatch, velocity: Int, frames: Int, checkCancelled: () -> Unit = {}
    ): FloatArray {
        require(frames in 1..8192)
        return renderFloatInternal(rawPatch, velocity, frameLimit = frames, checkCancelled = checkCancelled)
    }

    private fun renderFloatInternal(
        rawPatch: HybridDrumPatch,
        velocity: Int,
        frameLimit: Int?,
        checkCancelled: () -> Unit
    ): FloatArray {
        checkCancelled()
        val expressive = SynthesisRenderProfile.current.expressive
        val validated = rawPatch.validated()
        val patch = if (expressive) validated.performance(velocity) else validated
        if (velocity <= 0 || patch.level <= 0f) return OfflineFloatAdmission.floats(frameLimit ?: 32)
        val style = HybridVoicing.entries.firstOrNull { it.id == patch.voicingId }
        val sr = SAMPLE_RATE
        val vel = (velocity.coerceIn(1, 127) / 127.0).pow(0.85)
        val decaySec = patch.decayMs / 1000.0
        val noiseDecaySec = (decaySec * patch.noiseDecayRatio).coerceIn(0.012, 2.2)
        val clapMs = if (style == HybridVoicing.BOOM && patch.voice == DrumVoice.CLAP)
            6.0 + patch.microDelayMs * 1.65 else style?.clapMs ?: 9.5
        val clapCount = if (expressive && patch.voice == DrumVoice.CLAP) patch.stroke + 1 else 3
        val clapLead = if (patch.voice == DrumVoice.CLAP) clapMs * 0.001 * clapCount else 0.0
        val tail = PercussionRenderTail(
            sr,
            maxOf(decaySec, noiseDecaySec),
            (patch.microDelayMs / 1000.0) + clapLead + 0.012,
            maximumSeconds = 3.0
        )
        val frameCount = frameLimit ?: tail.maxFrames.coerceAtLeast(32)
        val out = OfflineFloatAdmission.floats(frameCount)
        if (patch.level == 0f ||
            (patch.bodyMix == 0f && patch.attackMix == 0f && patch.noiseMix == 0f)
        ) return out

        return HybridRenderSession(
            patch = patch,
            style = style,
            expressive = expressive,
            velocity = velocity,
            sr = sr,
            vel = vel,
            decaySec = decaySec,
            noiseDecaySec = noiseDecaySec,
            clapMs = clapMs,
            clapCount = clapCount,
            tail = tail,
            frameCount = frameCount,
            out = out,
            frameLimit = frameLimit,
            checkCancelled = checkCancelled
        ).execute()
    }

    private class HybridRenderSession(
        private val patch: HybridDrumPatch,
        private val style: HybridVoicing?,
        expressive: Boolean,
        velocity: Int,
        private val sr: Int,
        vel: Double,
        decaySec: Double,
        noiseDecaySec: Double,
        clapMs: Double,
        clapCount: Int,
        private val tail: PercussionRenderTail,
        private val frameCount: Int,
        private val out: FloatArray,
        private val frameLimit: Int?,
        private val checkCancelled: () -> Unit
    ) {
        private val wideFm = expressive && style != null && style.drive < 2.0 && style != HybridVoicing.DUST &&
            patch.transientMode == HybridTransientMode.FM_2OP && patch.attackMix > .01f &&
            patch.baseHz * 2.0.pow(patch.pitchEnvSemis / 12.0) *
                (1.0 + patch.fmRatio * (1.0 + patch.fmIndex)) > sr * .85
        private val oversample = if (!OfflineRenderRate.isInteractivePreview && (patch.grit > .6f || wideFm)) 4 else 2
        private val renderRate = sr * oversample
        private val dt = 1.0 / renderRate
        private val twoPiDt = TWO_PI * dt
        private val surface = if (patch.noiseMix > 1e-4f &&
            (expressive || patch.noiseMode in HybridNoiseMode.BLUE..HybridNoiseMode.GRAIN)
        )
            SurfaceNoise(patch, renderRate, decaySec) else null
        private val rateRatio = renderRate / 48000.0
        private val noiseRateComp = kotlin.math.sqrt(renderRate / 96000.0)

        private val baseHz = patch.baseHz.toDouble()
        private val rawToneHz = patch.toneHz.coerceAtMost(sr * 0.44f).toDouble()
        private val toneHz = if (expressive && velocity < 127) {
            (rawToneHz * (0.76 + 0.24 * vel)).coerceIn(120.0, sr * 0.44)
        } else rawToneHz
        private val bodyMix = patch.bodyMix.toDouble()
        private val attackMix = patch.attackMix.toDouble() * (0.45 + 0.55 * vel)
        private val noiseMix = patch.noiseMix.toDouble() * (0.45 + 0.55 * vel)
        private val grit = patch.grit.toDouble()
        private val pitchEnvSemis = patch.pitchEnvSemis.toDouble()
        private val pitchEnvTau = patch.pitchEnvMs / 1000.0
        private val fmTau = patch.fmDecayMs / 1000.0
        private val delaySamples = ((patch.microDelayMs / 1000.0) * renderRate).roundToInt()
        private val isClap = patch.voice == DrumVoice.CLAP
        private val isKick = patch.voice == DrumVoice.KICK
        private val compression = if (expressive && isKick && style != null && style.drive < 2.0 &&
            style != HybridVoicing.DUST) .14 * vel else 0.0
        private val isSnare = patch.voice == DrumVoice.SNARE
        private val tom = style != null && patch.voice == DrumVoice.TOM
        private val heads = if (expressive && tom && patch.stroke != 3 &&
            (patch.bodyMode == HybridBodyMode.MODAL_COMB || patch.bodyMode == HybridBodyMode.VA_TRI))
            TomHeads(patch, renderRate) else null
        private val hatPair = expressive && (patch.voice == DrumVoice.OPEN_HAT || patch.voice == DrumVoice.CLOSED_HAT)
        private val pedal = hatPair && patch.voice == DrumVoice.CLOSED_HAT && patch.stroke == 2
        private val crash = expressive && patch.voice == DrumVoice.CYMBAL && patch.stroke == 3
        private val wood = style == HybridVoicing.BOOM && isSnare
        private val woodRim = patch.voice == DrumVoice.RIMSHOT && (if (expressive) patch.stroke == 0 else style == HybridVoicing.BOOM)
        private val snareSkin = style != null && isSnare
        private val skin = tom || snareSkin || woodRim
        private val isCowbell = patch.voice == DrumVoice.COWBELL
        private val isHatOrCym = patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT ||
            patch.voice == DrumVoice.CYMBAL || patch.voice == DrumVoice.SHAKER

        private val seed = patch.seed.toLong()
        private val dynamic = SynthesisRenderProfile.current.dynamicExcitation
        private val hasNoiseLayer = patch.noiseMix > 1e-4f
        private val isModalBody = patch.bodyMode == HybridBodyMode.MODAL_COMB
        private val usesSharedNoise = hasNoiseLayer || !dynamic && (
            isModalBody || patch.transientMode == HybridTransientMode.HP_CLICK ||
                patch.transientMode == HybridTransientMode.NOISE_SNAP
            )
        private val bodySource = if (patch.bodyMode == HybridBodyMode.MODAL_COMB)
            ExcitationNoise.forRender(seed xor 0x424F4459L, renderRate) else null
        private val noiseGen = if (usesSharedNoise)
            HybridNoiseGen(patch, seed, renderRate, rateRatio, noiseRateComp, toneHz, decaySec, style != null || dynamic, surface)
            else null

        private var vaPhase = 0.0
        private var auxPhase = 0.0
        private val modeBaseQ = patch.modalQ.toDouble()
        private val modalBank = if (isModalBody) {
            HybridModalBank(patch, style, isSnare, isHatOrCym, baseHz, toneHz, modeBaseQ, renderRate)
        } else null

        private val layer2State = HybridLayer2State(
            patch = patch, style = style, expressive = expressive, dynamic = dynamic,
            isKick = isKick, skin = skin, tom = tom, wood = wood, woodRim = woodRim,
            snareSkin = snareSkin, baseHz = baseHz, toneHz = toneHz, decaySec = decaySec,
            attackMix = attackMix, fmTau = fmTau, delaySamples = delaySamples, seed = seed,
            renderRate = renderRate, dt = dt, twoPiDt = twoPiDt
        )

        private val tonalCutoff = (toneHz * if (isKick) 0.95 else 1.25).coerceIn(140.0, renderRate * 0.44)
        private val tonalAlpha = 1.0 - exp(-TWO_PI * tonalCutoff / renderRate)
        private var tonalLp = 0.0

        private val layer3State = HybridLayer3State(
            patch = patch, style = style, expressive = expressive, dynamic = dynamic,
            isClap = isClap, isSnare = isSnare, isHatOrCym = isHatOrCym, snareSkin = snareSkin,
            wood = wood, tom = tom, hatPair = hatPair, pedal = pedal, crash = crash,
            baseHz = baseHz, toneHz = toneHz, noiseMix = noiseMix, noiseDecaySec = noiseDecaySec,
            modeBaseQ = modeBaseQ, clapMs = clapMs, clapCount = clapCount,
            delaySamples = delaySamples, vel = vel, sr = sr, oversample = oversample,
            renderRate = renderRate, dt = dt, seed = seed
        )

        private val effectiveBodyDecaySec = when {
            wood -> decaySec * 1.28
            isSnare && style != null -> decaySec * .62
            isSnare -> (decaySec * .58).coerceAtLeast(.025)
            else -> decaySec
        }
        private val knee = when {
            wood -> (decaySec * 1.45 * renderRate).roundToInt()
            style != null && (isKick || tom) -> (decaySec * renderRate).roundToInt()
            else -> Int.MAX_VALUE
        }
        private val damping = when {
            wood -> 4.2
            isKick -> 1.95
            else -> 1.52
        }
        private val releaseStep = exp(-dt * damping / effectiveBodyDecaySec)
        private val bodyStep = exp(-dt / effectiveBodyDecaySec)
        private val pitchStep = exp(-dt / pitchEnvTau)
        private val fmStep = exp(-dt / fmTau)
        private val clickStep = exp(-dt / when {
            skin -> .0028
            isKick && style != null -> .0036
            isKick -> .0065
            else -> .005
        })
        private var skinPhase = 0.0
        private val skinRatio = when {
            expressive && snareSkin && patch.stroke == 2 -> 2.03
            expressive && snareSkin && patch.stroke == 1 -> 1.64
            wood -> 1.71
            woodRim -> if (expressive) 2.37 + .16 * (patch.roughness - .5) else 2.37
            snareSkin && style == HybridVoicing.AMA -> 1.83
            snareSkin && style == HybridVoicing.DETROIT -> 1.98
            snareSkin && style == HybridVoicing.GRIME -> 1.67
            style == HybridVoicing.JAZZ -> 1.595
            style == HybridVoicing.DUB -> 1.49
            style == HybridVoicing.EBM || style == HybridVoicing.IDM -> 1.81
            else -> 1.56
        }
        private val edgeMix = when {
            expressive && snareSkin && patch.stroke > 0 -> 1.12 + .29 * patch.stroke
            wood -> .94
            style == HybridVoicing.DUB || style == HybridVoicing.DUST -> .49
            style == HybridVoicing.AMA -> .66
            else -> .76 + .58 * vel
        }
        private val shellDepth = if (expressive && snareSkin)
            (.91 + .40 * patch.combMix) * (1.0 + .11 * (patch.density - .5) - .08 * (1.0 - vel))
        else 1.0
        private val shellGain = (if (wood) .51 else .39) * shellDepth
        private val separateShell = expressive && snareSkin && patch.bodyMode == HybridBodyMode.MODAL_COMB
        private val shellStep = if (separateShell) exp(-dt / (effectiveBodyDecaySec * when {
            wood -> .72
            patch.stroke == 2 -> .78
            style == HybridVoicing.JAZZ -> 1.24
            else -> .90 + .30 * patch.combMix
        })) else 1.0
        private var shellEnv = 1.0
        private val headGain = when {
            wood -> .37
            woodRim -> .23
            snareSkin -> .45
            else -> .67
        }
        private val noiseStep = exp(-dt / noiseDecaySec)
        private val wireRelease = if (wood) exp(-dt * 3.2 / noiseDecaySec) else noiseStep
        private val impulseStep = exp(-dt / 0.0028)
        private val bodyAttackTicks = maxOf(1, (renderRate * when {
            isKick && compression > 0.0 -> .00035 + .00022 * (1.0 - vel) - .00008 * patch.attackMix
            isKick -> .00035
            else -> .0008
        }).roundToInt())
        private val releaseStart = layer3State.releaseStart

        private var bodyEnv = 1.0
        private var pitchEnv = 1.0
        private var fmEnv = 1.0
        private var clickEnv = 1.0
        private var noiseEnv = 1.0
        private var impulseEnv = 1.0

        private val postClock = HybridClockDrive(patch, style, grit, isKick, renderRate)
        private val toneBypass = ((toneHz - 15000.0) / 3000.0).coerceIn(0.0, 1.0)
        private val attackToneScale = .45 + .55 * (toneHz / 8000.0).coerceIn(0.0, 1.0)

        private val postChain = PostChainProcessor(
            drive = grit * 0.72,
            driveCharacter = DriveCharacter.TAPE_WARMTH,
            vintageMode = VintageMode.CLEAN_16BIT,
            filterType = AntiAliasFilter.BUTTERWORTH_IIR,
            sampleRate = sr,
            oversample = oversample,
            subProtect = isKick && grit > 0.05,
            subCutoffHz = 68.0,
            dcCutoffHz = 6.0,
            applyVintageQuantize = false
        ).apply {
            outputHeadroom = 0.90
            limitOutputPeak = true
        }

        private val character = style?.let { HybridColor(it, renderRate, grit, patch.seed) }
        private val bellRatio = style?.bellRatio ?: 1.48
        private val gainScale = patch.level.toDouble() * vel

        private fun stepBody(tick: Int, curHz: Double, whiteFilt: Double): Double {
            if (bodyMix <= 1e-4 || bodyEnv <= 1e-5) return 0.0
            val atkRamp = if (tick < bodyAttackTicks) tick.toDouble() / bodyAttackTicks else 1.0
            return when (patch.bodyMode) {
                HybridBodyMode.VA_SINE -> {
                    vaPhase += twoPiDt * curHz
                    if (vaPhase >= TWO_PI) vaPhase -= TWO_PI * floor(vaPhase / TWO_PI)
                    SynthAudioCommon.fastSinRad(vaPhase) * bodyEnv * atkRamp
                }
                HybridBodyMode.VA_TRI -> {
                    vaPhase += curHz * dt
                    if (vaPhase >= 1.0) vaPhase -= if (vaPhase < 2.0) 1.0 else floor(vaPhase)
                    val triangle = 4.0 * abs(vaPhase - 0.5) - 1.0
                    // Low toms use a triangle core. Keep its attack and add the sympathetic head.
                    val tone = if (heads == null) triangle else
                        .84 * triangle + .16 * heads.step(twoPiDt * curHz)
                    tone * bodyEnv * atkRamp
                }
                HybridBodyMode.VA_SAW -> {
                    val dtNorm = (curHz * dt).coerceAtMost(0.45)
                    vaPhase += dtNorm
                    if (vaPhase >= 1.0) vaPhase -= if (vaPhase < 2.0) 1.0 else floor(vaPhase)
                    (((2.0 * vaPhase - 1.0) - polyBlep(vaPhase, dtNorm)) * 0.76) * bodyEnv * atkRamp
                }
                HybridBodyMode.SUB_FOLD -> {
                    vaPhase += twoPiDt * curHz
                    if (vaPhase >= TWO_PI) vaPhase -= if (vaPhase < 2 * TWO_PI) TWO_PI else TWO_PI * floor(vaPhase / TWO_PI)
                    val fund = SynthAudioCommon.fastSinRad(vaPhase)
                    val foldGuard = vaPartialGain(curHz * 3.0, sr)
                    val foldGain = 1.0 + (0.45 + grit * 2.15) * foldGuard
                    val folded = SynthAudioCommon.fastSinRad(fund * foldGain * (PI * 0.5))
                    val shaped = fund * 0.72 + folded * (0.34 * bodyEnv * foldGuard)
                    FastDspMath.fastTanh(shaped * 1.18) * bodyEnv * atkRamp
                }
                HybridBodyMode.MODAL_COMB -> {
                    val modalRaw = modalBank!!.step(tick, whiteFilt, bodySource, impulseEnv) + if (isCowbell) {
                        vaPhase += twoPiDt * curHz
                        auxPhase += twoPiDt * (curHz * bellRatio).coerceAtMost(renderRate * 0.44)
                        if (vaPhase >= TWO_PI) vaPhase -= TWO_PI * floor(vaPhase / TWO_PI)
                        if (auxPhase >= TWO_PI) auxPhase -= TWO_PI * floor(auxPhase / TWO_PI)
                        FastDspMath.fastTanh((SynthAudioCommon.fastSinRad(vaPhase) + SynthAudioCommon.fastSinRad(auxPhase) * 0.85) * 1.9) * 0.52
                    } else if (skin) {
                        skinPhase += twoPiDt * curHz
                        val head = (heads?.step(twoPiDt * curHz) ?: SynthAudioCommon.fastSinRad(skinPhase)) * headGain
                        val shell = SynthAudioCommon.fastSinRad(skinPhase * skinRatio) * shellGain
                        val edge = SynthAudioCommon.fastSinRad(skinPhase * 2.14) * .23 + SynthAudioCommon.fastSinRad(skinPhase * 2.65) * .15
                        val shellLevel = if (separateShell) shellEnv else bodyEnv
                        head + shellLevel * shell + bodyEnv * bodyEnv * edge * edgeMix
                    } else if (!isHatOrCym && !isClap) {
                        vaPhase += twoPiDt * curHz
                        if (vaPhase >= TWO_PI) vaPhase -= TWO_PI * floor(vaPhase / TWO_PI)
                        SynthAudioCommon.fastSinRad(vaPhase) * 0.40
                    } else 0.0
                    FastDspMath.fastTanh(modalRaw * 0.95) * bodyEnv * atkRamp
                }
            } * bodyMix
        }

        private fun flushDenormals() {
            val envFloor = 1e-100
            if (bodyEnv < envFloor) bodyEnv = 0.0
            if (pitchEnv < envFloor) pitchEnv = 0.0
            if (fmEnv < envFloor) fmEnv = 0.0
            if (clickEnv < envFloor) clickEnv = 0.0
            if (noiseEnv < envFloor) noiseEnv = 0.0
            if (impulseEnv < envFloor) impulseEnv = 0.0
            layer2State.flushDenormals(envFloor)
            layer3State.flushDenormals(envFloor)
        }

        private fun advanceEnvelopes(tick: Int) {
            if (separateShell) shellEnv *= if (tick >= knee) minOf(shellStep, releaseStep) else shellStep
            bodyEnv *= if (tick >= knee) releaseStep else bodyStep
            pitchEnv *= pitchStep
            impulseEnv *= impulseStep
            if (tick >= delaySamples) {
                fmEnv *= fmStep
                clickEnv *= clickStep
                layer2State.advanceEnvelopes()
            }
            if (tick >= releaseStart) {
                noiseEnv *= if (tick >= knee) wireRelease else noiseStep
            }
        }

        fun execute(): FloatArray {
            val totalTicks = frameCount * oversample
            var outFrame = 0
            var actualFrames = frameCount
            for (tick in 0 until totalTicks) {
                if ((tick and 1023) == 0) {
                    checkCancelled()
                    flushDenormals()
                }
                layer3State.updateFilter(tick)
                val whiteFilt = noiseGen?.nextWhite() ?: 0.0
                val noiseSample = if (hasNoiseLayer)
                    checkNotNull(noiseGen).nextColored(patch.noiseMode, whiteFilt, tick)
                else 0.0
                val centerHz = baseHz * (character?.pitchScale ?: 1.0)
                val semiBend = pitchEnvSemis * pitchEnv
                val curHz = (if (semiBend < 1e-6) centerHz else centerHz * VaPitchRatio.at(semiBend)).coerceIn(22.0, renderRate * .42)
                val layer1 = stepBody(tick, curHz, whiteFilt)
                val attack = layer2State.step(tick, curHz, fmEnv, clickEnv, whiteFilt)
                tonalLp += tonalAlpha * (layer1 - tonalLp)
                val filteredBody = tonalLp * (1.0 - toneBypass) + layer1 * toneBypass
                val shapedBody = if (compression == 0.0) filteredBody else
                    filteredBody / (1.0 + compression * bodyEnv * abs(filteredBody))
                val shapedTonal = shapedBody + attack * attackToneScale
                val layer3 = layer3State.step(tick, noiseSample, whiteFilt, layer1, noiseEnv, impulseEnv)
                val postIn = postClock.process((shapedTonal + layer3) * gainScale)
                val colored = character?.process(postIn) ?: postIn
                if (postChain.step(tick, colored, 1.0)) {
                    if (outFrame < out.size) {
                        val raw = postChain.outputSample.toFloat()
                        val sample = if (raw.isFinite()) raw.coerceIn(-1f, 1f) else 0f
                        out[outFrame] = sample
                        if (frameLimit == null && tail.shouldStopMagnitude(outFrame, abs(sample) * 32767.0)) {
                            actualFrames = outFrame + 1
                            break
                        }
                        outFrame++
                    }
                }
                advanceEnvelopes(tick)
            }
            val trimmed = if (actualFrames < out.size) out.copyOf(actualFrames) else out
            return applyEndAndOnsetFades(trimmed, sr, applyTail = frameLimit == null, checkCancelled = checkCancelled)
        }
    }

    private class HybridLayer2State(
        patch: HybridDrumPatch,
        style: HybridVoicing?,
        expressive: Boolean,
        private val dynamic: Boolean,
        private val isKick: Boolean,
        private val skin: Boolean,
        private val tom: Boolean,
        wood: Boolean,
        woodRim: Boolean,
        snareSkin: Boolean,
        baseHz: Double,
        toneHz: Double,
        decaySec: Double,
        private val attackMix: Double,
        fmTau: Double,
        private val delaySamples: Int,
        seed: Long,
        private val renderRate: Int,
        private val dt: Double,
        private val twoPiDt: Double
    ) {
        private val transientMode = patch.transientMode
        private val fmRatio = patch.fmRatio.toDouble()
        private val fmIndexMax = patch.fmIndex.toDouble()
        private val limitSidebands = expressive && style != null && style.drive < 2.0 &&
            style != HybridVoicing.DUST && patch.grit <= .6f
        private val fmCeiling = renderRate * .46
        private val bellGain = if (!expressive) .42 else when (patch.stroke) {
            1 -> .56
            2 -> .19
            3 -> .08
            else -> .34
        }
        private val stickSource = if (transientMode == HybridTransientMode.HP_CLICK || transientMode == HybridTransientMode.NOISE_SNAP)
            ExcitationNoise.forRender(seed xor 0x544950L, renderRate) else null
        private val ride = if (dynamic && patch.voice == DrumVoice.CYMBAL && attackMix > .001)
            RideBell(patch.seed, renderRate, baseHz, decaySec) else null
        private var fmModPhase = 0.0
        private var fmCarPhase = 0.0
        private var chirpPhase = 0.0
        private var chirpEnv = 1.0
        private val chirpEnvStep = exp(-dt / (fmTau * 0.45).coerceAtLeast(0.002))
        private val snapLowHz = if (isKick) (680.0 + toneHz * 0.24).coerceIn(680.0, 1650.0) else (1350.0 + toneHz * 0.16).coerceIn(1350.0, 2600.0)
        private val snapHighHz = if (isKick) (2100.0 + toneHz * 0.45).coerceIn(2100.0, 4400.0) else (3400.0 + toneHz * 0.35).coerceIn(3400.0, 7200.0)
        private val snapLowBpf = if (transientMode == HybridTransientMode.NOISE_SNAP) ResonantSvf(snapLowHz, 1.35, renderRate) else null
        private val snapHighBpf = if (transientMode == HybridTransientMode.NOISE_SNAP) ResonantSvf(snapHighHz, 1.25, renderRate) else null
        private var clickHpPrev = 0.0
        private var clickHpOut = 0.0
        private val clickHz = (2400.0 + toneHz * 0.22).coerceIn(2200.0, 9500.0)
        private val clickHpAlpha = exp(-TWO_PI * (1600.0 + toneHz * 0.16).coerceAtMost(8500.0) / renderRate)
        private val stickHz = (baseHz * when {
            wood -> 5.3
            woodRim -> 3.1
            snareSkin -> 6.35
            else -> 7.8
        }).coerceIn(650.0, 2100.0)

        fun flushDenormals(envFloor: Double) {
            if (chirpEnv < envFloor) chirpEnv = 0.0
        }

        fun advanceEnvelopes() {
            chirpEnv *= chirpEnvStep
        }

        fun step(tick: Int, curHz: Double, fmEnv: Double, clickEnv: Double, whiteFilt: Double): Double {
            if (tick < delaySamples || attackMix <= 0.001) return 0.0
            val layer2 = when (transientMode) {
                HybridTransientMode.FM_2OP -> if (fmEnv <= 1e-5) 0.0 else {
                    val carHz = curHz.coerceAtMost(renderRate * 0.44)
                    val modHz = (curHz * fmRatio).coerceAtMost(renderRate * 0.44)
                    fmModPhase += twoPiDt * modHz
                    fmCarPhase += twoPiDt * carHz
                    // Both increments are bounded by 0.44 cycles per tick.
                    if (fmModPhase >= TWO_PI) fmModPhase -= TWO_PI
                    if (fmCarPhase >= TWO_PI) fmCarPhase -= TWO_PI
                    val depth = fmIndexMax * fmEnv
                    // Reduce the excursion only when the estimated upper sideband
                    // approaches the oversampled Nyquist frequency.
                    val safeDepth = if (limitSidebands && carHz + (depth + 1.0) * modHz > fmCeiling)
                        ((fmCeiling - carHz) / modHz - 1.0).coerceIn(0.0, depth)
                    else depth
                    val modSig = SynthAudioCommon.fastSinRad(fmModPhase) * safeDepth
                    SynthAudioCommon.fastSinRad(fmCarPhase + modSig) * fmEnv * attackMix * 0.78
                }
                HybridTransientMode.HP_CLICK -> if (clickEnv <= 1e-5) 0.0 else {
                    val clickT = (tick - delaySamples) * dt
                    val stickWhite = stickSource?.next() ?: whiteFilt
                    val rawClick = if (skin) {
                        val phase = TWO_PI * stickHz * clickT
                        val stick = SynthAudioCommon.fastSinRad(phase) + .57 * SynthAudioCommon.fastSinRad(phase * 1.87) + .34 * SynthAudioCommon.fastSinRad(phase * 2.64)
                        if (dynamic && tom) (.72 * stickWhite + stick * .54) * clickEnv
                        else (.47 * stickWhite + stick * .76) * clickEnv
                    } else (stickWhite * .65 + .60 * SynthAudioCommon.fastSinRad(TWO_PI * clickHz * clickT)) * clickEnv
                    clickHpOut = clickHpAlpha * (clickHpOut + rawClick - clickHpPrev)
                    clickHpPrev = rawClick
                    val strike = if (skin) .64 * rawClick + .36 * clickHpOut else clickHpOut
                    strike * attackMix * (if (isKick) 1.35 else 1.10)
                }
                HybridTransientMode.NOISE_SNAP -> if (clickEnv <= 1e-5) 0.0 else {
                    val stickWhite = stickSource?.next() ?: whiteFilt
                    val snap = (snapLowBpf!!.processBandPass(stickWhite) * 0.65 +
                        snapHighBpf!!.processBandPass(stickWhite) * 0.85) * clickEnv
                    snap * attackMix * (if (isKick) 1.45 else 1.22)
                }
                HybridTransientMode.CHIRP_ZAP -> if (fmEnv <= 1e-5) 0.0 else {
                    val chirpHz = (curHz * (1.0 + (2.5 + fmRatio * 1.6) * chirpEnv)).coerceAtMost(renderRate * 0.44)
                    chirpPhase += twoPiDt * chirpHz
                    if (chirpPhase >= TWO_PI) chirpPhase -= TWO_PI * floor(chirpPhase / TWO_PI)
                    FastDspMath.fastTanh(SynthAudioCommon.fastSinRad(chirpPhase) * (1.25 + 0.18 * fmIndexMax * chirpEnv)) *
                        fmEnv * attackMix * 0.88
                }
            }
            return if (ride != null) .76 * layer2 + ride.next() * attackMix * bellGain else layer2
        }
    }

    private class HybridLayer3State(
        patch: HybridDrumPatch,
        style: HybridVoicing?,
        expressive: Boolean,
        private val dynamic: Boolean,
        isClap: Boolean,
        isSnare: Boolean,
        isHatOrCym: Boolean,
        snareSkin: Boolean,
        wood: Boolean,
        tom: Boolean,
        hatPair: Boolean,
        private val pedal: Boolean,
        private val crash: Boolean,
        baseHz: Double,
        private val toneHz: Double,
        private val noiseMix: Double,
        noiseDecaySec: Double,
        modeBaseQ: Double,
        clapMs: Double,
        clapCount: Int,
        delaySamples: Int,
        vel: Double,
        private val sr: Int,
        private val oversample: Int,
        renderRate: Int,
        dt: Double,
        seed: Long
    ) {
        private val filterMode = patch.filterMode
        private val noiseSvf = ResonantSvf(toneHz, patch.filterQ.toDouble(), renderRate)
        private val filterEnvSemi = patch.filterEnvSemi.toDouble()
        private val filterEnvActive = abs(filterEnvSemi) > 0.05
        private val filterDecaySec = (noiseDecaySec * 0.45).coerceIn(0.012, 0.35)
        private val filterControlStep = exp(-(dt * oversample) / filterDecaySec)
        private var filterEnv = 1.0
        private var lastNoiseCutoff = -1.0
        private val tension = if (expressive && snareSkin) ((patch.modalQ - 8.0) / 32.0).coerceIn(0.0, 1.0) else .5
        private val wires = if (snareSkin && noiseMix > 0.0) HybridSnareWires(toneHz, renderRate, vel, tension) else null
        // Let the membrane lead the snare wires, especially on soft strokes.
        private val settleWire = expressive && snareSkin && style != null &&
            style.drive < 2.0 && style != HybridVoicing.DUST
        private val wireRise = if (settleWire) 1.0 - exp(-dt /
            (if (wood) .005 - .002 * tension else .0036 - .0014 * tension)) else 0.0
        private var wireGain = when {
            !settleWire -> 1.0
            wood -> .74 + .06 * vel
            else -> .84 + .09 * vel
        }
        private val skinNoise = if (tom && noiseMix > 1e-4) ResonantSvf((baseHz * 8.0).coerceIn(480.0, 3400.0), 1.4, renderRate) else null
        private val handSource = if (isClap && style != null && noiseMix > 1e-4) ExcitationNoise.forRender(seed xor 0x48414E44L, renderRate) else null
        private val clapState = if (isClap) HybridClapState(
            patch = patch,
            style = style,
            expressive = expressive,
            clapMs = clapMs,
            clapCount = clapCount,
            delaySamples = delaySamples,
            toneHz = toneHz,
            renderRate = renderRate,
            dt = dt
        ) else null
        private val noiseStart = delaySamples / 2
        val releaseStart: Int = clapState?.releaseStart ?: noiseStart
        private val boomCymbal = style == HybridVoicing.BOOM && patch.voice == DrumVoice.CYMBAL
        private val metalMix = if (boomCymbal) .48 + patch.combMix * .51
            else (style?.metal ?: 0.0) * (if (patch.voice == DrumVoice.CYMBAL) 1.0 else .52)
        // Relative high-band damping from the external strike survey. Never retune
        // the driven or clocked styles. The six modes are ordered by frequency.
        private val upperStep = if (!expressive || style == null || style.drive >= 2.0 || style == HybridVoicing.DUST) 1.0
            else when (patch.voice) {
                DrumVoice.CLOSED_HAT -> exp(-dt * .21 / noiseDecaySec)
                DrumVoice.CYMBAL -> exp(-dt * when (patch.stroke) {
                    1 -> .10
                    2 -> .18
                    3 -> .015
                    else -> .15
                } / noiseDecaySec)
                else -> 1.0
            }
        private var upperGain = 1.0
        private val metalModes = if (style != null && noiseMix > 0.0 && isHatOrCym && patch.voice != DrumVoice.SHAKER) {
            val ratios = plateRatios
            val tuning = Random((if (hatPair) patch.familySeed else patch.seed) xor 0x484154)
            val center = (if (hatPair) baseHz * 1.18 else baseHz * .65 + toneHz * .35).coerceIn(1800.0, 9600.0)
            Array(ratios.size) { i ->
                val detune = 1.0 + (tuning.nextDouble() - .5) * .09
                val q = (if (boomCymbal) 55.0 + 3.0 * modeBaseQ else 32.0 + 108.0 * style.metal) / (1.0 + .14 * i)
                BiquadBandPass(center * ratios[i] * detune, q, renderRate)
            }
        } else null
        private val brush = style == HybridVoicing.JAZZ && (isHatOrCym || isSnare)
        private val openWash = crash || boomCymbal || ((expressive || style == HybridVoicing.BOOM) && patch.voice == DrumVoice.OPEN_HAT)
        private val washStep = 1.0 - exp(-dt / when {
            crash -> .017
            hatPair -> if (patch.stroke == 1) .005 else .014
            else -> .026
        })
        private var wash = if (crash) .24 else if (hatPair) .68 else .53
        private val pedalContact = (renderRate * (.005 + .002 * patch.roughness)).roundToInt()
        private val pedalRelease = pedalContact + (renderRate * (.0028 + .0014 * patch.density)).roundToInt()
        private val pedalLevel = .33 + .22 * vel
        private var bounce = 0.0
        private val bounceStep = exp(-dt / .003)
        private val crashStep = exp(-dt / .006)
        private var crashImpact = if (crash) 1.0 else 0.0
        private val brushStep = 1.0 - exp(-dt / .009)
        private var brushEnv = 0.0

        fun flushDenormals(envFloor: Double) {
            if (filterEnv < envFloor) filterEnv = 0.0
            clapState?.flushDenormals(envFloor)
            if (bounce < envFloor) bounce = 0.0
            if (crashImpact < envFloor) crashImpact = 0.0
        }

        fun updateFilter(tick: Int) {
            if (noiseMix > 1e-4 && filterEnvActive && tick % oversample == 0) {
                val targetCut = (toneHz * VaPitchRatio.at(filterEnvSemi * filterEnv)).coerceIn(120.0, sr * 0.45)
                filterEnv *= filterControlStep
                if (abs(targetCut - lastNoiseCutoff) > 4.0) {
                    noiseSvf.setCutoff(targetCut)
                    lastNoiseCutoff = targetCut
                }
            }
        }

        fun step(
            tick: Int,
            noiseSample: Double,
            whiteFilt: Double,
            layer1: Double,
            noiseEnv: Double,
            impulseEnv: Double
        ): Double {
            if (noiseMix <= 1e-4 || tick < noiseStart || (noiseEnv <= 1e-5 && clapState?.isActive(tick) != true)) return 0.0
            val clapBurstEnv = clapState?.burstEnv(tick, noiseEnv) ?: noiseEnv
            val filteredNoise = when (filterMode) {
                HybridFilterMode.LP -> noiseSvf.process(noiseSample)
                HybridFilterMode.BP -> noiseSvf.processBandPass(noiseSample)
                HybridFilterMode.HP -> noiseSvf.processHighPass(noiseSample)
            }
            val texture = if (wires != null) {
                if (settleWire) wireGain += (1.0 - wireGain) * wireRise
                wires.process(noiseSample, filteredNoise * wireGain, layer1)
            } else if (skinNoise != null) {
                if (dynamic) .69 * filteredNoise + 1.21 * skinNoise.processBandPass(noiseSample)
                else .72 * filteredNoise + .87 * skinNoise.processBandPass(noiseSample)
            } else if (metalModes == null) filteredNoise else {
                var ringing = 0.0
                val strike = filteredNoise + whiteFilt * impulseEnv * .42
                for (i in metalModes.indices) {
                    val band = metalModes[i].process(strike)
                    ringing += if (i < 3) band else band * upperGain
                }
                upperGain *= upperStep
                filteredNoise * (1.0 - metalMix) + ringing * (.95 * metalMix)
            }
            if (brush) brushEnv += brushStep * (1.0 - brushEnv)
            if (openWash) wash += washStep * (1.0 - wash)
            if (pedal) {
                if (tick == pedalContact) bounce = pedalLevel
                if (tick == pedalRelease) bounce += .16 * pedalLevel
                bounce *= bounceStep
            }
            if (crash) crashImpact *= crashStep
            val noiseGain = when {
                crash -> wash + crashImpact * .93
                pedal -> .91 + bounce
                brush -> .18 + .82 * brushEnv
                openWash -> wash
                else -> 1.0
            }
            val secondHand = clapState?.secondHand(tick, handSource, whiteFilt) ?: 0.0
            return (texture * clapBurstEnv * noiseGain + secondHand) * noiseMix
        }
    }

    private fun applyEndAndOnsetFades(
        trimmed: FloatArray,
        sr: Int,
        applyTail: Boolean,
        checkCancelled: () -> Unit
    ): FloatArray {
        // Smooth half-cosine fade-out at end of sample to prevent clicks (skipped for attack splices)
        if (applyTail && trimmed.isNotEmpty()) {
            val fadeLen = minOf(trimmed.size, maxOf((sr * 0.024).roundToInt(), 64))
            val fadeStart = trimmed.size - fadeLen
            val fade = if (sr == OfflineRenderRate.STANDARD) standardFade else highFade
            // A truncated window must still reach zero on unusually short hits.
            if (fadeLen == fade.size) {
                for (i in fade.indices) trimmed[fadeStart + i] *= fade[i]
            } else {
                for (i in 0 until fadeLen) {
                    val index = i * fade.lastIndex / (fadeLen - 1).coerceAtLeast(1)
                    trimmed[fadeStart + i] *= fade[index]
                }
            }
            trimmed[trimmed.lastIndex] = 0f
        }
        checkCancelled()
        if (trimmed.isNotEmpty()) {
            val onsetFrames = minOf(trimmed.size / 2, (sr * 0.00025).roundToInt().coerceAtLeast(1))
            for (i in 0 until onsetFrames) {
                val w = 0.5f * (1f - cos(PI * i / onsetFrames.toDouble()).toFloat())
                trimmed[i] *= w
            }
            trimmed[0] = 0f
        }
        return trimmed
    }

    private class HybridNoiseGen(
        patch: HybridDrumPatch,
        seed: Long,
        renderRate: Int,
        rateRatio: Double,
        private val noiseRateComp: Double,
        toneHz: Double,
        decaySec: Double,
        clampLfsr: Boolean,
        private val surface: SurfaceNoise?
    ) {
        private val rng = FastAudioRng(seed * SEED_MIX + 17L)
        private val textureSource = ExcitationNoise.forRender(seed xor 0x485942L, renderRate)
        private val contact = ContactNoise.forVoice(patch.voice, renderRate, patch.baseHz.toDouble(), decaySec)
        private var lfsr = (patch.seed xor 0x5A3D).let { if (it == 0) 0xACE1 else it }.let {
            if (clampLfsr) (it and 0x7fff).coerceAtLeast(1) else it
        }
        private val lfsrClockStep = ((4500.0 + toneHz * 0.72).coerceIn(4500.0, 18000.0) / renderRate).coerceIn(0.01, 1.0)
        private var lfsrPhase = 1.0
        private var lfsrHeld = 0.72
        private val pkPole0 = poleAtRenderRate(0.997, rateRatio)
        private val pkPole1 = poleAtRenderRate(0.985, rateRatio)
        private val pkPole2 = poleAtRenderRate(0.950, rateRatio)
        private val pkGain0 = (1.0 - pkPole0) * 9.67
        private val pkGain1 = (1.0 - pkPole1) * 2.13
        private val pkGain2 = (1.0 - pkPole2) * 0.96
        private val brownAlpha = 1.0 - exp(-TWO_PI * 260.0 / renderRate)
        private var pk0 = 0.0
        private var pk1 = 0.0
        private var pk2 = 0.0
        private var brown = 0.0

        fun nextWhite(): Double = textureSource?.next() ?: (rng.nextSignedDouble() * noiseRateComp)

        fun nextColored(mode: HybridNoiseMode, whiteFilt: Double, tick: Int): Double {
            val rawTexture = when (mode) {
                HybridNoiseMode.WHITE -> whiteFilt
                HybridNoiseMode.PINK -> {
                    pk0 = pkPole0 * pk0 + whiteFilt * pkGain0
                    pk1 = pkPole1 * pk1 + whiteFilt * pkGain1
                    pk2 = pkPole2 * pk2 + whiteFilt * pkGain2
                    (pk0 + pk1 + pk2 + whiteFilt * 0.05) * 1.45
                }
                HybridNoiseMode.BROWN -> {
                    brown += brownAlpha * (whiteFilt - brown)
                    brown * 4.0
                }
                HybridNoiseMode.BLUE, HybridNoiseMode.VIOLET, HybridNoiseMode.METAL,
                HybridNoiseMode.GRAIN -> checkNotNull(surface).color(mode, whiteFilt, tick)
                HybridNoiseMode.LFSR -> {
                    lfsrPhase += lfsrClockStep
                    if (lfsrPhase >= 1.0) {
                        lfsrPhase -= floor(lfsrPhase)
                        val bit = ((lfsr shr 0) xor (lfsr shr 1)) and 1
                        lfsr = (lfsr ushr 1) or (bit shl 14)
                        lfsrHeld = if ((lfsr and 1) != 0) 0.72 else -0.72
                    }
                    lfsrHeld
                }
            }
            val moving = surface?.move(rawTexture, tick) ?: rawTexture
            return contact?.process(moving) ?: moving
        }
    }

    private class HybridModalBank(
        patch: HybridDrumPatch,
        style: HybridVoicing?,
        isSnare: Boolean,
        isHatOrCym: Boolean,
        baseHz: Double,
        toneHz: Double,
        modeBaseQ: Double,
        renderRate: Int
    ) {
        private val modeRatios = when {
            style == HybridVoicing.AMA && patch.voice == DrumVoice.TOM -> logModes
            style == HybridVoicing.EBM -> industrialModes
            style == HybridVoicing.DUB -> dubModes
            style == HybridVoicing.JAZZ && isSnare -> jazzModes
            else -> when (patch.voice) {
                DrumVoice.SNARE, DrumVoice.RIMSHOT -> shellModes
                DrumVoice.COWBELL, DrumVoice.CYMBAL, DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> plateModes
                else -> defaultModes
            }
        }
        private companion object {
            val logModes = doubleArrayOf(1.0, 1.99, 2.98, 4.12)
            val industrialModes = doubleArrayOf(1.0, 1.31, 2.71, 4.33)
            val dubModes = doubleArrayOf(1.0, 1.5, 2.0, 3.0)
            val jazzModes = doubleArrayOf(1.0, 1.61, 2.27, 2.65)
            val shellModes = doubleArrayOf(1.0, 1.59, 2.14, 2.89)
            val plateModes = doubleArrayOf(1.0, 1.47, 2.09, 3.17)
            val defaultModes = doubleArrayOf(1.0, 1.41, 1.98, 2.71)
            val modeWeights = DoubleArray(4) { 1.0 / (1.0 + it * .55) }
        }
        private val modeFilters: Array<BiquadBandPass> = Array(modeWeights.size) { m ->
            val mf = (baseHz * modeRatios[m]).coerceIn(40.0, renderRate * 0.42)
            BiquadBandPass(mf, modeBaseQ / (1.0 + m * 0.35), renderRate)
        }
        private val exactCombDelay = (renderRate / baseHz.coerceIn(60.0, 2400.0)).coerceIn(4.0, (renderRate / 60.0).coerceAtLeast(4096.0))
        private val combIntDelay = floor(exactCombDelay).toInt()
        private val combFrac = exactCombDelay - combIntDelay
        private val combBufLen = ceil(exactCombDelay).toInt() + 2
        private val combBuf = if (patch.combMix > 0f) DoubleArray(combBufLen) else null
        private var combIdx = 0
        private var combDampLp = 0.0
        private val combDampAlpha = 1.0 - exp(-TWO_PI * (toneHz * 0.9).coerceIn(800.0, 14000.0) / renderRate)
        private val combFb = (0.35 + patch.combMix * 0.48).coerceIn(0.2, 0.88)
        private val effectiveCombMix = if (isHatOrCym) patch.combMix.toDouble() * 0.12 else patch.combMix.toDouble()
        private val strikeTicks = maxOf(8, (0.0012 * renderRate).roundToInt())

        fun step(tick: Int, whiteFilt: Double, bodySource: ExcitationNoise?, impulseEnv: Double): Double {
            val strikePulse = if (tick < strikeTicks) SynthAudioCommon.fastSinRad(TWO_PI * tick.toDouble() / strikeTicks) else 0.0
            val excite = ((bodySource?.next() ?: whiteFilt) * 0.55 + strikePulse * 0.75) * impulseEnv
            var sum = 0.0
            for (m in modeFilters.indices) {
                sum += modeFilters[m].process(excite) * modeWeights[m]
            }
            if (combBuf == null) return sum * .72
            var r0 = combIdx - combIntDelay
            if (r0 < 0) r0 += combBufLen
            var r1 = r0 - 1
            if (r1 < 0) r1 += combBufLen
            val cOut = combBuf[r0] * (1.0 - combFrac) + combBuf[r1] * combFrac
            combDampLp += combDampAlpha * (cOut - combDampLp)
            combBuf[combIdx] = (excite * 0.42 + combDampLp * combFb).coerceIn(-2.5, 2.5)
            combIdx = if (combIdx + 1 == combBufLen) 0 else combIdx + 1
            return sum * 0.72 + cOut * effectiveCombMix * 0.48
        }
    }

    private class HybridClapState(
        patch: HybridDrumPatch,
        style: HybridVoicing?,
        expressive: Boolean,
        clapMs: Double,
        private val clapCount: Int,
        delaySamples: Int,
        toneHz: Double,
        renderRate: Int,
        dt: Double
    ) {
        private val clapSpacingTicks = (clapMs * .001 * renderRate).roundToInt().coerceAtLeast(1)
        private val clapTailStartTick = clapCount * clapSpacingTicks
        private val clapBurstDecayStep = exp(-dt / 0.0085)
        private val clapBurstRiseStep = exp(-dt / 0.00035)
        private var lastClapBurst = -1
        private var clapBurstAmp = 1.0
        private var clapBurstRise = 1.0
        private val delayedClap = if (style != null) delaySamples / 2 else 0
        val releaseStart = clapTailStartTick + delayedClap
        private val clapGain = if (style != null) {
            val hand = Random(patch.seed xor 0x434C50)
            doubleArrayOf(.86, .48 + hand.nextDouble() * .23, .79 + hand.nextDouble() * .21)
        } else null
        private val handFilter = if (style != null) {
            ResonantSvf((toneHz * .63).coerceIn(300.0, 9000.0), .87, renderRate)
        } else null
        private val spread = if (expressive) .24 + .42 * patch.roughness else .48
        private val handSpacing = if (expressive)
            (clapSpacingTicks * (1.0 + .09 * (patch.density - .5))).roundToInt().coerceAtLeast(1)
        else clapSpacingTicks
        private val handDelay = delayedClap + (clapSpacingTicks * spread).roundToInt()
        private val handStep = exp(-dt / if (expressive) .007 + .007 * patch.density else .013)
        private var handEnv = 0.0
        private var handIndex = 0
        private var nextHand = handDelay
        private val handSkew = if (expressive) (handSpacing * .08 * patch.roughness).roundToInt() else 0

        fun flushDenormals(envFloor: Double) {
            if (handEnv < envFloor) handEnv = 0.0
        }

        fun isActive(tick: Int): Boolean = handEnv > 1e-5 || (handFilter != null && handIndex < clapCount) || tick < releaseStart

        fun burstEnv(tick: Int, noiseEnv: Double): Double {
            val clapTick = (tick - delayedClap).coerceAtLeast(0)
            val burstIdx = clapTick / clapSpacingTicks
            return if (burstIdx < clapCount) {
                if (burstIdx != lastClapBurst) {
                    lastClapBurst = burstIdx
                    clapBurstAmp = 1.0
                    clapBurstRise = 1.0
                }
                val v = clapBurstAmp * (1.0 - clapBurstRise) * (clapGain?.getOrNull(burstIdx) ?: 0.92)
                clapBurstAmp *= clapBurstDecayStep
                clapBurstRise *= clapBurstRiseStep
                v
            } else {
                noiseEnv * 0.85
            }
        }

        fun secondHand(tick: Int, handSource: ExcitationNoise?, whiteFilt: Double): Double {
            val filter = handFilter ?: return 0.0
            if (tick < handDelay) return 0.0
            if (handIndex < clapCount && tick >= nextHand) {
                handEnv = .64
                handIndex++
                nextHand = handDelay + handIndex * handSpacing + if (handIndex % 2 == 1) handSkew else 0
            }
            handEnv *= handStep
            return filter.processBandPass(handSource?.next() ?: whiteFilt) * handEnv
        }

    }

    private class HybridClockDrive(
        patch: HybridDrumPatch,
        style: HybridVoicing?,
        grit: Double,
        private val isKick: Boolean,
        renderRate: Int
    ) {
        private val minClock = patch.sampleRateReductionHz.toDouble()
        private val effClockHz = when (style) {
            HybridVoicing.IDM -> minClock
            else -> if (grit > 0.08) 48000.0 - grit * (48000.0 - minClock) else 48000.0
        }
        private val clockWet = when (style) {
            HybridVoicing.GRIME, HybridVoicing.DUST -> 0.0
            HybridVoicing.IDM -> (grit * 1.25).coerceIn(0.0, .92)
            else -> ((25500.0 - effClockHz) / 4000.0).coerceIn(0.0, 1.0) * ((grit - 0.10) / 0.25).coerceIn(0.0, 1.0)
        }
        private val clockStep = (effClockHz / renderRate).coerceIn(0.04, 1.0)
        private var clockPhase = 1.0
        private var heldUpper = 0.0
        private val subSplitAlpha = 1.0 - exp(-TWO_PI * 95.0 / renderRate)
        private var subSplitLp = 0.0
        private val hardBlend = ((grit - 0.60) / 0.40).coerceIn(0.0, 1.0)

        fun process(summed: Double): Double {
            val clocked = if (clockWet > 0.001) {
                val cleanSub: Double
                val upper: Double
                if (isKick) {
                    subSplitLp += subSplitAlpha * (summed - subSplitLp)
                    cleanSub = subSplitLp
                    upper = summed - cleanSub
                } else {
                    cleanSub = 0.0
                    upper = summed
                }
                clockPhase += clockStep
                if (clockPhase >= 1.0) {
                    clockPhase -= floor(clockPhase)
                    heldUpper = upper
                }
                cleanSub + upper * (1.0 - clockWet) + heldUpper * clockWet
            } else summed

            return if (hardBlend > 0.001) {
                val driven = clocked * (1.0 + hardBlend * 1.45)
                val hardShaped = FastDspMath.fastTanh(driven + 0.14 * hardBlend * driven * driven) / 1.06
                clocked * (1.0 - hardBlend * 0.40) + hardShaped * (hardBlend * 0.40)
            } else clocked
        }
    }

    private fun polyBlep(t: Double, dt: Double): Double = when {
        dt <= 0.0 -> 0.0
        t < dt -> {
            val x = t / dt
            x + x - x * x - 1.0
        }
        t > 1.0 - dt -> {
            val x = (t - 1.0) / dt
            x * x + x + x + 1.0
        }
        else -> 0.0
    }

    /** Minimal zero-alloc biquad band-pass for Layer 1 compact 4-mode resonator bank with energy compensation. */
    private class BiquadBandPass(freqHz: Double, q: Double, sampleRate: Int) {
        private val b0: Double
        private val b2: Double
        private val a1: Double
        private val a2: Double
        private val gainComp: Double
        private var z1 = 0.0
        private var z2 = 0.0

        init {
            val safeQ = q.coerceIn(0.5, 250.0)
            val w0 = TWO_PI * freqHz.coerceIn(20.0, sampleRate * 0.45) / sampleRate
            val alpha = sin(w0) / (2.0 * safeQ)
            val cosW0 = cos(w0)
            val a0 = 1.0 + alpha
            b0 = alpha / a0
            b2 = -alpha / a0
            a1 = (-2.0 * cosW0) / a0
            a2 = (1.0 - alpha) / a0
            val w0Ref = TWO_PI * freqHz.coerceIn(20.0, 96000.0 * 0.45) / 96000.0
            gainComp = (0.09 / kotlin.math.sqrt((w0Ref / safeQ).coerceAtLeast(1e-5))).coerceIn(0.5, 10.0)
        }

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = -a1 * y + z2
            z2 = b2 * x - a2 * y
            if (!y.isFinite()) {
                z1 = 0.0; z2 = 0.0; return 0.0
            }
            return (y * gainComp).coerceIn(-4.0, 4.0)
        }
    }

    private fun noteHz(midiNote: Int): Float = (440.0 * 2.0.pow((midiNote - 69) / 12.0)).toFloat()

    private fun tailWindow(rate: Int): FloatArray {
        val n = (rate * .024).roundToInt()
        return FloatArray(n) { (.5 * (1.0 + cos(PI * it / n))).toFloat() }
    }
    private val standardFade by lazy { tailWindow(OfflineRenderRate.STANDARD) }
    private val highFade by lazy { tailWindow(OfflineRenderRate.HIGH) }

    /** Generates a cohesive 16-pad kit tailored to [HybridDrumGenre]. */
    fun generateRandomHybridKit(
        genre: HybridDrumGenre,
        rootNote: Int,
        scale: MusicalScale,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = emptySet(),
        checkCancelled: () -> Unit = {}
    ): List<KitPad> = generateAtTempo(genre, rootNote, scale, random, activePadIndices, null, checkCancelled = checkCancelled)

    fun generateAtTempo(
        genre: HybridDrumGenre,
        rootNote: Int,
        scale: MusicalScale,
        random: Random,
        activePadIndices: Set<Int>,
        tempo: Int?,
        varyStrikes: Boolean = true,
        locked: Map<Int, KitPad> = emptyMap(),
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val target = resolveGenre(genre, random)
        val style = HybridVoicing.entries.single { it.genre == target }
        val bpm = tempo ?: target.suggestedBpm()
        val kitClock = when (target) {
            HybridDrumGenre.SP1200_GRIME, HybridDrumGenre.DUSTY_LOFI -> {
                random.nextFloat() // Preserve the seeded sequence for the remaining patch parameters.
                48000f
            }
            HybridDrumGenre.BOOM_BAP_NY -> 23500f + random.nextFloat() * 5500f
            HybridDrumGenre.JUNGLE_BREAK -> 24000f + random.nextFloat() * 8000f
            HybridDrumGenre.INDUSTRIAL_EBM -> 14000f + random.nextFloat() * 9000f
            HybridDrumGenre.IDM_GLITCH -> 12000f + random.nextFloat() * 16000f
            HybridDrumGenre.HOODTRAP_JERSEY -> 32000f + random.nextFloat() * 12000f
            HybridDrumGenre.DRILL -> 36000f + random.nextFloat() * 10000f
            HybridDrumGenre.BAILE_FUNK -> 29000f + random.nextFloat() * 12000f
            HybridDrumGenre.SHATTA_BOUYON -> 34000f + random.nextFloat() * 10000f
            HybridDrumGenre.PLUGGNB_RAGE -> 38000f + random.nextFloat() * 10000f
            else -> 28000f + random.nextFloat() * 14000f
        }
        val kitGrit = when (target) {
            HybridDrumGenre.NEO_SOUL -> .09f + random.nextFloat() * .11f
            HybridDrumGenre.BIG_BEAT -> .43f + random.nextFloat() * .15f
            HybridDrumGenre.SP1200_GRIME -> 0.50f + random.nextFloat() * 0.28f
            HybridDrumGenre.INDUSTRIAL_EBM -> 0.65f + random.nextFloat() * 0.30f
            HybridDrumGenre.BOOM_BAP_NY, HybridDrumGenre.DUSTY_LOFI -> 0.28f + random.nextFloat() * 0.22f
            HybridDrumGenre.TRAP_PHONK -> 0.38f + random.nextFloat() * 0.26f
            HybridDrumGenre.HOODTRAP_JERSEY -> 0.48f + random.nextFloat() * 0.24f
            HybridDrumGenre.DRILL -> 0.40f + random.nextFloat() * 0.22f
            HybridDrumGenre.BAILE_FUNK -> 0.46f + random.nextFloat() * 0.22f
            HybridDrumGenre.SHATTA_BOUYON -> 0.36f + random.nextFloat() * 0.18f
            HybridDrumGenre.PLUGGNB_RAGE -> 0.56f + random.nextFloat() * 0.24f
            HybridDrumGenre.JUNGLE_BREAK -> 0.32f + random.nextFloat() * 0.22f
            else -> 0.14f + random.nextFloat() * 0.18f
        }
        // Per-voice timing is set by HybridVoicing after the kit is drawn.
        val fmBoost = when (target) {
            HybridDrumGenre.NEO_SOUL -> .58f
            HybridDrumGenre.BIG_BEAT -> 1.24f
            HybridDrumGenre.INDUSTRIAL_EBM, HybridDrumGenre.IDM_GLITCH -> 1.75f
            HybridDrumGenre.ELECTRO_DETROIT, HybridDrumGenre.UK_GARAGE -> 1.35f
            HybridDrumGenre.DRILL -> 1.25f
            HybridDrumGenre.HOODTRAP_JERSEY -> 1.10f
            HybridDrumGenre.BAILE_FUNK -> 1.18f
            HybridDrumGenre.SHATTA_BOUYON -> 1.05f
            HybridDrumGenre.PLUGGNB_RAGE -> 1.38f
            HybridDrumGenre.DUSTY_LOFI, HybridDrumGenre.JAZZ_HOP -> 0.65f
            else -> 1.0f
        }
        val pocketDelay = when (target) {
            HybridDrumGenre.NEO_SOUL -> 5.2f
            HybridDrumGenre.BIG_BEAT -> 1.7f
            HybridDrumGenre.BOOM_BAP_NY, HybridDrumGenre.DUSTY_LOFI, HybridDrumGenre.JAZZ_HOP -> 4.5f
            HybridDrumGenre.SP1200_GRIME, HybridDrumGenre.AMAPIANO_SHATTA -> 3.0f
            HybridDrumGenre.HOODTRAP_JERSEY, HybridDrumGenre.DRILL -> 0.6f
            HybridDrumGenre.BAILE_FUNK, HybridDrumGenre.SHATTA_BOUYON -> 0.9f
            HybridDrumGenre.PLUGGNB_RAGE -> 0.4f
            else -> 0.8f
        }
        val kickBodyMode = when (target) {
            HybridDrumGenre.BIG_BEAT -> HybridBodyMode.VA_TRI
            HybridDrumGenre.INDUSTRIAL_EBM -> HybridBodyMode.VA_SAW
            HybridDrumGenre.SP1200_GRIME, HybridDrumGenre.ELECTRO_DETROIT, HybridDrumGenre.HOODTRAP_JERSEY, HybridDrumGenre.BAILE_FUNK, HybridDrumGenre.PLUGGNB_RAGE -> HybridBodyMode.VA_TRI
            else -> HybridBodyMode.VA_SINE
        }


        // Fold into the kit octave, then transpose by whole octaves to preserve scale degrees.
        val root = 36 + Math.floorMod(rootNote, 12)
        val scaleNotes = scale.generateNotes(root, 8)
        // Keep the tonal percussion in key without consuming the kit's random stream.
        val degrees = when (style) {
            HybridVoicing.SOUL -> 2 to 6
            HybridVoicing.BIG -> 3 to 5
            HybridVoicing.DUB, HybridVoicing.AMA -> 4 to 0
            HybridVoicing.JAZZ, HybridVoicing.DUST -> 6 to 3
            HybridVoicing.IDM, HybridVoicing.EBM -> 7 to 1
            HybridVoicing.UKG, HybridVoicing.JUNGLE -> 5 to 2
            HybridVoicing.DETROIT, HybridVoicing.PHONK, HybridVoicing.HOODTRAP -> 3 to 0
            HybridVoicing.DRILL -> 5 to 1
            HybridVoicing.BAILE -> 3 to 6
            HybridVoicing.SHATTA -> 4 to 2
            HybridVoicing.RAGE -> 2 to 5
            HybridVoicing.GRIME, HybridVoicing.BOOM -> 4 to 1
        }

        // Draw in the same position as the other kit parameters, so partial rolls stay deterministic.
        fun decay(ms: Int) = ms * (.97f + random.nextFloat() * .06f)

        fun makePatch(
            voice: DrumVoice,
            hz: Float,
            decayMs: Float,
            toneHz: Float,
            bodyMode: HybridBodyMode,
            transientMode: HybridTransientMode,
            noiseMode: HybridNoiseMode,
            filterMode: HybridFilterMode,
            bodyMix: Float,
            attackMix: Float,
            noiseMix: Float,
            pitchEnvSemis: Float = 0f,
            fmRatio: Float = 2.71f,
            fmIndex: Float = 2.5f,
            noiseDecayRatio: Float = 1.0f,
            microDelayMs: Float = 0f,
            filterQ: Float = 1.1f,
            modalQ: Float = 26f,
            combMix: Float = 0.25f
        ): HybridDrumPatch = HybridDrumPatch(
            voice = voice,
            baseHz = hz,
            decayMs = decayMs,
            toneHz = toneHz,
            bodyMode = bodyMode,
            bodyMix = bodyMix,
            pitchEnvSemis = pitchEnvSemis,
            pitchEnvMs = if (voice == DrumVoice.KICK) 12f + random.nextFloat() * 10f else 14f + random.nextFloat() * 12f,
            modalQ = modalQ,
            combMix = if (target == HybridDrumGenre.DUB_TECHNO || target == HybridDrumGenre.INDUSTRIAL_EBM) (combMix + 0.25f).coerceAtMost(0.9f) else combMix,
            transientMode = transientMode,
            attackMix = attackMix,
            fmRatio = (fmRatio * if (target == HybridDrumGenre.IDM_GLITCH) (0.7f + random.nextFloat() * 1.4f) else 1f).coerceIn(0.5f, 9.5f),
            fmIndex = (fmIndex * fmBoost).coerceIn(0f, 10f),
            fmDecayMs = when (voice) {
                DrumVoice.CYMBAL -> 28f + random.nextFloat() * 20f
                DrumVoice.OPEN_HAT -> 18f + random.nextFloat() * 12f
                else -> 10f + random.nextFloat() * 16f
            },
            noiseMode = noiseMode,
            filterMode = filterMode,
            filterQ = if (target == HybridDrumGenre.DUB_TECHNO) (filterQ + 1.2f).coerceAtMost(5.5f) else filterQ,
            noiseMix = noiseMix,
            noiseDecayRatio = noiseDecayRatio,
            microDelayMs = if (voice == DrumVoice.KICK) 0f else (microDelayMs + random.nextFloat() * pocketDelay).coerceIn(0f, 18f),
            grit = (kitGrit + (random.nextFloat() - 0.5f) * 0.10f).coerceIn(0f, 1f),
            sampleRateReductionHz = kitClock,
            level = 0.88f,
            seed = (random.nextLong() and 0x7FFFFFFF).toInt()
        ).validated()

        val kickNoise = if (target == HybridDrumGenre.INDUSTRIAL_EBM) HybridNoiseMode.LFSR else HybridNoiseMode.BROWN
        val hatNoise = when (target) {
            HybridDrumGenre.INDUSTRIAL_EBM, HybridDrumGenre.IDM_GLITCH -> HybridNoiseMode.LFSR
            HybridDrumGenre.DUSTY_LOFI, HybridDrumGenre.JAZZ_HOP -> HybridNoiseMode.PINK
            else -> HybridNoiseMode.WHITE
        }
        // Keep the seeded draw order intact for all the non-snare slots.
        fun snare(hz: Float, ghost: Boolean): HybridDrumPatch {
            val decayMs = decay(style.times.snare)
            val tone = 3800f + random.nextFloat() * 2400f
            val ratio = if (ghost || target == HybridDrumGenre.TRAP_PHONK) 2.71f else 2.71f + random.nextFloat() * .8f
            return makePatch(DrumVoice.SNARE, hz, decayMs, tone, HybridBodyMode.MODAL_COMB,
                HybridTransientMode.HP_CLICK, HybridNoiseMode.WHITE, HybridFilterMode.BP,
                .72f, .54f, .84f, fmRatio = ratio)
        }

        // Keep the kick between C#1 and C2 without detuning C# or D.
        val kickHz = noteHz(if (root == 36) root else root - 12)
        val kick0 = Triple("HYB KICK 1", 0, if (target == HybridDrumGenre.TRAP_PHONK) {
            makePatch(DrumVoice.KICK, kickHz, decay(style.times.kick), 2600f + random.nextFloat() * 1600f, HybridBodyMode.VA_SINE, HybridTransientMode.HP_CLICK, kickNoise, HybridFilterMode.LP, 0.94f, 0.58f, 0.08f, pitchEnvSemis = 26f + random.nextFloat() * 10f)
        } else {
            makePatch(DrumVoice.KICK, kickHz, decay(style.times.kick), 2600f + random.nextFloat() * 2000f, kickBodyMode, HybridTransientMode.HP_CLICK, kickNoise, HybridFilterMode.LP, 0.92f, 0.56f, 0.10f, pitchEnvSemis = 24f + random.nextFloat() * 12f)
        })
        val pad1 = when (target) {
            HybridDrumGenre.AMAPIANO_SHATTA ->
                Triple("HYB LOG DRUM", 0, makePatch(DrumVoice.TOM, noteHz(if (root < 40) root + 12 else root), decay(style.times.tom), 1600f + random.nextFloat() * 900f, HybridBodyMode.MODAL_COMB, HybridTransientMode.HP_CLICK, HybridNoiseMode.BROWN, HybridFilterMode.LP, 0.92f, 0.42f, 0.08f, pitchEnvSemis = 10f, modalQ = 34f, combMix = 0.62f))
            HybridDrumGenre.HOODTRAP_JERSEY ->
                Triple("HYB JERK BD", 0, makePatch(DrumVoice.KICK, 58f + random.nextFloat() * 10f, decay(style.times.kick), 3200f + random.nextFloat() * 1200f, HybridBodyMode.VA_TRI, HybridTransientMode.HP_CLICK, kickNoise, HybridFilterMode.LP, 0.90f, 0.66f, 0.08f, pitchEnvSemis = 28f + random.nextFloat() * 8f))
            HybridDrumGenre.DRILL ->
                Triple("HYB DRILL BD", 0, makePatch(DrumVoice.KICK, 54f + random.nextFloat() * 8f, decay(style.times.kick), 1850f + random.nextFloat() * 900f, HybridBodyMode.VA_SINE, HybridTransientMode.HP_CLICK, kickNoise, HybridFilterMode.LP, 0.94f, 0.62f, 0.06f, pitchEnvSemis = 26f + random.nextFloat() * 8f))
            else ->
                Triple("HYB KNOCK BD", 0, makePatch(DrumVoice.KICK, 58f + random.nextFloat() * 14f, decay(style.times.kick), 2200f + random.nextFloat() * 1600f, HybridBodyMode.VA_TRI, HybridTransientMode.FM_2OP, kickNoise, HybridFilterMode.BP, 0.88f, 0.58f, 0.12f, pitchEnvSemis = 18f + random.nextFloat() * 10f, fmRatio = 2.13f, fmIndex = 2.6f))
        }
        val snareHz = when (target) {
            HybridDrumGenre.NEO_SOUL -> 170f + random.nextFloat() * 32f
            HybridDrumGenre.BIG_BEAT -> 176f + random.nextFloat() * 42f
            HybridDrumGenre.DRILL -> 248f + random.nextFloat() * 40f
            HybridDrumGenre.HOODTRAP_JERSEY -> 195f + random.nextFloat() * 30f
            HybridDrumGenre.TRAP_PHONK -> 200f + random.nextFloat() * 40f
            HybridDrumGenre.BAILE_FUNK -> 212f + random.nextFloat() * 34f
            HybridDrumGenre.SHATTA_BOUYON -> 225f + random.nextFloat() * 32f
            HybridDrumGenre.PLUGGNB_RAGE -> 238f + random.nextFloat() * 36f
            else -> 185f + random.nextFloat() * 45f
        }
        val pad2 = Triple("HYB SNARE", 0, snare(snareHz, ghost = false))
        val pad11 = when (target) {
            HybridDrumGenre.TRAP_PHONK ->
                Triple("HYB PHONK CB", 0, makePatch(DrumVoice.COWBELL, 540f + random.nextFloat() * 40f, decay(style.times.tom), 4800f + random.nextFloat() * 1600f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.LFSR, HybridFilterMode.BP, 0.86f, 0.52f, 0.12f, fmRatio = 1.48f, fmIndex = 4.6f, modalQ = 48f, combMix = 0.55f))
            HybridDrumGenre.DRILL ->
                Triple("HYB DRILL BELL", 0, makePatch(DrumVoice.COWBELL, 1320f + random.nextFloat() * 110f, decay(style.times.tom), 6400f + random.nextFloat() * 1400f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.LFSR, HybridFilterMode.BP, 0.78f, 0.58f, 0.14f, fmRatio = 2.74f, fmIndex = 4.9f, modalQ = 52f, combMix = 0.52f))
            HybridDrumGenre.HOODTRAP_JERSEY ->
                Triple("HYB TRI BELL", 0, makePatch(DrumVoice.COWBELL, 920f + random.nextFloat() * 80f, decay(style.times.tom), 5200f + random.nextFloat() * 1400f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.WHITE, HybridFilterMode.BP, 0.80f, 0.54f, 0.10f, fmRatio = 2.18f, fmIndex = 4.2f, modalQ = 46f, combMix = 0.48f))
            HybridDrumGenre.BAILE_FUNK ->
                Triple("HYB AGOGO CB", 0, makePatch(DrumVoice.COWBELL, 780f + random.nextFloat() * 90f, decay(style.times.tom), 4900f + random.nextFloat() * 1400f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.WHITE, HybridFilterMode.BP, 0.82f, 0.56f, 0.10f, fmRatio = 1.84f, fmIndex = 4.3f, modalQ = 48f, combMix = 0.52f))
            HybridDrumGenre.PLUGGNB_RAGE ->
                Triple("HYB RAGE BELL", 0, makePatch(DrumVoice.COWBELL, 1080f + random.nextFloat() * 120f, decay(style.times.tom), 6200f + random.nextFloat() * 1600f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.LFSR, HybridFilterMode.BP, 0.78f, 0.60f, 0.12f, fmRatio = 2.94f, fmIndex = 5.1f, modalQ = 50f, combMix = 0.50f))
            else ->
                Triple("HYB COW/MET", 0, makePatch(DrumVoice.COWBELL, 540f + random.nextFloat() * 220f, decay(style.times.tom), 4200f + random.nextFloat() * 2000f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.LFSR, HybridFilterMode.BP, 0.80f, 0.54f, 0.14f, fmRatio = 1.41f + random.nextFloat() * 1.1f, fmIndex = 4.2f, modalQ = 46f, combMix = 0.50f))
        }
        val pad12 = if (target == HybridDrumGenre.AMAPIANO_SHATTA) {
            Triple("HYB SHAKER", 0, makePatch(DrumVoice.SHAKER, 5600f + random.nextFloat() * 1800f, decay(style.times.closed), 8400f + random.nextFloat() * 2800f, HybridBodyMode.VA_SINE, HybridTransientMode.HP_CLICK, HybridNoiseMode.PINK, HybridFilterMode.HP, 0.05f, 0.28f, 0.96f, microDelayMs = 2f, noiseDecayRatio = 1.10f, filterQ = 1.5f))
        } else {
            Triple("HYB SHAKER", 0, makePatch(DrumVoice.SHAKER, 5200f + random.nextFloat() * 1800f, decay(style.times.closed), 7200f + random.nextFloat() * 3200f, HybridBodyMode.VA_SINE, HybridTransientMode.HP_CLICK, HybridNoiseMode.PINK, HybridFilterMode.HP, 0.05f, 0.25f, 0.88f, microDelayMs = 2f, noiseDecayRatio = 1.10f, filterQ = 1.3f))
        }

        // Pick two scale tones around a fourth/fifth apart, independent of the kick octave.
        val tomNotes = scale.generateNotes(root, 24)
        val floorNote = when (style) {
            HybridVoicing.BOOM -> 40 + Random(kick0.third.seed xor 0x544F4D).nextInt(10)
            HybridVoicing.PHONK, HybridVoicing.DUB -> 41
            HybridVoicing.HOODTRAP -> 42
            HybridVoicing.GRIME, HybridVoicing.AMA, HybridVoicing.DUST -> 43
            HybridVoicing.DRILL -> 44
            HybridVoicing.JAZZ, HybridVoicing.UKG, HybridVoicing.JUNGLE -> 46
            HybridVoicing.IDM -> 48
            else -> 44
        }
        // Keep the requested scale and choose a nearby degree away from kick unison.
        // Leave the log-drum and clocked voicings on their original notes.
        val separate = SynthesisRenderProfile.current.expressive && style.drive < 2.0 &&
            style != HybridVoicing.AMA && style != HybridVoicing.DUST
        fun heldFrequency(slot: Int, role: DrumVoice): Float? = locked[slot]?.hybridPatch
            ?.takeIf { it.voice == role && it.baseHz.isFinite() && it.baseHz > 0f }?.baseHz
        val kickFundamental = heldFrequency(0, DrumVoice.KICK) ?: kick0.third.baseHz
        val lowTom = tomNotes.minBy { note ->
            val distance = abs(note - floorNote)
            if (separate && distance <= 3 && abs(noteHz(note) - kickFundamental) < kickFundamental * .075f)
                distance + 3 else distance
        }
        // An edited, locked floor tom supersedes the newly generated reference.
        // Select a scale degree for the other tom without modifying the locked sound.
        val heldLow = if (separate) heldFrequency(8, DrumVoice.TOM) else null
        val highTarget = if (heldLow == null) lowTom + 7.0 else
            (69.0 + 12.0 * kotlin.math.log2(heldLow / 440.0) + 7.0).coerceIn(42.0, 76.0)
        val highTom = tomNotes.minBy { abs(it - highTarget) }
        val patches: List<Triple<String, Int, HybridDrumPatch>> = listOf(
            kick0,
            pad1,
            pad2,
            Triple("HYB CLAP", 0, makePatch(DrumVoice.CLAP, 260f + random.nextFloat() * 80f, decay(style.times.clap), 2400f + random.nextFloat() * 1600f, HybridBodyMode.MODAL_COMB, HybridTransientMode.HP_CLICK, HybridNoiseMode.PINK, HybridFilterMode.BP, 0.20f, 0.42f, 0.90f, noiseDecayRatio = 1.15f, microDelayMs = 2f, filterQ = 1.3f)),
            Triple("HYB CH 1", 1, makePatch(DrumVoice.CLOSED_HAT, 4200f + random.nextFloat() * 1800f, decay(style.times.closed), 8200f + random.nextFloat() * 3200f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, hatNoise, HybridFilterMode.HP, 0.22f, 0.62f, 0.78f, fmRatio = 3.17f + random.nextFloat() * 1.8f, fmIndex = 5.2f, noiseDecayRatio = 0.85f)),
            Triple("HYB PEDAL HH", 1, makePatch(DrumVoice.CLOSED_HAT, 3400f + random.nextFloat() * 1400f, decay(style.times.closed), 6200f + random.nextFloat() * 2400f, HybridBodyMode.VA_SAW, HybridTransientMode.HP_CLICK, HybridNoiseMode.PINK, HybridFilterMode.BP, 0.16f, 0.44f, 0.72f, noiseDecayRatio = 0.88f)),
            Triple("HYB OPEN HAT", 1, makePatch(DrumVoice.OPEN_HAT, 4600f + random.nextFloat() * 1800f, decay(style.times.open), 9200f + random.nextFloat() * 3600f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, hatNoise, HybridFilterMode.HP, 0.24f, 0.72f, 0.82f, fmRatio = 4.07f + random.nextFloat() * 1.6f, fmIndex = 5.8f, noiseDecayRatio = 1.15f)),
            Triple("HYB RIM SNAP", 0, makePatch(DrumVoice.RIMSHOT, 440f + random.nextFloat() * 180f, decay(style.times.rim), 3400f + random.nextFloat() * 1800f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.WHITE, HybridFilterMode.BP, 0.82f, 0.60f, 0.24f, fmRatio = 1.63f + random.nextFloat() * 0.7f, fmIndex = 3.6f, modalQ = 42f)),
            Triple("HYB LOW TOM", 0, makePatch(DrumVoice.TOM, noteHz(lowTom), decay(style.times.tom), 2000f + random.nextFloat() * 1200f, HybridBodyMode.VA_TRI, HybridTransientMode.HP_CLICK, HybridNoiseMode.BROWN, HybridFilterMode.LP, 0.88f, 0.42f, 0.14f, pitchEnvSemis = 12f + random.nextFloat() * 8f)),
            Triple("HYB HIGH TOM", 0, makePatch(DrumVoice.TOM, noteHz(highTom), decay(style.times.tom), 2800f + random.nextFloat() * 1400f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.PINK, HybridFilterMode.BP, 0.84f, 0.42f, 0.16f, pitchEnvSemis = 9f + random.nextFloat() * 6f, fmRatio = 1.93f, modalQ = 28f)),
            Triple("HYB GHOST SN", 0, snare(snareHz * (.991f + random.nextFloat() * .018f), ghost = true)),
            pad11,
            pad12,
            Triple("HYB PERC HIT", 0, makePatch(DrumVoice.PERC, noteHz(scaleNotes[degrees.first] + 24), decay(style.times.tom), 3200f + random.nextFloat() * 2400f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, HybridNoiseMode.BROWN, HybridFilterMode.BP, 0.82f, 0.52f, 0.18f, fmRatio = 2.37f + random.nextFloat() * 1.9f, fmIndex = 3.0f, combMix = 0.42f)),
            Triple("HYB CHOP HIT", 0, makePatch(DrumVoice.PERC, noteHz(scaleNotes[degrees.second] + 24), decay(style.times.snare), 2200f + random.nextFloat() * 1600f, HybridBodyMode.VA_SAW, HybridTransientMode.FM_2OP, HybridNoiseMode.PINK, HybridFilterMode.LP, 0.55f, 0.35f, 0.22f, fmRatio = 1.50f, fmIndex = 1.6f, filterQ = 1.8f)),
            Triple("HYB CYMBAL", 0, makePatch(DrumVoice.CYMBAL, 5000f + random.nextFloat() * 2400f, decay(style.times.cymbal), 8800f + random.nextFloat() * 3400f, HybridBodyMode.MODAL_COMB, HybridTransientMode.FM_2OP, hatNoise, HybridFilterMode.HP, 0.28f, 0.80f, 0.84f, fmRatio = 3.73f + random.nextFloat() * 2.1f, fmIndex = 6.4f, noiseDecayRatio = 1.25f, modalQ = 38f))
        )

        // Assemble the full random recipe first so locks never shift subsequent RNG draws.
        fun anchorSeed(index: Int): Int {
            val original = patches[index].third
            val held = locked[index]?.hybridPatch
            return if (held != null && held.voice == original.voice) held.familySeed else original.seed
        }
        val kickFamilySeed = anchorSeed(0)
        val snareFamilySeed = anchorSeed(2)
        val shell = anchorSeed(8)
        val plate = anchorSeed(4)
        val family = HybridFamily(shell, plate, bpm, style)
        val selected = ArrayList<KitPad>(patches.size)
        patches.forEachIndexed { idx, (name, mg, raw) ->
            checkCancelled()
            val held = locked[idx]
            if (held != null) {
                selected += held
                return@forEachIndexed
            }
            val pairSeed = when (raw.voice) {
                DrumVoice.TOM -> shell
                DrumVoice.KICK -> kickFamilySeed
                DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> plate
                else -> snareFamilySeed
            }
            val shaped = style.shape(raw, idx, bpm, pairSeed)
            val patch = if (SynthesisRenderProfile.current.expressive) {
                val strike = shaped.articulate(style, idx, pairSeed)
                // Leave the short bass/snare envelope and tuned log drums under style control.
                // Preserve pre-adjustment duration where the reference distance increased.
                val preserveLength = (target == HybridDrumGenre.BIG_BEAT && strike.voice == DrumVoice.OPEN_HAT) ||
                    (target == HybridDrumGenre.BOOM_BAP_NY && strike.voice == DrumVoice.CYMBAL) ||
                    (target == HybridDrumGenre.JUNGLE_BREAK && strike.voice == DrumVoice.CYMBAL)
                val sustain = if (preserveLength) 1f else when (strike.voice) {
                    DrumVoice.TOM -> if (target == HybridDrumGenre.AMAPIANO_SHATTA) 1f else 1.095f
                    DrumVoice.CYMBAL -> 1.09f
                    DrumVoice.OPEN_HAT, DrumVoice.SHAKER -> 1.045f
                    else -> 1f
                }
                val hit = if (sustain == 1f) strike else strike.copy(decayMs = strike.decayMs * sustain).validated()
                // Family voicing keeps the final say on the tempo-dependent Boom Bap limits.
                val voiced = if (varyStrikes) hit.varyHybridStrike(idx, style) else hit
                family.voice(style.referenceTouch(voiced, idx, varyStrikes), idx)
            } else shaped
            val paired = if (SynthesisRenderProfile.current.expressive)
                patch.balancePair(idx, selected) else patch
            var candidate = KitPad(idx, name, ShortArray(0), mg, hybridPatch = paired)
            fun duplicate() = selected.any { candidate.similarHit(it) } ||
                locked.any { (slot, pad) -> slot > idx && candidate.similarHit(pad) }
            if (SynthesisRenderProfile.current.expressive && duplicate()) {
                // Pick the first distinct alternative in patch space. Keep tuning, kit RNG and note roles.
                val brightFirst = ((patch.seed xor idx) and 1) == 0
                // Keep the least crowded candidate if no variant clears every neighbour.
                fun collisions() = selected.count { candidate.similarHit(it) } +
                    locked.count { (slot, pad) -> slot > idx && candidate.similarHit(pad) }
                var best = candidate
                var fewest = collisions()
                for (attempt in 0..2) {
                    val bright = (attempt == 0) == brightFirst
                    val alternative = if (attempt == 2) paired.copy(
                        decayMs = paired.decayMs * .72f,
                        bodyMix = paired.bodyMix * 1.08f,
                        attackMix = paired.attackMix * 1.12f,
                        noiseMix = paired.noiseMix * .76f
                    ).validated() else paired.copy(
                        decayMs = paired.decayMs * if (bright) .80f else .89f,
                        toneHz = paired.toneHz * if (bright) 1.15f else .84f,
                        attackMix = paired.attackMix * if (bright) .86f else 1.07f,
                        noiseMix = paired.noiseMix * if (bright) .93f else .82f
                    ).validated()
                    candidate = candidate.copy(hybridPatch = alternative)
                    val remaining = collisions()
                    if (remaining < fewest) {
                        best = candidate
                        fewest = remaining
                    }
                    if (remaining == 0) break
                }
                candidate = best
            }
            selected += candidate
        }
        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checkCancelled()
            if (pad.padIndex in activePadIndices && pad.padIndex !in locked) {
                pad.copy(pcm = render(checkNotNull(pad.hybridPatch), checkCancelled = checkCancelled))
            } else pad
        }
        return if (activePadIndices.size >= 4) AudioRenderWorkers.mapIndexed(selected, renderPad) else selected.mapIndexed(renderPad)
    }
}
