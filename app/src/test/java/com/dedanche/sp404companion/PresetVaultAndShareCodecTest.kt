package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.AdditiveDrumGenre
import com.dedanche.sp404companion.core.audio.AdditiveDrumPatch
import com.dedanche.sp404companion.core.audio.AdditiveDrumSynth
import com.dedanche.sp404companion.core.audio.ChipDrumGenre
import com.dedanche.sp404companion.core.audio.ChipDrumSynth
import com.dedanche.sp404companion.core.audio.DrumPatch
import com.dedanche.sp404companion.core.audio.DrumSynth
import com.dedanche.sp404companion.core.audio.DrumVoice
import com.dedanche.sp404companion.core.audio.FmDrumGenre
import com.dedanche.sp404companion.core.audio.FmDrumSynth
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.ModalDrumGenre
import com.dedanche.sp404companion.core.audio.ModalDrumSynth
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.Sub808Genre
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.core.audio.validated
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

class PresetVaultAndShareCodecTest {

    @Test
    fun shareCodecRoundTripPreservesMetadataAndLockMask() {
        val dummyPads = (0 until 16).map { idx ->
            PadSlotUi(
                index = idx,
                kitPad = KitPad(idx, "PAD $idx", ShortArray(16)),
                isLocked = idx in setOf(0, 3, 15)
            )
        }
        val code = KitShareCodec.encode(
            engineTag = "FM",
            genreEnumName = "DIGITONE_CLUB",
            rootNote = 38, // D2
            scale = MusicalScale.HARMONIC_MINOR,
            bpm = 142,
            seedHex = "A9F3",
            pads = dummyPads
        )
        val decoded = KitShareCodec.decode(code)
        assertNotNull(decoded)
        assertEquals("FM", decoded!!.engineTag)
        assertEquals("DIGITONE_CLUB", decoded.genreName)
        assertEquals(38, decoded.rootNote)
        assertEquals(MusicalScale.HARMONIC_MINOR, decoded.scale)
        assertEquals(142, decoded.bpm)
        assertEquals("A9F3", decoded.seedHex)
        assertEquals((1 shl 0) or (1 shl 3) or (1 shl 15), decoded.lockMask)
    }

    @Test
    fun shareCodecRejectsMalformedStrings() {
        assertNull(KitShareCodec.decode(""))
        assertNull(KitShareCodec.decode("INVALID|VA|TRAP|C2|MAJOR|120|0404|0000"))
        assertNull(KitShareCodec.decode("SP404K1|UNKNOWN|TRAP|C2|MAJOR|120|0404|0000"))
    }

