package com.dedanche.sp404companion.core.storage

import android.content.Context
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.Locale

data class SavedUserKit(
    val id: String,
    val name: String,
    val engineTag: String,      // VA, 808, FM, MDL, CHP, HYB
    val genreShort: String,
    val genreEnumName: String = "",
    val seedHex: String,
    val rootNote: Int,
    val scale: MusicalScale,
    val suggestedBpm: Int,
    val shareCode: String,
    val createdAtMs: Long,
    val padNames: List<String>,
    val padMuteGroups: List<Int>,
    val padLocked: List<Boolean>,
    val isFavorite: Boolean = false,
    val tags: List<String> = emptyList()
)

object PresetVaultFilter {
    fun buildDefaultTags(
        engineTag: String,
        genreShort: String,
        bpm: Int,
        scale: MusicalScale,
        extraTags: List<String> = emptyList()
    ): List<String> {
        val raw = mutableListOf<String>()
        raw.add(engineTag.uppercase(Locale.ROOT))
        genreShort.uppercase(Locale.ROOT)
            .split(Regex("[^A-Z0-9]+"))
            .filter { it.length >= 2 }
            .take(2)
            .forEach { raw.add(it) }
        raw.add("${bpm}BPM")
        raw.add(scale.name.substringBefore('_').uppercase(Locale.ROOT))
        extraTags.forEach { token ->
            val clean = token.trim().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9_-]"), "").take(16)
            if (clean.isNotEmpty()) raw.add(clean)
        }
        return raw.distinct().take(8)
    }

    fun filterKits(
        kits: List<SavedUserKit>,
        query: String,
        favoritesOnly: Boolean
    ): List<SavedUserKit> {
        val q = query.trim().uppercase(Locale.ROOT).removePrefix("#")
        return kits.filter { kit ->
            if (favoritesOnly && !kit.isFavorite) return@filter false
            if (q.isEmpty()) return@filter true
            kit.name.uppercase(Locale.ROOT).contains(q) ||
                kit.engineTag.uppercase(Locale.ROOT).contains(q) ||
                kit.genreShort.uppercase(Locale.ROOT).contains(q) ||
                kit.seedHex.uppercase(Locale.ROOT).contains(q) ||
                "${kit.suggestedBpm}BPM".contains(q) ||
                kit.tags.any { it.uppercase(Locale.ROOT).contains(q) }
        }.sortedWith(compareByDescending<SavedUserKit> { it.isFavorite }.thenByDescending { it.createdAtMs })
    }
}

data class DecodedKitShareCode(
    val engineTag: String,
    val genreName: String,
    val rootNote: Int,
    val scale: MusicalScale,
    val bpm: Int,
    val seedHex: String,
    val lockMask: Int
)

data class BatchBankEntry(
    val bankChar: Char,         // 'A'..'J'
    val engineTag: String,
    val genreLabel: String,
    val seedHex: String,
    val suggestedBpm: Int,
    val is808Kit: Boolean,
    val pads: List<KitPad>,
    val sourceCollectorBankIndex: Int? = null,
    val shapingConfig: com.dedanche.sp404companion.core.audio.KitShapingConfig? = null,
    val groovePattern: com.dedanche.sp404companion.core.audio.GroovePattern? = null
)

object KitShareCodec {
    private const val PREFIX = "SP404K1"

    fun encode(
        engineTag: String,
        genreEnumName: String,
        rootNote: Int,
        scale: MusicalScale,
        bpm: Int,
        seedHex: String,
        pads: List<PadSlotUi>
    ): String {
        var lockMask = 0
        pads.forEach { slot ->
            if (slot.isLocked && slot.index in 0..15) {
                lockMask = lockMask or (1 shl slot.index)
            }
        }
        val cleanEngine = engineTag.replace("|", "").replace("\r", "").replace("\n", "").trim()
        val cleanGenre = genreEnumName.replace("|", "").replace("\r", "").replace("\n", "").trim()
        val cleanSeed = seedHex.replace("|", "").replace("\r", "").replace("\n", "").trim()
        val keyName = Sub808Synth.noteName(rootNote)
        val maskHex = "%04X".format(Locale.ROOT, lockMask)
        return "$PREFIX|$cleanEngine|$cleanGenre|$keyName|${scale.name}|$bpm|$cleanSeed|$maskHex"
    }

