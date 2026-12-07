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
    val groovePresetName: String,
    val grooveBpmOverride: Int?,
    val grooveSwingOverride: Int?,
    val customGrooveSteps: List<List<Int>>?,
    val engineBanks: List<StoredEngineBank>,
    val activeCollectorBankIndex: Int,
    val collectorBanks: List<List<StoredPadSlot>>,
    val batchQueue: Map<Char, BatchBankEntry>,
    val batchExportId: String?
)
