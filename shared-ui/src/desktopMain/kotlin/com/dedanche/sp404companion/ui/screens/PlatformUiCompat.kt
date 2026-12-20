package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState

object DesktopBackDispatcher {
    private val handlers = mutableListOf<() -> Unit>()

    fun register(handler: () -> Unit): () -> Unit {
        synchronized(handlers) {
            handlers += handler
        }
        return {
            synchronized(handlers) {
                handlers.remove(handler)
            }
        }
    }

    val hasOpenHandlers: Boolean
        get() = synchronized(handlers) { handlers.isNotEmpty() }

    fun dispatchBack(): Boolean {
        val target = synchronized(handlers) { handlers.lastOrNull() } ?: return false
        target.invoke()
        return true
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    val currentOnBack by rememberUpdatedState(onBack)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val unregister = DesktopBackDispatcher.register { currentOnBack() }
        onDispose { unregister() }
    }
}

@Composable
actual fun PlatformPopupWindow(
    title: String,
    onDismiss: () -> Unit,
    widthDp: Int,
    heightDp: Int,
    content: @Composable () -> Unit
) {
    val dialogState = rememberDialogState(width = widthDp.dp, height = heightDp.dp)
    val trSurface = LocalTrManagerSurface.current
    DialogWindow(
        onCloseRequest = onDismiss,
        state = dialogState,
        title = title,
        resizable = true,
        onKeyEvent = { event ->
            if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                onDismiss()
                true
            } else {
                false
            }
        }
    ) {
        CompositionLocalProvider(LocalTrManagerSurface provides trSurface) {
            content()
        }
    }
}

actual val isDesktopPlatform: Boolean = true

actual object PlatformClock {
    actual fun uptimeMillis(): Long = System.nanoTime() / 1_000_000L
}
