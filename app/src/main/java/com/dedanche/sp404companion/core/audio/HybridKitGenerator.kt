package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException
import kotlin.math.abs
import kotlin.random.Random

enum class HybridKitGenre(
    val label: String,
    val shortLabel: String = label,
    val tagline: String = ""
) {
    ANY("Any Hybrid Fusion (Wildcard)", "Any Hybrid", "Cross-engine drum, world-percussion & melodic fusion"),
    ACID_TECHNO_HYBRID("Acid Rave: 303 + 909 + FM + STB", "Acid Hybrid", "303 squelch sub, 909 kick, acid clave, FM zap & rave chord stab"),
    AFRO_WORLD_HYBRID("Afro World: AFR + 808 + MDL + PLK", "AfroWorld", "Djembe percussion, log 808, talking drum, shekere & Afro pluck"),
    AMAPIANO_AFRO_HYBRID("Afro/Log: AFR + 808 + MDL + STB", "Afro Hybrid", "Log-drum 808, djembe slap, talking drum, M1 jazz chord & shaker"),
    BOOMBAP_90S_HYBRID("90s Dusty: VA + MDL + 808 + BRS", "90s Hybrid", "Rounded VA punch, textured snare, 808 bass & soul brass horn"),
    DANCEHALL_90S_HYBRID("90s Dancehall: VA + 808 + SFX + BRS", "90s Dancehall", "Punchy riddim kick/snare, 808 yard weight, dub siren & horn hit"),
    DNB_JUNGLE_HYBRID("DnB/Jungle: VA + 808 + STB + SFX", "DnB Hybrid", "Reese 808, break snares, rave chord stab & jungle dub siren"),
    DUB_SOUNDSYSTEM_HYBRID("Dub Yard: 808 + AFR + SFX + BRS", "Dub Hybrid", "Heavy dub sub, nyabinghi perc, dub siren echo & steppers horn"),
    EAST_ASIAN_CINEMA("East Cinema: ASI + PRC + PLK + 808", "EastCinema", "Taiko/gamelan gongs, membrane toms, plucked strings & sub weight"),
    GLITCH_CIRCUIT_HYB("Circuit Glitch: BNT + CHP + FM + 808", "GlitchCirc", "Circuit-bent data glitches, chip percussion, FM clangs & wavefold 808"),
    HYPER_GLITCH_HYBRID("Hyper/Glitch: CHP + BNT + PLK + 808", "Glitch Hyb", "Wavefold 808, bent glitch toys, digital hats & hyperpop super-pluck"),
    INDUSTRIAL_HYBRID("Industrial: FM + PRC + BNT + ADD", "Ind Hybrid", "Heavy FM kicks, industrial membranes, bent noise & metal clang"),
    PHONK_MEMPHIS_HYBRID("Phonk Memphis: 808 + VA + BRS + CHP", "Phonk Hyb", "Phonk 808, cowbell, trap brass tuba stab, roll snare & crash"),
    RAVE_CLUB_90S("90s Rave Club: VA + STB + 808 + SFX", "RaveClub90", "90s rave drums, Korg M1 house piano/organ stabs, rave siren & sub"),
    TRAP_DRILL_HYBRID("Trap/Drill: 808 + VA + BRS + PLK + ADD", "Trap Hybrid", "808 subs, hybrid hats, trap brass stab, dark pluck & spec bell"),
    UKG_2STEP_HYBRID("UKG 2-Step: 808 + VA + STB + PLK", "UKG Hybrid", "Organ-sub 808, 2-step ghost snares, UKG chord stab & pluck")
}

private enum class HybridSource { SUB, VA, MDL, CHP, ADD, CRD, LAT, AFR, ASI, PRC, STB, BRS, PLK, SFX, BNT, FM }

private data class HybridRoute(val engine: HybridSource, val sourceIndex: Int)

object HybridKitGenerator {

    fun resolveGenre(genre: HybridKitGenre, random: Random = Random.Default): HybridKitGenre {
        if (genre != HybridKitGenre.ANY) return genre
        val candidates = HybridKitGenre.entries.filter { it != HybridKitGenre.ANY }
        return candidates[random.nextInt(candidates.size)]
    }

