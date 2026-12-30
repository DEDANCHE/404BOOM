package com.dedanche.sp404companion.core.audio

import kotlin.math.pow

/** Acoustic modes for selected PRC presets. Frequencies are relative to the tuned mode. */
enum class MembraneReference(
    val ratios: DoubleArray,
    val weights: DoubleArray,
    val bottomHeadGain: Double = 0.0
) {
    TAIKO(modes(1.41, 1.74, 2.15, 2.62, 3.18), gains(.50, .26, .33, .15, .12), .10),
    SURDO(modes(2.00, 2.60, 3.05, 3.55, 4.10), gains(.32, .23, .16, .09, .06)),
    DJEMBE_TONE(modes(1.34, 1.63, 1.94, 2.37, 2.97), gains(.38, .32, .26, .34, .19)),
    DJEMBE_SLAP(modes(1.34, 1.63, 1.94, 2.37, 2.97), gains(.38, .48, .57, 1.10, .91)),
    BODHRAN(modes(1.78, 2.51, 3.18, 3.54, 4.63), gains(.34, .16, .09, .10, .07)),
    FRAME(modes(1.54, 2.28, 3.49, 5.67, 7.50), gains(.31, .23, .19, .17, .10)),
    JAZZ_KICK(modes(1.75, 1.99, 2.63, 3.25, 4.57), gains(.26, .13, .07, .06, .04), .07),
    FLOOR_TOM(modes(1.06, 1.65, 1.94, 2.70, 3.29), gains(.17, .19, .15, .08, .12), .07),
    RACK_TOM(modes(1.63, 1.86, 2.48, 3.11, 3.40), gains(.44, .36, .50, .74, .24), .07),
    TENOR(modes(2.10, 2.66, 3.07, 3.62, 4.13), gains(.24, .35, .45, .24, .47)),
    MARCHING_SNARE(modes(1.46, 1.82, 2.67, 3.46, 5.01), gains(.68, .66, .52, .37, .34), .05),
    CROSS_STICK(modes(1.22, 2.68, 3.05, 3.85, 4.86), gains(.73, .21, .40, .30, .14)),
    TIMPANI(modes(1.47, 1.95, 2.42, 2.85, 3.33), gains(.43, .26, .20, .13, .08)),
    DOUM(modes(1.27, 1.60, 1.98, 2.99, 5.06), gains(.05, .05, .07, .13, .05)),
    TEK(modes(.20, .71, 1.43, 1.92, 2.33), gains(.28, .36, .39, .28, .24)),
    BAYAN(modes(1.13, 1.23, 1.93, 2.47, 2.98), gains(.16, .14, .09, .07, .06)),
    DAYAN(modes(.85, 1.63, 2.41, 3.24, 3.92), gains(.58, .85, .61, .56, .26)),
    CAIXA(modes(1.48, 1.92, 2.58, 3.34, 4.68), gains(.62, .54, .44, .32, .26), .06),
    REPINIQUE(modes(1.52, 2.08, 2.74, 3.42, 4.38), gains(.56, .48, .36, .24, .18)),
    DUNUN(modes(1.38, 1.72, 2.18, 2.66, 3.24), gains(.42, .24, .18, .11, .07), .12),
    BENDIR(modes(1.58, 2.24, 3.12, 4.28, 5.90), gains(.36, .28, .22, .16, .11)),
    DOHOL(modes(1.42, 1.80, 2.26, 2.78, 3.45), gains(.44, .26, .19, .12, .08), .10),
    INDUSTRIAL_SHELL(modes(1.31, 1.89, 2.47, 3.63, 5.12), gains(.66, .58, .50, .42, .34), .08),
    ROTO_TOM(modes(1.56, 2.04, 2.46, 2.94, 3.52), gains(.48, .34, .22, .14, .09)),
    NYABINGHI_FUNDEH(modes(1.36, 1.68, 2.06, 2.54, 3.10), gains(.34, .20, .14, .08, .05), .08),
    BATA(
        doubleArrayOf(1.000, 1.534, 2.100, 2.773, 3.730, 4.756, 6.474, 8.268),
        doubleArrayOf(1.000, 0.519, 0.284, 0.140, 0.103, 0.081, 0.055, 0.041)
    ),
    ZABUMBA(
        doubleArrayOf(1.000, 1.537, 2.058, 2.660, 3.403, 4.630, 5.915, 8.178),
        doubleArrayOf(1.000, 0.265, 0.340, 0.172, 0.082, 0.050, 0.027, 0.013)
    ),
    PANDEIRO(
        doubleArrayOf(1.000, 1.543, 2.014, 2.655, 3.524, 4.698, 6.205, 8.537),
        doubleArrayOf(1.000, 0.349, 0.221, 0.235, 0.175, 0.152, 0.143, 0.131)
    ),
    TOMBAK(
        doubleArrayOf(1.000, 1.429, 2.017, 2.599, 3.535, 4.695, 6.378, 7.811),
        doubleArrayOf(1.000, 0.493, 0.279, 0.232, 0.121, 0.086, 0.060, 0.044)
    ),
    DAF(
        doubleArrayOf(1.000, 1.502, 1.988, 2.683, 3.763, 4.820, 6.329, 8.292),
        doubleArrayOf(1.000, 0.487, 0.363, 0.289, 0.285, 0.240, 0.276, 0.211)
    ),
    SOGO(
        doubleArrayOf(1.000, 1.221, 2.210, 2.933, 3.666, 4.662, 5.844, 8.615),
        doubleArrayOf(1.000, 0.471, 0.252, 0.160, 0.160, 0.095, 0.091, 0.049)
    ),
    KAGAN(
        doubleArrayOf(1.000, 1.469, 2.123, 2.561, 3.731, 5.035, 6.120, 7.880),
        doubleArrayOf(1.000, 0.442, 0.268, 0.095, 0.086, 0.092, 0.056, 0.073)
    ),
    GOME(
        doubleArrayOf(1.000, 1.657, 2.265, 2.853, 3.455, 4.571, 5.781, 8.859),
        doubleArrayOf(1.000, 0.662, 0.547, 0.769, 0.465, 0.176, 0.118, 0.063)
    )
}

