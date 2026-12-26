package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel

@Composable
fun AsciiGeneratorPreviewControls(
    state: GeneratorUiState,
    viewModel: RandomPadGeneratorViewModel,
    haptics: HapticFeedback,
    fg: Color,
    bg: Color,
    accent: Color,
    showPadTweakBar: Boolean,
    onShowVault: () -> Unit,
    onShowBatch: () -> Unit
) {
    val tr = LocalTrManagerSurface.current
    val effectiveFg = tr?.text ?: fg
    val effectiveBg = tr?.screen ?: bg
    val effectiveAccent = tr?.accent ?: accent
    val chipMinH = if (isDesktopPlatform) 22.dp else 30.dp
    val chipPadH = if (isDesktopPlatform) 4.dp else 6.dp
    val chipPadV = if (isDesktopPlatform) 1.dp else 4.dp
    val chipFont = if (isDesktopPlatform) 9.sp else 10.sp

    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showPadTweakBar) {
            Text(
                text = if (state.isGroovePlaying) "[■]" else "[▶]",
                color = if (state.isGroovePlaying) contrastOnFill(effectiveAccent, effectiveBg) else effectiveAccent,
                fontFamily = FontFamily.Monospace,
                fontSize = chipFont,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .heightIn(min = chipMinH)
                    .background(if (state.isGroovePlaying) effectiveAccent else effectiveBg)
                    .border(1.dp, effectiveAccent)
                    .clickable {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleGroovePlay()
                    }
                    .padding(horizontal = chipPadH, vertical = chipPadV)
            )
        }
        AsciiOledPeakMeter(
            peakBars = viewModel.previewPeakBars,
            fg = effectiveFg,
            accent = effectiveAccent,
            groovePlaying = state.isGroovePlaying,
            expanded = showPadTweakBar,
            modifier = if (showPadTweakBar) Modifier.width(if (isDesktopPlatform) 88.dp else 58.dp) else Modifier,
            onToggleGroove = if (showPadTweakBar) {
                {
                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.toggleGroovePlay()
                }
            } else null
        )
        if (showPadTweakBar && !state.isExporting) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!state.isPadsTab) {
                    Text(
                        text = "[VLT:${state.savedKits.size}]",
                        color = effectiveFg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = chipFont,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .heightIn(min = chipMinH)
                            .border(1.dp, effectiveFg)
                            .clickable {
                                if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onShowVault()
                            }
                            .padding(horizontal = chipPadH, vertical = chipPadV)
                    )
                }
                Text(
                    text = "[Q:${state.batchQueue.size}]",
                    color = if (state.batchQueue.isNotEmpty()) contrastOnFill(effectiveAccent, effectiveBg) else effectiveAccent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = chipFont,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .heightIn(min = chipMinH)
                        .background(if (state.batchQueue.isNotEmpty()) effectiveAccent else effectiveBg)
                        .border(1.dp, effectiveAccent)
                        .clickable {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onShowBatch()
                        }
                        .padding(horizontal = chipPadH, vertical = chipPadV)
                )
                if (state.canPrevActive) {
                    AsciiHistoryButton("[PREV]", effectiveAccent, effectiveBg) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.stepPrevKit()
                    }
                }
                if (state.canNextActive) {
                    AsciiHistoryButton("[NEXT]", effectiveAccent, effectiveBg) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.stepNextKit()
                    }
                }
            }
        }
    }
}

@Composable
private fun AsciiHistoryButton(label: String, accent: Color, bg: Color, onClick: () -> Unit) {
    Text(
        text = label,
        color = contrastOnFill(accent, bg),
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .heightIn(min = if (isDesktopPlatform) 22.dp else 30.dp)
            .background(accent)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    )
}
