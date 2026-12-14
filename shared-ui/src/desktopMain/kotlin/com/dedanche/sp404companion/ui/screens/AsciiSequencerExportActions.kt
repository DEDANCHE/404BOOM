package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.Composable
import com.dedanche.sp404companion.core.storage.PlatformDocumentSink
import com.dedanche.sp404companion.core.storage.PlatformDocumentSource
import com.dedanche.sp404companion.ui.viewmodel.SequencerSession
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

@Composable
actual fun rememberSequencerExportActions(
    session: SequencerSession,
    onBinImport: (PlatformDocumentSource?) -> Unit
): SequencerExportActions {
    fun pickSaveFile(title: String, defaultName: String): PlatformDocumentSink? {
        val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE).apply {
            file = defaultName
            isVisible = true
        }
        val dir = dialog.directory ?: return null
        val name = dialog.file ?: return null
        val target = File(dir, name)
        return object : PlatformDocumentSink {
            override fun openOutputStream(): OutputStream? {
                target.parentFile?.mkdirs()
                return FileOutputStream(target)
            }
        }
    }

    fun pickOpenFile(title: String): PlatformDocumentSource? {
        val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD).apply {
            isVisible = true
        }
        val dir = dialog.directory ?: return null
        val name = dialog.file ?: return null
        val target = File(dir, name)
        return object : PlatformDocumentSource {
            override val displayName: String get() = target.name
            override val sizeBytes: Long? get() = if (target.exists()) target.length() else null
            override fun openInputStream(): InputStream? = if (target.isFile) FileInputStream(target) else null
        }
    }

    return SequencerExportActions(
        launchBin = { defaultName -> session.writePatternExport(pickSaveFile("Export PATTERN.BIN", defaultName), SequencerSession.PatternFile.BIN) },
        launchBounce = { defaultName -> session.writePatternExport(pickSaveFile("Export Pattern WAV", defaultName), SequencerSession.PatternFile.WAV) },
        launchStems = { defaultName -> session.writePatternExport(pickSaveFile("Export Pattern Stems ZIP", defaultName), SequencerSession.PatternFile.STEMS) },
        launchBinImport = { onBinImport(pickOpenFile("Import PATTERN.BIN")) }
    )
}
