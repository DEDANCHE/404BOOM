package com.dedanche.sp404companion.ui.screens

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.seq.SEQ_BANKS
import com.dedanche.sp404companion.core.seq.SEQ_PADS
import com.dedanche.sp404companion.core.seq.SEQ_STEP
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqEvent
import com.dedanche.sp404companion.core.seq.SeqMidi
import com.dedanche.sp404companion.core.seq.SeqMix
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqProject
import com.dedanche.sp404companion.core.seq.SeqQuantize
import com.dedanche.sp404companion.core.seq.SeqSubstep
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.SequencerSession
import kotlin.math.roundToInt

private enum class PatternMode(val label: String) {
    SELECT("PATTERN SELECT"),
    DESTINATION("REC · CHOOSE SLOT"),
    SETUP("RECORD SETTING"),
    LIVE("REAL-TIME"),
    LIVE_SETUP("RECORD SETTING"),
    STEP_SETUP("RECORD SETTING"),
    STEPS("TR-REC"),
    SOUND("SUB PAD · CHOOSE SOUND"),
    MICROSCOPE("MICROSCOPE"),
    EDIT_CHOOSE("PATTERN EDIT · CHOOSE PATTERN"),
    EDIT("PATTERN EDIT"),
    COPY_FROM("COPY · CHOOSE SOURCE"),
    COPY_TO("COPY · CHOOSE DESTINATION"),
    DELETE("DEL · CHOOSE PATTERN")
}

internal data class SeqColors(
    val fg: Color, val bg: Color, val accent: Color, val dim: Color, val padPalette: List<Color>
)
private data class SeqConfirmation(val text: String, val action: () -> Unit)

@Composable
internal fun AsciiSequencer(
    state: GeneratorUiState,
    session: SequencerSession,
    fg: Color,
    bg: Color,
    accent: Color,
    dim: Color,
    padPalette: List<Color>,
    modifier: Modifier = Modifier
) {
    val project by session.project.collectAsState()
    val status by session.status.collectAsState()
    val transport by session.transport.collectAsState()
    val audioSettings by session.audioSettings.collectAsState()
    val colors = SeqColors(fg, bg, accent, dim, padPalette)
    var page by rememberSaveable { mutableIntStateOf(0) }
    var soundBank by rememberSaveable {
        mutableIntStateOf(state.activeCollectorBankIndex.coerceIn(0, SEQ_BANKS - 1))
    }
    val tabState = rememberSaveableStateHolder()
    val midiLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/midi"),
        onResult = session::writeMidi
    )

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SeqKey("PAT", colors, selected = page == 0) { page = 0 }
            SeqKey("MIX", colors, selected = page == 1) { page = 1 }
            SeqKey("GEN", colors, selected = page == 2) { page = 2 }
        }
        transport.playing?.let { SeqText("PLAY ${it.label} · BAR ${transport.bar + 1}", accent) }
        if (transport.playingDraft) SeqText("GEN · BAR ${transport.bar + 1}", accent)
        if (transport.queuedDraft) SeqText("PREPARE GEN", fg)
        transport.queued?.takeIf { it != transport.playing }?.let {
            SeqText(if (transport.playing == null) "PREPARE ${it.label}" else "NEXT ${it.label}", fg)
        }
        val loaded = project
        if (loaded == null) {
            SeqText(status ?: "LOADING SEQ PROJECT…", fg)
            return@Column
        }
        tabState.SaveableStateProvider(when (page) { 1 -> "mix"; 2 -> "gen"; else -> "pat" }) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when (page) {
                    1 -> SeqMixer(state, loaded, session, soundBank, { soundBank = it }, colors)
                    2 -> AsciiSeqGenerator(state, loaded, session, transport, soundBank, { soundBank = it }, colors)
                    else -> SeqPatternEditor(state, loaded, session, transport, soundBank, { soundBank = it }, colors) { address, profile ->
                        session.prepareMidi(address, profile)?.let { midiLauncher.launch(it) }
                    }
                }
            }
        }
        status?.let { SeqText(it, accent) }
        audioSettings.error?.let { SeqText(it, accent) }
    }
}

