package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.DrumPatch
import com.dedanche.sp404companion.core.audio.DrumVoice
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.WavFileDecoder
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.core.storage.VaultCoordinator
import com.dedanche.sp404companion.core.storage.VaultKitSaveRequest
import com.dedanche.sp404companion.core.storage.FavoriteToggleResult
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.EngineTab
import com.dedanche.sp404companion.ui.viewmodel.toKitSaveRequest
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.Collections
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex

class VaultRoundTripTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun vaultCoordinatorSerializesFavoriteMutationAndRefresh() = runBlocking {
        val storage = PresetVaultStorage(temp.newFolder("favorite-coordinator"))
        val pads = List(16) { i -> PadSlotUi(i, KitPad(i, "PAD$i", shortArrayOf(50))) }
        val kit = requireNotNull(storage.saveKit(
            "Favorite", "VA", "CUSTOM", seedHex = "0404", rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR, suggestedBpm = 120, shareCode = "", pads = pads
        ))
        val coordinator = VaultCoordinator(storage, Mutex())
        val publishedFavorites = Collections.synchronizedList(mutableListOf<Boolean>())
        val toggle: suspend () -> FavoriteToggleResult = {
            coordinator.toggleFavorite(kit.id) { outcome ->
                publishedFavorites += outcome.updatedKit?.isFavorite == true
                assertEquals(outcome.updatedKit?.isFavorite, outcome.kits.single().isFavorite)
            }
        }

        val results = listOf(
            async(Dispatchers.Default) { toggle() },
            async(Dispatchers.Default) { toggle() }
        ).awaitAll()

