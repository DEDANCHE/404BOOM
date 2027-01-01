package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.DrumHitBank
import com.dedanche.sp404companion.core.audio.MalletBarSynth
import com.dedanche.sp404companion.core.audio.ReggaeSkankSynth
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.suggestedBpm

/**
 * Canonical registry of procedural synthesis engine tabs, preserving legacy sparse numeric
 * tab IDs for backwards-compatible JSON persistence while eliminating scattered magic tab bounds.
 */
enum class EngineTab(val tabId: Int, val tag: String, internal val storagePrefix: String) {
    VA(0, "VA", "drum"),
    SUB808(1, "808", "sub808"),
    FM(2, "FM", "fm"),
    HYB(3, "HYB", "modal"),
    CHP(4, "CHP", "chip"),
    ADD(5, "ADD", "additive"),
    LAT(7, "LAT", "perc"),
    PRC(12, "PRC", "membrane"),
    AFR(17, "AFR", "africanPerc"),
    ASI(18, "ASI", "asianPerc"),
    BD(DrumHitBank.BASS_DRUM.tab, "BD", "bassDrum"),
    SN(DrumHitBank.SNARE_DRUM.tab, "SN", "snareDrum"),
    CB(DrumHitBank.COWBELL.tab, "CB", "cowbellAgogo"),
    HH(DrumHitBank.HI_HAT.tab, "HH", "hiHat"),
    HC(DrumHitBank.HANDCLAP.tab, "HC", "handclap"),
    SK(ReggaeSkankSynth.TAB, "SK", "skank"),
    MLT(MalletBarSynth.TAB, "MLT", "mallet"),
    OLD(VintageDrumSynth.TAB, "OLD", "vintageDrum");

    val storageKey: String = "${storagePrefix}Pads"

    val supportsTuningReroll: Boolean get() = this != OLD

    fun padsIn(state: GeneratorUiState): List<PadSlotUi> = when (this) {
        VA -> state.drumPads
        SUB808 -> state.sub808Pads
        FM -> state.fmPads
        HYB -> state.modalPads
        CHP -> state.chipPads
        ADD -> state.additivePads
        LAT -> state.percPads
        PRC -> state.membranePads
        AFR -> state.africanPercPads
        ASI -> state.asianPercPads
        BD -> state.bassDrumPads
        SN -> state.snareDrumPads
        CB -> state.cowbellAgogoPads
        HH -> state.hiHatPads
        HC -> state.handclapPads
        SK -> state.skankPads
        MLT -> state.malletPads
        OLD -> state.vintageDrumPads
    }

    fun withPads(state: GeneratorUiState, pads: List<PadSlotUi>, statusMessage: String? = null): GeneratorUiState {
        val msg = statusMessage ?: state.statusMessage
        return when (this) {
            VA -> state.copy(drumPads = pads, statusMessage = msg)
            SUB808 -> state.copy(sub808Pads = pads, statusMessage = msg)
            FM -> state.copy(fmPads = pads, statusMessage = msg)
            HYB -> state.copy(modalPads = pads, statusMessage = msg)
            CHP -> state.copy(chipPads = pads, statusMessage = msg)
            ADD -> state.copy(additivePads = pads, statusMessage = msg)
            LAT -> state.copy(percPads = pads, statusMessage = msg)
            PRC -> state.copy(membranePads = pads, statusMessage = msg)
            AFR -> state.copy(africanPercPads = pads, statusMessage = msg)
            ASI -> state.copy(asianPercPads = pads, statusMessage = msg)
            BD -> state.copy(bassDrumPads = pads, statusMessage = msg)
            SN -> state.copy(snareDrumPads = pads, statusMessage = msg)
            CB -> state.copy(cowbellAgogoPads = pads, statusMessage = msg)
            HH -> state.copy(hiHatPads = pads, statusMessage = msg)
            HC -> state.copy(handclapPads = pads, statusMessage = msg)
            SK -> state.copy(skankPads = pads, statusMessage = msg)
            MLT -> state.copy(malletPads = pads, statusMessage = msg)
            OLD -> state.copy(vintageDrumPads = pads, statusMessage = msg)
        }
    }

