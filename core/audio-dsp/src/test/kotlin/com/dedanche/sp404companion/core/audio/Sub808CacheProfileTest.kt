package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch

class Sub808CacheProfileTest {
    @Test
    fun previewCacheHitsAndOwnsCopies() {
        val cache = Sub808PreviewCache()
        val patch = Sub808Patch()
        var renders = 0
        val render = {
            renders++
            shortArrayOf(12, -34, 56)
        }

        val first = cache.getOrRender(patch, 36, 100, 38, 48_000, 1, SynthesisRenderProfile.ORIGINAL, render)
        first[0] = 0
        val second = cache.getOrRender(patch, 36, 100, 38, 48_000, 1, SynthesisRenderProfile.ORIGINAL, render)

        assertEquals(1, renders)
        assertEquals(12, second[0].toInt())
        assertEquals(1L, cache.stats().hits)
        assertEquals(1L, cache.stats().misses)
        assertNotEquals(0, cache.stats().bytes)
    }

    @Test
    fun previewCacheKeyIsolatesEveryRenderInput() {
        val cache = Sub808PreviewCache()
        val base = Sub808Patch()
        var renders = 0
        fun get(
            patch: Sub808Patch = base,
            note: Int = 36,
            velocity: Int = 100,
            from: Int? = 38,
            rate: Int = 48_000,
            version: Int = 1,
            profile: SynthesisRenderProfile = SynthesisRenderProfile.ORIGINAL
        ) = cache.getOrRender(patch, note, velocity, from, rate, version, profile) {
            renders++
            shortArrayOf(renders.toShort())
        }

        get()
        get(note = 37)
        get(velocity = 99)
        get(from = 39)
        get(rate = 96_000)
        get(version = 2)
        get(patch = base.copy(drive = base.drive + 0.1f))
        get(profile = SynthesisRenderProfile.EXPRESSIVE)

        assertEquals(8, renders)
        assertEquals(8L, cache.stats().misses)
        assertEquals(0L, cache.stats().hits)
    }

    @Test
    fun cacheClearPreventsGenerationFromLateInsertion() {
        val cache = Sub808PreviewCache()
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val rendering = Thread {
            cache.getOrRender(Sub808Patch(), 36, 127, null, 48_000, 1, SynthesisRenderProfile.ORIGINAL) {
                started.countDown()
                check(finish.await(5, java.util.concurrent.TimeUnit.SECONDS)) { "Timed out waiting to finish render" }
                shortArrayOf(1)
            }
        }
        rendering.start()
        assertTrue("Timed out waiting for render start", started.await(5, java.util.concurrent.TimeUnit.SECONDS))
        cache.clear()
        finish.countDown()
        rendering.join(5_000)
        assertTrue("Render thread did not exit in time", !rendering.isAlive)

        assertEquals(0, cache.stats().entries)
        assertEquals(0L, cache.stats().misses)
    }

    @Test
    fun interactiveRenderUsesCacheButOfflineRenderDoesNot() {
        Sub808Synth.clearPreviewCache()
        try {
            val patch = Sub808Patch(decayMs = 50f, releaseMs = 10f)
            val interactive = OfflineRenderRate.withInteractivePreview(true) {
                Sub808Synth.render(patch) to Sub808Synth.render(patch)
            }
            assertTrue(interactive.first.contentEquals(interactive.second))
            assertEquals(1L, Sub808Synth.previewCacheStats().misses)
            assertEquals(1L, Sub808Synth.previewCacheStats().hits)

            Sub808Synth.render(patch)
            assertEquals(1L, Sub808Synth.previewCacheStats().misses)
        } finally {
            Sub808Synth.clearPreviewCache()
        }
    }

    @Test
    fun interactiveFloatCaptureUsesOwnedFloatCache() {
        Sub808Synth.clearPreviewCache()
        try {
            val patch = Sub808Patch(decayMs = 50f, releaseMs = 10f)
            val first = SynthesisRenderProfile.at(SynthesisRenderProfile.EXPRESSIVE) {
                OfflineRenderRate.withInteractivePreview(true) {
                    FloatRenderCapture.direct { Sub808Synth.render(patch) }
                }
            }
            val second = SynthesisRenderProfile.at(SynthesisRenderProfile.EXPRESSIVE) {
                OfflineRenderRate.withInteractivePreview(true) {
                    FloatRenderCapture.direct { Sub808Synth.render(patch) }
                }
            }
            assertTrue(first.contentEquals(second))
            assertEquals(1L, Sub808Synth.previewCacheStats().misses)
            assertEquals(1L, Sub808Synth.previewCacheStats().hits)
            assertTrue(Sub808Synth.previewCacheStats().bytes >= first.size.toLong() * Float.SIZE_BYTES)
        } finally {
            Sub808Synth.clearPreviewCache()
        }
    }

    @Test
    fun profilerReportsHonestStageShape() {
        val profile = Sub808Profiler.profile(
            Sub808Patch(decayMs = 50f, releaseMs = 10f, genre = Sub808Genre.BOOM_BAP),
            sampleRate = 48_000
        )

        assertTrue(profile.frames > 0)
        assertTrue(profile.elapsedNanos >= profile.voicesNanos)
        assertTrue(profile.elapsedNanos >= profile.filtersNanos)
        assertTrue(profile.elapsedNanos >= profile.finalizationNanos)
        assertTrue(profile.voicesNanos > 0L)
        assertTrue(profile.filtersNanos > 0L)
        assertTrue(profile.finalizationNanos > 0L)
        assertEquals(profile.frames.toLong() * Short.SIZE_BYTES, profile.estimatedShortBytes)
        assertEquals(OfflineRenderRate.STANDARD, profile.sampleRate)
        assertTrue(profile.setupNanos <= profile.elapsedNanos)
    }
}
