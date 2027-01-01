package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Sub808MetricsTest {
    @Test
    fun allConcreteGenresProduceFinite48kFixtures() {
        assertEquals(
            "Every current concrete genre must have a fixture.",
            Sub808Genre.entries.count { it != Sub808Genre.ANY },
            Sub808Analyzer.fixtures().size
        )
        for (fixture in Sub808Analyzer.fixtures()) {
            val rendered = Sub808Analyzer.renderFixture(fixture)
            val metrics = Sub808Analyzer.analyze(rendered, 48_000)
            assertTrue("${fixture.genre} has no output", rendered.size > 1)
            assertEquals(48_000, metrics.sampleRate)
            assertEquals(fixture.genre, fixture.patch.genre)
            assertTrue("${fixture.genre} RMS is not finite", metrics.rmsDbfs.isFinite())
            assertTrue("${fixture.genre} peak is invalid", metrics.peak in 0f..1f)
            assertTrue("${fixture.genre} crest is not finite", metrics.crestDb.isFinite())
            assertTrue("${fixture.genre} centroid is not finite", metrics.centroidHz.isFinite())
            assertTrue("${fixture.genre} fundamental is invalid", metrics.dominantFundamentalHz in 20f..180f)
            assertTrue("${fixture.genre} DC is not finite", metrics.dcOffset.isFinite())
            assertEquals(
                "${fixture.genre} band ratios do not sum to one",
                1f,
                metrics.lowBandRatio + metrics.midBandRatio + metrics.highBandRatio,
                1e-5f
            )
            assertTrue(metrics.fingerprint.matches(Regex("[0-9a-f]{16}")))
            assertTrue(rendered.contentEquals(Sub808Analyzer.renderFixture(fixture)))
        }
    }

    @Test
    fun analyzerHandlesSilenceAndNonFiniteInput() {
        val silent = Sub808Analyzer.analyze(FloatArray(7_200), 48_000)
        assertEquals(-240f, silent.rmsDbfs, 0f)
        assertEquals(0f, silent.peak, 0f)
        assertEquals(0f, silent.crestDb, 0f)
        assertEquals(0f, silent.dcOffset, 0f)
        assertEquals(0f, silent.lowBandRatio, 0f)

        val dirty = floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, 0.5f)
        val metrics = Sub808Analyzer.analyze(dirty, 48_000)
        assertTrue(metrics.rmsDbfs.isFinite())
        assertTrue(metrics.fingerprint.matches(Regex("[0-9a-f]{16}")))
        assertEquals(0f, Sub808Analyzer.dominantFrequency(FloatArray(0), 48_000), 0f)

        val slowAttack = FloatArray(48_000 / 10)
        for (block in 0..9) {
            val value = when (block) {
                0, 1 -> 0f
                2 -> 0.5f
                3 -> 1f
                4 -> 0.8f
                else -> 0.05f
            }
            val start = block * 480
            for (index in start until start + 480) slowAttack[index] = value
        }
        val envelope = Sub808Analyzer.analyze(slowAttack, 48_000)
        assertEquals(30f, envelope.peakMs, 0f)
        assertEquals(50f, envelope.d10Ms, 0f)
        assertEquals(50f, envelope.d20Ms, 0f)
    }

    @Test
    fun documentationIsStableAndCoversEveryConcreteGenre() {
        val first = Sub808Analyzer.documentationMarkdown()
        val second = Sub808Analyzer.documentationMarkdown()
        assertEquals(first, second)
        assertTrue(first.contains("48 kHz"))
        for (genre in Sub808Analyzer.concreteGenres) {
            assertTrue("Missing ${genre.label}", first.contains("| ${genre.label} |"))
        }
        assertEquals(
            Sub808Analyzer.concreteGenres.size,
            first.lines().count { line ->
                Sub808Analyzer.concreteGenres.any { genre -> line.startsWith("| ${genre.label} |") }
            }
        )
    }

    @Test
    fun fixedAudioSignaturesDetect808Regressions() {
        val expected = linkedMapOf(
            Sub808Genre.TRAP_DRILL to "b898f8163730be43",
            Sub808Genre.BOOM_BAP to "0436d1d6a850132f",
            Sub808Genre.ELECTRO_808 to "fd744868ffe66897",
            Sub808Genre.DETROIT_REESE to "b799d0528124cf65",
            Sub808Genre.ACID_303 to "2ed0d95e59517e95",
            Sub808Genre.DONK_BOUNCE to "53930f983ee2dfd0",
            Sub808Genre.AMAPIANO_LOG to "0540e06ff3751c4d",
            Sub808Genre.DNB_ROLLER to "e9aaf5cba1f0b0db",
            Sub808Genre.TECHNO_RUMBLE to "cc75c260d7bcc4a7",
            Sub808Genre.DUB_REGGAE to "59d790f734d764cf"
        )
        for ((genre, signature) in expected) {
            val fixture = Sub808Analyzer.calibratedFixture(genre)
            assertEquals(genre.label, signature, Sub808Analyzer.fixtureMetrics(fixture).fingerprint)
        }
    }
}
