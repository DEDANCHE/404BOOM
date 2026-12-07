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

/** Pad-local editing, undo, reroll and mutate operations for the generator ViewModel. */
internal fun RandomPadGeneratorViewModel.clearPadUndoForTab(tab: Int, collectorBankIdx: Int? = null, padIdx: Int? = null) {
    val matches: (PadUndoKey) -> Boolean = { k ->
        k.tab == tab &&
            (collectorBankIdx == null || k.collectorBankIndex == collectorBankIdx) &&
            (padIdx == null || k.padIndex == padIdx)
    }
    val snapshot = synchronized(padUndoLock) {
        val removedOrig = padUndoOriginals.keys.removeAll(matches)
        val removedAb = padAbEdited.keys.removeAll(matches)
        if (removedOrig || removedAb) {
            padUndoOriginals.keys.toSet() to padAbEdited.keys.toSet()
        } else {
            null
        }
    } ?: return
    _state.update {
        it.copy(
            padUndoKeys = snapshot.first,
            padAbOriginalKeys = snapshot.second
        )
    }
}

/** Toggles A (original before edit) / B (current edited pad) for the selected pad. */
fun RandomPadGeneratorViewModel.toggleSelectedPadAB() {
    val snap = _state.value
    if (!isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val key = PadUndoKey(tab, collectorBankIdx, padIdx)
    val currentSlot = snap.activePads.getOrNull(padIdx) ?: return
    tweakJob?.cancel()
    val (targetPad, msg, abKeysSnapshot, prevAbEntry) = synchronized(padUndoLock) {
        val orig = padUndoOriginals[key] ?: return
        val currentlyComparingA = key in padAbEdited
        if (currentlyComparingA) {
            val removed = padAbEdited.remove(key) ?: return
            Quad(removed, "A/B [B: EDITED] PAD %02d".format(Locale.ROOT, padIdx + 1), padAbEdited.keys.toSet(), removed)
        } else {
            val saved = currentSlot.kitPad.deepCopyAudio()
            padAbEdited[key] = saved
            Quad(orig.deepCopyAudio(), "A/B [A: ORIGINAL] PAD %02d".format(Locale.ROOT, padIdx + 1), padAbEdited.keys.toSet(), null)
        }
    }
    val applied = commitSinglePadEdit(
        tab, collectorBankIdx, padIdx, currentSlot, targetPad, msg,
        recordUndo = false,
        padAbKeysOverride = abKeysSnapshot
    )
    if (applied) {
        previewPlayer.playPad(targetPad, allowLive = (_state.value.masterColorMode == MasterColorMode.CLEAN))
    } else {
        synchronized(padUndoLock) {
            if (prevAbEntry != null) padAbEdited[key] = prevAbEntry else padAbEdited.remove(key)
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

/** Restores the selected pad to its pre-edit snapshot and clears its undo entry. */
fun RandomPadGeneratorViewModel.undoSelectedPadEdit() {
    val snap = _state.value
    if (!isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val key = PadUndoKey(tab, collectorBankIdx, padIdx)
    val currentSlot = snap.activePads.getOrNull(padIdx) ?: return
    tweakJob?.cancel()
    val (orig, prevAb, undoSnapshot, abSnapshot) = synchronized(padUndoLock) {
        val removedOrig = padUndoOriginals.remove(key) ?: return
        val removedAb = padAbEdited.remove(key)
        Quad(removedOrig, removedAb, padUndoOriginals.keys.toSet(), padAbEdited.keys.toSet())
    }
    val restored = orig.deepCopyAudio()
    val msg = "UNDO PAD %02d: %s".format(Locale.ROOT, padIdx + 1, restored.name.uppercase(Locale.ROOT))
    val applied = commitSinglePadEdit(
        tab, collectorBankIdx, padIdx, currentSlot, restored, msg,
        recordUndo = false,
        padUndoKeysOverride = undoSnapshot,
        padAbKeysOverride = abSnapshot
    )
    if (applied) {
        previewPlayer.playPad(restored, allowLive = (_state.value.masterColorMode == MasterColorMode.CLEAN))
        persistAsync()
    } else {
        synchronized(padUndoLock) {
            padUndoOriginals[key] = orig
            if (prevAb != null) padAbEdited[key] = prevAb
        }
    }
}

/** Remembers the last chosen SP-404 bank letter across sessions. */
fun RandomPadGeneratorViewModel.recordLastExportBank(bank: Char) {
    if (bank !in 'A'..'J') return
    if (_state.value.lastExportBank == bank) return
    _state.update { it.copy(lastExportBank = bank) }
    persistAsync()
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
        val next = when (tab) {
            1 -> st.copy(sub808Pads = updatedPads, statusMessage = statusMessage)
            2 -> st.copy(fmPads = updatedPads, statusMessage = statusMessage)
            3 -> st.copy(modalPads = updatedPads, statusMessage = statusMessage)
            4 -> st.copy(chipPads = updatedPads, statusMessage = statusMessage)
            5 -> st.copy(additivePads = updatedPads, statusMessage = statusMessage)
            7 -> st.copy(percPads = updatedPads, statusMessage = statusMessage)
            21 -> st.copy(sfx2Pads = updatedPads, statusMessage = statusMessage)
            CuicaBank.TAB -> st.copy(cuicaPads = updatedPads, statusMessage = statusMessage)
            ClavesGuiroBank.TAB -> st.copy(clavesGuiroPads = updatedPads, statusMessage = statusMessage)
            DrumHitBank.BASS_DRUM.tab -> st.copy(bassDrumPads = updatedPads, statusMessage = statusMessage)
            DrumHitBank.SNARE_DRUM.tab -> st.copy(snareDrumPads = updatedPads, statusMessage = statusMessage)
            DrumHitBank.COWBELL.tab -> st.copy(cowbellAgogoPads = updatedPads, statusMessage = statusMessage)
            DrumHitBank.HI_HAT.tab -> st.copy(hiHatPads = updatedPads, statusMessage = statusMessage)
            DrumHitBank.HANDCLAP.tab -> st.copy(handclapPads = updatedPads, statusMessage = statusMessage)
            12 -> st.copy(membranePads = updatedPads, statusMessage = statusMessage)
            17 -> st.copy(africanPercPads = updatedPads, statusMessage = statusMessage)
            18 -> st.copy(asianPercPads = updatedPads, statusMessage = statusMessage)
            MalletBarSynth.TAB -> st.copy(malletPads = updatedPads, statusMessage = statusMessage)
            VintageDrumSynth.TAB -> st.copy(vintageDrumPads = updatedPads, statusMessage = statusMessage)
            20 -> {
                val banks = st.collectorBanks.toMutableList()
                if (collectorBankIdx !in banks.indices) return@update st
                banks[collectorBankIdx] = updatedPads
                val candidate = st.withCollectorAudio(banks, statusMessage)
                if (candidate.collectorBanks === st.collectorBanks) return@update candidate
                candidate
            }
            else -> st.copy(drumPads = updatedPads, statusMessage = statusMessage)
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
        if (tab != 20) updatedListForHistory = updatedPads
        next
    }
    if (applied && recordUndo) {
        val prev = previousPadForUndo
        if (prev != null && prev.pcm.isNotEmpty()) {
            val key = PadUndoKey(tab, collectorBankIdx, padIdx)
            val snapshot = synchronized(padUndoLock) {
                if (key !in padUndoOriginals) {
                    padUndoOriginals[key] = prev.deepCopyAudio()
                }
                padAbEdited.remove(key)
                padUndoOriginals.keys.toSet() to padAbEdited.keys.toSet()
            }
            _state.update {
                it.copy(
                    padUndoKeys = snapshot.first,
                    padAbOriginalKeys = snapshot.second
                )
            }
        }
    }
    updatedListForHistory?.let { updateHistoryForTab(tab, it) }
    return applied
}

fun RandomPadGeneratorViewModel.tweakSelectedVintageSampleVoice(
    pitchDelta: Float = 0f,
    levelDelta: Float = 0f,
    hatDecayDelta: Float = 0f,
    attackDeltaMs: Float = 0f,
    bendDeltaSemis: Float = 0f,
    toggleReverse: Boolean = false
) {
    val snap = _state.value
    val slot = snap.activePads.getOrNull(snap.selectedPadIndex) ?: return
    val patch = slot.kitPad.vintageDrumPatch?.takeIf { it.usesSampleBank } ?: return
    val updated = patch.copy(
        pitchSemitones = patch.pitchSemitones + pitchDelta,
        attackMs = patch.attackMs + attackDeltaMs,
        decayScale = patch.decayScale + hatDecayDelta,
        pitchEnvSemitones = patch.pitchEnvSemitones + bendDeltaSemis,
        reverse = if (toggleReverse) !patch.reverse else patch.reverse,
        level = patch.level + levelDelta
    ).validated()
    if (updated == patch) return
    val label = "${VintageDrumSynth.presetInfo(patch.presetId).machineTag} VOICE ADJUSTED"
    fun adjusted(pad: KitPad, replacement: VintageDrumPatch): KitPad = pad.copy(
        vintageDrumPatch = replacement,
        pcm = ShortArray(0),
        stereoPcm = null,
        preserveRenderedAudio = false
    )
    if (!snap.isVintageDrumTab) {
        transformSelectedPadPatch { pad ->
            if (pad.vintageDrumPatch != patch) return@transformSelectedPadPatch null
            adjusted(pad, updated) to label
        }
        return
    }

    val channel = VintageDrumSynth.presetInfo(patch.presetId).muteGroup
    val linn = LinnDrumSampleBank.contains(patch.presetId)
    val drumulator = DrumulatorSampleBank.contains(patch.presetId)
    val rx5 = Rx5SampleBank.contains(patch.presetId)
    val tr505 = Tr505SampleBank.contains(patch.presetId)
    val tr707 = Tr707SampleBank.contains(patch.presetId)
    val tr727 = Tr727SampleBank.contains(patch.presetId)
    val rz1 = Rz1SampleBank.contains(patch.presetId)
    val drumtraks = DrumtraksSampleBank.contains(patch.presetId)
    val sp12 = Sp12SampleBank.contains(patch.presetId)
    val knob = LinnDrumSampleBank.tuningKnob(patch.presetId)
    val affected = snap.vintageDrumPads.mapNotNull { candidate ->
        val other = candidate.kitPad.vintageDrumPatch?.takeIf {
            it.usesSampleBank && it.machineId == patch.machineId
        } ?: return@mapNotNull null
        val sameChannel = VintageDrumSynth.presetInfo(other.presetId).muteGroup == channel
        val sharesTuning = when {
            linn -> knob != 0 && LinnDrumSampleBank.tuningKnob(other.presetId) == knob
            drumulator || tr505 || tr707 || tr727 || rz1 -> false
            rx5 || drumtraks || sp12 -> candidate.index == slot.index
            else -> sameChannel
        }
        val sharesLevel = when {
            linn -> LinnDrumSampleBank.sharesLevel(patch.presetId, other.presetId)
            drumulator || rx5 || tr505 || rz1 || drumtraks || sp12 -> candidate.index == slot.index
            tr707 || tr727 -> candidate.index == slot.index || (channel != 0 && sameChannel)
            else -> sameChannel
        }
        val replacement = other.copy(
            pitchSemitones = if (sharesTuning && pitchDelta != 0f) updated.pitchSemitones else other.pitchSemitones,
            attackMs = if (candidate.index == slot.index && attackDeltaMs != 0f) updated.attackMs else other.attackMs,
            decayScale = if (candidate.index == slot.index && hatDecayDelta != 0f) updated.decayScale else other.decayScale,
            pitchEnvSemitones = if (candidate.index == slot.index && bendDeltaSemis != 0f) updated.pitchEnvSemitones else other.pitchEnvSemitones,
            reverse = if (candidate.index == slot.index && toggleReverse) updated.reverse else other.reverse,
            level = if (sharesLevel && levelDelta != 0f) updated.level else other.level
        ).validated()
        if (replacement == other) null else candidate to adjusted(candidate.kitPad, replacement)
    }
    if (affected.isEmpty()) return
    tweakJob?.cancel()
    tweakJob = launchRender {
        val rerendered = KitShaper.shapeKit(
            pads = affected.map { it.second },
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 0,
            checkCancelled = { ensureActive() }
        ).associateBy { it.padIndex }
        ensureActive()
        val applied = withContext(Dispatchers.Main.immediate) {
            val current = _state.value
            if (!current.isVintageDrumTab ||
                affected.any { (original, _) -> current.vintageDrumPads.getOrNull(original.index) !== original }
            ) {
                return@withContext false
            }
            val pads = current.vintageDrumPads.map { old ->
                rerendered[old.index]?.let { old.copy(kitPad = it) } ?: old
            }
            val undoSnapshot = synchronized(padUndoLock) {
                for ((original, _) in affected) {
                    if (original.kitPad.pcm.isNotEmpty()) {
                        val key = PadUndoKey(VintageDrumSynth.TAB, -1, original.index)
                        if (key !in padUndoOriginals) {
                            padUndoOriginals[key] = original.kitPad.deepCopyAudio()
                        }
                        padAbEdited.remove(key)
                    }
                }
                padUndoOriginals.keys.toSet() to padAbEdited.keys.toSet()
            }
            _state.update {
                it.copy(
                    vintageDrumPads = pads,
                    padUndoKeys = undoSnapshot.first,
                    padAbOriginalKeys = undoSnapshot.second,
                    statusMessage = label
                )
            }
            updateHistoryForTab(VintageDrumSynth.TAB, pads)
            true
        }
        if (applied) {
            rerendered[slot.index]?.let { previewPlayer.playPad(it) }
            persistAsync()
        }
    }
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
    if (!isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val slot = snap.activePads.getOrNull(padIdx) ?: return
    if (slot.isEmptyCollectorSlot()) return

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
        val shaped = KitShaper.shapeKit(
            pads = listOf(normalizedUpdated),
            dynamics = snap.dynamicsMode,
            tailLimit = snap.tailLimitMode,
            seed = (padIdx + 1) * 7919,
            masterColor = snap.masterColorMode,
            checkCancelled = checkCancel
        ).first()
        ensureActive()
        val msg = "TWK %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase(Locale.ROOT))
        val applied = withContext(Dispatchers.Main.immediate) {
            commitSinglePadEdit(tab, collectorBankIdx, padIdx, slot, shaped, msg)
        }
        if (applied) {
            previewPlayer.playPad(shaped, allowLive = (_state.value.masterColorMode == MasterColorMode.CLEAN))
            persistAsync()
        }
    }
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
        previewPlayer.playPad(updatedPad, allowLive = (_state.value.masterColorMode == MasterColorMode.CLEAN))
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.cycleSelectedPadFm(parameter: FmPadParameter, operator: Int) = transformSelectedPadPatch { kp ->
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
            2 -> p.copy(mod1FixedHz = 0f, mod1Ratio = nextFmRatio(p.mod1Ratio))
            3 -> p.copy(mod2FixedHz = 0f, mod2Ratio = nextFmRatio(p.mod2Ratio))
            else -> p.copy(op4FixedHz = 0f, op4Ratio = nextFmRatio(p.op4Ratio))
        }
        FmPadParameter.FIXED -> when (operator) {
            2 -> p.copy(mod1FixedHz = nextFmFixedHz(p.mod1FixedHz))
            3 -> p.copy(mod2FixedHz = nextFmFixedHz(p.mod2FixedHz))
            else -> p.copy(op4FixedHz = nextFmFixedHz(p.op4FixedHz))
        }
        FmPadParameter.INDEX -> when (operator) {
            2 -> p.copy(mod1Index = nextFmIndex(p.mod1Index))
            3 -> p.copy(mod2Index = nextFmIndex(p.mod2Index))
            else -> p.copy(op4Index = nextFmIndex(p.op4Index))
        }
        FmPadParameter.SHELL -> p.copy(snareShellGain = nextTimbreValue(p.snareShellGain ?: .66f, 0f, .30f, .55f, .82f, 1.1f, 1.4f))
        FmPadParameter.WIRES -> p.copy(snareWireGain = nextTimbreValue(p.snareWireGain ?: 1f, 0f, .35f, .65f, .9f, 1.12f, 1.4f))
    }.validated()
    kp.copy(fmPatch = next, pcm = ShortArray(0)) to "FM ${parameter.name}"
}

private fun RandomPadGeneratorViewModel.nextFmRatio(value: Float) = nextTimbreValue(value, .5f, 1f, 1.414f, 2f, 2.76f, 3.5f, 5.14f, 7.1f, 10f)
private fun RandomPadGeneratorViewModel.nextFmFixedHz(value: Float) = nextTimbreValue(value, 0f, 100f, 220f, 440f, 1000f, 2400f, 6000f)
private fun RandomPadGeneratorViewModel.nextFmIndex(value: Float) = nextTimbreValue(value, 0f, .6f, 1.2f, 2.4f, 4f, 7f, 11f)

fun RandomPadGeneratorViewModel.toggleMalletPedal() = previewPlayer.toggleMalletPedal()

fun RandomPadGeneratorViewModel.cycleSelectedPadMalletStrike() = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch ?: return@transformSelectedPadPatch null
    val strike = nextTimbreValue(p.strikePosition, 0.12f, 0.23f, 0.34f, 0.47f)
    val patch = p.copy(
        renderVersion = MalletBarSynth.REFINED_VERSION,
        strikePosition = strike,
        vibMotorHz = p.motorSettingHz.takeIf { p.instrument == MalletInstrument.VIBRAPHONE },
        resonatorDetune = if (!p.refined && p.instrument == MalletInstrument.VIBRAPHONE) 1f else p.resonatorDetune
    ).validated()
    kp.copy(malletPatch = patch, pcm = ShortArray(0)) to "MLT POSITION ${(strike * 100).toInt()}%"
}

fun RandomPadGeneratorViewModel.cycleSelectedPadMalletMotor(depth: Boolean) = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch?.takeIf { it.instrument == MalletInstrument.VIBRAPHONE }
        ?: return@transformSelectedPadPatch null
    val patch = p.copy(
        renderVersion = MalletBarSynth.REFINED_VERSION,
        resonatorDetune = if (p.refined) p.resonatorDetune else 1f,
        vibMotorHz = if (depth) p.motorSettingHz else nextTimbreValue(p.motorSettingHz, 0f, 2.4f, 4.2f, 6.2f),
        vibMotorDepth = if (depth) nextTimbreValue(p.motorSettingDepth, 0.25f, 0.45f, 0.70f) else p.vibMotorDepth
    ).validated()
    kp.copy(malletPatch = patch, pcm = ShortArray(0)) to "MLT MOTOR"
}

fun RandomPadGeneratorViewModel.cycleSelectedPadMalletTubeTuning() = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch?.takeIf { it.instrument == MalletInstrument.VIBRAPHONE }
        ?: return@transformSelectedPadPatch null
    val detune = nextTimbreValue(if (p.refined) p.resonatorDetune else 1f, .985f, .993f, 1f, 1.007f, 1.015f)
    val patch = p.copy(
        renderVersion = MalletBarSynth.REFINED_VERSION,
        resonatorDetune = detune,
        vibMotorHz = p.motorSettingHz
    ).validated()
    kp.copy(malletPatch = patch, pcm = ShortArray(0)) to "MLT TUBE TUNING"
}

private fun RandomPadGeneratorViewModel.nextTimbreValue(current: Float, vararg values: Float): Float =
    values.firstOrNull { it > current + 0.001f } ?: values.first()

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
        renderVersion = MalletBarSynth.REFINED_VERSION,
        resonatorDetune = 1f,
        vibMotorHz = 3.24f.takeIf { next == MalletInstrument.VIBRAPHONE },
        vibMotorDepth = null
    ).validated()
    val updatedName = kp.name.replace(Regex("^(MRB|XYL|BLF|CEL|KAL|MUB|VIB)\\b", RegexOption.IGNORE_CASE), next.shortLabel)
    kp.copy(name = updatedName, malletPatch = nextPatch, pcm = ShortArray(0)) to "MLT -> ${next.label.uppercase()}"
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
    kp.copy(malletPatch = nextPatch, pcm = ShortArray(0)) to "MLT BUZZ -> ${(next * 100f).roundToInt()}%"
}

