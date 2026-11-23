package com.dedanche.sp404companion.core.storage

import android.content.Context
import com.dedanche.sp404companion.core.audio.AdditiveDrumGenre
import com.dedanche.sp404companion.core.audio.AfricanPercGenre
import com.dedanche.sp404companion.core.audio.AsianPercGenre
import com.dedanche.sp404companion.core.audio.ChipDrumGenre
import com.dedanche.sp404companion.core.audio.ChokeGroups
import com.dedanche.sp404companion.core.audio.DubSirenGenre
import com.dedanche.sp404companion.core.audio.DrumHitBank
import com.dedanche.sp404companion.core.audio.Sfx2Genre
import com.dedanche.sp404companion.core.audio.FmDrumGenre
import com.dedanche.sp404companion.core.audio.HandPercGenre
import com.dedanche.sp404companion.core.audio.GroovePattern
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitFlavor
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.KitTuning
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MembraneDrumGenre
import com.dedanche.sp404companion.core.audio.ModalDrumGenre
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.Sub808Genre
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.ScreenOrientationMode
import com.dedanche.sp404companion.ui.viewmodel.emptyCollectorBank
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import com.dedanche.sp404companion.core.audio.GroovePreset
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale

data class RestoredAppSnapshot(
    val selectedDrumGenre: KitFlavor,
    val selected808Genre: Sub808Genre,
    val selectedFmGenre: FmDrumGenre,
    val selectedModalGenre: ModalDrumGenre,
    val selectedChipGenre: ChipDrumGenre,
    val selectedAdditiveGenre: AdditiveDrumGenre,
    val selectedPercGenre: HandPercGenre,
    val selectedSfxGenre: DubSirenGenre,
    val selectedSfx2Genre: Sfx2Genre = Sfx2Genre.CLASSIC_FX,
    val selectedMembraneGenre: MembraneDrumGenre,
    val selectedAfricanPercGenre: AfricanPercGenre,
    val selectedAsianPercGenre: AsianPercGenre,
    val selectedScale: MusicalScale,
    val rootNote: Int,
    val kitTuning: Map<Int, KitTuning> = emptyMap(),
    val drumSeedHex: String,
    val sub808SeedHex: String,
    val fmSeedHex: String,
    val modalSeedHex: String,
    val chipSeedHex: String,
    val additiveSeedHex: String,
    val percSeedHex: String,
    val sfxSeedHex: String,
    val sfx2SeedHex: String = "0524",
    val cuicaSeedHex: String = "C01C",
    val clavesGuiroSeedHex: String = "C10C",
    val bassDrumSeedHex: String = "B402",
    val snareDrumSeedHex: String = "5A12",
    val cowbellAgogoSeedHex: String = "C8A0",
    val hiHatSeedHex: String = "A817",
    val membraneSeedHex: String,
    val africanPercSeedHex: String,
    val asianPercSeedHex: String,
    val exportTarget: UsbExportTarget,
    val busFxMode: BusFxRoutingMode,
    val midiLiveTarget: UsbMidiLiveTarget,
    val tailLimitMode: TailLimitMode,
    val dynamicsMode: KitDynamicsMode,
    val masterColorMode: MasterColorMode,
    val orientationMode: ScreenOrientationMode,
    val targetProject: Int,
    val keepLocksOnGenreChange: Boolean,
    val autoRollOnGenreChange: Boolean,
    val asciiTheme: AsciiTheme,
    val hapticsEnabled: Boolean,
    val drumPads: List<PadSlotUi>,
    val sub808Pads: List<PadSlotUi>,
    val fmPads: List<PadSlotUi>,
    val modalPads: List<PadSlotUi>,
    val chipPads: List<PadSlotUi>,
    val additivePads: List<PadSlotUi>,
    val percPads: List<PadSlotUi>,
    val sfxPads: List<PadSlotUi>,
    val sfx2Pads: List<PadSlotUi> = emptyList(),
    val cuicaPads: List<PadSlotUi> = emptyList(),
    val clavesGuiroPads: List<PadSlotUi> = emptyList(),
    val bassDrumPads: List<PadSlotUi> = emptyList(),
    val snareDrumPads: List<PadSlotUi> = emptyList(),
    val cowbellAgogoPads: List<PadSlotUi> = emptyList(),
    val hiHatPads: List<PadSlotUi> = emptyList(),
    val membranePads: List<PadSlotUi>,
    val africanPercPads: List<PadSlotUi>,
    val asianPercPads: List<PadSlotUi>,
    val collectorBanks: List<List<PadSlotUi>> = emptyList(),
    val activeCollectorBankIndex: Int = 0,
    val batchQueue: Map<Char, BatchBankEntry> = emptyMap(),
    val batchExportId: String? = null,
    val exportAsZip: Boolean = true,
    val exportStereo: Boolean = false,
    val exportWavFormats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
    val resolvedDrumGenre: KitFlavor? = null,
    val resolved808Genre: Sub808Genre? = null,
    val resolvedFmGenre: FmDrumGenre? = null,
    val resolvedModalGenre: ModalDrumGenre? = null,
    val resolvedChipGenre: ChipDrumGenre? = null,
    val resolvedAdditiveGenre: AdditiveDrumGenre? = null,
    val resolvedPercGenre: HandPercGenre? = null,
    val resolvedSfxGenre: DubSirenGenre? = null,
    val resolvedSfx2Genre: Sfx2Genre? = null,
    val resolvedMembraneGenre: MembraneDrumGenre? = null,
    val resolvedAfricanPercGenre: AfricanPercGenre? = null,
    val resolvedAsianPercGenre: AsianPercGenre? = null,
    val groovePreset: GroovePreset = GroovePreset.AUTO,
    val grooveBpmOverride: Int? = null,
    val grooveSwingOverride: Int? = null,
    val customGrooveSteps: List<List<Int>>? = null
)

