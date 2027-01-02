package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.PresetVaultFilter
import com.dedanche.sp404companion.core.usb.*
import com.dedanche.sp404companion.ui.viewmodel.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable

internal fun Modifier.panelScroll(scroll: ScrollState, color: Color): Modifier {
    if (!isDesktopPlatform) return verticalScroll(scroll)
    return drawWithContent {
        drawContent()
        val range = scroll.maxValue
        if (range > 0 && range != Int.MAX_VALUE && size.height > 0f) {
            val thumb = (size.height * size.height / (size.height + range))
                .coerceIn(minOf(20.dp.toPx(), size.height), size.height)
            val top = (size.height - thumb) * scroll.value / range
            drawRoundRect(
                color = color.copy(alpha = 0.75f),
                topLeft = Offset(size.width - 6.dp.toPx(), top),
                size = Size(3.dp.toPx(), thumb),
                cornerRadius = CornerRadius(2.dp.toPx())
            )
        }
    }.verticalScroll(scroll)
}

internal fun estimateNormalizedTweakValue(label: String, raw: String): Float {
    val clean = raw.trim().lowercase()
    if (clean.isEmpty() || clean == "---") return 0.5f
    val numeric = Regex("[-+]?\\d+(?:\\.\\d+)?").find(clean)?.value?.toFloatOrNull() ?: return 0.5f
    return when {
        clean.endsWith("%") -> (numeric / 100f).coerceIn(0f, 1f)
        clean.endsWith("k") -> {
            val hz = (numeric * 1000f).coerceIn(200f, 16000f)
            ((ln(hz) - ln(200f)) / (ln(16000f) - ln(200f))).coerceIn(0f, 1f)
        }
        clean.endsWith("ms") || label == "DEC" -> {
            val ms = numeric.coerceIn(20f, 4000f)
            ((ln(ms) - ln(20f)) / (ln(4000f) - ln(20f))).coerceIn(0f, 1f)
        }
        label == "RES" -> (numeric / 10f).coerceIn(0f, 1f)
        label == "PIT" || label == "NCLK" -> {
            if (clean.startsWith("+") || clean.startsWith("-")) {
                ((numeric + 12f) / 24f).coerceIn(0f, 1f)
            } else {
                val hz = numeric.coerceIn(30f, 2000f)
                ((ln(hz) - ln(30f)) / (ln(2000f) - ln(30f))).coerceIn(0f, 1f)
            }
        }
        else -> (numeric / 100f).coerceIn(0f, 1f)
    }
}

internal fun formatDesktopKnobValue(normalized: Float, spec: SynthKnobSpec): String {
    val core = SynthKnobBank.formatNormalized(normalized, spec)
    if (spec.isNote || spec.isInt) return core
    return when (spec.unit) {
        "Hz" -> "${core}Hz"
        "ms" -> if (core.endsWith("s")) core else "${core}ms"
        "%" -> "$core%"
        "st" -> "${core}st"
        else -> core
    }
}

