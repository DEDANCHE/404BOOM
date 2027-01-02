package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.ui.screens.isDesktopPlatform
import com.dedanche.sp404companion.ui.screens.restoredDesktopTheme
import com.dedanche.sp404companion.core.storage.AudioDecoderBackend
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.storage.PlatformDocumentSink
import com.dedanche.sp404companion.core.storage.PlatformDocumentSource
import com.dedanche.sp404companion.core.storage.PlatformFolderDestination
import com.dedanche.sp404companion.core.storage.PlatformFolderSource
import com.dedanche.sp404companion.core.storage.PlatformPaths
import com.dedanche.sp404companion.core.storage.PlatformServices
import com.dedanche.sp404companion.core.storage.PlatformZipDestination
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.core.storage.SavedUserKit
import com.dedanche.sp404companion.core.storage.Sp404MidiBackend
import com.dedanche.sp404companion.core.storage.Sp404UsbBackend
import com.dedanche.sp404companion.core.storage.UsbPowerBackend
import com.dedanche.sp404companion.core.storage.VaultCoordinator
import com.dedanche.sp404companion.core.trxs.KitData
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.trxs.TrXsAudioBackend
import com.dedanche.sp404companion.core.trxs.TrXsMidiBackend
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.Sp404FxBus
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.ExportTargetProfile
import com.dedanche.sp404companion.core.usb.MultiSamplerFormat
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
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

/** Source and destination slots are zero based. Automatic allocation is bank-specific. */
data class DirectRouting(
    val destinations: Map<Int, Int>,
    val scannedBank: Char? = null,
    val project: Int,
    private val sources: Map<Int, java.lang.ref.WeakReference<KitPad>>
) {
    // KitPad is replaced on edits. Do not retain obsolete PCM while the dialog is open.
    fun matchesSources(state: GeneratorUiState): Boolean = destinations.keys.all { index ->
        val slot = state.activePads.getOrNull(index) ?: return@all false
        !slot.collectorMemoryDeferred && slot.collectorRecovery == null &&
            slot.kitPad.pcm.isNotEmpty() && sources[index]?.get() === slot.kitPad
    }
}

data class PendingKitFileExport(
    val state: GeneratorUiState,
    val bank: Char,
    val tab: Int,
    val collectorIndex: Int,
    val pads: List<PadSlotUi>,
    val usbExported: Boolean = false,
    val usbFailure: String? = null,
    val usbTempo: Int? = null,
    val slicePlan: SampleSlicer.Plan? = null,
    val directSlots: DirectRouting? = null,
    val sampleChainOnly: Boolean = false,
    val customZipBaseName: String? = null
) {
    val usbNote: String get() = usbFailure?.let { " | USB: $it" }.orEmpty()
}

data class PendingKitUsbExport(
    val kit: PendingKitFileExport,
    val exportFile: Boolean,
    val expectedDevice: UsbSamplerDevice? = null
)

enum class DesktopPopupRequest { EXPORT, OPTIONS }

