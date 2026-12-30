package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/** PRC-specific voice refinement. AFR continues using its existing configured membrane receiver. */
object MembraneVoiceRenderer {
    private val RATE get() = OfflineRenderRate.current
    private val RATIOS = doubleArrayOf(1.0, 1.593, 2.135, 2.295, 2.652, 2.917, 3.155, 3.599)
    private val ORDERS = intArrayOf(0, 1, 2, 0, 3, 1, 4, 0)
    private val DAMPING = doubleArrayOf(1.0, 1.38, 1.85, 2.15, 2.55, 2.95, 3.40, 3.90)
    private val HARMONICS = doubleArrayOf(1.0, 2.0, 3.0, 3.0, 4.0, 4.0, 5.0, 5.0)
    private val RADIAL_PEAKS = doubleArrayOf(1.0, .582, .487, .435, .400)

    // Evaluated only at setup; unlike a single sine proxy this includes radial nodal circles.
    private fun bessel(order: Int, x: Double): Double {
        var term = 1.0
        for (j in 1..order) term *= x * .5 / j
        var sum = term
        for (k in 1..24) {
            term *= -(x * x * .25) / (k * (k + order))
            sum += term
        }
        return sum
    }

    fun radialModeCoupling(mode: Int, radius: Double, rim: Boolean): Double {
        val r = radius.coerceIn(0.0, 1.0)
        return if (rim) {
            .35 + .65 * abs(cos(PI * r * (mode + 1)))
        } else {
            bessel(ORDERS[mode], RATIOS[mode] * 2.4048 * r) / RADIAL_PEAKS[ORDERS[mode]]
        }
    }