class LocalKitStorage internal constructor(private val filesDir: File) {
    companion object {
        internal const val COLLECTOR_PCM_LIMIT_BYTES = 48 * 1024 * 1024L

        internal fun collectorPadPcmBytes(pad: KitPad): Long =
            (pad.pcm.size.toLong() + (pad.stereoPcm?.size ?: 0)) * Short.SIZE_BYTES
    }
    constructor(context: Context) : this(context.applicationContext.filesDir)

    data class DeferredAppPads(
        val sub808Pads: List<PadSlotUi>,
        val fmPads: List<PadSlotUi>,
        val modalPads: List<PadSlotUi>,
        val chipPads: List<PadSlotUi>,
        val additivePads: List<PadSlotUi>,
        val percPads: List<PadSlotUi>,
        val sfxPads: List<PadSlotUi>,
        val sfx2Pads: List<PadSlotUi> = emptyList(),
        val cuicaPads: List<PadSlotUi> = emptyList(),
        val clavesGuiroPads: List<PadSlotUi> = emptyList(),
        val bassDrumPads: List<PadSlotUi> = emptyList(),
        val snareDrumPads: List<PadSlotUi> = emptyList(),
        val cowbellAgogoPads: List<PadSlotUi> = emptyList(),
        val hiHatPads: List<PadSlotUi> = emptyList(),
        val membranePads: List<PadSlotUi>,
        val africanPercPads: List<PadSlotUi>,
        val asianPercPads: List<PadSlotUi>,
        val collectorBanks: List<List<PadSlotUi>>,
        val activeCollectorBankIndex: Int,
        val batchQueue: Map<Char, BatchBankEntry>,
        val unreadableBatchCount: Int,
        val batchExportId: String? = null
    )

    private val stateFile = File(filesDir, "sp404_ascii_state.json")
    private val kitDir = File(filesDir, "current_kit").apply { mkdirs() }
    private val ioLock = Any()
    private data class SavedPad(val file: File, val mono: ShortArray, val stereo: ShortArray?)
    private val savedPads = mutableMapOf<String, SavedPad>()
    private val unreadableBatch = mutableMapOf<Char, JSONObject>()
    @Volatile private var unreadableBanks = emptySet<Int>()

    fun isBankAwaitingRecovery(tab: Int): Boolean = tab in unreadableBanks

    fun hasUnreadableBatchBanks(except: Set<Char>): Boolean = synchronized(ioLock) {
        unreadableBatch.keys.any { it !in except }
    }

    fun discardUnreadableBatch() = synchronized(ioLock) { unreadableBatch.clear() }

    private val versionedPcm = Regex("audio_[0-9a-f-]{36}(_stereo)?[.]pcm")

    private val recoveryArchiveName = Regex("sp404_ascii_recovery_[A-Za-z0-9_-]{43}[.]json")

    private fun recoveryArchives(): Array<File>? =
        filesDir.listFiles { file -> file.isFile && recoveryArchiveName.matches(file.name) }

    fun hasSessionRecoveryArchive(): Boolean = synchronized(ioLock) {
        recoveryArchives()?.isNotEmpty() == true
    }

