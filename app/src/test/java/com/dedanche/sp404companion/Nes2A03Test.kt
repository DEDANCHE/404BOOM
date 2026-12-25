package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.storage.PadPatchStorage
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.PadTweakEngine
import com.dedanche.sp404companion.ui.viewmodel.tweakDisplayValues
import com.dedanche.sp404companion.ui.viewmodel.toKitSaveRequest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.concurrent.CancellationException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

class Nes2A03Test {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun mmc5DirectPcmHoldsItsValueAndIgnoresWritesInReadMode() {
        fun render(vararg writes: NesRegisterWrite) = NesPadRenderer.renderRaw(
            NesPadProgram(2_000, writes.toList(), expansionProfile = NesExpansionProfile.MMC5,
                expansionIsNoiseOnly = true)
        )
        val sample = NesRegisterWrite(0, 0x5011, 200)
        val direct = render(sample)
        val silent = render()
        assertFalse(silent.contentEquals(direct))
        assertArrayEquals(direct, render(sample, NesRegisterWrite(500, 0x5011, 0)), 0f)
        assertArrayEquals(silent, render(NesRegisterWrite(0, 0x5010, 1), sample), 0f)

        val pad = NesMmc5Kit.patches(36, MusicalScale.NATURAL_MINOR, Random(12)).first()
        val patch = requireNotNull(pad.chipPatch)
        assertEquals(NesChipKit.MMC5_PCM_VERSION, patch.nesProgramVersion)
        val current = NesChipKit.program(patch, 127)
        val previous = NesChipKit.program(patch.copy(nesProgramVersion = NesChipKit.CURRENT_VERSION), 127)
        assertTrue(current.writes.any { it.address == 0x5011 && it.value != 128 })
        assertEquals(previous.writes, current.writes.filterNot { it.address == 0x5011 })
        assertFalse(NesPadRenderer.renderRaw(current).contentEquals(NesPadRenderer.renderRaw(previous)))
    }

    @Test
    fun ntscNoiseClockTweaksStepHardwarePeriodsWithoutChangingTrianglePitch() {
        val pads = NesChipKit.patches(36, MusicalScale.NATURAL_MINOR, Random(0x102A))
        fun tweak(pad: KitPad, pitch: Float = 0f, tone: Float = 1f) =
            PadTweakEngine.applyPadTweak(pad, pitch, 1f, tone, 0f, 0f, 0f, null, null) {}
        fun noiseRegister(pad: KitPad) = NesChipKit.program(checkNotNull(pad.chipPatch), 127)
            .writes.single { it.address == 0x400E }.value

        val shortHat = pads[5]
        val fast = tweak(shortHat, pitch = 1f)
        assertEquals(noiseRegister(shortHat) - 1, noiseRegister(fast))
        assertEquals(shortHat.chipPatch!!.baseHz, fast.chipPatch!!.baseHz, 0f)
        assertNotEquals(shortHat.tweakDisplayValues().pit, fast.tweakDisplayValues().pit)
        assertEquals(noiseRegister(fast), noiseRegister(tweak(fast, pitch = 1f)))
        assertEquals(noiseRegister(shortHat), noiseRegister(tweak(fast, pitch = -1f)))

        val snare = pads[2]
        val brighter = tweak(snare, tone = 1.28f)
        val snarePatch = checkNotNull(snare.chipPatch)
        val brighterPatch = checkNotNull(brighter.chipPatch)
        assertEquals(noiseRegister(snare) - 1, noiseRegister(brighter))
        assertEquals(snarePatch.baseHz, brighterPatch.baseHz, 0f)
        assertEquals(snarePatch.toneHz, brighterPatch.toneHz, 0f)
        assertNotEquals(snare.tweakDisplayValues().ton, brighter.tweakDisplayValues().ton)
        val pitched = tweak(snare, pitch = 1f)
        assertTrue(pitched.chipPatch!!.baseHz > snarePatch.baseHz)
        assertEquals(noiseRegister(snare), noiseRegister(pitched))
    }

