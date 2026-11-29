package com.dedanche.sp404companion.ui.screens

import android.hardware.usb.UsbDevice
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.PresetVaultFilter
import com.dedanche.sp404companion.core.usb.*
import com.dedanche.sp404companion.ui.viewmodel.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun AsciiScaleStrip(
    rootNote: Int,
    scale: MusicalScale,
    fg: Color,
    accent: Color,
    dim: Color,
    enabled: Boolean,
    onCycleRoot: () -> Unit,
    onOpenScalePicker: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .border(1.dp, if (enabled) dim else dim.copy(alpha = 0.4f))
                .clickable(enabled = enabled, onClick = onCycleRoot)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "KEY:${Sub808Synth.noteName(rootNote)}",
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .border(1.dp, if (enabled) dim else dim.copy(alpha = 0.4f))
                .clickable(enabled = enabled, onClick = onOpenScalePicker)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "SCALE: ${scale.shortAsciiLabel()}",
                color = fg,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private val PAD_NUMBERS = Array(16) { "%02d".format(Locale.ROOT, it + 1) }

@Composable
internal fun AsciiCollectorDropZone(
    state: GeneratorUiState,
    activeDrag: PadDragState?,
    isHovered: Boolean,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    onBoundsChanged: (Rect?) -> Unit,
    onOpenPadsTab: () -> Unit
) {
    DisposableEffect(Unit) {
        onDispose { onBoundsChanged(null) }
    }
    val (target, slotsBar, lastFilledSlot) = remember(
        state.collectorBanks,
        state.activeCollectorBankIndex,
        state.lastDroppedCollectorSlots
    ) {
        val t = state.nextCollectorTarget()
        val tb = state.collectorBanks.getOrNull(t.bankIndex).orEmpty()
        val bar = buildString {
            for (i in 0 until 16) {
                if (i > 0 && i % 4 == 0) append(' ')
                val slot = tb.getOrNull(i)
                val isFilled = slot != null && !slot.isEmptyCollectorSlot()
                append(
                    when {
                        isFilled -> '█'
                        i == t.slotIndex -> '▸'
                        else -> '·'
                    }
                )
            }
        }
        val last = (state.lastDroppedCollectorSlots[t.bankIndex]
            ?.let { tb.getOrNull(it) }
            ?.takeIf { !it.isEmptyCollectorSlot() })
            ?: tb.lastOrNull { !it.isEmptyCollectorSlot() }
        Triple(t, bar, last)
    }
    val bankNum = target.bankIndex + 1
    val slotNum = target.slotIndex + 1
    val filled = target.filledInBank
    val bankCount = target.bankCount

    val borderColor = when {
        isHovered -> accent
        activeDrag != null -> fg
        else -> dim
    }
    val boxBg = when {
        isHovered -> accent.copy(alpha = 0.22f)
        activeDrag != null -> fg.copy(alpha = 0.08f)
        else -> bg
    }
    val labelText = when {
        isHovered && activeDrag != null ->
            ">> RELEASE TO ADD ${activeDrag.label.take(10)} -> [PADS] B$bankNum #%02d (%02d/16) <<".format(Locale.ROOT, slotNum, filled)
        activeDrag != null ->
            "[ DROP ${activeDrag.label.take(10)} HERE -> [PADS] B$bankNum #%02d (%02d/16) ]".format(Locale.ROOT, slotNum, filled)
        else ->
            "[+] DROP ZONE -> [PADS] B$bankNum #%02d (%02d/16)".format(Locale.ROOT, slotNum, filled)
    }

    val subLineText = when {
        isHovered && activeDrag != null -> "TARGET: B$bankNum SLOT #%02d — RELEASE NOW".format(Locale.ROOT, slotNum)
        lastFilledSlot != null -> "LAST: #%02d ${lastFilledSlot.kitPad.name.uppercase(Locale.ROOT).take(22)}".format(Locale.ROOT, lastFilledSlot.index + 1)
        else -> "DRAG ANY PAD HERE TO COLLECT INTO [PADS] B$bankNum"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInRoot()) }
            .background(boxBg)
            .border(if (isHovered) 2.dp else 1.dp, borderColor)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = labelText,
                color = if (isHovered || activeDrag != null) accent else fg,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "B$bankNum [$slotsBar] %02d/16".format(Locale.ROOT, filled),
                color = if (isHovered) accent else fg.copy(alpha = 0.9f),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = subLineText,
                color = if (isHovered) accent else dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "[PADS:${bankCount}B]",
            color = accent,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .border(1.dp, accent)
                .clickable(onClick = onOpenPadsTab)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        )
    }
}

@Composable
internal fun AsciiPadsCollectorStrip(
    state: GeneratorUiState,
    filledPads: Int,
    fg: Color,
    accent: Color,
    dim: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, dim)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "BANK:${state.activeCollectorBankIndex + 1}/${state.collectorBanks.size}",
            color = accent,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = "SLOTS:%02d/16".format(Locale.ROOT, filledPads),
            color = fg,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
