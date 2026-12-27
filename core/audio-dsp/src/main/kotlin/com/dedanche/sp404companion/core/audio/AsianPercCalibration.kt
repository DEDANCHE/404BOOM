package com.dedanche.sp404companion.core.audio

import kotlin.math.log2
import kotlin.math.roundToInt

/** Voicing stored on newly generated [ASI] patches with a matching acoustic reference. */
enum class AsianReferenceVoice(
    val engineVoice: AsianPercVoice,
    val ratios: DoubleArray,
    val weights: DoubleArray
) {
    TAIKO(
        AsianPercVoice.TAIKO_BARREL, doubleArrayOf(1.0, 1.41, 1.74, 2.15, 2.62, 3.18, 3.64),
        doubleArrayOf(1.0, 0.50, 0.26, 0.33, 0.15, 0.15, 0.07)
    ),
    JANGGU_KUNG(
        AsianPercVoice.JANGGU_HEAD, doubleArrayOf(1.0, 1.87, 2.00, 3.01, 3.60, 4.31, 5.15),
        doubleArrayOf(1.0, 0.17, 0.07, 0.12, 0.07, 0.04, 0.03)
    ),
    JANGGU_DEOK(
        AsianPercVoice.JANGGU_HEAD, doubleArrayOf(1.0, 0.72, 1.34, 1.96, 2.31, 2.60, 3.18),
        doubleArrayOf(1.0, 0.62, 0.33, 0.45, 0.72, 0.54, 0.29)
    ),
    KENDANG_AGENG(
        AsianPercVoice.TAIKO_BARREL, doubleArrayOf(1.0, 2.15, 2.92, 3.56, 4.29, 5.61, 6.4),
        doubleArrayOf(1.0, 0.26, 0.22, 0.12, 0.10, 0.08, 0.06)
    ),
    KENDANG_CIBLON(
        AsianPercVoice.TAIKO_BARREL, doubleArrayOf(1.0, 1.31, 1.79, 2.47, 2.66, 3.15, 3.92),
        doubleArrayOf(1.0, 0.41, 0.39, 0.33, 0.29, 0.17, 0.09)
    ),
    KENDANG_KETIPUNG(
        AsianPercVoice.JANGGU_HEAD, doubleArrayOf(1.0, 1.34, 1.82, 2.49, 2.89, 3.59, 4.64),
        doubleArrayOf(1.0, 0.12, 0.10, 0.12, 0.12, 0.09, 0.05)
    ),
    KENDANG_TAK(
        AsianPercVoice.JANGGU_HEAD, doubleArrayOf(1.0, 0.88, 0.76, 1.35, 1.49, 1.82, 2.47),
        doubleArrayOf(1.0, 0.81, 0.55, 0.71, 0.47, 0.24, 0.14)
    ),
    MOKUGYO(
        AsianPercVoice.MOKUGYO_WOOD, doubleArrayOf(1.0, 0.88, 1.66, 2.49, 3.49, 4.62, 5.76),
        doubleArrayOf(1.0, 0.18, 0.12, 0.10, 0.07, 0.04, 0.03)
    ),
    XIAOLUO(
        AsianPercVoice.OPERA_GONG, doubleArrayOf(1.0, 1.53, 1.99, 2.78, 3.89, 4.28, 6.03),
        doubleArrayOf(1.0, 0.40, 0.87, 0.36, 0.66, 0.36, 0.22)
    ),
    DALUO(
        AsianPercVoice.OPERA_GONG, doubleArrayOf(1.0, 1.91, 2.59, 3.48, 4.40, 6.89, 8.42),
        doubleArrayOf(1.0, 0.37, 0.44, 0.79, 0.46, 0.25, 0.17)
    ),
    NAOBO(
        AsianPercVoice.CHAPPA_CYMBAL, doubleArrayOf(1.0, 1.15, 1.66, 2.21, 2.72, 2.93, 3.71),
        doubleArrayOf(0.86, 0.81, 0.48, 0.37, 0.62, 0.56, 0.31)
    ),
    BONANG_BARUNG(
        AsianPercVoice.GAMELAN_BRONZE, doubleArrayOf(1.0, 1.82, 2.94, 3.55, 5.06, 6.42, 8.11),
        doubleArrayOf(1.0, 0.14, 0.12, 0.18, 0.10, 0.07, 0.05)
    ),
    BONANG_PANERUS(
        AsianPercVoice.GAMELAN_BRONZE, doubleArrayOf(1.0, 1.65, 3.02, 4.07, 4.98, 6.10, 7.87),
        doubleArrayOf(1.0, 0.07, 0.18, 0.09, 0.08, 0.07, 0.04)
    ),
    KENONG(
        AsianPercVoice.GAMELAN_BRONZE, doubleArrayOf(1.0, 1.53, 2.24, 2.78, 3.45, 4.64, 5.72),
        doubleArrayOf(1.0, 0.10, 0.09, 0.09, 0.07, 0.06, 0.04)
    ),
    GONG_AGENG(
        AsianPercVoice.GAMELAN_BRONZE, doubleArrayOf(1.0, 0.805, 1.21, 2.12, 2.43, 3.25, 4.19),
        doubleArrayOf(1.0, 0.22, 0.07, 0.08, 0.08, 0.05, 0.04)
    ),
    CHENDA(
        AsianPercVoice.TAIKO_BARREL, doubleArrayOf(1.000, 1.513, 2.191, 2.898, 3.554, 5.157, 6.449),
        doubleArrayOf(1.000, 0.678, 0.377, 0.271, 0.176, 0.093, 0.052)
    ),
    UDAKU(
        AsianPercVoice.JANGGU_HEAD, doubleArrayOf(1.000, 1.384, 1.996, 2.996, 4.007, 4.637, 6.032),
        doubleArrayOf(1.000, 0.092, 0.059, 0.097, 0.083, 0.078, 0.101)
    ),
    BIANZHONG(
        AsianPercVoice.GAMELAN_BRONZE, doubleArrayOf(1.000, 1.403, 1.933, 2.799, 3.670, 4.299, 5.739),
        doubleArrayOf(1.000, 0.450, 0.145, 0.160, 0.030, 0.017, 0.004)
    ),
    TANGGU(
        AsianPercVoice.TAIKO_BARREL, doubleArrayOf(1.000, 1.300, 2.031, 2.537, 3.383, 4.381, 5.963),
        doubleArrayOf(1.000, 0.105, 0.059, 0.088, 0.031, 0.028, 0.009)
    ),
    LUO(
        AsianPercVoice.OPERA_GONG, doubleArrayOf(1.000, 1.615, 2.025, 2.542, 3.520, 4.853, 6.080),
        doubleArrayOf(1.000, 0.232, 0.295, 0.157, 0.138, 0.163, 0.082)
    )
}

