package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.AdditiveDrumGenre
import com.dedanche.sp404companion.core.audio.AfricanPercGenre
import com.dedanche.sp404companion.core.audio.AsianPercGenre
import com.dedanche.sp404companion.core.audio.ChipDrumGenre
import com.dedanche.sp404companion.core.audio.FmDrumGenre
import com.dedanche.sp404companion.core.audio.HandPercGenre
import com.dedanche.sp404companion.core.audio.HybridDrumGenre
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitFlavor
import com.dedanche.sp404companion.core.audio.KitTuning
import com.dedanche.sp404companion.core.audio.MalletGenre
import com.dedanche.sp404companion.core.audio.ArcadeGenre
import com.dedanche.sp404companion.core.audio.GlitchGenre
import com.dedanche.sp404companion.core.audio.ReggaeSkankGenre
import com.dedanche.sp404companion.core.audio.SfxGenre
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MembraneDrumGenre
import com.dedanche.sp404companion.core.audio.ModalDrumGenre
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.Sub808Genre
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import com.dedanche.sp404companion.core.usb.WavBitFormat

data class RestoredAppSnapshot(
    val selectedDrumGenre: KitFlavor,
    val selected808Genre: Sub808Genre,
    val selectedFmGenre: FmDrumGenre,
    val selectedModalGenre: ModalDrumGenre,
    val selectedHybridGenre: HybridDrumGenre = HybridDrumGenre.BOOM_BAP_NY,
    val selectedChipGenre: ChipDrumGenre,
    val selectedAdditiveGenre: AdditiveDrumGenre,
    val selectedPercGenre: HandPercGenre,
    val selectedMembraneGenre: MembraneDrumGenre,
    val selectedAfricanPercGenre: AfricanPercGenre,
    val selectedAsianPercGenre: AsianPercGenre,
    val selectedMalletGenre: MalletGenre = MalletGenre.CONCERT_MARIMBA,
    val selectedSkankGenre: ReggaeSkankGenre = ReggaeSkankGenre.GUITAR,
    val selectedSfxGenre: SfxGenre = SfxGenre.ANY,
    val selectedArcadeGenre: ArcadeGenre = ArcadeGenre.ANY,
    val selectedGlitchGenre: GlitchGenre = GlitchGenre.ANY,
    val selectedVintageDrumGenre: VintageDrumGenre = VintageDrumGenre.DMX_SYNTH,
    val selectedScale: MusicalScale,
    val rootNote: Int,
    val kitTuning: Map<Int, KitTuning> = emptyMap(),
    val drumSeedHex: String,
    val sub808SeedHex: String,
    val fmSeedHex: String,
    val modalSeedHex: String,
    val chipSeedHex: String,
    val additiveSeedHex: String,
    val percSeedHex: String,
    val bassDrumSeedHex: String = "B402",
    val snareDrumSeedHex: String = "5A12",
    val cowbellAgogoSeedHex: String = "C8A0",
    val hiHatSeedHex: String = "A817",
    val handclapSeedHex: String = "C1A9",
    val skankSeedHex: String = "5CA4",
    val sfxSeedHex: String = "5F70",
    val arcadeSeedHex: String = "A8C2",
    val glitchSeedHex: String = "D47A",
    val membraneSeedHex: String,
    val africanPercSeedHex: String,
    val asianPercSeedHex: String,
    val malletSeedHex: String = "0B47",
    val vintageDrumSeedHex: String = "1981",
    val exportTarget: UsbExportTarget,
    val busFxMode: BusFxRoutingMode,
    val midiLiveTarget: UsbMidiLiveTarget,
    val tailLimitMode: TailLimitMode,
    val dynamicsMode: KitDynamicsMode,
    val masterColorMode: MasterColorMode,
    val orientationModeName: String,
    val targetProject: Int,
    val keepLocksOnGenreChange: Boolean,
    val autoRollOnGenreChange: Boolean,
    val asciiThemeName: String,
    val hapticsEnabled: Boolean,
    val drumPads: List<StoredPadSlot>,
    val sub808Pads: List<StoredPadSlot>,
    val fmPads: List<StoredPadSlot>,
    val modalPads: List<StoredPadSlot>,
    val chipPads: List<StoredPadSlot>,
    val additivePads: List<StoredPadSlot>,
    val percPads: List<StoredPadSlot>,
    val bassDrumPads: List<StoredPadSlot> = emptyList(),
    val snareDrumPads: List<StoredPadSlot> = emptyList(),
    val cowbellAgogoPads: List<StoredPadSlot> = emptyList(),
    val hiHatPads: List<StoredPadSlot> = emptyList(),
    val handclapPads: List<StoredPadSlot> = emptyList(),
    val skankPads: List<StoredPadSlot> = emptyList(),
    val sfxPads: List<StoredPadSlot> = emptyList(),
    val arcadePads: List<StoredPadSlot> = emptyList(),
    val glitchPads: List<StoredPadSlot> = emptyList(),
    val membranePads: List<StoredPadSlot>,
    val africanPercPads: List<StoredPadSlot>,
    val asianPercPads: List<StoredPadSlot>,
    val malletPads: List<StoredPadSlot> = emptyList(),
    val vintageDrumPads: List<StoredPadSlot> = emptyList(),
    val collectorBanks: List<List<StoredPadSlot>> = emptyList(),
    val activeCollectorBankIndex: Int = 0,
    val batchQueue: Map<Char, BatchBankEntry> = emptyMap(),
    val batchExportId: String? = null,
    val exportAsZip: Boolean = true,
    val exportStereo: Boolean = false,
    val exportUsb404Banks: Boolean = true,
    val lastExportBank: Char? = null,
    val exportWavFormats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
    val resolvedDrumGenre: KitFlavor? = null,
    val resolved808Genre: Sub808Genre? = null,
    val resolvedFmGenre: FmDrumGenre? = null,
    val resolvedModalGenre: ModalDrumGenre? = null,
    val resolvedHybridGenre: HybridDrumGenre? = null,
    val resolvedChipGenre: ChipDrumGenre? = null,
    val resolvedAdditiveGenre: AdditiveDrumGenre? = null,
    val resolvedPercGenre: HandPercGenre? = null,
    val resolvedMembraneGenre: MembraneDrumGenre? = null,
    val resolvedAfricanPercGenre: AfricanPercGenre? = null,
    val resolvedAsianPercGenre: AsianPercGenre? = null,
    val resolvedMalletGenre: MalletGenre? = null,
    val resolvedSkankGenre: ReggaeSkankGenre? = null,
    val resolvedSfxGenre: SfxGenre? = null,
    val resolvedArcadeGenre: ArcadeGenre? = null,
    val resolvedGlitchGenre: GlitchGenre? = null,
    val resolvedVintageDrumGenre: VintageDrumGenre? = null,
    val kitBpmOverride: Int? = null,
    val desktopThemeRevision: Int = 0
)
