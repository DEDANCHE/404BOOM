package com.dedanche.sp404companion.ui.screens.trxs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.trxs.KitData
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.trxs.PadSlot
import com.dedanche.sp404companion.core.trxs.RolandUsbMidi
import com.dedanche.sp404companion.core.trxs.TrDspProcessor
import com.dedanche.sp404companion.core.trxs.TrXsAudioPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private class TrKitNameDraft(
    val machine: MachineType,
    val originalName: String,
    var draft: String
)

private data class TrPadUndoSnapshot(
    val audio: ShortArray?,
    val sampleRate: Int,
    val channels: Int,
    val name: String,
    val romToneId: Int?
)

private data class TrKitUndoEntry(
    val snapshots: Map<Int, TrPadUndoSnapshot>,
    val label: String
)

private fun captureSlotSnapshot(slot: PadSlot): TrPadUndoSnapshot = TrPadUndoSnapshot(
    audio = slot.audio?.clone(),
    sampleRate = slot.sampleRate,
    channels = slot.channels,
    name = slot.name,
    romToneId = slot.romToneId
)

@Composable
internal fun TrXsManagerScreen(
    kit: KitData,
    kitRevision: Long,
    selectedPadIndex: Int,
    isLandscape: Boolean,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    prismColors: List<Color> = emptyList(),
    isMonoTheme: Boolean,
    hapticsEnabled: Boolean,
    audioPlayer: TrXsAudioPlayer,
    usbMidi: RolandUsbMidi,
    onSelectPad: (Int) -> Unit,
    onKitNameCommit: (MachineType, String) -> Unit,
    onUpdatePadParams: (Int, Int?, Int?, Int?, Int?) -> Unit,
    onCopyPad: (Int, Int) -> Unit,
    onKitUpdated: (KitData, String?, Boolean) -> Unit,
    onRunDspAsync: (String, (KitData, () -> Unit) -> Pair<KitData, String>?, () -> Unit) -> Unit,
    onConvertMachine: () -> Unit,
    onPickAudioSample: () -> Unit,
    onPickSampleFolder: () -> Unit,
    onOpenKitFile: () -> Unit,
    onSaveKitFile: () -> Unit,
    onExportSdZip: () -> Unit,
    onShareSdZip: () -> Unit,
    onClearKit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val palette = remember(fg, accent, prismColors, isMonoTheme) {
        buildTrXsPalette(fg = fg, accent = accent, prismColors = prismColors, isMonoTheme = isMonoTheme)
    }
    val kitNameDraft = remember(kit.machine, kitRevision, kit.name) {
        TrKitNameDraft(kit.machine, kit.name, kit.name)
    }
    var kitName by remember(kit.machine, kitRevision, kit.name) { mutableStateOf(kit.name) }
    var showUsbDialog by rememberSaveable { mutableStateOf(false) }
    var showSwapDialog by remember { mutableStateOf(false) }
    var clearArmed by remember(kit.machine) { mutableStateOf(false) }
    var previewPlayJob by remember { mutableStateOf<Job?>(null) }
    var isRenderingPreview by remember { mutableStateOf(false) }

    val undoStack = remember(kit.machine, kitRevision) { mutableStateListOf<TrKitUndoEntry>() }
    val redoStack = remember(kit.machine, kitRevision) { mutableStateListOf<TrKitUndoEntry>() }

    val latestKit by rememberUpdatedState(kit)
    val latestOnKitNameCommit by rememberUpdatedState(onKitNameCommit)

    fun commitDraft(holder: TrKitNameDraft, clearFocus: Boolean = false) {
        val clean = holder.draft.trim().take(16).uppercase(Locale.ROOT).ifEmpty {
            if (holder.machine == MachineType.TR_6S) "TR6S KIT" else "TR8S KIT"
        }
        holder.draft = clean
        if (holder === kitNameDraft && clean != kitName) kitName = clean
        if (clean != holder.originalName) {
            latestOnKitNameCommit(holder.machine, clean)
        }
        if (clearFocus) focusManager.clearFocus()
    }

    fun commitKitNameIfDirty(clearFocus: Boolean = false) = commitDraft(kitNameDraft, clearFocus)

    DisposableEffect(kit.machine, kitRevision, kitNameDraft) {
        onDispose {
            previewPlayJob?.cancel()
            previewPlayJob = null
            isRenderingPreview = false
            audioPlayer.stop()
            commitDraft(kitNameDraft, clearFocus = false)
        }
    }

    LaunchedEffect(clearArmed) {
        if (clearArmed) {
            kotlinx.coroutines.delay(3000)
            clearArmed = false
        }
    }

    val clampedIndex = selectedPadIndex.coerceIn(0, (kit.padCount - 1).coerceAtLeast(0))
    val activeSlot = kit.slots.getOrNull(clampedIndex) ?: kit.slots.firstOrNull() ?: PadSlot(0, "BD")
    var startTrim by remember(kit.machine, clampedIndex, activeSlot.audio) { mutableFloatStateOf(0f) }
    var endTrim by remember(kit.machine, clampedIndex, activeSlot.audio) { mutableFloatStateOf(1f) }
    var pitchSemitones by remember(kit.machine, clampedIndex, activeSlot.audio) { mutableFloatStateOf(0f) }

    LaunchedEffect(kit.machine, clampedIndex, activeSlot.audio) {
        previewPlayJob?.cancel()
        previewPlayJob = null
        isRenderingPreview = false
    }

    fun pushUndoEntry(entry: TrKitUndoEntry) {
        undoStack.add(entry)
        if (undoStack.size > 6) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun swapPadsWithUndo(a: Int, b: Int) {
        commitKitNameIfDirty()
        val live = latestKit
        val slotA = live.slots.getOrNull(a) ?: return
        val slotB = live.slots.getOrNull(b) ?: return
        if (a == b) return
        pushUndoEntry(
            TrKitUndoEntry(
                mapOf(a to captureSlotSnapshot(slotA), b to captureSlotSnapshot(slotB)),
                "SWAP ${slotA.padId}<->${slotB.padId}"
            )
        )
        val copy = live.deepCopy()
        copy.swapPads(a, b)
        onKitUpdated(copy, "SWAPPED ${copy.slots[a].padId} <-> ${copy.slots[b].padId}", false)
    }

    fun copyPadWithUndo(src: Int, dst: Int) {
        commitKitNameIfDirty()
        val live = latestKit
        val srcSlot = live.slots.getOrNull(src) ?: return
        val dstSlot = live.slots.getOrNull(dst) ?: return
        if (src == dst) return
        val projected = live.totalAllocatedBytes - dstSlot.allocatedBytes + srcSlot.allocatedBytes
        if (projected <= KitData.MAX_KIT_BYTES) {
            pushUndoEntry(TrKitUndoEntry(mapOf(dst to captureSlotSnapshot(dstSlot)), "COPY ${srcSlot.padId}->${dstSlot.padId}"))
        }
        onCopyPad(src, dst)
    }

    fun applyUndoOrRedo(isUndo: Boolean) {
        commitKitNameIfDirty()
        val source = if (isUndo) undoStack else redoStack
        val target = if (isUndo) redoStack else undoStack
        if (source.isEmpty()) return
        val entry = source.last()
        val liveKit = latestKit
        val copy = liveKit.deepCopy()
        val reverseMap = linkedMapOf<Int, TrPadUndoSnapshot>()
        for ((idx, snap) in entry.snapshots) {
            val slot = copy.slots.getOrNull(idx) ?: continue
            reverseMap[idx] = captureSlotSnapshot(slot)
            slot.audio = snap.audio?.clone()
            slot.sampleRate = snap.sampleRate
            slot.channels = snap.channels
            slot.name = snap.name
            slot.romToneId = snap.romToneId
        }
        if (copy.totalAllocatedBytes > KitData.MAX_KIT_BYTES && copy.totalAllocatedBytes > liveKit.totalAllocatedBytes) {
            onKitUpdated(liveKit, "ERR: ${if (isUndo) "UNDO" else "REDO"} EXCEEDS 12 MB (96 BLK) LIMIT", false)
            return
        }
        source.removeAt(source.lastIndex)
        target.add(TrKitUndoEntry(reverseMap, entry.label))
        if (target.size > 6) target.removeAt(0)
        startTrim = 0f
        endTrim = 1f
        pitchSemitones = 0f
        val prefix = if (isUndo) "UNDO" else "REDO"
        onKitUpdated(copy, "$prefix ${entry.label}", false)
    }

    val canExportKit = kit.userSampleCount > 0 && !kit.exceedsKitLimit

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(bg),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // === TR-Xs FILE / EXPORT / USB ACTION BAR ===
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrAsciiPillButton(
                label = "[OPEN]",
                fg = fg,
                bg = bg,
                modifier = Modifier.weight(1f),
                onClick = {
                    commitKitNameIfDirty(clearFocus = true)
                    onOpenKitFile()
                }
            )
            TrAsciiPillButton(
                label = "[SAVE ${kit.extension.uppercase(Locale.ROOT)}]",
                fg = accent,
                bg = bg,
                filled = canExportKit,
                enabled = canExportKit,
                modifier = Modifier.weight(1.25f),
                onClick = {
                    commitKitNameIfDirty(clearFocus = true)
                    onSaveKitFile()
                }
            )
            TrAsciiPillButton(
                label = "[SD ZIP]",
                fg = palette.positive,
                bg = bg,
                enabled = canExportKit,
                modifier = Modifier.weight(1f),
                onClick = {
                    commitKitNameIfDirty(clearFocus = true)
                    onExportSdZip()
                }
            )
            TrAsciiPillButton(
                label = "[SHARE]",
                fg = palette.secondary,
                bg = bg,
                enabled = canExportKit,
                modifier = Modifier.weight(0.95f),
                onClick = {
                    commitKitNameIfDirty(clearFocus = true)
                    onShareSdZip()
                }
            )
            TrAsciiPillButton(
                label = "[USB]",
                fg = palette.danger,
                bg = bg,
                modifier = Modifier.weight(0.85f),
                onClick = {
                    commitKitNameIfDirty(clearFocus = true)
                    showUsbDialog = true
                }
            )
        }

        // === BODY: RESPONSIVE LANDSCAPE / PORTRAIT ===
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TrXsKitPadsSection(
                        kit = kit,
                        kitName = kitName,
                        isLandscape = true,
                        onKitNameDraft = {
                            val trimmed = it.take(16)
                            kitName = trimmed
                            kitNameDraft.draft = trimmed
                        },
                        onKitNameCommit = { commitKitNameIfDirty(clearFocus = false) },
                        clampedIndex = clampedIndex,
                        fg = fg,
                        bg = bg,
                        dim = dim,
                        accent = accent,
                        palette = palette,
                        hapticsEnabled = hapticsEnabled,
                        audioPlayer = audioPlayer,
                        onCancelPreview = {
                            previewPlayJob?.cancel()
                            previewPlayJob = null
                            isRenderingPreview = false
                        },
                        onSelectPad = { idx ->
                            onSelectPad(idx)
                            startTrim = 0f
                            endTrim = 1f
                            pitchSemitones = 0f
                        },
                        onSwapPads = ::swapPadsWithUndo,
                        onCopyPad = ::copyPadWithUndo,
                        onResetPadToRomWithUndo = { idx ->
                            commitKitNameIfDirty()
                            val slot = kit.slots.getOrNull(idx) ?: return@TrXsKitPadsSection
                            pushUndoEntry(TrKitUndoEntry(mapOf(idx to captureSlotSnapshot(slot)), "RESET ${slot.padId}"))
                            val updated = kit.shallowCopyWithUpdatedSlot(slotIndex = idx) { s ->
                                s.audio = null
                                s.channels = 1
                                s.sampleRate = 44100
                                s.romToneId = KitData.DEFAULT_ROM_TONE_IDS[s.padId] ?: 27
                                s.name = KitData.DEFAULT_ROM_NAMES[s.padId] ?: "ROM TONE"
                            }
                            onKitUpdated(updated, "RESET ${slot.padId} -> 909 ROM", false)
                        },
                        onKitUpdated = { k, msg, reset ->
                            commitKitNameIfDirty()
                            onKitUpdated(k, msg, reset)
                        },
                        onConvertMachine = {
                            commitKitNameIfDirty(clearFocus = true)
                            onConvertMachine()
                        },
                        clearArmed = clearArmed,
                        onClearClick = {
                            if (clearArmed) {
                                clearArmed = false
                                onClearKit()
                            } else {
                                clearArmed = true
                            }
                        },
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    )
                    TrXsPadEditorSection(
                        kit = kit,
                        activeSlot = activeSlot,
                        startTrim = startTrim,
                        endTrim = endTrim,
                        onTrimChange = { s, e ->
                            startTrim = s
                            endTrim = e
                        },
                        pitchSemitones = pitchSemitones,
                        onPitchSemitonesChange = { pitchSemitones = it },
                        canUndo = undoStack.isNotEmpty(),
                        canRedo = redoStack.isNotEmpty(),
                        onUndo = { applyUndoOrRedo(isUndo = true) },
                        onRedo = { applyUndoOrRedo(isUndo = false) },
                        onPushUndo = ::pushUndoEntry,
                        fg = fg,
                        bg = bg,
                        dim = dim,
                        accent = accent,
                        palette = palette,
                        hapticsEnabled = hapticsEnabled,
                        audioPlayer = audioPlayer,
                        isRenderingPreview = isRenderingPreview,
                        onCancelPreview = {
                            previewPlayJob?.cancel()
                            previewPlayJob = null
                            isRenderingPreview = false
                            audioPlayer.stop()
                        },
                        onLaunchPreview = { block ->
                            previewPlayJob?.cancel()
                            isRenderingPreview = true
                            lateinit var job: Job
                            job = scope.launch(Dispatchers.Default) {
                                try {
                                    block(this)
                                } finally {
                                    withContext(NonCancellable + Dispatchers.Main.immediate) {
                                        if (previewPlayJob === job) {
                                            isRenderingPreview = false
                                            previewPlayJob = null
                                        }
                                    }
                                }
                            }
                            previewPlayJob = job
                        },
                        onPickAudioSample = {
                            commitKitNameIfDirty(clearFocus = true)
                            onPickAudioSample()
                        },
                        onPickSampleFolder = {
                            commitKitNameIfDirty(clearFocus = true)
                            onPickSampleFolder()
                        },
                        onUpdatePadParams = onUpdatePadParams,
                        onKitUpdated = { k, msg, reset ->
                            commitKitNameIfDirty()
                            onKitUpdated(k, msg, reset)
                        },
                        onRunDspAsync = { busy, transform, onCommit ->
                            commitKitNameIfDirty()
                            onRunDspAsync(busy, transform, onCommit)
                        },
                        onOpenSwapDialog = {
                            commitKitNameIfDirty(clearFocus = true)
                            showSwapDialog = true
                        },
                        modifier = Modifier
                            .weight(1.05f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TrXsKitPadsSection(
                        kit = kit,
                        kitName = kitName,
                        isLandscape = false,
                        onKitNameDraft = {
                            val trimmed = it.take(16)
                            kitName = trimmed
                            kitNameDraft.draft = trimmed
                        },
                        onKitNameCommit = { commitKitNameIfDirty(clearFocus = false) },
                        clampedIndex = clampedIndex,
                        fg = fg,
                        bg = bg,
                        dim = dim,
                        accent = accent,
                        palette = palette,
                        hapticsEnabled = hapticsEnabled,
                        audioPlayer = audioPlayer,
                        onCancelPreview = {
                            previewPlayJob?.cancel()
                            previewPlayJob = null
                            isRenderingPreview = false
                        },
                        onSelectPad = { idx ->
                            onSelectPad(idx)
                            startTrim = 0f
                            endTrim = 1f
                            pitchSemitones = 0f
                        },
                        onSwapPads = ::swapPadsWithUndo,
                        onCopyPad = ::copyPadWithUndo,
                        onResetPadToRomWithUndo = { idx ->
                            commitKitNameIfDirty()
                            val slot = kit.slots.getOrNull(idx) ?: return@TrXsKitPadsSection
                            pushUndoEntry(TrKitUndoEntry(mapOf(idx to captureSlotSnapshot(slot)), "RESET ${slot.padId}"))
                            val updated = kit.shallowCopyWithUpdatedSlot(slotIndex = idx) { s ->
                                s.audio = null
                                s.channels = 1
                                s.sampleRate = 44100
                                s.romToneId = KitData.DEFAULT_ROM_TONE_IDS[s.padId] ?: 27
                                s.name = KitData.DEFAULT_ROM_NAMES[s.padId] ?: "ROM TONE"
                            }
                            onKitUpdated(updated, "RESET ${slot.padId} -> 909 ROM", false)
                        },
                        onKitUpdated = { k, msg, reset ->
                            commitKitNameIfDirty()
                            onKitUpdated(k, msg, reset)
                        },
                        onConvertMachine = {
                            commitKitNameIfDirty(clearFocus = true)
                            onConvertMachine()
                        },
                        clearArmed = clearArmed,
                        onClearClick = {
                            if (clearArmed) {
                                clearArmed = false
                                onClearKit()
                            } else {
                                clearArmed = true
                            }
                        }
                    )
                    TrXsPadEditorSection(
                        kit = kit,
                        activeSlot = activeSlot,
                        startTrim = startTrim,
                        endTrim = endTrim,
                        onTrimChange = { s, e ->
                            startTrim = s
                            endTrim = e
                        },
                        pitchSemitones = pitchSemitones,
                        onPitchSemitonesChange = { pitchSemitones = it },
                        canUndo = undoStack.isNotEmpty(),
                        canRedo = redoStack.isNotEmpty(),
                        onUndo = { applyUndoOrRedo(isUndo = true) },
                        onRedo = { applyUndoOrRedo(isUndo = false) },
                        onPushUndo = ::pushUndoEntry,
                        fg = fg,
                        bg = bg,
                        dim = dim,
                        accent = accent,
                        palette = palette,
                        hapticsEnabled = hapticsEnabled,
                        audioPlayer = audioPlayer,
                        isRenderingPreview = isRenderingPreview,
                        onCancelPreview = {
                            previewPlayJob?.cancel()
                            previewPlayJob = null
                            isRenderingPreview = false
                            audioPlayer.stop()
                        },
                        onLaunchPreview = { block ->
                            previewPlayJob?.cancel()
                            isRenderingPreview = true
                            lateinit var job: Job
                            job = scope.launch(Dispatchers.Default) {
                                try {
                                    block(this)
                                } finally {
                                    withContext(NonCancellable + Dispatchers.Main.immediate) {
                                        if (previewPlayJob === job) {
                                            isRenderingPreview = false
                                            previewPlayJob = null
                                        }
                                    }
                                }
                            }
                            previewPlayJob = job
                        },
                        onPickAudioSample = {
                            commitKitNameIfDirty(clearFocus = true)
                            onPickAudioSample()
                        },
                        onPickSampleFolder = {
                            commitKitNameIfDirty(clearFocus = true)
                            onPickSampleFolder()
                        },
                        onUpdatePadParams = onUpdatePadParams,
                        onKitUpdated = { k, msg, reset ->
                            commitKitNameIfDirty()
                            onKitUpdated(k, msg, reset)
                        },
                        onRunDspAsync = { busy, transform, onCommit ->
                            commitKitNameIfDirty()
                            onRunDspAsync(busy, transform, onCommit)
                        },
                        onOpenSwapDialog = {
                            commitKitNameIfDirty(clearFocus = true)
                            showSwapDialog = true
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }

    if (showUsbDialog) {
        TrXsUsbTransferDialog(
            kit = kit,
            usbMidi = usbMidi,
            fg = fg,
            bg = bg,
            dim = dim,
            accent = accent,
            palette = palette,
            onKitFetched = { fetched ->
                onSelectPad(0)
                onKitUpdated(fetched, "USB FETCHED ${fetched.machine.displayName} '${fetched.name}'", true)
            },
            onDismiss = { showUsbDialog = false }
        )
    }

    if (showSwapDialog) {
        TrXsSwapCopyPadDialog(
            kit = kit,
            activeSlotIndex = clampedIndex,
            fg = fg,
            bg = bg,
            dim = dim,
            accent = accent,
            onSwap = { a, b ->
                if (hapticsEnabled) runCatching { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                swapPadsWithUndo(a, b)
            },
            onCopy = { a, b ->
                if (hapticsEnabled) runCatching { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                copyPadWithUndo(a, b)
            },
            onDismiss = { showSwapDialog = false }
        )
    }
}

@Composable
private fun TrXsKitPadsSection(
    kit: KitData,
    kitName: String,
    isLandscape: Boolean,
    onKitNameDraft: (String) -> Unit,
    onKitNameCommit: () -> Unit,
    clampedIndex: Int,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    palette: TrXsPalette,
    hapticsEnabled: Boolean,
    audioPlayer: TrXsAudioPlayer,
    onCancelPreview: () -> Unit,
    onSelectPad: (Int) -> Unit,
    onSwapPads: (Int, Int) -> Unit,
    onCopyPad: (Int, Int) -> Unit,
    onResetPadToRomWithUndo: (Int) -> Unit,
    onKitUpdated: (KitData, String?, Boolean) -> Unit,
    onConvertMachine: () -> Unit,
    clearArmed: Boolean,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var wasFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .border(1.dp, dim)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "KIT:",
                    color = dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(5.dp))
                BasicTextField(
                    value = kitName,
                    onValueChange = onKitNameDraft,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            onKitNameCommit()
                            focusManager.clearFocus()
                        }
                    ),
                    textStyle = TextStyle(
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { fs ->
                            if (wasFocused && !fs.isFocused) {
                                onKitNameCommit()
                            }
                            wasFocused = fs.isFocused
                        }
                )
            }
            TrAsciiPillButton(
                label = if (kit.machine == MachineType.TR_8S) "[->TR-6S]" else "[->TR-8S]",
                fg = accent,
                bg = bg,
                onClick = onConvertMachine
            )
            if (kit.userSampleCount > 0) {
                TrAsciiPillButton(
                    label = if (clearArmed) "[CLR?]" else "[CLR]",
                    fg = if (clearArmed) palette.danger else dim,
                    bg = bg,
                    filled = clearArmed,
                    onClick = onClearClick
                )
            }
        }

        TrXsMemoryMeter(kit = kit, fg = fg, bg = bg, dim = dim, accent = accent, palette = palette)

        TrXsDrumPadGrid(
            kit = kit,
            selectedPadIndex = clampedIndex,
            isLandscape = isLandscape,
            fg = fg,
            bg = bg,
            dim = dim,
            accent = accent,
            palette = palette,
            hapticsEnabled = hapticsEnabled,
            onPadSelected = onSelectPad,
            onPadTriggered = { idx ->
                onCancelPreview()
                val slot = kit.slots.getOrNull(idx) ?: return@TrXsDrumPadGrid
                if (slot.isUserSample && slot.audio != null) {
                    val gain = (slot.level.coerceIn(0, 127) / 127f).coerceAtLeast(0.12f)
                    audioPlayer.play(slot.audio!!, slot.sampleRate, slot.channels, gain = gain)
                } else {
                    audioPlayer.playRomPreview(slot.padId, tune = slot.tune, decay = slot.decay, level = slot.level)
                }
            },
            onSwapPads = onSwapPads,
            onCopyPad = onCopyPad,
            onResetPadToRom = onResetPadToRomWithUndo
        )
    }
}

