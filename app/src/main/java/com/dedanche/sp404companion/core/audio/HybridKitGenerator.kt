package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

enum class HybridKitGenre(
    val label: String,
    val shortLabel: String = label,
    val tagline: String = ""
) {
    ANY("Any Hybrid Fusion (Wildcard)", "Any Hybrid", "Surprise cross-engine 18-synth drum, world & melodic fusion"),
    ACID_TECHNO_HYBRID("Acid Rave: 303 + 909 + FM + STB", "Acid Hybrid", "303 squelch sub, 909 kick, acid clave, FM zap & rave chord stab"),
    AFRO_WORLD_HYBRID("Afro World: AFR + 808 + MDL + PLK", "AfroWorld", "Djembe/dunun perc, log 808, talking drum, shekere & Afro pluck"),
    AMAPIANO_AFRO_HYBRID("Afro/Log: AFR + 808 + MDL + STB", "Afro Hybrid", "Log-drum 808, djembe slap, talking drum, M1 jazz chord & shaker"),
    BOOMBAP_90S_HYBRID("90s Dusty: VA + BRK + 808 + BRS", "90s Hybrid", "12-bit VA punch, dusty break snare, 808 bass & soul brass horn"),
    DANCEHALL_90S_HYBRID("90s Dancehall: VA + 808 + SFX + BRS", "90s Dancehall", "Punchy riddim kick/snare, 808 yard weight, dub siren & horn hit"),
    DNB_JUNGLE_HYBRID("DnB/Jungle: BRK + 808 + STB + SFX", "DnB Hybrid", "Reese 808, Amen break snares, rave chord stab & jungle dub siren"),
    DUB_SOUNDSYSTEM_HYBRID("Dub Yard: 808 + AFR + SFX + BRS", "Dub Hybrid", "Heavy dub sub, nyabinghi perc, dub siren echo & steppers horn"),
    EAST_ASIAN_CINEMA("East Cinema: ASI + PRC + PLK + 808", "EastCinema", "Taiko/gamelan gongs, membrane toms, plucked strings & sub weight"),
    GLITCH_CIRCUIT_HYB("Circuit Glitch: BNT + CHP + FM + 808", "GlitchCirc", "Circuit-bent data glitches, 8-bit zaps, FM clangs & wavefold 808"),
    HYPER_GLITCH_HYBRID("Hyper/Glitch: CHP + BNT + PLK + 808", "Glitch Hyb", "Wavefold 808, bent glitch toys, 7-bit hats & hyperpop super-pluck"),
    INDUSTRIAL_HYBRID("Industrial: FM + DRM + BNT + ADD", "Ind Hybrid", "Heavy FM kicks, industrial membrane toms, bent noise & metal gong"),
    PHONK_MEMPHIS_HYBRID("Phonk Memphis: 808 + VA + BRS + CHP", "Phonk Hyb", "Phonk 808, cowbell, trap brass tuba stab, roll snare & crash"),
    RAVE_CLUB_90S("90s Rave Club: BRK + STB + 808 + SFX", "RaveClub90", "90s breakbeats, Korg M1 house piano/organ stabs, rave siren & sub"),
    TRAP_DRILL_HYBRID("Trap/Drill: 808 + VA + BRS + PLK + ADD", "Trap Hybrid", "808 subs, VA hats, trap brass stab, dark pluck & spec bell"),
    UKG_2STEP_HYBRID("UKG 2-Step: 808 + VA + STB + PLK", "UKG Hybrid", "Organ-sub 808, 2-step ghost snares, UKG chord stab & pluck")
}

