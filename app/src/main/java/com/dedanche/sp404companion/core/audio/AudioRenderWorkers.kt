package com.dedanche.sp404companion.core.audio

import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Semaphore
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Bounded helper threads plus the caller: bounded CPU parallelism without changing seeded patch order. */
internal object AudioRenderWorkers {
    private val workerCount = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
    private val admission = Semaphore(1, true)
    private val inWorker = ThreadLocal.withInitial { false }
    private val helper = ThreadPoolExecutor(
        workerCount,
        workerCount,
        30L,
        TimeUnit.SECONDS,
        ArrayBlockingQueue(workerCount)
    ) { task ->
        Thread(task, "404BOOM render").apply { isDaemon = true; priority = Thread.NORM_PRIORITY }
    }.apply { allowCoreThreadTimeOut(true) }

    fun <T, R> mapIndexed(items: List<T>, transform: (Int, T) -> R): List<R> =
        mapIndexed(items, workerCount, transform)

    fun <T, R> mapIndexed(items: List<T>, maxParallelism: Int, transform: (Int, T) -> R): List<R> {
        require(maxParallelism > 0)
        // Avoid waiting for batch admission while holding the offline memory lock.
        if (inWorker.get() == true || OfflineFloatAdmission.isHeldByCurrentThread()) return items.mapIndexed { i, item ->
            if (Thread.currentThread().isInterrupted) throw CancellationException("Render interrupted")
            transform(i, item)
        }
        try { admission.acquire() } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw CancellationException("Render interrupted")
        }
        try { return mapAdmitted(items, maxParallelism, transform) } finally { admission.release() }
    }

    // Future.cancel marks a future done before its running callable actually exits.
    // Track physical completion separately, including cancellation before execution.
    private class RenderTask(action: Callable<Unit>) : FutureTask<Unit>(action) {
        private val state = AtomicInteger(0)
        private val exited = CountDownLatch(1)
        override fun run() {
            if (!state.compareAndSet(0, 1)) return
            try { super.run() } finally { exited.countDown() }
        }
        override fun done() {
            if (state.compareAndSet(0, 2)) exited.countDown()
        }
        fun awaitExit() {
            var interrupted = false
            while (true) {
                try { exited.await(); break } catch (_: InterruptedException) { interrupted = true }
            }
            if (interrupted) Thread.currentThread().interrupt()
        }
    }

    private fun <T, R> mapAdmitted(items: List<T>, maxParallelism: Int, transform: (Int, T) -> R): List<R> {
        val rate = OfflineRenderRate.current
        val cores = Runtime.getRuntime().availableProcessors()
        if (items.size < 4 || cores < 4 || maxParallelism == 1) {
            inWorker.set(true)
            return try { items.mapIndexed { i, item ->
                if (Thread.currentThread().isInterrupted) throw CancellationException("Render interrupted")
                transform(i, item)
            } } finally { inWorker.remove() }
        }
        val stripes = minOf(workerCount, maxParallelism, items.size / 2)
        val result = arrayOfNulls<Any>(items.size)
        val aborted = AtomicBoolean(false)
        val futures = ArrayList<RenderTask>(stripes - 1)
        try {
        for (stripe in 1 until stripes) {
            val task = RenderTask(Callable {
                inWorker.set(true)
                try {
                    for (i in stripe until items.size step stripes) {
                        if (aborted.get() || Thread.currentThread().isInterrupted) throw CancellationException("Superseded render")
                        result[i] = OfflineRenderRate.at(rate) { transform(i, items[i]) }
                    }
                } catch (t: Throwable) {
                    aborted.set(true)
                    throw t
                } finally {
                    inWorker.remove()
                }
            })
            futures.add(task)
            helper.execute(task)
        }
            inWorker.set(true)
            try {
                for (i in 0 until items.size step stripes) {
                    if (aborted.get() || Thread.currentThread().isInterrupted) throw CancellationException("Superseded render")
                    result[i] = OfflineRenderRate.at(rate) { transform(i, items[i]) }
                }
            } finally {
                inWorker.remove()
            }
            for (f in futures) f.get()
        } catch (e: InterruptedException) {
            aborted.set(true)
            for (f in futures) f.cancel(true)
            helper.purge()
            for (f in futures) f.awaitExit()
            Thread.currentThread().interrupt()
            throw CancellationException("Render interrupted")
        } catch (e: ExecutionException) {
            aborted.set(true)
            for (f in futures) f.cancel(true)
            helper.purge()
            for (f in futures) f.awaitExit()
            throw (e.cause ?: e)
        } catch (e: Throwable) {
            aborted.set(true)
            for (f in futures) f.cancel(true)
            helper.purge()
            for (f in futures) f.awaitExit()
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
