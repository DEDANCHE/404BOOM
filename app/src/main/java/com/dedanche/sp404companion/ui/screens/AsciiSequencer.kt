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

internal data class SeqColors(
    val fg: Color, val bg: Color, val accent: Color, val dim: Color, val padPalette: List<Color>
)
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

    var binImportSlot by rememberSaveable { mutableIntStateOf(-1) }
    var binReplace by rememberSaveable { mutableStateOf(false) }
    val exportActions = rememberSequencerExportActions(session) { uri ->
        val slot = binImportSlot
        binImportSlot = -1
        if (uri != null && slot in 0 until SEQ_BANKS * SEQ_PADS) {
            session.importBin(uri, SeqAddress(slot / SEQ_PADS, slot % SEQ_PADS), binReplace)
        }
    }
    val tabState = rememberSaveableStateHolder()
    fun exportPatternAudio(address: SeqAddress, multipad: Boolean) {
        session.preparePatternAudio(address, multipad, onBlocked = { sounds ->
            audioExportBlocker = SeqAudioExportBlocker(sounds) { exportPatternAudio(address, multipad) }
        }) { name ->
            if (multipad) exportActions.launchStems(name) else exportActions.launchBounce(name)
        }
    }

    fun bounceChain(index: Int, chain: SeqPatternChain) {
        session.prepareChainBounce(index, chain, onBlocked = { sounds ->
            audioExportBlocker = SeqAudioExportBlocker(sounds) { bounceChain(index, chain) }
        }) { exportActions.launchBounce(it) }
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
                        onExport = { address, profile -> session.prepareMidi(address, profile, exportActions.launchMidi) },
                        onExportBin = { address -> session.prepareBin(address, exportActions.launchBin) },
                        onExportAudio = ::exportPatternAudio,
                        onBounceChain = ::bounceChain,
                        onImportBin = { address, replace ->
                            binImportSlot = address.index
                            binReplace = replace
                            exportActions.launchBinImport()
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
                        if (pending.format == SequencerSession.PatternFile.STEMS) exportActions.launchStems(pending.name)
                        else exportActions.launchBounce(pending.name)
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
internal fun SeqSoundAuditionGrid(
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

internal fun SeqPattern.usedSoundPads(loopOnly: Boolean): Map<Int, List<SeqAddress>> {
    val loop = loopStartTick until loopStartTick + loopLengthTicks
    return events.asSequence()
        .filter { it.velocity > 0 && (!loopOnly || startOf(it) in loop) }
        .map { it.sound }.distinct().sortedBy { it.index }.groupBy { it.bank }
}

internal fun PadSlotUi.hasSeqSound(): Boolean = collectorMemoryDeferred || !isEmptyCollectorSlot()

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

internal fun SeqProject.soundBankForCollector(collector: Int, preferred: Int): Int? =
    if (collectorBank(preferred) == collector) preferred
    else (0 until SEQ_BANKS).firstOrNull { collectorBank(it) == collector }

@Composable
internal fun SeqCollectorBanks(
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
internal fun SeqSoundBankKeys(project: SeqProject, selected: Int, onBank: (Int) -> Unit, colors: SeqColors) {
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
internal fun SeqControlRow(content: @Composable () -> Unit) {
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

internal fun inputTimeNs(uptimeMillis: Long): Long =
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

internal fun GeneratorUiState.seqSoundName(project: SeqProject, address: SeqAddress): String? =
    collectorBanks.getOrNull(project.collectorBank(address.bank))?.getOrNull(address.pad)?.kitPad
        ?.takeIf { it.pcm.isNotEmpty() }?.name
