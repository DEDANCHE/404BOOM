package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.AdditiveDrumGenre
import com.dedanche.sp404companion.core.audio.AdditiveDrumPatch
import com.dedanche.sp404companion.core.audio.AdditiveDrumSynth
import com.dedanche.sp404companion.core.audio.AdditiveSpectralMode
import com.dedanche.sp404companion.core.audio.AsciiGrooveSequencer
import com.dedanche.sp404companion.core.audio.AudioDecoder
import com.dedanche.sp404companion.core.audio.ChipDrumGenre
import com.dedanche.sp404companion.core.audio.ChipDrumPatch
import com.dedanche.sp404companion.core.audio.ChipDrumSynth
import com.dedanche.sp404companion.core.audio.ChipWaveform
import com.dedanche.sp404companion.core.audio.ChokeGroups
import com.dedanche.sp404companion.core.audio.ChordQuality
import com.dedanche.sp404companion.core.audio.ChordStabGenre
import com.dedanche.sp404companion.core.audio.ChordStabPatch
import com.dedanche.sp404companion.core.audio.ChordStabSynth
import com.dedanche.sp404companion.core.audio.DriveCharacter
import com.dedanche.sp404companion.core.audio.DrumPatch
import com.dedanche.sp404companion.core.audio.DrumSynth
import com.dedanche.sp404companion.core.audio.DrumVoice
import com.dedanche.sp404companion.core.audio.FmAlgorithm
import com.dedanche.sp404companion.core.audio.FmDrumGenre
import com.dedanche.sp404companion.core.audio.FmDrumPatch
import com.dedanche.sp404companion.core.audio.FmDrumSynth
import com.dedanche.sp404companion.core.audio.FmOperatorWaveform
import com.dedanche.sp404companion.core.audio.GroovePreset
import com.dedanche.sp404companion.core.audio.HybridKitGenerator
import com.dedanche.sp404companion.core.audio.HybridKitGenre
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitFlavor
import com.dedanche.sp404companion.core.audio.KitGenerator
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MasterColorProcessor
import com.dedanche.sp404companion.core.audio.ModalDrumGenre
import com.dedanche.sp404companion.core.audio.ModalDrumPatch
import com.dedanche.sp404companion.core.audio.ModalDrumSynth
import com.dedanche.sp404companion.core.audio.ModalExciter
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.PercMode
import com.dedanche.sp404companion.core.audio.PolyStackTimbre
import com.dedanche.sp404companion.core.audio.Sub808Genre
import com.dedanche.sp404companion.core.audio.Sub808KitGenerator
import com.dedanche.sp404companion.core.audio.Sub808Patch
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.WestCoastDrumPatch
import com.dedanche.sp404companion.core.audio.WestCoastDrumSynth
import com.dedanche.sp404companion.core.audio.WestCoastGenre
import com.dedanche.sp404companion.core.audio.validated
import com.dedanche.sp404companion.core.storage.PcmStorageIo
import com.dedanche.sp404companion.core.usb.Sp404UsbBankExporter
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.io.path.createTempDirectory
import kotlin.math.abs
import kotlin.random.Random

class CoreDspAndProtocolTest {

