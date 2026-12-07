package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.ChipDrumGenre
import com.dedanche.sp404companion.core.audio.ChipDrumSynth
import com.dedanche.sp404companion.ui.viewmodel.GenerationCoordinator
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class GenerationCoordinatorTest {
    @Test fun seedPreparationMatchesLegacyFormattingAndRng() {
        val seed = GenerationCoordinator.prepareSeed(0x0B47)
        assertEquals("0B47", seed.seedHex)
        assertEquals(Random(0x0B47).nextInt(), seed.random.nextInt())
    }

    @Test fun rollPreparationIsDeterministicForAProvidedSeed() {
        val first = GenerationCoordinator.prepare(ChipDrumGenre.ANY, ChipDrumSynth::resolveGenre, 0x404)
        val second = GenerationCoordinator.prepare(ChipDrumGenre.ANY, ChipDrumSynth::resolveGenre, 0x404)

        assertEquals(first.seedInt, second.seedInt)
        assertEquals("0404", first.seedHex)
        assertEquals(first.resolvedGenre, second.resolvedGenre)
        assertEquals(first.random.nextInt(), second.random.nextInt())
    }

    @Test fun concreteGenreDoesNotDependOnResolverRandomness() {
        val roll = GenerationCoordinator.prepare(
            ChipDrumGenre.NES_NTSC,
            ChipDrumSynth::resolveGenre,
            0x1234
        )
        assertEquals(ChipDrumGenre.NES_NTSC, roll.resolvedGenre)
        assertEquals(Random(0x1234).nextInt(), roll.random.nextInt())
    }
}
