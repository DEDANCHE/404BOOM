package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel.Companion.VALID_ENGINE_TABS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

private const val MAX_PAD_UNDO_DEPTH = 10

/** Pad-local editing, undo, reroll and mutate operations for the generator ViewModel. */
fun RandomPadGeneratorViewModel.clearPadUndoForTab(
    tab: Int, collectorBankIdx: Int? = null, padIdx: Int? = null, replaced: Set<Int>? = null
) {
    val snapshot = padHistory.clearForTab(tab, collectorBankIdx, padIdx, replaced) ?: return
    _state.update {
        it.copy(
            padUndoKeys = snapshot.undoKeys,
            padRedoKeys = snapshot.redoKeys,
            padAbOriginalKeys = snapshot.abKeys
        )
    }
}

/** Toggles A (original before edit) / B (current edited pad) for the selected pad. */
// Match the louder preview down to the quieter pad. Bound work on long imported
// samples and ignore silence below -60 dBFS. Never change stored PCM or export gain.
private fun abPreviewVelocity(previous: KitPad, next: KitPad): Int {
    fun power(pad: KitPad): Double {
        val samples = pad.stereoPcm ?: pad.pcm
        val frames = if (pad.stereoPcm != null) samples.size / 2 else samples.size
        val stride = (frames / 8192).coerceAtLeast(1)
        var energy = 0.0
        var count = 0
        for (frame in 0 until frames step stride) {
            val x = if (pad.stereoPcm == null) samples[frame].toDouble() else samples[2 * frame].toDouble()
            val y = if (pad.stereoPcm == null) x else samples[2 * frame + 1].toDouble()
            val square = (x * x + y * y) * .5
            if (square >= 1024.0) {
                energy += square
                count++
            }
        }
        return if (count < 4) 0.0 else energy / count
    }
    val a = power(previous)
    val b = power(next)
    if (a <= 0.0 || b <= a) return 127
    return (127.0 * kotlin.math.sqrt(a / b) + .5).toInt().coerceIn(32, 127)
}

/** Audition either side without committing or moving the undo cursor. */
internal suspend fun RandomPadGeneratorViewModel.listenToComparison(
    key: PadUndoKey, original: Boolean, match: Boolean, reference: KitPad?
) {
    val state = _state.value
    if (state.activeUndoKey != key || state.isExporting) return
    val (a, b) = comparePair(state) ?: return
    val left = reference ?: a
    val target = if (original) left else b
    if (target.pcm.isEmpty()) return
    val prepared = withContext(Dispatchers.Default) {
        val ctx = coroutineContext
        MatchedAudition.side(left, b, original, match, ctx::ensureActive)
    }
    val live = _state.value
    if (live.activeUndoKey != key || live.isExporting) return
    val current = comparePair(live) ?: return
    if (current.first === a && current.second === b) previewPlayer.playPad(prepared, velocity = 127)
}

fun RandomPadGeneratorViewModel.toggleSelectedPadAB() {
    val snap = _state.value
    if (!isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == EngineTab.COLLECTOR_TAB_ID) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val currentSlot = snap.activePads.getOrNull(padIdx) ?: return
    tweakJob?.cancel()
    val plan = padHistory.prepareAbToggle(tab, collectorBankIdx, padIdx, currentSlot.kitPad) ?: return
    val applied = commitSinglePadEdit(
        tab, collectorBankIdx, padIdx, currentSlot, plan.targetPad, plan.message,
        recordUndo = false,
        padAbKeysOverride = plan.abKeys
    )
    if (applied) {
        previewPlayer.playPad(plan.targetPad, velocity = abPreviewVelocity(currentSlot.kitPad, plan.targetPad))
    } else {
        padHistory.rollbackAbToggle(plan)
    }
}

/** Restores the selected pad to its previous snapshot (multi-level stack, up to 10 steps) and pushes current to Redo. */
fun RandomPadGeneratorViewModel.undoSelectedPadEdit() {
    val snap = _state.value
    if (!isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == EngineTab.COLLECTOR_TAB_ID) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val currentSlot = snap.activePads.getOrNull(padIdx) ?: return
    tweakJob?.cancel()
    val plan = padHistory.prepareUndo(tab, collectorBankIdx, padIdx, currentSlot.kitPad) ?: return
    val restored = plan.targetPad.deepCopyAudio()
    val msg = "UNDO PAD %02d: %s".format(Locale.ROOT, padIdx + 1, restored.name.uppercase(Locale.ROOT))
    val applied = commitSinglePadEdit(
        tab, collectorBankIdx, padIdx, currentSlot, restored, msg,
        recordUndo = false,
        padUndoKeysOverride = plan.keys.undoKeys,
        padAbKeysOverride = plan.keys.abKeys
    )
    if (applied) {
        _state.update { it.copy(padRedoKeys = plan.keys.redoKeys) }
        previewPlayer.playPad(restored)
        persistAsync()
    } else {
        padHistory.rollbackUndo(plan)
    }
}

/** Re-applies the most recently undone edit for the selected pad. */
fun RandomPadGeneratorViewModel.redoSelectedPadEdit() {
    val snap = _state.value
    if (!isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == EngineTab.COLLECTOR_TAB_ID) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val currentSlot = snap.activePads.getOrNull(padIdx) ?: return
    tweakJob?.cancel()
    val plan = padHistory.prepareRedo(tab, collectorBankIdx, padIdx, currentSlot.kitPad) ?: return
    val restored = plan.targetPad.deepCopyAudio()
    val msg = "REDO PAD %02d: %s".format(Locale.ROOT, padIdx + 1, restored.name.uppercase(Locale.ROOT))
    val applied = commitSinglePadEdit(
        tab, collectorBankIdx, padIdx, currentSlot, restored, msg,
        recordUndo = false,
        padUndoKeysOverride = plan.keys.undoKeys,
        padAbKeysOverride = plan.keys.abKeys
    )
    if (applied) {
        _state.update { it.copy(padRedoKeys = plan.keys.redoKeys) }
        previewPlayer.playPad(restored)
        persistAsync()
    } else {
        padHistory.rollbackRedo(plan)
    }
}

/** Saves the active tab's 16 pads into whole-bank Snapshot A or B. */
fun RandomPadGeneratorViewModel.saveBankSnapshot(isSlotB: Boolean) {
    val snap = _state.value
    if (!isPadGridTab(snap.activeTab)) return
    val key = snap.activeBankSnapshotKey
    padHistory.saveBankSnapshot(key, isSlotB, snap.activePads)
    val slotLabel = if (isSlotB) "B" else "A"
    _state.update {
        it.copy(
            bankSnapshotTabsA = if (isSlotB) it.bankSnapshotTabsA else it.bankSnapshotTabsA + key,
            bankSnapshotTabsB = if (isSlotB) it.bankSnapshotTabsB + key else it.bankSnapshotTabsB,
            statusMessage = "SAVED BANK SNAPSHOT [$slotLabel]"
        )
    }
}

/** Recalls whole-bank Snapshot A or B onto the active tab. */
fun RandomPadGeneratorViewModel.recallBankSnapshot(isSlotB: Boolean): Boolean {
    val snap = _state.value
    if (snap.isExporting || !isPadGridTab(snap.activeTab)) return false
    val tab = snap.activeTab
    val key = snap.activeBankSnapshotKey
    if (tab == EngineTab.COLLECTOR_TAB_ID) {
        collectorGrowthError()?.let { msg ->
            _state.update { it.copy(statusMessage = msg) }
            return false
        }
    }
    val target = padHistory.getBankSnapshot(key, isSlotB) ?: run {
        val slotLabel = if (isSlotB) "B" else "A"
        _state.update { it.copy(statusMessage = "BANK SNAPSHOT [$slotLabel] EMPTY") }
        return false
    }
    if (tab == 3 && !acceptsBankPads(tab, target)) return false
    if (tab == EngineTab.COLLECTOR_TAB_ID && CollectorBankStore.hasProtectedOrDeferred(target)) {
        _state.update { it.copy(statusMessage = "ERR: PROTECTED OR DEFERRED COLLECTOR PAD") }
        return false
    }
    cancelRollForTab(tab)
    tweakJob?.cancel()
    val restored = target.map { it.copy(kitPad = it.kitPad.deepCopyAudio()) }
    val slotLabel = if (isSlotB) "B" else "A"
    var applied = false
    var appliedCollectorIdx = -1
    _state.update { st ->
        applied = false
        appliedCollectorIdx = -1
        if (st.isExporting || st.activeTab != tab || st.activeBankSnapshotKey != key) return@update st
        val nextActiveB = if (isSlotB) st.bankSnapshotActiveB + key else st.bankSnapshotActiveB - key
        val base = st.copy(bankSnapshotActiveB = nextActiveB)
        if (tab == EngineTab.COLLECTOR_TAB_ID) {
            val outcome = CollectorBankStore.applyBankRecall(
                original = st,
                withPendingFlag = base,
                restored = restored,
                slotLabel = slotLabel,
                applyCollectorAudio = { targetState, banks, msg -> targetState.withCollectorAudio(banks, msg) }
            )
            applied = outcome.applied
            appliedCollectorIdx = outcome.bankIndex
            outcome.state
        } else {
            applied = true
            base.withEnginePads(tab, restored, "RECALLED BANK [$slotLabel]")
        }
    }
    if (!applied) return false
    if (tab == EngineTab.COLLECTOR_TAB_ID) clearPadUndoForTab(tab, appliedCollectorIdx) else clearPadUndoForTab(tab)
    padHistory.setBankShowingB(key, isSlotB)
    if (tab != EngineTab.COLLECTOR_TAB_ID) updateHistoryForTab(tab, restored)
    persistAsync()
    return true
}