/** Cycles strike articulation (Single / Dead Stroke / Roll) on the selected `[MLT]` pad. */
fun RandomPadGeneratorViewModel.cycleSelectedPadMalletArticulation() = transformSelectedPadPatch { kp ->
    val p = kp.malletPatch ?: return@transformSelectedPadPatch null
    val list = MalletArticulation.entries
    val next = list[(list.indexOf(p.articulation) + 1) % list.size]
    val nextPatch = p.copy(articulation = next).validated()
    val baseName = kp.name.removeSuffix(" D").removeSuffix(" R")
    val suffix = when (next) {
        MalletArticulation.DEAD_STROKE -> " D"
        MalletArticulation.ROLL -> " R"
        MalletArticulation.SINGLE -> ""
    }
    kp.copy(name = baseName + suffix, malletPatch = nextPatch, pcm = ShortArray(0)) to "MLT ART -> ${next.label.uppercase()}"
}

/** Cycles [Sfx2Voice] across the genre-first SFX palette on the selected `[SFX]` pad. */
fun RandomPadGeneratorViewModel.cycleSelectedPadSfx2Voice() = transformSelectedPadPatch { kp ->
    val p = kp.sfx2Patch ?: return@transformSelectedPadPatch null
    val curGenre = _state.value.resolvedSfx2Genre
    val ordered = (Sfx2Synth.bankLayoutForGenre(curGenre).toList() + Sfx2Voice.entries).distinct()
    val nextVoice = ordered[(ordered.indexOf(p.voice) + 1) % ordered.size]
    val rng = kotlin.random.Random(p.seed xor nextVoice.ordinal * 7919)
    val fresh = Sfx2Synth.randomPatch(nextVoice, curGenre, rng).copy(seed = p.seed).validated()
    kp.copy(name = nextVoice.defaultLabel, sfx2Patch = fresh, pcm = ShortArray(0)) to "SFX -> ${nextVoice.defaultLabel}"
}

