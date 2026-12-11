package com.dedanche.sp404companion.core.usb

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import com.dedanche.sp404companion.core.audio.AsciiGrooveSequencer
import com.dedanche.sp404companion.core.audio.GroovePattern
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.storage.PadPatchStorage
import com.dedanche.sp404companion.core.storage.PcmStorageIo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import org.json.JSONObject
import java.util.Locale

/**
 * Storage Access Framework (SAF) unzipped bank/batch folder exporter and SP-404 `.SMP`
 * bank puller extracted from [Sp404UsbBankExporter].
 */
internal class Sp404SafFolderExporter(
    private val appContext: Context,
    private val exportPrefs: SharedPreferences,
    private val reserveExportSequenceStart: (Int) -> Long,
    private val zipExporter: Sp404LocalZipExporter,
    private val sdFingerprint: (Char, String, List<KitPad>, Boolean) -> String
) {
    suspend fun exportUnzippedToTreeUri(
        treeUri: Uri,
        folderName: String,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        formats: Set<WavBitFormat>,
        engineTag: String = genreTag.substringBefore('_').ifBlank { "KIT" },
        exportStereo: Boolean = false,
        shapingConfig: KitShapingConfig? = null,
        groovePattern: GroovePattern? = null,
        swingOverride: Int? = null,
        batchToken: String? = null,
        beforePublish: ((String, Int, Map<String, Long>, Map<String, String>) -> Unit)? = null
    ): Int {
        val activeFormats = WavBitFormat.normalizeExports(formats).ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        var seq = reserveExportSequenceStart(pads.count { it.pcm.isNotEmpty() } * activeFormats.size)
        val resolver = appContext.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)

        val safeFolderName = folderName.replace(Regex("[/\\\\:*?\"<>|\\x00-\\x1F]"), "_").trim().ifBlank { "404BOOM_KIT" }
        val stagingName = localStageName(batchToken ?: java.util.UUID.randomUUID().toString())
        val kitFolderUri = DocumentsContract.createDocument(
            resolver,
            rootDocUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            stagingName
        ) ?: throw IllegalStateException("Cannot create an export staging folder")

        var publicationStarted = false
        try {
            val flagsColumn = DocumentsContract.Document.COLUMN_FLAGS
            resolver.query(kitFolderUri, arrayOf(flagsColumn), null, null, null)?.use { cursor ->
                val column = cursor.getColumnIndex(flagsColumn)
                if (column >= 0 && cursor.moveToFirst() && !cursor.isNull(column)) {
                    check((cursor.getInt(column) and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) != 0) {
                        "This folder provider cannot publish a completed kit. Choose another folder or export ZIP."
                    }
                }
            }

            val writtenSizes = linkedMapOf<String, Long>()
            val writtenHashes = linkedMapOf<String, String>()
            fun writeFile(parent: Uri, mime: String, name: String, content: ByteArray, relativeName: String = name) {
                val file = DocumentsContract.createDocument(resolver, parent, mime, name)
                    ?: throw IllegalStateException("Cannot create $name")
                val output = resolver.openOutputStream(file)
                    ?: throw IllegalStateException("Cannot open $name for writing")
                output.use { it.write(content) }
                val sizeColumn = DocumentsContract.Document.COLUMN_SIZE
                val nameColumn = DocumentsContract.Document.COLUMN_DISPLAY_NAME
                var actualName = name
                resolver.query(file, arrayOf(sizeColumn, nameColumn), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val column = cursor.getColumnIndex(sizeColumn)
                        if (column >= 0 && !cursor.isNull(column)) {
                            check(cursor.getLong(column) == content.size.toLong()) { "Incomplete write for $name" }
                        }
                        val display = cursor.getColumnIndex(nameColumn)
                        if (display >= 0) actualName = cursor.getString(display) ?: name
                    }
                }
                val directory = relativeName.substringBeforeLast('/', "")
                val path = if (directory.isEmpty()) actualName else "$directory/$actualName"
                check(writtenSizes.put(path, content.size.toLong()) == null) { "Duplicate export file $path" }
                writtenHashes[path] = content.inputStream().use(zipExporter::sha256Stream)
            }

            var writtenFiles = 0
            val formatDirs = activeFormats.associateWith { fmt ->
                if (multiFmt) {
                    DocumentsContract.createDocument(
                        resolver,
                        kitFolderUri,
                        DocumentsContract.Document.MIME_TYPE_DIR,
                        fmt.folderName
                    ) ?: throw IllegalStateException("Cannot create format folder ${fmt.folderName}")
                } else {
                    kitFolderUri
                }
            }
            val activePadCount = pads.count { it.pcm.isNotEmpty() }
            val bankKey = "$bankChar/$genreTag"
            var padOrd = 0
            pads.forEachIndexed { idx, pad ->
                kotlin.coroutines.coroutineContext.ensureActive()
                if (pad.pcm.isEmpty()) return@forEachIndexed
                val encodedByFmt = runInterruptible {
                    Sp404LocalZipExporter.encodePadWavs(pad, pads, activeFormats, exportStereo, shapingConfig, bankKey, idx)
                }
                activeFormats.forEachIndexed { fmtIdx, fmt ->
                    val wav = encodedByFmt.getValue(fmt)
                    val fileName = Sp404UsbBankExporter.formatExportWavName(
                        engineTag, pad, idx, seq + fmtIdx * activePadCount + padOrd
                    )
                    val relativeName = if (multiFmt) "${fmt.folderName}/$fileName" else fileName
                    writeFile(formatDirs.getValue(fmt), "audio/wav", fileName, wav, relativeName)
                    writtenFiles++
                }
                padOrd++
            }
            seq += activeFormats.size * activePadCount

            val readme = zipExporter.buildKitReadme(bankChar, genreTag, suggestedBpm, pads, activeFormats, exportStereo,
                groovePattern, swingOverride)
            writeFile(kitFolderUri, "text/plain", "README.txt", readme.toByteArray(Charsets.UTF_8))
            if (groovePattern != null) {
                writeFile(kitFolderUri, "audio/midi", "GROOVE_PATTERN.mid",
                    AsciiGrooveSequencer.exportPatternToMidi(groovePattern, suggestedBpm, swingOverride, pads))
            }
            if (batchToken != null) {
                writeFile(kitFolderUri, "text/plain", localReceiptMarker(batchToken), byteArrayOf(1))
            }
            val existingNames = localDocuments(treeUri, rootDocId).mapTo(mutableSetOf()) { it.name.lowercase(Locale.ROOT) }
            var finalName = safeFolderName
            var suffix = 2
            while (finalName.lowercase(Locale.ROOT) in existingNames) {
                finalName = "$safeFolderName (${suffix++})"
            }

            kotlin.coroutines.coroutineContext.ensureActive()
            beforePublish?.invoke(finalName, writtenFiles, writtenSizes, writtenHashes)
            kotlin.coroutines.coroutineContext.ensureActive()
            publicationStarted = true
            val published = try {
                DocumentsContract.renameDocument(resolver, kitFolderUri, finalName)
            } catch (failure: UnsupportedOperationException) {
                publicationStarted = false
                throw IllegalStateException("This folder provider cannot publish the kit", failure)
            } catch (failure: Exception) {
                // A provider may have applied the rename before losing its reply.
                throw IllegalStateException("Cannot confirm folder publication for $finalName", failure)
            }
            if (published == null) {
                if (batchToken == null) publicationStarted = false
                throw IllegalStateException("Cannot publish folder $finalName")
            }
            if (batchToken == null) {
                val publishedId = DocumentsContract.getDocumentId(published)
                val documents = localDocuments(treeUri, publishedId).associateBy { it.name }
                verifyPublishedLocalBank(treeUri, finalName, documents, writtenSizes, writtenHashes)
            }
            return writtenFiles
        } finally {
            if (!publicationStarted) runCatching { DocumentsContract.deleteDocument(resolver, kitFolderUri) }
        }
    }

    suspend fun exportBatchUnzippedToTreeUri(
        treeUri: Uri,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat>,
        exportStereo: Boolean = false,
        groovePattern: GroovePattern? = null,
        swingOverride: Int? = null,
        batchExportId: String? = null
    ): Int {
        val resolver = appContext.contentResolver
        val root = DocumentsContract.getTreeDocumentId(treeUri)
        val operation = Sp404UsbBankExporter.sha256Key(buildString {
            fun field(value: Any?) {
                val encoded = value?.toString().orEmpty()
                append(encoded.length).append(':').append(encoded)
            }
            field(treeUri)
            field(projectNum1Based)
            field(formats.map { it.name }.sorted())
            field(exportStereo)
            for (entry in entries.sortedBy { it.bankChar }) {
                field(sdFingerprint(entry.bankChar, entry.genreLabel, entry.pads, exportStereo))
                field(entry.engineTag)
                field(entry.seedHex)
                field(entry.suggestedBpm)
                field(entry.shapingConfig)
                field(entry.groovePattern ?: groovePattern)
                field(swingOverride.takeIf { entry.groovePattern == null })
                for (pad in entry.pads) {
                    field(pad.name)
                    field(pad.muteGroup)
                    field(pad.preserveRenderedAudio)
                    field(PadPatchStorage.encode(pad))
                }
            }
            batchExportId?.let { field(it) }
        })
        require(entries.map { it.bankChar }.distinct().size == entries.size) { "Duplicate bank in batch" }
        var total = 0
        val completed = mutableListOf<Char>()
        for (entry in entries) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val receiptKey = "local_batch_v1_${operation}_${entry.bankChar}"
            try {
                val saved = exportPrefs.getString(receiptKey, null)?.let { raw ->
                    runCatching { parseLocalBankReceipt(raw) }.getOrNull()
                }
                if (saved != null) {
                    if (publishedLocalBankMarker(treeUri, root, saved) != null) {
                        completed.add(entry.bankChar)
                        total += saved.wavCount
                        continue
                    }
                    localDocuments(treeUri, root).firstOrNull { it.name == localStageName(saved.token) }?.let { stage ->
                        check(stage.isDirectory && DocumentsContract.deleteDocument(resolver, stage.uri(treeUri))) {
                            "Cannot remove the incomplete staging folder"
                        }
                    }
                }
                val cleanGenre = com.dedanche.sp404companion.core.storage.PresetVaultFilter.stripDiacritics(entry.genreLabel)
                    .replace(SAFE_SEGMENT_REGEX, "").take(12).ifEmpty { "KIT" }
                val cleanEngine = com.dedanche.sp404companion.core.storage.PresetVaultFilter.stripDiacritics(entry.engineTag)
                    .replace(SAFE_SEGMENT_REGEX, "").take(8).ifEmpty { "KIT" }
                val cleanSeed = entry.seedHex.replace(SAFE_SEGMENT_REGEX, "").take(12).ifEmpty { "0000" }
                val prjPrefix = "PRJ%02d".format(Locale.ROOT, projectNum1Based)
                val folder = "${prjPrefix}_BANK_${entry.bankChar}_${cleanEngine}_${cleanGenre}_${cleanSeed}"
                val token = java.util.UUID.randomUUID().toString()
                var receipt = LocalBankReceipt(token)
                saveLocalBankReceipt(receiptKey, receipt)
                total += exportUnzippedToTreeUri(
                    treeUri = treeUri,
                    folderName = folder,
                    bankChar = entry.bankChar,
                    genreTag = "${entry.engineTag}_${entry.genreLabel}",
                    suggestedBpm = entry.suggestedBpm,
                    pads = entry.pads,
                    formats = formats,
                    engineTag = entry.engineTag,
                    exportStereo = exportStereo,
                    shapingConfig = entry.shapingConfig,
                    groovePattern = entry.groovePattern ?: groovePattern,
                    swingOverride = swingOverride.takeIf { entry.groovePattern == null },
                    batchToken = token,
                    beforePublish = { name, count, sizes, hashes ->
                        receipt = LocalBankReceipt(token, name, count, sizes, hashes)
                        saveLocalBankReceipt(receiptKey, receipt)
                    }
                )
                check(publishedLocalBankMarker(treeUri, root, receipt) != null) { "Cannot confirm the published folder" }
                completed.add(entry.bankChar)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val savedBanks = completed.joinToString(", ").ifEmpty { "none" }
                throw IllegalStateException("Bank ${entry.bankChar}: ${failure.message}. Published banks: $savedBanks.", failure)
            }
        }
        val markerUris = mutableListOf<Uri>()
        for (entry in entries) {
            val key = "local_batch_v1_${operation}_${entry.bankChar}"
            val rec = exportPrefs.getString(key, null)?.let { runCatching { parseLocalBankReceipt(it) }.getOrNull() }
            if (rec != null) {
                runCatching { publishedLocalBankMarker(treeUri, root, rec) }.getOrNull()?.let { markerUris.add(it) }
            }
        }
        val clearEdit = exportPrefs.edit()
        entries.forEach { clearEdit.remove("local_batch_v1_${operation}_${it.bankChar}") }
        check(clearEdit.commit()) { "Cannot clear completed folder export receipts" }
        markerUris.forEach { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
        return total
    }

    private data class LocalDocument(val id: String, val name: String, val isDirectory: Boolean, val size: Long?) {
        fun uri(tree: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
    }

    private data class LocalBankReceipt(
        val token: String,
        val finalName: String? = null,
        val wavCount: Int = 0,
        val sizes: Map<String, Long> = emptyMap(),
        val hashes: Map<String, String> = emptyMap()
    )

    private fun localStageName(token: String) = ".404boom_$token.part"
    private fun localReceiptMarker(token: String) = ".404boom_${token}_receipt.txt"

    private fun localDocuments(tree: Uri, parent: String): List<LocalDocument> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE)
        val cursor = appContext.contentResolver.query(uri, projection, null, null, null)
            ?: throw IllegalStateException("Cannot list the selected export directory")
        return cursor.use {
            val id = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val name = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mime = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val size = it.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            buildList {
                while (it.moveToNext()) {
                    val docId = it.getString(id) ?: continue
                    val docName = it.getString(name) ?: continue
                    add(LocalDocument(docId, docName,
                        it.getString(mime) == DocumentsContract.Document.MIME_TYPE_DIR,
                        if (size < 0 || it.isNull(size)) null else it.getLong(size)))
                }
            }
        }
    }

    private fun saveLocalBankReceipt(key: String, receipt: LocalBankReceipt) {
        val sizes = JSONObject()
        for ((path, size) in receipt.sizes) sizes.put(path, size)
        val record = JSONObject().put("token", receipt.token).put("name", receipt.finalName)
            .put("count", receipt.wavCount).put("sizes", sizes).put("hashes", JSONObject(receipt.hashes))
        check(exportPrefs.edit().putString(key, record.toString()).commit()) { "Cannot save the folder export receipt" }
    }

    private fun parseLocalBankReceipt(raw: String): LocalBankReceipt {
        val record = JSONObject(raw)
        val token = record.getString("token")
        require(java.util.UUID.fromString(token).toString() == token)
        val sizes = record.getJSONObject("sizes")
        val hashes = record.optJSONObject("hashes")
        return LocalBankReceipt(token, record.optString("name").ifEmpty { null }, record.getInt("count"),
            sizes.keys().asSequence().associateWith { sizes.getLong(it) },
            hashes?.let { json -> json.keys().asSequence().associateWith { json.getString(it) } }.orEmpty())
    }

    private suspend fun publishedLocalBankMarker(tree: Uri, root: String, receipt: LocalBankReceipt): Uri? {
        val expected = receipt.finalName ?: return null
        val folders = localDocuments(tree, root).filter { it.name == expected || it.name.startsWith("$expected (") }
        for (folder in folders.filter { it.isDirectory }) {
            val documents = localDocuments(tree, folder.id).associateBy { it.name }
            val marker = documents[localReceiptMarker(receipt.token)] ?: continue
            verifyPublishedLocalBank(tree, folder.name, documents, receipt.sizes, receipt.hashes)
            return marker.uri(tree)
        }
        check(folders.none { it.name == expected }) { "Cannot verify existing export folder $expected" }
        return null
    }

    private suspend fun verifyPublishedLocalBank(
        tree: Uri,
        folderName: String,
        documents: Map<String, LocalDocument>,
        sizes: Map<String, Long>,
        hashes: Map<String, String>
    ) {
        check(hashes.isNotEmpty() && hashes.keys == sizes.keys) {
            "Cannot verify the contents of export $folderName. Keep the source and choose a fresh destination."
        }
        val subdirectories = mutableMapOf<String, Map<String, LocalDocument>>()
        for ((relative, size) in sizes) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val parent = relative.substringBefore('/', "")
            val name = relative.substringAfterLast('/')
            val siblings = if (parent.isEmpty()) documents else subdirectories.getOrPut(parent) {
                val directory = checkNotNull(documents[parent]?.takeIf { it.isDirectory }) {
                    "Published folder changed: $folderName"
                }
                localDocuments(tree, directory.id).associateBy { it.name }
            }
            val file = siblings[name]
            check(file != null && !file.isDirectory && (file.size == null || file.size == size)) {
                "Published file changed: $folderName/$relative"
            }
            val actualHash = appContext.contentResolver.openInputStream(file.uri(tree))?.use(zipExporter::sha256Stream)
            check(actualHash == hashes.getValue(relative)) {
                "Published file contents changed: $folderName/$relative"
            }
        }
    }


    /**
     * Pulls an SP-404MKII SD card bank (`BANK1-01.SMP..BANK1-16.SMP` inside `/EXPORT/PROJECT_XX/SMPL`
     * or a selected folder) via Storage Access Framework and decodes `RFWV` audio into 16 [KitPad]s.
     */
    suspend fun pullProjectSmpBankFromTreeUri(treeUri: Uri, bankChar: Char, maxPcmBytes: Int): Sp404UsbBankExporter.PulledSmpBank {
        require(maxPcmBytes >= 0) { "Invalid PCM budget" }
        require(bankChar in 'A'..'J') { "Invalid bank: $bankChar" }
        val bankNum = (bankChar - 'A') + 1
        val resolver = appContext.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val foundFiles = HashMap<Int, Uri>(16)
        var bankDirectory: String? = null
        val padRegex = Regex("^BANK${bankNum}-(\\d{2})\\.SMP$", RegexOption.IGNORE_CASE)

        suspend fun scanDir(dirDocId: String, depth: Int) {
            kotlin.coroutines.coroutineContext.ensureActive()
            if (depth > 2) return
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
            resolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null, null, null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else continue
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (depth == 0 || name.equals("SMPL", ignoreCase = true)) {
                            scanDir(docId, depth + 1)
                        }
                    } else {
                        val match = padRegex.matchEntire(name)
                        if (match != null) {
                            val pad1 = match.groupValues[1].toIntOrNull()
                            if (pad1 != null && pad1 in 1..16) {
                                check(bankDirectory == null || bankDirectory == dirDocId) {
                                    "Bank found in multiple folders. Select one project's SMPL folder."
                                }
                                bankDirectory = dirDocId
                                val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                                check(foundFiles.putIfAbsent(pad1 - 1, uri) == null) { "Duplicate sample for $bankChar$pad1" }
                            }
                        }
                    }
                }
            }
        }

        scanDir(rootDocId, 0)

        val rejectedPads = mutableListOf<Int>()
        var remainingPcmBytes = maxPcmBytes
        val pads = (0 until 16).map { padIdx ->
            kotlin.coroutines.coroutineContext.ensureActive()
            val fileUri = foundFiles[padIdx]
            val bytes = fileUri?.let { uri ->
                try {
                    resolver.openInputStream(uri)?.use { stream ->
                        PcmStorageIo.readBoundedBytes(stream, 16 * 1024 * 1024)
                    }
                } catch (_: java.io.IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
            val parsed = bytes?.let {
                try {
                    Sp404UsbProtocol.parseRfwvSmp(it, remainingPcmBytes)
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
            if (parsed == null) {
                if (fileUri != null) rejectedPads.add(padIdx + 1)
                KitPad(padIndex = padIdx, name = "---", pcm = ShortArray(0))
            } else {
                val stereoPcm = parsed.pcm.takeIf { parsed.channels == 2 }
                val monoPcm = stereoPcm?.let { interleaved ->
                    ShortArray(interleaved.size / 2) { frame ->
                        ((interleaved[frame * 2].toInt() + interleaved[frame * 2 + 1].toInt()) / 2).toShort()
                    }
                } ?: parsed.pcm
                remainingPcmBytes -= (monoPcm.size + (stereoPcm?.size ?: 0)) * Short.SIZE_BYTES
                KitPad(
                    padIndex = padIdx,
                    name = "SP_${bankChar}%02d".format(Locale.ROOT, padIdx + 1),
                    pcm = monoPcm,
                    stereoPcm = stereoPcm
                )
            }
        }
        return Sp404UsbBankExporter.PulledSmpBank(pads, rejectedPads)
    }

    companion object {
        private val SAFE_SEGMENT_REGEX = Regex("[^A-Za-z0-9_-]")
    }
}