    fun render(patch: MembraneDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray {
        val checked = percussionCancellation(checkCancelled)
        checked()
        val p = patch.validated()
        if (velocity <= 0 || p.level <= 0f) return FloatRenderCapture.silence(RATE / 10)
        return MembraneVoiceSession(p, velocity, checked).render()
    }

    private class MembraneVoiceSession(
        private val p: MembraneDrumPatch,
        velocity: Int,
        private val checked: () -> Unit
    ) {
        private val renderRate = RATE * 2
        private val vel = (velocity.coerceIn(1, 127) / 127.0).pow(.75)
        private val rim = p.role == MembranePadRole.RIM_CLICK
        private val isRoll = p.role == MembranePadRole.MALLET_ROLL
        private val decay = p.decayMs * .001 * (if (rim) .22 else .34)
        private val lastRoll = if (isRoll) p.rollSpacingMs * .0036 else 0.0
        private val wireTau = if (p.wireDecayMs > 0f) p.wireDecayMs * .001 else (decay * .58).coerceAtLeast(.003)
        private val tail = PercussionRenderTail(RATE, if (p.wireBuzz > 0f) maxOf(decay, wireTau) else decay, lastRoll)
        private val rng = FastAudioRng(p.seed.toLong() * 2654435761L + 17L)
        private val chacha = if (p.caribbeanChacha) ChachaCollisions(renderRate.toDouble()) else null
        private val chachaRng = FastAudioRng(p.seed.toLong() xor 0x731F29L)
        private val chachaGourd = if (p.caribbeanChacha) ResonantSvf(p.fundamentalHz.toDouble(), 1.8, renderRate) else null
        private val wireRng = FastAudioRng(p.seed.toLong() xor 0x52A96F3471L)
        private val stickSource = ExcitationNoise.forRender(p.seed.toLong() xor 0x4D454DL, renderRate)
        private val wireSource = ExcitationNoise.forRender(p.seed.toLong() xor 0x57495245L, renderRate)
        private val ratios = p.reference?.ratios ?: if (rim) {
            if (p.driveCharacter == DriveCharacter.WAVEFOLD) {
                doubleArrayOf(1.0, 1.54, 2.38, 3.41, 4.72, 6.18, 7.95, 9.82)
            } else {
                doubleArrayOf(1.0, 2.756, 5.404, 8.93, 12.1, 16.2, 20.1, 24.0)
            }
        } else DoubleArray(8) {
            RATIOS[it] + (HARMONICS[it] - RATIOS[it]) * p.syahiHarmonic
        }
        private val profile = p.reference?.weights ?: when (p.role) {
            MembranePadRole.TAIKO_BOOM -> doubleArrayOf(1.15, .46, .24, .20, .12, .08, .05, .03)
            MembranePadRole.DEEP_TOM -> doubleArrayOf(1.0, .65, .40, .28, .19, .12, .08, .05)
            MembranePadRole.MID_FRAME -> doubleArrayOf(.85, .76, .55, .40, .30, .20, .14, .09)
            MembranePadRole.SNARE_MEMBRANE -> doubleArrayOf(.65, .62, .46, .31, .22, .15, .10, .07)
            MembranePadRole.HIGH_TABLA -> doubleArrayOf(1.0, .72, .58, .24, .21, .13, .09, .06)
            MembranePadRole.RIM_CLICK -> doubleArrayOf(.70, .42, .24, .13, .07, .035, .02, .01)
            MembranePadRole.MALLET_ROLL -> doubleArrayOf(.95, .56, .32, .24, .16, .10, .06, .04)
        }
        private val weights = DoubleArray(8) { i ->
            val radial = radialModeCoupling(i, p.strikeRadius.toDouble(), rim)
            val strikeWeight = if (p.reference != null) radial.coerceIn(-1.0, 1.0) else radial
            profile[i] * strikeWeight * (.45 + .55 * p.malletHardness).pow(i * .30) * (.65 + .35 * vel).pow(i * .25)
        }.also { signed ->
            if (p.reference == null) return@also
            val legacy = DoubleArray(8) { i ->
                val radial = radialModeCoupling(i, p.strikeRadius.toDouble(), rim)
                profile[i] * (.54 + .46 * abs(radial).coerceAtMost(1.0)) *
                    (.45 + .55 * p.malletHardness).pow(i * .30) * (.65 + .35 * vel).pow(i * .25)
            }
            val signedEnergy = signed.sumOf { it * it }
            val legacyEnergy = legacy.sumOf { it * it }
            val signedPeak = signed.sumOf { abs(it) }
            val legacyPeak = legacy.sumOf { abs(it) }
            if (signedEnergy > 0.0 && signedPeak > 0.0) {
                val scale = minOf(
                    sqrt(legacyEnergy / signedEnergy),
                    legacyPeak / signedPeak
                ).coerceIn(0.25, 1.5)
                for (i in signed.indices) signed[i] *= scale
            }
        }
        private val phases = DoubleArray(8) { if (it == 0) 0.0 else rng.nextUnitDouble() }
        private val env = DoubleArray(8) { if (isRoll) 0.62 else 1.0 }
        private val steps = DoubleArray(8) {
            val profileDamping = when {
                rim -> 1.55
                p.reference == MembraneReference.TIMPANI && it > 0 -> 1.35
                else -> 1.0
            }
            exp(-1.0 / (renderRate * (decay / (DAMPING[it] * profileDamping)).coerceAtLeast(.002)))
        }
        private val baseFrequencies = DoubleArray(8) { p.fundamentalHz * ratios[it] }
        private val tone = ResonantSvf((p.cutoffHz * (.65 + .35 * vel)).coerceIn(200.0, 16000.0), p.resonanceQ.toDouble(), renderRate)
        private val shellRatio = when (p.role) {
            MembranePadRole.TAIKO_BOOM -> .72
            MembranePadRole.DEEP_TOM, MembranePadRole.MALLET_ROLL -> 1.15
            MembranePadRole.MID_FRAME -> 1.80
            MembranePadRole.SNARE_MEMBRANE -> 1.62
            MembranePadRole.HIGH_TABLA -> .92
            MembranePadRole.RIM_CLICK -> 2.70
        }
        private val shell = ResonantSvf((p.fundamentalHz * if (p.caribbeanCavity) 0.65 else shellRatio).coerceIn(45.0, 4500.0), if (p.caribbeanCavity) 2.4 else 2.8, renderRate)
        private val wire = ResonantSvf(1600.0 + p.malletHardness * 1500.0, 1.4, renderRate)
        private val wireBedBpf = if (p.wireBuzz > 0f) ResonantSvf(2800.0, 1.35, renderRate) else null
        private val post = PostChainProcessor(
            p.drive.toDouble(), p.driveCharacter, p.vintageMode,
            AntiAliasFilter.BUTTERWORTH_IIR, RATE, oversample = 2, subProtect = p.fundamentalHz < 120f
        ).apply { outputHeadroom = 0.80 }
        private val attackFrames = (renderRate * (.0012 + (1.0 - p.malletHardness) * .006)).roundToInt()
        private val attack = DoubleArray(attackFrames) { .5 * (1.0 - cos(PI * it / attackFrames)) }
        private val bloomTau = if (p.bloomMs > 0f) p.bloomMs * .001 else .022 + p.tensionBloom * .045
        private val bloomStep = exp(-1.0 / (renderRate * bloomTau))
        private var bloomEnv = 1.0
        private var clickEnv = 1.0
        // A soft, broad contact near the centre excites the head for longer.
        private val contactScale = if (!SynthesisRenderProfile.current.expressive || rim) 1.0 else
            1.0 + .16 * (1.0 - p.strikeRadius) * (1.0 - p.malletHardness) - .07 * vel * p.strikeRadius
        private val clickStep = exp(-1.0 / (renderRate * (.0018 + (1.0 - p.malletHardness) * .0045) * contactScale))
        private var wireEnv = 1.0
        private val wireStep = exp(-1.0 / (renderRate * wireTau))
        private var wireLagEnv = 1.0
        private val wireLagStep = exp(-1.0 / (renderRate * 0.0014))
        private var rimEnv = 1.0
        private val rimStep = exp(-1.0 / (renderRate * .006))
        private var clickPhase = 0.0
        private val clickInc = p.fundamentalHz * 3.1 / renderRate
        private var rimPhase = 0.0
        private val rimInc = p.fundamentalHz * 2.7 / renderRate
        private var clickLp = 0.0
        private val clickAlpha = 1.0 - exp(-2.0 * PI * (1200.0 + 5000.0 * p.malletHardness) * (.65 + .35 * vel) / renderRate)
        // Coupled resonant bottom head doublet on two-headed drums
        private val bottomGain = if (p.caribbeanCavity) 0.0 else p.reference?.bottomHeadGain ?: when (p.role) {
            MembranePadRole.TAIKO_BOOM, MembranePadRole.DEEP_TOM, MembranePadRole.SNARE_MEMBRANE -> 0.16
            else -> 0.0
        }
        private var bottomPhase = rng.nextUnitDouble()
        private var bottomEnv = if (bottomGain > 0.0) 1.0 else 0.0
        private val bottomStep = exp(-1.0 / (renderRate * (decay * 0.85).coerceAtLeast(0.015)))
        // Damped 3-tap studio room early-reflection halo
        private val roomTap1 = (0.0068 * renderRate).roundToInt().coerceAtLeast(16)
        private val roomTap2 = (0.0124 * renderRate).roundToInt().coerceAtLeast(roomTap1 + 8)
        private val roomTap3 = (0.0202 * renderRate).roundToInt().coerceAtLeast(roomTap2 + 8)
        private val roomMix = if (rim) 0.06 else (0.08 + 0.14 * p.shellResonance).coerceAtMost(0.24)
        private val roomBuf = DoubleArray(roomTap3 + 8)
        private var roomIdx = 0
        private var roomLp = 0.0
        private val roomLpAlpha = 1.0 - exp(-2.0 * PI * 5200.0 / renderRate)
        // Humanized 4-strike accelerating crescendo roll (1.00 -> 1.90 -> 2.76 -> 3.60) with L/R micro-jitter (±1.5 ms)
        private val rollRamp = (.0022 * renderRate).roundToInt()
        private val rollA: Int
        private val rollB: Int
        private val rollC: Int
        private val rollD: Int
        private val lastRollSample: Int

        init {
            if (isRoll) {
                val jitterA = ((rng.nextUnitDouble() * 2.0 - 1.0) * 0.0015 * renderRate).roundToInt()
                val jitterB = ((rng.nextUnitDouble() * 2.0 - 1.0) * 0.0015 * renderRate).roundToInt()
                val jitterC = ((rng.nextUnitDouble() * 2.0 - 1.0) * 0.0015 * renderRate).roundToInt()
                val jitterD = ((rng.nextUnitDouble() * 2.0 - 1.0) * 0.0015 * renderRate).roundToInt()
                val baseStepSamples = (p.rollSpacingMs * .001 * renderRate).roundToInt().coerceAtLeast(128)
                rollA = (baseStepSamples + jitterA).coerceAtLeast(64)
                rollB = ((baseStepSamples * 1.90).roundToInt() + jitterB).coerceAtLeast(rollA + 64)
                rollC = ((baseStepSamples * 2.76).roundToInt() + jitterC).coerceAtLeast(rollB + 64)
                rollD = ((lastRoll * renderRate).roundToInt() + jitterD).coerceAtLeast(rollC + 64)
                lastRollSample = rollD + rollRamp
            } else {
                rollA = -1
                rollB = -1
                rollC = -1
                rollD = -1
                lastRollSample = -1
            }
        }

        private fun stepRollExcitation(n: Int) {
            if (!isRoll) return
            val inA = n in rollA until rollA + rollRamp
            val inB = n in rollB until rollB + rollRamp
            val inC = n in rollC until rollC + rollRamp
            val inD = n in rollD until rollD + rollRamp
            val force = (if (inA) p.rollStrength * .78 else 0.0) +
                (if (inB) p.rollStrength * .95 else 0.0) +
                (if (inC) p.rollStrength * 1.12 else 0.0) +
                (if (inD) p.rollStrength * 1.32 else 0.0)
            if (force <= 0.0) return
            val stickTilt = if (inB || inD) 1.15 else 1.0
            val increment = force / rollRamp
            for (i in env.indices) env[i] = (env[i] + increment / (1.0 + i * .15)).coerceAtMost(1.85)
            clickEnv = (clickEnv + increment * .88 * stickTilt).coerceAtMost(1.5)
            wireEnv = (wireEnv + increment * .55).coerceAtMost(1.4)
            bloomEnv = (bloomEnv + increment * .28).coerceAtMost(1.4)
        }

        private fun stepBody(n: Int, pitch: Double, pressure: Double): Double {
            var body = 0.0
            for (i in phases.indices) {
                if (n > lastRollSample && abs(weights[i]) * env[i] < 1e-8) continue
                val hz = baseFrequencies[i] * pitch
                val atten = percussionBandGain(hz, RATE)
                phases[i] += hz / renderRate
                if (phases[i] >= 1.0) phases[i] -= floor(phases[i])
                if (atten > 0.0) {
                    body += SynthAudioCommon.fastSinNorm(phases[i]) * weights[i] * env[i] * atten
                }
                env[i] *= steps[i] * if (p.caribbeanHeel) CaribbeanHeel.damping(pressure, i, renderRate.toDouble()) else 1.0
            }
            if (bottomEnv > 1e-7) {
                bottomPhase += (p.fundamentalHz * 0.972 * pitch) / renderRate
                if (bottomPhase >= 1.0) bottomPhase -= floor(bottomPhase)
                body += SynthAudioCommon.fastSinNorm(bottomPhase) * bottomGain * bottomEnv
                bottomEnv *= bottomStep
            }
            return body
        }

        private fun stepImpactAndRim(n: Int, pitch: Double): Double {
            val needNoise = clickEnv > 1e-8 || n <= lastRollSample || (rim && rimEnv > 1e-8)
            if (needNoise) {
                val stick = stickSource?.next() ?: (rng.nextSignedDouble() * kotlin.math.sqrt(renderRate / 96000.0))
                clickLp += clickAlpha * (stick - clickLp)
            }
            val impact = if (clickEnv > 1e-8 || n <= lastRollSample) {
                clickPhase += clickInc * pitch
                if (clickPhase >= 1.0) clickPhase -= floor(clickPhase)
                (clickLp * .18 + SynthAudioCommon.fastSinNorm(clickPhase) * .55) * clickEnv * p.malletHardness * .52
            } else 0.0
            clickEnv *= clickStep
            val woodenContact = if (rim && rimEnv > 1e-8) {
                rimPhase += rimInc
                if (rimPhase >= 1.0) rimPhase -= floor(rimPhase)
                val value = (SynthAudioCommon.fastSinNorm(rimPhase) * 0.58 + clickLp * 0.42) * rimEnv * 0.72
                rimEnv *= rimStep
                value
            } else 0.0
            return impact + woodenContact
        }

        private fun stepWires(n: Int, body: Double): Double {
            val wires = if (p.wireBuzz > 0f && (wireEnv > 1e-8 || n <= lastRollSample)) {
                val wWhite = wireSource?.next() ?: (wireRng.nextSignedDouble() * kotlin.math.sqrt(renderRate / 96000.0))
                val rawWire = wWhite * wireEnv
                val rise = 1.0 - wireLagEnv
                val chatter = if (wireEnv < 0.24) 1.0 + 0.30 * ((0.24 - wireEnv) / 0.24) * maxOf(0.0, wWhite) else 1.0
                val hpW = wire.processHighPass(rawWire)
                val midW = wireBedBpf?.processBandPass(rawWire) ?: 0.0
                (hpW * 0.68 + midW * 0.45) * p.wireBuzz * (0.35 + 0.65 * rise) * (.25 + .75 * abs(body).coerceIn(0.0, 1.0)) * chatter
            } else 0.0
            wireEnv *= wireStep
            wireLagEnv *= wireLagStep
            return wires
        }

        private fun applyRoom(drySource: Double): Double {
            val rLen = roomBuf.size
            var t1 = roomIdx - roomTap1; if (t1 < 0) t1 += rLen
            var t2 = roomIdx - roomTap2; if (t2 < 0) t2 += rLen
            var t3 = roomIdx - roomTap3; if (t3 < 0) t3 += rLen
            val erSum = roomBuf[t1] * 0.52 - roomBuf[t2] * 0.34 + roomBuf[t3] * 0.20
            roomLp += roomLpAlpha * (erSum - roomLp)
            roomBuf[roomIdx] = drySource
            if (++roomIdx == rLen) roomIdx = 0
            return drySource + roomLp * roomMix
        }

        fun render(): ShortArray {
            val out = FloatRenderCapture.shadow(tail.maxFrames)
            var used = tail.maxFrames
            for (n in 0 until tail.maxFrames * 2) {
                RenderCancellation.checkpoint(n)
                if ((n and 1023) == 0) checked()
                stepRollExcitation(n)
                val pressure = if (p.caribbeanHeel) CaribbeanHeel.pressure(n.toDouble() / renderRate, p.decayMs * .001) else 0.0
                val pitch = if (p.caribbeanHeel) 2.0.pow(5.0 * pressure / 12.0) else 1.0 + p.bloomDirection * p.tensionBloom * .42 * (.65 + .35 * vel) * bloomEnv
                bloomEnv *= bloomStep
                val body = stepBody(n, pitch, pressure)
                val impactAndRim = stepImpactAndRim(n, pitch)
                val shellBody = shell.processBandPass(body) * p.shellResonance * .85 * (if (rim) .20 else 1.0)
                val wires = stepWires(n, body)
                val onset = if (n < attack.size) attack[n] else 1.0
                val grainSource = chacha?.let {
                    val arch = sin(PI * (n.toDouble() / (renderRate * p.decayMs * .001)).coerceIn(0.0, 1.0))
                    it.step(if (n < renderRate * p.decayMs * .001) 2200.0 * (0.15 + 0.85 * arch) else 0.0) { chachaRng.nextUnitDouble() }
                    val grain = it.value * exp(-n.toDouble() / (renderRate * decay))
                    grain * .35 + (chachaGourd?.processBandPass(grain) ?: 0.0) * .5
                }
                val source = applyRoom((grainSource ?: (body + shellBody + impactAndRim + wires)) * onset)
                val frame = n / 2
                if (post.step(n, tone.process(source) * .68, tail.fade(frame) * p.level * vel)) {
                    if (out.isNotEmpty()) out[frame] = (post.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (tail.shouldStop(frame, if (out.isNotEmpty()) out[frame] else 0.toShort())) { used = frame + 1; break }
                }
            }
            checked()
            val result = if (FloatRenderCapture.nativeOnly()) {
                FloatRenderCapture.finishNative(used)
                ShortArray(0)
            } else tail.finish(out, used)
            checked()
            return result
        }
    }
}