/** Toggles between whole-bank Snapshot A and Snapshot B on the active tab (recalling the sole slot if only one exists). */
fun RandomPadGeneratorViewModel.toggleBankAB() {
    val key = _state.value.activeBankSnapshotKey
    val nextIsB = padHistory.nextBankAbIsB(key)
    recallBankSnapshot(nextIsB)
}

fun RandomPadGeneratorViewModel.setMutationOptions(key: PadUndoKey, next: MutationTarget, locks: Set<String>, percent: Int?) {
    _state.update { state ->
        if (state.activeUndoKey != key) return@update state
        val pad = state.activePads.getOrNull(state.selectedPadIndex)?.kitPad ?: return@update state
        if (next !in PadMutation.targets(pad, state.canUndoSelectedPad)) return@update state
        val held = SynthKnobBank.knobsForPad(pad).map { it.id }.intersect(locks)
        val updated = if (held.isEmpty()) state.mutationLocks - key else state.mutationLocks + (key to held)
        val hint = when (next) {
            MutationTarget.RESTORE -> "RESTORE ORIGINAL ON NEXT MUTATE"
            MutationTarget.MORPH -> if (percent == null) "MORPH TOWARD ORIGINAL • 20 / 50 / 80%" else "MORPH • $percent%"
            else -> "MUTATE • ${next.name}"
        }
        state.copy(mutationMode = next, mutationPercent = percent?.coerceIn(1, 100), mutationLocks = updated, mutationHistoryKey = state.activeUndoKey, statusMessage = hint)
    }
}

fun RandomPadGeneratorViewModel.cycleMutateIntensity() {
    _state.update { st ->
        val next = st.mutateIntensity.next()
        st.copy(mutateIntensity = next, mutationPercent = null, statusMessage = "MUTATE: ${next.label}")
    }
}

/** Remembers the last chosen SP-404 bank letter across sessions. */
fun RandomPadGeneratorViewModel.recordLastExportBank(bank: Char) {
    if (bank !in 'A'..'J') return
    if (_state.value.lastExportBank == bank) return
    _state.update { it.copy(lastExportBank = bank) }
    persistAsync()
}

/** Atomically commits a single-pad contour edit while preserving Undo/Redo/A-B state for other pads. */
fun RandomPadGeneratorViewModel.commitPadContourEdit(
    tab: Int,
    collectorBankIdx: Int,
    padIdx: Int,
    expectedSlot: PadSlotUi,
    newPad: KitPad,
    statusMessage: String
): Boolean {
    val bankIdx = if (tab == 20) collectorBankIdx else -1
    val applied = commitSinglePadEdit(tab, bankIdx, padIdx, expectedSlot, newPad, statusMessage)
    if (applied) persistAsync()
    return applied
}

/**
 * Atomically commits a single-pad edit to `_state` and `EngineHistory`.
 * Resets CAS-retry flags on every iteration and verifies collector-budget acceptance
 * so rejected edits never preview stale audio or corrupt history.
 */
private fun RandomPadGeneratorViewModel.commitSinglePadEdit(
    tab: Int,
    collectorBankIdx: Int,
    padIdx: Int,
    expectedSlot: PadSlotUi?,
    newPad: KitPad,
    statusMessage: String,
    recordUndo: Boolean = true,
    padUndoKeysOverride: Set<PadUndoKey>? = null,
    padAbKeysOverride: Set<PadUndoKey>? = null
): Boolean {
    if (tab == 3 && (newPad.hybridPatch == null || newPad.modalPatch != null)) return false
    val bank = DrumHitBank.forTab(tab)
    if (bank != null && (bank == DrumHitBank.COWBELL || bank == DrumHitBank.HANDCLAP) &&
        !bank.acceptsAt(padIdx, newPad)) {
        return false
    }
    var applied = false
    var updatedListForHistory: List<PadSlotUi>? = null
    var previousPadForUndo: KitPad? = null
    _state.update { st ->
        applied = false
        updatedListForHistory = null
        previousPadForUndo = null
        val curPads = padsForTab(st, tab, collectorBankIdx)
        if (expectedSlot != null && curPads.getOrNull(padIdx) !== expectedSlot) return@update st
        if (padIdx !in curPads.indices) return@update st
        previousPadForUndo = curPads[padIdx].kitPad
        val updatedPads = curPads.toMutableList().apply {
            this[padIdx] = this[padIdx].copy(kitPad = newPad)
        }
        val next = if (tab == EngineTab.COLLECTOR_TAB_ID) {
            val banks = st.collectorBanks.toMutableList()
            if (collectorBankIdx !in banks.indices) return@update st
            banks[collectorBankIdx] = updatedPads
            val candidate = st.withCollectorAudio(banks, statusMessage)
            if (candidate.collectorBanks === st.collectorBanks) return@update candidate
            candidate
        } else {
            st.withEnginePads(tab, updatedPads, statusMessage)
        }.let { updated ->
            if (padUndoKeysOverride != null || padAbKeysOverride != null) {
                updated.copy(
                    padUndoKeys = padUndoKeysOverride ?: updated.padUndoKeys,
                    padAbOriginalKeys = padAbKeysOverride ?: updated.padAbOriginalKeys
                )
            } else {
                updated
            }
        }
        applied = true
        if (tab != EngineTab.COLLECTOR_TAB_ID) updatedListForHistory = updatedPads
        next
    }
    if (applied && recordUndo) {
        val prev = previousPadForUndo
        if (prev != null && prev.pcm.isNotEmpty()) {
            val keys = padHistory.recordEdit(tab, collectorBankIdx, padIdx, prev)
            _state.update {
                it.copy(
                    padUndoKeys = keys.undoKeys,
                    padRedoKeys = keys.redoKeys,
                    padAbOriginalKeys = keys.abKeys
                )
            }
        }
    }
    updatedListForHistory?.let { updateHistoryForTab(tab, it) }
    return applied
}

