package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.ClavesGuiroBank
import com.dedanche.sp404companion.core.audio.CuicaBank
import com.dedanche.sp404companion.core.audio.DrumHitBank
import com.dedanche.sp404companion.core.audio.MalletBarSynth

/**
 * Canonical registry of all 18 procedural synthesis engine tabs, preserving legacy sparse numeric
 * tab IDs for backwards-compatible JSON persistence while eliminating scattered magic tab bounds.
 */
enum class EngineTab(val tabId: Int, val tag: String) {
    VA(0, "VA"),
    SUB808(1, "808"),
    FM(2, "FM"),
    MDL(3, "MDL"),
    CHP(4, "CHP"),
    ADD(5, "ADD"),
    LAT(7, "LAT"),
    PRC(12, "PRC"),
    AFR(17, "AFR"),
    ASI(18, "ASI"),
    SFX(21, "SFX"),
    CUI(CuicaBank.TAB, "CUI"),
    CLG(ClavesGuiroBank.TAB, "CLG"),
    BD(DrumHitBank.BASS_DRUM.tab, "BD"),
    SN(DrumHitBank.SNARE_DRUM.tab, "SN"),
    CB(DrumHitBank.COWBELL_AGOGO.tab, "CB"),
    HH(DrumHitBank.HI_HAT.tab, "HH"),
    MLT(MalletBarSynth.TAB, "MLT");

    companion object {
        const val OPTIONS_TAB_ID = 19
        const val COLLECTOR_TAB_ID = 20

        val VALID_IDS: Set<Int> = entries.mapTo(linkedSetOf()) { it.tabId }
        val MAX_TAB_ID: Int = maxOf(entries.maxOf { it.tabId }, COLLECTOR_TAB_ID)
        private val byId: Map<Int, EngineTab> = entries.associateBy { it.tabId }

        fun fromTabId(tabId: Int): EngineTab? = byId[tabId]
        fun isEngineTab(tabId: Int): Boolean = tabId in byId
        fun isPadGridTab(tabId: Int): Boolean = tabId in byId || tabId == COLLECTOR_TAB_ID
    }
}