private enum class HybridSource { VA, MDL, CHP, ADD, AFR, ASI, PRC, DRM, BRK, STB, BRS, PLK, SFX, BNT, FM }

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
     * - Pads 11..12: Signature Perc / Clang / Cowbell (`FmDrumSynth` / `ChipDrumSynth` / `ModalDrumSynth`)
     * - Pads 13..16: Genre-routed Cross-Engine Ghost Snare, Shaker/Woodblock, Perc/Tom/Zap, and Cymbal/Bell/Gong (`VA`, `FM`, `MDL`, `CHP`, `ADD`)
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

        val (vaFlavor, subGenre, fmGenre, modalGenre, chipGenre, additiveGenre) = when (target) {
            HybridKitGenre.ACID_TECHNO_HYBRID -> HybridBlueprint(
                KitFlavor.ACID_RAVE, Sub808Genre.ACID_303, FmDrumGenre.INDUSTRIAL_CLANG,
                ModalDrumGenre.INDUSTRIAL_PIPE, ChipDrumGenre.SID_C64, AdditiveDrumGenre.LASER_SPECTRAL
            )
            HybridKitGenre.PHONK_MEMPHIS_HYBRID -> HybridBlueprint(
                KitFlavor.PHONK_DRIFT, Sub808Genre.PHONK_DRIFT, FmDrumGenre.DIGITONE_CLUB,
                ModalDrumGenre.NEO_SOUL_WOOD, ChipDrumGenre.CHIP_PHONK, AdditiveDrumGenre.DRILL_BELL_DARK
            )
            HybridKitGenre.TRAP_DRILL_HYBRID -> HybridBlueprint(
                KitFlavor.TRAP_DRILL, Sub808Genre.TRAP_DRILL, FmDrumGenre.DIGITONE_CLUB,
                ModalDrumGenre.NEO_SOUL_WOOD, ChipDrumGenre.CHIP_PHONK, AdditiveDrumGenre.DRILL_BELL_DARK
            )
            HybridKitGenre.UKG_2STEP_HYBRID -> HybridBlueprint(
                KitFlavor.UK_GARAGE, Sub808Genre.UK_GARAGE, FmDrumGenre.DUB_TECHNO_STAB,
                ModalDrumGenre.AMAPIANO_LOG, ChipDrumGenre.MEGA_DRIVE_PSG, AdditiveDrumGenre.CRYSTAL_GLASS
            )
            HybridKitGenre.AMAPIANO_AFRO_HYBRID -> HybridBlueprint(
                KitFlavor.AMAPIANO_LOG, Sub808Genre.AMAPIANO_LOG, FmDrumGenre.AMBIENT_BELL,
                ModalDrumGenre.AFRO_TALKING, ChipDrumGenre.GAMEBOY_DMG, AdditiveDrumGenre.HOLLOW_CHIME
            )
            HybridKitGenre.INDUSTRIAL_HYBRID -> HybridBlueprint(
                KitFlavor.TECHNO_CLUB, Sub808Genre.TECHNO_RUMBLE, FmDrumGenre.INDUSTRIAL_CLANG,
                ModalDrumGenre.INDUSTRIAL_PIPE, ChipDrumGenre.HYPER_CHIP, AdditiveDrumGenre.WAREHOUSE_CLANK
            )
            HybridKitGenre.HYPER_GLITCH_HYBRID -> HybridBlueprint(
                KitFlavor.RAGE_HYPER, Sub808Genre.RAGE_HYPER, FmDrumGenre.GLITCH_IDM,
                ModalDrumGenre.CARIBBEAN_STEEL, ChipDrumGenre.HYPER_CHIP, AdditiveDrumGenre.IDM_PARTIAL_GLITCH
            )
            HybridKitGenre.BOOMBAP_90S_HYBRID -> HybridBlueprint(
                KitFlavor.BOOM_BAP, Sub808Genre.BOOM_BAP, FmDrumGenre.DX_80S_ELECTRO,
                ModalDrumGenre.NEO_SOUL_WOOD, ChipDrumGenre.GAMEBOY_DMG, AdditiveDrumGenre.SYNTH_ORGAN_BASS
            )
            HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID -> HybridBlueprint(
                KitFlavor.DUB_REGGAE, Sub808Genre.DUB_REGGAE, FmDrumGenre.DUB_TECHNO_STAB,
                ModalDrumGenre.DUB_ROOTS, ChipDrumGenre.GAMEBOY_DMG, AdditiveDrumGenre.DUB_CHORD_PARTIAL
            )
            HybridKitGenre.DANCEHALL_90S_HYBRID -> HybridBlueprint(
                KitFlavor.DANCEHALL_90S, Sub808Genre.DANCEHALL_90S, FmDrumGenre.DANCEHALL_90S,
                ModalDrumGenre.DANCEHALL_90S, ChipDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.DANCEHALL_90S
            )
            HybridKitGenre.DNB_JUNGLE_HYBRID -> HybridBlueprint(
                KitFlavor.DNB_JUNGLE, Sub808Genre.DNB_ROLLER, FmDrumGenre.LIQUID_DNB,
                ModalDrumGenre.TABLA_INDIAN, ChipDrumGenre.FOOTWORK_8BIT, AdditiveDrumGenre.AMBIENT_SHIMMER
            )
            HybridKitGenre.AFRO_WORLD_HYBRID -> HybridBlueprint(
                KitFlavor.AFROBEATS, Sub808Genre.AMAPIANO_LOG, FmDrumGenre.AMBIENT_BELL,
                ModalDrumGenre.AFRO_TALKING, ChipDrumGenre.GAMEBOY_DMG, AdditiveDrumGenre.HOLLOW_CHIME
            )
            HybridKitGenre.EAST_ASIAN_CINEMA -> HybridBlueprint(
                KitFlavor.LOFI_CHILL, Sub808Genre.TRAP_DRILL, FmDrumGenre.AMBIENT_BELL,
                ModalDrumGenre.JAPANESE_TAIKO, ChipDrumGenre.ARCADE_ZAP, AdditiveDrumGenre.METALLIC_GONG
            )
            HybridKitGenre.RAVE_CLUB_90S -> HybridBlueprint(
                KitFlavor.HOUSE_909, Sub808Genre.UK_GARAGE, FmDrumGenre.DIGITONE_CLUB,
                ModalDrumGenre.CARIBBEAN_STEEL, ChipDrumGenre.SID_C64, AdditiveDrumGenre.LASER_SPECTRAL
            )
            HybridKitGenre.GLITCH_CIRCUIT_HYB -> HybridBlueprint(
                KitFlavor.BREAKCORE_IDM, Sub808Genre.RAGE_HYPER, FmDrumGenre.GLITCH_IDM,
                ModalDrumGenre.INDUSTRIAL_PIPE, ChipDrumGenre.HYPER_CHIP, AdditiveDrumGenre.IDM_PARTIAL_GLITCH
            )
            HybridKitGenre.ANY -> error("Unreachable")
        }

        val useFmKick = target in setOf(HybridKitGenre.INDUSTRIAL_HYBRID, HybridKitGenre.HYPER_GLITCH_HYBRID, HybridKitGenre.GLITCH_CIRCUIT_HYB)
        val useFmSnare = target in setOf(HybridKitGenre.INDUSTRIAL_HYBRID, HybridKitGenre.ACID_TECHNO_HYBRID, HybridKitGenre.GLITCH_CIRCUIT_HYB)
        val useChipHat = target in setOf(
            HybridKitGenre.HYPER_GLITCH_HYBRID,
            HybridKitGenre.GLITCH_CIRCUIT_HYB,
            HybridKitGenre.TRAP_DRILL_HYBRID,
            HybridKitGenre.ACID_TECHNO_HYBRID,
            HybridKitGenre.INDUSTRIAL_HYBRID
        )
        val useChipRim = target in setOf(HybridKitGenre.HYPER_GLITCH_HYBRID, HybridKitGenre.GLITCH_CIRCUIT_HYB, HybridKitGenre.PHONK_MEMPHIS_HYBRID)
        val useChipPerc = target in setOf(
            HybridKitGenre.TRAP_DRILL_HYBRID, HybridKitGenre.HYPER_GLITCH_HYBRID, HybridKitGenre.GLITCH_CIRCUIT_HYB,
            HybridKitGenre.PHONK_MEMPHIS_HYBRID, HybridKitGenre.INDUSTRIAL_HYBRID, HybridKitGenre.DANCEHALL_90S_HYBRID
        )

        // Genre-routed multi-engine assignments for Pads 13..16 (indices 12..15), pulling across all 18 engines
        val pad12Engine = when (target) {
            HybridKitGenre.AFRO_WORLD_HYBRID, HybridKitGenre.AMAPIANO_AFRO_HYBRID -> HybridSource.AFR
            HybridKitGenre.EAST_ASIAN_CINEMA -> HybridSource.ASI
            HybridKitGenre.DNB_JUNGLE_HYBRID, HybridKitGenre.RAVE_CLUB_90S, HybridKitGenre.BOOMBAP_90S_HYBRID -> HybridSource.BRK
            HybridKitGenre.GLITCH_CIRCUIT_HYB, HybridKitGenre.HYPER_GLITCH_HYBRID -> HybridSource.BNT
            HybridKitGenre.PHONK_MEMPHIS_HYBRID, HybridKitGenre.UKG_2STEP_HYBRID, HybridKitGenre.DANCEHALL_90S_HYBRID -> HybridSource.VA
            HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID -> if (random.nextBoolean()) HybridSource.AFR else HybridSource.MDL
            else -> HybridSource.FM
        }
        val pad13Engine = when (target) {
            HybridKitGenre.AFRO_WORLD_HYBRID -> HybridSource.AFR
            HybridKitGenre.EAST_ASIAN_CINEMA -> HybridSource.PRC
            HybridKitGenre.RAVE_CLUB_90S, HybridKitGenre.UKG_2STEP_HYBRID, HybridKitGenre.AMAPIANO_AFRO_HYBRID, HybridKitGenre.ACID_TECHNO_HYBRID -> HybridSource.STB
            HybridKitGenre.GLITCH_CIRCUIT_HYB -> HybridSource.BNT
            HybridKitGenre.HYPER_GLITCH_HYBRID, HybridKitGenre.TRAP_DRILL_HYBRID -> HybridSource.CHP
            HybridKitGenre.DNB_JUNGLE_HYBRID, HybridKitGenre.BOOMBAP_90S_HYBRID -> HybridSource.FM
            else -> HybridSource.MDL
        }
        val pad14Engine = when (target) {
            HybridKitGenre.AFRO_WORLD_HYBRID, HybridKitGenre.HYPER_GLITCH_HYBRID, HybridKitGenre.UKG_2STEP_HYBRID, HybridKitGenre.EAST_ASIAN_CINEMA -> HybridSource.PLK
            HybridKitGenre.BOOMBAP_90S_HYBRID, HybridKitGenre.PHONK_MEMPHIS_HYBRID, HybridKitGenre.DANCEHALL_90S_HYBRID, HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID, HybridKitGenre.TRAP_DRILL_HYBRID -> HybridSource.BRS
            HybridKitGenre.DNB_JUNGLE_HYBRID, HybridKitGenre.RAVE_CLUB_90S -> HybridSource.STB
            HybridKitGenre.GLITCH_CIRCUIT_HYB -> HybridSource.CHP
            HybridKitGenre.ACID_TECHNO_HYBRID -> HybridSource.FM
            HybridKitGenre.AMAPIANO_AFRO_HYBRID -> HybridSource.MDL
            else -> HybridSource.CHP
        }
        val pad15Engine = when (target) {
            HybridKitGenre.DANCEHALL_90S_HYBRID, HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID, HybridKitGenre.RAVE_CLUB_90S, HybridKitGenre.DNB_JUNGLE_HYBRID -> HybridSource.SFX
            HybridKitGenre.EAST_ASIAN_CINEMA -> HybridSource.ASI
            HybridKitGenre.AFRO_WORLD_HYBRID -> HybridSource.AFR
            HybridKitGenre.GLITCH_CIRCUIT_HYB -> HybridSource.BNT
            HybridKitGenre.BOOMBAP_90S_HYBRID, HybridKitGenre.PHONK_MEMPHIS_HYBRID -> HybridSource.VA
            HybridKitGenre.ACID_TECHNO_HYBRID, HybridKitGenre.UKG_2STEP_HYBRID -> HybridSource.FM
            HybridKitGenre.HYPER_GLITCH_HYBRID -> HybridSource.CHP
            else -> HybridSource.ADD
        }

        val useAfrPerc89 = target in setOf(HybridKitGenre.AFRO_WORLD_HYBRID, HybridKitGenre.AMAPIANO_AFRO_HYBRID, HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID)
        val useAsiPerc89 = target == HybridKitGenre.EAST_ASIAN_CINEMA

        val vaNeeded = buildSet {
            if (!useFmKick && 2 in activePadIndices) add(2)
            if (!useFmSnare && 3 in activePadIndices) add(3)
            if (!useChipHat && 4 in activePadIndices) add(4)
            if (5 in activePadIndices) add(5)
            if (6 in activePadIndices) add(6)
            if (12 in activePadIndices && pad12Engine == HybridSource.VA) add(12)
            if (13 in activePadIndices && pad13Engine == HybridSource.VA) add(13)
            if (14 in activePadIndices && pad14Engine == HybridSource.VA) add(14)
            if (15 in activePadIndices && pad15Engine == HybridSource.VA) add(15)
        }
        val subNeeded = buildSet {
            if (0 in activePadIndices) add(0)
            if (1 in activePadIndices) add(12)
        }
        val fmNeeded = buildSet {
            if (useFmKick && 2 in activePadIndices) add(0)
            if (useFmSnare && 3 in activePadIndices) add(2)
            if (10 in activePadIndices) add(11)
            if (12 in activePadIndices && pad12Engine == HybridSource.FM) add(12)
            if (13 in activePadIndices && pad13Engine == HybridSource.FM) add(13)
            if (14 in activePadIndices && pad14Engine == HybridSource.FM) add(14)
            if (15 in activePadIndices && pad15Engine == HybridSource.FM) add(15)
        }
        val modalNeeded = buildSet {
            if (!useChipRim && 7 in activePadIndices) add(7)
            if (!useAfrPerc89 && !useAsiPerc89 && 8 in activePadIndices) add(8)
            if (!useAfrPerc89 && !useAsiPerc89 && 9 in activePadIndices) add(9)
            if (!useChipPerc && 11 in activePadIndices) add(10)
            if (12 in activePadIndices && pad12Engine == HybridSource.MDL) add(12)
            if (13 in activePadIndices && pad13Engine == HybridSource.MDL) add(13)
            if (14 in activePadIndices && pad14Engine == HybridSource.MDL) add(14)
            if (15 in activePadIndices && pad15Engine == HybridSource.MDL) add(15)
        }
        val chipNeeded = buildSet {
            if (useChipHat && 4 in activePadIndices) add(4)
            if (useChipRim && 7 in activePadIndices) add(7)
            if (useChipPerc && 11 in activePadIndices) add(10)
            if (12 in activePadIndices && pad12Engine == HybridSource.CHP) add(12)
            if (13 in activePadIndices && pad13Engine == HybridSource.CHP) add(13)
            if (14 in activePadIndices && pad14Engine == HybridSource.CHP) add(14)
            if (15 in activePadIndices && pad15Engine == HybridSource.CHP) add(15)
        }
        val addNeeded = buildSet {
            if (15 in activePadIndices && pad15Engine == HybridSource.ADD) add(11)
        }

        val upperRoutes = mapOf(12 to pad12Engine, 13 to pad13Engine, 14 to pad14Engine, 15 to pad15Engine)
        fun requestedSources(engine: HybridSource, remap: (Int) -> Int = { it }, extra: List<Pair<Int, Int>> = emptyList()): Set<Int> = buildSet {
            for ((destination, source) in upperRoutes) {
                if (source == engine && destination in activePadIndices) add(remap(destination))
            }
            for ((destination, source) in extra) if (destination in activePadIndices) add(source)
        }
        val afrNeeded = requestedSources(HybridSource.AFR, extra = if (useAfrPerc89) listOf(8 to 4, 9 to 6) else emptyList())
        val asiNeeded = requestedSources(HybridSource.ASI, extra = if (useAsiPerc89) listOf(8 to 0, 9 to 8) else emptyList())
        val membraneNeeded = requestedSources(HybridSource.PRC) + requestedSources(HybridSource.DRM)

        checkCancelled()
        val vaKit = KitGenerator.generateRandomKit(vaFlavor, rootNote, scale, random, vaNeeded, checkCancelled)
        val subKit = Sub808KitGenerator.generateRandom808Kit(subGenre, rootNote, scale, random, subNeeded, checkCancelled)
        val fmKit = FmDrumSynth.generateRandomFmKit(fmGenre, rootNote, scale, random, fmNeeded, checkCancelled)
        val modalKit = ModalDrumSynth.generateRandomModalKit(modalGenre, rootNote, scale, random, modalNeeded, checkCancelled)
        val chipKit = ChipDrumSynth.generateRandomChipKit(chipGenre, rootNote, scale, random, chipNeeded, checkCancelled)
        val addKit = AdditiveDrumSynth.generateRandomAdditiveKit(additiveGenre, rootNote, scale, random, addNeeded, checkCancelled)

        val upperEngines = setOf(pad12Engine, pad13Engine, pad14Engine, pad15Engine)
        val afrKit = if (useAfrPerc89 || HybridSource.AFR in upperEngines) {
            val g = if (target == HybridKitGenre.AMAPIANO_AFRO_HYBRID) AfricanPercGenre.AMAPIANO_LOG else AfricanPercGenre.WEST_AFRICAN_MANDE
            AfricanPercSynth.generateRandomAfricanPercKit(g, rootNote, scale, random, afrNeeded, checkCancelled)
        } else null
        val asiKit = if (useAsiPerc89 || HybridSource.ASI in upperEngines) {
            AsianPercSynth.generateRandomAsianPercKit(AsianPercGenre.TAIKO_MATSURI, rootNote, scale, random, asiNeeded, checkCancelled)
        } else null
        val drmKit = if (HybridSource.PRC in upperEngines || HybridSource.DRM in upperEngines) {
            val g = if (target == HybridKitGenre.EAST_ASIAN_CINEMA) MembraneDrumGenre.TAIKO_CINEMA else MembraneDrumGenre.INDUSTRIAL_MEM
            MembraneDrumSynth.generateRandomMembraneKit(g, rootNote, scale, random, membraneNeeded, checkCancelled)
        } else null
        val brkKit = if (HybridSource.BRK in upperEngines) {
            val g = if (target == HybridKitGenre.DNB_JUNGLE_HYBRID) BreakbeatGenre.JUNGLE_AMEN else BreakbeatGenre.DUSTY_BOOM_BAP
            BreakbeatKitSynth.generateRandomBreakbeatKit(g, rootNote, scale, random, requestedSources(HybridSource.BRK, { 2 }), checkCancelled)
        } else null
        val stbKit = if (HybridSource.STB in upperEngines) {
            val g = when (target) {
                HybridKitGenre.DNB_JUNGLE_HYBRID, HybridKitGenre.RAVE_CLUB_90S -> ClubStabGenre.JUNGLE_RAVE
                HybridKitGenre.AMAPIANO_AFRO_HYBRID -> ClubStabGenre.AMAPIANO_JAZZ_CHORD
                else -> ClubStabGenre.UKG_2STEP
            }
            ClubStabSynth.generateRandomClubStabKit(g, rootNote, scale, random, requestedSources(HybridSource.STB, { 0 }), checkCancelled)
        } else null
        val brsKit = if (HybridSource.BRS in upperEngines) {
            val g = when (target) {
                HybridKitGenre.TRAP_DRILL_HYBRID, HybridKitGenre.PHONK_MEMPHIS_HYBRID -> BrassHornGenre.TRAP_TUBA
                HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID, HybridKitGenre.DANCEHALL_90S_HYBRID -> BrassHornGenre.REGGAE_STEPPERS_HORN
                else -> BrassHornGenre.FUNK_SECTION
            }
            BrassHornSynth.generateRandomBrassKit(g, rootNote, scale, random, requestedSources(HybridSource.BRS, { 0 }), checkCancelled)
        } else null
        val plkKit = if (HybridSource.PLK in upperEngines) {
            val g = when (target) {
                HybridKitGenre.AFRO_WORLD_HYBRID -> SuperPluckGenre.AFRO_DANCEHALL_PLK
                HybridKitGenre.HYPER_GLITCH_HYBRID -> SuperPluckGenre.HYPERPOP_GLITCH_PLK
                else -> SuperPluckGenre.UKG_PLUCK
            }
            SuperPluckSynth.generateRandomPluckKit(g, rootNote, scale, random, requestedSources(HybridSource.PLK, { 0 }), checkCancelled)
        } else null
        val sfxKit = if (HybridSource.SFX in upperEngines) {
            val g = if (target == HybridKitGenre.DANCEHALL_90S_HYBRID) DubSirenGenre.DANCEHALL_LASER else DubSirenGenre.ROOTS_DUB_SIREN
            DubSirenSynth.generateRandomSfxKit(g, rootNote, scale, random, requestedSources(HybridSource.SFX, { 0 }), checkCancelled)
        } else null
        val bntKit = if (HybridSource.BNT in upperEngines) {
            CircuitBentSynth.generateRandomBentKit(CircuitBentGenre.DATA_CORRUPTION, rootNote, scale, random, requestedSources(HybridSource.BNT, { it.coerceIn(12, 15) }), checkCancelled)
        } else null

        fun pickUpperPad(targetIdx: Int, engineTag: HybridSource, srcIdx: Int = targetIdx): KitPad = when (engineTag) {
            HybridSource.VA -> vaKit[srcIdx].copy(padIndex = targetIdx, name = "VA:${vaKit[srcIdx].name}")
            HybridSource.MDL -> modalKit[srcIdx].copy(padIndex = targetIdx, name = "MDL:${modalKit[srcIdx].name}")
            HybridSource.CHP -> chipKit[srcIdx].copy(padIndex = targetIdx, name = "CHP:${chipKit[srcIdx].name}")
            HybridSource.ADD -> addKit[11].copy(padIndex = targetIdx, name = "ADD:${addKit[11].name}")
            HybridSource.AFR -> {
                val p = afrKit!![srcIdx.coerceIn(0, 15)]
                p.copy(padIndex = targetIdx, name = "AFR:${p.name}")
            }
            HybridSource.ASI -> {
                val p = asiKit!![srcIdx.coerceIn(0, 15)]
                p.copy(padIndex = targetIdx, name = "ASI:${p.name}")
            }
            HybridSource.PRC, HybridSource.DRM -> {
                val p = drmKit!![srcIdx.coerceIn(0, 15)]
                p.copy(padIndex = targetIdx, name = "PRC:${p.name}")
            }
            HybridSource.BRK -> {
                val p = brkKit!![2]
                p.copy(padIndex = targetIdx, name = "BRK:${p.name}")
            }
            HybridSource.STB -> {
                val p = stbKit!![0]
                p.copy(padIndex = targetIdx, name = "STB:${p.name}")
            }
            HybridSource.BRS -> {
                val p = brsKit!![0]
                p.copy(padIndex = targetIdx, name = "BRS:${p.name}")
            }
            HybridSource.PLK -> {
                val p = plkKit!![0]
                p.copy(padIndex = targetIdx, name = "PLK:${p.name}")
            }
            HybridSource.SFX -> {
                val p = sfxKit!![0]
                p.copy(padIndex = targetIdx, name = "SFX:${p.name}")
            }
            HybridSource.BNT -> {
                val p = bntKit!![srcIdx.coerceIn(12, 15)]
                p.copy(padIndex = targetIdx, name = "BNT:${p.name}")
            }
            HybridSource.FM -> fmKit[srcIdx].copy(padIndex = targetIdx, name = "FM:${fmKit[srcIdx].name}")
        }

        // Patch metadata is always constructed; only explicitly requested source pads render PCM.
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
            // 09-10: Organic World / Pitch-Bend Percussion from AFR, ASI, or Modal
            when {
                useAfrPerc89 -> afrKit!![4].copy(padIndex = 8, name = "AFR:${afrKit[4].name}")
                useAsiPerc89 -> asiKit!![0].copy(padIndex = 8, name = "ASI:${asiKit[0].name}")
                else -> modalKit[8].copy(padIndex = 8, name = "MDL:${modalKit[8].name}")
            },
            when {
                useAfrPerc89 -> afrKit!![6].copy(padIndex = 9, name = "AFR:${afrKit[6].name}")
                useAsiPerc89 -> asiKit!![8].copy(padIndex = 9, name = "ASI:${asiKit[8].name}")
                else -> modalKit[9].copy(padIndex = 9, name = "MDL:${modalKit[9].name}")
            },
            // 11-12: Signature Perc / Clang / Cowbell from FM & Chip/Modal
            fmKit[11].copy(padIndex = 10, name = "FM:${fmKit[11].name}"),
            when {
                useChipPerc -> chipKit[10].copy(padIndex = 11, name = "CHP:${chipKit[10].name}")
                else -> modalKit[10].copy(padIndex = 11, name = "MDL:${modalKit[10].name}")
            },
            // 13-16: Genre-routed Cross-Engine Drum & Percussion Voices from VA, FM, Modal, Chip, and Additive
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
        val additive: AdditiveDrumGenre
    )
}