@Composable
internal fun TweakSliderRow(
    parameter: TweakParameter,
    fg: Color,
    dim: Color,
    accent: Color,
    modifier: Modifier,
    enabled: Boolean
) {
    val tr = LocalTrManagerSurface.current
    val controlColor = if (enabled) (tr?.text ?: fg) else (tr?.muted ?: dim).copy(alpha = 0.4f)
    val valueColor = if (enabled) (tr?.accent ?: accent) else controlColor
    val modelNormalized = parameter.normalized
        ?: remember(parameter.label, parameter.value) {
            estimateNormalizedTweakValue(parameter.label, parameter.value)
        }
    val rowKey = parameter.stateKey ?: parameter.label
    var isDragging by remember(rowKey) { mutableStateOf(false) }
    var dragNorm by remember(rowKey) { mutableFloatStateOf(modelNormalized) }
    var pendingNorm by remember(rowKey) { mutableFloatStateOf(Float.NaN) }
    var commitBaseline by remember(rowKey) { mutableFloatStateOf(Float.NaN) }
    var commitSeq by remember(rowKey) { mutableIntStateOf(0) }
    LaunchedEffect(rowKey, modelNormalized) {
        if (isDragging) return@LaunchedEffect
        val pending = pendingNorm
        if (!pending.isNaN()) {
            val settled = kotlin.math.abs(modelNormalized - pending) <= 0.015f ||
                (!commitBaseline.isNaN() && kotlin.math.abs(modelNormalized - commitBaseline) > 0.0005f)
            if (settled) {
                pendingNorm = Float.NaN
                commitBaseline = Float.NaN
                dragNorm = modelNormalized
            }
        } else {
            dragNorm = modelNormalized
        }
    }
    LaunchedEffect(rowKey, commitSeq) {
        if (commitSeq > 0 && !pendingNorm.isNaN()) {
            val fast = kotlin.math.abs(modelNormalized - pendingNorm) <= 0.015f
            delay(if (fast) 120L else 1200L)
            if (!isDragging && !pendingNorm.isNaN()) {
                pendingNorm = Float.NaN
                commitBaseline = Float.NaN
                dragNorm = modelNormalized
            }
        }
    }
    val normalized = when {
        isDragging && parameter.onSetNormalized != null -> dragNorm
        !pendingNorm.isNaN() && parameter.onSetNormalized != null -> pendingNorm
        else -> modelNormalized
    }
    val displayValue = when {
        isDragging && parameter.formatPreview != null -> parameter.formatPreview.invoke(dragNorm)
        !pendingNorm.isNaN() && parameter.formatPreview != null -> parameter.formatPreview.invoke(pendingNorm)
        else -> parameter.value
    }

    val latestMinus by rememberUpdatedState(parameter.minus)
    val latestPlus by rememberUpdatedState(parameter.plus)
    val latestNorm by rememberUpdatedState(modelNormalized)
    val latestSet by rememberUpdatedState(parameter.onSetNormalized)
    val latestReset by rememberUpdatedState(parameter.resetNormalized)
    val latestStep by rememberUpdatedState(parameter.stepNormalized)
    val density = LocalDensity.current
    val stepPx = remember(density) { with(density) { 14.dp.toPx() } }

    val stepAction: (Int) -> Unit = { dir ->
        val direct = latestSet
        val step = latestStep
        if (direct != null && step != null) {
            val base = if (!pendingNorm.isNaN()) pendingNorm else latestNorm
            val next = (base + dir * step).coerceIn(0f, 1f)
            commitBaseline = latestNorm
            pendingNorm = next
            commitSeq++
            dragNorm = next
            direct(next)
        } else if (dir < 0) latestMinus() else latestPlus()
    }

    val rowShape = RoundedCornerShape(4.dp)
    val rowMod = if (tr != null) {
        modifier
            .clip(rowShape)
            .background(tr.panelLow)
            .border(1.dp, if (enabled) tr.border.copy(alpha = 0.7f) else tr.border.copy(alpha = 0.3f), rowShape)
            .padding(horizontal = 8.dp)
    } else {
        modifier
            .border(1.dp, if (enabled) dim else controlColor)
            .padding(horizontal = 8.dp)
    }
    Row(
        modifier = rowMod,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = parameter.label,
            color = if (enabled && parameter.resetNormalized?.let { kotlin.math.abs(normalized - it) > .001f } == true)
                valueColor else tr?.muted ?: dim,
            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
            fontSize = if (isDesktopPlatform) 12.sp else 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(if (isDesktopPlatform) 60.dp else 50.dp)
        )
        TweakStepButton(
            "[-]",
            "${parameter.label} −",
            controlColor,
            enabled,
            Modifier.widthIn(min = if (isDesktopPlatform) 44.dp else 30.dp).fillMaxHeight()
        ) { stepAction(-1) }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 6.dp)
                .then(
                    if (enabled) {
                        Modifier
                            .pointerInput(rowKey, parameter.resetNormalized != null) {
                                detectTapGestures(
                                    onDoubleTap = if (parameter.resetNormalized == null) null else { _ ->
                                        val reset = latestReset
                                        val direct = latestSet
                                        if (direct != null && reset != null) {
                                            commitBaseline = latestNorm
                                            pendingNorm = reset
                                            commitSeq++
                                            dragNorm = reset
                                            direct(reset)
                                        }
                                    },
                                    onTap = { offset ->
                                        val direct = latestSet
                                        val target = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        if (direct != null) {
                                            commitBaseline = latestNorm
                                            pendingNorm = target
                                            commitSeq++
                                            dragNorm = target
                                            direct(target)
                                        } else if (target >= latestNorm) latestPlus() else latestMinus()
                                    }
                                )
                            }
                            .pointerInput(rowKey) {
                                var accum = 0f
                                var currentDrag = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        accum = 0f
                                        if (latestSet != null) {
                                            currentDrag = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            dragNorm = currentDrag
                                            isDragging = true
                                        }
                                    },
                                    onDragEnd = {
                                        accum = 0f
                                        val direct = latestSet
                                        if (isDragging && direct != null) {
                                            commitBaseline = latestNorm
                                            pendingNorm = currentDrag
                                            commitSeq++
                                            isDragging = false
                                            direct(currentDrag)
                                        }
                                    },
                                    onDragCancel = {
                                        accum = 0f
                                        pendingNorm = Float.NaN
                                        commitBaseline = Float.NaN
                                        if (isDragging) isDragging = false
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        if (latestSet != null) {
                                            currentDrag = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            dragNorm = currentDrag
                                        } else {
                                            accum += dragAmount
                                            while (accum >= stepPx) {
                                                latestPlus()
                                                accum -= stepPx
                                            }
                                            while (accum <= -stepPx) {
                                                latestMinus()
                                                accum += stepPx
                                            }
                                        }
                                    }
                                )
                            }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                val trackH = 5.dp.toPx()
                val trackY = (size.height - trackH) / 2f
                val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                if (tr != null) {
                    // TR6S/TR8S Manager QSlider groove (#060707 + slate border)
                    drawRoundRect(
                        color = Color(0xFF060707),
                        topLeft = Offset(0f, trackY),
                        size = Size(size.width, trackH),
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        color = tr.border.copy(alpha = if (enabled) 0.8f else 0.35f),
                        topLeft = Offset(0f, trackY),
                        size = Size(size.width, trackH),
                        cornerRadius = corner,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                    )
                } else {
                    drawRect(
                        color = dim.copy(alpha = if (enabled) 0.35f else 0.18f),
                        topLeft = Offset(0f, trackY),
                        size = Size(size.width, trackH)
                    )
                }
                val fillX = (size.width * normalized).coerceIn(0f, size.width)
                if (parameter.bipolar) {
                    val zeroX = (size.width * parameter.zeroNormalized).coerceIn(0f, size.width)
                    val startX = minOf(zeroX, fillX)
                    val barW = kotlin.math.abs(fillX - zeroX)
                    if (barW > 0.5f) {
                        if (tr != null) {
                            drawRoundRect(
                                color = valueColor,
                                topLeft = Offset(startX, trackY),
                                size = Size(barW, trackH),
                                cornerRadius = corner
                            )
                        } else {
                            drawRect(
                                color = valueColor,
                                topLeft = Offset(startX, trackY),
                                size = Size(barW, trackH)
                            )
                        }
                    }
                    // Subtle zero-point center marker for bipolar sliders
                    drawRect(
                        color = (tr?.muted ?: dim).copy(alpha = if (enabled) 0.75f else 0.3f),
                        topLeft = Offset((zeroX - 1.dp.toPx()).coerceIn(0f, (size.width - 2.dp.toPx()).coerceAtLeast(0f)), trackY - 3.dp.toPx()),
                        size = Size(2.dp.toPx(), trackH + 6.dp.toPx())
                    )
                } else {
                    if (tr != null) {
                        drawRoundRect(
                            color = valueColor,
                            topLeft = Offset(0f, trackY),
                            size = Size(fillX, trackH),
                            cornerRadius = corner
                        )
                    } else {
                        drawRect(
                            color = valueColor,
                            topLeft = Offset(0f, trackY),
                            size = Size(fillX, trackH)
                        )
                    }
                }
                parameter.resetNormalized?.takeIf { it.isFinite() && kotlin.math.abs(it - normalized) > .001f }?.let { reference ->
                    val x = reference.coerceIn(0f, 1f) * size.width
                    drawLine((tr?.muted ?: dim).copy(alpha = .92f),
                        Offset(x, trackY - 4.dp.toPx()), Offset(x, trackY + trackH + 4.dp.toPx()), 2.dp.toPx())
                }
                val thumbW = if (tr != null) 12.dp.toPx() else 10.dp.toPx()
                val thumbX = (fillX - thumbW / 2f).coerceIn(0f, (size.width - thumbW).coerceAtLeast(0f))
                if (tr != null) {
                    // Metallic TR slider thumb matching gui_theme.py
                    val thumbCorner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            0f to Color(0xFFE8ECEC),
                            0.36f to tr.muted,
                            0.45f to tr.control,
                            1f to Color(0xFF090B0C)
                        ),
                        topLeft = Offset(thumbX, 0f),
                        size = Size(thumbW, size.height),
                        cornerRadius = thumbCorner
                    )
                    drawRoundRect(
                        color = Color(0xFF020303),
                        topLeft = Offset(thumbX, 0f),
                        size = Size(thumbW, size.height),
                        cornerRadius = thumbCorner,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                    )
                } else {
                    drawRect(
                        color = if (enabled) fg else controlColor,
                        topLeft = Offset(thumbX, 0f),
                        size = Size(thumbW, size.height)
                    )
                }
            }
        }
        TweakStepButton(
            "[+]",
            "${parameter.label} +",
            controlColor,
            enabled,
            Modifier.widthIn(min = if (isDesktopPlatform) 44.dp else 30.dp).fillMaxHeight()
        ) { stepAction(1) }
        Text(
            text = displayValue,
            color = valueColor,
            fontFamily = FontFamily.Monospace,
            fontSize = when {
                displayValue.length >= 9 -> 10.sp
                displayValue.length >= 8 -> 11.sp
                isDesktopPlatform -> 13.sp
                else -> 12.sp
            },
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(if (isDesktopPlatform) 72.dp else 56.dp)
        )
    }
}

