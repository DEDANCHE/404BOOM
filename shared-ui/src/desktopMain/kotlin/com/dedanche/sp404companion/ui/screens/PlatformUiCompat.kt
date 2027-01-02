package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTransferAction
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.DragAndDropTransferable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File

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

private class FileListTransferable(private val files: List<File>) : Transferable {
    override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.javaFileListFlavor)
    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor == DataFlavor.javaFileListFlavor
    override fun getTransferData(flavor: DataFlavor): Any {
        if (!isDataFlavorSupported(flavor)) throw UnsupportedFlavorException(flavor)
        return files
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
actual fun Modifier.platformOutboundWavDrag(
    enabled: Boolean,
    label: String,
    prepareWavFile: () -> String?
): Modifier = platformOutboundFilesDrag(
    enabled = enabled,
    label = label,
    prepareFiles = { prepareWavFile()?.let(::listOf).orEmpty() }
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
actual fun Modifier.platformOutboundFilesDrag(
    enabled: Boolean,
    label: String,
    prepareFiles: () -> List<String>
): Modifier {
    if (!enabled) return this
    return this.dragAndDropSource(
        drawDragDecoration = {}
    ) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // Consume down immediately so parent pad gestures (audition / long-press lock / in-app drag) never fire.
            down.consume()
            val startPos = down.position
            var transferred = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                change.consume()
                if (!transferred && (change.position - startPos).getDistance() >= touchSlop) {
                    transferred = true
                    val files = prepareFiles().map(::File).filter { it.isFile }
                    if (files.isNotEmpty()) {
                        startTransfer(
                            DragAndDropTransferData(
                                transferable = DragAndDropTransferable(FileListTransferable(files)),
                                supportedActions = listOf(DragAndDropTransferAction.Copy),
                                dragDecorationOffset = change.position
                            )
                        )
                    }
                    break
                }
            }
        }
    }
}
