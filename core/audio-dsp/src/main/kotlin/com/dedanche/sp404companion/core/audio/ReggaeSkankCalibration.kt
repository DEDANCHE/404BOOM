package com.dedanche.sp404companion.core.audio

import kotlin.math.ln
import kotlin.math.pow

/**
 * External CC0-1.0 one-shot reference medians for [ReggaeSkankSynth], measured across 138
 * FreePats recordings (Stratocaster FSBS Clean, Upright Piano KW, Hammond Percussive/Drawbar
 * Organ, Spanish Classical Nylon Guitar). See docs/sk-calibration.md and docs/sk-reference-medians.csv.
 *
 * Applied once when generating a kit (zero reference audio read at synthesis time).
 */
internal object ReggaeSkankCalibration {
    // Measured low/mid/high dominant register Hz, measured D20 decay curve (ms),
    // 120 ms skank-window centroid (Hz), 30 ms attack HF energy (%), and 150 ms crest factor (dB).
    data class ReferenceCurve(
        val lowHz: Float,
        val midHz: Float,
        val highHz: Float,
        val d20LowMs: Float,
        val d20MidMs: Float,
        val d20HighMs: Float,
        val centroidHz: Float,
        val hfAtkPct: Float,
        val crestDb: Float
    ) {
        fun decayRatio(hz: Float): Float {
            fun interp(x: Float, y: Float, a: Float, b: Float): Float {
                val t = (ln(hz.coerceAtLeast(40f) / x) / ln(y / x)).coerceIn(0f, 1f)
                return a * (b / a).pow(t)
            }
            val measured = if (hz < midHz) interp(lowHz, midHz, d20LowMs, d20MidMs)
            else interp(midHz, highHz, d20MidMs, d20HighMs)
            return (measured / d20MidMs).coerceIn(0.62f, 1.48f)
        }
    }

    // FreePats-FSBS-Clean (18 loud + 8 soft Fender Strat bridge recordings, CC0-1.0)
    val stratLoud = ReferenceCurve(
        lowHz = 304.7f, midHz = 1669.9f, highHz = 2144.5f,
        d20LowMs = 4850f, d20MidMs = 1265f, d20HighMs = 1935f,
        centroidHz = 1739.4f, hfAtkPct = 27.18f, crestDb = 10.25f
    )
    val stratSoft = ReferenceCurve(
        lowHz = 193.4f, midHz = 328.1f, highHz = 1145.5f,
        d20LowMs = 5350f, d20MidMs = 3300f, d20HighMs = 1390f,
        centroidHz = 609.4f, hfAtkPct = 4.25f, crestDb = 9.27f
    )

    // FreePats-UprightKW (14 loud vH + 12 soft vL Kawai upright piano recordings, CC0-1.0)
    val uprightLoud = ReferenceCurve(
        lowHz = 246.1f, midHz = 521.5f, highHz = 808.6f,
        d20LowMs = 710f, d20MidMs = 430f, d20HighMs = 305f,
        centroidHz = 524.4f, hfAtkPct = 0.20f, crestDb = 8.52f
    )
    val uprightSoft = ReferenceCurve(
        lowHz = 243.2f, midHz = 339.8f, highHz = 682.6f,
        d20LowMs = 890f, d20MidMs = 715f, d20HighMs = 335f,
        centroidHz = 454.2f, hfAtkPct = 0.01f, crestDb = 8.05f
    )

    // FreePats-Organ (28 percussive + 16 drawbar Hammond recordings, CC0-1.0)
    val organDrawbar = ReferenceCurve(
        lowHz = 82.0f, midHz = 328.1f, highHz = 1658.2f,
        d20LowMs = 4990f, d20MidMs = 4420f, d20HighMs = 3720f,
        centroidHz = 362.3f, hfAtkPct = 1.22f, crestDb = 8.27f
    )
    val organPerc = ReferenceCurve(
        lowHz = 117.2f, midHz = 263.7f, highHz = 1043.0f,
        d20LowMs = 5810f, d20MidMs = 4480f, d20HighMs = 4950f,
        centroidHz = 271.9f, hfAtkPct = 0.13f, crestDb = 7.49f
    )

    // FreePats-SpanishGuitar (42 nylon classical guitar recordings, CC0-1.0)
    val nylonGuitar = ReferenceCurve(
        lowHz = 190.4f, midHz = 290.0f, highHz = 679.7f,
        d20LowMs = 1665f, d20MidMs = 1240f, d20HighMs = 605f,
        centroidHz = 359.7f, hfAtkPct = 1.15f, crestDb = 8.83f
    )

