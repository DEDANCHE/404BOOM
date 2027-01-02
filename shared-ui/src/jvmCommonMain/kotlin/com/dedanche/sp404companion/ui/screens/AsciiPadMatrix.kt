package com.dedanche.sp404companion.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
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
import androidx.compose.ui.window.Popup
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.PresetVaultFilter
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.trxs.TrSampleClassifier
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

private fun KitPad.studioEngineLabel(): String = when {
    drumPatch != null -> "VA"
    sub808Patch != null -> "808"
    fmPatch != null -> "FM"
    hybridPatch != null -> "HYB"
    chipPatch != null -> "CHP"
    additivePatch != null -> "ADD"
    percPatch != null -> "LAT"
    membranePatch != null -> "PRC"
    africanPercPatch != null -> "AFR"
    asianPercPatch != null -> "ASI"
    malletPatch != null -> "MLT"
    skankPatch != null -> "SK"
    sfxPatch != null -> "FX1"
    arcadePatch != null -> "FX2"
    glitchPatch != null -> "FX3"
    vintageDrumPatch != null -> "OLD"
    else -> "AUDIO"
}

private fun KitPad.studioRoleLabel(): String {
    val mallet = malletPatch
    return voice?.label?.uppercase(Locale.ROOT)
        ?: when {
            sub808Patch != null -> "BASS"
            mallet != null -> mallet.instrument.label.uppercase(Locale.ROOT)
            sfxPatch != null -> "SFX"
            arcadePatch != null -> "ARCADE"
            glitchPatch != null -> "GLITCH"
            skankPatch != null -> "SKANK"
            else -> "SAMPLE"
        }
}

private fun ShortArray.studioWaveform(points: Int = 24): List<Float> {
    if (isEmpty()) return emptyList()
    val sourceFrames = minOf(size, 4800)
    val bucket = (sourceFrames / points).coerceAtLeast(1)
    val values = FloatArray(points) { point ->
        val start = point * bucket
        val end = minOf(sourceFrames, start + bucket)
        var peak = 0
        for (index in start until end) peak = maxOf(peak, abs(this[index].toInt()))
        peak / 32768f
    }
    val peak = values.maxOrNull()?.coerceAtLeast(0.01f) ?: 1f
    return values.map { (it / peak).coerceIn(0f, 1f) }
}

fun PointerInputChange.padStrikeVelocity(): Int =
    if (type == PointerType.Stylus && pressure.isFinite() && pressure > 0f) {
        (pressure.coerceAtMost(1f) * 127f).roundToInt().coerceAtLeast(1)
    } else 127

