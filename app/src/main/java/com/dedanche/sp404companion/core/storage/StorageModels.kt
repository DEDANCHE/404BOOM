package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.KitPad

interface PadSlotData {
    val index: Int
    val kitPad: KitPad
    val isLocked: Boolean
}

/**
 * Storage-neutral pad slot shared by persistence, share codecs, and UI state.
 */
data class StoredPadSlot(
    override val index: Int,
    override val kitPad: KitPad,
    override val isLocked: Boolean = false,
    val collectorRecovery: String? = null,
    val collectorMemoryDeferred: Boolean = false
): PadSlotData
