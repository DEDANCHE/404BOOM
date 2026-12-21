package com.dedanche.sp404companion.desktop

import java.awt.Rectangle
import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopWindowBoundsTest {
    private val main = Rectangle(0, 0, 1366, 728)
    private val left = Rectangle(-1920, 0, 1920, 1040)

    @Test fun disconnectedMonitorFallsBackToVisibleWorkArea() {
        val saved = mapOf("x_dp" to 2500, "y_dp" to 100, "height_dp" to 1080)
        assertEquals(Rectangle(93, 0, 1180, 728), restoreWindowBounds(saved, listOf(main)))
    }

    @Test fun preservesNegativeCoordinatesOnConnectedMonitor() {
        val saved = mapOf("x_dp" to -1600, "y_dp" to 80)
        assertEquals(Rectangle(-1600, 80, 1180, 800), restoreWindowBounds(saved, listOf(main, left)))
    }

    @Test fun clampsBottomRightAndOversizedPreferences() {
        val saved = mapOf("x_dp" to 1320, "y_dp" to 720, "width_dp" to Int.MAX_VALUE, "height_dp" to 0)
        assertEquals(Rectangle(0, 128, 1366, 600), restoreWindowBounds(saved, listOf(main)))
    }
}
