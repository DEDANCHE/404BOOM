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
    val maxZoom = Integer.highestOneBit((frames / 64).coerceAtLeast(1))
    var zoomAnchor by mutableStateOf<Pair<Int, Float>?>(null)
    fun magnify(inward: Boolean, anchor: Pair<Int, Float>? = null) {
        val next = (if (inward) zoom * 2 else zoom / 2).coerceIn(1, maxZoom)
        if (next != zoom) {
            zoomAnchor = anchor
            zoom = next
        }
    }
    var mixes by mutableStateOf(List(16) { SliceMix() })
    var order by mutableStateOf(List(16) { it })
    var multi by mutableStateOf(false)
    var picked by mutableStateOf(emptySet<Int>())
    var full by mutableStateOf(false)
    var swapping by mutableStateOf(false)
    var midi by mutableStateOf(false)
    var bpm by mutableIntStateOf(120)
    var triplet by mutableStateOf(false)
    var spectral by mutableStateOf(true)
    var releasePad: ((Int) -> Unit)? = null
    val pitch get() = mixes[selected].pitch
    val targets get() = if (multi) picked + selected else setOf(selected)
    fun changeMix(transform: (SliceMix) -> SliceMix) {
        val ids = targets
        val updated = mixes.mapIndexed { i, m -> if (i in ids) transform(m) else m }
        if (updated != mixes) {
            checkpoint()
            mixes = updated
            rawCue = false
        }
    }
    fun swap(a: Int, b: Int) {
        if (a == b || a !in 0 until count || b !in 0 until count) return
        checkpoint()
        order = order.toMutableList().apply { set(a, order[b]); set(b, order[a]) }
    }
    fun beatGrid(unit: Int, rate: Int) {
        val step = rate * 240.0 / bpm / unit * (if (triplet) 2.0 / 3 else 1.0)
        val start = marks.first()
        val cuts = (0..16).map { start + (it * step).roundToInt() }.takeWhile { it <= frames }.toMutableList()
        if (cuts.size < 17 && frames - cuts.last() >= 64) cuts.add(frames)
        replaceGrid(cuts)
    }
    var group by mutableIntStateOf(1)
    var color by mutableStateOf(MasterColorMode.CLEAN)
    var sensitivity by mutableIntStateOf(50)
    var sync by mutableStateOf(false)
    var trigger: ((Int) -> Unit)? = null
    var cue: ((Int) -> Unit)? = null
    var stopPreview: (() -> Unit)? = null
    var saving by mutableStateOf(false)
    var exportBank by mutableStateOf('A')
    var showExport by mutableStateOf(false)
    var reversedPads by mutableStateOf<Set<Int>>(emptySet())
        private set
    data class Edit(val marks: List<Int>, val selected: Int, val reversedPads: Set<Int>,
                    val mixes: List<SliceMix>, val order: List<Int>)
    fun snapshot() = Edit(marks, selected, reversedPads, mixes, order)
    fun checkpoint(before: List<Int> = marks) {
        if (undo.size >= 48) undo.removeAt(0)
        undo.add(snapshot().copy(marks = before))
        redo.clear()
    }
    fun toggleReverse() {
        if (selected !in 0 until count) return
        val next = if (selected in reversedPads) reversedPads - targets else reversedPads + targets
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
        mixes = previous.mixes
        order = previous.order
        picked = emptySet()
        reversedPads = previous.reversedPads
        selected = previous.selected.coerceIn(0, count - 1)
        zoomAnchor = null
        focusRevision++
    }
    fun edit(values: List<Int>, before: List<Int> = marks, directions: Set<Int> = reversedPads) {
        if ((values == before && directions == reversedPads) ||
            values.size !in 2..17 || values.first() < 0 || values.last() > frames ||
            values.zipWithNext().any { (a, b) -> b - a < 64 }) return
        checkpoint(before)
        if (values.size != before.size) picked = emptySet()
        if (before != values) cursor = -1
        reversedPads = directions
        marks = values
        selected = selected.coerceIn(0, count - 1)
    }
    fun replaceGrid(values: List<Int>) {
        // A new grid creates new slices. Undo restores the previous directions as well.
        val hasEdits = values != marks || reversedPads.isNotEmpty() ||
            mixes.any { it != SliceMix() } || order != List(16) { it }
        if (hasEdits && values.size in 2..17 && values.first() >= 0 && values.last() <= frames &&
            values.zipWithNext().all { (a, b) -> b - a >= 64 }) {
            edit(values, directions = emptySet())
            mixes = List(16) { SliceMix() }
            order = List(16) { it }
            picked = emptySet()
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
        edit(marks.toMutableList().apply { add(at, cut) }, directions = next)
        mixes = mixes.toMutableList().apply { add(at, mixes[at - 1]); removeAt(16) }
        order = order.take(15).flatMap { when {
            it == at - 1 -> listOf(it, at)
            it >= at -> listOf(it + 1)
            else -> listOf(it)
        } }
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
        val removed = if (selected == boundary) boundary - 1 else boundary
        edit(marks.toMutableList().apply { removeAt(boundary) }, directions = next)
        mixes = mixes.filterIndexed { i, _ -> i != removed } + SliceMix()
        order = order.filter { it != removed }.map { if (it > removed) it - 1 else it } + 15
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
                        },
                        onDragEnd = {
                            if (index >= 0 && before.size == s.marks.size && s.marks != before) s.edit(s.marks, before)
                            index = -1
                        },
                        onDragCancel = {
                            if (index >= 0 && before.size == s.marks.size) s.marks = before
                            index = -1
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
    val start: Int, val end: Int, val mix: SliceMix, val color: MasterColorMode, val raw: Boolean, val reverse: Boolean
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
    fg: Color, bg: Color, accent: Color, palette: List<Color>, onImport: () -> Unit,
    onUsb: (UsbSamplerDevice, Char) -> Unit, modifier: Modifier
) {
    val audio = state.importedSampleAudio
    val scope = rememberCoroutineScope()
    val auditions = remember(s) { mutableMapOf<Int, Job>() }
    var looping by remember(s) { mutableIntStateOf(-1) }
    var gated by remember(s) { mutableIntStateOf(-1) }
    var meter by remember(s) { mutableStateOf(0f to 0f) }
    var clipped by remember(s) { mutableStateOf(false) }
    val activeSlot = s.order.indexOf(s.selected) + 1
    val focused = s.full
    var analysis by remember(s) { mutableStateOf<Job?>(null) }
    var indicator by remember(s) { mutableStateOf<Job?>(null) }
    var error by remember(s) { mutableStateOf<String?>(null) }
    val cues = remember(s) { CueCache() }
    val busy = s.saving
    var notice by remember(s) { mutableStateOf("") }
    val ready = audio != null && s.count > 0 && !busy && !s.analysing && !state.isChoppingSample
    fun stop() {
        indicator?.cancel()
        s.playhead = -1
        auditions.values.forEach { it.cancel() }
        auditions.clear()
        looping = -1
        gated = -1
        meter = 0f to 0f
        vm.stopImportedSampleAudition()
    }
    LaunchedEffect(s.marks, s.mixes, s.group, s.color, s.order) {
        if (looping >= 0 || gated >= 0) stop()
    }
    fun session(save: Boolean) {
        if (audio == null || !ready || s.saving) return
        stop()
        s.saving = true
        val bank = s.exportBank
        val project = SlicerProject(s.snapshot(), s.bpm, s.triplet, s.group, s.color, s.snap, s.sensitivity, s.sync)
        scope.launch {
            try {
                val restored = withContext(Dispatchers.IO) {
                    val file = java.io.File(vm.storage.slicerDirectory, "${audio.mixId()}-$bank.mix")
                    if (save) {
                        project.save(file)
                        null
                    } else SlicerProject.load(file, s.frames)
                }
                if (restored != null) {
                    s.redo.clear()
                    s.redo.add(restored.edit)
                    s.travel(false)
                    s.bpm = restored.bpm
                    s.triplet = restored.triplet
                    s.group = restored.group
                    s.color = restored.color
                    s.snap = restored.snap
                    s.sensitivity = restored.sensitivity
                    s.sync = restored.sync
                    s.rawCue = false
                    s.multi = false
                    s.zoom = 1
                }
                notice = if (save) "MIX $bank SAVED" else "MIX $bank RESTORED"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notice = if (save) "SAVE FAILED" else "NO VALID MIX FOR THIS AUDIO / $bank" }
            finally { s.saving = false }
        }
    }
    DisposableEffect(s) {
        onDispose {
            analysis?.cancel()
            s.analysing = false
            s.saving = false
            s.trigger = null
            s.cue = null
            s.stopPreview = null
            s.releasePad = null
            s.showExport = false
            stop()
        }
    }
    fun listen(i: Int, repeatFour: Boolean = false, fromCursor: Boolean = false, padHit: Boolean = false) {
        if (!ready || i !in 0 until s.count) return
        val mix = s.mixes[i]
        val loop = padHit && mix.mode == "LOOP"
        if (loop && looping == i) {
            stop()
            return
        }
        if (looping >= 0 || gated >= 0 || loop || (padHit && mix.mode == "GATE")) stop()
        if (loop) looping = i
        if (padHit && mix.mode == "GATE") gated = i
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
        if (!fromCursor) {
            s.zoomAnchor = null
            s.focusRevision++
        }
        if (s.group == 0) auditions.remove(i)?.cancel()
        else auditions.values.forEach { it.cancel() }
        error = null
        val bounds = listOf(first, end)
        val pitch = s.pitch.toFloat()
        val color = s.color
        val group = s.group
        val key = CueKey(first, end, mix,
            if (raw) MasterColorMode.CLEAN else color, raw, reverse)
        fun play(pcm: ShortArray) {
            if (pcm.isEmpty()) {
                stop()
                error = "EMPTY PREVIEW"
                return
            }
            // Batch short loops into contiguous PCM to avoid a UI callback on every cycle.
            val minimum = audio.sampleRate * audio.channels / 2
            val block = if (!loop || pcm.size >= minimum) pcm else {
                val cycles = (minimum + pcm.size - 1) / pcm.size
                ShortArray(cycles * pcm.size).also { buffer ->
                    repeat(cycles) { pcm.copyInto(buffer, it * pcm.size) }
                }
            }
            fun hit() = vm.previewPlayer.playPcm(block, channels = audio.channels, muteGroup = group)
            hit()
            if (loop) auditions[i] = scope.launch {
                val durationNs = block.size * 1_000_000_000L / audio.channels / audio.sampleRate
                var deadline = System.nanoTime()
                while (isActive) {
                    deadline += durationNs
                    delay(((deadline - System.nanoTime()) / 1_000_000L).coerceAtLeast(1L))
                    if (System.nanoTime() - deadline >= durationNs) deadline = System.nanoTime()
                    hit()
                }
            }
            indicator?.cancel()
            val passes = if (repeatFour) 4 else 1
            val frames = pcm.size / audio.channels / passes
            val period = (frames * 1_000_000_000L / audio.sampleRate).coerceAtLeast(1L)
            val speed = if (raw) 1.0 else 2.0.pow(pitch / 12.0)
            val covered = minOf(end - first, audio.sampleRate * 8, (frames * speed).roundToInt()).coerceAtLeast(1)
            indicator = scope.launch {
                val origin = withFrameNanos { it }
                var elapsed = 0L
                var last = 0
                var previousCycle = 0L
                fun measure(from: Int, endExclusive: Int) {
                    var l = 0f
                    var r = 0f
                    for (n in from until endExclusive) {
                        val j = n * audio.channels
                        l = max(l, abs(pcm[j].toInt()) / 32768f)
                        r = max(r, abs(pcm[j + audio.channels - 1].toInt()) / 32768f)
                    }
                    meter = max(l, meter.first * .85f) to max(r, meter.second * .85f)
                    if (max(l, r) >= .99996f) clipped = true
                }
                while (loop || elapsed < period * passes) {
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
            play(cached)
            return
        }
        auditions[i] = scope.launch {
            try {
                val pcm = cached ?: withContext(Dispatchers.Default) {
                    val ctx = coroutineContext
                    if (raw) {
                        val end = min(key.end, key.start + audio.sampleRate * 8)
                        audio.pcmData.copyOfRange(key.start * audio.channels, end * audio.channels)
                    } else vm.sampleChopLock.withLock {
                        val pad = SampleSlicer.sliceIntoPads(audio, "CUE", markers = bounds, pitchSemitones = pitch,
                            colorMode = color, chokeGroup = group,
                            reversedPads = if (reverse) setOf(0) else emptySet(), mixes = listOf(mix),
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
                if ((s.selected == i || group == 0) && sameCue && s.marks.getOrNull(i) == left && s.marks.getOrNull(i + 1) == right &&
                    (raw || (i in s.reversedPads) == reverse) &&
                    s.rawCue == raw && (raw || (s.mixes[i] == mix && s.color == key.color)) &&
                    s.group == group && !s.showExport) {
                    play(playback)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (looping == i || gated == i) stop()
                error = e.message ?: "PREVIEW FAILED"
            }
        }
    }
    fun render(export: SlicerExport?) {
        if (!ready || state.isExporting) return
        stop()
        vm.commitChoppedSampleToCollectorImpl(ChopMode.SINGLE_PAD, s.sensitivity / 100f,
            s.pitch.toFloat(), s.color, s.group, s.sync, s.marks.toList(), export, s.reversedPads.toSet(),
            s.mixes, s.order.take(s.count), s.bpm)
    }
    SideEffect {
        s.stopPreview = { stop() }
        // Waveform taps are local one-shots. They have no key-up and must never send MIDI.
        s.cue = if (s.showExport || !ready) null else ({ index -> listen(index) })
        s.trigger = if (s.showExport || !ready) null else ({ slot ->
            if (slot in 0 until s.count) {
                val i = s.order[slot]
                if (s.multi) {
                    s.picked = if (i in s.picked) s.picked - i else s.picked + i
                    s.selected = s.picked.lastOrNull() ?: i
                    s.cursor = -1
                    s.zoomAnchor = null
                    s.focusRevision++
                } else {
                    if (s.midi) state.midiLiveTarget.bankIndex?.let { vm.midiTrigger.triggerPad(padIndex = slot, bankIndex = it) }
                    listen(i, padHit = true)
                }
            }
        })
        s.releasePad = { slot -> if (gated >= 0 && s.order.getOrNull(slot) == gated) stop() }
    }
    if (s.showExport) {
        LaunchedEffect(s) { stop() }
        PlatformPopupWindow("404BOOM — SLICER EXPORT", { s.showExport = false }, 430, 490) {
            var usb by remember { mutableStateOf(false) }
            var stereo by remember { mutableStateOf(state.exportStereo && audio?.channels == 2) }

            Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Label("EXPORT   /   ${s.count} SLICES   /   ${s.bpm} BPM", accent, 15, true)
                val capped = s.order.take(s.count).mapIndexedNotNull { slot, source ->
                    val frames = s.marks[source + 1] - s.marks[source]
                    if (frames > (audio?.sampleRate ?: 48000) * 8 * min(1.0, 2.0.pow(s.mixes[source].pitch / 12.0))) slot + 1 else null
                }
                if (capped.isNotEmpty()) Text("8 s limit on pads " + capped.joinToString(), color = accent, fontSize = 12.sp)
                if (s.reversedPads.isNotEmpty()) {
                    Text("REV  " + s.reversedPads.map { s.order.indexOf(it) }.sorted().joinToString("  ") { (it + 1).toString().padStart(2, '0') },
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
                    s.replaceGrid(starts + detected.last().second.coerceIn(starts.last() + 64, s.frames))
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
        val deckWidth = minOf(maxWidth - 390.dp, maxOf(height, maxWidth * .46f))
        val waveHeight = if (desktop) (height * .19f).coerceIn(90.dp, 230.dp)
            else (height * .28f).coerceIn(100.dp, 260.dp)
        val gridHeight = if (desktop) (height - waveHeight - 100.dp - (if (s.zoom > 1) 54.dp else 0.dp))
            .coerceAtLeast(260.dp) else (height * .52f).coerceIn(252.dp, 600.dp)
        val largePads = desktop && minOf(deckWidth, gridHeight) >= 430.dp
        val dualPanel = desktop && maxWidth - deckWidth >= 770.dp
        val shape = RoundedCornerShape(6.dp)
        val outer = if (wide) Modifier.fillMaxSize() else Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        @Composable fun Transport() {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey(if (s.rawCue) "RAW" else "PLAY", accent, bg, ready, s.rawCue, Modifier.weight(1f)) { listen(s.selected) }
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
                        s.zoomAnchor = null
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
            }
        }

        @Composable fun Deck(mod: Modifier) {
            Column(mod, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Label(if (audio == null) "NO SAMPLE" else
                        "${audio.durationMs} ms  /  ${audio.channels}CH  /  ${audio.sampleRate / 1000} kHz", fg)
                    Label(if (s.analysing) "ANALYSING…" else "${s.count} / 16   ×${s.zoom}", accent, bold = true)
                }
                SliceWave(s, audio, fg, bg, accent, ready, onImport, vm::loadSlicerDemo, Modifier.fillMaxWidth()
                    .height(waveHeight))
                if (!desktop) Transport()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey(if (focused) "EXIT" else "FOCUS", fg, bg, !busy && !s.analysing, focused, Modifier.weight(1f)) { s.full = !focused }
                    SliceKey("MULTI", accent, bg, ready, s.multi, Modifier.weight(1f)) {
                        s.multi = !s.multi
                        s.swapping = false
                        s.picked = if (s.multi) setOf(s.selected) else emptySet()
                    }
                    SliceKey("SWAP", accent, bg, ready, s.swapping, Modifier.weight(1f)) {
                        stop()
                        s.swapping = !s.swapping
                        s.multi = false
                    }
                    SliceKey("RGB", fg, bg, ready, s.spectral, Modifier.weight(.8f)) { s.spectral = !s.spectral }
                    if (s.full) SliceKey("EXPORT", accent, bg, ready, modifier = Modifier.weight(1.1f)) { s.showExport = true }
                }
                SlicerPadGrid(Modifier.fillMaxWidth().heightIn(max = gridHeight)) { slot, cell ->
                    val i = s.order[slot]
                    val filled = i < s.count
                    val selected = filled && i in s.targets
                    val reversed = i in s.reversedPads
                    val stripe = if (palette.isEmpty()) accent else palette[i % palette.size]
                    val tint = when {
                        selected -> if (desktop) fg else accent
                        filled -> fg
                        else -> fg.copy(.34f)
                    }
                    val frames = if (filled) s.marks[i + 1] - s.marks[i] else 0
                    val speed = if (s.rawCue) 1.0 else 2.0.pow(s.mixes[i].pitch / 12.0)
                    val rate = audio?.sampleRate ?: 48000
                    val limited = frames > rate * 8 * min(1.0, speed)
                    val ms = min(8000.0, min(frames, rate * 8) * 1000.0 / (rate * speed)).roundToInt()
                    val face = if (tr != null) {
                        if (selected) lerp(tr.panel, stripe, .14f) else tr.panel
                    } else lerp(bg, if (selected) accent else fg, if (selected) .22f else .08f)
                    Column(cell.clip(shape)
                        .background(Brush.verticalGradient(listOf(face, lerp(face, bg, .35f))))
                        .drawBehind {
                            if (tr != null) drawRect(if (filled) stripe else tr.border, size = Size(size.width, 4.dp.toPx()))
                        }
                        .border(if (selected) 2.dp else 1.dp, if (selected) tint else tr?.border ?: tint.copy(.34f), shape)
                        .semantics {
                            this.selected = selected
                            if (reversed) stateDescription = "Reverse playback"
                        }
                        .semantics {
                            role = Role.Button
                            if (filled && ready) onClick {
                                s.trigger?.invoke(slot)
                                true
                            }
                        }
                        .pointerInput(s, slot, ready, filled, s.swapping) {
                            if (!ready || !filled) return@pointerInput
                            if (s.swapping) {
                                var target = slot
                                detectDragGestures(onDragStart = { target = slot }, onDragEnd = { s.swap(slot, target) }) { change, _ ->
                                    change.consume()
                                    val stride = size.width + (if (isDesktopPlatform) 6.dp else 5.dp).toPx()
                                    val col = slot % 4 + floor(change.position.x / stride).toInt()
                                    val row = slot / 4 + floor(change.position.y / stride).toInt()
                                    target = if (col in 0..3 && row in 0..3) row * 4 + col else slot
                                }
                            } else awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                s.trigger?.invoke(slot)
                                try {
                                    do {
                                        val event = awaitPointerEvent()
                                    } while (event.changes.any { it.id == down.id && it.pressed })
                                } finally { s.releasePad?.invoke(slot) }
                            }
                        }
                        .then(if (largePads) Modifier.padding(horizontal = 10.dp, vertical = 11.dp) else Modifier),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = if (largePads) Arrangement.SpaceBetween else Arrangement.Center) {
                        val number = (slot + 1).toString().padStart(2, '0')
                        if (largePads) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Label(if (selected) ">$number" else number, tint, 16, true)
                                Label(if (reversed) "REV" else "[${PAD_KEY_LABELS[slot]}]", if (filled) stripe else tint, 11, true)
                            }
                        } else Label(if (reversed) "◀ $number" else number, tint, if (wide) 15 else 14, true)
                        if (filled && audio != null) {
                            val data = audio.peaks
                            val from = (s.marks[i].toLong() * data.size / s.frames).toInt()
                            val to = ((s.marks[i + 1].toLong() * data.size + s.frames - 1) / s.frames).toInt()
                            Canvas(Modifier.fillMaxWidth(if (largePads) 1f else .7f).height(if (largePads) 32.dp else 10.dp)) {
                                val mid = size.height / 2
                                val range = (to - from).coerceAtLeast(1)
                                val step = max(1, range / 48)
                                var j = from
                                while (j < to) {
                                    val fraction = (j - from + .5f) / range
                                    val x = size.width * (if (reversed && !s.rawCue) 1f - fraction else fraction)
                                    val h = max(.5f, mid * data[j])
                                    drawLine(if (desktop) stripe else tint.copy(.8f), Offset(x, mid - h), Offset(x, mid + h),
                                        max(1f, size.width / (range / step.toFloat()).coerceAtLeast(1f) * .75f))
                                    j += step
                                }
                            }
                        }
                        Label(if (!filled) "—" else if (limited) "$ms ms *" else "$ms ms", tint, if (largePads) 13 else 10)
                        if (largePads && filled) Label("${s.mixes[i].mode}  /  ${s.mixes[i].pitch} st", stripe, 10)
                    }
                }
                Label(if (s.swapping) "DRAG A PAD ONTO ANOTHER TO SWAP"
                    else if (s.multi) "${s.targets.size} SELECTED  /  MIX & REV TOGETHER"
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
                        Label("${s.count}/16   •   ${s.pitch} st", tr?.signal ?: fg, 12)
                    }
                    Transport()
                }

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
                    }
                    SliceKey("CLIP", if (clipped) Color.Red else fg, bg, lit = clipped) { clipped = false }
                }
                @Composable fun Step(title: String, value: String, minus: Boolean, plus: Boolean, change: (Int) -> Unit) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.weight(1f)) { Label(title, fg) }
                        SliceKey("−", fg, bg, ready && minus, modifier = Modifier.width(42.dp)) { change(-1) }
                        Box(Modifier.widthIn(min = 64.dp), contentAlignment = Alignment.Center) {
                            Label(value, accent, bold = true)
                        }
                        SliceKey("+", fg, bg, ready && plus, modifier = Modifier.width(42.dp)) { change(1) }
                    }
                }
                @Composable fun Adjust(title: String, current: Int, low: Int, high: Int, step: Int,
                                       initial: Int, suffix: String, set: (Int) -> Unit) {
                    fun display(v: Int) = if (title == "CHOKE" && v == 0) "OFF" else "$v$suffix"
                    if (desktop) {
                        fun quantize(t: Float) = (low + (t * (high - low) / step).roundToInt() * step).coerceIn(low, high)
                        fun norm(v: Int) = (v - low).toFloat() / (high - low)
                        TweakSliderRow(TweakParameter(title, display(current),
                            minus = { set(max(low, current - step)) }, plus = { set(min(high, current + step)) },
                            normalized = norm(current), bipolar = low < 0, zeroNormalized = norm(0),
                            resetNormalized = norm(initial), onSetNormalized = { set(quantize(it)) },
                            formatPreview = { display(quantize(it)) }, stateKey = "slicer-${s.selected}-$title"),
                            fg, tr?.muted ?: fg, accent, Modifier.fillMaxWidth().height(40.dp), ready)
                    } else if (title.startsWith("FADE") || title == "BPM") {
                        var dragVal by remember(s.selected, title, current) { mutableStateOf(current.toFloat()) }
                        Label("$title    ${display(((dragVal / step).roundToInt() * step).coerceIn(low, high))}", fg)
                        androidx.compose.material3.Slider(
                            value = dragVal, enabled = ready,
                            valueRange = low.toFloat()..high.toFloat(),
                            colors = androidx.compose.material3.SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = fg.copy(alpha = 0.28f)
                            ),
                            onValueChange = { dragVal = it },
                            onValueChangeFinished = { set(((dragVal / step).roundToInt() * step).coerceIn(low, high)) }
                        )
                    } else Step(title, display(current), current > low, current < high) { set((current + it * step).coerceIn(low, high)) }
                }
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
                    Label("NEW GRID RESETS PAD FX & ORDER  /  UNDO", fg, 10)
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
                }
                @Composable fun EditTools() {
                    Label("02   EDIT    /    PAD $activeSlot", accent, 12, true)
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
                        SliceKey("REVERSE PAD $activeSlot", accent, bg, ready, s.selected in s.reversedPads,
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
                        val delta = if (s.fine) 1 else ((audio?.sampleRate ?: 48000) / 1000).coerceAtLeast(1)
                        Step(if (edge == 0) "IN" else "OUT", "$frame fr",
                            s.move(i, frame - delta) != s.marks, s.move(i, frame + delta) != s.marks) {
                            s.edit(s.move(i, frame + it * delta))
                        }
                    }
                }
                @Composable fun SoundTools() {
                    val mix = s.mixes[s.selected]
                    Label(if (s.multi) "MIX   /   ${s.targets.size} PADS" else "MIX   /   PAD $activeSlot", accent, 12, true)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (mode in listOf("SHOT", "GATE", "LOOP")) {
                            SliceKey(mode, fg, bg, ready, mix.mode == mode, Modifier.weight(1f)) {
                                stop()
                                s.changeMix { it.copy(mode = mode) }
                            }
                        }
                    }
                    Label("PREVIEW MODES  /  GATE & LOOP MONO", fg, 10)
                    Adjust("PITCH", mix.pitch, -24, 24, 1, 0, " st") { v -> s.changeMix { it.copy(pitch = v) } }
                    Adjust("GAIN", mix.gain, -60, 12, 1, 0, " dB") { v -> s.changeMix { it.copy(gain = v) } }
                    if (audio?.channels == 2) Adjust("PAN", mix.pan, -100, 100, 5, 0, "%") { v -> s.changeMix { it.copy(pan = v) } }
                    Adjust("FADE IN", mix.attack, 0, 500, 1, 2, " ms") { v -> s.changeMix { it.copy(attack = v) } }
                    Adjust("FADE OUT", mix.release, 0, 2000, 2, 8, " ms") { v -> s.changeMix { it.copy(release = v) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SliceKey("NORMALIZE", fg, bg, ready, mix.normalize, Modifier.weight(1f)) {
                            s.changeMix { it.copy(normalize = !mix.normalize) }
                        }
                        SliceKey("RESET MIX", fg, bg, ready, modifier = Modifier.weight(1f)) { s.changeMix { SliceMix() } }
                    }
                    Label("GLOBAL   /   CHOKE OFF FOR POLY", fg, 10)
                    Adjust("CHOKE", s.group, 0, 10, 1, 1, "") { s.group = it }
                    SliceKey(s.color.label, fg, bg, ready, modifier = Modifier.fillMaxWidth()) {
                        val colors = MasterColorMode.entries
                        s.color = colors[(s.color.ordinal + 1) % colors.size]
                    }
                    SliceKey("SEND ${s.bpm} BPM TO GROOVE", fg, bg, ready, s.sync, Modifier.fillMaxWidth()) { s.sync = !s.sync }
                    val target = state.midiLiveTarget.bankIndex
                    SliceKey(if (target == null) "MIDI OUT  /  ENABLE IN OPT" else "MIDI OUT  /  ${state.midiLiveTarget}",
                        fg, bg, ready && target != null, s.midi && target != null, Modifier.fillMaxWidth()) { s.midi = !s.midi }
                }
                if (dualPanel) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChopTools()
                            Spacer(Modifier.height(2.dp))
                            SoundTools()
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            EditTools()
                        }
                    }
                } else {
                    ChopTools()
                    EditTools()
                    SoundTools()
                }
                Label("03   SESSION   /   REOPEN SAME AUDIO TO LOAD", accent, 11, true)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey("BANK ${s.exportBank}", fg, bg, ready, modifier = Modifier.weight(1f)) {
                        s.exportBank = if (s.exportBank == 'J') 'A' else s.exportBank + 1
                        notice = ""
                    }
                    SliceKey("SAVE", fg, bg, ready, modifier = Modifier.weight(1f)) { session(true) }
                    SliceKey("LOAD", fg, bg, ready, modifier = Modifier.weight(1f)) { session(false) }
                }
                if (busy) Label("SESSION…", accent)
                else if (notice.isNotBlank()) Label(notice, fg)
                if (focused) Text(state.statusMessage, color = fg, fontSize = 12.sp)
                Label("04   SEND    /    FREE BANK", accent, 12, true)
                if ((0 until s.count).any { i -> s.marks[i + 1] - s.marks[i] > (audio?.sampleRate ?: 48000) * 8 * min(1.0, 2.0.pow(s.mixes[i].pitch / 12.0)) }) {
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
                Deck((if (desktop) Modifier.width(deckWidth) else Modifier.weight(1f)).verticalScroll(rememberScrollState()))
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
