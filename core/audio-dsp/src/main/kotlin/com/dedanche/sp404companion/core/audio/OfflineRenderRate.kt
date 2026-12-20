package com.dedanche.sp404companion.core.audio

/** Scoped offline render clock; playback and USB retain their 48 kHz contract. */
object OfflineRenderRate {
    const val HIGH = 96000
    const val STANDARD = 48000
    private val local = ThreadLocal<Int>()
    private val previewLocal = ThreadLocal<Boolean>()
    val current: Int get() = local.get() ?: STANDARD
    val isInteractivePreview: Boolean get() = previewLocal.get() == true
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
    fun <T> withInteractivePreview(enabled: Boolean, block: () -> T): T {
        val previous = previewLocal.get()
        previewLocal.set(enabled)
        return try {
            block()
        } finally {
            if (previous == null) previewLocal.remove() else previewLocal.set(previous)
        }
    }
}
