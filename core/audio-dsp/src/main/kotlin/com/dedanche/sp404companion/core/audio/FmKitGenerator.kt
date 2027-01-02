package com.dedanche.sp404companion.core.audio

import java.util.EnumSet
import kotlin.random.Random

/**
 * 16-pad FM drum & percussion kit generator for `[FM]` ([FmDrumSynth]).
 */
object FmKitGenerator {
    private val GRITTY_GENRES = EnumSet.of(
        FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM
    )
    private val ZAP_PERC_GENRES = EnumSet.of(
        FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.DANCEHALL_90S, FmDrumGenre.WEST_COAST_FM, FmDrumGenre.HYPERPOP
    )
    private val RIDE_GENRES = EnumSet.of(
        FmDrumGenre.LIQUID_DNB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z,
        FmDrumGenre.FS1R_FORMANT, FmDrumGenre.EFM_MINIMAL, FmDrumGenre.IDM_GLITCH
    )
    private val RIDE_LABEL_GENRES = EnumSet.of(
        FmDrumGenre.UK_GARAGE, FmDrumGenre.LIQUID_DNB, FmDrumGenre.AMBIENT_BELL,
        FmDrumGenre.LOFI_TX81Z, FmDrumGenre.FS1R_FORMANT, FmDrumGenre.EFM_MINIMAL, FmDrumGenre.IDM_GLITCH
    )
    private val CLANG_GENRES = EnumSet.of(
        FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM, FmDrumGenre.WEST_COAST_FM
    )
    private val ELECTRO_COWBELL_GENRES = EnumSet.of(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.LOFI_TX81Z)
    private val DUB_BELL_GENRES = EnumSet.of(FmDrumGenre.AMBIENT_BELL, FmDrumGenre.FS1R_FORMANT)
    private val MUTED_GHOST_GENRES = EnumSet.of(
        FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LIQUID_DNB, FmDrumGenre.LOFI_TX81Z,
        FmDrumGenre.FS1R_FORMANT, FmDrumGenre.EFM_MINIMAL, FmDrumGenre.IDM_GLITCH
    )

    private fun pickFloat(random: Random, vararg items: Float): Float = items[random.nextInt(items.size)]
    private fun pickInt(random: Random, vararg items: Int): Int = items[random.nextInt(items.size)]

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
        val allMatching = kit.mapNotNull { it.fmPatch }.filter { it.voice == voice }
        val preferred = when (voice) {
            DrumVoice.SNARE -> allMatching.filterNot { it.ghost }
            DrumVoice.CLOSED_HAT -> allMatching.filter { it.articulation == VoiceArticulation.STANDARD }
            else -> allMatching
        }.ifEmpty { allMatching }
        return requireNotNull(preferred.takeIf { it.isNotEmpty() }?.let { it[random.nextInt(it.size)] }) {
            "No FM patch for $voice in ${targetGenre.name}"
        }.validated()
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
        val requested = FmDrumSynth.resolveGenre(genre, random)
        val arrangement = FmArrangement.entries.firstOrNull { it.genre == requested }
        val targetGenre = arrangement?.source ?: requested
        val pads = ArrayList<KitPad>(16)

