package com.dedanche.sp404companion.core.audio

/** Acoustic model chosen when a LAT pad is generated and saved with its patch. */
enum class LatReferenceVoice(
    internal val body: HandPercBody,
    internal val ratios: DoubleArray? = null,
    internal val weights: DoubleArray? = null
) {
    CONGA(
        HandPercBody.CONGA, doubleArrayOf(1.0, 1.63, 1.99, 2.37, 2.91, 3.53),
        doubleArrayOf(1.0, 0.28, 0.15, 0.08, 0.06, 0.05)
    ),
    BONGO(
        HandPercBody.BONGO, doubleArrayOf(1.0, 1.43, 1.96, 2.45, 2.88, 3.27),
        doubleArrayOf(1.0, 0.63, 0.40, 0.12, 0.10, 0.05)
    ),
    TIMBALE(
        HandPercBody.TIMBALE, doubleArrayOf(1.0, 1.95, 2.45, 2.90, 3.28, 4.14),
        doubleArrayOf(1.0, 0.16, 0.10, 0.12, 0.07, 0.06)
    ),
    SURDO(
        HandPercBody.SURDO_TAMBORA, doubleArrayOf(1.0, 2.0, 2.60, 3.05, 3.55, 4.10),
        doubleArrayOf(1.0, 0.30, 0.17, 0.12, 0.06, 0.04)
    ),
    CAJON(
        HandPercBody.CAJON, doubleArrayOf(1.0, 1.78, 3.18, 4.10, 5.94, 7.90),
        doubleArrayOf(1.0, 0.26, 0.13, 0.10, 0.06, 0.05)
    ),
    CLAVE(
        HandPercBody.CLAVE_WOOD, doubleArrayOf(1.0, 0.93, 1.03, 2.76, 5.40, 8.93),
        doubleArrayOf(1.0, 0.35, 0.22, 0.11, 0.04, 0.02)
    ),
    CAMPANA(
        HandPercBody.CAMPANA_AGOGO, doubleArrayOf(1.0, 1.96, 2.85, 3.89, 5.05, 6.35),
        doubleArrayOf(1.0, 0.24, 0.25, 0.50, 0.32, 0.18)
    ),
    AGOGO_LOW(
        HandPercBody.CAMPANA_AGOGO, doubleArrayOf(1.0, 2.85, 3.91, 4.53, 5.14, 6.50),
        doubleArrayOf(1.0, 0.18, 0.09, 0.06, 0.05, 0.06)
    ),
    AGOGO_HIGH(
        HandPercBody.CAMPANA_AGOGO, doubleArrayOf(1.0, 2.21, 3.23, 3.57, 4.60, 5.23),
        doubleArrayOf(1.0, 0.90, 0.25, 0.50, 0.38, 0.24)
    ),
    GUIRO(HandPercBody.SHAKER_GUIRO),
    CABASA(HandPercBody.SHAKER_GUIRO),
    MARACAS(HandPercBody.SHAKER_GUIRO),
    PANDEIRO(
        HandPercBody.PANDEIRO_FRAME, doubleArrayOf(1.0, 1.68, 2.50, 3.27, 4.12, 5.16),
        doubleArrayOf(1.0, 0.42, 0.22, 0.12, 0.07, 0.05)
    ),
    CUICA(HandPercBody.CUICA)
}

/**
 * Measured references: VCSL c1ea7bcc (congas, bongos, cajón, claves, bells, güiro, cabasa),
 * Virtuosity Drums 9f04cf9a (timbale heads, cuíca), and FreePats e54eb291 (maracas).
 * Freesound supplements slap, pandeiro and surdo: 512070, 412445, 197314, 158919,
 * 844751, 527967, 36127, 36110, and 394583.
 * Patch decay controls oscillator time constants. It is shorter than the recorded T20.
 */
