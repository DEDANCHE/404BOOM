package com.dedanche.sp404companion.core.audio

internal fun availableCacheBudget(cap: Long): Long {
    val runtime = Runtime.getRuntime()
    val remaining = runtime.maxMemory() - runtime.totalMemory() + runtime.freeMemory()
    return when {
        remaining < runtime.maxMemory() / 10 -> 0L
        remaining < runtime.maxMemory() / 4 -> cap / 3
        else -> cap
    }
}

/** Retains only generated preview PCM. Stored audio and Float32 exports bypass this cache. */
class KitPreviewCache {
    private val maxBytes = minOf(8L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 32)
    private data class Key(val pad: KitPad, val interactive: Boolean)
    private val entries = LinkedHashMap<Key, PreviewPcm>(16, 0.75f, true)
    private var bytes = 0L
    private var generation = 0L

    class PreviewPcm(val mono: ShortArray, val stereo: ShortArray?) {
        val bytes = (mono.size.toLong() + (stereo?.size ?: 0)) * Short.SIZE_BYTES
    }

    @Synchronized
    fun get(key: KitPad, interactive: Boolean = false): PreviewPcm? = entries[Key(key, interactive)]

    @Synchronized
    fun clear() {
        generation++
        entries.clear()
        bytes = 0L
    }

    fun put(key: KitPad, pad: KitPad, interactive: Boolean = false) {
        val size = (pad.pcm.size.toLong() + (pad.stereoPcm?.size ?: 0)) * Short.SIZE_BYTES
        val budget = availableCacheBudget(maxBytes)
        if (budget == 0L) {
            clear()
            return
        }
        val cacheKey = Key(key, interactive)
        val ticket = synchronized(this) {
            // Reclaim excess entries even on a duplicate or oversized insertion.
            if (bytes > budget) {
                val oldest = entries.values.iterator()
                while (bytes > budget && oldest.hasNext()) {
                    bytes -= oldest.next().bytes
                    oldest.remove()
                }
            }
            if (size == 0L || size > budget || entries[cacheKey] != null) return
            generation
        }
        // Callers can edit their own PCM arrays. A retained entry always owns its copies.
        val preview = PreviewPcm(
            pad.pcm.copyInto(OfflineFloatAdmission.shorts(pad.pcm.size)),
            pad.stereoPcm?.let { it.copyInto(OfflineFloatAdmission.shorts(it.size)) }
        )
        synchronized(this) {
            if (ticket != generation || entries[cacheKey] != null) return
            // The heap may have crossed a pressure threshold while copying outside the lock.
            val liveBudget = minOf(budget, availableCacheBudget(maxBytes))
            if (liveBudget == 0L) {
                generation++
                entries.clear()
                bytes = 0L
                return
            }
            if (size > liveBudget) return
            entries[cacheKey] = preview
            bytes += preview.bytes
            if (bytes <= liveBudget && entries.size <= 128) return
            val oldest = entries.values.iterator()
            while (bytes > liveBudget || entries.size > 128) {
                bytes -= oldest.next().bytes
                oldest.remove()
            }
        }
    }
}

data class RawSynthKey(
    val pad: KitPad,
    val velocity: Int,
    val sampleRate: Int,
    val profile: SynthesisRenderProfile
)

/**
 * Bounded LRU cache of pre-shaping Float32 buffers from [renderPatchFloat], so
 * [reshapeActiveKitInPlace] (MasterColor / TailLimit / Level changes) skips full resynthesis.
 */
class RawSynthCache {
    private val maxBytes = minOf(24L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 16)
    private val entries = LinkedHashMap<RawSynthKey, FloatArray>(16, 0.75f, true)
    private var bytes = 0L
    private var generation = 0L

    @Synchronized
    fun get(key: RawSynthKey): FloatArray? = entries[key]

    @Synchronized
    fun clear() {
        generation++
        entries.clear()
        bytes = 0L
    }

    fun put(key: RawSynthKey, samples: FloatArray) {
        val size = samples.size.toLong() * Float.SIZE_BYTES
        val budget = availableCacheBudget(maxBytes)
        if (budget == 0L) {
            clear()
            return
        }
        val ticket = synchronized(this) {
            // Reclaim excess entries even on a duplicate or oversized insertion.
            if (bytes > budget) {
                val oldest = entries.values.iterator()
                while (bytes > budget && oldest.hasNext()) {
                    bytes -= oldest.next().size.toLong() * Float.SIZE_BYTES
                    oldest.remove()
                }
            }
            if (size == 0L || size > budget || entries[key] != null) return
            generation
        }
        val copy = OfflineFloatAdmission.copy(samples, samples.size)
        synchronized(this) {
            if (ticket != generation || entries[key] != null) return
            val liveBudget = minOf(budget, availableCacheBudget(maxBytes))
            if (liveBudget == 0L) {
                generation++
                entries.clear()
                bytes = 0L
                return
            }
            if (size > liveBudget) return
            entries[key] = copy
            bytes += size
            if (bytes <= liveBudget && entries.size <= 64) return
            val oldest = entries.values.iterator()
            while (bytes > liveBudget || entries.size > 64) {
                bytes -= oldest.next().size.toLong() * Float.SIZE_BYTES
                oldest.remove()
            }
        }
    }
}
