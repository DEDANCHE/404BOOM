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

@Composable
internal fun SliceLabel(value: String, ink: Color, size: Int = 11, bold: Boolean = false) {
    Text(value, color = ink, fontFamily = if (isDesktopPlatform && bold) FontFamily.SansSerif else FontFamily.Monospace,
        maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontSize = (if (isDesktopPlatform) size + 2 else size).sp)
}

@Composable
internal fun SliceKey(text: String, ink: Color, base: Color, enabled: Boolean = true,
                     lit: Boolean = false, modifier: Modifier = Modifier, action: () -> Unit) {
    val shape = RoundedCornerShape(5.dp)
    val tr = LocalTrManagerSurface.current
    val active = enabled && lit
    val fill = when {
        lit && enabled -> ink
        tr != null -> tr.control
        else -> lerp(base, ink, .08f)
    }
    val face = remember(tr, active, fill) {
        Brush.verticalGradient(listOf(
            if (tr != null && !active) tr.controlHover else fill,
            if (tr != null && !active) tr.panelLow else fill))
    }
    Box(modifier.heightIn(min = if (isDesktopPlatform) 38.dp else 48.dp)
        .clip(shape).background(face)
        .border(1.dp, if (tr != null && !lit) tr.border else ink.copy(alpha = if (enabled) .48f else .14f), shape)
        .semantics { selected = lit }
        .clickable(enabled = enabled, role = Role.Button, onClick = action)
        .padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
        val labelInk = if (!enabled) ink.copy(alpha = .64f) else if (active) contrastOnFill(ink, base) else ink
        if (isDesktopPlatform && text.length > 10) {
            DesktopTooltip(text = text) {
                SliceLabel(text, labelInk, size = if (text.length > 16) 10 else 11, bold = true)
            }
        } else SliceLabel(text, labelInk, size = if (text.length > 16) 10 else 11, bold = true)
    }
}

