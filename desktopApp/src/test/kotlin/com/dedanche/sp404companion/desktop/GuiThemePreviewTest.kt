package com.dedanche.sp404companion.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuiThemePreviewTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun previewRendersAtDesktopTouchSizes() {
        listOf(
            1440 to 900,
            1024 to 768,
            800 to 600
        ).forEach { (width, height) ->
            listOf(0, 4, 5).forEach { page ->
                val scene = ImageComposeScene(
                    width = width,
                    height = height,
                    density = Density(1f)
                ) {
                    GuiThemePreviewSurface(initialPage = page)
                }
                try {
                    scene.render().close()
                } finally {
                    scene.close()
                }
            }
        }
    }

    @Test
    fun previewPadsFitAsOneSquareGrid() {
        val gap = 7.dp
        listOf(
            650.dp to 520.dp,
            470.dp to 430.dp,
            340.dp to 410.dp
        ).forEach { (width, height) ->
            val edge = previewSquarePadEdge(width, height, gap)
            assertEquals(edge, minOf((width - gap * 3) / 4, (height - gap * 3) / 4))
            assertTrue(edge > 0.dp)
            assertTrue(edge * 4 + gap * 3 <= width)
            assertTrue(edge * 4 + gap * 3 <= height)
        }
        assertTrue(previewSquarePadEdge(340.dp, 213.dp, 5.dp) >= 44.dp)
    }
}
