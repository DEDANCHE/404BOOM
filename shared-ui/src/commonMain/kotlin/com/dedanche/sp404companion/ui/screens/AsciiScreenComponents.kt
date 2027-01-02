package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.StateFlow

val SP404_BANKS: List<Char> = ('A'..'J').toList()

/**
 * Hardware studio surface palette aligned with TR6S-TR8S-SAMPLE-KITS-MANAGER (`gui_theme.py`).
 * Provided exclusively on Desktop via [LocalTrManagerSurface] so Android keeps its pure ASCII style.
 */
data class TrManagerSurface(
    val window: Color,
    val panel: Color,
    val panelHigh: Color,
    val panelLow: Color,
    val header: Color,
    val control: Color,
    val controlHover: Color,
    val controlPress: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val accentHover: Color,
    val accentDark: Color,
    val signal: Color,
    val screen: Color
)

val LocalTrManagerSurface = compositionLocalOf<TrManagerSurface?> { null }

fun List<Color>.prismAt(index: Int): Color = this[index % size]

/** Picks [Color.White] or [darkBg] for maximum WCAG contrast over a solid [fill]. */
fun contrastOnFill(fill: Color, darkBg: Color): Color {
    val lFill = fill.luminance().toDouble()
    val lDark = darkBg.luminance().toDouble()
    val cWhite = (1.0 + 0.05) / (lFill + 0.05)
    val cDark = (maxOf(lFill, lDark) + 0.05) / (minOf(lFill, lDark) + 0.05)
    return if (cWhite > cDark) Color.White else darkBg
}

data class TrButtonStyle(
    val fill: Color,
    val border: Color,
    val borderWidth: Dp,
    val content: Color
)

/** Shared active/inactive button colors harmonized across Slicer, modals, and TR dark themes. */
fun resolveTrButtonStyle(
    tr: TrManagerSurface?,
    ink: Color,
    base: Color,
    enabled: Boolean,
    active: Boolean,
    primary: Boolean = false,
    inactiveContent: Color = tr?.text ?: ink,
    disabledContent: Color = (tr?.muted ?: ink).copy(alpha = 0.55f)
): TrButtonStyle {
    if (!enabled) {
        return TrButtonStyle(
            fill = tr?.panel ?: base,
            border = (tr?.border ?: ink).copy(alpha = 0.25f),
            borderWidth = 1.dp,
            content = disabledContent
        )
    }
    if (primary || active) {
        val fill = if (tr != null) lerp(tr.panel, ink, if (primary) 0.28f else 0.22f) else ink
        return TrButtonStyle(
            fill = fill,
            border = ink,
            borderWidth = 1.5.dp,
            content = if (tr != null) contrastOnFill(fill, tr.window) else contrastOnFill(ink, base)
        )
    }
    return TrButtonStyle(
        fill = tr?.control ?: lerp(base, ink, 0.08f),
        border = tr?.border ?: ink.copy(alpha = 0.48f),
        borderWidth = 1.dp,
        content = inactiveContent
    )
}

data class PadDragState(
    val padIndex: Int,
    val pointerId: Long,
    val label: String,
    val rootPos: Offset
)

