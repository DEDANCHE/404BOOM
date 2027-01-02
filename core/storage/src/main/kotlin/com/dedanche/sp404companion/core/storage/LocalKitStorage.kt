package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.PadFloatAudio
import com.dedanche.sp404companion.core.audio.AdditiveDrumGenre
import com.dedanche.sp404companion.core.audio.AfricanPercGenre
import com.dedanche.sp404companion.core.audio.AsianPercGenre
import com.dedanche.sp404companion.core.audio.ChipDrumGenre
import com.dedanche.sp404companion.core.audio.ChipDrumSynth
import com.dedanche.sp404companion.core.audio.ChokeGroups
import com.dedanche.sp404companion.core.audio.DrumHitBank
import com.dedanche.sp404companion.core.audio.MalletBarSynth
import com.dedanche.sp404companion.core.audio.MalletGenre
import com.dedanche.sp404companion.core.audio.ArcadeGenre
import com.dedanche.sp404companion.core.audio.GlitchGenre
import com.dedanche.sp404companion.core.audio.ReggaeSkankGenre
import com.dedanche.sp404companion.core.audio.SfxGenre
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.FmDrumGenre
import com.dedanche.sp404companion.core.audio.HandPercGenre
import com.dedanche.sp404companion.core.audio.HybridDrumGenre
import com.dedanche.sp404companion.core.audio.TempoLimits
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

class LocalKitStorage(private val filesDir: File) {
    private val transferHistoryFile get() = File(filesDir, "usb-kit-history.txt")

    @Synchronized
    fun usbKitHistory(): List<String> {
        val file = transferHistoryFile
        if (!file.isFile || file.length() > 16384L) return emptyList()
        return file.readLines(Charsets.UTF_8).filter { it.length in 1..160 }.takeLast(20)
    }

    /** Summaries only. Never persist audio names, device identifiers or raw error text. */
    @Synchronized
    fun recordUsbKit(project: Int, bank: Char, result: String, sent: Int, resumed: Int, total: Int) {
        require(project in 1..16 && bank in 'A'..'J')
        require(sent >= 0 && resumed >= 0 && total >= 0)
        require(result in setOf("OK", "FAILED", "INTERRUPTED"))
        val date = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(java.util.Date())
        val entry = "$date  P$project/$bank  $result  NEW $sent  PRIOR $resumed  TOTAL $total"
        val rows = (usbKitHistory() + entry).takeLast(20)
        PcmStorageIo.writeAtomicBytes(transferHistoryFile, rows.joinToString("\n").toByteArray(Charsets.UTF_8))
    }

    // Store only the proposed slot numbers, never audio, permission or scan results.
    private fun routingFile(slot: Int): File {
        require(slot in 1..3)
        return File(filesDir, "usb-routing-$slot.bin")
    }

    @Synchronized
    fun saveRouting(slot: Int, routes: Map<Int, Int>, bank: Char?, project: Int) {
        require(routes.isNotEmpty() && routes.values.toSet().size == routes.size)
        require(project in 1..16 && (bank == null || bank in 'A'..'J'))
        val bytes = ByteArray(19)
        bytes[0] = 1
        bytes[1] = project.toByte()
        bytes[2] = (bank?.code ?: 0).toByte()
        for ((src, dst) in routes) {
            require(src in 0..15 && dst in 0..15)
            bytes[3 + src] = (dst + 1).toByte()
        }
        PcmStorageIo.writeAtomicBytes(routingFile(slot), bytes)
    }

    @Synchronized
    fun loadRouting(slot: Int, project: Int): Pair<Char?, Map<Int, Int>> {
        val file = routingFile(slot)
        check(file.length() == 19L) { "Empty or invalid preset" }
        val bytes = file.readBytes()
        check(bytes.size == 19 && bytes[0].toInt() == 1)
        check(bytes[1].toInt() == project) { "Preset belongs to project ${bytes[1]}" }
        val bank = bytes[2].toInt().takeIf { it != 0 }?.toChar()
        check(bank == null || bank in 'A'..'J')
        val routes = mutableMapOf<Int, Int>()
        for (src in 0..15) {
            val dst = bytes[src + 3].toInt()
            check(dst in 0..16)
            if (dst > 0) routes[src] = dst - 1
        }
        check(routes.isNotEmpty() && routes.values.toSet().size == routes.size)
        return bank to routes
    }

    companion object {
        // Serialize storage transactions across windows of the same process.
        private val ioLock = Any()
        const val COLLECTOR_PCM_LIMIT_BYTES = 48 * 1024 * 1024L

        fun collectorPadPcmBytes(pad: KitPad): Long {
            val mono = pad.pcm.size.toLong()
            val stereo = pad.stereoPcm?.size?.toLong() ?: 0L
            val floatMono = if (pad.monoFloatBinding() != null) mono else 0L
            val floatStereo = if (pad.stereoFloatBinding() != null) stereo else 0L
            return (mono + stereo) * Short.SIZE_BYTES + (floatMono + floatStereo) * Float.SIZE_BYTES
        }
    }