    /**
     * A 16-pad fusion kit assembled from 14 available source engines:
     * bass + slide, kick + snare, three hats, rim, two world/membrane voices,
     * two signature percussion voices and four genre-specific accents.
     * Construct every patch before rendering only the requested destination pads.
     */
    fun generateRandomHybridKit(
        genre: HybridKitGenre = HybridKitGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = hybridCancellation(checkCancelled)
        checked()
        val active = activePadIndices.filter { it in 0..15 }.toSet()
        val kitRoot = hybridRoot(rootNote)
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

        // Genre-routed accents for Pads 13..16 (indices 12..15).
        val pad12Engine = when (target) {
            HybridKitGenre.AFRO_WORLD_HYBRID, HybridKitGenre.AMAPIANO_AFRO_HYBRID -> HybridSource.AFR
            HybridKitGenre.EAST_ASIAN_CINEMA -> HybridSource.ASI
            HybridKitGenre.DNB_JUNGLE_HYBRID, HybridKitGenre.RAVE_CLUB_90S, HybridKitGenre.BOOMBAP_90S_HYBRID -> HybridSource.VA
            HybridKitGenre.GLITCH_CIRCUIT_HYB, HybridKitGenre.HYPER_GLITCH_HYBRID -> HybridSource.BNT
            HybridKitGenre.PHONK_MEMPHIS_HYBRID, HybridKitGenre.UKG_2STEP_HYBRID, HybridKitGenre.DANCEHALL_90S_HYBRID -> HybridSource.VA
            HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID -> if (random.nextBoolean()) HybridSource.AFR else HybridSource.MDL
            else -> HybridSource.FM
        }
        val pad13Engine = when (target) {
            HybridKitGenre.AFRO_WORLD_HYBRID -> HybridSource.AFR
            HybridKitGenre.EAST_ASIAN_CINEMA -> HybridSource.PRC
            HybridKitGenre.RAVE_CLUB_90S, HybridKitGenre.UKG_2STEP_HYBRID, HybridKitGenre.AMAPIANO_AFRO_HYBRID, HybridKitGenre.ACID_TECHNO_HYBRID -> HybridSource.STB
            HybridKitGenre.BOOMBAP_90S_HYBRID -> HybridSource.CRD
            HybridKitGenre.DANCEHALL_90S_HYBRID -> HybridSource.LAT
            HybridKitGenre.GLITCH_CIRCUIT_HYB, HybridKitGenre.INDUSTRIAL_HYBRID -> HybridSource.BNT
            HybridKitGenre.TRAP_DRILL_HYBRID -> HybridSource.PLK
            HybridKitGenre.HYPER_GLITCH_HYBRID -> HybridSource.CHP
            HybridKitGenre.DNB_JUNGLE_HYBRID -> HybridSource.FM
            else -> HybridSource.MDL
        }
        val pad14Engine = when (target) {
            HybridKitGenre.AFRO_WORLD_HYBRID, HybridKitGenre.HYPER_GLITCH_HYBRID, HybridKitGenre.UKG_2STEP_HYBRID, HybridKitGenre.EAST_ASIAN_CINEMA -> HybridSource.PLK
            HybridKitGenre.BOOMBAP_90S_HYBRID, HybridKitGenre.PHONK_MEMPHIS_HYBRID, HybridKitGenre.DANCEHALL_90S_HYBRID, HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID, HybridKitGenre.TRAP_DRILL_HYBRID -> HybridSource.BRS
            HybridKitGenre.DNB_JUNGLE_HYBRID, HybridKitGenre.RAVE_CLUB_90S -> HybridSource.STB
            HybridKitGenre.GLITCH_CIRCUIT_HYB -> HybridSource.CHP
            HybridKitGenre.ACID_TECHNO_HYBRID, HybridKitGenre.INDUSTRIAL_HYBRID -> HybridSource.FM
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

        val useMembranePerc89 = target == HybridKitGenre.INDUSTRIAL_HYBRID
        fun route(engine: HybridSource, source: Int) = HybridRoute(engine, source)

        // Source pad numbers describe musical roles, not destination pad numbers.
        fun accentRoute(destination: Int, engine: HybridSource): HybridRoute = route(engine, when (engine) {
            HybridSource.STB -> if (destination == 14) 10 else 4 // chord rows, not organ-sub pad 0
            HybridSource.CRD -> 12 // soulful chord chop / stab
            HybridSource.LAT -> 8 // timbale rim / cascara hit
            HybridSource.BRS -> 10 // upper horn chord, not sub blast
            HybridSource.PLK -> 5 // melodic single pluck, not bass pluck
            HybridSource.SFX -> 0
            HybridSource.ADD -> 11
            HybridSource.AFR -> when (destination) {
                12 -> when (target) {
                    HybridKitGenre.AFRO_WORLD_HYBRID -> 5 // slap contrasts the open hit
                    HybridKitGenre.AMAPIANO_AFRO_HYBRID -> 7 // muted hit contrasts the slap
                    else -> 12
                }
                13 -> 12 // shekere
                else -> destination
            }
            HybridSource.BNT -> when (destination) {
                12 -> 9 // XOR snare
                13 -> 10 // noise/parity burst
                15 -> 12 // bit crash
                else -> destination
            }
            else -> destination
        })
        val routes = listOf(
            route(HybridSource.SUB, 0),
            route(HybridSource.SUB, 12),
            route(if (useFmKick) HybridSource.FM else HybridSource.VA, if (useFmKick) 0 else 2),
            route(if (useFmSnare) HybridSource.FM else HybridSource.VA, if (useFmSnare) 2 else 3),
            route(if (useChipHat) HybridSource.CHP else HybridSource.VA, 4),
            route(HybridSource.VA, 5),
            route(HybridSource.VA, 6),
            route(if (useChipRim) HybridSource.CHP else HybridSource.MDL, 7),
            when {
                useAfrPerc89 -> route(HybridSource.AFR, if (target == HybridKitGenre.AMAPIANO_AFRO_HYBRID) 5 else 4)
                useAsiPerc89 -> route(HybridSource.ASI, 0)
                useMembranePerc89 -> route(HybridSource.PRC, 4)
                else -> route(HybridSource.MDL, 8)
            },
            when {
                useAfrPerc89 -> route(HybridSource.AFR, 8) // actual talking drum
                useAsiPerc89 || useMembranePerc89 -> route(HybridSource.PRC, 5)
                else -> route(HybridSource.MDL, 9)
            },
            route(if (target == HybridKitGenre.PHONK_MEMPHIS_HYBRID) HybridSource.VA else HybridSource.FM, 11),
            if (target == HybridKitGenre.ACID_TECHNO_HYBRID) route(HybridSource.VA, 13)
            else route(if (useChipPerc) HybridSource.CHP else HybridSource.MDL, 10),
            accentRoute(12, pad12Engine),
            accentRoute(13, pad13Engine),
            accentRoute(14, pad14Engine),
            accentRoute(15, pad15Engine)
        )

        // Preserve seeded patch construction order even for metadata-only/locked-pad rolls.
        // PCM is deferred so the final mixed bank can use one bounded worker pass.
        val noAudio = emptySet<Int>()
        val banks = linkedMapOf<HybridSource, List<KitPad>>()
        banks[HybridSource.VA] = KitGenerator.generateRandomKit(vaFlavor, kitRoot, scale, random, noAudio, checked)
        banks[HybridSource.SUB] = Sub808KitGenerator.generateRandom808Kit(subGenre, kitRoot, scale, random, noAudio, checked)
        banks[HybridSource.FM] = FmDrumSynth.generateRandomFmKit(fmGenre, kitRoot, scale, random, noAudio, checked)
        banks[HybridSource.MDL] = ModalDrumSynth.generateRandomModalKit(modalGenre, kitRoot, scale, random, noAudio, checked)
        banks[HybridSource.CHP] = ChipDrumSynth.generateRandomChipKit(chipGenre, kitRoot, scale, random, noAudio, checked)
        banks[HybridSource.ADD] = AdditiveDrumSynth.generateRandomAdditiveKit(additiveGenre, kitRoot, scale, random, noAudio, checked)
        val sources = routes.map { it.engine }.toSet()
        if (HybridSource.AFR in sources) {
            val g = when (target) {
                HybridKitGenre.AMAPIANO_AFRO_HYBRID -> AfricanPercGenre.AMAPIANO_LOG
                HybridKitGenre.AFRO_WORLD_HYBRID -> AfricanPercGenre.AFROBEAT_LAGOS
                HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID -> AfricanPercGenre.NYABINGHI_ROOTS
                else -> AfricanPercGenre.WEST_AFRICAN_MANDE
            }
            banks[HybridSource.AFR] = AfricanPercSynth.generateRandomAfricanPercKit(g, kitRoot, scale, random, noAudio, checked)
        }
        if (HybridSource.ASI in sources) {
            val g = when (target) {
                HybridKitGenre.EAST_ASIAN_CINEMA -> AsianPercGenre.TAIKO_MATSURI
                else -> AsianPercGenre.JAVANESE_GAMELAN
            }
            banks[HybridSource.ASI] = AsianPercSynth.generateRandomAsianPercKit(g, kitRoot, scale, random, noAudio, checked)
        }
        if (HybridSource.PRC in sources) {
            val g = if (target == HybridKitGenre.EAST_ASIAN_CINEMA) MembraneDrumGenre.TAIKO_CINEMA else MembraneDrumGenre.INDUSTRIAL_MEM
            banks[HybridSource.PRC] = MembraneDrumSynth.generateRandomMembraneKit(g, kitRoot, scale, random, noAudio, checked)
        }
        if (HybridSource.STB in sources) {
            val g = when (target) {
                HybridKitGenre.DNB_JUNGLE_HYBRID -> ClubStabGenre.JUNGLE_RAVE
                HybridKitGenre.RAVE_CLUB_90S -> ClubStabGenre.HOUSE_90S_M1
                HybridKitGenre.ACID_TECHNO_HYBRID -> ClubStabGenre.DETROIT_TECHNO_CHORD
                HybridKitGenre.AMAPIANO_AFRO_HYBRID -> ClubStabGenre.AMAPIANO_JAZZ_CHORD
                else -> ClubStabGenre.UKG_2STEP
            }
            banks[HybridSource.STB] = ClubStabSynth.generateRandomClubStabKit(g, kitRoot, scale, random, noAudio, checked)
        }
        if (HybridSource.BRS in sources) {
            val g = when (target) {
                HybridKitGenre.TRAP_DRILL_HYBRID -> BrassHornGenre.DRILL_DARK_BRASS
                HybridKitGenre.PHONK_MEMPHIS_HYBRID -> BrassHornGenre.TRAP_TUBA
                HybridKitGenre.BOOMBAP_90S_HYBRID -> BrassHornGenre.BOOMBAP_MEMPHIS_HORN
                HybridKitGenre.AFRO_WORLD_HYBRID -> BrassHornGenre.AFROBEAT_HORNS
                HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID, HybridKitGenre.DANCEHALL_90S_HYBRID -> BrassHornGenre.REGGAE_STEPPERS_HORN
                else -> BrassHornGenre.FUNK_SECTION
            }
            banks[HybridSource.BRS] = BrassHornSynth.generateRandomBrassKit(g, kitRoot, scale, random, noAudio, checked)
        }
        if (HybridSource.PLK in sources) {
            val g = when (target) {
                HybridKitGenre.AFRO_WORLD_HYBRID -> SuperPluckGenre.AFRO_DANCEHALL_PLK
                HybridKitGenre.HYPER_GLITCH_HYBRID -> SuperPluckGenre.HYPERPOP_GLITCH_PLK
                HybridKitGenre.TRAP_DRILL_HYBRID -> SuperPluckGenre.MELODIC_TRAP
                HybridKitGenre.EAST_ASIAN_CINEMA -> SuperPluckGenre.LOFI_TAPE_HARP
                else -> SuperPluckGenre.UKG_PLUCK
            }
            banks[HybridSource.PLK] = SuperPluckSynth.generateRandomPluckKit(g, kitRoot, scale, random, noAudio, checked)
        }
        if (HybridSource.SFX in sources) {
            val g = when (target) {
                HybridKitGenre.DANCEHALL_90S_HYBRID -> DubSirenGenre.DANCEHALL_LASER
                HybridKitGenre.DNB_JUNGLE_HYBRID -> DubSirenGenre.JUNGLE_RUDEBOY
                HybridKitGenre.RAVE_CLUB_90S -> DubSirenGenre.STEPPERS_ALARM
                HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID -> DubSirenGenre.SOUNDSYSTEM_DROP
                else -> DubSirenGenre.ROOTS_DUB_SIREN
            }
            banks[HybridSource.SFX] = DubSirenSynth.generateRandomSfxKit(g, kitRoot, scale, random, noAudio, checked)
        }
        if (HybridSource.BNT in sources) {
            val g = when (target) {
                HybridKitGenre.HYPER_GLITCH_HYBRID -> CircuitBentGenre.ATARI_PUNK_ZAP
                HybridKitGenre.INDUSTRIAL_HYBRID -> CircuitBentGenre.CLOCK_STARVED_TOY
                else -> CircuitBentGenre.DATA_CORRUPTION
            }
            banks[HybridSource.BNT] = CircuitBentSynth.generateRandomBentKit(g, kitRoot, scale, random, noAudio, checked)
        }
        if (HybridSource.CRD in sources) {
            val g = when (target) {
                HybridKitGenre.BOOMBAP_90S_HYBRID -> ChordStabGenre.BOOM_BAP_SOUL
                HybridKitGenre.DANCEHALL_90S_HYBRID -> ChordStabGenre.DANCEHALL_90S
                else -> ChordStabGenre.DUB_TECHNO
            }
            banks[HybridSource.CRD] = ChordStabSynth.generateRandomChordKit(g, kitRoot, scale, random, noAudio, checked)
        }
        if (HybridSource.LAT in sources) {
            val g = when (target) {
                HybridKitGenre.DANCEHALL_90S_HYBRID -> HandPercGenre.REGGAETON_PERREO
                else -> HandPercGenre.SALSA_CUBANA
            }
            banks[HybridSource.LAT] = HandPercSynth.generateRandomPercKit(g, kitRoot, scale, random, noAudio, checked)
        }

        val pads = routes.mapIndexed { destination, assignment ->
            checked()
            val bank = requireNotNull(banks[assignment.engine]) { "Missing HYB source bank" }
            val source = requireNotNull(bank.find { it.padIndex == assignment.sourceIndex }) { "Missing HYB source pad" }
            val prepared = prepareHybridPad(source, kitRoot, scale)
            val group = when {
                destination <= 1 -> ChokeGroups.BASS
                destination in 4..6 -> ChokeGroups.HATS
                assignment.engine == HybridSource.STB || assignment.engine == HybridSource.CRD || prepared.brassPatch?.isChordStab == true -> ChokeGroups.CHORDS
                else -> 0 // Source-bank drum groups must not choke HYB hats or bass.
            }
            val tag = if (assignment.engine == HybridSource.SUB) "808" else assignment.engine.name
            prepared.copy(padIndex = destination, name = tag + ":" + prepared.name, muteGroup = group)
        }
        val renderPad: (Int, KitPad) -> KitPad = { destination, pad ->
            checked()
            if (destination in active) pad.copy(pcm = renderHybridPad(pad, routes[destination].engine, checked)) else pad
        }
        val result = if (active.size >= 4) AudioRenderWorkers.mapIndexed(pads, renderPad) else pads.mapIndexed(renderPad)
        checked()
        return result
    }

    private fun hybridCancellation(callback: () -> Unit): () -> Unit = {
        if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded HYB render")
        callback()
        if (Thread.currentThread().isInterrupted) throw CancellationException("Superseded HYB render")
    }

    /** Every source's scale-pool root accepts 24..52 without clamping the key. */
    private fun hybridRoot(note: Int): Int {
        val pitchClass = Math.floorMod(note, 12)
        return when {
            note < 24 -> 24 + pitchClass
            note > 52 -> 52 - Math.floorMod(52 - pitchClass, 12)
            else -> note
        }
    }

    private fun prepareHybridPad(pad: KitPad, root: Int, scale: MusicalScale): KitPad {
        // Some source generators clamp their upper-row MIDI notes after scale selection.
        // Restore an in-scale root within that voice's register before rendering or saving.
        fun inScale(note: Int, register: IntRange): Int = register
            .filter { Math.floorMod(it - root, 12) in scale.intervals }
            .minBy { abs(it - note) }
        fun name(old: Int, note: Int): String = pad.name.replace(Sub808Synth.noteName(old), Sub808Synth.noteName(note))
        pad.clubStabPatch?.let { patch ->
            val note = inScale(patch.rootMidi, 45..72)
            return pad.copy(name = name(patch.rootMidi, note), clubStabPatch = patch.copy(rootMidi = note).validated())
        }
        pad.chordPatch?.let { patch ->
            val note = inScale(patch.rootMidi, 45..72)
            return pad.copy(name = name(patch.rootMidi, note), chordPatch = patch.copy(rootMidi = note).validated())
        }
        pad.brassPatch?.let { patch ->
            val note = inScale(patch.rootMidi, 44..80)
            return pad.copy(name = name(patch.rootMidi, note), brassPatch = patch.copy(rootMidi = note).validated())
        }
        pad.pluckPatch?.let { patch ->
            val note = inScale(patch.rootMidi, 48..78)
            return pad.copy(name = name(patch.rootMidi, note), pluckPatch = patch.copy(rootMidi = note).validated())
        }
        return pad
    }

    /** Render the selected patch once; no source-kit construction runs on the worker. */
    private fun renderHybridPad(pad: KitPad, engine: HybridSource, checked: () -> Unit): ShortArray = when (engine) {
        HybridSource.SUB -> Sub808Synth.render(requireNotNull(pad.sub808Patch), checkCancelled = checked)
        HybridSource.VA -> DrumSynth.render(requireNotNull(pad.drumPatch), checkCancelled = checked)
        HybridSource.FM -> FmDrumSynth.render(requireNotNull(pad.fmPatch), checkCancelled = checked)
        HybridSource.MDL -> ModalDrumSynth.render(requireNotNull(pad.modalPatch), checkCancelled = checked)
        HybridSource.CHP -> ChipDrumSynth.render(requireNotNull(pad.chipPatch), checkCancelled = checked)
        HybridSource.ADD -> AdditiveDrumSynth.render(requireNotNull(pad.additivePatch), checkCancelled = checked)
        HybridSource.CRD -> ChordStabSynth.render(requireNotNull(pad.chordPatch), checkCancelled = checked)
        HybridSource.LAT -> HandPercSynth.render(requireNotNull(pad.percPatch), checkCancelled = checked)
        HybridSource.AFR -> AfricanPercSynth.renderPad(requireNotNull(pad.africanPercPatch), checkCancelled = checked)
        HybridSource.ASI -> AsianPercSynth.renderPad(requireNotNull(pad.asianPercPatch), checkCancelled = checked)
        HybridSource.PRC -> MembraneDrumSynth.renderPad(requireNotNull(pad.membranePatch), checkCancelled = checked)
        HybridSource.STB -> ClubStabSynth.renderPad(requireNotNull(pad.clubStabPatch), checkCancelled = checked)
        HybridSource.BRS -> BrassHornSynth.renderPad(requireNotNull(pad.brassPatch), checkCancelled = checked)
        HybridSource.PLK -> SuperPluckSynth.renderPad(requireNotNull(pad.pluckPatch), checkCancelled = checked)
        HybridSource.SFX -> DubSirenSynth.render(requireNotNull(pad.sfxPatch), checkCancelled = checked)
        HybridSource.BNT -> CircuitBentSynth.render(requireNotNull(pad.bentPatch), checkCancelled = checked)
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
