package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.seq.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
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

    init {
        scope.launch {
            val data = withContext(Dispatchers.IO) {
                runCatching { Properties().apply { file.inputStream().use { load(it) } } }.getOrNull()
            } ?: return@launch
            if (revision != 0) return@launch
            for (i in profiles.indices) {
                val notes = mutableMapOf<Int, Int>()
                val knobs = mutableMapOf<Int, LearnedKnob>()
                for (key in data.stringPropertyNames()) {
                    val id = key.substringAfterLast('.').toIntOrNull()?.takeIf { it in 0..2047 } ?: continue
                    val value = data.getProperty(key)
                    if (key.startsWith("$i.n.")) value.toIntOrNull()?.takeIf { it in 0..15 }?.let { notes[id] = it }
                    if (key.startsWith("$i.k.")) {
                        val parts = value.split(',', limit = 3)
                        if (parts.size != 3) continue
                        val bank = parts[0].toIntOrNull() ?: continue
                        val pad = parts[1].toIntOrNull()?.takeIf { it in 0..15 } ?: continue
                        knobs[id] = LearnedKnob(bank, pad, parts[2])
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

    fun select(index: Int) {
        slot.value = index
        update(profiles[index])
    }

    fun update(profile: PerformanceProfile) {
        learn.value = null
        lastPlate.fill(-1)
        pedal.fill(0)
        profiles[slot.value] = profile
        current.value = profile
        val version = ++revision
        val snapshot = profiles.copyOf()
        val active = slot.value
        scope.launch {
            mutex.withLock {
                if (version != revision) return@withLock
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val data = Properties()
                        data["slot"] = active.toString()
                        snapshot.forEachIndexed { i, p ->
                            data["$i.curve"] = p.curve.name
                            data["$i.pedal"] = p.pedal.toString()
                            data["$i.pressure"] = p.pressure.toString()
                            p.notes.forEach { (id, pad) -> data["$i.n.$id"] = pad.toString() }
                            p.knobs.forEach { (id, knob) -> data["$i.k.$id"] = "${knob.bank},${knob.pad},${knob.spec}" }
                        }
                        file.parentFile?.mkdirs()
                        val temp = File(file.parentFile, file.name + ".tmp")
                        temp.outputStream().use { data.store(it, null) }
                        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }.isSuccess
                }
                if (!saved) message.value = "Profile save failed"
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
                previewPlayer.playPad(pad, velocity = p.curve.apply(value))
                if (pad.voice == DrumVoice.CYMBAL || pad.voice == DrumVoice.OPEN_HAT) midi.lastPlate[channel] = index
                if (pad.voice == DrumVoice.OPEN_HAT) p.fadeMs(midi.pedal[channel])?.let { previewPlayer.dampPad(pad, it) }
                flashPad(index, false, pad.name)
            }
            0xa0, 0xd0 -> if (p.pressure && value >= 16) {
                val index = if (kind == 0xd0) midi.lastPlate[channel] else p.pad(channel, key) ?: return@launch
                val pad = st.activePads.getOrNull(index)?.kitPad ?: return@launch
                if (pad.voice == DrumVoice.CYMBAL || pad.voice == DrumVoice.OPEN_HAT)
                    previewPlayer.dampPad(pad, 8 + (127 - value) * 2)
            }
            0xb0 -> {
                if (key == 4 && p.pedal) {
                    midi.pedal[channel] = value
                    val ms = p.fadeMs(value) ?: return@launch
                    for (slot in st.activePads) if (slot.kitPad.voice == DrumVoice.OPEN_HAT)
                        previewPlayer.dampPad(slot.kitPad, ms)
                } else {
                    val knob = p.knobs[id]
                    if (knob == null || knob.bank == bank)
                        applyMidiCcToSelectedPadKnob(key, value, targetPad = knob?.pad, spec = knob?.spec)
                }
            }
        }
    }
}
