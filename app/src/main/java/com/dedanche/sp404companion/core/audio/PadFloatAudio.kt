package com.dedanche.sp404companion.core.audio

/** Optional high-resolution audio tied to the exact legacy playback buffer. */
class PadFloatAudio private constructor(
    playback: ShortArray,
    snapshot: ShortArray,
    samples: FloatArray
) {
    private val playbackRef = java.lang.ref.WeakReference(playback)

    private var payload: Pair<ShortArray, FloatArray>? = snapshot to samples

    @Synchronized
    private fun valid(pcm: ShortArray): FloatArray? {
        val original = playbackRef.get()
        val data = payload ?: return null
        if (original == null || !original.contentEquals(data.first)) {
            payload = null
            return null
        }
        return if (pcm === original) data.second else null
    }

    // A validated binding is a stable cache key. Its samples never escape without a copy.
    internal fun boundTo(pcm: ShortArray): PadFloatAudio? = if (valid(pcm) != null) this else null

    fun resolve(pcm: ShortArray): FloatArray? = valid(pcm)?.copyOf()

    internal fun contentHash(pcm: ShortArray): Int = valid(pcm)?.contentHashCode() ?: 0

    companion object {
        internal fun same(a: PadFloatAudio?, ap: ShortArray?, b: PadFloatAudio?, bp: ShortArray?): Boolean {
            val x = ap?.let { a?.valid(it) }
            val y = bp?.let { b?.valid(it) }
            return x?.contentEquals(y) ?: (y == null)
        }

        fun bind(pcm: ShortArray, samples: FloatArray): PadFloatAudio {
            require(pcm.size == samples.size)
            require(samples.all { it.isFinite() && it in -1f..1f })
            return PadFloatAudio(pcm, pcm.copyOf(), samples.copyOf())
        }
    }
}
