package com.dedanche.sp404companion.ui.viewmodel

import android.app.Application
import android.hardware.usb.UsbDevice
import android.net.Uri
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.usb.Sp404FxBus
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel.Companion.VALID_ENGINE_TABS
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.log2
import kotlin.math.roundToInt

/** Groove sequencer, hardware USB MIDI/inspector, `[PADS]` collector management, Pad Blender, and sample auto-chop extracted from [RandomPadGeneratorViewModel]. */
internal fun RandomPadGeneratorViewModel.resolveActiveGroovePatternImpl(st: GeneratorUiState = _state.value): GroovePattern {
    val base = AsciiGrooveSequencer.patternForPreset(st.groovePreset)?.let { preset ->
        val laidOut = AsciiGrooveSequencer.forEngineLayout(preset, st.activeTab)
        if (st.activeTab == VintageDrumSynth.TAB) {
            AsciiGrooveSequencer.remapForVintageMachine(laidOut, st.resolvedVintageDrumGenre)
        } else laidOut
    } ?: AsciiGrooveSequencer.patternForTab(
            activeTab = st.activeTab,
            drumGenre = st.resolvedDrumGenre,
            fmGenre = st.resolvedFmGenre,
            modalGenre = st.resolvedModalGenre,
            chipGenre = st.resolvedChipGenre,
            additiveGenre = st.resolvedAdditiveGenre,
            percGenre = st.resolvedPercGenre,
            membraneGenre = st.resolvedMembraneGenre,
            africanPercGenre = st.resolvedAfricanPercGenre,
            asianPercGenre = st.resolvedAsianPercGenre,
            sub808Genre = st.resolved808Genre,
            malletGenre = st.resolvedMalletGenre,
            malletNotes = if (st.activeTab == MalletBarSynth.TAB) st.activePads.map { slot ->
                slot.kitPad.malletPatch?.fundamentalHz?.takeIf { it.isFinite() && it > 0 }?.let { hz ->
                    (69.0 + 12.0 * log2(hz.toDouble() / 440.0)).roundToInt()
                }
            } else null,
            malletRootNote = st.rootNote,
            vintageDrumGenre = st.resolvedVintageDrumGenre
        )
    val steps = st.customGrooveSteps ?: base.steps
    val swing = st.grooveSwingOverride ?: base.swingPercent
    val name = if (st.customGrooveSteps != null) "CUSTOM" else base.name
    return GroovePattern(name = name, swingPercent = swing, steps = steps)
}

internal fun RandomPadGeneratorViewModel.cycleGroovePresetImpl() {
    val all = GroovePreset.entries
    _state.update { cur ->
        val next = all[(all.indexOf(cur.groovePreset) + 1) % all.size]
        cur.copy(
            groovePreset = next,
            customGrooveSteps = null,
            grooveSwingOverride = null,
            statusMessage = "GROOVE: ${next.label}"
        )
    }
    persistAsync()
}

internal fun RandomPadGeneratorViewModel.cycleGrooveSwingImpl() {
    val presets = listOf(50, 54, 58, 62, 66)
    _state.update { cur ->
        val curSwing = cur.grooveSwingOverride ?: resolveActiveGroovePattern(cur).swingPercent
        val next = presets.firstOrNull { it > curSwing } ?: presets.first()
        cur.copy(grooveSwingOverride = next, statusMessage = "GROOVE SWING: $next%")
    }
    persistAsync()
}

internal fun RandomPadGeneratorViewModel.toggleGrooveGridImpl() {
    _state.update { cur ->
        val nextShow = !cur.showGrooveGrid
        val seededSteps = cur.customGrooveSteps ?: resolveActiveGroovePattern(cur).steps
        cur.copy(showGrooveGrid = nextShow, customGrooveSteps = if (nextShow) seededSteps else cur.customGrooveSteps)
    }
}

internal fun RandomPadGeneratorViewModel.toggleGrooveGridStepImpl(stepIdx: Int, padIdx: Int) {
    if (stepIdx !in 0..15 || padIdx !in 0..15) return
    _state.update { cur ->
        val currentSteps = cur.customGrooveSteps ?: resolveActiveGroovePattern(cur).steps
        val updated = currentSteps.mapIndexed { s, list ->
            if (s != stepIdx) list
            else if (padIdx in list) list - padIdx
            else (list + padIdx).sorted()
        }
        cur.copy(customGrooveSteps = updated)
    }
    persistAsync()
}

internal fun RandomPadGeneratorViewModel.preparePatternMidiFilenameImpl(): String {
    val st = _state.value
    val pat = resolveActiveGroovePattern(st).name.replace(Regex("[^A-Za-z0-9]"), "")
    return "SP404_GROOVE_${pat}_${st.activeBpm}BPM.mid"
}

internal fun RandomPadGeneratorViewModel.writePatternMidiToUriImpl(uri: Uri?) {
    if (uri == null) return
    val st = _state.value
    viewModelScope.launch(Dispatchers.IO) {
        val pat = resolveActiveGroovePattern(st)
        val midiBytes = AsciiGrooveSequencer.exportPatternToMidi(pat, st.activeBpm, st.grooveSwingOverride, st.activePads.map { it.kitPad })
        val res = runCatchingCancellable {
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(midiBytes) }
                ?: throw IllegalStateException("Cannot open MIDI URI")
        }
        _state.update {
            it.copy(
                statusMessage = res.fold(
                    onSuccess = { "OK: EXPORTED MIDI PATTERN (${st.activeBpm} BPM)" },
                    onFailure = { err -> "ERR: ${err.message ?: "MIDI EXPORT FAIL"}" }
                )
            )
        }
    }
}

