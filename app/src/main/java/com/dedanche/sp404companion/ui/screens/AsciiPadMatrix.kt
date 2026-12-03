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

internal fun PointerInputChange.padStrikeVelocity(): Int =
    if (type == PointerType.Stylus && pressure.isFinite() && pressure > 0f) {
        (pressure.coerceAtMost(1f) * 127f).roundToInt().coerceAtLeast(1)
    } else 127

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
                .padding(horizontal = 8.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "KEY:${Sub808Synth.noteName(rootNote)}",
                color = if (enabled) accent else accent.copy(alpha = 0.4f),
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
                .padding(horizontal = 8.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "SCALE: ${scale.shortAsciiLabel()}",
                color = if (enabled) fg else fg.copy(alpha = 0.4f),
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

internal enum class DropZoneTarget { SP404MK2, TR_6S, TR_8S }

@Composable
internal fun AsciiCollectorDropZone(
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
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // === TARGET 1: SP404MK2 [PADS] ===
        Column(
            modifier = Modifier
                .weight(1.3f)
                .heightIn(min = 60.dp)
                .onGloballyPositioned { coords -> onSp404BoundsChanged(coords.boundsInRoot()) }
                .background(
                    when {
                        isSp404Hovered -> accent.copy(alpha = 0.24f)
                        activeDrag != null -> fg.copy(alpha = 0.08f)
                        else -> bg
                    }
                )
                .border(
                    if (isSp404Hovered) 2.dp else 1.dp,
                    when {
                        isSp404Hovered -> accent
                        activeDrag != null -> fg
                        else -> dim
                    }
                )
                .clickable(enabled = activeDrag == null, onClick = onOpenSp404Tab)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isSp404Hovered) ">> SP404 B$bankNum #$slotNum <<" else "[+] SP404MK2 B$bankNum",
                color = if (isSp404Hovered || activeDrag != null) accent else fg,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "[$slotsBar]",
                color = if (isSp404Hovered) accent else fg.copy(alpha = 0.9f),
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
            Text(
                text = "%02d/16 • #%02d".format(Locale.ROOT, filled, slotNum),
                color = if (isSp404Hovered) accent else dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // === TARGET 2: TR-6S (.t6k) ===
        Column(
            modifier = Modifier
                .weight(0.88f)
                .heightIn(min = 60.dp)
                .onGloballyPositioned { coords -> onTr6sBoundsChanged(coords.boundsInRoot()) }
                .background(
                    when {
                        isTr6sHovered -> accent.copy(alpha = 0.24f)
                        activeDrag != null -> fg.copy(alpha = 0.08f)
                        else -> bg
                    }
                )
                .border(
                    if (isTr6sHovered) 2.dp else 1.dp,
                    when {
                        isTr6sHovered -> accent
                        activeDrag != null -> fg
                        else -> dim
                    }
                )
                .clickable(enabled = activeDrag == null, onClick = onOpenTr6sTab)
                .padding(horizontal = 5.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isTr6sHovered && predTr6sPad != null) "> 6S:$predTr6sPad <" else "[+] TR-6S",
                color = if (isTr6sHovered || activeDrag != null) accent else fg,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "[$tr6sBar]",
                color = if (isTr6sHovered) accent else fg.copy(alpha = 0.9f),
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "${state.tr6sFilledCount}/6${predTr6sPad?.let { " ->$it" } ?: " .t6k"}",
                color = if (isTr6sHovered) accent else dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // === TARGET 3: TR-8S (.t8k) ===
        Column(
            modifier = Modifier
                .weight(0.92f)
                .heightIn(min = 60.dp)
                .onGloballyPositioned { coords -> onTr8sBoundsChanged(coords.boundsInRoot()) }
                .background(
                    when {
                        isTr8sHovered -> accent.copy(alpha = 0.24f)
                        activeDrag != null -> fg.copy(alpha = 0.08f)
                        else -> bg
                    }
                )
                .border(
                    if (isTr8sHovered) 2.dp else 1.dp,
                    when {
                        isTr8sHovered -> accent
                        activeDrag != null -> fg
                        else -> dim
                    }
                )
                .clickable(enabled = activeDrag == null, onClick = onOpenTr8sTab)
                .padding(horizontal = 5.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isTr8sHovered && predTr8sPad != null) "> 8S:$predTr8sPad <" else "[+] TR-8S",
                color = if (isTr8sHovered || activeDrag != null) accent else fg,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "[$tr8sBar]",
                color = if (isTr8sHovered) accent else fg.copy(alpha = 0.9f),
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "${state.tr8sFilledCount}/11${predTr8sPad?.let { " ->$it" } ?: " .t8k"}",
                color = if (isTr8sHovered) accent else dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // === LINK TOGGLE: 6S+8S SIMULTANEOUS ===
        Box(
            modifier = Modifier
                .widthIn(min = 38.dp)
                .heightIn(min = 60.dp)
                .background(if (state.trDropLinkBoth) accent else bg)
                .border(1.dp, if (state.trDropLinkBoth) accent else dim)
                .clickable(enabled = activeDrag == null, onClick = onToggleTrLinkBoth)
                .padding(horizontal = 4.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (state.trDropLinkBoth) "6+8\nON" else "6+8\nOFF",
                color = if (state.trDropLinkBoth) contrastOnFill(accent, bg) else dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun AsciiPadsCollectorStrip(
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, dim)
            .padding(horizontal = 5.dp, vertical = 4.dp),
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
                text = "EMPTY SP404 BANK • DRAG FROM [ENG1-3] OR TAP [+WAV]/[PULL]",
                color = dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
    AsciiPadGrid(modifier, isLandscape, fullWidth = true) { idx, cellModifier, compactPad ->
        AsciiPadCell(
            modifier = cellModifier,
            idx = idx,
            slot = slots.getOrNull(idx),
            padPrimary = if (isPrism) prismColors[idx % prismColors.size] else fg,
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

@Composable
internal fun AsciiPadGrid(
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
    fullWidth: Boolean = false,
    cell: @Composable (index: Int, modifier: Modifier, compact: Boolean) -> Unit
) {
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
        val gridSize = when {
            isLandscape -> Modifier.fillMaxSize()
            fullWidth -> Modifier.fillMaxWidth().height(squareGridSize)
            else -> Modifier.size(squareGridSize)
        }
        Column(
            modifier = gridSize,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (row in 0 until rows) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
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
        input = Modifier.pointerInput(idx, tabAtGesture, enableDragDrop) {
            val dragSlopPx = viewConfig.touchSlop * 1.5f
            val cancelHoldSlopPx = viewConfig.touchSlop * 0.6f
            coroutineScope {
                awaitEachGesture {
                    var event = awaitPointerEvent()
                    if (event.changes.none { it.pressed }) return@awaitEachGesture
                    val holdTimers = mutableMapOf<PointerId, Job>()
                    val activePointers = mutableSetOf<PointerId>()
                    val releasedPointers = mutableSetOf<PointerId>()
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
                                    activePointers.add(pid)
                                    releasedPointers.remove(pid)
                                    downPositions[pid] = change.position
                                    onTouchDown(change.padStrikeVelocity())
                                    holdTimers[pid] = launch {
                                        delay(400L)
                                        if (holdTimers.containsKey(pid) && pid !in draggingPointers) {
                                            longPressedPointers.add(pid)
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
                                    val shouldDrag = dragEnabledState && pid !in longPressedPointers && (pid in draggingPointers || moveDist > dragSlopPx)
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
                                    longPressedPointers.remove(pid)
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
                            event = awaitPointerEvent()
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
    )
}

@Composable
internal fun AsciiPadFace(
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
    input: Modifier
) {
    val border = when {
        lit || selected -> padPrimary
        empty -> dim.copy(alpha = 0.45f)
        isPrism -> padPrimary.copy(alpha = 0.72f)
        else -> dim
    }
    val background = when {
        lit -> padPrimary
        selected -> padPrimary.copy(alpha = 0.18f)
        else -> bg
    }
    val litText = contrastOnFill(padPrimary, bg)
    val header = when {
        lit -> litText
        empty && !selected -> dim
        else -> padPrimary
    }
    val nameColor = when {
        lit -> litText
        empty && !selected -> dim.copy(alpha = 0.88f)
        isPrism && !selected -> themeFg
        else -> padPrimary
    }
    val markerColor = when {
        selected -> header
        lit -> litText.copy(alpha = 0.88f)
        isPrism -> padPrimary.copy(alpha = 0.72f)
        else -> dim
    }
    Box(
        modifier.background(background)
            .border(if (lit || selected) 2.dp else 1.dp, border)
            .then(input)
            .padding(if (compact) 3.dp else 4.dp)
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(number, color = header, fontFamily = FontFamily.Monospace,
                    fontSize = if (compact) 9.sp else 11.sp, fontWeight = FontWeight.Bold)
                if (marker.isNotEmpty()) {
                    Text(marker, color = markerColor, fontFamily = FontFamily.Monospace,
                        fontSize = if (compact) 8.sp else 10.sp)
                }
            }
            Text(label, color = nameColor, fontFamily = FontFamily.Monospace, fontSize = if (compact) 9.sp else 11.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