fun RandomPadGeneratorViewModel.tweakSelectedPad(
    pitchDeltaSemis: Float = 0f,
    decayMult: Float = 1f,
    toneMult: Float = 1f,
    driveDelta: Float = 0f,
    punchDelta: Float = 0f,
    resDelta: Float = 0f,
    articulation: VoiceArticulation? = null,
    handPercArticulation: HandPercArticulation? = null
) {
    val snap = _state.value
    if (snap.isExporting || !isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val slot = snap.activePads.getOrNull(padIdx) ?: return
    if (slot.isEmptyCollectorSlot()) return

    reshapeJobs.remove(tab)?.cancel()
    tweakJob?.cancel()
    tweakJob = launchRender launch@{
        val checkCancel: () -> Unit = { ensureActive() }
        val updatedKitPad = PadTweakEngine.applyPadTweak(
            kp = slot.kitPad,
            pitchDeltaSemis = pitchDeltaSemis,
            decayMult = decayMult,
            toneMult = toneMult,
            driveDelta = driveDelta,
            punchDelta = punchDelta,
            resDelta = resDelta,
            articulation = articulation,
            handPercArticulation = handPercArticulation,
            checkCancel = checkCancel
        )
        ensureActive()
        val normalizedUpdated = if (updatedKitPad.pcm.isEmpty() && KitShaper.hasPatch(updatedKitPad)) {
            updatedKitPad.copy(preserveRenderedAudio = false)
        } else updatedKitPad
        val shaped = KitShaper.shapeEditedPad(
            pad = normalizedUpdated,
            dynamics = snap.dynamicsMode,
            tailLimit = snap.tailLimitMode,
            seed = (padIdx + 1) * 7919,
            masterColor = snap.masterColorMode,
            previewStandardRate = true,
            checkCancelled = checkCancel
        )
        ensureActive()
        val msg = "TWK %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase(Locale.ROOT))
        val applied = withContext(Dispatchers.Main.immediate) {
            commitSinglePadEdit(tab, collectorBankIdx, padIdx, slot, shaped, msg)
        }

        if (applied) {
            previewPlayer.playPad(shaped)
            persistAsync()
        }
    }
}

fun RandomPadGeneratorViewModel.tweakSelectedPadEngineParameterImpl(parameter: Int, delta: Float) {
    val snap = _state.value
    if (snap.isExporting || !isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val slot = snap.activePads.getOrNull(padIdx) ?: return
    if (slot.isEmptyCollectorSlot()) return

    reshapeJobs.remove(tab)?.cancel()
    tweakJob?.cancel()
    tweakJob = launchRender launch@{
        val checkCancel: () -> Unit = { ensureActive() }
        val updated = PadTweakEngine.applyEngineParameter(slot.kitPad, parameter.coerceIn(0, 8), delta)
        ensureActive()
        val normalizedUpdated = if (updated.pcm.isEmpty() && KitShaper.hasPatch(updated)) {
            updated.copy(preserveRenderedAudio = false)
        } else updated
        val shaped = KitShaper.shapeEditedPad(
            pad = normalizedUpdated,
            dynamics = snap.dynamicsMode,
            tailLimit = snap.tailLimitMode,
            seed = (padIdx + 1) * 7919,
            masterColor = snap.masterColorMode,
            previewStandardRate = true,
            checkCancelled = checkCancel
        )
        ensureActive()
        val msg = "TWK %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase(Locale.ROOT))
        val applied = withContext(Dispatchers.Main.immediate) {
            commitSinglePadEdit(tab, collectorBankIdx, padIdx, slot, shaped, msg)
        }
        if (applied) {
            previewPlayer.playPad(shaped)
            persistAsync()
        }
    }
}

/**
 * Sets one rotary potentiometer or Desktop flat slider parameter from [SynthKnobBank].
 * Supports all synthesis engines including `[OLD]` (`vintageDrumPatch`).
 */
fun RandomPadGeneratorViewModel.setSelectedPadKnob(
    specId: String,
    normalizedValue: Float,
    playPreview: Boolean = true,
    persist: Boolean = true,
    recordUndo: Boolean = true,
    targetPad: Int? = null,
    midiCcUndoKey: String? = null
) {
    val snap = _state.value
    if (snap.isExporting) return
    if (!isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
    val padIdx = (targetPad ?: snap.selectedPadIndex).coerceIn(0, 15)
    val slot = snap.activePads.getOrNull(padIdx) ?: return
    if (slot.isEmptyCollectorSlot() || !SynthKnobBank.supportsPad(slot.kitPad)) return

    if (persist) reshapeJobs.remove(tab)?.cancel()
    tweakJob?.cancel()
    tweakJob = launchRender launch@{
        val checkCancel: () -> Unit = { ensureActive() }
        val updated = SynthKnobBank.applyNormalized(slot.kitPad, specId, normalizedValue.coerceIn(0f, 1f))
        ensureActive()
        val shaped = KitShaper.shapeEditedPad(
            pad = updated,
            dynamics = snap.dynamicsMode,
            tailLimit = snap.tailLimitMode,
            seed = (padIdx + 1) * 7919,
            masterColor = snap.masterColorMode,
            previewStandardRate = !persist,
            checkCancelled = checkCancel
        )
        ensureActive()
        val knobSpec = SynthKnobBank.knobsForPad(shaped).firstOrNull { it.id == specId }
        val msg = if (knobSpec != null) {
            val rawVal = SynthKnobBank.formatValue(shaped, knobSpec)
            val suffix = when {
                knobSpec.isNote || knobSpec.isInt -> ""
                knobSpec.unit == "ms" && rawVal.endsWith("s") -> ""
                else -> knobSpec.unit
            }
            "KNB %02d: %s %s%s".format(Locale.ROOT, padIdx + 1, knobSpec.label, rawVal, suffix)
        } else {
            "KNB %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase(Locale.ROOT))
        }
        if (!persist) {
            // Live drag preview must NOT mutate _state so Undo/A-B retains the true pre-drag pad.
            if (playPreview) previewPlayer.playPad(shaped)
            return@launch
        }
        val applied = withContext(Dispatchers.Main.immediate) {
            commitSinglePadEdit(tab, collectorBankIdx, padIdx, slot, shaped, msg, recordUndo = recordUndo).also { ok ->
                if (ok && midiCcUndoKey != null) {
                    lastMidiCcUndoKey = midiCcUndoKey
                    lastMidiCcUndoAtMs = com.dedanche.sp404companion.ui.screens.PlatformClock.uptimeMillis()
                }
            }
        }
        if (applied) {
            if (playPreview) previewPlayer.playPad(shaped)
            persistAsync()
        }
    }
}

/** Handles an external MIDI CC message (default CC 1..8) mapped to the selected pad's active knobs. */
fun RandomPadGeneratorViewModel.applyMidiCcToSelectedPadKnob(
    ccNumber: Int,
    value0To127: Int,
    baseCc: Int = KnobMidiCcMapper.DEFAULT_BASE_CC,
    targetPad: Int? = null,
    spec: String? = null
): Boolean {
    val snap = _state.value
    if (!isPadGridTab(snap.activeTab)) return false
    val index = targetPad ?: snap.selectedPadIndex
    val slot = snap.activePads.getOrNull(index) ?: return false
    if (slot.isEmptyCollectorSlot() || slot.isLocked || snap.isExporting) return false
    val mapped = if (spec == null) KnobMidiCcMapper.map(slot.kitPad, ccNumber, value0To127, baseCc) ?: return false
        else if (SynthKnobBank.knobsForPad(slot.kitPad).any { it.id == spec })
            KnobMidiCcMapper.KnobCcUpdate(spec, value0To127.coerceIn(0, 127) / 127f)
        else return false
    val mlt = slot.kitPad.malletPatch
    if (mlt != null) {
        if (mapped.specId == "mlt.motor" && mlt.articulation == MalletArticulation.DEAD_STROKE) return false
        if (mapped.specId == "mlt.mdep" && mlt.motorHz <= 0f) return false
        if (mapped.specId == "mlt.buzz" && !mlt.buzzControlAvailable) return false
    }
    val knobLabel = SynthKnobBank.knobsForPad(slot.kitPad).firstOrNull { it.id == mapped.specId }?.label ?: mapped.specId.uppercase(Locale.ROOT)
    val now = com.dedanche.sp404companion.ui.screens.PlatformClock.uptimeMillis()
    val undoKey = "${snap.activeTab}:${snap.activeCollectorBankIndex}:$index:${mapped.specId}"
    val shouldRecordUndo = lastMidiCcUndoKey != undoKey || (now - lastMidiCcUndoAtMs) > 1200L
    viewModelScope.launch(Dispatchers.Main.immediate) {
        setLiveTriggerStatus("CC$ccNumber -> $knobLabel ($value0To127)")
        if (_state.value.activePads.getOrNull(index) !== slot) return@launch
        setSelectedPadKnob(mapped.specId, mapped.normalized, playPreview = true, persist = true,
            recordUndo = shouldRecordUndo, targetPad = index, midiCcUndoKey = undoKey)
    }
    return true
}

fun RandomPadGeneratorViewModel.toggleSelectedPadMuteGroup() {
    val snap = _state.value
    if (!isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val slot = snap.activePads.getOrNull(padIdx) ?: return
    if (slot.isEmptyCollectorSlot()) return
    val nextMg = (slot.kitPad.muteGroup.coerceIn(0, Sp404UsbProtocol.MAX_MUTE_GROUP) + 1) %
        (Sp404UsbProtocol.MAX_MUTE_GROUP + 1)
    val updatedPad = slot.kitPad.copy(muteGroup = nextMg)
    val mgLabel = if (nextMg == 0) "OFF" else "MUTE GRP $nextMg"
    val msg = "PAD %02d: %s".format(Locale.ROOT, padIdx + 1, mgLabel)
    if (commitSinglePadEdit(tab, collectorBankIdx, padIdx, slot, updatedPad, msg)) {
        previewPlayer.playPad(updatedPad)
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.cycleSelectedPadFm(parameter: FmPadParameter, operator: Int) = transformSelectedPadPatch { kp ->
    val original = kp.fmPatch ?: return@transformSelectedPadPatch null
    val p = if (original.refined) original else original.copy(
        renderVersion = FmDrumSynth.REFINED_VERSION,
        filterStages = if (original.resonance > 1.65f || kotlin.math.abs(original.filterEnvSemi) > 8f) 2 else 1
    )
    val shape = p.operatorShape(operator)
    val next = when (parameter) {
        FmPadParameter.ALGORITHM -> p.copy(algorithm = FmAlgorithm.entries[(p.algorithm.ordinal + 1) % FmAlgorithm.entries.size])
        FmPadParameter.FILTER -> p.copy(filterStages = if (p.filterStages == 2) 1 else 2)
        FmPadParameter.WAVE -> p.withOperatorShape(operator, shape.copy(
            waveform = FmOperatorWaveform.entries[(shape.waveform.ordinal + 1) % FmOperatorWaveform.entries.size]
        ))
        FmPadParameter.ATTACK -> p.withOperatorShape(operator, shape.copy(attackMs = nextTimbreValue(shape.attackMs, 0f, .7f, 3f, 8f, 18f, 36f)))
        FmPadParameter.END -> p.withOperatorShape(operator, shape.copy(endLevel = nextTimbreValue(shape.endLevel, 0f, .08f, .18f, .35f, .60f)))
        FmPadParameter.RATIO -> when (operator) {
            1 -> return@transformSelectedPadPatch null
            2 -> p.copy(mod1FixedHz = 0f, mod1Ratio = nextFmRatio(p.mod1Ratio))
            3 -> p.copy(mod2FixedHz = 0f, mod2Ratio = nextFmRatio(p.mod2Ratio))
            else -> p.copy(op4FixedHz = 0f, op4Ratio = nextFmRatio(p.op4Ratio))
        }
        FmPadParameter.FIXED -> when (operator) {
            1 -> return@transformSelectedPadPatch null
            2 -> p.copy(mod1FixedHz = nextFmFixedHz(p.mod1FixedHz))
            3 -> p.copy(mod2FixedHz = nextFmFixedHz(p.mod2FixedHz))
            else -> p.copy(op4FixedHz = nextFmFixedHz(p.op4FixedHz))
        }
        FmPadParameter.INDEX -> when (operator) {
            1 -> return@transformSelectedPadPatch null
            2 -> p.copy(mod1Index = nextFmIndex(p.mod1Index))
            3 -> p.copy(mod2Index = nextFmIndex(p.mod2Index))
            else -> p.copy(op4Index = nextFmIndex(p.op4Index))
        }
        FmPadParameter.SHELL -> p.copy(snareShellGain = nextTimbreValue(p.snareShellGain ?: .66f, 0f, .30f, .55f, .82f, 1.1f, 1.4f))
        FmPadParameter.WIRES -> p.copy(snareWireGain = nextTimbreValue(p.snareWireGain ?: 1f, 0f, .35f, .65f, .9f, 1.12f, 1.4f))
        FmPadParameter.FORMANT -> p.copy(formantMix = nextTimbreValue(p.formantMix, 0f, .35f, .60f))
        FmPadParameter.LPG -> p.copy(vactrolLpg = nextTimbreValue(p.vactrolLpg, 0f, .45f, .75f))
        FmPadParameter.MOD_GLIDE -> {
            val steps = floatArrayOf(0f, 12f, -12f, 24f)
            val idx = steps.indexOfFirst { kotlin.math.abs(it - p.modPitchSweepSemi) < 0.5f }
            p.copy(modPitchSweepSemi = steps[(idx + 1) % steps.size])
        }
    }.validated()
    val summary = when (parameter) {
        FmPadParameter.ALGORITHM -> "FM ALG -> ${next.algorithm.name}"
        FmPadParameter.FILTER -> "FM LP -> ${if (next.filterStages == 2) 24 else 12}dB"
        FmPadParameter.WAVE -> "FM OP$operator WAVE -> ${next.operatorShape(operator).waveform.name}"
        FmPadParameter.ATTACK -> "FM OP$operator ATK -> ${next.operatorShape(operator).attackMs}ms"
        FmPadParameter.END -> "FM OP$operator END -> ${(next.operatorShape(operator).endLevel * 100f).toInt()}%"
        FmPadParameter.RATIO -> {
            val r = when (operator) { 2 -> next.mod1Ratio; 3 -> next.mod2Ratio; else -> next.op4Ratio }
            "FM OP$operator RATIO -> x$r"
        }
        FmPadParameter.FIXED -> {
            val f = when (operator) { 2 -> next.mod1FixedHz; 3 -> next.mod2FixedHz; else -> next.op4FixedHz }
            "FM OP$operator FIX -> ${if (f > 0f) "${f.toInt()}Hz" else "OFF"}"
        }
        FmPadParameter.INDEX -> {
            val ix = when (operator) { 2 -> next.mod1Index; 3 -> next.mod2Index; else -> next.op4Index }
            "FM OP$operator IDX -> $ix"
        }
        FmPadParameter.SHELL -> "FM SHELL -> ${((next.snareShellGain ?: .66f) * 100f).toInt()}%"
        FmPadParameter.WIRES -> "FM WIRES -> ${((next.snareWireGain ?: 1f) * 100f).toInt()}%"
        FmPadParameter.FORMANT -> "FM FORMANT -> ${(next.formantMix * 100f).toInt()}%"
        FmPadParameter.LPG -> "FM LPG -> ${(next.vactrolLpg * 100f).toInt()}%"
        FmPadParameter.MOD_GLIDE -> "FM GLIDE -> ${if (next.modPitchSweepSemi == 0f) "OFF" else "${next.modPitchSweepSemi.toInt()}st"}"
    }
    kp.copy(fmPatch = next, pcm = ShortArray(0), stereoPcm = null) to summary
}

private fun RandomPadGeneratorViewModel.nextFmRatio(value: Float) = nextTimbreValue(value, .5f, 1f, 1.414f, 2f, 2.76f, 3.5f, 5.14f, 7.1f, 10f)
private fun RandomPadGeneratorViewModel.nextFmFixedHz(value: Float) = nextTimbreValue(value, 0f, 100f, 220f, 440f, 1000f, 2400f, 6000f)
private fun RandomPadGeneratorViewModel.nextFmIndex(value: Float) = nextTimbreValue(value, 0f, .6f, 1.2f, 2.4f, 4f, 7f, 11f)

fun RandomPadGeneratorViewModel.toggleMalletPedal() = previewPlayer.toggleMalletPedal()

fun RandomPadGeneratorViewModel.cycleSelectedPadMalletStrike() = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch ?: return@transformSelectedPadPatch null
    val strike = nextTimbreValue(p.strikePosition, 0.12f, 0.23f, 0.34f, 0.47f)
    val patch = p.copy(
        strikePosition = strike,
        vibMotorHz = p.motorSettingHz.takeIf { p.instrument == MalletInstrument.VIBRAPHONE },
    ).validated()
    kp.copy(malletPatch = patch, pcm = ShortArray(0), stereoPcm = null) to "MLT POSITION ${(strike * 100).toInt()}%"
}

fun RandomPadGeneratorViewModel.cycleSelectedPadMalletMotor(depth: Boolean) = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch?.takeIf { it.instrument == MalletInstrument.VIBRAPHONE }
        ?: return@transformSelectedPadPatch null
    val patch = p.copy(
        vibMotorHz = if (depth) p.motorSettingHz else nextTimbreValue(p.motorSettingHz, 0f, 2.4f, 4.2f, 6.2f),
        vibMotorDepth = if (depth) nextTimbreValue(p.motorSettingDepth, 0.25f, 0.45f, 0.70f) else p.vibMotorDepth
    ).validated()
    kp.copy(malletPatch = patch, pcm = ShortArray(0), stereoPcm = null) to "MLT MOTOR"
}

fun RandomPadGeneratorViewModel.cycleSelectedPadMalletTubeTuning() = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch?.takeIf { it.instrument == MalletInstrument.VIBRAPHONE }
        ?: return@transformSelectedPadPatch null
    val detune = nextTimbreValue(p.resonatorDetune, .985f, .993f, 1f, 1.007f, 1.015f)
    val patch = p.copy(
        resonatorDetune = detune,
        vibMotorHz = p.motorSettingHz
    ).validated()
    kp.copy(malletPatch = patch, pcm = ShortArray(0), stereoPcm = null) to "MLT TUBE TUNING"
}

private fun RandomPadGeneratorViewModel.nextTimbreValue(current: Float, vararg values: Float): Float =
    values.firstOrNull { it > current + 0.001f } ?: values.first()

fun RandomPadGeneratorViewModel.cycleSelectedPadMalletMaterial() = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch ?: return@transformSelectedPadPatch null
    val next = p.material.next()
    kp.copy(malletPatch = p.copy(material = next), pcm = ShortArray(0), stereoPcm = null) to "MLT MATERIAL ${next.label}"
}

/** Cycles [MalletInstrument] on the selected `[MLT]` pad. */
fun RandomPadGeneratorViewModel.cycleSelectedPadMalletInstrument() = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch ?: return@transformSelectedPadPatch null
    val list = MalletInstrument.entries
    val next = list[(list.indexOf(p.instrument) + 1) % list.size]
    val pitchNorm = (kotlin.math.ln(p.fundamentalHz.toDouble() / 65.41) / kotlin.math.ln(16.0)).coerceIn(0.0, 1.0).toFloat()
    val regDecay = 1.24f - 0.56f * pitchNorm
    val nextPatch = when (next) {
        MalletInstrument.CELESTA -> p.copy(
            instrument = next,
            decayMs = 950f * regDecay,
            malletHardness = 0.35f + pitchNorm * 0.08f,
            strikePosition = 0.42f - pitchNorm * 0.06f,
            resonatorMix = 0.45f - pitchNorm * 0.08f,
            resonatorQ = 5f - pitchNorm * 0.6f,
            buzzAmount = 0f,
            buzzThreshold = 0.16f,
            woodDamping = 0.25f,
            toneHz = 9200f + pitchNorm * 2400f,
            drive = 0.05f
        )
        MalletInstrument.KALIMBA -> p.copy(
            instrument = next,
            decayMs = 1250f * regDecay,
            malletHardness = 0.52f + pitchNorm * 0.08f,
            strikePosition = 0.22f + pitchNorm * 0.06f,
            resonatorMix = (0.46f - pitchNorm * 0.10f).coerceAtLeast(0.08f),
            resonatorQ = (4.2f - pitchNorm * 0.7f).coerceAtLeast(1.8f),
            buzzAmount = 0f,
            buzzThreshold = 0.16f,
            woodDamping = 0.28f,
            toneHz = 10800f + pitchNorm * 2000f,
            drive = 0.05f
        )
        MalletInstrument.MUSIC_BOX -> p.copy(
            instrument = next,
            decayMs = 1450f * regDecay,
            musicBoxProfile = MusicBoxProfile.STANDARD,
            malletHardness = 0.68f + pitchNorm * 0.06f,
            strikePosition = 0.16f + pitchNorm * 0.05f,
            resonatorMix = (0.42f - pitchNorm * 0.08f).coerceAtLeast(0.08f),
            resonatorQ = (4.5f - pitchNorm * 0.5f).coerceAtLeast(1.8f),
            buzzAmount = 0f,
            buzzThreshold = 0.16f,
            woodDamping = 0.22f,
            toneHz = 12800f + pitchNorm * 1800f,
            drive = 0.04f
        )
        MalletInstrument.VIBRAPHONE -> p.copy(
            instrument = next,
            decayMs = 2400f * regDecay,
            malletHardness = 0.42f + pitchNorm * 0.08f,
            strikePosition = 0.38f - pitchNorm * 0.06f,
            resonatorMix = (0.58f - pitchNorm * 0.12f).coerceAtLeast(0.10f),
            resonatorQ = (5.8f - pitchNorm * 0.8f).coerceAtLeast(2.0f),
            buzzAmount = 0f,
            buzzThreshold = 0.16f,
            woodDamping = 0.22f,
            toneHz = 9600f + pitchNorm * 1800f,
            drive = 0.05f
        )
        MalletInstrument.HANDPAN -> p.copy(
            instrument = next,
            decayMs = 1950f * regDecay,
            malletHardness = 0.30f + pitchNorm * 0.06f,
            strikePosition = 0.34f - pitchNorm * 0.05f,
            resonatorMix = (0.62f - pitchNorm * 0.08f).coerceAtLeast(0.14f),
            resonatorQ = (5.6f - pitchNorm * 0.6f).coerceAtLeast(2.0f),
            buzzAmount = 0f,
            buzzThreshold = 0.16f,
            woodDamping = 0.22f,
            toneHz = 7800f + pitchNorm * 1600f,
            drive = 0.05f
        )
        MalletInstrument.MARIMBA -> p.copy(
            instrument = next, malletHardness = 0.36f + pitchNorm * 0.14f, strikePosition = 0.40f - pitchNorm * 0.09f,
            resonatorMix = 0.44f - pitchNorm * 0.12f, resonatorQ = 4.5f - pitchNorm * 0.9f,
            buzzAmount = 0f, buzzThreshold = 0.16f, woodDamping = 0.30f,
            toneHz = 7600f + pitchNorm * 2600f, decayMs = 165f * regDecay
        )
        MalletInstrument.XYLOPHONE -> p.copy(
            instrument = next, malletHardness = 0.88f + pitchNorm * 0.08f, strikePosition = 0.27f - pitchNorm * 0.06f,
            resonatorMix = (0.22f - pitchNorm * 0.12f).coerceAtLeast(0.08f), resonatorQ = 2.7f - pitchNorm * 0.6f,
            buzzAmount = 0f, buzzThreshold = 0.14f, woodDamping = 0.22f,
            toneHz = 13800f + pitchNorm * 2600f, decayMs = 56f * regDecay
        )
        MalletInstrument.BALAFON -> p.copy(
            instrument = next, malletHardness = 0.62f + pitchNorm * 0.12f, strikePosition = 0.31f - pitchNorm * 0.08f,
            resonatorMix = 0.38f - pitchNorm * 0.10f, resonatorQ = 3.2f - pitchNorm * 0.5f,
            buzzAmount = 0.72f - pitchNorm * 0.18f, buzzThreshold = 0.09f, woodDamping = 0.28f,
            toneHz = 10200f + pitchNorm * 2200f, decayMs = 102f * regDecay
        )
    }.copy(
        resonatorDetune = 1f,
        vibMotorHz = 3.24f.takeIf { next == MalletInstrument.VIBRAPHONE },
        vibMotorDepth = null,
        material = MalletMaterial.standard(next),
        hasMembrane = false
    ).validated()
    val updatedName = kp.name.replace(Regex("^(MRB|XYL|BLF|CEL|KAL|MUB|VIB|HNP)\\b", RegexOption.IGNORE_CASE), next.shortLabel)
    kp.copy(name = updatedName, malletPatch = nextPatch, pcm = ShortArray(0), stereoPcm = null) to "MLT -> ${next.label.uppercase()}"
}

/** Cycles Balafon mirliton buzz depth on the selected `[MLT]` pad. */
fun RandomPadGeneratorViewModel.cycleSelectedPadMalletBuzz() = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch ?: return@transformSelectedPadPatch null
    if (!p.buzzControlAvailable) return@transformSelectedPadPatch null
    val steps = listOf(0.0f, 0.35f, 0.72f)
    val curIdx = steps.indices.minByOrNull { abs(steps[it] - p.buzzAmount) } ?: 0
    val next = steps[(curIdx + 1) % steps.size]
    val nextThreshold = when {
        next >= 0.60f -> 0.09f
        next > 0.02f -> 0.11f
        else -> p.buzzThreshold
    }
    val nextPatch = p.copy(buzzAmount = next, buzzThreshold = nextThreshold).validated()
    kp.copy(malletPatch = nextPatch, pcm = ShortArray(0), stereoPcm = null) to "MLT BUZZ -> ${(next * 100f).roundToInt()}%"
}