internal fun RandomPadGeneratorViewModel.togglePreviewAudioRoutingImpl() {
    val next = if (_state.value.previewAudioRouting == PreviewAudioRouting.PHONE_LOCAL) {
        PreviewAudioRouting.SYSTEM_USB
    } else {
        PreviewAudioRouting.PHONE_LOCAL
    }
    previewPlayer.routingMode = next
    _state.update { it.copy(previewAudioRouting = next, statusMessage = "AUDIO OUT: ${next.label}") }
}

// === KIT MORPH / CROSSOVER BLENDER & VAULT BACKUP/RESTORE ===

internal fun RandomPadGeneratorViewModel.toggleGroovePlayImpl() {
    if (_state.value.isGroovePlaying) {
        stopGroove()
    } else {
        startGroove()
    }
}

internal fun RandomPadGeneratorViewModel.stopGrooveImpl() {
    grooveJob?.cancel()
    grooveJob = null
    previewPlayer.stopGroove()
    midiTrigger.stopMidiClock()
    updateLiveGrooveStep(-1)
    _state.update { it.copy(isGroovePlaying = false, currentGrooveStep = -1) }
}

internal fun RandomPadGeneratorViewModel.nudgeGrooveBpmImpl() {
    val cur = _state.value.activeBpm
    val next = if (cur >= 175) 75 else cur + 5
    _state.update { it.copy(grooveBpmOverride = next, statusMessage = "GROOVE TEMPO: $next BPM") }
    persistAsync()
}

internal fun RandomPadGeneratorViewModel.startGroove() {
    grooveJob?.cancel()
    val stInit = _state.value
    if (stInit.midiClockSyncEnabled) {
        midiTrigger.startMidiClock(stInit.activeBpm)
    }
    _state.update { it.copy(isGroovePlaying = true, currentGrooveStep = -1) }
    grooveJob = viewModelScope.launch {
        val session = coroutineContext[Job]
        var revision = 0L
        var lastSentClockBpm = -1
        launch {
            var previousPads: List<PadSlotUi>? = null
            var previousPattern: GroovePattern? = null
            var previousBpm = -1
            var previousColor: MasterColorMode? = null
            state.collect { st ->
                if (!st.isGroovePlaying) return@collect
                if (!isPadGridTab(st.activeTab)) {
                    stopGroove()
                    return@collect
                }
                val pattern = resolveActiveGroovePattern(st)
                if (st.activePads !== previousPads || pattern != previousPattern || st.activeBpm != previousBpm || st.masterColorMode != previousColor) {
                    val installRevision = ++revision
                    previewPlayer.updateGroove(
                        st.activePads.map { it.kitPad }, pattern, st.activeBpm,
                        allowLive = st.masterColorMode == MasterColorMode.CLEAN,
                        onTimedHit = { event ->
                            val current = _state.value
                            if (current.isGroovePlaying && current.activeTab == st.activeTab) {
                                if (current.midiClockSyncEnabled && event.bpm != lastSentClockBpm) {
                                    midiTrigger.updateMidiClockBpm(event.bpm)
                                    lastSentClockBpm = event.bpm
                                }
                                current.midiLiveTarget.bankIndex?.let { bank ->
                                    for (pad in 0..15) if (event.mask and (1 shl pad) != 0) {
                                        midiTrigger.triggerPad(pad, bank, event.velocityAt(pad), event.presentationNs)
                                    }
                                }
                            }
                        }
                    ) { message ->
                        viewModelScope.launch {
                            if (grooveJob === session && revision == installRevision) {
                                stopGroove()
                                _state.update { it.copy(statusMessage = "ERR: $message") }
                            }
                        }
                    }
                    previousPads = st.activePads
                    previousPattern = pattern
                    previousBpm = st.activeBpm
                    previousColor = st.masterColorMode
                }
            }
        }
        launch {
            previewPlayer.grooveEvent.collect { event ->
                val st = _state.value
                if (!st.isGroovePlaying) return@collect
                val step = event.step
                val mask = event.mask
                val pads = (0 until 16).filter { mask and (1 shl it) != 0 }
                pads.forEach { pad -> flashPad(pad, fromSequencer = true) }
                updateLiveGrooveStep(step)
            }
        }
    }
}

internal fun RandomPadGeneratorViewModel.refreshUsbStatusImpl() {
    powerMonitor.checkConnectedDevices()
    val connected = exporter.findSp404Device() != null
    _state.update { it.copy(usbConnected = connected) }
    if (connected && (_state.value.midiLiveTarget != UsbMidiLiveTarget.OFF || _state.value.midiClockSyncEnabled)) {
        midiTrigger.ensureConnected()
    } else if (!connected) {
        midiTrigger.disconnect()
    }
}

