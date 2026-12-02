package com.dedanche.sp404companion.core.seq

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** File-level SP-404MKII pad patterns, using the captured PTN record layout.
 * Reference: https://github.com/TuscanPL/SparkyMK2/blob/main/docs/re/04-patterns.md
 */
internal object SeqPatternBin {
    private const val RECORD = 8
    private const val PAD_FIRST = 0x2f
    private const val PADS_PER_GROUP = 5 * SEQ_PADS
    private const val REST = 0x80
    private const val END = 0x8c
    private const val BASE_PITCH = 0x8d
    private const val MAX_GATE_TICKS = 0x10000
    internal const val MAX_BYTES = (SEQ_MAX_EVENTS + 1024) * RECORD

    fun read(input: InputStream, bpm: Int): SeqPattern {
        val bytes = ByteArrayOutputStream()
        val block = ByteArray(4096)
        while (true) {
            val size = input.read(block)
            if (size < 0) break
            require(bytes.size() + size <= MAX_BYTES) { "BIN FILE TOO LARGE" }
            bytes.write(block, 0, size)
        }
        return decode(bytes.toByteArray(), bpm)
    }

    internal fun decode(bytes: ByteArray, bpm: Int): SeqPattern {
        require(bytes.size >= 2 * RECORD && bytes.size % RECORD == 0) { "INVALID MKII BIN LENGTH" }
        fun byte(index: Int): Int = bytes[index].toInt() and 255
        val footer = bytes.size - RECORD
        val bars = byte(footer)
        val meter = byte(footer + 4)
        require(bars in 1..64 && byte(footer + 7) == 1 &&
            (1..3).all { byte(footer + it) == 0 }) { "UNSUPPORTED MKII BIN TRAILER" }
        val loopCode = byte(footer + 5)
        val loopStart = loopCode and 0x7f
        val loopEnd = byte(footer + 6)
        require((loopCode and 0x80) != 0 && loopEnd in (loopStart + 1)..bars) { "INVALID BIN LOOP RANGE" }
        require(byte(footer - RECORD + 1) == END) { "MKII BIN END RECORD MISSING" }
        require((0 until RECORD).all { it == 1 || byte(footer - RECORD + it) == 0 }) {
            "UNSUPPORTED MKII BIN END RECORD"
        }

        // Firmware captures can use different meter codes for the same actual bar length.
        val recordedTicks = (0 until footer - RECORD step RECORD).sumOf(::byte)
        val quarterNotes = bars * SEQ_TICKS_PER_BEAT
        require(recordedTicks % quarterNotes == 0 && recordedTicks / quarterNotes in 1..7) { "INVALID BIN BAR TIMING" }
        val layout = SeqPattern(bpm = bpm.coerceIn(40, 200), beats = recordedTicks / quarterNotes, bars = bars,
            loopStartBar = loopStart, loopBars = if (loopStart == 0 && loopEnd == bars) 0 else loopEnd - loopStart,
            binMeterCode = meter)
        val events = ArrayList<SeqEvent>()
        var tick = 0
        for (index in 0 until footer - RECORD step RECORD) {
            val type = byte(index + 1)
            if (type != REST) {
                require(type in PAD_FIRST until PAD_FIRST + PADS_PER_GROUP) { "BIN CONTROL OR MOTION EVENT IS UNSUPPORTED" }
                val bankCode = byte(index + 2)
                val pitchCode = byte(index + 3)
                val pitch = if (pitchCode == 0) 0 else pitchCode - BASE_PITCH
                val velocity = byte(index + 4)
                val release = byte(index + 5)
                require((bankCode and 15) in 0..1 && velocity <= 127 && release <= 127) { "INVALID MKII PAD EVENT" }
                require(pitch in -12..12) { "BIN CHROMATIC NOTE IS UNSUPPORTED" }
                val pad = (bankCode and 15) * PADS_PER_GROUP + type - PAD_FIRST
                val gateEnd = byte(index + 6) or (byte(index + 7) shl 8)
                require(tick < layout.lengthTicks && events.size < SEQ_MAX_EVENTS) { "BIN NOTE OUTSIDE PATTERN LIMITS" }
                events += SeqEvent(tick, SeqAddress(pad / SEQ_PADS, pad % SEQ_PADS), velocity,
                    gateEnd + 1, pitch = pitch, shuffleGrid = 0, gate = gateEnd != 0,
                    nativeNote = SeqNativeNote(pitchCode, release, bankCode and 0xf0))
            }
            tick += byte(index)
            require(tick <= layout.lengthTicks) { "BIN TIMING EXCEEDS PATTERN LENGTH" }
        }
        require(tick == layout.lengthTicks) { "BIN TIMING DIFFERS FROM TRAILER" }
        require(events.toSet().size == events.size) { "BIN CONTAINS IDENTICAL PAD EVENTS" }
        return layout.copy(events = events)
    }

