package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp

/**
 * Reusable inspector shell for Slicer Studio.
 * When [pinChrome] is true (desktop wide layout with sufficient height), header and footer
 * stay pinned while the body scrolls with a pure-Compose scrollbar indicator.
 */
@Composable
fun SlicerInspectorFrame(
    modifier: Modifier,
    pinChrome: Boolean,
    scrollableWhenUnpinned: Boolean,
    fg: Color,
    bg: Color,
    accent: Color,
    tr: TrManagerSurface?,
    shape: Shape,
    header: @Composable ColumnScope.() -> Unit,
    body: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit
) {
    val inspectorScroll = rememberScrollState()
    var viewportPx by remember { mutableIntStateOf(0) }
    val panelMod = modifier
        .background(Brush.verticalGradient(listOf(tr?.panel ?: lerp(bg, fg, .04f), tr?.panelLow ?: bg)), shape)
        .border(1.dp, tr?.border ?: fg.copy(.2f), shape)
        .padding(10.dp)
    if (pinChrome) {
        Column(panelMod, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            header()
            Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { viewportPx = it.height }) {
                Column(
                    Modifier.fillMaxSize()
                        .verticalScroll(inspectorScroll)
                        .padding(end = if (inspectorScroll.maxValue > 0) 8.dp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    body()
                }
                if (inspectorScroll.maxValue > 0 && viewportPx > 0) {
                    val totalPx = (inspectorScroll.maxValue + viewportPx).toFloat()
                    val thumbFrac = (viewportPx / totalPx).coerceIn(0.12f, 1f)
                    val trackPx = viewportPx.toFloat()
                    val thumbPx = trackPx * thumbFrac
                    val posFrac = inspectorScroll.value.toFloat() / inspectorScroll.maxValue.toFloat()
                    val thumbTop = (trackPx - thumbPx) * posFrac
                    Canvas(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(4.dp)) {
                        drawRect(fg.copy(alpha = 0.10f), Offset.Zero, size)
                        drawRoundRect(
                            color = accent.copy(alpha = 0.65f),
                            topLeft = Offset(0f, thumbTop),
                            size = Size(size.width, thumbPx),
                            cornerRadius = CornerRadius(2f, 2f)
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(tr?.border ?: fg.copy(alpha = 0.18f)))
            footer()
        }
    } else {
        val bodyMod = if (scrollableWhenUnpinned) panelMod.verticalScroll(inspectorScroll) else panelMod
        Column(bodyMod, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            header()
            body()
            Spacer(Modifier.height(4.dp))
            footer()
        }
    }
}
