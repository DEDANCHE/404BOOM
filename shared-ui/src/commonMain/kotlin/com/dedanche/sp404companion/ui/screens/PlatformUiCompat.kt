@file:kotlin.jvm.JvmName("PlatformUiCompatCommonKt")

package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlin.math.roundToLong

expect fun Modifier.platformOutboundWavDrag(
    enabled: Boolean,
    label: String,
    prepareWavFile: () -> String?
): Modifier

expect fun Modifier.platformOutboundFilesDrag(
    enabled: Boolean,
    label: String,
    prepareFiles: () -> List<String>
): Modifier

@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)

@Composable
expect fun PlatformPopupWindow(
    title: String,
    onDismiss: () -> Unit,
    widthDp: Int = 640,
    heightDp: Int = 680,
    onBack: (() -> Boolean)? = null,
    content: @Composable () -> Unit
)

expect val isDesktopPlatform: Boolean

expect object PlatformClock {
    fun uptimeMillis(): Long
}

fun formatShortFileSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe < 1024L -> "$safe B"
        safe < 1024L * 1024L -> formatOneDecimal(safe / 1024.0, "KB")
        safe < 1024L * 1024L * 1024L -> formatOneDecimal(safe / (1024.0 * 1024.0), "MB")
        else -> formatOneDecimal(safe / (1024.0 * 1024.0 * 1024.0), "GB")
    }
}

private fun formatOneDecimal(value: Double, unit: String): String {
    val tenths = (value * 10.0).roundToLong()
    val whole = tenths / 10L
    val frac = tenths % 10L
    return "$whole.$frac $unit"
}

fun formatFixed(value: Double, decimals: Int): String {
    if (!value.isFinite()) return "0.0"
    val neg = value < 0.0
    val absVal = if (neg) -value else value
    var scale = 1L
    repeat(decimals) { scale *= 10L }
    val scaled = (absVal * scale).roundToLong()
    val whole = scaled / scale
    val frac = (scaled % scale).toString().padStart(decimals, '0')
    val prefix = if (neg && scaled > 0L) "-" else ""
    return if (decimals <= 0) "$prefix$whole" else "$prefix$whole.$frac"
}
