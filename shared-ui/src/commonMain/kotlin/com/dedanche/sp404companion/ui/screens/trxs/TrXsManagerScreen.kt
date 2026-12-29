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
import com.dedanche.sp404companion.core.trxs.TrXsMidiBackend
import com.dedanche.sp404companion.core.trxs.TrDspProcessor
import com.dedanche.sp404companion.core.trxs.TrXsAudioBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private class TrKitHistory {
    val undo = mutableStateListOf<TrKitUndoEntry>()
    val redo = mutableStateListOf<TrKitUndoEntry>()
}

private class TrKitNameDraft(
    val machine: MachineType,
    val originalName: String,
    var draft: String
)

@Composable
fun TrXsManagerScreen(
    kit: KitData,
    conversionTarget: KitData,
    tr6sRevision: Long,
    tr8sRevision: Long,
    selectedPadIndex: Int,
    isLandscape: Boolean,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    prismColors: List<Color> = emptyList(),
    isMonoTheme: Boolean,
    hapticsEnabled: Boolean,
    audioPlayer: TrXsAudioBackend,
    usbMidi: TrXsMidiBackend,
    onSelectPad: (Int) -> Unit,
    onKitNameCommit: (MachineType, String) -> Unit,
    onUpdatePadParams: (Int, Int?, Int?, Int?, Int?) -> Unit,
    onCopyPad: (Int, Int) -> Unit,
    onKitUpdated: (KitData, String?, Boolean) -> Unit,
    onRunDspAsync: (String, (KitData, () -> Unit) -> Pair<KitData, String>?, () -> Unit) -> Unit,
    onConvertMachine: (KitData, KitData) -> Unit,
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
    val kitRevision = if (kit.machine == MachineType.TR_6S) tr6sRevision else tr8sRevision
    val kitNameDraft = remember(kit.machine, kitRevision, kit.name) {
        TrKitNameDraft(kit.machine, kit.name, kit.name)
    }
    var kitName by remember(kit.machine, kitRevision, kit.name) { mutableStateOf(kit.name) }
    var showUsbDialog by rememberSaveable { mutableStateOf(false) }
    var showSwapDialog by remember { mutableStateOf(false) }
    var clearArmed by remember(kit, kitRevision) { mutableStateOf(false) }
    var confirmConversion by remember(kit.machine, kitRevision) { mutableStateOf(false) }
    var previewPlayJob by remember { mutableStateOf<Job?>(null) }
    var isRenderingPreview by remember { mutableStateOf(false) }

    val history6 = remember(tr6sRevision) { TrKitHistory() }
    val history8 = remember(tr8sRevision) { TrKitHistory() }
    val history = if (kit.machine == MachineType.TR_6S) history6 else history8
    val undoStack = history.undo
    val redoStack = history.redo

    val latestKit by rememberUpdatedState(kit)
    val latest6Revision by rememberUpdatedState(tr6sRevision)
    val latest8Revision by rememberUpdatedState(tr8sRevision)
    val latestOnKitNameCommit by rememberUpdatedState(onKitNameCommit)

    fun commitDraft(holder: TrKitNameDraft, clearFocus: Boolean = false): String {
        val clean = holder.draft.trim().take(16).uppercase().ifEmpty {
            if (holder.machine == MachineType.TR_6S) "TR6S KIT" else "TR8S KIT"
        }
        holder.draft = clean
        if (holder === kitNameDraft && clean != kitName) kitName = clean
        if (clean != holder.originalName) {
            latestOnKitNameCommit(holder.machine, clean)
        }
        if (clearFocus) focusManager.clearFocus()
        return clean
    }
    fun commitKitNameIfDirty(clearFocus: Boolean = false): String = commitDraft(kitNameDraft, clearFocus)

    DisposableEffect(kit.machine, kitRevision, kitNameDraft) {
        onDispose {
            previewPlayJob?.cancel()
            previewPlayJob = null
            isRenderingPreview = false
            audioPlayer.stop()
            // Never apply an outgoing draft to a replacement kit on the same machine.
            val latestRevision = if (kitNameDraft.machine == MachineType.TR_6S) latest6Revision else latest8Revision
            if (latestRevision == kitRevision) {
                commitDraft(kitNameDraft, clearFocus = false)
            }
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
        val committedName = commitKitNameIfDirty()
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
        copy.name = committedName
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
        val committedName = commitKitNameIfDirty()
        val source = if (isUndo) undoStack else redoStack
        val target = if (isUndo) redoStack else undoStack
        if (source.isEmpty()) return
        val entry = source.last()
        val liveKit = latestKit
        val copy = liveKit.deepCopy()
        copy.name = committedName
        val reverseMap = linkedMapOf<Int, TrPadUndoSnapshot>()
        for ((idx, snap) in entry.snapshots) {
            val slot = copy.slots.getOrNull(idx) ?: continue
            reverseMap[idx] = captureSlotSnapshot(slot)
            slot.audio = snap.audio?.clone()
            slot.sampleRate = snap.sampleRate
            slot.channels = snap.channels
            slot.name = snap.name
            slot.category = snap.category
            slot.romToneId = snap.romToneId
            slot.color = snap.color
            slot.level = snap.level
            slot.pan = snap.pan
            slot.tune = snap.tune
            slot.decay = snap.decay
        }
        if (copy.totalAllocatedBytes > KitData.MAX_KIT_BYTES && copy.totalAllocatedBytes > liveKit.totalAllocatedBytes) {
            val kept = liveKit.copy(name = committedName)
            onKitUpdated(kept, "ERR: ${if (isUndo) "UNDO" else "REDO"} EXCEEDS 12 MB (96 BLK) LIMIT", false)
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
                label = "[SAVE ${kit.extension.uppercase()}]",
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
                            val committedName = commitKitNameIfDirty()
                            val slot = kit.slots.getOrNull(idx) ?: return@TrXsKitPadsSection
                            pushUndoEntry(TrKitUndoEntry(mapOf(idx to captureSlotSnapshot(slot)), "RESET ${slot.padId}"))
                            val updated = kit.shallowCopyWithUpdatedSlot(slotIndex = idx) { s ->
                                s.audio = null
                                s.channels = 1
                                s.sampleRate = 44100
                                s.romToneId = KitData.DEFAULT_ROM_TONE_IDS[s.padId] ?: 27
                                s.name = KitData.DEFAULT_ROM_NAMES[s.padId] ?: "ROM TONE"
                            }
                            updated.name = committedName
                            onKitUpdated(updated, "RESET ${slot.padId} -> 909 ROM", false)
                        },
                        onKitUpdated = { k, msg, reset ->
                            val committedName = commitKitNameIfDirty()
                            if (!reset) k.name = committedName
                            onKitUpdated(k, msg, reset)
                        },
                        onConvertMachine = {
                            commitKitNameIfDirty(clearFocus = true)
                            confirmConversion = true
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
                                } catch (ce: kotlinx.coroutines.CancellationException) {
                                    throw ce
                                } catch (_: Exception) {
                                    audioPlayer.stop()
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
                            val committedName = commitKitNameIfDirty()
                            val slot = kit.slots.getOrNull(idx) ?: return@TrXsKitPadsSection
                            pushUndoEntry(TrKitUndoEntry(mapOf(idx to captureSlotSnapshot(slot)), "RESET ${slot.padId}"))
                            val updated = kit.shallowCopyWithUpdatedSlot(slotIndex = idx) { s ->
                                s.audio = null
                                s.channels = 1
                                s.sampleRate = 44100
                                s.romToneId = KitData.DEFAULT_ROM_TONE_IDS[s.padId] ?: 27
                                s.name = KitData.DEFAULT_ROM_NAMES[s.padId] ?: "ROM TONE"
                            }
                            updated.name = committedName
                            onKitUpdated(updated, "RESET ${slot.padId} -> 909 ROM", false)
                        },
                        onKitUpdated = { k, msg, reset ->
                            val committedName = commitKitNameIfDirty()
                            if (!reset) k.name = committedName
                            onKitUpdated(k, msg, reset)
                        },
                        onConvertMachine = {
                            commitKitNameIfDirty(clearFocus = true)
                            confirmConversion = true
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
                                } catch (ce: kotlinx.coroutines.CancellationException) {
                                    throw ce
                                } catch (_: Exception) {
                                    audioPlayer.stop()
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

    if (confirmConversion) {
        val omitted = (kit.userSampleCount - conversionTarget.padCount).coerceAtLeast(0)
        val warning = buildString {
            append("Replace '${conversionTarget.name}' on ${conversionTarget.machine.displayName} ")
            append("(${conversionTarget.userSampleCount} user samples)?")
            if (omitted > 0) {
                append("\n\n$omitted of ${kit.userSampleCount} samples will not fit. Matching pads take priority.")
            }
            append("\n\nThe source kit stays unchanged.")
        }
        AlertDialog(
            onDismissRequest = { confirmConversion = false },
            containerColor = bg,
            modifier = Modifier.border(1.5.dp, accent),
            title = {
                Text(
                    "CONVERT -> ${conversionTarget.machine.displayName}",
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    warning,
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            },
            confirmButton = {
                TrAsciiPillButton("[REPLACE]", palette.danger, bg) {
                    confirmConversion = false
                    onConvertMachine(kit, conversionTarget)
                }
            },
            dismissButton = {
                TrAsciiPillButton("[CANCEL]", fg, bg) { confirmConversion = false }
            }
        )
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
    audioPlayer: TrXsAudioBackend,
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
                    val gain = (slot.level.coerceIn(0, 127) / 127f)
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
