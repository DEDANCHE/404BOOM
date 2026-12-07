package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
internal fun AsciiGeneratorPreviewControls(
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
    Row(
        modifier = if (showPadTweakBar) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsciiOledPeakMeter(
            peakBars = viewModel.previewPeakBars,
            fg = fg,
            accent = accent,
            groovePlaying = state.isGroovePlaying,
            expanded = showPadTweakBar,
            modifier = if (showPadTweakBar) Modifier.weight(1f) else Modifier,
            onToggleGroove = if (showPadTweakBar) {
                {
                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.toggleGroovePlay()
                }
            } else null
        )
        if (showPadTweakBar && !state.isExporting) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!state.isPadsTab) {
                    Text(
                        text = "[VLT:${state.savedKits.size}]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .border(1.dp, fg)
                            .clickable {
                                if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onShowVault()
                            }
                            .padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                }
                Text(
                    text = "[Q:${state.batchQueue.size}]",
                    color = if (state.batchQueue.isNotEmpty()) contrastOnFill(accent, bg) else accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(if (state.batchQueue.isNotEmpty()) accent else bg)
                        .border(1.dp, accent)
                        .clickable {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onShowBatch()
                        }
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                )
                if (state.canPrevActive) {
                    AsciiHistoryButton("[PREV]", accent, bg) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.stepPrevKit()
                    }
                }
                if (state.canNextActive) {
                    AsciiHistoryButton("[NEXT]", accent, bg) {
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
            .background(accent)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    )
}
