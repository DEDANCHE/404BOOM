package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.DrumVoice
import com.dedanche.sp404companion.core.audio.FmAlgorithm
import com.dedanche.sp404companion.core.audio.FmDrumPatch
import com.dedanche.sp404companion.core.audio.FmDrumSynth
import com.dedanche.sp404companion.core.audio.FmOperatorShape
import com.dedanche.sp404companion.core.audio.FmOperatorWaveform
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.PadRenderRecipe
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.validated
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FmPadPatchStorageTest {
    @Test
    fun fmPatchRoundTripsFullStateIncludingOperatorsAndChords() {
        val patch = FmDrumPatch(
            voice = DrumVoice.SNARE,
            carrierHz = 215f,
            decayMs = 140f,
            algorithm = FmAlgorithm.CROSS_FB_METAL,
            chordSemitones = listOf(0, 3, 7),
            operator1 = FmOperatorShape(FmOperatorWaveform.SINE, 0.5f, 0.1f),
            operator2 = FmOperatorShape(FmOperatorWaveform.QUARTER_SINE, 1.2f, 0.2f),
            snareShellGain = 0.72f,
            snareWireGain = 1.15f,
            renderVersion = FmDrumSynth.REFINED_VERSION,
            filterStages = 2
        ).validated()
        val pad = KitPad(padIndex = 2, name = "FM Snare", pcm = ShortArray(64), fmPatch = patch)
        val encoded = PadPatchStorage.encode(pad)
        assertNotNull(encoded)
        val restored = PadPatchStorage.restore(pad.copy(fmPatch = null), encoded)
        assertEquals(patch, restored.fmPatch)
    }

    @Test
    fun legacyPartialFmJsonBackfillsNonZeroDefaultsAndEnums() {
        val legacyJson = """{"version":1,"data":{"fmPatch":{"carrierHz":195.0,"decayMs":120.0}}}"""
        val restored = PadPatchStorage.restore(KitPad(0, "Legacy FM", ShortArray(64)), legacyJson)
        val fm = restored.fmPatch
        assertNotNull("Legacy partial FM JSON should backfill instead of dropping patch", fm)
        assertEquals(195f, fm!!.carrierHz, 0.01f)
        assertEquals(120f, fm.decayMs, 0.01f)
        assertEquals(0.85f, fm.level, 0.001f)
        assertEquals(9500f, fm.toneHz, 0.1f)
        assertEquals(5.14f, fm.op4Ratio, 0.01f)
        assertEquals(FmOperatorWaveform.SINE, fm.operatorWaveform)
    }

    @Test
    fun corruptNestedOperatorShapeDoesNotWipeRenderRecipeOrPreserveFlag() {
        val corruptJson = """
            {
              "version": 1,
              "data": {
                "fmPatch": {
                  "voice": "SNARE",
                  "carrierHz": 200.0,
                  "operator1": {"waveform": null, "attackMs": 0.0, "endLevel": 0.0}
                }
              },
              "render": {
                "velocity": 110,
                "tail": "FULL",
                "color": "CLEAN",
                "interactive": false
              }
            }
        """.trimIndent()
        val original = KitPad(
            padIndex = 2,
            name = "Saved Audio",
            pcm = ShortArray(128) { 100 },
            preserveRenderedAudio = true
        )
        val restored = PadPatchStorage.restore(original, corruptJson)
        assertNull(restored.fmPatch)
        assertTrue(restored.preserveRenderedAudio)
        assertEquals(PadRenderRecipe(110, TailLimitMode.FULL, MasterColorMode.CLEAN), restored.renderRecipe)
    }
}