/** Cycles strike articulation on the selected `[MLT]` pad. */
fun RandomPadGeneratorViewModel.cycleSelectedPadMalletArticulation() = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch ?: return@transformSelectedPadPatch null
    val list = MalletArticulation.entries
    val next = list[(list.indexOf(p.articulation) + 1) % list.size]
    val nextPatch = p.copy(articulation = next).validated()
    val baseName = kp.name.removeSuffix(p.articulation.suffix)
    val suffix = next.suffix
    kp.copy(name = baseName + suffix, malletPatch = nextPatch, pcm = ShortArray(0),
        stereoPcm = null, preserveRenderedAudio = false) to "MLT ART -> ${next.label.uppercase()}"
}

/** Cycles stereo stage position on the selected `[MLT]` pad. */
fun RandomPadGeneratorViewModel.cycleSelectedPadMalletStage() = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch ?: return@transformSelectedPadPatch null
    val steps = listOf(-0.80f, -0.40f, 0.0f, 0.40f, 0.80f)
    val curIdx = steps.indices.minByOrNull { abs(steps[it] - p.stagePosition) } ?: 2
    val next = steps[(curIdx + 1) % steps.size]
    val nextPatch = p.copy(stagePosition = next).validated()
    kp.copy(malletPatch = nextPatch, pcm = ShortArray(0), stereoPcm = null) to "MLT STAGE -> ${nextPatch.stageLabel()}"
}

