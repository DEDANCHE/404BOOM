package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.KitPad
import java.util.Locale

data class PadHistoryKeys(
    val undoKeys: Set<PadUndoKey>,
    val redoKeys: Set<PadUndoKey>,
    val abKeys: Set<PadUndoKey>
)

data class AbTogglePlan(
    val key: PadUndoKey,
    val targetPad: KitPad,
    val message: String,
    val abKeys: Set<PadUndoKey>,
    val previousAbEntry: KitPad?
)

data class UndoPlan(
    val key: PadUndoKey,
    val targetPad: KitPad,
    val previousOriginal: KitPad?,
    val previousAbEntry: KitPad?,
    val keys: PadHistoryKeys
)

data class RedoPlan(
    val key: PadUndoKey,
    val targetPad: KitPad,
    val keys: PadHistoryKeys,
    val addedOriginal: Boolean = false,
    val previousAbEntry: KitPad? = null
)

/**
 * Single thread-safe owner for per-pad Undo/Redo/A-B stacks and whole-bank A/B snapshots.
 * Always normalizes [PadUndoKey.collectorBankIndex] to `-1` for non-collector tabs.
 */
class PadHistoryStore(private val maxUndoDepth: Int = 10) {
    private val lock = Any()
    private val padUndoOriginals = HashMap<PadUndoKey, KitPad>()
    private val padUndoStacks = HashMap<PadUndoKey, ArrayDeque<KitPad>>()
    private val padRedoStacks = HashMap<PadUndoKey, ArrayDeque<KitPad>>()
    private val padAbEdited = HashMap<PadUndoKey, KitPad>()
    private val bankSnapshots = HashMap<Int, Pair<List<PadSlotUi>?, List<PadSlotUi>?>>()
    private val bankAbShowingB = HashMap<Int, Boolean>()

    fun normalizeKey(tab: Int, collectorBankIdx: Int, padIdx: Int): PadUndoKey {
        val bank = if (tab == EngineTab.COLLECTOR_TAB_ID) collectorBankIdx else -1
        return PadUndoKey(tab, bank, padIdx)
    }

    private fun keysLocked(): PadHistoryKeys = PadHistoryKeys(
        undoKeys = (padUndoOriginals.keys + padUndoStacks.keys).toSet(),
        redoKeys = padRedoStacks.keys.toSet(),
        abKeys = padAbEdited.keys.toSet()
    )

    fun clearForTab(
        tab: Int,
        collectorBankIdx: Int? = null,
        padIdx: Int? = null,
        replaced: Set<Int>? = null
    ): PadHistoryKeys? {
        val matches: (PadUndoKey) -> Boolean = { k ->
            k.tab == tab &&
                (collectorBankIdx == null || k.collectorBankIndex == collectorBankIdx) &&
                (padIdx == null || k.padIndex == padIdx) &&
                (replaced == null || k.padIndex in replaced)
        }
        return synchronized(lock) {
            val removedOrig = padUndoOriginals.keys.removeAll(matches)
            val removedStack = padUndoStacks.keys.removeAll(matches)
            val removedRedo = padRedoStacks.keys.removeAll(matches)
            val removedAb = padAbEdited.keys.removeAll(matches)
            if (removedOrig || removedStack || removedRedo || removedAb) keysLocked() else null
        }
    }

    fun recordEdit(tab: Int, collectorBankIdx: Int, padIdx: Int, previousPad: KitPad): PadHistoryKeys {
        val key = normalizeKey(tab, collectorBankIdx, padIdx)
        return synchronized(lock) {
            val copy = previousPad.deepCopyAudio()
            if (key !in padUndoOriginals) {
                padUndoOriginals[key] = copy
            }
            val stack = padUndoStacks.getOrPut(key) { ArrayDeque() }
            if (stack.size >= maxUndoDepth) stack.removeFirst()
            stack.addLast(copy)
            padRedoStacks.remove(key)
            padAbEdited.remove(key)
            keysLocked()
        }
    }

    /** Newest first. Share immutable history entries without copying audio under the lock. */
    internal fun comparisonHistory(key: PadUndoKey): List<KitPad> = synchronized(lock) {
        val original = padUndoOriginals[key]
        padUndoStacks[key]?.reversed()?.filterNot { it === original }.orEmpty()
    }

    fun comparePair(tab: Int, collectorBankIdx: Int, padIdx: Int, currentPad: KitPad): Pair<KitPad, KitPad>? {
        val key = normalizeKey(tab, collectorBankIdx, padIdx)
        return synchronized(lock) {
            val original = padUndoOriginals[key] ?: return@synchronized null
            original to (padAbEdited[key] ?: currentPad)
        }
    }

    fun prepareAbToggle(tab: Int, collectorBankIdx: Int, padIdx: Int, currentPad: KitPad): AbTogglePlan? {
        val key = normalizeKey(tab, collectorBankIdx, padIdx)
        return synchronized(lock) {
            val orig = padUndoOriginals[key] ?: return@synchronized null
            if (key in padAbEdited) {
                val removed = padAbEdited.remove(key) ?: return@synchronized null
                AbTogglePlan(
                    key = key,
                    targetPad = removed,
                    message = "A/B [B: EDITED] PAD %02d".format(Locale.ROOT, padIdx + 1),
                    abKeys = padAbEdited.keys.toSet(),
                    previousAbEntry = removed
                )
            } else {
                val saved = currentPad.deepCopyAudio()
                padAbEdited[key] = saved
                AbTogglePlan(
                    key = key,
                    targetPad = orig.deepCopyAudio(),
                    message = "A/B [A: ORIGINAL] PAD %02d".format(Locale.ROOT, padIdx + 1),
                    abKeys = padAbEdited.keys.toSet(),
                    previousAbEntry = null
                )
            }
        }
    }

