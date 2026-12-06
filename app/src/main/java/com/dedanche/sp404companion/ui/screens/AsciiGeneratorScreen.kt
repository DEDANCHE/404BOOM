package com.dedanche.sp404companion.ui.screens

import android.hardware.usb.UsbDevice
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.ChopMode
import com.dedanche.sp404companion.core.audio.CuicaBank
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.audio.ClavesGuiroBank
import com.dedanche.sp404companion.core.audio.DrumHitBank
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.MalletBarSynth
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
import com.dedanche.sp404companion.ui.screens.trxs.TrXsManagerScreen
import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
import com.dedanche.sp404companion.ui.viewmodel.EngineTab
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.MixtapeTemplate
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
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
    onRequestUsbPermission: (UsbDevice, Char) -> Unit,
    onRequestBatchUsbPermission: (UsbDevice) -> Unit = {},
    onLaunchBatchZipExport: () -> Unit = {},
    onLaunchBatchUnzippedExport: () -> Unit = {},
    onLaunchMidiExport: () -> Unit = {},
    onLaunchVaultBackup: () -> Unit = {},
    onLaunchActiveKitPack: () -> Unit = {},
    onLaunchVaultRestore: () -> Unit = {},
    onLaunchAudioImport: () -> Unit = {},
    onLaunchSmpBankPull: () -> Unit = {},
    onRequestHardwareScanUsbPermission: (UsbDevice, Char) -> Unit = { _, _ -> },
    onLaunchTrXsOpenKit: () -> Unit = {},
    onLaunchTrXsSaveKit: () -> Unit = {},
    onLaunchTrXsExportSdZip: () -> Unit = {},
    onLaunchTrXsShareSdZip: () -> Unit = {},
    onLaunchTrXsAudioImport: () -> Unit = {},
    onLaunchTrXsFolderImport: () -> Unit = {}
) {
    val state by viewModel.state.collectAsState()
    val sequencerScreenState = rememberSaveableStateHolder()
    val haptics = LocalHapticFeedback.current
    val theme = state.asciiTheme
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

    val showPadTweakBar = state.isEngineTab || state.isPadsTab
    val previewControls: @Composable () -> Unit = {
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
                                    showVaultModal = true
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
                                showBatchModal = true
                            }
                            .padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                    if (state.canPrevActive) {
                        Text(
                            text = "[PREV]",
                            color = contrastOnFill(accent, bg),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(accent)
                                .clickable {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.stepPrevKit()
                                }
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                    if (state.canNextActive) {
                        Text(
                            text = "[NEXT]",
                            color = contrastOnFill(accent, bg),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(accent)
                                .clickable {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.stepNextKit()
                                }
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }

    var containerPosInRoot by remember { mutableStateOf(Offset.Zero) }
    var containerWidthPx by remember { mutableIntStateOf(0) }
    var sp404DropBounds by remember { mutableStateOf<Rect?>(null) }
    var tr6sDropBounds by remember { mutableStateOf<Rect?>(null) }
    var tr8sDropBounds by remember { mutableStateOf<Rect?>(null) }
    var activeDrag by remember { mutableStateOf<PadDragState?>(null) }
    var dragRootPos by remember { mutableStateOf(Offset.Zero) }
    var clearArmed by remember { mutableStateOf(false) }
    LaunchedEffect(clearArmed) {
        if (clearArmed) {
            kotlinx.coroutines.delay(3000)
            clearArmed = false
        }
    }
    LaunchedEffect(state.activeTab, state.activeCollectorBankIndex) {
        clearArmed = false
        if (state.activeTab == 20 || state.isTrXsTab || state.isCuicaTab || state.isClavesGuiroTab ||
            DrumHitBank.forTab(state.activeTab) != null) {
            showGenrePicker = false
        }
    }
    val density = LocalDensity.current
    val dropInflatePx = remember(density) { with(density) { 10.dp.toPx() } }
    val latestHapticsEnabled by rememberUpdatedState(state.hapticsEnabled)
    val latestHaptics by rememberUpdatedState(haptics)
    fun Rect.containsVerticalSlack(pos: Offset, slackY: Float): Boolean =
        pos.x in left..right && pos.y in (top - slackY)..(bottom + slackY)
    fun resolveDropTarget(pos: Offset): DropZoneTarget? = when {
        sp404DropBounds?.contains(pos) == true -> DropZoneTarget.SP404MK2
        tr6sDropBounds?.contains(pos) == true -> DropZoneTarget.TR_6S
        tr8sDropBounds?.contains(pos) == true -> DropZoneTarget.TR_8S
        sp404DropBounds?.containsVerticalSlack(pos, dropInflatePx) == true -> DropZoneTarget.SP404MK2
        tr6sDropBounds?.containsVerticalSlack(pos, dropInflatePx) == true -> DropZoneTarget.TR_6S
        tr8sDropBounds?.containsVerticalSlack(pos, dropInflatePx) == true -> DropZoneTarget.TR_8S
        else -> null
    }
    val handlePadDragMove: (Int, Long, String, Offset) -> Unit = remember {
        { padIdx, pointerId, label, rootPos ->
            val cur = activeDrag
            if (cur == null) {
                dragRootPos = rootPos
                activeDrag = PadDragState(padIdx, pointerId, label, rootPos)
            } else if (cur.padIndex == padIdx && cur.pointerId == pointerId) {
                dragRootPos = rootPos
            }
        }
    }
    val handlePadDragEnd: (Int, Long, Offset) -> Unit = remember(viewModel, dropInflatePx) {
        { padIdx, pointerId, rootPos ->
            val cur = activeDrag
            if (cur != null && cur.padIndex == padIdx && cur.pointerId == pointerId) {
                val target = resolveDropTarget(rootPos)
                activeDrag = null
                if (target != null) {
                    if (latestHapticsEnabled) latestHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    when (target) {
                        DropZoneTarget.SP404MK2 -> viewModel.dropPadToCollector(padIdx)
                        DropZoneTarget.TR_6S -> viewModel.dropPadToTrXs(padIdx, MachineType.TR_6S)
                        DropZoneTarget.TR_8S -> viewModel.dropPadToTrXs(padIdx, MachineType.TR_8S)
                    }
                }
            }
        }
    }
    val handlePadDragCancel: (Int, Long) -> Unit = remember {
        { padIdx, pointerId ->
            val cur = activeDrag
            if (cur != null && cur.padIndex == padIdx && cur.pointerId == pointerId) {
                activeDrag = null
            }
        }
    }
    val hoveredDropTarget by remember(dropInflatePx) {
        derivedStateOf {
            if (activeDrag != null) resolveDropTarget(dragRootPos) else null
        }
    }

    BackHandler(enabled = showGenrePicker || showScalePicker || showBankPicker || showVaultModal || showBatchModal || showBlendModal || state.showSampleChopModal) {
        showGenrePicker = false
        showScalePicker = false
        showBankPicker = false
        showVaultModal = false
        showBatchModal = false
        showBlendModal = false
        if (state.showSampleChopModal) viewModel.dismissSampleChopModal()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .systemBarsPadding()
            .padding(8.dp)
            .onGloballyPositioned {
                containerPosInRoot = it.positionInRoot()
                containerWidthPx = it.size.width
            }
    ) {
        val screenWidth = maxWidth
        val isLandscape = screenWidth > maxHeight
        LaunchedEffect(
            state.activeTab,
            isLandscape,
            showGenrePicker,
            showScalePicker,
            showBankPicker,
            showVaultModal,
            showBatchModal,
            showBlendModal,
            state.showSampleChopModal
        ) {
            activeDrag = null
        }

        Column(modifier = Modifier.fillMaxSize()) {
            ScreenSection {
                // === TOP TAB HEADER: 2-ROW CATEGORY SWITCHER + PINNED [OPT] ===
                val categories = remember(isPrism, fg, accent, prismColors) {
                    val eng1Tabs = listOf(
                        Triple(0, "[VA]", fg),
                        Triple(2, "[FM]", if (isPrism) prismColors.prismAt(2) else fg),
                        Triple(3, "[MDL]", if (isPrism) prismColors.prismAt(3) else accent),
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
                            Triple(DrumHitBank.HANDCLAP.tab, "[HC]", if (isPrism) prismColors.prismAt(3) else accent)
                        ))
                    )
                }
                val eng1Tabs = categories[0].third
                var selectedCategory by remember { mutableStateOf(0) }
                var lastPadsSubTab by remember { mutableIntStateOf(EngineTab.COLLECTOR_TAB_ID) }
                LaunchedEffect(state.activeTab) {
                    val owner = categories.firstOrNull { (_, _, tabs) -> tabs.any { it.first == state.activeTab } }
                    if (owner != null) selectedCategory = owner.first
                    if (state.isPadsSection) lastPadsSubTab = state.activeTab
                }
                val visibleEngineTabs = categories.firstOrNull { it.first == selectedCategory }?.third ?: eng1Tabs

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(BorderStroke(1.dp, headerBorderBrush))
                        .padding(horizontal = 4.dp, vertical = 4.dp),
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
                            categories.forEach { (catIdx, catLabel, catTabs) ->
                                val isCatSelected = state.isEngineTab && selectedCategory == catIdx
                                val catColor = if (catIdx == 0) fg else if (isPrism) prismColors[(catIdx + 1) % prismColors.size] else accent
                                AsciiTabButton(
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
                            AsciiTabButton(
                                label = "[PADS]",
                                selected = state.isPadsSection,
                                fg = if (isPrism) prismColors[4 % prismColors.size] else accent,
                                bg = bg
                            ) {
                                viewModel.setTab(lastPadsSubTab)
                            }
                            AsciiTabButton("[SEQ]", state.isSequencerTab, accent, bg) {
                                viewModel.setTab(EngineTab.SEQUENCER_TAB_ID)
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsciiTabButton(label = "[OPT]", selected = state.activeTab == 19, fg = fg, bg = bg) {
                                viewModel.setTab(19)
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
                    if (!state.isSequencerTab) Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, if (isLandscape) Alignment.Start else Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.isPadsSection) {
                            AsciiTabButton(
                                label = "[SP404MK2]",
                                selected = state.isPadsTab,
                                fg = fg,
                                bg = bg
                            ) {
                                viewModel.setTab(EngineTab.COLLECTOR_TAB_ID)
                            }
                            AsciiTabButton(
                                label = "[TR-Xs]",
                                selected = state.isTrXsTab,
                                fg = accent,
                                bg = bg
                            ) {
                                viewModel.setTab(EngineTab.TR_XS_TAB_ID)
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
                            } else {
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
                            fontWeight = FontWeight.Bold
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

                if (!showPadTweakBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(BorderStroke(1.dp, statusBorderBrush))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsciiStatusText(
                            baseStatus = state.statusMessage,
                            triggerStatusFlow = viewModel.liveTriggerStatus,
                            accent = accent,
                            modifier = Modifier.weight(1f)
                        )
                        previewControls()
                    }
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
                        modifier = Modifier.clickable { showFolders = !showFolders }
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

            if (state.isSequencerTab) {
                sequencerScreenState.SaveableStateProvider("seq") {
                    AsciiSequencer(state, viewModel.sequencer, fg, bg, accent, dim, prismColors,
                        onLoadCollectorBank = viewModel::selectCollectorBank,
                        onLoadPatternSounds = viewModel::loadPatternSounds,
                        availableBouncePadBytes = viewModel::availableBouncePadBytes,
                        onPlaceBouncePad = viewModel::placeBouncePad,
                        onExportUsbBin = viewModel::exportSeqBinToUsb,
                        onImportUsbBin = viewModel::importSeqBinFromUsb,
                        modifier = Modifier.weight(1f).padding(top = 6.dp))
                }
                return@Column
            }

            if (state.isTrXsTab) {
                val isMonoTheme = theme == AsciiTheme.BW || theme.fgHex == theme.accentHex
                TrXsManagerScreen(
                    kit = state.activeTrXsKit,
                    kitRevision = state.trXsKitRevision,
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

            ScreenSection {
                if (showPadTweakBar) {
                    val audioPerformance by viewModel.previewPerformance.collectAsState()
                    audioPerformance.error?.let { message ->
                        Text(message, color = accent, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    AsciiPadTweakBar(
                        state = state,
                        previewControls = previewControls,
                        isLandscape = isLandscape,
                        panelWidth = screenWidth,
                        fg = fg,
                        bg = bg,
                        dim = dim,
                        accent = accent,
                        onVintageSampleTweak = { pitch, level, hatDecay, attackMs, bendSemis, toggleReverse ->
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.tweakSelectedVintageSampleVoice(
                                pitchDelta = pitch,
                                levelDelta = level,
                                hatDecayDelta = hatDecay,
                                attackDeltaMs = attackMs,
                                bendDeltaSemis = bendSemis,
                                toggleReverse = toggleReverse
                            )
                        },
                        onTweak = { pitch, decay, tone, drive, punch, res ->
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.tweakSelectedPad(
                                pitchDeltaSemis = pitch,
                                decayMult = decay,
                                toneMult = tone,
                                driveDelta = drive,
                                punchDelta = punch,
                                resDelta = res
                            )
                        },
                        onRerollPad = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.rerollSelectedPad()
                        },
                        onMutatePad = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.mutateSelectedPad()
                        },
                        onToggleMuteGroup = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleSelectedPadMuteGroup()
                        },
                        onToggleAbPad = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleSelectedPadAB()
                        },
                        onUndoPad = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.undoSelectedPadEdit()
                        },
                        onCycleAddMode = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadAdditiveMode()
                        },
                        onCycleAddFormant = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadAddFormant()
                        },
                        onCycleAddOddEven = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadAddOddEven()
                        },
                        onCycleChipWaveform = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadChipWaveform()
                        },
                        onCycleChipBitDepth = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadChipBitDepth()
                        },
                        onCycleChipClockMode = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadChipClockMode()
                        },
                        onCycleFm = { p, op ->
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadFm(p, op)
                        },
                        onCycleMalletInstrument = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletInstrument()
                        },
                        onCycleMalletBuzz = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletBuzz()
                        },
                        onCycleMalletStrike = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletStrike()
                        },
                        onCycleMalletMotor = { depth ->
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletMotor(depth)
                        },
                        onCycleMalletTubeTuning = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletTubeTuning()
                        },
                        malletPedalOpen = audioPerformance.malletPedalOpen,
                        onToggleMalletPedal = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleMalletPedal()
                        },
                        onCycleMalletArticulation = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletArticulation()
                        },
                        onCycleSfx2Voice = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadSfx2Voice()
                        },
                        onCycleSfx2Variant = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadSfx2Variant()
                        },
                        onCycleVintagePreset = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadVintagePreset()
                        },
                        onToggleVintageMode = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleSelectedPadVintageMode()
                        },
                        onCycleVintageStyle = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadVintageStyle()
                        },
                        onToggleVintageReverse = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleSelectedPadVintageReverse()
                        }
                    )
                }

                Spacer(modifier = Modifier.height(5.dp))


            }

            ScreenSection {
                // === TAB CONTENT ===
                if (state.isEngineTab || state.isPadsTab) {
                    val isPads = state.isPadsTab
                    val is808 = state.is808Tab
                    val isFm = state.isFmTab
                    val isModal = state.isModalTab
                    val isChip = state.isChipTab
                    val isAdditive = state.isAdditiveTab
                    val isPerc = state.isPercTab
                    val isCuica = state.isCuicaTab
                    val isClavesGuiro = state.isClavesGuiroTab
                    val drumHitBank = DrumHitBank.forTab(state.activeTab)
                    val isSfx2 = state.isSfx2Tab
                    val isMembrane = state.isMembraneTab
                    val isAfricanPerc = state.isAfricanPercTab
                    val isAsianPerc = state.isAsianPercTab
                    val isMallet = state.isMalletTab
                    val isVintageDrum = state.isVintageDrumTab

                    val collectorFilledCount = remember(isPads, state.currentCollectorBank) {
                        if (isPads) state.currentCollectorBank.count { !it.isEmptyCollectorSlot() } else 0
                    }
                    val primaryGridColor = if ((is808 || isModal) && !isPrism) accent else fg
                    val btn1Color = if (isPrism) prismColors.prismAt(0) else primaryGridColor
                    val btn2Color = if (isPrism) prismColors.prismAt(if (prismColors.size <= 3) 1 else 3) else primaryGridColor
                    val btn3Color = if (isPrism) prismColors.prismAt(if (prismColors.size <= 3) 2 else 5) else if (is808 || isModal) fg else accent
                    val activeGenreLabel = when {
                        isPads -> "B${state.activeCollectorBankIndex + 1} $collectorFilledCount/16"
                        is808 -> state.selected808Genre.shortLabel.uppercase()
                        isFm -> state.selectedFmGenre.shortLabel.uppercase()
                        isModal -> state.selectedModalGenre.shortLabel.uppercase()
                        isChip -> state.selectedChipGenre.shortLabel.uppercase()
                        isAdditive -> state.selectedAdditiveGenre.shortLabel.uppercase()
                        isPerc -> state.selectedPercGenre.shortLabel.uppercase()
                        isCuica -> CuicaBank.LABEL
                        isClavesGuiro -> ClavesGuiroBank.LABEL
                        drumHitBank != null -> "[${DrumHitBank.GENRE}]"
                        isSfx2 -> state.selectedSfx2Genre.shortLabel.uppercase()
                        isMembrane -> state.selectedMembraneGenre.shortLabel.uppercase()
                        isAfricanPerc -> state.selectedAfricanPercGenre.shortLabel.uppercase()
                        isAsianPerc -> state.selectedAsianPercGenre.shortLabel.uppercase()
                        isMallet -> state.selectedMalletGenre.shortLabel.uppercase()
                        isVintageDrum -> {
                            val effective = state.selectedVintageDrumGenre.takeIf { it != VintageDrumGenre.ANY }
                                ?: state.resolvedVintageDrumGenre
                            effective.shortLabel.uppercase()
                        }
                        else -> state.selectedDrumGenre.shortLabel.uppercase()
                    }
                    val rollSubtitle = when {
                        isPads -> "CLEAN B${state.activeCollectorBankIndex + 1}"
                        is808 -> "ROLL 808"
                        isFm -> "ROLL FM"
                        isModal -> "ROLL MDL"
                        isChip -> "ROLL CHP"
                        isAdditive -> "ROLL ADD"
                        isPerc -> "ROLL LAT"
                        isCuica -> "ROLL CUI"
                        isClavesGuiro -> "ROLL CLG"
                        drumHitBank != null -> "ROLL ${drumHitBank.tag}"
                        isSfx2 -> "ROLL SFX"
                        isMembrane -> "ROLL PRC"
                        isAfricanPerc -> "ROLL AFR"
                        isAsianPerc -> "ROLL ASI"
                        isMallet -> "ROLL MLT"
                        isVintageDrum -> {
                            val effective = state.selectedVintageDrumGenre.takeIf { it != VintageDrumGenre.ANY }
                                ?: state.resolvedVintageDrumGenre
                            if (effective.isModern) effective.styleLabel.uppercase() else "FACTORY KIT"
                        }
                        else -> "ROLL VA"
                    }
                    val rollTitle = when {
                        isPads -> if (clearArmed) "CONFIRM?" else "CLEAR"
                        isVintageDrum -> "RELOAD"
                        else -> "RANDOM"
                    }
                    val exportSub = buildString {
                        if (state.exportTarget != UsbExportTarget.LOCAL_SD_ZIP && state.exportUsb404Banks) append("USB")
                        if (state.exportWavFormats.isNotEmpty()) {
                            if (isNotEmpty()) append("+")
                            append(state.exportWavFormats.joinToString("/") { it.shortTag })
                            append(if (state.exportAsZip) " ZIP" else " DIR")
                        }
                        if (isNotEmpty()) append(if (state.exportStereo) " STR" else " MNO")
                    }.ifEmpty { "USB BANK" }

                    if (isLandscape) {
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(0.75f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AsciiPadMatrix(
                                    state = state,
                                    isLandscape = true,
                                    fg = primaryGridColor,
                                    bg = bg,
                                    dim = dim,
                                    prismColors = prismColors,
                                    viewModel = viewModel,
                                    enableDragDrop = !isPads,
                                    onPadDragMove = handlePadDragMove,
                                    onPadDragEnd = handlePadDragEnd,
                                    onPadDragCancel = handlePadDragCancel,
                                    modifier = Modifier.weight(1f).fillMaxWidth()
                                )
                                if (!isPads) {
                                    AsciiCollectorDropZone(
                                        state = state,
                                        activeDrag = activeDrag,
                                        hoveredTarget = hoveredDropTarget,
                                        fg = primaryGridColor,
                                        bg = bg,
                                        dim = dim,
                                        accent = accent,
                                        onSp404BoundsChanged = { sp404DropBounds = it },
                                        onTr6sBoundsChanged = { tr6sDropBounds = it },
                                        onTr8sBoundsChanged = { tr8sDropBounds = it },
                                        onOpenSp404Tab = { viewModel.setTab(EngineTab.COLLECTOR_TAB_ID) },
                                        onOpenTr6sTab = { viewModel.openTrXsTabWithMachine(MachineType.TR_6S) },
                                        onOpenTr8sTab = { viewModel.openTrXsTabWithMachine(MachineType.TR_8S) },
                                        onToggleTrLinkBoth = { viewModel.toggleTrDropLinkBoth() }
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(0.25f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (isPads) {
                                    AsciiPadsCollectorStrip(
                                        state = state,
                                        filledPads = collectorFilledCount,
                                        fg = primaryGridColor,
                                        bg = bg,
                                        accent = accent,
                                        dim = dim,
                                        isLandscape = true,
                                        onLaunchAudioImport = onLaunchAudioImport,
                                        onOpenBlend = { showBlendModal = true },
                                        onCyclePullBank = viewModel::cycleHardwareInspectBank,
                                        onLaunchSmpBankPull = onLaunchSmpBankPull,
                                        onSendToTr6s = {
                                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.sendSelectedCollectorPadToTrXs(MachineType.TR_6S)
                                        },
                                        onSendToTr8s = {
                                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.sendSelectedCollectorPadToTrXs(MachineType.TR_8S)
                                        }
                                    )
                                } else {
                                    AsciiScaleStrip(
                                        rootNote = state.rootNote,
                                        scale = state.selectedScale,
                                        fg = primaryGridColor,
                                        accent = accent,
                                        dim = dim,
                                        enabled = !state.isExporting,
                                        onCycleRoot = {
                                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.cycleRootNote()
                                        },
                                        onOpenScalePicker = { showScalePicker = true }
                                    )
                                }

                                AsciiActionButton(
                                    title = when {
                                        isPads -> "BANK"
                                        isCuica || isClavesGuiro -> "KIT"
                                        isChip -> "CHIP"
                                        isVintageDrum -> "MACHINE"
                                        else -> "GENRE"
                                    },
                                    subtitle = activeGenreLabel,
                                    fg = btn1Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    enabled = !state.isExporting && !isCuica && !isClavesGuiro && drumHitBank == null
                                ) {
                                    if (isPads) {
                                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.cycleCollectorBank()
                                    } else {
                                        showGenrePicker = true
                                    }
                                }

                                AsciiActionButton(
                                    title = rollTitle,
                                    subtitle = if (isPads && clearArmed) "TAP AGAIN TO WIPE" else rollSubtitle,
                                    fg = if (isPads && clearArmed) accent else btn2Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    enabled = !state.isExporting && (!isPads || collectorFilledCount > 0)
                                ) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (isPads) {
                                        if (!state.isExporting) {
                                            if (clearArmed) {
                                                clearArmed = false
                                                viewModel.clearCollectorBank()
                                            } else {
                                                clearArmed = true
                                            }
                                        }
                                    } else {
                                        viewModel.rollActiveKit()
                                    }
                                }

                                AsciiActionButton(
                                    title = "EXPORT",
                                    subtitle = exportSub,
                                    fg = btn3Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    enabled = !state.isExporting && (!isPads || collectorFilledCount > 0)
                                ) {
                                    viewModel.refreshUsbStatus()
                                    showBankPicker = true
                                }
                            }
                        }
                    } else {
                        Column(modifier = Modifier.weight(1f)) {
                            AsciiPadMatrix(
                                state = state,
                                fg = primaryGridColor,
                                bg = bg,
                                dim = dim,
                                prismColors = prismColors,
                                viewModel = viewModel,
                                enableDragDrop = !isPads,
                                onPadDragMove = handlePadDragMove,
                                onPadDragEnd = handlePadDragEnd,
                                onPadDragCancel = handlePadDragCancel,
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )

                            if (!isPads) {
                                Spacer(modifier = Modifier.height(4.dp))
                                AsciiCollectorDropZone(
                                    state = state,
                                    activeDrag = activeDrag,
                                    hoveredTarget = hoveredDropTarget,
                                    fg = primaryGridColor,
                                    bg = bg,
                                    dim = dim,
                                    accent = accent,
                                    onSp404BoundsChanged = { sp404DropBounds = it },
                                    onTr6sBoundsChanged = { tr6sDropBounds = it },
                                    onTr8sBoundsChanged = { tr8sDropBounds = it },
                                    onOpenSp404Tab = { viewModel.setTab(EngineTab.COLLECTOR_TAB_ID) },
                                    onOpenTr6sTab = { viewModel.openTrXsTabWithMachine(MachineType.TR_6S) },
                                    onOpenTr8sTab = { viewModel.openTrXsTabWithMachine(MachineType.TR_8S) },
                                    onToggleTrLinkBoth = { viewModel.toggleTrDropLinkBoth() }
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            if (isPads) {
                                AsciiPadsCollectorStrip(
                                    state = state,
                                    filledPads = collectorFilledCount,
                                    fg = primaryGridColor,
                                    bg = bg,
                                    accent = accent,
                                    dim = dim,
                                    isLandscape = false,
                                    onLaunchAudioImport = onLaunchAudioImport,
                                    onOpenBlend = { showBlendModal = true },
                                    onCyclePullBank = viewModel::cycleHardwareInspectBank,
                                    onLaunchSmpBankPull = onLaunchSmpBankPull,
                                    onSendToTr6s = {
                                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.sendSelectedCollectorPadToTrXs(MachineType.TR_6S)
                                    },
                                    onSendToTr8s = {
                                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.sendSelectedCollectorPadToTrXs(MachineType.TR_8S)
                                    }
                                )
                            } else {
                                AsciiScaleStrip(
                                    rootNote = state.rootNote,
                                    scale = state.selectedScale,
                                    fg = primaryGridColor,
                                    accent = accent,
                                    dim = dim,
                                    enabled = !state.isExporting,
                                    onCycleRoot = {
                                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.cycleRootNote()
                                    },
                                    onOpenScalePicker = { showScalePicker = true }
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AsciiActionButton(
                                    title = when {
                                        isPads -> "BANK"
                                        isCuica || isClavesGuiro -> "KIT"
                                        isChip -> "CHIP"
                                        isVintageDrum -> "MACHINE"
                                        else -> "GENRE"
                                    },
                                    subtitle = activeGenreLabel,
                                    fg = btn1Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f),
                                    enabled = !state.isExporting && !isCuica && !isClavesGuiro && drumHitBank == null
                                ) {
                                    if (isPads) {
                                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.cycleCollectorBank()
                                    } else {
                                        showGenrePicker = true
                                    }
                                }

                                AsciiActionButton(
                                    title = rollTitle,
                                    subtitle = if (isPads && clearArmed) "TAP AGAIN TO WIPE" else rollSubtitle,
                                    fg = if (isPads && clearArmed) accent else btn2Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f),
                                    enabled = !state.isExporting && (!isPads || collectorFilledCount > 0)
                                ) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (isPads) {
                                        if (!state.isExporting) {
                                            if (clearArmed) {
                                                clearArmed = false
                                                viewModel.clearCollectorBank()
                                            } else {
                                                clearArmed = true
                                            }
                                        }
                                    } else {
                                        viewModel.rollActiveKit()
                                    }
                                }

                                AsciiActionButton(
                                    title = "EXPORT",
                                    subtitle = exportSub,
                                    fg = btn3Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f),
                                    enabled = !state.isExporting && (!isPads || collectorFilledCount > 0)
                                ) {
                                    viewModel.refreshUsbStatus()
                                    showBankPicker = true
                                }
                            }
                        }
                    }
                } else {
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


        if (showScalePicker) {
            AsciiScalePickerModal(
                state = state, fg = fg, bg = bg, dim = dim, accent = accent,
                headerBorderBrush = headerBorderBrush, viewModel = viewModel,
                onDismiss = { showScalePicker = false }
            )
        }
        if (showGenrePicker && state.activeTab != 20 && !state.isCuicaTab && !state.isClavesGuiroTab &&
            DrumHitBank.forTab(state.activeTab) == null) {
            AsciiGenrePickerModal(
                state = state, fg = fg, bg = bg, dim = dim, accent = accent,
                prismColors = prismColors, headerBorderBrush = headerBorderBrush, viewModel = viewModel,
                onDismiss = { showGenrePicker = false }
            )
        }
        if (showBankPicker) {
            AsciiExportBankModal(
                state = state, fg = fg, bg = bg, dim = dim, accent = accent,
                prismColors = prismColors, headerBorderBrush = headerBorderBrush, viewModel = viewModel,
                onRequestUsbPermission = onRequestUsbPermission,
                onOpenBatchModal = { showBatchModal = true },
                onDismiss = { showBankPicker = false }
            )
        }
        if (showVaultModal) {
            AsciiVaultModal(
                state = state, fg = fg, bg = bg, dim = dim, accent = accent,
                headerBorderBrush = headerBorderBrush, viewModel = viewModel,
                onLaunchActiveKitPack = onLaunchActiveKitPack,
                onLaunchVaultBackup = onLaunchVaultBackup,
                onLaunchVaultRestore = onLaunchVaultRestore,
                onDismiss = { showVaultModal = false }
            )
        }
        if (showBatchModal) {
            AsciiBatchQueueModal(
                state = state, fg = fg, bg = bg, dim = dim, accent = accent,
                prismColors = prismColors, headerBorderBrush = headerBorderBrush, viewModel = viewModel,
                onRequestBatchUsbPermission = onRequestBatchUsbPermission,
                onLaunchBatchZipExport = onLaunchBatchZipExport,
                onLaunchBatchUnzippedExport = onLaunchBatchUnzippedExport,
                onDismiss = { showBatchModal = false }
            )
        }
        if (showBlendModal) {
            AsciiPadBlenderModal(
                state = state, fg = fg, bg = bg, dim = dim, accent = accent,
                headerBorderBrush = headerBorderBrush, viewModel = viewModel,
                onDismiss = { showBlendModal = false }
            )
        }
        if (state.showSampleChopModal && state.importedSampleAudio != null) {
            AsciiSampleChopModal(
                state = state, fg = fg, bg = bg, dim = dim, accent = accent,
                headerBorderBrush = headerBorderBrush, viewModel = viewModel
            )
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

