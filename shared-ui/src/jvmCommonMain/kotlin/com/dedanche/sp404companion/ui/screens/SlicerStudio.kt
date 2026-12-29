package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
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

    fun capped(i: Int, rate: Int = DrumSynth.SAMPLE_RATE) = i in 0 until count && marks[i + 1] - marks[i] > rate * 8

    // Snap pointer edits and detected cuts while keeping equal grids exact.
    fun snapFrame(audio: DecodedAudio?, frame: Int, first: Int, last: Int): Int {
        val target = frame.coerceIn(first, last)
        if (audio == null || target == 0 || target == frames) return target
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
    var draggingMarker by mutableStateOf(false)
    var focusRevision by mutableIntStateOf(0)
    var playhead by mutableIntStateOf(-1)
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
    val maxZoom = Integer.highestOneBit((frames / 16).coerceAtLeast(1))
    var zoomAnchor by mutableStateOf<Pair<Int, Float>?>(null)
    fun magnify(inward: Boolean, anchor: Pair<Int, Float>? = null) {
        val next = (if (inward) zoom * 2 else zoom / 2).coerceIn(1, maxZoom)
        if (next != zoom) {
            zoomAnchor = anchor
            zoom = next
        }
    }
    val mixes = List(16) { SliceMix() }
    var order by mutableStateOf(List(16) { it })
    var full by mutableStateOf(false)
    var swapping by mutableStateOf(false)
    var bpm by mutableIntStateOf(120)
    var triplet by mutableStateOf(false)
    var spectral by mutableStateOf(true)
    fun swap(a: Int, b: Int) {
        if (a == b || a !in 0 until count || b !in 0 until count) return
        checkpoint()
        order = order.toMutableList().apply { set(a, order[b]); set(b, order[a]) }
    }
    fun beatGrid(unit: Int, rate: Int) {
        if (marks.isEmpty()) return
        val step = rate * 240.0 / bpm / unit * (if (triplet) 2.0 / 3 else 1.0)
        val start = marks.first()
        val cuts = (0..16).map { start + (it * step).roundToInt() }.takeWhile { it <= frames }.toMutableList()
        if (cuts.size < 17 && frames - cuts.last() >= 64) cuts.add(frames)
        replaceGrid(cuts)
    }
    var sensitivity by mutableIntStateOf(50)
    var trigger: ((Int) -> Unit)? = null
    var cue: ((Int) -> Unit)? = null
    var stopPreview: (() -> Unit)? = null
    var playToggle: (() -> Unit)? = null
    var exportBank by mutableStateOf('A')
    var showExport by mutableStateOf(false)
    var reversedPads by mutableStateOf<Set<Int>>(emptySet())
        private set
    data class Edit(val marks: List<Int>, val selected: Int, val reversedPads: Set<Int>,
                    val order: List<Int>)
    fun snapshot() = Edit(marks, selected, reversedPads, order)
    fun checkpoint(before: List<Int> = marks) {
        if (undo.size >= 48) undo.removeAt(0)
        undo.add(snapshot().copy(marks = before))
        redo.clear()
    }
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
        if (to.size >= 48) to.removeAt(0)
        to.add(snapshot())
        val previous = from.removeAt(from.lastIndex)
        cursor = -1
        marks = previous.marks
        order = previous.order
        reversedPads = previous.reversedPads
        selected = previous.selected.coerceIn(0, (count - 1).coerceAtLeast(0))
        zoomAnchor = null
        focusRevision++
    }
    fun edit(
        values: List<Int>,
        before: List<Int> = marks,
        directions: Set<Int> = reversedPads,
        nextOrder: List<Int> = order
    ): Boolean {
        if ((values == before && directions == reversedPads && nextOrder == order) ||
            values.size !in 2..17 || values.first() < 0 || values.last() > frames ||
            values.zipWithNext().any { (a, b) -> b - a < 64 }) return false
        checkpoint(before)
        if (before != values) cursor = -1
        reversedPads = directions
        order = nextOrder
        marks = values
        selected = selected.coerceIn(0, (count - 1).coerceAtLeast(0))
        return true
    }
    fun replaceGrid(values: List<Int>) {
        // A new grid creates new slices. Undo restores the previous directions as well.
        val hasEdits = values != marks || reversedPads.isNotEmpty() || order.indices.any { order[it] != it }
        if (hasEdits && values.size in 2..17 && values.first() >= 0 && values.last() <= frames &&
            values.zipWithNext().all { (a, b) -> b - a >= 64 }) {
            checkpoint()
            marks = values
            cursor = -1
            reversedPads = emptySet()
            order = List(16) { it }
        }
        selected = 0
        zoomAnchor = null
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
        val nextOrder = order.take(15).flatMap { when {
            it == at - 1 -> listOf(it, at)
            it >= at -> listOf(it + 1)
            else -> listOf(it)
        } }
        if (!edit(marks.toMutableList().apply { add(at, cut) }, directions = next, nextOrder = nextOrder)) return
        // Keep the side just auditioned with CUE selected after cutting.
        selected = if (at - 1 in next) at - 1 else at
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
        val removed = if (selected == boundary) boundary - 1 else boundary
        val nextOrder = order.filter { it != removed }.map { if (it > removed) it - 1 else it } + 15
        if (!edit(marks.toMutableList().apply { removeAt(boundary) }, directions = next, nextOrder = nextOrder)) return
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
    Text(value, color = ink, fontFamily = if (isDesktopPlatform && bold) FontFamily.SansSerif else FontFamily.Monospace,
        maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontSize = (if (isDesktopPlatform) size + 2 else size).sp)
}

@Composable
private fun SliceKey(text: String, ink: Color, base: Color, enabled: Boolean = true,
                     lit: Boolean = false, modifier: Modifier = Modifier, action: () -> Unit) {
    val shape = RoundedCornerShape(5.dp)
    val tr = LocalTrManagerSurface.current
    val fill = when {
        lit && enabled -> ink
        tr != null -> tr.control
        else -> lerp(base, ink, .08f)
    }
    val face = Brush.verticalGradient(listOf(
        if (tr != null && !lit) tr.controlHover else fill,
        if (tr != null && !lit) tr.panelLow else fill))
    Box(modifier.heightIn(min = if (isDesktopPlatform) 38.dp else 44.dp)
        .clip(shape).background(face)
        .border(1.dp, if (tr != null && !lit) tr.border else ink.copy(alpha = if (enabled) .48f else .14f), shape)
        .clickable(enabled = enabled, role = Role.Button, onClick = action)
        .padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
        Label(text, if (!enabled) ink.copy(alpha = .42f) else if (lit) base else ink, bold = true)
    }
}

