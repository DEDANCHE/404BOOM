package com.dedanche.sp404companion.ui.screens

import android.os.SystemClock
import android.text.format.Formatter
import android.view.ViewConfiguration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.SeqAudioRender
import com.dedanche.sp404companion.core.seq.SEQ_BANKS
import com.dedanche.sp404companion.core.seq.SEQ_CHAIN_LIMIT
import com.dedanche.sp404companion.core.seq.SEQ_MAX_EVENTS
import com.dedanche.sp404companion.core.seq.SEQ_PADS
import com.dedanche.sp404companion.core.seq.SEQ_PLAYBACK_LENGTHS
import com.dedanche.sp404companion.core.seq.SEQ_TICKS_PER_BEAT
import com.dedanche.sp404companion.core.seq.SEQ_STEP
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqChainRepeat
import com.dedanche.sp404companion.core.seq.SeqPatternChain
import com.dedanche.sp404companion.core.seq.SeqEvent
import com.dedanche.sp404companion.core.seq.SeqMidi
import com.dedanche.sp404companion.core.seq.SeqMix
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqProject
import com.dedanche.sp404companion.core.seq.SeqQuantize
import com.dedanche.sp404companion.core.seq.SeqSubstep
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.SequencerSession
import com.dedanche.sp404companion.ui.viewmodel.isEmptyCollectorSlot
import com.dedanche.sp404companion.ui.viewmodel.isFreeCollectorSlot
import kotlin.math.roundToInt

private enum class PatternMode(val label: String) {
    SELECT("PATTERN SELECT"),
    TAP_TEMPO("TAP TEMPO"),
    CHAIN("PATTERN CHAIN"),
    DESTINATION("REC · CHOOSE SLOT"),
    SETUP("RECORD SETTING"),
    LIVE("REAL-TIME"),
    LIVE_SETUP("RECORD SETTING"),
    STEP_SETUP("RECORD SETTING"),
    STEPS("TR-REC"),
    SOUND("SUB PAD · CHOOSE SOUND"),
    MICROSCOPE("MICROSCOPE"),
    EDIT_CHOOSE("PATTERN EDIT · CHOOSE PATTERN"),
    EDIT("PATTERN EDIT"),
    EDIT_DELETE("DEL · MEASURES"),
    QUANTIZE("QUANTIZE"),
    COPY_FROM("COPY · CHOOSE SOURCE"),
    COPY_TO("COPY · CHOOSE DESTINATION"),
    COPY_CONFIRM("COPY"),
    COPY_EXTRACT("EXTRACT"),
    EXCHANGE("EXCHANGE"),
    COPY_BANK_SOURCE("COPY BANK"),
    COPY_BANK_DESTINATION("COPY BANK"),
    DELETE_BANK("DELETE BANK"),
    PROTECT("BANK PROTECT"),
    DELETE("DEL · CHOOSE PATTERN"),
    DELETE_CONFIRM("DEL")
}

private enum class TrKey { SUB_PAD, PATTERN_EDIT, DEL }

private enum class TapQuantize(val label: String, val ticks: Int) {
    OFF("OFF", 0),
    GRID_32T("1/32T", SEQ_TICKS_PER_BEAT / 12),
    GRID_32("1/32", SEQ_TICKS_PER_BEAT / 8),
    GRID_16T("1/16T", SEQ_TICKS_PER_BEAT / 6),
    GRID_16("1/16", SEQ_STEP),
    GRID_8T("1/8T", SEQ_TICKS_PER_BEAT / 3),
    GRID_8("1/8", SEQ_TICKS_PER_BEAT / 2),
    GRID_4T("1/4T", SEQ_TICKS_PER_BEAT * 2 / 3),
    GRID_4("1/4", SEQ_TICKS_PER_BEAT)
}

private enum class StepScale(val label: String, val intervals: IntArray) {
    MAJOR("MAJOR", MusicalScale.MAJOR.intervals),
    MINOR("MINOR", MusicalScale.NATURAL_MINOR.intervals),
    DORIAN("DORIAN", MusicalScale.DORIAN.intervals),
    PHRYGIAN("PHRYGIAN", MusicalScale.PHRYGIAN.intervals),
    MAJOR_PENTATONIC("MAJ PENTATONIC", intArrayOf(0, 2, 4, 7, 9)),
    MINOR_PENTATONIC("MIN PENTATONIC", MusicalScale.MINOR_PENTATONIC.intervals)
}

internal data class SeqColors(
    val fg: Color, val bg: Color, val accent: Color, val dim: Color, val padPalette: List<Color>
)
private data class SeqConfirmation(val text: String, val action: () -> Unit)

private data class SeqCropPreview(val address: SeqAddress, val pattern: SeqPattern)

private data class SeqAudioExportBlocker(val requiredSounds: List<SeqAddress>, val retry: () -> Unit)

@Composable
internal fun AsciiSequencer(
    state: GeneratorUiState,
    session: SequencerSession,
    fg: Color,
    bg: Color,
    accent: Color,
    dim: Color,
    padPalette: List<Color>,
    onLoadCollectorBank: (Int) -> Unit,
    onLoadPatternSounds: (Map<Int, Set<Int>>) -> Unit,
    availableBouncePadBytes: () -> Long,
    onPlaceBouncePad: (Int, Int, KitPad) -> Boolean,
    onExportUsbBin: (SeqAddress, Boolean) -> Unit = { _, _ -> },
    onImportUsbBin: (SeqAddress, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val project by session.project.collectAsState()
    val status by session.status.collectAsState()
    val patternSaveFailed by session.patternSaveFailed.collectAsState()
    val midiDevices by session.midiInputDevices.collectAsState()
    val usbOccupiedSlot by session.usbOccupiedSlot.collectAsState()
    DisposableEffect(session) {
        session.setMidiInputActive(true)
        onDispose { session.setMidiInputActive(false) }
    }
    val audioExportProgress by session.audioExportProgress.collectAsState()
    val audioSaveRetry by session.audioSaveRetry.collectAsState()
    val transport by session.transport.collectAsState()
    val audioSettings by session.audioSettings.collectAsState()
    val colors = SeqColors(fg, bg, accent, dim, padPalette)
    var page by rememberSaveable { mutableIntStateOf(0) }
    var mappingBank by rememberSaveable { mutableIntStateOf(-1) }
    var mappingPatternSlot by rememberSaveable { mutableIntStateOf(-1) }
    var mappingLoopOnly by rememberSaveable { mutableStateOf(false) }
    var mappingFromExport by rememberSaveable { mutableStateOf(false) }
    var selectedSoundBank by rememberSaveable { mutableIntStateOf(-1) }
    var confirmBank by remember { mutableStateOf<SeqConfirmation?>(null) }
    var audioExportBlocker by remember { mutableStateOf<SeqAudioExportBlocker?>(null) }
    var chooseBouncePad by rememberSaveable { mutableStateOf(false) }
    val collectorBank = state.activeCollectorBankIndex
    val soundBank = selectedSoundBank.takeIf { it in 0 until SEQ_BANKS }
        ?: (0 until SEQ_BANKS).firstOrNull { (project?.collectorBank(it) ?: it) == collectorBank }
        ?: 0

    fun loadDeferredBank(index: Int) {
        if (state.collectorBanks.getOrNull(index)?.any { it.collectorMemoryDeferred } == true) {
            onLoadCollectorBank(index)
        }
    }

    fun selectSoundBank(bank: Int) {
        selectedSoundBank = bank
        loadDeferredBank(session.project.value?.collectorBank(bank) ?: bank)
    }
    fun requestBankAssignment(destination: Int, collector: Int, afterAssignment: (() -> Unit)? = null) {
        val current = session.project.value ?: return
        if (current.collectorBank(destination) == collector) return
        val letter = 'A' + destination
        confirmBank = SeqConfirmation("ASSIGN [PADS] B${collector + 1} TO $letter? PATTERNS USING $letter WILL USE THIS BANK.") {
            session.assignSoundBank(destination, collector)
            if (destination == soundBank) selectSoundBank(destination)
            afterAssignment?.invoke()
        }
    }

    fun selectCollectorBank(collector: Int, afterAssignment: (() -> Unit)?) {
        val current = session.project.value ?: return
        val bank = current.soundBankForCollector(collector, soundBank)
        if (bank != null) selectSoundBank(bank)
        else requestBankAssignment(soundBank, collector, afterAssignment)
    }

    fun closeBankMap() {
        mappingBank = -1
        if (mappingPatternSlot >= 0 || mappingFromExport) page = 0
        mappingPatternSlot = -1
        mappingLoopOnly = false
        mappingFromExport = false
    }

    val tabState = rememberSaveableStateHolder()
    val midiLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/midi"),
        onResult = { session.writePatternExport(it, SequencerSession.PatternFile.MIDI) }
    )
    val binExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
        onResult = { session.writePatternExport(it, SequencerSession.PatternFile.BIN) }
    )
    val bounceExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/wav"),
        onResult = { session.writePatternExport(it, SequencerSession.PatternFile.WAV) }
    )
    val multipadExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
        onResult = { session.writePatternExport(it, SequencerSession.PatternFile.STEMS) }
    )
    fun exportPatternAudio(address: SeqAddress, multipad: Boolean) {
        session.preparePatternAudio(address, multipad, onBlocked = { sounds ->
            audioExportBlocker = SeqAudioExportBlocker(sounds) { exportPatternAudio(address, multipad) }
        }) { name ->
            if (multipad) multipadExport.launch(name) else bounceExport.launch(name)
        }
    }

    fun bounceChain(index: Int, chain: SeqPatternChain) {
        session.prepareChainBounce(index, chain, onBlocked = { sounds ->
            audioExportBlocker = SeqAudioExportBlocker(sounds) { bounceChain(index, chain) }
        }) { bounceExport.launch(it) }
    }

    var binImportSlot by rememberSaveable { mutableIntStateOf(-1) }
    var binReplace by rememberSaveable { mutableStateOf(false) }
    val binImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val slot = binImportSlot
        binImportSlot = -1
        if (uri != null && slot in 0 until SEQ_BANKS * SEQ_PADS) {
            session.importBin(uri, SeqAddress(slot / SEQ_PADS, slot % SEQ_PADS), binReplace)
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SeqKey("PAT", colors, selected = page == 0) {
                closeBankMap()
                page = 0
            }
            SeqKey("MIX", colors, selected = page == 1) { page = 1 }
            SeqKey("GEN", colors, selected = page == 2) {
                closeBankMap()
                page = 2
            }
            if (midiDevices.isNotEmpty()) {
                val label = if (midiDevices.size == 1) midiDevices.first() else "${midiDevices.size} DEV"
                SeqText("MIDI IN: $label", accent, maxLines = 1)
            }
        }
        if (patternSaveFailed) SeqText("PATTERN SAVE FAILED · RETRYING", accent)
        transport.playing?.let { SeqText("PLAY ${it.label} · BAR ${transport.bar + 1}", accent) }
        transport.queued?.takeIf { it != transport.playing }?.let {
            SeqText(if (transport.playing == null) "PREPARE ${it.label}" else "NEXT ${it.label}", fg)
        }
        val loaded = project
        if (loaded == null) {
            SeqText(status ?: "LOADING SEQ PROJECT…", fg)
            return@Column
        }
        val tab = when (page) {
            1 -> if (mappingBank >= 0) "bankMap" else "mix"
            2 -> "gen"
            else -> "pat"
        }
        tabState.SaveableStateProvider(tab) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when (page) {
                    1 -> SeqMixer(state, loaded, session, soundBank, ::selectSoundBank, colors,
                        onCollectorBank = { selectCollectorBank(it, null) },
                        onAssignBank = { destination, collector -> requestBankAssignment(destination, collector) },
                        onLoadPatternSounds = onLoadPatternSounds,
                        mappingBank = mappingBank,
                        mappingPattern = mappingPatternSlot.takeIf { it >= 0 }
                            ?.let { SeqAddress(it / SEQ_PADS, it % SEQ_PADS) },
                        mappingLoopOnly = mappingLoopOnly,
                        mappingExportSounds = if (mappingFromExport) audioExportBlocker?.requiredSounds else null,
                        onMappingBank = { mappingBank = it },
                        onCloseBankMap = ::closeBankMap)
                    2 -> AsciiSeqGenerator(state, loaded, session, transport, soundBank, ::selectSoundBank, colors,
                        onLoadCollectorBank = ::loadDeferredBank)
                    else -> SeqPatternEditor(state, loaded, session, transport, soundBank, ::selectSoundBank, colors,
                        onCollectorBank = ::selectCollectorBank,
                        onLoadPatternSounds = onLoadPatternSounds,
                        onOpenBankMap = { address, bank, loopOnly ->
                            mappingPatternSlot = address.index
                            mappingLoopOnly = loopOnly
                            mappingBank = bank
                            page = 1
                        },
                        onExport = { address, profile -> session.prepareMidi(address, profile) { midiLauncher.launch(it) } },
                        onExportBin = { address -> session.prepareBin(address) { binExport.launch(it) } },
                        onExportAudio = ::exportPatternAudio,
                        onBounceChain = ::bounceChain,
                        onImportBin = { address, replace ->
                            binImportSlot = address.index
                            binReplace = replace
                            binImport.launch(arrayOf("*/*"))
                        },
                        onExportUsbBin = onExportUsbBin,
                        onImportUsbBin = onImportUsbBin,
                        usbOccupiedSlot = usbOccupiedSlot,
                        usbTargetProject = state.targetProject,
                        usbBusy = state.isExporting)
                }
            }
        }
        val progress = audioExportProgress
        if (progress == null) {
            status?.let { SeqText(it, accent) }
        } else {
            SeqControlRow {
                val saving = progress.phase == SequencerSession.AudioExportPhase.SAVE
                val label = when {
                    progress.cancelling -> "CANCELLING ${progress.label}"
                    saving -> "SAVING ${progress.label} · ${progress.percent}%"
                    else -> "${progress.label} · ${progress.phase.name} ${progress.percent}%"
                }
                SeqText(label, accent)
                if (!saving) {
                    SeqKey("CANCEL EXPORT", colors, enabled = !progress.cancelling, onClick = session::cancelAudioRender)
                }
            }
        }
        audioSaveRetry?.let { request ->
            SeqControlRow {
                SeqText(request.name, colors.fg)
                SeqKey("RETRY SAVE", colors) {
                    session.retryAudioSave { pending ->
                        if (pending.format == SequencerSession.PatternFile.STEMS) multipadExport.launch(pending.name)
                        else bounceExport.launch(pending.name)
                    }
                }
                if (request.format == SequencerSession.PatternFile.WAV) {
                    SeqKey("TO PAD", colors) { chooseBouncePad = true }
                }
                SeqKey("DISCARD", colors, onClick = session::discardAudioSave)
            }
        }
        audioSettings.error?.let { SeqText(it, accent) }
    }
    confirmBank?.let { SeqConfirmDialog(it, colors) { confirmBank = null } }
    if (chooseBouncePad && audioSaveRetry?.format == SequencerSession.PatternFile.WAV) {
        SeqBouncePadDialog(state, colors, onPad = { bank, pad ->
            chooseBouncePad = false
            session.copyStagedWavToPad(bank, pad, availableBouncePadBytes(), onPlaceBouncePad)
        }) { chooseBouncePad = false }
    }
    val exportProject = project
    val blocker = audioExportBlocker
    if (exportProject != null && blocker != null && page == 0) {
        SeqAudioExportDialog(
            blocker, state, exportProject, colors, onLoadPatternSounds,
            onBankMap = { bank ->
                mappingFromExport = true
                mappingBank = bank
                page = 1
            },
            dismiss = { audioExportBlocker = null }
        )
    }
}

