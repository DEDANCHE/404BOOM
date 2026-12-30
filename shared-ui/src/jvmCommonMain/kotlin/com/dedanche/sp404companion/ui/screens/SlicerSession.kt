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
        val hi = minOf(frames - 1, last, target + radius)
        var best = target
        var bestScore = Float.POSITIVE_INFINITY
        fun sample(index: Int) = audio.pcmFloat?.getOrNull(index) ?: (audio.pcmData[index] / 32768f)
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
                abs(f - target) * .001f + if (!manual && f > target) .04f else 0f
            if (score < bestScore) {
                best = f
                bestScore = score
            }
        }
        return best
    }
    var saveFailed by mutableStateOf(false)
    var retryWrite by mutableIntStateOf(0)
    var writeFailed by mutableStateOf(false)
    var analysing by mutableStateOf(false)
    var dragIndex by mutableIntStateOf(-1)
    var auditionDrag by mutableStateOf(false)
    var draggingMarker by mutableStateOf(false)
    fun nudge(index: Int, delta: Int) {
        if (index !in marks.indices || draggingMarker || analysing || showExport) return
        val next = marks.toMutableList()
        next[index] += delta
        if (edit(next)) {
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
    fun canCut() = count in 1..15 && cursor >= marks[selected] + 64 && cursor <= marks[selected + 1] - 64
    var selected by mutableIntStateOf(0)
    var zoom by mutableIntStateOf(1)
    val maxZoom = Integer.highestOneBit((frames / 4).coerceAtLeast(1))
    var zoomAnchor by mutableStateOf<Pair<Int, Float>?>(null)
    fun magnify(inward: Boolean, anchor: Pair<Int, Float>? = null) {
        val next = (if (inward) zoom * 2 else zoom / 2).coerceIn(1, maxZoom)
        if (next != zoom) {
            zoomAnchor = anchor ?: cursor.takeIf { it >= 0 }?.let { it to .5f }
            zoom = next
        }
    }
    var order by mutableStateOf(List(16) { it })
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
        if (a == b || a !in 0 until count || b !in 0 until count) return
        checkpoint()
        order = order.toMutableList().apply { set(a, order[b]); set(b, order[a]) }
    }
    fun beatGrid(unit: Int, rate: Int) {
        if (marks.size < 2 || unit <= 0 || rate <= 0 || bpm <= 0) return
        val step = gridStep(unit, rate)
        val start = marks.first()
        val end = frames
        val cuts = mutableListOf(start)
        for (i in 1..16) {
            val frame = start + gridOffset(i, step)
            if (frame >= end || end - frame < 64) break
            if (frame - cuts.last() < 64) return
            cuts.add(frame)
        }
        if (cuts.size < 17 && end - cuts.last() >= 64) cuts.add(end)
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
    // Compare adjacent half-millisecond blocks. Never sum opposite-phase channels.
    private fun nearAttack(audio: DecodedAudio, target: Int, low: Int, high: Int): Int {
        val width = (audio.sampleRate / 2000).coerceAtLeast(1)
        val radius = minOf(audio.sampleRate / 80, frames / zoom / 12)
        if (radius < width) return target
        var best = target
        var strength = .012f
        var previous = 0f
        val from = maxOf(low, target - radius)
        val end = minOf(high, target + radius, audio.totalFrames - width)
        for (f in from..end step width) {
            var peak = 0f
            for (j in f * audio.channels until (f + width) * audio.channels) {
                peak = maxOf(peak, abs(audio.pcmData[j].toInt()) / 32768f)
            }
            val score = (peak - previous * 1.7f) * (1f - .5f * abs(f - target) / radius)
            if (f > from && score > strength) {
                best = f - width
                strength = score
            }
            previous = peak
        }
        return best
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
        val attack = if (snapUnit == -1 && audio != null && index in 1 until count)
            nearAttack(audio, target, low, high) else target
        val adjusted = snapFrame(audio, attack, low, if (attack != target) attack else high)
        if (adjusted == marks[index]) return marks
        return marks.toMutableList().apply { set(index, adjusted) }
    }
}

internal data class CueKey(
    val start: Int, val end: Int, val reverse: Boolean, val normalize: Boolean = true
)

internal data class CachedCue(val pcm: ShortArray, val channels: Int)

/** Main-thread cache. Store only playable PCM, never the temporary float buffers. */
internal class CueCache {
    private val entries = LinkedHashMap<CueKey, CachedCue>(16, .75f, true)
    private var samples = 0

    operator fun get(key: CueKey) = entries[key]

    fun put(key: CueKey, cue: CachedCue) {
        val budget = 1024 * 1024 // 2 MiB of PCM16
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