    fun rollbackAbToggle(plan: AbTogglePlan) {
        synchronized(lock) {
            if (plan.previousAbEntry != null) padAbEdited[plan.key] = plan.previousAbEntry
            else padAbEdited.remove(plan.key)
        }
    }

    fun prepareUndo(tab: Int, collectorBankIdx: Int, padIdx: Int, currentPad: KitPad): UndoPlan? {
        val key = normalizeKey(tab, collectorBankIdx, padIdx)
        return synchronized(lock) {
            val stack = padUndoStacks[key]
            val popped = if (stack != null && stack.isNotEmpty()) stack.removeLast() else null
            val orig = padUndoOriginals[key]
            val target = popped ?: orig ?: return@synchronized null
            if (stack != null && stack.isEmpty()) {
                padUndoStacks.remove(key)
                padUndoOriginals.remove(key)
            } else if (popped == null) {
                padUndoOriginals.remove(key)
            }
            val redoStack = padRedoStacks.getOrPut(key) { ArrayDeque() }
            if (redoStack.size >= maxUndoDepth) redoStack.removeFirst()
            redoStack.addLast(currentPad.deepCopyAudio())
            val removedAb = padAbEdited.remove(key)
            UndoPlan(key, target, orig, removedAb, keysLocked())
        }
    }

    fun rollbackUndo(plan: UndoPlan) {
        synchronized(lock) {
            padRedoStacks[plan.key]?.let { rs ->
                if (rs.isNotEmpty()) rs.removeLast()
                if (rs.isEmpty()) padRedoStacks.remove(plan.key)
            }
            val stack = padUndoStacks.getOrPut(plan.key) { ArrayDeque() }
            stack.addLast(plan.targetPad)
            if (plan.previousOriginal != null) padUndoOriginals[plan.key] = plan.previousOriginal
            if (plan.previousAbEntry != null) padAbEdited[plan.key] = plan.previousAbEntry
        }
    }

    fun prepareRedo(tab: Int, collectorBankIdx: Int, padIdx: Int, currentPad: KitPad): RedoPlan? {
        val key = normalizeKey(tab, collectorBankIdx, padIdx)
        return synchronized(lock) {
            val redoStack = padRedoStacks[key] ?: return@synchronized null
            if (redoStack.isEmpty()) return@synchronized null
            val nextPad = redoStack.removeLast()
            if (redoStack.isEmpty()) padRedoStacks.remove(key)
            val undoStack = padUndoStacks.getOrPut(key) { ArrayDeque() }
            if (undoStack.size >= maxUndoDepth) undoStack.removeFirst()
            undoStack.addLast(currentPad.deepCopyAudio())
            val addedOriginal = if (key !in padUndoOriginals) {
                padUndoOriginals[key] = currentPad.deepCopyAudio()
                true
            } else false
            val removedAb = padAbEdited.remove(key)
            RedoPlan(key, nextPad, keysLocked(), addedOriginal, removedAb)
        }
    }

    fun rollbackRedo(plan: RedoPlan) {
        synchronized(lock) {
            padUndoStacks[plan.key]?.let { us ->
                if (us.isNotEmpty()) us.removeLast()
                if (us.isEmpty()) padUndoStacks.remove(plan.key)
            }
            val redoStack = padRedoStacks.getOrPut(plan.key) { ArrayDeque() }
            redoStack.addLast(plan.targetPad)
            if (plan.addedOriginal) padUndoOriginals.remove(plan.key)
            if (plan.previousAbEntry != null) padAbEdited[plan.key] = plan.previousAbEntry
        }
    }

    fun saveBankSnapshot(key: Int, isSlotB: Boolean, pads: List<PadSlotUi>) {
        val copy = pads.map { it.copy(kitPad = it.kitPad.deepCopyAudio()) }
        synchronized(lock) {
            val (a, b) = bankSnapshots[key] ?: (null to null)
            bankSnapshots[key] = if (isSlotB) a to copy else copy to b
        }
    }

    fun getBankSnapshot(key: Int, isSlotB: Boolean): List<PadSlotUi>? = synchronized(lock) {
        val pair = bankSnapshots[key] ?: return@synchronized null
        if (isSlotB) pair.second else pair.first
    }

    fun setBankShowingB(key: Int, isSlotB: Boolean) {
        synchronized(lock) { bankAbShowingB[key] = isSlotB }
    }

    fun nextBankAbIsB(key: Int): Boolean = synchronized(lock) {
        val pair = bankSnapshots[key] ?: return@synchronized !(bankAbShowingB[key] ?: false)
        when {
            pair.first != null && pair.second == null -> false
            pair.first == null && pair.second != null -> true
            else -> !(bankAbShowingB[key] ?: false)
        }
    }

    fun removeBankSnapshots(keys: Collection<Int>) {
        if (keys.isEmpty()) return
        synchronized(lock) {
            keys.forEach { key ->
                bankSnapshots.remove(key)
                bankAbShowingB.remove(key)
            }
        }
    }
}
