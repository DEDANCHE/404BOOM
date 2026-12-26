package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel

class GeneratorDragController(
    private val viewModel: RandomPadGeneratorViewModel,
    private val haptics: () -> HapticFeedback,
    private val hapticsEnabled: () -> Boolean,
    private val dropInflatePx: Float
) {
    var containerPosInRoot by mutableStateOf(Offset.Zero)
    var containerWidthPx by mutableIntStateOf(0)
    var sp404DropBounds by mutableStateOf<Rect?>(null)
    var tr6sDropBounds by mutableStateOf<Rect?>(null)
    var tr8sDropBounds by mutableStateOf<Rect?>(null)
    var activeDrag by mutableStateOf<PadDragState?>(null)
    var dragRootPos by mutableStateOf(Offset.Zero)

    val hoveredDropTarget by derivedStateOf {
        if (activeDrag != null) resolveDropTarget(dragRootPos) else null
    }

    fun onMove(padIndex: Int, pointerId: Long, label: String, rootPos: Offset) {
        val current = activeDrag
        if (current == null) {
            dragRootPos = rootPos
            activeDrag = PadDragState(padIndex, pointerId, label, rootPos)
        } else if (current.padIndex == padIndex && current.pointerId == pointerId) {
            dragRootPos = rootPos
        }
    }

    fun onEnd(padIndex: Int, pointerId: Long, rootPos: Offset) {
        val current = activeDrag
        if (current == null || current.padIndex != padIndex || current.pointerId != pointerId) return
        val target = resolveDropTarget(rootPos)
        activeDrag = null
        if (target == null) return
        if (hapticsEnabled()) haptics().performHapticFeedback(HapticFeedbackType.LongPress)
        when (target) {
            DropZoneTarget.SP404MK2 -> viewModel.dropPadToCollector(padIndex)
            DropZoneTarget.TR_6S -> viewModel.dropPadToTrXs(padIndex, MachineType.TR_6S)
            DropZoneTarget.TR_8S -> viewModel.dropPadToTrXs(padIndex, MachineType.TR_8S)
        }
    }

    fun onCancel(padIndex: Int, pointerId: Long) {
        val current = activeDrag
        if (current != null && current.padIndex == padIndex && current.pointerId == pointerId) {
            activeDrag = null
        }
    }

    private fun Rect.containsVerticalSlack(pos: Offset): Boolean =
        pos.x in left..right && pos.y in (top - dropInflatePx)..(bottom + dropInflatePx)

    private fun resolveDropTarget(pos: Offset): DropZoneTarget? = when {
        sp404DropBounds?.contains(pos) == true -> DropZoneTarget.SP404MK2
        tr6sDropBounds?.contains(pos) == true -> DropZoneTarget.TR_6S
        tr8sDropBounds?.contains(pos) == true -> DropZoneTarget.TR_8S
        sp404DropBounds?.containsVerticalSlack(pos) == true -> DropZoneTarget.SP404MK2
        tr6sDropBounds?.containsVerticalSlack(pos) == true -> DropZoneTarget.TR_6S
        tr8sDropBounds?.containsVerticalSlack(pos) == true -> DropZoneTarget.TR_8S
        else -> null
    }
}

@Composable
fun rememberGeneratorDragController(
    viewModel: RandomPadGeneratorViewModel,
    haptics: HapticFeedback,
    hapticsEnabled: Boolean,
    density: Density
): GeneratorDragController {
    val latestHaptics by rememberUpdatedState(haptics)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val dropInflatePx = with(density) { 10.dp.toPx() }
    return remember(viewModel, dropInflatePx) {
        GeneratorDragController(
            viewModel = viewModel,
            haptics = { latestHaptics },
            hapticsEnabled = { latestHapticsEnabled },
            dropInflatePx = dropInflatePx
        )
    }
}
