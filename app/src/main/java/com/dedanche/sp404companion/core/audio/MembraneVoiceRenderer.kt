package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/** PRC-specific voice refinement. AFR continues using its existing configured membrane receiver. */
internal object MembraneVoiceRenderer {
    private const val RATE = 48000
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

    fun render(patch: MembraneDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray {
        val checked = percussionCancellation(checkCancelled)
        checked()
        val p = patch.validated()
        if (velocity <= 0 || p.level <= 0f) return ShortArray(RATE / 10)
        val renderRate = RATE * 2
        val vel = (velocity.coerceIn(1, 127) / 127.0).pow(.75)
        val decay = p.decayMs * .001 * .34
        val lastRoll = if (p.role == MembranePadRole.MALLET_ROLL) p.rollSpacingMs * .0021 else 0.0
        val wireTau = if (p.wireDecayMs > 0f) p.wireDecayMs * .001 else (decay * .58).coerceAtLeast(.003)
        val tail = PercussionRenderTail(RATE, if (p.wireBuzz > 0f) maxOf(decay, wireTau) else decay, lastRoll)
        val out = ShortArray(tail.maxFrames)
        var used = out.size
        val rng = FastAudioRng(p.seed.toLong() * 2654435761L + 17L)
        val wireRng = FastAudioRng(p.seed.toLong() xor 0x52A96F3471L)
        val rim = p.role == MembranePadRole.RIM_CLICK
        val ratios = if (rim) doubleArrayOf(1.0, 2.756, 5.404, 8.93, 12.1, 16.2, 20.1, 24.0) else DoubleArray(8) {
            RATIOS[it] + (HARMONICS[it] - RATIOS[it]) * p.syahiHarmonic
        }
        val profile = when (p.role) {
            MembranePadRole.TAIKO_BOOM -> doubleArrayOf(1.15, .46, .24, .20, .12, .08, .05, .03)
            MembranePadRole.DEEP_TOM -> doubleArrayOf(1.0, .65, .40, .28, .19, .12, .08, .05)
            MembranePadRole.MID_FRAME -> doubleArrayOf(.85, .76, .55, .40, .30, .20, .14, .09)
            MembranePadRole.SNARE_MEMBRANE -> doubleArrayOf(.65, .62, .46, .31, .22, .15, .10, .07)
            MembranePadRole.HIGH_TABLA -> doubleArrayOf(1.0, .72, .58, .24, .21, .13, .09, .06)
            MembranePadRole.RIM_CLICK -> doubleArrayOf(.70, .42, .24, .13, .07, .035, .02, .01)
            MembranePadRole.MALLET_ROLL -> doubleArrayOf(.95, .56, .32, .24, .16, .10, .06, .04)
        }
        val weights = DoubleArray(8) { i ->
            val radius = p.strikeRadius.toDouble()
            val radial = if (rim) .35 + .65 * abs(cos(PI * radius * (i + 1))) else {
                bessel(ORDERS[i], RATIOS[i] * 2.4048 * radius) / RADIAL_PEAKS[ORDERS[i]]
            }
            profile[i] * radial * (.45 + .55 * p.malletHardness).pow(i * .30) * (.65 + .35 * vel).pow(i * .25)
        }
        val phases = DoubleArray(8) { if (it == 0) 0.0 else rng.nextUnitDouble() }
        val env = DoubleArray(8) { 1.0 }
        val steps = DoubleArray(8) { exp(-1.0 / (renderRate * (decay / DAMPING[it]).coerceAtLeast(.002))) }
        val baseFrequencies = DoubleArray(8) { p.fundamentalHz * ratios[it] }
        val tone = ResonantSvf((p.cutoffHz * (.65 + .35 * vel)).coerceIn(200.0, 16000.0), p.resonanceQ.toDouble(), renderRate)
        val shellRatio = when (p.role) {
            MembranePadRole.TAIKO_BOOM -> .72
            MembranePadRole.DEEP_TOM, MembranePadRole.MALLET_ROLL -> 1.15
            MembranePadRole.MID_FRAME -> 1.80
            MembranePadRole.SNARE_MEMBRANE -> 1.62
            MembranePadRole.HIGH_TABLA -> .92
            MembranePadRole.RIM_CLICK -> 2.70
        }
        val shell = ResonantSvf((p.fundamentalHz * shellRatio).coerceIn(45.0, 4500.0), 2.8, renderRate)
        val wire = ResonantSvf(1600.0 + p.malletHardness * 1500.0, 1.4, renderRate)
        val wireBedBpf = if (p.wireBuzz > 0f) ResonantSvf(2800.0, 1.35, renderRate) else null
        val post = PostChainProcessor(p.drive.toDouble(), p.driveCharacter, p.vintageMode,
            AntiAliasFilter.BUTTERWORTH_IIR, RATE, oversample = 2, subProtect = p.fundamentalHz < 120f)
        val attackFrames = (renderRate * (.0012 + (1.0 - p.malletHardness) * .006)).roundToInt()
        val attack = DoubleArray(attackFrames) { .5 * (1.0 - cos(PI * it / attackFrames)) }
        val bloomTau = if (p.bloomMs > 0f) p.bloomMs * .001 else .022 + p.tensionBloom * .045
        val bloomStep = exp(-1.0 / (renderRate * bloomTau))
        var bloomEnv = 1.0
        var clickEnv = 1.0
        val clickStep = exp(-1.0 / (renderRate * (.0018 + (1.0 - p.malletHardness) * .0045)))
        var wireEnv = 1.0
        val wireStep = exp(-1.0 / (renderRate * wireTau))
        var wireLagEnv = 1.0
        val wireLagStep = exp(-1.0 / (renderRate * 0.0014))
        var rimEnv = 1.0
        val rimStep = exp(-1.0 / (renderRate * .006))
        var clickPhase = 0.0
        val clickInc = p.fundamentalHz * 3.1 / renderRate
        var rimPhase = 0.0
        val rimInc = p.fundamentalHz * 2.7 / renderRate
        var clickLp = 0.0
        val clickAlpha = 1.0 - exp(-2.0 * PI * (1200.0 + 5000.0 * p.malletHardness) * (.65 + .35 * vel) / renderRate)
        // Coupled resonant bottom head doublet on two-headed drums
        val useBottomHead = p.role in setOf(MembranePadRole.TAIKO_BOOM, MembranePadRole.DEEP_TOM, MembranePadRole.SNARE_MEMBRANE)
        var bottomPhase = rng.nextUnitDouble()
        var bottomEnv = if (useBottomHead) 1.0 else 0.0
        val bottomStep = exp(-1.0 / (renderRate * (decay * 0.85).coerceAtLeast(0.015)))
        // Damped 3-tap studio room early-reflection halo
        val roomTap1 = (0.0068 * renderRate).roundToInt().coerceAtLeast(16)
        val roomTap2 = (0.0124 * renderRate).roundToInt().coerceAtLeast(roomTap1 + 8)
        val roomTap3 = (0.0202 * renderRate).roundToInt().coerceAtLeast(roomTap2 + 8)
        val roomMix = if (rim) 0.06 else (0.08 + 0.14 * p.shellResonance).coerceAtMost(0.24)
        val roomBuf = DoubleArray(roomTap3 + 8)
        var roomIdx = 0
        var roomLp = 0.0
        val roomLpAlpha = 1.0 - exp(-2.0 * PI * 5200.0 / renderRate)
        // Humanized roll timing micro-jitter (±1.5 ms) & L/R stick brightness contrast
        val jitterA = ((rng.nextUnitDouble() * 2.0 - 1.0) * 0.0015 * renderRate).roundToInt()
        val jitterB = ((rng.nextUnitDouble() * 2.0 - 1.0) * 0.0015 * renderRate).roundToInt()
        val rollA = ((p.rollSpacingMs * .001 * renderRate).roundToInt() + jitterA).coerceAtLeast(64)
        val rollB = ((lastRoll * renderRate).roundToInt() + jitterB).coerceAtLeast(rollA + 64)
        val rollRamp = (.002 * renderRate).roundToInt()
        val lastRollSample = if (p.role == MembranePadRole.MALLET_ROLL) rollB + rollRamp else -1

        for (n in 0 until out.size * 2) {
            if ((n and 1023) == 0) checked()
            var stickTilt = 1.0
            if (p.role == MembranePadRole.MALLET_ROLL) {
                val inA = n in rollA until rollA + rollRamp
                val inB = n in rollB until rollB + rollRamp
                val force = (if (inA) p.rollStrength.toDouble() else 0.0) +
                    (if (inB) p.rollStrength * .76 else 0.0)
                if (inB) stickTilt = 1.12
                if (force > 0.0) {
                    val increment = force / rollRamp
                    for (i in env.indices) env[i] = (env[i] + increment / (1.0 + i * .15)).coerceAtMost(1.7)
                    clickEnv = (clickEnv + increment * .70 * stickTilt).coerceAtMost(1.4)
                    wireEnv = (wireEnv + increment * .50).coerceAtMost(1.4)
                    bloomEnv = (bloomEnv + increment * .20).coerceAtMost(1.4)
                }
            }
            val pitch = 1.0 + p.bloomDirection * p.tensionBloom * .42 * (.65 + .35 * vel) * bloomEnv
            bloomEnv *= bloomStep
            var body = 0.0
            for (i in phases.indices) {
                if (n > lastRollSample && abs(weights[i]) * env[i] < 1e-8) continue
                val hz = baseFrequencies[i] * pitch
                val atten = ((22000.0 - hz) / 2000.0).coerceIn(0.0, 1.0)
                if (atten > 0.0) {
                    phases[i] += hz / renderRate
                    if (phases[i] >= 1.0) phases[i] -= floor(phases[i])
                    body += SynthAudioCommon.fastSinNorm(phases[i]) * weights[i] * env[i] * atten
                }
                env[i] *= steps[i]
            }
            if (useBottomHead && bottomEnv > 1e-7) {
                bottomPhase += (p.fundamentalHz * 0.972 * pitch) / renderRate
                if (bottomPhase >= 1.0) bottomPhase -= floor(bottomPhase)
                body += SynthAudioCommon.fastSinNorm(bottomPhase) * 0.16 * bottomEnv
                bottomEnv *= bottomStep
            }
            val impact = if (clickEnv > 1e-8 || n <= lastRollSample) {
                clickLp += clickAlpha * (rng.nextSignedDouble() - clickLp)
                clickPhase += clickInc * pitch
                if (clickPhase >= 1.0) clickPhase -= floor(clickPhase)
                (clickLp * .18 + SynthAudioCommon.fastSinNorm(clickPhase) * .55) * clickEnv * p.malletHardness * .52
            } else 0.0
            clickEnv *= clickStep
            val woodenContact = if (rim && rimEnv > 1e-8) {
                rimPhase += rimInc
                if (rimPhase >= 1.0) rimPhase -= floor(rimPhase)
                val value = SynthAudioCommon.fastSinNorm(rimPhase) * rimEnv * .32
                rimEnv *= rimStep
                value
            } else 0.0
            val shellBody = shell.processBandPass(body) * p.shellResonance * .85 * (if (rim) .20 else 1.0)
            val wires = if (p.wireBuzz > 0f && (wireEnv > 1e-8 || n <= lastRollSample)) {
                val wWhite = wireRng.nextSignedDouble()
                val rawWire = wWhite * wireEnv
                val rise = 1.0 - wireLagEnv
                val chatter = if (wireEnv < 0.24) 1.0 + 0.30 * ((0.24 - wireEnv) / 0.24) * maxOf(0.0, wWhite) else 1.0
                val hpW = wire.processHighPass(rawWire)
                val midW = wireBedBpf?.processBandPass(rawWire) ?: 0.0
                (hpW * 0.68 + midW * 0.45) * p.wireBuzz * (0.35 + 0.65 * rise) * (.25 + .75 * abs(body).coerceIn(0.0, 1.0)) * chatter
            } else 0.0
            wireEnv *= wireStep
            wireLagEnv *= wireLagStep
            val onset = if (n < attack.size) attack[n] else 1.0
            val drySource = (body + shellBody + impact + woodenContact + wires) * onset
            val rLen = roomBuf.size
            var t1 = roomIdx - roomTap1; if (t1 < 0) t1 += rLen
            var t2 = roomIdx - roomTap2; if (t2 < 0) t2 += rLen
            var t3 = roomIdx - roomTap3; if (t3 < 0) t3 += rLen
            val erSum = roomBuf[t1] * 0.52 - roomBuf[t2] * 0.34 + roomBuf[t3] * 0.20
            roomLp += roomLpAlpha * (erSum - roomLp)
            roomBuf[roomIdx] = drySource
            if (++roomIdx == rLen) roomIdx = 0
            val source = drySource + roomLp * roomMix
            val frame = n / 2
            if (post.step(n, tone.process(source) * .68, tail.fade(frame) * p.level * vel)) {
                out[frame] = (post.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                if (tail.shouldStop(frame, out[frame])) { used = frame + 1; break }
            }
        }
        checked()
        val result = tail.finish(out, used)
        checked()
        return result
    }
}
