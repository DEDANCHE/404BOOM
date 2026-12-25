package com.dedanche.sp404companion.core.audio

/** The active, synthesis-distinct genre pools exposed by each engine. */
object CuratedGenreSets {
    val va808 = listOf(
        KitFlavor.TR808_AFROBEATS,
        KitFlavor.TR808_AMAPIANO_LOG,
        KitFlavor.TR808_BAILE_FUNK,
        KitFlavor.TR808_BOOM_BAP,
        KitFlavor.TR808_DANCEHALL_90S,
        KitFlavor.TR808_DUB_REGGAE,
        KitFlavor.TR808_ELECTRO_808,
        KitFlavor.TR808_MIAMI_BASS,
        KitFlavor.TR808_PHONK_DRIFT,
        KitFlavor.TR808_TRAP_DRILL,
        KitFlavor.TR808_WEST_COAST,
        KitFlavor.TR808_SHATTA
    )

    val va909 = listOf(
        KitFlavor.TR909_ACID_RAVE,
        KitFlavor.TR909_DETROIT_TECHNO,
        KitFlavor.TR909_DISCO_BOOGIE,
        KitFlavor.TR909_DNB_JUNGLE,
        KitFlavor.TR909_FRENCH_HOUSE,
        KitFlavor.TR909_HARDCORE_909,
        KitFlavor.TR909_HOUSE_909,
        KitFlavor.TR909_INDUSTRIAL_EBM,
        KitFlavor.TR909_JERSEY_CLUB,
        KitFlavor.TR909_TECH_HOUSE_GROOVE,
        KitFlavor.TR909_TECHNO_CLUB,
        KitFlavor.TR909_UK_GARAGE
    )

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
        Sub808Genre.SHATTA
    )

    val fm = listOf(
        FmDrumGenre.AMBIENT_BELL,
        FmDrumGenre.DANCEHALL_90S,
        FmDrumGenre.DIGITONE_CLUB,
        FmDrumGenre.DX_80S_ELECTRO,
        FmDrumGenre.EFM_MINIMAL,
        FmDrumGenre.FS1R_FORMANT,
        FmDrumGenre.GABBER_DIST_FM,
        FmDrumGenre.INDUSTRIAL_CLANG,
        FmDrumGenre.LIQUID_DNB,
        FmDrumGenre.LOFI_TX81Z,
        FmDrumGenre.VOLCA_METALLIC,
        FmDrumGenre.WEST_COAST_FM
    )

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

    val additive = listOf(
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

}