/** Cycles GLISS interval preset on the selected `[MLT]` pad. */
fun RandomPadGeneratorViewModel.cycleSelectedPadMalletGliss() = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch ?: return@transformSelectedPadPatch null
    val presets = MalletGlissPreset.entries
    val curIdx = presets.indexOfFirst { it.steps == p.glissSteps }
    val next = presets[(curIdx + 1) % presets.size]
    val nextPatch = p.copy(glissSteps = next.steps).validated()
    kp.copy(malletPatch = nextPatch, pcm = ShortArray(0), stereoPcm = null) to "MLT GLISS -> ${next.shortLabel}"
}

enum class HybridCycleTarget {
    BODY,
    TRANSIENT,
    NOISE,
    FILTER,
    FILTER_ENV,
    CLOCK,
    STROKE,
    WIRE,
    DEPTH,
    DENSITY,
    ROUGHNESS
}

/** Cycles one of the 3-layer mode selectors on the selected pad if it uses `[HYB]`. */
fun RandomPadGeneratorViewModel.cycleSelectedPadHybrid(target: HybridCycleTarget) = transformSelectedPadPatch { kp ->
    val p = kp.hybridPatch ?: return@transformSelectedPadPatch null
    fun step(value: Float) = if (value >= .999f) 0f else ((value * 10f + .001f).toInt() + 1) / 10f
    val (nextPatch, label) = when (target) {
        HybridCycleTarget.STROKE -> {
            if (p.strokes.isEmpty()) return@transformSelectedPadPatch null
            val next = (p.stroke + 1) % p.strokes.size
            p.copy(stroke = next) to "HYB -> ${p.strokes[next]}"
        }
        HybridCycleTarget.WIRE -> {
            val next = step(((p.modalQ - 8f) / 32f).coerceIn(0f, 1f))
            p.copy(modalQ = 8f + 32f * next) to "HYB WIRE -> ${(next * 100).toInt()}%"
        }
        HybridCycleTarget.DEPTH -> {
            val next = step(p.combMix)
            p.copy(combMix = next) to "HYB DEPTH -> ${(next * 100).toInt()}%"
        }
        HybridCycleTarget.DENSITY -> {
            val next = step(p.density)
            p.copy(density = next) to "HYB DENS -> ${(next * 100).toInt()}%"
        }
        HybridCycleTarget.ROUGHNESS -> {
            val next = step(p.roughness)
            p.copy(roughness = next) to "HYB ROUGH -> ${(next * 100).toInt()}%"
        }
        HybridCycleTarget.BODY -> {
            val modes = HybridBodyMode.entries
            val next = modes[(modes.indexOf(p.bodyMode) + 1) % modes.size]
            val tag = when (next) {
                HybridBodyMode.VA_SINE -> "SIN"
                HybridBodyMode.VA_TRI -> "TRI"
                HybridBodyMode.VA_SAW -> "SAW"
                HybridBodyMode.MODAL_COMB -> "MOD"
                HybridBodyMode.SUB_FOLD -> "FLD"
            }
            p.copy(bodyMode = next).validated() to "HYB BODY -> $tag"
        }
        HybridCycleTarget.TRANSIENT -> {
            val modes = HybridTransientMode.entries
            val next = modes[(modes.indexOf(p.transientMode) + 1) % modes.size]
            val tag = when (next) {
                HybridTransientMode.FM_2OP -> "FM2"
                HybridTransientMode.HP_CLICK -> "CLK"
                HybridTransientMode.NOISE_SNAP -> "SNP"
                HybridTransientMode.CHIRP_ZAP -> "ZAP"
            }
            p.copy(transientMode = next).validated() to "HYB ATK -> $tag"
        }
        HybridCycleTarget.NOISE -> {
            val modes = HybridNoiseMode.entries
            val next = modes[(modes.indexOf(p.noiseMode) + 1) % modes.size]
            val tag = next.tag
            p.copy(noiseMode = next).validated() to "HYB NOISE -> $tag"
        }
        HybridCycleTarget.FILTER -> {
            val modes = HybridFilterMode.entries
            val next = modes[(modes.indexOf(p.filterMode) + 1) % modes.size]
            p.copy(filterMode = next).validated() to "HYB FLT -> ${next.name}"
        }
        HybridCycleTarget.FILTER_ENV -> {
            val presets = floatArrayOf(0f, 12f, 24f, 36f, -12f, -24f)
            val idx = presets.indexOfFirst { kotlin.math.abs(it - p.filterEnvSemi) < 1f }
            val next = presets[(idx + 1) % presets.size]
            val label = if (next > 0f) "+${next.toInt()}st" else "${next.toInt()}st"
            p.copy(filterEnvSemi = next).validated() to "HYB FENV -> $label"
        }
        HybridCycleTarget.CLOCK -> {
            val presets = floatArrayOf(48000f, 32000f, 26040f, 20000f, 14000f)
            val idx = presets.indexOfFirst { kotlin.math.abs(it - p.sampleRateReductionHz) < 1000f }
            val next = presets[(idx + 1) % presets.size]
            p.copy(sampleRateReductionHz = next).validated() to "HYB CLK -> ${(next / 1000f).toInt()}K"
        }
    }
    kp.copy(hybridPatch = nextPatch, pcm = ShortArray(0), stereoPcm = null, preserveRenderedAudio = false) to label
}

