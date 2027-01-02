package com.dedanche.sp404companion.ui.screens

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun PlatformPopupWindow(
    title: String,
    onDismiss: () -> Unit,
    widthDp: Int,
    heightDp: Int,
    onBack: (() -> Boolean)?,
    content: @Composable () -> Unit
) {
    val configuration = LocalConfiguration.current
    val popupWidth = minOf(widthDp, (configuration.screenWidthDp * 94) / 100)
    val popupHeight = minOf(heightDp, (configuration.screenHeightDp * 94) / 100)
    Dialog(
        onDismissRequest = { if (onBack?.invoke() != true) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Transparent,
            modifier = Modifier
                .width(popupWidth.dp)
                .height(popupHeight.dp)
                .padding(4.dp)
        ) {
            content()
        }
    }
}

actual val isDesktopPlatform: Boolean = false

actual object PlatformClock {
    actual fun uptimeMillis(): Long = SystemClock.uptimeMillis()
}

actual fun Modifier.platformOutboundWavDrag(
    enabled: Boolean,
    label: String,
    prepareWavFile: () -> String?
): Modifier = this

actual fun Modifier.platformOutboundFilesDrag(
    enabled: Boolean,
    label: String,
    prepareFiles: () -> List<String>
): Modifier = this
