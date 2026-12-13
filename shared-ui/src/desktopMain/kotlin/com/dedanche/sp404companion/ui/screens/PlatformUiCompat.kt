package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop windows handle back/escape via keyboard handlers rather than Android BackHandler.
}

actual object PlatformClock {
    actual fun uptimeMillis(): Long = System.nanoTime() / 1_000_000L
}