    fun decode(raw: String): DecodedKitShareCode? {
        val clean = raw.trim()
        val parts = clean.split("|")
        if (parts.size < 7 || parts[0] != PREFIX) return null
        val engineTag = parts[1].uppercase(Locale.ROOT)
        if (engineTag !in setOf("VA", "808", "FM", "MDL", "CHP", "ADD", "CRD", "LAT", "PER", "SFX", "BNT", "PRC", "DRM", "BRS", "PLK", "STB", "AFR", "ASI", "HYB")) return null
        val genreName = parts[2].trim()
        val rootNote = parseKeyName(parts[3].trim()) ?: 36
        val scale = runCatching { MusicalScale.valueOf(parts[4].trim()) }.getOrElse { MusicalScale.NATURAL_MINOR }
        val bpm = parts[5].trim().toIntOrNull()?.coerceIn(40, 200) ?: 120
        val rawSeed = parts[6].trim().uppercase(Locale.ROOT).filter { it in '0'..'9' || it in 'A'..'F' }
        val seedHex = if (rawSeed.isEmpty()) "0404" else rawSeed.take(4).padStart(4, '0')
        val lockMask = (parts.getOrNull(7)?.trim()?.toIntOrNull(16) ?: 0) and 0xFFFF
        return DecodedKitShareCode(
            engineTag = engineTag,
            genreName = genreName,
            rootNote = rootNote,
            scale = scale,
            bpm = bpm,
            seedHex = seedHex,
            lockMask = lockMask
        )
    }

    private fun parseKeyName(token: String): Int? {
        for (note in 24..84) {
            if (Sub808Synth.noteName(note).equals(token, ignoreCase = true)) return note
        }
        return null
    }
}

class PresetVaultStorage(context: Context) {
    private val appContext = context.applicationContext
    private val vaultDir = File(appContext.filesDir, "user_vault").apply { mkdirs() }
    private val indexFile = File(vaultDir, "vault_index.json")
    private val ioLock = Any()

    companion object {
        private const val MAX_ZIP_ENTRY_BYTES = 4 * 1024 * 1024 // 4 MB per PCM / JSON entry
        private const val MAX_ZIP_TOTAL_BYTES = 128 * 1024 * 1024 // 128 MB total uncompressed
        private val VALID_KIT_ID_REGEX = Regex("^kit_[A-Za-z0-9_-]+$")
        private val VALID_ZIP_PCM_REGEX = Regex("^kit_[A-Za-z0-9_-]+/pad_(0[0-9]|1[0-5])\\.pcm$")
    }

    private fun resolveSafeKitDir(kitId: String): File? {
        if (!VALID_KIT_ID_REGEX.matches(kitId)) return null
        val vaultCanonical = runCatching { vaultDir.canonicalFile }.getOrNull() ?: return null
        val target = File(vaultDir, kitId)
        val targetCanonical = runCatching { target.canonicalFile }.getOrNull() ?: return null
        return if (targetCanonical.parentFile == vaultCanonical) target else null
    }

    private var cachedIndex: List<SavedUserKit>? = null

