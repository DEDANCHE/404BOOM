package com.dedanche.sp404companion.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.PadPreviewPlayer
import com.dedanche.sp404companion.core.audio.SeqAudioRender
import com.dedanche.sp404companion.core.audio.hatPriority
import com.dedanche.sp404companion.core.seq.SEQ_BANKS
import com.dedanche.sp404companion.core.seq.SEQ_CHAIN_LIMIT
import com.dedanche.sp404companion.core.seq.SEQ_MAX_EVENTS
import com.dedanche.sp404companion.core.seq.SEQ_PADS
import com.dedanche.sp404companion.core.seq.SEQ_STEP
import com.dedanche.sp404companion.core.seq.SEQ_TICKS_PER_BEAT
import com.dedanche.sp404companion.core.seq.SEQ_TRACKS
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqChainRepeat
import com.dedanche.sp404companion.core.seq.SeqPatternChain
import com.dedanche.sp404companion.core.seq.SeqEvent
import com.dedanche.sp404companion.core.seq.SeqGeneratedDraft
import com.dedanche.sp404companion.core.seq.SeqMidi
import com.dedanche.sp404companion.core.seq.SeqMidiInput
import com.dedanche.sp404companion.core.seq.SeqMix
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqPatternBin
import com.dedanche.sp404companion.core.seq.SeqProject
import com.dedanche.sp404companion.core.seq.SeqProjectStorage
import com.dedanche.sp404companion.core.seq.SeqQuantize
import com.dedanche.sp404companion.core.seq.SeqSubstep
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.BitSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** Editor state and persistence for the local sequencer project. Called on the UI thread. */
internal class SequencerSession(
    private val context: Context,
    private val scope: CoroutineScope,
    private val player: PadPreviewPlayer,
    private val resolveCollectorSound: (SeqAddress) -> KitPad?
) {
    enum class PatternFile(val extension: String) { MIDI("mid"), BIN("bin"), WAV("wav"), STEMS("zip") }
    enum class RecordMode { WAITING, RECORDING, REHEARSAL }
    enum class CountIn(val label: String, val bars: Int) {
        OFF("OFF", 0), ONE("1MEAS", 1), TWO("2MEAS", 2), WAIT("WAIT", 0)
    }
    data class Take(val address: SeqAddress, val request: Long, val mode: RecordMode, val countIn: CountIn)
    data class QuantizePreview(val original: SeqPattern, val result: SeqPattern, val selected: Int, val moved: Int)
    data class Transport(
        val playing: SeqAddress? = null,
        val queued: SeqAddress? = null,
        val bar: Int = 0,
        val step: Int = 0,
        val playingDraft: Boolean = false,
        val queuedDraft: Boolean = false
    ) {
        val running: Boolean get() = playing != null || queued != null || playingDraft || queuedDraft
    }

    private data class PlayRequest(val address: SeqAddress?, val clock: SeqPattern)
    private class ChainPlayback(
        val entries: List<Pair<SeqAddress, SeqPattern>>,
        val repeat: SeqChainRepeat,
        val firstSlotIndex: Int
    ) {
        var nextIndex = 0
        var request = 0L
        var refreshIndex: Int? = null
    }
    private var chainPlayback: ChainPlayback? = null
    data class ChainTransport(val playing: Int? = null, val queued: Int? = null) {
        val running: Boolean get() = playing != null || queued != null
    }

    private val _chainTransport = MutableStateFlow(ChainTransport())
    val chainTransport = _chainTransport.asStateFlow()
    private enum class CaptureResult { RECORDED, OCCUPIED, REJECTED }

    private class CapturePass(var baseline: List<SeqEvent>) {
        var revision = 0L
    }
    private class Recording(val address: SeqAddress, val original: SeqPattern?, initial: SeqPattern) {
        var pass = CapturePass(initial.events)
        var closing = false
        var discardIfEmpty = false
    }
    private data class Strike(
        val sound: SeqAddress, val timeNs: Long, val velocity: Int, val quantize: SeqQuantize, val strength: Int
    ) {
        fun event(clock: SeqPattern, tick: Int): SeqEvent =
            quantize.capture(clock, clock.loopStartTick + tick, strength, sound, velocity)
    }
    private data class WaitStart(val firstNs: Long, val clock: SeqPattern) {
        fun tickAt(timeNs: Long): Int {
            val ticks = ((timeNs - firstNs).coerceAtLeast(0) * (clock.bpm * SEQ_TICKS_PER_BEAT / 60_000_000_000.0))
                .roundToInt()
            return ticks % clock.loopLengthTicks
        }
    }
    private val storage = SeqProjectStorage(context)
    val patternSaveFailed = storage.patternSaveFailed
    private val _project = MutableStateFlow<SeqProject?>(null)
    val project = _project.asStateFlow()
    private val _status = MutableStateFlow<String?>(null)
    val status = _status.asStateFlow()
    private val _importedBin = MutableStateFlow<SeqAddress?>(null)
    val importedBin = _importedBin.asStateFlow()
    private val _transport = MutableStateFlow(Transport())
    val transport = _transport.asStateFlow()
    private val _generatedDraft = MutableStateFlow<SeqGeneratedDraft?>(null)
    val generatedDraft = _generatedDraft.asStateFlow()
    private val _take = MutableStateFlow<Take?>(null)
    val take = _take.asStateFlow()
    private val _recordingSlot = MutableStateFlow<SeqAddress?>(null)
    val recordingSlot = _recordingSlot.asStateFlow()
    private val _canUndo = MutableStateFlow(false)
    val canUndo = _canUndo.asStateFlow()
    private val _metronome = MutableStateFlow(false)
    val metronome = _metronome.asStateFlow()
    private val _metroVolume = MutableStateFlow(3)
    val metroVolume = _metroVolume.asStateFlow()
    private val _countIn = MutableStateFlow(CountIn.OFF)
    val countIn = _countIn.asStateFlow()
    private var recording: Recording? = null
    // Captures already submitted to the audio worker also finish when the ViewModel closes.
    private val recordEditScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var onClose: (() -> Unit)? = null
    private val pendingRecordEdits = IntArray(SEQ_TRACKS)
    private var waitStart: WaitStart? = null
    private val waitingStrikes = mutableListOf<Strike>()
    private var reloadAfterArming = false
    private var heldSound: SeqAddress? = null
    private var liveQuantize: SeqQuantize = SeqQuantize.OFF
    private var liveStrength: Int = 100
    @Volatile
    private var midiInputActive: Boolean = false
    private val _usbOccupiedSlot = MutableStateFlow<SeqAddress?>(null)
    val usbOccupiedSlot: StateFlow<SeqAddress?> = _usbOccupiedSlot.asStateFlow()
    private val midiInput = SeqMidiInput(context) { address, velocity, timestampNs ->
        if (!midiInputActive) return@SeqMidiInput
        scope.launch { handleExternalMidiNote(address, velocity, timestampNs) }
    }
    val midiInputDevices: StateFlow<List<String>> = midiInput.connectedDevices
    val audioSettings = player.settings
    private val requests = LinkedHashMap<Long, PlayRequest>()
    private val pendingDrafts = mutableMapOf<Long, SeqGeneratedDraft>()
    private var serial = 0L
    private var activeId = 0L
    private var stoppedThrough = 0L
    private var queuedId = 0L
    private var reload: Job? = null
    private val deferredReloads = mutableSetOf<SeqAddress>()
    private val pendingExports = PatternFile.entries.associateWith {
        AtomicFile(File(context.filesDir, "seq-pending.${it.extension}"))
    }
    private val pendingAudioMetadata = AtomicFile(File(context.filesDir, "seq-pending-audio.meta"))
    private var exportBusy = false
    private var audioRenderJob: Job? = null
    enum class AudioExportPhase { RENDER, ZIP, SAVE }
    data class AudioExportProgress(
        val label: String, val phase: AudioExportPhase = AudioExportPhase.RENDER,
        val percent: Int = 0, val cancelling: Boolean = false
    )
    private val _audioExportProgress = MutableStateFlow<AudioExportProgress?>(null)
    val audioExportProgress = _audioExportProgress.asStateFlow()
    data class PendingAudioSave(val format: PatternFile, val name: String, val bytes: Long)
    private var stagedAudioSave: PendingAudioSave? = null
    private val _audioSaveRetry = MutableStateFlow<PendingAudioSave?>(null)
    val audioSaveRetry = _audioSaveRetry.asStateFlow()
    private val loadProject: Job

    init {
        midiInput.start()
        loadProject = scope.launch {
            try {
                val (loaded, audio) = withContext(Dispatchers.IO) { storage.load() to restorePendingAudioSave() }
                if (audio != null) {
                    stagedAudioSave = audio
                    _audioSaveRetry.value = audio
                    _status.value = "AUDIO READY TO RETRY"
                }
                _project.value = loaded
                player.setSequenceMix(loaded.channelGains())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _status.value = "COULD NOT LOAD SEQ PROJECT"
            }
        }
        scope.launch {
            player.sequencePosition.collect { position ->
                val playingChain = chainPlayback
                if (position.id == 0L && activeId != 0L && playingChain != null) {
                    val missed = playingChain.request != 0L
                    stop()
                    if (missed) _status.value = "CHAIN STOPPED · NEXT PATTERN NOT READY"
                    return@collect
                }
                if (position.id == 0L && activeId != 0L && queuedId == 0L) {
                    activeId = 0L
                    _transport.value = Transport()
                    if (_take.value != null) finishRecording()
                }
                if (position.id <= stoppedThrough) return@collect
                val request = requests[position.id] ?: return@collect
                activeId = position.id
                pendingDrafts[activeId]?.let { _generatedDraft.value = it }
                pendingDrafts.keys.removeAll { it <= activeId }
                if (queuedId <= activeId) queuedId = 0L
                // Keep recent revisions for touches that reached the speaker before the latest rendered loop.
                requests.keys.removeAll { it < activeId - 64 }
                val queued = requests[queuedId]
                if (request.address != _transport.value.playing) {
                    deferredReloads.removeAll { it != request.address && it != queued?.address }
                }
                val clock = request.clock
                val tick = position.tick + clock.loopStartTick
                _transport.value = Transport(request.address, queued?.address, tick / clock.barTicks,
                    tick % clock.barTicks / SEQ_STEP,
                    playingDraft = request.address == null, queuedDraft = queued != null && queued.address == null)
                val take = _take.value
                if (take?.mode == RecordMode.WAITING && take.request == activeId) {
                    _take.value = take.copy(mode = RecordMode.RECORDING)
                    flushWaitingStrikes(take.address)
                    if (reloadAfterArming) {
                        reloadAfterArming = false
                        scheduleReload(take.address)
                    }
                }
                val chain = chainPlayback
                if (chain != null) {
                    if (chain.request == position.id) {
                        if (chain.refreshIndex != null) {
                            val refreshIndex = chain.refreshIndex ?: 0
                            val playingIndex = chain.firstSlotIndex + refreshIndex
                            _chainTransport.value = ChainTransport(playing = playingIndex)
                            chain.refreshIndex = null
                        } else {
                            advanceChain(chain, position.id)
                        }
                    }
                } else if (reload?.isActive != true) scheduleDeferredReload()
            }
        }
    }

    fun editPattern(address: SeqAddress, change: (SeqPattern) -> SeqPattern) {
        val pattern = _project.value?.patterns?.get(address) ?: return
        updatePattern(address, change(pattern))
    }

    fun cropPattern(address: SeqAddress, reviewed: SeqPattern): Boolean {
        if (!canApplyReviewedEdit(address, reviewed, "CROP")) return false
        val cropped = reviewed.cropped()
        if (cropped == reviewed || !updatePattern(address, cropped)) return false
        _status.value = "CROPPED ${address.label} · ${cropped.bars} BARS"
        return true
    }

    fun previewQuantize(
        address: SeqAddress, pattern: SeqPattern, pads: Set<SeqAddress>, start: Int, end: Int,
        grid: SeqQuantize, strength: Int
    ): QuantizePreview? {
        if (!canApplyReviewedEdit(address, pattern, "QUANTIZE")) return null
        val selected = pattern.events.count { it.sound in pads && pattern.startOf(it) in start until end }
        if (selected == 0) {
            _status.value = "NO NOTES IN QUANTIZE RANGE"
            return null
        }

        val result = pattern.quantized(pads, start, end, grid, strength)
        val moved = pattern.events.indices.count { pattern.events[it] != result.events[it] }
        if (moved == 0) {
            _status.value = "NO NOTES WOULD MOVE"
            return null
        }
        return QuantizePreview(pattern, result, selected, moved)
    }

    fun applyQuantize(address: SeqAddress, preview: QuantizePreview): Boolean {
        if (!canApplyReviewedEdit(address, preview.original, "QUANTIZE") || !updatePattern(address, preview.result)) return false
        _status.value = "QUANTIZED ${address.label} · ${preview.moved} NOTES MOVED"
        return true
    }

    private fun canApplyReviewedEdit(address: SeqAddress, reviewed: SeqPattern, action: String): Boolean {
        if (!canWritePattern(address)) return false
        if (_project.value?.patterns?.get(address) != reviewed) {
            _status.value = "PATTERN CHANGED · REVIEW $action AGAIN"
            return false
        }
        if (recording?.address == address || pendingRecordEdits[address.index] != 0) {
            _status.value = "FINISH RECORDING ${address.label} BEFORE $action"
            return false
        }
        return true
    }

    private fun canWritePattern(address: SeqAddress): Boolean = canWriteBank(address.bank)

    private fun canWriteBank(bank: Int): Boolean {
        if (_project.value?.protectedBanks?.contains(bank) != true) return true
        _status.value = "BANK ${'A' + bank} PROTECTED"
        return false
    }

    private fun hasPendingRecordEdits(bank: Int): Boolean =
        (bank * SEQ_PADS until (bank + 1) * SEQ_PADS).any { pendingRecordEdits[it] != 0 }

    fun setPatternBankProtection(bank: Int, protected: Boolean): Boolean {
        val current = _project.value ?: return false
        if (bank !in 0 until SEQ_BANKS) return false
        if (recording?.address?.bank == bank || hasPendingRecordEdits(bank)) {
            _status.value = "FINISHING RECORDING"
            return false
        }
        val banks = if (protected) current.protectedBanks + bank else current.protectedBanks - bank
        storage.saveBankProtection(banks)
        _project.value = current.copy(protectedBanks = banks)
        _status.value = "BANK ${'A' + bank} " + if (protected) "PROTECTED" else "UNPROTECTED"
        return true
    }

    private fun changeStoppedPatterns(changes: Map<SeqAddress, SeqPattern?>): Boolean {
        val current = _project.value ?: return false
        if (_transport.value.running || recording != null) {
            _status.value = "STOP PATTERN PLAYBACK FIRST"
            return false
        }
        if (changes.keys.any { !canWritePattern(it) }) return false
        if (changes.keys.any { pendingRecordEdits[it.index] != 0 }) {
            _status.value = "FINISHING RECORDING"
            return false
        }
        val updates = changes.filter { (address, pattern) -> current.patterns[address] != pattern }
        if (updates.isEmpty()) return true

        val patterns = current.patterns.toMutableMap()
        for ((address, pattern) in updates) {
            if (pattern == null) patterns.remove(address) else patterns[address] = pattern
        }
        storage.savePatterns(updates)
        _project.value = current.copy(patterns = patterns)
        return true
    }

    fun exchangePatterns(first: SeqAddress, second: SeqAddress): Boolean {
        val current = _project.value ?: return false
        if (first == second) return false
        val firstPattern = current.patterns[first]
        val secondPattern = current.patterns[second]
        if (firstPattern == null && secondPattern == null) return false
        if (!changeStoppedPatterns(mapOf(first to secondPattern, second to firstPattern))) return false
        _status.value = "EXCHANGED ${first.label} ↔ ${second.label}"
        return true
    }

    fun copyPattern(source: SeqAddress, destination: SeqAddress, sounds: Set<SeqAddress>? = null): Boolean {
        if (source == destination) return false
        val pattern = _project.value?.patterns?.get(source) ?: return false
        if (pendingRecordEdits[source.index] != 0 || pendingRecordEdits[destination.index] != 0) {
            _status.value = "FINISHING RECORDING"
            return false
        }
        val copy = if (sounds == null) pattern else {
            val events = pattern.events.filter { it.sound in sounds }
            if (events.isEmpty()) {
                _status.value = "SELECT AT LEAST ONE RECORDED PAD"
                return false
            }
            pattern.copy(events = events)
        }
        if (!updatePattern(destination, copy)) return false
        val action = if (sounds == null) "COPIED" else "EXTRACTED"
        _status.value = "$action ${source.label} → ${destination.label}"
        return true
    }

    fun copyPatternBank(source: Int, destination: Int): Boolean {
        val current = _project.value ?: return false
        if (source == destination || source !in 0 until SEQ_BANKS || destination !in 0 until SEQ_BANKS) return false
        if (hasPendingRecordEdits(source)) {
            _status.value = "FINISHING RECORDING"
            return false
        }
        val changes = (0 until SEQ_PADS).associate { pad ->
            SeqAddress(destination, pad) to current.patterns[SeqAddress(source, pad)]
        }
        if (!changeStoppedPatterns(changes)) return false
        _status.value = "COPIED BANK ${'A' + source} → ${'A' + destination}"
        return true
    }

    fun deletePatternBank(bank: Int): Boolean {
        if (bank !in 0 until SEQ_BANKS) return false
        val changes = (0 until SEQ_PADS).associate { pad -> SeqAddress(bank, pad) to null }
        if (!changeStoppedPatterns(changes)) return false
        _status.value = "DELETED PATTERNS IN BANK ${'A' + bank}"
        return true
    }

    fun updatePattern(address: SeqAddress, pattern: SeqPattern?): Boolean =
        updatePattern(address, pattern, finishingTake = false)

    private fun updatePattern(address: SeqAddress, pattern: SeqPattern?, finishingTake: Boolean): Boolean {
        val current = _project.value ?: return false
        if (!canWritePattern(address)) return false
        val edit = recording?.takeIf { it.address == address }
        if (edit?.closing == true && !finishingTake) {
            _status.value = "FINISHING RECORDING"
            return false
        }
        if (current.patterns[address] == pattern) return true
        // The editor and transport read the working pattern. Only a finished take replaces the saved copy.
        if (edit == null) storage.savePattern(address, pattern)
        else if (!edit.closing) _canUndo.value = pattern != null && pattern.events != edit.pass.baseline
        val patterns = if (pattern == null) current.patterns - address else current.patterns + (address to pattern)
        _project.value = current.copy(patterns = patterns)
        val scheduled = _transport.value
        val take = _take.value
        if (pattern == null) {
            deferredReloads.remove(address)
            player.cancelSequence(address, serial)
            requests.entries.removeAll { it.value.address == address }
            if (address == scheduled.playing) {
                stop()
            } else {
                if (address == scheduled.queued) {
                    queuedId = 0L
                    _transport.value = scheduled.copy(queued = null)
                    scheduleDeferredReload()
                }
                if (address == take?.address) finishRecording()
            }
        } else if (take?.address == address && take.mode == RecordMode.WAITING) {
            reloadAfterArming = true
        } else if ((chainPlayback == null || chainPlayback?.entries?.any { it.first == address } == true) &&
            (address == scheduled.playing || address == scheduled.queued)
        ) {
            deferredReloads += address
            if (shouldReload(address)) scheduleReload(address)
        }
        return true
    }

    private fun shouldReload(address: SeqAddress): Boolean {
        val live = _transport.value
        return address == live.queued || (address == live.playing && live.queued == null && !live.queuedDraft)
    }

    private fun scheduleDeferredReload() {
        deferredReloads.firstOrNull(::shouldReload)?.let(::scheduleReload)
    }

    private fun scheduleReload(address: SeqAddress) {
        reload?.cancel()
        reload = scope.launch {
            delay(if (_take.value == null) 75 else 12)
            val take = _take.value
            if (take?.address == address && take.mode == RecordMode.WAITING) {
                reloadAfterArming = true
            } else if (shouldReload(address)) {
                val chain = chainPlayback
                val chainIndex = chain?.entries?.indexOfFirst { it.first == address } ?: -1
                if (chain != null && chainIndex >= 0) {
                    queueChainEntry(chain, chainIndex, afterId = activeId, refresh = true)
                } else {
                    queue(address, false, refresh = true)
                }
            }
        }
    }

    fun toggleStep(
        address: SeqAddress, sound: SeqAddress, tick: Int, duration: Int, velocity: Int,
        pitch: Int, startPercent: Int, substep: SeqSubstep, gate: Boolean
    ) {
        val pattern = _project.value?.patterns?.get(address) ?: return
        if (tick !in 0 until pattern.lengthTicks || tick % SEQ_STEP != 0) return
        val inStep: (SeqEvent) -> Boolean = { it.sound == sound && it.tick in tick until tick + SEQ_STEP }
        val split = !gate && startPercent == 0
        val offsets = if (split) substep.offsets() else listOf(0)
        val noteDuration = if (split) minOf(duration, SEQ_STEP / substep.divisions) else duration
        if (pattern.events.any(inStep)) {
            updatePattern(address, pattern.copy(events = pattern.events.filterNot(inStep)))
        } else if (pattern.events.size + offsets.size < SEQ_MAX_EVENTS) {
            val events = offsets.map { delta ->
                val note = SeqEvent(tick + delta, sound, minOf(127, velocity), noteDuration, pitch,
                    startPercent * SEQ_STEP / 100, gate = gate)
                if (gate) {
                    val clampedDur = minOf(duration, pattern.lengthTicks - pattern.startOf(note)).coerceAtLeast(1)
                    note.copy(duration = clampedDur, gate = clampedDur > 1)
                } else note
            }
            updatePattern(address, pattern.copy(events = pattern.events + events))
            if (_transport.value.playing == null && velocity > 0) audition(sound, velocity)
        } else {
            _status.value = "PATTERN NOTE LIMIT REACHED"
        }
    }

    fun editNote(address: SeqAddress, original: SeqEvent, edited: SeqEvent?): Boolean {
        val pattern = _project.value?.patterns?.get(address) ?: return false
        val index = pattern.events.indexOf(original)
        if (index < 0) return false
        val events = pattern.events.toMutableList()
        if (edited == null) {
            events.removeAt(index)
        } else {
            val start = pattern.startOf(edited)
            val moved = edited.sound != original.sound || start != pattern.startOf(original)
            if (pattern.events.withIndex().any {
                    it.index != index && (it.value == edited ||
                        (moved && it.value.sound == edited.sound && pattern.startOf(it.value) == start))
                }) {
                _status.value = "NOTE ALREADY EXISTS AT THIS POSITION"
                return false
            }
            events[index] = edited
        }
        return updatePattern(address, pattern.copy(events = events))
    }

    fun eraseBar(address: SeqAddress, bar: Int, sound: SeqAddress?) {
        val pattern = _project.value?.patterns?.get(address) ?: return
        if (bar !in 0 until pattern.bars || !canWritePattern(address)) return
        val events = pattern.events.filterNot {
            (sound == null || it.sound == sound) && pattern.startOf(it) / pattern.barTicks == bar
        }
        val count = pattern.events.size - events.size
        val location = "BAR ${bar + 1} · ${sound?.label ?: "ALL PADS"}"
        if (count == 0) {
            _status.value = "NO NOTES TO ERASE · $location"
        } else if (updatePattern(address, pattern.copy(events = events))) {
            _status.value = "ERASED $count NOTES · $location"
        }
    }

    fun setHeldSound(address: SeqAddress?) {
        if (heldSound == address || (address != null && (recording == null || _take.value != null))) return
        heldSound = address
        restoreMix()
    }

    fun toggleMetronome() {
        _metronome.value = !_metronome.value
        player.setSequenceMetronome(if (_metronome.value) _metroVolume.value else 0)
    }

    fun setMetroVolume(value: Int) {
        _metroVolume.value = value.coerceIn(0, 5)
        if (_metronome.value) player.setSequenceMetronome(_metroVolume.value)
    }

    fun cycleCountIn() {
        val next = CountIn.entries[(_countIn.value.ordinal + 1) % CountIn.entries.size]
        _countIn.value = next
        _status.value = if (_take.value == null) "COUNTIN ${next.label}" else "NEXT COUNTIN ${next.label}"
    }

    fun updateMix(address: SeqAddress, change: (SeqMix) -> SeqMix) {
        val current = _project.value ?: return
        val before = current.mix[address] ?: SeqMix()
        val settings = change(before)
        if (settings == before) return
        storage.saveMix(address, settings)
        val mix = if (settings == SeqMix()) current.mix - address else current.mix + (address to settings)
        val updated = current.copy(mix = mix)
        _project.value = updated
        player.setSequenceMix(updated.channelGains(heldSound))
    }

    fun previewMix(address: SeqAddress, change: (SeqMix) -> SeqMix) {
        val current = _project.value ?: return
        val settings = change(current.mix[address] ?: SeqMix())
        player.setSequenceMix(current.copy(mix = current.mix + (address to settings)).channelGains(heldSound))
    }

    fun restoreMix() {
        _project.value?.let { player.setSequenceMix(it.channelGains(heldSound)) }
    }

    fun assignSoundBank(bank: Int, collector: Int) {
        val project = _project.value ?: return
        if (bank !in 0 until SEQ_BANKS || collector < 0 || project.collectorBank(bank) == collector) return
        val mapped = if (bank == collector) project.soundBanks - bank else project.soundBanks + (bank to collector)
        storage.saveSoundBank(bank, collector)
        _project.value = project.copy(soundBanks = mapped)

        refreshSoundUsers(project) { it.bank == bank }
        _status.value = "SOUNDS ${'A' + bank} · [PADS] B${collector + 1}"
    }

    fun refreshCollectorPads(padsByBank: Map<Int, Set<Int>>) {
        val project = _project.value ?: return
        refreshSoundUsers(project) { padsByBank[project.collectorBank(it.bank)]?.contains(it.pad) == true }
    }

    private fun refreshSoundUsers(project: SeqProject, matches: (SeqAddress) -> Boolean) {
        if (chainPlayback != null) return
        val position = _transport.value
        for (slot in listOfNotNull(position.playing, position.queued)) {
            if (project.patterns[slot]?.events?.any { matches(it.sound) } == true) {
                deferredReloads += slot
            }
        }
        scheduleDeferredReload()
    }

    private fun resolveSound(address: SeqAddress): KitPad? {
        val bank = _project.value?.collectorBank(address.bank) ?: address.bank
        return resolveCollectorSound(address.copy(bank = bank))
    }

    fun audition(address: SeqAddress, velocity: Int = 127, collectorOverride: Int? = null) {
        val project = _project.value ?: return
        if (project.levelFor(address) <= 0) return
        val collector = collectorOverride ?: project.collectorBank(address.bank)
        resolveCollectorSound(address.copy(bank = collector))?.let { player.playSequencePad(address, it, velocity) }
    }

    fun savePatternChain(index: Int, chain: SeqPatternChain) {
        val current = _project.value ?: return
        if (index !in 0 until SEQ_CHAIN_LIMIT || chain.slots.size > SEQ_CHAIN_LIMIT ||
            current.chains[index] == chain) return
        storage.saveChain(index, chain)
        _project.value = current.copy(chains = current.chains + (index to chain))
    }

    fun playPatternChain(chain: SeqPatternChain, cursor: Int) {
        val current = _project.value ?: return
        if (chain.slots.isEmpty()) return
        val currentOnly = chain.repeat == SeqChainRepeat.CURRENT
        val firstSlotIndex = if (currentOnly) cursor.coerceIn(chain.slots.indices) else 0
        val slots = if (currentOnly) listOf(chain.slots[firstSlotIndex]) else chain.slots
        if (slots.any { pendingRecordEdits[it.index] != 0 }) {
            _status.value = "FINISHING RECORDING"
            return
        }
        val entries = chainEntries(current, slots) ?: return
        stop()
        val playback = ChainPlayback(entries, chain.repeat, firstSlotIndex)
        chainPlayback = playback
        queueChainEntry(playback, 0, afterId = 0L)
    }

    private fun chainEntries(project: SeqProject, slots: List<SeqAddress>): List<Pair<SeqAddress, SeqPattern>>? =
        slots.map { address ->
            val pattern = project.patterns[address]
            if (pattern == null) {
                _status.value = "CHAIN PATTERN ${address.label} IS EMPTY"
                return null
            }
            address to pattern
        }

    private fun queueChainEntry(
        chain: ChainPlayback,
        index: Int,
        afterId: Long,
        refresh: Boolean = false
    ) {
        val address = chain.entries[index].first
        val pattern = _project.value?.patterns?.get(address) ?: run {
            chainPlayback = null
            _chainTransport.value = ChainTransport()
            stop()
            _status.value = "CHAIN PATTERN ${address.label} IS EMPTY"
            return
        }
        chain.nextIndex = index
        if (refresh) chain.refreshIndex = index else chain.refreshIndex = null
        _chainTransport.value = _chainTransport.value.copy(queued = chain.firstSlotIndex + index)
        val oneShot = SeqPatternChain.chainOneShot(chain.repeat)
        chain.request = queuePattern(
            address,
            pattern,
            immediate = afterId == 0L,
            refresh = refresh,
            oneShot = oneShot,
            afterId = afterId
        )
    }

    private fun advanceChain(chain: ChainPlayback, id: Long) {
        val index = chain.nextIndex
        _chainTransport.value = ChainTransport(playing = chain.firstSlotIndex + index)
        chain.request = 0L
        if (chain.entries.size == 1) {
            if (chain.repeat == SeqChainRepeat.ALL || chain.repeat == SeqChainRepeat.CURRENT) {
                queueChainEntry(chain, 0, afterId = id)
            }
        } else if (index < chain.entries.lastIndex) {
            queueChainEntry(chain, index + 1, afterId = id)
        } else if (chain.repeat == SeqChainRepeat.ALL) {
            queueChainEntry(chain, 0, afterId = id)
        }
    }

    fun launchPattern(address: SeqAddress, immediate: Boolean = false) {
        if (chainPlayback != null) stop()
        reload?.cancel()
        finishRecording()
        if (_transport.value.playing == address && !immediate) stop()
        else queue(address, immediate)
    }

    fun enterStepRecording(address: SeqAddress, draft: SeqPattern? = null): Boolean {
        val pattern = openRecording(address, draft) ?: return false
        if (chainPlayback != null) {
            chainPlayback = null
            _chainTransport.value = ChainTransport()
        }
        if (_transport.value.playing != address && _transport.value.queued != address) {
            queuePattern(address, pattern, immediate = false)
        }
        return true
    }

    private fun queue(address: SeqAddress, immediate: Boolean, countInBars: Int = 0, refresh: Boolean = false): Long? {
        val pattern = _project.value?.patterns?.get(address) ?: return null
        return queuePattern(address, pattern, immediate, countInBars, refresh)
    }

    private fun queuePattern(
        address: SeqAddress?, pattern: SeqPattern, immediate: Boolean, countInBars: Int = 0, refresh: Boolean = false,
        draft: SeqGeneratedDraft? = null, oneShot: Boolean = false, afterId: Long = 0L
    ): Long {
        if (address != null) deferredReloads.remove(address)
        val id = ++serial
        requests.keys.removeAll { it < id - 64 && it != activeId && it != queuedId && it != _take.value?.request }
        requests[id] = PlayRequest(address, pattern.copy(events = emptyList()))
        pendingDrafts.keys.retainAll(requests.keys)
        if (draft != null) pendingDrafts[id] = draft
        queuedId = id
        _transport.value = _transport.value.copy(queued = address, queuedDraft = address == null)
        if (!refresh) _status.value = null
        val soundBanks = _project.value?.soundBanks.orEmpty()
        player.playSequence(id, address?.index ?: SEQ_TRACKS, pattern, { sound ->
            resolveCollectorSound(sound.copy(bank = soundBanks[sound.bank] ?: sound.bank))
        }, immediate, countInBars,
            _metroVolume.value, oneShot, afterId, onQueued = { missing ->
                scope.launch {
                    if ((id == queuedId || id == activeId) && (!refresh || missing > 0)) {
                        _status.value = missing.takeIf { it > 0 }?.let { "$it SOUND SLOT(S) MISSING" }
                    }
                }
            }) { error ->
            scope.launch {
                requests.remove(id)
                val chain = chainPlayback
                if (chain?.request == id) {
                    if (activeId == 0L) stop()
                    else {
                        chain.request = 0L
                        queuedId = 0L
                        _transport.value = _transport.value.copy(queued = null)
                        _chainTransport.value = _chainTransport.value.copy(queued = null)
                    }
                    _status.value = error
                    return@launch
                }
                val previewFailed = pendingDrafts.remove(id) != null
                if (queuedId == id) {
                    queuedId = requests.entries.lastOrNull { (requestId, request) ->
                        val slot = request.address
                        requestId in (maxOf(activeId, stoppedThrough) + 1) until id &&
                            (slot == null || _project.value?.patterns?.containsKey(slot) == true)
                    }?.key ?: 0L
                    val queued = requests[queuedId]
                    _transport.value = _transport.value.copy(queued = queued?.address,
                        queuedDraft = queued != null && queued.address == null)
                    _status.value = if (previewFailed && _transport.value.playingDraft) {
                        "$error · PREVIOUS GROOVE STILL PLAYING"
                    } else error
                    scheduleDeferredReload()
                }
                if (_take.value?.request == id && _take.value?.mode == RecordMode.WAITING) {
                    reloadAfterArming = false
                    finishRecording()
                }
            }
        }
        return id
    }

    fun setGeneratedDraft(draft: SeqGeneratedDraft) {
        if (_transport.value.playingDraft || _transport.value.queuedDraft) {
            if (draft.pattern.events.isNotEmpty()) {
                previewGenerated(draft)
            } else {
                _generatedDraft.value = draft
                stop()
                _status.value = "NO HITS FOR CURRENT STYLE/BANK"
            }
        } else {
            _generatedDraft.value = draft
        }
    }

    fun previewGenerated() {
        _generatedDraft.value?.let(::previewGenerated)
    }

    private fun previewGenerated(draft: SeqGeneratedDraft) {
        if (draft.pattern.events.isEmpty()) return
        if (chainPlayback != null) stop()
        finishRecording()
        reload?.cancel()
        queuePattern(null, draft.pattern, immediate = true, draft = draft)
    }

    fun saveGenerated(address: SeqAddress): Boolean {
        if (_project.value == null || _transport.value.queuedDraft) return false
        val pattern = _generatedDraft.value?.pattern?.takeIf { it.events.isNotEmpty() } ?: return false
        if (!updatePattern(address, pattern)) return false
        _status.value = "PATTERN SAVED ${address.label}"
        return true
    }

    private fun openRecording(address: SeqAddress, draft: SeqPattern?): SeqPattern? {
        if (!canWritePattern(address)) return null
        finishRecording()
        if (recording != null) {
            _status.value = "FINISHING RECORDING"
            return null
        }
        val project = _project.value ?: return null
        val original = project.patterns[address]
        if (original != null && draft != null) return null
        val pattern = original ?: draft ?: return null
        recording = Recording(address, original, pattern)
        if (original == null) updatePattern(address, pattern)
        _recordingSlot.value = address
        return pattern
    }

    fun beginRecording(address: SeqAddress, draft: SeqPattern? = null): Boolean {
        val pattern = openRecording(address, draft) ?: return false
        if (chainPlayback != null) {
            chainPlayback = null
            _chainTransport.value = ChainTransport()
        }
        reload?.cancel()
        val running = _transport.value.running
        val active = requests[activeId]
        if (running && active != null && active.address == address &&
            chainPlayback == null && queuedId == 0L && address !in deferredReloads) {
            _take.value = Take(address, activeId, RecordMode.RECORDING, CountIn.OFF)
            return true
        }
        val count = if (running) CountIn.OFF else _countIn.value
        val id = if (count == CountIn.WAIT) 0L
        else queuePattern(address, pattern, immediate = false, countInBars = count.bars)
        _take.value = Take(address, id, RecordMode.WAITING, count)
        return true
    }

    fun toggleRehearsal() {
        val take = _take.value ?: return
        if (take.mode == RecordMode.WAITING) return
        waitStart = null
        if (take.mode == RecordMode.RECORDING) {
            _take.value = take.copy(mode = RecordMode.REHEARSAL)
        } else {
            val edit = recording ?: return
            val pattern = _project.value?.patterns?.get(take.address) ?: return
            edit.pass = CapturePass(pattern.events)
            _canUndo.value = false
            _take.value = take.copy(mode = RecordMode.RECORDING)
        }
    }

    fun finishRecording() {
        val edit = recording ?: return
        if (edit.closing) return
        val take = _take.value
        edit.closing = true
        edit.discardIfEmpty = take?.mode == RecordMode.WAITING && edit.original == null
        if (take != null) flushWaitingStrikes(take.address)
        _take.value = null
        _recordingSlot.value = null
        setHeldSound(null)
        _canUndo.value = false
        completeRecordingIfReady(edit)
    }

    private fun completeRecordingIfReady(edit: Recording) {
        if (recording !== edit || !edit.closing || pendingRecordEdits[edit.address.index] != 0) return
        val pattern = _project.value?.patterns?.get(edit.address)
        if (edit.discardIfEmpty && pattern?.events?.isEmpty() == true) {
            updatePattern(edit.address, null, finishingTake = true)
        } else if (pattern != edit.original) {
            storage.savePattern(edit.address, pattern)
        }

        edit.pass.revision++
        recording = null
        if (reloadAfterArming && shouldReload(edit.address)) scheduleReload(edit.address)
        waitStart = null
        waitingStrikes.clear()
        reloadAfterArming = false
        closeIfReady()
    }

    private fun flushWaitingStrikes(address: SeqAddress) {
        val start = waitStart ?: return
        val pass = recording?.pass ?: return
        if (waitingStrikes.isEmpty()) return
        val notes = waitingStrikes.map { it.event(start.clock, start.tickAt(it.timeNs)) }
        waitingStrikes.clear()
        appendCapturedNotes(address, notes, pass)
    }

    fun undoRecording() {
        val edit = recording ?: return
        if (!_canUndo.value) return
        val pattern = _project.value?.patterns?.get(edit.address) ?: return
        edit.pass.revision++
        waitingStrikes.clear()
        updatePattern(edit.address, pattern.copy(events = edit.pass.baseline))
    }

    private fun launchRecordEdit(address: SeqAddress, edit: suspend () -> Unit) {
        val current = recording?.takeIf { it.address == address && !it.closing } ?: return
        pendingRecordEdits[address.index]++
        // Submit the capture before a following UI action can queue a native stop.
        recordEditScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                edit()
            } finally {
                pendingRecordEdits[address.index]--
                completeRecordingIfReady(current)
            }
        }
    }

    private suspend fun captureAt(atNs: Long): PadPreviewPlayer.SequencePosition? =
        kotlinx.coroutines.withTimeoutOrNull(1_500L) {
            suspendCancellableCoroutine { continuation ->
                player.captureSequence(atNs) {
                    if (continuation.isActive) continuation.resume(it)
                }
            }
        }

    fun recordTap(
        address: SeqAddress, sound: SeqAddress, atNs: Long, grid: Int, velocity: Int, pitch: Int,
        holdTicks: Int?
    ) {
        val edit = recording?.takeIf { it.address == address && _take.value == null } ?: return
        if (_transport.value.playing != address) {
            _status.value = "TAP REC REQUIRES PATTERN PLAYBACK"
            return
        }
        val pass = edit.pass
        val revision = pass.revision
        launchRecordEdit(address) {
            val position = captureAt(atNs)
            if (pass.revision != revision) return@launchRecordEdit
            val clock = position?.let { requests[it.id] }?.takeIf { it.address == address }?.clock
            if (position == null || clock == null) {
                if (recording === edit) _status.value = "TAP REC POSITION UNAVAILABLE"
                return@launchRecordEdit
            }
            val inputTick = clock.loopStartTick + position.tick
            val shuffleGrid = if (grid > 0) SEQ_STEP else 0
            val tick = if (grid > 0) clock.wrapLoopTick(clock.nearestLoopGridTick(inputTick, grid, shuffleGrid))
            else inputTick

            val pattern = _project.value?.patterns?.get(address) ?: return@launchRecordEdit
            if (tick !in 0 until pattern.lengthTicks) return@launchRecordEdit
            val start = pattern.playbackTick(tick, shuffleGrid).coerceIn(0, pattern.lengthTicks - 1)
            val duration = minOf(holdTicks ?: SEQ_STEP, pattern.lengthTicks - start).coerceAtLeast(1)
            val note = SeqEvent(tick, sound, velocity, duration, pitch,
                shuffleGrid = shuffleGrid, gate = holdTicks != null && duration > 1)
            val captured = appendCapturedNotes(address, listOf(note), pass)
            if (recording === edit) {
                val bar = start / pattern.barTicks + 1
                val step = (start % pattern.barTicks) / SEQ_STEP + 1
                val offset = start % SEQ_STEP
                val positionLabel = if (offset == 0) "BAR $bar STEP $step" else "BAR $bar STEP $step +$offset TICKS"
                val location = "${sound.label} · $positionLabel"
                when (captured) {
                    CaptureResult.RECORDED -> _status.value = "TAP REC · $location"
                    CaptureResult.OCCUPIED -> _status.value = "TAP REC · $location · ALREADY OCCUPIED"
                    CaptureResult.REJECTED -> Unit
                }
            }
        }
        if (velocity > 0) audition(sound, velocity)
    }

    fun setLiveQuantize(quantize: SeqQuantize, strength: Int) {
        liveQuantize = quantize
        liveStrength = strength.coerceIn(0, 100)
    }

    fun setMidiInputActive(active: Boolean) {
        midiInputActive = active
    }

    fun setUsbOccupiedSlot(address: SeqAddress?) {
        _usbOccupiedSlot.value = address
    }

    fun close(onClosed: () -> Unit) {
        midiInputActive = false
        midiInput.close()
        onClose = onClosed
        finishRecording()
        closeIfReady()
    }

    private fun closeIfReady() {
        if (recording != null) return
        val closed = onClose ?: return
        onClose = null
        recordEditScope.cancel()
        closed()
    }

    private fun handleExternalMidiNote(address: SeqAddress, velocity: Int, atNs: Long) {
        if (!midiInputActive) return
        if (_take.value != null) {
            strike(address, atNs, velocity, liveQuantize, liveStrength)
        } else {
            audition(address, velocity)
        }
    }

    fun strike(sound: SeqAddress, atNs: Long, velocity: Int, quantize: SeqQuantize, strength: Int) {
        val take = _take.value
        if (take == null || take.mode == RecordMode.REHEARSAL) {
            audition(sound, velocity)
            return
        }
        val pass = recording?.pass ?: return
        val strike = Strike(sound, atNs, velocity, quantize, strength)
        if (take.request == 0L) {
            val project = _project.value ?: return
            val pattern = project.patterns[take.address] ?: return
            if (velocity <= 0) return
            if (project.levelFor(sound) <= 0) {
                _status.value = "${sound.label} MUTED · COUNTIN WAIT"
                return
            }
            if (resolveSound(sound) == null) return
            val clock = pattern.copy(events = emptyList())
            waitStart = WaitStart(atNs, clock)
            appendCapturedNotes(take.address, listOf(strike.event(clock, 0)), pass)
            reloadAfterArming = false // The first hit is included in the initial request.
            val id = queue(take.address, false) ?: return
            _take.value = take.copy(request = id)
            return
        }
        val start = waitStart
        if (take.mode == RecordMode.WAITING && start != null) {
            if (waitingStrikes.size < SEQ_MAX_EVENTS) waitingStrikes += strike
            else _status.value = "PATTERN NOTE LIMIT REACHED"
            audition(sound, velocity)
            return
        }
        val revision = pass.revision
        launchRecordEdit(take.address) {
            val position = captureAt(atNs)
            if (pass.revision != revision) return@launchRecordEdit
            val clock = position?.let { captureClock(take, it) }
            if (position != null && clock != null) {
                if (recording?.pass === pass) waitStart = null
                appendCapturedNotes(take.address, listOf(strike.event(clock, position.tick)), pass)
            } else if (position == null && start != null) {
                // UI can see the rendered start before it reaches the output device.
                appendCapturedNotes(take.address, listOf(strike.event(start.clock, start.tickAt(atNs))), pass)
            }
        }
        audition(sound, velocity)
    }

    private fun captureClock(take: Take, position: PadPreviewPlayer.SequencePosition): SeqPattern? =
        requests[position.id]?.takeIf { position.id >= take.request && it.address == take.address }?.clock

    private fun appendCapturedNotes(address: SeqAddress, notes: List<SeqEvent>, pass: CapturePass): CaptureResult {
        val pattern = _project.value?.patterns?.get(address) ?: return CaptureResult.REJECTED
        val occupied = if (notes.size > 1) {
            pattern.events.asSequence().filter { it.velocity > 0 }
                .map { it.sound.index to pattern.startOf(it) }.toHashSet()
        } else null
        val additions = ArrayList<SeqEvent>(notes.size)
        var skipped = CaptureResult.REJECTED
        for (note in notes) {
            if (note.tick !in 0 until pattern.lengthTicks) continue
            val tick = pattern.startOf(note)
            val free = occupied?.add(note.sound.index to tick) ?: pattern.events.none {
                it == note || (it.velocity > 0 && it.sound == note.sound && pattern.startOf(it) == tick)
            }
            if (!free) {
                skipped = CaptureResult.OCCUPIED
                continue
            }
            if (pattern.events.size + additions.size >= SEQ_MAX_EVENTS) {
                _status.value = "PATTERN NOTE LIMIT REACHED"
                skipped = CaptureResult.REJECTED
                break
            }
            additions += note
        }
        if (additions.isEmpty()) return skipped

        // Late arrivals belong to the pass in which the input was made.
        val currentPass = recording?.takeIf { it.address == address }?.pass
        if (currentPass != null && currentPass !== pass) currentPass.baseline += additions
        return if (updatePattern(address, pattern.copy(events = pattern.events + additions), finishingTake = true)) {
            CaptureResult.RECORDED
        } else CaptureResult.REJECTED
    }

    class EraseGesture internal constructor(val finish: (Long) -> Unit, val cancel: () -> Unit)

    private data class ErasePoint(val position: PadPreviewPlayer.SequencePosition, val history: LongArray) {
        val loop: Long get() = history[0]
        val oldest: Long get() = history[1]
        fun requestIn(loop: Long): Long = history[2 + (loop - oldest).toInt()]
    }

    private suspend fun erasePoint(timeNs: Long): ErasePoint? = kotlinx.coroutines.withTimeoutOrNull(1_500L) {
        suspendCancellableCoroutine { continuation ->
            // Two header words followed by the native loop history.
            val history = LongArray(34)
            player.captureSequence(timeNs, history) { position ->
                if (continuation.isActive) continuation.resume(position?.let { ErasePoint(it, history) })
            }
        }
    }

    fun beginErase(sound: SeqAddress, startNs: Long): EraseGesture? {
        val take = _take.value?.takeIf { it.mode == RecordMode.RECORDING } ?: return null
        val pass = recording?.pass ?: return null
        val revision = pass.revision
        val clocks = mutableListOf<Pair<Long, SeqPattern>>()
        var first: ErasePoint? = null
        var knownThrough = 0L

        fun trace(point: ErasePoint): Boolean {
            val clock = captureClock(take, point.position) ?: return false
            val start = first
            if (start == null) {
                first = point
                clocks += point.loop to clock
            } else {
                if (point.loop < start.loop) return false
                if (point.loop <= knownThrough) return true
                if (knownThrough + 1 < point.oldest) return false
                for (loop in knownThrough + 1..point.loop) {
                    val played = if (loop == point.loop) clock else {
                        val request = requests[point.requestIn(loop)] ?: return false
                        if (request.address != take.address) return false
                        request.clock
                    }
                    if (clocks.last().second != played) clocks += loop to played
                    knownThrough = loop
                }
            }
            knownThrough = point.loop
            return true
        }

        val sampling = scope.launch {
            val firstPoint = erasePoint(startNs) ?: return@launch
            if (!trace(firstPoint)) return@launch
            // Keep timing changes across long holds while the audio engine retains only recent loops.
            while (revision == pass.revision && recording?.let { !it.closing && it.pass === pass } == true) {
                delay(250)
                val point = erasePoint(System.nanoTime()) ?: continue
                if (!trace(point)) break
            }
        }
        return EraseGesture(finish = { endNs ->
            sampling.cancel()
            if (endNs >= startNs && recording?.pass === pass && pass.revision == revision) launchRecordEdit(take.address) {
                if (pass.revision != revision) return@launchRecordEdit
                val end = coroutineScope {
                    val begin = if (first == null) async(start = CoroutineStart.UNDISPATCHED) { erasePoint(startNs) } else null
                    val last = erasePoint(endNs)
                    begin?.await()?.let { trace(it) }
                    last
                }
                val start = first
                if (pass.revision != revision) return@launchRecordEdit
                if (start == null || end == null || !trace(end)) {
                    _status.value = "ERASE POSITION UNAVAILABLE"
                    return@launchRecordEdit
                }
                val coverageByClock = mutableMapOf<SeqPattern, BitSet>()
                for ((index, change) in clocks.withIndex()) {
                    val (fromLoop, clock) = change
                    if (fromLoop > end.loop) break
                    val throughLoop = minOf(end.loop, (clocks.getOrNull(index + 1)?.first ?: (end.loop + 1)) - 1)
                    val covered = coverageByClock.getOrPut(clock) { BitSet() }
                    val lastTick = clock.loopLengthTicks - 1
                    val startsWithPartial = fromLoop == start.loop
                    val endsWithPartial = throughLoop == end.loop
                    fun cover(from: Int, through: Int) {
                        if (from <= through) covered.set(clock.loopStartTick + from, clock.loopStartTick + through + 1)
                    }
                    if (fromLoop == throughLoop) {
                        cover(if (startsWithPartial) start.position.tick else 0, if (endsWithPartial) end.position.tick else lastTick)
                    } else if (throughLoop - fromLoop > 1 || !startsWithPartial || !endsWithPartial) {
                        cover(0, lastTick)
                    } else {
                        cover(start.position.tick, lastTick)
                        cover(0, end.position.tick)
                    }
                }
                val pattern = _project.value?.patterns?.get(take.address) ?: return@launchRecordEdit
                val erase: (SeqEvent) -> Boolean = { event ->
                    event.sound == sound && coverageByClock.any { (clock, covered) ->
                        event.tick in 0 until clock.lengthTicks && covered[clock.startOf(event)]
                    }
                }
                val events = pattern.events.filterNot(erase)
                if (events.size != pattern.events.size) {
                    val currentPass = recording?.takeIf { it.address == take.address }?.pass
                    if (currentPass != null && currentPass !== pass) currentPass.baseline = currentPass.baseline.filterNot(erase)
                    if (updatePattern(take.address, pattern.copy(events = events), finishingTake = true)) {
                        _status.value = "ERASED ${pattern.events.size - events.size} NOTES · ${sound.label}"
                    }
                }
            }
        }, cancel = { sampling.cancel() })
    }

    fun stop() {
        chainPlayback = null
        _chainTransport.value = ChainTransport()
        reload?.cancel()
        deferredReloads.clear()
        pendingDrafts.clear()
        stoppedThrough = serial
        activeId = 0L
        queuedId = 0L
        _transport.value = Transport()
        finishRecording()
        setHeldSound(null)
        player.stopSequence()
    }

    fun prepareMidi(address: SeqAddress, profile: SeqMidi.Profile, openDocument: (String) -> Unit) {
        if (exportBusy) {
            _status.value = "EXPORT ALREADY IN PROGRESS"
            return
        }
        val project = _project.value ?: return
        val pattern = project.patterns[address] ?: return
        val sp404 = profile == SeqMidi.Profile.SP404
        if (sp404 && !SeqMidi.supportsSp404(pattern)) {
            _status.value = "SP-404 MID: USE 1/2/4/8/16/32/64 BARS"
            return
        }
        val tracks = if (sp404) buildMap<SeqAddress, SeqMidi.Track> {
            for (index in 0 until SEQ_TRACKS) {
                val sound = SeqAddress(index / SEQ_PADS, index % SEQ_PADS)
                if (project.levelFor(sound) == 0) continue
                val pad = resolveSound(sound) ?: continue
                put(sound, SeqMidi.Track(pad.muteGroup, pad.hatPriority()))
            }
        } else null
        val loopEnd = pattern.loopStartTick + pattern.loopLengthTicks
        if (pattern.events.none {
                it.velocity > 0 && (tracks == null || it.sound in tracks) &&
                    pattern.startOf(it) in pattern.loopStartTick until loopEnd
            }) {
            _status.value = "NO PLAYABLE NOTES IN THE LOOP"
            return
        }
        val name = if (sp404) "SP404_${address.label}.mid" else "PAT_${address.label}.mid"
        prepareExport(PatternFile.MIDI, name, openDocument) { it.write(SeqMidi.encode(pattern, tracks, profile)) }
    }

    fun prepareBin(address: SeqAddress, openDocument: (String) -> Unit) {
        val pattern = _project.value?.patterns?.get(address) ?: return
        val number = (address.index + 1).toString().padStart(5, '0')
        prepareExport(PatternFile.BIN, "PTN$number.BIN", openDocument) { it.write(SeqPatternBin.encode(pattern)) }
    }

    fun preparePatternAudio(
        address: SeqAddress, multipad: Boolean, onBlocked: (List<SeqAddress>) -> Unit, openDocument: (String) -> Unit
    ) {
        if (!canPrepareAudioExport()) return
        val project = _project.value ?: return
        val pattern = project.patterns[address] ?: return
        val sounds = resolveAudioExportSounds(project, listOf(pattern), "NO PLAYABLE NOTES IN THE LOOP", onBlocked)
            ?: return
        val format = if (multipad) PatternFile.STEMS else PatternFile.WAV
        val action = if (multipad) "MULTIPAD" else "BOUNCE"
        val gains = project.channelGains()
        _status.value = "RENDERING $action ${address.label}…"
        prepareExport(format, "${action}_${address.label}.${format.extension}", openDocument,
            audioLabel = "$action ${address.label}") { output ->
            SeqAudioRender.write(output, context.cacheDir, pattern, sounds, gains, multipad, ::reportRenderProgress)
        }
    }

    fun prepareChainBounce(
        index: Int, chain: SeqPatternChain, onBlocked: (List<SeqAddress>) -> Unit, openDocument: (String) -> Unit
    ) {
        if (chain.slots.isEmpty() || !canPrepareAudioExport()) return
        val project = _project.value ?: return
        if (chain.slots.any { pendingRecordEdits[it.index] != 0 }) {
            _status.value = "FINISHING RECORDING"
            return
        }
        val entries = chainEntries(project, chain.slots) ?: return
        val patterns = entries.map { it.second }
        val sounds = resolveAudioExportSounds(project, patterns, "NO PLAYABLE NOTES IN THE CHAIN", onBlocked) ?: return
        val plan = try {
            SeqAudioRender.planChainWav(patterns)
        } catch (invalid: IllegalArgumentException) {
            _status.value = invalid.message ?: "CHAIN WAV SIZE INVALID"
            return
        }
        val number = (index + 1).toString().padStart(2, '0')
        val gains = project.channelGains()
        _status.value = "RENDERING CHAIN $number…"
        prepareExport(
            PatternFile.WAV, "CHAIN_${number}_BOUNCE.wav", openDocument,
            requiredBytes = plan.bytes, audioLabel = "BOUNCE CHAIN $number"
        ) { output ->
            SeqAudioRender.writeChain(output, entries, sounds, gains, plan, ::reportRenderProgress)
        }
    }

    private fun canPrepareAudioExport(): Boolean {
        if (exportBusy) {
            _status.value = "EXPORT ALREADY IN PROGRESS"
            return false
        }
        if (_audioSaveRetry.value == null) return true
        _status.value = "RETRY SAVE OR DISCARD THE PREVIOUS AUDIO EXPORT"
        return false
    }

    private fun reportRenderProgress(phase: SeqAudioRender.Phase, percent: Int) {
        val exportPhase = when (phase) {
            SeqAudioRender.Phase.RENDER -> AudioExportPhase.RENDER
            SeqAudioRender.Phase.ZIP -> AudioExportPhase.ZIP
        }
        reportAudioProgress(exportPhase, percent)
    }

    private fun reportAudioProgress(phase: AudioExportPhase, percent: Int) {
        _audioExportProgress.update { progress ->
            if (progress == null || progress.cancelling) progress else progress.copy(phase = phase, percent = percent)
        }
    }

    fun cancelAudioRender() {
        val job = audioRenderJob?.takeIf { it.isActive } ?: return
        _audioExportProgress.update { it?.copy(cancelling = true) }
        job.cancel()
    }

    private fun resolveAudioExportSounds(
        project: SeqProject, patterns: List<SeqPattern>, noNotes: String, onBlocked: (List<SeqAddress>) -> Unit
    ): Map<SeqAddress, KitPad>? {
        val used = patterns.asSequence().flatMap { it.loopTimeline() }.map { it.event.sound }.distinct()
            .filter { project.levelFor(it) > 0 }.toList()
        if (used.isEmpty()) {
            _status.value = noNotes
            return null
        }
        val sounds = used.mapNotNull { sound ->
            resolveSound(sound)?.takeIf { it.pcm.isNotEmpty() }?.let { sound to it }
        }.toMap()
        if (sounds.size != used.size) {
            _status.value = "AUDIO EXPORT BLOCKED · ${used.size - sounds.size} SOUNDS UNAVAILABLE"
            onBlocked(used.sortedBy { it.index })
            return null
        }
        return sounds
    }

    fun acknowledgeBinImport(address: SeqAddress): Boolean = _importedBin.compareAndSet(address, null)

    private fun canImportBin(address: SeqAddress): Boolean {
        if (!canWritePattern(address)) return false
        if (recording?.address == address || pendingRecordEdits[address.index] != 0) {
            _status.value = "FINISH RECORDING ${address.label} BEFORE BIN IMPORT"
            return false
        }
        return true
    }

    fun setStatus(message: String) {
        _status.value = message
    }

    fun exportPatternBinBytes(address: SeqAddress): ByteArray? {
        val pattern = _project.value?.patterns?.get(address) ?: return null
        return try {
            SeqPatternBin.encode(pattern)
        } catch (invalid: IllegalArgumentException) {
            _status.value = invalid.message ?: "INVALID PATTERN FOR BIN"
            null
        }
    }

    fun canImportBinSlot(address: SeqAddress, replace: Boolean): Boolean {
        val project = _project.value ?: return false
        if (!canImportBin(address)) return false
        if (project.patterns[address] != null && !replace) {
            _status.value = "TARGET PATTERN ALREADY EXISTS"
            return false
        }
        return true
    }

    suspend fun importBinBytesSuspend(address: SeqAddress, bytes: ByteArray, replace: Boolean) {
        loadProject.join()
        val project = _project.value ?: return
        if (!canImportBin(address)) return
        val previous = project.patterns[address]
        if (previous != null && !replace) {
            _status.value = "TARGET PATTERN ALREADY EXISTS"
            return
        }
        try {
            val pattern = withContext(Dispatchers.Default) {
                SeqPatternBin.read(bytes.inputStream(), previous?.bpm ?: 120)
            }
            if (!canImportBin(address)) return
            if (_project.value?.patterns?.get(address) != previous) {
                _status.value = "TARGET PATTERN CHANGED"
                return
            }
            if (!updatePattern(address, pattern)) return
            _status.value = "USB BIN LOADED ${address.label} · ${pattern.bpm} BPM"
            _importedBin.value = address
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (invalid: IllegalArgumentException) {
            _status.value = invalid.message ?: "INVALID MKII BIN"
        } catch (_: Exception) {
            _status.value = "USB BIN IMPORT FAILED"
        }
    }

    fun importBin(uri: Uri, address: SeqAddress, replace: Boolean) {
        scope.launch {
            loadProject.join()
            val project = _project.value ?: return@launch
            if (!canImportBin(address)) return@launch
            val previous = project.patterns[address]
            if (previous != null && !replace) {
                _status.value = "TARGET PATTERN ALREADY EXISTS"
                return@launch
            }
            try {
                val pattern = withContext(Dispatchers.IO) {
                    val input = checkNotNull(context.contentResolver.openInputStream(uri))
                    input.use { SeqPatternBin.read(it, previous?.bpm ?: 120) }
                }
                if (!canImportBin(address)) return@launch
                if (_project.value?.patterns?.get(address) != previous) {
                    _status.value = "TARGET PATTERN CHANGED"
                    return@launch
                }
                if (!updatePattern(address, pattern)) return@launch
                _status.value = "BIN LOADED ${address.label} · ${pattern.bpm} BPM"
                _importedBin.value = address
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (invalid: IllegalArgumentException) {
                _status.value = invalid.message ?: "INVALID MKII BIN"
            } catch (_: Exception) {
                _status.value = "BIN IMPORT FAILED"
            }
        }
    }

    private fun storePendingAudioSave(request: PendingAudioSave) {
        val stream = pendingAudioMetadata.startWrite()
        try {
            val data = DataOutputStream(stream)
            data.writeUTF(request.format.name)
            data.writeUTF(request.name)
            data.writeLong(request.bytes)
            data.flush()
            pendingAudioMetadata.finishWrite(stream)
        } catch (error: Exception) {
            pendingAudioMetadata.failWrite(stream)
            throw error
        }
    }

    private fun restorePendingAudioSave(): PendingAudioSave? {
        return try {
            val request = pendingAudioMetadata.openRead().use { stream ->
                val data = DataInputStream(stream)
                val format = when (data.readUTF()) {
                    PatternFile.WAV.name -> PatternFile.WAV
                    PatternFile.STEMS.name -> PatternFile.STEMS
                    else -> return null
                }
                val name = data.readUTF()
                val bytes = data.readLong()
                if (bytes <= 0 || !name.matches(Regex("[A-Za-z0-9_]+\\.${format.extension}"))) return null
                PendingAudioSave(format, name, bytes)
            }
            pendingExports.getValue(request.format).openRead().use { stream ->
                request.takeIf { stream.channel.size() == it.bytes }
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun prepareExport(
        format: PatternFile, name: String, openDocument: (String) -> Unit,
        requiredBytes: Long = 0, audioLabel: String? = null, write: suspend (OutputStream) -> Unit
    ) {
        if (exportBusy) return
        val pendingExport = pendingExports.getValue(format)
        exportBusy = true
        if (audioLabel != null) _audioExportProgress.value = AudioExportProgress(audioLabel)
        val job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var pickerOpened = false
            try {
                val audio = withContext(Dispatchers.IO) {
                    pendingExport.delete()
                    if (requiredBytes > 0) {
                        require(context.filesDir.usableSpace >= requiredBytes) { "NOT ENOUGH STORAGE FOR CHAIN WAV" }
                    }
                    val stage = pendingExport.startWrite()
                    try {
                        write(stage)
                        ensureActive()
                        pendingExport.finishWrite(stage)
                    } catch (error: Exception) {
                        pendingExport.failWrite(stage)
                        throw error
                    }
                    val bytes = pendingExport.openRead().use { it.channel.size() }
                    check(bytes > 0)
                    if (audioLabel == null) null else PendingAudioSave(format, name, bytes).also { request ->
                        try {
                            storePendingAudioSave(request)
                        } catch (error: Exception) {
                            pendingExport.delete()
                            throw error
                        }
                    }
                }
                if (audio != null) {
                    stagedAudioSave = audio
                    _status.value = "CHOOSE FILE FOR $audioLabel"
                }
                openDocument(name)
                pickerOpened = true
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable + Dispatchers.IO) {
                    pendingExport.delete()
                    if (audioLabel != null) pendingAudioMetadata.delete()
                }
                if (audioLabel != null) stagedAudioSave = null
                if (audioLabel != null && _audioExportProgress.value?.cancelling == true) {
                    _status.value = "$audioLabel CANCELLED"
                }
                throw cancelled
            } catch (invalid: IllegalArgumentException) {
                _status.value = invalid.message ?: "PATTERN EXPORT FAILED"
            } catch (failed: IllegalStateException) {
                _status.value = failed.message ?: "PATTERN EXPORT FAILED"
            } catch (_: Exception) {
                _status.value = "PATTERN EXPORT FAILED"
            } finally {
                if (audioLabel != null) {
                    _audioExportProgress.value = null
                    audioRenderJob = null
                    if (!pickerOpened) _audioSaveRetry.value = stagedAudioSave
                }
                if (!pickerOpened) exportBusy = false
            }
        }
        if (audioLabel != null && job.isActive) audioRenderJob = job
    }

    fun retryAudioSave(openDocument: (PendingAudioSave) -> Unit) {
        if (exportBusy) return
        val request = _audioSaveRetry.value ?: return
        exportBusy = true
        _audioSaveRetry.value = null
        _status.value = "CHOOSE FILE FOR ${request.name}"
        try {
            openDocument(request)
        } catch (_: Exception) {
            _audioSaveRetry.value = request
            _status.value = "COULD NOT OPEN FILE PICKER"
            exportBusy = false
        }
    }

    fun copyStagedWavToPad(
        bank: Int, pad: Int, availablePcmBytes: Long, placePad: (Int, Int, KitPad) -> Boolean
    ) {
        if (exportBusy) return
        val request = _audioSaveRetry.value?.takeIf { it.format == PatternFile.WAV } ?: return
        exportBusy = true
        _audioSaveRetry.value = null
        _status.value = "READING ${request.name}"
        scope.launch {
            try {
                val audio = withContext(Dispatchers.IO) {
                    pendingExports.getValue(request.format).openRead().use {
                        check(it.channel.size() == request.bytes) { "STAGED AUDIO CHANGED" }
                        SeqAudioRender.readBouncePad(it, request.bytes, request.name.removeSuffix(".wav"), availablePcmBytes)
                    }
                }
                _status.value = if (placePad(bank, pad, audio)) {
                    refreshCollectorPads(mapOf(bank to setOf(pad)))
                    "BOUNCE COPIED TO [PADS] B${bank + 1} PAD ${(pad + 1).toString().padStart(2, '0')}"
                } else "BOUNCE PAD COPY FAILED"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (invalid: IllegalArgumentException) {
                _status.value = invalid.message ?: "INVALID BOUNCE WAV"
            } catch (_: Exception) {
                _status.value = "COULD NOT READ BOUNCE WAV"
            } finally {
                _audioSaveRetry.value = request
                exportBusy = false
            }
        }
    }

    fun discardAudioSave() {
        if (exportBusy) return
        val request = _audioSaveRetry.value ?: return
        saveStagedExport(null, request.format, discard = true)
    }

    fun writePatternExport(uri: Uri?, format: PatternFile) = saveStagedExport(uri, format)

    private fun saveStagedExport(uri: Uri?, format: PatternFile, discard: Boolean = false) {
        val pendingExport = pendingExports.getValue(format)
        exportBusy = true
        scope.launch {
            var audio: PendingAudioSave? = null
            try {
                loadProject.join()
                val request = stagedAudioSave?.takeIf { it.format == format }
                audio = request
                if (request != null) {
                    if (uri == null && !discard) {
                        _audioSaveRetry.value = request
                        _status.value = "SAVE CANCELLED · AUDIO READY TO RETRY"
                        return@launch
                    }
                    _audioSaveRetry.value = null
                    if (uri != null) {
                        _status.value = "SAVING ${request.name}"
                        _audioExportProgress.value = AudioExportProgress(request.name, AudioExportPhase.SAVE)
                    }
                }
                withContext(Dispatchers.IO) {
                    if (uri != null) {
                        pendingExport.openRead().use { input ->
                            if (request != null) check(input.channel.size() == request.bytes) { "STAGED AUDIO CHANGED" }
                            val output = checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))
                            output.use {
                                if (request == null) input.copyTo(it)
                                else copyAudioToDestination(input, it, request.bytes)
                            }
                        }
                    }
                    pendingExport.delete()
                    if (request != null) pendingAudioMetadata.delete()
                }
                if (request != null) stagedAudioSave = null
                _status.value = when {
                    discard -> "STAGED AUDIO DISCARDED"
                    uri != null -> "$format EXPORTED"
                    else -> null
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (audio != null) _audioSaveRetry.value = audio
                _status.value = when {
                    discard -> "COULD NOT DISCARD STAGED AUDIO"
                    audio != null -> "SAVE FAILED · AUDIO READY TO RETRY"
                    else -> "$format EXPORT FAILED"
                }
            } finally {
                if (audio != null && uri != null) _audioExportProgress.value = null
                exportBusy = false
            }
        }
    }

    private suspend fun copyAudioToDestination(input: InputStream, output: OutputStream, bytes: Long) {
        val buffer = ByteArray(64 * 1024)
        var copied = 0L
        var reportedPercent = 0
        while (copied < bytes) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer, 0, minOf(buffer.size.toLong(), bytes - copied).toInt())
            check(count > 0) { "STAGED AUDIO ENDED EARLY" }
            output.write(buffer, 0, count)
            copied += count
            val percent = (copied * 100 / bytes).toInt().coerceAtMost(99)
            if (percent > reportedPercent) {
                reportedPercent = percent
                reportAudioProgress(AudioExportPhase.SAVE, percent)
            }
        }
    }
}
