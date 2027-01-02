package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel.Companion.VALID_ENGINE_TABS
import kotlin.random.Random

internal fun RandomPadGeneratorViewModel.renderParallelism(): Int {
    val cores = Runtime.getRuntime().availableProcessors()
    val memoryLimit = if (Runtime.getRuntime().maxMemory() < 256L * 1024 * 1024) 2 else 8
    return minOf((cores - 1).coerceAtLeast(1), memoryLimit, renderWorkerLimit().coerceAtLeast(1))
}

private suspend fun RandomPadGeneratorViewModel.shapeLiveBank(
    pads: List<KitPad>, dynamics: KitDynamicsMode, tailLimit: TailLimitMode,
    seed: Int, masterColor: MasterColorMode, activePadIndices: Set<Int>,
    contextPads: List<PadSlotUi> = emptyList()
): List<KitPad> {
    return shapeBank(pads, dynamics, tailLimit, seed, masterColor, activePadIndices,
        maxParallelism = renderParallelism(), priorityPad = _state.value.selectedPadIndex,
        heldPads = contextPads.filter { it.isLocked }.map { it.kitPad },
        previousPads = if (contextPads.any { it.isLocked }) contextPads.map { it.kitPad } else emptyList())
}

suspend fun shapeBank(
    pads: List<KitPad>,
    dynamics: KitDynamicsMode,
    tailLimit: TailLimitMode,
    seed: Int,
    masterColor: MasterColorMode,
    activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
    maxParallelism: Int = Int.MAX_VALUE,
    previewStandardRate: Boolean = true,
    priorityPad: Int? = null,
    heldPads: List<KitPad> = emptyList(),
    previousPads: List<KitPad> = emptyList(),
    onPadReady: ((KitPad) -> Unit)? = null
): List<KitPad> {
    val context = currentCoroutineContext()
    // Interrupt semaphore waits on the calling thread, and notify helpers through the same job.
    return runInterruptible {
        KitShaper.shapeKit(
            pads = pads,
            dynamics = dynamics,
            tailLimit = tailLimit,
            seed = seed,
            masterColor = masterColor,
            activePadIndices = activePadIndices,
            maxParallelism = maxParallelism,
            previewStandardRate = previewStandardRate,
            priorityPad = priorityPad,
            heldPads = heldPads,
            previousPads = previousPads,
            onPadReady = onPadReady
        ) {
            context.ensureActive()
        }
    }
}

// Worker results stay private until all pads are ready. Keep edits made while rendering.
private fun RandomPadGeneratorViewModel.bankEditedDuringRoll(
    before: List<PadSlotUi>, live: List<PadSlotUi>
): Boolean {
    if (before === live || (before.size == live.size && before.indices.all {
            before[it].kitPad === live[it].kitPad && before[it].isLocked == live[it].isLocked
        })) return false
    _state.update { it.copy(statusMessage = "ROLL CANCELLED • BANK EDITED") }
    return true
}

// Run on Main at publication time. A pad may have been edited since the roll started.
private fun RandomPadGeneratorViewModel.mergeRollAndInvalidateUndo(
    tab: Int, live: List<PadSlotUi>, rendered: List<KitPad>, unlocked: Set<Int>, initial: Boolean
): List<PadSlotUi> {
    val merged = mergeRolledPads(live, rendered, unlocked, initial)
    clearPadUndoForTab(tab, replaced = merged.indices.filterTo(mutableSetOf()) { merged[it] !== live.getOrNull(it) })
    return merged
}

/** Kit rolling and bounded history navigation extracted from [RandomPadGeneratorViewModel]. */
fun RandomPadGeneratorViewModel.rollActiveKitImpl(explicitSeed: Int? = null) {
    if (_state.value.isExporting) return
    require(explicitSeed == null || explicitSeed in 0..65535)
    tweakJob?.cancel()
    val st = _state.value
    val targetTab = st.activeTab.takeIf { it in VALID_ENGINE_TABS } ?: lastKitTab
    val currentPads = st.padsForTab(targetTab)
    if (currentPads.size == 16 && currentPads.all { it.isLocked }) {
        _state.update { it.copy(statusMessage = "ALL 16 PADS LOCKED — UNLOCK A PAD TO ROLL") }
        return
    }
    reshapeJobs.remove(targetTab)?.cancel()
    when (targetTab) {
        1 -> roll808KitImpl(explicitSeed = explicitSeed)
        2 -> rollFmKitImpl(explicitSeed = explicitSeed)
        3 -> rollModalKitImpl(explicitSeed = explicitSeed)
        4 -> rollChipKitImpl(explicitSeed = explicitSeed)
        5 -> rollAdditiveKitImpl(explicitSeed = explicitSeed)
        7 -> rollPercKitImpl(explicitSeed = explicitSeed)
        DrumHitBank.BASS_DRUM.tab -> rollBassDrumKit(initial = false)
        DrumHitBank.SNARE_DRUM.tab -> rollSnareDrumKit(initial = false)
        DrumHitBank.COWBELL.tab -> rollCowbellAgogoKit(initial = false)
        DrumHitBank.HI_HAT.tab -> rollHiHatKit(initial = false)
        DrumHitBank.HANDCLAP.tab -> rollHandclapKit(initial = false)
        ReggaeSkankSynth.TAB -> rollSkankKit(initial = false, explicitSeed = explicitSeed)
        SfxSynth.TAB -> rollSfxKit(initial = false, explicitSeed = explicitSeed)
        ArcadeSynth.TAB -> rollArcadeKit(initial = false, explicitSeed = explicitSeed)
        GlitchSynth.TAB -> rollGlitchKit(initial = false, explicitSeed = explicitSeed)
        12 -> rollMembraneKitImpl(explicitSeed = explicitSeed)
        17 -> rollAfricanPercKitImpl(explicitSeed = explicitSeed)
        18 -> rollAsianPercKitImpl(explicitSeed = explicitSeed)
        MalletBarSynth.TAB -> rollMalletKitImpl(explicitSeed = explicitSeed)
        VintageDrumSynth.TAB -> rollVintageDrumKit(initial = false)
        else -> rollDrumKitImpl(explicitSeed = explicitSeed)
    }
}

