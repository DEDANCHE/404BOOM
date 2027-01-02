package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.*
import com.dedanche.sp404companion.core.audio.*
import kotlin.math.*

class SlicerSession(val frames: Int) {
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
    fun snapFrame(audio: DecodedAudio?, frame: Int, first: Int, last: Int, manual: Boolean = true): Int {
        val target = frame.coerceIn(first, last)
        if (audio == null || target == 0 || target == frames) return target
        val radius = if (!manual) audio.sampleRate / 400 else minOf(audio.sampleRate / 400, frames / zoom / 32)
        val lo = maxOf(1, first, target - radius)
        // Keep automatically detected boundaries on or before the transient.
        val hi = minOf(frames - 1, last, if (manual) target + radius else target)
        var best = target
        var bestScore = Float.POSITIVE_INFINITY
        fun sample(index: Int): Float {
            val raw = audio.pcmFloat?.getOrNull(index)
            return if (raw != null && raw.isFinite()) raw else audio.pcmData[index] / 32768f
        }
        for (f in lo..hi) {
            var crossings = 0
            var jump = 0f
            var peak = 0f
            for (c in 0 until audio.channels) {
                val i = f * audio.channels + c
                val a = sample(i - audio.channels)
                val b = sample(i)
                if ((a <= 0f && b >= 0f) || (a >= 0f && b <= 0f)) crossings++
                jump = maxOf(jump, abs(a - b))
                peak = maxOf(peak, abs(a), abs(b))
            }
            // Quiet stereo boundaries can beat a steep crossing in one channel.
            val score = peak + jump * .24f + (audio.channels - crossings) * .018f +
                abs(f - target) * .001f
            if (score < bestScore) {
                best = f
                bestScore = score
            }
        }
        return best
    }

    /** Snap every slice boundary to its nearest low-click zero crossing in one undoable edit. Returns how many boundaries moved. */
    fun snapAllToZeroCross(audio: DecodedAudio): Int {
        if (draggingMarker || analysing || showExport || marks.size < 2) return 0
        if (audio.channels !in 1..2 || audio.sampleRate <= 0) return 0
        val availableFrames = minOf(audio.totalFrames, audio.pcmData.size / audio.channels)
        if (availableFrames <= 2) return 0
        val radius = (audio.sampleRate / 200).coerceAtLeast(1) // ~5 ms search window
        val next = marks.toMutableList()
        var moved = 0
        for (i in next.indices) {
            val cur = next[i]
            val snapped = when (i) {
                0 -> if (cur <= 0) cur else snapZeroCross(
                    audio, cur, maxOf(0, cur - radius), minOf(next[1] - 64, cur + radius), availableFrames
                )
                next.lastIndex -> if (cur >= availableFrames) cur else snapZeroCross(
                    audio, cur, maxOf(next[i - 1] + 64, cur - radius), minOf(availableFrames, cur + radius), availableFrames
                )
                else -> if (cur >= availableFrames) cur else snapZeroCross(
                    audio, cur, maxOf(next[i - 1] + 64, cur - radius), minOf(next[i + 1] - 64, cur + radius), availableFrames
                )
            }
            if (snapped != cur) {
                next[i] = snapped
                moved++
            }
        }
        return if (moved > 0 && edit(next)) moved else 0
    }

