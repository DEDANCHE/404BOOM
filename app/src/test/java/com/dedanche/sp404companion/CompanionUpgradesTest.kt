package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.AsciiGrooveSequencer
import com.dedanche.sp404companion.core.audio.ChopMode
import com.dedanche.sp404companion.core.audio.ExportDspMastering
import com.dedanche.sp404companion.core.audio.GroovePreset
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.PadBlendConfig
import com.dedanche.sp404companion.core.audio.PadBlender
import com.dedanche.sp404companion.core.audio.SampleSlicer
import com.dedanche.sp404companion.core.audio.SynthAudioCommon
import com.dedanche.sp404companion.core.audio.WavFileDecoder
import com.dedanche.sp404companion.core.storage.PresetVaultFilter
import com.dedanche.sp404companion.core.storage.SavedUserKit
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

class CompanionUpgradesTest {
    @Test fun blendCanBeCancelledDuringRendering() {
        val source = com.dedanche.sp404companion.core.audio.KitPad(0, "source", ShortArray(8192) { 500 })
        var checks = 0
        org.junit.Assert.assertThrows(java.util.concurrent.CancellationException::class.java) {
            PadBlender.blendPads(source, source) {
                if (++checks == 3) throw java.util.concurrent.CancellationException()
            }
        }
    }


    @Test
    fun sp404PadBlockAndRfwvSmpRoundTripCleanly() {
        val rawReply = ByteArray(Sp404UsbProtocol.PAD_BLOCK_WRITE_LEN)
        rawReply[0] = Sp404UsbProtocol.REPLY_PAD_BLOCK
        rawReply[1] = 0x13 // padId = 0x0013 (Bank B, Pad 4)
        rawReply[2] = 0x00
        val patchedLongFrame = Sp404UsbProtocol.patchPadBlockForImport(
            rawBlock1E = rawReply,
            fileSize = 65536,
            padName = "404BOOM_SUB",
            muteGroup = 10,
            busFxAssign = 1
        )
        // Extract payload from longControl (16-byte header)
        val payload = patchedLongFrame.copyOfRange(16, patchedLongFrame.size)
        val parsedMeta = Sp404UsbProtocol.parsePadBlockMetadata(payload)
        assertNotNull(parsedMeta)
        assertEquals(0x13, parsedMeta!!.padId)
        assertEquals("404BOOM_SUB", parsedMeta.name)
        assertEquals(65536, parsedMeta.fileSize)
        assertEquals(10, parsedMeta.muteGroup)
        assertEquals(1, parsedMeta.busFxAssign)

        val pcm = ShortArray(1024) { i -> (sin(i * 0.09) * 18000.0).roundToInt().toShort() }
        val pcmBE = Sp404UsbProtocol.pcmToBigEndianBytes(pcm)
        val header = Sp404UsbProtocol.buildRfwvHeader(pcmBE.size, channels = 1, sampleRate = 48000)
        val smpBytes = header + pcmBE
        val parsedSmp = Sp404UsbProtocol.parseRfwvSmp(smpBytes)
        assertNotNull(parsedSmp)
        assertEquals(48000, parsedSmp!!.sampleRate)
        assertEquals(1, parsedSmp.channels)
        assertArrayEquals(pcm, parsedSmp.pcm)
    }

