package com.dedanche.sp404companion.core.audio

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class GroovePreset(val label: String) {
    AUTO("AUTO"),
    TRAP_DRILL("TRAP/DRILL"),
    BOOM_BAP("BOOM-BAP"),
    FOUR_FLOOR("4/4 CLUB"),
    UKG_2STEP("UKG 2-STEP"),
    DNB_BREAK("DNB BREAK"),
    AFRO_DEMBOW("AFRO/LOG"),
    SUB808_BASS("808 BASS")
}

data class GroovePattern(
    val name: String,
    val swingPercent: Int = 50, // 50 = straight, 58 = classic MPC swing
    val steps: List<List<Int>>  // 16 steps, each listing 0-based pad indices to trigger
)

object AsciiGrooveSequencer {

    // Standard 16-pad drum/engine layout:
    // 0: Sub/Kick1, 1: Slide/Kick2, 2: Kick/Snare, 3: Clap/Snare,
    // 4: Closed Hat, 5: Pedal Hat, 6: Open Hat, 7: Rimshot,
    // 8: Low Perc/Tom, 9: High Perc/Tom, 10: Wood/Zap, 11: Bell/Cowbell,
    // 12..15: Scale Melodic Notes/Stabs

    private val TRAP_DRILL_GROOVE = GroovePattern(
        name = "TRAP/DRILL",
        swingPercent = 52,
        steps = listOf(
            listOf(0, 2, 4),    // 1
            listOf(4),          // 2
            listOf(4, 12),      // 3
            listOf(4),          // 4
            listOf(3, 4),       // 5 (Snare/Clap)
            listOf(4),          // 6
            listOf(1, 4),       // 7 (808 Slide)
            listOf(4, 7),       // 8 (Rim)
            listOf(2, 4),       // 9
            listOf(4, 14),      // 10
            listOf(0, 4),       // 11
            listOf(4, 10),      // 12
            listOf(3, 4),       // 13 (Snare/Clap)
            listOf(4, 6),       // 14 (Open Hat)
            listOf(1, 4),       // 15 (808 Slide)
            listOf(4, 15)       // 16
        )
    )

    private val BOOM_BAP_GROOVE = GroovePattern(
        name = "BOOM-BAP",
        swingPercent = 59,
        steps = listOf(
            listOf(0, 2, 4, 12),// 1
            emptyList(),        // 2
            listOf(4),          // 3
            listOf(2),          // 4
            listOf(3, 4),       // 5
            emptyList(),        // 6
            listOf(4, 13),      // 7
            listOf(2),          // 8
            listOf(0, 4),       // 9
            listOf(2),          // 10
            listOf(4, 8),       // 11
            emptyList(),        // 12
            listOf(3, 4),       // 13
            emptyList(),        // 14
            listOf(6, 14),      // 15
            listOf(7)           // 16
        )
    )

    private val FOUR_FLOOR_GROOVE = GroovePattern(
        name = "4/4 CLUB",
        swingPercent = 53,
        steps = listOf(
            listOf(0, 2, 4),    // 1
            listOf(12),         // 2
            listOf(6),          // 3 (Offbeat Open Hat)
            listOf(4),          // 4
            listOf(2, 3, 4),    // 5
            emptyList(),        // 6
            listOf(6, 13),      // 7
            listOf(4, 7),       // 8
            listOf(0, 2, 4),    // 9
            emptyList(),        // 10
            listOf(6),          // 11
            listOf(4, 9),       // 12
            listOf(2, 3, 4),    // 13
            listOf(14),         // 14
            listOf(6),          // 15
            listOf(4, 11)       // 16
        )
    )

    private val UKG_2STEP_GROOVE = GroovePattern(
        name = "UKG 2-STEP",
        swingPercent = 58,
        steps = listOf(
            listOf(0, 2, 4, 12),// 1
            emptyList(),        // 2
            listOf(6),          // 3
            listOf(7),          // 4
            listOf(3, 4),       // 5
            emptyList(),        // 6
            listOf(4, 13),      // 7
            listOf(2),          // 8
            emptyList(),        // 9
            listOf(4),          // 10
            listOf(0, 6),       // 11
            listOf(7),          // 12
            listOf(3, 4),       // 13
            emptyList(),        // 14
            listOf(4, 14),      // 15
            listOf(1, 9)        // 16
        )
    )

    private val DNB_BREAK_GROOVE = GroovePattern(
        name = "DNB BREAK",
        swingPercent = 50,
        steps = listOf(
            listOf(0, 2, 4),    // 1
            emptyList(),        // 2
            listOf(4),          // 3
            emptyList(),        // 4
            listOf(3, 4),       // 5
            emptyList(),        // 6
            listOf(4, 7),       // 7
            listOf(4),          // 8
            emptyList(),        // 9
            listOf(4, 12),      // 10
            listOf(0, 2, 4),    // 11
            emptyList(),        // 12
            listOf(3, 4),       // 13
            emptyList(),        // 14
            listOf(6, 14),      // 15
            listOf(7)           // 16
        )
    )

