package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

enum class HybridKitGenre(
    val label: String,
    val shortLabel: String = label,
    val tagline: String = ""
) {
    ANY("Any Hybrid Fusion (Wildcard)", "Any Hybrid", "Surprise cross-engine 7-synth drum & percussion fusion"),
    ACID_TECHNO_HYBRID("Acid Rave: 303 + 909 + FM + WST", "Acid Hybrid", "303 squelch sub, 909 kick, acid clave, LPG zap & china trash"),
    AMAPIANO_AFRO_HYBRID("Afro/Log: MDL + 808 + WST + ADD", "Afro Hybrid", "Log-drum 808, 292 cabasa, hollow log tom & additive spec bell"),
    BOOMBAP_90S_HYBRID("90s Dusty: VA + MDL + 808 + WST", "90s Hybrid", "12-bit VA punch, brush ghost snares, FM cabasa & tape 292 plonk"),
    DANCEHALL_90S_HYBRID("90s Dancehall: VA + 808 + MDL + CHP", "90s Dancehall", "Punchy riddim kick/snare, 808 yard weight, timbale, chip siren & FM zap"),
    DNB_JUNGLE_HYBRID("DnB/Jungle: 808 + FM + VA + WST", "DnB Hybrid", "Reese 808, break ghost snares, FM cabasa, folded perc & ride"),
    DUB_SOUNDSYSTEM_HYBRID("Dub Yard: 808 + WST + VA + ADD", "Dub Hybrid", "Heavy dub sub, Serge ghost, caxixi, nyabinghi tom & bronze gong"),
    HYPER_GLITCH_HYBRID("Hyper/Glitch: CHP + FM + MDL + 808", "Glitch Hyb", "Wavefold 808, hyper ghosts, 7-bit hats, SID ring perc & cowbell"),
    INDUSTRIAL_HYBRID("Industrial: FM + MDL + CHP + ADD", "Ind Hybrid", "Heavy FM kicks, grit ghost, metal rattle, SID perc & bronze gong"),
    PHONK_MEMPHIS_HYBRID("Phonk Memphis: 808 + VA + FM + CHP", "Phonk Hyb", "Phonk 808, roll snare, phonk wood, Memphis perc & trap crash"),
    TRAP_DRILL_HYBRID("Trap/Drill: 808 + VA + FM + CHP + ADD", "Trap Hybrid", "808 subs, VA hats, FM ghosts, 3-bit shaker, FM perc & spec bell"),
    UKG_2STEP_HYBRID("UKG 2-Step: 808 + VA + MDL + WST", "UKG Hybrid", "Organ-sub 808, 2-step ghost snares, caxixi, agogo & 292 ride")
}

object HybridKitGenerator {

    fun resolveGenre(genre: HybridKitGenre, random: Random = Random.Default): HybridKitGenre {
        if (genre != HybridKitGenre.ANY) return genre
        val candidates = HybridKitGenre.entries.filter { it != HybridKitGenre.ANY }
        return candidates[random.nextInt(candidates.size)]
    }

