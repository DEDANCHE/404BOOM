package com.dedanche.sp404companion.core.audio

import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** One helper thread plus the caller: bounded CPU parallelism without changing seeded patch order. */
internal object AudioRenderWorkers {
    private val workerCount = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
    private val inWorker = ThreadLocal.withInitial { false }
    private val helper = ThreadPoolExecutor(
        workerCount,
        workerCount,
        30L,
        TimeUnit.SECONDS,
        LinkedBlockingQueue()
    ) { task ->
        Thread(task, "404BOOM render").apply { isDaemon = true; priority = Thread.NORM_PRIORITY }
    }.apply { allowCoreThreadTimeOut(true) }

    fun <T, R> mapIndexed(items: List<T>, transform: (Int, T) -> R): List<R> {
        val cores = Runtime.getRuntime().availableProcessors()
        if (items.size < 4 || cores < 4 || inWorker.get() == true) return items.mapIndexed(transform)
        val stripes = minOf(workerCount, items.size / 2).coerceAtLeast(2)
        val result = arrayOfNulls<Any>(items.size)
        val aborted = AtomicBoolean(false)
        val futures = ArrayList<java.util.concurrent.Future<*>>(stripes - 1)
        for (stripe in 1 until stripes) {
            futures.add(helper.submit(Callable {
                inWorker.set(true)
                try {
                    for (i in stripe until items.size step stripes) {
                        if (aborted.get() || Thread.currentThread().isInterrupted) throw CancellationException("Superseded render")
                        result[i] = transform(i, items[i])
                    }
                } finally {
                    inWorker.set(false)
                }
            }))
        }
        try {
            inWorker.set(true)
            try {
                for (i in 0 until items.size step stripes) {
                    if (aborted.get() || Thread.currentThread().isInterrupted) throw CancellationException("Superseded render")
                    result[i] = transform(i, items[i])
                }
            } finally {
                inWorker.set(false)
            }
            for (f in futures) f.get()
        } catch (e: InterruptedException) {
            aborted.set(true)
            for (f in futures) f.cancel(true)
            Thread.currentThread().interrupt()
            throw CancellationException("Render interrupted")
        } catch (e: ExecutionException) {
            aborted.set(true)
            for (f in futures) f.cancel(true)
            throw (e.cause ?: e)
        } catch (e: Throwable) {
            aborted.set(true)
            for (f in futures) f.cancel(true)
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