@Composable
fun AsciiScaleStrip(
    rootNote: Int,
    scale: MusicalScale,
    fg: Color,
    accent: Color,
    dim: Color,
    enabled: Boolean,
    onCycleRoot: () -> Unit,
    onOpenScalePicker: () -> Unit
) {
    val tr = LocalTrManagerSurface.current
    val stripShape = RoundedCornerShape(5.dp)
    val keyMod = if (tr != null) {
        Modifier
            .clip(stripShape)
            .background(Brush.verticalGradient(listOf(tr.controlHover, tr.control, tr.controlPress)))
            .border(1.dp, if (enabled) tr.border else tr.border.copy(alpha = 0.4f), stripShape)
            .clickable(enabled = enabled, onClick = onCycleRoot)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    } else {
        Modifier
            .border(1.dp, if (enabled) dim else dim.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onCycleRoot)
            .padding(horizontal = if (isDesktopPlatform) 12.dp else 8.dp, vertical = if (isDesktopPlatform) 10.dp else 7.dp)
    }
    val scaleMod = if (tr != null) {
        Modifier
            .clip(stripShape)
            .background(tr.screen)
            .border(1.dp, if (enabled) tr.border else tr.border.copy(alpha = 0.4f), stripShape)
            .clickable(enabled = enabled, onClick = onOpenScalePicker)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    } else {
        Modifier
            .border(1.dp, if (enabled) dim else dim.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onOpenScalePicker)
            .padding(horizontal = if (isDesktopPlatform) 12.dp else 8.dp, vertical = if (isDesktopPlatform) 10.dp else 7.dp)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = keyMod,
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (tr != null) "KEY  ${Sub808Synth.noteName(rootNote)}" else "KEY:${Sub808Synth.noteName(rootNote)}",
                color = if (enabled) (tr?.accent ?: accent) else (tr?.accent ?: accent).copy(alpha = 0.4f),
                fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                fontSize = if (isDesktopPlatform) 14.sp else 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier.weight(1f).then(scaleMod),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (tr != null) "SCALE  ${scale.shortAsciiLabel()}" else "SCALE: ${scale.shortAsciiLabel()}",
                color = if (enabled) (tr?.signal ?: fg) else (tr?.muted ?: fg).copy(alpha = 0.4f),
                fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                fontSize = if (isDesktopPlatform) 14.sp else 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private val PAD_NUMBERS = Array(16) { "%02d".format(Locale.ROOT, it + 1) }
internal val PAD_KEY_LABELS = arrayOf("1", "2", "3", "4", "Q", "W", "E", "R", "A", "S", "D", "F", "Z", "X", "C", "V")

@Composable
internal fun DesktopTooltip(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (isDesktopPlatform) {
        var hovered by remember { mutableStateOf(false) }
        Box(
            modifier = modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        hovered = event.type == PointerEventType.Enter ||
                            event.type == PointerEventType.Move
                        if (event.type == PointerEventType.Exit) hovered = false
                    }
                }
            }
        ) {
            content()
            if (hovered) {
                val tr = LocalTrManagerSurface.current
                val tipShape = RoundedCornerShape(5.dp)
                Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, -38)) {
                    Text(
                        text = text,
                        color = tr?.text ?: Color.White,
                        fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(tipShape)
                            .background(tr?.panelHigh ?: Color(0xFF202020), tipShape)
                            .border(1.dp, tr?.border ?: Color.White, tipShape)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }
    } else {
        content()
    }
}


@Composable
fun AsciiPadMatrix(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    prismColors: List<Color>,
    viewModel: RandomPadGeneratorViewModel,
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
    enableDragDrop: Boolean = false,
    onOpenPadActions: (Int) -> Unit = {},
    onOpenPadTweak: (Int) -> Unit = {},
    onPadDragMove: (padIndex: Int, pointerId: Long, label: String, rootPos: Offset) -> Unit = { _, _, _, _ -> },
    onPadDragEnd: (padIndex: Int, pointerId: Long, rootPos: Offset) -> Unit = { _, _, _ -> },
    onPadDragCancel: (padIndex: Int, pointerId: Long) -> Unit = { _, _ -> }
) {
    val haptics = LocalHapticFeedback.current
    val viewConfig = LocalViewConfiguration.current
    val isPrism = prismColors.isNotEmpty()
    val slots = state.activePads
    val canEditPadActions = !state.isPadsTab && !state.isVintageDrumTab && !state.isExporting
    val tr = LocalTrManagerSurface.current
    val resolvedThemeFg = tr?.text ?: Color(state.asciiTheme.fgHex)
    AsciiPadGrid(modifier, isLandscape, alignTop = true) { idx, cellModifier, compactPad ->
        AsciiPadCell(
            modifier = cellModifier,
            idx = idx,
            modified = state.activeUndoKey.copy(padIndex = idx) in state.padUndoKeys,
            slot = slots.getOrNull(idx),
            editing = idx == state.selectedPadIndex && !(slots.getOrNull(idx)?.isEmptyCollectorSlot() ?: true),
            padPrimary = if (isPrism) prismColors[idx % prismColors.size] else fg,
            themeFg = resolvedThemeFg,
            bg = bg,
            dim = dim,
            isPrism = isPrism,
            compactPad = compactPad,
            hapticsEnabled = state.hapticsEnabled,
            enableDragDrop = enableDragDrop,
            canEditPadActions = canEditPadActions,
            activeTab = state.activeTab,
            viewModel = viewModel,
            haptics = haptics,
            viewConfig = viewConfig,
            onPadDragMove = onPadDragMove,
            onPadDragEnd = onPadDragEnd,
            onPadDragCancel = onPadDragCancel,
            onOpenPadActions = onOpenPadActions,
            onOpenPadTweak = onOpenPadTweak
        )
    }
}

