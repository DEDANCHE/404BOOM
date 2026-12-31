package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.focusable
import androidx.compose.foundation.border
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.MalletArticulation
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
 * for every synthesis engine (including `[OLD]`).
 */
@Composable
fun AsciiRotaryKnobPanel(
    state: GeneratorUiState,
    original: com.dedanche.sp404companion.core.audio.KitPad?,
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
    val knobStructureKey = pad?.let {
        buildString(96) {
            append(state.activeTab).append('|').append(it.padIndex).append('|')
            it.drumPatch?.let { p ->
                append("VA:").append(p.voice.ordinal).append(':').append(p.rhythmModel?.ordinal ?: -1)
                if (p.rhythmModel == com.dedanche.sp404companion.core.audio.VaRhythmModel.TR606) append(':').append(p.seed)
                append(';')
            }
            it.fmPatch?.let { p -> append("FM:").append(p.voice.ordinal).append(';') }
            it.modalPatch?.let { p -> append("MDL:").append(p.voice.ordinal).append(';') }
            it.hybridPatch?.let { p -> append("HYB:").append(p.voice.ordinal).append(':').append(p.bodyMode.ordinal).append(':').append(p.transientMode.ordinal).append(':').append(p.fmIndex > 0f).append(';') }
            it.chipPatch?.let { p ->
                append("CHP:").append(p.voice.ordinal)
                    .append(':').append(p.waveform.ordinal)
                    .append(':').append(p.hasRegisterNoiseBlend)
                    .append(':').append(p.dmgApu)
                    .append(':').append(p.megaDrivePsg)
                    .append(':').append(p.sid6581)
                    .append(':').append(p.ay38910)
                    .append(':').append(p.huc6280)
                    .append(':').append(p.sid8580)
                    .append(':').append(p.saa1099)
                    .append(':').append(p.amigaPaula)
                    .append(':').append(p.pokeyProgramVersion)
                    .append(':').append(p.nesProgramVersion)
                    .append(':').append(p.nesExpansionProfile.ordinal)
                    .append(';')
            }
            it.additivePatch?.let { p -> append("ADD:").append(p.voice.ordinal).append(';') }
            it.percPatch?.let { p -> append("PRC:").append(p.body.ordinal).append(';') }
            it.membranePatch?.let { p -> append("MEM:").append(p.role.ordinal).append(';') }
            it.africanPercPatch?.let { p -> append("AFR:").append(p.voiceType.ordinal).append(';') }
            it.asianPercPatch?.let { p -> append("ASI:").append(p.voiceType.ordinal).append(':').append(p.supportsOmbak).append(';') }
            it.malletPatch?.let { p -> append("MLT:").append(p.instrument.ordinal).append(':').append(p.buzzControlAvailable).append(';') }
            it.vintageDrumPatch?.let { p -> append("OLD:").append(p.presetId).append(':').append(p.isMachineVoice).append(';') }
            it.sub808Patch?.let { p ->
                append("808:").append(p.glideFromNote != null)
                    .append(':').append(p.ladderFilter)
                    .append(':').append(p.genre?.name).append(';')
            }
        }
    }
    val knobs = remember(knobStructureKey) { SynthKnobBank.knobsForPad(pad) }
    if (pad == null || knobs.isEmpty()) return
    val supportsLivePreview = pad.drumPatch != null || pad.sub808Patch != null

    val isDarkBg = bg.luminance() < 0.5f
    val panelBg = if (isDarkBg) Color(0xFF050706) else bg
    val trackColor = if (isDarkBg) TrTrackGreen else fg.copy(alpha = 0.28f)
    val activeColor = if (isDarkBg) TrActiveGreen else Color(0xFF00A847)
    val tickColor = if (isDarkBg) TrTickWhite else Color(0xFF101612)
    val valueColor = if (isDarkBg) TrTickWhite else fg
    val labelColor = if (isDarkBg) TrLabelWhite else fg.copy(alpha = 0.85f)

    val rowSpacing = if (isLandscape) 4.dp else 6.dp
    val vertPad = if (isLandscape) 3.dp else 4.dp
    val canEdit = !state.isExporting

    val rows = remember(knobs) { knobs.chunked(4) }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(panelBg)
            .padding(horizontal = 4.dp, vertical = vertPad)
    ) {
        val perCol = (maxWidth - 8.dp) / 4f
        val knobSize = if (state.isChipTab && rows.size == 1) {
            val cap = if (isLandscape) 76.dp else 104.dp
            minOf(perCol - 4.dp, maxHeight - 22.dp, cap).coerceAtLeast(32.dp)
        } else if (isLandscape) {
            val fromWidth = (perCol - 12.dp).coerceIn(42.dp, 56.dp)
            if (constraints.hasBoundedHeight && maxHeight > 0.dp) {
                minOf(fromWidth, ((maxHeight - 28.dp) / 2f).coerceIn(40.dp, 56.dp))
            } else {
                fromWidth
            }
        } else {
            val fromWidth = (perCol - 10.dp).coerceIn(62.dp, 80.dp)
            if (constraints.hasBoundedHeight && maxHeight > 0.dp) {
                minOf(fromWidth, ((maxHeight - 36.dp) / 2f).coerceIn(56.dp, 80.dp))
            } else {
                fromWidth
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(rowSpacing)
        ) {
            for (rowSpecs in rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    for (spec in rowSpecs) {
                        val norm = remember(state.activeTab, pad, spec.id) { SynthKnobBank.readNormalized(pad, spec) }
                        val formatted = remember(state.activeTab, pad, spec.id) { SynthKnobBank.formatValue(pad, spec) }
                        TrRotaryKnobCell(
                            activeTab = state.activeTab,
                            padIndex = idx,
                            spec = spec,
                            modelNorm = norm,
                            resetValue = if (state.isChipTab) SynthKnobBank.readNormalized(original ?: pad, spec) else SynthKnobBank.defaultNormalized(spec),
                            modelFormatted = formatted,
                            knobSize = knobSize,
                            compact = isLandscape,
                            enabled = canEdit && when (spec.id) {
                                "mlt.motor" -> pad.malletPatch?.articulation != MalletArticulation.DEAD_STROKE
                                "mlt.mdep" -> (pad.malletPatch?.motorHz ?: 0f) > 0f
                                else -> true
                            },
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
}

@Composable
private fun TrRotaryKnobCell(
    activeTab: Int,
    padIndex: Int,
    spec: SynthKnobSpec,
    modelNorm: Float,
    resetValue: Float,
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
    var isDragging by remember(activeTab, padIndex, spec.id, spec.label) { mutableStateOf(false) }
    var dragNorm by remember(activeTab, padIndex, spec.id, spec.label) { mutableFloatStateOf(modelNorm) }
    var pendingNorm by remember(activeTab, padIndex, spec.id, spec.label) { mutableFloatStateOf(Float.NaN) }
    var commitSeq by remember(activeTab, padIndex, spec.id, spec.label) { mutableIntStateOf(0) }
    var commitBaseline by remember(activeTab, padIndex, spec.id, spec.label) { mutableFloatStateOf(Float.NaN) }
    LaunchedEffect(activeTab, padIndex, spec.id, spec.label, modelNorm) {
        if (isDragging) return@LaunchedEffect
        val pending = pendingNorm
        if (!pending.isNaN()) {
            val settled = abs(modelNorm - pending) <= 0.015f ||
                (!commitBaseline.isNaN() && abs(modelNorm - commitBaseline) > 0.0005f)
            if (settled) {
                pendingNorm = Float.NaN
                commitBaseline = Float.NaN
                dragNorm = modelNorm
            }
        } else {
            dragNorm = modelNorm
        }
    }
    LaunchedEffect(activeTab, padIndex, spec.id, spec.label, commitSeq) {
        if (commitSeq > 0 && !pendingNorm.isNaN()) {
            val fastSettle = abs(modelNorm - pendingNorm) <= 0.015f
            delay(if (fastSettle) 120L else 1200L)
            if (!isDragging && !pendingNorm.isNaN()) {
                pendingNorm = Float.NaN
                commitBaseline = Float.NaN
                dragNorm = modelNorm
            }
        }
    }
    val currentOnCommit by rememberUpdatedState(onCommit)
    val currentOnLivePreview by rememberUpdatedState(onLivePreview)
    val currentModelNorm by rememberUpdatedState(modelNorm)
    val currentSpec by rememberUpdatedState(spec)
    val resetNorm by rememberUpdatedState(resetValue)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val currentHaptics by rememberUpdatedState(haptics)
    val density = LocalDensity.current
    val dragRangePx = with(density) { (if (compact) 140.dp else 180.dp).toPx() }

    val displayText by remember(activeTab, padIndex, spec.id, spec.label, modelFormatted) {
        derivedStateOf {
            when {
                isDragging -> SynthKnobBank.formatNormalized(dragNorm, currentSpec)
                !pendingNorm.isNaN() -> SynthKnobBank.formatNormalized(pendingNorm, currentSpec)
                else -> modelFormatted
            }
        }
    }
    val zeroNorm = remember(spec) {
        if (spec.bipolar && spec.max > spec.min) ((0f - spec.min) / (spec.max - spec.min)).coerceIn(0f, 1f) else 0f
    }
    val currentZeroNorm by rememberUpdatedState(zeroNorm)

    val valueFontSize = (knobSize.value * 0.18f).coerceIn(9.5f, 14f).sp
    val labelFontSize = (knobSize.value * 0.155f).coerceIn(9f, 12f).sp
    var keyboardFocus by remember { mutableStateOf(false) }
    val referenceText = remember(spec, resetValue) { SynthKnobBank.formatNormalized(resetValue, spec) }
    val changed by remember(resetNorm, modelNorm) {
        derivedStateOf {
            abs((if (isDragging) dragNorm else if (pendingNorm.isNaN()) modelNorm else pendingNorm) - resetNorm) > .001f
        }
    }
    val details by remember(spec.label, referenceText) {
        derivedStateOf {
            if (changed) "${spec.label} · $displayText · RESET $referenceText" else "${spec.label} · $displayText"
        }
    }

    Column(
        modifier = modifier
            .semantics { stateDescription = details }
            .onPreviewKeyEvent { event ->
                if (!enabled || isDragging || event.type != KeyEventType.KeyDown ||
                    event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return@onPreviewKeyEvent false
                val delta = when (event.key) {
                    Key.DirectionLeft, Key.DirectionDown -> -1f
                    Key.DirectionRight, Key.DirectionUp -> 1f
                    else -> return@onPreviewKeyEvent false
                }
                val base = if (pendingNorm.isNaN()) modelNorm else pendingNorm
                val step = if ((spec.isInt || spec.isNote) && spec.max > spec.min) {
                    1f / (spec.max - spec.min)
                } else if (event.isShiftPressed) .001f else .01f
                val next = (base + delta * step).coerceIn(0f, 1f)
                if (next != base) {
                    commitBaseline = modelNorm
                    pendingNorm = next
                    commitSeq++
                    currentOnCommit(next)
                }
                true
            }
            .then(if (keyboardFocus) Modifier.border(1.dp, labelColor) else Modifier)
            .onFocusChanged { keyboardFocus = it.isFocused }
            .focusable(enabled = enabled && isDesktopPlatform)
            .pointerInput(activeTab, padIndex, spec.id, spec.label, enabled, dragRangePx) {
                if (!enabled) return@pointerInput
                var lastPreviewMs = 0L
                var crossedZeroArmed = true
                var startX = 0f
                val fineDistance = 36.dp.toPx()
                detectVerticalDragGestures(
                    onDragStart = { point ->
                        startX = point.x
                        val startNorm = if (!pendingNorm.isNaN()) pendingNorm else currentModelNorm
                        dragNorm = startNorm
                        lastPreviewMs = PlatformClock.uptimeMillis()
                        crossedZeroArmed = abs(startNorm - currentZeroNorm) > 0.03f
                        isDragging = true
                    },
                    onDragEnd = {
                        val committed = dragNorm
                        commitBaseline = currentModelNorm
                        pendingNorm = committed
                        commitSeq++
                        isDragging = false
                        currentOnCommit(committed)
                    },
                    onDragCancel = {
                        isDragging = false
                        pendingNorm = Float.NaN
                        commitBaseline = Float.NaN
                        dragNorm = currentModelNorm
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val prev = dragNorm
                        // Pull sideways while dragging to progressively slow the vertical adjustment.
                        val fine = (abs(change.position.x - startX) / fineDistance - .5f).coerceIn(0f, 1f)
                        val next = (prev - dragAmount / (dragRangePx * (1f + 7f * fine))).coerceIn(0f, 1f)
                        if (abs(next - prev) > .00001f) {
                            val z = currentZeroNorm
                            if (currentSpec.bipolar && currentHapticsEnabled) {
                                val nearZero = abs(next - z) <= 0.025f
                                val crossed = (prev < z && next >= z) || (prev > z && next <= z)
                                if (crossed || (nearZero && crossedZeroArmed)) {
                                    currentHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    crossedZeroArmed = false
                                } else if (!nearZero && abs(next - z) > 0.06f) {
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
            .pointerInput(activeTab, padIndex, spec.id, spec.label, enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onDoubleTap = {
                        commitBaseline = currentModelNorm
                        pendingNorm = resetNorm
                        commitSeq++
                        dragNorm = resetNorm
                        if (currentHapticsEnabled) {
                            currentHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
            TrRotaryArcCanvas(
                knobSize = knobSize,
                bipolar = spec.bipolar,
                zeroNorm = zeroNorm,
                enabled = enabled,
                trackColor = trackColor,
                activeColor = activeColor,
                tickColor = tickColor,
                normProvider = {
                    when {
                        isDragging -> dragNorm
                        !pendingNorm.isNaN() -> pendingNorm
                        else -> modelNorm
                    }
                },
                isDraggingProvider = { isDragging }
            )

            Text(
                text = displayText,
                color = when {
                    !enabled -> valueColor.copy(alpha = .42f)
                    changed -> activeColor
                    else -> valueColor
                },
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = valueFontSize,
                letterSpacing = if (compact) (-0.3).sp else 0.sp,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(if (compact) 0.dp else 1.dp))

        DesktopTooltip(text = details) {
            Text(
                text = if (!isDesktopPlatform && isDragging && changed) "↺ $referenceText" else spec.label,
                color = if (enabled) labelColor else labelColor.copy(alpha = 0.42f),
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = labelFontSize,
                letterSpacing = 0.3.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Draw-phase-isolated knob arc canvas: reads drag state inside the draw lambda so
 * vertical drags never trigger layout or recomposition of sibling knobs or text.
 */
@Composable
private fun TrRotaryArcCanvas(
    knobSize: Dp,
    bipolar: Boolean,
    zeroNorm: Float,
    enabled: Boolean,
    trackColor: Color,
    activeColor: Color,
    tickColor: Color,
    normProvider: () -> Float,
    isDraggingProvider: () -> Boolean
) {
    Canvas(modifier = Modifier.size(knobSize)) {
        val displayNorm = normProvider()
        val dragging = isDraggingProvider()
        val diameter = size.minDimension
        val strokePx = diameter * 0.095f
        val inset = strokePx * 0.85f
        val arcDiameter = diameter - inset * 2f
        val topLeft = Offset((size.width - arcDiameter) / 2f, (size.height - arcDiameter) / 2f)
        val arcSize = Size(arcDiameter, arcDiameter)
        val radius = arcDiameter / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        val startAngle = 135f
        val totalSweep = 270f
        val alphaScale = if (enabled) 1f else 0.42f

        if (dragging && enabled) {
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

        drawArc(
            color = trackColor.copy(alpha = trackColor.alpha * alphaScale),
            startAngle = startAngle,
            sweepAngle = totalSweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Butt)
        )

        val valueAngle = startAngle + displayNorm * totalSweep
        val activeStart: Float
        val activeSweep: Float
        if (bipolar) {
            val zeroAngle = startAngle + zeroNorm * totalSweep
            if (valueAngle >= zeroAngle) {
                activeStart = zeroAngle
                activeSweep = valueAngle - zeroAngle
            } else {
                activeStart = valueAngle
                activeSweep = zeroAngle - valueAngle
            }
        } else {
            activeStart = startAngle
            activeSweep = displayNorm * totalSweep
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
}
