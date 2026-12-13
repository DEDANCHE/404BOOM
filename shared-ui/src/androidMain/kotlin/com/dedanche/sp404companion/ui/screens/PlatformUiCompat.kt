package com.dedanche.sp404companion.ui.screens

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

actual object PlatformClock {
    actual fun uptimeMillis(): Long = SystemClock.uptimeMillis()
}
