package com.dedanche.sp404companion.core.audio

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object GrooveTempo {
    const val MIN = 40
    const val MAX = 200
    fun clamp(bpm: Int): Int = bpm.coerceIn(MIN, MAX)
}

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
    CHORD_CHOPS("CRD CHOP"),
    SHATTA("SHATTA"),
    LEWOZ("LEWOZ ~"),
    TOUMBLACK("TOUMBLACK ~"),
    KALADJA("KALADJA ~"),
    GRAJ("GRAJ ~"),
    WOULE("WOULE ~"),
    MENDE("MENDE ~"),
    PADJANBEL("PADJANBEL ~"),
    BELE_DOU("BELE DOU ~"),
    BELE_PIK("BELE PIK ~"),
    BELE_DOU_VAR("BELE DOU VAR ~"),
    LEWOZ_VAR("LEWOZ VAR ~"),
    SHATTA_VAR("SHATTA VAR")
}

data class GroovePattern(
    val name: String,
    val swingPercent: Int = 50, // 50 = straight, 58 = classic MPC swing
    val steps: List<List<Int>>  // 16 steps, each listing 0-based pad indices to trigger
)

object AsciiGrooveSequencer {
    // Automatic auditions follow the physical articulations in each ensemble.
    private val BATA_CUBANO_GROOVE = GroovePattern("BATA RESPONSE", 54, listOf(
        listOf(0, 6), emptyList(), listOf(7), listOf(3),
        listOf(2, 6), listOf(9), listOf(7), listOf(4),
        listOf(1, 6), emptyList(), listOf(3, 7), listOf(10),
        listOf(4, 6), listOf(2), listOf(7), listOf(5)
    ))

    private val GHANA_DRUMS_GROOVE = GroovePattern("GOME AND KAGAN", 55, listOf(
        listOf(0, 7), emptyList(), listOf(2), listOf(5),
        listOf(7), listOf(8), listOf(1, 2), emptyList(),
        listOf(4, 7), listOf(9), listOf(2), listOf(6),
        listOf(3, 7), emptyList(), listOf(10), listOf(2)
    ))

    private val FORRO_ZABUMBA_GROOVE = GroovePattern("ZABUMBA STEP", 51, listOf(
        listOf(0, 8), emptyList(), listOf(7), listOf(1),
        listOf(2, 9), emptyList(), listOf(8), listOf(11),
        listOf(0, 8), listOf(5), listOf(7), emptyList(),
        listOf(2, 9), listOf(8), listOf(3), listOf(10)
    ))

    private val PERSIAN_TOMBAK_GROOVE = GroovePattern("TON AND BAK", 53, listOf(
        listOf(0, 9), emptyList(), listOf(6), listOf(2),
        listOf(4), emptyList(), listOf(1, 8), listOf(5),
        listOf(9), listOf(3), emptyList(), listOf(4),
        listOf(0, 7), emptyList(), listOf(12), listOf(15)
    ))

    private val KERALA_CHENDA_GROOVE = GroovePattern("CHENDA CALL", 50, listOf(
        listOf(0, 6), listOf(8), listOf(2), emptyList(),
        listOf(1, 7), listOf(9), listOf(2), listOf(8),
        listOf(4, 6), listOf(2), listOf(5), listOf(3),
        listOf(0, 7), listOf(10), listOf(11), listOf(15)
    ))

    private val BIANZHONG_COURT_GROOVE = GroovePattern("COURT BELLS", 50, listOf(
        listOf(0, 12), emptyList(), listOf(8), emptyList(),
        listOf(4), emptyList(), listOf(9), listOf(5),
        listOf(1, 15), emptyList(), listOf(8), listOf(13),
        emptyList(), listOf(6), emptyList(), listOf(5)
    ))

    // POKEY grooves address the kit's physical pad slots (zero-based).
    private val pokeyGrooves = mapOf(
        ChipDrumGenre.ATARI_POKEY_NTSC to GroovePattern("POKEY ORIGINAL", 53, listOf(
            listOf(0, 4), emptyList(), listOf(5), listOf(7),
            listOf(2, 4), listOf(13), listOf(1, 6), listOf(12),
            listOf(0, 4), listOf(10), listOf(5), listOf(8),
            listOf(2, 4), listOf(13), listOf(6, 9), listOf(11)
        )),
        ChipDrumGenre.POKEY_ARCADE to GroovePattern("POKEY COIN & LASER", 50, listOf(
            listOf(0, 4, 10), emptyList(), listOf(6), listOf(14),
            listOf(0, 2, 4), emptyList(), listOf(6, 8), listOf(5),
            listOf(0, 4), listOf(12), listOf(6, 10), emptyList(),
            listOf(0, 3, 4), listOf(5), listOf(6, 9), emptyList()
        )),
        ChipDrumGenre.POKEY_INDUSTRIAL_EBM to GroovePattern("POKEY INDUSTRIAL", 51, listOf(
            listOf(0, 4, 10), emptyList(), listOf(4, 11), listOf(5),
            listOf(2, 4), listOf(10), listOf(6), listOf(1, 5),
            listOf(4, 11), listOf(10), listOf(0, 4), listOf(12),
            listOf(2, 4, 11), listOf(5), listOf(6, 10), listOf(5, 11)
        )),
        ChipDrumGenre.POKEY_ELECTRO_SYNTH to GroovePattern("POKEY ELECTRO", 54, listOf(
            listOf(0, 4), emptyList(), listOf(5, 14), listOf(9),
            listOf(4, 7), listOf(13), listOf(1, 6), listOf(8),
            listOf(0, 4), listOf(14), listOf(5), listOf(9),
            listOf(2, 4), listOf(13), listOf(6, 11), listOf(7, 14)
        )),
        ChipDrumGenre.POKEY_BOOM_BAP to GroovePattern("POKEY BOOM BAP", 57, listOf(
            listOf(0, 4, 15), emptyList(), listOf(5), listOf(12),
            listOf(2, 4), emptyList(), listOf(1, 5), listOf(13),
            listOf(4, 15), listOf(0), listOf(5, 7), emptyList(),
            listOf(2, 4), listOf(12), listOf(1, 6), listOf(9)
        ))
    )


    private val BASS_DRUM_GROOVE = GroovePattern(
        name = DrumHitBank.BASS_DRUM.label,
        steps = List(16) { step -> if (step % 4 == 0) listOf(0) else emptyList() }
    )

    private val SNARE_DRUM_GROOVE = GroovePattern(
        name = DrumHitBank.SNARE_DRUM.label,
        steps = List(16) { step -> if (step == 4 || step == 12) listOf(0) else emptyList() }
    )

    private val HANDCLAP_GROOVE = SNARE_DRUM_GROOVE.copy(name = DrumHitBank.HANDCLAP.label)

    private val COWBELL_GROOVE = GroovePattern(
        name = DrumHitBank.COWBELL.label,
        steps = listOf(
            listOf(0), emptyList(), emptyList(), listOf(8),
            listOf(0), emptyList(), listOf(9), emptyList(),
            listOf(0), emptyList(), listOf(8), emptyList(),
            listOf(0), emptyList(), listOf(9), emptyList()
        )
    )