@Composable
fun AsciiPadGrid(
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
    alignTop: Boolean = false,
    cell: @Composable (index: Int, modifier: Modifier, compact: Boolean) -> Unit
) {
    val columns = if (isLandscape && !isDesktopPlatform) 8 else 4
    SquarePadGrid(modifier, columns, if (isDesktopPlatform) 6 else 4, alignTop) { index, box, edge ->
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        cell(index, box, edge < (if (isDesktopPlatform) 148.dp else 76.dp) * scale)
    }
}

@Composable
internal fun SquarePadGrid(
    modifier: Modifier, columns: Int, gapDp: Int, alignTop: Boolean = false,
    cell: @Composable (Int, Modifier, androidx.compose.ui.unit.Dp) -> Unit
) {
    val rows = 16 / columns
    val gap = gapDp.dp
    BoxWithConstraints(modifier, contentAlignment = if (alignTop) Alignment.TopCenter else Alignment.Center) {
        val edge = with(LocalDensity.current) {
            val spacing = gap.roundToPx()
            val w = (constraints.maxWidth - spacing * (columns - 1)) / columns
            val h = (constraints.maxHeight - spacing * (rows - 1)) / rows
            minOf(w, h).coerceAtLeast(0).toDp()
        }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            repeat(rows) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(columns) { col -> cell(row * columns + col, Modifier.size(edge), edge) }
                }
            }
        }
    }
}