/** Cycles [AdditiveSpectralMode] on the selected pad if it uses `[ADD]`. */
fun RandomPadGeneratorViewModel.cycleSelectedPadAdditiveMode() = transformSelectedPadPatch { kp ->
    val p = kp.additivePatch ?: return@transformSelectedPadPatch null
    val modes = AdditiveSpectralMode.entries
    val nextMode = modes[(modes.indexOf(p.spectralMode) + 1) % modes.size]
    val nextPatch = p.copy(spectralMode = nextMode).validated()
    kp.copy(additivePatch = nextPatch, pcm = ShortArray(0)) to "ADD MODE -> ${nextMode.label.uppercase()}"
}

/** Cycles formant depth on the selected pad if it uses `[ADD]`. */
fun RandomPadGeneratorViewModel.cycleSelectedPadAddFormant() = transformSelectedPadPatch { kp ->
    val p = kp.additivePatch ?: return@transformSelectedPadPatch null
    val steps = listOf(0.0f, 0.42f, 0.80f)
    val curIdx = steps.indexOfFirst { abs(it - p.formantDepth) < 0.14f }
    val next = steps[(if (curIdx >= 0) curIdx + 1 else 1) % steps.size]
    val nextPatch = p.copy(formantDepth = next).validated()
    kp.copy(additivePatch = nextPatch, pcm = ShortArray(0)) to "ADD FORMANT -> ${(next * 100f).roundToInt()}%"
}

/** Cycles odd/even harmonic balance on the selected pad if it uses `[ADD]`. */
fun RandomPadGeneratorViewModel.cycleSelectedPadAddOddEven() = transformSelectedPadPatch { kp ->
    val p = kp.additivePatch ?: return@transformSelectedPadPatch null
    val steps = listOf(0.0f, -0.70f, 0.70f)
    val curIdx = steps.indexOfFirst { abs(it - p.oddEvenBalance) < 0.25f }
    val next = steps[(if (curIdx >= 0) curIdx + 1 else 1) % steps.size]
    val nextPatch = p.copy(oddEvenBalance = next).validated()
    val label = when {
        next < -0.3f -> "ODD"
        next > 0.3f -> "EVEN"
        else -> "BAL"
    }
    kp.copy(additivePatch = nextPatch, pcm = ShortArray(0)) to "ADD HARM -> $label"
}

/** Cycles [ChipWaveform] on the selected pad if it uses `[CHP]`. */
fun RandomPadGeneratorViewModel.cycleSelectedPadChipWaveform() = transformSelectedPadPatch { kp ->
    val p = kp.chipPatch ?: return@transformSelectedPadPatch null
    val waves = when {
        p.dmgApu -> ChipWaveform.entries.filter(DmgChipKit::supports)
        p.megaDrivePsg -> ChipWaveform.entries.filter(MegaDrivePsgKit::supports)
        p.sid6581 -> ChipWaveform.entries.filter(Sid6581Kit::supports)
        p.sid8580 -> ChipWaveform.entries.filter(Sid8580Kit::supports)
        p.saa1099 -> ChipWaveform.entries.filter(Saa1099Kit::supports)
        p.amigaPaula -> ChipWaveform.entries.filter(AmigaPaulaKit::supports)
        p.pokeyProgramVersion != 0 -> ChipWaveform.entries.filter(AtariPokeyKit::supports)
        p.ay38910 -> ChipWaveform.entries.filter(Ay38910Kit::supports)
        p.huc6280 -> ChipWaveform.entries.filter(Huc6280Kit::supports)
        p.nesProgramVersion != 0 -> ChipWaveform.entries.filter(NesChipKit::supports)
        else -> ChipWaveform.entries
    }
    val nextWave = waves[(waves.indexOf(p.waveform) + 1) % waves.size]
    val nextNoise = if (!p.megaDrivePsg && !p.sid6581 && p.pokeyProgramVersion == 0 &&
        nextWave == ChipWaveform.HYBRID_TRI_LFSR && p.noiseMix < 0.25f
    ) 0.55f else p.noiseMix
    val nextPatch = p.copy(
        waveform = nextWave,
        noiseMix = nextNoise,
        lfsr7Bit = (nextWave == ChipWaveform.LFSR_7BIT)
    ).validated()
    val label = if (p.usesRegisterChip) chipWaveformTag(nextPatch) else nextWave.label.uppercase()
    kp.copy(chipPatch = nextPatch, pcm = ShortArray(0)) to "CHP WAVE -> $label"
}

