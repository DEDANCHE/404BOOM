package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.PlatformZipDestination
import com.dedanche.sp404companion.core.storage.PlatformDocumentSource
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.core.storage.SavedUserKit
import com.dedanche.sp404companion.core.storage.VaultKitSaveRequest
import com.dedanche.sp404companion.core.storage.saveKit
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel.Companion.VALID_ENGINE_TABS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.random.Random


/** Preset Vault CRUD, ZIP backup/restore, kit morphing, and SP404K share-code codecs extracted from [RandomPadGeneratorViewModel]. */
fun RandomPadGeneratorViewModel.morphWithVaultKitImpl(kit: SavedUserKit) {
    val current = _state.value
    if (current.isExporting) return
    val tab = current.activeTab
    if (tab !in VALID_ENGINE_TABS || current.activePads.size != 16) return
    viewModelScope.launch(Dispatchers.IO) {
        val donorPads = vaultCoordinator.loadKitPads(kit)?.toPadSlotsUi()
        if (donorPads?.size != 16) {
            _state.update { it.copy(statusMessage = "ERR: CANNOT READ MORPH DONOR") }
            return@launch
        }
        withContext(Dispatchers.Main.immediate) {
            val live = _state.value
            val liveBasePads = live.activePads
            if (live.isExporting || live.activeTab != tab || liveBasePads !== current.activePads) return@withContext
            // Blend: Pads 0..3 (Lows) from active kit + Pads 4..11 (Tops/Perc) & 12..15 (Melodic) from donor kit
            val morphed = (0 until 16).map { idx ->
                val srcSlot = if (idx < 4) liveBasePads[idx] else donorPads[idx]
                srcSlot.copy(index = idx, kitPad = srcSlot.kitPad.copy(padIndex = idx))
            }
            replaceAllTabPads(tab, morphed, "MORPHED WITH ${kit.name.uppercase()}")
        }
    }
}

fun RandomPadGeneratorViewModel.morphWithPrevHistoryImpl() {
    val current = _state.value
    if (current.isExporting) return
    val tab = current.activeTab
    val basePads = current.activePads
    if (tab !in VALID_ENGINE_TABS || basePads.size != 16) return
    val prevPads = historyForTab(tab).prevPads() ?: return
    val morphed = (0 until 16).map { idx ->
        val srcSlot = if (idx < 4) basePads[idx] else prevPads[idx]
        srcSlot.copy(index = idx, kitPad = srcSlot.kitPad.copy(padIndex = idx))
    }
    replaceAllTabPads(tab, morphed, "MORPHED ACTIVE LOWS + PREV TOPS")
}

fun RandomPadGeneratorViewModel.replaceAllTabPads(tab: Int, pads: List<PadSlotUi>, msg: String) {
    if (!acceptsBankPads(tab, pads)) {
        _state.update { it.copy(statusMessage = "ERR: MORPH DONOR HAS INCOMPATIBLE PADS") }
        return
    }
    cancelRollForTab(tab)
    tweakJob?.cancel()
    clearPadUndoForTab(tab)
    if (tab != EngineTab.COLLECTOR_TAB_ID) updateHistoryForTab(tab, pads)
    _state.update { cur ->
        if (tab == EngineTab.COLLECTOR_TAB_ID) {
            val banks = cur.collectorBanks.toMutableList()
            val idx = cur.activeCollectorBankIndex.coerceIn(0, (banks.size - 1).coerceAtLeast(0))
            if (idx < banks.size) banks[idx] = pads
            cur.withCollectorAudio(banks, msg)
        } else {
            cur.withEnginePads(tab, pads, msg)
        }
    }
    persistAsync()
}

fun RandomPadGeneratorViewModel.writeVaultBackupImpl(sink: PlatformZipDestination?) {
    if (sink == null) return
    launchVaultWrite {
        val res = runCatchingCancellable {
            publishLocalZip(sink) { vaultStorage.exportVaultToZip(it) }
        }
        _state.update {
            it.copy(
                statusMessage = res.fold(
                    onSuccess = { count -> "OK: BACKED UP $count VAULT KITS" },
                    onFailure = { err -> "ERR: ${err.message ?: "BACKUP FAIL"}" }
                )
            )
        }
    }
}

fun RandomPadGeneratorViewModel.restoreVaultImpl(source: PlatformDocumentSource?) {
    if (source == null) return
    launchVaultWrite {
        vaultCoordinator.importVault(
            openInput = { source.openInputStream() }
        ) { updatedList, res ->
            _state.update {
                it.copy(
                    savedKits = updatedList,
                    statusMessage = res.fold(
                        onSuccess = { count -> "OK: RESTORED $count KITS TO VAULT" },
                        onFailure = { err -> "ERR: ${err.message ?: "RESTORE FAIL"}" }
                    )
                )
            }
        }
    }
}

fun RandomPadGeneratorViewModel.buildActiveKitShareCodeImpl(current: GeneratorUiState): String {
    if (current.activeTab !in VALID_ENGINE_TABS) return ""
    val (tag, genreName, seed) = when (current.activeTab) {
        1 -> Triple("808", current.resolved808Genre.name, current.sub808SeedHex)
        2 -> Triple("FM", current.resolvedFmGenre.name, current.fmSeedHex)
        3 -> Triple("HYB", current.resolvedHybridGenre.name, current.modalSeedHex)
        4 -> Triple("CHP", current.resolvedChipGenre.name, current.chipSeedHex)
        5 -> Triple("ADD", current.resolvedAdditiveGenre.name, current.additiveSeedHex)
        7 -> Triple("LAT", current.resolvedPercGenre.name, current.percSeedHex)
        DrumHitBank.BASS_DRUM.tab -> Triple("BD", DrumHitBank.GENRE, current.bassDrumSeedHex)
        DrumHitBank.SNARE_DRUM.tab -> Triple("SN", DrumHitBank.GENRE, current.snareDrumSeedHex)
        DrumHitBank.COWBELL.tab -> Triple("CB", DrumHitBank.GENRE, current.cowbellAgogoSeedHex)
        DrumHitBank.HI_HAT.tab -> Triple("HH", DrumHitBank.GENRE, current.hiHatSeedHex)
        DrumHitBank.HANDCLAP.tab -> Triple("HC", DrumHitBank.GENRE, current.handclapSeedHex)
        ReggaeSkankSynth.TAB -> Triple("SK", current.resolvedSkankGenre.name, current.skankSeedHex)
        SfxSynth.TAB -> Triple("SFX", current.resolvedSfxGenre.name, current.sfxSeedHex)
        ArcadeSynth.TAB -> Triple("ARC", current.resolvedArcadeGenre.name, current.arcadeSeedHex)
        GlitchSynth.TAB -> Triple("GLT", current.resolvedGlitchGenre.name, current.glitchSeedHex)
        12 -> Triple("PRC", current.resolvedMembraneGenre.name, current.membraneSeedHex)
        17 -> Triple("AFR", current.resolvedAfricanPercGenre.name, current.africanPercSeedHex)
        18 -> Triple("ASI", current.resolvedAsianPercGenre.name, current.asianPercSeedHex)
        MalletBarSynth.TAB -> Triple("MLT", current.resolvedMalletGenre.name, current.malletSeedHex)
        VintageDrumSynth.TAB -> Triple("OLD", current.resolvedVintageDrumGenre.name, current.vintageDrumSeedHex)
        else -> Triple("VA", current.resolvedDrumGenre.name, current.drumSeedHex)
    }
    val tuning = current.kitTuning[current.activeTab] ?: KitTuning(current.rootNote, current.selectedScale)
    val shaping = buildShapingConfig(current, current.activeTab) ?: KitShapingConfig()
    if (KitShareCodec.supportsSnapshot(tag)) {
        return KitShareCodec.encodeSnapshot(tag, genreName, tuning.rootNote, tuning.scale,
            current.activeBpm, seed, current.activePads.toStoredPadSlots(), shaping)
    }
    return KitShareCodec.encode(
        engineTag = tag,
        genreEnumName = genreName,
        rootNote = tuning.rootNote,
        scale = tuning.scale,
        bpm = current.activeBpm,
        seedHex = seed,
        pads = current.activePads.toStoredPadSlots(),
        shaping = shaping
    )
}