    @Test
    fun wildcardSelectsOnlyRegisterKitsAndStandalonePatchesStillDecode() {
        val edited = KitPad(1, "Saved pulse", ShortArray(0), chipPatch = ChipDrumPatch(DrumVoice.KICK, 81f, 100f))
        val oldPatch = JSONObject(checkNotNull(PadPatchStorage.encode(edited)))
        oldPatch.getJSONObject("data").getJSONObject("chipPatch").remove("nesProgramVersion")
        oldPatch.getJSONObject("data").getJSONObject("chipPatch").remove("nesExpansionProfile")
        oldPatch.getJSONObject("data").getJSONObject("chipPatch").remove("ay38910")
        oldPatch.getJSONObject("data").getJSONObject("chipPatch").remove("ay38910ProgramVersion")
        oldPatch.getJSONObject("data").getJSONObject("chipPatch").remove("huc6280")
        oldPatch.getJSONObject("data").getJSONObject("chipPatch").remove("huc6280ProgramVersion")
        oldPatch.getJSONObject("data").getJSONObject("chipPatch").remove("sid8580")
        oldPatch.getJSONObject("data").getJSONObject("chipPatch").remove("sid8580ProgramVersion")
        oldPatch.getJSONObject("data").getJSONObject("chipPatch").remove("saa1099")
        oldPatch.getJSONObject("data").getJSONObject("chipPatch").remove("saa1099ProgramVersion")
        oldPatch.getJSONObject("data").getJSONObject("chipPatch").remove("amigaPaula")
        oldPatch.getJSONObject("data").getJSONObject("chipPatch").remove("amigaPaulaProgramVersion")
        assertEquals(
            edited.chipPatch,
            PadPatchStorage.restore(edited.copy(chipPatch = null), oldPatch.toString()).chipPatch
        )
        val rolls = (0..31).map { ChipDrumSynth.resolveGenre(ChipDrumGenre.ANY, Random(it)) }
        assertTrue(rolls.all { it.registerFamily != null })
        assertTrue(rolls.toSet().size > 4)
    }

    @Test
    fun ntscKitSharesAnEditedLockedPadAndRestoresItsRender() {
        val seed = 0x102A
        val config = KitShapingConfig(seed = seed)
        val raw = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.NES_NTSC, 36, MusicalScale.NATURAL_MINOR, Random(seed), emptySet()
        )
        assertEquals((0..15).toList(), raw.map { it.padIndex })
        assertTrue(raw.all { it.chipPatch?.nesProgramVersion == NesChipKit.CURRENT_VERSION })
        val edited = raw.toMutableList()
        edited[0] = raw[0].copy(name = "Tuned NES kick", chipPatch = raw[0].chipPatch!!.copy(baseHz = 69f))
        edited[7] = raw[7].copy(chipPatch = raw[7].chipPatch!!.copy(nesProgramVersion = NesChipKit.VERSION_1))
        edited[10] = raw[10].copy(chipPatch = raw[10].chipPatch!!.copy(nesProgramVersion = NesChipKit.VERSION_2))
        val shaped = KitShaper.shapeKit(edited, config.dynamics, config.tailLimit, seed, config.masterColor)
        assertTrue(shaped.all { it.pcm.size > 1200 && it.pcm.any { sample -> sample != 0.toShort() } })
        assertEquals(16, shaped.map { it.pcm.contentHashCode() }.toSet().size)
        val locked = setOf(0, 7, 10)
        val slots = shaped.map { PadSlotUi(it.padIndex, it, isLocked = it.padIndex in locked) }
        val code = KitShareCodec.encodeSnapshot("CHP", ChipDrumGenre.NES_NTSC.name,
            36, MusicalScale.NATURAL_MINOR, 130, "102A", slots, config)
        val decoded = checkNotNull(KitShareCodec.decode(code))
        val loaded = checkNotNull(decoded.padSnapshot)
        val first = loaded.first().slot
        assertTrue(first.isLocked)
        assertEquals("Tuned NES kick", first.kitPad.name)
        assertEquals(edited[0].chipPatch, first.kitPad.chipPatch)
        assertEquals(locked, loaded.filter { it.slot.isLocked }.map { it.slot.index }.toSet())
        assertEquals(NesChipKit.VERSION_1, loaded[7].slot.kitPad.chipPatch!!.nesProgramVersion)
        assertEquals(NesChipKit.VERSION_2, loaded[10].slot.kitPad.chipPatch!!.nesProgramVersion)
        for ((slot, checksum) in loaded) {
            val restored = KitShaper.recreatePad(slot.kitPad) {}
            assertEquals(checksum, restored.pcm.contentHashCode())
            assertArrayEquals(shaped[slot.index].pcm, restored.pcm)
        }

