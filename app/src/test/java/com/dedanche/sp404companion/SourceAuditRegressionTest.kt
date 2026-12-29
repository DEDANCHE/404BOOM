package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.PadPatchStorage
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import java.io.ByteArrayInputStream
import kotlin.random.Random
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SourceAuditRegressionTest {
    @Test
    fun vaSnapshotRestoresAnEditedPadFromAnotherMachine() {
        val va = KitGenerator.generateRandomKit(KitFlavor.TR909_CLASSIC, random = Random(11), activePadIndices = emptySet())
        val kick = KitGenerator.generateRandomKit(KitFlavor.TR808_CLASSIC, random = Random(42), activePadIndices = emptySet())[2]
        val patched = va.mapIndexed { i, pad -> if (i == 2) kick else pad }
        val recipe = KitShapingConfig()
        val slots = KitShaper.shapeKit(patched, recipe.dynamics, recipe.tailLimit, recipe.seed)
            .map { PadSlotUi(it.padIndex, it, isLocked = it.padIndex == 2) }
        val code = KitShareCodec.encodeSnapshot(
            "VA", KitFlavor.TR909_CLASSIC.name, 36, MusicalScale.NATURAL_MINOR, 49, "0404", slots, recipe
        )
        val decoded = requireNotNull(KitShareCodec.decode(code))
        val pad = requireNotNull(decoded.padSnapshot)[2]
        assertEquals(49, decoded.bpm)
        assertTrue(pad.slot.isLocked)
        assertEquals(VaRhythmModel.TR808, pad.slot.kitPad.drumPatch?.rhythmModel)
        assertEquals(pad.pcmChecksum, KitShaper.recreatePad(pad.slot.kitPad) {}.pcm.contentHashCode())
    }

    @Test
    fun membraneReferenceIsOptionalAndRoundTrips() {
        for (reference in listOf(null, MembraneReference.TIMPANI)) {
            val patch = MembraneDrumPatch(reference = reference).validated()
            val pad = KitPad(0, "Drum", shortArrayOf(1, 2), membranePatch = patch)
            val restored = PadPatchStorage.restore(pad.copy(membranePatch = null), PadPatchStorage.encode(pad))
            assertEquals(patch, restored.membranePatch)
        }
    }

    @Test
    fun restoresLegacyOldSettingsAndKeepsTheArchivedRender() {
        val patch = VintageDrumPatch(presetId = Lm2SynthBank.FIRST_ID).validated()
        val pcm = shortArrayOf(-2048, 1024, 4096)
        val stereo = shortArrayOf(-2048, -1024, 1024, 512, 4096, 2048)
        val slot = KitPad(0, "Archived LinnDrum", pcm, vintageDrumPatch = patch, stereoPcm = stereo,
            renderRecipe = PadRenderRecipe(127, TailLimitMode.FULL, MasterColorMode.CLEAN))
        val encoded = JSONObject(requireNotNull(PadPatchStorage.encode(slot)))
        val legacy = encoded.getJSONObject("data").getJSONObject("vintageDrumPatch")
        for (key in listOf("toneScale", "drive", "transientPunch")) legacy.remove(key)
        legacy.put("modernMode", false).put("saturation", 0.2).put("transientShaper", -0.5).put("level", 0.75)

        val bare = slot.copy(vintageDrumPatch = null, renderRecipe = null)
        val restored = PadPatchStorage.restore(bare, encoded.toString())
        assertEquals(patch.copy(drive = 0.2f, transientPunch = -0.5f), restored.vintageDrumPatch)
        assertTrue(restored.preserveRenderedAudio)
        assertNull(restored.renderRecipe)
        val (audio, channels) = KitShaper.resolvePadFloatForExport(
            restored, listOf(restored), config = null, exportStereo = true, sampleRate = OfflineRenderRate.STANDARD
        )
        assertEquals(2, channels)
        assertArrayEquals(bare.resolvedStereoFloat(), audio, 0f)

        legacy.put("presetId", 1)
        val retired = PadPatchStorage.restore(bare, encoded.toString())
        assertNull(retired.vintageDrumPatch)
        assertTrue(retired.preserveRenderedAudio)
        assertArrayEquals(pcm, retired.pcm)
    }

    @Test
    fun hybridPatchRoundTripsThroughStorageAndShareSnapshot() {
        val kit = HybridDrumSynth.generateRandomHybridKit(
            genre = HybridDrumGenre.UK_GARAGE,
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            random = Random(1999),
            activePadIndices = emptySet()
        )
        val patch = requireNotNull(kit[0].hybridPatch)
        val bare = KitPad(0, "HYB KICK 1", shortArrayOf(1, 2), hybridPatch = patch)
        val restored = PadPatchStorage.restore(bare.copy(hybridPatch = null), PadPatchStorage.encode(bare))
        assertEquals(patch, restored.hybridPatch)

        val recipe = KitShapingConfig()
        val slots = KitShaper.shapeKit(kit, recipe.dynamics, recipe.tailLimit, recipe.seed)
            .map { PadSlotUi(it.padIndex, it, isLocked = it.padIndex == 0) }
        val code = KitShareCodec.encodeSnapshot(
            "HYB", HybridDrumGenre.UK_GARAGE.name, 36, MusicalScale.NATURAL_MINOR, 134, "0B0B", slots, recipe
        )
        val decoded = requireNotNull(KitShareCodec.decode(code))
        val snapPad = requireNotNull(decoded.padSnapshot)[0]
        assertEquals("HYB", decoded.engineTag)
        assertEquals(134, decoded.bpm)
        assertTrue(snapPad.slot.isLocked)
        assertEquals(patch, snapPad.slot.kitPad.hybridPatch)
    }
}
