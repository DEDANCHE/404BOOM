package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import com.dedanche.sp404companion.ui.viewmodel.*
import java.util.Locale

@Composable
internal fun AsciiPadActionPopup(
    padIndex: Int,
    state: GeneratorUiState,
    viewModel: RandomPadGeneratorViewModel,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    onOpenTweak: () -> Unit,
    onDismiss: () -> Unit
) {
    val slot = state.activePads.getOrNull(padIndex)
    val isEmptySlot = slot == null || slot.isEmptyCollectorSlot()
    val isLocked = !isEmptySlot && slot?.isLocked == true
    val canSend = !isEmptySlot && !state.isExporting
    val padTitle = slot?.kitPad?.name?.uppercase(Locale.ROOT)?.ifBlank { "EMPTY" } ?: "EMPTY"
    val tr = LocalTrManagerSurface.current
    val popupShape = if (tr != null) RoundedCornerShape(6.dp) else androidx.compose.ui.graphics.RectangleShape
    PlatformPopupWindow(
        title = "404BOOM — PAD %02d".format(Locale.ROOT, padIndex + 1),
        onDismiss = onDismiss,
        widthDp = 480,
        heightDp = 460
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp)
                    .wrapContentHeight()
                    .verticalScroll(rememberScrollState())
                    .clip(popupShape)
                    .background(tr?.window ?: bg, popupShape)
                    .border(if (tr != null) 1.dp else 2.dp, tr?.border ?: accent, popupShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (tr != null) {
                    DialogHeading("Pad %02d".format(Locale.ROOT, padIndex + 1), padTitle, onClose = onDismiss)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PAD %02d: %s".format(Locale.ROOT, padIndex + 1, padTitle),
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "[X]",
                            color = fg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { onDismiss() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                @Composable
                fun PopupActionButton(
                    label: String,
                    enabled: Boolean = true,
                    highlighted: Boolean = false,
                    modifier: Modifier = Modifier.fillMaxWidth(),
                    onClick: () -> Unit
                ) {
                    val btnStyle = resolveTrButtonStyle(
                        tr = tr,
                        ink = accent,
                        base = bg,
                        enabled = enabled,
                        active = highlighted,
                        inactiveContent = tr?.text ?: fg,
                        disabledContent = (tr?.muted ?: dim).copy(alpha = 0.55f)
                    )
                    val displayLabel = if (tr != null && label.startsWith("[") && label.endsWith("]")) {
                        label.substring(1, label.length - 1)
                    } else label
                    Box(
                        modifier = modifier
                            .heightIn(min = if (tr != null) 42.dp else 48.dp)
                            .clip(popupShape)
                            .background(btnStyle.fill, popupShape)
                            .border(btnStyle.borderWidth, btnStyle.border, popupShape)
                            .clickable(enabled = enabled) {
                                onClick()
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = displayLabel,
                            color = btnStyle.content,
                            fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PopupActionButton(
                        label = "[TWEAK]",
                        enabled = !isEmptySlot && !state.isExporting,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            viewModel.selectPadForTweaking(padIndex)
                            onOpenTweak()
                        }
                    )
                    PopupActionButton(
                        label = if (isLocked) "[UNLOCK]" else "[LOCK]",
                        enabled = !isEmptySlot && !state.isExporting,
                        highlighted = isLocked,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.toggleActivePadLock(padIndex) }
                    )
                }
                PopupActionButton(
                    label = "[SEND TO SP404MK2]",
                    enabled = canSend && !state.isPadsTab,
                    onClick = { viewModel.dropPadToCollector(padIndex) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PopupActionButton(
                        label = "[CHROMATIC -> PADS]",
                        enabled = canSend,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.generateChromaticBankToCollector(padIndex) }
                    )
                    PopupActionButton(
                        label = "[CHROMATIC -> ZIP]",
                        enabled = canSend,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.exportChromaticBankZip(padIndex) }
                    )
                }
                if (!isDesktopPlatform) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PopupActionButton(
                            label = "[SEND TO TR6S]",
                            enabled = canSend,
                            modifier = Modifier.weight(1f),
                            onClick = { viewModel.dropPadToTrXs(padIndex, MachineType.TR_6S, sendToBoth = false) }
                        )
                        PopupActionButton(
                            label = "[SEND TO TR8S]",
                            enabled = canSend,
                            modifier = Modifier.weight(1f),
                            onClick = { viewModel.dropPadToTrXs(padIndex, MachineType.TR_8S, sendToBoth = false) }
                        )
                    }
                    PopupActionButton(
                        label = "[SEND TO 6+8]",
                        enabled = canSend,
                        onClick = { viewModel.dropPadToTrXs(padIndex, MachineType.TR_8S, sendToBoth = true) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun AsciiPadTweakPopup(
    state: GeneratorUiState,
    viewModel: RandomPadGeneratorViewModel,
    haptics: HapticFeedback,
    isLandscape: Boolean,
    screenWidth: Dp,
    showPadTweakBar: Boolean,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    onShowVault: () -> Unit,
    onShowBatch: () -> Unit,
    onDismiss: () -> Unit
) {
    PlatformPopupWindow(
        title = "404BOOM — TWK",
        onDismiss = onDismiss,
        widthDp = 720,
        heightDp = 720
    ) {
        val tr = LocalTrManagerSurface.current
        val twkShape = RoundedCornerShape(6.dp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(twkShape)
                .background(tr?.window ?: bg.copy(alpha = 0.98f), twkShape)
                .border(1.dp, tr?.border ?: dim, twkShape)
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tr != null) {
                    DialogHeading("Pad tweak", "PAD %02d".format(Locale.ROOT, state.selectedPadIndex + 1), onClose = onDismiss)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "[X]",
                            color = fg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .border(1.dp, dim)
                                .clickable { onDismiss() }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                val twkPreviewControls: @Composable () -> Unit = {
                    AsciiGeneratorPreviewControls(
                        state, viewModel, haptics, fg, bg, accent, showPadTweakBar,
                        onShowVault = { onDismiss(); onShowVault() },
                        onShowBatch = { onDismiss(); onShowBatch() }
                    )
                }
                AsciiGeneratorTweakPanel(
                    state = state,
                    viewModel = viewModel,
                    haptics = haptics,
                    previewControls = twkPreviewControls,
                    isLandscape = isLandscape,
                    panelWidth = screenWidth,
                    fg = fg,
                    bg = bg,
                    dim = dim,
                    accent = accent
                )
            }
        }
    }
}

@Composable
internal fun AsciiDesktopOptionsPopup(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    accent: Color,
    dim: Color,
    prismColors: List<Color>,
    viewModel: RandomPadGeneratorViewModel,
    onLaunchSmpBankPull: () -> Unit,
    onRequestHardwareScanUsbPermission: (UsbSamplerDevice, Char) -> Unit,
    onDismiss: () -> Unit
) {
    PlatformPopupWindow(
        title = "404BOOM — Options",
        onDismiss = onDismiss,
        widthDp = 680,
        heightDp = 720
    ) {
        val tr = LocalTrManagerSurface.current
        val optShape = RoundedCornerShape(6.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(optShape)
                .background(tr?.window ?: bg, optShape)
                .border(1.dp, tr?.border ?: dim, optShape)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (tr == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "[X]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .border(1.dp, dim)
                            .clickable { onDismiss() }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            AsciiOptionsTab(
                state = state,
                fg = fg,
                bg = bg,
                accent = accent,
                dim = dim,
                prismColors = prismColors,
                viewModel = viewModel,
                onLaunchSmpBankPull = onLaunchSmpBankPull,
                onRequestHardwareScanUsbPermission = onRequestHardwareScanUsbPermission,
                onClose = if (tr != null) onDismiss else null
            )
        }
    }
}
