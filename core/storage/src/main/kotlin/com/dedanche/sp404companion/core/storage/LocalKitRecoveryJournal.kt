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

    private class AudioCheck(val name: String, val allowEmpty: Boolean, val requireStereo: Boolean)

    private fun hasMainAudio(checks: List<AudioCheck>): Boolean = checks.all { check ->
        val pcm = File(kitDir, check.name)
        val bytes = pcm.length()
        val monoOk = pcm.isFile && bytes % 2L == 0L && (if (check.allowEmpty) bytes >= 0L else bytes > 0L)
        if (!monoOk) return@all false
        if (!check.requireStereo) return@all true
        val stereo = File(kitDir, check.name.removeSuffix(".pcm") + "_stereo.pcm")
        stereo.isFile && stereo.length() == bytes * 2L
    }

    private fun restorable(json: JSONObject) = json.has("collectorBanks") &&
        readManifestAudioChecks(json)?.let(::hasMainAudio) == true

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
        val oversized = stateFile.exists() && stateFile.length() > 16L * 1024 * 1024
        if (oversized) {
            val quarantine = File(filesDir, "sp404_ascii_state_oversized_${System.currentTimeMillis()}.json")
            if (runCatching { moveReplacing(stateFile, quarantine, replaceExisting = true) }.isSuccess) {
                warn("Quarantined oversized session manifest ${quarantine.name}")
            } else {
                check(stateFile.delete()) { "Cannot quarantine oversized session manifest" }
                warn("Deleted oversized session manifest ${stateFile.name}")
            }
        }
        val contents = if (!oversized && stateFile.exists()) stateFile.readBytes() else null
        val manifest = try {
            contents?.let { JSONObject(it.toString(Charsets.UTF_8)) } ?: JSONObject()
        } catch (_: JSONException) {
            null
        }
        check(oversized || expectedRevision == null || manifest?.optString("sessionRevision").orEmpty() == expectedRevision) {
            "Session changed in another window"
        }
        val checks = manifest?.let(::readManifestAudioChecks)
        val references = checks?.let { list ->
            buildSet {
                for (c in list) {
                    add(c.name)
                    add(c.name.removeSuffix(".pcm") + "_stereo.pcm")
                }
            }
        }
        val currentValid = contents != null && checks != null &&
            manifest?.has("collectorBanks") == true && hasMainAudio(checks)
        val archived = archivedAudioFiles()
        val diskFiles = if (kitDir.isDirectory) {
            checkNotNull(kitDir.listFiles()) { "Cannot list session audio for recovery" }
        } else {
            emptyArray<File>()
        }
        val diskAudio = diskFiles
            .filter { it.isFile && versionedPcm.matches(it.name) }
            .map { it.name }
        val recoveryAudio = if (references == null || (contents != null && !currentValid)) {
            if (archived != null) diskAudio.filter { it !in archived } else diskAudio
        } else if (archived != null) {
            diskAudio.filter { it !in references && it !in archived }
        } else {
            emptyList()
        }
        if (references == null || (contents != null && !currentValid) || recoveryAudio.isNotEmpty()) {
            archiveSessionManifest(contents ?: ByteArray(0), recoveryAudio.sorted())
        }
        if (currentValid) {
            PcmStorageIo.writeAtomicBytes(lastGood, requireNotNull(contents))
            return requireNotNull(manifest)
        }
        return readable(lastGood)?.takeIf(::restorable) ?: manifest ?: JSONObject()
    }

    private fun readManifestAudioChecks(manifest: JSONObject): List<AudioCheck>? = runCatching {
        buildList {
            fun collectPads(pads: JSONArray, allowEmptyArray: Boolean = false, allowZeroLength: Boolean = false) {
                if (allowEmptyArray && pads.length() == 0) return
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
                        add(AudioCheck(name, allowEmpty = allowZeroLength, requireStereo = record.optBoolean("stereo", false)))
                    }
                }
            }
            val enginePadKeys = StoredEngineDescriptors.all.map { it.storageKey } + "pads"
            for (key in enginePadKeys) {
                if (manifest.has(key)) collectPads(manifest.getJSONArray(key), allowEmptyArray = true, allowZeroLength = true)
            }
            if (manifest.has("collectorBanks")) {
                val banks = manifest.getJSONArray("collectorBanks")
                for (index in 0 until banks.length()) collectPads(banks.getJSONArray(index), allowZeroLength = false)
            }
            if (manifest.has("batchQueue")) {
                val queue = manifest.getJSONArray("batchQueue")
                val banks = mutableSetOf<Char>()
                for (index in 0 until queue.length()) {
                    val bank = queue.getJSONObject(index)
                    val letter = bank.getString("bank").singleOrNull()
                    check(letter != null && letter in 'A'..'J' && banks.add(letter))
                    collectPads(bank.getJSONArray("pads"), allowZeroLength = true)
                }
            }
        }
    }.getOrNull()

    private fun readManifestAudioReferences(manifest: JSONObject): Set<String>? =
        readManifestAudioChecks(manifest)?.let { checks ->
            buildSet {
                for (check in checks) {
                    add(check.name)
                    add(check.name.removeSuffix(".pcm") + "_stereo.pcm")
                }
            }
        }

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
