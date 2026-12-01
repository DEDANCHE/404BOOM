package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dedanche.sp404companion.core.seq.SEQ_BANKS
import com.dedanche.sp404companion.core.seq.SEQ_PADS
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqGenRole
import com.dedanche.sp404companion.core.seq.SeqGenStyle
import com.dedanche.sp404companion.core.seq.SeqGrooveGenerator
import com.dedanche.sp404companion.core.seq.SeqProject
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.SequencerSession
import kotlin.random.Random

private const val AUTO_PAD = -2
private const val NO_PAD = -1

@Composable
internal fun AsciiSeqGenerator(
    state: GeneratorUiState,
    project: SeqProject,
    session: SequencerSession,
    transport: SequencerSession.Transport,
    bank: Int,
    onBank: (Int) -> Unit,
    colors: SeqColors,
    onLoadCollectorBank: (Int) -> Unit = {}
) {
    var selectedStyle by rememberSaveable { mutableStateOf(SeqGenStyle.BOOM_BAP) }
    var choosingStyle by rememberSaveable { mutableStateOf(false) }
    var savedDraft by rememberSaveable { mutableStateOf<IntArray?>(null) }
    var bpm by rememberSaveable { mutableIntStateOf(SeqGenStyle.BOOM_BAP.bpm) }
    var swing by rememberSaveable { mutableIntStateOf(SeqGenStyle.BOOM_BAP.swing) }
    var bars by rememberSaveable { mutableIntStateOf(4) }
    var variation by rememberSaveable { mutableIntStateOf(50) }
    var choosingRole by rememberSaveable(bank) { mutableStateOf<SeqGenRole?>(null) }
    val roleCount = SeqGenRole.entries.size
    val assignmentStart = bank * roleCount
    val assignmentCount = SEQ_BANKS * roleCount
    var assignments by rememberSaveable {
        mutableStateOf(IntArray(assignmentCount) { AUTO_PAD })
    }
    fun copyAssignments(): IntArray = if (assignments.size == assignmentCount) assignments.copyOf()
        else IntArray(assignmentCount) { AUTO_PAD }
    var showDestination by rememberSaveable { mutableStateOf(false) }
    var destinationBank by rememberSaveable { mutableIntStateOf(bank) }
    var target by rememberSaveable { mutableIntStateOf(NO_PAD) }
    val draft by session.generatedDraft.collectAsState()
    val current = draft
    // Persist the deterministic recipe so the destination picker can recover the same pattern.
    LaunchedEffect(current) {
        if (current != null) {
            savedDraft = intArrayOf(current.style.ordinal, current.sourceBank, current.pattern.bpm, current.pattern.swing,
                current.pattern.bars, current.seed, current.variation) +
                SeqGenRole.entries.map { current.roles[it] ?: NO_PAD }.toIntArray()
        } else {
            val recipe = savedDraft?.takeIf { it.size == 7 + roleCount } ?: return@LaunchedEffect
            val style = SeqGenStyle.entries.getOrNull(recipe[0]) ?: return@LaunchedEffect
            val sourceBank = recipe[1].takeIf { it in 0 until SEQ_BANKS } ?: return@LaunchedEffect
            val draftRoles = SeqGenRole.entries.mapNotNull { role ->
                recipe[7 + role.ordinal].takeIf { it in 0 until SEQ_PADS }?.let { role to it }
            }.toMap()
            if (draftRoles.isNotEmpty()) {
                session.setGeneratedDraft(
                    SeqGrooveGenerator.generate(style, sourceBank, draftRoles, recipe[2], recipe[3], recipe[4], recipe[5], recipe[6])
                )
            }
        }
    }
    val source = state.collectorBanks.getOrNull(project.collectorBank(bank)).orEmpty()
    val sounds = remember(source) { source.mapNotNull { slot ->
        slot.kitPad.takeIf { it.pcm.isNotEmpty() }?.let { slot.index to it }
    }.toMap() }
    val roles = remember(sounds, bank, assignments) {
        val configured = SeqGenRole.entries.associateWith { role ->
            assignments.getOrElse(assignmentStart + role.ordinal) { AUTO_PAD }
        }
        val manual = configured.filterValues { it in sounds }
        val automaticRoles = configured.filterValues { it == AUTO_PAD }.keys
        manual + SeqGrooveGenerator.assign(sounds - manual.values.toSet(), automaticRoles)
    }
    val previewing = transport.playingDraft || transport.queuedDraft
    val hasDraft = current?.pattern?.events?.isNotEmpty() == true
    val canSave = hasDraft && !transport.queuedDraft
    val settingsChanged = current != null && (
        current.style != selectedStyle || current.sourceBank != bank || current.roles != roles ||
            current.pattern.bpm != bpm || current.pattern.swing != swing || current.pattern.bars != bars ||
            current.variation != variation
        )

    SeqKey(selectedStyle.label, colors, selected = true) { choosingStyle = true }
    if (choosingStyle) {
        AlertDialog(
            onDismissRequest = { choosingStyle = false },
            containerColor = colors.bg,
            title = { SeqText("STYLE", colors.accent) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (style in SeqGenStyle.entries) {
                        SeqKey(style.label, colors, selected = selectedStyle == style) {
                            if (selectedStyle != style) {
                                selectedStyle = style
                                bpm = style.bpm
                                swing = style.swing
                            }
                            choosingStyle = false
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosingStyle = false }) { Text("CANCEL") } }
        )
    }
    val mappedCollectorBank = project.collectorBank(bank)
    val isDeferred = state.collectorBanks.getOrNull(mappedCollectorBank)?.any { it.collectorMemoryDeferred } == true
    LaunchedEffect(mappedCollectorBank, isDeferred) {
        if (isDeferred) onLoadCollectorBank(mappedCollectorBank)
    }
    val soundsLabel = if (mappedCollectorBank == bank) "SOUNDS" else "SOUNDS (B${mappedCollectorBank + 1})"
    SeqBankKeys(soundsLabel, bank, onBank, colors)
    if (isDeferred) SeqText("LOADING SOUNDS FROM DISK…", colors.accent)
    else if (sounds.isEmpty()) SeqText("ADD SOUNDS TO B${mappedCollectorBank + 1} IN [PADS]", colors.dim)
    SeqAdjust("BPM", bpm.toString(), colors) { bpm = (bpm + it).coerceIn(40, 200) }
    SeqAdjust("SHUFFLE", swing.toString(), colors) { swing = (swing + it).coerceIn(-50, 50) }
    SeqAdjust("LENGTH", bars.toString(), colors) { bars = (bars + it).coerceIn(1, 64) }
    SeqAdjust("VARIATION", "$variation%", colors) { variation = (variation + it * 10).coerceIn(0, 100) }
    if (sounds.isNotEmpty()) {
        SeqKey("AUTO MAP", colors) {
            assignments = copyAssignments().apply { fill(AUTO_PAD, assignmentStart, assignmentStart + roleCount) }
        }
        for (role in SeqGenRole.entries) {
            val pad = roles[role]
            val description = if (pad == null) "OFF" else "${SeqAddress(bank, pad).label} ${sounds.getValue(pad).name}"
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                SeqKey(role.label, colors) { choosingRole = role }
                SeqText(description, colors.fg, maxLines = 1)
            }
        }
    }
    SeqKeyRow {
        val generating = current == null || settingsChanged
        SeqKey(if (generating) "GENERATE" else "REROLL", colors,
            enabled = !transport.queuedDraft && roles.isNotEmpty() && (generating || variation > 0)) {
            val seed = if (current == null || settingsChanged) Random.nextInt()
                else SeqGrooveGenerator.rerollSeed(current.seed, Random.Default)
            if (!hasDraft) showDestination = false
            session.setGeneratedDraft(SeqGrooveGenerator.generate(selectedStyle, bank, roles, bpm, swing, bars, seed, variation))
        }
        SeqKey(if (previewing) "STOP" else "PLAY", colors, selected = previewing,
            enabled = previewing || hasDraft) {
            if (previewing) session.stop() else session.previewGenerated()
        }
        SeqKey("SAVE", colors, enabled = canSave) {
            destinationBank = current?.sourceBank ?: bank
            target = NO_PAD
            showDestination = true
        }
    }
    current?.let {
        if (it.pattern.events.isEmpty()) SeqText("ASSIGN MORE SOUNDS FOR THIS STYLE", colors.accent)
        else SeqText("${it.style.label} · ${'A' + it.sourceBank} · ${it.pattern.bpm} BPM · " +
            "${it.pattern.bars} BAR · ${it.pattern.events.size} HITS · VAR ${it.variation}%", colors.accent)
        if (settingsChanged) SeqText("GENERATE TO APPLY SETTINGS", colors.dim)
    }

    choosingRole?.let { role ->
        fun assignPad(pad: Int) {
            assignments = copyAssignments().apply { set(assignmentStart + role.ordinal, pad) }
            choosingRole = null
        }
        AlertDialog(
            onDismissRequest = { choosingRole = null },
            containerColor = colors.bg,
            title = { SeqText(role.label, colors.accent) },
            text = {
                AsciiPadGrid(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) { index, modifier, compact ->
                    val sound = sounds[index]
                    SeqPad(index + 1, index, sound?.name ?: "[EMPTY]", colors,
                        modifier, compact, enabled = sound != null, highlighted = roles[role] == index,
                        filled = sound != null, lit = false, queued = false) {
                        session.audition(SeqAddress(bank, index))
                        assignPad(index)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { assignPad(AUTO_PAD) }) { Text("AUTO") } },
            dismissButton = {
                TextButton(onClick = { assignPad(NO_PAD) }) { Text("OFF") }
            }
        )
    }

    if (showDestination && !hasDraft) {
        SeqText("NO DRAFT TO SAVE · GENERATE AGAIN", colors.accent)
    }
    if (showDestination && hasDraft) {
        val bankProtected = destinationBank in project.protectedBanks
        val selected = target.takeIf { it >= 0 && !bankProtected }?.let { SeqAddress(destinationBank, it) }
        val occupied = selected != null && selected in project.patterns
        AlertDialog(
            onDismissRequest = { showDestination = false },
            containerColor = colors.bg,
            title = { SeqText("SAVE PATTERN", colors.accent) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    SeqBankKeys("PATTERNS", destinationBank, { destinationBank = it; target = NO_PAD }, colors)
                    AsciiPadGrid(Modifier.fillMaxWidth()) { index, modifier, compact ->
                        val address = SeqAddress(destinationBank, index)
                        val existing = project.patterns[address]
                        SeqPad(index + 1, index, existing?.let { "${it.bpm} BPM" } ?: "[EMPTY]", colors,
                            modifier, compact, enabled = !bankProtected, highlighted = address == selected, filled = existing != null,
                            lit = false, queued = false) {
                            target = address.pad
                        }
                    }
                    if (bankProtected) SeqText("BANK ${'A' + destinationBank} PROTECTED", colors.accent)
                    else if (occupied) SeqText("REPLACE EXISTING PATTERN ${selected?.label}?", colors.accent)
                }
            },
            confirmButton = {
                TextButton(enabled = canSave && !bankProtected && selected != null, onClick = {
                    if (selected != null && session.saveGenerated(selected)) showDestination = false
                }) { Text(if (occupied) "REPLACE" else "SAVE") }
            },
            dismissButton = { TextButton(onClick = { showDestination = false }) { Text("CANCEL") } }
        )
    }
}
