package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.storage.SavedUserKit
import com.dedanche.sp404companion.core.trxs.KitData
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.ExportTargetProfile
import com.dedanche.sp404companion.core.usb.MultiSamplerFormat
import com.dedanche.sp404companion.core.usb.SampleChainBuilder
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import com.dedanche.sp404companion.core.usb.WavBitFormat

enum class AsciiTheme(
    val label: String,
    val fgHex: Long,
    val bgHex: Long,
    val dimHex: Long,
    val accentHex: Long = fgHex,
    val padPaletteHex: List<Long> = emptyList(),
    val panelHex: Long = bgHex,
    val panelHighHex: Long = bgHex,
    val panelLowHex: Long = bgHex,
    val headerHex: Long = bgHex,
    val controlHex: Long = bgHex,
    val controlHoverHex: Long = dimHex,
    val controlPressHex: Long = bgHex,
    val borderHex: Long = dimHex,
    val accentHoverHex: Long = accentHex,
    val accentDarkHex: Long = accentHex,
    val signalHex: Long = fgHex,
    val screenHex: Long = bgHex
) {
    STUDIO_EMBER(
        label = "STUDIO EMBER",
        fgHex = 0xFFF1F3F2,
        bgHex = 0xFF0A0B0D,
        dimHex = 0xFFB0B8B6,
        accentHex = 0xFFFF704A,
        padPaletteHex = listOf(
            0xFFFF7A55,
            0xFFFFBD5B,
            0xFF62D8A3,
            0xFF67C7F5
        ),
        panelHex = 0xFF171A1E,
        panelHighHex = 0xFF1E2227,
        panelLowHex = 0xFF101215,
        headerHex = 0xFF101215,
        controlHex = 0xFF24292F,
        controlHoverHex = 0xFF30363D,
        controlPressHex = 0xFF131619,
        borderHex = 0xFF30363D,
        accentHoverHex = 0xFFFF8C6F,
        accentDarkHex = 0xFFC74D33,
        signalHex = 0xFF73D9A5,
        screenHex = 0xFF131619
    ),
    TR8S_MACHINE(
        label = "TR-8S MACHINE",
        fgHex = 0xFFF4F1E8,
        bgHex = 0xFF0D0F10,
        dimHex = 0xFFA8AFAC,
        accentHex = 0xFFF04424,
        padPaletteHex = listOf(
            0xFFFF2538,
            0xFFFF7900,
            0xFFFFD400,
            0xFFA5FF00,
            0xFF00C864,
            0xFF00CBE6,
            0xFF67B7FF,
            0xFF3568FF,
            0xFF8747FF,
            0xFFE000FF,
            0xFFFF55A5,
            0xFFF5F7F8
        ),
        panelHex = 0xFF1C2022,
        panelHighHex = 0xFF2B3032,
        panelLowHex = 0xFF101314,
        headerHex = 0xFF252A2C,
        controlHex = 0xFF343A3D,
        controlHoverHex = 0xFF485054,
        controlPressHex = 0xFF161A1B,
        borderHex = 0xFF4D565A,
        accentHoverHex = 0xFFFF6B49,
        accentDarkHex = 0xFF9E2815,
        signalHex = 0xFFB9F52A,
        screenHex = 0xFF071812
    ),
    TR6S_MACHINE(
        label = "TR-6S MACHINE",
        fgHex = 0xFFF5F7F8,
        bgHex = 0xFF0B1114,
        dimHex = 0xFFAFC0C8,
        accentHex = 0xFF13BDD0,
        padPaletteHex = listOf(
            0xFFFF2538,
            0xFFFF7900,
            0xFFFFD400,
            0xFFA5FF00,
            0xFF00C864,
            0xFF00CBE6,
            0xFF67B7FF,
            0xFF3568FF,
            0xFF8747FF,
            0xFFE000FF,
            0xFFFF55A5,
            0xFFF5F7F8
        ),
        panelHex = 0xFF172329,
        panelHighHex = 0xFF26363E,
        panelLowHex = 0xFF0A1419,
        headerHex = 0xFF213139,
        controlHex = 0xFF2D424B,
        controlHoverHex = 0xFF3C5661,
        controlPressHex = 0xFF132229,
        borderHex = 0xFF4B6672,
        accentHoverHex = 0xFF49D7E6,
        accentDarkHex = 0xFF087A89,
        signalHex = 0xFFFF704A,
        screenHex = 0xFF07191D
    ),
    SP404_MKII(
        label = "SP-404 MKII",
        fgHex = 0xFFFF8C24,
        bgHex = 0xFF141619,
        dimHex = 0xFFC9874D,
        accentHex = 0xFF00E5FF,
        panelHex = 0xFF1E2126,
        panelHighHex = 0xFF2B3038,
        panelLowHex = 0xFF0F1114,
        headerHex = 0xFF23272E,
        controlHex = 0xFF31363F,
        controlHoverHex = 0xFF3E4550,
        controlPressHex = 0xFF1A1D22,
        borderHex = 0xFF4D5460,
        accentHoverHex = 0xFF4CEEFF,
        accentDarkHex = 0xFF008B9C,
        signalHex = 0xFFFFA940,
        screenHex = 0xFF0B0E12
    ),
    BW(
        label = "B&W MONO",
        fgHex = 0xFFFFFFFF,
        bgHex = 0xFF050505,
        dimHex = 0xFFB0B0B0,
        accentHex = 0xFFFFFFFF,
        panelHex = 0xFF121212,
        panelHighHex = 0xFF202020,
        panelLowHex = 0xFF080808,
        headerHex = 0xFF1A1A1A,
        controlHex = 0xFF282828,
        controlHoverHex = 0xFF363636,
        controlPressHex = 0xFF101010,
        borderHex = 0xFF5A5A5A,
        accentHoverHex = 0xFFE6E6E6,
        accentDarkHex = 0xFF8C8C8C,
        signalHex = 0xFFFFFFFF,
        screenHex = 0xFF000000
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
    BROWN(
        label = "ESPRESSO",
        fgHex = 0xFFE2A874,
        bgHex = 0xFF120B07,
        dimHex = 0xFFC0936A,
        accentHex = 0xFFFFC18A,
        panelHex = 0xFF1E130D,
        panelHighHex = 0xFF2E1E15,
        panelLowHex = 0xFF0E0805,
        headerHex = 0xFF261810,
        controlHex = 0xFF362419,
        controlHoverHex = 0xFF473022,
        controlPressHex = 0xFF1A100B,
        borderHex = 0xFF5E412F,
        accentHoverHex = 0xFFFFD4AD,
        accentDarkHex = 0xFF9E6A3E,
        signalHex = 0xFFFFC978,
        screenHex = 0xFF0C0704
    ),
    RASTA(
        label = "RASTA",
        fgHex = 0xFFF7F2D4,
        bgHex = 0xFF070A06,
        dimHex = 0xFF9FB88A,
        accentHex = 0xFFFFD600,
        padPaletteHex = listOf(
            0xFFE53935,
            0xFFFFD600,
            0xFF00C853
        ),
        panelHex = 0xFF111810,
        panelHighHex = 0xFF1D281A,
        panelLowHex = 0xFF060905,
        headerHex = 0xFF162014,
        controlHex = 0xFF22301E,
        controlHoverHex = 0xFF2F4229,
        controlPressHex = 0xFF0E140C,
        borderHex = 0xFF42593B,
        accentHoverHex = 0xFFFFE554,
        accentDarkHex = 0xFF9E8400,
        signalHex = 0xFF00E676,
        screenHex = 0xFF050A04
    ),
    BLEU_BLANC_ROUGE(
        label = "BLEU BLANC ROUGE",
        fgHex = 0xFFF5F7FF,
        bgHex = 0xFF050814,
        dimHex = 0xFF94A8D1,
        accentHex = 0xFF529BFF,
        padPaletteHex = listOf(
            0xFF4A8CFF,
            0xFFF5F7FF,
            0xFFFF384C
        ),
        panelHex = 0xFF0E1529,
        panelHighHex = 0xFF1A2542,
        panelLowHex = 0xFF040710,
        headerHex = 0xFF131D36,
        controlHex = 0xFF1F2D4F,
        controlHoverHex = 0xFF2B3E6B,
        controlPressHex = 0xFF0B1121,
        borderHex = 0xFF3E5485,
        accentHoverHex = 0xFF7CB4FF,
        accentDarkHex = 0xFF245EB0,
        signalHex = 0xFF59D2FF,
        screenHex = 0xFF040917
    );

    companion object {
        const val CURRENT_DESKTOP_THEME_REVISION = 1
    }
}

data class PadUndoKey(val tab: Int, val collectorBankIndex: Int, val padIndex: Int)

enum class ScreenOrientationMode(val label: String) {
    AUTO("AUTO ROTATE"),
    PORTRAIT("PORTRAIT"),
    LANDSCAPE("LANDSCAPE")
}

data class PadSlotUi(
    override val index: Int,
    override val kitPad: KitPad,
    override val isLocked: Boolean = false,
    val collectorRecovery: String? = null,
    val collectorMemoryDeferred: Boolean = false
): com.dedanche.sp404companion.core.storage.PadSlotData

data class CollectorDropTarget(
    val bankIndex: Int,
    val slotIndex: Int,
    val filledInBank: Int,
    val bankCount: Int
)

fun emptyCollectorBank(): List<PadSlotUi> =
    (0 until 16).map { idx -> PadSlotUi(idx, KitPad(padIndex = idx, name = "---", pcm = ShortArray(0)), isLocked = false) }

fun PadSlotUi.isEmptyCollectorSlot(): Boolean = kitPad.pcm.isEmpty()

fun PadSlotUi.isFreeCollectorSlot(): Boolean = isEmptyCollectorSlot() && collectorRecovery == null

enum class MixtapeTemplate(val label: String, val defaultBpm: Int) {
    TRAP_DRILL("TRAP / DRILL (VA+808+FM)", 140),
    BOOMBAP_LOFI("BOOM BAP / LO-FI (VA+808+HYB)", 92),
    AFRO_AMAPIANO("AFRO / AMAPIANO (AFR+808+HYB+LAT)", 114),
    CLUB_RAVE("CLUB / RAVE (VA+FM+ADD)", 128),
    DUB_SOUNDSYSTEM("DUB SOUND SYSTEM (VA+808+LAT)", 136),
    CINEMA_WORLD("WORLD / CINEMA (ASI+PRC+LAT+AFR)", 118)
}

enum class MutateIntensity(val label: String, val passes: Int) {
    SUBTLE("SUBTLE", 1),
    MEDIUM("MUSICAL", 2),
    WILD("WILD", 3);

    fun next(): MutateIntensity = entries[(ordinal + 1) % entries.size]
}

data class GeneratorUiState(
    val activeTab: Int = 0, // 0=VA, 1=808, 2=FM, 3=HYB, 4=CHP, 5=ADD, 7=LAT, 12=PRC, 17=AFR, 18=ASI, 19=OPT, 20=PADS
    // Tab 0: Virtual Analog Drum Synth State
    val selectedDrumGenre: KitFlavor = KitFlavor.TR808_TRAP_DRILL,
    val resolvedDrumGenre: KitFlavor = KitFlavor.TR808_TRAP_DRILL,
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
    val selectedHybridGenre: HybridDrumGenre = HybridDrumGenre.BOOM_BAP_NY,
    val resolvedHybridGenre: HybridDrumGenre = HybridDrumGenre.BOOM_BAP_NY,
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
    // Tab 5: Spectral Additive Engine State
    val selectedAdditiveGenre: AdditiveDrumGenre = AdditiveDrumGenre.CRYSTAL_GLASS,
    val resolvedAdditiveGenre: AdditiveDrumGenre = AdditiveDrumGenre.CRYSTAL_GLASS,
    val additiveSeedHex: String = "0A04",
    val additivePads: List<PadSlotUi> = emptyList(),
    val canPrevAdditiveKit: Boolean = false,
    val canNextAdditiveKit: Boolean = false,
    // Tab 7: Afro-Latin & Hand-Percussion Specialist Engine State
    val selectedPercGenre: HandPercGenre = HandPercGenre.SALSA_CUBANA,
    val resolvedPercGenre: HandPercGenre = HandPercGenre.SALSA_CUBANA,
    val percSeedHex: String = "0B3C",
    val percPads: List<PadSlotUi> = emptyList(),
    val canPrevPercKit: Boolean = false,
    val canNextPercKit: Boolean = false,
    val bassDrumSeedHex: String = "B402",
    val snareDrumSeedHex: String = "5A12",
    val cowbellAgogoSeedHex: String = "C8A0",
    val hiHatSeedHex: String = "A817",
    val handclapSeedHex: String = "C1A9",
    val selectedSkankGenre: ReggaeSkankGenre = ReggaeSkankGenre.GUITAR,
    val selectedSfxGenre: SfxGenre = SfxGenre.ANY,
    val selectedArcadeGenre: ArcadeGenre = ArcadeGenre.ANY,
    val selectedGlitchGenre: GlitchGenre = GlitchGenre.ANY,
    val resolvedSkankGenre: ReggaeSkankGenre = ReggaeSkankGenre.GUITAR,
    val resolvedSfxGenre: SfxGenre = SfxGenre.LASER,
    val resolvedArcadeGenre: ArcadeGenre = ArcadeGenre.ACTION,
    val resolvedGlitchGenre: GlitchGenre = GlitchGenre.MODEM,
    val skankSeedHex: String = "5CA4",
    val sfxSeedHex: String = "5F70",
    val arcadeSeedHex: String = "A8C2",
    val glitchSeedHex: String = "D47A",
    val bassDrumPads: List<PadSlotUi> = emptyList(),
    val snareDrumPads: List<PadSlotUi> = emptyList(),
    val cowbellAgogoPads: List<PadSlotUi> = emptyList(),
    val hiHatPads: List<PadSlotUi> = emptyList(),
    val handclapPads: List<PadSlotUi> = emptyList(),
    val skankPads: List<PadSlotUi> = emptyList(),
    val sfxPads: List<PadSlotUi> = emptyList(),
    val arcadePads: List<PadSlotUi> = emptyList(),
    val glitchPads: List<PadSlotUi> = emptyList(),
    val canPrevBassDrumKit: Boolean = false,
    val canPrevSnareDrumKit: Boolean = false,
    val canPrevCowbellAgogoKit: Boolean = false,
    val canPrevHiHatKit: Boolean = false,
    val canPrevHandclapKit: Boolean = false,
    val canPrevSkankKit: Boolean = false,
    val canPrevSfxKit: Boolean = false,
    val canPrevArcadeKit: Boolean = false,
    val canPrevGlitchKit: Boolean = false,
    val canNextBassDrumKit: Boolean = false,
    val canNextSnareDrumKit: Boolean = false,
    val canNextCowbellAgogoKit: Boolean = false,
    val canNextHiHatKit: Boolean = false,
    val canNextHandclapKit: Boolean = false,
    val canNextSkankKit: Boolean = false,
    val canNextSfxKit: Boolean = false,
    val canNextArcadeKit: Boolean = false,
    val canNextGlitchKit: Boolean = false,
    // Tab 12: 2D Bessel Membrane & Taiko/Frame-Drum Engine State
    val selectedMembraneGenre: MembraneDrumGenre = MembraneDrumGenre.TAIKO_CINEMA,
    val resolvedMembraneGenre: MembraneDrumGenre = MembraneDrumGenre.TAIKO_CINEMA,
    val membraneSeedHex: String = "0D12",
    val membranePads: List<PadSlotUi> = emptyList(),
    val canPrevMembraneKit: Boolean = false,
    val canNextMembraneKit: Boolean = false,
    // Tab 17: African Percussion & Poly-Rhythmic Ensemble State
    val selectedAfricanPercGenre: AfricanPercGenre = AfricanPercGenre.WEST_AFRICAN_MANDE,
    val resolvedAfricanPercGenre: AfricanPercGenre = AfricanPercGenre.WEST_AFRICAN_MANDE,
    val africanPercSeedHex: String = "0A17",
    val africanPercPads: List<PadSlotUi> = emptyList(),
    val canPrevAfricanPercKit: Boolean = false,
    val canNextAfricanPercKit: Boolean = false,
    // Tab 18: Asian Percussion, Gamelan & Taiko Ensemble State
    val selectedAsianPercGenre: AsianPercGenre = AsianPercGenre.TAIKO_MATSURI,
    val resolvedAsianPercGenre: AsianPercGenre = AsianPercGenre.TAIKO_MATSURI,
    val asianPercSeedHex: String = "0A18",
    val asianPercPads: List<PadSlotUi> = emptyList(),
    val canPrevAsianPercKit: Boolean = false,
    val canNextAsianPercKit: Boolean = false,
    // Tab 28: Physical-Modeling Mallet Synth (Marimba, Xylophone, Balafon)
    val selectedMalletGenre: MalletGenre = MalletGenre.CONCERT_MARIMBA,
    val resolvedMalletGenre: MalletGenre = MalletGenre.CONCERT_MARIMBA,
    val malletSeedHex: String = "0B47",
    val malletPads: List<PadSlotUi> = emptyList(),
    val canPrevMalletKit: Boolean = false,
    val canNextMalletKit: Boolean = false,
    // Tab 31: [OLD] VintageDrumEngine (Oberheim DMX 1981, LinnDrum LM-2 1982, Kawai R-100 1986 + Modern)
    val selectedVintageDrumGenre: VintageDrumGenre = VintageDrumGenre.DMX_SYNTH,
    val resolvedVintageDrumGenre: VintageDrumGenre = VintageDrumGenre.DMX_SYNTH,
    val vintageDrumSeedHex: String = "1981",
    val vintageDrumPads: List<PadSlotUi> = emptyList(),
    val canPrevVintageDrumKit: Boolean = false,
    val canNextVintageDrumKit: Boolean = false,
    val kitBpmOverride: Int? = null,
    val selectedPadIndex: Int = 0,
    // Shared Runtime & Options
    val selectedScale: MusicalScale = MusicalScale.NATURAL_MINOR,
    val rootNote: Int = 36, // C2 (36..47)
    val kitTuning: Map<Int, KitTuning> = emptyMap(),
    val activePadIndices: Set<Int> = emptySet(),
    val usbConnected: Boolean = false,
    val powerDrainWarning: Boolean = false,
    val isExporting: Boolean = false,
    val statusMessage: String = "READY",
    val exportTarget: UsbExportTarget = UsbExportTarget.DIRECT_BANK,
    val exportTargetProfile: ExportTargetProfile = ExportTargetProfile.SP404MK2,
    val exportSamplerFormats: Set<MultiSamplerFormat> = MultiSamplerFormat.ALL,
    val exportChainSampleRate: Int = SampleChainBuilder.OCTATRACK_SAMPLE_RATE,
    val exportChainIncludeWavs: Boolean = false,
    val exportUsb404Banks: Boolean = true,
    val exportWavFormats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
    val exportAsZip: Boolean = true,
    val exportStereo: Boolean = true,
    val busFxMode: BusFxRoutingMode = BusFxRoutingMode.ALL_BUS1,
    val midiLiveTarget: UsbMidiLiveTarget = UsbMidiLiveTarget.OFF,
    val tailLimitMode: TailLimitMode = TailLimitMode.FULL,
    val dynamicsMode: KitDynamicsMode = KitDynamicsMode.HARD_127,
    val masterColorMode: MasterColorMode = MasterColorMode.CLEAN,
    val orientationMode: ScreenOrientationMode = ScreenOrientationMode.AUTO,
    val targetProject: Int = 1, // 1..16
    val keepLocksOnGenreChange: Boolean = true,
    val autoRollOnGenreChange: Boolean = true,
    val asciiTheme: AsciiTheme = AsciiTheme.PRISM,
    val hapticsEnabled: Boolean = true,
    val previewAudioRouting: PreviewAudioRouting = PreviewAudioRouting.PHONE_LOCAL,
    val liveMacroFilter: LiveMacroFilterPreset = LiveMacroFilterPreset.OFF,
    // Custom User Kit Vault & Share Code State
    val savedKits: List<SavedUserKit> = emptyList(),
    val vaultSearchQuery: String = "",
    val vaultFavoritesOnly: Boolean = false,
    // Hardware SP-404MKII Companion Live MIDI & Inspector State
    val hardwareBus1FxOn: Boolean = true,
    val hardwareBus2FxOn: Boolean = true,
    val hardwareBankVolume: Int = 100,
    val usbJournal: List<String> = emptyList(),
    val hardwareInspectBank: Char = 'A',
    val hardwareInspectResults: List<Sp404UsbProtocol.ParsedPadBlockMetadata> = emptyList(),
    // Sample Import & Auto-Chop State
    val showSampleChopModal: Boolean = false,
    val importedSampleName: String = "",
    val importedSampleAudio: DecodedAudio? = null,
    val importedEstimatedBpm: Float? = null,
    // Multi-Bank Batch Queue State (Bank 'A'..'J' -> BatchBankEntry)
    val batchQueue: Map<Char, BatchBankEntry> = emptyMap(),
    val batchExportId: String? = null,
    // Tab 20: Custom [PADS] Collector Banks (multi-bank 16 empty pads)
    val verifiedSdFolders: Map<Char, String> = emptyMap(),
    val collectorBanks: List<List<PadSlotUi>> = listOf(emptyCollectorBank()),
    val activeCollectorBankIndex: Int = 0,
    // In-memory per-pad [A/B] & [UND] state (not persisted)
    val padUndoKeys: Set<PadUndoKey> = emptySet(),
    val padRedoKeys: Set<PadUndoKey> = emptySet(),
    val padAbOriginalKeys: Set<PadUndoKey> = emptySet(),
    val bankSnapshotTabsA: Set<Int> = emptySet(),
    val bankSnapshotTabsB: Set<Int> = emptySet(),
    val bankSnapshotActiveB: Set<Int> = emptySet(),
    val mutateIntensity: MutateIntensity = MutateIntensity.SUBTLE,
    val mutationPercent: Int? = null,
    val mutationMode: MutationTarget = MutationTarget.ALL,
    val mutationHistoryKey: PadUndoKey? = null,
    val mutationLocks: Map<PadUndoKey, Set<String>> = emptyMap(),
    val lastMidiCcReadout: String? = null,
    // In-memory last dropped slot index per collector bank
    val lastDroppedCollectorSlots: Map<Int, Int> = emptyMap(),
    // Persisted last SP-404 bank chosen in Export modal
    val lastExportBank: Char? = null,
    // Tab 30: [TR-Xs] Roland TR-6S (.t6k) & TR-8S (.t8k) Sample Kit Manager
    val trXsActiveMachine: MachineType = MachineType.TR_8S,
    val tr6sKit: KitData = KitData(machine = MachineType.TR_6S, name = "TR6S KIT"),
    val tr8sKit: KitData = KitData(machine = MachineType.TR_8S, name = "TR8S KIT"),
    val trXsSelectedPadIndex: Int = 0,
    val trDropLinkBoth: Boolean = false,
    val tr6sRevision: Long = 0L,
    val tr8sRevision: Long = 0L,
    // Independent of undo history so consecutive drops can accumulate on the same kit.
    val tr6sGeneration: Long = 0L,
    val tr8sGeneration: Long = 0L,
    val isChoppingSample: Boolean = false,
    val sampleChopError: String? = null,
    val unlockDeferredBankKeys: Set<String> = emptySet()
) {
    val mutationTarget: MutationTarget
        get() = when (mutationMode) {
            MutationTarget.RESTORE, MutationTarget.MORPH ->
                if (mutationHistoryKey == activeUndoKey && canUndoSelectedPad) mutationMode else MutationTarget.ALL
            else -> mutationMode
        }

    internal val activeUndoKey: PadUndoKey
        get() = PadUndoKey(
            tab = activeTab,
            collectorBankIndex = if (activeTab == 20) activeCollectorBankIndex else -1,
            padIndex = selectedPadIndex.coerceIn(0, 15)
        )

    val canUndoSelectedPad: Boolean
        get() = activeUndoKey in padUndoKeys

    val canRedoSelectedPad: Boolean
        get() = activeUndoKey in padRedoKeys

    val isAbComparingOriginal: Boolean
        get() = activeUndoKey in padAbOriginalKeys

    val activeBankSnapshotKey: Int
        get() = if (activeTab == EngineTab.COLLECTOR_TAB_ID) {
            CollectorBankStore.snapshotKeyForBank(activeCollectorBankIndex)
        } else activeTab

    val hasBankSnapshotA: Boolean
        get() = activeBankSnapshotKey in bankSnapshotTabsA

    val hasBankSnapshotB: Boolean
        get() = activeBankSnapshotKey in bankSnapshotTabsB

    val isBankSnapshotShowingB: Boolean
        get() = activeBankSnapshotKey in bankSnapshotActiveB

    /** Estimates total uncompressed WAV payload bytes for the active kit & selected formats. */
    fun estimatedExportBytes(): Long {
        if (exportWavFormats.isEmpty()) return 0L
        val pads = activePads.filter { !it.isEmptyCollectorSlot() && it.kitPad.pcm.isNotEmpty() }
        if (pads.isEmpty()) return 0L
        val totalFrames = pads.sumOf { it.kitPad.pcm.size.toLong() }
        val channels = if (exportStereo) 2L else 1L
        val formats = WavBitFormat.normalizeExports(exportWavFormats)
        var bytes = 0L
        for (fmt in formats) {
            val rateMult = if (fmt == WavBitFormat.PCM_16BIT) 1L else 2L
            val bytesPerSample = when (fmt) {
                WavBitFormat.PCM_16BIT -> 2L
                WavBitFormat.PCM_24BIT -> 3L
                else -> 4L
            }
            val headerBytes = if (fmt == WavBitFormat.FLOAT_32BIT) 58L else 44L
            bytes += totalFrames * rateMult * channels * bytesPerSample + pads.size * headerBytes
        }
        return bytes
    }

    val isPadsTab: Boolean get() = activeTab == 20
    val isTrXsTab: Boolean get() = activeTab == EngineTab.TR_XS_TAB_ID
    val isPadsSection: Boolean get() = isPadsTab || isTrXsTab
    val activeTrXsKit: KitData
        get() = if (trXsActiveMachine == MachineType.TR_6S) tr6sKit else tr8sKit
    val tr6sFilledCount: Int get() = tr6sKit.userSampleCount
    val tr8sFilledCount: Int get() = tr8sKit.userSampleCount
    val currentCollectorBank: List<PadSlotUi>
        get() = collectorBanks.getOrElse(activeCollectorBankIndex) { collectorBanks.firstOrNull() ?: emptyCollectorBank() }

    /**
     * Resolves the exact [bankIndex], [slotIndex], filled count, and total bank count matching
     * [RandomPadGeneratorViewModel.dropPadToCollector]'s placement strategy.
     */
    fun nextCollectorTarget(): CollectorDropTarget {
        val banks = collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }
        val curBankIdx = activeCollectorBankIndex.coerceIn(0, banks.lastIndex)
        val preferredIdx = if (banks[curBankIdx].any { it.isFreeCollectorSlot() }) {
            curBankIdx
        } else {
            banks.indexOfFirst { bank -> bank.any { it.isFreeCollectorSlot() } }
        }
        return if (preferredIdx >= 0) {
            val bank = banks[preferredIdx]
            val slotIdx = bank.indexOfFirst { it.isFreeCollectorSlot() }.coerceAtLeast(0)
            CollectorDropTarget(
                bankIndex = preferredIdx,
                slotIndex = slotIdx,
                filledInBank = bank.count { !it.isEmptyCollectorSlot() },
                bankCount = banks.size
            )
        } else {
            CollectorDropTarget(
                bankIndex = banks.size,
                slotIndex = 0,
                filledInBank = 0,
                bankCount = banks.size
            )
        }
    }
    val is808Tab: Boolean get() = activeTab == 1
    val isFmTab: Boolean get() = activeTab == 2
    val isModalTab: Boolean get() = activeTab == 3
    val isChipTab: Boolean get() = activeTab == 4
    val isAdditiveTab: Boolean get() = activeTab == 5
    val isPercTab: Boolean get() = activeTab == 7
    val isBassDrumTab: Boolean get() = activeTab == DrumHitBank.BASS_DRUM.tab
    val isSnareDrumTab: Boolean get() = activeTab == DrumHitBank.SNARE_DRUM.tab
    val isCowbellAgogoTab: Boolean get() = activeTab == DrumHitBank.COWBELL.tab
    val isHiHatTab: Boolean get() = activeTab == DrumHitBank.HI_HAT.tab
    val isHandclapTab: Boolean get() = activeTab == DrumHitBank.HANDCLAP.tab
    val isSkankTab: Boolean get() = activeTab == ReggaeSkankSynth.TAB
    val isSfxTab: Boolean get() = activeTab == SfxSynth.TAB
    val isArcadeTab: Boolean get() = activeTab == ArcadeSynth.TAB
    val isGlitchTab: Boolean get() = activeTab == GlitchSynth.TAB
    val isMembraneTab: Boolean get() = activeTab == 12
    val isAfricanPercTab: Boolean get() = activeTab == 17
    val isAsianPercTab: Boolean get() = activeTab == 18
    val isMalletTab: Boolean get() = activeTab == MalletBarSynth.TAB
    val isVintageDrumTab: Boolean get() = activeTab == VintageDrumSynth.TAB

    val activeBpm: Int
        get() = kitBpmOverride ?: when (activeTab) {
            EngineTab.COLLECTOR_TAB_ID -> 120
            else -> (EngineTab.fromTabId(activeTab) ?: EngineTab.VA).suggestedBpm(this)
        }

    val isEngineTab: Boolean get() = activeTab in RandomPadGeneratorViewModel.VALID_ENGINE_TABS

    fun padsForTab(tab: Int): List<PadSlotUi> = when (tab) {
        EngineTab.COLLECTOR_TAB_ID -> currentCollectorBank
        EngineTab.TR_XS_TAB_ID, EngineTab.SLICER_TAB_ID -> emptyList()
        else -> (EngineTab.fromTabId(tab) ?: EngineTab.VA).padsIn(this)
    }

    val activePads: List<PadSlotUi>
        get() = padsForTab(activeTab)
    val canPrevActive: Boolean
        get() = if (activeTab == EngineTab.COLLECTOR_TAB_ID) false
        else (EngineTab.fromTabId(activeTab) ?: EngineTab.VA).canPrevIn(this)
    val canNextActive: Boolean
        get() = if (activeTab == EngineTab.COLLECTOR_TAB_ID) false
        else (EngineTab.fromTabId(activeTab) ?: EngineTab.VA).canNextIn(this)
}

