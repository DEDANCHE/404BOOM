package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import java.util.concurrent.Semaphore
import java.lang.ref.ReferenceQueue
import java.lang.ref.WeakReference

class OfflineAllocationLimitException :
    IllegalStateException("Shared offline allocation allowance exceeded")

/** Bounds concurrent high-memory offline pad pipelines (reentrant on the same thread).
 * Also tracks selected allocations cumulatively; tracked arrays remain charged until GC clears their weak references; not a byte-accurate heap budget. Never use in audio callbacks.
 */
object OfflineFloatAdmission {
    // Conservative cumulative allocation allowance per outer operation, not a heap measurement.
    private val MAX_BYTES = minOf(256L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 2)
    private var chargedBytes = 0L
    private val budgetLock = Any()
    private val maxConcurrent = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
    private val permits = Semaphore(maxConcurrent, true)
    private class Scope(var bytes: Long = 0, var depth: Int = 0)
    private val queue = ReferenceQueue<Any>()
    private class Allocation(value: Any, val bytes: Long, queue: ReferenceQueue<Any>) : WeakReference<Any>(value, queue)
    private val live = HashSet<Allocation>()
    private var liveBytes = 0L
    private fun reap() {
        while (true) {
            val ref = queue.poll() as? Allocation ?: break
            if (live.remove(ref)) liveBytes -= ref.bytes
        }
    }
    private fun tryReserve(bytes: Long, scanCleared: Boolean = false): Boolean = synchronized(budgetLock) {
        reap()
        if (scanCleared && bytes > MAX_BYTES - chargedBytes - liveBytes) {
            // The GC can clear a reference before the reference handler enqueues it.
            val entries = live.iterator()
            while (entries.hasNext()) {
                val ref = entries.next()
                if (ref.get() == null) {
                    liveBytes -= ref.bytes
                    entries.remove()
                }
            }
        }
        if (bytes > MAX_BYTES - chargedBytes - liveBytes) return@synchronized false
        liveBytes += bytes
        true
    }
    private fun ensureCapacityLocked(bytes: Long) {
        reap()
        if (bytes > MAX_BYTES - chargedBytes - liveBytes) {
            System.gc()
            reap()
            if (bytes > MAX_BYTES - chargedBytes - liveBytes) {
                val entries = live.iterator()
                while (entries.hasNext()) {
                    val ref = entries.next()
                    if (ref.get() == null) {
                        liveBytes -= ref.bytes
                        entries.remove()
                    }
                }
            }
            if (bytes > MAX_BYTES - chargedBytes - liveBytes) throw OfflineAllocationLimitException()
        }
    }
    private fun <T : Any> allocate(size: Int, width: Int, factory: () -> T): T {
        require(size >= 0)
        RenderCancellation.checkpoint(0)
        val bytes = size.toLong() * width
        if (bytes > MAX_BYTES) throw OfflineAllocationLimitException()
        if (!tryReserve(bytes)) {
            System.gc()
            if (!tryReserve(bytes, scanCleared = true)) throw OfflineAllocationLimitException()
        }
        try {
            val value = factory()
            synchronized(budgetLock) { live.add(Allocation(value, bytes, queue)) }
            return value
        } catch (t: Throwable) {
            synchronized(budgetLock) { liveBytes -= bytes }
            throw t
        }
    }
    private val scope = ThreadLocal<Scope>()
    fun charge(elements: Int, bytesPerElement: Int) {
        require(elements >= 0 && bytesPerElement > 0)
        val current = scope.get() ?: return
        val bytes = elements.toLong() * bytesPerElement
        synchronized(budgetLock) {
            ensureCapacityLocked(bytes)
            chargedBytes += bytes
            current.bytes += bytes
        }
    }
    fun floats(size: Int) = allocate(size, 4) { FloatArray(size) }
    fun floats(size: Int, init: (Int) -> Float) = allocate(size, 4) { FloatArray(size) { RenderCancellation.checkpoint(it); init(it) } }
    fun doubles(size: Int) = allocate(size, 8) { DoubleArray(size) }
    fun ints(size: Int) = allocate(size, 4) { IntArray(size) }
    fun bytes(size: Int) = allocate(size, 1) { ByteArray(size) }
    fun shorts(size: Int) = allocate(size, 2) { ShortArray(size) }
    fun copy(input: FloatArray, size: Int) = allocate(size, 4) {
        FloatArray(size).also { out ->
            if (size > 0 && input.isNotEmpty()) {
                input.copyInto(out, 0, 0, minOf(input.size, size))
            }
        }
    }
    fun shorts(size: Int, init: (Int) -> Short) = allocate(size, 2) { ShortArray(size) { RenderCancellation.checkpoint(it); init(it) } }
    fun doubles(size: Int, init: (Int) -> Double) = allocate(size, 8) { DoubleArray(size) { RenderCancellation.checkpoint(it); init(it) } }
    fun isHeldByCurrentThread(): Boolean = (scope.get()?.depth ?: 0) > 0
    fun <T> run(block: () -> T): T {
        val existing = scope.get()
        val outer = existing == null
        if (outer) {
            try { permits.acquire() } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw CancellationException("Offline render interrupted")
            }
        }
        val active = existing ?: Scope().also { scope.set(it) }
        active.depth++
        try {
            return block()
        } finally {
            active.depth--
            if (outer) {
                synchronized(budgetLock) { chargedBytes -= active.bytes }
                scope.remove()
                permits.release()
            }
        }
    }
}
