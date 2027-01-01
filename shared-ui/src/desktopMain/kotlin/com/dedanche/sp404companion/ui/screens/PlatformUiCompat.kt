package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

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
    onBack: (() -> Boolean)?,
    content: @Composable () -> Unit
) {
    val trSurface = LocalTrManagerSurface.current
    Dialog(
        onDismissRequest = {
            if (onBack?.invoke() != true) onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = widthDp.dp)
                .fillMaxHeight(0.90f)
                .heightIn(max = heightDp.dp)
        ) {
            CompositionLocalProvider(LocalTrManagerSurface provides trSurface) {
                content()
            }
        }
    }
}

actual val isDesktopPlatform: Boolean = true

actual object PlatformClock {
    actual fun uptimeMillis(): Long = System.nanoTime() / 1_000_000L
}
