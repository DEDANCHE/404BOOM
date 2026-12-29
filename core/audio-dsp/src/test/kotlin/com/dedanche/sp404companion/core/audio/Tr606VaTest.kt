package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Tr606VaTest {
    @Test
    fun allSixteenVoicesRenderDistinctlyAndRespondToToneAndExtendedDecay() {
        val classic = KitGenerator.generateRandomKit(KitFlavor.TR606_CLASSIC, random = Random(606))
        assertEquals(16, classic.size)
        assertTrue(classic.all { it.drumPatch?.rhythmModel == VaRhythmModel.TR606 })
        for (i in classic.indices) {
            assertTrue("Pad $i empty", classic[i].pcm.isNotEmpty())
            for (j in i + 1 until classic.size) {
                assertFalse("6X6 pads $i and $j are identical", classic[i].pcm.contentEquals(classic[j].pcm))
            }
        }

        val snare = requireNotNull(classic[2].drumPatch)
        val bright = VaVoiceRenderer.render(snare.copy(toneHz = 15000f))
        val dark = VaVoiceRenderer.render(snare.copy(toneHz = 1400f))
        assertFalse("TONE knob should change 6X6 timbre", bright.contentEquals(dark))

        val kick = requireNotNull(classic[0].drumPatch)
        val shortKick = VaVoiceRenderer.render(kick.copy(decayMs = 110f))
        val longKick = VaVoiceRenderer.render(kick.copy(decayMs = 240f))
        assertTrue("Extended decay should lengthen 6X6 kick: long=${longKick.size} short=${shortKick.size}", longKick.size > shortKick.size)
        assertTrue(longKick.all { abs(it.toInt()) <= 32767 })
    }

    @Test
    fun allFourSixOhSixGenresProduceDistinctCharacter() {
        val classic = KitGenerator.generateRandomKit(KitFlavor.TR606_CLASSIC, random = Random(606), activePadIndices = setOf(0))
        val acid = KitGenerator.generateRandomKit(KitFlavor.TR606_ACID, random = Random(606), activePadIndices = setOf(0))
        val electro = KitGenerator.generateRandomKit(KitFlavor.TR606_ELECTRO, random = Random(606), activePadIndices = setOf(0))
        val industrial = KitGenerator.generateRandomKit(KitFlavor.TR606_INDUSTRIAL, random = Random(606), activePadIndices = setOf(0))
        assertFalse(classic[0].pcm.contentEquals(acid[0].pcm))
        assertFalse(acid[0].pcm.contentEquals(electro[0].pcm))
        assertFalse(electro[0].pcm.contentEquals(industrial[0].pcm))
    }

    @Test
    fun chokeGroupsAndPreviewAttackWorkCleanly() {
        val kit = KitGenerator.generateRandomKit(KitFlavor.TR606_CLASSIC, random = Random(606))
        for (i in listOf(4, 5, 6, 13)) assertEquals("Hat pad $i muteGroup", 1, kit[i].muteGroup)
        for (i in listOf(8, 9, 10)) assertEquals("Tom pad $i muteGroup", 3, kit[i].muteGroup)
        for (i in listOf(14, 15)) assertEquals("Cymbal pad $i muteGroup", 2, kit[i].muteGroup)
        assertTrue("Cymbal should outlast closed hat", kit[14].pcm.size > kit[4].pcm.size * 3)
        val preview = VaVoiceRenderer.renderPreviewAttack(requireNotNull(kit[0].drumPatch), 100, 512) {}
        assertEquals(512, preview.size)
        assertTrue(preview.all { it.isFinite() && abs(it) <= 1f })
    }
}