@Composable
private fun SeqPatternEditor(
    state: GeneratorUiState,
    project: SeqProject,
    session: SequencerSession,
    transport: SequencerSession.Transport,
    soundBank: Int,
    onSoundBank: (Int) -> Unit,
    colors: SeqColors,
    onExport: (SeqAddress, SeqMidi.Profile) -> Unit
) {
    var mode by rememberSaveable { mutableStateOf(PatternMode.SELECT) }
    var patternBank by rememberSaveable { mutableIntStateOf(0) }
    var selectedSlot by rememberSaveable { mutableIntStateOf(0) }
    var draftSlot by rememberSaveable { mutableIntStateOf(-1) }
    var draftBpm by rememberSaveable { mutableIntStateOf(120) }
    var draftSwing by rememberSaveable { mutableIntStateOf(0) }
    var draftBeats by rememberSaveable { mutableIntStateOf(4) }
    var draftBars by rememberSaveable { mutableIntStateOf(1) }
    var sourceSlot by rememberSaveable { mutableIntStateOf(-1) }
    var selectedSound by rememberSaveable { mutableIntStateOf(-1) }
    var bar by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var holdStep by rememberSaveable { mutableStateOf(false) }
    var realtime by rememberSaveable { mutableStateOf(true) }
    var quantizeIndex by rememberSaveable { mutableIntStateOf(SeqQuantize.OFF.ordinal) }
    var strength by rememberSaveable { mutableIntStateOf(100) }
    var substepIndex by rememberSaveable { mutableIntStateOf(0) }
    var holdLength by rememberSaveable { mutableIntStateOf(1) }
    var stepVelocity by rememberSaveable { mutableIntStateOf(90) }
    var stepPitch by rememberSaveable { mutableIntStateOf(0) }
    var startPercent by rememberSaveable { mutableIntStateOf(0) }
    var microscopeReady by rememberSaveable { mutableStateOf(false) }
    var microscopeTick by rememberSaveable { mutableIntStateOf(0) }
    var microscopeItem by rememberSaveable { mutableIntStateOf(0) }
    var erase by rememberSaveable { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var shift by rememberSaveable { mutableStateOf(false) }
    var valueHeld by rememberSaveable { mutableStateOf(false) }
    var jump by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<SeqConfirmation?>(null) }

    val target = SeqAddress(selectedSlot / SEQ_PADS, selectedSlot % SEQ_PADS)
    val pattern = project.patterns[target] ?: if (draftSlot == target.index) {
        SeqPattern(bpm = draftBpm, swing = draftSwing, beats = draftBeats, bars = draftBars)
    } else null
    val sound = selectedSound.takeIf { it >= 0 }?.let { SeqAddress(it / SEQ_PADS, it % SEQ_PADS) }
    val take by session.take.collectAsState()
    val canUndo by session.canUndo.collectAsState()
    val metronome by session.metronome.collectAsState()
    val metroVolume by session.metroVolume.collectAsState()
    val countIn by session.countIn.collectAsState()
    val quantize = SeqQuantize.entries[quantizeIndex]
    val substep = SeqSubstep.values[substepIndex]
    val isEditing = mode in setOf(PatternMode.SETUP, PatternMode.STEPS, PatternMode.SOUND, PatternMode.MICROSCOPE,
        PatternMode.LIVE, PatternMode.LIVE_SETUP, PatternMode.STEP_SETUP, PatternMode.EDIT)
    val editingBar = bar.coerceAtMost((pattern?.bars ?: 1) - 1)
    val lastPage = if ((pattern?.stepsPerBar ?: 16) > SEQ_PADS) 1 else 0
    val editingPage = page.coerceAtMost(lastPage)
    val live = mode == PatternMode.LIVE
    val recordSettings = mode == PatternMode.SETUP || mode == PatternMode.LIVE_SETUP || mode == PatternMode.STEP_SETUP

    LaunchedEffect(take, mode) {
        if (take == null && (mode == PatternMode.LIVE || mode == PatternMode.LIVE_SETUP)) mode = PatternMode.SELECT
    }

    DisposableEffect(session, mode, held, sound) {
        if (mode == PatternMode.STEPS && held) session.setHeldSound(sound)
        onDispose { if (mode == PatternMode.STEPS && held) session.setHeldSound(null) }
    }

    fun select(address: SeqAddress) {
        selectedSlot = address.index
        bar = 0
        page = 0
    }

    fun exit() {
        mode = when (mode) {
            PatternMode.SOUND -> PatternMode.STEPS
            PatternMode.MICROSCOPE, PatternMode.STEP_SETUP -> PatternMode.STEPS
            PatternMode.LIVE_SETUP -> PatternMode.LIVE
            PatternMode.LIVE -> {
                session.finishRecording()
                PatternMode.SELECT
            }
            PatternMode.SELECT -> {
                session.stop()
                PatternMode.SELECT
            }
            else -> PatternMode.SELECT
        }
        shift = false
        valueHeld = false
        jump = false
        erase = false
        microscopeReady = false
        held = false
        if (mode == PatternMode.SELECT) draftSlot = -1
    }

    fun saveSettings(edited: SeqPattern) {
        if (draftSlot == target.index) {
            draftBpm = edited.bpm
            draftSwing = edited.swing
            draftBeats = edited.beats
            draftBars = edited.bars
        } else session.updatePattern(target, edited)
    }

    fun commitDraft() {
        if (draftSlot == target.index && pattern != null) {
            session.updatePattern(target, pattern)
            draftSlot = -1
        }
    }

    fun resize(current: SeqPattern, beats: Int, bars: Int) {
        val resized = current.resized(beats.coerceIn(1, 7), bars.coerceIn(1, 64))
        val update = {
            saveSettings(resized)
            bar = bar.coerceAtMost(resized.bars - 1)
            page = 0
        }
        if (resized.events.size < current.events.size) {
            confirm = SeqConfirmation("REMOVE NOTES OUTSIDE THE NEW RANGE?", update)
        } else {
            update()
        }
    }

    BackHandler(mode != PatternMode.SELECT || transport.running) { exit() }
    confirm?.let { request ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            text = { SeqText(request.text, colors.fg) },
            confirmButton = {
                TextButton(onClick = { confirm = null; request.action() }) { Text("CONFIRM") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("CANCEL") } },
            containerColor = colors.bg
        )
    }

    val details = if (pattern == null) {
        "EMPTY"
    } else {
        "BPM ${pattern.bpm} · SWING ${if (pattern.swing > 0) "+" else ""}${pattern.swing} · " +
            "${pattern.beats}/4 · BAR ${editingBar + 1}/${pattern.bars}"
    }
    SeqText("${target.label} · ${mode.label}", colors.accent)
    SeqText(details, colors.fg)
    if (live) {
        val label = when (take?.mode) {
            SequencerSession.RecordMode.WAITING -> if (take?.request == 0L) "COUNTIN WAIT" else "WAIT FOR REC"
            SequencerSession.RecordMode.RECORDING -> if (erase) "ERASE · HOLD A PAD" else "REC"
            SequencerSession.RecordMode.REHEARSAL -> "REHEARSAL"
            null -> "REHEARSAL"
        }
        SeqText("$label · QTZ ${quantize.label}", colors.accent)
    }
    if (mode == PatternMode.STEPS) {
        SeqText(
            "${if (holdStep) "HOLD STEP" else "TRIG"} · ${sound?.let { "${it.label} ${state.seqSoundName(it) ?: "EMPTY"}" } ?: "SELECT SOUND WITH SUB PAD"}",
            colors.fg
        )
    }
    when {
        mode == PatternMode.SOUND || live -> SeqBankKeys("SOUNDS", soundBank, onSoundBank, colors)
        !isEditing -> SeqBankKeys("PATTERNS", patternBank, { patternBank = it }, colors)
    }

    SeqKeyRow {
        SeqKey("PATTERN SELECT", colors, selected = mode == PatternMode.SELECT, enabled = !live || shift && canUndo) {
            if (shift && live) session.undoRecording()
            else {
                session.finishRecording()
                draftSlot = -1
                mode = PatternMode.SELECT
                jump = false
            }
            shift = false
        }
        SeqKey("PATTERN EDIT", colors,
            enabled = mode == PatternMode.SELECT || mode == PatternMode.STEPS && sound != null,
            selected = microscopeReady || mode == PatternMode.EDIT) {
            if (mode == PatternMode.STEPS) microscopeReady = !microscopeReady
            else mode = PatternMode.EDIT_CHOOSE
        }
        SeqKey("RECORD SETTING", colors, selected = recordSettings,
            enabled = live || mode == PatternMode.STEPS || recordSettings) {
            mode = when (mode) {
                PatternMode.LIVE -> PatternMode.LIVE_SETUP
                PatternMode.STEPS -> PatternMode.STEP_SETUP
                else -> mode
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        SeqKey("REC", colors, selected = mode == PatternMode.DESTINATION || live || mode == PatternMode.STEPS,
            enabled = mode == PatternMode.SELECT || mode == PatternMode.SETUP || live) {
            val current = transport.playing
            mode = when {
                shift && current != null && mode == PatternMode.SELECT -> {
                    select(current)
                    session.enterStepRecording(current)
                    PatternMode.STEPS
                }
                mode == PatternMode.SETUP && realtime -> {
                    commitDraft()
                    if (session.beginRecording(target)) PatternMode.LIVE else mode
                }
                mode == PatternMode.SETUP -> {
                    commitDraft()
                    session.enterStepRecording(target)
                    PatternMode.STEPS
                }
                live -> {
                    if (take == null) session.beginRecording(target) else session.toggleRehearsal()
                    erase = false
                    mode
                }
                current != null -> {
                    select(current)
                    if (session.beginRecording(current)) PatternMode.LIVE else mode
                }
                else -> PatternMode.DESTINATION
            }
            shift = false
        }
        SeqKey("EXIT", colors,
            enabled = mode != PatternMode.SELECT || transport.running, onClick = ::exit)
    }
    SeqKeyRow {
        SeqKey("SHIFT", colors, selected = shift) { shift = !shift }
        if (mode == PatternMode.SELECT || mode == PatternMode.SOUND || mode == PatternMode.STEPS) {
            SeqKey("VALUE", colors, selected = valueHeld) { valueHeld = !valueHeld }
        }
        SeqKey("SUB PAD", colors, selected = mode == PatternMode.SOUND || (mode == PatternMode.SELECT && jump),
            enabled = mode == PatternMode.SELECT || mode == PatternMode.STEPS || mode == PatternMode.SOUND) {
            if (mode == PatternMode.SELECT) jump = !jump
            else mode = if (mode == PatternMode.SOUND) PatternMode.STEPS else PatternMode.SOUND
        }
        SeqKey("REMAIN", colors, selected = mode == PatternMode.SETUP && realtime || mode == PatternMode.STEPS && holdStep,
            enabled = mode == PatternMode.SETUP || mode == PatternMode.STEPS) {
            if (mode == PatternMode.SETUP) realtime = !realtime else holdStep = !holdStep
        }
        SeqKey("HOLD", colors, selected = held, enabled = mode == PatternMode.STEPS && sound != null) { held = !held }
        SeqKey("COPY", colors, selected = mode == PatternMode.COPY_FROM || mode == PatternMode.COPY_TO,
            enabled = mode == PatternMode.SELECT || mode == PatternMode.COPY_FROM || mode == PatternMode.COPY_TO) {
            mode = PatternMode.COPY_FROM
        }
        SeqKey("DEL", colors, selected = mode == PatternMode.DELETE || erase,
            enabled = mode == PatternMode.SELECT || mode == PatternMode.STEPS ||
                (live && take?.mode == SequencerSession.RecordMode.RECORDING)) {
            if (live || mode == PatternMode.STEPS) erase = !erase else mode = PatternMode.DELETE
        }
    }
    if (mode == PatternMode.SELECT && pattern?.events?.isNotEmpty() == true) {
        SeqKeyRow {
            SeqKey("EXPORT 404 MID", colors) { onExport(target, SeqMidi.Profile.SP404) }
            SeqKey("EXPORT MID", colors) { onExport(target, SeqMidi.Profile.STANDARD) }
        }
    }
    if (pattern != null && recordSettings) {
        val liveSettings = mode == PatternMode.LIVE_SETUP || (mode == PatternMode.SETUP && realtime)
        SeqText(if (liveSettings) "REC MODE REAL-TIME" else "REC MODE TR-REC", colors.accent)
        SeqAdjust("CTRL 1 · BPM", pattern.bpm.toString(), colors) { delta ->
            saveSettings(pattern.copy(bpm = (pattern.bpm + delta).coerceIn(40, 200)))
        }
        if (mode == PatternMode.SETUP) {
            if (shift) SeqAdjust("CTRL 2 · TIME SIGN", "${pattern.beats}/4", colors) { delta ->
                resize(pattern, pattern.beats + delta, pattern.bars)
            } else SeqAdjust("CTRL 2 · LENGTH", pattern.bars.toString(), colors) { delta ->
                resize(pattern, pattern.beats, pattern.bars + delta)
            }
        }
        when {
            shift -> SeqAdjust("CTRL 3 · METRO VOL", metroVolume.toString(), colors) { delta ->
                session.setMetroVolume(metroVolume + delta)
            }
            !liveSettings || quantize.shuffled -> SeqAdjust("CTRL 3 · SHUFFLE", pattern.swing.toString(), colors) { delta ->
                saveSettings(pattern.copy(swing = (pattern.swing + delta).coerceIn(-50, 50)))
            }
            quantize != SeqQuantize.OFF -> SeqAdjust("CTRL 3 · STRENGTH", "$strength%", colors) { delta ->
                strength = (strength + delta).coerceIn(0, 100)
            }
        }
        if (liveSettings) SeqAdjust("VALUE · QTZ", quantize.label, colors) { delta ->
            quantizeIndex = (quantizeIndex + delta).coerceIn(SeqQuantize.entries.indices)
        }
        if (shift) SeqKeyRow {
            SeqKey("9 CLICK", colors, selected = metronome) { session.toggleMetronome(); shift = false }
            if (liveSettings) SeqKey("10 COUNTIN ${countIn.label}", colors) { session.cycleCountIn(); shift = false }
        }
        return
    }
    if (pattern != null && mode == PatternMode.EDIT) {
        SeqAdjust("CTRL 1 · BPM", pattern.bpm.toString(), colors) { delta ->
            session.updatePattern(target, pattern.copy(bpm = (pattern.bpm + delta).coerceIn(40, 200)))
        }
        if (pattern.playbackBars < pattern.bars) {
            SeqAdjust("CTRL 2 · LOOP START", (pattern.loopStartBar + 1).toString(), colors) { delta ->
                val start = (pattern.loopStartBar + delta).coerceIn(0, pattern.bars - pattern.playbackBars)
                session.updatePattern(target, pattern.copy(loopStartBar = start))
            }
        }
        val choices = listOf(1, 2, 4, 8, 16, 32, 64).filter { it < pattern.bars } + pattern.bars
        SeqAdjust("CTRL 3 · LENGTH", pattern.playbackBars.toString(), colors) { delta ->
            val index = choices.indexOf(pattern.playbackBars).coerceAtLeast(0)
            val bars = choices[(index + delta).coerceIn(choices.indices)]
            session.updatePattern(target, pattern.copy(loopStartBar = pattern.loopStartBar.coerceAtMost(pattern.bars - bars),
                loopBars = if (bars == pattern.bars) 0 else bars))
        }
        return
    }
    if (pattern != null && mode == PatternMode.MICROSCOPE && sound != null) {
        val items = pattern.events.filter { it.sound == sound && it.tick in microscopeTick until microscopeTick + SEQ_STEP }
            .sortedBy { pattern.startOf(it) }
        val itemIndex = microscopeItem.coerceAtMost(items.lastIndex)
        val note = items.getOrNull(itemIndex)
        if (note == null) {
            SeqText("NO NOTE", colors.dim)
        } else {
            SeqMicroscope(pattern, note, itemIndex, items.size, colors,
                onItem = { microscopeItem = (itemIndex + it).coerceIn(items.indices) },
                onEdit = { edited ->
                    if (session.editNote(target, note, edited) && edited != null && note.tick != edited.tick) {
                        microscopeTick = edited.tick / SEQ_STEP * SEQ_STEP
                        microscopeItem = pattern.events.count {
                            it != note && it.sound == edited.sound && it.tick in microscopeTick until microscopeTick + SEQ_STEP &&
                                pattern.startOf(it) < pattern.startOf(edited)
                        }
                        bar = edited.tick / pattern.barTicks
                        page = (edited.tick % pattern.barTicks) / (SEQ_STEP * SEQ_PADS)
                    }
                })
        }
        return
    }
    if (pattern != null && mode == PatternMode.STEPS) {
        if (erase) SeqKeyRow {
            SeqKey("A/F", colors, enabled = sound != null) { session.eraseBar(target, editingBar, sound); erase = false }
            SeqKey("B/G", colors) { session.eraseBar(target, editingBar, null); erase = false }
        }
        if (shift) {
            SeqAdjust("CTRL 1 · BPM", pattern.bpm.toString(), colors) { delta ->
                session.updatePattern(target, pattern.copy(bpm = (pattern.bpm + delta).coerceIn(40, 200)))
            }
            SeqAdjust("CTRL 2 · SHUFFLE", pattern.swing.toString(), colors) { delta ->
                session.updatePattern(target, pattern.copy(swing = (pattern.swing + delta).coerceIn(-50, 50)))
            }
            SeqAdjust("CTRL 3 · START", "$startPercent%", colors) { delta ->
                startPercent = (startPercent + delta).coerceIn(-50, 99)
            }
        } else {
            if (holdStep) SeqAdjust("CTRL 1 · HOLD STEP", if (holdLength == 33) "LAST" else holdLength.toString(), colors) {
                holdLength = (holdLength + it).coerceIn(1, 33)
            } else if (startPercent == 0) SeqAdjust("CTRL 1 · SUBSTEP", substep.label, colors) {
                substepIndex = (substepIndex + it).coerceIn(SeqSubstep.values.indices)
            }
            SeqAdjust("CTRL 2 · PITCH", stepPitch.toString(), colors) { stepPitch = (stepPitch + it).coerceIn(-12, 12) }
            SeqAdjust("CTRL 3 · VELOCITY", stepVelocity.toString(), colors) { stepVelocity = (stepVelocity + it).coerceIn(0, 127) }
        }
        SeqKeyRow {
            SeqKey("VALUE −", colors, enabled = editingBar > 0) { bar = editingBar - 1 }
            SeqKey("VALUE +", colors, enabled = editingBar + 1 < pattern.bars) { bar = editingBar + 1 }
            if (lastPage > 0) {
                SeqKey("STEPS ${editingPage + 1}/2", colors) { page = 1 - editingPage }
            }
        }
    }
    if (isEditing && !live && mode != PatternMode.STEPS && mode != PatternMode.SOUND) return

    val steps = remember(pattern, sound, editingBar, editingPage) {
        val pageStart = (pattern?.barTicks ?: 0) * editingBar + editingPage * SEQ_PADS * SEQ_STEP
        pattern?.events.orEmpty().filter { it.sound == sound && it.tick in pageStart until pageStart + SEQ_PADS * SEQ_STEP }
            .mapTo(HashSet()) { (it.tick - pageStart) / SEQ_STEP }
    }
    AsciiPadGrid(Modifier.fillMaxWidth()) { pad, cellModifier, compact ->
        val isSound = mode == PatternMode.SOUND || live
        val address = SeqAddress(if (isSound) soundBank else patternBank, pad)
        val step = editingPage * SEQ_PADS + pad
        val filled = if (isSound) state.seqSoundName(address) != null
            else project.patterns.containsKey(address)
        val clickShortcut = pad == 8 && shift && (live || mode == PatternMode.SELECT || mode == PatternMode.STEPS)
        val countShortcut = pad == 9 && shift && (live || mode == PatternMode.SELECT)
        val enabled = when (mode) {
            PatternMode.STEPS -> pattern != null && sound != null && step < pattern.stepsPerBar
            PatternMode.COPY_FROM, PatternMode.DELETE, PatternMode.EDIT_CHOOSE -> filled
            PatternMode.DESTINATION -> !filled
            PatternMode.COPY_TO -> address.index != sourceSlot
            PatternMode.SOUND, PatternMode.LIVE -> filled
            else -> true
        }
        val playhead = mode == PatternMode.STEPS && transport.playing == target &&
            transport.bar == editingBar && transport.step == step
        val liveSlot = mode == PatternMode.SELECT && transport.playing == address
        val nextSlot = mode == PatternMode.SELECT && transport.queued == address && !liveSlot
        val shortcut = clickShortcut || countShortcut
        val activeStep = mode == PatternMode.STEPS && pad in steps
        val selected = when {
            shortcut -> false
            mode == PatternMode.STEPS -> activeStep
            isSound -> filled && address == sound
            else -> filled && address == target
        }
        val label = when {
            clickShortcut -> "CLICK"
            countShortcut -> "COUNTIN"
            liveSlot -> "[PLAY]"
            nextSlot -> "[NEXT]"
            mode == PatternMode.STEPS -> if (activeStep) "[ON]" else if (enabled) "[OFF]" else ""
            isSound -> state.seqSoundName(address)?.uppercase() ?: "[EMPTY]"
            filled -> "${project.patterns.getValue(address).bpm} BPM"
            else -> "[EMPTY]"
        }
        SeqPad(
            number = if (mode == PatternMode.STEPS && !shortcut) step + 1 else pad + 1,
            paletteIndex = pad,
            label = label,
            colors = colors,
            modifier = cellModifier,
            compact = compact,
            enabled = enabled || shortcut,
            highlighted = selected,
            filled = if (mode == PatternMode.STEPS) activeStep || shortcut else filled || shortcut,
            lit = playhead || liveSlot || (clickShortcut && metronome),
            queued = nextSlot,
            strike = if (live && !shortcut && !erase) { time, velocity ->
                session.strike(address, time, velocity, quantize, strength)
            } else null,
            beginErase = if (live && !shortcut && erase) { first ->
                session.beginErase(address, first)
            } else null
        ) {
            if (clickShortcut) {
                session.toggleMetronome()
                shift = false
                return@SeqPad
            }
            if (countShortcut) {
                session.cycleCountIn()
                shift = false
                return@SeqPad
            }
            when (mode) {
                PatternMode.SELECT -> {
                    select(address)
                    if (filled && !shift && !valueHeld) session.launchPattern(address, immediate = jump)
                    shift = false
                    valueHeld = false
                    jump = false
                }
                PatternMode.DESTINATION -> {
                    select(address)
                    draftSlot = address.index
                    val initial = SeqPattern()
                    draftBpm = initial.bpm
                    draftSwing = initial.swing
                    draftBeats = initial.beats
                    draftBars = initial.bars
                    mode = PatternMode.SETUP
                }
                PatternMode.STEPS -> {
                    val edited = pattern ?: return@SeqPad
                    val selected = sound ?: return@SeqPad
                    val tick = editingBar * edited.barTicks + step * SEQ_STEP
                    if (microscopeReady) {
                        microscopeTick = tick
                        microscopeItem = 0
                        microscopeReady = false
                        mode = PatternMode.MICROSCOPE
                    } else if (!erase) {
                        val duration = when {
                            !holdStep -> SEQ_STEP / 2
                            holdLength == 33 -> edited.lengthTicks - tick
                            else -> minOf(holdLength * SEQ_STEP, edited.lengthTicks - tick)
                        }
                        session.toggleStep(target, selected, tick, duration, stepVelocity, stepPitch,
                            startPercent, substep, holdStep)
                    }
                }
                PatternMode.SOUND -> {
                    selectedSound = address.index
                    if (!valueHeld) session.audition(address)
                    valueHeld = false
                    mode = PatternMode.STEPS
                }
                PatternMode.COPY_FROM -> {
                    sourceSlot = address.index
                    mode = PatternMode.COPY_TO
                }
                PatternMode.COPY_TO -> {
                    val source = project.patterns[SeqAddress(sourceSlot / SEQ_PADS, sourceSlot % SEQ_PADS)]
                        ?: return@SeqPad
                    val copy = {
                        session.updatePattern(address, source)
                        select(address)
                        mode = PatternMode.SELECT
                    }
                    if (filled) confirm = SeqConfirmation("REPLACE PATTERN ${address.label}?", copy)
                    else copy()
                }
                PatternMode.DELETE -> confirm = SeqConfirmation("DELETE PATTERN ${address.label}?") {
                    session.updatePattern(address, null)
                    mode = PatternMode.SELECT
                }
                PatternMode.EDIT_CHOOSE -> { select(address); mode = PatternMode.EDIT }
                PatternMode.SETUP, PatternMode.LIVE_SETUP, PatternMode.STEP_SETUP,
                PatternMode.LIVE, PatternMode.MICROSCOPE, PatternMode.EDIT -> Unit
            }
        }
    }
}

@Composable
private fun SeqMixer(
    state: GeneratorUiState,
    project: SeqProject,
    session: SequencerSession,
    bank: Int,
    onBank: (Int) -> Unit,
    colors: SeqColors
) {
    DisposableEffect(session, bank) {
        onDispose(session::restoreMix)
    }
    var shift by rememberSaveable { mutableStateOf(false) }
    var reverse by rememberSaveable { mutableStateOf(false) }
    var padMuteMode by rememberSaveable { mutableStateOf(false) }
    SeqBankKeys("SOUNDS", bank, onBank, colors)
    SeqKeyRow {
        SeqKey("SHIFT", colors, selected = shift) {
            shift = !shift
            if (!shift) { reverse = false; padMuteMode = false }
        }
        SeqKey("REVERSE", colors, selected = reverse, enabled = shift) { reverse = !reverse }
        SeqKey("REMAIN", colors, selected = padMuteMode, enabled = shift && reverse) {
            padMuteMode = !padMuteMode
        }
        SeqKey("EXIT", colors, enabled = shift || reverse || padMuteMode) {
            shift = false; reverse = false; padMuteMode = false
        }
    }
    repeat(SEQ_PADS) { index ->
        val address = SeqAddress(bank, index)
        val name = state.seqSoundName(address)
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
                        if (!padMuteMode) { shift = false; reverse = false }
                    } else session.audition(address)
                }.padding(4.dp)
            ) {
                SeqText(address.label, colors.accent)
                SeqText(name ?: "EMPTY", if (name == null) colors.dim else colors.fg, maxLines = 1)
                if (settings.muted) SeqText("MUTE", colors.accent)
            }
            Column(Modifier.weight(1.6f)) {
                SeqFader("VOLUME", level, 0f..127f, colors, name != null,
                    onChange = {
                        level = it
                        session.previewMix(address) { it.copy(level = level.roundToInt(), pan = pan.roundToInt()) }
                    },
                    onFinish = { session.updateMix(address) { it.copy(level = level.roundToInt()) } })
                SeqFader("PAN", pan, -50f..50f, colors, name != null,
                    onChange = {
                        pan = it
                        session.previewMix(address) { it.copy(level = level.roundToInt(), pan = pan.roundToInt()) }
                    },
                    onFinish = { session.updateMix(address) { it.copy(pan = pan.roundToInt()) } })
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
        Slider(value, onChange, Modifier.weight(1f), enabled = enabled, valueRange = range,
            onValueChangeFinished = onFinish,
            colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent))
        SeqText(value.roundToInt().toString().padStart(4, ' '), colors.fg)
    }
}

