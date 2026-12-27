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
                assertEquals(16, labels.size)
                assertEquals(16, labels.distinct().size)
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

    @Test fun everyStyleGeneratesSixteenPadsAndAPlayableGroove() {
        fun checkKit(pads: List<KitPad>, tab: Int, va: KitFlavor = KitFlavor.RANDOM,
                     fm: FmDrumGenre = FmDrumGenre.ANY, hybrid: HybridDrumGenre? = null) {
            assertEquals((0..15).toList(), pads.map { it.padIndex })
            val pattern = AsciiGrooveSequencer.patternForTab(tab, va, fm, ModalDrumGenre.ANY,
                ChipDrumGenre.SID_6581_PAL, AdditiveDrumGenre.ANY, hybridGenre = hybrid)
            assertEquals(16, pattern.steps.size)
            val hits = pattern.steps.flatten()
            assertTrue(hits.isNotEmpty() && hits.all { it in pads.indices })
            if (fm == FmDrumGenre.AMAPIANO_LOG) assertTrue(8 in hits && 9 in hits)
        }
        for (genre in CuratedGenreSets.va) {
            val pads = KitGenerator.generateRandomKit(genre, random = Random(16), activePadIndices = emptySet())
            assertTrue(pads.all { it.drumPatch?.rhythmModel == genre.rhythmModel })
            checkKit(pads, 0, va = genre)
        }
        for (genre in CuratedGenreSets.fm) {
            val pads = FmKitGenerator.generateRandomFmKit(genre, random = Random(16), activePadIndices = emptySet())
            assertTrue(pads.all { it.fmPatch != null })
            checkKit(pads, 2, fm = genre)
        }
        for (genre in CuratedGenreSets.hybrid) {
            val pads = HybridDrumSynth.generateRandomHybridKit(genre, 36, MusicalScale.NATURAL_MINOR, Random(16))
            assertTrue(pads.all { it.hybridPatch != null })
            checkKit(pads, 3, hybrid = genre)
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
