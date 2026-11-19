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

        fun append(sample: Float) {
            if (size == data.size) {
                data = data.copyOf(data.size + (data.size shr 1).coerceAtLeast(4096))
            }
            data[size++] = sample
        }

        fun scaleLast(factor: Double) {
            if (size > 0 && factor != 1.0) {
                data[size - 1] = (data[size - 1] * factor).toFloat()
            }
        }

        fun applyMicroFade(microFade: Int) {
            if (microFade <= 0 || size < microFade * 2) return
            for (f in 0 until microFade) {
                val w = (0.5 * (1.0 - cos(PI * f / microFade))).toFloat()
                data[f] *= w
                data[size - 1 - f] *= w
            }
        }

        fun finalizeLength(targetLength: Int, applyEndFade: Boolean, fadeFrames: Int): FloatArray {
            if (size == 0) return FloatArray(targetLength)
            val len = targetLength.coerceIn(1, size)
            val out = data.copyOf(len)
            if (applyEndFade && fadeFrames > 0) {
                val fade = minOf(fadeFrames, len / 4)
                for (i in 0 until fade) {
                    val idx = out.lastIndex - i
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

    fun applyMicroFade(microFade: Int) {
        if (activeCount.get() == 0) return
        threadBuffer.get()?.applyMicroFade(microFade)
    }

    fun finalizeWithTrim(targetLength: Int, trimmed: Boolean): FloatArray? {
        if (activeCount.get() == 0) return null
        val buf = threadBuffer.get() ?: return null
        val out = buf.finalizeLength(targetLength, applyEndFade = trimmed, fadeFrames = 240)
        buf.data = out
        buf.size = out.size
        return out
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
                buf.data.copyOf(buf.size)
            } else {
                buf.finalizeLength(shortPcm.size, applyEndFade = false, fadeFrames = 0)
            }
        } finally {
            if (prev != null) threadBuffer.set(prev) else threadBuffer.remove()
            activeCount.decrementAndGet()
        }
    }
}
