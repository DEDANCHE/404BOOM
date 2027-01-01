package com.dedanche.sp404companion.ui.screens

import com.dedanche.sp404companion.ui.viewmodel.DirectRouting

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState

/** Inspect the stored PCM only. A hot endpoint can be deliberate for a loop. */
@Composable
internal fun ExportTailHint(state: GeneratorUiState, selected: Set<Int>?) {
    val pads = state.activePads
    val hot = remember(pads, state.exportStereo, selected) {
        pads.mapIndexedNotNull { index, slot ->
            if (selected != null && index !in selected) return@mapIndexedNotNull null
            val pad = slot.kitPad
            val stereo = if (state.exportStereo) pad.stereoPcm else null
            val samples = stereo ?: pad.pcm
            val channels = if (stereo != null) 2 else 1
            if (samples.size < channels * 2) return@mapIndexedNotNull null
            // -36 dBFS at the endpoint and sustained energy in the last millisecond.
            val loud = (1..channels).any { kotlin.math.abs(samples[samples.size - it].toInt()) >= 520 }
            if (!loud) return@mapIndexedNotNull null
            val width = minOf(48 * channels, samples.size)
            var energy = 0L
            for (j in samples.size - width until samples.size) {
                val x = samples[j].toLong()
                energy += x * x
            }
            if (energy >= 260L * 260 * width) index + 1 else null
        }
    }
    if (hot.isNotEmpty()) Text("CHECK PAD ENDS • " + hot.joinToString(" "),
        style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color(0xFFFFB86B))
}

internal fun DirectRouting.isStale(state: GeneratorUiState, bank: Char?): Boolean {
    val binding = scannedBank
    return !matchesSources(state) ||
        project != state.targetProject ||
        (binding != null && bank != null && binding != bank)
}

