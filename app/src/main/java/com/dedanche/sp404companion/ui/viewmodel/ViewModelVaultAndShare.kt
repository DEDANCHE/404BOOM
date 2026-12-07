package com.dedanche.sp404companion.ui.viewmodel

import android.app.Application
import android.net.Uri
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.core.storage.SavedUserKit
import com.dedanche.sp404companion.core.storage.VaultKitSaveRequest
import com.dedanche.sp404companion.core.storage.saveKit
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel.Companion.VALID_ENGINE_TABS
import androidx.lifecycle.viewModelScope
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
internal fun RandomPadGeneratorViewModel.morphWithVaultKitImpl(kit: SavedUserKit) {
    val current = _state.value
    val tab = current.activeTab
    if (tab !in VALID_ENGINE_TABS || current.activePads.size != 16) return
    viewModelScope.launch(Dispatchers.IO) {
        val donorPads = vaultStorage.loadKitPads(kit)?.toPadSlotsUi()
        if (donorPads?.size != 16) {
            _state.update { it.copy(statusMessage = "ERR: CANNOT READ MORPH DONOR") }
            return@launch
        }
        withContext(Dispatchers.Main.immediate) {
            val live = _state.value
            val liveBasePads = live.activePads
            if (live.activeTab != tab || liveBasePads !== current.activePads) return@withContext
            // Blend: Pads 0..3 (Lows) from active kit + Pads 4..11 (Tops/Perc) & 12..15 (Melodic) from donor kit
            val morphed = (0 until 16).map { idx ->
                val srcSlot = if (idx < 4) liveBasePads[idx] else donorPads[idx]
                srcSlot.copy(index = idx, kitPad = srcSlot.kitPad.copy(padIndex = idx))
            }
            replaceAllTabPads(tab, morphed, "MORPHED WITH ${kit.name.uppercase()}")
        }
    }
}

internal fun RandomPadGeneratorViewModel.morphWithPrevHistoryImpl() {
    val current = _state.value
    val tab = current.activeTab
    val basePads = current.activePads
    if (tab !in VALID_ENGINE_TABS || basePads.size != 16) return
    val prevPads = when (tab) {
        1 -> sub808History.prevPads()
        2 -> fmHistory.prevPads()
        3 -> modalHistory.prevPads()
        4 -> chipHistory.prevPads()
        5 -> additiveHistory.prevPads()
        7 -> percHistory.prevPads()
        21 -> sfx2History.prevPads()
        CuicaBank.TAB -> cuicaHistory.prevPads()
        ClavesGuiroBank.TAB -> clavesGuiroHistory.prevPads()
        DrumHitBank.BASS_DRUM.tab -> bassDrumHistory.prevPads()
        DrumHitBank.SNARE_DRUM.tab -> snareDrumHistory.prevPads()
        DrumHitBank.COWBELL.tab -> cowbellAgogoHistory.prevPads()
        DrumHitBank.HI_HAT.tab -> hiHatHistory.prevPads()
        DrumHitBank.HANDCLAP.tab -> handclapHistory.prevPads()
        12 -> membraneHistory.prevPads()
        17 -> africanPercHistory.prevPads()
        18 -> asianPercHistory.prevPads()
        MalletBarSynth.TAB -> malletHistory.prevPads()
        VintageDrumSynth.TAB -> vintageDrumHistory.prevPads()
        else -> drumHistory.prevPads()
    } ?: return
    val morphed = (0 until 16).map { idx ->
        val srcSlot = if (idx < 4) basePads[idx] else prevPads[idx]
        srcSlot.copy(index = idx, kitPad = srcSlot.kitPad.copy(padIndex = idx))
    }
    replaceAllTabPads(tab, morphed, "MORPHED ACTIVE LOWS + PREV TOPS")
}

