package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.ChipDrumPatch
import com.dedanche.sp404companion.core.audio.DrumVoice
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.ReggaeSkankPatch
import com.dedanche.sp404companion.ui.viewmodel.PadTweakEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class PadTweakEngineZeroDeltaTest {
    @Test
    fun zeroDeltaLeavesDiscreteChipAndSkankParametersUnchanged() {
        val chipPad = KitPad(
            padIndex = 0,
            name = "CHP",
            pcm = ShortArray(0),
            chipPatch = ChipDrumPatch(voice = DrumVoice.KICK, bitDepth = 5)
        )
        val tweakedChip = PadTweakEngine.applyEngineParameter(chipPad, parameter = 6, delta = 0f)
        assertEquals(5, tweakedChip.chipPatch?.bitDepth)

        val skankPad = KitPad(
            padIndex = 0,
            name = "SK",
            pcm = ShortArray(0),
            skankPatch = ReggaeSkankPatch(inversion = 1, voicing = 1)
        )
        val tweakedInv = PadTweakEngine.applyEngineParameter(skankPad, parameter = 4, delta = 0f)
        val tweakedVoi = PadTweakEngine.applyEngineParameter(skankPad, parameter = 7, delta = 0f)
        assertEquals(1, tweakedInv.skankPatch?.inversion)
        assertEquals(1, tweakedVoi.skankPatch?.voicing)
    }
}
