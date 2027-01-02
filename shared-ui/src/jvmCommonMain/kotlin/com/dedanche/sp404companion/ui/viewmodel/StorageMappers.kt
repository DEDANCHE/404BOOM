package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.storage.StoredPadSlot
import com.dedanche.sp404companion.core.storage.StoredEngineBank
import com.dedanche.sp404companion.core.storage.KitSaveRequest

fun PadSlotUi.toStoredPadSlot(): StoredPadSlot = StoredPadSlot(
    index = index,
    kitPad = kitPad,
    isLocked = isLocked,
    collectorRecovery = collectorRecovery,
    collectorMemoryDeferred = collectorMemoryDeferred
)

fun StoredPadSlot.toPadSlotUi(): PadSlotUi = PadSlotUi(
    index = index,
    kitPad = kitPad,
    isLocked = isLocked,
    collectorRecovery = collectorRecovery,
    collectorMemoryDeferred = collectorMemoryDeferred
)

fun List<PadSlotUi>.toStoredPadSlots(): List<StoredPadSlot> = map(PadSlotUi::toStoredPadSlot)

fun List<StoredPadSlot>.toPadSlotsUi(): List<PadSlotUi> = map(StoredPadSlot::toPadSlotUi)

fun GeneratorUiState.toKitSaveRequest(): KitSaveRequest = KitSaveRequest(
    unlockDeferredBankKeys = unlockDeferredBankKeys,
    selectedGenreNames = linkedMapOf(
        "selectedDrumGenre" to selectedDrumGenre.name,
        "selected808Genre" to selected808Genre.name,
        "selectedFmGenre" to selectedFmGenre.name,
        "selectedModalGenre" to selectedModalGenre.name,
        "selectedHybridGenre" to selectedHybridGenre.name,
        "selectedChipGenre" to selectedChipGenre.name,
        "selectedAdditiveGenre" to selectedAdditiveGenre.name,
        "selectedPercGenre" to selectedPercGenre.name,
        "selectedMembraneGenre" to selectedMembraneGenre.name,
        "selectedAfricanPercGenre" to selectedAfricanPercGenre.name,
        "selectedAsianPercGenre" to selectedAsianPercGenre.name,
        "selectedMalletGenre" to selectedMalletGenre.name,
        "selectedSkankGenre" to selectedSkankGenre.name,
        "selectedSfxGenre" to selectedSfxGenre.name,
        "selectedArcadeGenre" to selectedArcadeGenre.name,
        "selectedGlitchGenre" to selectedGlitchGenre.name,
        "selectedVintageDrumGenre" to selectedVintageDrumGenre.name
    ),
    resolvedGenreNames = linkedMapOf(
        "resolvedDrumGenre" to resolvedDrumGenre.name,
        "resolved808Genre" to resolved808Genre.name,
        "resolvedFmGenre" to resolvedFmGenre.name,
        "resolvedModalGenre" to resolvedModalGenre.name,
        "resolvedHybridGenre" to resolvedHybridGenre.name,
        "resolvedChipGenre" to resolvedChipGenre.name,
        "resolvedAdditiveGenre" to resolvedAdditiveGenre.name,
        "resolvedPercGenre" to resolvedPercGenre.name,
        "resolvedMembraneGenre" to resolvedMembraneGenre.name,
        "resolvedAfricanPercGenre" to resolvedAfricanPercGenre.name,
        "resolvedAsianPercGenre" to resolvedAsianPercGenre.name,
        "resolvedMalletGenre" to resolvedMalletGenre.name,
        "resolvedSkankGenre" to resolvedSkankGenre.name,
        "resolvedSfxGenre" to resolvedSfxGenre.name,
        "resolvedArcadeGenre" to resolvedArcadeGenre.name,
        "resolvedGlitchGenre" to resolvedGlitchGenre.name,
        "resolvedVintageDrumGenre" to resolvedVintageDrumGenre.name
    ),
    selectedScaleName = selectedScale.name,
    rootNote = rootNote,
    kitTuning = kitTuning,
    seedHexByKey = linkedMapOf(
        "drumSeedHex" to drumSeedHex,
        "sub808SeedHex" to sub808SeedHex,
        "fmSeedHex" to fmSeedHex,
        "modalSeedHex" to modalSeedHex,
        "chipSeedHex" to chipSeedHex,
        "additiveSeedHex" to additiveSeedHex,
        "percSeedHex" to percSeedHex,
        "bassDrumSeedHex" to bassDrumSeedHex,
        "snareDrumSeedHex" to snareDrumSeedHex,
        "cowbellAgogoSeedHex" to cowbellAgogoSeedHex,
        "hiHatSeedHex" to hiHatSeedHex,
        "handclapSeedHex" to handclapSeedHex,
        "skankSeedHex" to skankSeedHex,
        "sfxSeedHex" to sfxSeedHex,
        "arcadeSeedHex" to arcadeSeedHex,
        "glitchSeedHex" to glitchSeedHex,
        "membraneSeedHex" to membraneSeedHex,
        "africanPercSeedHex" to africanPercSeedHex,
        "asianPercSeedHex" to asianPercSeedHex,
        "malletSeedHex" to malletSeedHex,
        "vintageDrumSeedHex" to vintageDrumSeedHex
    ),
    exportTargetName = exportTarget.name,
    exportAsZip = exportAsZip,
    exportStereo = exportStereo,
    exportUsb404Banks = exportUsb404Banks,
    lastExportBank = lastExportBank,
    exportWavFormatNames = exportWavFormats.mapTo(linkedSetOf()) { it.name },
    busFxModeName = busFxMode.name,
    midiLiveTargetName = midiLiveTarget.name,
    tailLimitModeName = tailLimitMode.name,
    dynamicsModeName = dynamicsMode.name,
    masterColorModeName = masterColorMode.name,
    orientationModeName = orientationMode.name,
    targetProject = targetProject,
    keepLocksOnGenreChange = keepLocksOnGenreChange,
    autoRollOnGenreChange = autoRollOnGenreChange,
    asciiThemeName = asciiTheme.name,
    desktopThemeRevision = AsciiTheme.CURRENT_DESKTOP_THEME_REVISION,
    hapticsEnabled = hapticsEnabled,
    kitBpmOverride = kitBpmOverride,
    engineBanks = EngineTab.entries.map { tab ->
        StoredEngineBank(tab.tabId, tab.storageKey, tab.storagePrefix, padsForTab(tab.tabId).toStoredPadSlots())
    },
    activeCollectorBankIndex = activeCollectorBankIndex,
    collectorBanks = collectorBanks.map { it.toStoredPadSlots() },
    batchQueue = batchQueue,
    batchExportId = batchExportId
)
