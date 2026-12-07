package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.AdditiveDrumGenre
import com.dedanche.sp404companion.core.audio.AfricanPercGenre
import com.dedanche.sp404companion.core.audio.AsianPercGenre
import com.dedanche.sp404companion.core.audio.ChipDrumGenre
import com.dedanche.sp404companion.core.audio.FmDrumGenre
import com.dedanche.sp404companion.core.audio.GroovePreset
import com.dedanche.sp404companion.core.audio.HandPercGenre
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitFlavor
import com.dedanche.sp404companion.core.audio.KitTuning
import com.dedanche.sp404companion.core.audio.MalletGenre
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MembraneDrumGenre
import com.dedanche.sp404companion.core.audio.ModalDrumGenre
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.Sfx2Genre
import com.dedanche.sp404companion.core.audio.Sub808Genre
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
import com.dedanche.sp404companion.ui.viewmodel.ScreenOrientationMode

data class RestoredAppSnapshot(
    val selectedDrumGenre: KitFlavor,
    val selected808Genre: Sub808Genre,
    val selectedFmGenre: FmDrumGenre,
    val selectedModalGenre: ModalDrumGenre,
    val selectedChipGenre: ChipDrumGenre,
    val selectedAdditiveGenre: AdditiveDrumGenre,
    val selectedPercGenre: HandPercGenre,
    val selectedSfx2Genre: Sfx2Genre = Sfx2Genre.CLASSIC_FX,
    val selectedMembraneGenre: MembraneDrumGenre,
    val selectedAfricanPercGenre: AfricanPercGenre,
    val selectedAsianPercGenre: AsianPercGenre,
    val selectedMalletGenre: MalletGenre = MalletGenre.CONCERT_MARIMBA,
    val selectedVintageDrumGenre: VintageDrumGenre = VintageDrumGenre.DMX_SAMPLES,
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
    val sfx2SeedHex: String = "0524",
    val cuicaSeedHex: String = "C01C",
    val clavesGuiroSeedHex: String = "C10C",
    val bassDrumSeedHex: String = "B402",
    val snareDrumSeedHex: String = "5A12",
    val cowbellAgogoSeedHex: String = "C8A0",
    val hiHatSeedHex: String = "A817",
    val handclapSeedHex: String = "C1A9",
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
    val orientationMode: ScreenOrientationMode,
    val targetProject: Int,
    val keepLocksOnGenreChange: Boolean,
    val autoRollOnGenreChange: Boolean,
    val asciiTheme: AsciiTheme,
    val hapticsEnabled: Boolean,
    val drumPads: List<StoredPadSlot>,
    val sub808Pads: List<StoredPadSlot>,
    val fmPads: List<StoredPadSlot>,
    val modalPads: List<StoredPadSlot>,
    val chipPads: List<StoredPadSlot>,
    val additivePads: List<StoredPadSlot>,
    val percPads: List<StoredPadSlot>,
    val sfx2Pads: List<StoredPadSlot> = emptyList(),
    val cuicaPads: List<StoredPadSlot> = emptyList(),
    val clavesGuiroPads: List<StoredPadSlot> = emptyList(),
    val bassDrumPads: List<StoredPadSlot> = emptyList(),
    val snareDrumPads: List<StoredPadSlot> = emptyList(),
    val cowbellAgogoPads: List<StoredPadSlot> = emptyList(),
    val hiHatPads: List<StoredPadSlot> = emptyList(),
    val handclapPads: List<StoredPadSlot> = emptyList(),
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
    val resolvedChipGenre: ChipDrumGenre? = null,
    val resolvedAdditiveGenre: AdditiveDrumGenre? = null,
    val resolvedPercGenre: HandPercGenre? = null,
    val resolvedSfx2Genre: Sfx2Genre? = null,
    val resolvedMembraneGenre: MembraneDrumGenre? = null,
    val resolvedAfricanPercGenre: AfricanPercGenre? = null,
    val resolvedAsianPercGenre: AsianPercGenre? = null,
    val resolvedMalletGenre: MalletGenre? = null,
    val resolvedVintageDrumGenre: VintageDrumGenre? = null,
    val groovePreset: GroovePreset = GroovePreset.AUTO,
    val grooveBpmOverride: Int? = null,
    val grooveSwingOverride: Int? = null,
    val customGrooveSteps: List<List<Int>>? = null
)
