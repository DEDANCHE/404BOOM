package com.dedanche.sp404companion.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import android.net.Uri
import com.dedanche.sp404companion.ui.viewmodel.SequencerSession

internal data class SequencerExportActions(
    val launchMidi: (String) -> Unit,
    val launchBin: (String) -> Unit,
    val launchBounce: (String) -> Unit,
    val launchStems: (String) -> Unit,
    val launchBinImport: () -> Unit,
)

@Composable
internal fun rememberSequencerExportActions(
    session: SequencerSession,
    onBinImport: (Uri?) -> Unit
): SequencerExportActions {
    val midiLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/midi"),
        onResult = { session.writePatternExport(it, SequencerSession.PatternFile.MIDI) }
    )
    val binExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
        onResult = { session.writePatternExport(it, SequencerSession.PatternFile.BIN) }
    )
    val bounceExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/wav"),
        onResult = { session.writePatternExport(it, SequencerSession.PatternFile.WAV) }
    )
    val multipadExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
        onResult = { session.writePatternExport(it, SequencerSession.PatternFile.STEMS) }
    )
    val binImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), onResult = onBinImport)
    return SequencerExportActions(
        launchMidi = { midiLauncher.launch(it) },
        launchBin = { binExport.launch(it) },
        launchBounce = { bounceExport.launch(it) },
        launchStems = { multipadExport.launch(it) },
        launchBinImport = { binImport.launch(arrayOf("*/*")) }
    )
}
