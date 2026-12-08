package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.DrumtraksSampleBank
import com.dedanche.sp404companion.core.audio.Sp12SampleBank
import com.dedanche.sp404companion.core.audio.Tr626SampleBank
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.Rz1SampleBank
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumPatch
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.VintageMachineGroup
import com.dedanche.sp404companion.core.audio.Tr505SampleBank
import com.dedanche.sp404companion.core.audio.Tr707SampleBank
import com.dedanche.sp404companion.core.audio.Tr727SampleBank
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
        for (genre in VintageDrumGenre.entries.filter { it.isModern && VintageDrumSynth.normalizeGenre(it) == it }) {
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
                VintageMachineGroup.TR707,
                VintageMachineGroup.TR727,
                VintageMachineGroup.TR505,
                VintageMachineGroup.RZ1,
                VintageMachineGroup.DRUMTRAKS,
                VintageMachineGroup.DRUMULATOR,
                VintageMachineGroup.DRUMULATOR,
                VintageMachineGroup.DRUMULATOR,
                VintageMachineGroup.DRUMULATOR,
                VintageMachineGroup.DRUMULATOR,
                VintageMachineGroup.DRUMULATOR,
                VintageMachineGroup.SP12,
                VintageMachineGroup.SP12,
                VintageMachineGroup.TR626,
                VintageMachineGroup.TR626
            ),
            banks.map { it.machineGroup }
        )
        assertTrue(banks.all { !it.isModern })
        assertEquals(VintageDrumGenre.TR626_SAMPLES,
            VintageDrumSynth.factoryBank(VintageMachineGroup.TR626))
        assertEquals(VintageDrumGenre.SP12_SAMPLES,
            VintageDrumSynth.factoryBank(VintageMachineGroup.SP12))
        assertEquals(VintageDrumGenre.TR707_SAMPLES,
            VintageDrumSynth.factoryBank(VintageMachineGroup.TR707))
        assertEquals(VintageDrumGenre.TR727_SAMPLES,
            VintageDrumSynth.factoryBank(VintageMachineGroup.TR727))
        assertEquals(VintageDrumGenre.TR505_SAMPLES,
            VintageDrumSynth.factoryBank(VintageMachineGroup.TR505))
        assertEquals(VintageDrumGenre.RZ1_SAMPLES,
            VintageDrumSynth.factoryBank(VintageMachineGroup.RZ1))
        assertEquals(VintageDrumGenre.DRUMTRAKS_SAMPLES,
            VintageDrumSynth.factoryBank(VintageMachineGroup.DRUMTRAKS))
        assertEquals(VintageDrumGenre.DRUMULATOR_STOCK,
            VintageDrumSynth.factoryBank(VintageMachineGroup.DRUMULATOR))
    }


    @Test
    fun tr505OriginalUsesAllSixteenIc11RomWavsWithAuthenticSettings() {
        val resources = listOf(
            "01_Timbale.wav", "02_Low_Tom.wav", "03_High_Tom.wav", "04_Mid_Tom.wav",
            "05_Bass_Drum.wav", "06_Low_Conga.wav", "07_Snare_Drum.wav", "08_High_Conga.wav",
            "09_Hand_Clap.wav", "10_Low_Cowbell.wav", "11_Rim_Shot.wav", "12_High_Cowbell.wav",
            "13_Crash_Cymbal.wav", "14_Ride_Cymbal.wav", "15_Open_HiHat.wav", "16_Closed_HiHat.wav"
        )
        for (resource in resources) {
            assertNotNull(
                "Missing TR-505 WAV $resource",
                javaClass.getResourceAsStream("/old/tr505/$resource")
            )
        }
        assertEquals(
            Tr707SampleBank.FIRST_ID,
            Tr505SampleBank.FIRST_ID + Tr505SampleBank.VOICE_COUNT
        )
        assertEquals(
            Rz1SampleBank.FIRST_ID,
            Tr727SampleBank.FIRST_ID + Tr727SampleBank.VOICE_COUNT
        )
        assertEquals(
            Tr626SampleBank.FIRST_ID + Tr626SampleBank.VOICE_COUNT,
            VintageDrumSynth.PRESET_COUNT
        )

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
        val expectedMuteGroups = listOf(0, 4, 0, 6, 1, 3, 1, 6, 3, 3, 3, 5, 4, 5, 2, 2)
        assertEquals(expectedMuteGroups, pads.map { it.muteGroup })
        for (pad in pads) {
            val patch = requireNotNull(pad.vintageDrumPatch)
            assertEquals(Tr505SampleBank.MACHINE, patch.machineId)
            assertTrue(Tr505SampleBank.contains(patch.presetId))
            assertFalse("TR-505 hardware has fixed 25 kHz tuning", patch.hasSampleTuning)
            assertFalse("TR-505 hardware has no hat decay pot", patch.hasSampleHatDecay)
            assertTrue("$pad pcm", pad.pcm.isNotEmpty())
        }
    }

    @Test
    fun tr707AndTr727SampleBanksUseAuthenticVoicesClocksAndMuteGroups() {
        val (_, pads707) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.TR707_SAMPLES,
            Random(707),
            activePadIndices = (0..15).toSet()
        )
        assertEquals(16, pads707.count { it.vintageDrumPatch != null })
        assertFalse(Tr707SampleBank.isEmptyPad(VintageDrumGenre.TR707_SAMPLES.name, 12))
        assertTrue(pads707[12].pcm.isNotEmpty())
        assertEquals(listOf(2, 2, 3, 5, 1, 3, 1, 4, 0, 0, 0, 4, 3, 5, 0, 0), pads707.map { it.muteGroup })
        assertEquals(12_500, Tr707SampleBank.clockHz(requireNotNull(pads707[8].vintageDrumPatch).presetId))
        assertEquals(6, Tr707SampleBank.bitDepth(requireNotNull(pads707[15].vintageDrumPatch).presetId))
        for (pad in pads707) {
            val p = requireNotNull(pad.vintageDrumPatch)
            assertFalse(p.hasSampleTuning)
            assertTrue(pad.pcm.isNotEmpty())
        }

        val (_, pads727) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.TR727_SAMPLES,
            Random(727),
            activePadIndices = (0..15).toSet()
        )
        assertEquals(16, pads727.count { it.vintageDrumPatch != null })
        assertFalse(Tr727SampleBank.isEmptyPad(VintageDrumGenre.TR727_SAMPLES.name, 7))
        assertTrue(pads727[7].pcm.isNotEmpty())
        assertEquals(listOf(0, 2, 3, 3, 5, 2, 5, 2, 0, 0, 4, 4, 11, 11, 0, 0), pads727.map { it.muteGroup })
        for (pad in pads727) {
            val p = requireNotNull(pad.vintageDrumPatch)
            assertFalse(p.hasSampleTuning)
            assertTrue(pad.pcm.isNotEmpty())
        }

        assertEquals(11, pads727[12].muteGroup)
        assertEquals(pads727[12].muteGroup, pads727[13].muteGroup)
        val slots727 = KitShaper.shapeKit(
            pads727, KitDynamicsMode.HARD_127, TailLimitMode.FULL, 727, MasterColorMode.CLEAN
        ).map { PadSlotUi(it.padIndex, it) }
        val encoded = KitShareCodec.encodeSnapshot(
            engineTag = "OLD",
            genreEnumName = VintageDrumGenre.TR727_SAMPLES.name,
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            bpm = 122,
            seedHex = "0727",
            pads = slots727,
            shaping = KitShapingConfig()
        )
        val decoded = requireNotNull(KitShareCodec.decode(encoded))
        val snapshot = requireNotNull(decoded.padSnapshot)
        assertTrue(snapshot[7].slot.kitPad.vintageDrumPatch != null)
        assertTrue(snapshot[0].slot.kitPad.vintageDrumPatch != null)
    }

    @Test
    fun rz1AndDrumtraksSampleBanksMatchOriginalHardwareSpecs() {
        val (_, padsRz1) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.RZ1_SAMPLES,
            Random(1986),
            activePadIndices = (0..15).toSet()
        )
        assertEquals(16, padsRz1.count { it.vintageDrumPatch != null })
        for (filledIdx in listOf(1, 5, 12)) {
            assertFalse(Rz1SampleBank.isEmptyPad(VintageDrumGenre.RZ1_SAMPLES.name, filledIdx))
            assertTrue(padsRz1[filledIdx].pcm.isNotEmpty())
        }
        assertEquals(1, padsRz1[4].muteGroup)
        assertEquals(1, padsRz1[5].muteGroup)
        assertEquals(1, padsRz1[6].muteGroup)
        for (pad in padsRz1) {
            val p = requireNotNull(pad.vintageDrumPatch)
            assertFalse(p.hasSampleTuning)
            assertTrue(pad.pcm.isNotEmpty())
        }

        val (_, padsSci) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.DRUMTRAKS_SAMPLES,
            Random(1984),
            activePadIndices = (0..15).toSet()
        )
        assertEquals(16, padsSci.count { it.vintageDrumPatch != null })
        for (filledIdx in listOf(1, 5, 10)) {
            assertFalse(DrumtraksSampleBank.isEmptyPad(VintageDrumGenre.DRUMTRAKS_SAMPLES.name, filledIdx))
            assertTrue(padsSci[filledIdx].pcm.isNotEmpty())
        }
        assertEquals(listOf(0, 0, 2, 5, 1, 1, 1, 2, 3, 3, 3, 5, 5, 5, 4, 4), padsSci.map { it.muteGroup })
        for (pad in padsSci) {
            val p = requireNotNull(pad.vintageDrumPatch)
            assertTrue(p.hasSampleTuning)
            assertEquals(DrumtraksSampleBank.PITCH_MIN, p.copy(pitchSemitones = -20f).validated().pitchSemitones, 0f)
            assertEquals(DrumtraksSampleBank.PITCH_MAX, p.copy(pitchSemitones = 20f).validated().pitchSemitones, 0f)
            assertTrue(pad.pcm.isNotEmpty())
        }

        val slotsSci = KitShaper.shapeKit(
            padsSci, KitDynamicsMode.HARD_127, TailLimitMode.FULL, 400, MasterColorMode.CLEAN
        ).map { PadSlotUi(it.padIndex, it) }
        val encoded = KitShareCodec.encodeSnapshot(
            engineTag = "OLD",
            genreEnumName = VintageDrumGenre.DRUMTRAKS_SAMPLES.name,
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            bpm = 118,
            seedHex = "0400",
            pads = slotsSci,
            shaping = KitShapingConfig()
        )
        val decoded = requireNotNull(KitShareCodec.decode(encoded))
        val snapshot = requireNotNull(decoded.padSnapshot)
        assertTrue(snapshot[1].slot.kitPad.vintageDrumPatch != null)
        assertTrue(snapshot[0].slot.kitPad.vintageDrumPatch != null)
    }




    @Test
    fun menuBanksKeepFactoryFirstAndOnlyExposeRetainedCuratedGenres() {
        val machines = VintageDrumSynth.factoryBanks.mapNotNull { it.machineGroup }.distinct()
        assertEquals(10, machines.size)
        for (machine in machines) {
            val menu = VintageDrumSynth.menuBanksFor(machine)
            val factory = menu.filter { !it.isModern }
            val curated = menu.filter { it.isModern }
            assertTrue("Expected factory bank(s) for $machine", factory.isNotEmpty())
            val expectedCuratedCount = when (machine) {
                VintageMachineGroup.DMX,
                VintageMachineGroup.LM2,
                VintageMachineGroup.TR707,
                VintageMachineGroup.TR727,
                VintageMachineGroup.TR505,
                VintageMachineGroup.RZ1,
                VintageMachineGroup.DRUMULATOR,
                VintageMachineGroup.SP12,
                VintageMachineGroup.TR626 -> 0
                else -> 5
            }
            assertEquals("Unexpected curated genre count for $machine", expectedCuratedCount, curated.size)
            assertEquals(factory + curated, menu)
            for (genre in menu) {
                val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                    genre, Random(1985), activePadIndices = emptySet()
                )
                assertEquals(genre, resolved)
                assertEquals(16, pads.size)
            }
        }
    }

    @Test
    fun sp12FactoryRomsExposeAllTwentyFourAuthenticSamplesAcrossTwoKits() {
        val roms = listOf(
            "SP12LS12.bin", "SP12LS34.bin",
            "SP12MS1.bin", "SP12MS2.bin", "SP12MS3.bin", "SP12MS4.bin"
        )
        for (rom in roms) {
            val bytes = javaClass.getResourceAsStream("/old/sp12/$rom")?.use { it.readBytes() }
            assertNotNull("Missing SP-12 ROM $rom", bytes)
            assertEquals("Unexpected ROM size for $rom", 32_768, requireNotNull(bytes).size)
        }
        assertEquals(
            DrumtraksSampleBank.FIRST_ID + DrumtraksSampleBank.VOICE_COUNT,
            Sp12SampleBank.FIRST_ID
        )
        assertEquals(24, Sp12SampleBank.VOICE_COUNT)
        assertEquals(
            listOf(VintageDrumGenre.SP12_SAMPLES, VintageDrumGenre.SP12_ELEC_SAMPLES),
            VintageDrumSynth.menuBanksFor(VintageMachineGroup.SP12)
        )

        val seenPresetIds = mutableSetOf<Int>()
        for (genre in listOf(VintageDrumGenre.SP12_SAMPLES, VintageDrumGenre.SP12_ELEC_SAMPLES)) {
            val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                genre,
                Random(1200),
                activePadIndices = (0..15).toSet()
            )
            assertEquals(genre, resolved)
            assertEquals(16, pads.size)
            for (pad in pads) {
                val patch = requireNotNull(pad.vintageDrumPatch)
                assertEquals(Sp12SampleBank.MACHINE, patch.machineId)
                assertTrue(Sp12SampleBank.contains(patch.presetId))
                assertTrue(patch.isSp12Voice)
                assertFalse(patch.hasSampleHatDecay)
                assertTrue(patch.usesSampleBank)
                assertTrue(patch.hasSampleTuning)
                assertTrue("Expected non-empty PCM for ${pad.name}", pad.pcm.isNotEmpty())
                val peak = pad.pcm.maxOf { kotlin.math.abs(it.toInt()) }
                assertTrue("Expected audible peak for ${pad.name}, got $peak", peak > 1600)
                seenPresetIds.add(patch.presetId)
            }
            assertEquals("SP-12 12B · 26kHz · TUNE ±12ST · DEC", pads[0].telemetrySummary())
            assertEquals(1, pads[4].muteGroup)
            assertEquals(1, pads[5].muteGroup)
            assertEquals(1, pads[6].muteGroup)
            assertTrue(pads[4].pcm.size < pads[6].pcm.size)

            val code = KitShareCodec.encode(
                "OLD",
                genre.name,
                36,
                MusicalScale.NATURAL_MINOR,
                96,
                "1985",
                emptyList(),
                KitShapingConfig(seed = 1985)
            )
            assertTrue(code.isNotEmpty())
            assertEquals(genre.name, KitShareCodec.decode(code)?.genreName)
        }

        assertEquals(
            (Sp12SampleBank.FIRST_ID until Sp12SampleBank.FIRST_ID + 24).toSet(),
            seenPresetIds
        )

        val bassPatch = VintageDrumPatch(
            presetId = Sp12SampleBank.FIRST_ID,
            machineId = Sp12SampleBank.MACHINE,
            level = 1f
        )
        val highPcm = VintageDrumSynth.render(bassPatch.copy(pitchSemitones = 5f))
        val lowPcm = VintageDrumSynth.render(bassPatch.copy(pitchSemitones = -5f))
        assertTrue(highPcm.size < lowPcm.size)

        for (id in listOf(Sp12SampleBank.FIRST_ID, Sp12SampleBank.FIRST_ID + 16, Sp12SampleBank.FIRST_ID + 23)) {
            val fullPatch = VintageDrumPatch(presetId = id, machineId = Sp12SampleBank.MACHINE, decayScale = 1.0f, level = 1f)
            val shortPatch = fullPatch.copy(decayScale = 0.3f).validated()
            assertEquals(0.3f, shortPatch.decayScale, 0.001f)
            assertEquals(Sp12SampleBank.DECAY_MIN, fullPatch.copy(decayScale = 0.01f).validated().decayScale, 0.001f)
            assertEquals(Sp12SampleBank.DECAY_MAX, fullPatch.copy(decayScale = 2.0f).validated().decayScale, 0.001f)
            assertTrue(
                "Expected shorter decay PCM for SP-12 voice $id",
                VintageDrumSynth.render(shortPatch).size < VintageDrumSynth.render(fullPatch).size
            )
        }

        val (_, drumulatorPads) = VintageDrumSynth.generateRandomKit(
            VintageDrumGenre.DRUMULATOR_STOCK,
            Random(1983),
            activePadIndices = emptySet()
        )
        assertEquals("DRUMULATOR 8B µ-LAW · 26kHz", drumulatorPads[0].telemetrySummary())
    }

    @Test
    fun tr626UserSamplesExposeAllThirtyVoicesAcrossTwoSixteenPadKits() {
        val wavNames = listOf(
            "BD1.wav", "BD2.wav", "SD1.wav", "SD2.wav", "SD3.wav", "HCP.wav", "RIM.wav",
            "CHH.wav", "OHH.wav", "HT1.wav", "MT1.wav", "LT1.wav", "HT2.wav", "MT2.wav",
            "LT2.wav", "CB.wav", "CLAVES.wav", "TA_MB.wav", "SHAKER.wav", "RCY.wav", "CCY.wav",
            "CUP.wav", "CHY.wav", "H_AGOGO.wav", "L_AGOGO.wav", "M.HCG.wav", "O.HCG.wav",
            "LCG.wav", "HTB.wav", "LTB.wav"
        )
        for (name in wavNames) {
            assertNotNull("Missing TR-626 WAV $name", javaClass.getResourceAsStream("/old/tr626/$name"))
        }
        assertEquals(Sp12SampleBank.FIRST_ID + Sp12SampleBank.VOICE_COUNT, Tr626SampleBank.FIRST_ID)
        assertEquals(30, Tr626SampleBank.VOICE_COUNT)
        assertEquals(
            listOf(VintageDrumGenre.TR626_SAMPLES, VintageDrumGenre.TR626_LATIN_SAMPLES),
            VintageDrumSynth.menuBanksFor(VintageMachineGroup.TR626)
        )

        val seenIds = mutableSetOf<Int>()
        for (genre in listOf(VintageDrumGenre.TR626_SAMPLES, VintageDrumGenre.TR626_LATIN_SAMPLES)) {
            val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                genre,
                Random(626),
                activePadIndices = (0..15).toSet()
            )
            assertEquals(genre, resolved)
            assertEquals(16, pads.size)
            for (pad in pads) {
                val patch = requireNotNull(pad.vintageDrumPatch)
                assertEquals(Tr626SampleBank.MACHINE, patch.machineId)
                assertTrue(Tr626SampleBank.contains(patch.presetId))
                assertTrue(patch.isTr626Voice)
                assertTrue(patch.hasSampleVoiceDecay)
                assertTrue(patch.usesSampleBank)
                assertTrue(patch.hasSampleTuning)
                assertFalse(patch.hasSampleHatDecay)
                assertTrue("Expected non-empty PCM for ${pad.name}", pad.pcm.isNotEmpty())
                val peak = pad.pcm.maxOf { kotlin.math.abs(it.toInt()) }
                assertTrue("Expected audible peak for ${pad.name}, got $peak", peak > 1200)
                seenIds.add(patch.presetId)
            }
            assertEquals("TR-626 8B · 25kHz · TUNE ±12ST · DEC", pads[0].telemetrySummary())
            assertEquals(1, pads[4].muteGroup)
            if (genre == VintageDrumGenre.TR626_SAMPLES) {
                assertEquals(1, pads[6].muteGroup)
            }

            val code = KitShareCodec.encode(
                "OLD",
                genre.name,
                36,
                MusicalScale.NATURAL_MINOR,
                118,
                "0626",
                emptyList(),
                KitShapingConfig(seed = 626)
            )
            assertTrue(code.isNotEmpty())
            assertEquals(genre.name, KitShareCodec.decode(code)?.genreName)
        }
        assertEquals((Tr626SampleBank.FIRST_ID until Tr626SampleBank.FIRST_ID + 30).toSet(), seenIds)

        val basePatch = VintageDrumPatch(
            presetId = Tr626SampleBank.FIRST_ID + 2,
            machineId = Tr626SampleBank.MACHINE,
            level = 1f
        )
        assertTrue(
            VintageDrumSynth.render(basePatch.copy(pitchSemitones = 5f)).size <
                VintageDrumSynth.render(basePatch.copy(pitchSemitones = -5f)).size
        )
        assertEquals(Tr626SampleBank.PITCH_MIN, basePatch.copy(pitchSemitones = -20f).validated().pitchSemitones, 0f)
        assertEquals(Tr626SampleBank.PITCH_MAX, basePatch.copy(pitchSemitones = 20f).validated().pitchSemitones, 0f)

        val shortPatch = basePatch.copy(decayScale = 0.3f).validated()
        assertEquals(0.3f, shortPatch.decayScale, 0.001f)
        assertEquals(Tr626SampleBank.DECAY_MIN, basePatch.copy(decayScale = 0.01f).validated().decayScale, 0.001f)
        assertEquals(Tr626SampleBank.DECAY_MAX, basePatch.copy(decayScale = 2.0f).validated().decayScale, 0.001f)
        assertTrue(VintageDrumSynth.render(shortPatch).size < VintageDrumSynth.render(basePatch).size)
    }
}
