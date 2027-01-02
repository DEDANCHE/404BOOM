package com.dedanche.sp404companion.ui.screens

import com.dedanche.sp404companion.ui.viewmodel.DirectRouting

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.PresetVaultFilter
import com.dedanche.sp404companion.core.usb.*
import com.dedanche.sp404companion.ui.viewmodel.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun pickerSurface(bg: Color, headerBorderBrush: Brush): Modifier {
    val tr = LocalTrManagerSurface.current
    val shape = if (tr != null) RoundedCornerShape(6.dp) else androidx.compose.ui.graphics.RectangleShape
    val border = if (tr != null) BorderStroke(1.dp, tr.border) else BorderStroke(2.dp, headerBorderBrush)
    return Modifier.fillMaxSize()
        .clip(shape)
        .background(tr?.window ?: bg.copy(alpha = .97f), shape)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        .border(border, shape)
        .padding(10.dp)
}

@Composable
fun AsciiScalePickerModal(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    headerBorderBrush: Brush,
    viewModel: RandomPadGeneratorViewModel,
    onDismiss: () -> Unit
) {
    val tr = LocalTrManagerSurface.current
    Box(
        modifier = pickerSurface(bg, headerBorderBrush),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (tr != null) 6.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(if (tr != null) 10.dp else 6.dp)
        ) {
            if (tr != null) {
                DialogHeading("Musical scale", "Choose root tuning scale", onClose = onDismiss)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "+-- SELECT MUSICAL SCALE --+",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "[X]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .clickable { onDismiss() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .panelScroll(rememberScrollState(), tr?.accent ?: accent),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MusicalScale.entries.forEach { scale ->
                    val selected = scale == state.selectedScale
                    if (tr != null) {
                        DialogChoice(
                            label = scale.label,
                            modifier = Modifier.fillMaxWidth(),
                            active = selected
                        ) {
                            viewModel.selectScale(scale)
                            onDismiss()
                        }
                    } else {
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${scale.label.uppercase()}",
                            color = if (selected) contrastOnFill(fg, bg) else fg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (selected) fg else bg)
                                .border(1.dp, dim)
                                .clickable {
                                    viewModel.selectScale(scale)
                                    onDismiss()
                                }
                                .padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AsciiExportBankModal(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    prismColors: List<Color>,
    headerBorderBrush: Brush,
    viewModel: RandomPadGeneratorViewModel,
    onRequestUsbPermission: (UsbSamplerDevice, Char) -> Unit,
    onOpenBatchModal: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val isPrism = prismColors.isNotEmpty()
    val localSd = state.exportTarget == UsbExportTarget.LOCAL_SD_ZIP
    val hasWavSelection = state.exportWavFormats.isNotEmpty()
    Box(
        modifier = pickerSurface(bg, headerBorderBrush),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (state.activeTab) {
                        1 -> "+-- EXPORT 16 808s TO BANK --+"
                        2 -> "+-- EXPORT 16 FM PADS TO BANK --+"
                        3 -> "+-- EXPORT 16 HYB PADS TO BANK --+"
                        4 -> "+-- EXPORT 16 CHIP PADS TO BANK --+"
                        5 -> "+-- EXPORT 16 ADDITIVE PADS TO BANK --+"
                        7 -> "+-- EXPORT 16 LAT PADS TO BANK --+"
                        DrumHitBank.BASS_DRUM.tab -> "+-- EXPORT 16 KICK PADS TO BANK --+"
                        DrumHitBank.SNARE_DRUM.tab -> "+-- EXPORT 16 SNARE PADS TO BANK --+"
                        DrumHitBank.COWBELL.tab -> "+-- EXPORT 16 COWBELL / BELL PADS TO BANK --+"
                        DrumHitBank.HI_HAT.tab -> "+-- EXPORT 16 HI-HAT PADS TO BANK --+"
                        DrumHitBank.HANDCLAP.tab -> "+-- EXPORT 16 HANDCLAP PADS TO BANK --+"
                        ReggaeSkankSynth.TAB -> "+-- EXPORT 16 REGGAE SKANK PADS TO BANK --+"
                        SfxSynth.TAB -> "+-- EXPORT 16 FX1 PADS TO BANK --+"
                        ArcadeSynth.TAB -> "+-- EXPORT 16 8-BIT FX2 PADS TO BANK --+"
                        GlitchSynth.TAB -> "+-- EXPORT 16 GLITCH FX3 PADS TO BANK --+"
                        12 -> "+-- EXPORT 16 PRC PADS TO BANK --+"
                        17 -> "+-- EXPORT 16 AFR PADS TO BANK --+"
                        18 -> "+-- EXPORT 16 ASI PADS TO BANK --+"
                        MalletBarSynth.TAB -> "+-- EXPORT 16 MALLET PADS TO BANK --+"
                        VintageDrumSynth.TAB -> "+-- EXPORT 16 OLD VINTAGE PADS TO BANK --+"
                        20 -> "+-- EXPORT [PADS] BANK ${state.activeCollectorBankIndex + 1} --+"
                        else -> "+-- EXPORT 16 VA PADS TO BANK --+"
                    },
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "[X]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clickable { onDismiss() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            val profile = state.exportTargetProfile
            val isChain = profile.isChain
            val isSp404 = profile == ExportTargetProfile.SP404MK2

            // Harmonized Target Selector (SP-404MKII, Octatrack, Akai MPC, Ableton, Koala/SFZ, REAPER)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, dim)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "EXPORT TARGET:",
                    color = dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                ExportTargetProfile.entries.chunked(3).forEach { rowTargets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowTargets.forEach { target ->
                            val selected = profile == target
                            Text(
                                text = "[${target.shortLabel}]",
                                color = if (selected) contrastOnFill(accent, bg) else fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (selected) accent else bg)
                                    .border(1.dp, if (selected) accent else dim)
                                    .clickable(enabled = !state.isExporting) {
                                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectExportTargetProfile(target)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Target-specific options
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, dim)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isChain) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            SampleChainBuilder.OCTATRACK_SAMPLE_RATE to "44.1 kHz (OT)",
                            SampleChainBuilder.SAMPLE_RATE to "48 kHz (DAW)"
                        ).forEach { (rate, label) ->
                            val active = state.exportChainSampleRate == rate
                            Text(
                                text = if (active) "(*) $label" else "( ) $label",
                                color = if (active) contrastOnFill(accent, bg) else fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (active) accent else bg)
                                    .border(1.dp, if (active) accent else dim)
                                    .clickable(enabled = !state.isExporting) {
                                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setExportChainSampleRate(rate)
                                    }
                                    .padding(vertical = 5.dp)
                            )
                        }
                    }
                    AsciiExportCheckboxRow(
                        checked = state.exportChainIncludeWavs,
                        label = if (state.exportChainIncludeWavs) "INCLUDE 16 WAV SLICES" else "CHAIN ONLY (.WAV + .OT)",
                        tag = "[+WAV]",
                        fg = fg,
                        bg = bg,
                        accent = accent,
                        dim = dim,
                        enabled = !state.isExporting
                    ) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleExportChainIncludeWavs()
                    }
                } else {
                    if (isSp404 && !localSd) {
                        AsciiExportCheckboxRow(
                            checked = state.exportUsb404Banks,
                            label = if (state.exportTarget == UsbExportTarget.SD_IMPORT_DIR) "USB TO SP-404 SD /IMPORT"
                                else "USB 404 BANKS (PRJ %02d)".format(Locale.ROOT, state.targetProject),
                            tag = if (state.usbConnected) "[404 OK]" else "[USB]",
                            fg = fg,
                            bg = bg,
                            accent = accent,
                            dim = dim,
                            enabled = !state.isExporting
                        ) {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleExportUsb404Banks()
                        }
                    }

                    WavBitFormat.exportFormats.forEach { fmt ->
                        val isChecked = fmt in state.exportWavFormats
                        AsciiExportCheckboxRow(
                            checked = isChecked,
                            label = fmt.label,
                            tag = "[WAV]",
                            fg = fg,
                            bg = bg,
                            accent = accent,
                            dim = dim,
                            enabled = !state.isExporting
                        ) {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleExportWavFormat(fmt)
                        }
                    }

                    if (isSp404) {
                        AsciiExportCheckboxRow(
                            checked = state.exportAsZip,
                            label = if (state.exportAsZip) "ZIP ARCHIVE (.ZIP)" else "NO ZIP (RAW WAV FOLDER)",
                            tag = if (state.exportAsZip) "[ZIP]" else "[DIR]",
                            fg = fg,
                            bg = bg,
                            accent = accent,
                            dim = dim,
                            enabled = hasWavSelection && !state.isExporting
                        ) {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleExportAsZip()
                        }
                    }

                    if (state.exportAsZip) {
                        Text(
                            text = "PRESETS IN ZIP:",
                            color = dim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        MultiSamplerFormat.entries.chunked(2).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                row.forEach { fmt ->
                                    val checked = fmt in state.exportSamplerFormats
                                    Text(
                                        text = "${if (checked) "[x]" else "[ ]"} ${fmt.label}",
                                        color = if (checked) contrastOnFill(accent, bg) else fg,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .weight(1f)
                                            .background(if (checked) accent else bg)
                                            .border(1.dp, if (checked) accent else dim)
                                            .clickable(enabled = !state.isExporting) {
                                                if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.toggleExportSamplerFormat(fmt)
                                            }
                                            .padding(horizontal = 6.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                AsciiExportCheckboxRow(
                    checked = state.exportStereo,
                    label = if (state.exportStereo) "STEREO (ALL ENGINES)" else "MONO (1CH)",
                    tag = if (state.exportStereo) "[STR]" else "[MNO]",
                    fg = fg,
                    bg = bg,
                    accent = accent,
                    dim = dim,
                    enabled = !state.isExporting
                ) {
                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.toggleExportStereo()
                }
            }

            if (!isChain && hasWavSelection && !state.exportAsZip) {
                Text(
                    text = "ON THE SD CARD, OPEN OR CREATE IMPORT, THEN TAP USE THIS FOLDER.",
                    color = dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }

            val exportTab = viewModel.resolveExportTab(state)
            val exportState = if (exportTab == state.activeTab) state else state.copy(activeTab = exportTab)
            val estSummary = remember(
                exportState.activePads,
                exportState.exportWavFormats,
                exportState.exportStereo,
                exportState.exportAsZip,
                exportState.lastExportBank,
                hasWavSelection
            ) {
                val estBytes = exportState.estimatedExportBytes()
                val estMb = estBytes / (1024.0 * 1024.0)
                val padCount = exportState.activePads.count { !it.isEmptyCollectorSlot() && it.kitPad.pcm.isNotEmpty() }
                val normFormats = WavBitFormat.normalizeExports(exportState.exportWavFormats)
                val fmtTag = normFormats.joinToString("+") {
                    when (it) {
                        WavBitFormat.PCM_16BIT -> "16b"
                        WavBitFormat.PCM_24BIT -> "24b/96k"
                        else -> "32f/96k"
                    }
                }.ifEmpty { "USB" }
                val chTag = if (exportState.exportStereo) "STEREO" else "MONO"
                val pkgTag = if (!hasWavSelection) "USB" else if (exportState.exportAsZip) "ZIP" else "DIR"
                val lastTag = exportState.lastExportBank?.let { " • LAST:[$it]" } ?: ""
                if (estBytes == 0L) {
                    val modeTag = if (localSd) "SD .ZIP" else "USB .SMP"
                    "EST: %s • %s • %dP%s".format(Locale.ROOT, modeTag, chTag, padCount, lastTag)
                } else {
                    "EST: ~%.2f MB • %s • %s • %s • %dP%s".format(Locale.ROOT, estMb, fmtTag, chTag, pkgTag, padCount, lastTag)
                }
            }
            Text(
                text = estSummary,
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "SELECT TARGET BANK (A..J):",
                color = dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )

            val padCount = exportState.activePads.count { !it.isEmptyCollectorSlot() && it.kitPad.pcm.isNotEmpty() }
            val hasProtectedCollectorPads = exportTab == 20 &&
                exportState.activePads.any { it.collectorRecovery != null || it.collectorMemoryDeferred }
            val canExportNow = padCount > 0 && !hasProtectedCollectorPads &&
                (isChain || (!localSd && isSp404 && state.exportUsb404Banks) || state.exportWavFormats.isNotEmpty()) && !state.isExporting
            var directSlots by remember(state.targetProject) { mutableStateOf<DirectRouting?>(null) }
            var armedUsbBank by remember(directSlots, state.exportTarget, state.targetProject, exportState.activePads, state.exportUsb404Banks, profile) { mutableStateOf<Char?>(null) }
            if (isSp404 && state.exportUsb404Banks && state.exportTarget == UsbExportTarget.DIRECT_BANK) {
                UsbPadSelection(viewModel.storage, exportState, null, directSlots) {
                    directSlots = it
                    armedUsbBank = null
                }
            }
            ExportTailHint(exportState, directSlots?.takeIf {
                isSp404 && !localSd && state.exportUsb404Banks && state.exportTarget == UsbExportTarget.DIRECT_BANK &&
                    state.exportWavFormats.isEmpty() && !it.isStale(exportState, null)
            }?.destinations?.keys)
            LaunchedEffect(armedUsbBank) {
                if (armedUsbBank != null) {
                    kotlinx.coroutines.delay(3000L)
                    armedUsbBank = null
                }
            }
            val triggerBankExport: (Char, Boolean) -> Unit = { bank, recordBank ->
                if (isChain) {
                    if (recordBank) viewModel.recordLastExportBank(bank)
                    onDismiss()
                    viewModel.requestSampleChainExport(bank)
                } else {
                    val doUsb = isSp404 && !localSd && state.exportUsb404Banks
                    if (doUsb && armedUsbBank != bank) {
                        armedUsbBank = bank
                    } else {
                        armedUsbBank = null
                        if (recordBank) viewModel.recordLastExportBank(bank)
                        onDismiss()
                        val doWav = hasWavSelection
                        viewModel.requestKitExport(
                            bank,
                            exportUsb = doUsb,
                            exportFile = doWav,
                            directSlots = directSlots?.takeIf { isSp404 && state.exportUsb404Banks && state.exportTarget == UsbExportTarget.DIRECT_BANK }
                        ) { device ->
                            onRequestUsbPermission(device, bank)
                        }
                    }
                }
            }

            val boundBank = directSlots?.scannedBank?.takeIf {
                state.exportUsb404Banks && state.exportTarget == UsbExportTarget.DIRECT_BANK
            }
            val banks = SP404_BANKS
            banks.chunked(5).forEachIndexed { rIdx, rowBanks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowBanks.forEachIndexed { cIdx, bank ->
                        val bIdx = rIdx * 5 + cIdx
                        val isLastBank = state.lastExportBank == bank
                        val isArmed = armedUsbBank == bank
                        val bankEnabled = canExportNow && (boundBank == null || bank == boundBank) &&
                            (!(!localSd && state.exportUsb404Banks) || state.exportTarget != UsbExportTarget.DIRECT_BANK ||
                                directSlots?.isStale(exportState, bank) != true)
                        val bankColor = when {
                            !bankEnabled -> dim
                            isArmed || isLastBank -> accent
                            isPrism -> prismColors[bIdx % prismColors.size]
                            else -> fg
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .background(if (isArmed) accent else Color.Transparent)
                                .border(if ((isLastBank || isArmed) && canExportNow) 2.dp else 1.dp, bankColor)
                                .clickable(enabled = bankEnabled) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    triggerBankExport(bank, exportTab != 20)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when {
                                    isArmed -> "[$bank?]"
                                    isLastBank -> "[$bank*]"
                                    else -> "[$bank]"
                                },
                                color = if (isArmed) contrastOnFill(accent, bg) else bankColor,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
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
            val canQueue = !state.isExporting && padCount > 0 && !hasProtectedCollectorPads
            banks.chunked(5).forEach { rowBanks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowBanks.forEach { bank ->
                        val queued = state.batchQueue.containsKey(bank)
                        val queueBorder = if (!canQueue) dim else accent
                        Text(
                            text = if (queued) "[*$bank]" else "[+$bank]",
                            color = if (!canQueue) dim else if (queued) contrastOnFill(accent, bg) else accent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier
                                .weight(1f)
                                .background(if (queued && canQueue) accent else bg)
                                .border(1.dp, queueBorder)
                                .clickable(enabled = canQueue) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.queueActiveKitToBank(bank)
                                }
                                .padding(horizontal = 4.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            val defaultTargetBank = boundBank ?: if (exportTab == 20) {
                ('A' + state.activeCollectorBankIndex.coerceIn(0, 9))
            } else {
                state.lastExportBank ?: 'A'
            }
            val defaultCta = when {
                armedUsbBank == defaultTargetBank -> "[ CONFIRM USB BANK $defaultTargetBank? ]"
                isChain -> "[ EXPORT OCTA CHAIN (BANK $defaultTargetBank) ]"
                !isSp404 -> "[ EXPORT ${profile.shortLabel} (BANK $defaultTargetBank) ]"
                else -> "[ EXPORT NOW (BANK $defaultTargetBank) ]"
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = defaultCta,
                color = if (canExportNow) contrastOnFill(accent, bg) else dim,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(if (canExportNow) accent else bg)
                    .then(if (canExportNow) Modifier else Modifier.border(1.dp, dim))
                    .clickable(enabled = canExportNow) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        triggerBankExport(defaultTargetBank, exportTab != 20)
                    }
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.batchQueue.isNotEmpty()) {
                    Text(
                        text = "[ OPEN QUEUE (${state.batchQueue.size}) ]",
                        color = contrastOnFill(accent, bg),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(accent)
                            .clickable {
                                onDismiss()
                                onOpenBatchModal()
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
                        .clickable { onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                )
            }
        }
    }
}