@Composable
private fun SeqBouncePadDialog(
    state: GeneratorUiState, colors: SeqColors, onPad: (Int, Int) -> Unit, dismiss: () -> Unit
) {
    var selectedBank by rememberSaveable { mutableIntStateOf(state.activeCollectorBankIndex) }
    val bank = selectedBank.coerceIn(0, state.collectorBanks.lastIndex.coerceAtLeast(0))
    val pads = state.collectorBanks.getOrNull(bank).orEmpty()
    AlertDialog(
        onDismissRequest = dismiss,
        title = { SeqText("BOUNCE TO [PADS] B${bank + 1}", colors.accent) },
        text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SeqKeyRow {
                    for (index in state.collectorBanks.indices) {
                        val free = state.collectorBanks[index].count { it.isFreeCollectorSlot() }
                        SeqKey("B${index + 1} · $free FREE", colors, selected = index == bank) { selectedBank = index }
                    }
                }
                AsciiPadGrid(Modifier.fillMaxWidth()) { index, modifier, compact ->
                    val slot = pads.getOrNull(index)
                    val free = slot?.isFreeCollectorSlot() == true
                    val label = when {
                        free -> "[EMPTY]"
                        slot?.collectorMemoryDeferred == true -> "[ON DISK]"
                        slot?.collectorRecovery != null -> "[UNREADABLE]"
                        else -> slot?.kitPad?.name.orEmpty()
                    }
                    SeqPad(index + 1, index, label, colors, modifier, compact,
                        enabled = free, highlighted = false, filled = !free, lit = false, queued = false) {
                        onPad(bank, index)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("CLOSE") } },
        containerColor = colors.bg
    )
}

@Composable
private fun SeqAudioExportDialog(
    blocker: SeqAudioExportBlocker,
    state: GeneratorUiState,
    project: SeqProject,
    colors: SeqColors,
    onLoadSounds: (Map<Int, Set<Int>>) -> Unit,
    onBankMap: (Int) -> Unit,
    dismiss: () -> Unit
) {
    var loadRequested by remember(blocker) { mutableStateOf(false) }
    val slots = blocker.requiredSounds.associateWith { address ->
        state.collectorBanks.getOrNull(project.collectorBank(address.bank))?.getOrNull(address.pad)
    }
    val unavailable = slots.filterValues { it == null || it.isEmptyCollectorSlot() }
    val onDisk = unavailable.filterValues { it?.collectorMemoryDeferred == true }.keys
        .groupBy { project.collectorBank(it.bank) }.mapValues { (_, sounds) -> sounds.map { it.pad }.toSet() }

    AlertDialog(
        onDismissRequest = dismiss,
        title = { SeqText(if (unavailable.isEmpty()) "AUDIO EXPORT READY" else "AUDIO EXPORT BLOCKED", colors.accent) },
        text = {
            Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (unavailable.isEmpty()) {
                    SeqText("ALL REQUIRED SOUNDS LOADED", colors.fg)
                } else {
                    val byBank = unavailable.entries.groupBy { it.key.bank }
                    for ((bank, entries) in byBank) {
                        val source = project.collectorBank(bank)
                        SeqKey("${'A' + bank} → B${source + 1} · BANK MAP", colors) { onBankMap(bank) }
                        val byStatus = entries.groupBy { (_, slot) ->
                            when {
                                slot?.collectorMemoryDeferred == true -> "ON DISK"
                                slot?.collectorRecovery != null -> "UNREADABLE"
                                else -> "MISSING"
                            }
                        }
                        for ((status, sounds) in byStatus) {
                            SeqText("$status ${sounds.joinToString(" ") { it.key.label }}", colors.dim)
                        }
                    }
                    if (loadRequested) SeqText(state.statusMessage, colors.fg)
                }
            }
        },
        confirmButton = {
            if (unavailable.isEmpty()) {
                TextButton(onClick = { dismiss(); blocker.retry() }) { Text("RETRY EXPORT") }
            } else if (onDisk.isNotEmpty()) {
                TextButton(onClick = {
                    loadRequested = true
                    onLoadSounds(onDisk)
                }) { Text("LOAD SOUNDS") }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("CLOSE") } },
        containerColor = colors.bg
    )
}

@Composable
private fun SeqConfirmDialog(
    request: SeqConfirmation,
    colors: SeqColors,
    details: (@Composable () -> Unit)? = null,
    dismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = dismiss,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SeqText(request.text, colors.fg)
                details?.invoke()
            }
        },
        confirmButton = { TextButton(onClick = { dismiss(); request.action() }) { Text("CONFIRM") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("CANCEL") } },
        containerColor = colors.bg
    )
}