    private fun emptyStoredCollectorBank(): List<StoredPadSlot> =
        List(16) { index -> StoredPadSlot(index, KitPad(index, "---", ShortArray(0))) }

    data class DeferredAppPads(
        val collectorBanks: List<List<StoredPadSlot>>,
        val activeCollectorBankIndex: Int,
        val batchQueue: Map<Char, BatchBankEntry>,
        val unreadableBatchCount: Int,
        val batchExportId: String? = null
    )

    private val stateFile = File(filesDir, "sp404_ascii_state.json")
    private val kitDir = File(filesDir, "current_kit").apply { mkdirs() }
    private val recoveryJournal = LocalKitRecoveryJournal(filesDir, stateFile, kitDir)
    private data class SavedPad(
        val file: File,
        val mono: ShortArray,
        val stereo: ShortArray?,
        val monoFloat: PadFloatAudio? = null,
        val stereoFloat: PadFloatAudio? = null,
        val patch: SavedPatch? = null
    )
    private class SavedPatch(val source: KitPad, val json: String?)
    private fun SavedPad.filesIntact(): Boolean {
        fun available(pcm: File, samples: Int, high: Boolean): Boolean =
            pcm.isFile && pcm.length() == samples * 2L &&
                (!high || (PcmStorageIo.floatFile(pcm).isFile && PcmStorageIo.floatFile(pcm).length() == samples * 4L))
        return available(file, mono.size, monoFloat != null) &&
            (stereo == null || available(PcmStorageIo.stereoFile(file), stereo.size, stereoFloat != null))
    }

    private val savedPads = mutableMapOf<String, SavedPad>()
    private val unreadableBatch = mutableMapOf<Char, JSONObject>()
    @Volatile private var unreadableBanks = emptySet<Int>()

    fun isBankAwaitingRecovery(tab: Int): Boolean = tab in unreadableBanks

    fun hasUnreadableBatchBanks(except: Set<Char>): Boolean = synchronized(ioLock) {
        unreadableBatch.keys.any { it !in except }
    }

    fun discardUnreadableBatch() = synchronized(ioLock) { unreadableBatch.clear() }

    private val versionedPcm get() = recoveryJournal.versionedPcm

    fun hasSessionRecoveryArchive(): Boolean = synchronized(ioLock) {
        recoveryJournal.hasRecoveryArchive()
    }

    private var loadedRevision: String? = null

    private fun withWriterLock(write: () -> Boolean): Boolean = synchronized(ioLock) {
        try {
            java.io.RandomAccessFile(File(filesDir, ".kit.lock"), "rw").use { guard ->
                val lock = guard.channel.tryLock() ?: return@synchronized false
                lock.use { write() }
            }
        } catch (_: java.io.IOException) {
            false
        } catch (_: java.nio.channels.OverlappingFileLockException) {
            false
        }
    }

