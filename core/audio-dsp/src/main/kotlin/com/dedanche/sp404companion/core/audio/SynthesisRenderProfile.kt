package com.dedanche.sp404companion.core.audio

/** Sound revisions are stored with pad recipes so exact shares regenerate the same PCM. */
enum class SynthesisRenderProfile {
    ORIGINAL,
    WIDEBAND,
    STEEP_FILTERS,
    MULTISTAGE_IIR,
    DYNAMIC_EXCITATION,
    EXPRESSIVE;

    val expressive: Boolean get() = this == EXPRESSIVE
    val dynamicExcitation: Boolean get() = this == DYNAMIC_EXCITATION || expressive
    val usesMultistageIir: Boolean get() = this == MULTISTAGE_IIR || dynamicExcitation

    val usesSteepFilters: Boolean
        get() = this == STEEP_FILTERS || usesMultistageIir

    companion object {
        val default = EXPRESSIVE
        private val active = ThreadLocal<SynthesisRenderProfile>()
        val current: SynthesisRenderProfile get() = active.get() ?: default

        fun <T> at(profile: SynthesisRenderProfile, block: () -> T): T {
            val previous = active.get()
            active.set(profile)
            return try {
                block()
            } finally {
                if (previous == null) active.remove() else active.set(previous)
            }
        }
    }
}
