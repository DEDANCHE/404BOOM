package com.dedanche.sp404companion.core.seq

import android.content.Context
import java.util.StringTokenizer
import java.util.concurrent.Executors

/** Project metadata lives separately from the collector's audio. */
internal class SeqProjectStorage(context: Context) {
    private companion object {
        val writer = Executors.newSingleThreadExecutor()
    }

    private val prefs = context.getSharedPreferences("seq_project_v1", Context.MODE_PRIVATE)
    private val pendingPatterns = mutableMapOf<SeqAddress, SeqPattern?>()
    private var writeScheduled = false

    // A recreated session reads after the previous session's already queued edits.
    fun load(): SeqProject = writer.submit<SeqProject>(::readProject).get()

    private fun readProject(): SeqProject {
        val values = prefs.all
        val patterns = mutableMapOf<SeqAddress, SeqPattern>()
        val mix = mutableMapOf<SeqAddress, SeqMix>()
        for (bank in 0 until SEQ_BANKS) for (pad in 0 until SEQ_PADS) {
            val address = SeqAddress(bank, pad)
            (values["pattern_${address.index}"] as? String)?.let(::decodePattern)?.let { patterns[address] = it }
            (values["mix_${address.index}"] as? Int)?.let {
                val current = (it and 512) != 0
                val pan = values["pan_${address.index}"] as? Int ?: 0
                val level = it and 127
                mix[address] = SeqMix(
                    if (current) level else (level.coerceAtMost(100) * 127 + 50) / 100,
                    (it and 128) != 0,
                    (if (current) pan else pan / 2).coerceIn(-50, 50)
                )
            }
        }
        return SeqProject(patterns, mix)
    }

    fun savePattern(address: SeqAddress, pattern: SeqPattern?) {
        synchronized(pendingPatterns) {
            pendingPatterns[address] = pattern
            if (writeScheduled) return
            writeScheduled = true
            writer.execute(::writePendingPatterns)
        }
    }

    private fun writePendingPatterns() {
        while (true) {
            val pending = synchronized(pendingPatterns) {
                if (pendingPatterns.isEmpty()) {
                    writeScheduled = false
                    return
                }
                pendingPatterns.toMap().also { pendingPatterns.clear() }
            }
            val editor = prefs.edit()
            for ((address, pattern) in pending) {
                val key = "pattern_${address.index}"
                if (pattern == null) editor.remove(key) else editor.putString(key, encodePattern(pattern))
            }
            editor.apply()
        }
    }

    fun saveMix(address: SeqAddress, mix: SeqMix) {
        val key = "mix_${address.index}"
        val panKey = "pan_${address.index}"
        val editor = prefs.edit()
        if (mix == SeqMix()) {
            editor.remove(key)
        } else {
            val packed = 512 or mix.level or (if (mix.muted) 128 else 0)
            editor.putInt(key, packed)
        }
        if (mix.pan == 0) editor.remove(panKey) else editor.putInt(panKey, mix.pan)
        editor.apply()
    }

    private fun encodePattern(pattern: SeqPattern): String = buildString {
        append("3|").append(pattern.bpm).append(',').append(pattern.swing).append(',')
        append(pattern.beats).append(',').append(pattern.bars).append(',')
        append(pattern.loopStartBar).append(',').append(pattern.loopBars)
        for (event in pattern.events) {
            append(',').append(event.tick).append(',').append(event.sound.index)
            append(',').append(event.velocity).append(',').append(event.duration)
            append(',').append(event.pitch).append(',').append(event.offset)
            append(',').append(event.shuffleGrid).append(',').append(if (event.gate) 1 else 0)
        }
    }

    private fun decodePattern(encoded: String): SeqPattern? {
        val version3 = encoded.startsWith("3|")
        val version2 = version3 || encoded.startsWith("2|")
        val tokens = StringTokenizer(if (version2) encoded.substring(2) else encoded, ",")
        fun nextInt(): Int? = if (tokens.hasMoreTokens()) tokens.nextToken().toIntOrNull() else null
        val bpm = nextInt()?.takeIf { it in 40..200 } ?: return null
        val swing = nextInt()?.takeIf { it in -50..50 } ?: return null
        val beats = nextInt()?.takeIf { it in 1..7 } ?: return null
        val bars = nextInt()?.takeIf { it in 1..64 } ?: return null
        val loopStart = if (version3) nextInt()?.takeIf { it in 0 until bars } ?: return null else 0
        val loopBars = if (version3) nextInt()?.takeIf { it in 0..bars - loopStart } ?: return null else 0
        if (loopBars == 0 && loopStart != 0) return null
        val pattern = SeqPattern(bpm, swing, beats, bars, loopStartBar = loopStart, loopBars = loopBars)
        val events = ArrayList<SeqEvent>()
        val used = HashSet<SeqEvent>()
        while (tokens.hasMoreTokens()) {
            if (events.size >= SEQ_MAX_EVENTS) return null
            val tick = nextInt()?.takeIf { it in 0 until pattern.lengthTicks && (version2 || it % SEQ_STEP == 0) } ?: return null
            val sound = nextInt()?.takeIf { it in 0 until SEQ_BANKS * SEQ_PADS } ?: return null
            val velocity = nextInt()?.takeIf { it in (if (version2) 0 else 1)..127 } ?: return null
            val duration = nextInt()?.takeIf { it in 1..64 * 7 * SEQ_TICKS_PER_BEAT } ?: return null
            val address = SeqAddress(sound / SEQ_PADS, sound % SEQ_PADS)
            val event = if (version2) {
                val pitch = nextInt()?.takeIf { it in -12..12 } ?: return null
                val offset = nextInt()?.takeIf { it in -215040..215040 } ?: return null
                val grid = nextInt()?.takeIf { it == 0 || it == SEQ_STEP || it == SEQ_STEP * 2 } ?: return null
                val gate = nextInt()?.takeIf { it in 0..1 } ?: return null
                SeqEvent(tick, address, velocity, duration, pitch, offset, grid, gate == 1)
            } else SeqEvent(tick, address, velocity, duration)
            if (!used.add(event)) return null
            events += event
        }
        return pattern.copy(events = events)
    }
}