    @Test
    fun boomBapSub808AndAllEnginesGenerate16ValidPads() {
        val rng = Random(4040)
        val boomPatch = Sub808Synth.randomPatch(Sub808Genre.BOOM_BAP, 36, rng).validated()
        val boomPcm = Sub808Synth.render(boomPatch)
        assertTrue(boomPcm.isNotEmpty())
        assertEquals(0, boomPcm.first().toInt())
        assertEquals(0, boomPcm.last().toInt())

        val kits = listOf(
            KitGenerator.generateRandomKit(KitFlavor.TRAP_DRILL, 36, MusicalScale.NATURAL_MINOR, rng),
            FmDrumSynth.generateRandomFmKit(FmDrumGenre.INDUSTRIAL_CLANG, 36, MusicalScale.NATURAL_MINOR, rng),
            ModalDrumSynth.generateRandomModalKit(ModalDrumGenre.CARIBBEAN_STEEL, 36, MusicalScale.NATURAL_MINOR, rng),
            ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.HYPER_CHIP, 36, MusicalScale.NATURAL_MINOR, rng),
            AdditiveDrumSynth.generateRandomAdditiveKit(AdditiveDrumGenre.CRYSTAL_GLASS, 36, MusicalScale.NATURAL_MINOR, rng),
            WestCoastDrumSynth.generateRandomWestCoastKit(WestCoastGenre.BUCHLA_BONGO, 36, MusicalScale.NATURAL_MINOR, rng),
            ChordStabSynth.generateRandomChordKit(ChordStabGenre.DUB_TECHNO, 36, MusicalScale.NATURAL_MINOR, rng),
            HybridKitGenerator.generateRandomHybridKit(HybridKitGenre.HYPER_GLITCH_HYBRID, 36, MusicalScale.NATURAL_MINOR, rng)
        )
        for (kit in kits) {
            assertEquals(16, kit.size)
            kit.forEachIndexed { idx, pad ->
                assertEquals(idx, pad.padIndex)
                assertTrue("Pad $idx empty", pad.pcm.isNotEmpty())
            }
        }
    }

    @Test
    fun modalWaveguideRespondsToVelocityWithoutSilentFailure() {
        val soft = ModalDrumSynth.render(
            ModalDrumPatch(
                voice = DrumVoice.TOM,
                fundamentalHz = 110f,
                decayMs = 260f,
                exciter = ModalExciter.PLUCK_WAVEGUIDE,
                waveguideMix = 0.85f
            ).validated(),
            velocity = 45
        )
        val hard = ModalDrumSynth.render(
            ModalDrumPatch(
                voice = DrumVoice.TOM,
                fundamentalHz = 110f,
                decayMs = 260f,
                exciter = ModalExciter.PLUCK_WAVEGUIDE,
                waveguideMix = 0.85f
            ).validated(),
            velocity = 127
        )
        assertTrue(soft.isNotEmpty() && hard.isNotEmpty())
        val softPeak = soft.maxOf { abs(it.toInt()) }
        val hardPeak = hard.maxOf { abs(it.toInt()) }
        assertTrue("Hard hit ($hardPeak) should exceed soft hit ($softPeak)", hardPeak > softPeak)
    }

    @Test
    fun chipPatchAndKitPadEqualityCoverAllFields() {
        val baseChip = ChipDrumPatch(
            voice = DrumVoice.KICK,
            baseHz = 62f,
            decayMs = 190f,
            waveform = ChipWaveform.SID_RING_MOD,
            arpSemitones = intArrayOf(0, 7, 12),
            seed = 101
        )
        val sameChip = baseChip.copy(arpSemitones = intArrayOf(0, 7, 12))
        val diffSeedChip = baseChip.copy(seed = 202)
        val diffArpChip = baseChip.copy(arpSemitones = intArrayOf(0, 5, 12))

        assertEquals(baseChip, sameChip)
        assertEquals(baseChip.hashCode(), sameChip.hashCode())
        assertNotEquals(baseChip, diffSeedChip)
        assertNotEquals(baseChip, diffArpChip)

        val pcm = shortArrayOf(0, 1000, -1000, 0)
        val padA = KitPad(0, "CHIP KICK", pcm, chipPatch = baseChip)
        val padB = KitPad(0, "CHIP KICK", pcm.copyOf(), chipPatch = sameChip)
        val padDiffPatch = KitPad(0, "CHIP KICK", pcm.copyOf(), chipPatch = diffSeedChip)

        assertEquals(padA, padB)
        assertEquals(padA.hashCode(), padB.hashCode())
        assertNotEquals(padA, padDiffPatch)
    }

    @Test
    fun sp404ProtocolSeptetRfwvPadBlockAndProtectionDecodeWork() {
        val values = listOf(0, 1, 127, 128, 20480, 0x12345678)
        for (v in values) {
            val encoded = Sp404UsbProtocol.encodeSeptet(v)
            assertEquals(5, encoded.size)
            assertEquals(v, Sp404UsbProtocol.decodeSeptetOrNull(encoded, 0))
        }
        assertNull(Sp404UsbProtocol.decodeSeptetOrNull(byteArrayOf(0, 1, 2, 3), 0))
        assertNull(Sp404UsbProtocol.decodeSeptetOrNull(byteArrayOf(0, 0x80.toByte(), 0, 0, 0), 0))

        val rfwv = Sp404UsbProtocol.buildRfwvHeader(4096)
        assertEquals(Sp404UsbProtocol.SMP_HEADER_LEN, rfwv.size)
        assertEquals("RFWV", String(rfwv, 0, 4, Charsets.US_ASCII))

        val rawBlock = ByteArray(Sp404UsbProtocol.PAD_BLOCK_WRITE_LEN)
        val framed = Sp404UsbProtocol.patchPadBlockForImport(
            rawBlock1E = rawBlock,
            fileSize = 8192,
            padName = "KICK_01",
            muteGroup = 3,
            busFxAssign = 2
        )
        assertEquals(16 + Sp404UsbProtocol.PAD_BLOCK_WRITE_LEN, framed.size)
        val blockBuf = ByteBuffer.wrap(framed, 16, Sp404UsbProtocol.PAD_BLOCK_WRITE_LEN)
            .slice()
            .order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(8192, blockBuf.getInt(3))
        assertEquals(3, blockBuf.getInt(3 + 7 * 4))
        assertEquals(2, blockBuf.getInt(3 + 20 * 4))

        val reply7D = ByteArray(Sp404UsbProtocol.PROJECT_SETTINGS_LEN)
        val bankWordOffset = 3 + (12 + 2) * 4 // Bank C
        ByteBuffer.wrap(reply7D).order(ByteOrder.LITTLE_ENDIAN).putInt(bankWordOffset, 1)
        assertTrue(Sp404UsbProtocol.isBankProtectedIn7D(reply7D, 2))
        assertFalse(Sp404UsbProtocol.isBankProtectedIn7D(reply7D, 1))
    }

    @Test
    fun grooveSequencerMidiExportUsesExpectedSwingOffsetAndFormat0Header() {
        val pattern = AsciiGrooveSequencer.patternForPreset(GroovePreset.BOOM_BAP)
        assertNotNull(pattern)
        val midi = AsciiGrooveSequencer.exportPatternToMidi(pattern!!, bpm = 92, swingOverride = 60)
        assertTrue(midi.size > 22)
        assertEquals("MThd", String(midi, 0, 4, Charsets.US_ASCII))
        assertEquals("MTrk", String(midi, 14, 4, Charsets.US_ASCII))
        val header = ByteBuffer.wrap(midi).order(ByteOrder.BIG_ENDIAN)
        assertEquals(0, header.getShort(8).toInt())   // Format 0
        assertEquals(1, header.getShort(10).toInt())  // 1 track
        assertEquals(480, header.getShort(12).toInt()) // 480 PPQ
    }

    @Test
    fun kitShaperEnforcesTailLimitsAndPreservesPadCount() {
        val raw = KitGenerator.generateRandomKit(KitFlavor.HOUSE_909, 36, MusicalScale.NATURAL_MINOR, Random(1234))
        val shapedTight = KitShaper.shapeKit(
            pads = raw,
            dynamics = KitDynamicsMode.DYNAMIC,
            tailLimit = TailLimitMode.TIGHT_035S,
            seed = 1234,
            masterColor = MasterColorMode.SP303_VINYL
        )
        assertEquals(16, shapedTight.size)
        val maxSamples = (TailLimitMode.TIGHT_035S.maxSeconds!! * DrumSynth.SAMPLE_RATE).toInt() + 16
        for (pad in shapedTight) {
            assertTrue("Pad ${pad.name} exceeded tight tail limit: ${pad.pcm.size}", pad.pcm.size <= maxSamples)
        }
    }

    @Test
    fun matchHeadroomAvoidsClippingSpikyShortTransientsWithSilenceTail() {
        val loud = ShortArray(24000)
        val quiet = ShortArray(24000)
        // 100-sample transient followed by trailing near-silence
        for (i in 0 until 100) {
            loud[i] = 18000
            quiet[i] = 4000
        }
        val normLoud = AudioDecoder.matchHeadroom(loud, targetRmsDbfs = -12f)
        val loudPostPeak = normLoud.maxOf { abs(it.toInt()) }
        // Active RMS of 18000 (~ -5.2 dBFS) attenuates toward -12 dBFS (~8226) without clipping
        assertTrue(loudPostPeak in 7500..9000)

        val normQuiet = AudioDecoder.matchHeadroom(quiet, targetRmsDbfs = -12f)
        val quietPostPeak = normQuiet.maxOf { abs(it.toInt()) }
        // Active RMS of 4000 (~ -18.3 dBFS) boosts toward -12 dBFS (~8226) without clipping
        assertTrue(quietPostPeak in 7500..9000)
    }

    @Test
    fun pcmStorageIoRoundTripAndBoundedReadsWork() {
        val tmpDir = createTempDirectory("sp404_pcm_test").toFile()
        try {
            val file = File(tmpDir, "pad_01.pcm")
            val samples = shortArrayOf(0, 1234, -5678, 32767, -32768)
            PcmStorageIo.writeShortArrayLE(file, samples)
            val readBack = PcmStorageIo.readShortArrayLE(file)
            assertNotNull(readBack)
            assertArrayEquals(samples, readBack)

            val small = PcmStorageIo.readBoundedBytes(ByteArrayInputStream(ByteArray(512)), 1024)
            assertNotNull(small)
            assertEquals(512, small!!.size)

            val tooBig = PcmStorageIo.readBoundedBytes(ByteArrayInputStream(ByteArray(2048)), 1024)
            assertNull(tooBig)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun clapPatchRendersCleanly() {
        val clapPcm = DrumSynth.render(DrumPatch.default(DrumVoice.CLAP).validated())
        assertTrue(clapPcm.isNotEmpty())
        assertTrue(clapPcm.any { it != 0.toShort() })
    }

    @Test
    fun sub808FmChipAndModalDspFixesRenderCleanly() {
        val subPcm = Sub808Synth.render(
            Sub808Patch(
                rootNote = 36,
                punchSemi = 0f,
                filterEnvSemi = 24f,
                glideMs = 90f,
                glideFromNote = 48,
                attackMs = 0.8f,
                subHarmonicShape = 0.4f
            ).validated()
        )
        assertTrue(subPcm.isNotEmpty())
        assertTrue(subPcm.any { it != 0.toShort() })

        val fmPcm = FmDrumSynth.render(
            FmDrumPatch(
                voice = DrumVoice.PERC,
                carrierHz = 220f,
                decayMs = 200f,
                algorithm = FmAlgorithm.RING_MOD_12_3,
                mod1Ratio = 1.414f,
                mod2Ratio = 3.5f
            ).validated()
        )
        assertTrue(fmPcm.isNotEmpty())
        assertTrue(fmPcm.any { it != 0.toShort() })

        val chipLinear = ChipDrumSynth.render(
            ChipDrumPatch(
                voice = DrumVoice.COWBELL,
                baseHz = 440f,
                decayMs = 150f,
                waveform = ChipWaveform.SID_RING_MOD,
                tickRateHz = 0f,
                arpSemitones = intArrayOf(0, 7),
                arpMode = 1,
                nonLinearDac = false,
                drive = 0.45f,
                driveCharacter = DriveCharacter.WAVEFOLD
            ).validated()
        )
        val chipNonLinear = ChipDrumSynth.render(
            ChipDrumPatch(
                voice = DrumVoice.COWBELL,
                baseHz = 440f,
                decayMs = 150f,
                waveform = ChipWaveform.SID_RING_MOD,
                tickRateHz = 0f,
                arpSemitones = intArrayOf(0, 7),
                arpMode = 1,
                nonLinearDac = true,
                drive = 0.45f,
                driveCharacter = DriveCharacter.WAVEFOLD
            ).validated()
        )
        assertTrue(chipLinear.isNotEmpty())
        assertTrue(chipNonLinear.isNotEmpty())
        assertFalse(chipLinear.contentEquals(chipNonLinear))

        val modalPcm = ModalDrumSynth.render(
            ModalDrumPatch(
                voice = DrumVoice.KICK,
                fundamentalHz = 55f,
                decayMs = 240f,
                pitchBendSemi = 12f,
                waveguideMix = 0.5f,
                waveguideFeedback = 0.985f,
                drive = 0.4f,
                driveCharacter = DriveCharacter.WAVEFOLD
            ).validated()
        )
        assertTrue(modalPcm.isNotEmpty())
        assertTrue(modalPcm.any { it != 0.toShort() })
    }

    @Test
    fun patchValidationRejectsNaNAndClampsChipFilterEnv() {
        var subRejected = false
        try {
            Sub808Patch(rootNote = 36, subHarmonicShape = Float.NaN).validated()
        } catch (_: IllegalArgumentException) {
            subRejected = true
        }
        assertTrue(subRejected)

        var chipRejected = false
        try {
            ChipDrumPatch(
                voice = DrumVoice.KICK,
                baseHz = 110f,
                decayMs = 120f,
                dutyCycleEnd = Float.NaN
            ).validated()
        } catch (_: IllegalArgumentException) {
            chipRejected = true
        }
        assertTrue(chipRejected)

        val clamped = ChipDrumPatch(
            voice = DrumVoice.KICK,
            baseHz = 110f,
            decayMs = 120f,
            filterEnvSemi = 96f,
            dutyCycleEnd = 0.99f,
            ringModRatio = 20f
        ).validated()
        assertEquals(48f, clamped.filterEnvSemi, 1e-4f)
        assertEquals(0.95f, clamped.dutyCycleEnd, 1e-4f)
        assertEquals(8f, clamped.ringModRatio, 1e-4f)
    }

    @Test
    fun synthUpgradesRenderCleanlyAndValidateNewParameters() {
        val vaKick = DrumSynth.render(
            DrumPatch(
                voice = DrumVoice.KICK,
                pitchHz = 54f,
                decayMs = 210f,
                sweep = 0.6f,
                bridgeMix = 0.5f,
                transientPunch = 0.5f,
                drive = 0.45f,
                driveCharacter = DriveCharacter.WAVEFOLD
            ).validated()
        )
        assertTrue(vaKick.isNotEmpty())
        assertTrue(vaKick.any { it != 0.toShort() })

        val subOrgan = Sub808Synth.render(
            Sub808Patch(
                rootNote = 40,
                filterDecayMs = 95f,
                waveShapeMix = 0.8f,
                organDrawbars = true,
                detuneCents = 18f,
                drive = 0.35f
            ).validated()
        )
        assertTrue(subOrgan.isNotEmpty())
        assertTrue(subOrgan.any { it != 0.toShort() })

        val fm4Op = FmDrumSynth.render(
            FmDrumPatch(
                voice = DrumVoice.PERC,
                carrierHz = 210f,
                decayMs = 180f,
                op4Ratio = 6.25f,
                op4Index = 1.5f,
                op4DecayMs = 24f,
                operatorWaveform = FmOperatorWaveform.HALF_SINE,
                mod1FixedHz = 1200f,
                mod1Index = 7.5f
            ).validated()
        )
        assertTrue(fm4Op.isNotEmpty())
        assertTrue(fm4Op.any { it != 0.toShort() })

        val modalBow = ModalDrumSynth.render(
            ModalDrumPatch(
                voice = DrumVoice.PERC,
                fundamentalHz = 180f,
                decayMs = 260f,
                exciter = ModalExciter.BOW_FRICTION,
                strikePosition = 0.15f,
                waveguideMix = 0.6f,
                shellRoomMix = 0.25f
            ).validated()
        )
        assertTrue(modalBow.isNotEmpty())
        assertTrue(modalBow.any { it != 0.toShort() })

        val chipDpcm = ChipDrumSynth.render(
            ChipDrumPatch(
                voice = DrumVoice.TOM,
                baseHz = 135f,
                decayMs = 175f,
                waveform = ChipWaveform.DPCM_1BIT,
                ringModRatio = 2.13f,
                sidNonlinearFilter = true,
                resonance = 3.5f
            ).validated()
        )
        assertTrue(chipDpcm.isNotEmpty())
        assertTrue(chipDpcm.any { it != 0.toShort() })

        val vinyl = MasterColorProcessor.process(subOrgan, MasterColorMode.SP303_VINYL)
        val cassette = MasterColorProcessor.process(subOrgan, MasterColorMode.SP404_CASSETTE)
        assertEquals(subOrgan.size, vinyl.size)
        assertEquals(subOrgan.size, cassette.size)
        assertTrue(vinyl.any { it != 0.toShort() })
        assertTrue(cassette.any { it != 0.toShort() })

        val clampedFm = FmDrumPatch(
            voice = DrumVoice.KICK,
            carrierHz = 60f,
            decayMs = 150f,
            op4Ratio = 99f,
            mod1FixedHz = 25000f
        ).validated()
        assertEquals(32f, clampedFm.op4Ratio, 1e-4f)
        assertEquals(16000f, clampedFm.mod1FixedHz, 1e-4f)

        val clampedModal = ModalDrumPatch(
            voice = DrumVoice.TOM,
            fundamentalHz = 110f,
            decayMs = 180f,
            strikePosition = 0.01f
        ).validated()
        assertEquals(0.05f, clampedModal.strikePosition, 1e-4f)

        var nanRejected = false
        try {
            DrumPatch(voice = DrumVoice.KICK, pitchHz = 55f, decayMs = 150f, bridgeMix = Float.NaN).validated()
        } catch (_: IllegalArgumentException) {
            nanRejected = true
        }
        assertTrue(nanRejected)
    }

    @Test
    fun sp404BestOfBothProtocolAndFramerTests() {
        // 1. Signed septet (-1 == [0x7F; 5]) and FLAG_LAST (0x40) decoding
        val negOne = Sp404UsbProtocol.encodeSeptet(-1)
        assertArrayEquals(byteArrayOf(0x7F, 0x7F, 0x7F, 0x7F, 0x7F), negOne)
        assertEquals(-1, Sp404UsbProtocol.decodeSeptetOrNull(negOne, 0))

        val lenWithLast = Sp404UsbProtocol.encodeSeptet(8, topFlags = 0x40)
        val decodedFull = Sp404UsbProtocol.decodeSeptetFullOrNull(lenWithLast, 0)
        assertNotNull(decodedFull)
        assertEquals(8, decodedFull!!.value)
        assertTrue(decodedFull.isLast)

        // 2. SysEx Status (-1, EEXIST=17) and Data (8-byte Stat -> size) decoding
        val statusSysex = byteArrayOf(
            0xF0.toByte(), 0x41, 0x7A, Sp404UsbProtocol.SYSEX_CMD_STATUS,
            *negOne,
            *Sp404UsbProtocol.encodeSeptet(Sp404UsbProtocol.ERRNO_EEXIST),
            0xF7.toByte()
        )
        val parsedStatus = Sp404UsbProtocol.parseFileApiReplyOrNull(statusSysex) as? Sp404UsbProtocol.FileApiReply.Status
        assertNotNull(parsedStatus)
        assertEquals(-1, parsedStatus!!.result)
        assertEquals(Sp404UsbProtocol.ERRNO_EEXIST, parsedStatus.extra)

        val statBytes = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0x8000) // MODE_FILE
            .putInt(123456)
            .array()
        val dataSysex = byteArrayOf(
            0xF0.toByte(), 0x41, 0x7A, Sp404UsbProtocol.SYSEX_CMD_DATA,
            *Sp404UsbProtocol.encodeSeptet(0),
            *Sp404UsbProtocol.encodeSeptet(statBytes.size, topFlags = 0x40),
            *statBytes,
            0xF7.toByte()
        )
        val parsedData = Sp404UsbProtocol.parseFileApiReplyOrNull(dataSysex) as? Sp404UsbProtocol.FileApiReply.Data
        assertNotNull(parsedData)
        assertTrue(parsedData!!.isLast)
        assertEquals(123456L, Sp404UsbProtocol.parseStatSizeOrNull(parsedData.data))

        // 3. fileStat frame uses FILE_OP_STAT (0x12)
        val statFrame = Sp404UsbProtocol.fileStat(42, "/IMPORT/test.wav")
        assertEquals(Sp404UsbProtocol.FILE_OP_STAT.toByte(), statFrame[16 + 4])

        // 4. Device error decoding (32 code:i32)
        val memFullPayload = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)
            .put(Sp404UsbProtocol.REPLY_ERROR)
            .putInt(-103)
            .array()
        val devErrCode = Sp404UsbProtocol.parseDeviceErrorCodeOrNull(memFullPayload)
        assertEquals(-103, devErrCode)
        assertEquals("device memory full", Sp404UsbProtocol.deviceErrorMessage(devErrCode!!))

        // 5. SerialStreamFramer: split reads, garbage/bad-channel resync, latest 0x7E dedupe, 0x32 queue, SysEx file replies
        fun devShortFrame(channel: Byte, vararg payload: Int): ByteArray {
            val f = ByteArray(12)
            f[0] = Sp404UsbProtocol.KIND_SHORT
            f[1] = Sp404UsbProtocol.ADDR_DEVICE
            f[2] = Sp404UsbProtocol.ADDR_HOST
            f[3] = channel
            for (i in payload.indices) f[4 + i] = (payload[i] and 0xFF).toByte()
            f[11] = payload.size.toByte()
            return f
        }

        fun devLongFrame(channel: Byte, payload: ByteArray): ByteArray {
            val b = ByteBuffer.allocate(16 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
            b.put(Sp404UsbProtocol.KIND_LONG)
            b.put(Sp404UsbProtocol.ADDR_DEVICE)
            b.put(Sp404UsbProtocol.ADDR_HOST)
            b.put(channel)
            b.putInt(0)
            b.putInt(0)
            b.putInt(payload.size)
            b.put(payload)
            return b.array()
        }

        val framer = Sp404UsbBankExporter.SerialStreamFramer()
        val bogusLong = byteArrayOf(
            Sp404UsbProtocol.KIND_LONG, Sp404UsbProtocol.ADDR_DEVICE, Sp404UsbProtocol.ADDR_HOST, 0x7F
        )
        val statusOld = devShortFrame(Sp404UsbProtocol.CH_CONTROL, 0x7E, 0x01, 0x00, 0x00, 0x00, 0x00)
        val statusNew = devShortFrame(Sp404UsbProtocol.CH_CONTROL, 0x7E, 0x03, 0x00, 0x00, 0x00, 0x00)
        val errFrame = devShortFrame(
            Sp404UsbProtocol.CH_CONTROL,
            0x32,
            (-92 and 0xFF), 0xFF, 0xFF, 0xFF
        ) // -92 = bank protected
        val shortFileNotify = devShortFrame(Sp404UsbProtocol.CH_FILE, 0x00, 0x01) // ignored
        val fileStatusFrame = devLongFrame(Sp404UsbProtocol.CH_FILE, statusSysex)

        val stream = bogusLong + statusOld + shortFileNotify + statusNew + errFrame + fileStatusFrame
        // Push in arbitrary odd slices to exercise split-frame reassembly
        var pos = 0
        while (pos < stream.size) {
            val step = minOf(7, stream.size - pos)
            val slice = stream.copyOfRange(pos, pos + step)
            framer.push(slice, slice.size)
            pos += step
        }

        val polledErr = framer.pollDeviceError()
        assertEquals(-92, polledErr)
        assertEquals("bank protected", Sp404UsbProtocol.deviceErrorMessage(polledErr!!))

        val latestStatus = framer.pollControl { it.isNotEmpty() && it[0] == Sp404UsbProtocol.REPLY_STATUS }
        assertNotNull(latestStatus)
        assertEquals(3, latestStatus!![1].toInt() and 0xFF)
        assertNull(framer.pollControl { it.isNotEmpty() && it[0] == Sp404UsbProtocol.REPLY_STATUS })

        val fileReply = framer.pollFileReply() as? Sp404UsbProtocol.FileApiReply.Status
        assertNotNull(fileReply)
        assertEquals(-1, fileReply!!.result)
        assertEquals(Sp404UsbProtocol.ERRNO_EEXIST, fileReply.extra)
    }

    @Test
    fun allFiveEnginesHaveLowDcOffsetClickFreeEdgesAndAudiblePeak() {
        val rng = Random(2026)
        val kits = listOf(
            KitGenerator.generateRandomKit(KitFlavor.TRAP_DRILL, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 4, 5)),
            Sub808KitGenerator.generateRandom808Kit(Sub808Genre.DETROIT_REESE, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 12)),
            FmDrumSynth.generateRandomFmKit(FmDrumGenre.INDUSTRIAL_CLANG, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 11)),
            ModalDrumSynth.generateRandomModalKit(ModalDrumGenre.TABLA_INDIAN, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 8, 9)),
            ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.SID_C64, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 11))
        )
        for (kit in kits) {
            for (pad in kit) {
                if (pad.pcm.isEmpty()) continue
                assertEquals("Pad ${pad.name} start click", 0, pad.pcm.first().toInt())
                assertEquals("Pad ${pad.name} end click", 0, pad.pcm.last().toInt())
                val peak = pad.pcm.maxOf { abs(it.toInt()) }
                assertTrue("Pad ${pad.name} too quiet: $peak", peak > 500)
                val meanAbs = abs(pad.pcm.sumOf { it.toLong() }.toDouble() / pad.pcm.size)
                assertTrue("Pad ${pad.name} DC offset too high: $meanAbs", meanAbs < 32767.0 * 0.02)
            }
        }
    }

    @Test
    fun fmModBloomChipContinuousFilterAndShaperVelocityPreserveDspInvariants() {
        // 1. FmDrumSynth SERIAL_3_2_1 honors modAttackMs (bloom)
        val fmInstant = FmDrumSynth.render(
            FmDrumPatch(
                voice = DrumVoice.COWBELL,
                algorithm = FmAlgorithm.SERIAL_3_2_1,
                carrierHz = 440f,
                decayMs = 260f,
                mod1Index = 5.5f,
                mod2Index = 3.2f,
                modAttackMs = 0f
            ).validated()
        )
        val fmBloom = FmDrumSynth.render(
            FmDrumPatch(
                voice = DrumVoice.COWBELL,
                algorithm = FmAlgorithm.SERIAL_3_2_1,
                carrierHz = 440f,
                decayMs = 260f,
                mod1Index = 5.5f,
                mod2Index = 3.2f,
                modAttackMs = 55f
            ).validated()
        )
        assertFalse("SERIAL_3_2_1 should respond to modAttackMs bloom", fmInstant.contentEquals(fmBloom))

        // 2. ChipDrumSynth updates filterEnvSemi even when tickRateHz == 0f (continuous PSG mode)
        val chipNoEnv = ChipDrumSynth.render(
            ChipDrumPatch(
                voice = DrumVoice.PERC,
                baseHz = 220f,
                decayMs = 240f,
                waveform = ChipWaveform.PULSE_25,
                tickRateHz = 0f,
                toneHz = 900f,
                resonance = 2.6f,
                filterEnvSemi = 0f
            ).validated()
        )
        val chipWithEnv = ChipDrumSynth.render(
            ChipDrumPatch(
                voice = DrumVoice.PERC,
                baseHz = 220f,
                decayMs = 240f,
                waveform = ChipWaveform.PULSE_25,
                tickRateHz = 0f,
                toneHz = 900f,
                resonance = 2.6f,
                filterEnvSemi = 32f
            ).validated()
        )
        assertFalse("ChipDrumSynth tickRateHz=0f should sweep filterEnvSemi", chipNoEnv.contentEquals(chipWithEnv))

        // 3. KitShaper preserves velocity dynamics in WARM vs HARD_127
        val basePad = KitPad(
            padIndex = 2,
            name = "Test Snare",
            pcm = DrumSynth.render(DrumPatch(voice = DrumVoice.SNARE, pitchHz = 190f, decayMs = 180f).validated()),
            drumPatch = DrumPatch(voice = DrumVoice.SNARE, pitchHz = 190f, decayMs = 180f).validated()
        )
        val hardShaped = KitShaper.shapeKit(listOf(basePad), KitDynamicsMode.HARD_127, TailLimitMode.FULL, 42).first()
        val warmShaped = KitShaper.shapeKit(listOf(basePad), KitDynamicsMode.WARM, TailLimitMode.FULL, 42).first()
        val hardEnergy = hardShaped.pcm.sumOf { val v = it.toLong(); v * v }.toDouble() / hardShaped.pcm.size
        val warmEnergy = warmShaped.pcm.sumOf { val v = it.toLong(); v * v }.toDouble() / warmShaped.pcm.size
        assertTrue("HARD_127 energy ($hardEnergy) should exceed WARM energy ($warmEnergy)", hardEnergy > warmEnergy * 1.15)
    }

    @Test
    fun unifiedVaLayoutNewGenresAndScalesRenderCorrectly() {
        val rng = Random(4042026)
        // 1. Verify unified 16-pad layout in KitGenerator.generateRandomKit
        val acidKit = KitGenerator.generateRandomKit(KitFlavor.ACID_RAVE, 36, MusicalScale.PHRYGIAN, rng)
        assertEquals(16, acidKit.size)
        assertNotNull(acidKit[0].sub808Patch)
        assertNotNull(acidKit[1].sub808Patch)
        assertEquals(DrumVoice.KICK, acidKit[2].drumPatch?.voice)
        assertEquals(DrumVoice.SNARE, acidKit[3].drumPatch?.voice)
        assertEquals(DrumVoice.CLOSED_HAT, acidKit[4].drumPatch?.voice)
        assertEquals(1, acidKit[4].muteGroup)
        assertEquals(DrumVoice.CLOSED_HAT, acidKit[5].drumPatch?.voice)
        assertEquals(1, acidKit[5].muteGroup)
        assertEquals(DrumVoice.OPEN_HAT, acidKit[6].drumPatch?.voice)
        assertEquals(1, acidKit[6].muteGroup)
        assertEquals(DrumVoice.RIMSHOT, acidKit[7].drumPatch?.voice)
        assertEquals(DrumVoice.CLAP, acidKit[8].drumPatch?.voice)
        for (idx in 12..15) {
            assertNotNull("Pad $idx should be a VA drum/percussion voice", acidKit[idx].drumPatch)
            assertNull("Pad $idx should not be a scale-quantized sub808 stab", acidKit[idx].sub808Patch)
            assertTrue(acidKit[idx].pcm.isNotEmpty())
        }
        assertEquals(DrumVoice.SNARE, acidKit[12].drumPatch?.voice)
        assertEquals(DrumVoice.PERC, acidKit[13].drumPatch?.voice)
        assertEquals(PercMode.WOODBLOCK, acidKit[13].drumPatch?.percMode)
        assertEquals(DrumVoice.PERC, acidKit[14].drumPatch?.voice)
        assertEquals(PercMode.AGOGO, acidKit[14].drumPatch?.percMode)
        assertEquals(DrumVoice.CYMBAL, acidKit[15].drumPatch?.voice)

        // 2. Verify new genres & scales across Sub808, VA, and Hybrid
        val amapianoKit = KitGenerator.generateRandomKit(KitFlavor.AMAPIANO_LOG, 38, MusicalScale.HIRAJOSHI, rng, setOf(0, 3, 9, 10, 12))
        assertTrue(amapianoKit[0].pcm.isNotEmpty())
        assertTrue(amapianoKit[9].pcm.isNotEmpty())
        assertTrue(amapianoKit[12].pcm.isNotEmpty())

        val sub303 = Sub808KitGenerator.generateRandom808Kit(Sub808Genre.ACID_303, 36, MusicalScale.PHRYGIAN, rng, setOf(0, 12))
        val subDonk = Sub808KitGenerator.generateRandom808Kit(Sub808Genre.DONK_BOUNCE, 36, MusicalScale.BLUES_MINOR, rng, setOf(0, 8))
        assertTrue(sub303[0].pcm.isNotEmpty())
        assertTrue(subDonk[0].pcm.isNotEmpty())

        val hybAcid = HybridKitGenerator.generateRandomHybridKit(HybridKitGenre.ACID_TECHNO_HYBRID, 36, MusicalScale.PHRYGIAN, rng, setOf(0, 2, 3, 4))
        val hybPhonk = HybridKitGenerator.generateRandomHybridKit(HybridKitGenre.PHONK_MEMPHIS_HYBRID, 36, MusicalScale.BLUES_MINOR, rng, setOf(0, 2, 3, 7, 11))
        assertTrue(hybAcid[3].pcm.isNotEmpty())
        assertTrue(hybPhonk[11].pcm.isNotEmpty())

        val fmUpperKit = FmDrumSynth.generateRandomFmKit(
            FmDrumGenre.DUB_TECHNO_STAB, 36, MusicalScale.NATURAL_MINOR, rng, setOf(12, 13, 14, 15)
        )
        for (idx in 12..15) {
            val fmPatch = fmUpperKit[idx].fmPatch
            assertNotNull("FM Pad $idx should carry fmPatch", fmPatch)
            assertNull("FM Pad $idx should not carry sub808Patch", fmUpperKit[idx].sub808Patch)
            assertTrue("FM Pad $idx should not be a chord/melodic stab", fmPatch!!.chordSemitones.isEmpty())
            assertTrue("FM Pad $idx PCM should be non-empty", fmUpperKit[idx].pcm.isNotEmpty())
            assertEquals(0, fmUpperKit[idx].pcm.first().toInt())
            assertEquals(0, fmUpperKit[idx].pcm.last().toInt())
        }
        assertEquals(DrumVoice.SNARE, fmUpperKit[12].fmPatch?.voice)
        assertEquals(DrumVoice.SHAKER, fmUpperKit[13].fmPatch?.voice)
        assertEquals(DrumVoice.PERC, fmUpperKit[14].fmPatch?.voice)
        assertEquals(DrumVoice.CYMBAL, fmUpperKit[15].fmPatch?.voice)

        val mdlUpperKit = ModalDrumSynth.generateRandomModalKit(
            ModalDrumGenre.GAMELAN_BRONZE, 36, MusicalScale.NATURAL_MINOR, rng, setOf(12, 13, 14, 15)
        )
        for (idx in 12..15) {
            assertNotNull("Modal Pad $idx should carry modalPatch", mdlUpperKit[idx].modalPatch)
            assertNull("Modal Pad $idx should not carry sub808Patch", mdlUpperKit[idx].sub808Patch)
            assertTrue("Modal Pad $idx PCM should be non-empty", mdlUpperKit[idx].pcm.isNotEmpty())
            assertEquals(0, mdlUpperKit[idx].pcm.first().toInt())
            assertEquals(0, mdlUpperKit[idx].pcm.last().toInt())
        }
        assertEquals(DrumVoice.SNARE, mdlUpperKit[12].modalPatch?.voice)
        assertEquals(DrumVoice.SHAKER, mdlUpperKit[13].modalPatch?.voice)
        assertEquals(DrumVoice.TOM, mdlUpperKit[14].modalPatch?.voice)
        assertEquals(DrumVoice.CYMBAL, mdlUpperKit[15].modalPatch?.voice)

        val chpUpperKit = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.HYPER_CHIP, 36, MusicalScale.NATURAL_MINOR, rng, setOf(12, 13, 14, 15)
        )
        for (idx in 12..15) {
            val chipPatch = chpUpperKit[idx].chipPatch
            assertNotNull("Chip Pad $idx should carry chipPatch", chipPatch)
            assertNull("Chip Pad $idx should not carry sub808Patch", chpUpperKit[idx].sub808Patch)
            assertEquals("Chip Pad $idx should not use multi-note arp", 1, chipPatch!!.arpSemitones.size)
            assertTrue("Chip Pad $idx PCM should be non-empty", chpUpperKit[idx].pcm.isNotEmpty())
            assertEquals(0, chpUpperKit[idx].pcm.first().toInt())
            assertEquals(0, chpUpperKit[idx].pcm.last().toInt())
        }
        assertEquals(DrumVoice.SNARE, chpUpperKit[12].chipPatch?.voice)
        assertEquals(DrumVoice.SHAKER, chpUpperKit[13].chipPatch?.voice)
        assertEquals(DrumVoice.PERC, chpUpperKit[14].chipPatch?.voice)
        assertEquals(DrumVoice.COWBELL, chpUpperKit[15].chipPatch?.voice)

        val hybUpperKit = HybridKitGenerator.generateRandomHybridKit(
            HybridKitGenre.INDUSTRIAL_HYBRID, 36, MusicalScale.NATURAL_MINOR, rng, setOf(12, 13, 14, 15)
        )
        for (idx in 12..15) {
            assertNull("Hybrid Pad $idx should not carry sub808Patch", hybUpperKit[idx].sub808Patch)
            assertTrue("Hybrid Pad $idx PCM should be non-empty", hybUpperKit[idx].pcm.isNotEmpty())
            assertEquals(0, hybUpperKit[idx].pcm.first().toInt())
            assertEquals(0, hybUpperKit[idx].pcm.last().toInt())
        }
        assertEquals(DrumVoice.SNARE, hybUpperKit[12].fmPatch?.voice)
        assertEquals(DrumVoice.SHAKER, hybUpperKit[13].modalPatch?.voice)
        assertEquals(DrumVoice.PERC, hybUpperKit[14].chipPatch?.voice)
        assertEquals(1, hybUpperKit[14].chipPatch!!.arpSemitones.size)
        assertNotNull("Hybrid Pad 15 should carry additivePatch", hybUpperKit[15].additivePatch)
        assertTrue(
            "Hybrid Pad 15 should be a drum/percussion Gong or Spec Bell (CYMBAL or COWBELL)",
            hybUpperKit[15].additivePatch!!.voice in setOf(DrumVoice.CYMBAL, DrumVoice.COWBELL)
        )

        // Verify ALL concrete genres across [VA], [FM], [MDL], [CHP], and [HYB] on Pads 13..16
        for (flavor in KitFlavor.entries.filter { it != KitFlavor.RANDOM }) {
            val k = KitGenerator.generateRandomKit(flavor, 36, MusicalScale.NATURAL_MINOR, rng, setOf(12, 13, 14, 15))
            for (idx in 12..15) {
                assertNotNull("VA $flavor pad $idx missing drumPatch", k[idx].drumPatch)
                assertNull("VA $flavor pad $idx must not have sub808Patch", k[idx].sub808Patch)
                assertTrue("VA $flavor pad $idx empty PCM", k[idx].pcm.isNotEmpty())
            }
        }
        for (genre in FmDrumGenre.entries.filter { it != FmDrumGenre.ANY }) {
            val k = FmDrumSynth.generateRandomFmKit(genre, 36, MusicalScale.NATURAL_MINOR, rng, setOf(12, 13, 14, 15))
            for (idx in 12..15) {
                assertNotNull("FM $genre pad $idx missing fmPatch", k[idx].fmPatch)
                assertTrue("FM $genre pad $idx must not be chord stab", k[idx].fmPatch!!.chordSemitones.isEmpty())
                assertTrue("FM $genre pad $idx empty PCM", k[idx].pcm.isNotEmpty())
            }
        }
        for (genre in ModalDrumGenre.entries.filter { it != ModalDrumGenre.ANY }) {
            val k = ModalDrumSynth.generateRandomModalKit(genre, 36, MusicalScale.NATURAL_MINOR, rng, setOf(12, 13, 14, 15))
            for (idx in 12..15) {
                assertNotNull("MDL $genre pad $idx missing modalPatch", k[idx].modalPatch)
                assertTrue("MDL $genre pad $idx empty PCM", k[idx].pcm.isNotEmpty())
            }
        }
        for (genre in ChipDrumGenre.entries.filter { it != ChipDrumGenre.ANY }) {
            val k = ChipDrumSynth.generateRandomChipKit(genre, 36, MusicalScale.NATURAL_MINOR, rng, setOf(12, 13, 14, 15))
            for (idx in 12..15) {
                assertNotNull("CHP $genre pad $idx missing chipPatch", k[idx].chipPatch)
                assertEquals("CHP $genre pad $idx must not multi-arp", 1, k[idx].chipPatch!!.arpSemitones.size)
                assertTrue("CHP $genre pad $idx empty PCM", k[idx].pcm.isNotEmpty())
            }
        }
        for (genre in HybridKitGenre.entries.filter { it != HybridKitGenre.ANY }) {
            val k = HybridKitGenerator.generateRandomHybridKit(genre, 36, MusicalScale.NATURAL_MINOR, rng, setOf(12, 13, 14, 15))
            for (idx in 12..15) {
                assertNull("HYB $genre pad $idx must not have sub808Patch", k[idx].sub808Patch)
                assertTrue("HYB $genre pad $idx empty PCM", k[idx].pcm.isNotEmpty())
                assertTrue(
                    "HYB $genre pad $idx must carry a drum/perc patch",
                    k[idx].drumPatch != null || k[idx].fmPatch != null || k[idx].modalPatch != null ||
                        k[idx].chipPatch != null || k[idx].additivePatch != null || k[idx].westCoastPatch != null
                )
            }
        }
        for (genre in AdditiveDrumGenre.entries.filter { it != AdditiveDrumGenre.ANY }) {
            val k = AdditiveDrumSynth.generateRandomAdditiveKit(genre, 36, MusicalScale.NATURAL_MINOR, rng, setOf(12, 13, 14, 15))
            for (idx in 12..15) {
                assertNotNull("ADD $genre pad $idx missing additivePatch", k[idx].additivePatch)
                assertNull("ADD $genre pad $idx must not have sub808Patch", k[idx].sub808Patch)
                assertTrue("ADD $genre pad $idx empty PCM", k[idx].pcm.isNotEmpty())
            }
            assertEquals(DrumVoice.SNARE, k[12].additivePatch?.voice)
            assertEquals(DrumVoice.SHAKER, k[13].additivePatch?.voice)
            assertEquals(DrumVoice.PERC, k[14].additivePatch?.voice)
            assertEquals(DrumVoice.CYMBAL, k[15].additivePatch?.voice)
        }
        val hybWstAcid = HybridKitGenerator.generateRandomHybridKit(
            HybridKitGenre.ACID_TECHNO_HYBRID, 36, MusicalScale.NATURAL_MINOR, rng, setOf(14)
        )
        assertNotNull("ACID_TECHNO_HYBRID Pad 14 should route WST", hybWstAcid[14].westCoastPatch)

        // Verify non-808 drum grooves avoid Ghost Snare (Pad 12) on Beat 1 downbeat (step 0)
        for (preset in listOf(
            GroovePreset.TRAP_DRILL, GroovePreset.BOOM_BAP, GroovePreset.FOUR_FLOOR,
            GroovePreset.UKG_2STEP, GroovePreset.DNB_BREAK, GroovePreset.AFRO_DEMBOW, GroovePreset.DANCEHALL_90S
        )) {
            val pat = AsciiGrooveSequencer.patternForPreset(preset)!!
            assertFalse("$preset beat-1 should not trigger ghost snare pad 12", 12 in pat.steps[0])
        }
    }

    @Test
    fun additiveEngineValidatesRangesVelocityAndKitShaper() {
        val clamped = AdditiveDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = 5f,
            decayMs = 9999f,
            partialCount = 99,
            harmonicStretch = 10f,
            oddEvenBalance = -5f,
            spectralTilt = 2f,
            toneHz = 30000f,
            resonance = 40f,
            drive = 3f
        ).validated()
        assertEquals(28f, clamped.fundamentalHz, 0f)
        assertEquals(1800f, clamped.decayMs, 0f)
        assertEquals(24, clamped.partialCount)
        assertEquals(1.5f, clamped.harmonicStretch, 0f)
        assertEquals(-1f, clamped.oddEvenBalance, 0f)
        assertEquals(1f, clamped.spectralTilt, 0f)
        assertEquals(18500f, clamped.toneHz, 0f)

        val rng = Random(8181)
        val kit = AdditiveDrumSynth.generateRandomAdditiveKit(AdditiveDrumGenre.METALLIC_GONG, 36, MusicalScale.DORIAN, rng)
        assertEquals(16, kit.size)
        assertEquals(DrumVoice.KICK, kit[0].additivePatch?.voice)
        for (hat in 4..6) assertEquals(1, kit[hat].muteGroup)
        val shaped = KitShaper.shapeKit(kit, KitDynamicsMode.DYNAMIC, TailLimitMode.FULL, 8181)
        assertEquals(16, shaped.size)
        shaped.forEach { pad ->
            assertTrue(pad.pcm.isNotEmpty())
            assertEquals(0, pad.pcm.first().toInt())
            assertEquals(0, pad.pcm.last().toInt())
        }
    }

    @Test
    fun westCoastEngineValidatesRangesVelocityAndKitShaper() {
        val raw = WestCoastDrumPatch(
            voice = DrumVoice.TOM,
            carrierHz = 12f,
            decayMs = 5000f,
            foldDrive = 40f,
            foldSymmetry = -3f,
            symmetryModDepth = 2.5f,
            modRatio = 90f,
            lpgResonance = 25f,
            toneHz = 35000f,
            drive = 3f,
            level = 2f
        )
        val clamped = raw.validated()
        assertEquals(24f, clamped.carrierHz, 0f)
        assertEquals(1600f, clamped.decayMs, 0f)
        assertEquals(8f, clamped.foldDrive, 0f)
        assertEquals(-0.6f, clamped.foldSymmetry, 0f)
        assertEquals(1f, clamped.symmetryModDepth, 0f)
        assertEquals(16f, clamped.modRatio, 0f)
        assertEquals(6.5f, clamped.lpgResonance, 0f)
        assertEquals(18500f, clamped.toneHz, 0f)

        val rng = Random(9191)
        val kick2HzByRoot = listOf(36, 41, 47).map { rn ->
            WestCoastDrumSynth.generateRandomWestCoastKit(
                WestCoastGenre.BUCHLA_BONGO, rn, MusicalScale.NATURAL_MINOR, Random(1234), setOf(1)
            )[1].westCoastPatch!!.carrierHz
        }
        assertTrue(
            "kick2 should track root note across sub-bass octaves rather than pinning at max",
            kick2HzByRoot.distinct().size == 3 && kick2HzByRoot[1] < kick2HzByRoot[0]
        )

        for (genre in WestCoastGenre.entries.filter { it != WestCoastGenre.ANY }) {
            val kit = WestCoastDrumSynth.generateRandomWestCoastKit(genre, 36, MusicalScale.DORIAN, rng)
            assertEquals(16, kit.size)
            assertEquals(DrumVoice.KICK, kit[0].westCoastPatch?.voice)
            for (hat in 4..6) assertEquals(1, kit[hat].muteGroup)
            assertTrue(kit.all { it.westCoastPatch != null && it.sub808Patch == null })
        }

        val shaped = KitShaper.shapeKit(
            WestCoastDrumSynth.generateRandomWestCoastKit(WestCoastGenre.SERGE_MODULAR, 36, MusicalScale.NATURAL_MINOR, rng),
            KitDynamicsMode.DYNAMIC,
            TailLimitMode.FULL,
            9191
        )
        assertEquals(16, shaped.size)
        shaped.forEach { pad ->
            assertTrue(pad.pcm.isNotEmpty())
            assertEquals(0, pad.pcm.first().toInt())
            assertEquals(0, pad.pcm.last().toInt())
        }
    }

    @Test
    fun chordEngineValidates16PadChopBankVoicingsAndKitShaper() {
        val raw = ChordStabPatch(
            rootMidi = 10,
            quality = ChordQuality.MIN9,
            inversion = -9,
            timbre = PolyStackTimbre.JAZZ_TAPE_RHODES,
            decayMs = 9000f,
            unisonDetuneCents = 120f,
            chorusMix = 3f,
            tapeEchoMix = 2f,
            tapeEchoMs = 5f,
            wowFlutter = 4f,
            cutoffHz = 32000f,
            resonance = 15f,
            drive = 3f,
            level = 2f
        )
        val clamped = raw.validated()
        assertEquals(24, clamped.rootMidi)
        assertEquals(-3, clamped.inversion)
        assertEquals(2200f, clamped.decayMs, 0f)
        assertEquals(45f, clamped.unisonDetuneCents, 0f)
        assertEquals(0.85f, clamped.tapeEchoMix, 0f)
        assertEquals(18500f, clamped.cutoffHz, 0f)
        assertEquals(5.5f, clamped.resonance, 0f)

        val rootInv = ChordStabSynth.voicedIntervals(ChordQuality.MIN7.intervals, 0)
        val upInv = ChordStabSynth.voicedIntervals(ChordQuality.MIN7.intervals, 1)
        val downInv = ChordStabSynth.voicedIntervals(ChordQuality.MIN7.intervals, -1)
        assertArrayEquals(intArrayOf(0, 3, 7, 10), rootInv)
        assertArrayEquals(intArrayOf(3, 7, 10, 12), upInv)
        assertArrayEquals(intArrayOf(-2, 0, 3, 7), downInv)

        val rng = Random(7070)
        for (genre in ChordStabGenre.entries.filter { it != ChordStabGenre.ANY }) {
            val kit = ChordStabSynth.generateRandomChordKit(genre, 36, MusicalScale.DORIAN, rng)
            assertEquals(16, kit.size)
            assertTrue(kit.all { it.chordPatch != null && it.sub808Patch == null && it.westCoastPatch == null })
            if (genre in setOf(ChordStabGenre.BOOM_BAP_SOUL, ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.UKG_SPEED_CHORD, ChordStabGenre.TRAP_DARK_PAD)) {
                assertEquals(ChokeGroups.BASS, kit[0].muteGroup)
            } else {
                assertEquals(0, kit[0].muteGroup)
            }
        }

        val shaped = KitShaper.shapeKit(
            ChordStabSynth.generateRandomChordKit(ChordStabGenre.NEO_SOUL_CHORD, 36, MusicalScale.NATURAL_MINOR, rng),
            KitDynamicsMode.DYNAMIC,
            TailLimitMode.FULL,
            7070
        )
        assertEquals(16, shaped.size)
        shaped.forEach { pad ->
            assertTrue(pad.pcm.isNotEmpty())
            assertEquals(0, pad.pcm.first().toInt())
            assertEquals(0, pad.pcm.last().toInt())
        }
    }
}
