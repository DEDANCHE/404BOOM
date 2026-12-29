package com.dedanche.sp404companion.core.seq

import org.junit.Assert.*
import org.junit.Test

class PerformanceProfileTest {
    @Test fun performanceParserHandlesRunningStatusPressureAndCustomNotes() {
        val events = mutableListOf<List<Int>>()
        val parser = PerformanceMidiInputParser { s, k, v -> events.add(listOf(s, k, v)) }
        val bytes = intArrayOf(0x9f, 22, 55, 23, 0xf8, 66, 23, 0, 0xaf, 23, 98, 0xdf, 99, 67, 0xbf, 4, 125)
            .map { it.toByte() }.toByteArray()
        for (i in bytes.indices) parser.feed(bytes, i, 1)
        assertEquals(
            listOf(
                listOf(159, 22, 55), listOf(159, 23, 66), listOf(175, 23, 98),
                listOf(223, -1, 99), listOf(223, -1, 67), listOf(191, 4, 125)
            ),
            events
        )
    }

    @Test fun mapsAreChannelScopedAndCurvesPreserveVelocityBounds() {
        val profile = PerformanceProfile(pedal=true).bindNote(61,1).bindNote(128+62,1)
        assertNull(profile.pad(0,61))
        assertEquals(1,profile.pad(1,62))
        assertEquals(0,profile.pad(3,36))
        assertNull(profile.fadeMs(0))
        assertEquals(8,profile.fadeMs(127))
        assertTrue(profile.fadeMs(30)!! > profile.fadeMs(60)!!)
        for (curve in StrikeCurve.entries) {
            assertEquals(0,curve.apply(0))
            assertEquals(127,curve.apply(127))
            assertTrue((1..127).all { curve.apply(it) in 1..127 && curve.apply(it) >= curve.apply(it-1) })
        }
    }
}
