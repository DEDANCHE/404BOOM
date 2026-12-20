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
    private fun gridBetween(count: Int, first: Int, end: Int): List<Int> {
        val length = end - first
        val n = min(count, length / 64)
        return if (n <= 0) emptyList() else (0..n).map { first + (it * length.toLong() / n).toInt() }
    }
    var marks by mutableStateOf(gridBetween(16, 0, frames))
    val regionLength get() = if (marks.isEmpty()) 0 else marks.last() - marks.first()
    fun grid(count: Int) = if (marks.isEmpty()) emptyList() else gridBetween(count, marks.first(), marks.last())
    var snap by mutableStateOf(false)

    // Only pointer edits snap. Single-frame nudges and equal grids stay exact.
    fun snapFrame(audio: DecodedAudio?, frame: Int, first: Int, last: Int): Int {
        val target = frame.coerceIn(first, last)
        if (!snap || audio == null || target == 0 || target == frames) return target
        val radius = audio.sampleRate / 400
        val lo = maxOf(1, first, target - radius)
        val hi = minOf(frames - 1, last, target + radius)
        var best = target
        var bestScore = Float.POSITIVE_INFINITY
        fun sample(index: Int) = audio.pcmFloat?.getOrNull(index) ?: (audio.pcmData[index] / 32768f)
        for (f in lo..hi) {
            var crossing = false
            var peak = 0f
            for (c in 0 until audio.channels) {
                val i = f * audio.channels + c
                val a = sample(i - audio.channels)
                val b = sample(i)
                if ((a < 0f && b >= 0f) || (a > 0f && b <= 0f)) crossing = true
                peak = maxOf(peak, abs(a), abs(b))
            }
            if (!crossing) continue
            val score = peak + abs(f - target) * .001f
            if (score < bestScore) {
                best = f
                bestScore = score
            }
        }
        return best
    }
    var analysing by mutableStateOf(false)
    var focusRevision by mutableIntStateOf(0)
    var fine by mutableStateOf(false)
    var rawCue by mutableStateOf(false)
    var cursor by mutableIntStateOf(-1)
    var locating by mutableStateOf(false)
    fun locate(frame: Int) {
        if (count < 1) return
        cursor = frame.coerceIn(marks.first(), marks.last() - 1)
        selected = marks.indexOfLast { it <= cursor }
    }
    fun canCut() = count in 1..15 && cursor >= marks[selected] + 64 && cursor <= marks[selected + 1] - 64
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
    var reversedPads by mutableStateOf<Set<Int>>(emptySet())
        private set
    data class Edit(val marks: List<Int>, val selected: Int, val reversedPads: Set<Int>)
    fun toggleReverse() {
        if (selected !in 0 until count) return
        val next = if (selected in reversedPads) reversedPads - selected else reversedPads + selected
        edit(marks, directions = next)
    }
    val undo = mutableStateListOf<Edit>()
    val redo = mutableStateListOf<Edit>()
    val count get() = (marks.size - 1).coerceAtLeast(0)
    fun travel(back: Boolean) {
        val from = if (back) undo else redo
        val to = if (back) redo else undo
        if (from.isEmpty()) return
        to.add(Edit(marks, selected, reversedPads))
        val previous = from.removeAt(from.lastIndex)
        cursor = -1
        marks = previous.marks
        reversedPads = previous.reversedPads
        selected = previous.selected.coerceIn(0, count - 1)
        focusRevision++
    }
    fun edit(values: List<Int>, before: List<Int> = marks, directions: Set<Int> = reversedPads) {
        if ((values == before && directions == reversedPads) ||
            values.size !in 2..17 || values.first() < 0 || values.last() > frames ||
            values.zipWithNext().any { (a, b) -> b - a < 64 }) return
        if (undo.size >= 48) undo.removeAt(0)
        undo.add(Edit(before, selected, reversedPads))
        redo.clear()
        if (before != values) cursor = -1
        reversedPads = directions
        marks = values
        selected = selected.coerceIn(0, count - 1)
    }
    fun replaceGrid(values: List<Int>) {
        // A new grid creates new slices. Undo restores the previous directions as well.
        if (values != marks) edit(values, directions = emptySet())
        selected = 0
        zoom = 1
    }
    fun split(frame: Int, audio: DecodedAudio? = null) {
        val at = marks.indexOfFirst { it > frame }
        if (count >= 16 || at <= 0 || frame - marks[at - 1] < 64 || marks[at] - frame < 64) return
        val cut = snapFrame(audio, frame, marks[at - 1] + 64, marks[at] - 64)
        // Both children inherit their parent's direction. Later slices keep their sound.
        val next = buildSet<Int> {
            for (i in reversedPads) add(if (i >= at) i + 1 else i)
            if (at - 1 in reversedPads) add(at)
        }
        edit(marks.toMutableList().apply { add(at, cut) }, directions = next)
        // Keep the side just auditioned with CUE selected after cutting.
        selected = if (!rawCue && at - 1 in next) at - 1 else at
    }
    fun mergeSelected() {
        if (count < 2) return
        val point = cursor
        val boundary = min(selected + 1, count - 1)
        val next = buildSet<Int> {
            for (i in reversedPads) {
                if (i < boundary - 1) add(i)
                if (i > boundary) add(i - 1)
            }
            if (selected in reversedPads) add(boundary - 1)
        }
        edit(marks.toMutableList().apply { removeAt(boundary) }, directions = next)
        if (point >= 0) locate(point)
    }
    fun move(index: Int, frame: Int, audio: DecodedAudio? = null): List<Int> {
        val low = if (index == 0) 0 else marks[index - 1] + 64
        val high = if (index == count) frames else marks[index + 1] - 64
        return marks.toMutableList().apply { set(index, snapFrame(audio, frame, low, high)) }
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
    var start by remember(s.zoom, s.focusRevision, s) {
        val middle = when {
            s.cursor >= 0 -> s.cursor
            s.count > 0 -> (s.marks[s.selected] + s.marks[s.selected + 1]) / 2
            else -> 0
        }
        mutableIntStateOf((middle - span / 2).coerceIn(0, max(0, s.frames - span)))
    }
    val active = s.selected
    Box(modifier.background(lerp(bg, fg, .055f), shape).border(1.dp, fg.copy(.32f), shape)
        .padding(6.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Slice waveform" }
            .pointerInput(s, enabled, start, span, s.count, s.locating) {
                if (!enabled) return@pointerInput
                fun frame(x: Float) = start + (x / size.width.coerceAtLeast(1) * span).roundToInt()
                if (s.locating) {
                    detectTapGestures { point -> s.locate(frame(point.x)) }
                    return@pointerInput
                }
                detectTapGestures(
                    onDoubleTap = if (s.count < 16) ({ point -> s.split(frame(point.x), audio) }) else null,
                    onTap = { tap ->
                        val i = s.marks.indexOfLast { it <= frame(tap.x) }
                        if (i in 0 until s.count) s.trigger?.invoke(i)
                    }
                )
            }
            .pointerInput(s, enabled, start, span, s.count, s.locating) {
                if (!enabled) return@pointerInput
                if (s.locating) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        s.locate(start + (change.position.x / size.width.coerceAtLeast(1) * span).roundToInt())
                    }
                    return@pointerInput
                }
                var index = -1
                var before = s.marks
                detectDragGestures(
                    onDragStart = { point ->
                        before = s.marks
                        fun distance(i: Int) = abs((before[i] - start).toFloat() / span * size.width - point.x)
                        index = before.indices.minByOrNull { distance(it) }?.takeIf { distance(it) < 24.dp.toPx() } ?: -1
                    },
                    onDragEnd = {
                        if (index >= 0 && before.size == s.marks.size) s.edit(s.marks, before)
                        index = -1
                    },
                    onDragCancel = {
                        if (index >= 0 && before.size == s.marks.size) s.marks = before
                        index = -1
                    }
                ) { change, _ ->
                    if (index in s.marks.indices && before.size == s.marks.size) {
                        change.consume()
                        val frame = start + (change.position.x / size.width.coerceAtLeast(1) * span).roundToInt()
                        s.marks = s.move(index, frame, audio)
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
            // The main waveform stays in source time so handles still match the original audio.
            for (i in s.reversedPads) {
                val a = x(s.marks[i]).coerceIn(0f, size.width)
                val b = x(s.marks[i + 1]).coerceIn(0f, size.width)
                val unit = min(5.dp.toPx(), (b - a) / 5f)
                if (unit < 1f) continue
                val y = size.height - 2 * unit
                val tip = Offset((a + b) / 2 - unit, y)
                val ink = if (i == active) accent else fg
                drawLine(ink, tip, tip + Offset(unit * 2.5f, 0f), 1.5.dp.toPx())
                drawLine(ink, tip, tip + Offset(unit, -unit), 1.5.dp.toPx())
                drawLine(ink, tip, tip + Offset(unit, unit), 1.5.dp.toPx())
            }
            s.marks.forEachIndexed { i, frame ->
                val pos = x(frame)
                if (pos in 0f..size.width) {
                    val color = if (i == active || i == active + 1) accent else fg.copy(.68f)
                    drawLine(color, Offset(pos, 0f), Offset(pos, size.height), 1.dp.toPx())
                    drawRect(color, Offset(pos - 3.dp.toPx(), 0f), Size(6.dp.toPx(), 8.dp.toPx()))
                }
            }
            if (s.locating && s.cursor in start until start + span) {
                val pos = x(s.cursor)
                drawLine(bg, Offset(pos, 0f), Offset(pos, size.height), 4.dp.toPx())
                drawLine(fg, Offset(pos, 0f), Offset(pos, size.height), 2.dp.toPx())
                drawCircle(fg, 4.dp.toPx(), Offset(pos, mid))
            }
        }
        if (audio == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SliceKey("＋  IMPORT AUDIO", accent, bg, lit = true, action = onImport)
            SliceKey("DEMO LOOP", fg, bg, action = onDemo)
        }
        else if (s.count < 1) Label("SAMPLE TOO SHORT", accent)
    }
    if (s.zoom > 1 && audio != null && s.count > 0) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label("${start * 1000L / audio.sampleRate} ms", fg)
            Label("DRAG TO PAN", accent, 10, true)
            Label("${(start + span) * 1000L / audio.sampleRate} ms", fg)
        }
        val viewport = rememberUpdatedState(start)
        val moveTo = rememberUpdatedState<(Int) -> Unit> { start = it.coerceIn(0, s.frames - span) }
        Canvas(Modifier.fillMaxWidth().height(if (isDesktopPlatform) 28.dp else 40.dp)
            .background(lerp(bg, fg, .06f), shape)
            .semantics { contentDescription = "Waveform overview, drag to pan" }
            .pointerInput(s, enabled, span) {
                if (enabled) detectTapGestures { point ->
                    moveTo.value((point.x / size.width.coerceAtLeast(1) * s.frames).roundToInt() - span / 2)
                }
            }
            .pointerInput(s, enabled, span) {
                if (!enabled) return@pointerInput
                var offset = 0
                fun frame(x: Float) = (x / size.width.coerceAtLeast(1) * s.frames).roundToInt()
                detectDragGestures(onDragStart = { point ->
                    val hit = frame(point.x) - viewport.value
                    offset = if (hit in 0..span) hit else span / 2
                }) { change, _ ->
                    change.consume()
                    moveTo.value(frame(change.position.x) - offset)
                }
            }) {
            val mid = size.height / 2
            val data = audio.peaks
            for (i in data.indices) {
                val x = size.width * (i + .5f) / data.size
                val h = max(1f, data[i] * mid)
                drawLine(fg.copy(.55f), Offset(x, mid - h), Offset(x, mid + h), size.width / data.size)
            }
            val left = size.width * start / s.frames
            val width = size.width * span / s.frames
            drawRect(accent.copy(.25f), Offset(left, 0f), Size(width, size.height))
            drawRect(accent, Offset(left, 0f), Size(width, size.height),
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }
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

private data class CueKey(
    val start: Int, val end: Int, val pitch: Int, val color: MasterColorMode, val raw: Boolean, val reverse: Boolean
)

/** Main-thread cache. Store only playable PCM, never the temporary float buffers. */
private class CueCache {
    private val entries = LinkedHashMap<CueKey, ShortArray>(16, .75f, true)
    private var samples = 0

    operator fun get(key: CueKey) = entries[key]

    fun put(key: CueKey, pcm: ShortArray) {
        val budget = 1024 * 1024 // 2 MiB of PCM16
        if (pcm.size > budget) return
        samples -= entries.remove(key)?.size ?: 0
        while (samples + pcm.size > budget) {
            val oldest = entries.entries.iterator()
            samples -= oldest.next().value.size
            oldest.remove()
        }
        entries[key] = pcm
        samples += pcm.size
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
    val cues = remember(s) { CueCache() }
    val ready = audio != null && s.count > 0 && !s.analysing && !state.isChoppingSample
    fun stop() {
        audition?.cancel()
        vm.stopImportedSampleAudition()
    }
    DisposableEffect(s) {
        onDispose {
            analysis?.cancel()
            s.analysing = false
            s.trigger = null
            s.showExport = false
            stop()
        }
    }
    fun listen(i: Int, repeatFour: Boolean = false, fromCursor: Boolean = false) {
        if (!ready || i !in 0 until s.count) return
        val raw = s.rawCue
        val reverse = !raw && i in s.reversedPads
        val cursorAtRequest = s.cursor
        val cuePoint = if (fromCursor && s.canCut()) {
            s.snapFrame(audio, s.cursor, s.marks[i] + 64, s.marks[i + 1] - 64)
        } else cursorAtRequest
        val left = s.marks[i]
        val right = s.marks[i + 1]
        val first = if (fromCursor && !reverse) cuePoint else left
        val end = if (fromCursor && reverse) cuePoint else right
        if (first < left || end > right || end - first < 64) return
        if (repeatFour || fromCursor) stop()
        if (!fromCursor && i != s.selected) s.cursor = -1
        s.selected = i
        if (!fromCursor) s.focusRevision++
        audition?.cancel()
        error = null
        val bounds = listOf(first, end)
        val pitch = s.pitch.toFloat()
        val color = s.color
        val group = s.group
        val key = CueKey(first, end, if (raw) 0 else s.pitch,
            if (raw) MasterColorMode.CLEAN else color, raw, reverse)
        val cached = cues[key]
        if (cached != null && !repeatFour) {
            vm.previewPlayer.playPcm(cached, channels = audio.channels, muteGroup = group)
            return
        }
        audition = scope.launch {
            try {
                val pcm = cached ?: withContext(Dispatchers.Default) {
                    val ctx = coroutineContext
                    if (raw) {
                        val end = min(key.end, key.start + audio.sampleRate * 8)
                        audio.pcmData.copyOfRange(key.start * audio.channels, end * audio.channels)
                    } else vm.sampleChopLock.withLock {
                        val pad = SampleSlicer.sliceIntoPads(audio, "CUE", markers = bounds, pitchSemitones = pitch,
                            colorMode = color, chokeGroup = group,
                            reversedPads = if (reverse) setOf(0) else emptySet(),
                            checkCancelled = ctx::ensureActive).single()
                        pad.stereoPcm ?: pad.pcm
                    }
                }
                if (cached == null) cues.put(key, pcm)
                // Repeat complete interleaved frames without scheduling separate UI callbacks.
                val playback = if (!repeatFour) pcm else withContext(Dispatchers.Default) {
                    val loop = ShortArray(pcm.size * 4)
                    repeat(4) { pass ->
                        ensureActive()
                        pcm.copyInto(loop, pass * pcm.size)
                    }
                    loop
                }
                val sameCue = !fromCursor || s.cursor == cursorAtRequest
                if (s.selected == i && sameCue && s.marks.getOrNull(i) == left && s.marks.getOrNull(i + 1) == right &&
                    (raw || (i in s.reversedPads) == reverse) &&
                    s.rawCue == raw && (raw || (s.pitch == key.pitch && s.color == key.color)) &&
                    s.group == group && !s.showExport) {
                    vm.previewPlayer.playPcm(playback, channels = audio.channels, muteGroup = group)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "PREVIEW FAILED" }
        }
    }
    fun render(export: SlicerExport?) {
        if (!ready || state.isExporting) return
        stop()
        vm.commitChoppedSampleToCollectorImpl(ChopMode.SINGLE_PAD, s.sensitivity / 100f,
            s.pitch.toFloat(), s.color, s.group, s.sync, s.marks.toList(), export, s.reversedPads.toSet())
    }
    SideEffect { s.trigger = if (s.showExport) null else ({ index -> listen(index) }) }
    if (s.showExport) {
        LaunchedEffect(s) { stop() }
        PlatformPopupWindow("404BOOM — SLICER EXPORT", { s.showExport = false }, 430, 490) {
            var usb by remember { mutableStateOf(false) }
            var stereo by remember { mutableStateOf(state.exportStereo && audio?.channels == 2) }

            Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Label("EXPORT   /   ${s.count} SLICES", accent, 15, true)
                if (s.reversedPads.isNotEmpty()) {
                    Text("REV  " + s.reversedPads.sorted().joinToString("  ") { (it + 1).toString().padStart(2, '0') },
                        color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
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
        s.analysing = true
        error = null
        val sensitivity = s.sensitivity / 100f
        analysis = scope.launch {
            try {
                val detected = withContext(Dispatchers.Default) {
                    val ctx = coroutineContext
                    SampleSlicer.detectBoundaries(audio, sensitivity = sensitivity, checkCancelled = ctx::ensureActive)
                }
                // Very short samples can yield an equal-grid fallback narrower than a playable pad.
                val starts = mutableListOf<Int>()
                for ((frame, _) in detected) {
                    if (frame in 0..(s.frames - 64) && (starts.isEmpty() || frame - starts.last() >= 64)) {
                        starts.add(frame)
                    }
                }
                if (starts.isNotEmpty()) {
                    s.replaceGrid(starts + detected.last().second.coerceIn(starts.last() + 64, s.frames))
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "ANALYSIS FAILED" }
            finally { s.analysing = false }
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
                    Label(if (s.analysing) "ANALYSING…" else "${s.count} / 16   ×${s.zoom}", accent, bold = true)
                }
                SliceWave(s, audio, fg, bg, accent, ready, onImport, vm::loadSlicerDemo, Modifier.fillMaxWidth()
                    .height((height * .28f).coerceIn(100.dp, 260.dp)))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey(if (s.rawCue) "RAW" else "PLAY", accent, bg, ready, s.rawCue, Modifier.weight(1f)) { listen(s.selected) }
                    SliceKey("STOP", fg, bg, audio != null, modifier = Modifier.weight(1f)) { stop() }
                    SliceKey("−", fg, bg, ready && s.zoom > 1, modifier = Modifier.weight(.7f)) { s.zoom /= 2 }
                    SliceKey("+", fg, bg, ready && s.zoom < 16, modifier = Modifier.weight(.7f)) { s.zoom *= 2 }
                    SliceKey("UNDO", fg, bg, ready && s.undo.isNotEmpty(), modifier = Modifier.weight(1f)) {
                        stop()
                        s.travel(back = true)
                    }
                    SliceKey("REDO", fg, bg, ready && s.redo.isNotEmpty(), modifier = Modifier.weight(1f)) {
                        stop()
                        s.travel(back = false)
                    }
                }
                if (s.count > 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey("LOOP ×4", fg, bg, ready, modifier = Modifier.weight(1.1f)) {
                        listen(s.selected, repeatFour = true)
                    }
                    if (!s.locating) {
                        SliceKey("REV", accent, bg, ready, s.selected in s.reversedPads, Modifier.weight(.85f)) {
                            stop()
                            s.toggleReverse()
                            s.rawCue = false
                            listen(s.selected)
                        }
                    }
                    SliceKey("CURSOR", accent, bg, ready, s.locating, Modifier.weight(1f)) {
                        s.locating = !s.locating
                        if (s.locating) {
                            val left = s.marks[s.selected]
                            s.locate(left + (s.marks[s.selected + 1] - left) / 2)
                        } else s.cursor = -1
                        s.focusRevision++
                    }
                    if (s.locating) {
                        val backwards = !s.rawCue && s.selected in s.reversedPads
                        val available = if (backwards) s.cursor - s.marks[s.selected]
                            else s.marks[s.selected + 1] - s.cursor
                        SliceKey(if (backwards) "◀ CUE" else "CUE ▶", fg, bg,
                            ready && s.cursor >= 0 && available >= 64, modifier = Modifier.weight(.9f)) {
                            listen(s.selected, fromCursor = true)
                        }
                        if (s.count == 16) {
                            SliceKey("MERGE", fg, bg, ready, modifier = Modifier.weight(1f)) {
                                stop()
                                s.mergeSelected()
                            }
                        } else {
                            SliceKey("CUT", accent, bg, ready && s.canCut(), modifier = Modifier.weight(.85f)) {
                                stop()
                                s.split(s.cursor, audio)
                            }
                        }
                    }
                }
                if (s.locating && s.count > 0) {
                    val readout = if (s.cursor < 0) "TAP WAVEFORM" else "${s.cursor} fr  •  ${s.cursor * 1000L / (audio?.sampleRate ?: 48000)} ms"
                    Label(if (s.count == 16) "$readout   /   MERGE TO FREE A PAD" else readout, accent, 10)
                }
                val gridHeight = (height * .52f).coerceIn(252.dp, 600.dp)
                SlicerPadGrid(Modifier.fillMaxWidth().heightIn(max = gridHeight)) { i, cell ->
                    val filled = i < s.count
                    val selected = filled && s.selected == i
                    val reversed = i in s.reversedPads
                    val tint = when {
                        selected -> accent
                        filled -> fg
                        else -> fg.copy(.34f)
                    }
                    val frames = if (filled) s.marks[i + 1] - s.marks[i] else 0
                    val speed = if (s.rawCue) 1.0 else 2.0.pow(s.pitch / 12.0)
                    val rate = audio?.sampleRate ?: 48000
                    val limited = frames > rate * 8 * min(1.0, speed)
                    val ms = min(8000.0, min(frames, rate * 8) * 1000.0 / (rate * speed)).roundToInt()
                    val face = lerp(bg, if (selected) accent else fg, if (selected) .22f else .08f)
                    Column(cell
                        .background(Brush.verticalGradient(listOf(face, lerp(face, bg, .66f))), shape)
                        .border(if (selected) 2.dp else 1.dp, tint.copy(if (selected) 1f else .34f), shape)
                        .semantics {
                            this.selected = selected
                            if (reversed) stateDescription = "Reverse playback"
                        }
                        .clickable(enabled = ready && filled, role = Role.Button) { listen(i) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        val number = (i + 1).toString().padStart(2, '0')
                        Label(if (reversed) "◀ $number" else number, tint, if (wide) 17 else 14, true)
                        if (filled && audio != null) {
                            val data = audio.peaks
                            val from = (s.marks[i].toLong() * data.size / s.frames).toInt()
                            val to = ((s.marks[i + 1].toLong() * data.size + s.frames - 1) / s.frames).toInt()
                            Canvas(Modifier.fillMaxWidth(.7f).height(10.dp)) {
                                val mid = size.height / 2
                                for (j in from until to) {
                                    val fraction = (j - from + .5f) / (to - from)
                                    val x = size.width * (if (reversed && !s.rawCue) 1f - fraction else fraction)
                                    val h = max(.5f, mid * data[j])
                                    drawLine(tint.copy(.8f), Offset(x, mid - h), Offset(x, mid + h),
                                        max(1f, size.width / (to - from) * .75f))
                                }
                            }
                        }
                        Label(if (!filled) "—" else if (limited) "$ms ms *" else "$ms ms", tint, 10)
                    }
                }
                Label(if (s.locating) "TAP OR DRAG TO POSITION  •  CUE THEN CUT"
                    else if (s.count == 0) "IMPORT A SAMPLE OR TRY THE DEMO LOOP"
                    else if (s.count == 16) "DRAG MARKERS TO TRIM  •  MERGE TO FREE A PAD"
                    else "DRAG MARKERS TO TRIM  •  DOUBLE TAP TO SPLIT", fg, 10)
            }
        }

        @Composable fun Inspector(mod: Modifier) {
            Column(mod.background(lerp(bg, fg, .04f), shape).border(1.dp, fg.copy(.2f), shape).padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("01   CHOP    /    GRID", accent, 12, true)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (n in listOf(1, 4, 8, 16)) {
                        SliceKey("$n", fg, bg, ready && s.regionLength >= 64 * n, s.count == n && s.marks == s.grid(n), Modifier.weight(1f)) {
                            stop()
                            s.replaceGrid(s.grid(n))
                        }
                    }
                }
                if (s.reversedPads.isNotEmpty()) Label("NEW GRID RESETS REV  •  UNDO TO RESTORE", fg, 10)
                if (s.count > 0 && (s.marks.first() != 0 || s.marks.last() != s.frames)) {
                    SliceKey("RESTORE FULL RANGE", fg, bg, ready, modifier = Modifier.fillMaxWidth()) {
                        s.edit(s.marks.toMutableList().apply {
                            this[0] = 0
                            this[lastIndex] = s.frames
                        })
                        s.zoom = 1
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
                    for (raw in listOf(true, false)) {
                        SliceKey(if (raw) "CUE RAW" else "CUE FX", fg, bg, ready, s.rawCue == raw,
                            Modifier.weight(1f)) {
                            stop()
                            s.rawCue = raw
                            listen(s.selected)
                        }
                    }
                }
                if (s.rawCue) Label("RAW PREVIEW ONLY  /  FX ON EXPORT", fg, 10)
                if (s.locating) {
                    SliceKey("REVERSE PAD ${s.selected + 1}", accent, bg, ready, s.selected in s.reversedPads,
                        Modifier.fillMaxWidth()) {
                        stop()
                        s.toggleReverse()
                        s.rawCue = false
                        listen(s.selected)
                    }
                }
                SliceKey(if (s.snap) "ZERO CROSSING   /   ON" else "ZERO CROSSING   /   OFF",
                    fg, bg, ready, s.snap, Modifier.fillMaxWidth()) { s.snap = !s.snap }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val i = s.selected
                    val length = if (s.count > 0) s.marks[i + 1] - s.marks[i] else 0
                    SliceKey("SPLIT", fg, bg, ready && s.count < 16 && length >= 128, modifier = Modifier.weight(1f)) {
                        s.split(s.marks[i] + length / 2, audio)
                    }
                    SliceKey("MERGE", fg, bg, ready && s.count > 1, modifier = Modifier.weight(1f)) {
                        stop()
                        s.mergeSelected()
                    }
                }
                if (s.count > 0) SliceKey(if (s.fine) "NUDGE   /   1 FRAME" else "NUDGE   /   1 ms",
                    fg, bg, ready, s.fine, Modifier.fillMaxWidth()) { s.fine = !s.fine }
                if (s.count > 0) for (edge in 0..1) {
                    val i = s.selected + edge
                    val frame = s.marks[i]
                    val delta = if (s.fine) 1 else 48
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
