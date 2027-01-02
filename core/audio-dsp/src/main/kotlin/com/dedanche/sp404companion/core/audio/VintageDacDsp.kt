package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan
import kotlin.math.tanh

/**
 * Shared analog DAC reconstruction, dynamic VCF, EQ voicing,
 * DC-blocking, edge-declicking, and velocity DSP for `[OLD]` hardware sample banks.
 */
object VintageDacDsp {
    data class DacProfile(
        val cutoffHz: Float,
        val envSweepHz: Float = 0f,
        val envDecayMs: Float = 28f,
        val poles: Int = 2,
        val resonance: Float = 0f,
        val drive: Float = 0f,
        val asymmetry: Float = 0f,
        val eqFreqHz: Float = 0f,
        val eqGainDb: Float = 0f,
        val eqQ: Float = 1.0f,
        val tailVcaMs: Float = 0f,
        val expVcaDecayMs: Float = 0f,
        val expVcaHoldMs: Float = 8f
    )

    fun trimLeadingSilence(
        pcm: FloatArray,
        sampleRate: Int,
        threshold: Float = 0.005f,
        minTrimMs: Float = 1.5f
    ): FloatArray {
        val minFrames = (sampleRate * minTrimMs / 1000f).toInt()
        var firstIdx = -1
        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            if (abs(pcm[i]) > threshold) {
                firstIdx = i
                break
            }
        }
        if (firstIdx <= minFrames) return pcm
        val start = (firstIdx - 2).coerceAtLeast(0)
        val out = pcm.copyOfRange(start, pcm.size)
        val fade = minOf(4, out.size)
        for (i in 0 until fade) {
            val w = 0.5f * (1f - cos((PI * (i + 1) / (fade + 1)).toFloat()))
            out[i] *= w
        }
        return out
    }

    fun dcBlockInPlace(pcm: FloatArray, sampleRate: Int, cutoffHz: Float = 18f) {
        if (pcm.size < 2 || sampleRate <= 0) return
        val r = exp(-2.0 * PI * cutoffHz / sampleRate)
        var prevX = 0.0
        var prevY = 0.0
        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            val x = finiteSample(pcm[i])
            val y = x - prevX + r * prevY
            prevX = x
            prevY = y
            pcm[i] = y.toFloat()
        }
    }

    fun applyCosineEdgeFadesInPlace(
        pcm: FloatArray,
        sampleRate: Int,
        attackCheckThreshold: Float = 0.04f,
        attackFadeMs: Float = 0.6f,
        releaseFadeMs: Float = 3.0f
    ) {
        if (pcm.size < 8 || sampleRate <= 0) return
        if (abs(pcm[0]) > attackCheckThreshold) {
            val atkLen = minOf((sampleRate * attackFadeMs / 1000f).roundToInt(), pcm.size / 8)
            for (i in 0 until atkLen) {
                val w = 0.5f * (1f - cos((PI * i / atkLen).toFloat()))
                pcm[i] *= w
            }
        }
        val relLen = minOf((sampleRate * releaseFadeMs / 1000f).roundToInt(), pcm.size / 4)
        if (relLen > 0) {
            val start = pcm.size - relLen
            for (k in 0 until relLen) {
                val w = 0.5f * (1f + cos((PI * (k + 1) / relLen).toFloat()))
                pcm[start + k] *= w
            }
        }
    }

    fun applyDynamicVcfInPlace(
        pcm: FloatArray,
        sampleRate: Int,
        baseCutoffHz: Float,
        envSweepHz: Float,
        envDecayMs: Float,
        poles: Int = 4,
        resonance: Float = 0f
    ) {
        if (envSweepHz <= 1f) {
            applyReconstructionFilterInPlace(pcm, sampleRate, baseCutoffHz, poles, resonance, 0f)
            return
        }
        if (pcm.size < 4 || sampleRate <= 0) return
        val passes = if (poles >= 4) 2 else 1
        val q = (0.7071 + resonance).coerceIn(0.5, 1.4)
        val k = 1.0 / q
        val tauSamples = ((envDecayMs / 1000.0) * sampleRate).coerceAtLeast(1.0)
        val decayCoeff = exp(-1.0 / tauSamples)
        val holdSamples = (0.004 * sampleRate).toInt().coerceIn(0, pcm.size)
        val maxFc = (sampleRate * 0.44).toDouble()
        val baseFc = baseCutoffHz.toDouble().coerceIn(150.0, maxFc)
        val sweepFc = envSweepHz.toDouble().coerceAtLeast(0.0)

        val ic1 = DoubleArray(passes)
        val ic2 = DoubleArray(passes)

        var env = 1.0
        var settled = false
        var g = tan(PI * (baseFc + sweepFc).coerceIn(150.0, maxFc) / sampleRate)
        var a1 = 1.0 / (1.0 + g * (g + k))
        var a2 = g * a1
        var a3 = g * a2

        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            if (i >= holdSamples && !settled) {
                env *= decayCoeff
                if (env < 1e-4) {
                    env = 0.0
                    settled = true
                }
                val fc = (baseFc + sweepFc * env).coerceIn(150.0, maxFc)
                g = tan(PI * fc / sampleRate)
                a1 = 1.0 / (1.0 + g * (g + k))
                a2 = g * a1
                a3 = g * a2
            }
            var s = finiteSample(pcm[i])
            for (p in 0 until passes) {
                val v3 = s - ic2[p]
                val v1 = a1 * ic1[p] + a2 * v3
                val v2 = ic2[p] + a2 * ic1[p] + a3 * v3
                ic1[p] = 2.0 * v1 - ic1[p]
                ic2[p] = 2.0 * v2 - ic2[p]
                s = v2
            }
            pcm[i] = s.toFloat()
        }
    }

    fun applyPeakingEqInPlace(
        pcm: FloatArray,
        sampleRate: Int,
        freqHz: Float,
        gainDb: Float,
        q: Float = 1.0f
    ) {
        if (abs(gainDb) <= 0.05f || freqHz <= 20f || pcm.size < 4 || sampleRate <= 0) return
        val fc = freqHz.coerceIn(40f, sampleRate * 0.42f).toDouble()
        val aAmp = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * fc / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q.coerceIn(0.3f, 4.0f))
        val b0 = 1.0 + alpha * aAmp
        val b1 = -2.0 * cosW0
        val b2 = 1.0 - alpha * aAmp
        val a0 = 1.0 + alpha / aAmp
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha / aAmp

        val nb0 = b0 / a0
        val nb1 = b1 / a0
        val nb2 = b2 / a0
        val na1 = a1 / a0
        val na2 = a2 / a0

        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0
        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            val x0 = finiteSample(pcm[i])
            val y0 = nb0 * x0 + nb1 * x1 + nb2 * x2 - na1 * y1 - na2 * y2
            x2 = x1
            x1 = x0
            y2 = y1
            y1 = y0
            pcm[i] = y0.toFloat()
        }
    }

    fun applyAnalogStageInPlace(pcm: FloatArray, drive: Float, asymmetry: Float) {
        if ((drive <= 0.001f && asymmetry <= 0.001f) || pcm.isEmpty()) return
        val g = 1.0 + drive.coerceIn(0f, 0.6f)
        val asym = asymmetry.coerceIn(0f, 0.08f).toDouble()
        val norm = 1.0 / tanh(g)
        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            val x = finiteSample(pcm[i])
            val shaped = x + asym * x * x
            pcm[i] = (tanh(shaped * g) * norm).toFloat()
        }
    }

    fun applyHardwareVcaDecayInPlace(
        pcm: FloatArray,
        sampleRate: Int,
        decayMs: Float,
        holdMs: Float = 8f
    ) {
        if (pcm.size < 4 || sampleRate <= 0 || !decayMs.isFinite() || decayMs <= 1f) return
        val safeHoldMs = if (holdMs.isFinite()) holdMs.coerceAtLeast(0f) else 0f
        val holdSamples = ((safeHoldMs / 1000f) * sampleRate).toInt().coerceAtMost(pcm.size)
        val tauSamples = ((decayMs / 1000f) * sampleRate).coerceAtLeast(1f)
        val step = exp(-1.0 / tauSamples.toDouble())
        var env = 1.0
        for (i in holdSamples until pcm.size) {
            RenderCancellation.checkpoint(i)
            pcm[i] = (pcm[i] * env).toFloat()
            env *= step
            if (env < 1e-18) env = 0.0
        }
    }

    fun processMachineDacInPlace(
        pcm: FloatArray,
        sampleRate: Int,
        profile: DacProfile
    ) {
        if (pcm.size < 4 || sampleRate <= 0) return
        dcBlockInPlace(pcm, sampleRate)
        if (profile.envSweepHz > 1f) {
            applyDynamicVcfInPlace(
                pcm,
                sampleRate,
                profile.cutoffHz,
                profile.envSweepHz,
                profile.envDecayMs,
                profile.poles,
                profile.resonance
            )
        } else {
            applyReconstructionFilterInPlace(
                pcm,
                sampleRate,
                profile.cutoffHz,
                profile.poles,
                profile.resonance,
                softClipDrive = 0f
            )
        }
        if (abs(profile.eqGainDb) > 0.05f && profile.eqFreqHz > 20f) {
            applyPeakingEqInPlace(pcm, sampleRate, profile.eqFreqHz, profile.eqGainDb, profile.eqQ)
        }
        if (profile.drive > 0.001f || profile.asymmetry > 0.001f) {
            applyAnalogStageInPlace(pcm, profile.drive, profile.asymmetry)
            dcBlockInPlace(pcm, sampleRate)
        }
        if (profile.expVcaDecayMs > 1f) {
            applyHardwareVcaDecayInPlace(pcm, sampleRate, profile.expVcaDecayMs, profile.expVcaHoldMs)
        }
        if (profile.tailVcaMs > 1f) {
            applyExponentialTailVcaInPlace(pcm, sampleRate, profile.tailVcaMs)
        }
    }

    fun applyReconstructionFilterInPlace(
        pcm: FloatArray,
        sampleRate: Int,
        cutoffHz: Float,
        poles: Int = 2,
        resonance: Float = 0f,
        softClipDrive: Float = 0f
    ) {
        if (pcm.size < 4 || sampleRate <= 0) return
        val fc = cutoffHz.coerceIn(200f, sampleRate * 0.44f).toDouble()
        val w0 = 2.0 * PI * fc / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val q = (0.7071 + resonance).coerceIn(0.5, 1.4)
        val alpha = sinW0 / (2.0 * q)
        val a0 = 1.0 + alpha
        val b0 = ((1.0 - cosW0) * 0.5) / a0
        val b1 = (1.0 - cosW0) / a0
        val b2 = b0
        val a1 = (-2.0 * cosW0) / a0
        val a2 = (1.0 - alpha) / a0

        val passes = if (poles >= 4) 2 else 1
        repeat(passes) {
            var x1 = 0.0
            var x2 = 0.0
            var y1 = 0.0
            var y2 = 0.0
            for (i in pcm.indices) {
                RenderCancellation.checkpoint(i)
                val x0 = finiteSample(pcm[i])
                val y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
                x2 = x1
                x1 = x0
                y2 = y1
                y1 = y0
                pcm[i] = y0.toFloat()
            }
        }
        if (softClipDrive > 0.001f) {
            val drive = 1.0 + softClipDrive
            val norm = 1.0 / tanh(drive)
            for (i in pcm.indices) {
                RenderCancellation.checkpoint(i)
                pcm[i] = (tanh(pcm[i] * drive) * norm).toFloat()
            }
        }
    }

    fun applyExponentialTailVcaInPlace(pcm: FloatArray, sampleRate: Int, tailFadeMs: Float = 120f) {
        if (pcm.size < 16 || sampleRate <= 0) return
        val len = minOf((sampleRate * tailFadeMs / 1000f).roundToInt(), pcm.size / 3)
        if (len <= 1) return
        val start = pcm.size - len
        for (k in 0 until len) {
            val t = (k + 1).toDouble() / len
            val w = 0.5f * (1f + cos((PI * t).toFloat()))
            pcm[start + k] *= w
        }
    }

    fun applyVelocityInPlace(pcm: FloatArray, sampleRate: Int, velocity: Int) {
        if (velocity >= 127 || pcm.isEmpty() || sampleRate <= 0) return
        if (velocity <= 0) {
            pcm.fill(0f)
            return
        }
        val v = velocity / 127f
        val gain = 0.14f + 0.86f * v * v
        val fc = (3200f + 14_000f * v).coerceIn(500f, sampleRate * 0.44f).toDouble()
        // TPT/bilinear 1-pole LPF for exact cutoff parity across 48 kHz and 96 kHz
        val g = kotlin.math.tan(PI * fc / sampleRate)
        val a = g / (1.0 + g)
        var state = 0.0
        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            val vIn = (finiteSample(pcm[i]) - state) * a
            val lp = vIn + state
            state = lp + vIn
            pcm[i] = (lp * gain).toFloat()
        }
    }

    private fun finiteSample(sample: Float): Double = if (sample.isFinite()) sample.toDouble() else 0.0
}
