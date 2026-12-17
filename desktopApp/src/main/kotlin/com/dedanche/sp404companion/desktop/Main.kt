package com.dedanche.sp404companion.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.window.WindowPosition
import com.dedanche.sp404companion.core.seq.SeqProjectStorage
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.storage.PlatformServices
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.ui.screens.AsciiGeneratorScreen
import com.dedanche.sp404companion.ui.screens.DesktopBackDispatcher
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
import com.dedanche.sp404companion.ui.viewmodel.DesktopPopupRequest
import com.dedanche.sp404companion.ui.viewmodel.undoSelectedPadEdit
import java.awt.FileDialog
import java.awt.Frame
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDropEvent
import java.io.File
import javax.swing.JFileChooser
import javax.swing.JOptionPane
import javax.swing.SwingUtilities
import kotlin.math.roundToInt

private val PAD_KEY_MAP = mapOf(
    Key.One to 0, Key.Two to 1, Key.Three to 2, Key.Four to 3,
    Key.Q to 4, Key.W to 5, Key.E to 6, Key.R to 7,
    Key.A to 8, Key.S to 9, Key.D to 10, Key.F to 11,
    Key.Z to 12, Key.X to 13, Key.C to 14, Key.V to 15
)

fun main() = application {
    val scope = rememberCoroutineScope()
    val paths = remember { DesktopPaths.create() }
    val windowPrefs = remember(paths) { DesktopKeyValueStore(paths, "desktop_window") }
    val savedSize = remember(windowPrefs) {
        val map = windowPrefs.all()
        val w = (map["width_dp"] as? Int)?.coerceIn(800, 3840) ?: 1180
        val h = (map["height_dp"] as? Int)?.coerceIn(600, 2160) ?: 800
        w.dp to h.dp
    }
    val savedPosition = remember(windowPrefs) {
        val map = windowPrefs.all()
        val x = map["x_dp"] as? Int
        val y = map["y_dp"] as? Int
        if (x != null && y != null) WindowPosition.Absolute(x.dp, y.dp) else WindowPosition.PlatformDefault
    }
    val savedMaximized = remember(windowPrefs) {
        (windowPrefs.all()["maximized"] as? Boolean) ?: false
    }
    val windowState = rememberWindowState(
        width = savedSize.first,
        height = savedSize.second,
        position = savedPosition,
        placement = if (savedMaximized) WindowPlacement.Maximized else WindowPlacement.Floating
    )
    val viewModel = remember(paths) {
        val exportPrefs = DesktopKeyValueStore(paths, "sp404_export")
        val ioPrefs = DesktopKeyValueStore(paths, "desktop_io")
        val trXsAudio = JvmTrXsAudioBackend()
        val services = PlatformServices(
            paths = paths,
            storage = LocalKitStorage(paths.filesDir),
            vaultStorage = PresetVaultStorage(File(paths.filesDir, "user_vault")),
            seqStorage = SeqProjectStorage(DesktopKeyValueStore(paths, "seq_project")),
            audioDecoder = JvmAudioDecoder(),
            audioBridge = DesktopAudioPlatformBridge(trXsAudio, ioPrefs),
            exporter = JvmSp404UsbBackend(exportPrefs),
            trXsAudioFactory = { trXsAudio },
            rolandUsbMidi = JvmTrXsMidiBackend(),
            midiTrigger = JvmSp404MidiBackend(prefs = ioPrefs),
            powerMonitor = DesktopUsbPowerBackend(),
            seqMidiInputFactory = { onNote -> JvmSeqMidiInputBackend(onNote) }
        )
        RandomPadGeneratorViewModel(services, scope)
    }

    Window(
        onCloseRequest = {
            val positionMap = when (val position = windowState.position) {
                is WindowPosition.Absolute -> mapOf(
                    "x_dp" to position.x.value.roundToInt(),
                    "y_dp" to position.y.value.roundToInt()
                )
                else -> emptyMap()
            }
            windowPrefs.commit(
                mapOf(
                    "width_dp" to windowState.size.width.value.roundToInt().coerceIn(800, 3840),
                    "height_dp" to windowState.size.height.value.roundToInt().coerceIn(600, 2160),
                    "maximized" to (windowState.placement == WindowPlacement.Maximized)
                ) + positionMap
            )
            exitApplication()
        },
        state = windowState,
        title = "404BOOM — SP-404MK2 Companion (Desktop)",
        onKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) {
                false
            } else {
                val hasCmd = event.isCtrlPressed || event.isMetaPressed
                val hasAnyMod = hasCmd || event.isAltPressed
                when {
                    event.key == Key.Escape -> DesktopBackDispatcher.dispatchBack()
                    event.key == Key.Spacebar && !hasAnyMod -> {
                        viewModel.toggleGroovePlay()
                        true
                    }
                    event.key == Key.G && hasCmd -> {
                        viewModel.rollActiveKit()
                        true
                    }
                    event.key == Key.E && hasCmd -> {
                        viewModel.requestDesktopPopup(DesktopPopupRequest.EXPORT)
                        true
                    }
                    event.key == Key.Comma && hasCmd -> {
                        viewModel.requestDesktopPopup(DesktopPopupRequest.OPTIONS)
                        true
                    }
                    event.key == Key.Z && hasCmd -> {
                        viewModel.undoSelectedPadEdit()
                        true
                    }
                    !hasAnyMod && PAD_KEY_MAP.containsKey(event.key) -> {
                        val padIdx = PAD_KEY_MAP.getValue(event.key)
                        viewModel.previewActivePad(padIdx, velocity = 115)
                        true
                    }
                    else -> false
                }
            }
        }
    ) {
        DesktopAppRoot(viewModel = viewModel, window = window)
    }
}

