package com.dedanche.sp404companion.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Robot
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.sin

private enum class PreviewAccent(val label: String, val color: Color) {
    EMBER("EMBER", Color(AsciiTheme.STUDIO_EMBER.accentHex)),
    CYAN("CYAN", Color(0xFF54D5E8)),
    LIME("LIME", Color(0xFFB6E56D))
}

private data class PreviewPalette(
    val canvas: Color = Color(AsciiTheme.STUDIO_EMBER.bgHex),
    val shell: Color = Color(AsciiTheme.STUDIO_EMBER.panelLowHex),
    val surface: Color = Color(AsciiTheme.STUDIO_EMBER.panelHex),
    val surfaceRaised: Color = Color(AsciiTheme.STUDIO_EMBER.panelHighHex),
    val control: Color = Color(AsciiTheme.STUDIO_EMBER.controlHex),
    val controlPressed: Color = Color(AsciiTheme.STUDIO_EMBER.controlPressHex),
    val border: Color = Color(AsciiTheme.STUDIO_EMBER.borderHex),
    val borderStrong: Color = Color(0xFF49515A),
    val text: Color = Color(AsciiTheme.STUDIO_EMBER.fgHex),
    val textSecondary: Color = Color(AsciiTheme.STUDIO_EMBER.dimHex),
    val textMuted: Color = Color(0xFF737C7A),
    val accent: Color = Color(AsciiTheme.STUDIO_EMBER.accentHex),
    val success: Color = Color(AsciiTheme.STUDIO_EMBER.signalHex),
    val warning: Color = Color(0xFFFFC65C),
    val danger: Color = Color(0xFFFF6577),
    val padA: Color = Color(AsciiTheme.STUDIO_EMBER.padPaletteHex[0]),
    val padB: Color = Color(AsciiTheme.STUDIO_EMBER.padPaletteHex[1]),
    val padC: Color = Color(AsciiTheme.STUDIO_EMBER.padPaletteHex[2]),
    val padD: Color = Color(AsciiTheme.STUDIO_EMBER.padPaletteHex[3])
)

private data class PreviewPad(
    val number: Int,
    val name: String,
    val group: String,
    val level: Float
)

private data class PreviewParameter(
    val id: String,
    val label: String,
    val detail: String,
    val value: Float,
    val display: String
)

private val previewPads = listOf(
    PreviewPad(1, "SOLID KICK", "LOW", 0.82f),
    PreviewPad(2, "ROOM SNARE", "MID", 0.66f),
    PreviewPad(3, "TIGHT HAT", "HIGH", 0.48f),
    PreviewPad(4, "OPEN HAT", "HIGH", 0.57f),
    PreviewPad(5, "ANALOG CLAP", "MID", 0.72f),
    PreviewPad(6, "DUST CRASH", "FX", 0.45f),
    PreviewPad(7, "SUB TOM", "LOW", 0.78f),
    PreviewPad(8, "METAL HIT", "FX", 0.52f),
    PreviewPad(9, "SOFT RIM", "MID", 0.38f),
    PreviewPad(10, "VINYL KICK", "LOW", 0.76f),
    PreviewPad(11, "TAPE SNAP", "MID", 0.61f),
    PreviewPad(12, "SHORT PERC", "FX", 0.44f),
    PreviewPad(13, "DEEP 808", "LOW", 0.88f),
    PreviewPad(14, "SHAKER", "HIGH", 0.42f),
    PreviewPad(15, "COWBELL", "FX", 0.59f),
    PreviewPad(16, "NOISE SWEEP", "FX", 0.36f)
)

private val previewCollectorPads = listOf(
    PreviewPad(1, "SP KICK 01", "LOW", 0.84f),
    PreviewPad(2, "SP SNARE 02", "MID", 0.72f),
    PreviewPad(3, "EMPTY SLOT", "EMPTY", 0f),
    PreviewPad(4, "OPEN HAT 04", "HIGH", 0.54f),
    PreviewPad(5, "ANALOG CLAP", "MID", 0.69f),
    PreviewPad(6, "EMPTY SLOT", "EMPTY", 0f),
    PreviewPad(7, "SUB TOM 07", "LOW", 0.76f),
    PreviewPad(8, "METAL HIT 08", "FX", 0.48f),
    PreviewPad(9, "EMPTY SLOT", "EMPTY", 0f),
    PreviewPad(10, "VINYL KICK 10", "LOW", 0.79f),
    PreviewPad(11, "TAPE SNAP 11", "MID", 0.58f),
    PreviewPad(12, "EMPTY SLOT", "EMPTY", 0f),
    PreviewPad(13, "EMPTY SLOT", "EMPTY", 0f),
    PreviewPad(14, "SHAKER 14", "HIGH", 0.43f),
    PreviewPad(15, "COWBELL 15", "FX", 0.61f),
    PreviewPad(16, "EMPTY SLOT", "EMPTY", 0f)
)

private val previewSlicePads = List(16) { index ->
    PreviewPad(
        number = index + 1,
        name = "SLICE %02d".format(Locale.ROOT, index + 1),
        group = listOf("LOW", "MID", "HIGH", "FX")[index % 4],
        level = 0.32f + (index % 5) * 0.11f
    )
}

private val previewParameters = listOf(
    PreviewParameter("pitch", "PITCH", "SEMITONES", 0.51f, "+0.5 st"),
    PreviewParameter("decay", "DECAY", "ENVELOPE", 0.62f, "420 ms"),
    PreviewParameter("tone", "TONE", "COLOR", 0.58f, "+12"),
    PreviewParameter("drive", "DRIVE", "SATURATION", 0.35f, "18%"),
    PreviewParameter("punch", "PUNCH", "TRANSIENT", 0.74f, "+2.8 dB"),
    PreviewParameter("resonance", "RESONANCE", "FILTER", 0.28f, "0.24"),
    PreviewParameter("width", "WIDTH", "STEREO", 0.54f, "108%"),
    PreviewParameter("output", "OUTPUT", "LEVEL", 0.68f, "-3.2 dB")
)

