package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChromaticBankBuilderTest {

    private fun testPad(name: String, frames: Int, withStereo: Boolean = true, muteGroup: Int = 0): KitPad {
        val mono = ShortArray(frames) { i -> ((i * 211) % 18000).toShort() }
        val stereo = if (withStereo) ShortArray(frames * 2) { i -> mono[i / 2] } else null
        return KitPad(padIndex = 0, name = name, pcm = mono, muteGroup = muteGroup, stereoPcm = stereo)
    }

    @Test
    fun builds16ScaleQuantizedPadsPreservingStereoAndChokeGroup() {
        val source = testPad("Sub808", frames = 1024, withStereo = true, muteGroup = 0)
        val bank = ChromaticBankBuilder.buildChromaticBank(source, rootNote = 36, scale = MusicalScale.NATURAL_MINOR)
        assertEquals(16, bank.size)
        // Pad 0 preserves exact length
        assertEquals(1024, bank[0].pcm.size)
        assertNotNull(bank[0].stereoPcm)
        assertEquals(2048, bank[0].stereoPcm!!.size)
        // Higher notes produce shorter resampled buffers
        assertTrue("Expected higher pitch pad to be shorter", bank[15].pcm.size < bank[0].pcm.size)
        // Every pad gets assigned sequential padIndex, non-zero muteGroup, stereo invariant, and note suffix
        val expectedNotes = MusicalScale.NATURAL_MINOR.generateNotes(36, 16)
        bank.forEachIndexed { idx, pad ->
            assertEquals(idx, pad.padIndex)
            assertEquals(1, pad.muteGroup)
            assertNotNull(pad.stereoPcm)
            assertEquals(pad.pcm.size * 2, pad.stereoPcm!!.size)
            val noteName = Sub808Synth.noteName(expectedNotes[idx])
            assertTrue("Expected '${pad.name}' to contain '$noteName'", pad.name.contains(noteName))
        }
    }

    @Test
    fun chromaticScalePreservesExistingMuteGroup() {
        val source = testPad("Skank", frames = 512, withStereo = false, muteGroup = 3)
        val bank = ChromaticBankBuilder.buildChromaticBank(source, rootNote = 48, scale = MusicalScale.CHROMATIC)
        assertEquals(16, bank.size)
        assertEquals(512, bank[0].pcm.size)
        assertEquals(3, bank[0].muteGroup)
        assertEquals(3, bank[12].muteGroup)
        // +12 semitones halves frame count (~256)
        assertTrue("Expected +12st buffer near 256 frames, got ${bank[12].pcm.size}", bank[12].pcm.size in 250..262)
    }
}
