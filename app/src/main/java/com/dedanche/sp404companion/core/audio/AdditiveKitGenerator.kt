package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/**
 * 16-pad spectral additive drum kit & single-patch generator for `[ADD]` ([AdditiveDrumSynth]).
 */
internal object AdditiveKitGenerator {
    fun randomPatch(
        voice: DrumVoice,
        genre: AdditiveDrumGenre = AdditiveDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default
    ): AdditiveDrumPatch {
        val targetGenre = AdditiveDrumSynth.resolveGenre(genre, random)
        val kit = generateRandomAdditiveKit(
            genre = targetGenre,
            rootNote = rootNote,
            scale = scale,
            random = random,
            activePadIndices = emptySet()
        )
        val matching = kit.mapNotNull { it.additivePatch }.filter { it.voice == voice }
        if (matching.isNotEmpty()) return matching[random.nextInt(matching.size)]
        if (targetGenre == AdditiveDrumGenre.BELE || targetGenre == AdditiveDrumGenre.GWO_KA) {
            return randomPatch(voice, AdditiveDrumGenre.DANCEHALL_90S, rootNote, scale, random)
        }
        val fallback = if (voice == DrumVoice.COWBELL) kit.getOrNull(11)?.additivePatch?.copy(voice = DrumVoice.COWBELL) else null
        return (fallback ?: kit.first().additivePatch!!.copy(voice = voice)).validated()
    }