fun main() = application {
    val windowState = rememberWindowState(
        width = 1440.dp,
        height = 900.dp,
        position = WindowPosition.Absolute(80.dp, 60.dp)
    )
    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "404BOOM — GUI Theme Preview"
    ) {
        GuiThemePreviewSurface(
            window = window,
            initialPage = previewPageFromEnvironment(),
            onCaptureComplete = ::exitApplication
        )
    }
}

@Composable
internal fun GuiThemePreviewSurface(
    window: ComposeWindow? = null,
    initialPage: Int = 0,
    onCaptureComplete: () -> Unit = {}
) {
    var accent by remember { mutableStateOf(PreviewAccent.EMBER) }
    var selectedPad by remember { mutableIntStateOf(0) }
    var selectedPage by remember(initialPage) { mutableIntStateOf(initialPage.coerceIn(0, 5)) }
    var selectedEngine by remember { mutableIntStateOf(0) }
    val parameterValues = remember {
        mutableStateMapOf<String, Float>().apply {
            previewParameters.forEach { put(it.id, it.value) }
        }
    }
    val palette = remember(accent) { PreviewPalette(accent = accent.color) }
    val capturePath = remember { System.getenv("BOOM404_THEME_PREVIEW_CAPTURE")?.takeIf(String::isNotBlank) }
    LaunchedEffect(window, capturePath) {
        if (window == null || capturePath == null) return@LaunchedEffect
        delay(900)
        val image = withContext(Dispatchers.IO) {
            Robot().createScreenCapture(window.bounds)
        }
        val target = File(capturePath)
        withContext(Dispatchers.IO) {
            target.parentFile?.mkdirs()
            ImageIO.write(image, "png", target)
        }
        onCaptureComplete()
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(palette.canvas)) {
        val compact = maxWidth < 1120.dp || maxHeight < 720.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (compact) 10.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
        ) {
            PreviewApplicationHeader(
                palette = palette,
                accent = accent,
                onAccentChange = { accent = it },
                compact = compact
            )
            PreviewNavigation(
                palette = palette,
                selectedPage = selectedPage,
                selectedEngine = selectedEngine,
                onPageChange = { selectedPage = it },
                onEngineChange = { selectedEngine = it },
                compact = compact
            )
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
            ) {
                PreviewPanel(
                    modifier = Modifier.weight(0.54f).fillMaxHeight(),
                    palette = palette,
                    compact = compact
                ) {
                    when (selectedPage) {
                        4 -> PreviewPadsWorkspace(
                            palette = palette,
                            selectedPad = selectedPad,
                            onSelectPad = { selectedPad = it },
                            compact = compact
                        )
                        5 -> PreviewSlicerWorkspace(
                            palette = palette,
                            selectedSlice = selectedPad,
                            onSelectSlice = { selectedPad = it },
                            compact = compact
                        )
                        else -> PreviewPadWorkspace(
                            palette = palette,
                            selectedPad = selectedPad,
                            onSelectPad = { selectedPad = it },
                            compact = compact
                        )
                    }
                }
                PreviewPanel(
                    modifier = Modifier.weight(0.46f).fillMaxHeight(),
                    palette = palette,
                    compact = compact
                ) {
                    when (selectedPage) {
                        4 -> PreviewPadsInspector(
                            palette = palette,
                            selectedPad = previewCollectorPads[selectedPad],
                            parameterValues = parameterValues,
                            compact = compact
                        )
                        5 -> PreviewSlicerInspector(
                            palette = palette,
                            selectedSlice = previewSlicePads[selectedPad],
                            compact = compact
                        )
                        else -> PreviewInspector(
                            palette = palette,
                            selectedPad = previewPads[selectedPad],
                            parameterValues = parameterValues,
                            compact = compact
                        )
                    }
                }
            }
            PreviewStatusBar(
                palette = palette,
                selectedPad = when (selectedPage) {
                    4 -> previewCollectorPads[selectedPad]
                    5 -> previewSlicePads[selectedPad]
                    else -> previewPads[selectedPad]
                },
                section = when (selectedPage) {
                    4 -> "PADS / SP404MK2"
                    5 -> "SLICER STUDIO"
                    else -> "GENERATOR / KIT"
                },
                compact = compact
            )
        }
    }
}

@Composable
private fun PreviewApplicationHeader(
    palette: PreviewPalette,
    accent: PreviewAccent,
    onAccentChange: (PreviewAccent) -> Unit,
    compact: Boolean
) {
    val osName = remember {
        System.getProperty("os.name").orEmpty().let { name ->
            when {
                name.contains("mac", ignoreCase = true) -> "macOS"
                name.contains("win", ignoreCase = true) -> "Windows"
                else -> "Linux"
            }
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 52.dp else 58.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.shell)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 30.dp else 34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.accent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "4",
                color = contrastColor(palette.accent, palette.canvas),
                fontSize = if (compact) 16.sp else 18.sp,
                fontWeight = FontWeight.Black
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "404BOOM",
                color = palette.text,
                fontSize = if (compact) 15.sp else 17.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp
            )
            Text(
                "VISUAL THEME PREVIEW · SAME PAD / PARAMETER LAYOUT",
                color = palette.textMuted,
                fontSize = if (compact) 8.sp else 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        PreviewMetaChip("TOUCH DESKTOP", palette)
        PreviewMetaChip(osName.uppercase(Locale.ROOT), palette)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreviewAccent.entries.forEach { option ->
                PreviewAccentChip(
                    option = option,
                    selected = accent == option,
                    palette = palette,
                    onClick = { onAccentChange(option) }
                )
            }
        }
    }
}

