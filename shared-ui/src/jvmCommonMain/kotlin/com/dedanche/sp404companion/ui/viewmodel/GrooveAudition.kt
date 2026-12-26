package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.KitPad
import kotlinx.coroutines.flow.update

class GrooveAudition(private val source: KitPad, private val temporary: KitPad) {
    fun resolve(pad: KitPad) = if (pad === source) temporary else pad
}

internal fun RandomPadGeneratorViewModel.comparePair(state: GeneratorUiState): Pair<KitPad, KitPad>? {
    val index = state.selectedPadIndex
    val current = state.activePads.getOrNull(index)?.kitPad ?: return null
    val key = PadUndoKey(state.activeTab, if (state.isPadsTab) state.activeCollectorBankIndex else -1, index)
    return synchronized(padUndoLock) {
        val original = padUndoOriginals[key] ?: return null
        original to (padAbEdited[key] ?: current)
    }
}

internal fun RandomPadGeneratorViewModel.audition(source: KitPad, replacement: KitPad?) {
    _state.update { it.copy(audition = replacement?.let { pad -> GrooveAudition(source, pad) }) }
}
