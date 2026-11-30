package com.dedanche.sp404companion.ui.viewmodel

import android.content.Context
import android.net.Uri
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.PadPreviewPlayer
import com.dedanche.sp404companion.core.audio.hatPriority
import com.dedanche.sp404companion.core.seq.SEQ_MAX_EVENTS
import com.dedanche.sp404companion.core.seq.SEQ_PADS
import com.dedanche.sp404companion.core.seq.SEQ_STEP
import com.dedanche.sp404companion.core.seq.SEQ_TICKS_PER_BEAT
import com.dedanche.sp404companion.core.seq.SEQ_TRACKS
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqEvent
import com.dedanche.sp404companion.core.seq.SeqGeneratedDraft
import com.dedanche.sp404companion.core.seq.SeqMidi
import com.dedanche.sp404companion.core.seq.SeqMix
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqProject
import com.dedanche.sp404companion.core.seq.SeqProjectStorage
import com.dedanche.sp404companion.core.seq.SeqQuantize
import com.dedanche.sp404companion.core.seq.SeqSubstep
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Editor state and persistence for the local sequencer project. Called on the UI thread. */
internal class SequencerSession(
    private val context: Context,
    private val scope: CoroutineScope,
    private val player: PadPreviewPlayer,
    private val resolveSound: (SeqAddress) -> KitPad?
) {
    enum class RecordMode { WAITING, RECORDING, REHEARSAL }
    enum class CountIn(val label: String, val bars: Int) {
        OFF("OFF", 0), ONE("1MEAS", 1), TWO("2MEAS", 2), WAIT("WAIT", 0)
    }
    data class Take(val address: SeqAddress, val request: Long, val mode: RecordMode)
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
    private val _project = MutableStateFlow<SeqProject?>(null)
    val project = _project.asStateFlow()
    private val _status = MutableStateFlow<String?>(null)
    val status = _status.asStateFlow()
    private val _transport = MutableStateFlow(Transport())
    val transport = _transport.asStateFlow()
    private val _generatedDraft = MutableStateFlow<SeqGeneratedDraft?>(null)
    val generatedDraft = _generatedDraft.asStateFlow()
    private val _take = MutableStateFlow<Take?>(null)
    val take = _take.asStateFlow()
    private val _canUndo = MutableStateFlow(false)
    val canUndo = _canUndo.asStateFlow()
    private val _metronome = MutableStateFlow(false)
    val metronome = _metronome.asStateFlow()
    private val _metroVolume = MutableStateFlow(3)
    val metroVolume = _metroVolume.asStateFlow()
    private val _countIn = MutableStateFlow(CountIn.OFF)
    val countIn = _countIn.asStateFlow()
    private var recordGeneration = 0L
    private var beforeTake: List<SeqEvent>? = null
    private var waitStart: WaitStart? = null
    private val waitingStrikes = mutableListOf<Strike>()
    private var reloadAfterArming = false
    private var heldSound: SeqAddress? = null
    val audioSettings = player.settings
    private val requests = LinkedHashMap<Long, PlayRequest>()
    private var serial = 0L
    private var activeId = 0L
    private var stoppedThrough = 0L
    private var queuedId = 0L
    private var reload: Job? = null
    private val deferredReloads = mutableSetOf<SeqAddress>()
    private data class MidiExport(val address: SeqAddress, val pattern: SeqPattern, val tracks: Map<SeqAddress, SeqMidi.Track>?)
    private var pendingMidi: MidiExport? = null

    init {
        scope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) { storage.load() }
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
                if (position.id <= stoppedThrough) return@collect
                val request = requests[position.id] ?: return@collect
                activeId = position.id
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
                if (reload?.isActive != true) scheduleDeferredReload()
            }
        }
    }

    fun updatePattern(address: SeqAddress, pattern: SeqPattern?) {
        val current = _project.value ?: return
        if (current.patterns[address] == pattern) return
        storage.savePattern(address, pattern)
        val patterns = if (pattern == null) current.patterns - address else current.patterns + (address to pattern)
        _project.value = current.copy(patterns = patterns)
        val scheduled = _transport.value
        val take = _take.value
        if (pattern == null && (address == scheduled.playing || address == scheduled.queued || address == take?.address)) {
            stop()
        } else if (take?.address == address && take.mode == RecordMode.WAITING) {
            reloadAfterArming = true
        } else if (address == scheduled.playing || address == scheduled.queued) {
            deferredReloads += address
            if (shouldReload(address)) scheduleReload(address)
        }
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
                queue(address, false, refresh = true)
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
        val offsets = if (gate || startPercent != 0) listOf(0) else substep.offsets()
        if (pattern.events.any(inStep)) {
            updatePattern(address, pattern.copy(events = pattern.events.filterNot(inStep)))
        } else if (pattern.events.size + offsets.size <= SEQ_MAX_EVENTS) {
            val events = offsets.map { delta ->
                SeqEvent(tick + delta, sound, minOf(127, velocity),
                    if (gate) duration else minOf(duration, SEQ_STEP / substep.divisions), pitch,
                    startPercent * SEQ_STEP / 100, gate = gate)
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
        updatePattern(address, pattern.copy(events = events))
        return true
    }

    fun eraseBar(address: SeqAddress, bar: Int, sound: SeqAddress?) {
        val pattern = _project.value?.patterns?.get(address) ?: return
        val events = pattern.events.filterNot { it.tick / pattern.barTicks == bar && (sound == null || it.sound == sound) }
        updatePattern(address, pattern.copy(events = events))
    }

    fun setHeldSound(address: SeqAddress?) {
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
        _countIn.value = CountIn.entries[(_countIn.value.ordinal + 1) % CountIn.entries.size]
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

    fun audition(address: SeqAddress, velocity: Int = 127) {
        val level = _project.value?.levelFor(address) ?: return
        if (level > 0) resolveSound(address)?.let { player.playSequencePad(address, it, velocity) }
    }

    fun launchPattern(address: SeqAddress, immediate: Boolean = false) {
        reload?.cancel()
        finishRecording()
        if (_transport.value.playing == address && !immediate) stop()
        else queue(address, immediate)
    }

    fun enterStepRecording(address: SeqAddress) {
        finishRecording()
        if (_transport.value.playing != address && _transport.value.queued != address) queue(address, false)
    }

    private fun queue(address: SeqAddress, immediate: Boolean, countInBars: Int = 0, refresh: Boolean = false): Long? {
        val pattern = _project.value?.patterns?.get(address) ?: return null
        return queuePattern(address, pattern, immediate, countInBars, refresh)
    }

    private fun queuePattern(
        address: SeqAddress?, pattern: SeqPattern, immediate: Boolean, countInBars: Int = 0, refresh: Boolean = false
    ): Long {
        if (address != null) deferredReloads.remove(address)
        val id = ++serial
        requests.keys.removeAll { it < id - 64 && it != activeId && it != queuedId && it != _take.value?.request }
        requests[id] = PlayRequest(address, pattern.copy(events = emptyList()))
        queuedId = id
        _transport.value = _transport.value.copy(queued = address, queuedDraft = address == null)
        if (!refresh) _status.value = null
        player.playSequence(id, address?.index ?: SEQ_TRACKS, pattern, resolveSound, immediate, countInBars,
            _metroVolume.value, onQueued = { missing ->
                scope.launch {
                    if ((id == queuedId || id == activeId) && (!refresh || missing > 0)) {
                        _status.value = missing.takeIf { it > 0 }?.let { "$it SOUND SLOT(S) MISSING" }
                    }
                }
            }) { error ->
            scope.launch {
                requests.remove(id)
                if (queuedId == id) {
                    queuedId = requests.keys.lastOrNull { it in (maxOf(activeId, stoppedThrough) + 1) until id } ?: 0L
                    val queued = requests[queuedId]
                    _transport.value = _transport.value.copy(queued = queued?.address,
                        queuedDraft = queued != null && queued.address == null)
                    _status.value = error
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
        _generatedDraft.value = draft
        if (_transport.value.playingDraft || _transport.value.queuedDraft) {
            if (draft.pattern.events.isEmpty()) stop() else previewGenerated()
        }
    }

    fun previewGenerated() {
        val pattern = _generatedDraft.value?.pattern?.takeIf { it.events.isNotEmpty() } ?: return
        finishRecording()
        reload?.cancel()
        queuePattern(null, pattern, immediate = true)
    }

    fun saveGenerated(address: SeqAddress) {
        val pattern = _generatedDraft.value?.pattern?.takeIf { it.events.isNotEmpty() } ?: return
        updatePattern(address, pattern)
        _status.value = "PATTERN SAVED ${address.label}"
    }

    fun beginRecording(address: SeqAddress): Boolean {
        val pattern = _project.value?.patterns?.get(address) ?: return false
        finishRecording()
        reload?.cancel()
        val stopped = !_transport.value.running
        val count = if (stopped) _countIn.value else CountIn.OFF
        val id = if (count == CountIn.WAIT) 0L else queue(address, false, count.bars) ?: return false
        recordGeneration++
        beforeTake = pattern.events
        _canUndo.value = false
        _take.value = Take(address, id, RecordMode.WAITING)
        return true
    }

    fun toggleRehearsal() {
        val recording = _take.value ?: return
        if (recording.mode == RecordMode.WAITING) return
        waitStart = null
        recordGeneration++
        if (recording.mode == RecordMode.RECORDING) {
            _take.value = recording.copy(mode = RecordMode.REHEARSAL)
        } else {
            beforeTake = _project.value?.patterns?.get(recording.address)?.events
            _canUndo.value = false
            _take.value = recording.copy(mode = RecordMode.RECORDING)
        }
    }

    fun finishRecording() {
        val take = _take.value
        if (take != null) {
            flushWaitingStrikes(take.address)
            _take.value = null
            if (reloadAfterArming && shouldReload(take.address)) scheduleReload(take.address)
        }
        waitStart = null
        waitingStrikes.clear()
        reloadAfterArming = false
        beforeTake = null
        _canUndo.value = false
    }

    private fun flushWaitingStrikes(address: SeqAddress) {
        val start = waitStart ?: return
        if (waitingStrikes.isEmpty()) return
        val notes = waitingStrikes.map { it.event(start.clock, start.tickAt(it.timeNs)) }
        waitingStrikes.clear()
        appendCapturedNotes(address, notes)
    }

    fun undoRecording() {
        val take = _take.value ?: return
        val previous = beforeTake ?: return
        val pattern = _project.value?.patterns?.get(take.address) ?: return
        recordGeneration++
        waitingStrikes.clear()
        updatePattern(take.address, pattern.copy(events = previous))
        _canUndo.value = false
    }

    fun strike(sound: SeqAddress, atNs: Long, velocity: Int, quantize: SeqQuantize, strength: Int) {
        val take = _take.value
        if (take == null || take.mode == RecordMode.REHEARSAL) {
            audition(sound, velocity)
            return
        }
        val strike = Strike(sound, atNs, velocity, quantize, strength)
        if (take.request == 0L) {
            val pattern = _project.value?.patterns?.get(take.address) ?: return
            if (resolveSound(sound) == null) return
            val clock = pattern.copy(events = emptyList())
            waitStart = WaitStart(atNs, clock)
            appendCapturedNotes(take.address, listOf(strike.event(clock, 0)))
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
        val generation = recordGeneration
        player.captureSequence(atNs) { position ->
            scope.launch {
                if (recordGeneration != generation) return@launch
                val clock = position?.let { captureClock(take, it) }
                if (position != null && clock != null) {
                    waitStart = null
                    appendCapturedNotes(take.address, listOf(strike.event(clock, position.tick)))
                } else if (position == null && start != null) {
                    // UI can see the rendered start before it reaches the output device.
                    appendCapturedNotes(take.address, listOf(strike.event(start.clock, start.tickAt(atNs))))
                }
            }
        }
        audition(sound, velocity)
    }

    private fun captureClock(take: Take, position: PadPreviewPlayer.SequencePosition): SeqPattern? =
        requests[position.id]?.takeIf { position.id >= take.request && it.address == take.address }?.clock

    private fun appendCapturedNotes(address: SeqAddress, notes: List<SeqEvent>) {
        val pattern = _project.value?.patterns?.get(address) ?: return
        val occupied = if (notes.size > 1) {
            pattern.events.asSequence().filter { it.velocity > 0 }
                .map { it.sound.index to pattern.startOf(it) }.toHashSet()
        } else null
        val additions = ArrayList<SeqEvent>(notes.size)
        for (note in notes) {
            if (note.tick !in 0 until pattern.lengthTicks) continue
            val tick = pattern.startOf(note)
            val free = occupied?.add(note.sound.index to tick)
                ?: pattern.events.none { it.velocity > 0 && it.sound == note.sound && pattern.startOf(it) == tick }
            if (!free) continue
            if (pattern.events.size + additions.size >= SEQ_MAX_EVENTS) {
                _status.value = "PATTERN NOTE LIMIT REACHED"
                break
            }
            additions += note
        }
        if (additions.isNotEmpty()) {
            updatePattern(address, pattern.copy(events = pattern.events + additions))
            if (_take.value?.address == address) _canUndo.value = true
        }
    }

    fun beginErase(sound: SeqAddress, startNs: Long): ((Long) -> Unit)? {
        val take = _take.value?.takeIf { it.mode == RecordMode.RECORDING } ?: return null
        val generation = recordGeneration
        var start: Pair<PadPreviewPlayer.SequencePosition, SeqPattern>? = null
        player.captureSequence(startNs) { first ->
            scope.launch {
                if (recordGeneration != generation || first == null) return@launch
                val clock = captureClock(take, first) ?: return@launch
                start = first to clock
            }
        }
        return { endNs ->
            player.captureSequence(endNs) { last ->
                scope.launch {
                    if (recordGeneration != generation || last == null || endNs < startNs) return@launch
                    val (first, firstClock) = start ?: return@launch
                    val lastClock = captureClock(take, last) ?: return@launch
                    val pattern = _project.value?.patterns?.get(take.address) ?: return@launch
                    val firstTick = firstClock.loopStartTick + first.tick
                    val lastTick = lastClock.loopStartTick + last.tick
                    val firstEnd = firstClock.loopStartTick + firstClock.loopLengthTicks
                    val loopNs = firstClock.loopLengthTicks * (60_000_000_000.0 / (firstClock.bpm * SEQ_TICKS_PER_BEAT))
                    val events = pattern.events.filterNot { event ->
                        if (event.sound != sound) return@filterNot false
                        val tick = pattern.startOf(event)
                        if (firstClock == lastClock && endNs - startNs >= loopNs) {
                            tick in firstClock.loopStartTick until firstEnd
                        } else if (first.id == last.id && firstTick <= lastTick) {
                            tick in firstTick..lastTick
                        } else {
                            tick in firstTick until firstEnd || tick in lastClock.loopStartTick..lastTick
                        }
                    }
                    if (events.size != pattern.events.size) {
                        updatePattern(take.address, pattern.copy(events = events))
                        if (_take.value?.address == take.address) _canUndo.value = true
                    }
                }
            }
        }
    }

    fun stop() {
        reload?.cancel()
        deferredReloads.clear()
        stoppedThrough = serial
        activeId = 0L
        queuedId = 0L
        _transport.value = Transport()
        finishRecording()
        setHeldSound(null)
        player.stopSequence()
    }

    fun prepareMidi(address: SeqAddress, profile: SeqMidi.Profile): String? {
        val project = _project.value ?: return null
        val pattern = project.patterns[address] ?: return null
        val sp404 = profile == SeqMidi.Profile.SP404
        if (sp404 && !SeqMidi.supportsSp404(pattern)) {
            _status.value = "SP-404 MID: USE 1/2/4/8/16/32/64 BARS"
            return null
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
            return null
        }
        pendingMidi = MidiExport(address, pattern, tracks)
        return if (sp404) "SP404_${address.label}.mid" else "PAT_${address.label}.mid"
    }

    fun writeMidi(uri: Uri?) {
        val (address, pattern, tracks) = pendingMidi ?: return
        pendingMidi = null
        if (uri == null) return
        scope.launch {
            _status.value = try {
                withContext(Dispatchers.IO) {
                    val data = SeqMidi.encode(pattern, tracks)
                    val output = checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))
                    output.use { it.write(data) }
                }
                "MIDI EXPORTED ${address.label}"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                "MIDI EXPORT FAILED"
            }
        }
    }
}
