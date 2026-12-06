package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel.Companion.VALID_ENGINE_TABS
import java.util.Locale
import kotlin.random.Random

/** Kit rolling (18 engines) and bounded history navigation extracted from [RandomPadGeneratorViewModel]. */
internal fun RandomPadGeneratorViewModel.rollActiveKitImpl() {
    tweakJob?.cancel()
    val st = _state.value
    val targetTab = st.activeTab.takeIf { it in VALID_ENGINE_TABS } ?: lastKitTab
    val currentPads = st.padsForTab(targetTab)
    if (currentPads.size == 16 && currentPads.all { it.isLocked }) {
        _state.update { it.copy(statusMessage = "ALL 16 PADS LOCKED — UNLOCK A PAD TO ROLL") }
        return
    }
    clearPadUndoForTab(targetTab)
    when (targetTab) {
        1 -> roll808Kit(initial = false)
        2 -> rollFmKit(initial = false)
        3 -> rollModalKit(initial = false)
        4 -> rollChipKit(initial = false)
        5 -> rollAdditiveKit(initial = false)
        7 -> rollPercKit(initial = false)
        21 -> rollSfx2Kit(initial = false)
        CuicaBank.TAB -> rollCuicaKit(initial = false)
        ClavesGuiroBank.TAB -> rollClavesGuiroKit(initial = false)
        DrumHitBank.BASS_DRUM.tab -> rollBassDrumKit(initial = false)
        DrumHitBank.SNARE_DRUM.tab -> rollSnareDrumKit(initial = false)
        DrumHitBank.COWBELL.tab -> rollCowbellAgogoKit(initial = false)
        DrumHitBank.HI_HAT.tab -> rollHiHatKit(initial = false)
        DrumHitBank.HANDCLAP.tab -> rollHandclapKit(initial = false)
        12 -> rollMembraneKit(initial = false)
        17 -> rollAfricanPercKit(initial = false)
        18 -> rollAsianPercKit(initial = false)
        MalletBarSynth.TAB -> rollMalletKit(initial = false)
        VintageDrumSynth.TAB -> rollVintageDrumKit(initial = false)
        else -> rollDrumKit(initial = false)
    }
}

