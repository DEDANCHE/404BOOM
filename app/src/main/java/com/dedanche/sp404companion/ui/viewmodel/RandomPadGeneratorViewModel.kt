package com.dedanche.sp404companion.ui.viewmodel

import android.app.Application
import android.hardware.usb.UsbDevice
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.core.storage.SavedUserKit
import com.dedanche.sp404companion.core.storage.VaultCoordinator
import com.dedanche.sp404companion.core.trxs.KitData
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.trxs.RolandUsbMidi
import com.dedanche.sp404companion.core.trxs.TrXsAudioPlayer
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.Sp404FxBus
import com.dedanche.sp404companion.core.usb.Sp404UsbBankExporter
import com.dedanche.sp404companion.core.usb.Sp404UsbMidiTrigger
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import com.dedanche.sp404companion.core.usb.UsbPowerMonitor
import com.dedanche.sp404companion.core.usb.WavBitFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.OutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

internal data class PendingKitFileExport(
    val state: GeneratorUiState,
    val bank: Char,
    val tab: Int,
    val collectorIndex: Int,
    val pads: List<PadSlotUi>,
    val usbExported: Boolean = false,
    val usbFailure: String? = null
) {
    val usbNote: String get() = usbFailure?.let { " | USB: $it" }.orEmpty()
}

internal data class PendingKitUsbExport(val kit: PendingKitFileExport, val exportFile: Boolean)

class RandomPadGeneratorViewModel(app: Application) : AndroidViewModel(app) {
    companion object {
        private const val MAX_HISTORY = 3
        internal val VALID_ENGINE_TABS = EngineTab.VALID_IDS
    }

    internal val exporter = Sp404UsbBankExporter(app)
    internal val storage = LocalKitStorage(app)
    internal val vaultStorage = PresetVaultStorage(app)
    internal val vaultMutationMutex = kotlinx.coroutines.sync.Mutex()
    internal val vaultCoordinator = VaultCoordinator(vaultStorage, vaultMutationMutex)
    internal val previewPlayer = PadPreviewPlayer(viewModelScope, app)
    private val sequencerDelegate = lazy {
        SequencerSession(getApplication<Application>(), viewModelScope, previewPlayer) { address ->
            _state.value.collectorBanks.getOrNull(address.bank)?.getOrNull(address.pad)?.kitPad
                ?.takeIf { it.pcm.isNotEmpty() }
        }
    }
    internal val sequencer: SequencerSession by sequencerDelegate
    val previewPeakBars: StateFlow<Int> = previewPlayer.peakBars
    val previewPerformance = previewPlayer.settings

    internal fun setPreviewForeground(value: Boolean) {
        if (!value) {
            previewPlayer.setForeground(false)
            if (_state.value.isGroovePlaying) stopGroove()
            trXsAudioPlayer.stop()
            if (sequencerDelegate.isInitialized()) {
                if (_state.value.isSequencerTab) sequencer.stop()
                sequencer.setMidiInputActive(false)
            }
        } else {
            previewPlayer.setForeground(true)
            if (sequencerDelegate.isInitialized() && _state.value.isSequencerTab) {
                sequencer.setMidiInputActive(true)
            }
        }
    }

    internal fun cancelPendingSafPickers(reason: String) {
        pendingBatchFileExport = null
        pendingKitPack = null
        pendingTrXsExportKit = null
        _state.update { it.copy(statusMessage = reason) }
    }

    private var seqUsbJob: Job? = null