    private val HI_HAT_GROOVE = GroovePattern(
        name = DrumHitBank.HI_HAT.label,
        steps = List(16) { step ->
            when {
                step % 8 == 6 -> listOf(6)
                step % 8 == 0 -> listOf(11)
                step % 2 == 0 -> listOf(0)
                else -> emptyList()
            }
        }
    )

    // Standard 16-pad drum/engine layout:
    // 0: Sub/Kick1, 1: Slide/Kick2, 2: Kick/Snare, 3: Clap/Snare,
    // 4: Closed Hat, 5: Pedal Hat, 6: Open Hat, 7: Rimshot,
    // 8: Low Perc/Tom, 9: High Perc/Tom, 10: Wood/Zap, 11: Bell/Cowbell,
    // 12: Ghost Snare, 13: Woodblock/Shaker, 14: Perc/Tom/Zap, 15: Cymbal/Crash/Bell

    private val HOODTRAP_JERSEY_GROOVE = GroovePattern(
        name = "HOODTRAP / JERSEY",
        swingPercent = 50,
        steps = listOf(
            listOf(2, 4, 15),   // 1 Kick + Hat + Crash
            emptyList(),        // 2
            listOf(4),          // 3 Hat
            emptyList(),        // 4
            listOf(2, 3, 4),    // 5 Kick + Snare/Clap + Hat
            emptyList(),        // 6
            listOf(4, 7),       // 7 Hat + Woody Rim
            listOf(12),         // 8 Ghost Snare
            listOf(2, 4),       // 9 Kick + Hat
            emptyList(),        // 10
            listOf(4),          // 11 Hat
            listOf(2),          // 12 Jersey triplet kick
            listOf(3, 4),       // 13 Snare/Clap + Hat
            listOf(6),          // 14 Open Hat
            listOf(2, 7),       // 15 Jersey triplet kick + Rim
            listOf(4, 11)       // 16 Hat + Tri Bell
        )
    )

    private val UK_DRILL_GROOVE = GroovePattern(
        name = "UK DRILL",
        swingPercent = 50,
        steps = listOf(
            listOf(2, 4, 15),   // 1 Kick + 3-3-2 Hat + Crash
            emptyList(),        // 2
            emptyList(),        // 3
            listOf(4, 7),       // 4 3-3-2 Hat + Counter Rim
            emptyList(),        // 5
            emptyList(),        // 6
            listOf(3, 4),       // 7 Drill syncopated snare + Hat
            emptyList(),        // 8
            listOf(4),          // 9 Hat
            emptyList(),        // 10
            listOf(2, 11),      // 11 Drill Kick + Bell
            listOf(4, 7),       // 12 3-3-2 Hat + Counter Rim
            emptyList(),        // 13
            listOf(6),          // 14 Open Hat
            listOf(3, 4),       // 15 Drill syncopated snare + Hat
            listOf(12)          // 16 Ghost turnaround
        )
    )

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

    private val HARDGROOVE = GroovePattern("HARDGROOVE", 54, listOf(
        listOf(2, 4), listOf(9), listOf(6), listOf(5, 10),
        listOf(2, 3), listOf(5), listOf(6, 9), listOf(7),
        listOf(2, 4), listOf(10), listOf(6), listOf(5, 9),
        listOf(2, 8), listOf(12), listOf(6, 10), listOf(5)
    ))

    private val BREAKS_GROOVE = GroovePattern("BREAKS", 54, listOf(
        listOf(2, 4, 15), emptyList(), listOf(4), listOf(2),
        listOf(3, 4), emptyList(), listOf(6), listOf(12),
        listOf(4), listOf(2), listOf(2, 4), emptyList(),
        listOf(3, 4), listOf(12), listOf(6), listOf(7)
    ))

    private val SOUL_GROOVE = GroovePattern("NEO SOUL", 61, listOf(
        listOf(2, 4), emptyList(), listOf(4), listOf(5),
        listOf(3, 4), emptyList(), listOf(4), listOf(2),
        listOf(4), listOf(7), listOf(2, 6), emptyList(),
        listOf(3, 4), emptyList(), listOf(4), listOf(5)
    ))

    // The FM kit's log drum pair occupies slots 8 and 9.
    private val LOG_GROOVE = GroovePattern("AMAPIANO", 56, listOf(
        listOf(2, 13), listOf(4), listOf(6), listOf(8, 13),
        listOf(2, 7), listOf(13), listOf(6), listOf(9),
        listOf(2, 13), listOf(8), listOf(6, 13), listOf(4),
        listOf(2, 7), listOf(9, 13), listOf(6), listOf(8)
    ))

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

    private val REGGAE_DUB_GROOVE = GroovePattern(
        name = "REGGAE DUB",
        swingPercent = 56,
        steps = listOf(
            listOf(4, 13, 15),  // 1 (Hat + Shaker + Crash)
            listOf(4),          // 2
            listOf(4, 7),       // 3 (Rim)
            listOf(13),         // 4
            listOf(2, 3, 4, 7), // 5 (One-drop Kick + Snare + Rim)
            listOf(4),          // 6
            listOf(4, 6),       // 7 (Open Hat)
            listOf(12, 13),     // 8 (Ghost Snare)
            listOf(2, 4, 14),   // 9 (Steppers Kick + Perc)
            listOf(4),          // 10
            listOf(4, 7),       // 11 (Rim)
            listOf(13),         // 12
            listOf(2, 3, 4, 7), // 13 (One-drop Kick + Snare + Rim)
            listOf(4),          // 14
            listOf(6, 14),      // 15 (Open Hat + Perc)
            listOf(7, 12)       // 16 (Rim + Ghost)
        )
    )

    private val CHIP_BREAK_GROOVE = GroovePattern(
        name = "CHIP BREAK",
        swingPercent = 53,
        steps = listOf(
            listOf(0, 4, 15),   // 1 (Kick + Hat + Crash)
            listOf(4, 13),      // 2
            listOf(1, 4),       // 3 (Syncopated Kick)
            listOf(4, 12),      // 4 (Ghost Snare)
            listOf(2, 4),       // 5 (Crack Snare)
            listOf(4),          // 6
            listOf(4, 6),       // 7 (Open Hat)
            listOf(12),         // 8 (Shuffle Ghost)
            listOf(4, 10),      // 9 (Perc)
            listOf(12, 13),     // 10 (Amen Ghost)
            listOf(0, 4),       // 11 (Kick)
            listOf(4),          // 12
            listOf(2, 4, 7),    // 13 (Snare + Rim)
            listOf(4, 13),      // 14
            listOf(1, 6),       // 15 (Kick + Open Hat)
            listOf(12, 14)      // 16 (Turnaround)
        )
    )