internal fun RandomPadGeneratorViewModel.rollDrumKitImpl(initial: Boolean = false) {
    drumRollJob?.cancel()
    drumRollJob = launchRender launch@{
        val current = _state.value
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)

        val unlocked = if (initial || current.drumPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.drumPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        val resolvedGenre = KitGenerator.resolveFlavor(current.selectedDrumGenre, Random(seedInt xor 0x404B00))
        val renderPads = emptySet<Int>()
        val rawGenerated = KitGenerator.generateRandomKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {

            val livePads = _state.value.drumPads
            val mergedPads = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)
            val (canPrev, canNext) = drumHistory.push(seedHex, resolvedGenre, mergedPads, current.rootNote, current.selectedScale)
            _state.update { st ->
                st.copy(
                    resolvedDrumGenre = resolvedGenre,
                    drumSeedHex = seedHex,
                    drumPads = mergedPads,
                    canPrevDrumKit = canPrev,
                    canNextDrumKit = canNext,
                    statusMessage = if (st.activeTab == 0) "VA: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${mergedPads.count { pad -> pad.isLocked }} LCK]" else st.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.roll808KitImpl(initial: Boolean = false) {
    sub808RollJob?.cancel()
    sub808RollJob = launchRender launch@{
        val current = _state.value
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)

        val unlocked = if (initial || current.sub808Pads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.sub808Pads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        val resolvedGenre = Sub808Synth.resolveGenre(current.selected808Genre, Random(seedInt xor 0x404B00))
        val renderPads = emptySet<Int>()
        val rawGenerated = Sub808KitGenerator.generateRandom808Kit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {

            val livePads = _state.value.sub808Pads
            val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = sub808History.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolved808Genre = resolvedGenre,
                    sub808SeedHex = seedHex,
                    sub808Pads = merged,
                    canPrev808Kit = canPrev,
                    canNext808Kit = canNext,
                    statusMessage = if (it.activeTab == 1) "808: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollFmKitImpl(initial: Boolean = false) {
    fmRollJob?.cancel()
    fmRollJob = launchRender launch@{
        val current = _state.value
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)

        val unlocked = if (initial || current.fmPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.fmPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        val resolvedGenre = FmDrumSynth.resolveGenre(current.selectedFmGenre, Random(seedInt xor 0x404B00))
        val renderPads = emptySet<Int>()
        val rawGenerated = FmDrumSynth.generateRandomFmKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = runInterruptible {
            KitShaper.shapeKit(
                rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked,
                maxParallelism = if (current.isGroovePlaying) 2 else Int.MAX_VALUE
            ) { ensureActive() }
        }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {

            val livePads = _state.value.fmPads
            val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = fmHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedFmGenre = resolvedGenre,
                    fmSeedHex = seedHex,
                    fmPads = merged,
                    canPrevFmKit = canPrev,
                    canNextFmKit = canNext,
                    statusMessage = if (it.activeTab == 2) "FM: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollModalKitImpl(initial: Boolean = false) {
    modalRollJob?.cancel()
    modalRollJob = launchRender launch@{
        val current = _state.value
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)

        val unlocked = if (initial || current.modalPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.modalPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        val resolvedGenre = ModalDrumSynth.resolveGenre(current.selectedModalGenre, Random(seedInt xor 0x404B00))
        val renderPads = emptySet<Int>()
        val rawGenerated = ModalDrumSynth.generateRandomModalKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {

            val livePads = _state.value.modalPads
            val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = modalHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedModalGenre = resolvedGenre,
                    modalSeedHex = seedHex,
                    modalPads = merged,
                    canPrevModalKit = canPrev,
                    canNextModalKit = canNext,
                    statusMessage = if (it.activeTab == 3) "MDL: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollChipKitImpl(initial: Boolean = false) {
    chipRollJob?.cancel()
    chipRollJob = launchRender launch@{
        val current = _state.value
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)

        val unlocked = if (initial || current.chipPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.chipPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        val resolvedGenre = ChipDrumSynth.resolveGenre(current.selectedChipGenre, Random(seedInt xor 0x404B00))
        val renderPads = emptySet<Int>()
        val rawGenerated = ChipDrumSynth.generateRandomChipKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {

            val livePads = _state.value.chipPads
            val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = chipHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedChipGenre = resolvedGenre,
                    chipSeedHex = seedHex,
                    chipPads = merged,
                    canPrevChipKit = canPrev,
                    canNextChipKit = canNext,
                    statusMessage = if (it.activeTab == 4) "CHP: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollAdditiveKitImpl(initial: Boolean = false) {
    additiveRollJob?.cancel()
    additiveRollJob = launchRender launch@{
        val current = _state.value
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)

        val unlocked = if (initial || current.additivePads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.additivePads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        val resolvedGenre = AdditiveDrumSynth.resolveGenre(current.selectedAdditiveGenre, Random(seedInt xor 0x404B00))
        val renderPads = emptySet<Int>()
        val rawGenerated = AdditiveDrumSynth.generateRandomAdditiveKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {

            val livePads = _state.value.additivePads
            val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = additiveHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedAdditiveGenre = resolvedGenre,
                    additiveSeedHex = seedHex,
                    additivePads = merged,
                    canPrevAdditiveKit = canPrev,
                    canNextAdditiveKit = canNext,
                    statusMessage = if (it.activeTab == 5) "ADD: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollPercKitImpl(initial: Boolean = false) {
    percRollJob?.cancel()
    percRollJob = launchRender launch@{
        val current = _state.value
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)

        val unlocked = if (initial || current.percPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.percPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        val resolvedGenre = HandPercSynth.resolveGenre(current.selectedPercGenre, Random(seedInt xor 0x404B00))
        val renderPads = emptySet<Int>()
        val rawGenerated = HandPercSynth.generateRandomPercKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
        val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {

            val livePads = _state.value.percPads
            val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = percHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedPercGenre = resolvedGenre,
                    percSeedHex = seedHex,
                    percPads = merged,
                    canPrevPercKit = canPrev,
                    canNextPercKit = canNext,
                    statusMessage = if (it.activeTab == 7) "LAT: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}


internal fun RandomPadGeneratorViewModel.rollSfx2KitImpl(initial: Boolean = false) {
    sfx2RollJob?.cancel()
    sfx2RollJob = launchRender launch@{
        val current = _state.value
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)

        val unlocked = if (initial || current.sfx2Pads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.sfx2Pads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        val resolvedGenre = Sfx2Synth.resolveGenre(current.selectedSfx2Genre, Random(seedInt xor 0x404B00))
        val (_, rawGenerated) = Sfx2Synth.generateRandomSfx2Kit(resolvedGenre, seededRandom, emptySet()) { ensureActive() }
        val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            val livePads = _state.value.sfx2Pads
            val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)
            val (canPrev, canNext) = sfx2History.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedSfx2Genre = resolvedGenre,
                    sfx2SeedHex = seedHex,
                    sfx2Pads = merged,
                    canPrevSfx2Kit = canPrev,
                    canNextSfx2Kit = canNext,
                    statusMessage = if (it.activeTab == 21) "SFX: ${resolvedGenre.shortLabel.uppercase()} #$seedHex [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollCuicaKit(initial: Boolean = false) {
    cuicaRollJob?.cancel()
    cuicaRollJob = launchRender launch@{
        val current = _state.value
        val seed = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seed)
        val unlocked = if (initial || current.cuicaPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.cuicaPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        val raw = CuicaBank.generate(Random(seed), emptySet()) { ensureActive() }
        val shaped = KitShaper.shapeKit(raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked) { ensureActive() }
        withContext(Dispatchers.Main.immediate) {
            val merged = mergeRolledPads(_state.value.cuicaPads, shaped, unlocked, initial)
            val (prev, next) = cuicaHistory.push(seedHex, Unit, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    cuicaSeedHex = seedHex,
                    cuicaPads = merged,
                    canPrevCuicaKit = prev,
                    canNextCuicaKit = next,
                    statusMessage = if (it.isCuicaTab) "CUI: #$seedHex [${merged.count { pad -> pad.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}
internal fun RandomPadGeneratorViewModel.rollClavesGuiroKit(initial: Boolean = false) {
    clavesGuiroRollJob?.cancel()
    clavesGuiroRollJob = launchRender launch@{
        val current = _state.value
        val seed = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seed)
        val unlocked = if (initial || current.clavesGuiroPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.clavesGuiroPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        val raw = ClavesGuiroBank.generate(Random(seed), emptySet()) { ensureActive() }
        val shaped = KitShaper.shapeKit(raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked) { ensureActive() }
        withContext(Dispatchers.Main.immediate) {
            val merged = mergeRolledPads(_state.value.clavesGuiroPads, shaped, unlocked, initial)
            val (prev, next) = clavesGuiroHistory.push(seedHex, Unit, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    clavesGuiroSeedHex = seedHex,
                    clavesGuiroPads = merged,
                    canPrevClavesGuiroKit = prev,
                    canNextClavesGuiroKit = next,
                    statusMessage = if (it.isClavesGuiroTab) "CLG: #$seedHex [${merged.count { pad -> pad.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollBassDrumKit(initial: Boolean = false) {
    bassDrumRollJob?.cancel()
    bassDrumRollJob = launchRender launch@{
        val current = _state.value
        val seed = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seed)
        val unlocked = if (initial || current.bassDrumPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.bassDrumPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = DrumHitBank.BASS_DRUM.generate(current.rootNote, current.selectedScale, Random(seed)) { ensureActive() }
        val shaped = KitShaper.shapeKit(raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked) { ensureActive() }
        withContext(Dispatchers.Main.immediate) {
            val livePads = _state.value.bassDrumPads
            val merged = mergeRolledPads(livePads, shaped, unlocked, initial)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = bassDrumHistory.push(seedHex, Unit, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    bassDrumSeedHex = seedHex,
                    kitTuning = it.kitTuning + (DrumHitBank.BASS_DRUM.tab to KitTuning(current.rootNote, current.selectedScale)),
                    bassDrumPads = merged,
                    canPrevBassDrumKit = prev,
                    canNextBassDrumKit = next,
                    statusMessage = if (it.isBassDrumTab) "BD: #$seedHex [${merged.count { pad -> pad.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollSnareDrumKit(initial: Boolean = false) {
    snareDrumRollJob?.cancel()
    snareDrumRollJob = launchRender launch@{
        val current = _state.value
        val seed = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seed)
        val unlocked = if (initial || current.snareDrumPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.snareDrumPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = DrumHitBank.SNARE_DRUM.generate(current.rootNote, current.selectedScale, Random(seed)) { ensureActive() }
        val shaped = KitShaper.shapeKit(raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked) { ensureActive() }
        withContext(Dispatchers.Main.immediate) {
            val livePads = _state.value.snareDrumPads
            val merged = mergeRolledPads(livePads, shaped, unlocked, initial)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = snareDrumHistory.push(seedHex, Unit, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    snareDrumSeedHex = seedHex,
                    kitTuning = it.kitTuning + (DrumHitBank.SNARE_DRUM.tab to KitTuning(current.rootNote, current.selectedScale)),
                    snareDrumPads = merged,
                    canPrevSnareDrumKit = prev,
                    canNextSnareDrumKit = next,
                    statusMessage = if (it.isSnareDrumTab) "SN: #$seedHex [${merged.count { pad -> pad.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollCowbellAgogoKit(initial: Boolean = false) {
    cowbellAgogoRollJob?.cancel()
    cowbellAgogoRollJob = launchRender launch@{
        val current = _state.value
        val seed = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seed)
        val unlocked = if (initial || current.cowbellAgogoPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.cowbellAgogoPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = DrumHitBank.COWBELL.generate(current.rootNote, current.selectedScale, Random(seed)) { ensureActive() }
        val shaped = KitShaper.shapeKit(raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked) { ensureActive() }
        withContext(Dispatchers.Main.immediate) {
            val livePads = _state.value.cowbellAgogoPads
            val merged = mergeRolledPads(livePads, shaped, unlocked, initial)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = cowbellAgogoHistory.push(seedHex, Unit, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    cowbellAgogoSeedHex = seedHex,
                    kitTuning = it.kitTuning + (DrumHitBank.COWBELL.tab to KitTuning(current.rootNote, current.selectedScale)),
                    cowbellAgogoPads = merged,
                    canPrevCowbellAgogoKit = prev,
                    canNextCowbellAgogoKit = next,
                    statusMessage = if (it.isCowbellAgogoTab) "CB: #$seedHex [${merged.count { pad -> pad.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollHiHatKit(initial: Boolean = false) {
    hiHatRollJob?.cancel()
    hiHatRollJob = launchRender launch@{
        val current = _state.value
        val seed = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seed)
        val unlocked = if (initial || current.hiHatPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.hiHatPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = DrumHitBank.HI_HAT.generate(current.rootNote, current.selectedScale, Random(seed)) { ensureActive() }
        val shaped = KitShaper.shapeKit(raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked) { ensureActive() }
        withContext(Dispatchers.Main.immediate) {
            val livePads = _state.value.hiHatPads
            val merged = mergeRolledPads(livePads, shaped, unlocked, initial)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = hiHatHistory.push(seedHex, Unit, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    hiHatSeedHex = seedHex,
                    kitTuning = it.kitTuning + (DrumHitBank.HI_HAT.tab to KitTuning(current.rootNote, current.selectedScale)),
                    hiHatPads = merged,
                    canPrevHiHatKit = prev,
                    canNextHiHatKit = next,
                    statusMessage = if (it.isHiHatTab) "HH: #$seedHex [${merged.count { pad -> pad.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollHandclapKit(initial: Boolean = false) {
    handclapRollJob?.cancel()
    handclapRollJob = launchRender launch@{
        val current = _state.value
        val seed = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seed)
        val unlocked = if (initial || current.handclapPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.handclapPads.filterNot { it.isLocked }.map { it.index }.toSet()
        }
        if (unlocked.isEmpty()) return@launch
        val raw = DrumHitBank.HANDCLAP.generate(current.rootNote, current.selectedScale, Random(seed)) { ensureActive() }
        val shaped = KitShaper.shapeKit(raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, unlocked) { ensureActive() }
        withContext(Dispatchers.Main.immediate) {
            val livePads = _state.value.handclapPads
            val merged = mergeRolledPads(livePads, shaped, unlocked, initial)
            if (merged.indices.all { merged[it] === livePads.getOrNull(it) }) return@withContext
            val (prev, next) = handclapHistory.push(seedHex, Unit, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    handclapSeedHex = seedHex,
                    kitTuning = it.kitTuning + (DrumHitBank.HANDCLAP.tab to KitTuning(current.rootNote, current.selectedScale)),
                    handclapPads = merged,
                    canPrevHandclapKit = prev,
                    canNextHandclapKit = next,
                    statusMessage = if (it.isHandclapTab) "HC: #$seedHex [${merged.count { pad -> pad.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollMembraneKitImpl(initial: Boolean = false) {
    membraneRollJob?.cancel()
    membraneRollJob = launchRender launch@{
        val current = _state.value
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)

        val unlocked = if (initial || current.membranePads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.membranePads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        val resolvedGenre = MembraneDrumSynth.resolveGenre(current.selectedMembraneGenre, Random(seedInt xor 0x404B00))
        val rawGenerated = MembraneDrumSynth.generateRandomMembraneKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
        val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {

            val livePads = _state.value.membranePads
            val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = membraneHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedMembraneGenre = resolvedGenre,
                    membraneSeedHex = seedHex,
                    membranePads = merged,
                    canPrevMembraneKit = canPrev,
                    canNextMembraneKit = canNext,
                    statusMessage = if (it.activeTab == 12) "PRC: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollAfricanPercKitImpl(initial: Boolean = false) {
    africanPercRollJob?.cancel()
    africanPercRollJob = launchRender launch@{
        val current = _state.value
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)

        val unlocked = if (initial || current.africanPercPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.africanPercPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        val resolvedGenre = AfricanPercSynth.resolveGenre(current.selectedAfricanPercGenre, Random(seedInt xor 0x404B00))
        val rawGenerated = AfricanPercSynth.generateRandomAfricanPercKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
        val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {

            val livePads = _state.value.africanPercPads
            val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = africanPercHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedAfricanPercGenre = resolvedGenre,
                    africanPercSeedHex = seedHex,
                    africanPercPads = merged,
                    canPrevAfricanPercKit = canPrev,
                    canNextAfricanPercKit = canNext,
                    statusMessage = if (it.activeTab == 17) "AFR: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollAsianPercKitImpl(initial: Boolean = false) {
    asianPercRollJob?.cancel()
    asianPercRollJob = launchRender launch@{
        val current = _state.value
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)

        val unlocked = if (initial || current.asianPercPads.isEmpty()) {
            Sub808KitGenerator.ALL_PADS
        } else {
            current.asianPercPads.filter { !it.isLocked }.map { it.index }.toSet()
        }
        val resolvedGenre = AsianPercSynth.resolveGenre(current.selectedAsianPercGenre, Random(seedInt xor 0x404B00))
        val rawGenerated = AsianPercSynth.generateRandomAsianPercKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
        val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {

            val livePads = _state.value.asianPercPads
            val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

            val (canPrev, canNext) = asianPercHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedAsianPercGenre = resolvedGenre,
                    asianPercSeedHex = seedHex,
                    asianPercPads = merged,
                    canPrevAsianPercKit = canPrev,
                    canNextAsianPercKit = canNext,
                    statusMessage = if (it.activeTab == 18) "ASI: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollMalletKitImpl(initial: Boolean = false) {
    malletRollJob?.cancel()
    malletRollJob = launchRender launch@{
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
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)
        val resolvedGenre = MalletBarSynth.resolveGenre(current.selectedMalletGenre, Random(seedInt xor 0x404B00))
        val rawGenerated = MalletBarSynth.generateRandomMalletKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
        val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            tweakJob?.cancel()
            clearPadUndoForTab(MalletBarSynth.TAB)
            val livePads = _state.value.malletPads
            val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)
            val (canPrev, canNext) = malletHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    resolvedMalletGenre = resolvedGenre,
                    malletSeedHex = seedHex,
                    malletPads = merged,
                    canPrevMalletKit = canPrev,
                    canNextMalletKit = canNext,
                    statusMessage = if (it.activeTab == MalletBarSynth.TAB) "MLT: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.rollVintageDrumKitImpl(initial: Boolean = false) {
    vintageDrumRollJob?.cancel()
    vintageDrumRollJob = launchRender launch@{
        val current = _state.value
        val seedInt = Random.nextInt(0x1000, 0x10000)
        val selected = current.selectedVintageDrumGenre
        val effective = selected.takeIf { it != VintageDrumGenre.ANY } ?: current.resolvedVintageDrumGenre
        val resolvedGenre = VintageDrumSynth.resolveGenre(
            effective,
            Random(seedInt xor 0x404B00)
        )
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
        val seedHex = "%04X".format(Locale.ROOT, seedInt)
        val seededRandom = Random(seedInt)
        val (_, rawGenerated) = VintageDrumSynth.generateRandomKit(resolvedGenre, seededRandom, activePadIndices = emptySet()) { ensureActive() }
        val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
        ensureActive()
        withContext(Dispatchers.Main.immediate) {
            tweakJob?.cancel()
            clearPadUndoForTab(VintageDrumSynth.TAB)
            val livePads = _state.value.vintageDrumPads
            val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, replaceKit)
            val (canPrev, canNext) = vintageDrumHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
            _state.update {
                it.copy(
                    selectedVintageDrumGenre = if (it.selectedVintageDrumGenre == selected) resolvedGenre else it.selectedVintageDrumGenre,
                    resolvedVintageDrumGenre = resolvedGenre,
                    vintageDrumSeedHex = seedHex,
                    vintageDrumPads = merged,
                    canPrevVintageDrumKit = canPrev,
                    canNextVintageDrumKit = canNext,
                    statusMessage = if (it.activeTab == VintageDrumSynth.TAB) "OLD: ${resolvedGenre.shortLabel.uppercase()} #$seedHex [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
        }
        persistAsync()
    }
}

internal fun RandomPadGeneratorViewModel.stepPrevKitImpl() {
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
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedModalGenre = if (it.selectedModalGenre == ModalDrumGenre.ANY) ModalDrumGenre.ANY else e.genre, resolvedModalGenre = e.genre, modalSeedHex = e.seedHex, modalPads = e.pads, canPrevModalKit = prev, canNextModalKit = next, statusMessage = "PREV MDL: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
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
        21 -> sfx2History.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(selectedSfx2Genre = if (it.selectedSfx2Genre == Sfx2Genre.ANY) Sfx2Genre.ANY else e.genre, resolvedSfx2Genre = e.genre, sfx2SeedHex = e.seedHex, sfx2Pads = e.pads, canPrevSfx2Kit = prev, canNextSfx2Kit = next, statusMessage = "PREV SFX: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        CuicaBank.TAB -> cuicaHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(cuicaSeedHex = e.seedHex, cuicaPads = e.pads, canPrevCuicaKit = prev, canNextCuicaKit = next, statusMessage = "PREV CUI: #${e.seedHex}") }
        } }
        ClavesGuiroBank.TAB -> clavesGuiroHistory.stepPrev()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(clavesGuiroSeedHex = e.seedHex, clavesGuiroPads = e.pads, canPrevClavesGuiroKit = prev, canNextClavesGuiroKit = next, statusMessage = "PREV CLG: #${e.seedHex}") }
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
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedDrumGenre = if (it.selectedDrumGenre == KitFlavor.RANDOM) KitFlavor.RANDOM else e.genre, resolvedDrumGenre = e.genre, drumSeedHex = e.seedHex, drumPads = e.pads, canPrevDrumKit = prev, canNextDrumKit = next, statusMessage = "PREV VA: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
    }
    if (stepped) persistAsync()
}

internal fun RandomPadGeneratorViewModel.stepNextKitImpl() {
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
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedModalGenre = if (it.selectedModalGenre == ModalDrumGenre.ANY) ModalDrumGenre.ANY else e.genre, resolvedModalGenre = e.genre, modalSeedHex = e.seedHex, modalPads = e.pads, canPrevModalKit = prev, canNextModalKit = next, statusMessage = "NEXT MDL: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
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
        21 -> sfx2History.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(selectedSfx2Genre = if (it.selectedSfx2Genre == Sfx2Genre.ANY) Sfx2Genre.ANY else e.genre, resolvedSfx2Genre = e.genre, sfx2SeedHex = e.seedHex, sfx2Pads = e.pads, canPrevSfx2Kit = prev, canNextSfx2Kit = next, statusMessage = "NEXT SFX: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
        CuicaBank.TAB -> cuicaHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(cuicaSeedHex = e.seedHex, cuicaPads = e.pads, canPrevCuicaKit = prev, canNextCuicaKit = next, statusMessage = "NEXT CUI: #${e.seedHex}") }
        } }
        ClavesGuiroBank.TAB -> clavesGuiroHistory.stepNext()?.let { (e, prev, next) -> onStep(e) {
            _state.update { it.copy(clavesGuiroSeedHex = e.seedHex, clavesGuiroPads = e.pads, canPrevClavesGuiroKit = prev, canNextClavesGuiroKit = next, statusMessage = "NEXT CLG: #${e.seedHex}") }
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
            _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, selectedDrumGenre = if (it.selectedDrumGenre == KitFlavor.RANDOM) KitFlavor.RANDOM else e.genre, resolvedDrumGenre = e.genre, drumSeedHex = e.seedHex, drumPads = e.pads, canPrevDrumKit = prev, canNextDrumKit = next, statusMessage = "NEXT VA: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
        } }
    }
    if (stepped) persistAsync()
}