fun RandomPadGeneratorViewModel.prepareActiveKitPackImpl(): String? {
    val current = _state.value
    if (!canSaveActiveKit(current)) return null
    pendingKitPack = current
    return "404BOOM_KIT_PACK.zip"
}

fun RandomPadGeneratorViewModel.writeActiveKitPackImpl(sink: PlatformZipDestination?) {
    val current = pendingKitPack
    pendingKitPack = null
    if (sink == null) return
    launchVaultWrite {
        val result = runCatchingCancellable {
            if (current == null) {
                discardUnusedZip(sink)
                error("Kit selection expired. Choose the kit again.")
            }
            publishLocalZip(sink) { out ->
                val directory = java.nio.file.Files.createTempDirectory(paths.cacheDir.toPath(), "kit_pack_").toFile()
                try {
                    val pack = PresetVaultStorage(directory)
                    checkNotNull(saveKitSnapshot(pack, current)) { "Cannot prepare kit pack" }
                    pack.exportVaultToZip(out)
                } finally {
                    directory.deleteRecursively()
                }
            }
        }
        _state.update {
            it.copy(statusMessage = result.fold(
                onSuccess = { "OK: EXPORTED ACTIVE KIT PACK" },
                onFailure = { error -> "ERR: ${error.message ?: "KIT PACK EXPORT FAILED"}" }
            ))
        }
    }
}

fun RandomPadGeneratorViewModel.canSaveActiveKit(current: GeneratorUiState): Boolean {
    if (current.activeTab !in VALID_ENGINE_TABS || current.activePads.size != 16) {
        _state.update { it.copy(statusMessage = "SWITCH TO AN ENGINE TAB TO SAVE KIT") }
        return false
    }
    if (acceptsBankPads(current.activeTab, current.activePads)) return true
    _state.update { it.copy(statusMessage = "ERR: KIT CONTAINS INCOMPATIBLE PADS") }
    return false
}

fun RandomPadGeneratorViewModel.saveActiveKitToVaultImpl(customName: String = "", rawTags: String = "") {
    val current = _state.value
    if (!canSaveActiveKit(current)) return
    launchVaultWrite {
        vaultCoordinator.saveKit(buildVaultKitSaveRequest(current, customName, rawTags)) { result ->
            _state.update {
                it.copy(
                    savedKits = result.kits,
                    statusMessage = result.savedKit?.let { saved ->
                        "SAVED TO VAULT: ${saved.name.uppercase()}"
                    } ?: "ERR: VAULT SAVE FAILED"
                )
            }
        }
    }
}

fun RandomPadGeneratorViewModel.saveKitSnapshot(
    destination: PresetVaultStorage,
    current: GeneratorUiState,
    customName: String = "",
    rawTags: String = ""
): SavedUserKit? {
    return destination.saveKit(buildVaultKitSaveRequest(current, customName, rawTags))
}

fun RandomPadGeneratorViewModel.buildVaultKitSaveRequest(
    current: GeneratorUiState,
    customName: String = "",
    rawTags: String = ""
): VaultKitSaveRequest {
    val (tag, genreShort, genreEnumName) = when (current.activeTab) {
        1 -> Triple("808", current.resolved808Genre.shortLabel, current.resolved808Genre.name)
        2 -> Triple("FM", current.resolvedFmGenre.shortLabel, current.resolvedFmGenre.name)
        3 -> Triple("HYB", current.resolvedHybridGenre.shortLabel, current.resolvedHybridGenre.name)
        4 -> Triple("CHP", current.resolvedChipGenre.shortLabel, current.resolvedChipGenre.name)
        5 -> Triple("ADD", current.resolvedAdditiveGenre.shortLabel, current.resolvedAdditiveGenre.name)
        7 -> Triple("LAT", current.resolvedPercGenre.shortLabel, current.resolvedPercGenre.name)
        DrumHitBank.BASS_DRUM.tab -> Triple("BD", DrumHitBank.GENRE, DrumHitBank.GENRE)
        DrumHitBank.SNARE_DRUM.tab -> Triple("SN", DrumHitBank.GENRE, DrumHitBank.GENRE)
        DrumHitBank.COWBELL.tab -> Triple("CB", DrumHitBank.GENRE, DrumHitBank.GENRE)
        DrumHitBank.HI_HAT.tab -> Triple("HH", DrumHitBank.GENRE, DrumHitBank.GENRE)
        DrumHitBank.HANDCLAP.tab -> Triple("HC", DrumHitBank.GENRE, DrumHitBank.GENRE)
        ReggaeSkankSynth.TAB -> Triple("SK", current.resolvedSkankGenre.shortLabel, current.resolvedSkankGenre.name)
        SfxSynth.TAB -> Triple("SFX", current.resolvedSfxGenre.shortLabel, current.resolvedSfxGenre.name)
        ArcadeSynth.TAB -> Triple("ARC", current.resolvedArcadeGenre.shortLabel, current.resolvedArcadeGenre.name)
        GlitchSynth.TAB -> Triple("GLT", current.resolvedGlitchGenre.shortLabel, current.resolvedGlitchGenre.name)
        12 -> Triple("PRC", current.resolvedMembraneGenre.shortLabel, current.resolvedMembraneGenre.name)
        17 -> Triple("AFR", current.resolvedAfricanPercGenre.shortLabel, current.resolvedAfricanPercGenre.name)
        18 -> Triple("ASI", current.resolvedAsianPercGenre.shortLabel, current.resolvedAsianPercGenre.name)
        MalletBarSynth.TAB -> Triple("MLT", current.resolvedMalletGenre.shortLabel, current.resolvedMalletGenre.name)
        VintageDrumSynth.TAB -> Triple("OLD", current.resolvedVintageDrumGenre.shortLabel, current.resolvedVintageDrumGenre.name)
        else -> Triple("VA", current.resolvedDrumGenre.shortLabel, current.resolvedDrumGenre.name)
    }
    val seed = when (current.activeTab) {
        1 -> current.sub808SeedHex
        2 -> current.fmSeedHex
        3 -> current.modalSeedHex
        4 -> current.chipSeedHex
        5 -> current.additiveSeedHex
        7 -> current.percSeedHex
        DrumHitBank.BASS_DRUM.tab -> current.bassDrumSeedHex
        DrumHitBank.SNARE_DRUM.tab -> current.snareDrumSeedHex
        DrumHitBank.COWBELL.tab -> current.cowbellAgogoSeedHex
        DrumHitBank.HI_HAT.tab -> current.hiHatSeedHex
        DrumHitBank.HANDCLAP.tab -> current.handclapSeedHex
        ReggaeSkankSynth.TAB -> current.skankSeedHex
        SfxSynth.TAB -> current.sfxSeedHex
        ArcadeSynth.TAB -> current.arcadeSeedHex
        GlitchSynth.TAB -> current.glitchSeedHex
        12 -> current.membraneSeedHex
        17 -> current.africanPercSeedHex
        18 -> current.asianPercSeedHex
        MalletBarSynth.TAB -> current.malletSeedHex
        VintageDrumSynth.TAB -> current.vintageDrumSeedHex
        else -> current.drumSeedHex
    }
    val extraTags = rawTags.split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() }
    val tuning = current.kitTuning[current.activeTab] ?: KitTuning(current.rootNote, current.selectedScale)
    return VaultKitSaveRequest(
        name = customName,
        engineTag = tag,
        genreShort = genreShort,
        genreEnumName = genreEnumName,
        seedHex = seed,
        rootNote = tuning.rootNote,
        scale = tuning.scale,
        suggestedBpm = current.activeBpm,
        shareCode = buildActiveKitShareCode(current),
        pads = current.activePads,
        tags = extraTags
    )
}

