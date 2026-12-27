package com.dedanche.sp404companion.core.seq

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

const val SEQ_BANKS = 10
const val SEQ_PADS = 16
const val SEQ_TRACKS = SEQ_BANKS * SEQ_PADS
const val SEQ_TICKS_PER_BEAT = 480
const val SEQ_STEP = SEQ_TICKS_PER_BEAT / 4
const val SEQ_MAX_EVENTS = 24_000
val SEQ_PLAYBACK_LENGTHS = listOf(1, 2, 4, 8, 16, 32, 64)

data class SeqAddress(val bank: Int, val pad: Int) {
    val label: String get() = "${'A' + bank}${(pad + 1).toString().padStart(2, '0')}"
    val index: Int get() = bank * SEQ_PADS + pad
}

data class SeqEvent(
    val tick: Int,
    val sound: SeqAddress,
    val velocity: Int,
    val duration: Int,
    val pitch: Int = 0,
    val offset: Int = 0,
    val shuffleGrid: Int = SEQ_STEP,
    val gate: Boolean = duration > SEQ_STEP / 2,
    val nativeNote: SeqNativeNote? = null
)
data class SeqNativeNote(val pitchCode: Int, val offVelocity: Int, val flags: Int)
data class SeqTimedEvent(val event: SeqEvent, val start: Int, val end: Int)

data class SeqPattern(
    val bpm: Int = 120,
    val swing: Int = 0,
    val beats: Int = 4,
    val bars: Int = 1,
    val events: List<SeqEvent> = emptyList(),
    val loopStartBar: Int = 0,
    val loopBars: Int = 0,
    val binMeterCode: Int? = null
) {
    val barTicks: Int get() = beats * SEQ_TICKS_PER_BEAT
    val lengthTicks: Int get() = bars * barTicks
    val stepsPerBar: Int get() = beats * 4
    val playbackBars: Int get() = if (loopBars == 0) bars else loopBars
    val loopStartTick: Int get() = loopStartBar * barTicks
    val loopLengthTicks: Int get() = playbackBars * barTicks

    fun wrapLoopTick(tick: Int): Int = loopStartTick + Math.floorMod(tick - loopStartTick, loopLengthTicks)

    fun nearestLoopGridTick(tick: Int, grid: Int, shuffleGrid: Int): Int {
        val end = loopStartTick + loopLengthTicks
        val first = loopStartTick / grid
        val last = (end - 1) / grid
        val cell = tick / grid
        // TAP grids can be finer than the shuffle displacement, so the closest audible hit can be several cells away.
        val radius = 1 + ceil(abs(swing) * shuffleGrid / (100.0 * grid)).toInt()
        val candidates = (maxOf(first, cell - radius)..minOf(last, cell + radius))
            .map { loopStartTick.coerceAtLeast(it * grid) } + listOf(last * grid - loopLengthTicks, end)
        return candidates.minBy { abs(tick - playbackTick(it, shuffleGrid)) }
    }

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
        // A pad has one onset per tick. Keep the strongest articulation after shuffle.
        val ordered = track.filter { it.velocity > 0 }.groupingBy(::startOf)
            .reduce { _, first, next ->
                if (next.velocity > first.velocity || (next.velocity == first.velocity && next.duration > first.duration)) next
                else first
            }.entries.sortedBy { it.key }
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

    fun duplicated(): SeqPattern? {
        if (bars > 32 || events.size > SEQ_MAX_EVENTS / 2) return null
        val doubled = copy(bars = bars * 2)
        fun shifted(event: SeqEvent, shift: Int): SeqEvent {
            val start = startOf(event)
            val tick = event.tick + shift
            val dur = event.duration.coerceAtMost(lengthTicks - start).coerceAtLeast(1)
            return event.copy(tick = tick, offset = start + shift - doubled.playbackTick(tick, event.shuffleGrid),
                duration = dur, gate = event.gate && dur > 1)
        }
        return doubled.copy(events = events.map { shifted(it, 0) } + events.map { shifted(it, lengthTicks) })
    }

    fun cropped(): SeqPattern {
        val first = loopStartBar
        val last = first + playbackBars
        return withoutBars((0 until bars).filterTo(mutableSetOf()) { it !in first until last })
            ?.copy(loopStartBar = 0, loopBars = 0) ?: this
    }

    fun withoutBars(removed: Set<Int>): SeqPattern? {
        val deleted = removed.filter { it in 0 until bars }.sorted()
        if (deleted.isEmpty()) return this
        val keep = bars - deleted.size
        if (keep == 0) return null
        val oldLoopEnd = loopStartBar + playbackBars
        val retainedLoop = playbackBars - deleted.count { it in loopStartBar until oldLoopEnd }
        val retainedStart = loopStartBar - deleted.count { it < loopStartBar }
        val newLength = if (retainedLoop in 1 until keep) retainedLoop else 0
        val layout = copy(bars = keep, events = emptyList(),
            loopStartBar = if (newLength == 0) 0 else retainedStart, loopBars = newLength)

        fun compactTick(tick: Int): Int =
            tick - deleted.sumOf { (tick - it * barTicks).coerceIn(0, barTicks) }

        val retained = events.mapNotNull { event ->
            val start = startOf(event)
            if (start / barTicks in deleted) return@mapNotNull null
            val position = compactTick(start)
            val nominal = compactTick(event.tick).coerceIn(0, layout.lengthTicks - 1)
            val end = compactTick(minOf(start + event.duration, lengthTicks))
            val dur = (end - position).coerceAtLeast(1)
            event.copy(tick = nominal, offset = position - layout.playbackTick(nominal, event.shuffleGrid),
                duration = dur, gate = event.gate && dur > 1)
        }
        return layout.copy(events = retained.distinct())
    }

    fun quantized(sounds: Set<SeqAddress>, start: Int, end: Int, quantize: SeqQuantize, strength: Int): SeqPattern {
        if (quantize == SeqQuantize.OFF || sounds.isEmpty() || start !in 0 until end || end > lengthTicks ||
            (!quantize.shuffled && strength == 0)) return this
        val grid = quantize.grid
        val shuffle = if (quantize.shuffled) strength - 50 else 0
        val first = ((start + grid - 1) / grid) * grid
        val last = ((end - 1) / grid) * grid
        if (first > last) return this
        data class Move(val index: Int, val from: Int, val to: Int)

        val moves = events.mapIndexedNotNull { index, event ->
            val heard = startOf(event)
            if (event.sound !in sounds || heard !in start until end) return@mapIndexedNotNull null
            val base = (heard / grid) * grid
            val target = ((base - grid)..(base + grid) step grid)
                .map { it.coerceIn(first, last) }
                .map { tick -> (tick + if (tick / grid % 2 == 1) grid * shuffle / 100 else 0).coerceIn(start, end - 1) }
                .minBy { kotlin.math.abs(it - heard) }
            val tick = if (quantize.shuffled) target else heard + ((target - heard) * strength / 100f).roundToInt()
            if (tick == heard) null else Move(index, heard, tick)
        }.sortedBy { kotlin.math.abs(it.to - it.from) }
        if (moves.isEmpty()) return this

        val occupied = events.groupingBy { it.sound to startOf(it) }.eachCount().toMutableMap()
        val edited = events.toMutableList()
        for (move in moves) {
            val event = events[move.index]
            val destination = event.sound to move.to
            // Keep the original hit when quantization would merge two attacks on the same pad.
            if (destination in occupied) continue
            val source = event.sound to move.from
            val remaining = occupied.getValue(source) - 1
            if (remaining == 0) occupied.remove(source) else occupied[source] = remaining
            occupied[destination] = 1
            edited[move.index] = event.copy(tick = move.to, offset = 0, shuffleGrid = 0)
        }
        return copy(events = edited)
    }

    fun resized(beats: Int, bars: Int): SeqPattern {
        if (beats == this.beats && bars == this.bars) return this
        val newBarTicks = beats * SEQ_TICKS_PER_BEAT
        val newLengthTicks = newBarTicks * bars
        val resized = events.mapNotNull { event ->
            val bar = event.tick / barTicks
            val inBar = event.tick % barTicks
            if (bar < bars && inBar < newBarTicks) {
                val newTick = bar * newBarTicks + inBar
                val dur = event.duration.coerceAtMost((newLengthTicks - newTick).coerceAtLeast(1))
                event.copy(
                    tick = newTick,
                    duration = dur,
                    gate = event.gate && dur > 1
                )
            } else null
        }
        val length = loopBars.takeIf { it in 1 until bars } ?: 0
        return copy(beats = beats, bars = bars, events = resized,
            binMeterCode = binMeterCode.takeIf { beats == this.beats },
            loopStartBar = if (length == 0) 0 else loopStartBar.coerceAtMost(bars - length), loopBars = length)
    }
}

