package com.dedanche.sp404companion.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun AsciiPadBlenderModal(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    headerBorderBrush: Brush,
    viewModel: RandomPadGeneratorViewModel,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    DisposableEffect(viewModel, state.activeCollectorBankIndex) {
        onDispose { viewModel.cancelBlendPreview() }
    }
    val pads = state.currentCollectorBank
    val firstFilled = pads.indexOfFirst { !it.isEmptyCollectorSlot() }.coerceAtLeast(0)
    val secondFilled = pads.indexOfFirst { it.index != firstFilled && !it.isEmptyCollectorSlot() }
        .let { if (it >= 0) it else firstFilled }
    val filledIndices = remember(pads) { pads.mapIndexedNotNull { idx, slot -> idx.takeIf { !slot.isEmptyCollectorSlot() } } }
    val firstEmpty = pads.indexOfFirst { it.isFreeCollectorSlot() }.takeIf { it >= 0 }
        ?: state.selectedPadIndex.takeIf { it in filledIndices } ?: firstFilled
    var slotA by remember(state.activeCollectorBankIndex) { mutableIntStateOf(firstFilled) }
    var slotB by remember(state.activeCollectorBankIndex) { mutableIntStateOf(secondFilled) }
    var targetSlot by remember(state.activeCollectorBankIndex) { mutableIntStateOf(firstEmpty) }
    var crossoverHz by remember { mutableFloatStateOf(240f) }
    var gainA by remember { mutableFloatStateOf(1.0f) }
    var gainB by remember { mutableFloatStateOf(1.0f) }
    var invertB by remember { mutableStateOf(false) }
    var blendColor by remember { mutableStateOf(MasterColorMode.CLEAN) }
    var blendName by remember { mutableStateOf("") }

    val target = pads.getOrNull(targetSlot)
    val targetProtected = target == null || target.collectorRecovery != null || target.collectorMemoryDeferred
    val targetOccupied = target?.isEmptyCollectorSlot() == false
    val padA = pads.getOrNull(slotA)?.kitPad
    val padB = pads.getOrNull(slotB)?.kitPad
    val canBlend = padA != null && padB != null && padA.pcm.isNotEmpty() && padB.pcm.isNotEmpty() && !state.isExporting
    val canCommit = canBlend && !targetProtected
    val blendConfig = PadBlendConfig(
        transientGain = gainA,
        bodyGain = gainB,
        crossoverHz = crossoverHz,
        phaseInvertBody = invertB,
        colorMode = blendColor
    )

    val tr = LocalTrManagerSurface.current
    val modalShape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(modalShape)
            .background(tr?.window ?: bg.copy(alpha = 0.97f), modalShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .border(if (tr != null) BorderStroke(1.dp, tr.border) else BorderStroke(2.dp, headerBorderBrush), modalShape)
            .imePadding()
            .padding(if (tr != null) 16.dp else 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (tr != null) {
                DialogHeading("Pad blender", "Transient + body", onClose = onDismiss)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "+-- [SP404MK2] TRANSIENT + BODY BLENDER --+",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "[X]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .clickable { onDismiss() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (filledIndices.isEmpty()) {
                Text(
                    text = "BANK IS EMPTY • DRAG PADS FROM [PG1-4] OR IMPORT WAV FIRST.",
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent)
                        .padding(6.dp)
                )
            }

            OptionRow(
                label = "A (TRANSIENT/TOP)",
                value = "[P%02d: %s]".format(Locale.ROOT, slotA + 1, padA?.name?.uppercase() ?: "EMPTY"),
                fg = fg,
                valueColor = accent,
                dim = dim
            ) {
                if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                slotA = if (filledIndices.isNotEmpty()) {
                    val pos = filledIndices.indexOf(slotA)
                    filledIndices[(pos + 1) % filledIndices.size]
                } else (slotA + 1) % 16
            }
            OptionRow(
                label = "B (BODY/SUB)",
                value = "[P%02d: %s]".format(Locale.ROOT, slotB + 1, padB?.name?.uppercase() ?: "EMPTY"),
                fg = fg,
                valueColor = accent,
                dim = dim
            ) {
                if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                slotB = if (filledIndices.isNotEmpty()) {
                    val pos = filledIndices.indexOf(slotB)
                    filledIndices[(pos + 1) % filledIndices.size]
                } else (slotB + 1) % 16
            }
            OptionRow(
                label = "TARGET OUTPUT PAD",
                value = "[P%02d • %s]".format(Locale.ROOT, targetSlot + 1, if (targetProtected) "PROTECTED" else if (targetOccupied) "OVERWRITE" else "EMPTY"),
                fg = fg,
                valueColor = if (targetOccupied) accent else fg,
                dim = dim
            ) {
                targetSlot = (1..pads.size).map { (targetSlot + it) % pads.size }
                    .firstOrNull { pads[it].isFreeCollectorSlot() || it in filledIndices } ?: targetSlot
            }
            OptionRow(
                label = "LR4 CROSSOVER",
                value = if (crossoverHz <= 30f) "[FULL LAYER]" else "[${crossoverHz.roundToInt()} HZ]",
                fg = fg,
                valueColor = accent,
                dim = dim
            ) {
                val opts = listOf(0f, 120f, 240f, 450f, 900f)
                crossoverHz = opts[(opts.indexOf(crossoverHz) + 1) % opts.size]
            }
            OptionRow(
                label = "GAIN A / B",
                value = "[A:${String.format(Locale.ROOT, "%.1f", gainA)} / B:${String.format(Locale.ROOT, "%.1f", gainB)}]",
                fg = fg,
                valueColor = fg,
                dim = dim
            ) {
                val combos = listOf(1.0f to 1.0f, 1.3f to 0.9f, 0.8f to 1.3f, 0.6f to 1.0f, 1.0f to 0.6f)
                val curIdx = combos.indexOfFirst { it.first == gainA && it.second == gainB }
                val next = combos[(curIdx + 1) % combos.size]
                gainA = next.first
                gainB = next.second
            }
            OptionRow(
                label = "PHASE INVERT B",
                value = if (invertB) "[180 DEG]" else "[0 DEG]",
                fg = fg,
                valueColor = if (invertB) accent else fg,
                dim = dim
            ) {
                invertB = !invertB
            }
            OptionRow(
                label = "BLEND COLOR",
                value = "[${blendColor.label}]",
                fg = fg,
                valueColor = accent,
                dim = dim
            ) {
                val list = MasterColorMode.entries
                blendColor = list[(list.indexOf(blendColor) + 1) % list.size]
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, dim)
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                if (blendName.isEmpty()) {
                    Text("CUSTOM PAD NAME (OPTIONAL)...", color = dim, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                BasicTextField(
                    value = blendName,
                    onValueChange = { blendName = it.take(18) },
                    singleLine = true,
                    textStyle = TextStyle(color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "[ AUDITION ]",
                    color = if (canBlend) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, if (canBlend) fg else dim)
                        .clickable(enabled = canBlend) {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (padA != null && padB != null) {
                                viewModel.previewBlendedPad(padA, padB, blendConfig)
                            }
                        }
                        .padding(vertical = 8.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                val commitBlendStyle = resolveTrButtonStyle(LocalTrManagerSurface.current, accent, bg, canCommit, active = false, primary = true, disabledContent = dim)
                Text(
                    text = "[ COMMIT -> P%02d%s ]".format(Locale.ROOT, targetSlot + 1, if (targetOccupied) "*" else ""),
                    color = commitBlendStyle.content,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .background(if (canCommit) commitBlendStyle.fill else bg)
                        .border(commitBlendStyle.borderWidth, if (canCommit) commitBlendStyle.border else dim)
                        .clickable(enabled = canCommit) {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (padA != null && padB != null) {
                                viewModel.commitBlendedPad(padA, padB, targetSlot, blendConfig, blendName)
                                onDismiss()
                            }
                        }
                        .padding(vertical = 8.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun AsciiSampleChopModal(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    headerBorderBrush: Brush,
    viewModel: RandomPadGeneratorViewModel
) {
    val importedAudio = state.importedSampleAudio ?: return
    val haptics = LocalHapticFeedback.current
    var chopMode by remember(importedAudio) { mutableStateOf(ChopMode.TRANSIENT_AUTO) }
    var sensitivity by remember(importedAudio) { mutableFloatStateOf(0.45f) }
    var pitchSemis by remember(importedAudio) { mutableFloatStateOf(0f) }
    var chopColor by remember(importedAudio) { mutableStateOf(state.masterColorMode) }
    var chokeGroup by remember(importedAudio) { mutableIntStateOf(1) }
    var applyEstBpm by remember(importedAudio) { mutableStateOf(state.importedEstimatedBpm != null) }

    val isChopping = state.isChoppingSample
    val chopError = state.sampleChopError
    val audioPerf by viewModel.previewPerformance.collectAsState()

    PlatformBackHandler {
        viewModel.dismissSampleChopModal()
    }

    LaunchedEffect(importedAudio) {
        viewModel.clearPreviewError()
    }

    LaunchedEffect(chopMode, sensitivity, pitchSemis, chopColor, chokeGroup) {
        if (chopError != null) viewModel.clearSampleChopError()
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopImportedSampleAudition()
            viewModel.clearPreviewError()
        }
    }

    val waveAscii = remember(importedAudio) {
        val chars = " .:-=+*#%"
        val pts = importedAudio.peaks
        val cols = 34
        buildString(cols) {
            if (pts.isEmpty()) return@buildString
            for (col in 0 until cols) {
                val start = (col * pts.size) / cols
                val end = maxOf(start + 1, ((col + 1) * pts.size) / cols).coerceAtMost(pts.size)
                var maxPeak = 0f
                for (i in start until end) {
                    if (pts[i] > maxPeak) maxPeak = pts[i]
                }
                val idx = (maxPeak * (chars.length - 1)).roundToInt().coerceIn(0, chars.lastIndex)
                append(chars[idx])
            }
        }
    }

    val tr = LocalTrManagerSurface.current
    val chopShape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(chopShape)
            .background(tr?.window ?: bg.copy(alpha = 0.97f), chopShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .border(if (tr != null) BorderStroke(1.dp, tr.border) else BorderStroke(2.dp, headerBorderBrush), chopShape)
            .imePadding()
            .padding(if (tr != null) 16.dp else 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (tr != null) {
                DialogHeading("Sample chopper", "Import & slice", onClose = { viewModel.dismissSampleChopModal() })
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "+-- SAMPLE IMPORT & CHOPPER --+",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "[X]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clickable { viewModel.dismissSampleChopModal() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "${state.importedSampleName.uppercase()} | ${importedAudio.durationMs}ms | ${importedAudio.channels}CH 48K" +
                    (state.importedEstimatedBpm?.let { " | ~${it.roundToInt()} BPM" } ?: ""),
                color = fg,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
            Text(
                text = "[$waveAscii]",
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 1
            )

            OptionRow(
                label = "SLICE MODE",
                value = "[${chopMode.label}]",
                fg = if (isChopping) dim else fg,
                valueColor = if (isChopping) dim else accent,
                dim = dim
            ) {
                if (!isChopping) {
                    val list = ChopMode.entries
                    chopMode = list[(list.indexOf(chopMode) + 1) % list.size]
                }
            }
            if (chopMode == ChopMode.TRANSIENT_AUTO) {
                OptionRow(
                    label = "TRANSIENT SENS",
                    value = "[${(sensitivity * 100).roundToInt()}%]",
                    fg = if (isChopping) dim else fg,
                    valueColor = if (isChopping) dim else fg,
                    dim = dim
                ) {
                    if (!isChopping) {
                        val opts = listOf(0.25f, 0.45f, 0.65f, 0.85f)
                        sensitivity = opts[(opts.indexOf(sensitivity) + 1) % opts.size]
                    }
                }
            }
            OptionRow(
                label = "RESAMPLE PITCH",
                value = "[${if (pitchSemis >= 0f) "+" else ""}${pitchSemis.roundToInt()} ST]",
                fg = if (isChopping) dim else fg,
                valueColor = if (isChopping) dim else accent,
                dim = dim
            ) {
                if (!isChopping) {
                    val opts = listOf(-12f, -7f, -5f, -2f, 0f, 2f, 5f, 7f, 12f)
                    pitchSemis = opts[(opts.indexOf(pitchSemis) + 1) % opts.size]
                }
            }
            OptionRow(
                label = "COLOR FX",
                value = "[${chopColor.label}]",
                fg = if (isChopping) dim else fg,
                valueColor = if (isChopping) dim else fg,
                dim = dim
            ) {
                if (!isChopping) {
                    val list = MasterColorMode.entries
                    chopColor = list[(list.indexOf(chopColor) + 1) % list.size]
                }
            }
            OptionRow(
                label = "CHOKE MUTE GRP",
                value = if (chokeGroup > 0) "[MG $chokeGroup]" else "[OFF]",
                fg = if (isChopping) dim else fg,
                valueColor = if (isChopping) dim else fg,
                dim = dim
            ) {
                if (!isChopping) {
                    chokeGroup = if (chokeGroup >= 2) 0 else chokeGroup + 1
                }
            }
            val estBpm = state.importedEstimatedBpm
            if (estBpm != null) {
                OptionRow(
                    label = "APPLY EST TEMPO",
                    value = if (applyEstBpm) "[YES (~${estBpm.roundToInt()})]" else "[NO]",
                    fg = if (isChopping) dim else fg,
                    valueColor = if (isChopping) dim else accent,
                    dim = dim
                ) {
                    if (!isChopping) applyEstBpm = !applyEstBpm
                }
            }

            val displayError = chopError?.takeIf { it.isNotBlank() } ?: audioPerf.error?.takeIf { it.isNotBlank() }
            if (displayError != null) {
                Text(
                    text = "$displayError  [TAP TO DISMISS]",
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent)
                        .clickable {
                            viewModel.clearSampleChopError()
                            viewModel.clearPreviewError()
                        }
                        .padding(6.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "[ PLAY SAMPLE ]",
                    color = if (!isChopping) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, if (!isChopping) fg else dim)
                        .clickable(enabled = !isChopping) {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.clearPreviewError()
                            viewModel.auditionImportedSample(pitchSemis)
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                )
                Text(
                    text = "[ STOP ]",
                    color = dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier
                        .border(1.dp, dim)
                        .clickable {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.stopImportedSampleAudition()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            val canCommitChop = !isChopping && !state.isExporting
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "[ CANCEL ]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier
                        .border(1.dp, dim)
                        .clickable { viewModel.dismissSampleChopModal() }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
                val commitChopStyle = resolveTrButtonStyle(LocalTrManagerSurface.current, accent, bg, canCommitChop, active = false, primary = true, disabledContent = dim)
                Text(
                    text = if (isChopping) "[ CHOPPING... ]" else "[ CHOP -> SP404MK2 ]",
                    color = commitChopStyle.content,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .background(if (canCommitChop) commitChopStyle.fill else bg)
                        .border(commitChopStyle.borderWidth, if (canCommitChop) commitChopStyle.border else dim)
                        .clickable(enabled = canCommitChop) {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.stopImportedSampleAudition()
                            viewModel.commitChoppedSampleToCollector(
                                mode = chopMode,
                                sensitivity = sensitivity,
                                pitchSemitones = pitchSemis,
                                colorMode = chopColor,
                                chokeGroup = chokeGroup,
                                applyEstimatedBpm = applyEstBpm
                            )
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}