private fun modes(a: Double, b: Double, c: Double, d: Double, e: Double) =
    doubleArrayOf(1.0, a, b, c, d, e, 6.4, 8.0)

private fun gains(a: Double, b: Double, c: Double, d: Double, e: Double) =
    doubleArrayOf(1.0, a, b, c, d, e, .035, .020)

/**
 * Reference material: VCSL c1ea7bcc, Virtuosity Drums 9f04cf9a, Subodh Deolekar's
 * Tabla strokes dataset (Zenodo 4327350), and Freesound takes 65833/65837 (bodhrán),
 * 413807/691751/691753 (doumbek) and 56146 (bayan).
 * Taiko, djembe and surdo measurements also use the ASI, AFR and LAT reference takes.
 */
object MembraneCalibration {
    fun apply(
        patch: MembraneDrumPatch,
        genre: MembraneDrumGenre,
        midi: Int,
        root: Int,
        scale: MusicalScale,
        slot: Int = -1
    ): MembraneDrumPatch {
        val reference = select(genre, patch.role, slot) ?: return patch
        val d = patch.decayMs
        fun tuned(low: Float, high: Float) = percussionScaleHz(midi, root, scale, low, high)
        val voiced = when (reference) {
            MembraneReference.BATA -> patch.copy(
                fundamentalHz = when (patch.role) {
                    MembranePadRole.TAIKO_BOOM -> tuned(74f, 115f)
                    MembranePadRole.DEEP_TOM -> tuned(112f, 178f)
                    MembranePadRole.HIGH_TABLA -> tuned(264f, 465f)
                    else -> tuned(155f, 272f)
                },
                strikeRadius = if (slot == 3 || slot == 8) .72f else patch.strikeRadius,
                tensionBloom = patch.tensionBloom * .72f, wireBuzz = 0f)
            MembraneReference.ZABUMBA -> {
                val stick = patch.role == MembranePadRole.SNARE_MEMBRANE
                patch.copy(
                    fundamentalHz = if (stick) tuned(165f, 262f) else tuned(57f, 121f),
                    malletHardness = if (stick) .92f else .29f,
                    strikeRadius = if (stick) .78f else .19f,
                    shellResonance = if (stick) .32f else .69f, wireBuzz = 0f)
            }
            MembraneReference.PANDEIRO -> patch.copy(
                fundamentalHz = tuned(172f, 385f), shellResonance = .22f,
                wireBuzz = if (slot == 6) .12f else .32f, wireDecayMs = 29f)
            MembraneReference.TOMBAK -> patch.copy(
                fundamentalHz = when (patch.role) {
                    MembranePadRole.TAIKO_BOOM, MembranePadRole.DEEP_TOM -> tuned(93f, 175f)
                    MembranePadRole.HIGH_TABLA -> tuned(265f, 462f)
                    else -> tuned(164f, 313f)
                },
                strikeRadius = if (patch.role == MembranePadRole.HIGH_TABLA) .76f else patch.strikeRadius,
                tensionBloom = patch.tensionBloom * .43f, wireBuzz = 0f)
            MembraneReference.DAF -> patch.copy(
                fundamentalHz = if (patch.role == MembranePadRole.DEEP_TOM) tuned(80f, 142f) else tuned(145f, 261f),
                shellResonance = .32f, wireBuzz = if (slot == 9) .50f else .23f, wireDecayMs = 55f)
            MembraneReference.GOME -> patch.copy(
                decayMs = (d * 3.5f).coerceIn(340f, 500f),
                fundamentalHz = tuned(48f, 91f), tensionBloom = if (slot == 1) .73f else .21f,
                bloomDirection = if (slot == 1) -1f else 1f, shellResonance = .59f, wireBuzz = 0f)
            MembraneReference.SOGO -> patch.copy(
                fundamentalHz = tuned(104f, 228f), malletHardness = if (slot == 6) .30f else .64f, wireBuzz = 0f)
            MembraneReference.KAGAN -> patch.copy(
                fundamentalHz = tuned(298f, 538f), malletHardness = .86f, tensionBloom = .12f, wireBuzz = 0f)
            MembraneReference.TAIKO -> patch.copy(
                decayMs = if (patch.role == MembranePadRole.TAIKO_BOOM) d else d * 1.12f,
                tensionBloom = patch.tensionBloom * .20f,
                shellResonance = patch.shellResonance * .74f
            )
            MembraneReference.SURDO -> patch.copy(
                fundamentalHz = tuned(59f, 101f), decayMs = d * .74f,
                tensionBloom = patch.tensionBloom * .20f, wireBuzz = 0f
            )
            MembraneReference.DJEMBE_TONE -> patch.copy(
                fundamentalHz = tuned(295f, 443f), decayMs = (d * .72f).coerceIn(130f, 210f),
                tensionBloom = patch.tensionBloom * .22f, syahiHarmonic = 0f
            )
            MembraneReference.DJEMBE_SLAP -> patch.copy(
                fundamentalHz = tuned(283f, 445f), decayMs = d * .93f,
                tensionBloom = patch.tensionBloom * .24f, syahiHarmonic = 0f
            )
            MembraneReference.BODHRAN -> patch.copy(
                fundamentalHz = if (patch.role == MembranePadRole.TAIKO_BOOM) tuned(106f, 147f) else tuned(124f, 172f),
                decayMs = (d * 1.45f).coerceIn(370f, 635f),
                tensionBloom = patch.tensionBloom * .27f
            )
            MembraneReference.FRAME -> patch.copy(
                decayMs = d * 1.10f, tensionBloom = patch.tensionBloom * .22f
            )
            MembraneReference.JAZZ_KICK -> patch.copy(
                fundamentalHz = tuned(68f, 97f), decayMs = d * .93f,
                tensionBloom = patch.tensionBloom * .20f
            )
            MembraneReference.FLOOR_TOM -> patch.copy(
                fundamentalHz = tuned(96f, 137f), decayMs = d * 2.40f,
                tensionBloom = patch.tensionBloom * .25f
            )
            MembraneReference.RACK_TOM -> patch.copy(
                fundamentalHz = tuned(156f, 210f), decayMs = d * 1.20f,
                tensionBloom = patch.tensionBloom * .29f, wireBuzz = 0f
            )
            MembraneReference.TENOR -> patch.copy(
                fundamentalHz = tuned(79f, 129f), decayMs = d * 1.30f,
                tensionBloom = patch.tensionBloom * .25f
            )
            MembraneReference.MARCHING_SNARE -> patch.copy(
                fundamentalHz = tuned(162f, 240f), decayMs = d * .81f,
                tensionBloom = patch.tensionBloom * .12f, wireDecayMs = (d * .23f).coerceIn(32f, 57f)
            )
            MembraneReference.CROSS_STICK -> patch.copy(
                fundamentalHz = tuned(980f, 1230f), decayMs = d * 1.60f,
                tensionBloom = 0f, wireBuzz = 0f
            )
            MembraneReference.TIMPANI -> {
                val span = when (patch.role) {
                    MembranePadRole.TAIKO_BOOM -> 72f..105f
                    MembranePadRole.DEEP_TOM -> 85f..146f
                    else -> 105f..190f
                }
                val hz = tuned(span.start, span.endInclusive)
                patch.copy(
                    fundamentalHz = hz,
                    decayMs = (1450f * (96f / hz).pow(1.56f) * (d / 745f)).coerceIn(455f, 1800f),
                    tensionBloom = patch.tensionBloom * .15f,
                    wireBuzz = 0f, shellResonance = patch.shellResonance * .55f
                )
            }
            MembraneReference.DOUM -> patch.copy(
                fundamentalHz = tuned(89f, 153f), decayMs = d * 1.16f,
                tensionBloom = patch.tensionBloom * .12f, syahiHarmonic = 0f
            )
            MembraneReference.TEK -> patch.copy(
                fundamentalHz = tuned(598f, 786f), decayMs = (d * .39f).coerceIn(65f, 136f),
                tensionBloom = patch.tensionBloom * .12f, syahiHarmonic = 0f
            )
            MembraneReference.BAYAN -> patch.copy(
                fundamentalHz = tuned(83f, 108f), decayMs = (d * 2.1f).coerceIn(580f, 1020f),
                tensionBloom = .55f + patch.tensionBloom * .28f, bloomDirection = 1f, bloomMs = 87f
            )
            MembraneReference.DAYAN -> patch.copy(
                fundamentalHz = tuned(275f, 375f), decayMs = (d * .70f).coerceIn(126f, 218f),
                tensionBloom = patch.tensionBloom * .13f
            )
            MembraneReference.CAIXA -> patch.copy(
                fundamentalHz = tuned(180f, 270f), decayMs = (d * .78f).coerceIn(120f, 220f),
                tensionBloom = patch.tensionBloom * .16f, wireDecayMs = (d * .32f).coerceIn(48f, 96f)
            )
            MembraneReference.REPINIQUE -> patch.copy(
                fundamentalHz = tuned(290f, 440f), decayMs = (d * .72f).coerceIn(115f, 200f),
                tensionBloom = patch.tensionBloom * .26f, wireBuzz = 0f
            )
            MembraneReference.DUNUN -> patch.copy(
                fundamentalHz = tuned(58f, 102f), decayMs = (d * 1.15f).coerceIn(280f, 560f),
                tensionBloom = patch.tensionBloom * .22f, wireBuzz = 0f
            )
            MembraneReference.BENDIR -> patch.copy(
                fundamentalHz = tuned(125f, 210f), decayMs = (d * 1.18f).coerceIn(260f, 520f),
                tensionBloom = patch.tensionBloom * .20f, wireBuzz = patch.wireBuzz.coerceAtLeast(0.32f),
                wireDecayMs = (d * .55f).coerceIn(95f, 210f)
            )
            MembraneReference.DOHOL -> patch.copy(
                fundamentalHz = if (patch.role == MembranePadRole.TAIKO_BOOM) tuned(56f, 96f) else tuned(115f, 195f),
                decayMs = (d * 1.12f).coerceIn(240f, 520f),
                tensionBloom = patch.tensionBloom * .28f, wireBuzz = 0f
            )
            MembraneReference.INDUSTRIAL_SHELL -> patch.copy(
                decayMs = d * .92f, tensionBloom = patch.tensionBloom * .34f,
                shellResonance = (patch.shellResonance + .14f).coerceAtMost(1f)
            )
            MembraneReference.ROTO_TOM -> patch.copy(
                fundamentalHz = tuned(
                    when (patch.role) {
                        MembranePadRole.TAIKO_BOOM -> 72f
                        MembranePadRole.DEEP_TOM -> 110f
                        MembranePadRole.MID_FRAME -> 170f
                        MembranePadRole.HIGH_TABLA -> 250f
                        else -> 140f
                    },
                    when (patch.role) {
                        MembranePadRole.TAIKO_BOOM -> 118f
                        MembranePadRole.DEEP_TOM -> 185f
                        MembranePadRole.MID_FRAME -> 290f
                        MembranePadRole.HIGH_TABLA -> 440f
                        else -> 260f
                    }
                ),
                decayMs = (d * .86f).coerceIn(135f, 340f),
                tensionBloom = (patch.tensionBloom * .65f).coerceIn(.18f, .78f),
                bloomDirection = -1f, wireBuzz = 0f
            )
            MembraneReference.NYABINGHI_FUNDEH -> patch.copy(
                fundamentalHz = if (patch.role == MembranePadRole.TAIKO_BOOM) tuned(52f, 82f) else tuned(92f, 155f),
                decayMs = (d * 1.24f).coerceIn(320f, 780f),
                tensionBloom = patch.tensionBloom * .18f,
                shellResonance = (patch.shellResonance + .10f).coerceAtMost(1f)
            )
        }
        return voiced.copy(reference = reference)
    }