        val sessionDir = temp.newFolder("chp-session")
        LocalKitStorage(sessionDir).save(GeneratorUiState(
            activeTab = 4, selectedChipGenre = ChipDrumGenre.NES_NTSC,
            resolvedChipGenre = ChipDrumGenre.NES_NTSC, chipSeedHex = "102A", chipPads = slots
        ).toKitSaveRequest())
        val session = checkNotNull(LocalKitStorage(sessionDir).load())
        assertEquals(ChipDrumGenre.NES_NTSC, session.resolvedChipGenre)
        assertEquals("102A", session.chipSeedHex)

        val vault = PresetVaultStorage(temp.newFolder("chp-vault"))
        assertNotNull(vault.saveKit(
            name = "NES mixed", engineTag = "CHP", genreShort = "NES NTSC",
            genreEnumName = ChipDrumGenre.NES_NTSC.name, seedHex = "102A", rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR, suggestedBpm = 130, shareCode = code, pads = slots
        ))
        val backup = ByteArrayOutputStream()
        assertEquals(1, vault.exportVaultToZip(backup))
        val target = PresetVaultStorage(temp.newFolder("chp-imported"))
        assertEquals(1, target.importVaultFromZip(backup.toByteArray().inputStream()))
        val saved = target.listKits().single()
        assertEquals(code, saved.shareCode)
        val restoredVaultPads = checkNotNull(target.loadKitPads(saved))
        for (restored in listOf(session.chipPads, restoredVaultPads)) {
            assertEquals(16, restored.size)
            for ((original, restoredSlot) in slots.zip(restored)) {
                assertEquals(original.isLocked, restoredSlot.isLocked)
                assertEquals(original.kitPad.name, restoredSlot.kitPad.name)
                assertEquals(original.kitPad.muteGroup, restoredSlot.kitPad.muteGroup)
                assertEquals(original.kitPad.chipPatch, restoredSlot.kitPad.chipPatch)
                assertEquals(original.kitPad.renderRecipe, restoredSlot.kitPad.renderRecipe)
                assertArrayEquals(original.kitPad.pcm, restoredSlot.kitPad.pcm)
            }
        }
    }

    @Test
    fun ntscShareEvenWithAllLegacyPadsLockedRequiresTheExactSnapshot() {
        val legacy = "NES_2A03"
        val ntsc = ChipDrumGenre.NES_NTSC.name
        val source = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.NES_NTSC, 36, MusicalScale.NATURAL_MINOR, Random(0x102A), emptySet()
        ).map { it.copy(chipPatch = it.chipPatch!!.copy(nesProgramVersion = 0)) }
        val config = KitShapingConfig(seed = 0x102A)
        val shaped = KitShaper.shapeKit(source, config.dynamics, config.tailLimit, config.seed, config.masterColor)
        val slots = shaped.map { PadSlotUi(it.padIndex, it, isLocked = true) }
        assertTrue(KitShareCodec.supportsSnapshot("CHP"))

        val header = "|CHP|$ntsc|C2|NATURAL_MINOR|130|102A|FFFF"
        for (code in listOf("SP404K1$header", "SP404K2$header|HARD_127|FULL|CLEAN")) {
            val historical = code.replace(ntsc, legacy)
            assertNull(KitShareCodec.decode(historical))
            assertFalse(KitShareCodec.isPortableCode("CHP", historical))
            assertNull(KitShareCodec.decode(code))
            assertFalse(KitShareCodec.isPortableCode("CHP", code))
        }

        val exact = KitShareCodec.encodeSnapshot("CHP", ntsc, 36, MusicalScale.NATURAL_MINOR, 130, "102A", slots, config)
        val restored = checkNotNull(KitShareCodec.decode(exact)?.padSnapshot)
        assertTrue(restored.all { it.slot.isLocked && it.slot.kitPad.chipPatch?.nesProgramVersion == 0 })
        assertEquals(shaped.map { it.pcm.contentHashCode() }, restored.map { it.pcmChecksum })
    }

    @Test
    fun ntscPatchUsesTheNormalHighRateExportAndRejectsUnknownVersions() {
        val pad = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.NES_NTSC, random = Random(17), activePadIndices = emptySet()
        )[1]
        val patch = checkNotNull(pad.chipPatch)
        assertThrows(IllegalArgumentException::class.java) {
            patch.copy(nesProgramVersion = NesChipKit.CURRENT_VERSION + 1).validated()
        }
        val (high, channels) = KitShaper.resolvePadFloatForExport(
            pad, listOf(pad), config = null, exportStereo = false, sampleRate = 96000
        )
        assertEquals(1, channels)
        assertTrue(high.size > 3_000 && high.all { it.isFinite() } && high.any { abs(it) > 0.01f })
        val format = com.dedanche.sp404companion.core.usb.WavBitFormat.PCM_24BIT
        val wav = com.dedanche.sp404companion.core.usb.Sp404UsbProtocol.floatPcmToWav(high, format, 96000)
        val header = java.nio.ByteBuffer.wrap(wav).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        assertEquals(96000, header.getInt(24))
        assertEquals(24, header.getShort(34).toInt())
    }

    @Test
    fun ntscKitPreservesV1AndV2AudioAndV3KeepsTheV2RegisterPrograms() {
        val seed = 0x102A
        val current = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.NES_NTSC, 36, MusicalScale.NATURAL_MINOR, Random(seed), emptySet()
        )
        fun withVersion(version: Int) = current.map { pad ->
            pad.copy(chipPatch = pad.chipPatch!!.copy(nesProgramVersion = version))
        }
        fun hashes(kit: List<KitPad>) =
            KitShaper.shapeKit(
                kit, KitDynamicsMode.HARD_127, TailLimitMode.FULL, seed, MasterColorMode.CLEAN,
                profile = SynthesisRenderProfile.ORIGINAL
            )
                .map { it.pcm.contentHashCode() }

        val expectedV1 = listOf(
            -356276503, 1456465436, 1919985245, -221984553, 137035572, -151377862, 1505505907,
            -813018607, 1518935786, 1923782130, 268881094, -81858568, -160813408, -1305589358,
            1496353190, -1151804722
        )
        val expectedV2 = expectedV1.toMutableList().apply {
            this[7] = -2138878236
            this[10] = 514975709
        }
        val v2 = withVersion(NesChipKit.VERSION_2)
        assertEquals(expectedV1, hashes(withVersion(NesChipKit.VERSION_1)))
        assertEquals(expectedV2, hashes(v2))
        assertNotEquals(expectedV2, hashes(current))
    }

    @Test
    fun lineOutWithoutTheLegacyPoleRecoversTheLowPulseFundamental() {
        val timer = 1016
        val frequency = Nes2A03.CLOCK_HZ / (16.0 * (timer + 1))
        val program = NesPadProgram(
            Nes2A03.CLOCK_HZ / 5,
            listOf(
                NesRegisterWrite(0, 0x4015, 1),
                NesRegisterWrite(0, 0x4000, 0xBF),
                NesRegisterWrite(0, 0x4001, 8),
                NesRegisterWrite(0, 0x4002, timer and 255),
                NesRegisterWrite(0, 0x4003, timer ushr 8)
            )
        )
        fun fundamental(pcm: FloatArray): Double {
            val radiansPerFrame = 2.0 * PI * frequency / NesPadRenderer.MASTER_RATE
            var real = 0.0
            var imaginary = 0.0
            for (frame in 4800 until 12655) {
                real += pcm[frame] * cos(radiansPerFrame * frame)
                imaginary += pcm[frame] * sin(radiansPerFrame * frame)
            }
            return hypot(real, imaginary)
        }
        val legacy = fundamental(NesPadRenderer.renderMaster(program))
        val lineOut = fundamental(NesPadRenderer.renderMaster(program, includeLegacy440HzHighPass = false))
        assertEquals(hypot(1.0, 440.0 / frequency), lineOut / legacy, 0.03)
    }

    @Test
    fun ntscPulseRetunesKeepTheInitialAndChangedHighWritesIndependentlyForEachChannel() {
        val bell = NesChipKit.patches(36, MusicalScale.NATURAL_MINOR, Random(0x102A))[11].chipPatch!!
        val patch = bell.copy(baseHz = 330f, pitchSweepSemi = 24f)
        val current = NesChipKit.program(patch, 127)
        val v1 = NesChipKit.program(patch.copy(nesProgramVersion = NesChipKit.VERSION_1), 127)
        assertEquals(listOf(8, 9), current.writes.filter { it.address == 0x4003 }.map { it.value })
        assertEquals(listOf(8), current.writes.filter { it.address == 0x4007 }.map { it.value })
        val highAddresses = setOf(0x4003, 0x4007)
        assertEquals(12, v1.writes.count { it.address in highAddresses })
        assertEquals(v1.writes.filterNot { it.address in highAddresses }, current.writes.filterNot { it.address in highAddresses })
    }

    @Test
    fun pulseTimersRunAtHalfCpuRateAndHighRegisterRestartsDutyOnly() {
        val chip = Nes2A03()
        chip.write(0x4015, 3)
        chip.write(0x4000, 0x1F)
        chip.write(0x4002, 8)
        chip.write(0x4003, 0)
        chip.write(0x4004, 0x1A)
        chip.write(0x4006, 8)
        chip.write(0x4007, 0)
        assertEquals(0, chip.levels().pulse1)
        chip.clock()
        assertEquals(0, chip.levels().pulse1)
        chip.clock()
        assertEquals(15, chip.levels().pulse1)
        assertEquals(10, chip.levels().pulse2)
        repeat(8) { chip.clock() }
        chip.write(0x4003, 0)
        assertEquals(0, chip.levels().pulse1)
        repeat(9) { chip.clock() }
        assertEquals(0, chip.levels().pulse1)
        chip.clock()
        assertEquals(15, chip.levels().pulse1)
        assertEquals(0, chip.levels().pulse2)
    }

    @Test
    fun pulseSweepNegatesDifferentlyOnTheTwoChannelsAtTheHalfFrame() {
        val chip = Nes2A03()
        chip.write(0x4015, 3)
        for (base in listOf(0x4000, 0x4004)) {
            chip.write(base, 0xBF)
            chip.write(base + 1, 0x89)
            chip.write(base + 2, 127)
            chip.write(base + 3, 0)
        }
        repeat(14913) { chip.clock() }
        val pulse1Edges = mutableListOf<Int>()
        val pulse2Edges = mutableListOf<Int>()
        var previous = chip.levels()
        repeat(4096) { cycle ->
            chip.clock()
            val next = chip.levels()
            if (previous.pulse1 == 0 && next.pulse1 > 0) pulse1Edges += cycle
            if (previous.pulse2 == 0 && next.pulse2 > 0) pulse2Edges += cycle
            previous = next
        }
        assertTrue(pulse1Edges.size >= 3 && pulse2Edges.size >= 3)
        assertEquals(16 * (63 + 1), pulse1Edges.last() - pulse1Edges[pulse1Edges.lastIndex - 1])
        assertEquals(16 * (64 + 1), pulse2Edges.last() - pulse2Edges[pulse2Edges.lastIndex - 1])
    }

    @Test
    fun pulseSweepTargetOverflowMutesEvenWhenSweepIsDisabled() {
        val chip = Nes2A03()
        chip.write(0x4015, 1)
        chip.write(0x4000, 0xFF)
        chip.write(0x4001, 0x01)
        chip.write(0x4002, 0)
        chip.write(0x4003, 6)
        assertEquals(0, chip.levels().pulse1)
        chip.write(0x4001, 0x09)
        assertEquals(15, chip.levels().pulse1)
        chip.write(0x4002, 7)
        chip.write(0x4003, 0)
        assertEquals(0, chip.levels().pulse1)
        chip.write(0x4002, 8)
        assertEquals(15, chip.levels().pulse1)
    }

    @Test
    fun triangleWaitsForLinearCounterAndHoldsItsDacWhenDisabled() {
        val chip = Nes2A03()
        chip.write(0x4015, 4)
        chip.write(0x4008, 1)
        chip.write(0x400A, 1)
        chip.write(0x400B, 0)
        repeat(7458) { chip.clock() }
        assertEquals(0, chip.levels().triangle)
        chip.clock()
        assertEquals(1, chip.levels().triangle)
        chip.write(0x4015, 0)
        repeat(256) { chip.clock() }
        assertEquals(1, chip.levels().triangle)
    }

    @Test
    fun ntscTrianglePadsWaitForTheFirstQuarterFrameBeforeMovingTheDac() {
        val kit = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.NES_NTSC, 36, MusicalScale.NATURAL_MINOR, Random(0x102A), emptySet()
        )
        val trianglePatches = kit.mapNotNull { it.chipPatch }.filter { it.waveform == ChipWaveform.TRIANGLE_4BIT }
        assertEquals(3, trianglePatches.size)
        for (patch in trianglePatches) {
            val program = NesChipKit.program(patch, 127)
            val firstPeriod = program.writes.first { it.address == 0x400A }.value or
                ((program.writes.first { it.address == 0x400B }.value and 7) shl 8)
            val chip = Nes2A03()
            for (write in program.writes.takeWhile { it.cycle == 0 }) chip.write(write.address, write.value)
            val timerInterval = firstPeriod + 1
            repeat(7456 + timerInterval) { chip.clock() }
            assertEquals(0, chip.levels().triangle)
            // The first timer tick advances between the two zero steps of the triangle DAC.
            repeat(timerInterval) { chip.clock() }
            assertEquals(1, chip.levels().triangle)
        }
    }

    @Test
    fun noiseHasHardwareFeedbackPeriodsAndEnvelopeClocks() {
        fun period(seed: Int, short: Boolean): Int {
            var state = seed
            var count = 0
            do {
                state = Nes2A03.shiftNoise(state, short)
                count++
                assertTrue(count <= 32767)
            } while (state != seed)
            return count
        }
        assertEquals(32767, period(1, false))
        assertEquals(93, period(1, true))
        assertEquals(31, period(1847, true))

        val chip = Nes2A03()
        chip.write(0x4015, 8)
        chip.write(0x400C, 0)
        chip.write(0x400E, 15)
        chip.write(0x400F, 0x08)
        repeat(7456) { chip.clock() }
        assertEquals(0, chip.levels().noise)
        chip.clock()
        assertEquals(15, chip.levels().noise)
        repeat(7456) { chip.clock() }
        assertEquals(14, chip.levels().noise)
    }

    @Test
    fun ntscClapNoiseDacIsSilentBetweenTheFourAttackBursts() {
        val kit = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.NES_NTSC, 36, MusicalScale.NATURAL_MINOR, Random(0x102A), emptySet()
        )
        val clap = kit.mapNotNull { it.chipPatch }.single { it.voice == DrumVoice.CLAP }
        val raw = NesPadRenderer.renderRaw(NesChipKit.program(clap, 127))
        val rawFramesPerMs = 2 * NesPadRenderer.MASTER_RATE / 1000
        for (startMs in listOf(0, 10, 20, 30)) {
            val start = (startMs + 1) * rawFramesPerMs
            val end = (startMs + 4) * rawFramesPerMs
            assertTrue((start until end).any { raw[it] > 0f })
        }
        for (startMs in listOf(5, 15, 25)) {
            val start = (startMs + 1) * rawFramesPerMs
            val end = (startMs + 4) * rawFramesPerMs
            assertTrue((start until end).all { raw[it] == 0f })
        }
    }

    @Test
    fun dmcUsesLsbFirstFixedStepsAndPreservesParityAtRails() {
        assertEquals(126, Nes2A03.stepDmc(126, true))
        assertEquals(1, Nes2A03.stepDmc(1, false))
        assertEquals(127, Nes2A03.stepDmc(125, true))
        assertEquals(0, Nes2A03.stepDmc(2, false))
        val chip = Nes2A03(byteArrayOf(0x05))
        chip.write(0x4010, 15)
        chip.write(0x4011, 64)
        chip.write(0x4015, 16)
        repeat(432) { chip.clock() }
        assertEquals(64, chip.levels().dmc)
        chip.clock()
        assertEquals(66, chip.levels().dmc)
        repeat(54) { chip.clock() }
        assertEquals(64, chip.levels().dmc)
        repeat(54) { chip.clock() }
        assertEquals(66, chip.levels().dmc)
    }

    @Test
    fun ntscDmcPadsFollowTheirEncodedBitsUntilCutoff() {
        val kit = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.NES_NTSC, 36, MusicalScale.NATURAL_MINOR, Random(0x102A), emptySet()
        )
        val patches = kit.mapNotNull { it.chipPatch }.filter { it.waveform == ChipWaveform.DPCM_1BIT }
        assertEquals(2, patches.size)
        for (patch in patches) {
            val program = NesChipKit.program(patch, 127)
            val chip = Nes2A03(program.dmcMemory)
            val cutoff = program.writes.first { it.address == 0x4015 && it.value == 0 }.cycle
            for (write in program.writes.takeWhile { it.cycle == 0 }) chip.write(write.address, write.value)
            repeat(432) { chip.clock() }
            assertEquals(64, chip.levels().dmc)

            val firstBitCycle = 433
            val bitPeriod = 54
            var expected = 64
            val bitCount = minOf(program.dmcMemory.size * 8, (cutoff - firstBitCycle + bitPeriod - 1) / bitPeriod)
            for (bit in 0 until bitCount) {
                chip.clock()
                val up = (program.dmcMemory[bit / 8].toInt() ushr (bit % 8)) and 1 != 0
                expected = (expected + if (up) 2 else -2).coerceIn(0, 126)
                assertEquals(expected, chip.levels().dmc)
                repeat(bitPeriod - 1) { chip.clock() }
            }
        }
    }

    @Test
    fun dmcBiasChangesNoiseGainBeforeBoardFiltering() {
        val chip = Nes2A03()
        chip.write(0x4015, 8)
        chip.write(0x400C, 0x1F)
        chip.clock()
        val silence = chip.output()
        chip.write(0x400F, 0)
        val deltaAtZero = chip.output() - silence
        chip.write(0x4011, 100)
        val atHigh = chip.output()
        chip.write(0x4015, 0)
        val deltaAtHigh = atHigh - chip.output()
        assertTrue(deltaAtZero > deltaAtHigh)
        assertTrue(deltaAtHigh > 0.0)
    }

    @Test
    fun noiseLengthExpiresOnTheSecondHalfFrame() {
        val chip = Nes2A03()
        chip.write(0x4015, 8)
        chip.write(0x400C, 0x1F)
        chip.write(0x400E, 15)
        chip.write(0x400F, 0x18) // Length index 3 loads two half-frames.
        repeat(29828) { chip.clock() }
        assertEquals(15, chip.levels().noise)
        chip.clock()
        assertEquals(0, chip.levels().noise)
    }

    @Test
    fun rawRendererWeightsWritesAtCpuCycleBoundaries() {
        val steady = NesPadRenderer.renderRaw(NesPadProgram(20, listOf(NesRegisterWrite(0, 0x4011, 64))))
        val delayed = NesPadRenderer.renderRaw(NesPadProgram(20, listOf(NesRegisterWrite(1, 0x4011, 64))))
        val expected = steady[0] * (1.0 - 192000.0 / Nes2A03.CLOCK_HZ)
        assertEquals(expected, delayed[0].toDouble(), 1e-7)
        assertEquals(steady[1], delayed[1], 0f)
    }

}
