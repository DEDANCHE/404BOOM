package com.dedanche.sp404companion.ui.screens.trxs

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.dedanche.sp404companion.ui.screens.LocalTrManagerSurface
import com.dedanche.sp404companion.ui.screens.PlatformBackHandler
import com.dedanche.sp404companion.ui.screens.resolveTrButtonStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.trxs.KitData
import com.dedanche.sp404companion.core.trxs.PadSlot
import com.dedanche.sp404companion.ui.screens.contrastOnFill
import kotlin.math.abs
import kotlin.math.log10

data class TrXsPalette(
    val positive: Color,
    val secondary: Color,
    val danger: Color,
    val padColors: List<Color>,
    val fallbackFg: Color
) {
    fun padColor(index: Int): Color =
        if (padColors.isNotEmpty()) padColors[index.coerceAtLeast(0) % padColors.size] else fallbackFg

    fun slotColor(index: Int): Color = padColor(index)
}

fun buildTrXsPalette(
    fg: Color,
    accent: Color,
    prismColors: List<Color>,
    isMonoTheme: Boolean
): TrXsPalette {
    if (prismColors.isNotEmpty()) {
        val danger = prismColors.firstOrNull { it.red > 0.75f && it.green < 0.35f && it.blue < 0.45f }
            ?: prismColors.last()
        // Pick green when available (RASTA/PRISM); otherwise pick a bright contrast color distinct from accent (BLEU_BLANC_ROUGE -> fg white).
        val positive = prismColors.firstOrNull { it.green > 0.65f && it.red < 0.45f }
            ?: fg
        // Keep secondary distinct from both accent (waveform) and fg (fade-in) where possible.
        val secondary = prismColors.firstOrNull { it != danger && it != positive && it != accent && it != fg }
            ?: if (positive == fg) Color(0xFF9EC5FF) else fg
        return TrXsPalette(
            positive = positive,
            secondary = secondary,
            danger = danger,
            padColors = prismColors,
            fallbackFg = fg
        )
    }
    return if (isMonoTheme) {
        TrXsPalette(
            positive = fg,
            secondary = Color(0xFFBDBDBD),
            danger = fg,
            padColors = listOf(fg),
            fallbackFg = fg
        )
    } else {
        TrXsPalette(
            positive = fg,
            secondary = if (fg != accent) fg else Color(0xFFFFD54F),
            danger = Color(0xFFFF4D6A),
            padColors = listOf(fg, accent),
            fallbackFg = fg
        )
    }
}

