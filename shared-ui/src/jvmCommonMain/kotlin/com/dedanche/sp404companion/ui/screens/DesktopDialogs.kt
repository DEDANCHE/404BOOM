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
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.ui.viewmodel.*
import java.util.Locale

val desktopThemes = AsciiTheme.entries.filterNot { it == AsciiTheme.PRISM }

fun AsciiTheme.desktopTheme() = if (this == AsciiTheme.PRISM) AsciiTheme.TR8S_MACHINE else this

fun AsciiTheme.cycleDesktopTheme(reverse: Boolean): AsciiTheme {
    val index = desktopThemes.indexOf(desktopTheme())
    return desktopThemes[(index + if (reverse) desktopThemes.size - 1 else 1) % desktopThemes.size]
}

private val DefaultTrSurface = TrManagerSurface(
    window = Color(0xFF141619),
    panel = Color(0xFF1E2227),
    panelHigh = Color(0xFF282D34),
    panelLow = Color(0xFF101214),
    header = Color(0xFF1A1E22),
    control = Color(0xFF2A3038),
    controlHover = Color(0xFF353C46),
    controlPress = Color(0xFF1D2126),
    border = Color(0xFF3C444F),
    text = Color(0xFFE6EAEE),
    muted = Color(0xFF98A2AD),
    accent = Color(0xFFF04424),
    accentHover = Color(0xFFFF5C3D),
    accentDark = Color(0xFF9E2B15),
    signal = Color(0xFF4ADE80),
    screen = Color(0xFF0A0C0E)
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
            .heightIn(min = 38.dp).padding(horizontal = 6.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = style.content, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun DialogHeading(title: String, detail: String) {
    val tr = LocalTrManagerSurface.current ?: DefaultTrSurface
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(4.dp, 24.dp).background(tr.accent))
        Spacer(Modifier.width(10.dp))
        Text(title, Modifier.weight(1f), color = tr.text, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Text(detail, color = tr.muted, fontSize = 12.sp)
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
    var usb by remember(exportTab) { mutableStateOf(false) }
    val direct = usb && state.exportTarget != UsbExportTarget.LOCAL_SD_ZIP
    val ready = !state.isExporting && (direct || state.exportWavFormats.isNotEmpty()) && !hasProtectedCollectorPads
    val pads = exportState.activePads.count { !it.isEmptyCollectorSlot() && it.kitPad.pcm.isNotEmpty() }
    val size = remember(exportState.activePads, state.exportWavFormats, state.exportStereo, state.exportAsZip) {
        String.format(Locale.ROOT, "%.2f MiB", exportState.estimatedExportBytes() / 1048576.0)
    }
    var bank by remember(exportTab, state.activeCollectorBankIndex) {
        mutableStateOf(if (exportTab == 20) 'A' + state.activeCollectorBankIndex.coerceIn(0, 9)
            else state.lastExportBank ?: 'A')
    }
    val queued = state.batchQueue.containsKey(bank)
    var directSlots by remember(state.targetProject) { mutableStateOf<DirectRouting?>(null) }
    val exportShape = RoundedCornerShape(6.dp)
    Column(
        Modifier.fillMaxSize()
            .clip(exportShape)
            .background(tr.window, exportShape)
            .border(1.dp, tr.border, exportShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DialogHeading("Export kit", "$pads / 16 pads   •   ~$size")
        Column(
            Modifier.weight(1f).fillMaxWidth().panelScroll(rememberScrollState(), tr.accent).padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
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
            Text(if (direct && state.exportTarget == UsbExportTarget.DIRECT_BANK)
                "Project ${state.targetProject} · 48 kHz · empty destination pads only. Close other sampler apps."
                else if (direct) "Send WAV files to the sampler SD card via USB."
                else if (state.exportAsZip) "Choose a ZIP filename in the next window."
                else "Choose a folder on your PC or the IMPORT folder on your SD card.",
                color = tr.muted, fontSize = 13.sp)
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
            DialogChoice("Sample Chain (.WAV + .OT)", Modifier.fillMaxWidth(),
                enabled = !state.isExporting && pads > 0 && !hasProtectedCollectorPads) {
                onDismiss()
                viewModel.requestSampleChainExport(bank)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DialogChoice("Cancel", Modifier.weight(1f), onClick = onDismiss)
            DialogChoice(if (direct) "Send USB · ${state.exportTarget.label} · $bank"
                else "Export bank $bank  ·  " + if (state.exportAsZip) "ZIP" else "WAV folder",
                Modifier.weight(2f), enabled = ready && pads > 0 &&
                    (!direct || state.exportTarget != UsbExportTarget.DIRECT_BANK ||
                        directSlots?.isStale(exportState, bank) != true), primary = true) {
                if (exportTab != 20) viewModel.recordLastExportBank(bank)
                onDismiss()
                viewModel.requestKitExport(bank, exportUsb = direct, exportFile = !direct, directSlots = directSlots) {
                    viewModel.finishKitUsbPermission(bank, null)
                    viewModel.notifyUsbPermissionDenied("USB PORT CHANGED • RECONNECT ONE SP-404MKII")
                }
            }
        }
    }
}
