package com.dedanche.sp404companion.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.dedanche.sp404companion.core.seq.SeqMix
import com.dedanche.sp404companion.core.seq.SeqProject
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.SequencerSession
import kotlin.math.roundToInt

@Composable
internal fun SeqMixer(
    state: GeneratorUiState,
    project: SeqProject,
    session: SequencerSession,
    bank: Int,
    onBank: (Int) -> Unit,
    colors: SeqColors,
    onCollectorBank: (Int) -> Unit,
    onAssignBank: (Int, Int) -> Unit,
    onLoadPatternSounds: (Map<Int, Set<Int>>) -> Unit,
    mappingBank: Int,
    mappingPattern: SeqAddress?,
    mappingLoopOnly: Boolean,
    mappingExportSounds: List<SeqAddress>?,
    onMappingBank: (Int) -> Unit,
    onCloseBankMap: () -> Unit
) {
    DisposableEffect(session, bank) {
        onDispose(session::restoreMix)
    }
    var shift by rememberSaveable { mutableStateOf(false) }
    var reverse by rememberSaveable { mutableStateOf(false) }
    var padMuteMode by rememberSaveable { mutableStateOf(false) }
    BackHandler(mappingBank >= 0, onBack = onCloseBankMap)
    if (mappingBank >= 0) {
        val pattern = mappingPattern?.let { project.patterns[it] }
        val requiredPads = remember(pattern, mappingBank, mappingLoopOnly, mappingExportSounds) {
            val addresses = mappingExportSounds?.filter { it.bank == mappingBank }
                ?: pattern?.usedSoundPads(mappingLoopOnly)?.get(mappingBank).orEmpty()
            addresses.map { it.pad }
        }
        val title = when {
            mappingExportSounds != null -> "BANK MAP · AUDIO EXPORT"
            mappingPattern != null -> "BANK MAP · ${mappingPattern.label} · ${if (mappingLoopOnly) "LOOP" else "FULL"}"
            else -> "BANK MAP"
        }
        SeqText(title, colors.accent)
        SeqControlRow {
            for (letter in 0 until SEQ_BANKS) {
                val source = project.collectorBank(letter)
                SeqKey("${'A' + letter} → B${source + 1}", colors, selected = letter == mappingBank) {
                    onMappingBank(letter)
                }
            }
        }
        val collector = project.collectorBank(mappingBank)
        val stateLabel = if (collector in state.collectorBanks.indices) "" else " · BANK UNAVAILABLE"
        SeqText("ASSIGNED ${'A' + mappingBank} → [PADS] B${collector + 1}$stateLabel", colors.fg)

        var candidateBank by rememberSaveable(mappingBank) { mutableIntStateOf(-1) }
        var audition by rememberSaveable(mappingBank) { mutableStateOf(false) }
        val candidate = candidateBank.takeIf { it in state.collectorBanks.indices } ?: collector
        val candidateSlots = state.collectorBanks.getOrNull(candidate)
        val auditionPads = requiredPads.takeIf { it.isNotEmpty() }
        val onDisk = candidateSlots.orEmpty().filter {
            it.collectorMemoryDeferred && (auditionPads == null || it.index in auditionPads)
        }.map { it.index }.toSet()
        if (requiredPads.isNotEmpty()) {
            SeqText("REQUIRED PADS ${requiredPads.joinToString(" ") { SeqAddress(mappingBank, it).label }}", colors.fg)
            SeqText("MATCHING PADS PER BANK (INCLUDES ON DISK)", colors.dim)
        }
        SeqCollectorBanks(state, project, mappingBank, colors, requiredPads = requiredPads, selectedCollector = candidate) {
            candidateBank = it
        }
        if (candidateSlots != null) {
            SeqText("PREVIEW [PADS] B${candidate + 1}", colors.accent)
        }
        SeqControlRow {
            SeqKey("AUDITION", colors, selected = audition && candidateSlots != null, enabled = candidateSlots != null) {
                audition = !audition
            }
            if (onDisk.isNotEmpty()) {
                SeqKey("LOAD", colors) { onLoadPatternSounds(mapOf(candidate to onDisk)) }
            }
            SeqKey("ASSIGN", colors, enabled = candidateSlots != null && candidate != collector) {
                onAssignBank(mappingBank, candidate)
            }
            SeqKey("RESET", colors, enabled = collector != mappingBank) {
                onAssignBank(mappingBank, mappingBank)
            }
            val exitLabel = when {
                mappingExportSounds != null -> "BACK TO EXPORT"
                mappingPattern != null -> "BACK TO PAT"
                else -> "EXIT"
            }
            SeqKey(exitLabel, colors, onClick = onCloseBankMap)
        }
        if (audition && candidateSlots != null) {
            SeqSoundAuditionGrid(project, mappingBank, candidateSlots, auditionPads, colors) {
                session.audition(it, collectorOverride = candidate)
            }
        }
        return
    }

    SeqSoundBankKeys(project, bank, onBank, colors)
    SeqCollectorBanks(state, project, bank, colors, onCollector = onCollectorBank)
    SeqKeyRow {
        SeqKey("SHIFT", colors, selected = shift) {
            shift = !shift
            if (!shift) {
                reverse = false
                padMuteMode = false
            }
        }
        SeqKey("REVERSE", colors, selected = reverse, enabled = shift) { reverse = !reverse }
        SeqKey("REMAIN", colors, selected = padMuteMode, enabled = shift && reverse) {
            padMuteMode = !padMuteMode
        }
        SeqKey("EXIT", colors, enabled = shift || reverse || padMuteMode) {
            shift = false
            reverse = false
            padMuteMode = false
        }
        SeqKey("BANK MAP", colors) { onMappingBank(bank) }
    }
    repeat(SEQ_PADS) { index ->
        val address = SeqAddress(bank, index)
        val name = state.seqSoundName(project, address)
        val settings = project.mix[address] ?: SeqMix()
        var level by remember(address, settings.level) { mutableFloatStateOf(settings.level.toFloat()) }
        var pan by remember(address, settings.pan) { mutableFloatStateOf(settings.pan.toFloat()) }
        Row(
            Modifier.fillMaxWidth().border(1.dp, colors.dim).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier.weight(1f).clickable(enabled = name != null || settings.muted) {
                    if (shift && reverse) {
                        session.updateMix(address) { it.copy(muted = !it.muted) }
                        if (!padMuteMode) {
                            shift = false
                            reverse = false
                        }
                    } else {
                        session.audition(address)
                    }
                }.padding(4.dp)
            ) {
                SeqText(address.label, colors.accent)
                SeqText(name ?: "EMPTY", if (name == null) colors.dim else colors.fg, maxLines = 1)
                if (settings.muted) SeqText("MUTE", colors.accent)
            }
            Column(Modifier.weight(1.6f)) {
                SeqFader(
                    "VOLUME", level, 0f..127f, colors, name != null,
                    onChange = {
                        level = it
                        session.previewMix(address) { mix ->
                            mix.copy(level = level.roundToInt(), pan = pan.roundToInt())
                        }
                    },
                    onFinish = {
                        session.updateMix(address) { mix -> mix.copy(level = level.roundToInt()) }
                    }
                )
                SeqFader(
                    "PAN", pan, -50f..50f, colors, name != null,
                    onChange = {
                        pan = it
                        session.previewMix(address) { mix ->
                            mix.copy(level = level.roundToInt(), pan = pan.roundToInt())
                        }
                    },
                    onFinish = {
                        session.updateMix(address) { mix -> mix.copy(pan = pan.roundToInt()) }
                    }
                )
            }
        }
    }
}

@Composable
private fun SeqFader(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    colors: SeqColors,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    onFinish: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SeqText(label, colors.fg)
        Slider(
            value,
            onChange,
            Modifier.weight(1f),
            enabled = enabled,
            valueRange = range,
            onValueChangeFinished = onFinish,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent
            )
        )
        SeqText(value.roundToInt().toString().padStart(4, ' '), colors.fg)
    }
}
