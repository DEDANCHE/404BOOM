package com.dedanche.sp404companion.ui.viewmodel

import android.app.Application
import android.content.pm.ActivityInfo
import android.hardware.usb.UsbDevice
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dedanche.sp404companion.core.audio.AsciiGrooveSequencer
import com.dedanche.sp404companion.core.audio.VoiceArticulation
import com.dedanche.sp404companion.core.audio.articulation
import com.dedanche.sp404companion.core.audio.articulations
import com.dedanche.sp404companion.core.audio.voice
import com.dedanche.sp404companion.core.audio.AudioDecoder
import com.dedanche.sp404companion.core.audio.BiquadFilter
import com.dedanche.sp404companion.core.audio.ChipDrumGenre
import com.dedanche.sp404companion.core.audio.ChipDrumSynth
import com.dedanche.sp404companion.core.audio.DriveCharacter
import com.dedanche.sp404companion.core.audio.DrumSynth
import com.dedanche.sp404companion.core.audio.FmDrumGenre
import com.dedanche.sp404companion.core.audio.FmDrumSynth
import com.dedanche.sp404companion.core.audio.HybridKitGenre
import com.dedanche.sp404companion.core.audio.HybridKitGenerator
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitFlavor
import com.dedanche.sp404companion.core.audio.KitGenerator
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MasterColorProcessor
import com.dedanche.sp404companion.core.audio.ModalDrumGenre
import com.dedanche.sp404companion.core.audio.ModalDrumSynth
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.GroovePattern
import com.dedanche.sp404companion.core.audio.GroovePreset
import com.dedanche.sp404companion.core.audio.PadPreviewPlayer
import com.dedanche.sp404companion.core.audio.PreviewAudioRouting
import com.dedanche.sp404companion.core.audio.PdGrainDrumSynth
import com.dedanche.sp404companion.core.audio.PdGrainGenre
import com.dedanche.sp404companion.core.audio.ResonantSvf
import com.dedanche.sp404companion.core.audio.Sub808Genre
import com.dedanche.sp404companion.core.audio.Sub808KitGenerator
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.core.audio.SynthAudioCommon
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.suggestedBpm
import com.dedanche.sp404companion.core.audio.validated
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.core.storage.SavedUserKit
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.Sp404UsbBankExporter
import com.dedanche.sp404companion.core.usb.Sp404UsbMidiTrigger
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import com.dedanche.sp404companion.core.usb.UsbPowerMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

enum class AsciiTheme(
    val label: String,
    val fgHex: Long,
    val bgHex: Long,
    val dimHex: Long,
    val accentHex: Long = fgHex,
    val padPaletteHex: List<Long> = emptyList()
) {
    SP404_MKII(
        label = "SP-404 MKII",
        fgHex = 0xFFFF7A00,
        bgHex = 0xFF141619,
        dimHex = 0xFFB86B28,
        accentHex = 0xFF00E5FF
    ),
    BW(
        label = "B&W MONO",
        fgHex = 0xFFFFFFFF,
        bgHex = 0xFF000000,
        dimHex = 0xFF9E9E9E,
        accentHex = 0xFFFFFFFF
    ),
    PRISM(
        label = "PRISM",
        fgHex = 0xFFF5F5FA,
        bgHex = 0xFF09090E,
        dimHex = 0xFF9A9AB8,
        accentHex = 0xFFFF4081,
        padPaletteHex = listOf(
            0xFFFF4560,
            0xFFFF9100,
            0xFFFFD600,
            0xFF00E676,
            0xFF4D94FF,
            0xFFE040FB
        )
    ),
    BLUE(
        label = "CYBER BLUE",
        fgHex = 0xFF38C6FF,
        bgHex = 0xFF030A14,
        dimHex = 0xFF4F93C2,
        accentHex = 0xFF80D8FF
    ),
    GREEN(
        label = "PHOSPHOR GREEN",
        fgHex = 0xFF33FF66,
        bgHex = 0xFF040A06,
        dimHex = 0xFF3BB35C,
        accentHex = 0xFF69F0AE
    ),
    AMBER(
        label = "AMBER CRT",
        fgHex = 0xFFFFB000,
        bgHex = 0xFF0A0804,
        dimHex = 0xFFB88628,
        accentHex = 0xFFFFCA28
    ),
    PINK(
        label = "NEON PINK",
        fgHex = 0xFFFF66B2,
        bgHex = 0xFF10040B,
        dimHex = 0xFFC05C8E,
        accentHex = 0xFFFF9CE3
    ),
    PURPLE(
        label = "ULTRAVIOLET",
        fgHex = 0xFFB87CFF,
        bgHex = 0xFF090412,
        dimHex = 0xFF8C66C4,
        accentHex = 0xFFD9B8FF
    ),
    BROWN(
        label = "ESPRESSO",
        fgHex = 0xFFD99B66,
        bgHex = 0xFF120B07,
        dimHex = 0xFF9E6E47,
        accentHex = 0xFFFFC18A
    )
}