    private fun snapZeroCross(audio: DecodedAudio, target: Int, lo: Int, hi: Int, availableFrames: Int): Int {
        if (lo > hi || target <= 0 || target >= availableFrames) return target
        val safeLo = lo.coerceIn(1, (availableFrames - 1).coerceAtLeast(1))
        val safeHi = hi.coerceIn(safeLo, (availableFrames - 1).coerceAtLeast(safeLo))
        val floatPcm = audio.pcmFloat?.takeIf { it.size == audio.pcmData.size }
        val ch = audio.channels
        fun sample(index: Int): Float {
            val raw = floatPcm?.get(index)
            return if (raw != null && raw.isFinite()) raw else audio.pcmData[index] / 32768f
        }
        var best = target.coerceIn(safeLo, safeHi)
        var bestScore = Float.POSITIVE_INFINITY
        for (f in safeLo..safeHi) {
            var crossings = 0
            var jump = 0f
            var peak = 0f
            for (c in 0 until ch) {
                val i = f * ch + c
                val a = sample(i - ch)
                val b = sample(i)
                if ((a <= 0f && b >= 0f) || (a >= 0f && b <= 0f)) crossings++
                jump = maxOf(jump, abs(a - b))
                peak = maxOf(peak, abs(a), abs(b))
            }
            val score = peak + jump * 0.24f + (ch - crossings) * 0.025f + abs(f - target) * 0.0005f
            if (score < bestScore) {
                best = f
                bestScore = score
            }
        }
        return best
    }
    var saveFailed by mutableStateOf(false)
    var saveConflict by mutableStateOf(false)
    var retryWrite by mutableIntStateOf(0)
    var writeFailed by mutableStateOf(false)
    var analysing by mutableStateOf(false)
    var analysisRevision = 0L
    var dragIndex by mutableIntStateOf(-1)
    var auditionDrag by mutableStateOf(false)
    var draggingMarker by mutableStateOf(false)
    /** Adjust only the outgoing boundary. Both channels must agree at the join. */
    fun fitLoopEnd(audio: DecodedAudio): Boolean {
        if (draggingMarker || analysing || showExport || selected !in 0 until count) return false
        val ch = audio.channels
        if (ch !in 1..2 || audio.sampleRate <= 0) return false
        val first = marks[selected]
        val end = marks[selected + 1]
        val length = end - first
        if (length < 128 || end > minOf(audio.totalFrames, audio.pcmData.size / ch) ||
            length > audio.sampleRate * 8) return false
        val radius = minOf(audio.sampleRate / 250, length / 12).coerceAtLeast(1)
        val floatPcm = audio.pcmFloat?.takeIf { it.size == audio.pcmData.size }
        fun sample(f: Int, c: Int): Float {
            val i = f * ch + c
            val x = floatPcm?.get(i)
            return if (x != null && x.isFinite()) x.coerceIn(-1f, 1f) else audio.pcmData[i] / 32768f
        }
        // Compare the 32 samples leading into each boundary when both sides
        // have context. Silence and file-start cuts use the local seam alone.
        val context = minOf(first, 32)
        val preRoll = Array(ch) { c -> FloatArray(context) { sample(first - context + it, c) } }
        fun mismatch(candidate: Int, c: Int): Float {
            if (context < 16) return 0f
            var dot = 0f
            var xx = 0f
            var yy = 0f
            for (j in 0 until context) {
                val x = preRoll[c][j]
                val y = sample(candidate - context + j, c)
                dot += x * y
                xx += x * x
                yy += y * y
            }
            if (minOf(xx, yy) < context * 1e-6f) return 0f
            val correlation = (dot / sqrt(xx * yy)).coerceIn(-1f, 1f)
            return .045f * (1f - correlation) * sqrt(minOf(xx, yy) / context)
        }
        val heads = FloatArray(ch) { sample(first, it) }
        val slopes = FloatArray(ch) { sample(first + 1, it) - heads[it] }
        val headCurves = FloatArray(ch) { sample(first + 2, it) - heads[it] - 2f * slopes[it] }
        var best = end
        var bestCost = Float.POSITIVE_INFINITY
        for (candidate in end downTo end - radius) {
            var worst = 0f
            for (c in 0 until ch) {
                val a = heads[c]
                val b = sample(candidate - 1, c)
                val rise = slopes[c]
                val fall = b - sample(candidate - 2, c)
                val jump = a - b
                // Compare local curvature on either side as well as the two boundary samples.
                val headCurve = headCurves[c]
                val tailCurve = sample(candidate - 3, c) - b + 2f * fall
                worst = maxOf(worst, abs(jump - (rise + fall) * .5f) +
                    .4f * abs(rise - fall) + .1f * abs(jump) + .12f * abs(headCurve - tailCurve) + mismatch(candidate, c))
            }
            val cost = worst + .012f * (end - candidate) / radius
            if (cost < bestCost) {
                best = candidate
                bestCost = cost
            }
        }
        if (best == end) return false
        val updated = marks.toMutableList()
        updated[selected + 1] = best
        return edit(updated)
    }

    /** Shift the same edge of every selected slice as one undoable edit. */
    fun moveGroupEdges(edge: Int, delta: Int): Boolean {
        if (!groupMode || group.isEmpty() || edge !in 0..1 || delta !in -1..1 ||
            draggingMarker || analysing || showExport) return false
        val targets = group
        val next = marks.toMutableList()
        for (slice in targets) {
            if (slice !in 0 until count) return false
            next[slice + edge] += delta
        }
        if (!edit(next)) return false
        groupMode = true
        group = targets
        return true
    }

