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
        for (i in listOf(4, 5, 6, 13)) assertEquals("Hat pad $i muteGroup", ChokeGroups.HATS, kit[i].muteGroup)
        for (i in listOf(8, 9, 10)) assertEquals("Tom pad $i muteGroup", ChokeGroups.TOMS, kit[i].muteGroup)
        for (i in listOf(14, 15)) assertEquals("Cymbal pad $i muteGroup", ChokeGroups.CYMBALS, kit[i].muteGroup)
        assertTrue("Cymbal should outlast closed hat", kit[14].pcm.size > kit[4].pcm.size * 3)
        val preview = VaVoiceRenderer.renderPreviewAttack(requireNotNull(kit[0].drumPatch), 100, 512) {}
        assertEquals(512, preview.size)
        assertTrue(preview.all { it.isFinite() && abs(it) <= 1f })
        // 606 SD SHT (pad 7, RIMSHOT, nominalHz=212f) supports full downward tuning below 200 Hz
        val tightSnare = requireNotNull(kit[7].drumPatch)
        assertTrue("606 SD SHT pitchRange should allow < 200 Hz", tightSnare.pitchRange.start <= 120f)
        val lowTight = tightSnare.copy(pitchHz = 115f).validated()
        assertEquals(115f, lowTight.pitchHz, 0.01f)
        // ART mutation must not advertise or run on TR-606 pads
        assertFalse(MutationTarget.ART in PadMutation.targets(kit[0], history = false))
    }

    @Test
    fun tr606KnobsAreUniqueBoundedAndPreserveVoiceIdentity() {
        val kit = KitGenerator.generateRandomKit(KitFlavor.TR606_CLASSIC, random = Random(606), activePadIndices = emptySet())
        for (pad in kit) {
            val specs = SynthKnobBank.knobsForPad(pad)
            assertEquals("6X6 pad ${pad.padIndex} knob count", 8, specs.size)
            assertEquals(8, specs.map { it.id }.toSet().size)
            val voiceId = Tr606Hardware.voiceIndex(requireNotNull(pad.drumPatch).seed)
            for (spec in specs) {
                val edited = SynthKnobBank.applyNormalized(pad, spec.id, 0.8f)
                assertEquals(voiceId, Tr606Hardware.voiceIndex(requireNotNull(edited.drumPatch).seed))
            }
        }
    }
}