enum class ScreenOrientationMode(val label: String, val activityOrientation: Int) {
    AUTO("AUTO ROTATE", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
    PORTRAIT("PORTRAIT", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
    LANDSCAPE("LANDSCAPE", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
}

fun MusicalScale.shortAsciiLabel(): String = when (this) {
    MusicalScale.NATURAL_MINOR -> "NAT MINOR"
    MusicalScale.MINOR_PENTATONIC -> "PENTATONIC"
    MusicalScale.HARMONIC_MINOR -> "HARM MINOR"
    MusicalScale.PHRYGIAN -> "PHRYGIAN"
    MusicalScale.DORIAN -> "DORIAN"
    MusicalScale.BLUES_MINOR -> "MIN BLUES"
    MusicalScale.HIRAJOSHI -> "HIRAJOSHI"
    MusicalScale.MAJOR -> "MAJOR"
    MusicalScale.CHROMATIC -> "CHROMATIC"
}

fun KitPad.telemetrySummary(): String = when {
    drumPatch != null -> "%dHZ | %dMS | %.1fK | DRV %d%%".format(
        Locale.ROOT,
        drumPatch.pitchHz.roundToInt(),
        drumPatch.decayMs.roundToInt(),
        drumPatch.toneHz / 1000f,
        (drumPatch.drive * 100f).roundToInt()
    )
    sub808Patch != null -> "%s (%dHZ) | %dMS | DRV %d%%".format(
        Locale.ROOT,
        Sub808Synth.noteName(sub808Patch.rootNote),
        Sub808Synth.noteToHz(sub808Patch.rootNote, sub808Patch.tuneCents).roundToInt(),
        sub808Patch.decayMs.roundToInt(),
        (sub808Patch.drive * 100f).roundToInt()
    )
    fmPatch != null -> "%dHZ | %dMS | %.1fK | DRV %d%%".format(
        Locale.ROOT,
        fmPatch.carrierHz.roundToInt(),
        fmPatch.decayMs.roundToInt(),
        fmPatch.toneHz / 1000f,
        (fmPatch.drive * 100f).roundToInt()
    )
    modalPatch != null -> "%dHZ | %dMS | %.1fK | DRV %d%%".format(
        Locale.ROOT,
        modalPatch.fundamentalHz.roundToInt(),
        modalPatch.decayMs.roundToInt(),
        modalPatch.toneHz / 1000f,
        (modalPatch.drive * 100f).roundToInt()
    )
    chipPatch != null -> "%dHZ | %dMS | %.1fK | DRV %d%%".format(
        Locale.ROOT,
        chipPatch.baseHz.roundToInt(),
        chipPatch.decayMs.roundToInt(),
        chipPatch.toneHz / 1000f,
        (chipPatch.drive * 100f).roundToInt()
    )
    pdGrainPatch != null -> "%dHZ | %dMS | %.1fK | DRV %d%%".format(
        Locale.ROOT,
        pdGrainPatch.carrierHz.roundToInt(),
        pdGrainPatch.decayMs.roundToInt(),
        pdGrainPatch.toneHz / 1000f,
        (pdGrainPatch.drive * 100f).roundToInt()
    )
    else -> "%dMS | PCM".format(Locale.ROOT, (pcm.size * 1000) / DrumSynth.SAMPLE_RATE)
}

data class TweakDisplayValues(
    val pit: String,
    val dec: String,
    val ton: String,
    val drv: String,
    val pnc: String,
    val res: String
)

private fun formatCompactHz(hz: Float): String =
    if (hz >= 1000f) "%.1fk".format(Locale.ROOT, hz / 1000f) else "%d".format(Locale.ROOT, hz.roundToInt())

private fun formatCompactMs(ms: Float): String =
    if (ms >= 1000f) "%.1fs".format(Locale.ROOT, ms / 1000f) else "%d".format(Locale.ROOT, ms.roundToInt())

fun KitPad.tweakDisplayValues(): TweakDisplayValues = when {
    drumPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(drumPatch.pitchHz),
        dec = formatCompactMs(drumPatch.decayMs),
        ton = formatCompactHz(drumPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (drumPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (drumPatch.transientPunch * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, drumPatch.resonance)
    )
    sub808Patch != null -> TweakDisplayValues(
        pit = Sub808Synth.noteName(sub808Patch.rootNote),
        dec = formatCompactMs(sub808Patch.decayMs),
        ton = formatCompactHz(sub808Patch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (sub808Patch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (sub808Patch.transientPunch * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, sub808Patch.resonance)
    )
    fmPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(fmPatch.carrierHz),
        dec = formatCompactMs(fmPatch.decayMs),
        ton = formatCompactHz(fmPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (fmPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (fmPatch.transientPunch * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, fmPatch.resonance)
    )
    modalPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(modalPatch.fundamentalHz),
        dec = formatCompactMs(modalPatch.decayMs),
        ton = formatCompactHz(modalPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (modalPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (modalPatch.transientPunch * 100f).roundToInt()),
        res = "Q%d".format(Locale.ROOT, modalPatch.resonanceQ.roundToInt())
    )
    chipPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(chipPatch.baseHz),
        dec = formatCompactMs(chipPatch.decayMs),
        ton = formatCompactHz(chipPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (chipPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (chipPatch.transientPunch * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, chipPatch.resonance)
    )
    pdGrainPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(pdGrainPatch.carrierHz),
        dec = formatCompactMs(pdGrainPatch.decayMs),
        ton = formatCompactHz(pdGrainPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (pdGrainPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (pdGrainPatch.transientPunch * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, pdGrainPatch.resonance)
    )
    else -> TweakDisplayValues(
        pit = "PCM",
        dec = "%d".format(Locale.ROOT, (pcm.size * 1000) / DrumSynth.SAMPLE_RATE),
        ton = "---",
        drv = "---",
        pnc = "---",
        res = "---"
    )
}

data class PadSlotUi(
    val index: Int,
    val kitPad: KitPad,
    val isLocked: Boolean = false
)

private data class KitHistoryEntry<G>(
    val seedHex: String,
    val genre: G,
    val pads: List<PadSlotUi>
)

data class GeneratorUiState(
    val activeTab: Int = 0, // 0=VA, 1=808, 2=FM, 3=MDL, 4=CHP, 5=GRN, 6=HYB, 7=OPT
    // Tab 0: Virtual Analog Drum Synth State
    val selectedDrumGenre: KitFlavor = KitFlavor.TRAP_DRILL,
    val resolvedDrumGenre: KitFlavor = KitFlavor.TRAP_DRILL,
    val drumSeedHex: String = "0404",
    val drumPads: List<PadSlotUi> = emptyList(),
    val canPrevDrumKit: Boolean = false,
    val canNextDrumKit: Boolean = false,
    // Tab 1: 808 Sub Bass State
    val selected808Genre: Sub808Genre = Sub808Genre.TRAP_DRILL,
    val resolved808Genre: Sub808Genre = Sub808Genre.TRAP_DRILL,
    val sub808SeedHex: String = "0808",
    val sub808Pads: List<PadSlotUi> = emptyList(),
    val canPrev808Kit: Boolean = false,
    val canNext808Kit: Boolean = false,
    // Tab 2: FM Drum Synth State
    val selectedFmGenre: FmDrumGenre = FmDrumGenre.DIGITONE_CLUB,
    val resolvedFmGenre: FmDrumGenre = FmDrumGenre.DIGITONE_CLUB,
    val fmSeedHex: String = "0F04",
    val fmPads: List<PadSlotUi> = emptyList(),
    val canPrevFmKit: Boolean = false,
    val canNextFmKit: Boolean = false,
    // Tab 3: Physical Modeling Modal Engine State
    val selectedModalGenre: ModalDrumGenre = ModalDrumGenre.AMAPIANO_LOG,
    val resolvedModalGenre: ModalDrumGenre = ModalDrumGenre.AMAPIANO_LOG,
    val modalSeedHex: String = "0D04",
    val modalPads: List<PadSlotUi> = emptyList(),
    val canPrevModalKit: Boolean = false,
    val canNextModalKit: Boolean = false,
    // Tab 4: 8-Bit Chiptune / PSG & LFSR Engine State
    val selectedChipGenre: ChipDrumGenre = ChipDrumGenre.GAMEBOY_DMG,
    val resolvedChipGenre: ChipDrumGenre = ChipDrumGenre.GAMEBOY_DMG,
    val chipSeedHex: String = "0C04",
    val chipPads: List<PadSlotUi> = emptyList(),
    val canPrevChipKit: Boolean = false,
    val canNextChipKit: Boolean = false,
    // Tab 5: Phase-Distortion & Micro-Grain Engine State
    val selectedPdGenre: PdGrainGenre = PdGrainGenre.CASIO_CZ_CLASSIC,
    val resolvedPdGenre: PdGrainGenre = PdGrainGenre.CASIO_CZ_CLASSIC,
    val pdSeedHex: String = "0604",
    val pdPads: List<PadSlotUi> = emptyList(),
    val canPrevPdKit: Boolean = false,
    val canNextPdKit: Boolean = false,
    // Tab 6: Cross-Engine Hybrid Kit Mode State
    val selectedHybridGenre: HybridKitGenre = HybridKitGenre.TRAP_DRILL_HYBRID,
    val resolvedHybridGenre: HybridKitGenre = HybridKitGenre.TRAP_DRILL_HYBRID,
    val hybridSeedHex: String = "0704",
    val hybridPads: List<PadSlotUi> = emptyList(),
    val canPrevHybridKit: Boolean = false,
    val canNextHybridKit: Boolean = false,
    // 16-Step ASCII Groove Auditioner & Pattern Grid State
    val isGroovePlaying: Boolean = false,
    val currentGrooveStep: Int = -1,
    val grooveBpmOverride: Int? = null,
    val groovePreset: GroovePreset = GroovePreset.AUTO,
    val grooveSwingOverride: Int? = null,
    val customGrooveSteps: List<List<Int>>? = null,
    val showGrooveGrid: Boolean = false,
    val selectedPadIndex: Int = 0,
    val showPadTweak: Boolean = true,
    // Shared Runtime & Options
    val selectedScale: MusicalScale = MusicalScale.NATURAL_MINOR,
    val rootNote: Int = 36, // C2 (36..47)
    val activePadIndices: Set<Int> = emptySet(),
    val usbConnected: Boolean = false,
    val powerDrainWarning: Boolean = false,
    val isExporting: Boolean = false,
    val statusMessage: String = "READY",
    val exportTarget: UsbExportTarget = UsbExportTarget.DIRECT_BANK,
    val exportUsb404Banks: Boolean = true,
    val exportWavFormats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
    val exportAsZip: Boolean = true,
    val busFxMode: BusFxRoutingMode = BusFxRoutingMode.AUTO_MIX,
    val midiLiveTarget: UsbMidiLiveTarget = UsbMidiLiveTarget.OFF,
    val tailLimitMode: TailLimitMode = TailLimitMode.FULL,
    val dynamicsMode: KitDynamicsMode = KitDynamicsMode.HARD_127,
    val masterColorMode: MasterColorMode = MasterColorMode.CLEAN,
    val orientationMode: ScreenOrientationMode = ScreenOrientationMode.AUTO,
    val targetProject: Int = 1, // 1..16
    val keepLocksOnGenreChange: Boolean = true,
    val autoRollOnGenreChange: Boolean = true,
    val asciiTheme: AsciiTheme = AsciiTheme.SP404_MKII,
    val hapticsEnabled: Boolean = true,
    val previewAudioRouting: PreviewAudioRouting = PreviewAudioRouting.PHONE_LOCAL,
    // Custom User Kit Vault & Share Code State
    val savedKits: List<SavedUserKit> = emptyList(),
    // Multi-Bank Batch Queue State (Bank 'A'..'J' -> BatchBankEntry)
    val batchQueue: Map<Char, BatchBankEntry> = emptyMap()
) {
    val is808Tab: Boolean get() = activeTab == 1
    val isFmTab: Boolean get() = activeTab == 2
    val isModalTab: Boolean get() = activeTab == 3
    val isChipTab: Boolean get() = activeTab == 4
    val isPdTab: Boolean get() = activeTab == 5
    val isHybridTab: Boolean get() = activeTab == 6

    val activeBpm: Int
        get() = grooveBpmOverride ?: when (activeTab) {
            1 -> resolved808Genre.suggestedBpm()
            2 -> resolvedFmGenre.suggestedBpm()
            3 -> resolvedModalGenre.suggestedBpm()
            4 -> resolvedChipGenre.suggestedBpm()
            5 -> resolvedPdGenre.suggestedBpm()
            6 -> resolvedHybridGenre.suggestedBpm()
            else -> resolvedDrumGenre.suggestedBpm()
        }

    val activePads: List<PadSlotUi>
        get() = when (activeTab) {
            1 -> sub808Pads
            2 -> fmPads
            3 -> modalPads
            4 -> chipPads
            5 -> pdPads
            6 -> hybridPads
            else -> drumPads
        }
    val canPrevActive: Boolean
        get() = when (activeTab) {
            1 -> canPrev808Kit
            2 -> canPrevFmKit
            3 -> canPrevModalKit
            4 -> canPrevChipKit
            5 -> canPrevPdKit
            6 -> canPrevHybridKit
            else -> canPrevDrumKit
        }
    val canNextActive: Boolean
        get() = when (activeTab) {
            1 -> canNext808Kit
            2 -> canNextFmKit
            3 -> canNextModalKit
            4 -> canNextChipKit
            5 -> canNextPdKit
            6 -> canNextHybridKit
            else -> canNextDrumKit
        }
}

private class EngineHistory<G>(private val maxEntries: Int = 5) {
    private val entries = ArrayList<KitHistoryEntry<G>>(maxEntries)
    private var cursor = -1

    @Synchronized
    fun push(seedHex: String, genre: G, pads: List<PadSlotUi>): Pair<Boolean, Boolean> {
        while (entries.size > cursor + 1) entries.removeAt(entries.lastIndex)
        if (entries.size >= maxEntries) entries.removeAt(0)
        entries.add(KitHistoryEntry(seedHex, genre, pads))
        cursor = entries.lastIndex
        return (cursor > 0) to (cursor < entries.lastIndex)
    }

    @Synchronized
    fun updateCurrentPads(pads: List<PadSlotUi>) {
        if (cursor in entries.indices) {
            entries[cursor] = entries[cursor].copy(pads = pads)
        }
    }

    @Synchronized
    fun prevPads(): List<PadSlotUi>? = if (cursor > 0) entries[cursor - 1].pads else null

    @Synchronized
    fun stepPrev(): Triple<KitHistoryEntry<G>, Boolean, Boolean>? {
        if (cursor <= 0) return null
        cursor--
        return Triple(entries[cursor], cursor > 0, cursor < entries.lastIndex)
    }

    @Synchronized
    fun stepNext(): Triple<KitHistoryEntry<G>, Boolean, Boolean>? {
        if (cursor >= entries.lastIndex) return null
        cursor++
        return Triple(entries[cursor], cursor > 0, cursor < entries.lastIndex)
    }
}

class RandomPadGeneratorViewModel(app: Application) : AndroidViewModel(app) {
    companion object {
        private const val MAX_HISTORY = 5
    }

    private val exporter = Sp404UsbBankExporter(app)
    private val storage = LocalKitStorage(app)
    private val vaultStorage = PresetVaultStorage(app)
    private val previewPlayer = PadPreviewPlayer(viewModelScope, app)
    val previewPeakLevel: StateFlow<Float> = previewPlayer.peakLevel
    val previewPerformance = previewPlayer.settings

    fun setPreviewPerformance(live808: Boolean? = null, legato: Boolean? = null, hold: Boolean? = null) {
        previewPlayer.setPerformance(live808, legato, hold)
    }

    fun releasePreviewPad(padIndex: Int) {
        previewPlayer.noteOff(_state.value.activeTab * 16 + padIndex)
    }
    private val midiTrigger = Sp404UsbMidiTrigger(app, viewModelScope)
    private val powerMonitor = UsbPowerMonitor(app)

    private var drumRollJob: Job? = null
    private var sub808RollJob: Job? = null
    private var fmRollJob: Job? = null
    private var modalRollJob: Job? = null
    private var chipRollJob: Job? = null
    private var pdRollJob: Job? = null
    private var hybridRollJob: Job? = null
    private var grooveJob: Job? = null
    private var tweakJob: Job? = null
    private var persistJob: Job? = null
    private var lastKitTab: Int = 0
    private val padFlashJobs = mutableMapOf<Int, Job>()

    private val drumHistory = EngineHistory<KitFlavor>(MAX_HISTORY)
    private val sub808History = EngineHistory<Sub808Genre>(MAX_HISTORY)
    private val fmHistory = EngineHistory<FmDrumGenre>(MAX_HISTORY)
    private val modalHistory = EngineHistory<ModalDrumGenre>(MAX_HISTORY)
    private val chipHistory = EngineHistory<ChipDrumGenre>(MAX_HISTORY)
    private val pdHistory = EngineHistory<PdGrainGenre>(MAX_HISTORY)
    private val hybridHistory = EngineHistory<HybridKitGenre>(MAX_HISTORY)

    private var pendingLocalZipBank: Char = 'A'
    private var pendingLocalZipTab: Int = 0

    private val _state = MutableStateFlow(GeneratorUiState())
    val state: StateFlow<GeneratorUiState> = _state.asStateFlow()

    val availableDrumGenres: List<KitFlavor> = KitFlavor.entries.toList()
    val available808Genres: List<Sub808Genre> = Sub808Genre.entries.toList()
    val availableFmGenres: List<FmDrumGenre> = FmDrumGenre.entries.toList()
    val availableModalGenres: List<ModalDrumGenre> = ModalDrumGenre.entries.toList()
    val availableChipGenres: List<ChipDrumGenre> = ChipDrumGenre.entries.toList()
    val availablePdGenres: List<PdGrainGenre> = PdGrainGenre.entries.toList()
    val availableHybridGenres: List<HybridKitGenre> = HybridKitGenre.entries.toList()

    init {
        viewModelScope.launch {
            powerMonitor.isPowerDrainWarningActive.collect { warn ->
                _state.update { it.copy(powerDrainWarning = warn) }
            }
        }
        refreshUsbStatus()
        viewModelScope.launch(Dispatchers.IO) {
            val kits = vaultStorage.listKits()
            val restored = storage.load()
            if (restored != null) {
                val resDrum = if (restored.selectedDrumGenre == KitFlavor.RANDOM) KitFlavor.TRAP_DRILL else restored.selectedDrumGenre
                val res808 = if (restored.selected808Genre == Sub808Genre.ANY) Sub808Genre.TRAP_DRILL else restored.selected808Genre
                val resFm = if (restored.selectedFmGenre == FmDrumGenre.ANY) FmDrumGenre.DIGITONE_CLUB else restored.selectedFmGenre
                val resModal = if (restored.selectedModalGenre == ModalDrumGenre.ANY) ModalDrumGenre.AMAPIANO_LOG else restored.selectedModalGenre
                val resChip = if (restored.selectedChipGenre == ChipDrumGenre.ANY) ChipDrumGenre.GAMEBOY_DMG else restored.selectedChipGenre
                val resPd = if (restored.selectedPdGenre == PdGrainGenre.ANY) PdGrainGenre.CASIO_CZ_CLASSIC else restored.selectedPdGenre
                val resHybrid = if (restored.selectedHybridGenre == HybridKitGenre.ANY) HybridKitGenre.TRAP_DRILL_HYBRID else restored.selectedHybridGenre

                if (restored.drumPads.size == 16) drumHistory.push(restored.drumSeedHex, resDrum, restored.drumPads)
                if (restored.sub808Pads.size == 16) sub808History.push(restored.sub808SeedHex, res808, restored.sub808Pads)
                if (restored.fmPads.size == 16) fmHistory.push(restored.fmSeedHex, resFm, restored.fmPads)
                if (restored.modalPads.size == 16) modalHistory.push(restored.modalSeedHex, resModal, restored.modalPads)
                if (restored.chipPads.size == 16) chipHistory.push(restored.chipSeedHex, resChip, restored.chipPads)
                if (restored.pdPads.size == 16) pdHistory.push(restored.pdSeedHex, resPd, restored.pdPads)
                if (restored.hybridPads.size == 16) hybridHistory.push(restored.hybridSeedHex, resHybrid, restored.hybridPads)

                _state.update {
                    it.copy(
                        savedKits = kits,
                        selectedDrumGenre = restored.selectedDrumGenre,
                        resolvedDrumGenre = resDrum,
                        drumSeedHex = restored.drumSeedHex,
                        drumPads = restored.drumPads,
                        selected808Genre = restored.selected808Genre,
                        resolved808Genre = res808,
                        sub808SeedHex = restored.sub808SeedHex,
                        sub808Pads = restored.sub808Pads,
                        selectedFmGenre = restored.selectedFmGenre,
                        resolvedFmGenre = resFm,
                        fmSeedHex = restored.fmSeedHex,
                        fmPads = restored.fmPads,
                        selectedModalGenre = restored.selectedModalGenre,
                        resolvedModalGenre = resModal,
                        modalSeedHex = restored.modalSeedHex,
                        modalPads = restored.modalPads,
                        selectedChipGenre = restored.selectedChipGenre,
                        resolvedChipGenre = resChip,
                        chipSeedHex = restored.chipSeedHex,
                        chipPads = restored.chipPads,
                        selectedPdGenre = restored.selectedPdGenre,
                        resolvedPdGenre = resPd,
                        pdSeedHex = restored.pdSeedHex,
                        pdPads = restored.pdPads,
                        selectedHybridGenre = restored.selectedHybridGenre,
                        resolvedHybridGenre = resHybrid,
                        hybridSeedHex = restored.hybridSeedHex,
                        hybridPads = restored.hybridPads,
                        selectedScale = restored.selectedScale,
                        rootNote = restored.rootNote,
                        exportTarget = restored.exportTarget,
                        busFxMode = restored.busFxMode,
                        midiLiveTarget = restored.midiLiveTarget,
                        tailLimitMode = restored.tailLimitMode,
                        dynamicsMode = restored.dynamicsMode,
                        masterColorMode = restored.masterColorMode,
                        orientationMode = restored.orientationMode,
                        targetProject = restored.targetProject,
                        keepLocksOnGenreChange = restored.keepLocksOnGenreChange,
                        autoRollOnGenreChange = restored.autoRollOnGenreChange,
                        asciiTheme = restored.asciiTheme,
                        hapticsEnabled = restored.hapticsEnabled,
                        statusMessage = if (restored.drumPads.size == 16) {
                            "RESTORED VA: ${restored.selectedDrumGenre.shortLabel.uppercase()} #${restored.drumSeedHex}"
                        } else {
                            "READY"
                        }
                    )
                }
                if (restored.midiLiveTarget != UsbMidiLiveTarget.OFF) {
                    midiTrigger.ensureConnected()
                }
            } else {
                _state.update { it.copy(savedKits = kits) }
            }
            // Roll active [VA] tab if storage did not restore one
            if (_state.value.drumPads.size != 16) rollDrumKit(initial = true)
        }
    }

    private fun persistAsync() {
        persistJob?.cancel()
        persistJob = viewModelScope.launch(Dispatchers.IO) {
            delay(80)
            storage.save(_state.value)
        }
    }

    fun setTab(tabIndex: Int) {
        refreshUsbStatus()
        val next = tabIndex.coerceIn(0, 7)
        if (next in 0..6) {
            lastKitTab = next
        } else {
            stopGroove()
        }
        _state.update { current ->
            val msg = when (next) {
                0 -> "VA: ${current.resolvedDrumGenre.shortLabel.uppercase()} #${current.drumSeedHex}"
                1 -> "808: ${current.resolved808Genre.shortLabel.uppercase()} #${current.sub808SeedHex}"
                2 -> "FM: ${current.resolvedFmGenre.shortLabel.uppercase()} #${current.fmSeedHex}"
                3 -> "MDL: ${current.resolvedModalGenre.shortLabel.uppercase()} #${current.modalSeedHex}"
                4 -> "CHP: ${current.resolvedChipGenre.shortLabel.uppercase()} #${current.chipSeedHex}"
                5 -> "GRN: ${current.resolvedPdGenre.shortLabel.uppercase()} #${current.pdSeedHex}"
                6 -> "HYB: ${current.resolvedHybridGenre.shortLabel.uppercase()} #${current.hybridSeedHex}"
                else -> current.statusMessage
            }
            current.copy(
                activeTab = next,
                activePadIndices = emptySet(),
                grooveBpmOverride = null,
                customGrooveSteps = null,
                statusMessage = msg
            )
        }
        val st = _state.value
        when (next) {
            0 -> if (st.drumPads.size != 16) rollDrumKit(initial = true)
            1 -> if (st.sub808Pads.size != 16) roll808Kit(initial = true)
            2 -> if (st.fmPads.size != 16) rollFmKit(initial = true)
            3 -> if (st.modalPads.size != 16) rollModalKit(initial = true)
            4 -> if (st.chipPads.size != 16) rollChipKit(initial = true)
            5 -> if (st.pdPads.size != 16) rollPdKit(initial = true)
            6 -> if (st.hybridPads.size != 16) rollHybridKit(initial = true)
        }
    }

    fun resolveActiveGroovePattern(st: GeneratorUiState = _state.value): GroovePattern {
        val base = AsciiGrooveSequencer.patternForPreset(st.groovePreset)?.let { AsciiGrooveSequencer.forEngineLayout(it, st.activeTab) }
            ?: AsciiGrooveSequencer.patternForTab(
                activeTab = st.activeTab,
                drumGenre = st.resolvedDrumGenre,
                fmGenre = st.resolvedFmGenre,
                modalGenre = st.resolvedModalGenre,
                chipGenre = st.resolvedChipGenre,
                pdGenre = st.resolvedPdGenre,
                hybridGenre = st.resolvedHybridGenre
            )
        val steps = st.customGrooveSteps ?: base.steps
        val swing = st.grooveSwingOverride ?: base.swingPercent
        val name = if (st.customGrooveSteps != null) "CUSTOM" else base.name
        return GroovePattern(name = name, swingPercent = swing, steps = steps)
    }

    fun cycleGroovePreset() {
        val all = GroovePreset.entries
        _state.update { cur ->
            val next = all[(all.indexOf(cur.groovePreset) + 1) % all.size]
            cur.copy(
                groovePreset = next,
                customGrooveSteps = null,
                grooveSwingOverride = null,
                statusMessage = "GROOVE: ${next.label}"
            )
        }
    }

    fun cycleGrooveSwing() {
        val presets = listOf(50, 54, 58, 62, 66)
        _state.update { cur ->
            val curSwing = cur.grooveSwingOverride ?: resolveActiveGroovePattern(cur).swingPercent
            val next = presets.firstOrNull { it > curSwing } ?: presets.first()
            cur.copy(grooveSwingOverride = next, statusMessage = "GROOVE SWING: $next%")
        }
    }

    fun toggleGrooveGrid() {
        _state.update { cur ->
            val nextShow = !cur.showGrooveGrid
            val seededSteps = cur.customGrooveSteps ?: resolveActiveGroovePattern(cur).steps
            cur.copy(showGrooveGrid = nextShow, customGrooveSteps = if (nextShow) seededSteps else cur.customGrooveSteps)
        }
    }

    fun toggleGrooveGridStep(stepIdx: Int, padIdx: Int) {
        if (stepIdx !in 0..15 || padIdx !in 0..15) return
        _state.update { cur ->
            val currentSteps = cur.customGrooveSteps ?: resolveActiveGroovePattern(cur).steps
            val updated = currentSteps.mapIndexed { s, list ->
                if (s != stepIdx) list
                else if (padIdx in list) list - padIdx
                else (list + padIdx).sorted()
            }
            cur.copy(customGrooveSteps = updated)
        }
    }

    fun preparePatternMidiFilename(): String {
        val st = _state.value
        val pat = resolveActiveGroovePattern(st).name.replace(Regex("[^A-Za-z0-9]"), "")
        return "SP404_GROOVE_${pat}_${st.activeBpm}BPM.mid"
    }

    fun writePatternMidiToUri(uri: Uri?) {
        if (uri == null) return
        val st = _state.value
        val pat = resolveActiveGroovePattern(st)
        val midiBytes = AsciiGrooveSequencer.exportPatternToMidi(pat, st.activeBpm, st.grooveSwingOverride)
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatchingCancellable {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(midiBytes) }
                    ?: throw IllegalStateException("Cannot open MIDI URI")
            }
            _state.update {
                it.copy(
                    statusMessage = res.fold(
                        onSuccess = { "OK: EXPORTED MIDI PATTERN (${st.activeBpm} BPM)" },
                        onFailure = { err -> "ERR: ${err.message ?: "MIDI EXPORT FAIL"}" }
                    )
                )
            }
        }
    }

    fun togglePreviewAudioRouting() {
        val next = if (_state.value.previewAudioRouting == PreviewAudioRouting.PHONE_LOCAL) {
            PreviewAudioRouting.SYSTEM_USB
        } else {
            PreviewAudioRouting.PHONE_LOCAL
        }
        previewPlayer.routingMode = next
        _state.update { it.copy(previewAudioRouting = next, statusMessage = "AUDIO OUT: ${next.label}") }
    }

    // === KIT MORPH / CROSSOVER BLENDER & VAULT BACKUP/RESTORE ===

    fun morphWithVaultKit(kit: SavedUserKit) {
        val current = _state.value
        val tab = current.activeTab
        val basePads = current.activePads
        if (tab !in 0..6 || basePads.size != 16) return

        viewModelScope.launch(Dispatchers.IO) {
            val donorPads = vaultStorage.loadKitPads(kit) ?: return@launch
            if (donorPads.size != 16) return@launch
            // Blend: Pads 0..3 (Lows) from active kit + Pads 4..11 (Tops/Perc) & 12..15 (Melodic) from donor kit
            val morphed = (0 until 16).map { idx ->
                val srcSlot = if (idx < 4) basePads[idx] else donorPads[idx]
                srcSlot.copy(index = idx, kitPad = srcSlot.kitPad.copy(padIndex = idx))
            }
            replaceAllTabPads(tab, morphed, "MORPHED WITH ${kit.name.uppercase()}")
        }
    }

    fun morphWithPrevHistory() {
        val current = _state.value
        val tab = current.activeTab
        val basePads = current.activePads
        if (tab !in 0..6 || basePads.size != 16) return
        val prevPads = when (tab) {
            1 -> sub808History.prevPads()
            2 -> fmHistory.prevPads()
            3 -> modalHistory.prevPads()
            4 -> chipHistory.prevPads()
            5 -> pdHistory.prevPads()
            6 -> hybridHistory.prevPads()
            else -> drumHistory.prevPads()
        } ?: return
        val morphed = (0 until 16).map { idx ->
            val srcSlot = if (idx < 4) basePads[idx] else prevPads[idx]
            srcSlot.copy(index = idx, kitPad = srcSlot.kitPad.copy(padIndex = idx))
        }
        replaceAllTabPads(tab, morphed, "MORPHED ACTIVE LOWS + PREV TOPS")
    }

    private fun replaceAllTabPads(tab: Int, pads: List<PadSlotUi>, msg: String) {
        when (tab) {
            1 -> sub808History.updateCurrentPads(pads)
            2 -> fmHistory.updateCurrentPads(pads)
            3 -> modalHistory.updateCurrentPads(pads)
            4 -> chipHistory.updateCurrentPads(pads)
            5 -> pdHistory.updateCurrentPads(pads)
            6 -> hybridHistory.updateCurrentPads(pads)
            else -> drumHistory.updateCurrentPads(pads)
        }
        _state.update { cur ->
            when (tab) {
                1 -> cur.copy(sub808Pads = pads, statusMessage = msg)
                2 -> cur.copy(fmPads = pads, statusMessage = msg)
                3 -> cur.copy(modalPads = pads, statusMessage = msg)
                4 -> cur.copy(chipPads = pads, statusMessage = msg)
                5 -> cur.copy(pdPads = pads, statusMessage = msg)
                6 -> cur.copy(hybridPads = pads, statusMessage = msg)
                else -> cur.copy(drumPads = pads, statusMessage = msg)
            }
        }
        persistAsync()
    }

    fun writeVaultBackupToUri(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatchingCancellable {
                val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Cannot open backup URI")
                out.use { vaultStorage.exportVaultToZip(it) }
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

    fun restoreVaultFromUri(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch(Dispatchers.IO) {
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

    fun toggleGroovePlay() {
        if (_state.value.isGroovePlaying) {
            stopGroove()
        } else {
            startGroove()
        }
    }

    fun stopGroove() {
        grooveJob?.cancel()
        grooveJob = null
        previewPlayer.stopGroove()
        _state.update { it.copy(isGroovePlaying = false, currentGrooveStep = -1) }
    }

    fun nudgeGrooveBpm() {
        val cur = _state.value.activeBpm
        val next = if (cur >= 175) 75 else cur + 5
        _state.update { it.copy(grooveBpmOverride = next, statusMessage = "GROOVE TEMPO: $next BPM") }
    }

    private fun startGroove() {
        grooveJob?.cancel()
        _state.update { it.copy(isGroovePlaying = true, currentGrooveStep = -1) }
        grooveJob = viewModelScope.launch {
            var previousPads: List<PadSlotUi>? = null
            var previousPattern: GroovePattern? = null
            var previousBpm = -1
            var previousStep = -1
            var previousColor: MasterColorMode? = null
            while (isActive && _state.value.isGroovePlaying) {
                val st = _state.value
                if (st.activeTab !in 0..6) { stopGroove(); break }
                val pattern = resolveActiveGroovePattern(st)
                if (st.activePads !== previousPads || pattern != previousPattern || st.activeBpm != previousBpm || st.masterColorMode != previousColor) {
                    previewPlayer.updateGroove(st.activePads.map { it.kitPad }, pattern, st.activeBpm, allowLive = st.masterColorMode == MasterColorMode.CLEAN)
                    previousPads = st.activePads; previousPattern = pattern; previousBpm = st.activeBpm; previousColor = st.masterColorMode
                }
                val step = previewPlayer.currentStep.value
                if (step != previousStep && step in 0..15) {
                    _state.update { it.copy(currentGrooveStep = step) }
                    for (pad in pattern.steps[step]) previewActivePad(pad, fromSequencer = true)
                }
                previousStep = step
                delay(20)
            }
        }
    }

    fun refreshUsbStatus() {
        powerMonitor.checkConnectedDevices()
        val connected = exporter.findSp404Device() != null
        _state.update { it.copy(usbConnected = connected) }
        if (connected && _state.value.midiLiveTarget != UsbMidiLiveTarget.OFF) {
            midiTrigger.ensureConnected()
        } else if (!connected) {
            midiTrigger.close()
        }
    }

    fun notifyUsbPermissionDenied() {
        _state.update { it.copy(statusMessage = "ERR: USB PERMISSION DENIED") }
    }

    fun dismissPowerWarning() {
        powerMonitor.dismissWarning()
    }

    fun selectDrumGenre(genre: KitFlavor) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.drumPads else current.drumPads.map { it.copy(isLocked = false) }
            current.copy(selectedDrumGenre = genre, drumPads = updatedPads, grooveBpmOverride = null, statusMessage = "VA GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollDrumKit() else persistAsync()
    }

    fun select808Genre(genre: Sub808Genre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.sub808Pads else current.sub808Pads.map { it.copy(isLocked = false) }
            current.copy(selected808Genre = genre, sub808Pads = updatedPads, grooveBpmOverride = null, statusMessage = "808 GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) roll808Kit() else persistAsync()
    }

    fun selectFmGenre(genre: FmDrumGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.fmPads else current.fmPads.map { it.copy(isLocked = false) }
            current.copy(selectedFmGenre = genre, fmPads = updatedPads, grooveBpmOverride = null, statusMessage = "FM GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollFmKit() else persistAsync()
    }

    fun selectModalGenre(genre: ModalDrumGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.modalPads else current.modalPads.map { it.copy(isLocked = false) }
            current.copy(selectedModalGenre = genre, modalPads = updatedPads, grooveBpmOverride = null, statusMessage = "MDL GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollModalKit() else persistAsync()
    }

    fun selectChipGenre(genre: ChipDrumGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.chipPads else current.chipPads.map { it.copy(isLocked = false) }
            current.copy(selectedChipGenre = genre, chipPads = updatedPads, grooveBpmOverride = null, statusMessage = "CHP GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollChipKit() else persistAsync()
    }

    fun selectPdGenre(genre: PdGrainGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.pdPads else current.pdPads.map { it.copy(isLocked = false) }
            current.copy(selectedPdGenre = genre, pdPads = updatedPads, grooveBpmOverride = null, statusMessage = "GRN GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollPdKit() else persistAsync()
    }

    fun selectHybridGenre(genre: HybridKitGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.hybridPads else current.hybridPads.map { it.copy(isLocked = false) }
            current.copy(selectedHybridGenre = genre, hybridPads = updatedPads, grooveBpmOverride = null, statusMessage = "HYB GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollHybridKit() else persistAsync()
    }

    fun selectScale(scale: MusicalScale) {
        _state.update { current ->
            current.copy(selectedScale = scale, statusMessage = "SCALE: ${scale.shortAsciiLabel()}")
        }
        if (_state.value.autoRollOnGenreChange) rollActiveKit() else persistAsync()
    }

    fun cycleRootNote() {
        val nextNote = if (_state.value.rootNote >= 47) 36 else _state.value.rootNote + 1
        _state.update { current ->
            current.copy(
                rootNote = nextNote,
                statusMessage = "KEY: ${Sub808Synth.noteName(nextNote)} (${current.selectedScale.shortAsciiLabel()})"
            )
        }
        if (_state.value.autoRollOnGenreChange) rollActiveKit() else persistAsync()
    }

    fun toggleActivePadLock(padIndex: Int) {
        val tab = _state.value.activeTab.takeIf { it in 0..6 } ?: lastKitTab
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
                    val updated = current.pdPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    pdHistory.updateCurrentPads(updated)
                    current.copy(pdPads = updated, statusMessage = "GRN PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                6 -> {
                    val updated = current.hybridPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    hybridHistory.updateCurrentPads(updated)
                    current.copy(hybridPads = updated, statusMessage = "HYB PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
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
        _state.update { current ->
            val u0 = current.drumPads.map { it.copy(isLocked = false) }
            val u1 = current.sub808Pads.map { it.copy(isLocked = false) }
            val u2 = current.fmPads.map { it.copy(isLocked = false) }
            val u3 = current.modalPads.map { it.copy(isLocked = false) }
            val u4 = current.chipPads.map { it.copy(isLocked = false) }
            val u5 = current.pdPads.map { it.copy(isLocked = false) }
            val u6 = current.hybridPads.map { it.copy(isLocked = false) }
            drumHistory.updateCurrentPads(u0)
            sub808History.updateCurrentPads(u1)
            fmHistory.updateCurrentPads(u2)
            modalHistory.updateCurrentPads(u3)
            chipHistory.updateCurrentPads(u4)
            pdHistory.updateCurrentPads(u5)
            hybridHistory.updateCurrentPads(u6)
            current.copy(
                drumPads = u0,
                sub808Pads = u1,
                fmPads = u2,
                modalPads = u3,
                chipPads = u4,
                pdPads = u5,
                hybridPads = u6,
                statusMessage = "ALL PADS UNLOCKED (ALL 7 KITS)"
            )
        }
        persistAsync()
    }

    fun rollActiveKit() {
        val targetTab = _state.value.activeTab.takeIf { it in 0..6 } ?: lastKitTab
        when (targetTab) {
            1 -> roll808Kit(initial = false)
            2 -> rollFmKit(initial = false)
            3 -> rollModalKit(initial = false)
            4 -> rollChipKit(initial = false)
            5 -> rollPdKit(initial = false)
            6 -> rollHybridKit(initial = false)
            else -> rollDrumKit(initial = false)
        }
    }

    fun rollDrumKit(initial: Boolean = false) {
        drumRollJob?.cancel()
        drumRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.drumPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.drumPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = KitGenerator.resolveFlavor(current.selectedDrumGenre, seededRandom)
            val renderPads = emptySet<Int>()
            val rawGenerated = KitGenerator.generateRandomKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()

            val merged = if (initial || current.drumPads.isEmpty()) {
                shapedGenerated.mapIndexed { idx, kitPad -> PadSlotUi(idx, kitPad, isLocked = false) }
            } else {
                current.drumPads.mapIndexed { idx, existing -> if (existing.isLocked) existing else existing.copy(kitPad = shapedGenerated[idx]) }
            }

            val (canPrev, canNext) = drumHistory.push(seedHex, resolvedGenre, merged)
            _state.update {
                it.copy(
                    resolvedDrumGenre = resolvedGenre,
                    drumSeedHex = seedHex,
                    drumPads = merged,
                    canPrevDrumKit = canPrev,
                    canNextDrumKit = canNext,
                    statusMessage = if (it.activeTab == 0) "VA: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
            persistAsync()
        }
    }

    fun roll808Kit(initial: Boolean = false) {
        sub808RollJob?.cancel()
        sub808RollJob = viewModelScope.launch(Dispatchers.Default) {
            val generationStarted = System.nanoTime()
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.sub808Pads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.sub808Pads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = Sub808Synth.resolveGenre(current.selected808Genre, seededRandom)
            val renderPads = emptySet<Int>()
            val rawGenerated = Sub808KitGenerator.generateRandom808Kit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()

            val merged = if (initial || current.sub808Pads.isEmpty()) {
                shapedGenerated.mapIndexed { idx, kitPad -> PadSlotUi(idx, kitPad, isLocked = false) }
            } else {
                current.sub808Pads.mapIndexed { idx, existing -> if (existing.isLocked) existing else existing.copy(kitPad = shapedGenerated[idx]) }
            }

            android.util.Log.d("404BOOM_GENERATION", "808 kit ms=" + (System.nanoTime() - generationStarted) / 1_000_000 + " genre=" + resolvedGenre.name)
            val (canPrev, canNext) = sub808History.push(seedHex, resolvedGenre, merged)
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
            persistAsync()
        }
    }

    fun rollFmKit(initial: Boolean = false) {
        fmRollJob?.cancel()
        fmRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.fmPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.fmPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = FmDrumSynth.resolveGenre(current.selectedFmGenre, seededRandom)
            val renderPads = emptySet<Int>()
            val rawGenerated = FmDrumSynth.generateRandomFmKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()

            val merged = if (initial || current.fmPads.isEmpty()) {
                shapedGenerated.mapIndexed { idx, kitPad -> PadSlotUi(idx, kitPad, isLocked = false) }
            } else {
                current.fmPads.mapIndexed { idx, existing -> if (existing.isLocked) existing else existing.copy(kitPad = shapedGenerated[idx]) }
            }

            val (canPrev, canNext) = fmHistory.push(seedHex, resolvedGenre, merged)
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
            persistAsync()
        }
    }

    fun rollModalKit(initial: Boolean = false) {
        modalRollJob?.cancel()
        modalRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.modalPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.modalPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = ModalDrumSynth.resolveGenre(current.selectedModalGenre, seededRandom)
            val renderPads = emptySet<Int>()
            val rawGenerated = ModalDrumSynth.generateRandomModalKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()

            val merged = if (initial || current.modalPads.isEmpty()) {
                shapedGenerated.mapIndexed { idx, kitPad -> PadSlotUi(idx, kitPad, isLocked = false) }
            } else {
                current.modalPads.mapIndexed { idx, existing -> if (existing.isLocked) existing else existing.copy(kitPad = shapedGenerated[idx]) }
            }

            val (canPrev, canNext) = modalHistory.push(seedHex, resolvedGenre, merged)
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
            persistAsync()
        }
    }

    fun rollChipKit(initial: Boolean = false) {
        chipRollJob?.cancel()
        chipRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.chipPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.chipPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = ChipDrumSynth.resolveGenre(current.selectedChipGenre, seededRandom)
            val renderPads = emptySet<Int>()
            val rawGenerated = ChipDrumSynth.generateRandomChipKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()

            val merged = if (initial || current.chipPads.isEmpty()) {
                shapedGenerated.mapIndexed { idx, kitPad -> PadSlotUi(idx, kitPad, isLocked = false) }
            } else {
                current.chipPads.mapIndexed { idx, existing -> if (existing.isLocked) existing else existing.copy(kitPad = shapedGenerated[idx]) }
            }

            val (canPrev, canNext) = chipHistory.push(seedHex, resolvedGenre, merged)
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
            persistAsync()
        }
    }

    fun rollPdKit(initial: Boolean = false) {
        pdRollJob?.cancel()
        pdRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.pdPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.pdPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = PdGrainDrumSynth.resolveGenre(current.selectedPdGenre, seededRandom)
            val renderPads = emptySet<Int>()
            val rawGenerated = PdGrainDrumSynth.generateRandomPdGrainKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()

            val merged = if (initial || current.pdPads.isEmpty()) {
                shapedGenerated.mapIndexed { idx, kitPad -> PadSlotUi(idx, kitPad, isLocked = false) }
            } else {
                current.pdPads.mapIndexed { idx, existing -> if (existing.isLocked) existing else existing.copy(kitPad = shapedGenerated[idx]) }
            }

            val (canPrev, canNext) = pdHistory.push(seedHex, resolvedGenre, merged)
            _state.update {
                it.copy(
                    resolvedPdGenre = resolvedGenre,
                    pdSeedHex = seedHex,
                    pdPads = merged,
                    canPrevPdKit = canPrev,
                    canNextPdKit = canNext,
                    statusMessage = if (it.activeTab == 5) "GRN: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
            persistAsync()
        }
    }

    fun rollHybridKit(initial: Boolean = false) {
        hybridRollJob?.cancel()
        hybridRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.hybridPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.hybridPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = HybridKitGenerator.resolveGenre(current.selectedHybridGenre, seededRandom)
            val renderPads = emptySet<Int>()
            val rawGenerated = HybridKitGenerator.generateRandomHybridKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()

            val merged = if (initial || current.hybridPads.isEmpty()) {
                shapedGenerated.mapIndexed { idx, kitPad -> PadSlotUi(idx, kitPad, isLocked = false) }
            } else {
                current.hybridPads.mapIndexed { idx, existing -> if (existing.isLocked) existing else existing.copy(kitPad = shapedGenerated[idx]) }
            }

            val (canPrev, canNext) = hybridHistory.push(seedHex, resolvedGenre, merged)
            _state.update {
                it.copy(
                    resolvedHybridGenre = resolvedGenre,
                    hybridSeedHex = seedHex,
                    hybridPads = merged,
                    canPrevHybridKit = canPrev,
                    canNextHybridKit = canNext,
                    statusMessage = if (it.activeTab == 6) "HYB: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                )
            }
            persistAsync()
        }
    }

    fun stepPrevKit() {
        val tab = _state.value.activeTab.takeIf { it in 0..6 } ?: lastKitTab
        when (tab) {
            1 -> sub808History.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(resolved808Genre = e.genre, sub808SeedHex = e.seedHex, sub808Pads = e.pads, canPrev808Kit = prev, canNext808Kit = next, statusMessage = "PREV 808: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            2 -> fmHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(resolvedFmGenre = e.genre, fmSeedHex = e.seedHex, fmPads = e.pads, canPrevFmKit = prev, canNextFmKit = next, statusMessage = "PREV FM: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            3 -> modalHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(resolvedModalGenre = e.genre, modalSeedHex = e.seedHex, modalPads = e.pads, canPrevModalKit = prev, canNextModalKit = next, statusMessage = "PREV MDL: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            4 -> chipHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(resolvedChipGenre = e.genre, chipSeedHex = e.seedHex, chipPads = e.pads, canPrevChipKit = prev, canNextChipKit = next, statusMessage = "PREV CHP: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            5 -> pdHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(resolvedPdGenre = e.genre, pdSeedHex = e.seedHex, pdPads = e.pads, canPrevPdKit = prev, canNextPdKit = next, statusMessage = "PREV GRN: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            6 -> hybridHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(resolvedHybridGenre = e.genre, hybridSeedHex = e.seedHex, hybridPads = e.pads, canPrevHybridKit = prev, canNextHybridKit = next, statusMessage = "PREV HYB: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            else -> drumHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(resolvedDrumGenre = e.genre, drumSeedHex = e.seedHex, drumPads = e.pads, canPrevDrumKit = prev, canNextDrumKit = next, statusMessage = "PREV VA: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
        }
        persistAsync()
    }

    fun stepNextKit() {
        val tab = _state.value.activeTab.takeIf { it in 0..6 } ?: lastKitTab
        when (tab) {
            1 -> sub808History.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(resolved808Genre = e.genre, sub808SeedHex = e.seedHex, sub808Pads = e.pads, canPrev808Kit = prev, canNext808Kit = next, statusMessage = "NEXT 808: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            2 -> fmHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(resolvedFmGenre = e.genre, fmSeedHex = e.seedHex, fmPads = e.pads, canPrevFmKit = prev, canNextFmKit = next, statusMessage = "NEXT FM: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            3 -> modalHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(resolvedModalGenre = e.genre, modalSeedHex = e.seedHex, modalPads = e.pads, canPrevModalKit = prev, canNextModalKit = next, statusMessage = "NEXT MDL: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            4 -> chipHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(resolvedChipGenre = e.genre, chipSeedHex = e.seedHex, chipPads = e.pads, canPrevChipKit = prev, canNextChipKit = next, statusMessage = "NEXT CHP: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            5 -> pdHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(resolvedPdGenre = e.genre, pdSeedHex = e.seedHex, pdPads = e.pads, canPrevPdKit = prev, canNextPdKit = next, statusMessage = "NEXT GRN: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            6 -> hybridHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(resolvedHybridGenre = e.genre, hybridSeedHex = e.seedHex, hybridPads = e.pads, canPrevHybridKit = prev, canNextHybridKit = next, statusMessage = "NEXT HYB: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            else -> drumHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(resolvedDrumGenre = e.genre, drumSeedHex = e.seedHex, drumPads = e.pads, canPrevDrumKit = prev, canNextDrumKit = next, statusMessage = "NEXT VA: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
        }
        persistAsync()
    }

    fun previewActivePad(padIndex: Int, fromSequencer: Boolean = false) {
        val current = _state.value
        val slot = current.activePads.getOrNull(padIndex) ?: return
        if (!fromSequencer) previewPlayer.playPad(slot.kitPad, current.activeTab * 16 + padIndex, allowLive = current.masterColorMode == MasterColorMode.CLEAN)

        current.midiLiveTarget.bankIndex?.let { bankIdx ->
            midiTrigger.triggerPad(padIndex = padIndex, bankIndex = bankIdx)
        }

        padFlashJobs[padIndex]?.cancel()
        padFlashJobs[padIndex] = viewModelScope.launch {
            _state.update {
                it.copy(
                    selectedPadIndex = if (fromSequencer) it.selectedPadIndex else padIndex,
                    activePadIndices = it.activePadIndices + padIndex,
                    statusMessage = if (it.isExporting || fromSequencer) it.statusMessage else "TRIG %02d: %s".format(Locale.ROOT, padIndex + 1, slot.kitPad.name.uppercase())
                )
            }
            delay(115)
            _state.update { st ->
                st.copy(activePadIndices = st.activePadIndices - padIndex)
            }
        }
    }

    fun cyclePreviewArticulation() {
        val pad = _state.value.activePads.getOrNull(_state.value.selectedPadIndex)?.kitPad ?: return
        val options = pad.voice?.articulations() ?: return
        tweakSelectedPad(articulation = options[(options.indexOf(pad.articulation).coerceAtLeast(0) + 1) % options.size])
    }

    fun togglePadTweak() {
        _state.update { it.copy(showPadTweak = !it.showPadTweak) }
    }

    fun tweakSelectedPad(
        pitchDeltaSemis: Float = 0f,
        decayMult: Float = 1f,
        toneMult: Float = 1f,
        driveDelta: Float = 0f,
        punchDelta: Float = 0f,
        resDelta: Float = 0f,
        articulation: VoiceArticulation? = null
    ) {
        val snap = _state.value
        val tab = snap.activeTab.takeIf { it in 0..6 } ?: return
        val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
        val slot = snap.activePads.getOrNull(padIdx) ?: return

        tweakJob?.cancel()
        tweakJob = viewModelScope.launch(Dispatchers.Default) {
            val kp = slot.kitPad
            val pitchRatio = 2.0.pow(pitchDeltaSemis / 12.0).toFloat()
            val checkCancel: () -> Unit = { ensureActive() }

            val subDecayMult = sqrt(decayMult.toDouble()).toFloat()
            val subToneMult = sqrt(toneMult.toDouble()).toFloat()
            val toneTilt = toneMult - 1f

            val updatedKitPad: KitPad = when {
                kp.drumPatch != null -> {
                    val p = kp.drumPatch.copy(
                        articulation = articulation ?: kp.drumPatch.articulation,
                        pitchHz = kp.drumPatch.pitchHz * pitchRatio,
                        decayMs = kp.drumPatch.decayMs * decayMult,
                        noiseDecayMs = if (kp.drumPatch.noiseDecayMs > 0f) kp.drumPatch.noiseDecayMs * decayMult else 0f,
                        pitchDecayMs = kp.drumPatch.pitchDecayMs * subDecayMult,
                        filterDecayMs = kp.drumPatch.filterDecayMs * subDecayMult,
                        toneHz = kp.drumPatch.toneHz * toneMult,
                        filterEnvSemi = kp.drumPatch.filterEnvSemi + toneTilt * 10f,
                        drive = kp.drumPatch.drive + driveDelta,
                        bridgeMix = kp.drumPatch.bridgeMix + driveDelta * 0.25f,
                        transientPunch = kp.drumPatch.transientPunch + punchDelta,
                        snareSnappy = kp.drumPatch.snareSnappy + punchDelta * 0.6f,
                        sweep = kp.drumPatch.sweep + punchDelta * 0.35f,
                        resonance = kp.drumPatch.resonance + resDelta
                    ).validated()
                    kp.copy(drumPatch = p, pcm = ShortArray(0))
                }
                kp.sub808Patch != null -> {
                    val semiInt = pitchDeltaSemis.roundToInt()
                    val oldRoot = kp.sub808Patch.rootNote
                    val newRoot = (oldRoot + semiInt).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
                    val oldGlideFrom = kp.sub808Patch.glideFromNote
                    val newGlideFrom = oldGlideFrom?.let { (it + semiInt).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE) }
                    val p = kp.sub808Patch.copy(
                        rootNote = newRoot,
                        glideFromNote = newGlideFrom,
                        decayMs = kp.sub808Patch.decayMs * decayMult,
                        releaseMs = kp.sub808Patch.releaseMs * subDecayMult,
                        filterDecayMs = kp.sub808Patch.filterDecayMs * subDecayMult,
                        toneHz = kp.sub808Patch.toneHz * toneMult,
                        filterEnvSemi = kp.sub808Patch.filterEnvSemi + toneTilt * 10f,
                        secondHarmonic = kp.sub808Patch.secondHarmonic + toneTilt * 0.14f,
                        waveShapeMix = kp.sub808Patch.waveShapeMix + toneTilt * 0.12f,
                        drive = kp.sub808Patch.drive + driveDelta,
                        transientPunch = kp.sub808Patch.transientPunch + punchDelta,
                        punchSemi = kp.sub808Patch.punchSemi + punchDelta * 12f,
                        clickLevel = kp.sub808Patch.clickLevel + punchDelta * 0.5f,
                        resonance = kp.sub808Patch.resonance + resDelta
                    ).validated()
                    val updatedName = if (semiInt != 0) {
                        var nm = kp.name
                        if (oldGlideFrom != null && newGlideFrom != null) {
                            nm = nm.replace(
                                "${Sub808Synth.noteName(oldGlideFrom)}>${Sub808Synth.noteName(oldRoot)}",
                                "${Sub808Synth.noteName(newGlideFrom)}>${Sub808Synth.noteName(newRoot)}"
                            )
                        } else {
                            nm = nm.replace(Sub808Synth.noteName(oldRoot), Sub808Synth.noteName(newRoot))
                        }
                        nm
                    } else kp.name
                    kp.copy(name = updatedName, sub808Patch = p, pcm = ShortArray(0))
                }
                kp.fmPatch != null -> {
                    val p = kp.fmPatch.copy(
                        articulation = articulation ?: kp.fmPatch.articulation,
                        carrierHz = kp.fmPatch.carrierHz * pitchRatio,
                        decayMs = kp.fmPatch.decayMs * decayMult,
                        mod1DecayMs = kp.fmPatch.mod1DecayMs * subDecayMult,
                        mod2DecayMs = kp.fmPatch.mod2DecayMs * subDecayMult,
                        op4DecayMs = kp.fmPatch.op4DecayMs * subDecayMult,
                        fbDecayMs = kp.fmPatch.fbDecayMs * subDecayMult,
                        noiseDecayMs = kp.fmPatch.noiseDecayMs * subDecayMult,
                        toneHz = kp.fmPatch.toneHz * toneMult,
                        mod1Index = kp.fmPatch.mod1Index * subToneMult,
                        mod2Index = kp.fmPatch.mod2Index * subToneMult,
                        op4Index = if (kp.fmPatch.op4Index > 0f) kp.fmPatch.op4Index * subToneMult else 0f,
                        filterEnvSemi = kp.fmPatch.filterEnvSemi + toneTilt * 10f + resDelta * 2.5f,
                        drive = kp.fmPatch.drive + driveDelta,
                        feedback = kp.fmPatch.feedback + driveDelta * 0.25f,
                        transientPunch = kp.fmPatch.transientPunch + punchDelta,
                        pitchSweepSemi = kp.fmPatch.pitchSweepSemi + punchDelta * 14f,
                        resonance = kp.fmPatch.resonance + resDelta
                    ).validated()
                    kp.copy(fmPatch = p, pcm = ShortArray(0))
                }
                kp.modalPatch != null -> {
                    val p = kp.modalPatch.copy(
                        articulation = articulation ?: kp.modalPatch.articulation,
                        fundamentalHz = kp.modalPatch.fundamentalHz * pitchRatio,
                        decayMs = kp.modalPatch.decayMs * decayMult,
                        wireDecayMs = kp.modalPatch.wireDecayMs * subDecayMult,
                        toneHz = kp.modalPatch.toneHz * toneMult,
                        malletHardness = kp.modalPatch.malletHardness + toneTilt * 0.35f + punchDelta * 0.6f,
                        damping = kp.modalPatch.damping - toneTilt * 0.25f,
                        resonanceQ = kp.modalPatch.resonanceQ * subDecayMult * (1f + resDelta * 0.45f).coerceIn(0.55f, 1.8f),
                        drive = kp.modalPatch.drive + driveDelta,
                        waveguideFeedback = kp.modalPatch.waveguideFeedback + driveDelta * 0.04f,
                        transientPunch = kp.modalPatch.transientPunch + punchDelta,
                        pitchBendSemi = kp.modalPatch.pitchBendSemi + punchDelta * 6f
                    ).validated()
                    kp.copy(modalPatch = p, pcm = ShortArray(0))
                }
                kp.chipPatch != null -> {
                    val p = kp.chipPatch.copy(
                        articulation = articulation ?: kp.chipPatch.articulation,
                        baseHz = kp.chipPatch.baseHz * pitchRatio,
                        decayMs = kp.chipPatch.decayMs * decayMult,
                        pitchDecayMs = kp.chipPatch.pitchDecayMs * subDecayMult,
                        toneHz = kp.chipPatch.toneHz * toneMult,
                        lfsrRateHz = kp.chipPatch.lfsrRateHz * subToneMult,
                        filterEnvSemi = kp.chipPatch.filterEnvSemi + toneTilt * 10f,
                        drive = kp.chipPatch.drive + driveDelta,
                        transientPunch = kp.chipPatch.transientPunch + punchDelta,
                        pitchSweepSemi = kp.chipPatch.pitchSweepSemi + punchDelta * 14f,
                        resonance = kp.chipPatch.resonance + resDelta
                    ).validated()
                    kp.copy(chipPatch = p, pcm = ShortArray(0))
                }
                kp.pdGrainPatch != null -> {
                    val p = kp.pdGrainPatch.copy(
                        articulation = articulation ?: kp.pdGrainPatch.articulation,
                        carrierHz = kp.pdGrainPatch.carrierHz * pitchRatio,
                        decayMs = kp.pdGrainPatch.decayMs * decayMult,
                        pdDecayMs = kp.pdGrainPatch.pdDecayMs * subDecayMult,
                        grainDecayMs = kp.pdGrainPatch.grainDecayMs * subDecayMult,
                        toneHz = kp.pdGrainPatch.toneHz * toneMult,
                        pdAmount = kp.pdGrainPatch.pdAmount + toneTilt * 0.28f,
                        pdResonanceHarm = kp.pdGrainPatch.pdResonanceHarm * subToneMult + resDelta * 0.4f,
                        grainCenterHz = kp.pdGrainPatch.grainCenterHz * subToneMult,
                        drive = kp.pdGrainPatch.drive + driveDelta,
                        dualLineMix = kp.pdGrainPatch.dualLineMix + driveDelta * 0.20f,
                        transientPunch = kp.pdGrainPatch.transientPunch + punchDelta,
                        pitchSweepSemi = kp.pdGrainPatch.pitchSweepSemi + punchDelta * 14f,
                        grainScrubChirp = kp.pdGrainPatch.grainScrubChirp + punchDelta * 0.30f,
                        grainSkew = (kp.pdGrainPatch.grainSkew - punchDelta * 0.35f).coerceIn(0.08f, 0.85f),
                        resonance = kp.pdGrainPatch.resonance + resDelta
                    ).validated()
                    kp.copy(pdGrainPatch = p, pcm = ShortArray(0))
                }
                else -> {
                    val pcm = tweakRawPcm(kp.pcm, pitchRatio, decayMult, toneMult, driveDelta, checkCancel, resDelta)
                    kp.copy(pcm = pcm)
                }
            }

            ensureActive()
            val shaped = KitShaper.shapeKit(
                pads = listOf(updatedKitPad),
                dynamics = snap.dynamicsMode,
                tailLimit = snap.tailLimitMode,
                seed = (padIdx + 1) * 7919,
                masterColor = snap.masterColorMode,
                checkCancelled = checkCancel
            ).first()

            ensureActive()
            var updatedListForHistory: List<PadSlotUi>? = null
            _state.update { st ->
                val curPads = when (tab) {
                    1 -> st.sub808Pads
                    2 -> st.fmPads
                    3 -> st.modalPads
                    4 -> st.chipPads
                    5 -> st.pdPads
                    6 -> st.hybridPads
                    else -> st.drumPads
                }
                if (padIdx !in curPads.indices) return@update st
                val updatedPads = curPads.toMutableList().apply {
                    this[padIdx] = this[padIdx].copy(kitPad = shaped)
                }
                updatedListForHistory = updatedPads
                val msg = "TWK %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase())
                when (tab) {
                    1 -> st.copy(sub808Pads = updatedPads, statusMessage = msg)
                    2 -> st.copy(fmPads = updatedPads, statusMessage = msg)
                    3 -> st.copy(modalPads = updatedPads, statusMessage = msg)
                    4 -> st.copy(chipPads = updatedPads, statusMessage = msg)
                    5 -> st.copy(pdPads = updatedPads, statusMessage = msg)
                    6 -> st.copy(hybridPads = updatedPads, statusMessage = msg)
                    else -> st.copy(drumPads = updatedPads, statusMessage = msg)
                }
            }
            updatedListForHistory?.let { list ->
                when (tab) {
                    1 -> sub808History.updateCurrentPads(list)
                    2 -> fmHistory.updateCurrentPads(list)
                    3 -> modalHistory.updateCurrentPads(list)
                    4 -> chipHistory.updateCurrentPads(list)
                    5 -> pdHistory.updateCurrentPads(list)
                    6 -> hybridHistory.updateCurrentPads(list)
                    else -> drumHistory.updateCurrentPads(list)
                }
            }
            previewPlayer.play(shaped.pcm, muteGroup = shaped.muteGroup)
            persistAsync()
        }
    }

    fun toggleSelectedPadMuteGroup() {
        val snap = _state.value
        val tab = snap.activeTab.takeIf { it in 0..6 } ?: return
        val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
        val slot = snap.activePads.getOrNull(padIdx) ?: return
        val family = if (slot.kitPad.sub808Patch != null) 2 else 1
        val nextMg = if (slot.kitPad.muteGroup == family) 0 else family
        val updatedPad = slot.kitPad.copy(muteGroup = nextMg)
        var updatedListForHistory: List<PadSlotUi>? = null
        _state.update { st ->
            val curPads = when (tab) {
                1 -> st.sub808Pads
                2 -> st.fmPads
                3 -> st.modalPads
                4 -> st.chipPads
                5 -> st.pdPads
                6 -> st.hybridPads
                else -> st.drumPads
            }
            if (padIdx !in curPads.indices) return@update st
            val updatedPads = curPads.toMutableList().apply {
                this[padIdx] = this[padIdx].copy(kitPad = updatedPad)
            }
            updatedListForHistory = updatedPads
            val mgLabel = if (nextMg == 1) "MG1 CHOKE" else "FREE"
            val msg = "PAD %02d -> %s".format(Locale.ROOT, padIdx + 1, mgLabel)
            when (tab) {
                1 -> st.copy(sub808Pads = updatedPads, statusMessage = msg)
                2 -> st.copy(fmPads = updatedPads, statusMessage = msg)
                3 -> st.copy(modalPads = updatedPads, statusMessage = msg)
                4 -> st.copy(chipPads = updatedPads, statusMessage = msg)
                5 -> st.copy(pdPads = updatedPads, statusMessage = msg)
                6 -> st.copy(hybridPads = updatedPads, statusMessage = msg)
                else -> st.copy(drumPads = updatedPads, statusMessage = msg)
            }
        }
        updatedListForHistory?.let { list ->
            when (tab) {
                1 -> sub808History.updateCurrentPads(list)
                2 -> fmHistory.updateCurrentPads(list)
                3 -> modalHistory.updateCurrentPads(list)
                4 -> chipHistory.updateCurrentPads(list)
                5 -> pdHistory.updateCurrentPads(list)
                6 -> hybridHistory.updateCurrentPads(list)
                else -> drumHistory.updateCurrentPads(list)
            }
        }
        previewPlayer.play(updatedPad.pcm, muteGroup = updatedPad.muteGroup)
        persistAsync()
    }

    fun rerollSelectedPad() {
        val snap = _state.value
        val tab = snap.activeTab.takeIf { it in 0..6 } ?: return
        val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
        tweakJob?.cancel()
        tweakJob = viewModelScope.launch(Dispatchers.Default) {
            val rng = Random(System.nanoTime())
            val checkCancel: () -> Unit = { ensureActive() }
            val activeSet = setOf(padIdx)
            val generatedKit = when (tab) {
                1 -> Sub808KitGenerator.generateRandom808Kit(snap.resolved808Genre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                2 -> FmDrumSynth.generateRandomFmKit(snap.resolvedFmGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                3 -> ModalDrumSynth.generateRandomModalKit(snap.resolvedModalGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                4 -> ChipDrumSynth.generateRandomChipKit(snap.resolvedChipGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                5 -> PdGrainDrumSynth.generateRandomPdGrainKit(snap.resolvedPdGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                6 -> HybridKitGenerator.generateRandomHybridKit(snap.resolvedHybridGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                else -> KitGenerator.generateRandomKit(snap.resolvedDrumGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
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
            var updatedListForHistory: List<PadSlotUi>? = null
            _state.update { st ->
                val curPads = when (tab) {
                    1 -> st.sub808Pads
                    2 -> st.fmPads
                    3 -> st.modalPads
                    4 -> st.chipPads
                    5 -> st.pdPads
                    6 -> st.hybridPads
                    else -> st.drumPads
                }
                if (padIdx !in curPads.indices) return@update st
                val updatedPads = curPads.toMutableList().apply {
                    this[padIdx] = this[padIdx].copy(kitPad = shaped)
                }
                updatedListForHistory = updatedPads
                val msg = "REROLL %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase())
                when (tab) {
                    1 -> st.copy(sub808Pads = updatedPads, statusMessage = msg)
                    2 -> st.copy(fmPads = updatedPads, statusMessage = msg)
                    3 -> st.copy(modalPads = updatedPads, statusMessage = msg)
                    4 -> st.copy(chipPads = updatedPads, statusMessage = msg)
                    5 -> st.copy(pdPads = updatedPads, statusMessage = msg)
                    6 -> st.copy(hybridPads = updatedPads, statusMessage = msg)
                    else -> st.copy(drumPads = updatedPads, statusMessage = msg)
                }
            }
            updatedListForHistory?.let { list ->
                when (tab) {
                    1 -> sub808History.updateCurrentPads(list)
                    2 -> fmHistory.updateCurrentPads(list)
                    3 -> modalHistory.updateCurrentPads(list)
                    4 -> chipHistory.updateCurrentPads(list)
                    5 -> pdHistory.updateCurrentPads(list)
                    6 -> hybridHistory.updateCurrentPads(list)
                    else -> drumHistory.updateCurrentPads(list)
                }
            }
            previewPlayer.play(shaped.pcm, muteGroup = shaped.muteGroup)
            persistAsync()
        }
    }

    fun mutateSelectedPad() {
        val snap = _state.value
        val tab = snap.activeTab.takeIf { it in 0..6 } ?: return
        val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
        val slot = snap.activePads.getOrNull(padIdx) ?: return
        tweakJob?.cancel()
        tweakJob = viewModelScope.launch(Dispatchers.Default) {
            val rng = Random(System.nanoTime())
            val kp = slot.kitPad
            val checkCancel: () -> Unit = { ensureActive() }
            fun drift(lo: Double = 0.90, hi: Double = 1.10): Float = rng.nextDouble(lo, hi).toFloat()
            fun delta(span: Double = 0.08): Float = rng.nextDouble(-span, span).toFloat()
            val newSeed = (rng.nextLong() and 0x7FFFFFFF).toInt()

            val mutatedPad: KitPad = when {
                kp.drumPatch != null -> {
                    val p = kp.drumPatch.copy(
                        pitchHz = kp.drumPatch.pitchHz * drift(0.93, 1.07),
                        decayMs = kp.drumPatch.decayMs * drift(0.86, 1.16),
                        noiseDecayMs = if (kp.drumPatch.noiseDecayMs > 0f) kp.drumPatch.noiseDecayMs * drift(0.86, 1.16) else 0f,
                        sweep = kp.drumPatch.sweep + delta(0.09),
                        toneHz = kp.drumPatch.toneHz * drift(0.86, 1.16),
                        resonance = kp.drumPatch.resonance * drift(0.90, 1.12),
                        filterEnvSemi = kp.drumPatch.filterEnvSemi + rng.nextDouble(-4.0, 4.0).toFloat(),
                        bridgeMix = kp.drumPatch.bridgeMix + delta(0.10),
                        drive = kp.drumPatch.drive + delta(0.08),
                        transientPunch = kp.drumPatch.transientPunch + delta(0.10),
                        snareSnappy = kp.drumPatch.snareSnappy + delta(0.10),
                        clapSpreadMs = kp.drumPatch.clapSpreadMs * drift(0.90, 1.12),
                        seed = newSeed
                    ).validated()
                    kp.copy(drumPatch = p, pcm = ShortArray(0))
                }
                kp.sub808Patch != null -> {
                    val p = kp.sub808Patch.copy(
                        tuneCents = kp.sub808Patch.tuneCents + rng.nextDouble(-12.0, 12.0).toFloat(),
                        decayMs = kp.sub808Patch.decayMs * drift(0.86, 1.16),
                        releaseMs = kp.sub808Patch.releaseMs * drift(0.88, 1.14),
                        toneHz = kp.sub808Patch.toneHz * drift(0.86, 1.16),
                        resonance = kp.sub808Patch.resonance * drift(0.90, 1.12),
                        filterEnvSemi = kp.sub808Patch.filterEnvSemi + rng.nextDouble(-4.0, 4.0).toFloat(),
                        secondHarmonic = kp.sub808Patch.secondHarmonic + delta(0.08),
                        thirdHarmonic = kp.sub808Patch.thirdHarmonic + delta(0.06),
                        subOsc = kp.sub808Patch.subOsc + delta(0.08),
                        waveShapeMix = kp.sub808Patch.waveShapeMix + delta(0.10),
                        drive = kp.sub808Patch.drive + delta(0.08),
                        punchSemi = kp.sub808Patch.punchSemi + rng.nextDouble(-2.5, 2.5).toFloat(),
                        transientPunch = kp.sub808Patch.transientPunch + delta(0.10)
                    ).validated()
                    kp.copy(sub808Patch = p, pcm = ShortArray(0))
                }
                kp.fmPatch != null -> {
                    val p = kp.fmPatch.copy(
                        carrierHz = kp.fmPatch.carrierHz * drift(0.94, 1.06),
                        decayMs = kp.fmPatch.decayMs * drift(0.86, 1.16),
                        mod1Index = kp.fmPatch.mod1Index * drift(0.84, 1.18),
                        mod1DecayMs = kp.fmPatch.mod1DecayMs * drift(0.86, 1.16),
                        mod2Index = kp.fmPatch.mod2Index * drift(0.84, 1.18),
                        mod2DecayMs = kp.fmPatch.mod2DecayMs * drift(0.86, 1.16),
                        op4Index = if (kp.fmPatch.op4Index > 0f) kp.fmPatch.op4Index * drift(0.85, 1.18) else 0f,
                        feedback = kp.fmPatch.feedback + delta(0.09),
                        pitchSweepSemi = kp.fmPatch.pitchSweepSemi + rng.nextDouble(-3.5, 3.5).toFloat(),
                        toneHz = kp.fmPatch.toneHz * drift(0.86, 1.16),
                        drive = kp.fmPatch.drive + delta(0.08),
                        seed = newSeed
                    ).validated()
                    kp.copy(fmPatch = p, pcm = ShortArray(0))
                }
                kp.modalPatch != null -> {
                    val p = kp.modalPatch.copy(
                        fundamentalHz = kp.modalPatch.fundamentalHz * drift(0.94, 1.06),
                        decayMs = kp.modalPatch.decayMs * drift(0.86, 1.16),
                        resonanceQ = kp.modalPatch.resonanceQ * drift(0.88, 1.14),
                        malletHardness = kp.modalPatch.malletHardness + delta(0.10),
                        damping = kp.modalPatch.damping + delta(0.08),
                        strikePosition = kp.modalPatch.strikePosition + delta(0.06),
                        pitchBendSemi = kp.modalPatch.pitchBendSemi + rng.nextDouble(-2.5, 2.5).toFloat(),
                        waveguideMix = if (kp.modalPatch.waveguideMix > 0f) kp.modalPatch.waveguideMix + delta(0.08) else 0f,
                        shellRoomMix = kp.modalPatch.shellRoomMix + delta(0.06),
                        toneHz = kp.modalPatch.toneHz * drift(0.86, 1.16),
                        drive = kp.modalPatch.drive + delta(0.08),
                        seed = newSeed
                    ).validated()
                    kp.copy(modalPatch = p, pcm = ShortArray(0))
                }
                kp.chipPatch != null -> {
                    val p = kp.chipPatch.copy(
                        baseHz = kp.chipPatch.baseHz * drift(0.94, 1.06),
                        decayMs = kp.chipPatch.decayMs * drift(0.86, 1.16),
                        pitchSweepSemi = kp.chipPatch.pitchSweepSemi + rng.nextDouble(-3.5, 3.5).toFloat(),
                        lfsrRateHz = kp.chipPatch.lfsrRateHz * drift(0.86, 1.16),
                        ringModRatio = kp.chipPatch.ringModRatio * drift(0.92, 1.08),
                        filterEnvSemi = kp.chipPatch.filterEnvSemi + rng.nextDouble(-4.0, 4.0).toFloat(),
                        toneHz = kp.chipPatch.toneHz * drift(0.86, 1.16),
                        drive = kp.chipPatch.drive + delta(0.08),
                        seed = newSeed
                    ).validated()
                    kp.copy(chipPatch = p, pcm = ShortArray(0))
                }
                kp.pdGrainPatch != null -> {
                    val p = kp.pdGrainPatch.copy(
                        carrierHz = kp.pdGrainPatch.carrierHz * drift(0.94, 1.06),
                        decayMs = kp.pdGrainPatch.decayMs * drift(0.86, 1.16),
                        pdAmount = kp.pdGrainPatch.pdAmount + delta(0.09),
                        pdDecayMs = kp.pdGrainPatch.pdDecayMs * drift(0.86, 1.16),
                        pdResonanceHarm = kp.pdGrainPatch.pdResonanceHarm * drift(0.88, 1.14),
                        dualLineMix = kp.pdGrainPatch.dualLineMix + delta(0.08),
                        grainMix = kp.pdGrainPatch.grainMix + delta(0.08),
                        grainCenterHz = kp.pdGrainPatch.grainCenterHz * drift(0.86, 1.16),
                        grainDensityHz = kp.pdGrainPatch.grainDensityHz * drift(0.88, 1.14),
                        grainScrubChirp = kp.pdGrainPatch.grainScrubChirp + delta(0.08),
                        toneHz = kp.pdGrainPatch.toneHz * drift(0.86, 1.16),
                        drive = kp.pdGrainPatch.drive + delta(0.08),
                        seed = newSeed
                    ).validated()
                    kp.copy(pdGrainPatch = p, pcm = ShortArray(0))
                }
                else -> {
                    val pcm = tweakRawPcm(kp.pcm, drift(0.95, 1.05), drift(0.90, 1.10), drift(0.90, 1.10), delta(0.06), checkCancel)
                    kp.copy(pcm = pcm)
                }
            }
            ensureActive()
            val shaped = KitShaper.shapeKit(
                pads = listOf(mutatedPad),
                dynamics = snap.dynamicsMode,
                tailLimit = snap.tailLimitMode,
                seed = newSeed,
                masterColor = snap.masterColorMode,
                checkCancelled = checkCancel
            ).first()
            ensureActive()
            var updatedListForHistory: List<PadSlotUi>? = null
            _state.update { st ->
                val curPads = when (tab) {
                    1 -> st.sub808Pads
                    2 -> st.fmPads
                    3 -> st.modalPads
                    4 -> st.chipPads
                    5 -> st.pdPads
                    6 -> st.hybridPads
                    else -> st.drumPads
                }
                if (padIdx !in curPads.indices) return@update st
                val updatedPads = curPads.toMutableList().apply {
                    this[padIdx] = this[padIdx].copy(kitPad = shaped)
                }
                updatedListForHistory = updatedPads
                val msg = "MUTATE %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase())
                when (tab) {
                    1 -> st.copy(sub808Pads = updatedPads, statusMessage = msg)
                    2 -> st.copy(fmPads = updatedPads, statusMessage = msg)
                    3 -> st.copy(modalPads = updatedPads, statusMessage = msg)
                    4 -> st.copy(chipPads = updatedPads, statusMessage = msg)
                    5 -> st.copy(pdPads = updatedPads, statusMessage = msg)
                    6 -> st.copy(hybridPads = updatedPads, statusMessage = msg)
                    else -> st.copy(drumPads = updatedPads, statusMessage = msg)
                }
            }
            updatedListForHistory?.let { list ->
                when (tab) {
                    1 -> sub808History.updateCurrentPads(list)
                    2 -> fmHistory.updateCurrentPads(list)
                    3 -> modalHistory.updateCurrentPads(list)
                    4 -> chipHistory.updateCurrentPads(list)
                    5 -> pdHistory.updateCurrentPads(list)
                    6 -> hybridHistory.updateCurrentPads(list)
                    else -> drumHistory.updateCurrentPads(list)
                }
            }
            previewPlayer.play(shaped.pcm, muteGroup = shaped.muteGroup)
            persistAsync()
        }
    }

    private fun tweakRawPcm(
        pcm: ShortArray,
        pitchRatio: Float,
        decayMult: Float,
        toneMult: Float,
        driveDelta: Float,
        checkCancelled: () -> Unit,
        resDelta: Float = 0f
    ): ShortArray {
        if (pcm.isEmpty()) return pcm
        var buf = if (pitchRatio != 1f) {
            val srcRate = (DrumSynth.SAMPLE_RATE * pitchRatio).roundToInt().coerceIn(8000, 192000)
            AudioDecoder.resampleLinear(pcm, channels = 1, srcRate = srcRate, dstRate = DrumSynth.SAMPLE_RATE)
        } else {
            pcm.copyOf()
        }
        if (buf.isEmpty()) return pcm

        if (decayMult < 0.99f) {
            val newLen = (buf.size * decayMult).roundToInt().coerceIn(minOf(1200, buf.size), buf.size)
            buf = buf.copyOf(newLen)
            val fadeLen = (newLen * 0.28).roundToInt().coerceAtLeast(16).coerceAtMost(newLen)
            val start = newLen - fadeLen
            for (i in 0 until fadeLen) {
                val env = 0.5 * (1.0 + cos(PI * i.toDouble() / fadeLen))
                buf[start + i] = (buf[start + i] * env).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        } else if (decayMult > 1.01f) {
            for (i in buf.indices) {
                val tNorm = i.toDouble() / buf.size
                val boost = 1.0 + (decayMult - 1.0) * 1.4 * tNorm
                val s = (buf[i] / 32768.0) * boost
                buf[i] = (SynthAudioCommon.softLimit(s) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (toneMult < 0.99f || toneMult > 1.01f) {
            val filter = if (toneMult < 1f) {
                BiquadFilter(5500.0, DrumSynth.SAMPLE_RATE, highPass = false)
            } else {
                BiquadFilter(320.0, DrumSynth.SAMPLE_RATE, highPass = true)
            }
            for (i in buf.indices) {
                if (i % 2048 == 0) checkCancelled()
                val x = buf[i] / 32768.0
                val y = if (toneMult < 1f) filter.process(x) else (x * 0.65 + filter.process(x) * 0.55)
                buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (driveDelta != 0f) {
            val drv = (driveDelta * 2.5).coerceIn(-0.4, 0.8)
            for (i in buf.indices) {
                if (i % 2048 == 0) checkCancelled()
                val x = buf[i] / 32768.0
                val y = if (drv > 0.0) {
                    SynthAudioCommon.saturate(x, drv, DriveCharacter.TAPE_WARMTH)
                } else {
                    x * (1.0 + drv * 0.5)
                }
                buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (abs(resDelta) > 0.01f) {
            if (resDelta > 0f) {
                val resFilter = ResonantSvf(1200.0, (1.1 + resDelta * 3.2).coerceIn(1.0, 5.0), DrumSynth.SAMPLE_RATE)
                for (i in buf.indices) {
                    if (i % 2048 == 0) checkCancelled()
                    val x = buf[i] / 32768.0
                    val y = x * 0.72 + resFilter.process(x) * 0.36
                    buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            } else {
                val dampFilter = BiquadFilter(9000.0, DrumSynth.SAMPLE_RATE, highPass = false)
                for (i in buf.indices) {
                    if (i % 2048 == 0) checkCancelled()
                    val x = buf[i] / 32768.0
                    val y = x * 0.55 + dampFilter.process(x) * 0.45
                    buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            }
        }

        buf[0] = 0
        buf[buf.lastIndex] = 0
        return AudioDecoder.matchHeadroom(buf, targetRmsDbfs = -15f)
    }


    // === CUSTOM USER KIT VAULT & COMPACT PATCH SHARE CODES ===

    private fun GeneratorUiState.hybridHybridGenreSafe(): String = resolvedHybridGenre.name

    fun buildActiveKitShareCode(): String {
        val current = _state.value
        val (tag, genreName, seed) = when (current.activeTab) {
            1 -> Triple("808", current.resolved808Genre.name, current.sub808SeedHex)
            2 -> Triple("FM", current.resolvedFmGenre.name, current.fmSeedHex)
            3 -> Triple("MDL", current.resolvedModalGenre.name, current.modalSeedHex)
            4 -> Triple("CHP", current.resolvedChipGenre.name, current.chipSeedHex)
            5 -> Triple("GRN", current.resolvedPdGenre.name, current.pdSeedHex)
            6 -> Triple("HYB", current.resolvedHybridGenre.name, current.hybridSeedHex)
            else -> Triple("VA", current.resolvedDrumGenre.name, current.drumSeedHex)
        }
        return KitShareCodec.encode(
            engineTag = tag,
            genreEnumName = genreName,
            rootNote = current.rootNote,
            scale = current.selectedScale,
            bpm = current.activeBpm,
            seedHex = seed,
            pads = current.activePads
        )
    }

    fun saveActiveKitToVault(customName: String = "") {
        val current = _state.value
        if (current.activeTab !in 0..6 || current.activePads.size != 16) return
        val (tag, genreShort, genreEnumName) = when (current.activeTab) {
            1 -> Triple("808", current.resolved808Genre.shortLabel, current.resolved808Genre.name)
            2 -> Triple("FM", current.resolvedFmGenre.shortLabel, current.resolvedFmGenre.name)
            3 -> Triple("MDL", current.resolvedModalGenre.shortLabel, current.resolvedModalGenre.name)
            4 -> Triple("CHP", current.resolvedChipGenre.shortLabel, current.resolvedChipGenre.name)
            5 -> Triple("GRN", current.resolvedPdGenre.shortLabel, current.resolvedPdGenre.name)
            6 -> Triple("HYB", current.resolvedHybridGenre.shortLabel, current.hybridHybridGenreSafe())
            else -> Triple("VA", current.resolvedDrumGenre.shortLabel, current.resolvedDrumGenre.name)
        }
        val seed = when (current.activeTab) {
            1 -> current.sub808SeedHex
            2 -> current.fmSeedHex
            3 -> current.modalSeedHex
            4 -> current.chipSeedHex
            5 -> current.pdSeedHex
            6 -> current.hybridSeedHex
            else -> current.drumSeedHex
        }
        val shareCode = buildActiveKitShareCode()
        viewModelScope.launch(Dispatchers.IO) {
            val saved = vaultStorage.saveKit(
                name = customName,
                engineTag = tag,
                genreShort = genreShort,
                genreEnumName = genreEnumName,
                seedHex = seed,
                rootNote = current.rootNote,
                scale = current.selectedScale,
                suggestedBpm = current.activeBpm,
                shareCode = shareCode,
                pads = current.activePads
            )
            val updatedList = vaultStorage.listKits()
            _state.update {
                it.copy(
                    savedKits = updatedList,
                    statusMessage = if (saved != null) "SAVED TO VAULT: ${saved.name.uppercase()}" else "ERR: VAULT SAVE FAILED"
                )
            }
        }
    }

    fun loadKitFromVault(kit: SavedUserKit) {
        viewModelScope.launch(Dispatchers.IO) {
            val loadedPads = vaultStorage.loadKitPads(kit)
            if (loadedPads == null || loadedPads.size != 16) {
                _state.update { it.copy(statusMessage = "ERR: CORRUPT VAULT KIT") }
                return@launch
            }
            val targetTab = when (kit.engineTag.uppercase(Locale.ROOT)) {
                "808" -> 1
                "FM" -> 2
                "MDL" -> 3
                "CHP" -> 4
                "GRN" -> 5
                "HYB" -> 6
                else -> 0
            }
            val snap = _state.value
            val decodedGenreName = kit.genreEnumName.ifEmpty {
                KitShareCodec.decode(kit.shareCode)?.genreName.orEmpty()
            }
            lastKitTab = targetTab
            when (targetTab) {
                1 -> {
                    sub808RollJob?.cancel()
                    val g = runCatching { Sub808Genre.valueOf(decodedGenreName) }.getOrElse { snap.resolved808Genre }
                    val (canPrev, canNext) = sub808History.push(kit.seedHex, g, loadedPads)
                    _state.update { it.copy(activeTab = 1, resolved808Genre = g, sub808SeedHex = kit.seedHex, sub808Pads = loadedPads, canPrev808Kit = canPrev, canNext808Kit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED 808: ${kit.name.uppercase()}") }
                }
                2 -> {
                    fmRollJob?.cancel()
                    val g = runCatching { FmDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedFmGenre }
                    val (canPrev, canNext) = fmHistory.push(kit.seedHex, g, loadedPads)
                    _state.update { it.copy(activeTab = 2, resolvedFmGenre = g, fmSeedHex = kit.seedHex, fmPads = loadedPads, canPrevFmKit = canPrev, canNextFmKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED FM: ${kit.name.uppercase()}") }
                }
                3 -> {
                    modalRollJob?.cancel()
                    val g = runCatching { ModalDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedModalGenre }
                    val (canPrev, canNext) = modalHistory.push(kit.seedHex, g, loadedPads)
                    _state.update { it.copy(activeTab = 3, resolvedModalGenre = g, modalSeedHex = kit.seedHex, modalPads = loadedPads, canPrevModalKit = canPrev, canNextModalKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED MDL: ${kit.name.uppercase()}") }
                }
                4 -> {
                    chipRollJob?.cancel()
                    val g = runCatching { ChipDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedChipGenre }
                    val (canPrev, canNext) = chipHistory.push(kit.seedHex, g, loadedPads)
                    _state.update { it.copy(activeTab = 4, resolvedChipGenre = g, chipSeedHex = kit.seedHex, chipPads = loadedPads, canPrevChipKit = canPrev, canNextChipKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED CHP: ${kit.name.uppercase()}") }
                }
                5 -> {
                    pdRollJob?.cancel()
                    val g = runCatching { PdGrainGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedPdGenre }
                    val (canPrev, canNext) = pdHistory.push(kit.seedHex, g, loadedPads)
                    _state.update { it.copy(activeTab = 5, resolvedPdGenre = g, pdSeedHex = kit.seedHex, pdPads = loadedPads, canPrevPdKit = canPrev, canNextPdKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED GRN: ${kit.name.uppercase()}") }
                }
                6 -> {
                    hybridRollJob?.cancel()
                    val g = runCatching { HybridKitGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedHybridGenre }
                    val (canPrev, canNext) = hybridHistory.push(kit.seedHex, g, loadedPads)
                    _state.update { it.copy(activeTab = 6, resolvedHybridGenre = g, hybridSeedHex = kit.seedHex, hybridPads = loadedPads, canPrevHybridKit = canPrev, canNextHybridKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED HYB: ${kit.name.uppercase()}") }
                }
                else -> {
                    drumRollJob?.cancel()
                    val g = runCatching { KitFlavor.valueOf(decodedGenreName) }.getOrElse { snap.resolvedDrumGenre }
                    val (canPrev, canNext) = drumHistory.push(kit.seedHex, g, loadedPads)
                    _state.update { it.copy(activeTab = 0, resolvedDrumGenre = g, drumSeedHex = kit.seedHex, drumPads = loadedPads, canPrevDrumKit = canPrev, canNextDrumKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED VA: ${kit.name.uppercase()}") }
                }
            }
            persistAsync()
        }
    }

    fun deleteKitFromVault(kitId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            vaultStorage.deleteKit(kitId)
            val updatedList = vaultStorage.listKits()
            _state.update { it.copy(savedKits = updatedList, statusMessage = "REMOVED KIT FROM VAULT") }
        }
    }

    fun importKitShareCode(rawCode: String): Boolean {
        val decoded = KitShareCodec.decode(rawCode)
        if (decoded == null) {
            _state.update { it.copy(statusMessage = "ERR: INVALID SHARE CODE") }
            return false
        }
        val seedInt = decoded.seedHex.toIntOrNull(16) ?: 0x0404
        val seededRandom = Random(seedInt)
        val current = _state.value
        val targetTab = when (decoded.engineTag) {
            "808" -> 1
            "FM" -> 2
            "MDL" -> 3
            "CHP" -> 4
            "GRN" -> 5
            "HYB" -> 6
            else -> 0
        }

        when (targetTab) {
            1 -> sub808RollJob?.cancel()
            2 -> fmRollJob?.cancel()
            3 -> modalRollJob?.cancel()
            4 -> chipRollJob?.cancel()
            5 -> pdRollJob?.cancel()
            6 -> hybridRollJob?.cancel()
            else -> drumRollJob?.cancel()
        }
        viewModelScope.launch(Dispatchers.Default) {
            lastKitTab = targetTab
            when (targetTab) {
                1 -> {
                    val g = runCatching { Sub808Genre.valueOf(decoded.genreName) }.getOrElse { Sub808Genre.ANY }
                    val resG = Sub808Synth.resolveGenre(g, seededRandom)
                    val rawPads = Sub808KitGenerator.generateRandom808Kit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = sub808History.push(decoded.seedHex, resG, slots)
                    _state.update { it.copy(activeTab = 1, selected808Genre = g, resolved808Genre = resG, sub808SeedHex = decoded.seedHex, sub808Pads = slots, canPrev808Kit = canPrev, canNext808Kit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED 808: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                2 -> {
                    val g = runCatching { FmDrumGenre.valueOf(decoded.genreName) }.getOrElse { FmDrumGenre.ANY }
                    val resG = FmDrumSynth.resolveGenre(g, seededRandom)
                    val rawPads = FmDrumSynth.generateRandomFmKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = fmHistory.push(decoded.seedHex, resG, slots)
                    _state.update { it.copy(activeTab = 2, selectedFmGenre = g, resolvedFmGenre = resG, fmSeedHex = decoded.seedHex, fmPads = slots, canPrevFmKit = canPrev, canNextFmKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED FM: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                3 -> {
                    val g = runCatching { ModalDrumGenre.valueOf(decoded.genreName) }.getOrElse { ModalDrumGenre.ANY }
                    val resG = ModalDrumSynth.resolveGenre(g, seededRandom)
                    val rawPads = ModalDrumSynth.generateRandomModalKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = modalHistory.push(decoded.seedHex, resG, slots)
                    _state.update { it.copy(activeTab = 3, selectedModalGenre = g, resolvedModalGenre = resG, modalSeedHex = decoded.seedHex, modalPads = slots, canPrevModalKit = canPrev, canNextModalKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED MDL: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                4 -> {
                    val g = runCatching { ChipDrumGenre.valueOf(decoded.genreName) }.getOrElse { ChipDrumGenre.ANY }
                    val resG = ChipDrumSynth.resolveGenre(g, seededRandom)
                    val rawPads = ChipDrumSynth.generateRandomChipKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = chipHistory.push(decoded.seedHex, resG, slots)
                    _state.update { it.copy(activeTab = 4, selectedChipGenre = g, resolvedChipGenre = resG, chipSeedHex = decoded.seedHex, chipPads = slots, canPrevChipKit = canPrev, canNextChipKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED CHP: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                5 -> {
                    val g = runCatching { PdGrainGenre.valueOf(decoded.genreName) }.getOrElse { PdGrainGenre.ANY }
                    val resG = PdGrainDrumSynth.resolveGenre(g, seededRandom)
                    val rawPads = PdGrainDrumSynth.generateRandomPdGrainKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = pdHistory.push(decoded.seedHex, resG, slots)
                    _state.update { it.copy(activeTab = 5, selectedPdGenre = g, resolvedPdGenre = resG, pdSeedHex = decoded.seedHex, pdPads = slots, canPrevPdKit = canPrev, canNextPdKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED GRN: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                6 -> {
                    val g = runCatching { HybridKitGenre.valueOf(decoded.genreName) }.getOrElse { HybridKitGenre.ANY }
                    val resG = HybridKitGenerator.resolveGenre(g, seededRandom)
                    val rawPads = HybridKitGenerator.generateRandomHybridKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = hybridHistory.push(decoded.seedHex, resG, slots)
                    _state.update { it.copy(activeTab = 6, selectedHybridGenre = g, resolvedHybridGenre = resG, hybridSeedHex = decoded.seedHex, hybridPads = slots, canPrevHybridKit = canPrev, canNextHybridKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED HYB: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                else -> {
                    val g = runCatching { KitFlavor.valueOf(decoded.genreName) }.getOrElse { KitFlavor.RANDOM }
                    val resG = KitGenerator.resolveFlavor(g, seededRandom)
                    val rawPads = KitGenerator.generateRandomKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = drumHistory.push(decoded.seedHex, resG, slots)
                    _state.update { it.copy(activeTab = 0, selectedDrumGenre = g, resolvedDrumGenre = resG, drumSeedHex = decoded.seedHex, drumPads = slots, canPrevDrumKit = canPrev, canNextDrumKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED VA: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            persistAsync()
        }
        return true
    }

    // === MULTI-BANK BATCH QUEUE ===

    fun queueActiveKitToBank(bankChar: Char) {
        val current = _state.value
        val tab = current.activeTab
        if (tab !in 0..6 || current.activePads.size != 16) return
        val (tag, genreLabel, seed) = when (tab) {
            1 -> Triple("808", current.resolved808Genre.shortLabel, current.sub808SeedHex)
            2 -> Triple("FM", current.resolvedFmGenre.shortLabel, current.fmSeedHex)
            3 -> Triple("MDL", current.resolvedModalGenre.shortLabel, current.modalSeedHex)
            4 -> Triple("CHP", current.resolvedChipGenre.shortLabel, current.chipSeedHex)
            5 -> Triple("GRN", current.resolvedPdGenre.shortLabel, current.pdSeedHex)
            6 -> Triple("HYB", current.resolvedHybridGenre.shortLabel, current.hybridSeedHex)
            else -> Triple("VA", current.resolvedDrumGenre.shortLabel, current.drumSeedHex)
        }
        val entry = BatchBankEntry(
            bankChar = bankChar,
            engineTag = tag,
            genreLabel = genreLabel,
            seedHex = seed,
            suggestedBpm = current.activeBpm,
            is808Kit = (tab == 1),
            pads = current.activePads.map { it.kitPad }
        )
        _state.update {
            val nextQueue = (it.batchQueue + (bankChar to entry)).toSortedMap()
            it.copy(
                batchQueue = nextQueue,
                statusMessage = "QUEUED BANK $bankChar: [$tag] ${genreLabel.uppercase()} (${nextQueue.size} BANKS)"
            )
        }
    }

    fun removeBankFromQueue(bankChar: Char) {
        _state.update {
            val nextQueue = (it.batchQueue - bankChar).toSortedMap()
            it.copy(
                batchQueue = nextQueue,
                statusMessage = "REMOVED BANK $bankChar FROM QUEUE (${nextQueue.size} LEFT)"
            )
        }
    }

    fun clearBatchQueue() {
        _state.update { it.copy(batchQueue = emptyMap(), statusMessage = "BATCH QUEUE CLEARED") }
    }


    // === EXPORT CHECKBOX OPTIONS (USB 404 BANKS, 16B / 24B / 32F WAV, ZIP OR NOT) ===

    fun toggleExportUsb404Banks() {
        _state.update { cur ->
            val next = !cur.exportUsb404Banks
            // Ensure at least one export target remains checked
            if (!next && cur.exportWavFormats.isEmpty()) {
                cur.copy(exportUsb404Banks = false, exportWavFormats = setOf(WavBitFormat.PCM_16BIT))
            } else {
                cur.copy(exportUsb404Banks = next)
            }
        }
    }

    fun toggleExportWavFormat(format: WavBitFormat) {
        _state.update { cur ->
            val updated = if (format in cur.exportWavFormats) {
                cur.exportWavFormats - format
            } else {
                cur.exportWavFormats + format
            }
            if (updated.isEmpty() && !cur.exportUsb404Banks) {
                cur.copy(exportUsb404Banks = true, exportWavFormats = emptySet())
            } else {
                cur.copy(exportWavFormats = updated)
            }
        }
    }

    fun toggleExportAsZip() {
        _state.update { cur -> cur.copy(exportAsZip = !cur.exportAsZip) }
    }

    fun prepareUnzippedExport(bankChar: Char) {
        pendingLocalZipBank = bankChar
        pendingLocalZipTab = _state.value.activeTab.takeIf { it in 0..6 } ?: lastKitTab
    }

    private fun buildKitFolderName(bankChar: Char, tab: Int, st: GeneratorUiState): String {
        val rawGenre = when (tab) {
            1 -> st.resolved808Genre.shortLabel
            2 -> st.resolvedFmGenre.shortLabel
            3 -> st.resolvedModalGenre.shortLabel
            4 -> st.resolvedChipGenre.shortLabel
            5 -> st.resolvedPdGenre.shortLabel
            6 -> st.resolvedHybridGenre.shortLabel
            else -> st.resolvedDrumGenre.shortLabel
        }
        val seedHex = when (tab) {
            1 -> st.sub808SeedHex
            2 -> st.fmSeedHex
            3 -> st.modalSeedHex
            4 -> st.chipSeedHex
            5 -> st.pdSeedHex
            6 -> st.hybridSeedHex
            else -> st.drumSeedHex
        }
        val prefix = when (tab) {
            1 -> "SP404_808"
            2 -> "SP404_FM"
            3 -> "SP404_MDL"
            4 -> "SP404_CHIP"
            5 -> "SP404_GRN"
            6 -> "SP404_HYB"
            else -> "SP404_VA"
        }
        val cleanGenre = rawGenre.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifEmpty { "KIT" }
        return "${prefix}_BANK_${bankChar}_${cleanGenre}_$seedHex"
    }

    fun writeUnzippedKitToTreeUri(treeUri: Uri?) {
        if (treeUri == null) {
            _state.update { it.copy(statusMessage = "FOLDER EXPORT CANCELLED") }
            return
        }
        val current = _state.value
        val bank = pendingLocalZipBank
        val tab = pendingLocalZipTab
        val pads = when (tab) {
            1 -> current.sub808Pads
            2 -> current.fmPads
            3 -> current.modalPads
            4 -> current.chipPads
            5 -> current.pdPads
            6 -> current.hybridPads
            else -> current.drumPads
        }
        if (pads.size != 16) return
        val formats = current.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }
        val (genreLabel, baseBpm, kindTag) = when (tab) {
            1 -> Triple("808_${current.resolved808Genre.shortLabel}", current.resolved808Genre.suggestedBpm(), "808")
            2 -> Triple("FM_${current.resolvedFmGenre.shortLabel}", current.resolvedFmGenre.suggestedBpm(), "FM")
            3 -> Triple("MDL_${current.resolvedModalGenre.shortLabel}", current.resolvedModalGenre.suggestedBpm(), "MDL")
            4 -> Triple("CHIP_${current.resolvedChipGenre.shortLabel}", current.resolvedChipGenre.suggestedBpm(), "CHIP")
            5 -> Triple("GRN_${current.resolvedPdGenre.shortLabel}", current.resolvedPdGenre.suggestedBpm(), "GRN")
            6 -> Triple("HYB_${current.resolvedHybridGenre.shortLabel}", current.resolvedHybridGenre.suggestedBpm(), "HYB")
            else -> Triple("VA_${current.resolvedDrumGenre.shortLabel}", current.resolvedDrumGenre.suggestedBpm(), "VA")
        }
        val bpm = current.grooveBpmOverride ?: baseBpm
        val folderName = buildKitFolderName(bank, tab, current)

        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isExporting = true, statusMessage = "WRITING WAV FOLDER $bank...") }
            val res = runCatchingCancellable {
                exporter.exportUnzippedToTreeUri(
                    treeUri = treeUri,
                    folderName = folderName,
                    bankChar = bank,
                    genreTag = genreLabel,
                    suggestedBpm = bpm,
                    pads = pads.map { it.kitPad },
                    formats = formats
                )
            }
            val fmtTags = formats.joinToString("+") { it.shortTag }
            _state.update {
                it.copy(
                    isExporting = false,
                    statusMessage = res.fold(
                        onSuccess = { count -> "OK: SAVED $count WAVs ($fmtTags) -> $folderName" },
                        onFailure = { err -> "ERR: ${err.message ?: "FOLDER WRITE FAIL"}" }
                    )
                )
            }
        }
    }

    fun writeBatchUnzippedToTreeUri(treeUri: Uri?) {
        if (treeUri == null) {
            _state.update { it.copy(statusMessage = "BATCH FOLDER CANCELLED") }
            return
        }
        val current = _state.value
        val entries = current.batchQueue.values.toList()
        if (entries.isEmpty()) return
        val formats = current.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }

        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isExporting = true, statusMessage = "WRITING ${entries.size}-BANK WAV FOLDERS...") }
            val res = runCatchingCancellable {
                exporter.exportBatchUnzippedToTreeUri(treeUri, current.targetProject, entries, formats)
            }
            val fmtTags = formats.joinToString("+") { it.shortTag }
            _state.update {
                it.copy(
                    isExporting = false,
                    statusMessage = res.fold(
                        onSuccess = { count -> "OK: SAVED $count WAVs ($fmtTags) FOR ${entries.size} BANKS" },
                        onFailure = { err -> "ERR: ${err.message ?: "BATCH FOLDER FAIL"}" }
                    )
                )
            }
        }
    }

    fun prepareBatchZipFilename(): String {
        val current = _state.value
        val banksTag = current.batchQueue.keys.joinToString("")
        return "SP404_PRJ%02d_BATCH_%s.zip".format(Locale.ROOT, current.targetProject, banksTag.ifEmpty { "SESSION" })
    }

    fun writeBatchZipToUri(uri: Uri?) {
        if (uri == null) {
            _state.update { it.copy(statusMessage = "BATCH EXPORT CANCELLED") }
            return
        }
        val current = _state.value
        val entries = current.batchQueue.values.toList()
        if (entries.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isExporting = true, statusMessage = "WRITING ${entries.size}-BANK ZIP...") }
            val res = runCatchingCancellable {
                val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Cannot open destination URI")
                out.use { stream ->
                    exporter.exportBatchLocalZip(stream, current.targetProject, entries, current.exportWavFormats)
                }
            }
            _state.update {
                it.copy(
                    isExporting = false,
                    statusMessage = res.fold(
                        onSuccess = { "OK: SAVED ${entries.size}-BANK ZIP (${entries.joinToString("") { e -> e.bankChar.toString() }})" },
                        onFailure = { err -> "ERR: ${err.message ?: "BATCH ZIP FAIL"}" }
                    )
                )
            }
        }
    }

    fun exportBatchQueueToSp404(onNeedUsbPermission: (UsbDevice) -> Unit, onCompleted: () -> Unit = {}) {
        val device = exporter.findSp404Device()
        if (device == null) {
            _state.update { it.copy(usbConnected = false, statusMessage = "ERR: SP-404MKII NOT FOUND ON USB") }
            return
        }
        if (!exporter.hasPermission(device)) {
            onNeedUsbPermission(device)
            return
        }
        val current = _state.value
        val entries = current.batchQueue.values.toList()
        if (current.isExporting || entries.isEmpty()) return

        viewModelScope.launch {
            _state.update { it.copy(isExporting = true, statusMessage = "BATCH CONNECTING USB...") }
            val result = exporter.exportBatchBanks(
                device = device,
                projectNum1Based = current.targetProject,
                entries = entries,
                mode = if (current.exportTarget == UsbExportTarget.LOCAL_SD_ZIP) UsbExportTarget.DIRECT_BANK else current.exportTarget,
                busFxMode = current.busFxMode
            ) { cur, total, msg ->
                _state.update { it.copy(statusMessage = "[$cur/$total] $msg") }
            }
            _state.update {
                it.copy(
                    isExporting = false,
                    statusMessage = result.fold(
                        onSuccess = { "OK: ${entries.size} BANKS (${entries.joinToString("") { e -> e.bankChar.toString() }}) EXPORTED" },
                        onFailure = { err -> "ERR: ${err.message ?: "BATCH USB FAIL"}" }
                    )
                )
            }
            if (result.isSuccess) onCompleted()
        }
    }

    fun prepareLocalZipFilename(bankChar: Char): String {
        val current = _state.value
        val tab = current.activeTab.takeIf { it in 0..6 } ?: lastKitTab
        pendingLocalZipBank = bankChar
        pendingLocalZipTab = tab
        val rawGenre = when (tab) {
            1 -> current.resolved808Genre.shortLabel
            2 -> current.resolvedFmGenre.shortLabel
            3 -> current.resolvedModalGenre.shortLabel
            4 -> current.resolvedChipGenre.shortLabel
            5 -> current.resolvedPdGenre.shortLabel
            6 -> current.resolvedHybridGenre.shortLabel
            else -> current.resolvedDrumGenre.shortLabel
        }
        val seedHex = when (tab) {
            1 -> current.sub808SeedHex
            2 -> current.fmSeedHex
            3 -> current.modalSeedHex
            4 -> current.chipSeedHex
            5 -> current.pdSeedHex
            6 -> current.hybridSeedHex
            else -> current.drumSeedHex
        }
        val prefix = when (tab) {
            1 -> "SP404_808"
            2 -> "SP404_FM"
            3 -> "SP404_MDL"
            4 -> "SP404_CHIP"
            5 -> "SP404_GRN"
            6 -> "SP404_HYB"
            else -> "SP404_VA"
        }
        val cleanGenre = rawGenre.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifEmpty { "KIT" }
        return "${prefix}_BANK_${bankChar}_${cleanGenre}_$seedHex.zip"
    }

    fun writeLocalZipToUri(uri: Uri?) {
        if (uri == null) {
            _state.update { it.copy(statusMessage = "EXPORT CANCELLED") }
            return
        }
        val current = _state.value
        val bank = pendingLocalZipBank
        val tab = pendingLocalZipTab
        val pads = when (tab) {
            1 -> current.sub808Pads
            2 -> current.fmPads
            3 -> current.modalPads
            4 -> current.chipPads
            5 -> current.pdPads
            6 -> current.hybridPads
            else -> current.drumPads
        }
        if (pads.size != 16) return

        val (genreLabel, baseBpm, kindTag) = when (tab) {
            1 -> Triple("808_${current.resolved808Genre.shortLabel}", current.resolved808Genre.suggestedBpm(), "808")
            2 -> Triple("FM_${current.resolvedFmGenre.shortLabel}", current.resolvedFmGenre.suggestedBpm(), "FM")
            3 -> Triple("MDL_${current.resolvedModalGenre.shortLabel}", current.resolvedModalGenre.suggestedBpm(), "MDL")
            4 -> Triple("CHIP_${current.resolvedChipGenre.shortLabel}", current.resolvedChipGenre.suggestedBpm(), "CHIP")
            5 -> Triple("GRN_${current.resolvedPdGenre.shortLabel}", current.resolvedPdGenre.suggestedBpm(), "GRN")
            6 -> Triple("HYB_${current.resolvedHybridGenre.shortLabel}", current.resolvedHybridGenre.suggestedBpm(), "HYB")
            else -> Triple("VA_${current.resolvedDrumGenre.shortLabel}", current.resolvedDrumGenre.suggestedBpm(), "VA")
        }
        val bpm = current.grooveBpmOverride ?: baseBpm

        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isExporting = true, statusMessage = "WRITING ZIP BANK $bank...") }
            val res = runCatchingCancellable {
                val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Cannot open destination URI")
                out.use { stream ->
                    exporter.exportLocalZip(
                        outputStream = stream,
                        bankChar = bank,
                        genreTag = genreLabel,
                        suggestedBpm = bpm,
                        pads = pads.map { it.kitPad },
                        formats = current.exportWavFormats
                    )
                }
            }
            _state.update {
                it.copy(
                    isExporting = false,
                    statusMessage = res.fold(
                        onSuccess = { "OK: SAVED $kindTag ZIP -> BANK $bank" },
                        onFailure = { err -> "ERR: ${err.message ?: "ZIP FAIL"}" }
                    )
                )
            }
        }
    }

    fun exportActiveKitToSp404Bank(bankChar: Char, onNeedUsbPermission: (UsbDevice) -> Unit, onCompleted: () -> Unit = {}) {
        val device = exporter.findSp404Device()
        if (device == null) {
            _state.update { it.copy(usbConnected = false, statusMessage = "ERR: SP-404MKII NOT FOUND ON USB") }
            return
        }
        if (!exporter.hasPermission(device)) {
            onNeedUsbPermission(device)
            return
        }

        val current = _state.value
        val tab = current.activeTab.takeIf { it in 0..6 } ?: lastKitTab
        val pads = when (tab) {
            1 -> current.sub808Pads
            2 -> current.fmPads
            3 -> current.modalPads
            4 -> current.chipPads
            5 -> current.pdPads
            6 -> current.hybridPads
            else -> current.drumPads
        }
        if (current.isExporting || pads.size != 16) return

        val (baseBpm, genreTag, kindTag) = when (tab) {
            1 -> Triple(current.resolved808Genre.suggestedBpm(), "808_${current.resolved808Genre.shortLabel}", "808")
            2 -> Triple(current.resolvedFmGenre.suggestedBpm(), "FM_${current.resolvedFmGenre.shortLabel}", "FM")
            3 -> Triple(current.resolvedModalGenre.suggestedBpm(), "MDL_${current.resolvedModalGenre.shortLabel}", "MDL")
            4 -> Triple(current.resolvedChipGenre.suggestedBpm(), "CHIP_${current.resolvedChipGenre.shortLabel}", "CHIP")
            5 -> Triple(current.resolvedPdGenre.suggestedBpm(), "GRN_${current.resolvedPdGenre.shortLabel}", "GRN")
            6 -> Triple(current.resolvedHybridGenre.suggestedBpm(), "HYB_${current.resolvedHybridGenre.shortLabel}", "HYB")
            else -> Triple(current.resolvedDrumGenre.suggestedBpm(), "VA_${current.resolvedDrumGenre.shortLabel}", "VA")
        }
        val bpm = current.grooveBpmOverride ?: baseBpm

        viewModelScope.launch {
            _state.update { it.copy(isExporting = true, statusMessage = "CONNECTING USB...") }
            val result = exporter.exportBank(
                device = device,
                projectNum1Based = current.targetProject,
                targetBank = bankChar,
                pads = pads.map { it.kitPad },
                mode = if (current.exportTarget == UsbExportTarget.LOCAL_SD_ZIP) UsbExportTarget.DIRECT_BANK else current.exportTarget,
                busFxMode = current.busFxMode,
                is808Kit = (tab == 1),
                suggestedBpm = bpm,
                genreTag = genreTag
            ) { cur, total, msg ->
                _state.update { it.copy(statusMessage = "[$cur/$total] $msg") }
            }

            _state.update {
                it.copy(
                    isExporting = false,
                    statusMessage = result.fold(
                        onSuccess = { "OK: $kindTag BANK $bankChar ($bpm BPM) EXPORTED" },
                        onFailure = { err -> "ERR: ${err.message ?: "USB FAIL"}" }
                    )
                )
            }
            if (result.isSuccess) onCompleted()
        }
    }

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
        val prevMidi = before.midiLiveTarget
        val prevColor = before.masterColorMode
        val prevTail = before.tailLimitMode
        val prevDynamics = before.dynamicsMode
        val prevRoot = before.rootNote
        val prevScale = before.selectedScale
        val clampedRoot = rootNote.coerceIn(36, 47)

        _state.update {
            it.copy(
                exportTarget = exportTarget,
                busFxMode = busFxMode,
                midiLiveTarget = midiLiveTarget,
                tailLimitMode = tailLimitMode,
                dynamicsMode = dynamicsMode,
                masterColorMode = masterColorMode,
                orientationMode = orientationMode,
                targetProject = targetProject.coerceIn(1, 16),
                rootNote = clampedRoot,
                selectedScale = selectedScale,
                keepLocksOnGenreChange = keepLocks,
                autoRollOnGenreChange = autoRoll,
                asciiTheme = theme,
                hapticsEnabled = haptics
            )
        }
        if (midiLiveTarget != prevMidi) {
            if (midiLiveTarget == UsbMidiLiveTarget.OFF) {
                midiTrigger.close()
            } else {
                midiTrigger.ensureConnected()
            }
        }
        if (masterColorMode != prevColor ||
            tailLimitMode != prevTail ||
            dynamicsMode != prevDynamics ||
            clampedRoot != prevRoot ||
            selectedScale != prevScale
        ) {
            rollActiveKit()
        } else {
            persistAsync()
        }
    }

    override fun onCleared() {
        grooveJob?.cancel()
        drumRollJob?.cancel()
        sub808RollJob?.cancel()
        fmRollJob?.cancel()
        modalRollJob?.cancel()
        chipRollJob?.cancel()
        pdRollJob?.cancel()
        hybridRollJob?.cancel()
        tweakJob?.cancel()
        padFlashJobs.values.forEach { it.cancel() }
        previewPlayer.shutdown()
        midiTrigger.close()
        powerMonitor.cleanup()
        super.onCleared()
    }

    private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Result.failure(t)
        }
}