    fun nudge(index: Int, delta: Int, center: Boolean = true) {
        if (index !in marks.indices || draggingMarker || analysing || showExport) return
        val next = marks.toMutableList()
        next[index] += delta
        if (edit(next) && center) {
            zoomAnchor = next[index] to .5f
            focusRevision++
        }
    }
    var focusRevision by mutableIntStateOf(0)
    var playhead by mutableIntStateOf(-1)
    var cursor by mutableIntStateOf(-1)
    var locating by mutableStateOf(false)
    fun locate(frame: Int) {
        if (count < 1) return
        cursor = frame.coerceIn(marks.first(), marks.last() - 1)
        selected = marks.indexOfLast { it <= cursor }
    }
    fun canCut() = count > 0 && padCount < 16 && cursor >= marks[selected] + 64 && cursor <= marks[selected + 1] - 64
    var selected by mutableIntStateOf(0)
    var groupMode by mutableStateOf(false)
    var group by mutableStateOf<Set<Int>>(emptySet())
    fun endGroup() {
        groupMode = false
        group = emptySet()
    }
    fun selectPad(index: Int) {
        if (index !in 0 until count || !groupMode) return
        group = if (index in group) group - index else group + index
        selected = index
        cursor = -1
    }
    fun fitHeight(audio: DecodedAudio) {
        if (selected !in 0 until count || audio.channels !in 1..2) return
        val a = marks[selected] * audio.channels
        val b = minOf(marks[selected + 1] * audio.channels, audio.pcmData.size)
        val stride = ((b - a) / (8192 * audio.channels)).coerceAtLeast(1) * audio.channels
        var peak = 0
        for (i in a until b step stride) {
            peak = maxOf(peak, abs(audio.pcmData[i].toInt()))
            if (audio.channels == 2 && i + 1 < b) peak = maxOf(peak, abs(audio.pcmData[i + 1].toInt()))
        }
        waveGain = when {
            peak == 0 -> 1
            peak <= 3686 -> 8
            peak <= 7372 -> 4
            peak <= 14745 -> 2
            else -> 1
        }
    }
    var matchPreview by mutableStateOf(false)
    var detectedHits by mutableStateOf<List<Int>>(emptyList())
    fun focusSlice(index: Int) {
        if (index !in 0 until count || draggingMarker || analysing) return
        selected = index
        val width = marks[index + 1] - marks[index]
        val fit = (frames.toLong() * 9 / (10L * width.coerceAtLeast(1))).toInt().coerceIn(1, maxZoom)
        zoom = Integer.highestOneBit(fit)
        cursor = -1
        zoomAnchor = (marks[index] + width / 2) to .5f
        focusRevision++
    }
    var waveGain by mutableIntStateOf(1)
    fun cycleWaveGain() { waveGain = if (waveGain >= 8) 1 else waveGain * 2 }
    var zoom by mutableIntStateOf(1)
    val maxZoom = Integer.highestOneBit(frames.coerceAtLeast(1))
    var zoomAnchor by mutableStateOf<Pair<Int, Float>?>(null)
    fun magnify(inward: Boolean, anchor: Pair<Int, Float>? = null) {
        val next = if (inward) minOf(zoom.toLong() * 2, maxZoom.toLong()).toInt()
            else maxOf(1, zoom / 2)
        if (next != zoom) {
            zoomAnchor = anchor ?: cursor.takeIf { it >= 0 }?.let { it to .5f }
            zoom = next
        }
    }
    var order by mutableStateOf(List(16) { it })
    val padCount get() = order.indexOfFirst { it >= count }.let { if (it < 0) 16 else it }
    val assigned get() = order.take(padCount)
    var preferredSlot by mutableIntStateOf(-1)
    val selectedSlot get() = if (preferredSlot in 0 until padCount && order[preferredSlot] == selected)
        preferredSlot else order.indexOf(selected)
    fun fitAttack(rate: Int) {
        if (selected !in 0 until count || draggingMarker || analysing) return
        val point = cursor.takeIf { it in marks[selected] until marks[selected + 1] } ?: marks[selected]
        zoom = Integer.highestOneBit((frames / (rate / 8).coerceAtLeast(1)).coerceIn(1, maxZoom))
        zoomAnchor = point to .20f
        focusRevision++
    }
    fun padded(sources: List<Int>, slices: Int = count) = (sources + (slices until 16)).take(16)
    fun duplicate() {
        if (selected !in 0 until count || padCount >= 16) return
        if (edit(marks, nextOrder = padded(assigned + selected))) preferredSlot = padCount - 1
    }
    fun dropCopy() {
        val pads = assigned.toMutableList()
        if (pads.count { it == selected } <= 1) return
        pads.removeAt(selectedSlot)
        edit(marks, nextOrder = padded(pads))
    }
    fun shiftGroup(direction: Int) {
        if (!groupMode || group.isEmpty() || direction !in listOf(-1, 1)) return
        val pads = assigned.toMutableList()
        if (pads.isEmpty() || (if (direction < 0) pads.first() else pads.last()) in group) return
        for (i in if (direction < 0) pads.indices else pads.indices.reversed()) {
            if (pads[i] in group) java.util.Collections.swap(pads, i, i + direction)
        }
        edit(marks, nextOrder = padded(pads))
    }
    var full by mutableStateOf(false)
    var swapping by mutableStateOf(false)
    var normalizeSlices by mutableStateOf(true)
    var bpm by mutableIntStateOf(120)
    var triplet by mutableStateOf(false)
    var swing by mutableIntStateOf(50)
    var snapUnit by mutableIntStateOf(0)
    private fun gridStep(unit: Int, rate: Int) =
        rate * 240.0 / bpm / unit * (if (triplet) 2.0 / 3 else 1.0)