@Composable
private fun AsciiPadCell(
    modifier: Modifier,
    idx: Int,
    modified: Boolean,
    slot: PadSlotUi?,
    editing: Boolean,
    padPrimary: Color,
    themeFg: Color,
    bg: Color,
    dim: Color,
    isPrism: Boolean,
    compactPad: Boolean,
    hapticsEnabled: Boolean,
    enableDragDrop: Boolean,
    canEditPadActions: Boolean,
    activeTab: Int,
    viewModel: RandomPadGeneratorViewModel,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
    viewConfig: androidx.compose.ui.platform.ViewConfiguration,
    onPadDragMove: (Int, Long, String, Offset) -> Unit,
    onPadDragEnd: (Int, Long, Offset) -> Unit,
    onPadDragCancel: (Int, Long) -> Unit,
    onOpenPadActions: (Int) -> Unit,
    onOpenPadTweak: (Int) -> Unit
) {
    val isEmptySlot = slot == null || slot.isEmptyCollectorSlot()
    val isLocked = !isEmptySlot && slot?.isLocked == true
    val liveActive by viewModel.livePadActivity(idx).collectAsState()
    val isTriggered = !isEmptySlot && liveActive
    val pad = slot?.kitPad
    val padLabel = remember(pad?.name) { pad?.name?.uppercase(Locale.ROOT) ?: "---" }
    val engineLabel = remember(pad) { pad?.studioEngineLabel().orEmpty() }
    val roleLabel = remember(pad) { pad?.studioRoleLabel().orEmpty() }
    val waveform = remember(pad?.pcm) { pad?.pcm?.studioWaveform().orEmpty() }

    val currentHaptics by rememberUpdatedState(hapticsEnabled)
    val dragEnabledState by rememberUpdatedState(enableDragDrop && !isEmptySlot)
    val padLabelState by rememberUpdatedState(padLabel)
    val tabAtGesture = activeTab
    val onDragMoveState by rememberUpdatedState(onPadDragMove)
    val onDragEndState by rememberUpdatedState(onPadDragEnd)
    val onDragCancelState by rememberUpdatedState(onPadDragCancel)
    var strikeVelocity by remember(activeTab, idx) { mutableIntStateOf(0) }
    var strikeSerial by remember(activeTab, idx) { mutableIntStateOf(0) }
    if (strikeVelocity > 0) LaunchedEffect(activeTab, idx, strikeSerial) {
        delay(180)
        strikeVelocity = 0
    }
    val onTouchDown by rememberUpdatedState { velocity: Int ->
        if (!isEmptySlot) {
            strikeVelocity = velocity
            strikeSerial++
        }
        if (!isEmptySlot && currentHaptics) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        viewModel.previewActivePad(idx, velocity = velocity)
    }
    val onHoldActions by rememberUpdatedState {
        if (!isEmptySlot) {
            if (currentHaptics) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            if (isDesktopPlatform) viewModel.toggleActivePadLock(idx)
            else onOpenPadActions(idx)
        }
    }
    var padPosInRoot by remember { mutableStateOf(Offset.Zero) }

    AsciiPadFace(
        modifier = modifier.onGloballyPositioned { coords -> padPosInRoot = coords.positionInRoot() },
        number = PAD_NUMBERS[idx],
        label = when {
            slot?.collectorMemoryDeferred == true -> "[ON DISK]"
            isEmptySlot -> "[EMPTY]"
            else -> padLabel
        },
        marker = when {
            isEmptySlot -> ""
            modified && isLocked -> "[L*]"
            modified -> "[*]"
            compactPad -> if (isLocked) "[L]" else "[ ]"
            else -> if (isLocked) "[LCK]" else "[   ]"
        },
        padPrimary = padPrimary,
        themeFg = themeFg,
        bg = bg,
        dim = dim,
        isPrism = isPrism,
        compact = compactPad,
        empty = isEmptySlot,
        selected = isLocked,
        editing = editing,
        lit = isTriggered,
        velocity = strikeVelocity,
        engineLabel = engineLabel,
        roleLabel = roleLabel,
        waveform = waveform,
        onMutatePad = if (isDesktopPlatform && canEditPadActions && !isEmptySlot && !isLocked) {
            { viewModel.mutatePad(idx) }
        } else null,
        onRerollPad = if (isDesktopPlatform && canEditPadActions && !isEmptySlot && !isLocked) {
            { viewModel.rerollPad(idx) }
        } else null,
        onOpenPadTweak = if (isDesktopPlatform && canEditPadActions && !isEmptySlot) {
            { onOpenPadTweak(idx) }
        } else null,
        prepareOutboundWav = if (isDesktopPlatform && !isEmptySlot) {
            { viewModel.stagePadWavForDrag(idx) }
        } else null,
        input = Modifier.pointerInput(idx, tabAtGesture, enableDragDrop) {
            val dragSlopPx = viewConfig.touchSlop * 1.5f
            val cancelHoldSlopPx = viewConfig.touchSlop * 0.6f
            coroutineScope {
                awaitEachGesture {
                    var event = awaitPointerEvent()
                    if (event.changes.none { it.pressed }) return@awaitEachGesture
                    val holdTimers = mutableMapOf<PointerId, Job>()
                    val downPositions = mutableMapOf<PointerId, Offset>()
                    val draggingPointers = mutableSetOf<PointerId>()
                    val longPressedPointers = mutableSetOf<PointerId>()
                    try {
                        while (true) {
                            val isNormalRelease = event.type == PointerEventType.Release
                            for (change in event.changes) {
                                val pid = change.id
                                if (change.pressed && !change.previousPressed && !change.isConsumed) {
                                    change.consume()
                                    downPositions[pid] = change.position
                                    onTouchDown(change.padStrikeVelocity())
                                    holdTimers[pid] = launch {
                                        delay(400L)
                                        if (holdTimers.containsKey(pid) && pid !in draggingPointers) {
                                            longPressedPointers.add(pid)
                                            onHoldActions()
                                        }
                                    }
                                } else if (change.pressed && !change.isConsumed) {
                                    val outOfBounds = change.position.x < 0f ||
                                        change.position.x > size.width.toFloat() ||
                                        change.position.y < 0f ||
                                        change.position.y > size.height.toFloat()
                                    val moveDist = downPositions[pid]?.let { (change.position - it).getDistance() } ?: 0f
                                    if (moveDist > cancelHoldSlopPx || outOfBounds) {
                                        holdTimers.remove(pid)?.cancel()
                                    }
                                    val shouldDrag = dragEnabledState && pid !in longPressedPointers && (pid in draggingPointers || moveDist > dragSlopPx)
                                    if (shouldDrag) {
                                        draggingPointers.add(pid)
                                        change.consume()
                                        onDragMoveState(idx, pid.value, padLabelState, padPosInRoot + change.position)
                                    }
                                } else if (!change.pressed && change.previousPressed) {
                                    change.consume()
                                    holdTimers.remove(pid)?.cancel()
                                    longPressedPointers.remove(pid)
                                    if (draggingPointers.remove(pid)) {
                                        if (isNormalRelease) {
                                            onDragEndState(idx, pid.value, padPosInRoot + change.position)
                                        } else {
                                            onDragCancelState(idx, pid.value)
                                        }
                                    }
                                    downPositions.remove(pid)
                                }
                            }
                            if (event.changes.none { it.pressed }) {
                                break
                            }
                            event = awaitPointerEvent()
                        }
                    } finally {
                        holdTimers.values.forEach { it.cancel() }
                        holdTimers.clear()
                        draggingPointers.forEach { pid -> onDragCancelState(idx, pid.value) }
                        draggingPointers.clear()
                        downPositions.clear()
                    }
                }
            }
        }
    )
}

