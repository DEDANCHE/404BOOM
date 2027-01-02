package com.dedanche.sp404companion.core.storage

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Atomic ZIP backup export and revisioned import for [PresetVaultStorage].
 */
object PresetVaultZipBackup {
    private const val MAX_ZIP_ENTRY_BYTES = 4 * 1024 * 1024
    private const val MAX_ZIP_TOTAL_BYTES = 256 * 1024 * 1024
    private const val MAX_ZIP_ENTRIES = 4096
    private val VALID_ZIP_PCM_REGEX = Regex("^kit_[A-Za-z0-9_-]+/pad_(0[0-9]|1[0-5])(?:_stereo)?\\.(?:pcm|f32)$")

    private fun maxZipEntryBytes(name: String): Int =
        when {
            name.endsWith("_stereo.f32") -> 4 * MAX_ZIP_ENTRY_BYTES
            name.endsWith(".f32") -> 2 * MAX_ZIP_ENTRY_BYTES
            name.endsWith("_stereo.pcm") -> 2 * MAX_ZIP_ENTRY_BYTES
            else -> MAX_ZIP_ENTRY_BYTES
        }

    fun export(
        indexFile: File,
        kits: List<SavedUserKit>,
        audioFolder: (SavedUserKit) -> File?,
        openOutput: () -> OutputStream
    ): Int {
        val index = if (indexFile.isFile) JSONArray(indexFile.readText(Charsets.UTF_8)) else JSONArray()
        val kitsById = kits.associateBy { it.id }
        val entries = linkedMapOf<String, File>()
        val manifest = JSONArray()
        for (i in 0 until index.length()) {
            val record = index.getJSONObject(i)
            val kit = checkNotNull(kitsById[record.getString("id")])
            val folder = checkNotNull(audioFolder(kit))
            var stereoMask = 0
            var floatMonoMask = 0
            var floatStereoMask = 0
            for (pad in 0 until 16) {
                val mono = File(folder, "pad_%02d.pcm".format(Locale.ROOT, pad))
                check(mono.isFile && mono.length() % 2L == 0L) { "Invalid pad ${kit.id}/${mono.name}" }
                entries["${kit.id}/${mono.name}"] = mono
                val stereo = PcmStorageIo.stereoFile(mono)
                for (pcm in listOf(mono, stereo)) {
                    val f = PcmStorageIo.floatFile(pcm)
                    if (f.exists()) {
                        check(PcmStorageIo.validateFloatAudioStreaming(pcm))
                        entries["${kit.id}/${f.name}"] = f
                        if (pcm == mono) floatMonoMask = floatMonoMask or (1 shl pad)
                        else floatStereoMask = floatStereoMask or (1 shl pad)
                    }
                }
                if (stereo.exists()) {
                    check(stereo.isFile && stereo.length() == mono.length() * 2L) {
                        "Invalid stereo pad ${kit.id}/${stereo.name}"
                    }
                    entries["${kit.id}/${stereo.name}"] = stereo
                    stereoMask = stereoMask or (1 shl pad)
                }
            }
            check(kit.stereoMask == null || kit.stereoMask == stereoMask) {
                "Stereo files differ from the vault index for ${kit.id}"
            }
            record.put("stereoMask", stereoMask)
            record.put("floatMonoMask", floatMonoMask)
            record.put("floatStereoMask", floatStereoMask)
            manifest.put(record)
        }

        check(entries.size < MAX_ZIP_ENTRIES) { "Vault backup exceeds max entry count ($MAX_ZIP_ENTRIES)" }
        val indexBytes = manifest.toString().toByteArray(Charsets.UTF_8)
        check(indexBytes.size <= MAX_ZIP_ENTRY_BYTES) { "Vault backup index exceeds size limit" }
        for ((name, file) in entries) {
            check(file.length() <= maxZipEntryBytes(name)) { "Vault backup entry exceeds size limit: $name" }
        }
        check(indexBytes.size + entries.values.sumOf { it.length() } <= MAX_ZIP_TOTAL_BYTES) {
            "Vault backup exceeds total size limit"
        }

        ZipOutputStream(openOutput().buffered(64 * 1024)).use { zip ->
            zip.putNextEntry(ZipEntry("vault_index.json"))
            zip.write(indexBytes)
            zip.closeEntry()
            for ((name, file) in entries) {
                zip.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return kits.size
    }

    fun import(
        vaultDir: File,
        inputStream: InputStream,
        readIndex: () -> List<SavedUserKit>,
        resolveSafeKitDir: (String) -> File?,
        audioFolder: (SavedUserKit) -> File?,
        parseKit: (JSONObject, String, String, Int?, Boolean) -> SavedUserKit,
        readStereoMask: (JSONObject) -> Int?,
        writeIndex: (List<SavedUserKit>, () -> Unit) -> Unit
    ): Int {
        var importedIndexBytes: ByteArray? = null
        val stagingDir = File(vaultDir, ".import_staging_${UUID.randomUUID()}").apply {
            check(mkdirs()) { "Cannot create private vault staging directory" }
        }
        val stagingRootCanonical = stagingDir.canonicalPath
        val stagedFiles = mutableMapOf<String, File>()
        val unpublished = mutableListOf<File>()
        var totalUncompressedBytes = 0

        try {
            ZipInputStream(java.io.BufferedInputStream(inputStream, 64 * 1024)).use { zis ->
                var entryCount = 0
                val seenEntries = mutableSetOf<String>()
                var entry = zis.nextEntry
                while (entry != null) {
                    if (++entryCount > MAX_ZIP_ENTRIES) {
                        throw IllegalArgumentException("Vault backup exceeds max entry count ($MAX_ZIP_ENTRIES)")
                    }
                    val name = entry.name
                    if (entry.isDirectory) {
                        require(zis.read() == -1) { "Vault directory entry must be empty: $name" }
                    } else {
                        if (name.contains("..") || name.contains('\\')) {
                            throw IllegalArgumentException("Invalid vault backup entry path: $name")
                        }
                        if (!seenEntries.add(name)) {
                            throw IllegalArgumentException("Duplicate vault backup entry: $name")
                        }
                        val isIndex = name == "vault_index.json"
                        val isValidPcm = VALID_ZIP_PCM_REGEX.matches(name)
                        if (!isIndex && !isValidPcm) {
                            throw IllegalArgumentException("Unexpected vault backup entry: $name")
                        }
                        val remainingBudget = (MAX_ZIP_TOTAL_BYTES - totalUncompressedBytes).coerceAtLeast(0)
                        val maxForEntry = minOf(maxZipEntryBytes(name), remainingBudget)
                        if (isIndex) {
                            val bytes = PcmStorageIo.readBoundedBytes(zis, maxForEntry)
                                ?: throw IllegalArgumentException("Vault backup entry exceeds safety size limit: $name")
                            totalUncompressedBytes += bytes.size
                            importedIndexBytes = bytes
                        } else {
                            val stagedFile = File(stagingDir, name)
                            require(stagedFile.canonicalPath.startsWith(stagingRootCanonical + File.separator)) {
                                "Unsafe vault staging path: $name"
                            }
                            stagedFile.parentFile?.mkdirs()
                            val written = PcmStorageIo.copyBoundedToFile(zis, stagedFile, maxForEntry)
                                ?: throw IllegalArgumentException("Vault backup entry exceeds safety size limit: $name")
                            totalUncompressedBytes += written
                            stagedFiles[name] = stagedFile
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val rawJson = requireNotNull(importedIndexBytes) { "Missing vault backup index" }.toString(Charsets.UTF_8)
            val importedArr = JSONArray(rawJson)
            val originals = readIndex()
            val existing = originals.associateBy { it.id }.toMutableMap()
            val seen = mutableSetOf<String>()
            var addedCount = 0

            for (i in 0 until importedArr.length()) {
                val obj = requireNotNull(importedArr.optJSONObject(i)) { "Invalid kit record at index $i" }
                val id = obj.optString("id")
                require(seen.add(id)) { "Duplicate kit in backup" }
                val kitFolder = requireNotNull(resolveSafeKitDir(id)) { "Invalid kit ID: $id" }

                val declaredStereo = readStereoMask(obj)
                val previous = existing[id]
                val previousFolder = previous?.let(audioFolder)
                var stagedStereo = 0
                var retainedStereo = previous?.stereoMask ?: 0
                for (pad in 0 until 16) {
                    val stereoName = "pad_%02d_stereo.pcm".format(Locale.ROOT, pad)
                    if ("$id/$stereoName" in stagedFiles) stagedStereo = stagedStereo or (1 shl pad)
                    if (previousFolder != null && File(previousFolder, stereoName).isFile) {
                        retainedStereo = retainedStereo or (1 shl pad)
                    }
                }
                val complete = (declaredStereo == null || declaredStereo == stagedStereo) &&
                    (stagedStereo and retainedStereo) == retainedStereo &&
                    (0 until 16).all { pad ->
                        val path = "$id/pad_%02d.pcm".format(Locale.ROOT, pad)
                        val mono = stagedFiles[path]
                        val stereo = stagedFiles[path.removeSuffix(".pcm") + "_stereo.pcm"]
                        mono != null && mono.isFile && mono.length() % 2L == 0L &&
                            (stereo == null || stereo.length() == mono.length() * 2L)
                    }
                if (!complete) {
                    require(declaredStereo == null) { "Invalid backup or missing stereo audio for $id" }
                    continue
                }
                var floatMonoMask = 0
                var floatStereoMask = 0
                for (pad in 0 until 16) {
                    val mono = File(File(stagingDir, id), "pad_%02d.pcm".format(Locale.ROOT, pad))
                    if (PcmStorageIo.validateFloatAudioStreaming(mono)) floatMonoMask = floatMonoMask or (1 shl pad)
                    if (PcmStorageIo.validateFloatAudioStreaming(PcmStorageIo.stereoFile(mono))) floatStereoMask = floatStereoMask or (1 shl pad)
                }
                for ((key, actual) in listOf("floatMonoMask" to floatMonoMask, "floatStereoMask" to floatStereoMask)) {
                    require(!obj.has(key) || obj.getInt(key) == actual) { "Missing or unexpected Float32 audio for $id ($key)" }
                }
                val revision = "rev_${UUID.randomUUID()}"
                val destination = File(kitFolder, revision)
                check(kitFolder.isDirectory || kitFolder.mkdirs())
                runCatching {
                    moveReplacing(File(stagingDir, id), destination, replaceExisting = false)
                }.getOrElse { error ->
                    throw IllegalStateException("Cannot publish audio for $id", error)
                }
                unpublished.add(destination)
                PcmStorageIo.syncDirectory(destination)
                PcmStorageIo.syncDirectory(kitFolder)
                existing[id] = parseKit(obj, id, revision, stagedStereo, true)
                addedCount++
            }

            if (importedArr.length() > 0 && addedCount == 0) {
                throw IllegalArgumentException("No complete kits could be restored from backup")
            }
            PcmStorageIo.syncDirectory(vaultDir)
            writeIndex(existing.values.sortedByDescending { it.createdAtMs }) { unpublished.clear() }
            for (old in originals) {
                if (existing[old.id]?.audioRevision == old.audioRevision) continue
                val previous = audioFolder(old) ?: continue
                if (old.audioRevision.isNotEmpty()) previous.deleteRecursively()
                else previous.listFiles { f -> f.isFile && (f.name.endsWith(".pcm") || f.name.endsWith(".f32")) }?.forEach { it.delete() }
            }
            return addedCount
        } finally {
            unpublished.forEach {
                val parent = it.parentFile
                it.deleteRecursively()
                if (parent != null && parent.isDirectory && parent.list()?.isEmpty() == true) {
                    parent.delete()
                }
            }
            stagingDir.deleteRecursively()
        }
    }
}
