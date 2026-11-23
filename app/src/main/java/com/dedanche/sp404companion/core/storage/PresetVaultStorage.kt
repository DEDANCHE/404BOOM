package com.dedanche.sp404companion.core.storage

import android.content.Context
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.Base64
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
    val tags: List<String> = emptyList(),
    val audioRevision: String = "",
    val padPatches: List<String?> = emptyList(),
    val stereoMask: Int? = null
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

data class SharedPadSnapshot(val slot: PadSlotUi, val pcmChecksum: Int)

data class DecodedKitShareCode(
    val engineTag: String,
    val genreName: String,
    val rootNote: Int,
    val scale: MusicalScale,
    val bpm: Int,
    val seedHex: String,
    val lockMask: Int,
    val shaping: KitShapingConfig? = null,
    val padSnapshot: List<SharedPadSnapshot>? = null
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
    val shapingConfig: KitShapingConfig? = null,
    val groovePattern: com.dedanche.sp404companion.core.audio.GroovePattern? = null
)

object KitShareCodec {
    private const val LEGACY_PREFIX = "SP404K1"
    private const val PREFIX = "SP404K2"
    private const val SNAPSHOT_PREFIX = "SP404K3"
    private const val MAX_CODE_CHARS = 90_000
    private const val MAX_SNAPSHOT_BYTES = 256 * 1024
    private val snapshotEngines = setOf("CUI", "CLG", "BD", "SN", "CB", "HH")

    internal fun supportsSnapshot(engineTag: String): Boolean = engineTag in snapshotEngines

    internal fun isPortableCode(engineTag: String, code: String): Boolean =
        code.isNotBlank() && (!supportsSnapshot(engineTag.uppercase(Locale.ROOT)) || code.startsWith("$SNAPSHOT_PREFIX|"))

