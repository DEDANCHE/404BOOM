package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/**
 * 16-pad FM drum & percussion kit generator for `[FM]` ([FmDrumSynth]).
 */
internal object FmKitGenerator {
    fun randomPatch(
        voice: DrumVoice,
        genre: FmDrumGenre = FmDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default
    ): FmDrumPatch {
        val targetGenre = FmDrumSynth.resolveGenre(genre, random)
        val kit = generateRandomFmKit(
            genre = targetGenre,
            rootNote = rootNote,
            scale = scale,
            random = random,
            activePadIndices = emptySet()
        )
        val matching = kit.mapNotNull { it.fmPatch }.filter { it.voice == voice }
        if (matching.isNotEmpty()) {
            return matching[random.nextInt(matching.size)]
        }
        if (targetGenre == FmDrumGenre.BELE || targetGenre == FmDrumGenre.GWO_KA) {
            val patches = kit.mapNotNull { it.fmPatch }
            val body = patches.firstOrNull { it.voice == DrumVoice.TOM } ?: patches.first()
            val perc = patches.firstOrNull { it.voice == DrumVoice.PERC } ?: body
            val shaker = patches.firstOrNull { it.voice == DrumVoice.SHAKER } ?: perc
            val nextSeed = (random.nextLong() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
            val patch = when (voice) {
                DrumVoice.KICK -> body.copy(
                    voice = DrumVoice.KICK,
                    carrierHz = CaribbeanVoicing.semiJitter(
                        Sub808Synth.noteToHz(
                            MusicalScale.subKickMidiNote(36 + Math.floorMod(rootNote, 12))
                        ).toFloat(),
                        0.45,
                        random
                    ),
                    algorithm = FmAlgorithm.DUAL_CARRIER_1_2,
                    decayMs = random.nextDouble(115.0, 185.0).toFloat(),
                    mod1Ratio = random.nextDouble(1.0, 2.0).toFloat(),
                    mod1Index = random.nextDouble(1.2, 2.8).toFloat(),
                    mod1DecayMs = random.nextDouble(12.0, 28.0).toFloat(),
                    mod2Index = random.nextDouble(0.2, 0.8).toFloat(),
                    pitchSweepSemi = random.nextDouble(18.0, 30.0).toFloat(),
                    pitchDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
                    transientPunch = random.nextDouble(0.48, 0.68).toFloat(),
                    noiseMix = 0f,
                    seed = nextSeed
                )
                DrumVoice.SNARE, DrumVoice.CLAP -> perc.copy(
                    voice = voice,
                    carrierHz = random.nextDouble(175.0, 260.0).toFloat(),
                    algorithm = FmAlgorithm.Y_BRANCH_3_TO_12,
                    decayMs = if (voice == DrumVoice.CLAP) random.nextDouble(80.0, 145.0).toFloat() else random.nextDouble(105.0, 180.0).toFloat(),
                    mod1Index = random.nextDouble(2.2, 4.2).toFloat(),
                    mod1DecayMs = random.nextDouble(18.0, 42.0).toFloat(),
                    mod2Index = random.nextDouble(1.4, 3.2).toFloat(),
                    noiseMix = if (voice == DrumVoice.CLAP) random.nextDouble(0.58, 0.82).toFloat() else random.nextDouble(0.30, 0.52).toFloat(),
                    noiseDecayMs = random.nextDouble(45.0, 125.0).toFloat(),
                    transientPunch = random.nextDouble(0.28, 0.48).toFloat(),
                    seed = nextSeed
                )
                DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> shaker.copy(
                    voice = voice,
                    carrierHz = random.nextDouble(740.0, 1080.0).toFloat(),
                    decayMs = if (voice == DrumVoice.CLOSED_HAT) random.nextDouble(22.0, 48.0).toFloat() else random.nextDouble(220.0, 420.0).toFloat(),
                    mod1Index = random.nextDouble(3.0, 5.8).toFloat(),
                    mod2Index = random.nextDouble(2.0, 4.2).toFloat(),
                    noiseMix = random.nextDouble(0.52, 0.72).toFloat(),
                    noiseDecayMs = random.nextDouble(45.0, 300.0).toFloat(),
                    seed = nextSeed
                )
                DrumVoice.RIMSHOT -> perc.copy(
                    voice = DrumVoice.RIMSHOT,
                    carrierHz = random.nextDouble(420.0, 640.0).toFloat(),
                    decayMs = random.nextDouble(38.0, 92.0).toFloat(),
                    algorithm = FmAlgorithm.PARALLEL_23_1,
                    mod1Index = random.nextDouble(2.4, 5.0).toFloat(),
                    mod2Index = random.nextDouble(1.4, 3.2).toFloat(),
                    noiseMix = random.nextDouble(0.12, 0.28).toFloat(),
                    transientPunch = random.nextDouble(0.32, 0.52).toFloat(),
                    seed = nextSeed
                )
                DrumVoice.COWBELL -> perc.copy(
                    voice = DrumVoice.COWBELL,
                    carrierHz = random.nextDouble(430.0, 620.0).toFloat(),
                    decayMs = random.nextDouble(120.0, 260.0).toFloat(),
                    algorithm = FmAlgorithm.PARALLEL_23_1,
                    mod1Ratio = 1.481f,
                    mod1Index = random.nextDouble(1.8, 3.4).toFloat(),
                    mod2Ratio = 2.756f,
                    mod2Index = random.nextDouble(1.0, 2.2).toFloat(),
                    opDetuneCents = random.nextDouble(6.0, 12.0).toFloat(),
                    seed = nextSeed
                )
                DrumVoice.CYMBAL -> shaker.copy(
                    voice = DrumVoice.CYMBAL,
                    carrierHz = random.nextDouble(480.0, 860.0).toFloat(),
                    decayMs = random.nextDouble(260.0, 480.0).toFloat(),
                    mod1Index = random.nextDouble(3.6, 6.4).toFloat(),
                    mod2Index = random.nextDouble(2.0, 4.2).toFloat(),
                    noiseMix = random.nextDouble(0.24, 0.42).toFloat(),
                    noiseDecayMs = random.nextDouble(220.0, 420.0).toFloat(),
                    seed = nextSeed
                )
                DrumVoice.TOM -> body.copy(voice = voice, seed = nextSeed)
                DrumVoice.PERC -> perc.copy(voice = voice, seed = nextSeed)
                DrumVoice.SHAKER -> shaker.copy(
                    voice = voice,
                    carrierHz = random.nextDouble(760.0, 1180.0).toFloat(),
                    decayMs = random.nextDouble(65.0, 145.0).toFloat(),
                    mod1Ratio = random.nextDouble(2.4, 4.0).toFloat(),
                    mod1Index = random.nextDouble(1.0, 2.4).toFloat(),
                    mod2Index = random.nextDouble(0.3, 1.0).toFloat(),
                    noiseMix = random.nextDouble(0.54, 0.80).toFloat(),
                    noiseDecayMs = random.nextDouble(45.0, 130.0).toFloat(),
                    seed = nextSeed
                )
            }
            return patch.validated()
        }
        val fallbackKit = generateRandomFmKit(
            genre = FmDrumGenre.DANCEHALL_90S,
            rootNote = rootNote,
            scale = scale,
            random = random,
            activePadIndices = emptySet()
        )
        val fallback = fallbackKit.mapNotNull { it.fmPatch }.firstOrNull { it.voice == voice }
        return requireNotNull(fallback) { "No FM fallback for $voice in ${targetGenre.name}" }.validated()
    }


    fun generateRandomFmKit(
        genre: FmDrumGenre = FmDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        renderVersion: Int = FmDrumSynth.REFINED_VERSION,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = fmCancellation(checkCancelled)
        checked()
        val targetGenre = FmDrumSynth.resolveGenre(genre, random)
        if (targetGenre == FmDrumGenre.BELE || targetGenre == FmDrumGenre.GWO_KA) {
            val kitTuneMult = CaribbeanVoicing.semiJitter(CaribbeanVoicing.rootMultiplier(rootNote), 0.8, random)
            val drums = CaribbeanVoicing.specs(targetGenre == FmDrumGenre.BELE).mapIndexed { index, v ->
                checked()
                val decay = CaribbeanVoicing.jitter(v.decay, 0.22, random)
                val baseIdx = if (v.stroke == 1) 2.8f else if (v.kind == 0 && v.stroke == 2) 0.55f else 0.9f
                val carrierHz = if (v.kind == 0) {
                    CaribbeanVoicing.semiJitter(v.hz * kitTuneMult, 1.3, random)
                } else {
                    // Tibwa and chacha/tibwa voices keep their acoustic high register;
                    // only the membranophone bodies follow the kit root.
                    CaribbeanVoicing.semiJitter(v.hz, 1.3, random)
                }
                val patch = FmDrumPatch(
                    voice = if (v.kind == 0) DrumVoice.TOM else if (v.kind == 1) DrumVoice.PERC else DrumVoice.SHAKER,
                    carrierHz = carrierHz,
                    decayMs = decay,
                    algorithm = FmAlgorithm.DUAL_CARRIER_1_2,
                    mod1Ratio = CaribbeanVoicing.jitter(if (v.kind == 0) 1.59f else 2.76f, 0.14, random),
                    mod1Index = CaribbeanVoicing.jitter(baseIdx, 0.30, random),
                    mod1DecayMs = CaribbeanVoicing.jitter(if (v.kind == 0 && v.stroke == 2) 12f else 22f, 0.25, random),
                    mod2Index = CaribbeanVoicing.range(0.18, 0.62, random),
                    pitchSweepSemi = if (v.stroke == 3) CaribbeanVoicing.range(-7.0, -3.5, random) else CaribbeanVoicing.range(1.0, 4.0, random),
                    noiseMix = if (v.kind == 2) CaribbeanVoicing.range(0.54, 0.80, random) else CaribbeanVoicing.range(0.04, 0.16, random),
                    noiseDecayMs = decay * CaribbeanVoicing.range(0.38, 0.64, random),
                    drive = CaribbeanVoicing.range(0.04, 0.22, random),
                    articulation = when (v.stroke) {
                        1 -> VoiceArticulation.SLAP
                        2 -> VoiceArticulation.MUTED
                        3 -> VoiceArticulation.FORWARD
                        else -> VoiceArticulation.STANDARD
                    },
                    seed = random.nextInt(1, Int.MAX_VALUE)
                ).validated()
                val mg = if (v.kind == 2) ChokeGroups.HATS else 0
                KitPad(index, v.name, ShortArray(0), muteGroup = mg, fmPatch = patch)
            }
            return renderKit(drums, activePadIndices, renderVersion, checked)
        }
        val pads = ArrayList<KitPad>(16)

        val shortNoiseTail = targetGenre == FmDrumGenre.DANCEHALL_90S || targetGenre == FmDrumGenre.LOFI_TX81Z
        val vintage = when (targetGenre) {
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.DANCEHALL_90S -> VintageMode.VINTAGE_12BIT
            FmDrumGenre.LOFI_TX81Z -> if (random.nextBoolean()) VintageMode.LOFI_8BIT else VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (targetGenre) {
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.HYPER_ZAP -> DriveCharacter.WAVEFOLD
            FmDrumGenre.GABBER_DIST_FM -> if (random.nextBoolean()) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.WAVEFOLD
            FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.LIQUID_DNB, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.DANCEHALL_90S, FmDrumGenre.TRANCE_PSY_FM -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }
        val kickDriveChar = if (driveChar == DriveCharacter.WAVEFOLD) DriveCharacter.TUBE_ASYMMETRIC else driveChar
        val kickVintage = if (vintage == VintageMode.LOFI_8BIT) VintageMode.VINTAGE_12BIT else vintage

        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFF).toInt()
        fun <T> pick(vararg items: T): T = items[random.nextInt(items.size)]

        // Pad 01: Genre-Calibrated Key-Locked FM Sub Kick (multi-archetype)
        val subKickMidi = MusicalScale.subKickMidiNote(36 + Math.floorMod(rootNote, 12))
        val subKickBaseHz = Sub808Synth.noteToHz(subKickMidi).toFloat()
        val kickArche = random.nextInt(3)
        val kick1 = when (targetGenre) {
            FmDrumGenre.INDUSTRIAL_CLANG -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(220.0, 390.0).toFloat(),
                algorithm = pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12),
                modAttackMs = 0f,
                mod1Ratio = pick(1.0f, 1.5f, 2.0f),
                mod1Index = random.nextDouble(1.4, 2.8).toFloat(),
                mod1DecayMs = random.nextDouble(14.0, 28.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f),
                mod2Index = random.nextDouble(0.5, 1.3).toFloat(),
                mod2DecayMs = random.nextDouble(8.0, 16.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.SINE, FmOperatorWaveform.HALF_SINE),
                feedback = random.nextDouble(0.04, 0.16).toFloat(),
                pitchSweepSemi = random.nextDouble(18.0, 32.0).toFloat(),
                pitchDecayMs = random.nextDouble(16.0, 30.0).toFloat(),
                toneHz = random.nextDouble(1600.0, 3200.0).toFloat(),
                drive = random.nextDouble(0.24, 0.44).toFloat(),
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                transientPunch = 0.45f,
                transientIndexBoost = 0.38f,
                phaseStartDeg = 90f,
                vintageMode = kickVintage,
                seed = nextSeed()
            )
            FmDrumGenre.GABBER_DIST_FM -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(240.0, 440.0).toFloat(),
                algorithm = pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12),
                mod1Ratio = pick(1.0f, 1.5f, 2.0f),
                mod1Index = random.nextDouble(1.8, 3.4).toFloat(),
                mod1DecayMs = random.nextDouble(20.0, 40.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f),
                mod2Index = random.nextDouble(0.7, 1.6).toFloat(),
                mod2DecayMs = random.nextDouble(10.0, 22.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.SINE, FmOperatorWaveform.HALF_SINE),
                feedback = random.nextDouble(0.14, 0.34).toFloat(),
                pitchSweepSemi = random.nextDouble(24.0, 38.0).toFloat(),
                pitchDecayMs = random.nextDouble(24.0, 46.0).toFloat(),
                toneHz = random.nextDouble(2200.0, 4400.0).toFloat(),
                resonance = random.nextDouble(1.4, 2.6).toFloat(),
                filterEnvSemi = random.nextDouble(8.0, 18.0).toFloat(),
                filterDecayMs = random.nextDouble(35.0, 75.0).toFloat(),
                drive = random.nextDouble(0.48, 0.72).toFloat(),
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                transientPunch = random.nextDouble(0.45, 0.75).toFloat(),
                transientIndexBoost = 0.46f,
                phaseStartDeg = 90f,
                vintageMode = kickVintage,
                seed = nextSeed()
            )
            FmDrumGenre.AFRO_LOG_FM -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(180.0, 310.0).toFloat(),
                algorithm = pick(FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.Y_BRANCH_3_TO_12),
                mod1Ratio = pick(0.5f, 1.0f, 1.5f),
                mod1Index = random.nextDouble(1.5, 2.9).toFloat(),
                mod1DecayMs = random.nextDouble(28.0, 58.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f),
                mod2Index = random.nextDouble(0.5, 1.3).toFloat(),
                mod2DecayMs = random.nextDouble(10.0, 22.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.HALF_SINE, FmOperatorWaveform.SINE),
                feedback = random.nextDouble(0.06, 0.20).toFloat(),
                fbDecayMs = random.nextDouble(18.0, 36.0).toFloat(),
                pitchSweepSemi = random.nextDouble(12.0, 22.0).toFloat(),
                pitchDecayMs = random.nextDouble(16.0, 28.0).toFloat(),
                toneHz = random.nextDouble(1800.0, 3600.0).toFloat(),
                drive = random.nextDouble(0.18, 0.36).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientPunch = random.nextDouble(0.28, 0.48).toFloat(),
                transientIndexBoost = 0.30f,
                phaseStartDeg = 75f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.SY77_GARAGE -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(105.0, 165.0).toFloat(),
                algorithm = pick(FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.Y_BRANCH_3_TO_12),
                mod1Ratio = pick(1.0f, 1.5f, 2.0f),
                mod1Index = random.nextDouble(1.2, 2.4).toFloat(),
                mod1DecayMs = random.nextDouble(8.0, 16.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f),
                mod2Index = random.nextDouble(0.4, 1.1).toFloat(),
                mod2DecayMs = random.nextDouble(4.0, 9.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.SINE, FmOperatorWaveform.HALF_SINE),
                pitchSweepSemi = random.nextDouble(16.0, 26.0).toFloat(),
                pitchDecayMs = random.nextDouble(10.0, 18.0).toFloat(),
                toneHz = random.nextDouble(2200.0, 4200.0).toFloat(),
                drive = random.nextDouble(0.14, 0.30).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientPunch = random.nextDouble(0.25, 0.45).toFloat(),
                transientIndexBoost = 0.32f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.TRANCE_PSY_FM -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(135.0, 215.0).toFloat(),
                algorithm = FmAlgorithm.SERIAL_3_2_1,
                mod1Ratio = pick(1.0f, 2.0f),
                mod1Index = random.nextDouble(1.4, 2.8).toFloat(),
                mod1DecayMs = random.nextDouble(9.0, 17.0).toFloat(),
                mod2Ratio = 3.0f,
                mod2Index = random.nextDouble(0.5, 1.3).toFloat(),
                mod2DecayMs = random.nextDouble(4.0, 9.0).toFloat(),
                operatorWaveform = FmOperatorWaveform.SINE,
                pitchSweepSemi = random.nextDouble(26.0, 38.0).toFloat(),
                pitchDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
                toneHz = random.nextDouble(2600.0, 5200.0).toFloat(),
                resonance = random.nextDouble(1.5, 2.9).toFloat(),
                filterEnvSemi = random.nextDouble(12.0, 24.0).toFloat(),
                filterDecayMs = random.nextDouble(24.0, 50.0).toFloat(),
                drive = random.nextDouble(0.20, 0.38).toFloat(),
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                transientPunch = random.nextDouble(0.32, 0.56).toFloat(),
                transientIndexBoost = 0.46f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.LOFI_TX81Z -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(150.0, 260.0).toFloat(),
                algorithm = pick(FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.PARALLEL_23_1),
                mod1Ratio = pick(1.0f, 1.5f),
                mod1Index = random.nextDouble(1.0, 2.2).toFloat(),
                mod1DecayMs = random.nextDouble(12.0, 26.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f),
                mod2Index = random.nextDouble(0.25, 0.75).toFloat(),
                mod2DecayMs = random.nextDouble(5.0, 11.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.SINE, FmOperatorWaveform.HALF_SINE),
                feedback = random.nextDouble(0.04, 0.14).toFloat(),
                pitchSweepSemi = random.nextDouble(14.0, 22.0).toFloat(),
                pitchDecayMs = random.nextDouble(16.0, 28.0).toFloat(),
                toneHz = random.nextDouble(1300.0, 2500.0).toFloat(),
                drive = random.nextDouble(0.16, 0.30).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientPunch = random.nextDouble(0.20, 0.38).toFloat(),
                transientIndexBoost = 0.24f,
                phaseStartDeg = 60f,
                vintageMode = kickVintage,
                seed = nextSeed()
            )
            FmDrumGenre.LIQUID_DNB -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(115.0, 165.0).toFloat(),
                algorithm = if (kickArche == 0) FmAlgorithm.SERIAL_3_2_1 else FmAlgorithm.DUAL_CARRIER_1_2,
                mod1Ratio = pick(1.5f, 2.0f),
                mod1Index = random.nextDouble(2.0, 3.8).toFloat(),
                mod1DecayMs = random.nextDouble(10.0, 18.0).toFloat(),
                mod2Ratio = 4.0f,
                mod2Index = random.nextDouble(0.8, 1.8).toFloat(),
                mod2DecayMs = random.nextDouble(5.0, 10.0).toFloat(),
                pitchSweepSemi = random.nextDouble(22.0, 30.0).toFloat(),
                pitchDecayMs = random.nextDouble(14.0, 22.0).toFloat(),
                toneHz = random.nextDouble(3400.0, 5800.0).toFloat(),
                drive = random.nextDouble(0.22, 0.40).toFloat(),
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                transientPunch = 0.35f,
                transientIndexBoost = 0.36f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(220.0, 340.0).toFloat(),
                algorithm = FmAlgorithm.DUAL_CARRIER_1_2,
                mod1Ratio = pick(1.0f, 1.5f),
                mod1Index = random.nextDouble(1.0, 2.2).toFloat(),
                mod1DecayMs = random.nextDouble(16.0, 32.0).toFloat(),
                mod2Ratio = 2.0f,
                mod2Index = random.nextDouble(0.4, 1.1).toFloat(),
                mod2DecayMs = random.nextDouble(8.0, 16.0).toFloat(),
                pitchSweepSemi = random.nextDouble(14.0, 22.0).toFloat(),
                pitchDecayMs = random.nextDouble(22.0, 38.0).toFloat(),
                toneHz = random.nextDouble(1400.0, 2800.0).toFloat(),
                resonance = if (targetGenre == FmDrumGenre.DUB_TECHNO_STAB) 1.25f else 1.0f,
                filterEnvSemi = if (targetGenre == FmDrumGenre.DUB_TECHNO_STAB) 8f else 0f,
                filterDecayMs = 85f,
                drive = random.nextDouble(0.15, 0.30).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientIndexBoost = 0.12f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.DANCEHALL_90S -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(210.0, 330.0).toFloat(),
                algorithm = FmAlgorithm.DUAL_CARRIER_1_2,
                mod1Ratio = 1.5f,
                mod1Index = random.nextDouble(1.4, 2.5).toFloat(),
                mod1DecayMs = random.nextDouble(12.0, 22.0).toFloat(),
                mod2Ratio = 3.0f,
                mod2Index = random.nextDouble(0.35, 0.85).toFloat(),
                mod2DecayMs = random.nextDouble(6.0, 12.0).toFloat(),
                operatorWaveform = FmOperatorWaveform.HALF_SINE,
                feedback = random.nextDouble(0.04, 0.14).toFloat(),
                fbDecayMs = random.nextDouble(14.0, 26.0).toFloat(),
                pitchSweepSemi = random.nextDouble(18.0, 26.0).toFloat(),
                pitchDecayMs = random.nextDouble(18.0, 30.0).toFloat(),
                toneHz = random.nextDouble(2400.0, 4400.0).toFloat(),
                drive = random.nextDouble(0.18, 0.34).toFloat(),
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                transientPunch = random.nextDouble(0.24, 0.40).toFloat(),
                transientIndexBoost = 0.34f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            else -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(155.0, 305.0).toFloat(),
                algorithm = when {
                    targetGenre == FmDrumGenre.DIGITONE_CLUB -> FmAlgorithm.Y_BRANCH_3_TO_12
                    kickArche == 0 -> FmAlgorithm.Y_BRANCH_3_TO_12
                    kickArche == 1 -> FmAlgorithm.DUAL_CARRIER_1_2
                    else -> FmAlgorithm.SERIAL_3_2_1
                },
                mod1Ratio = if (targetGenre == FmDrumGenre.DIGITONE_CLUB) 1.0f else pick(1.0f, 1.5f, 2.0f),
                mod1Index = if (targetGenre == FmDrumGenre.DIGITONE_CLUB) random.nextDouble(2.1, 3.2).toFloat() else random.nextDouble(0.95, 2.3).toFloat(),
                mod1DecayMs = random.nextDouble(9.0, 22.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f, 4.0f),
                mod2Index = random.nextDouble(0.25, 0.85).toFloat(),
                mod2DecayMs = random.nextDouble(4.0, 11.0).toFloat(),
                op4Ratio = if (targetGenre == FmDrumGenre.DIGITONE_CLUB) 3.0f else pick(3.5f, 4.0f, 5.0f),
                op4Index = if (targetGenre == FmDrumGenre.DIGITONE_CLUB) 0.65f else random.nextDouble(0.12, 0.48).toFloat(),
                op4DecayMs = random.nextDouble(4.0, 9.0).toFloat(),
                operatorWaveform = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM) && kickArche == 2) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
                feedback = random.nextDouble(0.01, 0.12).toFloat(),
                fbDecayMs = random.nextDouble(12.0, 24.0).toFloat(),
                pitchSweepSemi = if (targetGenre == FmDrumGenre.HYPER_ZAP) random.nextDouble(24.0, 36.0).toFloat() else random.nextDouble(16.0, 27.0).toFloat(),
                pitchDecayMs = random.nextDouble(14.0, 28.0).toFloat(),
                filterEnvSemi = if (targetGenre == FmDrumGenre.DIGITONE_CLUB) 14f else 0f,
                resonance = if (targetGenre == FmDrumGenre.DIGITONE_CLUB) 1.45f else 1.0f,
                toneHz = random.nextDouble(1400.0, 3000.0).toFloat(),
                drive = random.nextDouble(0.10, 0.26).toFloat(),
                driveCharacter = kickDriveChar,
                transientPunch = random.nextDouble(0.18, 0.42).toFloat(),
                transientIndexBoost = if (targetGenre == FmDrumGenre.DIGITONE_CLUB) 0.52f else if (targetGenre == FmDrumGenre.HYPER_ZAP) 0.42f else 0.28f,
                phaseStartDeg = pick(45f, 65f, 90f),
                vintageMode = kickVintage,
                seed = nextSeed()
            )
        }.validated()
        val kick1Label = if (targetGenre == FmDrumGenre.AFRO_LOG_FM) "FMLog ${Sub808Synth.noteName(subKickMidi)}" else "FMKick ${Sub808Synth.noteName(subKickMidi)}"
        pads.add(KitPad(0, kick1Label, ShortArray(0), muteGroup = 0, fmPatch = kick1))

        // Pad 02: FM Zap / Laser / Punch Kick (scale-locked to 5th/root sub register)
        val extremeLaser = targetGenre in setOf(FmDrumGenre.GLITCH_IDM, FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM)
        val warmSubKick2 = targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z, FmDrumGenre.AFRO_LOG_FM)
        val kick2 = FmDrumPatch(
            voice = DrumVoice.KICK,
            carrierHz = percussionScaleHz(scale.fifthNote(subKickMidi), subKickMidi, scale, 48f, 78f),
            decayMs = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) random.nextDouble(190.0, 320.0).toFloat() else random.nextDouble(105.0, 220.0).toFloat(),
            algorithm = pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.DUAL_CARRIER_1_2),
            mod1Ratio = if (extremeLaser) pick(1.5f, 2.0f, 2.5f) else pick(0.5f, 1.0f, 1.5f, 2.0f),
            mod1Index = if (extremeLaser) random.nextDouble(1.4, 2.7).toFloat() else random.nextDouble(0.9, 2.1).toFloat(),
            mod1DecayMs = random.nextDouble(8.0, 18.0).toFloat(),
            mod2Ratio = pick(2.0f, 3.0f, 4.0f),
            mod2Index = random.nextDouble(0.2, 0.72).toFloat(),
            mod2DecayMs = random.nextDouble(4.0, 9.0).toFloat(),
            op4Ratio = 4.0f,
            op4Index = if (extremeLaser || targetGenre in setOf(FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.SY77_GARAGE)) random.nextDouble(0.22, 0.56).toFloat() else 0f,
            op4DecayMs = random.nextDouble(5.0, 10.0).toFloat(),
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.LOFI_TX81Z, FmDrumGenre.AFRO_LOG_FM)) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            feedback = random.nextDouble(0.02, 0.14).toFloat(),
            pitchSweepSemi = when {
                extremeLaser -> random.nextDouble(28.0, 37.0).toFloat()
                targetGenre == FmDrumGenre.GABBER_DIST_FM -> random.nextDouble(22.0, 32.0).toFloat()
                warmSubKick2 -> random.nextDouble(12.0, 20.0).toFloat()
                else -> random.nextDouble(19.0, 29.0).toFloat()
            },
            pitchDecayMs = random.nextDouble(10.0, 22.0).toFloat(),
            toneHz = if (warmSubKick2) random.nextDouble(1400.0, 2800.0).toFloat() else random.nextDouble(1800.0, 3600.0).toFloat(),
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) random.nextDouble(0.38, 0.62).toFloat() else random.nextDouble(0.12, 0.26).toFloat(),
            driveCharacter = kickDriveChar,
            transientPunch = random.nextDouble(0.22, 0.44).toFloat(),
            transientIndexBoost = if (extremeLaser) 0.48f else if (warmSubKick2) 0.22f else 0.36f,
            vintageMode = kickVintage,
            seed = nextSeed()
        ).validated()
        val kick2Name = when {
            targetGenre == FmDrumGenre.AFRO_LOG_FM -> "FM Talking Sub"
            targetGenre == FmDrumGenre.GABBER_DIST_FM -> "FM Crunch Kick"
            extremeLaser -> "FM Laser Kick"
            else -> "FM Zap Kick"
        }
        pads.add(KitPad(1, kick2Name, ShortArray(0), muteGroup = 0, fmPatch = kick2))

        // Pad 03: Genre-Calibrated FM Feedback Snare
        val snareArche = random.nextInt(3)
        val snare = when (targetGenre) {
            FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(180.0, 260.0).toFloat(),
                decayMs = random.nextDouble(115.0, 195.0).toFloat(),
                algorithm = if (targetGenre == FmDrumGenre.VOLCA_METALLIC) FmAlgorithm.PARALLEL_23_1 else pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12),
                modAttackMs = 0f,
                mod1Ratio = pick(1.414f, 1.732f, 2.21f),
                mod1FixedHz = if (targetGenre == FmDrumGenre.VOLCA_METALLIC) random.nextDouble(520.0, 920.0).toFloat() else 0f,
                mod1Index = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) random.nextDouble(3.2, 4.8).toFloat() else random.nextDouble(2.6, 4.6).toFloat(),
                mod1DecayMs = random.nextDouble(24.0, 54.0).toFloat(),
                mod2Ratio = if (targetGenre == FmDrumGenre.VOLCA_METALLIC) 2.73f else pick(4.15f, 5.14f),
                mod2Index = random.nextDouble(2.2, 4.2).toFloat(),
                mod2DecayMs = random.nextDouble(40.0, 86.0).toFloat(),
                op4Ratio = 6.82f,
                op4Index = random.nextDouble(1.0, 2.2).toFloat(),
                op4DecayMs = random.nextDouble(14.0, 30.0).toFloat(),
                operatorWaveform = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) FmOperatorWaveform.FEEDBACK_SAW else pick(FmOperatorWaveform.HALF_SINE, FmOperatorWaveform.FEEDBACK_SAW),
                feedback = if (targetGenre == FmDrumGenre.INDUSTRIAL_CLANG) random.nextDouble(0.62, 0.88).toFloat() else random.nextDouble(0.45, 0.78).toFloat(),
                fbDecayMs = random.nextDouble(34.0, 74.0).toFloat(),
                pitchSweepSemi = random.nextDouble(8.0, 15.0).toFloat(),
                pitchDecayMs = 12f,
                noiseMix = random.nextDouble(0.28, 0.48).toFloat(),
                noiseDecayMs = random.nextDouble(90.0, 155.0).toFloat(),
                noiseHpHz = 1800f,
                resonance = if (targetGenre == FmDrumGenre.VOLCA_METALLIC) 1.9f else 1.0f,
                toneHz = random.nextDouble(7400.0, 12500.0).toFloat(),
                drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) random.nextDouble(0.55, 0.80).toFloat() else random.nextDouble(0.22, 0.40).toFloat(),
                driveCharacter = if (targetGenre == FmDrumGenre.VOLCA_METALLIC) DriveCharacter.TAPE_WARMTH else driveChar,
                transientPunch = 0.35f,
                transientIndexBoost = 0.34f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.LOFI_TX81Z -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(160.0, 225.0).toFloat(),
                decayMs = random.nextDouble(110.0, 185.0).toFloat(),
                algorithm = pick(FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.SERIAL_3_2_1),
                mod1Ratio = pick(1.5f, 2.0f),
                mod1FixedHz = if (targetGenre == FmDrumGenre.PC98_ARCADE_FM) 420f else 0f,
                mod1Index = random.nextDouble(2.4, 4.4).toFloat(),
                mod1DecayMs = random.nextDouble(35.0, 72.0).toFloat(),
                mod2Ratio = pick(4.0f, 5.0f),
                mod2Index = random.nextDouble(2.4, 4.6).toFloat(),
                mod2DecayMs = random.nextDouble(45.0, 88.0).toFloat(),
                op4Ratio = 7.0f,
                op4Index = random.nextDouble(1.2, 2.8).toFloat(),
                op4DecayMs = random.nextDouble(14.0, 30.0).toFloat(),
                operatorWaveform = if (targetGenre == FmDrumGenre.PC98_ARCADE_FM) FmOperatorWaveform.FEEDBACK_SAW else FmOperatorWaveform.HALF_SINE,
                feedback = if (targetGenre == FmDrumGenre.PC98_ARCADE_FM) random.nextDouble(0.55, 0.82).toFloat() else random.nextDouble(0.32, 0.54).toFloat(),
                fbDecayMs = random.nextDouble(32.0, 70.0).toFloat(),
                pitchSweepSemi = random.nextDouble(8.0, 15.0).toFloat(),
                pitchDecayMs = 14f,
                noiseMix = random.nextDouble(0.42, 0.68).toFloat(),
                noiseDecayMs = random.nextDouble(105.0, 170.0).toFloat(),
                noiseHpHz = 1800f,
                toneHz = if (targetGenre == FmDrumGenre.LOFI_TX81Z) random.nextDouble(6200.0, 8800.0).toFloat() else 9800f,
                drive = random.nextDouble(0.20, 0.36).toFloat(),
                driveCharacter = driveChar,
                opDetuneCents = if (targetGenre == FmDrumGenre.PC98_ARCADE_FM) 12f else 4f,
                transientIndexBoost = 0.28f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.SY77_GARAGE, FmDrumGenre.AFRO_LOG_FM -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(195.0, 280.0).toFloat(),
                decayMs = random.nextDouble(75.0, 130.0).toFloat(),
                algorithm = pick(FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.PARALLEL_23_1),
                mod1Ratio = pick(1.593f, 2.0f, 2.41f),
                mod1Index = random.nextDouble(2.2, 4.2).toFloat(),
                mod1DecayMs = random.nextDouble(18.0, 42.0).toFloat(),
                mod2Ratio = pick(3.61f, 4.91f),
                mod2Index = random.nextDouble(1.8, 3.8).toFloat(),
                mod2DecayMs = random.nextDouble(28.0, 58.0).toFloat(),
                op4Ratio = 6.32f,
                op4Index = random.nextDouble(1.1, 2.4).toFloat(),
                op4DecayMs = random.nextDouble(12.0, 24.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.SINE, FmOperatorWaveform.HALF_SINE),
                feedback = random.nextDouble(0.32, 0.62).toFloat(),
                pitchSweepSemi = random.nextDouble(6.0, 14.0).toFloat(),
                pitchDecayMs = 10f,
                noiseMix = random.nextDouble(0.32, 0.56).toFloat(),
                noiseDecayMs = random.nextDouble(65.0, 118.0).toFloat(),
                noiseHpHz = 2400f,
                toneHz = random.nextDouble(7800.0, 12800.0).toFloat(),
                drive = random.nextDouble(0.16, 0.32).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientIndexBoost = 0.30f,
                articulation = if (snareArche == 2) VoiceArticulation.SLAP else VoiceArticulation.STANDARD,
                vintageMode = vintage,
                seed = nextSeed()
            )
            else -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(175.0, 255.0).toFloat(),
                decayMs = random.nextDouble(105.0, 190.0).toFloat(),
                algorithm = if (targetGenre in setOf(FmDrumGenre.LIQUID_DNB, FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.TRANCE_PSY_FM)) {
                    pick(FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.SERIAL_3_2_1)
                } else FmAlgorithm.SERIAL_3_2_1,
                mod1Ratio = pick(1.414f, 1.732f, 2.0f, 2.414f),
                mod1Index = random.nextDouble(1.8, 3.8).toFloat(),
                mod1DecayMs = random.nextDouble(22.0, 50.0).toFloat(),
                mod2Ratio = random.nextDouble(3.6, 6.4).toFloat(),
                mod2Index = random.nextDouble(1.6, 3.6).toFloat(),
                mod2DecayMs = random.nextDouble(36.0, 82.0).toFloat(),
                op4Ratio = pick(6.41f, 7.42f, 8.17f),
                op4Index = random.nextDouble(0.6, 1.8).toFloat(),
                op4DecayMs = random.nextDouble(12.0, 26.0).toFloat(),
                mod1FixedHz = if (snareArche == 2 && targetGenre != FmDrumGenre.DANCEHALL_90S) random.nextDouble(380.0, 820.0).toFloat() else 0f,
                operatorWaveform = when {
                    targetGenre in setOf(FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM) -> FmOperatorWaveform.HALF_SINE
                    snareArche == 1 -> FmOperatorWaveform.HALF_SINE
                    else -> FmOperatorWaveform.SINE
                },
                feedback = random.nextDouble(0.28, 0.62).toFloat(),
                fbDecayMs = random.nextDouble(30.0, 68.0).toFloat(),
                pitchSweepSemi = random.nextDouble(7.0, 14.0).toFloat(),
                pitchDecayMs = random.nextDouble(9.0, 18.0).toFloat(),
                noiseMix = random.nextDouble(0.32, 0.56).toFloat(),
                noiseDecayMs = random.nextDouble(85.0, 155.0).toFloat(),
                noiseHpHz = random.nextDouble(1350.0, 2350.0).toFloat(),
                toneHz = if (targetGenre == FmDrumGenre.DUB_TECHNO_STAB) random.nextDouble(4800.0, 7400.0).toFloat() else random.nextDouble(7200.0, 12200.0).toFloat(),
                resonance = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.TRANCE_PSY_FM)) 1.55f else 1.0f,
                filterEnvSemi = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.TRANCE_PSY_FM)) 12f else 0f,
                filterDecayMs = 75f,
                drive = random.nextDouble(0.16, 0.34).toFloat(),
                driveCharacter = kickDriveChar,
                transientPunch = 0.25f,
                transientIndexBoost = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL)) 0.12f else 0.28f,
                vintageMode = vintage,
                seed = nextSeed()
            )
        }.let { patch ->
            if (shortNoiseTail) patch.copy(noiseDecayMs = patch.noiseDecayMs * 0.70f) else patch
        }.validated()
        pads.add(KitPad(2, "FM Snare", ShortArray(0), muteGroup = 0, fmPatch = snare))

        // Pad 04: Genre-Calibrated FM Metallic Clap
        val clapArche = random.nextInt(3)
        val clap = FmDrumPatch(
            voice = DrumVoice.CLAP,
            carrierHz = when (targetGenre) {
                FmDrumGenre.LIQUID_DNB, FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM -> random.nextDouble(340.0, 470.0).toFloat()
                FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z -> random.nextDouble(235.0, 340.0).toFloat()
                else -> random.nextDouble(275.0, 425.0).toFloat()
            },
            decayMs = when (targetGenre) {
                FmDrumGenre.LIQUID_DNB, FmDrumGenre.SY77_GARAGE, FmDrumGenre.AFRO_LOG_FM -> random.nextDouble(80.0, 138.0).toFloat()
                FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL -> random.nextDouble(150.0, 250.0).toFloat()
                else -> random.nextDouble(110.0, 205.0).toFloat()
            },
            algorithm = when {
                targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM) -> FmAlgorithm.RING_MOD_12_3
                clapArche == 2 -> FmAlgorithm.Y_BRANCH_3_TO_12
                else -> FmAlgorithm.PARALLEL_23_1
            },
            mod1Ratio = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.LOFI_TX81Z)) pick(2.0f, 2.5f) else pick(2.756f, 3.14f),
            mod1Index = random.nextDouble(2.2, 4.6).toFloat(),
            mod1DecayMs = random.nextDouble(30.0, 68.0).toFloat(),
            mod2Ratio = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM)) 5.0f else pick(5.404f, 6.13f),
            mod2Index = random.nextDouble(1.6, 3.8).toFloat(),
            mod2DecayMs = random.nextDouble(36.0, 78.0).toFloat(),
            op4Ratio = 6.83f,
            op4Index = random.nextDouble(0.7, 1.8).toFloat(),
            op4DecayMs = random.nextDouble(16.0, 38.0).toFloat(),
            operatorWaveform = when {
                targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.LOFI_TX81Z) -> FmOperatorWaveform.HALF_SINE
                clapArche == 1 -> FmOperatorWaveform.HALF_SINE
                else -> FmOperatorWaveform.SINE
            },
            feedback = random.nextDouble(0.38, 0.72).toFloat(),
            fbDecayMs = random.nextDouble(38.0, 82.0).toFloat(),
            noiseMix = random.nextDouble(0.58, 0.84).toFloat(),
            noiseDecayMs = when (targetGenre) {
                FmDrumGenre.LIQUID_DNB, FmDrumGenre.SY77_GARAGE -> random.nextDouble(80.0, 132.0).toFloat()
                else -> random.nextDouble(105.0, 180.0).toFloat()
            } * (if (shortNoiseTail) 0.68f else 1f),
            noiseHpHz = random.nextDouble(1050.0, 1850.0).toFloat(),
            toneHz = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z)) 6400f else random.nextDouble(7200.0, 11800.0).toFloat(),
            resonance = if (clapArche == 2) random.nextDouble(1.3, 2.2).toFloat() else 1.0f,
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) random.nextDouble(0.28, 0.44).toFloat() else random.nextDouble(0.14, 0.30).toFloat(),
            driveCharacter = kickDriveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(3, "FM Clap", ShortArray(0), muteGroup = 0, fmPatch = clap))

        // Pad 05: Genre-Calibrated FM Closed Hat (Mute Group 1)
        val hatArche = random.nextInt(3)
        val isGrittyHat = targetGenre in setOf(
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC,
            FmDrumGenre.GABBER_DIST_FM, FmDrumGenre.PC98_ARCADE_FM
        )
        val hatClosed = FmDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            carrierHz = when (targetGenre) {
                FmDrumGenre.GLITCH_IDM, FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM -> random.nextDouble(840.0, 1220.0).toFloat()
                FmDrumGenre.LOFI_TX81Z, FmDrumGenre.AFRO_LOG_FM -> random.nextDouble(640.0, 880.0).toFloat()
                else -> random.nextDouble(740.0, 1080.0).toFloat()
            },
            decayMs = when (targetGenre) {
                FmDrumGenre.LIQUID_DNB, FmDrumGenre.HYPER_ZAP, FmDrumGenre.SY77_GARAGE -> random.nextDouble(18.0, 36.0).toFloat()
                FmDrumGenre.DUB_TECHNO_STAB -> random.nextDouble(28.0, 56.0).toFloat()
                else -> random.nextDouble(22.0, 48.0).toFloat()
            },
            algorithm = when {
                targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM) -> FmAlgorithm.RING_MOD_12_3
                hatArche == 2 -> FmAlgorithm.PARALLEL_23_1
                else -> FmAlgorithm.SERIAL_3_2_1
            },
            mod1Ratio = pick(2.756f, 3.1416f, 3.61f),
            mod1Index = if (isGrittyHat) random.nextDouble(4.4, 7.2).toFloat() else random.nextDouble(2.6, 5.0).toFloat(),
            mod1DecayMs = random.nextDouble(18.0, 40.0).toFloat(),
            mod2Ratio = if (targetGenre == FmDrumGenre.PC98_ARCADE_FM) 6.32f else pick(6.83f, 7.414f, 8.21f),
            mod2Index = if (isGrittyHat) random.nextDouble(3.6, 6.4).toFloat() else random.nextDouble(2.0, 4.2).toFloat(),
            mod2DecayMs = random.nextDouble(16.0, 36.0).toFloat(),
            op4Ratio = 9.17f,
            op4Index = if (isGrittyHat) random.nextDouble(1.8, 3.8).toFloat() else random.nextDouble(1.0, 2.4).toFloat(),
            op4DecayMs = random.nextDouble(14.0, 32.0).toFloat(),
            operatorWaveform = if (isGrittyHat) FmOperatorWaveform.ABS_SINE else FmOperatorWaveform.SINE,
            feedback = if (isGrittyHat) random.nextDouble(0.62, 0.85).toFloat() else random.nextDouble(0.38, 0.64).toFloat(),
            fbDecayMs = random.nextDouble(18.0, 42.0).toFloat(),
            noiseMix = if (isGrittyHat) random.nextDouble(0.38, 0.56).toFloat() else random.nextDouble(0.52, 0.72).toFloat(),
            noiseDecayMs = random.nextDouble(24.0, 48.0).toFloat(),
            noiseHpHz = random.nextDouble(6800.0, 9600.0).toFloat(),
            toneHz = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z)) random.nextDouble(8600.0, 10800.0).toFloat() else random.nextDouble(12400.0, 16200.0).toFloat(),
            attackMs = 0.4f,
            transientPunch = 0.24f,
            drive = if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) 0.24f else 0.08f,
            opDetuneCents = when (targetGenre) {
                FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> 9f
                FmDrumGenre.AMBIENT_BELL -> 7f
                else -> 5f
            },
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(4, "FM Closed Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, fmPatch = hatClosed))

        // Pad 06: FM Pedal Hat (Mute Group 1) - Foot-closed chick articulation
        val hatPedal = hatClosed.copy(
            articulation = VoiceArticulation.PEDAL,
            decayMs = random.nextDouble(46.0, 78.0).toFloat(),
            mod1Index = (hatClosed.mod1Index * 0.85f).coerceIn(1.8f, 5.5f),
            mod1DecayMs = random.nextDouble(24.0, 46.0).toFloat(),
            mod2DecayMs = random.nextDouble(22.0, 44.0).toFloat(),
            op4Index = (hatClosed.op4Index * 0.55f).coerceIn(0.6f, 2.6f),
            op4DecayMs = random.nextDouble(18.0, 38.0).toFloat(),
            fbDecayMs = random.nextDouble(26.0, 48.0).toFloat(),
            noiseMix = (hatClosed.noiseMix + 0.10f).coerceAtMost(0.80f),
            noiseDecayMs = random.nextDouble(44.0, 76.0).toFloat(),
            noiseHpHz = random.nextDouble(5600.0, 7800.0).toFloat(),
            pitchSweepSemi = -6f,
            pitchDecayMs = 18f,
            filterEnvSemi = -14f,
            filterDecayMs = 36f,
            attackMs = random.nextDouble(2.4, 4.2).toFloat(),
            transientPunch = 0.12f,
            toneHz = (hatClosed.toneHz * 0.84f).coerceIn(6800f, 14500f),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(5, "FM Pedal Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, fmPatch = hatPedal))

        // Pad 07: FM Open Hat (Mute Group 1) - Extended silky bronze shimmer & airy sizzle tail
        val hatOpen = hatClosed.copy(
            voice = DrumVoice.OPEN_HAT,
            decayMs = random.nextDouble(240.0, 430.0).toFloat(),
            mod1Index = (hatClosed.mod1Index * 0.82f).coerceIn(1.8f, 5.8f),
            mod1DecayMs = random.nextDouble(145.0, 260.0).toFloat(),
            mod2Index = (hatClosed.mod2Index * 0.84f).coerceIn(1.4f, 4.8f),
            mod2DecayMs = random.nextDouble(125.0, 235.0).toFloat(),
            op4DecayMs = random.nextDouble(105.0, 200.0).toFloat(),
            feedback = (hatClosed.feedback * 0.85f).coerceIn(0.28f, 0.72f),
            fbDecayMs = random.nextDouble(120.0, 225.0).toFloat(),
            noiseMix = (hatClosed.noiseMix + 0.12f).coerceAtMost(0.78f),
            noiseDecayMs = random.nextDouble(240.0, 440.0).toFloat(),
            noiseHpHz = random.nextDouble(5800.0, 8400.0).toFloat(),
            resonance = 1.15f,
            filterEnvSemi = 5f,
            filterDecayMs = 160f,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(6, "FM Open Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, fmPatch = hatOpen))

        // Pad 08: Glassy FM Rimshot / Timbale Rim / Micro-Click / Clack
        val isTimbaleRim = targetGenre == FmDrumGenre.DANCEHALL_90S
        val rim = FmDrumPatch(
            voice = DrumVoice.RIMSHOT,
            carrierHz = when {
                targetGenre in setOf(FmDrumGenre.GLITCH_IDM, FmDrumGenre.TRANCE_PSY_FM) -> random.nextDouble(600.0, 920.0).toFloat()
                isTimbaleRim || targetGenre == FmDrumGenre.SY77_GARAGE -> random.nextDouble(420.0, 640.0).toFloat()
                targetGenre == FmDrumGenre.AFRO_LOG_FM -> random.nextDouble(340.0, 520.0).toFloat()
                else -> random.nextDouble(360.0, 580.0).toFloat()
            },
            decayMs = when {
                targetGenre in setOf(FmDrumGenre.GLITCH_IDM, FmDrumGenre.SY77_GARAGE) -> random.nextDouble(24.0, 50.0).toFloat()
                isTimbaleRim -> random.nextDouble(65.0, 115.0).toFloat()
                else -> random.nextDouble(45.0, 98.0).toFloat()
            },
            algorithm = if (targetGenre in setOf(FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) FmAlgorithm.RING_MOD_12_3 else FmAlgorithm.PARALLEL_23_1,
            mod1Ratio = when {
                targetGenre == FmDrumGenre.VOLCA_METALLIC -> 2.73f
                isTimbaleRim -> 1.593f
                targetGenre == FmDrumGenre.AFRO_LOG_FM -> 1.5f
                else -> pick(1.414f, 1.732f, 2.13f)
            },
            mod1Index = random.nextDouble(2.4, 5.4).toFloat(),
            mod1DecayMs = random.nextDouble(14.0, 32.0).toFloat(),
            mod2Ratio = pick(4.12f, 4.65f, 5.41f),
            mod2Index = random.nextDouble(1.5, 3.8).toFloat(),
            mod2DecayMs = random.nextDouble(8.0, 19.0).toFloat(),
            mod1FixedHz = if (targetGenre in setOf(FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.SY77_GARAGE)) random.nextDouble(1450.0, 2400.0).toFloat() else 0f,
            mod2FixedHz = if (targetGenre in setOf(FmDrumGenre.GLITCH_IDM, FmDrumGenre.TRANCE_PSY_FM)) random.nextDouble(3200.0, 5800.0).toFloat() else 0f,
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.DANCEHALL_90S, FmDrumGenre.LOFI_TX81Z)) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            feedback = random.nextDouble(0.15, 0.48).toFloat(),
            pitchSweepSemi = if (isTimbaleRim || targetGenre == FmDrumGenre.TRANCE_PSY_FM) random.nextDouble(8.0, 16.0).toFloat() else random.nextDouble(4.0, 12.0).toFloat(),
            pitchDecayMs = if (isTimbaleRim) 14f else 8f,
            toneHz = random.nextDouble(6200.0, 13400.0).toFloat(),
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) 0.34f else 0.18f,
            opDetuneCents = if (targetGenre in setOf(FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) 9f else 4f,
            transientIndexBoost = 0.45f,
            articulation = if (targetGenre == FmDrumGenre.AFRO_LOG_FM || random.nextInt(4) == 0) VoiceArticulation.SIDESTICK else VoiceArticulation.STANDARD,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val rimName = when (targetGenre) {
            FmDrumGenre.GLITCH_IDM -> "FM Micro Rim"
            FmDrumGenre.DANCEHALL_90S -> "FM Timbale Rim"
            FmDrumGenre.AFRO_LOG_FM -> "FM Wood Clack"
            FmDrumGenre.GABBER_DIST_FM -> "FM Anvil Rim"
            FmDrumGenre.SY77_GARAGE -> "FM 2-Step Rim"
            FmDrumGenre.LOFI_TX81Z -> "FM Tape Rim"
            FmDrumGenre.TRANCE_PSY_FM -> "FM Psy Ping"
            else -> "FM Glass Rim"
        }
        pads.add(KitPad(7, rimName, ShortArray(0), muteGroup = 0, fmPatch = rim))

        // Pad 09: Scale-Root Tuned Rubbery FM Low Tom
        val tomLowHz = Sub808Synth.noteToHz(scale.octaveNote(subKickMidi, 1)).toFloat()
        val tomLow = FmDrumPatch(
            voice = DrumVoice.TOM,
            carrierHz = tomLowHz,
            decayMs = when (targetGenre) {
                FmDrumGenre.AFRO_LOG_FM -> random.nextDouble(220.0, 360.0).toFloat()
                FmDrumGenre.SY77_GARAGE, FmDrumGenre.LIQUID_DNB -> random.nextDouble(135.0, 230.0).toFloat()
                else -> random.nextDouble(175.0, 320.0).toFloat()
            },
            algorithm = when {
                targetGenre in setOf(FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.SY77_GARAGE) -> FmAlgorithm.DUAL_CARRIER_1_2
                targetGenre == FmDrumGenre.GABBER_DIST_FM -> FmAlgorithm.RING_MOD_12_3
                else -> pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12)
            },
            mod1Ratio = when (targetGenre) {
                FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> pick(1.414f, 1.732f)
                FmDrumGenre.PC98_ARCADE_FM -> 2.0f
                FmDrumGenre.AFRO_LOG_FM -> pick(0.5f, 1.5f)
                else -> pick(1.0f, 1.5f)
            },
            mod1Index = random.nextDouble(1.6, 3.8).toFloat(),
            mod1DecayMs = random.nextDouble(32.0, 78.0).toFloat(),
            mod2Ratio = pick(2.5f, 3.0f, 3.5f),
            mod2Index = random.nextDouble(0.45, 1.6).toFloat(),
            mod2DecayMs = random.nextDouble(14.0, 34.0).toFloat(),
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.LOFI_TX81Z, FmDrumGenre.AFRO_LOG_FM)) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            pitchSweepSemi = when {
                targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.TRANCE_PSY_FM) -> random.nextDouble(15.0, 25.0).toFloat()
                targetGenre == FmDrumGenre.AFRO_LOG_FM -> random.nextDouble(12.0, 21.0).toFloat()
                else -> random.nextDouble(9.0, 19.0).toFloat()
            },
            pitchDecayMs = random.nextDouble(22.0, 44.0).toFloat(),
            toneHz = if (targetGenre == FmDrumGenre.LOFI_TX81Z) random.nextDouble(2200.0, 3800.0).toFloat() else random.nextDouble(2800.0, 6200.0).toFloat(),
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) 0.44f else 0.16f,
            driveCharacter = driveChar,
            opDetuneCents = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM)) 6f else 3f,
            transientIndexBoost = 0.30f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(8, "FM Low Tom", ShortArray(0), muteGroup = 0, fmPatch = tomLow))

        // Pad 10: Scale-5th Tuned Rubbery FM High Tom
        val tomHighHz = Sub808Synth.noteToHz(scale.fifthNote(scale.octaveNote(subKickMidi, 1))).toFloat()
        val tomHigh = tomLow.copy(
            carrierHz = tomHighHz,
            decayMs = (tomLow.decayMs * 0.78f).coerceIn(90f, 260f),
            pitchDecayMs = (tomLow.pitchDecayMs * 0.78f).coerceIn(10f, 38f),
            mod1DecayMs = (tomLow.mod1DecayMs * 0.78f).coerceIn(16f, 65f),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(9, "FM High Tom", ShortArray(0), muteGroup = 0, fmPatch = tomHigh))

        // Pad 11: Hollow FM Mallet / Marimba / Woodblock / Organ Stab (scale-tuned)
        val malletMidi = scale.octaveNote(subKickMidi, 2).let { scale.quantizeSemitoneOffset(it, listOf(0, 3, 5, 7).random(random)) }
        val mallet = FmDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = Sub808Synth.noteToHz(malletMidi).toFloat().let { if (it < 260f) it * 2f else it },
            decayMs = if (targetGenre in setOf(FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z)) random.nextDouble(140.0, 250.0).toFloat() else random.nextDouble(90.0, 200.0).toFloat(),
            algorithm = when (targetGenre) {
                FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> FmAlgorithm.RING_MOD_12_3
                FmDrumGenre.SY77_GARAGE, FmDrumGenre.AFRO_LOG_FM -> FmAlgorithm.Y_BRANCH_3_TO_12
                else -> pick(FmAlgorithm.PARALLEL_23_1, FmAlgorithm.SERIAL_3_2_1)
            },
            mod1Ratio = when (targetGenre) {
                FmDrumGenre.AMBIENT_BELL -> 2.756f
                FmDrumGenre.AFRO_LOG_FM, FmDrumGenre.SY77_GARAGE -> pick(1.0f, 2.0f)
                else -> pick(1.5f, 2.0f, 2.414f)
            },
            mod1Index = random.nextDouble(1.8, 3.8).toFloat(),
            mod1DecayMs = random.nextDouble(18.0, 44.0).toFloat(),
            mod2Ratio = if (targetGenre in setOf(FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM)) 5.13f else pick(3.0f, 3.98f, 4.41f),
            mod2Index = random.nextDouble(1.1, 2.8).toFloat(),
            mod2DecayMs = random.nextDouble(8.0, 20.0).toFloat(),
            op4Ratio = 5.404f,
            op4Index = if (targetGenre in setOf(FmDrumGenre.AMBIENT_BELL, FmDrumGenre.SY77_GARAGE)) 0.72f else 0f,
            op4DecayMs = 14f,
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.AFRO_LOG_FM, FmDrumGenre.LOFI_TX81Z)) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            toneHz = random.nextDouble(4200.0, 9600.0).toFloat(),
            resonance = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.TRANCE_PSY_FM)) 1.85f else 1.0f,
            filterEnvSemi = if (targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.TRANCE_PSY_FM)) 16f else 0f,
            filterDecayMs = 95f,
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) 0.34f else 0.14f,
            opDetuneCents = if (targetGenre in setOf(FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z)) 8f else 4f,
            chordSemitones = when (targetGenre) {
                FmDrumGenre.DUB_TECHNO_STAB -> listOf(0, 3, 7, 10)
                FmDrumGenre.SY77_GARAGE -> listOf(0, 3, 7)
                else -> emptyList()
            },
            transientIndexBoost = 0.38f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val percName = when (targetGenre) {
            FmDrumGenre.AMBIENT_BELL -> "FM Marimba"
            FmDrumGenre.DUB_TECHNO_STAB -> "FM Dub Stab"
            FmDrumGenre.VOLCA_METALLIC -> "FM Ring Bar"
            FmDrumGenre.AFRO_LOG_FM -> "FM Kalimba"
            FmDrumGenre.SY77_GARAGE -> "FM Hollow Stab"
            FmDrumGenre.LOFI_TX81Z -> "FM Vibe Hit"
            FmDrumGenre.GABBER_DIST_FM -> "FM Harsh Bar"
            FmDrumGenre.TRANCE_PSY_FM -> "FM Psy Mallet"
            else -> "FM Woodblock"
        }
        pads.add(KitPad(10, percName, ShortArray(0), muteGroup = 0, fmPatch = mallet))

        // Pad 12: Genre-tailored Inharmonic FM Cowbell / Anvil Clang (carrier quantized in-key)
        val isClang = targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM)
        val isElectroCowbell = targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.LOFI_TX81Z)
        val isDubBell = targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.SY77_GARAGE)
        val isZappyCowbell = targetGenre in setOf(FmDrumGenre.HYPER_ZAP, FmDrumGenre.GLITCH_IDM, FmDrumGenre.TRANCE_PSY_FM)
        val cowbellTargetMidi = scale.fifthNote(scale.octaveNote(subKickMidi, 3))
        val rawCowbellHz = when {
            isClang -> random.nextDouble(380.0, 620.0).toFloat()
            isElectroCowbell -> random.nextDouble(520.0, 610.0).toFloat()
            isDubBell -> random.nextDouble(430.0, 580.0).toFloat()
            else -> random.nextDouble(500.0, 740.0).toFloat()
        }
        val cowbellMinHz = (rawCowbellHz * 0.88f).coerceIn(360f, 680f)
        val cowbellMaxHz = (rawCowbellHz * 1.14f).coerceIn(cowbellMinHz + 40f, 790f)
        val cowbell = FmDrumPatch(
            voice = DrumVoice.COWBELL,
            carrierHz = percussionScaleHz(cowbellTargetMidi, subKickMidi, scale, cowbellMinHz, cowbellMaxHz),
            decayMs = when {
                isClang -> random.nextDouble(210.0, 440.0).toFloat()
                isDubBell -> random.nextDouble(170.0, 340.0).toFloat()
                isElectroCowbell -> random.nextDouble(135.0, 260.0).toFloat()
                else -> random.nextDouble(115.0, 240.0).toFloat()
            },
            pitchSweepSemi = if (isZappyCowbell) random.nextDouble(1.5, 4.5).toFloat() else 0f,
            pitchDecayMs = if (isZappyCowbell) 18f else 28f,
            algorithm = when {
                isClang -> FmAlgorithm.RING_MOD_12_3
                isDubBell -> FmAlgorithm.Y_BRANCH_3_TO_12
                else -> FmAlgorithm.PARALLEL_23_1
            },
            mod1Ratio = when {
                isClang -> pick(1.414f, 1.593f)
                isElectroCowbell -> pick(1.448f, 1.481f)
                isDubBell -> pick(1.481f, 1.502f)
                targetGenre == FmDrumGenre.AFRO_LOG_FM -> 2.41f
                else -> pick(1.448f, 1.481f, 1.732f)
            },
            mod1Index = when {
                isClang -> random.nextDouble(2.8, 4.6).toFloat()
                isElectroCowbell -> random.nextDouble(2.0, 3.6).toFloat()
                isDubBell -> random.nextDouble(1.4, 2.8).toFloat()
                else -> random.nextDouble(1.8, 3.4).toFloat()
            },
            mod1DecayMs = random.nextDouble(38.0, 115.0).toFloat(),
            mod2Ratio = when {
                isClang -> 3.17f
                isElectroCowbell -> 2.756f
                targetGenre == FmDrumGenre.AFRO_LOG_FM -> 3.83f
                else -> 2.963f
            },
            mod2Index = when {
                isDubBell -> random.nextDouble(0.8, 1.8).toFloat()
                isClang -> random.nextDouble(1.4, 2.8).toFloat()
                else -> random.nextDouble(1.0, 2.2).toFloat()
            },
            mod2DecayMs = random.nextDouble(20.0, 68.0).toFloat(),
            op4Ratio = if (isClang) 4.41f else 3.91f,
            op4Index = if (isClang) random.nextDouble(1.0, 2.2).toFloat() else random.nextDouble(0.4, 1.2).toFloat(),
            op4DecayMs = random.nextDouble(10.0, 26.0).toFloat(),
            operatorWaveform = when {
                isClang -> FmOperatorWaveform.FEEDBACK_SAW
                isElectroCowbell -> FmOperatorWaveform.HALF_SINE
                isZappyCowbell -> FmOperatorWaveform.HALF_SINE
                else -> FmOperatorWaveform.SINE
            },
            feedback = when {
                isClang -> random.nextDouble(0.26, 0.52).toFloat()
                isElectroCowbell -> random.nextDouble(0.16, 0.34).toFloat()
                else -> random.nextDouble(0.12, 0.30).toFloat()
            },
            fbDecayMs = random.nextDouble(32.0, 92.0).toFloat(),
            modAttackMs = if (targetGenre == FmDrumGenre.AMBIENT_BELL) 6f else 0f,
            toneHz = when {
                isDubBell -> random.nextDouble(2600.0, 4400.0).toFloat()
                isClang -> random.nextDouble(3800.0, 6200.0).toFloat()
                else -> random.nextDouble(3000.0, 5200.0).toFloat()
            },
            drive = if (isClang) 0.28f else if (isDubBell) 0.14f else 0.18f,
            driveCharacter = if (!isClang && driveChar == DriveCharacter.WAVEFOLD) DriveCharacter.TUBE_ASYMMETRIC else driveChar,
            opDetuneCents = if (isClang) 12f else if (isDubBell) 8f else 6f,
            transientIndexBoost = if (isClang) 0.38f else 0.24f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val bellName = when {
            targetGenre == FmDrumGenre.GABBER_DIST_FM -> "FM Screech Bell"
            targetGenre == FmDrumGenre.AFRO_LOG_FM -> "FM Agogo Bell"
            isClang -> "FM Clang"
            isDubBell -> "FM Dub Bell"
            else -> "FM Cowbell"
        }
        pads.add(KitPad(11, bellName, ShortArray(0), muteGroup = 0, fmPatch = cowbell))

        // Pads 13..16: 4 Genre-Tailored 4-Op FM Drum & Percussion Voices (Ghost Snare, Cabasa/Shaker, Laser Zap/Bongo, Ride/Crash Cymbal)
        val ghostSnare = snare.copy(
            carrierHz = (snare.carrierHz * random.nextDouble(1.26, 1.54).toFloat()).coerceIn(220f, 385f),
            decayMs = random.nextDouble(50.0, 98.0).toFloat(),
            noiseDecayMs = random.nextDouble(46.0, 90.0).toFloat(),
            mod1DecayMs = random.nextDouble(16.0, 36.0).toFloat(),
            feedback = (snare.feedback * 0.72f).coerceIn(0.05f, 0.75f),
            drive = (snare.drive * 0.68f).coerceIn(0f, 0.8f),
            transientIndexBoost = (snare.transientIndexBoost * 0.5f).coerceIn(0f, 1f),
            articulation = if (targetGenre in setOf(
                    FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LIQUID_DNB, FmDrumGenre.LOFI_TX81Z
                )
            ) VoiceArticulation.MUTED else VoiceArticulation.SLAP,
            seed = nextSeed()
        ).validated()
        val ghostSnareName = when (targetGenre) {
            FmDrumGenre.LIQUID_DNB, FmDrumGenre.GLITCH_IDM -> "FM Break Ghost"
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM -> "FM Electro Ghost"
            FmDrumGenre.DANCEHALL_90S -> "FM Yard Ghost"
            FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.AMBIENT_BELL -> "FM Dark Ghost"
            FmDrumGenre.DIGITONE_CLUB -> "FM Tight Ghost"
            FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM -> "FM Zap Ghost"
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM -> "FM Grit Ghost"
            FmDrumGenre.VOLCA_METALLIC -> "FM Wave Ghost"
            FmDrumGenre.AFRO_LOG_FM -> "FM Wood Ghost"
            FmDrumGenre.SY77_GARAGE -> "FM 2-Step Ghost"
            FmDrumGenre.LOFI_TX81Z -> "FM Tape Ghost"
            FmDrumGenre.SHATTA, FmDrumGenre.BELE, FmDrumGenre.GWO_KA, FmDrumGenre.ANY -> "FM Ghost Snr"
        }

        val shakerArche = random.nextInt(3)
        val shaker = FmDrumPatch(
            voice = DrumVoice.SHAKER,
            carrierHz = random.nextDouble(860.0, 1580.0).toFloat(),
            decayMs = when {
                targetGenre == FmDrumGenre.SY77_GARAGE -> random.nextDouble(38.0, 68.0).toFloat()
                targetGenre == FmDrumGenre.AMBIENT_BELL -> random.nextDouble(110.0, 175.0).toFloat()
                shakerArche == 0 -> random.nextDouble(52.0, 96.0).toFloat()
                else -> random.nextDouble(82.0, 148.0).toFloat()
            },
            algorithm = if (shakerArche == 2) FmAlgorithm.SERIAL_3_2_1 else FmAlgorithm.RING_MOD_12_3,
            mod1Ratio = pick(2.414f, 2.756f, 3.14f),
            mod1Index = random.nextDouble(5.2, 8.8).toFloat(),
            mod1DecayMs = random.nextDouble(42.0, 98.0).toFloat(),
            mod2Ratio = pick(4.17f, 4.65f, 5.23f),
            mod2Index = random.nextDouble(3.6, 7.0).toFloat(),
            mod2DecayMs = random.nextDouble(34.0, 82.0).toFloat(),
            op4Ratio = 7.17f,
            op4Index = random.nextDouble(1.8, 4.4).toFloat(),
            op4DecayMs = random.nextDouble(28.0, 65.0).toFloat(),
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.GABBER_DIST_FM) || shakerArche == 1) FmOperatorWaveform.ABS_SINE else FmOperatorWaveform.SINE,
            feedback = random.nextDouble(0.62, 0.92).toFloat(),
            fbDecayMs = random.nextDouble(42.0, 98.0).toFloat(),
            noiseMix = random.nextDouble(0.50, 0.74).toFloat(),
            noiseDecayMs = random.nextDouble(65.0, 138.0).toFloat(),
            noiseHpHz = when (targetGenre) {
                FmDrumGenre.SY77_GARAGE -> random.nextDouble(5600.0, 7400.0).toFloat()
                FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z -> random.nextDouble(3200.0, 4800.0).toFloat()
                else -> random.nextDouble(4000.0, 6600.0).toFloat()
            },
            toneHz = when (targetGenre) {
                FmDrumGenre.LOFI_TX81Z, FmDrumGenre.DUB_TECHNO_STAB -> random.nextDouble(5400.0, 7600.0).toFloat()
                FmDrumGenre.AMBIENT_BELL -> random.nextDouble(10500.0, 13800.0).toFloat()
                else -> random.nextDouble(7800.0, 11400.0).toFloat()
            },
            attackMs = random.nextDouble(5.0, 18.0).toFloat(),
            drive = if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM)) 0.28f else 0.12f,
            opDetuneCents = if (targetGenre == FmDrumGenre.AMBIENT_BELL) 10f else 5f,
            vintageMode = vintage,
            articulation = if (random.nextBoolean()) VoiceArticulation.FORWARD else VoiceArticulation.BACKWARD,
            seed = nextSeed()
        ).validated()
        val shakerName = when (targetGenre) {
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.LIQUID_DNB, FmDrumGenre.DANCEHALL_90S, FmDrumGenre.AFRO_LOG_FM -> "FM Cabasa"
            FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.GLITCH_IDM -> "FM Bit Shaker"
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> "FM Grit Shaker"
            FmDrumGenre.AMBIENT_BELL -> "FM Glass Shk"
            FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z -> "FM Dark Shaker"
            FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM -> "FM Laser Shk"
            FmDrumGenre.SY77_GARAGE -> "FM Skip Shk"
            FmDrumGenre.SHATTA, FmDrumGenre.BELE, FmDrumGenre.GWO_KA, FmDrumGenre.ANY -> "FM Shaker"
        }

        val isZapPerc = targetGenre in setOf(
            FmDrumGenre.HYPER_ZAP, FmDrumGenre.GLITCH_IDM, FmDrumGenre.DX_80S_ELECTRO,
            FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.DANCEHALL_90S, FmDrumGenre.TRANCE_PSY_FM
        )
        val isMetallicPerc = targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM)
        val fmPercTargetMidi = scale.quantizeSemitoneOffset(subKickMidi, if (isZapPerc) 24 else 31)
        val percVoice = FmDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = percussionScaleHz(fmPercTargetMidi, subKickMidi, scale, if (isZapPerc) 170f else 260f, if (isZapPerc) 330f else 510f),
            decayMs = when {
                isMetallicPerc -> random.nextDouble(135.0, 265.0).toFloat()
                isZapPerc -> random.nextDouble(92.0, 190.0).toFloat()
                targetGenre == FmDrumGenre.SHATTA -> random.nextDouble(65.0, 115.0).toFloat()
                else -> random.nextDouble(125.0, 250.0).toFloat()
            },
            algorithm = when {
                isMetallicPerc -> if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) FmAlgorithm.RING_MOD_12_3 else FmAlgorithm.PARALLEL_23_1
                isZapPerc || targetGenre == FmDrumGenre.SHATTA -> FmAlgorithm.SERIAL_3_2_1
                else -> FmAlgorithm.Y_BRANCH_3_TO_12
            },
            mod1Ratio = when {
                isMetallicPerc -> if (targetGenre == FmDrumGenre.INDUSTRIAL_CLANG) 1.414f else 1.732f
                isZapPerc -> 2.0f
                targetGenre == FmDrumGenre.AFRO_LOG_FM -> 1.0f
                else -> 1.5f
            },
            mod1FixedHz = if (targetGenre == FmDrumGenre.SHATTA) 950f else 0f,
            mod1Index = when {
                isMetallicPerc -> random.nextDouble(2.6, 4.6).toFloat()
                isZapPerc -> random.nextDouble(0.8, 1.8).toFloat()
                else -> random.nextDouble(1.3, 2.7).toFloat()
            },
            mod1DecayMs = random.nextDouble(18.0, 62.0).toFloat(),
            mod2Ratio = if (isMetallicPerc) 4.65f else if (targetGenre == FmDrumGenre.DIGITONE_CLUB) 2.5f else 3.0f,
            mod2Index = when {
                isMetallicPerc -> random.nextDouble(1.8, 3.8).toFloat()
                isZapPerc -> random.nextDouble(0.15, 0.55).toFloat()
                else -> random.nextDouble(0.3, 1.05).toFloat()
            },
            mod2DecayMs = random.nextDouble(10.0, 38.0).toFloat(),
            op4Ratio = if (isMetallicPerc) 7.42f else 4.0f,
            op4Index = if (isMetallicPerc) 1.4f else if (isZapPerc) 0.20f else 0.35f,
            op4DecayMs = 18f,
            operatorWaveform = when {
                isMetallicPerc -> FmOperatorWaveform.ABS_SINE
                isZapPerc -> FmOperatorWaveform.SINE
                else -> FmOperatorWaveform.HALF_SINE
            },
            feedback = if (isMetallicPerc) random.nextDouble(0.42, 0.74).toFloat() else random.nextDouble(0.02, 0.12).toFloat(),
            pitchSweepSemi = when {
                isMetallicPerc -> random.nextDouble(0.0, 5.0).toFloat()
                isZapPerc -> random.nextDouble(20.0, 32.0).toFloat()
                targetGenre == FmDrumGenre.AFRO_LOG_FM -> random.nextDouble(6.0, 14.0).toFloat()
                else -> random.nextDouble(9.0, 18.0).toFloat()
            },
            pitchDecayMs = if (isZapPerc) random.nextDouble(24.0, 54.0).toFloat() else random.nextDouble(20.0, 42.0).toFloat(),
            filterEnvSemi = if (isZapPerc) 18f else 10f,
            filterDecayMs = 75f,
            resonance = if (isZapPerc) 1.25f else 1.2f,
            toneHz = random.nextDouble(4200.0, 9200.0).toFloat(),
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) 0.45f else if (isZapPerc) 0.14f else 0.12f,
            driveCharacter = driveChar,
            opDetuneCents = if (targetGenre == FmDrumGenre.AMBIENT_BELL) 14f else if (targetGenre == FmDrumGenre.DIGITONE_CLUB) 7f else 4f,
            transientIndexBoost = if (targetGenre == FmDrumGenre.DIGITONE_CLUB) 0.48f else if (isZapPerc) 0.42f else 0.25f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val percVoiceName = when (targetGenre) {
            FmDrumGenre.HYPER_ZAP, FmDrumGenre.GLITCH_IDM, FmDrumGenre.TRANCE_PSY_FM -> "FM Laser Zap"
            FmDrumGenre.DANCEHALL_90S -> "FM Yard Zap"
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.PC98_ARCADE_FM -> "FM Syn Tom"
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM -> "FM Pipe Clang"
            FmDrumGenre.VOLCA_METALLIC -> "FM Agogo"
            FmDrumGenre.DIGITONE_CLUB -> "FM Mod Perc"
            FmDrumGenre.DUB_TECHNO_STAB -> "FM Dub Perc"
            FmDrumGenre.AMBIENT_BELL -> "FM Glass Perc"
            FmDrumGenre.LIQUID_DNB -> "FM Liquid Perc"
            FmDrumGenre.AFRO_LOG_FM -> "FM Talk Drum"
            FmDrumGenre.SY77_GARAGE -> "FM UKG Perc"
            FmDrumGenre.LOFI_TX81Z -> "FM Tape Bongo"
            FmDrumGenre.SHATTA, FmDrumGenre.BELE, FmDrumGenre.GWO_KA, FmDrumGenre.ANY -> "FM Talk Perc"
        }

        val isRideGenre = targetGenre in setOf(
            FmDrumGenre.LIQUID_DNB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z
        )
        val isTrashCym = targetGenre in setOf(
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM
        )
        val isSplashCym = targetGenre == FmDrumGenre.SY77_GARAGE
        val cymArche = random.nextInt(3)
        val cymbal = FmDrumPatch(
            voice = DrumVoice.CYMBAL,
            carrierHz = when {
                isRideGenre -> random.nextDouble(680.0, 980.0).toFloat()
                isSplashCym -> random.nextDouble(860.0, 1240.0).toFloat()
                else -> random.nextDouble(620.0, 1040.0).toFloat()
            },
            decayMs = when {
                isRideGenre -> random.nextDouble(560.0, 920.0).toFloat()
                isSplashCym -> random.nextDouble(240.0, 380.0).toFloat()
                else -> random.nextDouble(520.0, 900.0).toFloat()
            },
            algorithm = when {
                isTrashCym -> FmAlgorithm.RING_MOD_12_3
                cymArche == 2 -> FmAlgorithm.PARALLEL_23_1
                else -> FmAlgorithm.SERIAL_3_2_1
            },
            mod1Ratio = if (isRideGenre) 2.756f else pick(2.414f, 2.756f, 3.14f),
            mod1Index = when {
                isTrashCym -> random.nextDouble(3.8, 5.8).toFloat()
                isRideGenre -> random.nextDouble(1.8, 3.2).toFloat()
                else -> random.nextDouble(2.4, 4.2).toFloat()
            },
            mod1DecayMs = if (isSplashCym) random.nextDouble(95.0, 175.0).toFloat() else random.nextDouble(180.0, 360.0).toFloat(),
            mod2Ratio = if (targetGenre == FmDrumGenre.PC98_ARCADE_FM) 4.91f else pick(5.41f, 6.32f, 7.17f),
            mod2Index = when {
                isTrashCym -> random.nextDouble(3.0, 5.0).toFloat()
                isRideGenre -> random.nextDouble(1.4, 2.8).toFloat()
                else -> random.nextDouble(1.8, 3.5).toFloat()
            },
            mod2DecayMs = if (isSplashCym) random.nextDouble(80.0, 155.0).toFloat() else random.nextDouble(150.0, 310.0).toFloat(),
            op4Ratio = if (targetGenre == FmDrumGenre.PC98_ARCADE_FM) 6.83f else pick(8.17f, 9.83f),
            op4Index = if (isTrashCym) random.nextDouble(1.6, 2.8).toFloat() else random.nextDouble(0.8, 1.8).toFloat(),
            op4DecayMs = if (isSplashCym) random.nextDouble(65.0, 130.0).toFloat() else random.nextDouble(120.0, 260.0).toFloat(),
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.GABBER_DIST_FM)) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            feedback = if (isTrashCym) random.nextDouble(0.58, 0.82).toFloat() else random.nextDouble(0.36, 0.60).toFloat(),
            fbDecayMs = if (isSplashCym) random.nextDouble(90.0, 165.0).toFloat() else random.nextDouble(160.0, 320.0).toFloat(),
            noiseMix = when {
                isRideGenre -> random.nextDouble(0.38, 0.54).toFloat()
                isSplashCym -> random.nextDouble(0.60, 0.74).toFloat()
                isTrashCym -> random.nextDouble(0.42, 0.58).toFloat()
                else -> random.nextDouble(0.56, 0.74).toFloat()
            },
            noiseDecayMs = when {
                isSplashCym -> random.nextDouble(220.0, 360.0).toFloat()
                isRideGenre -> random.nextDouble(440.0, 740.0).toFloat()
                else -> random.nextDouble(480.0, 840.0).toFloat()
            },
            noiseHpHz = if (isSplashCym) random.nextDouble(5200.0, 7400.0).toFloat() else random.nextDouble(3600.0, 5400.0).toFloat(),
            toneHz = when {
                targetGenre in setOf(FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z) -> random.nextDouble(9600.0, 12000.0).toFloat()
                isSplashCym -> random.nextDouble(14000.0, 16500.0).toFloat()
                else -> random.nextDouble(12600.0, 16200.0).toFloat()
            },
            drive = if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) 0.22f else 0.08f,
            driveCharacter = kickDriveChar,
            opDetuneCents = if (isRideGenre) 10f else 14f,
            vintageMode = kickVintage,
            articulation = if (isRideGenre && random.nextBoolean()) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
            seed = nextSeed()
        ).validated()
        val cymbalName = when (targetGenre) {
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> "FM China Trash"
            FmDrumGenre.LIQUID_DNB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.DUB_TECHNO_STAB, FmDrumGenre.LOFI_TX81Z -> "FM Ride Cym"
            FmDrumGenre.PC98_ARCADE_FM, FmDrumGenre.GLITCH_IDM -> "FM Bit Cymbal"
            FmDrumGenre.DIGITONE_CLUB -> "FM Digitone Cym"
            FmDrumGenre.DANCEHALL_90S -> "FM Yard Crash"
            FmDrumGenre.HYPER_ZAP, FmDrumGenre.TRANCE_PSY_FM -> "FM Hyper Crash"
            FmDrumGenre.DX_80S_ELECTRO -> "FM 80s Crash"
            FmDrumGenre.AFRO_LOG_FM -> "FM Afro Wash"
            FmDrumGenre.SY77_GARAGE -> "FM UKG Splash"
            FmDrumGenre.SHATTA, FmDrumGenre.BELE, FmDrumGenre.GWO_KA, FmDrumGenre.ANY -> "FM Crash Cym"
        }

        val upperFmPads = listOf(
            ghostSnare to ghostSnareName,
            shaker to shakerName,
            percVoice to percVoiceName,
            cymbal to cymbalName
        )
        upperFmPads.forEachIndexed { idx, (patch, label) ->
            checked()
            val padIdx = 12 + idx
            pads.add(
                KitPad(
                    padIndex = padIdx,
                    name = label,
                    pcm = ShortArray(0),
                    muteGroup = 0,
                    fmPatch = patch
                )
            )
        }

        if (targetGenre == FmDrumGenre.SHATTA) {
            for (i in pads.indices) {
                val pad = pads[i]
                val p = pad.fmPatch!!
                val kick = p.voice == DrumVoice.KICK
                val isKick1 = kick && i == 0
                pads[i] = pad.copy(fmPatch = p.copy(
                    carrierHz = if (kick) CaribbeanVoicing.shattaKickHz(rootNote, !isKick1, random) else p.carrierHz,
                    decayMs = if (isKick1) 185f else if (kick) 115f else (p.decayMs * 0.65f).coerceAtLeast(20f),
                    noiseDecayMs = if (kick || p.noiseDecayMs <= 0f) p.noiseDecayMs else (p.noiseDecayMs * 0.65f).coerceAtLeast(15f),
                    mod1DecayMs = if (kick) p.mod1DecayMs else (p.mod1DecayMs * 0.65f).coerceAtLeast(12f),
                    mod2DecayMs = if (kick) p.mod2DecayMs else (p.mod2DecayMs * 0.65f).coerceAtLeast(12f),
                    mod1Index = if (isKick1) 0.85f else if (kick) 1.35f else p.mod1Index,
                    pitchSweepSemi = if (isKick1) 22f else if (kick) 30f else p.pitchSweepSemi,
                    pitchDecayMs = if (isKick1) 20f else if (kick) 14f else p.pitchDecayMs,
                    transientPunch = if (kick) 0.65f else p.transientPunch,
                    vintageMode = VintageMode.CLEAN_16BIT
                ).validated())
            }
        }
        return renderKit(pads, activePadIndices, renderVersion, checked, hatAnchor = hatClosed, ghostIndex = 12)
    }

    private fun renderKit(
        pads: List<KitPad>, activePadIndices: Set<Int>, renderVersion: Int, checked: () -> Unit,
        hatAnchor: FmDrumPatch? = null, ghostIndex: Int = -1
    ): List<KitPad> {
        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            val source = requireNotNull(pad.fmPatch)
            val patch = if (renderVersion == 0) source else source.refinedVoicing(pad.padIndex == ghostIndex, hatAnchor)
            val pcm = if (pad.padIndex in activePadIndices) FmDrumSynth.render(patch, checkCancelled = checked) else pad.pcm
            pad.copy(fmPatch = patch, pcm = pcm)
        }
        val activeCount = pads.count { it.padIndex in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(pads, renderPad) else pads.mapIndexed(renderPad)
        checked()
        return result
    }
}