fun RandomPadGeneratorViewModel.setVaultFilterImpl(
    query: String = _state.value.vaultSearchQuery,
    favoritesOnly: Boolean = _state.value.vaultFavoritesOnly
) {
    _state.update { it.copy(vaultSearchQuery = query, vaultFavoritesOnly = favoritesOnly) }
}

fun RandomPadGeneratorViewModel.toggleVaultFavoriteImpl(kitId: String) {
    launchVaultWrite {
        vaultCoordinator.toggleFavorite(kitId) { result ->
            _state.update {
                val updated = result.updatedKit
                val err = result.error
                it.copy(
                    savedKits = result.kits,
                    statusMessage = when {
                        err != null -> "ERR: ${err.message}"
                        updated == null -> "ERR: COULD NOT UPDATE VAULT FAVORITE"
                        updated.isFavorite -> "STARRED: ${updated.name.uppercase()}"
                        else -> "UNSTARRED: ${updated.name.uppercase()}"
                    }
                )
            }
        }
    }
}

fun RandomPadGeneratorViewModel.loadKitFromVaultImpl(kit: SavedUserKit) {
    if (_state.value.isExporting) return
    if (kit.engineTag.equals("MDL", ignoreCase = true)) {
        _state.update { it.copy(statusMessage = "ERR: MDL KITS ARE NOT SUPPORTED") }
        return
    }
    vaultLoadJob?.cancel()
    vaultLoadJob = viewModelScope.launch(Dispatchers.IO) {
        val loadedPads = vaultCoordinator.loadKitPads(kit)?.toPadSlotsUi()
        if (loadedPads == null || loadedPads.size != 16) {
            _state.update { it.copy(statusMessage = "ERR: CORRUPT VAULT KIT") }
            return@launch
        }
        val targetTab = when (kit.engineTag.uppercase(Locale.ROOT)) {
            "VA", "DRM_VA" -> 0
            "808" -> 1
            "FM" -> 2
            "HYB" -> 3
            "CHP" -> 4
            "ADD" -> 5
            "LAT", "PER" -> 7
            "BD" -> DrumHitBank.BASS_DRUM.tab
            "SN" -> DrumHitBank.SNARE_DRUM.tab
            "CB" -> DrumHitBank.COWBELL.tab
            "HH" -> DrumHitBank.HI_HAT.tab
            "HC" -> DrumHitBank.HANDCLAP.tab
            "SK" -> ReggaeSkankSynth.TAB
            "SFX" -> SfxSynth.TAB
            "ARC" -> ArcadeSynth.TAB
            "GLT" -> GlitchSynth.TAB
            "PRC", "DRM" -> 12
            "AFR" -> 17
            "ASI" -> 18
            "MLT" -> MalletBarSynth.TAB
            "OLD" -> VintageDrumSynth.TAB
            else -> {
                _state.update { it.copy(statusMessage = "ERR: UNSUPPORTED ENGINE ${kit.engineTag}") }
                return@launch
            }
        }
        val decodedGenreName = kit.genreEnumName.ifEmpty {
            KitShareCodec.decode(kit.shareCode)?.genreName.orEmpty()
        }
        if (targetTab == MalletBarSynth.TAB && MalletGenre.entries.none { it.name == decodedGenreName }) {
            _state.update { it.copy(statusMessage = "ERR: INVALID MLT STYLE") }
            return@launch
        }
        val matchesBank = acceptsBankPads(targetTab, loadedPads)
        val legacyBellKit = targetTab == DrumHitBank.COWBELL.tab && !matchesBank
        if (!matchesBank && !legacyBellKit) {
            _state.update { it.copy(statusMessage = "ERR: INVALID OR OBSOLETE ${kit.engineTag.uppercase(Locale.ROOT)} KIT") }
            return@launch
        }
        withContext(Dispatchers.Main.immediate) {
            val snap = _state.value
            tweakJob?.cancel()
            clearPadUndoForTab(targetTab)
            if (legacyBellKit || targetTab !in VALID_ENGINE_TABS) {
                placeSlotsIntoCollectorBank(loadedPads, "LOADED ${kit.engineTag.uppercase()}: ${kit.name.uppercase()} -> [PADS]")
                return@withContext
            }
            reshapeJobs.remove(targetTab)?.cancel()
            lastKitTab = targetTab
            cancelRollForTab(targetTab)
            when (targetTab) {
                1 -> {
                    sub808RollJob?.cancel()
                    val sel = runCatching { Sub808Genre.valueOf(decodedGenreName) }.getOrElse { snap.resolved808Genre }
                    val g = Sub808Synth.resolveGenre(sel)
                    val (canPrev, canNext) = sub808History.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 1, selected808Genre = sel, resolved808Genre = g, sub808SeedHex = kit.seedHex, sub808Pads = loadedPads, canPrev808Kit = canPrev, canNext808Kit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm, statusMessage = "LOADED 808: ${kit.name.uppercase()}") }
                }
                2 -> {
                    fmRollJob?.cancel()
                    val sel = runCatching { FmDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedFmGenre }
                    val g = FmDrumSynth.resolveGenre(sel)
                    val (canPrev, canNext) = fmHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 2, selectedFmGenre = sel, resolvedFmGenre = g, fmSeedHex = kit.seedHex, fmPads = loadedPads, canPrevFmKit = canPrev, canNextFmKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, kitTuning = it.kitTuning + (2 to KitTuning(kit.rootNote, kit.scale)), kitBpmOverride = kit.suggestedBpm, statusMessage = "LOADED FM: ${kit.name.uppercase()}") }
                }
                3 -> {
                    modalRollJob?.cancel()
                    val sel = runCatching { HybridDrumGenre.valueOf(decodedGenreName) }.getOrDefault(snap.resolvedHybridGenre)
                    val g = HybridDrumSynth.resolveGenre(sel)
                    val (canPrev, canNext) = modalHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 3, selectedHybridGenre = sel, resolvedHybridGenre = g, modalSeedHex = kit.seedHex, modalPads = loadedPads, canPrevModalKit = canPrev, canNextModalKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm, statusMessage = "LOADED HYB: ${kit.name.uppercase()}") }
                }
                4 -> {
                    chipRollJob?.cancel()
                    val sel = ChipDrumSynth.parseGenre(decodedGenreName, snap.resolvedChipGenre)
                    val g = ChipDrumSynth.resolveGenre(sel)
                    val (canPrev, canNext) = chipHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 4, selectedChipGenre = sel, resolvedChipGenre = g, chipSeedHex = kit.seedHex, chipPads = loadedPads, canPrevChipKit = canPrev, canNextChipKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm, statusMessage = "LOADED CHP: ${kit.name.uppercase()}") }
                }
                5 -> {
                    additiveRollJob?.cancel()
                    val sel = runCatching { AdditiveDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedAdditiveGenre }
                    val g = AdditiveDrumSynth.resolveGenre(sel)
                    val (canPrev, canNext) = additiveHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 5, selectedAdditiveGenre = sel, resolvedAdditiveGenre = g, additiveSeedHex = kit.seedHex, additivePads = loadedPads, canPrevAdditiveKit = canPrev, canNextAdditiveKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm, statusMessage = "LOADED ADD: ${kit.name.uppercase()}") }
                }
                7 -> {
                    percRollJob?.cancel()
                    val sel = runCatching { HandPercGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedPercGenre }
                    val g = HandPercSynth.resolveGenre(sel, Random.Default)
                    val (canPrev, canNext) = percHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 7, selectedPercGenre = sel, resolvedPercGenre = g, percSeedHex = kit.seedHex, percPads = loadedPads, canPrevPercKit = canPrev, canNextPercKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm, statusMessage = "LOADED LAT: ${kit.name.uppercase()}") }
                }
                DrumHitBank.BASS_DRUM.tab -> {
                    bassDrumRollJob?.cancel()
                    val (prev, next) = bassDrumHistory.push(kit.seedHex, Unit, loadedPads, kit.rootNote, kit.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (DrumHitBank.BASS_DRUM.tab to KitTuning(kit.rootNote, kit.scale)),
                            activeTab = DrumHitBank.BASS_DRUM.tab, bassDrumSeedHex = kit.seedHex, bassDrumPads = loadedPads,
                            canPrevBassDrumKit = prev, canNextBassDrumKit = next, rootNote = kit.rootNote,
                            selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm,
                            statusMessage = "LOADED BD: ${kit.name.uppercase()}"
                        )
                    }
                }
                DrumHitBank.SNARE_DRUM.tab -> {
                    snareDrumRollJob?.cancel()
                    val (prev, next) = snareDrumHistory.push(kit.seedHex, Unit, loadedPads, kit.rootNote, kit.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (DrumHitBank.SNARE_DRUM.tab to KitTuning(kit.rootNote, kit.scale)),
                            activeTab = DrumHitBank.SNARE_DRUM.tab, snareDrumSeedHex = kit.seedHex, snareDrumPads = loadedPads,
                            canPrevSnareDrumKit = prev, canNextSnareDrumKit = next, rootNote = kit.rootNote,
                            selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm,
                            statusMessage = "LOADED SN: ${kit.name.uppercase()}"
                        )
                    }
                }
                DrumHitBank.COWBELL.tab -> {
                    cowbellAgogoRollJob?.cancel()
                    val (prev, next) = cowbellAgogoHistory.push(kit.seedHex, Unit, loadedPads, kit.rootNote, kit.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (DrumHitBank.COWBELL.tab to KitTuning(kit.rootNote, kit.scale)),
                            activeTab = DrumHitBank.COWBELL.tab, cowbellAgogoSeedHex = kit.seedHex, cowbellAgogoPads = loadedPads,
                            canPrevCowbellAgogoKit = prev, canNextCowbellAgogoKit = next, rootNote = kit.rootNote,
                            selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm,
                            statusMessage = "LOADED CB: ${kit.name.uppercase()}"
                        )
                    }
                }
                DrumHitBank.HI_HAT.tab -> {
                    hiHatRollJob?.cancel()
                    val (prev, next) = hiHatHistory.push(kit.seedHex, Unit, loadedPads, kit.rootNote, kit.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (DrumHitBank.HI_HAT.tab to KitTuning(kit.rootNote, kit.scale)),
                            activeTab = DrumHitBank.HI_HAT.tab, hiHatSeedHex = kit.seedHex, hiHatPads = loadedPads,
                            canPrevHiHatKit = prev, canNextHiHatKit = next, rootNote = kit.rootNote,
                            selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm,
                            statusMessage = "LOADED HH: ${kit.name.uppercase()}"
                        )
                    }
                }
                DrumHitBank.HANDCLAP.tab -> {
                    handclapRollJob?.cancel()
                    val (prev, next) = handclapHistory.push(kit.seedHex, Unit, loadedPads, kit.rootNote, kit.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (DrumHitBank.HANDCLAP.tab to KitTuning(kit.rootNote, kit.scale)),
                            activeTab = DrumHitBank.HANDCLAP.tab, handclapSeedHex = kit.seedHex, handclapPads = loadedPads,
                            canPrevHandclapKit = prev, canNextHandclapKit = next, rootNote = kit.rootNote,
                            selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm,
                            statusMessage = "LOADED HC: ${kit.name.uppercase()}"
                        )
                    }
                }
                ReggaeSkankSynth.TAB -> {
                    skankRollJob?.cancel()
                    val sel = runCatching { ReggaeSkankGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedSkankGenre }
                    val g = ReggaeSkankSynth.resolveGenre(sel, Random.Default)
                    val (prev, next) = skankHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (ReggaeSkankSynth.TAB to KitTuning(kit.rootNote, kit.scale)),
                            activeTab = ReggaeSkankSynth.TAB, selectedSkankGenre = sel, resolvedSkankGenre = g,
                            skankSeedHex = kit.seedHex, skankPads = loadedPads,
                            canPrevSkankKit = prev, canNextSkankKit = next, rootNote = kit.rootNote,
                            selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm,
                            statusMessage = "LOADED SK: ${kit.name.uppercase()}"
                        )
                    }
                }
                SfxSynth.TAB -> {
                    sfxRollJob?.cancel()
                    val sel = runCatching { SfxGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedSfxGenre }
                    val g = SfxSynth.resolveGenre(sel, Random.Default)
                    val (prev, next) = sfxHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (SfxSynth.TAB to KitTuning(kit.rootNote, kit.scale)),
                            activeTab = SfxSynth.TAB, selectedSfxGenre = sel, resolvedSfxGenre = g,
                            sfxSeedHex = kit.seedHex, sfxPads = loadedPads,
                            canPrevSfxKit = prev, canNextSfxKit = next, rootNote = kit.rootNote,
                            selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm,
                            statusMessage = "LOADED SFX: ${kit.name.uppercase()}"
                        )
                    }
                }
                ArcadeSynth.TAB -> {
                    arcadeRollJob?.cancel()
                    val sel = runCatching { ArcadeGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedArcadeGenre }
                    val g = ArcadeSynth.resolveGenre(sel, Random.Default)
                    val (prev, next) = arcadeHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (ArcadeSynth.TAB to KitTuning(kit.rootNote, kit.scale)),
                            activeTab = ArcadeSynth.TAB, selectedArcadeGenre = sel, resolvedArcadeGenre = g,
                            arcadeSeedHex = kit.seedHex, arcadePads = loadedPads,
                            canPrevArcadeKit = prev, canNextArcadeKit = next, rootNote = kit.rootNote,
                            selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm,
                            statusMessage = "LOADED FX2: ${kit.name.uppercase()}"
                        )
                    }
                }
                GlitchSynth.TAB -> {
                    glitchRollJob?.cancel()
                    val sel = runCatching { GlitchGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedGlitchGenre }
                    val g = GlitchSynth.resolveGenre(sel, Random.Default)
                    val (prev, next) = glitchHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (GlitchSynth.TAB to KitTuning(kit.rootNote, kit.scale)),
                            activeTab = GlitchSynth.TAB, selectedGlitchGenre = sel, resolvedGlitchGenre = g,
                            glitchSeedHex = kit.seedHex, glitchPads = loadedPads,
                            canPrevGlitchKit = prev, canNextGlitchKit = next, rootNote = kit.rootNote,
                            selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm,
                            statusMessage = "LOADED FX3: ${kit.name.uppercase()}"
                        )
                    }
                }
                12 -> {
                    membraneRollJob?.cancel()
                    val sel = runCatching { MembraneDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedMembraneGenre }
                    val g = MembraneDrumSynth.resolveGenre(sel, Random.Default)
                    val (canPrev, canNext) = membraneHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 12, selectedMembraneGenre = sel, resolvedMembraneGenre = g, membraneSeedHex = kit.seedHex, membranePads = loadedPads, canPrevMembraneKit = canPrev, canNextMembraneKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm, statusMessage = "LOADED PRC: ${kit.name.uppercase()}") }
                }
                17 -> {
                    africanPercRollJob?.cancel()
                    val sel = runCatching { AfricanPercGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedAfricanPercGenre }
                    val g = AfricanPercSynth.resolveGenre(sel, Random.Default)
                    val (canPrev, canNext) = africanPercHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 17, selectedAfricanPercGenre = sel, resolvedAfricanPercGenre = g, africanPercSeedHex = kit.seedHex, africanPercPads = loadedPads, canPrevAfricanPercKit = canPrev, canNextAfricanPercKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm, statusMessage = "LOADED AFR: ${kit.name.uppercase()}") }
                }
                18 -> {
                    asianPercRollJob?.cancel()
                    val sel = runCatching { AsianPercGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedAsianPercGenre }
                    val g = AsianPercSynth.resolveGenre(sel, Random.Default)
                    val (canPrev, canNext) = asianPercHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 18, selectedAsianPercGenre = sel, resolvedAsianPercGenre = g, asianPercSeedHex = kit.seedHex, asianPercPads = loadedPads, canPrevAsianPercKit = canPrev, canNextAsianPercKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm, statusMessage = "LOADED ASI: ${kit.name.uppercase()}") }
                }
                MalletBarSynth.TAB -> {
                    malletRollJob?.cancel()
                    val sel = MalletGenre.valueOf(decodedGenreName)
                    val g = MalletBarSynth.resolveGenre(sel, Random((kit.seedHex.toIntOrNull(16) ?: 0x0404) xor 0x404B00))
                    val (canPrev, canNext) = malletHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = MalletBarSynth.TAB, selectedMalletGenre = sel, resolvedMalletGenre = g, malletSeedHex = kit.seedHex, malletPads = loadedPads, canPrevMalletKit = canPrev, canNextMalletKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm, statusMessage = "LOADED MLT: ${kit.name.uppercase()}") }
                }
                VintageDrumSynth.TAB -> {
                    vintageDrumRollJob?.cancel()
                    val sel = VintageDrumSynth.parseGenre(decodedGenreName, snap.resolvedVintageDrumGenre)
                    val g = VintageDrumSynth.resolveGenre(sel, Random.Default)
                    val (canPrev, canNext) = vintageDrumHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = VintageDrumSynth.TAB, selectedVintageDrumGenre = sel, resolvedVintageDrumGenre = g, vintageDrumSeedHex = kit.seedHex, vintageDrumPads = loadedPads, canPrevVintageDrumKit = canPrev, canNextVintageDrumKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm, statusMessage = "LOADED OLD: ${kit.name.uppercase()}") }
                }
                else -> {
                    drumRollJob?.cancel()
                    val sel = KitFlavor.fromSaved(decodedGenreName) ?: snap.resolvedDrumGenre
                    val g = DrumSynth.resolveFlavor(sel, Random(kit.seedHex.toIntOrNull(16) ?: 404))
                    val (canPrev, canNext) = drumHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 0, selectedDrumGenre = sel, resolvedDrumGenre = g, drumSeedHex = kit.seedHex, drumPads = loadedPads, canPrevDrumKit = canPrev, canNextDrumKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, kitBpmOverride = kit.suggestedBpm, statusMessage = "LOADED VA: ${kit.name.uppercase()}") }
                }
            }
            persistAsync()
        }
    }
}