enum class SeqQuantize(val label: String, val grid: Int, val shuffled: Boolean = false) {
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
        val shuffleGrid = if (shuffled) grid else 0
        val nearest = pattern.nearestLoopGridTick(tick, grid, shuffleGrid)
        if (shuffled) return input.copy(tick = pattern.wrapLoopTick(nearest), shuffleGrid = grid)
        val corrected = tick + ((nearest - tick) * strength / 100f).roundToInt()
        return input.copy(tick = pattern.wrapLoopTick(corrected))
    }
}

data class SeqSubstep(val label: String, val divisions: Int, val mask: Int) {
    fun isActive(index: Int): Boolean = mask and (1 shl index) != 0

    fun offsets(): List<Int> = (0 until divisions).filter(::isActive)
        .map { it * SEQ_STEP / divisions }

    companion object {
        val values = listOf(SeqSubstep("1", 1, 1), SeqSubstep("2", 2, 3)) +
            listOf(7, 1, 2, 4, 5, 3, 6).mapIndexed { index, mask ->
                SeqSubstep("3 ${'a' + index}", 3, mask)
            } +
            listOf(15, 1, 2, 4, 8, 3, 6, 12, 7, 14, 13, 11, 9, 5, 10).mapIndexed { index, mask ->
                SeqSubstep("4 ${'a' + index}", 4, mask)
            }
    }
}

data class SeqMix(val level: Int = 127, val muted: Boolean = false, val pan: Int = 0)

const val SEQ_CHAIN_LIMIT = 16
enum class SeqChainRepeat(val label: String) { ALL("ALL"), CURRENT("CURRENT"), OFF("OFF") }
data class SeqPatternChain(val slots: List<SeqAddress> = emptyList(), val repeat: SeqChainRepeat = SeqChainRepeat.ALL) {
    companion object {
        fun chainOneShot(repeat: SeqChainRepeat): Boolean = repeat == SeqChainRepeat.OFF
        fun chainRepeats(repeat: SeqChainRepeat): Boolean =
            repeat == SeqChainRepeat.ALL || repeat == SeqChainRepeat.CURRENT
    }
}

data class SeqProject(
    val patterns: Map<SeqAddress, SeqPattern> = emptyMap(),
    val mix: Map<SeqAddress, SeqMix> = emptyMap(),
    val protectedBanks: Set<Int> = emptySet(),
    val chains: Map<Int, SeqPatternChain> = emptyMap(),
    val soundBanks: Map<Int, Int> = emptyMap()
) {
    fun collectorBank(bank: Int): Int = soundBanks[bank] ?: bank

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
