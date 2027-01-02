package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import com.dedanche.sp404companion.ui.viewmodel.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock

@Composable
internal fun SlicerExportPopup(
    state: GeneratorUiState,
    s: SlicerSession,
    vm: RandomPadGeneratorViewModel,
    audio: DecodedAudio?,
    activeSlot: Int,
    ready: Boolean,
    fg: Color,
    bg: Color,
    accent: Color,
    onStop: () -> Unit,
    onUsb: (UsbSamplerDevice, Char) -> Unit,
    onRender: (SlicerExport) -> Unit
) {
    LaunchedEffect(s) { onStop() }
        PlatformPopupWindow("404BOOM — SLICER EXPORT", { onStop(); s.showExport = false }, 480, 560) {
            var usb by remember { mutableStateOf(false) }
            var zipRate by remember { mutableIntStateOf(48000) }
            var stereo by remember { mutableStateOf(state.exportStereo && audio?.channels == 2) }
            var cueSlot by remember { mutableIntStateOf((activeSlot - 1).coerceIn(0, (s.padCount - 1).coerceAtLeast(0))) }
            val safeCueSlot = cueSlot.coerceIn(0, (s.padCount - 1).coerceAtLeast(0))
            val popupScope = rememberCoroutineScope()
            var cueJob by remember { mutableStateOf<Job?>(null) }
            var cueError by remember { mutableStateOf<String?>(null) }
            fun endCue() {
                cueJob?.cancel()
                cueError = null
                vm.stopImportedSampleAudition()
            }
            DisposableEffect(Unit) {
                onDispose { endCue() }
            }
            val tr = LocalTrManagerSurface.current
            val popupShape = RoundedCornerShape(6.dp)
            val bank = s.exportBank
            val usbBpm = TempoLimits.clamp(s.bpm)
            Column(
                Modifier.fillMaxSize().clip(popupShape)
                    .background(tr?.window ?: bg, popupShape)
                    .border(1.dp, tr?.border ?: accent.copy(.7f), popupShape)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (tr != null) {
                    DialogHeading("Slicer export", "${s.padCount} pads  •  ${s.bpm} BPM") {
                        endCue(); s.showExport = false
                    }
                } else {
                    SliceLabel("EXPORT   /   ${s.padCount} PADS   /   ${s.bpm} BPM", accent, 15, true)
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth()
                        .panelScroll(rememberScrollState(), tr?.accent ?: accent)
                        .padding(end = if (tr != null) 8.dp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (state.importedSampleName.isNotBlank()) {
                        SliceLabel(state.importedSampleName.take(28), (tr?.muted ?: fg).copy(.85f), 11)
                    }
                    val cappedRate = audio?.sampleRate ?: DrumSynth.SAMPLE_RATE
                    val capped = s.assigned.mapIndexedNotNull { slot, source ->
                        if (s.capped(source, cappedRate)) slot + 1 else null
                    }
                    if (capped.isNotEmpty()) Text("8 s limit on pads " + capped.joinToString(), color = accent, fontSize = 12.sp)
                    if (s.reversedPads.isNotEmpty()) {
                        val revSlots = s.assigned.mapIndexedNotNull { slot, source -> slot.takeIf { source in s.reversedPads } }
                        if (revSlots.isNotEmpty()) {
                            Text("REV  " + revSlots.joinToString("  ") { (it + 1).toString().padStart(2, '0') },
                                color = tr?.text ?: fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        SliceKey("ZIP / WAV", fg, bg, lit = !usb, modifier = Modifier.weight(1f)) { usb = false }
                        if (!vm.localFileExportOnly) {
                            SliceKey("USB SP-404MKII", fg, bg, lit = usb, modifier = Modifier.weight(1.5f)) { usb = true }
                        }
                    }
                    SliceLabel(if (usb) "PROJECT ${state.targetProject}   /   BANK ${s.exportBank}  •  $usbBpm BPM" else "BANK ${s.exportBank}", tr?.text ?: fg)
                    if (usb && usbBpm != s.bpm) SliceLabel("USB TEMPO LIMITED TO $usbBpm BPM", accent, 12, true)
                    for (row in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(5) { col ->
                            val b = 'A' + row * 5 + col
                            SliceKey(b.toString(), accent, bg, lit = b == s.exportBank, modifier = Modifier.weight(1f)) {
                                s.exportBank = b
                            }
                        }
                    }
                    if (!usb) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            for (rate in listOf(44100, 48000)) {
                                SliceKey(if (rate == 44100) "16 BIT / 44.1 kHz" else "16 BIT / 48 kHz",
                                    fg, bg, lit = zipRate == rate, modifier = Modifier.weight(1f)) { zipRate = rate }
                            }
                        }
                    } else {
                        Text("Direct USB • native 48 kHz. Saves a recovery bank in PADS before transfer. Use empty pads on the SP-404MKII.",
                            color = tr?.muted ?: fg, fontSize = 12.sp)
                    }
                    SliceKey(if (audio?.channels != 2) "MONO (MONO SOURCE)" else if (stereo) "STEREO" else "MONO", fg, bg, audio?.channels == 2,
                        modifier = Modifier.fillMaxWidth()) { endCue(); stereo = !stereo }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SliceKey("−", fg, bg, safeCueSlot > 0, modifier = Modifier.weight(.6f)) { endCue(); cueSlot = safeCueSlot - 1 }
                        SliceKey("CUE  ${safeCueSlot + 1}", accent, bg, ready, modifier = Modifier.weight(1.6f)) {
                            endCue()
                            val currentAudio = audio ?: return@SliceKey
                            val marks = s.marks.toList()
                            val reversed = s.reversedPads.toSet()
                            val assigned = s.assigned.toList()
                            val normalize = s.normalizeSlices
                            val slot = safeCueSlot
                            val two = stereo
                            cueJob = popupScope.launch {
                                try {
                                    val pad = withContext(Dispatchers.Default) {
                                        val ctx = coroutineContext
                                        val plan = SampleSlicer.Plan(currentAudio, "CUE", marks,
                                            reversed, assigned, MasterColorMode.CLEAN, 1, 0f, normalize)
                                        vm.sampleChopLock.withLock { plan.render(slot, ctx::ensureActive) }
                                    }
                                    val pair = pad.stereoPcm.takeIf { two }
                                    vm.previewPlayer.playPcm(pair ?: pad.pcm, channels = if (pair != null) 2 else 1, muteGroup = 30)
                                } catch (e: CancellationException) { throw e }
                                catch (e: Exception) { cueError = e.message ?: "EXPORT CUE FAILED" }
                            }
                        }
                        SliceKey("+", fg, bg, safeCueSlot < s.padCount - 1, modifier = Modifier.weight(.6f)) { endCue(); cueSlot = safeCueSlot + 1 }
                        SliceKey("STOP", fg, bg, modifier = Modifier.weight(1f)) { endCue() }
                    }
                    cueError?.let { Text(it, color = accent, fontSize = 11.sp) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SliceKey("CANCEL", fg, bg, modifier = Modifier.weight(1f)) { endCue(); s.showExport = false }
                    SliceKey(if (usb) "USB $usbBpm BPM  /  P${state.targetProject}  BANK $bank" else "SAVE ZIP",
                        accent, bg, ready && !state.isExporting, true,
                        Modifier.weight(2f)) {
                        endCue()
                        s.showExport = false
                        val permission: ((UsbSamplerDevice) -> Unit)? = if (usb) ({ device -> onUsb(device, bank) }) else null
                        onRender(SlicerExport(bank, stereo, permission, if (usb) 48000 else zipRate))
                    }
                }
            }
        }
}
