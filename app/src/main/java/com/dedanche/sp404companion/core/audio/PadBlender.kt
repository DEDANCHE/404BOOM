package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.math.roundToInt

data class PadBlendConfig(
    val transientGain: Float = 1.0f,
    val bodyGain: Float = 1.0f,
    val crossoverHz: Float = 240f,
    val transientMs: Float = 45f,
    val phaseInvertBody: Boolean = false,
    val colorMode: MasterColorMode = MasterColorMode.CLEAN
)

/**
 * Layers and crossover-blends two [KitPad] sources (Transient/Top + Body/Sub)
 * in Float32 using a phase-aligned LR4 crossover ([CleanSubCrossover]).
 */
object PadBlender {

    fun blendPads(
        transientSource: KitPad,
        bodySource: KitPad,
        config: PadBlendConfig = PadBlendConfig(),
        padIndex: Int = transientSource.padIndex,
        name: String? = null
    ): KitPad {
        val wantStereo = transientSource.stereoPcm != null || bodySource.stereoPcm != null
        val (tRaw, tCh) = transientSource.resolvedPcm(stereo = wantStereo)
        val (bRaw, bCh) = bodySource.resolvedPcm(stereo = wantStereo)

        if (tRaw.isEmpty() && bRaw.isEmpty()) {
            return KitPad(padIndex = padIndex, name = name ?: "EMPTY", pcm = ShortArray(0))
        }
        if (tRaw.isEmpty()) return bodySource.copy(padIndex = padIndex, name = name ?: bodySource.name)
        if (bRaw.isEmpty()) return transientSource.copy(padIndex = padIndex, name = name ?: transientSource.name)

        val channels = if (wantStereo && tCh == 2 && bCh == 2) 2 else 1
        val tFrames = tRaw.size / tCh
        val bFrames = bRaw.size / bCh
        val outFrames = maxOf(tFrames, bFrames)

        val monoFloat: FloatArray
        val stereoShorts: ShortArray?
        if (channels == 2) {
            val tL = FloatArray(outFrames)
            val tR = FloatArray(outFrames)
            val bL = FloatArray(outFrames)
            val bR = FloatArray(outFrames)
            for (f in 0 until tFrames) {
                tL[f] = tRaw[f * 2] / 32768.0f
                tR[f] = tRaw[f * 2 + 1] / 32768.0f
            }
            for (f in 0 until bFrames) {
                bL[f] = bRaw[f * 2] / 32768.0f
                bR[f] = bRaw[f * 2 + 1] / 32768.0f
            }
            val outL = blendMonoFloat(tL, bL, config)
            val outR = blendMonoFloat(tR, bR, config)
            val coloredL = colorAndNormalizeChannel(outL, config.colorMode)
            val coloredR = colorAndNormalizeChannel(outR, config.colorMode)
            val stereo = ShortArray(outFrames * 2)
            monoFloat = FloatArray(outFrames)
            for (f in 0 until outFrames) {
                val l = coloredL[f]
                val r = coloredR[f]
                stereo[f * 2] = (l * 32767.0f).roundToInt().coerceIn(-32767, 32767).toShort()
                stereo[f * 2 + 1] = (r * 32767.0f).roundToInt().coerceIn(-32767, 32767).toShort()
                monoFloat[f] = 0.5f * (l + r)
            }
            stereoShorts = stereo
        } else {
            val (tMonoPcm, _) = transientSource.resolvedPcm(stereo = false)
            val (bMonoPcm, _) = bodySource.resolvedPcm(stereo = false)
            val mFrames = maxOf(tMonoPcm.size, bMonoPcm.size)
            val tF = FloatArray(mFrames)
            val bF = FloatArray(mFrames)
            for (f in tMonoPcm.indices) tF[f] = tMonoPcm[f] / 32768.0f
            for (f in bMonoPcm.indices) bF[f] = bMonoPcm[f] / 32768.0f
            val blended = blendMonoFloat(tF, bF, config)
            monoFloat = colorAndNormalizeChannel(blended, config.colorMode)
            stereoShorts = null
        }

        val monoShorts = ShortArray(monoFloat.size) { i ->
            val v = if (monoFloat[i].isFinite()) monoFloat[i] else 0f
            (v * 32767.0f).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        val blendedName = name?.takeIf { it.isNotBlank() }
            ?: "${transientSource.name.take(8)}+${bodySource.name.take(8)}".take(18)

        return KitPad(
            padIndex = padIndex,
            name = blendedName,
            pcm = monoShorts,
            stereoPcm = stereoShorts,
            muteGroup = bodySource.muteGroup.takeIf { it > 0 } ?: transientSource.muteGroup
        )
    }

    internal fun blendMonoFloat(
        transientCh: FloatArray,
        bodyCh: FloatArray,
        config: PadBlendConfig,
        sampleRate: Int = DrumSynth.SAMPLE_RATE
    ): FloatArray {
        val len = maxOf(transientCh.size, bodyCh.size)
        if (len == 0) return FloatArray(0)
        val useXover = config.crossoverHz.isFinite() && config.crossoverHz > 30f
        val xover = if (useXover) CleanSubCrossover(config.crossoverHz.toDouble(), sampleRate) else null
        val bodyXover = if (useXover) CleanSubCrossover(config.crossoverHz.toDouble(), sampleRate) else null

        val tGain = if (config.transientGain.isFinite()) config.transientGain.coerceIn(0f, 2.5f).toDouble() else 1.0
        val bGainRaw = if (config.bodyGain.isFinite()) config.bodyGain.coerceIn(0f, 2.5f).toDouble() else 1.0
        val bGain = if (config.phaseInvertBody) -bGainRaw else bGainRaw
        val duckSamples = if (config.transientMs.isFinite() && config.transientMs > 2f) {
            ((config.transientMs.coerceIn(2f, 250f) / 1000.0) * sampleRate).roundToInt().coerceAtLeast(1)
        } else 0

        val out = FloatArray(len)
        for (i in 0 until len) {
            val tSample = if (i < transientCh.size && transientCh[i].isFinite()) transientCh[i].toDouble() else 0.0
            val bSample = if (i < bodyCh.size && bodyCh[i].isFinite()) bodyCh[i].toDouble() else 0.0

            val topSignal = if (xover != null) {
                xover.split(tSample)
                xover.high
            } else {
                tSample
            }
            val lowSignal = if (bodyXover != null) {
                bodyXover.split(bSample)
                bodyXover.low
            } else {
                bSample
            }

            val duckEnv = if (duckSamples > 0 && i < duckSamples) {
                val u = i.toDouble() / duckSamples
                0.45 + 0.55 * u
            } else {
                1.0
            }

            val mixed = topSignal * tGain + lowSignal * bGain * duckEnv
            out[i] = mixed.toFloat()
        }
        return out
    }

    private fun colorAndNormalizeChannel(input: FloatArray, colorMode: MasterColorMode): FloatArray {
        if (input.isEmpty()) return input
        val colored = MasterColorProcessor.processFloat(input, colorMode, DrumSynth.SAMPLE_RATE)
        var peak = 0f
        for (s in colored) {
            val a = if (s.isFinite()) abs(s) else 0f
            if (a > peak) peak = a
        }
        if (peak <= 0.94f && peak > 1e-6f) {
            val out = FloatArray(colored.size)
            for (i in colored.indices) {
                out[i] = SynthAudioCommon.softLimit(colored[i].toDouble()).toFloat()
            }
            out[0] = 0f
            out[out.lastIndex] = 0f
            return out
        }
        return AudioDecoder.matchHeadroomFloat(colored, targetRmsDbfs = -14.0f, postGain = 1.0).also { out ->
            if (out.isNotEmpty()) {
                out[0] = 0f
                out[out.lastIndex] = 0f
            }
        }
    }
}
