package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class MembraneDrumPhysicsTest {
    private fun rms(pcm: ShortArray): Double {
        if (pcm.isEmpty()) return 0.0
        var sum = 0.0
        for (s in pcm) {
            val v = s / 32768.0
            sum += v * v
        }
        return sqrt(sum / pcm.size)
    }

    @Test
    fun twelveCuratedGenresHaveDedicatedCalibrationsAndIdiomaticNames() {
        val genres = MembraneDrumGenre.entries.filter { it != MembraneDrumGenre.ANY }
        assertEquals(12, genres.size)
        val genericTokens = listOf("MemTom", "SnrMem", "MemRim")
        for (genre in genres) {
            val kit = MembraneDrumSynth.generateRandomMembraneKit(
                genre, 36, MusicalScale.NATURAL_MINOR, Random(1200 + genre.ordinal), emptySet()
            )
            assertEquals(16, kit.size)
            assertTrue(
                "$genre must have at least one calibrated MembraneReference",
                kit.any { it.membranePatch?.reference != null }
            )
            for (pad in kit) {
                for (tok in genericTokens) {
                    assertFalse("$genre pad ${pad.name} uses generic token $tok", pad.name.startsWith(tok))
                }
            }
        }
    }

    @Test
    fun allTwelveGenresRenderClickFreeAndZeroLevelIsSilent() {
        val active = setOf(0, 2, 4, 8, 12, 15)
        for (genre in MembraneDrumGenre.entries.filter { it != MembraneDrumGenre.ANY }) {
            val kit = MembraneDrumSynth.generateRandomMembraneKit(
                genre, 36, MusicalScale.NATURAL_MINOR, Random(2400 + genre.ordinal), active
            )
            for (idx in active) {
                val pcm = kit[idx].pcm
                assertTrue("$genre pad $idx empty", pcm.size >= 480)
                assertEquals("$genre pad $idx start click", 0, pcm.first().toInt())
                assertTrue("$genre pad $idx end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
                assertTrue("$genre pad $idx too quiet: ${rms(pcm)}", rms(pcm) > 0.005)
            }
        }
        val silent = MembraneDrumSynth.renderPad(MembraneDrumPatch(level = 0f))
        assertTrue(silent.all { it.toInt() == 0 })
    }

    @Test
    fun syahiAndRollSpacingAreSpecializedPerGenre() {
        val tabla = MembraneDrumSynth.generateRandomMembraneKit(
            MembraneDrumGenre.TABLA_DOHOL, 36, MusicalScale.NATURAL_MINOR, Random(77), emptySet()
        )
        val jazz = MembraneDrumSynth.generateRandomMembraneKit(
            MembraneDrumGenre.JAZZ_BRUSH_MEM, 36, MusicalScale.NATURAL_MINOR, Random(77), emptySet()
        )
        assertTrue("Tabla Dayan must have syahi > 0.5", checkNotNull(tabla[2].membranePatch).syahiHarmonic > 0.5f)
        assertTrue("Jazz must not use syahi", jazz.all { checkNotNull(it.membranePatch).syahiHarmonic == 0f })

        val marching = MembraneDrumSynth.generateRandomMembraneKit(
            MembraneDrumGenre.MARCHING_CORPS, 36, MusicalScale.NATURAL_MINOR, Random(88), emptySet()
        )
        val orch = MembraneDrumSynth.generateRandomMembraneKit(
            MembraneDrumGenre.ORCHESTRAL_TOM, 36, MusicalScale.NATURAL_MINOR, Random(88), emptySet()
        )
        val marchingRoll = checkNotNull(marching.first { it.membranePatch?.role == MembranePadRole.MALLET_ROLL }.membranePatch).rollSpacingMs
        val orchRoll = checkNotNull(orch.first { it.membranePatch?.role == MembranePadRole.MALLET_ROLL }.membranePatch).rollSpacingMs
        assertTrue("Marching buzz roll ($marchingRoll ms) must be tighter than Timpani roll ($orchRoll ms)", marchingRoll < orchRoll)
    }
}
