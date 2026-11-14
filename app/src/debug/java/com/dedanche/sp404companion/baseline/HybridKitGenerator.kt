package com.dedanche.sp404companion.baseline

import kotlin.random.Random

enum class HybridKitGenre(
    val label: String,
    val shortLabel: String = label,
    val tagline: String = ""
) {
    ANY("Any Hybrid Fusion (Wildcard)", "Any Hybrid", "Surprise cross-engine 5-synth fusion bank"),
    ACID_TECHNO_HYBRID("Acid Rave: 303 + 909 + FM + SID", "Acid Hybrid", "303 squelch sub, 909 kick, FM snare/clang & SID hats"),
    AMAPIANO_AFRO_HYBRID("Afro/Log: MDL + 808 + FM", "Afro Hybrid", "Log-drum 808, talking drum, shakers & FM glass bells"),
    BOOMBAP_90S_HYBRID("90s Dusty: VA + MDL + 808 + FM", "90s Hybrid", "12-bit VA punch, brush claps, sub 808 & FM stabs"),
    DNB_JUNGLE_HYBRID("DnB/Jungle: 808 + FM + VA + MDL", "DnB Hybrid", "Reese 808, break snares, liquid FM toms & modal rides"),
    DUB_SOUNDSYSTEM_HYBRID("Dub Yard: 808 + MDL + VA + FM", "Dub Hybrid", "Heavy dub sub, rimshot, nyabinghi congas & dub chord"),
    HYPER_GLITCH_HYBRID("Hyper/Glitch: CHP + FM + MDL + 808", "Glitch Hyb", "Wavefold 808, FM kicks, 7-bit hats & glitch stabs"),
    INDUSTRIAL_HYBRID("Industrial: FM + MDL + VA", "Ind Hybrid", "Heavy FM kicks, metallic pipe clangs & industrial hats"),
    PHONK_MEMPHIS_HYBRID("Phonk Memphis: 808 + VA + FM + CHP", "Phonk Hyb", "Phonk 808, VA kick, FM cowbell, chip perc & VA clap"),
    TRAP_DRILL_HYBRID("Trap/Drill: 808 + VA + FM + CHP", "Trap Hybrid", "808 subs, VA hats, FM bells & 8-bit zaps"),
    UKG_2STEP_HYBRID("UKG 2-Step: 808 + VA + MDL + FM", "UKG Hybrid", "Organ-sub 808, skippy VA hats, modal rims & FM chords")
}

object HybridKitGenerator {

    fun resolveGenre(genre: HybridKitGenre, random: Random = Random.Default): HybridKitGenre {
        if (genre != HybridKitGenre.ANY) return genre
        val candidates = HybridKitGenre.entries.filter { it != HybridKitGenre.ANY }
        return candidates[random.nextInt(candidates.size)]
    }

