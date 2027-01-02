package com.dedanche.sp404companion.ui.screens.trxs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import com.dedanche.sp404companion.ui.screens.LocalTrManagerSurface
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.trxs.KitData
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.trxs.PadSlot
import com.dedanche.sp404companion.core.trxs.TrXsMidiBackend
import com.dedanche.sp404companion.core.trxs.TrDspProcessor
import com.dedanche.sp404companion.core.trxs.TrXsAudioBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TrXsSwapCopyPadDialog(
    kit: KitData,
    activeSlotIndex: Int,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    onSwap: (Int, Int) -> Unit,
    onCopy: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val activeSlot = kit.slots.getOrNull(activeSlotIndex) ?: return
    val tr = LocalTrManagerSurface.current
    val dlgShape = if (tr != null) RoundedCornerShape(6.dp) else RectangleShape
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = dlgShape,
        modifier = Modifier.border(if (tr != null) 1.dp else 1.5.dp, tr?.border ?: accent, dlgShape),
        title = {
            Text(
                text = if (tr != null) "Swap / Copy Pad ${activeSlot.padId}" else "+-- SWAP/COPY PAD ${activeSlot.padId} --+",
                color = tr?.text ?: accent,
                fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = if (tr != null) 15.sp else 12.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "SRC: ${activeSlot.padId} (${activeSlot.name.ifEmpty { "DEFAULT" }})",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = tr?.muted ?: dim
                )
                for (i in 0 until kit.padCount) {
                    if (i == activeSlotIndex) continue
                    val target = kit.slots[i]
                    val projectedCopyBytes = kit.totalAllocatedBytes - target.allocatedBytes + activeSlot.allocatedBytes
                    val canCopyToTarget = projectedCopyBytes <= KitData.MAX_KIT_BYTES
                    val blkTag = if (target.isUserSample) " (${target.allocatedBlocks}B)" else " (ROM)"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(dlgShape)
                            .background(tr?.panelHigh ?: Color.Transparent, dlgShape)
                            .border(1.dp, tr?.border ?: dim, dlgShape)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${target.padId}: ${target.name.ifEmpty { if (target.isUserSample) "USER" else "ROM" }}$blkTag",
                            color = tr?.text ?: fg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TrAsciiPillButton("[SWAP]", accent, bg, filled = true) {
                                onSwap(activeSlotIndex, i)
                                onDismiss()
                            }
                            TrAsciiPillButton("[COPY]", fg, bg, enabled = canCopyToTarget) {
                                onCopy(activeSlotIndex, i)
                                onDismiss()
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TrAsciiPillButton("[CANCEL]", fg, bg, onClick = onDismiss)
        },
        containerColor = tr?.panel ?: bg
    )
}

@Composable
fun TrXsUsbTransferDialog(
    kit: KitData,
    usbMidi: TrXsMidiBackend,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    palette: TrXsPalette,
    onKitFetched: (KitData) -> Unit,
    onDismiss: () -> Unit
) {
    var devices by remember { mutableStateOf(usbMidi.listMidiDevices()) }
    var selectedDeviceIdx by remember { mutableIntStateOf(0) }
    var targetSlot by rememberSaveable { mutableIntStateOf(1) }
    var midiDeviceId by remember { mutableIntStateOf(usbMidi.savedDeviceId().coerceIn(17, 32)) }
    var isTransferring by remember { mutableStateOf(false) }
    var fetchArmed by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("SELECT HW SLOT (1-128) & CONNECT USB-OTG MIDI.") }
    val previousUpload = remember(usbMidi, kit.machine, targetSlot, isTransferring) {
        if (isTransferring) null else usbMidi.interruptedUpload(kit.machine, targetSlot)
    }
    var restartArmed by remember(previousUpload, selectedDeviceIdx, targetSlot, devices) { mutableStateOf(false) }
    LaunchedEffect(restartArmed) {
        if (restartArmed) {
            kotlinx.coroutines.delay(10000)
            restartArmed = false
        }
    }

    LaunchedEffect(fetchArmed) {
        if (fetchArmed) {
            kotlinx.coroutines.delay(3500)
            fetchArmed = false
        }
    }

    var dialogActive by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        onDispose { dialogActive = false }
    }

    val tr = LocalTrManagerSurface.current
    val dlgShape = if (tr != null) RoundedCornerShape(6.dp) else RectangleShape
    AlertDialog(
        onDismissRequest = { if (!isTransferring) onDismiss() },
        shape = dlgShape,
        containerColor = tr?.panel ?: bg,
        modifier = Modifier.border(if (tr != null) 1.dp else 1.5.dp, tr?.border ?: accent, dlgShape),
        title = {
            Text(
                text = if (tr != null) "USB MIDI SysEx — ${kit.machine.displayName}" else "+-- USB MIDI SYSEX (${kit.machine.displayName}) --+",
                color = tr?.text ?: accent,
                fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = if (tr != null) 15.sp else 12.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "MIDI DEVICE",
                        color = tr?.muted ?: dim,
                        fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TrAsciiPillButton("[REFRESH]", accent, bg, enabled = !isTransferring) {
                        devices = usbMidi.listMidiDevices()
                        selectedDeviceIdx = 0
                    }
                }

                if (devices.isEmpty()) {
                    val warnColor = palette.danger
                    Text(
                        text = if (tr != null) "No USB MIDI device detected. Connect ${kit.machine.displayName} via USB then click Refresh."
                            else "NO USB MIDI DEVICE DETECTED. CONNECT ${kit.machine.displayName} VIA USB-OTG THEN TAP [REFRESH].",
                        color = warnColor,
                        fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(dlgShape)
                            .background(tr?.screen ?: Color.Transparent, dlgShape)
                            .border(1.dp, warnColor, dlgShape)
                            .padding(8.dp)
                    )
                } else {
                    val safeIdx = selectedDeviceIdx.coerceIn(0, devices.size - 1)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = devices[safeIdx].name,
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (devices.size > 1) {
                            TrAsciiPillButton("[NEXT ${safeIdx + 1}/${devices.size}]", fg, bg, enabled = !isTransferring) {
                                selectedDeviceIdx = (selectedDeviceIdx + 1) % devices.size
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("HW SLOT:", color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrAsciiPillButton("[-10]", dim, bg, enabled = !isTransferring && targetSlot > 1) {
                            targetSlot = (targetSlot - 10).coerceAtLeast(1)
                        }
                        TrAsciiPillButton("[-]", fg, bg, enabled = !isTransferring && targetSlot > 1) {
                            if (targetSlot > 1) targetSlot--
                        }
                        Text(
                            text = targetSlot.toString().padStart(3, '0'),
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        TrAsciiPillButton("[+]", fg, bg, enabled = !isTransferring && targetSlot < 128) {
                            if (targetSlot < 128) targetSlot++
                        }
                        TrAsciiPillButton("[+10]", dim, bg, enabled = !isTransferring && targetSlot < 128) {
                            targetSlot = (targetSlot + 10).coerceAtMost(128)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("DEV ID:", color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrAsciiPillButton("[-]", fg, bg, enabled = !isTransferring && midiDeviceId > 17) {
                            midiDeviceId = (midiDeviceId - 1).coerceIn(17, 32)
                            usbMidi.saveDeviceId(midiDeviceId)
                        }
                        Text(
                            text = midiDeviceId.toString(),
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        TrAsciiPillButton("[+]", fg, bg, enabled = !isTransferring && midiDeviceId < 32) {
                            midiDeviceId = (midiDeviceId + 1).coerceIn(17, 32)
                            usbMidi.saveDeviceId(midiDeviceId)
                        }
                    }
                }

                val uploadBlockReason = when {
                    kit.userSampleCount == 0 -> "UPLOAD DISABLED: LOAD AT LEAST 1 USER SAMPLE FIRST."
                    kit.exceedsKitLimit -> "UPLOAD DISABLED: KIT EXCEEDS 12 MB (96 BLK) — TAP [AUTO-FIT]."
                    else -> null
                }
                if (uploadBlockReason != null) {
                    Text(
                        text = uploadBlockReason,
                        color = palette.secondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp
                    )
                }
                if (previousUpload != null) {
                    Text(
                        text = "INTERRUPTED · $previousUpload\n? = unconfirmed. Check tones on hardware. " +
                            "Restart writes all samples again and may duplicate tones. Nothing is deleted.",
                        color = palette.danger,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                }
                Text(
                    text = statusText,
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
                if (isTransferring) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(5.dp),
                        color = accent,
                        trackColor = dim
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TrAsciiPillButton(
                    label = if (fetchArmed) "[FETCH?]" else "[FETCH]",
                    fg = if (fetchArmed) palette.danger else accent,
                    bg = bg,
                    filled = fetchArmed,
                    enabled = devices.isNotEmpty() && !isTransferring
                ) {
                    restartArmed = false
                    if (kit.userSampleCount > 0 && !fetchArmed) {
                        fetchArmed = true
                        statusText = "TAP [FETCH?] AGAIN TO OVERWRITE CURRENT ${kit.userSampleCount} PAD(S)."
                        return@TrAsciiPillButton
                    }
                    fetchArmed = false
                    val safeIdx = selectedDeviceIdx.coerceIn(0, devices.lastIndex)
                    isTransferring = true
                    usbMidi.requestHardwareKit(
                        device = devices[safeIdx],
                        machine = kit.machine,
                        targetSlot = targetSlot,
                        deviceId = midiDeviceId,
                        progressCallback = { p, msg ->
                            if (!dialogActive) return@requestHardwareKit
                            progress = p
                            statusText = msg
                        },
                        completionCallback = { success, fetchedKit, msg ->
                            if (!dialogActive) return@requestHardwareKit
                            isTransferring = false
                            statusText = msg
                            if (success && fetchedKit != null) {
                                onKitFetched(fetchedKit)
                            }
                        }
                    )
                }
                TrAsciiPillButton(
                    label = if (restartArmed) "[RESTART?]" else "[UPLOAD]",
                    fg = if (restartArmed) palette.danger else fg,
                    bg = bg,
                    filled = true,
                    enabled = devices.isNotEmpty() && !isTransferring && kit.userSampleCount > 0 && !kit.exceedsKitLimit
                ) {
                    fetchArmed = false
                    if (previousUpload != null && !restartArmed) {
                        restartArmed = true
                        statusText = "VERIFY HARDWARE FIRST. TAP [RESTART?] TO REWRITE ALL TONES."
                        return@TrAsciiPillButton
                    }
                    restartArmed = false
                    val safeIdx = selectedDeviceIdx.coerceIn(0, devices.lastIndex)
                    isTransferring = true
                    usbMidi.uploadKitToHardware(
                        device = devices[safeIdx],
                        sourceKit = kit,
                        targetSlot = targetSlot,
                        restartAfter = previousUpload,
                        deviceId = midiDeviceId,
                        progressCallback = { p, msg ->
                            if (!dialogActive) return@uploadKitToHardware
                            progress = p
                            statusText = msg
                        },
                        completionCallback = { _, msg ->
                            if (!dialogActive) return@uploadKitToHardware
                            isTransferring = false
                            statusText = msg
                        }
                    )
                }
            }
        },
        dismissButton = {
            TrAsciiPillButton("[CLOSE]", fg, bg, enabled = !isTransferring, onClick = onDismiss)
        }
    )
}
