@file:kotlin.jvm.JvmName("PlatformUiCompatCommonKt")

package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.Composable
import kotlin.math.roundToLong

@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)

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
