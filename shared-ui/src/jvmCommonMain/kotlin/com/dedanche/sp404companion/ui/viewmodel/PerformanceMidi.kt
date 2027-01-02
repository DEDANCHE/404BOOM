package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.seq.*
import com.dedanche.sp404companion.core.storage.PcmStorageIo
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Properties

internal data class LearnTarget(val bank: Int, val pad: Int, val spec: String?)

internal class PerformanceMidi(dir: File, private val scope: CoroutineScope) {
    private val file = File(dir, "performance-midi.properties")
    data class Selection(
        val slot: Int,
        val profile: PerformanceProfile,
        val slotLabels: List<String> = emptyList()
    )
    private val defaultPresets = arrayOf(
        ControllerMidiPreset.SP404MK2,
        ControllerMidiPreset.LAUNCHPAD,
        ControllerMidiPreset.MPD,
        ControllerMidiPreset.CUSTOM
    )
    private val profiles = Array(4) { i -> defaultPresets[i].buildDefaultProfile() }
    @Volatile private var pendingConnectedDevices: List<String> = emptyList()
    val selection = MutableStateFlow<Selection?>(null)
    @Volatile private var saveFailed = false
    val learn = MutableStateFlow<LearnTarget?>(null)
    val message = MutableStateFlow("Notes 36–51  ·  CC 1–8")
    val pedal = IntArray(16)
    val lastDampable = IntArray(16) { -1 }
    val alternate = BooleanArray(16 * 16)
    var foreground = true
    @Volatile private var saveJob: Job? = null
    private val loadJob: Job