@Composable
fun AsciiPadFace(
    modifier: Modifier,
    number: String,
    label: String,
    marker: String,
    padPrimary: Color,
    themeFg: Color,
    bg: Color,
    dim: Color,
    isPrism: Boolean,
    compact: Boolean,
    empty: Boolean,
    selected: Boolean,
    editing: Boolean,
    lit: Boolean,
    velocity: Int = 0,
    engineLabel: String = "",
    roleLabel: String = "",
    waveform: List<Float> = emptyList(),
    onMutatePad: (() -> Unit)? = null,
    onRerollPad: (() -> Unit)? = null,
    onOpenPadTweak: (() -> Unit)? = null,
    prepareOutboundWav: (() -> String?)? = null,
    input: Modifier
) {
    val tr = LocalTrManagerSurface.current
    val border = when {
        editing && !lit -> themeFg
        lit || selected -> padPrimary
        tr != null -> tr.border.copy(alpha = if (empty) 0.45f else 0.85f)
        empty -> dim.copy(alpha = 0.45f)
        isPrism -> padPrimary.copy(alpha = 0.72f)
        else -> dim
    }
    val background = when {
        lit -> padPrimary
        tr != null && selected -> padPrimary.copy(alpha = 0.16f)
        tr != null -> tr.panel
        selected -> padPrimary.copy(alpha = 0.18f)
        else -> bg
    }
    val litText = contrastOnFill(padPrimary, bg)
    val header = when {
        lit -> litText
        empty && !selected -> dim
        tr != null -> tr.text
        else -> padPrimary
    }
    val nameColor = when {
        lit -> litText
        empty && !selected -> dim.copy(alpha = 0.72f)
        tr != null -> tr.text
        isPrism && !selected -> themeFg
        else -> padPrimary
    }
    val markerColor = when {
        selected -> header
        lit -> litText.copy(alpha = 0.88f)
        tr != null -> tr.muted
        isPrism -> padPrimary.copy(alpha = 0.72f)
        else -> dim
    }
    val keyboardKey = PAD_KEY_LABELS.getOrNull((number.toIntOrNull()?.minus(1) ?: -1))
    val markerLabel = marker.removeSurrounding("[", "]").trim().let {
        when (it) {
            "*", "L*" -> "EDIT"
            "L", "LCK" -> "LOCK"
            else -> it
        }
    }
    // Read animated state during drawing only, leaving the grid layout untouched.
    val glow = animateFloatAsState(if (lit) 1f else 0f, tween(if (lit) 0 else 115))
    val padShape = RoundedCornerShape(if (tr != null) 6.dp else if (isDesktopPlatform) 10.dp else 7.dp)
    val studioFill = if (tr != null && !lit) {
        Brush.verticalGradient(
            listOf(
                if (selected) lerp(tr.panelHigh, padPrimary, 0.12f) else tr.panelHigh,
                if (selected) lerp(tr.panel, padPrimary, 0.08f) else tr.panel,
                tr.panelLow
            )
        )
    } else SolidColor(background)
    Box(
        modifier
            .semantics { contentDescription = buildString {
                    append("Pad $number, $label")
                    if (empty) append(", empty")
                    if (selected) append(", locked")
                    if ('*' in marker) append(", modified")
                    if (editing) append(", editing")
                    if (lit) append(", playing")
                } }
            .shadow(
                elevation = if (tr != null) {
                    if (selected || editing) 8.dp else 2.dp
                } else 0.dp,
                shape = padShape,
                clip = false,
                ambientColor = if (tr != null) padPrimary.copy(alpha = 0.14f) else Color.Transparent,
                spotColor = Color.Black.copy(alpha = 0.55f)
            )
            .clip(padShape)
            .background(studioFill, padShape)
            .border(if (lit || selected || editing) 2.dp else 1.dp, border, padShape)
            .drawBehind {
                if (!lit && glow.value > .001f) drawRect(padPrimary.copy(alpha = .24f * glow.value))
                if (selected && !lit) {
                    drawRect(padPrimary, Offset(0f, 0f), Size(3.dp.toPx(), size.height))
                }
                if (tr != null && !lit) {
                    val stripeH = 4.dp.toPx()
                    drawRect(
                        color = if (empty) tr.border.copy(alpha = 0.45f) else padPrimary,
                        topLeft = Offset(0f, 0f),
                        size = Size(size.width, stripeH)
                    )
                }
                if (!empty && velocity > 0) {
                    val height = 3.dp.toPx()
                    drawRect(if (lit) litText else padPrimary,
                        topLeft = Offset(0f, size.height - height - 2.dp.toPx()),
                        size = Size(size.width * velocity / 127f, height))
                }
            }
            .then(input)
            .padding(
                start = if (isDesktopPlatform) 8.dp else if (compact) 3.dp else 4.dp,
                end = if (isDesktopPlatform) 8.dp else if (compact) 3.dp else 4.dp,
                top = if (tr != null) 10.dp else if (isDesktopPlatform) 8.dp else if (compact) 3.dp else 4.dp,
                bottom = if (isDesktopPlatform) 8.dp else if (compact) 3.dp else 4.dp
            )
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DesktopTooltip(
                    text = buildString {
                        append(keyboardKey?.let { "Key $it" } ?: "Pad $number")
                        if ('*' in marker) append("  •  Edited")
                    }
                ) {
                    Text(if (editing && tr == null) ">" + number else number, color = header, fontFamily = FontFamily.Monospace,
                        fontSize = if (isDesktopPlatform && compact) 14.sp else if (isDesktopPlatform) 18.sp else if (compact) 9.sp else 11.sp,
                        fontWeight = FontWeight.Bold)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (tr != null && keyboardKey != null) {
                        Text(
                            keyboardKey,
                            color = tr.muted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(tr.controlPress)
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    if (isDesktopPlatform && !empty && prepareOutboundWav != null) {
                        val pillShape = RoundedCornerShape(4.dp)
                        val pillBg = tr?.control ?: bg.copy(alpha = 0.65f)
                        val pillBorder = tr?.border?.copy(alpha = 0.85f) ?: border.copy(alpha = 0.7f)
                        DesktopTooltip("Drag WAV to DAW or Explorer") {
                            Text(
                                text = "WAV",
                                color = if (lit) litText else (tr?.text ?: padPrimary),
                                fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                                fontSize = if (compact) 9.sp else 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(pillShape)
                                    .border(1.dp, if (lit) litText.copy(alpha = 0.7f) else pillBorder, pillShape)
                                    .background(if (lit) bg.copy(alpha = 0.18f) else pillBg, pillShape)
                                    .platformOutboundWavDrag(
                                        enabled = true,
                                        label = label,
                                        prepareWavFile = prepareOutboundWav
                                    )
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (markerLabel.isNotBlank()) {
                        Text(markerLabel, color = if (selected && !lit) contrastOnFill(padPrimary, bg) else markerColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (selected && !lit) padPrimary
                                    else tr?.control ?: Color.Transparent
                                )
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                            fontSize = if (tr != null) 8.sp else if (isDesktopPlatform) 14.sp else if (compact) 8.sp else 10.sp)
                    }
                }
            }
            if (tr != null && !compact && !empty && waveform.isNotEmpty()) {
                Canvas(Modifier.fillMaxWidth().height(18.dp)) {
                    val center = size.height / 2f
                    val step = size.width / waveform.size.coerceAtLeast(1)
                    waveform.forEachIndexed { index, amplitude ->
                        val height = size.height * .42f * amplitude.coerceAtLeast(.05f)
                        drawLine(
                            color = if (lit || selected) padPrimary else tr.muted.copy(alpha = .78f),
                            start = Offset(index * step, center - height),
                            end = Offset(index * step, center + height),
                            strokeWidth = 1.25.dp.toPx()
                        )
                    }
                }
            }
            val baseSize = if (isDesktopPlatform) (if (compact) 13 else 17) else (if (compact) 9 else 11)
            val labelSize = if (label.length > 18) maxOf(9, baseSize - 2) else baseSize
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (tr != null && !empty) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            roleLabel,
                            color = if (lit) litText else padPrimary,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.35.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            engineLabel,
                            color = if (lit) litText.copy(alpha = .78f) else tr.muted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                Text(label, color = nameColor,
                    fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                    fontSize = labelSize.sp,
                    lineHeight = (labelSize + 2).sp,
                    fontWeight = if (isDesktopPlatform) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (isDesktopPlatform && !compact && !empty && (onMutatePad != null || onRerollPad != null)) {
                val chipShape = RoundedCornerShape(4.dp)
                val chipBorder = tr?.border?.copy(alpha = 0.8f) ?: border.copy(alpha = 0.75f)
                val chipBg = tr?.control ?: bg.copy(alpha = 0.85f)
                val chipFg = if (lit) litText else (tr?.text ?: padPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (onMutatePad != null) {
                        Text(
                            text = "MUTATE",
                            color = chipFg,
                            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                                .clip(chipShape)
                                .border(1.dp, chipBorder, chipShape)
                                .background(if (lit) bg.copy(alpha = 0.2f) else chipBg)
                                .clickable(onClick = onMutatePad)
                                .padding(horizontal = 2.dp, vertical = 5.dp)
                        )
                    }
                    if (onRerollPad != null) {
                        Text(
                            text = "REROLL",
                            color = chipFg,
                            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                                .clip(chipShape)
                                .border(1.dp, chipBorder, chipShape)
                                .background(if (lit) bg.copy(alpha = 0.2f) else chipBg)
                                .clickable(onClick = onRerollPad)
                                .padding(horizontal = 2.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