@Composable
internal fun SeqAdjust(label: String, value: String, colors: SeqColors, onAdjust: (Int) -> Unit) {
    SeqKeyRow {
        SeqText("$label  $value", colors.fg)
        SeqKey("−", colors) { onAdjust(-1) }
        SeqKey("+", colors) { onAdjust(1) }
    }
}

@Composable
private fun SeqMicroscope(
    pattern: SeqPattern,
    note: SeqEvent,
    index: Int,
    size: Int,
    colors: SeqColors,
    onItem: (Int) -> Unit,
    onEdit: (SeqEvent?) -> Unit
) {
    SeqText(note.sound.label, colors.accent)
    if (size > 1) SeqAdjust("CTRL 1 · ITEM", "${index + 1}/$size", colors, onItem)
    SeqAdjust("CTRL 2 · PITCH", note.pitch.toString(), colors) {
        onEdit(note.copy(pitch = (note.pitch + it).coerceIn(-12, 12)))
    }
    SeqAdjust("CTRL 3 · VELOCITY", note.velocity.toString(), colors) {
        onEdit(note.copy(velocity = (note.velocity + it).coerceIn(0, 127)))
    }
    val position = pattern.startOf(note)
    SeqAdjust("VALUE · POSITION", position.toString(), colors) {
        val moved = (position + it).coerceIn(0, pattern.lengthTicks - 1)
        onEdit(pattern.moveEvent(note, moved))
    }
    SeqKey("DEL", colors) { onEdit(null) }
}

