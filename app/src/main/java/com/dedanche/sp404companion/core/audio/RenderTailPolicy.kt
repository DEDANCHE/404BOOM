package com.dedanche.sp404companion.core.audio

/** Rate-invariant tail timing, normalized amplitude domain. */
internal object RenderTailPolicy {
    inline fun length(size: Int, rate: Int, magnitude: (Int) -> Double): Int {
        if (size <= rate / 10) return size
        var peak = 0.0
        for (i in 0 until size) {
            if ((i and 1023) == 0 && Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Tail scan interrupted")
            peak = maxOf(peak, magnitude(i))
        }
        val threshold = maxOf(0.8 / 32768.0, peak * .0002511886)
        var last = size - 1
        while (last > 0 && magnitude(last) <= threshold) {
            if ((last and 1023) == 0 && Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Tail scan interrupted")
            last--
        }
        val length = (last + 1 + rate / 100).coerceAtLeast(rate / 16).coerceAtMost(size)
        return if (size - length < 2048 * rate / 48000) size else length
    }
}
