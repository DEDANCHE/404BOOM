package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqEvent
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqProject
import com.dedanche.sp404companion.core.seq.SEQ_STEP
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState

@Composable
internal fun SeqCropDialog(
    preview: SeqCropPreview, colors: SeqColors, onConfirm: () -> Unit, dismiss: () -> Unit
) {
    val pattern = preview.pattern
    val keep = pattern.loopStartBar until pattern.loopStartBar + pattern.playbackBars
    val removed = remember(pattern.bars, keep) { (0 until pattern.bars).filterNot { it in keep }.toSet() }
    val notesPerBar = rememberNotesPerBar(pattern)
    val lostNotes = removed.sumOf { notesPerBar[it] }
    SeqConfirmDialog(
        SeqConfirmation("CROP ${preview.address.label} · KEEP BARS ${keep.first + 1}–${keep.last + 1}?", onConfirm),
        colors,
        details = {
            SeqLoopOverview(pattern, playingBar = null, colors = colors, notesPerBar = notesPerBar, removedBars = removed)
            SeqText("REMOVE ${removed.size} BARS · $lostNotes NOTE STARTS OUTSIDE LOOP", colors.accent)
        },
        dismiss = dismiss
    )
}

@Composable
internal fun rememberNotesPerBar(pattern: SeqPattern): IntArray =
    remember(pattern.events, pattern.swing, pattern.beats, pattern.bars) {
        IntArray(pattern.bars).also { counts ->
            for (event in pattern.events) counts[pattern.startOf(event) / pattern.barTicks]++
        }
    }

@Composable
internal fun SeqLoopOverview(
    pattern: SeqPattern,
    playingBar: Int?,
    colors: SeqColors,
    notesPerBar: IntArray = rememberNotesPerBar(pattern),
    removedBars: Set<Int> = emptySet()
) {
    val loop = pattern.loopStartBar until pattern.loopStartBar + pattern.playbackBars
    Canvas(
        Modifier.fillMaxWidth().height(22.dp).semantics {
            val selection = if (removedBars.isEmpty()) "" else " ${removedBars.size} bars selected for deletion."
            contentDescription = "Pattern overview. ${pattern.bars} bars. Loop from bar ${loop.first + 1} to ${loop.last + 1}.$selection"
        }
    ) {
        val width = size.width / pattern.bars
        val gap = minOf(2.dp.toPx(), width * 0.22f)
        val top = size.height * 0.35f
        for (bar in notesPerBar.indices) {
            val left = width * bar
            val innerWidth = width - gap
            val removed = bar in removedBars
            val color = if (bar in loop) colors.accent else colors.dim
            val fill = if (removed) colors.fg else color.copy(alpha = 0.3f)
            drawRect(fill, topLeft = Offset(left, top), size = Size(innerWidth, size.height - top))
            if (notesPerBar[bar] > 0) {
                drawRect(if (removed) colors.bg else color,
                    topLeft = Offset(left + innerWidth * 0.25f, size.height * 0.53f),
                    size = Size(innerWidth * 0.5f, size.height * 0.29f))
            }
            if (bar == playingBar) {
                drawRect(colors.fg, topLeft = Offset(left, 0f), size = Size(innerWidth, top - 1.dp.toPx()))
            }
        }
    }
}