internal fun RandomPadGeneratorViewModel.cycleLiveMacroFilterImpl() {
    val list = LiveMacroFilterPreset.entries
    val cur = _state.value.liveMacroFilter
    val next = list[(list.indexOf(cur) + 1) % list.size]
    previewPlayer.setMacroFilter(next.mode, next.cutoffHz, next.resonanceQ)
    _state.update { it.copy(liveMacroFilter = next, statusMessage = "NATIVE FILTER: ${next.label}") }
}

internal fun RandomPadGeneratorViewModel.toggleMidiClockSyncImpl() {
    val next = !_state.value.midiClockSyncEnabled
    if (next) {
        midiTrigger.ensureConnected()
        if (_state.value.isGroovePlaying) {
            midiTrigger.startMidiClock(_state.value.activeBpm)
        }
    } else {
        midiTrigger.stopMidiClock()
    }
    _state.update {
        it.copy(
            midiClockSyncEnabled = next,
            statusMessage = if (next) "USB MIDI CLOCK SYNC: ON (${it.activeBpm} BPM)" else "USB MIDI CLOCK SYNC: OFF"
        )
    }
}

internal fun RandomPadGeneratorViewModel.toggleHardwareBusFxImpl(bus: Sp404FxBus) {
    if (!_state.value.usbConnected) {
        _state.update { it.copy(statusMessage = "SP-404MKII NOT CONNECTED") }
        return
    }
    midiTrigger.ensureConnected()
    val next = when (bus) {
        Sp404FxBus.BUS_1 -> !_state.value.hardwareBus1FxOn
        Sp404FxBus.BUS_2 -> !_state.value.hardwareBus2FxOn
        else -> true
    }
    midiTrigger.setBusFxEnabled(bus, next)
    _state.update { st ->
        when (bus) {
            Sp404FxBus.BUS_1 -> st.copy(hardwareBus1FxOn = next, statusMessage = "404 ${bus.shortLabel} FX: ${if (next) "ON" else "BYPASS"}")
            Sp404FxBus.BUS_2 -> st.copy(hardwareBus2FxOn = next, statusMessage = "404 ${bus.shortLabel} FX: ${if (next) "ON" else "BYPASS"}")
            else -> st.copy(statusMessage = "404 ${bus.shortLabel} FX TOGGLED")
        }
    }
}

internal fun RandomPadGeneratorViewModel.sendHardwareBusFxParamImpl(bus: Sp404FxBus, paramIdx: Int, value: Int) {
    if (!_state.value.usbConnected) {
        _state.update { it.copy(statusMessage = "SP-404MKII NOT CONNECTED") }
        return
    }
    midiTrigger.ensureConnected()
    midiTrigger.setBusFxParam(bus, paramIdx, value)
    _state.update { it.copy(statusMessage = "404 ${bus.shortLabel} CTRL $paramIdx = ${value.coerceIn(0, 127)}") }
}

internal fun RandomPadGeneratorViewModel.setHardwareBankVolumeImpl(bankIdx: Int, level: Int) {
    if (!_state.value.usbConnected) {
        _state.update { it.copy(statusMessage = "SP-404MKII NOT CONNECTED") }
        return
    }
    midiTrigger.ensureConnected()
    val clamped = level.coerceIn(0, 127)
    midiTrigger.setBankVolume(bankIdx, clamped)
    _state.update { it.copy(hardwareBankVolume = clamped, statusMessage = "404 BANK ${'A' + bankIdx} VOL = $clamped") }
}

internal fun RandomPadGeneratorViewModel.triggerChromaticNoteImpl(note: Int, velocity: Int = 120) {
    midiTrigger.ensureConnected()
    midiTrigger.triggerChromatic(note, velocity)
}

internal fun RandomPadGeneratorViewModel.selectHardwareInspectBankImpl(bankChar: Char) {
    if (bankChar in 'A'..'J') {
        _state.update {
            if (it.hardwareInspectBank == bankChar) it
            else it.copy(hardwareInspectBank = bankChar, hardwareInspectResults = emptyList())
        }
    }
}

internal fun RandomPadGeneratorViewModel.scanHardwareBankImpl(bankChar: Char, authorizedDevice: UsbDevice? = null, onNeedUsbPermission: (UsbDevice) -> Unit) {
    val device = authorizedDevice ?: exporter.findSp404Device()
    if (device == null) {
        _state.update { it.copy(usbConnected = false, statusMessage = "ERR: SP-404MKII NOT FOUND ON USB") }
        return
    }
    if (!exporter.hasPermission(device)) {
        onNeedUsbPermission(device)
        return
    }
    var started = false
    var proj = 1
    _state.update { st ->
        started = false
        if (st.isExporting) {
            st
        } else {
            started = true
            proj = st.targetProject
            st.copy(isExporting = true, hardwareInspectBank = bankChar, statusMessage = "SCANNING 404 PRJ $proj BANK $bankChar...")
        }
    }
    if (!started) return
    viewModelScope.launch {
        val res = exporter.inspectHardwareBank(device, proj, bankChar)
        _state.update { st ->
            res.fold(
                onSuccess = { list ->
                    val populated = list.count { !it.isEmpty }
                    st.copy(
                        isExporting = false,
                        hardwareInspectBank = bankChar,
                        hardwareInspectResults = list,
                        statusMessage = "404 BANK $bankChar: $populated/16 PADS POPULATED"
                    )
                },
                onFailure = { err ->
                    st.copy(isExporting = false, statusMessage = "ERR SCAN: ${err.message ?: "USB FAIL"}")
                }
            )
        }
    }
}

