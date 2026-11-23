package com.dedanche.sp404companion.core.audio

import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.cos

/**
 * Thread-local zero-idle-RAM float32 sample capture for on-demand 24-bit/32-bit-float export.
 * During normal 16-bit kit generation [activeCount] is 0, adding only a single atomic read check.
 */
internal object FloatRenderCapture {
    private val activeCount = AtomicInteger(0)
    private val threadBuffer = ThreadLocal<FloatBuffer?>()

    private class FloatBuffer(initialCapacity: Int = 16384) {
        var data = FloatArray(initialCapacity)
        var size = 0

        private val maxSamples = DrumSynth.SAMPLE_RATE * 60

        fun append(sample: Float) {
            if (size >= maxSamples) return
            if (size == data.size) {
                val nextSize = minOf(maxSamples, data.size + (data.size shr 1).coerceAtLeast(4096))
                data = data.copyOf(nextSize)
            }
            data[size++] = sample
        }

        fun scaleLast(factor: Double) {
            if (size > 0 && factor != 1.0) {
                data[size - 1] = (data[size - 1] * factor).toFloat()
            }
        }

        fun finalizeLength(targetLength: Int, applyEndFade: Boolean, fadeFrames: Int): FloatArray {
            if (targetLength <= 0) return FloatArray(0)
            if (size == 0) return FloatArray(targetLength)
            val copyLen = minOf(targetLength, size)
            val out = FloatArray(targetLength)
            data.copyInto(out, 0, 0, copyLen)
            if (applyEndFade && fadeFrames > 0) {
                val fade = minOf(fadeFrames, copyLen / 4)
                for (i in 0 until fade) {
                    val idx = copyLen - 1 - i
                    out[idx] = (out[idx] * (i.toDouble() / fade)).toFloat()
                }
            }
            out[0] = 0f
            out[out.lastIndex] = 0f
            return out
        }
    }

    fun isActive(): Boolean = activeCount.get() > 0 && threadBuffer.get() != null

    fun record(sample: Double) {
        if (activeCount.get() == 0) return
        val buf = threadBuffer.get() ?: return
        buf.append(if (sample.isFinite()) sample.toFloat() else 0f)
    }

    fun scaleLast(factor: Double) {
        if (activeCount.get() == 0) return
        threadBuffer.get()?.scaleLast(factor)
    }

    fun finalizeWithTrim(targetLength: Int, trimmed: Boolean): FloatArray? {
        if (activeCount.get() == 0) return null
        val buf = threadBuffer.get() ?: return null
        val out = buf.finalizeLength(targetLength, applyEndFade = trimmed, fadeFrames = 240)
        buf.data = out
        buf.size = out.size
        return out
    }

    fun applyDelayedClack(clackOffset: Int, gain: Double = 0.32, tanhScale: Double = 26000.0 / 32768.0) {
        if (activeCount.get() == 0) return
        val buf = threadBuffer.get() ?: return
        val mainLen = buf.size
        if (mainLen <= 0 || clackOffset <= 0) return
        val src = buf.data
        val out = FloatArray(mainLen + clackOffset)
        for (i in 0 until mainLen) {
            val a = src[i].toDouble()
            val b = if (i >= clackOffset) src[i - clackOffset].toDouble() * gain else 0.0
            out[i] = (FastDspMath.fastTanh((a + b) / tanhScale) * tanhScale).toFloat()
        }
        for (i in mainLen until out.size) {
            out[i] = (src[i - clackOffset] * gain).toFloat()
        }
        out[0] = 0f
        out[out.lastIndex] = 0f
        buf.data = out
        buf.size = out.size
    }

    fun capture(renderShort: () -> ShortArray): FloatArray {
        val prev = threadBuffer.get()
        val buf = FloatBuffer()
        threadBuffer.set(buf)
        activeCount.incrementAndGet()
        return try {
            val shortPcm = renderShort()
            if (shortPcm.isEmpty()) return FloatArray(0)
            if (buf.size == 0) return FloatArray(shortPcm.size)
            if (buf.size == shortPcm.size) {
                if (buf.data.size == buf.size) buf.data else buf.data.copyOf(buf.size)
            } else {
                buf.finalizeLength(shortPcm.size, applyEndFade = false, fadeFrames = 0)
            }
        } finally {
            if (prev != null) threadBuffer.set(prev) else threadBuffer.remove()
            activeCount.decrementAndGet()
        }
    }
}