@Composable
private fun SeqPatternEditor(
    state: GeneratorUiState,
    project: SeqProject,
    session: SequencerSession,
    transport: SequencerSession.Transport,
    soundBank: Int,
    onSoundBank: (Int) -> Unit,
    colors: SeqColors,
    onCollectorBank: (Int, (() -> Unit)?) -> Unit,
    onLoadPatternSounds: (Map<Int, Set<Int>>) -> Unit,
    onOpenBankMap: (SeqAddress, Int, Boolean) -> Unit,
    onExport: (SeqAddress, SeqMidi.Profile) -> Unit,
    onExportBin: (SeqAddress) -> Unit,
    onExportAudio: (SeqAddress, Boolean) -> Unit,
    onBounceChain: (Int, SeqPatternChain) -> Unit,
    onImportBin: (SeqAddress, Boolean) -> Unit,
    onExportUsbBin: (SeqAddress, Boolean) -> Unit = { _, _ -> },
    onImportUsbBin: (SeqAddress, Boolean) -> Unit = { _, _ -> },
    usbOccupiedSlot: SeqAddress? = null,
    usbTargetProject: Int = 1,
    usbBusy: Boolean = false
) {
    var mode by rememberSaveable { mutableStateOf(PatternMode.SELECT) }
    var patternBank by rememberSaveable { mutableIntStateOf(0) }
    var selectedSlot by rememberSaveable { mutableIntStateOf(0) }
    var draftSlot by rememberSaveable { mutableIntStateOf(-1) }
    var draftBpm by rememberSaveable { mutableIntStateOf(120) }
    var draftSwing by rememberSaveable { mutableIntStateOf(0) }
    var draftBeats by rememberSaveable { mutableIntStateOf(4) }
    var draftBars by rememberSaveable { mutableIntStateOf(1) }
    var chainPicker by rememberSaveable { mutableStateOf(false) }
    var chainHold by remember { mutableStateOf(false) }
    var chainHoldAt by remember { mutableLongStateOf(0L) }
    var chainIndex by rememberSaveable { mutableIntStateOf(0) }
    var chainSlots by rememberSaveable { mutableStateOf(intArrayOf()) }
    var chainRepeat by rememberSaveable { mutableStateOf(SeqChainRepeat.ALL) }
    var chainCursor by rememberSaveable { mutableIntStateOf(0) }
    DisposableEffect(mode) {
        onDispose {
            if (mode == PatternMode.CHAIN) {
                session.savePatternChain(chainIndex, SeqPatternChain(chainSlots.map {
                    SeqAddress(it / SEQ_PADS, it % SEQ_PADS)
                }, chainRepeat))
            }
        }
    }
    var sourceSlot by rememberSaveable { mutableIntStateOf(-1) }
    var destinationSlot by rememberSaveable { mutableIntStateOf(-1) }
    var extractPads by rememberSaveable { mutableStateOf<IntArray?>(null) }
    var extractBank by rememberSaveable { mutableIntStateOf(0) }
    var bankSource by rememberSaveable { mutableIntStateOf(-1) }
    var bankDestination by rememberSaveable { mutableIntStateOf(-1) }
    val copyInteraction = remember { MutableInteractionSource() }
    val deleteInteraction = remember { MutableInteractionSource() }
    val copyPressed by copyInteraction.collectIsPressedAsState()
    val deletePressed by deleteInteraction.collectIsPressedAsState()
    var editMenu by rememberSaveable { mutableStateOf(false) }
    var measureDeleteDownAt by remember { mutableStateOf<Long?>(null) }
    var measureDeleteChordUsed by remember { mutableStateOf(false) }
    var removedBars by rememberSaveable { mutableStateOf(intArrayOf()) }
    var removePage by rememberSaveable { mutableIntStateOf(0) }
    var quantizeSounds by rememberSaveable { mutableStateOf(intArrayOf()) }
    var quantizeStart by rememberSaveable { mutableIntStateOf(0) }
    var quantizeEnd by rememberSaveable { mutableIntStateOf(1) }
    var quantizeEditGrid by rememberSaveable { mutableIntStateOf(SeqQuantize.GRID_16.ordinal) }
    var quantizeEditStrength by rememberSaveable { mutableIntStateOf(100) }
    var remainInfo by rememberSaveable { mutableStateOf(false) }
    var remainLoopOnly by rememberSaveable { mutableStateOf(false) }
    var selectedSound by rememberSaveable { mutableIntStateOf(-1) }
    var bar by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var holdStep by rememberSaveable { mutableStateOf(false) }
    var realtime by rememberSaveable { mutableStateOf(true) }
    var quantizeIndex by rememberSaveable { mutableIntStateOf(SeqQuantize.OFF.ordinal) }
    var tapQuantize by rememberSaveable { mutableStateOf(TapQuantize.GRID_16) }
    var strength by rememberSaveable { mutableIntStateOf(100) }
    var substepIndex by rememberSaveable { mutableIntStateOf(0) }
    var holdLength by rememberSaveable { mutableIntStateOf(1) }
    var stepVelocity by rememberSaveable { mutableIntStateOf(90) }
    var stepPitch by rememberSaveable { mutableIntStateOf(0) }
    var chromatic by rememberSaveable { mutableStateOf(false) }
    var stepScale by rememberSaveable { mutableStateOf(StepScale.MAJOR) }
    var startPercent by rememberSaveable { mutableIntStateOf(0) }
    var trHeldKey by remember { mutableStateOf<TrKey?>(null) }
    var trValueDownAt by remember { mutableStateOf<Long?>(null) }
    var trValueUsed by remember { mutableStateOf(false) }
    var trKeyDownAt by remember { mutableLongStateOf(0L) }
    var trKeyUsed by remember { mutableStateOf(false) }
    var microscopeReady by rememberSaveable { mutableStateOf(false) }
    var microscopeTick by rememberSaveable { mutableIntStateOf(0) }
    var microscopeItem by rememberSaveable { mutableIntStateOf(0) }
    var erase by rememberSaveable { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var shiftLatched by rememberSaveable { mutableStateOf(false) }
    var shiftDownAt by remember { mutableStateOf<Long?>(null) }
    var shiftUsed by remember { mutableStateOf(false) }
    val shift by remember { derivedStateOf { shiftLatched || shiftDownAt != null } }
    var valueHeld by rememberSaveable { mutableStateOf(false) }
    var jump by rememberSaveable { mutableStateOf(false) }
    var selectValueDownAt by remember { mutableStateOf<Long?>(null) }
    var selectSubPadDownAt by remember { mutableStateOf<Long?>(null) }
    var selectChordUsed by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<SeqConfirmation?>(null) }
    var cropPreview by remember { mutableStateOf<SeqCropPreview?>(null) }

    val target = SeqAddress(selectedSlot / SEQ_PADS, selectedSlot % SEQ_PADS)
    val pattern = project.patterns[target] ?: if (draftSlot == target.index) {
        SeqPattern(bpm = draftBpm, swing = draftSwing, beats = draftBeats, bars = draftBars)
    } else null
    val sound = selectedSound.takeIf { it >= 0 }?.let { SeqAddress(it / SEQ_PADS, it % SEQ_PADS) }
    val take by session.take.collectAsState()
    val recordingSlot by session.recordingSlot.collectAsState()
    val importedBin by session.importedBin.collectAsState()
    val importedAddress = importedBin?.takeIf { it in project.patterns }
    val canUndo by session.canUndo.collectAsState()
    val metronome by session.metronome.collectAsState()
    val metroVolume by session.metroVolume.collectAsState()
    val countIn by session.countIn.collectAsState()
    val choosingChain = mode == PatternMode.SELECT && (chainHold || chainPicker)
    val quantize = SeqQuantize.entries[quantizeIndex]
    LaunchedEffect(quantize, strength) { session.setLiveQuantize(quantize, strength) }
    val substep = SeqSubstep.values[substepIndex]
    val stepRecording = when (mode) {
        PatternMode.STEPS, PatternMode.STEP_SETUP, PatternMode.SOUND, PatternMode.MICROSCOPE -> true
        else -> false
    }
    val recordingScreen = stepRecording || mode == PatternMode.LIVE || mode == PatternMode.LIVE_SETUP
    val isolatedSound = if (held && stepRecording && recordingSlot == target) sound else null
    val isEditing = recordingScreen || mode in setOf(PatternMode.SETUP, PatternMode.EDIT,
        PatternMode.EDIT_DELETE, PatternMode.QUANTIZE)
    val holdingMeasureDelete = mode == PatternMode.EDIT && measureDeleteDownAt != null
    val choosingMeasures = holdingMeasureDelete || mode == PatternMode.EDIT_DELETE
    val choosingSound = mode == PatternMode.SOUND || mode == PatternMode.STEPS && trHeldKey == TrKey.SUB_PAD
    val openingMicroscope = microscopeReady || trHeldKey == TrKey.PATTERN_EDIT
    val erasingSteps = erase || trHeldKey == TrKey.DEL
    val stepGrid = mode == PatternMode.STEPS && !choosingSound
    val editingBar = bar.coerceAtMost((pattern?.bars ?: 1) - 1)
    val lastPage = if ((pattern?.stepsPerBar ?: 16) > SEQ_PADS) 1 else 0
    val editingPage = page.coerceAtMost(lastPage)
    val live = mode == PatternMode.LIVE
    val erasingLive = live && erase && take?.mode == SequencerSession.RecordMode.RECORDING
    val recordSettings = mode == PatternMode.SETUP || mode == PatternMode.LIVE_SETUP || mode == PatternMode.STEP_SETUP

    var tempoTaps by remember(mode, target) { mutableStateOf(emptyList<Long>()) }
    var tappedBpm by rememberSaveable(mode, target.index) { mutableStateOf<Int?>(null) }

    fun pressShift(time: Long) {
        shiftDownAt = time
        shiftUsed = false
    }

    fun releaseShift(released: Boolean) {
        val downAt = shiftDownAt ?: return
        shiftDownAt = null
        if (released && !shiftUsed && SystemClock.uptimeMillis() - downAt < ViewConfiguration.getLongPressTimeout()) {
            shiftLatched = !shiftLatched
        }
    }

    fun consumeShift() {
        shiftLatched = false
        if (shiftDownAt != null) shiftUsed = true
    }

    fun pressTrKey(key: TrKey, uptime: Long) {
        trHeldKey = key
        trKeyDownAt = uptime
        trKeyUsed = false
    }

    fun releaseTrKey(key: TrKey, released: Boolean) {
        if (trHeldKey != key) return
        trHeldKey = null
        if (key == TrKey.SUB_PAD && trValueDownAt != null) trValueUsed = true
        if (released && mode == PatternMode.STEPS && !trKeyUsed &&
            SystemClock.uptimeMillis() - trKeyDownAt < ViewConfiguration.getLongPressTimeout()) {
            when (key) {
                TrKey.SUB_PAD -> mode = PatternMode.SOUND
                TrKey.PATTERN_EDIT -> microscopeReady = !microscopeReady
                TrKey.DEL -> erase = !erase
            }
        } else if (key == TrKey.SUB_PAD) {
            valueHeld = false
        }
    }

    fun activateTrValue() {
        if (mode == PatternMode.SOUND || trHeldKey == TrKey.SUB_PAD || !chromatic) {
            valueHeld = !valueHeld
        } else {
            stepScale = StepScale.entries[(stepScale.ordinal + 1) % StepScale.entries.size]
            if (Math.floorMod(stepPitch, 12) !in stepScale.intervals) stepPitch = 0
        }
    }

    fun selectTrSound(address: SeqAddress) {
        selectedSound = address.index
        trKeyUsed = true
        val holdingValue = trValueDownAt != null
        if (holdingValue) trValueUsed = true
        if (held && session.recordingSlot.value == target) session.setHeldSound(address)
        if (!valueHeld && !holdingValue) session.audition(address)
        valueHeld = false
        if (mode == PatternMode.SOUND) mode = PatternMode.STEPS
    }

    fun tapTempo(uptimeMillis: Long) {
        val interval = tempoTaps.lastOrNull()?.let { uptimeMillis - it }
        if (interval != null && interval < 225L) return
        val recent = if (interval == null || interval > 2_000L) emptyList() else tempoTaps.takeLast(4)
        tempoTaps = recent + uptimeMillis
        val first = recent.firstOrNull() ?: return
        val bpm = (60_000.0 * recent.size / (uptimeMillis - first)).roundToInt().coerceIn(40, 200)
        when (mode) {
            PatternMode.TAP_TEMPO -> tappedBpm = bpm
            PatternMode.SETUP -> draftBpm = bpm
            PatternMode.LIVE_SETUP, PatternMode.STEP_SETUP, PatternMode.EDIT ->
                session.editPattern(target) { it.copy(bpm = bpm) }
            else -> Unit
        }
    }

    LaunchedEffect(recordingSlot, target, recordingScreen) {
        if (recordingScreen && session.recordingSlot.value != target) {
            mode = PatternMode.SELECT
            consumeShift()
            erase = false
            held = false
            microscopeReady = false
        }
    }

    SideEffect { session.setHeldSound(isolatedSound) }
    DisposableEffect(session) {
        onDispose { session.setHeldSound(null) }
    }

    fun select(address: SeqAddress) {
        selectedSlot = address.index
        patternBank = address.bank
        bar = 0
        page = 0
    }

    fun finishSelectKey(downAt: Long?, released: Boolean, onTap: () -> Unit) {
        if (downAt != null && released && mode == PatternMode.SELECT && !selectChordUsed &&
            SystemClock.uptimeMillis() - downAt < ViewConfiguration.getLongPressTimeout()) {
            onTap()
        }
    }

    fun selectPatternPad(address: SeqAddress, filled: Boolean) {
        val selectingOnly = valueHeld || selectValueDownAt != null
        val immediate = jump || selectSubPadDownAt != null
        if (selectValueDownAt != null || selectSubPadDownAt != null) selectChordUsed = true
        select(address)
        if (filled && !shift && !selectingOnly && !remainInfo) session.launchPattern(address, immediate)
        consumeShift()
        valueHeld = false
        jump = false
    }

    fun inspectImportedBin(address: SeqAddress) {
        if (!session.acknowledgeBinImport(address)) return
        select(address)
        remainInfo = true
        remainLoopOnly = true
        consumeShift()
        valueHeld = false
        jump = false
    }

    LaunchedEffect(importedAddress, target, mode, choosingChain) {
        if (importedAddress == target && mode == PatternMode.SELECT && !choosingChain) {
            inspectImportedBin(target)
        }
    }

    fun exit() {
        if (choosingChain) {
            chainPicker = false
            chainHold = false
            return
        }
        if (editMenu) {
            editMenu = false
            return
        }
        mode = when (mode) {
            PatternMode.SETUP -> { draftSlot = -1; PatternMode.DESTINATION }
            PatternMode.CHAIN -> {
                if (session.chainTransport.value.running) session.stop()
                session.savePatternChain(chainIndex, SeqPatternChain(chainSlots.map {
                    SeqAddress(it / SEQ_PADS, it % SEQ_PADS)
                }, chainRepeat))
                PatternMode.SELECT
            }
            PatternMode.TAP_TEMPO -> {
                tappedBpm?.let { bpm -> session.editPattern(target) { it.copy(bpm = bpm) } }
                PatternMode.SELECT
            }
            PatternMode.EDIT_DELETE, PatternMode.QUANTIZE -> PatternMode.EDIT
            PatternMode.SOUND -> PatternMode.STEPS
            PatternMode.MICROSCOPE, PatternMode.STEP_SETUP -> PatternMode.STEPS
            PatternMode.LIVE_SETUP -> PatternMode.LIVE
            PatternMode.LIVE, PatternMode.STEPS -> {
                session.finishRecording()
                PatternMode.SELECT
            }
            PatternMode.SELECT -> {
                session.stop()
                PatternMode.SELECT
            }
            else -> PatternMode.SELECT
        }
        consumeShift()
        valueHeld = false
        jump = false
        remainInfo = false
        erase = false
        microscopeReady = false
        if (mode != PatternMode.STEPS) held = false
        if (mode == PatternMode.SELECT) {
            draftSlot = -1
            extractPads = null
        }
    }

    fun exitKey() {
        if (mode == PatternMode.SELECT && !transport.running && !shift && copyPressed != deletePressed) {
            bankSource = -1
            bankDestination = -1
            mode = if (copyPressed) PatternMode.COPY_BANK_SOURCE else PatternMode.DELETE_BANK
        } else exit()
    }

    fun addressFor(index: Int) = SeqAddress(index / SEQ_PADS, index % SEQ_PADS)

    fun loadChain(index: Int) {
        val chain = project.chains[index] ?: SeqPatternChain()
        chainSlots = chain.slots.map { it.index }.toIntArray()
        chainRepeat = chain.repeat
        chainCursor = 0
    }

    fun startQuantize(current: SeqPattern) {
        quantizeSounds = intArrayOf()
        quantizeStart = current.loopStartTick / SEQ_TICKS_PER_BEAT
        quantizeEnd = (current.loopStartTick + current.loopLengthTicks) / SEQ_TICKS_PER_BEAT
        consumeShift()
        mode = PatternMode.QUANTIZE
    }

    val sourceAddress = sourceSlot.takeIf { it >= 0 }?.let(::addressFor)
    val destinationAddress = destinationSlot.takeIf { it >= 0 }?.let(::addressFor)
    val exchanging = mode == PatternMode.EXCHANGE
    val canExchange = exchanging && sourceAddress != null && destinationAddress != null && !transport.running
    val extracting = mode == PatternMode.COPY_EXTRACT
    val copySource = if (extracting || mode == PatternMode.COPY_CONFIRM) {
        sourceAddress?.let(project.patterns::get)
    } else null
    val extractableSounds = remember(copySource) {
        copySource?.events.orEmpty().mapTo(mutableSetOf()) { it.sound }
    }
    val canCopy = mode == PatternMode.COPY_CONFIRM && copySource != null &&
        destinationAddress != null && destinationAddress.bank !in project.protectedBanks &&
        (extractPads?.any { addressFor(it) in extractableSounds } ?: true)

    fun confirmTransfer() {
        val source = sourceAddress ?: return
        val destination = destinationAddress ?: return
        val changed = if (exchanging) {
            session.exchangePatterns(source, destination)
        } else {
            val sounds = extractPads?.mapTo(mutableSetOf(), ::addressFor)
            session.copyPattern(source, destination, sounds)
        }
        if (changed) {
            select(destination)
            mode = PatternMode.SELECT
            sourceSlot = -1
            destinationSlot = -1
            extractPads = null
        }
    }

    fun applyDelete() {
        if (!transport.running && session.updatePattern(target, null)) mode = PatternMode.SELECT
    }

    fun startMeasureSelection() {
        removedBars = intArrayOf()
        removePage = (pattern?.loopStartBar ?: 0) / SEQ_PADS
        editMenu = false
    }

    fun releaseMeasureDelete(released: Boolean) {
        val start = measureDeleteDownAt ?: return
        measureDeleteDownAt = null
        if (released && mode == PatternMode.EDIT && !measureDeleteChordUsed &&
            SystemClock.uptimeMillis() - start < ViewConfiguration.getLongPressTimeout()) {
            mode = PatternMode.EDIT_DELETE
        } else {
            removedBars = intArrayOf()
        }
    }

    fun applyMeasureDeletion(current: SeqPattern) {
        val chosen = removedBars.toSet()
        if (chosen.isEmpty() || chosen.size >= current.bars) return
        fun deleteMeasures() {
            session.editPattern(target) { it.withoutBars(chosen) ?: it }
            removedBars = intArrayOf()
            mode = PatternMode.EDIT
        }
        if (holdingMeasureDelete) {
            measureDeleteChordUsed = true
            deleteMeasures()
        } else {
            val range = if (chosen.size == 1) "MEASURE ${chosen.single() + 1}" else "${chosen.size} MEASURES"
            val notes = current.events.count { current.startOf(it) / current.barTicks in chosen }
            confirm = SeqConfirmation("DELETE $range FROM ${target.label}? $notes NOTES IN SELECTION.", ::deleteMeasures)
        }
    }

    fun requestQuantize(current: SeqPattern) {
        if (quantizeSounds.isEmpty()) return
        val start = quantizeStart.coerceIn(0, current.bars * current.beats - 1)
        val end = quantizeEnd.coerceIn(start + 1, current.bars * current.beats)
        val grid = SeqQuantize.entries[quantizeEditGrid]
        val pads = quantizeSounds.map(::addressFor).toSet()
        val amount = quantizeEditStrength
        val preview = session.previewQuantize(
            target, current, pads, start * SEQ_TICKS_PER_BEAT, end * SEQ_TICKS_PER_BEAT, grid, amount
        ) ?: return
        confirm = SeqConfirmation(
            "QUANTIZE ${target.label} · ${grid.label} · $amount%?\n" +
                "${preview.moved}/${preview.selected} NOTES WILL MOVE."
        ) {
            if (session.applyQuantize(target, preview)) mode = PatternMode.EDIT
        }
    }

    BackHandler(editMenu || choosingChain || mode != PatternMode.SELECT || transport.running) { exit() }
    confirm?.let { SeqConfirmDialog(it, colors) { confirm = null } }
    cropPreview?.let { preview ->
        SeqCropDialog(preview, colors, onConfirm = {
            if (session.cropPattern(preview.address, preview.pattern)) editMenu = false
        }) { cropPreview = null }
    }

    val bankProtected = patternBank in project.protectedBanks
    if (mode == PatternMode.CHAIN) {
        val chainTransport by session.chainTransport.collectAsState()
        val playing = chainTransport.running
        val playingIndex = chainTransport.playing
        val queuedIndex = chainTransport.queued
        val chain = SeqPatternChain(chainSlots.map(::addressFor), chainRepeat)
        val modified = chain != (project.chains[chainIndex] ?: SeqPatternChain())
        val title = (chainIndex + 1).toString().padStart(2, '0')
        SeqText("PATTERN CHAIN $title${if (modified) " *" else ""}", colors.accent)
        val chainScroll = rememberLazyListState()
        val focusedEntry = playingIndex ?: queuedIndex ?: chainCursor
        val visibleEntries = chain.slots.size + if (chainCursor == chain.slots.size) 1 else 0
        LaunchedEffect(focusedEntry, visibleEntries) {
            val layout = chainScroll.layoutInfo
            val fullyVisible = layout.visibleItemsInfo.any {
                it.index == focusedEntry && it.offset >= layout.viewportStartOffset &&
                    it.offset + it.size <= layout.viewportEndOffset
            }
            if (focusedEntry in 0 until visibleEntries && !fullyVisible) chainScroll.scrollToItem(focusedEntry)
        }
        LazyRow(Modifier.fillMaxWidth(), state = chainScroll, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(visibleEntries) { index ->
                val address = chain.slots.getOrNull(index)
                val label = when {
                    address == null -> "[--]"
                    index == playingIndex -> "▶${address.label}"
                    index == queuedIndex -> "›${address.label}"
                    index == chainCursor -> "[${address.label}]"
                    else -> address.label
                }
                val empty = address != null && address !in project.patterns
                val color = if (empty || index == playingIndex || index == queuedIndex) colors.accent else colors.fg
                SeqText(if (empty) "$label [EMPTY]" else label, color)
            }
        }
        SeqText("REPEAT ${chainRepeat.label} · ${chainSlots.size}/$SEQ_CHAIN_LIMIT", colors.fg)
        val bouncePlan = remember(chain.slots, project.patterns) {
            val patterns = chain.slots.mapNotNull(project.patterns::get)
            if (patterns.isEmpty() || patterns.size != chain.slots.size) null
            else runCatching { SeqAudioRender.planChainWav(patterns) }.getOrNull()
        }
        bouncePlan?.let { plan ->
            val tenths = (plan.durationMillis + 50) / 100
            val seconds = (tenths / 10 % 60).toString().padStart(2, '0')
            val duration = "${tenths / 600}:$seconds.${tenths % 10}"
            val size = Formatter.formatShortFileSize(LocalContext.current, plan.bytes)
            SeqText("BOUNCE WAV · $duration · $size", colors.fg)
        }
        fun entryLabel(index: Int): String? =
            chain.slots.getOrNull(index)?.let { "${index + 1}/${chain.slots.size} ${it.label}" }

        val current = playingIndex?.let(chain.slots::getOrNull)
        val next = queuedIndex?.let(chain.slots::getOrNull)
        val progress = listOfNotNull(
            playingIndex?.let(::entryLabel)?.let { "PLAY $it" },
            queuedIndex?.let(::entryLabel)?.let { if (playingIndex == null) "PREPARE $it" else "NEXT $it" }
        )
        if (progress.isNotEmpty()) SeqText(progress.joinToString(" · "), colors.accent)
        SeqBankKeys("PATTERNS", patternBank, { patternBank = it }, colors)
        SeqControlRow {
            SeqKey("SUB PAD", colors, selected = playing, enabled = playing || chainSlots.isNotEmpty()) {
                if (playing) session.stop() else session.playPatternChain(chain, chainCursor)
            }
            SeqKey("BOUNCE", colors, enabled = chainSlots.isNotEmpty()) { onBounceChain(chainIndex, chain) }
            SeqKey("EXIT", colors, onClick = ::exit)
            SeqKey("SHIFT", colors, selected = shift, enabled = !playing,
                onPress = ::pressShift, onRelease = ::releaseShift) { shiftLatched = !shiftLatched }
            SeqKey("DEL", colors, enabled = !playing && (shift && modified || !shift && chainCursor in chainSlots.indices)) {
                if (shift) {
                    loadChain(chainIndex)
                    consumeShift()
                } else {
                    chainSlots = chainSlots.filterIndexed { index, _ -> index != chainCursor }.toIntArray()
                }
            }
            SeqKey("VALUE −", colors, enabled = !playing && chainCursor > 0) { chainCursor-- }
            SeqKey("VALUE +", colors, enabled = !playing && chainCursor < chainSlots.size) { chainCursor++ }
            SeqKey("REMAIN", colors, enabled = !playing, selected = chainRepeat != SeqChainRepeat.OFF) {
                chainRepeat = if (chainRepeat == SeqChainRepeat.OFF) SeqChainRepeat.ALL else SeqChainRepeat.OFF
            }
            SeqKey("START/END", colors, enabled = !playing) {
                chainRepeat = SeqChainRepeat.entries[(chainRepeat.ordinal + 1) % SeqChainRepeat.entries.size]
            }
        }
        AsciiPadGrid(Modifier.fillMaxWidth()) { pad, modifier, compact ->
            val address = SeqAddress(patternBank, pad)
            val filled = address in project.patterns
            SeqPad(pad + 1, pad, if (filled) address.label else "[EMPTY]", colors, modifier, compact,
                enabled = filled && !playing && chainSlots.size < SEQ_CHAIN_LIMIT,
                highlighted = address == chain.slots.getOrNull(chainCursor), filled = filled,
                lit = address == current, queued = address == next && address != current) {
                val slots = chainSlots.toMutableList()
                slots.add(chainCursor, address.index)
                chainSlots = slots.toIntArray()
                chainCursor++
            }
        }
        return
    }
    if (mode == PatternMode.TAP_TEMPO) {
        DisposableEffect(target) {
            onDispose {
                tappedBpm?.let { bpm -> session.editPattern(target) { it.copy(bpm = bpm) } }
                tappedBpm = null
            }
        }
        val bpm = tappedBpm ?: pattern?.bpm
        SeqText("${target.label} · TAP TEMPO", colors.accent)
        SeqText(bpm?.let { "$it BPM" } ?: "EMPTY", colors.fg)
        SeqControlRow {
            SeqKey("SUB PAD", colors, selected = true, enabled = pattern != null, onPress = ::tapTempo) {}
            SeqKey("EXIT", colors, onClick = ::exit)
        }
        return
    }
    if (mode == PatternMode.PROTECT) {
        val action = if (bankProtected) "UNPROTECT" else "PROTECT"
        SeqText("$action BANK ${'A' + patternBank}?", colors.accent)
        SeqControlRow {
            SeqKey("VALUE", colors) {
                if (session.setPatternBankProtection(patternBank, !bankProtected)) mode = PatternMode.SELECT
            }
            SeqKey("EXIT", colors, onClick = ::exit)
        }
        return
    }

    if (mode == PatternMode.COPY_BANK_SOURCE || mode == PatternMode.COPY_BANK_DESTINATION ||
        mode == PatternMode.DELETE_BANK) {
        val copyingBank = mode != PatternMode.DELETE_BANK
        val choosingSource = mode == PatternMode.COPY_BANK_SOURCE
        val selectedBank = if (choosingSource) bankSource else bankDestination
        val protected = bankDestination in project.protectedBanks
        val destinationCount = project.patterns.keys.count { it.bank == bankDestination }
        val canConfirm = !transport.running && bankDestination >= 0 && !protected &&
            if (copyingBank) bankSource >= 0 && bankSource != bankDestination else destinationCount > 0
        val from = bankSource.takeIf { it >= 0 }?.let { ('A' + it).toString() } ?: "--"
        val to = bankDestination.takeIf { it >= 0 }?.let { ('A' + it).toString() } ?: "--"
        SeqText(mode.label, colors.accent)
        if (copyingBank) SeqText("$from → $to", colors.accent)
        SeqBankKeys(if (choosingSource) "SOURCE" else "DESTINATION", selectedBank, { bank ->
            if (choosingSource) bankSource = bank else bankDestination = bank
        }, colors)
        if (!choosingSource && bankDestination >= 0) {
            val summary = when {
                protected -> "BANK $to PROTECTED"
                !copyingBank -> "DELETE $destinationCount PATTERN(S) IN $to"
                bankSource == bankDestination -> "CHOOSE A DIFFERENT BANK"
                destinationCount > 0 -> "$destinationCount PATTERN(S) IN $to WILL BE OVERWRITTEN"
                else -> "BANK $to EMPTY"
            }
            SeqText(summary, colors.fg)
        }

        fun confirmBankChange() {
            val changed = if (copyingBank) session.copyPatternBank(bankSource, bankDestination)
            else session.deletePatternBank(bankDestination)
            if (changed) {
                select(SeqAddress(bankDestination, 0))
                mode = PatternMode.SELECT
            }
        }

        SeqControlRow {
            when (mode) {
                PatternMode.COPY_BANK_SOURCE -> SeqKey("VALUE ▶", colors, enabled = bankSource >= 0) {
                    mode = PatternMode.COPY_BANK_DESTINATION
                }
                PatternMode.COPY_BANK_DESTINATION -> {
                    SeqKey("◀ VALUE", colors) { mode = PatternMode.COPY_BANK_SOURCE }
                    SeqKey("VALUE", colors, enabled = canConfirm, onClick = ::confirmBankChange)
                    SeqKey("COPY", colors, enabled = canConfirm, onClick = ::confirmBankChange)
                }
                else -> SeqKey("VALUE", colors, enabled = canConfirm, onClick = ::confirmBankChange)
            }
            SeqKey("EXIT", colors, onClick = ::exit)
        }
        return
    }

    val details = if (pattern == null) {
        "EMPTY"
    } else {
        "BPM ${pattern.bpm} · SWING ${if (pattern.swing > 0) "+" else ""}${pattern.swing} · " +
            "${pattern.beats}/4 · BAR ${editingBar + 1}/${pattern.bars}"
    }
    if (choosingChain) {
        SeqText("PATTERN CHAIN", colors.accent)
        SeqText("CHOOSE SLOT 01–16", colors.fg)
    } else if (extracting) SeqText(mode.label, colors.accent)
    else {
        SeqText("${target.label} · ${mode.label}", colors.accent)
        SeqText(details, colors.fg)
    }
    isolatedSound?.let { SeqText("HOLD · ${it.label}", colors.accent) }
    if (remainInfo && mode == PatternMode.SELECT && pattern != null) {
        SeqText("LOOP ${pattern.loopStartBar + 1}–${pattern.loopStartBar + pattern.playbackBars} · ${pattern.events.size} TOTAL NOTES", colors.fg)
    }
    if (exchanging || extracting || mode == PatternMode.COPY_TO || mode == PatternMode.COPY_CONFIRM) {
        val suffix = if (!exchanging && destinationAddress != null && destinationAddress in project.patterns) {
            " · REPLACE"
        } else ""
        val arrow = if (exchanging) "↔" else "→"
        SeqText("${sourceAddress?.label ?: "--"} $arrow ${destinationAddress?.label ?: "--"}$suffix", colors.accent)
        val chosenPads = extractPads
        if (chosenPads != null) SeqText("${chosenPads.size} PAD(S) SELECTED", colors.fg)
    }
    if (mode == PatternMode.DELETE_CONFIRM) SeqText("DELETE ${target.label} · VALUE / DEL", colors.accent)
    if (live) {
        val armed = take
        val label = when {
            armed == null -> "REHEARSAL"
            armed.mode == SequencerSession.RecordMode.WAITING -> when {
                armed.request == 0L -> "COUNTIN WAIT · HIT A SOUND PAD"
                armed.countIn.bars > 0 -> "COUNTIN ${armed.countIn.label} · WAIT FOR REC"
                else -> "WAIT FOR REC"
            }
            armed.mode == SequencerSession.RecordMode.RECORDING -> if (erase) "ERASE · HOLD A PAD" else "REC"
            else -> "REHEARSAL"
        }
        SeqText("$label · QTZ ${quantize.label}", colors.accent)
    }
    if (mode == PatternMode.STEPS) {
        SeqText(
            "${if (holdStep) "HOLD STEP" else "TRIG"} · ${sound?.let { "${it.label} ${state.seqSoundName(project, it) ?: "EMPTY"}" } ?: "SELECT SOUND WITH SUB PAD"}",
            colors.fg
        )
    }
    when {
        extracting -> {
            SeqSoundBankKeys(project, extractBank, { extractBank = it }, colors)
            SeqCollectorBanks(state, project, extractBank, colors, mappedOnly = true) { collector ->
                project.soundBankForCollector(collector, extractBank)?.let { extractBank = it }
            }
        }
        mode == PatternMode.QUANTIZE -> {
            SeqSoundBankKeys(project, soundBank, onSoundBank, colors)
            SeqCollectorBanks(state, project, soundBank, colors, mappedOnly = true) { collector ->
                project.soundBankForCollector(collector, soundBank)?.let(onSoundBank)
            }
        }
        mode == PatternMode.SOUND || live -> SeqSoundBankKeys(project, soundBank, onSoundBank, colors)
        !isEditing -> {
            SeqBankKeys("PATTERNS", patternBank, { patternBank = it }, colors)
            if (bankProtected) SeqText("BANK ${'A' + patternBank} PROTECTED", colors.accent)
        }
    }

    SeqControlRow {
        val undo = shift && canUndo && (live || mode == PatternMode.STEPS)
        SeqKey("PATTERN SELECT", colors, selected = mode == PatternMode.SELECT, enabled = !recordingScreen || undo) {
            if (undo) session.undoRecording()
            else {
                draftSlot = -1
                extractPads = null
                mode = PatternMode.SELECT
                editMenu = false
                jump = false
                remainInfo = false
            }
            consumeShift()
        }
        SeqKey("PATTERN EDIT", colors,
            enabled = mode == PatternMode.SELECT || mode == PatternMode.STEPS && sound != null,
            selected = openingMicroscope || mode in setOf(PatternMode.EDIT, PatternMode.EDIT_CHOOSE,
                PatternMode.EDIT_DELETE, PatternMode.QUANTIZE),
            onPress = if (mode == PatternMode.STEPS) { uptime -> pressTrKey(TrKey.PATTERN_EDIT, uptime) } else null,
            onRelease = if (mode == PatternMode.STEPS) { released -> releaseTrKey(TrKey.PATTERN_EDIT, released) } else null) {
            if (mode == PatternMode.STEPS) microscopeReady = !microscopeReady
            else mode = PatternMode.EDIT_CHOOSE
        }
        SeqKey("RECORD SETTING", colors, selected = recordSettings,
            enabled = live || mode == PatternMode.STEPS || mode == PatternMode.EDIT || recordSettings) {
            if (mode == PatternMode.EDIT && pattern != null) {
                editMenu = false
                startQuantize(pattern)
            } else {
                mode = when (mode) {
                    PatternMode.LIVE -> PatternMode.LIVE_SETUP
                    PatternMode.STEPS -> PatternMode.STEP_SETUP
                    else -> mode
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val tapInput: ((Long) -> Unit)? = if (stepGrid && trHeldKey == null && sound != null && pattern != null && !erase) {
            { uptime ->
                val holdTicks = if (holdStep) {
                    if (holdLength == 33) pattern.lengthTicks else holdLength * SEQ_STEP
                } else null
                session.recordTap(target, sound, inputTimeNs(uptime), tapQuantize.ticks, stepVelocity, stepPitch, holdTicks)
            }
        } else null
        fun record() {
            val current = session.transport.value.playing
            mode = when {
                shift && current != null && mode == PatternMode.SELECT -> {
                    select(current)
                    if (session.enterStepRecording(current)) PatternMode.STEPS else mode
                }
                mode == PatternMode.SETUP -> {
                    val draft = pattern?.takeIf { draftSlot == target.index }
                    val started = if (realtime) session.beginRecording(target, draft)
                    else session.enterStepRecording(target, draft)
                    if (started) {
                        draftSlot = -1
                        if (realtime) PatternMode.LIVE else PatternMode.STEPS
                    } else mode
                }
                live -> {
                    session.toggleRehearsal()
                    erase = false
                    mode
                }
                current != null -> {
                    select(current)
                    if (session.beginRecording(current)) PatternMode.LIVE else mode
                }
                else -> PatternMode.DESTINATION
            }
            consumeShift()
        }
        val recordPress = if (mode == PatternMode.SELECT && shiftDownAt != null && transport.playing != null) {
            { _: Long -> record() }
        } else tapInput
        SeqKey("REC", colors, selected = mode == PatternMode.DESTINATION || live || mode == PatternMode.STEPS,
            enabled = mode == PatternMode.SELECT || mode == PatternMode.SETUP || live || tapInput != null,
            onPress = recordPress, onClick = ::record)
        SeqKey("EXIT", colors,
            enabled = mode != PatternMode.SELECT || choosingChain || transport.running || copyPressed || deletePressed,
            onClick = ::exitKey)
    }
    SeqControlRow {
        SeqKey("SHIFT", colors, selected = shift, onPress = ::pressShift, onRelease = ::releaseShift) {
            shiftLatched = !shiftLatched
        }
        if (choosingMeasures) {
            SeqKey("VALUE", colors, enabled = pattern != null && removedBars.isNotEmpty() && removedBars.size < pattern.bars) {
                pattern?.let(::applyMeasureDeletion)
            }
        } else when (mode) {
            PatternMode.EDIT -> SeqKey("VALUE", colors, selected = editMenu) { editMenu = !editMenu }
            PatternMode.COPY_CONFIRM -> SeqKey("VALUE", colors, enabled = canCopy, onClick = ::confirmTransfer)
            PatternMode.EXCHANGE -> SeqKey("VALUE", colors, enabled = canExchange, onClick = ::confirmTransfer)
            PatternMode.DELETE_CONFIRM -> SeqKey("VALUE", colors, enabled = !transport.running) { applyDelete() }
            PatternMode.QUANTIZE -> SeqKey("VALUE", colors, enabled = quantizeSounds.isNotEmpty()) {
                pattern?.let(::requestQuantize)
            }
            PatternMode.STEPS, PatternMode.SOUND -> SeqKey("VALUE", colors, selected = valueHeld || trValueDownAt != null,
                onPress = { time ->
                    trValueDownAt = time
                    trValueUsed = false
                },
                onRelease = { released ->
                    val downAt = trValueDownAt
                    trValueDownAt = null
                    if (released && downAt != null && !trValueUsed &&
                        SystemClock.uptimeMillis() - downAt < ViewConfiguration.getLongPressTimeout() &&
                        (mode == PatternMode.STEPS || mode == PatternMode.SOUND)) {
                        activateTrValue()
                    }
                },
                onClick = ::activateTrValue)
            PatternMode.SELECT -> SeqKey("VALUE", colors, selected = valueHeld || selectValueDownAt != null,
                onPress = { time ->
                    if (selectSubPadDownAt == null) selectChordUsed = false
                    selectValueDownAt = time
                },
                onRelease = { released ->
                    val downAt = selectValueDownAt
                    selectValueDownAt = null
                    finishSelectKey(downAt, released) { valueHeld = !valueHeld }
                }) { valueHeld = !valueHeld }
            else -> Unit
        }
        val tapsTempo = recordSettings || mode == PatternMode.EDIT
        SeqKey("SUB PAD", colors, selected = tapsTempo || choosingSound ||
            (mode == PatternMode.SELECT && (jump || selectSubPadDownAt != null)),
            enabled = if (tapsTempo) pattern != null && target.bank !in project.protectedBanks
                else mode == PatternMode.SELECT || mode == PatternMode.STEPS || mode == PatternMode.SOUND,
            onPress = when {
                tapsTempo -> ::tapTempo
                mode == PatternMode.STEPS -> { uptime -> pressTrKey(TrKey.SUB_PAD, uptime) }
                mode == PatternMode.SELECT -> { time ->
                    if (selectValueDownAt == null) selectChordUsed = false
                    selectSubPadDownAt = time
                }
                else -> null
            },
            onRelease = when (mode) {
                PatternMode.STEPS -> { released -> releaseTrKey(TrKey.SUB_PAD, released) }
                PatternMode.SELECT -> { released ->
                    val downAt = selectSubPadDownAt
                    selectSubPadDownAt = null
                    finishSelectKey(downAt, released) { jump = !jump }
                }
                else -> null
            }) {
            if (mode == PatternMode.SELECT) jump = !jump
            else mode = if (mode == PatternMode.SOUND) PatternMode.STEPS else PatternMode.SOUND
        }
        SeqKey("REMAIN", colors, selected = when (mode) {
            PatternMode.SETUP -> realtime
            PatternMode.STEPS -> holdStep
            PatternMode.SELECT -> remainInfo
            PatternMode.COPY_CONFIRM -> extractPads != null
            PatternMode.COPY_EXTRACT -> true
            else -> false
        }, enabled = mode == PatternMode.SETUP || mode == PatternMode.STEPS || mode == PatternMode.SELECT ||
            extracting || (mode == PatternMode.COPY_CONFIRM && extractableSounds.isNotEmpty())) {
            when (mode) {
                PatternMode.SETUP -> realtime = !realtime
                PatternMode.STEPS -> holdStep = !holdStep
                PatternMode.SELECT -> remainInfo = !remainInfo
                PatternMode.COPY_CONFIRM -> {
                    if (extractPads == null) {
                        extractPads = intArrayOf()
                        val bank = sourceAddress?.bank ?: patternBank
                        extractBank = if (extractableSounds.any { it.bank == bank }) bank
                        else extractableSounds.minOfOrNull { it.bank } ?: bank
                    }
                    mode = PatternMode.COPY_EXTRACT
                }
                PatternMode.COPY_EXTRACT -> mode = PatternMode.COPY_CONFIRM
                else -> Unit
            }
        }
        SeqKey("HOLD", colors, selected = held || choosingChain,
            enabled = mode == PatternMode.SELECT || mode == PatternMode.STEPS && sound != null,
            onPress = if (mode == PatternMode.SELECT) { uptime ->
                chainHold = true
                chainHoldAt = uptime
            } else null,
            onRelease = if (mode == PatternMode.SELECT) { released ->
                if (chainHold && released && mode == PatternMode.SELECT &&
                    SystemClock.uptimeMillis() - chainHoldAt < ViewConfiguration.getLongPressTimeout()) {
                    chainPicker = !chainPicker
                }
                chainHold = false
            } else null) {
            if (mode == PatternMode.SELECT) chainPicker = !chainPicker
            else held = !held
        }
        if (mode == PatternMode.STEPS) {
            SeqKey("PITCH/SPEED", colors, selected = chromatic) {
                chromatic = !chromatic
                if (chromatic && Math.floorMod(stepPitch, 12) !in stepScale.intervals) stepPitch = 0
            }
        }
        val copying = mode == PatternMode.COPY_FROM || mode == PatternMode.COPY_TO || mode == PatternMode.COPY_CONFIRM
        SeqKey("COPY", colors, selected = copying || exchanging || extracting || copyPressed,
            enabled = mode == PatternMode.SELECT || mode == PatternMode.COPY_FROM || mode == PatternMode.COPY_TO ||
                canCopy || canExchange, interactionSource = copyInteraction) {
            when {
                canExchange || canCopy -> confirmTransfer()
                shift && mode == PatternMode.SELECT -> {
                    consumeShift()
                    mode = PatternMode.PROTECT
                }
                mode == PatternMode.SELECT || mode == PatternMode.COPY_FROM || mode == PatternMode.COPY_TO -> {
                    sourceSlot = -1
                    destinationSlot = -1
                    extractPads = null
                    mode = PatternMode.COPY_FROM
                }
            }
        }
        val deletingSlot = mode == PatternMode.DELETE || mode == PatternMode.DELETE_CONFIRM
        val delPress: ((Long) -> Unit)? = when (mode) {
            PatternMode.EDIT -> { uptime ->
                startMeasureSelection()
                measureDeleteChordUsed = false
                measureDeleteDownAt = uptime
            }
            PatternMode.STEPS -> { uptime -> pressTrKey(TrKey.DEL, uptime) }
            else -> null
        }
        val delRelease: ((Boolean) -> Unit)? = when (mode) {
            PatternMode.EDIT -> ::releaseMeasureDelete
            PatternMode.STEPS -> { released -> releaseTrKey(TrKey.DEL, released) }
            else -> null
        }
        SeqKey("DEL", colors, selected = deletingSlot || choosingMeasures || erasingSteps || deletePressed,
            enabled = ((mode == PatternMode.SELECT || deletingSlot) && !transport.running) ||
                mode == PatternMode.STEPS || mode == PatternMode.EDIT || mode == PatternMode.EDIT_DELETE ||
                (live && take?.mode == SequencerSession.RecordMode.RECORDING), interactionSource = deleteInteraction,
            onPress = delPress, onRelease = delRelease) {
            when (mode) {
                PatternMode.LIVE, PatternMode.STEPS -> erase = !erase
                PatternMode.EDIT -> {
                    startMeasureSelection()
                    mode = PatternMode.EDIT_DELETE
                }
                PatternMode.EDIT_DELETE -> mode = PatternMode.EDIT
                PatternMode.DELETE_CONFIRM -> applyDelete()
                PatternMode.SELECT, PatternMode.DELETE -> mode = PatternMode.DELETE
                else -> Unit
            }
        }
    }
    if (mode == PatternMode.SELECT) {
        if (!choosingChain && importedAddress != null && importedAddress != target) {
            SeqControlRow {
                SeqKey("INSPECT ${importedAddress.label}", colors) { inspectImportedBin(importedAddress) }
            }
        }
        if (remainInfo && pattern != null && !choosingChain) {
            SeqPatternSounds(
                state, project, target, pattern, colors, remainLoopOnly,
                onScope = { remainLoopOnly = it },
                onAudition = { session.audition(it) },
                onLoadPatternSounds = onLoadPatternSounds,
                onOpenBankMap = { onOpenBankMap(target, it, remainLoopOnly) }
            )
        }
        if (!transport.running) SeqText("HOLD COPY OR DEL + EXIT FOR BANK", colors.dim)
        SeqControlRow {
            SeqKey("IMPORT BIN", colors, enabled = target.bank !in project.protectedBanks) {
                if (pattern == null) onImportBin(target, false)
                else confirm = SeqConfirmation("REPLACE PATTERN ${target.label} FROM BIN?") { onImportBin(target, true) }
            }
            if (pattern != null) SeqKey("EXPORT BIN", colors) { onExportBin(target) }
            SeqKey("USB BIN IN P$usbTargetProject", colors, enabled = !usbBusy && target.bank !in project.protectedBanks) {
                if (pattern == null) onImportUsbBin(target, false)
                else confirm = SeqConfirmation("REPLACE ${target.label} FROM SP-404 PRJ $usbTargetProject?") { onImportUsbBin(target, true) }
            }
            if (pattern != null) {
                SeqKey("USB BIN OUT P$usbTargetProject", colors, enabled = !usbBusy) { onExportUsbBin(target, false) }
                if (usbOccupiedSlot == target) {
                    SeqKey("OVERWRITE USB", colors, enabled = !usbBusy) {
                        confirm = SeqConfirmation("OVERWRITE ${target.label} ON SP-404 PRJ $usbTargetProject?") {
                            onExportUsbBin(target, true)
                        }
                    }
                }
            }
            if (pattern?.events?.isNotEmpty() == true) {
                SeqKey("EXPORT 404 MID", colors) { onExport(target, SeqMidi.Profile.SP404) }
                SeqKey("EXPORT MID", colors) { onExport(target, SeqMidi.Profile.STANDARD) }
                SeqKey("BOUNCE", colors) { onExportAudio(target, false) }
                SeqKey("MULTIPAD", colors) { onExportAudio(target, true) }
            }
        }
    }
    if (pattern != null && recordSettings) {
        val standby = mode == PatternMode.SETUP
        val liveSettings = mode == PatternMode.LIVE_SETUP || (standby && realtime)
        SeqText(if (liveSettings) "REC MODE REAL-TIME" else "REC MODE TR-REC", colors.accent)
        SeqAdjust("CTRL 1 · BPM", pattern.bpm.toString(), colors) { delta ->
            if (standby) draftBpm = (draftBpm + delta).coerceIn(40, 200)
            else session.editPattern(target) { it.copy(bpm = (it.bpm + delta).coerceIn(40, 200)) }
        }
        if (mode == PatternMode.STEP_SETUP) {
            SeqAdjust("CTRL 2 · TAP QUANTIZ", tapQuantize.label, colors) { delta ->
                tapQuantize = TapQuantize.entries[(tapQuantize.ordinal + delta).coerceIn(TapQuantize.entries.indices)]
            }
        }
        if (standby) {
            if (shift) SeqAdjust("CTRL 2 · TIME SIGN", "${pattern.beats}/4", colors) { delta ->
                shiftUsed = true
                draftBeats = (draftBeats + delta).coerceIn(1, 7)
            } else SeqAdjust("CTRL 2 · LENGTH", pattern.bars.toString(), colors) { delta ->
                draftBars = (draftBars + delta).coerceIn(1, 64)
            }
        }
        when {
            shift -> SeqAdjust("CTRL 3 · METRO VOL", metroVolume.toString(), colors) { delta ->
                shiftUsed = true
                session.setMetroVolume(metroVolume + delta)
            }
            !liveSettings || quantize.shuffled -> SeqAdjust("CTRL 3 · SHUFFLE", pattern.swing.toString(), colors) { delta ->
                if (standby) draftSwing = (draftSwing + delta).coerceIn(-50, 50)
                else session.editPattern(target) { it.copy(swing = (it.swing + delta).coerceIn(-50, 50)) }
            }
            quantize != SeqQuantize.OFF -> SeqAdjust("CTRL 3 · STRENGTH", "$strength%", colors) { delta ->
                strength = (strength + delta).coerceIn(0, 100)
            }
        }
        if (liveSettings) SeqAdjust("VALUE · QTZ", quantize.label, colors) { delta ->
            quantizeIndex = (quantizeIndex + delta).coerceIn(SeqQuantize.entries.indices)
        }
        if (shift) SeqKeyRow {
            SeqKey("9 CLICK", colors, selected = metronome) { session.toggleMetronome(); consumeShift() }
            if (liveSettings) SeqKey("10 COUNTIN ${countIn.label}", colors) { session.cycleCountIn(); consumeShift() }
        }
        return
    }
    if (pattern != null && mode == PatternMode.EDIT && !choosingMeasures) {
        SeqAdjust("CTRL 1 · BPM", pattern.bpm.toString(), colors) { delta ->
            session.editPattern(target) { it.copy(bpm = (it.bpm + delta).coerceIn(40, 200)) }
        }
        if (pattern.playbackBars < pattern.bars) {
            SeqAdjust("CTRL 2 · LOOP START", (pattern.loopStartBar + 1).toString(), colors) { delta ->
                session.editPattern(target) {
                    it.copy(loopStartBar = (it.loopStartBar + delta).coerceIn(0, it.bars - it.playbackBars))
                }
            }
        }
        SeqAdjust("CTRL 3 · LENGTH", pattern.playbackBars.toString(), colors) { delta ->
            session.editPattern(target) { current ->
                val choices = (SEQ_PLAYBACK_LENGTHS.filter { it <= current.bars } + current.bars + current.playbackBars)
                    .distinct().sorted()
                val index = choices.indexOf(current.playbackBars)
                val length = choices[(index + delta).coerceIn(choices.indices)]
                current.copy(loopStartBar = current.loopStartBar.coerceAtMost(current.bars - length),
                    loopBars = if (length == current.bars) 0 else length)
            }
        }
        SeqText("LOOP ${pattern.loopStartBar + 1}–${pattern.loopStartBar + pattern.playbackBars} / ${pattern.bars}", colors.accent)
        SeqLoopOverview(pattern, transport.bar.takeIf { transport.playing == target }, colors)
        if (editMenu) {
            SeqControlRow {
                SeqKey("DUPLICATE", colors, enabled = pattern.bars <= 32 && pattern.events.size <= SEQ_MAX_EVENTS / 2) {
                    session.editPattern(target) { it.duplicated() ?: it }
                    editMenu = false
                }
                SeqKey("CROP", colors, enabled = pattern.playbackBars < pattern.bars) {
                    cropPreview = SeqCropPreview(target, pattern)
                }
            }
        }
        return
    }
    if (pattern != null && choosingMeasures) {
        val first = pattern.loopStartBar
        val end = first + pattern.playbackBars
        val pageIndex = removePage.coerceIn(first / SEQ_PADS, (end - 1) / SEQ_PADS)
        SeqAdjust("VALUE · PAGE", "${pageIndex + 1}", colors) {
            measureDeleteChordUsed = true
            removePage = (pageIndex + it).coerceIn(first / SEQ_PADS, (end - 1) / SEQ_PADS)
        }
        val selectedBars = remember(removedBars) { removedBars.toSet() }
        val notesPerBar = rememberNotesPerBar(pattern)
        val notes = selectedBars.sumOf { notesPerBar.getOrElse(it) { 0 } }
        SeqText("LOOP ${first + 1}–$end · ${selectedBars.size} SELECTED · $notes NOTES", colors.accent)
        SeqLoopOverview(pattern, transport.bar.takeIf { transport.playing == target }, colors, notesPerBar, selectedBars)
        AsciiPadGrid(Modifier.fillMaxWidth()) { index, modifier, compact ->
            val measure = pageIndex * SEQ_PADS + index
            val inside = measure in first until end
            val selected = measure in selectedBars
            SeqPad(index + 1, index, if (inside) "BAR ${measure + 1}" else "", colors, modifier, compact,
                enabled = inside, highlighted = selected, filled = inside, lit = false, queued = false) {
                measureDeleteChordUsed = true
                removedBars = if (selected) removedBars.filter { it != measure }.toIntArray() else removedBars + measure
            }
        }
        if (selectedBars.size == pattern.bars) SeqText("KEEP AT LEAST ONE BAR", colors.fg)
        return
    }
    if (pattern != null && mode == PatternMode.QUANTIZE) {
        val beats = pattern.bars * pattern.beats
        val start = quantizeStart.coerceIn(0, beats - 1)
        val end = quantizeEnd.coerceIn(start + 1, beats)
        fun beatLabel(tick: Int) = "${tick / pattern.beats + 1}.${tick % pattern.beats + 1}"
        if (shift) {
            SeqAdjust("CTRL 2 · QTZ.START", beatLabel(start), colors) {
                shiftUsed = true
                quantizeStart = (start + it).coerceIn(0, end - 1)
            }
            SeqAdjust("CTRL 3 · QTZ.END", beatLabel(end - 1), colors) {
                shiftUsed = true
                quantizeEnd = (end + it).coerceIn(start + 1, beats)
            }
        } else {
            SeqAdjust("CTRL 2 · QTZ", SeqQuantize.entries[quantizeEditGrid].label, colors) {
                quantizeEditGrid = (quantizeEditGrid + it).coerceIn(1, SeqQuantize.entries.lastIndex)
            }
            SeqAdjust("CTRL 3 · STR", "$quantizeEditStrength%", colors) {
                quantizeEditStrength = (quantizeEditStrength + it).coerceIn(0, 100)
            }
        }
        val notesByPad = remember(pattern, start, end) {
            val ticks = start * SEQ_TICKS_PER_BEAT until end * SEQ_TICKS_PER_BEAT
            pattern.events.filter { pattern.startOf(it) in ticks }.groupingBy { it.sound.index }.eachCount()
        }
        val selectedNotes = quantizeSounds.sumOf { notesByPad[it] ?: 0 }
        SeqText("${beatLabel(start)}–${beatLabel(end - 1)} · ${quantizeSounds.size} PADS · $selectedNotes NOTES", colors.accent)
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            val left = size.width * start / beats
            val right = size.width * end / beats
            drawLine(colors.dim, Offset(0f, center.y), Offset(size.width, center.y), strokeWidth = 1.dp.toPx())
            drawLine(colors.accent, Offset(left, center.y), Offset(right, center.y), strokeWidth = 2.dp.toPx())
            drawLine(colors.accent, Offset(left, 0f), Offset(left, size.height), strokeWidth = 1.dp.toPx())
            drawLine(colors.accent, Offset(right, 0f), Offset(right, size.height), strokeWidth = 1.dp.toPx())
        }
        val used = remember(pattern) { pattern.events.mapTo(mutableSetOf()) { it.sound } }
        AsciiPadGrid(Modifier.fillMaxWidth()) { index, modifier, compact ->
            val address = SeqAddress(soundBank, index)
            val available = address in used
            val selected = address.index in quantizeSounds
            SeqPad(index + 1, index, state.seqSoundName(project, address) ?: if (available) address.label else "", colors,
                modifier, compact, enabled = available, highlighted = selected, filled = available, lit = false, queued = false) {
                quantizeSounds = if (selected) quantizeSounds.filter { it != address.index }.toIntArray()
                    else quantizeSounds + address.index
            }
        }
        return
    }
    if (pattern != null && mode == PatternMode.MICROSCOPE && sound != null) {
        val items = remember(pattern, sound, microscopeTick) { pattern.microscopeNotesAt(sound, microscopeTick) }
        val itemIndex = microscopeItem.coerceAtMost(items.lastIndex)
        val note = items.getOrNull(itemIndex)
        if (note == null) {
            SeqText("NO NOTE", colors.dim)
        } else {
            SeqMicroscope(pattern, note, itemIndex, items.size, colors,
                onItem = { microscopeItem = (itemIndex + it).coerceIn(items.indices) },
                onEdit = { edited ->
                    if (session.editNote(target, note, edited) && edited != null) {
                        if (edited.pitch != note.pitch || edited.velocity != note.velocity) {
                            session.audition(edited.sound, edited.velocity)
                        }
                        val position = pattern.startOf(edited)
                        if (position != pattern.startOf(note)) {
                            microscopeTick = position / SEQ_STEP * SEQ_STEP
                            val revised = session.project.value?.patterns?.get(target)
                            microscopeItem = revised?.microscopeNotesAt(edited.sound, microscopeTick)
                                .orEmpty().indexOf(edited).coerceAtLeast(0)
                            bar = position / pattern.barTicks
                            page = (position % pattern.barTicks) / (SEQ_STEP * SEQ_PADS)
                        }
                    }
                })
        }
        return
    }
    if (choosingSound || live) {
        if (mode == PatternMode.STEPS) {
            SeqSoundBankKeys(project, soundBank, { bank ->
                trKeyUsed = true
                onSoundBank(bank)
            }, colors)
        }
        SeqCollectorBanks(state, project, soundBank, colors) { collector ->
            if (choosingSound) {
                trKeyUsed = true
                onCollectorBank(collector) {
                    if (mode == PatternMode.SOUND || mode == PatternMode.STEPS) mode = PatternMode.SOUND
                }
            } else {
                onCollectorBank(collector, null)
            }
        }
    }
    if (pattern != null && stepGrid) {
        if (erasingSteps) {
            fun eraseCurrentBar(pad: SeqAddress?) {
                trKeyUsed = true
                session.eraseBar(target, editingBar, pad)
                erase = false
            }
            fun onErasePress(pad: SeqAddress?): ((Long) -> Unit)? {
                if (trHeldKey != TrKey.DEL) return null
                return { eraseCurrentBar(pad) }
            }

            val notesBySound = remember(pattern, editingBar) {
                pattern.events.asSequence()
                    .filter { pattern.startOf(it) / pattern.barTicks == editingBar }
                    .groupingBy { it.sound }.eachCount()
            }
            val selectedNotes = sound?.let { notesBySound[it] ?: 0 }
            SeqKeyRow {
                SeqKey("A/F", colors, enabled = sound != null, onPress = onErasePress(sound)) {
                    sound?.let(::eraseCurrentBar)
                }
                SeqKey("B/G", colors, onPress = onErasePress(null)) { eraseCurrentBar(null) }
            }
            val selected = selectedNotes?.let { " · A/F $it" }.orEmpty()
            SeqText("BAR ${editingBar + 1}$selected · B/G ${notesBySound.values.sum()} NOTES", colors.accent)
        }
        if (shift) {
            SeqAdjust("CTRL 1 · BPM", pattern.bpm.toString(), colors) { delta ->
                shiftUsed = true
                session.editPattern(target) { it.copy(bpm = (it.bpm + delta).coerceIn(40, 200)) }
            }
            SeqAdjust("CTRL 2 · SHUFFLE", pattern.swing.toString(), colors) { delta ->
                shiftUsed = true
                session.editPattern(target) { it.copy(swing = (it.swing + delta).coerceIn(-50, 50)) }
            }
            SeqAdjust("CTRL 3 · START", "$startPercent%", colors) { delta ->
                shiftUsed = true
                startPercent = (startPercent + delta).coerceIn(-50, 99)
            }
        } else {
            if (holdStep) SeqAdjust("CTRL 1 · HOLD STEP", if (holdLength == 33) "LAST" else holdLength.toString(), colors) {
                holdLength = (holdLength + it).coerceIn(1, 33)
            } else if (startPercent == 0) {
                val mask = (0 until substep.divisions).joinToString("") { if (substep.isActive(it)) "●" else "·" }
                SeqAdjust("CTRL 1 · SUBSTEP", "${substep.label} $mask", colors) {
                    substepIndex = (substepIndex + it).coerceIn(SeqSubstep.values.indices)
                }
            }
            if (chromatic) {
                SeqAdjust("VALUE · ${stepScale.label}", stepPitch.toString(), colors) { direction ->
                    val pitches = (-12..12).filter { Math.floorMod(it, 12) in stepScale.intervals }
                    val next = if (direction > 0) pitches.firstOrNull { it > stepPitch }
                        else pitches.lastOrNull { it < stepPitch }
                    if (next != null) stepPitch = next
                }
            } else {
                SeqAdjust("CTRL 2 · PITCH", stepPitch.toString(), colors) { stepPitch = (stepPitch + it).coerceIn(-12, 12) }
            }
            SeqAdjust("CTRL 3 · VELOCITY", stepVelocity.toString(), colors, coarseStep = 10) { stepVelocity = (stepVelocity + it).coerceIn(1, 127) }
        }
        SeqKeyRow {
            SeqKey("VALUE −", colors, enabled = editingBar > 0) { bar = editingBar - 1 }
            SeqKey("VALUE +", colors, enabled = editingBar + 1 < pattern.bars) { bar = editingBar + 1 }
            if (lastPage > 0) {
                SeqKey("STEPS ${editingPage + 1}/2", colors) { page = 1 - editingPage }
            }
        }
    }
    if (isEditing && !live && mode != PatternMode.STEPS && mode != PatternMode.SOUND) return

    val usePlayedSteps = openingMicroscope || erasingSteps
    val notesByStep = remember(pattern, sound, editingBar, editingPage, usePlayedSteps) {
        if (pattern == null || sound == null) return@remember emptyMap<Int, Int>()
        val barStart = pattern.barTicks * editingBar
        val pageStart = barStart + editingPage * SEQ_PADS * SEQ_STEP
        val pageEnd = minOf(barStart + pattern.barTicks, pageStart + SEQ_PADS * SEQ_STEP)
        pattern.events.asSequence()
            .filter { it.sound == sound }
            .map { if (usePlayedSteps) pattern.startOf(it) else it.tick }
            .filter { it in pageStart until pageEnd }
            .groupingBy { (it - pageStart) / SEQ_STEP }.eachCount()
    }
    val referencedSounds: Set<SeqAddress> = remember(pattern, choosingSound, erasingLive) {
        when {
            choosingSound -> pattern?.events.orEmpty().mapTo(mutableSetOf()) { it.sound }
            erasingLive -> pattern?.usedSoundPads(loopOnly = true).orEmpty().values.flatten().toSet()
            else -> emptySet()
        }
    }
    val showTies = stepGrid && !usePlayedSteps
    val tiedSteps: Set<Int> = remember(pattern, sound, editingBar, editingPage, showTies) {
        if (pattern == null || sound == null || !showTies) {
            emptySet()
        } else {
            val inLoop = editingBar in pattern.loopStartBar until pattern.loopStartBar + pattern.playbackBars
            val track = pattern.copy(events = pattern.events.filter { it.sound == sound })
            val notes = if (inLoop) track.loopTimeline() else track.timeline()
            val origin = if (inLoop) pattern.loopStartTick else 0
            val first = pattern.barTicks * editingBar + editingPage * SEQ_PADS * SEQ_STEP - origin
            val visibleSteps = minOf(SEQ_PADS, pattern.stepsPerBar - editingPage * SEQ_PADS)
            val end = first + visibleSteps * SEQ_STEP
            val gates = notes.filter { it.event.gate && it.end > first && it.start < end }
            (0 until visibleSteps).filterTo(mutableSetOf()) { pad ->
                val tick = first + pad * SEQ_STEP
                gates.any { it.start < tick && it.end > tick }
            }
        }
    }
    AsciiPadGrid(Modifier.fillMaxWidth()) { pad, cellModifier, compact ->
        val isSound = choosingSound || live || extracting
        val bank = if (extracting) extractBank else if (isSound) soundBank else patternBank
        val address = SeqAddress(bank, pad)
        val step = editingPage * SEQ_PADS + pad
        val filled = when {
            choosingChain -> project.chains[pad]?.slots?.isNotEmpty() == true
            extracting -> address in extractableSounds
            isSound -> state.seqSoundName(project, address) != null || address in referencedSounds
            else -> address in project.patterns
        }
        val exchangeShortcut = pad == 4 && shift && mode == PatternMode.SELECT && !transport.running
        val clickShortcut = pad == 8 && shift && (live || mode == PatternMode.SELECT || stepGrid && !openingMicroscope)
        val countShortcut = pad == 9 && shift && (live || mode == PatternMode.SELECT)
        val tempoShortcut = pad == 10 && shift && mode == PatternMode.SELECT
        val canTapTempo = pattern != null && target.bank !in project.protectedBanks
        val enabled = when (mode) {
            PatternMode.STEPS -> if (choosingSound) filled else pattern != null && sound != null && step < pattern.stepsPerBar
            PatternMode.COPY_FROM -> filled
            PatternMode.DELETE, PatternMode.DELETE_CONFIRM, PatternMode.EDIT_CHOOSE -> filled && !bankProtected
            PatternMode.DESTINATION -> !filled && !bankProtected
            PatternMode.COPY_TO, PatternMode.COPY_CONFIRM -> !bankProtected && address != sourceAddress
            PatternMode.EXCHANGE -> !bankProtected && address != sourceAddress &&
                (sourceAddress == null || sourceAddress in project.patterns || filled)
            PatternMode.SOUND, PatternMode.LIVE, PatternMode.COPY_EXTRACT -> filled
            else -> true
        }
        val playhead = stepGrid && transport.playing == target &&
            transport.bar == editingBar && transport.step == step
        val liveSlot = mode == PatternMode.SELECT && transport.playing == address
        val nextSlot = mode == PatternMode.SELECT && transport.queued == address && !liveSlot
        val shortcut = !choosingChain && (exchangeShortcut || clickShortcut || countShortcut || tempoShortcut)
        val pressingSelectKey = mode == PatternMode.SELECT && !choosingChain && !shortcut &&
            (selectValueDownAt != null || selectSubPadDownAt != null || shiftDownAt != null)
        val stepNotes = if (stepGrid) notesByStep[pad] ?: 0 else 0
        val activeStep = stepNotes > 0
        val recordDestination = mode == PatternMode.DESTINATION && enabled
        val selected = when {
            shortcut || choosingChain -> false
            stepGrid -> activeStep
            extracting -> filled && extractPads?.contains(address.index) == true
            isSound -> filled && address == sound
            exchanging -> address == sourceAddress || address == destinationAddress
            mode == PatternMode.COPY_CONFIRM -> address == destinationAddress
            else -> filled && address == target
        }
        val label = when {
            choosingChain -> project.chains[pad]?.slots?.size?.takeIf { it > 0 }?.let { "$it PATTERNS" } ?: "[EMPTY]"
            exchangeShortcut -> "EXCHANGE"
            clickShortcut -> "CLICK"
            countShortcut -> "COUNTIN"
            tempoShortcut -> "TAP TEMPO"
            liveSlot -> "[PLAY]"
            nextSlot -> "[NEXT]"
            stepGrid -> when {
                stepNotes > 1 -> "[$stepNotes NOTES]"
                activeStep -> "[ON]"
                enabled && pad in tiedSteps -> "[TIE]"
                enabled -> "[OFF]"
                else -> ""
            }
            extracting -> if (filled) state.seqSoundName(project, address)?.uppercase() ?: address.label else ""
            isSound -> state.seqSoundName(project, address)?.uppercase() ?: if (filled) "[UNLOADED]" else "[EMPTY]"
            recordDestination -> "[REC]"
            filled -> "${project.patterns.getValue(address).bpm} BPM"
            else -> "[EMPTY]"
        }
        fun openMicroscopeAtStep() {
            val current = pattern ?: return
            trKeyUsed = true
            if (!activeStep) return
            microscopeTick = editingBar * current.barTicks + step * SEQ_STEP
            microscopeItem = 0
            microscopeReady = false
            mode = PatternMode.MICROSCOPE
        }

        fun applyShortcut() {
            when {
                exchangeShortcut -> {
                    sourceSlot = -1
                    destinationSlot = -1
                    valueHeld = false
                    jump = false
                    remainInfo = false
                    mode = PatternMode.EXCHANGE
                }
                clickShortcut -> session.toggleMetronome()
                countShortcut -> session.cycleCountIn()
                tempoShortcut -> mode = PatternMode.TAP_TEMPO
            }
            consumeShift()
        }

        SeqPad(
            number = if (stepGrid && !shortcut) step + 1 else pad + 1,
            paletteIndex = pad,
            label = label,
            colors = colors,
            modifier = cellModifier,
            compact = compact,
            enabled = if (tempoShortcut && !choosingChain) canTapTempo else enabled || shortcut,
            highlighted = selected,
            filled = if (stepGrid) activeStep || pad in tiedSteps || shortcut
                else filled || recordDestination || shortcut,
            lit = playhead || liveSlot || (clickShortcut && metronome),
            queued = nextSlot,
            strike = when {
                choosingSound && (trHeldKey == TrKey.SUB_PAD || trValueDownAt != null) -> { _, _ -> selectTrSound(address) }
                stepGrid && trHeldKey == TrKey.PATTERN_EDIT && !erasingSteps -> { _, _ -> openMicroscopeAtStep() }
                shortcut && shiftDownAt != null -> { _, _ -> applyShortcut() }
                pressingSelectKey -> { _, _ -> selectPatternPad(address, filled) }
                live && !shortcut && !erase -> { time, velocity ->
                    session.strike(address, time, velocity, quantize, strength)
                }
                else -> null
            },
            beginErase = if (erasingLive && !shortcut) { first ->
                session.beginErase(address, first)
            } else null,
            inputKey = if (live || choosingSound) address else null
        ) {
            if (choosingChain) {
                if (transport.running) session.stop()
                chainIndex = pad
                loadChain(pad)
                chainPicker = false
                chainHold = false
                consumeShift()
                valueHeld = false
                jump = false
                remainInfo = false
                mode = PatternMode.CHAIN
                return@SeqPad
            }
            if (shortcut) {
                applyShortcut()
                return@SeqPad
            }
            if (choosingSound) {
                selectTrSound(address)
                return@SeqPad
            }
            when (mode) {
                PatternMode.SELECT -> selectPatternPad(address, filled)
                PatternMode.DESTINATION -> {
                    select(address)
                    draftSlot = address.index
                    val initial = SeqPattern()
                    draftBpm = initial.bpm
                    draftSwing = initial.swing
                    draftBeats = initial.beats
                    draftBars = initial.bars
                    mode = PatternMode.SETUP
                }
                PatternMode.STEPS -> {
                    if (erasingSteps) return@SeqPad
                    val edited = pattern ?: return@SeqPad
                    val selected = sound ?: return@SeqPad
                    val tick = editingBar * edited.barTicks + step * SEQ_STEP
                    if (openingMicroscope) {
                        openMicroscopeAtStep()
                    } else {
                        val duration = when {
                            !holdStep -> SEQ_STEP
                            holdLength == 33 -> edited.lengthTicks
                            else -> holdLength * SEQ_STEP
                        }
                        session.toggleStep(target, selected, tick, duration, stepVelocity, stepPitch,
                            startPercent, substep, holdStep)
                    }
                }
                PatternMode.SOUND -> Unit
                PatternMode.COPY_FROM -> {
                    sourceSlot = address.index
                    destinationSlot = -1
                    extractPads = null
                    mode = PatternMode.COPY_TO
                }
                PatternMode.COPY_TO, PatternMode.COPY_CONFIRM -> {
                    destinationSlot = address.index
                    mode = PatternMode.COPY_CONFIRM
                }
                PatternMode.COPY_EXTRACT -> {
                    val pads = extractPads ?: return@SeqPad
                    extractPads = if (address.index in pads) pads.filterNot { it == address.index }.toIntArray()
                    else pads + address.index
                }
                PatternMode.EXCHANGE -> {
                    if (sourceSlot < 0) sourceSlot = address.index else destinationSlot = address.index
                }
                PatternMode.DELETE, PatternMode.DELETE_CONFIRM -> {
                    select(address)
                    mode = PatternMode.DELETE_CONFIRM
                }
                PatternMode.EDIT_CHOOSE -> { select(address); mode = PatternMode.EDIT }
                PatternMode.SETUP, PatternMode.LIVE_SETUP, PatternMode.STEP_SETUP, PatternMode.PROTECT,
                PatternMode.TAP_TEMPO, PatternMode.CHAIN,
                PatternMode.COPY_BANK_SOURCE, PatternMode.COPY_BANK_DESTINATION, PatternMode.DELETE_BANK,
                PatternMode.LIVE, PatternMode.MICROSCOPE, PatternMode.EDIT, PatternMode.EDIT_DELETE, PatternMode.QUANTIZE -> Unit
            }
        }
    }
}

@Composable
private fun SeqCropDialog(
    preview: SeqCropPreview, colors: SeqColors, onConfirm: () -> Unit, dismiss: () -> Unit
) {
    val pattern = preview.pattern
    val keep = pattern.loopStartBar until pattern.loopStartBar + pattern.playbackBars
    val removed = remember(pattern.bars, keep) { (0 until pattern.bars).filterNot { it in keep }.toSet() }
    val notesPerBar = rememberNotesPerBar(pattern)
    val lostNotes = removed.sumOf { notesPerBar[it] }
    SeqConfirmDialog(
        SeqConfirmation("CROP ${preview.address.label} · KEEP BARS ${keep.first + 1}–${keep.last + 1}?", onConfirm),
        colors,
        details = {
            SeqLoopOverview(pattern, playingBar = null, colors = colors, notesPerBar = notesPerBar, removedBars = removed)
            SeqText("REMOVE ${removed.size} BARS · $lostNotes NOTE STARTS OUTSIDE LOOP", colors.accent)
        },
        dismiss = dismiss
    )
}

@Composable
private fun rememberNotesPerBar(pattern: SeqPattern): IntArray =
    remember(pattern.events, pattern.swing, pattern.beats, pattern.bars) {
        IntArray(pattern.bars).also { counts ->
            for (event in pattern.events) counts[pattern.startOf(event) / pattern.barTicks]++
        }
    }

@Composable
private fun SeqLoopOverview(
    pattern: SeqPattern,
    playingBar: Int?,
    colors: SeqColors,
    notesPerBar: IntArray = rememberNotesPerBar(pattern),
    removedBars: Set<Int> = emptySet()
) {
    val loop = pattern.loopStartBar until pattern.loopStartBar + pattern.playbackBars
    Canvas(
        Modifier.fillMaxWidth().height(22.dp).semantics {
            val selection = if (removedBars.isEmpty()) "" else " ${removedBars.size} bars selected for deletion."
            contentDescription = "Pattern overview. ${pattern.bars} bars. Loop from bar ${loop.first + 1} to ${loop.last + 1}.$selection"
        }
    ) {
        val width = size.width / pattern.bars
        val gap = minOf(2.dp.toPx(), width * 0.22f)
        val top = size.height * 0.35f
        for (bar in notesPerBar.indices) {
            val left = width * bar
            val innerWidth = width - gap
            val removed = bar in removedBars
            val color = if (bar in loop) colors.accent else colors.dim
            val fill = if (removed) colors.fg else color.copy(alpha = 0.3f)
            drawRect(fill, topLeft = Offset(left, top), size = Size(innerWidth, size.height - top))
            if (notesPerBar[bar] > 0) {
                drawRect(if (removed) colors.bg else color,
                    topLeft = Offset(left + innerWidth * 0.25f, size.height * 0.53f),
                    size = Size(innerWidth * 0.5f, size.height * 0.29f))
            }
            if (bar == playingBar) {
                drawRect(colors.fg, topLeft = Offset(left, 0f), size = Size(innerWidth, top - 1.dp.toPx()))
            }
        }
    }
}

@Composable
private fun SeqPatternSounds(
    state: GeneratorUiState, project: SeqProject, target: SeqAddress, pattern: SeqPattern, colors: SeqColors,
    loopOnly: Boolean, onScope: (Boolean) -> Unit, onAudition: (SeqAddress) -> Unit,
    onLoadPatternSounds: (Map<Int, Set<Int>>) -> Unit, onOpenBankMap: (Int) -> Unit
) {
    var auditionBank by rememberSaveable(target.index) { mutableIntStateOf(-1) }
    val padsByBank = remember(pattern, loopOnly) { pattern.usedSoundPads(loopOnly) }
    val onDiskBySoundBank = padsByBank.mapValues { (bank, pads) ->
        val slots = state.collectorBanks.getOrNull(project.collectorBank(bank))
        pads.filter { slots?.getOrNull(it.pad)?.collectorMemoryDeferred == true }
    }
    val onDiskByCollector = onDiskBySoundBank.values.flatten()
        .groupBy { project.collectorBank(it.bank) }
        .mapValues { (_, pads) -> pads.map { it.pad }.toSet() }
    SeqControlRow {
        SeqText("PATTERN SOUNDS", colors.accent)
        SeqKey("LOOP", colors, selected = loopOnly) { onScope(true) }
        SeqKey("FULL", colors, selected = !loopOnly) { onScope(false) }
        if (onDiskBySoundBank.count { it.value.isNotEmpty() } > 1) {
            SeqKey("LOAD ALL", colors) { onLoadPatternSounds(onDiskByCollector) }
        }
    }
    if (padsByBank.isEmpty()) {
        SeqText(if (loopOnly) "NO NOTES IN LOOP" else "NO NOTES IN PATTERN", colors.dim)
    }
    for ((bank, pads) in padsByBank) {
        val collector = project.collectorBank(bank)
        val slots = state.collectorBanks.getOrNull(collector)
        val onDisk = onDiskBySoundBank.getValue(bank)
        val unavailable = pads.filter { slots?.getOrNull(it.pad)?.hasSeqSound() != true }
        val (unreadable, missing) = unavailable.partition { slots?.getOrNull(it.pad)?.collectorRecovery != null }
        SeqControlRow {
            SeqKey("${'A' + bank} → B${collector + 1}", colors) { onOpenBankMap(bank) }
            SeqText("${pads.size - unavailable.size - onDisk.size}/${pads.size} LOADED", colors.fg)
            SeqKey("AUDITION", colors, selected = auditionBank == bank) {
                auditionBank = if (auditionBank == bank) -1 else bank
            }
        }
        if (onDisk.isNotEmpty()) {
            SeqControlRow {
                SeqKey("LOAD", colors) { onLoadPatternSounds(mapOf(collector to onDisk.map { it.pad }.toSet())) }
                SeqText("ON DISK ${onDisk.joinToString(" ") { it.label }}", colors.dim)
            }
        }
        if (missing.isNotEmpty()) {
            SeqText("MISSING ${missing.joinToString(" ") { it.label }}", colors.accent)
        }
        if (unreadable.isNotEmpty()) {
            SeqText("UNREADABLE ${unreadable.joinToString(" ") { it.label }}", colors.accent)
        }
        if (auditionBank == bank) {
            SeqSoundAuditionGrid(project, bank, slots.orEmpty(), pads.map { it.pad }, colors, onAudition)
        }
    }
}

@Composable
private fun SeqSoundAuditionGrid(
    project: SeqProject, bank: Int, slots: List<PadSlotUi>, requiredPads: List<Int>?,
    colors: SeqColors, onAudition: (SeqAddress) -> Unit
) {
    AsciiPadGrid(Modifier.fillMaxWidth()) { index, modifier, compact ->
        val address = SeqAddress(bank, index)
        val used = requiredPads == null || index in requiredPads
        val slot = slots.getOrNull(index)
        val name = slot?.takeIf { used && !it.isEmptyCollectorSlot() }?.kitPad?.name
        val muted = name != null && project.levelFor(address) == 0
        val label = when {
            !used -> "[UNUSED]"
            muted -> "[MUTE]\n$name"
            name != null -> name
            slot?.collectorMemoryDeferred == true -> "[ON DISK]"
            slot?.collectorRecovery != null -> "[UNREADABLE]"
            requiredPads == null -> "[EMPTY]"
            else -> "[MISSING]"
        }
        SeqPad(index + 1, index, label, colors, modifier, compact,
            enabled = name != null && !muted, highlighted = false, filled = name != null,
            lit = false, queued = false) { onAudition(address) }
    }
}

private fun SeqPattern.usedSoundPads(loopOnly: Boolean): Map<Int, List<SeqAddress>> {
    val loop = loopStartTick until loopStartTick + loopLengthTicks
    return events.asSequence()
        .filter { it.velocity > 0 && (!loopOnly || startOf(it) in loop) }
        .map { it.sound }.distinct().sortedBy { it.index }.groupBy { it.bank }
}

private fun PadSlotUi.hasSeqSound(): Boolean = collectorMemoryDeferred || !isEmptyCollectorSlot()

@Composable
private fun SeqMixer(
    state: GeneratorUiState,
    project: SeqProject,
    session: SequencerSession,
    bank: Int,
    onBank: (Int) -> Unit,
    colors: SeqColors,
    onCollectorBank: (Int) -> Unit,
    onAssignBank: (Int, Int) -> Unit,
    onLoadPatternSounds: (Map<Int, Set<Int>>) -> Unit,
    mappingBank: Int,
    mappingPattern: SeqAddress?,
    mappingLoopOnly: Boolean,
    mappingExportSounds: List<SeqAddress>?,
    onMappingBank: (Int) -> Unit,
    onCloseBankMap: () -> Unit
) {
    DisposableEffect(session, bank) {
        onDispose(session::restoreMix)
    }
    var shift by rememberSaveable { mutableStateOf(false) }
    var reverse by rememberSaveable { mutableStateOf(false) }
    var padMuteMode by rememberSaveable { mutableStateOf(false) }
    BackHandler(mappingBank >= 0, onBack = onCloseBankMap)
    if (mappingBank >= 0) {
        val pattern = mappingPattern?.let { project.patterns[it] }
        val requiredPads = remember(pattern, mappingBank, mappingLoopOnly, mappingExportSounds) {
            val addresses = mappingExportSounds?.filter { it.bank == mappingBank }
                ?: pattern?.usedSoundPads(mappingLoopOnly)?.get(mappingBank).orEmpty()
            addresses.map { it.pad }
        }
        val title = when {
            mappingExportSounds != null -> "BANK MAP · AUDIO EXPORT"
            mappingPattern != null -> "BANK MAP · ${mappingPattern.label} · ${if (mappingLoopOnly) "LOOP" else "FULL"}"
            else -> "BANK MAP"
        }
        SeqText(title, colors.accent)
        SeqControlRow {
            for (letter in 0 until SEQ_BANKS) {
                val source = project.collectorBank(letter)
                SeqKey("${'A' + letter} → B${source + 1}", colors, selected = letter == mappingBank) {
                    onMappingBank(letter)
                }
            }
        }
        val collector = project.collectorBank(mappingBank)
        val stateLabel = if (collector in state.collectorBanks.indices) "" else " · BANK UNAVAILABLE"
        SeqText("ASSIGNED ${'A' + mappingBank} → [PADS] B${collector + 1}$stateLabel", colors.fg)

        var candidateBank by rememberSaveable(mappingBank) { mutableIntStateOf(-1) }
        var audition by rememberSaveable(mappingBank) { mutableStateOf(false) }
        val candidate = candidateBank.takeIf { it in state.collectorBanks.indices } ?: collector
        val candidateSlots = state.collectorBanks.getOrNull(candidate)
        val auditionPads = requiredPads.takeIf { it.isNotEmpty() }
        val onDisk = candidateSlots.orEmpty().filter {
            it.collectorMemoryDeferred && (auditionPads == null || it.index in auditionPads)
        }.map { it.index }.toSet()
        if (requiredPads.isNotEmpty()) {
            SeqText("REQUIRED PADS ${requiredPads.joinToString(" ") { SeqAddress(mappingBank, it).label }}", colors.fg)
            SeqText("MATCHING PADS PER BANK (INCLUDES ON DISK)", colors.dim)
        }
        SeqCollectorBanks(state, project, mappingBank, colors, requiredPads = requiredPads, selectedCollector = candidate) {
            candidateBank = it
        }
        if (candidateSlots != null) {
            SeqText("PREVIEW [PADS] B${candidate + 1}", colors.accent)
        }
        SeqControlRow {
            SeqKey("AUDITION", colors, selected = audition && candidateSlots != null, enabled = candidateSlots != null) {
                audition = !audition
            }
            if (onDisk.isNotEmpty()) {
                SeqKey("LOAD", colors) { onLoadPatternSounds(mapOf(candidate to onDisk)) }
            }
            SeqKey("ASSIGN", colors, enabled = candidateSlots != null && candidate != collector) {
                onAssignBank(mappingBank, candidate)
            }
            SeqKey("RESET", colors, enabled = collector != mappingBank) { onAssignBank(mappingBank, mappingBank) }
            val exitLabel = when {
                mappingExportSounds != null -> "BACK TO EXPORT"
                mappingPattern != null -> "BACK TO PAT"
                else -> "EXIT"
            }
            SeqKey(exitLabel, colors, onClick = onCloseBankMap)
        }
        if (audition && candidateSlots != null) {
            SeqSoundAuditionGrid(project, mappingBank, candidateSlots, auditionPads, colors) {
                session.audition(it, collectorOverride = candidate)
            }
        }
        return
    }

    SeqSoundBankKeys(project, bank, onBank, colors)
    SeqCollectorBanks(state, project, bank, colors, onCollector = onCollectorBank)
    SeqKeyRow {
        SeqKey("SHIFT", colors, selected = shift) {
            shift = !shift
            if (!shift) { reverse = false; padMuteMode = false }
        }
        SeqKey("REVERSE", colors, selected = reverse, enabled = shift) { reverse = !reverse }
        SeqKey("REMAIN", colors, selected = padMuteMode, enabled = shift && reverse) {
            padMuteMode = !padMuteMode
        }
        SeqKey("EXIT", colors, enabled = shift || reverse || padMuteMode) {
            shift = false; reverse = false; padMuteMode = false
        }
        SeqKey("BANK MAP", colors) { onMappingBank(bank) }
    }
    repeat(SEQ_PADS) { index ->
        val address = SeqAddress(bank, index)
        val name = state.seqSoundName(project, address)
        val settings = project.mix[address] ?: SeqMix()
        var level by remember(address, settings.level) { mutableFloatStateOf(settings.level.toFloat()) }
        var pan by remember(address, settings.pan) { mutableFloatStateOf(settings.pan.toFloat()) }
        Row(
            Modifier.fillMaxWidth().border(1.dp, colors.dim).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier.weight(1f).clickable(enabled = name != null || settings.muted) {
                    if (shift && reverse) {
                        session.updateMix(address) { it.copy(muted = !it.muted) }
                        if (!padMuteMode) { shift = false; reverse = false }
                    } else session.audition(address)
                }.padding(4.dp)
            ) {
                SeqText(address.label, colors.accent)
                SeqText(name ?: "EMPTY", if (name == null) colors.dim else colors.fg, maxLines = 1)
                if (settings.muted) SeqText("MUTE", colors.accent)
            }
            Column(Modifier.weight(1.6f)) {
                SeqFader("VOLUME", level, 0f..127f, colors, name != null,
                    onChange = {
                        level = it
                        session.previewMix(address) { it.copy(level = level.roundToInt(), pan = pan.roundToInt()) }
                    },
                    onFinish = { session.updateMix(address) { it.copy(level = level.roundToInt()) } })
                SeqFader("PAN", pan, -50f..50f, colors, name != null,
                    onChange = {
                        pan = it
                        session.previewMix(address) { it.copy(level = level.roundToInt(), pan = pan.roundToInt()) }
                    },
                    onFinish = { session.updateMix(address) { it.copy(pan = pan.roundToInt()) } })
            }
        }
    }
}

@Composable
private fun SeqFader(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    colors: SeqColors,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    onFinish: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SeqText(label, colors.fg)
        Slider(value, onChange, Modifier.weight(1f), enabled = enabled, valueRange = range,
            onValueChangeFinished = onFinish,
            colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent))
        SeqText(value.roundToInt().toString().padStart(4, ' '), colors.fg)
    }
}

