package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.SynthKnobBank
import com.dedanche.sp404companion.core.audio.SynthKnobSpec
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.isEmptyCollectorSlot
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val TrTrackGreen = Color(0xFF008F3C)
private val TrActiveGreen = Color(0xFF00E863)
private val TrTickWhite = Color(0xFFECEFED)
private val TrLabelWhite = Color(0xFFD8DCD9)

/**
 * Android-only TR-style 4x2 rotary potentiometer panel rendered directly below the 16 pads
 * for every synthesis engine except `[OLD]`.
 */
@Composable
fun AsciiRotaryKnobPanel(
    state: GeneratorUiState,
    haptics: HapticFeedback,
    isLandscape: Boolean,
    bg: Color,
    fg: Color,
    onSetKnob: (specId: String, normalizedValue: Float) -> Unit,
    onLivePreview: ((specId: String, normalizedValue: Float) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val idx = state.selectedPadIndex.coerceIn(0, 15)
    val slot = state.activePads.getOrNull(idx)
    val pad = slot?.kitPad?.takeIf { !slot.isEmptyCollectorSlot() }
    val knobs = remember(pad) { SynthKnobBank.knobsForPad(pad) }
    if (pad == null || knobs.isEmpty()) return
    val supportsLivePreview = pad.drumPatch != null || pad.sub808Patch != null

    val isDarkBg = bg.luminance() < 0.5f
    val panelBg = if (isDarkBg) Color(0xFF050706) else bg
    val trackColor = if (isDarkBg) TrTrackGreen else fg.copy(alpha = 0.28f)
    val activeColor = if (isDarkBg) TrActiveGreen else Color(0xFF00A847)
    val tickColor = if (isDarkBg) TrTickWhite else Color(0xFF101612)
    val valueColor = if (isDarkBg) TrTickWhite else fg
    val labelColor = if (isDarkBg) TrLabelWhite else fg.copy(alpha = 0.85f)

    val knobSize = if (isLandscape) 40.dp else 52.dp
    val rowSpacing = if (isLandscape) 3.dp else 7.dp
    val vertPad = if (isLandscape) 3.dp else 6.dp
    val canEdit = !state.isExporting

    val rows = remember(knobs) { knobs.chunked(4) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(panelBg)
            .padding(horizontal = 4.dp, vertical = vertPad),
        verticalArrangement = Arrangement.spacedBy(rowSpacing)
    ) {
        for (rowSpecs in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for (spec in rowSpecs) {
                    val norm = remember(pad, spec.id) { SynthKnobBank.readNormalized(pad, spec) }
                    val formatted = remember(pad, spec.id) { SynthKnobBank.formatValue(pad, spec) }
                    TrRotaryKnobCell(
                        padIndex = idx,
                        spec = spec,
                        modelNorm = norm,
                        modelFormatted = formatted,
                        knobSize = knobSize,
                        compact = isLandscape,
                        enabled = canEdit,
                        trackColor = trackColor,
                        activeColor = activeColor,
                        tickColor = tickColor,
                        valueColor = valueColor,
                        labelColor = labelColor,
                        hapticsEnabled = state.hapticsEnabled,
                        haptics = haptics,
                        onCommit = { nextNorm -> onSetKnob(spec.id, nextNorm) },
                        onLivePreview = if (supportsLivePreview && onLivePreview != null) {
                            { nextNorm -> onLivePreview(spec.id, nextNorm) }
                        } else null,
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(4 - rowSpecs.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TrRotaryKnobCell(
    padIndex: Int,
    spec: SynthKnobSpec,
    modelNorm: Float,
    modelFormatted: String,
    knobSize: Dp,
    compact: Boolean,
    enabled: Boolean,
    trackColor: Color,
    activeColor: Color,
    tickColor: Color,
    valueColor: Color,
    labelColor: Color,
    hapticsEnabled: Boolean,
    haptics: HapticFeedback,
    onCommit: (Float) -> Unit,
    onLivePreview: ((Float) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var isDragging by remember(padIndex, spec.id) { mutableStateOf(false) }
    var dragNorm by remember(padIndex, spec.id) { mutableStateOf(modelNorm) }
    LaunchedEffect(padIndex, spec.id, modelNorm) {
        if (!isDragging) dragNorm = modelNorm
    }
    val currentOnCommit by rememberUpdatedState(onCommit)
    val currentOnLivePreview by rememberUpdatedState(onLivePreview)
    val currentDragNorm by rememberUpdatedState(dragNorm)
    val currentModelNorm by rememberUpdatedState(modelNorm)
    val density = LocalDensity.current
    val dragRangePx = with(density) { (if (compact) 140.dp else 180.dp).toPx() }

    val displayNorm = if (isDragging) dragNorm else modelNorm
    val displayText = if (isDragging) SynthKnobBank.formatNormalized(dragNorm, spec) else modelFormatted
    val zeroNorm = remember(spec) {
        if (spec.bipolar && spec.max > spec.min) ((0f - spec.min) / (spec.max - spec.min)).coerceIn(0f, 1f) else 0f
    }

    val valueFontSize = if (compact) 9.sp else 11.5.sp
    val labelFontSize = if (compact) 8.5.sp else 10.sp

    Column(
        modifier = modifier
            .pointerInput(padIndex, spec.id, enabled, dragRangePx) {
                if (!enabled) return@pointerInput
                var lastPreviewMs = 0L
                var crossedZeroArmed = true
                detectVerticalDragGestures(
                    onDragStart = {
                        dragNorm = currentModelNorm
                        lastPreviewMs = PlatformClock.uptimeMillis()
                        crossedZeroArmed = abs(currentModelNorm - zeroNorm) > 0.03f
                        isDragging = true
                    },
                    onDragEnd = {
                        isDragging = false
                        currentOnCommit(currentDragNorm)
                    },
                    onDragCancel = {
                        isDragging = false
                        dragNorm = currentModelNorm
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val prev = dragNorm
                        val next = (prev - dragAmount / dragRangePx).coerceIn(0f, 1f)
                        if (abs(next - prev) > 0.0005f) {
                            if (spec.bipolar && hapticsEnabled) {
                                val nearZero = abs(next - zeroNorm) <= 0.025f
                                val crossed = (prev < zeroNorm && next >= zeroNorm) || (prev > zeroNorm && next <= zeroNorm)
                                if (crossed || (nearZero && crossedZeroArmed)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    crossedZeroArmed = false
                                } else if (!nearZero && abs(next - zeroNorm) > 0.06f) {
                                    crossedZeroArmed = true
                                }
                            }
                            dragNorm = next
                            val live = currentOnLivePreview
                            if (live != null) {
                                val now = PlatformClock.uptimeMillis()
                                if (now - lastPreviewMs >= 240L) {
                                    lastPreviewMs = now
                                    live(next)
                                }
                            }
                        }
                    }
                )
            }
            .pointerInput(padIndex, spec.id, enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onDoubleTap = {
                        val resetNorm = SynthKnobBank.defaultNormalized(spec)
                        dragNorm = resetNorm
                        if (hapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        currentOnCommit(resetNorm)
                    }
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(knobSize),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(knobSize)) {
                val diameter = size.minDimension
                val strokePx = diameter * 0.105f
                val inset = strokePx * 0.85f
                val arcDiameter = diameter - inset * 2f
                val topLeft = Offset((size.width - arcDiameter) / 2f, (size.height - arcDiameter) / 2f)
                val arcSize = Size(arcDiameter, arcDiameter)
                val radius = arcDiameter / 2f
                val center = Offset(size.width / 2f, size.height / 2f)

                val startAngle = 135f
                val totalSweep = 270f
                val alphaScale = if (enabled) 1f else 0.42f

                // Subtle active glow ring while actively dragging on touchscreens
                if (isDragging && enabled) {
                    drawArc(
                        color = activeColor.copy(alpha = 0.28f),
                        startAngle = startAngle,
                        sweepAngle = totalSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx * 1.9f, cap = StrokeCap.Butt)
                    )
                }

                // Unfilled TR emerald track arc (crisp flat butt caps)
                drawArc(
                    color = trackColor.copy(alpha = trackColor.alpha * alphaScale),
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                )

                // Active luminous green arc (from 0 for unipolar, from zero-point for bipolar)
                val valueAngle = startAngle + displayNorm * totalSweep
                val (activeStart, activeSweep) = if (spec.bipolar) {
                    val zeroAngle = startAngle + zeroNorm * totalSweep
                    if (valueAngle >= zeroAngle) zeroAngle to (valueAngle - zeroAngle)
                    else valueAngle to (zeroAngle - valueAngle)
                } else {
                    startAngle to (displayNorm * totalSweep)
                }
                if (activeSweep > 0.8f) {
                    drawArc(
                        color = activeColor.copy(alpha = activeColor.alpha * alphaScale),
                        startAngle = activeStart,
                        sweepAngle = activeSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                    )
                }

                // Crisp off-white radial indicator tick straddling the arc
                val angleRad = valueAngle * (PI.toFloat() / 180f)
                val cosA = cos(angleRad)
                val sinA = sin(angleRad)
                val innerR = radius - strokePx * 0.72f
                val outerR = radius + strokePx * 0.72f
                val tickStroke = strokePx * 0.72f
                drawLine(
                    color = tickColor.copy(alpha = tickColor.alpha * alphaScale),
                    start = Offset(center.x + innerR * cosA, center.y + innerR * sinA),
                    end = Offset(center.x + outerR * cosA, center.y + outerR * sinA),
                    strokeWidth = tickStroke,
                    cap = StrokeCap.Butt
                )
            }

            Text(
                text = displayText,
                color = if (enabled) valueColor else valueColor.copy(alpha = 0.42f),
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = valueFontSize,
                letterSpacing = if (compact) (-0.3).sp else 0.sp,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(if (compact) 0.dp else 1.dp))

        Text(
            text = spec.label,
            color = if (enabled) labelColor else labelColor.copy(alpha = 0.42f),
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = labelFontSize,
            letterSpacing = 0.3.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            textAlign = TextAlign.Center
        )
    }
}
