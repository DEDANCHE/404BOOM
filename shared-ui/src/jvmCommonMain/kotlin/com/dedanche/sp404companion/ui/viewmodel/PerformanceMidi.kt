package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.seq.*
import com.dedanche.sp404companion.core.storage.PcmStorageIo
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Properties

internal data class LearnTarget(val bank: Int, val pad: Int, val spec: String?)

internal class PerformanceMidi(dir: File, private val scope: CoroutineScope) {
    private val file = File(dir, "performance-midi.properties")
    private val mutex = Mutex()
    private val profiles = Array(4) { PerformanceProfile() }
    val current = MutableStateFlow(PerformanceProfile())
    val slot = MutableStateFlow(0)
    val learn = MutableStateFlow<LearnTarget?>(null)
    val message = MutableStateFlow("Notes 36–51  ·  CC 1–8")
    val pedal = IntArray(16)
    val lastPlate = IntArray(16) { -1 }
    var foreground = true
    private var revision = 0
    @Volatile private var saveJob: Job? = null
    private val loadJob: Job

    init {
        loadJob = scope.launch {
            val data = withContext(Dispatchers.IO) {
                runCatching { Properties().apply { file.inputStream().use { load(it) } } }.getOrNull()
            } ?: return@launch
            mutex.withLock {
                if (revision != 0) return@withLock
                for (i in profiles.indices) {
                    val notes = mutableMapOf<Int, Int>()
                    val knobs = mutableMapOf<Int, LearnedKnob>()
                    for (key in data.stringPropertyNames()) {
                        if (key.startsWith("$i.n.")) {
                            val id = key.substringAfterLast('.').toIntOrNull()?.takeIf { it in 0..2047 } ?: continue
                            data.getProperty(key).toIntOrNull()?.takeIf { it in 0..15 }?.let { notes[id] = it }
                        } else if (key.startsWith("$i.k.")) {
                            val rest = key.removePrefix("$i.k.")
                            val value = data.getProperty(key)
                            if ('.' in rest) {
                                // New bank-scoped format: $i.k.<bank>.<ccId> = <pad>,<spec>
                                val bank = rest.substringBefore('.').toIntOrNull() ?: continue
                                val ccId = rest.substringAfter('.').toIntOrNull()?.takeIf { it in 0..2047 } ?: continue
                                val parts = value.split(',', limit = 2)
                                if (parts.size != 2) continue
                                val pad = parts[0].toIntOrNull()?.takeIf { it in 0..15 } ?: continue
                                knobs[bank * 2048 + ccId] = LearnedKnob(bank, pad, parts[1])
                            } else {
                                // Legacy format: $i.k.<ccId> = <bank>,<pad>,<spec>
                                val id = rest.toIntOrNull()?.takeIf { it in 0..2047 } ?: continue
                                val parts = value.split(',', limit = 3)
                                if (parts.size != 3) continue
                                val bank = parts[0].toIntOrNull() ?: continue
                                val pad = parts[1].toIntOrNull()?.takeIf { it in 0..15 } ?: continue
                                knobs[bank * 2048 + id] = LearnedKnob(bank, pad, parts[2])
                            }
                        }
                    }
                    profiles[i] = PerformanceProfile(
                        StrikeCurve.entries.find { it.name == data.getProperty("$i.curve") } ?: StrikeCurve.LINEAR,
                        data.getProperty("$i.pedal").toBoolean(), data.getProperty("$i.pressure", "true").toBoolean(),
                        notes, knobs)
                }
                slot.value = (data.getProperty("slot")?.toIntOrNull() ?: 0).coerceIn(profiles.indices)
                current.value = profiles[slot.value]
            }
        }
    }

    suspend fun awaitPendingSave() {
        saveJob?.join()
    }

    private fun persistLocked(version: Int, snapshot: Array<PerformanceProfile>, active: Int) {
        if (version != revision) return
        val saved = runCatching {
            val data = Properties()
            data["slot"] = active.toString()
            snapshot.forEachIndexed { i, p ->
                data["$i.curve"] = p.curve.name
                data["$i.pedal"] = p.pedal.toString()
                data["$i.pressure"] = p.pressure.toString()
                p.notes.forEach { (id, pad) -> data["$i.n.$id"] = pad.toString() }
                p.knobs.forEach { (k, knob) ->
                    val ccId = k % 2048
                    data["$i.k.${knob.bank}.$ccId"] = "${knob.pad},${knob.spec}"
                }
            }
            val out = ByteArrayOutputStream()
            data.store(out, null)
            file.parentFile?.mkdirs()
            PcmStorageIo.writeAtomicBytes(file, out.toByteArray())
            file.parentFile?.let { PcmStorageIo.syncDirectory(it) }
        }.isSuccess
        if (!saved) message.value = "Profile save failed"
    }

