package com.dedanche.sp404companion.core.audio

/**
 * External CC0-1.0 reference medians for `[FX2]` [ArcadeSynth], measured across 62 recordings
 * from `50-CC0-retro-synth-SFX`, `50-cc0-sci-fi-sfx`, `kenney_digitalaudio`, and
 * `kenney_interfacesounds` (via `lavenderdotpet/CC0-Public-Domain-Sounds`).
 * See `docs/fx2-fx3-calibration.md` and `docs/fx2-fx3-reference-medians.csv`.
 *
 * Applied once when generating a kit (zero reference audio read at synthesis time).
 */
internal object ArcadeCalibration {
    data class ReferenceTarget(
        val decayMs: Float,
        val toneHz: Float,
        val drive: Float,
        val crestDb: Float,
        val centroidHz: Float
    )

    // Corrected 65536-pt FFT CC0 medians mapped to the 10 8-bit arcade styles (preserving crisp one-shot decay bounds).
    private val coinTarget = ReferenceTarget(decayMs = 260f, toneHz = 4400f, drive = 0.22f, crestDb = 10.26f, centroidHz = 1005.41f)
    private val jumpTarget = ReferenceTarget(decayMs = 220f, toneHz = 3800f, drive = 0.20f, crestDb = 13.68f, centroidHz = 883.98f)
    private val powerUpTarget = ReferenceTarget(decayMs = 460f, toneHz = 6800f, drive = 0.20f, crestDb = 12.50f, centroidHz = 2458.06f)
    private val oneUpTarget = ReferenceTarget(decayMs = 560f, toneHz = 4200f, drive = 0.18f, crestDb = 12.50f, centroidHz = 369.26f)
    private val explosionTarget = ReferenceTarget(decayMs = 540f, toneHz = 2800f, drive = 0.46f, crestDb = 20.29f, centroidHz = 738.11f)
    private val hitTarget = ReferenceTarget(decayMs = 260f, toneHz = 2600f, drive = 0.38f, crestDb = 9.55f, centroidHz = 494.00f)
    private val blipTarget = ReferenceTarget(decayMs = 140f, toneHz = 4600f, drive = 0.16f, crestDb = 13.04f, centroidHz = 1068.28f)
    private val gameOverTarget = ReferenceTarget(decayMs = 440f, toneHz = 2400f, drive = 0.28f, crestDb = 9.99f, centroidHz = 415.06f)
    private val warpTarget = ReferenceTarget(decayMs = 310f, toneHz = 3400f, drive = 0.24f, crestDb = 13.27f, centroidHz = 624.68f)
    private val scoreTarget = ReferenceTarget(decayMs = 320f, toneHz = 7200f, drive = 0.16f, crestDb = 12.37f, centroidHz = 2315.62f)

    fun targetFor(style: ArcadeStyle): ReferenceTarget = when (style) {
        ArcadeStyle.COIN_PICKUP -> coinTarget
        ArcadeStyle.JUMP_BOING -> jumpTarget
        ArcadeStyle.POWER_UP -> powerUpTarget
        ArcadeStyle.ONE_UP -> oneUpTarget
        ArcadeStyle.EXPLOSION_8BIT -> explosionTarget
        ArcadeStyle.HIT_DAMAGE -> hitTarget
        ArcadeStyle.MENU_BLIP -> blipTarget
        ArcadeStyle.GAME_OVER -> gameOverTarget
        ArcadeStyle.WARP_PIPE -> warpTarget
        ArcadeStyle.SCORE_DING -> scoreTarget
    }

    /**
     * Pulls generated `[FX2]` patch parameters gently toward the measured CC0 medians
     * while preserving per-pad randomness and unmistakable 8-bit chiptune character.
     */
    fun apply(patch: ArcadePatch): ArcadePatch {
        val target = targetFor(patch.style)
        return patch.copy(
            decayMs = (patch.decayMs * 0.55f + target.decayMs * 0.45f).coerceIn(40f, 1500f),
            toneHz = (patch.toneHz * 0.45f + target.toneHz * 0.55f).coerceIn(550f, 13000f),
            drive = (patch.drive * 0.50f + target.drive * 0.50f).coerceIn(0.04f, 0.90f)
        ).validated()
    }
}
