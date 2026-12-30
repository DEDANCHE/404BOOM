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
    // Reference medians and source families are documented in docs/hyb-calibration.md.
    // Time constants in ms: kick, snare, clap, closed hat, open hat, tom, cymbal.
    BOOM(1, HybridDrumGenre.BOOM_BAP_NY, .92f, -7f,
        HybridDecay(38, 38, 31, 24, 81, 76, 148), .34, 11.2, 1.52, 1.85, .08),
    GRIME(2, HybridDrumGenre.SP1200_GRIME, 1.0f, -6f,
        HybridDecay(49, 37, 38, 18, 96, 63, 179, rim = 19), .45, 8.4, 1.41, 2.3, .12),
    DUST(3, HybridDrumGenre.DUSTY_LOFI, 1.0f, -8f,
        HybridDecay(49, 33, 35, 25, 97, 61, 181), .22, 12.5, 1.33, 1.6, .14),
    JAZZ(4, HybridDrumGenre.JAZZ_HOP, .84f, -8f,
        HybridDecay(51, 41, 41, 24, 108, 68, 186), .42, 13.0, 1.59, 1.1, .02),
    UKG(5, HybridDrumGenre.UK_GARAGE, 1.10f, -6f,
        HybridDecay(40, 35, 33, 23, 72, 53, 117), .48, 7.0, 1.72, 1.3, .02),
    JUNGLE(6, HybridDrumGenre.JUNGLE_BREAK, 1.04f, -5f,
        HybridDecay(35, 34, 28, 22, 78, 49, 96, rim = 37), .55, 6.4, 1.46, 1.9, .06),
    DUB(7, HybridDrumGenre.DUB_TECHNO, .58f, -8f,
        HybridDecay(55, 50, 40, 29, 116, 79, 202, rim = 36), .38, 14.0, 1.25, 1.5, .04),
    EBM(8, HybridDrumGenre.INDUSTRIAL_EBM, .93f, -7f,
        HybridDecay(47, 46, 36, 26, 81, 63, 167), .77, 7.8, 2.13, 3.0, .16),
    DETROIT(9, HybridDrumGenre.ELECTRO_DETROIT, 1.16f, -6f,
        HybridDecay(45, 38, 37, 31, 90, 64, 166), .63, 8.0, 1.68, 1.5, .03),
    IDM(10, HybridDrumGenre.IDM_GLITCH, 1.08f, -5f,
        HybridDecay(37, 33, 27, 23, 62, 45, 105), .72, 5.2, 2.37, 2.1, .10),
    AMA(11, HybridDrumGenre.AMAPIANO_SHATTA, .90f, -7f,
        HybridDecay(50, 37, 32, 26, 100, 66, 167, rim = 30), .30, 11.6, 1.37, 1.4, .04),
    PHONK(12, HybridDrumGenre.TRAP_PHONK, .95f, -7f,
        HybridDecay(53, 35, 31, 20, 82, 52, 127, rim = 45), .51, 8.7, 1.49, 2.7, .23),
    // Keep the 209 Hz snare and 413 Hz rim tuning from the original Hoodtrap collection.
    HOODTRAP(13, HybridDrumGenre.HOODTRAP_JERSEY, 1.12f, -6f,
        HybridDecay(56, 28, 30, 20, 110, 64, 175, rim = 23), .54, 6.2, 1.62, 2.65, .18),
    // Preserve the higher Drill head tuning and lower rim pitch independently of the noise band.
    DRILL(14, HybridDrumGenre.DRILL, 1.18f, -5.5f,
        HybridDecay(45, 31, 32, 18, 118, 56, 173, rim = 23), .58, 7.4, 1.84, 2.55, .16),
    SOUL(15, HybridDrumGenre.NEO_SOUL, .81f, -9f,
        HybridDecay(49, 38, 38, 30, 101, 77, 202), .26, 13.5, 1.45, .97, .035),
    BIG(16, HybridDrumGenre.BIG_BEAT, 1.04f, -4.5f,
        HybridDecay(54, 51, 46, 30, 110, 85, 242, rim = 42), .64, 10.4, 1.72, 2.20, .14),
    BAILE(17, HybridDrumGenre.BAILE_FUNK, 1.14f, -5.5f,
        HybridDecay(52, 33, 30, 19, 98, 59, 145, rim = 21), .52, 6.8, 1.66, 2.75, .19),
    SHATTA(18, HybridDrumGenre.SHATTA_BOUYON, 1.10f, -6.0f,
        HybridDecay(48, 29, 28, 18, 89, 52, 129, rim = 18), .44, 6.0, 1.54, 2.40, .14),
    RAGE(19, HybridDrumGenre.PLUGGNB_RAGE, 1.22f, -5.0f,
        HybridDecay(65, 27, 29, 17, 106, 52, 152, rim = 19), .68, 5.4, 1.92, 3.15, .21);

    fun shape(p: HybridDrumPatch, slot: Int, tempo: Int, pairSeed: Int): HybridDrumPatch {
        // Independent random stream keeps the other slots stable during a partial reroll.
        val rng = Random(p.seed xor (id shl 20))
        fun vary(amount: Float) = 1f + (2f * rng.nextFloat() - 1f) * amount
        val beat = 60000f / tempo.coerceIn(40, 300)
        val time = (beat / 500f).pow(.35f).coerceIn(.75f, 1.24f)
        val ghost = slot == 10 && p.voice == DrumVoice.SNARE
        val hat = p.voice == DrumVoice.OPEN_HAT || p.voice == DrumVoice.CLOSED_HAT
        val calibrationDb = when {
            hat && (this == GRIME || this == DETROIT) -> .8f
            hat && this == JAZZ -> -1f
            p.voice == DrumVoice.CYMBAL && this == JAZZ -> -1.5f
            p.voice == DrumVoice.SNARE && (this == DUST || this == DUB || this == JAZZ) -> -1.5f
            p.voice == DrumVoice.COWBELL && this == PHONK -> -2f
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
                DrumVoice.PERC -> -1.5f
            }
        }
        // Keep short hits articulate at slow tempos and leave space at fast tempos.
        val duration = times.forPad(p, slot, this)
        val noiseRatio = when (p.voice) {
            DrumVoice.KICK -> .42f
            DrumVoice.TOM -> .36f
            DrumVoice.SNARE -> (if (ghost) .80f else 1f) * when (this) {
                BOOM -> .96f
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
                HOODTRAP -> .72f
                DRILL -> .84f
                SOUL -> .75f
                BIG -> 1.08f
                BAILE -> .70f
                SHATTA -> .68f
                RAGE -> .64f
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
        if (p.voice == DrumVoice.SNARE) return snarePatch(base, ghost, rng, pairSeed)
        if (hat && this == BOOM) return boomHat(base, slot, pairSeed, beat, rng)
        if (this != BOOM && (hat || p.voice == DrumVoice.CYMBAL)) {
            return metalPatch(base, slot, pairSeed, rng)
        }
        if (this == BOOM) boomPercussion(base, slot, pairSeed, beat, rng)?.let { return it.validated() }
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
                BOOM -> leather
                SOUL -> leather.copy(attackMix = .24f, pitchEnvSemis = 2.3f, noiseMode = HybridNoiseMode.PINK, combMix = .16f)
                BIG -> leather.copy(pitchEnvSemis = 5.8f, attackMix = .53f, noiseMix = .38f, grit = base.grit)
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
                HOODTRAP -> leather.copy(pitchEnvSemis = 6.0f, attackMix = .50f, grit = base.grit)
                DRILL -> leather.copy(pitchEnvSemis = 5.4f, attackMix = .46f, toneHz = base.toneHz * 0.92f, grit = base.grit)
                BAILE -> leather.copy(pitchEnvSemis = 6.2f, attackMix = .54f, grit = maxOf(base.grit, .46f), noiseMix = .30f)
                SHATTA -> leather.copy(pitchEnvSemis = 5.6f, attackMix = .50f, combMix = .18f, grit = base.grit)
                RAGE -> leather.copy(pitchEnvSemis = 6.8f, attackMix = .56f, transientMode = HybridTransientMode.FM_2OP, fmRatio = 3.89f, fmIndex = 4.2f, grit = maxOf(base.grit, .52f))
            }.validated()
        }
        // Give the chopped hit a different oscillator and articulation per family.
        if (slot == 14 && p.voice == DrumVoice.PERC) {
            return when (this) {
                JAZZ, DUST, BOOM -> base.copy(bodyMode = HybridBodyMode.VA_TRI, attackMix = .22f)
                SOUL -> base.copy(bodyMode = HybridBodyMode.VA_SINE, fmRatio = 2.01f, fmIndex = 1.4f, attackMix = .27f)
                BIG -> base.copy(bodyMode = HybridBodyMode.VA_SAW, fmRatio = 3.73f, noiseMix = .40f, grit = .57f)
                GRIME, JUNGLE -> base.copy(transientMode = HybridTransientMode.HP_CLICK, grit = .58f)
                DUB, AMA -> base.copy(bodyMode = HybridBodyMode.MODAL_COMB, combMix = .65f,
                    filterEnvSemi = if (this == DUB) 14f else 0f)
                DETROIT, UKG -> base.copy(
                    bodyMode = HybridBodyMode.VA_SINE,
                    transientMode = if (this == DETROIT) HybridTransientMode.CHIRP_ZAP else base.transientMode,
                    fmIndex = 5f,
                    filterEnvSemi = if (this == DETROIT) 12f else 0f
                )
                EBM, IDM -> base.copy(
                    bodyMode = HybridBodyMode.MODAL_COMB,
                    transientMode = if (this == IDM) HybridTransientMode.CHIRP_ZAP else base.transientMode,
                    fmRatio = 4.17f,
                    noiseMode = HybridNoiseMode.LFSR,
                    filterEnvSemi = if (this == IDM) 18f else 16f
                )
                PHONK -> base.copy(grit = .67f, pitchEnvSemis = 7f)
                HOODTRAP -> base.copy(bodyMode = HybridBodyMode.MODAL_COMB, fmRatio = 2.91f, fmIndex = 4.6f, grit = .54f)
                DRILL -> base.copy(bodyMode = HybridBodyMode.MODAL_COMB, fmRatio = 3.47f, fmIndex = 5.2f, grit = .58f)
                BAILE -> base.copy(bodyMode = HybridBodyMode.MODAL_COMB, fmRatio = 2.41f, fmIndex = 4.8f, combMix = .58f, grit = .56f)
                SHATTA -> base.copy(bodyMode = HybridBodyMode.VA_TRI, transientMode = HybridTransientMode.HP_CLICK, fmIndex = 4.0f, grit = .48f)
                RAGE -> base.copy(bodyMode = HybridBodyMode.VA_SAW, transientMode = HybridTransientMode.CHIRP_ZAP, fmRatio = 4.63f, fmIndex = 5.4f, filterEnvSemi = 18f, grit = .68f)
            }.validated()
        }
        val kick = p.voice == DrumVoice.KICK
        val voiced = when (this) {
            SOUL -> when {
                kick -> base.copy(bodyMode = HybridBodyMode.VA_SINE, transientMode = HybridTransientMode.NOISE_SNAP,
                    pitchEnvSemis = if (slot == 0) 16f else 21f,
                    pitchEnvMs = 14f, toneHz = 1380f * vary(.12f), attackMix = if (slot == 0) .26f else .40f, noiseMix = .045f)
                p.voice == DrumVoice.RIMSHOT -> base.copy(bodyMode = HybridBodyMode.MODAL_COMB, baseHz = 395f * vary(.1f),
                    toneHz = 3080f, modalQ = 18f, combMix = .24f, attackMix = .43f)
                p.voice == DrumVoice.CLAP -> base.copy(toneHz = 2950f, attackMix = .27f, noiseMode = HybridNoiseMode.PINK)
                else -> base.copy(noiseMix = base.noiseMix * .77f)
            }
            BIG -> when {
                kick -> base.copy(bodyMode = if (slot == 0) HybridBodyMode.VA_TRI else HybridBodyMode.VA_SINE,
                    pitchEnvSemis = 26f, pitchEnvMs = 12f, toneHz = 2850f * vary(.16f), attackMix = .62f, noiseMix = .16f)
                p.voice == DrumVoice.RIMSHOT -> base.copy(fmRatio = 3.3f, fmIndex = 4.7f, combMix = .42f, attackMix = .74f)
                p.voice == DrumVoice.CLAP -> base.copy(toneHz = 3950f, noiseMix = .93f, attackMix = .52f)
                else -> base.copy(grit = maxOf(.40f, base.grit))
            }
            BAILE -> when {
                kick -> base.copy(bodyMode = HybridBodyMode.VA_TRI, pitchEnvSemis = 29f, pitchEnvMs = 11f,
                    toneHz = 2900f * vary(.12f), attackMix = .66f, grit = maxOf(base.grit, .48f), noiseMix = .11f)
                p.voice == DrumVoice.RIMSHOT -> base.copy(bodyMode = HybridBodyMode.MODAL_COMB, fmRatio = 2.61f, fmIndex = 4.4f, combMix = .48f, attackMix = .70f)
                p.voice == DrumVoice.CLAP -> base.copy(toneHz = 3400f, attackMix = .48f,
                    noiseDecayRatio = minOf(base.noiseDecayRatio, .90f), grit = maxOf(base.grit, .44f))
                else -> base.copy(grit = maxOf(.32f, base.grit))
            }
            SHATTA -> when {
                kick -> base.copy(bodyMode = HybridBodyMode.VA_SINE, pitchEnvSemis = 25f, pitchEnvMs = 10f,
                    toneHz = 2400f * vary(.10f), attackMix = .60f, grit = maxOf(base.grit, .38f), noiseMix = .08f)
                p.voice == DrumVoice.RIMSHOT -> base.copy(bodyMode = HybridBodyMode.MODAL_COMB, baseHz = 440f * vary(.1f),
                    modalQ = 30f, combMix = .38f, attackMix = .66f)
                p.voice == DrumVoice.CLAP -> base.copy(toneHz = 3800f, attackMix = .46f, grit = maxOf(base.grit, .42f))
                else -> base.copy(noiseMix = base.noiseMix * .95f)
            }
            RAGE -> when {
                kick -> base.copy(bodyMode = HybridBodyMode.VA_TRI, transientMode = HybridTransientMode.HP_CLICK,
                    pitchEnvSemis = 31f, pitchEnvMs = 12f, toneHz = 3200f * vary(.12f), attackMix = .72f, grit = maxOf(base.grit, .64f), noiseMix = .12f)
                p.voice == DrumVoice.RIMSHOT -> base.copy(transientMode = HybridTransientMode.FM_2OP, fmRatio = 3.84f, fmIndex = 5.2f, attackMix = .72f)
                p.voice == DrumVoice.CLAP -> base.copy(toneHz = 4400f, attackMix = .56f, grit = maxOf(base.grit, .54f))
                else -> base.copy(grit = maxOf(.42f, base.grit))
            }
            BOOM -> if (kick) boomKick(base, rng, pairSeed, slot) else base
            GRIME -> when {
                kick -> base.copy(bodyMode = HybridBodyMode.VA_TRI, pitchEnvSemis = 27f, pitchEnvMs = 11f, grit = maxOf(base.grit, .48f), attackMix = base.attackMix * .87f)
                p.voice == DrumVoice.CLAP -> base.copy(toneHz = base.toneHz * .84f, attackMix = .43f, grit = maxOf(base.grit, .52f))
                p.voice == DrumVoice.RIMSHOT -> base.copy(transientMode = HybridTransientMode.HP_CLICK,
                    grit = maxOf(base.grit, .52f), attackMix = maxOf(base.attackMix, .55f))
                else -> base.copy(grit = maxOf(base.grit, .38f))
            }
            DUST -> when {
                kick -> base.copy(bodyMode = HybridBodyMode.VA_SINE, attackMix = base.attackMix * .58f, noiseMode = HybridNoiseMode.BROWN, filterMode = HybridFilterMode.LP, grit = .28f)
                p.voice == DrumVoice.SHAKER -> base.copy(attackMix = base.attackMix * .58f, noiseMode = HybridNoiseMode.PINK, filterMode = HybridFilterMode.BP, filterQ = .85f, toneHz = base.toneHz * .82f)
                else -> base.copy(attackMix = base.attackMix * .67f, noiseMode = HybridNoiseMode.PINK, grit = .24f)
            }
            JAZZ -> when {
                p.voice == DrumVoice.SHAKER ->
                    base.copy(transientMode = HybridTransientMode.HP_CLICK, attackMix = .14f,
                        noiseMode = HybridNoiseMode.PINK, filterMode = HybridFilterMode.BP, filterQ = .72f, grit = .08f)
                kick -> base.copy(bodyMode = HybridBodyMode.VA_SINE, transientMode = HybridTransientMode.NOISE_SNAP,
                    pitchEnvSemis = minOf(base.pitchEnvSemis, 14f), attackMix = minOf(base.attackMix, .25f), grit = .10f)
                else -> base.copy(grit = .12f)
            }
            UKG -> when {
                p.voice == DrumVoice.CLAP || p.voice == DrumVoice.SHAKER ->
                    base.copy(filterMode = HybridFilterMode.BP, filterQ = 1.25f,
                        toneHz = base.toneHz * (if (p.voice == DrumVoice.CLAP) .89f else 1.08f))
                p.voice == DrumVoice.RIMSHOT -> base.copy(fmRatio = 2.83f, fmIndex = 5f, fmDecayMs = 7f, filterMode = HybridFilterMode.BP, filterQ = 1.4f)
                kick -> base.copy(bodyMode = HybridBodyMode.VA_SINE, pitchEnvMs = 11f, attackMix = base.attackMix * .82f)
                else -> base
            }
            JUNGLE -> when {
                kick -> base.copy(bodyMode = HybridBodyMode.VA_TRI, pitchEnvSemis = maxOf(base.pitchEnvSemis, 24f), pitchEnvMs = 9f, attackMix = base.attackMix * .91f, grit = maxOf(base.grit, .44f))
                p.voice == DrumVoice.CLAP || p.voice == DrumVoice.RIMSHOT -> base.copy(transientMode = HybridTransientMode.FM_2OP, fmRatio = 3.19f, fmIndex = 4.2f, fmDecayMs = 7f, grit = maxOf(base.grit, .38f))
                else -> base.copy(attackMix = maxOf(base.attackMix, .36f))
            }
            DUB -> when {
                kick -> base.copy(pitchEnvSemis = 13f, attackMix = .22f, bodyMix = .98f, filterMode = HybridFilterMode.LP)
                p.voice == DrumVoice.CLAP -> base.copy(filterMode = HybridFilterMode.BP, toneHz = 2470f,
                    noiseMode = HybridNoiseMode.PINK, combMix = .41f, attackMix = .33f, filterEnvSemi = 14f)
                p.voice == DrumVoice.SHAKER ->
                    base.copy(filterMode = HybridFilterMode.BP, filterQ = 1.35f, noiseMode = HybridNoiseMode.PINK, toneHz = base.toneHz * .78f)
                else -> base.copy(filterMode = HybridFilterMode.LP, noiseMode = HybridNoiseMode.PINK,
                    bodyMode = HybridBodyMode.MODAL_COMB, combMix = .64f, filterEnvSemi = 14f)
            }
            EBM -> when {
                kick -> base.copy(bodyMix = .83f, attackMix = .47f, pitchEnvMs = 10f, toneHz = 1930f, grit = maxOf(base.grit, .62f), transientMode = HybridTransientMode.FM_2OP, fmIndex = 4.5f, fmDecayMs = 6f, filterEnvSemi = 16f)
                p.voice == DrumVoice.SHAKER || p.voice == DrumVoice.CLAP -> base.copy(noiseMode = HybridNoiseMode.LFSR, grit = maxOf(base.grit, .58f), modalQ = 14f)
                else -> base.copy(modalQ = 56f, fmDecayMs = base.fmDecayMs * 1.3f, grit = maxOf(base.grit, .54f), filterEnvSemi = 16f)
            }
            DETROIT -> when {
                kick -> base.copy(pitchEnvSemis = 32f, pitchEnvMs = 9f, bodyMode = HybridBodyMode.VA_SINE, attackMix = base.attackMix * .81f, filterEnvSemi = 10f)
                p.voice == DrumVoice.COWBELL || p.voice == DrumVoice.RIMSHOT -> base.copy(transientMode = HybridTransientMode.FM_2OP, fmDecayMs = 14f, fmRatio = 2.41f * vary(.10f), fmIndex = 5.4f, filterMode = HybridFilterMode.BP, filterQ = 1.6f, filterEnvSemi = 10f)
                p.voice == DrumVoice.SHAKER -> base.copy(filterMode = HybridFilterMode.BP, toneHz = 7300f * vary(.14f), attackMix = .22f)
                else -> base.copy(transientMode = HybridTransientMode.FM_2OP, fmDecayMs = 11f, fmRatio = 3.52f * vary(.14f), filterEnvSemi = 10f)
            }
            IDM -> base.copy(noiseMode = HybridNoiseMode.LFSR, combMix = .62f * vary(.28f),
                attackMix = if (kick) base.attackMix * .84f else base.attackMix,
                transientMode = HybridTransientMode.FM_2OP, fmIndex = 6f * vary(.46f))
            AMA -> when {
                slot == 1 -> base.copy(combMix = .78f, modalQ = 47f, pitchEnvMs = 36f, pitchEnvSemis = 15f, bodyMix = 1f)
                kick -> base.copy(bodyMode = HybridBodyMode.VA_SINE, pitchEnvSemis = 16f, pitchEnvMs = 18f, attackMix = .32f, toneHz = base.toneHz * .87f)
                p.voice == DrumVoice.SHAKER -> base.copy(filterMode = HybridFilterMode.BP, filterQ = .82f, attackMix = .17f, noiseMode = HybridNoiseMode.PINK)
                p.voice == DrumVoice.CLAP -> base.copy(toneHz = base.toneHz * .84f, modalQ = 22f, attackMix = .37f)
                p.voice == DrumVoice.RIMSHOT -> base.copy(modalQ = 22f, attackMix = .42f, toneHz = base.toneHz * 1.1f)
                else -> base
            }
            PHONK -> when {
                p.voice == DrumVoice.COWBELL -> base.copy(fmIndex = 6.4f, fmDecayMs = 48f, grit = .76f, combMix = .67f, filterMode = HybridFilterMode.BP, filterQ = 1.65f)
                kick -> base.copy(grit = .64f, attackMix = .59f, pitchEnvMs = 13f, bodyMode = HybridBodyMode.VA_TRI)
                p.voice == DrumVoice.CLAP -> base.copy(grit = maxOf(base.grit, .52f), attackMix = maxOf(base.attackMix, .50f))
                else -> base
            }
            HOODTRAP -> when {
                kick -> base.copy(
                    bodyMode = if (slot == 1) HybridBodyMode.SUB_FOLD else HybridBodyMode.VA_TRI,
                    pitchEnvSemis = 32f, pitchEnvMs = 10f, toneHz = 2930f, attackMix = .57f, grit = .60f
                )
                p.voice == DrumVoice.RIMSHOT -> base.copy(bodyMode = HybridBodyMode.MODAL_COMB, baseHz = 413f * vary(.08f), combMix = .42f, modalQ = 30f, toneHz = 4000f, attackMix = .64f, decayMs = minOf(base.decayMs, 20f))
                p.voice == DrumVoice.CLAP -> base.copy(transientMode = HybridTransientMode.HP_CLICK, toneHz = 4650f, attackMix = .49f, grit = .50f)
                else -> base.copy(grit = maxOf(base.grit, .44f))
            }
            DRILL -> when {
                kick -> base.copy(bodyMode = HybridBodyMode.VA_SINE, pitchEnvSemis = 32f, pitchEnvMs = 9f, toneHz = 1650f, attackMix = .56f, noiseMix = .05f, grit = .46f)
                p.voice == DrumVoice.RIMSHOT -> base.copy(bodyMode = HybridBodyMode.MODAL_COMB, baseHz = 247f * vary(.08f), transientMode = HybridTransientMode.FM_2OP, fmRatio = 3.25f, fmIndex = 4.6f, toneHz = 6400f, grit = .54f, attackMix = .66f)
                p.voice == DrumVoice.CLAP -> base.copy(transientMode = HybridTransientMode.HP_CLICK, toneHz = 4980f, attackMix = .48f, grit = .48f)
                else -> base.copy(grit = maxOf(base.grit, .42f))
            }
        }
        return voiced.validated()
    }

    // One cymbal pair per kit, three articulations. Keep the draw stream local to each pad.
    private fun boomHat(p: HybridDrumPatch, slot: Int, pairSeed: Int, beat: Float, rng: Random): HybridDrumPatch {
        val pair = Random(pairSeed xor 0x4848)
        val plate = BoomPlate.entries[pair.nextInt(BoomPlate.entries.size)]
        val pitch = plate.hz * (.93f + pair.nextFloat() * .14f)
        val pedal = slot == 5
        val open = p.voice == DrumVoice.OPEN_HAT
        val touch = rng.nextInt(4)
        val pressure = .82f + rng.nextFloat() * .36f
        val decay = when {
            open -> minOf(plate.openMs * pressure * 1.14f, beat * .26f)
            pedal -> minOf(plate.closedMs * .72f * pressure, beat * .064f)
            else -> minOf(plate.closedMs * pressure, beat * .103f)
        }
        val tone = plate.tone * 1.01f * when {
            pedal -> .76f
            touch == 0 -> .85f
            touch == 1 -> 1.15f
            else -> 1f
        }
        return p.copy(
            baseHz = pitch, toneHz = tone, decayMs = decay, noiseDecayRatio = 1f,
            bodyMode = HybridBodyMode.MODAL_COMB, bodyMix = if (pedal) .34f else .18f,
            modalQ = plate.ring, combMix = if (open) .36f else .12f,
            transientMode = if (pedal || touch == 2) HybridTransientMode.HP_CLICK else HybridTransientMode.FM_2OP,
            attackMix = if (pedal) .21f else .19f + rng.nextFloat() * .18f,
            fmIndex = if (touch == 3) 4.7f else 2.3f, fmDecayMs = if (open) 8f else 4f,
            noiseMode = HybridNoiseMode.WHITE, noiseMix = if (pedal) .74f else .93f,
            filterMode = HybridFilterMode.BP, filterQ = if (touch == 3) 1.45f else .88f,
            microDelayMs = if (pedal) .15f else .35f, grit = p.grit * .64f
        ).validated()
    }

    private enum class BoomPlate(val hz: Float, val tone: Float, val ring: Float,
                                val closedMs: Float, val openMs: Float) {
        DARK(2700f, 2250f, 15f, 44f, 128f),
        BRUSHED(3300f, 3200f, 19f, 52f, 146f),
        DRY(3900f, 3950f, 12f, 28f, 92f),
        SOFT(4200f, 4700f, 23f, 46f, 138f),
        BRASS(4800f, 5600f, 34f, 40f, 122f),
        CRISP(5200f, 6900f, 27f, 34f, 102f),
        EDGE(5900f, 8200f, 31f, 38f, 114f),
        AIR(6600f, 10200f, 41f, 48f, 136f)
    }

    // Keep the kit root and tempo ceiling. Vary beater, pitch drop and shell together.
    private fun boomKick(p: HybridDrumPatch, rng: Random, pairSeed: Int, slot: Int): HybridDrumPatch {
        val main = Random(pairSeed xor 0x4B49).nextInt(8)
        val family = if (slot == 0) main else (main + 1 + rng.nextInt(7)) % 8
        fun strike(mode: HybridBodyMode, length: Float, bend: Float, sweep: Float,
                   beater: Float, dust: Float, drive: Float) = p.copy(
            bodyMode = mode, decayMs = p.decayMs * length,
            pitchEnvSemis = p.pitchEnvSemis * bend, pitchEnvMs = sweep,
            attackMix = beater * .94f, noiseMix = dust, grit = drive,
            noiseMode = HybridNoiseMode.WHITE, filterMode = HybridFilterMode.BP,
            toneHz = p.toneHz * .54f, fmDecayMs = 5.5f
        )
        val shell = when (family) {
            0 -> strike(HybridBodyMode.VA_SINE, .86f, .73f, 7f, .45f, .14f, .30f)
            1 -> strike(HybridBodyMode.VA_TRI, .93f, .82f, 9f, .56f, .22f, .42f)
            2 -> strike(HybridBodyMode.VA_SINE, .91f, 1.05f, 13f, .61f, .18f, .52f)
            3 -> strike(HybridBodyMode.VA_SINE, 1f, .57f, 11f, .28f, .11f, .26f)
            4 -> strike(HybridBodyMode.VA_TRI, 1f, .68f, 8f, .71f, .34f, .57f)
            5 -> strike(HybridBodyMode.VA_SINE, .98f, .42f, 6f, .33f, .26f, .18f)
            6 -> strike(HybridBodyMode.VA_TRI, .82f, .97f, 5f, .64f, .18f, .49f)
            else -> strike(HybridBodyMode.VA_SINE, .96f, .84f, 15f, .52f, .31f, .41f)
        }
        val beater = when (rng.nextInt(4)) {
            0 -> shell.copy(noiseMode = HybridNoiseMode.PINK, attackMix = shell.attackMix * .65f)
            1 -> shell.copy(toneHz = shell.toneHz * .62f, noiseMix = shell.noiseMix * 1.55f)
            2 -> shell.copy(toneHz = shell.toneHz * 1.72f, attackMix = shell.attackMix * 1.23f)
            else -> shell.copy(transientMode = HybridTransientMode.FM_2OP,
                fmRatio = 2.3f + rng.nextFloat() * 2.8f, fmIndex = 3.8f, fmDecayMs = 4f)
        }
        return beater.copy(pitchEnvMs = beater.pitchEnvMs * (.88f + rng.nextFloat() * .24f),
            filterQ = .66f + rng.nextFloat() * .8f)
    }
}

/** Time constants, not file lengths. Tempo limits apply only at generation, leaving DECAY editable. */
internal class HybridDecay(
    val kick: Int, val snare: Int, val clap: Int, val closed: Int,
    val open: Int, val tom: Int, val cymbal: Int,
    val rim: Int = snare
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
            DrumVoice.COWBELL -> when (style) {
                HybridVoicing.PHONK -> Duration(ms * 1.6f, .94f)
                HybridVoicing.BAILE -> Duration(ms * 1.12f, .78f)
                else -> Duration(ms * .84f, .63f)
            }
            DrumVoice.SHAKER -> Duration(ms * if (style == HybridVoicing.AMA) 1.7f else 1.36f, .46f)
            DrumVoice.PERC -> if (slot == 14) Duration(ms * .81f, .4f) else Duration(ms * .77f, .58f)
            DrumVoice.CYMBAL -> Duration(ms, 2.2f)
        }
    }
}