    fun listKits(): List<SavedUserKit> = synchronized(ioLock) {
        cachedIndex?.let { return@synchronized it }
        if (!indexFile.exists()) {
            cachedIndex = emptyList()
            return emptyList()
        }
        return runCatching {
            val arr = JSONArray(indexFile.readText(Charsets.UTF_8))
            val out = ArrayList<SavedUserKit>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                runCatching {
                    val id = obj.getString("id")
                    if (VALID_KIT_ID_REGEX.matches(id)) {
                        val namesArr = obj.optJSONArray("padNames") ?: JSONArray()
                        val mutesArr = obj.optJSONArray("padMuteGroups") ?: JSONArray()
                        val locksArr = obj.optJSONArray("padLocked") ?: JSONArray()
                        val names = (0 until 16).map { idx -> namesArr.optString(idx, "PAD %02d".format(Locale.ROOT, idx + 1)) }
                        val mutes = (0 until 16).map { idx -> mutesArr.optInt(idx, 0) }
                        val locks = (0 until 16).map { idx -> locksArr.optBoolean(idx, false) }
                        val tagsArr = obj.optJSONArray("tags")
                        val engineTag = obj.optString("engineTag", "VA")
                        val genreShort = obj.optString("genreShort", "CUSTOM")
                        val scale = runCatching { MusicalScale.valueOf(obj.optString("scale")) }.getOrElse { MusicalScale.NATURAL_MINOR }
                        val bpm = obj.optInt("suggestedBpm", 120).coerceIn(60, 200)
                        val tags = if (tagsArr != null) {
                            (0 until tagsArr.length()).mapNotNull { tIdx ->
                                tagsArr.optString(tIdx).takeIf { it.isNotBlank() }
                            }
                        } else {
                            PresetVaultFilter.buildDefaultTags(engineTag, genreShort, bpm, scale)
                        }
                        out.add(
                            SavedUserKit(
                                id = id,
                                name = obj.optString("name", "USER KIT"),
                                engineTag = engineTag,
                                genreShort = genreShort,
                                genreEnumName = obj.optString("genreEnumName", ""),
                                seedHex = obj.optString("seedHex", "0404"),
                                rootNote = obj.optInt("rootNote", 36).coerceIn(36, 47),
                                scale = scale,
                                suggestedBpm = bpm,
                                shareCode = obj.optString("shareCode", ""),
                                createdAtMs = obj.optLong("createdAtMs", 0L),
                                padNames = names,
                                padMuteGroups = mutes,
                                padLocked = locks,
                                isFavorite = obj.optBoolean("isFavorite", false),
                                tags = tags
                            )
                        )
                    }
                }
            }
            val sorted = out.sortedByDescending { it.createdAtMs }
            cachedIndex = sorted
            sorted
        }.getOrElse { emptyList() }
    }

    fun saveKit(
        name: String,
        engineTag: String,
        genreShort: String,
        genreEnumName: String = "",
        seedHex: String,
        rootNote: Int,
        scale: MusicalScale,
        suggestedBpm: Int,
        shareCode: String,
        pads: List<PadSlotUi>,
        tags: List<String> = emptyList(),
        isFavorite: Boolean = false
    ): SavedUserKit? = synchronized(ioLock) {
        if (pads.size != 16) return null
        return runCatching {
            val baseId = "kit_${System.currentTimeMillis()}_${seedHex}"
            var id = baseId
            var suffix = 1
            while (File(vaultDir, id).exists()) {
                id = "${baseId}_${suffix++}"
            }
            val kitFolder = resolveSafeKitDir(id)?.apply { mkdirs() } ?: return null
            val namesArr = JSONArray()
            val mutesArr = JSONArray()
            val locksArr = JSONArray()

            pads.forEach { slot ->
                val pcmFile = File(kitFolder, "pad_%02d.pcm".format(Locale.ROOT, slot.index))
                PcmStorageIo.writeShortArrayLE(pcmFile, slot.kitPad.pcm)
                namesArr.put(slot.kitPad.name)
                mutesArr.put(slot.kitPad.muteGroup)
                locksArr.put(slot.isLocked)
            }

            val resolvedTags = PresetVaultFilter.buildDefaultTags(
                engineTag = engineTag,
                genreShort = genreShort,
                bpm = suggestedBpm,
                scale = scale,
                extraTags = tags
            )

            val entry = SavedUserKit(
                id = id,
                name = name.trim().ifEmpty { "${engineTag}_${genreShort}_$seedHex" }.take(28),
                engineTag = engineTag,
                genreShort = genreShort,
                genreEnumName = genreEnumName,
                seedHex = seedHex,
                rootNote = rootNote,
                scale = scale,
                suggestedBpm = suggestedBpm,
                shareCode = shareCode,
                createdAtMs = System.currentTimeMillis(),
                padNames = (0 until 16).map { namesArr.getString(it) },
                padMuteGroups = (0 until 16).map { mutesArr.getInt(it) },
                padLocked = (0 until 16).map { locksArr.getBoolean(it) },
                isFavorite = isFavorite,
                tags = resolvedTags
            )

            val existing = listKits().filter { it.id != id }
            writeIndex(listOf(entry) + existing)
            entry
        }.getOrNull()
    }

    fun toggleFavorite(kitId: String): SavedUserKit? = synchronized(ioLock) {
        val current = listKits()
        var updatedEntry: SavedUserKit? = null
        val updated = current.map { k ->
            if (k.id == kitId) {
                k.copy(isFavorite = !k.isFavorite).also { updatedEntry = it }
            } else k
        }
        if (updatedEntry != null) {
            writeIndex(updated)
        }
        updatedEntry
    }

    fun updateKitTags(kitId: String, extraTags: List<String>): SavedUserKit? = synchronized(ioLock) {
        val current = listKits()
        var updatedEntry: SavedUserKit? = null
        val updated = current.map { k ->
            if (k.id == kitId) {
                val merged = PresetVaultFilter.buildDefaultTags(k.engineTag, k.genreShort, k.suggestedBpm, k.scale, extraTags)
                k.copy(tags = merged).also { updatedEntry = it }
            } else k
        }
        if (updatedEntry != null) {
            writeIndex(updated)
        }
        updatedEntry
    }

    fun loadKitPads(kit: SavedUserKit): List<PadSlotUi>? = synchronized(ioLock) {
        val kitFolder = resolveSafeKitDir(kit.id) ?: return null
        if (!kitFolder.exists()) return null
        return runCatching {
            val out = ArrayList<PadSlotUi>(16)
            for (i in 0 until 16) {
                val pcmFile = File(kitFolder, "pad_%02d.pcm".format(Locale.ROOT, i))
                val pcm = PcmStorageIo.readShortArrayLE(pcmFile) ?: return null
                val pad = KitPad(
                    padIndex = i,
                    name = kit.padNames.getOrElse(i) { "PAD %02d".format(Locale.ROOT, i + 1) },
                    pcm = pcm,
                    muteGroup = kit.padMuteGroups.getOrElse(i) { 0 }
                )
                out.add(PadSlotUi(index = i, kitPad = pad, isLocked = kit.padLocked.getOrElse(i) { false }))
            }
            out
        }.getOrNull()
    }

    fun deleteKit(kitId: String) = synchronized(ioLock) {
        runCatching {
            resolveSafeKitDir(kitId)?.deleteRecursively()
            val remaining = listKits().filter { it.id != kitId }
            writeIndex(remaining)
        }
    }

    fun exportVaultToZip(outputStream: OutputStream): Int = synchronized(ioLock) {
        val kits = listKits()
        ZipOutputStream(outputStream).use { zip ->
            val idxBytes = if (indexFile.exists()) indexFile.readBytes() else "[]".toByteArray(Charsets.UTF_8)
            zip.putNextEntry(ZipEntry("vault_index.json"))
            zip.write(idxBytes)
            zip.closeEntry()

            for (kit in kits) {
                val kitFolder = resolveSafeKitDir(kit.id) ?: continue
                if (kitFolder.exists()) {
                    for (i in 0 until 16) {
                        val pcmFile = File(kitFolder, "pad_%02d.pcm".format(Locale.ROOT, i))
                        if (pcmFile.exists()) {
                            zip.putNextEntry(ZipEntry("${kit.id}/pad_%02d.pcm".format(Locale.ROOT, i)))
                            zip.write(pcmFile.readBytes())
                            zip.closeEntry()
                        }
                    }
                }
            }
        }
        kits.size
    }

    fun importVaultFromZip(inputStream: InputStream): Int = synchronized(ioLock) {
        var importedIndexBytes: ByteArray? = null
        val stagingDir = File(vaultDir, ".import_staging_${System.nanoTime()}").apply { mkdirs() }
        val stagingRootCanonical = stagingDir.canonicalPath
        val stagedFiles = mutableMapOf<String, File>()
        var totalUncompressedBytes = 0

        try {
            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && !name.contains("..") && !name.contains('\\')) {
                        val isIndex = name == "vault_index.json"
                        val isValidPcm = VALID_ZIP_PCM_REGEX.matches(name)
                        if (isIndex || isValidPcm) {
                            val remainingBudget = (MAX_ZIP_TOTAL_BYTES - totalUncompressedBytes).coerceAtLeast(0)
                            val maxForEntry = minOf(MAX_ZIP_ENTRY_BYTES, remainingBudget)
                            val bytes = PcmStorageIo.readBoundedBytes(zis, maxForEntry)
                                ?: throw IllegalArgumentException("Vault backup entry exceeds safety size limit: $name")
                            totalUncompressedBytes += bytes.size
                            if (isIndex) {
                                importedIndexBytes = bytes
                            } else {
                                val stagedFile = File(stagingDir, name)
                                if (stagedFile.canonicalPath.startsWith(stagingRootCanonical + File.separator)) {
                                    stagedFile.parentFile?.mkdirs()
                                    stagedFile.writeBytes(bytes)
                                    stagedFiles[name] = stagedFile
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val rawJson = importedIndexBytes?.toString(Charsets.UTF_8) ?: return@synchronized 0
            val importedArr = JSONArray(rawJson)
            val existing = listKits().associateBy { it.id }.toMutableMap()
            var addedCount = 0

            for (i in 0 until importedArr.length()) {
                val obj = importedArr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val kitFolder = resolveSafeKitDir(id) ?: continue

                val pendingPads = Array<File?>(16) { null }
                var allPadsOk = true
                for (p in 0 until 16) {
                    val rel = "$id/pad_%02d.pcm".format(Locale.ROOT, p)
                    val stagedPad = stagedFiles[rel]
                    if (stagedPad != null && stagedPad.length() > 0L && stagedPad.length() % 2L == 0L) {
                        pendingPads[p] = stagedPad
                    } else {
                        val existingPad = File(kitFolder, "pad_%02d.pcm".format(Locale.ROOT, p))
                        if (!existingPad.exists() || existingPad.length() <= 0L || existingPad.length() % 2L != 0L) {
                            allPadsOk = false
                            break
                        }
                    }
                }
                if (!allPadsOk) {
                    continue
                }
                val folderCreated = !kitFolder.exists()
                kitFolder.mkdirs()
                val movedAll = runCatching {
                    for (p in 0 until 16) {
                        val stagedPad = pendingPads[p] ?: continue
                        val targetPad = File(kitFolder, "pad_%02d.pcm".format(Locale.ROOT, p))
                        if (!stagedPad.renameTo(targetPad)) {
                            stagedPad.copyTo(targetPad, overwrite = true)
                        }
                    }
                }.isSuccess
                if (!movedAll) {
                    if (folderCreated) kitFolder.deleteRecursively()
                    continue
                }
                val namesArr = obj.optJSONArray("padNames") ?: JSONArray()
                val mutesArr = obj.optJSONArray("padMuteGroups") ?: JSONArray()
                val locksArr = obj.optJSONArray("padLocked") ?: JSONArray()
                val tagsArr = obj.optJSONArray("tags")
                val engTag = obj.optString("engineTag", "VA")
                val gShort = obj.optString("genreShort", "CUSTOM")
                val sc = runCatching { MusicalScale.valueOf(obj.optString("scale")) }.getOrElse { MusicalScale.NATURAL_MINOR }
                val bpm = obj.optInt("suggestedBpm", 120).coerceIn(60, 200)
                val restoredTags = if (tagsArr != null) {
                    (0 until tagsArr.length()).mapNotNull { tIdx ->
                        tagsArr.optString(tIdx).takeIf { it.isNotBlank() }
                    }
                } else {
                    PresetVaultFilter.buildDefaultTags(engTag, gShort, bpm, sc)
                }
                existing[id] = SavedUserKit(
                    id = id,
                    name = obj.optString("name", "IMPORTED KIT").take(28),
                    engineTag = engTag,
                    genreShort = gShort,
                    genreEnumName = obj.optString("genreEnumName", ""),
                    seedHex = obj.optString("seedHex", "0404"),
                    rootNote = obj.optInt("rootNote", 36).coerceIn(36, 47),
                    scale = sc,
                    suggestedBpm = bpm,
                    shareCode = obj.optString("shareCode", ""),
                    createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                    padNames = (0 until 16).map { idx -> namesArr.optString(idx, "PAD %02d".format(Locale.ROOT, idx + 1)) },
                    padMuteGroups = (0 until 16).map { idx -> mutesArr.optInt(idx, 0) },
                    padLocked = (0 until 16).map { idx -> locksArr.optBoolean(idx, false) },
                    isFavorite = obj.optBoolean("isFavorite", false),
                    tags = restoredTags
                )
                addedCount++
            }

            writeIndex(existing.values.sortedByDescending { it.createdAtMs })
            addedCount
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    private fun writeIndex(kits: List<SavedUserKit>) {
        val arr = JSONArray()
        kits.forEach { k ->
            val namesArr = JSONArray().apply { k.padNames.forEach { put(it) } }
            val mutesArr = JSONArray().apply { k.padMuteGroups.forEach { put(it) } }
            val locksArr = JSONArray().apply { k.padLocked.forEach { put(it) } }
            arr.put(
                JSONObject().apply {
                    put("id", k.id)
                    put("name", k.name)
                    put("engineTag", k.engineTag)
                    put("genreShort", k.genreShort)
                    put("genreEnumName", k.genreEnumName)
                    put("seedHex", k.seedHex)
                    put("rootNote", k.rootNote)
                    put("scale", k.scale.name)
                    put("suggestedBpm", k.suggestedBpm)
                    put("shareCode", k.shareCode)
                    put("createdAtMs", k.createdAtMs)
                    put("padNames", namesArr)
                    put("padMuteGroups", mutesArr)
                    put("padLocked", locksArr)
                    put("isFavorite", k.isFavorite)
                    put("tags", JSONArray().apply { k.tags.forEach { put(it) } })
                }
            )
        }
        val tmp = File(vaultDir, "vault_index.json.tmp")
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(indexFile)) {
            indexFile.writeText(arr.toString(), Charsets.UTF_8)
            tmp.delete()
        }
        cachedIndex = kits
    }
}
