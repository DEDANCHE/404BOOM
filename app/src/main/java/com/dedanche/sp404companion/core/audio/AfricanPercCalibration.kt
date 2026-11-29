package com.dedanche.sp404companion.core.audio

import kotlin.math.pow

/** Partial frequencies relative to the played note and their excitation weights. */
internal class AfricanAcousticModes(val ratios: DoubleArray, val weights: DoubleArray)

/**
 * Acoustic references for generated patches:
 * - VCSL (sgossner/VCSL@c1ea7bcc), Traditional Mallet balafon and Zimbabwean
 *   Nyamaropa and Mavembe mbiras, CC0.
 * - Michi Henning, "Djembe bass, tone, tonpalo, slap" (Wikimedia Commons),
 *   and Ramon Di Pasquale, "Djembé" (Freesound 507878).
 * - jonopodmore and memexikon, shekere strikes (Freesound 607221 and 644), CC0.
 */
internal object AfricanPercCalibration {
    fun voice(patch: AfricanPercPatch, djembeCavityHz: Float? = null): AfricanPercPatch {
        val strikeVariation = (patch.seed and 255) / 255f
        val drumCavityHz = djembeCavityHz ?: (76f + 33f * strikeVariation)
        return when (patch.voiceType) {
            AfricanPercVoice.DJEMBE_BASS -> patch.copy(
                decayMs = (patch.decayMs * (0.80f - 0.008f * (patch.fundamentalHz - 80f))).coerceIn(65f, 180f),
                pitchBendSemi = patch.pitchBendSemi * 0.10f,
                cavityHz = patch.fundamentalHz,
                cutoffHz = minOf(patch.cutoffHz, 2600f),
                referenceCalibrated = true
            )
            AfricanPercVoice.DJEMBE_OPEN -> patch.copy(
                // The open strokes reach -20 dB after about 130 ms at both drum sizes.
                decayMs = (patch.decayMs * 0.27f).coerceIn(45f, 82f),
                pitchBendSemi = patch.pitchBendSemi * 0.26f,
                cavityHz = drumCavityHz,
                cutoffHz = minOf(patch.cutoffHz, 4800f),
                referenceCalibrated = true
            )
            AfricanPercVoice.DJEMBE_SLAP -> patch.copy(
                pitchBendSemi = patch.pitchBendSemi * 0.22f,
                cavityHz = drumCavityHz,
                cutoffHz = (patch.cutoffHz * 0.78f).coerceIn(4500f, 8200f),
                referenceCalibrated = true
            )
            AfricanPercVoice.DJEMBE_MUTE -> patch.copy(
                // The stopped strikes reach -20 dB after 30–50 ms.
                decayMs = patch.decayMs.coerceIn(55f, 95f),
                pitchBendSemi = patch.pitchBendSemi * 0.28f,
                cavityHz = drumCavityHz,
                referenceCalibrated = true
            )
            AfricanPercVoice.BALAFON_BAR -> patch.copy(
                // Recorded bar T20 is 120–190 ms. The resonator uses a time constant.
                decayMs = (patch.decayMs * 0.21f).coerceIn(48f, 86f),
                pitchBendSemi = 0f,
                cavityHz = patch.fundamentalHz,
                referenceCalibrated = true
            )
            AfricanPercVoice.MBIRA_TINE -> patch.copy(
                // The lower keys of the sampled mbiras ring much longer than the upper keys.
                decayMs = (patch.decayMs * 0.52f * (650f / patch.fundamentalHz).pow(2.6f)).coerceIn(45f, 460f),
                pitchBendSemi = 0f,
                referenceCalibrated = true
            )
            AfricanPercVoice.SHEKERE_RATTLE -> {
                val gourdHz = 95f + 113f * strikeVariation
                patch.copy(
                    fundamentalHz = gourdHz,
                    cavityHz = gourdHz,
                    cavityMix = maxOf(patch.cavityMix, 0.30f),
                    decayMs = (patch.decayMs * 0.54f).coerceIn(48f, 115f),
                    cutoffHz = minOf(patch.cutoffHz, 10500f),
                    referenceCalibrated = true
                )
            }
            else -> patch
        }
    }

    private val mbiraModes = AfricanAcousticModes(
        doubleArrayOf(1.0, 5.15),
        doubleArrayOf(1.0, 0.62)
    )

    fun modalModes(patch: AfricanPercPatch): AfricanAcousticModes? = when (patch.voiceType) {
        AfricanPercVoice.BALAFON_BAR -> {
            // Low bars have wider partial spacing than the bars above 500 Hz.
            val lowToMid = ((patch.fundamentalHz - 280.0) / 240.0).coerceIn(0.0, 1.0)
            val midToHigh = ((patch.fundamentalHz - 520.0) / 525.0).coerceIn(0.0, 1.0)
            AfricanAcousticModes(
                doubleArrayOf(1.0, 3.85 - 0.70 * lowToMid - 0.65 * midToHigh, 8.10 - 2.33 * lowToMid - 1.33 * midToHigh),
                doubleArrayOf(1.0, 0.86 - 0.49 * lowToMid - 0.18 * midToHigh, 0.22 - 0.09 * midToHigh)
            )
        }
        AfricanPercVoice.MBIRA_TINE -> mbiraModes
        else -> null
    }
}
