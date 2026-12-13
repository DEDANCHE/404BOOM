package com.dedanche.sp404companion.ui.viewmodel

import android.app.Application

import com.dedanche.sp404companion.core.storage.PcmStorageIo
import com.dedanche.sp404companion.core.storage.PlatformDocumentSink
import com.dedanche.sp404companion.core.storage.PlatformDocumentSource
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.dedanche.sp404companion.core.audio.AudioDecoder
import com.dedanche.sp404companion.core.audio.DrumSynth
import com.dedanche.sp404companion.core.trxs.FormatT8kT6k
import com.dedanche.sp404companion.core.trxs.KitData
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.trxs.TrDspProcessor
import com.dedanche.sp404companion.core.trxs.TrSampleClassifier
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel.Companion.VALID_ENGINE_TABS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Locale

private const val TRXS_AUTOSAVE_DIR = "trxs_autosave"
private const val TR6S_AUTOSAVE_FILE = "active_tr6s.t6k"
private const val TR8S_AUTOSAVE_FILE = "active_tr8s.t8k"
private const val SHARED_ZIP_DIR = "shared_zips"
private const val MAX_KIT_FILE_READ_BYTES = 24L * 1024L * 1024L
private const val MAX_AUDIO_FILE_READ_BYTES = 24L * 1024L * 1024L

private val SUPPORTED_AUDIO_EXTS = setOf(".wav", ".mp3", ".flac", ".ogg", ".m4a", ".aac", ".aif", ".aiff")

// Process-wide autosave coordination so a recreated ViewModel cleanly drains any closing writer first.
private val trXsGlobalPersistLock = Mutex()
@Volatile private var closingTr6sWriter: Job? = null
@Volatile private var closingTr8sWriter: Job? = null

private fun trXsAutosaveFile(app: Application, machine: MachineType): File {
    val dir = File(app.filesDir, TRXS_AUTOSAVE_DIR)
    if (!dir.exists()) dir.mkdirs()
    return File(dir, if (machine == MachineType.TR_6S) TR6S_AUTOSAVE_FILE else TR8S_AUTOSAVE_FILE)
}

private fun queryUriSize(app: Application, uri: Uri): Long? = runCatching {
    app.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
        val idx = c.getColumnIndex(OpenableColumns.SIZE)
        if (idx >= 0 && c.moveToFirst() && !c.isNull(idx)) c.getLong(idx) else null
    }
}.getOrNull()

