package com.dedanche.sp404companion.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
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
            val scene = ImageComposeScene(
                width = width,
                height = height,
                density = Density(1f)
            ) {
                GuiThemePreviewSurface()
            }
            try {
                scene.render().close()
            } finally {
                scene.close()
            }
        }
    }
}
