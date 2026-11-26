package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.StateFlow

internal val SP404_BANKS: List<Char> = ('A'..'J').toList()

internal fun List<Color>.prismAt(index: Int): Color = this[index % size]

internal data class PadDragState(
    val padIndex: Int,
    val pointerId: Long,
    val label: String,
    val rootPos: Offset
)

@Composable
internal fun OptionRow(
    label: String,
    value: String,
    fg: Color,
    valueColor: Color,
    dim: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, dim)
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = fg, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        Text(value, color = valueColor, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun AsciiTabButton(label: String, selected: Boolean, fg: Color, bg: Color, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (selected) bg else fg,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .background(if (selected) fg else bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp)
    )
}

@Composable
internal fun AsciiActionButton(
    title: String,
    subtitle: String,
    fg: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .border(2.dp, if (enabled) fg else fg.copy(alpha = 0.35f))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "[$title]",
            color = fg,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = subtitle,
            color = fg.copy(alpha = 0.8f),
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun AsciiExportCheckboxRow(
    checked: Boolean,
    label: String,
    tag: String,
    fg: Color,
    bg: Color,
    accent: Color,
    dim: Color,
    enabled: Boolean = true,
    onToggle: () -> Unit
) {
    val rowColor = when {
        !enabled -> dim.copy(alpha = 0.45f)
        checked -> accent
        else -> fg
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (checked && enabled) accent.copy(alpha = 0.14f) else bg)
            .border(1.dp, if (checked && enabled) accent else dim)
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = if (checked) "[X]" else "[ ]",
                color = if (checked && enabled) bg else rowColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(if (checked && enabled) accent else bg)
                    .padding(horizontal = 2.dp)
            )
            Text(
                text = label,
                color = rowColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = tag,
            color = dim,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** Isolates pad-trigger status updates from root screen recompositions. */
@Composable
internal fun AsciiStatusText(
    baseStatus: String,
    triggerStatusFlow: StateFlow<Pair<String, String>?>,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val trig by triggerStatusFlow.collectAsState()
    val shown = if (trig != null && trig!!.first == baseStatus) trig!!.second else baseStatus
    Text(
        text = "> $shown",
        color = accent,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/** Isolates 100 Hz preview peak meter updates so the root screen does not recompose during playback. */
@Composable
internal fun AsciiOledPeakMeter(
    peakLevelFlow: StateFlow<Float>,
    fg: Color,
    accent: Color
) {
    val peakLevel by peakLevelFlow.collectAsState()
    val vuBars = (peakLevel * 8f).toInt().coerceIn(0, 8)
    if (vuBars <= 0) return
    val vuAscii = remember(vuBars) {
        buildString(10) {
            append('[')
            for (b in 0 until 8) {
                append(if (b < vuBars) (if (b >= 7) '!' else '|') else '.')
            }
            append(']')
        }
    }
    Text(
        text = vuAscii,
        color = if (vuBars >= 7) fg else accent,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.padding(start = 4.dp)
    )
}

/** Keeps large screen sections in separate generated methods without adding layout nodes. */

@Composable
internal fun ScreenSection(content: @Composable () -> Unit) = content()
