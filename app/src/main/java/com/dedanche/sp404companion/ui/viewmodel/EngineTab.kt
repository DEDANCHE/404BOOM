package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.ClavesGuiroBank
import com.dedanche.sp404companion.core.audio.CuicaBank
import com.dedanche.sp404companion.core.audio.DrumHitBank
import com.dedanche.sp404companion.core.audio.MalletBarSynth
import com.dedanche.sp404companion.core.audio.VintageDrumSynth

/**
 * Canonical registry of procedural synthesis engine tabs, preserving legacy sparse numeric
 * tab IDs for backwards-compatible JSON persistence while eliminating scattered magic tab bounds.
 */
enum class EngineTab(val tabId: Int, val tag: String, internal val storagePrefix: String) {
    VA(0, "VA", "drum"),
    SUB808(1, "808", "sub808"),
    FM(2, "FM", "fm"),
    MDL(3, "MDL", "modal"),
    CHP(4, "CHP", "chip"),
    ADD(5, "ADD", "additive"),
    LAT(7, "LAT", "perc"),
    PRC(12, "PRC", "membrane"),
    AFR(17, "AFR", "africanPerc"),
    ASI(18, "ASI", "asianPerc"),
    SFX(21, "SFX", "sfx2"),
    CUI(CuicaBank.TAB, "CUI", "cuica"),
    CLG(ClavesGuiroBank.TAB, "CLG", "clavesGuiro"),
    BD(DrumHitBank.BASS_DRUM.tab, "BD", "bassDrum"),
    SN(DrumHitBank.SNARE_DRUM.tab, "SN", "snareDrum"),
    CB(DrumHitBank.COWBELL.tab, "CB", "cowbellAgogo"),
    HH(DrumHitBank.HI_HAT.tab, "HH", "hiHat"),
    HC(DrumHitBank.HANDCLAP.tab, "HC", "handclap"),
    MLT(MalletBarSynth.TAB, "MLT", "mallet"),
    OLD(VintageDrumSynth.TAB, "OLD", "vintageDrum");

    internal val storageKey: String = "${storagePrefix}Pads"

    companion object {
        const val OPTIONS_TAB_ID = 19
        const val COLLECTOR_TAB_ID = 20
        const val SEQUENCER_TAB_ID = 29
        const val TR_XS_TAB_ID = 30

        val VALID_IDS: Set<Int> = entries.mapTo(linkedSetOf()) { it.tabId }
        val MAX_TAB_ID: Int = maxOf(entries.maxOf { it.tabId }, SEQUENCER_TAB_ID, TR_XS_TAB_ID)
        private val byId: Map<Int, EngineTab> = entries.associateBy { it.tabId }

        fun fromTabId(tabId: Int): EngineTab? = byId[tabId]
    }
}
