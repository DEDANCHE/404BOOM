package com.dedanche.sp404companion.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.dedanche.sp404companion.core.storage.PlatformDocumentSink
import com.dedanche.sp404companion.core.storage.PlatformDocumentSource
import com.dedanche.sp404companion.ui.viewmodel.SequencerSession
import java.io.InputStream
import java.io.OutputStream

@Composable
actual fun rememberSequencerExportActions(
    session: SequencerSession,
    onBinImport: (PlatformDocumentSource?) -> Unit
): SequencerExportActions {
    val context = LocalContext.current.applicationContext
    val binExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
        onResult = { uri ->
            val sink = uri?.let { u ->
                object : PlatformDocumentSink {
                    override fun openOutputStream(): OutputStream? =
                        runCatching { context.contentResolver.openOutputStream(u, "wt") }.getOrNull()
                            ?: context.contentResolver.openOutputStream(u)
                }
            }
            session.writePatternExport(sink, SequencerSession.PatternFile.BIN)
        }
    )
    val bounceExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/wav"),
        onResult = { uri ->
            val sink = uri?.let { u ->
                object : PlatformDocumentSink {
                    override fun openOutputStream(): OutputStream? =
                        runCatching { context.contentResolver.openOutputStream(u, "wt") }.getOrNull()
                            ?: context.contentResolver.openOutputStream(u)
                }
            }
            session.writePatternExport(sink, SequencerSession.PatternFile.WAV)
        }
    )
    val multipadExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
        onResult = { uri ->
            val sink = uri?.let { u ->
                object : PlatformDocumentSink {
                    override fun openOutputStream(): OutputStream? =
                        runCatching { context.contentResolver.openOutputStream(u, "wt") }.getOrNull()
                            ?: context.contentResolver.openOutputStream(u)
                }
            }
            session.writePatternExport(sink, SequencerSession.PatternFile.STEMS)
        }
    )
    val binImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val src = uri?.let { u ->
            object : PlatformDocumentSource {
                override val displayName: String = u.lastPathSegment?.substringAfterLast('/') ?: "PATTERN.BIN"
                override val sizeBytes: Long? = null
                override fun openInputStream(): InputStream? = context.contentResolver.openInputStream(u)
            }
        }
        onBinImport(src)
    }
    return SequencerExportActions(
        launchBin = { binExport.launch(it) },
        launchBounce = { bounceExport.launch(it) },
        launchStems = { multipadExport.launch(it) },
        launchBinImport = { binImport.launch(arrayOf("*/*")) }
    )
}