class RandomPadGeneratorViewModel(
    private val services: PlatformServices,
    val viewModelScope: CoroutineScope,
    internal val localFileExportOnly: Boolean = false,
    internal val independentMidiPort: Boolean = localFileExportOnly
) {
    companion object {
        private const val MAX_HISTORY = 3
        val VALID_ENGINE_TABS = EngineTab.VALID_IDS
    }

    val paths: PlatformPaths = services.paths
    internal val performanceMidi = PerformanceMidi(paths.filesDir, viewModelScope)
    val audioDecoder: AudioDecoderBackend = services.audioDecoder
    val exporter: Sp404UsbBackend = services.exporter
    val storage: LocalKitStorage = services.storage
    val vaultStorage: PresetVaultStorage = services.vaultStorage
    val vaultMutationMutex = kotlinx.coroutines.sync.Mutex()
    val vaultCoordinator = VaultCoordinator(vaultStorage, vaultMutationMutex)
    val previewPlayer = PadPreviewPlayer(viewModelScope, services.audioBridge)
    val previewPeakBars: StateFlow<Int> = previewPlayer.peakBars
    val previewPerformance = previewPlayer.settings

    @Volatile var renderWorkerLimit: () -> Int = { 8 }

    fun setPreviewForeground(value: Boolean) {
        performanceMidi.foreground = value
        if (!value) {
            previewPlayer.setForeground(false)
            trXsAudioPlayer.stop()
        } else {
            previewPlayer.setForeground(true)
        }
    }

    fun cancelPendingSafPickers(reason: String) {
        pendingBatchFileExport = null
        pendingKitPack = null
        pendingTrXsExportKit = null
        pendingTrXsSdZip = null
        _state.update { it.copy(statusMessage = reason) }
    }

    fun notifyUsbMidiFailure(reason: String) {
        viewModelScope.launch { _state.update { it.copy(statusMessage = "ERR: MIDI CC $reason") } }
    }

    fun isHardwareMidiReady(): Boolean =
        _state.value.usbConnected || runCatching { midiTrigger.listOutputPorts().isNotEmpty() }.getOrDefault(false)

    val midiTrigger: Sp404MidiBackend = services.midiTrigger
    val powerMonitor: UsbPowerBackend = services.powerMonitor
    private val externalMidiInput = runCatching {
        services.performanceMidiInputFactory { status, key, value ->
            receivePerformance(status, key, value)
        }
    }.getOrNull()
    var lastMidiCcUndoKey: String? = null
    var lastMidiCcUndoAtMs: Long = 0L

    private val rollJobs = java.util.EnumMap<EngineTab, Job>(EngineTab::class.java)
    var drumRollJob: Job?
        get() = rollJobs[EngineTab.VA]
        set(value) { if (value == null) rollJobs.remove(EngineTab.VA) else rollJobs[EngineTab.VA] = value }
    var sub808RollJob: Job?
        get() = rollJobs[EngineTab.SUB808]
        set(value) { if (value == null) rollJobs.remove(EngineTab.SUB808) else rollJobs[EngineTab.SUB808] = value }
    var fmRollJob: Job?
        get() = rollJobs[EngineTab.FM]
        set(value) { if (value == null) rollJobs.remove(EngineTab.FM) else rollJobs[EngineTab.FM] = value }
    var modalRollJob: Job?
        get() = rollJobs[EngineTab.HYB]
        set(value) { if (value == null) rollJobs.remove(EngineTab.HYB) else rollJobs[EngineTab.HYB] = value }
    var chipRollJob: Job?
        get() = rollJobs[EngineTab.CHP]
        set(value) { if (value == null) rollJobs.remove(EngineTab.CHP) else rollJobs[EngineTab.CHP] = value }
    var additiveRollJob: Job?
        get() = rollJobs[EngineTab.ADD]
        set(value) { if (value == null) rollJobs.remove(EngineTab.ADD) else rollJobs[EngineTab.ADD] = value }
    var percRollJob: Job?
        get() = rollJobs[EngineTab.LAT]
        set(value) { if (value == null) rollJobs.remove(EngineTab.LAT) else rollJobs[EngineTab.LAT] = value }
    var bassDrumRollJob: Job?
        get() = rollJobs[EngineTab.BD]
        set(value) { if (value == null) rollJobs.remove(EngineTab.BD) else rollJobs[EngineTab.BD] = value }
    var snareDrumRollJob: Job?
        get() = rollJobs[EngineTab.SN]
        set(value) { if (value == null) rollJobs.remove(EngineTab.SN) else rollJobs[EngineTab.SN] = value }
    var cowbellAgogoRollJob: Job?
        get() = rollJobs[EngineTab.CB]
        set(value) { if (value == null) rollJobs.remove(EngineTab.CB) else rollJobs[EngineTab.CB] = value }
    var hiHatRollJob: Job?
        get() = rollJobs[EngineTab.HH]
        set(value) { if (value == null) rollJobs.remove(EngineTab.HH) else rollJobs[EngineTab.HH] = value }
    var handclapRollJob: Job?
        get() = rollJobs[EngineTab.HC]
        set(value) { if (value == null) rollJobs.remove(EngineTab.HC) else rollJobs[EngineTab.HC] = value }
    var skankRollJob: Job?
        get() = rollJobs[EngineTab.SK]
        set(value) { if (value == null) rollJobs.remove(EngineTab.SK) else rollJobs[EngineTab.SK] = value }
    var sfxRollJob: Job?
        get() = rollJobs[EngineTab.SFX]
        set(value) { if (value == null) rollJobs.remove(EngineTab.SFX) else rollJobs[EngineTab.SFX] = value }
    var arcadeRollJob: Job?
        get() = rollJobs[EngineTab.ARCADE]
        set(value) { if (value == null) rollJobs.remove(EngineTab.ARCADE) else rollJobs[EngineTab.ARCADE] = value }
    var glitchRollJob: Job?
        get() = rollJobs[EngineTab.GLITCH]
        set(value) { if (value == null) rollJobs.remove(EngineTab.GLITCH) else rollJobs[EngineTab.GLITCH] = value }
    var membraneRollJob: Job?
        get() = rollJobs[EngineTab.PRC]
        set(value) { if (value == null) rollJobs.remove(EngineTab.PRC) else rollJobs[EngineTab.PRC] = value }
    var africanPercRollJob: Job?
        get() = rollJobs[EngineTab.AFR]
        set(value) { if (value == null) rollJobs.remove(EngineTab.AFR) else rollJobs[EngineTab.AFR] = value }
    var asianPercRollJob: Job?
        get() = rollJobs[EngineTab.ASI]
        set(value) { if (value == null) rollJobs.remove(EngineTab.ASI) else rollJobs[EngineTab.ASI] = value }
    var malletRollJob: Job?
        get() = rollJobs[EngineTab.MLT]
        set(value) { if (value == null) rollJobs.remove(EngineTab.MLT) else rollJobs[EngineTab.MLT] = value }
    var vintageDrumRollJob: Job?
        get() = rollJobs[EngineTab.OLD]
        set(value) { if (value == null) rollJobs.remove(EngineTab.OLD) else rollJobs[EngineTab.OLD] = value }
    var tweakJob: Job? = null
    var vaultLoadJob: Job? = null
    private val vaultWrites = java.util.concurrent.ConcurrentHashMap.newKeySet<Job>()
    val vaultWritePending: Boolean get() = vaultWrites.isNotEmpty()

    internal fun launchVaultWrite(block: suspend CoroutineScope.() -> Unit) {
        val job = viewModelScope.launch(Dispatchers.IO, block = block)
        vaultWrites.add(job)
        job.invokeOnCompletion { vaultWrites.remove(job) }
    }

    var shareImportJob: Job? = null
    var smpPullJob: Job? = null
    var collectorReloadJob: Job? = null
    var mixtapeBuildJob: Job? = null
    val batchQueueJobs = mutableMapOf<Char, Job>()
    var sampleImportJob: Job? = null
    var sampleChopJob: Job? = null
    var chromaticJob: Job? = null
    val sampleChopLock = Mutex()
    @Volatile internal var startupRestoreJob: Job? = null
    @Volatile internal var deferredRestoreJob: Job? = null
    private val engineRestoreLock = Mutex()
    private val pendingEngineTabs: MutableSet<EngineTab> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private var savedEngineManifest: JSONObject? = null
    private var savedEngineTuning = KitTuning(36, MusicalScale.NATURAL_MINOR)
    var lastKitTab: Int = 0
    val padFlashJobs = mutableMapOf<Int, Job>()
    val trXsAudioPlayer: TrXsAudioBackend = services.trXsAudioFactory(previewPlayer)
    val rolandUsbMidi: TrXsMidiBackend = services.rolandUsbMidi
    val tr6sPersistRequests = Channel<Unit>(Channel.CONFLATED)
    val tr8sPersistRequests = Channel<Unit>(Channel.CONFLATED)
    var tr6sWriterJob: Job? = null
    var tr8sWriterJob: Job? = null
    internal val trXsWriteFailures = java.util.concurrent.ConcurrentHashMap.newKeySet<MachineType>()
    val tr6sUserTouched = java.util.concurrent.atomic.AtomicBoolean(false)
    val tr8sUserTouched = java.util.concurrent.atomic.AtomicBoolean(false)
    var trXsRestoreJob: Job? = null
    var trXsDspJob: Job? = null
    var trXsOpenJob: Job? = null
    var trXsSampleLoadJob: Job? = null
    var trXsFolderLoadJob: Job? = null
    var trXsShareJob: Job? = null
    var pendingTrXsExportKit: KitData? = null
    var pendingTrXsSdZip: KitData? = null

    private val rollGenerations = java.util.concurrent.ConcurrentHashMap<Int, java.util.concurrent.atomic.AtomicLong>()

    fun nextRollGeneration(tab: Int): Long =
        rollGenerations.computeIfAbsent(tab) { java.util.concurrent.atomic.AtomicLong(0L) }.incrementAndGet()

    fun isCurrentRollGeneration(tab: Int, gen: Long): Boolean =
        rollGenerations[tab]?.get() == gen

    fun cancelRollForTab(tab: Int) {
        rollGenerations.computeIfAbsent(tab) { java.util.concurrent.atomic.AtomicLong(0L) }.incrementAndGet()
        reshapeJobs.remove(tab)?.cancel()
        rollJobs.remove(EngineTab.fromTabId(tab) ?: EngineTab.VA)?.cancel()
    }

    private fun isTuningRerollTab(tab: Int): Boolean =
        EngineTab.fromTabId(tab)?.supportsTuningReroll == true

    var tabRestoreWaitJob: Job? = null
    val reshapeJobs = mutableMapOf<Int, Job>()
    private val livePadActivity = List(16) { MutableStateFlow(false) }
    private val livePadActivityFlows = livePadActivity.map { it.asStateFlow() }
    fun livePadActivity(index: Int): StateFlow<Boolean> = livePadActivityFlows[index]
    private val _liveTriggerStatus = MutableStateFlow<Pair<String, String>?>(null)
    val liveTriggerStatus: StateFlow<Pair<String, String>?> = _liveTriggerStatus.asStateFlow()

    internal fun setLiveTriggerStatus(message: String) {
        _liveTriggerStatus.value = _state.value.statusMessage to message
    }

    fun cancelPendingKitFileExport(reason: String) {
        pendingKitFileExport = null
        _state.update { it.copy(statusMessage = reason) }
    }

    val drumHistory = EngineHistory<KitFlavor>(MAX_HISTORY)
    val sub808History = EngineHistory<Sub808Genre>(MAX_HISTORY)
    val fmHistory = EngineHistory<FmDrumGenre>(MAX_HISTORY)
    val modalHistory = EngineHistory<HybridDrumGenre>(MAX_HISTORY)
    val chipHistory = EngineHistory<ChipDrumGenre>(MAX_HISTORY)
    val additiveHistory = EngineHistory<AdditiveDrumGenre>(MAX_HISTORY)
    val percHistory = EngineHistory<HandPercGenre>(MAX_HISTORY)
    val bassDrumHistory = EngineHistory<Unit>(MAX_HISTORY)
    val snareDrumHistory = EngineHistory<Unit>(MAX_HISTORY)
    val cowbellAgogoHistory = EngineHistory<Unit>(MAX_HISTORY)
    val hiHatHistory = EngineHistory<Unit>(MAX_HISTORY)
    val handclapHistory = EngineHistory<Unit>(MAX_HISTORY)
    val skankHistory = EngineHistory<ReggaeSkankGenre>(MAX_HISTORY)
    val sfxHistory = EngineHistory<SfxGenre>(MAX_HISTORY)
    val arcadeHistory = EngineHistory<ArcadeGenre>(MAX_HISTORY)
    val glitchHistory = EngineHistory<GlitchGenre>(MAX_HISTORY)
    val membraneHistory = EngineHistory<MembraneDrumGenre>(MAX_HISTORY)
    val africanPercHistory = EngineHistory<AfricanPercGenre>(MAX_HISTORY)
    val asianPercHistory = EngineHistory<AsianPercGenre>(MAX_HISTORY)
    val malletHistory = EngineHistory<MalletGenre>(MAX_HISTORY)
    val vintageDrumHistory = EngineHistory<VintageDrumGenre>(MAX_HISTORY)
    private val histories: java.util.EnumMap<EngineTab, EngineHistory<*>> =
        java.util.EnumMap<EngineTab, EngineHistory<*>>(EngineTab::class.java).apply {
            put(EngineTab.VA, drumHistory)
            put(EngineTab.SUB808, sub808History)
            put(EngineTab.FM, fmHistory)
            put(EngineTab.HYB, modalHistory)
            put(EngineTab.CHP, chipHistory)
            put(EngineTab.ADD, additiveHistory)
            put(EngineTab.LAT, percHistory)
            put(EngineTab.BD, bassDrumHistory)
            put(EngineTab.SN, snareDrumHistory)
            put(EngineTab.CB, cowbellAgogoHistory)
            put(EngineTab.HH, hiHatHistory)
            put(EngineTab.HC, handclapHistory)
            put(EngineTab.SK, skankHistory)
            put(EngineTab.SFX, sfxHistory)
            put(EngineTab.ARCADE, arcadeHistory)
            put(EngineTab.GLITCH, glitchHistory)
            put(EngineTab.PRC, membraneHistory)
            put(EngineTab.AFR, africanPercHistory)
            put(EngineTab.ASI, asianPercHistory)
            put(EngineTab.MLT, malletHistory)
            put(EngineTab.OLD, vintageDrumHistory)
        }

    internal fun historyForTab(tab: Int): EngineHistory<*> =
        histories.getValue(EngineTab.fromTabId(tab) ?: EngineTab.VA)

    data class UsbPermissionRequest(
        val device: UsbSamplerDevice,
        val token: String,
        val exportBank: Char?,
        val batchRequest: GeneratorUiState?,
        val scanBank: Char?,
        val requestedAtMs: Long = System.currentTimeMillis()
    )
    var blendPreviewJob: Job? = null
    var blendJob: Job? = null

    var pendingUsbPermission: UsbPermissionRequest? = null

    var pendingKitUsbExport: PendingKitUsbExport? = null
    var pendingKitFileExport: PendingKitFileExport? = null
    var pendingBatchFileExport: GeneratorUiState? = null
    var pendingKitPack: GeneratorUiState? = null
    val kitFilePickerRequests = Channel<Boolean>(Channel.CONFLATED)
    val kitFilePicker = kitFilePickerRequests.receiveAsFlow()
    val desktopPopupRequests = Channel<DesktopPopupRequest>(Channel.CONFLATED)
    val desktopPopupRequestFlow = desktopPopupRequests.receiveAsFlow()

    fun requestDesktopPopup(request: DesktopPopupRequest) {
        desktopPopupRequests.trySend(request)
    }

    fun isPadGridTab(tab: Int): Boolean = tab in VALID_ENGINE_TABS || tab == 20

    val _state = MutableStateFlow(
        GeneratorUiState(
            exportTarget = if (localFileExportOnly) UsbExportTarget.LOCAL_SD_ZIP else UsbExportTarget.DIRECT_BANK,
            exportUsb404Banks = !localFileExportOnly,
            asciiTheme = if (isDesktopPlatform) AsciiTheme.STUDIO_EMBER else AsciiTheme.PRISM
        )
    )
    val state: StateFlow<GeneratorUiState> = _state.asStateFlow()
    val sessionPersistence = SessionPersistenceCoordinator(
        storage = storage,
        saveRequest = { _state.value.toKitSaveRequest() },
        startupRestore = { startupRestoreJob },
        deferredRestore = { deferredRestoreJob }
    )
    val sessionIoScope get() = sessionPersistence.ioScope
    val sessionClosing get() = sessionPersistence.closing
    val sessionWriter get() = sessionPersistence.writer
    val persistenceLock get() = sessionPersistence.lock
    val sessionSaveFailed = sessionPersistence.saveFailed
    val sessionRecoveryArchived = sessionPersistence.recoveryArchived

    val availableDrumGenres: List<KitFlavor> =
        listOf(KitFlavor.TR808_FACTORY, KitFlavor.TR808_SHORT) + CuratedGenreSets.va808 +
            KitFlavor.TR909_FACTORY + CuratedGenreSets.va909 +
            listOf(KitFlavor.SDSV_CLASSIC, KitFlavor.SDSV_ELECTRO, KitFlavor.SDSV_SYNTHWAVE, KitFlavor.SDSV_INDUSTRIAL) +
            listOf(KitFlavor.TR606_CLASSIC, KitFlavor.TR606_ACID, KitFlavor.TR606_ELECTRO, KitFlavor.TR606_INDUSTRIAL)
    val available808Genres: List<Sub808Genre> = listOf(Sub808Genre.ANY) + CuratedGenreSets.sub808
    val availableFmGenres: List<FmDrumGenre> = listOf(FmDrumGenre.ANY) + CuratedGenreSets.fm
    val availableHybridGenres: List<HybridDrumGenre> = listOf(HybridDrumGenre.ANY) + CuratedGenreSets.hybrid
    val availableChipGenres: List<ChipDrumGenre> = ChipDrumGenre.entries.toList()
    val availableAdditiveGenres: List<AdditiveDrumGenre> = listOf(AdditiveDrumGenre.ANY) + CuratedGenreSets.additive
    val availablePercGenres: List<HandPercGenre> = HandPercGenre.entries.toList()
    val availableMembraneGenres: List<MembraneDrumGenre> = MembraneDrumGenre.entries.toList()
    val availableAfricanPercGenres: List<AfricanPercGenre> = AfricanPercGenre.entries.toList()
    val availableAsianPercGenres: List<AsianPercGenre> =
        AsianPercGenre.entries.filterNot { it == AsianPercGenre.ANY } + AsianPercGenre.ANY
    private val emptyMidiDevices = MutableStateFlow<List<String>>(emptyList())
    val connectedMidiInputDevices: StateFlow<List<String>>
        get() = externalMidiInput?.connectedDevices ?: emptyMidiDevices

    val availableMalletGenres: List<MalletGenre> = MalletGenre.entries.toList()

    init {
        viewModelScope.launch {
            powerMonitor.isPowerDrainWarningActive.collect { warn ->
                _state.update { it.copy(powerDrainWarning = warn) }
            }
        }
        viewModelScope.launch {
            state.map { current ->
                val pads = when (current.activeTab) {
                    0 -> current.drumPads
                    2 -> current.fmPads
                    3 -> current.modalPads
                    MalletBarSynth.TAB -> current.malletPads
                    else -> null
                }
                pads to if (pads != null) current.selectedPadIndex else -1
            }
                .distinctUntilChanged { previous, next -> previous.first === next.first && previous.second == next.second }
                .collect { (pads, selected) -> previewPlayer.prepareKit(pads.orEmpty().map { it.kitPad }, selected) }
        }
        refreshUsbStatus()
        runCatching { externalMidiInput?.start() }
        externalMidiInput?.let { midiIn ->
            viewModelScope.launch {
                midiIn.connectedDevices.collect { devices ->
                    if (devices.isNotEmpty()) {
                        performanceMidi.autoSelectForConnectedDevices(devices)
                    }
                }
            }
        }
        startTrXsAutosaveWritersImpl()
        loadTrXsAutosavesImpl()
        startupRestoreJob = sessionIoScope.launch {
            sessionPersistence.previousWriter?.join()
            val startupPair = sessionPersistence.loadStartupSnapshot()
            sessionPersistence.refreshRecoveryArchived()
            var migratedDesktopTheme = false
            if (startupPair != null) {
                val (restored, stateJson) = startupPair
                val restoredTheme = runCatching { AsciiTheme.valueOf(restored.asciiThemeName) }
                    .getOrDefault(AsciiTheme.PRISM)
                migratedDesktopTheme = isDesktopPlatform &&
                    restored.desktopThemeRevision < AsciiTheme.CURRENT_DESKTOP_THEME_REVISION &&
                    (restoredTheme == AsciiTheme.PRISM || restoredTheme == AsciiTheme.TR8S_MACHINE)
                val resDrum = restored.resolvedDrumGenre ?: (if (restored.selectedDrumGenre == KitFlavor.RANDOM) KitFlavor.TR808_TRAP_DRILL else restored.selectedDrumGenre)
                val res808 = restored.resolved808Genre ?: (if (restored.selected808Genre == Sub808Genre.ANY) Sub808Genre.TRAP_DRILL else restored.selected808Genre)
                val resFm = restored.resolvedFmGenre ?: (if (restored.selectedFmGenre == FmDrumGenre.ANY) FmDrumGenre.DIGITONE_CLUB else restored.selectedFmGenre)
                val resModal = restored.resolvedModalGenre ?: (if (restored.selectedModalGenre == ModalDrumGenre.ANY) ModalDrumGenre.AMAPIANO_LOG else restored.selectedModalGenre)
                val resHybrid = restored.resolvedHybridGenre ?: (if (restored.selectedHybridGenre == HybridDrumGenre.ANY) HybridDrumGenre.BOOM_BAP_NY else restored.selectedHybridGenre)
                val resChip = restored.resolvedChipGenre ?: (if (restored.selectedChipGenre == ChipDrumGenre.ANY) ChipDrumGenre.GAMEBOY_DMG else restored.selectedChipGenre)
                val resAdditive = restored.resolvedAdditiveGenre ?: (if (restored.selectedAdditiveGenre == AdditiveDrumGenre.ANY) AdditiveDrumGenre.CRYSTAL_GLASS else restored.selectedAdditiveGenre)
                val resPerc = restored.resolvedPercGenre ?: (if (restored.selectedPercGenre == HandPercGenre.ANY) HandPercGenre.SALSA_CUBANA else restored.selectedPercGenre)
                val resMembrane = restored.resolvedMembraneGenre ?: (if (restored.selectedMembraneGenre == MembraneDrumGenre.ANY) MembraneDrumGenre.TAIKO_CINEMA else restored.selectedMembraneGenre)
                val resAfricanPerc = restored.resolvedAfricanPercGenre ?: (if (restored.selectedAfricanPercGenre == AfricanPercGenre.ANY) AfricanPercGenre.WEST_AFRICAN_MANDE else restored.selectedAfricanPercGenre)
                val resAsianPerc = restored.resolvedAsianPercGenre ?: (if (restored.selectedAsianPercGenre == AsianPercGenre.ANY) AsianPercGenre.TAIKO_MATSURI else restored.selectedAsianPercGenre)
                val resMallet = restored.resolvedMalletGenre ?: (if (restored.selectedMalletGenre == MalletGenre.ANY) MalletGenre.CONCERT_MARIMBA else restored.selectedMalletGenre)
                val resSkank = restored.resolvedSkankGenre ?: (if (restored.selectedSkankGenre == ReggaeSkankGenre.ANY) ReggaeSkankGenre.GUITAR else restored.selectedSkankGenre)
                val resSfx = restored.resolvedSfxGenre ?: (if (restored.selectedSfxGenre == SfxGenre.ANY) SfxGenre.LASER else restored.selectedSfxGenre)
                val resArcade = restored.resolvedArcadeGenre ?: (if (restored.selectedArcadeGenre == ArcadeGenre.ANY) ArcadeGenre.ACTION else restored.selectedArcadeGenre)
                val resGlitch = restored.resolvedGlitchGenre ?: (if (restored.selectedGlitchGenre == GlitchGenre.ANY) GlitchGenre.MODEM else restored.selectedGlitchGenre)
                val resVintage = restored.resolvedVintageDrumGenre ?: (if (restored.selectedVintageDrumGenre == VintageDrumGenre.ANY) VintageDrumGenre.DMX_SYNTH else restored.selectedVintageDrumGenre)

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
                        selectedHybridGenre = restored.selectedHybridGenre,
                        resolvedHybridGenre = resHybrid,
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
                        bassDrumSeedHex = restored.bassDrumSeedHex,
                        snareDrumSeedHex = restored.snareDrumSeedHex,
                        cowbellAgogoSeedHex = restored.cowbellAgogoSeedHex,
                        hiHatSeedHex = restored.hiHatSeedHex,
                        handclapSeedHex = restored.handclapSeedHex,
                        skankSeedHex = restored.skankSeedHex,
                        selectedSkankGenre = restored.selectedSkankGenre,
                        resolvedSkankGenre = resSkank,
                        sfxSeedHex = restored.sfxSeedHex,
                        selectedSfxGenre = restored.selectedSfxGenre,
                        resolvedSfxGenre = resSfx,
                        arcadeSeedHex = restored.arcadeSeedHex,
                        selectedArcadeGenre = restored.selectedArcadeGenre,
                        resolvedArcadeGenre = resArcade,
                        glitchSeedHex = restored.glitchSeedHex,
                        selectedGlitchGenre = restored.selectedGlitchGenre,
                        resolvedGlitchGenre = resGlitch,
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
                        kitBpmOverride = restored.kitBpmOverride,
                        rootNote = restored.rootNote,
                        kitTuning = restored.kitTuning,
                        exportTarget = if (localFileExportOnly) UsbExportTarget.LOCAL_SD_ZIP else restored.exportTarget,
                        exportAsZip = restored.exportAsZip,
                        exportStereo = restored.exportStereo,
                        exportUsb404Banks = !localFileExportOnly && restored.exportUsb404Banks,
                        lastExportBank = restored.lastExportBank,
                        exportWavFormats = if (localFileExportOnly) {
                            restored.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }
                        } else restored.exportWavFormats,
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
                        asciiTheme = if (isDesktopPlatform) {
                            restoredTheme.restoredDesktopTheme(restored.desktopThemeRevision)
                        } else {
                            restoredTheme
                        },
                        hapticsEnabled = restored.hapticsEnabled,
                        statusMessage = if (restored.drumPads.size == 16) {
                            "RESTORED VA: ${restored.selectedDrumGenre.shortLabel.uppercase()} #${restored.drumSeedHex}"
                        } else {
                            "READY"
                        }
                    )
                }
                deferredRestoreJob = sessionIoScope.launch {
                    val def = try {
                        sessionPersistence.loadDeferredSnapshot(stateJson)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        _state.update { it.copy(statusMessage = "ERR: DEFERRED RESTORE FAILED") }
                        return@launch
                    }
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
            if (migratedDesktopTheme) persistAsync()
            viewModelScope.launch(Dispatchers.IO) {
                vaultCoordinator.refreshKits { kits ->
                    _state.update { it.copy(savedKits = kits) }
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) { exporter.recoverLocalZipExports() }
    }

    suspend fun <T> publishLocalZip(destination: PlatformZipDestination, render: (OutputStream) -> T): T {
        return try {
            exporter.publishLocalZip(destination, render)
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

    fun persistAsync() {
        sessionPersistence.requestPersist()
    }

    fun launchRender(block: suspend CoroutineScope.() -> Unit): Job =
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
            requested == EngineTab.TR_XS_TAB_ID || requested == EngineTab.SLICER_TAB_ID
        ) requested else 0
        val needsCollector = next == EngineTab.COLLECTOR_TAB_ID || next == EngineTab.SLICER_TAB_ID
        val engine = EngineTab.fromTabId(next)
        tabRestoreWaitJob?.cancel()
        val previousTab = _state.value.activeTab
        val needsEngine = engine != null &&
            engine in pendingEngineTabs &&
            _state.value.padsForTab(next).isEmpty()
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

    private fun activateTab(next: Int) {
        val previous = _state.value.activeTab
        viewModelScope.launch(Dispatchers.IO) { refreshUsbStatus() }
        if (next in VALID_ENGINE_TABS) {
            lastKitTab = next
        }
        if (previous == EngineTab.TR_XS_TAB_ID && next != EngineTab.TR_XS_TAB_ID) {
            trXsAudioPlayer.stop()
        }
        _state.update { current ->
            val msg = EngineTab.fromTabId(next)?.statusTextIn(current) ?: when (next) {
                20 -> {
                    val b = current.activeCollectorBankIndex + 1
                    val filled = current.currentCollectorBank.count { !it.isEmptyCollectorSlot() }
                    when {
                        current.currentCollectorBank.any { it.collectorMemoryDeferred } -> "PADS ON DISK. FREE UP [PADS] SPACE TO LOAD THEM."
                        current.currentCollectorBank.any { it.collectorRecovery != null } -> "ERR: [PADS] BANK $b HAS UNREADABLE AUDIO. FILES RETAINED."
                        else -> "PADS: BANK $b/${current.collectorBanks.size} ($filled/16)"
                    }
                }
                EngineTab.SLICER_TAB_ID -> current.importedSampleName.ifBlank { "SLICER • IMPORT AUDIO" }
                EngineTab.TR_XS_TAB_ID -> {
                    val kit = current.activeTrXsKit
                    "TR-Xs: ${kit.machine.displayName} '${kit.name}' (${kit.userSampleCount}/${kit.padCount})"
                }
                else -> current.statusMessage
            }
            livePadActivity.forEach { it.value = false }
            _liveTriggerStatus.value = null
            current.copy(
                activeTab = next,
                kitBpmOverride = null,
                statusMessage = msg
            )
        }
        rollIfMissingForTab(next)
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
            EngineTab.HYB -> install(modalHistory, current.modalSeedHex, current.resolvedHybridGenre) { it.copy(modalPads = pads) }
            EngineTab.CHP -> install(chipHistory, current.chipSeedHex, current.resolvedChipGenre) { it.copy(chipPads = pads) }
            EngineTab.ADD -> install(additiveHistory, current.additiveSeedHex, current.resolvedAdditiveGenre) { it.copy(additivePads = pads) }
            EngineTab.LAT -> install(percHistory, current.percSeedHex, current.resolvedPercGenre) { it.copy(percPads = pads) }
            EngineTab.BD -> install(bassDrumHistory, current.bassDrumSeedHex, Unit) { it.copy(bassDrumPads = pads) }
            EngineTab.SN -> install(snareDrumHistory, current.snareDrumSeedHex, Unit) { it.copy(snareDrumPads = pads) }
            EngineTab.CB -> install(cowbellAgogoHistory, current.cowbellAgogoSeedHex, Unit) { it.copy(cowbellAgogoPads = pads) }
            EngineTab.HH -> install(hiHatHistory, current.hiHatSeedHex, Unit) { it.copy(hiHatPads = pads) }
            EngineTab.HC -> install(handclapHistory, current.handclapSeedHex, Unit) { it.copy(handclapPads = pads) }
            EngineTab.SK -> install(skankHistory, current.skankSeedHex, current.resolvedSkankGenre) { it.copy(skankPads = pads) }
            EngineTab.SFX -> install(sfxHistory, current.sfxSeedHex, current.resolvedSfxGenre) { it.copy(sfxPads = pads) }
            EngineTab.ARCADE -> install(arcadeHistory, current.arcadeSeedHex, current.resolvedArcadeGenre) { it.copy(arcadePads = pads) }
            EngineTab.GLITCH -> install(glitchHistory, current.glitchSeedHex, current.resolvedGlitchGenre) { it.copy(glitchPads = pads) }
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
                val message = if (tab == EngineTab.HYB.tabId)
                    "HYB BANK INCOMPATIBLE OR UNREADABLE. ROLL A NEW HYB KIT."
                else "ERR: BANK AUDIO UNREADABLE. SAVED FILES RETAINED."
                _state.update { it.copy(statusMessage = message) }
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
            DrumHitBank.BASS_DRUM.tab -> if (st.bassDrumPads.size != 16) rollBassDrumKit(initial = true)
            DrumHitBank.SNARE_DRUM.tab -> if (st.snareDrumPads.size != 16) rollSnareDrumKit(initial = true)
            DrumHitBank.COWBELL.tab -> if (st.cowbellAgogoPads.size != 16) rollCowbellAgogoKit(initial = true)
            DrumHitBank.HI_HAT.tab -> if (st.hiHatPads.size != 16) rollHiHatKit(initial = true)
            DrumHitBank.HANDCLAP.tab -> if (st.handclapPads.size != 16) rollHandclapKit(initial = true)
            ReggaeSkankSynth.TAB -> if (st.skankPads.size != 16) rollSkankKit(initial = true)
            SfxSynth.TAB -> if (st.sfxPads.size != 16) rollSfxKit(initial = true)
            ArcadeSynth.TAB -> if (st.arcadePads.size != 16) rollArcadeKit(initial = true)
            GlitchSynth.TAB -> if (st.glitchPads.size != 16) rollGlitchKit(initial = true)
            12 -> if (st.membranePads.size != 16) rollMembraneKit(initial = true)
            17 -> if (st.africanPercPads.size != 16) rollAfricanPercKit(initial = true)
            18 -> if (st.asianPercPads.size != 16) rollAsianPercKit(initial = true)
            MalletBarSynth.TAB -> if (st.malletPads.size != 16) rollMalletKit(initial = true)
            VintageDrumSynth.TAB -> if (st.vintageDrumPads.size != 16) rollVintageDrumKit(initial = true)
        }
    }


    fun selectDrumGenre(genre: KitFlavor) {
        cancelRollForTab(0)
        tweakJob?.cancel()
        clearPadUndoForTab(0)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.drumPads else current.drumPads.map { it.copy(isLocked = false) }
            current.copy(selectedDrumGenre = genre, drumPads = updatedPads, kitBpmOverride = null, statusMessage = "VA GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollDrumKit() else persistAsync()
    }

    fun select808Genre(genre: Sub808Genre) {
        cancelRollForTab(1)
        tweakJob?.cancel()
        clearPadUndoForTab(1)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.sub808Pads else current.sub808Pads.map { it.copy(isLocked = false) }
            current.copy(selected808Genre = genre, sub808Pads = updatedPads, kitBpmOverride = null, statusMessage = "808 GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) roll808Kit() else persistAsync()
    }

    fun selectFmGenre(genre: FmDrumGenre) {
        cancelRollForTab(2)
        tweakJob?.cancel()
        clearPadUndoForTab(2)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.fmPads else current.fmPads.map { it.copy(isLocked = false) }
            current.copy(selectedFmGenre = genre, fmPads = updatedPads, kitBpmOverride = null, statusMessage = "FM GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollFmKit() else persistAsync()
    }

    fun selectHybridGenre(genre: HybridDrumGenre) {
        cancelRollForTab(3)
        tweakJob?.cancel()
        clearPadUndoForTab(3)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.modalPads else current.modalPads.map { it.copy(isLocked = false) }
            current.copy(selectedHybridGenre = genre, modalPads = updatedPads, kitBpmOverride = null, statusMessage = "HYB GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollModalKit() else persistAsync()
    }

    fun selectChipGenre(genre: ChipDrumGenre) {
        cancelRollForTab(4)
        tweakJob?.cancel()
        clearPadUndoForTab(4)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.chipPads else current.chipPads.map { it.copy(isLocked = false) }
            current.copy(selectedChipGenre = genre, chipPads = updatedPads, kitBpmOverride = null, statusMessage = "CHP GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollChipKit() else persistAsync()
    }

    fun selectAdditiveGenre(genre: AdditiveDrumGenre) {
        cancelRollForTab(5)
        tweakJob?.cancel()
        clearPadUndoForTab(5)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.additivePads else current.additivePads.map { it.copy(isLocked = false) }
            current.copy(selectedAdditiveGenre = genre, additivePads = updatedPads, kitBpmOverride = null, statusMessage = "ADD GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollAdditiveKit() else persistAsync()
    }

    fun selectPercGenre(genre: HandPercGenre) {
        cancelRollForTab(7)
        tweakJob?.cancel()
        clearPadUndoForTab(7)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.percPads else current.percPads.map { it.copy(isLocked = false) }
            current.copy(selectedPercGenre = genre, percPads = updatedPads, kitBpmOverride = null, statusMessage = "LAT GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollPercKit() else persistAsync()
    }



    fun selectMembraneGenre(genre: MembraneDrumGenre) {
        cancelRollForTab(12)
        tweakJob?.cancel()
        clearPadUndoForTab(12)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.membranePads else current.membranePads.map { it.copy(isLocked = false) }
            current.copy(selectedMembraneGenre = genre, membranePads = updatedPads, kitBpmOverride = null, statusMessage = "PRC GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollMembraneKit() else persistAsync()
    }

    fun selectAfricanPercGenre(genre: AfricanPercGenre) {
        cancelRollForTab(17)
        tweakJob?.cancel()
        clearPadUndoForTab(17)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.africanPercPads else current.africanPercPads.map { it.copy(isLocked = false) }
            current.copy(selectedAfricanPercGenre = genre, africanPercPads = updatedPads, kitBpmOverride = null, statusMessage = "AFR GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollAfricanPercKit() else persistAsync()
    }

    fun selectAsianPercGenre(genre: AsianPercGenre) {
        cancelRollForTab(18)
        tweakJob?.cancel()
        clearPadUndoForTab(18)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.asianPercPads else current.asianPercPads.map { it.copy(isLocked = false) }
            current.copy(selectedAsianPercGenre = genre, asianPercPads = updatedPads, kitBpmOverride = null, statusMessage = "ASI GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollAsianPercKit() else persistAsync()
    }

    fun selectMalletGenre(genre: MalletGenre) {
        cancelRollForTab(MalletBarSynth.TAB)
        tweakJob?.cancel()
        clearPadUndoForTab(MalletBarSynth.TAB)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.malletPads else current.malletPads.map { it.copy(isLocked = false) }
            current.copy(selectedMalletGenre = genre, malletPads = updatedPads, kitBpmOverride = null, statusMessage = "MLT GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollMalletKit() else persistAsync()
    }

    fun selectSkankGenre(genre: ReggaeSkankGenre) {
        cancelRollForTab(ReggaeSkankSynth.TAB)
        tweakJob?.cancel()
        clearPadUndoForTab(ReggaeSkankSynth.TAB)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.skankPads else current.skankPads.map { it.copy(isLocked = false) }
            current.copy(selectedSkankGenre = genre, skankPads = updatedPads, kitBpmOverride = null, statusMessage = "SK GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollSkankKit() else persistAsync()
    }

    fun selectSfxGenre(genre: SfxGenre) {
        cancelRollForTab(SfxSynth.TAB)
        tweakJob?.cancel()
        clearPadUndoForTab(SfxSynth.TAB)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.sfxPads else current.sfxPads.map { it.copy(isLocked = false) }
            current.copy(selectedSfxGenre = genre, sfxPads = updatedPads, kitBpmOverride = null, statusMessage = "SFX GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollSfxKit() else persistAsync()
    }

    fun selectArcadeGenre(genre: ArcadeGenre) {
        cancelRollForTab(ArcadeSynth.TAB)
        tweakJob?.cancel()
        clearPadUndoForTab(ArcadeSynth.TAB)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.arcadePads else current.arcadePads.map { it.copy(isLocked = false) }
            current.copy(selectedArcadeGenre = genre, arcadePads = updatedPads, kitBpmOverride = null, statusMessage = "FX2 GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollArcadeKit() else persistAsync()
    }

    fun selectGlitchGenre(genre: GlitchGenre) {
        cancelRollForTab(GlitchSynth.TAB)
        tweakJob?.cancel()
        clearPadUndoForTab(GlitchSynth.TAB)
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.glitchPads else current.glitchPads.map { it.copy(isLocked = false) }
            current.copy(selectedGlitchGenre = genre, glitchPads = updatedPads, kitBpmOverride = null, statusMessage = "FX3 GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollGlitchKit() else persistAsync()
    }

    fun selectVintageDrumGenre(genre: VintageDrumGenre) {
        cancelRollForTab(VintageDrumSynth.TAB)
        tweakJob?.cancel()
        clearPadUndoForTab(VintageDrumSynth.TAB)
        val current = _state.value
        val prevMachine = current.selectedVintageDrumGenre.machineGroup ?: current.resolvedVintageDrumGenre.machineGroup
        val keepLocks = current.keepLocksOnGenreChange && prevMachine != null && prevMachine == genre.machineGroup
        _state.update {
            it.copy(
                selectedVintageDrumGenre = genre,
                kitBpmOverride = null,
                statusMessage = "LOADING ${genre.shortLabel.uppercase()}..."
            )
        }
        rollVintageDrumKit(initial = !keepLocks)
    }

    fun selectScale(scale: MusicalScale) {
        val st = _state.value
        val effectiveTab = st.activeTab.takeIf { isPadGridTab(it) } ?: lastKitTab
        val vaFixedTuning = effectiveTab == 0 && st.selectedDrumGenre.rhythmModel != VaRhythmModel.VA
        val shouldRoll = st.autoRollOnGenreChange && effectiveTab != 20 && effectiveTab != VintageDrumSynth.TAB && !vaFixedTuning
        if (shouldRoll && isTuningRerollTab(effectiveTab)) cancelRollForTab(effectiveTab)
        _state.update { current ->
            current.copy(selectedScale = scale, statusMessage = "SCALE: ${scale.shortAsciiLabel()}")
        }
        if (shouldRoll) rollActiveKit() else persistAsync()
    }

    fun applyDetectedKey(rootNote: Int, scale: MusicalScale) {
        val clamped = 36 + ((rootNote % 12) + 12) % 12
        _state.update { current ->
            current.copy(
                rootNote = clamped,
                selectedScale = scale,
                statusMessage = "KEY LOCKED: ${Sub808Synth.noteName(clamped)} (${scale.shortAsciiLabel()})"
            )
        }
        persistAsync()
    }

    fun cycleRootNote() {
        val st = _state.value
        val effectiveTab = st.activeTab.takeIf { isPadGridTab(it) } ?: lastKitTab
        val vaFixedTuning = effectiveTab == 0 && st.selectedDrumGenre.rhythmModel != VaRhythmModel.VA
        val shouldRoll = st.autoRollOnGenreChange && effectiveTab != 20 && effectiveTab != VintageDrumSynth.TAB && !vaFixedTuning
        if (shouldRoll && isTuningRerollTab(effectiveTab)) cancelRollForTab(effectiveTab)
        val nextNote = if (st.rootNote >= 47) 36 else st.rootNote + 1
        _state.update { current ->
            current.copy(
                rootNote = nextNote,
                statusMessage = "KEY: ${Sub808Synth.noteName(nextNote)} (${current.selectedScale.shortAsciiLabel()})"
            )
        }
        if (shouldRoll) rollActiveKit() else persistAsync()
    }

    fun toggleActivePadLock(padIndex: Int) {
        if (_state.value.isExporting) return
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
                    current.copy(modalPads = updated, statusMessage = "HYB PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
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
                ReggaeSkankSynth.TAB -> {
                    val updated = current.skankPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    skankHistory.updateCurrentPads(updated)
                    val lockLabel = if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"
                    current.copy(skankPads = updated, statusMessage = "SK PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, lockLabel, updated.count { it.isLocked }))
                }
                SfxSynth.TAB -> {
                    val updated = current.sfxPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    sfxHistory.updateCurrentPads(updated)
                    val lockLabel = if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"
                    current.copy(sfxPads = updated, statusMessage = "SFX PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, lockLabel, updated.count { it.isLocked }))
                }
                ArcadeSynth.TAB -> {
                    val updated = current.arcadePads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    arcadeHistory.updateCurrentPads(updated)
                    val lockLabel = if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"
                    current.copy(arcadePads = updated, statusMessage = "FX2 PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, lockLabel, updated.count { it.isLocked }))
                }
                GlitchSynth.TAB -> {
                    val updated = current.glitchPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    glitchHistory.updateCurrentPads(updated)
                    val lockLabel = if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"
                    current.copy(glitchPads = updated, statusMessage = "FX3 PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, lockLabel, updated.count { it.isLocked }))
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
            val deferredKeys = engineRestoreLock.withLock {
                pendingUnlockAllTabs.addAll(pendingEngineTabs)
                pendingEngineTabs.map { it.storageKey }.toSet()
            }
            unlockLoadedPads(deferredKeys)
        }
    }

    private fun unlockLoadedPads(deferredKeys: Set<String>) {
        _state.update { current ->
            val u0 = current.drumPads.map { it.copy(isLocked = false) }
            val u1 = current.sub808Pads.map { it.copy(isLocked = false) }
            val u2 = current.fmPads.map { it.copy(isLocked = false) }
            val u3 = current.modalPads.map { it.copy(isLocked = false) }
            val u4 = current.chipPads.map { it.copy(isLocked = false) }
            val u5 = current.additivePads.map { it.copy(isLocked = false) }
            val u7 = current.percPads.map { it.copy(isLocked = false) }
            val unlockedBassDrum = current.bassDrumPads.map { it.copy(isLocked = false) }
            val unlockedSnareDrum = current.snareDrumPads.map { it.copy(isLocked = false) }
            val unlockedCowbellAgogo = current.cowbellAgogoPads.map { it.copy(isLocked = false) }
            val unlockedHiHat = current.hiHatPads.map { it.copy(isLocked = false) }
            val unlockedHandclap = current.handclapPads.map { it.copy(isLocked = false) }
            val unlockedSkank = current.skankPads.map { it.copy(isLocked = false) }
            val unlockedSfx = current.sfxPads.map { it.copy(isLocked = false) }
            val unlockedArcade = current.arcadePads.map { it.copy(isLocked = false) }
            val unlockedGlitch = current.glitchPads.map { it.copy(isLocked = false) }
            val u12 = current.membranePads.map { it.copy(isLocked = false) }
            val u17 = current.africanPercPads.map { it.copy(isLocked = false) }
            val u18 = current.asianPercPads.map { it.copy(isLocked = false) }
            val uMallet = current.malletPads.map { it.copy(isLocked = false) }
            val uVintage = current.vintageDrumPads.map { it.copy(isLocked = false) }
            val uCollector = current.collectorBanks.map { bank ->
                bank.map { slot ->
                    val recovery = slot.collectorRecovery?.let { JSONObject(it).put("isLocked", false).toString() }
                    slot.copy(isLocked = false, collectorRecovery = recovery)
                }
            }
            drumHistory.updateCurrentPads(u0)
            sub808History.updateCurrentPads(u1)
            fmHistory.updateCurrentPads(u2)
            modalHistory.updateCurrentPads(u3)
            chipHistory.updateCurrentPads(u4)
            additiveHistory.updateCurrentPads(u5)
            percHistory.updateCurrentPads(u7)
            bassDrumHistory.updateCurrentPads(unlockedBassDrum)
            snareDrumHistory.updateCurrentPads(unlockedSnareDrum)
            cowbellAgogoHistory.updateCurrentPads(unlockedCowbellAgogo)
            hiHatHistory.updateCurrentPads(unlockedHiHat)
            handclapHistory.updateCurrentPads(unlockedHandclap)
            skankHistory.updateCurrentPads(unlockedSkank)
            sfxHistory.updateCurrentPads(unlockedSfx)
            arcadeHistory.updateCurrentPads(unlockedArcade)
            glitchHistory.updateCurrentPads(unlockedGlitch)
            membraneHistory.updateCurrentPads(u12)
            africanPercHistory.updateCurrentPads(u17)
            asianPercHistory.updateCurrentPads(u18)
            malletHistory.updateCurrentPads(uMallet)
            vintageDrumHistory.updateCurrentPads(uVintage)
            current.copy(
                unlockDeferredBankKeys = deferredKeys,
                drumPads = u0,
                sub808Pads = u1,
                fmPads = u2,
                modalPads = u3,
                chipPads = u4,
                additivePads = u5,
                percPads = u7,
                bassDrumPads = unlockedBassDrum,
                snareDrumPads = unlockedSnareDrum,
                cowbellAgogoPads = unlockedCowbellAgogo,
                hiHatPads = unlockedHiHat,
                handclapPads = unlockedHandclap,
                skankPads = unlockedSkank,
                sfxPads = unlockedSfx,
                arcadePads = unlockedArcade,
                glitchPads = unlockedGlitch,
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

    fun collectorPcmAvailable(state: GeneratorUiState): Long =
        (LocalKitStorage.COLLECTOR_PCM_LIMIT_BYTES - collectorPcmBytes(state.collectorBanks)).coerceAtLeast(0)

    fun collectorPcmBytes(banks: List<List<PadSlotUi>>): Long =
        banks.sumOf { bank -> bank.sumOf { LocalKitStorage.collectorPadPcmBytes(it.kitPad) } }

    fun collectorGrowthError(): String? =
        if (startupRestoreJob?.isCompleted != true || deferredRestoreJob?.isCompleted == false) {
            "WAIT FOR [PADS] RESTORE TO FINISH"
        } else null

    fun GeneratorUiState.withCollectorAudio(banks: List<List<PadSlotUi>>, message: String): GeneratorUiState {
        val error = collectorGrowthError() ?: if (collectorPcmBytes(banks) > LocalKitStorage.COLLECTOR_PCM_LIMIT_BYTES) {
            "ERR: [PADS] AUDIO LIMIT (48 MIB). EXPORT OR FREE A BANK."
        } else null
        return if (error == null) copy(collectorBanks = banks, statusMessage = message) else copy(statusMessage = error)
    }

    fun placeSlotsIntoCollectorBank(slots: List<PadSlotUi>, statusMessage: String): Boolean {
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


    fun previewActivePad(padIndex: Int, velocity: Int = 127) {
        val current = _state.value
        val slot = current.activePads.getOrNull(padIndex) ?: return
        if (slot.isEmptyCollectorSlot()) {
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
            return
        }
        previewPlayer.playPad(
            slot.kitPad, current.activeTab * 16 + padIndex,
            velocity = if (slot.kitPad.malletPatch?.refined == true || slot.kitPad.fmPatch?.refined == true ||
                slot.kitPad.renderRecipe?.profile?.expressive == true) velocity else 127
        )

        current.midiLiveTarget.bankIndex?.let { bankIdx ->
            midiTrigger.triggerPad(padIndex = padIndex, bankIndex = bankIdx)
        }

        flashPad(padIndex, slot.kitPad.name)
    }

    fun flashPad(padIndex: Int, padName: String = "") {
        val activity = livePadActivity.getOrNull(padIndex) ?: return
        padFlashJobs[padIndex]?.cancel()
        lateinit var job: Job
        job = viewModelScope.launch {
            try {
                activity.value = true
                val cur = _state.value
                if (cur.selectedPadIndex != padIndex) {
                    _state.update { it.copy(selectedPadIndex = padIndex) }
                }
                if (!cur.isExporting) {
                    _liveTriggerStatus.value = cur.statusMessage to "TRIG %02d: %s".format(Locale.ROOT, padIndex + 1, padName.uppercase())
                }
                delay(115)
                activity.value = false
            } finally {
                if (padFlashJobs[padIndex] === job) padFlashJobs.remove(padIndex)
            }
        }
        padFlashJobs[padIndex] = job
    }

    fun tryBeginExport(statusMessage: String): Boolean {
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

    fun padsForTab(st: GeneratorUiState, tab: Int, collectorBankIdx: Int = st.activeCollectorBankIndex): List<PadSlotUi> =
        if (tab == EngineTab.COLLECTOR_TAB_ID) st.collectorBanks.getOrNull(collectorBankIdx) ?: emptyList()
        else (EngineTab.fromTabId(tab) ?: EngineTab.VA).padsIn(st)

    fun updateHistoryForTab(tab: Int, pads: List<PadSlotUi>) {
        if (tab == EngineTab.COLLECTOR_TAB_ID) return
        histories[EngineTab.fromTabId(tab) ?: EngineTab.VA]?.updateCurrentPads(pads)
    }

    internal val padHistory = PadHistoryStore()


    // === DELEGATED ROLLING, VAULT, EXPORT, COLLECTOR & SLICER API ===
    fun rollActiveKit() = rollActiveKitImpl()
    fun rollDrumKit(initial: Boolean = false) = rollDrumKitImpl(initial)
    fun roll808Kit(initial: Boolean = false) = roll808KitImpl(initial)
    fun rollFmKit(initial: Boolean = false) = rollFmKitImpl(initial)
    fun rollModalKit(initial: Boolean = false) = rollModalKitImpl(initial)
    fun rollChipKit(initial: Boolean = false) = rollChipKitImpl(initial)
    fun rollAdditiveKit(initial: Boolean = false) = rollAdditiveKitImpl(initial)
    fun rollPercKit(initial: Boolean = false) = rollPercKitImpl(initial)
    fun rollMembraneKit(initial: Boolean = false) = rollMembraneKitImpl(initial)
    fun rollAfricanPercKit(initial: Boolean = false) = rollAfricanPercKitImpl(initial)
    fun rollAsianPercKit(initial: Boolean = false) = rollAsianPercKitImpl(initial)
    fun rollMalletKit(initial: Boolean = false) = rollMalletKitImpl(initial)
    fun rollVintageDrumKit(initial: Boolean = false) = rollVintageDrumKitImpl(initial)
    fun stepPrevKit() = stepPrevKitImpl()
    fun stepNextKit() = stepNextKitImpl()
    fun morphWithVaultKit(kit: SavedUserKit) = morphWithVaultKitImpl(kit)
    fun morphWithPrevHistory() = morphWithPrevHistoryImpl()
    fun writeVaultBackup(sink: PlatformZipDestination?) = writeVaultBackupImpl(sink)
    fun restoreVault(source: PlatformDocumentSource?) = restoreVaultImpl(source)
    fun buildActiveKitShareCode(current: GeneratorUiState): String = buildActiveKitShareCodeImpl(current)
    fun prepareActiveKitPack(): String? = prepareActiveKitPackImpl()
    fun writeActiveKitPack(sink: PlatformZipDestination?) = writeActiveKitPackImpl(sink)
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
    fun selectExportTargetProfile(profile: ExportTargetProfile) = selectExportTargetProfileImpl(profile)
    fun toggleExportSamplerFormat(format: MultiSamplerFormat) = toggleExportSamplerFormatImpl(format)
    fun setExportSamplerFormats(formats: Set<MultiSamplerFormat>) = setExportSamplerFormatsImpl(formats)
    fun setExportChainSampleRate(sampleRate: Int) = setExportChainSampleRateImpl(sampleRate)
    fun toggleExportChainIncludeWavs() = toggleExportChainIncludeWavsImpl()
    fun requestKitExport(
        bank: Char,
        exportUsb: Boolean,
        exportFile: Boolean,
        directSlots: DirectRouting? = null,
        onNeedUsbPermission: (UsbSamplerDevice) -> Unit
    ) = requestKitExportImpl(bank, exportUsb, exportFile, directSlots, onNeedUsbPermission)
    fun requestSampleChainExport(bank: Char = _state.value.lastExportBank ?: 'A') = requestSampleChainExportImpl(bank)
    fun generateChromaticBankToCollector(padIndex: Int = _state.value.selectedPadIndex) = generateChromaticBankToCollectorImpl(padIndex)
    fun exportChromaticBankZip(padIndex: Int = _state.value.selectedPadIndex) = exportChromaticBankZipImpl(padIndex)
    fun finishKitUsbPermission(bank: Char, device: UsbSamplerDevice?) = finishKitUsbPermissionImpl(bank, device)
    fun writeUnzippedKitToFolder(folder: PlatformFolderDestination?) = writeUnzippedKitToFolderImpl(folder)
    fun writeBatchUnzippedToFolder(folder: PlatformFolderDestination?) = writeBatchUnzippedToFolderImpl(folder)
    fun prepareBatchFolderExport() = prepareBatchFolderExportImpl()
    fun prepareBatchZipFilename(): String = prepareBatchZipFilenameImpl()
    fun writeBatchZip(destination: PlatformZipDestination?) = writeBatchZipImpl(destination)
    fun resumeBatchUsbExport(device: UsbSamplerDevice, request: GeneratorUiState) {
        exportBatchQueueToSp404Impl(device, { notifyUsbPermissionDenied() }, request)
    }

    fun exportBatchQueueToSp404(authorizedDevice: UsbSamplerDevice? = null, onNeedUsbPermission: (UsbSamplerDevice) -> Unit) = exportBatchQueueToSp404Impl(authorizedDevice, onNeedUsbPermission)
    fun preparedLocalZipFilename(): String? = preparedLocalZipFilenameImpl()
    fun writeLocalZip(destination: PlatformZipDestination?) = writeLocalZipImpl(destination)
    fun togglePreviewAudioRouting() = togglePreviewAudioRoutingImpl()
    fun refreshUsbStatus() = refreshUsbStatusImpl()
    fun cycleLiveMacroFilter() = cycleLiveMacroFilterImpl()
    fun listMidiOutputPorts(): List<String> = midiTrigger.listOutputPorts()
    fun selectedMidiOutputPortName(): String? = midiTrigger.selectedOutputPortName()
    fun selectMidiOutputPort(portName: String?) = midiTrigger.selectOutputPort(portName)
    fun listAudioOutputDevices(): List<String> = services.audioBridge.listOutputDevices()
    fun selectedAudioOutputDeviceName(): String? = services.audioBridge.selectedOutputDeviceName()
    fun selectAudioOutputDevice(deviceName: String?) {
        services.audioBridge.selectOutputDevice(deviceName)
        previewPlayer.refreshOutputDevice()
    }
    fun selectPadForTweaking(padIndex: Int) {
        _state.update { it.copy(selectedPadIndex = padIndex.coerceIn(0, 15)) }
    }
    fun rerollPadForActions(padIndex: Int) = rerollPad(padIndex)
    fun mutatePadForActions(padIndex: Int) = mutatePad(padIndex)
    fun tweakSelectedPadEngineParameter(parameter: Int, delta: Float) =
        tweakSelectedPadEngineParameterImpl(parameter, delta)
    fun refreshIoDevices() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { externalMidiInput?.start() }
            val audioDevice = services.audioBridge.selectedOutputDeviceName()
            services.audioBridge.selectOutputDevice(audioDevice)
            previewPlayer.refreshOutputDevice()
            midiTrigger.ensureConnected()
        }
    }
    fun toggleHardwareBusFx(bus: Sp404FxBus) = toggleHardwareBusFxImpl(bus)
    fun sendHardwareBusFxParam(bus: Sp404FxBus, paramIdx: Int, value: Int) = sendHardwareBusFxParamImpl(bus, paramIdx, value)
    fun setHardwareBankVolume(bankIdx: Int, level: Int) = setHardwareBankVolumeImpl(bankIdx, level)
    fun triggerChromaticNote(note: Int, velocity: Int = 120) = triggerChromaticNoteImpl(note, velocity)
    fun selectHardwareInspectBank(bankChar: Char) = selectHardwareInspectBankImpl(bankChar)
    fun scanHardwareBank(bankChar: Char, authorizedDevice: UsbSamplerDevice? = null, onNeedUsbPermission: (UsbSamplerDevice) -> Unit) = scanHardwareBankImpl(bankChar, authorizedDevice, onNeedUsbPermission)
    fun pullSp404SmpBankFromFolder(folder: PlatformFolderDestination?, bankChar: Char = _state.value.hardwareInspectBank) =
        pullSp404SmpBankFromFolderImpl(folder, bankChar)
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
    fun convertActiveTrXsKit(source: KitData, target: KitData) = convertActiveTrXsKitImpl(source, target)
    fun clearActiveTrXsKit() = clearActiveTrXsKitImpl()
    fun prepareTrXsKitSave(): String? = prepareTrXsKitSaveImpl()
    fun prepareTrXsSdZipExport(): String? = prepareTrXsSdZipExportImpl()
    fun openTrXsKit(source: PlatformDocumentSource?, switchToTrXsTab: Boolean = false) =
        openTrXsKitImpl(source, switchToTrXsTab)
    fun saveTrXsKit(sink: PlatformDocumentSink?) = saveTrXsKitImpl(sink)
    fun exportTrXsSdZip(sink: PlatformDocumentSink?) = exportTrXsSdZipImpl(sink)
    fun buildTrXsShareZip(onReady: (java.io.File, KitData) -> Unit) = buildTrXsShareZipImpl(onReady)
    fun loadTrXsSample(source: PlatformDocumentSource?) = loadTrXsSampleImpl(source)
    fun loadTrXsSampleFolder(folder: PlatformFolderSource?) = loadTrXsSampleFolderImpl(folder)
    fun cycleHardwareInspectBank() {
        val banks = ('A'..'J').toList()
        _state.update { cur ->
            val idx = banks.indexOf(cur.hardwareInspectBank).coerceAtLeast(0)
            val next = banks[(idx + 1) % banks.size]
            cur.copy(hardwareInspectBank = next, hardwareInspectResults = emptyList(), statusMessage = "SD PULL BANK: [$next]")
        }
    }
    fun selectCollectorBank(bankIndex: Int) = selectCollectorBankImpl(bankIndex)
    fun cycleCollectorBank() = cycleCollectorBankImpl()
    fun clearCollectorBank(bankIndex: Int = _state.value.activeCollectorBankIndex) = clearCollectorBankImpl(bankIndex)
    fun cancelBlendPreview() {
        blendPreviewJob?.cancel()
        blendPreviewJob = null
    }

    fun previewBlendedPad(transientPad: KitPad, bodyPad: KitPad, config: PadBlendConfig) = previewBlendedPadImpl(transientPad, bodyPad, config)
    fun commitBlendedPad(
        transientPad: KitPad,
        bodyPad: KitPad,
        targetSlotIndex: Int,
        config: PadBlendConfig,
        customName: String = ""
    ) = commitBlendedPadImpl(transientPad, bodyPad, targetSlotIndex, config, customName)
    fun importAudioSample(source: PlatformDocumentSource?) = importAudioSampleImpl(source)
    fun importAudioFiles(files: List<PlatformDocumentSource>) {
        if (files.size <= 1 || _state.value.activeTab != EngineTab.SLICER_TAB_ID) importAudioSample(files.firstOrNull())
        else importAudioSampleImpl(files.first(), files)
    }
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
            val nextExportTarget = when {
                localFileExportOnly -> UsbExportTarget.LOCAL_SD_ZIP
                it.isExporting -> it.exportTarget
                else -> exportTarget
            }
            val enteringLocalSd = nextExportTarget == UsbExportTarget.LOCAL_SD_ZIP && it.exportTarget != nextExportTarget
            it.copy(
                exportTarget = nextExportTarget,
                exportAsZip = if (enteringLocalSd) false else it.exportAsZip,
                exportWavFormats = if (enteringLocalSd) {
                    it.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }
                } else it.exportWavFormats,
                busFxMode = if (it.isExporting) it.busFxMode else busFxMode,
                midiLiveTarget = midiLiveTarget,
                tailLimitMode = if (it.isExporting) it.tailLimitMode else tailLimitMode,
                dynamicsMode = if (it.isExporting) it.dynamicsMode else dynamicsMode,
                masterColorMode = if (it.isExporting) it.masterColorMode else masterColorMode,
                orientationMode = orientationMode,
                hardwareInspectResults = if (!it.isExporting && targetProject != it.targetProject) emptyList() else it.hardwareInspectResults,
                targetProject = if (it.isExporting) it.targetProject else targetProject.coerceIn(1, 16),
                rootNote = if (it.isExporting) it.rootNote else clampedRoot,
                selectedScale = if (it.isExporting) it.selectedScale else selectedScale,
                keepLocksOnGenreChange = keepLocks,
                autoRollOnGenreChange = autoRoll,
                asciiTheme = theme,
                hapticsEnabled = haptics
            )
        }
        if (midiLiveTarget != prevMidi) {
            if (midiLiveTarget == UsbMidiLiveTarget.OFF) {
                midiTrigger.disconnect()
            } else {
                midiTrigger.ensureConnected()
            }
        }
        val exportingNow = _state.value.isExporting
        val effectiveTab = _state.value.activeTab.takeIf { isPadGridTab(it) } ?: lastKitTab
        val shapingChanged = !exportingNow && (masterColorMode != prevColor || tailLimitMode != prevTail || dynamicsMode != prevDynamics)
        val tuningChanged = !exportingNow && (clampedRoot != prevRoot || selectedScale != prevScale)
        val needsTuningReroll = tuningChanged && effectiveTab !in setOf(VintageDrumSynth.TAB, EngineTab.COLLECTOR_TAB_ID)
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
        persistAsync()
        val engineTab = EngineTab.fromTabId(tab)
        val seedHex = engineTab?.seedHexIn(current) ?: "4040"
        val seedInt = seedHex.toLongOrNull(16)?.toInt() ?: 404
        val dyn = current.dynamicsMode
        val tail = current.tailLimitMode
        val color = current.masterColorMode
        val displayTag = engineTab?.statusTag ?: "KIT"
        _state.update { it.copy(statusMessage = "RESHAPING $displayTag (${color.label})...") }
        reshapeJobs[tab] = launchRender launch@{
            var input = existing
            while (true) {
                ensureActive()
                val sourcePads = input.map { slot ->
                    val kp = slot.kitPad
                    if (KitShaper.hasPatch(kp)) kp.copy(preserveRenderedAudio = false) else kp
                }
                val shaped = shapeBank(sourcePads, dyn, tail, seedInt, color, maxParallelism = renderParallelism())
                val retry = withContext(Dispatchers.Main.immediate) {
                    ensureActive()
                    var mergedSlots: List<PadSlotUi> = emptyList()
                    var applied = false
                    _state.update { st ->
                        applied = false
                        val live = st.padsForTab(tab)
                        // Keep lock changes, but render again if the source audio changed.
                        if (live.size != input.size || live.indices.any { live[it].kitPad !== input[it].kitPad }) {
                            return@update st
                        }
                        val updatedSlots = live.mapIndexed { idx, slot -> slot.copy(kitPad = shaped[idx]) }
                        mergedSlots = updatedSlots
                        applied = true
                        val next = engineTab?.withPads(st, updatedSlots) ?: st
                        if (st.activeTab != tab) next else next.copy(statusMessage = "RESHAPED $displayTag #$seedHex [${color.label}]")
                    }
                    if (applied) {
                        clearPadUndoForTab(tab)
                        updateHistoryForTab(tab, mergedSlots)
                        persistAsync()
                        null
                    } else {
                        _state.value.padsForTab(tab).takeIf { it.size == 16 }
                    }
                }
                input = retry ?: break
            }
        }
    }

    private val released = java.util.concurrent.atomic.AtomicBoolean(false)

    fun setStatusMessage(message: String) {
        _state.update { it.copy(statusMessage = message) }
    }

    suspend fun awaitPendingSaves(): Boolean {
        val midiSaved = performanceMidi.awaitPendingSave()
        closeSaveChannels()
        val writers = listOfNotNull(sessionPersistence.writer, tr6sWriterJob, tr8sWriterJob)
        writers.forEach { it.join() }
        return midiSaved && writers.none { it.isCancelled } && !sessionSaveFailed.value && trXsWriteFailures.isEmpty()
    }

    private fun closeSaveChannels() {
        sessionPersistence.close()
        markClosingTrXsWritersImpl()
        tr6sPersistRequests.close()
        tr8sPersistRequests.close()
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        runCatching { externalMidiInput?.close() }
        if (!sessionClosing.isCompleted) closeSaveChannels()
        trXsDspJob?.cancel()
        trXsOpenJob?.cancel()
        trXsSampleLoadJob?.cancel()
        trXsFolderLoadJob?.cancel()
        trXsShareJob?.cancel()
        // Both restores run on sessionIoScope. The final save must wait for them to finish.
        tabRestoreWaitJob?.cancel()
        reshapeJobs.values.forEach { it.cancel() }
        rollJobs.values.forEach { it.cancel() }
        rollJobs.clear()
        tweakJob?.cancel()
        vaultLoadJob?.cancel()
        shareImportJob?.cancel()
        smpPullJob?.cancel()
        collectorReloadJob?.cancel()
        mixtapeBuildJob?.cancel()
        sampleImportJob?.cancel()
        sampleChopJob?.cancel()
        chromaticJob?.cancel()
        cancelBlendPreview()
        blendJob?.cancel()
        padFlashJobs.values.forEach { it.cancel() }
        padFlashJobs.clear()
        batchQueueJobs.values.forEach { it.cancel() }
        batchQueueJobs.clear()
        previewPlayer.shutdown()
        trXsAudioPlayer.release()
        midiTrigger.close()
        powerMonitor.cleanup()
    }

    fun stagePadWavForDrag(padIndex: Int): String? {
        val snapshot = _state.value
        val slot = snapshot.activePads.getOrNull(padIndex) ?: return null
        if (slot.isEmptyCollectorSlot()) return null
        return runCatching {
            com.dedanche.sp404companion.core.usb.OutboundWavStager.stagePadWav(
                cacheDir = paths.cacheDir,
                pad = slot.kitPad,
                padIndex = padIndex,
                exportStereo = snapshot.exportStereo
            )
        }.getOrNull()
    }

    fun stageActiveKitWavFilesForDrag(): List<String> {
        val snapshot = _state.value
        val tab = resolveExportTab(snapshot)
        val exportState = if (tab == snapshot.activeTab) snapshot else snapshot.copy(activeTab = tab)
        val slots = exportState.activePads
        if (slots.size != 16 || slots.any { it.collectorRecovery != null || it.collectorMemoryDeferred }) return emptyList()
        val pads = slots.map { it.kitPad }
        if (pads.none { it.pcm.isNotEmpty() }) return emptyList()
        val bankChar = if (tab == 20) 'A' + exportState.activeCollectorBankIndex.coerceIn(0, 9) else exportState.lastExportBank ?: 'A'
        val folderName = buildKitFolderName(bankChar, tab, exportState, exportState.activeCollectorBankIndex)
        return runCatching {
            com.dedanche.sp404companion.core.usb.OutboundWavStager.stageKitWavFiles(
                cacheDir = paths.cacheDir,
                folderName = folderName,
                pads = pads,
                exportStereo = exportState.exportStereo
            )
        }.getOrDefault(emptyList())
    }

    fun stageActiveKitZipForDrag(): String? {
        val snapshot = _state.value
        val tab = resolveExportTab(snapshot)
        val exportState = if (tab == snapshot.activeTab) snapshot else snapshot.copy(activeTab = tab)
        val slots = exportState.activePads
        if (slots.size != 16 || slots.any { it.collectorRecovery != null || it.collectorMemoryDeferred }) return null
        val pads = slots.map { it.kitPad }
        if (pads.none { it.pcm.isNotEmpty() }) return null
        val bankChar = if (tab == 20) 'A' + exportState.activeCollectorBankIndex.coerceIn(0, 9) else exportState.lastExportBank ?: 'A'
        val baseName = buildKitFolderName(bankChar, tab, exportState, exportState.activeCollectorBankIndex)
        val formats = exportState.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }
        val extraTag = formats.joinToString(",") { it.shortTag } + if (exportState.exportStereo) "|S" else "|M"
        return runCatching {
            val contentHash = com.dedanche.sp404companion.core.usb.OutboundWavStager.hashKitKey(
                pads = pads,
                exportStereo = exportState.exportStereo,
                extraTag = extraTag
            )
            com.dedanche.sp404companion.core.usb.OutboundWavStager.stageKitZip(
                cacheDir = paths.cacheDir,
                zipFileName = "$baseName.zip",
                contentHash = contentHash
            ) { out ->
                com.dedanche.sp404companion.core.usb.Sp404LocalZipBuilder.exportLocalZip(
                    outputStream = out,
                    bankChar = bankChar,
                    genreTag = baseName,
                    suggestedBpm = exportState.activeBpm,
                    pads = pads,
                    formats = formats,
                    exportStereo = exportState.exportStereo,
                    shapingConfig = buildShapingConfig(exportState, tab),
                    reserveExportSequenceStart = { 1L }
                )
            }
        }.getOrNull()
    }

    fun stageActiveTrXsKitZipForDrag(): String? {
        val kit = _state.value.activeTrXsKit.deepCopy()
        if (kit.userSampleCount == 0 || kit.exceedsKitLimit) return null
        val safe = kit.name.trim().replace(Regex("[^A-Za-z0-9_\\-]+"), "_").trim('_').ifEmpty { "USER_KIT" }
        val tag = if (kit.machine == MachineType.TR_6S) "TR6S" else "TR8S"
        return runCatching {
            com.dedanche.sp404companion.core.usb.OutboundWavStager.stageKitZip(
                cacheDir = paths.cacheDir,
                zipFileName = "${safe}_${tag}_SD.zip"
            ) { out ->
                com.dedanche.sp404companion.core.trxs.FormatT8kT6k.exportSdCardZip(kit, out, includeWavs = true)
            }
        }.getOrNull()
    }

    inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Result.failure(t)
        }
}
