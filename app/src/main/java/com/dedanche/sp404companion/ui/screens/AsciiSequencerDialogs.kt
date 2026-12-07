package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqProject
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.isEmptyCollectorSlot
import com.dedanche.sp404companion.ui.viewmodel.isFreeCollectorSlot

internal data class SeqConfirmation(val text: String, val action: () -> Unit)

internal data class SeqAudioExportBlocker(
    val requiredSounds: List<SeqAddress>,
    val retry: () -> Unit
)

@Composable
internal fun SeqBouncePadDialog(
    state: GeneratorUiState,
    colors: SeqColors,
    onPad: (Int, Int) -> Unit,
    dismiss: () -> Unit
) {
    var selectedBank by rememberSaveable { mutableIntStateOf(state.activeCollectorBankIndex) }
    val bank = selectedBank.coerceIn(0, state.collectorBanks.lastIndex.coerceAtLeast(0))
    val pads = state.collectorBanks.getOrNull(bank).orEmpty()
    AlertDialog(
        onDismissRequest = dismiss,
        title = { SeqText("BOUNCE TO [PADS] B${bank + 1}", colors.accent) },
        text = {
            Column(
                Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SeqKeyRow {
                    for (index in state.collectorBanks.indices) {
                        val free = state.collectorBanks[index].count { it.isFreeCollectorSlot() }
                        SeqKey("B${index + 1} · $free FREE", colors, selected = index == bank) {
                            selectedBank = index
                        }
                    }
                }
                AsciiPadGrid(Modifier.fillMaxWidth()) { index, modifier, compact ->
                    val slot = pads.getOrNull(index)
                    val free = slot?.isFreeCollectorSlot() == true
                    val label = when {
                        free -> "[EMPTY]"
                        slot?.collectorMemoryDeferred == true -> "[ON DISK]"
                        slot?.collectorRecovery != null -> "[UNREADABLE]"
                        else -> slot?.kitPad?.name.orEmpty()
                    }
                    SeqPad(
                        index + 1, index, label, colors, modifier, compact,
                        enabled = free,
                        highlighted = false,
                        filled = !free,
                        lit = false,
                        queued = false
                    ) {
                        onPad(bank, index)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("CLOSE") } },
        containerColor = colors.bg
    )
}

@Composable
internal fun SeqAudioExportDialog(
    blocker: SeqAudioExportBlocker,
    state: GeneratorUiState,
    project: SeqProject,
    colors: SeqColors,
    onLoadSounds: (Map<Int, Set<Int>>) -> Unit,
    onBankMap: (Int) -> Unit,
    dismiss: () -> Unit
) {
    var loadRequested by remember(blocker) { mutableStateOf(false) }
    val slots = blocker.requiredSounds.associateWith { address ->
        state.collectorBanks.getOrNull(project.collectorBank(address.bank))?.getOrNull(address.pad)
    }
    val unavailable = slots.filterValues { it == null || it.isEmptyCollectorSlot() }
    val onDisk = unavailable.filterValues { it?.collectorMemoryDeferred == true }.keys
        .groupBy { project.collectorBank(it.bank) }
        .mapValues { (_, sounds) -> sounds.map { it.pad }.toSet() }

    AlertDialog(
        onDismissRequest = dismiss,
        title = {
            SeqText(
                if (unavailable.isEmpty()) "AUDIO EXPORT READY" else "AUDIO EXPORT BLOCKED",
                colors.accent
            )
        },
        text = {
            Column(
                Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (unavailable.isEmpty()) {
                    SeqText("ALL REQUIRED SOUNDS LOADED", colors.fg)
                } else {
                    val byBank = unavailable.entries.groupBy { it.key.bank }
                    for ((bank, entries) in byBank) {
                        val source = project.collectorBank(bank)
                        SeqKey("${'A' + bank} → B${source + 1} · BANK MAP", colors) {
                            onBankMap(bank)
                        }
                        val byStatus = entries.groupBy { (_, slot) ->
                            when {
                                slot?.collectorMemoryDeferred == true -> "ON DISK"
                                slot?.collectorRecovery != null -> "UNREADABLE"
                                else -> "MISSING"
                            }
                        }
                        for ((status, sounds) in byStatus) {
                            SeqText("$status ${sounds.joinToString(" ") { it.key.label }}", colors.dim)
                        }
                    }
                    if (loadRequested) SeqText(state.statusMessage, colors.fg)
                }
            }
        },
        confirmButton = {
            if (unavailable.isEmpty()) {
                TextButton(onClick = { dismiss(); blocker.retry() }) { Text("RETRY EXPORT") }
            } else if (onDisk.isNotEmpty()) {
                TextButton(onClick = {
                    loadRequested = true
                    onLoadSounds(onDisk)
                }) { Text("LOAD SOUNDS") }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("CLOSE") } },
        containerColor = colors.bg
    )
}

@Composable
internal fun SeqConfirmDialog(
    request: SeqConfirmation,
    colors: SeqColors,
    details: (@Composable () -> Unit)? = null,
    dismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = dismiss,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SeqText(request.text, colors.fg)
                details?.invoke()
            }
        },
        confirmButton = {
            TextButton(onClick = { dismiss(); request.action() }) { Text("CONFIRM") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("CANCEL") } },
        containerColor = colors.bg
    )
}
