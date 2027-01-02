package com.dedanche.sp404companion.ui.screens

import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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

private val HARDWARE_CC_PRESETS = listOf(0, 32, 64, 96, 127)

@Composable
fun AsciiOptionsTab(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    accent: Color,
    dim: Color,
    prismColors: List<Color>,
    viewModel: RandomPadGeneratorViewModel,
    onLaunchSmpBankPull: () -> Unit = {},
    onRequestHardwareScanUsbPermission: (UsbSamplerDevice, Char) -> Unit = { _, _ -> },
    onClose: (() -> Unit)? = null
) {
    val previewPerformance by viewModel.previewPerformance.collectAsState()
    val tr = LocalTrManagerSurface.current
    var selectedMidiPort by remember { mutableStateOf(if (isDesktopPlatform) viewModel.selectedMidiOutputPortName() else null) }
    var section by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().background(tr?.window ?: Color.Transparent)) {
        if (isDesktopPlatform) {
            DialogHeading("Options", "Changes are saved automatically", onClose = onClose)
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Kit & export", "Audio", "MIDI & SD", "Appearance").forEachIndexed { index, name ->
                    DialogChoice(name, Modifier.weight(1f), active = section == index) { section = index }
                }
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f)
                .panelScroll(key(section) { rememberScrollState() }, accent)
                .padding(end = if (isDesktopPlatform) 10.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isDesktopPlatform || section == 0) {
                OptionRow(
                    label = "EXPORT MODE",
                    value = when {
                        !viewModel.localFileExportOnly -> "[${state.exportTarget.label}]"
                        state.exportAsZip -> "[ZIP ARCHIVE]"
                        else -> "[WAV FOLDER]"
                    },
                    fg = fg,
                    valueColor = accent,
                    dim = dim
                ) {
                    if (viewModel.localFileExportOnly) {
                        viewModel.toggleExportAsZip()
                    } else {
                        val modes = UsbExportTarget.entries
                        val next = modes[(modes.indexOf(state.exportTarget) + 1) % modes.size]
                        viewModel.updateOptions(exportTarget = next)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().border(1.dp, dim).padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("TARGET PROJECT", color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "[-]", color = accent, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.border(1.dp, dim).clickable {
                                val prevProj = if (state.targetProject <= 1) 16 else state.targetProject - 1
                                viewModel.updateOptions(targetProject = prevProj)
                            }.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                        Text(
                            "[PROJECT %02d]".format(Locale.ROOT, state.targetProject),
                            color = accent, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold
                        )
                        Text(
                            "[+]", color = accent, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.border(1.dp, dim).clickable {
                                val nextProj = if (state.targetProject >= 16) 1 else state.targetProject + 1
                                viewModel.updateOptions(targetProject = nextProj)
                            }.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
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
            }
            if (!viewModel.localFileExportOnly && (!isDesktopPlatform || section == 0)) {
                OptionRow(
                    label = "BUS FX ROUTING",
                    value = "[${state.busFxMode.label}]",
                    fg = if (state.isExporting) dim else fg,
                    valueColor = if (state.isExporting) dim else accent,
                    dim = dim
                ) {
                    if (!state.isExporting) {
                        val modes = BusFxRoutingMode.entries
                        val next = modes[(modes.indexOf(state.busFxMode) + 1) % modes.size]
                        viewModel.updateOptions(busFxMode = next)
                    }
                }
            }
            if (!isDesktopPlatform || section == 2) {

                if (isDesktopPlatform) {
                    OptionRow("MIDI OUT PORT", selectedMidiPort ?: "AUTO", fg, fg, dim) {
                        val options = listOf<String?>(null) + viewModel.listMidiOutputPorts()
                        selectedMidiPort = options[(options.indexOf(selectedMidiPort) + 1) % options.size]
                        viewModel.selectMidiOutputPort(selectedMidiPort)
                    }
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

                // Hardware SP-404MKII Live Companion: Bus FX CCs, Bank Volume, Ch16 Chromatic & Bank Scan
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isDesktopPlatform) "SP-404MKII  /  USB, MIDI & SD" else "+-- 404MKII HARDWARE LIVE MIDI & INSPECTOR --+",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val midiReady = viewModel.isHardwareMidiReady()
                    val midiFg = if (midiReady) fg else dim.copy(alpha = 0.5f)
                    val midiAccent = if (midiReady) accent else dim.copy(alpha = 0.5f)
                    val volBankIdx = state.midiLiveTarget.bankIndex ?: (state.hardwareInspectBank - 'A').coerceIn(0, 9)
                    val volBankChar = 'A' + volBankIdx
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val bus1Style = resolveTrButtonStyle(tr, accent, bg, midiReady, state.hardwareBus1FxOn, inactiveContent = midiFg, disabledContent = midiFg)
                        Text(
                            text = if (state.hardwareBus1FxOn) "[BUS1:ON]" else "[BUS1:BYP]",
                            color = bus1Style.content,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .weight(1f)
                                .background(bus1Style.fill)
                                .border(bus1Style.borderWidth, bus1Style.border)
                                .clickable(enabled = midiReady) { viewModel.toggleHardwareBusFx(Sp404FxBus.BUS_1) }
                                .padding(vertical = 6.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        val bus2Style = resolveTrButtonStyle(tr, accent, bg, midiReady, state.hardwareBus2FxOn, inactiveContent = midiFg, disabledContent = midiFg)
                        Text(
                            text = if (state.hardwareBus2FxOn) "[BUS2:ON]" else "[BUS2:BYP]",
                            color = bus2Style.content,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .weight(1f)
                                .background(bus2Style.fill)
                                .border(bus2Style.borderWidth, bus2Style.border)
                                .clickable(enabled = midiReady) { viewModel.toggleHardwareBusFx(Sp404FxBus.BUS_2) }
                                .padding(vertical = 6.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Text(
                            text = "[VOL $volBankChar:${state.hardwareBankVolume}]",
                            color = midiFg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .border(1.dp, midiFg)
                                .clickable(enabled = midiReady) {
                                    val levels = listOf(40, 75, 100, 127)
                                    val cur = levels.indexOfFirst { it >= state.hardwareBankVolume }
                                    val next = levels[(cur + 1) % levels.size]
                                    viewModel.setHardwareBankVolume(volBankIdx, next)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                        Text(
                            text = "[CH16:${Sub808Synth.noteName(state.rootNote)}]",
                            color = midiAccent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .border(1.dp, dim)
                                .clickable(enabled = midiReady) { viewModel.triggerChromaticNote(state.rootNote) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    var fxCtrlIdx by remember { mutableIntStateOf(1) }
                    var fxBusSel by remember { mutableStateOf(Sp404FxBus.BUS_1) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (fxBusSel == Sp404FxBus.BUS_1) "[B1]" else "[B2]",
                            color = midiAccent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .border(1.dp, dim)
                                .clickable(enabled = midiReady) { fxBusSel = if (fxBusSel == Sp404FxBus.BUS_1) Sp404FxBus.BUS_2 else Sp404FxBus.BUS_1 }
                                .padding(horizontal = 6.dp, vertical = 5.dp)
                        )
                        Text(
                            text = "[CTRL$fxCtrlIdx]",
                            color = midiFg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .border(1.dp, dim)
                                .clickable(enabled = midiReady) { fxCtrlIdx = if (fxCtrlIdx >= 6) 1 else fxCtrlIdx + 1 }
                                .padding(horizontal = 6.dp, vertical = 5.dp)
                        )
                        HARDWARE_CC_PRESETS.forEach { v ->
                            Text(
                                text = "[$v]",
                                color = midiAccent,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, dim)
                                    .clickable(enabled = midiReady) { viewModel.sendHardwareBusFxParam(fxBusSel, fxCtrlIdx, v) }
                                    .padding(vertical = 5.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                    val inspectBank = state.hardwareInspectBank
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
                                    viewModel.selectHardwareInspectBank(next)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                        if (!viewModel.localFileExportOnly) {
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
                        }
                        Text(
                            text = "[PULL .SMP DIR]",
                            color = fg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, accent)
                                .clickable(enabled = !state.isExporting) {
                                    onLaunchSmpBankPull()
                                }
                                .padding(vertical = 6.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    if (state.hardwareInspectResults.isNotEmpty()) {
                        val summary = remember(state.hardwareInspectResults) {
                            state.hardwareInspectResults
                                .chunked(4)
                                .joinToString("\n") { row ->
                                    row.joinToString(" | ") { meta ->
                                        val idx1 = (meta.padId and 0x0F) + 1
                                        val label = if (meta.isEmpty) "---" else meta.name.take(7)
                                        "%02d:%-7s".format(Locale.ROOT, idx1, label)
                                    }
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
            }
            if (!isDesktopPlatform || section == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().border(1.dp, dim).padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ROOT KEY (808/BASS)", color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "[-]", color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.border(1.dp, dim).clickable {
                                val prevNote = if (state.rootNote <= 36) 47 else state.rootNote - 1
                                viewModel.updateOptions(rootNote = prevNote)
                            }.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                        Text(
                            "[${Sub808Synth.noteName(state.rootNote)}]",
                            color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold
                        )
                        Text(
                            "[+]", color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.border(1.dp, dim).clickable {
                                val nextNote = if (state.rootNote >= 47) 36 else state.rootNote + 1
                                viewModel.updateOptions(rootNote = nextNote)
                            }.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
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
            }
            if (!isDesktopPlatform) {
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
            } else if (section == 1) {
                var selectedAudioDevice by remember { mutableStateOf(viewModel.selectedAudioOutputDeviceName()) }
                OptionRow(
                    label = "AUDIO OUT DEVICE",
                    value = "[${selectedAudioDevice ?: "DEFAULT"}]",
                    fg = fg,
                    valueColor = fg,
                    dim = dim
                ) {
                    val options = listOf<String?>(null) + viewModel.listAudioOutputDevices()
                    val idx = options.indexOf(selectedAudioDevice)
                    val next = options[(idx + 1) % options.size]
                    selectedAudioDevice = next
                    viewModel.selectAudioOutputDevice(next)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "AUDIO ENGINE",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "ENGINE: ${previewPerformance.engineMode}",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "BUFFER: ${previewPerformance.bufferFrames} FRAMES  •  XRUNS: ${previewPerformance.underruns}",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "[REFRESH I/O]",
                        color = bg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(accent)
                            .clickable {
                                viewModel.refreshIoDevices()
                                selectedMidiPort = viewModel.selectedMidiOutputPortName()
                                selectedAudioDevice = viewModel.selectedAudioOutputDeviceName()
                            }
                            .padding(vertical = 7.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
            if (isDesktopPlatform && section == 3) {
                val current = state.asciiTheme.desktopTheme()
                Text("COLOR THEME", color = dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                desktopThemes.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { theme ->
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth().height(5.dp)) {
                                    listOf(theme.fgHex, theme.accentHex, theme.signalHex).forEach {
                                        Box(Modifier.weight(1f).fillMaxHeight().background(Color(it)))
                                    }
                                }
                                DialogChoice(theme.label, Modifier.fillMaxWidth(), current == theme) {
                                    viewModel.updateOptions(theme = theme)
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Text("Ctrl+Tab switches themes. Shortcuts: Ctrl+G roll, Ctrl+S quick WAV, Ctrl+E export, Ctrl+Z undo, Ctrl+R reroll, Ctrl+M mutate, Ctrl+L lock, 1-4/Q-R/A-F/Z-V play pads.",
                    color = dim, fontSize = 12.sp)
            } else if (!isDesktopPlatform) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (prismColors.isNotEmpty()) accent else dim)
                        .clickable {
                            val themes = AsciiTheme.entries.filter {
                                it != AsciiTheme.STUDIO_EMBER &&
                                    it != AsciiTheme.TR8S_MACHINE &&
                                    it != AsciiTheme.TR6S_MACHINE
                            }
                            val currentIndex = themes.indexOf(state.asciiTheme).takeIf { it >= 0 } ?: 0
                            val next = themes[(currentIndex + 1) % themes.size]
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
            }
            if (!isDesktopPlatform) {
                OptionRow(
                    label = "PREVIEW AUDIO OUT",
                    value = "[${state.previewAudioRouting.label}]",
                    fg = fg,
                    valueColor = accent,
                    dim = dim
                ) {
                    viewModel.togglePreviewAudioRouting()
                }
            }
            if (!isDesktopPlatform || section == 1) {
                OptionRow(
                    label = "NATIVE C++ SVF MACRO",
                    value = "[${state.liveMacroFilter.label}]",
                    fg = fg,
                    valueColor = accent,
                    dim = dim
                ) {
                    viewModel.cycleLiveMacroFilter()
                }
            }
            if (!isDesktopPlatform) {
                OptionRow(
                    label = "HAPTIC FEEDBACK",
                    value = if (state.hapticsEnabled) "[ON]" else "[OFF]",
                    fg = fg,
                    valueColor = fg,
                    dim = dim
                ) {
                    viewModel.updateOptions(haptics = !state.hapticsEnabled)
                }
            }
            if (!isDesktopPlatform || section == 0) {
                var unlockArmed by remember { mutableStateOf(false) }
                LaunchedEffect(unlockArmed) {
                    if (unlockArmed) {
                        kotlinx.coroutines.delay(3000L)
                        unlockArmed = false
                    }
                }
                val unlockStyle = resolveTrButtonStyle(tr, accent, bg, enabled = true, active = unlockArmed, inactiveContent = fg)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (unlockArmed) unlockStyle.fill else Color.Transparent)
                        .border(if (unlockArmed) unlockStyle.borderWidth else 1.dp, if (unlockArmed) unlockStyle.border else fg)
                        .clickable {
                            if (unlockArmed) {
                                unlockArmed = false
                                viewModel.unlockAllPads()
                            } else {
                                unlockArmed = true
                            }
                        }
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (unlockArmed) "[ CONFIRM UNLOCK ALL? ]" else "[ UNLOCK ALL PADS (ALL ENGINES) ]",
                        color = if (unlockArmed) unlockStyle.content else fg,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = if (isDesktopPlatform) "Arrow keys select a pad. Ctrl + L toggles its lock." else "TIP: MULTI-TOUCH TO CHORD / HOLD 0.4S TO LOCK",
                    color = dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

