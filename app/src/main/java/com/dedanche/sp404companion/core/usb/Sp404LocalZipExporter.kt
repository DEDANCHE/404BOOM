package com.dedanche.sp404companion.core.usb

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import com.dedanche.sp404companion.core.audio.AsciiGrooveSequencer
import com.dedanche.sp404companion.core.audio.GroovePattern
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.OfflineFloatAdmission
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.RenderCancellation
import com.dedanche.sp404companion.core.audio.SynthesisRenderProfile
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Offline WAV/ZIP kit packer and crash-recoverable SAF ZIP publication journal
 * extracted from [Sp404UsbBankExporter].
 */
internal class Sp404LocalZipExporter(
    private val appContext: Context,
    private val exportPrefs: SharedPreferences,
    private val reserveExportSequenceStart: (Int) -> Long
) {
    companion object {
        private const val ZIP_JOURNAL_PREFIX = "zip_publication_v1_"
        private const val ZIP_WARNING_COUNT_KEY = "zip_unverified_count_v1"
        private const val ZIP_STAGE_PREFIX = "404boom_export_"
        private val zipPublicationLock = Mutex()
        private val activeZipDestinations = mutableSetOf<String>()
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        private val zipRecoveryDispatcher = Dispatchers.IO.limitedParallelism(4)
        private val SAFE_GENRE_REGEX = Regex("[^A-Za-z0-9_-]")
        private const val EMPTY_SHA256 = "47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU="

        internal fun padDitherSeed(
            name: String, padIndex: Int, format: WavBitFormat, bankKey: String, kitSeed: Int?
        ): Int {
            // The file sequence number and set of selected formats do not identify the pad.
            val bankBytes = bankKey.toByteArray(Charsets.UTF_8)
            val fields = ByteBuffer.allocate(16)
                .putInt(padIndex).putInt(format.bitsPerSample).putInt(kitSeed ?: 0).putInt(bankBytes.size)
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(fields.array())
            digest.update(bankBytes)
            return ByteBuffer.wrap(digest.digest(name.toByteArray(Charsets.UTF_8))).int
        }

        /** A procedural pad shares one 96 kHz float render across the PCM formats. */
        internal fun encodePadWavs(
            pad: KitPad,
            padsInKit: List<KitPad>,
            activeFormats: List<WavBitFormat>,
            exportStereo: Boolean,
            shapingConfig: KitShapingConfig?,
            bankKey: String = "",
            padIndex: Int = pad.padIndex
        ): Map<WavBitFormat, ByteArray> = OfflineFloatAdmission.run {
            for (fmt in activeFormats) require(fmt in WavBitFormat.exportFormats) { "Unsupported export format" }
            if (activeFormats.isEmpty()) return@run emptyMap()
            val stored = KitShaper.usesStoredAudio(pad)
            val storedFloat = if (stored) {
                KitShaper.resolveStoredPadFloat(pad, exportStereo, allowPcmFallback = false)
            } else null
            val rendered96 = if (!stored) {
                KitShaper.resolvePadFloatForExport(pad, padsInKit, shapingConfig, exportStereo)
            } else if (WavBitFormat.PCM_24BIT in activeFormats) {
                if (storedFloat == null) {
                    KitShaper.resolvePadFloatForExport(pad, padsInKit, shapingConfig, exportStereo)
                } else {
                    val (pcm, channels) = storedFloat
                    ExportRateConverter.doubleRate(pcm, channels) to channels
                }
            } else null
            buildMap(activeFormats.size) {
                for (fmt in activeFormats) {
                    fun encodeFloat(frames: FloatArray, channels: Int): ByteArray =
                        Sp404UsbProtocol.floatPcmToWav(
                            frames, fmt, fmt.exportSampleRate, channels,
                            ditherSeed = padDitherSeed(pad.name, padIndex, fmt, bankKey, shapingConfig?.seed)
                        )

                    val wav = when {
                        fmt == WavBitFormat.PCM_24BIT -> {
                            val (frames, channels) = checkNotNull(rendered96)
                            encodeFloat(frames, channels)
                        }
                        !stored -> {
                            val (frames, channels) = checkNotNull(rendered96)
                            val reduced = SynthesisRenderProfile.at(pad.renderRecipe?.profile ?: SynthesisRenderProfile.default) {
                                ExportRateConverter.halfRate(frames, channels)
                            }
                            encodeFloat(reduced, channels)
                        }
                        storedFloat != null -> {
                            val (frames, channels) = storedFloat
                            encodeFloat(frames, channels)
                        }
                        else -> {
                            val (frames, channels) = pad.resolvedPcm(exportStereo)
                            Sp404UsbProtocol.pcmToWav(frames, fmt, fmt.exportSampleRate, channels)
                        }
                    }
                    put(fmt, wav)
                }
            }
        }
    }

    fun buildKitReadme(
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        activeFormats: List<WavBitFormat>,
        exportStereo: Boolean,
        groovePattern: GroovePattern? = null,
        swingOverride: Int? = null
    ): String = buildString {
        appendLine("SP-404MKII COMPANION 16-PAD KIT [BANK $bankChar | $genreTag | $suggestedBpm BPM]")
        appendLine("FORMATS: ${activeFormats.joinToString(", ") { it.label }} | CHANNELS: ${if (exportStereo) "STEREO (2CH)" else "MONO (1CH)"}")
        appendLine("=================================================================")
        pads.forEachIndexed { idx, pad ->
            val choke = if (pad.pcm.isNotEmpty() && pad.muteGroup > 0) " [MUTE GRP ${pad.muteGroup}]" else ""
            val padLabel = if (pad.pcm.isEmpty()) "[EMPTY]" else pad.name
            appendLine("PAD %02d : %s%s".format(Locale.ROOT, idx + 1, padLabel, choke))
        }
        if (groovePattern != null) {
            appendLine()
            append(AsciiGrooveSequencer.buildGrooveSummaryText(groovePattern, suggestedBpm, swingOverride))
        }
        appendLine()
        appendLine("Copy 16-bit 48kHz WAVs to SD card /IMPORT/. For Bank $bankChar, use the P01–P16 suffix to match each file to its pad.")
    }

    private val _unverifiedZipCount = MutableStateFlow(0)
    val unverifiedZipCount = _unverifiedZipCount.asStateFlow()

    suspend fun dismissUnverifiedZipWarning(): Boolean = zipPublicationLock.withLock {
        val cleared = exportPrefs.edit().remove(ZIP_WARNING_COUNT_KEY).commit()
        if (cleared) _unverifiedZipCount.value = 0
        cleared
    }

    private val zipPermissions =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    suspend fun recoverLocalZipExports() {
        val pending = zipPublicationLock.withLock {
            _unverifiedZipCount.value = exportPrefs.getInt(ZIP_WARNING_COUNT_KEY, 0)
            if (activeZipDestinations.isEmpty()) {
                appContext.cacheDir.listFiles { file ->
                    file.isFile && file.name.startsWith(ZIP_STAGE_PREFIX) && file.extension == "zip"
                }?.forEach { it.delete() }
            }
            exportPrefs.all.filterKeys { it.startsWith(ZIP_JOURNAL_PREFIX) }
        }
        supervisorScope {
            for ((key, value) in pending) {
                if (value is String) launch { recoverZipPublication(key, value) }
            }
        }
    }

    private suspend fun recoverZipPublication(key: String, value: String) {
        val reserved = zipPublicationLock.withLock {
            exportPrefs.getString(key, null) == value && activeZipDestinations.add(key)
        }
        if (!reserved) return
        try {
            val parsed = runCatching {
                val record = JSONObject(value)
                Triple(Uri.parse(record.getString("uri")), record.getString("hash"), record.getInt("newPermissions"))
            }.getOrElse {
                zipPublicationLock.withLock { clearZipPublication(key, unverified = true) }
                return
            }
            val (uri, expectedHash, newPermissions) = parsed
            val actual = try {
                withContext(zipRecoveryDispatcher) {
                    appContext.contentResolver.openInputStream(uri)?.use(::sha256Stream)
                }
            } catch (_: SecurityException) {
                zipPublicationLock.withLock {
                    if (exportPrefs.getString(key, null) != value) return
                    clearZipPublication(key, unverified = true)
                }
                releaseZipPermissions(uri, newPermissions)
                return
            } catch (_: java.io.FileNotFoundException) {
                zipPublicationLock.withLock {
                    if (exportPrefs.getString(key, null) != value) return
                    clearZipPublication(key, unverified = true)
                }
                releaseZipPermissions(uri, newPermissions)
                return
            }
            if (actual == null) {
                zipPublicationLock.withLock {
                    if (exportPrefs.getString(key, null) != value) return
                    clearZipPublication(key, unverified = true)
                }
                releaseZipPermissions(uri, newPermissions)
                return
            }
            if (expectedHash.isEmpty() && actual == EMPTY_SHA256) {
                runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, uri) }
                zipPublicationLock.withLock {
                    if (exportPrefs.getString(key, null) != value) return
                    clearZipPublication(key, unverified = false)
                }
            } else {
                zipPublicationLock.withLock {
                    if (exportPrefs.getString(key, null) != value) return
                    clearZipPublication(key, unverified = actual != expectedHash)
                }
            }
            releaseZipPermissions(uri, newPermissions)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // An unavailable provider leaves the receipt for a later recovery.
        } finally {
            releaseZipDestination(key)
        }
    }

    private suspend fun releaseZipDestination(key: String) {
        withContext(NonCancellable) {
            zipPublicationLock.withLock { activeZipDestinations.remove(key) }
        }
    }

    private fun clearZipPublication(key: String, unverified: Boolean = false) {
        val edit = exportPrefs.edit().remove(key)
        val warningCount = if (unverified) {
            (exportPrefs.getInt(ZIP_WARNING_COUNT_KEY, 0).toLong() + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        } else null
        warningCount?.let { edit.putInt(ZIP_WARNING_COUNT_KEY, it) }
        check(edit.commit()) { "Cannot clear the ZIP publication record" }
        warningCount?.let { _unverifiedZipCount.value = it }
    }

    private fun releaseZipPermissions(uri: Uri, permissions: Int) {
        if (permissions != 0) {
            runCatching { appContext.contentResolver.releasePersistableUriPermission(uri, permissions) }
        }
    }

    suspend fun <T> publishLocalZip(destination: Uri, render: (OutputStream) -> T): T {
        val resolver = appContext.contentResolver
        val key = ZIP_JOURNAL_PREFIX + Sp404UsbBankExporter.sha256Key(destination.toString())
        zipPublicationLock.withLock {
            check(!exportPrefs.contains(key)) { "The previous ZIP publication could not be recovered" }
            check(activeZipDestinations.add(key)) { "This ZIP destination is already in use" }
        }
        var temporary: java.io.File? = null
        var newPermissions = 0
        var wroteDestination = false
        try {
            check(resolver.openInputStream(destination)?.use { it.read() == -1 } == true) {
                "Choose a new ZIP file. An existing file will not be replaced."
            }
            val prior = resolver.persistedUriPermissions.firstOrNull { it.uri == destination }
            val priorPermissions =
                (if (prior?.isReadPermission == true) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or
                (if (prior?.isWritePermission == true) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
            try {
                resolver.takePersistableUriPermission(destination, zipPermissions)
            } catch (failure: SecurityException) {
                throw IllegalStateException("Choose a folder that supports recoverable ZIP exports", failure)
            }
            newPermissions = zipPermissions and priorPermissions.inv()
            val publicationId = java.util.UUID.randomUUID().toString()
            suspend fun saveZipPublication(hash: String) = zipPublicationLock.withLock {
                val record = JSONObject().put("uri", destination.toString())
                    .put("hash", hash).put("newPermissions", newPermissions).put("id", publicationId)
                check(exportPrefs.edit().putString(key, record.toString()).commit()) {
                    "Cannot save the ZIP publication record"
                }
            }
            saveZipPublication("")

            val stagedFile = java.io.File.createTempFile(ZIP_STAGE_PREFIX, ".zip", appContext.cacheDir)
            temporary = stagedFile
            val result = runInterruptible { stagedFile.outputStream().buffered().use(render) }
            kotlin.coroutines.coroutineContext.ensureActive()
            val stagedHash = stagedFile.inputStream().use(::sha256Stream)
            check(resolver.openInputStream(destination)?.use { it.read() == -1 } == true) {
                "The destination ZIP changed during export"
            }
            saveZipPublication(stagedHash)

            // Opening a provider stream may truncate before throwing. Preserve the journal.
            wroteDestination = true
            val output = runCatching { resolver.openOutputStream(destination, "wt") }.getOrNull()
                ?: resolver.openOutputStream(destination, "w")
                ?: throw IllegalStateException("Cannot open destination URI")
            output.use { out ->
                stagedFile.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        kotlin.coroutines.coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        out.write(buffer, 0, count)
                    }
                }
            }
            check(resolver.openInputStream(destination)?.use(::sha256Stream) == stagedHash) {
                "The destination ZIP did not match the staged archive"
            }
            zipPublicationLock.withLock { clearZipPublication(key) }
            releaseZipPermissions(destination, newPermissions)
            return result
        } catch (failure: Throwable) {
            val resolved = if (wroteDestination) false else {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    zipPublicationLock.withLock { clearZipPublication(key) }
                }
                releaseZipPermissions(destination, newPermissions)
                discardEmptyZipDocument(destination)
            }
            if (!resolved && failure !is CancellationException && failure is Exception) {
                throw IllegalStateException("${failure.message ?: "ZIP export failed"}. Check the destination ZIP.", failure)
            }
            throw failure
        } finally {
            try {
                temporary?.delete()
            } finally {
                releaseZipDestination(key)
            }
        }
    }

    suspend fun discardUnusedZip(destination: Uri): Boolean {
        val key = ZIP_JOURNAL_PREFIX + Sp404UsbBankExporter.sha256Key(destination.toString())
        val reserved = zipPublicationLock.withLock {
            !exportPrefs.contains(key) && activeZipDestinations.add(key)
        }
        if (!reserved) return false
        return try {
            discardEmptyZipDocument(destination)
        } finally {
            releaseZipDestination(key)
        }
    }

    private fun discardEmptyZipDocument(destination: Uri): Boolean = runCatching {
        val resolver = appContext.contentResolver
        val empty = resolver.openInputStream(destination)?.use { it.read() == -1 }
        empty == false || (empty == true && DocumentsContract.deleteDocument(resolver, destination))
    }.getOrDefault(false)

    fun sha256Stream(input: java.io.InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) {
                val byte = input.read()
                if (byte < 0) break
                digest.update(byte.toByte())
            } else {
                digest.update(buffer, 0, count)
            }
        }
        return Base64.encodeToString(digest.digest(), Base64.NO_WRAP)
    }

    fun exportBatchLocalZip(
        outputStream: OutputStream,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
        exportStereo: Boolean = false,
        groovePattern: GroovePattern? = null,
        swingOverride: Int? = null
    ) {
        val activeFormats = WavBitFormat.normalizeExports(formats).ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        val totalFiles = entries.sumOf { entry -> entry.pads.count { it.pcm.isNotEmpty() } } * activeFormats.size
        var seq = reserveExportSequenceStart(totalFiles)
        ZipOutputStream(outputStream).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            val masterManifest = StringBuilder()
            masterManifest.appendLine("SP-404MKII COMPANION — MULTI-BANK BATCH SESSION (PROJECT %02d)".format(Locale.ROOT, projectNum1Based))
            masterManifest.appendLine("FORMATS: ${activeFormats.joinToString(", ") { it.label }} | CHANNELS: ${if (exportStereo) "STEREO (2CH)" else "MONO (1CH)"}")
            masterManifest.appendLine("========================================================================")

            entries.forEach { entry ->
                val cleanGenre = com.dedanche.sp404companion.core.storage.PresetVaultFilter.stripDiacritics(entry.genreLabel)
                    .replace(SAFE_GENRE_REGEX, "").take(12).ifEmpty { "KIT" }
                val cleanEngine = com.dedanche.sp404companion.core.storage.PresetVaultFilter.stripDiacritics(entry.engineTag)
                    .replace(SAFE_GENRE_REGEX, "").take(8).ifEmpty { "KIT" }
                val cleanSeed = entry.seedHex.replace(SAFE_GENRE_REGEX, "").take(12).ifEmpty { "0000" }
                val baseFolder = "BANK_${entry.bankChar}_${cleanEngine}_${cleanGenre}_${cleanSeed}"
                val bankKey = "${entry.bankChar}/${entry.engineTag}_${entry.genreLabel}"
                masterManifest.appendLine("BANK ${entry.bankChar} : [${entry.engineTag}] ${entry.genreLabel} | #${entry.seedHex} | ${entry.suggestedBpm} BPM -> /$baseFolder/")

                entry.pads.forEachIndexed { idx, pad ->
                    RenderCancellation.checkpoint(0)
                    if (pad.pcm.isEmpty()) return@forEachIndexed
                    val wavsByFmt = encodePadWavs(pad, entry.pads, activeFormats, exportStereo, entry.shapingConfig, bankKey, idx)
                    for (fmt in activeFormats) {
                        val folder = if (multiFmt) "$baseFolder/${fmt.folderName}" else baseFolder
                        val fileName = Sp404UsbBankExporter.formatExportWavName(entry.engineTag, pad, idx, seq++)
                        zip.putNextEntry(ZipEntry("$folder/$fileName"))
                        zip.write(checkNotNull(wavsByFmt[fmt]))
                        zip.closeEntry()
                    }
                }

                val bankGroove = entry.groovePattern ?: groovePattern
                if (bankGroove != null) {
                    zip.putNextEntry(ZipEntry("$baseFolder/GROOVE_PATTERN.mid"))
                    zip.write(AsciiGrooveSequencer.exportPatternToMidi(bankGroove, entry.suggestedBpm, swingOverride.takeIf { entry.groovePattern == null }, entry.pads))
                    zip.closeEntry()
                }
            }

            masterManifest.appendLine()
            masterManifest.appendLine("Copy 16-bit 48kHz BANK_X_* folders to SD card /IMPORT/ and batch-import per bank (SHIFT + PAD 14).")
            zip.putNextEntry(ZipEntry("BATCH_MANIFEST.txt"))
            zip.write(masterManifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    fun exportLocalZip(
        outputStream: OutputStream,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        formats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
        engineTag: String = genreTag.substringBefore('_').ifBlank { "KIT" },
        exportStereo: Boolean = false,
        shapingConfig: KitShapingConfig? = null,
        groovePattern: GroovePattern? = null,
        swingOverride: Int? = null
    ) {
        val activeFormats = WavBitFormat.normalizeExports(formats).ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        val totalFiles = pads.count { it.pcm.isNotEmpty() } * activeFormats.size
        val bankKey = "$bankChar/$genreTag"
        var seq = reserveExportSequenceStart(totalFiles)

        ZipOutputStream(outputStream).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            pads.forEachIndexed { idx, pad ->
                RenderCancellation.checkpoint(0)
                if (pad.pcm.isEmpty()) return@forEachIndexed
                val wavsByFmt = encodePadWavs(pad, pads, activeFormats, exportStereo, shapingConfig, bankKey, idx)
                for (fmt in activeFormats) {
                    val prefixDir = if (multiFmt) "${fmt.folderName}/" else ""
                    val fileName = Sp404UsbBankExporter.formatExportWavName(engineTag, pad, idx, seq++)
                    zip.putNextEntry(ZipEntry("$prefixDir$fileName"))
                    zip.write(checkNotNull(wavsByFmt[fmt]))
                    zip.closeEntry()
                }
            }

            val readme = buildKitReadme(
                bankChar = bankChar,
                genreTag = genreTag,
                suggestedBpm = suggestedBpm,
                pads = pads,
                activeFormats = activeFormats,
                exportStereo = exportStereo,
                groovePattern = groovePattern,
                swingOverride = swingOverride
            )
            zip.putNextEntry(ZipEntry("README.txt"))
            zip.write(readme.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            if (groovePattern != null) {
                zip.putNextEntry(ZipEntry("GROOVE_PATTERN.mid"))
                zip.write(AsciiGrooveSequencer.exportPatternToMidi(groovePattern, suggestedBpm, swingOverride, pads))
                zip.closeEntry()
            }
        }
    }

}
