package com.dedanche.sp404companion.core.audio

import kotlin.math.pow
import kotlin.random.Random

/** Stable IDs are stored in the patch. Zero leaves the original HYB renderer unchanged. */
internal enum class HybridVoicing(
    val id: Int,
    val genre: HybridDrumGenre,
    val brightness: Float,
    val ghostDb: Float,
    val times: HybridDecay,
    val metal: Double,
    val clapMs: Double,
    val bellRatio: Double,
    val drive: Double,
    val bias: Double
) {
    // Decay in ms: kick, snare, clap, closed hat, open hat, tom, cymbal.
    BOOM(1, HybridDrumGenre.BOOM_BAP_NY, .85f, -7f,
        HybridDecay(44, 31, 29, 22, 82, 52, 148), .34, 10.8, 1.52, 1.8, .08),
    GRIME(2, HybridDrumGenre.SP1200_GRIME, 1.0f, -6f,
        HybridDecay(46, 34, 32, 23, 85, 54, 151), .45, 8.4, 1.41, 2.3, .12),
    DUST(3, HybridDrumGenre.DUSTY_LOFI, 1.0f, -8f,
        HybridDecay(48, 37, 35, 25, 90, 58, 162), .22, 12.5, 1.33, 1.6, .14),
    JAZZ(4, HybridDrumGenre.JAZZ_HOP, .84f, -8f,
        HybridDecay(51, 46, 41, 27, 105, 66, 182), .42, 13.0, 1.59, 1.1, .02),
    UKG(5, HybridDrumGenre.UK_GARAGE, 1.10f, -6f,
        HybridDecay(38, 31, 27, 21, 68, 46, 117), .48, 7.0, 1.72, 1.3, .02),
    JUNGLE(6, HybridDrumGenre.JUNGLE_BREAK, 1.04f, -5f,
        HybridDecay(34, 30, 26, 21, 64, 43, 105), .55, 6.4, 1.46, 1.9, .06),
    DUB(7, HybridDrumGenre.DUB_TECHNO, .58f, -8f,
        HybridDecay(55, 49, 47, 26, 114, 71, 190), .38, 14.0, 1.25, 1.5, .04),
    EBM(8, HybridDrumGenre.INDUSTRIAL_EBM, .91f, -7f,
        HybridDecay(44, 41, 35, 23, 80, 54, 144), .77, 7.8, 2.13, 3.0, .16),
    DETROIT(9, HybridDrumGenre.ELECTRO_DETROIT, 1.16f, -6f,
        HybridDecay(41, 34, 31, 22, 77, 52, 131), .63, 8.0, 1.68, 1.5, .03),
    IDM(10, HybridDrumGenre.IDM_GLITCH, 1.08f, -5f,
        HybridDecay(33, 27, 23, 20, 56, 39, 92), .72, 5.2, 2.37, 2.1, .10),
    AMA(11, HybridDrumGenre.AMAPIANO_SHATTA, .88f, -7f,
        HybridDecay(45, 37, 34, 24, 90, 57, 150), .30, 11.6, 1.37, 1.4, .04),
    PHONK(12, HybridDrumGenre.TRAP_PHONK, .93f, -7f,
        HybridDecay(53, 33, 28, 21, 69, 51, 127), .51, 8.7, 1.49, 2.7, .23);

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
            ghost -> ghostDb - 1.5f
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
        // Keep short hits articulate at slow tempos and leave space at fast tempos.
        val duration = times.forPad(p, slot, this)
        val noiseRatio = when (p.voice) {
            DrumVoice.KICK -> .42f
            DrumVoice.TOM -> .36f
            DrumVoice.SNARE -> (if (ghost) .80f else 1f) * when (this) {
                BOOM -> .68f
                GRIME -> .76f
                DUST -> .72f
                JAZZ -> .91f
                UKG -> .77f
                JUNGLE -> .98f
                DUB -> .70f
                EBM -> .68f
                DETROIT -> .90f
                IDM -> .78f
                AMA -> .66f
                PHONK -> .76f
            }
            DrumVoice.CLAP -> .86f
            else -> p.noiseDecayRatio
        }
        val ceiling = beat * duration.beats * (.92f + .08f * rng.nextFloat()) /
            (4.6f * maxOf(1f, noiseRatio))
        val variation = if (this == IDM) .22f else .105f
        val timeVariation = if (p.voice == DrumVoice.TOM) .075f else variation
        val base = p.copy(
            voicingId = id,
            level = p.level * 10f.pow((trimDb + calibrationDb) / 20f),
            decayMs = minOf(duration.ms * time * vary(timeVariation), ceiling),
            noiseDecayRatio = noiseRatio,
            fmDecayMs = minOf(p.fmDecayMs, duration.ms * .32f),
            toneHz = p.toneHz * brightness * vary(variation),
            attackMix = p.attackMix * vary(variation),
            fmRatio = p.fmRatio * vary(variation * .6f),
            modalQ = p.modalQ * vary(.17f),
            pitchEnvMs = p.pitchEnvMs * vary(.14f)
        )
        if (p.voice == DrumVoice.SNARE) return snarePatch(base, ghost, rng)
        // A matched pair of skins. The Amapiano bass log has its own articulation below.
        if (p.voice == DrumVoice.TOM && slot != 1) {
            val low = slot == 8
            val leather = base.copy(
                bodyMode = HybridBodyMode.MODAL_COMB, bodyMix = .88f,
                pitchEnvSemis = (if (low) 3.8f else 3.1f) * vary(.12f),
                pitchEnvMs = (if (low) 13f else 9f) * vary(.12f),
                modalQ = 12f, combMix = .09f,
                transientMode = HybridTransientMode.HP_CLICK, attackMix = .38f * vary(.14f),
                microDelayMs = .35f, noiseMode = HybridNoiseMode.WHITE,
                filterMode = HybridFilterMode.BP, filterQ = .78f, noiseMix = .24f,
                grit = base.grit * .64f
            )
            return when (this) {
                BOOM -> leather.copy(toneHz = base.toneHz * .77f, attackMix = .46f, modalQ = 8f)
                GRIME -> leather.copy(attackMix = .49f, grit = base.grit, noiseMix = .31f)
                DUST -> leather.copy(attackMix = .21f, noiseMode = HybridNoiseMode.PINK, noiseMix = .35f)
                JAZZ -> leather.copy(attackMix = .19f, pitchEnvSemis = 2.4f, modalQ = 18f, noiseMix = .32f)
                UKG, JUNGLE -> leather.copy(pitchEnvMs = 6f, combMix = .17f, noiseMix = .36f)
                DUB -> leather.copy(toneHz = base.toneHz * .81f, attackMix = .17f, combMix = .30f)
                EBM, DETROIT, IDM -> leather.copy(
                    pitchEnvSemis = 6.4f * vary(.10f), modalQ = 19f, combMix = .21f,
                    transientMode = HybridTransientMode.FM_2OP, fmDecayMs = 5f,
                    fmRatio = if (this == IDM) 5.37f else 3.17f,
                    fmIndex = if (this == EBM) 6f else 3f, grit = base.grit
                )
                AMA -> leather.copy(pitchEnvMs = 16f, attackMix = .33f, combMix = .14f)
                PHONK -> leather.copy(pitchEnvSemis = 5.2f, attackMix = .42f, grit = base.grit)
            }.validated()
        }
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
        val kick = p.voice == DrumVoice.KICK
        val voiced = when (this) {
            BOOM -> if (kick) base.copy(attackMix = .43f, pitchEnvMs = 9f,
                pitchEnvSemis = base.pitchEnvSemis * .82f, grit = .36f) else base
            GRIME -> if (kick) base.copy(pitchEnvSemis = 30f, pitchEnvMs = 10f) else base
            DUST -> base.copy(attackMix = base.attackMix * .67f,
                noiseMode = if (kick) HybridNoiseMode.BROWN else HybridNoiseMode.PINK)
            JAZZ -> if (hat || p.voice == DrumVoice.SHAKER)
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
            JUNGLE -> if (hat) base.copy(noiseMode = HybridNoiseMode.LFSR, attackMix = .41f) else base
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

/** Time constants, not file lengths. Tempo limits apply only at generation, leaving DECAY editable. */
internal class HybridDecay(
    val kick: Int, val snare: Int, val clap: Int, val closed: Int,
    val open: Int, val tom: Int, val cymbal: Int
) {
    class Duration(val ms: Float, val beats: Float)

    fun forPad(p: HybridDrumPatch, slot: Int, style: HybridVoicing): Duration {
        val ms = p.decayMs
        return when (p.voice) {
            DrumVoice.KICK -> if (slot == 0) Duration(ms, .46f) else Duration(ms * .73f, .34f)
            DrumVoice.SNARE -> if (slot == 10) Duration(ms * .66f, .32f) else Duration(ms, .55f)
            DrumVoice.CLAP -> Duration(ms, .55f)
            DrumVoice.CLOSED_HAT -> if (slot == 5) Duration(ms * 1.28f, .34f) else Duration(ms, .25f)
            DrumVoice.OPEN_HAT -> Duration(ms, 1.12f)
            DrumVoice.RIMSHOT -> Duration(ms * .69f, .31f)
            DrumVoice.TOM -> when (slot) {
                1 -> Duration(ms * 1.18f, .65f)
                8 -> Duration(ms, .72f)
                else -> Duration(ms * .76f, .56f)
            }
            DrumVoice.COWBELL -> if (style == HybridVoicing.PHONK) Duration(ms * 1.6f, .94f) else Duration(ms * .84f, .63f)
            DrumVoice.SHAKER -> Duration(ms * if (style == HybridVoicing.AMA) 1.7f else 1.36f, .46f)
            DrumVoice.PERC -> if (slot == 14) Duration(ms * .81f, .4f) else Duration(ms * .77f, .58f)
            DrumVoice.CYMBAL -> Duration(ms, 2.2f)
        }
    }
}
