package com.dedanche.sp404companion.ui.viewmodel

import android.content.Context
import android.net.Uri
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.PadPreviewPlayer
import com.dedanche.sp404companion.core.seq.SEQ_MAX_EVENTS
import com.dedanche.sp404companion.core.seq.SEQ_STEP
import com.dedanche.sp404companion.core.seq.SEQ_TICKS_PER_BEAT
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqEvent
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
        val step: Int = 0
    )

    private data class PlayRequest(val address: SeqAddress, val barTicks: Int, val loopStart: Int)
    private val storage = SeqProjectStorage(context)
    private val _project = MutableStateFlow<SeqProject?>(null)
    val project = _project.asStateFlow()
    private val _status = MutableStateFlow<String?>(null)
    val status = _status.asStateFlow()
    private val _transport = MutableStateFlow(Transport())
    val transport = _transport.asStateFlow()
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
    private var heldSound: SeqAddress? = null
    val audioSettings = player.settings
    private val requests = LinkedHashMap<Long, PlayRequest>()
    private var serial = 0L
    private var activeId = 0L
    private var queuedId = 0L
    private var reload: Job? = null
    private var pendingMidi: Pair<SeqAddress, SeqPattern>? = null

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
                val request = requests[position.id] ?: return@collect
                activeId = position.id
                if (queuedId == activeId) queuedId = 0L
                requests.keys.removeAll { it < activeId }
                _take.value?.let {
                    if (it.mode == RecordMode.WAITING && it.request == activeId) {
                        _take.value = it.copy(mode = RecordMode.RECORDING)
                    }
                }
                _transport.value = Transport(request.address, requests[queuedId]?.address,
                    (position.tick + request.loopStart) / request.barTicks, position.tick % request.barTicks / SEQ_STEP)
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
        if (pattern == null && (address == scheduled.playing || address == scheduled.queued)) {
            stop()
        } else if (address == scheduled.queued || (address == scheduled.playing && scheduled.queued == null)) {
            reload?.cancel()
            reload = scope.launch {
                if (_take.value == null) delay(75) else delay(12)
                val live = _transport.value
                if (address == live.queued || (address == live.playing && live.queued == null)) {
                    queue(address, false)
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

    fun editNote(address: SeqAddress, original: SeqEvent, edited: SeqEvent?) {
        val pattern = _project.value?.patterns?.get(address) ?: return
        val index = pattern.events.indexOf(original)
        if (index < 0) return
        val events = pattern.events.toMutableList()
        events.removeAt(index)
        if (edited != null) {
            events.removeAll { it.sound == edited.sound && pattern.startOf(it) == pattern.startOf(edited) }
            events.add(edited)
        }
        updatePattern(address, pattern.copy(events = events))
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

    fun updateMix(address: SeqAddress, settings: SeqMix) {
        val current = _project.value ?: return
        storage.saveMix(address, settings)
        val mix = if (settings == SeqMix()) current.mix - address else current.mix + (address to settings)
        val updated = current.copy(mix = mix)
        _project.value = updated
        player.setSequenceMix(updated.channelGains(heldSound))
    }

    fun previewMix(address: SeqAddress, settings: SeqMix) {
        val current = _project.value ?: return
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

    private fun queue(address: SeqAddress, immediate: Boolean, countInBars: Int = 0): Long? {
        val pattern = _project.value?.patterns?.get(address) ?: return null
        val soundsUsed = pattern.loopTimeline().filter { it.event.velocity > 0 }.mapTo(HashSet()) { it.event.sound }
        val sounds = soundsUsed.mapNotNull { sound -> resolveSound(sound)?.let { sound to it } }.toMap()
        if (sounds.isEmpty() && soundsUsed.isNotEmpty()) {
            _status.value = "PATTERN SOUNDS ARE MISSING FROM [PADS]"
            return null
        }
        val previousQueue = queuedId
        val id = ++serial
        requests[id] = PlayRequest(address, pattern.barTicks, pattern.loopStartTick)
        queuedId = id
        _transport.value = _transport.value.copy(queued = address)
        _status.value = (soundsUsed.size - sounds.size).takeIf { it > 0 }?.let { "$it SOUND SLOT(S) MISSING" }
        player.playSequence(id, address, pattern, sounds, immediate, countInBars, _metroVolume.value) { error ->
            scope.launch {
                requests.remove(id)
                if (_take.value?.request == id && _take.value?.mode == RecordMode.WAITING) finishRecording()
                if (queuedId == id) {
                    queuedId = previousQueue.takeIf { it != activeId && requests.containsKey(it) } ?: 0L
                    _transport.value = _transport.value.copy(queued = requests[queuedId]?.address)
                    _status.value = error
                }
            }
        }
        return id
    }

    fun beginRecording(address: SeqAddress): Boolean {
        val pattern = _project.value?.patterns?.get(address) ?: return false
        reload?.cancel()
        val stopped = _transport.value.playing == null && _transport.value.queued == null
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
        _take.value = null
        beforeTake = null
        _canUndo.value = false
    }

    fun undoRecording() {
        val take = _take.value ?: return
        val previous = beforeTake ?: return
        val pattern = _project.value?.patterns?.get(take.address) ?: return
        recordGeneration++
        updatePattern(take.address, pattern.copy(events = previous))
        _canUndo.value = false
    }

    fun strike(sound: SeqAddress, atNs: Long, velocity: Int, quantize: SeqQuantize, strength: Int) {
        val take = _take.value
        if (take?.mode == RecordMode.WAITING && take.request == 0L) {
            val pattern = _project.value?.patterns?.get(take.address) ?: return
            val note = quantize.capture(pattern, pattern.loopStartTick, strength, sound, velocity)
            val duplicate = pattern.events.any { it.sound == sound && pattern.startOf(it) == pattern.startOf(note) }
            if (!duplicate && pattern.events.size < SEQ_MAX_EVENTS) {
                updatePattern(take.address, pattern.copy(events = pattern.events + note))
                _canUndo.value = true
            }
            val id = queue(take.address, false) ?: return
            _take.value = take.copy(request = id)
            return
        }
        if (take?.mode != RecordMode.RECORDING) {
            audition(sound, velocity)
            return
        }
        val generation = recordGeneration
        player.captureSequence(atNs) { position ->
            scope.launch {
                if (recordGeneration != generation || position == null || position.id < take.request ||
                    _transport.value.playing != take.address) return@launch
                val pattern = _project.value?.patterns?.get(take.address) ?: return@launch
                val event = quantize.capture(pattern, position.tick + pattern.loopStartTick, strength, sound, velocity)
                val duplicate = pattern.events.any {
                    it.sound == sound && pattern.startOf(it) == pattern.startOf(event)
                }
                if (duplicate) return@launch
                if (pattern.events.size >= SEQ_MAX_EVENTS) {
                    _status.value = "PATTERN NOTE LIMIT REACHED"
                    return@launch
                }
                updatePattern(take.address, pattern.copy(events = pattern.events + event))
                if (_take.value != null) _canUndo.value = true
            }
        }
        audition(sound, velocity)
    }

    fun eraseDuringTake(sound: SeqAddress, startNs: Long, endNs: Long) {
        val take = _take.value?.takeIf { it.mode == RecordMode.RECORDING } ?: return
        val generation = recordGeneration
        player.captureSequence(startNs) { first ->
            player.captureSequence(endNs) { last ->
                scope.launch {
                    if (recordGeneration != generation || first == null || last == null ||
                        first.id < take.request || _transport.value.playing != take.address) return@launch
                    val pattern = _project.value?.patterns?.get(take.address) ?: return@launch
                    val loopNs = pattern.loopLengthTicks * (60_000_000_000.0 / (pattern.bpm * SEQ_TICKS_PER_BEAT))
                    val events = pattern.events.filterNot { event ->
                        if (event.sound != sound) return@filterNot false
                        val tick = pattern.startOf(event) - pattern.loopStartTick
                        if (tick !in 0 until pattern.loopLengthTicks) return@filterNot false
                        endNs - startNs >= loopNs ||
                            if (first.tick <= last.tick) tick in first.tick..last.tick
                            else tick >= first.tick || tick <= last.tick
                    }
                    if (events.size != pattern.events.size) {
                        updatePattern(take.address, pattern.copy(events = events))
                        if (_take.value != null) _canUndo.value = true
                    }
                }
            }
        }
    }

    fun stop() {
        reload?.cancel()
        recordGeneration++
        finishRecording()
        setHeldSound(null)
        requests.clear()
        activeId = 0L
        queuedId = 0L
        _transport.value = Transport()
        player.stopSequence()
    }

    fun prepareMidi(address: SeqAddress): String? {
        val pattern = _project.value?.patterns?.get(address)?.takeIf { it.events.isNotEmpty() } ?: return null
        pendingMidi = address to pattern
        return "PAT_${address.label}.mid"
    }

    fun writeMidi(uri: Uri?) {
        val (address, pattern) = pendingMidi ?: return
        pendingMidi = null
        if (uri == null) return
        scope.launch {
            _status.value = try {
                withContext(Dispatchers.IO) {
                    val output = checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))
                    output.use { it.write(SeqMidi.encode(pattern)) }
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