/** Cycles the 4 internal circuit/contour topologies (`seed & 3`) on the selected `[SFX]` pad. */
fun RandomPadGeneratorViewModel.cycleSelectedPadSfx2Variant() = transformSelectedPadPatch { kp ->
    val p = kp.sfx2Patch ?: return@transformSelectedPadPatch null
    val nextVar = ((p.seed and 3) + 1) and 3
    val nextSeed = ((p.seed and 3.inv()) or nextVar).let { if (it <= 0) 4040 + nextVar else it }
    val nextPatch = p.copy(seed = nextSeed).validated()
    kp.copy(sfx2Patch = nextPatch, pcm = ShortArray(0)) to "SFX MODE -> V${nextVar + 1}"
}

/** Cycles through the vintage drum presets on the selected `[OLD]` pad. */
fun RandomPadGeneratorViewModel.cycleSelectedPadVintagePreset() = transformSelectedPadPatch { kp ->
    val p = kp.vintageDrumPatch ?: return@transformSelectedPadPatch null
    if (p.usesSampleBank) return@transformSelectedPadPatch null
    val bank = DrumHitBank.forTab(_state.value.activeTab)
    val restricted = bank == DrumHitBank.COWBELL || bank == DrumHitBank.HANDCLAP
    val candidateCount = if (restricted) OberheimSampleBank.FIRST_ID - 1 else 1
    (1..candidateCount).firstNotNullOfOrNull { offset ->
        val nextId = (p.presetId + offset) % OberheimSampleBank.FIRST_ID
        val info = VintageDrumSynth.presetInfo(nextId)
        val nextPatch = p.copy(presetId = nextId, machineId = info.machineId).validated()
        val pad = kp.copy(
            name = info.padLabel, muteGroup = if (restricted) kp.muteGroup else info.muteGroup,
            vintageDrumPatch = nextPatch, pcm = ShortArray(0)
        )
        if (restricted && bank?.accepts(pad) != true) null else pad to "OLD -> ${info.name.uppercase()}"
    }
}

