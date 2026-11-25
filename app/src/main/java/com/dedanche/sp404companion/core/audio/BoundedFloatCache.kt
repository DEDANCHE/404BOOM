package com.dedanche.sp404companion.core.audio

/** In-memory LRU; budget counts retained sample payload, not transient copies. */
internal class BoundedFloatCache<K>(private val budget: Long) {
    init { require(budget >= 0) }
    private val entries = LinkedHashMap<K, Pair<FloatArray, Int>>(16, .75f, true)
    private var bytes = 0L
    @Synchronized fun get(key: K): Pair<FloatArray, Int>? = entries[key]?.let { it.first.copyOf() to it.second }
    @Synchronized fun put(key: K, value: Pair<FloatArray, Int>) {
        val (samples, channels) = value
        require(channels in 1..2 && samples.size % channels == 0)
        val size = samples.size.toLong() * 4
        entries.remove(key)?.let { bytes -= it.first.size.toLong() * 4 }
        if (size > budget || size == 0L) return
        while (bytes > budget - size) {
            val iterator = entries.entries.iterator()
            val old = iterator.next()
            bytes -= old.value.first.size.toLong() * 4
            iterator.remove()
        }
        entries[key] = samples.copyOf() to channels
        bytes += size
    }
}
