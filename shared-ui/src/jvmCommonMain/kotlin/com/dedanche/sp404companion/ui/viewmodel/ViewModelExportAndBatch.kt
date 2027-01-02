package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.PlatformFolderDestination
import com.dedanche.sp404companion.core.storage.PlatformZipDestination
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.usb.ExportTargetProfile
import com.dedanche.sp404companion.core.usb.MultiSamplerFormat
import com.dedanche.sp404companion.core.usb.SampleChainBuilder
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import com.dedanche.sp404companion.core.usb.WavBitFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel.Companion.VALID_ENGINE_TABS
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

/** Multi-bank batch queue, auto-mixtape builder, and USB/ZIP/SAF export pipelines extracted from [RandomPadGeneratorViewModel]. */
fun RandomPadGeneratorViewModel.resolveExportTab(current: GeneratorUiState): Int =
    if (current.activeTab == 20) 20 else (current.activeTab.takeIf { it in VALID_ENGINE_TABS } ?: lastKitTab)

fun RandomPadGeneratorViewModel.buildShapingConfig(st: GeneratorUiState, tab: Int): KitShapingConfig? {
    if (tab == 20 || tab == EngineTab.SLICER_TAB_ID) return null
    val seedHex = when (tab) {
        1 -> st.sub808SeedHex
        2 -> st.fmSeedHex
        3 -> st.modalSeedHex
        4 -> st.chipSeedHex
        5 -> st.additiveSeedHex
        7 -> st.percSeedHex
        DrumHitBank.BASS_DRUM.tab -> st.bassDrumSeedHex
        DrumHitBank.SNARE_DRUM.tab -> st.snareDrumSeedHex
        DrumHitBank.COWBELL.tab -> st.cowbellAgogoSeedHex
        DrumHitBank.HI_HAT.tab -> st.hiHatSeedHex
        DrumHitBank.HANDCLAP.tab -> st.handclapSeedHex
        ReggaeSkankSynth.TAB -> st.skankSeedHex
        SfxSynth.TAB -> st.sfxSeedHex
        ArcadeSynth.TAB -> st.arcadeSeedHex
        GlitchSynth.TAB -> st.glitchSeedHex
        12 -> st.membraneSeedHex
        17 -> st.africanPercSeedHex
        18 -> st.asianPercSeedHex
        MalletBarSynth.TAB -> st.malletSeedHex
        VintageDrumSynth.TAB -> st.vintageDrumSeedHex
        else -> st.drumSeedHex
    }
    return KitShapingConfig(
        dynamics = st.dynamicsMode,
        tailLimit = st.tailLimitMode,
        seed = seedHex.toIntOrNull(16) ?: 404,
        masterColor = st.masterColorMode
    )
}

fun RandomPadGeneratorViewModel.queueActiveKitToBankImpl(bankChar: Char) {
    val current = _state.value
    val tab = current.activeTab
    if (!isPadGridTab(tab) || current.activePads.size != 16) return
    if (current.activePads.any { it.collectorRecovery != null && !it.collectorMemoryDeferred }) {
        _state.update { it.copy(statusMessage = "ERR: UNREADABLE PADS. RECOVER THE BANK FIRST") }
        return
    }
    if (current.activePads.any { it.collectorMemoryDeferred }) {
        _state.update { it.copy(statusMessage = "LOAD THE PADS ON DISK BEFORE QUEUING THIS BANK") }
        return
    }
    if (tab == 20 && current.activePads.none { !it.isEmptyCollectorSlot() }) {
        _state.update { it.copy(statusMessage = "[PADS] BANK ${current.activeCollectorBankIndex + 1} IS EMPTY") }
        return
    }
    val (tag, genreLabel, seed) = when (tab) {
        1 -> Triple("808", current.resolved808Genre.shortLabel, current.sub808SeedHex)
        2 -> Triple("FM", current.resolvedFmGenre.shortLabel, current.fmSeedHex)
        3 -> Triple("HYB", current.resolvedHybridGenre.shortLabel, current.modalSeedHex)
        4 -> Triple("CHP", current.resolvedChipGenre.shortLabel, current.chipSeedHex)
        5 -> Triple("ADD", current.resolvedAdditiveGenre.shortLabel, current.additiveSeedHex)
        7 -> Triple("LAT", current.resolvedPercGenre.shortLabel, current.percSeedHex)
        DrumHitBank.BASS_DRUM.tab -> Triple("BD", DrumHitBank.BASS_DRUM.label, current.bassDrumSeedHex)
        DrumHitBank.SNARE_DRUM.tab -> Triple("SN", DrumHitBank.SNARE_DRUM.label, current.snareDrumSeedHex)
        DrumHitBank.COWBELL.tab -> Triple("CB", DrumHitBank.COWBELL.label, current.cowbellAgogoSeedHex)
        DrumHitBank.HI_HAT.tab -> Triple("HH", DrumHitBank.HI_HAT.label, current.hiHatSeedHex)
        DrumHitBank.HANDCLAP.tab -> Triple("HC", DrumHitBank.HANDCLAP.label, current.handclapSeedHex)
        ReggaeSkankSynth.TAB -> Triple("SK", current.resolvedSkankGenre.shortLabel, current.skankSeedHex)
        SfxSynth.TAB -> Triple("SFX", current.resolvedSfxGenre.shortLabel, current.sfxSeedHex)
        ArcadeSynth.TAB -> Triple("ARC", current.resolvedArcadeGenre.shortLabel, current.arcadeSeedHex)
        GlitchSynth.TAB -> Triple("GLT", current.resolvedGlitchGenre.shortLabel, current.glitchSeedHex)
        12 -> Triple("PRC", current.resolvedMembraneGenre.shortLabel, current.membraneSeedHex)
        17 -> Triple("AFR", current.resolvedAfricanPercGenre.shortLabel, current.africanPercSeedHex)
        18 -> Triple("ASI", current.resolvedAsianPercGenre.shortLabel, current.asianPercSeedHex)
        MalletBarSynth.TAB -> Triple("MLT", current.resolvedMalletGenre.shortLabel, current.malletSeedHex)
        VintageDrumSynth.TAB -> Triple("OLD", current.resolvedVintageDrumGenre.shortLabel, current.vintageDrumSeedHex)
        20 -> Triple(
            "PAD",
            "BANK ${current.activeCollectorBankIndex + 1}",
            "%02dP".format(Locale.ROOT, current.activePads.count { !it.isEmptyCollectorSlot() })
        )
        else -> Triple("VA", current.resolvedDrumGenre.shortLabel, current.drumSeedHex)
    }
    val padsSnapshot = current.activePads
    val shaping = buildShapingConfig(current, tab)
    mixtapeBuildJob?.cancel()
    batchQueueJobs.remove(bankChar)?.cancel()
    lateinit var job: kotlinx.coroutines.Job
    job = viewModelScope.launch {
        try {
            val entry = withContext(Dispatchers.Default) {
                BatchBankEntry(
                    bankChar = bankChar,
                    engineTag = tag,
                    genreLabel = genreLabel,
                    seedHex = seed,
                    suggestedBpm = current.activeBpm,
                    is808Kit = (tab == 1 || tab == MalletBarSynth.TAB),
                    pads = padsSnapshot.map { it.kitPad.deepCopyAudio() },
                    sourceCollectorBankIndex = if (tab == 20) current.activeCollectorBankIndex else null,
                    shapingConfig = shaping
                )
            }
            coroutineContext.ensureActive()
            _state.update {
                if (it.isExporting) return@update it
                val nextQueue = (it.batchQueue + (bankChar to entry)).toSortedMap()
                it.copy(
                    batchQueue = nextQueue,
                    batchExportId = UUID.randomUUID().toString(),
                    statusMessage = "QUEUED BANK $bankChar: [$tag] ${genreLabel.uppercase()} (${nextQueue.size} BANKS)"
                )
            }
            persistAsync()
        } finally {
            if (batchQueueJobs[bankChar] === job) {
                batchQueueJobs.remove(bankChar)
            }
        }
    }
    batchQueueJobs[bankChar] = job
}

private data class MixSlot(
    val bank: Char,
    val tag: String,
    val genreLabel: String,
    val is808: Boolean,
    val render: (kotlin.random.Random, Int, MusicalScale, () -> Unit) -> List<KitPad>
)

