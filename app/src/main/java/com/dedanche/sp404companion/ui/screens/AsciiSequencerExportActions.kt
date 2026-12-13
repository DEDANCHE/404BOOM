package com.dedanche.sp404companion.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.dedanche.sp404companion.core.storage.PlatformDocumentSource
import com.dedanche.sp404companion.core.storage.asDocumentSink
import com.dedanche.sp404companion.core.storage.asDocumentSource
import com.dedanche.sp404companion.ui.viewmodel.SequencerSession

internal data class SequencerExportActions(
    val launchBin: (String) -> Unit,
    val launchBounce: (String) -> Unit,
    val launchStems: (String) -> Unit,
    val launchBinImport: () -> Unit,
)

@Composable
internal fun rememberSequencerExportActions(
    session: SequencerSession,
    onBinImport: (PlatformDocumentSource?) -> Unit
): SequencerExportActions {
    val context = LocalContext.current
    val binExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
        onResult = { session.writePatternExport(it?.asDocumentSink(context), SequencerSession.PatternFile.BIN) }
    )
    val bounceExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/wav"),
        onResult = { session.writePatternExport(it?.asDocumentSink(context), SequencerSession.PatternFile.WAV) }
    )
    val multipadExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
        onResult = { session.writePatternExport(it?.asDocumentSink(context), SequencerSession.PatternFile.STEMS) }
    )
    val binImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        onBinImport(uri?.asDocumentSource(context, "PATTERN.BIN"))
    }
    return SequencerExportActions(
        launchBin = { binExport.launch(it) },
        launchBounce = { bounceExport.launch(it) },
        launchStems = { multipadExport.launch(it) },
        launchBinImport = { binImport.launch(arrayOf("*/*")) }
    )
}
