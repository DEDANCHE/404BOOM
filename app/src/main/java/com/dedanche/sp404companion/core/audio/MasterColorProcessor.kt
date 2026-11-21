package com.dedanche.sp404companion.core.audio

import kotlin.math.*

enum class MasterColorMode(val label: String) {
    CLEAN("CLEAN BYPASS"),
    SP303_VINYL("SP-303 VINYL SIM"),
    SP404_CASSETTE("SP-404 CASSETTE"),
    SP1200_26KHZ("SP-1200 26KHZ"),
    GLUE_LIMITER("MASTER GLUE")
}

object MasterColorProcessor {
    private const val WOW_BUF_SIZE = 256
    private const val WOW_BUF_MASK = WOW_BUF_SIZE - 1

    /** 4-point Catmull-Rom cubic Hermite interpolation preserves HF clarity during pitch modulation. */
    private fun catmullRomRead(buf: DoubleArray, readPos: Double): Double {
        val idx1 = floor(readPos).toInt()
        val mu = readPos - idx1
        val p0 = buf[(idx1 - 1) and WOW_BUF_MASK]
        val p1 = buf[idx1 and WOW_BUF_MASK]
        val p2 = buf[(idx1 + 1) and WOW_BUF_MASK]
        val p3 = buf[(idx1 + 2) and WOW_BUF_MASK]
        val a0 = -0.5 * p0 + 1.5 * p1 - 1.5 * p2 + 0.5 * p3
        val a1 = p0 - 2.5 * p1 + 2.0 * p2 - 0.5 * p3
        val a2 = -0.5 * p0 + 0.5 * p2
        return ((a0 * mu + a1) * mu + a2) * mu + p1
    }