internal object LatReferenceVoicing {
    fun forPad(
        label: String,
        patch: HandPercPatch,
        fitScaleHz: (Float, Float, Float) -> Float
    ): HandPercPatch {
        val voice = match(label, patch) ?: return patch
        val open = patch.articulation == HandPercArticulation.OPEN
        val muffled = patch.articulation == HandPercArticulation.MUFFLED
        val slap = patch.articulation == HandPercArticulation.SLAP
        val hz = patch.carrierHz
        val decay = patch.decayMs
        val voiced = when (voice) {
            LatReferenceVoice.CONGA -> patch.copy(
                carrierHz = when {
                    muffled -> fitScaleHz(hz * 0.44f, 72f, 102f)
                    hz < 105f -> hz // Root-locked bass pad.
                    else -> fitScaleHz(hz, 122f, 287f)
                },
                cavityHz = (80f + (patch.cavityHz - 110f) * 0.12f).coerceIn(74f, 93f),
                cavityMix = patch.cavityMix * if (muffled) 0.80f else 0.58f,
                squeezeSemi = patch.squeezeSemi * 0.23f,
                decayMs = (decay * if (muffled || slap) 0.66f else 0.41f).coerceIn(52f, 178f)
            )
            LatReferenceVoice.BONGO -> patch.copy(
                carrierHz = fitScaleHz(hz, 245f, 490f),
                decayMs = (decay * if (muffled) 0.76f else if (slap) 0.54f else 0.37f).coerceIn(45f, 155f),
                cavityMix = patch.cavityMix * 0.65f,
                squeezeSemi = patch.squeezeSemi * 0.22f
            )
            LatReferenceVoice.TIMBALE -> patch.copy(
                carrierHz = when {
                    label.endsWith("Hembra") -> fitScaleHz(hz * 0.55f, 153f, 195f)
                    label.endsWith("Macho") -> fitScaleHz(hz * 0.55f, 200f, 248f)
                    else -> fitScaleHz(hz * 0.55f, 153f, 248f)
                },
                decayMs = (decay * 0.34f).coerceIn(60f, 103f),
                cavityMix = patch.cavityMix * 0.42f,
                squeezeSemi = patch.squeezeSemi * 0.15f
            )
            LatReferenceVoice.SURDO -> patch.copy(
                decayMs = decay * if (open) 0.78f else if (muffled) 0.38f else 0.55f,
                squeezeSemi = patch.squeezeSemi * 0.25f
            )
            LatReferenceVoice.CAJON -> patch.copy(
                carrierHz = if (slap || hz < 95f) hz else fitScaleHz(hz * 0.65f, 68f, 105f),
                cavityHz = (80f + (patch.cavityHz - 110f) * 0.16f).coerceIn(68f, 96f),
                decayMs = (decay * if (slap || muffled) 0.50f else 0.22f).coerceAtLeast(35f),
                squeezeSemi = patch.squeezeSemi * 0.22f
            )
            LatReferenceVoice.CLAVE -> patch.copy(
                carrierHz = fitScaleHz(hz, 1850f, 2550f),
                decayMs = (decay * if (slap) 0.81f else 0.60f).coerceIn(37f, 77f),
                cavityMix = patch.cavityMix * 0.22f,
                squeezeSemi = 0f
            )
            LatReferenceVoice.CAMPANA -> patch.copy(
                carrierHz = fitScaleHz(hz, 430f, 750f),
                decayMs = (decay * if (open) 0.27f else 0.43f).coerceIn(38f, 112f),
                cavityMix = patch.cavityMix * 0.36f,
                squeezeSemi = 0f
            )
            LatReferenceVoice.AGOGO_LOW -> patch.copy(
                carrierHz = fitScaleHz(1046f + (hz - 625f) * 0.24f, 960f, 1140f),
                decayMs = (decay * if (slap) 1.68f else 1.26f).coerceIn(205f, 440f),
                cavityMix = patch.cavityMix * 0.20f,
                squeezeSemi = 0f
            )
            LatReferenceVoice.AGOGO_HIGH -> patch.copy(
                carrierHz = fitScaleHz(1487f + (hz - 900f) * 0.24f, 1360f, 1620f),
                decayMs = (decay * if (slap) 0.58f else 0.38f).coerceIn(50f, 128f),
                cavityMix = patch.cavityMix * 0.20f,
                squeezeSemi = 0f
            )
            LatReferenceVoice.GUIRO -> patch.copy(
                decayMs = (decay * 1.65f).coerceIn(155f, 680f),
                cavityMix = patch.cavityMix * 0.60f
            )
            LatReferenceVoice.CABASA -> patch.copy(
                decayMs = (decay * 0.31f).coerceIn(35f, 56f),
                cavityMix = patch.cavityMix * 0.15f,
                toneHz = maxOf(patch.toneHz, 12600f)
            )
            LatReferenceVoice.MARACAS -> patch.copy(
                decayMs = (decay * if (muffled) 1.65f else 0.74f).coerceIn(65f, 180f),
                cavityMix = patch.cavityMix * 0.45f
            )
            LatReferenceVoice.PANDEIRO -> patch.copy(
                carrierHz = if (slap) fitScaleHz(hz * 0.75f, 145f, 250f) else fitScaleHz(hz * 0.67f, 106f, 189f),
                decayMs = (decay * if (slap) 0.42f else if (muffled) 0.87f else 0.52f).coerceIn(42f, 190f),
                squeezeSemi = patch.squeezeSemi * 0.22f
            )
            LatReferenceVoice.CUICA -> patch.copy(
                carrierHz = fitScaleHz(hz * 1.12f, 210f, 550f),
                decayMs = decay * 1.12f,
                cavityMix = patch.cavityMix * 0.65f,
                squeezeSemi = patch.squeezeSemi * 0.78f
            )
        }
        return voiced.copy(latReferenceVoice = voice).validated()
    }

