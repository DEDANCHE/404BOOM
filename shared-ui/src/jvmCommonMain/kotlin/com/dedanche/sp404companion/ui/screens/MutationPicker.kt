package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import com.dedanche.sp404companion.ui.viewmodel.comparePair
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
import com.dedanche.sp404companion.ui.viewmodel.setMutationOptions
import com.dedanche.sp404companion.ui.viewmodel.listenToComparison
import com.dedanche.sp404companion.ui.viewmodel.setSelectedPadKnob

internal fun GeneratorUiState.mutationCaption(): String =
    mutationTarget.name + if (mutationLocks[activeUndoKey].isNullOrEmpty()) "" else "*"

@Composable
internal fun mutationPicker(state: GeneratorUiState, vm: RandomPadGeneratorViewModel): () -> Unit {
    val key = state.activeUndoKey
    val pad = state.activePads.getOrNull(state.selectedPadIndex)?.kitPad
    var visible by remember(key) { mutableStateOf(false) }
    if (visible && pad != null) {
        val options = PadMutation.targets(pad, state.canUndoSelectedPad)
        val knobs = if (SynthKnobBank.supportsPad(pad) && pad.vintageDrumPatch == null)
            SynthKnobBank.knobsForPad(pad) else emptyList()
        var percent by remember(key) { mutableStateOf(state.mutationPercent) }
        var held by remember(key, knobs) { mutableStateOf(state.mutationLocks[key].orEmpty()) }
        var target by remember(key, options) { mutableStateOf(state.mutationTarget.takeIf { it in options } ?: MutationTarget.ALL) }
        AlertDialog(
            onDismissRequest = { visible = false },
            title = { Text("MUTATE  /  PAD ${key.padIndex + 1}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (pad.pcm.isNotEmpty()) {
                        var showPitch by remember(key) { mutableStateOf(false) }
                        val pitchLabel by produceState("PITCH ESTIMATE", showPitch, pad.pcm) {
                            value = if (!showPitch) "PITCH ESTIMATE" else {
                                value = "ANALYSING…"
                                val hz = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                    PadPitchEstimate.hz(pad.pcm)
                                }
                                if (hz == null) "NO STABLE PITCH" else "EST.  ${hz.roundToInt()} Hz"
                            }
                        }
                        TextButton(onClick = { showPitch = !showPitch }) { Text(pitchLabel) }
                    }
                    if (state.canUndoSelectedPad) {
                        val scope = rememberCoroutineScope()
                        var audition by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
                        DisposableEffect(key, pad) { onDispose { audition?.cancel() } }
                        var match by remember(key) { mutableStateOf(true) }
                        val variants = remember(key, pad) { vm.padHistory.comparisonHistory(key) }
                        var position by remember(key, pad) { mutableIntStateOf(0) }
                        val reference = variants.getOrNull(position - 1)
                        if (variants.isNotEmpty()) {
                            TextButton(onClick = {
                                audition?.cancel()
                                position = (position + 1) % (variants.size + 1)
                            }) {
                                Text(if (position == 0) "A  /  ORIGINAL  ›" else "A  /  EDIT −$position  ›")
                            }
                        }
                        val canHear = !state.isExporting && vm.comparePair(state) != null
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            for (original in listOf(true, false)) {
                                TextButton(onClick = {
                                    audition?.cancel()
                                    audition = scope.launch { vm.listenToComparison(key, original, match, reference) }
                                }, enabled = canHear) { Text(if (original) "HEAR A" else "HEAR B") }
                            }
                            TextButton(onClick = { audition?.cancel(); match = !match }) {
                                Text(if (match) "MATCH" else "RAW")
                            }
                        }
                    }
                    options.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth()) {
                            pair.forEach { option ->
                                TextButton(onClick = { target = option }, modifier = Modifier.weight(1f)) {
                                    Text(if (target == option) "• ${option.name}" else option.name)
                                }
                            }
                        }
                    }
                    if (target == MutationTarget.ART) {
                        Text("Change only the articulation. Keep tuning, seed and knob values.")
                    } else if (target == MutationTarget.RESTORE) {
                        Text("Restore replaces the whole pad, including locked values.")
                    } else if (knobs.isNotEmpty()) {
                        if (target != MutationTarget.ALL || held.isNotEmpty()) {
                            val preset = when (state.mutateIntensity.passes) {
                                1 -> if (target == MutationTarget.MORPH) 20 else 21
                                2 -> if (target == MutationTarget.MORPH) 50 else 55
                                else -> if (target == MutationTarget.MORPH) 80 else 100
                            }
                            Text("DEPTH  /  ${percent ?: preset}%")
                            Slider(value = (percent ?: preset).toFloat(),
                                onValueChange = { percent = it.roundToInt() }, valueRange = 1f..100f)
                            TextButton(onClick = { percent = null }) { Text("USE ${state.mutateIntensity.label}") }
                        }
                        Text("LOCK CONTROLS  /  MUTATION ONLY")
                        if (target == MutationTarget.ALL && held.isNotEmpty())
                            Text("ALL varies unlocked sound controls and keeps the original tuning.")
                        knobs.forEach { knob ->
                            val on = knob.id in held
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .toggleable(value = on, role = Role.Checkbox) { checked ->
                                    held = if (checked) held + knob.id else held - knob.id
                                }, verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = on, onCheckedChange = null)
                                Text(knob.label, Modifier.padding(start = 12.dp))
                            }
                        }
                        val pitch = knobs.filter { it.isNote || it.id == "pitch" ||
                            it.id.substringAfterLast('.') in listOf("tune", "fine", "cents") }.map { it.id }.toSet()
                        if (pitch.isNotEmpty()) {
                            val protectedPitch = held.containsAll(pitch)
                            TextButton(onClick = { held = if (protectedPitch) held - pitch else held + pitch }) {
                                Text(if (protectedPitch) "UNLOCK PITCH" else "LOCK PITCH")
                            }
                        }
                        val lengths = knobs.map { it.id }.filter {
                            it.substringAfterLast('.') in setOf("decay", "ndec", "damp", "bloom")
                        }
                        if (lengths.isNotEmpty()) {
                            val fixed = held.containsAll(lengths)
                            TextButton(onClick = { held = if (fixed) held - lengths.toSet() else held + lengths }) {
                                Text(if (fixed) "UNLOCK DECAY" else "LOCK DECAY")
                            }
                        }
                        TextButton(onClick = { held = emptySet() }) { Text("UNLOCK ALL") }
                        // A single copied control is a normal undoable edit.
                        if (state.activePads.getOrNull(key.padIndex)?.isLocked == false && !state.isExporting) {
                            val compatible = remember(key, state.activePads, pad, knobs) {
                                state.activePads.indices.filter { i ->
                                    val other = state.activePads[i].kitPad
                                    i != key.padIndex && other.pcm.isNotEmpty() && other.voice == pad.voice &&
                                        other.vintageDrumPatch == null &&
                                        other.percPatch?.body == pad.percPatch?.body &&
                                        other.membranePatch?.role == pad.membranePatch?.role &&
                                        other.africanPercPatch?.voiceType == pad.africanPercPatch?.voiceType &&
                                        other.asianPercPatch?.voiceType == pad.asianPercPatch?.voiceType &&
                                        other.malletPatch?.instrument == pad.malletPatch?.instrument &&
                                        other.drumPatch?.rhythmModel == pad.drumPatch?.rhythmModel &&
                                        SynthKnobBank.knobsForPad(other) == knobs
                                }
                            }
                            if (compatible.isNotEmpty()) {
                                var src by remember(key, compatible) { mutableIntStateOf(0) }
                                var control by remember(key, knobs) { mutableIntStateOf(0) }
                                val chosen = compatible[src]
                                val spec = knobs[control]
                                val other = state.activePads[chosen].kitPad
                                Text("COPY ONE CONTROL • APPLIES NOW")
                                Row {
                                    TextButton(onClick = { src = (src + 1) % compatible.size }) { Text("PAD ${chosen + 1}") }
                                    TextButton(onClick = { control = (control + 1) % knobs.size }) { Text(spec.label) }
                                }
                                TextButton(enabled = spec.id !in held, onClick = {
                                    if (vm._state.value.activeUndoKey == key) {
                                        vm.setSelectedPadKnob(spec.id, SynthKnobBank.readNormalized(other, spec))
                                        visible = false
                                    }
                                }) { Text("COPY ${SynthKnobBank.formatValue(other, spec)}") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.setMutationOptions(key, target, held,
                        percent.takeUnless { target == MutationTarget.ART || target == MutationTarget.RESTORE || (target == MutationTarget.ALL && held.isEmpty()) })
                    visible = false }) { Text("APPLY") }
            },
            dismissButton = { TextButton(onClick = { visible = false }) { Text("CANCEL") } }
        )
    }
    return { visible = true }
}
