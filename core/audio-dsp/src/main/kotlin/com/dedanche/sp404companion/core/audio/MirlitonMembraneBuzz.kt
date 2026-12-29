package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Physical unilateral membrane-rattle model for Balafon mirliton spider-silk
 * and Mbira/Kalimba bottle-cap buzz.
 *
 * The membrane only rattles when acoustic air pressure exceeds a dynamic rim gap,
 * producing pitch-locked unilateral contact harmonics (2f0..6f0), sub-harmonic
 * chaotic flutter near threshold, and a faster HF sizzle decay so the buzz clears
 * naturally into pure fundamental sustain as the bar decays.
 */
internal class MirlitonMembraneBuzz(
    sampleRate: Int,
    fundamentalHz: Double,
    private val buzzAmount: Double,
    private val buzzThreshold: Double,
    seed: Int,
    private val isMbira: Boolean
) {
    private val enabled = buzzAmount > 0.005
    private val dt = 1.0 / sampleRate
    private val rng = Random(seed xor if (isMbira) 0x7F4A7C15 else 0x42555A19)
    private val bodyBpf = if (enabled) {
        val hz = if (isMbira) (920.0 + fundamentalHz * 1.35).coerceIn(780.0, 2600.0)
        else (780.0 + fundamentalHz * 1.45).coerceIn(680.0, 2250.0)
        ResonantSvf(hz, if (isMbira) 1.85 else 1.95, sampleRate)
    } else null
    private val airBpf = if (enabled) {
        val hz = if (isMbira) (2350.0 + fundamentalHz * 1.55).coerceIn(1850.0, 4600.0)
        else (1950.0 + fundamentalHz * 1.65).coerceIn(1650.0, 3800.0)
        ResonantSvf(hz, if (isMbira) 1.35 else 1.40, sampleRate)
    } else null

    private val atkAlpha = 1.0 - exp(-dt / (if (isMbira) 0.0018 else 0.0020))
    private val relAlpha = 1.0 - exp(-dt / (if (isMbira) 0.018 else 0.020))
    // HF sizzle envelope decays ~2.5x faster than body tracking so tail rings pure.
    private val hfRelAlpha = 1.0 - exp(-dt / (if (isMbira) 0.0072 else 0.0080))
    private val noiseAlpha = 1.0 - exp(-2.0 * PI * (if (isMbira) 3600.0 else 3200.0) / sampleRate)
    private val flutterAlpha = 1.0 - exp(-2.0 * PI * (if (isMbira) 38.0 else 34.0) / sampleRate)
    private val noiseRateScale = sqrt(sampleRate / 96000.0)

    // Unilateral membrane state (sample-rate-invariant spring-damper resting near rim).
    private val memOmega = 2.0 * PI * (if (isMbira) 1150.0 else 860.0) * dt
    private val memK = memOmega * memOmega
    private val memDamp = 2.0 * 0.18 * memOmega
    private val idleYDecay = exp(-dt / 0.00050)
    private val idleVDecay = exp(-dt / 0.00025)
    private var memY = 0.0
    private var memV = 0.0

    private var envTrack = 0.0
    private var hfEnv = 0.0
    private var noiseLp = 0.0
    private var flutter = 0.0

    private fun softRect(x: Double): Double {
        val eps = 0.002
        return (0.5 * (x + sqrt(x * x + eps * eps)) - 0.5 * eps).coerceAtLeast(0.0)
    }

    fun step(pressure: Double): Double {
        if (!enabled) return 0.0
        val absP = abs(pressure)
        val alpha = if (absP > envTrack) atkAlpha else relAlpha
        envTrack += alpha * (absP - envTrack)
        val hfAlpha = if (absP > hfEnv) atkAlpha else hfRelAlpha
        hfEnv += hfAlpha * (absP - hfEnv)
        val hfRatio = if (envTrack > 1e-6) (hfEnv / envTrack).coerceIn(0.25, 1.0) else 0.25

        val normTrack = envTrack * (if (isMbira) 2.5 else 2.4)
        val thresh = buzzThreshold * (if (isMbira) 0.50 else 0.52)
        val rawGate = ((normTrack - thresh) / (thresh * 1.15 + 0.05)).coerceIn(0.0, 1.0)

        val gated = if (rawGate <= 1e-4) {
            memY *= idleYDecay
            memV *= idleVDecay
            0.0
        } else {
            flutter += flutterAlpha * (rng.nextDouble(-1.0, 1.0) * noiseRateScale - flutter)
            noiseLp += noiseAlpha * (rng.nextDouble(-1.0, 1.0) * noiseRateScale - noiseLp)
            val normFlutter = (flutter * 18.0).coerceIn(-1.0, 1.0)
            val edgeBlend = ((0.45 - rawGate) / 0.45).coerceIn(0.0, 1.0)
            val edgeChatter = (1.0 - edgeBlend * (0.20 - 0.18 * normFlutter)).coerceIn(0.52, 1.10)
            val gate = rawGate.pow(if (isMbira) 1.50 else 1.55) * edgeChatter

            // Dynamic rim gap + sample-rate-invariant unilateral restitution bounce.
            val rimGap = (if (isMbira) 0.015 else 0.017) + normFlutter * (if (isMbira) 0.008 else 0.009)
            memV += memK * (pressure * 1.8 - memY) - memDamp * memV
            memY += memV
            if (memY < -rimGap) {
                memY = -rimGap
                memV = abs(memV) * (if (isMbira) 0.52 else 0.44)
            }
            memY = memY.coerceIn(-0.45, 0.45)

            val relDisp = pressure + memY * 0.55
            val posSnap = softRect(relDisp - rimGap)
            val negSnap = softRect(-relDisp - rimGap * (if (isMbira) 2.2 else 2.4))
            val contactWave = posSnap - (if (isMbira) 0.35 else 0.32) * negSnap +
                (if (isMbira) 0.58 else 0.55) * (posSnap * posSnap * 5.0)
            val driveGain = (if (isMbira) 10.0 else 9.5) + buzzAmount * 16.0
            val buzzHarm = FastDspMath.fastTanh(contactWave * driveGain)
            val sizzle = noiseLp * absP * (if (isMbira) 0.18 else 0.14) * hfRatio
            (buzzHarm * (0.94 + 0.12 * normFlutter) + sizzle) * gate
        }

        // Always step BPFs so cavity rings out naturally without retaining stale state across ROLL strokes.
        val body = bodyBpf!!.processBandPass(gated)
        val air = airBpf!!.processBandPass(gated) * (0.35 + 0.65 * hfRatio)
        val bodyW = if (isMbira) 0.76 else 0.82
        val airW = 1.0 - bodyW
        val scale = if (isMbira) 1.75 else 1.85
        return (body * bodyW + air * airW) * buzzAmount * scale
    }
}
