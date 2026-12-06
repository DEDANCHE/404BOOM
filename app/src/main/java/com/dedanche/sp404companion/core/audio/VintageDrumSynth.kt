package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

enum class VintageMachineGroup(
    val label: String,
    val shortLabel: String
) {
    DMX("Oberheim DMX (1981)", "DMX 81"),
    LM2("LinnDrum LM-2 (1982)", "LM-2 82"),
    R100("Kawai R-100 (1986)", "R-100 86"),
    TR707("Roland TR-707 (1985)", "TR-707"),
    TR727("Roland TR-727 (1985)", "TR-727"),
    DX("Oberheim DX", "DX"),
    DRUMULATOR("E-mu Drumulator (1985)", "DRUMULATOR"),
    RX5("Yamaha RX5 (1986)", "RX5 86"),
    TR505("Roland TR-505 (1986)", "TR-505"),
    RZ1("Casio RZ-1 (1986)", "RZ-1 86"),
    DRUMTRAKS("SCI Drumtraks (1984)", "DRUMTRAKS"),
    SP12("E-mu SP-12 (1985)", "SP-12")
}

/**
 * Genre / machine bank selector for the `[OLD]` VintageDrumEngine tab inside `[ENG2]`.
 * Original kits and available Modern Mode genres are grouped by machine.
 */