internal fun RandomPadGeneratorViewModel.pullSp404SmpBankFromTreeUriImpl(treeUri: Uri?, bankChar: Char = _state.value.hardwareInspectBank) {
    if (treeUri == null) {
        _state.update { it.copy(statusMessage = "SP-404 SD PULL CANCELLED") }
        return
    }
    if (smpPullJob?.isActive == true) return
    if (collectorReloadJob?.isActive == true) {
        _state.update { it.copy(statusMessage = "WAIT FOR [PADS] TO LOAD BEFORE SD PULL") }
        return
    }
    smpPullJob = viewModelScope.launch(Dispatchers.IO) {
        startupRestoreJob?.join()
        deferredRestoreJob?.join()
        _state.update { it.copy(statusMessage = "READING BANK $bankChar .SMP FILES...") }
        val res = runCatchingCancellable {
            exporter.pullProjectSmpBankFromTreeUri(treeUri, bankChar, collectorPcmAvailable(_state.value).toInt())
        }
        val bank = res.getOrNull()
        val nonEmpty = bank?.pads?.count { it.pcm.isNotEmpty() } ?: 0
        val rejected = bank?.rejectedPadNumbers.orEmpty()
        val warning = rejected.joinToString(", ") { "$bankChar$it" }
        if (bank == null || nonEmpty == 0) {
            val error = res.exceptionOrNull()
            val status = when {
                error != null -> "ERR: ${error.message ?: "SD PULL FAILED"}"
                rejected.isNotEmpty() -> "ERR: UNREADABLE SMP PADS $warning"
                else -> "NO BANK${(bankChar - 'A') + 1}-XX.SMP FOUND IN FOLDER"
            }
            _state.update { it.copy(statusMessage = status) }
            return@launch
        }
        val slots = bank.pads.mapIndexed { idx, pad -> PadSlotUi(idx, pad, isLocked = false) }
        val skipped = if (rejected.isEmpty()) "" else " | UNREADABLE SMP PADS $warning"
        placeSlotsIntoCollectorBank(slots, "PULLED $nonEmpty/16 FROM 404 BANK $bankChar -> [PADS]$skipped")
    }
}

internal fun RandomPadGeneratorViewModel.notifyUsbPermissionDeniedImpl(reason: String = "PERMISSION DENIED") {
    _state.update { it.copy(statusMessage = "ERR: USB $reason") }
}

internal fun RandomPadGeneratorViewModel.dismissPowerWarningImpl() {
    powerMonitor.dismissWarning()
}

internal fun RandomPadGeneratorViewModel.dropPadToCollectorImpl(sourcePadIndex: Int) {
    val initial = _state.value
    if (initial.isExporting) return
    val initialTab = initial.activeTab
    if (initialTab !in VALID_ENGINE_TABS) return
    val initialSrc = initial.activePads.getOrNull(sourcePadIndex) ?: return
    if (initialSrc.isEmptyCollectorSlot()) return
    val preCopiedAudio = initialSrc.kitPad.deepCopyAudio(padIndex = 0)
    var committedTab: Int? = null
    var committedUnlockedPads: List<PadSlotUi>? = null

    _state.update { current ->
        committedTab = null
        committedUnlockedPads = null
        if (current.isExporting) return@update current
        val currentTab = current.activeTab
        if (currentTab != initialTab) return@update current
        val src = current.activePads.getOrNull(sourcePadIndex) ?: return@update current
        if (src !== initialSrc) return@update current
        collectorGrowthError()?.let { return@update current.copy(statusMessage = it) }
        if (LocalKitStorage.collectorPadPcmBytes(src.kitPad) > collectorPcmAvailable(current)) {
            return@update current.copy(statusMessage = "ERR: [PADS] AUDIO LIMIT (48 MIB). EXPORT OR FREE A BANK.")
        }

        val banks = current.collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }.toMutableList()
        val curBankIdx = current.activeCollectorBankIndex.coerceIn(0, banks.lastIndex)

        // Prefer the active bank if it still has an empty slot, otherwise find the first bank with space or append a new bank.
        var targetBankIdx = if (banks[curBankIdx].any { it.isFreeCollectorSlot() }) {
            curBankIdx
        } else {
            banks.indexOfFirst { bank -> bank.any { it.isFreeCollectorSlot() } }
        }
        if (targetBankIdx < 0) {
            banks.add(emptyCollectorBank())
            targetBankIdx = banks.lastIndex
        }

        val targetBank = banks[targetBankIdx].toMutableList()
        val targetPadIdx = targetBank.indexOfFirst { it.isFreeCollectorSlot() }
        if (targetPadIdx < 0) return@update current

        val copiedPad = preCopiedAudio.copy(padIndex = targetPadIdx)
        targetBank[targetPadIdx] = PadSlotUi(
            index = targetPadIdx,
            kitPad = copiedPad,
            isLocked = false
        )
        banks[targetBankIdx] = targetBank

        val filledCount = targetBank.count { !it.isEmptyCollectorSlot() }
        var createdNewBank = false
        if (filledCount == 16 && banks.none { bank -> bank.any { it.isFreeCollectorSlot() } }) {
            banks.add(emptyCollectorBank())
            createdNewBank = true
        }

        val (unlockedState, unlockedPads) = withUnlockedSourcePadPure(current, currentTab, sourcePadIndex)
        committedTab = currentTab
        committedUnlockedPads = unlockedPads
        val srcName = src.kitPad.name.uppercase().take(12)
        val bankNote = if (createdNewBank) " | +B${banks.size} READY" else ""
        unlockedState.copy(
            collectorBanks = banks,
            activeCollectorBankIndex = targetBankIdx,
            lastDroppedCollectorSlots = current.lastDroppedCollectorSlots + (targetBankIdx to targetPadIdx),
            statusMessage = "ADD $srcName -> [PADS] B${targetBankIdx + 1} #%02d (%02d/16$bankNote) [SRC UNLOCKED]".format(
                Locale.ROOT,
                targetPadIdx + 1,
                filledCount
            )
        )
    }
    if (committedTab != null && committedUnlockedPads != null) {
        updateHistoryForTab(committedTab!!, committedUnlockedPads!!)
    }
    persistAsync()
}