@Composable
private fun PreviewMetaChip(label: String, palette: PreviewPalette) {
    Text(
        label,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(palette.surfaceRaised)
            .border(1.dp, palette.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        color = palette.textSecondary,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.5.sp
    )
}

@Composable
private fun PreviewAccentChip(
    option: PreviewAccent,
    selected: Boolean,
    palette: PreviewPalette,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val borderColor by animateColorAsState(
        if (selected || hovered) option.color else palette.border
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (selected) option.color.copy(alpha = 0.16f) else Color.Transparent)
            .border(1.dp, borderColor, RoundedCornerShape(5.dp))
            .hoverable(interaction)
            .focusable(interactionSource = interaction)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
            .padding(horizontal = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(option.color))
        Text(
            option.label,
            color = if (selected) palette.text else palette.textMuted,
            fontSize = 8.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.35.sp
        )
        PreviewTooltipBubble(
            text = "Accent ${option.label.lowercase(Locale.ROOT)} · visual theme only",
            visible = hovered,
            palette = palette
        )
    }
}

@Composable
private fun PreviewNavigation(
    palette: PreviewPalette,
    selectedPage: Int,
    selectedEngine: Int,
    onPageChange: (Int) -> Unit,
    onEngineChange: (Int) -> Unit,
    compact: Boolean
) {
    val pages = listOf("PG1", "PG2", "PG3", "PG4", "PADS", "SLICER STUDIO")
    val engines = listOf(
        listOf("VA", "FM", "HYB", "ADD", "808", "CHP"),
        listOf("PRC", "LAT", "AFR", "ASI", "MLT", "OLD"),
        listOf("BD", "SN", "HH", "CB", "HC", "SK"),
        listOf("FX1", "FX2", "FX3"),
        listOf("SP404MK2", "TR-6S", "TR-8S"),
        listOf("DECK", "MARKERS", "EXPORT")
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.shell)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(if (compact) 6.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                pages.forEachIndexed { index, label ->
                    PreviewTab(
                        label = label,
                        selected = index == selectedPage,
                        palette = palette,
                        compact = compact,
                        onClick = {
                            onPageChange(index)
                            onEngineChange(0)
                        }
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            PreviewTab("OPT", selected = false, palette = palette, compact = compact, onClick = {})
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            engines.getOrElse(selectedPage) { engines.first() }.forEachIndexed { index, engine ->
                PreviewTab(
                    label = engine,
                    selected = selectedEngine == index,
                    palette = palette,
                    secondary = true,
                    compact = compact,
                    onClick = { onEngineChange(index) }
                )
            }
        }
    }
}

@Composable
private fun PreviewTab(
    label: String,
    selected: Boolean,
    palette: PreviewPalette,
    secondary: Boolean = false,
    compact: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(if (secondary) 5.dp else 6.dp)
    val targetFill = when {
        pressed -> palette.controlPressed
        selected -> palette.accent.copy(alpha = 0.16f)
        hovered -> palette.control
        else -> palette.surface
    }
    val fill by animateColorAsState(targetFill)
    val border = when {
        focused -> palette.accent
        selected -> palette.accent.copy(alpha = 0.72f)
        else -> palette.border
    }
    Box(
        modifier = Modifier
            .clip(shape)
            .background(fill)
            .border(1.dp, border, shape)
            .drawBehind {
                if (selected) {
                    drawRect(
                        color = palette.accent,
                        topLeft = Offset(0f, size.height - 2.dp.toPx()),
                        size = Size(size.width, 2.dp.toPx())
                    )
                }
            }
            .hoverable(interaction)
            .focusable(interactionSource = interaction)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
            .padding(
                horizontal = if (secondary) 11.dp else if (compact) 10.dp else 13.dp,
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) palette.text else palette.textSecondary,
            fontSize = if (secondary) 10.sp else 11.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            letterSpacing = 0.3.sp,
            maxLines = 1
        )
        PreviewTooltipBubble(
            text = if (selected) "$label · active" else "Switch to $label",
            visible = hovered,
            palette = palette
        )
    }
}

@Composable
private fun PreviewPanel(
    modifier: Modifier,
    palette: PreviewPalette,
    compact: Boolean,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier
            .clip(shape)
            .background(palette.surface)
            .border(1.dp, palette.border, shape)
            .padding(if (compact) 9.dp else 12.dp)
    ) {
        content()
    }
}

@Composable
private fun PreviewPadWorkspace(
    palette: PreviewPalette,
    selectedPad: Int,
    onSelectPad: (Int) -> Unit,
    compact: Boolean
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 9.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreviewSectionLabel("PAD MATRIX", "01", palette)
            Text(
                "KIT 04 · 96 kHz · TOUCH / PEN / MOUSE",
                color = palette.textMuted,
                fontSize = if (compact) 8.sp else 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.35.sp
            )
        }
        PreviewSquarePadGrid(
            pads = previewPads,
            palette = palette,
            selectedPad = selectedPad,
            compact = compact,
            modifier = Modifier.fillMaxWidth().weight(1f),
            onSelectPad = onSelectPad
        )
    }
}

@Composable
private fun PreviewPadsWorkspace(
    palette: PreviewPalette,
    selectedPad: Int,
    onSelectPad: (Int) -> Unit,
    compact: Boolean
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 9.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreviewSectionLabel("PADS COLLECTOR", "01", palette)
            Text(
                "BANK A · 10/16 FILLED · SP-404MKII",
                color = palette.textMuted,
                fontSize = if (compact) 8.sp else 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.35.sp
            )
        }
        PreviewSquarePadGrid(
            pads = previewCollectorPads,
            palette = palette,
            selectedPad = selectedPad,
            compact = compact,
            modifier = Modifier.fillMaxWidth().weight(1f),
            onSelectPad = onSelectPad
        )
    }
}

