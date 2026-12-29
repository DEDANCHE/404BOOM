package com.dedanche.sp404companion.core.audio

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
        name: String? = null,
        checkCancelled: () -> Unit = {}
    ): KitPad {
        checkCancelled()
        val wantStereo = transientSource.stereoPcm != null || bodySource.stereoPcm != null
        fun resolveChannelInput(pad: KitPad): Pair<FloatArray, Int> {
            if (!wantStereo) return pad.resolvedMonoFloat() to 1
            if (pad.stereoPcm != null) return pad.resolvedStereoFloat() to 2
            val mono = pad.resolvedMonoFloat()
            val dual = FloatArray(mono.size * 2) { mono[it / 2] }
            return dual to 2
        }
        val (tRaw, tCh) = resolveChannelInput(transientSource)
        val (bRaw, bCh) = resolveChannelInput(bodySource)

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
        val stereoFloat: FloatArray?
        if (channels == 2) {
            val tL = FloatArray(outFrames)
            val tR = FloatArray(outFrames)
            val bL = FloatArray(outFrames)
            val bR = FloatArray(outFrames)
            for (f in 0 until tFrames) {
                tL[f] = tRaw[f * 2]
                tR[f] = tRaw[f * 2 + 1]
            }
            for (f in 0 until bFrames) {
                bL[f] = bRaw[f * 2]
                bR[f] = bRaw[f * 2 + 1]
            }
            val outL = blendMonoFloat(tL, bL, config, checkCancelled = checkCancelled)
            val outR = blendMonoFloat(tR, bR, config, checkCancelled = checkCancelled)
            val (rawColoredL, rawColoredR) = MasterColorProcessor.processStereoFloat(outL, outR, config.colorMode, DrumSynth.SAMPLE_RATE, checkCancelled)
            val (coloredL, coloredR) = limitStereoChannels(rawColoredL, rawColoredR)
            val stereo = ShortArray(outFrames * 2)
            stereoFloat = FloatArray(outFrames * 2)
            monoFloat = FloatArray(outFrames)
            for (f in 0 until outFrames) {
                val l = if (coloredL[f].isFinite()) coloredL[f] else 0f
                val r = if (coloredR[f].isFinite()) coloredR[f] else 0f
                stereoFloat[f * 2] = l.coerceIn(-1f, 1f)
                stereoFloat[f * 2 + 1] = r.coerceIn(-1f, 1f)
                stereo[f * 2] = (l * 32767.0f).roundToInt().coerceIn(-32767, 32767).toShort()
                stereo[f * 2 + 1] = (r * 32767.0f).roundToInt().coerceIn(-32767, 32767).toShort()
                monoFloat[f] = 0.5f * (l + r)
            }
            stereoShorts = stereo
        } else {
            val tF = tRaw
            val bF = bRaw
            val blended = blendMonoFloat(tF, bF, config, checkCancelled = checkCancelled)
            monoFloat = colorAndLimitChannel(blended, config.colorMode, checkCancelled)
            stereoShorts = null
            stereoFloat = null
        }

        val monoShorts = ShortArray(monoFloat.size) { i ->
            val v = if (monoFloat[i].isFinite()) monoFloat[i] else 0f
            (v * 32767.0f).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        val blendedName = name?.takeIf { it.isNotBlank() }
            ?: "${transientSource.name.take(8)}+${bodySource.name.take(8)}".take(18)

        for (i in monoFloat.indices) {
            if ((i and 1023) == 0) checkCancelled()
            val v = monoFloat[i]
            monoFloat[i] = if (v.isFinite()) v.coerceIn(-1f, 1f) else 0f
        }
        val result = KitPad(
            padIndex = padIndex,
            name = blendedName,
            pcm = monoShorts,
            stereoPcm = stereoShorts,
            muteGroup = bodySource.muteGroup.takeIf { it > 0 } ?: transientSource.muteGroup
        ).withFloatAudio(monoFloat)
        return if (stereoFloat != null) result.withStereoFloatAudio(stereoFloat) else result
    }

    fun blendMonoFloat(
        transientCh: FloatArray,
        bodyCh: FloatArray,
        config: PadBlendConfig,
        sampleRate: Int = DrumSynth.SAMPLE_RATE,
        checkCancelled: () -> Unit = {}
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
            if ((i and 1023) == 0) checkCancelled()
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

    private fun colorAndLimitChannel(input: FloatArray, colorMode: MasterColorMode, checkCancelled: () -> Unit): FloatArray {
        if (input.isEmpty()) return input
        return limitChannel(MasterColorProcessor.processFloat(input, colorMode, DrumSynth.SAMPLE_RATE, checkCancelled))
    }

    private fun limitStereoChannels(rawL: FloatArray, rawR: FloatArray): Pair<FloatArray, FloatArray> {
        val len = minOf(rawL.size, rawR.size)
        if (len == 0) return FloatArray(0) to FloatArray(0)
        val outL = FloatArray(len)
        val outR = FloatArray(len)
        val fade = minOf(16, len / 2)
        for (i in 0 until len) {
            val l = if (rawL[i].isFinite()) rawL[i].toDouble() else 0.0
            val r = if (rawR[i].isFinite()) rawR[i].toDouble() else 0.0
            val peak = maxOf(kotlin.math.abs(l), kotlin.math.abs(r))
            val gain = if (peak > 1e-12) SynthAudioCommon.softLimit(peak) / peak else 1.0
            val env = edgeEnvelope(i, len, fade)
            outL[i] = (l * gain * env).toFloat()
            outR[i] = (r * gain * env).toFloat()
        }
        return outL to outR
    }

    private fun limitChannel(colored: FloatArray): FloatArray {
        val len = colored.size
        if (len == 0) return colored
        val fade = minOf(16, len / 2)
        return FloatArray(len) { index ->
            val v = if (colored[index].isFinite()) colored[index].toDouble() else 0.0
            (SynthAudioCommon.softLimit(v) * edgeEnvelope(index, len, fade)).toFloat()
        }
    }

    private fun edgeEnvelope(index: Int, length: Int, fade: Int): Double {
        if (index == 0 || index == length - 1) return 0.0
        if (fade <= 1) return 1.0
        val fromStart = if (index < fade) index.toDouble() / fade else 1.0
        val fromEnd = if (index >= length - fade) (length - 1 - index).toDouble() / fade else 1.0
        return minOf(fromStart, fromEnd)
    }
}
