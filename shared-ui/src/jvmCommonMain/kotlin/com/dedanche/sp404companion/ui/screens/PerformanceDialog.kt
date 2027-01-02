package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.seq.*
import com.dedanche.sp404companion.ui.viewmodel.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.random.Random

@Composable
internal fun PerformanceDialog(
    vm: RandomPadGeneratorViewModel, state: GeneratorUiState, fg: Color, bg: Color,
    accent: Color, dim: Color, close: () -> Unit
) {
    val index = state.selectedPadIndex
    val pad = state.activePads.getOrNull(index)?.kitPad
    if (pad == null) {
        LaunchedEffect(Unit) { close() }
        return
    }
    val editScope = rememberCoroutineScope()
    var rendering by remember { mutableStateOf(false) }
    fun contour(recipe: PadRenderRecipe) {
        val expectedSlot = state.activePads.getOrNull(index) ?: return
        if (rendering || expectedSlot.isLocked || recipe == pad.renderRecipe) return
        rendering = true
        editScope.launch {
            try {
                val result = withContext(Dispatchers.Default) {
                    val ctx = coroutineContext
                    KitShaper.recreatePad(pad.copy(renderRecipe = recipe), ctx::ensureActive)
                }
                val live = vm.state.value
                if (state.activeTab != live.activeTab || live.activePads.getOrNull(index)?.kitPad !== pad ||
                    live.activePads[index].isLocked || live.isExporting) return@launch
                if (vm.commitPadContourEdit(
                        live.activeTab, if (live.activeTab == 20) live.activeCollectorBankIndex else -1, index,
                        expectedSlot, result, "CONTOUR • PAD ${index + 1}"
                    )
                ) {
                    vm.previewPlayer.playPad(result, live.activeTab * 16 + index)
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { vm.setStatusMessage("PAD CONTOUR FAILED") }
            finally { rendering = false }
        }
    }
    val midi = vm.performanceMidi
    val active by midi.selection.collectAsState()
    val selection = active ?: return
    val (slot, profile) = selection
    val slotLabels = selection.slotLabels.takeIf { it.size == 4 } ?: List(4) { midi.slotLabel(it) }
    PlatformBackHandler(enabled = true) { close() }
    val pending by midi.learn.collectAsState()
    val message by midi.message.collectAsState()
    val bank = state.activeBankSnapshotKey
    var compare by remember { mutableStateOf(false) }
    var matched by remember { mutableStateOf(true) }
    var blind by remember { mutableStateOf(false) }
    var swap by remember { mutableStateOf(false) }
    var side by remember(bank, index) { mutableStateOf(-1) }
    LaunchedEffect(bank, index) {
        midi.message.value = "Notes 36–51  ·  CC 1–8"
    }
    val pair = remember(bank, index, pad, compare, state.isAbComparingOriginal) { if (compare) vm.comparePair(state) else null }
    val prepared by produceState<Pair<KitPad,KitPad>?>(null, pair, matched) {
        value = null
        if (pair != null) value = withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            MatchedAudition.prepare(pair.first, pair.second, matched, checkCancelled = ctx::ensureActive)
        }
    }
    DisposableEffect(bank, index) {
        onDispose {
            midi.learn.value = null
        }
    }
    val tr = LocalTrManagerSurface.current
    val dialogShape = RoundedCornerShape(6.dp)
    @Composable fun label(text: String, color: Color = tr?.muted ?: dim) {
        Text(text, color = color, fontSize = 12.sp, fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace)
    }
    @Composable fun RowScope.keyButton(text: String, active: Boolean = false, enabled: Boolean = true, hit: () -> Unit) {
        val style = resolveTrButtonStyle(
            tr = tr,
            ink = accent,
            base = bg,
            enabled = enabled,
            active = active,
            inactiveContent = tr?.text ?: fg,
            disabledContent = (tr?.muted ?: dim).copy(alpha = 0.55f)
        )
        Box(Modifier.weight(1f).heightIn(min = 38.dp)
            .clip(dialogShape)
            .background(style.fill, dialogShape)
            .border(style.borderWidth, style.border, dialogShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = hit).padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text(text, color = style.content,
                fontSize = if (isDesktopPlatform) 12.sp else 11.sp,
                fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
    @Composable fun keys(content: @Composable RowScope.() -> Unit) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), content = content)
    }
    PlatformPopupWindow(
        title = "404BOOM — MIDI · A/B",
        onDismiss = close,
        widthDp = 500,
        heightDp = 640
    ) {
        Column(Modifier.fillMaxSize()
            .clip(dialogShape)
            .background(tr?.window ?: bg, dialogShape)
            .border(1.dp, tr?.border ?: dim, dialogShape)
            .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (tr != null) {
                DialogHeading("MIDI · A/B", "PAD ${index + 1}  •  ${pad.name}", onClose = close)
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    label("PAD ${index+1}   /   ${pad.name}", accent)
                    Text(
                        "[X]",
                        color = fg,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable(role = Role.Button) { close() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            keys {
                keyButton("MIDI IN", !compare) {
                    compare = false
                    side = -1
                }
                keyButton("A/B LAB", compare) { compare = true; midi.learn.value = null }
            }
            Column(Modifier.weight(1f)
                .panelScroll(rememberScrollState(), tr?.accent ?: accent)
                .padding(end = if (tr != null) 8.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!compare) {
                    val connectedDevices by vm.connectedMidiInputDevices.collectAsState()
                    label(
                        if (connectedDevices.isEmpty()) "MIDI IN: NONE DETECTED"
                        else "MIDI IN: ${connectedDevices.joinToString(", ")}",
                        if (connectedDevices.isEmpty()) dim else accent
                    )
                    label("CONTROLLER  /  SAVED LOCALLY")
                    keys {
                        repeat(4) { i -> keyButton(slotLabels[i], i == slot) { midi.select(i) } }
                    }
                    label("LOAD PRESET  /  ${profile.name.ifBlank { midi.slotLabel(slot) }}")
                    keys {
                        ControllerMidiPreset.entries.forEach { preset ->
                            keyButton(
                                preset.shortTag,
                                profile.controllerKey.equals(preset.id, ignoreCase = true)
                            ) { midi.applyControllerPreset(slot, preset) }
                        }
                    }
                    val recipe = pad.renderRecipe
                    if (state.isEngineTab && recipe != null && !KitShaper.usesStoredAudio(pad) &&
                        pad.vintageDrumPatch == null && pad.chipPatch == null && pad.sub808Patch == null &&
                        pad.drumPatch?.rhythmModel == null) {
                        val available = !rendering && !state.activePads[index].isLocked && !state.isExporting
                        label("PAD ${index + 1}  /  CONTOUR  " + if (rendering) "…" else if (!available) "LOCKED" else "dB")
                        @Composable fun stage(name: String, db: Int, change: (Int) -> PadRenderRecipe) {
                            keys {
                                keyButton("−", enabled = available && db > -12) { contour(change(db - 1)) }
                                keyButton("$name  $db", db != 0, available) { contour(change(0)) }
                                keyButton("+", enabled = available && db < 6) { contour(change(db + 1)) }
                            }
                        }
                        stage("ATTACK", recipe.attackDb) { recipe.copy(attackDb = it) }
                        stage("BODY", recipe.bodyDb) { recipe.copy(bodyDb = it) }
                        stage("TAIL", recipe.tailDb) { recipe.copy(tailDb = it) }
                        if (pad.malletPatch == null) keys {
                            keyButton("KIT BALANCE", recipe.ensembleBalance, available) {
                                contour(recipe.copy(ensembleBalance = !recipe.ensembleBalance))
                            }
                        }
                    }
                    label(if (profile.curve == StrikeCurve.TOUCH) "VELOCITY · TOUCH / ALTERNATING" else "VELOCITY")
                    keys {
                        StrikeCurve.entries.forEach { curve ->
                            keyButton(curve.name, profile.curve == curve) { midi.update(slot) { it.copy(curve = curve) } }
                        }
                    }
                    keys {
                        keyButton("CC4 HAT", profile.pedal) { midi.update(slot) { it.copy(pedal = !it.pedal) } }
                        keyButton("AFTERTOUCH", profile.pressure) { midi.update(slot) { it.copy(pressure = !it.pressure) } }
                    }
                    val note = profile.notes.entries.firstOrNull { it.value == index }?.key
                    val target = LearnTarget(bank, index, null)
                    label(when {
                        pending == null -> message
                        pending?.spec == null -> "Play a note to assign this pad"
                        else -> "Move a MIDI control · ${pending?.spec}"
                    }, accent)
                    keys {
                        keyButton(if (pending == target) "CANCEL" else "LEARN NOTE", pending == target) {
                            midi.learn.value = if (pending == target) null else target
                        }
                        keyButton(if (note == null) "DEFAULT ${index+36}" else "CLR ${note/128+1} · N${note%128}", enabled = note != null) {
                            if (note != null) midi.update(slot) { it.copy(notes = it.notes - note) }
                        }
                    }
                    val knobs = remember(pad) { SynthKnobBank.knobsForPad(pad) }
                    if (knobs.isNotEmpty()) label("LEARN CC  /  PAD ${index+1}")
                    knobs.forEach { spec ->
                        val knob = LearnedKnob(bank, index, spec.id)
                        val mapping = profile.knobs.entries.firstOrNull { it.value == knob }?.key
                        val learn = target.copy(spec = spec.id)
                        val ccId = mapping?.let { it % 2048 }
                        keys {
                            keyButton(spec.label, pending == learn) {
                                midi.learn.value = if (pending == learn) null else learn
                            }
                            keyButton(if (ccId == null) "—" else "CLR ${ccId/128+1} · CC${ccId%128}", enabled = ccId != null) {
                                if (mapping != null) midi.update(slot) { it.unbindKnob(knob) }
                            }
                        }
                    }
                } else if (pair == null) {
                    label("Edit this pad first. A keeps the original strike and B plays the edit.", fg)
                } else {
                    label(if (blind) "BLIND  /  X & Y" else "A  ORIGINAL     B  EDITED", accent)
                    keys {
                        repeat(2) { i ->
                            keyButton(if (blind) listOf("X","Y")[i] else listOf("A","B")[i], side == i, prepared != null) {
                                side = i
                                val pairNow = prepared ?: return@keyButton
                                val hit = if ((i == 1) xor (blind && swap)) pairNow.second else pairNow.first
                                vm.previewPlayer.playPad(hit)
                            }
                        }
                    }
                    keys {
                        keyButton("MATCH", matched) { matched = !matched }
                        keyButton(if (blind) "REVEAL" else "BLIND", blind) {
                            if (!blind) { swap = Random.nextBoolean(); side = -1 }
                            else if (swap && side >= 0) side = 1 - side
                            blind = !blind
                        }
                    }
                    label("MATCH uses the loudest 80 ms. Your kit and exports stay unchanged.")
                }
            }
            keys { keyButton("DONE") { close() } }
        }
    }
}