@Composable
fun OptionRow(
    label: String,
    value: String,
    fg: Color,
    valueColor: Color,
    dim: Color,
    onClick: () -> Unit
) {
    val tr = LocalTrManagerSurface.current
    val rowShape = RoundedCornerShape(5.dp)
    val rowMod = if (tr != null) {
        Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(tr.panel)
            .border(1.dp, tr.border, rowShape)
            .clickable(onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .border(1.dp, dim)
            .clickable(onClick = onClick)
            .padding(10.dp)
    }
    Row(
        modifier = rowMod,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = tr?.text ?: fg,
            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
            fontSize = if (tr != null) 13.sp else 12.sp,
            fontWeight = if (tr != null) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            color = if (tr != null && valueColor != Color(0xFF9E9E9E)) {
                if (valueColor == tr.muted) tr.muted else tr.signal
            } else valueColor,
            fontFamily = FontFamily.Monospace,
            fontSize = if (tr != null) 13.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun AsciiTabButton(
    label: String,
    selected: Boolean,
    fg: Color,
    bg: Color,
    interactionSource: MutableInteractionSource? = null,
    onPress: ((Long) -> Unit)? = null,
    onRelease: ((Boolean) -> Unit)? = null,
    onClick: () -> Unit
) {
    val latestPress by rememberUpdatedState(onPress)
    val latestRelease by rememberUpdatedState(onRelease)
    val latestClick by rememberUpdatedState(onClick)
    val input = when {
        onPress != null -> Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var released = false
                try {
                    latestPress?.invoke(down.uptimeMillis)
                    waitForUpOrCancellation()?.let {
                        released = true
                        it.consume()
                    }
                } finally {
                    latestRelease?.invoke(released)
                }
            }
        }.semantics {
            role = Role.Button
            this.onClick {
                if (latestRelease == null) latestPress?.invoke(PlatformClock.uptimeMillis())
                else latestClick()
                true
            }
        }
        interactionSource == null -> Modifier.clickable(onClick = onClick)
        else -> Modifier.clickable(interactionSource = interactionSource, indication = LocalIndication.current, onClick = onClick)
    }
    val tr = LocalTrManagerSurface.current
    if (tr != null) {
        val shape = RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)
        val tabBrush = if (selected) {
            Brush.verticalGradient(listOf(tr.panelHigh, tr.header))
        } else {
            Brush.verticalGradient(listOf(tr.control, tr.panelLow))
        }
        Box(
            modifier = Modifier
                .clip(shape)
                .background(tabBrush)
                .border(1.dp, if (selected) tr.border else tr.panelLow, shape)
                .drawBehind {
                    if (selected) {
                        val h = 3.dp.toPx()
                        drawRect(
                            color = fg,
                            topLeft = Offset(0f, size.height - h),
                            size = Size(size.width, h)
                        )
                    }
                }
                .then(input)
                .heightIn(min = 44.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label.removeSurrounding("[", "]").ifEmpty { label },
                color = if (selected) tr.text else tr.muted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    } else {
        Text(
            text = label,
            color = if (selected) contrastOnFill(fg, bg) else fg,
            fontFamily = FontFamily.Monospace,
            fontSize = if (isDesktopPlatform) 14.sp else 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .background(if (selected) fg else bg)
                .then(input)
                .padding(horizontal = if (isDesktopPlatform) 10.dp else 6.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun AsciiActionButton(
    title: String,
    subtitle: String,
    fg: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val tr = LocalTrManagerSurface.current
    if (tr != null) {
        val shape = RoundedCornerShape(5.dp)
        val btnBrush = if (enabled) {
            Brush.verticalGradient(listOf(tr.controlHover, tr.control, tr.controlPress))
        } else {
            Brush.verticalGradient(listOf(tr.panel, tr.panelLow))
        }
        Column(
            modifier = modifier
                .clip(shape)
                .background(btnBrush)
                .border(1.dp, if (enabled) tr.border else tr.border.copy(alpha = 0.4f), shape)
                .drawBehind {
                    val h = 3.dp.toPx()
                    drawRect(
                        color = if (enabled) fg else fg.copy(alpha = 0.25f),
                        topLeft = Offset(0f, 0f),
                        size = Size(size.width, h)
                    )
                }
                .clickable(enabled = enabled, onClick = onClick)
                .padding(vertical = 8.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                color = if (enabled) tr.text else tr.muted.copy(alpha = 0.5f),
                fontFamily = FontFamily.SansSerif,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = if (enabled) tr.muted else tr.muted.copy(alpha = 0.35f),
                fontFamily = FontFamily.SansSerif,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        Column(
            modifier = modifier
                .border(2.dp, if (enabled) fg else fg.copy(alpha = 0.35f))
                .background(bg)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(vertical = if (isDesktopPlatform) 6.dp else 8.dp, horizontal = if (isDesktopPlatform) 6.dp else 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "[$title]",
                color = if (enabled) fg else fg.copy(alpha = 0.4f),
                fontFamily = FontFamily.Monospace,
                fontSize = if (isDesktopPlatform) 16.sp else 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = if (enabled) fg.copy(alpha = 0.92f) else fg.copy(alpha = 0.35f),
                fontFamily = FontFamily.Monospace,
                fontSize = if (isDesktopPlatform) 12.sp else 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AsciiExportCheckboxRow(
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
    val tr = LocalTrManagerSurface.current
    val shape = if (tr != null) RoundedCornerShape(5.dp) else androidx.compose.ui.graphics.RectangleShape
    val rowColor = when {
        !enabled -> tr?.muted?.copy(alpha = 0.55f) ?: dim.copy(alpha = 0.45f)
        checked -> accent
        else -> tr?.text ?: fg
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (isDesktopPlatform) 34.dp else 38.dp)
            .clip(shape)
            .background(
                if (checked && enabled) accent.copy(alpha = 0.14f) else (tr?.panel ?: bg),
                shape
            )
            .border(
                1.dp,
                if (!enabled) (tr?.border ?: dim).copy(alpha = 0.35f)
                else if (checked) accent
                else (tr?.border ?: dim),
                shape
            )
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
                text = if (tr != null) (if (checked) "✓" else " ") else (if (checked) "[X]" else "[ ]"),
                color = if (checked && enabled) contrastOnFill(accent, bg) else rowColor,
                fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (checked && enabled) accent else (tr?.control ?: bg))
                    .padding(horizontal = if (tr != null) 5.dp else 2.dp, vertical = if (tr != null) 1.dp else 0.dp)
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
            color = if (enabled) dim else dim.copy(alpha = 0.4f),
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** Isolates pad-trigger status updates from root screen recompositions. */
@Composable
fun AsciiStatusText(
    baseStatus: String,
    triggerStatusFlow: StateFlow<Pair<String, String>?>,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val trig by triggerStatusFlow.collectAsState()
    val shown = if (trig != null && trig!!.first == baseStatus) trig!!.second else baseStatus
    val studio = LocalTrManagerSurface.current
    Text(
        text = if (studio != null) shown else "> $shown",
        color = studio?.signal ?: accent,
        fontFamily = if (studio != null) FontFamily.SansSerif else FontFamily.Monospace,
        fontSize = 11.sp,
        fontWeight = if (studio != null) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

private fun peakSegmentColor(segment: Int): Color = when (segment) {
    in 0..3 -> Color(0xFF35E878)
    in 4..5 -> Color(0xFFFFD740)
    else -> Color(0xFFFF505B)
}

/** Keeps peak meter updates local to the meter during playback. */
@Composable
fun AsciiOledPeakMeter(
    peakBars: StateFlow<Int>,
    fg: Color,
    accent: Color,
    expanded: Boolean,
    modifier: Modifier
) {
    val vuBarsState = peakBars.collectAsState()
    if (expanded) {
        val meter = modifier
            .height(if (isDesktopPlatform) 18.dp else 24.dp)
            .semantics { contentDescription = "Peak meter" }
        Box(
            modifier = meter
                .border(1.dp, fg.copy(alpha = 0.35f))
                .padding(horizontal = 3.dp, vertical = 3.dp)
                .drawBehind {
                    val bars = vuBarsState.value
                    val gap = 2.dp.toPx()
                    val segCount = 8
                    val segW = ((size.width - gap * (segCount - 1)) / segCount).coerceAtLeast(1f)
                    val dimSeg = fg.copy(alpha = 0.18f)
                    for (segment in 0 until segCount) {
                        val color = if (segment < bars) peakSegmentColor(segment) else dimSeg
                        drawRect(
                            color = color,
                            topLeft = Offset(segment * (segW + gap), 0f),
                            size = Size(segW, size.height)
                        )
                    }
                }
        )
        return
    }
    val vuBars = vuBarsState.value
    val vuAscii = remember(vuBars, fg) {
        buildAnnotatedString {
            append('[')
            for (segment in 0 until 8) {
                if (segment < vuBars) {
                    withStyle(SpanStyle(color = peakSegmentColor(segment))) {
                        append(if (segment == 7) '!' else '|')
                    }
                } else append('.')
            }
            append(']')
        }
    }
    Text(
        text = vuAscii,
        color = fg.copy(alpha = 0.40f),
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        modifier = modifier.padding(start = 4.dp)
    )
}

/** Keeps large screen sections in separate generated methods without adding layout nodes. */

@Composable
fun ScreenSection(content: @Composable () -> Unit) = content()
