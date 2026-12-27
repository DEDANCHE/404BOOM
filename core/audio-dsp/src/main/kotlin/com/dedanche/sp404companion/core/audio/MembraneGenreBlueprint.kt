package com.dedanche.sp404companion.core.audio

/**
 * Deterministic 16-pad blueprint for each of the 16 `[PRC]` membrane drum genres.
 *
 * Aligns roles with the SP-404 groove layout (kicks/basses on 0..1, snares/slaps on 2..3,
 * mid/high skins/toms/quads on 4..11, rims/rolls/accents on 12..15) and assigns idiomatic
 * pad labels, roll spacing, syahi scope, and wire rules per genre.
 */
internal data class MembraneSlotSpec(
    val role: MembranePadRole,
    val label: String,
    val scaleDegree: Int,
    val decayMul: Float = 1f
)

internal data class MembraneGenreBlueprint(
    val genre: MembraneDrumGenre,
    val slots: List<MembraneSlotSpec>,
    val rollSpacingRange: ClosedFloatingPointRange<Double>,
    val syahiRange: ClosedFloatingPointRange<Double>,
    val wireFree: Boolean
)

internal fun membraneGenreBlueprint(genre: MembraneDrumGenre): MembraneGenreBlueprint = when (genre) {
    MembraneDrumGenre.BATA_CUBANO -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 26.0..39.0,
        syahiRange = 0.0..0.0,
        wireFree = true,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Iya Enu", 0, 1.55f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Iya Open", 2, 1.28f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Iya Cha", 10, .70f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Itotele Slap", 7, .78f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Itotele Enu", 5, 1.06f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Itotele Cha", 12, .74f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Okonkolo Lo", 8, .93f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Okonkolo Hi", 14, .84f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Iya Palm", 3, .67f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Itotele Tip", 11, .65f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Okonkolo Tap", 9, .66f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "Iya Rim", 13, .74f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "Iya Roll", 4, 1.00f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "Itotele Roll", 8, .86f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Iya Mute", 2, .54f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "Bata Click", 15, .57f)
        )
    )

    MembraneDrumGenre.FORRO_ZABUMBA -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 24.0..36.0,
        syahiRange = 0.0..0.0,
        wireFree = false,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Zabumba Boom", 0, 1.34f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Zabumba Open", 3, 1.10f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "Bacalhau", 8, .75f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "Aro Seco", 12, .67f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Zabumba Lo", 2, 1.04f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Zabumba Cut", 3, .53f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Pandeiro Bass", 5, 1.26f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Pandeiro Palm", 8, .87f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Pandeiro Tip", 12, .72f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "Pandeiro Slap", 9, .81f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Pandeiro Nail", 14, .63f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "Aro Stick", 14, .76f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "Pandeiro Roll", 9, .90f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "Zabumba Roll", 3, 1.05f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Zabumba Heel", 1, .71f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "Aro Cross", 15, .54f)
        )
    )

    MembraneDrumGenre.PERSIAN_TOMBAK -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 18.0..31.0,
        syahiRange = 0.0..0.0,
        wireFree = false,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Tombak Ton", 0, 1.30f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Tombak Open", 4, 1.12f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Tombak Bak", 11, .70f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "Tombak Rim", 12, .55f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Tombak Tek", 6, .78f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Tombak Pel", 8, .81f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Tombak Tap", 9, .68f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "Daf Slap", 10, .87f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Daf Bass", 3, 1.46f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "Daf Rings", 8, 1.63f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Tombak Snap", 14, .68f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "Daf Frame", 14, .80f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "Tombak Riz", 7, .91f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "Daf Roll", 9, 1.13f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Tombak Mute", 5, .58f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Tombak Tip", 15, .61f)
        )
    )

    MembraneDrumGenre.GHANA_DRUMS -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 28.0..44.0,
        syahiRange = 0.0..0.0,
        wireFree = true,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Gome Bass", 0, 1.12f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Gome Press", 3, .69f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Kagan Stick", 12, .78f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "Sogo Rim", 13, .64f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Sogo Low", 3, 1.11f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Sogo Open", 6, 1.19f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Sogo Palm", 7, .77f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Kagan Open", 11, 1.03f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Sogo Heel", 4, .64f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Kagan Cut", 14, .66f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Sogo Slap", 9, .73f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "Kagan Rim", 15, .71f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "Sogo Roll", 7, .98f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "Kagan Roll", 11, .79f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Gome Drop", 1, .90f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "Wood Cross", 14, .56f)
        )
    )

    MembraneDrumGenre.TAIKO_CINEMA, MembraneDrumGenre.ANY -> MembraneGenreBlueprint(
        genre = MembraneDrumGenre.TAIKO_CINEMA,
        rollSpacingRange = 36.0..52.0,
        syahiRange = 0.0..0.0,
        wireFree = false,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Odaiko", 0, 1.15f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "WarBoom", 2, 1.0f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "ShimeSnr", 5, 0.85f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Shime", 8, 0.80f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "NagadoLo", 3, 1.0f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "NagadoMd", 6, 0.90f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Okedo", 7, 0.92f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "KaRim", 11, 0.78f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Hira", 9, 0.88f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Miya", 4, 1.05f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "ShimeHi", 12, 0.75f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "BachiRim", 13, 0.72f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "TaikoRoll", 1, 1.1f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "TaikoHit", 4, 0.92f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "TaikoSlp", 10, 0.70f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "CedarClk", 14, 0.68f)
        )
    )

    MembraneDrumGenre.ORCHESTRAL_TOM -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 46.0..68.0,
        syahiRange = 0.0..0.0,
        wireFree = true,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "GranCass", 0, 1.25f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Timp32", 2, 1.18f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "OrchSnr", 7, 0.85f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "WoodRim", 12, 0.72f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Timp29", 4, 1.12f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Timp26", 6, 1.05f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Timp23", 8, 0.98f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Timp20", 10, 0.92f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "ConTomLo", 5, 0.94f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "ConTomMd", 8, 0.88f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "ConTomHi", 11, 0.82f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "StickClk", 14, 0.68f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "TimpRoll", 3, 1.20f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "BassRoll", 1, 1.25f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "FieldSnr", 6, 0.92f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "KettleRm", 15, 0.70f)
        )
    )

    MembraneDrumGenre.MARCHING_CORPS -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 18.0..26.0,
        syahiRange = 0.0..0.0,
        wireFree = false,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Bass1", 0, 0.92f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Bass2", 3, 0.86f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "Kevlar1", 6, 0.78f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "Kevlar2", 8, 0.74f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Bass3", 5, 0.80f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Quad4", 4, 0.88f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Quad3", 6, 0.84f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Quad2", 9, 0.80f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Quad1", 11, 0.76f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Spock", 13, 0.70f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "RimShot", 12, 0.68f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "CrossStk", 14, 0.66f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "BuzzRoll", 7, 0.85f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "FlamRoll", 9, 0.82f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "SnrRim", 10, 0.72f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "StickClk", 15, 0.62f)
        )
    )

    MembraneDrumGenre.JAZZ_BRUSH_MEM -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 30.0..46.0,
        syahiRange = 0.0..0.0,
        wireFree = false,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "BebopBd", 0, 0.92f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "FeatherBd", 2, 0.82f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "BrushSn", 6, 0.88f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "MapleRim", 12, 0.74f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Floor16", 3, 1.05f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Floor14", 5, 0.96f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Rack12", 8, 0.90f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Rack10", 11, 0.84f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "BrushSwp", 5, 0.96f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "GhostSn", 9, 0.72f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "CalfSnap", 10, 0.76f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "CrossStk", 13, 0.70f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "BrushRll", 7, 1.0f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "TomOpen", 4, 1.08f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "TomRim", 9, 0.78f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "HoopClk", 14, 0.66f)
        )
    )

    MembraneDrumGenre.FRAME_BODHRAN -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 26.0..40.0,
        syahiRange = 0.0..0.0,
        wireFree = true,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "BodhrBs", 0, 1.08f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "BodhrOp", 3, 0.98f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Tipper", 8, 0.78f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "OakRim", 12, 0.72f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "TarLo", 4, 1.02f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "TarHi", 7, 0.92f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "Bendir", 6, 0.96f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "FrameOp", 9, 0.94f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "BodhrSlp", 10, 0.74f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "RiqEdge", 13, 0.68f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "CelticBs", 2, 1.10f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "AshRim", 14, 0.70f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "ThumbRll", 8, 0.95f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "TipRoll", 6, 0.88f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "TarMute", 10, 0.78f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "WoodTap", 15, 0.66f)
        )
    )

    MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 22.0..34.0,
        syahiRange = 0.20..0.36,
        wireFree = false,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Doum", 0, 1.05f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "DoumAlt", 2, 0.96f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Tek", 10, 0.68f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "KaSnap", 12, 0.64f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "BendirLo", 4, 1.0f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "BendirBz", 6, 0.94f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "RiqFrame", 8, 0.88f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "RiqClick", 13, 0.68f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Slap", 9, 0.70f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "DaffBs", 3, 1.02f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "PaSnap", 11, 0.62f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "BrassRim", 14, 0.66f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "DarbRoll", 8, 0.88f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "TekRoll", 11, 0.82f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "DumTek", 5, 0.86f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "FingerRm", 15, 0.62f)
        )
    )

    MembraneDrumGenre.TABLA_DOHOL -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 22.0..36.0,
        syahiRange = 0.66..0.92,
        wireFree = true,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "DoholBs", 0, 1.06f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "BayanGe", 2, 1.15f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "DayanNa", 9, 0.82f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "DayanTin", 11, 0.78f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "BayanKa", 4, 0.94f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "BayanBnd", 3, 1.12f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "DayanTun", 10, 0.86f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "SyahiTap", 13, 0.68f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "DoholTrb", 7, 0.92f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Mridang", 6, 0.98f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "TablaTe", 12, 0.64f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "DoholRm", 14, 0.66f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "TablaRll", 9, 0.86f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "BayanRll", 2, 0.96f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "TablaDha", 8, 0.76f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "KinaRim", 15, 0.62f)
        )
    )

    MembraneDrumGenre.BRAZIL_BATUCADA -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 22.0..34.0,
        syahiRange = 0.0..0.0,
        wireFree = false,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Surdo1", 0, 1.12f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Surdo2", 3, 1.02f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "Caixa", 7, 0.80f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Repiniq", 11, 0.76f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Surdo3", 5, 0.92f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "SurdoMut", 2, 0.72f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "TimbalLo", 6, 0.88f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "TimbalHi", 9, 0.82f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "CaixaRim", 8, 0.74f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "RepSlap", 12, 0.70f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "Tamborim", 13, 0.66f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "RepRim", 14, 0.64f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "BatuRoll", 7, 0.88f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "RepRoll", 11, 0.80f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "CuicaHit", 10, 0.80f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "StickClk", 15, 0.62f)
        )
    )

    MembraneDrumGenre.AFRO_DJEMBE_MEM -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 22.0..34.0,
        syahiRange = 0.0..0.0,
        wireFree = true,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Dununba", 0, 1.05f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Sangban", 3, 0.96f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "DjembeTn", 7, 0.88f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "DjmSlap", 10, 0.74f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Kenkeni", 6, 0.86f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "AshikoLo", 4, 0.94f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "DjembeBs", 2, 0.96f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "AshikoHi", 8, 0.84f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "DjmOpen", 9, 0.78f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "DjmMute", 12, 0.66f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "DununBel", 13, 0.70f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "WoodRim", 14, 0.64f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "DjmRoll", 7, 0.88f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "DjmFlam", 10, 0.78f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Sabar", 11, 0.82f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "EdgeSnap", 15, 0.62f)
        )
    )

    MembraneDrumGenre.DUB_NYABINGHI_MEM -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 34.0..50.0,
        syahiRange = 0.0..0.0,
        wireFree = false,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Fundeh", 0, 1.18f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "FundehLo", 2, 1.12f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "DubSnr", 6, 0.94f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "TapeRim", 12, 0.76f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Repeater", 5, 1.04f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "DubTomLo", 3, 1.08f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "KetteLo", 7, 0.96f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "KetteHi", 10, 0.88f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "SpringSn", 8, 1.0f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "BongoDub", 11, 0.82f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "SubSkin", 1, 1.16f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "WoodRim", 13, 0.72f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "BinghiRl", 4, 1.05f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "DubRoll", 7, 0.98f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "DubMute", 9, 0.80f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "DubClick", 14, 0.68f)
        )
    )

    MembraneDrumGenre.INDUSTRIAL_MEM -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 20.0..32.0,
        syahiRange = 0.0..0.0,
        wireFree = false,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "SteelKk", 0, 0.98f),
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "OilDrum", 3, 1.04f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "WireCage", 7, 0.86f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "ClangSnr", 9, 0.82f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "BarrelLo", 2, 0.96f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "BarrelMd", 5, 0.90f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "AnvilShl", 8, 0.88f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "PipeSkin", 11, 0.84f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "IronRim", 12, 0.74f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "BoltClk", 14, 0.68f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "SheetHit", 10, 0.78f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "CageRim", 13, 0.70f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "FoldRoll", 6, 0.86f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "SteelRll", 9, 0.82f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "PressHit", 4, 0.92f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "PistonRm", 15, 0.64f)
        )
    )

    MembraneDrumGenre.ROTO_OCTOBAN -> MembraneGenreBlueprint(
        genre = genre,
        rollSpacingRange = 26.0..40.0,
        syahiRange = 0.20..0.34,
        wireFree = true,
        slots = listOf(
            MembraneSlotSpec(MembranePadRole.TAIKO_BOOM, "Roto18", 0, 0.94f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Roto16", 2, 0.92f),
            MembraneSlotSpec(MembranePadRole.SNARE_MEMBRANE, "OctoSnr", 7, 0.78f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "CastRim", 12, 0.68f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "Roto14", 4, 0.88f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Roto12", 6, 0.84f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "Roto10", 8, 0.80f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Roto8", 10, 0.74f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Octo6", 11, 0.72f),
            MembraneSlotSpec(MembranePadRole.HIGH_TABLA, "Octo4", 13, 0.68f),
            MembraneSlotSpec(MembranePadRole.MID_FRAME, "OctoLo", 5, 0.86f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "AlloyRim", 14, 0.64f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "RotoRoll", 6, 0.88f),
            MembraneSlotSpec(MembranePadRole.MALLET_ROLL, "OctoRoll", 9, 0.82f),
            MembraneSlotSpec(MembranePadRole.DEEP_TOM, "ProgTom", 3, 0.90f),
            MembraneSlotSpec(MembranePadRole.RIM_CLICK, "HoopSnap", 15, 0.62f)
        )
    )
}
