package com.dedanche.sp404companion.ui.screens

import com.dedanche.sp404companion.ui.viewmodel.DirectRouting

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.usb.ExportTargetProfile
import com.dedanche.sp404companion.core.usb.MultiSamplerFormat
import com.dedanche.sp404companion.core.usb.SampleChainBuilder
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.ui.viewmodel.*
import java.util.Locale

val desktopThemes = AsciiTheme.entries.filterNot { it == AsciiTheme.PRISM }

fun AsciiTheme.desktopTheme() = if (this == AsciiTheme.PRISM) AsciiTheme.STUDIO_EMBER else this

fun AsciiTheme.restoredDesktopTheme(revision: Int): AsciiTheme = when {
    revision < AsciiTheme.CURRENT_DESKTOP_THEME_REVISION &&
        (this == AsciiTheme.PRISM || this == AsciiTheme.TR8S_MACHINE) -> AsciiTheme.STUDIO_EMBER
    else -> desktopTheme()
}

fun AsciiTheme.cycleDesktopTheme(reverse: Boolean): AsciiTheme {
    val index = desktopThemes.indexOf(desktopTheme())
    return desktopThemes[(index + if (reverse) desktopThemes.size - 1 else 1) % desktopThemes.size]
}

private val DefaultTrSurface = TrManagerSurface(
    window = Color(AsciiTheme.STUDIO_EMBER.bgHex),
    panel = Color(AsciiTheme.STUDIO_EMBER.panelHex),
    panelHigh = Color(AsciiTheme.STUDIO_EMBER.panelHighHex),
    panelLow = Color(AsciiTheme.STUDIO_EMBER.panelLowHex),
    header = Color(AsciiTheme.STUDIO_EMBER.headerHex),
    control = Color(AsciiTheme.STUDIO_EMBER.controlHex),
    controlHover = Color(AsciiTheme.STUDIO_EMBER.controlHoverHex),
    controlPress = Color(AsciiTheme.STUDIO_EMBER.controlPressHex),
    border = Color(AsciiTheme.STUDIO_EMBER.borderHex),
    text = Color(AsciiTheme.STUDIO_EMBER.fgHex),
    muted = Color(AsciiTheme.STUDIO_EMBER.dimHex),
    accent = Color(AsciiTheme.STUDIO_EMBER.accentHex),
    accentHover = Color(AsciiTheme.STUDIO_EMBER.accentHoverHex),
    accentDark = Color(AsciiTheme.STUDIO_EMBER.accentDarkHex),
    signal = Color(AsciiTheme.STUDIO_EMBER.signalHex),
    screen = Color(AsciiTheme.STUDIO_EMBER.screenHex)
)

