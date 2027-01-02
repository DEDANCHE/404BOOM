package com.dedanche.sp404companion.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.window.WindowPosition
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.storage.PlatformServices
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.ui.screens.AsciiGeneratorScreen
import com.dedanche.sp404companion.ui.screens.DesktopBackDispatcher
import com.dedanche.sp404companion.ui.screens.cycleDesktopTheme
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
import com.dedanche.sp404companion.ui.viewmodel.DesktopPopupRequest
import com.dedanche.sp404companion.ui.viewmodel.EngineTab
import com.dedanche.sp404companion.ui.viewmodel.receivePerformance
import kotlinx.coroutines.cancel
import com.dedanche.sp404companion.ui.viewmodel.mutateSelectedPad
import com.dedanche.sp404companion.ui.viewmodel.redoSelectedPadEdit
import com.dedanche.sp404companion.ui.viewmodel.rerollSelectedPad
import com.dedanche.sp404companion.ui.viewmodel.undoSelectedPadEdit
import java.awt.FileDialog
import java.awt.Frame
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDropEvent
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import javax.swing.JFileChooser
import javax.swing.JOptionPane
import javax.swing.SwingUtilities
import kotlin.math.roundToInt

fun main() = application {
    val scope = remember {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    }
    DisposableEffect(Unit) {
        onDispose { scope.cancel() }
    }
    val paths = remember { DesktopPaths.create() }
    val windowPrefs = remember(paths) { DesktopKeyValueStore(paths, "desktop_window") }
    val savedWindowMap = remember(windowPrefs) { windowPrefs.all() }
    val screens = remember { usableScreens() }
    val bounds = remember { restoreWindowBounds(savedWindowMap, screens) }
    val savedMaximized = remember(savedWindowMap) {
        (savedWindowMap["maximized"] as? Boolean) ?: false
    }
    val windowState = rememberWindowState(
        width = bounds.width.dp,
        height = bounds.height.dp,
        position = WindowPosition.Absolute(bounds.x.dp, bounds.y.dp),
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
            audioDecoder = JvmAudioDecoder(),
            audioBridge = DesktopAudioPlatformBridge(trXsAudio, ioPrefs),
            exporter = JvmSp404UsbBackend(exportPrefs),
            trXsAudioFactory = { trXsAudio },
            rolandUsbMidi = JvmTrXsMidiBackend(),
            midiTrigger = JvmSp404MidiBackend(prefs = ioPrefs),
            powerMonitor = DesktopUsbPowerBackend(),
            performanceMidiInputFactory = { onPerformance ->
                JvmPerformanceMidiInputBackend(onPerformance)
            }
        )
        RandomPadGeneratorViewModel(services, scope,
            localFileExportOnly = !System.getProperty("os.name").startsWith("Windows", ignoreCase = true),
            independentMidiPort = true)
    }

    var closing by remember { mutableStateOf(false) }
    val quickWavs = remember { QuickWavQueue() }
    Window(
        onCloseRequest = close@{
            if (closing) return@close
            if (viewModel.state.value.isExporting || viewModel.state.value.isChoppingSample || viewModel.vaultWritePending) {
                viewModel.setStatusMessage("WAIT FOR THE CURRENT SAVE, EXPORT OR RENDER TO FINISH")
                return@close
            }
            closing = true
            viewModel.setPreviewForeground(false)
            val position = windowState.position
            val positionMap = when {
                windowState.placement == WindowPlacement.Floating &&
                    !windowState.isMinimized &&
                    position is WindowPosition.Absolute -> mapOf(
                    "x_dp" to position.x.value.roundToInt(),
                    "y_dp" to position.y.value.roundToInt()
                )
                else -> emptyMap()
            }
            val floating = windowState.placement == WindowPlacement.Floating && !windowState.isMinimized
            val sizeMap = if (floating) mapOf(
                "width_dp" to windowState.size.width.value.roundToInt(),
                "height_dp" to windowState.size.height.value.roundToInt()
            ) else emptyMap()
            val maximized = windowState.placement == WindowPlacement.Maximized
            scope.launch {
                try {
                    val windowSaved = withContext(Dispatchers.IO) {
                        runCatching { windowPrefs.commit(mapOf("maximized" to maximized) + sizeMap + positionMap) }
                            .getOrDefault(false)
                    }
                    quickWavs.last?.join()
                    val saved = viewModel.awaitPendingSaves()
                    if (!saved || !windowSaved || quickWavs.failed) {
                        JOptionPane.showMessageDialog(null,
                            listOfNotNull(
                                if (!saved) "Session, TR kit or MIDI profile save failed." else null,
                                if (!windowSaved) "Window settings could not be saved." else null,
                                if (quickWavs.failed) "A quick WAV export failed." else null
                            ).joinToString("\n"),
                            "404BOOM • Closing", JOptionPane.WARNING_MESSAGE)
                    }
                } finally {
                    runCatching { viewModel.release() }
                    exitApplication()
                }
            }
        },
        state = windowState,
        enabled = !closing,
        title = if (closing) "404BOOM — Saving…" else "404BOOM — SP-404MK2 Companion (Desktop)",
        onPreviewKeyEvent = { event ->
            if (event.key == Key.Tab && event.isCtrlPressed && !event.isAltPressed &&
                !DesktopBackDispatcher.hasOpenHandlers) {
                if (event.type == KeyEventType.KeyDown) {
                    viewModel.updateOptions(theme = viewModel.state.value.asciiTheme.cycleDesktopTheme(event.isShiftPressed))
                }
                true
            } else false
        },
        onKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) {
                false
            } else {
                val hasCmd = event.isCtrlPressed || event.isMetaPressed
                val hasAnyMod = hasCmd || event.isAltPressed
                val inSlicer = viewModel.state.value.activeTab == EngineTab.SLICER_TAB_ID
                val inTrXs = viewModel.state.value.isTrXsTab
                when {
                    event.key == Key.Escape -> DesktopBackDispatcher.dispatchBack()
                    DesktopBackDispatcher.hasOpenHandlers -> false
                    inSlicer || inTrXs -> false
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
                    event.key == Key.Z && hasCmd && event.isShiftPressed -> {
                        if (!viewModel.state.value.isExporting) viewModel.redoSelectedPadEdit()
                        true
                    }
                    event.key == Key.Y && hasCmd -> {
                        if (!viewModel.state.value.isExporting) viewModel.redoSelectedPadEdit()
                        true
                    }
                    event.key == Key.Z && hasCmd -> {
                        if (!viewModel.state.value.isExporting) viewModel.undoSelectedPadEdit()
                        true
                    }
                    event.key == Key.Spacebar && !hasAnyMod -> {
                        if (event.isShiftPressed) {
                            viewModel.previewPlayer.releaseAll()
                        } else {
                            viewModel.previewActivePad(viewModel.state.value.selectedPadIndex.coerceIn(0, 15))
                        }
                        true
                    }
                    event.key == Key.R && hasCmd -> {
                        if (!viewModel.state.value.isExporting) viewModel.rerollSelectedPad()
                        true
                    }
                    event.key == Key.M && hasCmd -> {
                        if (!viewModel.state.value.isExporting) viewModel.mutateSelectedPad()
                        true
                    }
                    event.key == Key.L && hasCmd -> {
                        if (!viewModel.state.value.isExporting) {
                            val idx = viewModel.state.value.selectedPadIndex.coerceIn(0, 15)
                            viewModel.toggleActivePadLock(idx)
                        }
                        true
                    }
                    event.key == Key.S && hasCmd -> {
                        if (!closing) exportSelectedPadQuickWav(viewModel, quickWavs)
                        true
                    }
                    !hasAnyMod && (
                        event.key == Key.DirectionLeft ||
                            event.key == Key.DirectionRight ||
                            event.key == Key.DirectionUp ||
                            event.key == Key.DirectionDown
                        ) -> {
                        val cur = viewModel.state.value.selectedPadIndex.coerceIn(0, 15)
                        val next = when (event.key) {
                            Key.DirectionLeft -> (cur + 15) % 16
                            Key.DirectionRight -> (cur + 1) % 16
                            Key.DirectionUp -> (cur + 12) % 16
                            else -> (cur + 4) % 16
                        }
                        viewModel.selectPadForTweaking(next)
                        true
                    }
                    else -> false
                }
            }
        }
    ) {
        DisposableEffect(window) {
            window.minimumSize = java.awt.Dimension(
                minOf(800, screens.minOf { it.width }), minOf(600, screens.minOf { it.height })
            )
            onDispose { }
        }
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
                        val cachePrefix = runCatching { viewModel.paths.cacheDir.canonicalPath }.getOrNull()
                        val droppedFiles = files.orEmpty().filter { file ->
                            if (!file.isFile) return@filter false
                            if (cachePrefix != null) {
                                val canon = runCatching { file.canonicalPath }.getOrNull()
                                if (canon != null && canon.startsWith(cachePrefix)) return@filter false
                            }
                            true
                        }
                        val audioExts = setOf("wav", "aif", "aiff", "mp3", "flac", "ogg", "m4a")
                        val audioFiles = droppedFiles.filter { it.extension.lowercase(Locale.ROOT) in audioExts }
                        val trXsKitFile = droppedFiles.firstOrNull {
                            val ext = it.extension.lowercase(Locale.ROOT)
                            ext == "t8k" || ext == "t6k"
                        }
                        if (trXsKitFile != null) {
                            viewModel.openTrXsKit(FileDocumentSource(trXsKitFile), switchToTrXsTab = true)
                        } else if (audioFiles.isNotEmpty()) {
                            viewModel.importAudioFiles(audioFiles.map(::FileDocumentSource))
                        } else {
                            droppedFiles.firstOrNull { it.extension.lowercase(Locale.ROOT) == "zip" }?.let { zipFile ->
                                viewModel.restoreVault(FileDocumentSource(zipFile))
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
        val dialog = FileDialog(window as Frame?, title, FileDialog.SAVE)
        return try {
            dialog.file = defaultName
            dialog.isVisible = true
            val dir = dialog.directory ?: return null
            val name = dialog.file ?: return null
            File(dir, name)
        } finally {
            dialog.dispose()
        }
    }

    fun pickOpenFile(title: String): File? {
        val dialog = FileDialog(window as Frame?, title, FileDialog.LOAD)
        return try {
            dialog.isVisible = true
            val dir = dialog.directory ?: return null
            val name = dialog.file ?: return null
            File(dir, name)
        } finally {
            dialog.dispose()
        }
    }

    fun pickFolder(title: String): File? {
        fun detectSp404SdFolders(): List<File> {
            if (!System.getProperty("os.name").orEmpty().lowercase().contains("win")) return emptyList()
            val candidates = linkedSetOf<File>()
            for (root in File.listRoots()) {
                if (!runCatching { root.exists() }.getOrDefault(false)) continue
                val relativePaths = listOf(
                    "ROLAND/SP-404MKII",
                    "ROLAND/SP-404MKII/SMPL",
                    "ROLAND/SMPL",
                    "ROLAND/SP404MKII",
                    "ROLAND/SP404MKII/SMPL"
                )
                for (relative in relativePaths) {
                    val candidate = File(root, relative)
                    if (runCatching { candidate.isDirectory }.getOrDefault(false)) {
                        candidates += candidate.absoluteFile
                    }
                }
            }
            return candidates.toList()
        }

        val detected = detectSp404SdFolders()
        if (detected.isNotEmpty()) {
            val root = detected.first()
            var useDetected = false
            val confirmAction = {
                JOptionPane.showConfirmDialog(
                    window,
                    "SP-404MK2 SD card detected:\n${root.absolutePath}\n\nUse this folder?",
                    "404BOOM — SD Card",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.QUESTION_MESSAGE
                ).let { useDetected = it == JOptionPane.YES_OPTION }
            }
            if (SwingUtilities.isEventDispatchThread()) {
                confirmAction()
            } else {
                SwingUtilities.invokeAndWait(confirmAction)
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
        return if (chooser.showOpenDialog(window) == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile?.also { folderPrefs.commit(mapOf("last_folder" to it.absolutePath)) }
        } else null
    }

    LaunchedEffect(viewModel) {
        viewModel.kitFilePicker.collect { asZip ->
            runCatching {
                if (asZip) {
                    val defaultName = viewModel.preparedLocalZipFilename() ?: error("No ZIP filename prepared")
                    val file = pickSaveFile("Export SP-404 Kit ZIP", defaultName)
                    viewModel.writeLocalZip(file?.let { FileZipDestination(it) })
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
        onRequestUsbPermission = { _, bank ->
            viewModel.finishKitUsbPermission(bank, null)
            viewModel.notifyUsbPermissionDenied("USB PORT CHANGED • RECONNECT ONE SP-404MKII")
        },
        onRequestBatchUsbPermission = { _ -> viewModel.notifyUsbPermissionDenied("USB PORT CHANGED • RECONNECT ONE SP-404MKII") },
        onLaunchBatchZipExport = {
            val defaultName = viewModel.prepareBatchZipFilename()
            val file = pickSaveFile("Export Batch SP-404 ZIP", defaultName)
            viewModel.writeBatchZip(file?.let { FileZipDestination(it) })
        },
        onLaunchBatchUnzippedExport = {
            viewModel.prepareBatchFolderExport()
            val dir = pickFolder("Select Batch Export Folder")
            viewModel.writeBatchUnzippedToFolder(dir?.let(::FileFolderDestination))
        },
        onLaunchVaultBackup = {
            val file = pickSaveFile("Backup Vault ZIP", "404BOOM_VAULT_BACKUP.zip")
            viewModel.writeVaultBackup(file?.let { FileZipDestination(it, verifyVault = true) })
        },
        onLaunchActiveKitPack = {
            val file = viewModel.prepareActiveKitPack()?.let { pickSaveFile("Export Active Kit Pack", it) }
            viewModel.writeActiveKitPack(file?.let { FileZipDestination(it, verifyVault = true) })
        },
        onLaunchVaultRestore = {
            val file = pickOpenFile("Restore Vault ZIP")
            viewModel.restoreVault(file?.let(::FileDocumentSource))
        },
        onLaunchAudioImport = {
            val picker = FileDialog(window as Frame?, "Import Audio Samples", FileDialog.LOAD)
            try {
                picker.isMultipleMode = true
                picker.isVisible = true
                viewModel.importAudioFiles(picker.files.map(::FileDocumentSource))
            } finally {
                picker.dispose()
            }
        },
        onLaunchSmpBankPull = {
            val dir = pickFolder("Select SP-404 SD Export Folder")
            viewModel.pullSp404SmpBankFromFolder(dir?.let(::FileFolderDestination))
        },
        onRequestHardwareScanUsbPermission = { _, _ -> viewModel.notifyUsbPermissionDenied("USB SCAN • RECONNECT ONE SP-404MKII") },
        onLaunchTrXsOpenKit = {
            val file = pickOpenFile("Open TR-8S / TR-6S Kit (.t8k / .t6k)")
            viewModel.openTrXsKit(file?.let(::FileDocumentSource))
        },
        onLaunchTrXsSaveKit = {
            val defaultName = viewModel.prepareTrXsKitSave() ?: return@AsciiGeneratorScreen
            val file = pickSaveFile("Save TR-8S / TR-6S Kit", defaultName)
            viewModel.saveTrXsKit(file?.let(::FileDocumentSink))
        },
        onLaunchTrXsExportSdZip = {
            val defaultName = viewModel.prepareTrXsSdZipExport() ?: return@AsciiGeneratorScreen
            val file = pickSaveFile("Export TR-XS SD Card ZIP", defaultName)
            viewModel.exportTrXsSdZip(file?.let(::FileDocumentSink))
        },
        onLaunchTrXsShareSdZip = {
            viewModel.buildTrXsShareZip { zipFile, _ ->
                runCatching {
                    val parent = zipFile.parentFile ?: zipFile
                    if (java.awt.Desktop.isDesktopSupported()) {
                        java.awt.Desktop.getDesktop().open(parent)
                    }
                }
            }
        },
        onLaunchTrXsAudioImport = {
            val file = pickOpenFile("Import Audio Sample into TR-XS Pad")
            viewModel.loadTrXsSample(file?.let(::FileDocumentSource))
        },
        onLaunchTrXsFolderImport = {
            val dir = pickFolder("Import Sample Folder into TR-XS Kit")
            viewModel.loadTrXsSampleFolder(dir?.let(::FileFolderSource))
        }
    )
}

private class QuickWavQueue {
    var last: kotlinx.coroutines.Job? = null
    @Volatile var failed = false
}

private fun exportSelectedPadQuickWav(viewModel: RandomPadGeneratorViewModel, queue: QuickWavQueue) {
    val state = viewModel.state.value
    val padIdx = state.selectedPadIndex.coerceIn(0, 15)
    val slot = state.activePads.getOrNull(padIdx) ?: return
    val pad = slot.kitPad
    val wantStereo = state.exportStereo && (pad.stereoPcm?.isNotEmpty() == true || pad.malletPatch != null)
    val baseSamples = if (wantStereo && pad.malletPatch == null) pad.stereoPcm!!.copyOf()
        else if (!wantStereo) pad.pcm.copyOf()
        else null
    if (!wantStereo && baseSamples!!.isEmpty()) return
    val channels = if (wantStereo) 2 else 1
    val safeName = pad.name
        .uppercase(Locale.ROOT)
        .replace(Regex("[^A-Z0-9_-]+"), "_")
        .trim('_')
        .ifBlank { "PAD_%02d".format(Locale.ROOT, padIdx + 1) }
    val desktopDir = File(System.getProperty("user.home"), "Desktop")
    val outDir = File(if (desktopDir.isDirectory) desktopDir else File(System.getProperty("user.home")), "404BOOM_Exports")
    val previous = queue.last
    queue.last = viewModel.viewModelScope.launch(Dispatchers.IO) {
        previous?.join()
        try {
            val samples = baseSamples ?: run {
                val (stereoFloat, ch) = com.dedanche.sp404companion.core.audio.KitShaper.resolvePadFloatForExport(
                    pad, listOf(pad), null, exportStereo = true, checkCancelled = {}
                )
                if (ch != 2 || stereoFloat.isEmpty()) return@launch
                ShortArray(stereoFloat.size) { i ->
                    val s = if (stereoFloat[i].isFinite()) stereoFloat[i].coerceIn(-1f, 1f) else 0f
                    (s * 32767f).roundToInt().toShort()
                }
            }
            if (samples.isEmpty()) return@launch
            outDir.mkdirs()
            val baseName = "%02d_%s".format(Locale.ROOT, padIdx + 1, safeName)
            val dataSize = samples.size * 2
            val sampleRate = 48000
            val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
            buf.put("RIFF".toByteArray(Charsets.US_ASCII))
            buf.putInt(36 + dataSize)
            buf.put("WAVE".toByteArray(Charsets.US_ASCII))
            buf.put("fmt ".toByteArray(Charsets.US_ASCII))
            buf.putInt(16)
            buf.putShort(1)
            buf.putShort(channels.toShort())
            buf.putInt(sampleRate)
            buf.putInt(sampleRate * channels * 2)
            buf.putShort((channels * 2).toShort())
            buf.putShort(16)
            buf.put("data".toByteArray(Charsets.US_ASCII))
            buf.putInt(dataSize)
            for (s in samples) buf.putShort(s)
            val tmpFile = File.createTempFile("404boom_wav_", ".tmp", outDir)
            val outFile = try {
                tmpFile.writeBytes(buf.array())
                publishQuickWav(tmpFile, outDir, baseName)
            } finally {
                tmpFile.delete()
            }
            queue.failed = false
            viewModel.setStatusMessage("EXPORTED WAV: ${outFile.name}")
            val isWindows = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT).contains("win")
            if (isWindows) {
                runCatching { ProcessBuilder("explorer.exe", "/select,", outFile.absolutePath).start() }
            }
        } catch (e: Exception) {
            queue.failed = true
            viewModel.setStatusMessage("WAV EXPORT FAILED: ${e.message ?: "IO ERROR"}")
        }
    }
}

private fun publishQuickWav(tmp: File, directory: File, base: String): File {
    var suffix = 1
    while (true) {
        val target = File(directory, if (suffix == 1) "$base.wav" else "${base}_$suffix.wav")
        try {
            java.nio.file.Files.move(tmp.toPath(), target.toPath())
            return target
        } catch (_: java.nio.file.FileAlreadyExistsException) {
            suffix++
        }
    }
}
