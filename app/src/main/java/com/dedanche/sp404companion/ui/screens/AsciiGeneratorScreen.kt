package com.dedanche.sp404companion.ui.screens

import android.hardware.usb.UsbDevice
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
import com.dedanche.sp404companion.ui.viewmodel.ScreenOrientationMode
import com.dedanche.sp404companion.ui.viewmodel.TweakDisplayValues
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
    onLaunchLocalZipExport: (Char) -> Unit,
    onLaunchLocalUnzippedExport: (Char) -> Unit = {},
    onScheduleFollowUpFileExport: (Char) -> Unit = {},
    onLaunchBatchZipExport: () -> Unit = {},
    onLaunchBatchUnzippedExport: () -> Unit = {},
    onScheduleFollowUpBatchFileExport: () -> Unit = {},
    onLaunchMidiExport: () -> Unit = {},
    onLaunchVaultBackup: () -> Unit = {},
    onLaunchVaultRestore: () -> Unit = {}
) {
    val state by viewModel.state.collectAsState()
    val peakLevel by viewModel.previewPeakLevel.collectAsState()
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

    BackHandler(enabled = showGenrePicker || showScalePicker || showBankPicker || showVaultModal || showBatchModal) {
        showGenrePicker = false
        showScalePicker = false
        showBankPicker = false
        showVaultModal = false
        showBatchModal = false
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .systemBarsPadding()
            .padding(8.dp)
    ) {
        val isLandscape = maxWidth > maxHeight
        val screenWidth = maxWidth

        Column(modifier = Modifier.fillMaxSize()) {
            ScreenSection {
                // === TOP TAB HEADER: 2-ROW CATEGORY SWITCHER + PINNED [OPT] ===
                val drumCategoryTabs = listOf(
                    Triple(0, "[VA]", fg),
                    Triple(1, "[808]", accent),
                    Triple(12, "[DRM]", if (isPrism) prismColors[2] else fg),
                    Triple(8, "[BRK]", if (isPrism) prismColors[3] else accent),
                    Triple(11, "[HYB]", if (isPrism) prismColors[1] else accent),
                    Triple(7, "[PER]", if (isPrism) prismColors[1] else accent),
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
                    Triple(13, "[BRS]", if (isPrism) prismColors[3] else accent),
                    Triple(14, "[BCH]", if (isPrism) prismColors[4] else fg)
                )
                val categories = listOf(
                    Triple(0, "[DRUMS]", drumCategoryTabs),
                    Triple(1, "[SYNTH]", synthCategoryTabs),
                    Triple(2, "[MELODIC]", melodicCategoryTabs)
                )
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
                                val isCatSelected = state.activeTab != 19 && selectedCategory == catIdx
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
                        visibleEngineTabs.forEach { (idx, label, color) ->
                            AsciiTabButton(label = label, selected = state.activeTab == idx, fg = color, bg = bg) {
                                viewModel.setTab(idx)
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
                    val vuBars = (peakLevel * 8f).toInt().coerceIn(0, 8)
                    val vuAscii = buildString(10) {
                        append('[')
                        for (b in 0 until 8) {
                            append(if (b < vuBars) (if (b >= 7) '!' else '|') else '.')
                        }
                        append(']')
                    }
                    Text(
                        text = "> ${state.statusMessage}",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (vuBars > 0) {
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

                    if (state.activeTab in 0..18 && !state.isExporting) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(start = 4.dp)
                        ) {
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
                if (state.activeTab in 0..18) {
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
                }

                Spacer(modifier = Modifier.height(5.dp))


            }

            ScreenSection {
                // === TAB CONTENT ===
                if (state.activeTab in 0..18) {
                    val is808 = state.is808Tab
                    val isFm = state.isFmTab
                    val isModal = state.isModalTab
                    val isChip = state.isChipTab
                    val isAdditive = state.isAdditiveTab
                    val isChord = state.isChordTab
                    val isPerc = state.isPercTab
                    val isBreakbeat = state.isBreakbeatTab
                    val isSfx = state.isSfxTab
                    val isBent = state.isBentTab
                    val isHybrid = state.isHybridTab
                    val isMembrane = state.isMembraneTab
                    val isBrass = state.isBrassTab
                    val isBowed = state.isBowedTab
                    val isPluck = state.isPluckTab
                    val isClubStab = state.isClubStabTab
                    val isAfricanPerc = state.isAfricanPercTab
                    val isAsianPerc = state.isAsianPercTab

                    val primaryGridColor = if ((is808 || isModal) && !isPrism) accent else fg
                    val btn1Color = if (isPrism) prismColors[0] else primaryGridColor
                    val btn2Color = if (isPrism) prismColors[3] else primaryGridColor
                    val btn3Color = if (isPrism) prismColors[5] else if (is808 || isModal) fg else accent
                    val activeGenreLabel = when {
                        is808 -> state.selected808Genre.shortLabel.uppercase()
                        isFm -> state.selectedFmGenre.shortLabel.uppercase()
                        isModal -> state.selectedModalGenre.shortLabel.uppercase()
                        isChip -> state.selectedChipGenre.shortLabel.uppercase()
                        isAdditive -> state.selectedAdditiveGenre.shortLabel.uppercase()
                        isChord -> state.selectedChordGenre.shortLabel.uppercase()
                        isPerc -> state.selectedPercGenre.shortLabel.uppercase()
                        isBreakbeat -> state.selectedBreakbeatGenre.shortLabel.uppercase()
                        isSfx -> state.selectedSfxGenre.shortLabel.uppercase()
                        isBent -> state.selectedBentGenre.shortLabel.uppercase()
                        isHybrid -> state.selectedHybridGenre.shortLabel.uppercase()
                        isMembrane -> state.selectedMembraneGenre.shortLabel.uppercase()
                        isBrass -> state.selectedBrassGenre.shortLabel.uppercase()
                        isBowed -> state.selectedBowedGenre.shortLabel.uppercase()
                        isPluck -> state.selectedPluckGenre.shortLabel.uppercase()
                        isClubStab -> state.selectedClubStabGenre.shortLabel.uppercase()
                        isAfricanPerc -> state.selectedAfricanPercGenre.shortLabel.uppercase()
                        isAsianPerc -> state.selectedAsianPercGenre.shortLabel.uppercase()
                        else -> state.selectedDrumGenre.shortLabel.uppercase()
                    }
                    val rollSubtitle = when {
                        is808 -> "ROLL 808"
                        isFm -> "ROLL FM"
                        isModal -> "ROLL MDL"
                        isChip -> "ROLL CHP"
                        isAdditive -> "ROLL ADD"
                        isChord -> "ROLL CRD"
                        isPerc -> "ROLL PER"
                        isBreakbeat -> "ROLL BRK"
                        isSfx -> "ROLL SFX"
                        isBent -> "ROLL BNT"
                        isHybrid -> "ROLL HYB"
                        isMembrane -> "ROLL DRM"
                        isBrass -> "ROLL BRS"
                        isBowed -> "ROLL BCH"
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
                    }.ifEmpty { "USB BANK" }

                    if (isLandscape) {
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AsciiPadMatrix(
                                state = state,
                                isLandscape = true,
                                fg = primaryGridColor,
                                bg = bg,
                                dim = dim,
                                prismColors = prismColors,
                                viewModel = viewModel,
                                modifier = Modifier.weight(0.75f).fillMaxHeight()
                            )

                            Column(
                                modifier = Modifier.weight(0.25f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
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

                                AsciiActionButton(
                                    title = "GENRE",
                                    subtitle = activeGenreLabel,
                                    fg = btn1Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    enabled = !state.isExporting
                                ) { showGenrePicker = true }

                                AsciiActionButton(
                                    title = "RANDOM",
                                    subtitle = rollSubtitle,
                                    fg = btn2Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    enabled = !state.isExporting
                                ) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.rollActiveKit()
                                }

                                AsciiActionButton(
                                    title = "EXPORT",
                                    subtitle = exportSub,
                                    fg = btn3Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    enabled = !state.isExporting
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
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(6.dp))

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

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AsciiActionButton(
                                    title = "GENRE",
                                    subtitle = activeGenreLabel,
                                    fg = btn1Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f),
                                    enabled = !state.isExporting
                                ) { showGenrePicker = true }

                                AsciiActionButton(
                                    title = "RANDOM",
                                    subtitle = rollSubtitle,
                                    fg = btn2Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f),
                                    enabled = !state.isExporting
                                ) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.rollActiveKit()
                                }

                                AsciiActionButton(
                                    title = "EXPORT",
                                    subtitle = exportSub,
                                    fg = btn3Color,
                                    bg = bg,
                                    modifier = Modifier.weight(1f),
                                    enabled = !state.isExporting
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
                        accent = accent,
                        dim = dim,
                        prismColors = prismColors,
                        viewModel = viewModel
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
                                    7 -> "+-- SELECT HAND PERC STYLE --+"
                                    8 -> "+-- SELECT BREAKBEAT KIT --+"
                                    9 -> "+-- SELECT DUB SIREN / SFX --+"
                                    10 -> "+-- SELECT CIRCUIT-BENT MODE --+"
                                    11 -> "+-- SELECT HYBRID FUSION --+"
                                    12 -> "+-- SELECT BESSEL MEMBRANE --+"
                                    13 -> "+-- SELECT BRASS / HORN --+"
                                    14 -> "+-- SELECT BOWED STRING --+"
                                    15 -> "+-- SELECT SUPER-PLUCK --+"
                                    16 -> "+-- SELECT CLUB STAB --+"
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
                                8 -> items(viewModel.availableBreakbeatGenres) { genre ->
                                    val selected = genre == state.selectedBreakbeatGenre
                                    val itemColor = if (isPrism) prismColors[3] else accent
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectBreakbeatGenre(genre); showGenrePicker = false }.padding(8.dp)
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
                                14 -> items(viewModel.availableBowedGenres) { genre ->
                                    val selected = genre == state.selectedBowedGenre
                                    val itemColor = if (isPrism) prismColors[4] else fg
                                    Text(
                                        text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                                        color = if (selected) bg else itemColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                            .clickable { viewModel.selectBowedGenre(genre); showGenrePicker = false }.padding(8.dp)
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
                                7 -> "+-- EXPORT 16 PERC PADS TO BANK --+"
                                8 -> "+-- EXPORT 16 BRK PADS TO BANK --+"
                                9 -> "+-- EXPORT 16 SFX PADS TO BANK --+"
                                10 -> "+-- EXPORT 16 BNT PADS TO BANK --+"
                                11 -> "+-- EXPORT 16 HYBRID PADS TO BANK --+"
                                12 -> "+-- EXPORT 16 MEMBRANE PADS TO BANK --+"
                                13 -> "+-- EXPORT 16 BRASS PADS TO BANK --+"
                                14 -> "+-- EXPORT 16 BOWED PADS TO BANK --+"
                                15 -> "+-- EXPORT 16 PLUCK PADS TO BANK --+"
                                16 -> "+-- EXPORT 16 CLUB STAB PADS TO BANK --+"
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
                        }

                        Text(
                            text = "SELECT TARGET BANK (A..J):",
                            color = dim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )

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
                var shareCodeInput by remember { mutableStateOf("") }
                val currentShareCode = remember(
                    state.activeTab, state.drumSeedHex, state.sub808SeedHex, state.fmSeedHex,
                    state.modalSeedHex, state.chipSeedHex, state.additiveSeedHex,
                    state.chordSeedHex, state.percSeedHex, state.breakbeatSeedHex,
                    state.sfxSeedHex, state.bentSeedHex,
                    state.hybridSeedHex, state.resolvedDrumGenre, state.resolved808Genre,
                    state.resolvedFmGenre, state.resolvedModalGenre, state.resolvedChipGenre, state.resolvedAdditiveGenre,
                    state.resolvedChordGenre, state.resolvedPercGenre,
                    state.resolvedBreakbeatGenre, state.resolvedSfxGenre, state.resolvedBentGenre,
                    state.resolvedMembraneGenre, state.resolvedBrassGenre, state.resolvedBowedGenre,
                    state.resolvedPluckGenre, state.resolvedClubStabGenre,
                    state.resolvedAfricanPercGenre, state.resolvedAsianPercGenre,
                    state.membraneSeedHex, state.brassSeedHex, state.bowedSeedHex,
                    state.pluckSeedHex, state.clubStabSeedHex,
                    state.africanPercSeedHex, state.asianPercSeedHex,
                    state.hybridSeedHex, state.resolvedHybridGenre, state.activeBpm,
                    state.rootNote, state.selectedScale, state.activePads
                ) { viewModel.buildActiveKitShareCode() }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg.copy(alpha = 0.97f))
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
                                    Text("KIT NAME (OPTIONAL)...", color = dim, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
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
                            Text(
                                text = "[ SAVE KIT ]",
                                color = bg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(fg)
                                    .clickable {
                                        viewModel.saveActiveKitToVault(kitNameInput)
                                        kitNameInput = ""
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SAVED KITS (${state.savedKits.size}):",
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
                            if (state.savedKits.isEmpty()) {
                                item {
                                    Text(
                                        text = "(NO SAVED KITS YET — TAP [SAVE KIT] ABOVE)",
                                        color = dim,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            } else {
                                items(state.savedKits, key = { it.id }) { kit ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, dim)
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
                                                text = "[${kit.engineTag}] ${kit.name.uppercase()}",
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
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
    val kitPad = state.activePads.getOrNull(idx)?.kitPad
    val padName = kitPad?.name?.uppercase() ?: "---"
    val telemetry = kitPad?.telemetrySummary() ?: "---"
    val tweakVals = kitPad?.tweakDisplayValues() ?: TweakDisplayValues("---", "---", "---", "---", "---", "---")
    val isChoke = (kitPad?.muteGroup ?: 0) > 0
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
                    color = fg,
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
                    color = if (isChoke) bg else fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .border(1.dp, if (isChoke) accent else dim)
                        .background(if (isChoke) accent else Color.Transparent)
                        .clickable(onClick = onToggleMuteGroup)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                Text(
                    text = "[MUTATE]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .border(1.dp, dim)
                        .clickable(onClick = onMutatePad)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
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
                TweakStepGroup("PIT", tweakVals.pit, fg, dim, accent, Modifier.weight(1f), onMinus = { onTweak(-1f, 1f, 1f, 0f, 0f, 0f) }, onPlus = { onTweak(1f, 1f, 1f, 0f, 0f, 0f) })
                TweakStepGroup("DEC", tweakVals.dec, fg, dim, accent, Modifier.weight(1f), onMinus = { onTweak(0f, 0.80f, 1f, 0f, 0f, 0f) }, onPlus = { onTweak(0f, 1.25f, 1f, 0f, 0f, 0f) })
                TweakStepGroup("TON", tweakVals.ton, fg, dim, accent, Modifier.weight(1f), onMinus = { onTweak(0f, 1f, 0.78f, 0f, 0f, 0f) }, onPlus = { onTweak(0f, 1f, 1.28f, 0f, 0f, 0f) })
                TweakStepGroup("DRV", tweakVals.drv, fg, dim, accent, Modifier.weight(1f), onMinus = { onTweak(0f, 1f, 1f, -0.12f, 0f, 0f) }, onPlus = { onTweak(0f, 1f, 1f, 0.12f, 0f, 0f) })
                TweakStepGroup("PNC", tweakVals.pnc, fg, dim, accent, Modifier.weight(1f), onMinus = { onTweak(0f, 1f, 1f, 0f, -0.15f, 0f) }, onPlus = { onTweak(0f, 1f, 1f, 0f, 0.15f, 0f) })
                TweakStepGroup("RES", tweakVals.res, fg, dim, accent, Modifier.weight(1f), onMinus = { onTweak(0f, 1f, 1f, 0f, 0f, -0.35f) }, onPlus = { onTweak(0f, 1f, 1f, 0f, 0f, 0.35f) })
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
                    TweakStepGroup("PIT", tweakVals.pit, fg, dim, accent, Modifier.weight(1f), onMinus = { onTweak(-1f, 1f, 1f, 0f, 0f, 0f) }, onPlus = { onTweak(1f, 1f, 1f, 0f, 0f, 0f) })
                    TweakStepGroup("DEC", tweakVals.dec, fg, dim, accent, Modifier.weight(1f), onMinus = { onTweak(0f, 0.80f, 1f, 0f, 0f, 0f) }, onPlus = { onTweak(0f, 1.25f, 1f, 0f, 0f, 0f) })
                    TweakStepGroup("TON", tweakVals.ton, fg, dim, accent, Modifier.weight(1f), onMinus = { onTweak(0f, 1f, 0.78f, 0f, 0f, 0f) }, onPlus = { onTweak(0f, 1f, 1.28f, 0f, 0f, 0f) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TweakStepGroup("DRV", tweakVals.drv, fg, dim, accent, Modifier.weight(1f), onMinus = { onTweak(0f, 1f, 1f, -0.12f, 0f, 0f) }, onPlus = { onTweak(0f, 1f, 1f, 0.12f, 0f, 0f) })
                    TweakStepGroup("PNC", tweakVals.pnc, fg, dim, accent, Modifier.weight(1f), onMinus = { onTweak(0f, 1f, 1f, 0f, -0.15f, 0f) }, onPlus = { onTweak(0f, 1f, 1f, 0f, 0.15f, 0f) })
                    TweakStepGroup("RES", tweakVals.res, fg, dim, accent, Modifier.weight(1f), onMinus = { onTweak(0f, 1f, 1f, 0f, 0f, -0.35f) }, onPlus = { onTweak(0f, 1f, 1f, 0f, 0f, 0.35f) })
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
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = modifier.border(1.dp, dim).padding(horizontal = 4.dp, vertical = 2.dp),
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
                color = fg,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clickable(onClick = onMinus).padding(horizontal = 1.dp)
            )
            Text(
                value,
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                "[+]",
                color = fg,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clickable(onClick = onPlus).padding(horizontal = 1.dp)
            )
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
private fun AsciiPadMatrix(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    prismColors: List<Color>,
    viewModel: RandomPadGeneratorViewModel,
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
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
                    val isLocked = slot?.isLocked == true
                    val isTriggered = idx in state.activePadIndices

                    val padPrimary = if (isPrism) prismColors[idx % prismColors.size] else fg
                    val padBorder = when {
                        isTriggered || isLocked -> padPrimary
                        isPrism -> padPrimary.copy(alpha = 0.72f)
                        else -> dim
                    }
                    val cellBg = when {
                        isTriggered -> padPrimary
                        isLocked -> padPrimary.copy(alpha = 0.18f)
                        else -> bg
                    }
                    val cellHeaderFg = if (isTriggered) bg else padPrimary
                    val cellNameFg = when {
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
                    val onTouchDown by rememberUpdatedState {
                        if (currentHaptics) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        viewModel.previewActivePad(idx)
                    }
                    val onTouchUp by rememberUpdatedState { viewModel.releasePreviewPad(idx) }
                    val onHoldLock by rememberUpdatedState {
                        if (currentHaptics) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        viewModel.toggleActivePadLock(idx)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(cellBg)
                            .border(if (isLocked || isTriggered) 2.dp else 1.dp, padBorder)
                            .pointerInput(idx, state.activeTab) {
                                coroutineScope {
                                    awaitEachGesture {
                                        val holdTimers = mutableMapOf<PointerId, Job>()
                                        val releasedPointers = mutableSetOf<PointerId>()
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            for (change in event.changes) {
                                                if (change.pressed && !change.previousPressed) {
                                                    change.consume()
                                                    val pid = change.id
                                                    releasedPointers.remove(pid)
                                                    onTouchDown()
                                                    holdTimers[pid] = launch {
                                                        delay(400L)
                                                        if (holdTimers.containsKey(pid)) {
                                                            onHoldLock()
                                                        }
                                                    }
                                                } else if (change.pressed) {
                                                    val outOfBounds = change.position.x < 0f ||
                                                        change.position.x > size.width.toFloat() ||
                                                        change.position.y < 0f ||
                                                        change.position.y > size.height.toFloat()
                                                    if (outOfBounds) {
                                                        holdTimers.remove(change.id)?.cancel()
                                                        if (releasedPointers.add(change.id)) {
                                                            onTouchUp()
                                                        }
                                                    }
                                                } else if (!change.pressed && change.previousPressed) {
                                                    change.consume()
                                                    holdTimers.remove(change.id)?.cancel()
                                                    if (releasedPointers.add(change.id)) {
                                                        onTouchUp()
                                                    }
                                                }
                                            }
                                            if (event.changes.none { it.pressed }) {
                                                holdTimers.values.forEach { it.cancel() }
                                                holdTimers.clear()
                                                releasedPointers.clear()
                                                break
                                            }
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
                                    text = if (compactPad) {
                                        if (isLocked) "[L]" else "[ ]"
                                    } else {
                                        if (isLocked) "[LCK]" else "[   ]"
                                    },
                                    color = if (isLocked) cellHeaderFg else cellDim,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = if (compactPad) 8.sp else 10.sp
                                )
                            }
                            Text(
                                text = slot?.kitPad?.name?.uppercase() ?: "---",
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
    accent: Color,
    dim: Color,
    prismColors: List<Color>,
    viewModel: RandomPadGeneratorViewModel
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

/** Keeps large screen sections in separate generated methods without adding layout nodes. */
@Composable
private fun ScreenSection(content: @Composable () -> Unit) { content() }