    /**
     * Synthesizes a 16-pad Hybrid Bank by combining voices across the 5 synthesis engines:
     * - Pads 01..02: 808 Sub Bass Root + Expressive Pitch Slide (`Sub808Synth`)
     * - Pads 03..04: Punchy Kick + Snare/Clap (`DrumSynth` / `FmDrumSynth`)
     * - Pads 05..07: Closed / Pedal / Open Hats in Mute Group 1 (`DrumSynth` / `ChipDrumSynth` / `FmDrumSynth`)
     * - Pad 08: Rimshot / Sidestick (`ModalDrumSynth` / `ChipDrumSynth`)
     * - Pads 09..10: Organic Conga / Talking Drum / Tom (`ModalDrumSynth`)
     * - Pads 11..12: Signature Perc / Clang / Cowbell (`FmDrumSynth` / `ChipDrumSynth` / `ModalDrumSynth`)
     * - Pads 13..16: 4 Scale-Quantized Melodic Stabs/Bells/Plucks across `FM`, `MDL`, and `CHIP`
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

        val (vaFlavor, subGenre, fmGenre, modalGenre, chipGenre) = when (target) {
            HybridKitGenre.ACID_TECHNO_HYBRID -> HybridBlueprint(
                KitFlavor.ACID_RAVE, Sub808Genre.ACID_303, FmDrumGenre.INDUSTRIAL_CLANG,
                ModalDrumGenre.INDUSTRIAL_PIPE, ChipDrumGenre.SID_C64
            )
            HybridKitGenre.PHONK_MEMPHIS_HYBRID -> HybridBlueprint(
                KitFlavor.PHONK_DRIFT, Sub808Genre.PHONK_DRIFT, FmDrumGenre.DIGITONE_CLUB,
                ModalDrumGenre.NEO_SOUL_WOOD, ChipDrumGenre.CHIP_PHONK
            )
            HybridKitGenre.TRAP_DRILL_HYBRID -> HybridBlueprint(
                KitFlavor.TRAP_DRILL, Sub808Genre.TRAP_DRILL, FmDrumGenre.DIGITONE_CLUB,
                ModalDrumGenre.NEO_SOUL_WOOD, ChipDrumGenre.CHIP_PHONK
            )
            HybridKitGenre.UKG_2STEP_HYBRID -> HybridBlueprint(
                KitFlavor.UK_GARAGE, Sub808Genre.UK_GARAGE, FmDrumGenre.DUB_TECHNO_STAB,
                ModalDrumGenre.AMAPIANO_LOG, ChipDrumGenre.MEGA_DRIVE_PSG
            )
            HybridKitGenre.AMAPIANO_AFRO_HYBRID -> HybridBlueprint(
                KitFlavor.AMAPIANO_LOG, Sub808Genre.AMAPIANO_LOG, FmDrumGenre.AMBIENT_BELL,
                ModalDrumGenre.AFRO_TALKING, ChipDrumGenre.GAMEBOY_DMG
            )
            HybridKitGenre.INDUSTRIAL_HYBRID -> HybridBlueprint(
                KitFlavor.TECHNO_CLUB, Sub808Genre.TECHNO_RUMBLE, FmDrumGenre.INDUSTRIAL_CLANG,
                ModalDrumGenre.INDUSTRIAL_PIPE, ChipDrumGenre.HYPER_CHIP
            )
            HybridKitGenre.HYPER_GLITCH_HYBRID -> HybridBlueprint(
                KitFlavor.RAGE_HYPER, Sub808Genre.RAGE_HYPER, FmDrumGenre.GLITCH_IDM,
                ModalDrumGenre.CARIBBEAN_STEEL, ChipDrumGenre.HYPER_CHIP
            )
            HybridKitGenre.BOOMBAP_90S_HYBRID -> HybridBlueprint(
                KitFlavor.BOOM_BAP, Sub808Genre.BOOM_BAP, FmDrumGenre.DX_80S_ELECTRO,
                ModalDrumGenre.NEO_SOUL_WOOD, ChipDrumGenre.GAMEBOY_DMG
            )
            HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID -> HybridBlueprint(
                KitFlavor.DUB_REGGAE, Sub808Genre.DUB_REGGAE, FmDrumGenre.DUB_TECHNO_STAB,
                ModalDrumGenre.DUB_ROOTS, ChipDrumGenre.GAMEBOY_DMG
            )
            HybridKitGenre.DNB_JUNGLE_HYBRID -> HybridBlueprint(
                KitFlavor.DNB_JUNGLE, Sub808Genre.DNB_ROLLER, FmDrumGenre.LIQUID_DNB,
                ModalDrumGenre.TABLA_INDIAN, ChipDrumGenre.FOOTWORK_8BIT
            )
            HybridKitGenre.ANY -> error("Unreachable")
        }

        val useFmKick = target in setOf(HybridKitGenre.INDUSTRIAL_HYBRID, HybridKitGenre.HYPER_GLITCH_HYBRID)
        val useFmSnare = target in setOf(HybridKitGenre.INDUSTRIAL_HYBRID, HybridKitGenre.ACID_TECHNO_HYBRID)
        val useChipHat = target in setOf(HybridKitGenre.HYPER_GLITCH_HYBRID, HybridKitGenre.TRAP_DRILL_HYBRID, HybridKitGenre.ACID_TECHNO_HYBRID)
        val useFmHat = target == HybridKitGenre.INDUSTRIAL_HYBRID
        val useChipRim = target in setOf(HybridKitGenre.HYPER_GLITCH_HYBRID, HybridKitGenre.PHONK_MEMPHIS_HYBRID)
        val useChipPerc = target in setOf(HybridKitGenre.TRAP_DRILL_HYBRID, HybridKitGenre.HYPER_GLITCH_HYBRID, HybridKitGenre.PHONK_MEMPHIS_HYBRID)

        val vaNeeded = buildSet {
            if (!useFmKick && 2 in activePadIndices) add(2)
            if (!useFmSnare && 3 in activePadIndices) add(3)
            if (!useChipHat && !useFmHat && 4 in activePadIndices) add(4)
            if (5 in activePadIndices) add(5)
            if (6 in activePadIndices) add(6)
        }
        val subNeeded = buildSet {
            if (0 in activePadIndices) add(0)
            if (1 in activePadIndices) add(12)
        }
        val fmNeeded = buildSet {
            if (useFmKick && 2 in activePadIndices) add(0)
            if (useFmSnare && 3 in activePadIndices) add(2)
            if (useFmHat && 4 in activePadIndices) add(4)
            if (10 in activePadIndices) add(11)
            if (12 in activePadIndices) add(12)
        }
        val modalNeeded = buildSet {
            if (!useChipRim && 7 in activePadIndices) add(7)
            if (8 in activePadIndices) add(8)
            if (9 in activePadIndices) add(9)
            if (!useChipPerc && 11 in activePadIndices) add(10)
            if (13 in activePadIndices) add(13)
            if (15 in activePadIndices) add(15)
        }
        val chipNeeded = buildSet {
            if (useChipHat && 4 in activePadIndices) add(4)
            if (useChipRim && 7 in activePadIndices) add(7)
            if (useChipPerc && 11 in activePadIndices) add(10)
            if (14 in activePadIndices) add(14)
        }

        checkCancelled()
        val vaKit = KitGenerator.generateRandomKit(vaFlavor, rootNote, scale, random, vaNeeded, checkCancelled)
        val subKit = Sub808KitGenerator.generateRandom808Kit(subGenre, rootNote, scale, random, subNeeded, checkCancelled)
        val fmKit = FmDrumSynth.generateRandomFmKit(fmGenre, rootNote, scale, random, fmNeeded, checkCancelled)
        val modalKit = ModalDrumSynth.generateRandomModalKit(modalGenre, rootNote, scale, random, modalNeeded, checkCancelled)
        val chipKit = ChipDrumSynth.generateRandomChipKit(chipGenre, rootNote, scale, random, chipNeeded, checkCancelled)

        // Note: each sub-engine already normalizes active pads via matchHeadroom(-15 dBFS),
        // and KitShaper.shapeKit applies the final kit-wide normalization pass.
        return listOf(
            // 01-02: 808 Sub Root + Pitch Slide
            subKit[0].copy(padIndex = 0, name = "808:${subKit[0].name}"),
            subKit[12].copy(padIndex = 1, name = "808:${subKit[12].name}"),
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
            // 05-07: Hats (Mute Group 1) from Chip, FM, or VA
            when {
                useChipHat -> chipKit[4].copy(padIndex = 4, muteGroup = 1, name = "CHP:${chipKit[4].name}")
                useFmHat -> fmKit[4].copy(padIndex = 4, muteGroup = 1, name = "FM:${fmKit[4].name}")
                else -> vaKit[4].copy(padIndex = 4, muteGroup = 1, name = "VA:${vaKit[4].name}")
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
            // 11-12: Signature Perc / Clang / Cowbell from FM & Chip/Modal
            fmKit[11].copy(padIndex = 10, name = "FM:${fmKit[11].name}"),
            if (useChipPerc) {
                chipKit[10].copy(padIndex = 11, name = "CHP:${chipKit[10].name}")
            } else {
                modalKit[10].copy(padIndex = 11, name = "MDL:${modalKit[10].name}")
            },
            // 13-16: 4 Scale-Quantized Melodic Stabs from FM, Modal, and Chip
            fmKit[12].copy(padIndex = 12, name = "FM:${fmKit[12].name}"),
            modalKit[13].copy(padIndex = 13, name = "MDL:${modalKit[13].name}"),
            chipKit[14].copy(padIndex = 14, name = "CHP:${chipKit[14].name}"),
            modalKit[15].copy(padIndex = 15, name = "MDL:${modalKit[15].name}")
        )
    }

    private data class HybridBlueprint(
        val va: KitFlavor,
        val sub: Sub808Genre,
        val fm: FmDrumGenre,
        val modal: ModalDrumGenre,
        val chip: ChipDrumGenre
    )
}
