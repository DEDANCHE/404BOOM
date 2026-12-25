package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VintageAndPatchAuditTest {

    @Test
    fun vintageTweakRegistryMatchesValidatedPatchBounds() {
        val params = EngineTweakRegistry.parameters(EngineTweakKind.VINTAGE)
        assertEquals(6, params.size)
        assertEquals(-12f, params[0].min, 1e-4f)
        assertEquals(12f, params[0].max, 1e-4f)
        assertEquals(0.10f, params[1].min, 1e-4f)
        assertEquals(1f, params[1].max, 1e-4f)
        assertEquals(0.25f, params[2].min, 1e-4f)
        assertEquals(4f, params[2].max, 1e-4f)
        assertEquals(0f, params[3].min, 1e-4f)
        assertEquals(60f, params[3].max, 1e-4f)
        assertEquals(-0.5f, params[5].min, 1e-4f)
        assertEquals(0.5f, params[5].max, 1e-4f)
    }

    @Test
    fun allSixCorePatchClassesHaveSafeNoArgDefaults() {
        val va = DrumPatch().validated()
        val fm = FmDrumPatch().validated()
        val mdl = ModalDrumPatch().validated()
        val hyb = HybridDrumPatch().validated()
        val chp = ChipDrumPatch().validated()
        val add = AdditiveDrumPatch().validated()

        assertNotNull(va.voice)
        assertNotNull(fm.voice)
        assertNotNull(mdl.voice)
        assertNotNull(hyb.voice)
        assertNotNull(chp.voice)
        assertNotNull(add.voice)
        assertTrue(va.pitchHz > 0f && fm.carrierHz > 0f && mdl.fundamentalHz > 0f)
        assertTrue(hyb.baseHz > 0f && chp.baseHz > 0f && add.fundamentalHz > 0f)
    }
}