    private fun gridOffset(i: Int, step: Double): Int {
        val shift = if (triplet || i % 2 == 0) 0.0 else (swing.coerceIn(50, 75) - 50) / 50.0
        return ((i + shift) * step).roundToInt()
    }
    var spectral by mutableStateOf(true)
    fun swap(a: Int, b: Int) {
        if (a == b || a !in 0 until padCount || b !in 0 until padCount) return
        checkpoint()
        order = order.toMutableList().apply { set(a, order[b]); set(b, order[a]) }
    }
    /** Retain the whole selection, including pickup and release. */
    fun breakGrid(audio: DecodedAudio, firstBeat: Int, tempo: Int) {
        if (count < 1 || regionLength < 128 || tempo !in 30..300 || audio.sampleRate <= 0) return
        val start = marks.first()
        val end = marks.last()
        val beat = audio.sampleRate * 60.0 / tempo
        var step = beat / 4.0
        val cuts = ArrayList<Int>(17)
        while (true) {
            cuts.clear()
            cuts.add(start)
            val index = ceil((start - firstBeat) / step).toInt()
            for (i in index..index + 16) {
                val point = (firstBeat + i * step).roundToInt()
                if (point >= end - 64) break
                if (point - cuts.last() >= maxOf(64, (step * .12).roundToInt())) cuts.add(point)
            }
            if (cuts.size <= 16) break
            step *= 2.0
        }
        cuts.add(end)
        if (cuts.size < 3) return
        for (i in 1 until cuts.lastIndex) {
            val low = cuts[i - 1] + 64
            val high = cuts[i + 1] - 64
            val hit = nearAttack(audio, cuts[i], low, high, grid = true)
            cuts[i] = snapFrame(audio, hit, low, hit, manual = false)
        }
        replaceGrid(cuts.toList())
    }

