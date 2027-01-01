package com.dedanche.sp404companion.core.audio

data class Sub808RenderProfile(
    val genre: Sub808Genre?,
    val sampleRate: Int,
    val frames: Int,
    val elapsedNanos: Long,
    val setupNanos: Long,
    val voicesNanos: Long,
    val filtersNanos: Long,
    val finalizationNanos: Long,
    val estimatedShortBytes: Long
) {
    val elapsedMs: Double get() = elapsedNanos / 1_000_000.0
    val setupMs: Double get() = setupNanos / 1_000_000.0
    val voicesMs: Double get() = voicesNanos / 1_000_000.0
    val filtersMs: Double get() = filtersNanos / 1_000_000.0
    val finalizationMs: Double get() = finalizationNanos / 1_000_000.0
}

internal class Sub808StageTiming {
    var voicesNanos = 0L
    var filtersNanos = 0L
    var finalizationNanos = 0L
}

object Sub808Profiler {
    fun profile(
        patch: Sub808Patch,
        overrideNote: Int = patch.rootNote,
        velocity: Int = 127,
        fromNote: Int? = patch.glideFromNote,
        sampleRate: Int = OfflineRenderRate.STANDARD
    ): Sub808RenderProfile {
        val validated = patch.validated()
        val rate = requireNotNull(
            listOf(OfflineRenderRate.STANDARD, OfflineRenderRate.HIGH).find { it == sampleRate }
        ) { "Unsupported Sub808 profile sample rate: $sampleRate" }
        val timing = Sub808StageTiming()
        val started = System.nanoTime()
        val rendered = OfflineRenderRate.at(rate) {
            Sub808Synth.renderProfiled(validated, overrideNote, velocity, fromNote, timing)
        }
        val elapsed = System.nanoTime() - started
        return Sub808RenderProfile(
            genre = validated.genre,
            sampleRate = rate,
            frames = rendered.size,
            elapsedNanos = elapsed,
            setupNanos = (elapsed - timing.voicesNanos - timing.filtersNanos - timing.finalizationNanos).coerceAtLeast(0L),
            voicesNanos = timing.voicesNanos,
            filtersNanos = timing.filtersNanos,
            finalizationNanos = timing.finalizationNanos,
            estimatedShortBytes = rendered.size.toLong() * Short.SIZE_BYTES
        )
    }
}
