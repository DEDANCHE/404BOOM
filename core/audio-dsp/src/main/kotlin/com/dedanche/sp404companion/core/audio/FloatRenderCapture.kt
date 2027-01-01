package com.dedanche.sp404companion.core.audio

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.CancellationException
import kotlin.math.abs

/**
 * Thread-local zero-idle-RAM float32 sample capture for on-demand 24-bit export.
 * During normal 16-bit kit generation [activeCount] is 0, adding only a single atomic read check.
 */
object FloatRenderCapture {
    private val activeCount = AtomicInteger(0)
    private val nativeOnly = ThreadLocal<Boolean>()
    fun nativeOnly(): Boolean = nativeOnly.get() == true
    fun shadow(frames: Int): ShortArray = ShortArray(if (nativeOnly()) 0 else frames)
    fun silence(frames: Int): ShortArray {
        if (!nativeOnly()) return ShortArray(frames)
        repeat(frames) { record(0.0) }
        finishNative(frames)
        return ShortArray(0)
    }
    fun direct(render: () -> ShortArray): FloatArray {
        val previous = nativeOnly.get()
        nativeOnly.set(true)
        return try { captureNative { check(render().isEmpty()) } } finally {
            if (previous == null) nativeOnly.remove() else nativeOnly.set(previous)
        }
    }
    private val threadBuffer = ThreadLocal<FloatBuffer?>()

    // Bound concurrent capture-owned arrays, including transient copies. Never block nested renders.
    private const val MAX_CAPTURE_BYTES = 96L * 1024 * 1024
    private var reservedBytes = 0L
    @Synchronized private fun reserve(bytes: Long) {
        check(bytes <= MAX_CAPTURE_BYTES - reservedBytes) { "Concurrent float capture budget exceeded" }
        reservedBytes += bytes
    }
    @Synchronized private fun release(bytes: Long) { reservedBytes -= bytes }
    private fun checkCancelled() {
        if (Thread.currentThread().isInterrupted) throw CancellationException("Float render interrupted")
    }
    class FloatBuffer(initialCapacity: Int = 16384) {
        private var ownedBytes = 0L
        fun allocate(frames: Int): FloatArray {
            checkCancelled()
            require(frames in 0..(OfflineRenderRate.current * 60))
            val bytes = frames.toLong() * 4
            reserve(bytes)
            return try { OfflineFloatAdmission.floats(frames).also { ownedBytes += bytes } }
            catch (t: Throwable) { release(bytes); throw t }
        }
        var data = allocate(initialCapacity)
        fun replace(out: FloatArray) {
            if (out === data) return
            val bytes = data.size.toLong() * 4
            data = out
            ownedBytes -= bytes
            release(bytes)
        }
        fun close() { release(ownedBytes); ownedBytes = 0 }
        var size = 0
        var finalized = false

        private val maxSamples = OfflineRenderRate.current * 60

        fun hintCapacity(frames: Int) {
            if (!finalized && size == 0 && frames > data.size) {
                replace(allocate(frames.coerceAtMost(maxSamples)))
            }
        }

        fun append(sample: Float) {
            check(!finalized) { "Capture already finalized" }
            if ((size and 1023) == 0) checkCancelled()
            check(size < maxSamples) { "Float render exceeds sample budget" }
            if (size == data.size) {
                val nextSize = minOf(maxSamples, data.size + (data.size shr 1).coerceAtLeast(4096))
                replace(allocate(nextSize).also { data.copyInto(it) })
            }
            data[size++] = sample
        }

        fun scaleLast(factor: Double) {
            if (size > 0 && factor != 1.0) {
                data[size - 1] = (data[size - 1] * factor).toFloat()
            }
        }

