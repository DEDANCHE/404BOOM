package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.mergeRolledPads
import com.dedanche.sp404companion.ui.viewmodel.toKitSaveRequest
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FollowUpRegressionTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun savesGrooveAndKeepsSynthPatchInSessionAndVaultZip() {
        val patch = Sub808Patch(rootNote = 43, glideFromNote = 36, waveShapeMix = .42f)
        val pads = List(16) { i -> PadSlotUi(i, KitPad(i, "pad", shortArrayOf(42), sub808Patch = patch)) }
        val stateDir = temp.newFolder("state")
        val steps = List(16) { if (it % 4 == 0) listOf(0, 2) else emptyList() }
        LocalKitStorage(stateDir).save(GeneratorUiState(
            sub808Pads = pads, customGrooveSteps = steps, groovePreset = GroovePreset.DANCEHALL_90S,
            grooveBpmOverride = 144, grooveSwingOverride = 60, resolved808Genre = Sub808Genre.DONK_BOUNCE
        ).toKitSaveRequest())
        val loaded = requireNotNull(LocalKitStorage(stateDir).load())
        assertEquals(steps, loaded.customGrooveSteps)
        assertEquals(GroovePreset.DANCEHALL_90S, loaded.groovePreset)
        assertEquals(144, loaded.grooveBpmOverride)
        assertEquals(60, loaded.grooveSwingOverride)
        assertEquals(Sub808Genre.DONK_BOUNCE, loaded.resolved808Genre)
        assertEquals(patch, loaded.sub808Pads.first().kitPad.sub808Patch)

        val vault = PresetVaultStorage(temp.newFolder("vault"))
        val kit = requireNotNull(vault.saveKit("test", "808", "TEST", seedHex = "ABCD", rootNote = 43,
            scale = MusicalScale.NATURAL_MINOR, suggestedBpm = 144, shareCode = "", pads = pads))
        val backup = ByteArrayOutputStream()
        assertEquals(1, vault.exportVaultToZip(backup))
        val restored = PresetVaultStorage(temp.newFolder("restored"))
        assertEquals(1, restored.importVaultFromZip(backup.toByteArray().inputStream()))
        assertEquals(patch, restored.loadKitPads(kit)?.first()?.kitPad?.sub808Patch)
    }

    @Test fun damagedVaultIndexIsNeverOverwrittenAndRestoredExportUsesStoredPcm() {
        val dir = temp.newFolder("damaged-index")
        val storage = PresetVaultStorage(dir)
        val patch = Sub808Patch(rootNote = 43)
        val pcm = shortArrayOf(1000, -1000, 2000, -2000)
        val slots = List(16) { i -> PadSlotUi(i, KitPad(i, "pad", pcm, sub808Patch = patch)) }
        fun save(vault: PresetVaultStorage) = vault.saveKit("test", "808", "TEST", seedHex = "ABCD",
            rootNote = 43, scale = MusicalScale.NATURAL_MINOR, suggestedBpm = 123, shareCode = "", pads = slots)
        val kit = requireNotNull(save(storage))
        val restored = requireNotNull(storage.loadKitPads(kit)).map { it.kitPad }
        val (exported, channels) = KitShaper.resolvePadFloatForExport(restored[0], restored,
            KitShapingConfig(KitDynamicsMode.WARM, TailLimitMode.entries.first { it.maxSeconds != null }), false, sampleRate = OfflineRenderRate.STANDARD)
        assertEquals(1, channels)
        assertArrayEquals(FloatArray(pcm.size) { pcm[it] / 32768f }, exported, 0f)
        val index = java.io.File(dir, "vault_index.json")
        index.writeText("[")
        assertNull(save(storage))
        assertTrue(storage.deleteKit(kit.id).isFailure)
        assertEquals("[", index.readText())
        assertTrue(java.io.File(dir, "${kit.id}/pad_00.pcm").isFile)
        assertNull(save(PresetVaultStorage(dir)))
    }

    @Test fun validatesExtensibleGuidAndBoundsExportBasename() {
        val wave = ByteBuffer.allocate(72).order(ByteOrder.LITTLE_ENDIAN)
        wave.put("RIFF".toByteArray()).putInt(64).put("WAVEfmt ".toByteArray()).putInt(40)
        wave.putShort(0xfffe.toShort()).putShort(1).putInt(48000).putInt(96000).putShort(2).putShort(16)
        wave.putShort(22).putShort(16).putInt(4)
        wave.putInt(1).putShort(0).putShort(0x0010)
        wave.put(byteArrayOf(0x80.toByte(), 0, 0, 0xaa.toByte(), 0, 0x38, 0x9b.toByte(), 0x71))
        wave.put("data".toByteArray()).putInt(4).putShort(1000).putShort(-1000)
        assertArrayEquals(shortArrayOf(1000, -1000), WavFileDecoder.decodeOrNull(wave.array())?.pcmData)
        wave.put(59, 0x72)
        assertNull(WavFileDecoder.decodeOrNull(wave.array()))
        val name = com.dedanche.sp404companion.core.usb.Sp404UsbBankExporter.formatExportWavName(
            "V".repeat(100), KitPad(0, "x".repeat(300), shortArrayOf(1)), 0, 1
        )
        assertTrue(name.toByteArray().size <= 255)
        assertTrue(name.endsWith("_P01_00000001.wav"))
    }

    @Test fun metadataAckRequiresAnExplicitStatusAndMatchesPadWhenProvided() {
        val reply = Sp404UsbProtocol.REPLY_PAD_BLOCK
        fun status(vararg bytes: Byte) = Sp404UsbProtocol.padMetadataWriteStatusOrNull(bytes, 3, 0)
        assertNull(status(reply))
        assertNull(status(reply, 3, 0))
        assertNull(status(reply, 4, 0, 0))
        assertEquals(0, status(reply, 3, 0, 0))
        assertEquals(2, status(reply, 2))
    }

    @Test fun preservesLiveLockChangesAndSupportsLegacyShareCode() {
        val locked = PadSlotUi(0, KitPad(0, "old", shortArrayOf(100)), isLocked = true)
        val justUnlocked = PadSlotUi(1, KitPad(1, "old", shortArrayOf(200)))
        val new = List(2) { KitPad(it, "new", shortArrayOf(300)) }
        assertEquals(listOf(locked, justUnlocked), mergeRolledPads(listOf(locked, justUnlocked), new, setOf(0), false))

        val seed = 0xABCD
        val genre = FmDrumSynth.resolveGenre(FmDrumGenre.ANY, Random(seed xor 0x404B00))
        val config = KitShapingConfig(KitDynamicsMode.WARM, TailLimitMode.FULL, seed, MasterColorMode.CLEAN)
        val code = KitShareCodec.encode("FM", genre.name, 36, MusicalScale.NATURAL_MINOR, 144, "ABCD", emptyList(), config)
        val decoded = requireNotNull(KitShareCodec.decode(code))
        assertEquals(config, decoded.shaping)
        val generated = FmDrumSynth.generateRandomFmKit(genre, 36, MusicalScale.NATURAL_MINOR, Random(seed), emptySet())
        val imported = FmDrumSynth.generateRandomFmKit(FmDrumGenre.valueOf(decoded.genreName), decoded.rootNote,
            decoded.scale, Random(decoded.seedHex.toInt(16)), emptySet())
        assertEquals(generated, imported)
        assertNotNull(KitShareCodec.decode("SP404K1|VA|TRAP_DRILL|C2|NATURAL_MINOR|120|ABCD|0000"))
    }

    @Test fun acceptsEmptyRiffChunksAndRejectsTruncatedData() {
        val wav = Sp404UsbProtocol.pcmToStandardWav(shortArrayOf(1, 2, 3, 4))
        val buffer = ByteBuffer.allocate(wav.size + 8).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put(wav, 0, 36).put("JUNK".toByteArray()).putInt(0).put(wav, 36, wav.size - 36)
        buffer.putInt(4, buffer.capacity() - 8)
        assertArrayEquals(shortArrayOf(1, 2, 3, 4), WavFileDecoder.decodeOrNull(buffer.array())?.pcmData)
        assertNull(WavFileDecoder.decodeOrNull(wav.copyOf(wav.size - 2)))
    }

    @Test fun openingTransientAndStereoImageSurviveChopAndShape() {
        val frames = 48000
        val hits = FloatArray(frames) { if (it < 480 || it in 24000..24239) .48f else 0f }
        assertEquals(0, SampleSlicer.detectTransientFrames(hits).first())
        val stereo = ShortArray(frames * 2) {
            (sin(2 * PI * 440 * (it / 2) / 48000) * (if (it % 2 == 0) 8000 else 2000)).roundToInt().toShort()
        }
        val input = DecodedAudio(stereo, 2, 48000, frames, 1000, floatArrayOf())
        val sliced = SampleSlicer.sliceIntoPads(input, "left", ChopMode.SINGLE_PAD).single()
        fun channelBalance(pcm: ShortArray): Double {
            val left = (0 until pcm.size / 2).sumOf { pcm[2 * it].toDouble().pow(2) }
            val right = (0 until pcm.size / 2).sumOf { pcm[2 * it + 1].toDouble().pow(2) }
            return 10 * log10(left / right)
        }
        assertEquals(12.04, channelBalance(requireNotNull(sliced.stereoPcm)), .25)
        val shaped = KitShaper.shapeKit(listOf(sliced), KitDynamicsMode.HARD_127, TailLimitMode.FULL, 404).single()
        assertEquals(12.04, channelBalance(requireNotNull(shaped.stereoPcm)), .25)
    }

    @Test fun blendGainStaysContinuousAndUpwardPitchFiltersAlias() {
        val source = ShortArray(48000) { (15000 * sin(2 * PI * 440 * it / 48000)).roundToInt().toShort() }
        val pad = KitPad(0, "tone", source)
        fun rms(gain: Float): Double {
            val config = PadBlendConfig(transientGain = gain, bodyGain = 0f, crossoverHz = 0f)
            val blend = PadBlender.blendPads(pad, pad, config)
            return sqrt(blend.pcm.map { it.toDouble().pow(2) }.average())
        }
        assertTrue(rms(2.08f) >= rms(2.05f))
        val high = ShortArray(48000) { (10000 * sin(2 * PI * 18000 * it / 48000)).roundToInt().toShort() }
        val shifted = AudioDecoder.pitchShiftPcm(high, 1, 12f)
        assertTrue(shifted.drop(100).dropLast(100).maxOf { abs(it.toInt()) } < 30)
        val dithered = ExportDspMastering.ditherFloatTo24BitInt(FloatArray(2048) { 1f / 8388608f })
        assertTrue(dithered.toSet().size > 1)
    }
}
