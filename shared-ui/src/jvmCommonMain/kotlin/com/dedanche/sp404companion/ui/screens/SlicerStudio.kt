package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.ui.viewmodel.*
import com.dedanche.sp404companion.core.usb.UsbSamplerDevice

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import kotlin.math.*

internal class SlicerSession(val frames: Int) {
    fun grid(count: Int): List<Int> {
        val n = min(count, frames / 64)
        return if (n <= 0) emptyList() else (0..n).map { (it * frames.toLong() / n).toInt() }
    }
    var marks by mutableStateOf(grid(16))
    var selected by mutableIntStateOf(0)
    var zoom by mutableIntStateOf(1)
    var pitch by mutableIntStateOf(0)
    var group by mutableIntStateOf(1)
    var color by mutableStateOf(MasterColorMode.CLEAN)
    var sensitivity by mutableIntStateOf(50)
    var sync by mutableStateOf(false)
    var trigger: ((Int) -> Unit)? = null
    var exportBank by mutableStateOf('A')
    var showExport by mutableStateOf(false)
    val undo = mutableStateListOf<List<Int>>()
    val redo = mutableStateListOf<List<Int>>()
    val count get() = marks.size - 1
    fun restore(values: List<Int>) {
        marks = values
        selected = selected.coerceIn(0, count - 1)
    }
    fun edit(values: List<Int>, before: List<Int> = marks) {
        if (values == before) return
        if (undo.size >= 48) undo.removeAt(0)
        undo.add(before)
        redo.clear()
        restore(values)
    }
    fun split(frame: Int) {
        val at = marks.indexOfFirst { it > frame }
        if (count >= 16 || at <= 0 || frame - marks[at - 1] < 64 || marks[at] - frame < 64) return
        edit(marks.toMutableList().apply { add(at, frame) })
        selected = at
    }
    fun move(index: Int, frame: Int): List<Int> {
        val low = if (index == 0) 0 else marks[index - 1] + 64
        val high = if (index == count) frames else marks[index + 1] - 64
        return marks.toMutableList().apply { set(index, frame.coerceIn(low, high)) }
    }
}

@Composable
private fun Label(value: String, ink: Color, size: Int = 11, bold: Boolean = false) {
    Text(value, color = ink, fontFamily = FontFamily.Monospace, maxLines = 1,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontSize = size.sp)
}

@Composable
private fun SliceKey(text: String, ink: Color, base: Color, enabled: Boolean = true,
                     lit: Boolean = false, modifier: Modifier = Modifier, action: () -> Unit) {
    val shape = RoundedCornerShape(5.dp)
    Box(modifier.heightIn(min = if (isDesktopPlatform) 34.dp else 44.dp)
        .background(if (lit && enabled) ink else lerp(base, ink, .08f), shape)
        .border(1.dp, ink.copy(alpha = if (enabled) .48f else .14f), shape)
        .clickable(enabled = enabled, role = Role.Button, onClick = action)
        .padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
        Label(text, if (!enabled) ink.copy(alpha = .42f) else if (lit) base else ink, bold = true)
    }
}