@Composable
internal fun SeqAdjust(
    label: String,
    value: String,
    colors: SeqColors,
    coarseStep: Int = 0,
    onAdjust: (Int) -> Unit
) {
    SeqKeyRow {
        SeqText("$label  $value", colors.fg)
        if (coarseStep > 0) SeqKey("−$coarseStep", colors) { onAdjust(-coarseStep) }
        SeqRepeatKey("−", colors) { onAdjust(-1) }
        SeqRepeatKey("+", colors) { onAdjust(1) }
        if (coarseStep > 0) SeqKey("+$coarseStep", colors) { onAdjust(coarseStep) }
    }
}

@Composable
private fun SeqRepeatKey(label: String, colors: SeqColors, onStep: () -> Unit) {
    val latestStep by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    Text(
        text = "[$label]",
        color = colors.fg,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .border(1.dp, colors.dim)
            .background(colors.bg)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        latestStep()
                        val job = scope.launch {
                            delay(340)
                            while (true) {
                                latestStep()
                                delay(85)
                            }
                        }
                        try {
                            tryAwaitRelease()
                        } finally {
                            job.cancel()
                        }
                    }
                )
            }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

private fun SeqPattern.microscopeNotesAt(sound: SeqAddress, stepTick: Int): List<SeqEvent> =
    events.filter { it.sound == sound && startOf(it) in stepTick until stepTick + SEQ_STEP }
        .sortedBy(::startOf)