/** Cycles tracker DAC bit depth (3/4/6/8-bit) on the selected pad if it uses `[CHP]`. */
fun RandomPadGeneratorViewModel.cycleSelectedPadChipBitDepth() = transformSelectedPadPatch { kp ->
    val p = kp.chipPatch ?: return@transformSelectedPadPatch null
    if (p.usesRegisterChip) return@transformSelectedPadPatch null
    val depths = listOf(3, 4, 6, 8)
    val curIdx = depths.indexOf(p.bitDepth)
    val nextDepth = depths[(if (curIdx >= 0) curIdx + 1 else 1) % depths.size]
    val nextPatch = p.copy(bitDepth = nextDepth).validated()
    kp.copy(chipPatch = nextPatch, pcm = ShortArray(0)) to "CHP DAC -> ${nextDepth}-BIT"
}

/** Cycles hardware frame clock / C64 SID 6581 nonlinear filter mode on the selected pad if it uses `[CHP]`. */
fun RandomPadGeneratorViewModel.cycleSelectedPadChipClockMode() = transformSelectedPadPatch { kp ->
    val p = kp.chipPatch ?: return@transformSelectedPadPatch null
    val nextPatch = when {
        p.usesRegisterChip -> return@transformSelectedPadPatch null
        p.sidNonlinearFilter -> p.copy(tickRateHz = 60f, sidNonlinearFilter = false)
        p.tickRateHz <= 0.5f -> p.copy(tickRateHz = 60f, sidNonlinearFilter = true, resonance = maxOf(p.resonance, 2.4f))
        p.tickRateHz >= 100f -> p.copy(tickRateHz = 0f, sidNonlinearFilter = false)
        else -> p.copy(tickRateHz = 120f, sidNonlinearFilter = false)
    }.validated()
    kp.copy(chipPatch = nextPatch, pcm = ShortArray(0)) to "CHP CLK -> ${chipClockModeTag(nextPatch)}"
}


