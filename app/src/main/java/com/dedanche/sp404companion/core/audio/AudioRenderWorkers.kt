package com.dedanche.sp404companion.core.audio

import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

/** One helper thread plus the caller: bounded CPU parallelism without changing seeded patch order. */
internal object AudioRenderWorkers {
    private val workerCount = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
    private val helper = Executors.newFixedThreadPool(workerCount) { task ->
        Thread(task, "404BOOM render").apply { isDaemon = true; priority = Thread.NORM_PRIORITY }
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
            val patch = pad.sub808Patch ?: return pad
            return pad.copy(pcm = Sub808Synth.render(patch, checkCancelled = {
                if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded render")
                checkCancelled()
            }))
        }
        val rendered = if (active.size < 4) pads.map(::render) else mapIndexed(pads) { _, pad -> render(pad) }
        checkCancelled()
        return rendered
    }
}