fun RandomPadGeneratorViewModel.rollDrumKitImpl(initial: Boolean = false, explicitSeed: Int? = null) {
    drumRollJob?.cancel()
    val rollGen = nextRollGeneration(0)
    drumRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(current.selectedDrumGenre, KitGenerator::resolveFlavor,
            current.resolvedDrumGenre, initial, explicitSeed, current.drumSeedHex, drumHistory.recentRolls)
        val seedInt = roll.seedInt
        val seedHex = roll.seedHex
        val seededRandom = roll.random

        val unlocked = if (initial || current.drumPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.drumPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val resolvedGenre = roll.resolvedGenre
        val renderPads = emptySet<Int>()
        val rawGenerated = KitGenerator.generateRandomKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = shapeLiveBank(
            rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.drumPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(0, rollGen)) return@withContext

            val livePads = _state.value.drumPads
            if (bankEditedDuringRoll(current.drumPads, livePads)) return@withContext
            val mergedPads = mergeRollAndInvalidateUndo(0, livePads, shapedGenerated, unlocked, initial)
            val (canPrev, canNext) = drumHistory.push(seedHex, resolvedGenre, mergedPads, current.rootNote, current.selectedScale)
            _state.update { st ->
                st.copy(
                    resolvedDrumGenre = resolvedGenre,
                    drumSeedHex = seedHex,
                    drumPads = mergedPads,
                    kitBpmOverride = if (st.activeTab == 0) null else st.kitBpmOverride,
                    canPrevDrumKit = canPrev,
                    canNextDrumKit = canNext,
                    statusMessage = if (st.activeTab == 0) {
                        val keySuffix = if (resolvedGenre.rhythmModel == VaRhythmModel.VA) " (${Sub808Synth.noteName(current.rootNote)})" else ""
                        "VA: ${resolvedGenre.shortLabel.uppercase()} #$seedHex$keySuffix [${mergedPads.count { pad -> pad.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms"
                    } else st.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.roll808KitImpl(initial: Boolean = false, explicitSeed: Int? = null) {
    sub808RollJob?.cancel()
    val rollGen = nextRollGeneration(1)
    sub808RollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(current.selected808Genre, Sub808Synth::resolveGenre,
            current.resolved808Genre, initial, explicitSeed, current.sub808SeedHex, sub808History.recentRolls)
        val seedInt = roll.seedInt
        val seedHex = roll.seedHex
        val seededRandom = roll.random

        val unlocked = if (initial || current.sub808Pads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.sub808Pads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val resolvedGenre = roll.resolvedGenre
        val renderPads = emptySet<Int>()
        val rawGenerated = Sub808KitGenerator.generateRandom808Kit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = shapeLiveBank(
            rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.sub808Pads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(1, rollGen)) return@withContext

            val livePads = _state.value.sub808Pads
            if (bankEditedDuringRoll(current.sub808Pads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(1, livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = sub808History.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolved808Genre = resolvedGenre,
                    sub808SeedHex = seedHex,
                    sub808Pads = merged,
                    canPrev808Kit = canPrev,
                    canNext808Kit = canNext,
                    statusMessage = if (it.activeTab == 1) "808: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollFmKitImpl(initial: Boolean = false, explicitSeed: Int? = null) {
    fmRollJob?.cancel()
    val rollGen = nextRollGeneration(2)
    fmRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(current.selectedFmGenre, FmDrumSynth::resolveGenre,
            current.resolvedFmGenre, initial, explicitSeed, current.fmSeedHex, fmHistory.recentRolls)
        val seedInt = roll.seedInt
        val seedHex = roll.seedHex
        val seededRandom = roll.random

        val unlocked = if (initial || current.fmPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.fmPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val resolvedGenre = roll.resolvedGenre
        val renderPads = emptySet<Int>()
        val rawGenerated = FmDrumSynth.generateRandomFmKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = shapeLiveBank(
            rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.fmPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(2, rollGen)) return@withContext

            val livePads = _state.value.fmPads
            if (bankEditedDuringRoll(current.fmPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(2, livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = fmHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedFmGenre = resolvedGenre,
                    fmSeedHex = seedHex,
                    fmPads = merged,
                    canPrevFmKit = canPrev,
                    canNextFmKit = canNext,
                    kitTuning = it.kitTuning + (2 to KitTuning(current.rootNote, current.selectedScale)),
                    statusMessage = if (it.activeTab == 2) "FM: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollModalKitImpl(initial: Boolean = false, explicitSeed: Int? = null) {
    modalRollJob?.cancel()
    val rollGen = nextRollGeneration(3)
    modalRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(current.selectedHybridGenre, HybridDrumSynth::resolveGenre,
            current.resolvedHybridGenre, initial, explicitSeed, current.modalSeedHex, modalHistory.recentRolls,
            similar = ::shareHybridReference)
        val seedInt = roll.seedInt
        val seedHex = roll.seedHex
        val seededRandom = roll.random

        val unlocked = if (initial || current.modalPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.modalPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val resolvedGenre = roll.resolvedGenre
        val renderPads = emptySet<Int>()
        val rawGenerated = HybridDrumSynth.generateAtTempo(
            resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads,
            current.kitBpmOverride,
            locked = if (initial || explicitSeed != null) emptyMap() else
                current.modalPads.filter { it.isLocked }.associate { it.index to it.kitPad }
        ) { ensureActive() }
        val shapedGenerated = shapeLiveBank(
            rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.modalPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(3, rollGen)) return@withContext
            val livePads = _state.value.modalPads
            if (bankEditedDuringRoll(current.modalPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(3, livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = modalHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedHybridGenre = resolvedGenre,
                    modalSeedHex = seedHex,
                    modalPads = merged,
                    canPrevModalKit = canPrev,
                    canNextModalKit = canNext,
                    statusMessage = if (it.activeTab == 3) "HYB: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollChipKitImpl(initial: Boolean = false, explicitSeed: Int? = null) {
    require(explicitSeed == null || explicitSeed in 0..0xffff)
    if (_state.value.isExporting && !initial) return
    chipRollJob?.cancel()
    val rollGen = nextRollGeneration(4)
    chipRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(current.selectedChipGenre, ChipDrumSynth::resolveGenre,
            current.resolvedChipGenre, initial, explicitSeed, current.chipSeedHex, chipHistory.recentRolls) { a, b ->
            a.registerFamily == b.registerFamily
        }
        val seedInt = roll.seedInt
        val seedHex = roll.seedHex
        val seededRandom = roll.random

        val unlocked = if (initial || current.chipPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.chipPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) {
            _state.update { it.copy(statusMessage = "CHP • ALL PADS LOCKED") }
            return@launch
        }
        val resolvedGenre = roll.resolvedGenre
        val renderPads = emptySet<Int>()
        val rawGenerated = ChipDrumSynth.generateRandomChipKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = shapeLiveBank(
            rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.chipPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(4, rollGen)) return@withContext
            val livePads = _state.value.chipPads
            if (bankEditedDuringRoll(current.chipPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(4, livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = chipHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedChipGenre = resolvedGenre,
                    chipSeedHex = seedHex,
                    chipPads = merged,
                    canPrevChipKit = canPrev,
                    canNextChipKit = canNext,
                    statusMessage = if (it.activeTab == 4) "CHP: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollAdditiveKitImpl(initial: Boolean = false, explicitSeed: Int? = null) {
    additiveRollJob?.cancel()
    val rollGen = nextRollGeneration(5)
    additiveRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(current.selectedAdditiveGenre, AdditiveDrumSynth::resolveGenre,
            current.resolvedAdditiveGenre, initial, explicitSeed, current.additiveSeedHex, additiveHistory.recentRolls)
        val seedInt = roll.seedInt
        val seedHex = roll.seedHex
        val seededRandom = roll.random

        val unlocked = if (initial || current.additivePads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.additivePads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val resolvedGenre = roll.resolvedGenre
        val renderPads = emptySet<Int>()
        val rawGenerated = AdditiveDrumSynth.generateRandomAdditiveKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = shapeLiveBank(
            rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.additivePads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(5, rollGen)) return@withContext
            val livePads = _state.value.additivePads
            if (bankEditedDuringRoll(current.additivePads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(5, livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = additiveHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedAdditiveGenre = resolvedGenre,
                    additiveSeedHex = seedHex,
                    additivePads = merged,
                    canPrevAdditiveKit = canPrev,
                    canNextAdditiveKit = canNext,
                    statusMessage = if (it.activeTab == 5) "ADD: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollPercKitImpl(initial: Boolean = false, explicitSeed: Int? = null) {
    percRollJob?.cancel()
    val rollGen = nextRollGeneration(7)
    percRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(current.selectedPercGenre, HandPercSynth::resolveGenre,
            current.resolvedPercGenre, initial, explicitSeed, current.percSeedHex, percHistory.recentRolls)
        val seedInt = roll.seedInt
        val seedHex = roll.seedHex
        val seededRandom = roll.random

        val unlocked = if (initial || current.percPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.percPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val resolvedGenre = roll.resolvedGenre
        val renderPads = emptySet<Int>()
        val rawGenerated = HandPercSynth.generateRandomPercKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = shapeLiveBank(
            rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.percPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(7, rollGen)) return@withContext
            val livePads = _state.value.percPads
            if (bankEditedDuringRoll(current.percPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(7, livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = percHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedPercGenre = resolvedGenre,
                    percSeedHex = seedHex,
                    percPads = merged,
                    canPrevPercKit = canPrev,
                    canNextPercKit = canNext,
                    statusMessage = if (it.activeTab == 7) "LAT: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollBassDrumKit(initial: Boolean = false) {
    bassDrumRollJob?.cancel()
    val rollGen = nextRollGeneration(DrumHitBank.BASS_DRUM.tab)
    bassDrumRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareSeed()
        val seed = roll.seedInt
        val seedHex = roll.seedHex
        val unlocked = if (initial || current.bassDrumPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.bassDrumPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = DrumHitBank.BASS_DRUM.generate(current.rootNote, current.selectedScale, roll.random) { ensureActive() }
        val shaped = shapeLiveBank(
            raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked,
            contextPads = if (initial) emptyList() else current.bassDrumPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(DrumHitBank.BASS_DRUM.tab, rollGen)) return@withContext
            val livePads = _state.value.bassDrumPads
            if (bankEditedDuringRoll(current.bassDrumPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(DrumHitBank.BASS_DRUM.tab, livePads, shaped, unlocked, initial)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = bassDrumHistory.push(seedHex, Unit, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    bassDrumSeedHex = seedHex,
                    kitTuning = it.kitTuning + (DrumHitBank.BASS_DRUM.tab to KitTuning(current.rootNote, current.selectedScale)),
                    bassDrumPads = merged,
                    canPrevBassDrumKit = prev,
                    canNextBassDrumKit = next,
                    statusMessage = if (it.isBassDrumTab) "BD: #$seedHex [${merged.count { pad -> pad.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollSnareDrumKit(initial: Boolean = false) {
    snareDrumRollJob?.cancel()
    val rollGen = nextRollGeneration(DrumHitBank.SNARE_DRUM.tab)
    snareDrumRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareSeed()
        val seed = roll.seedInt
        val seedHex = roll.seedHex
        val unlocked = if (initial || current.snareDrumPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.snareDrumPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = DrumHitBank.SNARE_DRUM.generate(current.rootNote, current.selectedScale, roll.random) { ensureActive() }
        val shaped = shapeLiveBank(
            raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked,
            contextPads = if (initial) emptyList() else current.snareDrumPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(DrumHitBank.SNARE_DRUM.tab, rollGen)) return@withContext
            val livePads = _state.value.snareDrumPads
            if (bankEditedDuringRoll(current.snareDrumPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(DrumHitBank.SNARE_DRUM.tab, livePads, shaped, unlocked, initial)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = snareDrumHistory.push(seedHex, Unit, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    snareDrumSeedHex = seedHex,
                    kitTuning = it.kitTuning + (DrumHitBank.SNARE_DRUM.tab to KitTuning(current.rootNote, current.selectedScale)),
                    snareDrumPads = merged,
                    canPrevSnareDrumKit = prev,
                    canNextSnareDrumKit = next,
                    statusMessage = if (it.isSnareDrumTab) "SN: #$seedHex [${merged.count { pad -> pad.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollCowbellAgogoKit(initial: Boolean = false) {
    cowbellAgogoRollJob?.cancel()
    val rollGen = nextRollGeneration(DrumHitBank.COWBELL.tab)
    cowbellAgogoRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareSeed()
        val seed = roll.seedInt
        val seedHex = roll.seedHex
        val unlocked = if (initial || current.cowbellAgogoPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.cowbellAgogoPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = DrumHitBank.COWBELL.generate(current.rootNote, current.selectedScale, roll.random) { ensureActive() }
        val shaped = shapeLiveBank(
            raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked,
            contextPads = if (initial) emptyList() else current.cowbellAgogoPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(DrumHitBank.COWBELL.tab, rollGen)) return@withContext
            val livePads = _state.value.cowbellAgogoPads
            if (bankEditedDuringRoll(current.cowbellAgogoPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(DrumHitBank.COWBELL.tab, livePads, shaped, unlocked, initial)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = cowbellAgogoHistory.push(seedHex, Unit, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    cowbellAgogoSeedHex = seedHex,
                    kitTuning = it.kitTuning + (DrumHitBank.COWBELL.tab to KitTuning(current.rootNote, current.selectedScale)),
                    cowbellAgogoPads = merged,
                    canPrevCowbellAgogoKit = prev,
                    canNextCowbellAgogoKit = next,
                    statusMessage = if (it.isCowbellAgogoTab) "CB: #$seedHex [${merged.count { pad -> pad.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollHiHatKit(initial: Boolean = false) {
    hiHatRollJob?.cancel()
    val rollGen = nextRollGeneration(DrumHitBank.HI_HAT.tab)
    hiHatRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareSeed()
        val seed = roll.seedInt
        val seedHex = roll.seedHex
        val unlocked = if (initial || current.hiHatPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.hiHatPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = DrumHitBank.HI_HAT.generate(current.rootNote, current.selectedScale, roll.random) { ensureActive() }
        val shaped = shapeLiveBank(
            raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked,
            contextPads = if (initial) emptyList() else current.hiHatPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(DrumHitBank.HI_HAT.tab, rollGen)) return@withContext
            val livePads = _state.value.hiHatPads
            if (bankEditedDuringRoll(current.hiHatPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(DrumHitBank.HI_HAT.tab, livePads, shaped, unlocked, initial)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = hiHatHistory.push(seedHex, Unit, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    hiHatSeedHex = seedHex,
                    kitTuning = it.kitTuning + (DrumHitBank.HI_HAT.tab to KitTuning(current.rootNote, current.selectedScale)),
                    hiHatPads = merged,
                    canPrevHiHatKit = prev,
                    canNextHiHatKit = next,
                    statusMessage = if (it.isHiHatTab) "HH: #$seedHex [${merged.count { pad -> pad.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollHandclapKit(initial: Boolean = false) {
    handclapRollJob?.cancel()
    val rollGen = nextRollGeneration(DrumHitBank.HANDCLAP.tab)
    handclapRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareSeed()
        val seed = roll.seedInt
        val seedHex = roll.seedHex
        val unlocked = if (initial || current.handclapPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.handclapPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = DrumHitBank.HANDCLAP.generate(current.rootNote, current.selectedScale, roll.random) { ensureActive() }
        val shaped = shapeLiveBank(
            raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked,
            contextPads = if (initial) emptyList() else current.handclapPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(DrumHitBank.HANDCLAP.tab, rollGen)) return@withContext
            val livePads = _state.value.handclapPads
            if (bankEditedDuringRoll(current.handclapPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(DrumHitBank.HANDCLAP.tab, livePads, shaped, unlocked, initial)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = handclapHistory.push(seedHex, Unit, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    handclapSeedHex = seedHex,
                    kitTuning = it.kitTuning + (DrumHitBank.HANDCLAP.tab to KitTuning(current.rootNote, current.selectedScale)),
                    handclapPads = merged,
                    canPrevHandclapKit = prev,
                    canNextHandclapKit = next,
                    statusMessage = if (it.isHandclapTab) "HC: #$seedHex [${merged.count { pad -> pad.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollSkankKit(initial: Boolean = false, explicitSeed: Int? = null) {
    skankRollJob?.cancel()
    val rollGen = nextRollGeneration(ReggaeSkankSynth.TAB)
    skankRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(
            current.selectedSkankGenre, ReggaeSkankSynth::resolveGenre,
            current.resolvedSkankGenre, initial, explicitSeed, current.skankSeedHex, skankHistory.recentRolls
        )
        val seed = roll.seedInt
        val seedHex = roll.seedHex
        val resolvedGenre = roll.resolvedGenre
        val unlocked = if (initial || explicitSeed != null || current.skankPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.skankPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = ReggaeSkankSynth.generateKit(resolvedGenre, current.rootNote, current.selectedScale, roll.random, unlocked) { ensureActive() }
        val shaped = shapeLiveBank(
            raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.skankPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(ReggaeSkankSynth.TAB, rollGen)) return@withContext
            val livePads = _state.value.skankPads
            if (bankEditedDuringRoll(current.skankPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(ReggaeSkankSynth.TAB, livePads, shaped, unlocked, initial || explicitSeed != null)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = skankHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedSkankGenre = resolvedGenre,
                    skankSeedHex = seedHex,
                    kitTuning = it.kitTuning + (ReggaeSkankSynth.TAB to KitTuning(current.rootNote, current.selectedScale)),
                    skankPads = merged,
                    canPrevSkankKit = prev,
                    canNextSkankKit = next,
                    statusMessage = if (it.isSkankTab) "SK: ${resolvedGenre.shortLabel.uppercase()} #$seedHex [${merged.count { pad -> pad.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollSfxKit(initial: Boolean = false, explicitSeed: Int? = null) {
    sfxRollJob?.cancel()
    val rollGen = nextRollGeneration(SfxSynth.TAB)
    sfxRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(
            current.selectedSfxGenre, SfxSynth::resolveGenre,
            current.resolvedSfxGenre, initial, explicitSeed, current.sfxSeedHex, sfxHistory.recentRolls
        )
        val seed = roll.seedInt
        val seedHex = roll.seedHex
        val resolvedGenre = roll.resolvedGenre
        val unlocked = if (initial || explicitSeed != null || current.sfxPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.sfxPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = SfxSynth.generateKit(resolvedGenre, current.rootNote, current.selectedScale, roll.random, unlocked) { ensureActive() }
        val shaped = shapeLiveBank(
            raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.sfxPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(SfxSynth.TAB, rollGen)) return@withContext
            val livePads = _state.value.sfxPads
            if (bankEditedDuringRoll(current.sfxPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(SfxSynth.TAB, livePads, shaped, unlocked, initial || explicitSeed != null)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = sfxHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedSfxGenre = resolvedGenre,
                    sfxSeedHex = seedHex,
                    kitTuning = it.kitTuning + (SfxSynth.TAB to KitTuning(current.rootNote, current.selectedScale)),
                    sfxPads = merged,
                    canPrevSfxKit = prev,
                    canNextSfxKit = next,
                    statusMessage = if (it.isSfxTab) "SFX: ${resolvedGenre.shortLabel.uppercase()} #$seedHex [${merged.count { pad -> pad.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollArcadeKit(initial: Boolean = false, explicitSeed: Int? = null) {
    arcadeRollJob?.cancel()
    val rollGen = nextRollGeneration(ArcadeSynth.TAB)
    arcadeRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(
            current.selectedArcadeGenre, ArcadeSynth::resolveGenre,
            current.resolvedArcadeGenre, initial, explicitSeed, current.arcadeSeedHex, arcadeHistory.recentRolls
        )
        val seed = roll.seedInt
        val seedHex = roll.seedHex
        val resolvedGenre = roll.resolvedGenre
        val unlocked = if (initial || explicitSeed != null || current.arcadePads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.arcadePads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = ArcadeSynth.generateKit(resolvedGenre, current.rootNote, current.selectedScale, roll.random, unlocked) { ensureActive() }
        val shaped = shapeLiveBank(
            raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.arcadePads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(ArcadeSynth.TAB, rollGen)) return@withContext
            val livePads = _state.value.arcadePads
            if (bankEditedDuringRoll(current.arcadePads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(ArcadeSynth.TAB, livePads, shaped, unlocked, initial || explicitSeed != null)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = arcadeHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedArcadeGenre = resolvedGenre,
                    arcadeSeedHex = seedHex,
                    kitTuning = it.kitTuning + (ArcadeSynth.TAB to KitTuning(current.rootNote, current.selectedScale)),
                    arcadePads = merged,
                    canPrevArcadeKit = prev,
                    canNextArcadeKit = next,
                    statusMessage = if (it.isArcadeTab) "FX2: ${resolvedGenre.shortLabel.uppercase()} #$seedHex [${merged.count { pad -> pad.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollGlitchKit(initial: Boolean = false, explicitSeed: Int? = null) {
    glitchRollJob?.cancel()
    val rollGen = nextRollGeneration(GlitchSynth.TAB)
    glitchRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(
            current.selectedGlitchGenre, GlitchSynth::resolveGenre,
            current.resolvedGlitchGenre, initial, explicitSeed, current.glitchSeedHex, glitchHistory.recentRolls
        )
        val seed = roll.seedInt
        val seedHex = roll.seedHex
        val resolvedGenre = roll.resolvedGenre
        val unlocked = if (initial || explicitSeed != null || current.glitchPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.glitchPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = GlitchSynth.generateKit(resolvedGenre, current.rootNote, current.selectedScale, roll.random, unlocked) { ensureActive() }
        val shaped = shapeLiveBank(
            raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.glitchPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(GlitchSynth.TAB, rollGen)) return@withContext
            val livePads = _state.value.glitchPads
            if (bankEditedDuringRoll(current.glitchPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(GlitchSynth.TAB, livePads, shaped, unlocked, initial || explicitSeed != null)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = glitchHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedGlitchGenre = resolvedGenre,
                    glitchSeedHex = seedHex,
                    kitTuning = it.kitTuning + (GlitchSynth.TAB to KitTuning(current.rootNote, current.selectedScale)),
                    glitchPads = merged,
                    canPrevGlitchKit = prev,
                    canNextGlitchKit = next,
                    statusMessage = if (it.isGlitchTab) "FX3: ${resolvedGenre.shortLabel.uppercase()} #$seedHex [${merged.count { pad -> pad.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollMembraneKitImpl(initial: Boolean = false, explicitSeed: Int? = null) {
    membraneRollJob?.cancel()
    val rollGen = nextRollGeneration(12)
    membraneRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(current.selectedMembraneGenre, MembraneDrumSynth::resolveGenre,
            current.resolvedMembraneGenre, initial, explicitSeed, current.membraneSeedHex, membraneHistory.recentRolls)
        val seedInt = roll.seedInt
        val seedHex = roll.seedHex
        val seededRandom = roll.random

        val unlocked = if (initial || current.membranePads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.membranePads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val resolvedGenre = roll.resolvedGenre
        val rawGenerated = MembraneDrumSynth.generateRandomMembraneKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
        val shapedGenerated = shapeLiveBank(
            rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.membranePads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(12, rollGen)) return@withContext
            val livePads = _state.value.membranePads
            if (bankEditedDuringRoll(current.membranePads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(12, livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = membraneHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedMembraneGenre = resolvedGenre,
                    membraneSeedHex = seedHex,
                    membranePads = merged,
                    canPrevMembraneKit = canPrev,
                    canNextMembraneKit = canNext,
                    statusMessage = if (it.activeTab == 12) "PRC: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollAfricanPercKitImpl(initial: Boolean = false, explicitSeed: Int? = null) {
    africanPercRollJob?.cancel()
    val rollGen = nextRollGeneration(17)
    africanPercRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(current.selectedAfricanPercGenre, AfricanPercSynth::resolveGenre,
            current.resolvedAfricanPercGenre, initial, explicitSeed, current.africanPercSeedHex, africanPercHistory.recentRolls)
        val seedInt = roll.seedInt
        val seedHex = roll.seedHex
        val seededRandom = roll.random

        val unlocked = if (initial || current.africanPercPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.africanPercPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val resolvedGenre = roll.resolvedGenre
        val rawGenerated = AfricanPercSynth.generateRandomAfricanPercKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
        val shapedGenerated = shapeLiveBank(
            rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.africanPercPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(17, rollGen)) return@withContext
            val livePads = _state.value.africanPercPads
            if (bankEditedDuringRoll(current.africanPercPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(17, livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = africanPercHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedAfricanPercGenre = resolvedGenre,
                    africanPercSeedHex = seedHex,
                    africanPercPads = merged,
                    canPrevAfricanPercKit = canPrev,
                    canNextAfricanPercKit = canNext,
                    statusMessage = if (it.activeTab == 17) "AFR: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollAsianPercKitImpl(initial: Boolean = false, explicitSeed: Int? = null) {
    asianPercRollJob?.cancel()
    val rollGen = nextRollGeneration(18)
    asianPercRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val roll = GenerationCoordinator.prepareLive(current.selectedAsianPercGenre, AsianPercSynth::resolveGenre,
            current.resolvedAsianPercGenre, initial, explicitSeed, current.asianPercSeedHex, asianPercHistory.recentRolls)
        val seedInt = roll.seedInt
        val seedHex = roll.seedHex
        val seededRandom = roll.random

        val unlocked = if (initial || current.asianPercPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.asianPercPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val resolvedGenre = roll.resolvedGenre
        val rawGenerated = AsianPercSynth.generateRandomAsianPercKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
        val shapedGenerated = shapeLiveBank(
            rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.asianPercPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(18, rollGen)) return@withContext
            val livePads = _state.value.asianPercPads
            if (bankEditedDuringRoll(current.asianPercPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(18, livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = asianPercHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedAsianPercGenre = resolvedGenre,
                    asianPercSeedHex = seedHex,
                    asianPercPads = merged,
                    canPrevAsianPercKit = canPrev,
                    canNextAsianPercKit = canNext,
                    statusMessage = if (it.activeTab == 18) "ASI: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollMalletKitImpl(initial: Boolean = false, explicitSeed: Int? = null) {
    malletRollJob?.cancel()
    val rollGen = nextRollGeneration(MalletBarSynth.TAB)
    malletRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val unlocked = if (initial || current.malletPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.malletPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) {
            withContext(Dispatchers.Main.immediate) {
                if (_state.value.activeTab == MalletBarSynth.TAB) {
                    _state.update { it.copy(statusMessage = "ALL 16 MLT PADS LOCKED") }
                }
            }
            return@launch
        }
        val roll = GenerationCoordinator.prepareLive(current.selectedMalletGenre, MalletBarSynth::resolveGenre,
            current.resolvedMalletGenre, initial, explicitSeed, current.malletSeedHex, malletHistory.recentRolls)
        val seedInt = roll.seedInt
        val seedHex = roll.seedHex
        val seededRandom = roll.random
        if (unlocked.isEmpty()) return@launch
        val resolvedGenre = roll.resolvedGenre
        val rawGenerated = MalletBarSynth.generateRandomMalletKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
        val shapedGenerated = shapeLiveBank(
            rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked,
            contextPads = if (initial || explicitSeed != null) emptyList() else current.malletPads
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(MalletBarSynth.TAB, rollGen)) return@withContext
            val livePads = _state.value.malletPads
            if (bankEditedDuringRoll(current.malletPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(MalletBarSynth.TAB, livePads, shapedGenerated, unlocked, initial)
            val (canPrev, canNext) = malletHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedMalletGenre = resolvedGenre,
                    malletSeedHex = seedHex,
                    malletPads = merged,
                    canPrevMalletKit = canPrev,
                    canNextMalletKit = canNext,
                    statusMessage = if (it.activeTab == MalletBarSynth.TAB) "MLT: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.rollVintageDrumKitImpl(initial: Boolean = false) {
    vintageDrumRollJob?.cancel()
    val rollGen = nextRollGeneration(VintageDrumSynth.TAB)
    vintageDrumRollJob = launchRender launch@{
        val startedNs = System.nanoTime()
        val current = _state.value
        val selected = current.selectedVintageDrumGenre
        val roll = GenerationCoordinator.prepareLive(
            selected, VintageDrumSynth::resolveGenre, current.resolvedVintageDrumGenre,
            initial, explicitSeed = null, previousSeed = current.vintageDrumSeedHex,
            recent = vintageDrumHistory.recentRolls
        )
        val seedInt = roll.seedInt
        val resolvedGenre = roll.resolvedGenre
        val sameMachine = resolvedGenre.machineGroup != null &&
            resolvedGenre.machineGroup == current.resolvedVintageDrumGenre.machineGroup
        val replaceKit = initial || (
            resolvedGenre != current.resolvedVintageDrumGenre &&
                !(current.keepLocksOnGenreChange && sameMachine)
            )
        val unlocked = if (replaceKit || current.vintageDrumPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.vintageDrumPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) {
            withContext(Dispatchers.Main.immediate) {
                if (_state.value.activeTab == VintageDrumSynth.TAB) {
                    _state.update { it.copy(statusMessage = "ALL 16 OLD PADS LOCKED") }
                }
            }
            return@launch
        }
        val seedHex = roll.seedHex
        val seededRandom = roll.random
        val (_, rawGenerated) = VintageDrumSynth.generateRandomKit(resolvedGenre, seededRandom, activePadIndices = emptySet()) { ensureActive() }
        val shapedGenerated = shapeLiveBank(
            rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked
        )
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            if (!isCurrentRollGeneration(VintageDrumSynth.TAB, rollGen)) return@withContext
            val livePads = _state.value.vintageDrumPads
            if (bankEditedDuringRoll(current.vintageDrumPads, livePads)) return@withContext
            val merged = mergeRollAndInvalidateUndo(VintageDrumSynth.TAB, livePads, shapedGenerated, unlocked, replaceKit)
            val (canPrev, canNext) = vintageDrumHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    selectedVintageDrumGenre = if (
                        it.selectedVintageDrumGenre == selected && selected != VintageDrumGenre.ANY
                    ) resolvedGenre else it.selectedVintageDrumGenre,
                    resolvedVintageDrumGenre = resolvedGenre,
                    vintageDrumSeedHex = seedHex,
                    vintageDrumPads = merged,
                    canPrevVintageDrumKit = canPrev,
                    canNextVintageDrumKit = canNext,
                    statusMessage = if (it.activeTab == VintageDrumSynth.TAB) "OLD: ${resolvedGenre.shortLabel.uppercase()} #$seedHex [${merged.count { p -> p.isLocked }} LCK] • ${(System.nanoTime() - startedNs) / 1_000_000} ms" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

fun RandomPadGeneratorViewModel.stepPrevKitImpl() {
    val tab = _state.value.activeTab.takeIf { it in VALID_ENGINE_TABS } ?: lastKitTab
    var stepped = false
    fun <G> onStep(entry: KitHistoryEntry<G>?, apply: (KitHistoryEntry<G>) -> Unit) {
        if (entry == null) return
        stepped = true
        cancelRollForTab(tab)
        tweakJob?.cancel()
        clearPadUndoForTab(tab)
        apply(entry)
    }
    when (tab) {
        1 -> sub808History.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selected808Genre = if (it.selected808Genre == Sub808Genre.ANY) Sub808Genre.ANY else e.genre, resolved808Genre = e.genre, sub808SeedHex = e.seedHex, sub808Pads = e.pads, canPrev808Kit = prev, canNext808Kit = next, statusMessage = "PREV 808: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        2 -> fmHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedFmGenre = if (it.selectedFmGenre == FmDrumGenre.ANY) FmDrumGenre.ANY else e.genre, resolvedFmGenre = e.genre, fmSeedHex = e.seedHex, fmPads = e.pads, canPrevFmKit = prev, canNextFmKit = next, statusMessage = "PREV FM: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        3 -> modalHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedHybridGenre = if (it.selectedHybridGenre == HybridDrumGenre.ANY) HybridDrumGenre.ANY else e.genre, resolvedHybridGenre = e.genre, modalSeedHex = e.seedHex, modalPads = e.pads, canPrevModalKit = prev, canNextModalKit = next, statusMessage = "PREV HYB: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        4 -> chipHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedChipGenre = if (it.selectedChipGenre == ChipDrumGenre.ANY) ChipDrumGenre.ANY else e.genre, resolvedChipGenre = e.genre, chipSeedHex = e.seedHex, chipPads = e.pads, canPrevChipKit = prev, canNextChipKit = next, statusMessage = "PREV CHP: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        5 -> additiveHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedAdditiveGenre = if (it.selectedAdditiveGenre == AdditiveDrumGenre.ANY) AdditiveDrumGenre.ANY else e.genre, resolvedAdditiveGenre = e.genre, additiveSeedHex = e.seedHex, additivePads = e.pads, canPrevAdditiveKit = prev, canNextAdditiveKit = next, statusMessage = "PREV ADD: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        7 -> percHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedPercGenre = if (it.selectedPercGenre == HandPercGenre.ANY) HandPercGenre.ANY else e.genre, resolvedPercGenre = e.genre, percSeedHex = e.seedHex, percPads = e.pads, canPrevPercKit = prev, canNextPercKit = next, statusMessage = "PREV LAT: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        DrumHitBank.BASS_DRUM.tab -> bassDrumHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, kitTuning = it.kitTuning + (DrumHitBank.BASS_DRUM.tab to KitTuning(e.rootNote, e.scale)), bassDrumSeedHex = e.seedHex, bassDrumPads = e.pads, canPrevBassDrumKit = prev, canNextBassDrumKit = next, statusMessage = "PREV BD: #${e.seedHex}") }
        } }
        DrumHitBank.SNARE_DRUM.tab -> snareDrumHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, kitTuning = it.kitTuning + (DrumHitBank.SNARE_DRUM.tab to KitTuning(e.rootNote, e.scale)), snareDrumSeedHex = e.seedHex, snareDrumPads = e.pads, canPrevSnareDrumKit = prev, canNextSnareDrumKit = next, statusMessage = "PREV SN: #${e.seedHex}") }
        } }
        DrumHitBank.COWBELL.tab -> cowbellAgogoHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, kitTuning = it.kitTuning + (DrumHitBank.COWBELL.tab to KitTuning(e.rootNote, e.scale)), cowbellAgogoSeedHex = e.seedHex, cowbellAgogoPads = e.pads, canPrevCowbellAgogoKit = prev, canNextCowbellAgogoKit = next, statusMessage = "PREV CB: #${e.seedHex}") }
        } }
        DrumHitBank.HI_HAT.tab -> hiHatHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, kitTuning = it.kitTuning + (DrumHitBank.HI_HAT.tab to KitTuning(e.rootNote, e.scale)), hiHatSeedHex = e.seedHex, hiHatPads = e.pads, canPrevHiHatKit = prev, canNextHiHatKit = next, statusMessage = "PREV HH: #${e.seedHex}") }
        } }
        DrumHitBank.HANDCLAP.tab -> handclapHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, kitTuning = it.kitTuning + (DrumHitBank.HANDCLAP.tab to KitTuning(e.rootNote, e.scale)), handclapSeedHex = e.seedHex, handclapPads = e.pads, canPrevHandclapKit = prev, canNextHandclapKit = next, statusMessage = "PREV HC: #${e.seedHex}") }
        } }
        ReggaeSkankSynth.TAB -> skankHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedSkankGenre = if (it.selectedSkankGenre == ReggaeSkankGenre.ANY) ReggaeSkankGenre.ANY else e.genre, resolvedSkankGenre = e.genre, kitTuning = it.kitTuning + (ReggaeSkankSynth.TAB to KitTuning(e.rootNote, e.scale)), skankSeedHex = e.seedHex, skankPads = e.pads, canPrevSkankKit = prev, canNextSkankKit = next, statusMessage = "PREV SK: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        SfxSynth.TAB -> sfxHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedSfxGenre = if (it.selectedSfxGenre == SfxGenre.ANY) SfxGenre.ANY else e.genre, resolvedSfxGenre = e.genre, kitTuning = it.kitTuning + (SfxSynth.TAB to KitTuning(e.rootNote, e.scale)), sfxSeedHex = e.seedHex, sfxPads = e.pads, canPrevSfxKit = prev, canNextSfxKit = next, statusMessage = "PREV SFX: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        ArcadeSynth.TAB -> arcadeHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedArcadeGenre = if (it.selectedArcadeGenre == ArcadeGenre.ANY) ArcadeGenre.ANY else e.genre, resolvedArcadeGenre = e.genre, kitTuning = it.kitTuning + (ArcadeSynth.TAB to KitTuning(e.rootNote, e.scale)), arcadeSeedHex = e.seedHex, arcadePads = e.pads, canPrevArcadeKit = prev, canNextArcadeKit = next, statusMessage = "PREV FX2: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        GlitchSynth.TAB -> glitchHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedGlitchGenre = if (it.selectedGlitchGenre == GlitchGenre.ANY) GlitchGenre.ANY else e.genre, resolvedGlitchGenre = e.genre, kitTuning = it.kitTuning + (GlitchSynth.TAB to KitTuning(e.rootNote, e.scale)), glitchSeedHex = e.seedHex, glitchPads = e.pads, canPrevGlitchKit = prev, canNextGlitchKit = next, statusMessage = "PREV FX3: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        12 -> membraneHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedMembraneGenre = if (it.selectedMembraneGenre == MembraneDrumGenre.ANY) MembraneDrumGenre.ANY else e.genre, resolvedMembraneGenre = e.genre, membraneSeedHex = e.seedHex, membranePads = e.pads, canPrevMembraneKit = prev, canNextMembraneKit = next, statusMessage = "PREV PRC: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        17 -> africanPercHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedAfricanPercGenre = if (it.selectedAfricanPercGenre == AfricanPercGenre.ANY) AfricanPercGenre.ANY else e.genre, resolvedAfricanPercGenre = e.genre, africanPercSeedHex = e.seedHex, africanPercPads = e.pads, canPrevAfricanPercKit = prev, canNextAfricanPercKit = next, statusMessage = "PREV AFR: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        18 -> asianPercHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedAsianPercGenre = if (it.selectedAsianPercGenre == AsianPercGenre.ANY) AsianPercGenre.ANY else e.genre, resolvedAsianPercGenre = e.genre, asianPercSeedHex = e.seedHex, asianPercPads = e.pads, canPrevAsianPercKit = prev, canNextAsianPercKit = next, statusMessage = "PREV ASI: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        MalletBarSynth.TAB -> malletHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedMalletGenre = if (it.selectedMalletGenre == MalletGenre.ANY) MalletGenre.ANY else e.genre, resolvedMalletGenre = e.genre, malletSeedHex = e.seedHex, malletPads = e.pads, canPrevMalletKit = prev, canNextMalletKit = next, statusMessage = "PREV MLT: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        VintageDrumSynth.TAB -> vintageDrumHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(selectedVintageDrumGenre = if (it.selectedVintageDrumGenre == VintageDrumGenre.ANY) VintageDrumGenre.ANY else e.genre, resolvedVintageDrumGenre = e.genre, vintageDrumSeedHex = e.seedHex, vintageDrumPads = e.pads, canPrevVintageDrumKit = prev, canNextVintageDrumKit = next, statusMessage = "PREV OLD: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        else -> drumHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, kitBpmOverride = null, selectedDrumGenre = if (it.selectedDrumGenre == KitFlavor.RANDOM) KitFlavor.RANDOM else e.genre, resolvedDrumGenre = e.genre, drumSeedHex = e.seedHex, drumPads = e.pads, canPrevDrumKit = prev, canNextDrumKit = next, statusMessage = "PREV VA: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
    }
    if (stepped) persistAsync()
}

fun RandomPadGeneratorViewModel.stepNextKitImpl() {
    val tab = _state.value.activeTab.takeIf { it in VALID_ENGINE_TABS } ?: lastKitTab
    var stepped = false
    fun <G> onStep(entry: KitHistoryEntry<G>?, apply: (KitHistoryEntry<G>) -> Unit) {
        if (entry == null) return
        stepped = true
        cancelRollForTab(tab)
        tweakJob?.cancel()
        clearPadUndoForTab(tab)
        apply(entry)
    }
    when (tab) {
        1 -> sub808History.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selected808Genre = if (it.selected808Genre == Sub808Genre.ANY) Sub808Genre.ANY else e.genre, resolved808Genre = e.genre, sub808SeedHex = e.seedHex, sub808Pads = e.pads, canPrev808Kit = prev, canNext808Kit = next, statusMessage = "NEXT 808: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        2 -> fmHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedFmGenre = if (it.selectedFmGenre == FmDrumGenre.ANY) FmDrumGenre.ANY else e.genre, resolvedFmGenre = e.genre, fmSeedHex = e.seedHex, fmPads = e.pads, canPrevFmKit = prev, canNextFmKit = next, statusMessage = "NEXT FM: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        3 -> modalHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedHybridGenre = if (it.selectedHybridGenre == HybridDrumGenre.ANY) HybridDrumGenre.ANY else e.genre, resolvedHybridGenre = e.genre, modalSeedHex = e.seedHex, modalPads = e.pads, canPrevModalKit = prev, canNextModalKit = next, statusMessage = "NEXT HYB: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        4 -> chipHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedChipGenre = if (it.selectedChipGenre == ChipDrumGenre.ANY) ChipDrumGenre.ANY else e.genre, resolvedChipGenre = e.genre, chipSeedHex = e.seedHex, chipPads = e.pads, canPrevChipKit = prev, canNextChipKit = next, statusMessage = "NEXT CHP: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        5 -> additiveHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedAdditiveGenre = if (it.selectedAdditiveGenre == AdditiveDrumGenre.ANY) AdditiveDrumGenre.ANY else e.genre, resolvedAdditiveGenre = e.genre, additiveSeedHex = e.seedHex, additivePads = e.pads, canPrevAdditiveKit = prev, canNextAdditiveKit = next, statusMessage = "NEXT ADD: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        7 -> percHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedPercGenre = if (it.selectedPercGenre == HandPercGenre.ANY) HandPercGenre.ANY else e.genre, resolvedPercGenre = e.genre, percSeedHex = e.seedHex, percPads = e.pads, canPrevPercKit = prev, canNextPercKit = next, statusMessage = "NEXT LAT: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        DrumHitBank.BASS_DRUM.tab -> bassDrumHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, kitTuning = it.kitTuning + (DrumHitBank.BASS_DRUM.tab to KitTuning(e.rootNote, e.scale)), bassDrumSeedHex = e.seedHex, bassDrumPads = e.pads, canPrevBassDrumKit = prev, canNextBassDrumKit = next, statusMessage = "NEXT BD: #${e.seedHex}") }
        } }
        DrumHitBank.SNARE_DRUM.tab -> snareDrumHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, kitTuning = it.kitTuning + (DrumHitBank.SNARE_DRUM.tab to KitTuning(e.rootNote, e.scale)), snareDrumSeedHex = e.seedHex, snareDrumPads = e.pads, canPrevSnareDrumKit = prev, canNextSnareDrumKit = next, statusMessage = "NEXT SN: #${e.seedHex}") }
        } }
        DrumHitBank.COWBELL.tab -> cowbellAgogoHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, kitTuning = it.kitTuning + (DrumHitBank.COWBELL.tab to KitTuning(e.rootNote, e.scale)), cowbellAgogoSeedHex = e.seedHex, cowbellAgogoPads = e.pads, canPrevCowbellAgogoKit = prev, canNextCowbellAgogoKit = next, statusMessage = "NEXT CB: #${e.seedHex}") }
        } }
        DrumHitBank.HI_HAT.tab -> hiHatHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, kitTuning = it.kitTuning + (DrumHitBank.HI_HAT.tab to KitTuning(e.rootNote, e.scale)), hiHatSeedHex = e.seedHex, hiHatPads = e.pads, canPrevHiHatKit = prev, canNextHiHatKit = next, statusMessage = "NEXT HH: #${e.seedHex}") }
        } }
        DrumHitBank.HANDCLAP.tab -> handclapHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, kitTuning = it.kitTuning + (DrumHitBank.HANDCLAP.tab to KitTuning(e.rootNote, e.scale)), handclapSeedHex = e.seedHex, handclapPads = e.pads, canPrevHandclapKit = prev, canNextHandclapKit = next, statusMessage = "NEXT HC: #${e.seedHex}") }
        } }
        ReggaeSkankSynth.TAB -> skankHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedSkankGenre = if (it.selectedSkankGenre == ReggaeSkankGenre.ANY) ReggaeSkankGenre.ANY else e.genre, resolvedSkankGenre = e.genre, kitTuning = it.kitTuning + (ReggaeSkankSynth.TAB to KitTuning(e.rootNote, e.scale)), skankSeedHex = e.seedHex, skankPads = e.pads, canPrevSkankKit = prev, canNextSkankKit = next, statusMessage = "NEXT SK: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        SfxSynth.TAB -> sfxHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedSfxGenre = if (it.selectedSfxGenre == SfxGenre.ANY) SfxGenre.ANY else e.genre, resolvedSfxGenre = e.genre, kitTuning = it.kitTuning + (SfxSynth.TAB to KitTuning(e.rootNote, e.scale)), sfxSeedHex = e.seedHex, sfxPads = e.pads, canPrevSfxKit = prev, canNextSfxKit = next, statusMessage = "NEXT SFX: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        ArcadeSynth.TAB -> arcadeHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedArcadeGenre = if (it.selectedArcadeGenre == ArcadeGenre.ANY) ArcadeGenre.ANY else e.genre, resolvedArcadeGenre = e.genre, kitTuning = it.kitTuning + (ArcadeSynth.TAB to KitTuning(e.rootNote, e.scale)), arcadeSeedHex = e.seedHex, arcadePads = e.pads, canPrevArcadeKit = prev, canNextArcadeKit = next, statusMessage = "NEXT FX2: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        GlitchSynth.TAB -> glitchHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedGlitchGenre = if (it.selectedGlitchGenre == GlitchGenre.ANY) GlitchGenre.ANY else e.genre, resolvedGlitchGenre = e.genre, kitTuning = it.kitTuning + (GlitchSynth.TAB to KitTuning(e.rootNote, e.scale)), glitchSeedHex = e.seedHex, glitchPads = e.pads, canPrevGlitchKit = prev, canNextGlitchKit = next, statusMessage = "NEXT FX3: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        12 -> membraneHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedMembraneGenre = if (it.selectedMembraneGenre == MembraneDrumGenre.ANY) MembraneDrumGenre.ANY else e.genre, resolvedMembraneGenre = e.genre, membraneSeedHex = e.seedHex, membranePads = e.pads, canPrevMembraneKit = prev, canNextMembraneKit = next, statusMessage = "NEXT PRC: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        17 -> africanPercHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedAfricanPercGenre = if (it.selectedAfricanPercGenre == AfricanPercGenre.ANY) AfricanPercGenre.ANY else e.genre, resolvedAfricanPercGenre = e.genre, africanPercSeedHex = e.seedHex, africanPercPads = e.pads, canPrevAfricanPercKit = prev, canNextAfricanPercKit = next, statusMessage = "NEXT AFR: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        18 -> asianPercHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedAsianPercGenre = if (it.selectedAsianPercGenre == AsianPercGenre.ANY) AsianPercGenre.ANY else e.genre, resolvedAsianPercGenre = e.genre, asianPercSeedHex = e.seedHex, asianPercPads = e.pads, canPrevAsianPercKit = prev, canNextAsianPercKit = next, statusMessage = "NEXT ASI: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        MalletBarSynth.TAB -> malletHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedMalletGenre = if (it.selectedMalletGenre == MalletGenre.ANY) MalletGenre.ANY else e.genre, resolvedMalletGenre = e.genre, malletSeedHex = e.seedHex, malletPads = e.pads, canPrevMalletKit = prev, canNextMalletKit = next, statusMessage = "NEXT MLT: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        VintageDrumSynth.TAB -> vintageDrumHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(selectedVintageDrumGenre = if (it.selectedVintageDrumGenre == VintageDrumGenre.ANY) VintageDrumGenre.ANY else e.genre, resolvedVintageDrumGenre = e.genre, vintageDrumSeedHex = e.seedHex, vintageDrumPads = e.pads, canPrevVintageDrumKit = prev, canNextVintageDrumKit = next, statusMessage = "NEXT OLD: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        else -> drumHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, kitBpmOverride = null, selectedDrumGenre = if (it.selectedDrumGenre == KitFlavor.RANDOM) KitFlavor.RANDOM else e.genre, resolvedDrumGenre = e.genre, drumSeedHex = e.seedHex, drumPads = e.pads, canPrevDrumKit = prev, canNextDrumKit = next, statusMessage = "NEXT VA: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
    }
    if (stepped) persistAsync()
}

