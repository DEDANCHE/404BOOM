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
    DANCEHALL_90S("90s DANCEHALL"),
    SUB808_BASS("808 BASS"),
    CHORD_CHOPS("CRD CHOP")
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
    // 12: Ghost Snare, 13: Woodblock/Shaker, 14: Perc/Tom/Zap, 15: Cymbal/Crash/Bell

    private val TRAP_DRILL_GROOVE = GroovePattern(
        name = "TRAP/DRILL",
        swingPercent = 52,
        steps = listOf(
            listOf(0, 2, 4, 15),// 1 (Crash accent on Beat 1)
            listOf(4, 13),      // 2 (Shaker/Block)
            listOf(4, 12),      // 3 (Ghost Snare)
            listOf(4),          // 4
            listOf(3, 4),       // 5 (Snare/Clap)
            listOf(4, 13),      // 6
            listOf(1, 4),       // 7 (808 Slide)
            listOf(4, 7, 12),   // 8 (Rim + Ghost Snare)
            listOf(2, 4),       // 9
            listOf(4, 13, 14),  // 10 (Shaker + Perc/Zap)
            listOf(0, 4),       // 11
            listOf(4, 10, 12),  // 12 (Ghost Snare)
            listOf(3, 4),       // 13 (Snare/Clap)
            listOf(4, 6, 13),   // 14 (Open Hat + Shaker)
            listOf(1, 4, 14),   // 15 (808 Slide + Perc)
            listOf(4, 12, 15)   // 16 (Turnaround Ghost + Crash)
        )
    )

    private val BOOM_BAP_GROOVE = GroovePattern(
        name = "BOOM-BAP",
        swingPercent = 59,
        steps = listOf(
            listOf(0, 2, 4, 15),// 1 (Crash/Bell Beat 1)
            listOf(13),         // 2 (Shaker/Block)
            listOf(4),          // 3
            listOf(2, 12),      // 4 (Ghost Snare)
            listOf(3, 4),       // 5
            listOf(13),         // 6
            listOf(4, 14),      // 7 (Perc/Agogo)
            listOf(2, 12),      // 8 (Ghost Snare)
            listOf(0, 4),       // 9
            listOf(2, 13),      // 10
            listOf(4, 8),       // 11
            listOf(12),         // 12 (Ghost Snare)
            listOf(3, 4),       // 13
            listOf(13),         // 14
            listOf(6, 14),      // 15 (Perc fill)
            listOf(7, 12)       // 16 (Rim + Ghost)
        )
    )

    private val FOUR_FLOOR_GROOVE = GroovePattern(
        name = "4/4 CLUB",
        swingPercent = 53,
        steps = listOf(
            listOf(0, 2, 4),    // 1
            listOf(13),         // 2 (Shaker/Block)
            listOf(6),          // 3 (Offbeat Open Hat)
            listOf(4, 12),      // 4 (Ghost Snare)
            listOf(2, 3, 4),    // 5
            listOf(13),         // 6
            listOf(6, 14),      // 7 (Perc/Zap/Tom)
            listOf(4, 7, 12),   // 8 (Rim + Ghost Snare)
            listOf(0, 2, 4),    // 9
            listOf(13),         // 10
            listOf(6),          // 11
            listOf(4, 9, 12),   // 12 (Ghost Snare)
            listOf(2, 3, 4),    // 13
            listOf(13, 14),     // 14 (Shaker + Perc)
            listOf(6),          // 15
            listOf(4, 11, 15)   // 16 (Turnaround Bell/Crash)
        )
    )

    private val UKG_2STEP_GROOVE = GroovePattern(
        name = "UKG 2-STEP",
        swingPercent = 58,
        steps = listOf(
            listOf(0, 2, 4, 15),// 1 (Splash/Ride Beat 1)
            listOf(13),         // 2 (Block/Shaker)
            listOf(6),          // 3
            listOf(7, 12),      // 4 (Skip Ghost Snare)
            listOf(3, 4),       // 5
            listOf(13),         // 6
            listOf(4, 14),      // 7 (Skip Agogo/Perc)
            listOf(2, 12),      // 8 (Ghost Snare)
            listOf(13),         // 9
            listOf(4),          // 10
            listOf(0, 6),       // 11
            listOf(7, 12),      // 12 (Ghost Snare)
            listOf(3, 4),       // 13
            listOf(13),         // 14
            listOf(4, 14),      // 15
            listOf(1, 9, 12)    // 16 (Ghost turnaround)
        )
    )

    private val DNB_BREAK_GROOVE = GroovePattern(
        name = "DNB BREAK",
        swingPercent = 50,
        steps = listOf(
            listOf(0, 2, 4, 15),// 1 (Ride/Crash Beat 1)
            listOf(13),         // 2
            listOf(4),          // 3
            listOf(12),         // 4 (Amen Ghost Snare)
            listOf(3, 4),       // 5
            listOf(13),         // 6
            listOf(4, 7, 12),   // 7 (Ghost Snare)
            listOf(4),          // 8
            listOf(13),         // 9
            listOf(4, 12, 14),  // 10 (Ghost + Perc/Tom)
            listOf(0, 2, 4),    // 11
            listOf(12),         // 12 (Ghost Snare)
            listOf(3, 4),       // 13
            listOf(13),         // 14
            listOf(6, 14),      // 15 (Open Hat + Perc)
            listOf(7, 12, 15)   // 16 (Break turnaround)
        )
    )

    private val AFRO_DEMBOW_GROOVE = GroovePattern(
        name = "AFRO/LOG",
        swingPercent = 55,
        steps = listOf(
            listOf(0, 2, 4, 15),// 1 (Crash/Gong Beat 1)
            listOf(13),         // 2 (Shaker/Clave)
            listOf(4),          // 3
            listOf(3, 7, 12),   // 4 (Ghost Snare)
            listOf(2, 4),       // 5
            listOf(13),         // 6
            listOf(4, 10, 14),  // 7 (Clave + Agogo/Tom)
            listOf(3, 8, 12),   // 8 (Ghost Snare)
            listOf(0, 2, 4),    // 9
            listOf(13),         // 10
            listOf(4, 14),      // 11
            listOf(3, 7, 12),   // 12 (Ghost Snare)
            listOf(2, 4),       // 13
            listOf(13),         // 14
            listOf(6, 9, 14),   // 15
            listOf(1, 13, 15)   // 16
        )
    )

    private val DANCEHALL_90S_GROOVE = GroovePattern(
        name = "90s DANCEHALL",
        swingPercent = 56,
        steps = listOf(
            listOf(0, 2, 4, 15),// 1 (Sub + Kick + Hat + Yard Splash)
            listOf(13),         // 2 (Shaker / Clave)
            listOf(4),          // 3 (Hat)
            listOf(3, 12),      // 4 (Tresillo Snare + Ghost)
            listOf(4, 7),       // 5 (Hat + Timbale Rim)
            listOf(13),         // 6 (Shaker / Clave)
            listOf(3, 4, 14),   // 7 (& of 2 Bashment Snare + Yard Zap/Tom)
            listOf(12),         // 8 (Ghost Snare)
            listOf(0, 2, 4),    // 9 (Beat 3 Sub + Kick + Hat)
            listOf(13),         // 10 (Shaker / Clave)
            listOf(4, 11),      // 11 (Hat + Riddim Cowbell)
            listOf(3, 12),      // 12 (Tresillo Snare + Ghost)
            listOf(4),          // 13 (Hat)
            listOf(13),         // 14 (Shaker / Clave)
            listOf(3, 6, 14),   // 15 (Open Hat + Snare + Perc Fill)
            listOf(1, 7, 15)    // 16 (Yard Octave Sub + Rim + Turnaround)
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

    private val CHORD_CHOP_GROOVE = GroovePattern(
        name = "CRD CHOP",
        swingPercent = 56,
        steps = listOf(
            listOf(0),          // 1 I chord
            emptyList(),        // 2
            emptyList(),        // 3
            listOf(12),         // 4 Staccato chop push
            emptyList(),        // 5
            emptyList(),        // 6
            listOf(3),          // 7 IV chord
            emptyList(),        // 8
            listOf(5),          // 9 VI chord
            emptyList(),        // 10
            listOf(4),          // 11 V chord
            emptyList(),        // 12
            listOf(8),          // 13 Drop-2 flip
            emptyList(),        // 14
            listOf(10),         // 15 Sus turnaround
            listOf(13)          // 16 Contrast stab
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
        GroovePreset.DANCEHALL_90S -> DANCEHALL_90S_GROOVE
        GroovePreset.SUB808_BASS -> SUB808_MELODIC_GROOVE
        GroovePreset.CHORD_CHOPS -> CHORD_CHOP_GROOVE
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
        val swingOffset = kotlin.math.round((swingPct - 50) / 100.0 * stepTicks).toInt()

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

        // Preserve the trailing rests of the full 16-step bar.
        writeVarLen((16 * stepTicks - lastTick).coerceAtLeast(0))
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

    fun buildGrooveSummaryText(pattern: GroovePattern, bpm: Int, swingOverride: Int? = null): String {
        val swing = (swingOverride ?: pattern.swingPercent).coerceIn(50, 68)
        return buildString {
            appendLine("GROOVE: ${pattern.name} | $bpm BPM | SWING $swing% (MIDI: GROOVE_PATTERN.mid)")
            for (step in 0 until 16) {
                val activePads = pattern.steps.getOrElse(step) { emptyList() }
                    .filter { it in 0..15 }
                    .joinToString(",") { "%02d".format(java.util.Locale.ROOT, it + 1) }
                if (activePads.isNotEmpty()) {
                    appendLine("  STEP %02d : PADS [%s]".format(java.util.Locale.ROOT, step + 1, activePads))
                }
            }
        }
    }

    /** Stock grooves use the VA role layout. Edited grids retain literal pad assignments. */
    fun forEngineLayout(pattern: GroovePattern, activeTab: Int): GroovePattern {
        if (pattern == SUB808_MELODIC_GROOVE || pattern == CHORD_CHOP_GROOVE) return pattern
        val roles = when (activeTab) {
            // VA: 0 bass, 1 slide, 2 kick, 3 snare. Other drum engines: 0 kick, 1 alt kick, 2 snare, 3 clap.
            2, 3, 4, 5, 7, 8, 12 -> intArrayOf(0, 1, 0, 2, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15)
            // [BNT]: 0..7 melodic scale-locked bent notes, 8 kick, 9 snare, 10..15 noise/hats/glitches.
            10 -> intArrayOf(8, 0, 8, 9, 10, 2, 11, 4, 1, 3, 5, 6, 12, 13, 14, 15)
            // [AFR]: 0 Dunun bass, 8 Log Drum, 5 Djembe Slap, 12..13 Shekere Hats, 10 Bell, 4 Djembe Tone
            17 -> intArrayOf(0, 8, 0, 5, 12, 10, 13, 4, 1, 2, 6, 7, 9, 11, 14, 15)
            // [ASI]: 0 Odaiko Boom, 15 Dora Gong, 2 Shime-Daiko, 6..7 Chappa Hats, 3 Rim Kaka, 5 Mokugyo
            18 -> intArrayOf(0, 15, 0, 2, 6, 3, 7, 5, 1, 4, 8, 9, 10, 11, 12, 13)
            // [PADS]: collector holds heterogeneous pads in literal slots 0..15
            20 -> return pattern
            else -> return pattern
        }
        return pattern.copy(steps = pattern.steps.map { step -> step.map { roles[it.coerceIn(0, 15)] }.distinct() })
    }

    fun patternForTab(
        activeTab: Int,
        drumGenre: KitFlavor,
        fmGenre: FmDrumGenre,
        modalGenre: ModalDrumGenre,
        chipGenre: ChipDrumGenre,
        additiveGenre: AdditiveDrumGenre,
        chordGenre: ChordStabGenre = ChordStabGenre.ANY,
        percGenre: HandPercGenre = HandPercGenre.ANY,
        sfxGenre: DubSirenGenre = DubSirenGenre.ANY,
        bentGenre: CircuitBentGenre = CircuitBentGenre.ANY,
        membraneGenre: MembraneDrumGenre = MembraneDrumGenre.ANY,
        brassGenre: BrassHornGenre = BrassHornGenre.ANY,
        pluckGenre: SuperPluckGenre = SuperPluckGenre.ANY,
        clubStabGenre: ClubStabGenre = ClubStabGenre.ANY,
        africanPercGenre: AfricanPercGenre = AfricanPercGenre.ANY,
        asianPercGenre: AsianPercGenre = AsianPercGenre.ANY,
        hybridGenre: HybridKitGenre
    ): GroovePattern {
        if (activeTab == 1) return SUB808_MELODIC_GROOVE
        if (activeTab in setOf(13, 15, 16)) {
            val label = when (activeTab) {
                13 -> "BRS"
                15 -> "PLK"
                else -> "STB"
            }
            val swing = if (activeTab == 16 && clubStabGenre == ClubStabGenre.UKG_2STEP) 56 else 50
            return CHORD_CHOP_GROOVE.copy(name = "$label GROOVE", swingPercent = swing)
        }
        if (activeTab == 6) return when (chordGenre) {
            ChordStabGenre.DUB_TECHNO -> CHORD_CHOP_GROOVE.copy(name = "DUB CRD", swingPercent = 50)
            ChordStabGenre.DANCEHALL_90S -> CHORD_CHOP_GROOVE.copy(name = "90s DH CRD", swingPercent = 56)
            ChordStabGenre.HOUSE_90S_M1, ChordStabGenre.DETROIT_RAVE, ChordStabGenre.TRANCE_EUPHORIA ->
                CHORD_CHOP_GROOVE.copy(name = "CLUB CRD", swingPercent = 52)
            else -> CHORD_CHOP_GROOVE
        }
        if (activeTab == 9) return CHORD_CHOP_GROOVE.copy(
            name = "SFX DUB",
            swingPercent = if (sfxGenre == DubSirenGenre.DANCEHALL_LASER) 55 else 50
        )

        val pattern = when (activeTab) {
            0 -> when (drumGenre) {
                KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.NEO_SOUL, KitFlavor.WEST_COAST -> BOOM_BAP_GROOVE
                KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.ELECTRO_808, KitFlavor.SYNTHWAVE_80S, KitFlavor.MIAMI_BASS -> FOUR_FLOOR_GROOVE
                KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB -> UKG_2STEP_GROOVE
                KitFlavor.DNB_JUNGLE, KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM -> DNB_BREAK_GROOVE
                KitFlavor.DANCEHALL_90S -> DANCEHALL_90S_GROOVE
                KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS, KitFlavor.BAILE_FUNK, KitFlavor.REGGAETON, KitFlavor.DUB_REGGAE -> AFRO_DEMBOW_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            2 -> when (fmGenre) {
                FmDrumGenre.LIQUID_DNB -> DNB_BREAK_GROOVE
                FmDrumGenre.AMBIENT_BELL -> BOOM_BAP_GROOVE
                FmDrumGenre.DANCEHALL_90S -> DANCEHALL_90S_GROOVE
                FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM -> FOUR_FLOOR_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            3 -> when (modalGenre) {
                ModalDrumGenre.NEO_SOUL_WOOD -> BOOM_BAP_GROOVE
                ModalDrumGenre.DANCEHALL_90S -> DANCEHALL_90S_GROOVE
                ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.JAPANESE_TAIKO -> FOUR_FLOOR_GROOVE
                else -> AFRO_DEMBOW_GROOVE
            }
            4 -> when (chipGenre) {
                ChipDrumGenre.FOOTWORK_8BIT -> DNB_BREAK_GROOVE
                ChipDrumGenre.DANCEHALL_90S -> DANCEHALL_90S_GROOVE
                ChipDrumGenre.SID_C64, ChipDrumGenre.ARCADE_ZAP -> FOUR_FLOOR_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            5 -> when (additiveGenre) {
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.SYNTH_ORGAN_BASS -> FOUR_FLOOR_GROOVE
                AdditiveDrumGenre.DANCEHALL_90S -> DANCEHALL_90S_GROOVE
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.HOLLOW_CHIME -> BOOM_BAP_GROOVE
                AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> DNB_BREAK_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            7 -> when (percGenre) {
                HandPercGenre.SAMBA_BATUCADA, HandPercGenre.MERENGUE_BACHATA -> FOUR_FLOOR_GROOVE
                HandPercGenre.BOSSA_NOVA, HandPercGenre.AFRO_PERUVIAN -> BOOM_BAP_GROOVE
                else -> AFRO_DEMBOW_GROOVE
            }
            10 -> when (bentGenre) {
                CircuitBentGenre.DATA_CORRUPTION, CircuitBentGenre.GLITCH_TOY_PERC -> DNB_BREAK_GROOVE
                CircuitBentGenre.ATARI_PUNK_ZAP -> FOUR_FLOOR_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            11 -> when (hybridGenre) {
                HybridKitGenre.UKG_2STEP_HYBRID -> UKG_2STEP_GROOVE
                HybridKitGenre.DANCEHALL_90S_HYBRID -> DANCEHALL_90S_GROOVE
                HybridKitGenre.AMAPIANO_AFRO_HYBRID, HybridKitGenre.AFRO_WORLD_HYBRID, HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID -> AFRO_DEMBOW_GROOVE
                HybridKitGenre.INDUSTRIAL_HYBRID, HybridKitGenre.ACID_TECHNO_HYBRID, HybridKitGenre.RAVE_CLUB_90S -> FOUR_FLOOR_GROOVE
                HybridKitGenre.DNB_JUNGLE_HYBRID, HybridKitGenre.GLITCH_CIRCUIT_HYB -> DNB_BREAK_GROOVE
                HybridKitGenre.BOOMBAP_90S_HYBRID, HybridKitGenre.EAST_ASIAN_CINEMA -> BOOM_BAP_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            12 -> when (membraneGenre) {
                MembraneDrumGenre.INDUSTRIAL_MEM, MembraneDrumGenre.MARCHING_CORPS -> FOUR_FLOOR_GROOVE
                MembraneDrumGenre.FRAME_BODHRAN, MembraneDrumGenre.TABLA_DOHOL, MembraneDrumGenre.BRAZIL_BATUCADA -> AFRO_DEMBOW_GROOVE
                else -> BOOM_BAP_GROOVE
            }
            17 -> when (africanPercGenre) {
                AfricanPercGenre.NYABINGHI_ROOTS -> DANCEHALL_90S_GROOVE
                AfricanPercGenre.AMAPIANO_LOG, AfricanPercGenre.AFRO_HOUSE_TRIBAL -> AFRO_DEMBOW_GROOVE.copy(name = "AMAPIANO", swingPercent = 56)
                AfricanPercGenre.GNAGA_MOROCCAN -> BOOM_BAP_GROOVE
                else -> AFRO_DEMBOW_GROOVE
            }
            18 -> when (asianPercGenre) {
                AsianPercGenre.TAIKO_MATSURI, AsianPercGenre.KOREAN_SAMULNORI, AsianPercGenre.OKINAWA_EISA -> FOUR_FLOOR_GROOVE
                AsianPercGenre.JAVANESE_GAMELAN, AsianPercGenre.ZEN_TEMPLE, AsianPercGenre.TIBETAN_SINGING, AsianPercGenre.VIETNAMESE_DAN_DA -> BOOM_BAP_GROOVE
                else -> AFRO_DEMBOW_GROOVE
            }
            20 -> TRAP_DRILL_GROOVE.copy(name = "PADS KIT")
            else -> TRAP_DRILL_GROOVE
        }
        return forEngineLayout(pattern, activeTab)
    }
}
