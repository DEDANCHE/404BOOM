package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.VintageMachineGroup
import com.dedanche.sp404companion.core.audio.Tr505SampleBank
import com.dedanche.sp404companion.core.audio.hatPriority
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.PadTweakEngine
import com.dedanche.sp404companion.ui.viewmodel.telemetrySummary
import com.dedanche.sp404companion.ui.viewmodel.tweakDisplayValues
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VintageRolandKitsTest {
    @Test
    fun modernOldGenresResolveAsRequestedInsteadOfFactoryBanks() {
        for (genre in VintageDrumGenre.entries.filter { it.isModern }) {
            val resolved = VintageDrumSynth.resolveGenre(genre, Random(1985))
            assertEquals(genre, resolved)
        }
    }

    @Test
    fun factoryMenuOffersDmxLinnDrumAndAllDrumulatorPresets() {
        val banks = VintageDrumSynth.factoryBanks
        assertEquals(
            listOf(
                VintageMachineGroup.DMX,
                VintageMachineGroup.LM2,
                VintageMachineGroup.TR505,
                VintageMachineGroup.DRUMULATOR,
                VintageMachineGroup.DRUMULATOR,
                VintageMachineGroup.DRUMULATOR,
                VintageMachineGroup.DRUMULATOR,
                VintageMachineGroup.DRUMULATOR,
                VintageMachineGroup.DRUMULATOR
            ),
            banks.map { it.machineGroup }
        )
        assertTrue(banks.all { !it.isModern })
        assertEquals(VintageDrumGenre.TR505_SAMPLES,
            VintageDrumSynth.factoryBank(VintageMachineGroup.TR505))
        assertEquals(VintageDrumGenre.DRUMULATOR_STOCK,
            VintageDrumSynth.factoryBank(VintageMachineGroup.DRUMULATOR))
        for (machine in listOf(VintageMachineGroup.DX, VintageMachineGroup.R100, VintageMachineGroup.TR707, VintageMachineGroup.TR727)) {
            assertEquals(VintageDrumGenre.DMX_SAMPLES, VintageDrumSynth.factoryBank(machine))
        }
    }

    @Test
    fun originalKitsExposeAllFactoryVoices() {
        val cases = listOf(
            Triple(VintageDrumGenre.TR707_ORIGINAL, 3, 61..75),
            Triple(VintageDrumGenre.TR727_ORIGINAL, 4, 76..90)
        )
        for ((genre, machine, presetIds) in cases) {
            val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                genre, Random(1985), activePadIndices = emptySet()
            )
            assertEquals(genre, resolved)
            assertEquals(genre, VintageDrumSynth.parseGenre(genre.name))
            assertEquals((0..15).toList(), pads.map { it.padIndex })
            assertEquals(presetIds.toSet(), pads.map { requireNotNull(it.vintageDrumPatch).presetId }.toSet())
            assertEquals((1..10).toSet(), pads.map { it.muteGroup }.toSet())
            for (pad in pads) {
                val patch = requireNotNull(pad.vintageDrumPatch)
                assertEquals(machine, patch.machineId)
                assertFalse(patch.modernMode)
                assertEquals(VintageDrumSynth.presetInfo(patch.presetId).muteGroup, pad.muteGroup)
            }
        }
    }

    @Test
    fun tr505OriginalUsesAllSixteenBundledWavSamples() {
        val resources = listOf(
            "tr505-clap.wav", "tr505-conga-h.wav", "tr505-conga-l.wav",
            "tr505-cowb-h.wav", "tr505-cowb-l.wav", "tr505-crash.wav",
            "tr505-hihat-closed.wav", "tr505-hihat-open.wav", "tr505-kick.wav",
            "tr505-ride.wav", "tr505-rim.wav", "tr505-snare.wav",
            "tr505-timbal.wav", "tr505-tom-h.wav", "tr505-tom-l.wav",
            "tr505-tom-m.wav"
        )
        for (resource in resources) {
            assertNotNull(
                "Missing TR-505 WAV $resource",
                javaClass.getResourceAsStream("/old/tr505/$resource")
            )
        }

        val (resolved, pads) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.TR505_SAMPLES,
            Random(505),
            activePadIndices = (0..15).toSet()
        )
        assertEquals(VintageDrumGenre.TR505_SAMPLES, resolved)
        assertEquals((0..15).toList(), pads.map { it.padIndex })
        assertEquals(
            (Tr505SampleBank.FIRST_ID until Tr505SampleBank.FIRST_ID + Tr505SampleBank.VOICE_COUNT).toSet(),
            pads.map { requireNotNull(it.vintageDrumPatch).presetId }.toSet()
        )
        for (pad in pads) {
            val patch = requireNotNull(pad.vintageDrumPatch)
            assertEquals(Tr505SampleBank.MACHINE, patch.machineId)
            assertTrue(Tr505SampleBank.contains(patch.presetId))
            assertTrue("$pad pcm", pad.pcm.isNotEmpty())
        }
    }

    @Test
    fun modernGenresSelectTheRequestedRolandMachineAndStyle() {
        val cases = listOf(
            Triple(VintageDrumGenre.TR707_ORIGINAL, 3, 61..75),
            Triple(VintageDrumGenre.TR727_ORIGINAL, 4, 76..90)
        )
        for ((original, machine, presetIds) in cases) {
            val modern = VintageDrumGenre.entries.filter { it.machineGroup == original.machineGroup && it.isModern }
            assertEquals((1..6).toList(), modern.map { it.styleId })
            assertEquals(listOf(140, 142, 146, 130, 92, 94), modern.map { it.suggestedBpm() })
            for (genre in modern) {
                val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                    genre, Random(1985), activePadIndices = emptySet()
                )
                assertEquals(genre, VintageDrumSynth.parseGenre(genre.name))
                assertEquals(genre, resolved)
                assertEquals(16, pads.size)
                val patches = pads.map { requireNotNull(it.vintageDrumPatch) }
                assertEquals(presetIds.toSet(), patches.map { it.presetId }.toSet())
                for (patch in patches) {
                    assertEquals(machine, patch.machineId)
                    assertTrue(patch.modernMode)
                    assertEquals(genre.styleId, patch.modernStyle)
                }
            }
        }
    }

    @Test
    fun sharedOutputsAndIndependentCymbalsSurviveKitGeneration() {
        val (_, drums) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.TR707_ORIGINAL, Random(707), activePadIndices = emptySet()
        )
        val (_, percussion) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.TR727_ORIGINAL, Random(727), activePadIndices = emptySet()
        )

        assertEquals(1, drums[4].muteGroup)
        assertEquals(drums[4].muteGroup, drums[6].muteGroup)
        assertEquals(9, drums[14].muteGroup)
        assertEquals(10, drums[15].muteGroup)
        assertEquals(2, drums[4].hatPriority())
        assertEquals(1, drums[6].hatPriority())
        assertEquals(0.62f, requireNotNull(drums[12].vintageDrumPatch).level, 0.001f)
        assertEquals(8, percussion[6].muteGroup)
        assertEquals(percussion[6].muteGroup, percussion[10].muteGroup)
        assertEquals(percussion[10].vintageDrumPatch?.presetId, percussion[14].vintageDrumPatch?.presetId)
    }

    @Test
    fun shareSnapshotKeepsRolandVoiceEditsAndMuteGroups() {
        val genre = VintageDrumGenre.TR727_ORIGINAL
        val (_, kit) = VintageDrumSynth.generateRandomKit(genre, Random(727), activePadIndices = emptySet())
        val shaping = KitShapingConfig(seed = 727)
        val pads = kit.map { pad ->
            if (pad.padIndex == 6) {
                pad.copy(
                    muteGroup = 10,
                    vintageDrumPatch = requireNotNull(pad.vintageDrumPatch).copy(
                        modernMode = true, pitchSemitones = 1f, decayScale = 1.28f
                    )
                )
            } else pad
        }.let { edited ->
            KitShaper.shapeKit(edited, shaping.dynamics, shaping.tailLimit, shaping.seed, shaping.masterColor)
        }.map { PadSlotUi(it.padIndex, it) }
        val code = KitShareCodec.encodeSnapshot(
            "OLD", genre.name, 36, MusicalScale.CHROMATIC, 108, "02D7", pads, shaping
        )
        val restored = requireNotNull(KitShareCodec.decode(code)?.padSnapshot)
        assertEquals(16, restored.size)
        for ((original, decoded) in pads.zip(restored)) {
            assertEquals(original.kitPad.vintageDrumPatch, decoded.slot.kitPad.vintageDrumPatch)
            assertEquals(original.kitPad.muteGroup, decoded.slot.kitPad.muteGroup)
            assertEquals(original.kitPad.renderRecipe, decoded.slot.kitPad.renderRecipe)
            assertEquals(original.kitPad.pcm.contentHashCode(), decoded.pcmChecksum)
        }
        val whistle = restored[6]
        assertEquals(whistle.pcmChecksum, KitShaper.recreatePad(whistle.slot.kitPad) {}.pcm.contentHashCode())
        assertEquals("+1st", whistle.slot.kitPad.tweakDisplayValues().pit)
        val originalMode = whistle.slot.kitPad.copy(
            vintageDrumPatch = requireNotNull(whistle.slot.kitPad.vintageDrumPatch).copy(modernMode = false)
        )
        assertEquals("+0st", originalMode.tweakDisplayValues().pit)
        assertEquals("TR-727 | ORIG | +0ST | 100%", originalMode.telemetrySummary())
        val retuned = PadTweakEngine.applyPadTweak(
            originalMode, pitchDeltaSemis = -1f, decayMult = 1f, toneMult = 1f,
            driveDelta = 0f, punchDelta = 0f, resDelta = 0f,
            articulation = null, handPercArticulation = null, checkCancel = {}
        )
        assertEquals("-1st", retuned.tweakDisplayValues().pit)
        assertEquals(1f, requireNotNull(retuned.vintageDrumPatch).decayScale, 0f)
        assertEquals(10, retuned.muteGroup)
    }
}