    fun select(index: Int) {
        val safe = index.coerceIn(profiles.indices)
        learn.value = null
        lastPlate.fill(-1)
        pedal.fill(0)
        slot.value = safe
        val prevSave = saveJob
        saveJob = scope.launch {
            runCatching { loadJob.join() }
            runCatching { prevSave?.join() }
            val (version, snapshot, active) = mutex.withLock {
                slot.value = safe
                current.value = profiles[safe]
                Triple(++revision, profiles.copyOf(), safe)
            }
            withContext(Dispatchers.IO) {
                mutex.withLock { persistLocked(version, snapshot, active) }
            }
        }
    }

    fun update(profile: PerformanceProfile) {
        val targetSlot = slot.value
        learn.value = null
        lastPlate.fill(-1)
        pedal.fill(0)
        current.value = profile
        val prevSave = saveJob
        saveJob = scope.launch {
            runCatching { loadJob.join() }
            runCatching { prevSave?.join() }
            val (version, snapshot, active) = mutex.withLock {
                profiles[targetSlot] = profile
                val activeSlot = slot.value
                if (activeSlot == targetSlot) current.value = profile
                Triple(++revision, profiles.copyOf(), activeSlot)
            }
            withContext(Dispatchers.IO) {
                mutex.withLock { persistLocked(version, snapshot, active) }
            }
        }
    }
}

/** Input only. Do not send incoming notes back to the controller via MIDI LIVE. */
fun RandomPadGeneratorViewModel.receivePerformance(status: Int, key: Int, value: Int) {
    viewModelScope.launch(Dispatchers.Main.immediate) {
        val st = _state.value
        val midi = performanceMidi
        if (!midi.foreground || !isPadGridTab(st.activeTab)) return@launch
        val p = midi.current.value
        val channel = status and 15
        val kind = status and 240
        val id = channel * 128 + key
        val bank = st.activeBankSnapshotKey
        midi.learn.value?.let { target ->
            if (target.bank != bank) return@launch
            if (target.spec == null && kind == 0x90) {
                midi.update(p.bindNote(id, target.pad))
                midi.message.value = "CH ${channel+1}  NOTE $key  →  PAD ${target.pad+1}"
            } else if (target.spec != null && kind == 0xb0) {
                if (key == 4 && p.pedal) {
                    midi.message.value = "CC4 reserved for pedal"
                    return@launch
                }
                midi.update(p.bindKnob(id, LearnedKnob(bank, target.pad, target.spec)))
                midi.message.value = "CH ${channel+1}  CC $key  →  ${target.spec}"
            }
            return@launch
        }
        when (kind) {
            0x90 -> {
                val index = p.pad(channel, key) ?: return@launch
                val pad = st.activePads.getOrNull(index)?.kitPad ?: return@launch
                if (pad.pcm.isEmpty()) return@launch
                val hit = st.audition?.resolve(pad) ?: pad
                previewPlayer.playPad(hit, velocity = p.curve.apply(value))
                if (pad.voice == DrumVoice.CYMBAL || pad.voice == DrumVoice.OPEN_HAT) midi.lastPlate[channel] = index
                if (pad.voice == DrumVoice.OPEN_HAT) p.fadeMs(midi.pedal[channel])?.let { previewPlayer.dampPad(hit, it) }
                flashPad(index, false, pad.name)
            }
            0xa0, 0xd0 -> if (p.pressure && value >= 16) {
                val index = if (kind == 0xd0) midi.lastPlate[channel] else p.pad(channel, key) ?: return@launch
                val pad = st.activePads.getOrNull(index)?.kitPad ?: return@launch
                val hit = st.audition?.resolve(pad) ?: pad
                if (pad.voice == DrumVoice.CYMBAL || pad.voice == DrumVoice.OPEN_HAT)
                    previewPlayer.dampPad(hit, 8 + (127 - value) * 2)
            }
            0xb0 -> {
                if (key == 4 && p.pedal) {
                    midi.pedal[channel] = value
                    val ms = p.fadeMs(value) ?: return@launch
                    for (slot in st.activePads) if (slot.kitPad.voice == DrumVoice.OPEN_HAT) {
                        val hit = st.audition?.resolve(slot.kitPad) ?: slot.kitPad
                        previewPlayer.dampPad(hit, ms)
                    }
                } else {
                    val knob = p.knobFor(bank, id)
                    applyMidiCcToSelectedPadKnob(key, value, targetPad = knob?.pad, spec = knob?.spec)
                }
            }
        }
    }
}
