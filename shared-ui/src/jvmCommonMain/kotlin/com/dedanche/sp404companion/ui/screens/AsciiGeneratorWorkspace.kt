package com.dedanche.sp404companion.ui.screens

import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import com.dedanche.sp404companion.core.audio.DrumHitBank
import com.dedanche.sp404companion.core.audio.ReggaeSkankSynth
import com.dedanche.sp404companion.core.audio.ArcadeSynth
import com.dedanche.sp404companion.core.audio.GlitchSynth
import com.dedanche.sp404companion.core.audio.SfxSynth
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.ui.viewmodel.EngineTab
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
import com.dedanche.sp404companion.ui.viewmodel.comparePair
import com.dedanche.sp404companion.ui.viewmodel.cycleMutateIntensity
import com.dedanche.sp404companion.ui.viewmodel.isEmptyCollectorSlot
import com.dedanche.sp404companion.ui.viewmodel.redoSelectedPadEdit
import com.dedanche.sp404companion.ui.viewmodel.setSelectedPadKnob
import com.dedanche.sp404companion.ui.viewmodel.toggleSelectedPadAB
import com.dedanche.sp404companion.ui.viewmodel.undoSelectedPadEdit

@Composable
private fun DesktopStudioPanelHeading(
    title: String,
    number: String,
    detail: String,
    surface: TrManagerSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(surface.accent)
        )
        Text(
            title,
            color = surface.text,
            fontFamily = FontFamily.SansSerif,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.35.sp
        )
        Text(
            number,
            color = surface.muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.weight(1f))
        Text(
            detail,
            color = surface.muted,
            fontFamily = FontFamily.SansSerif,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ColumnScope.AsciiGeneratorWorkspace(
    state: GeneratorUiState,
    viewModel: RandomPadGeneratorViewModel,
    haptics: HapticFeedback,
    drag: GeneratorDragController,
    previewControls: @Composable () -> Unit,
    isLandscape: Boolean,
    screenWidth: Dp,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    prismColors: List<Color>,
    clearArmed: Boolean,
    onClearArmedChange: (Boolean) -> Unit,
    onShowGenrePicker: () -> Unit,
    onShowScalePicker: () -> Unit,
    onShowBankPicker: () -> Unit,
    onShowBlendModal: () -> Unit,
    onOpenPadActions: (Int) -> Unit,
    onOpenPadTweak: (Int) -> Unit,
    onLaunchAudioImport: () -> Unit,
    onLaunchSmpBankPull: () -> Unit,
    onRequestHardwareScanUsbPermission: (UsbSamplerDevice, Char) -> Unit
) {
    val isPrism = prismColors.isNotEmpty()
    val isWideScreen = screenWidth >= 900.dp
    val showPadTweakBar = state.isEngineTab || state.isPadsTab

    ScreenSection {
        if (state.isEngineTab || state.isPadsTab) {
            val isPads = state.isPadsTab
            val is808 = state.is808Tab
            val isFm = state.isFmTab
            val isModal = state.isModalTab
            val isChip = state.isChipTab
            val isAdditive = state.isAdditiveTab
            val isPerc = state.isPercTab
            val drumHitBank = DrumHitBank.forTab(state.activeTab)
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
                isModal -> state.selectedHybridGenre.shortLabel.uppercase()
                isChip -> state.selectedChipGenre.shortLabel.uppercase()
                isAdditive -> state.selectedAdditiveGenre.shortLabel.uppercase()
                isPerc -> state.selectedPercGenre.shortLabel.uppercase()
                drumHitBank != null -> "[${DrumHitBank.GENRE}]"
                state.isSkankTab -> state.selectedSkankGenre.shortLabel.uppercase()
                state.isSfxTab -> state.selectedSfxGenre.shortLabel.uppercase()
                state.isArcadeTab -> state.selectedArcadeGenre.shortLabel.uppercase()
                state.isGlitchTab -> state.selectedGlitchGenre.shortLabel.uppercase()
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
                isModal -> "ROLL HYB"
                isChip -> "ROLL CHP"
                isAdditive -> "ROLL ADD"
                isPerc -> "ROLL LAT"
                drumHitBank != null -> "ROLL ${drumHitBank.tag}"
                state.isSkankTab -> "ROLL SK"
                state.isSfxTab -> "ROLL FX1"
                state.isArcadeTab -> "ROLL FX2"
                state.isGlitchTab -> "ROLL FX3"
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
                val matrixWeight = if (isDesktopPlatform) 0.54f else if (isWideScreen) 0.62f else 0.75f
                val sidePanelWeight = if (isDesktopPlatform) 0.46f else if (isWideScreen) 0.38f else 0.25f
                val studioSurface = LocalTrManagerSurface.current
                val studioShape = RoundedCornerShape(11.dp)
                fun Modifier.studioPanel(): Modifier =
                    if (isDesktopPlatform && studioSurface != null) {
                        clip(studioShape)
                            .background(studioSurface.panel)
                            .border(1.dp, studioSurface.border, studioShape)
                            .padding(10.dp)
                    } else this
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(matrixWeight).fillMaxHeight().studioPanel(),
                        verticalArrangement = Arrangement.spacedBy(if (isDesktopPlatform) 8.dp else 4.dp)
                    ) {
                        if (isDesktopPlatform && studioSurface != null) {
                            DesktopStudioPanelHeading(
                                title = if (isPads) "PADS COLLECTOR" else "PAD MATRIX",
                                number = "01",
                                detail = if (isPads) {
                                    "BANK ${state.activeCollectorBankIndex + 1} · $collectorFilledCount/16"
                                } else {
                                    "$activeGenreLabel · ${state.activePads.size} PADS"
                                },
                                surface = studioSurface
                            )
                        }
                        if (!isDesktopPlatform) {
                            AndroidPadQuickBar(
                                state = state,
                                viewModel = viewModel,
                                fg = fg,
                                bg = bg,
                                dim = dim,
                                accent = accent,
                                onOpenPadTweak = onOpenPadTweak
                            )
                        }
                        if (!isDesktopPlatform && !isPads) {
                            Row(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsciiPadMatrix(
                                    state = state,
                                    isLandscape = true,
                                    fg = primaryGridColor,
                                    bg = bg,
                                    dim = dim,
                                    prismColors = prismColors,
                                    viewModel = viewModel,
                                    enableDragDrop = false,
                                    onPadDragMove = drag::onMove,
                                    onPadDragEnd = drag::onEnd,
                                    onPadDragCancel = drag::onCancel,
                                    onOpenPadActions = onOpenPadActions,
                                    onOpenPadTweak = onOpenPadTweak,
                                    modifier = Modifier.weight(1.3f).fillMaxHeight()
                                )
                                AsciiRotaryKnobPanel(
                                    state = state,
                                    original = viewModel.comparePair(state)?.first,
                                    haptics = haptics,
                                    isLandscape = true,
                                    bg = bg,
                                    fg = primaryGridColor,
                                    accent = accent,
                                    onSetKnob = { specId, value ->
                                        viewModel.setSelectedPadKnob(specId, value)
                                    },
                                    onLivePreview = { specId, value ->
                                        viewModel.setSelectedPadKnob(specId, value, playPreview = true, persist = false)
                                    },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        } else {
                            AsciiPadMatrix(
                                state = state,
                                isLandscape = true,
                                fg = primaryGridColor,
                                bg = bg,
                                dim = dim,
                                prismColors = prismColors,
                                viewModel = viewModel,
                                enableDragDrop = !isPads && isDesktopPlatform,
                                onPadDragMove = drag::onMove,
                                onPadDragEnd = drag::onEnd,
                                onPadDragCancel = drag::onCancel,
                                onOpenPadActions = onOpenPadActions,
                                onOpenPadTweak = onOpenPadTweak,
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )
                        }
                        if (!isPads && isDesktopPlatform) {
                            AsciiGeneratorDropZone(
                                state = state,
                                viewModel = viewModel,
                                drag = drag,
                                primaryGridColor = primaryGridColor,
                                bg = bg,
                                dim = dim,
                                accent = accent
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(sidePanelWeight).fillMaxHeight().studioPanel(),
                        verticalArrangement = Arrangement.spacedBy(if (isDesktopPlatform) 8.dp else 5.dp)
                    ) {
                        if (isDesktopPlatform && studioSurface != null) {
                            val activePad = state.activePads.getOrNull(state.selectedPadIndex)?.kitPad
                            DesktopStudioPanelHeading(
                                title = "PAD PARAMETERS",
                                number = "02",
                                detail = activePad?.let { "PAD %02d · %s".format(Locale.ROOT, it.padIndex + 1, it.name) }
                                    ?: "NO PAD SELECTED",
                                surface = studioSurface
                            )
                        }
                        if (isDesktopPlatform && showPadTweakBar) {
                            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                AsciiGeneratorTweakPanel(
                                    state = state,
                                    viewModel = viewModel,
                                    haptics = haptics,
                                    previewControls = {},
                                    isLandscape = true,
                                    panelWidth = screenWidth * sidePanelWeight,
                                    fg = fg,
                                    bg = bg,
                                    dim = dim,
                                    accent = accent
                                )
                            }
                        }
                        WorkspaceScaleOrCollector(
                            state = state,
                            viewModel = viewModel,
                            haptics = haptics,
                            isLandscape = true,
                            primaryGridColor = primaryGridColor,
                            bg = bg,
                            dim = dim,
                            accent = accent,
                            collectorFilledCount = collectorFilledCount,
                            isPads = isPads,
                            onLaunchAudioImport = onLaunchAudioImport,
                            onShowBlendModal = onShowBlendModal,
                            onLaunchSmpBankPull = onLaunchSmpBankPull,
                            onShowScalePicker = onShowScalePicker
                        )

                        WorkspaceActions(
                            state = state,
                            viewModel = viewModel,
                            haptics = haptics,
                            isLandscape = true,
                            isPads = isPads,
                            isChip = isChip,
                            isVintageDrum = isVintageDrum,
                            drumHitBank = drumHitBank,
                            collectorFilledCount = collectorFilledCount,
                            activeGenreLabel = activeGenreLabel,
                            rollTitle = rollTitle,
                            rollSubtitle = rollSubtitle,
                            exportSub = exportSub,
                            btn1Color = btn1Color,
                            btn2Color = btn2Color,
                            btn3Color = btn3Color,
                            bg = bg,
                            dim = dim,
                            accent = accent,
                            clearArmed = clearArmed,
                            onClearArmedChange = onClearArmedChange,
                            onShowGenrePicker = onShowGenrePicker,
                            onShowBankPicker = onShowBankPicker
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.weight(1f)) {
                    if (!isDesktopPlatform) {
                        AndroidPadQuickBar(
                            state = state,
                            viewModel = viewModel,
                            fg = fg,
                            bg = bg,
                            dim = dim,
                            accent = accent,
                            onOpenPadTweak = onOpenPadTweak
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    // Keep the footer anchored. On CHP, leave unused height below the knobs.
                    Column(Modifier.weight(1f).fillMaxWidth()) {
                        AsciiPadMatrix(
                            state = state,
                            fg = primaryGridColor,
                            bg = bg,
                            dim = dim,
                            prismColors = prismColors,
                            viewModel = viewModel,
                            enableDragDrop = !isPads && isDesktopPlatform,
                            onPadDragMove = drag::onMove,
                            onPadDragEnd = drag::onEnd,
                            onPadDragCancel = drag::onCancel,
                            onOpenPadActions = onOpenPadActions,
                            onOpenPadTweak = onOpenPadTweak,
                            modifier = Modifier.weight(1f, fill = !isChip).fillMaxWidth()
                        )

                        if (!isDesktopPlatform && !isPads) {
                            Spacer(modifier = Modifier.height(4.dp))
                            AsciiRotaryKnobPanel(
                                state = state,
                                original = viewModel.comparePair(state)?.first,
                                haptics = haptics,
                                isLandscape = false,
                                bg = bg,
                                fg = primaryGridColor,
                                accent = accent,
                                onSetKnob = { specId, value ->
                                    viewModel.setSelectedPadKnob(specId, value)
                                },
                                onLivePreview = { specId, value ->
                                    viewModel.setSelectedPadKnob(specId, value, playPreview = true, persist = false)
                                },
                                modifier = if (isChip) Modifier.height(180.dp) else Modifier.heightIn(max = 180.dp)
                            )
                        }
                    }
                    if (!isPads && isDesktopPlatform) {
                        Spacer(modifier = Modifier.height(4.dp))
                        AsciiGeneratorDropZone(
                            state = state,
                            viewModel = viewModel,
                            drag = drag,
                            primaryGridColor = primaryGridColor,
                            bg = bg,
                            dim = dim,
                            accent = accent
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))

                    WorkspaceScaleOrCollector(
                        state = state,
                        viewModel = viewModel,
                        haptics = haptics,
                        isLandscape = false,
                        primaryGridColor = primaryGridColor,
                        bg = bg,
                        dim = dim,
                        accent = accent,
                        collectorFilledCount = collectorFilledCount,
                        isPads = isPads,
                        onLaunchAudioImport = onLaunchAudioImport,
                        onShowBlendModal = onShowBlendModal,
                        onLaunchSmpBankPull = onLaunchSmpBankPull,
                        onShowScalePicker = onShowScalePicker
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    WorkspaceActions(
                        state = state,
                        viewModel = viewModel,
                        haptics = haptics,
                        isLandscape = false,
                        isPads = isPads,
                        isChip = isChip,
                        isVintageDrum = isVintageDrum,
                        drumHitBank = drumHitBank,
                        collectorFilledCount = collectorFilledCount,
                        activeGenreLabel = activeGenreLabel,
                        rollTitle = rollTitle,
                        rollSubtitle = rollSubtitle,
                        exportSub = exportSub,
                        btn1Color = btn1Color,
                        btn2Color = btn2Color,
                        btn3Color = btn3Color,
                        bg = bg,
                        dim = dim,
                        accent = accent,
                        clearArmed = clearArmed,
                        onClearArmedChange = onClearArmedChange,
                        onShowGenrePicker = onShowGenrePicker,
                        onShowBankPicker = onShowBankPicker
                    )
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

@Composable
private fun AndroidPadQuickBar(
    state: GeneratorUiState,
    viewModel: RandomPadGeneratorViewModel,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    onOpenPadTweak: (Int) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val idx = state.selectedPadIndex.coerceIn(0, 15)
    val slot = state.activePads.getOrNull(idx)
    val isEmpty = slot == null || slot.isEmptyCollectorSlot()
    val padName = slot?.kitPad?.name?.uppercase(Locale.ROOT)?.ifBlank { "EMPTY" } ?: "EMPTY"
    val canTwk = !isEmpty && !state.isExporting
    val canEdit = canTwk && !state.isVintageDrumTab
    val openMutation = mutationPicker(state, viewModel, fg, bg, dim, accent)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent)
            .background(bg)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "[TWK] %02d: %s".format(Locale.ROOT, idx + 1, padName),
            color = if (canTwk) accent else dim,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 32.dp)
                .border(1.dp, if (canTwk) accent else dim.copy(alpha = 0.45f))
                .clickable(enabled = canTwk, role = Role.Button) {
                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenPadTweak(idx)
                }
                .padding(horizontal = 5.dp, vertical = 7.dp)
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val canUndo = canTwk && state.canUndoSelectedPad
            val comparingOrig = state.isAbComparingOriginal
            Text(
                text = if (comparingOrig) "A*" else "A/B",
                color = if (canUndo) (if (comparingOrig) contrastOnFill(accent, bg) else accent) else dim.copy(alpha = 0.45f),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .then(if (canUndo && comparingOrig) Modifier.background(accent) else Modifier)
                    .border(1.dp, if (canUndo) accent else dim.copy(alpha = 0.45f))
                    .clickable(enabled = canUndo, role = Role.Button) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleSelectedPadAB()
                    }
                    .padding(horizontal = 5.dp, vertical = 7.dp)
            )
            Text(
                text = "UNDO",
                color = if (canUndo) fg else dim.copy(alpha = 0.45f),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .border(1.dp, if (canUndo) fg else dim.copy(alpha = 0.45f))
                    .clickable(enabled = canUndo, role = Role.Button) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.undoSelectedPadEdit()
                    }
                    .padding(horizontal = 5.dp, vertical = 7.dp)
            )
            val canRedo = canTwk && state.canRedoSelectedPad
            Text(
                text = "RDO",
                color = if (canRedo) accent else dim.copy(alpha = 0.45f),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .border(1.dp, if (canRedo) accent else dim.copy(alpha = 0.45f))
                    .clickable(enabled = canRedo, role = Role.Button) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.redoSelectedPadEdit()
                    }
                    .padding(horizontal = 5.dp, vertical = 7.dp)
            )
            Text(
                text = state.mutationCaption(),
                color = if (canEdit) accent else dim.copy(alpha = .45f),
                fontFamily = FontFamily.Monospace, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false,
                modifier = Modifier.heightIn(min = 32.dp).border(1.dp, dim)
                    .clickable(enabled = canEdit, role = Role.Button) { openMutation() }
                    .padding(horizontal = 5.dp, vertical = 7.dp)
            )
            Text(
                text = state.mutationPercent?.let { "$it%" } ?: state.mutateIntensity.label.take(3),
                color = if (canEdit) accent else dim.copy(alpha = 0.45f),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .border(1.dp, if (canEdit) accent else dim.copy(alpha = 0.45f))
                    .clickable(enabled = canEdit, role = Role.Button) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.cycleMutateIntensity()
                    }
                    .padding(horizontal = 5.dp, vertical = 7.dp)
            )
        }
        val canReroll = canEdit && !state.isPadsTab
        Text(
            text = "REROLL",
            color = if (canReroll) fg else dim.copy(alpha = 0.45f),
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .border(1.dp, if (canReroll) fg else dim.copy(alpha = 0.45f))
                .clickable(enabled = canReroll, role = Role.Button) { viewModel.rerollPadForActions(idx) }
                .padding(horizontal = 4.dp, vertical = 5.dp)
        )
        Text(
            text = "MUTATE",
            color = if (canEdit) fg else dim.copy(alpha = 0.45f),
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .border(1.dp, if (canEdit) fg else dim.copy(alpha = 0.45f))
                .clickable(enabled = canEdit, role = Role.Button) { viewModel.mutatePadForActions(idx) }
                .padding(horizontal = 4.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun AsciiGeneratorDropZone(
    state: GeneratorUiState,
    viewModel: RandomPadGeneratorViewModel,
    drag: GeneratorDragController,
    primaryGridColor: Color,
    bg: Color,
    dim: Color,
    accent: Color
) {
    AsciiCollectorDropZone(
        state = state,
        activeDrag = drag.activeDrag,
        hoveredTarget = drag.hoveredDropTarget,
        fg = primaryGridColor,
        bg = bg,
        dim = dim,
        accent = accent,
        onSp404BoundsChanged = { drag.sp404DropBounds = it },
        onTr6sBoundsChanged = { drag.tr6sDropBounds = it },
        onTr8sBoundsChanged = { drag.tr8sDropBounds = it },
        onOpenSp404Tab = { viewModel.setTab(EngineTab.COLLECTOR_TAB_ID) },
        onOpenTr6sTab = { viewModel.openTrXsTabWithMachine(MachineType.TR_6S) },
        onOpenTr8sTab = { viewModel.openTrXsTabWithMachine(MachineType.TR_8S) },
        onToggleTrLinkBoth = viewModel::toggleTrDropLinkBoth
    )
}

@Composable
private fun WorkspaceScaleOrCollector(
    state: GeneratorUiState,
    viewModel: RandomPadGeneratorViewModel,
    haptics: HapticFeedback,
    isLandscape: Boolean,
    primaryGridColor: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    collectorFilledCount: Int,
    isPads: Boolean,
    onLaunchAudioImport: () -> Unit,
    onShowBlendModal: () -> Unit,
    onLaunchSmpBankPull: () -> Unit,
    onShowScalePicker: () -> Unit
) {
    if (isPads) {
        AsciiPadsCollectorStrip(
            state = state,
            filledPads = collectorFilledCount,
            fg = primaryGridColor,
            bg = bg,
            accent = accent,
            dim = dim,
            isLandscape = isLandscape,
            onLaunchAudioImport = onLaunchAudioImport,
            onOpenBlend = onShowBlendModal,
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
            onOpenScalePicker = onShowScalePicker
        )
    }
}

@Composable
private fun ColumnScope.WorkspaceActions(
    state: GeneratorUiState,
    viewModel: RandomPadGeneratorViewModel,
    haptics: HapticFeedback,
    isLandscape: Boolean,
    isPads: Boolean,
    isChip: Boolean,
    isVintageDrum: Boolean,
    drumHitBank: DrumHitBank?,
    collectorFilledCount: Int,
    activeGenreLabel: String,
    rollTitle: String,
    rollSubtitle: String,
    exportSub: String,
    btn1Color: Color,
    btn2Color: Color,
    btn3Color: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    clearArmed: Boolean,
    onClearArmedChange: (Boolean) -> Unit,
    onShowGenrePicker: () -> Unit,
    onShowBankPicker: () -> Unit
) {
    val actionTitle = when {
        isPads -> "BANK"
        isChip -> "CHIP"
        isVintageDrum -> "MACHINE"
        else -> "GENRE"
    }
    val primaryEnabled = !state.isExporting && drumHitBank == null
    val rollEnabled = !state.isExporting && (!isPads || collectorFilledCount > 0)
    val onPrimary: () -> Unit = {
        if (isPads) {
            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            viewModel.cycleCollectorBank()
        } else {
            onShowGenrePicker()
        }
    }
    val onRoll: () -> Unit = {
        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (isPads) {
            if (clearArmed) {
                onClearArmedChange(false)
                viewModel.clearCollectorBank()
            } else {
                onClearArmedChange(true)
            }
        } else {
            viewModel.rollActiveKit()
        }
    }
    val onExport: () -> Unit = {
        viewModel.refreshUsbStatus()
        onShowBankPicker()
    }

    if (isLandscape && isDesktopPlatform) {
        Row(
            modifier = Modifier.fillMaxWidth().height(72.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WorkspaceActionButton(
                title = actionTitle,
                subtitle = activeGenreLabel,
                color = btn1Color,
                bg = bg,
                enabled = primaryEnabled,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onPrimary
            )
            WorkspaceActionButton(
                title = rollTitle,
                subtitle = if (isPads && clearArmed) "TAP AGAIN TO WIPE" else rollSubtitle,
                color = if (isPads && clearArmed) accent else btn2Color,
                bg = bg,
                enabled = rollEnabled,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onRoll
            )
            WorkspaceActionButton(
                title = "EXPORT",
                subtitle = exportSub,
                color = btn3Color,
                bg = bg,
                enabled = rollEnabled,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onExport
            )
            val tr = LocalTrManagerSurface.current
            val dragShape = if (tr != null) RoundedCornerShape(5.dp) else androidx.compose.ui.graphics.RectangleShape
            val wavDragStyle = resolveTrButtonStyle(
                tr = tr, ink = btn3Color, base = bg, enabled = rollEnabled, active = false,
                inactiveContent = tr?.text ?: btn3Color, disabledContent = dim
            )
            val zipDragStyle = resolveTrButtonStyle(
                tr = tr, ink = btn2Color, base = bg, enabled = rollEnabled, active = false,
                inactiveContent = tr?.text ?: btn2Color, disabledContent = dim
            )
            Column(
                modifier = Modifier.width(96.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DesktopTooltip(
                    text = "Drag all 16 WAV files to DAW or Explorer",
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(dragShape)
                            .border(wavDragStyle.borderWidth, wavDragStyle.border, dragShape)
                            .background(wavDragStyle.fill, dragShape)
                            .platformOutboundFilesDrag(
                                enabled = rollEnabled,
                                label = "16 WAV",
                                prepareFiles = viewModel::stageActiveKitWavFilesForDrag
                            )
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "DRAG 16 WAV",
                            color = wavDragStyle.content,
                            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                DesktopTooltip(
                    text = "Drag full kit .ZIP archive to Desktop or Explorer",
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(dragShape)
                            .border(zipDragStyle.borderWidth, zipDragStyle.border, dragShape)
                            .background(zipDragStyle.fill, dragShape)
                            .platformOutboundWavDrag(
                                enabled = rollEnabled,
                                label = "KIT ZIP",
                                prepareWavFile = viewModel::stageActiveKitZipForDrag
                            )
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "DRAG ZIP",
                            color = zipDragStyle.content,
                            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    } else if (isLandscape) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            WorkspaceActionButton(
                title = actionTitle,
                subtitle = activeGenreLabel,
                color = btn1Color,
                bg = bg,
                enabled = primaryEnabled,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onClick = onPrimary
            )
            WorkspaceActionButton(
                title = rollTitle,
                subtitle = if (isPads && clearArmed) "TAP AGAIN TO WIPE" else rollSubtitle,
                color = if (isPads && clearArmed) accent else btn2Color,
                bg = bg,
                enabled = rollEnabled,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onClick = onRoll
            )
            WorkspaceActionButton(
                title = "EXPORT",
                subtitle = exportSub,
                color = btn3Color,
                bg = bg,
                enabled = rollEnabled,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onClick = onExport
            )
        }
    } else Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        WorkspaceActionButton(
            title = actionTitle,
            subtitle = activeGenreLabel,
            color = btn1Color,
            bg = bg,
            enabled = primaryEnabled,
            modifier = Modifier.weight(1f),
            onClick = onPrimary
        )
        WorkspaceActionButton(
            title = rollTitle,
            subtitle = if (isPads && clearArmed) "TAP AGAIN TO WIPE" else rollSubtitle,
            color = if (isPads && clearArmed) accent else btn2Color,
            bg = bg,
            enabled = rollEnabled,
            modifier = Modifier.weight(1f),
            onClick = onRoll
        )
        WorkspaceActionButton(
            title = "EXPORT",
            subtitle = exportSub,
            color = btn3Color,
            bg = bg,
            enabled = rollEnabled,
            modifier = Modifier.weight(1f),
            onClick = onExport
        )
    }
}

@Composable
private fun WorkspaceActionButton(
    title: String,
    subtitle: String,
    color: Color,
    bg: Color,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    AsciiActionButton(
        title = title,
        subtitle = subtitle,
        fg = color,
        bg = bg,
        modifier = modifier,
        enabled = enabled,
        onClick = onClick
    )
}