fun RandomPadGeneratorViewModel.deleteKitFromVaultImpl(kitId: String) {
    launchVaultWrite {
        vaultCoordinator.deleteKit(kitId) { updatedList, result ->
            _state.update {
                it.copy(savedKits = updatedList, statusMessage = result.fold(
                    onSuccess = { "REMOVED KIT FROM VAULT" },
                    onFailure = { error -> "ERR: ${error.message ?: "VAULT DELETE FAILED"}" }
                ))
            }
        }
    }
}

fun RandomPadGeneratorViewModel.acceptsBankPads(tab: Int, slots: List<PadSlotUi>): Boolean = when (tab) {
    0 -> slots.size == 16 && slots.all { it.kitPad.drumPatch != null || it.kitPad.sub808Patch != null }
    2 -> slots.size == 16 && slots.all { it.kitPad.fmPatch != null }
    MalletBarSynth.TAB -> slots.size == 16 && slots.all { it.kitPad.malletPatch?.refined == true }
    SfxSynth.TAB -> slots.size == 16 && slots.all { it.kitPad.sfxPatch != null }
    ArcadeSynth.TAB -> slots.size == 16 && slots.all { it.kitPad.arcadePatch != null }
    GlitchSynth.TAB -> slots.size == 16 && slots.all { it.kitPad.glitchPatch != null }
    3 -> slots.size == 16 && slots.all { it.kitPad.hybridPatch != null && it.kitPad.modalPatch == null }
    VintageDrumSynth.TAB -> slots.all { it.kitPad.vintageDrumPatch?.isMachineVoice == true }
    else -> DrumHitBank.forTab(tab)?.let { bank -> slots.all { bank.acceptsAt(it.index, it.kitPad) } } ?: true
}

