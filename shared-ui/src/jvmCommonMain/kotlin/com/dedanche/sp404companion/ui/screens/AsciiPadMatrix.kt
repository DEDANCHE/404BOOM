package com.dedanche.sp404companion.ui.screens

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
            .weight(1f)
            .clip(stripShape)
            .background(tr.screen)
            .border(1.dp, if (enabled) tr.border else tr.border.copy(alpha = 0.4f), stripShape)
            .clickable(enabled = enabled, onClick = onOpenScalePicker)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    } else {
        Modifier
            .weight(1f)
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
                text = "KEY:${Sub808Synth.noteName(rootNote)}",
                color = if (enabled) (tr?.accent ?: accent) else (tr?.accent ?: accent).copy(alpha = 0.4f),
                fontFamily = FontFamily.Monospace,
                fontSize = if (isDesktopPlatform) 14.sp else 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        Box(
            modifier = scaleMod,
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "SCALE: ${scale.shortAsciiLabel()}",
                color = if (enabled) (tr?.signal ?: fg) else (tr?.muted ?: fg).copy(alpha = 0.4f),
                fontFamily = FontFamily.Monospace,
                fontSize = if (isDesktopPlatform) 14.sp else 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private val PAD_NUMBERS = Array(16) { "%02d".format(Locale.ROOT, it + 1) }
private val PAD_KEY_LABELS = arrayOf("1", "2", "3", "4", "Q", "W", "E", "R", "A", "S", "D", "F", "Z", "X", "C", "V")

@Composable
private fun DesktopTooltip(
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
                Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, -38)) {
                Text(
                    text = text,
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = if (isDesktopPlatform) 13.sp else 8.sp,
                    modifier = Modifier
                        .background(Color(0xFF202020))
                        .border(1.dp, Color.White)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
                }
            }
        }
    } else {
        content()
    }
}

enum class DropZoneTarget { SP404MK2, TR_6S, TR_8S }

