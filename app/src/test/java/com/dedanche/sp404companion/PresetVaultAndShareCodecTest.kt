package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.AdditiveDrumGenre
import com.dedanche.sp404companion.core.audio.AdditiveDrumPatch
import com.dedanche.sp404companion.core.audio.AdditiveDrumSynth
import com.dedanche.sp404companion.core.audio.ChipDrumGenre
import com.dedanche.sp404companion.core.audio.ChipDrumSynth
import com.dedanche.sp404companion.core.audio.DrumPatch
import com.dedanche.sp404companion.core.audio.DrumVoice
import com.dedanche.sp404companion.core.audio.FmDrumGenre
import com.dedanche.sp404companion.core.audio.FmDrumSynth
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.ModalDrumGenre
import com.dedanche.sp404companion.core.audio.ModalDrumSynth
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.Sub808Genre
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.core.audio.WestCoastDrumSynth
import com.dedanche.sp404companion.core.audio.WestCoastGenre
import com.dedanche.sp404companion.core.audio.validated
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
            engineTag = "HYB",
            genreEnumName = "TRAP_DRILL_HYBRID",
            rootNote = 38, // D2
            scale = MusicalScale.HARMONIC_MINOR,
            bpm = 142,
            seedHex = "A9F3",
            pads = dummyPads
        )
        val decoded = KitShareCodec.decode(code)
        assertNotNull(decoded)
        assertEquals("HYB", decoded!!.engineTag)
        assertEquals("TRAP_DRILL_HYBRID", decoded.genreName)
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
        val chpPcm = ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.SID_C64, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0))[0].pcm
        val addPcm = AdditiveDrumSynth.generateRandomAdditiveKit(AdditiveDrumGenre.CRYSTAL_GLASS, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0))[0].pcm
        val wstPcm = WestCoastDrumSynth.generateRandomWestCoastKit(WestCoastGenre.BUCHLA_BONGO, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0))[0].pcm

        for (pcm in listOf(drumPcm, subPcm, fmPcm, mdlPcm, chpPcm, addPcm, wstPcm)) {
            assertTrue(pcm.isNotEmpty())
            assertEquals(0, pcm.first().toInt())
            assertEquals(0, pcm.last().toInt())
        }
    }

    @Test
    fun westCoastShareCodecRoundTripPreservesEngineAndSeed() {
        val dummyPads = (0 until 16).map { idx ->
            PadSlotUi(
                index = idx,
                kitPad = KitPad(idx, "WST $idx", ShortArray(16)),
                isLocked = idx in setOf(0, 8, 12)
            )
        }
        val code = KitShareCodec.encode(
            engineTag = "WST",
            genreEnumName = "SERGE_MODULAR",
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            bpm = 128,
            seedHex = "4B2F",
            pads = dummyPads
        )
        val decoded = KitShareCodec.decode(code)
        assertNotNull(decoded)
        assertEquals("WST", decoded!!.engineTag)
        assertEquals("SERGE_MODULAR", decoded.genreName)
        assertEquals(36, decoded.rootNote)
        assertEquals(128, decoded.bpm)
        assertEquals("4B2F", decoded.seedHex)
        assertEquals((1 shl 0) or (1 shl 8) or (1 shl 12), decoded.lockMask)
    }

    @Test
    fun wavEncoderProducesValid16Bit24BitAnd32BitFloatHeaders() {
        val pcm = shortArrayOf(0, 16384, -16384, 32767)
        val wav16 = Sp404UsbProtocol.pcmToWav(pcm, WavBitFormat.PCM_16BIT, 48000)
        val wav24 = Sp404UsbProtocol.pcmToWav(pcm, WavBitFormat.PCM_24BIT, 48000)
        val wav32 = Sp404UsbProtocol.pcmToWav(pcm, WavBitFormat.FLOAT_32BIT, 48000)

        assertEquals(44 + 8, wav16.size)
        assertEquals(44 + 12, wav24.size)
        assertEquals(44 + 16, wav32.size)

        val buf24 = ByteBuffer.wrap(wav24).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, buf24.getShort(20).toInt())   // PCM
        assertEquals(48000, buf24.getInt(24))
        assertEquals(24, buf24.getShort(34).toInt())  // 24-bit

        val buf32 = ByteBuffer.wrap(wav32).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(3, buf32.getShort(20).toInt())   // IEEE Float
        assertEquals(48000, buf32.getInt(24))
        assertEquals(32, buf32.getShort(34).toInt())  // 32-bit float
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
            genreEnumName = AdditiveDrumGenre.METALLIC_GONG.name,
            rootNote = 36,
            scale = MusicalScale.DORIAN,
            bpm = 110,
            seedHex = "0A04",
            pads = dummyPads
        )
        val decoded = KitShareCodec.decode(code)
        assertNotNull(decoded)
        assertEquals("ADD", decoded!!.engineTag)
        assertEquals(AdditiveDrumGenre.METALLIC_GONG.name, decoded.genreName)
        assertEquals((1 shl 0) or (1 shl 12), decoded.lockMask)
    }

    @Test
    fun chordShareCodecRoundTripPreservesEngineAndSeed() {
        val dummyPads = (0 until 16).map { idx ->
            PadSlotUi(
                index = idx,
                kitPad = KitPad(idx, "CRD $idx", ShortArray(16)),
                isLocked = idx in setOf(0, 7, 15)
            )
        }
        val code = KitShareCodec.encode(
            engineTag = "CRD",
            genreEnumName = "LOFI_JAZZ_SP",
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            bpm = 84,
            seedHex = "0C4D",
            pads = dummyPads
        )
        val decoded = KitShareCodec.decode(code)
        assertNotNull(decoded)
        assertEquals("CRD", decoded!!.engineTag)
        assertEquals("LOFI_JAZZ_SP", decoded.genreName)
        assertEquals(36, decoded.rootNote)
        assertEquals(84, decoded.bpm)
        assertEquals("0C4D", decoded.seedHex)
        assertEquals((1 shl 0) or (1 shl 7) or (1 shl 15), decoded.lockMask)
    }
}