internal fun RandomPadGeneratorViewModel.withUnlockedSourcePadPure(current: GeneratorUiState, tab: Int, padIndex: Int): Pair<GeneratorUiState, List<PadSlotUi>> {
    fun List<PadSlotUi>.unlockPad(): List<PadSlotUi> =
        map { if (it.index == padIndex && it.isLocked) it.copy(isLocked = false) else it }

    return when (tab) {
        1 -> current.sub808Pads.unlockPad().let { current.copy(sub808Pads = it) to it }
        2 -> current.fmPads.unlockPad().let { current.copy(fmPads = it) to it }
        3 -> current.modalPads.unlockPad().let { current.copy(modalPads = it) to it }
        4 -> current.chipPads.unlockPad().let { current.copy(chipPads = it) to it }
        5 -> current.additivePads.unlockPad().let { current.copy(additivePads = it) to it }
        7 -> current.percPads.unlockPad().let { current.copy(percPads = it) to it }
        21 -> current.sfx2Pads.unlockPad().let { current.copy(sfx2Pads = it) to it }
        CuicaBank.TAB -> current.cuicaPads.unlockPad().let { current.copy(cuicaPads = it) to it }
        ClavesGuiroBank.TAB -> current.clavesGuiroPads.unlockPad().let { current.copy(clavesGuiroPads = it) to it }
        DrumHitBank.BASS_DRUM.tab -> current.bassDrumPads.unlockPad().let { current.copy(bassDrumPads = it) to it }
        DrumHitBank.SNARE_DRUM.tab -> current.snareDrumPads.unlockPad().let { current.copy(snareDrumPads = it) to it }
        DrumHitBank.COWBELL.tab -> current.cowbellAgogoPads.unlockPad().let { current.copy(cowbellAgogoPads = it) to it }
        DrumHitBank.HI_HAT.tab -> current.hiHatPads.unlockPad().let { current.copy(hiHatPads = it) to it }
        DrumHitBank.HANDCLAP.tab -> current.handclapPads.unlockPad().let { current.copy(handclapPads = it) to it }
        12 -> current.membranePads.unlockPad().let { current.copy(membranePads = it) to it }
        17 -> current.africanPercPads.unlockPad().let { current.copy(africanPercPads = it) to it }
        18 -> current.asianPercPads.unlockPad().let { current.copy(asianPercPads = it) to it }
        MalletBarSynth.TAB -> current.malletPads.unlockPad().let { current.copy(malletPads = it) to it }
        VintageDrumSynth.TAB -> current.vintageDrumPads.unlockPad().let { current.copy(vintageDrumPads = it) to it }
        else -> current.drumPads.unlockPad().let { current.copy(drumPads = it) to it }
    }
}

internal fun RandomPadGeneratorViewModel.selectCollectorBankImpl(bankIndex: Int) {
    _state.update { current ->
        val banks = current.collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }
        val clamped = bankIndex.coerceIn(0, banks.lastIndex)
        val filled = banks[clamped].count { !it.isEmptyCollectorSlot() }
        current.copy(
            collectorBanks = banks,
            activeCollectorBankIndex = clamped,
            statusMessage = when {
                banks[clamped].any { it.collectorMemoryDeferred } -> "PADS ON DISK. FREE UP [PADS] SPACE TO LOAD THEM."
                banks[clamped].any { it.collectorRecovery != null } -> "ERR: [PADS] BANK ${clamped + 1} HAS UNREADABLE AUDIO. FILES RETAINED."
                else -> "[PADS] BANK ${clamped + 1}/${banks.size} ($filled/16 PADS)"
            }
        )
    }
    persistAsync()
    val selected = _state.value
    val deferred = selected.currentCollectorBank.filter { it.collectorMemoryDeferred }.map { it.index }.toSet()
    if (deferred.isNotEmpty()) {
        reloadCollectorBanks(mapOf(selected.activeCollectorBankIndex to deferred), forPattern = false)
    }
}