@Composable
private fun SliceWave(s: SlicerSession, audio: DecodedAudio?, fg: Color, bg: Color, accent: Color,
                      enabled: Boolean, onImport: () -> Unit, onDemo: () -> Unit, modifier: Modifier) {
    val peaks by produceState(audio?.peaks ?: FloatArray(0), audio?.pcmData) {
        if (audio != null) value = withContext(Dispatchers.Default) {
            generateWaveformPeaks(audio.pcmData, audio.channels, 16384)
        }
    }
    val shape = RoundedCornerShape(7.dp)
    val span = max(1, s.frames / s.zoom)
    val start = remember(s.selected, s.zoom, s) {
        val middle = if (s.count > 0) (s.marks[s.selected] + s.marks[s.selected + 1]) / 2 else 0
        (middle - span / 2).coerceIn(0, max(0, s.frames - span))
    }
    val active = s.selected
    Box(modifier.background(lerp(bg, fg, .055f), shape).border(1.dp, fg.copy(.32f), shape)
        .padding(6.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Slice waveform" }
            .pointerInput(s, enabled, start, span) {
                if (!enabled) return@pointerInput
                fun frame(x: Float) = start + (x / size.width * span).roundToInt()
                detectTapGestures(
                    onDoubleTap = { s.split(frame(it.x)) },
                    onTap = { tap ->
                        val i = s.marks.indexOfLast { it <= frame(tap.x) }
                        if (i in 0 until s.count) s.trigger?.invoke(i)
                    }
                )
            }
            .pointerInput(s, enabled, start, span) {
                if (!enabled) return@pointerInput
                var index = -1
                var before = s.marks
                detectDragGestures(
                    onDragStart = { point ->
                        before = s.marks
                        fun distance(i: Int) = abs((before[i] - start).toFloat() / span * size.width - point.x)
                        index = before.indices.minByOrNull { distance(it) }?.takeIf { distance(it) < 24.dp.toPx() } ?: -1
                    },
                    onDragEnd = { if (index >= 0) s.edit(s.marks, before) },
                    onDragCancel = { if (index >= 0) s.marks = before }
                ) { change, _ ->
                    if (index >= 0) {
                        change.consume()
                        s.marks = s.move(index, start + (change.position.x / size.width * span).roundToInt())
                    }
                }
            }) {
            val mid = size.height / 2
            fun x(frame: Int) = (frame - start).toFloat() / span * size.width
            for (i in 0..16) {
                val pos = size.width * i / 16
                drawLine(fg.copy(if (i % 4 == 0) .22f else .09f), Offset(pos, 0f), Offset(pos, size.height))
            }
            drawLine(fg.copy(.3f), Offset(0f, mid), Offset(size.width, mid))
            if (s.count < 1) return@Canvas
            val left = x(s.marks[active]).coerceIn(0f, size.width)
            val right = x(s.marks[active + 1]).coerceIn(0f, size.width)
            drawRect(accent.copy(.19f), Offset(left, 0f), Size(right - left, size.height))
            val data = peaks
            val width = size.width.toInt().coerceAtLeast(1)
            if (data.isNotEmpty()) for (px in 0 until width) {
                fun bin(i: Int) = ((start + span.toDouble() * i / width) * data.size / s.frames).toInt()
                val a = bin(px).coerceIn(0, data.lastIndex)
                val b = bin(px + 1).coerceIn(a + 1, data.size)
                var amp = 0f
                for (j in a until b) amp = max(amp, data[j])
                val h = mid * amp.coerceIn(0f, 1f)
                val color = if (px.toFloat() in left..right) accent else fg.copy(.72f)
                drawLine(color, Offset(px.toFloat(), mid - h), Offset(px.toFloat(), mid + h), 1.2f)
            }
            s.marks.forEachIndexed { i, frame ->
                val pos = x(frame)
                if (pos in 0f..size.width) {
                    val color = if (i == active || i == active + 1) accent else fg.copy(.68f)
                    drawLine(color, Offset(pos, 0f), Offset(pos, size.height), 1.dp.toPx())
                    drawRect(color, Offset(pos - 3.dp.toPx(), 0f), Size(6.dp.toPx(), 8.dp.toPx()))
                }
            }
        }
        if (audio == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SliceKey("＋  IMPORT AUDIO", accent, bg, lit = true, action = onImport)
            SliceKey("DEMO LOOP", fg, bg, action = onDemo)
        }
        else if (s.count < 1) Label("SAMPLE TOO SHORT", accent)
    }
}

@Composable
fun SlicerPadGrid(modifier: Modifier, content: @Composable (Int, Modifier) -> Unit) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val gap = 5.dp
        val edge = with(androidx.compose.ui.platform.LocalDensity.current) {
            ((minOf(constraints.maxWidth, constraints.maxHeight) - gap.roundToPx() * 3) / 4)
                .coerceAtLeast(0).toDp()
        }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            repeat(4) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(4) { col -> content(row * 4 + col, Modifier.size(edge)) }
                }
            }
        }
    }
}