    private val ELECTRO_FUNK_GROOVE = GroovePattern(
        name = "ELECTRO",
        swingPercent = 52,
        steps = listOf(
            listOf(2, 4, 15),   // 1 (Kick + Hat + Crash)
            listOf(4),          // 2
            listOf(4, 6),       // 3 (Open Hat)
            listOf(2, 13),      // 4 (Syncopated Kick)
            listOf(3, 4, 12),   // 5 (Snare + Hat + Accent)
            listOf(4, 14),      // 6 (Cowbell/Perc)
            listOf(2, 4),       // 7 (Syncopated Kick)
            listOf(4, 12),      // 8 (Ghost Snare)
            listOf(4, 14),      // 9
            listOf(4, 13),      // 10
            listOf(2, 4, 6),    // 11 (Syncopated Kick + Open Hat)
            listOf(4),          // 12
            listOf(3, 4, 12),   // 13 (Snare + Hat + Accent)
            listOf(4, 14),      // 14
            listOf(2, 4, 10),   // 15 (Kick + Tom)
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

    private val SDSV_GROOVE = GroovePattern("SIMMONS SDS-V", 50, listOf(
        listOf(2, 4, 15),   // 1 Hex Bass Drum + Closed Hat + Crash
        listOf(5),          // 2 Tight Hat
        listOf(4),          // 3 Closed Hat
        listOf(5, 7),       // 4 Tight Hat + Rim Clack
        listOf(2, 3, 4),    // 5 Hex Bass Drum + Hex Snare + Closed Hat
        listOf(5),          // 6 Tight Hat
        listOf(6),          // 7 Open Hat
        listOf(5, 1),       // 8 Tight Hat + Laser Zap
        listOf(2, 4),       // 9 Hex Bass Drum + Closed Hat
        listOf(5),          // 10 Tight Hat
        listOf(2, 4),       // 11 Syncopated Kick + Closed Hat
        listOf(5, 8),       // 12 Tight Hat + Hex Clap
        listOf(3, 10),      // 13 Hex Snare + High Tom (220 Hz)
        listOf(13),         // 14 Mid Tom (165 Hz)
        listOf(9),          // 15 Low Tom (110 Hz)
        listOf(14, 6)       // 16 Floor Tom (73.4 Hz) + Open Hat
    ))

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

    private val SHATTA_GROOVE = GroovePattern("SHATTA", 50, listOf(
        listOf(0, 4), emptyList(), listOf(7), listOf(3),
        listOf(4), emptyList(), listOf(0, 3), listOf(13),
        listOf(4), listOf(0), emptyList(), listOf(3, 7),
        listOf(4), emptyList(), listOf(0, 3), listOf(13)
    ))
    private val SHATTA_BASS_GROOVE = GroovePattern("SHATTA BASS", 50, listOf(
        listOf(0), emptyList(), emptyList(), listOf(1),
        emptyList(), emptyList(), listOf(0), emptyList(),
        emptyList(), listOf(0), emptyList(), listOf(1),
        emptyList(), emptyList(), listOf(0), emptyList()
    ))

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

    private val SUB808_DRILL_GROOVE = GroovePattern(
        name = "808 DRILL",
        swingPercent = 50,
        steps = listOf(
            listOf(0),          // 1 Root
            emptyList(),        // 2
            emptyList(),        // 3
            listOf(1),          // 4 Alt clipped root
            emptyList(),        // 5
            emptyList(),        // 6
            listOf(12),         // 7 Slide 5th>Root
            emptyList(),        // 8
            emptyList(),        // 9
            emptyList(),        // 10
            listOf(0),          // 11 Root
            emptyList(),        // 12
            emptyList(),        // 13
            listOf(13),         // 14 Drop Oct>Root
            listOf(15),         // 15 Slide b2>Root
            emptyList()         // 16
        )
    )

    private val SUB808_MIAMI_GROOVE = GroovePattern(
        name = "808 MIAMI",
        swingPercent = 52,
        steps = listOf(
            listOf(0),          // 1 Root boom
            emptyList(),        // 2
            emptyList(),        // 3
            listOf(1),          // 4 Staccato alt root
            emptyList(),        // 5
            emptyList(),        // 6
            listOf(0),          // 7 Root boom
            emptyList(),        // 8
            emptyList(),        // 9
            emptyList(),        // 10
            listOf(5),          // 11 5th bounce
            emptyList(),        // 12
            listOf(8),          // 13 Octave root
            emptyList(),        // 14
            listOf(13),         // 15 Drop Oct>Root
            emptyList()         // 16
        )
    )

    private val SUB808_LOG_GROOVE = GroovePattern(
        name = "808 LOG",
        swingPercent = 56,
        steps = listOf(
            listOf(0),          // 1 Log root
            emptyList(),        // 2
            emptyList(),        // 3
            listOf(1),          // 4 Double-knock pocket
            emptyList(),        // 5
            emptyList(),        // 6
            listOf(4),          // 7 4th
            emptyList(),        // 8
            listOf(8),          // 9 Octave root
            listOf(11),         // 10 Ghost 5th
            listOf(9),          // 11 Color tone
            emptyList(),        // 12
            listOf(12),         // 13 Slide 5th>Root
            emptyList(),        // 14
            listOf(0),          // 15 Root
            emptyList()         // 16
        )
    )

    private val SUB808_ACID_GROOVE = GroovePattern(
        name = "808 ACID",
        swingPercent = 50,
        steps = listOf(
            listOf(0),          // 1 Root
            listOf(1),          // 2 Accented root
            emptyList(),        // 3
            listOf(2),          // 4 2nd
            listOf(12),         // 5 Slide 5th>Root
            emptyList(),        // 6
            listOf(5),          // 7 5th
            listOf(1),          // 8 Accented root
            listOf(8),          // 9 Octave root
            emptyList(),        // 10
            listOf(0),          // 11 Root
            listOf(14),         // 12 Rise Root>Oct
            listOf(1),          // 13 Accented root
            emptyList(),        // 14
            listOf(5),          // 15 5th
            listOf(12)          // 16 Slide 5th>Root
        )
    )

    private val SUB808_DUB_GROOVE = GroovePattern(
        name = "808 DUB",
        swingPercent = 55,
        steps = listOf(
            listOf(0),          // 1 Heavy root
            emptyList(),        // 2
            emptyList(),        // 3
            emptyList(),        // 4
            listOf(1),          // 5 Alt root
            emptyList(),        // 6
            listOf(5),          // 7 5th
            emptyList(),        // 8
            listOf(4),          // 9 4th
            emptyList(),        // 10
            emptyList(),        // 11
            listOf(0),          // 12 Heavy root
            emptyList(),        // 13
            emptyList(),        // 14
            listOf(13),         // 15 Drop Oct>Root
            emptyList()         // 16
        )
    )

    private fun vibraphoneGroove(notes: List<Int?>, rootNote: Int): GroovePattern {
        val pads = notes.take(16).mapIndexedNotNull { index, note -> note?.let { index to it } }
        val byPitchClass = pads.groupBy { (_, midi) -> Math.floorMod(midi, 12) }
        fun voicing(root: Int, vararg intervals: Int): List<Int> {
            val anchor = byPitchClass[Math.floorMod(root, 12)]?.minOf { it.second } ?: return emptyList()
            return intervals.asIterable().mapNotNull { interval ->
                val target = anchor + interval
                byPitchClass[Math.floorMod(target, 12)]
                    ?.minByOrNull { (_, midi) -> kotlin.math.abs(midi - target) }
                    ?.first
            }
        }
        fun triad(root: Int, preferMajor: Boolean = false): List<Int> {
            val minor = voicing(root, 0, 3, 7)
            val major = voicing(root, 0, 4, 7)
            return if (major.size > minor.size || preferMajor && major.size == minor.size) major else minor
        }

        val tonic = triad(rootNote).ifEmpty { pads.firstOrNull()?.let { listOf(it.first) }.orEmpty() }
        val upper = (listOf(5, 2, 7, 0) + (0..11)).distinct().firstNotNullOfOrNull { offset ->
            voicing(rootNote + offset, 0, 3, 7, 10).takeIf { it.size == 4 }
        } ?: triad(rootNote + 5).ifEmpty { tonic }
        val dominant = triad(rootNote + 7, preferMajor = true).ifEmpty { tonic }
        return GroovePattern("VIBES CHORD", 56, List(16) { step ->
            when (step) {
                0 -> tonic
                3 -> listOf(9).filter { notes.getOrNull(it) != null }
                6 -> upper
                9 -> listOf(11).filter { notes.getOrNull(it) != null }
                12 -> dominant
                else -> emptyList()
            }
        })
    }

    private val MUSIC_BOX_GROOVE = GroovePattern(
        name = "MUSIC BOX",
        swingPercent = 50,
        steps = listOf(
            listOf(0),          // 1 Low cylinder root
            listOf(4),          // 2 5th
            listOf(7),          // 3 Octave
            listOf(11),         // 4 Upper 5th
            listOf(9),          // 5 Upper 3rd
            listOf(7),          // 6 Octave
            listOf(2),          // 7 3rd
            listOf(4),          // 8 5th
            listOf(7),          // 9 Octave
            listOf(12),         // 10 High root
            listOf(9),          // 11 Upper 3rd
            listOf(7),          // 12 Octave
            listOf(4),          // 13 5th
            listOf(2),          // 14 3rd
            listOf(0),          // 15 Root
            emptyList()         // 16 Breathe
        )
    )

    private val KALIMBA_GROOVE = GroovePattern(
        name = "KALIMBA PLUCK",
        swingPercent = 54,
        steps = listOf(
            listOf(0),          // 1 Low root thumb pluck
            listOf(4),          // 2 5th
            listOf(7),          // 3 Octave
            emptyList(),        // 4
            listOf(2),          // 5 3rd
            listOf(7),          // 6 Octave
            listOf(9),          // 7 Upper 3rd
            emptyList(),        // 8
            listOf(4),          // 9 5th
            listOf(11),         // 10 Upper 5th
            listOf(7),          // 11 Octave
            emptyList(),        // 12
            listOf(5),          // 13 6th
            listOf(9),          // 14 Upper 3rd
            listOf(4),          // 15 5th
            emptyList()         // 16 Breathe
        )
    )

    private val CELESTA_ARPEGGIO_GROOVE = GroovePattern(
        name = "CELESTA ARP",
        swingPercent = 50,
        steps = listOf(
            listOf(0),          // 1 Root low chime (8th-note spacing lets bell tail bloom)
            emptyList(),        // 2
            listOf(4),          // 3 5th
            emptyList(),        // 4
            listOf(7),          // 5 Octave
            emptyList(),        // 6
            listOf(9),          // 7 Upper 3rd
            emptyList(),        // 8
            listOf(11),         // 9 Upper 5th
            emptyList(),        // 10
            listOf(9),          // 11 Upper 3rd
            emptyList(),        // 12
            listOf(7),          // 13 Octave
            emptyList(),        // 14
            listOf(4),          // 15 5th
            emptyList()         // 16 Breathe
        )
    )

    // Original 16-step auditions. Leave space for the low bars to ring.
    private val HANDPAN_GROOVE = GroovePattern(
        name = "HANDPAN",
        swingPercent = 54,
        steps = listOf(
            listOf(0), emptyList(), listOf(4), emptyList(),
            listOf(2), emptyList(), listOf(5), listOf(7),
            listOf(0), listOf(3), emptyList(), listOf(6),
            listOf(1), emptyList(), listOf(4), emptyList()
        )
    )

    private val MALLET_BASS_GROOVE = GroovePattern("BASS MARIMBA", 54, listOf(
        listOf(0), emptyList(), emptyList(), listOf(4),
        emptyList(), emptyList(), listOf(2), emptyList(),
        listOf(0), emptyList(), listOf(5), emptyList(),
        emptyList(), listOf(3), emptyList(), listOf(1)
    ))
    private val MALLET_RAG_GROOVE = GroovePattern("RAGTIME XYLO", 56, listOf(
        listOf(0), emptyList(), listOf(7, 9), listOf(11),
        listOf(4), listOf(10), emptyList(), listOf(7, 9),
        listOf(2), emptyList(), listOf(6, 8), listOf(10),
        listOf(4), listOf(8), emptyList(), listOf(7)
    ))
    private val MALLET_GYIL_GROOVE = GroovePattern("GYIL RESPONSE", 53, listOf(
        listOf(0), emptyList(), listOf(6), listOf(2),
        emptyList(), listOf(8), listOf(0), emptyList(),
        listOf(5), listOf(3), emptyList(), listOf(7),
        listOf(1), emptyList(), listOf(6), emptyList()
    ))
    private val MALLET_CHOPI_GROOVE = GroovePattern("TIMBILA", 50, listOf(
        listOf(1, 8), listOf(5), emptyList(), listOf(10),
        listOf(3), listOf(7), listOf(1), listOf(12),
        listOf(2, 9), emptyList(), listOf(6), listOf(11),
        listOf(4), listOf(8), listOf(5), emptyList()
    ))

    private val MALLET_MELODY_GROOVE = GroovePattern(
        name = "MALLET MELODY",
        swingPercent = 52,
        steps = listOf(
            listOf(0),          // 1 Root low bar
            emptyList(),        // 2
            listOf(2),          // 3 3rd
            emptyList(),        // 4
            listOf(4),          // 5 5th
            emptyList(),        // 6
            listOf(7),          // 7 Octave
            listOf(5),          // 8 Step back
            listOf(3),          // 9 4th
            emptyList(),        // 10
            listOf(7),          // 11 Octave
            emptyList(),        // 12
            listOf(9),          // 13 Upper 3rd
            emptyList(),        // 14
            listOf(11),         // 15 Upper 5th
            listOf(7)           // 16 Resolve
        )
    )

    private val MALLET_ROLL_GROOVE = GroovePattern(
        name = "MALLET ROLLS",
        swingPercent = 50,
        steps = listOf(
            listOf(0),          // 1 Low roll (quarter-note space so 4-stroke roll breathes)
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(4),          // 5 Mid roll
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(7),          // 9 Octave roll
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(11),         // 13 Upper roll
            emptyList(),
            emptyList(),
            emptyList()
        )
    )

    private val MALLET_AFRO_BALAFON_GROOVE = GroovePattern(
        name = "AFRO BALAFON",
        swingPercent = 56,
        steps = listOf(
            listOf(0),          // 1 Low single
            emptyList(),
            listOf(10),         // 3 Dead-stroke pluck
            listOf(2),          // 4 Low-mid single
            emptyList(),
            listOf(4),          // 6 Mid single
            listOf(11),         // 7 Dead-stroke pluck
            emptyList(),
            listOf(1),          // 9 Low single
            emptyList(),
            listOf(12),         // 11 Dead-stroke pluck
            listOf(5),          // 12 Mid single
            listOf(13),         // 13 Roll accent (4-step clearance)
            emptyList(),
            emptyList(),
            emptyList()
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
        GroovePreset.SHATTA -> SHATTA_GROOVE
        GroovePreset.LEWOZ -> CaribbeanGrooves.pattern("LEWOZ")
        GroovePreset.TOUMBLACK -> CaribbeanGrooves.pattern("TOUMBLACK")
        GroovePreset.KALADJA -> CaribbeanGrooves.pattern("KALADJA")
        GroovePreset.GRAJ -> CaribbeanGrooves.pattern("GRAJ")
        GroovePreset.WOULE -> CaribbeanGrooves.pattern("WOULE")
        GroovePreset.MENDE -> CaribbeanGrooves.pattern("MENDE")
        GroovePreset.PADJANBEL -> CaribbeanGrooves.pattern("PADJANBEL")
        GroovePreset.BELE_DOU -> CaribbeanGrooves.pattern("BELE_DOU")
        GroovePreset.BELE_PIK -> CaribbeanGrooves.pattern("BELE_PIK")
        GroovePreset.BELE_DOU_VAR -> CaribbeanGrooves.pattern("BELE_DOU_VAR")
        GroovePreset.LEWOZ_VAR -> CaribbeanGrooves.pattern("LEWOZ_VAR")
        GroovePreset.SHATTA_VAR -> SHATTA_GROOVE.copy(name = "SHATTA VAR", steps = SHATTA_GROOVE.steps.mapIndexed { i, pads -> if (i == 15) listOf(3, 13) else if (i == 10) listOf(0) else pads })
    }

    /**
     * Exports a 1-bar 16-step [GroovePattern] as a Standard MIDI File (Format 0, 480 PPQ)
     * with SP-404MKII pad note mapping (Pad 01..16 -> MIDI Note 36..51) and swing timing.
     */
    fun exportPatternToMidi(
        pattern: GroovePattern,
        bpm: Int,
        swingOverride: Int? = null,
        kit: List<KitPad>? = null
    ): ByteArray {
        val ppq = 480
        val stepTicks = ppq / 4 // 120 ticks per 16th note
        val clampedBpm = GrooveTempo.clamp(bpm)
        val usPerQuarter = 60_000_000 / clampedBpm
        val swingPct = (swingOverride ?: pattern.swingPercent).coerceIn(50, 68)
        val swingOffset = kotlin.math.round((swingPct - 50) / 100.0 * stepTicks).toInt()

        data class MidiEvent(val tick: Int, val status: Int, val data1: Int, val data2: Int)
        val events = mutableListOf<MidiEvent>()
        val padsByIndex = kit?.associateBy { it.padIndex }
        fun selectHits(indices: List<Int>): List<Int> {
            val byIndex = padsByIndex ?: return indices
            val playable = indices.mapNotNull { byIndex[it] }.filter { it.pcm.isNotEmpty() }
            val winners = playable.filter { it.muteGroup > 0 }
                .groupBy { it.muteGroup }
                .mapValues { (_, group) -> group.maxWith(compareBy(KitPad::hatPriority, KitPad::padIndex)).padIndex }
            return playable.filter { it.muteGroup <= 0 || winners[it.muteGroup] == it.padIndex }.map { it.padIndex }
        }

        if (CaribbeanGrooves.isCaribbean(pattern)) {
            val hits = CaribbeanGrooves.performance(pattern).groupBy { it.tick }.values.flatMap { atTick ->
                val survivingPads = selectHits(atTick.map { it.pad }).toSet()
                atTick.filter { it.pad in survivingPads }
            }
            for ((index, hit) in hits.withIndex()) {
                val next = hits.drop(index + 1).firstOrNull { it.pad == hit.pad }?.tick ?: 1920
                val end = minOf(hit.tick + 60, next)
                if (end <= hit.tick) continue
                events.add(MidiEvent(hit.tick, 0x90, 36 + hit.pad, hit.velocity))
                events.add(MidiEvent(end, 0x80, 36 + hit.pad, 0))
            }
        } else for (step in 0 until 16) {
            val baseTick = step * stepTicks + if (step % 2 == 1) swingOffset else 0
            val pads = pattern.steps.getOrElse(step) { emptyList() }.filter { it in 0..15 }.distinct()
            for (padIdx in selectHits(pads)) {
                val note = 36 + padIdx
                val vel = if (step % 4 == 0) 122 else 104
                events.add(MidiEvent(baseTick, 0x90, note, vel))
                events.add(MidiEvent(baseTick + 60, 0x80, note, 0))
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
            if (CaribbeanGrooves.isCaribbean(pattern)) appendLine("MIDI: expressive timing and velocity; native preview uses the selected subdivision grid; swing override not applied to Caribbean export.")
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

    /** Remaps standard `[OLD]` pad triggers to match each vintage machine's actual pad layout & empty slots. */
    fun remapForVintageMachine(mapped: GroovePattern, vintageDrumGenre: VintageDrumGenre): GroovePattern {
        if (vintageDrumGenre.machineGroup in setOf(
                VintageMachineGroup.DMX_SYNTH, VintageMachineGroup.LM2_SYNTH, VintageMachineGroup.TR505_SYNTH
            ) || vintageDrumGenre == VintageDrumGenre.TR626_SYNTH_LATIN
        ) {
            return mapped.copy(steps = mapped.steps.map { step ->
                step.map { pad -> if (pad == 1) 0 else pad }.distinct()
            })
        }
        if (vintageDrumGenre == VintageDrumGenre.TR606_SYNTH) {
            return mapped.copy(steps = mapped.steps.map { step ->
                step.map { pad ->
                    when (pad) {
                        12 -> 7 // 606 SD SHT instead of BD DEEP
                        13 -> 5 // 606 CHH ACC instead of OHH SHT
                        else -> pad
                    }
                }.distinct()
            })
        }
        if (vintageDrumGenre.machineGroup == VintageMachineGroup.DRUMULATOR_SYNTH) {
            return mapped.copy(steps = mapped.steps.map { step ->
                step.mapNotNull { pad ->
                    when (vintageDrumGenre) {
                        VintageDrumGenre.DRUMULATOR_SYNTH_STOCK -> when (pad) {
                            12 -> 2
                            15 -> null
                            else -> pad
                        }
                        VintageDrumGenre.DRUMULATOR_SYNTH_ROCK -> when (pad) {
                            12 -> 5
                            13 -> 7
                            else -> pad
                        }
                        VintageDrumGenre.DRUMULATOR_SYNTH_JAZZ -> when (pad) {
                            12 -> 7
                            13 -> null
                            14 -> 12
                            else -> pad
                        }
                        VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC1 -> when (pad) {
                            7 -> 5
                            15 -> 13
                            else -> pad
                        }
                        VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC2 -> if (pad == 13) 11 else pad
                        VintageDrumGenre.DRUMULATOR_SYNTH_ALTERNATIVE -> when (pad) {
                            12 -> 2
                            13 -> 11
                            else -> pad
                        }
                        else -> pad
                    }
                }.distinct()
            })
        }
        return mapped
    }

    /** Stock grooves use the VA role layout. Edited grids retain literal pad assignments. */
    fun forEngineLayout(pattern: GroovePattern, activeTab: Int): GroovePattern {
        if (pattern.name.startsWith("SHATTA") && activeTab == 1) return SHATTA_BASS_GROOVE
        if (CaribbeanGrooves.isCaribbean(pattern) && !pattern.name.startsWith("SHATTA")) return pattern
        if (activeTab == 1 && pattern.name.startsWith("808 ")) return pattern
        if (activeTab == 4 && pattern == CHIP_BREAK_GROOVE) return pattern
        if (pattern == SUB808_MELODIC_GROOVE || pattern == CHORD_CHOP_GROOVE) return pattern
        val roles = when (activeTab) {
            // [HYB]: 10 Ghost Snare, 12 Shaker, 13 Perc Hit
            3 -> intArrayOf(0, 1, 0, 2, 4, 5, 6, 7, 8, 9, 13, 11, 10, 12, 14, 15)
            // VA: 0 bass, 1 slide, 2 kick, 3 snare. Other drum engines (+ [OLD]): 0 kick, 1 alt kick, 2 snare, 3 clap.
            2, 4, 5, 7, 12, VintageDrumSynth.TAB -> intArrayOf(0, 1, 0, 2, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15)
            // [AFR]: 0 Dunun bass, 8 Log Drum, 5 Djembe Slap, 12..13 Shekere Hats, 10 Bell, 4 Djembe Tone
            17 -> intArrayOf(0, 8, 0, 5, 12, 10, 13, 4, 1, 2, 6, 7, 9, 11, 14, 15)
            // [ASI]: 0 Odaiko Boom, 15 Dora Gong, 2 Shime-Daiko, 6..7 Chappa Hats, 3 Rim Kaka, 5 Mokugyo
            18 -> intArrayOf(0, 15, 0, 2, 6, 3, 7, 5, 1, 4, 8, 9, 10, 11, 12, 13)
            // [PADS]: collector holds heterogeneous pads in literal slots 0..15
            20 -> return pattern
            else -> return pattern
        }
        return pattern.copy(steps = pattern.steps.map { step -> step.filter { it in 0..15 }.map { roles[it] }.distinct() })
    }

    fun patternForTab(
        activeTab: Int,
        drumGenre: KitFlavor,
        fmGenre: FmDrumGenre,
        modalGenre: ModalDrumGenre,
        chipGenre: ChipDrumGenre,
        additiveGenre: AdditiveDrumGenre,
        percGenre: HandPercGenre = HandPercGenre.ANY,
        membraneGenre: MembraneDrumGenre = MembraneDrumGenre.ANY,
        africanPercGenre: AfricanPercGenre = AfricanPercGenre.ANY,
        asianPercGenre: AsianPercGenre = AsianPercGenre.ANY,
        sub808Genre: Sub808Genre = Sub808Genre.ANY,
        malletGenre: MalletGenre = MalletGenre.ANY,
        malletNotes: List<Int?>? = null,
        malletRootNote: Int = 60,
        vintageDrumGenre: VintageDrumGenre = VintageDrumGenre.DMX_SYNTH,
        hybridGenre: HybridDrumGenre? = null
    ): GroovePattern {
        if (activeTab == DrumHitBank.BASS_DRUM.tab) return BASS_DRUM_GROOVE
        if (activeTab == DrumHitBank.SNARE_DRUM.tab) return SNARE_DRUM_GROOVE
        if (activeTab == DrumHitBank.COWBELL.tab) return COWBELL_GROOVE
        if (activeTab == DrumHitBank.HI_HAT.tab) return HI_HAT_GROOVE
        if (activeTab == DrumHitBank.HANDCLAP.tab) return HANDCLAP_GROOVE
        if (activeTab == 1) return when (sub808Genre) {
            Sub808Genre.SHATTA -> SHATTA_BASS_GROOVE
            Sub808Genre.BELE, Sub808Genre.GWO_KA -> {
                val source = CaribbeanGrooves.pattern(if (sub808Genre == Sub808Genre.BELE) "BELE_DOU" else "LEWOZ")
                source.copy(name = source.name + " BASS", steps = source.steps.map { pads ->
                    when { 0 in pads -> listOf(0); 1 in pads -> listOf(1); else -> emptyList() }
                })
            }
            Sub808Genre.TRAP_DRILL, Sub808Genre.PHONK_DRIFT -> SUB808_DRILL_GROOVE
            Sub808Genre.MIAMI_BASS, Sub808Genre.ELECTRO_808, Sub808Genre.BAILE_FUNK, Sub808Genre.JERSEY_CLUB -> SUB808_MIAMI_GROOVE
            Sub808Genre.AMAPIANO_LOG, Sub808Genre.AFROBEATS, Sub808Genre.DONK_BOUNCE -> SUB808_LOG_GROOVE
            Sub808Genre.ACID_303, Sub808Genre.DETROIT_REESE, Sub808Genre.TECHNO_RUMBLE, Sub808Genre.DNB_ROLLER -> SUB808_ACID_GROOVE
            Sub808Genre.DUB_REGGAE, Sub808Genre.DANCEHALL_90S -> SUB808_DUB_GROOVE
            else -> SUB808_MELODIC_GROOVE
        }
        if (activeTab == MalletBarSynth.TAB) return when (malletGenre) {
            MalletGenre.MARIMBA_ROLLS, MalletGenre.ORCHESTRAL_XYLO_ROLLS -> MALLET_ROLL_GROOVE
            MalletGenre.BASS_MARIMBA -> MALLET_BASS_GROOVE
            MalletGenre.JAZZ_RAGTIME_XYLO -> MALLET_RAG_GROOVE
            MalletGenre.GHANAIAN_GYIL -> MALLET_GYIL_GROOVE
            MalletGenre.CHOPI_TIMBILA -> MALLET_CHOPI_GROOVE
            MalletGenre.AFRO_GROOVE_BALAFON -> MALLET_AFRO_BALAFON_GROOVE
            MalletGenre.CEL_CONCERT, MalletGenre.CEL_SOFT, MalletGenre.CEL_BRIGHT,
            MalletGenre.CEL_DREAMY, MalletGenre.CEL_VINTAGE -> CELESTA_ARPEGGIO_GROOVE
            MalletGenre.KAL_CLASSIC, MalletGenre.KAL_WARM, MalletGenre.KAL_BRIGHT,
            MalletGenre.KAL_DEEP, MalletGenre.KAL_MBIRA -> KALIMBA_GROOVE
            MalletGenre.MUB_CLASSIC, MalletGenre.MUB_ANTIQUE, MalletGenre.MUB_CRYSTAL,
            MalletGenre.MUB_DARK, MalletGenre.MUB_BROKEN -> MUSIC_BOX_GROOVE
            MalletGenre.VIB_CONCERT, MalletGenre.VIB_JAZZ, MalletGenre.VIB_SOUL,
            MalletGenre.VIB_MOTOR_OFF, MalletGenre.VIB_DARK -> vibraphoneGroove(
                malletNotes ?: MusicalScale.NATURAL_MINOR.generateNotes(malletRootNote),
                malletRootNote
            )
            MalletGenre.HNP_KURD, MalletGenre.HNP_CELTIC, MalletGenre.HNP_DEEP,
            MalletGenre.HNP_MUTED, MalletGenre.HNP_AMBIENT -> HANDPAN_GROOVE
            else -> MALLET_MELODY_GROOVE
        }
        if (activeTab == VintageDrumSynth.TAB) {
            val baseOld = when (vintageDrumGenre) {
                VintageDrumGenre.TR727_SYNTH,
                VintageDrumGenre.TR626_SYNTH_LATIN,
                VintageDrumGenre.RX5_SYNTH_C -> AFRO_DEMBOW_GROOVE.copy(name = "OLD ${vintageDrumGenre.shortLabel}")
                VintageDrumGenre.TR606_SYNTH,
                VintageDrumGenre.TR707_SYNTH,
                VintageDrumGenre.DDD1_SYNTH,
                VintageDrumGenre.HR16_SYNTH,
                VintageDrumGenre.RX5_SYNTH_B -> FOUR_FLOOR_GROOVE.copy(name = "OLD ${vintageDrumGenre.shortLabel}")
                VintageDrumGenre.TR505_SYNTH,
                VintageDrumGenre.DRUMTRAKS_SYNTH,
                VintageDrumGenre.RX5_SYNTH -> ELECTRO_FUNK_GROOVE.copy(name = "OLD ${vintageDrumGenre.shortLabel}")
                VintageDrumGenre.SP12_SYNTH_A,
                VintageDrumGenre.SP12_SYNTH_B -> BOOM_BAP_GROOVE.copy(name = "OLD ${vintageDrumGenre.shortLabel}", swingPercent = 58)
                else -> BOOM_BAP_GROOVE.copy(name = "OLD ${vintageDrumGenre.shortLabel}", swingPercent = 54)
            }
            return remapForVintageMachine(forEngineLayout(baseOld, VintageDrumSynth.TAB), vintageDrumGenre)
        }
        if (activeTab == 4) pokeyGrooves[chipGenre]?.let { return it }

        val pattern = when (activeTab) {
            0 -> when (drumGenre.baseStyle ?: drumGenre) {
                KitFlavor.SHATTA -> SHATTA_GROOVE
                KitFlavor.BELE -> CaribbeanGrooves.pattern("BELE_DOU")
                KitFlavor.GWO_KA -> CaribbeanGrooves.pattern("LEWOZ")
                KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.WEST_COAST -> BOOM_BAP_GROOVE
                KitFlavor.DRILL_UK_SLIDE -> UK_DRILL_GROOVE
                KitFlavor.NEO_SOUL -> SOUL_GROOVE
                KitFlavor.HARDGROOVE -> HARDGROOVE
                KitFlavor.TRANCE -> FOUR_FLOOR_GROOVE.copy(name = "TRANCE", swingPercent = 50)
                KitFlavor.BREAKS -> BREAKS_GROOVE
                KitFlavor.SDSV_CLASSIC, KitFlavor.SDSV_ELECTRO, KitFlavor.SDSV_SYNTHWAVE, KitFlavor.SDSV_INDUSTRIAL -> SDSV_GROOVE
                KitFlavor.TR808_CLASSIC, KitFlavor.TR808_FACTORY, KitFlavor.TR808_SHORT,
                KitFlavor.TR909_CLASSIC, KitFlavor.TR909_FACTORY,
                KitFlavor.HOUSE_909, KitFlavor.DETROIT_TECHNO, KitFlavor.FRENCH_HOUSE, KitFlavor.HARDCORE_909, KitFlavor.TECH_HOUSE_GROOVE, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.ELECTRO_808, KitFlavor.SYNTHWAVE_80S, KitFlavor.MIAMI_BASS,
                KitFlavor.DISCO_BOOGIE, KitFlavor.INDUSTRIAL_EBM -> FOUR_FLOOR_GROOVE
                KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB -> UKG_2STEP_GROOVE
                KitFlavor.DNB_JUNGLE -> DNB_BREAK_GROOVE
                KitFlavor.DANCEHALL_90S -> DANCEHALL_90S_GROOVE
                KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS, KitFlavor.BAILE_FUNK, KitFlavor.REGGAETON, KitFlavor.DUB_REGGAE -> AFRO_DEMBOW_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            2 -> when (fmGenre) {
                FmDrumGenre.NEW_JACK_SWING -> SOUL_GROOVE.copy(name = "NEW JACK", swingPercent = 58)
                FmDrumGenre.UK_GARAGE -> UKG_2STEP_GROOVE
                FmDrumGenre.DUB_TECHNO -> FOUR_FLOOR_GROOVE
                FmDrumGenre.AMAPIANO_LOG -> LOG_GROOVE
                FmDrumGenre.LIQUID_DNB -> DNB_BREAK_GROOVE
                FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z, FmDrumGenre.FS1R_FORMANT -> BOOM_BAP_GROOVE
                FmDrumGenre.DANCEHALL_90S -> DANCEHALL_90S_GROOVE
                FmDrumGenre.WEST_COAST_FM -> AFRO_DEMBOW_GROOVE
                FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.DX_80S_ELECTRO,
                FmDrumGenre.GABBER_DIST_FM, FmDrumGenre.EFM_MINIMAL -> FOUR_FLOOR_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            3 -> when (hybridGenre) {
                HybridDrumGenre.NEO_SOUL -> SOUL_GROOVE
                HybridDrumGenre.BIG_BEAT -> BREAKS_GROOVE.copy(name = "BIG BEAT", swingPercent = 56)
                HybridDrumGenre.UK_GARAGE -> UKG_2STEP_GROOVE
                HybridDrumGenre.JUNGLE_BREAK -> DNB_BREAK_GROOVE
                HybridDrumGenre.DUB_TECHNO,
                HybridDrumGenre.INDUSTRIAL_EBM,
                HybridDrumGenre.ELECTRO_DETROIT,
                HybridDrumGenre.IDM_GLITCH -> FOUR_FLOOR_GROOVE
                HybridDrumGenre.AMAPIANO_SHATTA -> AFRO_DEMBOW_GROOVE
                HybridDrumGenre.TRAP_PHONK -> TRAP_DRILL_GROOVE
                HybridDrumGenre.HOODTRAP_JERSEY -> HOODTRAP_JERSEY_GROOVE
                HybridDrumGenre.DRILL -> UK_DRILL_GROOVE
                else -> BOOM_BAP_GROOVE
            }
            4 -> when (chipGenre.registerStyle) {
                RegisterChipStyle.ARCADE,
                RegisterChipStyle.SHMUP_OST,
                RegisterChipStyle.INDUSTRIAL_EBM -> FOUR_FLOOR_GROOVE
                RegisterChipStyle.DEMOSCENE,
                RegisterChipStyle.LSDJ_ELECTRO,
                RegisterChipStyle.ELECTRO_SYNTH,
                RegisterChipStyle.ELECTRO_FUNK -> ELECTRO_FUNK_GROOVE
                RegisterChipStyle.DANCEHALL -> DANCEHALL_90S_GROOVE
                RegisterChipStyle.BRAZIL_PHONK -> AFRO_DEMBOW_GROOVE
                RegisterChipStyle.CHIP_BREAK -> CHIP_BREAK_GROOVE
                RegisterChipStyle.BOOM_BAP -> BOOM_BAP_GROOVE
                RegisterChipStyle.TRAP -> TRAP_DRILL_GROOVE
                else -> if (chipGenre == ChipDrumGenre.SID_6581_PAL) FOUR_FLOOR_GROOVE else TRAP_DRILL_GROOVE
            }
            5 -> when (additiveGenre) {
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.DUB_CHORD_PARTIAL,
                AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.CHURCH_CARILLON,
                AdditiveDrumGenre.KAWAI_K5000, AdditiveDrumGenre.COMB_TECHNO,
                AdditiveDrumGenre.SYNCLAVIER_RESYN -> FOUR_FLOOR_GROOVE
                AdditiveDrumGenre.GAMELAN_BRONZE, AdditiveDrumGenre.HANDPAN_STEEL,
                AdditiveDrumGenre.KALIMBA_MBIRA, AdditiveDrumGenre.UDU_CLAY -> AFRO_DEMBOW_GROOVE
                AdditiveDrumGenre.ANGKLUNG_BAMBOO -> BOOM_BAP_GROOVE
                AdditiveDrumGenre.WATERPHONE -> FOUR_FLOOR_GROOVE
                AdditiveDrumGenre.VOCAL_FORMANT, AdditiveDrumGenre.KOTO_PLUCK_SPEC,
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> BOOM_BAP_GROOVE
                else -> TRAP_DRILL_GROOVE
            }
            7 -> when (percGenre) {
                HandPercGenre.SHATTA -> SHATTA_GROOVE
                HandPercGenre.BELE -> CaribbeanGrooves.pattern("BELE_DOU")
                HandPercGenre.GWO_KA -> CaribbeanGrooves.pattern("LEWOZ")
                HandPercGenre.SAMBA_BATUCADA, HandPercGenre.MERENGUE_BACHATA, HandPercGenre.SON_JAROCHO_MEX -> FOUR_FLOOR_GROOVE
                HandPercGenre.BOSSA_NOVA, HandPercGenre.AFRO_PERUVIAN, HandPercGenre.FLAMENCO_CAJON, HandPercGenre.LATIN_JAZZ_70S -> BOOM_BAP_GROOVE
                else -> AFRO_DEMBOW_GROOVE
            }
            12 -> when (membraneGenre) {
                MembraneDrumGenre.BATA_CUBANO -> return BATA_CUBANO_GROOVE
                MembraneDrumGenre.GHANA_DRUMS -> return GHANA_DRUMS_GROOVE
                MembraneDrumGenre.FORRO_ZABUMBA -> return FORRO_ZABUMBA_GROOVE
                MembraneDrumGenre.PERSIAN_TOMBAK -> return PERSIAN_TOMBAK_GROOVE
                MembraneDrumGenre.INDUSTRIAL_MEM, MembraneDrumGenre.MARCHING_CORPS,
                MembraneDrumGenre.ROTO_OCTOBAN -> FOUR_FLOOR_GROOVE
                MembraneDrumGenre.FRAME_BODHRAN, MembraneDrumGenre.TABLA_DOHOL, MembraneDrumGenre.BRAZIL_BATUCADA,
                MembraneDrumGenre.AFRO_DJEMBE_MEM, MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> AFRO_DEMBOW_GROOVE
                MembraneDrumGenre.DUB_NYABINGHI_MEM -> DANCEHALL_90S_GROOVE
                else -> BOOM_BAP_GROOVE
            }
            17 -> when (africanPercGenre) {
                AfricanPercGenre.SHATTA -> SHATTA_GROOVE
                AfricanPercGenre.BELE -> CaribbeanGrooves.pattern("BELE_DOU")
                AfricanPercGenre.GWO_KA -> CaribbeanGrooves.pattern("LEWOZ")
                AfricanPercGenre.NYABINGHI_ROOTS -> DANCEHALL_90S_GROOVE
                AfricanPercGenre.AMAPIANO_LOG, AfricanPercGenre.AFRO_HOUSE_TRIBAL, AfricanPercGenre.SOUTH_AFRICA_GQOM -> AFRO_DEMBOW_GROOVE.copy(name = "AMAPIANO", swingPercent = 56)
                AfricanPercGenre.GNAGA_MOROCCAN, AfricanPercGenre.DESERT_TUAREG_TINDE -> BOOM_BAP_GROOVE
                else -> AFRO_DEMBOW_GROOVE
            }
            18 -> when (asianPercGenre) {
                AsianPercGenre.KERALA_CHENDA -> return KERALA_CHENDA_GROOVE
                AsianPercGenre.BIANZHONG_COURT -> return BIANZHONG_COURT_GROOVE
                AsianPercGenre.TAIKO_MATSURI, AsianPercGenre.KOREAN_SAMULNORI, AsianPercGenre.OKINAWA_EISA, AsianPercGenre.BHANGRA_DHOL_PUNJAB -> FOUR_FLOOR_GROOVE
                AsianPercGenre.JAVANESE_GAMELAN, AsianPercGenre.ZEN_TEMPLE, AsianPercGenre.TIBETAN_SINGING, AsianPercGenre.VIETNAMESE_DAN_DA,
                AsianPercGenre.THAI_PIPHAT, AsianPercGenre.SHAKUHACHI_LOFI_ZEN -> BOOM_BAP_GROOVE
                else -> AFRO_DEMBOW_GROOVE
            }
            20 -> TRAP_DRILL_GROOVE.copy(name = "PADS KIT")
            else -> TRAP_DRILL_GROOVE
        }
        if (activeTab == 0 && drumGenre.rhythmModel == VaRhythmModel.TR909) {
            return pattern.copy(steps = pattern.steps.map { step ->
                if (2 in step) step.filterNot { it == 0 || it == 1 } else step
            })
        }
        return forEngineLayout(pattern, activeTab)
    }
}
