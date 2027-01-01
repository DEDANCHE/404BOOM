package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Sub808ExternalCalibrationTest {
    @Test
    fun everyConcreteGenreDeclaresItsExternalEvidence() {
        val profiles = Sub808GenreCalibration.allProfiles()
        val concrete = Sub808Genre.entries.filter { it != Sub808Genre.ANY }
        assertEquals(23, profiles.size)
        assertEquals(
            concrete.toSet(),
            profiles.keys + setOf(Sub808Genre.BELE, Sub808Genre.GWO_KA)
        )
        assertNull(Sub808GenreCalibration.profile(Sub808Genre.BELE))
        assertNull(Sub808GenreCalibration.profile(Sub808Genre.GWO_KA))
        assertTrue(profiles.values.filter { it.evidence == "direct" }.sumOf { it.sampleCount } >= 100)
        assertTrue(profiles.values.any { it.evidence == "proxy" })
    }

    @Test
    fun calibrationAppliesBoundedMeasuredMoves() {
        val raw = Sub808Patch(
            genre = Sub808Genre.TRAP_DRILL,
            decayMs = 900f,
            releaseMs = 150f,
            toneHz = 2800f,
            drive = 0.2f,
            secondHarmonic = 0.25f,
            thirdHarmonic = 0.20f,
            subHarmonicShape = 0.4f
        ).validated()
        val profile = Sub808GenreCalibration.profile(Sub808Genre.TRAP_DRILL)
        assertNotNull(profile)
        profile!!
        val calibrated = Sub808GenreCalibration.apply(raw)

        assertEquals(raw.decayMs * profile.decayScale, calibrated.decayMs, 0.001f)
        assertEquals(raw.toneHz * profile.toneScale, calibrated.toneHz, 0.001f)
        assertEquals(raw.secondHarmonic * profile.harmonicScale, calibrated.secondHarmonic, 0.001f)
        assertEquals(raw.thirdHarmonic * profile.harmonicScale, calibrated.thirdHarmonic, 0.001f)
        assertEquals(raw.subHarmonicShape * profile.harmonicScale, calibrated.subHarmonicShape, 0.001f)
        assertTrue(calibrated.drive <= 1f)
    }

    @Test
    fun calibratedRandomPatchesAreDeterministicAndStable() {
        for (genre in Sub808Genre.entries) {
            if (genre == Sub808Genre.ANY) continue
            val first = Sub808Synth.randomPatch(genre, 36, kotlin.random.Random(808))
            val replay = Sub808Synth.randomPatch(genre, 36, kotlin.random.Random(808))
            assertEquals(first, replay)
            val metrics = Sub808Analyzer.fixtureMetrics(
                Sub808Analyzer.calibratedFixture(genre, seed = 808, rootNote = 36)
            )
            assertTrue("$genre non-finite D20", metrics.d20Ms.isFinite())
            assertTrue("$genre invalid D20", metrics.d20Ms >= metrics.d10Ms)
            assertTrue("$genre invalid peak", metrics.peakMs >= 0f)
            assertTrue("$genre has a non-finite output profile", metrics.rmsDbfs.isFinite())
        }
    }

    @Test
    fun unreferencedCaribbeanGenresRemainUnchanged() {
        for (genre in listOf(Sub808Genre.BELE, Sub808Genre.GWO_KA)) {
            val patch = Sub808Patch(genre = genre).validated()
            assertEquals(patch, Sub808GenreCalibration.apply(patch))
        }
    }

}
