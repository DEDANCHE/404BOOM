package com.dedanche.sp404companion.ui.screens

import com.dedanche.sp404companion.ui.viewmodel.DirectRouting

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState

/** Allocation is a proposal. Device preflight remains authoritative. */
@Composable
internal fun UsbPadSelection(state: GeneratorUiState, bank: Char?, selected: DirectRouting?, change: (DirectRouting) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val available = state.activePads.mapIndexedNotNull { i, slot ->
        i.takeIf { slot.kitPad.pcm.isNotEmpty() && !slot.collectorMemoryDeferred && slot.collectorRecovery == null }
    }.toSet()
    val chosen = selected?.destinations?.keys ?: available
    val binding = selected?.scannedBank
    val stale = !available.containsAll(chosen) || (selected != null && selected.project != state.targetProject) ||
        (binding != null && bank != null && binding != bank)
    OutlinedButton(onClick = { open = true }, enabled = !state.isExporting,
        modifier = Modifier.fillMaxWidth()) {
        Text(if (stale) "USB PADS • RESELECT" else "USB PADS  ${chosen.size}/${available.size}  •  ROUTE ${binding ?: ""}")
    }
    if (!open) return
    val scanned = state.hardwareInspectBank
    val snapshot = state.hardwareInspectResults.takeIf { it.size == 16 && (bank == null || bank == scanned) }
    var draft by remember(selected, available, stale) {
        mutableStateOf(chosen.intersect(available).associateWith {
            if (stale) it else selected?.destinations?.get(it) ?: it
        })
    }
    var linked by remember(stale, binding) { mutableStateOf(if (stale) null else binding) }
    var source by remember { mutableStateOf<Int?>(null) }
    var log by remember { mutableStateOf(false) }
    val free = snapshot?.indices?.filter { snapshot[it].isEmpty }.orEmpty()
    val conflict = draft.values.distinct().size != draft.size
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(if (log) "LAST USB KIT" else "USB  /  PAD ROUTING") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (state.usbJournal.isNotEmpty()) {
                    TextButton(onClick = { log = !log }) { Text(if (log) "BACK TO PADS" else "LAST TRANSFER") }
                }
                if (log) {
                    state.usbJournal.forEach { Text(it) }
                } else {
                    if (stale) Text("Destination or source changed • review the new 1:1 mapping")
                    Text("Sources • tap to include or remove")
                    repeat(4) { row ->
                        Row(Modifier.fillMaxWidth()) {
                            repeat(4) { col ->
                                val i = row * 4 + col
                                val toggle = {
                                    draft = if (i in draft) draft - i else draft + (i to i)
                                    source = null
                                }
                                val cell = Modifier.weight(1f).padding(2.dp).aspectRatio(1f)
                                if (i in draft) Button(onClick = toggle, modifier = cell, contentPadding = PaddingValues(0.dp)) { Text("${i+1}") }
                                else OutlinedButton(onClick = toggle, enabled = i in available, modifier = cell,
                                    contentPadding = PaddingValues(0.dp)) { Text("${i+1}") }
                            }
                        }
                    }
                    Row {
                        TextButton(onClick = { draft = available.associateWith { it }; linked = null; source = null }) { Text("ALL") }
                        TextButton(onClick = { draft = emptyMap(); linked = null; source = null }) { Text("NONE") }
                        TextButton(onClick = { draft = draft.keys.associateWith { it }; linked = null }) { Text("1:1") }
                    }
                    if (snapshot != null) {
                        TextButton(enabled = draft.isNotEmpty() && draft.size <= free.size, onClick = {
                            draft = draft.keys.sorted().zip(free).toMap()
                            linked = scanned
                            source = null
                        }) { Text("FIRST FREE • $scanned • ${free.size} OPEN") }
                    }
                    Text("Tap a route to change destination")
                    draft.keys.sorted().chunked(3).forEach { group ->
                        Row {
                            group.forEach { src ->
                                TextButton(modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp),
                                    onClick = { source = src }) { Text("${src+1} → ${draft.getValue(src)+1}") }
                            }
                        }
                    }
                    if (conflict) Text("Duplicate destination • select another pad")
                    if (linked != null) Text("Send only to bank $linked")
                    if (snapshot != null) {
                        Text("Last scan • $scanned")
                        snapshot.forEachIndexed { i, pad ->
                            Text("$scanned${i + 1}  " + if (pad.isEmpty) "FREE" else pad.name.ifBlank { "OCCUPIED" })
                        }
                    } else Text("Scan the destination bank to allocate free pads.")
                }
            }
        },
        confirmButton = { TextButton(enabled = !log && !conflict && draft.isNotEmpty(), onClick = {
            change(DirectRouting(draft.toMap(), linked, state.targetProject))
            open = false
        }) { Text("APPLY  ${draft.size}") } },
        dismissButton = { TextButton(onClick = { open = false }) { Text("CANCEL") } }
    )
    source?.let { src ->
        AlertDialog(onDismissRequest = { source = null }, title = { Text("PAD ${src+1} → DESTINATION") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Used routes swap. ! means occupied on last scan.")
                    repeat(4) { row ->
                        Row(Modifier.fillMaxWidth()) {
                            repeat(4) { col ->
                                val dst = row * 4 + col
                                val used = snapshot?.get(dst)?.isEmpty == false
                                OutlinedButton(modifier = Modifier.weight(1f).padding(1.dp).aspectRatio(1f),
                                    contentPadding = PaddingValues(0.dp), onClick = {
                                        val other = draft.entries.firstOrNull { it.value == dst && it.key != src }?.key
                                        val old = draft[src]
                                        if (old != null) {
                                            draft = draft.toMutableMap().apply {
                                                if (other != null) put(other, old)
                                                put(src, dst)
                                            }
                                        }
                                        source = null
                                    }) { Text("${dst+1}" + if (used) "!" else "") }
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { source = null }) { Text("CANCEL") } })
    }
}
