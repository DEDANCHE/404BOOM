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
    private fun finiteFloat(v: Double): Float = if (v.isFinite())
        v.coerceIn(-Float.MAX_VALUE.toDouble(), Float.MAX_VALUE.toDouble()).toFloat() else 0f

    private const val WOW_BUF_SIZE = 256
    private const val WOW_BUF_MASK = WOW_BUF_SIZE - 1
    private val INV_TANH_135 = 1.0 / tanh(1.35)
    private val INV_TANH_165 = 1.0 / tanh(1.65)

    private class Sp1200Clock(sampleRate: Int) {
        private val step = 26040.0 / sampleRate
        private val release = exp(-1.0 / (sampleRate * 0.024))
        private var phase = 1.0
        private var envelope = 0.0
        var latch = false
            private set
        var blend = 0.0
            private set

        fun advance(peak: Double) {
            envelope = if (peak > envelope) peak else envelope * release + peak * (1.0 - release)
            blend = ((envelope - 0.02) / 0.08).coerceIn(0.0, 1.0)
            phase += step
            latch = phase >= 1.0
            if (latch) phase -= floor(phase)
        }
    }

    private class Sp1200Channel(sampleRate: Int) {
        private val emphasisAlpha = 1.0 - exp(-2.0 * PI * 3600.0 / sampleRate)
        private val shelfAlpha = 1.0 - exp(-2.0 * PI * 165.0 / sampleRate)
        private val cutoff = minOf(9600.0, sampleRate * 0.40)
        private val recon1 = ResonantSvf(cutoff, 0.62, sampleRate)
        private val recon2 = ResonantSvf(cutoff, 1.38, sampleRate)
        private val profile = SynthesisRenderProfile.current
        private val adc = if (sampleRate > 26_040 && profile != SynthesisRenderProfile.ORIGINAL) {
            ButterworthLowPass(10_000.0, sampleRate, order = if (profile.usesSteepFilters) 16 else 8)
        } else null
        private val dcCoeff = exp(-2.0 * PI * 5.0 / sampleRate)
        private var emphasisLp = 0.0
        private var shelf = 0.0
        private var held = 0.0
        private var dcIn = 0.0
        private var dcOut = 0.0

        fun process(x: Double, clock: Sp1200Clock): Double {
            emphasisLp += emphasisAlpha * (x - emphasisLp)
            val preWarm = FastDspMath.fastTanh((x + (x - emphasisLp) * 0.28) * 1.22) * 0.86
            // Band-limit harmonics from the input stage before sampling at the slower hardware clock.
            val adcIn = adc?.process(preWarm) ?: preWarm
            if (clock.latch) {
                held = if (clock.blend > 0.0) {
                    val q = SynthAudioCommon.quantizeVintage(adcIn, VintageMode.VINTAGE_12BIT).coerceIn(-1.0, 1.0)
                    q + 0.0012 * q * abs(q)
                } else x
            }
            val recon = recon2.process(FastDspMath.fastTanh(recon1.process(held) * 1.12) * 0.90)
            shelf += shelfAlpha * (recon - shelf)
            val blended = x + ((recon + shelf * 0.14) - x) * clock.blend
            val dc = blended - dcIn + dcCoeff * dcOut
            dcIn = blended
            dcOut = dc
            return SynthAudioCommon.softLimit(dc)
        }
    }

    private inline fun processSp1200Stereo(
        frames: Int, sampleRate: Int, checkCancelled: () -> Unit,
        readLeft: (Int) -> Double, readRight: (Int) -> Double,
        write: (Int, Double, Double) -> Unit
    ) {
        val clock = Sp1200Clock(sampleRate)
        val left = Sp1200Channel(sampleRate)
        val right = Sp1200Channel(sampleRate)
        for (i in 0 until frames) {
            if ((i and 4095) == 0) checkCancelled()
            val xL = readLeft(i)
            val xR = readRight(i)
            clock.advance(maxOf(abs(xL), abs(xR)))
            write(i, left.process(xL, clock), right.process(xR, clock))
        }
    }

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
    fun process(
        pcm: ShortArray, mode: MasterColorMode, sampleRate: Int = 48000,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        checkCancelled()
        if (mode == MasterColorMode.CLEAN || pcm.isEmpty()) return pcm
        val out = ShortArray(pcm.size)
        processCore(
            size = pcm.size,
            mode = mode,
            sampleRate = sampleRate,
            checkCancelled = checkCancelled,
            readSample = { idx -> pcm[idx] / 32768.0 },
            writeSample = { idx, v -> out[idx] = (v * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort() },
            applyFade = {
                if (out.size >= 4) {
                    val fade = minOf((16.0 * sampleRate / 48000.0).roundToInt().coerceAtLeast(16), out.size / 4)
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
    fun processInterleaved(
        pcm: ShortArray, channels: Int, mode: MasterColorMode, sampleRate: Int,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        checkCancelled()
        require(channels in 1..2 && pcm.size % channels == 0) { "Invalid PCM channel layout" }
        val ch = channels
        if (ch == 1 || mode == MasterColorMode.CLEAN) return process(pcm, mode, sampleRate, checkCancelled)
        val frames = pcm.size / ch
        val output = ShortArray(pcm.size)
        if (ch == 2 && (mode == MasterColorMode.SP303_VINYL || mode == MasterColorMode.GLUE_LIMITER || mode == MasterColorMode.SP1200_26KHZ)) {
            val fs = sampleRate.coerceAtLeast(8000)
            val delayScale = (fs / 48000.0).coerceIn(0.25, 2.5)
            val twoPiOverFs = 2.0 * PI / fs
            val dcCoeff = exp(-2.0 * PI * 5.0 / fs)
            var env = 0.0
            if (mode == MasterColorMode.SP303_VINYL) {
                val attackCoeff = exp(-1.0 / (fs * 0.004))
                val releaseCoeff = exp(-1.0 / (fs * 0.085))
                val lowAlpha = 1.0 - exp(-2.0 * PI * 140.0 / fs)
                var lowShelfL = 0.0; var lowShelfR = 0.0
                var dcInL = 0.0; var dcOutL = 0.0; var dcInR = 0.0; var dcOutR = 0.0
                val firstL = if (frames > 0) pcm[0] / 32768.0 else 0.0
                val firstR = if (frames > 0) pcm[1] / 32768.0 else 0.0
                val delayL = DoubleArray(WOW_BUF_SIZE) { firstL }
                val delayR = DoubleArray(WOW_BUF_SIZE) { firstR }
                var writeIdx = 0
                for (i in 0 until frames) {
                    if (i % 4096 == 0) checkCancelled()
                    val xL = pcm[i * 2] / 32768.0
                    val xR = pcm[i * 2 + 1] / 32768.0
                    val linkedAbs = maxOf(abs(xL), abs(xR))
                    env = if (linkedAbs > env) attackCoeff * env + (1.0 - attackCoeff) * linkedAbs
                    else releaseCoeff * env + (1.0 - releaseCoeff) * linkedAbs
                    val gain = if (env > 0.20) (0.20 + (env - 0.20) * 0.34) / env else 1.0
                    val compL = xL * gain * 1.28; val compR = xR * gain * 1.28
                    lowShelfL += lowAlpha * (compL - lowShelfL); lowShelfR += lowAlpha * (compR - lowShelfR)
                    val satL = tanh((compL + lowShelfL * 0.22) * 1.35) * INV_TANH_135
                    val satR = tanh((compR + lowShelfR * 0.22) * 1.35) * INV_TANH_135
                    delayL[writeIdx] = satL; delayR[writeIdx] = satR
                    val modDelay = (14.0 + 5.5 * sin(0.55 * twoPiOverFs * i) + 2.0 * sin(1.8 * twoPiOverFs * i)) * delayScale
                    val wL = catmullRomRead(delayL, writeIdx - modDelay)
                    val wR = catmullRomRead(delayR, writeIdx - modDelay)
                    writeIdx = (writeIdx + 1) and WOW_BUF_MASK
                    val dcL = SynthAudioCommon.softLimit(wL - dcInL + dcCoeff * dcOutL); dcInL = wL; dcOutL = dcL
                    val dcR = SynthAudioCommon.softLimit(wR - dcInR + dcCoeff * dcOutR); dcInR = wR; dcOutR = dcR
                    output[i * 2] = (dcL * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    output[i * 2 + 1] = (dcR * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            } else if (mode == MasterColorMode.SP1200_26KHZ) {
                processSp1200Stereo(frames, fs, checkCancelled, { pcm[it * 2] / 32768.0 }, { pcm[it * 2 + 1] / 32768.0 }) { i, satL, satR ->
                    output[i * 2] = (satL * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    output[i * 2 + 1] = (satR * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            } else {
                val att = exp(-1.0 / (fs * 0.001))
                val rel = exp(-1.0 / (fs * 0.060))
                var dcInL = 0.0; var dcOutL = 0.0; var dcInR = 0.0; var dcOutR = 0.0
                val makeup = 1.25
                for (i in 0 until frames) {
                    if (i % 4096 == 0) checkCancelled()
                    val xL = (pcm[i * 2] / 32768.0) * makeup
                    val xR = (pcm[i * 2 + 1] / 32768.0) * makeup
                    val linkedAbs = maxOf(abs(xL), abs(xR))
                    env = if (linkedAbs > env) att * env + (1.0 - att) * linkedAbs
                    else rel * env + (1.0 - rel) * linkedAbs
                    val gain = if (env > 0.72) (0.72 + (env - 0.72) * 0.22) / env else 1.0
                    val rawL = xL * gain
                    val rawR = xR * gain
                    val dcL = rawL - dcInL + dcCoeff * dcOutL; dcInL = rawL; dcOutL = dcL
                    val dcR = rawR - dcInR + dcCoeff * dcOutR; dcInR = rawR; dcOutR = dcR
                    val yL = SynthAudioCommon.softLimit(dcL)
                    val yR = SynthAudioCommon.softLimit(dcR)
                    output[i * 2] = (yL * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    output[i * 2 + 1] = (yR * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            }
            if (frames >= 4) {
                val fade = minOf((16.0 * fs / 48000.0).roundToInt().coerceAtLeast(16), frames / 4)
                for (f in 0 until fade) {
                    val w = f.toDouble() / fade
                    output[f * 2] = (output[f * 2] * w).roundToInt().toShort()
                    output[f * 2 + 1] = (output[f * 2 + 1] * w).roundToInt().toShort()
                    val tail = frames - 1 - f
                    output[tail * 2] = (output[tail * 2] * w).roundToInt().toShort()
                    output[tail * 2 + 1] = (output[tail * 2 + 1] * w).roundToInt().toShort()
                }
                output[0] = 0; output[1] = 0
                output[(frames - 1) * 2] = 0; output[(frames - 1) * 2 + 1] = 0
            }
            return output
        }
        for (channel in 0 until ch) {
            val input = ShortArray(frames) { frame ->
                if (frame % 4096 == 0) checkCancelled()
                pcm[frame * ch + channel]
            }
            val processed = process(input, mode, sampleRate, checkCancelled)
            for (frame in 0 until frames) {
                if (frame % 4096 == 0) checkCancelled()
                output[frame * ch + channel] = processed[frame]
            }
        }
        return output
    }

    /**
     * Stereo-linked float32 counterpart to [processInterleaved] for dual-channel float buffers.
     */
    fun processStereoFloat(
        left: FloatArray,
        right: FloatArray,
        mode: MasterColorMode,
        sampleRate: Int = 48000,
        checkCancelled: () -> Unit = {}
    ): Pair<FloatArray, FloatArray> {
        checkCancelled()
        val frames = minOf(left.size, right.size)
        if (mode == MasterColorMode.CLEAN || frames == 0) {
            val l = if (left.size == frames) left else OfflineFloatAdmission.copy(left, frames)
            val r = if (right.size == frames) right else OfflineFloatAdmission.copy(right, frames)
            return l to r
        }
        if (mode != MasterColorMode.SP303_VINYL && mode != MasterColorMode.GLUE_LIMITER && mode != MasterColorMode.SP1200_26KHZ) {
            val lIn = if (left.size == frames) left else OfflineFloatAdmission.copy(left, frames)
            val rIn = if (right.size == frames) right else OfflineFloatAdmission.copy(right, frames)
            return processFloat(lIn, mode, sampleRate, checkCancelled) to processFloat(rIn, mode, sampleRate, checkCancelled)
        }
        val outL = OfflineFloatAdmission.floats(frames)
        val outR = OfflineFloatAdmission.floats(frames)
        val fs = sampleRate.coerceAtLeast(8000)
        val delayScale = (fs / 48000.0).coerceIn(0.25, 2.5)
        val twoPiOverFs = 2.0 * PI / fs
        val dcCoeff = exp(-2.0 * PI * 5.0 / fs)
        var env = 0.0
        if (mode == MasterColorMode.SP303_VINYL) {
            val attackCoeff = exp(-1.0 / (fs * 0.004))
            val releaseCoeff = exp(-1.0 / (fs * 0.085))
            val lowAlpha = 1.0 - exp(-2.0 * PI * 140.0 / fs)
            var lowShelfL = 0.0; var lowShelfR = 0.0
            var dcInL = 0.0; var dcOutL = 0.0; var dcInR = 0.0; var dcOutR = 0.0
            val firstL = left[0].toDouble().let { if (it.isFinite()) it else 0.0 }
            val firstR = right[0].toDouble().let { if (it.isFinite()) it else 0.0 }
            val delayL = DoubleArray(WOW_BUF_SIZE) { firstL }
            val delayR = DoubleArray(WOW_BUF_SIZE) { firstR }
            var writeIdx = 0
            for (i in 0 until frames) {
                if ((i and 4095) == 0) checkCancelled()
                val xL = left[i].toDouble().let { if (it.isFinite()) it else 0.0 }
                val xR = right[i].toDouble().let { if (it.isFinite()) it else 0.0 }
                val linkedAbs = maxOf(abs(xL), abs(xR))
                env = if (linkedAbs > env) attackCoeff * env + (1.0 - attackCoeff) * linkedAbs
                else releaseCoeff * env + (1.0 - releaseCoeff) * linkedAbs
                val gain = if (env > 0.20) (0.20 + (env - 0.20) * 0.34) / env else 1.0
                val compL = xL * gain * 1.28; val compR = xR * gain * 1.28
                lowShelfL += lowAlpha * (compL - lowShelfL); lowShelfR += lowAlpha * (compR - lowShelfR)
                val satL = tanh((compL + lowShelfL * 0.22) * 1.35) * INV_TANH_135
                val satR = tanh((compR + lowShelfR * 0.22) * 1.35) * INV_TANH_135
                delayL[writeIdx] = satL; delayR[writeIdx] = satR
                val modDelay = (14.0 + 5.5 * sin(0.55 * twoPiOverFs * i) + 2.0 * sin(1.8 * twoPiOverFs * i)) * delayScale
                val wL = catmullRomRead(delayL, writeIdx - modDelay)
                val wR = catmullRomRead(delayR, writeIdx - modDelay)
                writeIdx = (writeIdx + 1) and WOW_BUF_MASK
                val dcL = SynthAudioCommon.softLimit(wL - dcInL + dcCoeff * dcOutL); dcInL = wL; dcOutL = dcL
                val dcR = SynthAudioCommon.softLimit(wR - dcInR + dcCoeff * dcOutR); dcInR = wR; dcOutR = dcR
                outL[i] = finiteFloat(dcL)
                outR[i] = finiteFloat(dcR)
            }
        } else if (mode == MasterColorMode.SP1200_26KHZ) {
            processSp1200Stereo(frames, fs, checkCancelled,
                { left[it].toDouble().let { x -> if (x.isFinite()) x else 0.0 } },
                { right[it].toDouble().let { x -> if (x.isFinite()) x else 0.0 } }
            ) { i, l, r ->
                outL[i] = finiteFloat(l)
                outR[i] = finiteFloat(r)
            }
        } else {
            val att = exp(-1.0 / (fs * 0.001))
            val rel = exp(-1.0 / (fs * 0.060))
            var dcInL = 0.0; var dcOutL = 0.0; var dcInR = 0.0; var dcOutR = 0.0
            val makeup = 1.25
            for (i in 0 until frames) {
                if ((i and 4095) == 0) checkCancelled()
                val xL = left[i].toDouble().let { if (it.isFinite()) it else 0.0 } * makeup
                val xR = right[i].toDouble().let { if (it.isFinite()) it else 0.0 } * makeup
                val linkedAbs = maxOf(abs(xL), abs(xR))
                env = if (linkedAbs > env) att * env + (1.0 - att) * linkedAbs
                else rel * env + (1.0 - rel) * linkedAbs
                val gain = if (env > 0.72) (0.72 + (env - 0.72) * 0.22) / env else 1.0
                val rawL = xL * gain
                val rawR = xR * gain
                val dcL = rawL - dcInL + dcCoeff * dcOutL; dcInL = rawL; dcOutL = dcL
                val dcR = rawR - dcInR + dcCoeff * dcOutR; dcInR = rawR; dcOutR = dcR
                outL[i] = finiteFloat(SynthAudioCommon.softLimit(dcL))
                outR[i] = finiteFloat(SynthAudioCommon.softLimit(dcR))
            }
        }
        if (frames >= 4) {
            val fade = minOf((16.0 * fs / 48000.0).roundToInt().coerceAtLeast(16), frames / 4)
            for (f in 0 until fade) {
                val w = (f.toDouble() / fade).toFloat()
                outL[f] *= w; outR[f] *= w
                outL[frames - 1 - f] *= w; outR[frames - 1 - f] *= w
            }
            outL[0] = 0f; outR[0] = 0f
            outL[frames - 1] = 0f; outR[frames - 1] = 0f
        }
        return outL to outR
    }

    fun processFloat(
        pcm: FloatArray,
        mode: MasterColorMode,
        sampleRate: Int = 48000,
        checkCancelled: () -> Unit = {},
        inPlace: Boolean = false
    ): FloatArray {
        checkCancelled()
        if (mode == MasterColorMode.CLEAN || pcm.isEmpty()) return pcm
        val out = if (inPlace) pcm else OfflineFloatAdmission.floats(pcm.size)
        processCore(
            size = pcm.size,
            mode = mode,
            sampleRate = sampleRate,
            checkCancelled = checkCancelled,
            readSample = { idx -> val v = pcm[idx].toDouble(); if (v.isFinite()) v else 0.0 },
            writeSample = { idx, v -> out[idx] = finiteFloat(v) },
            applyFade = {
                if (out.size >= 4) {
                    val fade = minOf((16.0 * sampleRate / 48000.0).roundToInt().coerceAtLeast(16), out.size / 4)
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
        checkCancelled: () -> Unit = {},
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
                val delayScale = (fs / 48000.0).coerceIn(0.25, 2.5)

                for (i in 0 until size) {
                    if (i % 4096 == 0) checkCancelled()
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
                    val sat = tanh(warm * 1.35) * INV_TANH_135

                    // Subtle turntable wow (0.55 Hz + 1.8 Hz, ~14 samples center delay) with cubic Hermite interp
                    delayBuf[writeIdx] = sat
                    val modDelay = (14.0 + 5.5 * SynthAudioCommon.fastSinRad(0.55 * twoPiOverFs * i) + 2.0 * SynthAudioCommon.fastSinRad(1.8 * twoPiOverFs * i)) * delayScale
                    val wowed = catmullRomRead(delayBuf, writeIdx - modDelay)
                    writeIdx = (writeIdx + 1) and WOW_BUF_MASK

                    val dc = SynthAudioCommon.softLimit(wowed - dcIn + dcCoeff * dcOut)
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

                val delayScale = (fs / 48000.0).coerceIn(0.25, 2.5)
                for (i in 0 until size) {
                    if (i % 4096 == 0) checkCancelled()
                    val x = readSample(i)
                    val asym = if (x >= 0.0) tanh(x * 1.65) else tanh(x * 1.25) / 0.85
                    val norm = asym * INV_TANH_165

                    // Cassette capstan flutter (2.4 Hz + 6.1 Hz) with cubic Hermite interpolation
                    delayBuf[writeIdx] = norm
                    val modDelay = (10.0 + 3.2 * SynthAudioCommon.fastSinRad(2.4 * twoPiOverFs * i) + 1.4 * SynthAudioCommon.fastSinRad(6.1 * twoPiOverFs * i)) * delayScale
                    val fluttered = catmullRomRead(delayBuf, writeIdx - modDelay)
                    writeIdx = (writeIdx + 1) and WOW_BUF_MASK

                    lp += lpAlpha * (fluttered - lp)
                    val dc = SynthAudioCommon.softLimit(lp - dcIn + dcCoeff * dcOut)
                    dcIn = lp
                    dcOut = dc
                    writeSample(i, dc)
                }
            }

            MasterColorMode.SP1200_26KHZ -> {
                val clock = Sp1200Clock(fs)
                val channel = Sp1200Channel(fs)
                for (i in 0 until size) {
                    if (i % 4096 == 0) checkCancelled()
                    val x = readSample(i)
                    clock.advance(abs(x))
                    writeSample(i, channel.process(x, clock))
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
                    if (i % 4096 == 0) checkCancelled()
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
                    val raw = x * compGain
                    val dc = raw - dcIn + dcCoeff * dcOut
                    dcIn = raw
                    dcOut = dc
                    writeSample(i, SynthAudioCommon.softLimit(dc))
                }
            }
        }
        applyFade()
    }
}