@Composable
fun TrXsMemoryMeter(
    kit: KitData,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    palette: TrXsPalette,
    modifier: Modifier = Modifier
) {
    val usedBlocks = kit.totalAllocatedBlocks
    val maxKitBlocks = KitData.MAX_KIT_BLOCKS // 96 blocks = 12 MB per kit file
    val progress = kit.kitLimitPercent.coerceIn(0f, 1f)
    val usedMb = kit.totalAllocatedBytes.toFloat() / (1024f * 1024f)
    val barWidth = 16
    val filled = (progress * barWidth).toInt().coerceIn(0, barWidth)
    val asciiBar = "[" + "#".repeat(filled) + ".".repeat(barWidth - filled) + "]"
    val isOver = kit.exceedsKitLimit
    val barColor = when {
        isOver -> palette.danger
        progress > 0.85f -> palette.secondary
        else -> accent
    }

    val tr = LocalTrManagerSurface.current
    val shape = if (tr != null) RoundedCornerShape(6.dp) else RectangleShape
    val meterBg = tr?.screen ?: bg
    val meterBorder = if (isOver) palette.danger else (tr?.border ?: dim)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(meterBg, shape)
            .border(1.dp, meterBorder, shape)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${kit.machine.displayName} MEM",
                color = tr?.muted ?: dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "$usedBlocks/$maxKitBlocks BLK (${com.dedanche.sp404companion.ui.screens.formatFixed(usedMb.toDouble(), 2)}/12MB)",
                color = barColor,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (tr != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(tr.panelLow)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(barColor)
                )
            }
            Text(
                text = if (isOver) {
                    "OVER 96-BLK LIMIT • USE AUTO-FIT OR ->MONO"
                } else {
                    "${(progress * 100).toInt()}% USED • ${kit.userSampleCount}/${kit.padCount} USER PADS"
                },
                color = if (isOver) palette.danger else tr.muted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Text(
                text = if (isOver) {
                    "!! OVER 96-BLK LIMIT • TAP [AUTO-FIT] OR [->MONO] !!"
                } else {
                    "$asciiBar ${(progress * 100).toInt()}% • ${kit.userSampleCount}/${kit.padCount} PADS"
                },
                color = if (isOver) palette.danger else fg,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TrXsDrumPadGrid(
    kit: KitData,
    selectedPadIndex: Int,
    isLandscape: Boolean,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    palette: TrXsPalette,
    hapticsEnabled: Boolean,
    onPadSelected: (Int) -> Unit,
    onPadTriggered: (Int) -> Unit,
    onSwapPads: (Int, Int) -> Unit,
    onCopyPad: (Int, Int) -> Unit,
    onResetPadToRom: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val padCount = kit.padCount
    val columns = if (padCount == 6) 3 else 4
    val rows = (0 until padCount).chunked(columns)
    val haptic = LocalHapticFeedback.current

    var pendingSwapSource by remember(kit.machine) { mutableStateOf<Int?>(null) }
    var pendingCopySource by remember(kit.machine) { mutableStateOf<Int?>(null) }
    var quickActionPadIndex by remember(kit.machine) { mutableStateOf<Int?>(null) }
    val inPendingMode = pendingSwapSource != null || pendingCopySource != null

    PlatformBackHandler(enabled = inPendingMode) {
        pendingSwapSource = null
        pendingCopySource = null
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (pendingSwapSource != null) {
            val srcSlot = kit.slots.getOrNull(pendingSwapSource!!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accent.copy(alpha = 0.18f))
                    .border(1.dp, accent)
                    .clickable { pendingSwapSource = null }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[SWAP] TAP TARGET PAD FOR ${srcSlot?.padId ?: ""}",
                    color = accent,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text("[X]", color = fg, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }

        if (pendingCopySource != null) {
            val srcSlot = kit.slots.getOrNull(pendingCopySource!!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(fg.copy(alpha = 0.18f))
                    .border(1.dp, fg)
                    .clickable { pendingCopySource = null }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[COPY] TAP TARGET PAD FOR ${srcSlot?.padId ?: ""}",
                    color = fg,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text("[X]", color = fg, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }

        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                for (idx in row) {
                    val slot = kit.slots.getOrNull(idx)
                    if (slot != null) {
                        val isSwapSource = idx == pendingSwapSource
                        val isCopySource = idx == pendingCopySource
                        Box(modifier = Modifier.weight(1f)) {
                            TrXsDrumPadItem(
                                slot = slot,
                                padCount = padCount,
                                isSelected = idx == selectedPadIndex,
                                isLandscape = isLandscape,
                                isPendingModeSource = isSwapSource || isCopySource,
                                inPendingMode = inPendingMode,
                                fg = fg,
                                bg = bg,
                                dim = dim,
                                accent = accent,
                                palette = palette,
                                hapticsEnabled = hapticsEnabled,
                                onTap = {
                                    if (pendingSwapSource != null) {
                                        val src = pendingSwapSource!!
                                        if (src != idx) {
                                            onSwapPads(src, idx)
                                            if (hapticsEnabled) {
                                                runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                                            }
                                        }
                                        pendingSwapSource = null
                                        onPadSelected(idx)
                                    } else if (pendingCopySource != null) {
                                        val src = pendingCopySource!!
                                        if (src != idx) {
                                            onCopyPad(src, idx)
                                            if (hapticsEnabled) {
                                                runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                                            }
                                        }
                                        pendingCopySource = null
                                        onPadSelected(idx)
                                    } else {
                                        onPadSelected(idx)
                                        onPadTriggered(idx)
                                    }
                                },
                                onLongPress = {
                                    if (!inPendingMode) {
                                        quickActionPadIndex = idx
                                    }
                                }
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                for (empty in 0 until (columns - row.size)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }

    if (quickActionPadIndex != null) {
        val padIdx = quickActionPadIndex!!
        val slot = kit.slots.getOrNull(padIdx)
        if (slot != null) {
            val tr = LocalTrManagerSurface.current
            val dlgShape = if (tr != null) RoundedCornerShape(6.dp) else RectangleShape
            AlertDialog(
                onDismissRequest = { quickActionPadIndex = null },
                shape = dlgShape,
                modifier = Modifier.border(if (tr != null) 1.dp else 1.5.dp, tr?.border ?: accent, dlgShape),
                title = {
                    Text(
                        text = if (tr != null) "Pad ${slot.padId} actions" else "+-- PAD ${slot.padId} QUICK ACTIONS --+",
                        color = tr?.text ?: accent,
                        fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (tr != null) 15.sp else 12.sp
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${slot.name.ifEmpty { "DEFAULT TONE" }} • ${
                                if (slot.isUserSample) "${slot.allocatedBlocks} BLK (${com.dedanche.sp404companion.ui.screens.formatFixed(slot.durationSeconds.toDouble(), 2)}s)"
                                else "BUILT-IN 909 ROM"
                            }",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = tr?.muted ?: fg
                        )
                        TrAsciiPillButton(
                            label = "[SWAP PAD ${slot.padId}]",
                            fg = accent,
                            bg = bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            pendingSwapSource = padIdx
                            quickActionPadIndex = null
                        }
                        TrAsciiPillButton(
                            label = "[COPY PAD ${slot.padId}]",
                            fg = fg,
                            bg = bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            pendingCopySource = padIdx
                            quickActionPadIndex = null
                        }
                        if (slot.isUserSample) {
                            TrAsciiPillButton(
                                label = "[RESET TO 909 ROM]",
                                fg = palette.danger,
                                bg = bg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                onResetPadToRom(padIdx)
                                quickActionPadIndex = null
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TrAsciiPillButton("[CLOSE]", fg, bg) { quickActionPadIndex = null }
                },
                containerColor = tr?.panel ?: bg
            )
        }
    }
}

@Composable
private fun TrXsDrumPadItem(
    slot: PadSlot,
    padCount: Int,
    isSelected: Boolean,
    isLandscape: Boolean,
    isPendingModeSource: Boolean,
    inPendingMode: Boolean,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    palette: TrXsPalette,
    hapticsEnabled: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    var isHit by remember { mutableStateOf(false) }
    val padColor = palette.padColor(slot.index)
    val tr = LocalTrManagerSurface.current
    val padShape = if (tr != null) RoundedCornerShape(7.dp) else RectangleShape
    val padBgTarget = when {
        isHit -> padColor.copy(alpha = 0.42f)
        isSelected -> padColor.copy(alpha = 0.20f)
        tr != null -> tr.panelHigh
        else -> bg
    }
    val animatedBg by animateColorAsState(
        targetValue = padBgTarget,
        animationSpec = tween(durationMillis = 70),
        label = "trPadHit"
    )

    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentInPending by rememberUpdatedState(inPendingMode)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    val haptic = LocalHapticFeedback.current

    val borderColor = when {
        isPendingModeSource -> palette.secondary
        isSelected -> padColor
        slot.isUserSample -> padColor.copy(alpha = 0.72f)
        tr != null -> tr.border
        else -> dim
    }
    val borderWidth = if (isPendingModeSource || isSelected) 2.dp else 1.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(padShape)
            .background(animatedBg, padShape)
            .border(borderWidth, borderColor, padShape)
            .drawBehind {
                if (tr != null && !isHit) {
                    drawRect(
                        color = if (slot.isUserSample) padColor else tr.border.copy(alpha = 0.5f),
                        topLeft = Offset.Zero,
                        size = Size(size.width, 4.dp.toPx())
                    )
                }
            }
            .pointerInput(slot.index, slot.padId) {
                detectTapGestures(
                    onPress = {
                        isHit = true
                        tryAwaitRelease()
                        isHit = false
                    },
                    onTap = {
                        if (latestHaptics) {
                            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        }
                        currentOnTap()
                    },
                    onLongPress = {
                        if (!currentInPending) {
                            if (latestHaptics) {
                                runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                            }
                            currentOnLongPress()
                        }
                    }
                )
            }
            .semantics {
                role = Role.Button
                contentDescription = "Pad ${slot.padId}: ${slot.name.ifEmpty { "Default" }}"
            }
            .padding(
                start = if (tr != null) 6.dp else if (isLandscape) 3.dp else 5.dp,
                end = if (tr != null) 6.dp else if (isLandscape) 3.dp else 5.dp,
                top = if (tr != null) 8.dp else if (isLandscape) 3.dp else 5.dp,
                bottom = if (tr != null) 6.dp else if (isLandscape) 3.dp else 5.dp
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = slot.padId,
                    color = padColor,
                    fontFamily = FontFamily.Monospace,
                    fontSize = if (isLandscape) 11.sp else 13.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
                Text(
                    text = if (slot.isUserSample) "${slot.allocatedBlocks}B" else "ROM",
                    color = if (slot.isUserSample) accent else dim,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            Text(
                text = slot.name.ifEmpty { "909 ROM" },
                color = if (slot.isUserSample) fg else dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(if (isHit || isSelected) padColor else padColor.copy(alpha = 0.35f))
            )
        }
    }
}

private enum class TrDragHandle { START, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrXsWaveformView(
    slot: PadSlot,
    startTrim: Float,
    endTrim: Float,
    onTrimChange: (Float, Float) -> Unit,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    palette: TrXsPalette,
    hapticsEnabled: Boolean,
    fadeInMs: Float = 0f,
    fadeOutMs: Float = 0f,
    modifier: Modifier = Modifier
) {
    val audio = slot.audio
    var zoomLevel by remember(slot.padId, audio) { mutableFloatStateOf(1f) }
    val haptic = LocalHapticFeedback.current
    var activeHandle by remember(slot.padId, audio) { mutableStateOf<TrDragHandle?>(null) }
    var zoomAnchorHandle by remember(slot.padId, audio) { mutableStateOf(TrDragHandle.START) }
    var frozenFocusStart by remember(slot.padId, audio) { mutableStateOf<Float?>(null) }

    val anchorPos = if (zoomAnchorHandle == TrDragHandle.END) endTrim else startTrim
    val computedFocusStart = if (zoomLevel > 1f) {
        (anchorPos - 0.5f / zoomLevel).coerceIn(0f, 1f - 1f / zoomLevel)
    } else 0f
    val focusStart = if (activeHandle != null && frozenFocusStart != null) {
        frozenFocusStart!!
    } else {
        computedFocusStart
    }
    val focusEnd = if (zoomLevel > 1f) (focusStart + 1f / zoomLevel).coerceIn(focusStart, 1f) else 1f
    val span = (focusEnd - focusStart).coerceAtLeast(0.001f)

    val latestStartTrim by rememberUpdatedState(startTrim)
    val latestEndTrim by rememberUpdatedState(endTrim)
    val latestFocusStart by rememberUpdatedState(focusStart)
    val latestSpan by rememberUpdatedState(span)
    val latestOnTrimChange by rememberUpdatedState(onTrimChange)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    val peaks = remember(audio, focusStart, focusEnd) {
        if (audio == null || audio.isEmpty()) FloatArray(0)
        else {
            val cols = 72
            val fStartIdx = (focusStart * audio.size).toInt().coerceIn(0, audio.size - 1)
            val fEndIdx = (focusEnd * audio.size).toInt().coerceIn(fStartIdx + 1, audio.size)
            val fSize = (fEndIdx - fStartIdx).coerceAtLeast(1)
            FloatArray(cols) { c ->
                val s = (fStartIdx + (c.toLong() * fSize / cols).toInt()).coerceIn(0, audio.size - 1)
                val e = (fStartIdx + ((c + 1L) * fSize / cols).toInt()).coerceIn(s + 1, audio.size)
                val step = ((e - s) / 64).coerceAtLeast(1)
                var mp = 0f
                var idx = s
                while (idx < e) {
                    val a = abs(audio[idx].toFloat())
                    if (a > mp) mp = a
                    idx += step
                }
                (mp / 32768f).coerceIn(0f, 1f)
            }
        }
    }

    val startHandleColor = palette.positive
    val endHandleColor = palette.danger
    val fadeOutColor = palette.secondary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bg)
            .border(1.dp, dim)
            .padding(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
                .background(bg)
                .border(1.dp, dim)
                .clipToBounds()
                .then(
                    if (slot.isUserSample && audio != null && audio.isNotEmpty()) {
                        Modifier.pointerInput(slot.padId, audio) {
                            var dragStart = 0f
                            var dragEnd = 1f
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    dragStart = latestStartTrim
                                    dragEnd = latestEndTrim
                                    val touchFrac = (latestFocusStart + (offset.x / w) * latestSpan).coerceIn(0f, 1f)
                                    val distStart = abs(touchFrac - dragStart)
                                    val distEnd = abs(touchFrac - dragEnd)
                                    val picked = if (distStart <= distEnd) TrDragHandle.START else TrDragHandle.END
                                    activeHandle = picked
                                    zoomAnchorHandle = picked
                                    frozenFocusStart = latestFocusStart
                                    if (latestHaptics) {
                                        runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                    }
                                },
                                onDragEnd = {
                                    activeHandle = null
                                    frozenFocusStart = null
                                },
                                onDragCancel = {
                                    activeHandle = null
                                    frozenFocusStart = null
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val deltaFrac = (dragAmount / w) * latestSpan
                                    if (activeHandle == TrDragHandle.START) {
                                        dragStart = (dragStart + deltaFrac).coerceIn(0f, dragEnd - 0.01f)
                                        latestOnTrimChange(dragStart, dragEnd)
                                    } else if (activeHandle == TrDragHandle.END) {
                                        dragEnd = (dragEnd + deltaFrac).coerceIn(dragStart + 0.01f, 1f)
                                        latestOnTrimChange(dragStart, dragEnd)
                                    }
                                }
                            )
                        }
                    } else Modifier
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val topPad = 22.dp.toPx()
                val waveH = (h - topPad - 4.dp.toPx()).coerceAtLeast(10f)
                val midY = topPad + waveH * 0.5f

                clipRect {
                    if (peaks.isNotEmpty()) {
                        // Retro baseline
                        drawLine(
                            color = dim.copy(alpha = 0.35f),
                            start = Offset(0f, midY),
                            end = Offset(w, midY),
                            strokeWidth = 1.dp.toPx()
                        )
                        // Pixel-exact bar waveform mapped 1:1 to 0..w
                        val colW = w / peaks.size
                        val barW = (colW * 0.68f).coerceAtLeast(1.5f)
                        for (c in peaks.indices) {
                            val amp = (peaks[c] * (waveH * 0.46f)).coerceAtLeast(1.5f)
                            val cx = (c + 0.5f) * colW
                            drawRect(
                                color = accent.copy(alpha = 0.50f),
                                topLeft = Offset(cx - barW * 0.5f, midY - amp),
                                size = Size(barW, amp * 2f)
                            )
                        }

                        val xStart = ((startTrim - focusStart) / span) * w
                        val xEnd = ((endTrim - focusStart) / span) * w

                        // Shaded cut zones
                        if (xStart > 0f) {
                            drawRect(
                                color = bg.copy(alpha = 0.72f),
                                topLeft = Offset(0f, 0f),
                                size = Size(xStart.coerceAtMost(w), h)
                            )
                        }
                        if (xEnd < w) {
                            drawRect(
                                color = bg.copy(alpha = 0.72f),
                                topLeft = Offset(xEnd.coerceAtLeast(0f), 0f),
                                size = Size((w - xEnd).coerceAtLeast(0f), h)
                            )
                        }

                        // Start & End handles with bg halo so handles stay distinct across all themes
                        if (xStart in 0f..w) {
                            drawLine(
                                color = bg,
                                start = Offset(xStart, 0f),
                                end = Offset(xStart, h),
                                strokeWidth = 4.dp.toPx()
                            )
                            drawLine(
                                color = startHandleColor,
                                start = Offset(xStart, 0f),
                                end = Offset(xStart, h),
                                strokeWidth = 2.dp.toPx()
                            )
                            drawCircle(
                                color = bg,
                                radius = 6.dp.toPx(),
                                center = Offset(xStart, topPad + 6.dp.toPx())
                            )
                            drawCircle(
                                color = startHandleColor,
                                radius = 4.5.dp.toPx(),
                                center = Offset(xStart, topPad + 6.dp.toPx())
                            )
                        }
                        if (xEnd in 0f..w) {
                            drawLine(
                                color = bg,
                                start = Offset(xEnd, 0f),
                                end = Offset(xEnd, h),
                                strokeWidth = 4.dp.toPx()
                            )
                            drawLine(
                                color = endHandleColor,
                                start = Offset(xEnd, 0f),
                                end = Offset(xEnd, h),
                                strokeWidth = 2.dp.toPx()
                            )
                            drawCircle(
                                color = bg,
                                radius = 6.dp.toPx(),
                                center = Offset(xEnd, topPad + 6.dp.toPx())
                            )
                            drawCircle(
                                color = endHandleColor,
                                radius = 4.5.dp.toPx(),
                                center = Offset(xEnd, topPad + 6.dp.toPx())
                            )
                        }

                        // Fade In / Out envelopes
                        val totalDurMs = (slot.durationSeconds * 1000f).coerceAtLeast(1f)
                        val activeSpanPx = (xEnd - xStart).coerceAtLeast(1f)
                        val trimmedDurMs = (totalDurMs * (endTrim - startTrim)).coerceAtLeast(1f)
                        if (fadeInMs > 0.5f) {
                            val fiPx = ((fadeInMs / trimmedDurMs) * activeSpanPx).coerceAtMost(activeSpanPx)
                            drawLine(
                                color = fg,
                                start = Offset(xStart, midY),
                                end = Offset(xStart + fiPx, topPad + 4.dp.toPx()),
                                strokeWidth = 2.dp.toPx()
                            )
                        }
                        if (fadeOutMs > 0.5f) {
                            val foPx = ((fadeOutMs / trimmedDurMs) * activeSpanPx).coerceAtMost(activeSpanPx)
                            drawLine(
                                color = fadeOutColor,
                                start = Offset(xEnd - foPx, topPad + 4.dp.toPx()),
                                end = Offset(xEnd, midY),
                                strokeWidth = 2.dp.toPx()
                            )
                        }
                    }
                }
            }

            if (audio == null || audio.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 22.dp, start = 10.dp, end = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "NO USER SAMPLE • DRAG FROM ENGINES OR TAP [LOAD]/[DIR]",
                        color = dim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val peakDbText = remember(audio) {
                    if (audio != null && audio.isNotEmpty()) {
                        var peak = 0
                        for (s in audio) {
                            val a = abs(s.toInt())
                            if (a > peak) peak = a
                        }
                        val db = 20.0 * log10((peak / 32768.0).coerceAtLeast(1e-5))
                        " | ${com.dedanche.sp404companion.ui.screens.formatFixed(db, 1)}dB"
                    } else ""
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .background(bg.copy(alpha = 0.85f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${slot.padId} ${slot.name}",
                        color = fg,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${com.dedanche.sp404companion.ui.screens.formatFixed(slot.durationSeconds.toDouble(), 2)}s ${slot.sampleRate / 1000}k ${if (slot.channels == 2) "ST" else "MO"}$peakDbText",
                        color = dim,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (slot.isUserSample) {
                    Row(
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .background(bg.copy(alpha = 0.85f)),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        listOf(1f, 2f, 4f, 8f).forEach { z ->
                            val isSel = zoomLevel == z
                            Text(
                                text = "${z.toInt()}x",
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = if (isSel) contrastOnFill(accent, bg) else dim,
                                modifier = Modifier
                                    .background(if (isSel) accent else Color.Transparent)
                                    .clickable { zoomLevel = z }
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }

        if (slot.isUserSample) {
            Spacer(modifier = Modifier.height(4.dp))
            val selDuration = (endTrim - startTrim).coerceAtLeast(0f) * slot.durationSeconds
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("TRIM:", color = dim, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${(startTrim * 100).toInt()}%->${(endTrim * 100).toInt()}% (${com.dedanche.sp404companion.ui.screens.formatFixed(selDuration.toDouble(), 3)}s)",
                        color = accent,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    if (startTrim > 0.001f || endTrim < 0.999f) {
                        Text(
                            text = "[RST]",
                            color = fg,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { onTrimChange(0f, 1f) }
                        )
                    }
                }
            }
            RangeSlider(
                value = startTrim..endTrim,
                onValueChange = { range ->
                    val dStart = abs(range.start - startTrim)
                    val dEnd = abs(range.endInclusive - endTrim)
                    if (dEnd > dStart + 0.0005f) {
                        zoomAnchorHandle = TrDragHandle.END
                    } else if (dStart > dEnd + 0.0005f) {
                        zoomAnchorHandle = TrDragHandle.START
                    }
                    var s = range.start.coerceIn(0f, 0.99f)
                    var e = range.endInclusive.coerceIn(0.01f, 1f)
                    if (e - s < 0.01f) {
                        if (dEnd >= dStart) {
                            e = (s + 0.01f).coerceAtMost(1f)
                            s = (e - 0.01f).coerceAtLeast(0f)
                        } else {
                            s = (e - 0.01f).coerceAtLeast(0f)
                            e = (s + 0.01f).coerceAtMost(1f)
                        }
                    }
                    onTrimChange(s, e)
                },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = dim
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun TrAsciiPillButton(
    label: String,
    fg: Color,
    bg: Color,
    filled: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tr = LocalTrManagerSurface.current
    val shape = if (tr != null) RoundedCornerShape(6.dp) else RectangleShape
    val style = resolveTrButtonStyle(
        tr = tr,
        ink = fg,
        base = bg,
        enabled = enabled,
        active = filled,
        inactiveContent = fg,
        disabledContent = fg.copy(alpha = 0.35f)
    )
    val displayLabel = if (tr != null && label.startsWith("[") && label.endsWith("]")) {
        label.substring(1, label.length - 1)
    } else {
        label
    }
    Box(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(style.fill)
            .border(style.borderWidth, style.border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (tr != null) 8.dp else 4.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = displayLabel,
            color = style.content,
            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
            fontSize = if (tr != null) 11.sp else 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
