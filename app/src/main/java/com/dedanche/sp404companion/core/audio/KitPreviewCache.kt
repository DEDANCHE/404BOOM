package com.dedanche.sp404companion.core.audio

/** Retains only generated preview PCM. Stored audio and Float32 exports bypass this cache. */
internal class KitPreviewCache {
    private val maxBytes = minOf(8L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 32)
    private val entries = LinkedHashMap<KitPad, PreviewPcm>(16, 0.75f, true)
    private var bytes = 0L

    internal class PreviewPcm(val mono: ShortArray, val stereo: ShortArray?) {
        val bytes = (mono.size.toLong() + (stereo?.size ?: 0)) * Short.SIZE_BYTES
    }

    @Synchronized
    fun get(key: KitPad): PreviewPcm? = entries[key]

    fun put(key: KitPad, pad: KitPad) {
        val size = (pad.pcm.size.toLong() + (pad.stereoPcm?.size ?: 0)) * Short.SIZE_BYTES
        if (size == 0L || size > maxBytes) return
        // Callers can edit their own PCM arrays. A retained entry always owns its copies.
        val preview = PreviewPcm(pad.pcm.copyOf(), pad.stereoPcm?.copyOf())
        synchronized(this) {
            bytes += preview.bytes - (entries.put(key, preview)?.bytes ?: 0)
            val oldest = entries.values.iterator()
            while (bytes > maxBytes || entries.size > 128) {
                bytes -= oldest.next().bytes
                oldest.remove()
            }
        }
    }
}
