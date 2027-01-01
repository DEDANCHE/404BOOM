package com.dedanche.sp404companion.core.audio

data class ReggaeSkankRenderProfile(
    val style: ReggaeSkankStyle,
    val articulation: ReggaeSkankArticulation,
    val sampleRate: Int,
    val frames: Int,
    val elapsedNanos: Long,
    val setupNanos: Long,
    val voicesNanos: Long,
    val filtersNanos: Long,
    val finalizationNanos: Long,
    val estimatedFloatBytes: Long
) {
    val elapsedMs: Double get() = elapsedNanos / 1_000_000.0
    val setupMs: Double get() = setupNanos / 1_000_000.0
    val voicesMs: Double get() = voicesNanos / 1_000_000.0
    val filtersMs: Double get() = filtersNanos / 1_000_000.0
    val finalizationMs: Double get() = finalizationNanos / 1_000_000.0
}

internal class ReggaeSkankStageTiming {
    var voicesNanos = 0L
    var filtersNanos = 0L
    var finalizationNanos = 0L
}

object ReggaeSkankProfiler {
    fun profile(
        patch: ReggaeSkankPatch,
        sampleRate: Int = ReggaeSkankSynth.SAMPLE_RATE,
        velocity: Int = 127
    ): ReggaeSkankRenderProfile {
        val validated = patch.validated()
        val rate = sampleRate.coerceIn(16_000, 192_000)
        val timing = ReggaeSkankStageTiming()
        val started = System.nanoTime()
        val rendered = ReggaeSkankSynth.renderFloatProfiled(validated, rate, velocity, timing)
        val elapsed = System.nanoTime() - started
        return ReggaeSkankRenderProfile(
            style = validated.style,
            articulation = validated.articulation,
            sampleRate = rate,
            frames = rendered.size,
            elapsedNanos = elapsed,
            setupNanos = (elapsed - timing.voicesNanos - timing.filtersNanos - timing.finalizationNanos).coerceAtLeast(0L),
            voicesNanos = timing.voicesNanos,
            filtersNanos = timing.filtersNanos,
            finalizationNanos = timing.finalizationNanos,
            estimatedFloatBytes = rendered.size.toLong() * Float.SIZE_BYTES
        )
    }
}