@Composable
private fun TrXsPadEditorSection(
    kit: KitData,
    activeSlot: PadSlot,
    startTrim: Float,
    endTrim: Float,
    onTrimChange: (Float, Float) -> Unit,
    pitchSemitones: Float,
    onPitchSemitonesChange: (Float) -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onPushUndo: (TrKitUndoEntry) -> Unit,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    palette: TrXsPalette,
    hapticsEnabled: Boolean,
    audioPlayer: TrXsAudioPlayer,
    isRenderingPreview: Boolean,
    onCancelPreview: () -> Unit,
    onLaunchPreview: (suspend (kotlinx.coroutines.CoroutineScope) -> Unit) -> Unit,
    onPickAudioSample: () -> Unit,
    onPickSampleFolder: () -> Unit,
    onUpdatePadParams: (Int, Int?, Int?, Int?, Int?) -> Unit,
    onKitUpdated: (KitData, String?, Boolean) -> Unit,
    onRunDspAsync: (String, (KitData, () -> Unit) -> Pair<KitData, String>?, () -> Unit) -> Unit,
    onOpenSwapDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PAD ${activeSlot.padId} EDITOR",
                color = dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = activeSlot.name.ifEmpty { if (activeSlot.isUserSample) "USER SAMPLE" else "909 ROM" },
                color = if (activeSlot.isUserSample) accent else fg,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        var fadeInMs by remember(kit.machine, activeSlot.padId, activeSlot.audio) { mutableFloatStateOf(0f) }
        var fadeOutMs by remember(kit.machine, activeSlot.padId, activeSlot.audio) { mutableFloatStateOf(0f) }

        TrXsWaveformView(
            slot = activeSlot,
            startTrim = startTrim,
            endTrim = endTrim,
            onTrimChange = onTrimChange,
            fg = fg,
            bg = bg,
            dim = dim,
            accent = accent,
            palette = palette,
            hapticsEnabled = hapticsEnabled,
            fadeInMs = fadeInMs,
            fadeOutMs = fadeOutMs
        )

        // Primary sample buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TrAsciiPillButton(
                label = if (isRenderingPreview) "[...]" else "[PLAY]",
                fg = fg,
                bg = bg,
                enabled = true,
                modifier = Modifier.weight(1f)
            ) {
                if (!activeSlot.isUserSample || activeSlot.audio == null) {
                    onCancelPreview()
                    audioPlayer.playRomPreview(
                        padId = activeSlot.padId,
                        tune = activeSlot.tune,
                        decay = activeSlot.decay,
                        level = activeSlot.level
                    )
                    return@TrAsciiPillButton
                }
                val raw = activeSlot.audio ?: return@TrAsciiPillButton
                val sr = activeSlot.sampleRate
                val ch = activeSlot.channels
                val gain = (activeSlot.level.coerceIn(0, 127) / 127f).coerceAtLeast(0.12f)
                val sTrim = startTrim
                val eTrim = endTrim
                val pitch = pitchSemitones
                val fi = fadeInMs
                val fo = fadeOutMs
                val needsDsp = sTrim > 0.001f || eTrim < 0.999f || abs(pitch) >= 1f || fi > 0.5f || fo > 0.5f
                if (!needsDsp) {
                    onCancelPreview()
                    audioPlayer.play(raw, sr, ch, gain = gain)
                } else {
                    onLaunchPreview { playScope ->
                        var preview = raw
                        playScope.ensureActive()
                        if (sTrim > 0.001f || eTrim < 0.999f) {
                            preview = TrDspProcessor.trim(preview, ch, sTrim, eTrim)
                        }
                        playScope.ensureActive()
                        if (abs(pitch) >= 1f) {
                            preview = TrDspProcessor.pitchShift(preview, ch, pitch)
                        }
                        playScope.ensureActive()
                        if (fi > 0.5f || fo > 0.5f) {
                            preview = TrDspProcessor.applyFade(preview, sr, ch, fi, fo)
                        }
                        playScope.ensureActive()
                        audioPlayer.play(preview, sr, ch, gain = gain)
                    }
                }
            }
            TrAsciiPillButton(
                label = "[STOP]",
                fg = dim,
                bg = bg,
                modifier = Modifier.weight(0.85f),
                onClick = onCancelPreview
            )
            TrAsciiPillButton(
                label = "[LOAD]",
                fg = accent,
                bg = bg,
                filled = true,
                modifier = Modifier.weight(1f),
                onClick = onPickAudioSample
            )
            TrAsciiPillButton(
                label = "[DIR]",
                fg = fg,
                bg = bg,
                modifier = Modifier.weight(1f),
                onClick = onPickSampleFolder
            )
            if (activeSlot.isUserSample && activeSlot.audio != null) {
                val padIdx = activeSlot.index
                val padId = activeSlot.padId
                TrAsciiPillButton(
                    label = "[TRIM]",
                    fg = palette.positive,
                    bg = bg,
                    modifier = Modifier.weight(1f)
                ) {
                    val sTrim = startTrim
                    val eTrim = endTrim
                    val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "TRIM $padId")
                    onRunDspAsync(
                        "TRIMMING $padId...",
                        { copy, checkCancelled ->
                            checkCancelled()
                            val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                            val aud = s.audio ?: return@onRunDspAsync null
                            s.audio = TrDspProcessor.trim(aud, s.channels, sTrim, eTrim)
                            copy to "TRIMMED $padId"
                        },
                        {
                            onPushUndo(undoEntry)
                            onTrimChange(0f, 1f)
                        }
                    )
                }
            }
        }

        // Sound Design DSP suite
        if (activeSlot.isUserSample && activeSlot.audio != null) {
            val padIdx = activeSlot.index
            val padId = activeSlot.padId
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, dim)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val pitchInt = pitchSemitones.roundToInt()
                    Text(
                        text = "PITCH ${if (pitchInt > 0) "+$pitchInt" else "$pitchInt"}st",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.widthIn(min = 78.dp)
                    )
                    Slider(
                        value = pitchSemitones,
                        onValueChange = onPitchSemitonesChange,
                        valueRange = -12f..12f,
                        steps = 23,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = fg, activeTrackColor = fg, inactiveTrackColor = dim)
                    )
                    TrAsciiPillButton(
                        label = "[APPLY]",
                        fg = accent,
                        bg = bg,
                        enabled = abs(pitchInt) >= 1
                    ) {
                        val semi = pitchInt.toFloat()
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "PITCH $padId")
                        onRunDspAsync(
                            "PITCH SHIFTING $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.pitchShift(aud, s.channels, semi)
                                copy to "PITCH ${if (pitchInt > 0) "+$pitchInt" else "$pitchInt"}st -> $padId"
                            },
                            {
                                onPushUndo(undoEntry)
                                onPitchSemitonesChange(0f)
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TrAsciiPillButton("[REV]", fg, bg, modifier = Modifier.weight(1f)) {
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "REV $padId")
                        onRunDspAsync(
                            "REVERSING $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.reverseAudio(aud, s.channels)
                                copy to "REVERSED $padId"
                            },
                            { onPushUndo(undoEntry) }
                        )
                    }
                    TrAsciiPillButton("[DECLICK]", fg, bg, modifier = Modifier.weight(1f)) {
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "DECLICK $padId")
                        onRunDspAsync(
                            "DECLICK $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.applyFade(aud, s.sampleRate, s.channels, 3f, 3f)
                                copy to "DECLICK 3MS $padId"
                            },
                            { onPushUndo(undoEntry) }
                        )
                    }
                    TrAsciiPillButton(
                        label = if (activeSlot.channels == 1) "[MONO]" else "[->MONO]",
                        fg = accent,
                        bg = bg,
                        enabled = activeSlot.channels > 1,
                        modifier = Modifier.weight(1f)
                    ) {
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "MONO $padId")
                        onRunDspAsync(
                            "MONO $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.convertToMono(aud, s.channels)
                                s.channels = 1
                                copy to "MONO $padId"
                            },
                            { onPushUndo(undoEntry) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TrAsciiPillButton(
                        label = "[22K]",
                        fg = fg,
                        bg = bg,
                        enabled = activeSlot.sampleRate > 24000,
                        modifier = Modifier.weight(0.9f)
                    ) {
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "22K $padId")
                        onRunDspAsync(
                            "DOWNSAMPLING $padId...",
                            { copy, checkCancelled ->
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                val (resamp, newSr) = TrDspProcessor.downsample22k(aud, s.sampleRate, s.channels, checkCancelled)
                                s.audio = resamp
                                s.sampleRate = newSr
                                copy to "22.05K $padId"
                            },
                            { onPushUndo(undoEntry) }
                        )
                    }
                    TrAsciiPillButton("[1BLK]", fg, bg, modifier = Modifier.weight(0.9f)) {
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "1BLK $padId")
                        onRunDspAsync(
                            "FITTING 1BLK $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.fitToOneBlock(aud, s.sampleRate, s.channels)
                                copy to "FIT 1BLK $padId"
                            },
                            { onPushUndo(undoEntry) }
                        )
                    }
                    TrAsciiPillButton("[NORM]", fg, bg, modifier = Modifier.weight(0.95f)) {
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "NORM $padId")
                        onRunDspAsync(
                            "NORMALIZING $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.normalize(aud)
                                copy to "NORM 0dBFS $padId"
                            },
                            { onPushUndo(undoEntry) }
                        )
                    }
                    TrAsciiPillButton("[AUTO-FIT]", accent, bg, modifier = Modifier.weight(1.25f)) {
                        // Snapshot ALL user pads so a single [<] Undo reverts the entire AUTO-FIT!
                        val allSnaps = linkedMapOf<Int, TrPadUndoSnapshot>()
                        for (i in 0 until kit.padCount) {
                            val s = kit.slots.getOrNull(i) ?: continue
                            if (s.isUserSample && s.audio != null) {
                                allSnaps[i] = captureSlotSnapshot(s)
                            }
                        }
                        val undoEntry = TrKitUndoEntry(allSnaps, "AUTO-FIT KIT")
                        onRunDspAsync(
                            "AUTO-FITTING KIT...",
                            { copy, checkCancelled ->
                                val beforeBlk = copy.totalAllocatedBlocks
                                var count = 0
                                for (s in copy.slots.take(copy.padCount)) {
                                    checkCancelled()
                                    if (s.isUserSample && s.audio != null) {
                                        var buf = s.audio!!
                                        if (s.channels > 1) {
                                            buf = TrDspProcessor.convertToMono(buf, s.channels)
                                            s.channels = 1
                                        }
                                        buf = TrDspProcessor.normalize(buf)
                                        buf = TrDspProcessor.fitToOneBlock(buf, s.sampleRate, s.channels)
                                        s.audio = buf
                                        count++
                                    }
                                }
                                if (count > 0) {
                                    val saved = (beforeBlk - copy.totalAllocatedBlocks).coerceAtLeast(0)
                                    copy to "AUTO-FIT: $count PADS (-$saved BLK)"
                                } else null
                            },
                            { if (allSnaps.isNotEmpty()) onPushUndo(undoEntry) }
                        )
                    }
                }

                // Fade In / Out sliders (full-width row) + dedicated Fade/Undo/Redo row below
                val foColor = palette.secondary
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("FI:${fadeInMs.roundToInt()}ms", color = accent, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                        Slider(
                            value = fadeInMs,
                            onValueChange = { fadeInMs = it },
                            valueRange = 0f..300f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = dim)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("FO:${fadeOutMs.roundToInt()}ms", color = foColor, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                        Slider(
                            value = fadeOutMs,
                            onValueChange = { fadeOutMs = it },
                            valueRange = 0f..500f,
                            colors = SliderDefaults.colors(thumbColor = foColor, activeTrackColor = foColor, inactiveTrackColor = dim)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    TrAsciiPillButton(
                        label = "[APPLY FADE]",
                        fg = fg,
                        bg = bg,
                        enabled = fadeInMs > 0.5f || fadeOutMs > 0.5f,
                        modifier = Modifier.weight(1f)
                    ) {
                        val fi = fadeInMs
                        val fo = fadeOutMs
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "FADE $padId")
                        onRunDspAsync(
                            "APPLYING FADE $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.applyFade(aud, s.sampleRate, s.channels, fi, fo)
                                copy to "FADE $padId"
                            },
                            {
                                onPushUndo(undoEntry)
                                fadeInMs = 0f
                                fadeOutMs = 0f
                            }
                        )
                    }
                    TrAsciiPillButton("[< UNDO]", fg, bg, enabled = canUndo, modifier = Modifier.weight(0.75f), onClick = onUndo)
                    TrAsciiPillButton("[REDO >]", fg, bg, enabled = canRedo, modifier = Modifier.weight(0.75f), onClick = onRedo)
                }
            }
        } else if (canUndo || canRedo) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End)
            ) {
                TrAsciiPillButton("[< UNDO]", fg, bg, enabled = canUndo, onClick = onUndo)
                TrAsciiPillButton("[REDO >]", fg, bg, enabled = canRedo, onClick = onRedo)
            }
        }

        // Hardware Mix & Parameters Card (local drag state -> single commit on release!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PAD ${activeSlot.padId} HW MIX & PARAMS",
                color = dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TrAsciiPillButton(label = "[SWAP/COPY]", fg = accent, bg = bg, onClick = onOpenSwapDialog)
        }

        var localLevel by remember(kit.machine, activeSlot.index, activeSlot.level) { mutableFloatStateOf(activeSlot.level.toFloat()) }
        var localPan by remember(kit.machine, activeSlot.index, activeSlot.pan) { mutableFloatStateOf(activeSlot.pan.toFloat()) }
        var localDecay by remember(kit.machine, activeSlot.index, activeSlot.decay) { mutableFloatStateOf(activeSlot.decay.toFloat()) }
        var localTune by remember(kit.machine, activeSlot.index, activeSlot.tune) { mutableFloatStateOf(activeSlot.tune.toFloat()) }
        val levelColor = palette.slotColor(0)
        val panColor = palette.slotColor(1)
        val decayColor = palette.slotColor(2)
        val tuneColor = accent

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, dim)
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("LVL", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = dim)
                        Text("${localLevel.roundToInt()}", fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = levelColor)
                    }
                    Slider(
                        value = localLevel,
                        onValueChange = { localLevel = it },
                        onValueChangeFinished = { onUpdatePadParams(activeSlot.index, localLevel.roundToInt(), null, null, null) },
                        valueRange = 0f..127f,
                        colors = SliderDefaults.colors(thumbColor = levelColor, activeTrackColor = levelColor, inactiveTrackColor = dim)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("PAN", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = dim)
                        val pInt = localPan.roundToInt()
                        val panLabel = when {
                            pInt < 64 -> "L${64 - pInt}"
                            pInt > 64 -> "R${pInt - 64}"
                            else -> "C"
                        }
                        Text(panLabel, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = panColor)
                    }
                    Slider(
                        value = localPan,
                        onValueChange = { localPan = it },
                        onValueChangeFinished = { onUpdatePadParams(activeSlot.index, null, localPan.roundToInt(), null, null) },
                        valueRange = 0f..127f,
                        colors = SliderDefaults.colors(thumbColor = panColor, activeTrackColor = panColor, inactiveTrackColor = dim)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("DCY", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = dim)
                        Text("${localDecay.roundToInt()}", fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = decayColor)
                    }
                    Slider(
                        value = localDecay,
                        onValueChange = { localDecay = it },
                        onValueChangeFinished = { onUpdatePadParams(activeSlot.index, null, null, localDecay.roundToInt(), null) },
                        valueRange = 0f..127f,
                        colors = SliderDefaults.colors(thumbColor = decayColor, activeTrackColor = decayColor, inactiveTrackColor = dim)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("TUN", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = dim)
                        val tInt = localTune.roundToInt()
                        val tuneStr = if (tInt > 0) "+$tInt" else "$tInt"
                        Text(tuneStr, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = tuneColor)
                    }
                    Slider(
                        value = localTune,
                        onValueChange = { localTune = it },
                        onValueChangeFinished = { onUpdatePadParams(activeSlot.index, null, null, null, localTune.roundToInt()) },
                        valueRange = -100f..100f,
                        colors = SliderDefaults.colors(thumbColor = tuneColor, activeTrackColor = tuneColor, inactiveTrackColor = dim)
                    )
                }
            }
        }

        if (activeSlot.isUserSample && activeSlot.audio != null) {
            TrAsciiPillButton(
                label = "[CLEAR PAD ${activeSlot.padId} -> 909 ROM]",
                fg = palette.danger,
                bg = bg,
                modifier = Modifier.fillMaxWidth()
            ) {
                onPushUndo(TrKitUndoEntry(mapOf(activeSlot.index to captureSlotSnapshot(activeSlot)), "CLEAR ${activeSlot.padId}"))
                val updated = kit.shallowCopyWithUpdatedSlot(slotIndex = activeSlot.index) { slot ->
                    slot.audio = null
                    slot.channels = 1
                    slot.sampleRate = 44100
                    slot.romToneId = KitData.DEFAULT_ROM_TONE_IDS[slot.padId] ?: 27
                    slot.name = KitData.DEFAULT_ROM_NAMES[slot.padId] ?: "ROM TONE"
                }
                onKitUpdated(updated, "RESET ${activeSlot.padId} -> 909 ROM", false)
            }
        }
    }
}