    @Test
    fun wavDecoderDecodes24BitAnd32BitFloatWavsAndSlicerDetectsTransients() {
        val totalSamples = 48000 // 1.0 sec @ 48 kHz
        val floatPcm = FloatArray(totalSamples)
        val hitPositions = listOf(1200, 12000, 24000, 36000)
        for (hit in hitPositions) {
            for (k in 0 until 2400) {
                if (hit + k < totalSamples) {
                    val env = exp(-k / 400.0)
                    floatPcm[hit + k] += (sin(2.0 * PI * 220.0 * k / 48000.0) * env * 0.8).toFloat()
                }
            }
        }
        val wav32 = Sp404UsbProtocol.floatPcmToWav(floatPcm, WavBitFormat.FLOAT_32BIT, 48000, channels = 1)
        val decoded32 = WavFileDecoder.decodeOrNull(wav32)
        assertNotNull(decoded32)
        assertEquals(48000, decoded32!!.sampleRate)
        assertEquals(1, decoded32.channels)
        assertEquals(totalSamples, decoded32.totalFrames)

        val wav24 = Sp404UsbProtocol.floatPcmToWav(floatPcm, WavBitFormat.PCM_24BIT, 48000, channels = 1)
        val decoded24 = WavFileDecoder.decodeOrNull(wav24)
        assertNotNull(decoded24)
        assertEquals(totalSamples, decoded24!!.totalFrames)

        val autoSlices = SampleSlicer.sliceIntoPads(
            decoded = decoded32,
            baseName = "BREAK",
            mode = ChopMode.TRANSIENT_AUTO,
            sensitivity = 0.55f,
            colorMode = MasterColorMode.CLEAN,
            chokeGroup = 1
        )
        assertTrue("Expected at least 3 transient slices, got ${autoSlices.size}", autoSlices.size >= 3)
        assertTrue(autoSlices.all { it.pcm.isNotEmpty() && it.muteGroup == 1 })

        val equal16 = SampleSlicer.sliceIntoPads(
            decoded = decoded32,
            baseName = "GRID",
            mode = ChopMode.EQUAL_16,
            chokeGroup = 2
        )
        assertEquals(16, equal16.size)
        assertTrue(equal16.all { it.muteGroup == 2 && it.pcm.isNotEmpty() })
    }

    @Test
    fun padBlenderSeparatesTransientAndSubWithStereoSupport() {
        val len = 4800
        val clickPcm = ShortArray(len) { i ->
            val env = exp(-i / 180.0)
            (sin(2.0 * PI * 3200.0 * i / 48000.0) * env * 20000.0).roundToInt().toShort()
        }
        val subPcm = ShortArray(len) { i ->
            val env = exp(-i / 2000.0)
            (sin(2.0 * PI * 55.0 * i / 48000.0) * env * 22000.0).roundToInt().toShort()
        }
        val clickPad = KitPad(0, "TOP_CLK", clickPcm)
        val subPad = KitPad(1, "SUB_55HZ", subPcm, stereoPcm = ShortArray(len * 2) { idx -> subPcm[idx / 2] }, muteGroup = 2)

        val blended = PadBlender.blendPads(
            transientSource = clickPad,
            bodySource = subPad,
            config = PadBlendConfig(crossoverHz = 240f, transientGain = 1.1f, bodyGain = 1.0f),
            padIndex = 5
        )
        assertEquals(5, blended.padIndex)
        assertEquals(2, blended.muteGroup)
        assertNotNull(blended.stereoPcm)
        assertEquals(len, blended.pcm.size)
        assertTrue(blended.pcm.maxOf { abs(it.toInt()) } > 2000)
    }

