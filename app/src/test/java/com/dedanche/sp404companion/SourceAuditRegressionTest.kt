package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.PadPatchStorage
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import java.io.ByteArrayInputStream
import kotlin.random.Random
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
    fun midiPreservesSlowTempoAndSelectsClosedHatOnCollision() {
        val closed = KitPad(4, "Closed", shortArrayOf(1), ChokeGroups.HATS, DrumPatch.default(DrumVoice.CLOSED_HAT))
        val open = KitPad(6, "Open", shortArrayOf(1), ChokeGroups.HATS, DrumPatch.default(DrumVoice.OPEN_HAT))
        val pattern = GroovePattern("Test", steps = listOf(listOf(4, 6), listOf(6)))
        val midi = AsciiGrooveSequencer.exportPatternToMidi(pattern, 49, kit = listOf(closed, open))
        val track = ByteArrayInputStream(midi, 22, midi.size - 22)
        assertEquals(listOf(0, 0xFF, 0x51, 3), List(4) { track.read() })
        val tempo = (track.read() shl 16) or (track.read() shl 8) or track.read()
        assertEquals(60_000_000 / 49, tempo)
        val notes = mutableListOf<Int>()
        while (track.available() > 0) {
            while (track.read() >= 0x80) Unit // Skip the variable-length delta.
            when (val status = track.read()) {
                0x90 -> {
                    notes.add(track.read())
                    track.read()
                }
                0x80 -> assertEquals(2L, track.skip(2))
                0xFF -> {
                    assertEquals(0x2F, track.read())
                    assertEquals(0, track.read())
                }
                else -> error("Unexpected MIDI event $status")
            }
        }
        assertEquals(listOf(40, 42), notes)
    }
}