@Composable
private fun TrXsSwapCopyPadDialog(
    kit: KitData,
    activeSlotIndex: Int,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    onSwap: (Int, Int) -> Unit,
    onCopy: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val activeSlot = kit.slots.getOrNull(activeSlotIndex) ?: return
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.5.dp, accent),
        title = {
            Text(
                text = "+-- SWAP/COPY PAD ${activeSlot.padId} --+",
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "SRC: ${activeSlot.padId} (${activeSlot.name.ifEmpty { "DEFAULT" }})",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = dim
                )
                for (i in 0 until kit.padCount) {
                    if (i == activeSlotIndex) continue
                    val target = kit.slots[i]
                    val projectedCopyBytes = kit.totalAllocatedBytes - target.allocatedBytes + activeSlot.allocatedBytes
                    val canCopyToTarget = projectedCopyBytes <= KitData.MAX_KIT_BYTES
                    val blkTag = if (target.isUserSample) " (${target.allocatedBlocks}B)" else " (ROM)"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, dim)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${target.padId}: ${target.name.ifEmpty { if (target.isUserSample) "USER" else "ROM" }}$blkTag",
                            color = fg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TrAsciiPillButton("[SWAP]", accent, bg, filled = true) {
                                onSwap(activeSlotIndex, i)
                                onDismiss()
                            }
                            TrAsciiPillButton("[COPY]", fg, bg, enabled = canCopyToTarget) {
                                onCopy(activeSlotIndex, i)
                                onDismiss()
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Text(
                text = "[CANCEL]",
                color = dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                modifier = Modifier
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        },
        containerColor = bg
    )
}