@Composable
internal fun DialogChoice(
    label: String, modifier: Modifier = Modifier, active: Boolean = false,
    enabled: Boolean = true, primary: Boolean = false, onClick: () -> Unit
) {
    val tr = LocalTrManagerSurface.current ?: DefaultTrSurface
    val shape = RoundedCornerShape(6.dp)
    val style = resolveTrButtonStyle(
        tr = tr,
        ink = tr.accent,
        base = tr.panel,
        enabled = enabled,
        active = active,
        primary = primary,
        inactiveContent = tr.text,
        disabledContent = tr.muted.copy(alpha = 0.65f)
    )
    Box(
        modifier.clip(shape).background(style.fill)
            .border(style.borderWidth, style.border, shape)
            .semantics { selected = active }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp).padding(horizontal = 8.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = style.content, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun DialogHeading(title: String, detail: String = "", onClose: (() -> Unit)? = null) {
    val tr = LocalTrManagerSurface.current ?: DefaultTrSurface
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(4.dp, 24.dp).clip(RoundedCornerShape(2.dp)).background(tr.accent))
        Spacer(Modifier.width(10.dp))
        Text(title, Modifier.weight(1f), color = tr.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (detail.isNotBlank()) {
            Text(detail, color = tr.muted, fontSize = 12.sp)
        }
        if (onClose != null) {
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(tr.control)
                    .border(1.dp, tr.border, RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Text("×", color = tr.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun DesktopKitExport(
    state: GeneratorUiState,
    viewModel: RandomPadGeneratorViewModel,
    onOpenBatch: () -> Unit,
    onDismiss: () -> Unit
) {
    val tr = LocalTrManagerSurface.current ?: DefaultTrSurface
    val exportTab = viewModel.resolveExportTab(state)
    val exportState = if (exportTab == state.activeTab) state else state.copy(activeTab = exportTab)
    val hasProtectedCollectorPads = exportTab == 20 &&
        exportState.activePads.any { it.collectorRecovery != null || it.collectorMemoryDeferred }
    val profile = state.exportTargetProfile
    val isChain = profile.isChain
    val isSp404 = profile == ExportTargetProfile.SP404MK2
    var usb by remember(exportTab) { mutableStateOf(false) }
    val direct = isSp404 && usb && state.exportTarget != UsbExportTarget.LOCAL_SD_ZIP
    val ready = !state.isExporting && (direct || isChain || state.exportWavFormats.isNotEmpty()) && !hasProtectedCollectorPads
    val pads = exportState.activePads.count { !it.isEmptyCollectorSlot() && it.kitPad.pcm.isNotEmpty() }
    val size = remember(exportState.activePads, state.exportWavFormats, state.exportStereo, state.exportAsZip, profile, state.exportChainSampleRate, state.exportChainIncludeWavs) {
        val bytes = if (isChain) {
            val maxFrames = exportState.activePads
                .filter { !it.isEmptyCollectorSlot() && it.kitPad.pcm.isNotEmpty() }
                .maxOfOrNull { it.kitPad.pcm.size.toLong() } ?: 0L
            val rateRatio = state.exportChainSampleRate.toDouble() / SampleChainBuilder.SAMPLE_RATE.toDouble()
            val ch = if (state.exportStereo) 2L else 1L
            val chainBytes = (maxFrames * rateRatio * SampleChainBuilder.SLICE_COUNT * ch * 2L).toLong()
            val extraBytes = if (state.exportChainIncludeWavs) {
                (exportState.activePads
                    .filter { !it.isEmptyCollectorSlot() && it.kitPad.pcm.isNotEmpty() }
                    .sumOf { it.kitPad.pcm.size.toLong() } * rateRatio * ch * 2L).toLong()
            } else 0L
            chainBytes + extraBytes
        } else {
            exportState.estimatedExportBytes()
        }
        String.format(Locale.ROOT, "%.2f MiB", bytes / 1048576.0)
    }
    var bank by remember(exportTab, state.activeCollectorBankIndex) {
        mutableStateOf(if (exportTab == 20) 'A' + state.activeCollectorBankIndex.coerceIn(0, 9)
            else state.lastExportBank ?: 'A')
    }
    val queued = state.batchQueue.containsKey(bank)
    var directSlots by remember(state.targetProject) { mutableStateOf<DirectRouting?>(null) }
    val exportShape = RoundedCornerShape(6.dp)
    val presetCount = state.exportSamplerFormats.size
    val ctaLabel = when {
        isChain -> {
            val rateTag = if (state.exportChainSampleRate == SampleChainBuilder.OCTATRACK_SAMPLE_RATE) "44.1k" else "48k"
            "Export Octatrack Chain ($rateTag) · $bank"
        }
        direct -> "Send USB · ${state.exportTarget.label} · $bank"
        !isSp404 -> "Export ${profile.label} (.${profile.presetFormat?.extension ?: "zip"}) · $bank"
        !state.exportAsZip -> "Export bank $bank · WAV folder"
        presetCount == 1 -> "Export bank $bank · ${state.exportSamplerFormats.first().shortLabel} ZIP"
        presetCount == MultiSamplerFormat.entries.size -> "Export bank $bank · SP-404 + ALL ZIP"
        presetCount > 1 -> "Export bank $bank · ZIP (+$presetCount presets)"
        else -> "Export bank $bank · SP-404 ZIP"
    }
    Column(
        Modifier.fillMaxSize()
            .clip(exportShape)
            .background(tr.window, exportShape)
            .border(1.dp, tr.border, exportShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DialogHeading("Export kit", "$pads / 16 pads   •   ~$size", onClose = onDismiss)
        Column(
            Modifier.weight(1f).fillMaxWidth().panelScroll(rememberScrollState(), tr.accent).padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("EXPORT TARGET", color = tr.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            ExportTargetProfile.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { target ->
                        DialogChoice(
                            label = target.label,
                            modifier = Modifier.weight(1f),
                            active = profile == target,
                            enabled = !state.isExporting
                        ) {
                            if (target != ExportTargetProfile.SP404MK2) usb = false
                            viewModel.selectExportTargetProfile(target)
                        }
                    }
                }
            }

            if (isChain) {
                Text("SAMPLE CHAIN FORMAT", color = tr.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        SampleChainBuilder.OCTATRACK_SAMPLE_RATE to "44.1 kHz (Octatrack)",
                        SampleChainBuilder.SAMPLE_RATE to "48 kHz (DAW / SP-404)"
                    ).forEach { (rate, label) ->
                        DialogChoice(
                            label = label,
                            modifier = Modifier.weight(1f),
                            active = state.exportChainSampleRate == rate,
                            enabled = !state.isExporting
                        ) {
                            viewModel.setExportChainSampleRate(rate)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Mono", "Stereo").forEachIndexed { index, label ->
                        val active = state.exportStereo == (index == 1)
                        DialogChoice(label, Modifier.weight(1f), active, !state.isExporting) {
                            if (!active) viewModel.toggleExportStereo()
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogChoice(
                        label = "Chain only (.wav + .ot)",
                        modifier = Modifier.weight(1f),
                        active = !state.exportChainIncludeWavs,
                        enabled = !state.isExporting
                    ) {
                        if (state.exportChainIncludeWavs) viewModel.toggleExportChainIncludeWavs()
                    }
                    DialogChoice(
                        label = "Chain + 16 WAVs",
                        modifier = Modifier.weight(1f),
                        active = state.exportChainIncludeWavs,
                        enabled = !state.isExporting
                    ) {
                        if (!state.exportChainIncludeWavs) viewModel.toggleExportChainIncludeWavs()
                    }
                }
                Text(
                    "16 equidistant slices with embedded RIFF cue/LIST markers + 832-byte Elektron Octatrack .ot sidecar.",
                    color = tr.muted,
                    fontSize = 12.sp
                )
            } else {
                Text("WAV FORMAT", color = tr.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WavBitFormat.exportFormats.forEach { format ->
                        val checked = format in state.exportWavFormats
                        DialogChoice((if (checked) "✓  " else "") + format.label,
                            Modifier.weight(1f), checked, !state.isExporting) {
                            viewModel.toggleExportWavFormat(format)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Mono", "Stereo").forEachIndexed { index, label ->
                        val active = state.exportStereo == (index == 1)
                        DialogChoice(label, Modifier.weight(1f), active, !state.isExporting) {
                            if (!active) viewModel.toggleExportStereo()
                        }
                    }
                }
                ExportTailHint(exportState, directSlots?.takeIf {
                    direct && state.exportTarget == UsbExportTarget.DIRECT_BANK && !it.isStale(exportState, bank)
                }?.destinations?.keys)

                if (isSp404) {
                    Text("DESTINATION", color = tr.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ZIP archive", "WAV folder").forEachIndexed { index, label ->
                            val active = !direct && state.exportAsZip == (index == 0)
                            DialogChoice(label, Modifier.weight(1f), active, !state.isExporting) {
                                usb = false
                                if (state.exportAsZip != (index == 0)) viewModel.toggleExportAsZip()
                            }
                        }
                    }
                    if (!viewModel.localFileExportOnly) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (mode in listOf(UsbExportTarget.DIRECT_BANK, UsbExportTarget.SD_IMPORT_DIR)) {
                                DialogChoice(if (mode == UsbExportTarget.DIRECT_BANK) "USB · SP-404MKII" else "USB · SD /IMPORT",
                                    Modifier.weight(1f), direct && state.exportTarget == mode, !state.isExporting) {
                                    viewModel.updateOptions(exportTarget = mode)
                                    usb = true
                                }
                            }
                        }
                    }
                    if (direct && state.exportTarget == UsbExportTarget.DIRECT_BANK) {
                        UsbPadSelection(viewModel.storage, exportState, bank, directSlots) { directSlots = it }
                        val snapshot = state.hardwareInspectResults
                        val caption = if (bank == state.hardwareInspectBank && snapshot.size == 16) {
                            val occupied = snapshot.mapIndexedNotNull { i, pad -> if (pad.isEmpty) null else i + 1 }
                            if (occupied.isEmpty()) "Last scan • all empty" else "Last scan • used " + occupied.joinToString(", ")
                        } else "Read pad occupancy"
                        DialogChoice("Scan $bank  ·  $caption", Modifier.fillMaxWidth(), enabled = !state.isExporting) {
                            viewModel.scanHardwareBank(bank) { /* Windows uses COM access directly. */ }
                        }
                    }
                }

                if (!direct && state.exportAsZip) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("PRESETS IN ZIP", color = tr.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DialogChoice(
                                label = "All",
                                modifier = Modifier.width(56.dp),
                                active = presetCount == MultiSamplerFormat.entries.size,
                                enabled = !state.isExporting
                            ) {
                                viewModel.setExportSamplerFormats(MultiSamplerFormat.ALL)
                            }
                            DialogChoice(
                                label = "None",
                                modifier = Modifier.width(64.dp),
                                active = presetCount == 0,
                                enabled = !state.isExporting
                            ) {
                                viewModel.setExportSamplerFormats(emptySet())
                            }
                        }
                    }
                    MultiSamplerFormat.entries.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { fmt ->
                                val checked = fmt in state.exportSamplerFormats
                                DialogChoice(
                                    label = (if (checked) "✓  " else "") + "${fmt.label} (.${fmt.shortLabel.lowercase(Locale.ROOT)})",
                                    modifier = Modifier.weight(1f),
                                    active = checked,
                                    enabled = !state.isExporting
                                ) {
                                    viewModel.toggleExportSamplerFormat(fmt)
                                }
                            }
                        }
                    }
                }

                Text(
                    if (direct && state.exportTarget == UsbExportTarget.DIRECT_BANK)
                        "Project ${state.targetProject} · 48 kHz · empty destination pads only. Close other sampler apps."
                    else if (direct) "Send WAV files to the sampler SD card via USB."
                    else if (!state.exportAsZip) "Choose a folder on your PC or the IMPORT folder on your SD card."
                    else if (presetCount == 0) "WAV files + README.txt only (no sampler preset)."
                    else "Includes WAVs + selected presets with pad names & choke groups mapped.",
                    color = tr.muted,
                    fontSize = 12.sp
                )
            }

            Text("TARGET BANK", color = tr.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            SP404_BANKS.chunked(5).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { letter ->
                        val suffix = if (letter in state.batchQueue) " •" else ""
                        DialogChoice("$letter$suffix", Modifier.weight(1f), bank == letter, !state.isExporting) {
                            bank = letter
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogChoice(if (queued) "Replace queued bank $bank" else "Queue bank $bank",
                    Modifier.weight(1f), enabled = !state.isExporting && pads > 0 && !hasProtectedCollectorPads) {
                    viewModel.queueActiveKitToBank(bank)
                }
                DialogChoice("Open queue (${state.batchQueue.size})", Modifier.weight(1f),
                    enabled = state.batchQueue.isNotEmpty() && !state.isExporting) {
                    onDismiss()
                    onOpenBatch()
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DialogChoice("Cancel", Modifier.weight(1f), onClick = onDismiss)
            DialogChoice(
                ctaLabel,
                Modifier.weight(2f),
                enabled = ready && pads > 0 &&
                    (!direct || state.exportTarget != UsbExportTarget.DIRECT_BANK ||
                        directSlots?.isStale(exportState, bank) != true),
                primary = true
            ) {
                if (exportTab != 20) viewModel.recordLastExportBank(bank)
                onDismiss()
                if (isChain) {
                    viewModel.requestSampleChainExport(bank)
                } else {
                    viewModel.requestKitExport(bank, exportUsb = direct, exportFile = !direct, directSlots = directSlots) {
                        viewModel.finishKitUsbPermission(bank, null)
                        viewModel.notifyUsbPermissionDenied("USB PORT CHANGED • RECONNECT ONE SP-404MKII")
                    }
                }
            }
        }
    }
}
