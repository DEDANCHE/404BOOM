package com.dedanche.sp404companion.core.audio

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class ActiveGenresTest {
    @Test fun wildcardPoolsCoverFourMenusOfSixteenDistinctGenres() {
        val random = Random(404)
        with(CuratedGenreSets) {
            for (labels in listOf(va808.map { it.shortLabel }, va909.map { it.shortLabel },
                hybrid.map { it.shortLabel }, fm.map { it.shortLabel })) {
                assertTrue("Expected at least 16 genres, got ${labels.size}", labels.size >= 16)
                assertEquals(labels.size, labels.distinct().size)
            }
            assertTrue(va808.all { it.rhythmModel == VaRhythmModel.TR808 && !it.isFixedPreset })
            assertTrue(va909.all { it.rhythmModel == VaRhythmModel.TR909 && !it.isFixedPreset })
            assertFalse(HybridDrumGenre.ANY in hybrid)
            assertFalse(FmDrumGenre.ANY in fm)
            assertEquals(va.toSet(), List(1024) { KitGenerator.resolveFlavor(KitFlavor.RANDOM, random) }.toSet())
            assertEquals(fm.toSet(), List(1024) { FmDrumSynth.resolveGenre(FmDrumGenre.ANY, random) }.toSet())
            assertEquals(hybrid.toSet(), List(1024) { HybridDrumSynth.resolveGenre(HybridDrumGenre.ANY, random) }.toSet())
        }
    }

    @Test fun everyStyleGeneratesSixteenPads() {
        fun checkKit(pads: List<KitPad>) {
            assertEquals((0..15).toList(), pads.map { it.padIndex })
        }
        for (genre in CuratedGenreSets.va) {
            val pads = KitGenerator.generateRandomKit(genre, random = Random(16), activePadIndices = emptySet())
            assertTrue(pads.all { it.drumPatch?.rhythmModel == genre.rhythmModel })
            checkKit(pads)
        }
        for (genre in CuratedGenreSets.fm) {
            val pads = FmKitGenerator.generateRandomFmKit(genre, random = Random(16), activePadIndices = emptySet())
            assertTrue(pads.all { it.fmPatch != null })
            checkKit(pads)
        }
        for (genre in CuratedGenreSets.hybrid) {
            val pads = HybridDrumSynth.generateRandomHybridKit(genre, 36, MusicalScale.NATURAL_MINOR, Random(16))
            assertTrue(pads.all { it.hybridPatch != null })
            checkKit(pads)
        }
    }

    @Test fun arrangementsChangeTheSoundAndPreservePartialRolls() {
        for (style in FmArrangement.entries) {
            fun kit(genre: FmDrumGenre, active: Set<Int> = emptySet()) =
                FmKitGenerator.generateRandomFmKit(genre, random = Random(808), activePadIndices = active)
            val source = kit(style.source, setOf(0))
            val partial = kit(style.genre, setOf(0))
            assertFalse(source[0].pcm.contentEquals(partial[0].pcm))
            assertEquals(kit(style.genre).map { it.fmPatch }, partial.map { it.fmPatch })
            assertTrue(partial.drop(1).all { it.pcm.isEmpty() })
        }
    }

    @Test fun savedNamesRemainReadableOutsideTheMenu() {
        for (flavor in KitFlavor.entries) assertEquals(flavor, KitFlavor.fromSaved(flavor.name))
        assertEquals(KitFlavor.BELE, KitFlavor.fromSaved("TR808_BELE"))
        assertEquals(KitFlavor.GWO_KA, KitFlavor.fromSaved("TR808_GWO_KA"))
        assertEquals(KitFlavor.TR808_SHATTA, KitFlavor.fromSaved("TR909_SHATTA"))
        assertNull(KitFlavor.fromSaved("unknown"))
    }
}