internal fun RandomPadGeneratorViewModel.reloadCollectorBanks(
    padsByBank: Map<Int, Set<Int>>, forPattern: Boolean
) {
    val originalBanks = _state.value.collectorBanks
    val requested = padsByBank.mapValues { (index, pads) ->
        originalBanks.getOrNull(index).orEmpty().filter { it.collectorMemoryDeferred && it.index in pads }
            .map { it.index }.toSet()
    }.filterValues { it.isNotEmpty() }
    if (requested.isEmpty()) return
    if (collectorReloadJob?.isActive == true || smpPullJob?.isActive == true) {
        if (!forPattern && smpPullJob?.isActive != true) {
            collectorReloadJob?.cancel()
        } else {
            if (forPattern) _state.update { it.copy(statusMessage = "WAIT FOR [PADS] LOAD TO FINISH") }
            return
        }
    }

    val total = requested.values.sumOf { it.size }
    if (forPattern) _state.update { it.copy(statusMessage = "LOADING $total PATTERN SOUNDS") }
    collectorReloadJob = viewModelScope.launch {
        val loadedByBank = mutableMapOf<Int, Set<Int>>()
        var changed = false
        var skipped = false
        var onDisk = false
        var unreadable = false
        for ((index, pads) in requested) {
            val current = _state.value
            val bank = originalBanks[index]
            if (current.collectorBanks.getOrNull(index) !== bank) {
                skipped = true
                continue
            }
            val restored = withContext(Dispatchers.IO) {
                storage.reloadDeferredCollectorPads(index, bank.toStoredPadSlots(), collectorPcmAvailable(current), pads)
            }.toPadSlotsUi()
            _state.update { live ->
                if (live.collectorBanks.getOrNull(index) !== bank || restored == bank ||
                    (!forPattern && live.activeCollectorBankIndex != index)) return@update live
                val banks = live.collectorBanks.toMutableList().apply { set(index, restored) }
                live.withCollectorAudio(banks, live.statusMessage)
            }
            val live = _state.value
            if (!forPattern && live.activeCollectorBankIndex != index) break
            val applied = live.collectorBanks.getOrNull(index)
            if (applied == null || (applied !== bank && applied !== restored)) {
                skipped = true
                continue
            }
            changed = changed || applied === restored
            val loaded = pads.filter { !applied[it].isEmptyCollectorSlot() }.toSet()
            if (loaded.isNotEmpty()) loadedByBank[index] = loaded
            val inspected = if (forPattern) pads.map { applied[it] } else applied
            onDisk = onDisk || inspected.any { it.collectorMemoryDeferred }
            unreadable = unreadable || inspected.any { !it.collectorMemoryDeferred && it.collectorRecovery != null }
        }

        if (forPattern) {
            val loaded = loadedByBank.values.sumOf { it.size }
            val message = listOfNotNull(
                "$loaded/$total PATTERN SOUNDS LOADED",
                "ON DISK · FREE UP [PADS] SPACE".takeIf { onDisk },
                "UNREADABLE AUDIO".takeIf { unreadable },
                "[PADS] CHANGED · TAP LOAD AGAIN".takeIf { skipped }
            ).joinToString(" · ")
            _state.update { it.copy(statusMessage = message) }
            if (loadedByBank.isNotEmpty()) sequencer.refreshCollectorPads(loadedByBank)
        } else {
            val index = requested.keys.single()
            _state.update { live ->
                if (live.activeCollectorBankIndex != index || skipped) return@update live
                val message = when {
                    onDisk -> "PADS ON DISK. FREE UP [PADS] SPACE TO LOAD THEM."
                    unreadable -> "ERR: [PADS] BANK ${index + 1} HAS UNREADABLE AUDIO. FILES RETAINED."
                    else -> "[PADS] BANK ${index + 1} LOADED"
                }
                live.copy(statusMessage = message)
            }
        }
        if (changed) persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.cycleCollectorBankImpl() {
    val current = _state.value
    val count = current.collectorBanks.size.coerceAtLeast(1)
    val next = (current.activeCollectorBankIndex + 1) % count
    selectCollectorBank(next)
}

internal fun RandomPadGeneratorViewModel.clearCollectorBankImpl(bankIndex: Int = _state.value.activeCollectorBankIndex) {
    cleanCollectorBanks(setOf(bankIndex), statusOverride = "CLEANED [PADS] BANK ${bankIndex + 1}")
}

/**
 * Resets the specified exported/cleared [PADS] banks back to empty slots and removes
 * redundant trailing empty banks while keeping at least one 16-pad bank.
 */
internal fun RandomPadGeneratorViewModel.cleanCollectorBanks(
    bankIndices: Set<Int>,
    statusOverride: String? = null,
    exported: List<Pair<Int, List<KitPad>>>? = null
) {
    if (bankIndices.isEmpty()) return
    tweakJob?.cancel()
    var clearedBanks: Set<Int> = emptySet()
    _state.update { current ->
        clearedBanks = emptySet()
        val eligible = if (exported == null) bankIndices else exported.mapNotNull { (index, pads) ->
            val bank = current.collectorBanks.getOrNull(index)
            index.takeIf { bank != null && bank.none { it.collectorRecovery != null } && bank.map { it.kitPad } == pads }
        }.toSet()
        if (eligible.isEmpty()) {
            return@update if (statusOverride == null) current else current.copy(statusMessage = statusOverride)
        }
        val updatedBanks = current.collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }.mapIndexed { idx, bank ->
            if (idx in eligible) emptyCollectorBank() else bank
        }.toMutableList()

        while (updatedBanks.size > 1 && updatedBanks.last().all { it.isFreeCollectorSlot() }) {
            updatedBanks.removeAt(updatedBanks.lastIndex)
        }

        // Preserve queued BatchBankEntry snapshots (deep-copied PCM) while clearing stale bank index refs.
        val nextQueue = current.batchQueue.mapValues { (_, entry) ->
            val srcIdx = entry.sourceCollectorBankIndex
            if (srcIdx != null && (srcIdx in eligible || srcIdx > updatedBanks.lastIndex)) {
                entry.copy(sourceCollectorBankIndex = null)
            } else {
                entry
            }
        }.toSortedMap()

        val nextActive = current.activeCollectorBankIndex.coerceIn(0, updatedBanks.lastIndex)
        clearedBanks = eligible
        val nextDropped = current.lastDroppedCollectorSlots.filterKeys { it !in eligible && it <= updatedBanks.lastIndex }
        current.copy(
            collectorBanks = updatedBanks,
            activeCollectorBankIndex = nextActive,
            lastDroppedCollectorSlots = nextDropped,
            batchQueue = nextQueue,
            statusMessage = statusOverride ?: current.statusMessage
        )
    }
    clearedBanks.forEach { bankIdx -> clearPadUndoForTab(20, bankIdx) }
    persistAsync()
}

internal fun RandomPadGeneratorViewModel.batchCollectorSnapshots(entries: Collection<BatchBankEntry>): List<Pair<Int, List<KitPad>>> =
    entries.mapNotNull { entry -> entry.sourceCollectorBankIndex?.let { it to entry.pads } }

internal fun RandomPadGeneratorViewModel.cleanExportedCollectorBanks(
    exported: List<Pair<Int, List<KitPad>>>,
    status: String? = null
) {
    cleanCollectorBanks(exported.map { it.first }.toSet(), status, exported)
}

internal fun RandomPadGeneratorViewModel.previewBlendedPadImpl(transientPad: KitPad, bodyPad: KitPad, config: PadBlendConfig) {
    launchRender launch@{
        val blended = PadBlender.blendPads(transientPad, bodyPad, config, padIndex = 0)
        if (blended.pcm.isNotEmpty()) {
            previewPlayer.playPad(blended, token = 999, allowLive = false)
        }
    }
}

internal fun RandomPadGeneratorViewModel.commitBlendedPadImpl(
    transientPad: KitPad,
    bodyPad: KitPad,
    targetSlotIndex: Int,
    config: PadBlendConfig,
    customName: String = ""
) {
    val slotIdx = targetSlotIndex.coerceIn(0, 15)
    val snapshot = _state.value
    if (snapshot.isExporting) return
    val bankIdx = snapshot.activeCollectorBankIndex
    val target = snapshot.collectorBanks.getOrNull(bankIdx)?.getOrNull(slotIdx) ?: return
    blendJob?.cancel()
    blendJob = launchRender launch@{
        val blended = PadBlender.blendPads(
            transientSource = transientPad,
            bodySource = bodyPad,
            config = config,
            padIndex = slotIdx,
            name = customName.trim().ifEmpty { null }
        )
        var committed = false
        _state.update { current ->
            committed = false
            if (current.isExporting) return@update current
            val banks = current.collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }.toMutableList()
            if (banks.getOrNull(bankIdx)?.getOrNull(slotIdx) !== target) {
                return@update current.copy(statusMessage = "ERR: BLEND TARGET CHANGED")
            }
            collectorGrowthError()?.let { return@update current.copy(statusMessage = it) }
            val growth = LocalKitStorage.collectorPadPcmBytes(blended) -
                LocalKitStorage.collectorPadPcmBytes(target.kitPad)
            if (growth > collectorPcmAvailable(current)) {
                return@update current.copy(statusMessage = "ERR: [PADS] AUDIO LIMIT (48 MIB). EXPORT OR FREE A BANK.")
            }
            committed = true
            val updatedBank = banks[bankIdx].mapIndexed { idx, s ->
                if (idx == slotIdx) PadSlotUi(idx, blended.copy(padIndex = idx), isLocked = false) else s
            }
            banks[bankIdx] = updatedBank
            current.copy(
                collectorBanks = banks,
                selectedPadIndex = slotIdx,
                statusMessage = "BLENDED [${blended.name.uppercase()}] -> B${bankIdx + 1} PAD ${slotIdx + 1}"
            )
        }
        if (committed) {
            clearPadUndoForTab(20, bankIdx, slotIdx)
            previewPlayer.playPad(blended, token = slotIdx, allowLive = false)
            persistAsync()
        }
    }
}