    fun curveFor(style: ReggaeSkankStyle, articulation: ReggaeSkankArticulation): ReferenceCurve = when (style) {
        ReggaeSkankStyle.STRAT_CHOP -> if (articulation == ReggaeSkankArticulation.SOFT) stratSoft else stratLoud
        ReggaeSkankStyle.PIANO_BANG -> if (articulation == ReggaeSkankArticulation.SOFT) uprightSoft else uprightLoud
        ReggaeSkankStyle.ORGAN_BUBBLE -> when (articulation) {
            ReggaeSkankArticulation.SOFT, ReggaeSkankArticulation.MUTED -> organPerc
            else -> organDrawbar
        }
        ReggaeSkankStyle.NYABINGHI -> nylonGuitar
    }

    /** Register-aware decay slope from measured D20 curves (used per chord note at render time). */
    fun registerDecayScale(style: ReggaeSkankStyle, articulation: ReggaeSkankArticulation, hz: Double): Double {
        val ratio = curveFor(style, articulation).decayRatio(hz.toFloat()).toDouble()
        // Blend measured natural register decay gently so short reggae chops stay tight and musical.
        return ratio.pow(0.45).coerceIn(0.76, 1.28)
    }

    /**
     * Pulls generated skank patch parameters gently toward the measured FreePats CC0 targets
     * (register decay, spectral centroid / tone cutoff, attack brightness, and crest drive).
     */
    fun apply(patch: ReggaeSkankPatch): ReggaeSkankPatch {
        val curve = curveFor(patch.style, patch.articulation)
        val rootHz = (440.0 * 2.0.pow((patch.rootMidi - 69) / 12.0)).toFloat()
        val regDecay = curve.decayRatio(rootHz).pow(0.35f).coerceIn(0.82f, 1.22f)

        // Map measured 120 ms centroid to dry low-pass cutoff target while keeping room for chord harmonics.
        val targetToneHz = when (patch.style) {
            ReggaeSkankStyle.STRAT_CHOP -> if (patch.articulation == ReggaeSkankArticulation.SOFT) 1950f else 3350f
            ReggaeSkankStyle.PIANO_BANG -> if (patch.articulation == ReggaeSkankArticulation.SOFT) 1680f else 2250f
            ReggaeSkankStyle.ORGAN_BUBBLE -> if (
                patch.articulation == ReggaeSkankArticulation.SOFT ||
                patch.articulation == ReggaeSkankArticulation.MUTED
            ) 1720f else 2350f
            ReggaeSkankStyle.NYABINGHI -> 1580f
        }
        val blendedTone = (patch.toneHz * 0.45f + targetToneHz * 0.55f).coerceIn(500f, 9200f)

        // Nudge brightness using measured 30 ms attack HF ratio (Strat 27.2% vs Nylon 1.15% vs Piano 0.2%).
        val hfTarget = when (patch.style) {
            ReggaeSkankStyle.STRAT_CHOP -> if (patch.articulation == ReggaeSkankArticulation.SOFT) 0.46f else 0.76f
            ReggaeSkankStyle.PIANO_BANG -> if (patch.articulation == ReggaeSkankArticulation.SOFT) 0.44f else 0.60f
            ReggaeSkankStyle.ORGAN_BUBBLE -> if (
                patch.articulation == ReggaeSkankArticulation.SOFT ||
                patch.articulation == ReggaeSkankArticulation.MUTED
            ) 0.48f else 0.64f
            ReggaeSkankStyle.NYABINGHI -> 0.46f
        }
        val blendedBright = (patch.brightness * 0.45f + hfTarget * 0.55f).coerceIn(0.12f, 0.96f)

        // Lower-crest measured references (Organ 7.5-8.3 dB, Upright 8.5 dB) get gentle warm preamp body;
        // Strat (10.25 dB crest) keeps snappier dynamic headroom.
        val driveTarget = when (patch.style) {
            ReggaeSkankStyle.STRAT_CHOP -> 0.12f
            ReggaeSkankStyle.PIANO_BANG -> 0.18f
            ReggaeSkankStyle.ORGAN_BUBBLE -> 0.24f
            ReggaeSkankStyle.NYABINGHI -> 0.08f
        }
        val blendedDrive = (patch.drive * 0.50f + driveTarget * 0.50f).coerceIn(0.02f, 0.85f)

        return patch.copy(
            decayMs = (patch.decayMs * regDecay).coerceIn(36f, 650f),
            toneHz = blendedTone,
            brightness = blendedBright,
            drive = blendedDrive
        ).validated()
    }
}