    /**
     * Applies SP-series hardware coloration to a 48 kHz mono PCM buffer prior to preview or SP-404MKII export.
     */
    fun process(pcm: ShortArray, mode: MasterColorMode, sampleRate: Int = 48000): ShortArray {
        if (mode == MasterColorMode.CLEAN || pcm.isEmpty()) return pcm
        val out = ShortArray(pcm.size)
        processCore(
            size = pcm.size,
            mode = mode,
            sampleRate = sampleRate,
            readSample = { idx -> pcm[idx] / 32768.0 },
            writeSample = { idx, v -> out[idx] = (v * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort() },
            applyFade = {
                if (out.size >= 4) {
                    val fade = minOf(16, out.size / 4)
                    for (f in 0 until fade) {
                        val w = f.toDouble() / fade
                        out[f] = (out[f] * w).roundToInt().toShort()
                        out[out.lastIndex - f] = (out[out.lastIndex - f] * w).roundToInt().toShort()
                    }
                    out[0] = 0
                    out[out.lastIndex] = 0
                }
            }
        )
        return out
    }

    /**
     * Float32 counterpart to [process] preserving full IEEE-754 precision without 16-bit quantization.
     */
    fun processInterleaved(pcm: ShortArray, channels: Int, mode: MasterColorMode, sampleRate: Int): ShortArray {
        if (channels == 1 || mode == MasterColorMode.CLEAN) return process(pcm, mode, sampleRate)
        val frames = pcm.size / channels
        val output = ShortArray(pcm.size)
        for (channel in 0 until channels) {
            val input = ShortArray(frames) { pcm[it * channels + channel] }
            val processed = process(input, mode, sampleRate)
            for (frame in 0 until frames) output[frame * channels + channel] = processed[frame]
        }
        return output
    }

    fun processFloat(pcm: FloatArray, mode: MasterColorMode, sampleRate: Int = 48000): FloatArray {
        if (mode == MasterColorMode.CLEAN || pcm.isEmpty()) return pcm
        val out = FloatArray(pcm.size)
        processCore(
            size = pcm.size,
            mode = mode,
            sampleRate = sampleRate,
            readSample = { idx -> pcm[idx].toDouble() },
            writeSample = { idx, v -> out[idx] = v.toFloat() },
            applyFade = {
                if (out.size >= 4) {
                    val fade = minOf(16, out.size / 4)
                    for (f in 0 until fade) {
                        val w = f.toFloat() / fade
                        out[f] *= w
                        out[out.lastIndex - f] *= w
                    }
                    out[0] = 0f
                    out[out.lastIndex] = 0f
                }
            }
        )
        return out
    }

    private inline fun processCore(
        size: Int,
        mode: MasterColorMode,
        sampleRate: Int,
        readSample: (Int) -> Double,
        writeSample: (Int, Double) -> Unit,
        applyFade: () -> Unit
    ) {
        val fs = sampleRate.coerceAtLeast(8000)
        when (mode) {
            MasterColorMode.CLEAN -> return

            MasterColorMode.SP303_VINYL -> {
                // SP-303 Vinyl Sim: 3:1 soft-knee compressor + warm low-shelf + fractional-delay turntable wow + 5 Hz DC block
                var env = 0.0
                val attackCoeff = exp(-1.0 / (fs * 0.004))
                val releaseCoeff = exp(-1.0 / (fs * 0.085))
                var lowShelf = 0.0
                val lowAlpha = 1.0 - exp(-2.0 * PI * 140.0 / fs)
                var dcIn = 0.0
                var dcOut = 0.0
                val dcCoeff = exp(-2.0 * PI * 5.0 / fs)

                val firstVal = if (size > 0) readSample(0) else 0.0
                val delayBuf = DoubleArray(WOW_BUF_SIZE) { firstVal }
                var writeIdx = 0
                val twoPiOverFs = 2.0 * PI / fs

                for (i in 0 until size) {
                    val x = readSample(i)
                    val absX = abs(x)
                    env = if (absX > env) {
                        attackCoeff * env + (1.0 - attackCoeff) * absX
                    } else {
                        releaseCoeff * env + (1.0 - releaseCoeff) * absX
                    }
                    val gain = if (env > 0.20) {
                        (0.20 + (env - 0.20) * 0.34) / env
                    } else 1.0

                    val comp = x * gain * 1.28
                    lowShelf += lowAlpha * (comp - lowShelf)
                    val warm = comp + lowShelf * 0.22
                    val sat = tanh(warm * 1.35) / tanh(1.35)

                    // Subtle turntable wow (0.55 Hz + 1.8 Hz, ~14 samples center delay) with cubic Hermite interp
                    delayBuf[writeIdx] = sat
                    val modDelay = 14.0 + 5.5 * sin(0.55 * twoPiOverFs * i) + 2.0 * sin(1.8 * twoPiOverFs * i)
                    val wowed = catmullRomRead(delayBuf, writeIdx - modDelay)
                    writeIdx = (writeIdx + 1) and WOW_BUF_MASK

                    val dc = wowed - dcIn + dcCoeff * dcOut
                    dcIn = wowed
                    dcOut = dc
                    writeSample(i, dc)
                }
            }

            MasterColorMode.SP404_CASSETTE -> {
                // SP-404 Cassette Sim: asymmetric tape saturation + tape flutter + 11.5 kHz tape head rolloff
                var lp = 0.0
                val lpAlpha = 1.0 - exp(-2.0 * PI * 11500.0 / fs)
                var dcIn = 0.0
                var dcOut = 0.0
                val dcCoeff = exp(-2.0 * PI * 5.0 / fs)

                val firstVal = if (size > 0) readSample(0) else 0.0
                val delayBuf = DoubleArray(WOW_BUF_SIZE) { firstVal }
                var writeIdx = 0
                val twoPiOverFs = 2.0 * PI / fs

                for (i in 0 until size) {
                    val x = readSample(i)
                    val asym = if (x >= 0.0) tanh(x * 1.65) else tanh(x * 1.25) / 0.85
                    val norm = asym / tanh(1.65)

                    // Cassette capstan flutter (2.4 Hz + 6.1 Hz) with cubic Hermite interpolation
                    delayBuf[writeIdx] = norm
                    val modDelay = 10.0 + 3.2 * sin(2.4 * twoPiOverFs * i) + 1.4 * sin(6.1 * twoPiOverFs * i)
                    val fluttered = catmullRomRead(delayBuf, writeIdx - modDelay)
                    writeIdx = (writeIdx + 1) and WOW_BUF_MASK

                    lp += lpAlpha * (fluttered - lp)
                    val dc = lp - dcIn + dcCoeff * dcOut
                    dcIn = lp
                    dcOut = dc
                    writeSample(i, dc)
                }
            }

            MasterColorMode.SP1200_26KHZ -> {
                // E-mu SP-1200: 26.04 kHz sample-and-hold aliasing + 12-bit DAC quantization + SSM2044-style 4-pole filter + DC block
                val holdPeriod = fs / 26040.0
                var holdTimer = 0.0
                var heldSample = 0.0
                val ssmStage1 = ResonantSvf(11200.0, 0.82, fs)
                val ssmStage2 = ResonantSvf(11200.0, 0.82, fs)
                var dcIn = 0.0
                var dcOut = 0.0
                val dcCoeff = exp(-2.0 * PI * 5.0 / fs)

                for (i in 0 until size) {
                    if (holdTimer <= 0.0) {
                        val raw = readSample(i) * 1.12
                        heldSample = ((raw * 2048.0).roundToInt() / 2048.0).coerceIn(-1.0, 1.0)
                        holdTimer += holdPeriod
                    }
                    holdTimer -= 1.0
                    val lp = ssmStage2.process(ssmStage1.process(heldSample))
                    val sat = SynthAudioCommon.softLimit(lp)
                    val dc = sat - dcIn + dcCoeff * dcOut
                    dcIn = sat
                    dcOut = dc
                    writeSample(i, dc)
                }
            }

            MasterColorMode.GLUE_LIMITER -> {
                // Bus Glue Limiter: 1 ms attack / 60 ms release peak envelope follower + soft ceiling + 5 Hz DC block
                var peakEnv = 0.0
                val att = exp(-1.0 / (fs * 0.001))
                val rel = exp(-1.0 / (fs * 0.060))
                var dcIn = 0.0
                var dcOut = 0.0
                val dcCoeff = exp(-2.0 * PI * 5.0 / fs)
                val makeup = 1.25
                for (i in 0 until size) {
                    val x = readSample(i) * makeup
                    val absX = abs(x)
                    peakEnv = if (absX > peakEnv) {
                        att * peakEnv + (1.0 - att) * absX
                    } else {
                        rel * peakEnv + (1.0 - rel) * absX
                    }
                    val compGain = if (peakEnv > 0.72) {
                        (0.72 + (peakEnv - 0.72) * 0.22) / peakEnv
                    } else 1.0
                    val limited = SynthAudioCommon.softLimit(x * compGain)
                    val dc = limited - dcIn + dcCoeff * dcOut
                    dcIn = limited
                    dcOut = dc
                    writeSample(i, dc)
                }
            }
        }
        applyFade()
    }
}
