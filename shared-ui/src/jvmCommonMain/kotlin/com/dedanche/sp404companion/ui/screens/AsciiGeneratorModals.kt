package com.dedanche.sp404companion.ui.screens

import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.dedanche.sp404companion.core.audio.DrumHitBank
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel

data class GeneratorModalVisibility(
    val scalePicker: Boolean,
    val genrePicker: Boolean,
    val bankPicker: Boolean,
    val vault: Boolean,
    val batch: Boolean,
    val blend: Boolean
)

data class GeneratorModalActions(
    val dismissScale: () -> Unit,
    val dismissGenre: () -> Unit,
    val dismissBank: () -> Unit,
    val dismissVault: () -> Unit,
    val dismissBatch: () -> Unit,
    val dismissBlend: () -> Unit,
    val showBatch: () -> Unit
)

@Composable
fun AsciiGeneratorModals(
    state: GeneratorUiState,
    viewModel: RandomPadGeneratorViewModel,
    visibility: GeneratorModalVisibility,
    actions: GeneratorModalActions,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    prismColors: List<Color>,
    headerBorderBrush: Brush,
    onRequestUsbPermission: (UsbSamplerDevice, Char) -> Unit,
    onRequestBatchUsbPermission: (UsbSamplerDevice) -> Unit,
    onLaunchBatchZipExport: () -> Unit,
    onLaunchBatchUnzippedExport: () -> Unit,
    onLaunchVaultBackup: () -> Unit,
    onLaunchVaultRestore: () -> Unit,
    onLaunchActiveKitPack: () -> Unit
) {
    if (visibility.scalePicker) {
        PlatformPopupWindow(
            title = "404BOOM — Scale",
            onDismiss = actions.dismissScale,
            widthDp = 440,
            heightDp = 580
        ) {
            AsciiScalePickerModal(state, fg, bg, dim, accent, headerBorderBrush, viewModel, actions.dismissScale)
        }
    }
    if (visibility.genrePicker && state.isEngineTab) {
        val genreBackRef = remember { arrayOf<(() -> Boolean)?>(null) }
        PlatformPopupWindow(
            title = "404BOOM — Genres",
            onDismiss = actions.dismissGenre,
            widthDp = 720,
            heightDp = 820,
            onBack = { genreBackRef[0]?.invoke() == true }
        ) {
            AsciiGenrePickerModal(
                state, fg, bg, dim, accent, prismColors, headerBorderBrush, viewModel, actions.dismissGenre,
                onRegisterBackHandler = { handler -> genreBackRef[0] = handler }
            )
        }
    }
    if (visibility.bankPicker) {
        PlatformPopupWindow(
            title = "404BOOM — Export",
            onDismiss = actions.dismissBank,
            widthDp = 720,
            heightDp = 680
        ) {
            if (isDesktopPlatform) {
                DesktopKitExport(state, viewModel, actions.showBatch, actions.dismissBank)
            } else AsciiExportBankModal(
                state, fg, bg, dim, accent, prismColors, headerBorderBrush, viewModel,
                onRequestUsbPermission, actions.showBatch, actions.dismissBank
            )
        }
    }
    if (visibility.vault) {
        PlatformPopupWindow(
            title = "404BOOM — Vault",
            onDismiss = actions.dismissVault,
            widthDp = 760,
            heightDp = 720
        ) {
            AsciiVaultModal(
                state, fg, bg, dim, accent, headerBorderBrush, viewModel,
                onLaunchActiveKitPack, onLaunchVaultBackup, onLaunchVaultRestore, actions.dismissVault
            )
        }
    }
    if (visibility.batch) {
        PlatformPopupWindow(
            title = "404BOOM — Batch Queue",
            onDismiss = actions.dismissBatch,
            widthDp = 720,
            heightDp = 680
        ) {
            AsciiBatchQueueModal(
                state, fg, bg, dim, accent, prismColors, headerBorderBrush, viewModel,
                onRequestBatchUsbPermission, onLaunchBatchZipExport, onLaunchBatchUnzippedExport, actions.dismissBatch
            )
        }
    }
    if (visibility.blend) {
        PlatformPopupWindow(
            title = "404BOOM — Pad Blender",
            onDismiss = actions.dismissBlend,
            widthDp = 540,
            heightDp = 640
        ) {
            AsciiPadBlenderModal(state, fg, bg, dim, accent, headerBorderBrush, viewModel, actions.dismissBlend)
        }
    }
    if (state.showSampleChopModal && state.importedSampleAudio != null) {
        PlatformPopupWindow(
            title = "404BOOM — Sample Chop",
            onDismiss = { viewModel.dismissSampleChopModal() },
            widthDp = 540,
            heightDp = 640
        ) {
            AsciiSampleChopModal(state, fg, bg, dim, accent, headerBorderBrush, viewModel)
        }
    }
}
