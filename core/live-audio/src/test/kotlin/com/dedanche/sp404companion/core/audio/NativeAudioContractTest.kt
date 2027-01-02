package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeAudioContractTest {
    private val expressiveRecipe = PadRenderRecipe(
        velocity = 127,
        tailLimit = TailLimitMode.FULL,
        masterColor = MasterColorMode.CLEAN,
        profile = SynthesisRenderProfile.EXPRESSIVE
    )

    @Test
    fun expressiveStrikesExcludesSkankAndPg4Engines() {
        val vaPad = KitPad(
            padIndex = 0,
            name = "VA",
            pcm = ShortArray(64),
            drumPatch = DrumPatch(voice = DrumVoice.KICK, rhythmModel = null),
            renderRecipe = expressiveRecipe
        )
        assertTrue(vaPad.expressiveStrikes())

        val skankPad = KitPad(
            padIndex = 0,
            name = "SK",
            pcm = ShortArray(64),
            skankPatch = ReggaeSkankPatch(),
            renderRecipe = expressiveRecipe
        )
        val sfxPad = KitPad(
            padIndex = 0,
            name = "FX1",
            pcm = ShortArray(64),
            sfxPatch = SfxPatch(),
            renderRecipe = expressiveRecipe
        )
        val arcadePad = KitPad(
            padIndex = 0,
            name = "FX2",
            pcm = ShortArray(64),
            arcadePatch = ArcadePatch(),
            renderRecipe = expressiveRecipe
        )
        val glitchPad = KitPad(
            padIndex = 0,
            name = "FX3",
            pcm = ShortArray(64),
            glitchPatch = GlitchPatch(),
            renderRecipe = expressiveRecipe
        )

        assertFalse(skankPad.expressiveStrikes())
        assertFalse(sfxPad.expressiveStrikes())
        assertFalse(arcadePad.expressiveStrikes())
        assertFalse(glitchPad.expressiveStrikes())
    }
}
