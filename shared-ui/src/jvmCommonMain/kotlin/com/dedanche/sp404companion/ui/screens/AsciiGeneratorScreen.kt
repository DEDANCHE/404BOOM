package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.ChopMode
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.audio.DrumHitBank
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.MalletBarSynth
import com.dedanche.sp404companion.core.audio.ReggaeSkankSynth
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.PadBlendConfig
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.VintageMachineGroup
import com.dedanche.sp404companion.core.storage.PresetVaultFilter
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.Sp404FxBus
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import com.dedanche.sp404companion.ui.screens.trxs.TrXsManagerScreen
import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
import com.dedanche.sp404companion.ui.viewmodel.EngineTab
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.MixtapeTemplate
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
import com.dedanche.sp404companion.ui.viewmodel.DesktopPopupRequest
import com.dedanche.sp404companion.ui.viewmodel.ScreenOrientationMode
import com.dedanche.sp404companion.ui.viewmodel.TweakDisplayValues
import com.dedanche.sp404companion.ui.viewmodel.isEmptyCollectorSlot
import com.dedanche.sp404companion.ui.viewmodel.shortAsciiLabel
import com.dedanche.sp404companion.ui.viewmodel.tweakDisplayValues
import com.dedanche.sp404companion.ui.viewmodel.telemetrySummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun AsciiGeneratorScreen(
    viewModel: RandomPadGeneratorViewModel,
    onRequestUsbPermission: (UsbSamplerDevice, Char) -> Unit,
    onRequestBatchUsbPermission: (UsbSamplerDevice) -> Unit = {},
    onLaunchBatchZipExport: () -> Unit = {},
    onLaunchBatchUnzippedExport: () -> Unit = {},
    onLaunchVaultBackup: () -> Unit = {},
    onLaunchActiveKitPack: () -> Unit = {},
    onLaunchVaultRestore: () -> Unit = {},
    onLaunchAudioImport: () -> Unit = {},
    onLaunchSmpBankPull: () -> Unit = {},
    onRequestHardwareScanUsbPermission: (UsbSamplerDevice, Char) -> Unit = { _, _ -> },
    onLaunchTrXsOpenKit: () -> Unit = {},
    onLaunchTrXsSaveKit: () -> Unit = {},
    onLaunchTrXsExportSdZip: () -> Unit = {},
    onLaunchTrXsShareSdZip: () -> Unit = {},
    onLaunchTrXsAudioImport: () -> Unit = {},
    onLaunchTrXsFolderImport: () -> Unit = {}
) {
    val state by viewModel.state.collectAsState()
    val slicing = state.activeTab == EngineTab.SLICER_TAB_ID
    val studio = remember(state.importedSampleAudio?.pcmData, state.importedSampleAudio?.sourceCuts,
        state.importedSampleAudio?.totalFrames, state.importedSampleAudio?.sampleRate) {
        SlicerSession(state.importedSampleAudio?.totalFrames ?: 0).apply {
            state.importedSampleAudio?.sourceCuts?.takeIf { it.isNotEmpty() }?.let { marks = it }
            bpm = state.importedEstimatedBpm?.toInt()?.coerceIn(30, 300) ?: 120
        }
    }
    RememberSliceEdits(studio, state.importedSampleAudio)
    val haptics = LocalHapticFeedback.current
    val theme = if (isDesktopPlatform && state.asciiTheme == AsciiTheme.PRISM) {
        AsciiTheme.TR8S_MACHINE
    } else {
        state.asciiTheme
    }
    val trSurface = remember(theme) {
        if (isDesktopPlatform) {
            TrManagerSurface(
                window = Color(theme.bgHex),
                panel = Color(theme.panelHex),
                panelHigh = Color(theme.panelHighHex),
                panelLow = Color(theme.panelLowHex),
                header = Color(theme.headerHex),
                control = Color(theme.controlHex),
                controlHover = Color(theme.controlHoverHex),
                controlPress = Color(theme.controlPressHex),
                border = Color(theme.borderHex),
                text = Color(theme.fgHex),
                muted = Color(theme.dimHex),
                accent = Color(theme.accentHex),
                accentHover = Color(theme.accentHoverHex),
                accentDark = Color(theme.accentDarkHex),
                signal = Color(theme.signalHex),
                screen = Color(theme.screenHex)
            )
        } else null
    }
    val fg = Color(theme.fgHex)
    val bg = Color(theme.bgHex)
    val dim = Color(theme.dimHex)
    val accent = Color(theme.accentHex)
    val prismColors = remember(theme) { theme.padPaletteHex.map { Color(it) } }
    val isPrism = prismColors.isNotEmpty()

    val headerBorderBrush = remember(theme) {
        if (isPrism) Brush.horizontalGradient(prismColors) else SolidColor(fg)
    }
    val statusBorderBrush = remember(theme) {
        if (isPrism) Brush.horizontalGradient(prismColors.reversed()) else SolidColor(dim)
    }

    var showGenrePicker by remember { mutableStateOf(false) }
    var showScalePicker by remember { mutableStateOf(false) }
    var showBankPicker by remember { mutableStateOf(false) }
    var showVaultModal by remember { mutableStateOf(false) }
    var showBatchModal by remember { mutableStateOf(false) }
    var showBlendModal by remember { mutableStateOf(false) }
    var showPadTweakPopup by remember { mutableStateOf(false) }
    var padActionPopupIndex by remember { mutableStateOf<Int?>(null) }
    val showPadTweakBar = state.isEngineTab || state.isPadsTab
    val previewControls: @Composable () -> Unit = {
        AsciiGeneratorPreviewControls(
            state, viewModel, haptics, fg, bg, accent, showPadTweakBar,
            onShowVault = { showVaultModal = true },
            onShowBatch = { showBatchModal = true }
        )
    }

    val density = LocalDensity.current
    val drag = rememberGeneratorDragController(viewModel, haptics, state.hapticsEnabled, density)
    var containerWidthPx by drag::containerWidthPx
    var containerPosInRoot by drag::containerPosInRoot
    var activeDrag by drag::activeDrag
    var dragRootPos by drag::dragRootPos
    var clearArmed by remember { mutableStateOf(false) }
    var showOptionsPopup by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) {
        viewModel.desktopPopupRequestFlow.collect { request ->
            when (request) {
                DesktopPopupRequest.EXPORT -> showBankPicker = true
                DesktopPopupRequest.OPTIONS -> showOptionsPopup = true
            }
        }
    }
    LaunchedEffect(clearArmed) {
        if (clearArmed) {
            kotlinx.coroutines.delay(3000)
            clearArmed = false
        }
    }
    LaunchedEffect(state.activeTab, state.activeCollectorBankIndex) {
        clearArmed = false
        if (state.activeTab == 20 || state.isTrXsTab ||
            DrumHitBank.forTab(state.activeTab) != null || state.isSkankTab) {
            showGenrePicker = false
        }
    }
    val hoveredDropTarget = drag.hoveredDropTarget

    PlatformBackHandler(enabled = showOptionsPopup || showGenrePicker || showScalePicker || showBankPicker || showVaultModal || showBatchModal || showBlendModal || showPadTweakPopup || padActionPopupIndex != null || state.showSampleChopModal) {
        showOptionsPopup = false
        showGenrePicker = false
        showScalePicker = false
        showBankPicker = false
        showVaultModal = false
        showBatchModal = false
        showBlendModal = false
        showPadTweakPopup = false
        padActionPopupIndex = null
        if (state.showSampleChopModal) viewModel.dismissSampleChopModal()
    }

    PlatformBackHandler(enabled = slicing && studio.full && !studio.showExport) {
        if (!studio.analysing) studio.full = false
    }
    PlatformBackHandler(enabled = !isDesktopPlatform && !state.isEngineTab && !(slicing && studio.full) &&
        !(showOptionsPopup || showGenrePicker || showScalePicker || showBankPicker || showVaultModal ||
            showBatchModal || showBlendModal || showPadTweakPopup || padActionPopupIndex != null || state.showSampleChopModal)
    ) {
        viewModel.setTab(viewModel.lastKitTab)
    }
    val hasOpenModal = showOptionsPopup || studio.showExport || showGenrePicker || showScalePicker || showBankPicker ||
        showVaultModal || showBatchModal || showBlendModal || showPadTweakPopup ||
        padActionPopupIndex != null || state.showSampleChopModal
    val pressedPadKeys = remember(state.activeTab, studio) { mutableSetOf<Key>() }
    val windowFocused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(windowFocused, hasOpenModal) {
        if (!windowFocused || hasOpenModal) {
            pressedPadKeys.clear()
            if (slicing) studio.stopPreview?.invoke()
        }
    }
    val rootFocusRequester = remember { FocusRequester() }
    LaunchedEffect(hasOpenModal, state.activeTab) {
        if (isDesktopPlatform && !hasOpenModal) {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    val rootBgModifier = if (trSurface != null) {
        Modifier.background(
            Brush.verticalGradient(
                0f to trSurface.panelHigh,
                0.18f to trSurface.window,
                1f to trSurface.panelLow
            )
        )
    } else {
        Modifier.background(bg)
    }
    CompositionLocalProvider(LocalTrManagerSurface provides trSurface) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .then(rootBgModifier)
            .systemBarsPadding()
            .padding(8.dp)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (slicing && !hasOpenModal && event.type == KeyEventType.KeyDown) {
                    if (isDesktopPlatform && event.isCtrlPressed && !event.isShiftPressed && !event.isAltPressed &&
                        !studio.analysing && !studio.draggingMarker && !state.isChoppingSample && studio.count > 0) {
                        when (event.key) {
                            Key.D -> { studio.stopPreview?.invoke(); studio.duplicate(); return@onPreviewKeyEvent true }
                            Key.F -> { studio.fitAttack(state.importedSampleAudio?.sampleRate ?: 48000); return@onPreviewKeyEvent true }
                            Key.DirectionLeft, Key.DirectionRight -> if (studio.groupMode) {
                                studio.stopPreview?.invoke()
                                studio.shiftGroup(if (event.key == Key.DirectionLeft) -1 else 1)
                                return@onPreviewKeyEvent true
                            }
                            else -> Unit
                        }
                    }
                    if (isDesktopPlatform && event.isCtrlPressed && event.isShiftPressed &&
                        event.key == Key.G && !event.isAltPressed && studio.count > 0) {
                        studio.cycleWaveGain()
                        return@onPreviewKeyEvent true
                    }
                    if ((event.isCtrlPressed || event.isMetaPressed) && event.key == Key.Z) {
                        if (!studio.analysing && !studio.draggingMarker && studio.count > 0) {
                            studio.stopPreview?.invoke()
                            studio.travel(back = !event.isShiftPressed)
                        }
                        return@onPreviewKeyEvent true
                    }
                    if (isDesktopPlatform && event.isShiftPressed && !event.isCtrlPressed && !event.isMetaPressed &&
                        (event.key == Key.DirectionLeft || event.key == Key.DirectionRight)) {
                        if (studio.count > 0 && !studio.draggingMarker && !studio.analysing && !state.isChoppingSample) {
                            studio.stopPreview?.invoke()
                            val edge = studio.selected + if (event.isAltPressed) 1 else 0
                            studio.nudge(edge, if (event.key == Key.DirectionLeft) -1 else 1)
                        }
                        return@onPreviewKeyEvent true
                    }
                    if (!event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed) {
                        if (event.key == Key.Spacebar) {
                            studio.playToggle?.invoke()
                            return@onPreviewKeyEvent true
                        }
                        val delta = when (event.key) {
                            Key.DirectionLeft -> -1
                            Key.DirectionRight -> 1
                            Key.DirectionUp -> -4
                            Key.DirectionDown -> 4
                            else -> 0
                        }
                        if (delta != 0 && !studio.analysing && studio.count > 0) {
                            val currentSlot = studio.selectedSlot
                            val targetSlot = currentSlot + delta
                            if (currentSlot >= 0 && targetSlot in 0 until studio.padCount) {
                                studio.preferredSlot = targetSlot
                                studio.selected = studio.order[targetSlot]
                                studio.cursor = -1
                                studio.zoomAnchor = null
                                studio.focusRevision++
                            }
                            return@onPreviewKeyEvent true
                        }
                    }
                }
                val padIdx = padIndexForKey(event.key) ?: return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyUp) {
                    pressedPadKeys.remove(event.key)
                    return@onPreviewKeyEvent false
                }
                if (event.type != KeyEventType.KeyDown ||
                    hasOpenModal ||
                    !(state.isEngineTab || state.isPadsTab || slicing) ||
                    event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
                ) {
                    return@onPreviewKeyEvent false
                }
                if (pressedPadKeys.add(event.key)) {
                    if (slicing) studio.trigger?.invoke(padIdx)
                    else viewModel.previewActivePad(padIdx, velocity = 127)
                }
                true
            }
            .onGloballyPositioned {
                containerPosInRoot = it.positionInRoot()
                containerWidthPx = it.size.width
            }
    ) {
        val screenWidth = maxWidth
        val isWideScreen = screenWidth >= 900.dp
        // The desktop inspector lives in the side panel, including in tall windows.
        val isLandscape = isDesktopPlatform || screenWidth > maxHeight || isWideScreen
        LaunchedEffect(
            state.activeTab,
            state.activeCollectorBankIndex,
            isLandscape,
            hasOpenModal
        ) {
            activeDrag = null
        }

        val slicerContent = remember(studio, viewModel, fg, bg, accent, prismColors, onLaunchAudioImport, onRequestUsbPermission) {
            movableContentOf<GeneratorUiState, Modifier> { slicerState, slicerMod ->
                SlicerStudio(slicerState, studio, viewModel, fg, bg, accent, prismColors, onLaunchAudioImport, onRequestUsbPermission, slicerMod)
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (slicing && studio.full) {
                slicerContent(state, Modifier.fillMaxSize())
                return@Column
            }
            ScreenSection {
                // === TOP TAB HEADER: 2-ROW CATEGORY SWITCHER + PINNED [OPT] ===
                val categories = remember(isPrism, fg, accent, prismColors) {
                    val eng1Tabs = listOf(
                        Triple(0, "[VA]", fg),
                        Triple(2, "[FM]", if (isPrism) prismColors.prismAt(2) else fg),
                        Triple(3, "[HYB]", if (isPrism) prismColors.prismAt(3) else accent),
                        Triple(5, "[ADD]", if (isPrism) prismColors.prismAt(5) else accent),
                        Triple(1, "[808]", accent),
                        Triple(4, "[CHP]", if (isPrism) prismColors.prismAt(4) else accent)
                    )
                    val eng2Tabs = listOf(
                        Triple(12, "[PRC]", if (isPrism) prismColors.prismAt(2) else fg),
                        Triple(7, "[LAT]", if (isPrism) prismColors.prismAt(1) else accent),
                        Triple(17, "[AFR]", if (isPrism) prismColors.prismAt(1) else accent),
                        Triple(18, "[ASI]", if (isPrism) prismColors.prismAt(2) else fg),
                        Triple(MalletBarSynth.TAB, "[MLT]", if (isPrism) prismColors.prismAt(3) else accent),
                        Triple(VintageDrumSynth.TAB, "[OLD]", if (isPrism) prismColors.prismAt(4) else accent)
                    )
                    listOf(
                        Triple(0, "[ENG1]", eng1Tabs),
                        Triple(1, "[ENG2]", eng2Tabs),
                        Triple(2, "[ENG3]", listOf(
                            Triple(DrumHitBank.BASS_DRUM.tab, "[BD]", if (isPrism) prismColors.prismAt(2) else fg),
                            Triple(DrumHitBank.SNARE_DRUM.tab, "[SN]", if (isPrism) prismColors.prismAt(3) else accent),
                            Triple(DrumHitBank.HI_HAT.tab, "[HH]", if (isPrism) prismColors.prismAt(5) else fg),
                            Triple(DrumHitBank.COWBELL.tab, "[CB]", if (isPrism) prismColors.prismAt(1) else accent),
                            Triple(DrumHitBank.HANDCLAP.tab, "[HC]", if (isPrism) prismColors.prismAt(3) else accent),
                            Triple(ReggaeSkankSynth.TAB, "[SK]", if (isPrism) prismColors.prismAt(4) else fg)
                        ))
                    )
                }
                val eng1Tabs = categories[0].third
                var selectedCategory by remember { mutableStateOf(0) }
                var lastPadsSubTab by remember { mutableIntStateOf(EngineTab.COLLECTOR_TAB_ID) }
                LaunchedEffect(state.activeTab) {
                    if (isDesktopPlatform && state.isTrXsTab) {
                        viewModel.setTab(EngineTab.COLLECTOR_TAB_ID)
                        return@LaunchedEffect
                    }
                    if (isDesktopPlatform && state.activeTab == 19) {
                        showOptionsPopup = true
                        viewModel.setTab(viewModel.lastKitTab)
                        return@LaunchedEffect
                    }
                    val owner = categories.firstOrNull { (_, _, tabs) -> tabs.any { it.first == state.activeTab } }
                    if (owner != null) selectedCategory = owner.first
                    if (state.isPadsSection) lastPadsSubTab = state.activeTab
                }
                val visibleEngineTabs = categories.firstOrNull { it.first == selectedCategory }?.third ?: eng1Tabs

                val headerModifier = if (trSurface != null) {
                    val headerShape = RoundedCornerShape(6.dp)
                    Modifier
                        .fillMaxWidth()
                        .clip(headerShape)
                        .background(
                            Brush.verticalGradient(
                                0f to trSurface.panelHigh,
                                0.85f to trSurface.header,
                                1f to trSurface.panelLow
                            )
                        )
                        .border(1.dp, trSurface.border, headerShape)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .border(BorderStroke(1.dp, headerBorderBrush))
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                }
                Column(
                    modifier = headerModifier,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            @Composable
                            fun CategoryTab(label: String, selected: Boolean, fg: Color, bg: Color, click: () -> Unit) {
                                if (isDesktopPlatform || screenWidth >= 400.dp) {
                                    AsciiTabButton(label, selected, fg, bg, onClick = click)
                                } else {
                                    Text(label, color = if (selected) bg else fg, fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.background(if (selected) fg else bg)
                                            .clickable(onClick = click).padding(horizontal = 2.dp, vertical = 10.dp))
                                }
                            }
                            categories.forEach { (catIdx, catLabel, catTabs) ->
                                val isCatSelected = state.isEngineTab && selectedCategory == catIdx
                                val catColor = if (catIdx == 0) fg else if (isPrism) prismColors[(catIdx + 1) % prismColors.size] else accent
                                CategoryTab(
                                    label = catLabel,
                                    selected = isCatSelected,
                                    fg = catColor,
                                    bg = bg
                                ) {
                                    selectedCategory = catIdx
                                    if (catTabs.none { it.first == state.activeTab }) {
                                        viewModel.setTab(catTabs.first().first)
                                    }
                                }
                            }
                            CategoryTab(
                                label = "[PADS]",
                                selected = state.isPadsSection,
                                fg = if (isPrism) prismColors[4 % prismColors.size] else accent,
                                bg = bg
                            ) {
                                viewModel.setTab(lastPadsSubTab)
                            }
                            CategoryTab(
                                label = if (isDesktopPlatform) "[SLICER STUDIO]" else "[SLICER]",
                                selected = slicing, fg = accent, bg = bg
                            ) { viewModel.setTab(EngineTab.SLICER_TAB_ID) }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsciiTabButton(
                                label = "[OPT]",
                                selected = if (isDesktopPlatform) showOptionsPopup else state.activeTab == 19,
                                fg = fg,
                                bg = bg
                            ) {
                                if (isDesktopPlatform) {
                                    showOptionsPopup = !showOptionsPopup
                                } else {
                                    viewModel.setTab(19)
                                }
                            }
                            if (state.usbConnected) {
                                Text(
                                    text = "[404]",
                                    color = accent,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, if (isLandscape) Alignment.Start else Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (slicing) {
                            AsciiTabButton("[IMPORT]", false, fg, bg) {
                                if (!state.isChoppingSample && !studio.analysing) {
                                    studio.stopPreview?.invoke()
                                    onLaunchAudioImport()
                                }
                            }
                            val canExport = studio.count > 0 && !studio.analysing && !state.isChoppingSample && !state.isExporting
                            AsciiTabButton("[EXPORT]", studio.showExport, if (canExport) accent else dim, bg) {
                                if (canExport) studio.showExport = true
                            }
                            Text(state.importedSampleName.ifBlank { "SAMPLE SLICER" }.take(26),
                                color = fg, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        } else if (state.isPadsSection) {
                            AsciiTabButton(
                                label = "[SP404MK2]",
                                selected = state.isPadsTab,
                                fg = fg,
                                bg = bg
                            ) {
                                viewModel.setTab(EngineTab.COLLECTOR_TAB_ID)
                            }
                            if (!isDesktopPlatform) {
                                AsciiTabButton(
                                    label = "[TR-Xs]",
                                    selected = state.isTrXsTab,
                                    fg = accent,
                                    bg = bg
                                ) {
                                    viewModel.setTab(EngineTab.TR_XS_TAB_ID)
                                }
                            }
                            Text(
                                text = "|",
                                color = dim,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            )
                            if (state.isPadsTab) {
                                state.collectorBanks.forEachIndexed { bIdx, bankPads ->
                                    val filled = bankPads.count { !it.isEmptyCollectorSlot() }
                                    val bColor = if (isPrism) prismColors[bIdx % prismColors.size] else if (filled == 16) accent else fg
                                    AsciiTabButton(
                                        label = "[B${bIdx + 1} %02d/16]".format(Locale.ROOT, filled),
                                        selected = state.activeCollectorBankIndex == bIdx,
                                        fg = bColor,
                                        bg = bg
                                    ) {
                                        viewModel.selectCollectorBank(bIdx)
                                    }
                                }
                            } else if (!isDesktopPlatform && state.isTrXsTab) {
                                AsciiTabButton(
                                    label = "[TR-6S ${state.tr6sFilledCount}/6]",
                                    selected = state.trXsActiveMachine == MachineType.TR_6S,
                                    fg = fg,
                                    bg = bg
                                ) {
                                    viewModel.selectTrXsMachine(MachineType.TR_6S)
                                }
                                AsciiTabButton(
                                    label = "[TR-8S ${state.tr8sFilledCount}/11]",
                                    selected = state.trXsActiveMachine == MachineType.TR_8S,
                                    fg = accent,
                                    bg = bg
                                ) {
                                    viewModel.selectTrXsMachine(MachineType.TR_8S)
                                }
                            }
                        } else {
                            visibleEngineTabs.forEach { (idx, label, color) ->
                                AsciiTabButton(label = label, selected = state.activeTab == idx, fg = color, bg = bg) {
                                    viewModel.setTab(idx)
                                }
                            }
                        }
                    }
                }

                if (state.powerDrainWarning) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, accent)
                            .clickable { viewModel.dismissPowerWarning() }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "[!] USB POWER DRAIN: USE AC/AA ON SP404",
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text("[X]", color = accent, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))

                val sessionSaveFailed by viewModel.sessionSaveFailed.collectAsState()
                if (sessionSaveFailed) {
                    Text(
                        text = "SESSION SAVE FAILED — RETRYING",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }

                val sessionRecoveryArchived by viewModel.sessionRecoveryArchived.collectAsState()
                if (sessionRecoveryArchived) {
                    Text(
                        text = "DAMAGED SESSION ARCHIVED WITH ITS AUDIO",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }

                val unverifiedZipCount by viewModel.unverifiedZipCount.collectAsState()
                if (unverifiedZipCount > 0) {
                    Text(
                        text = "CHECK $unverifiedZipCount UNVERIFIED ZIP FILE(S) [X]",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        modifier = Modifier.fillMaxWidth().clickable { viewModel.dismissUnverifiedZipWarning() }
                    )
                }

                val statusModifier = if (trSurface != null) {
                    val statusShape = RoundedCornerShape(4.dp)
                    Modifier
                        .fillMaxWidth()
                        .clip(statusShape)
                        .background(trSurface.screen)
                        .border(1.dp, trSurface.border, statusShape)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .border(BorderStroke(1.dp, statusBorderBrush))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                }
                Row(
                    modifier = statusModifier,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsciiStatusText(
                        baseStatus = state.statusMessage,
                        triggerStatusFlow = viewModel.liveTriggerStatus,
                        accent = trSurface?.signal ?: accent,
                        modifier = Modifier.weight(1f)
                    )
                    if (!slicing) previewControls()
                }
            }

            if (state.verifiedSdFolders.isNotEmpty()) {
                ScreenSection {
                    var showFolders by remember { mutableStateOf(true) }
                    Text(
                        text = if (showFolders) "[−] VERIFIED SD FOLDERS" else "[+] VERIFIED SD FOLDERS",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clickable { showFolders = !showFolders }
                            .padding(vertical = if (isDesktopPlatform) 2.dp else 6.dp)
                    )
                    if (showFolders) {
                        SelectionContainer {
                            Column(Modifier.fillMaxWidth().heightIn(max = 88.dp).verticalScroll(rememberScrollState())) {
                                val sortedFolders = remember(state.verifiedSdFolders) { state.verifiedSdFolders.toSortedMap() }
                                sortedFolders.forEach { (bank, path) ->
                                    Text("$bank  $path", color = fg, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }

            if (!isDesktopPlatform && state.isTrXsTab) {
                val isMonoTheme = theme == AsciiTheme.BW || theme.fgHex == theme.accentHex
                TrXsManagerScreen(
                    kit = state.activeTrXsKit,
                    conversionTarget = if (state.trXsActiveMachine == MachineType.TR_8S) state.tr6sKit else state.tr8sKit,
                    tr6sRevision = state.tr6sRevision,
                    tr8sRevision = state.tr8sRevision,
                    selectedPadIndex = state.trXsSelectedPadIndex,
                    isLandscape = isLandscape,
                    fg = fg,
                    bg = bg,
                    dim = dim,
                    accent = accent,
                    prismColors = prismColors,
                    isMonoTheme = isMonoTheme,
                    hapticsEnabled = state.hapticsEnabled,
                    audioPlayer = viewModel.trXsAudioPlayer,
                    usbMidi = viewModel.rolandUsbMidi,
                    onSelectPad = viewModel::selectTrXsPad,
                    onKitNameCommit = viewModel::setTrXsKitName,
                    onUpdatePadParams = viewModel::updateTrXsPadParams,
                    onCopyPad = viewModel::copyTrXsPad,
                    onKitUpdated = viewModel::updateTrXsKit,
                    onRunDspAsync = viewModel::runTrXsDspAsync,
                    onConvertMachine = viewModel::convertActiveTrXsKit,
                    onPickAudioSample = onLaunchTrXsAudioImport,
                    onPickSampleFolder = onLaunchTrXsFolderImport,
                    onOpenKitFile = onLaunchTrXsOpenKit,
                    onSaveKitFile = onLaunchTrXsSaveKit,
                    onExportSdZip = onLaunchTrXsExportSdZip,
                    onShareSdZip = onLaunchTrXsShareSdZip,
                    onClearKit = viewModel::clearActiveTrXsKit,
                    modifier = Modifier.weight(1f).padding(top = 6.dp)
                )
                return@Column
            }

            if (slicing) {
                slicerContent(state, Modifier.weight(1f).fillMaxWidth())
                return@Column
            }

            AsciiGeneratorWorkspace(
                state = state,
                viewModel = viewModel,
                haptics = haptics,
                drag = drag,
                previewControls = previewControls,
                isLandscape = isLandscape,
                screenWidth = screenWidth,
                fg = fg,
                bg = bg,
                dim = dim,
                accent = accent,
                prismColors = prismColors,
                clearArmed = clearArmed,
                onClearArmedChange = { clearArmed = it },
                onShowGenrePicker = { showGenrePicker = true },
                onShowScalePicker = { showScalePicker = true },
                onShowBankPicker = { showBankPicker = true },
                onShowBlendModal = { showBlendModal = true },
                onOpenPadActions = { padIndex -> padActionPopupIndex = padIndex },
                onOpenPadTweak = { padIndex ->
                    viewModel.selectPadForTweaking(padIndex)
                    showPadTweakPopup = true
                },
                onLaunchAudioImport = onLaunchAudioImport,
                onLaunchSmpBankPull = onLaunchSmpBankPull,
                onRequestHardwareScanUsbPermission = onRequestHardwareScanUsbPermission
            )
        }

        AsciiGeneratorModals(
            state = state,
            viewModel = viewModel,
            visibility = GeneratorModalVisibility(
                showScalePicker, showGenrePicker, showBankPicker, showVaultModal, showBatchModal, showBlendModal
            ),
            actions = GeneratorModalActions(
                dismissScale = { showScalePicker = false },
                dismissGenre = { showGenrePicker = false },
                dismissBank = { showBankPicker = false },
                dismissVault = { showVaultModal = false },
                dismissBatch = { showBatchModal = false },
                dismissBlend = { showBlendModal = false },
                showBatch = { showBatchModal = true }
            ),
            fg = fg, bg = bg, dim = dim, accent = accent,
            prismColors = prismColors, headerBorderBrush = headerBorderBrush,
            onRequestUsbPermission = onRequestUsbPermission,
            onRequestBatchUsbPermission = onRequestBatchUsbPermission,
            onLaunchBatchZipExport = onLaunchBatchZipExport,
            onLaunchBatchUnzippedExport = onLaunchBatchUnzippedExport,
            onLaunchVaultBackup = onLaunchVaultBackup,
            onLaunchVaultRestore = onLaunchVaultRestore,
            onLaunchActiveKitPack = onLaunchActiveKitPack
        )

        padActionPopupIndex?.let { padIndex ->
            val slot = state.activePads.getOrNull(padIndex)
            val isEmptySlot = slot == null || slot.isEmptyCollectorSlot()
            val isLocked = !isEmptySlot && slot?.isLocked == true
            val canSend = !isEmptySlot && !state.isExporting
            val padTitle = slot?.kitPad?.name?.uppercase(Locale.ROOT)?.ifBlank { "EMPTY" } ?: "EMPTY"
            PlatformPopupWindow(
                title = "404BOOM — PAD %02d".format(Locale.ROOT, padIndex + 1),
                onDismiss = { padActionPopupIndex = null },
                widthDp = 460,
                heightDp = 360
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { padActionPopupIndex = null }
                        )
                        .padding(if (isDesktopPlatform) 16.dp else 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp)
                            .wrapContentHeight()
                            .heightIn(max = 560.dp)
                            .verticalScroll(rememberScrollState())
                            .background(bg)
                            .border(2.dp, accent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PAD %02d: %s".format(Locale.ROOT, padIndex + 1, padTitle),
                                color = accent,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "[X]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { padActionPopupIndex = null }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        @Composable
                        fun PopupActionButton(
                            label: String,
                            enabled: Boolean = true,
                            highlighted: Boolean = false,
                            modifier: Modifier = Modifier.fillMaxWidth(),
                            onClick: () -> Unit
                        ) {
                            Box(
                                modifier = modifier
                                    .heightIn(min = 48.dp)
                                    .background(if (highlighted) accent else bg)
                                    .border(1.dp, if (enabled) accent else dim.copy(alpha = 0.45f))
                                    .clickable(enabled = enabled) {
                                        onClick()
                                        padActionPopupIndex = null
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = when {
                                        !enabled -> dim.copy(alpha = 0.5f)
                                        highlighted -> contrastOnFill(accent, bg)
                                        else -> fg
                                    },
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PopupActionButton(
                                label = "[TWEAK]",
                                enabled = !isEmptySlot && !state.isExporting,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    viewModel.selectPadForTweaking(padIndex)
                                    showPadTweakPopup = true
                                }
                            )
                            PopupActionButton(
                                label = if (isLocked) "[UNLOCK]" else "[LOCK]",
                                enabled = !isEmptySlot && !state.isExporting,
                                highlighted = isLocked,
                                modifier = Modifier.weight(1f),
                                onClick = { viewModel.toggleActivePadLock(padIndex) }
                            )
                        }
                        PopupActionButton(
                            label = "[SEND TO SP404MK2]",
                            enabled = canSend && !state.isPadsTab,
                            onClick = { viewModel.dropPadToCollector(padIndex) }
                        )
                        if (!isDesktopPlatform) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PopupActionButton(
                                    label = "[SEND TO TR6S]",
                                    enabled = canSend,
                                    modifier = Modifier.weight(1f),
                                    onClick = { viewModel.dropPadToTrXs(padIndex, MachineType.TR_6S, sendToBoth = false) }
                                )
                                PopupActionButton(
                                    label = "[SEND TO TR8S]",
                                    enabled = canSend,
                                    modifier = Modifier.weight(1f),
                                    onClick = { viewModel.dropPadToTrXs(padIndex, MachineType.TR_8S, sendToBoth = false) }
                                )
                            }
                            PopupActionButton(
                                label = "[SEND TO 6+8]",
                                enabled = canSend,
                                onClick = { viewModel.dropPadToTrXs(padIndex, MachineType.TR_8S, sendToBoth = true) }
                            )
                        }
                    }
                }
            }
        }

        if (showPadTweakPopup) {
            PlatformPopupWindow(
                title = "404BOOM — TWK",
                onDismiss = { showPadTweakPopup = false },
                widthDp = 720,
                heightDp = 720
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg.copy(alpha = 0.98f))
                        .padding(8.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = "[X]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .border(1.dp, dim)
                                    .clickable { showPadTweakPopup = false }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        val twkPreviewControls: @Composable () -> Unit = {
                            AsciiGeneratorPreviewControls(
                                state, viewModel, haptics, fg, bg, accent, showPadTweakBar,
                                onShowVault = { showPadTweakPopup = false; showVaultModal = true },
                                onShowBatch = { showPadTweakPopup = false; showBatchModal = true }
                            )
                        }
                        AsciiGeneratorTweakPanel(
                            state = state,
                            viewModel = viewModel,
                            haptics = haptics,
                            previewControls = twkPreviewControls,
                            isLandscape = isLandscape,
                            panelWidth = screenWidth,
                            fg = fg,
                            bg = bg,
                            dim = dim,
                            accent = accent
                        )
                    }
                }
            }
        }

        if (isDesktopPlatform && showOptionsPopup) {
            PlatformPopupWindow(
                title = "404BOOM — Options",
                onDismiss = { showOptionsPopup = false },
                widthDp = 680,
                heightDp = 720
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg)
                        .padding(12.dp)
                ) {
                    AsciiOptionsTab(
                        state = state,
                        fg = fg,
                        bg = bg,
                        accent = accent,
                        dim = dim,
                        prismColors = prismColors,
                        viewModel = viewModel,
                        onLaunchSmpBankPull = onLaunchSmpBankPull,
                        onRequestHardwareScanUsbPermission = onRequestHardwareScanUsbPermission
                    )
                }
            }
        }


        activeDrag?.let { drag ->
            val dragOffsetY = remember(density) { with(density) { 56.dp.toPx() } }
            val fallbackPillWidthPx = remember(density) { with(density) { 250.dp.toPx().roundToInt() } }
            var dragPillWidthPx by remember { mutableIntStateOf(0) }
            val isAnyHovered = hoveredDropTarget != null
            val targetLabel = when (hoveredDropTarget) {
                DropZoneTarget.SP404MK2 -> "SP404"
                DropZoneTarget.TR_6S -> if (state.trDropLinkBoth) "TR-6S+8S" else "TR-6S"
                DropZoneTarget.TR_8S -> if (state.trDropLinkBoth) "TR-6S+8S" else "TR-8S"
                null -> null
            }
            Box(
                modifier = Modifier
                    .onSizeChanged { dragPillWidthPx = it.width }
                    .offset {
                        val effectiveWidthPx = if (dragPillWidthPx > 0) dragPillWidthPx else fallbackPillWidthPx
                        val maxX = (containerWidthPx - effectiveWidthPx).coerceAtLeast(0)
                        val relX = (dragRootPos.x - containerPosInRoot.x - effectiveWidthPx / 2f).roundToInt().coerceIn(0, maxX)
                        val relY = (dragRootPos.y - containerPosInRoot.y - dragOffsetY).roundToInt().coerceAtLeast(0)
                        IntOffset(relX, relY)
                    }
                    .background(if (isAnyHovered) accent else bg)
                    .border(BorderStroke(1.5.dp, if (isAnyHovered) fg else accent))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (targetLabel != null) {
                        "[+ ${drag.label.take(10)} -> $targetLabel]"
                    } else if (isDesktopPlatform) {
                        val bIdx = state.activeCollectorBankIndex.coerceIn(0, 9)
                        "[DRAG ${drag.label.take(10)} -> SP404 B${bIdx + 1}]"
                    } else {
                        "[DRAG ${drag.label.take(10)} -> 404 / 6S / 8S]"
                    },
                    color = if (isAnyHovered) contrastOnFill(accent, bg) else accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
    }
}

private fun padIndexForKey(key: Key): Int? = when (key) {
    Key.One -> 0
    Key.Two -> 1
    Key.Three -> 2
    Key.Four -> 3
    Key.Q -> 4
    Key.W -> 5
    Key.E -> 6
    Key.R -> 7
    Key.A -> 8
    Key.S -> 9
    Key.D -> 10
    Key.F -> 11
    Key.Z -> 12
    Key.X -> 13
    Key.C -> 14
    Key.V -> 15
    else -> null
}