@Composable
internal fun SeqBankKeys(label: String, selected: Int, onBank: (Int) -> Unit, colors: SeqColors) {
    SeqKeyRow {
        SeqText("$label ${'A' + selected}", colors.accent)
        for (bank in 0 until SEQ_BANKS / 2) {
            val other = bank + SEQ_BANKS / 2
            SeqKey("${'A' + bank}/${'A' + other}", colors, selected = selected == bank || selected == other) {
                onBank(if (selected == bank) other else bank)
            }
        }
    }
}

@Composable
internal fun SeqKeyRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        content()
    }
}

@Composable
internal fun SeqKey(
    label: String,
    colors: SeqColors,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    if (enabled) AsciiTabButton("[$label]", selected, colors.fg, colors.bg, onClick)
    else SeqText("[$label]", colors.dim, Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
}

@Composable
internal fun SeqPad(
    number: Int,
    paletteIndex: Int,
    label: String,
    colors: SeqColors,
    modifier: Modifier,
    compact: Boolean,
    enabled: Boolean,
    highlighted: Boolean,
    filled: Boolean,
    lit: Boolean,
    queued: Boolean,
    strike: ((Long, Int) -> Unit)? = null,
    beginErase: ((Long) -> ((Long) -> Unit)?)? = null,
    onClick: () -> Unit
) {
    val latestStrike by rememberUpdatedState(strike)
    val latestErase by rememberUpdatedState(beginErase)
    val input = if (enabled && (strike != null || beginErase != null)) {
        Modifier.pointerInput(number, label, strike != null, beginErase != null) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                val at = inputTimeNs(down.uptimeMillis)
                latestStrike?.invoke(at, down.padStrikeVelocity())
                val finishErase = latestErase?.invoke(at)
                val up = waitForUpOrCancellation()
                if (up != null) {
                    up.consume()
                    finishErase?.invoke(inputTimeNs(up.uptimeMillis))
                }
            }
        }.semantics {
            this.onClick {
                val time = System.nanoTime()
                latestStrike?.invoke(time, 127)
                latestErase?.invoke(time)?.invoke(time)
                true
            }
        }
    } else Modifier.clickable(enabled = enabled, onClick = onClick)
    val padPrimary = if (colors.padPalette.isEmpty()) colors.fg
        else colors.padPalette[paletteIndex % colors.padPalette.size]
    AsciiPadFace(
        modifier = modifier,
        number = number.toString().padStart(2, '0'),
        label = label,
        marker = "",
        padPrimary = padPrimary,
        themeFg = colors.fg,
        bg = colors.bg,
        dim = colors.dim,
        isPrism = colors.padPalette.isNotEmpty(),
        compact = compact,
        empty = !filled,
        selected = highlighted || queued,
        lit = lit,
        input = input
    )
}

private fun inputTimeNs(uptimeMillis: Long): Long =
    System.nanoTime() - (SystemClock.uptimeMillis() - uptimeMillis).coerceAtLeast(0L) * 1_000_000L

@Composable
internal fun SeqText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE
) {
    Text(text, modifier = modifier, color = color, fontFamily = FontFamily.Monospace, fontSize = 11.sp,
        overflow = TextOverflow.Ellipsis, maxLines = maxLines)
}

private fun GeneratorUiState.seqSoundName(address: SeqAddress): String? =
    collectorBanks.getOrNull(address.bank)?.getOrNull(address.pad)?.kitPad
        ?.takeIf { it.pcm.isNotEmpty() }?.name