    // Built-in kit recipes reuse bodies for other named instruments (e.g. timbale for
    // repinique). Match their source instrument during generation, before user renaming.
    private fun match(label: String, patch: HandPercPatch): LatReferenceVoice? {
        val name = label.lowercase()
        val art = patch.articulation
        return when (patch.body) {
            HandPercBody.CONGA -> LatReferenceVoice.CONGA.takeIf {
                art != HandPercArticulation.HEEL_TOE && ("conga" in name || "quinto" in name || "tumba" in name)
            }
            HandPercBody.BONGO -> LatReferenceVoice.BONGO.takeIf {
                name.startsWith("bongo") && art != HandPercArticulation.HEEL_TOE
            }
            HandPercBody.TIMBALE -> LatReferenceVoice.TIMBALE.takeIf {
                "timb" in name && art == HandPercArticulation.OPEN
            }
            HandPercBody.SURDO_TAMBORA -> LatReferenceVoice.SURDO.takeIf { name.startsWith("surdo") }
            HandPercBody.CAJON -> LatReferenceVoice.CAJON.takeIf {
                name.startsWith("cajon") && art != HandPercArticulation.HEEL_TOE
            }
            HandPercBody.CLAVE_WOOD -> LatReferenceVoice.CLAVE.takeIf { "clave" in name || name.endsWith(" clv") }
            HandPercBody.CAMPANA_AGOGO -> when {
                name.startsWith("agogo") && (name.endsWith(" hi") || name.endsWith(" high")) -> LatReferenceVoice.AGOGO_HIGH
                name.startsWith("agogo") -> LatReferenceVoice.AGOGO_LOW
                "campana" in name || "cowbell" in name || name == "bongo bell" || name == "cha-cha bell" -> LatReferenceVoice.CAMPANA
                else -> null
            }
            HandPercBody.SHAKER_GUIRO -> when {
                "guiro" in name && art == HandPercArticulation.SCRAPE -> LatReferenceVoice.GUIRO
                name.startsWith("cabasa") -> LatReferenceVoice.CABASA
                name.startsWith("maraca") -> LatReferenceVoice.MARACAS
                else -> null
            }
            HandPercBody.PANDEIRO_FRAME -> LatReferenceVoice.PANDEIRO.takeIf {
                name.startsWith("pandeiro") && art != HandPercArticulation.HEEL_TOE
            }
            HandPercBody.CUICA -> LatReferenceVoice.CUICA.takeIf { name.startsWith("cuica") }
        }
    }
}
