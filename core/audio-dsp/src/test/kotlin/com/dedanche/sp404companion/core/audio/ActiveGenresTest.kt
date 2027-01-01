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

    @Test fun mixedKit808PadsUseBassChokeGroupAndFittedRoot() {
        for (flavor in listOf(KitFlavor.TRAP_DRILL, KitFlavor.HOUSE_909)) {
            for (active in listOf(emptySet<Int>(), setOf(0, 1))) {
                for (rootNote in listOf(0, 36, 100)) {
                    val pads = KitGenerator.generateRandomKit(
                        flavor = flavor,
                        rootNote = rootNote,
                        random = Random(808),
                        activePadIndices = active
                    )
                    val fittedRoot = Sub808Synth.fitRoot(rootNote, 12)
                    assertEquals(ChokeGroups.BASS, pads[0].muteGroup)
                    assertEquals(ChokeGroups.BASS, pads[1].muteGroup)
                    assertEquals(fittedRoot, pads[0].sub808Patch?.rootNote)
                    assertTrue(pads[0].name.endsWith(Sub808Synth.noteName(fittedRoot)))
                    assertEquals(active.contains(0), pads[0].pcm.isNotEmpty())
                    assertEquals(active.contains(1), pads[1].pcm.isNotEmpty())
                    if (flavor == KitFlavor.HOUSE_909) {
                        assertEquals(
                            scaleNoteAbove(fittedRoot),
                            pads[1].sub808Patch?.rootNote
                        )
                        assertNull(pads[1].sub808Patch?.glideFromNote)
                    } else {
                        assertEquals(fittedRoot, pads[1].sub808Patch?.rootNote)
                        assertEquals(
                            MusicalScale.NATURAL_MINOR.fifthNote(fittedRoot)
                                .coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE),
                            pads[1].sub808Patch?.glideFromNote
                        )
                    }
                }
            }
        }
    }

    private fun scaleNoteAbove(rootNote: Int): Int =
        MusicalScale.NATURAL_MINOR.octaveNote(rootNote, 1)
            .coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
}