private fun queryDisplayNameIo(app: Application, uri: Uri): String {
    runCatching {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) {
                val raw = c.getString(idx).orEmpty().trim()
                if (raw.isNotBlank()) return raw
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/').orEmpty()
}

private fun readHeader4(app: Application, uri: Uri): ByteArray? = runCatching {
    app.contentResolver.openInputStream(uri)?.use { stream ->
        val buf = ByteArray(4)
        var read = 0
        while (read < 4) {
            val n = stream.read(buf, read, 4 - read)
            if (n <= 0) break
            read += n
        }
        if (read == 4) buf else null
    }
}.getOrNull()

private fun readBytesBounded(app: Application, uri: Uri, maxBytes: Long): ByteArray {
    val reportedSize = queryUriSize(app, uri)
    require(reportedSize == null || reportedSize <= maxBytes) {
        "FILE TOO LARGE (${(reportedSize ?: 0L) / (1024 * 1024)} MB > ${maxBytes / (1024 * 1024)} MB)"
    }
    val stream = app.contentResolver.openInputStream(uri) ?: error("CANNOT OPEN FILE")
    stream.use { input ->
        val out = ByteArrayOutputStream(minOf((reportedSize ?: 65536L).coerceAtLeast(1024L), 1024L * 1024L).toInt())
        val buf = ByteArray(16384)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            require(total <= maxBytes) {
                "FILE TOO LARGE (> ${maxBytes / (1024 * 1024)} MB)"
            }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}

private fun openOutputStreamTruncating(app: Application, uri: Uri): OutputStream =
    runCatching { app.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
        ?: app.contentResolver.openOutputStream(uri)
        ?: error("CANNOT OPEN OUTPUT URI")

private fun estimateAllocatedBytes(sampleShorts: Int): Int {
    val raw = sampleShorts * 2
    if (raw <= 0) return 0
    return ((raw + KitData.BLOCK_SIZE - 1) / KitData.BLOCK_SIZE) * KitData.BLOCK_SIZE
}

internal fun RandomPadGeneratorViewModel.startTrXsAutosaveWritersImpl() {
    fun launchWriter(machine: MachineType, channel: kotlinx.coroutines.channels.Channel<Unit>, prevWriter: Job?): Job {
        return sessionIoScope.launch {
            prevWriter?.join()
            while (channel.receiveCatching().isSuccess) {
                withTimeoutOrNull(250L) { sessionClosing.await() }
                channel.tryReceive()
                trXsGlobalPersistLock.withLock {
                    runCatchingCancellable {
                        val cur = _state.value
                        val kit = (if (machine == MachineType.TR_6S) cur.tr6sKit else cur.tr8sKit).deepCopy()
                        val file = trXsAutosaveFile(appContext, machine)
                        check(!kit.exceedsKitLimit) { "KIT EXCEEDS 12 MB" }
                        PcmStorageIo.writeAtomicBytes(file, FormatT8kT6k.serializeAutosave(kit))
                    }.onFailure { error ->
                        _state.update { it.copy(statusMessage = "ERR AUTOSAVE ${machine.displayName}: ${error.message ?: "WRITE FAILED"}") }
                    }
                }
            }
        }
    }
    tr6sWriterJob = launchWriter(MachineType.TR_6S, tr6sPersistRequests, closingTr6sWriter).also { w ->
        w.invokeOnCompletion { if (closingTr6sWriter === w) closingTr6sWriter = null }
    }
    tr8sWriterJob = launchWriter(MachineType.TR_8S, tr8sPersistRequests, closingTr8sWriter).also { w ->
        w.invokeOnCompletion { if (closingTr8sWriter === w) closingTr8sWriter = null }
    }
}

internal fun RandomPadGeneratorViewModel.markClosingTrXsWritersImpl() {
    closingTr6sWriter = tr6sWriterJob
    closingTr8sWriter = tr8sWriterJob
}

internal fun RandomPadGeneratorViewModel.markTrXsUserTouched(machine: MachineType) {
    if (machine == MachineType.TR_6S) tr6sUserTouched.set(true) else tr8sUserTouched.set(true)
}

internal fun RandomPadGeneratorViewModel.scheduleTrXsAutosave(machine: MachineType) {
    markTrXsUserTouched(machine)
    if (machine == MachineType.TR_6S) {
        tr6sPersistRequests.trySend(Unit)
    } else {
        tr8sPersistRequests.trySend(Unit)
    }
}

internal fun RandomPadGeneratorViewModel.loadTrXsAutosavesImpl() {
    trXsRestoreJob = viewModelScope.launch(Dispatchers.IO) {
        closingTr6sWriter?.join()
        closingTr8sWriter?.join()
        val app = appContext
        val (loaded6, loaded8) = trXsGlobalPersistLock.withLock {
            val k6 = if (!tr6sUserTouched.get()) runCatching {
                val f = trXsAutosaveFile(app, MachineType.TR_6S)
                if (f.isFile && f.length() in (FormatT8kT6k.HEADER_SIZE + 1L)..MAX_KIT_FILE_READ_BYTES) {
                    FormatT8kT6k.readKitBytes(f.readBytes(), f.name).takeIf { it.machine == MachineType.TR_6S }
                } else null
            }.getOrNull() else null

            val k8 = if (!tr8sUserTouched.get()) runCatching {
                val f = trXsAutosaveFile(app, MachineType.TR_8S)
                if (f.isFile && f.length() in (FormatT8kT6k.HEADER_SIZE + 1L)..MAX_KIT_FILE_READ_BYTES) {
                    FormatT8kT6k.readKitBytes(f.readBytes(), f.name).takeIf { it.machine == MachineType.TR_8S }
                } else null
            }.getOrNull() else null
            k6 to k8
        }

        if (loaded6 != null || loaded8 != null) {
            withContext(Dispatchers.Main.immediate) {
                _state.update { cur ->
                    val apply6 = loaded6 != null && !tr6sUserTouched.get()
                    val apply8 = loaded8 != null && !tr8sUserTouched.get()
                    if (!apply6 && !apply8) cur
                    else cur.copy(
                        tr6sKit = if (apply6) loaded6!! else cur.tr6sKit,
                        tr8sKit = if (apply8) loaded8!! else cur.tr8sKit,
                        tr6sRevision = cur.tr6sRevision + if (apply6) 1L else 0L,
                        tr8sRevision = cur.tr8sRevision + if (apply8) 1L else 0L,
                        tr6sGeneration = cur.tr6sGeneration + if (apply6) 1L else 0L,
                        tr8sGeneration = cur.tr8sGeneration + if (apply8) 1L else 0L
                    )
                }
            }
        }
    }
}

internal fun RandomPadGeneratorViewModel.selectTrXsMachineImpl(machine: MachineType) {
    trXsAudioPlayer.stop()
    trXsDspJob?.cancel()
    _state.update { cur ->
        val kit = if (machine == MachineType.TR_6S) cur.tr6sKit else cur.tr8sKit
        cur.copy(
            trXsActiveMachine = machine,
            trXsSelectedPadIndex = cur.trXsSelectedPadIndex.coerceIn(0, (kit.padCount - 1).coerceAtLeast(0)),
            statusMessage = "${machine.displayName}: ${kit.name} (${kit.userSampleCount}/${kit.padCount})"
        )
    }
}

internal fun RandomPadGeneratorViewModel.openTrXsTabWithMachineImpl(machine: MachineType) {
    _state.update { cur ->
        val kit = if (machine == MachineType.TR_6S) cur.tr6sKit else cur.tr8sKit
        cur.copy(
            trXsActiveMachine = machine,
            trXsSelectedPadIndex = cur.trXsSelectedPadIndex.coerceIn(0, (kit.padCount - 1).coerceAtLeast(0))
        )
    }
    setTab(EngineTab.TR_XS_TAB_ID)
}

internal fun RandomPadGeneratorViewModel.toggleTrDropLinkBothImpl() {
    _state.update { cur ->
        val next = !cur.trDropLinkBoth
        cur.copy(
            trDropLinkBoth = next,
            statusMessage = if (next) "DROP LINK: TR-6S + TR-8S SIMULTANEOUS" else "DROP LINK: SEPARATE TR-6S / TR-8S"
        )
    }
}

internal fun RandomPadGeneratorViewModel.selectTrXsPadImpl(idx: Int) {
    _state.update { cur ->
        val maxIdx = (cur.activeTrXsKit.padCount - 1).coerceAtLeast(0)
        cur.copy(trXsSelectedPadIndex = idx.coerceIn(0, maxIdx))
    }
}

internal fun RandomPadGeneratorViewModel.setTrXsKitNameImpl(machine: MachineType, newName: String) {
    val clean = newName.take(16).uppercase(Locale.ROOT)
    markTrXsUserTouched(machine)
    var changed = false
    _state.update { cur ->
        val active = if (machine == MachineType.TR_6S) cur.tr6sKit else cur.tr8sKit
        if (active.name == clean) return@update cur
        changed = true
        val updated = active.shallowCopyWithUpdatedSlot(newName = clean)
        cur.copy(
            tr6sKit = if (machine == MachineType.TR_6S) updated else cur.tr6sKit,
            tr8sKit = if (machine == MachineType.TR_8S) updated else cur.tr8sKit
        )
    }
    if (changed) scheduleTrXsAutosave(machine)
}

internal fun RandomPadGeneratorViewModel.updateTrXsPadParamsImpl(
    padIndex: Int,
    level: Int? = null,
    pan: Int? = null,
    decay: Int? = null,
    tune: Int? = null
) {
    val machine = _state.value.trXsActiveMachine
    markTrXsUserTouched(machine)
    _state.update { cur ->
        val active = if (machine == MachineType.TR_6S) cur.tr6sKit else cur.tr8sKit
        if (padIndex !in 0 until active.padCount) return@update cur
        val updated = active.shallowCopyWithUpdatedSlot(slotIndex = padIndex) { slot ->
            level?.let { slot.level = it.coerceIn(0, 127) }
            pan?.let { slot.pan = it.coerceIn(0, 127) }
            decay?.let { slot.decay = it.coerceIn(0, 127) }
            tune?.let { slot.tune = it.coerceIn(-100, 100) }
        }
        cur.copy(
            tr6sKit = if (machine == MachineType.TR_6S) updated else cur.tr6sKit,
            tr8sKit = if (machine == MachineType.TR_8S) updated else cur.tr8sKit
        )
    }
    scheduleTrXsAutosave(machine)
}

internal fun RandomPadGeneratorViewModel.copyTrXsPadImpl(sourceIdx: Int, targetIdx: Int) {
    trXsDspJob?.cancel()
    val cur = _state.value
    val active = cur.activeTrXsKit
    if (sourceIdx !in 0 until active.padCount || targetIdx !in 0 until active.padCount || sourceIdx == targetIdx) return
    val src = active.slots[sourceIdx]
    val dst = active.slots[targetIdx]
    val projectedBytes = active.totalAllocatedBytes - dst.allocatedBytes + src.allocatedBytes
    if (projectedBytes > KitData.MAX_KIT_BYTES) {
        _state.update {
            it.copy(statusMessage = "ERR: COPY EXCEEDS 12 MB (96 BLK). USE [1BLK] OR CLEAR A PAD.")
        }
        return
    }
    val copy = active.deepCopy()
    copy.copyPad(sourceIdx, targetIdx)
    updateTrXsKitImpl(
        copy,
        statusOverride = "COPIED ${copy.slots[sourceIdx].padId} -> ${copy.slots[targetIdx].padId}",
        resetUndo = false,
        switchActiveMachine = false
    )
}

internal fun RandomPadGeneratorViewModel.updateTrXsKitImpl(
    updated: KitData,
    statusOverride: String? = null,
    resetUndo: Boolean = false,
    switchActiveMachine: Boolean = false,
    resetSelectedPad: Boolean = false
) {
    val machine = updated.machine
    markTrXsUserTouched(machine)
    _state.update { cur ->
        val next6 = if (machine == MachineType.TR_6S) updated else cur.tr6sKit
        val next8 = if (machine == MachineType.TR_8S) updated else cur.tr8sKit
        val nextActiveMachine = if (switchActiveMachine) machine else cur.trXsActiveMachine
        val activeKit = if (nextActiveMachine == MachineType.TR_6S) next6 else next8
        val nextPadIdx = if (resetSelectedPad) 0 else cur.trXsSelectedPadIndex.coerceIn(0, (activeKit.padCount - 1).coerceAtLeast(0))
        cur.copy(
            trXsActiveMachine = nextActiveMachine,
            tr6sKit = next6,
            tr8sKit = next8,
            trXsSelectedPadIndex = nextPadIdx,
            tr6sGeneration = cur.tr6sGeneration + if (resetUndo && machine == MachineType.TR_6S) 1L else 0L,
            tr8sGeneration = cur.tr8sGeneration + if (resetUndo && machine == MachineType.TR_8S) 1L else 0L,
            tr6sRevision = cur.tr6sRevision + if (resetUndo && machine == MachineType.TR_6S) 1L else 0L,
            tr8sRevision = cur.tr8sRevision + if (resetUndo && machine == MachineType.TR_8S) 1L else 0L,
            statusMessage = statusOverride ?: cur.statusMessage
        )
    }
    scheduleTrXsAutosave(machine)
}

internal fun RandomPadGeneratorViewModel.runTrXsDspAsyncImpl(
    busyStatus: String,
    transform: (KitData, () -> Unit) -> Pair<KitData, String>?,
    onCommitted: () -> Unit = {}
) {
    val baseKitRef = _state.value.activeTrXsKit
    val targetMachine = baseKitRef.machine
    val beforeBytes = baseKitRef.totalAllocatedBytes
    val snapshot = baseKitRef.deepCopy()
    trXsDspJob?.cancel()
    _state.update { it.copy(statusMessage = busyStatus) }
    trXsDspJob = viewModelScope.launch(Dispatchers.Default) {
        val dspContext = coroutineContext
        val result = runCatchingCancellable { transform(snapshot, dspContext::ensureActive) }
        withContext(Dispatchers.Main.immediate) {
            ensureActive()
            result.fold(
                onSuccess = { pair ->
                    if (pair == null) return@fold
                    val (updated, msg) = pair
                    // Verify kit hasn't been replaced while DSP ran
                    val liveKit = if (targetMachine == MachineType.TR_6S) _state.value.tr6sKit else _state.value.tr8sKit
                    if (liveKit !== baseKitRef) return@fold
                    // Allow size-reducing DSP even if kit was already over 12 MB so user can recover it
                    if (updated.totalAllocatedBytes > KitData.MAX_KIT_BYTES && updated.totalAllocatedBytes > beforeBytes) {
                        _state.update {
                            it.copy(statusMessage = "ERR: EXCEEDS 12 MB (96 BLK) KIT LIMIT. USE [1BLK]/[22K].")
                        }
                    } else {
                        onCommitted()
                        updateTrXsKitImpl(updated, statusOverride = msg, resetUndo = false, switchActiveMachine = false)
                    }
                },
                onFailure = { err ->
                    _state.update { it.copy(statusMessage = "ERR DSP: ${err.message ?: "FAILED"}") }
                }
            )
        }
    }
}

private fun RandomPadGeneratorViewModel.cancelTrXsBackgroundJobs() {
    trXsDspJob?.cancel()
    trXsOpenJob?.cancel()
    trXsSampleLoadJob?.cancel()
    trXsFolderLoadJob?.cancel()
}

internal fun RandomPadGeneratorViewModel.convertActiveTrXsKitImpl(src: KitData, target: KitData) {
    val current = _state.value
    val destination = if (src.machine == MachineType.TR_8S) current.tr6sKit else current.tr8sKit
    if (current.activeTrXsKit !== src || destination !== target) {
        _state.update { it.copy(statusMessage = "CONVERSION CANCELLED: KIT CHANGED") }
        return
    }
    trXsAudioPlayer.stop()
    cancelTrXsBackgroundJobs()
    val targetMachine = target.machine
    val converted = FormatT8kT6k.convertKitMachine(src, targetMachine)
    updateTrXsKitImpl(
        converted,
        statusOverride = "CONVERTED -> ${targetMachine.displayName} (${converted.userSampleCount}/${converted.padCount})",
        resetUndo = true,
        switchActiveMachine = true,
        resetSelectedPad = true
    )
}

internal fun RandomPadGeneratorViewModel.clearActiveTrXsKitImpl() {
    trXsAudioPlayer.stop()
    cancelTrXsBackgroundJobs()
    val machine = _state.value.trXsActiveMachine
    val fresh = KitData(
        machine = machine,
        name = if (machine == MachineType.TR_6S) "TR6S KIT" else "TR8S KIT"
    )
    updateTrXsKitImpl(
        fresh,
        statusOverride = "CLEANED ${machine.displayName} KIT (909 ROM)",
        resetUndo = true,
        switchActiveMachine = false,
        resetSelectedPad = true
    )
}

internal fun RandomPadGeneratorViewModel.dropPadToTrXsImpl(
    sourcePadIndex: Int,
    targetMachine: MachineType,
    sendToBoth: Boolean = _state.value.trDropLinkBoth
) {
    val initial = _state.value
    if (initial.isExporting) return
    val initialTab = initial.activeTab
    val isFromEngine = initialTab in VALID_ENGINE_TABS
    val isFromCollector = initialTab == EngineTab.COLLECTOR_TAB_ID
    if (!isFromEngine && !isFromCollector) return
    val initialSrc = initial.activePads.getOrNull(sourcePadIndex) ?: return
    if (initialSrc.isEmptyCollectorSlot()) return

    val srcPad = initialSrc.kitPad.deepCopyAudio(padIndex = sourcePadIndex)
    val rawName = srcPad.name.trim().ifEmpty { "PAD_%02d".format(Locale.ROOT, sourcePadIndex + 1) }

    viewModelScope.launch(Dispatchers.Default) {
        trXsRestoreJob?.join()
        val resampleContext = coroutineContext
        val res = runCatchingCancellable {
            val (interleaved, channels) = srcPad.stereoPcm?.takeIf { it.size >= 2 }?.let { it to 2 }
                ?: (srcPad.pcm to 1)
            require(interleaved.isNotEmpty()) { "EMPTY AUDIO PAD" }
            val resampled44k = TrDspProcessor.resample(
                audio = interleaved,
                srcRate = DrumSynth.SAMPLE_RATE,
                dstRate = 44100,
                channels = channels,
                checkCancelled = resampleContext::ensureActive
            )
            require(resampled44k.isNotEmpty()) { "RESAMPLE PRODUCED EMPTY AUDIO" }
            val allocBytes = estimateAllocatedBytes(resampled44k.size)
            require(allocBytes <= KitData.MAX_SAMPLE_BYTES) { "SAMPLE EXCEEDS 4 MB TR-Xs LIMIT" }
            Triple(resampled44k, channels, allocBytes)
        }

        val (resampled44k, channels, allocBytes) = res.getOrElse { err ->
            withContext(Dispatchers.Main.immediate) {
                _state.update { it.copy(statusMessage = "ERR DROP: ${err.message ?: "FAILED"}") }
            }
            return@launch
        }

        val cleanName = rawName.take(16).uppercase(Locale.ROOT)
        val targets = if (sendToBoth) listOf(MachineType.TR_6S, MachineType.TR_8S) else listOf(targetMachine)

        withContext(Dispatchers.Main.immediate) {
            var committedTab: Int? = null
            var committedUnlockedPads: List<PadSlotUi>? = null
            val touchedMachines = mutableListOf<MachineType>()

            _state.update { current ->
                committedTab = null
                committedUnlockedPads = null
                touchedMachines.clear()
                if (current.isExporting) return@update current

                var next6 = current.tr6sKit
                var next8 = current.tr8sKit
                val placedNotes = mutableListOf<String>()
                val rejectedNotes = mutableListOf<String>()

                for (machine in targets) {
                    val tag = machine.displayName
                    val replaced = if (machine == MachineType.TR_6S) {
                        initial.tr6sGeneration != current.tr6sGeneration
                    } else {
                        initial.tr8sGeneration != current.tr8sGeneration
                    }
                    if (replaced) {
                        rejectedNotes.add("$tag KIT CHANGED")
                        continue
                    }
                    val baseKit = if (machine == MachineType.TR_6S) next6 else next8
                    val (slotIdx, cat) = TrSampleClassifier.findDropTargetSlot(
                        kit = baseKit,
                        sampleName = rawName,
                        fallbackSelectedIdx = if (current.trXsActiveMachine == machine) current.trXsSelectedPadIndex else 0
                    )
                    val existingBytes = baseKit.slots[slotIdx].allocatedBytes
                    val projectedTotal = baseKit.totalAllocatedBytes - existingBytes + allocBytes
                    if (projectedTotal > KitData.MAX_KIT_BYTES) {
                        rejectedNotes.add("$tag FULL (12MB)")
                        continue
                    }

                    val wasOccupied = baseKit.slots[slotIdx].isUserSample
                    val updatedKit = baseKit.shallowCopyWithUpdatedSlot(slotIndex = slotIdx) { slot ->
                        slot.audio = resampled44k.clone()
                        slot.sampleRate = 44100
                        slot.channels = channels
                        slot.romToneId = null
                        slot.name = cleanName
                        slot.category = cat
                    }
                    if (machine == MachineType.TR_6S) next6 = updatedKit else next8 = updatedKit
                    touchedMachines.add(machine)
                    val prefix = if (wasOccupied) "REPL " else ""
                    placedNotes.add("$prefix$tag [${updatedKit.slots[slotIdx].padId}] (${updatedKit.userSampleCount}/${updatedKit.padCount})")
                }

                if (placedNotes.isEmpty()) {
                    return@update current.copy(statusMessage = "ERR: ${rejectedNotes.joinToString(" | ")}")
                }

                // Do NOT discard drop if user already tapped another tab; only unlock source pad if still present.
                val canUnlockSource = isFromEngine && current.padsForTab(initialTab).getOrNull(sourcePadIndex) === initialSrc
                val baseState = if (canUnlockSource) {
                    val (unlockedState, unlockedPads) = withUnlockedSourcePadPure(current, initialTab, sourcePadIndex)
                    committedTab = initialTab
                    committedUnlockedPads = unlockedPads
                    unlockedState
                } else {
                    current
                }
                val suffix = buildString {
                    if (rejectedNotes.isNotEmpty()) append(" | ${rejectedNotes.joinToString(", ")}")
                    if (canUnlockSource) append(" [SRC UNLOCKED]")
                }
                baseState.copy(
                    tr6sKit = next6,
                    tr8sKit = next8,
                    tr6sRevision = baseState.tr6sRevision + if (MachineType.TR_6S in touchedMachines) 1L else 0L,
                    tr8sRevision = baseState.tr8sRevision + if (MachineType.TR_8S in touchedMachines) 1L else 0L,
                    statusMessage = "ADD ${cleanName.take(10)} -> ${placedNotes.joinToString(" + ")}$suffix"
                )
            }

            if (committedTab != null && committedUnlockedPads != null) {
                updateHistoryForTab(committedTab!!, committedUnlockedPads!!)
                persistAsync()
            }
            touchedMachines.forEach { scheduleTrXsAutosave(it) }
        }
    }
}

internal fun RandomPadGeneratorViewModel.prepareTrXsKitSaveImpl(): String? {
    val kit = _state.value.activeTrXsKit
    if (kit.userSampleCount == 0 || kit.exceedsKitLimit) return null
    pendingTrXsExportKit = kit.deepCopy()
    val safe = kit.name.trim().replace(Regex("[^A-Za-z0-9_\\-]+"), "_").trim('_').ifEmpty { "USER_KIT" }
    return "$safe${kit.extension}"
}

internal fun RandomPadGeneratorViewModel.prepareTrXsSdZipExportImpl(): String? {
    val kit = _state.value.activeTrXsKit
    if (kit.userSampleCount == 0 || kit.exceedsKitLimit) return null
    pendingTrXsSdZip = kit.deepCopy()
    val safe = kit.name.trim().replace(Regex("[^A-Za-z0-9_\\-]+"), "_").trim('_').ifEmpty { "USER_KIT" }
    val tag = if (kit.machine == MachineType.TR_6S) "TR6S" else "TR8S"
    return "${safe}_${tag}_SD.zip"
}

private fun readHeader4(source: PlatformDocumentSource): ByteArray? = runCatching {
    source.openInputStream()?.use { stream ->
        val buf = ByteArray(4)
        var read = 0
        while (read < 4) {
            val n = stream.read(buf, read, 4 - read)
            if (n <= 0) break
            read += n
        }
        if (read == 4) buf else null
    }
}.getOrNull()

private fun readBytesBounded(source: PlatformDocumentSource, maxBytes: Long): ByteArray {
    val reportedSize = source.sizeBytes
    require(reportedSize == null || reportedSize <= maxBytes) {
        "FILE TOO LARGE (${(reportedSize ?: 0L) / (1024 * 1024)} MB > ${maxBytes / (1024 * 1024)} MB)"
    }
    val stream = source.openInputStream() ?: error("CANNOT OPEN FILE")
    stream.use { input ->
        val out = ByteArrayOutputStream(minOf((reportedSize ?: 65536L).coerceAtLeast(1024L), 1024L * 1024L).toInt())
        val buf = ByteArray(16384)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            require(total <= maxBytes) {
                "FILE TOO LARGE (> ${maxBytes / (1024 * 1024)} MB)"
            }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}

internal fun RandomPadGeneratorViewModel.openTrXsKitImpl(
    source: PlatformDocumentSource?,
    switchToTrXsTab: Boolean = false
) {
    if (source == null) return
    cancelTrXsBackgroundJobs()
    val before = _state.value
    _state.update { it.copy(statusMessage = "OPENING TR-Xs KIT...") }
    trXsOpenJob = viewModelScope.launch(Dispatchers.IO) {
        val res = runCatchingCancellable {
            val displayName = source.displayName
            val magic = readHeader4(source)
            require(magic != null && String(magic, Charsets.US_ASCII) == "T8K ") {
                "NOT A VALID .T8K / .T6K KIT FILE"
            }
            val bytes = readBytesBounded(source, MAX_KIT_FILE_READ_BYTES)
            FormatT8kT6k.readKitBytes(bytes, pathHint = displayName)
        }
        withContext(Dispatchers.Main.immediate) {
            ensureActive()
            res.fold(
                onSuccess = { loaded ->
                    val current = _state.value
                    val changed = if (loaded.machine == MachineType.TR_6S) {
                        current.tr6sKit !== before.tr6sKit
                    } else {
                        current.tr8sKit !== before.tr8sKit
                    }
                    if (changed) {
                        _state.update { it.copy(statusMessage = "OPEN CANCELLED: KIT CHANGED DURING LOAD") }
                        return@fold
                    }
                    updateTrXsKitImpl(
                        loaded,
                        statusOverride = "OPENED ${loaded.machine.displayName} '${loaded.name}' (${loaded.userSampleCount}/${loaded.padCount})",
                        resetUndo = true,
                        switchActiveMachine = true,
                        resetSelectedPad = true
                    )
                    if (switchToTrXsTab) setTab(EngineTab.TR_XS_TAB_ID)
                },
                onFailure = { err ->
                    _state.update { it.copy(statusMessage = "ERR TR-Xs OPEN: ${err.message ?: "INVALID FILE"}") }
                }
            )
        }
    }
}

internal fun RandomPadGeneratorViewModel.saveTrXsKitImpl(sink: PlatformDocumentSink?) {
    val snapshot = pendingTrXsExportKit
    pendingTrXsExportKit = null
    if (sink == null) return
    val kit = snapshot ?: return showExpiredFileExport()
    if (kit.userSampleCount == 0) {
        _state.update { it.copy(statusMessage = "ERR: LOAD AT LEAST 1 SAMPLE BEFORE SAVING ${kit.extension.uppercase(Locale.ROOT)}") }
        return
    }
    if (kit.totalAllocatedBytes > KitData.MAX_KIT_BYTES) {
        _state.update { it.copy(statusMessage = "ERR: KIT EXCEEDS 12 MB (96 BLK). USE [AUTO-FIT].") }
        return
    }
    viewModelScope.launch(Dispatchers.IO) {
        val res = runCatchingCancellable {
            val bytes = FormatT8kT6k.serializeKit(kit)
            val out = checkNotNull(sink.openOutputStream()) { "CANNOT OPEN OUTPUT" }
            out.use { it.write(bytes) }
        }
        withContext(Dispatchers.Main.immediate) {
            _state.update {
                it.copy(
                    statusMessage = res.fold(
                        onSuccess = { "SAVED ${kit.machine.displayName} '${kit.name}${kit.extension}' (${kit.totalAllocatedBlocks} BLK)" },
                        onFailure = { err -> "ERR SAVE: ${err.message ?: "WRITE FAILED"}" }
                    )
                )
            }
        }
    }
}

internal fun RandomPadGeneratorViewModel.exportTrXsSdZipImpl(sink: PlatformDocumentSink?) {
    val snapshot = pendingTrXsSdZip
    pendingTrXsSdZip = null
    if (sink == null) return
    val kit = snapshot ?: return showExpiredFileExport()
    if (kit.userSampleCount == 0) {
        _state.update { it.copy(statusMessage = "ERR: LOAD AT LEAST 1 SAMPLE BEFORE SD ZIP EXPORT") }
        return
    }
    if (kit.totalAllocatedBytes > KitData.MAX_KIT_BYTES) {
        _state.update { it.copy(statusMessage = "ERR: KIT EXCEEDS 12 MB (96 BLK). USE [AUTO-FIT].") }
        return
    }
    viewModelScope.launch(Dispatchers.IO) {
        val res = runCatchingCancellable {
            val out = checkNotNull(sink.openOutputStream()) { "CANNOT OPEN OUTPUT" }
            out.use {
                FormatT8kT6k.exportSdCardZip(kit, it, includeWavs = true)
            }
        }
        withContext(Dispatchers.Main.immediate) {
            _state.update {
                it.copy(
                    statusMessage = res.fold(
                        onSuccess = { "EXPORTED ${kit.machine.displayName} SD ZIP (${kit.userSampleCount} WAV + ${kit.extension})" },
                        onFailure = { err -> "ERR SD ZIP: ${err.message ?: "EXPORT FAILED"}" }
                    )
                )
            }
        }
    }
}

internal fun RandomPadGeneratorViewModel.buildTrXsShareZipImpl(onReady: (File, KitData) -> Unit) {
    val kit = _state.value.activeTrXsKit.deepCopy()
    if (kit.userSampleCount == 0) {
        _state.update { it.copy(statusMessage = "ERR: LOAD AT LEAST 1 SAMPLE BEFORE SHARING") }
        return
    }
    if (kit.totalAllocatedBytes > KitData.MAX_KIT_BYTES) {
        _state.update { it.copy(statusMessage = "ERR: KIT EXCEEDS 12 MB (96 BLK). USE [AUTO-FIT].") }
        return
    }
    trXsShareJob?.cancel()
    trXsShareJob = viewModelScope.launch(Dispatchers.IO) {
        val res = runCatchingCancellable {
            val app = appContext
            val shareDir = File(app.cacheDir, SHARED_ZIP_DIR).apply { mkdirs() }
            // Receivers may open a FileProvider URI long after the chooser returns.
            val cutoff = System.currentTimeMillis() - java.util.concurrent.TimeUnit.DAYS.toMillis(1)
            shareDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith("_SD_Ready.zip") && file.lastModified() in 1L..cutoff) {
                    file.delete()
                }
            }
            val safeName = kit.name.trim().replace(Regex("[^a-zA-Z0-9_]+"), "_").trim('_').ifEmpty { "USER_KIT" }
            val tag = if (kit.machine == MachineType.TR_6S) "TR6S" else "TR8S"
            val cacheFile = File.createTempFile("${safeName}_${tag}_", "_SD_Ready.zip", shareDir)
            try {
                FileOutputStream(cacheFile).use { fos ->
                    FormatT8kT6k.exportSdCardZip(kit, fos, includeWavs = true)
                }
                coroutineContext.ensureActive()
                cacheFile
            } catch (failure: Throwable) {
                cacheFile.delete()
                throw failure
            }
        }
        withContext(Dispatchers.Main.immediate) {
            ensureActive()
            res.fold(
                onSuccess = { file -> onReady(file, kit) },
                onFailure = { err ->
                    _state.update { it.copy(statusMessage = "ERR SHARE: ${err.message ?: "FAILED"}") }
                }
            )
        }
    }
}

private suspend fun decodeUriForTrXs(
    app: Application,
    uri: Uri,
    checkCancelled: () -> Unit = {}
): Triple<ShortArray, Int, Int> {
    checkCancelled()
    val magic = readHeader4(app, uri)?.let { String(it, Charsets.US_ASCII) }
    val wav = if (magic == "RIFF" || magic == "RF64") {
        TrDspProcessor.parseWavInfo(readBytesBounded(app, uri, MAX_AUDIO_FILE_READ_BYTES), forHardware = true, checkCancelled = checkCancelled)
    } else null

    var highResolution: FloatArray? = null
    val (rawAudio, srcRate, channels) = if (wav != null) {
        Triple(wav.audio, wav.sampleRate, wav.channels.coerceIn(1, 2))
    } else {
        val reportedSize = queryUriSize(app, uri)
        require(reportedSize == null || reportedSize <= MAX_AUDIO_FILE_READ_BYTES) {
            "FILE TOO LARGE (${(reportedSize ?: 0L) / (1024 * 1024)} MB > 24 MB)"
        }
        val decoded = AudioDecoder.decode(app, uri).getOrThrow()
        highResolution = decoded.pcmFloat?.takeIf { it.size == decoded.pcmData.size }
        Triple(decoded.pcmData, decoded.sampleRate, decoded.channels.coerceIn(1, 2))
    }
    checkCancelled()
    val targetSr = if (srcRate == 22050) 22050 else 44100
    val srcFrames = rawAudio.size.toLong() / channels
    val estDstShorts = (srcFrames * targetSr / srcRate).coerceAtLeast(1L) * channels
    val estAllocBytes = ((estDstShorts * 2L + FormatT8kT6k.BLOCK_SIZE - 1L) / FormatT8kT6k.BLOCK_SIZE) * FormatT8kT6k.BLOCK_SIZE
    require(estAllocBytes <= KitData.MAX_SAMPLE_BYTES.toLong()) {
        "SAMPLE EXCEEDS 4 MB HARDWARE LIMIT (${estAllocBytes / 1024L} KB)"
    }
    val resampled = highResolution?.let {
        TrDspProcessor.toTrPcm(it, channels, srcRate, targetSr, checkCancelled)
    } ?: if (srcRate != targetSr) {
        TrDspProcessor.resample(rawAudio, srcRate, targetSr, channels, checkCancelled)
    } else rawAudio
    require(resampled.isNotEmpty()) { "EMPTY AUDIO FILE" }

    val allocBytes = estimateAllocatedBytes(resampled.size)
    require(allocBytes <= KitData.MAX_SAMPLE_BYTES) {
        "SAMPLE EXCEEDS 4 MB HARDWARE LIMIT (${allocBytes / 1024} KB)"
    }
    return Triple(resampled, targetSr, channels)
}

internal fun RandomPadGeneratorViewModel.loadTrXsSampleUriImpl(uri: Uri?) {
    if (uri == null) return
    cancelTrXsBackgroundJobs()
    val snap = _state.value
    val targetMachine = snap.trXsActiveMachine
    val targetPadIdx = snap.trXsSelectedPadIndex
    _state.update { it.copy(statusMessage = "LOADING TR-Xs SAMPLE...") }
    trXsSampleLoadJob = viewModelScope.launch(Dispatchers.IO) {
        val loadContext = coroutineContext
        val app = appContext
        val parsed = runCatchingCancellable {
            val rawName = queryDisplayNameIo(app, uri).substringBeforeLast('.').ifBlank { "SAMPLE" }
            val decoded = decodeUriForTrXs(app, uri, loadContext::ensureActive)
            rawName to decoded
        }
        withContext(Dispatchers.Main.immediate) {
            ensureActive()
            parsed.fold(
                onSuccess = { (displayName, triple) ->
                    val (audio, sr, ch) = triple
                    val current = _state.value
                    val baseKit = if (targetMachine == MachineType.TR_6S) current.tr6sKit else current.tr8sKit
                    val idx = targetPadIdx.coerceIn(0, (baseKit.padCount - 1).coerceAtLeast(0))
                    if (baseKit !== snap.activeTrXsKit) {
                        _state.update { it.copy(statusMessage = "IMPORT CANCELLED: KIT CHANGED DURING LOAD") }
                        return@fold
                    }
                    val newAlloc = estimateAllocatedBytes(audio.size)
                    val projected = baseKit.totalAllocatedBytes - baseKit.slots[idx].allocatedBytes + newAlloc
                    if (projected > KitData.MAX_KIT_BYTES) {
                        _state.update {
                            it.copy(statusMessage = "ERR: KIT WOULD EXCEED 12 MB (96 BLK). USE [1BLK] OR CLEAR A PAD.")
                        }
                        return@fold
                    }
                    val (_, cat, _) = TrSampleClassifier.classifyFileName(displayName)
                    val updated = baseKit.shallowCopyWithUpdatedSlot(slotIndex = idx) { slot ->
                        slot.audio = audio
                        slot.sampleRate = sr
                        slot.channels = ch
                        slot.romToneId = null
                        slot.name = displayName.take(16).uppercase(Locale.ROOT)
                        if (cat != 0) slot.category = cat
                    }
                    updateTrXsKitImpl(
                        updated,
                        statusOverride = "LOADED '${updated.slots[idx].name}' -> ${targetMachine.displayName} [${updated.slots[idx].padId}]",
                        resetUndo = true,
                        switchActiveMachine = false
                    )
                    if (_state.value.trXsActiveMachine == targetMachine) {
                        trXsAudioPlayer.play(audio, sr, ch, updated.slots[idx].level.coerceIn(0, 127) / 127f)
                    }
                },
                onFailure = { err ->
                    _state.update { it.copy(statusMessage = "ERR AUDIO LOAD: ${err.message ?: "UNSUPPORTED"}") }
                }
            )
        }
    }
}

internal fun RandomPadGeneratorViewModel.loadTrXsSampleFolderTreeUriImpl(treeUri: Uri?) {
    if (treeUri == null) return
    cancelTrXsBackgroundJobs()
    val originalKit = _state.value.activeTrXsKit
    val targetMachine = originalKit.machine
    _state.update { it.copy(statusMessage = "SCANNING SAMPLE FOLDER...") }
    trXsFolderLoadJob = viewModelScope.launch(Dispatchers.IO) {
        val scanContext = coroutineContext
        val app = appContext
        val resolver = app.contentResolver
        val result = runCatchingCancellable {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val folderName = runCatching {
                val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
                resolver.query(rootUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "FOLDER"

            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            data class Candidate(val uri: Uri, val cleanName: String)
            val candidates = mutableListOf<Candidate>()
            var rejected = 0
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
            )
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext()) {
                    ensureActive()
                    val docId = cursor.getString(idCol)
                    val name = cursor.getString(nameCol).orEmpty()
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    require(name.isNotBlank()) { "UNREADABLE FILE NAME - KIT UNCHANGED" }
                    val lower = name.lowercase(Locale.ROOT)
                    if (SUPPORTED_AUDIO_EXTS.none { lower.endsWith(it) }) continue
                    if (docId.isNullOrBlank() || size > MAX_AUDIO_FILE_READ_BYTES) {
                        rejected++
                        continue
                    }
                    candidates.add(
                        Candidate(
                            uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId),
                            cleanName = name.substringBeforeLast('.')
                        )
                    )
                }
            }

            val padIds = if (targetMachine == MachineType.TR_6S) KitData.TR6S_PADS else KitData.TR8S_PADS
            var totalBytes = 0
            val decodedByPad = TrSampleClassifier.mapFolder(padIds, candidates, Candidate::cleanName) { cand ->
                scanContext.ensureActive()
                val decoded = runCatchingCancellable {
                    decodeUriForTrXs(app, cand.uri, scanContext::ensureActive)
                }.getOrElse {
                    rejected++
                    return@mapFolder null
                }
                val (audio, sr, ch) = decoded
                val alloc = estimateAllocatedBytes(audio.size)
                if (totalBytes + alloc > KitData.MAX_KIT_BYTES) {
                    rejected++
                    return@mapFolder null
                }
                totalBytes += alloc
                TrSampleClassifier.DiscoveredSample(cand.cleanName, audio, sr, ch)
            }
            require(rejected == 0) { "$rejected AUDIO FILE(S) REJECTED - KIT UNCHANGED" }
            folderName to decodedByPad
        }

        withContext(Dispatchers.Main.immediate) {
            ensureActive()
            result.fold(
                onSuccess = { (folderName, mapping) ->
                    if (mapping.isEmpty()) {
                        _state.update { it.copy(statusMessage = "NO COMPATIBLE AUDIO FOUND IN '$folderName'") }
                        return@fold
                    }
                    val live = _state.value
                    val target = if (targetMachine == MachineType.TR_6S) live.tr6sKit else live.tr8sKit
                    if (target !== originalKit) {
                        _state.update { it.copy(statusMessage = "IMPORT CANCELLED: KIT CHANGED DURING SCAN") }
                        return@fold
                    }
                    val freshKit = KitData(
                        machine = targetMachine,
                        name = folderName.take(16).uppercase(Locale.ROOT)
                    )
                    for ((padIdx, sample) in mapping) {
                        val slot = freshKit.slots[padIdx]
                        slot.audio = sample.audioData
                        slot.name = sample.name.take(16).uppercase(Locale.ROOT)
                        slot.sampleRate = sample.sampleRate
                        slot.channels = sample.channels
                        slot.romToneId = null
                        val (_, cat, _) = TrSampleClassifier.classifyFileName(sample.name)
                        if (cat != 0) slot.category = cat
                    }
                    val sameMachine = _state.value.trXsActiveMachine == targetMachine
                    updateTrXsKitImpl(
                        freshKit,
                        statusOverride = "SMART-MAPPED ${mapping.size}/${freshKit.padCount} -> ${targetMachine.displayName} '${freshKit.name}'",
                        resetUndo = true,
                        switchActiveMachine = false,
                        resetSelectedPad = sameMachine
                    )
                },
                onFailure = { err ->
                    _state.update { it.copy(statusMessage = "ERR FOLDER LOAD: ${err.message ?: "FAILED"}") }
                }
            )
        }
    }
}