    private fun loadPreviousManifestForSave(): JSONObject {
        val contents = if (stateFile.exists()) stateFile.readBytes() else null
        val manifest = try {
            contents?.let { JSONObject(it.toString(Charsets.UTF_8)) } ?: JSONObject()
        } catch (_: JSONException) {
            null
        }
        val references = manifest?.let(::readManifestAudioReferences)
        val archived = archivedAudioFiles()
        val diskAudio = checkNotNull(kitDir.listFiles()) { "Cannot list session audio for recovery" }
            .filter { it.isFile && versionedPcm.matches(it.name) }
            .map { it.name }
        val recoveryAudio = if (references == null) {
            diskAudio
        } else if (archived != null) {
            diskAudio.filter { it !in references && it !in archived }
        } else {
            // An unreadable recovery archive already prevents PCM cleanup.
            emptyList()
        }
        if (references == null || recoveryAudio.isNotEmpty()) {
            archiveSessionManifest(contents ?: ByteArray(0), recoveryAudio.sorted())
        }
        return manifest ?: JSONObject()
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
            for (key in manifest.keys()) {
                if (key == "pads" || key.endsWith("Pads")) collectPads(manifest.getJSONArray(key), allowEmpty = true)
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

    private fun archivedAudioFiles(): Set<String>? = runCatching {
        buildSet {
            for (archive in checkNotNull(recoveryArchives())) {
                val entries = JSONObject(archive.readText(Charsets.UTF_8)).getJSONArray("audioFiles")
                for (index in 0 until entries.length()) {
                    val name = entries.getString(index)
                    check(versionedPcm.matches(name))
                    add(name)
                }
            }
        }
    }.getOrNull()

    fun save(state: GeneratorUiState): Boolean {
        return synchronized(ioLock) {
            val nextPads = mutableMapOf<String, SavedPad>()
            val newFiles = mutableListOf<File>()
            var manifestReplaced = false
            val result = runCatching {
                val previous = loadPreviousManifestForSave()
                val retainedAudio = mutableSetOf<String>()
                fun retainAudio(record: JSONObject?) {
                    val file = record?.optString("audioFile").orEmpty()
                    if (versionedPcm.matches(file) && !file.endsWith("_stereo.pcm")) {
                        retainedAudio.add(file)
                        retainedAudio.add(file.removeSuffix(".pcm") + "_stereo.pcm")
                    }
                }
                fun bankPads(key: String, prefix: String, pads: List<PadSlotUi>): JSONArray {
                    val existing = previous.optJSONArray(key)
                        ?: if (key == "drumPads") previous.optJSONArray("pads") else null
                    if (pads.isEmpty() && existing != null) {
                        for (index in 0 until existing.length()) {
                            retainAudio(existing.optJSONObject(index))
                        }
                        return existing
                    }
                    return serializePads(prefix, pads, nextPads, newFiles)
                }
                val root = JSONObject().apply {
                    put("selectedDrumGenre", state.selectedDrumGenre.name)
                    put("selected808Genre", state.selected808Genre.name)
                    put("selectedFmGenre", state.selectedFmGenre.name)
                    put("selectedModalGenre", state.selectedModalGenre.name)
                    put("selectedChipGenre", state.selectedChipGenre.name)
                    put("selectedAdditiveGenre", state.selectedAdditiveGenre.name)
                    put("selectedPercGenre", state.selectedPercGenre.name)
                    put("selectedSfxGenre", state.selectedSfxGenre.name)
                    put("selectedSfx2Genre", state.selectedSfx2Genre.name)
                    put("selectedMembraneGenre", state.selectedMembraneGenre.name)
                    put("selectedAfricanPercGenre", state.selectedAfricanPercGenre.name)
                    put("selectedAsianPercGenre", state.selectedAsianPercGenre.name)
                    put("selectedScale", state.selectedScale.name)
                    put("rootNote", state.rootNote)
                    put("kitTuning", JSONObject().apply {
                        for ((tab, tuning) in state.kitTuning) {
                            put(tab.toString(), JSONObject().put("root", tuning.rootNote).put("scale", tuning.scale.name))
                        }
                    })
                    put("drumSeedHex", state.drumSeedHex)
                    put("sub808SeedHex", state.sub808SeedHex)
                    put("fmSeedHex", state.fmSeedHex)
                    put("modalSeedHex", state.modalSeedHex)
                    put("chipSeedHex", state.chipSeedHex)
                    put("additiveSeedHex", state.additiveSeedHex)
                    put("percSeedHex", state.percSeedHex)
                    put("sfxSeedHex", state.sfxSeedHex)
                    put("sfx2SeedHex", state.sfx2SeedHex)
                    put("cuicaSeedHex", state.cuicaSeedHex)
                    put("clavesGuiroSeedHex", state.clavesGuiroSeedHex)
                    put("bassDrumSeedHex", state.bassDrumSeedHex)
                    put("snareDrumSeedHex", state.snareDrumSeedHex)
                    put("cowbellAgogoSeedHex", state.cowbellAgogoSeedHex)
                    put("hiHatSeedHex", state.hiHatSeedHex)
                    put("membraneSeedHex", state.membraneSeedHex)
                    put("africanPercSeedHex", state.africanPercSeedHex)
                    put("asianPercSeedHex", state.asianPercSeedHex)
                    put("exportTarget", state.exportTarget.name)
                    put("exportAsZip", state.exportAsZip)
                    put("exportStereo", state.exportStereo)
                    put("exportWavFormats", JSONArray(state.exportWavFormats.map { it.name }))
                    put("busFxMode", state.busFxMode.name)
                    put("midiLiveTarget", state.midiLiveTarget.name)
                    put("tailLimitMode", state.tailLimitMode.name)
                    put("dynamicsMode", state.dynamicsMode.name)
                    put("masterColorMode", state.masterColorMode.name)
                    put("orientationMode", state.orientationMode.name)
                    put("targetProject", state.targetProject)
                    put("keepLocksOnGenreChange", state.keepLocksOnGenreChange)
                    put("autoRollOnGenreChange", state.autoRollOnGenreChange)
                    put("asciiTheme", state.asciiTheme.name)
                    put("hapticsEnabled", state.hapticsEnabled)
                    put("resolvedDrumGenre", state.resolvedDrumGenre.name)
                    put("resolved808Genre", state.resolved808Genre.name)
                    put("resolvedFmGenre", state.resolvedFmGenre.name)
                    put("resolvedModalGenre", state.resolvedModalGenre.name)
                    put("resolvedChipGenre", state.resolvedChipGenre.name)
                    put("resolvedAdditiveGenre", state.resolvedAdditiveGenre.name)
                    put("resolvedPercGenre", state.resolvedPercGenre.name)
                    put("resolvedSfxGenre", state.resolvedSfxGenre.name)
                    put("resolvedSfx2Genre", state.resolvedSfx2Genre.name)
                    put("resolvedMembraneGenre", state.resolvedMembraneGenre.name)
                    put("resolvedAfricanPercGenre", state.resolvedAfricanPercGenre.name)
                    put("resolvedAsianPercGenre", state.resolvedAsianPercGenre.name)
                    put("groovePreset", state.groovePreset.name)
                    state.grooveBpmOverride?.let { put("grooveBpmOverride", it) }
                    state.grooveSwingOverride?.let { put("grooveSwingOverride", it) }
                    state.customGrooveSteps?.let { steps ->
                        put("customGrooveSteps", JSONArray(steps.map { JSONArray(it) }))
                    }

                    put("drumPads", bankPads("drumPads", "drum", state.drumPads))
                    put("sub808Pads", bankPads("sub808Pads", "sub808", state.sub808Pads))
                    put("fmPads", bankPads("fmPads", "fm", state.fmPads))
                    put("modalPads", bankPads("modalPads", "modal", state.modalPads))
                    put("chipPads", bankPads("chipPads", "chip", state.chipPads))
                    put("additivePads", bankPads("additivePads", "additive", state.additivePads))
                    put("percPads", bankPads("percPads", "perc", state.percPads))
                    put("sfxPads", bankPads("sfxPads", "sfx", state.sfxPads))
                    put("sfx2Pads", bankPads("sfx2Pads", "sfx2", state.sfx2Pads))
                    put("cuicaPads", bankPads("cuicaPads", "cuica", state.cuicaPads))
                    put("clavesGuiroPads", bankPads("clavesGuiroPads", "clavesGuiro", state.clavesGuiroPads))
                    put("bassDrumPads", bankPads("bassDrumPads", "bassDrum", state.bassDrumPads))
                    put("snareDrumPads", bankPads("snareDrumPads", "snareDrum", state.snareDrumPads))
                    put("cowbellAgogoPads", bankPads("cowbellAgogoPads", "cowbellAgogo", state.cowbellAgogoPads))
                    put("hiHatPads", bankPads("hiHatPads", "hiHat", state.hiHatPads))
                    put("membranePads", bankPads("membranePads", "membrane", state.membranePads))
                    put("africanPercPads", bankPads("africanPercPads", "africanPerc", state.africanPercPads))
                    put("asianPercPads", bankPads("asianPercPads", "asianPerc", state.asianPercPads))
                    put("collectorBanksCount", state.collectorBanks.size)
                    put("activeCollectorBankIndex", state.activeCollectorBankIndex)
                    val collectorArr = JSONArray()
                    state.collectorBanks.forEachIndexed { bIdx, bank ->
                        val serialized = serializePads("collector_$bIdx", bank, nextPads, newFiles, collector = true)
                        bank.forEachIndexed { index, slot ->
                            slot.collectorRecovery?.let { raw ->
                                val record = JSONObject(raw)
                                retainAudio(record)
                                serialized.put(index, record)
                            }
                        }
                        collectorArr.put(serialized)
                    }
                    put("collectorBanks", collectorArr)
                    val queue = JSONArray()
                    val unreadable = unreadableBatch.filterKeys { it !in state.batchQueue }
                    for (record in unreadable.values) {
                        record.optJSONArray("pads")?.let { pads ->
                            for (i in 0 until pads.length()) retainAudio(pads.optJSONObject(i))
                        }
                        queue.put(record)
                    }
                    for ((bank, entry) in state.batchQueue.toSortedMap()) {
                        val pads = serializePads("batch_$bank", entry.pads.map { PadSlotUi(it.padIndex, it) },
                            nextPads, newFiles, batch = true)
                        queue.put(serializeBatchBank(entry, pads))
                    }
                    put("batchQueue", queue)
                    put("batchExportId", state.batchExportId)
                }
                PcmStorageIo.syncDirectory(kitDir)
                PcmStorageIo.writeAtomicText(stateFile, root.toString())
                manifestReplaced = true
                PcmStorageIo.syncDirectory(filesDir)
                retainedAudio
            }
            if (result.isSuccess) {
                savedPads.clear()
                savedPads.putAll(nextPads)
                unreadableBatch.keys.removeAll(state.batchQueue.keys)
                val retained = result.getOrThrow()
                val archived = archivedAudioFiles()
                val live = nextPads.values.flatMap { listOf(it.file, PcmStorageIo.stereoFile(it.file)) }.toSet()
                kitDir.listFiles()?.forEach { file ->
                    if ((archived != null && versionedPcm.matches(file.name) && file !in live &&
                            file.name !in retained && file.name !in archived) ||
                        file.name.endsWith(".pcm.tmp")) {
                        file.delete()
                    }
                }
            } else if (!manifestReplaced) {
                newFiles.forEach { it.delete() }
            }
            result.isSuccess
        }
    }

    private fun serializeBatchBank(entry: BatchBankEntry, pads: JSONArray): JSONObject = JSONObject().apply {
        put("bank", entry.bankChar.toString())
        put("engine", entry.engineTag)
        put("genre", entry.genreLabel)
        put("seed", entry.seedHex)
        put("bpm", entry.suggestedBpm)
        put("is808", entry.is808Kit)
        entry.sourceCollectorBankIndex?.let { put("collector", it) }
        entry.shapingConfig?.let { config ->
            put("shape", JSONObject().put("dynamics", config.dynamics.name).put("tail", config.tailLimit.name)
                .put("seed", config.seed).put("color", config.masterColor.name))
        }
        entry.groovePattern?.let { pattern ->
            put("groove", JSONObject().put("name", pattern.name).put("swing", pattern.swingPercent)
                .put("steps", JSONArray(pattern.steps.map { JSONArray(it) })))
        }
        put("pads", pads)
    }

    private fun deserializeBatchQueue(array: JSONArray?): Map<Char, BatchBankEntry> = buildMap {
        unreadableBatch.clear()
        if (array == null) return@buildMap
        for (i in 0 until array.length()) {
            val record = array.optJSONObject(i) ?: continue
            val bank = record.optString("bank").singleOrNull()?.takeIf { it in 'A'..'J' } ?: continue
            val restored = runCatching {
                val slots = deserializePads("batch_$bank", record.optJSONArray("pads"))
                check(slots.size == 16 && slots.map { it.index } == (0..15).toList())
                val config = record.optJSONObject("shape")?.let {
                    KitShapingConfig(KitDynamicsMode.valueOf(it.getString("dynamics")),
                        TailLimitMode.valueOf(it.getString("tail")), it.getInt("seed"),
                        MasterColorMode.valueOf(it.getString("color")))
                }
                val groove = record.optJSONObject("groove")?.let {
                    GroovePattern(it.getString("name"), it.getInt("swing"),
                        checkNotNull(decodeGrooveSteps(it.optJSONArray("steps"), preserveOrder = true)))
                }
                BatchBankEntry(bank, record.getString("engine"), record.getString("genre"), record.getString("seed"),
                    record.getInt("bpm"), record.getBoolean("is808"), slots.map { it.kitPad },
                    record.optInt("collector", -1).takeIf { it >= 0 }, config, groove)
            }.getOrNull()
            if (restored == null) unreadableBatch[bank] = record else put(bank, restored)
        }
    }

    private fun serializePads(
        prefix: String,
        pads: List<PadSlotUi>,
        nextPads: MutableMap<String, SavedPad>,
        newFiles: MutableList<File>,
        collector: Boolean = false,
        batch: Boolean = false
    ): JSONArray = JSONArray().apply {
        for (slot in pads) {
            val pad = slot.kitPad
            val empty = collector && pad.pcm.isEmpty()
            val metadata = JSONObject().apply {
                put("index", slot.index)
                put("name", if (empty) "---" else pad.name)
                put("muteGroup", if (empty) 0 else pad.muteGroup)
                put("isLocked", !empty && slot.isLocked)
                if (collector) put("empty", empty)
            }
            if (!empty) {
                val key = "${prefix}_${slot.index}"
                val cached = savedPads[key]
                val saved = if (cached != null && cached.mono === pad.pcm && cached.stereo === pad.stereoPcm) {
                    cached
                } else {
                    val mono = File(kitDir, "audio_${java.util.UUID.randomUUID()}.pcm")
                    val stereo = pad.stereoPcm
                    require(stereo == null || stereo.size.toLong() == pad.pcm.size * 2L)
                    newFiles.add(mono)
                    PcmStorageIo.writeShortArrayLE(mono, pad.pcm)
                    if (stereo != null) {
                        val stereoFile = PcmStorageIo.stereoFile(mono)
                        newFiles.add(stereoFile)
                        PcmStorageIo.writeShortArrayLE(stereoFile, stereo)
                    }
                    SavedPad(mono, pad.pcm, stereo)
                }
                nextPads[key] = saved
                metadata.put("audioFile", saved.file.name)
                metadata.put("stereo", saved.stereo != null)
                if (batch) metadata.put("preserveRenderedAudio", pad.preserveRenderedAudio)
                PadPatchStorage.encode(pad)?.let { metadata.put("patch", it) }
            }
            put(metadata)
        }
    }

    private fun resolvePadAudio(metadata: JSONObject, legacyName: String): File {
        val name = metadata.optString("audioFile", legacyName)
        check(name == legacyName || (versionedPcm.matches(name) && !name.endsWith("_stereo.pcm")))
        return File(kitDir, name)
    }

    fun loadStartup(): Pair<RestoredAppSnapshot, JSONObject>? = synchronized(ioLock) {
        if (!stateFile.exists()) return null
        return runCatching {
            val json = JSONObject(stateFile.readText(Charsets.UTF_8))
            val drumGenre = enumOrDefault(
                json.optString("selectedDrumGenre").ifEmpty { json.optString("selectedGenre") },
                KitFlavor.TRAP_DRILL
            )
            val sub808Genre = enumOrDefault(json.optString("selected808Genre"), Sub808Genre.TRAP_DRILL)
            val fmGenre = enumOrDefault(json.optString("selectedFmGenre"), FmDrumGenre.DIGITONE_CLUB)
            val modalGenre = enumOrDefault(json.optString("selectedModalGenre"), ModalDrumGenre.AMAPIANO_LOG)
            val chipGenre = enumOrDefault(json.optString("selectedChipGenre"), ChipDrumGenre.GAMEBOY_DMG)
            val additiveGenre = enumOrDefault(json.optString("selectedAdditiveGenre"), AdditiveDrumGenre.CRYSTAL_GLASS)
            val percGenre = enumOrDefault(json.optString("selectedPercGenre"), HandPercGenre.SALSA_CUBANA)
            val sfxGenre = enumOrDefault(json.optString("selectedSfxGenre"), DubSirenGenre.ROOTS_DUB_SIREN)
            val sfx2Genre = enumOrDefault(json.optString("selectedSfx2Genre"), Sfx2Genre.CLASSIC_FX)
            val membraneGenre = enumOrDefault(json.optString("selectedMembraneGenre"), MembraneDrumGenre.TAIKO_CINEMA)
            val africanPercGenre = enumOrDefault(json.optString("selectedAfricanPercGenre"), AfricanPercGenre.WEST_AFRICAN_MANDE)
            val asianPercGenre = enumOrDefault(json.optString("selectedAsianPercGenre"), AsianPercGenre.TAIKO_MATSURI)
            val scale = enumOrDefault(json.optString("selectedScale"), MusicalScale.NATURAL_MINOR)
            val rootNote = json.optInt("rootNote", 36).coerceIn(36, 47)
            val drumSeedHex = json.optString("drumSeedHex").ifEmpty { json.optString("currentSeedHex", "0404") }
            val sub808SeedHex = json.optString("sub808SeedHex", "0808")
            val fmSeedHex = json.optString("fmSeedHex", "0F04")
            val modalSeedHex = json.optString("modalSeedHex", "0D04")
            val chipSeedHex = json.optString("chipSeedHex", "0C04")
            val additiveSeedHex = json.optString("additiveSeedHex", "0A04")
            val percSeedHex = json.optString("percSeedHex", "0E04")
            val sfxSeedHex = json.optString("sfxSeedHex", "0504")
            val sfx2SeedHex = json.optString("sfx2SeedHex", "0524")
            val cuicaSeedHex = json.optString("cuicaSeedHex", "C01C")
            val clavesGuiroSeedHex = json.optString("clavesGuiroSeedHex", "C10C")
            val bassDrumSeedHex = json.optString("bassDrumSeedHex", "B402")
            val snareDrumSeedHex = json.optString("snareDrumSeedHex", "5A12")
            val cowbellAgogoSeedHex = json.optString("cowbellAgogoSeedHex", "C8A0")
            val hiHatSeedHex = json.optString("hiHatSeedHex", "A817")
            val membraneSeedHex = json.optString("membraneSeedHex", "0D90")
            val africanPercSeedHex = json.optString("africanPercSeedHex", "0AF8")
            val asianPercSeedHex = json.optString("asianPercSeedHex", "0A51")
            val exportTarget = enumOrDefault(json.optString("exportTarget"), UsbExportTarget.DIRECT_BANK)
            val busFxMode = enumOrDefault(json.optString("busFxMode"), BusFxRoutingMode.AUTO_MIX)
            val midiLiveTarget = enumOrDefault(json.optString("midiLiveTarget"), UsbMidiLiveTarget.OFF)
            val tailLimitMode = enumOrDefault(json.optString("tailLimitMode"), TailLimitMode.FULL)
            val dynamicsMode = enumOrDefault(json.optString("dynamicsMode"), KitDynamicsMode.HARD_127)
            val masterColorMode = enumOrDefault(json.optString("masterColorMode"), MasterColorMode.CLEAN)
            val orientationMode = enumOrDefault(json.optString("orientationMode"), ScreenOrientationMode.AUTO)
            val targetProject = json.optInt("targetProject", 1).coerceIn(1, 16)
            val keepLocks = json.optBoolean("keepLocksOnGenreChange", true)
            val autoRoll = json.optBoolean("autoRollOnGenreChange", true)
            val asciiTheme = enumOrDefault(json.optString("asciiTheme"), AsciiTheme.PRISM)
            val haptics = json.optBoolean("hapticsEnabled", true)

            unreadableBanks = emptySet()
            val drumPads = restoreBank(0, "drum", json.optJSONArray("drumPads") ?: json.optJSONArray("pads"))
            val snapshot = RestoredAppSnapshot(
                resolvedDrumGenre = runCatching { KitFlavor.valueOf(json.optString("resolvedDrumGenre")) }.getOrNull(),
                resolved808Genre = runCatching { Sub808Genre.valueOf(json.optString("resolved808Genre")) }.getOrNull(),
                resolvedFmGenre = runCatching { FmDrumGenre.valueOf(json.optString("resolvedFmGenre")) }.getOrNull(),
                resolvedModalGenre = runCatching { ModalDrumGenre.valueOf(json.optString("resolvedModalGenre")) }.getOrNull(),
                resolvedChipGenre = runCatching { ChipDrumGenre.valueOf(json.optString("resolvedChipGenre")) }.getOrNull(),
                resolvedAdditiveGenre = runCatching { AdditiveDrumGenre.valueOf(json.optString("resolvedAdditiveGenre")) }.getOrNull(),
                resolvedPercGenre = runCatching { HandPercGenre.valueOf(json.optString("resolvedPercGenre")) }.getOrNull(),
                resolvedSfxGenre = runCatching { DubSirenGenre.valueOf(json.optString("resolvedSfxGenre")) }.getOrNull(),
                resolvedSfx2Genre = runCatching { Sfx2Genre.valueOf(json.optString("resolvedSfx2Genre")) }.getOrNull(),
                resolvedMembraneGenre = runCatching { MembraneDrumGenre.valueOf(json.optString("resolvedMembraneGenre")) }.getOrNull(),
                resolvedAfricanPercGenre = runCatching { AfricanPercGenre.valueOf(json.optString("resolvedAfricanPercGenre")) }.getOrNull(),
                resolvedAsianPercGenre = runCatching { AsianPercGenre.valueOf(json.optString("resolvedAsianPercGenre")) }.getOrNull(),
                groovePreset = enumOrDefault(json.optString("groovePreset"), GroovePreset.AUTO),
                grooveBpmOverride = json.optInt("grooveBpmOverride").takeIf { it in 40..220 },
                grooveSwingOverride = json.optInt("grooveSwingOverride").takeIf { it in 50..68 },
                customGrooveSteps = decodeGrooveSteps(json.optJSONArray("customGrooveSteps")),
                selectedDrumGenre = drumGenre,
                selected808Genre = sub808Genre,
                selectedFmGenre = fmGenre,
                selectedModalGenre = modalGenre,
                selectedChipGenre = chipGenre,
                selectedAdditiveGenre = additiveGenre,
                selectedPercGenre = percGenre,
                selectedSfxGenre = sfxGenre,
                selectedSfx2Genre = sfx2Genre,
                selectedMembraneGenre = membraneGenre,
                selectedAfricanPercGenre = africanPercGenre,
                selectedAsianPercGenre = asianPercGenre,
                selectedScale = scale,
                rootNote = rootNote,
                kitTuning = readKitTuning(json.optJSONObject("kitTuning")),
                drumSeedHex = drumSeedHex,
                sub808SeedHex = sub808SeedHex,
                fmSeedHex = fmSeedHex,
                modalSeedHex = modalSeedHex,
                chipSeedHex = chipSeedHex,
                additiveSeedHex = additiveSeedHex,
                percSeedHex = percSeedHex,
                sfxSeedHex = sfxSeedHex,
                sfx2SeedHex = sfx2SeedHex,
                cuicaSeedHex = cuicaSeedHex,
                clavesGuiroSeedHex = clavesGuiroSeedHex,
                bassDrumSeedHex = bassDrumSeedHex,
                snareDrumSeedHex = snareDrumSeedHex,
                cowbellAgogoSeedHex = cowbellAgogoSeedHex,
                hiHatSeedHex = hiHatSeedHex,
                membraneSeedHex = membraneSeedHex,
                africanPercSeedHex = africanPercSeedHex,
                asianPercSeedHex = asianPercSeedHex,
                exportTarget = exportTarget,
                exportAsZip = json.optBoolean("exportAsZip", exportTarget != UsbExportTarget.LOCAL_SD_ZIP),
                exportStereo = json.optBoolean("exportStereo", false),
                exportWavFormats = json.optJSONArray("exportWavFormats")?.let { formats ->
                    WavBitFormat.entries.filter { format ->
                        (0 until formats.length()).any { formats.optString(it) == format.name }
                    }.toSet()
                } ?: setOf(WavBitFormat.PCM_16BIT),
                busFxMode = busFxMode,
                midiLiveTarget = midiLiveTarget,
                tailLimitMode = tailLimitMode,
                dynamicsMode = dynamicsMode,
                masterColorMode = masterColorMode,
                orientationMode = orientationMode,
                targetProject = targetProject,
                keepLocksOnGenreChange = keepLocks,
                autoRollOnGenreChange = autoRoll,
                asciiTheme = asciiTheme,
                hapticsEnabled = haptics,
                drumPads = drumPads,
                sub808Pads = emptyList(),
                fmPads = emptyList(),
                modalPads = emptyList(),
                chipPads = emptyList(),
                additivePads = emptyList(),
                percPads = emptyList(),
                sfxPads = emptyList(),
                sfx2Pads = emptyList(),
                cuicaPads = emptyList(),
                clavesGuiroPads = emptyList(),
                bassDrumPads = emptyList(),
                snareDrumPads = emptyList(),
                cowbellAgogoPads = emptyList(),
                hiHatPads = emptyList(),
                membranePads = emptyList(),
                africanPercPads = emptyList(),
                asianPercPads = emptyList(),
                collectorBanks = listOf(emptyCollectorBank()),
                activeCollectorBankIndex = 0
            )
            snapshot to json
        }.getOrNull()
    }

    private fun restoreBank(tab: Int, prefix: String, manifest: JSONArray?): List<PadSlotUi> {
        if (manifest == null || manifest.length() == 0) return emptyList()
        val pads = runCatching { deserializePads(prefix, manifest) }.getOrDefault(emptyList())
        unreadableBanks = if (pads.size == 16) unreadableBanks - tab else unreadableBanks + tab
        return pads
    }

    fun loadDeferred(json: JSONObject): DeferredAppPads = synchronized(ioLock) {
        val collectorArr = json.optJSONArray("collectorBanks")
        val activeCollectorBankIdx = json.optInt("activeCollectorBankIndex", 0)
            .coerceIn(0, ((collectorArr?.length() ?: 1) - 1).coerceAtLeast(0))
        val restoredCollectorBanks = if (collectorArr != null && collectorArr.length() > 0) {
            val indices = listOf(activeCollectorBankIdx) + (0 until collectorArr.length()).filter { it != activeCollectorBankIdx }
            var remaining = COLLECTOR_PCM_LIMIT_BYTES
            val restored = indices.associateWith { bankIndex ->
                restoreCollectorSlots(bankIndex, emptyCollectorBank(), remaining) { slot ->
                    collectorArr.optJSONArray(bankIndex)?.optJSONObject(slot.index)
                }.also { bank ->
                    remaining -= bank.sumOf { collectorPadPcmBytes(it.kitPad) }
                }
            }
            List(collectorArr.length()) { restored.getValue(it) }
        } else {
            listOf(emptyCollectorBank())
        }

        fun safePads(tab: Int, prefix: String, key: String): List<PadSlotUi> =
            restoreBank(tab, prefix, json.optJSONArray(key))

        val batchQueue = deserializeBatchQueue(json.optJSONArray("batchQueue"))
        DeferredAppPads(
            sub808Pads = safePads(1, "sub808", "sub808Pads"),
            fmPads = safePads(2, "fm", "fmPads"),
            modalPads = safePads(3, "modal", "modalPads"),
            chipPads = safePads(4, "chip", "chipPads"),
            additivePads = safePads(5, "additive", "additivePads"),
            percPads = safePads(7, "perc", "percPads"),
            sfxPads = safePads(9, "sfx", "sfxPads"),
            sfx2Pads = safePads(21, "sfx2", "sfx2Pads"),
            cuicaPads = safePads(CuicaBank.TAB, "cuica", "cuicaPads"),
            clavesGuiroPads = safePads(ClavesGuiroBank.TAB, "clavesGuiro", "clavesGuiroPads"),
            bassDrumPads = safePads(DrumHitBank.BASS_DRUM.tab, "bassDrum", "bassDrumPads"),
            snareDrumPads = safePads(DrumHitBank.SNARE_DRUM.tab, "snareDrum", "snareDrumPads"),
            cowbellAgogoPads = safePads(DrumHitBank.COWBELL_AGOGO.tab, "cowbellAgogo", "cowbellAgogoPads"),
            hiHatPads = safePads(DrumHitBank.HI_HAT.tab, "hiHat", "hiHatPads"),
            membranePads = safePads(12, "membrane", "membranePads"),
            africanPercPads = safePads(17, "africanPerc", "africanPercPads"),
            asianPercPads = safePads(18, "asianPerc", "asianPercPads"),
            collectorBanks = restoredCollectorBanks,
            activeCollectorBankIndex = activeCollectorBankIdx,
            batchQueue = batchQueue,
            unreadableBatchCount = unreadableBatch.size,
            batchExportId = json.optString("batchExportId").ifEmpty { null }
        )
    }

    fun load(): RestoredAppSnapshot? = synchronized(ioLock) {
        val (startup, json) = loadStartup() ?: return null
        val deferred = loadDeferred(json)
        return startup.copy(
            sub808Pads = deferred.sub808Pads,
            fmPads = deferred.fmPads,
            modalPads = deferred.modalPads,
            chipPads = deferred.chipPads,
            additivePads = deferred.additivePads,
            percPads = deferred.percPads,
            sfxPads = deferred.sfxPads,
            sfx2Pads = deferred.sfx2Pads,
            cuicaPads = deferred.cuicaPads,
            clavesGuiroPads = deferred.clavesGuiroPads,
            bassDrumPads = deferred.bassDrumPads,
            snareDrumPads = deferred.snareDrumPads,
            cowbellAgogoPads = deferred.cowbellAgogoPads,
            hiHatPads = deferred.hiHatPads,
            membranePads = deferred.membranePads,
            africanPercPads = deferred.africanPercPads,
            asianPercPads = deferred.asianPercPads,
            collectorBanks = deferred.collectorBanks,
            activeCollectorBankIndex = deferred.activeCollectorBankIndex,
            batchQueue = deferred.batchQueue,
            batchExportId = deferred.batchExportId
        )
    }

    internal fun reloadDeferredCollectorPads(
        bankIndex: Int, bank: List<PadSlotUi>, available: Long
    ): List<PadSlotUi> = synchronized(ioLock) {
        restoreCollectorSlots(bankIndex, bank, available, cache = false) { slot ->
            if (slot.collectorMemoryDeferred) slot.collectorRecovery?.let(::JSONObject) else null
        }
    }

    private fun restoreCollectorSlots(
        bankIndex: Int, slots: List<PadSlotUi>, available: Long, cache: Boolean = true,
        recordFor: (PadSlotUi) -> JSONObject?
    ): List<PadSlotUi> {
        var remaining = available
        return slots.mapIndexed { index, slot ->
            val record = recordFor(slot) ?: return@mapIndexed slot
            if (record.optBoolean("empty", false)) return@mapIndexed slot
            val restored = runCatching {
                val storedIndex = record.optInt("index", index)
                require(storedIndex in 0..15)
                val fileName = "collector_%d_pad_%02d.pcm".format(Locale.ROOT, bankIndex, storedIndex)
                val pcmFile = resolvePadAudio(record, fileName)
                val stereoFile = PcmStorageIo.stereoFile(pcmFile)
                val pcmBytes = pcmFile.length()
                check(pcmFile.isFile && pcmBytes > 0 && pcmBytes % 2L == 0L)
                val stereoBytes = if (stereoFile.exists()) {
                    check(stereoFile.isFile && stereoFile.length() == pcmBytes * 2)
                    stereoFile.length()
                } else {
                    check(!record.optBoolean("stereo", false))
                    0L
                }
                if (pcmBytes > remaining || stereoBytes > remaining - pcmBytes) {
                    return@runCatching slot.copy(
                        kitPad = slot.kitPad.copy(name = "ON DISK"),
                        collectorRecovery = record.toString(),
                        collectorMemoryDeferred = true
                    )
                }
                val pcm = checkNotNull(PcmStorageIo.readShortArrayLE(pcmFile))
                check(pcm.isNotEmpty())
                val stereo = PcmStorageIo.readStereo(pcmFile, pcm.size)
                check(!record.optBoolean("stereo", false) || stereo != null)
                val pad = KitPad(
                    padIndex = index,
                    name = record.optString("name", "PAD %02d".format(Locale.ROOT, index + 1)),
                    pcm = pcm,
                    preserveRenderedAudio = true,
                    stereoPcm = stereo,
                    muteGroup = record.optInt("muteGroup", 0)
                )
                if (cache && versionedPcm.matches(pcmFile.name)) {
                    savedPads["collector_${bankIndex}_$index"] = SavedPad(pcmFile, pcm, stereo)
                }
                remaining -= collectorPadPcmBytes(pad)
                PadSlotUi(index, PadPatchStorage.restore(pad, record.optString("patch")), record.optBoolean("isLocked", false))
            }
            restored.getOrElse {
                slot.copy(
                    kitPad = slot.kitPad.copy(name = "UNREADABLE"),
                    collectorRecovery = record.toString(),
                    collectorMemoryDeferred = false
                )
            }
        }
    }

    private fun deserializePads(prefix: String, arr: JSONArray?): List<PadSlotUi> {
        if (arr == null || arr.length() != 16) return emptyList()
        val list = ArrayList<PadSlotUi>(16)
        for (i in 0 until 16) {
            val obj = arr.optJSONObject(i) ?: return emptyList()
            val idx = obj.optInt("index", i)
            if (idx !in 0..15) return emptyList()
            val fileName = "${prefix}_pad_%02d.pcm".format(Locale.ROOT, idx)
            val pcmFile = resolvePadAudio(obj, fileName)
            val pcm = if (pcmFile.exists() && pcmFile.length() == 0L) {
                ShortArray(0)
            } else {
                PcmStorageIo.readShortArrayLE(pcmFile) ?: return emptyList()
            }
            val stereo = PcmStorageIo.readStereo(pcmFile, pcm.size)
            check(!obj.optBoolean("stereo", false) || stereo != null)
            val pad = KitPad(
                padIndex = idx,
                name = obj.optString("name", "PAD %02d".format(Locale.ROOT, idx + 1)),
                pcm = pcm,
                preserveRenderedAudio = obj.optBoolean("preserveRenderedAudio", true),
                stereoPcm = stereo,
                muteGroup = obj.optInt("muteGroup", if (prefix == "sub808") ChokeGroups.BASS else 0)
            )
            if (versionedPcm.matches(pcmFile.name)) {
                savedPads["${prefix}_${idx}"] = SavedPad(pcmFile, pcm, stereo)
            }
            list.add(PadSlotUi(index = idx, kitPad = PadPatchStorage.restore(pad, obj.optString("patch")), isLocked = obj.optBoolean("isLocked", false)))
        }
        return list
    }

    private fun readKitTuning(data: JSONObject?): Map<Int, KitTuning> = buildMap {
        if (data == null) return@buildMap
        for (bank in DrumHitBank.entries) {
            val entry = data.optJSONObject(bank.tab.toString()) ?: continue
            val root = entry.optInt("root", -1)
            val scale = runCatching { MusicalScale.valueOf(entry.optString("scale")) }.getOrNull()
            if (root in 24..84 && scale != null) put(bank.tab, KitTuning(root, scale))
        }
    }

    private fun decodeGrooveSteps(array: JSONArray?, preserveOrder: Boolean = false): List<List<Int>>? {
        if (array?.length() != 16) return null
        return List(16) { step ->
            val pads = array.optJSONArray(step) ?: return null
            val indices = (0 until pads.length()).map { pads.optInt(it, -1) }
            if (preserveOrder) {
                if (indices.any { it !in 0..15 }) return null
                indices
            } else indices.filter { it in 0..15 }.distinct().sorted()
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String, fallback: T): T =
        runCatching { enumValueOf<T>(raw) }.getOrElse { fallback }
}
