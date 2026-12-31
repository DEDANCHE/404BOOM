package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
import com.dedanche.sp404companion.ui.viewmodel.setMutationOptions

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
                    options.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth()) {
                            pair.forEach { option ->
                                TextButton(onClick = { target = option }, modifier = Modifier.weight(1f)) {
                                    Text(if (target == option) "• ${option.name}" else option.name)
                                }
                            }
                        }
                    }
                    if (target == MutationTarget.RESTORE) {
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
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.setMutationOptions(key, target, held,
                        percent.takeUnless { target == MutationTarget.RESTORE || (target == MutationTarget.ALL && held.isEmpty()) })
                    visible = false }) { Text("APPLY") }
            },
            dismissButton = { TextButton(onClick = { visible = false }) { Text("CANCEL") } }
        )
    }
    return { visible = true }
}