internal fun RandomPadGeneratorViewModel.importAudioSampleUriImpl(uri: Uri?, displayName: String = "SAMPLE") {
    sampleChopJob?.cancel()
    if (uri == null) {
        sampleImportJob?.cancel()
        _state.update { it.copy(statusMessage = "SAMPLE IMPORT CANCELLED") }
        return
    }
    sampleImportJob?.cancel()
    sampleImportJob = viewModelScope.launch(Dispatchers.IO) {
        _state.update { it.copy(statusMessage = "DECODING $displayName...") }
        val result = AudioDecoder.decode(getApplication(), uri)
        val decoded = result.getOrNull()
        val importContext = coroutineContext
        val bpmEst = decoded?.let {
            runCatchingCancellable {
                AudioDecoder.estimateBpm(it.pcmData, it.channels, it.sampleRate, importContext::ensureActive)
            }.getOrNull()
        }
        withContext(Dispatchers.Main.immediate) {
            ensureActive()
            if (decoded == null) {
                _state.update {
                    it.copy(statusMessage = "ERR IMPORT: ${result.exceptionOrNull()?.message ?: "DECODE FAILED"}")
                }
            } else {
                _state.update {
                    it.copy(
                        showSampleChopModal = true,
                        importedSampleName = displayName,
                        importedSampleAudio = decoded,
                        importedEstimatedBpm = bpmEst,
                        isChoppingSample = false,
                        sampleChopError = null,
                        statusMessage = "LOADED ${displayName.uppercase()} (${decoded.durationMs}ms${bpmEst?.let { b -> " ~${b.roundToInt()}BPM" } ?: ""})"
                    )
                }
            }
        }
    }
}