    // Several kit roles are shared by unrelated drums. Calibrate only the matching presets.
    private fun select(genre: MembraneDrumGenre, role: MembranePadRole, slot: Int): MembraneReference? = when (genre) {
        MembraneDrumGenre.BATA_CUBANO ->
            if (role == MembranePadRole.RIM_CLICK) MembraneReference.CROSS_STICK else MembraneReference.BATA
        MembraneDrumGenre.FORRO_ZABUMBA -> when {
            role == MembranePadRole.RIM_CLICK -> MembraneReference.CROSS_STICK
            role == MembranePadRole.MALLET_ROLL && slot == 13 -> MembraneReference.ZABUMBA
            role == MembranePadRole.TAIKO_BOOM || role == MembranePadRole.DEEP_TOM || slot == 2 -> MembraneReference.ZABUMBA
            else -> MembraneReference.PANDEIRO
        }
        MembraneDrumGenre.PERSIAN_TOMBAK -> when {
            role == MembranePadRole.RIM_CLICK -> MembraneReference.CROSS_STICK
            role == MembranePadRole.SNARE_MEMBRANE || slot == 8 || slot == 13 -> MembraneReference.DAF
            else -> MembraneReference.TOMBAK
        }
        MembraneDrumGenre.GHANA_DRUMS -> when {
            role == MembranePadRole.RIM_CLICK -> MembraneReference.CROSS_STICK
            role == MembranePadRole.TAIKO_BOOM -> MembraneReference.GOME
            role == MembranePadRole.HIGH_TABLA || slot == 13 -> MembraneReference.KAGAN
            else -> MembraneReference.SOGO
        }
        MembraneDrumGenre.TAIKO_CINEMA -> when (role) {
            MembranePadRole.TAIKO_BOOM, MembranePadRole.DEEP_TOM, MembranePadRole.MALLET_ROLL -> MembraneReference.TAIKO
            MembranePadRole.MID_FRAME -> MembraneReference.FLOOR_TOM
            else -> null
        }
        MembraneDrumGenre.BRAZIL_BATUCADA -> when (role) {
            MembranePadRole.TAIKO_BOOM, MembranePadRole.DEEP_TOM -> MembraneReference.SURDO
            MembranePadRole.SNARE_MEMBRANE -> MembraneReference.CAIXA
            MembranePadRole.HIGH_TABLA -> MembraneReference.REPINIQUE
            MembranePadRole.MID_FRAME -> MembraneReference.RACK_TOM
            else -> null
        }
        MembraneDrumGenre.AFRO_DJEMBE_MEM -> when (role) {
            MembranePadRole.TAIKO_BOOM, MembranePadRole.DEEP_TOM -> MembraneReference.DUNUN
            MembranePadRole.MID_FRAME -> MembraneReference.DJEMBE_TONE
            MembranePadRole.HIGH_TABLA -> MembraneReference.DJEMBE_SLAP
            else -> null
        }
        MembraneDrumGenre.FRAME_BODHRAN -> when (role) {
            MembranePadRole.TAIKO_BOOM, MembranePadRole.HIGH_TABLA -> MembraneReference.BODHRAN
            MembranePadRole.MID_FRAME -> MembraneReference.FRAME
            MembranePadRole.SNARE_MEMBRANE -> MembraneReference.BENDIR
            MembranePadRole.RIM_CLICK -> MembraneReference.CROSS_STICK
            else -> null
        }
        MembraneDrumGenre.JAZZ_BRUSH_MEM -> when (role) {
            MembranePadRole.TAIKO_BOOM -> MembraneReference.JAZZ_KICK
            MembranePadRole.DEEP_TOM -> MembraneReference.FLOOR_TOM
            MembranePadRole.MID_FRAME -> MembraneReference.RACK_TOM
            MembranePadRole.RIM_CLICK -> MembraneReference.CROSS_STICK
            else -> null
        }
        MembraneDrumGenre.MARCHING_CORPS -> when (role) {
            MembranePadRole.DEEP_TOM -> MembraneReference.TENOR
            MembranePadRole.SNARE_MEMBRANE, MembranePadRole.MALLET_ROLL -> MembraneReference.MARCHING_SNARE
            MembranePadRole.RIM_CLICK -> MembraneReference.CROSS_STICK
            else -> null
        }
        MembraneDrumGenre.ORCHESTRAL_TOM -> when (role) {
            MembranePadRole.TAIKO_BOOM, MembranePadRole.DEEP_TOM, MembranePadRole.MALLET_ROLL -> MembraneReference.TIMPANI
            MembranePadRole.MID_FRAME -> MembraneReference.RACK_TOM
            MembranePadRole.RIM_CLICK -> MembraneReference.CROSS_STICK
            else -> null
        }
        MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> when (role) {
            MembranePadRole.TAIKO_BOOM -> MembraneReference.DOUM
            MembranePadRole.HIGH_TABLA -> MembraneReference.TEK
            MembranePadRole.MID_FRAME, MembranePadRole.SNARE_MEMBRANE -> MembraneReference.BENDIR
            else -> null
        }
        MembraneDrumGenre.TABLA_DOHOL -> when (role) {
            MembranePadRole.TAIKO_BOOM -> MembraneReference.DOHOL
            MembranePadRole.DEEP_TOM -> MembraneReference.BAYAN
            MembranePadRole.HIGH_TABLA, MembranePadRole.MALLET_ROLL -> MembraneReference.DAYAN
            MembranePadRole.MID_FRAME -> MembraneReference.DOHOL
            else -> null
        }
        MembraneDrumGenre.DUB_NYABINGHI_MEM -> when (role) {
            MembranePadRole.TAIKO_BOOM, MembranePadRole.DEEP_TOM, MembranePadRole.MALLET_ROLL -> MembraneReference.NYABINGHI_FUNDEH
            MembranePadRole.MID_FRAME -> MembraneReference.FLOOR_TOM
            MembranePadRole.RIM_CLICK -> MembraneReference.CROSS_STICK
            else -> null
        }
        MembraneDrumGenre.INDUSTRIAL_MEM -> when (role) {
            MembranePadRole.TAIKO_BOOM, MembranePadRole.DEEP_TOM, MembranePadRole.MID_FRAME, MembranePadRole.MALLET_ROLL -> MembraneReference.INDUSTRIAL_SHELL
            MembranePadRole.SNARE_MEMBRANE -> MembraneReference.MARCHING_SNARE
            else -> null
        }
        MembraneDrumGenre.ROTO_OCTOBAN -> when (role) {
            MembranePadRole.TAIKO_BOOM, MembranePadRole.DEEP_TOM, MembranePadRole.MID_FRAME, MembranePadRole.HIGH_TABLA, MembranePadRole.MALLET_ROLL -> MembraneReference.ROTO_TOM
            MembranePadRole.RIM_CLICK -> MembraneReference.CROSS_STICK
            MembranePadRole.SNARE_MEMBRANE -> null
        }
        MembraneDrumGenre.ANY -> null
    }
}
