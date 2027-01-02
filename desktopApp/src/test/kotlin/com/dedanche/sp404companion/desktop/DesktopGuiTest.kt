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
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.ui.screens.AsciiPadFace
import com.dedanche.sp404companion.ui.screens.AsciiPadGrid
import com.dedanche.sp404companion.ui.screens.TrManagerSurface
import com.dedanche.sp404companion.ui.screens.cycleDesktopTheme
import com.dedanche.sp404companion.ui.screens.desktopTheme
import com.dedanche.sp404companion.ui.screens.desktopThemes
import com.dedanche.sp404companion.ui.screens.resolveTrButtonStyle
import com.dedanche.sp404companion.ui.screens.restoredDesktopTheme
import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.toKitSaveRequest
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import kotlin.math.roundToInt

class DesktopGuiTest {
    @Test fun themeShortcutWrapsAndReverses() {
        assertEquals(desktopThemes.first(), desktopThemes.last().cycleDesktopTheme(false))
        assertEquals(desktopThemes.last(), desktopThemes.first().cycleDesktopTheme(true))
        assertEquals(AsciiTheme.STUDIO_EMBER, AsciiTheme.PRISM.desktopTheme())
        assertEquals(AsciiTheme.TR8S_MACHINE, AsciiTheme.PRISM.cycleDesktopTheme(false))
        for (theme in desktopThemes) assertEquals(theme, theme.cycleDesktopTheme(false).cycleDesktopTheme(true))
    }

    @Test fun legacyDesktopThemesMigrateOnceToStudioEmber() {
        for (theme in (desktopThemes + AsciiTheme.PRISM)) {
            assertEquals(
                theme.name,
                AsciiTheme.STUDIO_EMBER,
                theme.restoredDesktopTheme(AsciiTheme.CURRENT_DESKTOP_THEME_REVISION - 1)
            )
        }
        for (theme in desktopThemes) {
            assertEquals(
                theme.name,
                theme,
                theme.restoredDesktopTheme(AsciiTheme.CURRENT_DESKTOP_THEME_REVISION)
            )
        }
        assertEquals(AsciiTheme.STUDIO_EMBER, desktopThemes.first())
    }

    @Test fun studioEmberMatchesValidatedTouchPreviewPalette() {
        val theme = AsciiTheme.STUDIO_EMBER
        assertEquals(0xFF0A0B0DL, theme.bgHex)
        assertEquals(0xFF171A1EL, theme.panelHex)
        assertEquals(0xFF1E2227L, theme.panelHighHex)
        assertEquals(0xFFFF704AL, theme.accentHex)
        assertEquals(0xFF73D9A5L, theme.signalHex)
        assertEquals(listOf(0xFFFF7A55L, 0xFFFFBD5BL, 0xFF62D8A3L, 0xFF67C7F5L), theme.padPaletteHex)
    }

    @Test fun desktopThemeRevisionRoundTripsWithSession() {
        val dir = Files.createTempDirectory("404boom-theme").toFile()
        try {
            val storage = LocalKitStorage(dir)
            assertTrue(storage.save(GeneratorUiState(asciiTheme = AsciiTheme.STUDIO_EMBER).toKitSaveRequest()))
            assertEquals(
                AsciiTheme.CURRENT_DESKTOP_THEME_REVISION,
                storage.load()?.desktopThemeRevision
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun trButtonStyleUsesTintedActiveFillOnDarkSurface() {
        fun contrast(a: Color, b: Color): Double {
            val l1 = maxOf(a.luminance(), b.luminance()).toDouble()
            val l2 = minOf(a.luminance(), b.luminance()).toDouble()
            return (l1 + 0.05) / (l2 + 0.05)
        }
        for (t in listOf(AsciiTheme.STUDIO_EMBER, AsciiTheme.TR8S_MACHINE, AsciiTheme.TR6S_MACHINE)) {
            val tr = TrManagerSurface(
                window = Color(t.bgHex), panel = Color(t.panelHex), panelHigh = Color(t.panelHighHex),
                panelLow = Color(t.panelLowHex), header = Color(t.headerHex), control = Color(t.controlHex),
                controlHover = Color(t.controlHoverHex), controlPress = Color(t.controlPressHex),
                border = Color(t.borderHex), text = Color(t.fgHex), muted = Color(t.dimHex),
                accent = Color(t.accentHex), accentHover = Color(t.accentHoverHex),
                accentDark = Color(t.accentDarkHex), signal = Color(t.signalHex), screen = Color(t.screenHex)
            )
            val activeFg = resolveTrButtonStyle(tr, tr.text, tr.window, enabled = true, active = true)
            assertTrue("Active TR button should not be glaring solid white for $t", activeFg.fill.luminance() < 0.35f)
            assertEquals(1.5.dp, activeFg.borderWidth)
            assertEquals(tr.text, activeFg.border)
            assertTrue("WCAG contrast >= 4.5 for active $t", contrast(activeFg.fill, activeFg.content) >= 4.5)

            val primary = resolveTrButtonStyle(tr, tr.accent, tr.window, enabled = true, active = false, primary = true)
            assertTrue("WCAG contrast >= 4.5 for primary $t", contrast(primary.fill, primary.content) >= 4.5)
            assertEquals(tr.accent, primary.border)

            val disabled = resolveTrButtonStyle(tr, tr.accent, tr.window, enabled = false, active = true)
            assertEquals(1.dp, disabled.borderWidth)
            val inactive = resolveTrButtonStyle(tr, tr.accent, tr.window, enabled = true, active = false)
            assertEquals(tr.control, inactive.fill)
            assertEquals(tr.border, inactive.border)
        }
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
