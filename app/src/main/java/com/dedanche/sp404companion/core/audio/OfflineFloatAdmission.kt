package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import java.util.concurrent.locks.ReentrantLock

/** Serializes high-memory offline pad pipelines, including nested calls on the same thread.
 * Also tracks selected allocations cumulatively; not a byte-accurate heap budget. Never use in audio callbacks.
 */
internal object OfflineFloatAdmission {
    // Conservative cumulative allocation allowance per outer operation, not a heap measurement.
    private const val MAX_BYTES = 256L * 1024 * 1024
    private class Scope(var bytes: Long = 0)
    private val scope = ThreadLocal<Scope>()
    internal fun charge(elements: Int, bytesPerElement: Int) {
        require(elements >= 0 && bytesPerElement > 0)
        val current = scope.get() ?: return
        val bytes = elements.toLong() * bytesPerElement
        check(bytes <= MAX_BYTES - current.bytes) { "Offline allocation allowance exceeded" }
        current.bytes += bytes
    }
    fun floats(size: Int): FloatArray { charge(size, 4); return FloatArray(size) }
    fun floats(size: Int, init: (Int) -> Float): FloatArray { charge(size, 4); return FloatArray(size, init) }
    fun doubles(size: Int): DoubleArray { charge(size, 8); return DoubleArray(size) }
    fun ints(size: Int): IntArray { charge(size, 4); return IntArray(size) }
    fun bytes(size: Int): ByteArray { charge(size, 1); return ByteArray(size) }
    fun shorts(size: Int): ShortArray { charge(size, 2); return ShortArray(size) }
    fun copy(input: FloatArray, size: Int): FloatArray { charge(size, 4); return input.copyOf(size) }
    private val lock = ReentrantLock(true)
    internal fun isHeldByCurrentThread(): Boolean = lock.isHeldByCurrentThread
    fun <T> run(block: () -> T): T {
        try { lock.lockInterruptibly() } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw CancellationException("Offline render interrupted")
        }
        val outer = scope.get() == null
        try {
            if (outer) scope.set(Scope())
            return block()
        } finally {
            if (outer) scope.remove()
            lock.unlock()
        }
    }
}
