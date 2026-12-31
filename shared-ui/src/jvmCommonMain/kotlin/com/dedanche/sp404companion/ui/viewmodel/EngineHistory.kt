package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.MusicalScale

data class KitHistoryEntry<G>(
    val seedHex: String,
    val genre: G,
    val pads: List<PadSlotUi>,
    val rootNote: Int,
    val scale: MusicalScale
)

fun mergeRolledPads(
    livePads: List<PadSlotUi>, rendered: List<KitPad>, renderedIndices: Set<Int>, initial: Boolean
): List<PadSlotUi> {
    if (initial || livePads.isEmpty()) return rendered.mapIndexed { index, pad -> PadSlotUi(index, pad) }
    return livePads.mapIndexed { index, slot ->
        if (slot.isLocked || index !in renderedIndices) slot else slot.copy(kitPad = rendered[index])
    }
}

class EngineHistory<G>(private val maxEntries: Int = 3) {
    private val entries = ArrayList<KitHistoryEntry<G>>(maxEntries)
    private var cursor = -1

    // Publish only lightweight immutable metadata to the generation workers.
    @Volatile var recentRolls: List<Pair<String, G>> = emptyList()
        private set

    @Synchronized
    fun push(seedHex: String, genre: G, pads: List<PadSlotUi>, rootNote: Int, scale: MusicalScale): Pair<Boolean, Boolean> {
        while (entries.size > cursor + 1) entries.removeAt(entries.lastIndex)
        if (entries.size >= maxEntries) entries.removeAt(0)
        entries.add(KitHistoryEntry(seedHex, genre, pads, rootNote, scale))
        recentRolls = recentRolls.takeLast(11) + (seedHex to genre)
        cursor = entries.lastIndex
        return (cursor > 0) to (cursor < entries.lastIndex)
    }

    @Synchronized
    fun updateCurrentPads(pads: List<PadSlotUi>) {
        if (cursor in entries.indices) {
            entries[cursor] = entries[cursor].copy(pads = pads)
        }
    }

    @Synchronized
    fun prevPads(): List<PadSlotUi>? = if (cursor > 0) entries[cursor - 1].pads else null

    @Synchronized
    fun stepPrev(): Triple<KitHistoryEntry<G>, Boolean, Boolean>? {
        if (cursor <= 0) return null
        cursor--
        return Triple(entries[cursor], cursor > 0, cursor < entries.lastIndex)
    }

    @Synchronized
    fun stepNext(): Triple<KitHistoryEntry<G>, Boolean, Boolean>? {
        if (cursor >= entries.lastIndex) return null
        cursor++
        return Triple(entries[cursor], cursor > 0, cursor < entries.lastIndex)
    }
}

