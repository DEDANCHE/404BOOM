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
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.collect
import kotlin.math.*

@Composable
fun SlicerPadGrid(modifier: Modifier, content: @Composable (Int, Modifier) -> Unit) {
    SquarePadGrid(modifier, 4, if (isDesktopPlatform) 6 else 5, alignTop = true) { index, cell, _ -> content(index, cell) }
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
    val activeSlot = s.selectedSlot + 1
    val focused = s.full
    var analysis by remember(s) { mutableStateOf<Job?>(null) }
    var indicator by remember(s) { mutableStateOf<Job?>(null) }
    var error by remember(s) { mutableStateOf<String?>(null) }
    val cues = remember(s, audio) { CueCache() }
    val ready = audio != null && s.count > 0 && !s.analysing && !state.isChoppingSample
    var pulse by remember(audio) { mutableStateOf<SlicePulse?>(null) }
    LaunchedEffect(audio) {
        if (audio != null && audio.channels > 0 && audio.sampleRate > 0) {
            pulse = withContext(Dispatchers.Default) {
                val ctx = coroutineContext
                estimatePulse(audio, ctx::ensureActive)
            }
        }
    }
    fun stop() {
        indicator?.cancel()
        s.playhead = -1
        audition?.cancel()
        audition = null
        meter = 0f to 0f
        vm.stopImportedSampleAudition()
    }
    // Optional source audition. Bound the work to fourteen short excerpts per second.
    if (audio != null && ready && s.auditionDrag && s.draggingMarker) {
        LaunchedEffect(s, audio.pcmData, s.dragIndex) {
            stop()
            snapshotFlow { s.marks.getOrNull(s.dragIndex) }.conflate().collect { frame ->
                if (frame == null || !s.draggingMarker) return@collect
                val endMarker = s.dragIndex == s.count
                val index = s.dragIndex
                if (index !in s.marks.indices || audio.channels !in 1..2) return@collect
                // Keep the cue inside the slice even for very short chops.
                val available = if (endMarker) frame - (s.marks.getOrNull(index - 1) ?: 0)
                    else (s.marks.getOrNull(index + 1) ?: audio.totalFrames) - frame
                val count = minOf(available, audio.sampleRate / 10)
                if (count < 64) return@collect
                val start = if (endMarker) frame - count else frame
                val ch = audio.channels
                if (start < 0 || start + count > audio.pcmData.size / ch) return@collect
                val pcm = audio.pcmData.copyOfRange(start * ch, (start + count) * ch)
                val ramp = minOf(count / 2, audio.sampleRate / 500)
                for (i in 0 until ramp) for (c in 0 until ch) {
                    val a = i * ch + c
                    val b = (count - 1 - i) * ch + c
                    pcm[a] = (pcm[a] * i / ramp).toShort()
                    pcm[b] = (pcm[b] * i / ramp).toShort()
                }
                vm.previewPlayer.playPcm(pcm, sampleRate = audio.sampleRate, channels = ch, muteGroup = 1)
                delay(72)
            }
        }
    }
    DisposableEffect(s, audio) {
        onDispose {
            s.analysisRevision++
            analysis?.cancel()
            cues.clear()
            s.analysing = false
            s.trigger = null
            s.cue = null
            s.stopPreview = null
            s.playToggle = null
            s.showExport = false
            stop()
        }
    }
    fun listen(i: Int, repeatFour: Boolean = false, fromCursor: Boolean = false, source: Boolean = false, compare: Boolean = false) {
        if (!ready || s.draggingMarker || s.showExport || i !in 0 until s.count) return
        val reverse = !source && i in s.reversedPads
        val cursorAtRequest = s.cursor
        val cuePoint = if (fromCursor && s.canCut()) {
            s.cutFrame(audio, s.cursor, s.marks[i] + 64, s.marks[i + 1] - 64)
        } else cursorAtRequest
        val left = s.marks[i]
        val right = s.marks[i + 1]
        val match = compare && s.matchPreview
        val margin = if (source && !match) audio.sampleRate / 12 else 0
        val first = if (fromCursor && !reverse) cuePoint else maxOf(0, left - margin)
        val end = if (fromCursor && reverse) cuePoint else minOf(s.frames, right + margin)
        if ((!source && (first < left || end > right)) || end - first < 64) return
        if (repeatFour || fromCursor || compare) stop()
        if (!fromCursor && i != s.selected) s.cursor = -1
        s.selected = i
        if (!fromCursor) {
            s.zoomAnchor = null
            s.focusRevision++
        }
        audition?.cancel()
        error = null
        val bounds = listOf(first, end)
        val key = CueKey(first, end, reverse, !source && s.normalizeSlices, match)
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
                            reversedPads = if (reverse) setOf(0) else emptySet(), normalizeSlices = key.normalize,
                            checkCancelled = ctx::ensureActive).single()
                        val stereo = pad.stereoPcm
                        CachedCue(stereo ?: pad.pcm, if (stereo != null) 2 else 1)
                    }.let { if (key.match) it.levelPreview(ctx::ensureActive) else it }
                }
                ensureActive()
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
                ensureActive()
                val sameCue = (!fromCursor || s.cursor == cursorAtRequest) && (!compare || match == s.matchPreview)
                if ((source || s.normalizeSlices == key.normalize) && s.selected == i && sameCue &&
                    s.marks.getOrNull(i) == left && s.marks.getOrNull(i + 1) == right &&
                    (source || (i in s.reversedPads) == reverse) && !s.showExport && !s.draggingMarker) {
                    play(playback, cue.channels)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                error = e.message ?: "PREVIEW FAILED"
            }
        }
    }
    fun render(export: SlicerExport?) {
        if (!ready || state.isExporting) return
        stop()
        vm.commitChoppedSampleToCollectorImpl(ChopMode.SINGLE_PAD, s.sensitivity / 100f,
            0f, MasterColorMode.CLEAN, 1, false, s.marks.toList(), export, s.reversedPads.toSet(),
            s.assigned, s.bpm, s.normalizeSlices)
    }
    SideEffect {
        s.stopPreview = { stop() }
        s.playToggle = if (s.showExport || !ready) null else ({
            if (s.playhead >= 0 || audition?.isActive == true) stop() else listen(s.selected)
        })
        s.cue = if (s.showExport || !ready) null else ({ index -> listen(index) })
        s.trigger = if (s.showExport || !ready) null else ({ slot ->
            if (slot in 0 until s.padCount) {
                s.preferredSlot = slot
                if (s.groupMode) s.selectPad(s.order[slot]) else listen(s.order[slot])
            }
        })
    }
    if (s.showExport) {
        SlicerExportPopup(
            state = state,
            s = s,
            vm = vm,
            audio = audio,
            activeSlot = activeSlot,
            ready = ready,
            fg = fg,
            bg = bg,
            accent = accent,
            onStop = { stop() },
            onUsb = onUsb,
            onRender = { render(it) }
        )
    }

    @Composable fun SliceLevel() {
        SliceTools(s, audio, ready, accent, bg, { stop() }) { error = it }
        SliceKey(if (s.normalizeSlices) "LEVEL / NORMALIZE EACH" else "LEVEL / KEEP SOURCE",
            accent, bg, ready, s.normalizeSlices, Modifier.fillMaxWidth()) {
            stop()
            s.checkpoint()
            s.normalizeSlices = !s.normalizeSlices
        }
    }

    fun detect(focus: String = "ALL") {
        if (audio == null || !ready || s.analysing || s.draggingMarker || s.showExport) return
        val before = s.snapshot()
        stop()
        s.analysing = true
        error = null
        val sensitivity = s.sensitivity / 100f
        val revision = ++s.analysisRevision
        analysis = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val detected = withContext(Dispatchers.Default) {
                    val ctx = coroutineContext
                    if (focus == "SILENCE") SampleSlicer.silenceBoundaries(audio, ctx::ensureActive)
                    else SampleSlicer.detectBoundaries(audio, sensitivity = sensitivity, checkCancelled = ctx::ensureActive,
                        focus = focus, fallbackToGrid = false)
                }
                if (revision != s.analysisRevision) return@launch
                if (detected.isEmpty()) {
                    error = if (focus == "SILENCE") "NO AUDIBLE REGION" else "NO ATTACKS · GRID KEPT"
                    return@launch
                }
                // Very short regions may be narrower than a playable pad.
                val starts = mutableListOf<Int>()
                for ((frame, _) in detected) {
                    if (frame in 0..(s.frames - 64) && (starts.isEmpty() || frame - starts.last() >= 64)) {
                        starts.add(frame)
                    }
                }
                if (starts.isNotEmpty() && before == s.snapshot() && !s.draggingMarker) {
                    val grid = (starts + detected.last().second.coerceIn(starts.last() + 64, s.frames)).toMutableList()
                    for (j in 1 until grid.lastIndex) {
                        grid[j] = s.snapFrame(audio, grid[j], grid[j - 1] + 64, grid[j + 1] - 64, manual = false)
                    }
                    s.replaceGrid(grid)
                    s.detectedHits = if (focus == "SILENCE") emptyList() else starts.toList()
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "ANALYSIS FAILED" }
            finally { if (revision == s.analysisRevision) s.analysing = false }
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
                    Box(Modifier.weight(1f)) { SliceLabel(msg, accent, 10, true) }
                    SliceLabel("[X]", accent, 10, true)
                }
            }
        }

        @Composable fun SliceReadout() {
            if (s.count > 0 && audio != null) {
                val left = s.marks[s.selected]
                val right = s.marks[s.selected + 1]
                var detail by remember(audio, left, right) { mutableStateOf<SlicePulse?>(null) }
                if (!s.draggingMarker && !s.analysing && detail == null) LaunchedEffect(audio, left, right) {
                    if (left == 0 && right == audio.totalFrames) return@LaunchedEffect
                    delay(140)
                    detail = withContext(Dispatchers.Default) {
                        val ctx = coroutineContext
                        estimatePulse(audio, ctx::ensureActive, left, right)
                    }
                }
                val info = if (left == 0 && right == audio.totalFrames) pulse else detail
                val selStartMs = s.marks[s.selected] * 1000L / audio.sampleRate
                val selEndMs = s.marks[s.selected + 1] * 1000L / audio.sampleRate
                val keyTag = info?.keyLabel?.let { " • $it" }.orEmpty()
                val f0Tag = info?.note?.let { n -> info.hz?.let { h -> "F0 $n (${h}Hz)" } ?: "F0 $n" } ?: (info?.hz?.let { "${it}Hz" } ?: "—")
                SliceLabel("PAD ${activeSlot.toString().padStart(2, '0')} • ${selEndMs - selStartMs}ms • ${info?.bpm ?: "—"} BPM$keyTag", fg, 11, true)
                SliceLabel("IN ${selStartMs}ms • OUT ${selEndMs}ms • $f0Tag", fg.copy(.85f), 10)
            }
        }

        @Composable fun VuMeterRow() {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SliceLabel("L/R", fg)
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
                val selected = filled && (if (s.groupMode) i in s.group else slot == s.selectedSlot)
                val isPlayingPad = filled && s.playhead >= 0 && s.playhead in s.marks[i] until s.marks[i + 1]
                val isSwapSource = s.swapping && swapSource == slot
                val isSwapTarget = s.swapping && swapSource >= 0 && swapTarget == slot && swapTarget != swapSource && slot < s.padCount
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
                    .background(remember(face, bg) { Brush.verticalGradient(listOf(face, lerp(face, bg, .35f))) })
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
                                val gapPx = (if (isDesktopPlatform) 6.dp else 5.dp).roundToPx().toFloat()
                                val strideX = size.width + gapPx
                                val strideY = size.height + gapPx
                                val col = slot % 4 + floor((change.position.x + gapPx * 0.5f) / strideX).toInt()
                                val row = slot / 4 + floor((change.position.y + gapPx * 0.5f) / strideY).toInt()
                                val candidate = if (col in 0..3 && row in 0..3) row * 4 + col else slot
                                target = if (candidate in 0 until s.padCount) candidate else slot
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
                    val numLabel = if (isPlayingPad) "▶$number" else if (selected && s.groupMode) "✓$number" else if (selected && largePads) ">$number" else number
                    if (largePads) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            SliceLabel(numLabel, tint, 16, true)
                            SliceLabel(if (reversed) "REV" else "[${PAD_KEY_LABELS[slot]}]", if (filled) stripe else tint, 11, true)
                        }
                        if (!filled) {
                            SliceLabel("—", tint, 13)
                        } else if (limited) {
                            SliceLabel("8s MAX", accent, 11, bold = true)
                        }
                    } else {
                        SliceLabel(if (reversed && !isPlayingPad) "◀ $number" else numLabel, tint, if (wide) 15 else 14, true)
                        if (!filled) {
                            SliceLabel("—", tint, 10)
                        } else if (limited) {
                            SliceLabel("8s", accent, 10, bold = true)
                        }
                    }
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
                    fg, tr?.muted ?: fg, accent, Modifier.fillMaxWidth().height(44.dp), ready)
            } else {
                var dragVal by remember(title) { mutableStateOf(current.toFloat()) }
                var dragging by remember(title) { mutableStateOf(false) }
                LaunchedEffect(current, dragging) {
                    if (!dragging) dragVal = current.toFloat()
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.weight(1f)) { SliceLabel(title, fg) }
                    SliceKey("−", fg, bg, ready && current > low, modifier = Modifier.width(36.dp)) {
                        set(max(low, current - step))
                    }
                    Box(Modifier.widthIn(min = 52.dp), contentAlignment = Alignment.Center) {
                        SliceLabel(display(((dragVal / step).roundToInt() * step).coerceIn(low, high)), accent, bold = true)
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
                        dragging = true
                        dragVal = it
                    },
                    onValueChangeFinished = {
                        val q = ((dragVal / step).roundToInt() * step).coerceIn(low, high)
                        dragging = false
                        dragVal = q.toFloat()
                        if (q != current) set(q)
                    }
                )
            }
        }


        @Composable fun BeatControls() {
            if (s.selected in 0 until s.count) {
                val duration = s.marks[s.selected + 1] - s.marks[s.selected]
                val copies = s.assigned.count { it == s.selected }
                val beatLength = "%.2f".format(java.util.Locale.ROOT, duration.toDouble() * s.bpm / (60.0 * cappedRate))
                SliceLabel("${duration} fr · ${"%.3f".format(java.util.Locale.ROOT, duration * 1000.0 / cappedRate)} ms · $beatLength beats" +
                    if (copies > 1) " · ×$copies" else "", fg, 10)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey("FIT HIT", fg, bg, ready, modifier = Modifier.weight(1f)) { s.fitAttack(cappedRate) }
                    if (!s.groupMode) {
                        SliceKey("DUP", fg, bg, ready && s.padCount < 16, modifier = Modifier.weight(.7f)) {
                            stop()
                            s.duplicate()
                        }
                        if (copies > 1) SliceKey("DROP COPY", fg, bg, ready, modifier = Modifier.weight(1f)) {
                            stop()
                            s.dropCopy()
                        }
                    } else {
                        for (d in listOf(-1, 1)) {
                            val edge = if (d < 0) s.assigned.firstOrNull() else s.assigned.lastOrNull()
                            SliceKey(if (d < 0) "←" else "→", accent, bg,
                                ready && s.group.isNotEmpty() && edge != null && edge !in s.group,
                                modifier = Modifier.weight(.7f)) { stop(); s.shiftGroup(d) }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SliceKey(if (s.groupMode) "DONE · ${s.group.size}" else "SELECT", accent, bg, ready,
                    s.groupMode, Modifier.weight(1f)) {
                    stop()
                    if (s.groupMode) s.endGroup() else {
                        s.swapping = false
                        s.groupMode = true
                        s.group = setOf(s.selected)
                    }
                }
                SliceKey("AUTO HEIGHT", fg, bg, ready, modifier = Modifier.weight(1f)) {
                    if (audio != null) s.fitHeight(audio)
                }
            }
            if (s.groupMode) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey(if (s.group.size == s.count) "NONE" else "ALL", fg, bg, ready,
                        modifier = Modifier.weight(1f)) {
                        s.group = if (s.group.size == s.count) emptySet() else (0 until s.count).toSet()
                    }
                    SliceKey("REV ×${s.group.size}", accent, bg, ready && s.group.isNotEmpty(),
                        modifier = Modifier.weight(1f)) {
                        stop()
                        s.toggleReverse()
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (edge in 0..1) for (delta in listOf(-1, 1)) {
                        val allowed = s.group.isNotEmpty() && s.group.all { slice ->
                            if (slice !in 0 until s.count) return@all false
                            val j = slice + edge
                            val at = s.marks[j] + delta
                            if (delta < 0) j == 0 && at >= 0 || j > 0 &&
                                (slice - 1 in s.group || at >= s.marks[j - 1] + 64)
                            else j == s.count && at <= s.frames || j < s.count &&
                                (slice + 1 in s.group || at <= s.marks[j + 1] - 64)
                        }
                        val label = (if (edge == 0) "IN" else "OUT") + if (delta < 0) "−1" else "+1"
                        SliceKey(label, fg, bg, ready && allowed, modifier = Modifier.weight(1f)) {
                            stop()
                            s.moveGroupEdges(edge, delta)
                        }
                    }
                }
            }
            SliceKey("WAVE HEIGHT ×${s.waveGain}", fg, bg, ready, s.waveGain > 1, Modifier.fillMaxWidth()) {
                s.cycleWaveGain()
            }
            if (s.analysing) {
                SliceKey("CANCEL ANALYSIS", accent, bg, true, modifier = Modifier.fillMaxWidth()) {
                    analysis?.cancel()
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SliceKey("A SOURCE", fg, bg, ready, modifier = Modifier.weight(1f)) {
                    listen(s.selected, source = true, compare = true)
                }
                SliceKey("B SLICE", accent, bg, ready, modifier = Modifier.weight(1f)) {
                    listen(s.selected, compare = true)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SliceKey("MATCH RMS", accent, bg, ready, s.matchPreview, Modifier.weight(1f)) {
                    stop()
                    s.matchPreview = !s.matchPreview
                }
                SliceKey("FIT SLICE", fg, bg, ready, modifier = Modifier.weight(1f)) {
                    stop()
                    s.focusSlice(s.selected)
                }
            }
            if (s.detectedHits.isNotEmpty() && s.count > 0) {
                val position = if (s.cursor >= 0) s.cursor else s.marks[s.selected]
                val hits = s.detectedHits.filter { it >= s.marks.first() && it < s.marks.last() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (forward in listOf(false, true)) {
                        val hit = if (forward) hits.firstOrNull { it > position } else hits.lastOrNull { it < position }
                        SliceKey(if (forward) "NEXT HIT" else "PREV HIT", fg, bg, ready && hit != null,
                            modifier = Modifier.weight(1f)) {
                            if (hit != null) {
                                stop()
                                s.focusSlice(s.marks.indexOfLast { it <= hit })
                                s.cursor = hit
                                s.zoomAnchor = hit to .25f
                            }
                        }
                    }
                }
            }
            SliceKey("SPLIT AT SILENCE", fg, bg, ready, modifier = Modifier.fillMaxWidth()) { detect("SILENCE") }
            val loopFrames = if (s.selected in 0 until s.count) s.marks[s.selected + 1] - s.marks[s.selected] else 0
            val loopEligible = audio != null && loopFrames in 128..(audio.sampleRate * 8)
            SliceKey(if (ready && !loopEligible) "LOOP  /  128 FR – 8 S" else "MATCH LOOP END",
                fg, bg, ready && loopEligible && !s.capped(s.selected, cappedRate),
                modifier = Modifier.fillMaxWidth()) {
                if (audio != null) {
                    stop()
                    s.fitLoopEnd(audio)
                    listen(s.selected, repeatFour = true)
                }
            }
            val result = pulse
            val tempo = result?.bpm
            val caption = when {
                result == null && audio != null -> "ANALYSING…"
                tempo == null || result == null -> "BPM —"
                else -> "$tempo BPM · ${result.confidence}%"
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SliceKey(caption, accent, bg, ready && tempo != null, modifier = Modifier.weight(1f)) {
                    if (tempo != null && tempo != s.bpm) {
                        s.checkpoint()
                        s.bpm = tempo
                    }
                }
                val detectedKey = result?.keyLabel
                val keyRoot = result?.keyRootMidi
                val keyScale = result?.keyScale
                if (detectedKey != null && keyRoot != null && keyScale != null) {
                    SliceKey("$detectedKey · ${result.keyConfidence}%", fg, bg, ready, modifier = Modifier.weight(1f)) {
                        vm.applyDetectedKey(keyRoot, keyScale)
                    }
                } else {
                    SliceLabel("F0 ${result?.note ?: "—"}", fg, 11, true)
                }
            }
            result?.firstBeat?.takeIf { ready && it >= s.marks.first() && it < s.marks.last() }?.let { frame ->
                SliceKey("FIRST BEAT · ${frame * 1000L / cappedRate} ms", accent, bg, ready,
                    modifier = Modifier.fillMaxWidth()) {
                    stop()
                    s.locate(frame)
                    s.fitAttack(cappedRate)
                }
                if (tempo != null && audio != null && s.regionLength >= cappedRate * 60 / tempo) {
                    SliceKey("BREAK GRID · $tempo BPM", fg, bg, ready, modifier = Modifier.fillMaxWidth()) {
                        stop()
                        s.breakGrid(audio, frame, tempo)
                    }
                }
            }
            val measuredBars = (tempo ?: 0) * s.frames.toDouble() / (240.0 * cappedRate)
            val loop = if (result != null && result.confidence >= 45 && s.frames <= cappedRate * 45)
                listOf(1, 2, 4, 8).firstOrNull { abs(measuredBars - it) <= .015 * it } else null
            if (loop != null) SliceLabel("EST. LOOP · $loop × 4/4 · $tempo BPM", accent, 10, true)
            val bars = s.frames.toDouble() * s.bpm / (240.0 * cappedRate)
            val loopBars = listOf(1, 2, 4, 8).firstOrNull { kotlin.math.abs(bars - it) <= .025 * it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SliceKey("BPM ÷2", fg, bg, ready && s.bpm >= 60, modifier = Modifier.weight(1f)) {
                    s.checkpoint()
                    s.bpm = (s.bpm + 1) / 2
                }
                SliceLabel("4/4 · ${loopBars ?: "—"} ${if (loopBars == 1) "BAR" else "BARS"}", fg, 10, true)
                SliceKey("BPM ×2", fg, bg, ready && s.bpm <= 150, modifier = Modifier.weight(1f)) {
                    s.checkpoint()
                    s.bpm *= 2
                }
            }
            Adjust("BPM", s.bpm, 30, 300, 1, 120, "") { s.checkpoint(); s.bpm = it }
            if (!s.triplet) Adjust("SWING", s.swing, 50, 75, 1, 50, "%") { s.checkpoint(); s.swing = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (unit in listOf(4, 8, 16, 32)) {
                    SliceKey("1/$unit", fg, bg, ready, modifier = Modifier.weight(1f)) {
                        stop()
                        s.beatGrid(unit, cappedRate, audio)
                    }
                }
                SliceKey("3T", accent, bg, ready, s.triplet, Modifier.weight(.85f)) { s.checkpoint(); s.triplet = !s.triplet }
            }
            val snapLabel = when (s.snapUnit) {
                -1 -> "SNAP ATTACK · GRID FOLLOWS HITS"
                0 -> "SNAP OFF"
                else -> "SNAP 1/${s.snapUnit}"
            }
            SliceKey(snapLabel, accent, bg, ready, s.snapUnit != 0, Modifier.fillMaxWidth()) {
                s.checkpoint()
                s.snapUnit = when (s.snapUnit) { 0 -> -1; -1 -> 8; 8 -> 16; 16 -> 32; else -> 0 }
            }
        }

        // === ANDROID STREAMLINED LAYOUT (!isDesktopPlatform) ===
        if (!isDesktopPlatform) {
            val mobileWaveHeight = when {
                height < 480.dp -> (height * .18f).coerceIn(58.dp, 84.dp)
                wide -> (height * .22f).coerceIn(76.dp, 130.dp)
                height < 680.dp -> (height * .18f).coerceIn(82.dp, 112.dp)
                else -> (height * .22f).coerceIn(96.dp, 180.dp)
            }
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
                        SliceLabel(
                            if (audio == null) "NO SAMPLE"
                            else "${prefix}${audio.durationMs}ms • ${audio.channels}CH",
                            fg, 10
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SliceLabel(if (s.analysing) "…" else "${s.padCount}/16", accent, 10, true)
                        if (ready) {
                            Text("−", color = if (s.zoom > 1) fg else fg.copy(.35f),
                                fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp))
                                    .border(1.dp, fg.copy(if (s.zoom > 1) .4f else .15f), RoundedCornerShape(4.dp))
                                    .clickable(enabled = s.zoom > 1) { s.magnify(false) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp))
                            SliceLabel("×${s.zoom}", fg, 10, true)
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
                    SliceKey(if (s.groupMode) "REV ×${s.group.size}" else "REV", accent, bg,
                        ready && (!s.groupMode || s.group.isNotEmpty()),
                        if (s.groupMode) s.group.isNotEmpty() && s.group.all { it in s.reversedPads } else s.selected in s.reversedPads,
                        Modifier.weight(.9f)) {
                        stop()
                        s.toggleReverse()
                        if (!s.groupMode) listen(s.selected)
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
                        s.endGroup()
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
                        SliceLabel(cursorMs, accent, 10, true)
                    }
                }
            }

            @Composable fun MobileChopPanel(mod: Modifier) {
                Column(mod.then(cardMod), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SliceLabel("GRID", accent, 11, true)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (n in listOf(1, 4, 8, 16)) {
                            SliceKey("$n", fg, bg, ready && s.regionLength >= 64 * n,
                                s.count == n && s.marks == s.grid(n), Modifier.weight(1f)) {
                                stop()
                                s.replaceGrid(s.grid(n))
                            }
                        }
                    }
                    SliceLabel("AUTO DETECT", accent, 11, true)
                    SliceKey("AUTO TRANSIENTS · ${s.sensitivity}%", accent, bg, ready, lit = true,
                        modifier = Modifier.fillMaxWidth()) { detect("ALL") }
                    Adjust("SENS", s.sensitivity, 0, 100, 5, 50, "%") { s.sensitivity = it }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("LOW 25%" to 25, "MED 50%" to 50, "HIGH 80%" to 80).forEach { (lbl, valPct) ->
                            SliceKey(lbl, fg, bg, ready, s.sensitivity == valPct, Modifier.weight(1f)) {
                                s.sensitivity = valPct
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (focus in listOf("KICK", "SNARE", "MULTI", "BREAK")) {
                            SliceKey(focus, accent, bg, ready, modifier = Modifier.weight(1f)) {
                                detect(focus)
                            }
                        }
                    }
                    SliceKey("AUTO ZERO-CROSS", fg, bg, ready && s.count > 0, modifier = Modifier.fillMaxWidth()) {
                        if (audio != null) {
                            stop()
                            val moved = s.snapAllToZeroCross(audio)
                            vm.setStatusMessage(
                                if (moved > 0) "ZERO-CROSS: SNAPPED $moved BOUNDARIES"
                                else "ZERO-CROSS: ALL CUTS ALREADY CLEAN"
                            )
                        }
                    }
                    SliceLevel()
                    SliceLabel("BEAT GRID", accent, 11, true)
                    BeatControls()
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
                            SliceLabel("IMPORT A WAV OR TRY DEMO LOOP", fg.copy(.65f), 11)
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
                                    Box(Modifier.weight(1f)) { SliceLabel(hint, fg.copy(.75f), 10) }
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
                    SliceKey(if (s.groupMode) "REV ×${s.group.size}" else "REV", accent, bg,
                        ready && (!s.groupMode || s.group.isNotEmpty()),
                        if (s.groupMode) s.group.isNotEmpty() && s.group.all { it in s.reversedPads } else s.selected in s.reversedPads,
                        Modifier.weight(.8f)) {
                        stop()
                        s.toggleReverse()
                        if (!s.groupMode) listen(s.selected)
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
                    SliceLabel(if (s.padCount == 16) "$readout   /   MERGE TO FREE A PAD" else readout, accent, 10)
                }
            }
        }

        @Composable fun Deck(mod: Modifier) {
            Column(mod, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val prefix = if (s.full && audio != null && state.importedSampleName.isNotBlank()) {
                        "${state.importedSampleName.take(18)} • "
                    } else ""
                    SliceLabel(if (audio == null) "NO SAMPLE" else
                        "${prefix}${audio.durationMs} ms / ${audio.channels}CH / ${audio.sampleRate / 1000} kHz", fg)
                    SliceLabel(if (s.analysing) "ANALYSING…" else "${s.padCount} / 16   ×${s.zoom}", accent, bold = true)
                }
                SliceWave(s, audio, fg, bg, accent, ready, onImport, vm::loadSlicerDemo, Modifier.fillMaxWidth()
                    .height(waveHeight))
                ErrorBanner()
                if (!desktop) Transport()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SliceKey(if (focused) "EXIT" else "FOCUS", fg, bg, !s.analysing, focused, Modifier.weight(1f)) { s.full = !focused }
                    SliceKey("SWAP", accent, bg, ready, s.swapping, Modifier.weight(1f)) {
                        stop()
                        s.endGroup()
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
                SliceLabel(if (s.swapping) "DRAG A PAD ONTO ANOTHER TO SWAP"
                    else if (s.locating) "TAP OR DRAG TO POSITION  •  CUE THEN CUT"
                    else if (s.count == 0) "IMPORT A SAMPLE OR TRY THE DEMO LOOP"
                    else if (s.padCount == 16) "DRAG MARKERS TO TRIM  •  MERGE TO FREE A PAD"
                    else "DRAG MARKERS TO TRIM  •  DOUBLE TAP TO SPLIT", fg, 10)
            }
        }

        @Composable fun Inspector(mod: Modifier) {
            val pinChrome = wide && desktop && height >= 640.dp
            @Composable fun ChopTools() {
                SliceLabel("01   CHOP    /    GRID", accent, 12, true)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (n in listOf(1, 4, 8, 16)) {
                        SliceKey("$n", fg, bg, ready && s.regionLength >= 64 * n, s.count == n && s.marks == s.grid(n), Modifier.weight(1f)) {
                            stop()
                            s.replaceGrid(s.grid(n))
                        }
                    }
                }
                SliceLabel("NEW GRID RESETS REV & ORDER  /  UNDO", fg, 10)
                BeatControls()
                SliceLabel("FROM IN  /  UP TO 16 STEPS", fg, 10)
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
                SliceKey("AUTO TRANSIENTS · ${s.sensitivity}%", accent, bg, ready, lit = true,
                    modifier = Modifier.fillMaxWidth()) { detect("ALL") }
                Adjust("SENS", s.sensitivity, 0, 100, 5, 50, "%") { s.sensitivity = it }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("LOW 25%" to 25, "MED 50%" to 50, "HIGH 80%" to 80).forEach { (lbl, valPct) ->
                        SliceKey(lbl, fg, bg, ready, s.sensitivity == valPct, Modifier.weight(1f)) {
                            s.sensitivity = valPct
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (focus in listOf("KICK", "SNARE")) {
                        SliceKey(focus, accent, bg, ready, modifier = Modifier.weight(1f)) { detect(focus) }
                    }
                    SliceKey("MULTI", accent, bg, ready, modifier = Modifier.weight(1f)) { detect("MULTI") }
                    SliceKey("BREAK", accent, bg, ready, modifier = Modifier.weight(1f)) { detect("BREAK") }
                }
                SliceKey("AUTO ZERO-CROSS", fg, bg, ready && s.count > 0, modifier = Modifier.fillMaxWidth()) {
                    if (audio != null) {
                        stop()
                        val moved = s.snapAllToZeroCross(audio)
                        vm.setStatusMessage(
                            if (moved > 0) "ZERO-CROSS: SNAPPED $moved BOUNDARIES"
                            else "ZERO-CROSS: ALL CUTS ALREADY CLEAN"
                        )
                    }
                }
            }
            SlicerInspectorFrame(
                modifier = mod,
                pinChrome = pinChrome,
                scrollableWhenUnpinned = wide,
                fg = fg,
                bg = bg,
                accent = accent,
                tr = tr,
                shape = shape,
                header = {
                    if (desktop) {
                        SliceLabel("SLICER STUDIO   /   PAD ${activeSlot.toString().padStart(2, '0')}", fg, 16, true)
                        Row(Modifier.fillMaxWidth().background(tr?.screen ?: bg, shape).padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            SliceLabel(if (audio == null) "NO SAMPLE" else state.importedSampleName.take(22), tr?.signal ?: fg, 12)
                            SliceLabel("${s.padCount}/16   •   ${s.bpm} BPM", tr?.signal ?: fg, 12)
                        }
                        Transport()
                    }
                },
                body = {
                    SliceReadout()
                    if (ready) SliceLabel("SHIFT + ←/→ IN  •  + ALT OUT  •  1 FRAME", fg.copy(.8f), 10)
                    VuMeterRow()
                    SliceLevel()
                    ChopTools()
                },
                footer = {
                    if (focused) Text(state.statusMessage, color = fg, fontSize = 12.sp)
                    SliceLabel("02   SEND    /    FREE BANK", accent, 12, true)
                    if ((0 until s.count).any { s.capped(it, cappedRate) }) {
                        Text("Long slices will be capped at 8 s per pad.", color = accent, fontSize = 12.sp)
                    }
                    SliceKey(if (state.isChoppingSample) "RENDERING…" else "SEND TO PADS",
                        accent, bg, ready && !state.isExporting, true, Modifier.fillMaxWidth()) {
                        render(null)
                    }
                    SliceKey("UNLOAD SAMPLE", fg, bg, ready || (audio != null && s.count < 1), modifier = Modifier.fillMaxWidth()) {
                        vm.dismissSampleChopModal()
                    }
                }
            )
        }
        if (wide) {
            Row(outer, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val deckBase = if (desktop) Modifier.width(deckWidth) else Modifier.weight(1f)
                Deck(if (fitDeck) deckBase.fillMaxHeight() else deckBase.verticalScroll(rememberScrollState()))
                Inspector((if (desktop) Modifier.weight(1f) else Modifier.width(274.dp)).fillMaxHeight())
            }
        } else {
            Column(outer, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Deck(Modifier.fillMaxWidth())
                Inspector(Modifier.fillMaxWidth())
            }
        }
    }
}
