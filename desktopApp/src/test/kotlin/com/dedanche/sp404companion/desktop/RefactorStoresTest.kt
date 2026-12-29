package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.ui.screens.SlicerSession
import com.dedanche.sp404companion.ui.viewmodel.CollectorBankStore
import com.dedanche.sp404companion.ui.viewmodel.EngineTab
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.PadHistoryStore
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.emptyCollectorBank
import org.junit.Assert.*
import org.junit.Test

class RefactorStoresTest {
    private fun pad(name: String, sample: Short = 100): KitPad =
        KitPad(0, name, ShortArray(64) { sample })

    private fun bank(name: String): List<PadSlotUi> =
        List(16) { idx -> PadSlotUi(idx, pad("${name}_$idx", (idx + 1).toShort())) }

    @Test
    fun padHistoryStoreNormalizesNonCollectorKeysAndHandlesUndoRedoAb() {
        val store = PadHistoryStore(maxUndoDepth = 4)
        assertEquals(-1, store.normalizeKey(EngineTab.VA.tabId, 3, 2).collectorBankIndex)
        assertEquals(3, store.normalizeKey(EngineTab.COLLECTOR_TAB_ID, 3, 2).collectorBankIndex)

        val p0 = pad("ORIG", 1)
        val p1 = pad("EDIT1", 2)
        val keys = store.recordEdit(EngineTab.VA.tabId, 5, 2, p0)
        assertTrue(store.normalizeKey(EngineTab.VA.tabId, 0, 2) in keys.undoKeys)

        val pair = store.comparePair(EngineTab.VA.tabId, 0, 2, p1)
        assertNotNull(pair)
        assertEquals("ORIG", pair!!.first.name)
        assertEquals("EDIT1", pair.second.name)

        val abA = store.prepareAbToggle(EngineTab.VA.tabId, 2, 2, p1)
        assertNotNull(abA)
        assertEquals("ORIG", abA!!.targetPad.name)

        val undo = store.prepareUndo(EngineTab.VA.tabId, 2, 2, p1)
        assertNotNull(undo)
        assertEquals("ORIG", undo!!.targetPad.name)

        val redo = store.prepareRedo(EngineTab.VA.tabId, 2, 2, p0)
        assertNotNull(redo)
        assertEquals("EDIT1", redo!!.targetPad.name)
    }

    @Test
    fun padHistoryStoreBankSnapshotsToggleAndPrune() {
        val store = PadHistoryStore()
        val key = CollectorBankStore.snapshotKeyForBank(12)
        assertEquals(1012, key)
        store.saveBankSnapshot(key, isSlotB = false, bank("A"))
        assertFalse(store.nextBankAbIsB(key))
        store.saveBankSnapshot(key, isSlotB = true, bank("B"))
        assertTrue(store.nextBankAbIsB(key))
        store.setBankShowingB(key, true)
        assertFalse(store.nextBankAbIsB(key))
        store.removeBankSnapshots(listOf(key))
        assertNull(store.getBankSnapshot(key, isSlotB = false))
        assertNull(store.getBankSnapshot(key, isSlotB = true))
    }

    @Test
    fun collectorBankStorePreventsSnapshotCollisionsAndPrunesCompactedBanks() {
        assertNotEquals(CollectorBankStore.snapshotKeyForBank(9), CollectorBankStore.snapshotKeyForBank(10))
        val banks = listOf(bank("B0"), bank("B1"), bank("B2"))
        val state = GeneratorUiState(
            collectorBanks = banks,
            activeCollectorBankIndex = 2,
            bankSnapshotTabsA = setOf(1000, 1001, 1002),
            bankSnapshotTabsB = setOf(1001, 1002),
            bankSnapshotActiveB = setOf(1002)
        )
        val outcome = CollectorBankStore.compactClearedBanks(state, setOf(1, 2), "CLEANED")
        assertEquals(1, outcome.state.collectorBanks.size)
        assertEquals(0, outcome.state.activeCollectorBankIndex)
        assertEquals(setOf(1001, 1002), outcome.droppedSnapshotKeys)
        assertEquals(setOf(1000), outcome.state.bankSnapshotTabsA)
        assertTrue(outcome.state.bankSnapshotTabsB.isEmpty())
        assertTrue(outcome.state.bankSnapshotActiveB.isEmpty())
    }

    @Test
    fun collectorBankStorePreservesActiveFlagOnRecallRejection() {
        val original = GeneratorUiState(
            collectorBanks = listOf(emptyCollectorBank()),
            activeCollectorBankIndex = 0,
            bankSnapshotActiveB = emptySet()
        )
        val pending = original.copy(bankSnapshotActiveB = setOf(1000))
        val outcome = CollectorBankStore.applyBankRecall(
            original = original,
            withPendingFlag = pending,
            restored = bank("NEW"),
            slotLabel = "B",
            applyCollectorAudio = { st, _, _ -> st.copy(statusMessage = "LIMIT") }
        )
        assertFalse(outcome.applied)
        assertTrue(outcome.state.bankSnapshotActiveB.isEmpty())
        assertEquals("LIMIT", outcome.state.statusMessage)
    }

    @Test
    fun slicerSessionSplitMergeOrderAtomicityAndGuards() {
        val session = SlicerSession(48000)
        assertEquals(16, session.count)
        assertFalse(session.capped(0, 48000))

        val empty = SlicerSession(0)
        empty.beatGrid(8, 48000) // must not crash on empty marks
        assertEquals(0, empty.count)

        val beforeMergeMarks = session.marks
        val beforeMergeOrder = session.order
        session.selected = 0
        session.mergeSelected()
        assertEquals(15, session.count)
        assertEquals(16, session.order.distinct().size)

        session.split(session.marks[1] / 2)
        assertEquals(16, session.count)
        assertEquals(16, session.order.distinct().size)

        session.travel(back = true)
        assertEquals(15, session.count)
        session.travel(back = true)
        assertEquals(beforeMergeMarks, session.marks)
        assertEquals(beforeMergeOrder, session.order)
    }
}