    private val AFRO_DEMBOW_GROOVE = GroovePattern(
        name = "AFRO/LOG",
        swingPercent = 55,
        steps = listOf(
            listOf(0, 2, 4, 12),// 1
            emptyList(),        // 2
            listOf(4),          // 3
            listOf(3, 7),       // 4
            listOf(2, 4),       // 5
            emptyList(),        // 6
            listOf(4, 10),      // 7
            listOf(3, 8),       // 8
            listOf(0, 2, 4),    // 9
            emptyList(),        // 10
            listOf(4, 13),      // 11
            listOf(3, 7),       // 12
            listOf(2, 4),       // 13
            emptyList(),        // 14
            listOf(6, 9),       // 15
            listOf(1, 14)       // 16
        )
    )

    private val SUB808_MELODIC_GROOVE = GroovePattern(
        name = "808 BASS",
        swingPercent = 54,
        steps = listOf(
            listOf(0),          // 1 Root
            emptyList(),        // 2
            emptyList(),        // 3
            listOf(1),          // 4 Alt Root
            emptyList(),        // 5
            emptyList(),        // 6
            listOf(12),         // 7 Slide 5th>Root
            emptyList(),        // 8
            listOf(4),          // 9 4th
            emptyList(),        // 10
            listOf(5),          // 11 5th
            emptyList(),        // 12
            listOf(8),          // 13 Octave Root
            emptyList(),        // 14
            listOf(13),         // 15 Drop Oct>Root
            listOf(14)          // 16 Rise Root>Oct
        )
    )

    fun patternForPreset(preset: GroovePreset): GroovePattern? = when (preset) {
        GroovePreset.AUTO -> null
        GroovePreset.TRAP_DRILL -> TRAP_DRILL_GROOVE
        GroovePreset.BOOM_BAP -> BOOM_BAP_GROOVE
        GroovePreset.FOUR_FLOOR -> FOUR_FLOOR_GROOVE
        GroovePreset.UKG_2STEP -> UKG_2STEP_GROOVE
        GroovePreset.DNB_BREAK -> DNB_BREAK_GROOVE
        GroovePreset.AFRO_DEMBOW -> AFRO_DEMBOW_GROOVE
        GroovePreset.SUB808_BASS -> SUB808_MELODIC_GROOVE
    }

    /**
     * Exports a 1-bar 16-step [GroovePattern] as a Standard MIDI File (Format 0, 480 PPQ)
     * with SP-404MKII pad note mapping (Pad 01..16 -> MIDI Note 36..51) and swing timing.
     */
    fun exportPatternToMidi(pattern: GroovePattern, bpm: Int, swingOverride: Int? = null): ByteArray {
        val ppq = 480
        val stepTicks = ppq / 4 // 120 ticks per 16th note
        val clampedBpm = bpm.coerceIn(60, 200)
        val usPerQuarter = 60_000_000 / clampedBpm
        val swingPct = (swingOverride ?: pattern.swingPercent).coerceIn(50, 68)
        val swingOffset = ((swingPct - 50) / 50.0 * (stepTicks * 0.5)).toInt()

        data class MidiEvent(val tick: Int, val status: Int, val data1: Int, val data2: Int)
        val events = mutableListOf<MidiEvent>()

        for (step in 0 until 16) {
            val baseTick = step * stepTicks + if (step % 2 == 1) swingOffset else 0
            val pads = pattern.steps.getOrElse(step) { emptyList() }
            for (padIdx in pads) {
                if (padIdx in 0..15) {
                    val note = 36 + padIdx
                    val vel = if (step % 4 == 0) 122 else 104
                    events.add(MidiEvent(baseTick, 0x90, note, vel))
                    events.add(MidiEvent(baseTick + 60, 0x80, note, 0))
                }
            }
        }
        events.sortWith(compareBy({ it.tick }, { it.status }))

        val trackBytes = ByteArrayOutputStream()
        fun writeVarLen(v: Int) {
            var value = v.coerceAtLeast(0)
            var buffer = value and 0x7F
            while ((value shr 7) > 0) {
                value = value shr 7
                buffer = (buffer shl 8) or ((value and 0x7F) or 0x80)
            }
            while (true) {
                trackBytes.write(buffer and 0xFF)
                if ((buffer and 0x80) != 0) buffer = buffer shr 8 else break
            }
        }

        // Tempo meta-event at tick 0
        writeVarLen(0)
        trackBytes.write(byteArrayOf(0xFF.toByte(), 0x51, 0x03))
        trackBytes.write((usPerQuarter shr 16) and 0xFF)
        trackBytes.write((usPerQuarter shr 8) and 0xFF)
        trackBytes.write(usPerQuarter and 0xFF)

        var lastTick = 0
        for (ev in events) {
            writeVarLen(ev.tick - lastTick)
            trackBytes.write(ev.status)
            trackBytes.write(ev.data1)
            trackBytes.write(ev.data2)
            lastTick = ev.tick
        }

        // End of track
        writeVarLen(0)
        trackBytes.write(byteArrayOf(0xFF.toByte(), 0x2F, 0x00))

        val trkData = trackBytes.toByteArray()
        val out = ByteBuffer.allocate(14 + 8 + trkData.size).order(ByteOrder.BIG_ENDIAN)
        out.put("MThd".toByteArray(Charsets.US_ASCII))
        out.putInt(6)
        out.putShort(0) // Format 0
        out.putShort(1) // 1 track
        out.putShort(ppq.toShort())
        out.put("MTrk".toByteArray(Charsets.US_ASCII))
        out.putInt(trkData.size)
        out.put(trkData)
        return out.array()
    }

