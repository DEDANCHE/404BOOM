package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dedanche.sp404companion.core.audio.*
import kotlinx.coroutines.*
import kotlin.math.*

internal data class SliceFeature(val family: String, val energy: Double, val bass: Double,
    val air: Double, val duration: Int, val signature: DoubleArray)

internal fun describeSlice(audio: DecodedAudio, a: Int, b: Int, reverse: Boolean): SliceFeature {
    var total = 0.0
    var low = 0.0
    var high = 0.0
    val envelope = DoubleArray(12)
    val size = min(b - a, audio.sampleRate / 4)
    for (channel in 0 until audio.channels) {
        var bass = 0.0
        var mid = 0.0
        for (i in 0 until size) {
            val k = (if (reverse) b - 1 - i else a + i) * audio.channels + channel
            val x = audio.pcmFloat?.getOrNull(k)?.toDouble() ?: (audio.pcmData[k] / 32768.0)
            bass += .028 * (x - bass)
            mid += .44 * (x - mid)
            low += bass * bass
            high += (x - mid) * (x - mid)
            total += x * x
            envelope[i * 12 / size] += x * x
        }
    }
    val norm = total.coerceAtLeast(1e-12)
    for (i in envelope.indices) envelope[i] /= norm
    val family = when {
        total < .000001 * size -> "QUIET"
        low / norm > .42 && high / norm < .09 -> "KICK"
        high / norm > .30 && low / norm < .08 -> "HAT"
        high / norm > .025 && low / norm < .42 -> "SNARE"
        else -> "OTHER"
    }
    return SliceFeature(family, total / (size * audio.channels), low / norm, high / norm, b - a, envelope)
}

internal fun SliceFeature.closeTo(other: SliceFeature): Boolean =
    family != "QUIET" && family == other.family && abs(duration - other.duration) < duration * .10 &&
        abs(bass - other.bass) < .035 && abs(air - other.air) < .035 &&
        signature.indices.sumOf { abs(signature[it] - other.signature[it]) } < .14

internal fun SlicerSession.importCuts(csv: String, rate: Int, applyCuts: Boolean = true) {
    require(csv.length <= 8192)
    val lines = csv.trim().removePrefix("\uFEFF").lines()
    require(lines.size in 2..17 && lines.first().startsWith("pad,source_slice,start_frame,end_frame_exclusive,"))
    val rows = lines.drop(1).map { it.split(',') }
    val ids = (1..rows.size).toList()
    require(rows.all { it.size == 10 && it[4].toInt() == rate && it[5] in listOf("true","false") &&
        it[8].toFloat() == 0f && it[9].toInt() == rate * 8 })
    require(rows.map { it[0].toInt() }.sorted() == ids)
    val grouped = rows.groupBy { it[1].toInt() }.toSortedMap()
    require(grouped.keys.toList() == (1..grouped.size).toList())
    val bySource = grouped.values.map { copies ->
        require(copies.all { it.drop(1) == copies.first().drop(1) })
        copies.first()
    }
    val edges = bySource.map { it[2].toInt() } + bySource.last()[3].toInt()
    require(edges.all { it in 0..frames } && bySource.indices.all {
        edges[it+1] == bySource[it][3].toInt() && edges[it+1] - edges[it] >= 64
    })
    val tempo = rows.map { it[6].toInt() }.distinct().single()
    require(tempo in 30..300)
    val normalize = rows.map { it[7].toBooleanStrict() }.distinct().single()
    if (!applyCuts) return
    val backwards = bySource.indices.filter { bySource[it][5].toBoolean() }.toSet()
    val slots = padded(rows.sortedBy { it[0].toInt() }.map { it[1].toInt()-1 }, bySource.size)
    if (!edit(edges, directions = backwards, nextOrder = slots) &&
        (bpm != tempo || normalizeSlices != normalize)) checkpoint()
    bpm = tempo
    normalizeSlices = normalize
    selected = slots.first()
    cursor = -1
    zoomAnchor = null
    zoom = 1
    focusRevision++
}

