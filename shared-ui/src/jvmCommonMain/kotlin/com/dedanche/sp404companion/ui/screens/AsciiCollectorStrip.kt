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
                modifier = Modifier.weight(1.4f).fillMaxHeight(),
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
                    .width(74.dp)
                    .fillMaxHeight()
                    .background(if (state.trDropLinkBoth) accent else bg)
                    .border(1.dp, if (state.trDropLinkBoth) accent else dim)
                    .clickable(enabled = activeDrag == null, onClick = onToggleTrLinkBoth)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (state.trDropLinkBoth) "LINK\nON" else "LINK\nOFF",
                    color = if (state.trDropLinkBoth) contrastOnFill(accent, bg) else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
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
            val actionFont = if (isDesktopPlatform) 12.sp else 9.sp
            val actionPadding = if (isDesktopPlatform) 6.dp else 2.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[+WAV]",
                    color = if (enabled) accent else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = actionFont,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, if (enabled) accent else dim)
                        .clickable(enabled = enabled, onClick = onLaunchAudioImport)
                        .padding(horizontal = 3.dp, vertical = actionPadding)
                )
                Text(
                    text = "[BLEND]",
                    color = if (enabled) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = actionFont,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, if (enabled) fg else dim)
                        .clickable(enabled = enabled, onClick = onOpenBlend)
                        .padding(horizontal = 3.dp, vertical = actionPadding)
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
                    fontSize = actionFont,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, dim)
                        .clickable(enabled = enabled, onClick = onCyclePullBank)
                        .padding(horizontal = 3.dp, vertical = actionPadding)
                )
                Text(
                    text = "[PULL]",
                    color = if (enabled) accent else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = actionFont,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, if (enabled) accent else dim)
                        .clickable(enabled = enabled, onClick = onLaunchSmpBankPull)
                        .padding(horizontal = 3.dp, vertical = actionPadding)
                )
            }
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
        if (filledPads == 0) {
            Text(
                text = if (isDesktopPlatform) "EMPTY BANK • DRAG A PAD OR USE +WAV / PULL"
                    else "EMPTY SP404 BANK • DRAG FROM [PG1-4] OR TAP [+WAV]/[PULL]",
                color = dim,
                fontFamily = FontFamily.Monospace,
                fontSize = if (isDesktopPlatform) 12.sp else 8.sp,
                maxLines = if (isDesktopPlatform) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
