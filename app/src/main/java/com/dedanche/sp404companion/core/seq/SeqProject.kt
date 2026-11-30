package com.dedanche.sp404companion.core.seq

import kotlin.math.roundToInt

internal const val SEQ_BANKS = 10
internal const val SEQ_PADS = 16
internal const val SEQ_TRACKS = SEQ_BANKS * SEQ_PADS
internal const val SEQ_TICKS_PER_BEAT = 480
internal const val SEQ_STEP = SEQ_TICKS_PER_BEAT / 4
internal const val SEQ_MAX_EVENTS = 24_000

internal data class SeqAddress(val bank: Int, val pad: Int) {
    val label: String get() = "${'A' + bank}${(pad + 1).toString().padStart(2, '0')}"
    val index: Int get() = bank * SEQ_PADS + pad
}

internal data class SeqEvent(
    val tick: Int,
    val sound: SeqAddress,
    val velocity: Int,
    val duration: Int,
    val pitch: Int = 0,
    val offset: Int = 0,
    val shuffleGrid: Int = SEQ_STEP,
    val gate: Boolean = duration > SEQ_STEP / 2
)
internal data class SeqTimedEvent(val event: SeqEvent, val start: Int, val end: Int)

internal data class SeqPattern(
    val bpm: Int = 120,
    val swing: Int = 0,
    val beats: Int = 4,
    val bars: Int = 1,
    val events: List<SeqEvent> = emptyList(),
    val loopStartBar: Int = 0,
    val loopBars: Int = 0
) {
    val barTicks: Int get() = beats * SEQ_TICKS_PER_BEAT
    val lengthTicks: Int get() = bars * barTicks
    val stepsPerBar: Int get() = beats * 4
    val playbackBars: Int get() = if (loopBars == 0) bars else loopBars
    val loopStartTick: Int get() = loopStartBar * barTicks
    val loopLengthTicks: Int get() = playbackBars * barTicks

    fun playbackTick(tick: Int, grid: Int = SEQ_STEP): Int {
        if (grid == 0) return tick
        val position = Math.floorMod(tick, grid * 2)
        return tick + (swing * minOf(position, grid * 2 - position) / 100f).roundToInt()
    }

    fun startOf(event: SeqEvent): Int =
        (playbackTick(event.tick, event.shuffleGrid) + event.offset).coerceIn(0, lengthTicks - 1)

    fun moveEvent(event: SeqEvent, position: Int): SeqEvent {
        val moved = position.coerceIn(0, lengthTicks - 1)
        val tick = if (moved / SEQ_STEP == startOf(event) / SEQ_STEP) event.tick else moved
        return event.copy(tick = tick, offset = moved - playbackTick(tick, event.shuffleGrid))
    }

    fun timeline(): List<SeqTimedEvent> = events.groupBy { it.sound }.values.flatMap { track ->
        val ordered = track.filter { it.velocity > 0 }.associateBy(::startOf).entries.sortedBy { it.key }
        ordered.mapIndexed { index, (start, event) ->
            val next = ordered.getOrNull(index + 1)?.key ?: lengthTicks
            SeqTimedEvent(event, start, minOf(start + event.duration, next, lengthTicks))
        }
    }.sortedWith(compareBy(SeqTimedEvent::start, { it.event.sound.index }))

    fun loopTimeline(): List<SeqTimedEvent> {
        val start = loopStartTick
        val end = start + loopLengthTicks
        return timeline().filter { it.start in start until end }.map {
            it.copy(start = it.start - start, end = minOf(it.end, end) - start)
        }
    }

    fun resized(beats: Int, bars: Int): SeqPattern {
        if (beats == this.beats && bars == this.bars) return this
        val newBarTicks = beats * SEQ_TICKS_PER_BEAT
        val resized = events.mapNotNull { event ->
            val bar = event.tick / barTicks
            val inBar = event.tick % barTicks
            if (bar < bars && inBar < newBarTicks) event.copy(tick = bar * newBarTicks + inBar) else null
        }
        val length = loopBars.takeIf { it in 1 until bars } ?: 0
        return copy(beats = beats, bars = bars, events = resized,
            loopStartBar = if (length == 0) 0 else loopStartBar.coerceAtMost(bars - length), loopBars = length)
    }
}