@Composable
internal fun SlicerStudio(
    state: GeneratorUiState, s: SlicerSession, vm: RandomPadGeneratorViewModel,
    fg: Color, bg: Color, accent: Color, onImport: () -> Unit,
    onUsb: (UsbSamplerDevice, Char) -> Unit, modifier: Modifier
) {
    val audio = state.importedSampleAudio
    val scope = rememberCoroutineScope()
    var audition by remember(s) { mutableStateOf<Job?>(null) }
    var analysis by remember(s) { mutableStateOf<Job?>(null) }
    var error by remember(s) { mutableStateOf<String?>(null) }
    var working by remember(s) { mutableStateOf(false) }
    val ready = audio != null && s.count > 0 && !working && !state.isChoppingSample
    fun stop() {
        audition?.cancel()
        vm.stopImportedSampleAudition()
    }
    DisposableEffect(s) {
        onDispose {
            analysis?.cancel()
            s.trigger = null
            s.showExport = false
            stop()
        }
    }
    fun listen(i: Int) {
        if (!ready || i !in 0 until s.count) return
        s.selected = i
        audition?.cancel()
        error = null
        val bounds = listOf(s.marks[i], s.marks[i + 1])
        val pitch = s.pitch.toFloat()
        val color = s.color
        val group = s.group
        audition = scope.launch {
            try {
                val pad = withContext(Dispatchers.Default) {
                    val ctx = coroutineContext
                    vm.sampleChopLock.withLock {
                        SampleSlicer.sliceIntoPads(audio, "CUE", markers = bounds, pitchSemitones = pitch,
                            colorMode = color, chokeGroup = group, checkCancelled = ctx::ensureActive).single()
                    }
                }
                vm.previewPlayer.playPcm(pad.stereoPcm ?: pad.pcm, channels = audio.channels, muteGroup = group)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "PREVIEW FAILED" }
        }
    }
    fun render(export: SlicerExport?) {
        if (!ready || state.isExporting) return
        stop()
        vm.commitChoppedSampleToCollectorImpl(ChopMode.SINGLE_PAD, s.sensitivity / 100f,
            s.pitch.toFloat(), s.color, s.group, s.sync, s.marks.toList(), export)
    }
    SideEffect { s.trigger = if (s.showExport) null else ::listen }
    if (s.showExport) {
        PlatformPopupWindow("404BOOM — SLICER EXPORT", { s.showExport = false }, 430, 490) {
            var usb by remember { mutableStateOf(false) }
            var stereo by remember { mutableStateOf(state.exportStereo && audio?.channels == 2) }

            Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Label("EXPORT   /   ${s.count} SLICES", accent, 15, true)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    SliceKey("ZIP / WAV", fg, bg, lit = !usb, modifier = Modifier.weight(1f)) { usb = false }
                    if (!isDesktopPlatform) {
                        SliceKey("USB SP-404MKII", fg, bg, lit = usb, modifier = Modifier.weight(1.5f)) { usb = true }
                    }
                }
                Label(if (usb) "PROJECT ${state.targetProject}   /   BANK ${s.exportBank}" else "BANK ${s.exportBank}", fg)
                for (row in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(5) { col ->
                        val bank = 'A' + row * 5 + col
                        SliceKey(bank.toString(), accent, bg, lit = bank == s.exportBank, modifier = Modifier.weight(1f)) {
                            s.exportBank = bank
                        }
                    }
                }
                if (!usb) {
                    Label("WAV PCM   /   16 BIT   /   48 kHz", fg, 12, true)
                } else {
                    Text("Direct USB • native 48 kHz. Saves a recovery bank in PADS before transfer. Use empty pads on the SP-404MKII.",
                        color = fg, fontSize = 12.sp)
                }
                SliceKey(if (stereo) "STEREO" else "MONO", fg, bg, audio?.channels == 2,
                    modifier = Modifier.fillMaxWidth()) { stereo = !stereo }
                val bank = s.exportBank
                SliceKey(if (usb) "CONFIRM USB  /  P${state.targetProject}  BANK $bank" else "SAVE ZIP",
                    accent, bg, ready && !state.isExporting, true,
                    Modifier.fillMaxWidth()) {
                    s.showExport = false
                    val permission: ((UsbSamplerDevice) -> Unit)? = if (usb) ({ device -> onUsb(device, bank) }) else null
                    render(SlicerExport(bank, stereo, permission))
                }
                SliceKey("CANCEL", fg, bg, modifier = Modifier.fillMaxWidth()) { s.showExport = false }
            }
        }
    }

    fun detect() {
        if (!ready) return
        stop()
        working = true
        error = null
        val sensitivity = s.sensitivity / 100f
        analysis = scope.launch {
            try {
                val detected = withContext(Dispatchers.Default) {
                    val ctx = coroutineContext
                    SampleSlicer.detectBoundaries(audio, sensitivity = sensitivity, checkCancelled = ctx::ensureActive)
                }
                val starts = detected.map { it.first }.filter { it <= s.frames - 64 }
                if (starts.isNotEmpty()) {
                    s.edit(starts + detected.last().second.coerceIn(starts.last() + 64, s.frames))
                    s.selected = 0
                    s.zoom = 1
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "ANALYSIS FAILED" }
            finally { working = false }
        }
    }

    BoxWithConstraints(modifier.padding(top = 5.dp)) {
        val wide = maxWidth >= 740.dp
        val height = maxHeight
        val shape = RoundedCornerShape(6.dp)
        val outer = if (wide) Modifier.fillMaxSize() else Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        @Composable fun Deck(mod: Modifier) {
            Column(mod, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Label(if (audio == null) "NO SAMPLE" else
                        "${audio.durationMs} ms  /  ${audio.channels}CH  /  ${audio.sampleRate / 1000} kHz", fg)
                    Label(if (working) "ANALYSING…" else "${max(0, s.count)} / 16   ×${s.zoom}", accent, bold = true)
                }
                SliceWave(s, audio, fg, bg, accent, ready, onImport, vm::loadSlicerDemo, Modifier.fillMaxWidth()
                    .height((height * .28f).coerceIn(100.dp, 260.dp)))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey("PLAY", accent, bg, ready, modifier = Modifier.weight(1f)) { listen(s.selected) }
                    SliceKey("STOP", fg, bg, audio != null, modifier = Modifier.weight(1f)) { stop() }
                    SliceKey("−", fg, bg, ready && s.zoom > 1, modifier = Modifier.weight(.7f)) { s.zoom /= 2 }
                    SliceKey("+", fg, bg, ready && s.zoom < 16, modifier = Modifier.weight(.7f)) { s.zoom *= 2 }
                    SliceKey("UNDO", fg, bg, ready && s.undo.isNotEmpty(), modifier = Modifier.weight(1f)) {
                        s.redo.add(s.marks)
                        s.restore(s.undo.removeAt(s.undo.lastIndex))
                    }
                    SliceKey("REDO", fg, bg, ready && s.redo.isNotEmpty(), modifier = Modifier.weight(1f)) {
                        s.undo.add(s.marks)
                        s.restore(s.redo.removeAt(s.redo.lastIndex))
                    }
                }
                val gridHeight = (height * .59f).coerceIn(252.dp, 600.dp)
                SlicerPadGrid(Modifier.fillMaxWidth().heightIn(max = gridHeight)) { i, cell ->
                    val filled = i < s.count
                    val selected = filled && s.selected == i
                    val tint = when {
                        selected -> accent
                        filled -> fg
                        else -> fg.copy(.34f)
                    }
                    val ms = if (filled) (s.marks[i + 1] - s.marks[i]) / 48 else 0
                    val face = lerp(bg, if (selected) accent else fg, if (selected) .22f else .08f)
                    Column(cell
                        .background(Brush.verticalGradient(listOf(face, lerp(face, bg, .66f))), shape)
                        .border(if (selected) 2.dp else 1.dp, tint.copy(if (selected) 1f else .34f), shape)
                        .semantics { this.selected = selected }
                        .clickable(enabled = ready && filled, role = Role.Button) { listen(i) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Label((i + 1).toString().padStart(2, '0'), tint, if (wide) 17 else 14, true)
                        if (filled && audio != null) {
                            val data = audio.peaks
                            val from = (s.marks[i].toLong() * data.size / s.frames).toInt()
                            val to = (s.marks[i + 1].toLong() * data.size / s.frames).toInt()
                            Canvas(Modifier.fillMaxWidth(.7f).height(10.dp)) {
                                val mid = size.height / 2
                                for (j in from until to) {
                                    val x = size.width * (j - from) / (to - from)
                                    val h = max(.5f, mid * data[j])
                                    drawLine(tint.copy(.8f), Offset(x, mid - h), Offset(x, mid + h),
                                        max(1f, size.width / (to - from) * .75f))
                                }
                            }
                        }
                        Label(if (filled) "$ms ms" else "—", tint, 10)
                    }
                }
                Label(if (s.count == 16) "DRAG MARKERS TO TRIM  •  MERGE TO FREE A PAD"
                    else "DRAG MARKERS TO TRIM  •  DOUBLE TAP TO SPLIT", fg, 10)
            }
        }

        @Composable fun Inspector(mod: Modifier) {
            Column(mod.background(lerp(bg, fg, .04f), shape).border(1.dp, fg.copy(.2f), shape).padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("01   CHOP    /    GRID", accent, 12, true)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (n in listOf(1, 4, 8, 16)) {
                        SliceKey("$n", fg, bg, ready && s.frames >= 64 * n, s.count == n && s.marks == s.grid(n), Modifier.weight(1f)) {
                            s.edit(s.grid(n))
                            s.selected = 0
                            s.zoom = 1
                        }
                    }
                }
                @Composable fun Step(title: String, value: String, minus: Boolean, plus: Boolean, change: (Int) -> Unit) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.weight(1f)) { Label(title, fg) }
                        SliceKey("−", fg, bg, ready && minus, modifier = Modifier.width(42.dp)) { change(-1) }
                        Label(value, accent, bold = true)
                        SliceKey("+", fg, bg, ready && plus, modifier = Modifier.width(42.dp)) { change(1) }
                    }
                }
                Step("SENS", "${s.sensitivity}%", s.sensitivity > 0, s.sensitivity < 100) { s.sensitivity += it * 5 }
                SliceKey("DETECT TRANSIENTS", accent, bg, ready, modifier = Modifier.fillMaxWidth()) { detect() }
                Label("02   EDIT    /    PAD ${s.selected + 1}", accent, 12, true)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val i = s.selected
                    val length = if (s.count > 0) s.marks[i + 1] - s.marks[i] else 0
                    SliceKey("SPLIT", fg, bg, ready && s.count < 16 && length >= 128, modifier = Modifier.weight(1f)) {
                        s.split(s.marks[i] + length / 2)
                    }
                    SliceKey("MERGE", fg, bg, ready && s.count > 1, modifier = Modifier.weight(1f)) {
                        val cut = min(i + 1, s.count - 1)
                        s.edit(s.marks.toMutableList().apply { removeAt(cut) })
                    }
                }
                if (s.count > 0) for (edge in 0..1) {
                    val i = s.selected + edge
                    val frame = s.marks[i]
                    val delta = max(1, 48 / s.zoom)
                    Step(if (edge == 0) "IN" else "OUT", "$frame fr",
                        s.move(i, frame - delta) != s.marks, s.move(i, frame + delta) != s.marks) {
                        s.edit(s.move(i, frame + it * delta))
                    }
                }
                Step("PITCH", "${s.pitch} st", s.pitch > -12, s.pitch < 12) { s.pitch += it }
                Step("CHOKE", if (s.group == 0) "OFF" else s.group.toString(), s.group > 0, s.group < 10) { s.group += it }
                SliceKey(s.color.label, fg, bg, ready, modifier = Modifier.fillMaxWidth()) {
                    val colors = MasterColorMode.entries
                    s.color = colors[(s.color.ordinal + 1) % colors.size]
                }
                state.importedEstimatedBpm?.let { bpm ->
                    SliceKey("USE ${bpm.roundToInt()} BPM", fg, bg, ready, s.sync, Modifier.fillMaxWidth()) { s.sync = !s.sync }
                }
                Label("03   SEND    /    FREE BANK", accent, 12, true)
                if (s.marks.zipWithNext().any { (a, b) -> b - a > 384000 * min(1.0, 2.0.pow(s.pitch / 12.0)) }) {
                    Text("Long slices will be capped at 8 s per pad.", color = accent, fontSize = 12.sp)
                }
                (error ?: state.sampleChopError)?.let { Text(it, color = accent, fontSize = 12.sp) }
                SliceKey(if (state.isChoppingSample) "RENDERING…" else "SEND TO PADS",
                    accent, bg, ready && !state.isExporting, true, Modifier.fillMaxWidth()) {
                    render(null)
                }
                SliceKey("UNLOAD SAMPLE", fg, bg, ready || (audio != null && s.count < 1), modifier = Modifier.fillMaxWidth()) {
                    vm.dismissSampleChopModal()
                }
            }
        }
        if (wide) {
            Row(outer, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Deck(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                Inspector(Modifier.width(274.dp).verticalScroll(rememberScrollState()))
            }
        } else {
            Column(outer, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Deck(Modifier.fillMaxWidth())
                Inspector(Modifier.fillMaxWidth())
            }
        }
    }
}