        fun finalizeLength(targetLength: Int, applyEndFade: Boolean, fadeFrames: Int): FloatArray {
            require(targetLength >= 0)
            if (targetLength == 0) return allocate(0)
            if (size == 0) return allocate(targetLength)
            val copyLen = minOf(targetLength, size)
            val out = if (targetLength == data.size) data else allocate(targetLength).also { data.copyInto(it, 0, 0, copyLen) }
            if (out === data && copyLen < targetLength) out.fill(0f, copyLen)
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

    /** Return the matching unquantized frame, or the legacy PCM magnitude. */
    fun magnitude(frame: Int, fallback: Short): Double {
        val buf = if (activeCount.get() == 0) null else threadBuffer.get()
        return if (buf != null && frame >= 0 && frame < buf.size)
            abs(buf.data[frame].toDouble()) * 32767.0
        else abs(fallback.toInt()).toDouble()
    }

    class SampleWriter constructor(private val buf: FloatBuffer) {
        fun record(sample: Double) {
            buf.append(sample.toFloat().let { if (it.isFinite()) it else 0f })
        }

        fun scaleLast(factor: Double) {
            buf.scaleLast(factor)
        }
    }

    fun currentWriter(): SampleWriter? =
        if (activeCount.get() == 0) null else threadBuffer.get()?.let(::SampleWriter)

    fun isActive(): Boolean = activeCount.get() > 0 && threadBuffer.get() != null

    fun hintCapacity(frames: Int) {
        if (activeCount.get() == 0) return
        threadBuffer.get()?.hintCapacity(frames)
    }

    fun record(sample: Double) {
        if (activeCount.get() == 0) return
        val buf = threadBuffer.get() ?: return
        buf.append(sample.toFloat().let { if (it.isFinite()) it else 0f })
    }

    fun scaleLast(factor: Double) {
        if (activeCount.get() == 0) return
        threadBuffer.get()?.scaleLast(factor)
    }

    /** Use unquantized samples for tail detection when capture is complete. */
    fun tailLength(expected: Int): Int? {
        val buf = threadBuffer.get() ?: return null
        if (buf.size != expected) return null
        return RenderTailPolicy.length(expected, OfflineRenderRate.current) { abs(buf.data[it].toDouble()) }
    }

    fun finalizeWithTrim(targetLength: Int, trimmed: Boolean): FloatArray? {
        if (activeCount.get() == 0) return null
        val buf = threadBuffer.get() ?: return null
        val out = buf.finalizeLength(targetLength, applyEndFade = trimmed, fadeFrames = OfflineRenderRate.current / 200)
        buf.replace(out)
        buf.size = out.size
        return out
    }

    fun capturedFrames(): Int = threadBuffer.get()?.size ?: 0

    fun capturedCopy(): FloatArray? {
        val buffer = threadBuffer.get() ?: return null
        return FloatArray(buffer.size) { index -> buffer.data[index] }
    }

    fun replayNative(samples: FloatArray) {
        val buffer = checkNotNull(threadBuffer.get())
        check(!buffer.finalized && buffer.size == 0) { "Native capture is already populated" }
        buffer.hintCapacity(samples.size)
        for (sample in samples) record(sample.toDouble())
        finishNative(samples.size, exactLength = true, fadeEnd = false)
    }

    fun applyDelayedClack(clackOffset: Int, gain: Double = 0.32, tanhScale: Double = 26000.0 / 32768.0) {
        if (activeCount.get() == 0) return
        val buf = threadBuffer.get() ?: return
        val mainLen = buf.size
        if (mainLen <= 0 || clackOffset <= 0) return
        val src = buf.data
        check(clackOffset <= OfflineRenderRate.current * 60 - mainLen) { "Clack exceeds sample budget" }
        val out = buf.allocate(mainLen + clackOffset)
        for (i in 0 until mainLen) {
            if ((i and 1023) == 0) checkCancelled()
            val a = src[i].toDouble()
            val b = if (i >= clackOffset) src[i - clackOffset].toDouble() * gain else 0.0
            out[i] = (FastDspMath.fastTanh((a + b) / tanhScale) * tanhScale).toFloat()
        }
        for (i in mainLen until out.size) {
            if ((i and 1023) == 0) checkCancelled()
            val sourceIndex = i - clackOffset
            out[i] = if (sourceIndex in 0 until mainLen) (src[sourceIndex] * gain).toFloat() else 0f
        }
        out[0] = 0f
        out[out.lastIndex] = 0f
        buf.replace(out)
        buf.size = out.size
    }

    /** Native capture: no PCM16 allocation or fallback is permitted. */
    fun captureNative(render: () -> Unit): FloatArray {
        val prev = threadBuffer.get()
        val buf = FloatBuffer()
        threadBuffer.set(buf)
        activeCount.incrementAndGet()
        return try {
            render()
            check(buf.finalized && buf.data.size == buf.size) { "Native render did not finalize" }
            buf.data
        } finally {
            if (prev != null) threadBuffer.set(prev) else threadBuffer.remove()
            activeCount.decrementAndGet()
            buf.close()
        }
    }

    fun finishNative(frames: Int, exactLength: Boolean = false, fadeEnd: Boolean = exactLength) {
        val buf = checkNotNull(threadBuffer.get())
        check(!buf.finalized) { "Native render already finalized" }
        check(buf.size == frames) { "Incomplete native float capture" }
        val length = if (exactLength) frames else checkNotNull(tailLength(frames))
        finalizeWithTrim(length, fadeEnd || length != frames)
        buf.finalized = true
    }

    fun capture(renderShort: () -> ShortArray): FloatArray {
        val prev = threadBuffer.get()
        val buf = FloatBuffer()
        threadBuffer.set(buf)
        activeCount.incrementAndGet()
        return try {
            val shortPcm = renderShort()
            if (shortPcm.isEmpty()) return FloatArray(0)
            if (buf.size == 0) return buf.allocate(shortPcm.size).also { out -> for (i in out.indices) { if ((i and 1023) == 0) checkCancelled(); out[i] = shortPcm[i] / 32768f } }
            if (buf.size == shortPcm.size) {
                if (buf.data.size == buf.size) buf.data else buf.allocate(buf.size).also { buf.data.copyInto(it, endIndex = buf.size) }
            } else {
                buf.finalizeLength(shortPcm.size, applyEndFade = false, fadeFrames = 0)
            }
        } finally {
            if (prev != null) threadBuffer.set(prev) else threadBuffer.remove()
            activeCount.decrementAndGet()
            buf.close()
        }
    }
}