    /** Stock grooves use the VA role layout. Edited grids retain literal pad assignments. */
    fun forEngineLayout(pattern: GroovePattern, activeTab: Int): GroovePattern {
        if (activeTab !in 2..5 || pattern == SUB808_MELODIC_GROOVE) return pattern
        // VA: 0 bass, 1 slide, 2 kick, 3 snare. Other engines: 0 kick, 1 alt kick, 2 snare, 3 clap.
        val roles = intArrayOf(0, 1, 0, 2, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15)
        return pattern.copy(steps = pattern.steps.map { step -> step.map { roles[it.coerceIn(0, 15)] }.distinct() })
    }

    fun patternForTab(
        activeTab: Int,
        drumGenre: KitFlavor,
        fmGenre: FmDrumGenre,
        modalGenre: ModalDrumGenre,
        chipGenre: ChipDrumGenre,
        pdGenre: PdGrainGenre,
        hybridGenre: HybridKitGenre
    ): GroovePattern {
        if (activeTab == 1) return SUB808_MELODIC_GROOVE

        val pattern = when (activeTab) {
            0 -> when (drumGenre) {
                KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.NEO_SOUL, KitFlavor.WEST_COAST -> BOOM_BAP_GROOVE
                KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.ELECTRO_808, KitFlavor.SYNTHWAVE_80S, KitFlavor.MIAMI_BASS -> FOUR_FLOOR_GROOVE
                KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB -> UKG_2STEP_GROOVE
                KitFlavor.DNB_JUNGLE, KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM -> DNB_BREAK_GROOVE
                KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS, KitFlavor.BAILE_FUNK, KitFlavor.REGGAETON, KitFlavor.DUB_REGGAE -> AFRO_DEMBOW_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            2 -> when (fmGenre) {
                FmDrumGenre.LIQUID_DNB -> DNB_BREAK_GROOVE
                FmDrumGenre.AMBIENT_BELL -> BOOM_BAP_GROOVE
                FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM -> FOUR_FLOOR_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            3 -> when (modalGenre) {
                ModalDrumGenre.NEO_SOUL_WOOD -> BOOM_BAP_GROOVE
                ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.JAPANESE_TAIKO -> FOUR_FLOOR_GROOVE
                else -> AFRO_DEMBOW_GROOVE
            }
            4 -> when (chipGenre) {
                ChipDrumGenre.FOOTWORK_8BIT -> DNB_BREAK_GROOVE
                ChipDrumGenre.SID_C64, ChipDrumGenre.ARCADE_ZAP -> FOUR_FLOOR_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            5 -> when (pdGenre) {
                PdGrainGenre.WAREHOUSE_TECHNO, PdGrainGenre.INDUSTRIAL_FORMANT, PdGrainGenre.ACID_PHASE -> FOUR_FLOOR_GROOVE
                PdGrainGenre.IDM_MICRO_GRAIN, PdGrainGenre.JUNGLE_GRAIN_BREAK -> DNB_BREAK_GROOVE
                PdGrainGenre.TAPE_GRAIN_CLOUD -> BOOM_BAP_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            6 -> when (hybridGenre) {
                HybridKitGenre.UKG_2STEP_HYBRID -> UKG_2STEP_GROOVE
                HybridKitGenre.AMAPIANO_AFRO_HYBRID, HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID -> AFRO_DEMBOW_GROOVE
                HybridKitGenre.INDUSTRIAL_HYBRID, HybridKitGenre.ACID_TECHNO_HYBRID -> FOUR_FLOOR_GROOVE
                HybridKitGenre.DNB_JUNGLE_HYBRID -> DNB_BREAK_GROOVE
                HybridKitGenre.BOOMBAP_90S_HYBRID -> BOOM_BAP_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            else -> TRAP_DRILL_GROOVE
        }
        return forEngineLayout(pattern, activeTab)
    }
}
