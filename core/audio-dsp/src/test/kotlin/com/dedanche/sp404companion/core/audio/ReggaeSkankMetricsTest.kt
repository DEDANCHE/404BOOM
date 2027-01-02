package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch

class ReggaeSkankMetricsTest {
    @Test
    fun previewCacheReturnsOwnedCopiesAndReportsHits() {
        val cache = ReggaeSkankPreviewCache()
        val patch = ReggaeSkankPatch(seed = 91)
        var renders = 0
        val first = cache.getOrRender(patch, 48_000, 127) {
            renders++
            floatArrayOf(0.25f, -0.5f, 0.75f)
        }
        first[0] = 1f
        val second = cache.getOrRender(patch, 48_000, 127) {
            renders++
            floatArrayOf(0f)
        }

        assertEquals(1, renders)
        assertEquals(0.25f, second[0], 0f)
        assertEquals(1, cache.stats().hits)
        assertEquals(1, cache.stats().misses)
        assertTrue(cache.stats().hitRate > 0.49)
    }

    @Test
    fun analyzerAndProfilerProduceFiniteDeterministicMetrics() {
        val patch = ReggaeSkankPatch(
            style = ReggaeSkankStyle.ORGAN_BUBBLE,
            articulation = ReggaeSkankArticulation.MUTED,
            seed = 73
        )
        val first = ReggaeSkankSynth.renderFloat(patch, 48_000)
        val second = ReggaeSkankSynth.renderFloat(patch, 48_000)
        val metrics = ReggaeSkankAnalyzer.analyze(first, 48_000)

        assertTrue(first.contentEquals(second))
        assertTrue(metrics.rmsDbfs.isFinite())
        assertTrue(metrics.peak in 0f..1f)
        assertTrue(metrics.crestDb.isFinite())
        assertTrue(metrics.centroidHz.isFinite())
        assertTrue(metrics.fingerprint.matches(Regex("[0-9a-f]{16}")))

        val profile = ReggaeSkankProfiler.profile(patch, 48_000)
        assertEquals(first.size, profile.frames)
        assertTrue(profile.elapsedNanos > 0L)
        assertEquals(first.size.toLong() * Float.SIZE_BYTES, profile.estimatedFloatBytes)

        assertEquals(0, ReggaeSkankAnalyzer.analyze(FloatArray(0), 48_000).frames)
        assertEquals(0f, ReggaeSkankAnalyzer.analyze(FloatArray(1), 48_000).centroidHz, 0f)
        assertEquals(0f, ReggaeSkankAnalyzer.dominantFrequency(FloatArray(0), 48_000), 0f)
    }

    @Test
    fun cacheClearDuringRenderPreventsLateInsertion() {
        val cache = ReggaeSkankPreviewCache()
        val patch = ReggaeSkankPatch(seed = 92)
        val renderStarted = CountDownLatch(1)
        val finishRender = CountDownLatch(1)
        val rendering = Thread {
            cache.getOrRender(patch, 48_000, 127) {
                renderStarted.countDown()
                check(finishRender.await(5, java.util.concurrent.TimeUnit.SECONDS)) { "Timed out waiting to finish render" }
                floatArrayOf(0.5f)
            }
        }
        rendering.start()
        assertTrue("Timed out waiting for render start", renderStarted.await(5, java.util.concurrent.TimeUnit.SECONDS))
        cache.clear()
        finishRender.countDown()
        rendering.join(5_000)
        assertTrue("Render thread did not exit in time", !rendering.isAlive)

        assertEquals(0, cache.stats().entries)
    }

    @Test
    fun interactiveSynthPreviewUsesTheSkCache() {
        ReggaeSkankSynth.clearPreviewCache()
        try {
            val patch = ReggaeSkankPatch(seed = 404)
            val (first, second) = OfflineRenderRate.withInteractivePreview(true) {
                ReggaeSkankSynth.renderFloat(patch, 48_000) to
                    ReggaeSkankSynth.renderFloat(patch, 48_000)
            }
            assertTrue(first.contentEquals(second))
            assertEquals(1L, ReggaeSkankSynth.previewCacheStats().misses)
            assertEquals(1L, ReggaeSkankSynth.previewCacheStats().hits)
            assertEquals(1, ReggaeSkankSynth.previewCacheStats().entries)
        } finally {
            ReggaeSkankSynth.clearPreviewCache()
        }
    }

    @Test
    fun documentationTableUsesStableNamedFixtures() {
        val first = ReggaeSkankAnalyzer.documentationMarkdown()
        val second = ReggaeSkankAnalyzer.documentationMarkdown()
        assertEquals(first, second)
        assertTrue(first.contains("Strat loud"))
        assertTrue(first.contains("Hammond organ"))
        assertTrue(first.contains("Nyabinghi nylon"))
    }

    @Test
    fun fixedAudioSignaturesDetectSkankRegressions() {
        val cases = listOf(
            ReggaeSkankAnalyzer.calibratedFixture(ReggaeSkankStyle.STRAT_CHOP, ReggaeSkankArticulation.CHOP, 60, 31) to "c189fc5bd2c145f8",
            ReggaeSkankAnalyzer.calibratedFixture(ReggaeSkankStyle.STRAT_CHOP, ReggaeSkankArticulation.SOFT, 60, 31) to "927fca2e5adb4d09",
            ReggaeSkankAnalyzer.calibratedFixture(ReggaeSkankStyle.PIANO_BANG, ReggaeSkankArticulation.CHOP, 60, 32) to "9c305158dd0e91f8",
            ReggaeSkankAnalyzer.calibratedFixture(ReggaeSkankStyle.ORGAN_BUBBLE, ReggaeSkankArticulation.CHOP, 60, 33) to "2354eb0c959c28f4",
            ReggaeSkankAnalyzer.calibratedFixture(ReggaeSkankStyle.NYABINGHI, ReggaeSkankArticulation.CHOP, 60, 34) to "b5a4b262502c60f6"
        )
        val actual = cases.map { (patch, _) ->
            val rendered = ReggaeSkankSynth.renderFloat(patch.validated(), 48_000)
            ReggaeSkankAnalyzer.analyze(rendered, 48_000).fingerprint
        }
        val expected = cases.map { it.second }
        assertEquals(expected.joinToString("\n"), actual.joinToString("\n"))
    }

    @Test
    fun highSkankWaveguideStaysInTuneAtLowSampleRates() {
        val patch = ReggaeSkankAnalyzer.calibratedFixture(
            ReggaeSkankStyle.STRAT_CHOP,
            ReggaeSkankArticulation.CHOP,
            rootMidi = 76,
            seed = 731
        ).copy(voicing = 6, inversion = 2)
        val expected = ReggaeSkankSynth.chordNotesHz(patch).max()
        for (sampleRate in listOf(16_000, 32_000, 44_100, 48_000, 96_000)) {
            val rendered = ReggaeSkankSynth.renderFloat(patch, sampleRate)
            val actual = ReggaeSkankAnalyzer.dominantFrequency(
                rendered, sampleRate, 2400.0, 3200.0
            )
            assertEquals("Pitch drift at ${sampleRate}Hz", expected, actual.toDouble(), expected * 0.03)
        }
    }
}
