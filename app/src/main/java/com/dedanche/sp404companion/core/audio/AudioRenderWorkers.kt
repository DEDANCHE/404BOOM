package com.dedanche.sp404companion.core.audio

import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

/** One helper thread plus the caller: bounded CPU parallelism without changing seeded patch order. */
internal object AudioRenderWorkers {
    private val helper = Executors.newSingleThreadExecutor { task ->
        Thread(task, "404BOOM 808 render").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }

    fun <T, R> mapIndexed(items: List<T>, transform: (Int, T) -> R): List<R> {
        if (items.size < 4 || Runtime.getRuntime().availableProcessors() < 4) return items.mapIndexed(transform)
        val result = arrayOfNulls<Any>(items.size)
        val other = helper.submit(Callable {
            for (i in 1 until items.size step 2) {
                if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded render")
                result[i] = transform(i, items[i])
            }
        })
        try {
            for (i in items.indices step 2) result[i] = transform(i, items[i])
            other.get()
        } catch (e: ExecutionException) {
            other.cancel(true)
            throw (e.cause ?: e)
        } catch (e: Throwable) {
            other.cancel(true)
            throw e
        }
        @Suppress("UNCHECKED_CAST")
        return result.map { it as R }
    }

    fun render808Pads(pads: List<KitPad>, active: Set<Int>, checkCancelled: () -> Unit): List<KitPad> {
        fun render(pad: KitPad): KitPad {
            if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded render")
            checkCancelled()
            if (pad.padIndex !in active) return pad
            val patch = requireNotNull(pad.sub808Patch)
            return pad.copy(pcm = Sub808Synth.render(patch, checkCancelled = {
                if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded render")
                checkCancelled()
            }))
        }
        if (active.size < 4 || Runtime.getRuntime().availableProcessors() < 4) return pads.map(::render)
        val result = arrayOfNulls<KitPad>(pads.size)
        val other = helper.submit(Callable { for (i in 1 until pads.size step 2) result[i] = render(pads[i]) })
        try {
            for (i in pads.indices step 2) result[i] = render(pads[i])
            other.get()
        } catch (e: ExecutionException) {
            other.cancel(true)
            throw (e.cause ?: e)
        } catch (e: Throwable) {
            other.cancel(true)
            throw e
        }
        checkCancelled()
        return result.map { requireNotNull(it) }
    }
}
