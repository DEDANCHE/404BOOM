@file:kotlin.jvm.JvmName("AsciiSequencerExportActionsCommonKt")

package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.Composable
import com.dedanche.sp404companion.core.storage.PlatformDocumentSource
import com.dedanche.sp404companion.ui.viewmodel.SequencerSession

data class SequencerExportActions(
    val launchBin: (String) -> Unit,
    val launchBounce: (String) -> Unit,
    val launchStems: (String) -> Unit,
    val launchBinImport: () -> Unit,
)

@Composable
expect fun rememberSequencerExportActions(
    session: SequencerSession,
    onBinImport: (PlatformDocumentSource?) -> Unit
): SequencerExportActions
