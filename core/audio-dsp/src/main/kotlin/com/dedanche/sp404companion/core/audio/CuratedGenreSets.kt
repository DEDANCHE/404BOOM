package com.dedanche.sp404companion.core.audio

/** The active, synthesis-distinct genre pools exposed by each engine. */
object CuratedGenreSets {
    private fun machine(model: VaRhythmModel) =
        KitFlavor.entries.filter { it.rhythmModel == model && it.baseStyle != null }

    val va808 = machine(VaRhythmModel.TR808)
    val va909 = machine(VaRhythmModel.TR909)
    val va = va808 + va909

    val sub808 = listOf(
        Sub808Genre.ACID_303,
        Sub808Genre.AFROBEATS,
        Sub808Genre.AMAPIANO_LOG,
        Sub808Genre.BAILE_FUNK,
        Sub808Genre.BOOM_BAP,
        Sub808Genre.DANCEHALL_90S,
        Sub808Genre.DETROIT_REESE,
        Sub808Genre.DUB_REGGAE,
        Sub808Genre.ELECTRO_808,
        Sub808Genre.MIAMI_BASS,
        Sub808Genre.PHONK_DRIFT,
        Sub808Genre.TECHNO_RUMBLE,
        Sub808Genre.TRAP_DRILL,
        Sub808Genre.UK_GARAGE,
        Sub808Genre.WEST_COAST,
        Sub808Genre.SHATTA,
        Sub808Genre.DUB_TECHNO,
        Sub808Genre.REGGATON_PERREO,
        Sub808Genre.BALTIMORE_CLUB
    )

    val fm = FmDrumGenre.entries.filterNot { it == FmDrumGenre.ANY }
    val hybrid = HybridDrumGenre.entries.filterNot { it == HybridDrumGenre.ANY }

    val modal = listOf(
        ModalDrumGenre.ACOUSTIC_JAZZ_KIT,
        ModalDrumGenre.AMAPIANO_LOG,
        ModalDrumGenre.BAILE_ATABAQUE,
        ModalDrumGenre.BOOM_BAP,
        ModalDrumGenre.CARIBBEAN_STEEL,
        ModalDrumGenre.DANCEHALL_90S,
        ModalDrumGenre.DUB_ROOTS,
        ModalDrumGenre.INDUSTRIAL_PIPE,
        ModalDrumGenre.TABLA_INDIAN,
        ModalDrumGenre.TRAP,
        ModalDrumGenre.SHATTA
    )

    // Seed-only shares draw by index. Keep this original order independent of the live pool.
    val legacyFm = FmDrumGenre.entries.takeWhile { it != FmDrumGenre.IDM_GLITCH }
        .filterNot { it == FmDrumGenre.ANY }
    val legacyMembrane = MembraneDrumGenre.entries.takeWhile { it != MembraneDrumGenre.BATA_CUBANO }
        .filterNot { it == MembraneDrumGenre.ANY }
    val legacyAsian = AsianPercGenre.entries.takeWhile { it != AsianPercGenre.ANY }

    val legacyAdditive = listOf(
        AdditiveDrumGenre.KAWAI_K5000,
        AdditiveDrumGenre.SYNTH_ORGAN_BASS,
        AdditiveDrumGenre.CHURCH_CARILLON,
        AdditiveDrumGenre.SYNCLAVIER_RESYN,
        AdditiveDrumGenre.GAMELAN_BRONZE,
        AdditiveDrumGenre.WOOD_MALLET_SPEC,
        AdditiveDrumGenre.CRYSTAL_GLASS,
        AdditiveDrumGenre.VOCAL_FORMANT,
        AdditiveDrumGenre.KOTO_PLUCK_SPEC,
        AdditiveDrumGenre.DUB_CHORD_PARTIAL,
        AdditiveDrumGenre.COMB_TECHNO,
        AdditiveDrumGenre.HANDPAN_STEEL
    )

    val additive = legacyAdditive + listOf(
        AdditiveDrumGenre.KALIMBA_MBIRA,
        AdditiveDrumGenre.ANGKLUNG_BAMBOO,
        AdditiveDrumGenre.UDU_CLAY,
        AdditiveDrumGenre.WATERPHONE
    )

}