@Composable
fun AsciiCollectorDropZone(
    state: GeneratorUiState,
    activeDrag: PadDragState?,
    hoveredTarget: DropZoneTarget?,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    onSp404BoundsChanged: (Rect?) -> Unit,
    onTr6sBoundsChanged: (Rect?) -> Unit,
    onTr8sBoundsChanged: (Rect?) -> Unit,
    onOpenSp404Tab: () -> Unit,
    onOpenTr6sTab: () -> Unit,
    onOpenTr8sTab: () -> Unit,
    onToggleTrLinkBoth: () -> Unit
) {
    DisposableEffect(Unit) {
        onDispose {
            onSp404BoundsChanged(null)
            onTr6sBoundsChanged(null)
            onTr8sBoundsChanged(null)
        }
    }
    val (target, slotsBar) = remember(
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
        t to bar
    }
    val tr6sBar = remember(state.tr6sKit) {
        buildString {
            for (i in 0 until state.tr6sKit.padCount) {
                append(if (state.tr6sKit.slots[i].isUserSample) '█' else '·')
            }
        }
    }
    val tr8sBar = remember(state.tr8sKit) {
        buildString {
            for (i in 0 until state.tr8sKit.padCount) {
                if (i == 5) append(' ')
                append(if (state.tr8sKit.slots[i].isUserSample) '█' else '·')
            }
        }
    }
    val predTr6s = remember(activeDrag?.label, state.tr6sKit, state.trXsActiveMachine, state.trXsSelectedPadIndex) {
        val name = activeDrag?.label ?: return@remember null
        val fallback = if (state.trXsActiveMachine == MachineType.TR_6S) state.trXsSelectedPadIndex else 0
        val (idx, _) = TrSampleClassifier.findDropTargetSlot(state.tr6sKit, name, fallback)
        state.tr6sKit.slots.getOrNull(idx)?.let { it.padId to it.isUserSample }
    }
    val predTr8s = remember(activeDrag?.label, state.tr8sKit, state.trXsActiveMachine, state.trXsSelectedPadIndex) {
        val name = activeDrag?.label ?: return@remember null
        val fallback = if (state.trXsActiveMachine == MachineType.TR_8S) state.trXsSelectedPadIndex else 0
        val (idx, _) = TrSampleClassifier.findDropTargetSlot(state.tr8sKit, name, fallback)
        state.tr8sKit.slots.getOrNull(idx)?.let { it.padId to it.isUserSample }
    }
    val predTr6sPad = predTr6s?.let { (pid, occ) -> if (occ) "!$pid" else pid }
    val predTr8sPad = predTr8s?.let { (pid, occ) -> if (occ) "!$pid" else pid }

    val bankNum = target.bankIndex + 1
    val slotNum = target.slotIndex + 1
    val filled = target.filledInBank

    val isSp404Hovered = hoveredTarget == DropZoneTarget.SP404MK2
    val isTr6sHovered = hoveredTarget == DropZoneTarget.TR_6S || (state.trDropLinkBoth && hoveredTarget == DropZoneTarget.TR_8S)
    val isTr8sHovered = hoveredTarget == DropZoneTarget.TR_8S || (state.trDropLinkBoth && hoveredTarget == DropZoneTarget.TR_6S)

    Row(
        modifier = if (isDesktopPlatform) {
            Modifier.fillMaxWidth().height(72.dp)
        } else {
            Modifier.fillMaxWidth().height(IntrinsicSize.Min)
        },
        horizontalArrangement = Arrangement.spacedBy(if (isDesktopPlatform) 6.dp else 4.dp)
    ) {
        if (isDesktopPlatform) {
            CollectorDropTile(
                title = if (isSp404Hovered) "SP404 B$bankNum #$slotNum" else "SP404MK2 B$bankNum",
                slots = slotsBar,
                count = "$filled/16",
                hovered = isSp404Hovered,
                dragging = activeDrag != null,
                fg = fg, bg = bg, dim = dim, accent = accent,
                modifier = Modifier.fillMaxWidth(),
                onBoundsChanged = onSp404BoundsChanged,
                onOpen = onOpenSp404Tab
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CollectorDropTile(
                        title = if (isSp404Hovered) "SP404 B$bankNum #$slotNum" else "SP404MK2 B$bankNum",
                        slots = slotsBar,
                        count = "$filled/16",
                        hovered = isSp404Hovered,
                        dragging = activeDrag != null,
                        fg = fg, bg = bg, dim = dim, accent = accent,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onBoundsChanged = onSp404BoundsChanged,
                        onOpen = onOpenSp404Tab
                    )
                    CollectorDropTile(
                        title = if (isTr6sHovered && predTr6sPad != null) "TR-6S $predTr6sPad" else "TR-6S",
                        slots = tr6sBar,
                        count = "${state.tr6sFilledCount}/${state.tr6sKit.padCount}",
                        hovered = isTr6sHovered,
                        dragging = activeDrag != null,
                        fg = fg, bg = bg, dim = dim, accent = accent,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onBoundsChanged = onTr6sBoundsChanged,
                        onOpen = onOpenTr6sTab
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CollectorDropTile(
                        title = if (isTr8sHovered && predTr8sPad != null) "TR-8S $predTr8sPad" else "TR-8S",
                        slots = tr8sBar,
                        count = "${state.tr8sFilledCount}/${state.tr8sKit.padCount}",
                        hovered = isTr8sHovered,
                        dragging = activeDrag != null,
                        fg = fg, bg = bg, dim = dim, accent = accent,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onBoundsChanged = onTr8sBoundsChanged,
                        onOpen = onOpenTr8sTab
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 72.dp)
                            .fillMaxHeight()
                            .background(if (state.trDropLinkBoth) accent else bg)
                            .border(1.dp, if (state.trDropLinkBoth) accent else dim)
                            .clickable(enabled = activeDrag == null, onClick = onToggleTrLinkBoth)
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (state.trDropLinkBoth) "TR-6S+TR-8S\nLINK ON" else "TR-6S+TR-8S\nLINK OFF",
                            color = if (state.trDropLinkBoth) contrastOnFill(accent, bg) else dim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectorDropTile(
    title: String,
    slots: String,
    count: String,
    hovered: Boolean,
    dragging: Boolean,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    modifier: Modifier,
    onBoundsChanged: (Rect?) -> Unit,
    onOpen: () -> Unit
) {
    val slotMarks = remember(slots) { slots.filterNot(Char::isWhitespace) }
    val borderColor = when {
        hovered -> accent
        dragging -> fg
        else -> dim
    }
    val fill = when {
        hovered -> accent.copy(alpha = 0.24f)
        dragging -> fg.copy(alpha = 0.08f)
        else -> bg
    }
    if (isDesktopPlatform) {
        val tr = LocalTrManagerSurface.current
        val tileShape = RoundedCornerShape(6.dp)
        val desktopBorder = when {
            hovered -> tr?.accent ?: accent
            dragging -> tr?.text ?: fg
            else -> tr?.border ?: dim
        }
        val desktopFill = when {
            hovered -> (tr?.accent ?: accent).copy(alpha = 0.22f)
            dragging -> (tr?.panelHigh ?: fg.copy(alpha = 0.08f))
            else -> tr?.screen ?: bg
        }
        Column(
            modifier = modifier
                .fillMaxHeight()
                .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
                .clip(tileShape)
                .background(desktopFill)
                .border(if (hovered) 2.dp else 1.dp, desktopBorder, tileShape)
                .clickable(enabled = !dragging, onClick = onOpen)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = if (hovered || dragging) (tr?.accent ?: accent) else (tr?.text ?: fg),
                    fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = count,
                    color = if (hovered) (tr?.accent ?: accent) else (tr?.signal ?: fg),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                if (slotMarks.isNotEmpty()) {
                    val slotWidth = size.width / slotMarks.length
                    val gap = minOf(2.dp.toPx(), slotWidth / 3)
                    for ((index, mark) in slotMarks.withIndex()) {
                        val color = when (mark) {
                            '█' -> if (hovered) (tr?.accent ?: accent) else (tr?.signal ?: fg)
                            '▸' -> (tr?.accent ?: accent).copy(alpha = 0.85f)
                            else -> (tr?.border ?: dim).copy(alpha = 0.45f)
                        }
                        drawRect(color, Offset(index * slotWidth, 0f), Size(slotWidth - gap, size.height))
                    }
                }
            }
        }
        return
    }
    Column(
        modifier = modifier
            .heightIn(min = 60.dp)
            .fillMaxHeight()
            .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
            .background(fill)
            .border(if (hovered) 2.dp else 1.dp, borderColor)
            .clickable(enabled = !dragging, onClick = onOpen)
            .padding(horizontal = 5.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
    ) {
        Text(
            text = title,
            color = if (hovered || dragging) accent else fg,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Canvas(Modifier.fillMaxWidth().height(4.dp)) {
            if (slotMarks.isNotEmpty()) {
                val slotWidth = size.width / slotMarks.length
                val gap = minOf(2.dp.toPx(), slotWidth / 3)
                for ((index, mark) in slotMarks.withIndex()) {
                    val color = when (mark) {
                        '█' -> if (hovered) accent else fg
                        '▸' -> accent.copy(alpha = 0.70f)
                        else -> dim.copy(alpha = 0.40f)
                    }
                    drawRect(color, Offset(index * slotWidth, 0f), Size(slotWidth - gap, size.height))
                }
            }
        }
        Text(
            text = count,
            color = if (hovered) accent else fg,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun AsciiPadsCollectorStrip(
    state: GeneratorUiState,
    filledPads: Int,
    fg: Color,
    bg: Color,
    accent: Color,
    dim: Color,
    isLandscape: Boolean = false,
    onLaunchAudioImport: () -> Unit,
    onOpenBlend: () -> Unit,
    onCyclePullBank: () -> Unit,
    onLaunchSmpBankPull: () -> Unit,
    onSendToTr6s: () -> Unit,
    onSendToTr8s: () -> Unit
) {
    val selPad = state.currentCollectorBank.getOrNull(state.selectedPadIndex.coerceIn(0, 15))
    val canSendSelected = !state.isExporting && selPad != null && !selPad.isEmptyCollectorSlot()
    val enabled = !state.isExporting

    val tr = LocalTrManagerSurface.current
    val stripShape = RoundedCornerShape(6.dp)
    val stripContainerMod = if (tr != null) {
        Modifier
            .fillMaxWidth()
            .clip(stripShape)
            .background(tr.panel)
            .border(1.dp, tr.border, stripShape)
            .padding(horizontal = 6.dp, vertical = 5.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .border(1.dp, dim)
            .padding(horizontal = 5.dp, vertical = 4.dp)
    }
    Column(
        modifier = stripContainerMod,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (isLandscape) {
            // Compact 3x2 grid so every action fits comfortably inside the ~150-180dp landscape right column.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[+WAV]",
                    color = if (enabled) accent else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, if (enabled) accent else dim)
                        .clickable(enabled = enabled, onClick = onLaunchAudioImport)
                        .padding(horizontal = 3.dp, vertical = 2.dp)
                )
                Text(
                    text = "[BLEND]",
                    color = if (enabled) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, if (enabled) fg else dim)
                        .clickable(enabled = enabled, onClick = onOpenBlend)
                        .padding(horizontal = 3.dp, vertical = 2.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[SD:${state.hardwareInspectBank}]",
                    color = if (enabled) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, dim)
                        .clickable(enabled = enabled, onClick = onCyclePullBank)
                        .padding(horizontal = 3.dp, vertical = 2.dp)
                )
                Text(
                    text = "[PULL]",
                    color = if (enabled) accent else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, if (enabled) accent else dim)
                        .clickable(enabled = enabled, onClick = onLaunchSmpBankPull)
                        .padding(horizontal = 3.dp, vertical = 2.dp)
                )
            }
            if (!isDesktopPlatform) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "[->6S]",
                        color = if (canSendSelected) accent else dim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .background(if (canSendSelected) accent.copy(alpha = 0.14f) else bg)
                            .border(1.dp, if (canSendSelected) accent else dim)
                            .clickable(enabled = canSendSelected, onClick = onSendToTr6s)
                            .padding(horizontal = 3.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "[->8S]",
                        color = if (canSendSelected) fg else dim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .background(if (canSendSelected) fg.copy(alpha = 0.14f) else bg)
                            .border(1.dp, if (canSendSelected) fg else dim)
                            .clickable(enabled = canSendSelected, onClick = onSendToTr8s)
                            .padding(horizontal = 3.dp, vertical = 2.dp)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[+WAV]",
                    color = if (enabled) accent else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .border(1.dp, if (enabled) accent else dim)
                        .clickable(enabled = enabled, onClick = onLaunchAudioImport)
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                )
                Text(
                    text = "[BLEND]",
                    color = if (enabled) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .border(1.dp, if (enabled) fg else dim)
                        .clickable(enabled = enabled, onClick = onOpenBlend)
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                )
                Text(
                    text = "[SD:${state.hardwareInspectBank}]",
                    color = if (enabled) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .border(1.dp, dim)
                        .clickable(enabled = enabled, onClick = onCyclePullBank)
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                )
                Text(
                    text = "[PULL]",
                    color = if (enabled) accent else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .border(1.dp, if (enabled) accent else dim)
                        .clickable(enabled = enabled, onClick = onLaunchSmpBankPull)
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                )
                if (!isDesktopPlatform) {
                    Text(
                        text = "[->6S]",
                        color = if (canSendSelected) accent else dim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .background(if (canSendSelected) accent.copy(alpha = 0.14f) else bg)
                            .border(1.dp, if (canSendSelected) accent else dim)
                            .clickable(enabled = canSendSelected, onClick = onSendToTr6s)
                            .padding(horizontal = 4.dp, vertical = 3.dp)
                    )
                    Text(
                        text = "[->8S]",
                        color = if (canSendSelected) fg else dim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .background(if (canSendSelected) fg.copy(alpha = 0.14f) else bg)
                            .border(1.dp, if (canSendSelected) fg else dim)
                            .clickable(enabled = canSendSelected, onClick = onSendToTr8s)
                            .padding(horizontal = 4.dp, vertical = 3.dp)
                    )
                }
            }
        }
        if (filledPads == 0) {
            Text(
                text = "EMPTY SP404 BANK • DRAG FROM [ENG1-3] OR TAP [+WAV]/[PULL]",
                color = dim,
                fontFamily = FontFamily.Monospace,
                fontSize = if (isDesktopPlatform) 13.sp else 8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
    AsciiPadGrid(modifier, isLandscape, fullWidth = true) { idx, cellModifier, compactPad ->
        AsciiPadCell(
            modifier = cellModifier,
            idx = idx,
            slot = slots.getOrNull(idx),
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
    fullWidth: Boolean = false,
    cell: @Composable (index: Int, modifier: Modifier, compact: Boolean) -> Unit
) {
    val useSquareDesktopGrid = isDesktopPlatform
    val rows = if (isLandscape && !useSquareDesktopGrid) 2 else 4
    val cols = if (isLandscape && !useSquareDesktopGrid) 8 else 4

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val squareGridSize = minOf(maxWidth, maxHeight)
        val compactPad = if (useSquareDesktopGrid) {
            squareGridSize < 340.dp
        } else if (isLandscape) {
            (maxWidth / cols) < 76.dp || (maxHeight / rows) < 64.dp
        } else {
            squareGridSize < 260.dp
        }
        val gridSize = when {
            useSquareDesktopGrid -> Modifier.size(squareGridSize)
            isLandscape -> Modifier.fillMaxSize()
            fullWidth -> Modifier.fillMaxWidth().height(squareGridSize)
            else -> Modifier.size(squareGridSize)
        }
        val spacing = if (useSquareDesktopGrid) 6.dp else 4.dp
        Column(
            modifier = gridSize,
            verticalArrangement = Arrangement.spacedBy(spacing)
        ) {
            for (row in 0 until rows) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    for (col in 0 until cols) {
                        cell(row * cols + col, Modifier.weight(1f).fillMaxHeight(), compactPad)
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
    val padLabel = remember(slot) { slot?.kitPad?.name?.uppercase() ?: "---" }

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
        lit = isTriggered,
        onMutatePad = if (isDesktopPlatform && canEditPadActions && !isEmptySlot) {
            { viewModel.mutatePad(idx) }
        } else null,
        onRerollPad = if (isDesktopPlatform && canEditPadActions && !isEmptySlot) {
            { viewModel.rerollPad(idx) }
        } else null,
        onOpenPadTweak = if (isDesktopPlatform && canEditPadActions && !isEmptySlot) {
            { onOpenPadTweak(idx) }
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
                                if (change.pressed && !change.previousPressed) {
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
                                } else if (change.pressed) {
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
    lit: Boolean,
    onMutatePad: (() -> Unit)? = null,
    onRerollPad: (() -> Unit)? = null,
    onOpenPadTweak: (() -> Unit)? = null,
    input: Modifier
) {
    val tr = LocalTrManagerSurface.current
    val border = when {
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
    val padShape = RoundedCornerShape(if (tr != null) 6.dp else if (isDesktopPlatform) 10.dp else 7.dp)
    Box(
        modifier
            .clip(padShape)
            .background(background)
            .border(if (lit || selected) 2.dp else 1.dp, border, padShape)
            .drawBehind {
                if (tr != null && !lit) {
                    val stripeH = 4.dp.toPx()
                    drawRect(
                        color = if (empty) tr.border.copy(alpha = 0.45f) else padPrimary,
                        topLeft = Offset(0f, 0f),
                        size = Size(size.width, stripeH)
                    )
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DesktopTooltip(
                    text = keyboardKey?.let { "Touche clavier : $it" } ?: "Touche clavier"
                ) {
                    Text(number, color = header, fontFamily = FontFamily.Monospace,
                        fontSize = if (isDesktopPlatform) 18.sp else if (compact) 9.sp else 11.sp,
                        fontWeight = FontWeight.Bold)
                }
                if (marker.isNotEmpty()) {
                    Text(marker, color = markerColor, fontFamily = FontFamily.Monospace,
                        fontSize = if (isDesktopPlatform) 14.sp else if (compact) 8.sp else 10.sp)
                }
            }
            Text(label, color = nameColor, fontFamily = FontFamily.Monospace,
                fontSize = if (isDesktopPlatform) 17.sp else if (compact) 9.sp else 11.sp,
                lineHeight = if (isDesktopPlatform) 20.sp else 13.sp,
                fontWeight = if (isDesktopPlatform) FontWeight.Bold else FontWeight.Normal,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (isDesktopPlatform && !empty && (onMutatePad != null || onRerollPad != null || onOpenPadTweak != null)) {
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
                            text = if (tr != null) "MUTATE" else "[MUTATE]",
                            color = chipFg,
                            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                                .clip(chipShape)
                                .border(1.dp, chipBorder, chipShape)
                                .background(if (lit) bg.copy(alpha = 0.2f) else chipBg)
                                .clickable(onClick = onMutatePad)
                                .padding(vertical = 5.dp)
                        )
                    }
                    if (onRerollPad != null) {
                        Text(
                            text = if (tr != null) "REROLL" else "[RE/ROLL]",
                            color = chipFg,
                            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                                .clip(chipShape)
                                .border(1.dp, chipBorder, chipShape)
                                .background(if (lit) bg.copy(alpha = 0.2f) else chipBg)
                                .clickable(onClick = onRerollPad)
                                .padding(vertical = 5.dp)
                        )
                    }
                    if (onOpenPadTweak != null) {
                        Text(
                            text = if (tr != null) "TWK" else "[TWK]",
                            color = if (tr != null && !lit) tr.accent else chipFg,
                            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                                .clip(chipShape)
                                .border(1.dp, if (tr != null && !lit) tr.accent.copy(alpha = 0.7f) else chipBorder, chipShape)
                                .background(if (lit) bg.copy(alpha = 0.2f) else chipBg)
                                .clickable(onClick = onOpenPadTweak)
                                .padding(vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