@Composable
private fun PreviewSlicerWorkspace(
    palette: PreviewPalette,
    selectedSlice: Int,
    onSelectSlice: (Int) -> Unit,
    compact: Boolean
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreviewSectionLabel("SLICER STUDIO", "01", palette)
            Text(
                "BREAK_92BPM.WAV · 01:42 · 48 kHz",
                color = palette.textMuted,
                fontSize = if (compact) 8.sp else 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        PreviewSlicerWaveform(
            palette = palette,
            selectedSlice = selectedSlice,
            compact = compact,
            modifier = Modifier.fillMaxWidth().height(if (compact) 64.dp else 148.dp)
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            listOf("A SOURCE", "B SLICE", "PLAY", "STOP", "ZERO-CROSS").forEachIndexed { index, label ->
                PreviewControlButton(
                    label = label,
                    palette = palette,
                    active = index == 1,
                    compact = compact,
                    modifier = Modifier.weight(if (index == 4) 1.25f else 1f),
                    onClick = {}
                )
            }
        }
        PreviewSquarePadGrid(
            pads = previewSlicePads,
            palette = palette,
            selectedPad = selectedSlice,
            compact = true,
            modifier = Modifier.fillMaxWidth().weight(1f),
            onSelectPad = onSelectSlice
        )
    }
}

