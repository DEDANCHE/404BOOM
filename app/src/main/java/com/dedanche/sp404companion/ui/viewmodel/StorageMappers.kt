package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.storage.StoredPadSlot

internal fun PadSlotUi.toStoredPadSlot(): StoredPadSlot = StoredPadSlot(
    index = index,
    kitPad = kitPad,
    isLocked = isLocked,
    collectorRecovery = collectorRecovery,
    collectorMemoryDeferred = collectorMemoryDeferred
)

internal fun StoredPadSlot.toPadSlotUi(): PadSlotUi = PadSlotUi(
    index = index,
    kitPad = kitPad,
    isLocked = isLocked,
    collectorRecovery = collectorRecovery,
    collectorMemoryDeferred = collectorMemoryDeferred
)

internal fun List<PadSlotUi>.toStoredPadSlots(): List<StoredPadSlot> = map(PadSlotUi::toStoredPadSlot)

internal fun List<StoredPadSlot>.toPadSlotsUi(): List<PadSlotUi> = map(StoredPadSlot::toPadSlotUi)