    fun beatGrid(unit: Int, rate: Int, audio: DecodedAudio? = null) {
        if (marks.size < 2 || unit <= 0 || rate <= 0 || bpm <= 0) return
        val nominal = gridStep(unit, rate)
        val start = marks.first()
        val end = marks.last()
        val follow = snapUnit == -1 && audio != null
        // Distribute small tempo drift across complete beats only in SNAP ATTACK.
        val beats = (end - start) / nominal
        val whole = beats.roundToInt()
        val step = if (follow && whole in 2..16 && (triplet || whole % 2 == 0) &&
            abs(beats - whole) <= minOf(.25, .025 * whole)) (end - start).toDouble() / whole else nominal
        val cuts = mutableListOf(start)
        for (i in 1..16) {
            val frame = start + gridOffset(i, step)
            if (frame >= end || end - frame < 64) break
            if (frame - cuts.last() < 64) return
            cuts.add(frame)
        }
        if (cuts.size < 17 && end - cuts.last() >= 64) cuts.add(end)
        if (follow && audio != null) {
            for (i in 1 until cuts.lastIndex) {
                val lo = cuts[i - 1] + 64
                val hi = cuts[i + 1] - 64
                val onset = nearAttack(audio, cuts[i], lo, hi, grid = true)
                if (onset != cuts[i]) cuts[i] = snapFrame(audio, onset, lo, onset, manual = false)
            }
        }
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
                    val order: List<Int>, val tempo: Int, val normalize: Boolean,
                    val swing: Int, val snapUnit: Int, val triplet: Boolean)
    fun snapshot() = Edit(marks, selected, reversedPads, order, bpm, normalizeSlices, swing, snapUnit, triplet)
    fun checkpoint(before: List<Int> = marks) {
        if (undo.size >= 48) undo.removeAt(0)
        undo.add(snapshot().copy(marks = before))
        redo.clear()
    }
    fun toggleReverse() {
        if (selected !in 0 until count) return
        val targets = if (groupMode) group else setOf(selected)
        if (targets.isEmpty()) return
        val next = reversedPads.toMutableSet()
        for (i in targets) if (i in 0 until count && !next.add(i)) next.remove(i)
        edit(marks, directions = next.toSet())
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
        endGroup()
        cursor = -1
        marks = previous.marks
        order = previous.order
        reversedPads = previous.reversedPads
        bpm = previous.tempo
        normalizeSlices = previous.normalize
        swing = previous.swing
        snapUnit = previous.snapUnit
        triplet = previous.triplet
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
        if (nextOrder.size != 16 || values.size !in 2..17) return false
        val sources = values.lastIndex
        val used = nextOrder.takeWhile { it < sources }
        if (used.toSet() != (0 until sources).toSet() || nextOrder != padded(used, sources)) return false
        if ((values == before && directions == reversedPads && nextOrder == order) ||
            values.first() < 0 || values.last() > frames ||
            values.zipWithNext().any { (a, b) -> b - a < 64 }) return false
        checkpoint(before)
        if (before != values) {
            cursor = -1
            endGroup()
        }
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
            endGroup()
            marks = values
            cursor = -1
            reversedPads = emptySet()
            order = List(16) { it }
        }
        selected = 0
        zoomAnchor = null
        zoom = 1
    }
    fun cutFrame(audio: DecodedAudio?, frame: Int, low: Int, high: Int): Int {
        val target = frame.coerceIn(low, high)
        val attack = if (snapUnit == -1 && audio != null) nearAttack(audio, target, low, high) else target
        return snapFrame(audio, attack, low, if (attack != target) attack else high)
    }

    fun split(frame: Int, audio: DecodedAudio? = null) {
        val at = marks.indexOfFirst { it > frame }
        if (padCount >= 16 || at <= 0 || frame - marks[at - 1] < 64 || marks[at] - frame < 64) return
        val low = marks[at - 1] + 64
        val high = marks[at] - 64
        val cut = cutFrame(audio, frame, low, high)
        // Both children inherit their parent's direction. Later slices keep their sound.
        val next = buildSet<Int> {
            for (i in reversedPads) add(if (i >= at) i + 1 else i)
            if (at - 1 in reversedPads) add(at)
        }
        val moved = assigned.map { if (it >= at) it + 1 else it }.toMutableList()
        moved.add(moved.indexOf(at - 1) + 1, at)
        val nextOrder = padded(moved, count + 1)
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
        val nextOrder = padded(assigned.filter { it != removed }.map { if (it > removed) it - 1 else it }, count - 1)
        if (!edit(marks.toMutableList().apply { removeAt(boundary) }, directions = next, nextOrder = nextOrder)) return
        if (point >= 0) locate(point)
    }
    // Compare adjacent half-millisecond blocks. Never sum opposite-phase channels.
    private fun nearAttack(audio: DecodedAudio, target: Int, low: Int, high: Int, grid: Boolean = false): Int {
        val width = (audio.sampleRate / 2000).coerceAtLeast(1)
        val strengthSetting = sensitivity.coerceIn(0, 100) / 100f
        val reach = (audio.sampleRate * (.005f + .015f * strengthSetting)).roundToInt()
        val radius = if (grid) minOf(reach, (high - low) / 5) else minOf(reach, frames / zoom / 12)
        if (radius < width) return target
        var best = target
        var strength = 0f
        var localPeak = 0f
        if (audio.channels !in 1..2) return target
        val precision = audio.pcmFloat?.takeIf { it.size == audio.pcmData.size }
        var previous = 0f
        val from = maxOf(low, target - radius)
        val end = minOf(high, target + radius, minOf(audio.totalFrames, audio.pcmData.size / audio.channels) - width)
        for (f in from..end step width) {
            var peak = 0f
            for (j in f * audio.channels until (f + width) * audio.channels) {
                val raw = precision?.get(j)
                val sample = if (raw != null && raw.isFinite()) raw else audio.pcmData[j] / 32768f
                peak = maxOf(peak, abs(sample))
            }
            localPeak = maxOf(localPeak, peak)
            val score = (peak - previous * 1.7f) * (1f - .5f * abs(f - target) / radius)
            if (f > from && score > strength) {
                // Refine to the first rising sample in the winning half-millisecond
                // bin. Preserve a small lead but do not cross the marker bounds.
                val gate = maxOf(previous * 1.25f, peak * .16f)
                var onset = f
                while (onset < f + width - 1) {
                    var level = 0f
                    for (c in 0 until audio.channels) {
                        val j = onset * audio.channels + c
                        val x = precision?.get(j)
                        level = maxOf(level, abs(if (x != null && x.isFinite()) x else audio.pcmData[j] / 32768f))
                    }
                    if (level >= gate) break
                    onset++
                }
                best = (onset - width / 4).coerceIn(low, high)
                strength = score
            }
            previous = peak
        }
        val floor = maxOf(.00015f, localPeak * (.12f - .10f * strengthSetting))
        return if (strength > floor) best else target
    }

    fun move(index: Int, frame: Int, audio: DecodedAudio? = null): List<Int> {
        val low = if (index == 0) 0 else marks[index - 1] + 64
        val high = if (index == count) frames else marks[index + 1] - 64
        // Keep the first marker as the origin and the end freely trimmable.
        var target = frame.coerceIn(low, high)
        if (snapUnit > 0 && audio != null && index in 1 until count && bpm > 0) {
            val step = gridStep(snapUnit, audio.sampleRate)
            val origin = marks.first()
            val nearest = ((target - origin) / step).roundToInt()
            var distance = Int.MAX_VALUE
            for (i in maxOf(1, nearest - 1)..(nearest + 1)) {
                val point = origin + gridOffset(i, step)
                val d = abs(point - frame)
                if (point in low..high && d < distance) {
                    target = point
                    distance = d
                }
            }
        }
        val adjusted = if (index in 1 until count) cutFrame(audio, target, low, high)
            else snapFrame(audio, target, low, high)
        if (adjusted == marks[index]) return marks
        return marks.toMutableList().apply { set(index, adjusted) }
    }
}

