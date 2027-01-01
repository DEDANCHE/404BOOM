package com.dedanche.sp404companion.core.audio

internal data class Sub808CalibrationProfile(
    val evidence: String,
    val sampleCount: Int,
    val decayScale: Float,
    val toneScale: Float,
    val harmonicScale: Float,
    val driveDelta: Float
)

/**
 * Bounded patch correction derived from CC0 Faderhaus one-shots.
 *
 * The numerical reference data and source manifest live in docs/sub808-reference-medians.csv
 * and docs/sub808-reference-map.json. Audio is intentionally not bundled at runtime.
 */
internal object Sub808GenreCalibration {
    private val profiles = mapOf(
        Sub808Genre.ACID_303 to Sub808CalibrationProfile("direct", 3, 0.8579f, 1.1068f, 0.9322f, 0.0454f),
        Sub808Genre.AFROBEATS to Sub808CalibrationProfile("direct", 6, 1.3500f, 0.9738f, 0.8168f, 0.0800f),
        Sub808Genre.AMAPIANO_LOG to Sub808CalibrationProfile("direct", 15, 1.3075f, 0.9486f, 0.8000f, 0.0800f),
        Sub808Genre.BAILE_FUNK to Sub808CalibrationProfile("direct", 9, 1.3500f, 0.9863f, 0.8000f, 0.0376f),
        Sub808Genre.BALTIMORE_CLUB to Sub808CalibrationProfile("proxy", 5, 1.3500f, 1.0439f, 1.0272f, 0.0486f),
        Sub808Genre.BOOM_BAP to Sub808CalibrationProfile("direct", 3, 1.1129f, 1.1738f, 0.9039f, 0.0384f),
        Sub808Genre.DANCEHALL_90S to Sub808CalibrationProfile("direct", 9, 1.1051f, 1.0095f, 0.8000f, 0.0249f),
        Sub808Genre.DETROIT_REESE to Sub808CalibrationProfile("proxy", 3, 0.9358f, 1.0491f, 0.9282f, -0.0600f),
        Sub808Genre.DNB_ROLLER to Sub808CalibrationProfile("direct", 10, 0.9417f, 1.2200f, 1.1708f, 0.0592f),
        Sub808Genre.DONK_BOUNCE to Sub808CalibrationProfile("direct", 3, 0.9709f, 0.8818f, 0.8000f, 0.0398f),
        Sub808Genre.DUB_REGGAE to Sub808CalibrationProfile("proxy", 2, 0.8724f, 1.0512f, 0.9161f, 0.0349f),
        Sub808Genre.DUB_TECHNO to Sub808CalibrationProfile("proxy", 2, 0.7500f, 1.1470f, 1.2500f, -0.0054f),
        Sub808Genre.ELECTRO_808 to Sub808CalibrationProfile("proxy", 23, 1.0872f, 1.0282f, 0.9428f, 0.0250f),
        Sub808Genre.JERSEY_CLUB to Sub808CalibrationProfile("direct", 6, 1.3500f, 1.0444f, 0.9573f, 0.0426f),
        Sub808Genre.MIAMI_BASS to Sub808CalibrationProfile("proxy", 3, 1.1234f, 1.0267f, 0.8364f, 0.0516f),
        Sub808Genre.NEO_SOUL to Sub808CalibrationProfile("direct", 10, 1.0615f, 1.0385f, 0.9196f, 0.0340f),
        Sub808Genre.PHONK_DRIFT to Sub808CalibrationProfile("direct", 12, 1.3118f, 0.7800f, 0.8000f, 0.0515f),
        Sub808Genre.REGGATON_PERREO to Sub808CalibrationProfile("direct", 9, 1.3500f, 1.0412f, 0.9639f, 0.0361f),
        Sub808Genre.SHATTA to Sub808CalibrationProfile("proxy", 9, 1.3500f, 1.0001f, 0.8000f, 0.0445f),
        Sub808Genre.TECHNO_RUMBLE to Sub808CalibrationProfile("direct", 2, 0.7500f, 0.9280f, 0.8000f, -0.0011f),
        Sub808Genre.TRAP_DRILL to Sub808CalibrationProfile("direct", 32, 1.0309f, 0.7800f, 0.8000f, 0.0638f),
        Sub808Genre.UK_GARAGE to Sub808CalibrationProfile("direct", 4, 1.2556f, 0.9362f, 0.8000f, 0.0572f),
        Sub808Genre.WEST_COAST to Sub808CalibrationProfile("proxy", 9, 1.0513f, 1.0088f, 0.8000f, 0.0437f)
    )

    fun profile(genre: Sub808Genre): Sub808CalibrationProfile? = profiles[genre]

    fun apply(patch: Sub808Patch): Sub808Patch {
        val profile = patch.genre?.let(::profile) ?: return patch
        val releaseScale = kotlin.math.sqrt(profile.decayScale).coerceIn(0.80f, 1.20f)
        return patch.copy(
            decayMs = patch.decayMs * profile.decayScale,
            releaseMs = patch.releaseMs * releaseScale,
            toneHz = patch.toneHz * profile.toneScale,
            secondHarmonic = patch.secondHarmonic * profile.harmonicScale,
            thirdHarmonic = patch.thirdHarmonic * profile.harmonicScale,
            subHarmonicShape = patch.subHarmonicShape * profile.harmonicScale,
            drive = patch.drive + profile.driveDelta
        ).validated()
    }

    fun allProfiles(): Map<Sub808Genre, Sub808CalibrationProfile> = profiles
}