fun RandomPadGeneratorViewModel.importKitShareCodeImpl(rawCode: String): Boolean {
    if (_state.value.isExporting) {
        _state.update { it.copy(statusMessage = "EXPORT IN PROGRESS — TRY AGAIN LATER") }
        return false
    }
    if (rawCode.substringAfter('|', "").substringBefore('|').trim().equals("MDL", ignoreCase = true)) {
        _state.update { it.copy(statusMessage = "ERR: MDL SHARE CODES ARE NOT SUPPORTED") }
        return false
    }
    val decoded = KitShareCodec.decode(rawCode)
    if (decoded == null) {
        val fields = rawCode.split('|', limit = 4)
        val style = fields.getOrNull(2)?.trim().orEmpty()
        val error = when {
            !fields.getOrNull(1)?.trim().equals("MLT", ignoreCase = true) -> "INVALID SHARE CODE"
            style.isEmpty() -> "MISSING MLT STYLE"
            MalletGenre.entries.none { it.name == style } -> "UNKNOWN MLT STYLE"
            else -> "INVALID OR OBSOLETE MLT SNAPSHOT"
        }
        _state.update { it.copy(statusMessage = "ERR: $error") }
        return false
    }
    val seedInt = decoded.seedHex.toIntOrNull(16) ?: 0x0404
    val seededRandom = Random(seedInt)
    val current = _state.value
    val shaping = decoded.shaping ?: KitShapingConfig(current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode)
    val targetTab = when (decoded.engineTag) {
        "VA" -> 0
        "808" -> 1
        "FM" -> 2
        "HYB" -> 3
        "CHP" -> 4
        "ADD" -> 5
        "LAT", "PER" -> 7
        "BD" -> DrumHitBank.BASS_DRUM.tab
        "SN" -> DrumHitBank.SNARE_DRUM.tab
        "CB" -> DrumHitBank.COWBELL.tab
        "HH" -> DrumHitBank.HI_HAT.tab
        "HC" -> DrumHitBank.HANDCLAP.tab
        "SK" -> ReggaeSkankSynth.TAB
        "SFX" -> SfxSynth.TAB
        "ARC" -> ArcadeSynth.TAB
        "GLT" -> GlitchSynth.TAB
        "PRC", "DRM" -> 12
        "AFR" -> 17
        "ASI" -> 18
        "MLT" -> MalletBarSynth.TAB
        "OLD" -> VintageDrumSynth.TAB
        else -> {
            _state.update { it.copy(statusMessage = "ERR: UNSUPPORTED ENGINE ${decoded.engineTag}") }
            return false
        }
    }

    val snapshot = decoded.padSnapshot
    val matchesBank = snapshot == null || acceptsBankPads(targetTab, snapshot.map { it.slot.toPadSlotUi() })
    val legacyBellKit = targetTab == DrumHitBank.COWBELL.tab && !matchesBank
    if (!matchesBank && !legacyBellKit) {
        _state.update { it.copy(statusMessage = "ERR: SHARE PADS DO NOT MATCH BANK") }
        return false
    }
    cancelRollForTab(targetTab)
    tweakJob?.cancel()
    shareImportJob?.cancel()
    shareImportJob = launchRender launch@{
        val checkCancelled: () -> Unit = { ensureActive() }
        fun shapeLegacyPads(pads: List<KitPad>): List<KitPad> = KitShaper.shapeKit(
            pads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor,
            profile = SynthesisRenderProfile.ORIGINAL, checkCancelled = checkCancelled
        )
        val exactPads = if (snapshot != null) {
            runCatchingCancellable {
                runInterruptible {
                    AudioRenderWorkers.mapIndexed(snapshot) { _, (storedSlot, pcmChecksum, legacyRenderMode) ->
                        val slot = storedSlot.toPadSlotUi()
                        val source = slot.kitPad
                        var pad = KitShaper.recreatePad(source, checkCancelled)
                        // Early K3 snapshots omitted the interactive flag. Only accept an exact match.
                        if (targetTab != MalletBarSynth.TAB && legacyRenderMode && pad.pcm.contentHashCode() != pcmChecksum) {
                            checkCancelled()
                            val alternate = checkNotNull(source.renderRecipe).copy(interactive = true)
                            pad = KitShaper.recreatePad(source.copy(renderRecipe = alternate), checkCancelled)
                        }
                        check(pad.pcm.isNotEmpty() && pad.pcm.contentHashCode() == pcmChecksum)
                        slot.copy(kitPad = pad)
                    }
                }
            }.getOrElse { err ->
                if (err is com.dedanche.sp404companion.core.audio.OfflineAllocationLimitException) throw err
                _state.update { it.copy(statusMessage = "ERR: SHARE AUDIO MISMATCH. IMPORT VAULT PACK.") }
                return@launch
            }
        } else null
        if (legacyBellKit && exactPads != null) {
            withContext(Dispatchers.Main.immediate) {
                placeSlotsIntoCollectorBank(exactPads, "IMPORTED CB: #${decoded.seedHex} -> [PADS]")
            }
            return@launch
        }
        when (targetTab) {
            1 -> {
                val g = runCatching { Sub808Genre.valueOf(decoded.genreName) }.getOrElse { Sub808Genre.ANY }
                val resG = Sub808Synth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = Sub808KitGenerator.generateRandom808Kit(resG, decoded.rootNote, decoded.scale, seededRandom, activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    val shaped = shapeLegacyPads(rawPads)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = sub808History.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 1, selected808Genre = g, resolved808Genre = resG, sub808SeedHex = decoded.seedHex, sub808Pads = slots, canPrev808Kit = canPrev, canNext808Kit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm, statusMessage = "IMPORTED 808: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            2 -> {
                val g = runCatching { FmDrumGenre.valueOf(decoded.genreName) }.getOrElse { FmDrumGenre.ANY }
                val resG = if (exactPads == null && g == FmDrumGenre.ANY) {
                    CuratedGenreSets.legacyFm[Random(seedInt xor 0x404B00).nextInt(CuratedGenreSets.legacyFm.size)]
                } else {
                    FmDrumSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                }
                val slots = exactPads ?: run {
                    val rawPads = FmDrumSynth.generateLegacyFmKit(resG, decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = shapeLegacyPads(rawPads)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = fmHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 2, selectedFmGenre = g, resolvedFmGenre = resG, fmSeedHex = decoded.seedHex, fmPads = slots, canPrevFmKit = canPrev, canNextFmKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, kitTuning = it.kitTuning + (2 to KitTuning(decoded.rootNote, decoded.scale)), dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm, statusMessage = "IMPORTED FM: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            3 -> {
                val g = runCatching { HybridDrumGenre.valueOf(decoded.genreName) }.getOrElse { HybridDrumGenre.ANY }
                val resG = HybridDrumSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = HybridDrumSynth.generateAtTempo(resG, decoded.rootNote, decoded.scale,
                        seededRandom, activePadIndices = emptySet(), tempo = decoded.bpm,
                        varyStrikes = false, checkCancelled = checkCancelled)
                    val shaped = shapeLegacyPads(rawPads)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = modalHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 3, selectedHybridGenre = g, resolvedHybridGenre = resG, modalSeedHex = decoded.seedHex, modalPads = slots, canPrevModalKit = canPrev, canNextModalKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm, statusMessage = "IMPORTED HYB: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            4 -> {
                val g = ChipDrumSynth.parseGenre(decoded.genreName, ChipDrumGenre.ANY)
                val resG = ChipDrumSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = ChipDrumSynth.generateRandomChipKit(resG, decoded.rootNote, decoded.scale, seededRandom, activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    val shaped = shapeLegacyPads(rawPads)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = chipHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 4, selectedChipGenre = g, resolvedChipGenre = resG, chipSeedHex = decoded.seedHex, chipPads = slots, canPrevChipKit = canPrev, canNextChipKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm, statusMessage = "IMPORTED CHP: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            5 -> {
                val g = runCatching { AdditiveDrumGenre.valueOf(decoded.genreName) }.getOrElse { AdditiveDrumGenre.ANY }
                val genreRandom = Random(seedInt xor 0x404B00)
                val resG = if (exactPads == null && g == AdditiveDrumGenre.ANY) {
                    CuratedGenreSets.legacyAdditive.random(genreRandom)
                } else AdditiveDrumSynth.resolveGenre(g, genreRandom)
                val slots = exactPads ?: run {
                    val rawPads = SynthesisRenderProfile.at(SynthesisRenderProfile.ORIGINAL) {
                        AdditiveDrumSynth.generateRandomAdditiveKit(resG, decoded.rootNote, decoded.scale, seededRandom,
                            activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    }
                    val shaped = shapeLegacyPads(rawPads)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = additiveHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 5, selectedAdditiveGenre = g, resolvedAdditiveGenre = resG, additiveSeedHex = decoded.seedHex, additivePads = slots, canPrevAdditiveKit = canPrev, canNextAdditiveKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm, statusMessage = "IMPORTED ADD: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            7 -> {
                val g = runCatching { HandPercGenre.valueOf(decoded.genreName) }.getOrElse { HandPercGenre.ANY }
                val resG = HandPercSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = SynthesisRenderProfile.at(SynthesisRenderProfile.ORIGINAL) {
                        HandPercSynth.generateRandomPercKit(resG, decoded.rootNote, decoded.scale, seededRandom,
                            activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    }
                    val shaped = shapeLegacyPads(rawPads)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = percHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 7, selectedPercGenre = g, resolvedPercGenre = resG, percSeedHex = decoded.seedHex, percPads = slots, canPrevPercKit = canPrev, canNextPercKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm, statusMessage = "IMPORTED LAT: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            DrumHitBank.BASS_DRUM.tab -> {
                val slots = exactPads ?: run {
                    val raw = DrumHitBank.BASS_DRUM.generate(decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = shapeLegacyPads(raw)
                    shaped.mapIndexed { index, pad -> PadSlotUi(index, pad, isLocked = decoded.lockMask and (1 shl index) != 0) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab)
                    tweakJob?.cancel()
                    clearPadUndoForTab(targetTab)
                    lastKitTab = targetTab
                    val (prev, next) = bassDrumHistory.push(decoded.seedHex, Unit, slots, decoded.rootNote, decoded.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (DrumHitBank.BASS_DRUM.tab to KitTuning(decoded.rootNote, decoded.scale)),
                            activeTab = DrumHitBank.BASS_DRUM.tab, bassDrumSeedHex = decoded.seedHex, bassDrumPads = slots,
                            canPrevBassDrumKit = prev, canNextBassDrumKit = next, rootNote = decoded.rootNote,
                            selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit,
                            masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED BD: #${decoded.seedHex}"
                        )
                    }
                }
            }
            DrumHitBank.SNARE_DRUM.tab -> {
                val slots = exactPads ?: run {
                    val raw = DrumHitBank.SNARE_DRUM.generate(decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = shapeLegacyPads(raw)
                    shaped.mapIndexed { index, pad -> PadSlotUi(index, pad, isLocked = decoded.lockMask and (1 shl index) != 0) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab)
                    tweakJob?.cancel()
                    clearPadUndoForTab(targetTab)
                    lastKitTab = targetTab
                    val (prev, next) = snareDrumHistory.push(decoded.seedHex, Unit, slots, decoded.rootNote, decoded.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (DrumHitBank.SNARE_DRUM.tab to KitTuning(decoded.rootNote, decoded.scale)),
                            activeTab = DrumHitBank.SNARE_DRUM.tab, snareDrumSeedHex = decoded.seedHex, snareDrumPads = slots,
                            canPrevSnareDrumKit = prev, canNextSnareDrumKit = next, rootNote = decoded.rootNote,
                            selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit,
                            masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED SN: #${decoded.seedHex}"
                        )
                    }
                }
            }
            DrumHitBank.COWBELL.tab -> {
                val slots = exactPads ?: run {
                    val raw = DrumHitBank.COWBELL.generate(decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = shapeLegacyPads(raw)
                    shaped.mapIndexed { index, pad -> PadSlotUi(index, pad, isLocked = decoded.lockMask and (1 shl index) != 0) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab)
                    tweakJob?.cancel()
                    clearPadUndoForTab(targetTab)
                    lastKitTab = targetTab
                    val (prev, next) = cowbellAgogoHistory.push(decoded.seedHex, Unit, slots, decoded.rootNote, decoded.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (DrumHitBank.COWBELL.tab to KitTuning(decoded.rootNote, decoded.scale)),
                            activeTab = DrumHitBank.COWBELL.tab, cowbellAgogoSeedHex = decoded.seedHex, cowbellAgogoPads = slots,
                            canPrevCowbellAgogoKit = prev, canNextCowbellAgogoKit = next, rootNote = decoded.rootNote,
                            selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit,
                            masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED CB: #${decoded.seedHex}"
                        )
                    }
                }
            }
            DrumHitBank.HI_HAT.tab -> {
                val slots = exactPads ?: run {
                    val raw = DrumHitBank.HI_HAT.generate(decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = shapeLegacyPads(raw)
                    shaped.mapIndexed { index, pad -> PadSlotUi(index, pad, isLocked = decoded.lockMask and (1 shl index) != 0) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab)
                    tweakJob?.cancel()
                    clearPadUndoForTab(targetTab)
                    lastKitTab = targetTab
                    val (prev, next) = hiHatHistory.push(decoded.seedHex, Unit, slots, decoded.rootNote, decoded.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (DrumHitBank.HI_HAT.tab to KitTuning(decoded.rootNote, decoded.scale)),
                            activeTab = DrumHitBank.HI_HAT.tab, hiHatSeedHex = decoded.seedHex, hiHatPads = slots,
                            canPrevHiHatKit = prev, canNextHiHatKit = next, rootNote = decoded.rootNote,
                            selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit,
                            masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED HH: #${decoded.seedHex}"
                        )
                    }
                }
            }
            DrumHitBank.HANDCLAP.tab -> {
                val slots = exactPads ?: run {
                    val raw = DrumHitBank.HANDCLAP.generate(decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = shapeLegacyPads(raw)
                    shaped.mapIndexed { index, pad -> PadSlotUi(index, pad, isLocked = decoded.lockMask and (1 shl index) != 0) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab)
                    tweakJob?.cancel()
                    clearPadUndoForTab(targetTab)
                    lastKitTab = targetTab
                    val (prev, next) = handclapHistory.push(decoded.seedHex, Unit, slots, decoded.rootNote, decoded.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (DrumHitBank.HANDCLAP.tab to KitTuning(decoded.rootNote, decoded.scale)),
                            activeTab = DrumHitBank.HANDCLAP.tab, handclapSeedHex = decoded.seedHex, handclapPads = slots,
                            canPrevHandclapKit = prev, canNextHandclapKit = next, rootNote = decoded.rootNote,
                            selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit,
                            masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED HC: #${decoded.seedHex}"
                        )
                    }
                }
            }
            ReggaeSkankSynth.TAB -> {
                val g = runCatching { ReggaeSkankGenre.valueOf(decoded.genreName) }.getOrElse { ReggaeSkankGenre.ANY }
                val resG = ReggaeSkankSynth.resolveGenre(g, Random(seedInt xor 0x5CA400))
                val slots = exactPads ?: run {
                    val raw = ReggaeSkankSynth.generateKit(resG, decoded.rootNote, decoded.scale, seededRandom, emptySet(), checkCancelled)
                    val shaped = shapeLegacyPads(raw)
                    shaped.mapIndexed { index, pad -> PadSlotUi(index, pad, isLocked = decoded.lockMask and (1 shl index) != 0) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab)
                    tweakJob?.cancel()
                    clearPadUndoForTab(targetTab)
                    lastKitTab = targetTab
                    val (prev, next) = skankHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (ReggaeSkankSynth.TAB to KitTuning(decoded.rootNote, decoded.scale)),
                            activeTab = ReggaeSkankSynth.TAB, selectedSkankGenre = g, resolvedSkankGenre = resG,
                            skankSeedHex = decoded.seedHex, skankPads = slots,
                            canPrevSkankKit = prev, canNextSkankKit = next, rootNote = decoded.rootNote,
                            selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit,
                            masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED SK: ${resG.shortLabel.uppercase()} #${decoded.seedHex}"
                        )
                    }
                }
            }
            SfxSynth.TAB -> {
                val g = runCatching { SfxGenre.valueOf(decoded.genreName) }.getOrElse { SfxGenre.ANY }
                val resG = SfxSynth.resolveGenre(g, Random(seedInt xor 0x5F7000))
                val slots = exactPads ?: run {
                    val raw = SfxSynth.generateKit(resG, decoded.rootNote, decoded.scale, seededRandom, emptySet(), checkCancelled)
                    val shaped = shapeLegacyPads(raw)
                    shaped.mapIndexed { index, pad -> PadSlotUi(index, pad, isLocked = decoded.lockMask and (1 shl index) != 0) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab)
                    tweakJob?.cancel()
                    clearPadUndoForTab(targetTab)
                    lastKitTab = targetTab
                    val (prev, next) = sfxHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (SfxSynth.TAB to KitTuning(decoded.rootNote, decoded.scale)),
                            activeTab = SfxSynth.TAB, selectedSfxGenre = g, resolvedSfxGenre = resG,
                            sfxSeedHex = decoded.seedHex, sfxPads = slots,
                            canPrevSfxKit = prev, canNextSfxKit = next, rootNote = decoded.rootNote,
                            selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit,
                            masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED SFX: ${resG.shortLabel.uppercase()} #${decoded.seedHex}"
                        )
                    }
                }
            }
            ArcadeSynth.TAB -> {
                val g = runCatching { ArcadeGenre.valueOf(decoded.genreName) }.getOrElse { ArcadeGenre.ANY }
                val resG = ArcadeSynth.resolveGenre(g, Random(seedInt xor 0xA8C200))
                val slots = exactPads ?: run {
                    val raw = ArcadeSynth.generateKit(resG, decoded.rootNote, decoded.scale, seededRandom, emptySet(), checkCancelled)
                    val shaped = shapeLegacyPads(raw)
                    shaped.mapIndexed { index, pad -> PadSlotUi(index, pad, isLocked = decoded.lockMask and (1 shl index) != 0) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab)
                    tweakJob?.cancel()
                    clearPadUndoForTab(targetTab)
                    lastKitTab = targetTab
                    val (prev, next) = arcadeHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (ArcadeSynth.TAB to KitTuning(decoded.rootNote, decoded.scale)),
                            activeTab = ArcadeSynth.TAB, selectedArcadeGenre = g, resolvedArcadeGenre = resG,
                            arcadeSeedHex = decoded.seedHex, arcadePads = slots,
                            canPrevArcadeKit = prev, canNextArcadeKit = next, rootNote = decoded.rootNote,
                            selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit,
                            masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED FX2: ${resG.shortLabel.uppercase()} #${decoded.seedHex}"
                        )
                    }
                }
            }
            GlitchSynth.TAB -> {
                val g = runCatching { GlitchGenre.valueOf(decoded.genreName) }.getOrElse { GlitchGenre.ANY }
                val resG = GlitchSynth.resolveGenre(g, Random(seedInt xor 0xD47A00))
                val slots = exactPads ?: run {
                    val raw = GlitchSynth.generateKit(resG, decoded.rootNote, decoded.scale, seededRandom, emptySet(), checkCancelled)
                    val shaped = shapeLegacyPads(raw)
                    shaped.mapIndexed { index, pad -> PadSlotUi(index, pad, isLocked = decoded.lockMask and (1 shl index) != 0) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab)
                    tweakJob?.cancel()
                    clearPadUndoForTab(targetTab)
                    lastKitTab = targetTab
                    val (prev, next) = glitchHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (GlitchSynth.TAB to KitTuning(decoded.rootNote, decoded.scale)),
                            activeTab = GlitchSynth.TAB, selectedGlitchGenre = g, resolvedGlitchGenre = resG,
                            glitchSeedHex = decoded.seedHex, glitchPads = slots,
                            canPrevGlitchKit = prev, canNextGlitchKit = next, rootNote = decoded.rootNote,
                            selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit,
                            masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED FX3: ${resG.shortLabel.uppercase()} #${decoded.seedHex}"
                        )
                    }
                }
            }
            12 -> {
                val g = runCatching { MembraneDrumGenre.valueOf(decoded.genreName) }.getOrElse { MembraneDrumGenre.ANY }
                val genreRandom = Random(seedInt xor 0x404B00)
                val resG = if (exactPads == null && g == MembraneDrumGenre.ANY) {
                    CuratedGenreSets.legacyMembrane.random(genreRandom)
                } else MembraneDrumSynth.resolveGenre(g, genreRandom)
                val slots = exactPads ?: run {
                    val rawPads = SynthesisRenderProfile.at(SynthesisRenderProfile.ORIGINAL) {
                        MembraneDrumSynth.generateRandomMembraneKit(resG, decoded.rootNote, decoded.scale, seededRandom,
                            activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    }
                    val shaped = shapeLegacyPads(rawPads)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = membraneHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 12, selectedMembraneGenre = g, resolvedMembraneGenre = resG, membraneSeedHex = decoded.seedHex, membranePads = slots, canPrevMembraneKit = canPrev, canNextMembraneKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm, statusMessage = "IMPORTED PRC: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            17 -> {
                val g = runCatching { AfricanPercGenre.valueOf(decoded.genreName) }.getOrElse { AfricanPercGenre.ANY }
                val resG = AfricanPercSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = SynthesisRenderProfile.at(SynthesisRenderProfile.ORIGINAL) {
                        AfricanPercSynth.generateRandomAfricanPercKit(resG, decoded.rootNote, decoded.scale, seededRandom,
                            activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    }
                    val shaped = shapeLegacyPads(rawPads)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = africanPercHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 17, selectedAfricanPercGenre = g, resolvedAfricanPercGenre = resG, africanPercSeedHex = decoded.seedHex, africanPercPads = slots, canPrevAfricanPercKit = canPrev, canNextAfricanPercKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm, statusMessage = "IMPORTED AFR: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            18 -> {
                val g = runCatching { AsianPercGenre.valueOf(decoded.genreName) }.getOrElse { AsianPercGenre.ANY }
                val genreRandom = Random(seedInt xor 0x404B00)
                val resG = if (exactPads == null && g == AsianPercGenre.ANY) {
                    CuratedGenreSets.legacyAsian.random(genreRandom)
                } else AsianPercSynth.resolveGenre(g, genreRandom)
                val slots = exactPads ?: run {
                    val rawPads = SynthesisRenderProfile.at(SynthesisRenderProfile.ORIGINAL) {
                        AsianPercSynth.generateRandomAsianPercKit(resG, decoded.rootNote, decoded.scale, seededRandom,
                            activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    }
                    val shaped = shapeLegacyPads(rawPads)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = asianPercHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 18, selectedAsianPercGenre = g, resolvedAsianPercGenre = resG, asianPercSeedHex = decoded.seedHex, asianPercPads = slots, canPrevAsianPercKit = canPrev, canNextAsianPercKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm, statusMessage = "IMPORTED ASI: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            MalletBarSynth.TAB -> {
                val g = MalletGenre.valueOf(decoded.genreName)
                val resG = MalletBarSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = checkNotNull(exactPads)
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = malletHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = MalletBarSynth.TAB, selectedMalletGenre = g, resolvedMalletGenre = resG, malletSeedHex = decoded.seedHex, malletPads = slots, canPrevMalletKit = canPrev, canNextMalletKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm, statusMessage = "IMPORTED MLT: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            VintageDrumSynth.TAB -> {
                val g = VintageDrumSynth.parseGenre(decoded.genreName, VintageDrumGenre.ANY)
                val resG = VintageDrumSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val (_, raw) = VintageDrumSynth.generateRandomKit(resG, seededRandom, activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    val shaped = shapeLegacyPads(raw)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = vintageDrumHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = VintageDrumSynth.TAB, selectedVintageDrumGenre = g, resolvedVintageDrumGenre = resG, vintageDrumSeedHex = decoded.seedHex, vintageDrumPads = slots, canPrevVintageDrumKit = canPrev, canNextVintageDrumKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm, statusMessage = "IMPORTED OLD: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            else -> {
                val g = KitFlavor.fromSaved(decoded.genreName) ?: KitFlavor.RANDOM
                val resG = KitGenerator.resolveFlavor(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = SynthesisRenderProfile.at(SynthesisRenderProfile.ORIGINAL) {
                        KitGenerator.generateRandomKit(resG, decoded.rootNote, decoded.scale, seededRandom,
                            activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    }
                    val shaped = shapeLegacyPads(rawPads)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = drumHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    val action = if (exactPads == null) "GENERATED VA FROM RECIPE" else "IMPORTED VA"
                    _state.update { it.copy(activeTab = 0, selectedDrumGenre = g, resolvedDrumGenre = resG, drumSeedHex = decoded.seedHex, drumPads = slots, canPrevDrumKit = canPrev, canNextDrumKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, kitBpmOverride = decoded.bpm, statusMessage = "$action: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
        }
        persistAsync()
    }
    return true
}

// === MULTI-BANK BATCH QUEUE ===

