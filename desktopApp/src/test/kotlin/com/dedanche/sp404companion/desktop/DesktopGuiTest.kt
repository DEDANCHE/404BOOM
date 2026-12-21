package com.dedanche.sp404companion.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import com.dedanche.sp404companion.ui.screens.AsciiPadFace
import com.dedanche.sp404companion.ui.screens.AsciiPadGrid
import com.dedanche.sp404companion.ui.screens.cycleDesktopTheme
import com.dedanche.sp404companion.ui.screens.desktopThemes
import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class DesktopGuiTest {
    @Test fun themeShortcutWrapsAndReverses() {
        assertEquals(desktopThemes.first(), desktopThemes.last().cycleDesktopTheme(false))
        assertEquals(desktopThemes.last(), desktopThemes.first().cycleDesktopTheme(true))
        assertEquals(AsciiTheme.TR6S_MACHINE, AsciiTheme.PRISM.cycleDesktopTheme(false))
        for (theme in desktopThemes) assertEquals(theme, theme.cycleDesktopTheme(false).cycleDesktopTheme(true))
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun rendersAllPadsAcrossWindowSizesAndDensities() {
        for ((width, height) in listOf(800 to 600, 800 to 980, 1180 to 800, 960 to 516)) {
            for (scale in listOf(1f, 1.25f, 1.5f, 2f)) {
                // Approximate the space left by the window frame, toolbar and collector strip.
                val w = ((width - 40) * 0.54f * scale).roundToInt()
                val h = ((height - 240) * scale).roundToInt()
                val cells = mutableMapOf<Int, Rect>()
                val scene = ImageComposeScene(width = w, height = h, density = Density(scale)) {
                    AsciiPadGrid(Modifier.fillMaxSize(), isLandscape = true) { index, modifier, compact ->
                        AsciiPadFace(
                            modifier.onGloballyPositioned { cells[index] = it.boundsInRoot() },
                            number = (index + 1).toString(), label = "SNARE DRUM", marker = "[ ]",
                            padPrimary = Color.Cyan, themeFg = Color.White, bg = Color.Black, dim = Color.Gray,
                            isPrism = false, compact = compact, empty = false, selected = false,
                            editing = index == 0, lit = false, onMutatePad = {}, onRerollPad = {}, input = Modifier
                        )
                    }
                }
                try {
                    scene.render().close()
                    assertEquals(16, cells.size)
                    val first = cells.getValue(0)
                    val last = cells.getValue(15)
                    assertEquals(first.top, h - last.bottom, 1f)
                    assertEquals(first.left, w - last.right, 1f)
                    assertTrue(first.top <= 2f || first.left <= 2f)
                    for ((i, rect) in cells) {
                        assertEquals(rect.width, rect.height, 0f)
                        assertEquals(first.width, rect.width, 0f)
                        assertTrue("$width x $height @ $scale, pad $i", rect.width > 60 * scale && rect.height > 60 * scale)
                        assertTrue(cells.none { (j, other) -> j != i && rect.overlaps(other) })
                    }
                } finally {
                    scene.close()
                }
            }
        }
    }
}