@Composable
internal fun SliceWave(s: SlicerSession, audio: DecodedAudio?, fg: Color, bg: Color, accent: Color,
                      enabled: Boolean, onImport: () -> Unit, onDemo: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(7.dp)
    val bands by produceState<List<Color>>(emptyList(), s, audio, s.spectral) {
        value = emptyList()
        if (audio != null && s.spectral) value = withContext(Dispatchers.Default) {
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
            s.count > 0 -> s.marks[s.selected] + (s.marks[s.selected + 1] - s.marks[s.selected]) / 2
            else -> 0
        }
        val anchor = s.zoomAnchor
        val origin = if (anchor == null) middle - span / 2 else anchor.first - (span * anchor.second).roundToInt()
        mutableIntStateOf(origin.coerceIn(0, max(0, s.frames - span)))
    }
    var canvasWidthPx by remember { mutableIntStateOf(1) }
    var draggingMark by remember(s) { mutableIntStateOf(-1) }
    val active = s.selected
    val spectralRange = if (s.spectral && !s.draggingMarker && active in 0 until s.count)
        s.marks[active] to s.marks[active + 1] else null
    val peakHz by produceState<Int?>(null, audio, spectralRange) {
        value = null
        if (audio != null && spectralRange != null) value = withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            audio.strikePeak(spectralRange.first, spectralRange.second, ctx::ensureActive)
        }
    }
    val fades = remember(audio, active, s.marks, s.reversedPads) {
        if (audio == null || active !in 0 until s.count) null
        else SampleSlicer.sourceFades(audio, s.marks[active], s.marks[active + 1], active in s.reversedPads)
    }
    val currentStart = rememberUpdatedState(start)
    val currentSpan = rememberUpdatedState(span)
    val overview by produceState<Array<Pair<FloatArray, FloatArray>>?>(null, audio) {
        value = null
        if (audio != null && audio.totalFrames > 131072) value = withContext(Dispatchers.Default) {
            val channels = audio.channels.coerceIn(1, 2)
            val frames = minOf(audio.totalFrames, audio.pcmData.size / channels)
            val points = minOf(frames, 262144 / channels)
            val precision = audio.pcmFloat?.takeIf { it.size == audio.pcmData.size }
            if (points == 0) return@withContext null
            val result = Array(channels) { FloatArray(points) to FloatArray(points) }
            for (i in 0 until points) {
                if ((i and 255) == 0) ensureActive()
                val a = (i.toLong() * frames / points).toInt()
                val b = ((i + 1L) * frames / points).toInt()
                for (ch in 0 until channels) {
                    var peak = 0f
                    var energy = 0f
                    for (f in a until b) {
                        val index = f * channels + ch
                        val raw = precision?.get(index)
                        val x = if (raw != null && raw.isFinite()) raw.coerceIn(-1f, 1f)
                            else audio.pcmData[index] / 32768f
                        peak = max(peak, abs(x))
                        energy += x * x
                    }
                    result[ch].first[i] = peak
                    result[ch].second[i] = energy / (b - a)
                }
            }
            result
        }
    }
    val zoomedChannelBins = remember(audio, start, span, canvasWidthPx) {
        if (audio == null || s.frames <= 0 || audio.pcmData.isEmpty() || span > 131072 || canvasWidthPx <= 0) null
        else {
            val channels = audio.channels.coerceAtLeast(1)
            val safeFrames = minOf(s.frames, audio.pcmData.size / channels)
            if (safeFrames <= 0) null
            else {
                val points = minOf(canvasWidthPx, span.coerceAtLeast(1))
                val precision = audio.pcmFloat?.takeIf { it.size == audio.pcmData.size }
                val framesA = IntArray(points + 1) { i ->
                    val offset = if (points == span) i else (i.toLong() * span / points).toInt()
                    (start + offset).coerceIn(0, safeFrames)
                }
                Array(channels) { ch ->
                    val lows = FloatArray(points)
                    // At sample zoom the two extrema coincide.
                    val highs = if (points == span) lows else FloatArray(points)
                    for (i in 0 until points) {
                        val a = framesA[i]
                        val b = framesA[i + 1]
                        var low = 1f
                        var high = -1f
                        for (frame in a until b) {
                            val index = frame * channels + ch
                            val raw = precision?.get(index) ?: (audio.pcmData[index] / 32768f)
                            val sample = if (raw.isFinite()) raw.coerceIn(-1f, 1f) else 0f
                            low = min(low, sample)
                            high = max(high, sample)
                        }
                        lows[i] = if (a < b) low else 0f
                        highs[i] = if (a < b) high else 0f
                    }
                    Triple(lows, highs, framesA)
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
                            // Reserve the handle strip for one-frame wheel edits.
                            val width = size.width.coerceAtLeast(1)
                            fun distance(i: Int) = abs((s.marks[i] - currentStart.value).toFloat() /
                                currentSpan.value * width - point.position.x)
                            val edge = if (!s.locating && point.position.y < 22.dp.toPx())
                                s.marks.indices.minByOrNull { distance(it) }?.takeIf { distance(it) < 12.dp.toPx() }
                            else null
                            if (edge != null) s.nudge(edge, if (point.scrollDelta.y < 0f) 1 else -1, center = false)
                            else zoomAt(point.position.x, point.scrollDelta.y < 0f)
                            point.consume()
                        } else if (event.type == PointerEventType.Scroll && s.zoom > 1 && point.scrollDelta.x != 0f) {
                            val delta = (point.scrollDelta.x * currentSpan.value / 8f).roundToInt().let {
                                if (it != 0) it else if (point.scrollDelta.x > 0f) 1 else -1
                            }
                            start = (currentStart.value.toLong() + delta)
                                .coerceIn(0L, (s.frames - currentSpan.value).coerceAtLeast(0).toLong()).toInt()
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
            .pointerInput(s, enabled, start, span, s.padCount, s.locating) {
                if (!enabled) return@pointerInput
                fun frame(x: Float) = start + (x / size.width.coerceAtLeast(1) * span).roundToInt()
                if (s.locating) {
                    detectTapGestures { point -> s.locate(frame(point.x)) }
                    return@pointerInput
                }
                detectTapGestures(
                    onDoubleTap = if (s.padCount < 16) ({ point -> s.split(frame(point.x), audio) }) else null,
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
                var originY = 0f
                var rawFrame = 0.0
                try {
                    detectDragGestures(
                        onDragStart = { point ->
                            before = s.marks
                            val st = currentStart.value
                            val sp = currentSpan.value.coerceAtLeast(1)
                            fun distance(i: Int) = abs((before[i] - st).toFloat() / sp * size.width - point.x)
                            // Off-screen marks must never steal a drag at a zoomed edge.
                            val reach = if (isDesktopPlatform) 16.dp else 28.dp
                            index = before.indices.filter { before[it] in st..(st + sp) }
                                .minByOrNull { distance(it) }?.takeIf { distance(it) <= reach.toPx() } ?: -1
                            originY = point.y
                            rawFrame = before.getOrNull(index)?.toDouble() ?: 0.0
                            draggingMark = index
                            s.dragIndex = index
                            s.draggingMarker = index >= 0
                        },
                        onDragEnd = {
                            if (index >= 0 && before.size == s.marks.size && s.marks != before) s.edit(s.marks, before)
                            index = -1
                            s.dragIndex = -1
                            draggingMark = -1
                            s.draggingMarker = false
                        },
                        onDragCancel = {
                            if (index >= 0 && before.size == s.marks.size) s.marks = before
                            s.dragIndex = -1
                            index = -1
                            draggingMark = -1
                            s.draggingMarker = false
                        }
                    ) { change, delta ->
                        if (index in s.marks.indices && before.size == s.marks.size) {
                            change.consume()
                            // Relative motion keeps a finger grabbed beside the marker from shifting it.
                            val travel = abs(change.position.y - originY)
                            val precision = ((travel - 16.dp.toPx()) / 44.dp.toPx()).coerceIn(0f, 1f)
                            val step = currentSpan.value.toDouble() / size.width.coerceAtLeast(1)
                            val low = if (index == 0) 0 else before[index - 1] + 64
                            val high = if (index == before.lastIndex) s.frames else before[index + 1] - 64
                            if (low <= high) {
                                rawFrame = (rawFrame + delta.x * step / (1.0 + 7.0 * precision))
                                    .coerceIn(low.toDouble(), high.toDouble())
                                s.marks = s.move(index, rawFrame.roundToInt(), audio)
                            }
                        }
                    }
                } finally {
                    // A cancelled gesture must not commit an unfinished edit.
                    if (index >= 0 && before.size == s.marks.size && s.draggingMarker) {
                        s.marks = before
                    }
                    draggingMark = -1
                    s.dragIndex = -1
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
            if (active !in 0 until s.count) return@Canvas
            val left = x(s.marks[active]).coerceIn(0f, size.width)
            val right = x(s.marks[active + 1]).coerceIn(0f, size.width)
            drawRect(accent.copy(.19f), Offset(left, 0f), Size(right - left, size.height))
            val data = audio?.peaks
            val displayGain = s.waveGain.toFloat()
            val width = size.width.toInt().coerceAtLeast(1)
            if (audio != null && zoomedChannelBins != null) {
                // At high magnification use memoized signed sample bins instead of recomputing every frame.
                val channels = zoomedChannelBins.size
                val lane = size.height / channels
                for (ch in 0 until channels) {
                    val (lows, highs, framesA) = zoomedChannelBins[ch]
                    val center = (ch + .5f) * lane
                    drawLine(fg.copy(.28f), Offset(0f, center), Offset(size.width, center))
                    var previous: Offset? = null
                    val points = lows.size
                    for (i in 0 until points) {
                        val a = framesA[i]
                        val px = if (points == 1) size.width * .5f else x(a)
                        val baseInk = waveInk(a, px in left..right)
                        val ink = if (ch == 1) lerp(baseInk, fg, .24f) else baseInk
                        val top = Offset(px, center - (highs[i] * displayGain).coerceIn(-1f, 1f) * lane * .47f)
                        val bottom = Offset(px, center - (lows[i] * displayGain).coerceIn(-1f, 1f) * lane * .47f)
                        if (framesA[i + 1] - a > 1) drawLine(ink, top, bottom, 1.3f)
                        val point = (top + bottom) * .5f
                        previous?.let { drawLine(ink, it, point, 1.35f) }
                        if (width / span >= 5) drawCircle(ink, 1.8f, point)
                        previous = point
                    }
                }
            } else if (overview != null) {
                val lanes = requireNotNull(overview)
                for (ch in lanes.indices) {
                    val (peaks, squares) = lanes[ch]
                    val center = size.height * (ch + .5f) / lanes.size
                    for (px in 0 until width) {
                        val a = ((start + span.toDouble() * px / width) * peaks.size / s.frames).toInt().coerceIn(0, peaks.lastIndex)
                        val b = ((start + span.toDouble() * (px + 1) / width) * peaks.size / s.frames).toInt().coerceIn(a + 1, peaks.size)
                        var amp = 0f
                        var energy = 0f
                        for (j in a until b) {
                            amp = max(amp, peaks[j])
                            energy += squares[j]
                        }
                        val scale = size.height * .47f / lanes.size
                        val h = scale * (amp * displayGain).coerceIn(0f, 1f)
                        val rms = scale * (kotlin.math.sqrt(energy / (b - a)) * displayGain).coerceIn(0f, 1f)
                        val ink = waveInk(start + (span.toLong() * px / width).toInt(), px.toFloat() in left..right)
                        drawLine(ink.copy(alpha = .46f), Offset(px.toFloat(), center - h), Offset(px.toFloat(), center + h), 1.2f)
                        drawLine(ink, Offset(px.toFloat(), center - rms), Offset(px.toFloat(), center + rms), 1.2f)
                    }
                }
            } else if (data != null && data.isNotEmpty()) for (px in 0 until width) {
                fun bin(i: Int) = ((start + span.toDouble() * i / width) * data.size / s.frames).toInt()
                val a = bin(px).coerceIn(0, data.lastIndex)
                val b = bin(px + 1).coerceIn(a + 1, data.size)
                var amp = 0f
                for (j in a until b) amp = max(amp, data[j])
                val h = mid * (amp * displayGain).coerceIn(0f, 1f)
                val color = waveInk(start + (span.toLong() * px / width).toInt(), px.toFloat() in left..right)
                drawLine(color, Offset(px.toFloat(), mid - h), Offset(px.toFloat(), mid + h), 1.2f)
            }
            // The original detections stay visible when a cut is moved.
            for (hit in s.detectedHits) {
                val pos = x(hit)
                if (pos in 0f..size.width) {
                    val y = size.height - 6.dp.toPx()
                    drawCircle(Color(0xFF63E7D1), 2.5.dp.toPx(), Offset(pos, y))
                }
            }
            if (audio != null && fades != null) {
                val a = s.marks[active]
                val b = s.marks[active + 1]
                val length = minOf(b - a, audio.sampleRate * 8)
                val first = if (active in s.reversedPads) b - length else a
                fun ramp(frame: Int, delta: Int) {
                    val edge = x(frame)
                    val inner = x(frame + delta)
                    if (abs(inner - edge) < 2f || max(edge, inner) < 0 || min(edge, inner) > size.width) return
                    val ink = lerp(accent, Color.White, .42f)
                    val from = min(edge, inner).coerceIn(0f, size.width)
                    val to = max(edge, inner).coerceIn(0f, size.width)
                    drawRect(ink.copy(alpha = .12f), Offset(from, 0f), Size(to - from, size.height))
                    drawLine(ink, Offset(edge, mid), Offset(inner, 0f), 1.5.dp.toPx())
                    drawLine(ink, Offset(edge, mid), Offset(inner, size.height), 1.5.dp.toPx())
                }
                ramp(first, fades.first)
                ramp(first + length, -fades.second)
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
        if (zoomedChannelBins?.size == 2 || overview?.size == 2) {
            Column(Modifier.fillMaxHeight().padding(start = 4.dp)) {
                for (label in listOf("L", "R")) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        Text(label, color = fg, fontSize = 10.sp,
                            modifier = Modifier.background(bg.copy(alpha = .8f)).padding(horizontal = 3.dp))
                    }
                }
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
                        val slotNum = (if (i == s.selected) s.selectedSlot else s.order.indexOf(i)) + 1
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
        peakHz?.let { hz ->
            Text("PEAK ≈ $hz Hz", color = fg, fontSize = 10.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.align(Alignment.BottomEnd).background(bg.copy(alpha = .85f)).padding(4.dp))
        }
        if (s.analysing) {
            Box(
                Modifier.fillMaxSize().background(bg.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                SliceLabel("ANALYSING TRANSIENTS…", accent, 13, true)
            }
        }
        if (audio == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SliceKey("＋  IMPORT AUDIO", accent, bg, lit = true, action = onImport)
            SliceKey("DEMO LOOP", fg, bg, action = onDemo)
        }
        else if (s.count < 1) SliceLabel("SAMPLE TOO SHORT", accent)
    }
    if (s.zoom > 1 && audio != null && s.count > 0) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SliceLabel("${start * 1000L / audio.sampleRate} ms", fg)
            Text("FIT ×1", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(enabled = enabled) {
                    s.zoomAnchor = null
                    s.zoom = 1
                }.padding(horizontal = 12.dp, vertical = 2.dp))
            SliceLabel("${(start + span) * 1000L / audio.sampleRate} ms", fg)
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