private fun MixtapeTemplate.slots(): List<MixSlot> = when (this) {
    MixtapeTemplate.TRAP_DRILL -> listOf(
        MixSlot('A', "VA", "Trap/Drill", false) { r, rn, sc, cc -> KitGenerator.generateRandomKit(KitFlavor.TR808_TRAP_DRILL, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('B', "808", "Trap 808", true) { r, rn, sc, cc -> Sub808KitGenerator.generateRandom808Kit(Sub808Genre.TRAP_DRILL, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('C', "FM", "Industrial FM", false) { r, rn, sc, cc -> FmDrumSynth.generateRandomFmKit(FmDrumGenre.INDUSTRIAL_CLANG, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
    )
    MixtapeTemplate.BOOMBAP_LOFI -> listOf(
        MixSlot('A', "VA", "Boom-Bap", false) { r, rn, sc, cc -> KitGenerator.generateRandomKit(KitFlavor.TR808_BOOM_BAP, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('B', "808", "Boom-Bap 808", true) { r, rn, sc, cc -> Sub808KitGenerator.generateRandom808Kit(Sub808Genre.BOOM_BAP, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('C', "HYB", "Boom-Bap Hyb", false) { r, rn, sc, cc -> HybridDrumSynth.generateAtTempo(HybridDrumGenre.BOOM_BAP_NY, rn, sc, r, activePadIndices = emptySet(), tempo = defaultBpm, checkCancelled = cc) },
    )
    MixtapeTemplate.AFRO_AMAPIANO -> listOf(
        MixSlot('A', "AFR", "Afrobeat", false) { r, rn, sc, cc -> AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.AFROBEAT_LAGOS, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('B', "808", "Amapiano Log", true) { r, rn, sc, cc -> Sub808KitGenerator.generateRandom808Kit(Sub808Genre.AMAPIANO_LOG, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('C', "HYB", "Amapiano Hyb", false) { r, rn, sc, cc -> HybridDrumSynth.generateAtTempo(HybridDrumGenre.AMAPIANO_SHATTA, rn, sc, r, activePadIndices = emptySet(), tempo = defaultBpm, checkCancelled = cc) },
        MixSlot('D', "LAT", "Latin Hand", false) { r, rn, sc, cc -> HandPercSynth.generateRandomPercKit(HandPercGenre.SALSA_CUBANA, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) }
    )
    MixtapeTemplate.CLUB_RAVE -> listOf(
        MixSlot('A', "VA", "House 909", false) { r, rn, sc, cc -> KitGenerator.generateRandomKit(KitFlavor.TR909_HOUSE_909, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('B', "FM", "Club FM", false) { r, rn, sc, cc -> FmDrumSynth.generateRandomFmKit(FmDrumGenre.DIGITONE_CLUB, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('C', "ADD", "Comb ADD", false) { r, rn, sc, cc -> AdditiveDrumSynth.generateRandomAdditiveKit(AdditiveDrumGenre.COMB_TECHNO, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
    )
    MixtapeTemplate.DUB_SOUNDSYSTEM -> listOf(
        MixSlot('A', "VA", "Dub Reggae", false) { r, rn, sc, cc -> KitGenerator.generateRandomKit(KitFlavor.TR808_DUB_REGGAE, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('B', "808", "Dub Sub", true) { r, rn, sc, cc -> Sub808KitGenerator.generateRandom808Kit(Sub808Genre.DUB_REGGAE, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('C', "LAT", "Latin Hand", false) { r, rn, sc, cc -> HandPercSynth.generateRandomPercKit(HandPercGenre.AFRO_PERUVIAN, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
    )
    MixtapeTemplate.CINEMA_WORLD -> listOf(
        MixSlot('A', "ASI", "Taiko", false) { r, rn, sc, cc -> AsianPercSynth.generateRandomAsianPercKit(AsianPercGenre.TAIKO_MATSURI, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('B', "PRC", "Frame Mem", false) { r, rn, sc, cc -> MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.TAIKO_CINEMA, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('C', "LAT", "Latin Hand", false) { r, rn, sc, cc -> HandPercSynth.generateRandomPercKit(HandPercGenre.SALSA_CUBANA, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) },
        MixSlot('D', "AFR", "West African", false) { r, rn, sc, cc -> AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.WEST_AFRICAN_MANDE, rn, sc, r, activePadIndices = emptySet(), checkCancelled = cc) }
    )
}

val MixtapeTemplate.bankCount: Int get() = slots().size

private suspend fun RandomPadGeneratorViewModel.commitBatchBuild(
    original: GeneratorUiState,
    entries: Map<Char, BatchBankEntry>,
    message: String
) = withContext(Dispatchers.Main.immediate) {
    ensureActive()
    var committed = false
    _state.update { live ->
        committed = false
        when {
            live.isExporting -> live
            live.batchExportId != original.batchExportId || live.batchQueue !== original.batchQueue ->
                live.copy(statusMessage = "BUILD CANCELLED: BATCH CHANGED")
            else -> {
                committed = true
                live.copy(
                    batchQueue = (live.batchQueue + entries).toSortedMap(),
                    batchExportId = UUID.randomUUID().toString(),
                    statusMessage = message
                )
            }
        }
    }
    if (committed) persistAsync()
}

fun RandomPadGeneratorViewModel.autoBuildMixtapeBatchImpl(template: MixtapeTemplate) {
    val current = _state.value
    if (mixtapeBuildJob?.isActive == true || current.isExporting) return
    val bpm = current.kitBpmOverride ?: template.defaultBpm
    val rootNote = current.rootNote
    val scale = current.selectedScale
    val dyn = current.dynamicsMode
    val tail = current.tailLimitMode
    val color = current.masterColorMode

    val slots = template.slots()
    mixtapeBuildJob = launchRender {
        ensureActive()
        _state.update {
            it.copy(
                statusMessage = "MIXING ${slots.size} BANKS AT $bpm BPM..."
            )
        }
        val builtEntries = mutableMapOf<Char, BatchBankEntry>()
        slots.forEachIndexed { idx, slot ->
            ensureActive()
            val seedInt = kotlin.random.Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val rng = kotlin.random.Random(seedInt)
            val rawPads = slot.render(rng, rootNote, scale) { ensureActive() }
            val shaped = KitShaper.shapeKit(rawPads, dyn, tail, seedInt, color,
                maxParallelism = renderParallelism()) { ensureActive() }
            val cfg = KitShapingConfig(dyn, tail, seedInt, color)
            builtEntries[slot.bank] = BatchBankEntry(
                bankChar = slot.bank,
                engineTag = slot.tag,
                genreLabel = slot.genreLabel,
                seedHex = seedHex,
                suggestedBpm = bpm,
                is808Kit = slot.is808,
                pads = shaped,
                shapingConfig = cfg
            )
            ensureActive()
            _state.update {
                it.copy(
                    statusMessage = "BUILT BANK ${slot.bank} (${idx + 1}/${slots.size}): ${slot.tag} ${slot.genreLabel.uppercase()}"
                )
            }
        }
        commitBatchBuild(current, builtEntries,
            "MIXTAPE READY: ${template.name} -> BANKS ${builtEntries.keys.joinToString("")} @ $bpm BPM"
        )
    }
}

fun RandomPadGeneratorViewModel.packFavoriteVaultKitsToBatchImpl() {
    val current = _state.value
    if (mixtapeBuildJob?.isActive == true || current.isExporting) return
    val favorites = current.savedKits.filter { it.isFavorite }.take(10)
    if (favorites.isEmpty()) {
        _state.update { it.copy(statusMessage = "NO FAVORITE KITS STARRED IN VAULT YET") }
        return
    }
    mixtapeBuildJob = viewModelScope.launch(Dispatchers.IO) {
        val loaded = mutableMapOf<Char, BatchBankEntry>()
        favorites.forEachIndexed { idx, kit ->
            ensureActive()
            val pads = runCatchingCancellable { vaultCoordinator.loadKitPads(kit) }.getOrNull() ?: return@forEachIndexed
            val bankChar = 'A' + idx
            loaded[bankChar] = BatchBankEntry(
                bankChar = bankChar,
                engineTag = kit.engineTag,
                genreLabel = kit.genreShort,
                seedHex = kit.seedHex,
                suggestedBpm = kit.suggestedBpm,
                is808Kit = kit.engineTag.equals("808", ignoreCase = true) || kit.engineTag.equals("MLT", ignoreCase = true),
                pads = pads.map { it.kitPad }
            )
        }
        ensureActive()
        if (loaded.isEmpty()) {
            _state.update { it.copy(statusMessage = "ERR: COULD NOT LOAD STARRED VAULT KITS") }
            return@launch
        }
        commitBatchBuild(current, loaded,
            "PACKED ${loaded.size} STARRED VAULT KITS INTO BATCH QUEUE"
        )
    }
}

fun RandomPadGeneratorViewModel.removeBankFromQueueImpl(bankChar: Char) {
    mixtapeBuildJob?.cancel()
    batchQueueJobs.remove(bankChar)?.cancel()
    _state.update {
        if (it.isExporting) return@update it
        val nextQueue = (it.batchQueue - bankChar).toSortedMap()
        it.copy(
            batchQueue = nextQueue,
            batchExportId = java.util.UUID.randomUUID().toString(),
            statusMessage = "REMOVED BANK $bankChar FROM QUEUE (${nextQueue.size} LEFT)"
        )
    }
    persistAsync()
}

fun RandomPadGeneratorViewModel.clearBatchQueueImpl() {
    mixtapeBuildJob?.cancel()
    batchQueueJobs.values.toList().forEach { it.cancel() }
    batchQueueJobs.clear()
    viewModelScope.launch {
        startupRestoreJob?.join()
        deferredRestoreJob?.join()
        if (_state.value.isExporting) return@launch
        _state.update { it.copy(
            batchQueue = emptyMap(),
            batchExportId = java.util.UUID.randomUUID().toString(),
            statusMessage = "BATCH QUEUE CLEARED"
        ) }
        withContext(Dispatchers.IO) { storage.discardUnreadableBatch() }
        persistAsync()
    }
}


// === EXPORT CHECKBOX OPTIONS (USB 404 BANKS, 16B / 24B / 32F WAV, ZIP OR NOT) ===

fun RandomPadGeneratorViewModel.toggleExportUsb404BanksImpl() {
    _state.update { cur ->
        if (cur.isExporting) return@update cur
        val next = !cur.exportUsb404Banks
        // Ensure at least one export target remains checked
        if (!next && cur.exportWavFormats.isEmpty()) {
            cur.copy(exportUsb404Banks = false, exportWavFormats = setOf(WavBitFormat.PCM_16BIT))
        } else {
            cur.copy(exportUsb404Banks = next)
        }
    }
    persistAsync()
}

fun RandomPadGeneratorViewModel.toggleExportWavFormatImpl(format: WavBitFormat) {
    if (format !in WavBitFormat.exportFormats) return
    _state.update { cur ->
        if (cur.isExporting) return@update cur
        val updated = if (format in cur.exportWavFormats) {
            cur.exportWavFormats - format
        } else {
            cur.exportWavFormats + format
        }
        if (updated.isEmpty() && cur.exportTarget == UsbExportTarget.LOCAL_SD_ZIP) {
            cur.copy(exportWavFormats = setOf(WavBitFormat.PCM_16BIT))
        } else if (updated.isEmpty() && !cur.exportUsb404Banks) {
            cur.copy(exportUsb404Banks = true, exportWavFormats = emptySet())
        } else {
            cur.copy(exportWavFormats = updated)
        }
    }
    persistAsync()
}

fun RandomPadGeneratorViewModel.toggleExportAsZipImpl() {
    _state.update { cur -> if (cur.isExporting) cur else cur.copy(exportAsZip = !cur.exportAsZip) }
    persistAsync()
}

fun RandomPadGeneratorViewModel.toggleExportStereoImpl() {
    _state.update { cur -> if (cur.isExporting) cur else cur.copy(exportStereo = !cur.exportStereo) }
    persistAsync()
}

fun RandomPadGeneratorViewModel.selectExportTargetProfileImpl(profile: ExportTargetProfile) {
    _state.update { cur ->
        if (cur.isExporting) return@update cur
        when (profile) {
            ExportTargetProfile.SP404MK2 -> cur.copy(
                exportTargetProfile = profile
            )
            ExportTargetProfile.OCTATRACK -> cur.copy(
                exportTargetProfile = profile,
                exportAsZip = true
            )
            else -> {
                val preset = profile.presetFormat
                cur.copy(
                    exportTargetProfile = profile,
                    exportAsZip = true,
                    exportUsb404Banks = false,
                    exportWavFormats = cur.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) },
                    exportSamplerFormats = if (preset != null) setOf(preset) else cur.exportSamplerFormats
                )
            }
        }
    }
    persistAsync()
}

fun RandomPadGeneratorViewModel.toggleExportSamplerFormatImpl(format: MultiSamplerFormat) {
    _state.update { cur ->
        if (cur.isExporting) return@update cur
        val updated = if (format in cur.exportSamplerFormats) {
            cur.exportSamplerFormats - format
        } else {
            cur.exportSamplerFormats + format
        }
        val nextProfile = when {
            updated.size == 1 -> ExportTargetProfile.entries.firstOrNull { it.presetFormat == updated.first() }
                ?: ExportTargetProfile.SP404MK2
            else -> ExportTargetProfile.SP404MK2
        }
        cur.copy(
            exportSamplerFormats = updated,
            exportTargetProfile = if (cur.exportTargetProfile.isChain) cur.exportTargetProfile else nextProfile
        )
    }
    persistAsync()
}

fun RandomPadGeneratorViewModel.setExportSamplerFormatsImpl(formats: Set<MultiSamplerFormat>) {
    _state.update { cur ->
        if (cur.isExporting) return@update cur
        cur.copy(exportSamplerFormats = formats)
    }
    persistAsync()
}

fun RandomPadGeneratorViewModel.setExportChainSampleRateImpl(sampleRate: Int) {
    val safeRate = if (sampleRate == SampleChainBuilder.SAMPLE_RATE) {
        SampleChainBuilder.SAMPLE_RATE
    } else {
        SampleChainBuilder.OCTATRACK_SAMPLE_RATE
    }
    _state.update { cur -> if (cur.isExporting) cur else cur.copy(exportChainSampleRate = safeRate) }
    persistAsync()
}

fun RandomPadGeneratorViewModel.toggleExportChainIncludeWavsImpl() {
    _state.update { cur -> if (cur.isExporting) cur else cur.copy(exportChainIncludeWavs = !cur.exportChainIncludeWavs) }
    persistAsync()
}

fun RandomPadGeneratorViewModel.requestKitExportImpl(
    bank: Char,
    exportUsb: Boolean,
    exportFile: Boolean,
    directSlots: DirectRouting?,
    onNeedUsbPermission: (UsbSamplerDevice) -> Unit
) {
    if (_state.value.isExporting || pendingKitUsbExport != null || pendingKitFileExport != null) return
    val state = _state.value
    val tab = resolveExportTab(state)
    val current = state.copy(activeTab = tab)
    val collectorIndex = if (tab == 20) current.activeCollectorBankIndex else -1
    val pads = current.activePads
    if (pads.any { it.collectorRecovery != null && !it.collectorMemoryDeferred }) {
        _state.update { it.copy(statusMessage = "ERR: UNREADABLE PADS. RECOVER THE BANK FIRST") }
        return
    }
    if (pads.any { it.collectorMemoryDeferred }) {
        _state.update { it.copy(statusMessage = "LOAD THE PADS ON DISK BEFORE EXPORTING THIS BANK") }
        return
    }
    if (pads.size != 16 || pads.none { it.kitPad.pcm.isNotEmpty() }) {
        _state.update { it.copy(statusMessage = "ERR: KIT HAS NO AUDIO TO EXPORT") }
        return
    }
    val selected = directSlots?.takeIf { exportUsb && current.exportTarget == UsbExportTarget.DIRECT_BANK }
        ?.let { it.copy(destinations = it.destinations.toMap()) }
    val routes = selected?.destinations
    if (selected != null && (!selected.matchesSources(current) || selected.project != current.targetProject ||
            (selected.scannedBank != null && selected.scannedBank != bank))) {
        _state.update { it.copy(statusMessage = "USB SOURCE OR DESTINATION CHANGED • RESELECT PADS") }
        return
    }
    if (routes != null && (routes.isEmpty() || routes.values.toSet().size != routes.size ||
            routes.any { (src, dst) -> src !in pads.indices || dst !in pads.indices || pads[src].kitPad.pcm.isEmpty() })) {
        _state.update { it.copy(statusMessage = "INVALID USB SELECTION • RESELECT PADS") }
        return
    }
    val kit = PendingKitFileExport(current, bank, tab, collectorIndex, pads, directSlots = selected)
    if (!exportUsb || current.exportTarget == UsbExportTarget.LOCAL_SD_ZIP) {
        if (exportFile) launchKitFilePicker(kit)
        return
    }
    requestPreparedKitUsb(kit, exportFile, onNeedUsbPermission)
}

fun RandomPadGeneratorViewModel.requestPreparedKitUsb(
    kit: PendingKitFileExport, exportFile: Boolean, onNeedUsbPermission: (UsbSamplerDevice) -> Unit,
    expectedDevice: UsbSamplerDevice? = null
) {
    val device = exporter.findSp404SamplerDevice()
    val request = PendingKitUsbExport(kit, exportFile, expectedDevice ?: device)
    when {
        device == null -> finishKitUsbExport(request, "SP-404MKII NOT FOUND")
        device != request.expectedDevice -> finishKitUsbExport(request, "DEVICE CHANGED. RETRY EXPORT")
        exporter.hasPermission(device) -> exportKitToSp404(request, device)
        else -> {
            pendingKitUsbExport = request
            try {
                onNeedUsbPermission(device)
            } catch (failure: RuntimeException) {
                pendingKitUsbExport = null
                finishKitUsbExport(request, failure.message ?: "PERMISSION REQUEST FAILED")
            }
        }
    }
}

fun RandomPadGeneratorViewModel.finishKitUsbPermissionImpl(bank: Char, device: UsbSamplerDevice?) {
    val request = pendingKitUsbExport?.takeIf { it.kit.bank == bank }
    if (request == null) {
        showExpiredFileExport()
        return
    }
    pendingKitUsbExport = null
    when {
        device == null -> finishKitUsbExport(request, "PERMISSION DENIED OR DEVICE DISCONNECTED")
        request.expectedDevice != null && device != request.expectedDevice ->
            finishKitUsbExport(request, "DEVICE CHANGED. RETRY EXPORT")
        !exporter.hasPermission(device) -> finishKitUsbExport(request, "PERMISSION UNAVAILABLE")
        else -> exportKitToSp404(request, device)
    }
}

fun RandomPadGeneratorViewModel.finishKitUsbExport(request: PendingKitUsbExport, failure: String?) {
    if (failure != null) _state.update { it.copy(statusMessage = "ERR: USB $failure") }
    val kit = request.kit.copy(usbExported = failure == null, usbFailure = failure)
    if (request.exportFile) {
        launchKitFilePicker(kit)
    } else if (kit.usbExported) {
        cleanKitAfterExport(kit)
    }
}

fun RandomPadGeneratorViewModel.launchKitFilePicker(kit: PendingKitFileExport) {
    if (pendingKitFileExport != null || pendingBatchFileExport != null) {
        _state.update { it.copy(statusMessage = "FINISH THE CURRENT EXPORT FIRST") }
        return
    }
    pendingKitFileExport = kit
    if (kitFilePickerRequests.trySend(kit.state.exportAsZip).isFailure) {
        pendingKitFileExport = null
        _state.update { it.copy(statusMessage = "CANNOT OPEN SAVE DIALOG • RETRY EXPORT") }
    }
}

fun RandomPadGeneratorViewModel.requestSampleChainExportImpl(bank: Char) {
    if (_state.value.isExporting || pendingKitUsbExport != null || pendingKitFileExport != null) return
    val state = _state.value
    val tab = resolveExportTab(state)
    val current = state.copy(activeTab = tab)
    val collectorIndex = if (tab == 20) current.activeCollectorBankIndex else -1
    val pads = current.activePads
    if (pads.any { it.collectorRecovery != null && !it.collectorMemoryDeferred }) {
        _state.update { it.copy(statusMessage = "ERR: UNREADABLE PADS. RECOVER THE BANK FIRST") }
        return
    }
    if (pads.any { it.collectorMemoryDeferred }) {
        _state.update { it.copy(statusMessage = "LOAD THE PADS ON DISK BEFORE EXPORTING THIS BANK") }
        return
    }
    if (pads.size != 16 || pads.none { it.kitPad.pcm.isNotEmpty() }) {
        _state.update { it.copy(statusMessage = "ERR: KIT HAS NO AUDIO TO EXPORT") }
        return
    }
    val kit = PendingKitFileExport(
        state = current.copy(exportAsZip = true),
        bank = bank,
        tab = tab,
        collectorIndex = collectorIndex,
        pads = pads,
        sampleChainOnly = true
    )
    launchKitFilePicker(kit)
}

fun RandomPadGeneratorViewModel.cleanKitAfterExport(kit: PendingKitFileExport) {
    // An explicit USB selection, sample chain, or chromatic export never clears the source bank.
    if (kit.directSlots != null || kit.sampleChainOnly || kit.customZipBaseName != null) return
    if (kit.collectorIndex >= 0) {
        cleanExportedCollectorBanks(listOf(kit.collectorIndex to kit.pads.map { it.kitPad }))
    }
}

fun RandomPadGeneratorViewModel.cancelKitFileExport(kit: PendingKitFileExport, label: String) {
    _state.update { it.copy(statusMessage = "$label CANCELLED" + (if (kit.usbExported) " AFTER USB" else kit.usbNote)) }
}

fun RandomPadGeneratorViewModel.buildKitFolderName(
    bankChar: Char,
    tab: Int,
    st: GeneratorUiState,
    collectorBankIdx: Int = st.activeCollectorBankIndex
): String {
    val collectorBank = st.collectorBanks.getOrNull(collectorBankIdx) ?: emptyList()
    val rawGenre = when (tab) {
        1 -> st.resolved808Genre.shortLabel
        2 -> st.resolvedFmGenre.shortLabel
        3 -> st.resolvedHybridGenre.shortLabel
        4 -> st.resolvedChipGenre.shortLabel
        5 -> st.resolvedAdditiveGenre.shortLabel
        7 -> st.resolvedPercGenre.shortLabel
        DrumHitBank.BASS_DRUM.tab -> DrumHitBank.BASS_DRUM.label
        DrumHitBank.SNARE_DRUM.tab -> DrumHitBank.SNARE_DRUM.label
        DrumHitBank.COWBELL.tab -> DrumHitBank.COWBELL.label
        DrumHitBank.HI_HAT.tab -> DrumHitBank.HI_HAT.label
        DrumHitBank.HANDCLAP.tab -> DrumHitBank.HANDCLAP.label
        ReggaeSkankSynth.TAB -> st.resolvedSkankGenre.shortLabel
        SfxSynth.TAB -> st.resolvedSfxGenre.shortLabel
        ArcadeSynth.TAB -> st.resolvedArcadeGenre.shortLabel
        GlitchSynth.TAB -> st.resolvedGlitchGenre.shortLabel
        12 -> st.resolvedMembraneGenre.shortLabel
        17 -> st.resolvedAfricanPercGenre.shortLabel
        18 -> st.resolvedAsianPercGenre.shortLabel
        MalletBarSynth.TAB -> st.resolvedMalletGenre.shortLabel
        VintageDrumSynth.TAB -> st.resolvedVintageDrumGenre.shortLabel
        20 -> "BANK${collectorBankIdx + 1}"
        else -> st.resolvedDrumGenre.shortLabel
    }
    val seedHex = when (tab) {
        1 -> st.sub808SeedHex
        2 -> st.fmSeedHex
        3 -> st.modalSeedHex
        4 -> st.chipSeedHex
        5 -> st.additiveSeedHex
        7 -> st.percSeedHex
        DrumHitBank.BASS_DRUM.tab -> st.bassDrumSeedHex
        DrumHitBank.SNARE_DRUM.tab -> st.snareDrumSeedHex
        DrumHitBank.COWBELL.tab -> st.cowbellAgogoSeedHex
        DrumHitBank.HI_HAT.tab -> st.hiHatSeedHex
        DrumHitBank.HANDCLAP.tab -> st.handclapSeedHex
        ReggaeSkankSynth.TAB -> st.skankSeedHex
        SfxSynth.TAB -> st.sfxSeedHex
        ArcadeSynth.TAB -> st.arcadeSeedHex
        GlitchSynth.TAB -> st.glitchSeedHex
        12 -> st.membraneSeedHex
        17 -> st.africanPercSeedHex
        18 -> st.asianPercSeedHex
        MalletBarSynth.TAB -> st.malletSeedHex
        VintageDrumSynth.TAB -> st.vintageDrumSeedHex
        20 -> "%02dP".format(Locale.ROOT, collectorBank.count { !it.isEmptyCollectorSlot() })
        else -> st.drumSeedHex
    }
    val prefix = when (tab) {
        1 -> "SP404_808"
        2 -> "SP404_FM"
        3 -> "SP404_HYB"
        4 -> "SP404_CHIP"
        5 -> "SP404_ADD"
        7 -> "SP404_LAT"
        DrumHitBank.BASS_DRUM.tab -> "SP404_BD"
        DrumHitBank.SNARE_DRUM.tab -> "SP404_SN"
        DrumHitBank.COWBELL.tab -> "SP404_CB"
        DrumHitBank.HI_HAT.tab -> "SP404_HH"
        DrumHitBank.HANDCLAP.tab -> "SP404_HC"
        ReggaeSkankSynth.TAB -> "SP404_SK"
        SfxSynth.TAB -> "SP404_SFX"
        ArcadeSynth.TAB -> "SP404_FX2"
        GlitchSynth.TAB -> "SP404_FX3"
        12 -> "SP404_PRC"
        17 -> "SP404_AFR"
        18 -> "SP404_ASI"
        MalletBarSynth.TAB -> "SP404_MLT"
        VintageDrumSynth.TAB -> "SP404_OLD"
        20 -> "SP404_PADS"
        else -> "SP404_VA"
    }
    val cleanGenre = rawGenre.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifEmpty { "KIT" }
    return "${prefix}_BANK_${bankChar}_${cleanGenre}_$seedHex"
}

fun RandomPadGeneratorViewModel.writeUnzippedKitToFolderImpl(folder: PlatformFolderDestination?) {
    val request = consumeKitFileExport(folder) ?: return
    if (folder == null) {
        cancelKitFileExport(request, "FOLDER EXPORT")
        return
    }
    val (current, bank, tab, collectorBankIdx, pads) = request
    if (_state.value.isExporting) return
    val formats = current.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }
    val (genreLabel, baseBpm, kindTag) = when (tab) {
        1 -> Triple("808_${current.resolved808Genre.shortLabel}", current.resolved808Genre.suggestedBpm(), "808")
        2 -> Triple("FM_${current.resolvedFmGenre.shortLabel}", current.resolvedFmGenre.suggestedBpm(), "FM")
        3 -> Triple("HYB_${current.resolvedHybridGenre.shortLabel}", current.resolvedHybridGenre.suggestedBpm(), "HYB")
        4 -> Triple("CHIP_${current.resolvedChipGenre.shortLabel}", current.resolvedChipGenre.suggestedBpm(), "CHIP")
        5 -> Triple("ADD_${current.resolvedAdditiveGenre.shortLabel}", current.resolvedAdditiveGenre.suggestedBpm(), "ADD")
        7 -> Triple("LAT_${current.resolvedPercGenre.shortLabel}", current.resolvedPercGenre.suggestedBpm(), "LAT")
        DrumHitBank.BASS_DRUM.tab -> Triple(DrumHitBank.BASS_DRUM.label, DrumHitBank.BPM, "BD")
        DrumHitBank.SNARE_DRUM.tab -> Triple(DrumHitBank.SNARE_DRUM.label, DrumHitBank.BPM, "SN")
        DrumHitBank.COWBELL.tab -> Triple(DrumHitBank.COWBELL.label, DrumHitBank.BPM, "CB")
        DrumHitBank.HI_HAT.tab -> Triple(DrumHitBank.HI_HAT.label, DrumHitBank.BPM, "HH")
        DrumHitBank.HANDCLAP.tab -> Triple(DrumHitBank.HANDCLAP.label, DrumHitBank.BPM, "HC")
        ReggaeSkankSynth.TAB -> Triple("SK_${current.resolvedSkankGenre.shortLabel}", current.resolvedSkankGenre.suggestedBpm(), "SK")
        SfxSynth.TAB -> Triple("SFX_${current.resolvedSfxGenre.shortLabel}", current.resolvedSfxGenre.suggestedBpm(), "SFX")
        ArcadeSynth.TAB -> Triple("FX2_${current.resolvedArcadeGenre.shortLabel}", current.resolvedArcadeGenre.suggestedBpm(), "ARC")
        GlitchSynth.TAB -> Triple("FX3_${current.resolvedGlitchGenre.shortLabel}", current.resolvedGlitchGenre.suggestedBpm(), "GLT")
        12 -> Triple("PRC_${current.resolvedMembraneGenre.shortLabel}", current.resolvedMembraneGenre.suggestedBpm(), "PRC")
        17 -> Triple("AFR_${current.resolvedAfricanPercGenre.shortLabel}", current.resolvedAfricanPercGenre.suggestedBpm(), "AFR")
        18 -> Triple("ASI_${current.resolvedAsianPercGenre.shortLabel}", current.resolvedAsianPercGenre.suggestedBpm(), "ASI")
        MalletBarSynth.TAB -> Triple("MLT_${current.resolvedMalletGenre.shortLabel}", current.resolvedMalletGenre.suggestedBpm(), "MLT")
        VintageDrumSynth.TAB -> Triple("OLD_${current.resolvedVintageDrumGenre.shortLabel}", current.resolvedVintageDrumGenre.suggestedBpm(), "OLD")
        20 -> Triple("PADS_BANK${collectorBankIdx + 1}", current.activeBpm, "PADS")
        else -> Triple("VA_${current.resolvedDrumGenre.shortLabel}", current.resolvedDrumGenre.suggestedBpm(), "VA")
    }
    val bpm = current.kitBpmOverride ?: baseBpm
    val folderName = buildKitFolderName(bank, tab, current, collectorBankIdx.coerceAtLeast(0))

    var started = false
    _state.update { st ->
        started = false
        if (st.isExporting) st else {
            started = true
            st.copy(isExporting = true, statusMessage = "WRITING WAV FOLDER $bank...")
        }
    }
    if (!started) return

    viewModelScope.launch(Dispatchers.IO) {
        try {
            val res = runCatchingCancellable {
                exporter.exportUnzippedToFolder(
                    folder = folder,
                    folderName = folderName,
                    bankChar = bank,
                    genreTag = genreLabel,
                    suggestedBpm = bpm,
                    pads = pads.map { it.kitPad },
                    formats = formats,
                    engineTag = if (kindTag == "CHIP") "CHP" else kindTag,
                    exportStereo = current.exportStereo,
                    shapingConfig = buildShapingConfig(current, tab),
                )
            }
            val fmtTags = formats.joinToString("+") { it.shortTag }
            _state.update {
                it.copy(
                    statusMessage = res.fold(
                        onSuccess = { count -> "OK: SAVED $count WAVs ($fmtTags) -> BANK $bank" + request.usbNote },
                        onFailure = { err -> "ERR: ${err.message ?: "FOLDER WRITE FAIL"}" }
                    )
                )
            }
            if (res.isSuccess && request.usbFailure == null) cleanKitAfterExport(request)
        } finally {
            withContext(NonCancellable) { _state.update { it.copy(isExporting = false) } }
        }
    }
}

fun RandomPadGeneratorViewModel.writeBatchUnzippedToFolderImpl(folder: PlatformFolderDestination?) {
    val current = consumeBatchFileExport(folder) ?: return
    val snapshots = batchCollectorSnapshots(current.batchQueue.values)
    if (folder == null) {
        _state.update { it.copy(statusMessage = "BATCH FOLDER CANCELLED") }
        return
    }
    if (_state.value.isExporting) return
    val entries = current.batchQueue.values.toList()
    if (entries.isEmpty()) return
    val formats = current.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }

    var started = false
    _state.update { st ->
        started = false
        if (st.isExporting) st else {
            started = true
            st.copy(isExporting = true, statusMessage = "WRITING ${entries.size}-BANK WAV FOLDERS...")
        }
    }
    if (!started) return

    viewModelScope.launch(Dispatchers.IO) {
        try {
            val res = runCatchingCancellable {
                persistBatchForExport(current)
                exporter.exportBatchUnzippedToFolder(
                    folder = folder,
                    projectNum1Based = current.targetProject,
                    entries = entries,
                    formats = formats,
                    exportStereo = current.exportStereo,
                    batchExportId = current.batchExportId
                )
            }
            val fmtTags = formats.joinToString("+") { it.shortTag }
            _state.update {
                it.copy(
                    statusMessage = res.fold(
                        onSuccess = { count -> "OK: SAVED $count WAVs ($fmtTags) FOR ${entries.size} BANKS" },
                        onFailure = { err -> "ERR: ${err.message ?: "BATCH FOLDER FAIL"}" }
                    )
                )
            }
            if (res.isSuccess) cleanExportedCollectorBanks(snapshots)
        } finally {
            withContext(NonCancellable) { _state.update { it.copy(isExporting = false) } }
        }
    }
}

fun RandomPadGeneratorViewModel.discardUnusedZip(destination: PlatformZipDestination?) {
    if (destination != null) viewModelScope.launch(Dispatchers.IO) { exporter.discardUnusedZip(destination) }
}

suspend fun RandomPadGeneratorViewModel.persistBatchForExport(request: GeneratorUiState) {
    check(sessionPersistence.awaitRestoration()) { "Session restore incomplete. Restart before exporting." }
    withContext(Dispatchers.IO) {
        persistenceLock.withLock {
            val live = _state.value
            check(live.batchExportId == request.batchExportId && live.batchQueue == request.batchQueue) {
                "The batch changed. Restart the export."
            }
            check(!storage.hasUnreadableBatchBanks(live.batchQueue.keys)) {
                "Batch has unreadable banks. Recover or replace them before exporting."
            }
            check(saveExportSource(live, request)) { "Cannot save the batch for recovery" }
        }
    }
}

suspend fun RandomPadGeneratorViewModel.persistKitForUsb(kit: PendingKitFileExport) {
    check(sessionPersistence.awaitRestoration()) { "Session restore incomplete. Restart before exporting." }
    withContext(Dispatchers.IO) {
        persistenceLock.withLock {
            val live = _state.value
            val source = if (kit.collectorIndex >= 0) {
                live.collectorBanks.getOrNull(kit.collectorIndex)
            } else {
                live.copy(activeTab = kit.tab).activePads
            }
            check(source == kit.pads) { "The source kit changed. Restart the export." }
            check(saveExportSource(live, kit.state)) { "Cannot save the source kit for USB recovery" }
        }
    }
}

fun RandomPadGeneratorViewModel.saveExportSource(live: GeneratorUiState, request: GeneratorUiState): Boolean {
    return sessionPersistence.saveForExport(
        live.copy(
            targetProject = request.targetProject,
            exportStereo = request.exportStereo,
            exportWavFormats = request.exportWavFormats,
            exportAsZip = request.exportAsZip,
            exportTarget = request.exportTarget,
            busFxMode = request.busFxMode
        ).toKitSaveRequest()
    )
}

fun RandomPadGeneratorViewModel.recordVerifiedSdFolder(bank: Char, path: String) {
    _state.update { it.copy(verifiedSdFolders = it.verifiedSdFolders + (bank to path)) }
}

fun RandomPadGeneratorViewModel.prepareBatchFolderExportImpl() {
    pendingBatchFileExport = _state.value
}

fun RandomPadGeneratorViewModel.consumeBatchFileExport(target: Any?): GeneratorUiState? {
    val request = pendingBatchFileExport
    pendingBatchFileExport = null
    if (request == null && target != null) showExpiredFileExport()
    return request
}

fun RandomPadGeneratorViewModel.consumeKitFileExport(target: Any?): PendingKitFileExport? {
    val request = pendingKitFileExport
    pendingKitFileExport = null
    if (request == null && target != null) showExpiredFileExport()
    return request
}

fun RandomPadGeneratorViewModel.showExpiredFileExport() {
    viewModelScope.launch {
        startupRestoreJob?.join()
        _state.update { it.copy(statusMessage = "ERR: EXPORT REQUEST EXPIRED. START THE EXPORT AGAIN.") }
    }
}


fun RandomPadGeneratorViewModel.prepareBatchZipFilenameImpl(): String {
    val current = _state.value
    pendingBatchFileExport = current
    val banksTag = current.batchQueue.keys.joinToString("")
    return "SP404_PRJ%02d_BATCH_%s.zip".format(Locale.ROOT, current.targetProject, banksTag.ifEmpty { "SESSION" })
}

fun RandomPadGeneratorViewModel.writeBatchZipImpl(destination: PlatformZipDestination?) {
    val current = consumeBatchFileExport(destination) ?: run {
        discardUnusedZip(destination)
        return
    }
    val snapshots = batchCollectorSnapshots(current.batchQueue.values)
    if (destination == null) {
        _state.update { it.copy(statusMessage = "BATCH EXPORT CANCELLED") }
        return
    }
    val entries = current.batchQueue.values.toList()
    if (_state.value.isExporting || entries.isEmpty()) {
        discardUnusedZip(destination)
        return
    }
    var started = false
    _state.update { st ->
        started = false
        if (st.isExporting) st else {
            started = true
            st.copy(isExporting = true, statusMessage = "WRITING ${entries.size}-BANK ZIP...")
        }
    }
    if (!started) {
        discardUnusedZip(destination)
        return
    }

    viewModelScope.launch(Dispatchers.IO) {
        try {
            val res = runCatchingCancellable {
                try {
                    persistBatchForExport(current)
                } catch (failure: Exception) {
                    exporter.discardUnusedZip(destination)
                    throw failure
                }
                publishLocalZip(destination) { stream ->
                    exporter.exportBatchLocalZip(
                        outputStream = stream,
                        projectNum1Based = current.targetProject,
                        entries = entries,
                        formats = current.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) },
                        exportStereo = current.exportStereo,
                        samplerFormats = current.exportSamplerFormats
                    )
                }
            }
            _state.update {
                it.copy(
                    statusMessage = res.fold(
                        onSuccess = { "OK: SAVED ${entries.size}-BANK ZIP (${entries.joinToString("") { e -> e.bankChar.toString() }})" },
                        onFailure = { err -> "ERR: ${err.message ?: "BATCH ZIP FAIL"}" }
                    )
                )
            }
            if (res.isSuccess) cleanExportedCollectorBanks(snapshots)
        } finally {
            withContext(NonCancellable) { _state.update { it.copy(isExporting = false) } }
        }
    }
}

fun RandomPadGeneratorViewModel.exportBatchQueueToSp404Impl(
    authorizedDevice: UsbSamplerDevice? = null,
    onNeedUsbPermission: (UsbSamplerDevice) -> Unit,
    request: GeneratorUiState = _state.value
) {
    val mode = request.exportTarget
    if (mode == UsbExportTarget.LOCAL_SD_ZIP) return
    val device = authorizedDevice ?: exporter.findSp404SamplerDevice()
    if (device == null) {
        _state.update { it.copy(usbConnected = false, statusMessage = "ERR: SP-404MKII NOT FOUND ON USB") }
        return
    }
    if (!exporter.hasPermission(device)) {
        onNeedUsbPermission(device)
        return
    }
    var started = false
    var currentSnap: GeneratorUiState? = null
    _state.update { st ->
        started = false
        currentSnap = null
        if (st.isExporting) return@update st
        if (st.batchQueue !== request.batchQueue || st.batchExportId != request.batchExportId ||
            st.targetProject != request.targetProject || st.exportTarget != mode ||
            st.busFxMode != request.busFxMode || st.exportStereo != request.exportStereo
        ) return@update st.copy(statusMessage = "BATCH CHANGED: CONFIRM USB EXPORT AGAIN")
        if (st.batchQueue.isEmpty()) st
        else {
            started = true
            currentSnap = st
            st.copy(isExporting = true, statusMessage = "BATCH CONNECTING USB...", verifiedSdFolders = emptyMap())
        }
    }
    val current = currentSnap ?: return
    if (!started) return
    val entries = current.batchQueue.values.toList()
    val snapshots = batchCollectorSnapshots(entries)

    viewModelScope.launch {
        try {
            val result = runCatchingCancellable {
                persistBatchForExport(current)
                exporter.exportBatchBanks(
                    device = device,
                    projectNum1Based = current.targetProject,
                    entries = entries,
                    mode = mode,
                    busFxMode = current.busFxMode,
                    exportStereo = current.exportStereo,
                    batchExportId = current.batchExportId.orEmpty(),
                    onSdBankVerified = ::recordVerifiedSdFolder
                ) { cur, total, msg ->
                    _state.update { it.copy(statusMessage = "[$cur/$total] $msg") }
                }.getOrThrow()
            }
            _state.update {
                it.copy(
                    statusMessage = result.fold(
                        onSuccess = { "OK: ${entries.size} BANKS (${entries.joinToString("") { e -> e.bankChar.toString() }}) EXPORTED" },
                        onFailure = { err -> "ERR: ${err.message ?: "BATCH USB FAIL"}" }
                    )
                )
            }
            if (result.isSuccess) cleanExportedCollectorBanks(snapshots)
        } finally {
            withContext(NonCancellable) { _state.update { it.copy(isExporting = false) } }
        }
    }
}

fun RandomPadGeneratorViewModel.preparedLocalZipFilenameImpl(): String? {
    val pending = pendingKitFileExport ?: return null
    pending.customZipBaseName?.takeIf { it.isNotBlank() }?.let { return "$it.zip" }
    val (current, bankChar, tab, collectorBankIdx, collectorBank) = pending
    val suffix = when {
        pending.sampleChainOnly -> "_OCTA_CHAIN"
        current.exportSamplerFormats.size == 1 -> "_${current.exportSamplerFormats.first().shortLabel}"
        else -> ""
    }
    if (tab == EngineTab.SLICER_TAB_ID) {
        val name = current.importedSampleName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]"), "")
            .take(24).ifBlank { "SAMPLE" }
        return "SP404_SLICER_${bankChar}_$name$suffix.zip"
    }
    val rawGenre = when (tab) {
        1 -> current.resolved808Genre.shortLabel
        2 -> current.resolvedFmGenre.shortLabel
        3 -> current.resolvedHybridGenre.shortLabel
        4 -> current.resolvedChipGenre.shortLabel
        5 -> current.resolvedAdditiveGenre.shortLabel
        7 -> current.resolvedPercGenre.shortLabel
        DrumHitBank.BASS_DRUM.tab -> DrumHitBank.BASS_DRUM.label
        DrumHitBank.SNARE_DRUM.tab -> DrumHitBank.SNARE_DRUM.label
        DrumHitBank.COWBELL.tab -> DrumHitBank.COWBELL.label
        DrumHitBank.HI_HAT.tab -> DrumHitBank.HI_HAT.label
        DrumHitBank.HANDCLAP.tab -> DrumHitBank.HANDCLAP.label
        ReggaeSkankSynth.TAB -> current.resolvedSkankGenre.shortLabel
        SfxSynth.TAB -> current.resolvedSfxGenre.shortLabel
        ArcadeSynth.TAB -> current.resolvedArcadeGenre.shortLabel
        GlitchSynth.TAB -> current.resolvedGlitchGenre.shortLabel
        12 -> current.resolvedMembraneGenre.shortLabel
        17 -> current.resolvedAfricanPercGenre.shortLabel
        18 -> current.resolvedAsianPercGenre.shortLabel
        MalletBarSynth.TAB -> current.resolvedMalletGenre.shortLabel
        VintageDrumSynth.TAB -> current.resolvedVintageDrumGenre.shortLabel
        20 -> "BANK${collectorBankIdx + 1}"
        else -> current.resolvedDrumGenre.shortLabel
    }
    val seedHex = when (tab) {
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
        20 -> "%02dP".format(Locale.ROOT, collectorBank.count { !it.isEmptyCollectorSlot() })
        else -> current.drumSeedHex
    }
    val prefix = when (tab) {
        1 -> "SP404_808"
        2 -> "SP404_FM"
        3 -> "SP404_HYB"
        4 -> "SP404_CHIP"
        5 -> "SP404_ADD"
        7 -> "SP404_LAT"
        DrumHitBank.BASS_DRUM.tab -> "SP404_BD"
        DrumHitBank.SNARE_DRUM.tab -> "SP404_SN"
        DrumHitBank.COWBELL.tab -> "SP404_CB"
        DrumHitBank.HI_HAT.tab -> "SP404_HH"
        DrumHitBank.HANDCLAP.tab -> "SP404_HC"
        ReggaeSkankSynth.TAB -> "SP404_SK"
        SfxSynth.TAB -> "SP404_SFX"
        ArcadeSynth.TAB -> "SP404_FX2"
        GlitchSynth.TAB -> "SP404_FX3"
        12 -> "SP404_PRC"
        17 -> "SP404_AFR"
        18 -> "SP404_ASI"
        MalletBarSynth.TAB -> "SP404_MLT"
        VintageDrumSynth.TAB -> "SP404_OLD"
        20 -> "SP404_PADS"
        else -> "SP404_VA"
    }
    val cleanGenre = rawGenre.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifEmpty { "KIT" }
    return "${prefix}_BANK_${bankChar}_${cleanGenre}_$seedHex$suffix.zip"
}

fun RandomPadGeneratorViewModel.writeLocalZipImpl(destination: PlatformZipDestination?) {
    val request = consumeKitFileExport(destination) ?: run {
        discardUnusedZip(destination)
        return
    }
    if (destination == null) {
        cancelKitFileExport(request, "ZIP EXPORT")
        return
    }
    val (current, bank, tab, collectorBankIdx, pads) = request
    if (_state.value.isExporting) {
        discardUnusedZip(destination)
        return
    }

    val (genreLabel, baseBpm, kindTag) = when (tab) {
        1 -> Triple("808_${current.resolved808Genre.shortLabel}", current.resolved808Genre.suggestedBpm(), "808")
        2 -> Triple("FM_${current.resolvedFmGenre.shortLabel}", current.resolvedFmGenre.suggestedBpm(), "FM")
        3 -> Triple("HYB_${current.resolvedHybridGenre.shortLabel}", current.resolvedHybridGenre.suggestedBpm(), "HYB")
        4 -> Triple("CHIP_${current.resolvedChipGenre.shortLabel}", current.resolvedChipGenre.suggestedBpm(), "CHIP")
        5 -> Triple("ADD_${current.resolvedAdditiveGenre.shortLabel}", current.resolvedAdditiveGenre.suggestedBpm(), "ADD")
        7 -> Triple("LAT_${current.resolvedPercGenre.shortLabel}", current.resolvedPercGenre.suggestedBpm(), "LAT")
        DrumHitBank.BASS_DRUM.tab -> Triple(DrumHitBank.BASS_DRUM.label, DrumHitBank.BPM, "BD")
        DrumHitBank.SNARE_DRUM.tab -> Triple(DrumHitBank.SNARE_DRUM.label, DrumHitBank.BPM, "SN")
        DrumHitBank.COWBELL.tab -> Triple(DrumHitBank.COWBELL.label, DrumHitBank.BPM, "CB")
        DrumHitBank.HI_HAT.tab -> Triple(DrumHitBank.HI_HAT.label, DrumHitBank.BPM, "HH")
        DrumHitBank.HANDCLAP.tab -> Triple(DrumHitBank.HANDCLAP.label, DrumHitBank.BPM, "HC")
        ReggaeSkankSynth.TAB -> Triple("SK_${current.resolvedSkankGenre.shortLabel}", current.resolvedSkankGenre.suggestedBpm(), "SK")
        SfxSynth.TAB -> Triple("SFX_${current.resolvedSfxGenre.shortLabel}", current.resolvedSfxGenre.suggestedBpm(), "SFX")
        ArcadeSynth.TAB -> Triple("FX2_${current.resolvedArcadeGenre.shortLabel}", current.resolvedArcadeGenre.suggestedBpm(), "ARC")
        GlitchSynth.TAB -> Triple("FX3_${current.resolvedGlitchGenre.shortLabel}", current.resolvedGlitchGenre.suggestedBpm(), "GLT")
        12 -> Triple("PRC_${current.resolvedMembraneGenre.shortLabel}", current.resolvedMembraneGenre.suggestedBpm(), "PRC")
        17 -> Triple("AFR_${current.resolvedAfricanPercGenre.shortLabel}", current.resolvedAfricanPercGenre.suggestedBpm(), "AFR")
        18 -> Triple("ASI_${current.resolvedAsianPercGenre.shortLabel}", current.resolvedAsianPercGenre.suggestedBpm(), "ASI")
        MalletBarSynth.TAB -> Triple("MLT_${current.resolvedMalletGenre.shortLabel}", current.resolvedMalletGenre.suggestedBpm(), "MLT")
        VintageDrumSynth.TAB -> Triple("OLD_${current.resolvedVintageDrumGenre.shortLabel}", current.resolvedVintageDrumGenre.suggestedBpm(), "OLD")
        EngineTab.SLICER_TAB_ID -> Triple("SLICER", current.importedEstimatedBpm?.toInt() ?: 120, "SLICER")
        20 -> Triple("PADS_BANK${collectorBankIdx + 1}", current.activeBpm, "PADS")
        else -> Triple("VA_${current.resolvedDrumGenre.shortLabel}", current.resolvedDrumGenre.suggestedBpm(), "VA")
    }
    val bpm = current.kitBpmOverride ?: baseBpm

    var started = false
    _state.update { st ->
        started = false
        if (st.isExporting) st else {
            started = true
            st.copy(isExporting = true, statusMessage = "WRITING ZIP BANK $bank...")
        }
    }
    if (!started) {
        discardUnusedZip(destination)
        return
    }

    viewModelScope.launch(Dispatchers.IO) {
        try {
            val res = runCatchingCancellable {
                val context = kotlin.coroutines.coroutineContext
                publishLocalZip(destination) { stream ->
                    val plan = request.slicePlan
                    if (request.sampleChainOnly) {
                        SampleChainBuilder.exportSampleChainZip(
                            outputStream = stream,
                            bankChar = bank,
                            genreTag = genreLabel,
                            suggestedBpm = bpm,
                            pads = pads.map { it.kitPad },
                            exportStereo = current.exportStereo,
                            sampleRate = current.exportChainSampleRate,
                            includeIndividualWavs = current.exportChainIncludeWavs
                        )
                    } else if (plan != null) {
                        com.dedanche.sp404companion.core.usb.Sp404LocalZipBuilder.exportSlicerZip(
                            stream, bank, bpm, current.exportStereo, exporter.reserveSlicerSequence(plan.count),
                            plan, context::ensureActive, current.exportSamplerFormats
                        )
                    } else exporter.exportLocalZip(
                        outputStream = stream,
                        bankChar = bank,
                        genreTag = genreLabel,
                        suggestedBpm = bpm,
                        pads = pads.map { it.kitPad },
                        formats = current.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) },
                        engineTag = if (kindTag == "CHIP") "CHP" else kindTag,
                        exportStereo = current.exportStereo,
                        shapingConfig = buildShapingConfig(current, tab),
                        samplerFormats = current.exportSamplerFormats
                    )
                }
            }
            _state.update {
                it.copy(
                    statusMessage = res.fold(
                        onSuccess = {
                            when {
                                request.sampleChainOnly -> {
                                    val rateLabel = if (current.exportChainSampleRate == SampleChainBuilder.OCTATRACK_SAMPLE_RATE) "44.1 kHz" else "48 kHz"
                                    val extra = if (current.exportChainIncludeWavs) " + 16 WAV" else ""
                                    "OK: SAVED OCTATRACK CHAIN ($rateLabel$extra) -> BANK $bank"
                                }
                                request.customZipBaseName != null -> "OK: SAVED CHROMATIC 16-PAD ZIP"
                                current.exportSamplerFormats.size == 1 ->
                                    "OK: SAVED ${current.exportSamplerFormats.first().label.uppercase()} ZIP -> BANK $bank" + request.usbNote
                                else -> "OK: SAVED $kindTag ZIP -> BANK $bank" + request.usbNote
                            }
                        },
                        onFailure = { err -> "ERR: ${err.message ?: "ZIP FAIL"}" }
                    )
                )
            }
            if (res.isSuccess && request.usbFailure == null) cleanKitAfterExport(request)
        } finally {
            withContext(NonCancellable) { _state.update { it.copy(isExporting = false) } }
        }
    }
}

fun RandomPadGeneratorViewModel.exportKitToSp404(request: PendingKitUsbExport, device: UsbSamplerDevice) {
    val (current, bankChar, tab, collectorBankIdx, pads) = request.kit
    if (current.exportTarget == UsbExportTarget.DIRECT_BANK) {
        val live = _state.value
        if (live.targetProject != current.targetProject || resolveExportTab(live) != tab ||
            (tab == 20 && live.activeCollectorBankIndex != collectorBankIdx) ||
            live.copy(activeTab = tab).activePads.let { now ->
                now.size != pads.size || pads.indices.any { now[it].kitPad !== pads[it].kitPad }
            }) {
            finishKitUsbExport(request, "USB KIT CHANGED • REVIEW BEFORE SENDING")
            return
        }
    }
    val (baseBpm, genreTag, kindTag) = when (tab) {
        1 -> Triple(current.resolved808Genre.suggestedBpm(), "808_${current.resolved808Genre.shortLabel}", "808")
        2 -> Triple(current.resolvedFmGenre.suggestedBpm(), "FM_${current.resolvedFmGenre.shortLabel}", "FM")
        3 -> Triple(current.resolvedHybridGenre.suggestedBpm(), "HYB_${current.resolvedHybridGenre.shortLabel}", "HYB")
        4 -> Triple(current.resolvedChipGenre.suggestedBpm(), "CHIP_${current.resolvedChipGenre.shortLabel}", "CHIP")
        5 -> Triple(current.resolvedAdditiveGenre.suggestedBpm(), "ADD_${current.resolvedAdditiveGenre.shortLabel}", "ADD")
        7 -> Triple(current.resolvedPercGenre.suggestedBpm(), "LAT_${current.resolvedPercGenre.shortLabel}", "LAT")
        DrumHitBank.BASS_DRUM.tab -> Triple(DrumHitBank.BPM, DrumHitBank.BASS_DRUM.label, "BD")
        DrumHitBank.SNARE_DRUM.tab -> Triple(DrumHitBank.BPM, DrumHitBank.SNARE_DRUM.label, "SN")
        DrumHitBank.COWBELL.tab -> Triple(DrumHitBank.BPM, DrumHitBank.COWBELL.label, "CB")
        DrumHitBank.HI_HAT.tab -> Triple(DrumHitBank.BPM, DrumHitBank.HI_HAT.label, "HH")
        DrumHitBank.HANDCLAP.tab -> Triple(DrumHitBank.BPM, DrumHitBank.HANDCLAP.label, "HC")
        ReggaeSkankSynth.TAB -> Triple(current.resolvedSkankGenre.suggestedBpm(), "SK_${current.resolvedSkankGenre.shortLabel}", "SK")
        SfxSynth.TAB -> Triple(current.resolvedSfxGenre.suggestedBpm(), "SFX_${current.resolvedSfxGenre.shortLabel}", "SFX")
        ArcadeSynth.TAB -> Triple(current.resolvedArcadeGenre.suggestedBpm(), "FX2_${current.resolvedArcadeGenre.shortLabel}", "ARC")
        GlitchSynth.TAB -> Triple(current.resolvedGlitchGenre.suggestedBpm(), "FX3_${current.resolvedGlitchGenre.shortLabel}", "GLT")
        12 -> Triple(current.resolvedMembraneGenre.suggestedBpm(), "PRC_${current.resolvedMembraneGenre.shortLabel}", "PRC")
        17 -> Triple(current.resolvedAfricanPercGenre.suggestedBpm(), "AFR_${current.resolvedAfricanPercGenre.shortLabel}", "AFR")
        18 -> Triple(current.resolvedAsianPercGenre.suggestedBpm(), "ASI_${current.resolvedAsianPercGenre.shortLabel}", "ASI")
        MalletBarSynth.TAB -> Triple(current.resolvedMalletGenre.suggestedBpm(), "MLT_${current.resolvedMalletGenre.shortLabel}", "MLT")
        VintageDrumSynth.TAB -> Triple(current.resolvedVintageDrumGenre.suggestedBpm(), "OLD_${current.resolvedVintageDrumGenre.shortLabel}", "OLD")
        20 -> Triple(current.activeBpm, "PADS_BANK${collectorBankIdx + 1}", "PADS")
        else -> Triple(current.resolvedDrumGenre.suggestedBpm(), "VA_${current.resolvedDrumGenre.shortLabel}", "VA")
    }
    val bpm = request.kit.usbTempo ?: current.kitBpmOverride ?: baseBpm

    var started = false
    _state.update { st ->
        started = false
        if (st.isExporting) st
        else {
            started = true
            st.copy(isExporting = true, statusMessage = "CONNECTING USB...", verifiedSdFolders = emptyMap())
        }
    }
    if (!started) {
        finishKitUsbExport(request, "EXPORT ALREADY RUNNING")
        return
    }
    viewModelScope.launch {
        val padTotal = request.kit.directSlots?.destinations?.size ?: pads.count { it.kitPad.pcm.isNotEmpty() }
        var verified = 0
        var resumed = 0
        val direct = current.exportTarget == UsbExportTarget.DIRECT_BANK
        var outcome = "INTERRUPTED"
        try {
            val result = runCatchingCancellable {
                persistKitForUsb(request.kit)
                val routeLog = request.kit.directSlots?.destinations?.entries
                    ?.sortedBy { it.key }
                    ?.map { (src, dst) -> "PAD ${src + 1} → $bankChar${dst + 1}" }
                    .orEmpty()
                _state.update { it.copy(hardwareInspectResults = emptyList(), usbJournal = listOf("PROJECT ${current.targetProject} • BANK $bankChar") + routeLog) }
                val startedAt = System.nanoTime()
                exporter.exportBank(
                    device = device,
                    projectNum1Based = current.targetProject,
                    targetBank = bankChar,
                    // Preserve pad numbers, source persistence and any simultaneous local ZIP.
                    pads = request.kit.directSlots?.let { selection ->
                        val mapped = MutableList(16) { KitPad(it, "---", ShortArray(0)) }
                        for ((src, dst) in selection.destinations) {
                            mapped[dst] = pads[src].kitPad.copy(padIndex = dst)
                        }
                        mapped
                    } ?: pads.map { it.kitPad },
                    mode = current.exportTarget,
                    padsOnly = request.kit.directSlots != null,
                    busFxMode = current.busFxMode,
                    is808Kit = (tab == 1 || tab == MalletBarSynth.TAB),
                    suggestedBpm = bpm,
                    genreTag = genreTag,
                    exportStereo = current.exportStereo,
                    onSdBankVerified = ::recordVerifiedSdFolder
                ) { cur, total, msg ->
                    if (direct && msg.startsWith("BANK $bankChar • RESUMED ")) resumed = cur.coerceIn(0, padTotal)
                    if (direct && msg.startsWith("BANK $bankChar • CONFIRMED ")) verified++
                    val remaining = (padTotal - resumed - verified).coerceAtLeast(0)
                    val elapsed = (System.nanoTime() - startedAt) / 1_000_000_000L
                    val estimate = if (verified > 0 && remaining > 0 && elapsed >= 2)
                        " • ~${elapsed * remaining / verified}s" else ""
                    _state.update { it.copy(statusMessage = "[$cur/$total] $msg$estimate",
                        usbJournal = (it.usbJournal + "+${elapsed}s $msg").takeLast(96)) }
                }.also {
                    if (direct) {
                        val pending = (padTotal - resumed - verified).coerceAtLeast(0)
                        val summary = "NEW $verified • VERIFIED BEFORE $resumed • UNCONFIRMED $pending"
                        _state.update { st -> st.copy(usbJournal = (st.usbJournal + summary).takeLast(96)) }
                    }
                }.getOrThrow()
            }

            _state.update {
                it.copy(
                    usbJournal = (it.usbJournal + (result.exceptionOrNull()?.message ?: if (result.isSuccess) "DONE" else "USB FAILED")).takeLast(96),
                    statusMessage = result.fold(
                        onSuccess = { request.kit.directSlots?.let { selected ->
                            "USB $bankChar • ${selected.destinations.size} PADS VERIFIED • SOURCE KEPT"
                        } ?: "OK: $kindTag BANK $bankChar ($bpm BPM) EXPORTED" },
                        onFailure = { err -> "ERR: ${err.message ?: "USB FAIL"}" }
                    )
                )
            }
            outcome = if (result.isSuccess) "OK" else "FAILED"
            finishKitUsbExport(request, result.exceptionOrNull()?.let { it.message ?: "TRANSFER FAILED" })
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            _state.update { it.copy(statusMessage = "USB INTERRUPTED • CHECK DESTINATION",
                usbJournal = (it.usbJournal + "INTERRUPTED").takeLast(96)) }
            throw cancelled
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                try {
                    if (direct) storage.recordUsbKit(current.targetProject, bankChar, outcome, verified, resumed, padTotal)
                } catch (_: Exception) {
                    _state.update { it.copy(usbJournal = (it.usbJournal + "HISTORY NOT SAVED").takeLast(96)) }
                } finally {
                    _state.update { it.copy(isExporting = false) }
                }
            }
        }
    }
}