    fun canPrevIn(state: GeneratorUiState): Boolean = when (this) {
        VA -> state.canPrevDrumKit
        SUB808 -> state.canPrev808Kit
        FM -> state.canPrevFmKit
        HYB -> state.canPrevModalKit
        CHP -> state.canPrevChipKit
        ADD -> state.canPrevAdditiveKit
        LAT -> state.canPrevPercKit
        PRC -> state.canPrevMembraneKit
        AFR -> state.canPrevAfricanPercKit
        ASI -> state.canPrevAsianPercKit
        BD -> state.canPrevBassDrumKit
        SN -> state.canPrevSnareDrumKit
        CB -> state.canPrevCowbellAgogoKit
        HH -> state.canPrevHiHatKit
        HC -> state.canPrevHandclapKit
        SK -> state.canPrevSkankKit
        MLT -> state.canPrevMalletKit
        OLD -> state.canPrevVintageDrumKit
    }

    fun canNextIn(state: GeneratorUiState): Boolean = when (this) {
        VA -> state.canNextDrumKit
        SUB808 -> state.canNext808Kit
        FM -> state.canNextFmKit
        HYB -> state.canNextModalKit
        CHP -> state.canNextChipKit
        ADD -> state.canNextAdditiveKit
        LAT -> state.canNextPercKit
        PRC -> state.canNextMembraneKit
        AFR -> state.canNextAfricanPercKit
        ASI -> state.canNextAsianPercKit
        BD -> state.canNextBassDrumKit
        SN -> state.canNextSnareDrumKit
        CB -> state.canNextCowbellAgogoKit
        HH -> state.canNextHiHatKit
        HC -> state.canNextHandclapKit
        SK -> state.canNextSkankKit
        MLT -> state.canNextMalletKit
        OLD -> state.canNextVintageDrumKit
    }

    fun suggestedBpm(state: GeneratorUiState): Int = when (this) {
        VA -> state.resolvedDrumGenre.suggestedBpm()
        SUB808 -> state.resolved808Genre.suggestedBpm()
        FM -> state.resolvedFmGenre.suggestedBpm()
        HYB -> state.resolvedHybridGenre.suggestedBpm()
        CHP -> state.resolvedChipGenre.suggestedBpm()
        ADD -> state.resolvedAdditiveGenre.suggestedBpm()
        LAT -> state.resolvedPercGenre.suggestedBpm()
        PRC -> state.resolvedMembraneGenre.suggestedBpm()
        AFR -> state.resolvedAfricanPercGenre.suggestedBpm()
        ASI -> state.resolvedAsianPercGenre.suggestedBpm()
        BD, SN, CB, HH, HC -> DrumHitBank.BPM
        SK -> state.resolvedSkankGenre.suggestedBpm()
        MLT -> state.resolvedMalletGenre.suggestedBpm()
        OLD -> state.resolvedVintageDrumGenre.suggestedBpm()
    }

    companion object {
        const val OPTIONS_TAB_ID = 19
        const val COLLECTOR_TAB_ID = 20
        const val TR_XS_TAB_ID = 30
        const val SLICER_TAB_ID = 33

        val VALID_IDS: Set<Int> = entries.mapTo(linkedSetOf()) { it.tabId }
        val MAX_TAB_ID: Int = maxOf(entries.maxOf { it.tabId }, SLICER_TAB_ID)
        private val byId: Map<Int, EngineTab> = entries.associateBy { it.tabId }

        fun fromTabId(tabId: Int): EngineTab? = byId[tabId]
    }
}

internal fun GeneratorUiState.withEnginePads(
    tab: Int,
    pads: List<PadSlotUi>,
    statusMessage: String? = null
): GeneratorUiState = (EngineTab.fromTabId(tab) ?: EngineTab.VA).withPads(this, pads, statusMessage)
