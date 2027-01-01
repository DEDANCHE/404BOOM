package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.Semaphore
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Bounded helper threads plus the caller: bounded CPU parallelism without changing seeded patch order. */
object AudioRenderWorkers {
    private val workerCount = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(2, 8)
    private val admission = Semaphore(1, true)
    private val inWorker = ThreadLocal.withInitial { false }
    private val helper = ThreadPoolExecutor(
        workerCount,
        workerCount,
        30L,
        TimeUnit.SECONDS,
        ArrayBlockingQueue(workerCount)
    ) { task ->
        Thread(task, "404BOOM render").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
    }.apply { allowCoreThreadTimeOut(true) }

    fun <T, R> mapIndexed(items: List<T>, transform: (Int, T) -> R): List<R> =
        mapIndexed(items, workerCount, transform)

    fun <T, R> mapIndexed(items: List<T>, maxParallelism: Int, transform: (Int, T) -> R): List<R> {
        require(maxParallelism > 0)
        // Avoid waiting for batch admission while holding the offline memory lock.
        // A single knob edit must not queue behind a whole bank. Serial work needs no pool permit.
        if (inWorker.get() == true || OfflineFloatAdmission.isHeldByCurrentThread()) return items.mapIndexed { i, item ->
            if (Thread.currentThread().isInterrupted) throw CancellationException("Render interrupted")
            transform(i, item)
        }
        if (items.size < 4 || maxParallelism == 1) return mapAdmitted(items, 1, transform)
        try { admission.acquire() } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw CancellationException("Render interrupted")
        }
        try { return mapAdmitted(items, maxParallelism, transform) } finally { admission.release() }
    }

    // Future.cancel marks a future done before its running callable actually exits.
    // Track physical completion separately, including cancellation before execution.
    private class RenderTask(action: Callable<Unit>, private val completed: ArrayBlockingQueue<RenderTask>) : FutureTask<Unit>(action) {
        private val state = AtomicInteger(0)
        private val exited = CountDownLatch(1)
        override fun run() {
            if (!state.compareAndSet(0, 1)) return
            try { super.run() } finally { exited.countDown() }
        }
        override fun done() {
            if (state.compareAndSet(0, 2)) exited.countDown()
            completed.add(this)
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
        val cores = Runtime.getRuntime().availableProcessors()
        val runtime = Runtime.getRuntime()
        val remainingMiB = (runtime.maxMemory() - runtime.totalMemory() + runtime.freeMemory()) / (1024L * 1024L)
        if (items.size < 4 || cores < 4 || maxParallelism == 1 || remainingMiB < 48) {
            inWorker.set(true)
            return try { items.mapIndexed { i, item ->
                if (Thread.currentThread().isInterrupted) throw CancellationException("Render interrupted")
                transform(i, item)
            } } finally { inWorker.remove() }
        }
        val rate = OfflineRenderRate.current
        val profile = SynthesisRenderProfile.current
        val preview = OfflineRenderRate.isInteractivePreview
        val heapMiB = runtime.maxMemory() / (1024L * 1024L)
        val memoryLimit = when {
            remainingMiB < 96 || heapMiB <= 256 -> 2
            remainingMiB < 192 || heapMiB <= 512 -> 3
            heapMiB <= 1024 -> 5
            else -> workerCount
        }
        val cpuLimit = (cores - if (preview) 2 else 1).coerceAtLeast(2)
        val stripes = minOf(workerCount, maxParallelism, items.size / 2, memoryLimit, cpuLimit)
        // Give each worker its first pad, then let idle workers pick up the next one.
        val nextIndex = AtomicInteger(stripes)
        val result = arrayOfNulls<Any>(items.size)
        val firstFailure = AtomicReference<Throwable>()
        val completed = ArrayBlockingQueue<RenderTask>(stripes - 1)
        val futures = ArrayList<RenderTask>(stripes - 1)

        fun renderStripe(stripe: Int) {
            inWorker.set(true)
            try {
                var i = stripe
                while (i < items.size) {
                    if (firstFailure.get() != null) return
                    if (Thread.currentThread().isInterrupted) throw CancellationException("Render interrupted")
                    result[i] = transform(i, items[i])
                    i = nextIndex.getAndIncrement()
                }
            } catch (t: Throwable) {
                firstFailure.compareAndSet(null, t)
                throw t
            } finally {
                inWorker.remove()
            }
        }

        try {
            for (stripe in 1 until stripes) {
                val task = RenderTask(Callable {
                    OfflineRenderRate.at(rate) {
                        OfflineRenderRate.withInteractivePreview(preview) {
                            SynthesisRenderProfile.at(profile) { renderStripe(stripe) }
                        }
                    }
                }, completed)
                futures.add(task)
                helper.execute(task)
            }
            renderStripe(0)
            firstFailure.get()?.let { throw it }
            // Observe failed stripes without first waiting for slower stripes in submission order.
            repeat(futures.size) { completed.take().get() }
        } catch (t: Throwable) {
            val cause = firstFailure.updateAndGet { it ?: if (t is ExecutionException) t.cause ?: t else t }
            for (f in futures) f.cancel(true)
            helper.purge()
            for (f in futures) f.awaitExit()
            if (t is InterruptedException) {
                Thread.currentThread().interrupt()
                if (cause === t) throw CancellationException("Render interrupted").apply { initCause(t) }
            }
            throw cause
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