/**
 * References: Floe Taiko Drums (98b4bd1e), Casa da Música / Digitópia (2c71a7d4),
 * National Gugak Center (KOGL Type 1, Janggu_3 and Janggu_5), jonopodmore (607215),
 * and Mi Tian et al., Beijing Opera Percussion Instrument Dataset, ICASSP 2014.
 * Times below are mapped to the synth's per-voice exponential decay, not sample lengths.
 */
object AsianPercCalibration {
    fun forPad(
        label: String,
        patch: AsianPercPatch,
        genre: AsianPercGenre,
        rootNote: Int,
        scale: MusicalScale
    ): AsianPercPatch {
        val reference = (patch.referenceVoice ?: match(label, genre))
            ?.takeIf { it.engineVoice == patch.voiceType } ?: return patch
        val hz = patch.fundamentalHz
        val decay = patch.decayMs

        fun fit(minHz: Float, maxHz: Float, targetHz: Float = hz): Float {
            val midi = (69.0 + 12.0 * log2(targetHz.toDouble() / 440.0)).roundToInt()
            return percussionScaleHz(midi, rootNote, scale, minHz, maxHz)
        }

        val voiced = when (reference) {
            // Dedicated ensemble slots already carry these tunings and envelopes.
            AsianReferenceVoice.CHENDA, AsianReferenceVoice.UDAKU, AsianReferenceVoice.BIANZHONG,
            AsianReferenceVoice.TANGGU, AsianReferenceVoice.LUO -> patch
            AsianReferenceVoice.TAIKO -> patch.copy(
                fundamentalHz = if (label == "Nagado Don") fit(69f, 129f) else hz,
                decayMs = decay * 1.28f,
                pitchGlideSemi = patch.pitchGlideSemi * 0.14f,
                pitchGlideMs = patch.pitchGlideMs * 0.70f,
                barrelResonance = patch.barrelResonance * 0.74f
            )
            AsianReferenceVoice.JANGGU_KUNG -> patch.copy(
                fundamentalHz = fit(73f, 96f),
                decayMs = (decay * 1.74f).coerceIn(475f, 625f),
                pitchGlideSemi = patch.pitchGlideSemi * 0.13f,
                barrelResonance = patch.barrelResonance * 0.54f
            )
            AsianReferenceVoice.JANGGU_DEOK -> patch.copy(
                fundamentalHz = fit(277f, 370f),
                pitchGlideSemi = patch.pitchGlideSemi * 0.17f
            )
            AsianReferenceVoice.KENDANG_AGENG -> patch.copy(
                fundamentalHz = fit(79f, 118f),
                decayMs = (decay * 0.55f).coerceIn(285f, 420f),
                pitchGlideSemi = patch.pitchGlideSemi * 0.13f
            )
            AsianReferenceVoice.KENDANG_CIBLON -> patch.copy(
                fundamentalHz = fit(185f, 320f, hz * 1.65f),
                decayMs = decay * 0.48f,
                pitchGlideSemi = patch.pitchGlideSemi * 0.19f
            )
            AsianReferenceVoice.KENDANG_KETIPUNG -> patch.copy(
                fundamentalHz = fit(174f, 251f, hz * 1.75f),
                decayMs = decay * 0.69f,
                pitchGlideSemi = patch.pitchGlideSemi * 0.20f
            )
            AsianReferenceVoice.KENDANG_TAK -> patch.copy(
                fundamentalHz = fit(455f, 650f, hz * 1.60f),
                decayMs = decay * 0.82f,
                pitchGlideSemi = patch.pitchGlideSemi * 0.19f
            )
            AsianReferenceVoice.MOKUGYO -> patch.copy(
                fundamentalHz = fit(1500f, 2090f, hz * 3.75f),
                decayMs = (decay * 0.50f).coerceIn(45f, 78f),
                barrelResonance = patch.barrelResonance * 0.40f
            )
            AsianReferenceVoice.XIAOLUO -> patch.copy(
                fundamentalHz = fit(570f, 1020f),
                decayMs = (decay * 0.50f).coerceIn(190f, 380f),
                pitchGlideSemi = patch.pitchGlideSemi * 0.35f,
                pitchGlideMs = patch.pitchGlideMs * 1.65f,
                ombakBeatHz = 0f,
                barrelResonance = patch.barrelResonance * 0.46f
            )
            AsianReferenceVoice.DALUO -> patch.copy(
                fundamentalHz = fit(185f, 360f),
                decayMs = (decay * 1.63f).coerceIn(980f, 1830f),
                pitchGlideSemi = patch.pitchGlideSemi * 0.51f,
                pitchGlideMs = patch.pitchGlideMs * 1.72f,
                ombakBeatHz = 0f,
                barrelResonance = patch.barrelResonance * 0.46f
            )
            AsianReferenceVoice.NAOBO -> patch.copy(
                fundamentalHz = fit(1040f, 1640f, hz * 1.20f),
                decayMs = if (label == "Naobo Cls") (decay * 2.8f).coerceIn(185f, 310f)
                    else (decay * 1.92f).coerceIn(870f, 1590f),
                ombakBeatHz = 0f
            )
            AsianReferenceVoice.BONANG_BARUNG, AsianReferenceVoice.BONANG_PANERUS -> {
                val low = reference == AsianReferenceVoice.BONANG_BARUNG
                patch.copy(
                    fundamentalHz = if (low) fit(273f, 555f) else fit(556f, 925f),
                    decayMs = decay * if (low) 1.32f else 1.12f,
                    ombakBeatHz = 0f,
                    barrelResonance = patch.barrelResonance * 0.42f
                )
            }
            AsianReferenceVoice.KENONG -> patch.copy(
                fundamentalHz = fit(272f, 520f),
                decayMs = (decay * 0.21f).coerceIn(140f, 340f),
                ombakBeatHz = 0f,
                barrelResonance = patch.barrelResonance * 0.40f
            )
            AsianReferenceVoice.GONG_AGENG -> patch.copy(
                fundamentalHz = fit(78f, 118f),
                decayMs = (decay * 1.40f).coerceIn(1890f, 2400f),
                ombakBeatHz = 0f,
                pitchGlideSemi = 0f,
                barrelResonance = patch.barrelResonance * 0.56f
            )
        }
        return voiced.copy(referenceVoice = reference)
    }

