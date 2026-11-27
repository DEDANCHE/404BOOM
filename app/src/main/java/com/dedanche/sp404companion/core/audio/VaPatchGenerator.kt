package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/**
 * Flavor-aware virtual-analog drum patch generator for `[VA]` ([DrumSynth]),
 * decomposed per voice to stay well below Android ART DEX/JIT method-size thresholds
 * while preserving bit-exact seeded RNG draw order.
 */
internal object VaPatchGenerator {
    fun randomPatch(
        voice: DrumVoice,
        flavor: KitFlavor = KitFlavor.RANDOM,
        random: Random = Random.Default
    ): DrumPatch {
        val targetFlavor = DrumSynth.resolveFlavor(flavor, random)
        if (targetFlavor == KitFlavor.BELE || targetFlavor == KitFlavor.GWO_KA) {
            val specs = CaribbeanVoicing.specs(targetFlavor == KitFlavor.BELE)
            val kind = when (voice) { DrumVoice.SHAKER, DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> 2; DrumVoice.RIMSHOT, DrumVoice.COWBELL, DrumVoice.CLAP -> 1; else -> 0 }
            val candidates = specs.filter { it.kind == kind }
            if (candidates.isNotEmpty()) {
                return caribbeanPatch(candidates.random(random), random).copy(voice = voice).validated()
            }
            return randomPatch(voice, KitFlavor.DANCEHALL_90S, random)
        }
        val seed = (random.nextLong() and 0x7FFFFFFF).toInt()
        if (targetFlavor == KitFlavor.SHATTA) {
            val rawBase = when (voice) {
                DrumVoice.KICK -> randomKickPatch(KitFlavor.DANCEHALL_90S, seed, random)
                DrumVoice.SNARE -> randomSnarePatch(KitFlavor.DANCEHALL_90S, seed, random)
                DrumVoice.CLAP -> randomClapPatch(KitFlavor.DANCEHALL_90S, seed, random)
                DrumVoice.CLOSED_HAT -> randomClosedHatPatch(KitFlavor.DANCEHALL_90S, seed, random)
                DrumVoice.OPEN_HAT -> randomOpenHatPatch(KitFlavor.DANCEHALL_90S, seed, random)
                DrumVoice.TOM -> randomTomPatch(KitFlavor.DANCEHALL_90S, seed, random)
                DrumVoice.COWBELL -> randomCowbellPatch(KitFlavor.DANCEHALL_90S, seed, random)
                DrumVoice.RIMSHOT -> randomRimshotPatch(KitFlavor.DANCEHALL_90S, seed, random)
                DrumVoice.SHAKER -> randomShakerPatch(KitFlavor.DANCEHALL_90S, seed, random)
                DrumVoice.CYMBAL -> randomCymbalPatch(KitFlavor.DANCEHALL_90S, seed, random)
                DrumVoice.PERC -> randomPercPatch(KitFlavor.DANCEHALL_90S, seed, random)
            }
            val base = enrichPatch(voice, rawBase, KitFlavor.DANCEHALL_90S, random)
            val shattaDriveChar = when (random.nextInt(3)) {
                0 -> DriveCharacter.TUBE_ASYMMETRIC
                1 -> DriveCharacter.TAPE_WARMTH
                else -> DriveCharacter.WAVEFOLD
            }
            return when (voice) {
                DrumVoice.KICK -> base.copy(
                    pitchHz = CaribbeanVoicing.range(43.0, 66.0, random),
                    decayMs = CaribbeanVoicing.range(95.0, 235.0, random),
                    sweep = CaribbeanVoicing.range(0.65, 0.96, random),
                    drive = CaribbeanVoicing.range(0.18, 0.62, random),
                    driveCharacter = shattaDriveChar,
                    bridgeMix = CaribbeanVoicing.range(0.0, 0.65, random),
                    transientPunch = CaribbeanVoicing.range(0.35, 0.82, random),
                    pitchDecayMs = CaribbeanVoicing.range(9.0, 26.0, random),
                    vintageMode = if (random.nextInt(3) == 0) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
                )
                DrumVoice.SNARE, DrumVoice.CLAP -> base.copy(
                    decayMs = CaribbeanVoicing.range(45.0, 125.0, random),
                    toneHz = CaribbeanVoicing.range(5200.0, 12200.0, random),
                    transientPunch = CaribbeanVoicing.range(0.28, 0.76, random),
                    drive = CaribbeanVoicing.range(0.10, 0.44, random),
                    driveCharacter = shattaDriveChar,
                    vintageMode = if (random.nextBoolean()) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
                )
                else -> base.copy(
                    decayMs = base.decayMs.coerceAtMost(CaribbeanVoicing.range(75.0, 190.0, random)),
                    drive = CaribbeanVoicing.range(0.06, 0.38, random),
                    driveCharacter = shattaDriveChar
                )
            }.copy(seed = seed, velocityTone = 0.4f, velocityAttack = 0.3f).validated()
        }
        val rawPatch = when (voice) {
            DrumVoice.KICK -> randomKickPatch(targetFlavor, seed, random)
            DrumVoice.SNARE -> randomSnarePatch(targetFlavor, seed, random)
            DrumVoice.CLAP -> randomClapPatch(targetFlavor, seed, random)
            DrumVoice.CLOSED_HAT -> randomClosedHatPatch(targetFlavor, seed, random)
            DrumVoice.OPEN_HAT -> randomOpenHatPatch(targetFlavor, seed, random)
            DrumVoice.TOM -> randomTomPatch(targetFlavor, seed, random)
            DrumVoice.COWBELL -> randomCowbellPatch(targetFlavor, seed, random)
            DrumVoice.RIMSHOT -> randomRimshotPatch(targetFlavor, seed, random)
            DrumVoice.SHAKER -> randomShakerPatch(targetFlavor, seed, random)
            DrumVoice.CYMBAL -> randomCymbalPatch(targetFlavor, seed, random)
            DrumVoice.PERC -> randomPercPatch(targetFlavor, seed, random)
        }
        return enrichPatch(voice, rawPatch, targetFlavor, random)
    }

    internal fun caribbeanPatch(spec: CaribbeanVoicing.Voice, random: Random, rootNote: Int = 36): DrumPatch {
        val voice = when (spec.kind) { 0 -> DrumVoice.TOM; 1 -> DrumVoice.PERC; else -> DrumVoice.SHAKER }
        val articulation = when (spec.stroke) { 1 -> if (voice == DrumVoice.SHAKER) VoiceArticulation.BACKWARD else VoiceArticulation.SLAP; 2 -> if (voice == DrumVoice.SHAKER) VoiceArticulation.BACKWARD else VoiceArticulation.MUTED; else -> if (voice == DrumVoice.SHAKER) VoiceArticulation.FORWARD else VoiceArticulation.STANDARD }
        val rootMult = if (voice != DrumVoice.SHAKER) CaribbeanVoicing.rootMultiplier(rootNote) else 1f
        val basePitch = if (voice == DrumVoice.SHAKER) spec.hz * 5f else spec.hz * rootMult
        val baseTone = when (spec.kind) { 0 -> when (spec.stroke) { 1 -> 6200f; 2 -> 2200f; else -> 3500f }; 1 -> 6200f; else -> 11000f }
        val baseNoise = when (spec.kind) { 0 -> if (spec.stroke == 1) .24f else if (spec.stroke == 2) .06f else .10f; 1 -> .14f; else -> .88f }
        val driveChar = when (random.nextInt(3)) {
            0 -> DriveCharacter.TAPE_WARMTH
            1 -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.CLEAN
        }
        val percMode = if (voice == DrumVoice.PERC) {
            if (random.nextInt(3) == 0) PercMode.AGOGO else PercMode.WOODBLOCK
        } else PercMode.CONGA
        return DrumPatch.default(voice).copy(
            pitchHz = CaribbeanVoicing.semiJitter(basePitch, 3.2, random),
            decayMs = CaribbeanVoicing.jitter(spec.decay, 0.38, random),
            sweep = if (spec.stroke == 3) CaribbeanVoicing.range(0.42, 0.88, random) else CaribbeanVoicing.range(0.06, 0.42, random),
            pitchDecayMs = CaribbeanVoicing.range(12.0, 46.0, random),
            attackMs = CaribbeanVoicing.range(0.15, 2.2, random),
            noise = (baseNoise + CaribbeanVoicing.range(-0.08, 0.16, random)).coerceIn(0.02f, 0.98f),
            toneHz = CaribbeanVoicing.jitter(baseTone, 0.36, random),
            resonance = CaribbeanVoicing.range(0.55, 3.4, random),
            transientPunch = if (spec.stroke == 1) CaribbeanVoicing.range(0.32, 0.84, random) else CaribbeanVoicing.range(0.10, 0.56, random),
            drive = CaribbeanVoicing.range(0.04, 0.36, random),
            driveCharacter = driveChar,
            bridgeMix = if (spec.kind == 0) CaribbeanVoicing.range(0.0, 0.72, random) else 0f,
            percMode = percMode,
            analogDrift = CaribbeanVoicing.range(0.06, 0.36, random),
            vintageMode = if (random.nextInt(3) == 0) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
            velocityTone = 0.45f,
            velocityAttack = 0.35f,
            articulation = articulation,
            seed = random.nextInt(1, Int.MAX_VALUE)
        ).validated()
    }

