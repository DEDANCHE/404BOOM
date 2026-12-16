package com.dedanche.sp404companion.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.dedanche.sp404companion.core.audio.NoOpAudioPlatformBridge
import com.dedanche.sp404companion.core.seq.SeqProjectStorage
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.storage.PlatformServices
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.ui.screens.AsciiGeneratorScreen
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.swing.JFileChooser

fun main() = application {
    val windowState = rememberWindowState(width = 1180.dp, height = 800.dp)
    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "404BOOM — SP-404MK2 Companion (Desktop)"
    ) {
        DesktopAppRoot()
    }
}

@Composable
private fun DesktopAppRoot() {
    val scope = rememberCoroutineScope()
    val viewModel = remember {
        val paths = DesktopPaths.create()
        val exportPrefs = DesktopKeyValueStore("sp404_export")
        lateinit var vm: RandomPadGeneratorViewModel
        val services = PlatformServices(
            paths = paths,
            storage = LocalKitStorage(paths.filesDir),
            vaultStorage = PresetVaultStorage(File(paths.filesDir, "user_vault")),
            seqStorage = SeqProjectStorage(DesktopKeyValueStore("seq_project")),
            audioDecoder = JvmAudioDecoder(),
            audioBridge = NoOpAudioPlatformBridge,
            exporter = JvmSp404UsbBackend(exportPrefs),
            trXsAudioPlayer = JvmTrXsAudioBackend(),
            rolandUsbMidi = JvmTrXsMidiBackend(),
            midiTrigger = JvmSp404MidiBackend(),
            powerMonitor = DesktopUsbPowerBackend(),
            seqMidiInputFactory = { onNote -> JvmSeqMidiInputBackend(onNote) }
        )
        vm = RandomPadGeneratorViewModel(services, scope)
        vm
    }

    DisposableEffect(viewModel) {
        onDispose { viewModel.release() }
    }

    fun pickSaveFile(title: String, defaultName: String): File? {
        val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE).apply {
            file = defaultName
            isVisible = true
        }
        val dir = dialog.directory ?: return null
        val name = dialog.file ?: return null
        return File(dir, name)
    }

    fun pickOpenFile(title: String): File? {
        val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD).apply {
            isVisible = true
        }
        val dir = dialog.directory ?: return null
        val name = dialog.file ?: return null
        return File(dir, name)
    }

    fun pickFolder(title: String): File? {
        val chooser = JFileChooser().apply {
            dialogTitle = title
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            isAcceptAllFileFilterUsed = false
        }
        return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }

    LaunchedEffect(viewModel) {
        viewModel.kitFilePicker.collect { zip ->
            try {
                if (zip) {
                    val name = checkNotNull(viewModel.preparedLocalZipFilename())
                    viewModel.writeLocalZip(pickSaveFile("Export SP-404 ZIP", name)?.let(::FileZipDestination))
                } else {
                    viewModel.writeUnzippedKitToFolder(pickFolder("Select Export Folder")?.let(::FileFolderDestination))
                }
            } catch (failure: RuntimeException) {
                viewModel.cancelPendingKitFileExport("FILE PICKER UNAVAILABLE: ${failure.message}")
            }
        }
    }

    AsciiGeneratorScreen(
        viewModel = viewModel,
        onRequestUsbPermission = { _, _ -> viewModel.notifyUsbPermissionDenied("USB DIRECT MODE IS ANDROID-ONLY; USE ZIP / FOLDER EXPORT") },
        onRequestBatchUsbPermission = { _ -> viewModel.notifyUsbPermissionDenied("USB DIRECT MODE IS ANDROID-ONLY; USE ZIP / FOLDER EXPORT") },
        onLaunchBatchZipExport = {
            val defaultName = viewModel.prepareBatchZipFilename()
            val file = pickSaveFile("Export Batch SP-404 ZIP", defaultName)
            viewModel.writeBatchZip(file?.let(::FileZipDestination))
        },
        onLaunchBatchUnzippedExport = {
            viewModel.prepareBatchFolderExport()
            val dir = pickFolder("Select Batch Export Folder")
            viewModel.writeBatchUnzippedToFolder(dir?.let(::FileFolderDestination))
        },
        onLaunchVaultBackup = {
            val file = pickSaveFile("Backup Vault ZIP", "404BOOM_VAULT_BACKUP.zip")
            viewModel.writeVaultBackup(file?.let(::FileDocumentSink))
        },
        onLaunchActiveKitPack = {
            val file = viewModel.prepareActiveKitPack()?.let { pickSaveFile("Export Active Kit Pack", it) }
            viewModel.writeActiveKitPack(file?.let(::FileDocumentSink))
        },
        onLaunchVaultRestore = {
            val file = pickOpenFile("Restore Vault ZIP")
            viewModel.restoreVault(file?.let(::FileDocumentSource))
        },
        onLaunchAudioImport = {
            val file = pickOpenFile("Import Audio Sample")
            viewModel.importAudioSample(file?.let(::FileDocumentSource))
        },
        onLaunchSmpBankPull = {
            val dir = pickFolder("Select SP-404 SD Export Folder")
            viewModel.pullSp404SmpBankFromFolder(dir?.let(::FileFolderDestination))
        },
        onRequestHardwareScanUsbPermission = { _, _ -> viewModel.notifyUsbPermissionDenied("USB SCAN IS ANDROID-ONLY; USE SD PULL") },
        onLaunchTrXsOpenKit = {
            val file = pickOpenFile("Open TR-6S / TR-8S Kit (.t6k / .t8k)")
            viewModel.openTrXsKit(file?.let(::FileDocumentSource))
        },
        onLaunchTrXsSaveKit = {
            val defaultName = viewModel.prepareTrXsKitSave() ?: "USER_KIT.t8k"
            val file = pickSaveFile("Save TR-6S / TR-8S Kit", defaultName)
            viewModel.saveTrXsKit(file?.let(::FileDocumentSink))
        },
        onLaunchTrXsExportSdZip = {
            val defaultName = viewModel.prepareTrXsSdZipExport() ?: "TR_SD_KIT.zip"
            val file = pickSaveFile("Export TR-Xs SD ZIP", defaultName)
            viewModel.exportTrXsSdZip(file?.let(::FileDocumentSink))
        },
        onLaunchTrXsShareSdZip = {
            val defaultName = viewModel.prepareTrXsSdZipExport() ?: "TR_SD_KIT.zip"
            val file = pickSaveFile("Export TR-Xs SD ZIP", defaultName)
            viewModel.exportTrXsSdZip(file?.let(::FileDocumentSink))
        },
        onLaunchTrXsAudioImport = {
            val file = pickOpenFile("Import TR-Xs Sample")
            viewModel.loadTrXsSample(file?.let(::FileDocumentSource))
        },
        onLaunchTrXsFolderImport = {
            val dir = pickFolder("Select TR-Xs Sample Folder")
            viewModel.loadTrXsSampleFolder(dir?.let(::FileFolderSource))
        }
    )
}
