package com.dedanche.sp404companion.core.seq

import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.ReggaeSkankPatch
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

    @Test fun touchCurveRespondsToSkankPatchWithAlternatingAccent() {
        val pad = KitPad(0, "CHOP CM", ShortArray(0), skankPatch = ReggaeSkankPatch())
        val a = StrikeCurve.TOUCH.forHit(80, pad, alternate = false)
        val b = StrikeCurve.TOUCH.forHit(80, pad, alternate = true)
        assertTrue(a in 1..127 && b in 1..127)
        assertTrue("Expected alternating accent on skank TOUCH curve ($a vs $b)", a > b)
    }

    @Test fun controllerPresetsMatchConnectedDevicesAndMapMpdChannel10() {
        assertEquals(ControllerMidiPreset.LAUNCHPAD, ControllerMidiPreset.matchDevice(listOf("Novation Launchpad Mini MK3"))?.first)
        assertEquals(ControllerMidiPreset.MPD, ControllerMidiPreset.matchDevice(listOf("Akai MPD218"))?.first)
        assertEquals(ControllerMidiPreset.SP404MK2, ControllerMidiPreset.matchDevice(listOf("Roland SP-404MKII"))?.first)
        assertNull(ControllerMidiPreset.matchDevice(listOf("Roland TR-8S")))
        assertNull(ControllerMidiPreset.matchDevice(listOf("Unknown Generic USB Device")))

        val mpd = ControllerMidiPreset.MPD.buildDefaultProfile()
        assertEquals("mpd", mpd.controllerKey)
        assertEquals("Akai MPD", mpd.name)
        assertEquals(StrikeCurve.FIRM, mpd.curve)
        assertEquals(9, mpd.defaultChannel)
        assertNull(mpd.pad(0, 36))
        assertEquals(0, mpd.pad(9, 36))
        assertEquals(15, mpd.pad(9, 51))
    }
}