    private fun randomKickPatch(targetFlavor: KitFlavor, seed: Int, random: Random): DrumPatch {
        val voice = DrumVoice.KICK
        return when (targetFlavor) {
    KitFlavor.TRAP_DRILL -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(54.0, 66.0).toFloat(),
        decayMs = random.nextDouble(120.0, 210.0).toFloat(),
        sweep = random.nextDouble(0.84, 0.94).toFloat(),
        noise = random.nextDouble(0.02, 0.06).toFloat(),
        toneHz = random.nextDouble(2800.0, 4500.0).toFloat(),
        drive = random.nextDouble(0.35, 0.65).toFloat(),
        driveCharacter = if (random.nextBoolean()) DriveCharacter.WAVEFOLD else DriveCharacter.TUBE_ASYMMETRIC,
        attackMs = random.nextDouble(0.3, 0.8).toFloat(),
        pitchDecayMs = random.nextDouble(14.0, 24.0).toFloat(),
        clickType = if (random.nextBoolean()) Sub808Click.TOP_KICK else Sub808Click.ANALOG_TICK,
        clickLevel = random.nextDouble(0.4, 0.8).toFloat(),
        transientPunch = random.nextDouble(0.25, 0.60).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.PHONK_DRIFT -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(56.0, 70.0).toFloat(),
        decayMs = random.nextDouble(110.0, 190.0).toFloat(),
        sweep = random.nextDouble(0.88, 0.96).toFloat(),
        noise = random.nextDouble(0.03, 0.08).toFloat(),
        toneHz = random.nextDouble(3500.0, 6000.0).toFloat(),
        drive = random.nextDouble(0.50, 0.85).toFloat(),
        driveCharacter = if (random.nextBoolean()) DriveCharacter.WAVEFOLD else DriveCharacter.TUBE_ASYMMETRIC,
        attackMs = random.nextDouble(0.2, 0.6).toFloat(),
        pitchDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
        clickType = Sub808Click.ANALOG_TICK,
        clickLevel = random.nextDouble(0.5, 0.85).toFloat(),
        transientPunch = random.nextDouble(0.40, 0.70).toFloat(),
        vintageMode = if (random.nextBoolean()) VintageMode.LOFI_8BIT else VintageMode.VINTAGE_12BIT,
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.HOUSE_909 -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(50.0, 58.0).toFloat(),
        decayMs = random.nextDouble(220.0, 320.0).toFloat(),
        sweep = random.nextDouble(0.75, 0.86).toFloat(),
        noise = random.nextDouble(0.01, 0.03).toFloat(),
        toneHz = random.nextDouble(2500.0, 4200.0).toFloat(),
        drive = random.nextDouble(0.12, 0.28).toFloat(),
        attackMs = random.nextDouble(0.4, 0.9).toFloat(),
        pitchDecayMs = random.nextDouble(16.0, 25.0).toFloat(),
        clickType = Sub808Click.TOP_KICK,
        clickLevel = random.nextDouble(0.35, 0.65).toFloat(),
        transientPunch = random.nextDouble(0.20, 0.45).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.DNB_JUNGLE -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(55.0, 72.0).toFloat(),
        decayMs = random.nextDouble(100.0, 170.0).toFloat(),
        sweep = random.nextDouble(0.86, 0.94).toFloat(),
        noise = random.nextDouble(0.02, 0.05).toFloat(),
        toneHz = random.nextDouble(3000.0, 5500.0).toFloat(),
        drive = random.nextDouble(0.20, 0.45).toFloat(),
        driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
        attackMs = random.nextDouble(0.2, 0.5).toFloat(),
        pitchDecayMs = random.nextDouble(10.0, 18.0).toFloat(),
        transientPunch = random.nextDouble(0.35, 0.60).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.SYNTHWAVE_80S -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(52.0, 64.0).toFloat(),
        decayMs = random.nextDouble(200.0, 340.0).toFloat(),
        sweep = random.nextDouble(0.72, 0.85).toFloat(),
        noise = random.nextDouble(0.02, 0.05).toFloat(),
        toneHz = random.nextDouble(2200.0, 4000.0).toFloat(),
        drive = random.nextDouble(0.18, 0.35).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        analogDrift = random.nextDouble(0.15, 0.35).toFloat(),
        transientPunch = random.nextDouble(0.25, 0.50).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.WEST_COAST -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(48.0, 56.0).toFloat(),
        decayMs = random.nextDouble(195.0, 290.0).toFloat(),
        sweep = random.nextDouble(0.68, 0.80).toFloat(),
        noise = random.nextDouble(0.01, 0.03).toFloat(),
        toneHz = random.nextDouble(1800.0, 3000.0).toFloat(),
        drive = random.nextDouble(0.15, 0.28).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        attackMs = random.nextDouble(0.6, 1.4).toFloat(),
        clickType = Sub808Click.TOP_KICK,
        clickLevel = random.nextDouble(0.25, 0.50).toFloat(),
        transientPunch = random.nextDouble(0.18, 0.38).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.ELECTRO_808 -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(44.0, 54.0).toFloat(),
        decayMs = random.nextDouble(280.0, 430.0).toFloat(),
        sweep = random.nextDouble(0.78, 0.88).toFloat(),
        noise = random.nextDouble(0.01, 0.02).toFloat(),
        toneHz = random.nextDouble(1400.0, 2600.0).toFloat(),
        drive = random.nextDouble(0.12, 0.25).toFloat(),
        attackMs = random.nextDouble(0.5, 1.0).toFloat(),
        pitchDecayMs = random.nextDouble(18.0, 28.0).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.UK_GARAGE -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(58.0, 70.0).toFloat(),
        decayMs = random.nextDouble(110.0, 175.0).toFloat(),
        sweep = random.nextDouble(0.78, 0.88).toFloat(),
        noise = random.nextDouble(0.02, 0.04).toFloat(),
        toneHz = random.nextDouble(2200.0, 3800.0).toFloat(),
        drive = random.nextDouble(0.18, 0.34).toFloat(),
        attackMs = random.nextDouble(0.3, 0.7).toFloat(),
        pitchDecayMs = random.nextDouble(12.0, 20.0).toFloat(),
        clickType = Sub808Click.TOP_KICK,
        clickLevel = random.nextDouble(0.35, 0.60).toFloat(),
        transientPunch = random.nextDouble(0.30, 0.55).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.JERSEY_CLUB -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(58.0, 74.0).toFloat(),
        decayMs = random.nextDouble(115.0, 185.0).toFloat(),
        sweep = random.nextDouble(0.85, 0.95).toFloat(),
        noise = random.nextDouble(0.02, 0.05).toFloat(),
        toneHz = random.nextDouble(2800.0, 4800.0).toFloat(),
        drive = random.nextDouble(0.28, 0.52).toFloat(),
        driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
        attackMs = random.nextDouble(0.25, 0.65).toFloat(),
        pitchDecayMs = random.nextDouble(11.0, 19.0).toFloat(),
        clickType = Sub808Click.TOP_KICK,
        clickLevel = random.nextDouble(0.45, 0.75).toFloat(),
        transientPunch = random.nextDouble(0.35, 0.65).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.RAGE_HYPER -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(56.0, 70.0).toFloat(),
        decayMs = random.nextDouble(130.0, 220.0).toFloat(),
        sweep = random.nextDouble(0.88, 0.97).toFloat(),
        noise = random.nextDouble(0.03, 0.07).toFloat(),
        toneHz = random.nextDouble(4200.0, 7500.0).toFloat(),
        drive = random.nextDouble(0.60, 0.90).toFloat(),
        driveCharacter = DriveCharacter.WAVEFOLD,
        attackMs = random.nextDouble(0.2, 0.5).toFloat(),
        pitchDecayMs = random.nextDouble(10.0, 18.0).toFloat(),
        clickType = Sub808Click.ANALOG_TICK,
        clickLevel = random.nextDouble(0.55, 0.90).toFloat(),
        transientPunch = random.nextDouble(0.45, 0.80).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.TECHNO_CLUB -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(46.0, 55.0).toFloat(),
        decayMs = random.nextDouble(260.0, 420.0).toFloat(),
        sweep = random.nextDouble(0.78, 0.90).toFloat(),
        noise = random.nextDouble(0.02, 0.05).toFloat(),
        toneHz = random.nextDouble(2400.0, 4500.0).toFloat(),
        drive = random.nextDouble(0.35, 0.65).toFloat(),
        driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
        attackMs = random.nextDouble(0.3, 0.8).toFloat(),
        pitchDecayMs = random.nextDouble(14.0, 24.0).toFloat(),
        clickType = Sub808Click.ANALOG_TICK,
        clickLevel = random.nextDouble(0.35, 0.65).toFloat(),
        sustainPunch = random.nextDouble(0.20, 0.45).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.DUB_REGGAE -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(48.0, 60.0).toFloat(),
        decayMs = random.nextDouble(150.0, 230.0).toFloat(),
        sweep = random.nextDouble(0.52, 0.68).toFloat(),
        noise = random.nextDouble(0.01, 0.03).toFloat(),
        toneHz = random.nextDouble(1100.0, 2000.0).toFloat(),
        drive = random.nextDouble(0.08, 0.22).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        vintageMode = VintageMode.VINTAGE_12BIT,
        attackMs = random.nextDouble(1.2, 3.0).toFloat(),
        pitchDecayMs = random.nextDouble(20.0, 32.0).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.DANCEHALL_90S -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(54.0, 64.0).toFloat(),
        decayMs = random.nextDouble(145.0, 220.0).toFloat(),
        sweep = random.nextDouble(0.74, 0.88).toFloat(),
        noise = random.nextDouble(0.02, 0.04).toFloat(),
        toneHz = random.nextDouble(1900.0, 3400.0).toFloat(),
        drive = random.nextDouble(0.22, 0.42).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        vintageMode = VintageMode.VINTAGE_12BIT,
        attackMs = random.nextDouble(0.35, 0.90).toFloat(),
        pitchDecayMs = random.nextDouble(15.0, 25.0).toFloat(),
        clickType = Sub808Click.TOP_KICK,
        clickLevel = random.nextDouble(0.32, 0.56).toFloat(),
        transientPunch = random.nextDouble(0.25, 0.50).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.BAILE_FUNK -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(58.0, 72.0).toFloat(),
        decayMs = random.nextDouble(145.0, 230.0).toFloat(),
        sweep = random.nextDouble(0.84, 0.95).toFloat(),
        noise = random.nextDouble(0.02, 0.05).toFloat(),
        toneHz = random.nextDouble(2400.0, 4400.0).toFloat(),
        drive = random.nextDouble(0.35, 0.62).toFloat(),
        driveCharacter = if (random.nextBoolean()) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.WAVEFOLD,
        attackMs = random.nextDouble(0.25, 0.65).toFloat(),
        pitchDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
        clickType = Sub808Click.TOP_KICK,
        clickLevel = random.nextDouble(0.45, 0.78).toFloat(),
        transientPunch = random.nextDouble(0.35, 0.68).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.NEO_SOUL -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(45.0, 54.0).toFloat(),
        decayMs = random.nextDouble(155.0, 240.0).toFloat(),
        sweep = random.nextDouble(0.48, 0.64).toFloat(),
        noise = random.nextDouble(0.01, 0.03).toFloat(),
        toneHz = random.nextDouble(900.0, 1650.0).toFloat(),
        drive = random.nextDouble(0.10, 0.22).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        vintageMode = VintageMode.VINTAGE_12BIT,
        attackMs = random.nextDouble(1.6, 4.0).toFloat(),
        pitchDecayMs = random.nextDouble(22.0, 34.0).toFloat(),
        analogDrift = random.nextDouble(0.15, 0.35).toFloat(),
        transientPunch = random.nextDouble(-0.10, 0.20).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.REGGAETON -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(56.0, 66.0).toFloat(),
        decayMs = random.nextDouble(135.0, 195.0).toFloat(),
        sweep = random.nextDouble(0.78, 0.88).toFloat(),
        noise = random.nextDouble(0.01, 0.04).toFloat(),
        toneHz = random.nextDouble(2000.0, 3400.0).toFloat(),
        drive = random.nextDouble(0.20, 0.38).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        attackMs = random.nextDouble(0.3, 0.8).toFloat(),
        pitchDecayMs = random.nextDouble(14.0, 22.0).toFloat(),
        clickType = Sub808Click.TOP_KICK,
        clickLevel = random.nextDouble(0.40, 0.68).toFloat(),
        transientPunch = random.nextDouble(0.25, 0.52).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.FOOTWORK_JUKE -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(54.0, 68.0).toFloat(),
        decayMs = random.nextDouble(90.0, 150.0).toFloat(),
        sweep = random.nextDouble(0.85, 0.95).toFloat(),
        noise = random.nextDouble(0.02, 0.05).toFloat(),
        toneHz = random.nextDouble(2600.0, 4600.0).toFloat(),
        drive = random.nextDouble(0.25, 0.48).toFloat(),
        driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
        attackMs = random.nextDouble(0.2, 0.5).toFloat(),
        pitchDecayMs = random.nextDouble(10.0, 17.0).toFloat(),
        clickType = Sub808Click.ANALOG_TICK,
        clickLevel = random.nextDouble(0.40, 0.72).toFloat(),
        transientPunch = random.nextDouble(0.35, 0.65).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.BOOM_BAP -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(46.0, 56.0).toFloat(),
        decayMs = random.nextDouble(180.0, 280.0).toFloat(),
        sweep = random.nextDouble(0.60, 0.78).toFloat(),
        noise = random.nextDouble(0.02, 0.05).toFloat(),
        toneHz = random.nextDouble(1400.0, 2400.0).toFloat(),
        drive = random.nextDouble(0.18, 0.38).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        vintageMode = VintageMode.VINTAGE_12BIT,
        attackMs = random.nextDouble(0.8, 1.8).toFloat(),
        pitchDecayMs = random.nextDouble(20.0, 32.0).toFloat(),
        transientPunch = random.nextDouble(0.10, 0.40).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.LOFI_CHILL -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(44.0, 53.0).toFloat(),
        decayMs = random.nextDouble(220.0, 360.0).toFloat(),
        sweep = random.nextDouble(0.55, 0.72).toFloat(),
        noise = random.nextDouble(0.01, 0.04).toFloat(),
        toneHz = random.nextDouble(900.0, 1600.0).toFloat(),
        drive = random.nextDouble(0.10, 0.25).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        vintageMode = if (random.nextBoolean()) VintageMode.LOFI_8BIT else VintageMode.VINTAGE_12BIT,
        attackMs = random.nextDouble(2.0, 6.0).toFloat(),
        pitchDecayMs = random.nextDouble(22.0, 38.0).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.AMAPIANO_LOG -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(52.0, 62.0).toFloat(),
        decayMs = random.nextDouble(145.0, 225.0).toFloat(),
        sweep = random.nextDouble(0.68, 0.82).toFloat(),
        noise = random.nextDouble(0.01, 0.03).toFloat(),
        toneHz = random.nextDouble(1600.0, 2800.0).toFloat(),
        drive = random.nextDouble(0.18, 0.34).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        attackMs = random.nextDouble(0.6, 1.5).toFloat(),
        pitchDecayMs = random.nextDouble(16.0, 26.0).toFloat(),
        clickType = Sub808Click.WOOD_THUD,
        clickLevel = random.nextDouble(0.35, 0.65).toFloat(),
        transientPunch = random.nextDouble(0.25, 0.50).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.ACID_RAVE -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(48.0, 58.0).toFloat(),
        decayMs = random.nextDouble(230.0, 350.0).toFloat(),
        sweep = random.nextDouble(0.80, 0.92).toFloat(),
        noise = random.nextDouble(0.02, 0.05).toFloat(),
        toneHz = random.nextDouble(2800.0, 5200.0).toFloat(),
        resonance = random.nextDouble(1.8, 3.0).toFloat(),
        drive = random.nextDouble(0.35, 0.65).toFloat(),
        driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
        attackMs = random.nextDouble(0.25, 0.65).toFloat(),
        pitchDecayMs = random.nextDouble(14.0, 24.0).toFloat(),
        clickType = Sub808Click.TOP_KICK,
        clickLevel = random.nextDouble(0.45, 0.78).toFloat(),
        transientPunch = random.nextDouble(0.35, 0.65).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.AFROBEATS -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(50.0, 60.0).toFloat(),
        decayMs = random.nextDouble(160.0, 250.0).toFloat(),
        sweep = random.nextDouble(0.65, 0.80).toFloat(),
        noise = random.nextDouble(0.01, 0.04).toFloat(),
        toneHz = random.nextDouble(1800.0, 3200.0).toFloat(),
        drive = random.nextDouble(0.16, 0.32).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        attackMs = random.nextDouble(0.5, 1.4).toFloat(),
        pitchDecayMs = random.nextDouble(16.0, 26.0).toFloat(),
        clickType = Sub808Click.WOOD_THUD,
        clickLevel = random.nextDouble(0.30, 0.55).toFloat(),
        transientPunch = random.nextDouble(0.28, 0.52).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.MIAMI_BASS -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(44.0, 54.0).toFloat(),
        decayMs = random.nextDouble(280.0, 440.0).toFloat(),
        sweep = random.nextDouble(0.76, 0.90).toFloat(),
        noise = random.nextDouble(0.02, 0.05).toFloat(),
        toneHz = random.nextDouble(2200.0, 3800.0).toFloat(),
        drive = random.nextDouble(0.20, 0.38).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        attackMs = random.nextDouble(0.3, 0.8).toFloat(),
        pitchDecayMs = random.nextDouble(18.0, 30.0).toFloat(),
        clickType = Sub808Click.ANALOG_TICK,
        clickLevel = random.nextDouble(0.35, 0.65).toFloat(),
        transientPunch = random.nextDouble(0.32, 0.58).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.BREAKCORE_IDM -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(54.0, 72.0).toFloat(),
        decayMs = random.nextDouble(95.0, 175.0).toFloat(),
        sweep = random.nextDouble(0.84, 0.96).toFloat(),
        noise = random.nextDouble(0.03, 0.08).toFloat(),
        toneHz = random.nextDouble(3400.0, 6800.0).toFloat(),
        drive = random.nextDouble(0.38, 0.72).toFloat(),
        driveCharacter = DriveCharacter.WAVEFOLD,
        attackMs = random.nextDouble(0.15, 0.45).toFloat(),
        pitchDecayMs = random.nextDouble(9.0, 18.0).toFloat(),
        clickType = Sub808Click.TOP_KICK,
        clickLevel = random.nextDouble(0.50, 0.85).toFloat(),
        transientPunch = random.nextDouble(0.45, 0.80).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
    KitFlavor.DRILL_UK_SLIDE -> {
        val knocky = random.nextBoolean()
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(47.0, 58.0).toFloat(),
            decayMs = random.nextDouble(115.0, 185.0).toFloat(),
            sweep = random.nextDouble(0.76, 0.90).toFloat(),
            noise = random.nextDouble(0.01, 0.04).toFloat(),
            toneHz = random.nextDouble(2200.0, 4200.0).toFloat(),
            drive = random.nextDouble(0.28, 0.56).toFloat(),
            driveCharacter = if (knocky) DriveCharacter.WAVEFOLD else DriveCharacter.TUBE_ASYMMETRIC,
            attackMs = random.nextDouble(0.2, 0.6).toFloat(),
            pitchDecayMs = random.nextDouble(14.0, 26.0).toFloat(),
            clickType = Sub808Click.TOP_KICK,
            clickLevel = random.nextDouble(0.45, 0.80).toFloat(),
            transientPunch = random.nextDouble(0.48, 0.82).toFloat(),
            velocityTone = 0.42f,
            velocityAttack = 0.28f,
            seed = seed
        )
    }
    KitFlavor.DUBSTEP_BROSTEP -> {
        val chestCannon = random.nextBoolean()
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(46.0, 58.0).toFloat(),
            decayMs = if (chestCannon) random.nextDouble(150.0, 240.0).toFloat() else random.nextDouble(105.0, 165.0).toFloat(),
            sweep = random.nextDouble(0.84, 0.96).toFloat(),
            noise = random.nextDouble(0.03, 0.09).toFloat(),
            toneHz = random.nextDouble(3400.0, 6800.0).toFloat(),
            drive = random.nextDouble(0.38, 0.68).toFloat(),
            driveCharacter = if (chestCannon) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.WAVEFOLD,
            attackMs = random.nextDouble(0.15, 0.5).toFloat(),
            pitchDecayMs = random.nextDouble(20.0, 38.0).toFloat(),
            clickType = Sub808Click.TOP_KICK,
            clickLevel = random.nextDouble(0.55, 0.90).toFloat(),
            transientPunch = random.nextDouble(0.58, 0.90).toFloat(),
            resonance = random.nextDouble(1.4, 2.8).toFloat(),
            velocityTone = 0.42f,
            velocityAttack = 0.28f,
            seed = seed
        )
    }
    KitFlavor.SYNTH_FUNK_LINN -> {
        val dmxPunch = random.nextBoolean()
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(50.0, 63.0).toFloat(),
            decayMs = random.nextDouble(135.0, 225.0).toFloat(),
            sweep = random.nextDouble(0.62, 0.78).toFloat(),
            noise = random.nextDouble(0.03, 0.07).toFloat(),
            toneHz = random.nextDouble(2400.0, 4400.0).toFloat(),
            drive = random.nextDouble(0.22, 0.42).toFloat(),
            driveCharacter = if (dmxPunch) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
            vintageMode = VintageMode.VINTAGE_12BIT,
            attackMs = random.nextDouble(0.35, 1.0).toFloat(),
            pitchDecayMs = random.nextDouble(16.0, 30.0).toFloat(),
            clickType = Sub808Click.ANALOG_TICK,
            clickLevel = random.nextDouble(0.38, 0.68).toFloat(),
            transientPunch = random.nextDouble(0.40, 0.70).toFloat(),
            velocityTone = 0.42f,
            velocityAttack = 0.28f,
            seed = seed
        )
    }
    KitFlavor.TECH_HOUSE_GROOVE -> {
        val rolling = random.nextBoolean()
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(48.0, 59.0).toFloat(),
            decayMs = if (rolling) random.nextDouble(145.0, 220.0).toFloat() else random.nextDouble(115.0, 170.0).toFloat(),
            sweep = random.nextDouble(0.72, 0.86).toFloat(),
            noise = random.nextDouble(0.015, 0.045).toFloat(),
            toneHz = random.nextDouble(1800.0, 3400.0).toFloat(),
            drive = random.nextDouble(0.18, 0.36).toFloat(),
            driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
            attackMs = random.nextDouble(0.25, 0.75).toFloat(),
            pitchDecayMs = random.nextDouble(14.0, 26.0).toFloat(),
            clickType = Sub808Click.TOP_KICK,
            clickLevel = random.nextDouble(0.35, 0.64).toFloat(),
            transientPunch = random.nextDouble(0.36, 0.66).toFloat(),
            velocityTone = 0.42f,
            velocityAttack = 0.28f,
            seed = seed
        )
    }
    KitFlavor.DISCO_BOOGIE -> {
        val tightAcoustic = random.nextBoolean()
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(50.0, 62.0).toFloat(),
            decayMs = if (tightAcoustic) random.nextDouble(125.0, 195.0).toFloat() else random.nextDouble(160.0, 240.0).toFloat(),
            sweep = if (tightAcoustic) random.nextDouble(0.52, 0.68).toFloat() else random.nextDouble(0.64, 0.80).toFloat(),
            noise = random.nextDouble(0.02, 0.06).toFloat(),
            toneHz = random.nextDouble(1900.0, 3400.0).toFloat(),
            drive = random.nextDouble(0.14, 0.30).toFloat(),
            driveCharacter = DriveCharacter.TAPE_WARMTH,
            attackMs = random.nextDouble(0.6, 1.5).toFloat(),
            pitchDecayMs = random.nextDouble(16.0, 28.0).toFloat(),
            clickType = if (tightAcoustic) Sub808Click.TOP_KICK else Sub808Click.WOOD_THUD,
            clickLevel = random.nextDouble(0.28, 0.56).toFloat(),
            transientPunch = random.nextDouble(0.30, 0.55).toFloat(),
            analogDrift = random.nextDouble(0.15, 0.32).toFloat(),
            velocityTone = 0.42f,
            velocityAttack = 0.28f,
            seed = seed
        )
    }
    KitFlavor.GABBER_HARD -> {
        val arche = random.nextInt(3)
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(44.0, 56.0).toFloat(),
            decayMs = when (arche) {
                0 -> random.nextDouble(220.0, 360.0).toFloat()
                1 -> random.nextDouble(140.0, 220.0).toFloat()
                else -> random.nextDouble(280.0, 440.0).toFloat()
            },
            sweep = random.nextDouble(0.88, 0.98).toFloat(),
            noise = random.nextDouble(0.02, 0.07).toFloat(),
            toneHz = random.nextDouble(3800.0, 7800.0).toFloat(),
            drive = random.nextDouble(0.62, 0.94).toFloat(),
            driveCharacter = when (arche) {
                0 -> DriveCharacter.WAVEFOLD
                1 -> DriveCharacter.TUBE_ASYMMETRIC
                else -> DriveCharacter.TAPE_WARMTH
            },
            attackMs = random.nextDouble(0.15, 0.45).toFloat(),
            pitchDecayMs = random.nextDouble(24.0, 52.0).toFloat(),
            clickType = Sub808Click.TOP_KICK,
            clickLevel = random.nextDouble(0.55, 0.92).toFloat(),
            transientPunch = random.nextDouble(0.55, 0.88).toFloat(),
            resonance = random.nextDouble(1.8, 3.8).toFloat(),
            velocityTone = 0.42f,
            velocityAttack = 0.28f,
            seed = seed
        )
    }
    KitFlavor.INDUSTRIAL_EBM -> {
        val metallic = random.nextBoolean()
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(45.0, 58.0).toFloat(),
            decayMs = random.nextDouble(150.0, 260.0).toFloat(),
            sweep = random.nextDouble(0.76, 0.92).toFloat(),
            noise = if (metallic) random.nextDouble(0.05, 0.12).toFloat() else random.nextDouble(0.02, 0.06).toFloat(),
            toneHz = random.nextDouble(2400.0, 5200.0).toFloat(),
            drive = random.nextDouble(0.38, 0.70).toFloat(),
            driveCharacter = if (metallic) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.WAVEFOLD,
            attackMs = random.nextDouble(0.2, 0.7).toFloat(),
            pitchDecayMs = random.nextDouble(18.0, 34.0).toFloat(),
            clickType = if (metallic) Sub808Click.TOP_KICK else Sub808Click.ANALOG_TICK,
            clickLevel = random.nextDouble(0.40, 0.78).toFloat(),
            transientPunch = random.nextDouble(0.40, 0.72).toFloat(),
            resonance = random.nextDouble(1.4, 3.0).toFloat(),
            velocityTone = 0.42f,
            velocityAttack = 0.28f,
            seed = seed
        )
    }
    KitFlavor.MINIMAL_MICRO -> {
        val rubbery = random.nextBoolean()
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(49.0, 63.0).toFloat(),
            decayMs = random.nextDouble(88.0, 148.0).toFloat(),
            sweep = if (rubbery) random.nextDouble(0.68, 0.84).toFloat() else random.nextDouble(0.45, 0.64).toFloat(),
            noise = random.nextDouble(0.005, 0.025).toFloat(),
            toneHz = random.nextDouble(1200.0, 2600.0).toFloat(),
            drive = random.nextDouble(0.08, 0.22).toFloat(),
            driveCharacter = DriveCharacter.TAPE_WARMTH,
            attackMs = random.nextDouble(0.25, 0.9).toFloat(),
            pitchDecayMs = random.nextDouble(8.0, 18.0).toFloat(),
            clickType = if (rubbery) Sub808Click.ANALOG_TICK else Sub808Click.WOOD_THUD,
            clickLevel = random.nextDouble(0.25, 0.62).toFloat(),
            transientPunch = random.nextDouble(0.25, 0.55).toFloat(),
            velocityTone = 0.42f,
            velocityAttack = 0.28f,
            seed = seed
        )
    }
    else -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(48.0, 62.0).toFloat(),
        decayMs = random.nextDouble(180.0, 320.0).toFloat(),
        sweep = random.nextDouble(0.70, 0.88).toFloat(),
        noise = random.nextDouble(0.01, 0.05).toFloat(),
        toneHz = random.nextDouble(1800.0, 3500.0).toFloat(),
        drive = random.nextDouble(0.15, 0.35).toFloat(),
        driveCharacter = DriveCharacter.entries[random.nextInt(DriveCharacter.entries.size)],
        attackMs = random.nextDouble(0.5, 1.5).toFloat(),
        pitchDecayMs = random.nextDouble(18.0, 30.0).toFloat(),
        clickType = Sub808Click.entries[random.nextInt(Sub808Click.entries.size)],
        clickLevel = random.nextDouble(0.2, 0.6).toFloat(),
        velocityTone = 0.42f,
        velocityAttack = 0.28f,
        seed = seed
    )
        }
    }

    private fun randomSnarePatch(targetFlavor: KitFlavor, seed: Int, random: Random): DrumPatch {
        val voice = DrumVoice.SNARE
        return when (targetFlavor) {
    KitFlavor.TRAP_DRILL -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(195.0, 240.0).toFloat(),
        decayMs = random.nextDouble(100.0, 150.0).toFloat(),
        sweep = random.nextDouble(0.18, 0.32).toFloat(),
        noise = random.nextDouble(0.70, 0.88).toFloat(),
        toneHz = random.nextDouble(8500.0, 12500.0).toFloat(),
        drive = random.nextDouble(0.18, 0.35).toFloat(),
        snareSnappy = random.nextDouble(0.75, 0.95).toFloat(),
        attackMs = random.nextDouble(0.3, 0.6).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.PHONK_DRIFT -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(210.0, 280.0).toFloat(),
        decayMs = random.nextDouble(110.0, 170.0).toFloat(),
        sweep = random.nextDouble(0.15, 0.30).toFloat(),
        noise = random.nextDouble(0.75, 0.95).toFloat(),
        toneHz = random.nextDouble(9000.0, 14000.0).toFloat(),
        drive = random.nextDouble(0.35, 0.65).toFloat(),
        driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
        vintageMode = if (random.nextBoolean()) VintageMode.LOFI_8BIT else VintageMode.VINTAGE_12BIT,
        snareSnappy = random.nextDouble(0.80, 0.98).toFloat(),
        attackMs = random.nextDouble(0.2, 0.5).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.ELECTRO_808 -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(170.0, 205.0).toFloat(),
        decayMs = random.nextDouble(120.0, 175.0).toFloat(),
        sweep = random.nextDouble(0.16, 0.28).toFloat(),
        noise = random.nextDouble(0.72, 0.88).toFloat(),
        toneHz = random.nextDouble(8500.0, 12000.0).toFloat(),
        drive = random.nextDouble(0.10, 0.24).toFloat(),
        snareSnappy = random.nextDouble(0.70, 0.88).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.HOUSE_909 -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(180.0, 220.0).toFloat(),
        decayMs = random.nextDouble(120.0, 180.0).toFloat(),
        sweep = random.nextDouble(0.12, 0.25).toFloat(),
        noise = random.nextDouble(0.65, 0.85).toFloat(),
        toneHz = random.nextDouble(7500.0, 11000.0).toFloat(),
        drive = random.nextDouble(0.10, 0.25).toFloat(),
        snareSnappy = random.nextDouble(0.70, 0.90).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.DNB_JUNGLE -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(240.0, 340.0).toFloat(),
        decayMs = random.nextDouble(85.0, 140.0).toFloat(),
        sweep = random.nextDouble(0.18, 0.35).toFloat(),
        noise = random.nextDouble(0.85, 0.98).toFloat(),
        toneHz = random.nextDouble(9500.0, 15000.0).toFloat(),
        drive = random.nextDouble(0.20, 0.40).toFloat(),
        snareSnappy = random.nextDouble(0.85, 1.0).toFloat(),
        attackMs = random.nextDouble(0.15, 0.4).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.UK_GARAGE -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(230.0, 300.0).toFloat(),
        decayMs = random.nextDouble(65.0, 105.0).toFloat(),
        sweep = random.nextDouble(0.14, 0.26).toFloat(),
        noise = random.nextDouble(0.52, 0.70).toFloat(),
        toneHz = random.nextDouble(8500.0, 12500.0).toFloat(),
        drive = random.nextDouble(0.12, 0.24).toFloat(),
        snareSnappy = random.nextDouble(0.65, 0.82).toFloat(),
        attackMs = random.nextDouble(0.2, 0.4).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.JERSEY_CLUB -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(190.0, 240.0).toFloat(),
        decayMs = random.nextDouble(95.0, 145.0).toFloat(),
        sweep = random.nextDouble(0.22, 0.36).toFloat(),
        noise = random.nextDouble(0.75, 0.92).toFloat(),
        toneHz = random.nextDouble(9500.0, 13800.0).toFloat(),
        drive = random.nextDouble(0.28, 0.50).toFloat(),
        snareSnappy = random.nextDouble(0.80, 0.96).toFloat(),
        transientPunch = random.nextDouble(0.40, 0.70).toFloat(),
        attackMs = random.nextDouble(0.2, 0.5).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.RAGE_HYPER -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(205.0, 265.0).toFloat(),
        decayMs = random.nextDouble(105.0, 165.0).toFloat(),
        sweep = random.nextDouble(0.20, 0.38).toFloat(),
        noise = random.nextDouble(0.80, 0.96).toFloat(),
        toneHz = random.nextDouble(10500.0, 16000.0).toFloat(),
        drive = random.nextDouble(0.45, 0.75).toFloat(),
        driveCharacter = DriveCharacter.WAVEFOLD,
        snareSnappy = random.nextDouble(0.85, 1.0).toFloat(),
        attackMs = random.nextDouble(0.15, 0.4).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.TECHNO_CLUB -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(220.0, 310.0).toFloat(),
        decayMs = random.nextDouble(125.0, 210.0).toFloat(),
        sweep = random.nextDouble(0.16, 0.32).toFloat(),
        noise = random.nextDouble(0.82, 0.96).toFloat(),
        toneHz = random.nextDouble(8000.0, 13500.0).toFloat(),
        drive = random.nextDouble(0.35, 0.65).toFloat(),
        driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
        resonance = random.nextDouble(1.6, 2.8).toFloat(),
        snareSnappy = random.nextDouble(0.75, 0.95).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.DUB_REGGAE -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(190.0, 255.0).toFloat(),
        decayMs = random.nextDouble(110.0, 170.0).toFloat(),
        sweep = random.nextDouble(0.12, 0.24).toFloat(),
        noise = random.nextDouble(0.58, 0.80).toFloat(),
        toneHz = random.nextDouble(5500.0, 8800.0).toFloat(),
        drive = random.nextDouble(0.12, 0.26).toFloat(),
        vintageMode = VintageMode.VINTAGE_12BIT,
        snareSnappy = random.nextDouble(0.65, 0.88).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.DANCEHALL_90S -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(205.0, 260.0).toFloat(),
        decayMs = random.nextDouble(90.0, 145.0).toFloat(),
        sweep = random.nextDouble(0.18, 0.34).toFloat(),
        noise = random.nextDouble(0.62, 0.84).toFloat(),
        toneHz = random.nextDouble(6400.0, 10200.0).toFloat(),
        drive = random.nextDouble(0.18, 0.36).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        vintageMode = VintageMode.VINTAGE_12BIT,
        snareSnappy = random.nextDouble(0.72, 0.92).toFloat(),
        attackMs = random.nextDouble(0.25, 0.55).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.BAILE_FUNK -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(215.0, 285.0).toFloat(),
        decayMs = random.nextDouble(85.0, 135.0).toFloat(),
        sweep = random.nextDouble(0.20, 0.36).toFloat(),
        noise = random.nextDouble(0.68, 0.88).toFloat(),
        toneHz = random.nextDouble(8200.0, 13000.0).toFloat(),
        drive = random.nextDouble(0.22, 0.44).toFloat(),
        driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
        snareSnappy = random.nextDouble(0.78, 0.96).toFloat(),
        attackMs = random.nextDouble(0.2, 0.5).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.NEO_SOUL -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(175.0, 220.0).toFloat(),
        decayMs = random.nextDouble(90.0, 140.0).toFloat(),
        sweep = random.nextDouble(0.10, 0.22).toFloat(),
        noise = random.nextDouble(0.50, 0.72).toFloat(),
        toneHz = random.nextDouble(4500.0, 7500.0).toFloat(),
        drive = random.nextDouble(0.08, 0.20).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        vintageMode = VintageMode.VINTAGE_12BIT,
        analogDrift = random.nextDouble(0.18, 0.38).toFloat(),
        snareSnappy = random.nextDouble(0.40, 0.68).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.REGGAETON -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(215.0, 275.0).toFloat(),
        decayMs = random.nextDouble(82.0, 128.0).toFloat(),
        sweep = random.nextDouble(0.22, 0.38).toFloat(),
        noise = random.nextDouble(0.58, 0.78).toFloat(),
        toneHz = random.nextDouble(6500.0, 10200.0).toFloat(),
        drive = random.nextDouble(0.15, 0.30).toFloat(),
        snareSnappy = random.nextDouble(0.68, 0.88).toFloat(),
        attackMs = random.nextDouble(0.25, 0.55).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.FOOTWORK_JUKE -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(195.0, 255.0).toFloat(),
        decayMs = random.nextDouble(65.0, 108.0).toFloat(),
        sweep = random.nextDouble(0.18, 0.32).toFloat(),
        noise = random.nextDouble(0.72, 0.92).toFloat(),
        toneHz = random.nextDouble(9000.0, 14500.0).toFloat(),
        drive = random.nextDouble(0.20, 0.38).toFloat(),
        snareSnappy = random.nextDouble(0.82, 0.98).toFloat(),
        attackMs = random.nextDouble(0.15, 0.4).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.WEST_COAST -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(165.0, 200.0).toFloat(),
        decayMs = random.nextDouble(130.0, 185.0).toFloat(),
        sweep = random.nextDouble(0.14, 0.26).toFloat(),
        noise = random.nextDouble(0.65, 0.82).toFloat(),
        toneHz = random.nextDouble(6500.0, 9500.0).toFloat(),
        drive = random.nextDouble(0.16, 0.32).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        snareSnappy = random.nextDouble(0.65, 0.85).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.SYNTHWAVE_80S -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(160.0, 210.0).toFloat(),
        decayMs = random.nextDouble(190.0, 320.0).toFloat(),
        sweep = random.nextDouble(0.10, 0.25).toFloat(),
        noise = random.nextDouble(0.80, 0.95).toFloat(),
        noiseDecayMs = random.nextDouble(200.0, 350.0).toFloat(),
        toneHz = random.nextDouble(6500.0, 10000.0).toFloat(),
        drive = random.nextDouble(0.18, 0.35).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        analogDrift = random.nextDouble(0.15, 0.35).toFloat(),
        snareSnappy = random.nextDouble(0.60, 0.85).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.BOOM_BAP -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(170.0, 205.0).toFloat(),
        decayMs = random.nextDouble(130.0, 190.0).toFloat(),
        sweep = random.nextDouble(0.15, 0.28).toFloat(),
        noise = random.nextDouble(0.65, 0.85).toFloat(),
        toneHz = random.nextDouble(6500.0, 9500.0).toFloat(),
        drive = random.nextDouble(0.15, 0.32).toFloat(),
        driveCharacter = DriveCharacter.TAPE_WARMTH,
        vintageMode = VintageMode.VINTAGE_12BIT,
        snareSnappy = random.nextDouble(0.45, 0.70).toFloat(),
        analogDrift = random.nextDouble(0.10, 0.30).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.AMAPIANO_LOG -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(195.0, 245.0).toFloat(),
        decayMs = random.nextDouble(85.0, 130.0).toFloat(),
        sweep = random.nextDouble(0.14, 0.28).toFloat(),
        noise = random.nextDouble(0.60, 0.80).toFloat(),
        toneHz = random.nextDouble(6500.0, 10200.0).toFloat(),
        drive = random.nextDouble(0.12, 0.26).toFloat(),
        snareSnappy = random.nextDouble(0.68, 0.88).toFloat(),
        attackMs = random.nextDouble(0.25, 0.60).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.ACID_RAVE -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(190.0, 255.0).toFloat(),
        decayMs = random.nextDouble(120.0, 190.0).toFloat(),
        sweep = random.nextDouble(0.18, 0.34).toFloat(),
        noise = random.nextDouble(0.75, 0.94).toFloat(),
        toneHz = random.nextDouble(8500.0, 14000.0).toFloat(),
        resonance = random.nextDouble(1.5, 2.5).toFloat(),
        drive = random.nextDouble(0.28, 0.52).toFloat(),
        driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
        snareSnappy = random.nextDouble(0.78, 0.96).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.LOFI_CHILL -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(160.0, 195.0).toFloat(),
        decayMs = random.nextDouble(140.0, 220.0).toFloat(),
        noise = random.nextDouble(0.60, 0.85).toFloat(),
        toneHz = random.nextDouble(5000.0, 7500.0).toFloat(),
        drive = random.nextDouble(0.10, 0.25).toFloat(),
        vintageMode = VintageMode.LOFI_8BIT,
        attackMs = random.nextDouble(1.0, 3.5).toFloat(),
        snareSnappy = random.nextDouble(0.50, 0.75).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.AFROBEATS -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(200.0, 250.0).toFloat(),
        decayMs = random.nextDouble(90.0, 145.0).toFloat(),
        sweep = random.nextDouble(0.15, 0.28).toFloat(),
        noise = random.nextDouble(0.58, 0.78).toFloat(),
        toneHz = random.nextDouble(6800.0, 10500.0).toFloat(),
        drive = random.nextDouble(0.14, 0.28).toFloat(),
        snareSnappy = random.nextDouble(0.65, 0.86).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.MIAMI_BASS -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(175.0, 220.0).toFloat(),
        decayMs = random.nextDouble(135.0, 210.0).toFloat(),
        sweep = random.nextDouble(0.18, 0.32).toFloat(),
        noise = random.nextDouble(0.72, 0.90).toFloat(),
        toneHz = random.nextDouble(8500.0, 13500.0).toFloat(),
        drive = random.nextDouble(0.18, 0.36).toFloat(),
        snareSnappy = random.nextDouble(0.75, 0.92).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.BREAKCORE_IDM -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(215.0, 285.0).toFloat(),
        decayMs = random.nextDouble(85.0, 165.0).toFloat(),
        sweep = random.nextDouble(0.24, 0.42).toFloat(),
        noise = random.nextDouble(0.78, 0.96).toFloat(),
        toneHz = random.nextDouble(9500.0, 15500.0).toFloat(),
        drive = random.nextDouble(0.32, 0.62).toFloat(),
        driveCharacter = DriveCharacter.WAVEFOLD,
        snareSnappy = random.nextDouble(0.82, 0.98).toFloat(),
        transientPunch = random.nextDouble(0.45, 0.80).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
    KitFlavor.DRILL_UK_SLIDE -> {
        val razor = random.nextBoolean()
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(215.0, 295.0).toFloat(),
            decayMs = random.nextDouble(72.0, 128.0).toFloat(),
            sweep = random.nextDouble(0.18, 0.34).toFloat(),
            noise = if (razor) random.nextDouble(0.76, 0.94).toFloat() else random.nextDouble(0.58, 0.78).toFloat(),
            toneHz = random.nextDouble(8800.0, 14500.0).toFloat(),
            drive = random.nextDouble(0.24, 0.48).toFloat(),
            driveCharacter = DriveCharacter.WAVEFOLD,
            snareSnappy = random.nextDouble(0.78, 0.96).toFloat(),
            transientPunch = random.nextDouble(0.45, 0.78).toFloat(),
            velocityTone = 0.48f,
            velocityAttack = 0.22f,
            seed = seed
        )
    }
    KitFlavor.DUBSTEP_BROSTEP -> {
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(185.0, 225.0).toFloat(),
            decayMs = random.nextDouble(145.0, 235.0).toFloat(),
            sweep = random.nextDouble(0.28, 0.46).toFloat(),
            noise = random.nextDouble(0.84, 0.98).toFloat(),
            toneHz = random.nextDouble(9200.0, 15200.0).toFloat(),
            drive = random.nextDouble(0.36, 0.64).toFloat(),
            driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
            snareSnappy = random.nextDouble(0.84, 0.98).toFloat(),
            transientPunch = random.nextDouble(0.55, 0.88).toFloat(),
            velocityTone = 0.48f,
            velocityAttack = 0.22f,
            seed = seed
        )
    }
    KitFlavor.SYNTH_FUNK_LINN -> {
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(175.0, 220.0).toFloat(),
            decayMs = random.nextDouble(115.0, 185.0).toFloat(),
            sweep = random.nextDouble(0.16, 0.30).toFloat(),
            noise = random.nextDouble(0.72, 0.90).toFloat(),
            toneHz = random.nextDouble(7200.0, 11800.0).toFloat(),
            drive = random.nextDouble(0.20, 0.42).toFloat(),
            driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
            vintageMode = VintageMode.VINTAGE_12BIT,
            snareSnappy = random.nextDouble(0.72, 0.92).toFloat(),
            velocityTone = 0.48f,
            velocityAttack = 0.22f,
            seed = seed
        )
    }
    KitFlavor.TECH_HOUSE_GROOVE -> {
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(195.0, 255.0).toFloat(),
            decayMs = random.nextDouble(85.0, 145.0).toFloat(),
            sweep = random.nextDouble(0.14, 0.28).toFloat(),
            noise = random.nextDouble(0.70, 0.88).toFloat(),
            toneHz = random.nextDouble(8200.0, 13200.0).toFloat(),
            drive = random.nextDouble(0.18, 0.38).toFloat(),
            driveCharacter = DriveCharacter.TAPE_WARMTH,
            snareSnappy = random.nextDouble(0.74, 0.92).toFloat(),
            velocityTone = 0.48f,
            velocityAttack = 0.22f,
            seed = seed
        )
    }
    KitFlavor.DISCO_BOOGIE -> {
        val studioDry = random.nextBoolean()
        DrumPatch(
            voice = voice,
            pitchHz = if (studioDry) random.nextDouble(185.0, 230.0).toFloat() else random.nextDouble(150.0, 190.0).toFloat(),
            decayMs = if (studioDry) random.nextDouble(95.0, 145.0).toFloat() else random.nextDouble(145.0, 210.0).toFloat(),
            sweep = random.nextDouble(0.14, 0.28).toFloat(),
            noise = random.nextDouble(0.62, 0.84).toFloat(),
            toneHz = random.nextDouble(6500.0, 10500.0).toFloat(),
            drive = random.nextDouble(0.12, 0.28).toFloat(),
            driveCharacter = DriveCharacter.TAPE_WARMTH,
            snareSnappy = random.nextDouble(0.60, 0.88).toFloat(),
            analogDrift = random.nextDouble(0.18, 0.36).toFloat(),
            articulation = if (!studioDry && random.nextInt(4) == 0) VoiceArticulation.SLAP else VoiceArticulation.STANDARD,
            velocityTone = 0.48f,
            velocityAttack = 0.22f,
            seed = seed
        )
    }
    KitFlavor.GABBER_HARD -> {
        val noisyClang = random.nextBoolean()
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(175.0, 250.0).toFloat(),
            decayMs = random.nextDouble(130.0, 210.0).toFloat(),
            sweep = random.nextDouble(0.22, 0.42).toFloat(),
            noise = random.nextDouble(0.82, 0.96).toFloat(),
            toneHz = random.nextDouble(9000.0, 14800.0).toFloat(),
            drive = random.nextDouble(0.42, 0.72).toFloat(),
            driveCharacter = if (noisyClang) DriveCharacter.WAVEFOLD else DriveCharacter.TUBE_ASYMMETRIC,
            snareSnappy = random.nextDouble(0.80, 0.98).toFloat(),
            transientPunch = random.nextDouble(0.45, 0.78).toFloat(),
            velocityTone = 0.48f,
            velocityAttack = 0.22f,
            seed = seed
        )
    }
    KitFlavor.INDUSTRIAL_EBM -> {
        val gated = random.nextBoolean()
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(160.0, 225.0).toFloat(),
            decayMs = if (gated) random.nextDouble(150.0, 240.0).toFloat() else random.nextDouble(95.0, 145.0).toFloat(),
            sweep = random.nextDouble(0.16, 0.34).toFloat(),
            noise = random.nextDouble(0.74, 0.94).toFloat(),
            toneHz = random.nextDouble(7800.0, 13200.0).toFloat(),
            drive = random.nextDouble(0.32, 0.58).toFloat(),
            driveCharacter = DriveCharacter.WAVEFOLD,
            vintageMode = if (random.nextInt(3) == 0) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
            snareSnappy = random.nextDouble(0.75, 0.95).toFloat(),
            articulation = if (random.nextInt(4) == 0) VoiceArticulation.BACKWARD else VoiceArticulation.STANDARD,
            velocityTone = 0.48f,
            velocityAttack = 0.22f,
            seed = seed
        )
    }
    KitFlavor.MINIMAL_MICRO -> {
        val clicky = random.nextBoolean()
        DrumPatch(
            voice = voice,
            pitchHz = random.nextDouble(215.0, 290.0).toFloat(),
            decayMs = random.nextDouble(55.0, 105.0).toFloat(),
            sweep = random.nextDouble(0.10, 0.24).toFloat(),
            noise = if (clicky) random.nextDouble(0.45, 0.68).toFloat() else random.nextDouble(0.72, 0.88).toFloat(),
            toneHz = random.nextDouble(6200.0, 10200.0).toFloat(),
            drive = random.nextDouble(0.06, 0.20).toFloat(),
            snareSnappy = random.nextDouble(0.60, 0.88).toFloat(),
            attackMs = random.nextDouble(0.15, 0.45).toFloat(),
            articulation = if (clicky && random.nextBoolean()) VoiceArticulation.MUTED else VoiceArticulation.STANDARD,
            velocityTone = 0.48f,
            velocityAttack = 0.22f,
            seed = seed
        )
    }
    else -> DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(175.0, 215.0).toFloat(),
        decayMs = random.nextDouble(120.0, 170.0).toFloat(),
        noise = random.nextDouble(0.68, 0.82).toFloat(),
        toneHz = random.nextDouble(7500.0, 10500.0).toFloat(),
        drive = random.nextDouble(0.12, 0.25).toFloat(),
        snareSnappy = random.nextDouble(0.55, 0.85).toFloat(),
        velocityTone = 0.48f,
        velocityAttack = 0.22f,
        seed = seed
    )
        }
    }

    private fun randomClapPatch(targetFlavor: KitFlavor, seed: Int, random: Random): DrumPatch {
        val voice = DrumVoice.CLAP
        return run {
    val clapArche = random.nextInt(3)
    DrumPatch(
        voice = voice,
        pitchHz = when (clapArche) {
            0 -> random.nextDouble(240.0, 340.0).toFloat()
            1 -> random.nextDouble(330.0, 440.0).toFloat()
            else -> random.nextDouble(410.0, 560.0).toFloat()
        },
        decayMs = when (targetFlavor) {
            KitFlavor.NEO_SOUL, KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS, KitFlavor.MINIMAL_MICRO -> random.nextDouble(52.0, 96.0).toFloat()
            KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM -> random.nextDouble(62.0, 112.0).toFloat()
            KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.TECH_HOUSE_GROOVE -> random.nextDouble(75.0, 128.0).toFloat()
            KitFlavor.TRAP_DRILL, KitFlavor.DRILL_UK_SLIDE, KitFlavor.DNB_JUNGLE, KitFlavor.RAGE_HYPER -> random.nextDouble(85.0, 145.0).toFloat()
            KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON, KitFlavor.DISCO_BOOGIE, KitFlavor.SYNTH_FUNK_LINN -> random.nextDouble(95.0, 175.0).toFloat()
            KitFlavor.SYNTHWAVE_80S, KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.MIAMI_BASS, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM, KitFlavor.DUBSTEP_BROSTEP -> random.nextDouble(160.0, 265.0).toFloat()
            else -> random.nextDouble(110.0, 220.0).toFloat()
        },
        noise = random.nextDouble(0.82, 0.99).toFloat(),
        toneHz = when (targetFlavor) {
            KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.MINIMAL_MICRO -> random.nextDouble(4200.0, 7400.0).toFloat()
            KitFlavor.NEO_SOUL, KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS, KitFlavor.DANCEHALL_90S, KitFlavor.DISCO_BOOGIE, KitFlavor.SYNTH_FUNK_LINN -> random.nextDouble(5400.0, 9200.0).toFloat()
            KitFlavor.HOUSE_909, KitFlavor.TECH_HOUSE_GROOVE, KitFlavor.ACID_RAVE, KitFlavor.TRAP_DRILL, KitFlavor.DRILL_UK_SLIDE, KitFlavor.DUBSTEP_BROSTEP, KitFlavor.DNB_JUNGLE, KitFlavor.RAGE_HYPER, KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM, KitFlavor.MIAMI_BASS, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(7500.0, 13200.0).toFloat()
            else -> random.nextDouble(5500.0, 9800.0).toFloat()
        },
        drive = when (targetFlavor) {
            KitFlavor.RAGE_HYPER, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.BREAKCORE_IDM, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM, KitFlavor.DUBSTEP_BROSTEP -> random.nextDouble(0.32, 0.62).toFloat()
            KitFlavor.PHONK_DRIFT, KitFlavor.TRAP_DRILL, KitFlavor.DRILL_UK_SLIDE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.FOOTWORK_JUKE, KitFlavor.MIAMI_BASS, KitFlavor.SYNTH_FUNK_LINN -> random.nextDouble(0.22, 0.45).toFloat()
            else -> random.nextDouble(0.08, 0.28).toFloat()
        },
        driveCharacter = when {
            targetFlavor in setOf(KitFlavor.RAGE_HYPER, KitFlavor.BREAKCORE_IDM, KitFlavor.GABBER_HARD) -> DriveCharacter.WAVEFOLD
            targetFlavor == KitFlavor.INDUSTRIAL_EBM -> DriveCharacter.WAVEFOLD
            clapArche == 2 -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        },
        resonance = when (clapArche) {
            2 -> random.nextDouble(2.0, 4.2).toFloat()
            1 -> random.nextDouble(1.0, 2.2).toFloat()
            else -> random.nextDouble(0.6, 1.3).toFloat()
        },
        clapSpreadMs = when (targetFlavor) {
            KitFlavor.NEO_SOUL, KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS, KitFlavor.MINIMAL_MICRO -> random.nextDouble(4.5, 9.5).toFloat()
            KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT, KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM -> random.nextDouble(6.0, 13.5).toFloat()
            KitFlavor.BOOM_BAP, KitFlavor.WEST_COAST, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON, KitFlavor.DISCO_BOOGIE -> random.nextDouble(9.0, 18.0).toFloat()
            KitFlavor.HOUSE_909, KitFlavor.SYNTHWAVE_80S, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.MIAMI_BASS, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(14.0, 26.5).toFloat()
            else -> random.nextDouble(10.0, 24.0).toFloat()
        },
        analogDrift = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.SYNTHWAVE_80S, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) random.nextDouble(0.18, 0.42).toFloat() else random.nextDouble(0.04, 0.16).toFloat(),
        vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.PHONK_DRIFT, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
        articulation = if (clapArche == 0 && random.nextInt(4) == 0) VoiceArticulation.SLAP else VoiceArticulation.STANDARD,
        velocityTone = 0.35f,
        velocityAttack = 0.20f,
        seed = seed
    )
        }
    }

    private fun randomClosedHatPatch(targetFlavor: KitFlavor, seed: Int, random: Random): DrumPatch {
        val voice = DrumVoice.CLOSED_HAT
        return run {
    val hatArche = random.nextInt(3)
    DrumPatch(
        voice = voice,
        pitchHz = when (targetFlavor) {
            KitFlavor.ELECTRO_808, KitFlavor.TRAP_DRILL, KitFlavor.DRILL_UK_SLIDE, KitFlavor.UK_GARAGE, KitFlavor.RAGE_HYPER, KitFlavor.FOOTWORK_JUKE, KitFlavor.BAILE_FUNK, KitFlavor.GABBER_HARD -> random.nextDouble(355.0, 520.0).toFloat()
            KitFlavor.MINIMAL_MICRO -> random.nextDouble(410.0, 620.0).toFloat()
            KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS -> random.nextDouble(260.0, 380.0).toFloat()
            else -> random.nextDouble(290.0, 455.0).toFloat()
        },
        decayMs = when (targetFlavor) {
            KitFlavor.FOOTWORK_JUKE, KitFlavor.MINIMAL_MICRO -> random.nextDouble(11.0, 24.0).toFloat()
            KitFlavor.DRILL_UK_SLIDE -> random.nextDouble(14.0, 24.0).toFloat()
            KitFlavor.TRAP_DRILL, KitFlavor.DNB_JUNGLE, KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON -> random.nextDouble(16.0, 31.0).toFloat()
            KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE, KitFlavor.WEST_COAST, KitFlavor.SYNTH_FUNK_LINN -> random.nextDouble(22.0, 45.0).toFloat()
            KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.TECH_HOUSE_GROOVE, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(26.0, 56.0).toFloat()
            else -> random.nextDouble(20.0, 50.0).toFloat()
        },
        noise = when {
            targetFlavor in setOf(KitFlavor.LOFI_CHILL, KitFlavor.NEO_SOUL) -> random.nextDouble(0.35, 0.58).toFloat()
            hatArche == 2 -> random.nextDouble(0.45, 0.72).toFloat()
            else -> random.nextDouble(0.20, 0.44).toFloat()
        },
        toneHz = when (targetFlavor) {
            KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.AMAPIANO_LOG -> random.nextDouble(8400.0, 12800.0).toFloat()
            KitFlavor.PHONK_DRIFT, KitFlavor.SYNTHWAVE_80S, KitFlavor.DISCO_BOOGIE, KitFlavor.WEST_COAST, KitFlavor.SYNTH_FUNK_LINN -> random.nextDouble(10800.0, 15200.0).toFloat()
            KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.DRILL_UK_SLIDE, KitFlavor.ACID_RAVE, KitFlavor.BREAKCORE_IDM -> random.nextDouble(14500.0, 18000.0).toFloat()
            else -> random.nextDouble(12800.0, 17800.0).toFloat()
        },
        drive = when (targetFlavor) {
            KitFlavor.PHONK_DRIFT, KitFlavor.RAGE_HYPER, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM, KitFlavor.BREAKCORE_IDM -> random.nextDouble(0.22, 0.52).toFloat()
            else -> random.nextDouble(0.05, 0.25).toFloat()
        },
        driveCharacter = if (hatArche == 1 && targetFlavor in setOf(KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM, KitFlavor.RAGE_HYPER, KitFlavor.BREAKCORE_IDM)) DriveCharacter.WAVEFOLD else DriveCharacter.TAPE_WARMTH,
        resonance = when (hatArche) {
            2 -> random.nextDouble(1.8, 3.6).toFloat()
            else -> random.nextDouble(0.8, 1.8).toFloat()
        },
        noiseColorQ = random.nextDouble(0.8, 2.8).toFloat(),
        analogDrift = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.SYNTHWAVE_80S, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) random.nextDouble(0.20, 0.45).toFloat() else random.nextDouble(0.05, 0.22).toFloat(),
        vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.PHONK_DRIFT, KitFlavor.LOFI_CHILL, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
        articulation = if (hatArche == 0 && (targetFlavor in setOf(KitFlavor.DISCO_BOOGIE, KitFlavor.NEO_SOUL, KitFlavor.MINIMAL_MICRO) || random.nextInt(5) == 0)) VoiceArticulation.PEDAL else VoiceArticulation.STANDARD,
        velocityTone = 0.30f,
        velocityAttack = 0.15f,
        seed = seed
    )
        }
    }

    private fun randomOpenHatPatch(targetFlavor: KitFlavor, seed: Int, random: Random): DrumPatch {
        val voice = DrumVoice.OPEN_HAT
        return DrumPatch(
    voice = voice,
    pitchHz = random.nextDouble(300.0, 445.0).toFloat(),
    decayMs = when (targetFlavor) {
        KitFlavor.FOOTWORK_JUKE, KitFlavor.MINIMAL_MICRO -> random.nextDouble(115.0, 200.0).toFloat()
        KitFlavor.UK_GARAGE, KitFlavor.NEO_SOUL, KitFlavor.REGGAETON, KitFlavor.DISCO_BOOGIE -> random.nextDouble(145.0, 260.0).toFloat()
        KitFlavor.DNB_JUNGLE -> random.nextDouble(160.0, 290.0).toFloat()
        KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(280.0, 500.0).toFloat()
        else -> random.nextDouble(195.0, 420.0).toFloat()
    },
    noise = random.nextDouble(0.36, 0.70).toFloat(),
    toneHz = when (targetFlavor) {
        KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(9000.0, 12800.0).toFloat()
        else -> random.nextDouble(12800.0, 17600.0).toFloat()
    },
    drive = when (targetFlavor) {
        KitFlavor.PHONK_DRIFT, KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(0.20, 0.44).toFloat()
        else -> random.nextDouble(0.08, 0.24).toFloat()
    },
    resonance = random.nextDouble(0.9, 2.6).toFloat(),
    noiseColorQ = random.nextDouble(0.8, 2.4).toFloat(),
    vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.PHONK_DRIFT, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
    velocityTone = 0.32f,
    velocityAttack = 0.18f,
    seed = seed
)
    }

    private fun randomTomPatch(targetFlavor: KitFlavor, seed: Int, random: Random): DrumPatch {
        val voice = DrumVoice.TOM
        return run {
    val tomArche = random.nextInt(3)
    DrumPatch(
        voice = voice,
        pitchHz = when (targetFlavor) {
            KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.REGGAETON, KitFlavor.AFROBEATS -> random.nextDouble(105.0, 225.0).toFloat()
            KitFlavor.AMAPIANO_LOG -> random.nextDouble(82.0, 155.0).toFloat()
            KitFlavor.DISCO_BOOGIE -> random.nextDouble(120.0, 250.0).toFloat()
            else -> random.nextDouble(72.0, 195.0).toFloat()
        },
        decayMs = when (targetFlavor) {
            KitFlavor.DNB_JUNGLE, KitFlavor.TRAP_DRILL, KitFlavor.UK_GARAGE, KitFlavor.FOOTWORK_JUKE, KitFlavor.REGGAETON, KitFlavor.BREAKCORE_IDM, KitFlavor.MINIMAL_MICRO -> random.nextDouble(105.0, 195.0).toFloat()
            KitFlavor.SYNTHWAVE_80S, KitFlavor.HOUSE_909, KitFlavor.ACID_RAVE, KitFlavor.MIAMI_BASS, KitFlavor.DUB_REGGAE, KitFlavor.BAILE_FUNK, KitFlavor.AMAPIANO_LOG, KitFlavor.DISCO_BOOGIE, KitFlavor.GABBER_HARD -> random.nextDouble(215.0, 380.0).toFloat()
            else -> random.nextDouble(160.0, 330.0).toFloat()
        },
        sweep = when {
            targetFlavor in setOf(KitFlavor.SYNTHWAVE_80S, KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS, KitFlavor.ACID_RAVE, KitFlavor.JERSEY_CLUB, KitFlavor.BAILE_FUNK, KitFlavor.FOOTWORK_JUKE, KitFlavor.DISCO_BOOGIE) || tomArche == 2 -> random.nextDouble(0.46, 0.78).toFloat()
            else -> random.nextDouble(0.22, 0.50).toFloat()
        },
        noise = random.nextDouble(0.01, 0.06).toFloat(),
        toneHz = random.nextDouble(1800.0, 4800.0).toFloat(),
        drive = if (targetFlavor in setOf(KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.RAGE_HYPER, KitFlavor.BAILE_FUNK, KitFlavor.BREAKCORE_IDM, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM)) random.nextDouble(0.24, 0.52).toFloat() else random.nextDouble(0.08, 0.26).toFloat(),
        driveCharacter = if (tomArche == 1) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
        pitchDecayMs = random.nextDouble(16.0, 38.0).toFloat(),
        resonance = random.nextDouble(0.8, 2.4).toFloat(),
        analogDrift = if (targetFlavor in setOf(KitFlavor.SYNTHWAVE_80S, KitFlavor.LOFI_CHILL, KitFlavor.NEO_SOUL, KitFlavor.AFROBEATS, KitFlavor.DISCO_BOOGIE)) random.nextDouble(0.20, 0.42).toFloat() else 0f,
        vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.SYNTHWAVE_80S, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
        velocityTone = 0.40f,
        velocityAttack = 0.25f,
        seed = seed
    )
        }
    }

    private fun randomCowbellPatch(targetFlavor: KitFlavor, seed: Int, random: Random): DrumPatch {
        val voice = DrumVoice.COWBELL
        return run {
    val bellArche = random.nextInt(3)
    DrumPatch(
        voice = voice,
        pitchHz = when (targetFlavor) {
            KitFlavor.PHONK_DRIFT, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.BREAKCORE_IDM, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(560.0, 900.0).toFloat()
            KitFlavor.BAILE_FUNK, KitFlavor.REGGAETON, KitFlavor.MIAMI_BASS, KitFlavor.DISCO_BOOGIE -> random.nextDouble(520.0, 780.0).toFloat()
            else -> random.nextDouble(460.0, 700.0).toFloat()
        },
        decayMs = when (bellArche) {
            0 -> random.nextDouble(52.0, 96.0).toFloat()
            1 -> random.nextDouble(95.0, 155.0).toFloat()
            else -> random.nextDouble(125.0, 210.0).toFloat()
        },
        sweep = random.nextDouble(0.01, 0.09).toFloat(),
        noise = random.nextDouble(0.01, 0.05).toFloat(),
        toneHz = random.nextDouble(7200.0, 12800.0).toFloat(),
        drive = when (targetFlavor) {
            KitFlavor.PHONK_DRIFT, KitFlavor.RAGE_HYPER, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.BAILE_FUNK, KitFlavor.FOOTWORK_JUKE, KitFlavor.BREAKCORE_IDM, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(0.32, 0.68).toFloat()
            else -> random.nextDouble(0.12, 0.36).toFloat()
        },
        driveCharacter = if (bellArche == 2) DriveCharacter.WAVEFOLD else DriveCharacter.TAPE_WARMTH,
        bellRatio = when {
            targetFlavor in setOf(KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.BREAKCORE_IDM, KitFlavor.INDUSTRIAL_EBM) || bellArche == 2 -> random.nextDouble(1.52, 1.88).toFloat()
            bellArche == 0 -> random.nextDouble(1.36, 1.52).toFloat()
            else -> random.nextDouble(1.44, 1.66).toFloat()
        },
        bellDamping = when (targetFlavor) {
            KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.AFROBEATS, KitFlavor.MINIMAL_MICRO -> random.nextDouble(0.35, 0.78).toFloat()
            KitFlavor.FOOTWORK_JUKE, KitFlavor.BAILE_FUNK, KitFlavor.MIAMI_BASS -> random.nextDouble(0.0, 0.28).toFloat()
            else -> random.nextDouble(0.05, 0.58).toFloat()
        },
        resonance = random.nextDouble(0.8, 2.8).toFloat(),
        velocityTone = 0.25f,
        velocityAttack = 0.12f,
        seed = seed
    )
        }
    }

    private fun randomRimshotPatch(targetFlavor: KitFlavor, seed: Int, random: Random): DrumPatch {
        val voice = DrumVoice.RIMSHOT
        return run {
    val rimArche = random.nextInt(3)
    DrumPatch(
        voice = voice,
        pitchHz = when (targetFlavor) {
            KitFlavor.UK_GARAGE, KitFlavor.HOUSE_909, KitFlavor.TRAP_DRILL, KitFlavor.BAILE_FUNK, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE -> random.nextDouble(410.0, 585.0).toFloat()
            KitFlavor.DUB_REGGAE -> random.nextDouble(380.0, 505.0).toFloat()
            KitFlavor.MINIMAL_MICRO, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(460.0, 680.0).toFloat()
            else -> random.nextDouble(325.0, 470.0).toFloat()
        },
        decayMs = when (targetFlavor) {
            KitFlavor.UK_GARAGE, KitFlavor.DNB_JUNGLE, KitFlavor.NEO_SOUL, KitFlavor.DANCEHALL_90S, KitFlavor.REGGAETON, KitFlavor.MINIMAL_MICRO -> random.nextDouble(28.0, 64.0).toFloat()
            else -> random.nextDouble(44.0, 92.0).toFloat()
        },
        sweep = random.nextDouble(0.10, 0.34).toFloat(),
        noise = random.nextDouble(0.10, 0.32).toFloat(),
        toneHz = random.nextDouble(3800.0, 7400.0).toFloat(),
        drive = when (targetFlavor) {
            KitFlavor.PHONK_DRIFT, KitFlavor.WEST_COAST, KitFlavor.RAGE_HYPER, KitFlavor.BAILE_FUNK, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(0.22, 0.48).toFloat()
            else -> random.nextDouble(0.08, 0.26).toFloat()
        },
        attackMs = random.nextDouble(0.12, 0.42).toFloat(),
        resonance = random.nextDouble(0.8, 2.5).toFloat(),
        vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
        articulation = when (rimArche) {
            1 -> VoiceArticulation.SIDESTICK
            2 -> VoiceArticulation.SLAP
            else -> VoiceArticulation.STANDARD
        },
        velocityTone = 0.38f,
        velocityAttack = 0.15f,
        seed = seed
    )
        }
    }

    private fun randomShakerPatch(targetFlavor: KitFlavor, seed: Int, random: Random): DrumPatch {
        val voice = DrumVoice.SHAKER
        return run {
    val shakerArche = random.nextInt(3)
    DrumPatch(
        voice = voice,
        pitchHz = random.nextDouble(6800.0, 11800.0).toFloat(),
        decayMs = when (targetFlavor) {
            KitFlavor.TRAP_DRILL, KitFlavor.DNB_JUNGLE, KitFlavor.UK_GARAGE, KitFlavor.FOOTWORK_JUKE, KitFlavor.MINIMAL_MICRO -> random.nextDouble(36.0, 76.0).toFloat()
            KitFlavor.HOUSE_909, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE -> random.nextDouble(72.0, 140.0).toFloat()
            else -> random.nextDouble(52.0, 112.0).toFloat()
        },
        noise = random.nextDouble(0.88, 0.99).toFloat(),
        toneHz = when (targetFlavor) {
            KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(8400.0, 12200.0).toFloat()
            else -> random.nextDouble(11400.0, 16800.0).toFloat()
        },
        drive = random.nextDouble(0.04, 0.20).toFloat(),
        attackMs = when {
            targetFlavor in setOf(KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL) || shakerArche == 2 -> random.nextDouble(10.0, 24.0).toFloat()
            shakerArche == 0 -> random.nextDouble(1.8, 5.5).toFloat()
            else -> random.nextDouble(5.0, 12.0).toFloat()
        },
        resonance = random.nextDouble(0.8, 2.4).toFloat(),
        vintageMode = if (targetFlavor in setOf(KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
        velocityTone = 0.28f,
        velocityAttack = 0.35f,
        seed = seed
    )
        }
    }

    private fun randomCymbalPatch(targetFlavor: KitFlavor, seed: Int, random: Random): DrumPatch {
        val voice = DrumVoice.CYMBAL
        return run {
    val cymArche = random.nextInt(3)
    DrumPatch(
        voice = voice,
        pitchHz = when (cymArche) {
            0 -> random.nextDouble(3400.0, 4400.0).toFloat()
            1 -> random.nextDouble(4300.0, 5600.0).toFloat()
            else -> random.nextDouble(5200.0, 6800.0).toFloat()
        },
        decayMs = when (targetFlavor) {
            KitFlavor.FOOTWORK_JUKE, KitFlavor.MINIMAL_MICRO -> random.nextDouble(220.0, 390.0).toFloat()
            KitFlavor.DNB_JUNGLE, KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.DISCO_BOOGIE -> random.nextDouble(280.0, 480.0).toFloat()
            else -> random.nextDouble(380.0, 600.0).toFloat()
        },
        noise = random.nextDouble(0.42, 0.78).toFloat(),
        toneHz = when (targetFlavor) {
            KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL -> random.nextDouble(8800.0, 12600.0).toFloat()
            else -> random.nextDouble(12400.0, 17200.0).toFloat()
        },
        drive = when (targetFlavor) {
            KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> random.nextDouble(0.22, 0.44).toFloat()
            else -> random.nextDouble(0.08, 0.24).toFloat()
        },
        attackMs = if (cymArche == 1) random.nextDouble(1.2, 4.5).toFloat() else random.nextDouble(0.3, 0.9).toFloat(),
        resonance = random.nextDouble(0.8, 2.5).toFloat(),
        noiseColorQ = random.nextDouble(0.8, 2.2).toFloat(),
        vintageMode = if (targetFlavor in setOf(KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.PHONK_DRIFT, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.DISCO_BOOGIE)) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT,
        articulation = if (cymArche == 0 && (targetFlavor in setOf(KitFlavor.DISCO_BOOGIE, KitFlavor.NEO_SOUL, KitFlavor.MINIMAL_MICRO) || random.nextInt(3) == 0)) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
        velocityTone = 0.34f,
        velocityAttack = 0.20f,
        seed = seed
    )
        }
    }

    private fun randomPercPatch(targetFlavor: KitFlavor, seed: Int, random: Random): DrumPatch {
        val voice = DrumVoice.PERC
        val mode = when (targetFlavor) {
            KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT, KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB, KitFlavor.MINIMAL_MICRO -> if (random.nextBoolean()) PercMode.WOODBLOCK else PercMode.AGOGO
            KitFlavor.BOOM_BAP, KitFlavor.REGGAETON, KitFlavor.DISCO_BOOGIE -> if (random.nextBoolean()) PercMode.CONGA else PercMode.WOODBLOCK
            KitFlavor.LOFI_CHILL, KitFlavor.NEO_SOUL -> PercMode.CONGA
            KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.BAILE_FUNK -> if (random.nextBoolean()) PercMode.CONGA else PercMode.AGOGO
            KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> if (random.nextInt(3) == 0) PercMode.WOODBLOCK else PercMode.AGOGO
            KitFlavor.ELECTRO_808, KitFlavor.DNB_JUNGLE, KitFlavor.FOOTWORK_JUKE -> PercMode.WOODBLOCK
            KitFlavor.HOUSE_909 -> if (random.nextBoolean()) PercMode.CONGA else PercMode.AGOGO
            else -> PercMode.entries[random.nextInt(PercMode.entries.size)]
        }
        val percArche = random.nextInt(3)
        return DrumPatch(
            voice = voice,
            pitchHz = when (mode) {
                PercMode.CONGA -> random.nextDouble(185.0, 345.0).toFloat()
                PercMode.WOODBLOCK -> random.nextDouble(390.0, 820.0).toFloat()
                PercMode.AGOGO -> random.nextDouble(540.0, 940.0).toFloat()
            },
            decayMs = when (mode) {
                PercMode.CONGA -> random.nextDouble(160.0, 340.0).toFloat()
                PercMode.WOODBLOCK -> random.nextDouble(58.0, 148.0).toFloat()
                PercMode.AGOGO -> random.nextDouble(125.0, 260.0).toFloat()
            },
            sweep = random.nextDouble(0.16, 0.64).toFloat(),
            noise = random.nextDouble(0.02, 0.12).toFloat(),
            toneHz = random.nextDouble(2800.0, 7400.0).toFloat(),
            drive = if (targetFlavor in setOf(KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM)) random.nextDouble(0.25, 0.56).toFloat() else random.nextDouble(0.10, 0.30).toFloat(),
            driveCharacter = if (percArche == 2) DriveCharacter.WAVEFOLD else DriveCharacter.TAPE_WARMTH,
            resonance = random.nextDouble(0.9, 2.8).toFloat(),
            attackMs = random.nextDouble(0.18, 0.55).toFloat(),
            percMode = mode,
            articulation = when (percArche) {
                1 -> VoiceArticulation.MUTED
                2 -> VoiceArticulation.SLAP
                else -> VoiceArticulation.STANDARD
            },
            velocityTone = 0.36f,
            velocityAttack = 0.18f,
            seed = seed
        )
    }

    private fun enrichPatch(
        voice: DrumVoice,
        rawPatch: DrumPatch,
        targetFlavor: KitFlavor,
        random: Random
    ): DrumPatch {
        val enriched = when (voice) {
            DrumVoice.KICK -> {
                val bridge = when (targetFlavor) {
                    KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS, KitFlavor.TRAP_DRILL, KitFlavor.BOOM_BAP,
                    KitFlavor.WEST_COAST, KitFlavor.PHONK_DRIFT, KitFlavor.FOOTWORK_JUKE, KitFlavor.DISCO_BOOGIE ->
                        random.nextDouble(0.45, 0.82).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.DNB_JUNGLE,
                    KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM ->
                        random.nextDouble(0.08, 0.28).toFloat()
                    else -> random.nextDouble(0.22, 0.52).toFloat()
                }
                val fEnv = if (targetFlavor in setOf(
                        KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.RAGE_HYPER,
                        KitFlavor.SYNTHWAVE_80S, KitFlavor.DNB_JUNGLE, KitFlavor.BAILE_FUNK,
                        KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM
                    ) || random.nextInt(3) == 0
                ) random.nextDouble(10.0, 22.0).toFloat() else 0f
                val fDec = random.nextDouble(20.0, 52.0).toFloat()
                val res = if (fEnv > 0f) random.nextDouble(1.1, 2.4).toFloat() else rawPatch.resonance
                val allowExtreme = targetFlavor in setOf(
                    KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.BREAKCORE_IDM,
                    KitFlavor.PHONK_DRIFT, KitFlavor.INDUSTRIAL_EBM
                )
                val cleanDriveChar = if (!allowExtreme && rawPatch.driveCharacter == DriveCharacter.WAVEFOLD) DriveCharacter.TUBE_ASYMMETRIC else rawPatch.driveCharacter
                val cleanVintage = if (!allowExtreme && rawPatch.vintageMode == VintageMode.LOFI_8BIT) VintageMode.VINTAGE_12BIT else rawPatch.vintageMode
                rawPatch.copy(
                    noise = rawPatch.noise.coerceAtMost(0.035f),
                    toneHz = rawPatch.toneHz.coerceAtMost(if (allowExtreme) 7500f else 4200f),
                    drive = rawPatch.drive.coerceAtMost(if (allowExtreme) 0.94f else 0.76f),
                    driveCharacter = cleanDriveChar,
                    vintageMode = cleanVintage,
                    bridgeMix = bridge,
                    filterEnvSemi = fEnv,
                    filterDecayMs = fDec,
                    resonance = res
                )
            }
            DrumVoice.SNARE -> {
                val bridge = when (targetFlavor) {
                    KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS, KitFlavor.TRAP_DRILL, KitFlavor.FOOTWORK_JUKE ->
                        random.nextDouble(0.45, 0.72).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM ->
                        random.nextDouble(0.16, 0.36).toFloat()
                    else -> random.nextDouble(0.24, 0.55).toFloat()
                }
                val nColorQ = random.nextDouble(1.0, 2.6).toFloat()
                val fEnv = if (targetFlavor in setOf(KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER, KitFlavor.DNB_JUNGLE, KitFlavor.ACID_RAVE, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM) || random.nextInt(4) == 0) {
                    random.nextDouble(8.0, 18.0).toFloat()
                } else 0f
                val allowExtreme = targetFlavor in setOf(
                    KitFlavor.RAGE_HYPER, KitFlavor.GABBER_HARD, KitFlavor.BREAKCORE_IDM,
                    KitFlavor.PHONK_DRIFT, KitFlavor.INDUSTRIAL_EBM
                )
                val cleanDriveChar = if (!allowExtreme && rawPatch.driveCharacter == DriveCharacter.WAVEFOLD) DriveCharacter.TUBE_ASYMMETRIC else rawPatch.driveCharacter
                val cleanVintage = if (!allowExtreme && rawPatch.vintageMode == VintageMode.LOFI_8BIT) VintageMode.VINTAGE_12BIT else rawPatch.vintageMode
                rawPatch.copy(
                    noise = rawPatch.noise.coerceAtMost(if (allowExtreme) 0.92f else 0.80f),
                    toneHz = rawPatch.toneHz.coerceAtMost(if (allowExtreme) 16000f else 12800f),
                    driveCharacter = cleanDriveChar,
                    vintageMode = cleanVintage,
                    bridgeMix = bridge,
                    noiseColorQ = nColorQ,
                    filterEnvSemi = fEnv,
                    filterDecayMs = random.nextDouble(28.0, 68.0).toFloat()
                )
            }
            DrumVoice.CLAP -> rawPatch.copy(
                noiseColorQ = random.nextDouble(1.4, 3.6).toFloat(),
                filterEnvSemi = random.nextDouble(6.0, 16.0).toFloat(),
                filterDecayMs = random.nextDouble(32.0, 78.0).toFloat()
            )
            DrumVoice.TOM -> {
                val bridge = when (targetFlavor) {
                    KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS, KitFlavor.FOOTWORK_JUKE, KitFlavor.TRAP_DRILL ->
                        random.nextDouble(0.48, 0.78).toFloat()
                    KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.GABBER_HARD ->
                        random.nextDouble(0.14, 0.32).toFloat()
                    else -> random.nextDouble(0.24, 0.50).toFloat()
                }
                val fEnv = if (targetFlavor in setOf(KitFlavor.SYNTHWAVE_80S, KitFlavor.HOUSE_909, KitFlavor.ELECTRO_808, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.DISCO_BOOGIE, KitFlavor.INDUSTRIAL_EBM) || random.nextInt(3) == 0) {
                    random.nextDouble(10.0, 24.0).toFloat()
                } else 0f
                rawPatch.copy(bridgeMix = bridge, filterEnvSemi = fEnv, filterDecayMs = random.nextDouble(35.0, 82.0).toFloat())
            }
            DrumVoice.PERC -> {
                val bridge = when (targetFlavor) {
                    KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS, KitFlavor.TRAP_DRILL, KitFlavor.FOOTWORK_JUKE ->
                        random.nextDouble(0.45, 0.75).toFloat()
                    else -> random.nextDouble(0.20, 0.48).toFloat()
                }
                rawPatch.copy(bridgeMix = bridge, noiseColorQ = random.nextDouble(1.0, 2.4).toFloat())
            }
            DrumVoice.SHAKER -> rawPatch.copy(
                noiseColorQ = random.nextDouble(1.3, 3.0).toFloat(),
                filterEnvSemi = if (random.nextInt(3) == 0) random.nextDouble(-10.0, 10.0).toFloat() else 0f
            )
            DrumVoice.COWBELL, DrumVoice.RIMSHOT -> rawPatch.copy(
                filterEnvSemi = if (random.nextInt(3) == 0) random.nextDouble(6.0, 16.0).toFloat() else 0f,
                filterDecayMs = random.nextDouble(25.0, 60.0).toFloat()
            )
            else -> rawPatch
        }
        return enriched.validated()
    }
}