    fun encode(pattern: SeqPattern): ByteArray {
        require(pattern.bars in 1..64) { "BIN PATTERN LENGTH OUT OF RANGE" }
        require(pattern.loopStartBar in 0 until pattern.bars) { "BIN LOOP START OUT OF RANGE" }
        if (pattern.loopBars == 0) require(pattern.loopStartBar == 0) { "BIN LOOP LENGTH OUT OF RANGE" }
        require(pattern.playbackBars in 1..(pattern.bars - pattern.loopStartBar)) { "BIN LOOP LENGTH OUT OF RANGE" }
        require(pattern.events.size < SEQ_MAX_EVENTS) { "BIN TOO MANY EVENTS" }
        require(pattern.events.toSet().size == pattern.events.size) { "BIN CONTAINS IDENTICAL PAD EVENTS" }
        val meter = pattern.binMeterCode ?: when (pattern.beats) {
            3 -> 1
            4 -> 0
            else -> throw IllegalArgumentException("BIN METER UNVERIFIED · USE MIDI")
        }
        val bytes = ByteArrayOutputStream()
        var pending: ByteArray? = null
        var cursor = 0

        fun advance(to: Int) {
            var delay = to - cursor
            pending?.let {
                val delta = minOf(delay, 255)
                it[0] = delta.toByte()
                bytes.write(it)
                delay -= delta
            }
            while (delay > 0) {
                val delta = minOf(delay, 255)
                bytes.write(byteArrayOf(delta.toByte(), REST.toByte(), 0, 0, 0, 0, 0, 0))
                delay -= delta
            }
            pending = null
            cursor = to
        }

        for (event in pattern.events.sortedBy(pattern::startOf)) {
            require(
                event.pitch in -12..12 &&
                    event.duration in 1..MAX_GATE_TICKS &&
                    event.velocity in 0..127 &&
                    event.sound.bank in 0 until SEQ_BANKS &&
                    event.sound.pad in 0 until SEQ_PADS
            ) { "BIN NOTE OUT OF RANGE" }
            advance(pattern.startOf(event))
            val native = event.nativeNote
            val pad = event.sound.index
            // Zero is a free trigger. A held note stores its final tick relative to the onset.
            require(!event.gate || event.duration > 1) { "BIN HOLD REQUIRES AT LEAST TWO TICKS" }
            val gateEnd = if (event.gate) event.duration - 1 else 0
            val pitchCode = if (event.pitch == 0 && (native == null || native.pitchCode == 0)) 0 else BASE_PITCH + event.pitch
            pending = byteArrayOf(0, (PAD_FIRST + pad % PADS_PER_GROUP).toByte(),
                ((native?.flags ?: 0) or (pad / PADS_PER_GROUP)).toByte(), pitchCode.toByte(),
                event.velocity.toByte(), (native?.offVelocity ?: 64).toByte(), gateEnd.toByte(), (gateEnd shr 8).toByte())
        }
        advance(pattern.lengthTicks)
        bytes.write(byteArrayOf(0, END.toByte(), 0, 0, 0, 0, 0, 0))
        val loopStart = (0x80 or pattern.loopStartBar).toByte()
        val loopEnd = (pattern.loopStartBar + pattern.playbackBars).toByte()
        bytes.write(byteArrayOf(pattern.bars.toByte(), 0, 0, 0, meter.toByte(), loopStart, loopEnd, 1))
        return bytes.toByteArray()
    }
}