    @Test
    fun allSixEnginesRenderBoundedNonEmptyPcm() {
        val rng = Random(404)
        val drumPcm = com.dedanche.sp404companion.core.audio.DrumSynth.render(
            DrumPatch.default(DrumVoice.KICK).validated()
        )
        val subPcm = Sub808Synth.render(Sub808Synth.randomPatch(Sub808Genre.DETROIT_REESE, 36, rng).validated())
        val fmPcm = FmDrumSynth.generateRandomFmKit(FmDrumGenre.DIGITONE_CLUB, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0))[0].pcm
        val mdlPcm = ModalDrumSynth.generateRandomModalKit(ModalDrumGenre.TABLA_INDIAN, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0))[0].pcm
        val chpPcm = ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.SID_6581_PAL, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0))[0].pcm
        val addPcm = AdditiveDrumSynth.generateRandomAdditiveKit(AdditiveDrumGenre.CRYSTAL_GLASS, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0))[0].pcm

        for (pcm in listOf(drumPcm, subPcm, fmPcm, mdlPcm, chpPcm, addPcm)) {
            assertTrue(pcm.isNotEmpty())
            assertEquals(0, pcm.first().toInt())
            assertEquals(0, pcm.last().toInt())
        }
    }

    @Test
    fun wavEncoderProducesValid16Bit24BitAnd32BitFloatHeaders() {
        val pcm = shortArrayOf(0, 16384, -16384, 32767)
        val wav16 = Sp404UsbProtocol.pcmToWav(pcm, WavBitFormat.PCM_16BIT, 48000)
        val wav24 = Sp404UsbProtocol.pcmToWav(pcm, WavBitFormat.PCM_24BIT, 48000)
        val wav32 = Sp404UsbProtocol.pcmToWav(pcm, WavBitFormat.FLOAT_32BIT, 48000)

        assertEquals(44 + 8, wav16.size)
        assertEquals(44 + 12, wav24.size)
        assertEquals(58 + 16, wav32.size)

        val buf24 = ByteBuffer.wrap(wav24).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, buf24.getShort(20).toInt())   // PCM
        assertEquals(48000, buf24.getInt(24))
        assertEquals(24, buf24.getShort(34).toInt())  // 24-bit

        val buf32 = ByteBuffer.wrap(wav32).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(18, buf32.getInt(16))            // fmt chunk size 18 (cbSize=0)
        assertEquals(3, buf32.getShort(20).toInt())   // IEEE Float
        assertEquals(48000, buf32.getInt(24))
        assertEquals(32, buf32.getShort(34).toInt())  // 32-bit float
        assertEquals(0, buf32.getShort(36).toInt())   // cbSize = 0
        assertEquals("fact", String(wav32, 38, 4, Charsets.US_ASCII))
        assertEquals(4, buf32.getInt(42))             // fact chunk size
        assertEquals(pcm.size, buf32.getInt(46))      // dwSampleLength (frame count)
        assertEquals("data", String(wav32, 50, 4, Charsets.US_ASCII))
        assertEquals(16, buf32.getInt(54))            // data chunk size
    }

    @Test
    fun realFloat32And24BitExportPreserveSub16BitPrecision() {
        val patch = DrumPatch(
            voice = DrumVoice.KICK,
            pitchHz = 52f,
            decayMs = 260f,
            sweep = 0.6f,
            pitchDecayMs = 55f,
            drive = 0.25f
        )
        val pad = KitShaper.shapeKit(
            pads = listOf(KitPad(0, "KICK", DrumSynth.render(patch), drumPatch = patch)),
            dynamics = com.dedanche.sp404companion.core.audio.KitDynamicsMode.HARD_127,
            tailLimit = com.dedanche.sp404companion.core.audio.TailLimitMode.FULL,
            seed = 404,
            masterColor = MasterColorMode.CLEAN
        ).first()

        val cfg = KitShapingConfig(seed = 404, masterColor = MasterColorMode.CLEAN)
        val (monoFloat, monoCh) = KitShaper.resolvePadFloatForExport(pad, listOf(pad), cfg, exportStereo = false)
        assertEquals(1, monoCh)
        assertTrue(monoFloat.isNotEmpty())

        val wav32 = Sp404UsbProtocol.floatPcmToWav(monoFloat, WavBitFormat.FLOAT_32BIT, 48000, monoCh)
        assertEquals(58 + monoFloat.size * 4, wav32.size)
        val buf32 = ByteBuffer.wrap(wav32).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("fact", String(wav32, 38, 4, Charsets.US_ASCII))
        assertEquals(monoFloat.size, buf32.getInt(46))

        var off16BitGridCount = 0
        var finiteNonZeroCount = 0
        for (i in monoFloat.indices) {
            val s = buf32.getFloat(58 + i * 4)
            assertTrue(s.isFinite())
            if (kotlin.math.abs(s) > 1e-4f) {
                finiteNonZeroCount++
                val scaled16 = s * 32768.0f
                if (kotlin.math.abs(scaled16 - kotlin.math.round(scaled16)) > 1e-3f) {
                    off16BitGridCount++
                }
            }
        }
        assertTrue("Expected nonzero float samples", finiteNonZeroCount > 100)
        assertTrue(
            "Expected sub-16-bit float precision off 1/32768 grid, got $off16BitGridCount/$finiteNonZeroCount",
            off16BitGridCount > finiteNonZeroCount / 2
        )

        val wav24 = Sp404UsbProtocol.floatPcmToWav(monoFloat, WavBitFormat.PCM_24BIT, 48000, monoCh)
        val wav24Pad = (monoFloat.size * 3) and 1
        assertEquals(44 + monoFloat.size * 3 + wav24Pad, wav24.size)
        var nonZeroLsbCount = 0
        for (i in monoFloat.indices) {
            if (wav24[44 + i * 3] != 0.toByte()) nonZeroLsbCount++
        }
        assertTrue("Expected non-zero 24-bit LSBs from real float pipeline", nonZeroLsbCount > 100)

        val (stereoFloat, stereoCh) = KitShaper.resolvePadFloatForExport(pad, listOf(pad), cfg, exportStereo = true)
        assertEquals(2, stereoCh)
        assertEquals(monoFloat.size * 2, stereoFloat.size)
        val wavStereo32 = Sp404UsbProtocol.floatPcmToWav(stereoFloat, WavBitFormat.FLOAT_32BIT, 48000, stereoCh)
        val bufStereo32 = ByteBuffer.wrap(wavStereo32).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(2, bufStereo32.getShort(22).toInt())
        assertEquals(monoFloat.size, bufStereo32.getInt(46))
        assertEquals(stereoFloat.size * 4, bufStereo32.getInt(54))
    }

    @Test
    fun stereoPadAndWavEncoderProduceValidStereoHeader() {
        val mono = ShortArray(2400) { i -> (kotlin.math.sin(i * 0.08) * 18000.0).toInt().toShort() }
        val pad = com.dedanche.sp404companion.core.audio.KitPad(
            padIndex = 6,
            name = "Hat",
            pcm = mono
        )
        val (resolved, ch) = pad.resolvedPcm(stereo = true)
        assertEquals(2, ch)
        assertEquals(mono.size * 2, resolved.size)

        val wavStereo = Sp404UsbProtocol.pcmToWav(resolved, WavBitFormat.PCM_16BIT, 48000, channels = ch)
        val buf = ByteBuffer.wrap(wavStereo).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(2, buf.getShort(22).toInt())
        assertEquals(48000 * 4, buf.getInt(28))
        assertEquals(4, buf.getShort(32).toInt())
    }

    @Test
    fun advancedSynthUpgradesRenderCleanly() {
        val fmRing = FmDrumSynth.render(
            com.dedanche.sp404companion.core.audio.FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = 220f,
                decayMs = 180f,
                algorithm = com.dedanche.sp404companion.core.audio.FmAlgorithm.RING_MOD_12_3,
                modAttackMs = 12f
            ).validated()
        )
        val mdlBow = ModalDrumSynth.render(
            com.dedanche.sp404companion.core.audio.ModalDrumPatch(
                voice = DrumVoice.CYMBAL,
                fundamentalHz = 340f,
                decayMs = 320f,
                exciter = com.dedanche.sp404companion.core.audio.ModalExciter.BOW_FRICTION
            ).validated()
        )
        val addBell = AdditiveDrumSynth.render(
            AdditiveDrumPatch(
                voice = DrumVoice.COWBELL,
                fundamentalHz = 420f,
                decayMs = 260f,
                harmonicStretch = 0.25f,
                combRate = 2.0f,
                combDepth = 0.45f
            ).validated()
        )
        for (pcm in listOf(fmRing, mdlBow, addBell)) {
            assertTrue(pcm.isNotEmpty())
            assertEquals(0, pcm.first().toInt())
            assertEquals(0, pcm.last().toInt())
        }
    }

    @Test
    fun allGeneratedKitEnginesSupportExactSnapshots() {
        for (engineTag in listOf("VA", "808", "FM", "HYB", "CHP", "ADD", "LAT", "PRC", "AFR", "ASI", "MLT", "OLD")) {
            assertTrue("Snapshot support missing for $engineTag", KitShareCodec.supportsSnapshot(engineTag))
        }
        assertFalse(KitShareCodec.supportsSnapshot("MDL"))
    }

    @Test
    fun shareCodecSupportsAdditiveEngineTag() {
        val dummyPads = (0 until 16).map { idx ->
            PadSlotUi(
                index = idx,
                kitPad = KitPad(idx, "ADD $idx", ShortArray(16)),
                isLocked = idx == 0 || idx == 12
            )
        }
        val code = KitShareCodec.encode(
            engineTag = "ADD",
            genreEnumName = AdditiveDrumGenre.GAMELAN_BRONZE.name,
            rootNote = 36,
            scale = MusicalScale.DORIAN,
            bpm = 110,
            seedHex = "0A04",
            pads = dummyPads
        )
        val decoded = KitShareCodec.decode(code)
        assertNotNull(decoded)
        assertEquals("ADD", decoded!!.engineTag)
        assertEquals(AdditiveDrumGenre.GAMELAN_BRONZE.name, decoded.genreName)
        assertEquals((1 shl 0) or (1 shl 12), decoded.lockMask)
    }

    @Test
    fun africanShareCodecRoundTripPreservesEngineAndSeed() {
        val dummyPads = (0 until 16).map { idx ->
            PadSlotUi(
                index = idx,
                kitPad = KitPad(idx, "AFR $idx", ShortArray(16)),
                isLocked = idx in setOf(0, 7, 15)
            )
        }
        val code = KitShareCodec.encode(
            engineTag = "AFR",
            genreEnumName = "AFROBEAT_LAGOS",
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            bpm = 114,
            seedHex = "0C4D",
            pads = dummyPads
        )
        val decoded = KitShareCodec.decode(code)
        assertNotNull(decoded)
        assertEquals("AFR", decoded!!.engineTag)
        assertEquals("AFROBEAT_LAGOS", decoded.genreName)
        assertEquals(36, decoded.rootNote)
        assertEquals(114, decoded.bpm)
        assertEquals("0C4D", decoded.seedHex)
        assertEquals((1 shl 0) or (1 shl 7) or (1 shl 15), decoded.lockMask)
    }

    @Test
    fun shareCodecSanitizesPipesAndSupportsLatPrcAndWideRootNotes() {
        val pads = (0 until 16).map { idx ->
            PadSlotUi(index = idx, kitPad = KitPad(idx, "P$idx", ShortArray(8)), isLocked = idx == 2)
        }
        val code = KitShareCodec.encode(
            engineTag = "LA|T",
            genreEnumName = "BAILE|FUNK",
            rootNote = 50, // D3 (octave 3)
            scale = MusicalScale.DORIAN,
            bpm = 130,
            seedHex = "BE|EF",
            pads = pads
        )
        val decoded = KitShareCodec.decode(code)
        assertNotNull(decoded)
        assertEquals("LAT", decoded!!.engineTag)
        assertEquals("BAILEFUNK", decoded.genreName)
        assertEquals(50, decoded.rootNote)
        assertEquals("BEEF", decoded.seedHex)
        assertEquals(1 shl 2, decoded.lockMask)
        assertNotNull(KitShareCodec.decode("SP404K1|PRC|TAIKO_CINEMA|C2|NATURAL_MINOR|120|0102|0000"))
    }

    @Test
    fun exportWavNamingSchemeFormatsEngineVoicePadAndSequence() {
        val fmPad = KitPad(
            padIndex = 0,
            name = "FM Metallic Snare #2",
            pcm = shortArrayOf(0, 100, 0),
            fmPatch = com.dedanche.sp404companion.core.audio.FmDrumPatch(
                com.dedanche.sp404companion.core.audio.DrumVoice.SNARE, 200f, 120f
            )
        )
        val name1 = com.dedanche.sp404companion.core.usb.Sp404UsbBankExporter.formatExportWavName(
            engineTag = "BD",
            pad = fmPad,
            padIndex = 0,
            sequenceNumber = 1L
        )
        assertEquals("SN_FM_metallic_snare_sharp2_P01_00000001.wav", name1)

        val latPad = KitPad(
            padIndex = 15,
            name = "Conga Slap",
            pcm = shortArrayOf(0, 100, 0),
            percPatch = com.dedanche.sp404companion.core.audio.HandPercPatch()
        )
        val name2 = com.dedanche.sp404companion.core.usb.Sp404UsbBankExporter.formatExportWavName(
            engineTag = "PADS",
            pad = latPad,
            padIndex = 15,
            sequenceNumber = 42L
        )
        assertEquals("PRC_LAT_conga_slap_P16_00000042.wav", name2)

        val kick = KitPad(
            padIndex = 1, name = "MDL Dusty Sub", pcm = shortArrayOf(0, 100, 0),
            modalPatch = com.dedanche.sp404companion.core.audio.ModalDrumPatch(
                com.dedanche.sp404companion.core.audio.DrumVoice.KICK, 55f, 230f
            )
        )
        val sdName = com.dedanche.sp404companion.core.audio.PadWavNames.sdFileName(kick, 1)
        assertEquals("BD_MDL_dusty_sub_P02.wav", sdName)
        assertTrue(com.dedanche.sp404companion.core.audio.PadWavNames.isStagedSdName(sdName))
    }
}
