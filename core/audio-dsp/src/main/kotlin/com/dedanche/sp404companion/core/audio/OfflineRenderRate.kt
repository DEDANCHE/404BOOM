package com.dedanche.sp404companion.core.audio

/** Scoped offline render clock; playback and USB retain their 48 kHz contract. */
object OfflineRenderRate {
    const val HIGH = 96000
    const val STANDARD = 48000
    private val local = ThreadLocal<Int>()
    val current: Int get() = local.get() ?: STANDARD
    fun <T> at(rate: Int, block: () -> T): T {
        require(rate == STANDARD || rate == HIGH)
        val previous = local.get()
        local.set(rate)
        return try {
            block()
        } finally {
            if (previous == null) local.remove() else local.set(previous)
        }
    }
}