@Composable
private fun DesktopAppRoot(
    viewModel: RandomPadGeneratorViewModel,
    window: ComposeWindow
) {
    val folderPrefs = remember(viewModel.paths) { DesktopKeyValueStore(viewModel.paths, "desktop_folders") }

    DisposableEffect(viewModel) {
        onDispose { viewModel.release() }
    }

    DisposableEffect(window, viewModel) {
        val listener = object : DropTargetAdapter() {
            override fun drop(dtde: DropTargetDropEvent) {
                runCatching {
                    dtde.acceptDrop(DnDConstants.ACTION_COPY)
                    val transferable = dtde.transferable
                    if (transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                        @Suppress("UNCHECKED_CAST")
                        val files = transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>
                        val firstFile = files?.firstOrNull { it.isFile }
                        if (firstFile != null) {
                            when (firstFile.extension.lowercase()) {
                                "wav", "aif", "aiff", "mp3", "flac", "ogg", "m4a" ->
                                    viewModel.importAudioSample(FileDocumentSource(firstFile))
                                "zip" ->
                                    viewModel.restoreVault(FileDocumentSource(firstFile))
                            }
                        }
                    }
                    dtde.dropComplete(true)
                }.onFailure {
                    runCatching { dtde.dropComplete(false) }
                }
            }
        }
        val dropTarget = DropTarget(window, DnDConstants.ACTION_COPY, listener, true)
        onDispose {
            dropTarget.removeDropTargetListener(listener)
            window.dropTarget = null
        }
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
        fun detectSp404SdFolders(): List<File> {
            if (!System.getProperty("os.name").orEmpty().lowercase().contains("win")) return emptyList()
            val candidates = linkedSetOf<File>()
            for (root in File.listRoots()) {
                val relativePaths = listOf(
                    "ROLAND/SP-404MKII",
                    "ROLAND/SP-404MKII/SMPL",
                    "ROLAND/SMPL",
                    "ROLAND/SP404MKII",
                    "ROLAND/SP404MKII/SMPL"
                )
                for (relative in relativePaths) {
                    val candidate = File(root, relative)
                    if (candidate.isDirectory) candidates += candidate.absoluteFile
                }
            }
            return candidates.toList()
        }

        val detected = detectSp404SdFolders()
        if (detected.isNotEmpty()) {
            val root = detected.first()
            var useDetected = false
            SwingUtilities.invokeAndWait {
                JOptionPane.showConfirmDialog(
                    null,
                    "Carte SD SP-404MK2 détectée :\n${root.absolutePath}\n\nUtiliser ce dossier ?",
                    "404BOOM — Carte SD",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.QUESTION_MESSAGE
                ).let { useDetected = it == JOptionPane.YES_OPTION }
            }
            if (useDetected) {
                folderPrefs.commit(mapOf("last_folder" to root.absolutePath))
                return root
            }
        }

        val lastFolder = (folderPrefs.all()["last_folder"] as? String)?.let(::File)
            ?.takeIf { it.isDirectory }
        val chooser = JFileChooser().apply {
            dialogTitle = title
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            isAcceptAllFileFilterUsed = false
            if (lastFolder != null) currentDirectory = lastFolder
        }
        return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile?.also { folderPrefs.commit(mapOf("last_folder" to it.absolutePath)) }
        } else null
    }

    LaunchedEffect(viewModel) {
        viewModel.kitFilePicker.collect { asZip ->
            runCatching {
                if (asZip) {
                    val defaultName = viewModel.preparedLocalZipFilename() ?: error("No ZIP filename prepared")
                    val file = pickSaveFile("Export SP-404 Kit ZIP", defaultName)
                    viewModel.writeLocalZip(file?.let(::FileZipDestination))
                } else {
                    val dir = pickFolder("Select SP-404 Kit Export Folder")
                    viewModel.writeUnzippedKitToFolder(dir?.let(::FileFolderDestination))
                }
            }.onFailure { err ->
                viewModel.cancelPendingKitFileExport("FILE PICKER UNAVAILABLE: ${err.message ?: "ERROR"}")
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
        onLaunchTrXsOpenKit = {},
        onLaunchTrXsSaveKit = {},
        onLaunchTrXsExportSdZip = {},
        onLaunchTrXsShareSdZip = {},
        onLaunchTrXsAudioImport = {},
        onLaunchTrXsFolderImport = {}
    )
}