    internal fun encodeSnapshot(
        engineTag: String,
        genreEnumName: String,
        rootNote: Int,
        scale: MusicalScale,
        bpm: Int,
        seedHex: String,
        pads: List<PadSlotUi>,
        shaping: KitShapingConfig
    ): String {
        if (engineTag !in snapshotEngines || pads.map { it.index } != (0..15).toList()) return ""
        val snapshot = JSONArray()
        for (slot in pads) {
            val pad = slot.kitPad
            if (pad.renderRecipe == null || pad.pcm.isEmpty() || pad.stereoPcm != null) return ""
            if (pad.name.isBlank() || pad.name.length > 128 || pad.muteGroup !in 0..16) return ""
            val patch = PadPatchStorage.encode(pad) ?: return ""
            snapshot.put(JSONObject().put("name", pad.name).put("mute", pad.muteGroup)
                .put("patch", patch).put("pcmChecksum", pad.pcm.contentHashCode()))
        }
        val bytes = snapshot.toString().toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_SNAPSHOT_BYTES) return ""
        val compressed = ByteArrayOutputStream()
        GZIPOutputStream(compressed).use { it.write(bytes) }
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString(compressed.toByteArray())
        val header = encode(engineTag, genreEnumName, rootNote, scale, bpm, seedHex, pads, shaping)
        val code = SNAPSHOT_PREFIX + header.removePrefix(PREFIX) + "|" + payload
        return code.takeIf { it.length <= MAX_CODE_CHARS }.orEmpty()
    }

    fun encode(
        engineTag: String,
        genreEnumName: String,
        rootNote: Int,
        scale: MusicalScale,
        bpm: Int,
        seedHex: String,
        pads: List<PadSlotUi>,
        shaping: KitShapingConfig = KitShapingConfig()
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
        return "$PREFIX|$cleanEngine|$cleanGenre|$keyName|${scale.name}|$bpm|$cleanSeed|$maskHex|${shaping.dynamics.name}|${shaping.tailLimit.name}|${shaping.masterColor.name}"
    }

    fun decode(raw: String): DecodedKitShareCode? {
        if (raw.length > MAX_CODE_CHARS) return null
        val clean = raw.trim()
        val parts = clean.split("|").map { it.trim() }
        if (parts.size < 7 || parts[0] !in setOf(PREFIX, LEGACY_PREFIX, SNAPSHOT_PREFIX)) return null
        if (parts[0] == LEGACY_PREFIX && parts.size !in 7..8) return null
        val exact = parts[0] == SNAPSHOT_PREFIX
        val engineTag = parts[1].uppercase(Locale.ROOT)
        if (engineTag !in setOf("VA", "808", "FM", "MDL", "CHP", "ADD", "LAT", "PER", "SFX", "SFX2", "CUI", "CLG", "BD", "SN", "CB", "HH", "PRC", "DRM", "AFR", "ASI")) return null
        if (exact && engineTag !in snapshotEngines) return null
        val genreName = parts[2]
        val rootNote = parseKeyName(parts[3]) ?: 36
        val scale = runCatching { MusicalScale.valueOf(parts[4]) }.getOrElse { MusicalScale.NATURAL_MINOR }
        val bpm = parts[5].toIntOrNull()?.coerceIn(40, 200) ?: 120
        val rawSeed = parts[6].uppercase(Locale.ROOT).removePrefix("0X").filter { it in '0'..'9' || it in 'A'..'F' }
        val seedHex = if (rawSeed.isEmpty()) "0404" else rawSeed.take(4).padStart(4, '0')
        val parsedLockMask = parts.getOrNull(7)?.toIntOrNull(16)
        if (parsedLockMask != null && parsedLockMask < 0) return null
        val lockMask = (parsedLockMask ?: 0) and 0xFFFF
        val shaping = if (parts[0] != LEGACY_PREFIX) {
            if (parts.size != (if (exact) 12 else 11)) return null
            runCatching {
                KitShapingConfig(
                    dynamics = KitDynamicsMode.valueOf(parts[8]),
                    tailLimit = TailLimitMode.valueOf(parts[9]),
                    seed = seedHex.toInt(16),
                    masterColor = MasterColorMode.valueOf(parts[10])
                )
            }.getOrNull() ?: return null
        } else null
        val padSnapshot = if (exact) (decodeSnapshot(parts[11], lockMask) ?: return null) else null
        return DecodedKitShareCode(
            engineTag = engineTag,
            genreName = genreName,
            rootNote = rootNote,
            scale = scale,
            bpm = bpm,
            seedHex = seedHex,
            lockMask = lockMask,
            shaping = shaping,
            padSnapshot = padSnapshot
        )
    }

    private fun decodeSnapshot(payload: String, lockMask: Int): List<SharedPadSnapshot>? = runCatching {
        val compressed = Base64.getUrlDecoder().decode(payload)
        val data = GZIPInputStream(compressed.inputStream()).use {
            PcmStorageIo.readBoundedBytes(it, MAX_SNAPSHOT_BYTES)
        } ?: return null
        val pads = JSONArray(data.toString(Charsets.UTF_8))
        if (pads.length() != 16) return null
        List(16) { index ->
            val entry = pads.getJSONObject(index)
            val name = entry.getString("name")
            val mute = entry.getInt("mute")
            if (name.isBlank() || name.length > 128 || mute !in 0..16) return null
            val pad = PadPatchStorage.restoreSnapshot(KitPad(index, name, ShortArray(0), muteGroup = mute), entry.getString("patch"))
                ?: return null
            val slot = PadSlotUi(index, pad, isLocked = lockMask and (1 shl index) != 0)
            SharedPadSnapshot(slot, entry.getInt("pcmChecksum"))
        }
    }.getOrNull()

    private fun parseKeyName(token: String): Int? {
        for (note in 24..84) {
            if (Sub808Synth.noteName(note).equals(token, ignoreCase = true)) return note
        }
        return null
    }
}