enum class VintageDrumGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String,
    val suggestedBpmValue: Int,
    val isModern: Boolean,
    val styleId: Int,
    val machineGroup: VintageMachineGroup?,
    val styleLabel: String,
    val usesSampleBanks: Boolean = false
) {
    ANY("Any Vintage / Modern (Wildcard)", "ANY OLD", "Picks a classic machine or modern style on each roll", 114, false, 0, null, "Any"),
    MIXED_VINTAGE("DMX + LM-2 + R-100 Classic", "VINTAGE", "Classic all-three hardware drum machine kit", 114, false, 0, null, "Classic Mixed"),

    // Oberheim DMX (1981)
    DMX_ORIGINAL("DMX 81 — Original", "DMX 81", "Original 1981 8-bit AM6070 + CEM3320/3360 kit", 112, false, 0, VintageMachineGroup.DMX, "Original (1981)"),
    DMX_TRAP("DMX 81 — Trap", "DMX TRAP", "DMX 81 voices with Modern Trap sub + snap", 140, true, 1, VintageMachineGroup.DMX, "Trap (Sub + Snap)"),
    DMX_DRILL("DMX 81 — Drill", "DMX DRILL", "DMX 81 voices with Modern Drill punch + tight hats", 142, true, 2, VintageMachineGroup.DMX, "Drill (Punch + Tight)"),
    DMX_HOODTRAP("DMX 81 — Hoodtrap", "DMX HOOD", "DMX 81 voices with Hoodtrap hard clip + grit", 146, true, 3, VintageMachineGroup.DMX, "Hoodtrap (Hard Clip)"),
    DMX_PHONK("DMX 81 — Phonk", "DMX PHONK", "DMX 81 voices with Phonk cowbell + 9-bit crunch", 130, true, 4, VintageMachineGroup.DMX, "Phonk (Cowbell + 9-bit)"),
    DMX_BOOMBAP("DMX 81 — Boom Bap", "DMX B-BAP", "DMX 81 voices with Boom Bap 12-bit 18.5kHz dust", 92, true, 5, VintageMachineGroup.DMX, "Boom Bap (12-bit Dust)"),
    DMX_DANCEHALL_90S("DMX 81 — 90's Digital Dancehall", "DMX DH90", "DMX 81 voices with 90's Digital Dancehall yard punch + crack", 94, true, 6, VintageMachineGroup.DMX, "90's Digital Dancehall"),

    // LinnDrum LM-2 (1982)
    LM2_ORIGINAL("LM-2 82 — Original", "LM-2 82", "Original 1982 AM6070 + dynamic CEM3320 kit", 116, false, 0, VintageMachineGroup.LM2, "Original (1982)"),
    LM2_TRAP("LM-2 82 — Trap", "LM2 TRAP", "LM-2 82 voices with Modern Trap sub + snap", 140, true, 1, VintageMachineGroup.LM2, "Trap (Sub + Snap)"),
    LM2_DRILL("LM-2 82 — Drill", "LM2 DRILL", "LM-2 82 voices with Modern Drill punch + tight hats", 142, true, 2, VintageMachineGroup.LM2, "Drill (Punch + Tight)"),
    LM2_HOODTRAP("LM-2 82 — Hoodtrap", "LM2 HOOD", "LM-2 82 voices with Hoodtrap hard clip + grit", 146, true, 3, VintageMachineGroup.LM2, "Hoodtrap (Hard Clip)"),
    LM2_PHONK("LM-2 82 — Phonk", "LM2 PHONK", "LM-2 82 voices with Phonk cowbell + 9-bit crunch", 130, true, 4, VintageMachineGroup.LM2, "Phonk (Cowbell + 9-bit)"),
    LM2_BOOMBAP("LM-2 82 — Boom Bap", "LM2 B-BAP", "LM-2 82 voices with Boom Bap 12-bit 26kHz dust", 92, true, 5, VintageMachineGroup.LM2, "Boom Bap (12-bit 26kHz)"),
    LM2_DANCEHALL_90S("LM-2 82 — 90's Digital Dancehall", "LM2 DH90", "LM-2 82 voices with 90's Digital Dancehall yard punch + crack", 94, true, 6, VintageMachineGroup.LM2, "90's Digital Dancehall"),

    // Kawai R-100 (1986)
    R100_ORIGINAL("R-100 86 — Original", "R-100 86", "Original 1986 12-bit/32kHz + gated cavern kit", 120, false, 0, VintageMachineGroup.R100, "Original (1986)"),
    R100_TRAP("R-100 86 — Trap", "R100 TRAP", "R-100 86 voices with Modern Trap sub + snap", 140, true, 1, VintageMachineGroup.R100, "Trap (Sub + Snap)"),
    R100_DRILL("R-100 86 — Drill", "R100 DRILL", "R-100 86 voices with Modern Drill punch + tight hats", 142, true, 2, VintageMachineGroup.R100, "Drill (Punch + Tight)"),
    R100_HOODTRAP("R-100 86 — Hoodtrap", "R100 HOOD", "R-100 86 voices with Hoodtrap hard clip + grit", 146, true, 3, VintageMachineGroup.R100, "Hoodtrap (Hard Clip)"),
    R100_PHONK("R-100 86 — Phonk", "R100 PHONK", "R-100 86 voices with Phonk cowbell + 9-bit crunch", 130, true, 4, VintageMachineGroup.R100, "Phonk (Cowbell + 9-bit)"),
    R100_BOOMBAP("R-100 86 — Boom Bap", "R100 B-BAP", "R-100 86 voices with Boom Bap 12-bit 26kHz dust", 92, true, 5, VintageMachineGroup.R100, "Boom Bap (12-bit 26kHz)"),
    R100_DANCEHALL_90S("R-100 86 — 90's Digital Dancehall", "R100 DH90", "R-100 86 voices with 90's Digital Dancehall yard punch + timbale", 94, true, 6, VintageMachineGroup.R100, "90's Digital Dancehall"),

    // Roland TR-707 (1985)
    TR707_ORIGINAL("TR-707 — Original", "TR-707", "15 Roland drum voices", 120, false, 0, VintageMachineGroup.TR707, "Original (1985)"),
    TR707_TRAP("TR-707 — Trap", "707 TRAP", "TR-707 drums with Modern Trap processing", 140, true, 1, VintageMachineGroup.TR707, "Trap"),
    TR707_DRILL("TR-707 — Drill", "707 DRILL", "TR-707 drums with Modern Drill processing", 142, true, 2, VintageMachineGroup.TR707, "Drill"),
    TR707_HOODTRAP("TR-707 — Hoodtrap", "707 HOOD", "TR-707 drums with Modern Hoodtrap processing", 146, true, 3, VintageMachineGroup.TR707, "Hoodtrap"),
    TR707_PHONK("TR-707 — Phonk", "707 PHONK", "TR-707 drums with Modern Phonk processing", 130, true, 4, VintageMachineGroup.TR707, "Phonk"),
    TR707_BOOMBAP("TR-707 — Boom Bap", "707 B-BAP", "TR-707 drums with Modern Boom Bap processing", 92, true, 5, VintageMachineGroup.TR707, "Boom Bap"),
    TR707_DANCEHALL_90S("TR-707 — 90's Digital Dancehall", "707 DH90", "TR-707 drums with Modern Dancehall processing", 94, true, 6, VintageMachineGroup.TR707, "90's Digital Dancehall"),

    // Roland TR-727 (1985)
    TR727_ORIGINAL("TR-727 — Original", "TR-727", "15 Roland Latin percussion voices", 108, false, 0, VintageMachineGroup.TR727, "Original (1985)"),
    TR727_TRAP("TR-727 — Trap", "727 TRAP", "TR-727 percussion with Modern Trap processing", 140, true, 1, VintageMachineGroup.TR727, "Trap"),
    TR727_DRILL("TR-727 — Drill", "727 DRILL", "TR-727 percussion with Modern Drill processing", 142, true, 2, VintageMachineGroup.TR727, "Drill"),
    TR727_HOODTRAP("TR-727 — Hoodtrap", "727 HOOD", "TR-727 percussion with Modern Hoodtrap processing", 146, true, 3, VintageMachineGroup.TR727, "Hoodtrap"),
    TR727_PHONK("TR-727 — Phonk", "727 PHONK", "TR-727 percussion with Modern Phonk processing", 130, true, 4, VintageMachineGroup.TR727, "Phonk"),
    TR727_BOOMBAP("TR-727 — Boom Bap", "727 B-BAP", "TR-727 percussion with Modern Boom Bap processing", 92, true, 5, VintageMachineGroup.TR727, "Boom Bap"),
    TR727_DANCEHALL_90S("TR-727 — 90's Digital Dancehall", "727 DH90", "TR-727 percussion with Modern Dancehall processing", 94, true, 6, VintageMachineGroup.TR727, "90's Digital Dancehall"),

    DMX_SAMPLES("Oberheim DMX — Original", "DMX", "16 sounds from the DMX sample bank", 112, false, 0, VintageMachineGroup.DMX, "Original", true),
    DX_SAMPLES("Oberheim DX — Original", "DX", "12 sounds from the DX sample bank", 112, false, 0, VintageMachineGroup.DX, "Original", true),
    LM2_SAMPLES("LinnDrum LM-2 — Original", "LM-2 82", "16 pads from factory ROMs and LinnDrum recordings", 116, false, 0, VintageMachineGroup.LM2, "Original", true),
    DMX_SAMPLES_TRAP("DMX — Trap", "DMX TRAP", "DMX sample kit for Trap", 140, true, 1, VintageMachineGroup.DMX, "Trap", true),
    DMX_SAMPLES_DRILL("DMX — Drill", "DMX DRILL", "DMX sample kit for Drill", 142, true, 2, VintageMachineGroup.DMX, "Drill", true),
    DMX_SAMPLES_HOODTRAP("DMX — Hoodtrap", "DMX HOODTRAP", "DMX sample kit for Hoodtrap", 146, true, 3, VintageMachineGroup.DMX, "Hoodtrap", true),
    DMX_SAMPLES_PHONK("DMX — Phonk", "DMX PHONK", "DMX sample kit for Phonk", 130, true, 4, VintageMachineGroup.DMX, "Phonk", true),
    DMX_SAMPLES_BOOMBAP("DMX — Boom Bap", "DMX BOOM BAP", "DMX sample kit for Boom Bap", 92, true, 5, VintageMachineGroup.DMX, "Boom Bap", true),
    DX_SAMPLES_TRAP("DX — Trap", "DX TRAP", "DX sample kit for Trap", 140, true, 1, VintageMachineGroup.DX, "Trap", true),
    DX_SAMPLES_DRILL("DX — Drill", "DX DRILL", "DX sample kit for Drill", 142, true, 2, VintageMachineGroup.DX, "Drill", true),
    DX_SAMPLES_HOODTRAP("DX — Hoodtrap", "DX HOODTRAP", "DX sample kit for Hoodtrap", 146, true, 3, VintageMachineGroup.DX, "Hoodtrap", true),
    DX_SAMPLES_PHONK("DX — Phonk", "DX PHONK", "DX sample kit for Phonk", 130, true, 4, VintageMachineGroup.DX, "Phonk", true),
    DX_SAMPLES_BOOMBAP("DX — Boom Bap", "DX BOOM BAP", "DX sample kit for Boom Bap", 92, true, 5, VintageMachineGroup.DX, "Boom Bap", true),
    LM2_SAMPLES_TRAP("LM-2 — Trap", "LM2 TRAP", "LM-2 sample kit for Trap", 140, true, 1, VintageMachineGroup.LM2, "Trap", true),
    LM2_SAMPLES_DRILL("LM-2 — Drill", "LM2 DRILL", "LM-2 sample kit for Drill", 142, true, 2, VintageMachineGroup.LM2, "Drill", true),
    LM2_SAMPLES_HOODTRAP("LM-2 — Hoodtrap", "LM2 HOODTRAP", "LM-2 sample kit for Hoodtrap", 146, true, 3, VintageMachineGroup.LM2, "Hoodtrap", true),
    LM2_SAMPLES_PHONK("LM-2 — Phonk", "LM2 PHONK", "LM-2 sample kit for Phonk", 130, true, 4, VintageMachineGroup.LM2, "Phonk", true),
    LM2_SAMPLES_BOOMBAP("LM-2 — Boom Bap", "LM2 BOOM BAP", "LM-2 sample kit for Boom Bap", 92, true, 5, VintageMachineGroup.LM2, "Boom Bap", true),

    // E-mu Drumulator (1985) — bundled μ-law preset banks
    DRUMULATOR_STOCK("E-mu Drumulator — Stock Set", "DRUM STOCK", "16 μ-law Stock Set samples", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Stock Set (1985)", true),
    DRUMULATOR_ROCK("E-mu Drumulator — Rock Drums", "DRUM ROCK", "16 μ-law Rock Drums samples", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Rock Drums", true),
    DRUMULATOR_JAZZ("E-mu Drumulator — Jazz Drums", "DRUM JAZZ", "16 μ-law Jazz Drums samples", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Jazz Drums", true),
    DRUMULATOR_ELECTRIC1("E-mu Drumulator — Electric Set 1", "DRUM ELEC1", "16 μ-law Electric Set 1 samples", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Electric Set 1", true),
    DRUMULATOR_ELECTRIC2("E-mu Drumulator — Electric Set 2", "DRUM ELEC2", "16 μ-law Electric Set 2 samples", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Electric Set 2", true),
    DRUMULATOR_ALTERNATIVE("E-mu Drumulator — Alternative Drums", "DRUM ALT", "16 μ-law Alternative Drums samples", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Alternative Drums", true),

    // Yamaha RX5 (1986) — WRC01-WRC04 8/12-bit 25 kHz ROM cartridge banks
    RX5_WRC01A("Yamaha RX5 — WRC01A Percussion", "RX5 01A", "16 ROM samples (8/12-bit / 25 kHz)", 112, false, 0, VintageMachineGroup.RX5, "WRC01A (1986)", true),
    RX5_WRC01B("Yamaha RX5 — WRC01B Effects & Bass", "RX5 01B", "12 ROM samples (8/12-bit / 25 kHz)", 112, false, 0, VintageMachineGroup.RX5, "WRC01B (1986)", true),
    RX5_WRC02A("Yamaha RX5 — WRC02A Jazz / Fusion A", "RX5 02A", "14 ROM samples (8/12-bit / 25 kHz)", 112, false, 0, VintageMachineGroup.RX5, "WRC02A (1986)", true),
    RX5_WRC02B("Yamaha RX5 — WRC02B Jazz / Fusion B", "RX5 02B", "11 ROM samples (8/12-bit / 25 kHz)", 112, false, 0, VintageMachineGroup.RX5, "WRC02B (1986)", true),
    RX5_WRC03("Yamaha RX5 — WRC03 Heavy Rock", "RX5 03", "15 ROM samples (8/12-bit / 25 kHz)", 112, false, 0, VintageMachineGroup.RX5, "WRC03 (1986)", true),
    RX5_WRC04("Yamaha RX5 — WRC04 Power Rock", "RX5 04", "16 ROM samples (8/12-bit / 25 kHz)", 112, false, 0, VintageMachineGroup.RX5, "WRC04 (1986)", true),

    // Roland TR-505 (1986) — IC11 128 KB ROM 8-bit / 25 kHz bank
    TR505_SAMPLES("Roland TR-505 — Original", "TR-505", "16 original 8-bit / 25 kHz IC11 ROM samples", 112, false, 0, VintageMachineGroup.TR505, "Original (1986)", true),

    // Roland TR-707 (1985) — IC34/35/19/22 8/6-bit ROM bank
    TR707_SAMPLES("Roland TR-707 — Original", "TR-707", "15 original 8/6-bit ROM samples (IC34/35/19/22)", 122, false, 0, VintageMachineGroup.TR707, "Original (1985)", true),

    // Roland TR-727 (1985) — Latin percussion hardware sample bank
    TR727_SAMPLES("Roland TR-727 — Original", "TR-727", "15 original Latin percussion hardware samples", 122, false, 0, VintageMachineGroup.TR727, "Original (1985)", true),

    // Casio RZ-1 (1986) — CM5/CM6 8-bit / 20 kHz stock PCM ROM bank
    RZ1_SAMPLES("Casio RZ-1 — Original", "RZ-1", "13 original 8-bit / 20 kHz PCM ROM samples", 118, false, 0, VintageMachineGroup.RZ1, "Original (1986)", true),

    // Sequential Circuits Drumtraks (1984) — AM6070 u-law EPROM bank (16-step tune)
    DRUMTRAKS_SAMPLES("SCI Drumtraks — Original", "DRUMTRAKS", "13 original 8-bit µ-law EPROM samples (16-step tune)", 118, false, 0, VintageMachineGroup.DRUMTRAKS, "Original (1984)", true),

    // E-mu SP-12 (1985) — 12-bit / 26,042 Hz factory EPROM sample kits (pure samples)
    SP12_SAMPLES("E-mu SP-12 — Factory Kit A", "SP-12 A", "16 original 12-bit / 26 kHz EPROM factory samples (Acoustic)", 96, false, 0, VintageMachineGroup.SP12, "Factory Kit A (1985)", true),
    SP12_ELEC_SAMPLES("E-mu SP-12 — Factory Kit B (E-Drums)", "SP-12 B", "16 original 12-bit / 26 kHz EPROM factory samples (E-Drums)", 96, false, 0, VintageMachineGroup.SP12, "Factory Kit B (E-Drums)", true),

    // Curated genre presets per machine (original factory sound preserved above)
    DMX_SAMPLES_ELECTRO("DMX — Electro / Boogie", "DMX ELEC", "DMX sample kit for Electro & 80s Boogie", 118, true, 8, VintageMachineGroup.DMX, "Electro / Boogie", true),
    DMX_SAMPLES_DANCEHALL("DMX — Dancehall", "DMX DH", "DMX sample kit for Dancehall", 94, true, 6, VintageMachineGroup.DMX, "Dancehall", true),

    LM2_SAMPLES_BOOGIE("LM-2 — Electro / Boogie", "LM2 BOOGIE", "LM-2 sample kit for Electro & Boogie", 116, true, 8, VintageMachineGroup.LM2, "Electro / Boogie", true),
    LM2_SAMPLES_SYNTHPOP("LM-2 — Synthpop", "LM2 SYNT", "LM-2 sample kit for 80s Synthpop", 122, true, 10, VintageMachineGroup.LM2, "Synthpop", true),

    TR707_SAMPLES_HOUSE("TR-707 — Chicago House", "707 HOUSE", "TR-707 sample kit for Chicago House", 124, true, 9, VintageMachineGroup.TR707, "Chicago House", true),
    TR707_SAMPLES_ELECTRO("TR-707 — Electro / Boogie", "707 ELEC", "TR-707 sample kit for Electro & Boogie", 118, true, 8, VintageMachineGroup.TR707, "Electro / Boogie", true),
    TR707_SAMPLES_SYNTHPOP("TR-707 — Synthpop", "707 SYNT", "TR-707 sample kit for 80s Synthpop", 122, true, 10, VintageMachineGroup.TR707, "Synthpop", true),
    TR707_SAMPLES_BOOMBAP("TR-707 — Boom Bap", "707 BBAP", "TR-707 sample kit for Boom Bap", 92, true, 5, VintageMachineGroup.TR707, "Boom Bap", true),
    TR707_SAMPLES_DANCEHALL("TR-707 — Dancehall", "707 DH", "TR-707 sample kit for Dancehall", 94, true, 6, VintageMachineGroup.TR707, "Dancehall", true),

    TR727_SAMPLES_LATIN("TR-727 — Latin / Percussion", "727 LATN", "TR-727 sample kit for Latin Percussion", 116, true, 12, VintageMachineGroup.TR727, "Latin / Percussion", true),
    TR727_SAMPLES_HOUSE("TR-727 — Chicago House", "727 HOUSE", "TR-727 sample kit for Chicago House", 124, true, 9, VintageMachineGroup.TR727, "Chicago House", true),
    TR727_SAMPLES_REGGAE("TR-727 — Reggae / Dub", "727 DUB", "TR-727 sample kit for Reggae & Dub", 78, true, 7, VintageMachineGroup.TR727, "Reggae / Dub", true),
    TR727_SAMPLES_DANCEHALL("TR-727 — Dancehall", "727 DH", "TR-727 sample kit for Dancehall", 94, true, 6, VintageMachineGroup.TR727, "Dancehall", true),
    TR727_SAMPLES_BOOMBAP("TR-727 — Boom Bap", "727 BBAP", "TR-727 sample kit for Boom Bap", 92, true, 5, VintageMachineGroup.TR727, "Boom Bap", true),

    TR505_SAMPLES_REGGAE("TR-505 — Reggae / Dub", "505 DUB", "TR-505 sample kit for Reggae & Dub", 78, true, 7, VintageMachineGroup.TR505, "Reggae / Dub", true),
    TR505_SAMPLES_DANCEHALL("TR-505 — Dancehall", "505 DH", "TR-505 sample kit for Dancehall", 94, true, 6, VintageMachineGroup.TR505, "Dancehall", true),
    TR505_SAMPLES_SYNTHPOP("TR-505 — Synthpop", "505 SYNT", "TR-505 sample kit for 80s Synthpop", 122, true, 10, VintageMachineGroup.TR505, "Synthpop", true),
    TR505_SAMPLES_HOUSE("TR-505 — Chicago House", "505 HOUSE", "TR-505 sample kit for Chicago House", 124, true, 9, VintageMachineGroup.TR505, "Chicago House", true),
    TR505_SAMPLES_BOOMBAP("TR-505 — Boom Bap", "505 BBAP", "TR-505 sample kit for Boom Bap", 92, true, 5, VintageMachineGroup.TR505, "Boom Bap", true),

    RZ1_SAMPLES_DANCEHALL("Casio RZ-1 — Dancehall", "RZ1 DH", "Casio RZ-1 sample kit for Dancehall", 94, true, 6, VintageMachineGroup.RZ1, "Dancehall", true),
    RZ1_SAMPLES_REGGAE("Casio RZ-1 — Reggae / Dub", "RZ1 DUB", "Casio RZ-1 sample kit for Reggae & Dub", 78, true, 7, VintageMachineGroup.RZ1, "Reggae / Dub", true),
    RZ1_SAMPLES_BOOMBAP("Casio RZ-1 — Boom Bap", "RZ1 BBAP", "Casio RZ-1 sample kit for Boom Bap", 92, true, 5, VintageMachineGroup.RZ1, "Boom Bap", true),
    RZ1_SAMPLES_ELECTRO("Casio RZ-1 — Electro / Boogie", "RZ1 ELEC", "Casio RZ-1 sample kit for Electro & Boogie", 118, true, 8, VintageMachineGroup.RZ1, "Electro / Boogie", true),
    RZ1_SAMPLES_INDUSTRIAL("Casio RZ-1 — Industrial", "RZ1 IND", "Casio RZ-1 sample kit for Industrial & EBM", 124, true, 11, VintageMachineGroup.RZ1, "Industrial", true),

    DRUMTRAKS_SAMPLES_ELECTRO("Drumtraks — Electro / Boogie", "DTRAK ELEC", "SCI Drumtraks sample kit for Electro & Boogie", 118, true, 8, VintageMachineGroup.DRUMTRAKS, "Electro / Boogie", true),
    DRUMTRAKS_SAMPLES_SYNTHPOP("Drumtraks — Synthpop", "DTRAK SYNT", "SCI Drumtraks sample kit for 80s Synthpop", 122, true, 10, VintageMachineGroup.DRUMTRAKS, "Synthpop", true),
    DRUMTRAKS_SAMPLES_INDUSTRIAL("Drumtraks — Industrial", "DTRAK IND", "SCI Drumtraks sample kit for Industrial & EBM", 124, true, 11, VintageMachineGroup.DRUMTRAKS, "Industrial", true),
    DRUMTRAKS_SAMPLES_BOOMBAP("Drumtraks — Boom Bap", "DTRAK BBAP", "SCI Drumtraks sample kit for Boom Bap", 92, true, 5, VintageMachineGroup.DRUMTRAKS, "Boom Bap", true),
    DRUMTRAKS_SAMPLES_REGGAE("Drumtraks — Reggae / Dub", "DTRAK DUB", "SCI Drumtraks sample kit for Reggae & Dub", 78, true, 7, VintageMachineGroup.DRUMTRAKS, "Reggae / Dub", true),

    DRUMULATOR_BOOMBAP("Drumulator — Boom Bap", "DRUM BBAP", "Drumulator sample kit for Boom Bap", 92, true, 5, VintageMachineGroup.DRUMULATOR, "Boom Bap", true),
    DRUMULATOR_ELECTRO("Drumulator — Electro / Boogie", "DRUM ELEC", "Drumulator sample kit for Electro & Boogie", 118, true, 8, VintageMachineGroup.DRUMULATOR, "Electro / Boogie", true),
    DRUMULATOR_SYNTHPOP("Drumulator — Synthpop", "DRUM SYNT", "Drumulator sample kit for 80s Synthpop", 122, true, 10, VintageMachineGroup.DRUMULATOR, "Synthpop", true),
    DRUMULATOR_INDUSTRIAL("Drumulator — Industrial", "DRUM IND", "Drumulator sample kit for Industrial & EBM", 124, true, 11, VintageMachineGroup.DRUMULATOR, "Industrial", true),
    DRUMULATOR_DANCEHALL("Drumulator — Dancehall", "DRUM DH", "Drumulator sample kit for Dancehall", 94, true, 6, VintageMachineGroup.DRUMULATOR, "Dancehall", true),

    RX5_BOOMBAP("Yamaha RX5 — Boom Bap", "RX5 BBAP", "Yamaha RX5 sample kit for Boom Bap", 92, true, 5, VintageMachineGroup.RX5, "Boom Bap", true),
    RX5_INDUSTRIAL("Yamaha RX5 — Industrial", "RX5 IND", "Yamaha RX5 sample kit for Industrial & EBM", 124, true, 11, VintageMachineGroup.RX5, "Industrial", true),
    RX5_SYNTHPOP("Yamaha RX5 — Synthpop", "RX5 SYNT", "Yamaha RX5 sample kit for 80s Synthpop", 122, true, 10, VintageMachineGroup.RX5, "Synthpop", true),
    RX5_ELECTRO("Yamaha RX5 — Electro / Boogie", "RX5 ELEC", "Yamaha RX5 sample kit for Electro & Boogie", 118, true, 8, VintageMachineGroup.RX5, "Electro / Boogie", true),
    RX5_DANCEHALL("Yamaha RX5 — Dancehall", "RX5 DH", "Yamaha RX5 sample kit for Dancehall", 94, true, 6, VintageMachineGroup.RX5, "Dancehall", true);

    val isDxSampleBank: Boolean get() = usesSampleBanks && machineGroup == VintageMachineGroup.DX

    fun suggestedBpm(): Int = suggestedBpmValue
}

data class VintageDrumPatch(
    val presetId: Int = 1,
    val machineId: Int = 0, // 0=DMX, 1=LM-2, 2=R-100, 3=TR-707, 4=TR-727, 5=DX, 6=Drumulator, 7=RX5, 8=TR-505, 9=RZ-1, 10=Drumtraks
    val modernMode: Boolean = false,
    val modernStyle: Int = 0, // 0=None, 1=Trap, 2=Drill, 3=Hoodtrap, 4=Phonk, 5=BoomBap, 6=Dancehall90s
    val pitchSemitones: Float = 0f,
    val decayScale: Float = 1f,
    val damping: Float = 0f,
    val saturation: Float = 0f,
    val transientShaper: Float = 0f,
    val resonance: Float = 0f,
    val bitDepth: Float = 0f, // 0 = native machine DAC
    val clockHz: Float = 0f,  // 0 = native machine clock
    val noiseLevel: Float = 1f,
    val modalBalance: Float = 1f,
    val harmonicBalance: Float = 1f,
    val fmAmount: Float = 1f,
    val softClip: Float = 0f,
    val hardClip: Float = 0f,
    val reverse: Boolean = false,
    val sustainLevel: Float = 0f,
    val attackMs: Float = 0f,
    val releaseMs: Float = 40f,
    val pitchEnvSemitones: Float = 0f,
    val stereoWidth: Float = 0.30f,
    val level: Float = 0.95f,
    val seed: Int = 1001
) {
    val isRx5Voice: Boolean get() = Rx5SampleBank.contains(presetId)
    val isSp12Voice: Boolean get() = Sp12SampleBank.contains(presetId)
    val usesSampleBank: Boolean get() = OberheimSampleBank.contains(presetId) ||
        LinnDrumSampleBank.contains(presetId) || DrumulatorSampleBank.contains(presetId) ||
        Rx5SampleBank.contains(presetId) || Tr505SampleBank.contains(presetId) ||
        Tr707SampleBank.contains(presetId) || Tr727SampleBank.contains(presetId) ||
        Rz1SampleBank.contains(presetId) || DrumtraksSampleBank.contains(presetId) ||
        Sp12SampleBank.contains(presetId)
    val hasSampleTuning: Boolean get() = OberheimSampleBank.contains(presetId) ||
        LinnDrumSampleBank.hasTuning(presetId) || Rx5SampleBank.contains(presetId) ||
        DrumtraksSampleBank.contains(presetId) || Sp12SampleBank.contains(presetId)
    val hasSampleHatDecay: Boolean get() =
        LinnDrumSampleBank.drumVoice(presetId) == DrumVoice.CLOSED_HAT

    fun validated(): VintageDrumPatch {
        val pid = presetId.coerceIn(0, VintageDrumSynth.PRESET_COUNT - 1)
        val info = VintageDrumSynth.presetInfo(pid)
        if (Rx5SampleBank.contains(pid)) {
            return VintageDrumPatch(
                presetId = pid,
                machineId = info.machineId,
                pitchSemitones = pitchSemitones.takeIf { it.isFinite() }
                    ?.coerceIn(Rx5SampleBank.PITCH_MIN, Rx5SampleBank.PITCH_MAX) ?: 0f,
                attackMs = attackMs.takeIf { it.isFinite() }
                    ?.coerceIn(0f, Rx5SampleBank.ATTACK_MAX_MS) ?: 0f,
                decayScale = decayScale.takeIf { it.isFinite() }
                    ?.coerceIn(Rx5SampleBank.DECAY_MIN, Rx5SampleBank.DECAY_MAX) ?: 1f,
                pitchEnvSemitones = pitchEnvSemitones.takeIf { it.isFinite() }
                    ?.coerceIn(-Rx5SampleBank.BEND_LIMIT, Rx5SampleBank.BEND_LIMIT) ?: 0f,
                reverse = reverse,
                level = level.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
            )
        }
        if (DrumtraksSampleBank.contains(pid)) {
            return VintageDrumPatch(
                presetId = pid,
                machineId = info.machineId,
                pitchSemitones = pitchSemitones.takeIf { it.isFinite() }
                    ?.coerceIn(DrumtraksSampleBank.PITCH_MIN, DrumtraksSampleBank.PITCH_MAX) ?: 0f,
                decayScale = 1f,
                level = level.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
            )
        }
        if (Sp12SampleBank.contains(pid)) {
            return VintageDrumPatch(
                presetId = pid,
                machineId = info.machineId,
                pitchSemitones = pitchSemitones.takeIf { it.isFinite() }
                    ?.coerceIn(Sp12SampleBank.PITCH_MIN, Sp12SampleBank.PITCH_MAX) ?: 0f,
                decayScale = decayScale.takeIf { it.isFinite() }
                    ?.coerceIn(Sp12SampleBank.DECAY_MIN, Sp12SampleBank.DECAY_MAX) ?: 1f,
                level = level.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
            )
        }
        if (OberheimSampleBank.contains(pid) || LinnDrumSampleBank.contains(pid) ||
            DrumulatorSampleBank.contains(pid) || Tr505SampleBank.contains(pid) ||
            Tr707SampleBank.contains(pid) || Tr727SampleBank.contains(pid) ||
            Rz1SampleBank.contains(pid)
        ) {
            val limit = when {
                OberheimSampleBank.contains(pid) -> OberheimSampleBank.TUNING_LIMIT
                LinnDrumSampleBank.contains(pid) && LinnDrumSampleBank.hasTuning(pid) ->
                    LinnDrumSampleBank.TUNING_LIMIT
                else -> 0f
            }
            val hasHatDecay = LinnDrumSampleBank.drumVoice(pid) == DrumVoice.CLOSED_HAT
            return VintageDrumPatch(
                presetId = pid,
                machineId = info.machineId,
                pitchSemitones = pitchSemitones.takeIf { it.isFinite() }?.coerceIn(-limit, limit) ?: 0f,
                decayScale = if (hasHatDecay && decayScale.isFinite()) decayScale.coerceIn(0f, 2f) else 1f,
                level = level.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
            )
        }
        return copy(
            presetId = pid,
            machineId = info.machineId,
            modernStyle = modernStyle.coerceIn(0, 6),
            pitchSemitones = pitchSemitones.takeIf { it.isFinite() }?.coerceIn(-48f, 48f) ?: 0f,
            decayScale = decayScale.takeIf { it.isFinite() }?.coerceIn(0.05f, 6f) ?: 1f,
            damping = damping.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            saturation = saturation.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            transientShaper = transientShaper.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f,
            resonance = resonance.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            bitDepth = bitDepth.takeIf { it.isFinite() }?.let { if (it < 4f) 0f else it.coerceIn(4f, 24f) } ?: 0f,
            clockHz = clockHz.takeIf { it.isFinite() }?.let { if (it < 100f) 0f else it.coerceIn(2000f, 96000f) } ?: 0f,
            noiseLevel = noiseLevel.takeIf { it.isFinite() }?.coerceIn(0f, 2f) ?: 1f,
            modalBalance = modalBalance.takeIf { it.isFinite() }?.coerceIn(0f, 2f) ?: 1f,
            harmonicBalance = harmonicBalance.takeIf { it.isFinite() }?.coerceIn(0f, 2f) ?: 1f,
            fmAmount = fmAmount.takeIf { it.isFinite() }?.coerceIn(0f, 2f) ?: 1f,
            softClip = softClip.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            hardClip = hardClip.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            sustainLevel = sustainLevel.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            attackMs = attackMs.takeIf { it.isFinite() }?.coerceIn(0f, 200f) ?: 0f,
            releaseMs = releaseMs.takeIf { it.isFinite() }?.coerceIn(2f, 2000f) ?: 40f,
            pitchEnvSemitones = pitchEnvSemitones.takeIf { it.isFinite() }?.coerceIn(-48f, 48f) ?: 0f,
            stereoWidth = stereoWidth.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.30f,
            level = level.takeIf { it.isFinite() }?.coerceIn(0.05f, 1f) ?: 0.95f
        )
    }

    fun toNativeModernParams(): FloatArray = FloatArray(28).apply {
        this[0] = pitchSemitones
        this[1] = attackMs
        this[2] = decayScale
        this[3] = sustainLevel
        this[4] = releaseMs
        this[5] = pitchEnvSemitones
        this[6] = transientShaper
        this[7] = noiseLevel
        this[8] = modalBalance
        this[9] = harmonicBalance
        this[10] = fmAmount
        this[11] = resonance
        this[12] = damping
        this[13] = saturation
        this[14] = softClip
        this[15] = hardClip
        this[16] = bitDepth
        this[17] = clockHz
        this[18] = if (reverse) 1f else 0f
        this[19] = 0f // pan handled by mixer / pad stereo
        this[20] = stereoWidth
        this[21] = 0.75f // velocitySens
        this[22] = if (modernStyle == 2) 48f else 0f // glideMs
        this[23] = 0f // morphAmount
        this[24] = -1f // morphTargetId
        this[25] = 0f // layerMix
        this[26] = -1f // layerPresetId
        this[27] = 0f // bypassElectronics
    }
}

data class VintagePresetInfo(
    val id: Int,
    val name: String,
    val padLabel: String,
    val machineId: Int,  // 0=DMX, 1=LM-2, 2=R-100, 3=TR-707, 4=TR-727, 5=DX, 6=Drumulator, 7=RX5, 8=TR-505, 9=RZ-1, 10=Drumtraks, 11=SP-12
    val familyId: Int,   // 0=Kick, 1=Snare, 2=TomConga, 3=CymbalHH, 4=Clap, 5=Metallic, 6=Shaker, 7=WoodRim
    val muteGroup: Int,  // 0 = independent, 1–10 = shared playback channels
    val nominalHz: Float,
    val nominalDecayMs: Float
) {
    val machineTag: String
        get() = when (machineId) {
            0 -> "DMX"
            1 -> "LM2"
            3 -> "TR-707"
            4 -> "TR-727"
            5 -> "DX"
            6 -> "DRUMULATOR"
            7 -> "RX5"
            8 -> "TR-505"
            9 -> "RZ-1"
            10 -> "DRUMTRAKS"
            11 -> "SP-12"
            else -> "R100"
        }
}

/**
 * [OLD] kit generation and playback. The Oberheim banks use packaged samples.
 * Legacy patches still use the native vintage synthesizer or its JVM fallback.
 */
object VintageDrumSynth {
    const val TAB: Int = 31
    const val PRESET_COUNT: Int = Sp12SampleBank.FIRST_ID + Sp12SampleBank.VOICE_COUNT
    val factoryBanks: List<VintageDrumGenre> = listOf(
        VintageDrumGenre.DMX_SAMPLES,
        VintageDrumGenre.LM2_SAMPLES,
        VintageDrumGenre.TR707_SAMPLES,
        VintageDrumGenre.TR727_SAMPLES,
        VintageDrumGenre.TR505_SAMPLES,
        VintageDrumGenre.RZ1_SAMPLES,
        VintageDrumGenre.DRUMTRAKS_SAMPLES,
        VintageDrumGenre.DRUMULATOR_STOCK,
        VintageDrumGenre.DRUMULATOR_ROCK,
        VintageDrumGenre.DRUMULATOR_JAZZ,
        VintageDrumGenre.DRUMULATOR_ELECTRIC1,
        VintageDrumGenre.DRUMULATOR_ELECTRIC2,
        VintageDrumGenre.DRUMULATOR_ALTERNATIVE,
        VintageDrumGenre.RX5_WRC01A,
        VintageDrumGenre.RX5_WRC01B,
        VintageDrumGenre.RX5_WRC02A,
        VintageDrumGenre.RX5_WRC02B,
        VintageDrumGenre.RX5_WRC03,
        VintageDrumGenre.RX5_WRC04,
        VintageDrumGenre.SP12_SAMPLES,
        VintageDrumGenre.SP12_ELEC_SAMPLES
    )

    fun menuBanksFor(machine: VintageMachineGroup): List<VintageDrumGenre> = when (machine) {
        VintageMachineGroup.DMX -> listOf(
            VintageDrumGenre.DMX_SAMPLES,
            VintageDrumGenre.DMX_SAMPLES_BOOMBAP,
            VintageDrumGenre.DMX_SAMPLES_ELECTRO,
            VintageDrumGenre.DMX_SAMPLES_DANCEHALL,
            VintageDrumGenre.DMX_SAMPLES_TRAP,
            VintageDrumGenre.DMX_SAMPLES_PHONK
        )
        VintageMachineGroup.LM2 -> listOf(
            VintageDrumGenre.LM2_SAMPLES,
            VintageDrumGenre.LM2_SAMPLES_BOOMBAP,
            VintageDrumGenre.LM2_SAMPLES_BOOGIE,
            VintageDrumGenre.LM2_SAMPLES_SYNTHPOP,
            VintageDrumGenre.LM2_SAMPLES_TRAP,
            VintageDrumGenre.LM2_SAMPLES_PHONK
        )
        VintageMachineGroup.TR707 -> listOf(
            VintageDrumGenre.TR707_SAMPLES,
            VintageDrumGenre.TR707_SAMPLES_HOUSE,
            VintageDrumGenre.TR707_SAMPLES_ELECTRO,
            VintageDrumGenre.TR707_SAMPLES_SYNTHPOP,
            VintageDrumGenre.TR707_SAMPLES_BOOMBAP,
            VintageDrumGenre.TR707_SAMPLES_DANCEHALL
        )
        VintageMachineGroup.TR727 -> listOf(
            VintageDrumGenre.TR727_SAMPLES,
            VintageDrumGenre.TR727_SAMPLES_LATIN
        )
        VintageMachineGroup.TR505 -> listOf(
            VintageDrumGenre.TR505_SAMPLES
        )
        VintageMachineGroup.RZ1 -> listOf(
            VintageDrumGenre.RZ1_SAMPLES
        )
        VintageMachineGroup.DRUMTRAKS -> listOf(
            VintageDrumGenre.DRUMTRAKS_SAMPLES,
            VintageDrumGenre.DRUMTRAKS_SAMPLES_ELECTRO,
            VintageDrumGenre.DRUMTRAKS_SAMPLES_SYNTHPOP,
            VintageDrumGenre.DRUMTRAKS_SAMPLES_INDUSTRIAL,
            VintageDrumGenre.DRUMTRAKS_SAMPLES_BOOMBAP,
            VintageDrumGenre.DRUMTRAKS_SAMPLES_REGGAE
        )
        VintageMachineGroup.DRUMULATOR -> listOf(
            VintageDrumGenre.DRUMULATOR_STOCK,
            VintageDrumGenre.DRUMULATOR_ROCK,
            VintageDrumGenre.DRUMULATOR_JAZZ,
            VintageDrumGenre.DRUMULATOR_ELECTRIC1,
            VintageDrumGenre.DRUMULATOR_ELECTRIC2,
            VintageDrumGenre.DRUMULATOR_ALTERNATIVE
        )
        VintageMachineGroup.SP12 -> listOf(
            VintageDrumGenre.SP12_SAMPLES,
            VintageDrumGenre.SP12_ELEC_SAMPLES
        )
        VintageMachineGroup.RX5 -> listOf(
            VintageDrumGenre.RX5_WRC01A,
            VintageDrumGenre.RX5_WRC01B,
            VintageDrumGenre.RX5_WRC02A,
            VintageDrumGenre.RX5_WRC02B,
            VintageDrumGenre.RX5_WRC03,
            VintageDrumGenre.RX5_WRC04,
            VintageDrumGenre.RX5_BOOMBAP,
            VintageDrumGenre.RX5_INDUSTRIAL,
            VintageDrumGenre.RX5_SYNTHPOP,
            VintageDrumGenre.RX5_ELECTRO,
            VintageDrumGenre.RX5_DANCEHALL
        )
        VintageMachineGroup.DX -> listOf(
            VintageDrumGenre.DX_SAMPLES,
            VintageDrumGenre.DX_SAMPLES_BOOMBAP,
            VintageDrumGenre.DX_SAMPLES_TRAP,
            VintageDrumGenre.DX_SAMPLES_PHONK,
            VintageDrumGenre.DX_SAMPLES_DRILL,
            VintageDrumGenre.DX_SAMPLES_HOODTRAP
        )
        else -> factoryBanks.filter { it.machineGroup == machine }
    }

    // Preserve the selector order used to resolve old wildcard share codes.
    private val legacyWildcardBanks: List<VintageDrumGenre> = VintageDrumGenre.entries.filter {
        it != VintageDrumGenre.ANY && it != VintageDrumGenre.MIXED_VINTAGE &&
            it == normalizeGenre(it) &&
            it != VintageDrumGenre.TR707_SAMPLES && it != VintageDrumGenre.TR727_SAMPLES &&
            it.machineGroup != VintageMachineGroup.DRUMULATOR &&
            it.machineGroup != VintageMachineGroup.RX5 &&
            it.machineGroup != VintageMachineGroup.TR505 &&
            it.machineGroup != VintageMachineGroup.RZ1 &&
            it.machineGroup != VintageMachineGroup.DRUMTRAKS &&
            it.machineGroup != VintageMachineGroup.SP12 &&
            it !in listOf(
                VintageDrumGenre.DMX_SAMPLES_ELECTRO,
                VintageDrumGenre.DMX_SAMPLES_DANCEHALL,
                VintageDrumGenre.LM2_SAMPLES_BOOGIE,
                VintageDrumGenre.LM2_SAMPLES_SYNTHPOP,
                VintageDrumGenre.TR707_SAMPLES_HOUSE,
                VintageDrumGenre.TR707_SAMPLES_ELECTRO,
                VintageDrumGenre.TR707_SAMPLES_SYNTHPOP,
                VintageDrumGenre.TR707_SAMPLES_BOOMBAP,
                VintageDrumGenre.TR707_SAMPLES_DANCEHALL,
                VintageDrumGenre.TR727_SAMPLES_LATIN,
                VintageDrumGenre.TR727_SAMPLES_HOUSE,
                VintageDrumGenre.TR727_SAMPLES_REGGAE,
                VintageDrumGenre.TR727_SAMPLES_DANCEHALL,
                VintageDrumGenre.TR727_SAMPLES_BOOMBAP
            ) &&
            (it.usesSampleBanks || it.machineGroup !in listOf(VintageMachineGroup.DMX, VintageMachineGroup.LM2))
    }

    const val LEGACY_STYLE_COUNT: Int = 7
    val STYLE_LABELS: List<String> = listOf(
        "ORIG", "TRAP", "DRIL", "HOOD", "PHNK", "BBAP", "DH90", "REG", "ELEC", "HOUS", "SYNT", "IND", "LATN"
    )

    /** Metadata mirror of C++ `vde::PresetRegistry`. */
    private val PRESETS: List<VintagePresetInfo> = listOf(
        // 0..20: Oberheim DMX (1981) — 21 presets (calibrated to DMX_Raw)
        VintagePresetInfo(0, "DMX Kick Soft", "DMX BD S", 0, 0, 0, 45f, 104f),
        VintagePresetInfo(1, "DMX Kick Med", "DMX BD M", 0, 0, 0, 45f, 110f),
        VintagePresetInfo(2, "DMX Kick Accent", "DMX BD A", 0, 0, 0, 45f, 116f),
        VintagePresetInfo(3, "DMX Snare Soft", "DMX SD S", 0, 1, 0, 164f, 142f),
        VintagePresetInfo(4, "DMX Snare Med", "DMX SD M", 0, 1, 0, 164f, 150f),
        VintagePresetInfo(5, "DMX Snare Accent", "DMX SD A", 0, 1, 0, 164f, 158f),
        VintagePresetInfo(6, "DMX Tom High", "DMX TOMH", 0, 2, 0, 192f, 240f),
        VintagePresetInfo(7, "DMX Tom Mid", "DMX TOMM", 0, 2, 0, 136f, 300f),
        VintagePresetInfo(8, "DMX Tom Low", "DMX TOML", 0, 2, 0, 92f, 370f),
        VintagePresetInfo(9, "DMX HH Closed", "DMX CHH", 0, 3, 1, 3429f, 185f),
        VintagePresetInfo(10, "DMX HH Closed Acc", "DMX CHHA", 0, 3, 1, 3429f, 190f),
        VintagePresetInfo(11, "DMX HH Open", "DMX OHH", 0, 3, 1, 3429f, 966.4f),
        VintagePresetInfo(12, "DMX Ride Soft", "DMX RIDS", 0, 3, 2, 2829f, 1480f),
        VintagePresetInfo(13, "DMX Ride Loud", "DMX RIDL", 0, 3, 2, 2829f, 1520f),
        VintagePresetInfo(14, "DMX Crash", "DMX CRSH", 0, 3, 2, 2767f, 1680f),
        VintagePresetInfo(15, "DMX Shaker", "DMX SHKR", 0, 6, 0, 7273f, 95f),
        VintagePresetInfo(16, "DMX Shaker Acc", "DMX SHKA", 0, 6, 0, 7273f, 99.0f),
        VintagePresetInfo(17, "DMX Handclap", "DMX CLAP", 0, 4, 0, 1620f, 155f),
        VintagePresetInfo(18, "DMX Rimshot", "DMX RIM", 0, 7, 0, 1028f, 142f),
        VintagePresetInfo(19, "DMX Tambourine", "DMX TAMB", 0, 6, 0, 5200f, 122f),
        VintagePresetInfo(20, "DMX Cowbell (EPROM)", "DMX COWB", 0, 5, 0, 552f, 210f),

        // 21..36: LinnDrum LM-2 (1982) — 16 presets (calibrated to LINNDRUM)
        VintagePresetInfo(21, "LM-2 Bass Drum", "LM2 KICK", 1, 0, 0, 43.7f, 155.0f),
        VintagePresetInfo(22, "LM-2 Snare Drum", "LM2 SNAR", 1, 1, 0, 129f, 250f),
        VintagePresetInfo(23, "LM-2 Sidestick", "LM2 SIDE", 1, 7, 0, 544f, 310f),
        VintagePresetInfo(24, "LM-2 Closed HH", "LM2 CHH", 1, 3, 1, 3564f, 172f),
        VintagePresetInfo(25, "LM-2 Open HH", "LM2 OHH", 1, 3, 1, 2780f, 1080f),
        VintagePresetInfo(26, "LM-2 High Tom", "LM2 TOMH", 1, 2, 0, 184f, 275f),
        VintagePresetInfo(27, "LM-2 Mid Tom", "LM2 TOMM", 1, 2, 0, 130f, 340f),
        VintagePresetInfo(28, "LM-2 Low Tom", "LM2 TOML", 1, 2, 0, 88f, 415f),
        VintagePresetInfo(29, "LM-2 High Conga", "LM2 CNGH", 1, 2, 0, 369f, 265f),
        VintagePresetInfo(30, "LM-2 Low Conga", "LM2 CNGL", 1, 2, 0, 186f, 520f),
        VintagePresetInfo(31, "LM-2 Cabasa", "LM2 CABA", 1, 6, 0, 2719f, 78f),
        VintagePresetInfo(32, "LM-2 Tambourine", "LM2 TAMB", 1, 6, 0, 4420f, 285f),
        VintagePresetInfo(33, "LM-2 Hand Clap", "LM2 CLAP", 1, 4, 0, 934f, 235f),
        VintagePresetInfo(34, "LM-2 Cowbell", "LM2 COWB", 1, 5, 0, 358f, 155f),
        VintagePresetInfo(35, "LM-2 Crash Cymbal", "LM2 CRSH", 1, 3, 2, 1811f, 2310.0f),
        VintagePresetInfo(36, "LM-2 Ride Cymbal", "LM2 RIDE", 1, 3, 2, 1280f, 2400f),

        // 37..60: Kawai R-100 (1986/1987) — 24 presets (calibrated to Kawai R-100)
        VintagePresetInfo(37, "R-100 BD 1 (Tight)", "R100 BD1", 2, 0, 0, 47f, 145f),
        VintagePresetInfo(38, "R-100 BD 2 (Gated Cavern)", "R100 BD2", 2, 0, 0, 53.95f, 400f),
        VintagePresetInfo(39, "R-100 BD 3 (Heavy)", "R100 BD3", 2, 0, 0, 45f, 240f),
        VintagePresetInfo(40, "R-100 SD 1 (Crack)", "R100 SD1", 2, 1, 0, 188f, 258f),
        VintagePresetInfo(41, "R-100 SD 2 (Gated Cavern)", "R100 SD2", 2, 1, 0, 176.3f, 290f),
        VintagePresetInfo(42, "R-100 SD 3 (Punch)", "R100 SD3", 2, 1, 0, 168f, 195f),
        VintagePresetInfo(43, "R-100 High Tom", "R100 TMH", 2, 2, 0, 198f, 255f),
        VintagePresetInfo(44, "R-100 Mid Tom", "R100 TMM", 2, 2, 0, 138f, 325f),
        VintagePresetInfo(45, "R-100 Low Tom", "R100 TML", 2, 2, 0, 94f, 405f),
        VintagePresetInfo(46, "R-100 Closed HH", "R100 CHH", 2, 3, 1, 3885f, 198f),
        VintagePresetInfo(47, "R-100 Open HH", "R100 OHH", 2, 3, 1, 2850f, 840f),
        VintagePresetInfo(48, "R-100 Crash 1", "R100 CR1", 2, 3, 2, 2180f, 1720f),
        VintagePresetInfo(49, "R-100 Crash 2", "R100 CR2", 2, 3, 2, 2520f, 1450f),
        VintagePresetInfo(50, "R-100 Ride 1", "R100 RD1", 2, 3, 2, 2950f, 980f),
        VintagePresetInfo(51, "R-100 Ride 2", "R100 RD2", 2, 3, 2, 1950f, 610f),
        VintagePresetInfo(52, "R-100 China Cymbal", "R100 CHN", 2, 3, 2, 2420f, 725f),
        VintagePresetInfo(53, "R-100 Handclap", "R100 CLP", 2, 4, 0, 1320f, 235f),
        VintagePresetInfo(54, "R-100 Cowbell", "R100 CWB", 2, 5, 0, 451f, 114f),
        VintagePresetInfo(55, "R-100 Shaker", "R100 SHK", 2, 6, 0, 6193f, 156f),
        VintagePresetInfo(56, "R-100 Agogo", "R100 AGO", 2, 5, 0, 845f, 265f),
        VintagePresetInfo(57, "R-100 Conga", "R100 CNG", 2, 2, 0, 182f, 385f),
        VintagePresetInfo(58, "R-100 Tambourine", "R100 TMB", 2, 6, 0, 4580f, 205f),
        VintagePresetInfo(59, "R-100 Timbale", "R100 TIM", 2, 7, 0, 345f, 245f),
        VintagePresetInfo(60, "R-100 Claves", "R100 CLV", 2, 7, 0, 2420f, 48f),

        VintagePresetInfo(61, "TR-707 Kick 1", "707 BD1", 3, 0, 4, 60.5f, 103f),
        VintagePresetInfo(62, "TR-707 Kick 2", "707 BD2", 3, 0, 4, 60.6f, 116f),
        VintagePresetInfo(63, "TR-707 Snare 1", "707 SD1", 3, 1, 5, 149.3f, 287.00001f),
        VintagePresetInfo(64, "TR-707 Snare 2", "707 SD2", 3, 1, 5, 147.63f, 226.76839f),
        VintagePresetInfo(65, "TR-707 High Tom", "707 TOM H", 3, 2, 8, 149.84f, 1470f),
        VintagePresetInfo(66, "TR-707 Mid Tom", "707 TOM M", 3, 2, 3, 114.46f, 1512f),
        VintagePresetInfo(67, "TR-707 Low Tom", "707 TOM L", 3, 2, 2, 92.88f, 1442f),
        VintagePresetInfo(68, "TR-707 Closed Hi-Hat", "707 CHH", 3, 3, 1, 3750f, 157.76f),
        VintagePresetInfo(69, "TR-707 Open Hi-Hat", "707 OHH", 3, 3, 1, 3750f, 520.8f),
        VintagePresetInfo(70, "TR-707 Rimshot", "707 RIM", 3, 7, 6, 943f, 119f),
        VintagePresetInfo(71, "TR-707 Handclap", "707 CLAP", 3, 4, 7, 1190f, 194f),
        VintagePresetInfo(72, "TR-707 Cowbell", "707 COWBELL", 3, 5, 6, 546f, 210.1f),
        VintagePresetInfo(73, "TR-707 Tambourine", "707 TAMB", 3, 6, 7, 4669f, 276.08f),
        VintagePresetInfo(74, "TR-707 Ride Cymbal", "707 RIDE", 3, 3, 9, 6342f, 1660f),
        VintagePresetInfo(75, "TR-707 Crash Cymbal", "707 CRASH", 3, 3, 10, 3900f, 2800f),

        VintagePresetInfo(76, "TR-727 High Bongo", "727 BONGO H", 4, 2, 4, 758.66f, 170.52f),
        VintagePresetInfo(77, "TR-727 Low Bongo", "727 BONGO L", 4, 2, 4, 265f, 255.55f),
        VintagePresetInfo(78, "TR-727 Muted High Conga", "727 CONGA MUTE", 4, 2, 5, 650.16f, 151f),
        VintagePresetInfo(79, "TR-727 Open High Conga", "727 CONGA OPEN", 4, 2, 5, 324f, 243.55509f),
        VintagePresetInfo(80, "TR-727 Low Conga", "727 CONGA LOW", 4, 2, 2, 215f, 527.47862f),
        VintagePresetInfo(81, "TR-727 High Timbale", "727 TIMBALE H", 4, 2, 3, 360f, 1313.18608f),
        VintagePresetInfo(82, "TR-727 Low Timbale", "727 TIMBALE L", 4, 2, 11, 285f, 1240.33605f),
        VintagePresetInfo(83, "TR-727 High Agogo", "727 AGOGO H", 4, 5, 6, 1316.52f, 207f),
        VintagePresetInfo(84, "TR-727 Low Agogo", "727 AGOGO L", 4, 5, 6, 1058f, 238f),
        VintagePresetInfo(85, "TR-727 Cabasa", "727 CABASA", 4, 6, 7, 5100f, 169.4f),
        VintagePresetInfo(86, "TR-727 Maracas", "727 MARACAS", 4, 6, 7, 6050f, 155f),
        VintagePresetInfo(87, "TR-727 Short Whistle", "727 WHISTLE S", 4, 5, 8, 2620f, 330f),
        VintagePresetInfo(88, "TR-727 Long Whistle", "727 WHISTLE L", 4, 5, 8, 2620f, 434f),
        VintagePresetInfo(89, "TR-727 Quijada", "727 QUIJADA", 4, 6, 9, 1731f, 2370.04f),
        VintagePresetInfo(90, "TR-727 Star Chime", "727 STAR CHIME", 4, 3, 10, 3365f, 2150f)
    )

    fun presetInfo(presetId: Int): VintagePresetInfo {
        val id = presetId.coerceIn(0, PRESET_COUNT - 1)
        return OberheimSampleBank.info(id) ?: LinnDrumSampleBank.info(id)
            ?: DrumulatorSampleBank.info(id) ?: Rx5SampleBank.info(id)
            ?: Tr505SampleBank.info(id) ?: Tr707SampleBank.info(id)
            ?: Tr727SampleBank.info(id) ?: Rz1SampleBank.info(id)
            ?: DrumtraksSampleBank.info(id) ?: Sp12SampleBank.info(id) ?: PRESETS[id]
    }

    fun factoryBank(machine: VintageMachineGroup?): VintageDrumGenre =
        factoryBanks.firstOrNull { it.machineGroup == machine } ?: factoryBanks.first()

    internal fun sampleDrumVoice(presetId: Int): DrumVoice? =
        OberheimSampleBank.drumVoice(presetId) ?: LinnDrumSampleBank.drumVoice(presetId)
            ?: DrumulatorSampleBank.drumVoice(presetId) ?: Rx5SampleBank.drumVoice(presetId)
            ?: Tr505SampleBank.drumVoice(presetId) ?: Tr707SampleBank.drumVoice(presetId)
            ?: Tr727SampleBank.drumVoice(presetId) ?: Rz1SampleBank.drumVoice(presetId)
            ?: DrumtraksSampleBank.drumVoice(presetId) ?: Sp12SampleBank.drumVoice(presetId)

    fun parseGenreOrNull(name: String?): VintageDrumGenre? {
        if (name.isNullOrBlank()) return null
        return when (name) {
            "TRAP_MODERN" -> VintageDrumGenre.DMX_TRAP
            "DRILL_MODERN" -> VintageDrumGenre.DMX_DRILL
            "HOODTRAP_MODERN" -> VintageDrumGenre.DMX_HOODTRAP
            "PHONK_MODERN" -> VintageDrumGenre.DMX_PHONK
            "BOOMBAP_MODERN" -> VintageDrumGenre.DMX_BOOMBAP
            "DANCEHALL_90S_MODERN" -> VintageDrumGenre.DMX_DANCEHALL_90S
            else -> runCatching { VintageDrumGenre.valueOf(name) }
                .getOrNull()
                ?.let(::normalizeGenre)
        }
    }

    fun parseGenre(name: String?, fallback: VintageDrumGenre = VintageDrumGenre.DMX_ORIGINAL): VintageDrumGenre =
        parseGenreOrNull(name) ?: fallback

    fun normalizeGenre(genre: VintageDrumGenre): VintageDrumGenre = when (genre) {
        VintageDrumGenre.DRUMULATOR_BOOMBAP,
        VintageDrumGenre.DRUMULATOR_ELECTRO,
        VintageDrumGenre.DRUMULATOR_SYNTHPOP,
        VintageDrumGenre.DRUMULATOR_INDUSTRIAL,
        VintageDrumGenre.DRUMULATOR_DANCEHALL -> VintageDrumGenre.DRUMULATOR_STOCK

        VintageDrumGenre.RZ1_SAMPLES_BOOMBAP,
        VintageDrumGenre.RZ1_SAMPLES_ELECTRO,
        VintageDrumGenre.RZ1_SAMPLES_REGGAE,
        VintageDrumGenre.RZ1_SAMPLES_INDUSTRIAL,
        VintageDrumGenre.RZ1_SAMPLES_DANCEHALL -> VintageDrumGenre.RZ1_SAMPLES

        VintageDrumGenre.TR505_SAMPLES_BOOMBAP,
        VintageDrumGenre.TR505_SAMPLES_REGGAE,
        VintageDrumGenre.TR505_SAMPLES_SYNTHPOP,
        VintageDrumGenre.TR505_SAMPLES_HOUSE,
        VintageDrumGenre.TR505_SAMPLES_DANCEHALL -> VintageDrumGenre.TR505_SAMPLES

        VintageDrumGenre.TR727_SAMPLES_BOOMBAP,
        VintageDrumGenre.TR727_SAMPLES_REGGAE,
        VintageDrumGenre.TR727_SAMPLES_HOUSE,
        VintageDrumGenre.TR727_SAMPLES_DANCEHALL -> VintageDrumGenre.TR727_SAMPLES

        else -> genre
    }

    fun normalizeGenreName(name: String?): String =
        parseGenreOrNull(name)?.name ?: name.orEmpty()

    fun resolveGenre(selected: VintageDrumGenre, rng: Random): VintageDrumGenre {
        val normalized = normalizeGenre(selected)
        if (normalized != VintageDrumGenre.ANY) return normalized
        return legacyWildcardBanks[rng.nextInt(legacyWildcardBanks.size)]
    }

    /**
     * Generates a curated 16-pad SP-404 kit aligned with 404BOOM's standard drum-engine layout
     * so `[PLAY GROOVE]` and `AsciiGrooveSequencer.forEngineLayout` hit the exact intended voices:
     *   0: Main Kick, 1: Alt Kick, 2: Main Snare, 3: Clap / Alt Snare,
     *   4: Closed HH, 5: Accented CHH / Sidestick / Timbale, 6: Open HH, 7: Rim / Clave / Alt Snare,
     *   8..10: High / Mid / Low Toms, 11: Cowbell / Agogo,
     *   12: Conga / Ghost Snare, 13: Shaker / Cabasa / Tambourine, 14: Ride, 15: Crash / China.
     */
    fun generateRandomKit(
        genre: VintageDrumGenre,
        rng: Random,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): Pair<VintageDrumGenre, List<KitPad>> {
        val resolved = resolveGenre(genre, rng)
        if (resolved.usesSampleBanks) {
            val machine = requireNotNull(resolved.machineGroup)
            val initialPads = if (resolved.isModern) emptySet() else activePadIndices
            val pads = when (machine) {
                VintageMachineGroup.LM2 -> LinnDrumSampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.DRUMULATOR ->
                    DrumulatorSampleBank.generateKit(resolved, initialPads, checkCancelled)
                VintageMachineGroup.RX5 ->
                    Rx5SampleBank.generateKit(resolved, initialPads, checkCancelled)
                VintageMachineGroup.TR505 ->
                    Tr505SampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.TR707 ->
                    Tr707SampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.TR727 ->
                    Tr727SampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.RZ1 ->
                    Rz1SampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.DRUMTRAKS ->
                    DrumtraksSampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.SP12 ->
                    Sp12SampleBank.generateKit(resolved, initialPads, checkCancelled)
                else -> OberheimSampleBank.generateKit(machine, initialPads, checkCancelled)
            }
            return resolved to if (resolved.isModern) {
                VintageSampleStyle.apply(resolved, pads, activePadIndices, checkCancelled)
            } else pads
        }
        val st = resolved.styleId
        val isDancehall = (st == 6)
        val isPhonk = (st == 4)
        val isTrapOrDrill = (st == 1 || st == 2)
        val presetIds: List<Int> = when (resolved.machineGroup) {
            VintageMachineGroup.DMX -> listOf(
                2, if (isDancehall || isPhonk || rng.nextBoolean()) 1 else 0, 5, 17, // 0..3: Kick A, Kick M/S, Snare A, Clap
                9, 10, 11, 18,                                                       // 4..7: CHH, CHH Acc, OHH, Rimshot
                6, 7, 8, 20,                                                         // 8..11: Tom H/M/L, Cowbell
                if (isDancehall || rng.nextBoolean()) 4 else 3,                      // 12: Ghost Snare M/S
                if (isDancehall) 19 else if (rng.nextBoolean()) 15 else 19,          // 13: Tambourine / Shaker
                if (isDancehall || rng.nextBoolean()) 13 else 12,                    // 14: Ride Loud / Soft
                14                                                                   // 15: Crash
            )
            VintageMachineGroup.LM2 -> listOf(
                21, 21, 22, 33, // 0..3: Bass Drum, Alt Bass, Snare, Hand Clap
                24, 23, 25, 31, // 4..7: Closed HH, Sidestick, Open HH, Cabasa
                26, 27, 28, 34, // 8..11: High/Mid/Low Toms, Cowbell
                29, 32, 36, 35  // 12..15: High Conga, Tambourine, Ride, Crash
            ).mapIndexed { idx, base ->
                if (idx == 12 && rng.nextBoolean()) 30 else base // Alternate High/Low Conga
            }
            VintageMachineGroup.R100 -> listOf(
                if (isPhonk) 39 else 37,                                                         // 0: Main Kick (BD3 Heavy for Phonk, BD1 Tight else)
                if (isTrapOrDrill || isDancehall) 39 else if (rng.nextBoolean()) 38 else 39,     // 1: Alt Kick (avoid 80s gated cavern BD2 in Trap/Drill/DH90)
                40, 53,                                                                          // 2..3: SD1 Crack, Handclap
                46, 59, 47, if (isDancehall) 60 else if (isTrapOrDrill) 42 else if (rng.nextBoolean()) 41 else 60, // 4..7: CHH, Timbale, OHH, Claves/SD
                43, 44, 45, if (isPhonk || isDancehall) 54 else if (rng.nextBoolean()) 54 else 56,                 // 8..11: Tom H/M/L, Cowbell (guaranteed Phonk/DH90) / Agogo
                if (isDancehall) 57 else if (rng.nextBoolean()) 57 else 42,                      // 12: Conga / SD3 Punch
                if (isDancehall) (if (rng.nextBoolean()) 58 else 55) else if (rng.nextBoolean()) 55 else 58,       // 13: Tambourine / Shaker
                if (rng.nextBoolean()) 50 else 51,                                               // 14: Ride 1 / Ride 2
                if (isDancehall) 48 else listOf(48, 49, 52)[rng.nextInt(3)]                      // 15: Crash 1 / Crash 2 / China
            )
            VintageMachineGroup.TR707 -> listOf(
                61, 62, 63, 71, 68, 64, 69, 70, 65, 66, 67, 72, 64, 73, 74, 75
            )
            VintageMachineGroup.TR727 -> listOf(
                80, 77, 81, 76, 85, 86, 88, 78, 79, 82, 87, 84, 83, 89, 87, 90
            )
            VintageMachineGroup.DX -> error("DX is a sample bank")
            VintageMachineGroup.DRUMULATOR -> error("Drumulator is a sample bank")
            VintageMachineGroup.RX5 -> error("RX5 is a sample bank")
            VintageMachineGroup.TR505 -> error("TR505 is a sample bank")
            VintageMachineGroup.RZ1 -> error("RZ1 is a sample bank")
            VintageMachineGroup.DRUMTRAKS -> error("Drumtraks is a sample bank")
            VintageMachineGroup.SP12 -> error("SP-12 is a sample bank")
            null -> listOf(
                listOf(2, 21, 37, 39)[rng.nextInt(4)],          // 0: Main Kick
                listOf(1, 38, 21)[rng.nextInt(3)],              // 1: Alt Kick
                listOf(5, 22, 40, 41)[rng.nextInt(4)],          // 2: Main Snare
                listOf(17, 33, 53)[rng.nextInt(3)],             // 3: Clap
                listOf(9, 24, 46)[rng.nextInt(3)],              // 4: Closed HH
                listOf(10, 23, 59)[rng.nextInt(3)],             // 5: CHH Acc / Sidestick / Timbale
                listOf(11, 25, 47)[rng.nextInt(3)],             // 6: Open HH
                listOf(18, 23, 60)[rng.nextInt(3)],             // 7: Rimshot / Sidestick / Claves
                listOf(6, 26, 43)[rng.nextInt(3)],              // 8: High Tom
                listOf(7, 27, 44)[rng.nextInt(3)],              // 9: Mid Tom
                listOf(8, 28, 45)[rng.nextInt(3)],              // 10: Low Tom
                listOf(20, 34, 54, 56)[rng.nextInt(4)],         // 11: Cowbell / Agogo
                listOf(4, 29, 30, 57)[rng.nextInt(4)],          // 12: Ghost Snare / Conga
                listOf(15, 31, 19, 32, 55, 58)[rng.nextInt(6)], // 13: Shaker / Cabasa / Tambourine
                listOf(13, 36, 50, 51)[rng.nextInt(4)],         // 14: Ride
                listOf(14, 35, 48, 52)[rng.nextInt(4)]          // 15: Crash / China
            )
        }

        val pads = ArrayList<KitPad>(16)
        for (i in 0 until 16) {
            checkCancelled()
            val pid = presetIds[i]
            val info = presetInfo(pid)
            val seed = rng.nextInt(1, Int.MAX_VALUE)
            val isModern = resolved.isModern
            val ghostSnare = resolved.machineGroup == VintageMachineGroup.TR707 && i == 12

            // Slight tasteful variation in Modern Mode; 100% pure hardware calibration in Original Mode
            val pitchJitter = if (isModern) (rng.nextFloat() * 2f - 1f) * 1.5f else 0f
            val decayJitter = if (isModern) 0.90f + rng.nextFloat() * 0.25f else 1f
            val patch = VintageDrumPatch(
                presetId = pid,
                machineId = info.machineId,
                modernMode = isModern,
                modernStyle = resolved.styleId,
                pitchSemitones = pitchJitter,
                decayScale = decayJitter,
                level = if (ghostSnare) 0.62f else 0.95f,
                seed = seed
            ).validated()

            val pcm = if (i in activePadIndices) render(patch, velocity = 127, checkCancelled = checkCancelled) else ShortArray(0)
            pads.add(
                KitPad(
                    padIndex = i,
                    name = if (ghostSnare) "707 SD2 GHOST" else info.padLabel,
                    pcm = pcm,
                    muteGroup = info.muteGroup,
                    vintageDrumPatch = patch
                )
            )
        }
        return resolved to pads
    }

    private fun renderSampleBank(
        patch: VintageDrumPatch,
        velocity: Int = 127,
        checkCancelled: () -> Unit
    ): FloatArray {
        val out = when {
            LinnDrumSampleBank.contains(patch.presetId) ->
                LinnDrumSampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            DrumulatorSampleBank.contains(patch.presetId) ->
                DrumulatorSampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Rx5SampleBank.contains(patch.presetId) ->
                Rx5SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr505SampleBank.contains(patch.presetId) ->
                Tr505SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr707SampleBank.contains(patch.presetId) ->
                Tr707SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr727SampleBank.contains(patch.presetId) ->
                Tr727SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Rz1SampleBank.contains(patch.presetId) ->
                Rz1SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            DrumtraksSampleBank.contains(patch.presetId) ->
                DrumtraksSampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Sp12SampleBank.contains(patch.presetId) ->
                Sp12SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            else -> OberheimSampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
        }
        VintageDacDsp.applyVelocityInPlace(out, OfflineRenderRate.current, velocity)
        return out
    }

    fun renderFloat(
        patch: VintageDrumPatch,
        velocity: Int = 127,
        checkCancelled: () -> Unit = {}
    ): FloatArray {
        checkCancelled()
        val p = patch.validated()
        if (p.usesSampleBank) return renderSampleBank(p, velocity, checkCancelled)
        val velNorm = (velocity.coerceIn(1, 127) / 127f).coerceIn(0.05f, 1f)
        val sr = OfflineRenderRate.current.toFloat()
        val info = presetInfo(p.presetId)
        val styleDecayBoost = if (p.modernMode && info.familyId == 0 && p.modernStyle in setOf(1, 2, 4)) 3.2f else 1.4f
        val estSec = ((info.nominalDecayMs * p.decayScale * styleDecayBoost + p.releaseMs + 280f) / 1000f).coerceIn(0.20f, 3.5f)
        val maxFrames = (estSec * sr).roundToInt().coerceIn(2048, (sr * 3.5f).roundToInt())

        if (NativeVdeAudio.isAvailable) {
            val nativeFloat = NativeVdeAudio.nativeRenderPresetFloat(
                presetId = p.presetId,
                sampleRateHz = sr,
                mode = if (p.modernMode) 1 else 0,
                styleId = p.modernStyle,
                modernParams = p.toNativeModernParams(),
                velocity = velNorm,
                pan = 0f,
                seed = p.seed,
                // Native rendering stops when the voice ends. The Kotlin metadata only estimates
                // decay and does not include calibrated EPROM gates or effects tails.
                maxFrames = (sr * 3.5f).roundToInt(),
                outStereo = false
            )
            if (nativeFloat != null && nativeFloat.isNotEmpty()) {
                val g = p.level.coerceIn(0.05f, 1f)
                if (g < 0.995f) {
                    for (i in nativeFloat.indices) nativeFloat[i] *= g
                }
                return nativeFloat
            }
        }
        val shorts = renderJvmFallback(p, info, velNorm, sr.toDouble(), maxFrames, checkCancelled)
        return OfflineFloatAdmission.floats(shorts.size) { shorts[it] / 32768f }
    }

    fun render(
        patch: VintageDrumPatch,
        velocity: Int = 127,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        checkCancelled()
        val p = patch.validated()
        if (p.usesSampleBank) {
            val samples = renderSampleBank(p, velocity, checkCancelled)
            return OfflineFloatAdmission.shorts(samples.size) {
                (samples[it] * 32768f).roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        val velNorm = (velocity.coerceIn(1, 127) / 127f).coerceIn(0.05f, 1f)
        val sr = OfflineRenderRate.current.toFloat()
        val info = presetInfo(p.presetId)
        val styleDecayBoost = if (p.modernMode && info.familyId == 0 && p.modernStyle in setOf(1, 2, 4)) 3.2f else 1.4f
        val estSec = ((info.nominalDecayMs * p.decayScale * styleDecayBoost + p.releaseMs + 280f) / 1000f).coerceIn(0.20f, 3.5f)
        val maxFrames = (estSec * sr).roundToInt().coerceIn(2048, (sr * 3.5f).roundToInt())

        if (NativeVdeAudio.isAvailable) {
            val nativePcm = NativeVdeAudio.nativeRenderPreset(
                presetId = p.presetId,
                sampleRateHz = sr,
                mode = if (p.modernMode) 1 else 0,
                styleId = p.modernStyle,
                modernParams = p.toNativeModernParams(),
                velocity = velNorm,
                pan = 0f,
                seed = p.seed,
                maxFrames = (sr * 3.5f).roundToInt(),
                outStereo = false
            )
            if (nativePcm != null && nativePcm.isNotEmpty()) {
                return applyLevel(nativePcm, p.level)
            }
        }
        // Pure sample-free mathematical fallback for host JVM tests (when Android .so is not loaded)
        return renderJvmFallback(p, info, velNorm, sr.toDouble(), maxFrames, checkCancelled)
    }

    private fun applyLevel(pcm: ShortArray, level: Float): ShortArray {
        if (level >= 0.995f) return pcm
        val g = level.coerceIn(0.05f, 1f)
        return ShortArray(pcm.size) { i ->
            (pcm[i] * g).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }

    /** Sample-free lightweight JVM mirror for host unit tests without Android NDK `.so`. */
    private fun renderJvmFallback(
        p: VintageDrumPatch,
        info: VintagePresetInfo,
        velNorm: Float,
        sr: Double,
        maxFrames: Int,
        checkCancelled: () -> Unit
    ): ShortArray {
        val sourceSeed = if (!p.modernMode && info.machineId in 3..4) {
            val sourceId = when (info.id) {
                62 -> 61 // second kick
                69 -> 68 // open hi-hat
                88 -> 87 // long whistle
                else -> info.id
            }
            (sourceId * 2654435761L).toInt()
        } else {
            p.seed xor (p.presetId * 2654435761L).toInt()
        }
        val rng = Random(sourceSeed)
        val pitchMult = if (p.modernMode) 2.0.pow(p.pitchSemitones / 12.0) else 1.0
        val baseHz = (info.nominalHz * pitchMult).coerceIn(24.0, sr * 0.42)
        val decaySec = ((info.nominalDecayMs * (if (p.modernMode) p.decayScale else 1f)) / 1000.0).coerceIn(0.02, 2.5)
        val len = ((decaySec * 1.4) * sr).roundToInt().coerceIn(2048, maxFrames)
        val out = ShortArray(len)

        var phase = 0.0
        var phase2 = 0.0
        val gain = velNorm * p.level
        val sat = 1.0 + (if (p.modernMode) p.saturation * 2.5 else 0.35)
        val isNoiseFamily = info.familyId in setOf(1, 3, 4, 6)

        for (i in 0 until len) {
            if ((i and 2047) == 0) checkCancelled()
            val t = i / sr
            val env = exp(-6.907755 * t / decaySec)
            val pitchEnv = if (info.familyId == 0 || info.familyId == 2) 1.0 + 2.5 * exp(-t / 0.006) else 1.0
            val instHz = (baseHz * pitchEnv).coerceAtMost(sr * 0.45)
            phase += 2.0 * PI * instHz / sr
            phase2 += 2.0 * PI * (instHz * 1.498) / sr
            val tone = sin(phase) * 0.7 + sin(phase2) * 0.3
            val noise = (rng.nextDouble() * 2.0 - 1.0)
            val raw = when {
                info.familyId == 0 -> tone * env + noise * exp(-t / 0.004) * 0.25
                isNoiseFamily -> (tone * 0.32 + noise * 0.68) * env
                else -> (tone * 0.85 + noise * 0.15) * env
            }
            val shaped = tanh(raw * sat) * gain
            val idx = if (p.modernMode && p.reverse) (len - 1 - i) else i
            out[idx] = (shaped.coerceIn(-1.0, 1.0) * 32767.0).roundToInt().toShort()
        }
        return out
    }
}