internal fun RandomPadGeneratorViewModel.commitChoppedSampleToCollectorImpl(
    mode: ChopMode,
    sensitivity: Float,
    pitchSemitones: Float,
    colorMode: MasterColorMode,
    chokeGroup: Int,
    applyEstimatedBpm: Boolean
) {
    val request = _state.value
    if (sampleChopJob?.isActive == true || request.isExporting) return
    val decoded = request.importedSampleAudio ?: return
    val name = request.importedSampleName.ifBlank { "SMP" }
    val estBpm = request.importedEstimatedBpm
    _state.update {
        it.copy(
            isChoppingSample = true,
            sampleChopError = null,
            statusMessage = "CHOPPING ${name.uppercase()}..."
        )
    }
    sampleChopJob = launchRender launch@{
        val chopContext = coroutineContext
        try {
            val pads = sampleChopLock.withLock {
                ensureActive()
                SampleSlicer.sliceIntoPads(
                    decoded = decoded,
                    baseName = name,
                    mode = mode,
                    sensitivity = sensitivity,
                    pitchSemitones = pitchSemitones,
                    colorMode = colorMode,
                    chokeGroup = chokeGroup,
                    checkCancelled = chopContext::ensureActive
                )
            }
            withContext(Dispatchers.Main.immediate) {
                ensureActive()
                if (_state.value.importedSampleAudio !== decoded) return@withContext
                if (pads.isEmpty()) {
                    _state.update {
                        it.copy(
                            isChoppingSample = false,
                            sampleChopError = "ERR: NO AUDIO SLICES PRODUCED",
                            statusMessage = "ERR: NO AUDIO SLICES PRODUCED"
                        )
                    }
                    return@withContext
                }
                val slots = (0 until 16).map { idx ->
                    val p = pads.getOrNull(idx) ?: KitPad(idx, "---", ShortArray(0))
                    PadSlotUi(idx, p.copy(padIndex = idx), isLocked = false)
                }
                if (!placeSlotsIntoCollectorBank(slots, "CHOPPED ${pads.size} PADS (${mode.label}) -> [SP404MK2]")) {
                    val errMsg = _state.value.statusMessage
                    _state.update { it.copy(isChoppingSample = false, sampleChopError = errMsg) }
                    return@withContext
                }
                _state.update {
                    it.copy(
                        showSampleChopModal = false,
                        importedSampleAudio = null,
                        isChoppingSample = false,
                        sampleChopError = null,
                        grooveBpmOverride = if (applyEstimatedBpm && estBpm != null) GrooveTempo.clamp(estBpm.roundToInt()) else it.grooveBpmOverride
                    )
                }
                previewPlayer.releaseAll()
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            withContext(Dispatchers.Main.immediate) {
                val msg = "ERR CHOP: ${t.message ?: "FAILED"}"
                _state.update { it.copy(isChoppingSample = false, sampleChopError = msg, statusMessage = msg) }
            }
        }
    }
}

internal fun RandomPadGeneratorViewModel.auditionImportedSample(pitchSemitones: Float = 0f) {
    val decoded = _state.value.importedSampleAudio ?: return
    if (decoded.pcmData.isEmpty()) return
    val ch = decoded.channels.coerceIn(1, 2)
    val baseSr = decoded.sampleRate.coerceIn(8000, 96000)
    val effectiveSr = if (kotlin.math.abs(pitchSemitones) >= 0.01f) {
        (baseSr * Math.pow(2.0, pitchSemitones.coerceIn(-12f, 12f) / 12.0)).roundToInt().coerceIn(8000, 96000)
    } else baseSr
    previewPlayer.playPcm(
        pcm = decoded.pcmData,
        sampleRate = effectiveSr,
        channels = ch,
        muteGroup = 30,
        gain = 1f
    )
}

internal fun RandomPadGeneratorViewModel.stopImportedSampleAudition() {
    previewPlayer.releaseAll()
}

internal fun RandomPadGeneratorViewModel.dismissSampleChopModalImpl() {
    sampleImportJob?.cancel()
    sampleChopJob?.cancel()
    previewPlayer.releaseAll()
    _state.update {
        it.copy(
            showSampleChopModal = false,
            importedSampleAudio = null,
            isChoppingSample = false,
            sampleChopError = null
        )
    }
}