@Composable
private fun TrXsUsbTransferDialog(
    kit: KitData,
    usbMidi: RolandUsbMidi,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    palette: TrXsPalette,
    onKitFetched: (KitData) -> Unit,
    onDismiss: () -> Unit
) {
    var devices by remember { mutableStateOf(usbMidi.listMidiDevices()) }
    var selectedDeviceIdx by remember { mutableIntStateOf(0) }
    var targetSlot by rememberSaveable { mutableIntStateOf(1) }
    var isTransferring by remember { mutableStateOf(false) }
    var fetchArmed by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("SELECT HW SLOT (1-128) & CONNECT USB-OTG MIDI.") }

    LaunchedEffect(fetchArmed) {
        if (fetchArmed) {
            kotlinx.coroutines.delay(3500)
            fetchArmed = false
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isTransferring) onDismiss() },
        modifier = Modifier.border(1.5.dp, accent),
        title = {
            Text(
                text = "+-- USB MIDI SYSEX (${kit.machine.displayName}) --+",
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("MIDI DEVICE:", color = dim, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    TrAsciiPillButton("[REFRESH]", accent, bg, enabled = !isTransferring) {
                        devices = usbMidi.listMidiDevices()
                        selectedDeviceIdx = 0
                    }
                }

                if (devices.isEmpty()) {
                    val warnColor = palette.danger
                    Text(
                        text = "NO USB MIDI DEVICE DETECTED. CONNECT ${kit.machine.displayName} VIA USB-OTG THEN TAP [REFRESH].",
                        color = warnColor,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, warnColor)
                            .padding(6.dp)
                    )
                } else {
                    val safeIdx = selectedDeviceIdx.coerceIn(0, devices.size - 1)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = devices[safeIdx].name,
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (devices.size > 1) {
                            TrAsciiPillButton("[NEXT ${safeIdx + 1}/${devices.size}]", fg, bg, enabled = !isTransferring) {
                                selectedDeviceIdx = (selectedDeviceIdx + 1) % devices.size
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("HW SLOT:", color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrAsciiPillButton("[-10]", dim, bg, enabled = !isTransferring && targetSlot > 1) {
                            targetSlot = (targetSlot - 10).coerceAtLeast(1)
                        }
                        TrAsciiPillButton("[-]", fg, bg, enabled = !isTransferring && targetSlot > 1) {
                            if (targetSlot > 1) targetSlot--
                        }
                        Text(
                            text = "%03d".format(Locale.ROOT, targetSlot),
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        TrAsciiPillButton("[+]", fg, bg, enabled = !isTransferring && targetSlot < 128) {
                            if (targetSlot < 128) targetSlot++
                        }
                        TrAsciiPillButton("[+10]", dim, bg, enabled = !isTransferring && targetSlot < 128) {
                            targetSlot = (targetSlot + 10).coerceAtMost(128)
                        }
                    }
                }

                val uploadBlockReason = when {
                    kit.userSampleCount == 0 -> "UPLOAD DISABLED: LOAD AT LEAST 1 USER SAMPLE FIRST."
                    kit.exceedsKitLimit -> "UPLOAD DISABLED: KIT EXCEEDS 12 MB (96 BLK) — TAP [AUTO-FIT]."
                    else -> null
                }
                if (uploadBlockReason != null) {
                    Text(
                        text = uploadBlockReason,
                        color = palette.secondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp
                    )
                }

                Text(
                    text = statusText,
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
                if (isTransferring) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(5.dp),
                        color = accent,
                        trackColor = dim
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TrAsciiPillButton(
                    label = if (fetchArmed) "[FETCH?]" else "[FETCH]",
                    fg = if (fetchArmed) palette.danger else accent,
                    bg = bg,
                    filled = fetchArmed,
                    enabled = devices.isNotEmpty() && !isTransferring
                ) {
                    if (kit.userSampleCount > 0 && !fetchArmed) {
                        fetchArmed = true
                        statusText = "TAP [FETCH?] AGAIN TO OVERWRITE CURRENT ${kit.userSampleCount} PAD(S)."
                        return@TrAsciiPillButton
                    }
                    fetchArmed = false
                    val safeIdx = selectedDeviceIdx.coerceIn(0, devices.lastIndex)
                    isTransferring = true
                    usbMidi.requestHardwareKit(
                        deviceInfo = devices[safeIdx].info,
                        machine = kit.machine,
                        targetSlot = targetSlot,
                        progressCallback = { p, msg ->
                            progress = p
                            statusText = msg
                        },
                        completionCallback = { success, fetchedKit, msg ->
                            isTransferring = false
                            statusText = msg
                            if (success && fetchedKit != null) {
                                onKitFetched(fetchedKit)
                            }
                        }
                    )
                }
                TrAsciiPillButton(
                    label = "[UPLOAD]",
                    fg = fg,
                    bg = bg,
                    filled = true,
                    enabled = devices.isNotEmpty() && !isTransferring && kit.userSampleCount > 0 && !kit.exceedsKitLimit
                ) {
                    val safeIdx = selectedDeviceIdx.coerceIn(0, devices.lastIndex)
                    isTransferring = true
                    usbMidi.uploadKitToHardware(
                        deviceInfo = devices[safeIdx].info,
                        sourceKit = kit,
                        targetSlot = targetSlot,
                        progressCallback = { p, msg ->
                            progress = p
                            statusText = msg
                        },
                        completionCallback = { _, msg ->
                            isTransferring = false
                            statusText = msg
                        }
                    )
                }
            }
        },
        dismissButton = {
            Text(
                text = "[CLOSE]",
                color = if (isTransferring) dim else fg,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                modifier = Modifier
                    .clickable(enabled = !isTransferring, onClick = onDismiss)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        },
        containerColor = bg
    )
}