internal data class CueKey(
    val start: Int, val end: Int, val reverse: Boolean, val normalize: Boolean = true, val match: Boolean = false
)

internal data class CachedCue(val pcm: ShortArray, val channels: Int)

/** Main-thread cache. Store only playable PCM, never the temporary float buffers. */
// Preview-only RMS compensation, limited to +6 dB and the available PCM headroom.
internal fun CachedCue.levelPreview(check: () -> Unit): CachedCue {
    if (pcm.isEmpty()) return this
    var energy = 0.0
    var peak = 0
    for (i in pcm.indices) {
        if ((i and 4095) == 0) check()
        val x = pcm[i].toInt()
        energy += (x * x).toDouble()
        peak = maxOf(peak, abs(x))
    }
    if (peak < 32) return this
    val gain = minOf(3276.8 / sqrt(energy / pcm.size), 32767.0 / peak, 1.995)
    return CachedCue(ShortArray(pcm.size) { i ->
        if ((i and 4095) == 0) check()
        (pcm[i] * gain).roundToInt().coerceIn(-32768, 32767).toShort()
    }, channels)
}

internal class CueCache {
    fun clear() { entries.clear(); samples = 0 }
    private val entries = LinkedHashMap<CueKey, CachedCue>(16, .75f, true)
    private var samples = 0

    operator fun get(key: CueKey) = entries[key]

    fun put(key: CueKey, cue: CachedCue) {
        val runtime = Runtime.getRuntime()
        val free = runtime.maxMemory() - runtime.totalMemory() + runtime.freeMemory()
        if (free < 24L * 1024 * 1024) {
            clear()
            return
        }
        val budget = if (free < 64L * 1024 * 1024) 256 * 1024 else 1024 * 1024
        if (samples > budget) clear()
        if (cue.pcm.isEmpty() || cue.pcm.size > budget) return
        samples -= entries.remove(key)?.pcm?.size ?: 0
        while (entries.size >= 64 || samples + cue.pcm.size > budget) {
            val oldest = entries.entries.iterator()
            samples -= oldest.next().value.pcm.size
            oldest.remove()
        }
        entries[key] = cue
        samples += cue.pcm.size
    }
}
