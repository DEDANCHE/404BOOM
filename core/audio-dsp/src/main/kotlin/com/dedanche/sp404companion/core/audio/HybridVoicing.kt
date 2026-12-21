package com.dedanche.sp404companion.core.audio

import kotlin.math.pow
import kotlin.random.Random

/** Stable IDs are stored in the patch. Zero leaves the original HYB renderer unchanged. */
internal enum class HybridVoicing(
    val id: Int,
    val genre: HybridDrumGenre,
    val brightness: Float,
    val ghostDb: Float,
    val openBeats: Float,
    val cymbalBeats: Float,
    val metal: Double,
    val clapMs: Double,
    val bellRatio: Double,
    val drive: Double,
    val bias: Double
) {
    //                                    tone  ghost   OH   cym   ring   clap  bell   drive bias
    BOOM(1, HybridDrumGenre.BOOM_BAP_NY,   .85f, -7f, 1.35f, 2.8f, .34, 10.8, 1.52, 1.8, .08),
    GRIME(2, HybridDrumGenre.SP1200_GRIME, 1.0f, -6f, 1.12f, 2.4f, .45,  8.4, 1.41, 2.3, .12),
    DUST(3, HybridDrumGenre.DUSTY_LOFI,    1.0f, -8f, 1.25f, 2.5f, .22, 12.5, 1.33, 1.6, .14),
    JAZZ(4, HybridDrumGenre.JAZZ_HOP,      .84f, -8f, 1.65f, 3.2f, .42, 13.0, 1.59, 1.1, .02),
    UKG(5, HybridDrumGenre.UK_GARAGE,     1.10f, -6f,  .94f, 2.3f, .48,  7.0, 1.72, 1.3, .02),
    JUNGLE(6, HybridDrumGenre.JUNGLE_BREAK,1.04f,-5f, 1.10f, 2.7f, .55,  6.4, 1.46, 1.9, .06),
    DUB(7, HybridDrumGenre.DUB_TECHNO,     .58f, -8f, 2.15f, 3.8f, .38, 14.0, 1.25, 1.5, .04),
    EBM(8, HybridDrumGenre.INDUSTRIAL_EBM, .91f, -7f, 1.34f, 3.0f, .77,  7.8, 2.13, 3.0, .16),
    DETROIT(9, HybridDrumGenre.ELECTRO_DETROIT,1.16f,-6f,1.16f,2.4f,.63, 8.0, 1.68, 1.5, .03),
    IDM(10, HybridDrumGenre.IDM_GLITCH,   1.08f, -5f,  .73f, 1.7f, .72,  5.2, 2.37, 2.1, .10),
    AMA(11, HybridDrumGenre.AMAPIANO_SHATTA,.88f,-7f, 1.54f, 2.7f, .30, 11.6, 1.37, 1.4, .04),
    PHONK(12, HybridDrumGenre.TRAP_PHONK,  .93f, -7f, 1.24f, 2.6f, .51,  8.7, 1.49, 2.7, .23);

    fun shape(p: HybridDrumPatch, slot: Int, tempo: Int): HybridDrumPatch {
        // Independent random stream keeps the other slots stable during a partial reroll.
        val rng = Random(p.seed xor (id shl 20))
        fun vary(amount: Float) = 1f + (2f * rng.nextFloat() - 1f) * amount
        val beat = 60000f / tempo.coerceIn(40, 300)
        val time = (beat / 500f).pow(.35f).coerceIn(.75f, 1.24f)
        val ghost = slot == 10 && p.voice == DrumVoice.SNARE
        val hat = p.voice == DrumVoice.OPEN_HAT || p.voice == DrumVoice.CLOSED_HAT
        val calibrationDb = when {
            hat && (this == GRIME || this == DETROIT) -> .8f
            hat && this == JAZZ -> 1.5f
            p.voice == DrumVoice.SNARE && (this == DUST || this == DUB) -> -1.5f
            else -> 0f
        }
        val trimDb = when {
            ghost -> ghostDb
            else -> when (p.voice) {
                DrumVoice.KICK -> if (slot == 0) .6f else -.8f
                DrumVoice.SNARE -> 0f
                DrumVoice.CLAP -> if (this == EBM) -2f else -.5f
                DrumVoice.CLOSED_HAT -> if (slot == 5) -2f else -1f
                DrumVoice.OPEN_HAT -> if (this == UKG || this == JUNGLE) -3.5f else -3f
                DrumVoice.CYMBAL -> -3.5f
                DrumVoice.SHAKER -> if (this == AMA) -.5f else -2f
                DrumVoice.RIMSHOT -> -1f
                DrumVoice.TOM -> if (slot == 1) 0f else -1.5f
                DrumVoice.COWBELL -> if (this == PHONK) -.5f else -3f
                else -> -1.5f
            }
        }
        val tailBeats = when (p.voice) {
            DrumVoice.CLOSED_HAT -> if (slot == 5) .55f else .38f
            DrumVoice.OPEN_HAT -> openBeats
            DrumVoice.CYMBAL -> cymbalBeats
            DrumVoice.SHAKER -> if (this == AMA) .78f else .62f
            DrumVoice.CLAP -> 1.1f
            DrumVoice.SNARE -> if (ghost) .48f else 1.35f
            DrumVoice.KICK -> if (this == PHONK || this == DUB) 2.6f else 1.8f
            else -> 2.4f
        }
        // The renderer allocates 4.6 time constants before its tail fade.
        val ceiling = beat * tailBeats * (.92f + .08f * rng.nextFloat()) /
            (4.6f * maxOf(1f, p.noiseDecayRatio))
        val variation = if (this == IDM) .29f else .105f
        val base = p.copy(
            voicingId = id,
            level = p.level * 10f.pow((trimDb + calibrationDb) / 20f),
            decayMs = minOf(p.decayMs * time * vary(variation), ceiling),
            toneHz = p.toneHz * brightness * vary(variation),
            attackMix = p.attackMix * vary(variation),
            fmRatio = p.fmRatio * vary(variation * .6f),
            modalQ = p.modalQ * vary(.17f),
            pitchEnvMs = p.pitchEnvMs * vary(.14f)
        )
        // Give the chopped hit a different oscillator and articulation per family.
        if (slot == 14 && p.voice == DrumVoice.PERC) {
            return when (this) {
                JAZZ, DUST, BOOM -> base.copy(bodyMode = HybridBodyMode.VA_TRI, attackMix = .22f)
                GRIME, JUNGLE -> base.copy(transientMode = HybridTransientMode.HP_CLICK, grit = .58f)
                DUB, AMA -> base.copy(bodyMode = HybridBodyMode.MODAL_COMB, combMix = .65f)
                DETROIT, UKG -> base.copy(bodyMode = HybridBodyMode.VA_SINE, fmIndex = 5f)
                EBM, IDM -> base.copy(bodyMode = HybridBodyMode.MODAL_COMB, fmRatio = 4.17f, noiseMode = HybridNoiseMode.LFSR)
                PHONK -> base.copy(grit = .67f, pitchEnvSemis = 7f)
            }.validated()
        }
        val snare = p.voice == DrumVoice.SNARE
        val kick = p.voice == DrumVoice.KICK
        val voiced = when (this) {
            BOOM -> when {
                snare -> base.copy(bodyMix = .86f, noiseMix = .65f, modalQ = 29f, combMix = .37f)
                kick -> base.copy(attackMix = .48f, pitchEnvMs = 19f, grit = .44f)
                else -> base
            }
            GRIME -> when {
                kick -> base.copy(pitchEnvSemis = 30f, pitchEnvMs = 10f)
                snare -> base.copy(transientMode = HybridTransientMode.HP_CLICK, attackMix = .74f)
                else -> base
            }
            DUST -> base.copy(attackMix = base.attackMix * .67f,
                noiseMode = if (kick) HybridNoiseMode.BROWN else HybridNoiseMode.PINK)
            JAZZ -> if (hat || snare || p.voice == DrumVoice.SHAKER)
                base.copy(transientMode = HybridTransientMode.HP_CLICK, attackMix = .14f,
                    noiseMode = HybridNoiseMode.PINK, filterMode = HybridFilterMode.BP, filterQ = .72f)
                else base.copy(grit = .12f)
            UKG -> when {
                hat -> base.copy(filterMode = HybridFilterMode.BP, filterQ = 1.75f,
                    toneHz = base.toneHz * 1.10f, noiseMix = .72f)
                p.voice == DrumVoice.RIMSHOT -> base.copy(fmRatio = 2.83f, fmIndex = 5f, fmDecayMs = 7f)
                kick -> base.copy(bodyMode = HybridBodyMode.VA_SINE, pitchEnvMs = 9f)
                else -> base
            }
            JUNGLE -> when {
                snare -> base.copy(attackMix = .74f, fmDecayMs = 8f, noiseMix = .95f, filterQ = 1.45f)
                hat -> base.copy(noiseMode = HybridNoiseMode.LFSR, attackMix = .41f)
                else -> base
            }
            DUB -> when {
                kick -> base.copy(pitchEnvSemis = 14f, attackMix = .25f, bodyMix = .98f)
                else -> base.copy(filterMode = HybridFilterMode.LP, noiseMode = HybridNoiseMode.PINK,
                    bodyMode = HybridBodyMode.MODAL_COMB, combMix = .64f)
            }
            EBM -> if (kick) base.copy(bodyMix = .76f, pitchEnvMs = 9f, toneHz = 2100f)
                else base.copy(modalQ = 56f, fmDecayMs = base.fmDecayMs * 1.3f)
            DETROIT -> if (kick) base.copy(pitchEnvSemis = 39f, pitchEnvMs = 8f)
                else base.copy(transientMode = HybridTransientMode.FM_2OP, fmDecayMs = 11f, fmRatio = 3.52f * vary(.14f))
            IDM -> base.copy(noiseMode = HybridNoiseMode.LFSR, combMix = .62f * vary(.28f),
                transientMode = HybridTransientMode.FM_2OP, fmIndex = 6f * vary(.46f))
            AMA -> when {
                slot == 1 -> base.copy(combMix = .78f, modalQ = 47f, pitchEnvMs = 36f, pitchEnvSemis = 15f, bodyMix = 1f)
                p.voice == DrumVoice.SHAKER -> base.copy(filterMode = HybridFilterMode.BP, filterQ = .82f)
                else -> base
            }
            PHONK -> when {
                p.voice == DrumVoice.COWBELL -> base.copy(fmIndex = 6.4f, fmDecayMs = 38f, grit = .76f, combMix = .67f)
                kick -> base.copy(grit = .64f, attackMix = .69f, pitchEnvMs = 14f)
                else -> base
            }
        }
        return voiced.validated()
    }
}