    init {
        loadJob = scope.launch {
            val data = withContext(Dispatchers.IO) {
                runCatching { Properties().apply { file.inputStream().use { load(it) } } }.getOrNull()
            } ?: Properties()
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
                val defaults = defaultPresets[i].buildDefaultProfile()
                val savedController = data.getProperty("$i.controller")?.takeIf { it.isNotBlank() }
                    ?: defaults.controllerKey
                val savedName = data.getProperty("$i.name")?.takeIf { it.isNotBlank() }
                    ?: ControllerMidiPreset.fromId(savedController)?.label
                    ?: defaults.name
                val savedCurve = data.getProperty("$i.curve")?.let { c -> StrikeCurve.entries.find { it.name == c } }
                    ?: defaults.curve
                val savedPedal = if (data.containsKey("$i.pedal")) data.getProperty("$i.pedal").toBoolean() else defaults.pedal
                val savedPressure = if (data.containsKey("$i.pressure")) data.getProperty("$i.pressure").toBoolean() else defaults.pressure
                val savedChannel = if (data.containsKey("$i.channel")) {
                    data.getProperty("$i.channel").toIntOrNull()?.takeIf { it in 0..15 }
                } else defaults.defaultChannel
                profiles[i] = PerformanceProfile(
                    curve = savedCurve,
                    pedal = savedPedal,
                    pressure = savedPressure,
                    notes = notes,
                    knobs = knobs,
                    name = savedName,
                    controllerKey = savedController,
                    defaultChannel = savedChannel
                )
            }
            val slot = (data.getProperty("slot")?.toIntOrNull() ?: 0).coerceIn(profiles.indices)
            selection.value = Selection(slot, profiles[slot], currentSlotLabels())
            val queuedDevices = pendingConnectedDevices
            if (queuedDevices.isNotEmpty()) {
                pendingConnectedDevices = emptyList()
                autoSelectForConnectedDevices(queuedDevices)
            }
        }
    }

    suspend fun awaitPendingSave(): Boolean {
        loadJob.join()
        saveJob?.join()
        return !saveFailed
    }

    private fun persist(snapshot: Array<PerformanceProfile>, active: Int) {
        val saved = runCatching {
            val data = Properties()
            data["slot"] = active.toString()
            snapshot.forEachIndexed { i, p ->
                data["$i.curve"] = p.curve.name
                data["$i.pedal"] = p.pedal.toString()
                data["$i.pressure"] = p.pressure.toString()
                if (p.defaultChannel != null) data["$i.channel"] = p.defaultChannel.toString()
                if (p.name.isNotBlank()) data["$i.name"] = p.name
                if (p.controllerKey.isNotBlank()) data["$i.controller"] = p.controllerKey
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
        saveFailed = !saved
        if (!saved) message.value = "Profile save failed"
    }

    private fun currentSlotLabels(): List<String> = List(profiles.size) { slotLabel(it) }

    // Only the main dispatcher mutates the four profiles. Background writers see immutable snapshots.
    private fun publish(slot: Int) {
        learn.value = null
        lastDampable.fill(-1)
        alternate.fill(false)
        pedal.fill(0)
        selection.value = Selection(slot, profiles[slot], currentSlotLabels())
        val snapshot = profiles.copyOf()
        val previous = saveJob
        saveJob = scope.launch(Dispatchers.IO) {
            previous?.join()
            persist(snapshot, slot)
        }
    }

    fun select(index: Int) {
        if (selection.value != null) publish(index.coerceIn(profiles.indices))
    }

    fun update(slot: Int, change: (PerformanceProfile) -> PerformanceProfile) {
        if (selection.value?.slot != slot) return
        profiles[slot] = change(profiles[slot])
        publish(slot)
    }

    fun slotLabel(index: Int): String {
        val profile = profiles.getOrNull(index) ?: return "P${index + 1}"
        val preset = ControllerMidiPreset.fromId(profile.controllerKey)
        return preset?.shortTag ?: profile.name.take(5).uppercase().ifBlank { "P${index + 1}" }
    }

    fun applyControllerPreset(slot: Int, preset: ControllerMidiPreset) {
        if (slot !in profiles.indices) return
        profiles[slot] = preset.buildDefaultProfile()
        message.value = "PRESET LOADED: ${preset.label}"
        publish(slot)
    }

    fun autoSelectForConnectedDevices(deviceNames: List<String>) {
        if (deviceNames.isEmpty()) return
        if (selection.value == null) {
            pendingConnectedDevices = deviceNames
            return
        }
        val (preset, deviceName) = ControllerMidiPreset.matchDevice(deviceNames) ?: return
        val matchingSlot = profiles.indexOfFirst { it.controllerKey.equals(preset.id, ignoreCase = true) }
        if (matchingSlot >= 0 && selection.value?.slot != matchingSlot) {
            publish(matchingSlot)
            message.value = "AUTO: ${preset.label} ($deviceName)"
        }
    }
}

/** Input only. Do not send incoming notes back to the controller via MIDI LIVE. */
fun RandomPadGeneratorViewModel.receivePerformance(status: Int, key: Int, value: Int) {
    viewModelScope.launch(Dispatchers.Main.immediate) {
        val st = _state.value
        val midi = performanceMidi
        if (!midi.foreground || !isPadGridTab(st.activeTab)) return@launch
        val active = midi.selection.value ?: return@launch
        val p = active.profile
        val channel = status and 15
        val kind = status and 240
        if ((kind != 0xd0 && key !in 0..127) || value !in 0..127 || (kind == 0x90 && value == 0)) return@launch
        val id = channel * 128 + key
        val bank = st.activeBankSnapshotKey
        midi.learn.value?.let { target ->
            if (target.bank != bank) return@launch
            if (target.spec == null && kind == 0x90) {
                midi.update(active.slot) { it.bindNote(id, target.pad) }
                midi.message.value = "CH ${channel+1}  NOTE $key  →  PAD ${target.pad+1}"
            } else if (target.spec != null && kind == 0xb0) {
                if (key == 4 && p.pedal) {
                    midi.message.value = "CC4 reserved for pedal"
                    return@launch
                }
                midi.update(active.slot) { it.bindKnob(id, LearnedKnob(bank, target.pad, target.spec)) }
                midi.message.value = "CH ${channel+1}  CC $key  →  ${target.spec}"
            }
            return@launch
        }
        when (kind) {
            0x90 -> {
                val index = p.pad(channel, key) ?: return@launch
                val pad = st.activePads.getOrNull(index)?.kitPad ?: return@launch
                if (pad.pcm.isEmpty()) return@launch
                val hit = pad
                val slot = channel * 16 + index
                if (slot !in midi.alternate.indices || index !in 0..15) return@launch
                val velocity = p.curve.forHit(value, hit, midi.alternate[slot])
                if (p.curve == StrikeCurve.TOUCH) midi.alternate[slot] = !midi.alternate[slot]
                previewPlayer.playPad(hit, velocity = velocity)
                if (pad.malletPatch != null || pad.voice == DrumVoice.CYMBAL || pad.voice == DrumVoice.OPEN_HAT) midi.lastDampable[channel] = index
                if (pad.voice == DrumVoice.OPEN_HAT) p.fadeMs(midi.pedal[channel])?.let { previewPlayer.dampPad(hit, it) }
                flashPad(index, pad.name)
            }
            0xa0, 0xd0 -> if (p.pressure && value >= 16) {
                val index = if (kind == 0xd0) midi.lastDampable[channel] else p.pad(channel, key) ?: return@launch
                val pad = st.activePads.getOrNull(index)?.kitPad ?: return@launch
                val hit = pad
                if (pad.malletPatch != null || pad.voice == DrumVoice.CYMBAL || pad.voice == DrumVoice.OPEN_HAT)
                    previewPlayer.dampPad(hit, 8 + (127 - value) * 2)
            }
            0xb0 -> {
                if (key == 4 && p.pedal) {
                    midi.pedal[channel] = value
                    val ms = p.fadeMs(value) ?: return@launch
                    for (slot in st.activePads) if (slot.kitPad.voice == DrumVoice.OPEN_HAT) {
                        val hit = slot.kitPad
                        previewPlayer.dampPad(hit, ms)
                    }
                } else if (key == 64 && p.pedal && st.isMalletTab) {
                    previewPlayer.setMalletPedal(value >= 64)
                } else {
                    val knob = p.knobFor(bank, id)
                    applyMidiCcToSelectedPadKnob(key, value, targetPad = knob?.pad, spec = knob?.spec)
                }
            }
        }
    }
}

internal fun RandomPadGeneratorViewModel.comparePair(state: GeneratorUiState): Pair<KitPad, KitPad>? {
    val index = state.selectedPadIndex
    val current = state.activePads.getOrNull(index)?.kitPad ?: return null
    val bankIdx = if (state.isPadsTab) state.activeCollectorBankIndex else -1
    return padHistory.comparePair(state.activeTab, bankIdx, index, current)
}