@Composable
private fun SliceWave(s: SlicerSession, audio: DecodedAudio?, fg: Color, bg: Color, accent: Color,
                      enabled: Boolean, onImport: () -> Unit, onDemo: () -> Unit, modifier: Modifier) {
    val peaks by produceState(audio?.peaks ?: FloatArray(0), audio?.pcmData) {
        value = audio?.peaks ?: FloatArray(0)
        if (audio != null) value = withContext(Dispatchers.Default) {
            generateWaveformPeaks(audio.pcmData, audio.channels, 262144)
        }
    }
    val shape = RoundedCornerShape(7.dp)
    val bands by produceState<List<Color>>(emptyList(), s) {
        value = emptyList()
        if (audio != null) value = withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            audio.bandColors(ctx::ensureActive)
        }
    }
    fun waveInk(frame: Int, focused: Boolean): Color {
        if (!s.spectral || bands.isEmpty()) return if (focused) accent else fg.copy(.8f)
        val ink = bands[(frame.toLong() * bands.size / s.frames).toInt().coerceIn(0, bands.lastIndex)]
        return if (focused) lerp(ink, Color.White, .25f) else ink
    }
    val span = max(1, s.frames / s.zoom)
    var start by remember(s.zoom, s.focusRevision, s) {
        val middle = when {
            s.cursor >= 0 -> s.cursor
            s.count > 0 -> (s.marks[s.selected] + s.marks[s.selected + 1]) / 2
            else -> 0
        }
        val anchor = s.zoomAnchor
        val origin = if (anchor == null) middle - span / 2 else anchor.first - (span * anchor.second).roundToInt()
        mutableIntStateOf(origin.coerceIn(0, max(0, s.frames - span)))
    }
    var canvasWidthPx by remember { mutableIntStateOf(1) }
    var draggingMark by remember(s) { mutableIntStateOf(-1) }
    val active = s.selected
    val currentStart = rememberUpdatedState(start)
    val currentSpan = rememberUpdatedState(span)
    val zoomedChannelBins = remember(audio, start, span, canvasWidthPx) {
        if (audio == null || s.frames <= 0 || audio.pcmData.isEmpty() || span > 131072 || canvasWidthPx <= 0) null
        else {
            val channels = audio.channels.coerceAtLeast(1)
            val safeFrames = minOf(s.frames, audio.pcmData.size / channels)
            if (safeFrames <= 0) null
            else {
                val points = minOf(canvasWidthPx, span.coerceAtLeast(1))
                val precision = audio.pcmFloat?.takeIf { it.size == audio.pcmData.size }
                Array(channels) { ch ->
                    val lows = FloatArray(points)
                    val highs = FloatArray(points)
                    val framesA = IntArray(points)
                    val spansB = IntArray(points)
                    for (i in 0 until points) {
                        val a = (start + (i.toLong() * span / points).toInt()).coerceIn(0, safeFrames - 1)
                        val b = (start + ((i + 1L) * span / points).toInt()).coerceIn(a + 1, safeFrames)
                        var low = 1f
                        var high = -1f
                        for (frame in a until b) {
                            val index = frame * channels + ch
                            val sample = (precision?.get(index) ?: (audio.pcmData[index] / 32768f)).coerceIn(-1f, 1f)
                            low = min(low, sample)
                            high = max(high, sample)
                        }
                        lows[i] = low
                        highs[i] = high
                        framesA[i] = a
                        spansB[i] = b - a
                    }
                    Triple(lows, highs, framesA to spansB)
                }
            }
        }
    }
    Box(modifier.background(lerp(bg, fg, .055f), shape).border(1.dp, fg.copy(.32f), shape)
        .padding(6.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().onSizeChanged { canvasWidthPx = it.width.coerceAtLeast(1) }.semantics { contentDescription = "Slice waveform, zoom ${s.zoom}" }
            .pointerInput(s, enabled) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    var pinch = 1f
                    fun zoomAt(x: Float, inward: Boolean) {
                        val fraction = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val frame = currentStart.value + (currentSpan.value * fraction).roundToInt()
                        s.magnify(inward, frame to fraction)
                    }
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val point = event.changes.firstOrNull() ?: continue
                        if (event.type == PointerEventType.Scroll && point.scrollDelta.y != 0f) {
                            zoomAt(point.position.x, point.scrollDelta.y < 0f)
                            point.consume()
                        } else if (event.changes.count { it.pressed } >= 2) {
                            pinch *= event.calculateZoom()
                            val center = event.calculateCentroid()
                            if (center != Offset.Unspecified && (pinch > 1.35f || pinch < .74f)) {
                                zoomAt(center.x, pinch > 1f)
                                pinch = 1f
                            }
                            event.changes.forEach { it.consume() }
                        } else pinch = 1f
                    }
                }
            }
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
                        if (i in 0 until s.count) s.cue?.invoke(i)
                    }
                )
            }
            .pointerInput(s, enabled, s.locating) {
                if (!enabled) return@pointerInput
                if (s.locating) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        s.locate(currentStart.value + (change.position.x / size.width.coerceAtLeast(1) * currentSpan.value).roundToInt())
                    }
                    return@pointerInput
                }
                var index = -1
                var before = s.marks
                try {
                    detectDragGestures(
                        onDragStart = { point ->
                            before = s.marks
                            val st = currentStart.value
                            val sp = currentSpan.value.coerceAtLeast(1)
                            fun distance(i: Int) = abs((before[i] - st).toFloat() / sp * size.width - point.x)
                            index = before.indices.minByOrNull { distance(it) }?.takeIf { distance(it) < 24.dp.toPx() } ?: -1
                            draggingMark = index
                            s.draggingMarker = index >= 0
                        },
                        onDragEnd = {
                            if (index >= 0 && before.size == s.marks.size && s.marks != before) s.edit(s.marks, before)
                            index = -1
                            draggingMark = -1
                            s.draggingMarker = false
                        },
                        onDragCancel = {
                            if (index >= 0 && before.size == s.marks.size) s.marks = before
                            index = -1
                            draggingMark = -1
                            s.draggingMarker = false
                        }
                    ) { change, _ ->
                        if (index in s.marks.indices && before.size == s.marks.size) {
                            change.consume()
                            val frame = currentStart.value + (change.position.x / size.width.coerceAtLeast(1) * currentSpan.value).roundToInt()
                            s.marks = s.move(index, frame, audio)
                        }
                    }
                } finally {
                    if (index >= 0 && before.size == s.marks.size && s.marks != before) {
                        s.edit(s.marks, before)
                    }
                    draggingMark = -1
                    s.draggingMarker = false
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
            if (audio != null && zoomedChannelBins != null) {
                // At high magnification use memoized signed sample bins instead of recomputing every frame.
                val channels = zoomedChannelBins.size
                val lane = size.height / channels
                for (ch in 0 until channels) {
                    val (lows, highs, frameMeta) = zoomedChannelBins[ch]
                    val (framesA, spansB) = frameMeta
                    val center = (ch + .5f) * lane
                    drawLine(fg.copy(.28f), Offset(0f, center), Offset(size.width, center))
                    var previous: Offset? = null
                    val points = lows.size
                    for (i in 0 until points) {
                        val a = framesA[i]
                        val px = x(a)
                        val ink = waveInk(a, px in left..right)
                        val top = Offset(px, center - highs[i] * lane * .47f)
                        val bottom = Offset(px, center - lows[i] * lane * .47f)
                        if (spansB[i] > 1) drawLine(ink, top, bottom, 1.3f)
                        val point = (top + bottom) * .5f
                        previous?.let { drawLine(ink, it, point, 1.35f) }
                        if (width / span >= 5) drawCircle(ink, 1.8f, point)
                        previous = point
                    }
                }
            } else if (data.isNotEmpty()) for (px in 0 until width) {
                fun bin(i: Int) = ((start + span.toDouble() * i / width) * data.size / s.frames).toInt()
                val a = bin(px).coerceIn(0, data.lastIndex)
                val b = bin(px + 1).coerceIn(a + 1, data.size)
                var amp = 0f
                for (j in a until b) amp = max(amp, data[j])
                val h = mid * amp.coerceIn(0f, 1f)
                val color = waveInk(start + (span.toLong() * px / width).toInt(), px.toFloat() in left..right)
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
                    val isDragging = i == draggingMark
                    val color = if (isDragging || i == active || i == active + 1) accent else fg.copy(.68f)
                    val lineW = if (isDragging) 2.dp.toPx() else 1.dp.toPx()
                    val handleW = if (isDragging) 10.dp.toPx() else 8.dp.toPx()
                    val handleH = if (isDragging) 12.dp.toPx() else 10.dp.toPx()
                    drawLine(color, Offset(pos, 0f), Offset(pos, size.height), lineW)
                    drawRect(color, Offset(pos - handleW / 2f, 0f), Size(handleW, handleH))
                }
            }
            if (s.locating && s.cursor in start until start + span) {
                val pos = x(s.cursor)
                drawLine(bg, Offset(pos, 0f), Offset(pos, size.height), 4.dp.toPx())
                drawLine(fg, Offset(pos, 0f), Offset(pos, size.height), 2.dp.toPx())
                drawCircle(fg, 4.dp.toPx(), Offset(pos, mid))
            }
        }
        // Keep the moving indicator on a separate canvas so peaks are not recomputed each frame.
        Canvas(Modifier.fillMaxSize()) {
            val frame = s.playhead
            if (frame in start until start + span) {
                val x = size.width * (frame - start) / span
                drawLine(bg, Offset(x, 0f), Offset(x, size.height), 4.dp.toPx())
                drawLine(fg, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                drawCircle(fg, 4.dp.toPx(), Offset(x, 4.dp.toPx()))
            }
        }
        if (audio != null && s.count > 0 && canvasWidthPx > 0) {
            Box(Modifier.fillMaxSize()) {
                for (i in 0 until s.count) {
                    val a = ((s.marks[i] - start).toFloat() / span * canvasWidthPx)
                    val b = ((s.marks[i + 1] - start).toFloat() / span * canvasWidthPx)
                    val leftPx = a.coerceIn(0f, canvasWidthPx.toFloat())
                    val rightPx = b.coerceIn(0f, canvasWidthPx.toFloat())
                    if (rightPx - leftPx > 24f) {
                        val slotNum = s.order.indexOf(i) + 1
                        if (slotNum > 0) {
                            Text(
                                slotNum.toString().padStart(2, '0'),
                                color = if (i == active) bg else fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .offset { IntOffset((leftPx + 3f).roundToInt(), 2) }
                                    .background(if (i == active) accent else bg.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
                                    .padding(horizontal = 2.dp)
                            )
                        }
                    }
                }
            }
        }
        if (s.analysing) {
            Box(
                Modifier.fillMaxSize().background(bg.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Label("ANALYSING TRANSIENTS…", accent, 13, true)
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
            Text("FIT ×1", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(enabled = enabled) {
                    s.zoomAnchor = null
                    s.zoom = 1
                }.padding(horizontal = 12.dp, vertical = 2.dp))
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
            val width = max(2.dp.toPx(), size.width * span / s.frames)
            drawRect(accent.copy(.25f), Offset(left, 0f), Size(width, size.height))
            drawRect(accent, Offset(left, 0f), Size(width, size.height),
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }
    }
}

@Composable
fun SlicerPadGrid(modifier: Modifier, content: @Composable (Int, Modifier) -> Unit) {
    SquarePadGrid(modifier, 4, if (isDesktopPlatform) 6 else 5) { index, cell, _ -> content(index, cell) }
}

private data class CueKey(
    val start: Int, val end: Int, val reverse: Boolean
)

private data class CachedCue(val pcm: ShortArray, val channels: Int)

/** Main-thread cache. Store only playable PCM, never the temporary float buffers. */
private class CueCache {
    private val entries = LinkedHashMap<CueKey, CachedCue>(16, .75f, true)
    private var samples = 0

    operator fun get(key: CueKey) = entries[key]

    fun put(key: CueKey, cue: CachedCue) {
        val budget = 1024 * 1024 // 2 MiB of PCM16
        if (cue.pcm.size > budget) return
        samples -= entries.remove(key)?.pcm?.size ?: 0
        while (samples + cue.pcm.size > budget) {
            val oldest = entries.entries.iterator()
            samples -= oldest.next().value.pcm.size
            oldest.remove()
        }
        entries[key] = cue
        samples += cue.pcm.size
    }
}

@Composable
internal fun SlicerStudio(
    state: GeneratorUiState, s: SlicerSession, vm: RandomPadGeneratorViewModel,
    fg: Color, bg: Color, accent: Color, palette: List<Color>, onImport: () -> Unit,
    onUsb: (UsbSamplerDevice, Char) -> Unit, modifier: Modifier
) {
    val audio = state.importedSampleAudio
    val scope = rememberCoroutineScope()
    var audition by remember(s) { mutableStateOf<Job?>(null) }
    var meter by remember(s) { mutableStateOf(0f to 0f) }
    var clipped by remember(s) { mutableStateOf(false) }
    val activeSlot = s.order.indexOf(s.selected) + 1
    val focused = s.full
    var analysis by remember(s) { mutableStateOf<Job?>(null) }
    var indicator by remember(s) { mutableStateOf<Job?>(null) }
    var error by remember(s) { mutableStateOf<String?>(null) }
    val cues = remember(s) { CueCache() }
    val ready = audio != null && s.count > 0 && !s.analysing && !state.isChoppingSample
    fun stop() {
        indicator?.cancel()
        s.playhead = -1
        audition?.cancel()
        audition = null
        meter = 0f to 0f
        vm.stopImportedSampleAudition()
    }
    DisposableEffect(s) {
        onDispose {
            analysis?.cancel()
            s.analysing = false
            s.trigger = null
            s.cue = null
            s.stopPreview = null
            s.playToggle = null
            s.showExport = false
            stop()
        }
    }
    fun listen(i: Int, repeatFour: Boolean = false, fromCursor: Boolean = false) {
        if (!ready || i !in 0 until s.count) return
        val reverse = i in s.reversedPads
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
        if (!fromCursor) {
            s.zoomAnchor = null
            s.focusRevision++
        }
        audition?.cancel()
        error = null
        val bounds = listOf(first, end)
        val key = CueKey(first, end, reverse)
        fun play(pcm: ShortArray, channels: Int) {
            if (pcm.isEmpty()) {
                stop()
                error = "EMPTY PREVIEW"
                return
            }
            vm.previewPlayer.playPcm(pcm, channels = channels, muteGroup = 1)
            indicator?.cancel()
            val passes = if (repeatFour) 4 else 1
            val frames = pcm.size / channels / passes
            val period = (frames * 1_000_000_000L / audio.sampleRate).coerceAtLeast(1L)
            val covered = min(end - first, frames).coerceAtLeast(1)
            indicator = scope.launch {
                val origin = withFrameNanos { it }
                var elapsed = 0L
                var last = 0
                var previousCycle = 0L
                fun measure(from: Int, endExclusive: Int) {
                    var l = 0f
                    var r = 0f
                    for (n in from until endExclusive) {
                        val j = n * channels
                        l = max(l, abs(pcm[j].toInt()) / 32768f)
                        r = max(r, abs(pcm[j + channels - 1].toInt()) / 32768f)
                    }
                    meter = max(l, meter.first * .85f) to max(r, meter.second * .85f)
                    if (max(l, r) >= .99996f) clipped = true
                }
                while (elapsed < period * passes) {
                    val pos = ((elapsed % period) * frames / period).toInt()
                    if (elapsed / period != previousCycle) {
                        measure(last, frames)
                        previousCycle = elapsed / period
                        last = 0
                    }
                    measure(last, pos + 1)
                    last = pos + 1
                    val advance = ((elapsed % period) * covered / period).toInt()
                    s.playhead = if (reverse) end - 1 - advance else first + advance
                    elapsed = withFrameNanos { it - origin }
                }
                measure(last, frames)
                s.playhead = -1
                delay(120)
                meter = 0f to 0f
            }
        }
        val cached = cues[key]
        if (cached != null && !repeatFour) {
            play(cached.pcm, cached.channels)
            return
        }
        audition = scope.launch {
            try {
                val cue = cached ?: withContext(Dispatchers.Default) {
                    val ctx = coroutineContext
                    vm.sampleChopLock.withLock {
                        val pad = SampleSlicer.sliceIntoPads(audio, "CUE", markers = bounds,
                            reversedPads = if (reverse) setOf(0) else emptySet(), mixes = listOf(s.mixes[i]),
                            checkCancelled = ctx::ensureActive).single()
                        val stereo = pad.stereoPcm
                        CachedCue(stereo ?: pad.pcm, if (stereo != null) 2 else 1)
                    }
                }
                if (cached == null) cues.put(key, cue)
                // Repeat complete interleaved frames without scheduling separate UI callbacks.
                val playback = if (!repeatFour) cue.pcm else withContext(Dispatchers.Default) {
                    val loop = ShortArray(cue.pcm.size * 4)
                    repeat(4) { pass ->
                        ensureActive()
                        cue.pcm.copyInto(loop, pass * cue.pcm.size)
                    }
                    loop
                }
                val sameCue = !fromCursor || s.cursor == cursorAtRequest
                if (s.selected == i && sameCue && s.marks.getOrNull(i) == left && s.marks.getOrNull(i + 1) == right &&
                    (i in s.reversedPads) == reverse && !s.showExport) {
                    play(playback, cue.channels)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                error = e.message ?: "PREVIEW FAILED"
            }
        }
    }
    fun render(export: SlicerExport?, groove: Boolean = false) {
        if (!ready || state.isExporting) return
        stop()
        vm.commitChoppedSampleToCollectorImpl(ChopMode.SINGLE_PAD, s.sensitivity / 100f,
            0f, MasterColorMode.CLEAN, 1, false, s.marks.toList(), export, s.reversedPads.toSet(),
            s.mixes, s.order.take(s.count), s.bpm, groove)
    }
    SideEffect {
        s.stopPreview = { stop() }
        s.playToggle = if (s.showExport || !ready) null else ({
            if (s.playhead >= 0 || audition?.isActive == true) stop() else listen(s.selected)
        })
        s.cue = if (s.showExport || !ready) null else ({ index -> listen(index) })
        s.trigger = if (s.showExport || !ready) null else ({ slot ->
            if (slot in 0 until s.count) listen(s.order[slot])
        })
    }
    if (s.showExport) {
        LaunchedEffect(s) { stop() }
        PlatformPopupWindow("404BOOM — SLICER EXPORT", { stop(); s.showExport = false }, 430, 490) {
            var usb by remember { mutableStateOf(false) }
            var stereo by remember { mutableStateOf(state.exportStereo && audio?.channels == 2) }
            var cueSlot by remember { mutableIntStateOf((activeSlot - 1).coerceIn(0, (s.count - 1).coerceAtLeast(0))) }
            val safeCueSlot = cueSlot.coerceIn(0, (s.count - 1).coerceAtLeast(0))
            val popupScope = rememberCoroutineScope()
            var cueJob by remember { mutableStateOf<Job?>(null) }
            var cueError by remember { mutableStateOf<String?>(null) }
            fun endCue() {
                cueJob?.cancel()
                cueError = null
                vm.stopImportedSampleAudition()
            }
            DisposableEffect(Unit) {
                onDispose { endCue() }
            }
            val popupShape = RoundedCornerShape(8.dp)
            Column(Modifier.fillMaxSize().clip(popupShape).background(bg)
                .border(1.5.dp, accent.copy(.7f), popupShape)
                .verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Label("EXPORT   /   ${s.count} SLICES   /   ${s.bpm} BPM", accent, 15, true)
                if (state.importedSampleName.isNotBlank()) {
                    Label(state.importedSampleName.take(28), fg.copy(.75f), 11)
                }
                val cappedRate = audio?.sampleRate ?: DrumSynth.SAMPLE_RATE
                val capped = s.order.take(s.count).mapIndexedNotNull { slot, source ->
                    if (s.capped(source, cappedRate)) slot + 1 else null
                }
                if (capped.isNotEmpty()) Text("8 s limit on pads " + capped.joinToString(), color = accent, fontSize = 12.sp)
                if (s.reversedPads.isNotEmpty()) {
                    val revSlots = s.reversedPads.map { s.order.indexOf(it) }.filter { it >= 0 }.sorted()
                    if (revSlots.isNotEmpty()) {
                        Text("REV  " + revSlots.joinToString("  ") { (it + 1).toString().padStart(2, '0') },
                            color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    SliceKey("ZIP / WAV", fg, bg, lit = !usb, modifier = Modifier.weight(1f)) { usb = false }
                    if (!isDesktopPlatform) {
                        SliceKey("USB SP-404MKII", fg, bg, lit = usb, modifier = Modifier.weight(1.5f)) { usb = true }
                    }
                }
                val usbBpm = GrooveTempo.clamp(s.bpm)
                Label(if (usb) "PROJECT ${state.targetProject}   /   BANK ${s.exportBank}  •  $usbBpm BPM" else "BANK ${s.exportBank}", fg)
                if (usb && usbBpm != s.bpm) Label("USB TEMPO LIMITED TO $usbBpm BPM", accent, 12, true)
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
                SliceKey(if (audio?.channels != 2) "MONO (MONO SOURCE)" else if (stereo) "STEREO" else "MONO", fg, bg, audio?.channels == 2,
                    modifier = Modifier.fillMaxWidth()) { endCue(); stereo = !stereo }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey("−", fg, bg, safeCueSlot > 0, modifier = Modifier.weight(.6f)) { endCue(); cueSlot = safeCueSlot - 1 }
                    SliceKey("CUE  ${safeCueSlot + 1}", accent, bg, ready, modifier = Modifier.weight(1.6f)) {
                        endCue()
                        val currentAudio = audio ?: return@SliceKey
                        val plan = SampleSlicer.Plan(currentAudio, "CUE", s.marks, s.mixes,
                            s.reversedPads, s.order.take(s.count), MasterColorMode.CLEAN, 1, 0f)
                        val slot = safeCueSlot
                        val two = stereo
                        cueJob = popupScope.launch {
                            try {
                                val pad = withContext(Dispatchers.Default) {
                                    val ctx = coroutineContext
                                    vm.sampleChopLock.withLock { plan.render(slot, ctx::ensureActive) }
                                }
                                val pair = pad.stereoPcm.takeIf { two }
                                vm.previewPlayer.playPcm(pair ?: pad.pcm, channels = if (pair != null) 2 else 1, muteGroup = 30)
                            } catch (e: CancellationException) { throw e }
                            catch (e: Exception) { cueError = e.message ?: "EXPORT CUE FAILED" }
                        }
                    }
                    SliceKey("+", fg, bg, safeCueSlot < s.count - 1, modifier = Modifier.weight(.6f)) { endCue(); cueSlot = safeCueSlot + 1 }
                    SliceKey("STOP", fg, bg, modifier = Modifier.weight(1f)) { endCue() }
                }
                cueError?.let { Text(it, color = accent, fontSize = 11.sp) }
                val bank = s.exportBank
                SliceKey(if (usb) "USB $usbBpm BPM  /  P${state.targetProject}  BANK $bank" else "SAVE ZIP",
                    accent, bg, ready && !state.isExporting, true,
                    Modifier.fillMaxWidth()) {
                    endCue()
                    s.showExport = false
                    val permission: ((UsbSamplerDevice) -> Unit)? = if (usb) ({ device -> onUsb(device, bank) }) else null
                    render(SlicerExport(bank, stereo, permission))
                }
                SliceKey("CANCEL", fg, bg, modifier = Modifier.fillMaxWidth()) { endCue(); s.showExport = false }
            }
        }
    }

    fun detect(focus: String = "ALL") {
        if (!ready) return
        stop()
        s.analysing = true
        error = null
        val sensitivity = s.sensitivity / 100f
        analysis = scope.launch {
            try {
                val detected = withContext(Dispatchers.Default) {
                    val ctx = coroutineContext
                    SampleSlicer.detectBoundaries(audio, sensitivity = sensitivity, checkCancelled = ctx::ensureActive, focus = focus)
                }
                // Very short samples can yield an equal-grid fallback narrower than a playable pad.
                val starts = mutableListOf<Int>()
                for ((frame, _) in detected) {
                    if (frame in 0..(s.frames - 64) && (starts.isEmpty() || frame - starts.last() >= 64)) {
                        starts.add(frame)
                    }
                }
                if (starts.isNotEmpty()) {
                    val grid = (starts + detected.last().second.coerceIn(starts.last() + 64, s.frames)).toMutableList()
                    for (j in 1 until grid.lastIndex) {
                        grid[j] = s.snapFrame(audio, grid[j], grid[j - 1] + 64, grid[j + 1] - 64)
                    }
                    s.replaceGrid(grid)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "ANALYSIS FAILED" }
            finally { s.analysing = false }
        }
    }

    BoxWithConstraints(modifier.padding(top = 5.dp)) {
        val desktop = isDesktopPlatform && maxWidth >= 740.dp
        val wide = maxWidth >= 740.dp
        val tr = LocalTrManagerSurface.current
        val height = maxHeight
        val fitDeck = wide && (desktop || height >= 520.dp)
        val deckWidth = maxWidth - (maxWidth * .28f).coerceIn(320.dp, 460.dp) - 10.dp
        val waveHeight = if (desktop) (height * .19f).coerceIn(84.dp, 220.dp)
            else if (wide) (height * .20f).coerceIn(72.dp, 160.dp)
            else (height * .26f).coerceIn(100.dp, 240.dp)
        val gridHeight = if (desktop) (height - waveHeight - 100.dp - (if (s.zoom > 1) 54.dp else 0.dp))
            .coerceAtLeast(260.dp) else (height * .52f).coerceIn(252.dp, 600.dp)
        val largePads = desktop && minOf(deckWidth, gridHeight) >= 400.dp
        val shape = RoundedCornerShape(6.dp)
        val outer = if (wide) Modifier.fillMaxSize() else Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        var dismissedChopError by remember(state.sampleChopError) { mutableStateOf(false) }
        val activeError = error ?: state.sampleChopError?.takeIf { !dismissedChopError }
        var mobileTab by remember(s) { mutableIntStateOf(0) }
        val isPlaying = s.playhead >= 0 || audition?.isActive == true
        val cappedRate = audio?.sampleRate ?: DrumSynth.SAMPLE_RATE

        @Composable fun ErrorBanner() {
            activeError?.let { msg ->
                Row(
                    Modifier.fillMaxWidth()
                        .background(accent.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                        .border(1.dp, accent, RoundedCornerShape(4.dp))
                        .clickable {
                            error = null
                            dismissedChopError = true
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f)) { Label(msg, accent, 10, true) }
                    Label("[X]", accent, 10, true)
                }
            }
        }

        @Composable fun SliceReadout() {
            if (s.count > 0 && audio != null) {
                val selStartMs = s.marks[s.selected] * 1000L / audio.sampleRate
                val selEndMs = s.marks[s.selected + 1] * 1000L / audio.sampleRate
                Label("PAD ${activeSlot.toString().padStart(2, '0')} • IN ${selStartMs}ms • OUT ${selEndMs}ms • ${selEndMs - selStartMs}ms", fg.copy(.82f), 10)
            }
        }

        @Composable fun VuMeterRow() {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("L/R", fg)
                Canvas(Modifier.weight(1f).height(20.dp)) {
                    val (l, r) = meter
                    for (row in 0..1) {
                        val level = if (row == 0) l else r
                        val fraction = ((60f + 20f * log10(max(.001f, level))) / 60f).coerceIn(0f, 1f)
                        val origin = Offset(0f, row * size.height * .55f)
                        drawRect(fg.copy(.12f), origin, Size(size.width, size.height * .4f))
                        drawRect(if (level > .95f) Color.Red else Color(0xff90da54), origin,
                            Size(size.width * fraction, size.height * .4f))
                    }
                    for (tick in listOf(0.60f, 0.80f, 0.90f, 0.98f)) {
                        val tx = size.width * tick
                        drawLine(fg.copy(.35f), Offset(tx, 0f), Offset(tx, size.height), 1f)
                    }
                }
                SliceKey("CLIP", if (clipped) Color.Red else fg, bg, lit = clipped) { clipped = false }
            }
        }

        @Composable fun PadGridContent(gridMod: Modifier) {
            var swapSource by remember(s) { mutableIntStateOf(-1) }
            var swapTarget by remember(s) { mutableIntStateOf(-1) }
            LaunchedEffect(s.swapping) {
                if (!s.swapping) {
                    swapSource = -1
                    swapTarget = -1
                }
            }
            SlicerPadGrid(gridMod) { slot, cell ->
                val i = s.order[slot]
                val filled = i < s.count
                val selected = filled && i == s.selected
                val isPlayingPad = filled && s.playhead >= 0 && s.playhead in s.marks[i] until s.marks[i + 1]
                val isSwapSource = s.swapping && swapSource == slot
                val isSwapTarget = s.swapping && swapSource >= 0 && swapTarget == slot && swapTarget != swapSource && slot < s.count
                val reversed = i in s.reversedPads
                val stripe = if (palette.isEmpty()) accent else palette[i % palette.size]
                val tint = when {
                    isSwapTarget || isPlayingPad -> accent
                    selected -> if (desktop) fg else accent
                    filled -> fg
                    else -> fg.copy(.34f)
                }
                val frames = if (filled) s.marks[i + 1] - s.marks[i] else 0
                val rate = audio?.sampleRate ?: 48000
                val limited = frames > rate * 8
                val ms = (min(frames, rate * 8) * 1000.0 / rate).roundToInt()
                val face = if (tr != null) {
                    when {
                        isSwapTarget -> lerp(tr.panel, accent, .28f)
                        isPlayingPad -> lerp(tr.panel, accent, .22f)
                        selected -> lerp(tr.panel, stripe, .14f)
                        else -> tr.panel
                    }
                } else lerp(bg, if (selected || isSwapTarget || isPlayingPad) accent else fg,
                    when {
                        isSwapTarget -> .32f
                        isPlayingPad -> .28f
                        selected -> .22f
                        else -> .08f
                    })
                Column(cell.clip(shape)
                    .background(Brush.verticalGradient(listOf(face, lerp(face, bg, .35f))))
                    .drawBehind {
                        if (tr != null) drawRect(if (filled) stripe else tr.border, size = Size(size.width, 4.dp.toPx()))
                    }
                    .border(if (isSwapTarget || isPlayingPad || selected || isSwapSource) 2.dp else 1.dp,
                        if (isSwapTarget || isPlayingPad) accent else if (isSwapSource) fg else if (selected) tint else tr?.border ?: tint.copy(.34f), shape)
                    .semantics {
                        this.selected = selected
                        if (reversed) stateDescription = "Reverse playback"
                    }
                    .semantics {
                        role = Role.Button
                        if (filled && ready && !s.swapping) onClick {
                            s.trigger?.invoke(slot)
                            true
                        }
                    }
                    .pointerInput(s, slot, ready, filled, s.swapping) {
                        if (!ready || !filled) return@pointerInput
                        if (s.swapping) {
                            var target = slot
                            detectDragGestures(
                                onDragStart = {
                                    target = slot
                                    swapSource = slot
                                    swapTarget = slot
                                },
                                onDragEnd = {
                                    s.swap(slot, target)
                                    swapSource = -1
                                    swapTarget = -1
                                },
                                onDragCancel = {
                                    swapSource = -1
                                    swapTarget = -1
                                }
                            ) { change, _ ->
                                change.consume()
                                val gapPx = (if (isDesktopPlatform) 6.dp else 5.dp).toPx()
                                val strideX = size.width + gapPx
                                val strideY = size.height + gapPx
                                val col = slot % 4 + floor((change.position.x + gapPx * 0.5f) / strideX).toInt()
                                val row = slot / 4 + floor((change.position.y + gapPx * 0.5f) / strideY).toInt()
                                val candidate = if (col in 0..3 && row in 0..3) row * 4 + col else slot
                                target = if (candidate in 0 until s.count) candidate else slot
                                swapTarget = target
                            }
                        } else awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            s.trigger?.invoke(slot)
                            do {
                                val event = awaitPointerEvent()
                            } while (event.changes.any { it.id == down.id && it.pressed })
                        }
                    }
                    .then(if (largePads) Modifier.padding(horizontal = 10.dp, vertical = 11.dp) else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = if (largePads) Arrangement.SpaceBetween else Arrangement.Center) {
                    val number = (slot + 1).toString().padStart(2, '0')
                    val numLabel = if (isPlayingPad) "▶$number" else if (selected && largePads) ">$number" else number
                    if (largePads) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Label(numLabel, tint, 16, true)
                            Label(if (reversed) "REV" else "[${PAD_KEY_LABELS[slot]}]", if (filled) stripe else tint, 11, true)
                        }
                    } else Label(if (reversed && !isPlayingPad) "◀ $number" else numLabel, tint, if (wide) 15 else 14, true)
                    if (filled && audio != null && audio.peaks.isNotEmpty()) {
                        val data = audio.peaks
                        val from = (s.marks[i].toLong() * data.size / s.frames).toInt().coerceIn(0, data.lastIndex)
                        val to = ((s.marks[i + 1].toLong() * data.size + s.frames - 1) / s.frames).toInt().coerceIn(from + 1, data.size)
                        Canvas(Modifier.fillMaxWidth(if (largePads) 1f else .85f).height(if (largePads) 32.dp else 18.dp)) {
                            val mid = size.height / 2
                            val range = (to - from).coerceAtLeast(1)
                            val step = max(1, range / 48)
                            var j = from
                            while (j < to) {
                                val fraction = (j - from + .5f) / range
                                val x = size.width * (if (reversed) 1f - fraction else fraction)
                                val h = max(.5f, mid * data[j])
                                drawLine(if (desktop) stripe else tint.copy(.8f), Offset(x, mid - h), Offset(x, mid + h),
                                    max(1f, size.width / (range / step.toFloat()).coerceAtLeast(1f) * .75f))
                                j += step
                            }
                        }
                    }
                    Label(
                        if (!filled) "—" else if (limited) "$ms ms [8s]" else "$ms ms",
                        if (limited) accent else tint,
                        if (largePads) 13 else 10,
                        bold = limited
                    )
                }
            }
        }

        @Composable fun Adjust(title: String, current: Int, low: Int, high: Int, step: Int,
                               initial: Int, suffix: String, set: (Int) -> Unit) {
            fun display(v: Int) = "$v$suffix"
            if (desktop) {
                fun quantize(t: Float) = (low + (t * (high - low) / step).roundToInt() * step).coerceIn(low, high)
                fun norm(v: Int) = (v - low).toFloat() / (high - low)
                TweakSliderRow(TweakParameter(title, display(current),
                    minus = { set(max(low, current - step)) }, plus = { set(min(high, current + step)) },
                    normalized = norm(current), bipolar = low < 0, zeroNormalized = norm(0),
                    resetNormalized = norm(initial), onSetNormalized = { set(quantize(it)) },
                    formatPreview = { display(quantize(it)) }, stateKey = "slicer-$title"),
                    fg, tr?.muted ?: fg, accent, Modifier.fillMaxWidth().height(40.dp), ready)
            } else {
                var dragVal by remember(title, current) { mutableStateOf(current.toFloat()) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.weight(1f)) { Label(title, fg) }
                    SliceKey("−", fg, bg, ready && current > low, modifier = Modifier.width(36.dp)) {
                        set(max(low, current - step))
                    }
                    Box(Modifier.widthIn(min = 52.dp), contentAlignment = Alignment.Center) {
                        Label(display(((dragVal / step).roundToInt() * step).coerceIn(low, high)), accent, bold = true)
                    }
                    SliceKey("+", fg, bg, ready && current < high, modifier = Modifier.width(36.dp)) {
                        set(min(high, current + step))
                    }
                }
                androidx.compose.material3.Slider(
                    value = dragVal, enabled = ready,
                    valueRange = low.toFloat()..high.toFloat(),
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = fg.copy(alpha = 0.28f)
                    ),
                    onValueChange = {
                        dragVal = it
                        val q = ((it / step).roundToInt() * step).coerceIn(low, high)
                        if (q != current) set(q)
                    },
                    onValueChangeFinished = {
                        val q = ((dragVal / step).roundToInt() * step).coerceIn(low, high)
                        set(q)
                    }
                )
            }
        }

        // === ANDROID STREAMLINED LAYOUT (!isDesktopPlatform) ===
        if (!isDesktopPlatform) {
            val mobileWaveHeight = if (wide) (height * .22f).coerceIn(76.dp, 130.dp)
                else (height * .22f).coerceIn(96.dp, 180.dp)
            val cardMod = Modifier.clip(shape).background(lerp(bg, fg, .04f))
                .border(1.dp, fg.copy(.2f), shape).padding(10.dp)

            @Composable fun MobileTopBar() {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val prefix = if (s.full && audio != null && state.importedSampleName.isNotBlank()) {
                        "${state.importedSampleName.take(16)} • "
                    } else ""
                    Box(Modifier.weight(1f)) {
                        Label(
                            if (audio == null) "NO SAMPLE"
                            else "${prefix}${audio.durationMs}ms • ${audio.channels}CH",
                            fg, 10
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Label(if (s.analysing) "…" else "${s.count}/16", accent, 10, true)
                        if (ready) {
                            Text("−", color = if (s.zoom > 1) fg else fg.copy(.35f),
                                fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp))
                                    .border(1.dp, fg.copy(if (s.zoom > 1) .4f else .15f), RoundedCornerShape(4.dp))
                                    .clickable(enabled = s.zoom > 1) { s.magnify(false) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp))
                            Label("×${s.zoom}", fg, 10, true)
                            Text("+", color = if (s.zoom < s.maxZoom) fg else fg.copy(.35f),
                                fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp))
                                    .border(1.dp, fg.copy(if (s.zoom < s.maxZoom) .4f else .15f), RoundedCornerShape(4.dp))
                                    .clickable(enabled = s.zoom < s.maxZoom) { s.magnify(true) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                        Text(if (focused) "EXIT" else "FOCUS",
                            color = if (focused) bg else accent,
                            fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(4.dp))
                                .background(if (focused) accent else Color.Transparent)
                                .border(1.dp, accent.copy(if (!s.analysing) .7f else .2f), RoundedCornerShape(4.dp))
                                .clickable(enabled = !s.analysing) { s.full = !focused }
                                .padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
            }

            @Composable fun MobileTransport() {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey(
                        if (isPlaying) "■ STOP" else "▶ PLAY",
                        accent, bg, ready || isPlaying, lit = isPlaying,
                        modifier = Modifier.weight(1.25f)
                    ) { if (isPlaying) stop() else listen(s.selected) }
                    SliceKey("LOOP", fg, bg, ready, modifier = Modifier.weight(1f)) {
                        listen(s.selected, repeatFour = true)
                    }
                    SliceKey("REV", accent, bg, ready, s.selected in s.reversedPads, Modifier.weight(.9f)) {
                        stop()
                        s.toggleReverse()
                        listen(s.selected)
                    }
                    SliceKey("UNDO", fg, bg, ready && s.undo.isNotEmpty(), modifier = Modifier.weight(.95f)) {
                        stop()
                        s.travel(back = true)
                    }
                    SliceKey("REDO", fg, bg, ready && s.redo.isNotEmpty(), modifier = Modifier.weight(.95f)) {
                        stop()
                        s.travel(back = false)
                    }
                }
            }

            @Composable fun MobilePadTools() {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey("CUT", accent, bg, ready, s.locating, Modifier.weight(1f)) {
                        s.locating = !s.locating
                        if (s.locating && s.count > 0) {
                            val left = s.marks[s.selected]
                            s.locate(left + (s.marks[s.selected + 1] - left) / 2)
                        } else s.cursor = -1
                        s.zoomAnchor = null
                        s.focusRevision++
                    }
                    SliceKey("MERGE", fg, bg, ready && s.count >= 2, modifier = Modifier.weight(1f)) {
                        stop()
                        s.mergeSelected()
                    }
                    SliceKey("SWAP", accent, bg, ready, s.swapping, Modifier.weight(1f)) {
                        stop()
                        s.swapping = !s.swapping
                    }
                    SliceKey("RGB", fg, bg, ready, s.spectral, Modifier.weight(.85f)) { s.spectral = !s.spectral }
                }
            }

            @Composable fun MobileCursorBar() {
                if (s.locating && s.count > 0) {
                    val backwards = s.selected in s.reversedPads
                    val available = if (backwards) s.cursor - s.marks[s.selected]
                        else s.marks[s.selected + 1] - s.cursor
                    val cursorMs = if (s.cursor < 0) "TAP" else "${s.cursor * 1000L / cappedRate}ms"
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        SliceKey(if (backwards) "◀ CUE" else "CUE ▶", fg, bg,
                            ready && s.cursor >= 0 && available >= 64, modifier = Modifier.weight(1f)) {
                            listen(s.selected, fromCursor = true)
                        }
                        SliceKey("CUT HERE", accent, bg, ready && s.canCut(), modifier = Modifier.weight(1.2f)) {
                            stop()
                            s.split(s.cursor, audio)
                        }
                        Label(cursorMs, accent, 10, true)
                    }
                }
            }

            @Composable fun MobileChopPanel(mod: Modifier) {
                Column(mod.then(cardMod), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label("GRID", accent, 11, true)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (n in listOf(1, 4, 8, 16)) {
                            SliceKey("$n", fg, bg, ready && s.regionLength >= 64 * n,
                                s.count == n && s.marks == s.grid(n), Modifier.weight(1f)) {
                                stop()
                                s.replaceGrid(s.grid(n))
                            }
                        }
                    }
                    Label("AUTO DETECT", accent, 11, true)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (focus in listOf("ALL", "KICK", "SNARE", "MULTI")) {
                            SliceKey(if (focus == "ALL") "AUTO" else focus, accent, bg, ready, modifier = Modifier.weight(1f)) {
                                detect(focus)
                            }
                        }
                    }
                    Adjust("SENS", s.sensitivity, 0, 100, 5, 50, "%") { s.sensitivity = it }
                    Label("BEAT GRID", accent, 11, true)
                    Adjust("BPM", s.bpm, 30, 300, 1, 120, "") { s.bpm = it }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (unit in listOf(4, 8, 16, 32)) {
                            SliceKey("1/$unit", fg, bg, ready, modifier = Modifier.weight(1f)) {
                                stop()
                                s.beatGrid(unit, cappedRate)
                            }
                        }
                        SliceKey("3T", accent, bg, ready, s.triplet, Modifier.weight(.85f)) { s.triplet = !s.triplet }
                    }
                    if (s.count > 0 && (s.marks.first() != 0 || s.marks.last() != s.frames)) {
                        SliceKey("RESTORE FULL RANGE", fg, bg, ready, modifier = Modifier.fillMaxWidth()) {
                            stop()
                            s.edit(s.marks.toMutableList().apply {
                                this[0] = 0
                                this[lastIndex] = s.frames
                            })
                            s.zoomAnchor = null
                            s.zoom = 1
                        }
                    }
                }
            }

            @Composable fun MobileSendPanel(mod: Modifier) {
                Column(mod.then(cardMod), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SliceReadout()
                    VuMeterRow()
                    if (focused) Text(state.statusMessage, color = fg, fontSize = 11.sp)
                    if ((0 until s.count).any { s.capped(it, cappedRate) }) {
                        Text("Long slices will be capped at 8 s per pad.", color = accent, fontSize = 11.sp)
                    }
                    SliceKey(if (state.isChoppingSample) "RENDERING…" else "SEND TO PADS",
                        accent, bg, ready && !state.isExporting, true, Modifier.fillMaxWidth()) {
                        render(null)
                    }
                    SliceKey("CHOP TO GROOVE (16 STEPS)", accent, bg, ready && !state.isExporting,
                        modifier = Modifier.fillMaxWidth()) { render(null, groove = true) }
                    SliceKey("EXPORT ZIP / USB", fg, bg, ready && !state.isExporting,
                        modifier = Modifier.fillMaxWidth()) { s.showExport = true }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SliceKey("IMPORT", fg, bg, !s.analysing && !state.isChoppingSample, modifier = Modifier.weight(1f)) {
                            stop()
                            onImport()
                        }
                        SliceKey("UNLOAD", fg, bg, ready || (audio != null && s.count < 1), modifier = Modifier.weight(1f)) {
                            vm.dismissSampleChopModal()
                        }
                    }
                }
            }

            if (wide) {
                val rightTab = if (mobileTab == 2) 1 else 0
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1.15f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MobileTopBar()
                        SliceWave(s, audio, fg, bg, accent, ready, onImport, vm::loadSlicerDemo,
                            Modifier.fillMaxWidth().height(mobileWaveHeight))
                        ErrorBanner()
                        if (audio != null) {
                            MobileTransport()
                            MobileCursorBar()
                        }
                        PadGridContent(Modifier.fillMaxWidth().weight(1f))
                    }
                    Column(Modifier.width(260.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            SliceKey("CHOP", accent, bg, true, rightTab == 0, Modifier.weight(1f)) { mobileTab = 1 }
                            SliceKey("SEND", accent, bg, true, rightTab == 1, Modifier.weight(1f)) { mobileTab = 2 }
                        }
                        MobilePadTools()
                        if (rightTab == 0) {
                            MobileChopPanel(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()))
                        } else {
                            MobileSendPanel(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()))
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MobileTopBar()
                    SliceWave(s, audio, fg, bg, accent, ready, onImport, vm::loadSlicerDemo,
                        Modifier.fillMaxWidth().height(mobileWaveHeight))
                    ErrorBanner()
                    if (audio == null) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Label("IMPORT A WAV OR TRY DEMO LOOP", fg.copy(.65f), 11)
                        }
                    } else {
                        MobileTransport()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            SliceKey("PADS", accent, bg, true, mobileTab == 0, Modifier.weight(1f)) { mobileTab = 0 }
                            SliceKey("CHOP", accent, bg, true, mobileTab == 1, Modifier.weight(1f)) {
                                s.locating = false; s.cursor = -1; s.swapping = false
                                mobileTab = 1
                            }
                            SliceKey("SEND", accent, bg, true, mobileTab == 2, Modifier.weight(1f)) {
                                s.locating = false; s.cursor = -1; s.swapping = false
                                mobileTab = 2
                            }
                        }
                        when (mobileTab) {
                            1 -> MobileChopPanel(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()))
                            2 -> MobileSendPanel(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()))
                            else -> Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                MobilePadTools()
                                MobileCursorBar()
                                PadGridContent(Modifier.fillMaxWidth().weight(1f))
                                val hint = when {
                                    s.swapping -> "DRAG A PAD ONTO ANOTHER TO SWAP"
                                    s.locating -> "TAP WAVEFORM TO PLACE CURSOR"
                                    s.count > 0 -> {
                                        val durMs = (s.marks[s.selected + 1] - s.marks[s.selected]) * 1000L / cappedRate
                                        "PAD ${activeSlot.toString().padStart(2, '0')} • ${durMs}ms"
                                    }
                                    else -> ""
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.weight(1f)) { Label(hint, fg.copy(.75f), 10) }
                                    if (s.full) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("IMPORT", color = fg, fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                                modifier = Modifier.clip(RoundedCornerShape(4.dp))
                                                    .border(1.dp, fg.copy(.4f), RoundedCornerShape(4.dp))
                                                    .clickable(enabled = !s.analysing && !state.isChoppingSample) {
                                                        stop(); onImport()
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 3.dp))
                                            Text("EXPORT", color = accent, fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                                modifier = Modifier.clip(RoundedCornerShape(4.dp))
                                                    .border(1.dp, accent, RoundedCornerShape(4.dp))
                                                    .clickable(enabled = ready) { s.showExport = true }
                                                    .padding(horizontal = 6.dp, vertical = 3.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return@BoxWithConstraints
        }

        // === DESKTOP STUDIO LAYOUT (isDesktopPlatform) ===
        @Composable fun Transport() {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey("PLAY", accent, bg, ready, modifier = Modifier.weight(1f)) { listen(s.selected) }
                    SliceKey("STOP", fg, bg, audio != null, modifier = Modifier.weight(1f)) { stop() }
                    SliceKey("−", fg, bg, ready && s.zoom > 1, modifier = Modifier.weight(.7f)) { s.magnify(false) }
                    SliceKey("+", fg, bg, ready && s.zoom < s.maxZoom, modifier = Modifier.weight(.7f)) { s.magnify(true) }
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
                    SliceKey("LOOP ×4", fg, bg, ready, modifier = Modifier.weight(1f)) {
                        listen(s.selected, repeatFour = true)
                    }
                    SliceKey("REV", accent, bg, ready, s.selected in s.reversedPads, Modifier.weight(.8f)) {
                        stop()
                        s.toggleReverse()
                        listen(s.selected)
                    }
                    SliceKey("MERGE", fg, bg, ready && s.count >= 2, modifier = Modifier.weight(.9f)) {
                        stop()
                        s.mergeSelected()
                    }
                    SliceKey("CURSOR", accent, bg, ready, s.locating, Modifier.weight(.95f)) {
                        s.locating = !s.locating
                        if (s.locating) {
                            val left = s.marks[s.selected]
                            s.locate(left + (s.marks[s.selected + 1] - left) / 2)
                        } else s.cursor = -1
                        s.zoomAnchor = null
                        s.focusRevision++
                    }
                }
                if (s.locating && s.count > 0) {
                    val backwards = s.selected in s.reversedPads
                    val available = if (backwards) s.cursor - s.marks[s.selected]
                        else s.marks[s.selected + 1] - s.cursor
                    val readout = if (s.cursor < 0) "TAP WAVEFORM" else "${s.cursor} fr • ${s.cursor * 1000L / (audio?.sampleRate ?: 48000)} ms"
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        SliceKey(if (backwards) "◀ CUE" else "CUE ▶", fg, bg,
                            ready && s.cursor >= 0 && available >= 64, modifier = Modifier.weight(1f)) {
                            listen(s.selected, fromCursor = true)
                        }
                        SliceKey("CUT", accent, bg, ready && s.canCut(), modifier = Modifier.weight(1f)) {
                            stop()
                            s.split(s.cursor, audio)
                        }
                    }
                    Label(if (s.count == 16) "$readout   /   MERGE TO FREE A PAD" else readout, accent, 10)
                }
            }
        }

        @Composable fun Deck(mod: Modifier) {
            Column(mod, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val prefix = if (s.full && audio != null && state.importedSampleName.isNotBlank()) {
                        "${state.importedSampleName.take(18)} • "
                    } else ""
                    Label(if (audio == null) "NO SAMPLE" else
                        "${prefix}${audio.durationMs} ms / ${audio.channels}CH / ${audio.sampleRate / 1000} kHz", fg)
                    Label(if (s.analysing) "ANALYSING…" else "${s.count} / 16   ×${s.zoom}", accent, bold = true)
                }
                SliceWave(s, audio, fg, bg, accent, ready, onImport, vm::loadSlicerDemo, Modifier.fillMaxWidth()
                    .height(waveHeight))
                ErrorBanner()
                if (!desktop) Transport()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey(if (focused) "EXIT" else "FOCUS", fg, bg, !s.analysing, focused, Modifier.weight(1f)) { s.full = !focused }
                    SliceKey("SWAP", accent, bg, ready, s.swapping, Modifier.weight(1f)) {
                        stop()
                        s.swapping = !s.swapping
                    }
                    SliceKey("RGB", fg, bg, ready, s.spectral, Modifier.weight(.8f)) { s.spectral = !s.spectral }
                    if (s.full) {
                        SliceKey("IMPORT", fg, bg, !s.analysing && !state.isChoppingSample, modifier = Modifier.weight(.95f)) {
                            stop()
                            onImport()
                        }
                        SliceKey("EXPORT", accent, bg, ready, modifier = Modifier.weight(1.05f)) { s.showExport = true }
                    }
                }
                val gridMod = if (fitDeck) Modifier.fillMaxWidth().weight(1f)
                    else Modifier.fillMaxWidth().heightIn(max = gridHeight)
                PadGridContent(gridMod)
                Label(if (s.swapping) "DRAG A PAD ONTO ANOTHER TO SWAP"
                    else if (s.locating) "TAP OR DRAG TO POSITION  •  CUE THEN CUT"
                    else if (s.count == 0) "IMPORT A SAMPLE OR TRY THE DEMO LOOP"
                    else if (s.count == 16) "DRAG MARKERS TO TRIM  •  MERGE TO FREE A PAD"
                    else "DRAG MARKERS TO TRIM  •  DOUBLE TAP TO SPLIT", fg, 10)
            }
        }

        @Composable fun Inspector(mod: Modifier) {
            Column(mod.background(Brush.verticalGradient(listOf(tr?.panel ?: lerp(bg, fg, .04f),
                tr?.panelLow ?: bg)), shape).border(1.dp, tr?.border ?: fg.copy(.2f), shape).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (desktop) {
                    Label("SLICER STUDIO   /   PAD ${activeSlot.toString().padStart(2, '0')}", fg, 16, true)
                    Row(Modifier.fillMaxWidth().background(tr?.screen ?: bg, shape).padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Label(if (audio == null) "NO SAMPLE" else state.importedSampleName.take(22), tr?.signal ?: fg, 12)
                        Label("${s.count}/16   •   ${s.bpm} BPM", tr?.signal ?: fg, 12)
                    }
                    Transport()
                }

                SliceReadout()
                VuMeterRow()
                @Composable fun ChopTools() {
                    Label("01   CHOP    /    GRID", accent, 12, true)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (n in listOf(1, 4, 8, 16)) {
                            SliceKey("$n", fg, bg, ready && s.regionLength >= 64 * n, s.count == n && s.marks == s.grid(n), Modifier.weight(1f)) {
                                stop()
                                s.replaceGrid(s.grid(n))
                            }
                        }
                    }
                    Label("NEW GRID RESETS REV & ORDER  /  UNDO", fg, 10)
                    Adjust("BPM", s.bpm, 30, 300, 1, 120, "") { s.bpm = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (unit in listOf(4, 8, 16, 32)) {
                            SliceKey("1/$unit", fg, bg, ready, modifier = Modifier.weight(1f)) {
                                stop()
                                s.beatGrid(unit, audio?.sampleRate ?: 48000)
                            }
                        }
                        SliceKey("3T", accent, bg, ready, s.triplet, Modifier.weight(.85f)) { s.triplet = !s.triplet }
                    }
                    Label("FROM IN  /  UP TO 16 STEPS", fg, 10)
                    if (s.count > 0 && (s.marks.first() != 0 || s.marks.last() != s.frames)) {
                        SliceKey("RESTORE FULL RANGE", fg, bg, ready, modifier = Modifier.fillMaxWidth()) {
                            stop()
                            s.edit(s.marks.toMutableList().apply {
                                this[0] = 0
                                this[lastIndex] = s.frames
                            })
                            s.zoomAnchor = null
                            s.zoom = 1
                        }
                    }
                    Adjust("SENS", s.sensitivity, 0, 100, 5, 50, "%") { s.sensitivity = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (focus in listOf("ALL", "KICK", "SNARE")) {
                            SliceKey(if (focus == "ALL") "AUTO" else focus, accent, bg, ready, modifier = Modifier.weight(1f)) { detect(focus) }
                        }
                    }
                    SliceKey("MULTIBAND  /  LOW + MID + HIGH", accent, bg, ready, modifier = Modifier.fillMaxWidth()) { detect("MULTI") }
                }
                ChopTools()
                Spacer(Modifier.height(4.dp))
                if (focused) Text(state.statusMessage, color = fg, fontSize = 12.sp)
                Label("02   SEND    /    FREE BANK", accent, 12, true)
                if ((0 until s.count).any { s.capped(it, cappedRate) }) {
                    Text("Long slices will be capped at 8 s per pad.", color = accent, fontSize = 12.sp)
                }
                SliceKey(if (state.isChoppingSample) "RENDERING…" else "SEND TO PADS",
                    accent, bg, ready && !state.isExporting, true, Modifier.fillMaxWidth()) {
                    render(null)
                }
                SliceKey("CHOP TO GROOVE  /  16 STEPS", accent, bg, ready && !state.isExporting,
                    modifier = Modifier.fillMaxWidth()) { render(null, groove = true) }
                SliceKey("UNLOAD SAMPLE", fg, bg, ready || (audio != null && s.count < 1), modifier = Modifier.fillMaxWidth()) {
                    vm.dismissSampleChopModal()
                }
            }
        }
        if (wide) {
            Row(outer, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val deckBase = if (desktop) Modifier.width(deckWidth) else Modifier.weight(1f)
                Deck(if (fitDeck) deckBase.fillMaxHeight() else deckBase.verticalScroll(rememberScrollState()))
                Inspector((if (desktop) Modifier.weight(1f) else Modifier.width(274.dp)).verticalScroll(rememberScrollState()))
            }
        } else {
            Column(outer, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Deck(Modifier.fillMaxWidth())
                Inspector(Modifier.fillMaxWidth())
            }
        }
    }
}