@Composable
private fun SeqMicroscope(
    pattern: SeqPattern,
    note: SeqEvent,
    index: Int,
    size: Int,
    colors: SeqColors,
    onItem: (Int) -> Unit,
    onEdit: (SeqEvent?) -> Unit
) {
    val position = pattern.startOf(note)
    val bar = position / pattern.barTicks + 1
    val step = (position % pattern.barTicks) / SEQ_STEP + 1
    SeqText("${note.sound.label} · BAR $bar · STEP $step", colors.accent)
    if (size > 1) SeqAdjust("CTRL 1 · ITEM", "${index + 1}/$size", colors, onAdjust = onItem)
    SeqAdjust("CTRL 2 · PITCH", note.pitch.toString(), colors) {
        onEdit(note.copy(pitch = (note.pitch + it).coerceIn(-12, 12)))
    }
    SeqAdjust("CTRL 3 · VELOCITY", note.velocity.toString(), colors, coarseStep = 10) {
        onEdit(note.copy(velocity = (note.velocity + it).coerceIn(1, 127)))
    }
    SeqAdjust("VALUE · POSITION", position.toString(), colors, coarseStep = 15) {
        val moved = (position + it).coerceIn(0, pattern.lengthTicks - 1)
        onEdit(pattern.moveEvent(note, moved))
    }
    SeqKey("DEL", colors) { onEdit(null) }
}