    // The same synth voice also backs genre-specific instruments without matching references.
    private fun match(label: String, genre: AsianPercGenre): AsianReferenceVoice? = when (label) {
        "Odaiko Boom", "O-Daiko Stage", "LoFi Odaiko", "Temple Taiko", "Nagado Don" -> AsianReferenceVoice.TAIKO
        "Janggu Kung" -> AsianReferenceVoice.JANGGU_KUNG
        "Janggu Chae" -> AsianReferenceVoice.JANGGU_DEOK
        "Kendang Ageng" -> AsianReferenceVoice.KENDANG_AGENG
        "Kendang Ciblon" -> AsianReferenceVoice.KENDANG_CIBLON
        "Kendang Ketip" -> AsianReferenceVoice.KENDANG_KETIPUNG.takeIf { genre == AsianPercGenre.JAVANESE_GAMELAN }
        "Kendang Tak" -> AsianReferenceVoice.KENDANG_TAK.takeIf { genre == AsianPercGenre.JAVANESE_GAMELAN }
        "Mokugyo", "Mokugyo Mid", "Mokugyo Hi", "Dust Mokugyo" -> AsianReferenceVoice.MOKUGYO
        "Xiaoluo Up" -> AsianReferenceVoice.XIAOLUO
        "Daluo Down" -> AsianReferenceVoice.DALUO
        "Naobo Cls", "Naobo Crash" -> AsianReferenceVoice.NAOBO
        "Bonang Lo" -> AsianReferenceVoice.BONANG_BARUNG
        "Bonang Hi" -> AsianReferenceVoice.BONANG_PANERUS
        "Kenong" -> AsianReferenceVoice.KENONG
        "Gong Ageng" -> AsianReferenceVoice.GONG_AGENG.takeIf { genre != AsianPercGenre.BALINESE_KECAK }
        else -> null
    }
}
