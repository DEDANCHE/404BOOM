package com.dedanche.sp404companion.core.seq

import org.junit.Assert.assertEquals
import org.junit.Test

class CoreSequencerSmokeTest {
    @Test
    fun seqMidiInputParserEmitsNoteOnEvents() {
        var count = 0
        var lastVelocity = -1
        var lastTs = -1L
        val parser = SeqMidiInputParser(onNoteOn = { _, velocity, timestampNs ->
            count++
            lastVelocity = velocity
            lastTs = timestampNs
        })
        val msg = byteArrayOf(0x90.toByte(), 36, 100)
        parser.feed(msg, 0, msg.size, 12345L)
        assertEquals(1, count)
        assertEquals(100, lastVelocity)
        assertEquals(12345L, lastTs)
    }
}
