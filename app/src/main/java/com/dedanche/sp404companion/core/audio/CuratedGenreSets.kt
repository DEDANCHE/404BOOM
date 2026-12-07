package com.dedanche.sp404companion.core.audio

/** The active, synthesis-distinct genre pools exposed by each engine. */
internal object CuratedGenreSets {
    val va808 = listOf(
        KitFlavor.TR808_AFROBEATS,
        KitFlavor.TR808_AMAPIANO_LOG,
        KitFlavor.TR808_BAILE_FUNK,
        KitFlavor.TR808_BOOM_BAP,
        KitFlavor.TR808_DANCEHALL_90S,
        KitFlavor.TR808_DUB_REGGAE,
        KitFlavor.TR808_MIAMI_BASS,
        KitFlavor.TR808_PHONK_DRIFT,
        KitFlavor.TR808_TRAP_DRILL,
        KitFlavor.TR808_WEST_COAST
    )

    val va909 = listOf(
        KitFlavor.TR909_ACID_RAVE,
        KitFlavor.TR909_DISCO_BOOGIE,
        KitFlavor.TR909_DNB_JUNGLE,
        KitFlavor.TR909_HOUSE_909,
        KitFlavor.TR909_INDUSTRIAL_EBM,
        KitFlavor.TR909_JERSEY_CLUB,
        KitFlavor.TR909_REGGAETON,
        KitFlavor.TR909_TECH_HOUSE_GROOVE,
        KitFlavor.TR909_TECHNO_CLUB,
        KitFlavor.TR909_UK_GARAGE
    )

    val sub808 = listOf(
        Sub808Genre.AFROBEATS,
        Sub808Genre.AMAPIANO_LOG,
        Sub808Genre.BAILE_FUNK,
        Sub808Genre.BOOM_BAP,
        Sub808Genre.DANCEHALL_90S,
        Sub808Genre.DUB_REGGAE,
        Sub808Genre.MIAMI_BASS,
        Sub808Genre.PHONK_DRIFT,
        Sub808Genre.TRAP_DRILL,
        Sub808Genre.WEST_COAST
    )

    val fm = listOf(
        FmDrumGenre.AFRO_LOG_FM,
        FmDrumGenre.AMBIENT_BELL,
        FmDrumGenre.DANCEHALL_90S,
        FmDrumGenre.DIGITONE_CLUB,
        FmDrumGenre.DUB_TECHNO_STAB,
        FmDrumGenre.DX_80S_ELECTRO,
        FmDrumGenre.GLITCH_IDM,
        FmDrumGenre.INDUSTRIAL_CLANG,
        FmDrumGenre.LOFI_TX81Z,
        FmDrumGenre.VOLCA_METALLIC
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
        ModalDrumGenre.TRAP
    )

    val additive = listOf(
        AdditiveDrumGenre.AMBIENT_SHIMMER,
        AdditiveDrumGenre.BOOM_BAP,
        AdditiveDrumGenre.CRYSTAL_GLASS,
        AdditiveDrumGenre.DANCEHALL_90S,
        AdditiveDrumGenre.DUB_CHORD_PARTIAL,
        AdditiveDrumGenre.KOTO_PLUCK_SPEC,
        AdditiveDrumGenre.METALLIC_GONG,
        AdditiveDrumGenre.SUB_PHONK_COWBELL,
        AdditiveDrumGenre.SYNTH_ORGAN_BASS,
        AdditiveDrumGenre.TRAP
    )

    val membrane = listOf(
        MembraneDrumGenre.AFRO_DJEMBE_MEM,
        MembraneDrumGenre.BRAZIL_BATUCADA,
        MembraneDrumGenre.DUB_NYABINGHI_MEM,
        MembraneDrumGenre.INDUSTRIAL_MEM,
        MembraneDrumGenre.JAZZ_BRUSH_MEM,
        MembraneDrumGenre.MARCHING_CORPS,
        MembraneDrumGenre.MIDDLE_EAST_DARBUKA,
        MembraneDrumGenre.TABLA_DOHOL,
        MembraneDrumGenre.TAIKO_CINEMA,
        MembraneDrumGenre.SHATTA
    )

    val latin = listOf(
        HandPercGenre.AFRO_PERUVIAN,
        HandPercGenre.BAILE_FUNK_RIO,
        HandPercGenre.BOMBA_PLENA_PR,
        HandPercGenre.BOSSA_NOVA,
        HandPercGenre.CUMBIA_COLOMBIA,
        HandPercGenre.FLAMENCO_CAJON,
        HandPercGenre.REGGAETON_PERREO,
        HandPercGenre.SALSA_CUBANA,
        HandPercGenre.SAMBA_BATUCADA,
        HandPercGenre.SHATTA
    )

    val african = listOf(
        AfricanPercGenre.WEST_AFRICAN_MANDE,
        AfricanPercGenre.AFROBEAT_LAGOS,
        AfricanPercGenre.AMAPIANO_LOG,
        AfricanPercGenre.GHANA_KPATSA_EWE,
        AfricanPercGenre.NYABINGHI_ROOTS,
        AfricanPercGenre.SENEGAL_SABAR,
        AfricanPercGenre.SOUTH_AFRICA_GQOM,
        AfricanPercGenre.AFRO_HOUSE_TRIBAL,
        AfricanPercGenre.GNAGA_MOROCCAN,
        AfricanPercGenre.SHATTA
    )

    val asian = listOf(
        AsianPercGenre.TAIKO_MATSURI,
        AsianPercGenre.JAVANESE_GAMELAN,
        AsianPercGenre.BALINESE_KECAK,
        AsianPercGenre.CHINESE_OPERA_PERC,
        AsianPercGenre.KOREAN_SAMULNORI,
        AsianPercGenre.ZEN_TEMPLE,
        AsianPercGenre.OKINAWA_EISA,
        AsianPercGenre.TIBETAN_SINGING,
        AsianPercGenre.INDIAN_MRIDANGAM,
        AsianPercGenre.VIETNAMESE_DAN_DA
    )

    val mallet = listOf(
        MalletGenre.CONCERT_MARIMBA,
        MalletGenre.LOFI_DUSTY_MARIMBA,
        MalletGenre.ORCHESTRAL_XYLOPHONE,
        MalletGenre.VINTAGE_XYLO,
        MalletGenre.MANDE_BALAFON,
        MalletGenre.AFRO_GROOVE_BALAFON,
        MalletGenre.CEL_DREAMY,
        MalletGenre.KAL_MBIRA,
        MalletGenre.MUB_BROKEN,
        MalletGenre.VIB_SOUL
    )
}
