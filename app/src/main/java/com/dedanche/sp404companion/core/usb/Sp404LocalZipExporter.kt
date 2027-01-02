package com.dedanche.sp404companion.core.usb

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShapingConfig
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
import java.security.MessageDigest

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
        private const val EMPTY_SHA256 = "47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU="

        internal fun encodePadWavs(
            pad: KitPad,
            padsInKit: List<KitPad>,
            activeFormats: List<WavBitFormat>,
            exportStereo: Boolean,
            shapingConfig: KitShapingConfig?,
            bankKey: String = "",
            padIndex: Int = pad.padIndex
        ): Map<WavBitFormat, ByteArray> = Sp404LocalZipBuilder.encodePadWavs(
            pad, padsInKit, activeFormats, exportStereo, shapingConfig, bankKey, padIndex
        )
    }

    fun buildKitReadme(
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        activeFormats: List<WavBitFormat>,
        exportStereo: Boolean
    ): String = Sp404LocalZipBuilder.buildKitReadme(
        bankChar, genreTag, suggestedBpm, pads, activeFormats, exportStereo
    )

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

    fun sha256Stream(input: java.io.InputStream): String = Sp404LocalZipBuilder.sha256Stream(input)

    fun exportBatchLocalZip(
        outputStream: OutputStream,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
        exportStereo: Boolean = false,
        samplerFormats: Set<MultiSamplerFormat> = MultiSamplerFormat.ALL
    ) = Sp404LocalZipBuilder.exportBatchLocalZip(
        outputStream, projectNum1Based, entries, formats, exportStereo, samplerFormats, reserveExportSequenceStart
    )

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
        samplerFormats: Set<MultiSamplerFormat> = MultiSamplerFormat.ALL
    ) = Sp404LocalZipBuilder.exportLocalZip(
        outputStream, bankChar, genreTag, suggestedBpm, pads, formats, engineTag, exportStereo, shapingConfig, samplerFormats, reserveExportSequenceStart
    )
}
