package com.dedanche.sp404companion.core.audio

/** Sound revisions are stored with pad recipes so exact shares regenerate the same PCM. */
enum class SynthesisRenderProfile {
    ORIGINAL,
    WIDEBAND,
    STEEP_FILTERS,
    MULTISTAGE_IIR;

    internal val usesSteepFilters: Boolean
        get() = this == STEEP_FILTERS || this == MULTISTAGE_IIR

    internal companion object {
        val default = MULTISTAGE_IIR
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