class PresetVaultStorage internal constructor(private val vaultDir: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "user_vault"))

    init {
        check(vaultDir.isDirectory || vaultDir.mkdirs())
    }
    private val indexFile = File(vaultDir, "vault_index.json")
    private val ioLock = Any()

    companion object {
        private const val MAX_ZIP_ENTRY_BYTES = 4 * 1024 * 1024 // 4 MB per PCM / JSON entry
        private const val MAX_ZIP_TOTAL_BYTES = 128 * 1024 * 1024 // 128 MB total uncompressed
        private const val MAX_ZIP_ENTRIES = 4096
        private val VALID_KIT_ID_REGEX = Regex("^kit_[A-Za-z0-9_-]+$")
        private val VALID_ZIP_PCM_REGEX = Regex("^kit_[A-Za-z0-9_-]+/pad_(0[0-9]|1[0-5])(?:_stereo)?\\.pcm$")
    }

    private fun resolveSafeKitDir(kitId: String): File? {
        if (!VALID_KIT_ID_REGEX.matches(kitId)) return null
        val vaultCanonical = runCatching { vaultDir.canonicalFile }.getOrNull() ?: return null
        val target = File(vaultDir, kitId)
        val targetCanonical = runCatching { target.canonicalFile }.getOrNull() ?: return null
        return if (targetCanonical.parentFile == vaultCanonical) target else null
    }

    private fun audioFolder(kit: SavedUserKit): File? {
        val root = resolveSafeKitDir(kit.id) ?: return null
        if (kit.audioRevision.isEmpty()) return root
        if (!Regex("rev_[0-9a-f-]{36}").matches(kit.audioRevision)) return null
        return File(root, kit.audioRevision)
    }

    private var cachedIndex: List<SavedUserKit>? = null

    fun listKits(): List<SavedUserKit> = synchronized(ioLock) {
        runCatching { readIndex() }.getOrElse { cachedIndex.orEmpty() }
    }

    private fun readIndex(): List<SavedUserKit> {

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
                        val bpm = obj.optInt("suggestedBpm", 120).coerceIn(40, 200)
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
                                rootNote = obj.optInt("rootNote", 36).coerceIn(24, 84),
                                scale = scale,
                                suggestedBpm = bpm,
                                shareCode = obj.optString("shareCode", ""),
                                createdAtMs = obj.optLong("createdAtMs", 0L),
                                padNames = names,
                                padMuteGroups = mutes,
                                padLocked = locks,
                                isFavorite = obj.optBoolean("isFavorite", false),
                                tags = tags,
                                audioRevision = obj.optString("audioRevision"),
                                padPatches = readPadPatches(obj),
                                stereoMask = readStereoMask(obj)
                            )
                        )
                    }
                }
            }
            check(out.size == arr.length() && out.map { it.id }.toSet().size == out.size) {
                "Vault index contains invalid or duplicate kit records"
            }
            val sorted = out.sortedByDescending { it.createdAtMs }
            cachedIndex = sorted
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
            val safeSeed = seedHex.replace(Regex("[^A-Za-z0-9_-]"), "").ifEmpty { "0404" }
            val baseId = "kit_${System.currentTimeMillis()}_${safeSeed}"
            var id = baseId
            var suffix = 1
            while (File(vaultDir, id).exists()) {
                id = "${baseId}_${suffix++}"
            }
            val kitFolder = resolveSafeKitDir(id)?.apply { mkdirs() } ?: return null
            createdKitFolder = kitFolder
            val namesArr = JSONArray()
            val mutesArr = JSONArray()
            val locksArr = JSONArray()
            var stereoMask = 0

            pads.sortedBy { it.index }.forEachIndexed { index, slot ->
                require(slot.index == index)
                val pcmFile = File(kitFolder, "pad_%02d.pcm".format(Locale.ROOT, slot.index))
                PcmStorageIo.writeShortArrayLE(pcmFile, slot.kitPad.pcm)
                slot.kitPad.stereoPcm?.let { stereo ->
                    require(stereo.size.toLong() == slot.kitPad.pcm.size * 2L)
                    PcmStorageIo.writeShortArrayLE(PcmStorageIo.stereoFile(pcmFile), stereo)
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
                padPatches = pads.sortedBy { it.index }.map { PadPatchStorage.encode(it.kitPad) },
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
                val pad = KitPad(
                    padIndex = i,
                    name = current.padNames.getOrElse(i) { "PAD %02d".format(Locale.ROOT, i + 1) },
                    pcm = pcm,
                    preserveRenderedAudio = true,
                    stereoPcm = stereo,
                    muteGroup = current.padMuteGroups.getOrElse(i) { 0 }
                )
                out.add(PadSlotUi(index = i, kitPad = PadPatchStorage.restore(pad, current.padPatches.getOrNull(i)), isLocked = current.padLocked.getOrElse(i) { false }))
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
        val kits = readIndex()
        val index = if (indexFile.isFile) JSONArray(indexFile.readText(Charsets.UTF_8)) else JSONArray()
        val kitsById = kits.associateBy { it.id }
        val entries = linkedMapOf<String, File>()
        val manifest = JSONArray()
        for (i in 0 until index.length()) {
            val record = index.getJSONObject(i)
            val kit = checkNotNull(kitsById[record.getString("id")])
            val folder = checkNotNull(audioFolder(kit))
            var stereoMask = 0
            for (pad in 0 until 16) {
                val mono = File(folder, "pad_%02d.pcm".format(Locale.ROOT, pad))
                check(mono.isFile && mono.length() % 2L == 0L) { "Invalid pad ${kit.id}/${mono.name}" }
                entries["${kit.id}/${mono.name}"] = mono
                val stereo = PcmStorageIo.stereoFile(mono)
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

        ZipOutputStream(openOutput()).use { zip ->
            zip.putNextEntry(ZipEntry("vault_index.json"))
            zip.write(indexBytes)
            zip.closeEntry()
            for ((name, file) in entries) {
                zip.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        kits.size
    }

    private fun maxZipEntryBytes(name: String): Int =
        if (name.endsWith("_stereo.pcm")) 2 * MAX_ZIP_ENTRY_BYTES else MAX_ZIP_ENTRY_BYTES

    fun importVaultFromZip(inputStream: InputStream): Int = synchronized(ioLock) {
        var importedIndexBytes: ByteArray? = null
        val stagingDir = File(vaultDir, ".import_staging_${System.nanoTime()}").apply { mkdirs() }
        val stagingRootCanonical = stagingDir.canonicalPath
        val stagedFiles = mutableMapOf<String, File>()
        val unpublished = mutableListOf<File>()
        var totalUncompressedBytes = 0

        try {
            ZipInputStream(inputStream).use { zis ->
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
                        val bytes = PcmStorageIo.readBoundedBytes(zis, maxForEntry)
                            ?: throw IllegalArgumentException("Vault backup entry exceeds safety size limit: $name")
                        totalUncompressedBytes += bytes.size
                        if (isIndex) {
                            importedIndexBytes = bytes
                        } else {
                            val stagedFile = File(stagingDir, name)
                            if (stagedFile.canonicalPath.startsWith(stagingRootCanonical + File.separator)) {
                                stagedFile.parentFile?.mkdirs()
                                PcmStorageIo.writeAtomicBytes(stagedFile, bytes)
                                stagedFiles[name] = stagedFile
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val rawJson = importedIndexBytes?.toString(Charsets.UTF_8) ?: return@synchronized 0
            val importedArr = JSONArray(rawJson)
            val originals = readIndex()
            val existing = originals.associateBy { it.id }.toMutableMap()
            val seen = mutableSetOf<String>()
            var addedCount = 0

            for (i in 0 until importedArr.length()) {
                val obj = importedArr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                require(seen.add(id)) { "Duplicate kit in backup" }
                val kitFolder = resolveSafeKitDir(id) ?: continue

                val declaredStereo = readStereoMask(obj)
                val previous = existing[id]
                val previousFolder = previous?.let(::audioFolder)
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
                val revision = "rev_${java.util.UUID.randomUUID()}"
                val destination = File(kitFolder, revision)
                check(kitFolder.isDirectory || kitFolder.mkdirs())
                check(File(stagingDir, id).renameTo(destination)) { "Cannot publish audio for $id" }
                unpublished.add(destination)
                PcmStorageIo.syncDirectory(destination)
                PcmStorageIo.syncDirectory(kitFolder)
                val namesArr = obj.optJSONArray("padNames") ?: JSONArray()
                val mutesArr = obj.optJSONArray("padMuteGroups") ?: JSONArray()
                val locksArr = obj.optJSONArray("padLocked") ?: JSONArray()
                val tagsArr = obj.optJSONArray("tags")
                val engTag = obj.optString("engineTag", "VA")
                val gShort = obj.optString("genreShort", "CUSTOM")
                val sc = runCatching { MusicalScale.valueOf(obj.optString("scale")) }.getOrElse { MusicalScale.NATURAL_MINOR }
                val bpm = obj.optInt("suggestedBpm", 120).coerceIn(40, 200)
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
                    rootNote = obj.optInt("rootNote", 36).coerceIn(24, 84),
                    scale = sc,
                    suggestedBpm = bpm,
                    shareCode = obj.optString("shareCode", ""),
                    createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                    padNames = (0 until 16).map { idx -> namesArr.optString(idx, "PAD %02d".format(Locale.ROOT, idx + 1)) },
                    padMuteGroups = (0 until 16).map { idx -> mutesArr.optInt(idx, 0) },
                    padLocked = (0 until 16).map { idx -> locksArr.optBoolean(idx, false) },
                    isFavorite = obj.optBoolean("isFavorite", false),
                    audioRevision = revision,
                    padPatches = readPadPatches(obj),
                    tags = restoredTags,
                    stereoMask = stagedStereo
                )
                addedCount++
            }

            PcmStorageIo.syncDirectory(vaultDir)
            writeIndex(existing.values.sortedByDescending { it.createdAtMs }) { unpublished.clear() }
            for (old in originals) {
                if (existing[old.id]?.audioRevision == old.audioRevision) continue
                val previous = audioFolder(old) ?: continue
                if (old.audioRevision.isNotEmpty()) previous.deleteRecursively()
                else previous.listFiles { f -> f.isFile && f.name.endsWith(".pcm") }?.forEach { it.delete() }
            }
            addedCount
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
        PcmStorageIo.syncDirectory(vaultDir)
        vaultDir.absoluteFile.parentFile?.let(PcmStorageIo::syncDirectory)
        cachedIndex = kits
    }
}