/** Allocation is a proposal. Device preflight remains authoritative. */
@Composable
internal fun UsbPadSelection(storage: LocalKitStorage, state: GeneratorUiState, bank: Char?, selected: DirectRouting?, change: (DirectRouting) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val available = state.activePads.mapIndexedNotNull { i, slot ->
        i.takeIf { slot.kitPad.pcm.isNotEmpty() && !slot.collectorMemoryDeferred && slot.collectorRecovery == null }
    }.toSet()
    val chosen = selected?.destinations?.keys ?: available
    val binding = selected?.scannedBank
    val stale = selected?.isStale(state, bank) ?: false
    OutlinedButton(onClick = { open = true }, enabled = !state.isExporting,
        modifier = Modifier.fillMaxWidth()) {
        Text(if (stale) "USB PADS • RESELECT" else "USB PADS  ${chosen.size}/${available.size}  •  ROUTE ${binding ?: ""}")
    }
    if (!open) return
    // Also invalidate a draft while an asynchronous routing load is running.
    val openedPads = remember { state.activePads.map { java.lang.ref.WeakReference(it.kitPad) } }
    val openedProject = remember { state.targetProject }
    val openedBank = remember { bank }
    if (openedProject != state.targetProject || openedBank != bank || state.isExporting ||
        openedPads.size != state.activePads.size ||
        openedPads.indices.any { openedPads[it].get() !== state.activePads[it].kitPad }) {
        LaunchedEffect(Unit) { open = false }
        return
    }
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
    val free = snapshot?.let { pads -> pads.indices.filter { pads[it].isEmpty } }.orEmpty()
    val scope = rememberCoroutineScope()
    var slot by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    val conflict = draft.values.distinct().size != draft.size
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(if (log) "USB HISTORY" else "USB  /  PAD ROUTING") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TextButton(onClick = { log = !log }) { Text(if (log) "BACK TO PADS" else "USB HISTORY") }
                if (log) {
                    val history by produceState<List<String>?>(null, storage) {
                        value = try { withContext(Dispatchers.IO) { storage.usbKitHistory().asReversed() } }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { listOf("HISTORY UNAVAILABLE") }
                    }
                    Text("DIRECT KITS  /  LAST 20")
                    history?.ifEmpty { listOf("NO SAVED TRANSFERS") }?.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                    if (state.usbJournal.isNotEmpty()) Text("LATEST SESSION")
                    state.usbJournal.forEach { Text(it) }
                } else {
                    if (stale) Text("Destination or source changed • review the new 1:1 mapping")
                    Text("SOURCE  •  number → destination")
                    repeat(4) { row ->
                        Row(Modifier.fillMaxWidth()) {
                            repeat(4) { col ->
                                val i = row * 4 + col
                                val toggle = {
                                    draft = if (i in draft) draft - i else draft + (i to i)
                                    source = null
                                }
                                val cell = Modifier.weight(1f).padding(2.dp).aspectRatio(1f)
                                if (i in draft) Button(onClick = toggle, modifier = cell, contentPadding = PaddingValues(0.dp)) {
                                    val dst = draft.getValue(i)
                                    Text(if (i == dst) "${i+1}" else "${i+1}→${dst+1}", maxLines = 1)
                                }
                                else OutlinedButton(onClick = toggle, enabled = i in available, modifier = cell,
                                    contentPadding = PaddingValues(0.dp)) { Text("${i+1}") }
                            }
                        }
                    }
                    Text(if (snapshot == null) "DESTINATION ${linked ?: bank ?: ""}  •  NOT SCANNED" else "DESTINATION $scanned  •  ! occupied at last scan")
                    val reverse = draft.entries.associate { it.value to it.key }
                    repeat(4) { row ->
                        Row(Modifier.fillMaxWidth()) {
                            repeat(4) { col ->
                                val dst = row * 4 + col
                                val src = reverse[dst]
                                val used = snapshot?.get(dst)?.isEmpty == false
                                val label = if (src == null) "${dst+1}" else "←${src+1}"
                                OutlinedButton(enabled = src != null, onClick = { source = src },
                                    modifier = Modifier.weight(1f).padding(1.dp).aspectRatio(1f),
                                    contentPadding = PaddingValues(0.dp)) {
                                    Text(label + if (used) "!" else "", maxLines = 1)
                                }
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
                    Row {
                        TextButton(enabled = !busy, onClick = { slot = slot % 3 + 1; feedback = "" }) { Text("MEM $slot") }
                        TextButton(enabled = !busy && draft.isNotEmpty() && !conflict, onClick = {
                            val routes = draft.toMap()
                            val target = linked
                            busy = true
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) { storage.saveRouting(slot, routes, target, state.targetProject) }
                                    feedback = "Saved MEM $slot"
                                } catch (e: CancellationException) { throw e }
                                catch (e: Exception) { feedback = e.message ?: "Save failed" }
                                finally { busy = false }
                            }
                        }) { Text("SAVE") }
                        TextButton(enabled = !busy, onClick = {
                            val before = draft
                            busy = true
                            scope.launch {
                                try {
                                    val (target, routes) = withContext(Dispatchers.IO) { storage.loadRouting(slot, state.targetProject) }
                                    check(target == null || bank == null || bank == target) { "Select bank $target" }
                                    check(available.containsAll(routes.keys)) { "Source pad missing" }
                                    check(before == draft) { "Routing changed • retry" }
                                    draft = routes
                                    linked = target
                                    source = null
                                    feedback = "Loaded MEM $slot • review before applying"
                                } catch (e: CancellationException) { throw e }
                                catch (e: Exception) { feedback = e.message ?: "Load failed" }
                                finally { busy = false }
                            }
                        }) { Text("LOAD") }
                    }
                    if (feedback.isNotEmpty()) Text(feedback)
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
        confirmButton = { TextButton(enabled = !busy && !log && !conflict && draft.isNotEmpty(), onClick = {
            change(DirectRouting(draft.toMap(), linked, state.targetProject,
                draft.keys.associateWith { java.lang.ref.WeakReference(state.activePads[it].kitPad) }))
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