@Composable
internal fun SliceTools(s: SlicerSession, audio: DecodedAudio?, ready: Boolean, ink: Color, bg: Color,
                        stop: () -> Unit, report: (String) -> Unit) {
    if (audio == null || s.count == 0) return
    val scope = rememberCoroutineScope()
    if (s.saveConflict || s.saveFailed || s.writeFailed) {
        @Suppress("DEPRECATION")
        val rescue = androidx.compose.ui.platform.LocalClipboardManager.current
        var copied by remember(s.marks, s.order, s.reversedPads, s.bpm, s.normalizeSlices) { mutableStateOf(false) }
        SliceKey(if (copied) "CUTS COPIED" else "COPY CUTS CSV", ink, bg, ready && !s.draggingMarker,
            modifier = Modifier.fillMaxWidth()) {
            runCatching {
                val csv = SampleSlicer.Plan(audio, "EDIT", s.marks, s.reversedPads, s.assigned,
                    MasterColorMode.CLEAN, 1, 0f, s.normalizeSlices).markersCsv(s.bpm)
                rescue.setText(androidx.compose.ui.text.AnnotatedString(csv))
                copied = true
            }.onFailure { report("COPY FAILED") }
        }
    }
    if (s.saveConflict) SliceLabel("SESSION CHANGED · REOPEN SAMPLE", ink, 10, true)
    else if (s.saveFailed) SliceLabel("SESSION UNREADABLE · SAVE PAUSED", ink, 10, true)
    else if (s.writeFailed) SliceKey("SAVE FAILED · RETRY", ink, bg, ready, modifier = Modifier.fillMaxWidth()) {
        s.retryWrite++
    }
    if (s.draggingMarker) return
    SliceKey(if (s.auditionDrag) "SCRUB ON" else "SCRUB OFF", ink, bg, ready, s.auditionDrag,
        Modifier.fillMaxWidth()) { s.auditionDrag = !s.auditionDrag }
    if (s.selected in 0 until s.count) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (edge in 0..1) for (delta in listOf(-1, 1)) {
                val index = s.selected + edge
                val at = s.marks[index]
                val lo = if (index == 0) 0 else s.marks[index - 1] + 64
                val hi = if (index == s.count) s.frames else s.marks[index + 1] - 64
                val name = if (edge == 0) "IN" else "OUT"
                SliceKey(name + if (delta < 0) "−1" else "+1", ink, bg, ready && at + delta in lo..hi,
                    modifier = Modifier.weight(1f)) { stop(); s.nudge(index, delta) }
            }
        }
        SliceLabel("FR  ${s.marks[s.selected]} — ${s.marks[s.selected+1]}", ink, 10)
    }
    val region = s.marks
    val reverse = s.reversedPads
    var measured by remember(audio, region, reverse) { mutableStateOf<List<SliceFeature>?>(null) }
    LaunchedEffect(audio, region, reverse) {
        // Coalesce rapid single-frame nudges before scanning the kit.
        delay(90)
        measured = withContext(Dispatchers.Default) {
            (0 until region.lastIndex).map {
                ensureActive()
                describeSlice(audio, region[it], region[it+1], it in reverse)
            }
        }
    }
    val features = measured ?: return
    val current = features.getOrNull(s.selected) ?: return
    // Scan only the selected source region, independently of the 90 ms classifier.
    var peakText by remember(audio, region, s.selected) { mutableStateOf("") }
    val slice = s.selected
    LaunchedEffect(audio, region, slice) {
        delay(70)
        peakText = withContext(Dispatchers.Default) {
            var peak = 0f
            val high = audio.pcmFloat?.takeIf { it.size == audio.pcmData.size }
            for (j in region[slice] * audio.channels until region[slice + 1] * audio.channels) {
                if ((j and 4095) == 0) ensureActive()
                val value = high?.get(j)?.takeIf { it.isFinite() } ?: (audio.pcmData[j] / 32768f)
                peak = maxOf(peak, abs(value))
            }
            if (peak == 0f) "−∞ dBFS" else "${(20.0 * log10(peak.toDouble())).roundToInt()} dBFS"
        }
    }
    val twin = features.indices.firstOrNull { it != s.selected && current.closeTo(features[it]) }
    val hint = twin?.let { "  ≈ PAD ${s.order.indexOf(it)+1}" }.orEmpty()
    val peakSuffix = if (peakText.isNotEmpty()) "  $peakText" else ""
    SliceLabel("EST. ${current.family}$hint$peakSuffix", ink, 10, true)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (step in listOf(-1,1)) SliceKey(if (step < 0) "PREV" else "NEXT", ink, bg, ready,
            modifier = Modifier.weight(1f)) {
            stop()
            s.selected = (s.selected + step + s.count) % s.count
            s.cursor = s.marks[s.selected]
            s.zoomAnchor = null
            s.focusRevision++
        }
        SliceKey("SORT", ink, bg, ready, modifier = Modifier.weight(1f)) {
            stop()
            val families = listOf("KICK","SNARE","HAT","OTHER","QUIET")
            val sorted = s.assigned.sortedWith(compareBy<Int> { families.indexOf(features[it].family) }
                .thenByDescending { features[it].energy })
            s.edit(s.marks, nextOrder = s.padded(sorted))
        }
    }
    @Suppress("DEPRECATION")
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        SliceKey("TRIM", ink, bg, ready, modifier = Modifier.weight(1f)) {
            stop()
            val first = region.first()
            val last = region.last()
            fun quiet(i: Int) = (0 until audio.channels).all { c ->
                val k = i * audio.channels + c
                abs(audio.pcmFloat?.getOrNull(k) ?: (audio.pcmData[k] / 32768f)) < .001f
            }
            scope.launch {
                val bounds = withContext(Dispatchers.Default) {
                    var a = first
                    var b = last
                    while (a < last && quiet(a)) {
                        if (a % 4096 == 0) ensureActive()
                        a++
                    }
                    while (b > a && quiet(b-1)) {
                        if (b % 4096 == 0) ensureActive()
                        b--
                    }
                    a to b
                }
                if (s.marks != region || s.reversedPads != reverse || s.draggingMarker || s.analysing) return@launch
                if (bounds.second - bounds.first < 64) {
                    report("NO PLAYABLE SIGNAL")
                    return@launch
                }
                val left = maxOf(first, bounds.first - 24)
                val right = minOf(last, bounds.second + 96)
                val cuts = listOf(left) + region.filter { it >= left + 64 && it <= right - 64 } + right
                // Keep the relative pad order and playback direction of surviving slices.
                val survivors = cuts.zipWithNext { a, b ->
                    (0 until region.lastIndex).maxByOrNull { i ->
                        minOf(b, region[i+1]) - maxOf(a, region[i])
                    }!!
                }
                val order = s.assigned.filter { it in survivors }.map { survivors.indexOf(it) }
                val directions = survivors.indices.filter { survivors[it] in s.reversedPads }.toSet()
                val focus = survivors.indexOf(s.selected)
                if (s.edit(cuts, directions = directions, nextOrder = s.padded(order, survivors.size))) {
                    s.selected = focus.coerceAtLeast(0)
                    s.focusRevision++
                }
            }
        }
        SliceKey("PASTE CSV", ink, bg, ready, modifier = Modifier.weight(1.5f)) {
            stop()
            runCatching { s.importCuts(clipboard.getText()?.text.orEmpty(), audio.sampleRate) }
                .onFailure { report("INVALID SLICES.csv / CHECK SOURCE") }
        }
    }
}
