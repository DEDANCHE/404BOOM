package com.dedanche.sp404companion.core.storage

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Base64

/**
 * Preserves unreadable session manifests and orphaned versioned PCM files in content-addressed
 * recovery archives so failed writes or partial corruption never delete user audio.
 */
class LocalKitRecoveryJournal(
    private val filesDir: File,
    private val stateFile: File,
    private val kitDir: File,
    private val warn: (String) -> Unit = {}
) {
    val versionedPcm = Regex("audio_[0-9a-f-]{36}(_stereo)?[.]pcm")
    val versionedAudio = Regex("audio_[0-9a-f-]{36}(_stereo)?[.](pcm|f32)")
    private val recoveryArchiveName = Regex("sp404_ascii_recovery_[A-Za-z0-9_-]{43}[.]json")

    private fun recoveryArchives(): Array<File>? =
        filesDir.listFiles { file -> file.isFile && recoveryArchiveName.matches(file.name) }

    fun hasRecoveryArchive(): Boolean = recoveryArchives()?.isNotEmpty() == true

    private val lastGood = File(filesDir, "sp404_ascii_previous.json")

    private fun readable(file: File): JSONObject? = runCatching {
        if (!file.isFile || file.length() !in 2L..(16L * 1024 * 1024)) return null
        JSONObject(file.readText(Charsets.UTF_8))
    }.getOrNull()

    private fun hasMainAudio(names: Set<String>) = names.all { name ->
        name.endsWith("_stereo.pcm") || File(kitDir, name).let { pcm ->
            val bytes = pcm.length()
            bytes > 0L && bytes % 2L == 0L && pcm.isFile
        }
    }

    private fun restorable(json: JSONObject) = json.has("collectorBanks") &&
        readManifestAudioReferences(json)?.let(::hasMainAudio) == true

    var openedRevision: String? = null
        private set

    fun startupManifest(): JSONObject? {
        val current = readable(stateFile)
        // Track the disk generation even if the UI falls back to the previous kit.
        openedRevision = current?.optString("sessionRevision").orEmpty()
        if (current != null && restorable(current)) return current
        // Keep the partial restore path if neither complete generation survives.
        return readable(lastGood)?.takeIf(::restorable) ?: current
    }

    fun loadPreviousManifestForSave(expectedRevision: String? = null): JSONObject {
        check(stateFile.length() <= 16L * 1024 * 1024) { "Session manifest too large to back up safely" }
        val contents = if (stateFile.exists()) stateFile.readBytes() else null
        val manifest = try {
            contents?.let { JSONObject(it.toString(Charsets.UTF_8)) } ?: JSONObject()
        } catch (_: JSONException) {
            null
        }
        check(expectedRevision == null || manifest?.optString("sessionRevision").orEmpty() == expectedRevision) {
            "Session changed in another window"
        }
        val references = manifest?.let(::readManifestAudioReferences)
        val archived = archivedAudioFiles()
        val diskFiles = if (kitDir.isDirectory) {
            checkNotNull(kitDir.listFiles()) { "Cannot list session audio for recovery" }
        } else {
            emptyArray<File>()
        }
        val diskAudio = diskFiles
            .filter { it.isFile && versionedPcm.matches(it.name) }
            .map { it.name }
        val recoveryAudio = if (references == null) {
            diskAudio
        } else if (archived != null) {
            diskAudio.filter { it !in references && it !in archived }
        } else {
            emptyList()
        }
        if (references == null || recoveryAudio.isNotEmpty()) {
            archiveSessionManifest(contents ?: ByteArray(0), recoveryAudio.sorted())
        }
        if (contents != null && references != null && manifest?.has("collectorBanks") == true &&
            hasMainAudio(references)) {
            PcmStorageIo.writeAtomicBytes(lastGood, contents)
            return requireNotNull(manifest)
        }
        return readable(lastGood)?.takeIf(::restorable) ?: manifest ?: JSONObject()
    }

    private fun readManifestAudioReferences(manifest: JSONObject): Set<String>? = runCatching {
        buildSet {
            fun collectPads(pads: JSONArray, allowEmpty: Boolean = false) {
                if (allowEmpty && pads.length() == 0) return
                check(pads.length() == 16)
                val indices = mutableSetOf<Int>()
                for (index in 0 until pads.length()) {
                    val record = pads.getJSONObject(index)
                    val padIndex = record.optInt("index", index)
                    check(padIndex in 0..15 && indices.add(padIndex))
                    if (record.has("audioFile")) {
                        check(!record.optBoolean("empty", false))
                        val name = record.get("audioFile") as? String
                            ?: throw IllegalStateException("Invalid session audio reference")
                        check(versionedPcm.matches(name) && !name.endsWith("_stereo.pcm"))
                        add(name)
                        add(name.removeSuffix(".pcm") + "_stereo.pcm")
                    }
                }
            }
            val enginePadKeys = StoredEngineDescriptors.all.map { it.storageKey } + "pads"
            for (key in enginePadKeys) {
                if (manifest.has(key)) collectPads(manifest.getJSONArray(key), allowEmpty = true)
            }
            if (manifest.has("collectorBanks")) {
                val banks = manifest.getJSONArray("collectorBanks")
                for (index in 0 until banks.length()) collectPads(banks.getJSONArray(index))
            }
            if (manifest.has("batchQueue")) {
                val queue = manifest.getJSONArray("batchQueue")
                val banks = mutableSetOf<Char>()
                for (index in 0 until queue.length()) {
                    val bank = queue.getJSONObject(index)
                    val letter = bank.getString("bank").singleOrNull()
                    check(letter != null && letter in 'A'..'J' && banks.add(letter))
                    collectPads(bank.getJSONArray("pads"))
                }
            }
        }
    }.getOrNull()

    private fun archiveSessionManifest(contents: ByteArray, audio: List<String>) {
        val archive = JSONObject()
            .put("manifestBase64", Base64.getEncoder().encodeToString(contents))
            .put("audioFiles", JSONArray(audio))
            .toString()
        val digest = MessageDigest.getInstance("SHA-256").digest(archive.toByteArray(Charsets.UTF_8))
        val id = Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
        val archiveFile = File(filesDir, "sp404_ascii_recovery_$id.json")
        PcmStorageIo.writeAtomicText(archiveFile, archive)
        PcmStorageIo.syncDirectory(filesDir)
    }

    fun archivedAudioFiles(): Set<String>? {
        val archives = recoveryArchives() ?: return null
        val protectedFiles = if (lastGood.exists()) {
            readable(lastGood)?.let(::readManifestAudioReferences) ?: return null
        } else emptySet()
        return buildSet {
            addAll(protectedFiles)
            for (archive in archives) {
                runCatching {
                    val entries = JSONObject(archive.readText(Charsets.UTF_8)).getJSONArray("audioFiles")
                    val parsed = ArrayList<String>(entries.length())
                    for (index in 0 until entries.length()) {
                        val name = entries.getString(index)
                        check(versionedPcm.matches(name))
                        parsed.add(name)
                    }
                    addAll(parsed)
                }.onFailure {
                    warn("Audio cleanup suspended for unreadable recovery archive ${archive.name}")
                    return null
                }
            }
        }
    }

}