internal fun RandomPadGeneratorViewModel.replaceAllTabPads(tab: Int, pads: List<PadSlotUi>, msg: String) {
    if (!acceptsBankPads(tab, pads)) {
        _state.update { it.copy(statusMessage = "ERR: MORPH DONOR HAS INCOMPATIBLE PADS") }
        return
    }
    cancelRollForTab(tab)
    tweakJob?.cancel()
    clearPadUndoForTab(tab)
    if (tab != 20) when (tab) {
        1 -> sub808History.updateCurrentPads(pads)
        2 -> fmHistory.updateCurrentPads(pads)
        3 -> modalHistory.updateCurrentPads(pads)
        4 -> chipHistory.updateCurrentPads(pads)
        5 -> additiveHistory.updateCurrentPads(pads)
        7 -> percHistory.updateCurrentPads(pads)
        21 -> sfx2History.updateCurrentPads(pads)
        CuicaBank.TAB -> cuicaHistory.updateCurrentPads(pads)
        ClavesGuiroBank.TAB -> clavesGuiroHistory.updateCurrentPads(pads)
        DrumHitBank.BASS_DRUM.tab -> bassDrumHistory.updateCurrentPads(pads)
        DrumHitBank.SNARE_DRUM.tab -> snareDrumHistory.updateCurrentPads(pads)
        DrumHitBank.COWBELL.tab -> cowbellAgogoHistory.updateCurrentPads(pads)
        DrumHitBank.HI_HAT.tab -> hiHatHistory.updateCurrentPads(pads)
        DrumHitBank.HANDCLAP.tab -> handclapHistory.updateCurrentPads(pads)
        12 -> membraneHistory.updateCurrentPads(pads)
        17 -> africanPercHistory.updateCurrentPads(pads)
        18 -> asianPercHistory.updateCurrentPads(pads)
        MalletBarSynth.TAB -> malletHistory.updateCurrentPads(pads)
        VintageDrumSynth.TAB -> vintageDrumHistory.updateCurrentPads(pads)
        else -> drumHistory.updateCurrentPads(pads)
    }
    _state.update { cur ->
        when (tab) {
            1 -> cur.copy(sub808Pads = pads, statusMessage = msg)
            2 -> cur.copy(fmPads = pads, statusMessage = msg)
            3 -> cur.copy(modalPads = pads, statusMessage = msg)
            4 -> cur.copy(chipPads = pads, statusMessage = msg)
            5 -> cur.copy(additivePads = pads, statusMessage = msg)
            7 -> cur.copy(percPads = pads, statusMessage = msg)
            21 -> cur.copy(sfx2Pads = pads, statusMessage = msg)
            CuicaBank.TAB -> cur.copy(cuicaPads = pads, statusMessage = msg)
            ClavesGuiroBank.TAB -> cur.copy(clavesGuiroPads = pads, statusMessage = msg)
            DrumHitBank.BASS_DRUM.tab -> cur.copy(bassDrumPads = pads, statusMessage = msg)
            DrumHitBank.SNARE_DRUM.tab -> cur.copy(snareDrumPads = pads, statusMessage = msg)
            DrumHitBank.COWBELL.tab -> cur.copy(cowbellAgogoPads = pads, statusMessage = msg)
            DrumHitBank.HI_HAT.tab -> cur.copy(hiHatPads = pads, statusMessage = msg)
            DrumHitBank.HANDCLAP.tab -> cur.copy(handclapPads = pads, statusMessage = msg)
            12 -> cur.copy(membranePads = pads, statusMessage = msg)
            17 -> cur.copy(africanPercPads = pads, statusMessage = msg)
            18 -> cur.copy(asianPercPads = pads, statusMessage = msg)
            MalletBarSynth.TAB -> cur.copy(malletPads = pads, statusMessage = msg)
            VintageDrumSynth.TAB -> cur.copy(vintageDrumPads = pads, statusMessage = msg)
            20 -> {
                val banks = cur.collectorBanks.toMutableList()
                val idx = cur.activeCollectorBankIndex.coerceIn(0, (banks.size - 1).coerceAtLeast(0))
                if (idx < banks.size) banks[idx] = pads
                cur.withCollectorAudio(banks, msg)
            }
            else -> cur.copy(drumPads = pads, statusMessage = msg)
        }
    }
    persistAsync()
}