internal fun AsciiPadMatrix(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    prismColors: List<Color>,
    viewModel: RandomPadGeneratorViewModel,
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
    enableDragDrop: Boolean = false,
    onPadDragMove: (padIndex: Int, pointerId: Long, label: String, rootPos: Offset) -> Unit = { _, _, _, _ -> },
    onPadDragEnd: (padIndex: Int, pointerId: Long, rootPos: Offset) -> Unit = { _, _, _ -> },
    onPadDragCancel: (padIndex: Int, pointerId: Long) -> Unit = { _, _ -> }
) {
    val haptics = LocalHapticFeedback.current
    val viewConfig = LocalViewConfiguration.current
    val isPrism = prismColors.isNotEmpty()
    val slots = state.activePads
    val rows = if (isLandscape) 2 else 4
    val cols = if (isLandscape) 8 else 4

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val squareGridSize = minOf(maxWidth, maxHeight)
        val compactPad = if (isLandscape) {
            (maxWidth / cols) < 76.dp || (maxHeight / rows) < 64.dp
        } else {
            squareGridSize < 260.dp
        }
        Column(
            modifier = if (isLandscape) Modifier.fillMaxSize() else Modifier.size(squareGridSize),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
        for (row in 0 until rows) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (col in 0 until cols) {
                    val idx = row * cols + col
                    val slot = slots.getOrNull(idx)
                    val padPrimary = if (isPrism) prismColors[idx % prismColors.size] else fg
                    AsciiPadCell(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        idx = idx,
                        slot = slot,
                        padPrimary = padPrimary,
                        themeFg = Color(state.asciiTheme.fgHex),
                        bg = bg,
                        dim = dim,
                        isPrism = isPrism,
                        compactPad = compactPad,
                        hapticsEnabled = state.hapticsEnabled,
                        enableDragDrop = enableDragDrop,
                        activeTab = state.activeTab,
                        viewModel = viewModel,
                        haptics = haptics,
                        viewConfig = viewConfig,
                        onPadDragMove = onPadDragMove,
                        onPadDragEnd = onPadDragEnd,
                        onPadDragCancel = onPadDragCancel
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun AsciiPadCell(
    modifier: Modifier,
    idx: Int,
    slot: PadSlotUi?,
    padPrimary: Color,
    themeFg: Color,
    bg: Color,
    dim: Color,
    isPrism: Boolean,
    compactPad: Boolean,
    hapticsEnabled: Boolean,
    enableDragDrop: Boolean,
    activeTab: Int,
    viewModel: RandomPadGeneratorViewModel,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
    viewConfig: androidx.compose.ui.platform.ViewConfiguration,
    onPadDragMove: (Int, Long, String, Offset) -> Unit,
    onPadDragEnd: (Int, Long, Offset) -> Unit,
    onPadDragCancel: (Int, Long) -> Unit
) {
    val isEmptySlot = slot == null || slot.isEmptyCollectorSlot()
    val isLocked = !isEmptySlot && slot?.isLocked == true
    val liveActive by viewModel.liveActivePadIndices.collectAsState()
    val isTriggered = !isEmptySlot && idx in liveActive
    val padLabel = remember(slot) { slot?.kitPad?.name?.uppercase() ?: "---" }

    val padBorder = when {
        isEmptySlot -> dim.copy(alpha = 0.45f)
        isTriggered || isLocked -> padPrimary
        isPrism -> padPrimary.copy(alpha = 0.72f)
        else -> dim
    }
    val cellBg = when {
        isTriggered -> padPrimary
        isLocked -> padPrimary.copy(alpha = 0.18f)
        else -> bg
    }
    val cellHeaderFg = when {
        isEmptySlot -> dim
        isTriggered -> bg
        else -> padPrimary
    }
    val cellNameFg = when {
        isEmptySlot -> dim.copy(alpha = 0.7f)
        isTriggered -> bg
        isPrism && !isLocked -> themeFg
        else -> padPrimary
    }
    val cellDim = if (isTriggered) {
        bg.copy(alpha = 0.85f)
    } else if (isPrism) {
        padPrimary.copy(alpha = 0.72f)
    } else {
        dim
    }

    val currentHaptics by rememberUpdatedState(hapticsEnabled)
    val dragEnabledState by rememberUpdatedState(enableDragDrop && !isEmptySlot)
    val padLabelState by rememberUpdatedState(padLabel)
    val tabAtGesture = activeTab
    val onDragMoveState by rememberUpdatedState(onPadDragMove)
    val onDragEndState by rememberUpdatedState(onPadDragEnd)
    val onDragCancelState by rememberUpdatedState(onPadDragCancel)
    val onTouchDown by rememberUpdatedState { velocity: Int ->
        if (!isEmptySlot && currentHaptics) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        viewModel.previewActivePad(idx, velocity = velocity)
    }
    val onTouchUp by rememberUpdatedState { viewModel.releasePreviewPad(idx, tabAtGesture) }
    val onHoldLock by rememberUpdatedState {
        if (!isEmptySlot) {
            if (currentHaptics) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            viewModel.toggleActivePadLock(idx)
        }
    }
    var padPosInRoot by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords -> padPosInRoot = coords.positionInRoot() }
            .background(cellBg)
            .border(if (isLocked || isTriggered) 2.dp else 1.dp, padBorder)
                            .pointerInput(idx, tabAtGesture, enableDragDrop) {
                                val dragSlopPx = viewConfig.touchSlop * 1.5f
                                val cancelHoldSlopPx = viewConfig.touchSlop * 0.6f
                                coroutineScope {
                                    awaitEachGesture {
                                        val holdTimers = mutableMapOf<PointerId, Job>()
                                        val activePointers = mutableSetOf<PointerId>()
                                        val releasedPointers = mutableSetOf<PointerId>()
                                        val downPositions = mutableMapOf<PointerId, Offset>()
                                        val draggingPointers = mutableSetOf<PointerId>()
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val isNormalRelease = event.type == PointerEventType.Release
                                                for (change in event.changes) {
                                                    val pid = change.id
                                                    if (change.pressed && !change.previousPressed) {
                                                        change.consume()
                                                        activePointers.add(pid)
                                                        releasedPointers.remove(pid)
                                                        downPositions[pid] = change.position
                                                        val pressure = change.pressure
                                                        val velocity = if (change.type == PointerType.Stylus && pressure.isFinite() && pressure > 0f) {
                                                            (pressure.coerceAtMost(1f) * 127f).roundToInt().coerceAtLeast(1)
                                                        } else 127
                                                        onTouchDown(velocity)
                                                        holdTimers[pid] = launch {
                                                            delay(400L)
                                                            if (holdTimers.containsKey(pid) && pid !in draggingPointers) {
                                                                onHoldLock()
                                                            }
                                                        }
                                                    } else if (change.pressed) {
                                                        val outOfBounds = change.position.x < 0f ||
                                                            change.position.x > size.width.toFloat() ||
                                                            change.position.y < 0f ||
                                                            change.position.y > size.height.toFloat()
                                                        val moveDist = downPositions[pid]?.let { (change.position - it).getDistance() } ?: 0f
                                                        if (moveDist > cancelHoldSlopPx || outOfBounds) {
                                                            holdTimers.remove(pid)?.cancel()
                                                        }
                                                        val shouldDrag = dragEnabledState && (pid in draggingPointers || moveDist > dragSlopPx)
                                                        if (shouldDrag) {
                                                            draggingPointers.add(pid)
                                                            change.consume()
                                                            if (outOfBounds && releasedPointers.add(pid) && releasedPointers.size >= activePointers.size) {
                                                                onTouchUp()
                                                            }
                                                            onDragMoveState(idx, pid.value, padLabelState, padPosInRoot + change.position)
                                                        } else if (outOfBounds) {
                                                            if (releasedPointers.add(pid) && releasedPointers.size >= activePointers.size) {
                                                                onTouchUp()
                                                            }
                                                        }
                                                    } else if (!change.pressed && change.previousPressed) {
                                                        change.consume()
                                                        holdTimers.remove(pid)?.cancel()
                                                        if (draggingPointers.remove(pid)) {
                                                            if (isNormalRelease) {
                                                                onDragEndState(idx, pid.value, padPosInRoot + change.position)
                                                            } else {
                                                                onDragCancelState(idx, pid.value)
                                                            }
                                                        }
                                                        downPositions.remove(pid)
                                                        if (releasedPointers.add(pid) && releasedPointers.size >= activePointers.size) {
                                                            onTouchUp()
                                                        }
                                                    }
                                                }
                                                if (event.changes.none { it.pressed }) {
                                                    break
                                                }
                                            }
                                        } finally {
                                            holdTimers.values.forEach { it.cancel() }
                                            holdTimers.clear()
                                            draggingPointers.forEach { pid -> onDragCancelState(idx, pid.value) }
                                            draggingPointers.clear()
                                            if (releasedPointers.size < activePointers.size) {
                                                releasedPointers.addAll(activePointers)
                                                onTouchUp()
                                            }
                                            releasedPointers.clear()
                                            downPositions.clear()
                                        }
                                    }
                                }
                            }
                            .padding(if (compactPad) 3.dp else 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = PAD_NUMBERS[idx],
                                    color = cellHeaderFg,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = if (compactPad) 9.sp else 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        isEmptySlot -> ""
                                        compactPad -> if (isLocked) "[L]" else "[ ]"
                                        else -> if (isLocked) "[LCK]" else "[   ]"
                                    },
                                    color = if (isLocked) cellHeaderFg else cellDim,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = if (compactPad) 8.sp else 10.sp
                                )
                            }
                            Text(
                                text = when {
                                    slot?.collectorMemoryDeferred == true -> "[ON DISK]"
                                    isEmptySlot -> "[EMPTY]"
                                    else -> padLabel
                                },
                                color = cellNameFg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = if (compactPad) 9.sp else 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
}