    /**
     * Generates a 16-pad Spectral Additive drum & metallic percussion kit following the canonical
     * 16-pad SP-404 layout.
     */
    fun generateRandomAdditiveKit(
        genre: AdditiveDrumGenre = AdditiveDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = additiveCancellation(checkCancelled)
        checked()
        val targetGenre = AdditiveDrumSynth.resolveGenre(genre, random)
        if (targetGenre == AdditiveDrumGenre.BELE || targetGenre == AdditiveDrumGenre.GWO_KA) {
            return CaribbeanVoicing.specs(targetGenre == AdditiveDrumGenre.BELE).mapIndexed { index, spec ->
                checked()
                val patch = AdditiveCaribbean.patch(spec, random, rootNote)
                KitPad(index, spec.name, if (index in activePadIndices) AdditiveDrumSynth.render(patch, checkCancelled = checked) else ShortArray(0), additivePatch = patch)
            }
        }
        val pads = ArrayList<KitPad>(16)

        val vintage = when (targetGenre) {
            AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.SUB_PHONK_COWBELL, AdditiveDrumGenre.BOOM_BAP, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (targetGenre) {
            AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID -> DriveCharacter.WAVEFOLD
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.SUB_PHONK_COWBELL, AdditiveDrumGenre.TRAP -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }
        val kickDriveChar = if (driveChar == DriveCharacter.WAVEFOLD) DriveCharacter.TUBE_ASYMMETRIC else driveChar
        val mainMode = when (targetGenre) {
            AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.ANY -> AdditiveSpectralMode.HARMONIC_ORGAN
            AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.CHURCH_CARILLON, AdditiveDrumGenre.TRAP -> AdditiveSpectralMode.METALLIC_INHARMONIC
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID -> AdditiveSpectralMode.COMB_PHASER
            AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.KOTO_PLUCK_SPEC, AdditiveDrumGenre.BOOM_BAP, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> AdditiveSpectralMode.FORMANT_RESONANT
            AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.SUB_PHONK_COWBELL -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
            AdditiveDrumGenre.SHATTA, AdditiveDrumGenre.BELE, AdditiveDrumGenre.GWO_KA -> AdditiveSpectralMode.FORMANT_RESONANT
            AdditiveDrumGenre.AMBIENT_SHIMMER -> AdditiveSpectralMode.CLUSTER_STACK
        }
        val genreMallet = when (targetGenre) {
            AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.PLASMA_FM_HYBRID, AdditiveDrumGenre.SUB_PHONK_COWBELL -> random.nextDouble(0.74, 0.92).toFloat()
            AdditiveDrumGenre.TRAP -> random.nextDouble(0.62, 0.84).toFloat()
            AdditiveDrumGenre.BOOM_BAP -> random.nextDouble(0.36, 0.58).toFloat()
            AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> random.nextDouble(0.24, 0.44).toFloat()
            AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON -> random.nextDouble(0.32, 0.56).toFloat()
            else -> random.nextDouble(0.48, 0.72).toFloat()
        }

        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        fun <T> pick(vararg items: T): T = items[random.nextInt(items.size)]

        // Pad 01: Key-Locked Harmonic Sub Kick
        val subKickMidi = MusicalScale.subKickMidiNote(36 + Math.floorMod(rootNote, 12))
        val subKickBaseHz = Sub808Synth.noteToHz(subKickMidi).toFloat()
        val kick1 = AdditiveDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = subKickBaseHz,
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.SUB_PHONK_COWBELL, AdditiveDrumGenre.TRAP -> random.nextDouble(340.0, 560.0).toFloat()
                AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.CHURCH_CARILLON -> random.nextDouble(280.0, 440.0).toFloat()
                AdditiveDrumGenre.BOOM_BAP -> random.nextDouble(180.0, 290.0).toFloat()
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID -> random.nextDouble(155.0, 265.0).toFloat()
                else -> random.nextDouble(215.0, 390.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.DANCEHALL_90S -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> pick(AdditiveSpectralMode.HARMONIC_ORGAN, AdditiveSpectralMode.FORMANT_RESONANT)
                AdditiveDrumGenre.SUB_PHONK_COWBELL -> if (random.nextBoolean()) AdditiveSpectralMode.ODD_HOLLOW_SQUARE else AdditiveSpectralMode.HARMONIC_ORGAN
                else -> AdditiveSpectralMode.HARMONIC_ORGAN
            },
            partialCount = random.nextInt(5, 9),
            harmonicStretch = 0.0f,
            oddEvenBalance = when (targetGenre) {
                AdditiveDrumGenre.SYNTH_ORGAN_BASS -> random.nextDouble(0.28, 0.55).toFloat()
                AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.SUB_PHONK_COWBELL -> random.nextDouble(-0.45, -0.20).toFloat()
                else -> random.nextDouble(-0.25, 0.12).toFloat()
            },
            spectralTilt = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.BOOM_BAP)) random.nextDouble(0.08, 0.18).toFloat() else random.nextDouble(0.10, 0.24).toFloat(),
            highPartialDecayExp = random.nextDouble(2.8, 3.8).toFloat(),
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.PLASMA_FM_HYBRID -> random.nextDouble(26.0, 42.0).toFloat()
                AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.SUB_PHONK_COWBELL, AdditiveDrumGenre.TRAP -> random.nextDouble(18.0, 32.0).toFloat()
                else -> random.nextDouble(14.0, 26.0).toFloat()
            },
            pitchDecayMs = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.PLASMA_FM_HYBRID -> random.nextDouble(16.0, 36.0).toFloat()
                else -> random.nextDouble(10.0, 24.0).toFloat()
            },
            noiseMix = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.CHURCH_CARILLON)) 0f else random.nextDouble(0.0, 0.014).toFloat(),
            noiseDecayMs = random.nextDouble(2.5, 5.0).toFloat(),
            noiseHpHz = 1100f,
            toneHz = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.BOOM_BAP)) random.nextDouble(800.0, 1500.0).toFloat() else random.nextDouble(950.0, 1850.0).toFloat(),
            resonance = random.nextDouble(0.95, 1.40).toFloat(),
            drive = when (targetGenre) {
                AdditiveDrumGenre.SUB_PHONK_COWBELL, AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.TRAP -> random.nextDouble(0.16, 0.28).toFloat()
                AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.PLASMA_FM_HYBRID -> random.nextDouble(0.12, 0.24).toFloat()
                else -> random.nextDouble(0.08, 0.20).toFloat()
            },
            driveCharacter = kickDriveChar,
            attackMs = random.nextDouble(0.25, 0.75).toFloat(),
            transientPunch = random.nextDouble(0.32, 0.58).toFloat(),
            level = 0.94f,
            vintageMode = vintage,
            seed = nextSeed(),
            malletHardness = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 0.22f else random.nextDouble(0.24, 0.52).toFloat()
        )
        val kick1Name = when (targetGenre) {
            AdditiveDrumGenre.BOOM_BAP -> "Boom Kk ${Sub808Synth.noteName(subKickMidi)}"
            AdditiveDrumGenre.TRAP -> "Trap Kk ${Sub808Synth.noteName(subKickMidi)}"
            else -> "Add Kk ${Sub808Synth.noteName(subKickMidi)}"
        }
        pads.add(KitPad(0, kick1Name, ShortArray(0), muteGroup = 0, additivePatch = kick1))

        // Pad 02: Genre-Shaped Secondary / Zap Kick (scale-locked)
        val kick2 = AdditiveDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = percussionScaleHz(subKickMidi + 3, subKickMidi, scale, 48f, 92f),
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> random.nextDouble(220.0, 360.0).toFloat()
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID -> random.nextDouble(115.0, 195.0).toFloat()
                else -> random.nextDouble(140.0, 255.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.SUB_PHONK_COWBELL -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> AdditiveSpectralMode.FORMANT_RESONANT
                else -> AdditiveSpectralMode.HARMONIC_ORGAN
            },
            partialCount = random.nextInt(6, 10),
            harmonicStretch = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.015f else 0.0f,
            oddEvenBalance = if (targetGenre == AdditiveDrumGenre.SYNTH_ORGAN_BASS) 0.42f else random.nextDouble(-0.35, 0.15).toFloat(),
            spectralTilt = random.nextDouble(0.14, 0.28).toFloat(),
            highPartialDecayExp = random.nextDouble(2.5, 3.5).toFloat(),
            combRate = 0f,
            combDepth = 0f,
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.PLASMA_FM_HYBRID -> random.nextDouble(28.0, 44.0).toFloat()
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> random.nextDouble(14.0, 24.0).toFloat()
                else -> random.nextDouble(20.0, 34.0).toFloat()
            },
            pitchDecayMs = if (targetGenre == AdditiveDrumGenre.LASER_SPECTRAL) random.nextDouble(26.0, 52.0).toFloat() else random.nextDouble(15.0, 34.0).toFloat(),
            noiseMix = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 0f else random.nextDouble(0.0, 0.018).toFloat(),
            noiseDecayMs = random.nextDouble(2.8, 5.5).toFloat(),
            noiseHpHz = 1350f,
            toneHz = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 1200f else random.nextDouble(1250.0, 2350.0).toFloat(),
            resonance = random.nextDouble(1.0, 1.45).toFloat(),
            drive = if (targetGenre in setOf(AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.SUB_PHONK_COWBELL)) random.nextDouble(0.16, 0.26).toFloat() else random.nextDouble(0.10, 0.22).toFloat(),
            driveCharacter = kickDriveChar,
            attackMs = 0.4f,
            transientPunch = random.nextDouble(0.38, 0.62).toFloat(),
            level = 0.90f,
            vintageMode = vintage,
            seed = nextSeed(),
            malletHardness = random.nextDouble(0.28, 0.58).toFloat()
        )
        val kick2Name = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.PLASMA_FM_HYBRID -> "Laser Kick"
            AdditiveDrumGenre.WAREHOUSE_CLANK -> "Clank Kick"
            AdditiveDrumGenre.DUB_CHORD_PARTIAL -> "Dub Sub Kick"
            AdditiveDrumGenre.DANCEHALL_90S -> "Yard Kick"
            AdditiveDrumGenre.SYNTH_ORGAN_BASS -> "Organ Kick"
            AdditiveDrumGenre.SUB_PHONK_COWBELL -> "Phonk Punch"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Koto Thump"
            AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> "Ensemble Kk"
            AdditiveDrumGenre.CHURCH_CARILLON -> "Pedal Kick"
            AdditiveDrumGenre.BOOM_BAP -> "Dusty Sub"
            AdditiveDrumGenre.TRAP -> "Trap Punch"
            else -> "Spec Kick 2"
        }
        pads.add(KitPad(1, kick2Name, ShortArray(0), muteGroup = 0, additivePatch = kick2))

        // Pad 03: Spectral Snare (multi-archetype)
        val snareArche = random.nextInt(3)
        val snare = AdditiveDrumPatch(
            voice = DrumVoice.SNARE,
            fundamentalHz = random.nextDouble(160.0, 232.0).toFloat(),
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.KOTO_PLUCK_SPEC, AdditiveDrumGenre.TRAP -> random.nextDouble(95.0, 165.0).toFloat()
                AdditiveDrumGenre.BOOM_BAP -> random.nextDouble(115.0, 185.0).toFloat()
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> random.nextDouble(175.0, 285.0).toFloat()
                else -> random.nextDouble(125.0, 230.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.SUB_PHONK_COWBELL, AdditiveDrumGenre.TRAP -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID -> AdditiveSpectralMode.COMB_PHASER
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> AdditiveSpectralMode.CLUSTER_STACK
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.KOTO_PLUCK_SPEC, AdditiveDrumGenre.BOOM_BAP -> AdditiveSpectralMode.FORMANT_RESONANT
                else -> if (snareArche == 2) AdditiveSpectralMode.ODD_HOLLOW_SQUARE else AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = random.nextInt(9, 15),
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID -> random.nextDouble(0.10, 0.24).toFloat()
                AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.KOTO_PLUCK_SPEC -> random.nextDouble(0.02, 0.08).toFloat()
                else -> random.nextDouble(0.03, 0.14).toFloat()
            },
            oddEvenBalance = if (targetGenre in setOf(AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.SUB_PHONK_COWBELL)) -0.45f else random.nextDouble(-0.25, 0.25).toFloat(),
            spectralTilt = random.nextDouble(0.34, 0.58).toFloat(),
            highPartialDecayExp = if (targetGenre in setOf(AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE)) 1.65f else random.nextDouble(1.90, 2.75).toFloat(),
            formantCenter = random.nextDouble(3.0, 7.5).toFloat(),
            formantDepth = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> random.nextDouble(0.48, 0.72).toFloat()
                AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.KOTO_PLUCK_SPEC -> random.nextDouble(0.40, 0.62).toFloat()
                else -> random.nextDouble(0.14, 0.38).toFloat()
            },
            combRate = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID)) random.nextDouble(2.4, 4.8).toFloat() else random.nextDouble(0.3, 1.4).toFloat(),
            combDepth = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.PLASMA_FM_HYBRID)) random.nextDouble(0.35, 0.62).toFloat() else random.nextDouble(0.10, 0.28).toFloat(),
            spectralShiftHz = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) random.nextDouble(12.0, 25.0).toFloat() else 0f,
            pitchSweepSemi = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.PLASMA_FM_HYBRID)) random.nextDouble(10.0, 16.0).toFloat() else random.nextDouble(7.0, 12.0).toFloat(),
            pitchDecayMs = random.nextDouble(8.0, 16.0).toFloat(),
            noiseMix = random.nextDouble(0.32, 0.54).toFloat(),
            noiseDecayMs = random.nextDouble(75.0, 155.0).toFloat(),
            noiseHpHz = if (targetGenre == AdditiveDrumGenre.DRILL_BELL_DARK) 1900f else random.nextDouble(1200.0, 2100.0).toFloat(),
            toneHz = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 7800f else random.nextDouble(8800.0, 13000.0).toFloat(),
            resonance = random.nextDouble(1.10, 1.75).toFloat(),
            drive = if (targetGenre in setOf(AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.SUB_PHONK_COWBELL)) random.nextDouble(0.20, 0.32).toFloat() else random.nextDouble(0.14, 0.28).toFloat(),
            driveCharacter = kickDriveChar,
            attackMs = 0.4f,
            transientPunch = random.nextDouble(0.26, 0.46).toFloat(),
            level = 0.88f,
            vintageMode = vintage,
            seed = nextSeed(),
            phaseCoupling = if (targetGenre in setOf(AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.PLASMA_FM_HYBRID)) 0.14f else random.nextDouble(0.0, 0.08).toFloat(),
            malletHardness = genreMallet
        )
        val snareName = when (targetGenre) {
            AdditiveDrumGenre.WAREHOUSE_CLANK -> "Clank Snare"
            AdditiveDrumGenre.CRYSTAL_GLASS -> "Glass Snare"
            AdditiveDrumGenre.HOLLOW_CHIME -> "Hollow Snare"
            AdditiveDrumGenre.DANCEHALL_90S -> "Yard Snare"
            AdditiveDrumGenre.SUB_PHONK_COWBELL -> "Phonk Snare"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Bamboo Snare"
            AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> "Ensemble Snr"
            AdditiveDrumGenre.PLASMA_FM_HYBRID -> "Plasma Snare"
            AdditiveDrumGenre.CHURCH_CARILLON -> "Chime Snare"
            AdditiveDrumGenre.BOOM_BAP -> "BoomBap Snr"
            AdditiveDrumGenre.TRAP -> "Trap Snare"
            else -> "Spec Snare"
        }
        pads.add(KitPad(2, snareName, ShortArray(0), muteGroup = 0, additivePatch = snare))

        // Pad 04: Spectral Comb / Formant Clap
        val clap = AdditiveDrumPatch(
            voice = DrumVoice.CLAP,
            fundamentalHz = random.nextDouble(270.0, 420.0).toFloat(),
            decayMs = random.nextDouble(95.0, 175.0).toFloat(),
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID -> AdditiveSpectralMode.COMB_PHASER
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> AdditiveSpectralMode.CLUSTER_STACK
                AdditiveDrumGenre.WAREHOUSE_CLANK -> AdditiveSpectralMode.METALLIC_INHARMONIC
                else -> AdditiveSpectralMode.FORMANT_RESONANT
            },
            partialCount = random.nextInt(9, 15),
            harmonicStretch = if (targetGenre == AdditiveDrumGenre.HOLLOW_CHIME) 0.10f else random.nextDouble(0.14, 0.36).toFloat(),
            spectralTilt = random.nextDouble(0.48, 0.72).toFloat(),
            highPartialDecayExp = random.nextDouble(1.6, 2.4).toFloat(),
            formantCenter = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 4.0f else random.nextDouble(4.2, 7.0).toFloat(),
            formantDepth = random.nextDouble(0.45, 0.74).toFloat(),
            formantSweep = random.nextDouble(-2.5, 2.5).toFloat(),
            combRate = if (targetGenre in setOf(AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID)) random.nextDouble(2.8, 5.0).toFloat() else random.nextDouble(0.8, 2.0).toFloat(),
            combDepth = random.nextDouble(0.24, 0.52).toFloat(),
            noiseMix = random.nextDouble(0.72, 0.88).toFloat(),
            noiseDecayMs = random.nextDouble(95.0, 185.0).toFloat(),
            noiseHpHz = if (targetGenre == AdditiveDrumGenre.CRYSTAL_GLASS) 1550f else random.nextDouble(950.0, 1550.0).toFloat(),
            toneHz = if (targetGenre in setOf(AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.BOOM_BAP)) random.nextDouble(6800.0, 9200.0).toFloat() else random.nextDouble(8800.0, 12600.0).toFloat(),
            resonance = random.nextDouble(1.15, 1.85).toFloat(),
            drive = random.nextDouble(0.14, 0.30).toFloat(),
            driveCharacter = kickDriveChar,
            attackMs = 0.4f,
            transientPunch = random.nextDouble(0.22, 0.42).toFloat(),
            level = 0.86f,
            vintageMode = vintage,
            seed = nextSeed(),
            malletHardness = random.nextDouble(0.48, 0.78).toFloat()
        )
        val clapName = when (targetGenre) {
            AdditiveDrumGenre.BOOM_BAP -> "Dusty Clap"
            AdditiveDrumGenre.TRAP -> "Trap Clap"
            else -> "Spec Clap"
        }
        pads.add(KitPad(3, clapName, ShortArray(0), muteGroup = 0, additivePatch = clap))

        // Pads 05, 06, 07: Genre-Shaped Metallic Hats (MG 1)
        val hatStretch = random.nextDouble(0.32, 0.88).toFloat()
        val hatShift = random.nextDouble(140.0, 440.0).toFloat()
        val hatMode = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID -> AdditiveSpectralMode.COMB_PHASER
            AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> AdditiveSpectralMode.CLUSTER_STACK
            else -> AdditiveSpectralMode.METALLIC_INHARMONIC
        }
        val hatTag = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.PLASMA_FM_HYBRID -> "Laser"
            AdditiveDrumGenre.WAREHOUSE_CLANK -> "Steel"
            AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Hollow"
            AdditiveDrumGenre.DRILL_BELL_DARK -> "Drill"
            AdditiveDrumGenre.TRAP -> "Trap"
            AdditiveDrumGenre.BOOM_BAP -> "Dusty"
            AdditiveDrumGenre.AMBIENT_SHIMMER -> "Shmr"
            AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> "Ens"
            AdditiveDrumGenre.SUB_PHONK_COWBELL -> "Phonk"
            AdditiveDrumGenre.CHURCH_CARILLON -> "Bronze"
            else -> "Glass"
        }
        val hatClosed = AdditiveDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            fundamentalHz = random.nextDouble(395.0, 650.0).toFloat(),
            decayMs = if (targetGenre in setOf(AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID, AdditiveDrumGenre.TRAP)) {
                random.nextDouble(28.0, 48.0).toFloat()
            } else {
                random.nextDouble(44.0, 86.0).toFloat()
            },
            spectralMode = hatMode,
            partialCount = random.nextInt(16, 23),
            harmonicStretch = hatStretch,
            spectralTilt = random.nextDouble(0.84, 1.0).toFloat(),
            highPartialDecayExp = random.nextDouble(0.72, 1.05).toFloat(),
            combRate = if (hatMode == AdditiveSpectralMode.COMB_PHASER) random.nextDouble(3.2, 5.2).toFloat() else random.nextDouble(0.6, 1.4).toFloat(),
            combDepth = if (hatMode == AdditiveSpectralMode.COMB_PHASER) random.nextDouble(0.45, 0.70).toFloat() else random.nextDouble(0.14, 0.28).toFloat(),
            spectralShiftHz = hatShift,
            noiseMix = if (targetGenre == AdditiveDrumGenre.CRYSTAL_GLASS) 0.42f else random.nextDouble(0.44, 0.62).toFloat(),
            noiseDecayMs = random.nextDouble(38.0, 56.0).toFloat(),
            noiseHpHz = random.nextDouble(5600.0, 7400.0).toFloat(),
            toneHz = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 5800f else random.nextDouble(7600.0, 10800.0).toFloat(),
            resonance = random.nextDouble(1.15, 1.75).toFloat(),
            drive = if (targetGenre in setOf(AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.SUB_PHONK_COWBELL)) 0.24f else 0.14f,
            attackMs = 0.3f,
            level = 0.82f,
            vintageMode = vintage,
            seed = nextSeed(),
            phaseCoupling = if (targetGenre == AdditiveDrumGenre.CRYSTAL_GLASS) 0.14f else random.nextDouble(0.20, 0.42).toFloat()
        )
        pads.add(KitPad(4, "$hatTag Cl Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, additivePatch = hatClosed))

        val hatPedal = hatClosed.copy(
            decayMs = random.nextDouble(62.0, 108.0).toFloat(),
            articulation = VoiceArticulation.PEDAL,
            noiseMix = 0.54f,
            toneHz = 6600f,
            seed = nextSeed()
        )
        pads.add(KitPad(5, "$hatTag Pd Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, additivePatch = hatPedal))

        val hatOpen = hatClosed.copy(
            voice = DrumVoice.OPEN_HAT,
            decayMs = random.nextDouble(220.0, 430.0).toFloat(),
            combRate = random.nextDouble(2.0, 3.6).toFloat(),
            combDepth = random.nextDouble(0.30, 0.50).toFloat(),
            noiseDecayMs = random.nextDouble(240.0, 320.0).toFloat(),
            toneHz = random.nextDouble(7000.0, 9600.0).toFloat(),
            partialBloomMs = random.nextDouble(12.0, 28.0).toFloat(),
            phaseCoupling = 0.34f,
            seed = nextSeed()
        )
        pads.add(KitPad(6, "$hatTag Op Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, additivePatch = hatOpen))

        // Pad 08: Hollow / Glass / Yard / Clank / Bamboo Rimshot
        val rim = AdditiveDrumPatch(
            voice = DrumVoice.RIMSHOT,
            fundamentalHz = random.nextDouble(440.0, 780.0).toFloat(),
            decayMs = if (targetGenre == AdditiveDrumGenre.DANCEHALL_90S) {
                random.nextDouble(42.0, 72.0).toFloat()
            } else {
                random.nextDouble(44.0, 98.0).toFloat()
            },
            spectralMode = if (targetGenre in setOf(AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.PLASMA_FM_HYBRID)) AdditiveSpectralMode.METALLIC_INHARMONIC else AdditiveSpectralMode.ODD_HOLLOW_SQUARE,
            partialCount = random.nextInt(10, 16),
            harmonicStretch = if (targetGenre in setOf(AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.KOTO_PLUCK_SPEC)) random.nextDouble(0.10, 0.22).toFloat() else random.nextDouble(0.22, 0.38).toFloat(),
            oddEvenBalance = random.nextDouble(-0.85, -0.55).toFloat(),
            spectralTilt = random.nextDouble(0.62, 0.84).toFloat(),
            highPartialDecayExp = random.nextDouble(1.55, 2.20).toFloat(),
            pitchSweepSemi = random.nextDouble(5.0, 11.0).toFloat(),
            pitchDecayMs = 8f,
            noiseMix = random.nextDouble(0.16, 0.30).toFloat(),
            noiseDecayMs = 15f,
            toneHz = random.nextDouble(7800.0, 11500.0).toFloat(),
            resonance = random.nextDouble(1.6, 2.6).toFloat(),
            drive = random.nextDouble(0.14, 0.30).toFloat(),
            attackMs = 0.3f,
            transientPunch = random.nextDouble(0.32, 0.54).toFloat(),
            level = 0.85f,
            vintageMode = vintage,
            articulation = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.KOTO_PLUCK_SPEC)) {
                VoiceArticulation.SIDESTICK
            } else {
                VoiceArticulation.STANDARD
            },
            seed = nextSeed(),
            malletHardness = if (targetGenre == AdditiveDrumGenre.DANCEHALL_90S) 0.90f else random.nextDouble(0.72, 0.92).toFloat()
        )
        val rimName = when (targetGenre) {
            AdditiveDrumGenre.WAREHOUSE_CLANK -> "Clank Rim"
            AdditiveDrumGenre.DANCEHALL_90S -> "Yard Rim"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Bamboo Clack"
            AdditiveDrumGenre.SUB_PHONK_COWBELL -> "Phonk Rim"
            else -> "Hollow Rim"
        }
        pads.add(KitPad(7, rimName, ShortArray(0), muteGroup = 0, additivePatch = rim))

        // Pad 09: Low Formant / Harmonic Tom (scale-tuned)
        val lowTomMidi = scale.octaveNote(subKickMidi, 1)
        val tomMode = when (targetGenre) {
            AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.KOTO_PLUCK_SPEC -> AdditiveSpectralMode.FORMANT_RESONANT
            AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.SUB_PHONK_COWBELL -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
            AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> AdditiveSpectralMode.CLUSTER_STACK
            else -> AdditiveSpectralMode.HARMONIC_ORGAN
        }
        val tomUseComb = targetGenre in setOf(
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH,
            AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.PLASMA_FM_HYBRID
        )
        val lowTom = AdditiveDrumPatch(
            voice = DrumVoice.TOM,
            fundamentalHz = Sub808Synth.noteToHz(lowTomMidi).toFloat(),
            decayMs = random.nextDouble(160.0, 300.0).toFloat(),
            spectralMode = tomMode,
            partialCount = random.nextInt(10, 16),
            harmonicStretch = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.16f else random.nextDouble(0.03, 0.10).toFloat(),
            spectralTilt = random.nextDouble(0.46, 0.68).toFloat(),
            highPartialDecayExp = random.nextDouble(1.45, 2.15).toFloat(),
            formantCenter = random.nextDouble(2.6, 4.4).toFloat(),
            formantDepth = if (tomMode == AdditiveSpectralMode.FORMANT_RESONANT) random.nextDouble(0.55, 0.80).toFloat() else random.nextDouble(0.14, 0.30).toFloat(),
            formantSweep = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE)) 2.4f else 0f,
            combRate = if (tomUseComb) random.nextDouble(1.1, 2.2).toFloat() else 0f,
            combDepth = if (tomUseComb && targetGenre != AdditiveDrumGenre.SYNTH_ORGAN_BASS) random.nextDouble(0.28, 0.45).toFloat() else 0f,
            pitchSweepSemi = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.PLASMA_FM_HYBRID)) random.nextDouble(14.0, 22.0).toFloat() else random.nextDouble(9.0, 15.0).toFloat(),
            pitchDecayMs = random.nextDouble(26.0, 42.0).toFloat(),
            noiseMix = random.nextDouble(0.04, 0.09).toFloat(),
            noiseDecayMs = 18f,
            toneHz = random.nextDouble(3600.0, 5600.0).toFloat(),
            resonance = random.nextDouble(1.2, 1.8).toFloat(),
            drive = random.nextDouble(0.12, 0.24).toFloat(),
            attackMs = 0.6f,
            transientPunch = random.nextDouble(0.20, 0.38).toFloat(),
            level = 0.88f,
            vintageMode = vintage,
            seed = nextSeed(),
            malletHardness = random.nextDouble(0.38, 0.64).toFloat()
        )
        pads.add(KitPad(8, "Harm Tom Lo", ShortArray(0), muteGroup = 0, additivePatch = lowTom))

        // Pad 10: High Formant / Harmonic Tom (scale-5th tuned)
        val hiTomMidi = scale.fifthNote(lowTomMidi)
        val hiTom = lowTom.copy(
            fundamentalHz = Sub808Synth.noteToHz(hiTomMidi).toFloat(),
            decayMs = random.nextDouble(130.0, 235.0).toFloat(),
            formantCenter = random.nextDouble(4.0, 6.0).toFloat(),
            seed = nextSeed()
        )
        pads.add(KitPad(9, "Harm Tom Hi", ShortArray(0), muteGroup = 0, additivePatch = hiTom))

        // Pad 11: Signature Genre Spectral Perc (scale-locked)
        val sigPercTargetMidi = scale.octaveNote(subKickMidi, 2)
        val sigPerc = AdditiveDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = percussionScaleHz(sigPercTargetMidi, subKickMidi, scale, 220f, 580f),
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> random.nextDouble(340.0, 580.0).toFloat()
                AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.KOTO_PLUCK_SPEC -> random.nextDouble(85.0, 185.0).toFloat()
                else -> random.nextDouble(140.0, 290.0).toFloat()
            },
            spectralMode = mainMode,
            partialCount = random.nextInt(14, 22),
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.PLASMA_FM_HYBRID -> random.nextDouble(0.28, 0.72).toFloat()
                AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.CHURCH_CARILLON -> random.nextDouble(0.0, 0.06).toFloat()
                else -> random.nextDouble(0.0, 0.26).toFloat()
            },
            spectralTilt = random.nextDouble(0.62, 0.88).toFloat(),
            highPartialDecayExp = if (targetGenre in setOf(AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE)) 0.65f else random.nextDouble(1.05, 1.75).toFloat(),
            formantCenter = random.nextDouble(3.0, 9.5).toFloat(),
            formantDepth = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> random.nextDouble(0.68, 0.88).toFloat()
                AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.KOTO_PLUCK_SPEC -> random.nextDouble(0.62, 0.82).toFloat()
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.HOLLOW_CHIME -> 0.48f
                AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID -> 0.55f
                else -> random.nextDouble(0.20, 0.42).toFloat()
            },
            formantSweep = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> -2.8f
                AdditiveDrumGenre.DANCEHALL_90S -> -3.6f
                AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID -> 4.2f
                AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> 2.2f
                AdditiveDrumGenre.KOTO_PLUCK_SPEC -> -2.4f
                else -> 0f
            },
            combRate = if (mainMode == AdditiveSpectralMode.COMB_PHASER) random.nextDouble(3.0, 5.2).toFloat() else random.nextDouble(0.8, 1.8).toFloat(),
            combDepth = if (mainMode == AdditiveSpectralMode.COMB_PHASER || targetGenre in setOf(AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE)) random.nextDouble(0.48, 0.72).toFloat() else random.nextDouble(0.18, 0.36).toFloat(),
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.PLASMA_FM_HYBRID -> random.nextDouble(16.0, 26.0).toFloat()
                AdditiveDrumGenre.DANCEHALL_90S -> 14f
                AdditiveDrumGenre.KOTO_PLUCK_SPEC -> random.nextDouble(4.0, 8.0).toFloat()
                else -> 0f
            },
            pitchDecayMs = 28f,
            noiseMix = random.nextDouble(0.05, 0.12).toFloat(),
            noiseDecayMs = 24f,
            toneHz = random.nextDouble(9500.0, 14200.0).toFloat(),
            resonance = random.nextDouble(1.4, 2.4).toFloat(),
            drive = random.nextDouble(0.16, 0.32).toFloat(),
            driveCharacter = driveChar,
            attackMs = if (targetGenre in setOf(AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE)) random.nextDouble(3.5, 9.0).toFloat() else 0.5f,
            transientPunch = random.nextDouble(0.16, 0.34).toFloat(),
            level = 0.86f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = when (targetGenre) {
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> 58f
                AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON -> 36f
                else -> 0f
            },
            phaseCoupling = when {
                targetGenre == AdditiveDrumGenre.PLASMA_FM_HYBRID -> 0.45f
                mainMode == AdditiveSpectralMode.METALLIC_INHARMONIC -> 0.24f
                else -> 0f
            },
            malletHardness = genreMallet
        )
        pads.add(KitPad(10, "${targetGenre.shortLabel} Perc", ShortArray(0), muteGroup = 0, additivePatch = sigPerc))

        // Pad 12: Bronze Gong / Steel Clang / Drill Bell / Carillon / Crystal Bell (scale-locked)
        val bellTargetMidi = scale.octaveNote(subKickMidi, if (targetGenre in setOf(AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.CHURCH_CARILLON)) 1 else 2)
        val gongBell = AdditiveDrumPatch(
            voice = if (targetGenre in setOf(AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.WAREHOUSE_CLANK)) DrumVoice.CYMBAL else DrumVoice.COWBELL,
            fundamentalHz = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON -> percussionScaleHz(bellTargetMidi + 7, subKickMidi, scale, 145f, 240f)
                AdditiveDrumGenre.WAREHOUSE_CLANK -> percussionScaleHz(bellTargetMidi + 5, subKickMidi, scale, 175f, 305f)
                AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.SUB_PHONK_COWBELL, AdditiveDrumGenre.TRAP -> percussionScaleHz(bellTargetMidi + 12, subKickMidi, scale, 330f, 540f)
                else -> percussionScaleHz(bellTargetMidi + 14, subKickMidi, scale, 420f, 760f)
            },
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.CHURCH_CARILLON -> random.nextDouble(480.0, 780.0).toFloat()
                AdditiveDrumGenre.DRILL_BELL_DARK -> random.nextDouble(340.0, 560.0).toFloat()
                else -> random.nextDouble(220.0, 440.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS -> AdditiveSpectralMode.HARMONIC_ORGAN
                AdditiveDrumGenre.SUB_PHONK_COWBELL -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                else -> AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = random.nextInt(18, 24),
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.TRAP -> random.nextDouble(0.0, 0.04).toFloat() // Preserve true minor-3rd church bell tuning
                AdditiveDrumGenre.CHURCH_CARILLON -> random.nextDouble(0.0, 0.02).toFloat()
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS -> random.nextDouble(0.04, 0.14).toFloat()
                else -> random.nextDouble(0.18, 0.58).toFloat()
            },
            spectralTilt = random.nextDouble(0.72, 0.92).toFloat(),
            highPartialDecayExp = random.nextDouble(0.68, 1.05).toFloat(),
            spectralShiftHz = when (targetGenre) {
                AdditiveDrumGenre.WAREHOUSE_CLANK -> 140f
                AdditiveDrumGenre.PLASMA_FM_HYBRID -> 85f
                AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.TRAP, AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.CHURCH_CARILLON -> 0f
                else -> random.nextDouble(20.0, 65.0).toFloat()
            },
            combRate = random.nextDouble(1.2, 2.4).toFloat(),
            combDepth = if (targetGenre == AdditiveDrumGenre.DRILL_BELL_DARK || targetGenre == AdditiveDrumGenre.TRAP) 0.12f else random.nextDouble(0.22, 0.42).toFloat(),
            noiseMix = 0.05f,
            noiseDecayMs = 20f,
            toneHz = if (targetGenre == AdditiveDrumGenre.METALLIC_GONG) random.nextDouble(6200.0, 8800.0).toFloat() else random.nextDouble(11500.0, 15500.0).toFloat(),
            resonance = random.nextDouble(1.2, 2.0).toFloat(),
            drive = if (targetGenre in setOf(AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.SUB_PHONK_COWBELL)) random.nextDouble(0.36, 0.56).toFloat() else random.nextDouble(0.10, 0.22).toFloat(),
            driveCharacter = driveChar,
            attackMs = 0.8f,
            transientPunch = random.nextDouble(0.14, 0.30).toFloat(),
            level = 0.85f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON -> 82f
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> 64f
                AdditiveDrumGenre.WAREHOUSE_CLANK -> 22f
                else -> 12f
            },
            phaseCoupling = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON -> 0.44f
                AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.PLASMA_FM_HYBRID -> 0.48f
                AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.TRAP -> 0.22f
                else -> 0.14f
            },
            malletHardness = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG -> 0.28f
                AdditiveDrumGenre.CHURCH_CARILLON -> 0.86f
                else -> random.nextDouble(0.66, 0.88).toFloat()
            }
        )
        val bellName = when (targetGenre) {
            AdditiveDrumGenre.METALLIC_GONG -> "Bronze Gong"
            AdditiveDrumGenre.WAREHOUSE_CLANK -> "Steel Clang"
            AdditiveDrumGenre.DRILL_BELL_DARK -> "Drill Bell"
            AdditiveDrumGenre.TRAP -> "Trap Bell"
            AdditiveDrumGenre.CRYSTAL_GLASS -> "Crystal Bell"
            AdditiveDrumGenre.SYNTH_ORGAN_BASS -> "Organ Bell"
            AdditiveDrumGenre.CHURCH_CARILLON -> "Carillon Bell"
            AdditiveDrumGenre.SUB_PHONK_COWBELL -> "Phonk Bell"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Temple Chime"
            AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> "Choir Bell"
            else -> "Spec Bell"
        }
        pads.add(KitPad(11, bellName, ShortArray(0), muteGroup = 0, additivePatch = gongBell))

        // Pads 13..16: 4 Pure Additive Drum & Percussion Voices (Ghost Snare, Partial Shaker, Signature Second Perc, Crash/Ride/Gong)
        val ghostSnare = snare.copy(
            fundamentalHz = (snare.fundamentalHz * random.nextDouble(1.16, 1.38).toFloat()).coerceIn(195f, 340f),
            decayMs = random.nextDouble(68.0, 115.0).toFloat(),
            partialCount = random.nextInt(8, 13),
            noiseMix = random.nextDouble(0.38, 0.56).toFloat(),
            noiseDecayMs = random.nextDouble(52.0, 95.0).toFloat(),
            level = 0.82f,
            articulation = if (targetGenre in setOf(
                    AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.DUB_CHORD_PARTIAL,
                    AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.KOTO_PLUCK_SPEC
                )
            ) VoiceArticulation.MUTED else VoiceArticulation.SLAP,
            seed = nextSeed()
        ).validated()
        val ghostSnareName = when (targetGenre) {
            AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> "Glass Brush Ghst"
            AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.PLASMA_FM_HYBRID -> "Clank Ghost Snr"
            AdditiveDrumGenre.HOLLOW_CHIME -> "Hollow Ghost Snr"
            AdditiveDrumGenre.DANCEHALL_90S -> "Yard Ghost Snr"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Bamboo Ghost"
            AdditiveDrumGenre.SUB_PHONK_COWBELL -> "Phonk Ghost"
            else -> "Spec Ghost Snr"
        }

        val partialShaker = AdditiveDrumPatch(
            voice = DrumVoice.SHAKER,
            fundamentalHz = random.nextDouble(860.0, 1780.0).toFloat(),
            decayMs = random.nextDouble(65.0, 138.0).toFloat(),
            spectralMode = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID)) {
                AdditiveSpectralMode.COMB_PHASER
            } else {
                AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = random.nextInt(14, 20),
            harmonicStretch = random.nextDouble(0.28, 0.76).toFloat(),
            spectralTilt = random.nextDouble(0.84, 0.98).toFloat(),
            highPartialDecayExp = random.nextDouble(0.65, 0.95).toFloat(),
            combRate = random.nextDouble(2.8, 5.6).toFloat(),
            combDepth = random.nextDouble(0.32, 0.60).toFloat(),
            spectralShiftHz = random.nextDouble(180.0, 340.0).toFloat(),
            noiseMix = random.nextDouble(0.58, 0.82).toFloat(),
            noiseDecayMs = random.nextDouble(62.0, 125.0).toFloat(),
            noiseHpHz = random.nextDouble(4000.0, 6400.0).toFloat(),
            toneHz = random.nextDouble(8800.0, 13800.0).toFloat(),
            resonance = random.nextDouble(1.2, 1.9).toFloat(),
            drive = random.nextDouble(0.10, 0.22).toFloat(),
            attackMs = random.nextDouble(5.5, 16.0).toFloat(),
            transientPunch = 0.10f,
            level = 0.82f,
            vintageMode = vintage,
            articulation = if (random.nextBoolean()) VoiceArticulation.FORWARD else VoiceArticulation.BACKWARD,
            seed = nextSeed(),
            phaseCoupling = 0.22f
        ).validated()
        val shakerName = when (targetGenre) {
            AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.CHURCH_CARILLON -> "Crystal Shaker"
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID -> "Comb Cabasa"
            AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.WAREHOUSE_CLANK -> "Bronze Maraca"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Bamboo Shaker"
            AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> "Ensemble Shk"
            else -> "Spec Shaker"
        }

        val secondPercTargetMidi = scale.fifthNote(scale.octaveNote(subKickMidi, 2))
        val secondPerc = AdditiveDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID ->
                    percussionScaleHz(secondPercTargetMidi + 5, subKickMidi, scale, 320f, 640f)
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.HOLLOW_CHIME ->
                    percussionScaleHz(secondPercTargetMidi, subKickMidi, scale, 210f, 400f)
                else -> percussionScaleHz(secondPercTargetMidi, subKickMidi, scale, 260f, 540f)
            },
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.PLASMA_FM_HYBRID -> random.nextDouble(85.0, 170.0).toFloat()
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> random.nextDouble(240.0, 460.0).toFloat()
                else -> random.nextDouble(125.0, 250.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> AdditiveSpectralMode.CLUSTER_STACK
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.KOTO_PLUCK_SPEC -> AdditiveSpectralMode.FORMANT_RESONANT
                AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.SUB_PHONK_COWBELL -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.PLASMA_FM_HYBRID -> AdditiveSpectralMode.COMB_PHASER
                AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.CRYSTAL_GLASS -> AdditiveSpectralMode.HARMONIC_ORGAN
                else -> AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = random.nextInt(12, 18),
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.KOTO_PLUCK_SPEC -> 0.16f
                AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.CRYSTAL_GLASS -> 0.04f
                else -> random.nextDouble(0.20, 0.44).toFloat()
            },
            oddEvenBalance = when (targetGenre) {
                AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.SUB_PHONK_COWBELL -> -0.7f
                AdditiveDrumGenre.SYNTH_ORGAN_BASS -> 0.30f
                else -> random.nextDouble(-0.25, 0.25).toFloat()
            },
            spectralTilt = random.nextDouble(0.58, 0.80).toFloat(),
            highPartialDecayExp = random.nextDouble(1.15, 1.85).toFloat(),
            formantCenter = random.nextDouble(3.4, 5.8).toFloat(),
            formantDepth = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE)) random.nextDouble(0.54, 0.78).toFloat() else random.nextDouble(0.20, 0.40).toFloat(),
            formantSweep = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE)) 3.2f else 0f,
            combRate = random.nextDouble(2.2, 4.2).toFloat(),
            combDepth = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.PLASMA_FM_HYBRID)) random.nextDouble(0.38, 0.62).toFloat() else random.nextDouble(0.12, 0.28).toFloat(),
            spectralShiftHz = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 85f else 0f,
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.DANCEHALL_90S, AdditiveDrumGenre.PLASMA_FM_HYBRID -> 22f
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS -> 0f
                else -> random.nextDouble(5.0, 12.0).toFloat()
            },
            pitchDecayMs = 24f,
            noiseMix = 0.07f,
            noiseDecayMs = 18f,
            toneHz = random.nextDouble(8200.0, 11800.0).toFloat(),
            resonance = random.nextDouble(1.4, 2.3).toFloat(),
            drive = random.nextDouble(0.14, 0.28).toFloat(),
            driveCharacter = driveChar,
            attackMs = 0.5f,
            transientPunch = random.nextDouble(0.20, 0.36).toFloat(),
            level = 0.85f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = when (targetGenre) {
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> 45f
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.CHURCH_CARILLON -> 24f
                else -> 0f
            },
            phaseCoupling = if (targetGenre == AdditiveDrumGenre.METALLIC_GONG) 0.26f else if (targetGenre in setOf(AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS)) 0f else 0.10f,
            malletHardness = genreMallet
        ).validated()
        val secondPercName = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.PLASMA_FM_HYBRID -> "Laser Zap"
            AdditiveDrumGenre.DANCEHALL_90S -> "Yard Siren"
            AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON -> "Bronze Bowl"
            AdditiveDrumGenre.DUB_CHORD_PARTIAL -> "Dub Formant"
            AdditiveDrumGenre.HOLLOW_CHIME -> "Hollow Block"
            AdditiveDrumGenre.SYNTH_ORGAN_BASS -> "Organ Clave"
            AdditiveDrumGenre.CRYSTAL_GLASS -> "Crystal Ping"
            AdditiveDrumGenre.AMBIENT_SHIMMER -> "Shmr Mallet"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Koto Pluck"
            AdditiveDrumGenre.SUB_PHONK_COWBELL -> "Phonk Block"
            AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE -> "Solina Chord"
            else -> "Spec Perc 2"
        }

        val isRide = targetGenre in setOf(
            AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.CRYSTAL_GLASS,
            AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE, AdditiveDrumGenre.BOOM_BAP
        )
        val cymbal = AdditiveDrumPatch(
            voice = DrumVoice.CYMBAL,
            fundamentalHz = random.nextDouble(480.0, 860.0).toFloat(),
            decayMs = if (isRide) random.nextDouble(400.0, 680.0).toFloat() else random.nextDouble(260.0, 480.0).toFloat(),
            spectralMode = if (targetGenre in setOf(AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE)) {
                AdditiveSpectralMode.CLUSTER_STACK
            } else {
                AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = random.nextInt(20, 25),
            harmonicStretch = random.nextDouble(0.28, 0.68).toFloat(),
            spectralTilt = random.nextDouble(0.80, 0.94).toFloat(),
            highPartialDecayExp = if (isRide) random.nextDouble(0.55, 0.75).toFloat() else random.nextDouble(0.72, 0.98).toFloat(),
            combRate = random.nextDouble(1.0, 2.2).toFloat(),
            combDepth = random.nextDouble(0.08, 0.22).toFloat(),
            spectralShiftHz = if (targetGenre in setOf(AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.PLASMA_FM_HYBRID)) 145f else random.nextDouble(65.0, 125.0).toFloat(),
            noiseMix = random.nextDouble(0.24, 0.40).toFloat(),
            noiseDecayMs = random.nextDouble(210.0, 420.0).toFloat(),
            noiseHpHz = random.nextDouble(4600.0, 6800.0).toFloat(),
            toneHz = if (targetGenre in setOf(AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.BOOM_BAP)) random.nextDouble(9200.0, 11800.0).toFloat() else random.nextDouble(10800.0, 14200.0).toFloat(),
            resonance = random.nextDouble(1.15, 1.75).toFloat(),
            drive = if (targetGenre in setOf(AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.PLASMA_FM_HYBRID)) 0.20f else random.nextDouble(0.08, 0.18).toFloat(),
            driveCharacter = kickDriveChar,
            attackMs = if (targetGenre in setOf(AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.VINTAGE_SOLINA_ENSEMBLE)) 8.0f else 0.8f,
            transientPunch = 0.16f,
            level = 0.84f,
            vintageMode = vintage,
            articulation = if (isRide && random.nextBoolean()) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
            seed = nextSeed(),
            partialBloomMs = if (isRide) 24f else random.nextDouble(32.0, 62.0).toFloat(),
            phaseCoupling = if (targetGenre in setOf(AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.PLASMA_FM_HYBRID)) 0.44f else 0.34f,
            malletHardness = random.nextDouble(0.64, 0.88).toFloat()
        ).validated()
        val cymbalName = when {
            targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK -> "Clank Trash"
            targetGenre in setOf(AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON) -> "Bronze Crash"
            targetGenre == AdditiveDrumGenre.PLASMA_FM_HYBRID -> "Plasma Trash"
            targetGenre == AdditiveDrumGenre.BOOM_BAP -> "Dusty Ride"
            targetGenre == AdditiveDrumGenre.TRAP -> "Trap Crash"
            isRide -> "Spec Ride Cym"
            else -> "Spec Crash"
        }

        listOf(
            ghostSnare to ghostSnareName,
            partialShaker to shakerName,
            secondPerc to secondPercName,
            cymbal to cymbalName
        ).forEachIndexed { idx, (patch, label) ->
            checked()
            val padIdx = 12 + idx
            pads.add(
                KitPad(
                    padIdx,
                    label,
                    ShortArray(0),
                    muteGroup = 0,
                    additivePatch = patch
                )
            )
        }

        val prepared = pads.map { pad ->
            checked()
            val patch = pad.additivePatch!!
            if (targetGenre == AdditiveDrumGenre.SHATTA) pad.copy(name = "Shatta ${pad.name}", additivePatch = AdditiveCaribbean.shatta(patch, random).validated())
            else pad.copy(additivePatch = patch.validated())
        }
        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            if (pad.padIndex in activePadIndices) pad.copy(pcm = AdditiveDrumSynth.render(pad.additivePatch!!, checkCancelled = checked)) else pad
        }
        val activeCount = prepared.count { it.padIndex in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(prepared, renderPad) else prepared.mapIndexed(renderPad)
        checked()
        return result
    }
}