        val shortNoiseTail = targetGenre == FmDrumGenre.DANCEHALL_90S || targetGenre == FmDrumGenre.LOFI_TX81Z
        val vintage = when (targetGenre) {
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.DANCEHALL_90S -> VintageMode.VINTAGE_12BIT
            FmDrumGenre.LOFI_TX81Z -> if (random.nextBoolean()) VintageMode.LOFI_8BIT else VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (targetGenre) {
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.WEST_COAST_FM, FmDrumGenre.IDM_GLITCH -> DriveCharacter.WAVEFOLD
            FmDrumGenre.GABBER_DIST_FM, FmDrumGenre.HYPERPOP -> if (random.nextBoolean()) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.WAVEFOLD
            FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.LIQUID_DNB, FmDrumGenre.DANCEHALL_90S, FmDrumGenre.FOOTWORK_JUKE -> DriveCharacter.TUBE_ASYMMETRIC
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
            FmDrumGenre.IDM_GLITCH -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(95.0, 145.0).toFloat(),
                algorithm = pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12),
                mod1Ratio = pick(1.414f, 2.718f, 3.14f),
                mod1Index = random.nextDouble(2.4, 4.2).toFloat(),
                mod1DecayMs = random.nextDouble(8.0, 18.0).toFloat(),
                mod2Ratio = pick(4.17f, 5.31f),
                mod2Index = random.nextDouble(0.8, 1.8).toFloat(),
                mod2DecayMs = random.nextDouble(4.0, 11.0).toFloat(),
                feedback = random.nextDouble(0.25, 0.55).toFloat(),
                pitchSweepSemi = random.nextDouble(22.0, 34.0).toFloat(),
                pitchDecayMs = random.nextDouble(8.0, 18.0).toFloat(),
                toneHz = random.nextDouble(6000.0, 11000.0).toFloat(),
                drive = random.nextDouble(0.22, 0.42).toFloat(),
                driveCharacter = kickDriveChar,
                transientPunch = 0.45f,
                vintageMode = kickVintage,
                seed = nextSeed()
            )
            FmDrumGenre.HYPERPOP -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(115.0, 185.0).toFloat(),
                algorithm = FmAlgorithm.SERIAL_3_2_1,
                mod1Ratio = pick(1.5f, 2.0f, 3.0f),
                mod1Index = random.nextDouble(2.8, 4.6).toFloat(),
                mod1DecayMs = random.nextDouble(12.0, 24.0).toFloat(),
                mod2Ratio = pick(4.0f, 5.5f),
                mod2Index = random.nextDouble(1.0, 2.2).toFloat(),
                mod2DecayMs = random.nextDouble(6.0, 14.0).toFloat(),
                feedback = random.nextDouble(0.30, 0.60).toFloat(),
                pitchSweepSemi = random.nextDouble(24.0, 38.0).toFloat(),
                pitchDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
                toneHz = random.nextDouble(8500.0, 14500.0).toFloat(),
                drive = random.nextDouble(0.35, 0.58).toFloat(),
                driveCharacter = kickDriveChar,
                transientPunch = 0.55f,
                vintageMode = kickVintage,
                seed = nextSeed()
            )
            FmDrumGenre.FOOTWORK_JUKE -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(105.0, 155.0).toFloat(),
                algorithm = FmAlgorithm.Y_BRANCH_3_TO_12,
                mod1Ratio = pick(1.0f, 1.5f, 2.0f),
                mod1Index = random.nextDouble(1.6, 2.8).toFloat(),
                mod1DecayMs = random.nextDouble(14.0, 26.0).toFloat(),
                mod2Ratio = 2.5f,
                mod2Index = random.nextDouble(0.5, 1.1).toFloat(),
                mod2DecayMs = random.nextDouble(8.0, 16.0).toFloat(),
                pitchSweepSemi = random.nextDouble(18.0, 28.0).toFloat(),
                pitchDecayMs = random.nextDouble(14.0, 24.0).toFloat(),
                toneHz = random.nextDouble(3800.0, 6800.0).toFloat(),
                drive = random.nextDouble(0.28, 0.46).toFloat(),
                driveCharacter = kickDriveChar,
                transientPunch = 0.42f,
                vintageMode = kickVintage,
                seed = nextSeed()
            )
            FmDrumGenre.FS1R_FORMANT -> FmDrumPatch(
                // Calibrated from Yamaha FS1R hardware (kick d-20 126ms, dom 64Hz, cent 206Hz)
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(125.0, 175.0).toFloat(),
                algorithm = pick(FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.SERIAL_3_2_1),
                mod1Ratio = pick(1.5f, 2.0f),
                mod1Index = random.nextDouble(1.1, 2.1).toFloat(),
                mod1DecayMs = random.nextDouble(14.0, 28.0).toFloat(),
                mod2Ratio = pick(2.5f, 3.0f),
                mod2Index = random.nextDouble(0.35, 0.85).toFloat(),
                mod2DecayMs = random.nextDouble(8.0, 16.0).toFloat(),
                op4Ratio = 4.0f,
                op4Index = 0.35f,
                op4DecayMs = 10f,
                operatorWaveform = FmOperatorWaveform.SINE,
                pitchSweepSemi = random.nextDouble(15.0, 24.0).toFloat(),
                pitchDecayMs = random.nextDouble(14.0, 24.0).toFloat(),
                toneHz = random.nextDouble(900.0, 1650.0).toFloat(),
                resonance = random.nextDouble(1.6, 2.3).toFloat(),
                filterEnvSemi = random.nextDouble(14.0, 22.0).toFloat(),
                filterDecayMs = random.nextDouble(45.0, 80.0).toFloat(),
                drive = random.nextDouble(0.08, 0.20).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientPunch = random.nextDouble(0.24, 0.40).toFloat(),
                transientIndexBoost = 0.28f,
                formantMix = 0.38f,
                modPitchSweepSemi = 7f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.WEST_COAST_FM -> FmDrumPatch(
                // Calibrated from Clavia Nord-Modular (kick d-20 49ms / d-30 129ms, dom 68Hz, cent 546Hz)
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(105.0, 165.0).toFloat(),
                algorithm = FmAlgorithm.DUAL_CARRIER_1_2,
                mod1Ratio = pick(0.5f, 1.0f, 1.5f),
                mod1Index = random.nextDouble(1.8, 3.2).toFloat(),
                mod1DecayMs = random.nextDouble(10.0, 22.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f),
                mod2Index = random.nextDouble(0.45, 1.15).toFloat(),
                mod2DecayMs = random.nextDouble(6.0, 14.0).toFloat(),
                operatorWaveform = FmOperatorWaveform.FOLDED_SINE,
                pitchSweepSemi = random.nextDouble(16.0, 28.0).toFloat(),
                pitchDecayMs = random.nextDouble(10.0, 18.0).toFloat(),
                toneHz = random.nextDouble(1500.0, 2900.0).toFloat(),
                drive = random.nextDouble(0.22, 0.38).toFloat(),
                vactrolLpg = 0.62f,
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                transientPunch = random.nextDouble(0.28, 0.48).toFloat(),
                transientIndexBoost = 0.36f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.EFM_MINIMAL -> FmDrumPatch(
                // Calibrated from Elektron MachineDrum (kick d-20 118ms, dom 52Hz, cent 247Hz)
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(105.0, 160.0).toFloat(),
                algorithm = FmAlgorithm.SERIAL_3_2_1,
                mod1Ratio = pick(1.0f, 2.0f),
                mod1Index = random.nextDouble(1.2, 2.4).toFloat(),
                mod1DecayMs = random.nextDouble(7.0, 14.0).toFloat(),
                mod2Ratio = pick(2.0f, 3.0f),
                mod2Index = random.nextDouble(0.3, 0.9).toFloat(),
                mod2DecayMs = random.nextDouble(4.0, 9.0).toFloat(),
                operatorWaveform = FmOperatorWaveform.SINE,
                pitchSweepSemi = random.nextDouble(20.0, 30.0).toFloat(),
                pitchDecayMs = random.nextDouble(9.0, 16.0).toFloat(),
                toneHz = random.nextDouble(1200.0, 2400.0).toFloat(),
                drive = random.nextDouble(0.10, 0.24).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientPunch = random.nextDouble(0.38, 0.56).toFloat(),
                transientIndexBoost = 0.48f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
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
            FmDrumGenre.AMBIENT_BELL -> FmDrumPatch(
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
                resonance = 1.0f,
                filterEnvSemi = 0f,
                filterDecayMs = 85f,
                drive = random.nextDouble(0.15, 0.30).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientIndexBoost = 0.12f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.DX_80S_ELECTRO -> FmDrumPatch(
                // Calibrated from Yamaha DX7 (kick d-20 172ms / d-30 254ms, cent 999Hz)
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(175.0, 265.0).toFloat(),
                algorithm = pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.DUAL_CARRIER_1_2),
                mod1Ratio = pick(1.5f, 2.0f),
                mod1Index = random.nextDouble(1.6, 2.8).toFloat(),
                mod1DecayMs = random.nextDouble(14.0, 28.0).toFloat(),
                mod2Ratio = pick(2.5f, 3.0f),
                mod2Index = random.nextDouble(0.4, 1.0).toFloat(),
                mod2DecayMs = random.nextDouble(6.0, 14.0).toFloat(),
                operatorWaveform = if (kickArche == 2) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
                pitchSweepSemi = random.nextDouble(18.0, 26.0).toFloat(),
                pitchDecayMs = random.nextDouble(16.0, 26.0).toFloat(),
                toneHz = random.nextDouble(1800.0, 3200.0).toFloat(),
                drive = random.nextDouble(0.14, 0.28).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientPunch = random.nextDouble(0.24, 0.42).toFloat(),
                transientIndexBoost = 0.36f,
                phaseStartDeg = 90f,
                vintageMode = kickVintage,
                seed = nextSeed()
            )
            FmDrumGenre.VOLCA_METALLIC -> FmDrumPatch(
                // Calibrated from Clavia Nord Drum (kick d-20 127ms / d-30 216ms, cent 660Hz)
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(135.0, 225.0).toFloat(),
                algorithm = pick(FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.SERIAL_3_2_1),
                mod1Ratio = pick(1.414f, 1.593f),
                mod1Index = random.nextDouble(1.6, 2.8).toFloat(),
                mod1DecayMs = random.nextDouble(12.0, 24.0).toFloat(),
                mod2Ratio = pick(2.5f, 3.17f),
                mod2Index = random.nextDouble(0.4, 1.1).toFloat(),
                mod2DecayMs = random.nextDouble(6.0, 12.0).toFloat(),
                operatorWaveform = pick(FmOperatorWaveform.SINE, FmOperatorWaveform.HALF_SINE),
                pitchSweepSemi = random.nextDouble(18.0, 28.0).toFloat(),
                pitchDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
                toneHz = random.nextDouble(1800.0, 3400.0).toFloat(),
                resonance = random.nextDouble(1.6, 2.2).toFloat(),
                filterEnvSemi = random.nextDouble(10.0, 16.0).toFloat(),
                filterDecayMs = 42f,
                drive = random.nextDouble(0.18, 0.32).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientPunch = random.nextDouble(0.28, 0.46).toFloat(),
                transientIndexBoost = 0.34f,
                phaseStartDeg = 90f,
                vintageMode = kickVintage,
                seed = nextSeed()
            )
            FmDrumGenre.DANCEHALL_90S -> FmDrumPatch(
                // Calibrated from Yamaha RY-30 (kick d-20 64ms / d-30 141ms, crest 11.0dB)
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(135.0, 220.0).toFloat(),
                algorithm = FmAlgorithm.DUAL_CARRIER_1_2,
                mod1Ratio = 1.5f,
                mod1Index = random.nextDouble(1.5, 2.7).toFloat(),
                mod1DecayMs = random.nextDouble(10.0, 20.0).toFloat(),
                mod2Ratio = 3.0f,
                mod2Index = random.nextDouble(0.4, 0.95).toFloat(),
                mod2DecayMs = random.nextDouble(5.0, 11.0).toFloat(),
                operatorWaveform = FmOperatorWaveform.HALF_SINE,
                feedback = random.nextDouble(0.05, 0.15).toFloat(),
                fbDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
                pitchSweepSemi = random.nextDouble(19.0, 28.0).toFloat(),
                pitchDecayMs = random.nextDouble(14.0, 24.0).toFloat(),
                toneHz = random.nextDouble(2600.0, 4600.0).toFloat(),
                drive = random.nextDouble(0.20, 0.36).toFloat(),
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                transientPunch = random.nextDouble(0.36, 0.54).toFloat(),
                transientIndexBoost = 0.44f,
                phaseStartDeg = 90f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.DIGITONE_CLUB -> FmDrumPatch(
                voice = DrumVoice.KICK,
                carrierHz = subKickBaseHz,
                decayMs = random.nextDouble(155.0, 305.0).toFloat(),
                algorithm = FmAlgorithm.Y_BRANCH_3_TO_12,
                mod1Ratio = 1.0f,
                mod1Index = random.nextDouble(2.1, 3.2).toFloat(),
                mod1DecayMs = random.nextDouble(9.0, 22.0).toFloat(),
                mod2Ratio = pickFloat(random, 2.0f, 3.0f, 4.0f),
                mod2Index = random.nextDouble(0.25, 0.85).toFloat(),
                mod2DecayMs = random.nextDouble(4.0, 11.0).toFloat(),
                op4Ratio = 3.0f,
                op4Index = 0.65f,
                op4DecayMs = random.nextDouble(4.0, 9.0).toFloat(),
                operatorWaveform = FmOperatorWaveform.SINE,
                feedback = random.nextDouble(0.01, 0.12).toFloat(),
                fbDecayMs = random.nextDouble(12.0, 24.0).toFloat(),
                pitchSweepSemi = random.nextDouble(16.0, 27.0).toFloat(),
                pitchDecayMs = random.nextDouble(14.0, 28.0).toFloat(),
                filterEnvSemi = 14f,
                resonance = 1.45f,
                toneHz = random.nextDouble(1400.0, 3000.0).toFloat(),
                drive = random.nextDouble(0.10, 0.26).toFloat(),
                driveCharacter = kickDriveChar,
                transientPunch = random.nextDouble(0.18, 0.42).toFloat(),
                transientIndexBoost = 0.52f,
                phaseStartDeg = pickFloat(random, 45f, 65f, 90f),
                vintageMode = kickVintage,
                seed = nextSeed()
            )
            else -> error("Unhandled FM kick genre: $targetGenre")
        }.validated()
        pads.add(KitPad(0, "FM Kick ${Sub808Synth.noteName(subKickMidi)}", ShortArray(0), muteGroup = 0, fmPatch = kick1))

        // Pad 02: FM Zap / Laser / Punch Kick (scale-locked to 5th/root sub register)
        val warmSubKick2 = targetGenre in setOf(FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z)
        val kick2 = FmDrumPatch(
            voice = DrumVoice.KICK,
            carrierHz = percussionScaleHz(scale.fifthNote(subKickMidi), subKickMidi, scale, 48f, 78f),
            decayMs = when (targetGenre) {
                FmDrumGenre.GABBER_DIST_FM -> random.nextDouble(190.0, 320.0).toFloat()
                FmDrumGenre.EFM_MINIMAL -> random.nextDouble(85.0, 140.0).toFloat()
                FmDrumGenre.WEST_COAST_FM -> random.nextDouble(100.0, 160.0).toFloat()
                else -> random.nextDouble(105.0, 220.0).toFloat()
            },
            algorithm = pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.DUAL_CARRIER_1_2),
            mod1Ratio = pick(0.5f, 1.0f, 1.5f, 2.0f),
            mod1Index = random.nextDouble(0.9, 2.1).toFloat(),
            mod1DecayMs = random.nextDouble(8.0, 18.0).toFloat(),
            mod2Ratio = pick(2.0f, 3.0f, 4.0f),
            mod2Index = random.nextDouble(0.2, 0.72).toFloat(),
            mod2DecayMs = random.nextDouble(4.0, 9.0).toFloat(),
            op4Ratio = 4.0f,
            op4Index = if (targetGenre == FmDrumGenre.DIGITONE_CLUB) random.nextDouble(0.22, 0.56).toFloat() else 0f,
            op4DecayMs = random.nextDouble(5.0, 10.0).toFloat(),
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.LOFI_TX81Z, FmDrumGenre.WEST_COAST_FM)) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            feedback = random.nextDouble(0.02, 0.14).toFloat(),
            pitchSweepSemi = when {
                targetGenre == FmDrumGenre.GABBER_DIST_FM -> random.nextDouble(22.0, 32.0).toFloat()
                warmSubKick2 -> random.nextDouble(12.0, 20.0).toFloat()
                else -> random.nextDouble(19.0, 29.0).toFloat()
            },
            pitchDecayMs = random.nextDouble(10.0, 22.0).toFloat(),
            toneHz = if (warmSubKick2) random.nextDouble(1400.0, 2800.0).toFloat() else random.nextDouble(1800.0, 3600.0).toFloat(),
            resonance = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 1.6f else 1.0f,
            filterEnvSemi = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 14f else 0f,
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) random.nextDouble(0.38, 0.62).toFloat() else random.nextDouble(0.12, 0.26).toFloat(),
            driveCharacter = if (targetGenre == FmDrumGenre.WEST_COAST_FM) DriveCharacter.WAVEFOLD else kickDriveChar,
            transientPunch = random.nextDouble(0.22, 0.44).toFloat(),
            transientIndexBoost = if (warmSubKick2) 0.22f else 0.36f,
            vintageMode = kickVintage,
            seed = nextSeed()
        ).validated()
        val kick2Name = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) "FM Crunch Kick" else "FM Zap Kick"
        pads.add(KitPad(1, kick2Name, ShortArray(0), muteGroup = 0, fmPatch = kick2))

        // Pad 03: Genre-Calibrated FM Feedback Snare
        val snareArche = random.nextInt(3)
        val snare = when (targetGenre) {
            FmDrumGenre.FS1R_FORMANT -> FmDrumPatch(
                // Calibrated from Yamaha FS1R (snare d-20 86ms, dom 160Hz, cent 5859Hz)
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(155.0, 210.0).toFloat(),
                decayMs = random.nextDouble(85.0, 138.0).toFloat(),
                algorithm = FmAlgorithm.Y_BRANCH_3_TO_12,
                mod1Ratio = pick(1.5f, 2.0f),
                mod1FixedHz = random.nextDouble(620.0, 1150.0).toFloat(),
                mod1Index = random.nextDouble(2.0, 3.8).toFloat(),
                mod1DecayMs = random.nextDouble(18.0, 42.0).toFloat(),
                mod2Ratio = pick(3.61f, 4.91f),
                mod2Index = random.nextDouble(1.4, 2.8).toFloat(),
                mod2DecayMs = random.nextDouble(26.0, 56.0).toFloat(),
                op4Ratio = 6.32f,
                op4Index = random.nextDouble(0.7, 1.5).toFloat(),
                op4DecayMs = 14f,
                operatorWaveform = FmOperatorWaveform.SINE,
                feedback = random.nextDouble(0.24, 0.48).toFloat(),
                pitchSweepSemi = random.nextDouble(6.0, 12.0).toFloat(),
                pitchDecayMs = 10f,
                noiseMix = random.nextDouble(0.36, 0.56).toFloat(),
                noiseDecayMs = random.nextDouble(72.0, 122.0).toFloat(),
                noiseHpHz = random.nextDouble(2000.0, 3100.0).toFloat(),
                toneHz = random.nextDouble(5800.0, 9200.0).toFloat(),
                resonance = random.nextDouble(2.0, 2.6).toFloat(),
                filterEnvSemi = random.nextDouble(18.0, 26.0).toFloat(),
                filterDecayMs = random.nextDouble(50.0, 88.0).toFloat(),
                drive = random.nextDouble(0.10, 0.22).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                opDetuneCents = 8f,
                transientIndexBoost = 0.26f,
                formantMix = 0.46f,
                modPitchSweepSemi = 9f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.WEST_COAST_FM -> FmDrumPatch(
                // Calibrated from Clavia Nord-Modular (snare d-20 64ms, dom 238Hz, cent 5435Hz)
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(205.0, 275.0).toFloat(),
                decayMs = random.nextDouble(65.0, 112.0).toFloat(),
                algorithm = FmAlgorithm.PARALLEL_23_1,
                mod1Ratio = pick(1.414f, 1.593f, 2.0f),
                mod1Index = random.nextDouble(2.4, 4.4).toFloat(),
                mod1DecayMs = random.nextDouble(14.0, 32.0).toFloat(),
                mod2Ratio = pick(3.14f, 4.41f),
                mod2Index = random.nextDouble(1.8, 3.4).toFloat(),
                mod2DecayMs = random.nextDouble(18.0, 40.0).toFloat(),
                op4Ratio = 5.83f,
                op4Index = random.nextDouble(0.8, 1.8).toFloat(),
                op4DecayMs = 12f,
                operatorWaveform = FmOperatorWaveform.HALF_SINE,
                feedback = random.nextDouble(0.32, 0.62).toFloat(),
                pitchSweepSemi = random.nextDouble(8.0, 16.0).toFloat(),
                pitchDecayMs = 9f,
                noiseMix = random.nextDouble(0.28, 0.48).toFloat(),
                noiseDecayMs = random.nextDouble(52.0, 96.0).toFloat(),
                noiseHpHz = 2200f,
                toneHz = random.nextDouble(5600.0, 9400.0).toFloat(),
                drive = random.nextDouble(0.24, 0.42).toFloat(),
                driveCharacter = DriveCharacter.WAVEFOLD,
                vactrolLpg = 0.56f,
                transientPunch = 0.32f,
                transientIndexBoost = 0.36f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.EFM_MINIMAL -> FmDrumPatch(
                // Calibrated from Elektron MachineDrum (snare d-20 57ms, cent 5360Hz, crest 9.4dB)
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(185.0, 260.0).toFloat(),
                decayMs = random.nextDouble(65.0, 115.0).toFloat(),
                algorithm = pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12),
                mod1Ratio = pick(1.414f, 2.0f),
                mod1FixedHz = random.nextDouble(1200.0, 2200.0).toFloat(),
                mod1Index = random.nextDouble(2.0, 3.6).toFloat(),
                mod1DecayMs = random.nextDouble(12.0, 26.0).toFloat(),
                mod2Ratio = pick(3.5f, 4.65f),
                mod2Index = random.nextDouble(1.4, 2.8).toFloat(),
                mod2DecayMs = random.nextDouble(16.0, 36.0).toFloat(),
                op4Ratio = 6.41f,
                op4Index = random.nextDouble(0.6, 1.4).toFloat(),
                op4DecayMs = 10f,
                operatorWaveform = FmOperatorWaveform.SINE,
                feedback = random.nextDouble(0.24, 0.50).toFloat(),
                pitchSweepSemi = random.nextDouble(8.0, 14.0).toFloat(),
                pitchDecayMs = 8f,
                noiseMix = random.nextDouble(0.30, 0.50).toFloat(),
                noiseDecayMs = random.nextDouble(50.0, 90.0).toFloat(),
                noiseHpHz = 2800f,
                toneHz = random.nextDouble(5400.0, 8800.0).toFloat(),
                drive = random.nextDouble(0.14, 0.28).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                transientPunch = 0.34f,
                transientIndexBoost = 0.42f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(180.0, 260.0).toFloat(),
                decayMs = random.nextDouble(115.0, 195.0).toFloat(),
                algorithm = if (targetGenre == FmDrumGenre.VOLCA_METALLIC) FmAlgorithm.PARALLEL_23_1 else pick(FmAlgorithm.CROSS_FB_METAL, FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12),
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
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.LOFI_TX81Z -> FmDrumPatch(
                // DX_80S_ELECTRO calibrated to DX7 (cent 9248Hz / r85 11250Hz); LOFI_TX81Z to SY22 (cent 4011Hz / hi4k 7%)
                voice = DrumVoice.SNARE,
                carrierHz = if (targetGenre == FmDrumGenre.DX_80S_ELECTRO) random.nextDouble(185.0, 235.0).toFloat() else random.nextDouble(160.0, 225.0).toFloat(),
                decayMs = if (targetGenre == FmDrumGenre.DX_80S_ELECTRO) random.nextDouble(130.0, 210.0).toFloat() else random.nextDouble(110.0, 185.0).toFloat(),
                algorithm = pick(FmAlgorithm.Y_BRANCH_3_TO_12, FmAlgorithm.SERIAL_3_2_1),
                mod1Ratio = pick(1.5f, 2.0f),
                mod1FixedHz = 0f,
                mod1Index = random.nextDouble(2.4, 4.4).toFloat(),
                mod1DecayMs = random.nextDouble(35.0, 72.0).toFloat(),
                mod2Ratio = pick(4.0f, 5.0f),
                mod2Index = random.nextDouble(2.4, 4.6).toFloat(),
                mod2DecayMs = random.nextDouble(45.0, 88.0).toFloat(),
                op4Ratio = 7.0f,
                op4Index = random.nextDouble(1.2, 2.8).toFloat(),
                op4DecayMs = random.nextDouble(14.0, 30.0).toFloat(),
                operatorWaveform = FmOperatorWaveform.HALF_SINE,
                feedback = random.nextDouble(0.32, 0.54).toFloat(),
                fbDecayMs = random.nextDouble(32.0, 70.0).toFloat(),
                pitchSweepSemi = random.nextDouble(8.0, 15.0).toFloat(),
                pitchDecayMs = 14f,
                noiseMix = if (targetGenre == FmDrumGenre.DX_80S_ELECTRO) random.nextDouble(0.46, 0.68).toFloat() else random.nextDouble(0.28, 0.46).toFloat(),
                noiseDecayMs = random.nextDouble(105.0, 170.0).toFloat(),
                noiseHpHz = 1800f,
                toneHz = if (targetGenre == FmDrumGenre.LOFI_TX81Z) random.nextDouble(4200.0, 6200.0).toFloat() else random.nextDouble(10500.0, 13500.0).toFloat(),
                drive = random.nextDouble(0.20, 0.36).toFloat(),
                driveCharacter = driveChar,
                opDetuneCents = 4f,
                transientIndexBoost = 0.28f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.IDM_GLITCH -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(220.0, 340.0).toFloat(),
                decayMs = random.nextDouble(38.0, 78.0).toFloat(),
                algorithm = pick(FmAlgorithm.CROSS_FB_METAL, FmAlgorithm.RING_MOD_12_3),
                mod1Ratio = pickFloat(random, 1.414f, 2.718f, 3.1416f),
                mod1Index = random.nextDouble(3.0, 5.2).toFloat(),
                mod1DecayMs = random.nextDouble(8.0, 20.0).toFloat(),
                mod2Ratio = pickFloat(random, 4.73f, 6.13f, 7.42f),
                mod2Index = random.nextDouble(2.4, 4.2).toFloat(),
                mod2DecayMs = random.nextDouble(10.0, 24.0).toFloat(),
                op4Ratio = 9.17f,
                op4Index = 1.4f,
                op4DecayMs = 8f,
                operatorWaveform = FmOperatorWaveform.QUARTER_SINE,
                feedback = random.nextDouble(0.45, 0.78).toFloat(),
                pitchSweepSemi = random.nextDouble(12.0, 22.0).toFloat(),
                pitchDecayMs = 7f,
                noiseMix = random.nextDouble(0.24, 0.44).toFloat(),
                noiseDecayMs = random.nextDouble(32.0, 68.0).toFloat(),
                noiseHpHz = 3200f,
                toneHz = random.nextDouble(8500.0, 14000.0).toFloat(),
                drive = random.nextDouble(0.22, 0.40).toFloat(),
                driveCharacter = DriveCharacter.WAVEFOLD,
                transientPunch = 0.46f,
                transientIndexBoost = 0.52f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.HYPERPOP -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(235.0, 325.0).toFloat(),
                decayMs = random.nextDouble(95.0, 165.0).toFloat(),
                algorithm = FmAlgorithm.RING_MOD_12_3,
                mod1Ratio = pickFloat(random, 2.0f, 2.5f, 3.0f),
                mod1Index = random.nextDouble(3.8, 6.2).toFloat(),
                mod1DecayMs = random.nextDouble(24.0, 48.0).toFloat(),
                mod2Ratio = pickFloat(random, 5.41f, 6.83f),
                mod2Index = random.nextDouble(2.8, 4.8).toFloat(),
                mod2DecayMs = random.nextDouble(32.0, 68.0).toFloat(),
                op4Ratio = 8.17f,
                op4Index = 1.9f,
                op4DecayMs = 16f,
                operatorWaveform = FmOperatorWaveform.FOLDED_SINE,
                feedback = random.nextDouble(0.42, 0.72).toFloat(),
                pitchSweepSemi = random.nextDouble(12.0, 20.0).toFloat(),
                pitchDecayMs = 11f,
                noiseMix = random.nextDouble(0.36, 0.58).toFloat(),
                noiseDecayMs = random.nextDouble(80.0, 138.0).toFloat(),
                noiseHpHz = 2800f,
                toneHz = random.nextDouble(12200.0, 16200.0).toFloat(),
                resonance = 1.75f,
                filterEnvSemi = 18f,
                drive = random.nextDouble(0.30, 0.52).toFloat(),
                driveCharacter = driveChar,
                transientPunch = 0.42f,
                transientIndexBoost = 0.48f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            FmDrumGenre.FOOTWORK_JUKE -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(190.0, 255.0).toFloat(),
                decayMs = random.nextDouble(62.0, 112.0).toFloat(),
                algorithm = FmAlgorithm.SERIAL_3_2_1,
                mod1Ratio = pickFloat(random, 1.5f, 2.0f),
                mod1Index = random.nextDouble(2.4, 4.0).toFloat(),
                mod1DecayMs = random.nextDouble(14.0, 30.0).toFloat(),
                mod2Ratio = pickFloat(random, 3.5f, 4.5f),
                mod2Index = random.nextDouble(1.8, 3.2).toFloat(),
                mod2DecayMs = random.nextDouble(18.0, 42.0).toFloat(),
                op4Ratio = 6.41f,
                op4Index = 0.9f,
                op4DecayMs = 10f,
                operatorWaveform = FmOperatorWaveform.HALF_SINE,
                feedback = random.nextDouble(0.28, 0.52).toFloat(),
                pitchSweepSemi = random.nextDouble(9.0, 16.0).toFloat(),
                pitchDecayMs = 9f,
                noiseMix = random.nextDouble(0.38, 0.62).toFloat(),
                noiseDecayMs = random.nextDouble(50.0, 92.0).toFloat(),
                noiseHpHz = 2200f,
                toneHz = random.nextDouble(7600.0, 11600.0).toFloat(),
                drive = random.nextDouble(0.22, 0.38).toFloat(),
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                transientPunch = 0.44f,
                transientIndexBoost = 0.42f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            else -> FmDrumPatch(
                voice = DrumVoice.SNARE,
                carrierHz = random.nextDouble(175.0, 255.0).toFloat(),
                decayMs = if (targetGenre == FmDrumGenre.DANCEHALL_90S) random.nextDouble(95.0, 155.0).toFloat() else random.nextDouble(105.0, 190.0).toFloat(),
                algorithm = if (targetGenre in setOf(FmDrumGenre.LIQUID_DNB, FmDrumGenre.DIGITONE_CLUB)) {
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
                operatorWaveform = if (snareArche == 1) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
                feedback = random.nextDouble(0.28, 0.62).toFloat(),
                fbDecayMs = random.nextDouble(30.0, 68.0).toFloat(),
                pitchSweepSemi = random.nextDouble(7.0, 14.0).toFloat(),
                pitchDecayMs = random.nextDouble(9.0, 18.0).toFloat(),
                noiseMix = random.nextDouble(0.32, 0.56).toFloat(),
                noiseDecayMs = random.nextDouble(85.0, 155.0).toFloat(),
                noiseHpHz = random.nextDouble(1350.0, 2350.0).toFloat(),
                toneHz = random.nextDouble(7200.0, 12200.0).toFloat(),
                resonance = 1.0f,
                filterEnvSemi = 0f,
                filterDecayMs = 75f,
                drive = random.nextDouble(0.16, 0.34).toFloat(),
                driveCharacter = kickDriveChar,
                transientPunch = if (targetGenre == FmDrumGenre.DANCEHALL_90S) 0.38f else 0.25f,
                transientIndexBoost = if (targetGenre == FmDrumGenre.AMBIENT_BELL) 0.12f else 0.28f,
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
                FmDrumGenre.LIQUID_DNB -> random.nextDouble(340.0, 470.0).toFloat()
                FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z -> random.nextDouble(235.0, 340.0).toFloat()
                else -> random.nextDouble(275.0, 425.0).toFloat()
            },
            decayMs = when (targetGenre) {
                FmDrumGenre.WEST_COAST_FM -> random.nextDouble(65.0, 110.0).toFloat()
                FmDrumGenre.EFM_MINIMAL -> random.nextDouble(75.0, 125.0).toFloat()
                FmDrumGenre.DIGITONE_CLUB -> random.nextDouble(85.0, 140.0).toFloat()
                FmDrumGenre.LIQUID_DNB -> random.nextDouble(80.0, 138.0).toFloat()
                FmDrumGenre.AMBIENT_BELL -> random.nextDouble(150.0, 250.0).toFloat()
                else -> random.nextDouble(110.0, 205.0).toFloat()
            },
            algorithm = when {
                targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM) -> FmAlgorithm.RING_MOD_12_3
                clapArche == 2 -> FmAlgorithm.Y_BRANCH_3_TO_12
                else -> FmAlgorithm.PARALLEL_23_1
            },
            mod1Ratio = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.LOFI_TX81Z)) pick(2.0f, 2.5f) else pick(2.756f, 3.14f),
            mod1Index = random.nextDouble(2.2, 4.6).toFloat(),
            mod1DecayMs = random.nextDouble(30.0, 68.0).toFloat(),
            mod2Ratio = if (targetGenre == FmDrumGenre.DX_80S_ELECTRO) 5.0f else pick(5.404f, 6.13f),
            mod2Index = random.nextDouble(1.6, 3.8).toFloat(),
            mod2DecayMs = random.nextDouble(36.0, 78.0).toFloat(),
            op4Ratio = 6.83f,
            op4Index = random.nextDouble(0.7, 1.8).toFloat(),
            op4DecayMs = random.nextDouble(16.0, 38.0).toFloat(),
            operatorWaveform = when {
                targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.LOFI_TX81Z) -> FmOperatorWaveform.HALF_SINE
                clapArche == 1 -> FmOperatorWaveform.HALF_SINE
                else -> FmOperatorWaveform.SINE
            },
            feedback = random.nextDouble(0.38, 0.72).toFloat(),
            fbDecayMs = random.nextDouble(38.0, 82.0).toFloat(),
            noiseMix = random.nextDouble(0.58, 0.84).toFloat(),
            noiseDecayMs = when (targetGenre) {
                FmDrumGenre.LIQUID_DNB, FmDrumGenre.EFM_MINIMAL -> random.nextDouble(75.0, 120.0).toFloat()
                FmDrumGenre.WEST_COAST_FM -> random.nextDouble(55.0, 98.0).toFloat()
                else -> random.nextDouble(105.0, 180.0).toFloat()
            } * (if (shortNoiseTail) 0.68f else 1f),
            noiseHpHz = random.nextDouble(1050.0, 1850.0).toFloat(),
            toneHz = when (targetGenre) {
                FmDrumGenre.LOFI_TX81Z -> 6400f
                FmDrumGenre.FS1R_FORMANT -> random.nextDouble(5600.0, 8400.0).toFloat()
                else -> random.nextDouble(7200.0, 11800.0).toFloat()
            },
            resonance = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 1.8f else if (clapArche == 2) random.nextDouble(1.3, 2.2).toFloat() else 1.0f,
            filterEnvSemi = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 16f else 0f,
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) random.nextDouble(0.28, 0.44).toFloat() else random.nextDouble(0.14, 0.30).toFloat(),
            driveCharacter = if (targetGenre == FmDrumGenre.WEST_COAST_FM) DriveCharacter.WAVEFOLD else kickDriveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(3, "FM Clap", ShortArray(0), muteGroup = 0, fmPatch = clap))

        // Pad 05: Genre-Calibrated FM Closed Hat (Mute Group 1)
        val hatArche = random.nextInt(3)
        val isGrittyHat = targetGenre in GRITTY_GENRES
        val hatClosed = FmDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            carrierHz = if (targetGenre == FmDrumGenre.LOFI_TX81Z) random.nextDouble(640.0, 880.0).toFloat()
                else if (targetGenre == FmDrumGenre.HYPERPOP) random.nextDouble(920.0, 1280.0).toFloat()
                else random.nextDouble(740.0, 1080.0).toFloat(),
            decayMs = when (targetGenre) {
                FmDrumGenre.EFM_MINIMAL -> random.nextDouble(16.0, 30.0).toFloat()
                FmDrumGenre.IDM_GLITCH -> random.nextDouble(14.0, 28.0).toFloat()
                FmDrumGenre.FOOTWORK_JUKE -> random.nextDouble(15.0, 29.0).toFloat()
                FmDrumGenre.LIQUID_DNB, FmDrumGenre.DANCEHALL_90S -> random.nextDouble(18.0, 36.0).toFloat()
                FmDrumGenre.WEST_COAST_FM -> random.nextDouble(20.0, 42.0).toFloat()
                else -> random.nextDouble(22.0, 48.0).toFloat()
            },
            algorithm = when {
                targetGenre in GRITTY_GENRES || targetGenre == FmDrumGenre.HYPERPOP -> FmAlgorithm.RING_MOD_12_3
                targetGenre == FmDrumGenre.IDM_GLITCH -> FmAlgorithm.CROSS_FB_METAL
                hatArche == 2 -> FmAlgorithm.PARALLEL_23_1
                else -> FmAlgorithm.SERIAL_3_2_1
            },
            mod1Ratio = pick(2.756f, 3.1416f, 3.61f),
            mod1Index = if (isGrittyHat) random.nextDouble(4.4, 7.2).toFloat() else random.nextDouble(2.6, 5.0).toFloat(),
            mod1DecayMs = random.nextDouble(18.0, 40.0).toFloat(),
            mod2Ratio = pick(6.83f, 7.414f, 8.21f),
            mod2Index = if (isGrittyHat) random.nextDouble(3.6, 6.4).toFloat() else random.nextDouble(2.0, 4.2).toFloat(),
            mod2DecayMs = random.nextDouble(16.0, 36.0).toFloat(),
            op4Ratio = 9.17f,
            op4Index = if (isGrittyHat) random.nextDouble(1.8, 3.8).toFloat() else random.nextDouble(1.0, 2.4).toFloat(),
            op4DecayMs = random.nextDouble(14.0, 32.0).toFloat(),
            operatorWaveform = if (isGrittyHat || targetGenre == FmDrumGenre.WEST_COAST_FM) FmOperatorWaveform.ABS_SINE else FmOperatorWaveform.SINE,
            feedback = if (isGrittyHat) random.nextDouble(0.62, 0.85).toFloat() else random.nextDouble(0.38, 0.64).toFloat(),
            fbDecayMs = random.nextDouble(18.0, 42.0).toFloat(),
            noiseMix = if (isGrittyHat) random.nextDouble(0.38, 0.56).toFloat() else random.nextDouble(0.52, 0.72).toFloat(),
            noiseDecayMs = random.nextDouble(24.0, 48.0).toFloat(),
            noiseHpHz = if (targetGenre == FmDrumGenre.EFM_MINIMAL) random.nextDouble(7800.0, 10400.0).toFloat() else random.nextDouble(6800.0, 9600.0).toFloat(),
            toneHz = when (targetGenre) {
                FmDrumGenre.LOFI_TX81Z -> random.nextDouble(6800.0, 8800.0).toFloat()
                FmDrumGenre.FS1R_FORMANT -> random.nextDouble(11500.0, 15000.0).toFloat()
                else -> random.nextDouble(12400.0, 16200.0).toFloat()
            },
            attackMs = 0.4f,
            transientPunch = if (targetGenre == FmDrumGenre.DANCEHALL_90S) 0.34f else 0.24f,
            drive = if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) 0.24f else 0.08f,
            opDetuneCents = when (targetGenre) {
                FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> 9f
                FmDrumGenre.AMBIENT_BELL, FmDrumGenre.FS1R_FORMANT -> 8f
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
            decayMs = when (targetGenre) {
                FmDrumGenre.EFM_MINIMAL -> random.nextDouble(160.0, 280.0).toFloat()
                FmDrumGenre.FS1R_FORMANT -> random.nextDouble(190.0, 310.0).toFloat()
                FmDrumGenre.WEST_COAST_FM -> random.nextDouble(200.0, 330.0).toFloat()
                else -> random.nextDouble(240.0, 430.0).toFloat()
            },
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
                targetGenre == FmDrumGenre.EFM_MINIMAL -> random.nextDouble(560.0, 880.0).toFloat()
                isTimbaleRim -> random.nextDouble(420.0, 640.0).toFloat()
                else -> random.nextDouble(360.0, 580.0).toFloat()
            },
            decayMs = when {
                targetGenre == FmDrumGenre.EFM_MINIMAL -> random.nextDouble(20.0, 44.0).toFloat()
                targetGenre == FmDrumGenre.WEST_COAST_FM -> random.nextDouble(30.0, 62.0).toFloat()
                targetGenre == FmDrumGenre.FS1R_FORMANT -> random.nextDouble(32.0, 56.0).toFloat()
                isTimbaleRim -> random.nextDouble(65.0, 115.0).toFloat()
                else -> random.nextDouble(45.0, 98.0).toFloat()
            },
            algorithm = if (targetGenre in setOf(FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) FmAlgorithm.RING_MOD_12_3 else FmAlgorithm.PARALLEL_23_1,
            mod1Ratio = when {
                targetGenre == FmDrumGenre.VOLCA_METALLIC -> 2.73f
                targetGenre == FmDrumGenre.WEST_COAST_FM -> 1.5f
                isTimbaleRim -> 1.593f
                else -> pick(1.414f, 1.732f, 2.13f)
            },
            mod1Index = random.nextDouble(2.4, 5.4).toFloat(),
            mod1DecayMs = random.nextDouble(14.0, 32.0).toFloat(),
            mod2Ratio = pick(4.12f, 4.65f, 5.41f),
            mod2Index = random.nextDouble(1.5, 3.8).toFloat(),
            mod2DecayMs = random.nextDouble(8.0, 19.0).toFloat(),
            mod1FixedHz = when (targetGenre) {
                FmDrumGenre.DIGITONE_CLUB -> random.nextDouble(1450.0, 2400.0).toFloat()
                FmDrumGenre.FS1R_FORMANT -> random.nextDouble(900.0, 1600.0).toFloat()
                FmDrumGenre.EFM_MINIMAL -> random.nextDouble(1800.0, 3200.0).toFloat()
                else -> 0f
            },
            mod2FixedHz = 0f,
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.DANCEHALL_90S, FmDrumGenre.LOFI_TX81Z, FmDrumGenre.WEST_COAST_FM)) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            feedback = random.nextDouble(0.15, 0.48).toFloat(),
            pitchSweepSemi = if (isTimbaleRim) random.nextDouble(8.0, 16.0).toFloat() else random.nextDouble(4.0, 12.0).toFloat(),
            pitchDecayMs = if (isTimbaleRim) 14f else 8f,
            op4Ratio = 6.13f,
            op4Index = if (targetGenre in GRITTY_GENRES || targetGenre == FmDrumGenre.HYPERPOP || targetGenre == FmDrumGenre.IDM_GLITCH) 0.9f else 0f,
            op4DecayMs = 10f,
            resonance = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 2.0f else 1.0f,
            formantMix = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 0.38f else 0f,
            toneHz = random.nextDouble(6200.0, 13400.0).toFloat(),
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) 0.34f else 0.18f,
            opDetuneCents = if (targetGenre in GRITTY_GENRES) 9f else 4f,
            transientPunch = if (targetGenre == FmDrumGenre.WEST_COAST_FM) 0.44f else 0f,
            transientIndexBoost = if (targetGenre == FmDrumGenre.WEST_COAST_FM) 0.56f else 0.45f,
            articulation = if (targetGenre == FmDrumGenre.WEST_COAST_FM || random.nextInt(4) == 0) VoiceArticulation.SIDESTICK else VoiceArticulation.STANDARD,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val rimName = when (targetGenre) {
            FmDrumGenre.DANCEHALL_90S -> "FM Timbale Rim"
            FmDrumGenre.GABBER_DIST_FM -> "FM Anvil Rim"
            FmDrumGenre.LOFI_TX81Z -> "FM Tape Rim"
            FmDrumGenre.FS1R_FORMANT -> "FM Formant Rim"
            FmDrumGenre.WEST_COAST_FM -> "FM Buchla Clack"
            FmDrumGenre.EFM_MINIMAL -> "FM EFM Click"
            else -> "FM Glass Rim"
        }
        pads.add(KitPad(7, rimName, ShortArray(0), muteGroup = 0, fmPatch = rim))

        // Pad 09: Scale-Root Tuned Rubbery FM Low Tom
        val tomLowHz = Sub808Synth.noteToHz(scale.octaveNote(subKickMidi, 1)).toFloat()
        val tomLow = FmDrumPatch(
            voice = DrumVoice.TOM,
            carrierHz = tomLowHz,
            decayMs = when (targetGenre) {
                FmDrumGenre.EFM_MINIMAL -> random.nextDouble(95.0, 175.0).toFloat()
                FmDrumGenre.IDM_GLITCH -> random.nextDouble(58.0, 118.0).toFloat()
                FmDrumGenre.FOOTWORK_JUKE -> random.nextDouble(102.0, 168.0).toFloat()
                FmDrumGenre.LIQUID_DNB -> random.nextDouble(125.0, 210.0).toFloat()
                FmDrumGenre.WEST_COAST_FM -> random.nextDouble(150.0, 260.0).toFloat()
                else -> random.nextDouble(175.0, 320.0).toFloat()
            },
            algorithm = when {
                targetGenre == FmDrumGenre.DX_80S_ELECTRO -> FmAlgorithm.DUAL_CARRIER_1_2
                targetGenre == FmDrumGenre.GABBER_DIST_FM || targetGenre == FmDrumGenre.HYPERPOP -> FmAlgorithm.RING_MOD_12_3
                else -> pick(FmAlgorithm.SERIAL_3_2_1, FmAlgorithm.Y_BRANCH_3_TO_12)
            },
            mod1Ratio = when (targetGenre) {
                FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM, FmDrumGenre.IDM_GLITCH -> pickFloat(random, 1.414f, 1.732f)
                FmDrumGenre.WEST_COAST_FM -> 1.5f
                else -> pickFloat(random, 1.0f, 1.5f)
            },
            mod1Index = random.nextDouble(1.6, 3.8).toFloat(),
            mod1DecayMs = random.nextDouble(32.0, 78.0).toFloat(),
            mod2Ratio = pickFloat(random, 2.5f, 3.0f, 3.5f),
            mod2Index = random.nextDouble(0.45, 1.6).toFloat(),
            mod2DecayMs = random.nextDouble(14.0, 34.0).toFloat(),
            op4Ratio = 4.17f,
            op4Index = if (targetGenre == FmDrumGenre.FOOTWORK_JUKE || targetGenre == FmDrumGenre.HYPERPOP || targetGenre == FmDrumGenre.IDM_GLITCH) 0.55f else 0f,
            op4DecayMs = 12f,
            operatorWaveform = if (targetGenre in setOf(FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.LOFI_TX81Z, FmDrumGenre.WEST_COAST_FM)) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            pitchSweepSemi = when (targetGenre) {
                FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.EFM_MINIMAL -> random.nextDouble(16.0, 26.0).toFloat()
                FmDrumGenre.WEST_COAST_FM -> random.nextDouble(14.0, 22.0).toFloat()
                else -> random.nextDouble(9.0, 19.0).toFloat()
            },
            pitchDecayMs = random.nextDouble(22.0, 44.0).toFloat(),
            toneHz = when (targetGenre) {
                FmDrumGenre.LOFI_TX81Z -> random.nextDouble(2200.0, 3800.0).toFloat()
                FmDrumGenre.VOLCA_METALLIC -> random.nextDouble(4800.0, 8200.0).toFloat()
                else -> random.nextDouble(2800.0, 6200.0).toFloat()
            },
            resonance = when (targetGenre) {
                FmDrumGenre.FS1R_FORMANT -> 1.6f
                FmDrumGenre.VOLCA_METALLIC -> 1.65f
                else -> 1.0f
            },
            filterEnvSemi = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 14f else 0f,
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) 0.44f else 0.16f,
            driveCharacter = driveChar,
            opDetuneCents = if (targetGenre == FmDrumGenre.DX_80S_ELECTRO) 6f else 3f,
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
        val third = if (scale == MusicalScale.MAJOR) 4 else 3
        val malletOffset = pickInt(random, 0, third, 5, 7)
        val malletMidi = scale.octaveNote(subKickMidi, 2).let { scale.quantizeSemitoneOffset(it, malletOffset) }
        val mallet = FmDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = Sub808Synth.noteToHz(malletMidi).toFloat().let { if (it < 260f) it * 2f else it },
            decayMs = when (targetGenre) {
                FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z -> random.nextDouble(140.0, 250.0).toFloat()
                FmDrumGenre.EFM_MINIMAL -> random.nextDouble(65.0, 125.0).toFloat()
                FmDrumGenre.IDM_GLITCH -> random.nextDouble(34.0, 78.0).toFloat()
                else -> random.nextDouble(90.0, 200.0).toFloat()
            },
            algorithm = when (targetGenre) {
                FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> FmAlgorithm.RING_MOD_12_3
                FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.IDM_GLITCH -> FmAlgorithm.CROSS_FB_METAL
                FmDrumGenre.WEST_COAST_FM -> FmAlgorithm.Y_BRANCH_3_TO_12
                FmDrumGenre.AMBIENT_BELL -> FmAlgorithm.PARALLEL_4_CARRIER
                FmDrumGenre.DIGITONE_CLUB -> FmAlgorithm.DUAL_STACK_43_21
                FmDrumGenre.HYPERPOP -> FmAlgorithm.PARALLEL_4_CARRIER
                else -> pick(FmAlgorithm.PARALLEL_23_1, FmAlgorithm.SERIAL_3_2_1)
            },
            mod1Ratio = when (targetGenre) {
                FmDrumGenre.AMBIENT_BELL -> 2.756f
                FmDrumGenre.WEST_COAST_FM -> 1.5f
                FmDrumGenre.EFM_MINIMAL -> 2.0f
                FmDrumGenre.IDM_GLITCH -> 3.1416f
                else -> pickFloat(random, 1.5f, 2.0f, 2.414f)
            },
            mod1Index = random.nextDouble(1.8, 3.8).toFloat(),
            mod1DecayMs = random.nextDouble(18.0, 44.0).toFloat(),
            mod2Ratio = if (targetGenre in GRITTY_GENRES) 5.13f else pickFloat(random, 3.0f, 3.98f, 4.41f),
            mod2Index = random.nextDouble(1.1, 2.8).toFloat(),
            mod2DecayMs = random.nextDouble(8.0, 20.0).toFloat(),
            op4Ratio = 5.404f,
            op4Index = when (targetGenre) {
                FmDrumGenre.AMBIENT_BELL -> 0.72f
                FmDrumGenre.FS1R_FORMANT -> 0.65f
                FmDrumGenre.HYPERPOP -> 1.15f
                else -> 0f
            },
            op4DecayMs = 14f,
            operatorWaveform = when (targetGenre) {
                FmDrumGenre.LOFI_TX81Z -> FmOperatorWaveform.HALF_SINE
                FmDrumGenre.WEST_COAST_FM, FmDrumGenre.HYPERPOP -> FmOperatorWaveform.FOLDED_SINE
                FmDrumGenre.AMBIENT_BELL, FmDrumGenre.FS1R_FORMANT -> FmOperatorWaveform.DOUBLE_SINE
                FmDrumGenre.DANCEHALL_90S, FmDrumGenre.EFM_MINIMAL, FmDrumGenre.IDM_GLITCH -> FmOperatorWaveform.QUARTER_SINE
                else -> FmOperatorWaveform.SINE
            },
            pitchSweepSemi = if (targetGenre == FmDrumGenre.WEST_COAST_FM) random.nextDouble(10.0, 18.0).toFloat() else 0f,
            modPitchSweepSemi = if (targetGenre == FmDrumGenre.DANCEHALL_90S || targetGenre == FmDrumGenre.FS1R_FORMANT) 10f else 0f,
            formantMix = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 0.52f else 0f,
            vactrolLpg = if (targetGenre == FmDrumGenre.WEST_COAST_FM) 0.72f else 0f,
            toneHz = random.nextDouble(4200.0, 9600.0).toFloat(),
            resonance = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 2.2f else 1.0f,
            filterEnvSemi = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 20f else 0f,
            filterDecayMs = 95f,
            drive = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) 0.34f else 0.14f,
            driveCharacter = if (targetGenre == FmDrumGenre.WEST_COAST_FM) DriveCharacter.WAVEFOLD else driveChar,
            opDetuneCents = if (targetGenre == FmDrumGenre.AMBIENT_BELL || targetGenre == FmDrumGenre.LOFI_TX81Z) 8f else 4f,
            chordSemitones = when {
                targetGenre == FmDrumGenre.FS1R_FORMANT || targetGenre == FmDrumGenre.AMBIENT_BELL || targetGenre == FmDrumGenre.HYPERPOP -> {
                    val upper = scale.quantizeSemitoneOffset(subKickMidi, (malletMidi - subKickMidi) + 7)
                    listOf(0, (upper - malletMidi).coerceIn(1, 24))
                }
                requested == FmDrumGenre.DUB_TECHNO -> {
                    val thirdUp = scale.quantizeSemitoneOffset(subKickMidi, (malletMidi - subKickMidi) + third)
                    val fifthUp = scale.quantizeSemitoneOffset(subKickMidi, (malletMidi - subKickMidi) + 7)
                    listOf(0, (thirdUp - malletMidi).coerceIn(1, 24), (fifthUp - malletMidi).coerceIn(1, 24))
                }
                else -> emptyList()
            },
            transientIndexBoost = 0.38f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val percName = when (targetGenre) {
            FmDrumGenre.AMBIENT_BELL -> "FM Marimba"
            FmDrumGenre.VOLCA_METALLIC -> "FM Ring Bar"
            FmDrumGenre.LOFI_TX81Z -> "FM Vibe Hit"
            FmDrumGenre.GABBER_DIST_FM -> "FM Harsh Bar"
            FmDrumGenre.FS1R_FORMANT -> "FM Formant Vox"
            FmDrumGenre.WEST_COAST_FM -> "FM Buchla Bongo"
            FmDrumGenre.EFM_MINIMAL -> "FM EFM Blip"
            else -> "FM Woodblock"
        }
        pads.add(KitPad(10, percName, ShortArray(0), muteGroup = 0, fmPatch = mallet))

        // Pad 12: Genre-tailored Inharmonic FM Cowbell / Anvil Clang (carrier quantized in-key)
        val isClang = targetGenre in CLANG_GENRES
        val isElectroCowbell = targetGenre in ELECTRO_COWBELL_GENRES
        val isDubBell = targetGenre in DUB_BELL_GENRES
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
                targetGenre == FmDrumGenre.EFM_MINIMAL -> random.nextDouble(95.0, 180.0).toFloat()
                targetGenre == FmDrumGenre.WEST_COAST_FM -> random.nextDouble(120.0, 240.0).toFloat()
                targetGenre == FmDrumGenre.DX_80S_ELECTRO -> random.nextDouble(180.0, 320.0).toFloat()
                isClang -> random.nextDouble(210.0, 440.0).toFloat()
                isDubBell -> random.nextDouble(170.0, 340.0).toFloat()
                isElectroCowbell -> random.nextDouble(135.0, 260.0).toFloat()
                else -> random.nextDouble(115.0, 240.0).toFloat()
            },
            pitchSweepSemi = 0f,
            pitchDecayMs = 28f,
            algorithm = when {
                isClang -> FmAlgorithm.RING_MOD_12_3
                isDubBell -> FmAlgorithm.Y_BRANCH_3_TO_12
                else -> FmAlgorithm.PARALLEL_23_1
            },
            mod1Ratio = when {
                isClang -> pick(1.414f, 1.593f)
                isElectroCowbell -> pick(1.448f, 1.481f)
                isDubBell -> pick(1.481f, 1.502f)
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
                else -> FmOperatorWaveform.SINE
            },
            feedback = when {
                isClang -> random.nextDouble(0.26, 0.52).toFloat()
                isElectroCowbell -> random.nextDouble(0.16, 0.34).toFloat()
                else -> random.nextDouble(0.12, 0.30).toFloat()
            },
            fbDecayMs = random.nextDouble(32.0, 92.0).toFloat(),
            modAttackMs = if (targetGenre in setOf(FmDrumGenre.AMBIENT_BELL, FmDrumGenre.FS1R_FORMANT)) 5f else 0f,
            toneHz = when {
                targetGenre == FmDrumGenre.DX_80S_ELECTRO -> random.nextDouble(4200.0, 6600.0).toFloat()
                isDubBell -> random.nextDouble(2600.0, 4400.0).toFloat()
                isClang -> random.nextDouble(3800.0, 6200.0).toFloat()
                else -> random.nextDouble(3000.0, 5200.0).toFloat()
            },
            drive = if (isClang) 0.28f else if (isDubBell) 0.14f else 0.18f,
            driveCharacter = if (!isClang && driveChar == DriveCharacter.WAVEFOLD) DriveCharacter.TUBE_ASYMMETRIC else driveChar,
            formantMix = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 0.45f else 0f,
            vactrolLpg = if (targetGenre == FmDrumGenre.WEST_COAST_FM) 0.68f else 0f,
            opDetuneCents = if (isClang) 12f else if (isDubBell) 8f else 6f,
            transientIndexBoost = if (isClang) 0.38f else 0.24f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val bellName = when {
            targetGenre == FmDrumGenre.GABBER_DIST_FM -> "FM Screech Bell"
            targetGenre == FmDrumGenre.FS1R_FORMANT -> "FM Formant Bell"
            targetGenre == FmDrumGenre.WEST_COAST_FM -> "FM LPG Strike"
            targetGenre == FmDrumGenre.EFM_MINIMAL -> "FM EFM Ping"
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
            articulation = if (targetGenre in MUTED_GHOST_GENRES) VoiceArticulation.MUTED else VoiceArticulation.SLAP,
            seed = nextSeed()
        ).validated()
        val ghostSnareName = when (requested) {
            FmDrumGenre.NEW_JACK_SWING -> "FM Swing Ghost"
            FmDrumGenre.UK_GARAGE -> "FM Skip Ghost"
            FmDrumGenre.DUB_TECHNO -> "FM Dub Ghost"
            FmDrumGenre.AMAPIANO_LOG -> "FM Log Ghost"
            FmDrumGenre.LIQUID_DNB -> "FM Break Ghost"
            FmDrumGenre.DX_80S_ELECTRO -> "FM Electro Ghost"
            FmDrumGenre.DANCEHALL_90S -> "FM Yard Ghost"
            FmDrumGenre.AMBIENT_BELL -> "FM Dark Ghost"
            FmDrumGenre.DIGITONE_CLUB -> "FM Tight Ghost"
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM -> "FM Grit Ghost"
            FmDrumGenre.VOLCA_METALLIC -> "FM Wave Ghost"
            FmDrumGenre.LOFI_TX81Z -> "FM Tape Ghost"
            FmDrumGenre.FS1R_FORMANT -> "FM Breath Ghost"
            FmDrumGenre.WEST_COAST_FM -> "FM LPG Ghost"
            FmDrumGenre.EFM_MINIMAL -> "FM Micro Ghost"
            FmDrumGenre.IDM_GLITCH -> "FM Glitch Ghost"
            FmDrumGenre.HYPERPOP -> "FM Hyper Ghost"
            FmDrumGenre.FOOTWORK_JUKE -> "FM Juke Ghost"
            FmDrumGenre.ANY -> error("A wildcard must resolve before generating pads")
        }

        val shakerArche = random.nextInt(3)
        val shaker = FmDrumPatch(
            voice = DrumVoice.SHAKER,
            carrierHz = random.nextDouble(860.0, 1580.0).toFloat(),
            decayMs = when {
                targetGenre == FmDrumGenre.EFM_MINIMAL -> random.nextDouble(40.0, 72.0).toFloat()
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
            operatorWaveform = if (targetGenre == FmDrumGenre.GABBER_DIST_FM || shakerArche == 1) FmOperatorWaveform.ABS_SINE else FmOperatorWaveform.SINE,
            feedback = random.nextDouble(0.62, 0.92).toFloat(),
            fbDecayMs = random.nextDouble(42.0, 98.0).toFloat(),
            noiseMix = random.nextDouble(0.50, 0.74).toFloat(),
            noiseDecayMs = random.nextDouble(65.0, 138.0).toFloat(),
            noiseHpHz = if (targetGenre == FmDrumGenre.LOFI_TX81Z) random.nextDouble(3200.0, 4800.0).toFloat() else random.nextDouble(4000.0, 6600.0).toFloat(),
            toneHz = when (targetGenre) {
                FmDrumGenre.LOFI_TX81Z -> random.nextDouble(5400.0, 7600.0).toFloat()
                FmDrumGenre.AMBIENT_BELL, FmDrumGenre.FS1R_FORMANT -> random.nextDouble(10200.0, 13600.0).toFloat()
                else -> random.nextDouble(7800.0, 11400.0).toFloat()
            },
            attackMs = random.nextDouble(5.0, 18.0).toFloat(),
            drive = if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM)) 0.28f else 0.12f,
            opDetuneCents = if (targetGenre == FmDrumGenre.AMBIENT_BELL) 10f else 5f,
            vintageMode = vintage,
            articulation = if (random.nextBoolean()) VoiceArticulation.FORWARD else VoiceArticulation.BACKWARD,
            seed = nextSeed()
        ).validated()
        val shakerName = when (requested) {
            FmDrumGenre.NEW_JACK_SWING -> "FM Swing Cabasa"
            FmDrumGenre.UK_GARAGE -> "FM 2-Step Shaker"
            FmDrumGenre.DUB_TECHNO -> "FM Dub Shaker"
            FmDrumGenre.AMAPIANO_LOG -> "FM Sand"
            FmDrumGenre.DX_80S_ELECTRO, FmDrumGenre.DIGITONE_CLUB, FmDrumGenre.LIQUID_DNB, FmDrumGenre.DANCEHALL_90S -> "FM Cabasa"
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> "FM Grit Shaker"
            FmDrumGenre.AMBIENT_BELL -> "FM Glass Shk"
            FmDrumGenre.LOFI_TX81Z -> "FM Dark Shaker"
            FmDrumGenre.FS1R_FORMANT -> "FM Air Shaker"
            FmDrumGenre.WEST_COAST_FM -> "FM Wave Shaker"
            FmDrumGenre.EFM_MINIMAL -> "FM Crisp Shaker"
            FmDrumGenre.IDM_GLITCH -> "FM Glitch Shk"
            FmDrumGenre.HYPERPOP -> "FM Hyper Shk"
            FmDrumGenre.FOOTWORK_JUKE -> "FM Juke Shk"
            FmDrumGenre.ANY -> error("A wildcard must resolve before generating pads")
        }

        val isZapPerc = targetGenre in ZAP_PERC_GENRES
        val isMetallicPerc = targetGenre in GRITTY_GENRES
        val fmPercTargetMidi = scale.quantizeSemitoneOffset(subKickMidi, if (isZapPerc) 24 else 31)
        val percVoice = FmDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = if (targetGenre == FmDrumGenre.IDM_GLITCH) random.nextDouble(920.0, 2200.0).toFloat()
                else percussionScaleHz(fmPercTargetMidi, subKickMidi, scale, if (isZapPerc) 170f else 260f, if (isZapPerc) 330f else 510f),
            decayMs = when {
                targetGenre == FmDrumGenre.IDM_GLITCH -> random.nextDouble(22.0, 48.0).toFloat()
                targetGenre == FmDrumGenre.FS1R_FORMANT -> random.nextDouble(52.0, 96.0).toFloat()
                targetGenre == FmDrumGenre.EFM_MINIMAL -> random.nextDouble(55.0, 108.0).toFloat()
                isMetallicPerc -> random.nextDouble(135.0, 265.0).toFloat()
                isZapPerc -> random.nextDouble(92.0, 190.0).toFloat()
                else -> random.nextDouble(125.0, 250.0).toFloat()
            },
            algorithm = when {
                isMetallicPerc -> if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC)) FmAlgorithm.CROSS_FB_METAL
                    else if (targetGenre == FmDrumGenre.GABBER_DIST_FM) FmAlgorithm.RING_MOD_12_3
                    else FmAlgorithm.PARALLEL_23_1
                requested == FmDrumGenre.AMAPIANO_LOG -> FmAlgorithm.DUAL_STACK_43_21
                isZapPerc -> FmAlgorithm.SERIAL_3_2_1
                else -> FmAlgorithm.Y_BRANCH_3_TO_12
            },
            mod1Ratio = when {
                isMetallicPerc -> if (targetGenre == FmDrumGenre.INDUSTRIAL_CLANG) 1.414f else 1.732f
                isZapPerc -> 2.0f
                else -> 1.5f
            },
            mod1FixedHz = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 820f else 0f,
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
                else -> random.nextDouble(9.0, 18.0).toFloat()
            },
            modPitchSweepSemi = when {
                requested == FmDrumGenre.AMAPIANO_LOG -> -9f
                targetGenre == FmDrumGenre.DANCEHALL_90S -> 14f
                targetGenre == FmDrumGenre.HYPERPOP -> 22f
                targetGenre == FmDrumGenre.FS1R_FORMANT -> 12f
                else -> 0f
            },
            formantMix = if (targetGenre == FmDrumGenre.FS1R_FORMANT) 0.45f else 0f,
            vactrolLpg = if (targetGenre == FmDrumGenre.WEST_COAST_FM) 0.65f else 0f,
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
        val percVoiceName = when (requested) {
            FmDrumGenre.NEW_JACK_SWING -> "FM Swing Tom"
            FmDrumGenre.UK_GARAGE -> "FM Skip Perc"
            FmDrumGenre.DUB_TECHNO -> "FM Dub Perc"
            FmDrumGenre.AMAPIANO_LOG -> "FM Log Zap"
            FmDrumGenre.DANCEHALL_90S -> "FM Yard Zap"
            FmDrumGenre.DX_80S_ELECTRO -> "FM Syn Tom"
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM -> "FM Pipe Clang"
            FmDrumGenre.VOLCA_METALLIC -> "FM Agogo"
            FmDrumGenre.DIGITONE_CLUB -> "FM Mod Perc"
            FmDrumGenre.AMBIENT_BELL -> "FM Glass Perc"
            FmDrumGenre.LIQUID_DNB -> "FM Liquid Perc"
            FmDrumGenre.LOFI_TX81Z -> "FM Tape Bongo"
            FmDrumGenre.FS1R_FORMANT -> "FM Formant Talk"
            FmDrumGenre.WEST_COAST_FM -> "FM Buchla Zap"
            FmDrumGenre.EFM_MINIMAL -> "FM EFM Perc"
            FmDrumGenre.IDM_GLITCH -> "FM Glitch Click"
            FmDrumGenre.HYPERPOP -> "FM Hyper Zap"
            FmDrumGenre.FOOTWORK_JUKE -> "FM Juke Tom"
            FmDrumGenre.ANY -> error("A wildcard must resolve before generating pads")
        }

        val isRideGenre = targetGenre in RIDE_GENRES
        val isTrashCym = targetGenre in GRITTY_GENRES
        val cymArche = random.nextInt(3)
        val cymbal = FmDrumPatch(
            voice = DrumVoice.CYMBAL,
            carrierHz = if (isRideGenre) random.nextDouble(680.0, 980.0).toFloat() else random.nextDouble(620.0, 1040.0).toFloat(),
            decayMs = when (targetGenre) {
                FmDrumGenre.FS1R_FORMANT -> random.nextDouble(340.0, 540.0).toFloat()
                FmDrumGenre.WEST_COAST_FM -> random.nextDouble(320.0, 520.0).toFloat()
                FmDrumGenre.EFM_MINIMAL -> random.nextDouble(360.0, 580.0).toFloat()
                else -> if (isRideGenre) random.nextDouble(560.0, 920.0).toFloat() else random.nextDouble(520.0, 900.0).toFloat()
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
            mod1DecayMs = random.nextDouble(180.0, 360.0).toFloat(),
            mod2Ratio = pick(5.41f, 6.32f, 7.17f),
            mod2Index = when {
                isTrashCym -> random.nextDouble(3.0, 5.0).toFloat()
                isRideGenre -> random.nextDouble(1.4, 2.8).toFloat()
                else -> random.nextDouble(1.8, 3.5).toFloat()
            },
            mod2DecayMs = random.nextDouble(150.0, 310.0).toFloat(),
            op4Ratio = pick(8.17f, 9.83f),
            op4Index = if (isTrashCym) random.nextDouble(1.6, 2.8).toFloat() else random.nextDouble(0.8, 1.8).toFloat(),
            op4DecayMs = random.nextDouble(120.0, 260.0).toFloat(),
            operatorWaveform = if (targetGenre == FmDrumGenre.GABBER_DIST_FM) FmOperatorWaveform.HALF_SINE else FmOperatorWaveform.SINE,
            feedback = if (isTrashCym) random.nextDouble(0.58, 0.82).toFloat() else random.nextDouble(0.36, 0.60).toFloat(),
            fbDecayMs = random.nextDouble(160.0, 320.0).toFloat(),
            noiseMix = when {
                isRideGenre -> random.nextDouble(0.38, 0.54).toFloat()
                isTrashCym -> random.nextDouble(0.42, 0.58).toFloat()
                else -> random.nextDouble(0.56, 0.74).toFloat()
            },
            noiseDecayMs = if (isRideGenre) random.nextDouble(440.0, 740.0).toFloat() else random.nextDouble(480.0, 840.0).toFloat(),
            noiseHpHz = if (targetGenre == FmDrumGenre.FS1R_FORMANT) random.nextDouble(5600.0, 7800.0).toFloat() else random.nextDouble(3600.0, 5400.0).toFloat(),
            toneHz = when (targetGenre) {
                FmDrumGenre.LOFI_TX81Z -> random.nextDouble(6800.0, 9200.0).toFloat()
                FmDrumGenre.FS1R_FORMANT -> random.nextDouble(14800.0, 16800.0).toFloat()
                else -> random.nextDouble(12600.0, 16200.0).toFloat()
            },
            drive = if (targetGenre in setOf(FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.GABBER_DIST_FM)) 0.22f else 0.08f,
            driveCharacter = kickDriveChar,
            opDetuneCents = if (isRideGenre) 10f else 14f,
            vintageMode = kickVintage,
            articulation = if (requested in RIDE_LABEL_GENRES) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
            seed = nextSeed()
        ).validated()
        val cymbalName = when (requested) {
            FmDrumGenre.NEW_JACK_SWING -> "FM Swing Crash"
            FmDrumGenre.UK_GARAGE -> "FM 2-Step Ride"
            FmDrumGenre.DUB_TECHNO -> "FM Dub Wash"
            FmDrumGenre.AMAPIANO_LOG -> "FM Air Crash"
            FmDrumGenre.INDUSTRIAL_CLANG, FmDrumGenre.VOLCA_METALLIC, FmDrumGenre.GABBER_DIST_FM -> "FM China Trash"
            FmDrumGenre.LIQUID_DNB, FmDrumGenre.AMBIENT_BELL, FmDrumGenre.LOFI_TX81Z -> "FM Ride Cym"
            FmDrumGenre.DIGITONE_CLUB -> "FM Digitone Cym"
            FmDrumGenre.DANCEHALL_90S -> "FM Yard Crash"
            FmDrumGenre.DX_80S_ELECTRO -> "FM 80s Crash"
            FmDrumGenre.FS1R_FORMANT -> "FM Shimmer Ride"
            FmDrumGenre.WEST_COAST_FM -> "FM Bronze Wash"
            FmDrumGenre.EFM_MINIMAL -> "FM Thin Ride"
            FmDrumGenre.IDM_GLITCH -> "FM Shard Ride"
            FmDrumGenre.HYPERPOP -> "FM Hyper Crash"
            FmDrumGenre.FOOTWORK_JUKE -> "FM Juke Crash"
            FmDrumGenre.ANY -> error("A wildcard must resolve before generating pads")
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

        if (arrangement != null) {
            for (index in pads.indices) {
                checked()
                pads[index] = arrangement.applyTo(pads[index])
            }
        }
        return renderKit(pads, activePadIndices, renderVersion, checked, requested,
            hatAnchor = requireNotNull(pads[4].fmPatch), ghostIndex = 12)
    }

    private fun renderKit(
        pads: List<KitPad>, activePadIndices: Set<Int>, renderVersion: Int, checked: () -> Unit,
        genre: FmDrumGenre, hatAnchor: FmDrumPatch, ghostIndex: Int
    ): List<KitPad> {
        val prepared = ArrayList<KitPad>(pads.size)
        for (pad in pads) {
            checked()
            val source = requireNotNull(pad.fmPatch)
            val patch = if (renderVersion == 0) source else source
                .refinedVoicing(pad.padIndex == ghostIndex, hatAnchor)
                .calibrateFm(genre, pad.padIndex)
            val candidate = pad.copy(fmPatch = patch)
            prepared += if (renderVersion != 0 && !patch.ghost && SynthesisRenderProfile.current.expressive)
                candidate.separateStrike(prepared) else candidate
        }
        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            if (pad.padIndex in activePadIndices) pad.copy(pcm =
                FmDrumSynth.render(requireNotNull(pad.fmPatch), checkCancelled = checked)) else pad
        }
        val activeCount = prepared.count { it.padIndex in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(prepared, renderPad) else prepared.mapIndexed(renderPad)
        checked()
        return result
    }
}