    internal fun exportSeqBinToUsb(address: com.dedanche.sp404companion.core.seq.SeqAddress, allowOverwrite: Boolean = false) {
        if (seqUsbJob?.isActive == true || _state.value.isExporting) {
            sequencer.setStatus("USB TRANSFER ALREADY IN PROGRESS")
            return
        }
        val device = exporter.findSp404Device() ?: run {
            sequencer.setStatus("SP-404MKII NOT CONNECTED")
            return
        }
        if (!exporter.hasPermission(device)) {
            sequencer.setStatus("GRANT USB ACCESS IN [OPT] FIRST")
            return
        }
        val bytes = sequencer.exportPatternBinBytes(address) ?: return
        val projectNum = _state.value.targetProject
        if (!tryBeginExport("USB EXPORTING ${address.label} (PRJ $projectNum)…")) {
            sequencer.setStatus("USB TRANSFER ALREADY IN PROGRESS")
            return
        }
        sequencer.setUsbOccupiedSlot(null)
        sequencer.setStatus("USB EXPORTING ${address.label} (PRJ $projectNum)…")
        seqUsbJob = viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    exporter.exportPatternBin(device, projectNum, address.index, bytes, allowOverwrite)
                }
                res.onSuccess {
                    sequencer.setUsbOccupiedSlot(null)
                    sequencer.setStatus("USB BIN WRITTEN TO ${address.label} (PRJ $projectNum)")
                }.onFailure { err ->
                    if (!allowOverwrite && err.message?.contains("already occupied", ignoreCase = true) == true) {
                        sequencer.setUsbOccupiedSlot(address)
                    }
                    sequencer.setStatus(err.message ?: "USB BIN EXPORT FAILED")
                }
            } finally {
                withContext(kotlinx.coroutines.NonCancellable) {
                    _state.update { it.copy(isExporting = false) }
                }
            }
        }
    }

    internal fun importSeqBinFromUsb(address: com.dedanche.sp404companion.core.seq.SeqAddress, replace: Boolean) {
        if (seqUsbJob?.isActive == true || _state.value.isExporting) {
            sequencer.setStatus("USB TRANSFER ALREADY IN PROGRESS")
            return
        }
        if (!sequencer.canImportBinSlot(address, replace)) return
        val device = exporter.findSp404Device() ?: run {
            sequencer.setStatus("SP-404MKII NOT CONNECTED")
            return
        }
        if (!exporter.hasPermission(device)) {
            sequencer.setStatus("GRANT USB ACCESS IN [OPT] FIRST")
            return
        }
        val projectNum = _state.value.targetProject
        if (!tryBeginExport("USB READING ${address.label} (PRJ $projectNum)…")) {
            sequencer.setStatus("USB TRANSFER ALREADY IN PROGRESS")
            return
        }
        sequencer.setUsbOccupiedSlot(null)
        sequencer.setStatus("USB READING ${address.label} (PRJ $projectNum)…")
        seqUsbJob = viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    exporter.importPatternBin(device, projectNum, address.index, com.dedanche.sp404companion.core.seq.SeqPatternBin.MAX_BYTES)
                }
                res.onSuccess { bytes ->
                    sequencer.importBinBytesSuspend(address, bytes, replace)
                }.onFailure { err ->
                    sequencer.setStatus(err.message ?: "USB BIN IMPORT FAILED")
                }
            } finally {
                withContext(kotlinx.coroutines.NonCancellable) {
                    _state.update { it.copy(isExporting = false) }
                }
            }
        }
    }

    fun releasePreviewPad(padIndex: Int, tab: Int = _state.value.activeTab) {
        previewPlayer.noteOff(tab * 16 + padIndex)
    }
    internal val midiTrigger = Sp404UsbMidiTrigger(app, viewModelScope) { reason ->
        viewModelScope.launch { _state.update { it.copy(statusMessage = "ERR: MIDI CC $reason") } }
    }
    internal val powerMonitor = UsbPowerMonitor(app)

    internal var drumRollJob: Job? = null
    internal var sub808RollJob: Job? = null
    internal var fmRollJob: Job? = null
    internal var modalRollJob: Job? = null
    internal var chipRollJob: Job? = null
    internal var additiveRollJob: Job? = null
    internal var percRollJob: Job? = null
    internal var sfx2RollJob: Job? = null
    internal var cuicaRollJob: Job? = null
    internal var clavesGuiroRollJob: Job? = null
    internal var bassDrumRollJob: Job? = null
    internal var snareDrumRollJob: Job? = null
    internal var cowbellAgogoRollJob: Job? = null
    internal var hiHatRollJob: Job? = null
    internal var handclapRollJob: Job? = null
    internal var membraneRollJob: Job? = null
    internal var africanPercRollJob: Job? = null
    internal var asianPercRollJob: Job? = null
    internal var malletRollJob: Job? = null
    internal var vintageDrumRollJob: Job? = null
    internal var grooveJob: Job? = null
    internal var tweakJob: Job? = null
    internal var vaultLoadJob: Job? = null
    internal var shareImportJob: Job? = null
    internal var smpPullJob: Job? = null
    internal var collectorReloadJob: Job? = null
    internal var mixtapeBuildJob: Job? = null
    internal val batchQueueJobs = mutableMapOf<Char, Job>()
    internal var sampleImportJob: Job? = null
    internal var sampleChopJob: Job? = null
    internal val sampleChopLock = Mutex()
    @Volatile internal var startupRestoreJob: Job? = null
    @Volatile internal var deferredRestoreJob: Job? = null
    private val engineRestoreLock = Mutex()
    private val pendingEngineTabs = mutableSetOf<EngineTab>()
    private var savedEngineManifest: JSONObject? = null
    private var savedEngineTuning = KitTuning(36, MusicalScale.NATURAL_MINOR)
    internal var lastKitTab: Int = 0
    internal val padFlashJobs = mutableMapOf<Int, Job>()
    val trXsAudioPlayer = TrXsAudioPlayer(previewPlayer)
    val rolandUsbMidi = RolandUsbMidi(app.applicationContext)
    internal val tr6sPersistRequests = Channel<Unit>(Channel.CONFLATED)
    internal val tr8sPersistRequests = Channel<Unit>(Channel.CONFLATED)
    internal var tr6sWriterJob: Job? = null
    internal var tr8sWriterJob: Job? = null
    internal val tr6sUserTouched = java.util.concurrent.atomic.AtomicBoolean(false)
    internal val tr8sUserTouched = java.util.concurrent.atomic.AtomicBoolean(false)
    internal var trXsDspJob: Job? = null
    internal var trXsOpenJob: Job? = null
    internal var trXsSampleLoadJob: Job? = null
    internal var trXsFolderLoadJob: Job? = null
    internal var trXsShareJob: Job? = null
    internal var pendingTrXsExportKit: KitData? = null

    internal fun cancelRollForTab(tab: Int) {
        reshapeJob?.cancel()
        when (tab) {
            1 -> sub808RollJob?.cancel()
            2 -> fmRollJob?.cancel()
            3 -> modalRollJob?.cancel()
            4 -> chipRollJob?.cancel()
            5 -> additiveRollJob?.cancel()
            7 -> percRollJob?.cancel()
            21 -> sfx2RollJob?.cancel()
            CuicaBank.TAB -> cuicaRollJob?.cancel()
            ClavesGuiroBank.TAB -> clavesGuiroRollJob?.cancel()
            DrumHitBank.BASS_DRUM.tab -> bassDrumRollJob?.cancel()
            DrumHitBank.SNARE_DRUM.tab -> snareDrumRollJob?.cancel()
            DrumHitBank.COWBELL.tab -> cowbellAgogoRollJob?.cancel()
            DrumHitBank.HI_HAT.tab -> hiHatRollJob?.cancel()
            DrumHitBank.HANDCLAP.tab -> handclapRollJob?.cancel()
            12 -> membraneRollJob?.cancel()
            17 -> africanPercRollJob?.cancel()
            18 -> asianPercRollJob?.cancel()
            MalletBarSynth.TAB -> malletRollJob?.cancel()
            VintageDrumSynth.TAB -> vintageDrumRollJob?.cancel()
            else -> drumRollJob?.cancel()
        }
    }

    private fun isTuningRerollTab(tab: Int): Boolean =
        tab in VALID_ENGINE_TABS &&
            tab != 21 &&
            tab != CuicaBank.TAB &&
            tab != ClavesGuiroBank.TAB &&
            tab != VintageDrumSynth.TAB

    internal var tabRestoreWaitJob: Job? = null
    internal var reshapeJob: Job? = null
    private val _liveGrooveStep = MutableStateFlow(-1)
    val liveGrooveStep: StateFlow<Int> = _liveGrooveStep.asStateFlow()
    private val livePadActivity = List(16) { MutableStateFlow(false) }
    private val livePadActivityFlows = livePadActivity.map { it.asStateFlow() }
    internal fun livePadActivity(index: Int): StateFlow<Boolean> = livePadActivityFlows[index]
    private val _liveTriggerStatus = MutableStateFlow<Pair<String, String>?>(null)
    val liveTriggerStatus: StateFlow<Pair<String, String>?> = _liveTriggerStatus.asStateFlow()

    internal fun updateLiveGrooveStep(step: Int) {
        _liveGrooveStep.value = step
    }

    fun cancelPendingKitFileExport(reason: String) {
        pendingKitFileExport = null
        _state.update { it.copy(statusMessage = reason) }
    }

    internal val drumHistory = EngineHistory<KitFlavor>(MAX_HISTORY)
    internal val sub808History = EngineHistory<Sub808Genre>(MAX_HISTORY)
    internal val fmHistory = EngineHistory<FmDrumGenre>(MAX_HISTORY)
    internal val modalHistory = EngineHistory<ModalDrumGenre>(MAX_HISTORY)
    internal val chipHistory = EngineHistory<ChipDrumGenre>(MAX_HISTORY)
    internal val additiveHistory = EngineHistory<AdditiveDrumGenre>(MAX_HISTORY)
    internal val percHistory = EngineHistory<HandPercGenre>(MAX_HISTORY)
    internal val sfx2History = EngineHistory<Sfx2Genre>(MAX_HISTORY)
    internal val cuicaHistory = EngineHistory<Unit>(MAX_HISTORY)
    internal val clavesGuiroHistory = EngineHistory<Unit>(MAX_HISTORY)
    internal val bassDrumHistory = EngineHistory<Unit>(MAX_HISTORY)
    internal val snareDrumHistory = EngineHistory<Unit>(MAX_HISTORY)
    internal val cowbellAgogoHistory = EngineHistory<Unit>(MAX_HISTORY)
    internal val hiHatHistory = EngineHistory<Unit>(MAX_HISTORY)
    internal val handclapHistory = EngineHistory<Unit>(MAX_HISTORY)
    internal val membraneHistory = EngineHistory<MembraneDrumGenre>(MAX_HISTORY)
    internal val africanPercHistory = EngineHistory<AfricanPercGenre>(MAX_HISTORY)
    internal val asianPercHistory = EngineHistory<AsianPercGenre>(MAX_HISTORY)
    internal val malletHistory = EngineHistory<MalletGenre>(MAX_HISTORY)
    internal val vintageDrumHistory = EngineHistory<VintageDrumGenre>(MAX_HISTORY)

    internal data class UsbPermissionRequest(
        val device: UsbDevice,
        val token: String,
        val exportBank: Char?,
        val isBatch: Boolean,
        val scanBank: Char?,
        val requestedAtMs: Long = System.currentTimeMillis()
    )
    internal var blendJob: Job? = null

    internal var pendingUsbPermission: UsbPermissionRequest? = null

    internal var pendingKitUsbExport: PendingKitUsbExport? = null
    internal var pendingKitFileExport: PendingKitFileExport? = null
    internal var pendingBatchFileExport: GeneratorUiState? = null
    internal var pendingKitPack: GeneratorUiState? = null
    internal val kitFilePickerRequests = Channel<Boolean>(Channel.CONFLATED)
    val kitFilePicker = kitFilePickerRequests.receiveAsFlow()

    internal fun isPadGridTab(tab: Int): Boolean = tab in VALID_ENGINE_TABS || tab == 20

    internal val _state = MutableStateFlow(GeneratorUiState())
    val state: StateFlow<GeneratorUiState> = _state.asStateFlow()
    internal val sessionPersistence = SessionPersistenceCoordinator(
        storage = storage,
        saveRequest = { _state.value.toKitSaveRequest() },
        startupRestore = { startupRestoreJob },
        deferredRestore = { deferredRestoreJob }
    )
    internal val sessionIoScope get() = sessionPersistence.ioScope
    internal val sessionClosing get() = sessionPersistence.closing
    internal val sessionWriter get() = sessionPersistence.writer
    internal val persistenceLock get() = sessionPersistence.lock
    val sessionSaveFailed = sessionPersistence.saveFailed
    val sessionRecoveryArchived = sessionPersistence.recoveryArchived

    val availableDrumGenres: List<KitFlavor> = CuratedGenreSets.va808 + CuratedGenreSets.va909
    val available808Genres: List<Sub808Genre> = listOf(Sub808Genre.ANY) + CuratedGenreSets.sub808
    val availableFmGenres: List<FmDrumGenre> = listOf(FmDrumGenre.ANY) + CuratedGenreSets.fm
    val availableModalGenres: List<ModalDrumGenre> = listOf(ModalDrumGenre.ANY) + CuratedGenreSets.modal
    val availableChipGenres: List<ChipDrumGenre> = ChipDrumGenre.entries.toList()
    val availableAdditiveGenres: List<AdditiveDrumGenre> = listOf(AdditiveDrumGenre.ANY) + CuratedGenreSets.additive
    val availablePercGenres: List<HandPercGenre> = HandPercGenre.entries.toList()
    val availableSfx2Genres: List<Sfx2Genre> = Sfx2Genre.entries.toList()
    val availableMembraneGenres: List<MembraneDrumGenre> = MembraneDrumGenre.entries.toList()
    val availableAfricanPercGenres: List<AfricanPercGenre> = AfricanPercGenre.entries.toList()
    val availableAsianPercGenres: List<AsianPercGenre> = AsianPercGenre.entries.toList()
    val availableMalletGenres: List<MalletGenre> = MalletGenre.entries.toList()

    init {
        viewModelScope.launch {
            powerMonitor.isPowerDrainWarningActive.collect { warn ->
                _state.update { it.copy(powerDrainWarning = warn) }
            }
        }
        viewModelScope.launch {
            state.map { current ->
                when (current.activeTab) {
                    2 -> current.fmPads
                    MalletBarSynth.TAB -> current.malletPads
                    VintageDrumSynth.TAB -> current.vintageDrumPads
                    else -> null
                }
            }
                .distinctUntilChanged { previous, next -> previous === next }
                .collect { pads -> previewPlayer.prepareKit(pads.orEmpty().map { it.kitPad }) }
        }
        refreshUsbStatus()
        startTrXsAutosaveWritersImpl()
        loadTrXsAutosavesImpl()
        startupRestoreJob = sessionIoScope.launch {
            sessionPersistence.previousWriter?.join()
            val startupPair = sessionPersistence.loadStartupSnapshot()
            sessionPersistence.refreshRecoveryArchived()
            if (startupPair != null) {
                val (restored, stateJson) = startupPair
                val resDrum = restored.resolvedDrumGenre ?: (if (restored.selectedDrumGenre == KitFlavor.RANDOM) KitFlavor.TR808_TRAP_DRILL else restored.selectedDrumGenre)
                val res808 = restored.resolved808Genre ?: (if (restored.selected808Genre == Sub808Genre.ANY) Sub808Genre.TRAP_DRILL else restored.selected808Genre)
                val resFm = restored.resolvedFmGenre ?: (if (restored.selectedFmGenre == FmDrumGenre.ANY) FmDrumGenre.DIGITONE_CLUB else restored.selectedFmGenre)
                val resModal = restored.resolvedModalGenre ?: (if (restored.selectedModalGenre == ModalDrumGenre.ANY) ModalDrumGenre.AMAPIANO_LOG else restored.selectedModalGenre)
                val resChip = restored.resolvedChipGenre ?: (if (restored.selectedChipGenre == ChipDrumGenre.ANY) ChipDrumGenre.GAMEBOY_DMG else restored.selectedChipGenre)
                val resAdditive = restored.resolvedAdditiveGenre ?: (if (restored.selectedAdditiveGenre == AdditiveDrumGenre.ANY) AdditiveDrumGenre.CRYSTAL_GLASS else restored.selectedAdditiveGenre)
                val resPerc = restored.resolvedPercGenre ?: (if (restored.selectedPercGenre == HandPercGenre.ANY) HandPercGenre.SALSA_CUBANA else restored.selectedPercGenre)
                val resSfx2 = restored.resolvedSfx2Genre ?: (if (restored.selectedSfx2Genre == Sfx2Genre.ANY) Sfx2Genre.CLASSIC_FX else restored.selectedSfx2Genre)
                val resMembrane = restored.resolvedMembraneGenre ?: (if (restored.selectedMembraneGenre == MembraneDrumGenre.ANY) MembraneDrumGenre.TAIKO_CINEMA else restored.selectedMembraneGenre)
                val resAfricanPerc = restored.resolvedAfricanPercGenre ?: (if (restored.selectedAfricanPercGenre == AfricanPercGenre.ANY) AfricanPercGenre.WEST_AFRICAN_MANDE else restored.selectedAfricanPercGenre)
                val resAsianPerc = restored.resolvedAsianPercGenre ?: (if (restored.selectedAsianPercGenre == AsianPercGenre.ANY) AsianPercGenre.TAIKO_MATSURI else restored.selectedAsianPercGenre)
                val resMallet = restored.resolvedMalletGenre ?: (if (restored.selectedMalletGenre == MalletGenre.ANY) MalletGenre.CONCERT_MARIMBA else restored.selectedMalletGenre)
                val resVintage = restored.resolvedVintageDrumGenre ?: (if (restored.selectedVintageDrumGenre == VintageDrumGenre.ANY) VintageDrumGenre.DMX_SAMPLES else restored.selectedVintageDrumGenre)

                withContext(Dispatchers.Main.immediate) {
                    pendingEngineTabs += EngineTab.entries.filter {
                        it != EngineTab.VA && (stateJson.optJSONArray(it.storageKey)?.length() ?: 0) > 0
                    }
                    savedEngineManifest = stateJson.takeIf { pendingEngineTabs.isNotEmpty() }
                    savedEngineTuning = KitTuning(restored.rootNote, restored.selectedScale)
                }

                val restoredDrumPads = restored.drumPads.toPadSlotsUi()
                if (restoredDrumPads.size == 16) drumHistory.push(restored.drumSeedHex, resDrum, restoredDrumPads, restored.rootNote, restored.selectedScale)

                _state.update {
                    it.copy(
                        selectedDrumGenre = restored.selectedDrumGenre,
                        resolvedDrumGenre = resDrum,
                        drumSeedHex = restored.drumSeedHex,
                        drumPads = restoredDrumPads,
                        selected808Genre = restored.selected808Genre,
                        resolved808Genre = res808,
                        sub808SeedHex = restored.sub808SeedHex,
                        selectedFmGenre = restored.selectedFmGenre,
                        resolvedFmGenre = resFm,
                        fmSeedHex = restored.fmSeedHex,
                        selectedModalGenre = restored.selectedModalGenre,
                        resolvedModalGenre = resModal,
                        modalSeedHex = restored.modalSeedHex,
                        selectedChipGenre = restored.selectedChipGenre,
                        resolvedChipGenre = resChip,
                        chipSeedHex = restored.chipSeedHex,
                        selectedAdditiveGenre = restored.selectedAdditiveGenre,
                        resolvedAdditiveGenre = resAdditive,
                        additiveSeedHex = restored.additiveSeedHex,
                        selectedPercGenre = restored.selectedPercGenre,
                        resolvedPercGenre = resPerc,
                        percSeedHex = restored.percSeedHex,
                        selectedSfx2Genre = restored.selectedSfx2Genre,
                        resolvedSfx2Genre = resSfx2,
                        sfx2SeedHex = restored.sfx2SeedHex,
                        cuicaSeedHex = restored.cuicaSeedHex,
                        clavesGuiroSeedHex = restored.clavesGuiroSeedHex,
                        bassDrumSeedHex = restored.bassDrumSeedHex,
                        snareDrumSeedHex = restored.snareDrumSeedHex,
                        cowbellAgogoSeedHex = restored.cowbellAgogoSeedHex,
                        hiHatSeedHex = restored.hiHatSeedHex,
                        handclapSeedHex = restored.handclapSeedHex,
                        selectedMembraneGenre = restored.selectedMembraneGenre,
                        resolvedMembraneGenre = resMembrane,
                        membraneSeedHex = restored.membraneSeedHex,
                        selectedAfricanPercGenre = restored.selectedAfricanPercGenre,
                        resolvedAfricanPercGenre = resAfricanPerc,
                        africanPercSeedHex = restored.africanPercSeedHex,
                        selectedAsianPercGenre = restored.selectedAsianPercGenre,
                        resolvedAsianPercGenre = resAsianPerc,
                        asianPercSeedHex = restored.asianPercSeedHex,
                        selectedMalletGenre = restored.selectedMalletGenre,
                        resolvedMalletGenre = resMallet,
                        malletSeedHex = restored.malletSeedHex,
                        selectedVintageDrumGenre = restored.selectedVintageDrumGenre,
                        resolvedVintageDrumGenre = resVintage,
                        vintageDrumSeedHex = restored.vintageDrumSeedHex,
                        selectedScale = restored.selectedScale,
                        groovePreset = restored.groovePreset,
                        grooveBpmOverride = restored.grooveBpmOverride,
                        grooveSwingOverride = restored.grooveSwingOverride,
                        customGrooveSteps = restored.customGrooveSteps,
                        rootNote = restored.rootNote,
                        kitTuning = restored.kitTuning,
                        exportTarget = restored.exportTarget,
                        exportAsZip = restored.exportAsZip,
                        exportStereo = restored.exportStereo,
                        exportUsb404Banks = restored.exportUsb404Banks,
                        lastExportBank = restored.lastExportBank,
                        exportWavFormats = restored.exportWavFormats,
                        busFxMode = restored.busFxMode,
                        midiLiveTarget = restored.midiLiveTarget,
                        tailLimitMode = restored.tailLimitMode,
                        dynamicsMode = restored.dynamicsMode,
                        masterColorMode = restored.masterColorMode,
                        orientationMode = runCatching { ScreenOrientationMode.valueOf(restored.orientationModeName) }
                            .getOrDefault(ScreenOrientationMode.AUTO),
                        targetProject = restored.targetProject,
                        keepLocksOnGenreChange = restored.keepLocksOnGenreChange,
                        autoRollOnGenreChange = restored.autoRollOnGenreChange,
                        asciiTheme = runCatching { AsciiTheme.valueOf(restored.asciiThemeName) }
                            .getOrDefault(AsciiTheme.PRISM),
                        hapticsEnabled = restored.hapticsEnabled,
                        statusMessage = if (restored.drumPads.size == 16) {
                            "RESTORED VA: ${restored.selectedDrumGenre.shortLabel.uppercase()} #${restored.drumSeedHex}"
                        } else {
                            "READY"
                        }
                    )
                }
                deferredRestoreJob = sessionIoScope.launch {
                    val def = sessionPersistence.loadDeferredSnapshot(stateJson)
                    withContext(Dispatchers.Main.immediate) {
                        _state.update { st ->
                            val restoredBanks = def.collectorBanks.map { it.toPadSlotsUi() }
                            val hasLocalEdits = st.collectorBanks.any { bank -> bank.any { !it.isFreeCollectorSlot() } }
                            val hasStoredPads = restoredBanks.any { bank -> bank.any { !it.isFreeCollectorSlot() } }
                            val addedBeforeLocal = if (hasLocalEdits && hasStoredPads) restoredBanks.size else 0
                            val mergedCollectorBanks = when {
                                !hasLocalEdits -> restoredBanks
                                addedBeforeLocal > 0 -> restoredBanks + st.collectorBanks
                                else -> st.collectorBanks
                            }
                            val mergedCollectorIdx = (if (hasLocalEdits) st.activeCollectorBankIndex + addedBeforeLocal
                                else def.activeCollectorBankIndex).coerceIn(0, mergedCollectorBanks.lastIndex)
                            val localQueue = if (addedBeforeLocal == 0) st.batchQueue else st.batchQueue.mapValues { (_, entry) ->
                                entry.copy(sourceCollectorBankIndex = entry.sourceCollectorBankIndex?.plus(addedBeforeLocal))
                            }
                            st.copy(
                                collectorBanks = mergedCollectorBanks,
                                activeCollectorBankIndex = mergedCollectorIdx,
                                batchQueue = (def.batchQueue + localQueue).toSortedMap(),
                                batchExportId = st.batchExportId ?: def.batchExportId,
                                statusMessage = if (def.unreadableBatchCount > 0) {
                                    "ERR: ${def.unreadableBatchCount} QUEUED BANKS UNREADABLE. FILES RETAINED."
                                } else st.statusMessage
                            )
                        }
                    }
                }
            }
            withContext(Dispatchers.Main.immediate) {
                if (!sessionClosing.isCompleted) {
                    if (startupPair?.first?.midiLiveTarget?.let { it != UsbMidiLiveTarget.OFF } == true) {
                        midiTrigger.ensureConnected()
                    }
                    rollIfMissingForTab(0)
                }
            }
            viewModelScope.launch(Dispatchers.IO) {
                vaultCoordinator.refreshKits { kits ->
                    _state.update { it.copy(savedKits = kits) }
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) { exporter.recoverLocalZipExports() }
    }

    internal suspend fun <T> publishLocalZip(uri: Uri, render: (OutputStream) -> T): T {
        return try {
            exporter.publishLocalZip(uri, render)
        } finally {
            viewModelScope.launch(Dispatchers.IO) { exporter.recoverLocalZipExports() }
        }
    }

    val unverifiedZipCount get() = exporter.unverifiedZipCount

    fun dismissUnverifiedZipWarning() {
        viewModelScope.launch(Dispatchers.IO) {
            if (!exporter.dismissUnverifiedZipWarning()) {
                _state.update { it.copy(statusMessage = "ERR: CANNOT CLEAR ZIP WARNING") }
            }
        }
    }

    internal fun persistAsync() {
        sessionPersistence.requestPersist()
    }

    internal fun launchRender(block: suspend CoroutineScope.() -> Unit): Job =
        viewModelScope.launch(Dispatchers.Default) {
            try {
                block()
            } catch (_: OfflineAllocationLimitException) {
                ensureActive()
                _state.update { it.copy(statusMessage = "ERR: NOT ENOUGH MEMORY FOR THIS AUDIO OPERATION") }
            }
        }

    fun setTab(tabIndex: Int) {
        val requested = tabIndex.coerceIn(0, EngineTab.MAX_TAB_ID)
        val next = if (requested in VALID_ENGINE_TABS ||
            requested == EngineTab.OPTIONS_TAB_ID ||
            requested == EngineTab.COLLECTOR_TAB_ID ||
            requested == EngineTab.TR_XS_TAB_ID ||
            requested == EngineTab.SEQUENCER_TAB_ID
        ) requested else 0
        val needsCollector = next == EngineTab.COLLECTOR_TAB_ID || next == EngineTab.SEQUENCER_TAB_ID
        val engine = EngineTab.fromTabId(next)
        tabRestoreWaitJob?.cancel()
        val previousTab = _state.value.activeTab
        val needsEngine = engine != null && engine in pendingEngineTabs && _state.value.padsForTab(next).isEmpty()
        if (startupRestoreJob?.isActive == true || needsEngine ||
            (needsCollector && deferredRestoreJob?.isActive == true)
        ) {
            if (needsEngine) _state.update { it.copy(statusMessage = "LOADING ${engine?.tag}...") }
            tabRestoreWaitJob = viewModelScope.launch {
                startupRestoreJob?.join()
                if (needsCollector) deferredRestoreJob?.join()
                if (engine != null) restoreEngineTab(engine)
                if (_state.value.activeTab == previousTab) activateTab(next)
            }
        } else {
            activateTab(next)
        }
    }

    private var tabBeforeSequencer: Int? = null

    private fun activateTab(next: Int) {
        val previous = _state.value.activeTab
        val openingSequencer = next == EngineTab.SEQUENCER_TAB_ID
        val leavingSequencer = previous == EngineTab.SEQUENCER_TAB_ID && !openingSequencer
        val keepGroove = openingSequencer || (leavingSequencer && next == tabBeforeSequencer)
        if (openingSequencer && previous != next) tabBeforeSequencer = previous
        if (leavingSequencer) tabBeforeSequencer = null
        if (leavingSequencer) {
            sequencer.stop()
            previewPlayer.setSequencePanelOpen(false)
        } else if (openingSequencer && previous != next) {
            previewPlayer.setSequencePanelOpen(true)
        }
        viewModelScope.launch(Dispatchers.IO) { refreshUsbStatus() }
        if (next in VALID_ENGINE_TABS) {
            lastKitTab = next
        }
        if (previous == EngineTab.TR_XS_TAB_ID && next != EngineTab.TR_XS_TAB_ID) {
            trXsAudioPlayer.stop()
        }
        if (!isPadGridTab(next)) {
            stopGroove()
        }
        _state.update { current ->
            val msg = when (next) {
                0 -> "VA: ${current.resolvedDrumGenre.shortLabel.uppercase()} #${current.drumSeedHex}"
                1 -> "808: ${current.resolved808Genre.shortLabel.uppercase()} #${current.sub808SeedHex}"
                2 -> "FM: ${current.resolvedFmGenre.shortLabel.uppercase()} #${current.fmSeedHex}"
                3 -> "MDL: ${current.resolvedModalGenre.shortLabel.uppercase()} #${current.modalSeedHex}"
                4 -> "CHP: ${current.resolvedChipGenre.shortLabel.uppercase()} #${current.chipSeedHex}"
                5 -> "ADD: ${current.resolvedAdditiveGenre.shortLabel.uppercase()} #${current.additiveSeedHex}"
                7 -> "LAT: ${current.resolvedPercGenre.shortLabel.uppercase()} #${current.percSeedHex}"
                21 -> if (current.sfx2Pads.size != 16) "ROLLING SFX..." else "SFX: ${current.resolvedSfx2Genre.shortLabel.uppercase()} #${current.sfx2SeedHex}"
                CuicaBank.TAB -> if (current.cuicaPads.size != 16) "ROLLING CUI..." else "CUI: #${current.cuicaSeedHex}"
                ClavesGuiroBank.TAB -> if (current.clavesGuiroPads.size != 16) "ROLLING CLG..." else "CLG: #${current.clavesGuiroSeedHex}"
                DrumHitBank.BASS_DRUM.tab -> if (current.bassDrumPads.size != 16) "ROLLING BD..." else "BD: #${current.bassDrumSeedHex}"
                DrumHitBank.SNARE_DRUM.tab -> if (current.snareDrumPads.size != 16) "ROLLING SN..." else "SN: #${current.snareDrumSeedHex}"
                DrumHitBank.COWBELL.tab -> if (current.cowbellAgogoPads.size != 16) "ROLLING CB..." else "CB: #${current.cowbellAgogoSeedHex}"
                DrumHitBank.HI_HAT.tab -> if (current.hiHatPads.size != 16) "ROLLING HH..." else "HH: #${current.hiHatSeedHex}"
                DrumHitBank.HANDCLAP.tab -> if (current.handclapPads.size != 16) "ROLLING HC..." else "HC: #${current.handclapSeedHex}"
                12 -> "PRC: ${current.resolvedMembraneGenre.shortLabel.uppercase()} #${current.membraneSeedHex}"
                17 -> "AFR: ${current.resolvedAfricanPercGenre.shortLabel.uppercase()} #${current.africanPercSeedHex}"
                18 -> "ASI: ${current.resolvedAsianPercGenre.shortLabel.uppercase()} #${current.asianPercSeedHex}"
                MalletBarSynth.TAB -> if (current.malletPads.size != 16) "ROLLING MLT..." else "MLT: ${current.resolvedMalletGenre.shortLabel.uppercase()} #${current.malletSeedHex}"
                VintageDrumSynth.TAB -> if (current.vintageDrumPads.size != 16) "ROLLING OLD..." else "OLD: ${current.resolvedVintageDrumGenre.shortLabel.uppercase()} #${current.vintageDrumSeedHex}"
                20 -> {
                    val b = current.activeCollectorBankIndex + 1
                    val filled = current.currentCollectorBank.count { !it.isEmptyCollectorSlot() }
                    when {
                        current.currentCollectorBank.any { it.collectorMemoryDeferred } -> "PADS ON DISK. FREE UP [PADS] SPACE TO LOAD THEM."
                        current.currentCollectorBank.any { it.collectorRecovery != null } -> "ERR: [PADS] BANK $b HAS UNREADABLE AUDIO. FILES RETAINED."
                        else -> "PADS: BANK $b/${current.collectorBanks.size} ($filled/16)"
                    }
                }
                EngineTab.TR_XS_TAB_ID -> {
                    val kit = current.activeTrXsKit
                    "TR-Xs: ${kit.machine.displayName} '${kit.name}' (${kit.userSampleCount}/${kit.padCount})"
                }
                EngineTab.SEQUENCER_TAB_ID -> "SEQ"
                else -> current.statusMessage
            }
            livePadActivity.forEach { it.value = false }
            _liveTriggerStatus.value = null
            current.copy(
                activeTab = next,
                grooveBpmOverride = current.grooveBpmOverride.takeIf { keepGroove },
                customGrooveSteps = current.customGrooveSteps.takeIf { keepGroove },
                statusMessage = msg
            )
        }
        if (!openingSequencer) rollIfMissingForTab(next)
    }

    private suspend fun restoreEngineTab(tab: EngineTab) = engineRestoreLock.withLock {
        if (tab !in pendingEngineTabs) return@withLock
        val manifest = checkNotNull(savedEngineManifest)
        var migratedCowbells = false
        if (_state.value.padsForTab(tab.tabId).isEmpty()) {
            val savedPads = withContext(Dispatchers.IO) { storage.loadEnginePads(manifest, tab.tabId) }.toPadSlotsUi()
            val replacedIndices = if (tab == EngineTab.CB && savedPads.size == 16) {
                savedPads.filterNot { DrumHitBank.COWBELL.acceptsAt(it.index, it.kitPad) }.map { it.index }.toSet()
            } else emptySet()
            val pads = if (replacedIndices.isEmpty()) savedPads else withContext(Dispatchers.Default) {
                val current = _state.value
                val tuning = current.kitTuning[tab.tabId] ?: savedEngineTuning
                val seed = current.cowbellAgogoSeedHex.toIntOrNull(16) ?: 0x0404
                val raw = DrumHitBank.COWBELL.generate(tuning.rootNote, tuning.scale, Random(seed)) { ensureActive() }
                val replacements = KitShaper.shapeKit(
                    raw, current.dynamicsMode, current.tailLimitMode, seed, current.masterColorMode, replacedIndices
                ) { ensureActive() }
                savedPads.map { slot ->
                    if (slot.index in replacedIndices) slot.copy(kitPad = replacements[slot.index]) else slot
                }
            }
            if (pads.size == 16 && _state.value.padsForTab(tab.tabId).isEmpty()) {
                installRestoredEngine(tab, pads)
                migratedCowbells = replacedIndices.isNotEmpty()
            }
        }
        pendingEngineTabs.remove(tab)
        if (pendingEngineTabs.isEmpty()) savedEngineManifest = null
        if (migratedCowbells) persistAsync()
    }

    private val pendingUnlockAllTabs = mutableSetOf<EngineTab>()

    private fun installRestoredEngine(tab: EngineTab, rawPads: List<PadSlotUi>) {
        val pads = if (pendingUnlockAllTabs.remove(tab)) rawPads.map { it.copy(isLocked = false) } else rawPads
        val current = _state.value
        val tuning = current.kitTuning[tab.tabId] ?: savedEngineTuning
        fun <G> install(
            history: EngineHistory<G>, seed: String, genre: G,
            applyPads: (GeneratorUiState) -> GeneratorUiState
        ) {
            history.push(seed, genre, pads, tuning.rootNote, tuning.scale)
            _state.update(applyPads)
        }
        when (tab) {
            EngineTab.SUB808 -> install(sub808History, current.sub808SeedHex, current.resolved808Genre) { it.copy(sub808Pads = pads) }
            EngineTab.FM -> install(fmHistory, current.fmSeedHex, current.resolvedFmGenre) { it.copy(fmPads = pads) }
            EngineTab.MDL -> install(modalHistory, current.modalSeedHex, current.resolvedModalGenre) { it.copy(modalPads = pads) }
            EngineTab.CHP -> install(chipHistory, current.chipSeedHex, current.resolvedChipGenre) { it.copy(chipPads = pads) }
            EngineTab.ADD -> install(additiveHistory, current.additiveSeedHex, current.resolvedAdditiveGenre) { it.copy(additivePads = pads) }
            EngineTab.LAT -> install(percHistory, current.percSeedHex, current.resolvedPercGenre) { it.copy(percPads = pads) }
            EngineTab.SFX -> install(sfx2History, current.sfx2SeedHex, current.resolvedSfx2Genre) { it.copy(sfx2Pads = pads) }
            EngineTab.CUI -> install(cuicaHistory, current.cuicaSeedHex, Unit) { it.copy(cuicaPads = pads) }
            EngineTab.CLG -> install(clavesGuiroHistory, current.clavesGuiroSeedHex, Unit) { it.copy(clavesGuiroPads = pads) }
            EngineTab.BD -> install(bassDrumHistory, current.bassDrumSeedHex, Unit) { it.copy(bassDrumPads = pads) }
            EngineTab.SN -> install(snareDrumHistory, current.snareDrumSeedHex, Unit) { it.copy(snareDrumPads = pads) }
            EngineTab.CB -> install(cowbellAgogoHistory, current.cowbellAgogoSeedHex, Unit) { it.copy(cowbellAgogoPads = pads) }
            EngineTab.HH -> install(hiHatHistory, current.hiHatSeedHex, Unit) { it.copy(hiHatPads = pads) }
            EngineTab.HC -> install(handclapHistory, current.handclapSeedHex, Unit) { it.copy(handclapPads = pads) }
            EngineTab.PRC -> install(membraneHistory, current.membraneSeedHex, current.resolvedMembraneGenre) { it.copy(membranePads = pads) }
            EngineTab.AFR -> install(africanPercHistory, current.africanPercSeedHex, current.resolvedAfricanPercGenre) { it.copy(africanPercPads = pads) }
            EngineTab.ASI -> install(asianPercHistory, current.asianPercSeedHex, current.resolvedAsianPercGenre) { it.copy(asianPercPads = pads) }
            EngineTab.MLT -> install(malletHistory, current.malletSeedHex, current.resolvedMalletGenre) { it.copy(malletPads = pads) }
            EngineTab.OLD -> install(vintageDrumHistory, current.vintageDrumSeedHex, current.resolvedVintageDrumGenre) { it.copy(vintageDrumPads = pads) }
            EngineTab.VA -> error("VA is restored at startup")
        }
    }

    private fun rollIfMissingForTab(tab: Int) {
        val st = _state.value
        if (storage.isBankAwaitingRecovery(tab) && (st.activeTab != tab || st.activePads.isEmpty())) {
            if (st.activeTab == tab) {
                _state.update { it.copy(statusMessage = "ERR: BANK AUDIO UNREADABLE. SAVED FILES RETAINED.") }
            }
            return
        }
        when (tab) {
            0 -> if (st.drumPads.size != 16) rollDrumKit(initial = true)
            1 -> if (st.sub808Pads.size != 16) roll808Kit(initial = true)
            2 -> if (st.fmPads.size != 16) rollFmKit(initial = true)
            3 -> if (st.modalPads.size != 16) rollModalKit(initial = true)
            4 -> if (st.chipPads.size != 16) rollChipKit(initial = true)
            5 -> if (st.additivePads.size != 16) rollAdditiveKit(initial = true)
            7 -> if (st.percPads.size != 16) rollPercKit(initial = true)
            21 -> if (st.sfx2Pads.size != 16) rollSfx2Kit(initial = true)
            CuicaBank.TAB -> if (st.cuicaPads.size != 16) rollCuicaKit(initial = true)
            ClavesGuiroBank.TAB -> if (st.clavesGuiroPads.size != 16) rollClavesGuiroKit(initial = true)
            DrumHitBank.BASS_DRUM.tab -> if (st.bassDrumPads.size != 16) rollBassDrumKit(initial = true)
            DrumHitBank.SNARE_DRUM.tab -> if (st.snareDrumPads.size != 16) rollSnareDrumKit(initial = true)
            DrumHitBank.COWBELL.tab -> if (st.cowbellAgogoPads.size != 16) rollCowbellAgogoKit(initial = true)
            DrumHitBank.HI_HAT.tab -> if (st.hiHatPads.size != 16) rollHiHatKit(initial = true)
            DrumHitBank.HANDCLAP.tab -> if (st.handclapPads.size != 16) rollHandclapKit(initial = true)
            12 -> if (st.membranePads.size != 16) rollMembraneKit(initial = true)
            17 -> if (st.africanPercPads.size != 16) rollAfricanPercKit(initial = true)
            18 -> if (st.asianPercPads.size != 16) rollAsianPercKit(initial = true)
            MalletBarSynth.TAB -> if (st.malletPads.size != 16) rollMalletKit(initial = true)
            VintageDrumSynth.TAB -> if (st.vintageDrumPads.size != 16) rollVintageDrumKit(initial = true)
        }
    }


    fun selectDrumGenre(genre: KitFlavor) {
        cancelRollForTab(0)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.drumPads else current.drumPads.map { it.copy(isLocked = false) }
            current.copy(selectedDrumGenre = genre, drumPads = updatedPads, grooveBpmOverride = null, statusMessage = "VA GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollDrumKit() else persistAsync()
    }

    fun select808Genre(genre: Sub808Genre) {
        cancelRollForTab(1)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.sub808Pads else current.sub808Pads.map { it.copy(isLocked = false) }
            current.copy(selected808Genre = genre, sub808Pads = updatedPads, grooveBpmOverride = null, statusMessage = "808 GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) roll808Kit() else persistAsync()
    }

    fun selectFmGenre(genre: FmDrumGenre) {
        cancelRollForTab(2)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.fmPads else current.fmPads.map { it.copy(isLocked = false) }
            current.copy(selectedFmGenre = genre, fmPads = updatedPads, grooveBpmOverride = null, statusMessage = "FM GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollFmKit() else persistAsync()
    }

    fun selectModalGenre(genre: ModalDrumGenre) {
        cancelRollForTab(3)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.modalPads else current.modalPads.map { it.copy(isLocked = false) }
            current.copy(selectedModalGenre = genre, modalPads = updatedPads, grooveBpmOverride = null, statusMessage = "MDL GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollModalKit() else persistAsync()
    }

    fun selectChipGenre(genre: ChipDrumGenre) {
        cancelRollForTab(4)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.chipPads else current.chipPads.map { it.copy(isLocked = false) }
            current.copy(selectedChipGenre = genre, chipPads = updatedPads, grooveBpmOverride = null, statusMessage = "CHP GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollChipKit() else persistAsync()
    }

    fun selectAdditiveGenre(genre: AdditiveDrumGenre) {
        cancelRollForTab(5)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.additivePads else current.additivePads.map { it.copy(isLocked = false) }
            current.copy(selectedAdditiveGenre = genre, additivePads = updatedPads, grooveBpmOverride = null, statusMessage = "ADD GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollAdditiveKit() else persistAsync()
    }

    fun selectPercGenre(genre: HandPercGenre) {
        cancelRollForTab(7)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.percPads else current.percPads.map { it.copy(isLocked = false) }
            current.copy(selectedPercGenre = genre, percPads = updatedPads, grooveBpmOverride = null, statusMessage = "LAT GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollPercKit() else persistAsync()
    }


    fun selectSfx2Genre(genre: Sfx2Genre) {
        cancelRollForTab(21)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.sfx2Pads else current.sfx2Pads.map { it.copy(isLocked = false) }
            current.copy(selectedSfx2Genre = genre, sfx2Pads = updatedPads, grooveBpmOverride = null, statusMessage = "SFX GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollSfx2Kit() else persistAsync()
    }

    fun selectMembraneGenre(genre: MembraneDrumGenre) {
        cancelRollForTab(12)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.membranePads else current.membranePads.map { it.copy(isLocked = false) }
            current.copy(selectedMembraneGenre = genre, membranePads = updatedPads, grooveBpmOverride = null, statusMessage = "PRC GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollMembraneKit() else persistAsync()
    }

    fun selectAfricanPercGenre(genre: AfricanPercGenre) {
        cancelRollForTab(17)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.africanPercPads else current.africanPercPads.map { it.copy(isLocked = false) }
            current.copy(selectedAfricanPercGenre = genre, africanPercPads = updatedPads, grooveBpmOverride = null, statusMessage = "AFR GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollAfricanPercKit() else persistAsync()
    }

    fun selectAsianPercGenre(genre: AsianPercGenre) {
        cancelRollForTab(18)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.asianPercPads else current.asianPercPads.map { it.copy(isLocked = false) }
            current.copy(selectedAsianPercGenre = genre, asianPercPads = updatedPads, grooveBpmOverride = null, statusMessage = "ASI GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollAsianPercKit() else persistAsync()
    }

    fun selectMalletGenre(genre: MalletGenre) {
        cancelRollForTab(MalletBarSynth.TAB)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.malletPads else current.malletPads.map { it.copy(isLocked = false) }
            current.copy(selectedMalletGenre = genre, malletPads = updatedPads, grooveBpmOverride = null, statusMessage = "MLT GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollMalletKit() else persistAsync()
    }

    fun selectVintageDrumMachine(machine: VintageMachineGroup) {
        val bank = VintageDrumSynth.factoryBank(machine)
        _state.update {
            it.copy(selectedVintageDrumGenre = bank, grooveBpmOverride = null, statusMessage = "LOADING ${machine.shortLabel.uppercase()}...")
        }
        rollVintageDrumKit(initial = true)
    }

    fun selectVintageDrumGenre(genre: VintageDrumGenre) {
        cancelRollForTab(VintageDrumSynth.TAB)
        val current = _state.value
        val prevMachine = current.selectedVintageDrumGenre.machineGroup ?: current.resolvedVintageDrumGenre.machineGroup
        val keepLocks = current.keepLocksOnGenreChange && prevMachine != null && prevMachine == genre.machineGroup
        _state.update {
            it.copy(
                selectedVintageDrumGenre = genre,
                grooveBpmOverride = null,
                statusMessage = "LOADING ${genre.shortLabel.uppercase()}..."
            )
        }
        rollVintageDrumKit(initial = !keepLocks)
    }

    fun selectScale(scale: MusicalScale) {
        val effectiveTab = _state.value.activeTab.takeIf { isPadGridTab(it) } ?: lastKitTab
        if (isTuningRerollTab(effectiveTab)) cancelRollForTab(effectiveTab)
        _state.update { current ->
            current.copy(selectedScale = scale, statusMessage = "SCALE: ${scale.shortAsciiLabel()}")
        }
        if (_state.value.autoRollOnGenreChange && effectiveTab != 21 && effectiveTab != 20 && effectiveTab != CuicaBank.TAB && effectiveTab != ClavesGuiroBank.TAB && effectiveTab != VintageDrumSynth.TAB) rollActiveKit() else persistAsync()
    }

    fun cycleRootNote() {
        val effectiveTab = _state.value.activeTab.takeIf { isPadGridTab(it) } ?: lastKitTab
        if (isTuningRerollTab(effectiveTab)) cancelRollForTab(effectiveTab)
        val nextNote = if (_state.value.rootNote >= 47) 36 else _state.value.rootNote + 1
        _state.update { current ->
            current.copy(
                rootNote = nextNote,
                statusMessage = "KEY: ${Sub808Synth.noteName(nextNote)} (${current.selectedScale.shortAsciiLabel()})"
            )
        }
        if (_state.value.autoRollOnGenreChange && effectiveTab != 21 && effectiveTab != 20 && effectiveTab != CuicaBank.TAB && effectiveTab != ClavesGuiroBank.TAB && effectiveTab != VintageDrumSynth.TAB) rollActiveKit() else persistAsync()
    }

    fun toggleActivePadLock(padIndex: Int) {
        val tab = _state.value.activeTab.takeIf { isPadGridTab(it) } ?: lastKitTab
        _state.update { current ->
            when (tab) {
                1 -> {
                    val updated = current.sub808Pads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    sub808History.updateCurrentPads(updated)
                    current.copy(sub808Pads = updated, statusMessage = "808 PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                2 -> {
                    val updated = current.fmPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    fmHistory.updateCurrentPads(updated)
                    current.copy(fmPads = updated, statusMessage = "FM PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                3 -> {
                    val updated = current.modalPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    modalHistory.updateCurrentPads(updated)
                    current.copy(modalPads = updated, statusMessage = "MDL PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                4 -> {
                    val updated = current.chipPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    chipHistory.updateCurrentPads(updated)
                    current.copy(chipPads = updated, statusMessage = "CHP PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                5 -> {
                    val updated = current.additivePads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    additiveHistory.updateCurrentPads(updated)
                    current.copy(additivePads = updated, statusMessage = "ADD PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                7 -> {
                    val updated = current.percPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    percHistory.updateCurrentPads(updated)
                    current.copy(percPads = updated, statusMessage = "LAT PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                21 -> {
                    val updated = current.sfx2Pads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    sfx2History.updateCurrentPads(updated)
                    current.copy(sfx2Pads = updated, statusMessage = "SFX PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                CuicaBank.TAB -> {
                    val updated = current.cuicaPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    cuicaHistory.updateCurrentPads(updated)
                    val lockLabel = if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"
                    current.copy(cuicaPads = updated, statusMessage = "CUI PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, lockLabel, updated.count { it.isLocked }))
                }
                ClavesGuiroBank.TAB -> {
                    val updated = current.clavesGuiroPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    clavesGuiroHistory.updateCurrentPads(updated)
                    val lockLabel = if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"
                    current.copy(clavesGuiroPads = updated, statusMessage = "CLG PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, lockLabel, updated.count { it.isLocked }))
                }
                DrumHitBank.BASS_DRUM.tab -> {
                    val updated = current.bassDrumPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    bassDrumHistory.updateCurrentPads(updated)
                    val lockLabel = if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"
                    current.copy(bassDrumPads = updated, statusMessage = "BD PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, lockLabel, updated.count { it.isLocked }))
                }
                DrumHitBank.SNARE_DRUM.tab -> {
                    val updated = current.snareDrumPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    snareDrumHistory.updateCurrentPads(updated)
                    val lockLabel = if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"
                    current.copy(snareDrumPads = updated, statusMessage = "SN PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, lockLabel, updated.count { it.isLocked }))
                }
                DrumHitBank.COWBELL.tab -> {
                    val updated = current.cowbellAgogoPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    cowbellAgogoHistory.updateCurrentPads(updated)
                    val lockLabel = if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"
                    current.copy(cowbellAgogoPads = updated, statusMessage = "CB PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, lockLabel, updated.count { it.isLocked }))
                }
                DrumHitBank.HI_HAT.tab -> {
                    val updated = current.hiHatPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    hiHatHistory.updateCurrentPads(updated)
                    val lockLabel = if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"
                    current.copy(hiHatPads = updated, statusMessage = "HH PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, lockLabel, updated.count { it.isLocked }))
                }
                DrumHitBank.HANDCLAP.tab -> {
                    val updated = current.handclapPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    handclapHistory.updateCurrentPads(updated)
                    val lockLabel = if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"
                    current.copy(handclapPads = updated, statusMessage = "HC PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, lockLabel, updated.count { it.isLocked }))
                }
                12 -> {
                    val updated = current.membranePads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    membraneHistory.updateCurrentPads(updated)
                    current.copy(membranePads = updated, statusMessage = "PRC PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                17 -> {
                    val updated = current.africanPercPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    africanPercHistory.updateCurrentPads(updated)
                    current.copy(africanPercPads = updated, statusMessage = "AFR PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                18 -> {
                    val updated = current.asianPercPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    asianPercHistory.updateCurrentPads(updated)
                    current.copy(asianPercPads = updated, statusMessage = "ASI PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                MalletBarSynth.TAB -> {
                    val updated = current.malletPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    malletHistory.updateCurrentPads(updated)
                    current.copy(malletPads = updated, statusMessage = "MLT PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                VintageDrumSynth.TAB -> {
                    val updated = current.vintageDrumPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    vintageDrumHistory.updateCurrentPads(updated)
                    current.copy(vintageDrumPads = updated, statusMessage = "OLD PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                20 -> {
                    val banks = current.collectorBanks.toMutableList()
                    val bIdx = current.activeCollectorBankIndex.coerceIn(0, (banks.size - 1).coerceAtLeast(0))
                    val bank = banks.getOrNull(bIdx) ?: emptyCollectorBank()
                    if (bank.getOrNull(padIndex)?.isEmptyCollectorSlot() == true) {
                        current.copy(statusMessage = "PADS B${bIdx + 1} PAD %02d EMPTY".format(Locale.ROOT, padIndex + 1))
                    } else {
                        val updated = bank.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                        if (bIdx < banks.size) banks[bIdx] = updated
                        current.copy(collectorBanks = banks, statusMessage = "PADS B${bIdx + 1} PAD %02d %s".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"))
                    }
                }
                else -> {
                    val updated = current.drumPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    drumHistory.updateCurrentPads(updated)
                    current.copy(drumPads = updated, statusMessage = "VA PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
            }
        }
        persistAsync()
    }

    fun unlockAllPads() {
        viewModelScope.launch {
            startupRestoreJob?.join()
            deferredRestoreJob?.join()
            pendingUnlockAllTabs.addAll(pendingEngineTabs)
            unlockLoadedPads()
        }
    }

    private fun unlockLoadedPads() {
        _state.update { current ->
            val u0 = current.drumPads.map { it.copy(isLocked = false) }
            val u1 = current.sub808Pads.map { it.copy(isLocked = false) }
            val u2 = current.fmPads.map { it.copy(isLocked = false) }
            val u3 = current.modalPads.map { it.copy(isLocked = false) }
            val u4 = current.chipPads.map { it.copy(isLocked = false) }
            val u5 = current.additivePads.map { it.copy(isLocked = false) }
            val u7 = current.percPads.map { it.copy(isLocked = false) }
            val u21 = current.sfx2Pads.map { it.copy(isLocked = false) }
            val unlockedCuica = current.cuicaPads.map { it.copy(isLocked = false) }
            val unlockedClavesGuiro = current.clavesGuiroPads.map { it.copy(isLocked = false) }
            val unlockedBassDrum = current.bassDrumPads.map { it.copy(isLocked = false) }
            val unlockedSnareDrum = current.snareDrumPads.map { it.copy(isLocked = false) }
            val unlockedCowbellAgogo = current.cowbellAgogoPads.map { it.copy(isLocked = false) }
            val unlockedHiHat = current.hiHatPads.map { it.copy(isLocked = false) }
            val unlockedHandclap = current.handclapPads.map { it.copy(isLocked = false) }
            val u12 = current.membranePads.map { it.copy(isLocked = false) }
            val u17 = current.africanPercPads.map { it.copy(isLocked = false) }
            val u18 = current.asianPercPads.map { it.copy(isLocked = false) }
            val uMallet = current.malletPads.map { it.copy(isLocked = false) }
            val uVintage = current.vintageDrumPads.map { it.copy(isLocked = false) }
            val uCollector = current.collectorBanks.map { bank -> bank.map { it.copy(isLocked = false) } }
            drumHistory.updateCurrentPads(u0)
            sub808History.updateCurrentPads(u1)
            fmHistory.updateCurrentPads(u2)
            modalHistory.updateCurrentPads(u3)
            chipHistory.updateCurrentPads(u4)
            additiveHistory.updateCurrentPads(u5)
            percHistory.updateCurrentPads(u7)
            sfx2History.updateCurrentPads(u21)
            cuicaHistory.updateCurrentPads(unlockedCuica)
            clavesGuiroHistory.updateCurrentPads(unlockedClavesGuiro)
            bassDrumHistory.updateCurrentPads(unlockedBassDrum)
            snareDrumHistory.updateCurrentPads(unlockedSnareDrum)
            cowbellAgogoHistory.updateCurrentPads(unlockedCowbellAgogo)
            hiHatHistory.updateCurrentPads(unlockedHiHat)
            handclapHistory.updateCurrentPads(unlockedHandclap)
            membraneHistory.updateCurrentPads(u12)
            africanPercHistory.updateCurrentPads(u17)
            asianPercHistory.updateCurrentPads(u18)
            malletHistory.updateCurrentPads(uMallet)
            vintageDrumHistory.updateCurrentPads(uVintage)
            current.copy(
                drumPads = u0,
                sub808Pads = u1,
                fmPads = u2,
                modalPads = u3,
                chipPads = u4,
                additivePads = u5,
                percPads = u7,
                sfx2Pads = u21,
                cuicaPads = unlockedCuica,
                clavesGuiroPads = unlockedClavesGuiro,
                bassDrumPads = unlockedBassDrum,
                snareDrumPads = unlockedSnareDrum,
                cowbellAgogoPads = unlockedCowbellAgogo,
                hiHatPads = unlockedHiHat,
                handclapPads = unlockedHandclap,
                membranePads = u12,
                africanPercPads = u17,
                asianPercPads = u18,
                malletPads = uMallet,
                vintageDrumPads = uVintage,
                collectorBanks = uCollector,
                statusMessage = "ALL PADS UNLOCKED (ALL KITS & PADS)"
            )
        }
        persistAsync()
    }

    /**
     * Copies a source pad from any active synthesis engine into the first available
     * empty slot in [PADS] (tab 20), auto-creates a fresh 16-pad bank whenever a bank fills up,
     * and unlocks the source pad in the active synthesis engine.
     */

    internal fun collectorPcmAvailable(state: GeneratorUiState): Long =
        (LocalKitStorage.COLLECTOR_PCM_LIMIT_BYTES - collectorPcmBytes(state.collectorBanks)).coerceAtLeast(0)

    internal fun collectorPcmBytes(banks: List<List<PadSlotUi>>): Long =
        banks.sumOf { bank -> bank.sumOf { LocalKitStorage.collectorPadPcmBytes(it.kitPad) } }

    internal fun collectorGrowthError(): String? =
        if (startupRestoreJob?.isCompleted != true || deferredRestoreJob?.isCompleted == false) {
            "WAIT FOR [PADS] RESTORE TO FINISH"
        } else null

    internal fun GeneratorUiState.withCollectorAudio(banks: List<List<PadSlotUi>>, message: String): GeneratorUiState {
        val error = collectorGrowthError() ?: if (collectorPcmBytes(banks) > LocalKitStorage.COLLECTOR_PCM_LIMIT_BYTES) {
            "ERR: [PADS] AUDIO LIMIT (48 MIB). EXPORT OR FREE A BANK."
        } else null
        return if (error == null) copy(collectorBanks = banks, statusMessage = message) else copy(statusMessage = error)
    }

    internal fun placeSlotsIntoCollectorBank(slots: List<PadSlotUi>, statusMessage: String): Boolean {
        var added = false
        var clearedBankIdx = -1
        _state.update { current ->
            added = false
            clearedBankIdx = -1
            collectorGrowthError()?.let { return@update current.copy(statusMessage = it) }
            val bytes = slots.take(16).sumOf { LocalKitStorage.collectorPadPcmBytes(it.kitPad) }
            if (bytes > collectorPcmAvailable(current)) {
                return@update current.copy(statusMessage = "ERR: [PADS] AUDIO LIMIT (48 MIB). EXPORT OR FREE A BANK.")
            }
            val banks = current.collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }.toMutableList()
            val safeActiveIdx = current.activeCollectorBankIndex.coerceIn(0, banks.lastIndex)
            val targetIdx = if (banks[safeActiveIdx].all { it.isFreeCollectorSlot() }) {
                safeActiveIdx
            } else {
                val emptyIdx = banks.indexOfFirst { b -> b.all { it.isFreeCollectorSlot() } }
                if (emptyIdx >= 0) emptyIdx else {
                    banks.add(emptyCollectorBank())
                    banks.lastIndex
                }
            }
            banks[targetIdx] = slots.take(16).mapIndexed { i, slot ->
                slot.copy(index = i, kitPad = slot.kitPad.copy(padIndex = i))
            }.let { list ->
                if (list.size == 16) list else list + (list.size until 16).map { idx ->
                    PadSlotUi(idx, KitPad(idx, "---", ShortArray(0)))
                }
            }
            added = true
            clearedBankIdx = targetIdx
            current.copy(
                activeTab = 20,
                collectorBanks = banks,
                activeCollectorBankIndex = targetIdx,
                selectedPadIndex = 0,
                lastDroppedCollectorSlots = current.lastDroppedCollectorSlots - targetIdx,
                statusMessage = statusMessage
            )
        }
        if (clearedBankIdx >= 0) clearPadUndoForTab(20, clearedBankIdx)
        if (added) persistAsync()
        return added
    }


    fun previewActivePad(padIndex: Int, fromSequencer: Boolean = false, velocity: Int = 127) {
        val current = _state.value
        val slot = current.activePads.getOrNull(padIndex) ?: return
        if (slot.isEmptyCollectorSlot()) {
            if (!fromSequencer) {
                val emptyMsg = if (current.isVintageDrumTab) {
                    "OLD PAD %02d EMPTY".format(Locale.ROOT, padIndex + 1)
                } else {
                    "[PADS] B${current.activeCollectorBankIndex + 1} PAD %02d EMPTY".format(Locale.ROOT, padIndex + 1)
                }
                _state.update {
                    it.copy(
                        selectedPadIndex = padIndex,
                        statusMessage = if (it.isExporting) it.statusMessage else emptyMsg
                    )
                }
            }
            return
        }
        if (!fromSequencer) previewPlayer.playPad(
            slot.kitPad, current.activeTab * 16 + padIndex,
            allowLive = current.masterColorMode == MasterColorMode.CLEAN,
            velocity = if (slot.kitPad.malletPatch?.refined == true || slot.kitPad.fmPatch?.refined == true) velocity else 127
        )

        current.midiLiveTarget.bankIndex?.let { bankIdx ->
            midiTrigger.triggerPad(padIndex = padIndex, bankIndex = bankIdx)
        }

        flashPad(padIndex, fromSequencer, slot.kitPad.name)
    }

    internal fun flashPad(padIndex: Int, fromSequencer: Boolean, padName: String = "") {
        val activity = livePadActivity.getOrNull(padIndex) ?: return
        padFlashJobs[padIndex]?.cancel()
        lateinit var job: Job
        job = viewModelScope.launch {
            try {
                activity.value = true
                if (!fromSequencer) {
                    val cur = _state.value
                    if (cur.selectedPadIndex != padIndex) {
                        _state.update { it.copy(selectedPadIndex = padIndex) }
                    }
                    if (!cur.isExporting) {
                        _liveTriggerStatus.value = cur.statusMessage to "TRIG %02d: %s".format(Locale.ROOT, padIndex + 1, padName.uppercase())
                    }
                }
                delay(115)
                activity.value = false
            } finally {
                if (padFlashJobs[padIndex] === job) padFlashJobs.remove(padIndex)
            }
        }
        padFlashJobs[padIndex] = job
    }

    fun cyclePreviewArticulation() {
        val current = _state.value
        if (current.isHiHatTab) return
        val pad = current.activePads.getOrNull(current.selectedPadIndex)?.kitPad ?: return
        pad.percPatch?.let { perc ->
            val arts = if (current.isClavesGuiroTab) {
                if (perc.body != HandPercBody.CLAVE_WOOD) return
                ClavesGuiroBank.claveArticulations
            } else {
                HandPercArticulation.entries
            }
            val nextArt = arts[(arts.indexOf(perc.articulation).coerceAtLeast(0) + 1) % arts.size]
            tweakSelectedPad(handPercArticulation = nextArt)
            return
        }
        pad.malletPatch?.let {
            cycleSelectedPadMalletArticulation()
            return
        }
        val options = pad.voice?.articulations() ?: return
        tweakSelectedPad(articulation = options[(options.indexOf(pad.articulation).coerceAtLeast(0) + 1) % options.size])
    }

    internal fun tryBeginExport(statusMessage: String): Boolean {
        if (seqUsbJob?.isActive == true) return false
        var started = false
        _state.update { st ->
            started = false
            if (st.isExporting) st else {
                started = true
                st.copy(isExporting = true, statusMessage = statusMessage)
            }
        }
        return started
    }

    internal fun padsForTab(st: GeneratorUiState, tab: Int, collectorBankIdx: Int = st.activeCollectorBankIndex): List<PadSlotUi> = when (tab) {
        1 -> st.sub808Pads
        2 -> st.fmPads
        3 -> st.modalPads
        4 -> st.chipPads
        5 -> st.additivePads
        7 -> st.percPads
        21 -> st.sfx2Pads
        CuicaBank.TAB -> st.cuicaPads
        ClavesGuiroBank.TAB -> st.clavesGuiroPads
        DrumHitBank.BASS_DRUM.tab -> st.bassDrumPads
        DrumHitBank.SNARE_DRUM.tab -> st.snareDrumPads
        DrumHitBank.COWBELL.tab -> st.cowbellAgogoPads
        DrumHitBank.HI_HAT.tab -> st.hiHatPads
        DrumHitBank.HANDCLAP.tab -> st.handclapPads
        12 -> st.membranePads
        17 -> st.africanPercPads
        18 -> st.asianPercPads
        MalletBarSynth.TAB -> st.malletPads
        VintageDrumSynth.TAB -> st.vintageDrumPads
        20 -> st.collectorBanks.getOrNull(collectorBankIdx) ?: emptyList()
        else -> st.drumPads
    }

    internal fun updateHistoryForTab(tab: Int, pads: List<PadSlotUi>) {
        if (tab == 20) return
        when (tab) {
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
    }

    internal val padUndoLock = Any()
    internal val padUndoOriginals = HashMap<PadUndoKey, KitPad>()
    internal val padAbEdited = HashMap<PadUndoKey, KitPad>()


    // === DELEGATED ROLLING, VAULT, EXPORT, COLLECTOR & GROOVE API ===
    fun rollActiveKit() = rollActiveKitImpl()
    fun rollDrumKit(initial: Boolean = false) = rollDrumKitImpl(initial)
    fun roll808Kit(initial: Boolean = false) = roll808KitImpl(initial)
    fun rollFmKit(initial: Boolean = false) = rollFmKitImpl(initial)
    fun rollModalKit(initial: Boolean = false) = rollModalKitImpl(initial)
    fun rollChipKit(initial: Boolean = false) = rollChipKitImpl(initial)
    fun rollAdditiveKit(initial: Boolean = false) = rollAdditiveKitImpl(initial)
    fun rollPercKit(initial: Boolean = false) = rollPercKitImpl(initial)
    fun rollSfx2Kit(initial: Boolean = false) = rollSfx2KitImpl(initial)
    fun rollMembraneKit(initial: Boolean = false) = rollMembraneKitImpl(initial)
    fun rollAfricanPercKit(initial: Boolean = false) = rollAfricanPercKitImpl(initial)
    fun rollAsianPercKit(initial: Boolean = false) = rollAsianPercKitImpl(initial)
    fun rollMalletKit(initial: Boolean = false) = rollMalletKitImpl(initial)
    fun rollVintageDrumKit(initial: Boolean = false) = rollVintageDrumKitImpl(initial)
    fun stepPrevKit() = stepPrevKitImpl()
    fun stepNextKit() = stepNextKitImpl()
    fun morphWithVaultKit(kit: SavedUserKit) = morphWithVaultKitImpl(kit)
    fun morphWithPrevHistory() = morphWithPrevHistoryImpl()
    fun writeVaultBackupToUri(uri: Uri?) = writeVaultBackupToUriImpl(uri)
    fun restoreVaultFromUri(uri: Uri?) = restoreVaultFromUriImpl(uri)
    internal fun buildActiveKitShareCode(current: GeneratorUiState): String = buildActiveKitShareCodeImpl(current)
    fun prepareActiveKitPack(): String? = prepareActiveKitPackImpl()
    fun writeActiveKitPackToUri(uri: Uri?) = writeActiveKitPackToUriImpl(uri)
    fun saveActiveKitToVault(customName: String = "", rawTags: String = "") = saveActiveKitToVaultImpl(customName, rawTags)
    fun setVaultFilter(
        query: String = _state.value.vaultSearchQuery,
        favoritesOnly: Boolean = _state.value.vaultFavoritesOnly
    ) = setVaultFilterImpl(query, favoritesOnly)
    fun toggleVaultFavorite(kitId: String) = toggleVaultFavoriteImpl(kitId)
    fun loadKitFromVault(kit: SavedUserKit) = loadKitFromVaultImpl(kit)
    fun deleteKitFromVault(kitId: String) = deleteKitFromVaultImpl(kitId)
    fun importKitShareCode(rawCode: String): Boolean = importKitShareCodeImpl(rawCode)
    fun queueActiveKitToBank(bankChar: Char) = queueActiveKitToBankImpl(bankChar)
    fun autoBuildMixtapeBatch(template: MixtapeTemplate) = autoBuildMixtapeBatchImpl(template)
    fun packFavoriteVaultKitsToBatch() = packFavoriteVaultKitsToBatchImpl()
    fun removeBankFromQueue(bankChar: Char) = removeBankFromQueueImpl(bankChar)
    fun clearBatchQueue() = clearBatchQueueImpl()
    fun toggleExportUsb404Banks() = toggleExportUsb404BanksImpl()
    fun toggleExportWavFormat(format: WavBitFormat) = toggleExportWavFormatImpl(format)
    fun toggleExportAsZip() = toggleExportAsZipImpl()
    fun toggleExportStereo() = toggleExportStereoImpl()
    fun requestKitExport(
        bank: Char,
        exportUsb: Boolean,
        exportFile: Boolean,
        onNeedUsbPermission: (UsbDevice) -> Unit
    ) = requestKitExportImpl(bank, exportUsb, exportFile, onNeedUsbPermission)
    fun finishKitUsbPermission(bank: Char, device: UsbDevice?) = finishKitUsbPermissionImpl(bank, device)
    fun writeUnzippedKitToTreeUri(treeUri: Uri?) = writeUnzippedKitToTreeUriImpl(treeUri)
    fun writeBatchUnzippedToTreeUri(treeUri: Uri?) = writeBatchUnzippedToTreeUriImpl(treeUri)
    fun prepareBatchFolderExport() = prepareBatchFolderExportImpl()
    fun prepareBatchZipFilename(): String = prepareBatchZipFilenameImpl()
    fun writeBatchZipToUri(uri: Uri?) = writeBatchZipToUriImpl(uri)
    fun exportBatchQueueToSp404(authorizedDevice: UsbDevice? = null, onNeedUsbPermission: (UsbDevice) -> Unit) = exportBatchQueueToSp404Impl(authorizedDevice, onNeedUsbPermission)
    fun preparedLocalZipFilename(): String? = preparedLocalZipFilenameImpl()
    fun writeLocalZipToUri(uri: Uri?) = writeLocalZipToUriImpl(uri)
    fun resolveActiveGroovePattern(st: GeneratorUiState = _state.value): GroovePattern = resolveActiveGroovePatternImpl(st)
    fun cycleGroovePreset() = cycleGroovePresetImpl()
    fun cycleGrooveSwing() = cycleGrooveSwingImpl()
    fun toggleGrooveGrid() = toggleGrooveGridImpl()
    fun toggleGrooveGridStep(stepIdx: Int, padIdx: Int) = toggleGrooveGridStepImpl(stepIdx, padIdx)
    fun preparePatternMidiFilename(): String = preparePatternMidiFilenameImpl()
    fun writePatternMidiToUri(uri: Uri?) = writePatternMidiToUriImpl(uri)
    fun togglePreviewAudioRouting() = togglePreviewAudioRoutingImpl()
    fun toggleGroovePlay() = toggleGroovePlayImpl()
    fun stopGroove() = stopGrooveImpl()
    fun nudgeGrooveBpm() = nudgeGrooveBpmImpl()
    fun refreshUsbStatus() = refreshUsbStatusImpl()
    fun cycleLiveMacroFilter() = cycleLiveMacroFilterImpl()
    fun toggleMidiClockSync() = toggleMidiClockSyncImpl()
    fun toggleHardwareBusFx(bus: Sp404FxBus) = toggleHardwareBusFxImpl(bus)
    fun sendHardwareBusFxParam(bus: Sp404FxBus, paramIdx: Int, value: Int) = sendHardwareBusFxParamImpl(bus, paramIdx, value)
    fun setHardwareBankVolume(bankIdx: Int, level: Int) = setHardwareBankVolumeImpl(bankIdx, level)
    fun triggerChromaticNote(note: Int, velocity: Int = 120) = triggerChromaticNoteImpl(note, velocity)
    fun selectHardwareInspectBank(bankChar: Char) = selectHardwareInspectBankImpl(bankChar)
    fun scanHardwareBank(bankChar: Char, authorizedDevice: UsbDevice? = null, onNeedUsbPermission: (UsbDevice) -> Unit) = scanHardwareBankImpl(bankChar, authorizedDevice, onNeedUsbPermission)
    fun pullSp404SmpBankFromTreeUri(treeUri: Uri?, bankChar: Char = _state.value.hardwareInspectBank) = pullSp404SmpBankFromTreeUriImpl(treeUri, bankChar)
    fun notifyUsbPermissionDenied(reason: String = "PERMISSION DENIED") = notifyUsbPermissionDeniedImpl(reason)
    fun dismissPowerWarning() = dismissPowerWarningImpl()
    fun dropPadToCollector(sourcePadIndex: Int) = dropPadToCollectorImpl(sourcePadIndex)
    fun dropPadToTrXs(sourcePadIndex: Int, targetMachine: MachineType, sendToBoth: Boolean = _state.value.trDropLinkBoth) =
        dropPadToTrXsImpl(sourcePadIndex, targetMachine, sendToBoth)
    fun sendSelectedCollectorPadToTrXs(targetMachine: MachineType) =
        dropPadToTrXsImpl(_state.value.selectedPadIndex, targetMachine, sendToBoth = false)
    fun selectTrXsMachine(machine: MachineType) = selectTrXsMachineImpl(machine)
    fun openTrXsTabWithMachine(machine: MachineType) = openTrXsTabWithMachineImpl(machine)
    fun toggleTrDropLinkBoth() = toggleTrDropLinkBothImpl()
    fun clearPreviewError() = previewPlayer.clearError()
    fun clearSampleChopError() {
        _state.update { if (it.sampleChopError != null) it.copy(sampleChopError = null) else it }
    }
    fun selectTrXsPad(idx: Int) = selectTrXsPadImpl(idx)
    fun setTrXsKitName(machine: MachineType, newName: String) = setTrXsKitNameImpl(machine, newName)
    fun updateTrXsPadParams(padIndex: Int, level: Int? = null, pan: Int? = null, decay: Int? = null, tune: Int? = null) =
        updateTrXsPadParamsImpl(padIndex, level, pan, decay, tune)
    fun copyTrXsPad(sourceIdx: Int, targetIdx: Int) = copyTrXsPadImpl(sourceIdx, targetIdx)
    fun updateTrXsKit(updated: KitData, statusOverride: String? = null, resetUndo: Boolean = false) =
        updateTrXsKitImpl(updated, statusOverride, resetUndo)
    fun runTrXsDspAsync(
        busyStatus: String,
        transform: (KitData, () -> Unit) -> Pair<KitData, String>?,
        onCommitted: () -> Unit = {}
    ) = runTrXsDspAsyncImpl(busyStatus, transform, onCommitted)
    fun convertActiveTrXsKit() = convertActiveTrXsKitImpl()
    fun clearActiveTrXsKit() = clearActiveTrXsKitImpl()
    fun prepareTrXsKitSave(): String? = prepareTrXsKitSaveImpl()
    fun prepareTrXsSdZipExport(): String? = prepareTrXsSdZipExportImpl()
    fun openTrXsKitUri(uri: Uri?, switchToTrXsTab: Boolean = false) =
        openTrXsKitUriImpl(uri, switchToTrXsTab)
    fun saveTrXsKitUri(uri: Uri?) = saveTrXsKitUriImpl(uri)
    fun exportTrXsSdZipUri(uri: Uri?) = exportTrXsSdZipUriImpl(uri)
    fun buildTrXsShareZip(onReady: (java.io.File, KitData) -> Unit) = buildTrXsShareZipImpl(onReady)
    fun loadTrXsSampleUri(uri: Uri?) = loadTrXsSampleUriImpl(uri)
    fun loadTrXsSampleFolderTreeUri(treeUri: Uri?) = loadTrXsSampleFolderTreeUriImpl(treeUri)
    fun cycleHardwareInspectBank() {
        val banks = ('A'..'J').toList()
        _state.update { cur ->
            val idx = banks.indexOf(cur.hardwareInspectBank).coerceAtLeast(0)
            val next = banks[(idx + 1) % banks.size]
            cur.copy(hardwareInspectBank = next, statusMessage = "SD PULL BANK: [$next]")
        }
    }
    fun selectCollectorBank(bankIndex: Int) = selectCollectorBankImpl(bankIndex)
    internal fun loadPatternSounds(padsByBank: Map<Int, Set<Int>>) = reloadCollectorBanks(padsByBank, forPattern = true)
    internal fun availableBouncePadBytes(): Long = collectorPcmAvailable(_state.value)

    internal fun placeBouncePad(bank: Int, pad: Int, audio: KitPad): Boolean {
        var placed = false
        _state.update { current ->
            val slots = current.collectorBanks.getOrNull(bank)
            if (slots == null || slots.getOrNull(pad)?.isFreeCollectorSlot() != true) {
                placed = false
                return@update current.copy(statusMessage = "CHOOSE AN EMPTY [PADS] SLOT")
            }
            val updated = slots.toMutableList().apply { set(pad, PadSlotUi(pad, audio.copy(padIndex = pad))) }
            val banks = current.collectorBanks.toMutableList().apply { set(bank, updated) }
            val result = current.withCollectorAudio(banks, "BOUNCE COPIED TO [PADS]")
            placed = result.collectorBanks === banks
            result
        }
        if (placed) {
            clearPadUndoForTab(EngineTab.COLLECTOR_TAB_ID, bank, pad)
            persistAsync()
        }
        return placed
    }
    fun cycleCollectorBank() = cycleCollectorBankImpl()
    fun clearCollectorBank(bankIndex: Int = _state.value.activeCollectorBankIndex) = clearCollectorBankImpl(bankIndex)
    fun previewBlendedPad(transientPad: KitPad, bodyPad: KitPad, config: PadBlendConfig) = previewBlendedPadImpl(transientPad, bodyPad, config)
    fun commitBlendedPad(
        transientPad: KitPad,
        bodyPad: KitPad,
        targetSlotIndex: Int,
        config: PadBlendConfig,
        customName: String = ""
    ) = commitBlendedPadImpl(transientPad, bodyPad, targetSlotIndex, config, customName)
    fun importAudioSampleUri(uri: Uri?, displayName: String = "SAMPLE") = importAudioSampleUriImpl(uri, displayName)
    fun commitChoppedSampleToCollector(
        mode: ChopMode,
        sensitivity: Float,
        pitchSemitones: Float,
        colorMode: MasterColorMode,
        chokeGroup: Int,
        applyEstimatedBpm: Boolean
    ) = commitChoppedSampleToCollectorImpl(mode, sensitivity, pitchSemitones, colorMode, chokeGroup, applyEstimatedBpm)
    fun dismissSampleChopModal() = dismissSampleChopModalImpl()

    fun updateOptions(
        exportTarget: UsbExportTarget = _state.value.exportTarget,
        busFxMode: BusFxRoutingMode = _state.value.busFxMode,
        midiLiveTarget: UsbMidiLiveTarget = _state.value.midiLiveTarget,
        tailLimitMode: TailLimitMode = _state.value.tailLimitMode,
        dynamicsMode: KitDynamicsMode = _state.value.dynamicsMode,
        masterColorMode: MasterColorMode = _state.value.masterColorMode,
        orientationMode: ScreenOrientationMode = _state.value.orientationMode,
        targetProject: Int = _state.value.targetProject,
        rootNote: Int = _state.value.rootNote,
        selectedScale: MusicalScale = _state.value.selectedScale,
        keepLocks: Boolean = _state.value.keepLocksOnGenreChange,
        autoRoll: Boolean = _state.value.autoRollOnGenreChange,
        theme: AsciiTheme = _state.value.asciiTheme,
        haptics: Boolean = _state.value.hapticsEnabled
    ) {
        val before = _state.value
        if (rootNote.coerceIn(36, 47) != before.rootNote || selectedScale != before.selectedScale) {
            val tab = before.activeTab.takeIf { isPadGridTab(it) } ?: lastKitTab
            if (isTuningRerollTab(tab)) cancelRollForTab(tab)
        }
        val prevMidi = before.midiLiveTarget
        val prevColor = before.masterColorMode
        val prevTail = before.tailLimitMode
        val prevDynamics = before.dynamicsMode
        val prevRoot = before.rootNote
        val prevScale = before.selectedScale
        val clampedRoot = rootNote.coerceIn(36, 47)

        _state.update {
            val nextExportTarget = if (it.isExporting) it.exportTarget else exportTarget
            val enteringLocalSd = nextExportTarget == UsbExportTarget.LOCAL_SD_ZIP && it.exportTarget != nextExportTarget
            it.copy(
                exportTarget = nextExportTarget,
                exportAsZip = if (enteringLocalSd) false else it.exportAsZip,
                exportWavFormats = if (enteringLocalSd) {
                    it.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }
                } else it.exportWavFormats,
                busFxMode = if (it.isExporting) it.busFxMode else busFxMode,
                midiLiveTarget = midiLiveTarget,
                tailLimitMode = tailLimitMode,
                dynamicsMode = dynamicsMode,
                masterColorMode = masterColorMode,
                orientationMode = orientationMode,
                targetProject = if (it.isExporting) it.targetProject else targetProject.coerceIn(1, 16),
                rootNote = clampedRoot,
                selectedScale = selectedScale,
                keepLocksOnGenreChange = keepLocks,
                autoRollOnGenreChange = autoRoll,
                asciiTheme = theme,
                hapticsEnabled = haptics
            )
        }
        if (midiLiveTarget != prevMidi) {
            if (midiLiveTarget == UsbMidiLiveTarget.OFF && !_state.value.midiClockSyncEnabled) {
                midiTrigger.disconnect()
            } else {
                midiTrigger.ensureConnected()
            }
        }
        val effectiveTab = _state.value.activeTab.takeIf { isPadGridTab(it) } ?: lastKitTab
        val shapingChanged = masterColorMode != prevColor || tailLimitMode != prevTail || dynamicsMode != prevDynamics
        val tuningChanged = clampedRoot != prevRoot || selectedScale != prevScale
        val needsTuningReroll = tuningChanged && effectiveTab !in setOf(21, CuicaBank.TAB, ClavesGuiroBank.TAB, VintageDrumSynth.TAB, EngineTab.COLLECTOR_TAB_ID)
        if (needsTuningReroll && _state.value.activeTab != EngineTab.COLLECTOR_TAB_ID) {
            rollActiveKit()
        } else if (shapingChanged && effectiveTab != EngineTab.COLLECTOR_TAB_ID) {
            reshapeActiveKitInPlace(effectiveTab)
        } else {
            persistAsync()
        }
    }

    private fun reshapeActiveKitInPlace(tab: Int) {
        val current = _state.value
        val existing = current.padsForTab(tab)
        if (existing.size != 16 || existing.none { KitShaper.hasPatch(it.kitPad) }) {
            rollActiveKit()
            return
        }
        cancelRollForTab(tab)
        tweakJob?.cancel()
        clearPadUndoForTab(tab)
        reshapeJob?.cancel()
        val seedHex = when (tab) {
            0 -> current.drumSeedHex; 1 -> current.sub808SeedHex; 2 -> current.fmSeedHex
            3 -> current.modalSeedHex; 4 -> current.chipSeedHex; 5 -> current.additiveSeedHex
            7 -> current.percSeedHex; 12 -> current.membraneSeedHex; 17 -> current.africanPercSeedHex
            18 -> current.asianPercSeedHex; 21 -> current.sfx2SeedHex
            CuicaBank.TAB -> current.cuicaSeedHex; ClavesGuiroBank.TAB -> current.clavesGuiroSeedHex
            DrumHitBank.BASS_DRUM.tab -> current.bassDrumSeedHex; DrumHitBank.SNARE_DRUM.tab -> current.snareDrumSeedHex
            DrumHitBank.COWBELL.tab -> current.cowbellAgogoSeedHex; DrumHitBank.HI_HAT.tab -> current.hiHatSeedHex
            DrumHitBank.HANDCLAP.tab -> current.handclapSeedHex
            MalletBarSynth.TAB -> current.malletSeedHex
            VintageDrumSynth.TAB -> current.vintageDrumSeedHex
            else -> "4040"
        }
        val seedInt = seedHex.toLongOrNull(16)?.toInt() ?: 404
        val dyn = current.dynamicsMode
        val tail = current.tailLimitMode
        val color = current.masterColorMode
        _state.update { it.copy(statusMessage = "RESHAPING ${EngineTab.fromTabId(tab)?.tag ?: "KIT"} (${color.label})...") }
        reshapeJob = launchRender launch@{
            val checkCancelled: () -> Unit = { coroutineContext.ensureActive() }
            val sourcePads = existing.map { slot ->
                val kp = slot.kitPad
                if (KitShaper.hasPatch(kp)) kp.copy(preserveRenderedAudio = false) else kp
            }
            val shaped = KitShaper.shapeKit(sourcePads, dyn, tail, seedInt, color, checkCancelled = checkCancelled)
            withContext(Dispatchers.Main.immediate) {
                var mergedSlots: List<PadSlotUi> = emptyList()
                var applied = false
                _state.update { st ->
                    applied = false
                    val liveEffectiveTab = st.activeTab.takeIf { isPadGridTab(it) } ?: lastKitTab
                    if (liveEffectiveTab != tab) return@update st
                    val live = st.padsForTab(tab)
                    val updatedSlots = existing.mapIndexed { idx, slot ->
                        val locked = live.getOrNull(idx)?.isLocked ?: slot.isLocked
                        slot.copy(kitPad = shaped[idx], isLocked = locked)
                    }
                    mergedSlots = updatedSlots
                    applied = true
                    val next = when (tab) {
                        0 -> st.copy(drumPads = updatedSlots)
                        1 -> st.copy(sub808Pads = updatedSlots)
                        2 -> st.copy(fmPads = updatedSlots)
                        3 -> st.copy(modalPads = updatedSlots)
                        4 -> st.copy(chipPads = updatedSlots)
                        5 -> st.copy(additivePads = updatedSlots)
                        7 -> st.copy(percPads = updatedSlots)
                        12 -> st.copy(membranePads = updatedSlots)
                        17 -> st.copy(africanPercPads = updatedSlots)
                        18 -> st.copy(asianPercPads = updatedSlots)
                        21 -> st.copy(sfx2Pads = updatedSlots)
                        CuicaBank.TAB -> st.copy(cuicaPads = updatedSlots)
                        ClavesGuiroBank.TAB -> st.copy(clavesGuiroPads = updatedSlots)
                        DrumHitBank.BASS_DRUM.tab -> st.copy(bassDrumPads = updatedSlots)
                        DrumHitBank.SNARE_DRUM.tab -> st.copy(snareDrumPads = updatedSlots)
                        DrumHitBank.COWBELL.tab -> st.copy(cowbellAgogoPads = updatedSlots)
                        DrumHitBank.HI_HAT.tab -> st.copy(hiHatPads = updatedSlots)
                        DrumHitBank.HANDCLAP.tab -> st.copy(handclapPads = updatedSlots)
                        MalletBarSynth.TAB -> st.copy(malletPads = updatedSlots)
                        VintageDrumSynth.TAB -> st.copy(vintageDrumPads = updatedSlots)
                        else -> st
                    }
                    next.copy(statusMessage = "RESHAPED ${EngineTab.fromTabId(tab)?.tag ?: "KIT"} #$seedHex [${color.label}]")
                }
                if (applied && mergedSlots.size == 16) {
                    updateHistoryForTab(tab, mergedSlots)
                    persistAsync()
                }
            }
        }
    }

    override fun onCleared() {
        sessionPersistence.close()
        markClosingTrXsWritersImpl()
        tr6sPersistRequests.close()
        tr8sPersistRequests.close()
        trXsDspJob?.cancel()
        trXsOpenJob?.cancel()
        trXsSampleLoadJob?.cancel()
        trXsFolderLoadJob?.cancel()
        trXsShareJob?.cancel()
        startupRestoreJob?.cancel()
        deferredRestoreJob?.cancel()
        tabRestoreWaitJob?.cancel()
        reshapeJob?.cancel()
        grooveJob?.cancel()
        drumRollJob?.cancel()
        sub808RollJob?.cancel()
        fmRollJob?.cancel()
        modalRollJob?.cancel()
        chipRollJob?.cancel()
        additiveRollJob?.cancel()
        percRollJob?.cancel()
        sfx2RollJob?.cancel()
        cuicaRollJob?.cancel()
        clavesGuiroRollJob?.cancel()
        bassDrumRollJob?.cancel()
        snareDrumRollJob?.cancel()
        cowbellAgogoRollJob?.cancel()
        hiHatRollJob?.cancel()
        handclapRollJob?.cancel()
        membraneRollJob?.cancel()
        africanPercRollJob?.cancel()
        asianPercRollJob?.cancel()
        malletRollJob?.cancel()
        vintageDrumRollJob?.cancel()
        tweakJob?.cancel()
        vaultLoadJob?.cancel()
        shareImportJob?.cancel()
        smpPullJob?.cancel()
        collectorReloadJob?.cancel()
        mixtapeBuildJob?.cancel()
        sampleImportJob?.cancel()
        sampleChopJob?.cancel()
        blendJob?.cancel()
        padFlashJobs.values.forEach { it.cancel() }
        padFlashJobs.clear()
        seqUsbJob?.cancel()
        if (sequencerDelegate.isInitialized()) sequencer.close(previewPlayer::shutdown)
        else previewPlayer.shutdown()
        trXsAudioPlayer.release()
        rolandUsbMidi.closeLiveSession()
        midiTrigger.close()
        powerMonitor.cleanup()
        super.onCleared()
    }

    internal inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Result.failure(t)
        }
}
