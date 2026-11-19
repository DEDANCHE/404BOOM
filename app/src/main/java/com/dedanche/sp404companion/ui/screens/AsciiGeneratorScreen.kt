package com.dedanche.sp404companion.ui.screens

import android.hardware.usb.UsbDevice
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.PadBlendConfig
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.storage.PresetVaultFilter
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.Sp404FxBus
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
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

private data class PadDragState(
    val padIndex: Int,
    val pointerId: Long,
    val label: String,
    val rootPos: Offset
)

@Composable
fun AsciiGeneratorScreen(
    viewModel: RandomPadGeneratorViewModel,
    onRequestUsbPermission: (UsbDevice, Char) -> Unit,
    onRequestBatchUsbPermission: (UsbDevice) -> Unit = {},
    onLaunchLocalZipExport: (Char) -> Unit,
    onLaunchLocalUnzippedExport: (Char) -> Unit = {},
    onScheduleFollowUpFileExport: (Char) -> Unit = {},
    onLaunchBatchZipExport: () -> Unit = {},
    onLaunchBatchUnzippedExport: () -> Unit = {},
    onScheduleFollowUpBatchFileExport: () -> Unit = {},
    onLaunchMidiExport: () -> Unit = {},
    onLaunchVaultBackup: () -> Unit = {},
    onLaunchVaultRestore: () -> Unit = {},
    onLaunchAudioImport: () -> Unit = {},
    onLaunchSmpBankPull: () -> Unit = {},
    onRequestHardwareScanUsbPermission: (UsbDevice, Char) -> Unit = { _, _ -> }
) {
    val state by viewModel.state.collectAsState()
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

    var containerPosInRoot by remember { mutableStateOf(Offset.Zero) }
    var dropZoneBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var activeDrag by remember { mutableStateOf<PadDragState?>(null) }
    val density = LocalDensity.current
    val dropInflatePx = remember(density) { with(density) { 12.dp.toPx() } }
    val latestHapticsEnabled by rememberUpdatedState(state.hapticsEnabled)
    val handlePadDragMove: (Int, Long, String, Offset) -> Unit = remember {
        { padIdx, pointerId, label, rootPos ->
            val cur = activeDrag
            if (cur == null || (cur.padIndex == padIdx && cur.pointerId == pointerId)) {
                activeDrag = PadDragState(padIdx, pointerId, label, rootPos)
            }
        }
    }
    val handlePadDragEnd: (Int, Long, Offset) -> Unit = remember(viewModel, dropInflatePx) {
        { padIdx, pointerId, rootPos ->
            val cur = activeDrag
            if (cur != null && cur.padIndex == padIdx && cur.pointerId == pointerId) {
                val hit = dropZoneBoundsInRoot?.inflate(dropInflatePx)?.contains(rootPos) == true
                activeDrag = null
                if (hit) {
                    if (latestHapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.dropPadToCollector(padIdx)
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
    val isDropZoneHovered = remember(activeDrag, dropZoneBoundsInRoot, dropInflatePx) {
        activeDrag?.let { drag -> dropZoneBoundsInRoot?.inflate(dropInflatePx)?.contains(drag.rootPos) } == true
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
            .onGloballyPositioned { containerPosInRoot = it.positionInRoot() }
    ) {
        val isLandscape = maxWidth > maxHeight
        val screenWidth = maxWidth
        LaunchedEffect(
            state.activeTab,
            isLandscape,
            showGenrePicker,
            showScalePicker,
            showBankPicker,
            showVaultModal,
            showBatchModal
        ) {
            activeDrag = null
        }

        Column(modifier = Modifier.fillMaxSize()) {
            ScreenSection {
                // === TOP TAB HEADER: 2-ROW CATEGORY SWITCHER + PINNED [OPT] ===
                val categories = remember(isPrism, fg, accent, prismColors) {
                    val drumCategoryTabs = listOf(
                        Triple(0, "[VA]", fg),
                        Triple(1, "[808]", accent),
                        Triple(12, "[PRC]", if (isPrism) prismColors[2] else fg),
                        Triple(11, "[HYB]", if (isPrism) prismColors[1] else accent),
                        Triple(7, "[LAT]", if (isPrism) prismColors[1] else accent),
                        Triple(17, "[AFR]", if (isPrism) prismColors[1] else accent),
                        Triple(18, "[ASI]", if (isPrism) prismColors[2] else fg)
                    )
                    val synthCategoryTabs = listOf(
                        Triple(2, "[FM]", if (isPrism) prismColors[2] else fg),
                        Triple(3, "[MDL]", if (isPrism) prismColors[3] else accent),
                        Triple(5, "[ADD]", if (isPrism) prismColors[5] else accent),
                        Triple(4, "[CHP]", if (isPrism) prismColors[4] else fg),
                        Triple(10, "[BNT]", if (isPrism) prismColors[5] else accent),
                        Triple(9, "[SFX]", if (isPrism) prismColors[4] else fg)
                    )
                    val melodicCategoryTabs = listOf(
                        Triple(6, "[CRD]", if (isPrism) prismColors[0] else fg),
                        Triple(16, "[STB]", if (isPrism) prismColors[0] else fg),
                        Triple(15, "[PLK]", if (isPrism) prismColors[5] else accent),
                        Triple(13, "[BRS]", if (isPrism) prismColors[3] else accent)
                    )
                    listOf(
                        Triple(0, "[ENG1]", drumCategoryTabs),
                        Triple(1, "[ENG2]", synthCategoryTabs),
                        Triple(2, "[MELODIC]", melodicCategoryTabs)
                    )
                }
                val drumCategoryTabs = categories[0].third
                var selectedCategory by remember { mutableStateOf(0) }
                LaunchedEffect(state.activeTab) {
                    val owner = categories.firstOrNull { (_, _, tabs) -> tabs.any { it.first == state.activeTab } }
                    if (owner != null) selectedCategory = owner.first
                }
                val visibleEngineTabs = categories.firstOrNull { it.first == selectedCategory }?.third ?: drumCategoryTabs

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
                                val isCatSelected = state.activeTab != 19 && !state.isPadsTab && selectedCategory == catIdx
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
                                selected = state.isPadsTab,
                                fg = if (isPrism) prismColors[4 % prismColors.size] else accent,
                                bg = bg
                            ) {
                                viewModel.setTab(20)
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, if (isLandscape) Alignment.Start else Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                            if (state.currentCollectorBank.any { !it.isEmptyCollectorSlot() }) {
                                AsciiTabButton(
                                    label = "[CLR B${state.activeCollectorBankIndex + 1}]",
                                    selected = false,
                                    fg = dim,
                                    bg = bg
                                ) {
                                    viewModel.clearCollectorBank()
                                }
                            }
                            AsciiTabButton(
                                label = "[+IMP WAV]",
                                selected = false,
                                fg = accent,
                                bg = bg
                            ) {
                                onLaunchAudioImport()
                            }
                            AsciiTabButton(
                                label = "[BLEND]",
                                selected = showBlendModal,
                                fg = fg,
                                bg = bg
                            ) {
                                showBlendModal = true
                            }
                            AsciiTabButton(
                                label = "[SD PULL]",
                                selected = false,
                                fg = accent,
                                bg = bg
                            ) {
                                onLaunchSmpBankPull()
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

                // === ASCII OLED STATUS BAR + KIT HISTORY [PREV] / [NEXT] ===
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(BorderStroke(1.dp, statusBorderBrush))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "> ${state.statusMessage}",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    AsciiOledPeakMeter(
                        peakLevelFlow = viewModel.previewPeakLevel,
                        fg = fg,
                        accent = accent
                    )

                    if ((state.activeTab in 0..18 || state.isPadsTab) && !state.isExporting) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(start = 4.dp)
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
                                color = if (state.batchQueue.isNotEmpty()) bg else accent,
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
                                    color = bg,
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
                                    color = bg,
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

            ScreenSection {
                if (state.activeTab in 0..18 || state.isPadsTab) {
                    val audioPerformance by viewModel.previewPerformance.collectAsState()
                    audioPerformance.error?.let { message ->
                        Text(message, color = accent, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    AsciiPadTweakBar(
                        state = state,
                        isLandscape = isLandscape,
                        fg = fg,
                        bg = bg,
                        dim = dim,
                        accent = accent,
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
                        onCycleChordTimbre = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadChordTimbre()
                        },
                        onCycleChordQuality = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadChordQuality()
                        },
                        onCycleChordInversion = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadChordInversion()
                        },
                        onCycleChordEcho = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadChordEcho()
                        },
                        onCycleChordStrum = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadChordStrum()
                        },
                        onToggleChordSpread = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleSelectedPadChordSpread()
                        },
                        onCycleChordOctave = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadChordOctave()
                        }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    AsciiGenerativeProgressBar(
                        state = state,
                        fg = fg,
                        bg = bg,
                        dim = dim,
                        accent = accent
                    )
                }

                Spacer(modifier = Modifier.height(5.dp))


            }

            ScreenSection {
                // === TAB CONTENT ===
                if (state.activeTab in 0..18 || state.isPadsTab) {
                    val isPads = state.isPadsTab
                    val is808 = state.is808Tab
                    val isFm = state.isFmTab
                    val isModal = state.isModalTab
                    val isChip = state.isChipTab
                    val isAdditive = state.isAdditiveTab
                    val isChord = state.isChordTab
                    val isPerc = state.isPercTab
                    val isSfx = state.isSfxTab
                    val isBent = state.isBentTab
                    val isHybrid = state.isHybridTab
                    val isMembrane = state.isMembraneTab
                    val isBrass = state.isBrassTab
                    val isPluck = state.isPluckTab
                    val isClubStab = state.isClubStabTab
                    val isAfricanPerc = state.isAfricanPercTab
                    val isAsianPerc = state.isAsianPercTab

                    val collectorFilledCount = state.currentCollectorBank.count { !it.isEmptyCollectorSlot() }
                    val primaryGridColor = if ((is808 || isModal) && !isPrism) accent else fg
                    val btn1Color = if (isPrism) prismColors[0] else primaryGridColor
                    val btn2Color = if (isPrism) prismColors[3] else primaryGridColor
                    val btn3Color = if (isPrism) prismColors[5] else if (is808 || isModal) fg else accent
                    val activeGenreLabel = when {
                        isPads -> "B${state.activeCollectorBankIndex + 1} $collectorFilledCount/16"
                        is808 -> state.selected808Genre.shortLabel.uppercase()
                        isFm -> state.selectedFmGenre.shortLabel.uppercase()
                        isModal -> state.selectedModalGenre.shortLabel.uppercase()
                        isChip -> state.selectedChipGenre.shortLabel.uppercase()
                        isAdditive -> state.selectedAdditiveGenre.shortLabel.uppercase()
                        isChord -> state.selectedChordGenre.shortLabel.uppercase()
                        isPerc -> state.selectedPercGenre.shortLabel.uppercase()
                        isSfx -> state.selectedSfxGenre.shortLabel.uppercase()
                        isBent -> state.selectedBentGenre.shortLabel.uppercase()
                        isHybrid -> state.selectedHybridGenre.shortLabel.uppercase()
                        isMembrane -> state.selectedMembraneGenre.shortLabel.uppercase()
                        isBrass -> state.selectedBrassGenre.shortLabel.uppercase()
                        isPluck -> state.selectedPluckGenre.shortLabel.uppercase()
                        isClubStab -> state.selectedClubStabGenre.shortLabel.uppercase()
                        isAfricanPerc -> state.selectedAfricanPercGenre.shortLabel.uppercase()
                        isAsianPerc -> state.selectedAsianPercGenre.shortLabel.uppercase()
                        else -> state.selectedDrumGenre.shortLabel.uppercase()
                    }
                    val rollSubtitle = when {
                        isPads -> "CLEAN B${state.activeCollectorBankIndex + 1}"
                        is808 -> "ROLL 808"
                        isFm -> "ROLL FM"
                        isModal -> "ROLL MDL"
                        isChip -> "ROLL CHP"
                        isAdditive -> "ROLL ADD"
                        isChord -> "ROLL CRD"
                        isPerc -> "ROLL LAT"
                        isSfx -> "ROLL SFX"
                        isBent -> "ROLL BNT"
                        isHybrid -> "ROLL HYB"
                        isMembrane -> "ROLL PRC"
                        isBrass -> "ROLL BRS"
                        isPluck -> "ROLL PLK"
                        isClubStab -> "ROLL STB"
                        isAfricanPerc -> "ROLL AFR"
                        isAsianPerc -> "ROLL ASI"
                        else -> "ROLL VA"
                    }
                    val exportSub = buildString {
                        if (state.exportUsb404Banks) append("USB")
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
                                        isHovered = isDropZoneHovered,
                                        fg = primaryGridColor,
                                        bg = bg,
                                        dim = dim,
                                        accent = accent,
                                        onBoundsChanged = { dropZoneBoundsInRoot = it },
                                        onOpenPadsTab = { viewModel.setTab(20) }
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
                                        accent = accent,
                                        dim = dim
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
                                    title = if (isPads) "BANK" else "GENRE",
                                    subtitle = activeGenreLabel,
                                    fg = btn1Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    enabled = !state.isExporting
                                ) {
                                    if (isPads) {
                                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.cycleCollectorBank()
                                    } else {
                                        showGenrePicker = true
                                    }
                                }

                                AsciiActionButton(
                                    title = if (isPads) "CLEAR" else "RANDOM",
                                    subtitle = rollSubtitle,
                                    fg = btn2Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    enabled = !state.isExporting && (!isPads || collectorFilledCount > 0)
                                ) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (isPads) {
                                        viewModel.clearCollectorBank()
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
                                    isHovered = isDropZoneHovered,
                                    fg = primaryGridColor,
                                    bg = bg,
                                    dim = dim,
                                    accent = accent,
                                    onBoundsChanged = { dropZoneBoundsInRoot = it },
                                    onOpenPadsTab = { viewModel.setTab(20) }
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            if (isPads) {
                                AsciiPadsCollectorStrip(
                                    state = state,
                                    filledPads = collectorFilledCount,
                                    fg = primaryGridColor,
                                    accent = accent,
                                    dim = dim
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
                                    title = if (isPads) "BANK" else "GENRE",
                                    subtitle = activeGenreLabel,
                                    fg = btn1Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f),
                                    enabled = !state.isExporting
                                ) {
                                    if (isPads) {
                                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.cycleCollectorBank()
                                    } else {
                                        showGenrePicker = true
                                    }
                                }

                                AsciiActionButton(
                                    title = if (isPads) "CLEAR" else "RANDOM",
                                    subtitle = rollSubtitle,
                                    fg = btn2Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f),
                                    enabled = !state.isExporting && (!isPads || collectorFilledCount > 0)
                                ) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (isPads) {
                                        viewModel.clearCollectorBank()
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

        ScreenSection {
            // === SCALE PICKER MODAL ===
            if (showScalePicker) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg.copy(alpha = 0.96f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .border(BorderStroke(2.dp, headerBorderBrush))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "+-- SELECT MUSICAL SCALE --+",
                                color = accent,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "[X]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.clickable { showScalePicker = false }
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        MusicalScale.entries.forEach { scale ->
                            val selected = scale == state.selectedScale
                            Text(
                                text = "${if (selected) "(*)" else "( )"} ${scale.label.uppercase()}",
                                color = if (selected) bg else fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (selected) fg else bg)
                                    .border(1.dp, dim)
                                    .clickable {
                                        viewModel.selectScale(scale)
                                        showScalePicker = false
                                    }
                                    .padding(10.dp)
                            )
                        }
                    }
                }
            }


        }

        ScreenSection {
            // === GENRE PICKER MODAL (VA / 808 / FM / MODAL / CHIP / HYBRID) ===
            if (showGenrePicker) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg.copy(alpha = 0.96f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .border(BorderStroke(2.dp, headerBorderBrush))
                        .padding(10.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when (state.activeTab) {
                                    1 -> "+-- SELECT 808 BASS GENRE --+"
                                    2 -> "+-- SELECT FM DRUM GENRE --+"
                                    3 -> "+-- SELECT MODAL STYLE --+"
                                    4 -> "+-- SELECT CHIPTUNE STYLE --+"
                                    5 -> "+-- SELECT ADDITIVE STYLE --+"
                                    6 -> "+-- SELECT CHORD CHOP STYLE --+"
                                    7 -> "+-- SELECT LATIN PERC STYLE --+"
                                    9 -> "+-- SELECT DUB SIREN / SFX --+"
                                    10 -> "+-- SELECT CIRCUIT-BENT MODE --+"
                                    11 -> "+-- SELECT HYBRID FUSION --+"
                                    12 -> "+-- SELECT PRC MEMBRANE --+"
                                    13 -> "+-- SELECT BRASS / HORN --+"
                                    15 -> "+-- SELECT SUPER-PLUCK --+"
                                    16 -> "+-- SELECT CLUB STAB --+"
                                    17 -> "+-- SELECT AFRICAN PERC --+"
                                    18 -> "+-- SELECT ASIAN PERC --+"
                                    else -> "+-- SELECT VA DRUM GENRE --+"
                                },
                                color = accent,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "[X]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.clickable { showGenrePicker = false }
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            when (state.activeTab) {
                                1 -> items(viewModel.available808Genres) { genre ->
                                    val selected = genre == state.selected808Genre
                                    val itemColor = if (isPrism) fg else accent
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.select808Genre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                2 -> items(viewModel.availableFmGenres) { genre ->
                                    val selected = genre == state.selectedFmGenre
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else fg,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) fg else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectFmGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                3 -> items(viewModel.availableModalGenres) { genre ->
                                    val selected = genre == state.selectedModalGenre
                                    val itemColor = if (isPrism) fg else accent
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectModalGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                4 -> items(viewModel.availableChipGenres) { genre ->
                                    val selected = genre == state.selectedChipGenre
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else fg,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) fg else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectChipGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                5 -> items(viewModel.availableAdditiveGenres) { genre ->
                                    val selected = genre == state.selectedAdditiveGenre
                                    val itemColor = if (isPrism) fg else accent
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectAdditiveGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                6 -> items(viewModel.availableChordGenres) { genre ->
                                    val selected = genre == state.selectedChordGenre
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else fg,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) fg else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectChordGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                7 -> items(viewModel.availablePercGenres) { genre ->
                                    val selected = genre == state.selectedPercGenre
                                    val itemColor = if (isPrism) prismColors[1] else accent
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectPercGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                9 -> items(viewModel.availableSfxGenres) { genre ->
                                    val selected = genre == state.selectedSfxGenre
                                    val itemColor = if (isPrism) prismColors[4] else fg
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectSfxGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                10 -> items(viewModel.availableBentGenres) { genre ->
                                    val selected = genre == state.selectedBentGenre
                                    val itemColor = if (isPrism) prismColors[5] else accent
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectBentGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                11 -> items(viewModel.availableHybridGenres) { genre ->
                                    val selected = genre == state.selectedHybridGenre
                                    val itemColor = if (isPrism) fg else accent
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectHybridGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                12 -> items(viewModel.availableMembraneGenres) { genre ->
                                    val selected = genre == state.selectedMembraneGenre
                                    val itemColor = if (isPrism) prismColors[2] else fg
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectMembraneGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                13 -> items(viewModel.availableBrassGenres) { genre ->
                                    val selected = genre == state.selectedBrassGenre
                                    val itemColor = if (isPrism) prismColors[3] else accent
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectBrassGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                15 -> items(viewModel.availablePluckGenres) { genre ->
                                    val selected = genre == state.selectedPluckGenre
                                    val itemColor = if (isPrism) prismColors[5] else accent
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectPluckGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                16 -> items(viewModel.availableClubStabGenres) { genre ->
                                    val selected = genre == state.selectedClubStabGenre
                                    val itemColor = if (isPrism) prismColors[0] else fg
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectClubStabGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                17 -> items(viewModel.availableAfricanPercGenres) { genre ->
                                    val selected = genre == state.selectedAfricanPercGenre
                                    val itemColor = if (isPrism) prismColors[1] else accent
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectAfricanPercGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                18 -> items(viewModel.availableAsianPercGenres) { genre ->
                                    val selected = genre == state.selectedAsianPercGenre
                                    val itemColor = if (isPrism) prismColors[2] else fg
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectAsianPercGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                                else -> items(viewModel.availableDrumGenres) { genre ->
                                    val selected = genre == state.selectedDrumGenre
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else fg,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) fg else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectDrumGenre(genre); showGenrePicker = false }.padding(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }


        }

        ScreenSection {
            // === EXPORT OPTIONS & BANK PICKER MODAL (USB 404 BANKS / 16B / 24B / 32F / ZIP) ===
            if (showBankPicker) {
                val hasWavSelection = state.exportWavFormats.isNotEmpty()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg.copy(alpha = 0.97f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .border(BorderStroke(2.dp, headerBorderBrush))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = when (state.activeTab) {
                                1 -> "+-- EXPORT 16 808s TO BANK --+"
                                2 -> "+-- EXPORT 16 FM PADS TO BANK --+"
                                3 -> "+-- EXPORT 16 MODAL PADS TO BANK --+"
                                4 -> "+-- EXPORT 16 CHIP PADS TO BANK --+"
                                5 -> "+-- EXPORT 16 ADDITIVE PADS TO BANK --+"
                                6 -> "+-- EXPORT 16 CHORD PADS TO BANK --+"
                                7 -> "+-- EXPORT 16 LAT PADS TO BANK --+"
                                9 -> "+-- EXPORT 16 SFX PADS TO BANK --+"
                                10 -> "+-- EXPORT 16 BNT PADS TO BANK --+"
                                11 -> "+-- EXPORT 16 HYBRID PADS TO BANK --+"
                                12 -> "+-- EXPORT 16 PRC PADS TO BANK --+"
                                13 -> "+-- EXPORT 16 BRASS PADS TO BANK --+"
                                15 -> "+-- EXPORT 16 PLUCK PADS TO BANK --+"
                                16 -> "+-- EXPORT 16 CLUB STAB PADS TO BANK --+"
                                17 -> "+-- EXPORT 16 AFR PADS TO BANK --+"
                                18 -> "+-- EXPORT 16 ASI PADS TO BANK --+"
                                20 -> "+-- EXPORT [PADS] BANK ${state.activeCollectorBankIndex + 1} --+"
                                else -> "+-- EXPORT 16 VA PADS TO BANK --+"
                            },
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )

                        // Multi-select Checkboxes: USB 404 Banks + 16-bit / 24-bit / 32-bit float + ZIP or Not
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, dim)
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AsciiExportCheckboxRow(
                                checked = state.exportUsb404Banks,
                                label = "USB 404 BANKS (PRJ %02d)".format(Locale.ROOT, state.targetProject),
                                tag = if (state.usbConnected) "[404 OK]" else "[USB]",
                                fg = fg,
                                bg = bg,
                                accent = accent,
                                dim = dim
                            ) {
                                if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleExportUsb404Banks()
                            }

                            WavBitFormat.entries.forEach { fmt ->
                                val isChecked = fmt in state.exportWavFormats
                                AsciiExportCheckboxRow(
                                    checked = isChecked,
                                    label = fmt.label,
                                    tag = "[WAV]",
                                    fg = fg,
                                    bg = bg,
                                    accent = accent,
                                    dim = dim
                                ) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.toggleExportWavFormat(fmt)
                                }
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            AsciiExportCheckboxRow(
                                checked = state.exportAsZip,
                                label = if (state.exportAsZip) "ZIP ARCHIVE (.ZIP)" else "NO ZIP (RAW WAV FOLDER)",
                                tag = if (state.exportAsZip) "[ZIP]" else "[DIR]",
                                fg = accent,
                                bg = bg,
                                accent = accent,
                                dim = dim,
                                enabled = hasWavSelection
                            ) {
                                if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleExportAsZip()
                            }

                            AsciiExportCheckboxRow(
                                checked = state.exportStereo,
                                label = if (state.exportStereo) "STEREO (ALL ENGINES)" else "MONO (48KHZ)",
                                tag = if (state.exportStereo) "[STR]" else "[MNO]",
                                fg = accent,
                                bg = bg,
                                accent = accent,
                                dim = dim
                            ) {
                                if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleExportStereo()
                            }
                        }

                        Text(
                            text = "SELECT TARGET BANK (A..J):",
                            color = dim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )

                        val triggerBankExport: (Char) -> Unit = { bank ->
                            showBankPicker = false
                            val doUsb = state.exportUsb404Banks
                            val doWav = state.exportWavFormats.isNotEmpty()
                            val useZip = state.exportAsZip

                            if (doUsb) {
                                viewModel.exportActiveKitToSp404Bank(
                                    bankChar = bank,
                                    onNeedUsbPermission = { device ->
                                        if (doWav) {
                                            onScheduleFollowUpFileExport(bank)
                                        }
                                        onRequestUsbPermission(device, bank)
                                    },
                                    deferCollectorCleanup = doWav,
                                    onCompleted = {
                                        if (doWav) {
                                            if (useZip) {
                                                onLaunchLocalZipExport(bank)
                                            } else {
                                                onLaunchLocalUnzippedExport(bank)
                                            }
                                        }
                                    }
                                )
                            } else if (doWav) {
                                if (useZip) {
                                    onLaunchLocalZipExport(bank)
                                } else {
                                    onLaunchLocalUnzippedExport(bank)
                                }
                            }
                        }

                        val banks = listOf('A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'J')
                        banks.chunked(5).forEachIndexed { rIdx, rowBanks ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowBanks.forEachIndexed { cIdx, bank ->
                                    val bIdx = rIdx * 5 + cIdx
                                    val bankColor = if (isPrism) prismColors[bIdx % prismColors.size] else fg
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .border(1.dp, bankColor)
                                            .clickable {
                                                triggerBankExport(bank)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "[$bank]",
                                            color = bankColor,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "QUEUE FOR MULTI-BANK BATCH:",
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        banks.chunked(5).forEach { rowBanks ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowBanks.forEach { bank ->
                                    val queued = state.batchQueue.containsKey(bank)
                                    Text(
                                        text = if (queued) "[*$bank]" else "[+$bank]",
                                        color = if (queued) bg else accent,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .background(if (queued) accent else bg)
                                            .border(1.dp, accent)
                                            .clickable {
                                                if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.queueActiveKitToBank(bank)
                                            }
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        val canExportNow = state.exportUsb404Banks || state.exportWavFormats.isNotEmpty()
                        Text(
                            text = "[ EXPORT NOW ]",
                            color = if (canExportNow) bg else dim,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(if (canExportNow) accent else bg)
                                .then(if (canExportNow) Modifier else Modifier.border(1.dp, dim))
                                .clickable(enabled = canExportNow) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val targetBank = if (state.activeTab == 20) {
                                        ('A' + state.activeCollectorBankIndex.coerceIn(0, 9))
                                    } else {
                                        'A'
                                    }
                                    triggerBankExport(targetBank)
                                }
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (state.batchQueue.isNotEmpty()) {
                                Text(
                                    text = "[ OPEN QUEUE (${state.batchQueue.size}) ]",
                                    color = bg,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .background(accent)
                                        .clickable {
                                            showBankPicker = false
                                            showBatchModal = true
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                            Text(
                                text = "[ CANCEL ]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .border(1.dp, dim)
                                    .clickable { showBankPicker = false }
                                    .padding(horizontal = 16.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }


        }

        ScreenSection {
            // === CUSTOM USER KIT VAULT & SHARE CODE MODAL ===
            if (showVaultModal) {
                val clipboard = LocalClipboardManager.current
                var kitNameInput by remember { mutableStateOf("") }
                var kitTagsInput by remember { mutableStateOf("") }
                var shareCodeInput by remember { mutableStateOf("") }
                val filteredKits = remember(state.savedKits, state.vaultSearchQuery, state.vaultFavoritesOnly) {
                    PresetVaultFilter.filterKits(state.savedKits, state.vaultSearchQuery, state.vaultFavoritesOnly)
                }
                val currentShareCode = remember(
                    state.activeTab, state.drumSeedHex, state.sub808SeedHex, state.fmSeedHex,
                    state.modalSeedHex, state.chipSeedHex, state.additiveSeedHex,
                    state.chordSeedHex, state.percSeedHex,
                    state.sfxSeedHex, state.bentSeedHex,
                    state.hybridSeedHex, state.resolvedDrumGenre, state.resolved808Genre,
                    state.resolvedFmGenre, state.resolvedModalGenre, state.resolvedChipGenre, state.resolvedAdditiveGenre,
                    state.resolvedChordGenre, state.resolvedPercGenre,
                    state.resolvedSfxGenre, state.resolvedBentGenre,
                    state.resolvedMembraneGenre, state.resolvedBrassGenre,
                    state.resolvedPluckGenre, state.resolvedClubStabGenre,
                    state.resolvedAfricanPercGenre, state.resolvedAsianPercGenre,
                    state.membraneSeedHex, state.brassSeedHex,
                    state.pluckSeedHex, state.clubStabSeedHex,
                    state.africanPercSeedHex, state.asianPercSeedHex,
                    state.hybridSeedHex, state.resolvedHybridGenre, state.activeBpm,
                    state.rootNote, state.selectedScale, state.activePads.map { it.isLocked }
                ) { viewModel.buildActiveKitShareCode() }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg.copy(alpha = 0.97f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .border(BorderStroke(2.dp, headerBorderBrush))
                        .padding(10.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "+-- USER KIT VAULT & SHARE --+",
                                color = accent,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "[X]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.clickable { showVaultModal = false }
                            )
                        }

                        // Save current 16-pad kit into persistent local vault
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, dim)
                                    .padding(horizontal = 8.dp, vertical = 7.dp)
                            ) {
                                if (kitNameInput.isEmpty()) {
                                    Text("KIT NAME...", color = dim, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                                }
                                BasicTextField(
                                    value = kitNameInput,
                                    onValueChange = { kitNameInput = it.take(26) },
                                    singleLine = true,
                                    textStyle = TextStyle(color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                                    cursorBrush = SolidColor(accent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(0.75f)
                                    .border(1.dp, dim)
                                    .padding(horizontal = 8.dp, vertical = 7.dp)
                            ) {
                                if (kitTagsInput.isEmpty()) {
                                    Text("#TAGS...", color = dim, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                                }
                                BasicTextField(
                                    value = kitTagsInput,
                                    onValueChange = { kitTagsInput = it.take(36) },
                                    singleLine = true,
                                    textStyle = TextStyle(color = accent, fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                                    cursorBrush = SolidColor(accent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Text(
                                text = "[ SAVE ]",
                                color = bg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(fg)
                                    .clickable {
                                        viewModel.saveActiveKitToVault(kitNameInput, kitTagsInput)
                                        kitNameInput = ""
                                        kitTagsInput = ""
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }

                        // Compact Patch Share String (Copy / Paste & Import)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, dim)
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = currentShareCode,
                                color = accent,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "[COPY]",
                                color = bg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .background(accent)
                                    .clickable {
                                        clipboard.setText(AnnotatedString(currentShareCode))
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, dim)
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                if (shareCodeInput.isEmpty()) {
                                    Text("PASTE SP404K1|... CODE", color = dim, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                }
                                BasicTextField(
                                    value = shareCodeInput,
                                    onValueChange = { shareCodeInput = it },
                                    singleLine = true,
                                    textStyle = TextStyle(color = fg, fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                    cursorBrush = SolidColor(accent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Text(
                                text = "[PASTE]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                modifier = Modifier
                                    .border(1.dp, fg)
                                    .clickable {
                                        clipboard.getText()?.text?.let { shareCodeInput = it }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                            Text(
                                text = "[LOAD]",
                                color = bg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(accent)
                                    .clickable {
                                        if (viewModel.importKitShareCode(shareCodeInput)) {
                                            showVaultModal = false
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }

                        // Search & Favorites Filter Bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, dim)
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                if (state.vaultSearchQuery.isEmpty()) {
                                    Text("SEARCH NAME / ENGINE / #TAG...", color = dim, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                }
                                BasicTextField(
                                    value = state.vaultSearchQuery,
                                    onValueChange = { q -> viewModel.setVaultFilter(query = q) },
                                    singleLine = true,
                                    textStyle = TextStyle(color = fg, fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                    cursorBrush = SolidColor(accent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (state.vaultSearchQuery.isNotEmpty()) {
                                Text(
                                    text = "[CLR]",
                                    color = dim,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    modifier = Modifier
                                        .border(1.dp, dim)
                                        .clickable { viewModel.setVaultFilter(query = "") }
                                        .padding(horizontal = 5.dp, vertical = 5.dp)
                                )
                            }
                            Text(
                                text = if (state.vaultFavoritesOnly) "[* FAVS]" else "[  FAVS]",
                                color = if (state.vaultFavoritesOnly) bg else accent,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(if (state.vaultFavoritesOnly) accent else bg)
                                    .border(1.dp, accent)
                                    .clickable { viewModel.setVaultFilter(favoritesOnly = !state.vaultFavoritesOnly) }
                                    .padding(horizontal = 6.dp, vertical = 5.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SAVED KITS (${filteredKits.size}/${state.savedKits.size}):",
                                color = dim,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (state.canPrevActive) {
                                    Text(
                                        text = "[MORPH PREV]",
                                        color = accent,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .border(1.dp, accent)
                                            .clickable {
                                                viewModel.morphWithPrevHistory()
                                                showVaultModal = false
                                            }
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = "[BAK ZIP]",
                                    color = fg,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    modifier = Modifier
                                        .border(1.dp, dim)
                                        .clickable { onLaunchVaultBackup() }
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                                Text(
                                    text = "[RST ZIP]",
                                    color = fg,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    modifier = Modifier
                                        .border(1.dp, dim)
                                        .clickable { onLaunchVaultRestore() }
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (filteredKits.isEmpty()) {
                                item {
                                    Text(
                                        text = if (state.savedKits.isEmpty()) "(NO SAVED KITS YET — TAP [SAVE] ABOVE)" else "(NO MATCHING KITS)",
                                        color = dim,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            } else {
                                items(filteredKits, key = { it.id }) { kit ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, if (kit.isFavorite) accent else dim)
                                            .padding(6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    viewModel.loadKitFromVault(kit)
                                                    showVaultModal = false
                                                }
                                        ) {
                                            Text(
                                                text = "${if (kit.isFavorite) "*" else " "}[${kit.engineTag}] ${kit.name.uppercase()}",
                                                color = fg,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${kit.genreShort.uppercase()} | ${Sub808Synth.noteName(kit.rootNote)} | ${kit.suggestedBpm} BPM",
                                                color = accent,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp
                                            )
                                            if (kit.tags.isNotEmpty()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    kit.tags.forEach { tag ->
                                                        Text(
                                                            text = "#$tag",
                                                            color = dim,
                                                            fontFamily = FontFamily.Monospace,
                                                            fontSize = 9.sp,
                                                            modifier = Modifier.clickable {
                                                                viewModel.setVaultFilter(query = tag)
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = if (kit.isFavorite) "[*]" else "[.]",
                                                color = if (kit.isFavorite) bg else accent,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .background(if (kit.isFavorite) accent else bg)
                                                    .border(1.dp, accent)
                                                    .clickable { viewModel.toggleVaultFavorite(kit.id) }
                                                    .padding(horizontal = 5.dp, vertical = 4.dp)
                                            )
                                            if (kit.shareCode.isNotEmpty()) {
                                                Text(
                                                    text = "[CODE]",
                                                    color = accent,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 10.sp,
                                                    modifier = Modifier
                                                        .border(1.dp, accent)
                                                        .clickable {
                                                            clipboard.setText(AnnotatedString(kit.shareCode))
                                                        }
                                                        .padding(horizontal = 5.dp, vertical = 4.dp)
                                                )
                                            }
                                            Text(
                                                text = "[MRPH]",
                                                color = accent,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .border(1.dp, accent)
                                                    .clickable {
                                                        viewModel.morphWithVaultKit(kit)
                                                        showVaultModal = false
                                                    }
                                                    .padding(horizontal = 5.dp, vertical = 4.dp)
                                            )
                                            Text(
                                                text = "[LOAD]",
                                                color = bg,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .background(fg)
                                                    .clickable {
                                                        viewModel.loadKitFromVault(kit)
                                                        showVaultModal = false
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                            )
                                            Text(
                                                text = "[DEL]",
                                                color = accent,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                modifier = Modifier
                                                    .border(1.dp, dim)
                                                    .clickable { viewModel.deleteKitFromVault(kit.id) }
                                                    .padding(horizontal = 5.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }


        }

        ScreenSection {
            // === MULTI-BANK BATCH QUEUE MODAL ===
            if (showBatchModal) {
                val allBanks = listOf('A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'J')
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg.copy(alpha = 0.97f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .border(BorderStroke(2.dp, headerBorderBrush))
                        .padding(10.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "+-- MULTI-BANK BATCH QUEUE (PRJ %02d) --+".format(Locale.ROOT, state.targetProject),
                                color = accent,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "[X]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.clickable { showBatchModal = false }
                            )
                        }

                        Text(
                            text = "ASSIGN ACTIVE KIT TO TARGET BANKS:",
                            color = dim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )

                        var selectedTemplate by remember { mutableStateOf(MixtapeTemplate.TRAP_DRILL) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "[${selectedTemplate.label}]",
                                color = accent,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, accent)
                                    .clickable {
                                        val list = MixtapeTemplate.entries
                                        selectedTemplate = list[(list.indexOf(selectedTemplate) + 1) % list.size]
                                    }
                                    .padding(horizontal = 6.dp, vertical = 5.dp)
                            )
                            Text(
                                text = "[+4B MIXTAPE]",
                                color = bg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(accent)
                                    .clickable(enabled = !state.isGenerating && !state.isExporting) {
                                        viewModel.autoBuildMixtapeBatch(selectedTemplate)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 5.dp)
                            )
                            Text(
                                text = "[+*FAVS]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .border(1.dp, fg)
                                    .clickable(enabled = !state.isGenerating && !state.isExporting) {
                                        viewModel.packFavoriteVaultKitsToBatch()
                                    }
                                    .padding(horizontal = 6.dp, vertical = 5.dp)
                            )
                        }

                        allBanks.chunked(5).forEach { rowBanks ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowBanks.forEach { bank ->
                                    val queued = state.batchQueue.containsKey(bank)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .background(if (queued) accent else bg)
                                            .border(1.dp, if (queued) accent else fg)
                                            .clickable {
                                                if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.queueActiveKitToBank(bank)
                                            }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (queued) "[*$bank]" else "[+$bank]",
                                            color = if (queued) bg else fg,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (state.batchQueue.isEmpty()) {
                                item {
                                    Text(
                                        text = "(QUEUE EMPTY — TAP [+A]..[+J] TO STAGE ACTIVE KIT)",
                                        color = dim,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            } else {
                                items(state.batchQueue.values.toList(), key = { it.bankChar }) { entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, dim)
                                            .padding(6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "BANK ${entry.bankChar} : [${entry.engineTag}] ${entry.genreLabel.uppercase()} #${entry.seedHex} (${entry.suggestedBpm} BPM)",
                                            color = fg,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "[REM]",
                                            color = accent,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            modifier = Modifier
                                                .padding(start = 6.dp)
                                                .border(1.dp, dim)
                                                .clickable { viewModel.removeBankFromQueue(entry.bankChar) }
                                                .padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "[ CLEAR ]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .border(1.dp, dim)
                                    .clickable { viewModel.clearBatchQueue() }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                            Text(
                                text = if (state.exportAsZip) "[ BATCH ZIP ]" else "[ BATCH DIR ]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, fg)
                                    .clickable(enabled = state.batchQueue.isNotEmpty() && !state.isExporting && state.exportWavFormats.isNotEmpty()) {
                                        showBatchModal = false
                                        if (state.exportAsZip) {
                                            onLaunchBatchZipExport()
                                        } else {
                                            onLaunchBatchUnzippedExport()
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Text(
                                text = "[ FLASH USB (${state.batchQueue.size}) ]",
                                color = bg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (state.batchQueue.isNotEmpty()) accent else dim)
                                    .clickable(enabled = state.batchQueue.isNotEmpty() && !state.isExporting) {
                                        showBatchModal = false
                                        viewModel.exportBatchQueueToSp404(
                                            onNeedUsbPermission = { device ->
                                                onRequestBatchUsbPermission(device)
                                            }
                                        )
                                    }
                                    .padding(vertical = 8.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }

            // === PAD BLENDER MODAL (TRANSIENT + BODY CROSSOVER IN [PADS]) ===
            if (showBlendModal) {
                val pads = state.currentCollectorBank
                val firstFilled = pads.indexOfFirst { !it.isEmptyCollectorSlot() }.coerceAtLeast(0)
                val secondFilled = pads.indexOfFirst { it.index != firstFilled && !it.isEmptyCollectorSlot() }
                    .let { if (it >= 0) it else firstFilled }
                val firstEmpty = pads.indexOfFirst { it.isEmptyCollectorSlot() }.let { if (it >= 0) it else state.selectedPadIndex.coerceIn(0, 15) }
                var slotA by remember { mutableIntStateOf(firstFilled) }
                var slotB by remember { mutableIntStateOf(secondFilled) }
                var targetSlot by remember { mutableIntStateOf(firstEmpty) }
                var crossoverHz by remember { mutableFloatStateOf(240f) }
                var gainA by remember { mutableFloatStateOf(1.0f) }
                var gainB by remember { mutableFloatStateOf(1.0f) }
                var invertB by remember { mutableStateOf(false) }
                var blendColor by remember { mutableStateOf(MasterColorMode.CLEAN) }
                var blendName by remember { mutableStateOf("") }

                val padA = pads.getOrNull(slotA)?.kitPad
                val padB = pads.getOrNull(slotB)?.kitPad
                val canBlend = padA != null && padB != null && padA.pcm.isNotEmpty() && padB.pcm.isNotEmpty()
                val blendConfig = PadBlendConfig(
                    transientGain = gainA,
                    bodyGain = gainB,
                    crossoverHz = crossoverHz,
                    phaseInvertBody = invertB,
                    colorMode = blendColor
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg.copy(alpha = 0.97f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .border(BorderStroke(2.dp, headerBorderBrush))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "+-- [PADS] TRANSIENT + BODY BLENDER --+",
                                color = accent,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "[X]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.clickable { showBlendModal = false }
                            )
                        }

                        OptionRow(
                            label = "A (TRANSIENT/TOP)",
                            value = "[P%02d: %s]".format(Locale.ROOT, slotA + 1, padA?.name?.uppercase() ?: "EMPTY"),
                            fg = fg,
                            valueColor = accent,
                            dim = dim
                        ) {
                            slotA = (slotA + 1) % 16
                        }
                        OptionRow(
                            label = "B (BODY/SUB)",
                            value = "[P%02d: %s]".format(Locale.ROOT, slotB + 1, padB?.name?.uppercase() ?: "EMPTY"),
                            fg = fg,
                            valueColor = accent,
                            dim = dim
                        ) {
                            slotB = (slotB + 1) % 16
                        }
                        OptionRow(
                            label = "TARGET OUTPUT PAD",
                            value = "[P%02d]".format(Locale.ROOT, targetSlot + 1),
                            fg = fg,
                            valueColor = fg,
                            dim = dim
                        ) {
                            targetSlot = (targetSlot + 1) % 16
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
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, fg)
                                    .clickable(enabled = canBlend) {
                                        if (padA != null && padB != null) {
                                            viewModel.previewBlendedPad(padA, padB, blendConfig)
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Text(
                                text = "[ COMMIT -> P%02d ]".format(Locale.ROOT, targetSlot + 1),
                                color = bg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (canBlend) accent else dim)
                                    .clickable(enabled = canBlend) {
                                        if (padA != null && padB != null) {
                                            viewModel.commitBlendedPad(padA, padB, targetSlot, blendConfig, blendName)
                                            showBlendModal = false
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }

            // === SAMPLE IMPORT + RESAMPLE & AUTO-CHOP MODAL ===
            val importedAudio = state.importedSampleAudio
            if (state.showSampleChopModal && importedAudio != null) {
                var chopMode by remember { mutableStateOf(ChopMode.TRANSIENT_AUTO) }
                var sensitivity by remember { mutableFloatStateOf(0.50f) }
                var pitchSemis by remember { mutableFloatStateOf(0f) }
                var chopColor by remember { mutableStateOf(state.masterColorMode) }
                var chokeGroup by remember { mutableIntStateOf(1) }
                var applyEstBpm by remember { mutableStateOf(state.importedEstimatedBpm != null) }

                val waveAscii = remember(importedAudio) {
                    val chars = " .:-=+*#%"
                    val pts = importedAudio.peaks
                    val step = maxOf(1, pts.size / 34)
                    buildString {
                        var i = 0
                        while (i < pts.size && length < 34) {
                            val idx = (pts[i] * (chars.length - 1)).roundToInt().coerceIn(0, chars.lastIndex)
                            append(chars[idx])
                            i += step
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg.copy(alpha = 0.97f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .border(BorderStroke(2.dp, headerBorderBrush))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "+-- SAMPLE IMPORT & CHOPPER --+",
                                color = accent,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "[X]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.clickable { viewModel.dismissSampleChopModal() }
                            )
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
                            fg = fg,
                            valueColor = accent,
                            dim = dim
                        ) {
                            val list = ChopMode.entries
                            chopMode = list[(list.indexOf(chopMode) + 1) % list.size]
                        }
                        if (chopMode == ChopMode.TRANSIENT_AUTO) {
                            OptionRow(
                                label = "TRANSIENT SENS",
                                value = "[${(sensitivity * 100).roundToInt()}%]",
                                fg = fg,
                                valueColor = fg,
                                dim = dim
                            ) {
                                val opts = listOf(0.25f, 0.45f, 0.65f, 0.85f)
                                sensitivity = opts[(opts.indexOf(sensitivity) + 1) % opts.size]
                            }
                        }
                        OptionRow(
                            label = "RESAMPLE PITCH",
                            value = "[${if (pitchSemis >= 0f) "+" else ""}${pitchSemis.roundToInt()} ST]",
                            fg = fg,
                            valueColor = accent,
                            dim = dim
                        ) {
                            val opts = listOf(-12f, -7f, -5f, -2f, 0f, 2f, 5f, 7f, 12f)
                            pitchSemis = opts[(opts.indexOf(pitchSemis) + 1) % opts.size]
                        }
                        OptionRow(
                            label = "COLOR FX",
                            value = "[${chopColor.label}]",
                            fg = fg,
                            valueColor = fg,
                            dim = dim
                        ) {
                            val list = MasterColorMode.entries
                            chopColor = list[(list.indexOf(chopColor) + 1) % list.size]
                        }
                        OptionRow(
                            label = "CHOKE MUTE GRP",
                            value = if (chokeGroup > 0) "[MG $chokeGroup]" else "[OFF]",
                            fg = fg,
                            valueColor = fg,
                            dim = dim
                        ) {
                            chokeGroup = if (chokeGroup >= 2) 0 else chokeGroup + 1
                        }
                        val estBpm = state.importedEstimatedBpm
                        if (estBpm != null) {
                            OptionRow(
                                label = "APPLY EST TEMPO",
                                value = if (applyEstBpm) "[YES (~${estBpm.roundToInt()})]" else "[NO]",
                                fg = fg,
                                valueColor = accent,
                                dim = dim
                            ) {
                                applyEstBpm = !applyEstBpm
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "[ CANCEL ]",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .border(1.dp, dim)
                                    .clickable { viewModel.dismissSampleChopModal() }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                            Text(
                                text = "[ CHOP -> COLLECTOR ]",
                                color = bg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .weight(1f)
                                    .background(accent)
                                    .clickable {
                                        viewModel.commitChoppedSampleToCollector(
                                            mode = chopMode,
                                            sensitivity = sensitivity,
                                            pitchSemitones = pitchSemis,
                                            colorMode = chopColor,
                                            chokeGroup = chokeGroup,
                                            applyEstimatedBpm = applyEstBpm
                                        )
                                    }
                                    .padding(vertical = 8.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }

        }

        activeDrag?.let { drag ->
            val dragOffsetX = with(density) { 105.dp.toPx() }
            val dragOffsetY = with(density) { 56.dp.toPx() }
            val relX = (drag.rootPos.x - containerPosInRoot.x - dragOffsetX).roundToInt().coerceAtLeast(0)
            val relY = (drag.rootPos.y - containerPosInRoot.y - dragOffsetY).roundToInt().coerceAtLeast(0)
            Box(
                modifier = Modifier
                    .offset { IntOffset(relX, relY) }
                    .background(if (isDropZoneHovered) accent else bg)
                    .border(BorderStroke(1.5.dp, if (isDropZoneHovered) fg else accent))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isDropZoneHovered) {
                        "[+ ADD ${drag.label.take(12)}]"
                    } else {
                        "[DRAG ${drag.label.take(12)} -> DROP ZONE]"
                    },
                    color = if (isDropZoneHovered) bg else accent,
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

@Composable
private fun AsciiPadTweakBar(
    state: GeneratorUiState,
    isLandscape: Boolean,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    onTweak: (pitchDeltaSemis: Float, decayMult: Float, toneMult: Float, driveDelta: Float, punchDelta: Float, resDelta: Float) -> Unit,
    onRerollPad: () -> Unit,
    onMutatePad: () -> Unit,
    onToggleMuteGroup: () -> Unit,
    onCycleAddMode: () -> Unit = {},
    onCycleAddFormant: () -> Unit = {},
    onCycleAddOddEven: () -> Unit = {},
    onCycleChordTimbre: () -> Unit = {},
    onCycleChordQuality: () -> Unit = {},
    onCycleChordInversion: () -> Unit = {},
    onCycleChordEcho: () -> Unit = {},
    onCycleChordStrum: () -> Unit = {},
    onToggleChordSpread: () -> Unit = {},
    onCycleChordOctave: () -> Unit = {}
) {
    val idx = state.selectedPadIndex.coerceIn(0, 15)
    val slot = state.activePads.getOrNull(idx)
    val kitPad = slot?.kitPad
    val hasPad = kitPad != null && !slot.isEmptyCollectorSlot()
    val padName = if (hasPad) kitPad?.name?.uppercase() ?: "---" else "EMPTY"
    val telemetry = if (hasPad) kitPad?.telemetrySummary() ?: "---" else "EMPTY SLOT"
    val tweakVals = if (hasPad) {
        kitPad?.tweakDisplayValues() ?: TweakDisplayValues("---", "---", "---", "---", "---", "---")
    } else {
        TweakDisplayValues("---", "---", "---", "---", "---", "---")
    }
    val isChoke = hasPad && (kitPad?.muteGroup ?: 0) > 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent)
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "[TWK] PAD %02d: %s".format(Locale.ROOT, idx + 1, padName),
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = telemetry,
                    color = if (hasPad) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isChoke) "[MG${kitPad?.muteGroup}]" else "[FREE]",
                    color = if (!hasPad) dim.copy(alpha = 0.45f) else if (isChoke) bg else fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .border(1.dp, if (!hasPad) dim.copy(alpha = 0.45f) else if (isChoke) accent else dim)
                        .background(if (isChoke) accent else Color.Transparent)
                        .clickable(enabled = hasPad, onClick = onToggleMuteGroup)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                Text(
                    text = "[MUTATE]",
                    color = if (hasPad) fg else dim.copy(alpha = 0.45f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .border(1.dp, if (hasPad) dim else dim.copy(alpha = 0.45f))
                        .clickable(enabled = hasPad, onClick = onMutatePad)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                if (!state.isPadsTab) {
                    val rerollRed = if (bg.luminance() > 0.5f) Color(0xFFD32F2F) else Color(0xFFFF5252)
                    Text(
                        text = "[REROLL]",
                        color = rerollRed,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .border(1.dp, rerollRed)
                            .clickable(onClick = onRerollPad)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
        }
        val addPatch = kitPad?.additivePatch
        val crdPatch = kitPad?.chordPatch
        if (addPatch != null || crdPatch != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (addPatch != null) {
                    Text(
                        text = "[SPEC: ${addPatch.spectralMode.label.uppercase()}]",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .border(1.dp, accent)
                            .clickable(onClick = onCycleAddMode)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "[FRM: ${(addPatch.formantDepth * 100f).roundToInt()}%]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .border(1.dp, dim)
                            .clickable(onClick = onCycleAddFormant)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    val oddTag = when {
                        addPatch.oddEvenBalance < -0.3f -> "ODD"
                        addPatch.oddEvenBalance > 0.3f -> "EVEN"
                        else -> "BAL"
                    }
                    Text(
                        text = "[HARM: $oddTag]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .border(1.dp, dim)
                            .clickable(onClick = onCycleAddOddEven)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                if (crdPatch != null) {
                    Text(
                        text = "[TIMB: ${crdPatch.timbre.shortLabel.uppercase()}]",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .border(1.dp, accent)
                            .clickable(onClick = onCycleChordTimbre)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "[QUAL: ${crdPatch.quality.shortLabel.uppercase()}]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .border(1.dp, dim)
                            .clickable(onClick = onCycleChordQuality)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    val invLabel = if (crdPatch.inversion >= 0) "+${crdPatch.inversion}" else "${crdPatch.inversion}"
                    Text(
                        text = "[INV: $invLabel]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .border(1.dp, dim)
                            .clickable(onClick = onCycleChordInversion)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "[${if (crdPatch.spreadVoicing) "SPRD" else "CLSE"}]",
                        color = if (crdPatch.spreadVoicing) accent else fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .border(1.dp, if (crdPatch.spreadVoicing) accent else dim)
                            .clickable(onClick = onToggleChordSpread)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "[OCT: ${com.dedanche.sp404companion.core.audio.Sub808Synth.noteName(crdPatch.rootMidi).last()}]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .border(1.dp, dim)
                            .clickable(onClick = onCycleChordOctave)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "[ECH: ${(crdPatch.tapeEchoMix * 100f).roundToInt()}%]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .border(1.dp, dim)
                            .clickable(onClick = onCycleChordEcho)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    val strmTag = if (crdPatch.articulation == com.dedanche.sp404companion.core.audio.VoiceArticulation.BACKWARD) "REV" else "${crdPatch.strumMs.roundToInt()}ms"
                    Text(
                        text = "[STRM: $strmTag]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .border(1.dp, dim)
                            .clickable(onClick = onCycleChordStrum)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
        }
        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TweakStepGroup("PIT", tweakVals.pit, fg, dim, accent, Modifier.weight(1f), enabled = hasPad, onMinus = { onTweak(-1f, 1f, 1f, 0f, 0f, 0f) }, onPlus = { onTweak(1f, 1f, 1f, 0f, 0f, 0f) })
                TweakStepGroup("DEC", tweakVals.dec, fg, dim, accent, Modifier.weight(1f), enabled = hasPad, onMinus = { onTweak(0f, 0.80f, 1f, 0f, 0f, 0f) }, onPlus = { onTweak(0f, 1.25f, 1f, 0f, 0f, 0f) })
                TweakStepGroup("TON", tweakVals.ton, fg, dim, accent, Modifier.weight(1f), enabled = hasPad, onMinus = { onTweak(0f, 1f, 0.78f, 0f, 0f, 0f) }, onPlus = { onTweak(0f, 1f, 1.28f, 0f, 0f, 0f) })
                TweakStepGroup("DRV", tweakVals.drv, fg, dim, accent, Modifier.weight(1f), enabled = hasPad, onMinus = { onTweak(0f, 1f, 1f, -0.12f, 0f, 0f) }, onPlus = { onTweak(0f, 1f, 1f, 0.12f, 0f, 0f) })
                TweakStepGroup("PNC", tweakVals.pnc, fg, dim, accent, Modifier.weight(1f), enabled = hasPad, onMinus = { onTweak(0f, 1f, 1f, 0f, -0.15f, 0f) }, onPlus = { onTweak(0f, 1f, 1f, 0f, 0.15f, 0f) })
                TweakStepGroup("RES", tweakVals.res, fg, dim, accent, Modifier.weight(1f), enabled = hasPad, onMinus = { onTweak(0f, 1f, 1f, 0f, 0f, -0.35f) }, onPlus = { onTweak(0f, 1f, 1f, 0f, 0f, 0.35f) })
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TweakStepGroup("PIT", tweakVals.pit, fg, dim, accent, Modifier.weight(1f), enabled = hasPad, onMinus = { onTweak(-1f, 1f, 1f, 0f, 0f, 0f) }, onPlus = { onTweak(1f, 1f, 1f, 0f, 0f, 0f) })
                    TweakStepGroup("DEC", tweakVals.dec, fg, dim, accent, Modifier.weight(1f), enabled = hasPad, onMinus = { onTweak(0f, 0.80f, 1f, 0f, 0f, 0f) }, onPlus = { onTweak(0f, 1.25f, 1f, 0f, 0f, 0f) })
                    TweakStepGroup("TON", tweakVals.ton, fg, dim, accent, Modifier.weight(1f), enabled = hasPad, onMinus = { onTweak(0f, 1f, 0.78f, 0f, 0f, 0f) }, onPlus = { onTweak(0f, 1f, 1.28f, 0f, 0f, 0f) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TweakStepGroup("DRV", tweakVals.drv, fg, dim, accent, Modifier.weight(1f), enabled = hasPad, onMinus = { onTweak(0f, 1f, 1f, -0.12f, 0f, 0f) }, onPlus = { onTweak(0f, 1f, 1f, 0.12f, 0f, 0f) })
                    TweakStepGroup("PNC", tweakVals.pnc, fg, dim, accent, Modifier.weight(1f), enabled = hasPad, onMinus = { onTweak(0f, 1f, 1f, 0f, -0.15f, 0f) }, onPlus = { onTweak(0f, 1f, 1f, 0f, 0.15f, 0f) })
                    TweakStepGroup("RES", tweakVals.res, fg, dim, accent, Modifier.weight(1f), enabled = hasPad, onMinus = { onTweak(0f, 1f, 1f, 0f, 0f, -0.35f) }, onPlus = { onTweak(0f, 1f, 1f, 0f, 0f, 0.35f) })
                }
            }
        }
    }
}

@Composable
private fun TweakStepGroup(
    label: String,
    value: String,
    fg: Color,
    dim: Color,
    accent: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    val controlColor = if (enabled) fg else dim.copy(alpha = 0.4f)
    val valueColor = if (enabled) accent else dim.copy(alpha = 0.4f)
    Row(
        modifier = modifier
            .border(1.dp, if (enabled) dim else dim.copy(alpha = 0.4f))
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = dim,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "[-]",
                color = controlColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clickable(enabled = enabled, onClick = onMinus).padding(horizontal = 1.dp)
            )
            Text(
                value,
                color = valueColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                "[+]",
                color = controlColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clickable(enabled = enabled, onClick = onPlus).padding(horizontal = 1.dp)
            )
        }
    }
}

@Composable
private fun AsciiGenerativeProgressBar(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color
) {
    val pads = state.activePads
    val totalSlots = pads.size.coerceAtLeast(16)
    val populatedSlots = pads.count { !it.isEmptyCollectorSlot() }
    val renderedSlots = pads.count { !it.isEmptyCollectorSlot() && it.kitPad.pcm.isNotEmpty() }
    val targetFraction = when {
        state.isGenerating -> state.generationProgress.coerceIn(0.05f, 1f)
        state.isExporting -> 1f
        state.isPadsTab -> if (populatedSlots == 0) 0f else renderedSlots.toFloat() / populatedSlots.toFloat()
        else -> renderedSlots.toFloat() / totalSlots.toFloat()
    }
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 160),
        label = "generativeProgress"
    )
    val pct = (animatedFraction * 100f).roundToInt().coerceIn(0, 100)
    val statusLabel = when {
        state.isGenerating -> "[GEN] ${state.generationStage.ifBlank { "SYNTHESIZING..." }}"
        state.isExporting -> "[EXP] ${state.statusMessage}"
        state.isPadsTab -> "[GEN] PADS PCM %02d/%02d".format(Locale.ROOT, renderedSlots, populatedSlots)
        renderedSlots >= totalSlots -> "[GEN] READY | 16/16 PCM"
        renderedSlots > 0 -> "[GEN] PRIMED | PCM %02d/16".format(Locale.ROOT, renderedSlots)
        else -> "[GEN] STANDBY | METADATA 16/16"
    }
    val activeBorder = if (state.isGenerating || state.isExporting) accent else dim

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, activeBorder)
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = statusLabel,
                color = if (state.isGenerating || state.isExporting) accent else fg,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "%3d%%".format(Locale.ROOT, pct),
                color = if (state.isGenerating || state.isExporting || pct == 100) accent else dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val activeCells = (animatedFraction * 16f).roundToInt().coerceIn(0, 16)
            for (cell in 0 until 16) {
                val pad = pads.getOrNull(cell)
                val isRendered = pad != null && !pad.isEmptyCollectorSlot() && pad.kitPad.pcm.isNotEmpty()
                val filled = if (state.isGenerating || state.isExporting) {
                    cell < activeCells
                } else {
                    isRendered || cell < activeCells
                }
                val isSelected = cell == state.selectedPadIndex.coerceIn(0, 15)
                val cellColor = when {
                    filled && (state.isGenerating || state.isExporting || isSelected) -> accent
                    filled -> fg.copy(alpha = 0.85f)
                    isSelected -> accent.copy(alpha = 0.28f)
                    else -> dim.copy(alpha = 0.22f)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(cellColor)
                )
            }
        }
    }
}

@Composable
private fun AsciiScaleStrip(
    rootNote: Int,
    scale: MusicalScale,
    fg: Color,
    accent: Color,
    dim: Color,
    enabled: Boolean,
    onCycleRoot: () -> Unit,
    onOpenScalePicker: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .border(1.dp, if (enabled) dim else dim.copy(alpha = 0.4f))
                .clickable(enabled = enabled, onClick = onCycleRoot)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "KEY:${Sub808Synth.noteName(rootNote)}",
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .border(1.dp, if (enabled) dim else dim.copy(alpha = 0.4f))
                .clickable(enabled = enabled, onClick = onOpenScalePicker)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "SCALE: ${scale.shortAsciiLabel()}",
                color = fg,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AsciiCollectorDropZone(
    state: GeneratorUiState,
    activeDrag: PadDragState?,
    isHovered: Boolean,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    onBoundsChanged: (Rect?) -> Unit,
    onOpenPadsTab: () -> Unit
) {
    DisposableEffect(state.activeTab) {
        onDispose { onBoundsChanged(null) }
    }
    val target = state.nextCollectorTarget()
    val bankNum = target.bankIndex + 1
    val slotNum = target.slotIndex + 1
    val filled = target.filledInBank
    val bankCount = target.bankCount

    val borderColor = when {
        isHovered -> accent
        activeDrag != null -> fg
        else -> dim
    }
    val boxBg = when {
        isHovered -> accent.copy(alpha = 0.22f)
        activeDrag != null -> fg.copy(alpha = 0.08f)
        else -> bg
    }
    val labelText = when {
        isHovered && activeDrag != null ->
            ">> RELEASE TO ADD ${activeDrag.label.take(10)} -> [PADS] B$bankNum #%02d (%02d/16) <<".format(Locale.ROOT, slotNum, filled)
        activeDrag != null ->
            "[ DROP ${activeDrag.label.take(10)} HERE -> [PADS] B$bankNum #%02d (%02d/16) ]".format(Locale.ROOT, slotNum, filled)
        else ->
            "[+] DROP ZONE -> [PADS] B$bankNum #%02d (%02d/16)".format(Locale.ROOT, slotNum, filled)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInRoot()) }
            .background(boxBg)
            .border(if (isHovered) 2.dp else 1.dp, borderColor)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = labelText,
            color = if (isHovered || activeDrag != null) accent else fg,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "[PADS:${bankCount}B]",
            color = accent,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .border(1.dp, accent)
                .clickable(onClick = onOpenPadsTab)
                .padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun AsciiPadsCollectorStrip(
    state: GeneratorUiState,
    filledPads: Int,
    fg: Color,
    accent: Color,
    dim: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, dim)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "BANK:${state.activeCollectorBankIndex + 1}/${state.collectorBanks.size}",
            color = accent,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = "SLOTS:%02d/16".format(Locale.ROOT, filledPads),
            color = fg,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun AsciiPadMatrix(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    prismColors: List<Color>,
    viewModel: RandomPadGeneratorViewModel,
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
    enableDragDrop: Boolean = false,
    onPadDragMove: (padIndex: Int, pointerId: Long, label: String, rootPos: Offset) -> Unit = { _, _, _, _ -> },
    onPadDragEnd: (padIndex: Int, pointerId: Long, rootPos: Offset) -> Unit = { _, _, _ -> },
    onPadDragCancel: (padIndex: Int, pointerId: Long) -> Unit = { _, _ -> }
) {
    val haptics = LocalHapticFeedback.current
    val viewConfig = LocalViewConfiguration.current
    val isPrism = prismColors.isNotEmpty()
    val slots = state.activePads
    val rows = if (isLandscape) 2 else 4
    val cols = if (isLandscape) 8 else 4

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val squareGridSize = minOf(maxWidth, maxHeight)
        val compactPad = if (isLandscape) {
            (maxWidth / cols) < 76.dp || (maxHeight / rows) < 64.dp
        } else {
            squareGridSize < 260.dp
        }
        Column(
            modifier = if (isLandscape) Modifier.fillMaxSize() else Modifier.size(squareGridSize),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
        for (row in 0 until rows) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (col in 0 until cols) {
                    val idx = row * cols + col
                    val slot = slots.getOrNull(idx)
                    val isEmptySlot = slot == null || slot.isEmptyCollectorSlot()
                    val isLocked = !isEmptySlot && slot?.isLocked == true
                    val isTriggered = !isEmptySlot && idx in state.activePadIndices

                    val padPrimary = if (isPrism) prismColors[idx % prismColors.size] else fg
                    val padBorder = when {
                        isEmptySlot -> dim.copy(alpha = 0.45f)
                        isTriggered || isLocked -> padPrimary
                        isPrism -> padPrimary.copy(alpha = 0.72f)
                        else -> dim
                    }
                    val cellBg = when {
                        isTriggered -> padPrimary
                        isLocked -> padPrimary.copy(alpha = 0.18f)
                        else -> bg
                    }
                    val cellHeaderFg = when {
                        isEmptySlot -> dim
                        isTriggered -> bg
                        else -> padPrimary
                    }
                    val cellNameFg = when {
                        isEmptySlot -> dim.copy(alpha = 0.7f)
                        isTriggered -> bg
                        isPrism && !isLocked -> Color(state.asciiTheme.fgHex)
                        else -> padPrimary
                    }
                    val cellDim = if (isTriggered) {
                        bg.copy(alpha = 0.85f)
                    } else if (isPrism) {
                        padPrimary.copy(alpha = 0.72f)
                    } else {
                        dim
                    }

                    val currentHaptics by rememberUpdatedState(state.hapticsEnabled)
                    val dragEnabledState by rememberUpdatedState(enableDragDrop && !isEmptySlot)
                    val padLabelState by rememberUpdatedState(slot?.kitPad?.name?.uppercase() ?: "---")
                    val tabAtGesture = state.activeTab
                    val onDragMoveState by rememberUpdatedState(onPadDragMove)
                    val onDragEndState by rememberUpdatedState(onPadDragEnd)
                    val onDragCancelState by rememberUpdatedState(onPadDragCancel)
                    val onTouchDown by rememberUpdatedState {
                        if (!isEmptySlot && currentHaptics) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        viewModel.previewActivePad(idx)
                    }
                    val onTouchUp by rememberUpdatedState { viewModel.releasePreviewPad(idx, tabAtGesture) }
                    val onHoldLock by rememberUpdatedState {
                        if (!isEmptySlot) {
                            if (currentHaptics) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            viewModel.toggleActivePadLock(idx)
                        }
                    }
                    var padPosInRoot by remember { mutableStateOf(Offset.Zero) }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .onGloballyPositioned { coords -> padPosInRoot = coords.positionInRoot() }
                            .background(cellBg)
                            .border(if (isLocked || isTriggered) 2.dp else 1.dp, padBorder)
                            .pointerInput(idx, tabAtGesture, enableDragDrop) {
                                val dragSlopPx = viewConfig.touchSlop * 1.5f
                                val cancelHoldSlopPx = viewConfig.touchSlop * 0.6f
                                coroutineScope {
                                    awaitEachGesture {
                                        val holdTimers = mutableMapOf<PointerId, Job>()
                                        val activePointers = mutableSetOf<PointerId>()
                                        val releasedPointers = mutableSetOf<PointerId>()
                                        val downPositions = mutableMapOf<PointerId, Offset>()
                                        val draggingPointers = mutableSetOf<PointerId>()
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val isNormalRelease = event.type == PointerEventType.Release
                                                for (change in event.changes) {
                                                    val pid = change.id
                                                    if (change.pressed && !change.previousPressed) {
                                                        change.consume()
                                                        activePointers.add(pid)
                                                        releasedPointers.remove(pid)
                                                        downPositions[pid] = change.position
                                                        onTouchDown()
                                                        holdTimers[pid] = launch {
                                                            delay(400L)
                                                            if (holdTimers.containsKey(pid) && pid !in draggingPointers) {
                                                                onHoldLock()
                                                            }
                                                        }
                                                    } else if (change.pressed) {
                                                        val outOfBounds = change.position.x < 0f ||
                                                            change.position.x > size.width.toFloat() ||
                                                            change.position.y < 0f ||
                                                            change.position.y > size.height.toFloat()
                                                        val moveDist = downPositions[pid]?.let { (change.position - it).getDistance() } ?: 0f
                                                        if (moveDist > cancelHoldSlopPx || outOfBounds) {
                                                            holdTimers.remove(pid)?.cancel()
                                                        }
                                                        val shouldDrag = dragEnabledState && (pid in draggingPointers || moveDist > dragSlopPx)
                                                        if (shouldDrag) {
                                                            draggingPointers.add(pid)
                                                            change.consume()
                                                            if (outOfBounds && releasedPointers.add(pid)) {
                                                                onTouchUp()
                                                            }
                                                            onDragMoveState(idx, pid.value, padLabelState, padPosInRoot + change.position)
                                                        } else if (outOfBounds) {
                                                            if (releasedPointers.add(pid)) {
                                                                onTouchUp()
                                                            }
                                                        }
                                                    } else if (!change.pressed && change.previousPressed) {
                                                        change.consume()
                                                        holdTimers.remove(pid)?.cancel()
                                                        if (draggingPointers.remove(pid)) {
                                                            if (isNormalRelease) {
                                                                onDragEndState(idx, pid.value, padPosInRoot + change.position)
                                                            } else {
                                                                onDragCancelState(idx, pid.value)
                                                            }
                                                        }
                                                        downPositions.remove(pid)
                                                        if (releasedPointers.add(pid)) {
                                                            onTouchUp()
                                                        }
                                                    }
                                                }
                                                if (event.changes.none { it.pressed }) {
                                                    break
                                                }
                                            }
                                        } finally {
                                            holdTimers.values.forEach { it.cancel() }
                                            holdTimers.clear()
                                            draggingPointers.forEach { pid -> onDragCancelState(idx, pid.value) }
                                            draggingPointers.clear()
                                            activePointers.forEach { pid ->
                                                if (releasedPointers.add(pid)) {
                                                    onTouchUp()
                                                }
                                            }
                                            releasedPointers.clear()
                                            downPositions.clear()
                                        }
                                    }
                                }
                            }
                            .padding(if (compactPad) 3.dp else 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "%02d".format(Locale.ROOT, idx + 1),
                                    color = cellHeaderFg,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = if (compactPad) 9.sp else 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        isEmptySlot -> ""
                                        compactPad -> if (isLocked) "[L]" else "[ ]"
                                        else -> if (isLocked) "[LCK]" else "[   ]"
                                    },
                                    color = if (isLocked) cellHeaderFg else cellDim,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = if (compactPad) 8.sp else 10.sp
                                )
                            }
                            Text(
                                text = if (isEmptySlot) "[EMPTY]" else slot?.kitPad?.name?.uppercase() ?: "---",
                                color = cellNameFg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = if (compactPad) 9.sp else 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun AsciiOptionsTab(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    accent: Color,
    dim: Color,
    prismColors: List<Color>,
    viewModel: RandomPadGeneratorViewModel,
    onLaunchSmpBankPull: () -> Unit = {},
    onRequestHardwareScanUsbPermission: (UsbDevice, Char) -> Unit = { _, _ -> }
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OptionRow(
            label = "EXPORT MODE",
            value = "[${state.exportTarget.label}]",
            fg = fg,
            valueColor = accent,
            dim = dim
        ) {
            val modes = UsbExportTarget.entries
            val next = modes[(modes.indexOf(state.exportTarget) + 1) % modes.size]
            viewModel.updateOptions(exportTarget = next)
        }

        OptionRow(
            label = "TARGET PROJECT",
            value = "[PROJECT %02d]".format(Locale.ROOT, state.targetProject),
            fg = fg,
            valueColor = accent,
            dim = dim
        ) {
            val nextProj = if (state.targetProject >= 16) 1 else state.targetProject + 1
            viewModel.updateOptions(targetProject = nextProj)
        }

        OptionRow(
            label = "MASTER COLOR FX",
            value = "[${state.masterColorMode.label}]",
            fg = fg,
            valueColor = accent,
            dim = dim
        ) {
            val modes = MasterColorMode.entries
            val next = modes[(modes.indexOf(state.masterColorMode) + 1) % modes.size]
            viewModel.updateOptions(masterColorMode = next)
        }

        OptionRow(
            label = "BUS FX ROUTING",
            value = "[${state.busFxMode.label}]",
            fg = fg,
            valueColor = accent,
            dim = dim
        ) {
            val modes = BusFxRoutingMode.entries
            val next = modes[(modes.indexOf(state.busFxMode) + 1) % modes.size]
            viewModel.updateOptions(busFxMode = next)
        }

        OptionRow(
            label = "USB MIDI LIVE",
            value = "[${state.midiLiveTarget.label}]",
            fg = fg,
            valueColor = accent,
            dim = dim
        ) {
            val targets = UsbMidiLiveTarget.entries
            val next = targets[(targets.indexOf(state.midiLiveTarget) + 1) % targets.size]
            viewModel.updateOptions(midiLiveTarget = next)
        }

        OptionRow(
            label = "MIDI CLOCK SYNC (24PPQ)",
            value = if (state.midiClockSyncEnabled) "[ON (${state.activeBpm} BPM)]" else "[OFF]",
            fg = fg,
            valueColor = if (state.midiClockSyncEnabled) accent else dim,
            dim = dim
        ) {
            viewModel.toggleMidiClockSync()
        }

        // Hardware SP-404MKII Live Companion: Bus FX CCs, Bank Volume, Ch16 Chromatic & Bank Scan
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accent)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "+-- 404MKII HARDWARE LIVE MIDI & INSPECTOR --+",
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (state.hardwareBus1FxOn) "[BUS1:ON]" else "[BUS1:BYP]",
                    color = if (state.hardwareBus1FxOn) bg else fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .background(if (state.hardwareBus1FxOn) accent else bg)
                        .border(1.dp, accent)
                        .clickable { viewModel.toggleHardwareBusFx(Sp404FxBus.BUS_1) }
                        .padding(vertical = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Text(
                    text = if (state.hardwareBus2FxOn) "[BUS2:ON]" else "[BUS2:BYP]",
                    color = if (state.hardwareBus2FxOn) bg else fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .background(if (state.hardwareBus2FxOn) accent else bg)
                        .border(1.dp, accent)
                        .clickable { viewModel.toggleHardwareBusFx(Sp404FxBus.BUS_2) }
                        .padding(vertical = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Text(
                    text = "[VOL:${state.hardwareBankVolume}]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .border(1.dp, fg)
                        .clickable {
                            val bankIdx = state.midiLiveTarget.bankIndex ?: 0
                            val levels = listOf(40, 75, 100, 127)
                            val cur = levels.indexOfFirst { it >= state.hardwareBankVolume }
                            val next = levels[(cur + 1) % levels.size]
                            viewModel.setHardwareBankVolume(bankIdx, next)
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
                Text(
                    text = "[CH16:${Sub808Synth.noteName(state.rootNote)}]",
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .border(1.dp, dim)
                        .clickable { viewModel.triggerChromaticNote(state.rootNote) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
            var fxCtrlIdx by remember { mutableIntStateOf(1) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "[B1 CTRL$fxCtrlIdx]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .border(1.dp, dim)
                        .clickable { fxCtrlIdx = if (fxCtrlIdx >= 6) 1 else fxCtrlIdx + 1 }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                )
                listOf(0, 32, 64, 96, 127).forEach { v ->
                    Text(
                        text = "[$v]",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, dim)
                            .clickable { viewModel.sendHardwareBusFxParam(Sp404FxBus.BUS_1, fxCtrlIdx, v) }
                            .padding(vertical = 5.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            var inspectBank by remember { mutableStateOf(state.hardwareInspectBank) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "[BANK $inspectBank]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .border(1.dp, fg)
                        .clickable {
                            val next = if (inspectBank >= 'J') 'A' else (inspectBank + 1)
                            inspectBank = next
                            viewModel.selectHardwareInspectBank(next)
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
                Text(
                    text = "[SCAN 404 USB]",
                    color = bg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .background(accent)
                        .clickable(enabled = !state.isExporting) {
                            viewModel.scanHardwareBank(inspectBank) { device ->
                                onRequestHardwareScanUsbPermission(device, inspectBank)
                            }
                        }
                        .padding(vertical = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Text(
                    text = "[PULL .SMP DIR]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, accent)
                        .clickable(enabled = !state.isGenerating) {
                            onLaunchSmpBankPull()
                        }
                        .padding(vertical = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            if (state.hardwareInspectResults.isNotEmpty()) {
                val summary = state.hardwareInspectResults
                    .chunked(4)
                    .joinToString("\n") { row ->
                        row.joinToString(" | ") { meta ->
                            val idx1 = (meta.padId and 0x0F) + 1
                            val label = if (meta.isEmpty) "---" else meta.name.take(7)
                            "%02d:%s".format(Locale.ROOT, idx1, label)
                        }
                    }
                Text(
                    text = summary,
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                )
            }
        }

        OptionRow(
            label = "ROOT KEY (808/BASS)",
            value = "[${Sub808Synth.noteName(state.rootNote)}]",
            fg = fg,
            valueColor = fg,
            dim = dim
        ) {
            val nextNote = if (state.rootNote >= 47) 36 else state.rootNote + 1
            viewModel.updateOptions(rootNote = nextNote)
        }

        OptionRow(
            label = "MUSICAL SCALE",
            value = "[${state.selectedScale.shortAsciiLabel()}]",
            fg = fg,
            valueColor = fg,
            dim = dim
        ) {
            val scales = MusicalScale.entries
            val next = scales[(scales.indexOf(state.selectedScale) + 1) % scales.size]
            viewModel.updateOptions(selectedScale = next)
        }

        OptionRow(
            label = "MAX SAMPLE TAIL",
            value = "[${state.tailLimitMode.label}]",
            fg = fg,
            valueColor = fg,
            dim = dim
        ) {
            val modes = TailLimitMode.entries
            val next = modes[(modes.indexOf(state.tailLimitMode) + 1) % modes.size]
            viewModel.updateOptions(tailLimitMode = next)
        }

        OptionRow(
            label = "KIT DYNAMICS",
            value = "[${state.dynamicsMode.label}]",
            fg = fg,
            valueColor = fg,
            dim = dim
        ) {
            val modes = KitDynamicsMode.entries
            val next = modes[(modes.indexOf(state.dynamicsMode) + 1) % modes.size]
            viewModel.updateOptions(dynamicsMode = next)
        }

        OptionRow(
            label = "KEEP LOCKS ON GENRE",
            value = if (state.keepLocksOnGenreChange) "[YES]" else "[NO]",
            fg = fg,
            valueColor = fg,
            dim = dim
        ) {
            viewModel.updateOptions(keepLocks = !state.keepLocksOnGenreChange)
        }

        OptionRow(
            label = "AUTO-ROLL ON GENRE",
            value = if (state.autoRollOnGenreChange) "[ON]" else "[OFF]",
            fg = fg,
            valueColor = fg,
            dim = dim
        ) {
            viewModel.updateOptions(autoRoll = !state.autoRollOnGenreChange)
        }

        OptionRow(
            label = "SCREEN LAYOUT",
            value = "[${state.orientationMode.label}]",
            fg = fg,
            valueColor = fg,
            dim = dim
        ) {
            val modes = ScreenOrientationMode.entries
            val next = modes[(modes.indexOf(state.orientationMode) + 1) % modes.size]
            viewModel.updateOptions(orientationMode = next)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, if (prismColors.isNotEmpty()) accent else dim)
                .clickable {
                    val themes = AsciiTheme.entries
                    val next = themes[(themes.indexOf(state.asciiTheme) + 1) % themes.size]
                    viewModel.updateOptions(theme = next)
                }
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("COLOR THEME", color = fg, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                if (prismColors.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        prismColors.forEach { c ->
                            Text("■", color = c, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("■", color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        Text("■", color = accent, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        Text("■", color = dim, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    }
                }
            }
            Text(
                text = "[${state.asciiTheme.label}]",
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        OptionRow(
            label = "PREVIEW AUDIO OUT",
            value = "[${state.previewAudioRouting.label}]",
            fg = fg,
            valueColor = accent,
            dim = dim
        ) {
            viewModel.togglePreviewAudioRouting()
        }

        OptionRow(
            label = "NATIVE C++ SVF MACRO",
            value = "[${state.liveMacroFilter.label}]",
            fg = fg,
            valueColor = accent,
            dim = dim
        ) {
            viewModel.cycleLiveMacroFilter()
        }

        OptionRow(
            label = "HAPTIC FEEDBACK",
            value = if (state.hapticsEnabled) "[ON]" else "[OFF]",
            fg = fg,
            valueColor = fg,
            dim = dim
        ) {
            viewModel.updateOptions(haptics = !state.hapticsEnabled)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, fg)
                .clickable { viewModel.unlockAllPads() }
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "[ UNLOCK ALL PADS (ALL ENGINES) ]",
                color = fg,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            text = "TIP: MULTI-TOUCH TO CHORD / HOLD 0.4S TO LOCK",
            color = dim,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun OptionRow(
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
private fun AsciiTabButton(label: String, selected: Boolean, fg: Color, bg: Color, onClick: () -> Unit) {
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
private fun AsciiActionButton(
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
private fun AsciiExportCheckboxRow(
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

/** Isolates 100 Hz preview peak meter updates so the root screen does not recompose during playback. */
@Composable
private fun AsciiOledPeakMeter(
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
private fun ScreenSection(content: @Composable () -> Unit) { content() }