private fun SeqProject.soundBankForCollector(collector: Int, preferred: Int): Int? =
    if (collectorBank(preferred) == collector) preferred
    else (0 until SEQ_BANKS).firstOrNull { collectorBank(it) == collector }

@Composable
private fun SeqCollectorBanks(
    state: GeneratorUiState, project: SeqProject, soundBank: Int, colors: SeqColors,
    mappedOnly: Boolean = false, requiredPads: List<Int> = emptyList(),
    selectedCollector: Int = project.collectorBank(soundBank), onCollector: (Int) -> Unit
) {
    val indices = remember(state.collectorBanks.size, project.soundBanks, mappedOnly) {
        val existing = state.collectorBanks.indices
        if (!mappedOnly) existing.toList()
        else (0 until SEQ_BANKS).map(project::collectorBank).filter { it in existing }.distinct().sorted()
    }
    if (indices.isEmpty()) return
    val currentItem = indices.indexOf(selectedCollector)
    val scroll = rememberLazyListState(currentItem.coerceAtLeast(0))
    LaunchedEffect(currentItem) {
        if (currentItem >= 0 && scroll.layoutInfo.visibleItemsInfo.none { it.index == currentItem }) {
            scroll.scrollToItem(currentItem)
        }
    }
    LazyRow(Modifier.fillMaxWidth(), state = scroll, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        items(indices, key = { it }) { index ->
            val slots = state.collectorBanks[index]
            val coverage = if (requiredPads.isEmpty()) {
                "${slots.count { it.hasSeqSound() }.toString().padStart(2, '0')}/16"
            } else {
                "${requiredPads.count { slots.getOrNull(it)?.hasSeqSound() == true }}/${requiredPads.size}"
            }
            SeqKey("B${index + 1} $coverage", colors, selected = index == selectedCollector) { onCollector(index) }
        }
    }
}

