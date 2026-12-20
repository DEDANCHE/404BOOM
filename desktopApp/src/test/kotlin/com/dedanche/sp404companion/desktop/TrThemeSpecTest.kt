package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Drift-guard test ensuring [AsciiTheme] Desktop palettes stay 1:1 aligned with
 * `docs/tr_manager_themes.json` (shared with TR6S-TR8S-SAMPLE-KITS-MANAGER).
 */
class TrThemeSpecTest {

    private fun findSpecFile(): File {
        val candidates = listOf(
            File("../docs/tr_manager_themes.json"),
            File("docs/tr_manager_themes.json")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate docs/tr_manager_themes.json from ${File(".").absolutePath}")
    }

    private fun hexToArgb(hex: String): Long {
        val clean = hex.removePrefix("#")
        return 0xFF000000L or clean.toLong(16)
    }

    private fun extractThemeBlock(json: String, themeName: String): String {
        val marker = "\"$themeName\":"
        val start = json.indexOf(marker)
        assertTrue("Missing theme block $themeName", start >= 0)
        val open = json.indexOf('{', start)
        var depth = 0
        for (i in open until json.length) {
            when (json[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return json.substring(open, i + 1)
                }
            }
        }
        error("Unclosed theme block $themeName")
    }

    private fun extractString(block: String, key: String): String {
        val regex = Regex("\"$key\"\\s*:\\s*\"([^\"]+)\"")
        return regex.find(block)?.groupValues?.get(1)
            ?: error("Missing key $key in block: $block")
    }

    @Test
    fun desktopThemesMatchSharedJsonSpecExactly() {
        val json = findSpecFile().readText(Charsets.UTF_8)
        val mapping = listOf(
            "TR-8S Machine" to AsciiTheme.TR8S_MACHINE,
            "TR-6S Machine" to AsciiTheme.TR6S_MACHINE,
            "ASCII Dark" to AsciiTheme.ASCII_DARK
        )
        for ((name, theme) in mapping) {
            val block = extractThemeBlock(json, name)
            assertEquals("$name window", hexToArgb(extractString(block, "window")), theme.bgHex)
            assertEquals("$name panel", hexToArgb(extractString(block, "panel")), theme.panelHex)
            assertEquals("$name panel_high", hexToArgb(extractString(block, "panel_high")), theme.panelHighHex)
            assertEquals("$name panel_low", hexToArgb(extractString(block, "panel_low")), theme.panelLowHex)
            assertEquals("$name header", hexToArgb(extractString(block, "header")), theme.headerHex)
            assertEquals("$name control", hexToArgb(extractString(block, "control")), theme.controlHex)
            assertEquals("$name control_hover", hexToArgb(extractString(block, "control_hover")), theme.controlHoverHex)
            assertEquals("$name control_press", hexToArgb(extractString(block, "control_press")), theme.controlPressHex)
            assertEquals("$name border", hexToArgb(extractString(block, "border")), theme.borderHex)
            assertEquals("$name text", hexToArgb(extractString(block, "text")), theme.fgHex)
            assertEquals("$name muted", hexToArgb(extractString(block, "muted")), theme.dimHex)
            assertEquals("$name accent", hexToArgb(extractString(block, "accent")), theme.accentHex)
            assertEquals("$name accent_hover", hexToArgb(extractString(block, "accent_hover")), theme.accentHoverHex)
            assertEquals("$name accent_dark", hexToArgb(extractString(block, "accent_dark")), theme.accentDarkHex)
            assertEquals("$name signal", hexToArgb(extractString(block, "signal")), theme.signalHex)
            assertEquals("$name screen", hexToArgb(extractString(block, "screen")), theme.screenHex)
        }
    }
}