@Composable
internal fun SeqPatternSounds(
    state: GeneratorUiState, project: SeqProject, target: SeqAddress, pattern: SeqPattern, colors: SeqColors,
    loopOnly: Boolean, onScope: (Boolean) -> Unit, onAudition: (SeqAddress) -> Unit,
    onLoadPatternSounds: (Map<Int, Set<Int>>) -> Unit, onOpenBankMap: (Int) -> Unit
) {
    var auditionBank by rememberSaveable(target.index) { mutableIntStateOf(-1) }
    val padsByBank = remember(pattern, loopOnly) { pattern.usedSoundPads(loopOnly) }
    val onDiskBySoundBank = padsByBank.mapValues { (bank, pads) ->
        val slots = state.collectorBanks.getOrNull(project.collectorBank(bank))
        pads.filter { slots?.getOrNull(it.pad)?.collectorMemoryDeferred == true }
    }
    val onDiskByCollector = onDiskBySoundBank.values.flatten()
        .groupBy { project.collectorBank(it.bank) }
        .mapValues { (_, pads) -> pads.map { it.pad }.toSet() }
    SeqControlRow {
        SeqText("PATTERN SOUNDS", colors.accent)
        SeqKey("LOOP", colors, selected = loopOnly) { onScope(true) }
        SeqKey("FULL", colors, selected = !loopOnly) { onScope(false) }
        if (onDiskBySoundBank.count { it.value.isNotEmpty() } > 1) {
            SeqKey("LOAD ALL", colors) { onLoadPatternSounds(onDiskByCollector) }
        }
    }
    if (padsByBank.isEmpty()) {
        SeqText(if (loopOnly) "NO NOTES IN LOOP" else "NO NOTES IN PATTERN", colors.dim)
    }
    for ((bank, pads) in padsByBank) {
        val collector = project.collectorBank(bank)
        val slots = state.collectorBanks.getOrNull(collector)
        val onDisk = onDiskBySoundBank.getValue(bank)
        val unavailable = pads.filter { slots?.getOrNull(it.pad)?.hasSeqSound() != true }
        val (unreadable, missing) = unavailable.partition { slots?.getOrNull(it.pad)?.collectorRecovery != null }
        SeqControlRow {
            SeqKey("${'A' + bank} → B${collector + 1}", colors) { onOpenBankMap(bank) }
            SeqText("${pads.size - unavailable.size - onDisk.size}/${pads.size} LOADED", colors.fg)
            SeqKey("AUDITION", colors, selected = auditionBank == bank) {
                auditionBank = if (auditionBank == bank) -1 else bank
            }
        }
        if (onDisk.isNotEmpty()) {
            SeqControlRow {
                SeqKey("LOAD", colors) { onLoadPatternSounds(mapOf(collector to onDisk.map { it.pad }.toSet())) }
                SeqText("ON DISK ${onDisk.joinToString(" ") { it.label }}", colors.dim)
            }
        }
        if (missing.isNotEmpty()) {
            SeqText("MISSING ${missing.joinToString(" ") { it.label }}", colors.accent)
        }
        if (unreadable.isNotEmpty()) {
            SeqText("UNREADABLE ${unreadable.joinToString(" ") { it.label }}", colors.accent)
        }
        if (auditionBank == bank) {
            SeqSoundAuditionGrid(project, bank, slots.orEmpty(), pads.map { it.pad }, colors, onAudition)
        }
    }
}

internal fun SeqPattern.microscopeNotesAt(sound: SeqAddress, stepTick: Int): List<SeqEvent> =
    events.filter { it.sound == sound && startOf(it) in stepTick until stepTick + SEQ_STEP }
        .sortedBy(::startOf)

@Composable
internal fun SeqMicroscope(
    pattern: SeqPattern,
    note: SeqEvent,
    index: Int,
    size: Int,
    colors: SeqColors,
    onItem: (Int) -> Unit,
    onEdit: (SeqEvent?) -> Unit
) {
    val position = pattern.startOf(note)
    val bar = position / pattern.barTicks + 1
    val step = (position % pattern.barTicks) / SEQ_STEP + 1
    SeqText("${note.sound.label} · BAR $bar · STEP $step", colors.accent)
    if (size > 1) SeqAdjust("CTRL 1 · ITEM", "${index + 1}/$size", colors, onAdjust = onItem)
    SeqAdjust("CTRL 2 · PITCH", note.pitch.toString(), colors) {
        onEdit(note.copy(pitch = (note.pitch + it).coerceIn(-12, 12)))
    }
    SeqAdjust("CTRL 3 · VELOCITY", note.velocity.toString(), colors, coarseStep = 10) {
        onEdit(note.copy(velocity = (note.velocity + it).coerceIn(1, 127)))
    }
    SeqAdjust("VALUE · POSITION", position.toString(), colors, coarseStep = 15) {
        val moved = (position + it).coerceIn(0, pattern.lengthTicks - 1)
        onEdit(pattern.moveEvent(note, moved))
    }
    SeqKey("DEL", colors) { onEdit(null) }
}

