package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
    val currentPad by rememberUpdatedState(pad)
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
    val (slot, profile) = active ?: return
    val pending by midi.learn.collectAsState()
    val message by midi.message.collectAsState()
    val bank = state.activeBankSnapshotKey
    var compare by remember { mutableStateOf(false) }
    var matched by remember { mutableStateOf(true) }
    var blind by remember { mutableStateOf(false) }
    var swap by remember { mutableStateOf(false) }
    var side by remember(bank, index) { mutableStateOf(-1) }
    var startedHere by remember { mutableStateOf(false) }
    LaunchedEffect(bank, index) {
        midi.message.value = "Notes 36–51  ·  CC 1–8"
    }
    val pair = remember(pad, compare) { if (compare) vm.comparePair(state) else null }
    val prepared by produceState<Pair<KitPad,KitPad>?>(null, pair, matched) {
        value = null
        if (pair != null) value = withContext(Dispatchers.Default) {
            MatchedAudition.prepare(pair.first, pair.second, matched)
        }
    }
    val selected = if (side < 0) null else if ((side == 1) xor (blind && swap)) prepared?.second else prepared?.first
    DisposableEffect(bank, index) {
        onDispose {
            midi.learn.value = null
            vm.audition(currentPad, null)
            if (startedHere && vm._state.value.isGroovePlaying) vm.stopGroove()
        }
    }
    LaunchedEffect(selected, compare, state.isGroovePlaying) {
        vm.audition(currentPad, if (compare && state.isGroovePlaying) selected else null)
    }
    @Composable fun label(text: String, color: Color = dim) {
        Text(text, color = color, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    }
    @Composable fun RowScope.keyButton(text: String, active: Boolean = false, enabled: Boolean = true, hit: () -> Unit) {
        val shape = RoundedCornerShape(5.dp)
        Box(Modifier.weight(1f).heightIn(min = 42.dp)
            .background(if (active) accent else fg.copy(alpha = .055f), shape)
            .border(1.dp, if (active) accent else dim.copy(alpha = .55f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = hit).padding(horizontal = 4.dp, vertical = 6.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text(text, color = if (!enabled) dim else if (active) contrastOnFill(accent, bg) else fg,
                fontSize = if (isDesktopPlatform) 12.sp else 11.sp,
                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
    @Composable fun keys(content: @Composable RowScope.() -> Unit) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), content = content)
    }
    PlatformPopupWindow(
        title = "404BOOM — MIDI · A/B",
        onDismiss = close,
        widthDp = 490,
        heightDp = 640
    ) {
        Column(Modifier.fillMaxSize().background(bg, RoundedCornerShape(12.dp))
            .border(1.dp, dim, RoundedCornerShape(12.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            label("PAD ${index+1}   /   ${pad.name}", accent)
            keys {
                keyButton("MIDI IN", !compare) {
                    if (startedHere && state.isGroovePlaying) vm.stopGroove()
                    startedHere = false
                    compare = false
                    side = -1
                }
                keyButton("A/B LAB", compare) { compare = true; midi.learn.value = null }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!compare) {
                    label("CONTROLLER  /  SAVED LOCALLY")
                    keys {
                        repeat(4) { i -> keyButton("P${i+1}", i == slot) { midi.select(i) } }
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
                    label("VELOCITY")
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
                                if (!state.isGroovePlaying) vm.previewPlayer.playPad(hit)
                            }
                        }
                    }
                    keys {
                        keyButton("MATCH", matched) { matched = !matched }
                        keyButton(if (blind) "REVEAL" else "BLIND", blind) {
                            if (!blind) { swap = Random.nextBoolean(); side = if (state.isGroovePlaying) 0 else -1 }
                            else if (swap && side >= 0) side = 1 - side
                            blind = !blind
                        }
                    }
                    keys {
                        keyButton(if (state.isGroovePlaying) "STOP GROOVE" else "PLAY GROOVE", state.isGroovePlaying) {
                            startedHere = !state.isGroovePlaying
                            if (startedHere && selected != null) vm.audition(pad, selected)
                            vm.toggleGroovePlay()
                        }
                    }
                    label("MATCH uses the loudest 80 ms. Groove changes follow the pattern. Your kit and exports stay unchanged.")
                }
            }
            keys { keyButton("DONE") { close() } }
        }
    }
}