internal data class TweakParameter(
    val label: String,
    val value: String,
    val minus: () -> Unit,
    val plus: () -> Unit,
    val normalized: Float? = null,
    val bipolar: Boolean = false,
    val zeroNormalized: Float = 0f,
    val resetNormalized: Float? = null,
    val stepNormalized: Float? = null,
    val onSetNormalized: ((Float) -> Unit)? = null,
    val formatPreview: ((Float) -> String)? = null,
    val stateKey: String? = null
)

@Composable
internal fun TweakStepButton(
    label: String, actionLabel: String, color: Color, enabled: Boolean, modifier: Modifier, onStep: () -> Unit
) {
    val tr = LocalTrManagerSurface.current
    val latestStep by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    val gestures = if (enabled) Modifier
        .semantics { onClick(label = actionLabel) { latestStep(); true } }
        .pointerInput(Unit) {
            detectTapGestures(onPress = {
                latestStep()
                val job = scope.launch {
                    delay(340)
                    while (true) {
                        latestStep()
                        delay(95)
                    }
                }
                try {
                    tryAwaitRelease()
                } finally {
                    job.cancel()
                }
            })
        } else Modifier
    Box(
        modifier = modifier.then(gestures)
            .heightIn(min = if (isDesktopPlatform) 44.dp else 30.dp)
            .then(
                if (tr != null) Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (enabled) tr.control else tr.panelLow)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(if (tr != null) label.removeSurrounding("[", "]") else label, color = color,
            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
            fontSize = if (isDesktopPlatform) 14.sp else 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}


@Composable
internal fun FmPadTimbreControls(
    patch: FmDrumPatch, padIndex: Int, fg: Color, dim: Color, accent: Color,
    editable: Boolean,
    onCycle: (FmPadParameter, Int) -> Unit
) {
    var operator by remember(padIndex) { mutableStateOf(1) }
    val shape = patch.operatorShape(operator)
    val disabledColor = dim.copy(alpha = 0.45f)
    val ctrlFg = if (editable) fg else disabledColor
    val ctrlBorder = if (editable) dim else disabledColor
    val ctrlAccent = if (editable) accent else disabledColor
    val algo = when (patch.algorithm) {
        FmAlgorithm.SERIAL_3_2_1 -> "SER"
        FmAlgorithm.PARALLEL_23_1 -> "PAR"
        FmAlgorithm.DUAL_CARRIER_1_2 -> "DUAL"
        FmAlgorithm.Y_BRANCH_3_TO_12 -> "YBR"
        FmAlgorithm.RING_MOD_12_3 -> "RNG"
        FmAlgorithm.DUAL_STACK_43_21 -> "STK"
        FmAlgorithm.PARALLEL_4_CARRIER -> "ADD"
        FmAlgorithm.CROSS_FB_METAL -> "XFB"
    }
    val stages = if (patch.refined) patch.filterStages == 2 else patch.resonance > 1.65f || abs(patch.filterEnvSemi) > 8f
    fun value(v: Float): String = "%.2f".format(Locale.ROOT, v).trimEnd('0').trimEnd('.')
    PadTimbreControl("[ALG $algo]", ctrlFg, ctrlBorder, editable, { onCycle(FmPadParameter.ALGORITHM, operator) })
    PadTimbreControl("[LP ${if (stages) 24 else 12} dB]", ctrlFg, ctrlBorder, editable, { onCycle(FmPadParameter.FILTER, operator) })
    PadTimbreControl("[OP $operator]", ctrlAccent, ctrlAccent, editable, { operator = operator % 4 + 1 })
    val waveform = shape.waveform.label.substringBefore(" (").uppercase(Locale.ROOT)
    PadTimbreControl("[$waveform]", ctrlFg, ctrlBorder, editable, { onCycle(FmPadParameter.WAVE, operator) })
    PadTimbreControl("[ATK ${value(shape.attackMs)}ms]", ctrlFg, ctrlBorder, editable, { onCycle(FmPadParameter.ATTACK, operator) })
    PadTimbreControl("[END ${(shape.endLevel * 100f).roundToInt()}%]", ctrlFg, ctrlBorder, editable, { onCycle(FmPadParameter.END, operator) })
    if (operator > 1) {
        val ratio = when (operator) { 2 -> patch.mod1Ratio; 3 -> patch.mod2Ratio; else -> patch.op4Ratio }
        val fixed = when (operator) { 2 -> patch.mod1FixedHz; 3 -> patch.mod2FixedHz; else -> patch.op4FixedHz }
        val index = when (operator) { 2 -> patch.mod1Index; 3 -> patch.mod2Index; else -> patch.op4Index }
        PadTimbreControl("[RATIO ×${value(ratio)}]", ctrlFg, ctrlBorder, editable, { onCycle(FmPadParameter.RATIO, operator) })
        PadTimbreControl("[FIX ${if (fixed > 0f) "${fixed.roundToInt()}Hz" else "OFF"}]", ctrlFg, ctrlBorder, editable, { onCycle(FmPadParameter.FIXED, operator) })
        PadTimbreControl("[IDX ${value(index)}]", ctrlFg, ctrlBorder, editable, { onCycle(FmPadParameter.INDEX, operator) })
    }
    if (patch.voice == DrumVoice.SNARE) {
        PadTimbreControl("[SHELL ${((patch.snareShellGain ?: .66f) * 100).roundToInt()}%]", ctrlFg, ctrlBorder, editable, { onCycle(FmPadParameter.SHELL, operator) })
        PadTimbreControl("[WIRES ${((patch.snareWireGain ?: 1f) * 100).roundToInt()}%]", ctrlFg, ctrlBorder, editable, { onCycle(FmPadParameter.WIRES, operator) })
    }
    PadTimbreControl("[FRM ${(patch.formantMix * 100f).roundToInt()}%]",
        if (patch.formantMix > 0.01f) ctrlAccent else ctrlFg, if (patch.formantMix > 0.01f) ctrlAccent else ctrlBorder,
        editable, { onCycle(FmPadParameter.FORMANT, operator) })
    PadTimbreControl("[LPG ${(patch.vactrolLpg * 100f).roundToInt()}%]",
        if (patch.vactrolLpg > 0.01f) ctrlAccent else ctrlFg, if (patch.vactrolLpg > 0.01f) ctrlAccent else ctrlBorder,
        editable, { onCycle(FmPadParameter.LPG, operator) })
    val gld = if (patch.modPitchSweepSemi == 0f) "OFF" else "%+.0fst".format(Locale.ROOT, patch.modPitchSweepSemi)
    PadTimbreControl("[GLD $gld]",
        if (patch.modPitchSweepSemi != 0f) ctrlAccent else ctrlFg, if (patch.modPitchSweepSemi != 0f) ctrlAccent else ctrlBorder,
        editable, { onCycle(FmPadParameter.MOD_GLIDE, operator) })
}

@Composable
internal fun PadTimbreControl(
    label: String, color: Color, border: Color, enabled: Boolean, onClick: () -> Unit,
    fill: Color = Color.Transparent
) {
    val tr = LocalTrManagerSurface.current
    val shape = if (tr != null) RoundedCornerShape(5.dp) else RoundedCornerShape(0.dp)
    val active = fill.alpha > 0.01f
    Box(
        modifier = Modifier
            .heightIn(min = if (isDesktopPlatform) 44.dp else 38.dp)
            .clip(shape)
            .background(
                when {
                    !enabled -> tr?.panelLow ?: fill
                    active -> fill
                    tr != null -> tr.control
                    else -> fill
                },
                shape
            )
            .border(
                1.dp,
                when {
                    !enabled -> (tr?.border ?: border).copy(alpha = 0.35f)
                    active -> border
                    tr != null -> tr.border
                    else -> border
                },
                shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(
                horizontal = if (isDesktopPlatform) 11.dp else 10.dp,
                vertical = if (isDesktopPlatform) 7.dp else 8.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (tr != null) label.removeSurrounding("[", "]") else label,
            color = if (tr != null && !enabled) tr.muted.copy(alpha = .55f) else color,
            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
            fontSize = if (isDesktopPlatform) 13.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