@Composable
private fun PreviewSlicerWaveform(
    palette: PreviewPalette,
    selectedSlice: Int,
    compact: Boolean,
    modifier: Modifier
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .clip(shape)
            .background(palette.controlPressed)
            .border(1.dp, palette.borderStrong, shape)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val center = size.height * 0.54f
            for (gridIndex in 0..12) {
                val x = size.width * gridIndex / 12f
                drawLine(
                    color = palette.border.copy(alpha = 0.58f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            }
            for (level in 1..4) {
                val y = size.height * level / 5f
                drawLine(
                    color = palette.border.copy(alpha = 0.38f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            val bars = 112
            for (index in 0 until bars) {
                val progress = index.toFloat() / bars
                val x = size.width * progress
                val envelope = 0.18f + 0.82f * kotlin.math.abs(sin(index * 0.093f + 1.4f))
                val transient = if (index % 11 in 0..2) 1.15f else 0.68f
                val amplitude = size.height * 0.34f * envelope * transient
                val color = if ((selectedSlice % 4) == index % 4) palette.accent else palette.textMuted
                drawLine(
                    color = color.copy(alpha = 0.72f),
                    start = Offset(x, center - amplitude),
                    end = Offset(x, center + amplitude),
                    strokeWidth = (if (compact) 1.4f else 1.8f).dp.toPx()
                )
            }
            val selectedStart = (0.24f + selectedSlice * 0.018f).coerceAtMost(0.74f)
            val selectedWidth = size.width * 0.12f
            drawRect(
                color = palette.accent.copy(alpha = 0.08f),
                topLeft = Offset(size.width * selectedStart, 0f),
                size = Size(selectedWidth, size.height)
            )
            listOf(selectedStart, selectedStart + 0.12f).forEach { marker ->
                drawLine(
                    color = palette.accent,
                    start = Offset(size.width * marker, 0f),
                    end = Offset(size.width * marker, size.height),
                    strokeWidth = 2.dp.toPx()
                )
            }
            drawLine(
                color = palette.success,
                start = Offset(size.width * 0.41f, 0f),
                end = Offset(size.width * 0.41f, size.height),
                strokeWidth = 1.dp.toPx()
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "00:00.000",
                color = palette.textMuted,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Text(
                "SLICE %02d · 0.742 s".format(Locale.ROOT, selectedSlice + 1),
                color = palette.accent,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black
            )
            Text(
                "01:42.000",
                color = palette.textMuted,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PreviewSquarePadGrid(
    pads: List<PreviewPad>,
    palette: PreviewPalette,
    selectedPad: Int,
    compact: Boolean,
    modifier: Modifier,
    onSelectPad: (Int) -> Unit
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val gap = if (compact) 5.dp else 7.dp
        val edge = previewSquarePadEdge(maxWidth, maxHeight, gap)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            repeat(4) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(4) { column ->
                        val index = row * 4 + column
                        PreviewPadCard(
                            pad = pads[index],
                            selected = selectedPad == index,
                            palette = palette,
                            compact = compact,
                            modifier = Modifier.size(edge),
                            onClick = { onSelectPad(index) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewPadCard(
    pad: PreviewPad,
    selected: Boolean,
    palette: PreviewPalette,
    compact: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val empty = pad.group == "EMPTY"
    val groupColor = previewPadColor(pad.group, palette)
    val shape = RoundedCornerShape(8.dp)
    val borderWidth = if (selected) 2.dp else 1.dp
    val targetBorder = when {
        focused || selected -> groupColor
        hovered -> palette.borderStrong
        else -> palette.border
    }
    val borderColor by animateColorAsState(targetBorder)
    val surfaceColor by animateColorAsState(
        when {
            pressed -> lerp(palette.controlPressed, groupColor, 0.08f)
            selected -> lerp(palette.surfaceRaised, groupColor, if (empty) 0.04f else 0.10f)
            hovered -> palette.control
            else -> palette.surfaceRaised
        }
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "padScale"
    )
    Box(
        modifier
            .shadow(
                elevation = if (selected) 10.dp else if (hovered) 6.dp else 2.dp,
                shape = shape,
                clip = false,
                ambientColor = groupColor.copy(alpha = 0.16f),
                spotColor = Color.Black.copy(alpha = 0.55f)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        lerp(surfaceColor, palette.text, if (pressed) 0.01f else 0.035f),
                        surfaceColor,
                        lerp(surfaceColor, palette.canvas, 0.24f)
                    )
                )
            )
            .border(borderWidth, borderColor, shape)
            .drawBehind {
                drawRect(
                    color = groupColor.copy(alpha = if (selected) 1f else 0.72f),
                    topLeft = Offset.Zero,
                    size = Size(size.width, (if (selected) 4.dp else 3.dp).toPx())
                )
                drawRect(
                    color = Color.Black.copy(alpha = if (pressed) 0.08f else 0.34f),
                    topLeft = Offset(0f, size.height - 3.dp.toPx()),
                    size = Size(size.width, 3.dp.toPx())
                )
            }
            .hoverable(interaction)
            .focusable(interactionSource = interaction)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(if (compact) 7.dp else 9.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale)
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "%02d".format(Locale.ROOT, pad.number),
                    color = if (selected) groupColor else palette.textSecondary,
                    fontSize = if (compact) 13.sp else 15.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black
                )
                Text(
                    previewKey(pad.number),
                    color = palette.textMuted,
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.controlPressed)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            if (!compact && !empty) {
                PreviewWaveform(
                    color = if (selected) groupColor else palette.textMuted,
                    seed = pad.number,
                    modifier = Modifier.fillMaxWidth().height(17.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    pad.name,
                    color = if (selected && !empty) palette.text else if (empty) palette.textMuted else palette.textSecondary,
                    fontSize = if (compact) 9.sp else 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        pad.group,
                        color = groupColor,
                        fontSize = if (compact) 7.sp else 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.45.sp
                    )
                    if (empty) {
                        Text(
                            "NO AUDIO",
                            color = palette.textMuted,
                            fontSize = 7.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        PreviewLevel(level = pad.level, color = groupColor, palette = palette, compact = compact)
                    }
                }
            }
        PreviewTooltipBubble(
            text = if (empty) {
                "Pad %02d · empty slot · tap to import".format(Locale.ROOT, pad.number)
            } else {
                "Pad %02d · %s · tap to select".format(Locale.ROOT, pad.number, pad.name)
            },
            visible = hovered,
            palette = palette
        )
        }
    }
}

@Composable
private fun PreviewWaveform(color: Color, seed: Int, modifier: Modifier) {
    Canvas(modifier) {
        val center = size.height / 2f
        val points = 18
        for (index in 0 until points) {
            val x = size.width * index / (points - 1)
            val envelope = 1f - (index.toFloat() / points) * 0.56f
            val amplitude = size.height * 0.38f * envelope *
                (0.24f + kotlin.math.abs(sin(index * 1.7f + seed)))
            drawLine(
                color = color.copy(alpha = if (index % 3 == 0) 0.9f else 0.62f),
                start = Offset(x, center - amplitude),
                end = Offset(x, center + amplitude),
                strokeWidth = 1.2.dp.toPx()
            )
        }
    }
}

@Composable
private fun PreviewLevel(level: Float, color: Color, palette: PreviewPalette, compact: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(5) { index ->
            val active = level >= (index + 1) / 5f
            Box(
                Modifier
                    .width(if (compact) 4.dp else 5.dp)
                    .height(if (compact) 3.dp else 4.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(if (active) color else palette.borderStrong)
            )
        }
    }
}

@Composable
private fun PreviewInspector(
    palette: PreviewPalette,
    selectedPad: PreviewPad,
    parameterValues: MutableMap<String, Float>,
    compact: Boolean
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 9.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreviewSectionLabel("PAD PARAMETERS", "02", palette)
            Text(
                "PAD %02d · %s".format(Locale.ROOT, selectedPad.number, selectedPad.name),
                color = palette.textSecondary,
                fontSize = if (compact) 8.sp else 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)
        ) {
            previewParameters.forEachIndexed { index, parameter ->
                PreviewParameterRow(
                    parameter = parameter,
                    value = parameterValues[parameter.id] ?: parameter.value,
                    onValueChange = { parameterValues[parameter.id] = it },
                    palette = palette,
                    compact = compact,
                    index = index
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            listOf("A/B", "UNDO", "REROLL", "MUTATE", "LOCK").forEachIndexed { index, label ->
                PreviewControlButton(
                    label = label,
                    palette = palette,
                    active = index == 2,
                    compact = compact,
                    modifier = Modifier.weight(if (index == 2 || index == 3) 1.15f else 1f),
                    onClick = {}
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PreviewActionButton(
                label = "GENRE",
                detail = "BOOM BAP / NY",
                palette = palette,
                color = palette.textSecondary,
                compact = compact,
                modifier = Modifier.weight(1f)
            )
            PreviewActionButton(
                label = "RANDOM",
                detail = "ROLL VA KIT",
                palette = palette,
                color = palette.accent,
                compact = compact,
                modifier = Modifier.weight(1f)
            )
            PreviewActionButton(
                label = "EXPORT",
                detail = "WAV 24-BIT",
                palette = palette,
                color = palette.success,
                compact = compact,
                modifier = Modifier.weight(1f),
                primary = true
            )
        }
    }
}

@Composable
private fun PreviewPadsInspector(
    palette: PreviewPalette,
    selectedPad: PreviewPad,
    parameterValues: MutableMap<String, Float>,
    compact: Boolean
) {
    val empty = selectedPad.group == "EMPTY"
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 9.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreviewSectionLabel("PAD COLLECTOR", "02", palette)
            Text(
                "PAD %02d · %s".format(Locale.ROOT, selectedPad.number, selectedPad.name),
                color = palette.textSecondary,
                fontSize = if (compact) 8.sp else 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        PreviewCollectorSamplePanel(
            palette = palette,
            selectedPad = selectedPad,
            compact = compact
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)
        ) {
            if (empty) {
                PreviewInspectorMetric("SLOT STATUS", "EMPTY · READY FOR WAV", palette)
                PreviewInspectorMetric("TARGET RATE", "48 kHz · 16 / 24 BIT", palette)
                PreviewInspectorMetric("MAX DURATION", "60 MIN / PAD", palette)
            } else {
                previewParameters.filter { it.id in setOf("pitch", "decay", "width", "output") }
                    .forEachIndexed { index, parameter ->
                        PreviewParameterRow(
                            parameter = parameter,
                            value = parameterValues[parameter.id] ?: parameter.value,
                            onValueChange = { parameterValues[parameter.id] = it },
                            palette = palette,
                            compact = compact,
                            index = index
                        )
                    }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            listOf("IMPORT WAV", "BLEND", "SEND TR-6S", "SEND TR-8S").forEach { label ->
                PreviewControlButton(
                    label = label,
                    palette = palette,
                    active = label == "IMPORT WAV",
                    compact = compact,
                    modifier = Modifier.weight(if (label == "IMPORT WAV") 1.25f else 1f),
                    onClick = {}
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PreviewActionButton(
                label = "BANK",
                detail = "A / 01",
                palette = palette,
                color = palette.textSecondary,
                compact = compact,
                modifier = Modifier.weight(1f)
            )
            PreviewActionButton(
                label = "CLEAR",
                detail = "10 SAMPLES",
                palette = palette,
                color = palette.warning,
                compact = compact,
                modifier = Modifier.weight(1f)
            )
            PreviewActionButton(
                label = "EXPORT",
                detail = "USB · ZIP · SD",
                palette = palette,
                color = palette.success,
                compact = compact,
                modifier = Modifier.weight(1f),
                primary = true
            )
        }
    }
}

@Composable
private fun PreviewCollectorSamplePanel(
    palette: PreviewPalette,
    selectedPad: PreviewPad,
    compact: Boolean
) {
    val shape = RoundedCornerShape(8.dp)
    val empty = selectedPad.group == "EMPTY"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.controlPressed)
            .border(1.dp, palette.borderStrong, shape)
            .padding(if (compact) 9.dp else 11.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(
                    if (empty) "DROP A WAV FILE" else selectedPad.name,
                    color = if (empty) palette.textMuted else palette.text,
                    fontSize = if (compact) 11.sp else 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.3.sp
                )
                Text(
                    if (empty) "SP-404MK2 / COLLECTOR / PAD ${selectedPad.number}" else "48 kHz · MONO · 18.6 MB",
                    color = palette.textMuted,
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                if (empty) "EMPTY" else "READY",
                color = if (empty) palette.textMuted else palette.success,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.45.sp
            )
        }
        if (empty) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (compact) 30.dp else 38.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .border(1.dp, palette.border, RoundedCornerShape(5.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "DROP / IMPORT / PULL FROM SD",
                    color = palette.textMuted,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp
                )
            }
        } else {
            PreviewWaveform(
                color = previewPadColor(selectedPad.group, palette),
                seed = selectedPad.number + 11,
                modifier = Modifier.fillMaxWidth().height(if (compact) 30.dp else 38.dp)
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(palette.border)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(if (empty) 0f else 0.74f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (empty) Color.Transparent else palette.success)
            )
        }
    }
}

@Composable
private fun PreviewSlicerInspector(
    palette: PreviewPalette,
    selectedSlice: PreviewPad,
    compact: Boolean
) {
    val slicerParameters = remember {
        listOf(
            PreviewParameter("sensitivity", "SENSITIVITY", "TRANSIENTS", 0.62f, "62%"),
            PreviewParameter("threshold", "THRESHOLD", "SILENCE", 0.28f, "-42 dB"),
            PreviewParameter("preRoll", "IN PRE-ROLL", "TRANSIENT", 0.34f, "8 ms"),
            PreviewParameter("gain", "SLICE GAIN", "MATCH RMS", 0.56f, "-0.8 dB")
        )
    }
    val values = remember {
        mutableStateMapOf<String, Float>().apply {
            slicerParameters.forEach { put(it.id, it.value) }
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 9.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreviewSectionLabel("SLICE INSPECTOR", "02", palette)
            Text(
                "SLICE %02d · ACTIVE".format(Locale.ROOT, selectedSlice.number),
                color = palette.textSecondary,
                fontSize = if (compact) 8.sp else 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            PreviewInspectorMetric("IN", "00:24.186", palette, Modifier.weight(1f))
            PreviewInspectorMetric("OUT", "00:24.928", palette, Modifier.weight(1f))
            PreviewInspectorMetric("LENGTH", "742 ms", palette, Modifier.weight(1f))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)
        ) {
            slicerParameters.forEachIndexed { index, parameter ->
                PreviewParameterRow(
                    parameter = parameter,
                    value = values[parameter.id] ?: parameter.value,
                    onValueChange = { values[parameter.id] = it },
                    palette = palette,
                    compact = compact,
                    index = index
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                listOf("1/4", "1/8", "1/16").forEach { grid ->
                    PreviewControlButton(
                        label = grid,
                        palette = palette,
                        active = grid == "1/8",
                        compact = compact,
                        modifier = Modifier.weight(1f),
                        onClick = {}
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            listOf("AUTO TRANSIENTS", "SILENCE", "ZERO-CROSS").forEachIndexed { index, label ->
                PreviewControlButton(
                    label = label,
                    palette = palette,
                    active = index == 0,
                    compact = compact,
                    modifier = Modifier.weight(if (index == 0) 1.35f else 1f),
                    onClick = {}
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PreviewActionButton(
                label = "DUP",
                detail = "COPY SLICE",
                palette = palette,
                color = palette.textSecondary,
                compact = compact,
                modifier = Modifier.weight(1f)
            )
            PreviewActionButton(
                label = "REVERSE",
                detail = "PLAYBACK",
                palette = palette,
                color = palette.accent,
                compact = compact,
                modifier = Modifier.weight(1f)
            )
            PreviewActionButton(
                label = "EXPORT",
                detail = "16 WAV + CSV",
                palette = palette,
                color = palette.success,
                compact = compact,
                modifier = Modifier.weight(1f),
                primary = true
            )
        }
    }
}

@Composable
private fun PreviewInspectorMetric(
    label: String,
    value: String,
    palette: PreviewPalette,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(palette.controlPressed)
            .border(1.dp, palette.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            label,
            color = palette.textMuted,
            fontSize = 7.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.45.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            value,
            color = palette.text,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PreviewParameterRow(
    parameter: PreviewParameter,
    value: Float,
    onValueChange: (Float) -> Unit,
    palette: PreviewPalette,
    compact: Boolean,
    index: Int
) {
    val shape = RoundedCornerShape(7.dp)
    val displayValue = if (value == parameter.value) {
        parameter.display
    } else {
        when (parameter.id) {
            "pitch" -> "%+.1f st".format(Locale.ROOT, (value - 0.5f) * 24f)
            "decay" -> "${(120 + value * 600).toInt()} ms"
            "output" -> "%.1f dB".format(Locale.ROOT, -18f + value * 22f)
            "sensitivity" -> "${(value * 100).toInt()}%"
            "threshold" -> "%.0f dB".format(Locale.ROOT, -60f + value * 64f)
            "preRoll" -> "${(value * 24f).toInt()} ms"
            "gain" -> "%.1f dB".format(Locale.ROOT, -6.4f + value * 10f)
            else -> "${(value * 100).toInt()}%"
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (index % 2 == 0) palette.surfaceRaised else palette.controlPressed.copy(alpha = 0.58f))
            .border(1.dp, palette.border, shape)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 3.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Column(Modifier.width(if (compact) 84.dp else 100.dp)) {
            Text(
                parameter.label,
                color = palette.text,
                fontSize = if (compact) 9.sp else 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.35.sp
            )
            Text(
                parameter.detail,
                color = palette.textMuted,
                fontSize = if (compact) 7.sp else 8.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.35.sp
            )
        }
        PreviewStudioSlider(
            value = value,
            resetValue = parameter.value,
            onValueChange = onValueChange,
            palette = palette,
            compact = compact,
            tooltip = "${parameter.label} · $displayValue · tap or drag",
            modifier = Modifier.weight(1f)
        )
        Text(
            displayValue,
            color = palette.accent,
            fontSize = if (compact) 9.sp else 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            modifier = Modifier.width(if (compact) 62.dp else 76.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun PreviewControlButton(
    label: String,
    palette: PreviewPalette,
    active: Boolean,
    compact: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(6.dp)
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 80),
        label = "controlButtonScale"
    )
    val fill by animateColorAsState(
        when {
            pressed -> palette.controlPressed
            active -> palette.accent.copy(alpha = 0.17f)
            hovered -> palette.control
            else -> palette.surfaceRaised
        }
    )
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(fill)
            .border(1.dp, if (active || focused) palette.accent else palette.border, shape)
            .drawBehind {
                drawRect(
                    color = Color.Black.copy(alpha = 0.28f),
                    topLeft = Offset(0f, size.height - 2.dp.toPx()),
                    size = Size(size.width, 2.dp.toPx())
                )
            }
            .hoverable(interaction)
            .focusable(interactionSource = interaction)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .graphicsLayer(scaleX = scale, scaleY = scale),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (active) palette.text else palette.textSecondary,
            fontSize = if (compact) 8.sp else 9.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.3.sp
        )
        PreviewTooltipBubble(
            text = when (label) {
                "A/B" -> "Compare the current pad with the original"
                "UNDO" -> "Undo the last pad edit"
                "REROLL" -> "Regenerate this pad"
                "MUTATE" -> "Apply a musical mutation"
                "LOCK" -> "Protect this pad from generation"
                else -> label
            },
            visible = hovered,
            palette = palette
        )
    }
}

@Composable
private fun PreviewActionButton(
    label: String,
    detail: String,
    palette: PreviewPalette,
    color: Color,
    compact: Boolean,
    modifier: Modifier,
    primary: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(7.dp)
    val fill by animateColorAsState(
        when {
            pressed -> lerp(palette.controlPressed, color, 0.10f)
            primary -> lerp(palette.surfaceRaised, color, 0.18f)
            hovered -> lerp(palette.surfaceRaised, color, 0.12f)
            else -> palette.control
        }
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = tween(durationMillis = 85),
        label = "actionButtonScale"
    )
    Column(
        modifier = modifier
            .height(if (compact) 56.dp else 64.dp)
            .clip(shape)
            .background(fill)
            .border(1.dp, if (focused || primary) color else palette.border, shape)
            .drawBehind {
                drawRect(color, Offset.Zero, Size(size.width, 3.dp.toPx()))
            }
            .hoverable(interaction)
            .focusable(interactionSource = interaction)
            .clickable(interaction, indication = null, role = Role.Button, onClick = {})
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .padding(vertical = if (compact) 7.dp else 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            label,
            color = palette.text,
            fontSize = if (compact) 10.sp else 12.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.45.sp
        )
        Text(
            detail,
            color = palette.textMuted,
            fontSize = if (compact) 7.sp else 8.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        PreviewTooltipBubble(
            text = "$label · $detail",
            visible = hovered,
            palette = palette
        )
    }
}

@Composable
private fun PreviewStudioSlider(
    value: Float,
    resetValue: Float,
    onValueChange: (Float) -> Unit,
    palette: PreviewPalette,
    compact: Boolean,
    tooltip: String,
    modifier: Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    var controlSize by remember { mutableStateOf(IntSize.Zero) }
    var dragging by remember { mutableStateOf(false) }
    val thumbScale by animateFloatAsState(
        targetValue = if (dragging || pressed) 1.18f else if (hovered || focused) 1.08f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "sliderThumbScale"
    )
    Box(
        modifier = modifier
            .height(46.dp)
            .onSizeChanged { controlSize = it }
            .hoverable(interaction)
            .focusable(interactionSource = interaction)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val inset = 7.dp.toPx()
                    fun update(x: Float) {
                        val trackWidth = (controlSize.width - inset * 2f).coerceAtLeast(1f)
                        latestOnValueChange(((x - inset) / trackWidth).coerceIn(0f, 1f))
                    }
                    update(down.position.x)
                    down.consume()
                    dragging = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.pressed) {
                                update(change.position.x)
                                change.consume()
                            } else {
                                change.consume()
                                break
                            }
                        }
                    } finally {
                        dragging = false
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val trackHeight = 6.dp.toPx()
            val trackTop = (size.height - trackHeight) / 2f
            val horizontalInset = 7.dp.toPx()
            val trackWidth = (size.width - horizontalInset * 2f).coerceAtLeast(0f)
            val tickTop = trackTop - 4.dp.toPx()
            val tickBottom = trackTop + trackHeight + 4.dp.toPx()
            val activeWidth = trackWidth * value
            val corner = CornerRadius(trackHeight / 2f)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(palette.borderStrong, palette.border)
                ),
                topLeft = Offset(horizontalInset, trackTop),
                size = Size(trackWidth, trackHeight),
                cornerRadius = corner
            )
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(palette.accent.copy(alpha = 0.45f), palette.accent)
                ),
                topLeft = Offset(horizontalInset, trackTop),
                size = Size(activeWidth, trackHeight),
                cornerRadius = corner
            )
            for (tick in 0..4) {
                val x = horizontalInset + trackWidth * tick / 4f
                drawLine(
                    color = palette.textMuted.copy(alpha = 0.55f),
                    start = Offset(x, tickTop),
                    end = Offset(x, tickBottom),
                    strokeWidth = 1.dp.toPx()
                )
            }
            val resetX = horizontalInset + trackWidth * resetValue
            drawLine(
                color = palette.textSecondary.copy(alpha = 0.58f),
                start = Offset(resetX, trackTop - 6.dp.toPx()),
                end = Offset(resetX, trackTop + trackHeight + 6.dp.toPx()),
                strokeWidth = 1.2.dp.toPx()
            )
            val centerX = horizontalInset + activeWidth
            val thumbRadius = (if (compact) 9.dp else 10.dp).toPx() * thumbScale
            if (focused) {
                drawCircle(
                    color = palette.accent.copy(alpha = 0.18f),
                    radius = thumbRadius + 6.dp.toPx(),
                    center = Offset(centerX, size.height / 2f)
                )
            }
            drawCircle(
                color = Color.Black.copy(alpha = 0.5f),
                radius = thumbRadius + 2.dp.toPx(),
                center = Offset(centerX + 1.dp.toPx(), size.height / 2f + 2.dp.toPx())
            )
            drawCircle(
                color = palette.accent,
                radius = thumbRadius,
                center = Offset(centerX, size.height / 2f)
            )
            drawCircle(
                color = palette.text.copy(alpha = 0.88f),
                radius = thumbRadius * 0.24f,
                center = Offset(centerX, size.height / 2f)
            )
        }
        PreviewTooltipBubble(
            text = tooltip,
            visible = hovered,
            palette = palette
        )
    }
}

@Composable
private fun PreviewTooltipBubble(
    text: String,
    visible: Boolean,
    palette: PreviewPalette
) {
    var show by remember(text, visible) { mutableStateOf(false) }
    LaunchedEffect(text, visible) {
        if (visible) {
            delay(360)
            show = true
        } else {
            show = false
        }
    }
    if (show) {
        Popup(
            alignment = Alignment.TopCenter,
            offset = IntOffset(0, -42)
        ) {
            Text(
                text = text,
                color = palette.text,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .shadow(
                        elevation = 8.dp,
                        shape = RoundedCornerShape(6.dp),
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.45f),
                        spotColor = Color.Black.copy(alpha = 0.70f)
                    )
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.controlPressed)
                    .border(BorderStroke(1.dp, palette.borderStrong), RoundedCornerShape(6.dp))
                    .padding(horizontal = 9.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun PreviewSectionLabel(label: String, number: String, palette: PreviewPalette) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            number,
            color = palette.accent,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Black
        )
        Text(
            label,
            color = palette.text,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.55.sp
        )
    }
}

@Composable
private fun PreviewStatusBar(
    palette: PreviewPalette,
    selectedPad: PreviewPad,
    section: String,
    compact: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 29.dp else 33.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(palette.controlPressed)
            .border(1.dp, palette.border, RoundedCornerShape(7.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(palette.success))
        Text(
            "READY",
            color = palette.success,
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.5.sp
        )
        Box(Modifier.size(1.dp, if (compact) 11.dp else 13.dp).background(palette.borderStrong))
        Text(
            "$section · PAD %02d · %s".format(Locale.ROOT, selectedPad.number, selectedPad.name),
            modifier = Modifier.weight(1f),
            color = palette.textSecondary,
            fontSize = if (compact) 8.sp else 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!compact) {
            Text(
                "NATIVE AUDIO  ·  2.7 ms  ·  PEAK -4.2 dB",
                color = palette.textMuted,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            "TOUCH READY · USB 404",
            color = palette.accent,
            fontSize = if (compact) 8.sp else 9.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.3.sp
        )
    }
}

private fun previewPadColor(group: String, palette: PreviewPalette): Color = when (group) {
    "LOW" -> palette.padA
    "MID" -> palette.padB
    "HIGH" -> palette.padD
    "EMPTY" -> palette.textMuted
    else -> palette.padC
}

private fun previewPageFromEnvironment(): Int = when (
    System.getenv("BOOM404_THEME_PREVIEW_PAGE")
        ?.trim()
        ?.uppercase(Locale.ROOT)
) {
    "PADS", "PADS_COLLECTOR", "4" -> 4
    "SLICER", "SLICER_STUDIO", "5" -> 5
    "1" -> 0
    "PG1", "GENERATOR" -> 0
    else -> 0
}

private fun previewKey(number: Int): String {
    val keys = arrayOf("1", "2", "3", "4", "Q", "W", "E", "R", "A", "S", "D", "F", "Z", "X", "C", "V")
    return keys[(number - 1).coerceIn(keys.indices)]
}

private fun contrastColor(fill: Color, darkSurface: Color): Color {
    fun contrast(first: Color, second: Color): Float {
        val light = maxOf(first.luminance(), second.luminance())
        val dark = minOf(first.luminance(), second.luminance())
        return (light + 0.05f) / (dark + 0.05f)
    }
    val white = Color.White
    return if (contrast(fill, white) >= contrast(fill, darkSurface)) white else darkSurface
}

internal fun previewSquarePadEdge(containerWidth: Dp, containerHeight: Dp, gap: Dp): Dp =
    minOf(
        (containerWidth - gap * 3) / 4,
        (containerHeight - gap * 3) / 4
    ).coerceAtLeast(0.dp)