/** Toggles Original Mode (historical accuracy) vs Modern Mode on the selected `[OLD]` pad. */
fun RandomPadGeneratorViewModel.toggleSelectedPadVintageMode() = transformSelectedPadPatch { kp ->
    val p = kp.vintageDrumPatch ?: return@transformSelectedPadPatch null
    if (p.usesSampleBank) return@transformSelectedPadPatch null
    val nextModern = !p.modernMode
    val nextPatch = p.copy(modernMode = nextModern, modernStyle = if (nextModern) p.modernStyle else 0).validated()
    kp.copy(vintageDrumPatch = nextPatch, pcm = ShortArray(0)) to
        "OLD MODE -> ${if (nextModern) "MODERN" else "ORIGINAL"}"
}

/** Cycles Modern Mode style overlay (ORIG / TRAP / DRIL / HOOD / PHNK / BBAP) on the selected `[OLD]` pad. */
fun RandomPadGeneratorViewModel.cycleSelectedPadVintageStyle() = transformSelectedPadPatch { kp ->
    val p = kp.vintageDrumPatch ?: return@transformSelectedPadPatch null
    if (p.usesSampleBank) return@transformSelectedPadPatch null
    val nextStyle = (p.modernStyle + 1) % VintageDrumSynth.LEGACY_STYLE_COUNT
    val nextPatch = p.copy(modernMode = nextStyle != 0, modernStyle = nextStyle).validated()
    val label = VintageDrumSynth.STYLE_LABELS[nextStyle]
    kp.copy(vintageDrumPatch = nextPatch, pcm = ShortArray(0)) to "OLD STYLE -> $label"
}

