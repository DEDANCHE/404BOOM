package com.dedanche.sp404companion.core.audio

/** Short, channel-coherent preview boundary fade; does not alter HD export. */
internal object PreviewEdgeFade {
    fun apply(pcm: ShortArray, channels: Int, rate: Int) {
        require(channels in 1..2 && pcm.size % channels == 0 && rate > 0)
        val frames = pcm.size / channels
        val n = minOf((rate / 4000).coerceAtLeast(2), frames / 2)
        if (n < 2) { pcm.fill(0); return }
        for (i in 0 until n) {
            val x = i.toDouble() / (n - 1)
            val gain = x * x * (3 - 2 * x)
            for (c in 0 until channels) {
                val a = i * channels + c
                val b = (frames - 1 - i) * channels + c
                pcm[a] = (pcm[a] * gain).toInt().toShort()
                pcm[b] = (pcm[b] * gain).toInt().toShort()
            }
        }
    }
}
