package com.dedanche.sp404companion.core.audio

/**
 * External CC0-1.0 reference medians for `[FX3]` [GlitchSynth], measured across 47 recordings
 * from `kenney_interfacesounds`, `kenney_digitalaudio`, `50-CC0-retro-synth-SFX`, and
 * `50-cc0-sci-fi-sfx` (via `lavenderdotpet/CC0-Public-Domain-Sounds`).
 * See `docs/fx2-fx3-calibration.md` and `docs/fx2-fx3-reference-medians.csv`.
 *
 * Applied once when generating a kit (zero reference audio read at synthesis time).
 */
internal object GlitchCalibration {
    data class ReferenceTarget(
        val decayMs: Float,
        val toneHz: Float,
        val drive: Float,
        val crestDb: Float,
        val centroidHz: Float
    )

    // Corrected 65536-pt FFT CC0 medians mapped to the 8 glitch/data/modem styles (long servo loops trimmed for one-shot pads).
    private val stutterTarget = ReferenceTarget(decayMs = 240f, toneHz = 6400f, drive = 0.34f, crestDb = 12.21f, centroidHz = 2709.54f)
    private val modemTarget = ReferenceTarget(decayMs = 560f, toneHz = 5200f, drive = 0.22f, crestDb = 16.19f, centroidHz = 2369.59f)
    private val crtTarget = ReferenceTarget(decayMs = 460f, toneHz = 6200f, drive = 0.30f, crestDb = 9.33f, centroidHz = 398.21f)
    private val dataBurstTarget = ReferenceTarget(decayMs = 340f, toneHz = 6600f, drive = 0.24f, crestDb = 16.19f, centroidHz = 2369.59f)
    private val staticSliceTarget = ReferenceTarget(decayMs = 320f, toneHz = 4600f, drive = 0.40f, crestDb = 10.63f, centroidHz = 217.51f)
    private val errorChimeTarget = ReferenceTarget(decayMs = 190f, toneHz = 3800f, drive = 0.18f, crestDb = 17.74f, centroidHz = 1022.39f)
    private val servoTarget = ReferenceTarget(decayMs = 440f, toneHz = 4800f, drive = 0.28f, crestDb = 13.77f, centroidHz = 1170.61f)
    private val radarTarget = ReferenceTarget(decayMs = 110f, toneHz = 6200f, drive = 0.14f, crestDb = 21.57f, centroidHz = 1716.58f)

    fun targetFor(style: GlitchStyle): ReferenceTarget = when (style) {
        GlitchStyle.BIT_STUTTER -> stutterTarget
        GlitchStyle.MODEM_FSK -> modemTarget
        GlitchStyle.CRT_ZAP -> crtTarget
        GlitchStyle.DATA_BURST -> dataBurstTarget
        GlitchStyle.STATIC_SLICE -> staticSliceTarget
        GlitchStyle.ERROR_CHIME -> errorChimeTarget
        GlitchStyle.SERVO_WHIRR -> servoTarget
        GlitchStyle.RADAR_BEEP -> radarTarget
    }

    /**
     * Pulls generated `[FX3]` patch parameters gently toward the measured CC0 medians
     * while preserving per-pad randomness and dry one-shot playability.
     */
    fun apply(patch: GlitchPatch): GlitchPatch {
        val target = targetFor(patch.style)
        return patch.copy(
            decayMs = (patch.decayMs * 0.55f + target.decayMs * 0.45f).coerceIn(45f, 1500f),
            toneHz = (patch.toneHz * 0.45f + target.toneHz * 0.55f).coerceIn(500f, 13200f),
            drive = (patch.drive * 0.50f + target.drive * 0.50f).coerceIn(0.04f, 0.90f)
        ).validated()
    }
}