private fun RandomPadGeneratorViewModel.transformSelectedPadPatch(
    transform: (KitPad) -> Pair<KitPad, String>?
) {
    val snap = _state.value
    if (snap.isExporting || !isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val slot = snap.activePads.getOrNull(padIdx) ?: return
    if (slot.isEmptyCollectorSlot()) return

    reshapeJobs.remove(tab)?.cancel()
    tweakJob?.cancel()
    tweakJob = launchRender launch@{
        val checkCancel: () -> Unit = { ensureActive() }
        val (updatedKitPad, label) = transform(slot.kitPad) ?: return@launch
        ensureActive()
        val normalizedUpdated = if (updatedKitPad.pcm.isEmpty() && KitShaper.hasPatch(updatedKitPad)) {
            updatedKitPad.copy(preserveRenderedAudio = false)
        } else updatedKitPad
        val shaped = KitShaper.shapeEditedPad(
            pad = normalizedUpdated,
            dynamics = snap.dynamicsMode,
            tailLimit = snap.tailLimitMode,
            seed = (padIdx + 1) * 7919,
            masterColor = snap.masterColorMode,
            checkCancelled = checkCancel
        )
        ensureActive()
        val applied = withContext(Dispatchers.Main.immediate) {
            commitSinglePadEdit(tab, collectorBankIdx, padIdx, slot, shaped, label)
        }
        if (applied) {
            previewPlayer.playPad(shaped)
            persistAsync()
        }
    }
}

fun RandomPadGeneratorViewModel.rerollPad(padIndex: Int) {
    val idx = padIndex.coerceIn(0, 15)
    _state.update { it.copy(selectedPadIndex = idx) }
    rerollSelectedPad()
}

fun RandomPadGeneratorViewModel.mutatePad(padIndex: Int) {
    val idx = padIndex.coerceIn(0, 15)
    _state.update { it.copy(selectedPadIndex = idx) }
    mutateSelectedPad()
}

fun RandomPadGeneratorViewModel.rerollSelectedPad() {
    val snap = _state.value
    if (snap.isExporting) return
    val tab = snap.activeTab.takeIf { it in VALID_ENGINE_TABS } ?: return
    if (tab == VintageDrumSynth.TAB) {
        _state.update { it.copy(statusMessage = "OLD KITS ARE FIXED HARDWARE BANKS") }
        return
    }
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val originalSlot = snap.activePads.getOrNull(padIdx) ?: return
    if (originalSlot.isLocked) {
        _state.update { it.copy(statusMessage = "UNLOCK PAD ${padIdx + 1} TO REROLL") }
        return
    }
    reshapeJobs.remove(tab)?.cancel()
    tweakJob?.cancel()
    tweakJob = launchRender launch@{
        val rng = Random(System.nanoTime())
        val checkCancel: () -> Unit = { ensureActive() }
        val activeSet = emptySet<Int>()
        val rawPad = if (tab == MalletBarSynth.TAB) {
            val pad = originalSlot.kitPad
            val patch = pad.malletPatch ?: return@launch
            // Keep the tuned bar, its cabinet and its articulation, even in a mixed kit.
            pad.copy(malletPatch = patch.rerollStrike(rng), pcm = ShortArray(0),
                stereoPcm = null, preserveRenderedAudio = false)
        } else when (tab) {
            1 -> Sub808KitGenerator.generateRandom808Kit(
                if (snap.selected808Genre != Sub808Genre.ANY) snap.selected808Genre else snap.resolved808Genre,
                snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel
            )
            2 -> FmDrumSynth.generateRandomFmKit(
                if (snap.selectedFmGenre != FmDrumGenre.ANY) snap.selectedFmGenre else snap.resolvedFmGenre,
                snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel
            )
            3 -> HybridDrumSynth.generateAtTempo(
                if (snap.selectedHybridGenre != HybridDrumGenre.ANY) snap.selectedHybridGenre else snap.resolvedHybridGenre,
                snap.rootNote, snap.selectedScale, rng, activeSet, snap.kitBpmOverride, checkCancelled = checkCancel
            )
            4 -> ChipDrumSynth.generateRandomChipKit(
                if (snap.selectedChipGenre != ChipDrumGenre.ANY) snap.selectedChipGenre else snap.resolvedChipGenre,
                snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel
            )
            5 -> AdditiveDrumSynth.generateRandomAdditiveKit(
                if (snap.selectedAdditiveGenre != AdditiveDrumGenre.ANY) snap.selectedAdditiveGenre else snap.resolvedAdditiveGenre,
                snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel
            )
            7 -> HandPercSynth.generateRandomPercKit(
                if (snap.selectedPercGenre != HandPercGenre.ANY) snap.selectedPercGenre else snap.resolvedPercGenre,
                snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel
            )
            DrumHitBank.BASS_DRUM.tab -> {
                val t = snap.kitTuning[tab]
                DrumHitBank.BASS_DRUM.generate(t?.rootNote ?: snap.rootNote, t?.scale ?: snap.selectedScale, rng, checkCancel)
            }
            DrumHitBank.SNARE_DRUM.tab -> {
                val t = snap.kitTuning[tab]
                DrumHitBank.SNARE_DRUM.generate(t?.rootNote ?: snap.rootNote, t?.scale ?: snap.selectedScale, rng, checkCancel)
            }
            DrumHitBank.COWBELL.tab -> {
                val t = snap.kitTuning[tab]
                DrumHitBank.COWBELL.generate(t?.rootNote ?: snap.rootNote, t?.scale ?: snap.selectedScale, rng, checkCancel)
            }
            DrumHitBank.HI_HAT.tab -> {
                val t = snap.kitTuning[tab]
                DrumHitBank.HI_HAT.generate(t?.rootNote ?: snap.rootNote, t?.scale ?: snap.selectedScale, rng, checkCancel)
            }
            DrumHitBank.HANDCLAP.tab -> {
                val t = snap.kitTuning[tab]
                DrumHitBank.HANDCLAP.generate(t?.rootNote ?: snap.rootNote, t?.scale ?: snap.selectedScale, rng, checkCancel)
            }
            ReggaeSkankSynth.TAB -> {
                val t = snap.kitTuning[tab]
                val g = snap.selectedSkankGenre.takeIf { it != ReggaeSkankGenre.ANY } ?: snap.resolvedSkankGenre
                ReggaeSkankSynth.generateKit(g, t?.rootNote ?: snap.rootNote, t?.scale ?: snap.selectedScale, rng, emptySet(), checkCancel)
            }
            SfxSynth.TAB -> {
                val t = snap.kitTuning[tab]
                val g = snap.selectedSfxGenre.takeIf { it != SfxGenre.ANY } ?: snap.resolvedSfxGenre
                SfxSynth.generateKit(g, t?.rootNote ?: snap.rootNote, t?.scale ?: snap.selectedScale, rng, emptySet(), checkCancel)
            }
            ArcadeSynth.TAB -> {
                val t = snap.kitTuning[tab]
                val g = snap.selectedArcadeGenre.takeIf { it != ArcadeGenre.ANY } ?: snap.resolvedArcadeGenre
                ArcadeSynth.generateKit(g, t?.rootNote ?: snap.rootNote, t?.scale ?: snap.selectedScale, rng, emptySet(), checkCancel)
            }
            GlitchSynth.TAB -> {
                val t = snap.kitTuning[tab]
                val g = snap.selectedGlitchGenre.takeIf { it != GlitchGenre.ANY } ?: snap.resolvedGlitchGenre
                GlitchSynth.generateKit(g, t?.rootNote ?: snap.rootNote, t?.scale ?: snap.selectedScale, rng, emptySet(), checkCancel)
            }
            12 -> MembraneDrumSynth.generateRandomMembraneKit(
                if (snap.selectedMembraneGenre != MembraneDrumGenre.ANY) snap.selectedMembraneGenre else snap.resolvedMembraneGenre,
                snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel
            )
            17 -> AfricanPercSynth.generateRandomAfricanPercKit(
                if (snap.selectedAfricanPercGenre != AfricanPercGenre.ANY) snap.selectedAfricanPercGenre else snap.resolvedAfricanPercGenre,
                snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel
            )
            18 -> AsianPercSynth.generateRandomAsianPercKit(
                if (snap.selectedAsianPercGenre != AsianPercGenre.ANY) snap.selectedAsianPercGenre else snap.resolvedAsianPercGenre,
                snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel
            )
            VintageDrumSynth.TAB -> {
                val effectiveVintage = snap.selectedVintageDrumGenre.takeIf { it != VintageDrumGenre.ANY }
                    ?: snap.resolvedVintageDrumGenre
                val resolvedVintage = VintageDrumSynth.resolveGenre(
                    effectiveVintage,
                    Random(System.nanoTime() xor 0x404B00)
                )
                VintageDrumSynth.generateRandomKit(
                    resolvedVintage,
                    rng, activePadIndices = emptySet(), checkCancelled = checkCancel
                ).second
            }
            else -> {
                val flavor = if (snap.selectedDrumGenre != KitFlavor.RANDOM) snap.selectedDrumGenre else snap.resolvedDrumGenre
                if (flavor.isFixedPreset) {
                    _state.update { it.copy(statusMessage = "FIXED PRESET • USE KNOBS OR SWITCH GENRE TO REROLL") }
                    return@launch
                }
                KitGenerator.generateRandomKit(flavor, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
            }
        }.getOrNull(padIdx) ?: return@launch
        ensureActive()
        val shaped = KitShaper.shapeKit(
            pads = listOf(rawPad),
            dynamics = snap.dynamicsMode,
            tailLimit = snap.tailLimitMode,
            seed = rng.nextInt(),
            masterColor = snap.masterColorMode,
            previewStandardRate = true,
            checkCancelled = checkCancel
        ).first()
        ensureActive()
        val msg = "REROLL %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase(Locale.ROOT))
        val applied = withContext(Dispatchers.Main.immediate) {
            commitSinglePadEdit(tab, -1, padIdx, originalSlot, shaped, msg)
        }
        if (applied) {
            previewPlayer.playPad(shaped)
            persistAsync()
        }
    }
}

fun RandomPadGeneratorViewModel.mutateSelectedPad() {
    val snap = _state.value
    if (snap.isExporting) return
    if (!isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    if (tab == VintageDrumSynth.TAB) {
        _state.update { it.copy(statusMessage = "OLD KITS ARE FIXED HARDWARE BANKS") }
        return
    }
    val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val slot = snap.activePads.getOrNull(padIdx) ?: return
    if (slot.isEmptyCollectorSlot()) return
    if (slot.isLocked) {
        _state.update { it.copy(statusMessage = "UNLOCK PAD ${padIdx + 1} TO MUTATE") }
        return
    }
    tweakJob?.cancel()
    tweakJob = launchRender launch@{
        val rng = Random(System.nanoTime())
        val checkCancel: () -> Unit = { ensureActive() }
        val passes = snap.mutateIntensity.passes
        val target = snap.mutationTarget
        if (slot.kitPad.vintageDrumPatch != null) {
            _state.update { it.copy(statusMessage = "OLD KITS ARE FIXED HARDWARE BANKS") }
            return@launch
        }
        val held = snap.mutationLocks[snap.activeUndoKey].orEmpty()
        val locks = if (held.isEmpty()) held else SynthKnobBank.knobsForPad(slot.kitPad).map { it.id }.intersect(held)
        if (target != MutationTarget.ALL || locks.isNotEmpty()) {
            val original = padHistory.comparePair(tab, collectorBankIdx, padIdx, slot.kitPad)?.first
            var candidate = PadMutation.edit(slot.kitPad, target, passes, rng, original, locks, snap.mutationPercent)
            // A rounded/discrete knob can land on the same value. Retry before rendering.
            if (candidate == null && target != MutationTarget.MORPH && target != MutationTarget.RESTORE) {
                ensureActive()
                candidate = PadMutation.edit(slot.kitPad, target, passes, rng, original, locks, snap.mutationPercent)
            }
            val edit = candidate
            if (edit == null) {
                _state.update { it.copy(statusMessage = "${target.name} UNAVAILABLE • CHECK LOCKS OR CHANGE TARGET") }
                return@launch
            }
            val result = if (target == MutationTarget.RESTORE) edit else KitShaper.shapeEditedPad(
                edit, snap.dynamicsMode, snap.tailLimitMode, (padIdx + 1) * 7919, snap.masterColorMode,
                previewStandardRate = true, checkCancelled = checkCancel
            )
            ensureActive()
            withContext(Dispatchers.Main.immediate) {
                if (commitSinglePadEdit(tab, collectorBankIdx, padIdx, slot, result, "${target.name} • PAD ${padIdx + 1}")) {
                    if (target == MutationTarget.RESTORE) _state.update { it.copy(mutationMode = MutationTarget.ALL, mutationHistoryKey = null) }
                    previewPlayer.playPad(result)
                    persistAsync()
                }
            }
            return@launch
        }
        var workingPad = slot.kitPad
        var newSeed = 0
        repeat(passes) { pass ->
            ensureActive()
            newSeed = (rng.nextLong() and 0x7FFFFFFF).toInt()
            // Choose one HYB articulation on the final pass. Repeated changes
            // could land back on the original stroke during a WILD mutation.
            val allowArticulation = if (workingPad.hybridPatch != null) {
                pass == passes - 1 && snap.mutateIntensity != MutateIntensity.SUBTLE
            } else snap.mutateIntensity == MutateIntensity.WILD
            workingPad = PadTweakEngine.mutatePad(
                kp = workingPad,
                tab = tab,
                canChangeArticulation = !snap.isHiHatTab && allowArticulation,
                strength = when (snap.mutateIntensity) {
                    MutateIntensity.SUBTLE -> .38f
                    MutateIntensity.MEDIUM -> .82f
                    MutateIntensity.WILD -> 1.15f
                },
                rng = rng,
                newSeed = newSeed,
                checkCancel = checkCancel
            )
            ensureActive()
        }
        val mutatedPad = workingPad
        ensureActive()
        val normalizedMutated = if (mutatedPad.pcm.isEmpty() && KitShaper.hasPatch(mutatedPad)) {
            mutatedPad.copy(preserveRenderedAudio = false)
        } else mutatedPad
        val shaped = KitShaper.shapeEditedPad(
            pad = normalizedMutated,
            dynamics = snap.dynamicsMode,
            tailLimit = snap.tailLimitMode,
            seed = newSeed,
            masterColor = snap.masterColorMode,
            previewStandardRate = true,
            checkCancelled = checkCancel
        )
        ensureActive()
        val msg = "MUTATE %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase(Locale.ROOT))
        val applied = withContext(Dispatchers.Main.immediate) {
            commitSinglePadEdit(tab, collectorBankIdx, padIdx, slot, shaped, msg)
        }
        if (applied) {
            previewPlayer.playPad(shaped)
            persistAsync()
        }
    }
}
