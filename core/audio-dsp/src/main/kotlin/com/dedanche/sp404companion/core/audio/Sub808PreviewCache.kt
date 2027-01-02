package com.dedanche.sp404companion.core.audio

data class Sub808PreviewCacheStats(
    val entries: Int,
    val bytes: Long,
    val hits: Long,
    val misses: Long
) {
    val hitRate: Double get() = if (hits + misses == 0L) 0.0 else hits.toDouble() / (hits + misses)
}

internal class Sub808PreviewCache {
    private data class Key(
        val patch: Sub808Patch,
        val overrideNote: Int,
        val velocity: Int,
        val fromNote: Int?,
        val sampleRate: Int,
        val renderVersion: Int,
        val profile: SynthesisRenderProfile
    )

    private val maxBytes = minOf(16L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 24)
    private val entries = LinkedHashMap<Key, ShortArray>(16, 0.75f, true)
    private val floatEntries = LinkedHashMap<Key, FloatArray>(16, 0.75f, true)
    private var bytes = 0L
    private var hits = 0L
    private var misses = 0L
    private var generation = 0L

    fun getOrRender(
        patch: Sub808Patch,
        overrideNote: Int,
        velocity: Int,
        fromNote: Int?,
        sampleRate: Int,
        renderVersion: Int,
        profile: SynthesisRenderProfile,
        render: () -> ShortArray
    ): ShortArray {
        val key = Key(
            patch = patch.validated(),
            overrideNote = overrideNote.coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE),
            velocity = velocity.coerceIn(1, 127),
            fromNote = fromNote?.coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE),
            sampleRate = sampleRate,
            renderVersion = renderVersion,
            profile = profile
        )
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
        val size = rendered.size.toLong() * Short.SIZE_BYTES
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

    fun getOrRenderFloat(
        patch: Sub808Patch,
        overrideNote: Int,
        velocity: Int,
        fromNote: Int?,
        sampleRate: Int,
        renderVersion: Int,
        profile: SynthesisRenderProfile,
        render: () -> FloatArray,
        replay: (FloatArray) -> Unit
    ) {
        val key = Key(
            patch = patch.validated(),
            overrideNote = overrideNote.coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE),
            velocity = velocity.coerceIn(1, 127),
            fromNote = fromNote?.coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE),
            sampleRate = sampleRate,
            renderVersion = renderVersion,
            profile = profile
        )
        var cached: FloatArray? = null
        val ticket = synchronized(this) {
            floatEntries[key]?.let {
                hits++
                cached = it.copyOf()
                generation
            } ?: run {
                misses++
                generation
            }
        }
        if (cached != null) {
            replay(checkNotNull(cached))
            return
        }
        val rendered = render()
        val size = rendered.size.toLong() * Float.SIZE_BYTES
        val budget = availableCacheBudget(maxBytes)
        if (budget == 0L) {
            clear()
            return
        }
        if (size == 0L || size > budget) return
        val copy = rendered.copyOf()
        synchronized(this) {
            if (ticket != generation || floatEntries.containsKey(key)) return
            val liveBudget = minOf(budget, availableCacheBudget(maxBytes))
            if (size > liveBudget) return
            evictTo(liveBudget - size)
            floatEntries[key] = copy
            bytes += size
            evictTo(liveBudget)
        }
    }

    @Synchronized
    fun clear() {
        generation++
        entries.clear()
        floatEntries.clear()
        bytes = 0L
        hits = 0L
        misses = 0L
    }

    @Synchronized
    fun stats(): Sub808PreviewCacheStats =
        Sub808PreviewCacheStats(entries.size + floatEntries.size, bytes, hits, misses)

    private fun evictTo(limit: Long) {
        if (limit < 0L) {
            entries.clear()
            floatEntries.clear()
            bytes = 0L
            return
        }
        val iterator = entries.entries.iterator()
        val floatIterator = floatEntries.entries.iterator()
        while (bytes > limit && (iterator.hasNext() || floatIterator.hasNext())) {
            if (iterator.hasNext()) {
                val eldest = iterator.next()
                bytes -= eldest.value.size.toLong() * Short.SIZE_BYTES
                iterator.remove()
            }
            if (bytes > limit && floatIterator.hasNext()) {
                val eldest = floatIterator.next()
                bytes -= eldest.value.size.toLong() * Float.SIZE_BYTES
                floatIterator.remove()
            }
        }
    }
}