@Composable
private fun SeqSoundBankKeys(project: SeqProject, selected: Int, onBank: (Int) -> Unit, colors: SeqColors) {
    SeqBankKeys("SOUNDS · B${project.collectorBank(selected) + 1} /", selected, onBank, colors)
}

@Composable
internal fun SeqBankKeys(label: String, selected: Int, onBank: (Int) -> Unit, colors: SeqColors) {
    SeqKeyRow {
        val bankLabel = if (selected in 0 until SEQ_BANKS) "$label ${'A' + selected}" else label
        SeqText(bankLabel, colors.accent)
        for (bank in 0 until SEQ_BANKS / 2) {
            val other = bank + SEQ_BANKS / 2
            SeqKey("${'A' + bank}/${'A' + other}", colors, selected = selected == bank || selected == other) {
                onBank(if (selected == bank) other else bank)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeqControlRow(content: @Composable () -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) { content() }
}

@Composable
internal fun SeqKeyRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        content()
    }
}

@Composable
internal fun SeqKey(
    label: String,
    colors: SeqColors,
    selected: Boolean = false,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    onPress: ((Long) -> Unit)? = null,
    onRelease: ((Boolean) -> Unit)? = null,
    onClick: () -> Unit
) {
    if (enabled) AsciiTabButton("[$label]", selected, colors.fg, colors.bg, interactionSource, onPress, onRelease, onClick)
    else SeqText("[$label]", colors.dim, Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
}

@Composable
internal fun SeqPad(
    number: Int,
    paletteIndex: Int,
    label: String,
    colors: SeqColors,
    modifier: Modifier,
    compact: Boolean,
    enabled: Boolean,
    highlighted: Boolean,
    filled: Boolean,
    lit: Boolean,
    queued: Boolean,
    strike: ((Long, Int) -> Unit)? = null,
    beginErase: ((Long) -> SequencerSession.EraseGesture?)? = null,
    inputKey: SeqAddress? = null,
    onClick: () -> Unit
) {
    val latestStrike by rememberUpdatedState(strike)
    val latestErase by rememberUpdatedState(beginErase)
    val input = if (enabled && (strike != null || beginErase != null)) {
        Modifier.pointerInput(number, inputKey ?: label, strike != null, beginErase != null) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                val at = inputTimeNs(down.uptimeMillis)
                latestStrike?.invoke(at, down.padStrikeVelocity())
                val erase = latestErase?.invoke(at)
                try {
                    val up = waitForUpOrCancellation()
                    if (up != null) {
                        up.consume()
                        erase?.finish?.invoke(inputTimeNs(up.uptimeMillis))
                    }
                } finally {
                    erase?.cancel?.invoke()
                }
            }
        }.semantics {
            this.onClick {
                val time = System.nanoTime()
                latestStrike?.invoke(time, 127)
                latestErase?.invoke(time)?.finish?.invoke(time)
                true
            }
        }
    } else Modifier.clickable(enabled = enabled, onClick = onClick)
    val padPrimary = if (colors.padPalette.isEmpty()) colors.fg
        else colors.padPalette[paletteIndex % colors.padPalette.size]
    AsciiPadFace(
        modifier = modifier,
        number = number.toString().padStart(2, '0'),
        label = label,
        marker = "",
        padPrimary = padPrimary,
        themeFg = colors.fg,
        bg = colors.bg,
        dim = colors.dim,
        isPrism = colors.padPalette.isNotEmpty(),
        compact = compact,
        empty = !filled,
        selected = highlighted || queued,
        lit = lit,
        input = input
    )
}

private fun inputTimeNs(uptimeMillis: Long): Long =
    System.nanoTime() - (SystemClock.uptimeMillis() - uptimeMillis).coerceAtLeast(0L) * 1_000_000L

@Composable
internal fun SeqText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE
) {
    Text(text, modifier = modifier, color = color, fontFamily = FontFamily.Monospace, fontSize = 11.sp,
        overflow = TextOverflow.Ellipsis, maxLines = maxLines)
}

private fun GeneratorUiState.seqSoundName(project: SeqProject, address: SeqAddress): String? =
    collectorBanks.getOrNull(project.collectorBank(address.bank))?.getOrNull(address.pad)?.kitPad
        ?.takeIf { it.pcm.isNotEmpty() }?.name
