package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitTuning

interface PadSlotData {
    val index: Int
    val kitPad: KitPad
    val isLocked: Boolean
}

/**
 * Storage-neutral pad slot shared by persistence, share codecs, and UI state.
 */
data class StoredPadSlot(
    override val index: Int,
    override val kitPad: KitPad,
    override val isLocked: Boolean = false,
    val collectorRecovery: String? = null,
    val collectorMemoryDeferred: Boolean = false
): PadSlotData

data class StoredEngineBank(
    val tabId: Int,
    val storageKey: String,
    val storagePrefix: String,
    val pads: List<StoredPadSlot>
)

data class StoredEngineDescriptor(
    val tabId: Int,
    val tag: String,
    val storageKey: String,
    val storagePrefix: String
)

object StoredEngineDescriptors {
    val all: List<StoredEngineDescriptor> = listOf(
        StoredEngineDescriptor(0, "VA", "drumPads", "drum"),
        StoredEngineDescriptor(1, "808", "sub808Pads", "sub808"),
        StoredEngineDescriptor(2, "FM", "fmPads", "fm"),
        StoredEngineDescriptor(3, "HYB", "modalPads", "modal"),
        StoredEngineDescriptor(4, "CHP", "chipPads", "chip"),
        StoredEngineDescriptor(5, "ADD", "additivePads", "additive"),
        StoredEngineDescriptor(7, "LAT", "percPads", "perc"),
        StoredEngineDescriptor(12, "PRC", "membranePads", "membrane"),
        StoredEngineDescriptor(17, "AFR", "africanPercPads", "africanPerc"),
        StoredEngineDescriptor(18, "ASI", "asianPercPads", "asianPerc"),
        StoredEngineDescriptor(24, "BD", "bassDrumPads", "bassDrum"),
        StoredEngineDescriptor(25, "SN", "snareDrumPads", "snareDrum"),
        StoredEngineDescriptor(26, "CB", "cowbellAgogoPads", "cowbellAgogo"),
        StoredEngineDescriptor(27, "HH", "hiHatPads", "hiHat"),
        StoredEngineDescriptor(32, "HC", "handclapPads", "handclap"),
        StoredEngineDescriptor(34, "SK", "skankPads", "skank"),
        StoredEngineDescriptor(35, "SFX", "sfxPads", "sfx"),
        StoredEngineDescriptor(36, "ARC", "arcadePads", "arcade"),
        StoredEngineDescriptor(37, "GLT", "glitchPads", "glitch"),
        StoredEngineDescriptor(28, "MLT", "malletPads", "mallet"),
        StoredEngineDescriptor(31, "OLD", "vintageDrumPads", "vintageDrum")
    )
}

data class KitSaveRequest(
    val selectedGenreNames: Map<String, String>,
    val resolvedGenreNames: Map<String, String>,
    val selectedScaleName: String,
    val rootNote: Int,
    val kitTuning: Map<Int, KitTuning>,
    val seedHexByKey: Map<String, String>,
    val exportTargetName: String,
    val exportAsZip: Boolean,
    val exportStereo: Boolean,
    val exportUsb404Banks: Boolean,
    val lastExportBank: Char?,
    val exportWavFormatNames: Set<String>,
    val busFxModeName: String,
    val midiLiveTargetName: String,
    val tailLimitModeName: String,
    val dynamicsModeName: String,
    val masterColorModeName: String,
    val orientationModeName: String,
    val targetProject: Int,
    val keepLocksOnGenreChange: Boolean,
    val autoRollOnGenreChange: Boolean,
    val asciiThemeName: String,
    val hapticsEnabled: Boolean,
    val kitBpmOverride: Int?,
    val engineBanks: List<StoredEngineBank>,
    val activeCollectorBankIndex: Int,
    val collectorBanks: List<List<StoredPadSlot>>,
    val batchQueue: Map<Char, BatchBankEntry>,
    val batchExportId: String?,
    val unlockDeferredBankKeys: Set<String> = emptySet(),
    val desktopThemeRevision: Int = 0
)