        assertEquals(2, results.size)
        assertTrue(results.all { it.error == null && it.kits.size == 1 })
        assertEquals(listOf(true, false), publishedFavorites)
        assertFalse(storage.listKits().single().isFavorite)
        assertTrue(results.all { val uk = it.updatedKit; uk != null && uk.isFavorite == it.kits.single().isFavorite })
    }

    @Test fun vaultCoordinatorSavesAndRefreshesUnderPublicationLock() = runBlocking {
        val storage = PresetVaultStorage(temp.newFolder("save-coordinator"))
        val pads = List(16) { i -> PadSlotUi(i, KitPad(i, "PAD$i", shortArrayOf(50))) }
        val coordinator = VaultCoordinator(storage, Mutex())
        var published: com.dedanche.sp404companion.core.storage.VaultSaveResult? = null
        val result = coordinator.saveKit(
            VaultKitSaveRequest(
                name = "Saved", engineTag = "VA", genreShort = "VA", genreEnumName = "TEST",
                seedHex = "0404", rootNote = 36, scale = MusicalScale.NATURAL_MINOR,
                suggestedBpm = 120, shareCode = "", pads = pads, tags = listOf("test")
            )
        ) { published = it }

        assertNotNull(result.savedKit)
        assertSame(result, published)
        assertEquals(1, result.kits.size)
        assertEquals("Saved", result.kits.single().name)
    }

    @Test fun vaultCoordinatorDeletesAndImportsWithRefreshedResults() = runBlocking {
        val source = PresetVaultStorage(temp.newFolder("coordinator-source"))
        val pads = List(16) { i -> PadSlotUi(i, KitPad(i, "PAD$i", shortArrayOf(50))) }
        val kit = requireNotNull(source.saveKit(
            "Restore", "VA", "CUSTOM", seedHex = "0404", rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR, suggestedBpm = 120, shareCode = "", pads = pads
        ))
        val backup = ByteArrayOutputStream()
        source.exportVaultToZip(backup)

        val target = PresetVaultStorage(temp.newFolder("coordinator-target"))
        val coordinator = VaultCoordinator(target, Mutex())
        val imported = coordinator.importVault({ backup.toByteArray().inputStream() }) { kits, result ->
            assertTrue(result.isSuccess)
            assertEquals(1, kits.size)
        }
        assertEquals(1, imported.getOrThrow())

        val deleted = coordinator.deleteKit(kit.id) { kits, result ->
            assertTrue(result.isSuccess)
            assertTrue(kits.isEmpty())
        }
        assertTrue(deleted.isSuccess)
        assertTrue(target.listKits().isEmpty())

        val failed = coordinator.importVault({ null }) { _, result -> assertTrue(result.isFailure) }
        assertTrue(failed.isFailure)
    }

    @Test fun partialBankAndStereoSurviveRestoreAndInterruptedReplacement() {
        val source = PresetVaultStorage(temp.newFolder("source"))
        val stereo = shortArrayOf(12000, 0, -12000, 0)
        val pads = (0 until 16).map { i ->
            PadSlotUi(i, KitPad(i, "PAD$i", when (i) {
                0 -> shortArrayOf(6000, -6000)
                15 -> shortArrayOf()
                else -> shortArrayOf(i.toShort())
            }, stereoPcm = stereo.takeIf { i == 0 }))
        }
        val kit = requireNotNull(source.saveKit("kit", "VA", "CUSTOM", seedHex = "0404",
            rootNote = 36, scale = MusicalScale.NATURAL_MINOR, suggestedBpm = 100, shareCode = "", pads = pads))
        val output = ByteArrayOutputStream()
        source.exportVaultToZip(output)
        val backup = output.toByteArray()
        val dir = temp.newFolder("dest")
        val dest = PresetVaultStorage(dir)
        assertEquals(1, dest.importVaultFromZip(backup.inputStream()))
        val partial = ByteArrayOutputStream()
        ZipOutputStream(partial).use { writer ->
            ZipInputStream(backup.inputStream()).use { reader ->
                while (true) {
                    val entry = reader.nextEntry ?: break
                    if (entry.name.endsWith("/pad_08.pcm")) continue
                    writer.putNextEntry(ZipEntry(entry.name))
                    if (entry.name.endsWith("/pad_01.pcm")) writer.write(byteArrayOf(99, 0))
                    else reader.copyTo(writer)
                    writer.closeEntry()
                }
            }
        }
        assertTrue(runCatching { dest.importVaultFromZip(partial.toByteArray().inputStream()) }.isFailure)
        val missingStereo = ByteArrayOutputStream()
        ZipOutputStream(missingStereo).use { writer ->
            ZipInputStream(backup.inputStream()).use { reader ->
                while (true) {
                    val entry = reader.nextEntry ?: break
                    if (entry.name.endsWith("_stereo.pcm")) continue
                    writer.putNextEntry(ZipEntry(entry.name))
                    reader.copyTo(writer)
                    writer.closeEntry()
                }
            }
        }
        assertTrue(runCatching { dest.importVaultFromZip(missingStereo.toByteArray().inputStream()) }.isFailure)
        // Simulate failure precisely at publication of a complete replacement.
        com.dedanche.sp404companion.core.storage.PcmStorageIo.writeAtomicPublishHookForTesting = { tmp, target ->
            if (target.name == "vault_index.json") throw java.io.IOException("simulated vault publish failure")
            java.nio.file.Files.move(tmp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
        try {
            assertTrue(runCatching { dest.importVaultFromZip(backup.inputStream()) }.isFailure)
        } finally {
            com.dedanche.sp404companion.core.storage.PcmStorageIo.writeAtomicPublishHookForTesting = null
        }
        val reopened = PresetVaultStorage(dir)
        val restored = requireNotNull(reopened.loadKitPads(reopened.listKits().single()))
        assertEquals(kit.id, reopened.listKits().single().id)
        for (i in pads.indices) assertArrayEquals(pads[i].kitPad.pcm, restored[i].kitPad.pcm)
        assertArrayEquals(stereo, restored[0].kitPad.stereoPcm)
        assertEquals(1, reopened.importVaultFromZip(backup.inputStream()))
        assertArrayEquals(stereo, requireNotNull(reopened.loadKitPads(kit))[0].kitPad.stereoPcm)
    }

    @Test fun sessionAndCollectorPreserveStereoAndRemoveItWhenReplacedByMono() {
        val dir = temp.newFolder("session")
        val storage = LocalKitStorage(dir)
        val stereo = shortArrayOf(100, 0, -100, 0)
        val pads = List(16) { i ->
            PadSlotUi(i, if (i == 0) KitPad(i, "left", shortArrayOf(50, -50), stereoPcm = stereo)
                else KitPad(i, "empty", shortArrayOf()))
        }
        val state = GeneratorUiState(drumPads = pads, collectorBanks = listOf(pads))
        storage.save(state.toKitSaveRequest())
        val first = requireNotNull(LocalKitStorage(dir).load())
        assertArrayEquals(stereo, first.drumPads.first().kitPad.stereoPcm)
        assertArrayEquals(stereo, first.collectorBanks.first().first().kitPad.stereoPcm)
        val mono = pads.map { it.copy(kitPad = it.kitPad.copy(stereoPcm = null)) }
        storage.save(state.copy(drumPads = mono, collectorBanks = listOf(mono)).toKitSaveRequest())
        val second = requireNotNull(LocalKitStorage(dir).load())
        assertNull(second.drumPads.first().kitPad.stereoPcm)
        assertNull(second.collectorBanks.first().first().kitPad.stereoPcm)
    }

    @Test fun savingBeforeFirstVisitPreservesDormantBankAudioAndLocks() {
        val dir = temp.newFolder("dormant-banks")
        val stereo = shortArrayOf(100, 0, -100, 0)
        val pads = List(16) { i ->
            PadSlotUi(i, KitPad(i, "Saved $i", shortArrayOf(50, -50), stereoPcm = stereo), isLocked = i == 0)
        }
        val original = GeneratorUiState(fmPads = pads, malletPads = pads)
        assertTrue(LocalKitStorage(dir).save(original.toKitSaveRequest()))

        val storage = LocalKitStorage(dir)
        val (startup, manifest) = requireNotNull(storage.loadStartup())
        val unreadableFile = manifest.getJSONArray("malletPads").getJSONObject(0).getString("audioFile")
        assertTrue(File(dir, "current_kit/$unreadableFile").delete())
        storage.loadDeferred(manifest)
        assertTrue(startup.fmPads.isEmpty() && startup.malletPads.isEmpty())
        assertFalse(storage.isBankAwaitingRecovery(EngineTab.MLT.tabId))

        assertTrue(storage.save(GeneratorUiState(hapticsEnabled = false).toKitSaveRequest()))
        val (_, saved) = requireNotNull(LocalKitStorage(dir).loadStartup())
        assertEquals(manifest.getJSONArray("fmPads").toString(), saved.getJSONArray("fmPads").toString())
        val opened = storage.loadEnginePads(manifest, EngineTab.FM.tabId)
        assertEquals(16, opened.size)
        assertTrue(opened[0].isLocked)
        assertArrayEquals(pads[0].kitPad.pcm, opened[0].kitPad.pcm)
        assertArrayEquals(stereo, opened[0].kitPad.stereoPcm)
        assertTrue(storage.loadEnginePads(manifest, EngineTab.MLT.tabId).isEmpty())
        assertTrue(storage.isBankAwaitingRecovery(EngineTab.MLT.tabId))
    }

    @Test fun editingPatchMetadataReusesAudioAndInvalidatesItsCachedJson() {
        val dir = temp.newFolder("patch-cache")
        val storage = LocalKitStorage(dir)
        val patch = DrumPatch.default(DrumVoice.KICK)
        val samples = shortArrayOf(42, -42)
        val pads = List(16) { i -> PadSlotUi(i, KitPad(i, "Pad $i", samples, drumPatch = patch)) }
        val state = GeneratorUiState(drumPads = pads)

        fun audioFile(): String = requireNotNull(LocalKitStorage(dir).loadStartup()).second
            .getJSONArray("drumPads").getJSONObject(0).getString("audioFile")

        assertTrue(storage.save(state.toKitSaveRequest()))
        val oldAudio = audioFile()
        assertTrue(storage.save(state.copy(hapticsEnabled = false).toKitSaveRequest()))
        assertEquals(oldAudio, audioFile())

        val editedPatch = patch.copy(pitchHz = 71f)
        val edited = pads.toMutableList().apply {
            this[0] = this[0].copy(isLocked = true, kitPad = this[0].kitPad.copy(drumPatch = editedPatch))
        }
        assertTrue(storage.save(state.copy(drumPads = edited).toKitSaveRequest()))
        assertEquals(oldAudio, audioFile())
        val restored = requireNotNull(LocalKitStorage(dir).load()).drumPads.first()
        assertTrue(restored.isLocked)
        assertEquals(editedPatch, restored.kitPad.drumPatch)
        assertArrayEquals(samples, restored.kitPad.pcm)
    }

    @Test fun failedSessionPublicationKeepsPreviousAudioAndMetadata() {
        val dir = temp.newFolder("interrupted")
        val storage = LocalKitStorage(dir)
        val stereo = shortArrayOf(10, 0, -10, 0)
        val pads = List(16) { i ->
            PadSlotUi(i, if (i == 0) KitPad(i, "old", shortArrayOf(5, -5), stereoPcm = stereo)
                else KitPad(i, "empty", shortArrayOf()))
        }
        storage.save(GeneratorUiState(drumPads = pads, collectorBanks = listOf(pads)).toKitSaveRequest())
        com.dedanche.sp404companion.core.storage.PcmStorageIo.writeAtomicPublishHookForTesting = { tmp, target ->
            if (target.name == "sp404_ascii_state.json") throw java.io.IOException("simulated session publish failure")
            java.nio.file.Files.move(tmp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
        try {
            val edited = pads.toMutableList()
            edited[0] = PadSlotUi(0, KitPad(0, "new", shortArrayOf(7)))
            storage.save(GeneratorUiState(drumPads = edited, collectorBanks = emptyList()).toKitSaveRequest())
        } finally {
            com.dedanche.sp404companion.core.storage.PcmStorageIo.writeAtomicPublishHookForTesting = null
        }
        val restored = requireNotNull(LocalKitStorage(dir).load())
        assertEquals("old", restored.drumPads[0].kitPad.name)
        assertArrayEquals(stereo, restored.drumPads[0].kitPad.stereoPcm)
        assertArrayEquals(stereo, restored.collectorBanks[0][0].kitPad.stereoPcm)
    }

    @Test fun failedDeletePreservesIndexedAudio() {
        val dir = temp.newFolder("delete")
        val vault = PresetVaultStorage(dir)
        val kit = requireNotNull(vault.saveKit("test", "VA", "CUSTOM", seedHex = "0404", rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR, suggestedBpm = 100, shareCode = "",
            pads = List(16) { PadSlotUi(it, KitPad(it, "pad", shortArrayOf(9))) }))
        com.dedanche.sp404companion.core.storage.PcmStorageIo.writeAtomicPublishHookForTesting = { tmp, target ->
            if (target.name == "vault_index.json") throw java.io.IOException("simulated delete publish failure")
            java.nio.file.Files.move(tmp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
        try {
            assertTrue(vault.deleteKit(kit.id).isFailure)
        } finally {
            com.dedanche.sp404companion.core.storage.PcmStorageIo.writeAtomicPublishHookForTesting = null
        }
        val reopened = PresetVaultStorage(dir)
        assertArrayEquals(shortArrayOf(9), requireNotNull(reopened.loadKitPads(kit))[0].kitPad.pcm)
        assertTrue(reopened.deleteKit(kit.id).isSuccess)
        assertTrue(PresetVaultStorage(dir).listKits().isEmpty())
    }

    @Test fun zipUsesMatchingLimitsAndRefusesOversizedExportBeforeWriting() {
        val sourceDir = temp.newFolder("large-source")
        val vault = PresetVaultStorage(sourceDir)
        fun save(frames: Int) = requireNotNull(vault.saveKit("test", "VA", "CUSTOM", seedHex = "0404",
            rootNote = 36, scale = MusicalScale.NATURAL_MINOR, suggestedBpm = 100, shareCode = "",
            pads = List(16) { i ->
                PadSlotUi(i, if (i == 0) KitPad(i, "left", ShortArray(frames), stereoPcm = ShortArray(frames * 2))
                    else KitPad(i, "empty", shortArrayOf()))
            }))
        val frames = (1 shl 20) + 1
        val kit = save(frames)
        val output = ByteArrayOutputStream()
        assertEquals(1, vault.exportVaultToZip(output))
        val restored = PresetVaultStorage(temp.newFolder("large-target"))
        assertEquals(1, restored.importVaultFromZip(output.toByteArray().inputStream()))
        assertEquals(frames * 2, restored.loadKitPads(kit)?.first()?.kitPad?.stereoPcm?.size)
        // Storage itself refuses saving an oversized stereo PCM array directly.
        assertTrue(runCatching { save((1 shl 21) + 1) }.isFailure)
        // Also verify exportVaultToZip refuses an oversized on-disk entry before opening the output stream.
        val oversizedFrames = (1 shl 21) + 1
        val kitRoot = File(sourceDir, kit.id)
        val kitAudioDir = if (kit.audioRevision.isNotEmpty()) File(kitRoot, kit.audioRevision) else kitRoot
        File(kitAudioDir, "pad_00.pcm").writeBytes(ByteArray(oversizedFrames * 2))
        File(kitAudioDir, "pad_00_stereo.pcm").writeBytes(ByteArray(oversizedFrames * 4))
        val rejected = ByteArrayOutputStream()
        assertTrue(runCatching { vault.exportVaultToZip(rejected) }.isFailure)
        assertEquals(0, rejected.size())
        var opened = false
        assertTrue(runCatching {
            vault.exportVaultToZip { opened = true; rejected }
        }.isFailure)
        assertFalse(opened)
    }

    @Test fun eightBitWavExceedingResampledBudgetIsRejected() {
        val size = 5 * 1024 * 1024
        val wav = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
        wav.put("RIFF".toByteArray()).putInt(size + 36).put("WAVEfmt ".toByteArray()).putInt(16)
        wav.putShort(1).putShort(1).putInt(8000).putInt(8000).putShort(1).putShort(8)
        wav.put("data".toByteArray()).putInt(size)
        assertNull(WavFileDecoder.decodeOrNull(wav.array()))
    }

    @Test fun exportMetadataEstimateAndRollbackCleanupWork() {
        val dir = temp.newFolder("export-meta")
        val storage = LocalKitStorage(dir)
        val pads = List(16) { i ->
            PadSlotUi(i, KitPad(i, "pad$i", ShortArray(1000)))
        }
        val state = GeneratorUiState(
            drumPads = pads,
            exportUsb404Banks = false,
            lastExportBank = 'D',
            exportWavFormats = setOf(com.dedanche.sp404companion.core.usb.WavBitFormat.PCM_16BIT),
            exportStereo = false
        )
        assertEquals(16L * (1000L * 2L + 44L), state.estimatedExportBytes())
        // 24-bit exports at 96 kHz (2x frames)
        val state24 = state.copy(
            exportWavFormats = setOf(com.dedanche.sp404companion.core.usb.WavBitFormat.PCM_24BIT),
            exportStereo = true
        )
        assertEquals(16L * (1000L * 2L * 2L * 3L + 44L), state24.estimatedExportBytes())
        // USB-only (no WAV formats) estimates 0 WAV bytes
        assertEquals(0L, state.copy(exportWavFormats = emptySet()).estimatedExportBytes())

        // Verify save() retains fresh .rollback files and cleans up stale (>24h) orphans
        val audioDir = File(dir, "current_kit")
        audioDir.mkdirs()
        val freshRollback = File(audioDir, ".audio_cafebabe.f32..audio_cafebabe.pcm.tmp.rollback")
        freshRollback.writeBytes(byteArrayOf(5, 6, 7, 8))
        val orphanRollback = File(audioDir, ".audio_deadbeef.f32..audio_deadbeef.pcm.tmp.rollback")
        orphanRollback.writeBytes(byteArrayOf(1, 2, 3, 4))
        assertTrue(orphanRollback.setLastModified(System.currentTimeMillis() - 25L * 60L * 60L * 1000L))
        assertTrue(freshRollback.exists())
        assertTrue(orphanRollback.exists())

        storage.save(state.toKitSaveRequest())
        assertTrue(freshRollback.exists())
        assertFalse(orphanRollback.exists())
        val loaded = requireNotNull(LocalKitStorage(dir).load())
        assertFalse(loaded.exportUsb404Banks)
        assertEquals('D', loaded.lastExportBank)
    }
}