internal fun RandomPadGeneratorViewModel.writeVaultBackupToUriImpl(uri: Uri?) {
    if (uri == null) return
    viewModelScope.launch(Dispatchers.IO) {
        val res = runCatchingCancellable {
            publishLocalZip(uri) { stream -> vaultStorage.exportVaultToZip(stream) }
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

internal fun RandomPadGeneratorViewModel.restoreVaultFromUriImpl(uri: Uri?) {
    if (uri == null) return
    viewModelScope.launch(Dispatchers.IO) {
        vaultMutationMutex.withLock {
            val res = runCatchingCancellable {
                val inp = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Cannot open restore URI")
                inp.use { vaultStorage.importVaultFromZip(it) }
            }
            val updatedList = vaultStorage.listKits()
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

internal fun RandomPadGeneratorViewModel.buildActiveKitShareCodeImpl(current: GeneratorUiState): String {
    if (current.activeTab !in VALID_ENGINE_TABS) return ""
    val (tag, genreName, seed) = when (current.activeTab) {
        1 -> Triple("808", current.resolved808Genre.name, current.sub808SeedHex)
        2 -> Triple("FM", current.resolvedFmGenre.name, current.fmSeedHex)
        3 -> Triple("MDL", current.resolvedModalGenre.name, current.modalSeedHex)
        4 -> Triple("CHP", current.resolvedChipGenre.name, current.chipSeedHex)
        5 -> Triple("ADD", current.resolvedAdditiveGenre.name, current.additiveSeedHex)
        7 -> Triple("LAT", current.resolvedPercGenre.name, current.percSeedHex)
        21 -> Triple("SFX2", current.resolvedSfx2Genre.name, current.sfx2SeedHex)
        CuicaBank.TAB -> Triple("CUI", "CUICA", current.cuicaSeedHex)
        ClavesGuiroBank.TAB -> Triple("CLG", "CLAVES_GUIRO", current.clavesGuiroSeedHex)
        DrumHitBank.BASS_DRUM.tab -> Triple("BD", DrumHitBank.GENRE, current.bassDrumSeedHex)
        DrumHitBank.SNARE_DRUM.tab -> Triple("SN", DrumHitBank.GENRE, current.snareDrumSeedHex)
        DrumHitBank.COWBELL.tab -> Triple("CB", DrumHitBank.GENRE, current.cowbellAgogoSeedHex)
        DrumHitBank.HI_HAT.tab -> Triple("HH", DrumHitBank.GENRE, current.hiHatSeedHex)
        DrumHitBank.HANDCLAP.tab -> Triple("HC", DrumHitBank.GENRE, current.handclapSeedHex)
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


internal fun RandomPadGeneratorViewModel.prepareActiveKitPackImpl(): String? {
    val current = _state.value
    if (!canSaveActiveKit(current)) return null
    pendingKitPack = current
    return "404BOOM_KIT_PACK.zip"
}

internal fun RandomPadGeneratorViewModel.writeActiveKitPackToUriImpl(uri: Uri?) {
    val current = pendingKitPack
    pendingKitPack = null
    if (uri == null) return
    viewModelScope.launch(Dispatchers.IO) {
        val result = runCatchingCancellable {
            publishLocalZip(uri) { stream ->
                checkNotNull(current) { "Kit selection expired. Choose the kit again." }
                val app = getApplication<Application>()
                val directory = java.nio.file.Files.createTempDirectory(app.cacheDir.toPath(), "kit_pack_").toFile()
                try {
                    val pack = PresetVaultStorage(directory)
                    checkNotNull(saveKitSnapshot(pack, current)) { "Cannot prepare kit pack" }
                    pack.exportVaultToZip(stream)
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

internal fun RandomPadGeneratorViewModel.canSaveActiveKit(current: GeneratorUiState): Boolean {
    if (current.activeTab !in VALID_ENGINE_TABS || current.activePads.size != 16) return false
    if (acceptsBankPads(current.activeTab, current.activePads)) return true
    _state.update { it.copy(statusMessage = "ERR: KIT CONTAINS INCOMPATIBLE PADS") }
    return false
}

internal fun RandomPadGeneratorViewModel.saveActiveKitToVaultImpl(customName: String = "", rawTags: String = "") {
    val current = _state.value
    if (!canSaveActiveKit(current)) return
    viewModelScope.launch(Dispatchers.IO) {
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

internal fun RandomPadGeneratorViewModel.saveKitSnapshot(
    destination: PresetVaultStorage,
    current: GeneratorUiState,
    customName: String = "",
    rawTags: String = ""
): SavedUserKit? {
    return destination.saveKit(buildVaultKitSaveRequest(current, customName, rawTags))
}

internal fun RandomPadGeneratorViewModel.buildVaultKitSaveRequest(
    current: GeneratorUiState,
    customName: String = "",
    rawTags: String = ""
): VaultKitSaveRequest {
    val (tag, genreShort, genreEnumName) = when (current.activeTab) {
        1 -> Triple("808", current.resolved808Genre.shortLabel, current.resolved808Genre.name)
        2 -> Triple("FM", current.resolvedFmGenre.shortLabel, current.resolvedFmGenre.name)
        3 -> Triple("MDL", current.resolvedModalGenre.shortLabel, current.resolvedModalGenre.name)
        4 -> Triple("CHP", current.resolvedChipGenre.shortLabel, current.resolvedChipGenre.name)
        5 -> Triple("ADD", current.resolvedAdditiveGenre.shortLabel, current.resolvedAdditiveGenre.name)
        7 -> Triple("LAT", current.resolvedPercGenre.shortLabel, current.resolvedPercGenre.name)
        21 -> Triple("SFX2", current.resolvedSfx2Genre.shortLabel, current.resolvedSfx2Genre.name)
        CuicaBank.TAB -> Triple("CUI", CuicaBank.LABEL, "CUICA")
        ClavesGuiroBank.TAB -> Triple("CLG", ClavesGuiroBank.LABEL, "CLAVES_GUIRO")
        DrumHitBank.BASS_DRUM.tab -> Triple("BD", DrumHitBank.GENRE, DrumHitBank.GENRE)
        DrumHitBank.SNARE_DRUM.tab -> Triple("SN", DrumHitBank.GENRE, DrumHitBank.GENRE)
        DrumHitBank.COWBELL.tab -> Triple("CB", DrumHitBank.GENRE, DrumHitBank.GENRE)
        DrumHitBank.HI_HAT.tab -> Triple("HH", DrumHitBank.GENRE, DrumHitBank.GENRE)
        DrumHitBank.HANDCLAP.tab -> Triple("HC", DrumHitBank.GENRE, DrumHitBank.GENRE)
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
        21 -> current.sfx2SeedHex
        CuicaBank.TAB -> current.cuicaSeedHex
        ClavesGuiroBank.TAB -> current.clavesGuiroSeedHex
        DrumHitBank.BASS_DRUM.tab -> current.bassDrumSeedHex
        DrumHitBank.SNARE_DRUM.tab -> current.snareDrumSeedHex
        DrumHitBank.COWBELL.tab -> current.cowbellAgogoSeedHex
        DrumHitBank.HI_HAT.tab -> current.hiHatSeedHex
        DrumHitBank.HANDCLAP.tab -> current.handclapSeedHex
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

internal fun RandomPadGeneratorViewModel.setVaultFilterImpl(
    query: String = _state.value.vaultSearchQuery,
    favoritesOnly: Boolean = _state.value.vaultFavoritesOnly
) {
    _state.update { it.copy(vaultSearchQuery = query, vaultFavoritesOnly = favoritesOnly) }
}

internal fun RandomPadGeneratorViewModel.toggleVaultFavoriteImpl(kitId: String) {
    viewModelScope.launch(Dispatchers.IO) {
        vaultCoordinator.toggleFavorite(kitId) { result ->
            _state.update {
                val updated = result.updatedKit
                it.copy(
                    savedKits = result.kits,
                    statusMessage = when {
                        result.error != null -> "ERR: ${result.error.message}"
                        updated == null -> "ERR: COULD NOT UPDATE VAULT FAVORITE"
                        updated.isFavorite -> "STARRED: ${updated.name.uppercase()}"
                        else -> "UNSTARRED: ${updated.name.uppercase()}"
                    }
                )
            }
        }
    }
}

internal fun RandomPadGeneratorViewModel.loadKitFromVaultImpl(kit: SavedUserKit) {
    vaultLoadJob?.cancel()
    vaultLoadJob = viewModelScope.launch(Dispatchers.IO) {
        val loadedPads = vaultStorage.loadKitPads(kit)?.toPadSlotsUi()
        if (loadedPads == null || loadedPads.size != 16) {
            _state.update { it.copy(statusMessage = "ERR: CORRUPT VAULT KIT") }
            return@launch
        }
        val targetTab = when (kit.engineTag.uppercase(Locale.ROOT)) {
            "VA", "DRM_VA" -> 0
            "808" -> 1
            "FM" -> 2
            "MDL" -> 3
            "CHP" -> 4
            "ADD" -> 5
            "LAT", "PER" -> 7
            "SFX2" -> 21
            "CUI" -> CuicaBank.TAB
            "CLG" -> ClavesGuiroBank.TAB
            "BD" -> DrumHitBank.BASS_DRUM.tab
            "SN" -> DrumHitBank.SNARE_DRUM.tab
            "CB" -> DrumHitBank.COWBELL.tab
            "HH" -> DrumHitBank.HI_HAT.tab
            "HC" -> DrumHitBank.HANDCLAP.tab
            "PRC", "DRM" -> 12
            "AFR" -> 17
            "ASI" -> 18
            "MLT" -> MalletBarSynth.TAB
            "OLD" -> VintageDrumSynth.TAB
            else -> -1
        }
        val decodedGenreName = kit.genreEnumName.ifEmpty {
            KitShareCodec.decode(kit.shareCode)?.genreName.orEmpty()
        }
        val matchesBank = acceptsBankPads(targetTab, loadedPads)
        val legacyBellKit = targetTab == DrumHitBank.COWBELL.tab && !matchesBank
        if (!matchesBank && !legacyBellKit) {
            _state.update { it.copy(statusMessage = "ERR: CORRUPT ${kit.engineTag.uppercase(Locale.ROOT)} KIT") }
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
            lastKitTab = targetTab
            when (targetTab) {
                1 -> {
                    sub808RollJob?.cancel()
                    val sel = runCatching { Sub808Genre.valueOf(decodedGenreName) }.getOrElse { snap.resolved808Genre }
                    val g = Sub808Synth.resolveGenre(sel)
                    val (canPrev, canNext) = sub808History.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 1, selected808Genre = sel, resolved808Genre = g, sub808SeedHex = kit.seedHex, sub808Pads = loadedPads, canPrev808Kit = canPrev, canNext808Kit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED 808: ${kit.name.uppercase()}") }
                }
                2 -> {
                    fmRollJob?.cancel()
                    val sel = runCatching { FmDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedFmGenre }
                    val g = FmDrumSynth.resolveGenre(sel)
                    val (canPrev, canNext) = fmHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 2, selectedFmGenre = sel, resolvedFmGenre = g, fmSeedHex = kit.seedHex, fmPads = loadedPads, canPrevFmKit = canPrev, canNextFmKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED FM: ${kit.name.uppercase()}") }
                }
                3 -> {
                    modalRollJob?.cancel()
                    val sel = runCatching { ModalDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedModalGenre }
                    val g = ModalDrumSynth.resolveGenre(sel)
                    val (canPrev, canNext) = modalHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 3, selectedModalGenre = sel, resolvedModalGenre = g, modalSeedHex = kit.seedHex, modalPads = loadedPads, canPrevModalKit = canPrev, canNextModalKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED MDL: ${kit.name.uppercase()}") }
                }
                4 -> {
                    chipRollJob?.cancel()
                    val sel = runCatching { ChipDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedChipGenre }
                    val g = ChipDrumSynth.resolveGenre(sel)
                    val (canPrev, canNext) = chipHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 4, selectedChipGenre = sel, resolvedChipGenre = g, chipSeedHex = kit.seedHex, chipPads = loadedPads, canPrevChipKit = canPrev, canNextChipKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED CHP: ${kit.name.uppercase()}") }
                }
                5 -> {
                    additiveRollJob?.cancel()
                    val sel = runCatching { AdditiveDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedAdditiveGenre }
                    val g = AdditiveDrumSynth.resolveGenre(sel)
                    val (canPrev, canNext) = additiveHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 5, selectedAdditiveGenre = sel, resolvedAdditiveGenre = g, additiveSeedHex = kit.seedHex, additivePads = loadedPads, canPrevAdditiveKit = canPrev, canNextAdditiveKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED ADD: ${kit.name.uppercase()}") }
                }
                7 -> {
                    percRollJob?.cancel()
                    val sel = runCatching { HandPercGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedPercGenre }
                    val g = HandPercSynth.resolveGenre(sel, Random.Default)
                    val (canPrev, canNext) = percHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 7, selectedPercGenre = sel, resolvedPercGenre = g, percSeedHex = kit.seedHex, percPads = loadedPads, canPrevPercKit = canPrev, canNextPercKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED LAT: ${kit.name.uppercase()}") }
                }
                21 -> {
                    sfx2RollJob?.cancel()
                    val sel = runCatching { Sfx2Genre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedSfx2Genre }
                    val g = Sfx2Synth.resolveGenre(sel, Random.Default)
                    val (canPrev, canNext) = sfx2History.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 21, selectedSfx2Genre = sel, resolvedSfx2Genre = g, sfx2SeedHex = kit.seedHex, sfx2Pads = loadedPads, canPrevSfx2Kit = canPrev, canNextSfx2Kit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED SFX: ${kit.name.uppercase()}") }
                }
                CuicaBank.TAB -> {
                    cuicaRollJob?.cancel()
                    val (prev, next) = cuicaHistory.push(kit.seedHex, Unit, loadedPads, kit.rootNote, kit.scale)
                    _state.update {
                        it.copy(
                            activeTab = CuicaBank.TAB, cuicaSeedHex = kit.seedHex, cuicaPads = loadedPads,
                            canPrevCuicaKit = prev, canNextCuicaKit = next, rootNote = kit.rootNote,
                            selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm,
                            statusMessage = "LOADED CUI: ${kit.name.uppercase()}"
                        )
                    }
                }
                ClavesGuiroBank.TAB -> {
                    clavesGuiroRollJob?.cancel()
                    val (prev, next) = clavesGuiroHistory.push(kit.seedHex, Unit, loadedPads, kit.rootNote, kit.scale)
                    _state.update {
                        it.copy(
                            activeTab = ClavesGuiroBank.TAB, clavesGuiroSeedHex = kit.seedHex, clavesGuiroPads = loadedPads,
                            canPrevClavesGuiroKit = prev, canNextClavesGuiroKit = next, rootNote = kit.rootNote,
                            selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm,
                            statusMessage = "LOADED CLG: ${kit.name.uppercase()}"
                        )
                    }
                }
                DrumHitBank.BASS_DRUM.tab -> {
                    bassDrumRollJob?.cancel()
                    val (prev, next) = bassDrumHistory.push(kit.seedHex, Unit, loadedPads, kit.rootNote, kit.scale)
                    _state.update {
                        it.copy(
                            kitTuning = it.kitTuning + (DrumHitBank.BASS_DRUM.tab to KitTuning(kit.rootNote, kit.scale)),
                            activeTab = DrumHitBank.BASS_DRUM.tab, bassDrumSeedHex = kit.seedHex, bassDrumPads = loadedPads,
                            canPrevBassDrumKit = prev, canNextBassDrumKit = next, rootNote = kit.rootNote,
                            selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm,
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
                            selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm,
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
                            selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm,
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
                            selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm,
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
                            selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm,
                            statusMessage = "LOADED HC: ${kit.name.uppercase()}"
                        )
                    }
                }
                12 -> {
                    membraneRollJob?.cancel()
                    val sel = runCatching { MembraneDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedMembraneGenre }
                    val g = MembraneDrumSynth.resolveGenre(sel, Random.Default)
                    val (canPrev, canNext) = membraneHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 12, selectedMembraneGenre = sel, resolvedMembraneGenre = g, membraneSeedHex = kit.seedHex, membranePads = loadedPads, canPrevMembraneKit = canPrev, canNextMembraneKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED PRC: ${kit.name.uppercase()}") }
                }
                17 -> {
                    africanPercRollJob?.cancel()
                    val sel = runCatching { AfricanPercGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedAfricanPercGenre }
                    val g = AfricanPercSynth.resolveGenre(sel, Random.Default)
                    val (canPrev, canNext) = africanPercHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 17, selectedAfricanPercGenre = sel, resolvedAfricanPercGenre = g, africanPercSeedHex = kit.seedHex, africanPercPads = loadedPads, canPrevAfricanPercKit = canPrev, canNextAfricanPercKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED AFR: ${kit.name.uppercase()}") }
                }
                18 -> {
                    asianPercRollJob?.cancel()
                    val sel = runCatching { AsianPercGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedAsianPercGenre }
                    val g = AsianPercSynth.resolveGenre(sel, Random.Default)
                    val (canPrev, canNext) = asianPercHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 18, selectedAsianPercGenre = sel, resolvedAsianPercGenre = g, asianPercSeedHex = kit.seedHex, asianPercPads = loadedPads, canPrevAsianPercKit = canPrev, canNextAsianPercKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED ASI: ${kit.name.uppercase()}") }
                }
                MalletBarSynth.TAB -> {
                    malletRollJob?.cancel()
                    val sel = runCatching { MalletGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedMalletGenre }
                    val g = MalletBarSynth.resolveGenre(sel)
                    val (canPrev, canNext) = malletHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = MalletBarSynth.TAB, selectedMalletGenre = sel, resolvedMalletGenre = g, malletSeedHex = kit.seedHex, malletPads = loadedPads, canPrevMalletKit = canPrev, canNextMalletKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED MLT: ${kit.name.uppercase()}") }
                }
                VintageDrumSynth.TAB -> {
                    vintageDrumRollJob?.cancel()
                    val sel = VintageDrumSynth.parseGenre(decodedGenreName, snap.resolvedVintageDrumGenre)
                    val g = VintageDrumSynth.resolveGenre(sel, Random.Default)
                    val (canPrev, canNext) = vintageDrumHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = VintageDrumSynth.TAB, selectedVintageDrumGenre = sel, resolvedVintageDrumGenre = g, vintageDrumSeedHex = kit.seedHex, vintageDrumPads = loadedPads, canPrevVintageDrumKit = canPrev, canNextVintageDrumKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED OLD: ${kit.name.uppercase()}") }
                }
                else -> {
                    drumRollJob?.cancel()
                    val sel = runCatching { KitFlavor.valueOf(decodedGenreName) }.getOrElse { snap.resolvedDrumGenre }
                    val g = DrumSynth.resolveFlavor(sel)
                    val (canPrev, canNext) = drumHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 0, selectedDrumGenre = sel, resolvedDrumGenre = g, drumSeedHex = kit.seedHex, drumPads = loadedPads, canPrevDrumKit = canPrev, canNextDrumKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED VA: ${kit.name.uppercase()}") }
                }
            }
            persistAsync()
        }
    }
}

internal fun RandomPadGeneratorViewModel.deleteKitFromVaultImpl(kitId: String) {
    viewModelScope.launch(Dispatchers.IO) {
        vaultMutationMutex.withLock {
            val result = vaultStorage.deleteKit(kitId)
            val updatedList = vaultStorage.listKits()
            _state.update {
                it.copy(savedKits = updatedList, statusMessage = result.fold(
                    onSuccess = { "REMOVED KIT FROM VAULT" },
                    onFailure = { error -> "ERR: ${error.message ?: "VAULT DELETE FAILED"}" }
                ))
            }
        }
    }
}

internal fun RandomPadGeneratorViewModel.acceptsBankPads(tab: Int, slots: List<PadSlotUi>): Boolean = when (tab) {
    CuicaBank.TAB -> slots.all { it.kitPad.percPatch?.body == HandPercBody.CUICA }
    ClavesGuiroBank.TAB -> slots.all { ClavesGuiroBank.acceptsPatch(it.index, it.kitPad.percPatch) }
    else -> DrumHitBank.forTab(tab)?.let { bank -> slots.all { bank.acceptsAt(it.index, it.kitPad) } } ?: true
}

internal fun RandomPadGeneratorViewModel.importKitShareCodeImpl(rawCode: String): Boolean {
    val decoded = KitShareCodec.decode(rawCode)
    if (decoded == null) {
        _state.update { it.copy(statusMessage = "ERR: INVALID SHARE CODE") }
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
        "MDL" -> 3
        "CHP" -> 4
        "ADD" -> 5
        "LAT", "PER" -> 7
        "SFX2" -> 21
        "CUI" -> CuicaBank.TAB
        "CLG" -> ClavesGuiroBank.TAB
        "BD" -> DrumHitBank.BASS_DRUM.tab
        "SN" -> DrumHitBank.SNARE_DRUM.tab
        "CB" -> DrumHitBank.COWBELL.tab
        "HH" -> DrumHitBank.HI_HAT.tab
        "HC" -> DrumHitBank.HANDCLAP.tab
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
        val exactPads = if (snapshot != null) {
            runCatchingCancellable {
                runInterruptible {
                    AudioRenderWorkers.mapIndexed(snapshot) { _, (storedSlot, pcmChecksum) ->
                        val slot = storedSlot.toPadSlotUi()
                        if (slot.kitPad.renderRecipe == null && slot.kitPad.pcm.isEmpty() &&
                            KitShareCodec.isDxEmptySlot(decoded.engineTag, decoded.genreName, slot.index)
                        ) return@mapIndexed slot
                        val pad = KitShaper.recreatePad(slot.kitPad, checkCancelled)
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
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = sub808History.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 1, selected808Genre = g, resolved808Genre = resG, sub808SeedHex = decoded.seedHex, sub808Pads = slots, canPrev808Kit = canPrev, canNext808Kit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED 808: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            2 -> {
                val g = runCatching { FmDrumGenre.valueOf(decoded.genreName) }.getOrElse { FmDrumGenre.ANY }
                val resG = FmDrumSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = FmDrumSynth.generateLegacyFmKit(resG, decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = fmHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 2, selectedFmGenre = g, resolvedFmGenre = resG, fmSeedHex = decoded.seedHex, fmPads = slots, canPrevFmKit = canPrev, canNextFmKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED FM: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            3 -> {
                val g = runCatching { ModalDrumGenre.valueOf(decoded.genreName) }.getOrElse { ModalDrumGenre.ANY }
                val resG = ModalDrumSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = ModalDrumSynth.generateRandomModalKit(resG, decoded.rootNote, decoded.scale, seededRandom, activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = modalHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 3, selectedModalGenre = g, resolvedModalGenre = resG, modalSeedHex = decoded.seedHex, modalPads = slots, canPrevModalKit = canPrev, canNextModalKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED MDL: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            4 -> {
                val g = runCatching { ChipDrumGenre.valueOf(decoded.genreName) }.getOrElse { ChipDrumGenre.ANY }
                val resG = ChipDrumSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = ChipDrumSynth.generateRandomChipKit(resG, decoded.rootNote, decoded.scale, seededRandom, activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = chipHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 4, selectedChipGenre = g, resolvedChipGenre = resG, chipSeedHex = decoded.seedHex, chipPads = slots, canPrevChipKit = canPrev, canNextChipKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED CHP: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            5 -> {
                val g = runCatching { AdditiveDrumGenre.valueOf(decoded.genreName) }.getOrElse { AdditiveDrumGenre.ANY }
                val resG = AdditiveDrumSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = AdditiveDrumSynth.generateRandomAdditiveKit(resG, decoded.rootNote, decoded.scale, seededRandom, activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = additiveHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 5, selectedAdditiveGenre = g, resolvedAdditiveGenre = resG, additiveSeedHex = decoded.seedHex, additivePads = slots, canPrevAdditiveKit = canPrev, canNextAdditiveKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED ADD: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            7 -> {
                val g = runCatching { HandPercGenre.valueOf(decoded.genreName) }.getOrElse { HandPercGenre.ANY }
                val resG = HandPercSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = HandPercSynth.generateRandomPercKit(resG, decoded.rootNote, decoded.scale, seededRandom, activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = percHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 7, selectedPercGenre = g, resolvedPercGenre = resG, percSeedHex = decoded.seedHex, percPads = slots, canPrevPercKit = canPrev, canNextPercKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED LAT: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            21 -> {
                val g = runCatching { Sfx2Genre.valueOf(decoded.genreName) }.getOrElse { Sfx2Genre.ANY }
                val resG = Sfx2Synth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val (_, rawPads) = Sfx2Synth.generateRandomSfx2Kit(resG, seededRandom, emptySet(), checkCancelled)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = sfx2History.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 21, selectedSfx2Genre = g, resolvedSfx2Genre = resG, sfx2SeedHex = decoded.seedHex, sfx2Pads = slots, canPrevSfx2Kit = canPrev, canNextSfx2Kit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED SFX: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            CuicaBank.TAB -> {
                val slots = exactPads ?: run {
                    val raw = CuicaBank.generate(seededRandom, emptySet(), checkCancelled)
                    val shaped = KitShaper.shapeKit(raw, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { index, pad -> PadSlotUi(index, pad, isLocked = decoded.lockMask and (1 shl index) != 0) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab)
                    tweakJob?.cancel()
                    clearPadUndoForTab(targetTab)
                    lastKitTab = targetTab
                    val (prev, next) = cuicaHistory.push(decoded.seedHex, Unit, slots, decoded.rootNote, decoded.scale)
                    _state.update {
                        it.copy(
                            activeTab = CuicaBank.TAB, cuicaSeedHex = decoded.seedHex, cuicaPads = slots,
                            canPrevCuicaKit = prev, canNextCuicaKit = next, rootNote = decoded.rootNote,
                            selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit,
                            masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED CUI: #${decoded.seedHex}"
                        )
                    }
                }
            }
            ClavesGuiroBank.TAB -> {
                val slots = exactPads ?: run {
                    val raw = ClavesGuiroBank.generate(seededRandom, emptySet(), checkCancelled)
                    val shaped = KitShaper.shapeKit(raw, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { index, pad -> PadSlotUi(index, pad, isLocked = decoded.lockMask and (1 shl index) != 0) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab)
                    tweakJob?.cancel()
                    clearPadUndoForTab(targetTab)
                    lastKitTab = targetTab
                    val (prev, next) = clavesGuiroHistory.push(decoded.seedHex, Unit, slots, decoded.rootNote, decoded.scale)
                    _state.update {
                        it.copy(
                            activeTab = ClavesGuiroBank.TAB, clavesGuiroSeedHex = decoded.seedHex, clavesGuiroPads = slots,
                            canPrevClavesGuiroKit = prev, canNextClavesGuiroKit = next, rootNote = decoded.rootNote,
                            selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit,
                            masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED CLG: #${decoded.seedHex}"
                        )
                    }
                }
            }
            DrumHitBank.BASS_DRUM.tab -> {
                val slots = exactPads ?: run {
                    val raw = DrumHitBank.BASS_DRUM.generate(decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = KitShaper.shapeKit(raw, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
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
                            masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED BD: #${decoded.seedHex}"
                        )
                    }
                }
            }
            DrumHitBank.SNARE_DRUM.tab -> {
                val slots = exactPads ?: run {
                    val raw = DrumHitBank.SNARE_DRUM.generate(decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = KitShaper.shapeKit(raw, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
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
                            masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED SN: #${decoded.seedHex}"
                        )
                    }
                }
            }
            DrumHitBank.COWBELL.tab -> {
                val slots = exactPads ?: run {
                    val raw = DrumHitBank.COWBELL.generate(decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = KitShaper.shapeKit(raw, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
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
                            masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED CB: #${decoded.seedHex}"
                        )
                    }
                }
            }
            DrumHitBank.HI_HAT.tab -> {
                val slots = exactPads ?: run {
                    val raw = DrumHitBank.HI_HAT.generate(decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = KitShaper.shapeKit(raw, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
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
                            masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED HH: #${decoded.seedHex}"
                        )
                    }
                }
            }
            DrumHitBank.HANDCLAP.tab -> {
                val slots = exactPads ?: run {
                    val raw = DrumHitBank.HANDCLAP.generate(decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = KitShaper.shapeKit(raw, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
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
                            masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm,
                            statusMessage = "IMPORTED HC: #${decoded.seedHex}"
                        )
                    }
                }
            }
            12 -> {
                val g = runCatching { MembraneDrumGenre.valueOf(decoded.genreName) }.getOrElse { MembraneDrumGenre.ANY }
                val resG = MembraneDrumSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = MembraneDrumSynth.generateRandomMembraneKit(resG, decoded.rootNote, decoded.scale, seededRandom, activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = membraneHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 12, selectedMembraneGenre = g, resolvedMembraneGenre = resG, membraneSeedHex = decoded.seedHex, membranePads = slots, canPrevMembraneKit = canPrev, canNextMembraneKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED PRC: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            17 -> {
                val g = runCatching { AfricanPercGenre.valueOf(decoded.genreName) }.getOrElse { AfricanPercGenre.ANY }
                val resG = AfricanPercSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = AfricanPercSynth.generateRandomAfricanPercKit(resG, decoded.rootNote, decoded.scale, seededRandom, activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = africanPercHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 17, selectedAfricanPercGenre = g, resolvedAfricanPercGenre = resG, africanPercSeedHex = decoded.seedHex, africanPercPads = slots, canPrevAfricanPercKit = canPrev, canNextAfricanPercKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED AFR: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            18 -> {
                val g = runCatching { AsianPercGenre.valueOf(decoded.genreName) }.getOrElse { AsianPercGenre.ANY }
                val resG = AsianPercSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = AsianPercSynth.generateRandomAsianPercKit(resG, decoded.rootNote, decoded.scale, seededRandom, activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = asianPercHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 18, selectedAsianPercGenre = g, resolvedAsianPercGenre = resG, asianPercSeedHex = decoded.seedHex, asianPercPads = slots, canPrevAsianPercKit = canPrev, canNextAsianPercKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED ASI: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            MalletBarSynth.TAB -> {
                val g = runCatching { MalletGenre.valueOf(decoded.genreName) }.getOrElse { MalletGenre.ANY }
                val resG = MalletBarSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val raw = MalletBarSynth.generateLegacyMalletKit(resG, decoded.rootNote, decoded.scale, seededRandom, checkCancelled)
                    val shaped = KitShaper.shapeKit(raw, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = malletHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = MalletBarSynth.TAB, selectedMalletGenre = g, resolvedMalletGenre = resG, malletSeedHex = decoded.seedHex, malletPads = slots, canPrevMalletKit = canPrev, canNextMalletKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED MLT: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            VintageDrumSynth.TAB -> {
                val g = VintageDrumSynth.parseGenre(decoded.genreName, VintageDrumGenre.ANY)
                val resG = VintageDrumSynth.resolveGenre(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val (_, raw) = VintageDrumSynth.generateRandomKit(resG, seededRandom, activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    val shaped = KitShaper.shapeKit(raw, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = vintageDrumHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = VintageDrumSynth.TAB, selectedVintageDrumGenre = g, resolvedVintageDrumGenre = resG, vintageDrumSeedHex = decoded.seedHex, vintageDrumPads = slots, canPrevVintageDrumKit = canPrev, canNextVintageDrumKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED OLD: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            else -> {
                val g = runCatching { KitFlavor.valueOf(decoded.genreName) }.getOrElse { KitFlavor.RANDOM }
                val resG = KitGenerator.resolveFlavor(g, Random(seedInt xor 0x404B00))
                val slots = exactPads ?: run {
                    val rawPads = KitGenerator.generateRandomKit(resG, decoded.rootNote, decoded.scale, seededRandom, activePadIndices = emptySet(), checkCancelled = checkCancelled)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor, checkCancelled = checkCancelled)
                    shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                }
                withContext(Dispatchers.Main.immediate) {
                    cancelRollForTab(targetTab); tweakJob?.cancel(); clearPadUndoForTab(targetTab); lastKitTab = targetTab
                    val (canPrev, canNext) = drumHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    val action = if (exactPads == null) "GENERATED VA FROM RECIPE" else "IMPORTED VA"
                    _state.update { it.copy(activeTab = 0, selectedDrumGenre = g, resolvedDrumGenre = resG, drumSeedHex = decoded.seedHex, drumPads = slots, canPrevDrumKit = canPrev, canNextDrumKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "$action: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
        }
        persistAsync()
    }
    return true
}

// === MULTI-BANK BATCH QUEUE ===