    /**
     * Synthesizes a 16-pad Hybrid Bank by combining drum & percussion voices across all 7 synthesis engines:
     * - Pads 01..02: 808 Sub Bass Root + Expressive Pitch Slide (`Sub808Synth`)
     * - Pads 03..04: Punchy Kick + Snare/Clap (`DrumSynth` / `FmDrumSynth`)
     * - Pads 05..07: Closed / Pedal / Open Hats in Mute Group 1 (`DrumSynth` / `ChipDrumSynth`)
     * - Pad 08: Rimshot / Sidestick (`ModalDrumSynth` / `ChipDrumSynth`)
     * - Pads 09..10: Organic Conga / Talking Drum / Tom (`ModalDrumSynth`)
     * - Pads 11..12: Signature Perc / Clang / Cowbell (`FmDrumSynth` / `ChipDrumSynth` / `WestCoastDrumSynth` / `ModalDrumSynth`)
     * - Pads 13..16: Genre-routed Cross-Engine Ghost Snare, Shaker/Woodblock, Perc/Tom/Zap, and Cymbal/Bell/Gong (`VA`, `FM`, `MDL`, `CHP`, `ADD`, `WST`)
     */
    fun generateRandomHybridKit(
        genre: HybridKitGenre = HybridKitGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val target = resolveGenre(genre, random)

        val (vaFlavor, subGenre, fmGenre, modalGenre, chipGenre, additiveGenre, westCoastGenre) = when (target) {
            HybridKitGenre.ACID_TECHNO_HYBRID -> HybridBlueprint(
                KitFlavor.ACID_RAVE, Sub808Genre.ACID_303, FmDrumGenre.INDUSTRIAL_CLANG,
                ModalDrumGenre.INDUSTRIAL_PIPE, ChipDrumGenre.SID_C64, AdditiveDrumGenre.LASER_SPECTRAL,
                WestCoastGenre.LIQUID_ACID_FOLD
            )
            HybridKitGenre.PHONK_MEMPHIS_HYBRID -> HybridBlueprint(
                KitFlavor.PHONK_DRIFT, Sub808Genre.PHONK_DRIFT, FmDrumGenre.DIGITONE_CLUB,
                ModalDrumGenre.NEO_SOUL_WOOD, ChipDrumGenre.CHIP_PHONK, AdditiveDrumGenre.DRILL_BELL_DARK,
                WestCoastGenre.COMPLEX_LASER_TRAP
            )
            HybridKitGenre.TRAP_DRILL_HYBRID -> HybridBlueprint(
                KitFlavor.TRAP_DRILL, Sub808Genre.TRAP_DRILL, FmDrumGenre.DIGITONE_CLUB,
                ModalDrumGenre.NEO_SOUL_WOOD, ChipDrumGenre.CHIP_PHONK, AdditiveDrumGenre.DRILL_BELL_DARK,
                WestCoastGenre.COMPLEX_LASER_TRAP
            )
            HybridKitGenre.UKG_2STEP_HYBRID -> HybridBlueprint(
                KitFlavor.UK_GARAGE, Sub808Genre.UK_GARAGE, FmDrumGenre.DUB_TECHNO_STAB,
                ModalDrumGenre.AMAPIANO_LOG, ChipDrumGenre.MEGA_DRIVE_PSG, AdditiveDrumGenre.CRYSTAL_GLASS,
                WestCoastGenre.BUCHLA_BONGO
            )
            HybridKitGenre.AMAPIANO_AFRO_HYBRID -> HybridBlueprint(
                KitFlavor.AMAPIANO_LOG, Sub808Genre.AMAPIANO_LOG, FmDrumGenre.AMBIENT_BELL,
                ModalDrumGenre.AFRO_TALKING, ChipDrumGenre.GAMEBOY_DMG, AdditiveDrumGenre.HOLLOW_CHIME,
                WestCoastGenre.DON_CONGA
            )
            HybridKitGenre.INDUSTRIAL_HYBRID -> HybridBlueprint(
                KitFlavor.TECHNO_CLUB, Sub808Genre.TECHNO_RUMBLE, FmDrumGenre.INDUSTRIAL_CLANG,
                ModalDrumGenre.INDUSTRIAL_PIPE, ChipDrumGenre.HYPER_CHIP, AdditiveDrumGenre.WAREHOUSE_CLANK,
                WestCoastGenre.WEST_INDUSTRIAL
            )
            HybridKitGenre.HYPER_GLITCH_HYBRID -> HybridBlueprint(
                KitFlavor.RAGE_HYPER, Sub808Genre.RAGE_HYPER, FmDrumGenre.GLITCH_IDM,
                ModalDrumGenre.CARIBBEAN_STEEL, ChipDrumGenre.HYPER_CHIP, AdditiveDrumGenre.IDM_PARTIAL_GLITCH,
                WestCoastGenre.VACTROL_GLITCH
            )
            HybridKitGenre.BOOMBAP_90S_HYBRID -> HybridBlueprint(
                KitFlavor.BOOM_BAP, Sub808Genre.BOOM_BAP, FmDrumGenre.DX_80S_ELECTRO,
                ModalDrumGenre.NEO_SOUL_WOOD, ChipDrumGenre.GAMEBOY_DMG, AdditiveDrumGenre.SYNTH_ORGAN_BASS,
                WestCoastGenre.TAPE_MODULAR_LOFI
            )
            HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID -> HybridBlueprint(
                KitFlavor.DUB_REGGAE, Sub808Genre.DUB_REGGAE, FmDrumGenre.DUB_TECHNO_STAB,
                ModalDrumGenre.DUB_ROOTS, ChipDrumGenre.GAMEBOY_DMG, AdditiveDrumGenre.DUB_CHORD_PARTIAL,
                WestCoastGenre.SERGE_MODULAR
            )
            HybridKitGenre.DANCEHALL_90S_HYBRID -> HybridBlueprint(
                KitFlavor.DANCEHALL_90S, Sub808Genre.DANCEHALL_90S, FmDrumGenre.DANCEHALL_90S,
                ModalDrumGenre.DANCEHALL_90S, ChipDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.DANCEHALL_90S,
                WestCoastGenre.DANCEHALL_90S
            )
            HybridKitGenre.DNB_JUNGLE_HYBRID -> HybridBlueprint(
                KitFlavor.DNB_JUNGLE, Sub808Genre.DNB_ROLLER, FmDrumGenre.LIQUID_DNB,
                ModalDrumGenre.TABLA_INDIAN, ChipDrumGenre.FOOTWORK_8BIT, AdditiveDrumGenre.AMBIENT_SHIMMER,
                WestCoastGenre.CLUB_WEST_GROOVE
            )
            HybridKitGenre.ANY -> error("Unreachable")
        }

        val useFmKick = target in setOf(HybridKitGenre.INDUSTRIAL_HYBRID, HybridKitGenre.HYPER_GLITCH_HYBRID)
        val useFmSnare = target in setOf(HybridKitGenre.INDUSTRIAL_HYBRID, HybridKitGenre.ACID_TECHNO_HYBRID)
        val useChipHat = target in setOf(
            HybridKitGenre.HYPER_GLITCH_HYBRID,
            HybridKitGenre.TRAP_DRILL_HYBRID,
            HybridKitGenre.ACID_TECHNO_HYBRID,
            HybridKitGenre.INDUSTRIAL_HYBRID
        )
        val useChipRim = target in setOf(HybridKitGenre.HYPER_GLITCH_HYBRID, HybridKitGenre.PHONK_MEMPHIS_HYBRID)
        val useChipPerc = target in setOf(
            HybridKitGenre.TRAP_DRILL_HYBRID, HybridKitGenre.HYPER_GLITCH_HYBRID,
            HybridKitGenre.PHONK_MEMPHIS_HYBRID, HybridKitGenre.INDUSTRIAL_HYBRID, HybridKitGenre.DANCEHALL_90S_HYBRID
        )
        val useWstPerc = !useChipPerc && target in setOf(HybridKitGenre.ACID_TECHNO_HYBRID, HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID, HybridKitGenre.BOOMBAP_90S_HYBRID)

        // Genre-routed engine assignments for Pads 13..16 (indices 12..15), all drums & percussion
        val pad12Engine = when (target) {
            HybridKitGenre.BOOMBAP_90S_HYBRID, HybridKitGenre.PHONK_MEMPHIS_HYBRID, HybridKitGenre.UKG_2STEP_HYBRID, HybridKitGenre.DANCEHALL_90S_HYBRID -> "VA"
            HybridKitGenre.HYPER_GLITCH_HYBRID -> "CHP"
            HybridKitGenre.AMAPIANO_AFRO_HYBRID -> "MDL"
            HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID -> "WST"
            else -> "FM"
        }
        val pad13Engine = when (target) {
            HybridKitGenre.PHONK_MEMPHIS_HYBRID, HybridKitGenre.ACID_TECHNO_HYBRID -> "VA"
            HybridKitGenre.HYPER_GLITCH_HYBRID, HybridKitGenre.TRAP_DRILL_HYBRID -> "CHP"
            HybridKitGenre.DNB_JUNGLE_HYBRID, HybridKitGenre.BOOMBAP_90S_HYBRID -> "FM"
            HybridKitGenre.AMAPIANO_AFRO_HYBRID -> "WST"
            else -> "MDL"
        }
        val pad14Engine = when (target) {
            HybridKitGenre.BOOMBAP_90S_HYBRID, HybridKitGenre.UKG_2STEP_HYBRID, HybridKitGenre.PHONK_MEMPHIS_HYBRID -> "VA"
            HybridKitGenre.TRAP_DRILL_HYBRID, HybridKitGenre.DANCEHALL_90S_HYBRID -> "FM"
            HybridKitGenre.AMAPIANO_AFRO_HYBRID, HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID -> "MDL"
            HybridKitGenre.ACID_TECHNO_HYBRID, HybridKitGenre.DNB_JUNGLE_HYBRID -> "WST"
            else -> "CHP"
        }
        val pad15Engine = when (target) {
            HybridKitGenre.BOOMBAP_90S_HYBRID, HybridKitGenre.PHONK_MEMPHIS_HYBRID -> "VA"
            HybridKitGenre.DNB_JUNGLE_HYBRID, HybridKitGenre.ACID_TECHNO_HYBRID -> "FM"
            HybridKitGenre.UKG_2STEP_HYBRID -> "WST"
            HybridKitGenre.HYPER_GLITCH_HYBRID -> "CHP"
            else -> "ADD"
        }

        val vaNeeded = buildSet {
            if (!useFmKick && 2 in activePadIndices) add(2)
            if (!useFmSnare && 3 in activePadIndices) add(3)
            if (!useChipHat && 4 in activePadIndices) add(4)
            if (5 in activePadIndices) add(5)
            if (6 in activePadIndices) add(6)
            if (12 in activePadIndices && pad12Engine == "VA") add(12)
            if (13 in activePadIndices && pad13Engine == "VA") add(13)
            if (14 in activePadIndices && pad14Engine == "VA") add(14)
            if (15 in activePadIndices && pad15Engine == "VA") add(15)
        }
        val subNeeded = buildSet {
            if (0 in activePadIndices) add(0)
            if (1 in activePadIndices) add(12)
        }
        val fmNeeded = buildSet {
            if (useFmKick && 2 in activePadIndices) add(0)
            if (useFmSnare && 3 in activePadIndices) add(2)
            if (10 in activePadIndices) add(11)
            if (12 in activePadIndices && pad12Engine == "FM") add(12)
            if (13 in activePadIndices && pad13Engine == "FM") add(13)
            if (14 in activePadIndices && pad14Engine == "FM") add(14)
            if (15 in activePadIndices && pad15Engine == "FM") add(15)
        }
        val modalNeeded = buildSet {
            if (!useChipRim && 7 in activePadIndices) add(7)
            if (8 in activePadIndices) add(8)
            if (9 in activePadIndices) add(9)
            if (!useChipPerc && !useWstPerc && 11 in activePadIndices) add(10)
            if (12 in activePadIndices && pad12Engine == "MDL") add(12)
            if (13 in activePadIndices && pad13Engine == "MDL") add(13)
            if (14 in activePadIndices && pad14Engine == "MDL") add(14)
            if (15 in activePadIndices && pad15Engine == "MDL") add(15)
        }
        val chipNeeded = buildSet {
            if (useChipHat && 4 in activePadIndices) add(4)
            if (useChipRim && 7 in activePadIndices) add(7)
            if (useChipPerc && 11 in activePadIndices) add(10)
            if (12 in activePadIndices && pad12Engine == "CHP") add(12)
            if (13 in activePadIndices && pad13Engine == "CHP") add(13)
            if (14 in activePadIndices && pad14Engine == "CHP") add(14)
            if (15 in activePadIndices && pad15Engine == "CHP") add(15)
        }
        val addNeeded = buildSet {
            if (15 in activePadIndices && pad15Engine == "ADD") add(11)
        }
        val wstNeeded = buildSet {
            if (useWstPerc && 11 in activePadIndices) add(10)
            if (12 in activePadIndices && pad12Engine == "WST") add(12)
            if (13 in activePadIndices && pad13Engine == "WST") add(13)
            if (14 in activePadIndices && pad14Engine == "WST") add(14)
            if (15 in activePadIndices && pad15Engine == "WST") add(15)
        }

        checkCancelled()
        val vaKit = KitGenerator.generateRandomKit(vaFlavor, rootNote, scale, random, vaNeeded, checkCancelled)
        val subKit = Sub808KitGenerator.generateRandom808Kit(subGenre, rootNote, scale, random, subNeeded, checkCancelled)
        val fmKit = FmDrumSynth.generateRandomFmKit(fmGenre, rootNote, scale, random, fmNeeded, checkCancelled)
        val modalKit = ModalDrumSynth.generateRandomModalKit(modalGenre, rootNote, scale, random, modalNeeded, checkCancelled)
        val chipKit = ChipDrumSynth.generateRandomChipKit(chipGenre, rootNote, scale, random, chipNeeded, checkCancelled)
        val addKit = AdditiveDrumSynth.generateRandomAdditiveKit(additiveGenre, rootNote, scale, random, addNeeded, checkCancelled)
        val wstKit = WestCoastDrumSynth.generateRandomWestCoastKit(westCoastGenre, rootNote, scale, random, wstNeeded, checkCancelled)

        fun pickUpperPad(targetIdx: Int, engineTag: String, srcIdx: Int = targetIdx): KitPad = when (engineTag) {
            "VA" -> vaKit[srcIdx].copy(padIndex = targetIdx, name = "VA:${vaKit[srcIdx].name}")
            "MDL" -> modalKit[srcIdx].copy(padIndex = targetIdx, name = "MDL:${modalKit[srcIdx].name}")
            "CHP" -> chipKit[srcIdx].copy(padIndex = targetIdx, name = "CHP:${chipKit[srcIdx].name}")
            "ADD" -> addKit[11].copy(padIndex = targetIdx, name = "ADD:${addKit[11].name}")
            "WST" -> wstKit[srcIdx].copy(padIndex = targetIdx, name = "WST:${wstKit[srcIdx].name}")
            else -> fmKit[srcIdx].copy(padIndex = targetIdx, name = "FM:${fmKit[srcIdx].name}")
        }

        // Note: each sub-engine already normalizes active pads via matchHeadroom(-15 dBFS),
        // and KitShaper.shapeKit applies the final kit-wide normalization pass.
        return listOf(
            // 01-02: 808 Sub Root + Pitch Slide
            subKit[0].copy(padIndex = 0, muteGroup = ChokeGroups.BASS, name = "808:${subKit[0].name}"),
            subKit[12].copy(padIndex = 1, muteGroup = ChokeGroups.BASS, name = "808:${subKit[12].name}"),
            // 03-04: Kick + Snare from VA or FM
            if (useFmKick) {
                fmKit[0].copy(padIndex = 2, name = "FM:${fmKit[0].name}")
            } else {
                vaKit[2].copy(padIndex = 2, name = "VA:${vaKit[2].name}")
            },
            if (useFmSnare) {
                fmKit[2].copy(padIndex = 3, name = "FM:${fmKit[2].name}")
            } else {
                vaKit[3].copy(padIndex = 3, name = "VA:${vaKit[3].name}")
            },
            // 05-07: Hats (Mute Group 1) from Chip or VA
            if (useChipHat) {
                chipKit[4].copy(padIndex = 4, muteGroup = 1, name = "CHP:${chipKit[4].name}")
            } else {
                vaKit[4].copy(padIndex = 4, muteGroup = 1, name = "VA:${vaKit[4].name}")
            },
            vaKit[5].copy(padIndex = 5, muteGroup = 1, name = "VA:${vaKit[5].name}"),
            vaKit[6].copy(padIndex = 6, muteGroup = 1, name = "VA:${vaKit[6].name}"),
            // 08: Rimshot from Modal or Chip
            if (useChipRim) {
                chipKit[7].copy(padIndex = 7, name = "CHP:${chipKit[7].name}")
            } else {
                modalKit[7].copy(padIndex = 7, name = "MDL:${modalKit[7].name}")
            },
            // 09-10: Organic World / Pitch-Bend Percussion from Modal
            modalKit[8].copy(padIndex = 8, name = "MDL:${modalKit[8].name}"),
            modalKit[9].copy(padIndex = 9, name = "MDL:${modalKit[9].name}"),
            // 11-12: Signature Perc / Clang / Cowbell from FM & Chip/WestCoast/Modal
            fmKit[11].copy(padIndex = 10, name = "FM:${fmKit[11].name}"),
            when {
                useChipPerc -> chipKit[10].copy(padIndex = 11, name = "CHP:${chipKit[10].name}")
                useWstPerc -> wstKit[10].copy(padIndex = 11, name = "WST:${wstKit[10].name}")
                else -> modalKit[10].copy(padIndex = 11, name = "MDL:${modalKit[10].name}")
            },
            // 13-16: Genre-routed Cross-Engine Drum & Percussion Voices from VA, FM, Modal, Chip, Additive, and West-Coast
            pickUpperPad(12, pad12Engine),
            pickUpperPad(13, pad13Engine),
            pickUpperPad(14, pad14Engine),
            pickUpperPad(15, pad15Engine)
        )
    }

    private data class HybridBlueprint(
        val va: KitFlavor,
        val sub: Sub808Genre,
        val fm: FmDrumGenre,
        val modal: ModalDrumGenre,
        val chip: ChipDrumGenre,
        val additive: AdditiveDrumGenre,
        val wst: WestCoastGenre
    )
}