    fun save(state: KitSaveRequest): Boolean {
        return withWriterLock {
            val revision = java.util.UUID.randomUUID().toString()
            val nextPads = mutableMapOf<String, SavedPad>()
            val newFiles = mutableListOf<File>()
            var manifestReplaced = false
            val result = runCatching {
                // An older window must not publish over another window's newer kit.
                val previous = recoveryJournal.loadPreviousManifestForSave(loadedRevision)
                val retainedAudio = mutableSetOf<String>()
                fun retainAudio(record: JSONObject?) {
                    val file = record?.optString("audioFile").orEmpty()
                    if (versionedPcm.matches(file) && !file.endsWith("_stereo.pcm")) {
                        retainedAudio.add(file)
                        retainedAudio.add(file.removeSuffix(".pcm") + "_stereo.pcm")
                    }
                }
                fun bankPads(key: String, prefix: String, pads: List<StoredPadSlot>): JSONArray {
                    val existing = previous.optJSONArray(key)
                        ?: if (key == "drumPads") previous.optJSONArray("pads") else null
                    if (pads.isEmpty() && existing != null) {
                        for (index in 0 until existing.length()) {
                            val record = existing.optJSONObject(index)
                            if (key in state.unlockDeferredBankKeys) record?.put("isLocked", false)
                            retainAudio(record)
                        }
                        return existing
                    }
                    return serializePads(prefix, pads, nextPads, newFiles)
                }
                val root = JSONObject().apply {
                    state.selectedGenreNames.forEach { (key, value) -> put(key, value) }
                    put("selectedScale", state.selectedScaleName)
                    put("rootNote", state.rootNote)
                    put("kitTuning", JSONObject().apply {
                        for ((tab, tuning) in state.kitTuning) {
                            put(tab.toString(), JSONObject().put("root", tuning.rootNote).put("scale", tuning.scale.name))
                        }
                    })
                    state.seedHexByKey.forEach { (key, value) -> put(key, value) }
                    put("exportTarget", state.exportTargetName)
                    put("exportAsZip", state.exportAsZip)
                    put("exportStereo", state.exportStereo)
                    put("exportUsb404Banks", state.exportUsb404Banks)
                    state.lastExportBank?.let { put("lastExportBank", it.toString()) }
                    put("exportWavFormats", JSONArray(state.exportWavFormatNames))
                    put("busFxMode", state.busFxModeName)
                    put("midiLiveTarget", state.midiLiveTargetName)
                    put("tailLimitMode", state.tailLimitModeName)
                    put("dynamicsMode", state.dynamicsModeName)
                    put("masterColorMode", state.masterColorModeName)
                    put("orientationMode", state.orientationModeName)
                    put("targetProject", state.targetProject)
                    put("keepLocksOnGenreChange", state.keepLocksOnGenreChange)
                    put("autoRollOnGenreChange", state.autoRollOnGenreChange)
                    put("asciiTheme", state.asciiThemeName)
                    put("desktopThemeRevision", state.desktopThemeRevision)
                    put("hapticsEnabled", state.hapticsEnabled)
                    state.resolvedGenreNames.forEach { (key, value) -> put(key, value) }
                    state.kitBpmOverride?.let { put("kitBpmOverride", it) }

                    for (bank in state.engineBanks) {
                        put(bank.storageKey, bankPads(bank.storageKey, bank.storagePrefix, bank.pads))
                    }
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
                        val pads = serializePads("batch_$bank", entry.pads.map { StoredPadSlot(it.padIndex, it) },
                            nextPads, newFiles, collector = true)
                        queue.put(serializeBatchBank(entry, pads))
                    }
                    put("batchQueue", queue)
                    put("batchExportId", state.batchExportId)
                }
                if (newFiles.isNotEmpty()) PcmStorageIo.syncDirectory(kitDir)
                root.put("sessionRevision", revision)
                val manifest = root.toString().toByteArray(Charsets.UTF_8)
                check(manifest.size <= 16 * 1024 * 1024) { "Session manifest too large" }
                PcmStorageIo.writeAtomicBytes(stateFile, manifest)
                manifestReplaced = true
                loadedRevision = revision
                PcmStorageIo.syncDirectory(filesDir)
                retainedAudio
            }
            if (result.isSuccess) {
                savedPads.clear()
                savedPads.putAll(nextPads)
                unreadableBatch.keys.removeAll(state.batchQueue.keys)
                val retained = result.getOrThrow()
                val archived = recoveryJournal.archivedAudioFiles()
                val live = nextPads.values.flatMap {
                    val stereoFile = PcmStorageIo.stereoFile(it.file)
                    listOf(
                        it.file,
                        stereoFile,
                        PcmStorageIo.floatFile(it.file),
                        PcmStorageIo.floatFile(stereoFile)
                    )
                }.toSet()
                val staleBefore = System.currentTimeMillis() - 24L * 60 * 60 * 1000
                kitDir.listFiles()?.forEach { file ->
                    val basePcmName = if (file.name.endsWith(".f32")) "${file.name.removeSuffix(".f32")}.pcm" else file.name
                    if ((archived != null && recoveryJournal.versionedAudio.matches(file.name) && file !in live &&
                            basePcmName !in retained && basePcmName !in archived) ||
                        (archived != null && file.isFile && file.lastModified() in 1L..staleBefore &&
                            ((file.name.startsWith(".audio_") && (file.name.endsWith(".tmp") || file.name.endsWith(".rollback"))) ||
                            file.name.endsWith(".pcm.tmp")))) {
                        file.delete()
                    }
                }
                filesDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.lastModified() in 1L..staleBefore &&
                        file.name.startsWith(".sp404_ascii_") && file.name.endsWith(".tmp")) {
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
                BatchBankEntry(bank, record.getString("engine"), record.getString("genre"), record.getString("seed"),
                    record.getInt("bpm"), record.getBoolean("is808"), slots.map { it.kitPad },
                    record.optInt("collector", -1).takeIf { it >= 0 }, config)
            }.getOrNull()
            if (restored == null) unreadableBatch[bank] = record else put(bank, restored)
        }
    }

    private fun serializePads(
        prefix: String,
        pads: List<StoredPadSlot>,
        nextPads: MutableMap<String, SavedPad>,
        newFiles: MutableList<File>,
        collector: Boolean = false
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
                val monoFloat = pad.monoFloatBinding()
                val stereoFloat = pad.stereoFloatBinding()
                val saved = if (cached != null &&
                    cached.mono === pad.pcm &&
                    cached.stereo === pad.stereoPcm &&
                    cached.monoFloat === monoFloat &&
                    cached.stereoFloat === stereoFloat && cached.filesIntact()
                ) {
                    cached
                } else {
                    val mono = File(kitDir, "audio_${java.util.UUID.randomUUID()}.pcm")
                    val stereo = pad.stereoPcm
                    require(stereo == null || stereo.size.toLong() == pad.pcm.size * 2L)
                    PcmStorageIo.writeNewSessionPcm(mono, pad.pcm)
                    newFiles.add(mono)
                    monoFloat?.resolve(pad.pcm)?.let { samples ->
                        PcmStorageIo.writeNewSessionFloat(mono, samples)
                        newFiles.add(PcmStorageIo.floatFile(mono))
                    }
                    if (stereo != null) {
                        val stereoFile = PcmStorageIo.stereoFile(mono)
                        PcmStorageIo.writeNewSessionPcm(stereoFile, stereo)
                        newFiles.add(stereoFile)
                        stereoFloat?.resolve(stereo)?.let { samples ->
                            PcmStorageIo.writeNewSessionFloat(stereoFile, samples)
                            newFiles.add(PcmStorageIo.floatFile(stereoFile))
                        }
                    }
                    SavedPad(mono, pad.pcm, stereo, monoFloat, stereoFloat)
                }
                val patch = saved.patch?.takeIf { it.source === pad } ?: SavedPatch(pad, PadPatchStorage.encode(pad))
                nextPads[key] = if (saved.patch === patch) saved else saved.copy(patch = patch)
                metadata.put("audioFile", saved.file.name)
                metadata.put("stereo", saved.stereo != null)
                metadata.put("preserveRenderedAudio", pad.preserveRenderedAudio)
                patch.json?.let { metadata.put("patch", it) }
            }
            put(metadata)
        }
    }

    private fun resolvePadAudio(metadata: JSONObject, legacyName: String): File {
        val name = metadata.optString("audioFile", legacyName)
        check(name == legacyName || (versionedPcm.matches(name) && !name.endsWith("_stereo.pcm")))
        return File(kitDir, name)
    }

    private fun readStoredFloat(pcm: File): FloatArray? = runCatching {
        if (versionedPcm.matches(pcm.name)) PcmStorageIo.readSessionFloat(pcm) else PcmStorageIo.readFloatAudio(pcm)
    }.getOrNull()

    fun loadStartup(): Pair<RestoredAppSnapshot, JSONObject>? = synchronized(ioLock) {
        return runCatching {
            val json = recoveryJournal.startupManifest()
            loadedRevision = recoveryJournal.openedRevision
            if (json == null) return null
            val drumGenre = KitFlavor.fromSaved(
                json.optString("selectedDrumGenre").ifEmpty { json.optString("selectedGenre") }
            ) ?: KitFlavor.TR808_TRAP_DRILL
            val sub808Genre = enumOrDefault(json.optString("selected808Genre"), Sub808Genre.TRAP_DRILL)
            val fmGenre = enumOrDefault(json.optString("selectedFmGenre"), FmDrumGenre.DIGITONE_CLUB)
            val modalGenre = enumOrDefault(json.optString("selectedModalGenre"), ModalDrumGenre.AMAPIANO_LOG)
            val hybridGenre = enumOrDefault(json.optString("selectedHybridGenre"), HybridDrumGenre.BOOM_BAP_NY)
            val chipGenre = ChipDrumSynth.parseGenre(json.optString("selectedChipGenre"), ChipDrumGenre.GAMEBOY_DMG)
            val additiveGenre = enumOrDefault(json.optString("selectedAdditiveGenre"), AdditiveDrumGenre.CRYSTAL_GLASS)
            val percGenre = enumOrDefault(json.optString("selectedPercGenre"), HandPercGenre.SALSA_CUBANA)
            val membraneGenre = enumOrDefault(json.optString("selectedMembraneGenre"), MembraneDrumGenre.TAIKO_CINEMA)
            val africanPercGenre = enumOrDefault(json.optString("selectedAfricanPercGenre"), AfricanPercGenre.WEST_AFRICAN_MANDE)
            val asianPercGenre = enumOrDefault(json.optString("selectedAsianPercGenre"), AsianPercGenre.TAIKO_MATSURI)
            val malletGenre = enumOrDefault(json.optString("selectedMalletGenre"), MalletGenre.CONCERT_MARIMBA)
            val skankGenre = enumOrDefault(json.optString("selectedSkankGenre"), ReggaeSkankGenre.GUITAR)
            val sfxGenre = enumOrDefault(json.optString("selectedSfxGenre"), SfxGenre.ANY)
            val arcadeGenre = enumOrDefault(json.optString("selectedArcadeGenre"), ArcadeGenre.ANY)
            val glitchGenre = enumOrDefault(json.optString("selectedGlitchGenre"), GlitchGenre.ANY)
            val vintageDrumGenre = VintageDrumSynth.parseGenre(json.optString("selectedVintageDrumGenre"), VintageDrumGenre.DMX_SYNTH)
            val scale = enumOrDefault(json.optString("selectedScale"), MusicalScale.NATURAL_MINOR)
            val rootNote = json.optInt("rootNote", 36).coerceIn(24, 84)
            val drumSeedHex = json.optString("drumSeedHex").ifEmpty { json.optString("currentSeedHex", "0404") }
            val sub808SeedHex = json.optString("sub808SeedHex", "0808")
            val fmSeedHex = json.optString("fmSeedHex", "0F04")
            val modalSeedHex = json.optString("modalSeedHex", "0D04")
            val chipSeedHex = json.optString("chipSeedHex", "0C04")
            val additiveSeedHex = json.optString("additiveSeedHex", "0A04")
            val percSeedHex = json.optString("percSeedHex", "0E04")
            val bassDrumSeedHex = json.optString("bassDrumSeedHex", "B402")
            val snareDrumSeedHex = json.optString("snareDrumSeedHex", "5A12")
            val cowbellAgogoSeedHex = json.optString("cowbellAgogoSeedHex", "C8A0")
            val hiHatSeedHex = json.optString("hiHatSeedHex", "A817")
            val handclapSeedHex = json.optString("handclapSeedHex", "C1A9")
            val skankSeedHex = json.optString("skankSeedHex", "5CA4")
            val sfxSeedHex = json.optString("sfxSeedHex", "5F70")
            val arcadeSeedHex = json.optString("arcadeSeedHex", "A8C2")
            val glitchSeedHex = json.optString("glitchSeedHex", "D47A")
            val membraneSeedHex = json.optString("membraneSeedHex", "0D90")
            val africanPercSeedHex = json.optString("africanPercSeedHex", "0AF8")
            val asianPercSeedHex = json.optString("asianPercSeedHex", "0A51")
            val malletSeedHex = json.optString("malletSeedHex", "0B47")
            val vintageDrumSeedHex = json.optString("vintageDrumSeedHex", "1981")
            val exportTarget = enumOrDefault(json.optString("exportTarget"), UsbExportTarget.DIRECT_BANK)
            val busFxMode = enumOrDefault(json.optString("busFxMode"), BusFxRoutingMode.ALL_BUS1)
            val midiLiveTarget = enumOrDefault(json.optString("midiLiveTarget"), UsbMidiLiveTarget.OFF)
            val tailLimitMode = enumOrDefault(json.optString("tailLimitMode"), TailLimitMode.FULL)
            val dynamicsMode = enumOrDefault(json.optString("dynamicsMode"), KitDynamicsMode.HARD_127)
            val masterColorMode = enumOrDefault(json.optString("masterColorMode"), MasterColorMode.CLEAN)
            val orientationModeName = json.optString("orientationMode", "AUTO")
            val targetProject = json.optInt("targetProject", 1).coerceIn(1, 16)
            val keepLocks = json.optBoolean("keepLocksOnGenreChange", true)
            val autoRoll = json.optBoolean("autoRollOnGenreChange", true)
            val asciiThemeName = json.optString("asciiTheme", "PRISM")
            val desktopThemeRevision = json.optInt("desktopThemeRevision", 0)
            val haptics = json.optBoolean("hapticsEnabled", true)

            unreadableBanks = emptySet()
            val drumPads = loadEnginePads(json, 0)
            val snapshot = RestoredAppSnapshot(
                resolvedDrumGenre = KitFlavor.fromSaved(json.optString("resolvedDrumGenre")),
                resolved808Genre = runCatching { Sub808Genre.valueOf(json.optString("resolved808Genre")) }.getOrNull(),
                resolvedFmGenre = runCatching { FmDrumGenre.valueOf(json.optString("resolvedFmGenre")) }.getOrNull(),
                resolvedModalGenre = runCatching { ModalDrumGenre.valueOf(json.optString("resolvedModalGenre")) }.getOrNull(),
                resolvedHybridGenre = runCatching { HybridDrumGenre.valueOf(json.optString("resolvedHybridGenre")) }.getOrNull(),
                resolvedChipGenre = ChipDrumSynth.parseGenreOrNull(json.optString("resolvedChipGenre")),
                resolvedAdditiveGenre = runCatching { AdditiveDrumGenre.valueOf(json.optString("resolvedAdditiveGenre")) }.getOrNull(),
                resolvedPercGenre = runCatching { HandPercGenre.valueOf(json.optString("resolvedPercGenre")) }.getOrNull(),
                resolvedMembraneGenre = runCatching { MembraneDrumGenre.valueOf(json.optString("resolvedMembraneGenre")) }.getOrNull(),
                resolvedAfricanPercGenre = runCatching { AfricanPercGenre.valueOf(json.optString("resolvedAfricanPercGenre")) }.getOrNull(),
                resolvedAsianPercGenre = runCatching { AsianPercGenre.valueOf(json.optString("resolvedAsianPercGenre")) }.getOrNull(),
                resolvedMalletGenre = runCatching { MalletGenre.valueOf(json.optString("resolvedMalletGenre")) }.getOrNull(),
                resolvedSkankGenre = runCatching { ReggaeSkankGenre.valueOf(json.optString("resolvedSkankGenre")) }.getOrNull(),
                resolvedSfxGenre = runCatching { SfxGenre.valueOf(json.optString("resolvedSfxGenre")) }.getOrNull(),
                resolvedArcadeGenre = runCatching { ArcadeGenre.valueOf(json.optString("resolvedArcadeGenre")) }.getOrNull(),
                resolvedGlitchGenre = runCatching { GlitchGenre.valueOf(json.optString("resolvedGlitchGenre")) }.getOrNull(),
                resolvedVintageDrumGenre = VintageDrumSynth.parseGenreOrNull(json.optString("resolvedVintageDrumGenre")),
                kitBpmOverride = (
                    json.optInt("kitBpmOverride").takeIf { it > 0 }
                        ?: json.optInt("grooveBpmOverride").takeIf { it > 0 }
                    )?.let(TempoLimits::clamp),
                selectedDrumGenre = drumGenre,
                selected808Genre = sub808Genre,
                selectedFmGenre = fmGenre,
                selectedModalGenre = modalGenre,
                selectedHybridGenre = hybridGenre,
                selectedChipGenre = chipGenre,
                selectedAdditiveGenre = additiveGenre,
                selectedPercGenre = percGenre,
                selectedMembraneGenre = membraneGenre,
                selectedAfricanPercGenre = africanPercGenre,
                selectedAsianPercGenre = asianPercGenre,
                selectedMalletGenre = malletGenre,
                selectedSkankGenre = skankGenre,
                selectedSfxGenre = sfxGenre,
                selectedArcadeGenre = arcadeGenre,
                selectedGlitchGenre = glitchGenre,
                selectedVintageDrumGenre = vintageDrumGenre,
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
                bassDrumSeedHex = bassDrumSeedHex,
                snareDrumSeedHex = snareDrumSeedHex,
                cowbellAgogoSeedHex = cowbellAgogoSeedHex,
                hiHatSeedHex = hiHatSeedHex,
                handclapSeedHex = handclapSeedHex,
                skankSeedHex = skankSeedHex,
                sfxSeedHex = sfxSeedHex,
                arcadeSeedHex = arcadeSeedHex,
                glitchSeedHex = glitchSeedHex,
                membraneSeedHex = membraneSeedHex,
                africanPercSeedHex = africanPercSeedHex,
                asianPercSeedHex = asianPercSeedHex,
                malletSeedHex = malletSeedHex,
                vintageDrumSeedHex = vintageDrumSeedHex,
                exportTarget = exportTarget,
                exportAsZip = json.optBoolean("exportAsZip", exportTarget != UsbExportTarget.LOCAL_SD_ZIP),
                exportStereo = json.optBoolean("exportStereo", true),
                exportUsb404Banks = json.optBoolean("exportUsb404Banks", true),
                lastExportBank = json.optString("lastExportBank", "").firstOrNull()?.takeIf { it in 'A'..'J' },
                exportWavFormats = json.optJSONArray("exportWavFormats")?.let { formats ->
                    WavBitFormat.normalizeExports(WavBitFormat.entries.filter { format ->
                        (0 until formats.length()).any { formats.optString(it) == format.name }
                    }.toSet()).ifEmpty { setOf(WavBitFormat.PCM_16BIT) }
                } ?: setOf(WavBitFormat.PCM_16BIT),
                busFxMode = busFxMode,
                midiLiveTarget = midiLiveTarget,
                tailLimitMode = tailLimitMode,
                dynamicsMode = dynamicsMode,
                masterColorMode = masterColorMode,
                orientationModeName = orientationModeName,
                targetProject = targetProject,
                keepLocksOnGenreChange = keepLocks,
                autoRollOnGenreChange = autoRoll,
                asciiThemeName = asciiThemeName,
                desktopThemeRevision = desktopThemeRevision,
                hapticsEnabled = haptics,
                drumPads = drumPads,
                sub808Pads = emptyList(),
                fmPads = emptyList(),
                modalPads = emptyList(),
                chipPads = emptyList(),
                additivePads = emptyList(),
                percPads = emptyList(),
                bassDrumPads = emptyList(),
                snareDrumPads = emptyList(),
                cowbellAgogoPads = emptyList(),
                hiHatPads = emptyList(),
                handclapPads = emptyList(),
                skankPads = emptyList(),
                sfxPads = emptyList(),
                arcadePads = emptyList(),
                glitchPads = emptyList(),
                membranePads = emptyList(),
                africanPercPads = emptyList(),
                asianPercPads = emptyList(),
                malletPads = emptyList(),
                vintageDrumPads = emptyList(),
                collectorBanks = listOf(emptyStoredCollectorBank()),
                activeCollectorBankIndex = 0
            )
            snapshot to json
        }.getOrNull()
    }

    private fun restoreBank(tab: Int, prefix: String, manifest: JSONArray?): List<StoredPadSlot> {
        if (manifest == null || manifest.length() == 0) return emptyList()
        val restored = runCatching { deserializePads(prefix, manifest) }.getOrDefault(emptyList())
        val incompatibleHybrid = tab == 3 && restored.any { it.kitPad.hybridPatch == null || it.kitPad.modalPatch != null }
        val incompatibleMallet = tab == MalletBarSynth.TAB && restored.any { it.kitPad.malletPatch?.refined != true }
        val pads = if (incompatibleMallet || incompatibleHybrid || (tab == VintageDrumSynth.TAB && restored.any { it.kitPad.vintageDrumPatch == null })) {
            emptyList()
        } else restored
        unreadableBanks = if (pads.size == 16) unreadableBanks - tab else unreadableBanks + tab
        return pads
    }

    fun loadEnginePads(json: JSONObject, tabId: Int): List<StoredPadSlot> = synchronized(ioLock) {
        val descriptor = requireNotNull(StoredEngineDescriptors.all.firstOrNull { it.tabId == tabId }) {
            "Unknown stored engine tab: $tabId"
        }
        val manifest = json.optJSONArray(descriptor.storageKey)
            ?: if (tabId == 0) json.optJSONArray("pads") else null
        restoreBank(descriptor.tabId, descriptor.storagePrefix, manifest)
    }

    fun loadDeferred(json: JSONObject): DeferredAppPads = synchronized(ioLock) {
        val collectorArr = json.optJSONArray("collectorBanks")
        val activeCollectorBankIdx = json.optInt("activeCollectorBankIndex", 0)
            .coerceIn(0, ((collectorArr?.length() ?: 1) - 1).coerceAtLeast(0))
        val restoredCollectorBanks = if (collectorArr != null && collectorArr.length() > 0) {
            val indices = listOf(activeCollectorBankIdx) + (0 until collectorArr.length()).filter { it != activeCollectorBankIdx }
            var remaining = COLLECTOR_PCM_LIMIT_BYTES
            val restored = indices.associateWith { bankIndex ->
                restoreCollectorSlots(bankIndex, emptyStoredCollectorBank(), remaining) { slot ->
                    collectorArr.optJSONArray(bankIndex)?.optJSONObject(slot.index)
                }.also { bank ->
                    remaining -= bank.sumOf { collectorPadPcmBytes(it.kitPad) }
                }
            }
            List(collectorArr.length()) { restored.getValue(it) }
        } else {
            listOf(emptyStoredCollectorBank())
        }

        val batchQueue = deserializeBatchQueue(json.optJSONArray("batchQueue"))
        DeferredAppPads(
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
            sub808Pads = loadEnginePads(json, 1),
            fmPads = loadEnginePads(json, 2),
            modalPads = loadEnginePads(json, 3),
            chipPads = loadEnginePads(json, 4),
            additivePads = loadEnginePads(json, 5),
            percPads = loadEnginePads(json, 7),
            bassDrumPads = loadEnginePads(json, 24),
            snareDrumPads = loadEnginePads(json, 25),
            cowbellAgogoPads = loadEnginePads(json, 26),
            hiHatPads = loadEnginePads(json, 27),
            handclapPads = loadEnginePads(json, 32),
            skankPads = loadEnginePads(json, 34),
            sfxPads = loadEnginePads(json, 35),
            arcadePads = loadEnginePads(json, 36),
            glitchPads = loadEnginePads(json, 37),
            membranePads = loadEnginePads(json, 12),
            africanPercPads = loadEnginePads(json, 17),
            asianPercPads = loadEnginePads(json, 18),
            malletPads = loadEnginePads(json, 28),
            vintageDrumPads = loadEnginePads(json, 31),
            collectorBanks = deferred.collectorBanks,
            activeCollectorBankIndex = deferred.activeCollectorBankIndex,
            batchQueue = deferred.batchQueue,
            batchExportId = deferred.batchExportId
        )
    }

    fun reloadDeferredCollectorPads(
        bankIndex: Int, bank: List<StoredPadSlot>, available: Long, pads: Set<Int>? = null
    ): List<StoredPadSlot> = synchronized(ioLock) {
        restoreCollectorSlots(bankIndex, bank, available, cache = false) { slot ->
            if (slot.collectorMemoryDeferred && (pads == null || slot.index in pads)) {
                slot.collectorRecovery?.let(::JSONObject)
            } else null
        }
    }

    private fun restoreCollectorSlots(
        bankIndex: Int, slots: List<StoredPadSlot>, available: Long, cache: Boolean = true,
        recordFor: (StoredPadSlot) -> JSONObject?
    ): List<StoredPadSlot> {
        var remaining = available
        return slots.mapIndexed { index, slot ->
            val record = recordFor(slot) ?: return@mapIndexed slot
            if (record.optBoolean("empty", false)) return@mapIndexed slot
            fun deferredSlot() = slot.copy(
                kitPad = slot.kitPad.copy(name = "ON DISK"),
                collectorRecovery = record.toString(),
                collectorMemoryDeferred = true
            )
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
                // Each Float32 sidecar has one sample for each 16-bit PCM value.
                val monoExtra = if (PcmStorageIo.floatFile(pcmFile).isFile) pcmBytes * 2L else 0L
                val stereoExtra = if (stereoBytes > 0 && PcmStorageIo.floatFile(stereoFile).isFile) stereoBytes * 2L else 0L
                if (pcmBytes > remaining || stereoBytes > remaining - pcmBytes ||
                    monoExtra + stereoExtra > remaining - pcmBytes - stereoBytes
                ) {
                    return@runCatching deferredSlot()
                }
                val pcm = checkNotNull(PcmStorageIo.readShortArrayLE(pcmFile))
                check(pcm.isNotEmpty())
                val stereo = PcmStorageIo.readStereo(pcmFile, pcm.size)
                check(!record.optBoolean("stereo", false) || stereo != null)
                val monoFloat = readStoredFloat(pcmFile)
                val stereoFloat = if (stereo != null) readStoredFloat(stereoFile) else null
                var pad = KitPad(
                    padIndex = index,
                    name = record.optString("name", "PAD %02d".format(Locale.ROOT, index + 1)),
                    pcm = pcm,
                    preserveRenderedAudio = record.optBoolean("preserveRenderedAudio", true),
                    stereoPcm = stereo,
                    muteGroup = record.optInt("muteGroup", 0)
                )
                if (monoFloat != null && monoFloat.size == pcm.size) pad = pad.withFloatAudio(monoFloat)
                if (stereo != null && stereoFloat != null && stereoFloat.size == stereo.size) pad = pad.withStereoFloatAudio(stereoFloat)
                val required = collectorPadPcmBytes(pad)
                if (required > remaining) {
                    return@runCatching deferredSlot()
                }
                if (cache && versionedPcm.matches(pcmFile.name)) {
                    savedPads["collector_${bankIndex}_$index"] = SavedPad(pcmFile, pcm, stereo, pad.monoFloatBinding(), pad.stereoFloatBinding())
                }
                remaining -= required
                StoredPadSlot(index, PadPatchStorage.restore(pad, record.optString("patch")), record.optBoolean("isLocked", false))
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

    private fun deserializePads(prefix: String, arr: JSONArray?): List<StoredPadSlot> {
        if (arr == null || arr.length() != 16) return emptyList()
        val list = ArrayList<StoredPadSlot>(16)
        val seen = BooleanArray(16)
        val pendingSaved = ArrayList<Pair<String, SavedPad>>(16)
        for (i in 0 until 16) {
            val obj = arr.optJSONObject(i) ?: return emptyList()
            val idx = obj.optInt("index", i)
            if (idx !in 0..15 || seen[idx]) return emptyList()
            seen[idx] = true
            if (obj.optBoolean("empty", false)) {
                list.add(StoredPadSlot(idx, KitPad(padIndex = idx, name = "---", pcm = ShortArray(0)), false))
                continue
            }
            val fileName = "${prefix}_pad_%02d.pcm".format(Locale.ROOT, idx)
            val pcmFile = resolvePadAudio(obj, fileName)
            val pcm = if (pcmFile.exists() && pcmFile.length() == 0L) {
                ShortArray(0)
            } else {
                PcmStorageIo.readShortArrayLE(pcmFile) ?: return emptyList()
            }
            val stereo = PcmStorageIo.readStereo(pcmFile, pcm.size)
            check(!obj.optBoolean("stereo", false) || stereo != null)
            val monoFloat = readStoredFloat(pcmFile)
            val stereoFloat = if (stereo != null) readStoredFloat(PcmStorageIo.stereoFile(pcmFile)) else null
            var pad = KitPad(
                padIndex = idx,
                name = obj.optString("name", "PAD %02d".format(Locale.ROOT, idx + 1)),
                pcm = pcm,
                preserveRenderedAudio = obj.optBoolean("preserveRenderedAudio", true),
                stereoPcm = stereo,
                muteGroup = obj.optInt("muteGroup", if (prefix == "sub808") ChokeGroups.BASS else 0)
            )
            if (monoFloat != null && monoFloat.size == pcm.size) pad = pad.withFloatAudio(monoFloat)
            if (stereo != null && stereoFloat != null && stereoFloat.size == stereo.size) pad = pad.withStereoFloatAudio(stereoFloat)
            if (versionedPcm.matches(pcmFile.name)) {
                pendingSaved.add("${prefix}_${idx}" to SavedPad(pcmFile, pcm, stereo, pad.monoFloatBinding(), pad.stereoFloatBinding()))
            }
            list.add(StoredPadSlot(index = idx, kitPad = PadPatchStorage.restore(pad, obj.optString("patch")), isLocked = obj.optBoolean("isLocked", false)))
        }
        for ((k, v) in pendingSaved) savedPads[k] = v
        list.sortBy { it.index }
        return list
    }

    private fun readKitTuning(data: JSONObject?): Map<Int, KitTuning> = buildMap {
        if (data == null) return@buildMap
        for (descriptor in StoredEngineDescriptors.all) {
            val entry = data.optJSONObject(descriptor.tabId.toString()) ?: continue
            val root = entry.optInt("root", -1)
            val scale = runCatching { MusicalScale.valueOf(entry.optString("scale")) }.getOrNull()
            if (root in 24..84 && scale != null) put(descriptor.tabId, KitTuning(root, scale))
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String, fallback: T): T =
        runCatching { enumValueOf<T>(raw) }.getOrElse { fallback }
}