    @Test
    fun presetVaultFilterSearchesTagsAndFavoritesAndGrooveSummaryFormatsCleanly() {
        val tagsA = PresetVaultFilter.buildDefaultTags("808", "Trap/Drill", 140, MusicalScale.PHRYGIAN, listOf("DARK", "BASS"))
        assertTrue("808" in tagsA)
        assertTrue("140BPM" in tagsA)
        assertTrue("DARK" in tagsA)

        val kitA = SavedUserKit(
            id = "kit_1", name = "Dark 808s", engineTag = "808", genreShort = "Trap/Drill",
            seedHex = "A101", rootNote = 36, scale = MusicalScale.PHRYGIAN, suggestedBpm = 140,
            shareCode = "", createdAtMs = 100L, padNames = List(16) { "P" },
            padMuteGroups = List(16) { 0 }, padLocked = List(16) { false },
            isFavorite = false, tags = tagsA
        )
        val kitB = kitA.copy(
            id = "kit_2", name = "Amapiano Log", engineTag = "AFR", genreShort = "Amapiano",
            suggestedBpm = 114, isFavorite = true, createdAtMs = 50L,
            tags = PresetVaultFilter.buildDefaultTags("AFR", "Amapiano", 114, MusicalScale.DORIAN)
        )

        val favOnly = PresetVaultFilter.filterKits(listOf(kitA, kitB), query = "", favoritesOnly = true)
        assertEquals(listOf("kit_2"), favOnly.map { it.id })

        val darkTagMatch = PresetVaultFilter.filterKits(listOf(kitA, kitB), query = "#dark", favoritesOnly = false)
        assertEquals(listOf("kit_1"), darkTagMatch.map { it.id })

        val summary = AsciiGrooveSequencer.buildGrooveSummaryText(AsciiGrooveSequencer.patternForPreset(GroovePreset.TRAP_DRILL)!!, 140)
        assertTrue(summary.contains("140 BPM"))
        assertTrue(summary.contains("GROOVE_PATTERN.mid"))
    }

    @Test
    fun exportDspMasteringLimitsTruePeakToMinus1DbtpAndDithersCleanly() {
        // Hot stereo burst peaking at 1.45 linear (+3.2 dBFS)
        val stereoHot = FloatArray(4800 * 2) { i ->
            val f = i / 2
            val env = exp(-f / 600.0)
            val s = (sin(2.0 * PI * 440.0 * f / 48000.0) * env * 1.45).toFloat()
            if ((i and 1) == 0) s else -s * 0.7f
        }
        val limited = ExportDspMastering.limitTruePeakFloat(stereoHot, channels = 2, sampleRate = 48000, ceilingDb = -1.0)
        val ceilingLin = 0.8913f
        val maxAfter = limited.maxOf { abs(it) }
        assertTrue("Expected true-peak ceiling <= $ceilingLin, got $maxAfter", maxAfter <= ceilingLin + 0.002f)

        // Silence-gated TPDF dither preserves zero tails and adds zero overflow on quiet signal
        val quietTail = FloatArray(2400) { i ->
            if (i < 1600) (sin(2.0 * PI * 1000.0 * i / 48000.0) * 0.0005).toFloat() else 0f
        }
        val dithered16 = ExportDspMastering.ditherFloatTo16Bit(quietTail, channels = 1, noiseShape = true)
        assertEquals(0, dithered16.last().toInt())
        assertTrue(dithered16.take(1600).any { it.toInt() != 0 })

        // LR4 mono-sub keeps steady-state 55 Hz bass tightly centered relative to wide 4 kHz upper harmonics
        val subMono = FloatArray(4800) { i -> (sin(2.0 * PI * 55.0 * i / 48000.0) * 0.6).toFloat() }
        val highMono = FloatArray(4800) { i -> (sin(2.0 * PI * 4000.0 * i / 48000.0) * 0.6).toFloat() }
        val stereoSub = SynthAudioCommon.renderStereoFromMonoFloat(KitPad(4, "SUB", ShortArray(4800)), subMono)
        val stereoHigh = SynthAudioCommon.renderStereoFromMonoFloat(KitPad(4, "HI", ShortArray(4800)), highMono)
        var subDiff = 0f
        var highDiff = 0f
        for (f in 2400 until 4600) {
            subDiff = maxOf(subDiff, abs(stereoSub[f * 2] - stereoSub[f * 2 + 1]))
            highDiff = maxOf(highDiff, abs(stereoHigh[f * 2] - stereoHigh[f * 2 + 1]))
        }
        assertTrue("Expected <=120 Hz LR4 mono sub coherence, subDiff=$subDiff, highDiff=$highDiff", subDiff < 0.045f && highDiff > subDiff * 5f)
    }
}
