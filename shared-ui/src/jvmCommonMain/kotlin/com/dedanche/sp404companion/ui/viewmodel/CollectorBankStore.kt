package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.storage.BatchBankEntry

internal data class CollectorRecallOutcome(
    val state: GeneratorUiState,
    val applied: Boolean,
    val bankIndex: Int = -1
)

internal data class CollectorCleanOutcome(
    val state: GeneratorUiState,
    val clearedBanks: Set<Int>,
    val droppedSnapshotKeys: Set<Int>
)

/**
 * Stateless policy helpers for collector bank `[PADS]` snapshot keys, recall guards,
 * and compaction/snapshot pruning.
 */
internal object CollectorBankStore {
    const val SNAPSHOT_KEY_BASE = 1000

    fun snapshotKeyForBank(bankIndex: Int): Int = SNAPSHOT_KEY_BASE + bankIndex.coerceAtLeast(0)

    fun hasProtectedOrDeferred(pads: List<PadSlotUi>): Boolean =
        pads.any { it.collectorRecovery != null || it.collectorMemoryDeferred }

    fun applyBankRecall(
        original: GeneratorUiState,
        withPendingFlag: GeneratorUiState,
        restored: List<PadSlotUi>,
        slotLabel: String,
        applyCollectorAudio: (GeneratorUiState, List<List<PadSlotUi>>, String) -> GeneratorUiState
    ): CollectorRecallOutcome {
        val banks = withPendingFlag.collectorBanks.toMutableList()
        val idx = withPendingFlag.activeCollectorBankIndex.coerceIn(0, banks.lastIndex.coerceAtLeast(0))
        if (idx !in banks.indices) return CollectorRecallOutcome(original, applied = false)
        if (hasProtectedOrDeferred(banks[idx])) {
            return CollectorRecallOutcome(
                original.copy(statusMessage = "ERR: PROTECTED OR DEFERRED COLLECTOR PAD"),
                applied = false
            )
        }
        banks[idx] = restored
        val candidate = applyCollectorAudio(withPendingFlag, banks, "RECALLED BANK [$slotLabel]")
        if (candidate.collectorBanks === withPendingFlag.collectorBanks) {
            return CollectorRecallOutcome(
                original.copy(statusMessage = candidate.statusMessage),
                applied = false
            )
        }
        return CollectorRecallOutcome(candidate, applied = true, bankIndex = idx)
    }

    fun compactClearedBanks(
        current: GeneratorUiState,
        eligible: Set<Int>,
        statusOverride: String?
    ): CollectorCleanOutcome {
        val originalBanks = current.collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }
        val updatedBanks = originalBanks.mapIndexed { idx, bank ->
            if (idx in eligible) emptyCollectorBank() else bank
        }.toMutableList()

        while (updatedBanks.size > 1 && updatedBanks.last().all { it.isFreeCollectorSlot() }) {
            updatedBanks.removeAt(updatedBanks.lastIndex)
        }

        // Preserve queued BatchBankEntry snapshots (deep-copied PCM) while clearing stale bank index refs.
        val nextQueue: Map<Char, BatchBankEntry> = current.batchQueue.mapValues { (_, entry) ->
            val srcIdx = entry.sourceCollectorBankIndex
            if (srcIdx != null && (srcIdx in eligible || srcIdx > updatedBanks.lastIndex)) {
                entry.copy(sourceCollectorBankIndex = null)
            } else {
                entry
            }
        }.toSortedMap()

        val nextActive = current.activeCollectorBankIndex.coerceIn(0, updatedBanks.lastIndex)
        val droppedSnapshotKeys = buildSet {
            for (idx in eligible) if (idx >= 0) add(snapshotKeyForBank(idx))
            for (idx in (updatedBanks.lastIndex + 1)..originalBanks.lastIndex) add(snapshotKeyForBank(idx))
        }
        val nextDropped = current.lastDroppedCollectorSlots.filterKeys { it !in eligible && it <= updatedBanks.lastIndex }
        val nextState = current.copy(
            collectorBanks = updatedBanks,
            activeCollectorBankIndex = nextActive,
            lastDroppedCollectorSlots = nextDropped,
            batchQueue = nextQueue,
            bankSnapshotTabsA = current.bankSnapshotTabsA - droppedSnapshotKeys,
            bankSnapshotTabsB = current.bankSnapshotTabsB - droppedSnapshotKeys,
            bankSnapshotActiveB = current.bankSnapshotActiveB - droppedSnapshotKeys,
            statusMessage = statusOverride ?: current.statusMessage
        )
        return CollectorCleanOutcome(nextState, eligible, droppedSnapshotKeys)
    }
}
