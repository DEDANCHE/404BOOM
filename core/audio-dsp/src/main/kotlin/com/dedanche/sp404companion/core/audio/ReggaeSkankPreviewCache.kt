package com.dedanche.sp404companion.core.audio

data class ReggaeSkankPreviewCacheStats(
    val entries: Int,
    val bytes: Long,
    val hits: Long,
    val misses: Long
) {
    val hitRate: Double get() = if (hits + misses == 0L) 0.0 else hits.toDouble() / (hits + misses)
}

internal class ReggaeSkankPreviewCache {
    private data class Key(
        val patch: ReggaeSkankPatch,
        val sampleRate: Int,
        val velocity: Int
    )

    private val maxBytes = minOf(12L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 24)
    private val entries = LinkedHashMap<Key, FloatArray>(16, 0.75f, true)
    private var bytes = 0L
    private var hits = 0L
    private var misses = 0L
    private var generation = 0L

    fun getOrRender(
        patch: ReggaeSkankPatch,
        sampleRate: Int,
        velocity: Int,
        render: () -> FloatArray
    ): FloatArray {
        val key = Key(patch.validated(), sampleRate.coerceIn(16_000, 192_000), velocity.coerceIn(1, 127))
        val ticket = synchronized(this) {
            val cached = entries[key]
            if (cached != null) {
                hits++
                return cached.copyOf()
            }
            misses++
            generation
        }

        val rendered = render()
        val size = rendered.size.toLong() * Float.SIZE_BYTES
        val budget = availableCacheBudget(maxBytes)
        if (budget == 0L) {
            clear()
            return rendered
        }
        if (size == 0L || size > budget) return rendered
        val copy = rendered.copyOf()
        synchronized(this) {
            if (ticket != generation || entries.containsKey(key)) return rendered
            val liveBudget = minOf(budget, availableCacheBudget(maxBytes))
            if (size > liveBudget) return rendered
            evictTo(liveBudget - size)
            entries[key] = copy
            bytes += size
            evictTo(liveBudget)
        }
        return rendered
    }

    @Synchronized
    fun clear() {
        generation++
        entries.clear()
        bytes = 0L
        hits = 0L
        misses = 0L
    }

    @Synchronized
    fun stats(): ReggaeSkankPreviewCacheStats =
        ReggaeSkankPreviewCacheStats(entries.size, bytes, hits, misses)

    private fun evictTo(limit: Long) {
        if (limit < 0L) {
            entries.clear()
            bytes = 0L
            return
        }
        val iterator = entries.entries.iterator()
        while (bytes > limit && iterator.hasNext()) {
            val eldest = iterator.next()
            bytes -= eldest.value.size.toLong() * Float.SIZE_BYTES
            iterator.remove()
        }
    }
}
