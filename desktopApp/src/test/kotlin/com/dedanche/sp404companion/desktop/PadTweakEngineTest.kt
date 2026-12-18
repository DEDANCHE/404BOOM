package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.audio.DrumPatch
import com.dedanche.sp404companion.core.audio.DrumVoice
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.ui.viewmodel.PadTweakEngine
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PadTweakEngineTest {
    @Test
    fun applyEngineParameterUpdatesDrumPatchSweepAndLevel() {
        val basePatch = DrumPatch(voice = DrumVoice.KICK, pitchHz = 55f, decayMs = 250f, sweep = 0.5f, level = 0.8f)
        val pad = KitPad(padIndex = 0, name = "KICK", pcm = ShortArray(64), drumPatch = basePatch)

        val tweakedSweep = PadTweakEngine.applyEngineParameter(pad, parameter = 0, delta = 0.5f)
        assertNotNull(tweakedSweep.drumPatch)
        assertTrue(tweakedSweep.drumPatch!!.sweep > basePatch.sweep)

        val tweakedLevel = PadTweakEngine.applyEngineParameter(pad, parameter = 8, delta = 0.5f)
        assertNotNull(tweakedLevel.drumPatch)
        assertTrue(tweakedLevel.drumPatch!!.level > basePatch.level)
    }
}
