package com.dedanche.sp404companion.core.storage

import android.content.Context
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.GrooveTempo
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

class PresetVaultStorage internal constructor(private val vaultDir: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "user_vault"))

    init {
        check(vaultDir.isDirectory || vaultDir.mkdirs())
    }

    private val indexFile = File(vaultDir, "vault_index.json")
    private val ioLock = dirLocks.computeIfAbsent(runCatching { vaultDir.canonicalPath }.getOrDefault(vaultDir.absolutePath)) { Any() }

    companion object {
        private val dirLocks = java.util.concurrent.ConcurrentHashMap<String, Any>()
        private val VALID_KIT_ID_REGEX = Regex("^kit_[A-Za-z0-9_-]+$")
        private val VALID_REV_REGEX = Regex("^rev_[0-9a-f-]{36}$")
        private val SAFE_SEED_REGEX = Regex("[^A-Za-z0-9_-]")
    }

    init {
        cleanupOrphanStagingAndRevisions()
    }

    private fun cleanupOrphanStagingAndRevisions() {
        runCatching {
            synchronized(ioLock) {
                vaultDir.listFiles { f -> f.isDirectory && f.name.startsWith(".import_staging_") }
                    ?.forEach { it.deleteRecursively() }
                val activeById = runCatching { readIndex() }.getOrNull()?.associateBy { it.id } ?: return
                vaultDir.listFiles { f -> f.isDirectory && VALID_KIT_ID_REGEX.matches(f.name) }?.forEach { kitFolder ->
                    val kit = activeById[kitFolder.name] ?: return@forEach
                    kitFolder.listFiles { sub -> sub.isDirectory && VALID_REV_REGEX.matches(sub.name) && sub.name != kit.audioRevision }
                        ?.forEach { it.deleteRecursively() }
                }
            }
        }
    }

    private fun resolveSafeKitDir(kitId: String): File? {
        if (!VALID_KIT_ID_REGEX.matches(kitId)) return null
        val vaultCanonical = runCatching { vaultDir.canonicalFile }.getOrNull() ?: return null
        val target = File(vaultDir, kitId)
        val targetCanonical = runCatching { target.canonicalFile }.getOrNull() ?: return null
        return if (targetCanonical.parentFile == vaultCanonical && targetCanonical.name == kitId) target else null
    }

    private fun audioFolder(kit: SavedUserKit): File? {
        val root = resolveSafeKitDir(kit.id) ?: return null
        if (kit.audioRevision.isEmpty()) return root
        if (!VALID_REV_REGEX.matches(kit.audioRevision)) return null
        val revision = File(root, kit.audioRevision)
        val canonical = runCatching { revision.canonicalFile }.getOrNull() ?: return null
        return revision.takeIf { canonical.parentFile == root.canonicalFile && canonical.name == kit.audioRevision }
    }

    private var cachedIndex: List<SavedUserKit>? = null
    private var cachedIndexLastModified: Long = -1L
    private var cachedIndexLength: Long = -1L

    fun listKits(): List<SavedUserKit> = synchronized(ioLock) {
        runCatching { readIndex() }.getOrElse { cachedIndex.orEmpty() }
    }

    private fun parseSavedUserKit(
        obj: JSONObject,
        id: String,
        audioRevision: String,
        stereoMask: Int?,
        forImport: Boolean
    ): SavedUserKit {
        val namesArr = obj.optJSONArray("padNames") ?: JSONArray()
        val mutesArr = obj.optJSONArray("padMuteGroups") ?: JSONArray()
        val locksArr = obj.optJSONArray("padLocked") ?: JSONArray()
        val tagsArr = obj.optJSONArray("tags")
        val engineTag = obj.optString("engineTag", "VA")
        val genreShort = obj.optString("genreShort", "CUSTOM")
        val scale = runCatching { MusicalScale.valueOf(obj.optString("scale")) }.getOrElse { MusicalScale.NATURAL_MINOR }
        val bpm = GrooveTempo.clamp(obj.optInt("suggestedBpm", 120))
        val tags = if (tagsArr != null) {
            (0 until tagsArr.length()).mapNotNull { tIdx ->
                tagsArr.optString(tIdx).takeIf { it.isNotBlank() }
            }
        } else {
            PresetVaultFilter.buildDefaultTags(engineTag, genreShort, bpm, scale)
        }
        val rawName = obj.optString("name", if (forImport) "IMPORTED KIT" else "USER KIT")
        return SavedUserKit(
            id = id,
            name = if (forImport) rawName.take(28) else rawName,
            engineTag = engineTag,
            genreShort = genreShort,
            genreEnumName = obj.optString("genreEnumName", ""),
            seedHex = obj.optString("seedHex", "0404"),
            rootNote = obj.optInt("rootNote", 36).coerceIn(24, 84),
            scale = scale,
            suggestedBpm = bpm,
            shareCode = obj.optString("shareCode", ""),
            createdAtMs = obj.optLong("createdAtMs", if (forImport) System.currentTimeMillis() else 0L),
            padNames = (0 until 16).map { idx -> namesArr.optString(idx, "PAD %02d".format(Locale.ROOT, idx + 1)) },
            padMuteGroups = (0 until 16).map { idx -> mutesArr.optInt(idx, 0).coerceIn(0, 10) },
            padLocked = (0 until 16).map { idx -> locksArr.optBoolean(idx, false) },
            isFavorite = obj.optBoolean("isFavorite", false),
            tags = tags,
            audioRevision = audioRevision,
            padPatches = readPadPatches(obj),
            stereoMask = stereoMask
        )
    }

    private fun readIndex(): List<SavedUserKit> {
        if (!indexFile.exists()) {
            cachedIndex = emptyList()
            cachedIndexLastModified = -1L
            cachedIndexLength = -1L
            return emptyList()
        }
        val lm = indexFile.lastModified()
        val len = indexFile.length()
        cachedIndex?.let { if (lm == cachedIndexLastModified && len == cachedIndexLength) return it }
        return runCatching {
            val arr = JSONArray(indexFile.readText(Charsets.UTF_8))
            val out = ArrayList<SavedUserKit>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                runCatching {
                    val id = obj.getString("id")
                    if (VALID_KIT_ID_REGEX.matches(id)) {
                        out.add(parseSavedUserKit(obj, id, obj.optString("audioRevision"), readStereoMask(obj), forImport = false))
                    }
                }
            }
            check(out.size == arr.length() && out.map { it.id }.toSet().size == out.size) {
                "Vault index contains invalid or duplicate kit records"
            }
            val sorted = out.sortedByDescending { it.createdAtMs }
            cachedIndex = sorted
            cachedIndexLastModified = indexFile.lastModified()
            cachedIndexLength = indexFile.length()
            sorted
        }.getOrElse { throw IllegalStateException("Vault index is unreadable", it) }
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
        var createdKitFolder: File? = null
        return runCatching {
            val existing = readIndex()
            val existingIds = existing.map { it.id }.toHashSet()
            val safeSeed = seedHex.replace(SAFE_SEED_REGEX, "").ifEmpty { "0404" }
            val baseId = "kit_${System.currentTimeMillis()}_${safeSeed}"
            var id = baseId
            var suffix = 1
            while (id in existingIds || File(vaultDir, id).exists()) {
                id = "${baseId}_${suffix++}"
            }
            val kitFolder = resolveSafeKitDir(id) ?: return null
            check(kitFolder.mkdir()) { "Cannot create kit directory" }
            createdKitFolder = kitFolder
            val namesArr = JSONArray()
            val mutesArr = JSONArray()
            val locksArr = JSONArray()
            var stereoMask = 0

            val sortedPads = pads.sortedBy { it.index }
            sortedPads.forEachIndexed { index, slot ->
                require(slot.index == index)
                val pcmFile = File(kitFolder, "pad_%02d.pcm".format(Locale.ROOT, slot.index))
                PcmStorageIo.writeNewSessionPcm(pcmFile, slot.kitPad.pcm)
                slot.kitPad.storedMonoFloat()?.let { PcmStorageIo.writeNewSessionFloat(pcmFile, it) }
                slot.kitPad.stereoPcm?.let { stereo ->
                    require(stereo.size.toLong() == slot.kitPad.pcm.size * 2L)
                    PcmStorageIo.writeNewSessionPcm(PcmStorageIo.stereoFile(pcmFile), stereo)
                    slot.kitPad.storedStereoFloat()?.let { PcmStorageIo.writeNewSessionFloat(PcmStorageIo.stereoFile(pcmFile), it) }
                    stereoMask = stereoMask or (1 shl index)
                }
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
                tags = resolvedTags,
                padPatches = sortedPads.map { PadPatchStorage.encode(it.kitPad) },
                stereoMask = stereoMask
            )

            PcmStorageIo.syncDirectory(kitFolder)
            PcmStorageIo.syncDirectory(vaultDir)
            writeIndex(listOf(entry) + existing) { createdKitFolder = null }
            entry
        }.onFailure {
            createdKitFolder?.deleteRecursively()
        }.getOrNull()
    }

    fun toggleFavorite(kitId: String): SavedUserKit? = synchronized(ioLock) {
        runCatching {
            val current = readIndex()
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
        }.getOrNull()
    }

    fun updateKitTags(kitId: String, extraTags: List<String>): SavedUserKit? = synchronized(ioLock) {
        runCatching {
            val current = readIndex()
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
        }.getOrNull()
    }

    fun loadKitPads(kit: SavedUserKit): List<PadSlotUi>? = synchronized(ioLock) {
        return runCatching {
            val current = readIndex().firstOrNull { it.id == kit.id } ?: return@runCatching null
            val kitFolder = audioFolder(current) ?: return@runCatching null
            if (!kitFolder.exists()) return@runCatching null
            val out = ArrayList<PadSlotUi>(16)
            for (i in 0 until 16) {
                val pcmFile = File(kitFolder, "pad_%02d.pcm".format(Locale.ROOT, i))
                val pcm = PcmStorageIo.readShortArrayLE(pcmFile) ?: return@runCatching null
                val stereo = PcmStorageIo.readStereo(pcmFile, pcm.size)
                check(((current.stereoMask ?: 0) and (1 shl i)) == 0 || stereo != null) {
                    "Missing or unreadable stereo pad ${current.id}/${i + 1}"
                }
                var pad = KitPad(
                    padIndex = i,
                    name = current.padNames.getOrElse(i) { "PAD %02d".format(Locale.ROOT, i + 1) },
                    pcm = pcm,
                    preserveRenderedAudio = true,
                    stereoPcm = stereo,
                    muteGroup = current.padMuteGroups.getOrElse(i) { 0 }
                )
                runCatching { PcmStorageIo.readFloatAudio(pcmFile) }.getOrNull()?.let { pad = pad.withFloatAudio(it) }
                if (stereo != null) {
                    runCatching { PcmStorageIo.readFloatAudio(PcmStorageIo.stereoFile(pcmFile)) }.getOrNull()
                        ?.let { pad = pad.withStereoFloatAudio(it) }
                }
                out.add(
                    PadSlotUi(
                        index = i,
                        kitPad = PadPatchStorage.restore(pad, current.padPatches.getOrNull(i)),
                        isLocked = current.padLocked.getOrElse(i) { false }
                    )
                )
            }
            out
        }.getOrNull()
    }

    fun deleteKit(kitId: String) = synchronized(ioLock) {
        runCatching {
            val remaining = readIndex().filter { it.id != kitId }
            writeIndex(remaining)
            resolveSafeKitDir(kitId)?.deleteRecursively()
            Unit
        }
    }

    fun exportVaultToZip(outputStream: OutputStream): Int = exportVaultToZip { outputStream }

    fun exportVaultToZip(openOutput: () -> OutputStream): Int = synchronized(ioLock) {
        PresetVaultZipBackup.export(indexFile, readIndex(), ::audioFolder, openOutput)
    }

    fun importVaultFromZip(inputStream: InputStream): Int = synchronized(ioLock) {
        PresetVaultZipBackup.import(
            vaultDir = vaultDir,
            inputStream = inputStream,
            readIndex = ::readIndex,
            resolveSafeKitDir = ::resolveSafeKitDir,
            audioFolder = ::audioFolder,
            parseKit = ::parseSavedUserKit,
            readStereoMask = ::readStereoMask,
            writeIndex = ::writeIndex
        )
    }

    private fun readStereoMask(record: JSONObject): Int? {
        if (!record.has("stereoMask")) return null
        val mask = record.getInt("stereoMask")
        require(mask in 0..0xFFFF) { "Invalid stereo mask for ${record.optString("id")}" }
        return mask
    }

    private fun readPadPatches(obj: JSONObject): List<String?> {
        val patches = obj.optJSONArray("padPatches") ?: return emptyList()
        return List(16) { index -> if (patches.isNull(index)) null else patches.optString(index) }
    }

    private fun writeIndex(kits: List<SavedUserKit>, onReplaced: () -> Unit = {}) {
        val arr = JSONArray()
        kits.forEach { k ->
            val namesArr = JSONArray().apply { k.padNames.forEach { put(it) } }
            val mutesArr = JSONArray().apply { k.padMuteGroups.forEach { put(it) } }
            val locksArr = JSONArray().apply { k.padLocked.forEach { put(it) } }
            arr.put(
                JSONObject().apply {
                    put("id", k.id)
                    put("audioRevision", k.audioRevision)
                    k.stereoMask?.let { put("stereoMask", it) }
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
                    if (k.padPatches.any { it != null }) {
                        put("padPatches", JSONArray(k.padPatches.map { it ?: JSONObject.NULL }))
                    }
                    put("isFavorite", k.isFavorite)
                    put("tags", JSONArray().apply { k.tags.forEach { put(it) } })
                }
            )
        }
        PcmStorageIo.writeAtomicText(indexFile, arr.toString())
        onReplaced()
        cachedIndex = kits
        cachedIndexLastModified = indexFile.lastModified()
        cachedIndexLength = indexFile.length()
        PcmStorageIo.syncDirectory(vaultDir)
        vaultDir.absoluteFile.parentFile?.let(PcmStorageIo::syncDirectory)
    }
}