/** Toggles Modern Mode Reverse playback on the selected `[OLD]` pad. */
fun RandomPadGeneratorViewModel.toggleSelectedPadVintageReverse() = transformSelectedPadPatch { kp ->
    val p = kp.vintageDrumPatch ?: return@transformSelectedPadPatch null
    if (p.usesSampleBank) return@transformSelectedPadPatch null
    val nextRev = !p.reverse
    val nextPatch = p.copy(modernMode = if (nextRev) true else p.modernMode, reverse = nextRev).validated()
    kp.copy(vintageDrumPatch = nextPatch, pcm = ShortArray(0)) to
        "OLD REV -> ${if (nextRev) "ON" else "OFF"}"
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
    if (!isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val slot = snap.activePads.getOrNull(padIdx) ?: return
    if (slot.isEmptyCollectorSlot()) return

    tweakJob?.cancel()
    tweakJob = launchRender launch@{
        val checkCancel: () -> Unit = { ensureActive() }
        val (updatedKitPad, label) = transform(slot.kitPad) ?: return@launch
        ensureActive()
        val normalizedUpdated = if (updatedKitPad.pcm.isEmpty() && KitShaper.hasPatch(updatedKitPad)) {
            updatedKitPad.copy(preserveRenderedAudio = false)
        } else updatedKitPad
        val shaped = KitShaper.shapeKit(
            pads = listOf(normalizedUpdated),
            dynamics = snap.dynamicsMode,
            tailLimit = snap.tailLimitMode,
            seed = (padIdx + 1) * 7919,
            masterColor = snap.masterColorMode,
            checkCancelled = checkCancel
        ).first()
        ensureActive()
        val applied = withContext(Dispatchers.Main.immediate) {
            commitSinglePadEdit(tab, collectorBankIdx, padIdx, slot, shaped, label)
        }
        if (applied) {
            previewPlayer.playPad(shaped, allowLive = (_state.value.masterColorMode == MasterColorMode.CLEAN))
            persistAsync()
        }
    }
}

fun RandomPadGeneratorViewModel.rerollSelectedPad() {
    val snap = _state.value
    val tab = snap.activeTab.takeIf { it in VALID_ENGINE_TABS } ?: return
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val originalSlot = snap.activePads.getOrNull(padIdx) ?: return
    tweakJob?.cancel()
    tweakJob = launchRender launch@{
        val rng = Random(System.nanoTime())
        val checkCancel: () -> Unit = { ensureActive() }
        val activeSet = emptySet<Int>()
        val generatedKit = when (tab) {
            1 -> Sub808KitGenerator.generateRandom808Kit(
                if (snap.selected808Genre != Sub808Genre.ANY) snap.selected808Genre else snap.resolved808Genre,
                snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel
            )
            2 -> FmDrumSynth.generateRandomFmKit(
                if (snap.selectedFmGenre != FmDrumGenre.ANY) snap.selectedFmGenre else snap.resolvedFmGenre,
                snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel
            )
            3 -> ModalDrumSynth.generateRandomModalKit(
                if (snap.selectedModalGenre != ModalDrumGenre.ANY) snap.selectedModalGenre else snap.resolvedModalGenre,
                snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel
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
            21 -> {
                val sfxGenre = if (snap.selectedSfx2Genre != Sfx2Genre.ANY) snap.selectedSfx2Genre else snap.resolvedSfx2Genre
                val curVoice = originalSlot.kitPad.sfx2Patch?.voice
                if (curVoice != null) {
                    val p = Sfx2Synth.randomPatch(curVoice, sfxGenre, rng)
                    List(16) { i ->
                        if (i == padIdx) KitPad(i, curVoice.defaultLabel, ShortArray(0), sfx2Patch = p)
                        else KitPad(i, "", ShortArray(0))
                    }
                } else {
                    Sfx2Synth.generateRandomSfx2Kit(sfxGenre, rng, activeSet, checkCancel).second
                }
            }
            CuicaBank.TAB -> CuicaBank.generate(rng, emptySet(), checkCancel)
            ClavesGuiroBank.TAB -> ClavesGuiroBank.generate(rng, emptySet(), checkCancel)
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
            MalletBarSynth.TAB -> MalletBarSynth.generateRandomMalletKit(
                if (snap.selectedMalletGenre != MalletGenre.ANY) snap.selectedMalletGenre else snap.resolvedMalletGenre,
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
                KitGenerator.generateRandomKit(flavor, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
            }
        }
        val rawPad = generatedKit.getOrNull(padIdx) ?: return@launch
        ensureActive()
        val shaped = KitShaper.shapeKit(
            pads = listOf(rawPad),
            dynamics = snap.dynamicsMode,
            tailLimit = snap.tailLimitMode,
            seed = rng.nextInt(),
            masterColor = snap.masterColorMode,
            checkCancelled = checkCancel
        ).first()
        ensureActive()
        val msg = "REROLL %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase(Locale.ROOT))
        val applied = withContext(Dispatchers.Main.immediate) {
            commitSinglePadEdit(tab, -1, padIdx, originalSlot, shaped, msg)
        }
        if (applied) {
            previewPlayer.playPad(shaped, allowLive = (_state.value.masterColorMode == MasterColorMode.CLEAN))
            persistAsync()
        }
    }
}

fun RandomPadGeneratorViewModel.mutateSelectedPad() {
    val snap = _state.value
    if (!isPadGridTab(snap.activeTab)) return
    val tab = snap.activeTab
    val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
    val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
    val slot = snap.activePads.getOrNull(padIdx) ?: return
    if (slot.isEmptyCollectorSlot()) return
    tweakJob?.cancel()
    tweakJob = launchRender launch@{
        val rng = Random(System.nanoTime())
        val checkCancel: () -> Unit = { ensureActive() }
        val newSeed = (rng.nextLong() and 0x7FFFFFFF).toInt()
        val mutatedPad = PadTweakEngine.mutatePad(
            kp = slot.kitPad,
            tab = tab,
            canChangeArticulation = !snap.isHiHatTab,
            rng = rng,
            newSeed = newSeed,
            checkCancel = checkCancel
        )
        ensureActive()
        val normalizedMutated = if (mutatedPad.pcm.isEmpty() && KitShaper.hasPatch(mutatedPad)) {
            mutatedPad.copy(preserveRenderedAudio = false)
        } else mutatedPad
        val shaped = KitShaper.shapeKit(
            pads = listOf(normalizedMutated),
            dynamics = snap.dynamicsMode,
            tailLimit = snap.tailLimitMode,
            seed = newSeed,
            masterColor = snap.masterColorMode,
            checkCancelled = checkCancel
        ).first()
        ensureActive()
        val msg = "MUTATE %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase(Locale.ROOT))
        val applied = withContext(Dispatchers.Main.immediate) {
            commitSinglePadEdit(tab, collectorBankIdx, padIdx, slot, shaped, msg)
        }
        if (applied) {
            previewPlayer.playPad(shaped, allowLive = (_state.value.masterColorMode == MasterColorMode.CLEAN))
            persistAsync()
        }
    }
}
