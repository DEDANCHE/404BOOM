package com.dedanche.sp404companion.core.audio

/**
 * External CC0-1.0 reference medians for `[FX1]` [SfxSynth], measured across 47 recordings
 * from Kenney Digital Audio, Kenney Sci-Fi Sounds, 50-CC0-Retro-Synth-SFX, and
 * MMRetroArcadeSoundsPack (via `lavenderdotpet/CC0-Public-Domain-Sounds`).
 * See `docs/fx1-calibration.md` and `docs/fx1-reference-medians.csv`.
 *
 * Applied once when generating a kit (zero reference audio read at synthesis time).
 */
internal object SfxCalibration {
    data class ReferenceTarget(
        val decayMs: Float,
        val toneHz: Float,
        val drive: Float,
        val crestDb: Float,
        val centroidHz: Float
    )

    // Corrected 65536-pt FFT CC0 medians mapped cleanly to the 8 [FX1] styles (keeping musical siren pitches intact).
    private val laserBeamTarget = ReferenceTarget(decayMs = 285f, toneHz = 3600f, drive = 0.22f, crestDb = 16.69f, centroidHz = 644.61f)
    private val laserRapidTarget = ReferenceTarget(decayMs = 230f, toneHz = 4600f, drive = 0.26f, crestDb = 15.53f, centroidHz = 1094.13f)
    private val zapSnapTarget = ReferenceTarget(decayMs = 135f, toneHz = 2900f, drive = 0.34f, crestDb = 9.77f, centroidHz = 318.71f)
    private val zapArcTarget = ReferenceTarget(decayMs = 260f, toneHz = 3400f, drive = 0.42f, crestDb = 9.32f, centroidHz = 391.15f)
    private val dubSirenTarget = ReferenceTarget(decayMs = 920f, toneHz = 2650f, drive = 0.44f, crestDb = 2.74f, centroidHz = 305.65f)
    private val alarmSirenTarget = ReferenceTarget(decayMs = 1040f, toneHz = 6800f, drive = 0.28f, crestDb = 13.59f, centroidHz = 5336.68f)
    private val policeSirenTarget = ReferenceTarget(decayMs = 1080f, toneHz = 4800f, drive = 0.32f, crestDb = 10.50f, centroidHz = 1650f)
    private val ambulanceSirenTarget = ReferenceTarget(decayMs = 1120f, toneHz = 3400f, drive = 0.30f, crestDb = 9.50f, centroidHz = 980f)

    fun targetFor(style: SfxStyle): ReferenceTarget = when (style) {
        SfxStyle.LASER_BEAM -> laserBeamTarget
        SfxStyle.LASER_RAPID -> laserRapidTarget
        SfxStyle.ZAP_SNAP -> zapSnapTarget
        SfxStyle.ZAP_ARC -> zapArcTarget
        SfxStyle.DUB_SIREN -> dubSirenTarget
        SfxStyle.ALARM_SIREN -> alarmSirenTarget
        SfxStyle.POLICE_SIREN -> policeSirenTarget
        SfxStyle.AMBULANCE_SIREN -> ambulanceSirenTarget
    }

    /**
     * Pulls generated `[FX1]` patch parameters gently toward the measured CC0 medians
     * while preserving per-pad randomness and classic police/ambulance/dub pitch ranges.
     */
    fun apply(patch: SfxPatch): SfxPatch {
        val target = targetFor(patch.style)
        return patch.copy(
            decayMs = (patch.decayMs * 0.55f + target.decayMs * 0.45f).coerceIn(45f, 1650f),
            toneHz = (patch.toneHz * 0.45f + target.toneHz * 0.55f).coerceIn(450f, 11500f),
            drive = (patch.drive * 0.50f + target.drive * 0.50f).coerceIn(0.04f, 0.90f)
        ).validated()
    }
}