internal enum class SeqQuantize(val label: String, val grid: Int, val shuffled: Boolean = false) {
    OFF("OFF", 0),
    GRID_32("GRID 32", 60),
    GRID_16T("GRID 16.3", 80),
    GRID_16("GRID 16", 120),
    GRID_8T("GRID 8.3", 160),
    GRID_8("GRID 8", 240),
    GRID_4T("GRID 4.3", 320),
    GRID_4("GRID 4", 480),
    SHUFFLE_16("SHUFFLE 16", 120, true),
    SHUFFLE_8("SHUFFLE 8", 240, true);

    fun capture(pattern: SeqPattern, tick: Int, strength: Int, sound: SeqAddress, velocity: Int): SeqEvent {
        val input = SeqEvent(tick, sound, velocity, SEQ_STEP / 2, shuffleGrid = 0)
        if (this == OFF || (!shuffled && strength == 0)) return input
        val lo = pattern.loopStartTick
        val hi = lo + pattern.loopLengthTicks
        val first = lo / grid
        val last = (hi - 1) / grid
        val shuffleGrid = if (shuffled) grid else 0
        val cell = tick / grid
        val candidates = (cell - 1..cell + 1).filter { it in first..last }.map { lo.coerceAtLeast(it * grid) } +
            listOf(last * grid - pattern.loopLengthTicks, hi)
        fun wrap(position: Int): Int = lo + Math.floorMod(position - lo, pattern.loopLengthTicks)
        val nearest = candidates.minBy { kotlin.math.abs(tick - pattern.playbackTick(it, shuffleGrid)) }
        if (shuffled) return input.copy(tick = wrap(nearest), shuffleGrid = grid)
        val corrected = tick + ((nearest - tick) * strength / 100f).roundToInt()
        return input.copy(tick = wrap(corrected))
    }
}

internal data class SeqSubstep(val label: String, val divisions: Int, val mask: Int) {
    fun offsets(): List<Int> = (0 until divisions).filter { mask and (1 shl it) != 0 }
        .map { it * SEQ_STEP / divisions }

    companion object {
        val values = listOf(SeqSubstep("1", 1, 1), SeqSubstep("2", 2, 3)) +
            listOf(7, 1, 2, 4, 5, 3, 6).mapIndexed { index, mask ->
                SeqSubstep("3 ${'a' + index}", 3, mask)
            } +
            listOf(15, 1, 2, 4, 8, 3, 6, 12, 7, 14, 9, 11, 13, 5, 10).mapIndexed { index, mask ->
                SeqSubstep("4 ${'a' + index}", 4, mask)
            }
    }
}

internal data class SeqMix(val level: Int = 127, val muted: Boolean = false, val pan: Int = 0)

internal data class SeqProject(
    val patterns: Map<SeqAddress, SeqPattern> = emptyMap(),
    val mix: Map<SeqAddress, SeqMix> = emptyMap()
) {
    fun levelFor(sound: SeqAddress): Int {
        val settings = mix[sound] ?: SeqMix()
        return if (settings.muted) 0 else settings.level
    }

    fun channelGains(hold: SeqAddress? = null): FloatArray {
        val gains = FloatArray(SEQ_TRACKS * 2) { if (hold == null || it / 2 == hold.index) 1f else 0f }
        for ((address, settings) in mix) {
            val level = if (settings.muted || (hold != null && hold != address)) 0f else settings.level / 127f
            gains[address.index * 2] = level * (1f - maxOf(settings.pan, 0) / 50f)
            gains[address.index * 2 + 1] = level * (1f - maxOf(-settings.pan, 0) / 50f)
        }
        return gains
    }
}
