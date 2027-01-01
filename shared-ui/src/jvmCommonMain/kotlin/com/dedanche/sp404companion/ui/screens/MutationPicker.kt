package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
import com.dedanche.sp404companion.ui.viewmodel.comparePair
import com.dedanche.sp404companion.ui.viewmodel.listenToComparison
import com.dedanche.sp404companion.ui.viewmodel.setMutationOptions
import com.dedanche.sp404companion.ui.viewmodel.setSelectedPadKnob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

internal fun GeneratorUiState.mutationCaption(): String =
    mutationTarget.name + if (mutationLocks[activeUndoKey].isNullOrEmpty()) "" else "*"

@Composable
internal fun mutationPicker(
    state: GeneratorUiState,
    vm: RandomPadGeneratorViewModel,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color
): () -> Unit {
    val key = state.activeUndoKey
    val pad = state.activePads.getOrNull(state.selectedPadIndex)?.kitPad
    var visible by remember(key) { mutableStateOf(false) }
    if (visible && pad != null) {
        val tr = LocalTrManagerSurface.current
        val panelBg = tr?.panel ?: bg
        val panelBorder = tr?.border ?: accent
        val textFg = tr?.text ?: fg
        val muted = tr?.muted ?: dim
        val controlBg = tr?.control ?: fg.copy(alpha = 0.055f)
        val controlBorder = tr?.border ?: dim.copy(alpha = 0.55f)
        val onAccent = contrastOnFill(accent, panelBg)
        val panelShape = RoundedCornerShape(if (tr != null) 7.dp else 4.dp)
        val chipShape = RoundedCornerShape(if (tr != null) 5.dp else 3.dp)

        val options = remember(pad, state.canUndoSelectedPad) {
            PadMutation.targets(pad, state.canUndoSelectedPad)
        }
        val knobs = remember(pad) {
            if (SynthKnobBank.supportsPad(pad) && pad.vintageDrumPatch == null)
                SynthKnobBank.knobsForPad(pad) else emptyList()
        }
        var percent by remember(key) { mutableStateOf(state.mutationPercent) }
        var held by remember(key, knobs) { mutableStateOf(state.mutationLocks[key].orEmpty()) }
        var target by remember(key, options) {
            mutableStateOf(state.mutationTarget.takeIf { it in options } ?: MutationTarget.ALL)
        }

        @Composable
        fun sectionLabel(title: String, trailing: String? = null) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    color = muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                if (trailing != null) {
                    Text(
                        trailing,
                        color = accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        @Composable
        fun chip(
            label: String,
            modifier: Modifier = Modifier,
            active: Boolean = false,
            enabled: Boolean = true,
            primary: Boolean = false,
            onClick: () -> Unit
        ) {
            val fill = when {
                !enabled -> panelBg
                active || primary -> accent
                else -> controlBg
            }
            val borderColor = when {
                !enabled -> muted.copy(alpha = 0.25f)
                active || primary -> accent
                else -> controlBorder
            }
            val ink = when {
                !enabled -> muted.copy(alpha = 0.5f)
                active || primary -> onAccent
                else -> textFg
            }
            Box(
                modifier
                    .heightIn(min = 36.dp)
                    .clip(chipShape)
                    .background(fill)
                    .border(1.dp, borderColor, chipShape)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = ink,
                    fontSize = 10.sp,
                    fontWeight = if (active || primary) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Dialog(onDismissRequest = { visible = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .heightIn(max = 640.dp)
                    .clip(panelShape)
                    .background(panelBg)
                    .border(1.dp, panelBorder, panelShape)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "MUTATE  /  PAD %02d".format(Locale.ROOT, key.padIndex + 1),
                            color = accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            pad.name.uppercase(Locale.ROOT).ifBlank { "PAD" },
                            color = muted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (held.isNotEmpty()) {
                        Box(
                            Modifier
                                .clip(chipShape)
                                .background(accent.copy(alpha = 0.16f))
                                .border(1.dp, accent, chipShape)
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                "${held.size} LOCK",
                                color = accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                Box(Modifier.fillMaxWidth().height(1.dp).background(panelBorder.copy(alpha = 0.5f)))

                // Scrollable body
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Target grid
                    sectionLabel("TARGET", target.name)
                    options.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            row.forEach { option ->
                                chip(
                                    label = option.name,
                                    modifier = Modifier.weight(1f),
                                    active = target == option,
                                    onClick = { target = option }
                                )
                            }
                            repeat(3 - row.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    // Contextual hint for ART / RESTORE
                    if (target == MutationTarget.ART || target == MutationTarget.RESTORE) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .clip(chipShape)
                                .background(controlBg)
                                .border(1.dp, controlBorder, chipShape)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                if (target == MutationTarget.ART)
                                    "Changes articulation only. Tuning, seed and knobs stay unchanged."
                                else
                                    "Restores the whole pad from history, including locked controls.",
                                color = textFg,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    // Depth slider
                    if (knobs.isNotEmpty() && target != MutationTarget.ART && target != MutationTarget.RESTORE &&
                        (target != MutationTarget.ALL || held.isNotEmpty())
                    ) {
                        val preset = when (state.mutateIntensity.passes) {
                            1 -> if (target == MutationTarget.MORPH) 20 else 21
                            2 -> if (target == MutationTarget.MORPH) 50 else 55
                            else -> if (target == MutationTarget.MORPH) 80 else 100
                        }
                        sectionLabel("DEPTH", "${percent ?: preset}%")
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(chipShape)
                                .background(controlBg)
                                .border(1.dp, controlBorder, chipShape)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Slider(
                                value = (percent ?: preset).toFloat(),
                                onValueChange = { percent = it.roundToInt() },
                                valueRange = 1f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = accent,
                                    activeTrackColor = accent,
                                    inactiveTrackColor = muted.copy(alpha = 0.35f)
                                )
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (percent == null) "PRESET: ${state.mutateIntensity.label}" else "CUSTOM",
                                    color = muted,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                chip(
                                    label = "USE ${state.mutateIntensity.label}",
                                    active = percent == null,
                                    onClick = { percent = null }
                                )
                            }
                        }
                    }

                    // Pitch & A/B audition toolbar
                    if (pad.pcm.isNotEmpty() || state.canUndoSelectedPad) {
                        sectionLabel("AUDITION")
                        val scope = rememberCoroutineScope()
                        var audition by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
                        DisposableEffect(key, pad) { onDispose { audition?.cancel() } }
                        var match by remember(key) { mutableStateOf(true) }
                        val variants = remember(key, pad, state.canUndoSelectedPad) {
                            if (state.canUndoSelectedPad) vm.padHistory.comparisonHistory(key) else emptyList()
                        }
                        var position by remember(key, pad) { mutableIntStateOf(0) }
                        val reference = variants.getOrNull(position - 1)
                        val canHear = state.canUndoSelectedPad && !state.isExporting && vm.comparePair(state) != null
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (pad.pcm.isNotEmpty()) {
                                var showPitch by remember(key) { mutableStateOf(false) }
                                val pitchLabel by produceState("PITCH", showPitch, pad.pcm) {
                                    value = if (!showPitch) "PITCH" else {
                                        value = "…"
                                        val hz = withContext(Dispatchers.Default) {
                                            PadPitchEstimate.hz(pad.pcm)
                                        }
                                        if (hz == null) "NO PITCH" else "${hz.roundToInt()} Hz"
                                    }
                                }
                                chip(
                                    label = pitchLabel,
                                    modifier = Modifier.weight(1f),
                                    active = showPitch,
                                    onClick = { showPitch = !showPitch }
                                )
                            }
                            if (state.canUndoSelectedPad) {
                                chip(
                                    label = "HEAR A",
                                    modifier = Modifier.weight(1f),
                                    enabled = canHear,
                                    onClick = {
                                        audition?.cancel()
                                        audition = scope.launch { vm.listenToComparison(key, true, match, reference) }
                                    }
                                )
                                chip(
                                    label = "HEAR B",
                                    modifier = Modifier.weight(1f),
                                    enabled = canHear,
                                    onClick = {
                                        audition?.cancel()
                                        audition = scope.launch { vm.listenToComparison(key, false, match, reference) }
                                    }
                                )
                                chip(
                                    label = if (match) "MATCH" else "RAW",
                                    modifier = Modifier.weight(0.9f),
                                    active = match,
                                    onClick = { audition?.cancel(); match = !match }
                                )
                            }
                        }
                        if (variants.isNotEmpty()) {
                            chip(
                                label = if (position == 0) "A  /  ORIGINAL  ›" else "A  /  EDIT −$position  ›",
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                onClick = {
                                    audition?.cancel()
                                    position = (position + 1) % (variants.size + 1)
                                }
                            )
                        }
                    }

                    // Locks grid
                    if (knobs.isNotEmpty() && target != MutationTarget.ART && target != MutationTarget.RESTORE) {
                        val pitch = remember(knobs) {
                            knobs.filter {
                                it.isNote || it.id == "pitch" ||
                                    it.id.substringAfterLast('.') in listOf("tune", "fine", "cents")
                            }.map { it.id }.toSet()
                        }
                        val lengths = remember(knobs) {
                            knobs.map { it.id }.filter {
                                it.substringAfterLast('.') in setOf("decay", "ndec", "damp", "bloom")
                            }.toSet()
                        }
                        sectionLabel("LOCKS", if (held.isEmpty()) "NONE" else "${held.size}/${knobs.size}")
                        if (target == MutationTarget.ALL && held.isNotEmpty()) {
                            Text(
                                "ALL varies unlocked controls and keeps tuning fixed.",
                                color = muted,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                        if (pitch.isNotEmpty() || lengths.isNotEmpty() || held.isNotEmpty()) {
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (pitch.isNotEmpty()) {
                                    val protectedPitch = held.containsAll(pitch)
                                    chip(
                                        label = if (protectedPitch) "PITCH LOCK" else "LOCK PITCH",
                                        modifier = Modifier.weight(1f),
                                        active = protectedPitch,
                                        onClick = { held = if (protectedPitch) held - pitch else held + pitch }
                                    )
                                }
                                if (lengths.isNotEmpty()) {
                                    val fixed = held.containsAll(lengths)
                                    chip(
                                        label = if (fixed) "DECAY LOCK" else "LOCK DECAY",
                                        modifier = Modifier.weight(1f),
                                        active = fixed,
                                        onClick = { held = if (fixed) held - lengths else held + lengths }
                                    )
                                }
                                if (held.isNotEmpty()) {
                                    chip(
                                        label = "CLEAR",
                                        modifier = Modifier.weight(0.75f),
                                        onClick = { held = emptySet() }
                                    )
                                }
                            }
                        }
                        knobs.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                row.forEach { knob ->
                                    val on = knob.id in held
                                    Row(
                                        Modifier
                                            .weight(1f)
                                            .heightIn(min = 36.dp)
                                            .clip(chipShape)
                                            .background(if (on) accent.copy(alpha = 0.16f) else controlBg)
                                            .border(1.dp, if (on) accent else controlBorder, chipShape)
                                            .toggleable(value = on, role = Role.Checkbox) { checked ->
                                                held = if (checked) held + knob.id else held - knob.id
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            if (on) "[X]" else "[ ]",
                                            color = if (on) accent else muted,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            knob.label,
                                            color = if (on) textFg else muted,
                                            fontSize = 10.sp,
                                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }

                        // Copy one control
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
                                sectionLabel("COPY CONTROL", "APPLIES NOW")
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    chip(
                                        label = "PAD ${chosen + 1}",
                                        modifier = Modifier.weight(0.8f),
                                        onClick = { src = (src + 1) % compatible.size }
                                    )
                                    chip(
                                        label = spec.label,
                                        modifier = Modifier.weight(1.2f),
                                        onClick = { control = (control + 1) % knobs.size }
                                    )
                                    chip(
                                        label = "COPY ${SynthKnobBank.formatValue(other, spec)}",
                                        modifier = Modifier.weight(1.1f),
                                        enabled = spec.id !in held,
                                        onClick = {
                                            if (vm._state.value.activeUndoKey == key) {
                                                vm.setSelectedPadKnob(spec.id, SynthKnobBank.readNormalized(other, spec))
                                                visible = false
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Box(Modifier.fillMaxWidth().height(1.dp).background(panelBorder.copy(alpha = 0.5f)))

                // Footer
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    chip(
                        label = "CANCEL",
                        modifier = Modifier.weight(1f),
                        onClick = { visible = false }
                    )
                    chip(
                        label = "APPLY",
                        modifier = Modifier.weight(1.4f),
                        primary = true,
                        onClick = {
                            vm.setMutationOptions(
                                key,
                                target,
                                held,
                                percent.takeUnless {
                                    target == MutationTarget.ART ||
                                        target == MutationTarget.RESTORE ||
                                        (target == MutationTarget.ALL && held.isEmpty())
                                }
                            )
                            visible = false
                        }
                    )
                }
            }
        }
    }
    return { visible = true }
}
