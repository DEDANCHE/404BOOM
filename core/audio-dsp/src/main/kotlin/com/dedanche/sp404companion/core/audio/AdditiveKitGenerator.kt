package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/**
 * 16-pad spectral additive drum kit & single-patch generator for `[ADD]` ([AdditiveDrumSynth]).
 */
object AdditiveKitGenerator {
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
        val pads = ArrayList<KitPad>(16)

        val vintage = if (targetGenre == AdditiveDrumGenre.KAWAI_K5000) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
        val shortNoiseTail = targetGenre in setOf(AdditiveDrumGenre.WOOD_MALLET_SPEC, AdditiveDrumGenre.COMB_TECHNO)
        val driveChar = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.COMB_TECHNO -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }
        val kickDriveChar = if (driveChar == DriveCharacter.WAVEFOLD) DriveCharacter.TUBE_ASYMMETRIC else driveChar
        val mainMode = when (targetGenre) {
            AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.ANY -> AdditiveSpectralMode.HARMONIC_ORGAN
            AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON -> AdditiveSpectralMode.METALLIC_INHARMONIC
            AdditiveDrumGenre.GAMELAN_BRONZE, AdditiveDrumGenre.AMBIENT_SHIMMER -> AdditiveSpectralMode.CLUSTER_STACK
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.COMB_TECHNO -> AdditiveSpectralMode.COMB_PHASER
            AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.KOTO_PLUCK_SPEC, AdditiveDrumGenre.KAWAI_K5000 -> AdditiveSpectralMode.FORMANT_RESONANT
            AdditiveDrumGenre.WOOD_MALLET_SPEC -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
        }
        val genreMallet = when (targetGenre) {
            AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.KAWAI_K5000 -> random.nextDouble(0.68, 0.90).toFloat()
            AdditiveDrumGenre.COMB_TECHNO -> random.nextDouble(0.62, 0.84).toFloat()
            AdditiveDrumGenre.WOOD_MALLET_SPEC -> random.nextDouble(0.45, 0.75).toFloat()
            AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.AMBIENT_SHIMMER -> random.nextDouble(0.24, 0.44).toFloat()
            AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON, AdditiveDrumGenre.GAMELAN_BRONZE -> random.nextDouble(0.32, 0.56).toFloat()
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
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> random.nextDouble(340.0, 560.0).toFloat()
                AdditiveDrumGenre.CHURCH_CARILLON, AdditiveDrumGenre.GAMELAN_BRONZE -> random.nextDouble(280.0, 440.0).toFloat()
                AdditiveDrumGenre.KAWAI_K5000 -> random.nextDouble(160.0, 260.0).toFloat()
                AdditiveDrumGenre.COMB_TECHNO -> random.nextDouble(140.0, 225.0).toFloat()
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> random.nextDouble(105.0, 175.0).toFloat()
                AdditiveDrumGenre.SYNTH_ORGAN_BASS -> random.nextDouble(165.0, 280.0).toFloat()
                AdditiveDrumGenre.LASER_SPECTRAL -> random.nextDouble(155.0, 265.0).toFloat()
                else -> random.nextDouble(215.0, 390.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                AdditiveDrumGenre.COMB_TECHNO -> AdditiveSpectralMode.COMB_PHASER
                AdditiveDrumGenre.KAWAI_K5000 -> AdditiveSpectralMode.FORMANT_RESONANT
                else -> AdditiveSpectralMode.HARMONIC_ORGAN
            },
            partialCount = if (targetGenre == AdditiveDrumGenre.KAWAI_K5000) random.nextInt(18, 24) else random.nextInt(5, 9),
            harmonicStretch = if (targetGenre == AdditiveDrumGenre.GAMELAN_BRONZE) random.nextDouble(0.06, 0.14).toFloat() else 0.0f,
            oddEvenBalance = when (targetGenre) {
                AdditiveDrumGenre.SYNTH_ORGAN_BASS -> random.nextDouble(0.28, 0.55).toFloat()
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> random.nextDouble(-0.85, -0.55).toFloat()
                else -> random.nextDouble(-0.25, 0.12).toFloat()
            },
            spectralTilt = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) random.nextDouble(0.08, 0.18).toFloat() else random.nextDouble(0.10, 0.24).toFloat(),
            highPartialDecayExp = random.nextDouble(2.8, 3.8).toFloat(),
            formantCenter = if (targetGenre == AdditiveDrumGenre.KAWAI_K5000) 2.6f else 4.0f,
            formantDepth = if (targetGenre == AdditiveDrumGenre.KAWAI_K5000) 0.42f else 0.0f,
            combRate = if (targetGenre == AdditiveDrumGenre.COMB_TECHNO) random.nextDouble(2.5, 6.5).toFloat() else 0f,
            combDepth = if (targetGenre == AdditiveDrumGenre.COMB_TECHNO) random.nextDouble(0.45, 0.78).toFloat() else 0f,
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL -> random.nextDouble(26.0, 42.0).toFloat()
                AdditiveDrumGenre.COMB_TECHNO -> random.nextDouble(18.0, 30.0).toFloat()
                else -> random.nextDouble(14.0, 26.0).toFloat()
            },
            pitchDecayMs = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL -> random.nextDouble(16.0, 36.0).toFloat()
                else -> random.nextDouble(10.0, 24.0).toFloat()
            },
            noiseMix = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.CHURCH_CARILLON)) 0f else random.nextDouble(0.0, 0.014).toFloat(),
            noiseDecayMs = random.nextDouble(2.5, 5.0).toFloat(),
            noiseHpHz = 1100f,
            toneHz = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) random.nextDouble(800.0, 1500.0).toFloat() else random.nextDouble(950.0, 1850.0).toFloat(),
            resonance = if (targetGenre == AdditiveDrumGenre.KAWAI_K5000) 1.55f else random.nextDouble(0.95, 1.40).toFloat(),
            drive = random.nextDouble(0.08, 0.22).toFloat(),
            driveCharacter = kickDriveChar,
            attackMs = random.nextDouble(0.25, 0.75).toFloat(),
            transientPunch = if (targetGenre == AdditiveDrumGenre.WOOD_MALLET_SPEC) random.nextDouble(0.42, 0.64).toFloat() else random.nextDouble(0.32, 0.58).toFloat(),
            level = 0.94f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = if (targetGenre == AdditiveDrumGenre.GAMELAN_BRONZE) 18f else 0f,
            phaseCoupling = if (targetGenre == AdditiveDrumGenre.GAMELAN_BRONZE) 0.22f else 0f,
            malletHardness = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 0.22f else genreMallet
        )
        val kick1Name = when (targetGenre) {
            AdditiveDrumGenre.KAWAI_K5000 -> "K5K Kk ${Sub808Synth.noteName(subKickMidi)}"
            AdditiveDrumGenre.GAMELAN_BRONZE -> "Kenong ${Sub808Synth.noteName(subKickMidi)}"
            AdditiveDrumGenre.WOOD_MALLET_SPEC -> "Wood Kk ${Sub808Synth.noteName(subKickMidi)}"
            AdditiveDrumGenre.COMB_TECHNO -> "Comb Kk ${Sub808Synth.noteName(subKickMidi)}"
            else -> "Add Kk ${Sub808Synth.noteName(subKickMidi)}"
        }
        pads.add(KitPad(0, kick1Name, ShortArray(0), muteGroup = 0, additivePatch = kick1))

        // Pad 02: Genre-Shaped Secondary / Zap Kick (scale-locked)
        val kick2 = AdditiveDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = percussionScaleHz(subKickMidi + 3, subKickMidi, scale, 48f, 92f),
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> random.nextDouble(220.0, 360.0).toFloat()
                AdditiveDrumGenre.COMB_TECHNO -> random.nextDouble(105.0, 175.0).toFloat()
                AdditiveDrumGenre.LASER_SPECTRAL -> random.nextDouble(115.0, 195.0).toFloat()
                else -> random.nextDouble(140.0, 255.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.WOOD_MALLET_SPEC -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.KAWAI_K5000 -> AdditiveSpectralMode.FORMANT_RESONANT
                AdditiveDrumGenre.COMB_TECHNO -> AdditiveSpectralMode.COMB_PHASER
                else -> AdditiveSpectralMode.HARMONIC_ORGAN
            },
            partialCount = random.nextInt(6, 10),
            harmonicStretch = 0.0f,
            oddEvenBalance = if (targetGenre == AdditiveDrumGenre.SYNTH_ORGAN_BASS) 0.42f else random.nextDouble(-0.35, 0.15).toFloat(),
            spectralTilt = random.nextDouble(0.14, 0.28).toFloat(),
            highPartialDecayExp = random.nextDouble(2.5, 3.5).toFloat(),
            combRate = if (targetGenre == AdditiveDrumGenre.COMB_TECHNO) random.nextDouble(3.2, 7.0).toFloat() else 0f,
            combDepth = if (targetGenre == AdditiveDrumGenre.COMB_TECHNO) random.nextDouble(0.45, 0.75).toFloat() else 0f,
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL -> random.nextDouble(28.0, 44.0).toFloat()
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> random.nextDouble(14.0, 24.0).toFloat()
                else -> random.nextDouble(20.0, 34.0).toFloat()
            },
            pitchDecayMs = if (targetGenre == AdditiveDrumGenre.LASER_SPECTRAL) random.nextDouble(26.0, 52.0).toFloat() else random.nextDouble(15.0, 34.0).toFloat(),
            noiseMix = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 0f else random.nextDouble(0.0, 0.018).toFloat(),
            noiseDecayMs = random.nextDouble(2.8, 5.5).toFloat(),
            noiseHpHz = 1350f,
            toneHz = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 1200f else random.nextDouble(1250.0, 2350.0).toFloat(),
            resonance = random.nextDouble(1.0, 1.45).toFloat(),
            drive = random.nextDouble(0.10, 0.22).toFloat(),
            driveCharacter = kickDriveChar,
            attackMs = 0.4f,
            transientPunch = random.nextDouble(0.38, 0.62).toFloat(),
            level = 0.90f,
            vintageMode = vintage,
            seed = nextSeed(),
            malletHardness = random.nextDouble(0.28, 0.58).toFloat()
        )
        val kick2Name = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL -> "Laser Kick"
            AdditiveDrumGenre.DUB_CHORD_PARTIAL -> "Dub Sub Kick"
            AdditiveDrumGenre.KAWAI_K5000 -> "K5K Sub Kick"
            AdditiveDrumGenre.GAMELAN_BRONZE -> "Gong Kick"
            AdditiveDrumGenre.WOOD_MALLET_SPEC -> "Wood Thump"
            AdditiveDrumGenre.COMB_TECHNO -> "Razor Kick"
            AdditiveDrumGenre.SYNTH_ORGAN_BASS -> "Organ Kick"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Koto Thump"
            AdditiveDrumGenre.CHURCH_CARILLON -> "Pedal Kick"
            else -> "Spec Kick 2"
        }
        pads.add(KitPad(1, kick2Name, ShortArray(0), muteGroup = 0, additivePatch = kick2))

        // Pad 03: Spectral Snare (multi-archetype)
        val snareArche = random.nextInt(3)
        val snare = AdditiveDrumPatch(
            voice = DrumVoice.SNARE,
            fundamentalHz = random.nextDouble(160.0, 232.0).toFloat(),
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.KAWAI_K5000 -> random.nextDouble(80.0, 135.0).toFloat()
                AdditiveDrumGenre.CRYSTAL_GLASS -> random.nextDouble(85.0, 145.0).toFloat()
                AdditiveDrumGenre.KOTO_PLUCK_SPEC, AdditiveDrumGenre.COMB_TECHNO -> random.nextDouble(85.0, 145.0).toFloat()
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> random.nextDouble(115.0, 185.0).toFloat()
                AdditiveDrumGenre.GAMELAN_BRONZE -> random.nextDouble(145.0, 245.0).toFloat()
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.DUB_CHORD_PARTIAL -> random.nextDouble(175.0, 285.0).toFloat()
                else -> random.nextDouble(125.0, 230.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.COMB_TECHNO -> AdditiveSpectralMode.COMB_PHASER
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.GAMELAN_BRONZE -> AdditiveSpectralMode.CLUSTER_STACK
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.KOTO_PLUCK_SPEC, AdditiveDrumGenre.KAWAI_K5000 -> AdditiveSpectralMode.FORMANT_RESONANT
                else -> if (snareArche == 2) AdditiveSpectralMode.ODD_HOLLOW_SQUARE else AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = if (targetGenre == AdditiveDrumGenre.KAWAI_K5000) random.nextInt(18, 24) else random.nextInt(9, 15),
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.KOTO_PLUCK_SPEC -> random.nextDouble(0.02, 0.08).toFloat()
                AdditiveDrumGenre.GAMELAN_BRONZE -> random.nextDouble(0.14, 0.28).toFloat()
                else -> random.nextDouble(0.03, 0.14).toFloat()
            },
            oddEvenBalance = if (targetGenre == AdditiveDrumGenre.WOOD_MALLET_SPEC) -0.55f else random.nextDouble(-0.25, 0.25).toFloat(),
            spectralTilt = random.nextDouble(0.34, 0.58).toFloat(),
            highPartialDecayExp = if (targetGenre == AdditiveDrumGenre.AMBIENT_SHIMMER) 1.65f else random.nextDouble(1.90, 2.75).toFloat(),
            formantCenter = random.nextDouble(3.0, 7.5).toFloat(),
            formantDepth = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.KAWAI_K5000 -> random.nextDouble(0.48, 0.72).toFloat()
                AdditiveDrumGenre.KOTO_PLUCK_SPEC -> random.nextDouble(0.40, 0.62).toFloat()
                else -> random.nextDouble(0.14, 0.38).toFloat()
            },
            formantSweep = if (targetGenre == AdditiveDrumGenre.KAWAI_K5000) -1.8f else 0f,
            combRate = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.COMB_TECHNO)) random.nextDouble(2.8, 7.5).toFloat() else random.nextDouble(0.3, 1.4).toFloat(),
            combDepth = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.COMB_TECHNO, AdditiveDrumGenre.AMBIENT_SHIMMER)) random.nextDouble(0.42, 0.74).toFloat() else random.nextDouble(0.10, 0.28).toFloat(),
            spectralShiftHz = if (targetGenre == AdditiveDrumGenre.COMB_TECHNO) random.nextDouble(40.0, 120.0).toFloat() else 0f,
            pitchSweepSemi = if (targetGenre == AdditiveDrumGenre.LASER_SPECTRAL) random.nextDouble(10.0, 16.0).toFloat() else random.nextDouble(7.0, 12.0).toFloat(),
            pitchDecayMs = random.nextDouble(8.0, 16.0).toFloat(),
            noiseMix = random.nextDouble(0.32, 0.54).toFloat(),
            noiseDecayMs = random.nextDouble(75.0, 155.0).toFloat() *
                (if (shortNoiseTail) 0.68f else 1f),
            noiseHpHz = random.nextDouble(1200.0, 2100.0).toFloat(),
            toneHz = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> 7800f
                AdditiveDrumGenre.KAWAI_K5000 -> random.nextDouble(6800.0, 9600.0).toFloat()
                AdditiveDrumGenre.GAMELAN_BRONZE -> random.nextDouble(6200.0, 9200.0).toFloat()
                else -> random.nextDouble(8800.0, 13000.0).toFloat()
            },
            resonance = random.nextDouble(1.10, 1.75).toFloat(),
            drive = random.nextDouble(0.14, 0.28).toFloat(),
            driveCharacter = kickDriveChar,
            attackMs = 0.4f,
            transientPunch = if (targetGenre == AdditiveDrumGenre.CRYSTAL_GLASS) random.nextDouble(0.45, 0.65).toFloat() else random.nextDouble(0.26, 0.46).toFloat(),
            level = 0.88f,
            vintageMode = vintage,
            seed = nextSeed(),
            phaseCoupling = if (targetGenre == AdditiveDrumGenre.GAMELAN_BRONZE) 0.28f else random.nextDouble(0.0, 0.08).toFloat(),
            malletHardness = genreMallet
        )
        val snareName = when (targetGenre) {
            AdditiveDrumGenre.CRYSTAL_GLASS -> "Glass Snare"
            AdditiveDrumGenre.KAWAI_K5000 -> "K5K Form Snr"
            AdditiveDrumGenre.GAMELAN_BRONZE -> "Bronze Snare"
            AdditiveDrumGenre.WOOD_MALLET_SPEC -> "Wood Snare"
            AdditiveDrumGenre.COMB_TECHNO -> "Comb Snare"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Bamboo Snare"
            AdditiveDrumGenre.CHURCH_CARILLON -> "Chime Snare"
            else -> "Spec Snare"
        }
        pads.add(KitPad(2, snareName, ShortArray(0), muteGroup = 0, additivePatch = snare))

        // Pad 04: Spectral Comb / Formant Clap
        val clap = AdditiveDrumPatch(
            voice = DrumVoice.CLAP,
            fundamentalHz = random.nextDouble(270.0, 420.0).toFloat(),
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.COMB_TECHNO, AdditiveDrumGenre.KAWAI_K5000 -> random.nextDouble(68.0, 115.0).toFloat()
                else -> random.nextDouble(95.0, 175.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.COMB_TECHNO -> AdditiveSpectralMode.COMB_PHASER
                AdditiveDrumGenre.AMBIENT_SHIMMER -> AdditiveSpectralMode.CLUSTER_STACK
                else -> AdditiveSpectralMode.FORMANT_RESONANT
            },
            partialCount = random.nextInt(9, 15),
            harmonicStretch = random.nextDouble(0.14, 0.36).toFloat(),
            spectralTilt = random.nextDouble(0.48, 0.72).toFloat(),
            highPartialDecayExp = random.nextDouble(1.6, 2.4).toFloat(),
            formantCenter = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 4.0f else random.nextDouble(4.2, 7.0).toFloat(),
            formantDepth = random.nextDouble(0.45, 0.74).toFloat(),
            formantSweep = random.nextDouble(-2.5, 2.5).toFloat(),
            combRate = if (targetGenre == AdditiveDrumGenre.COMB_TECHNO) random.nextDouble(3.5, 7.5).toFloat() else random.nextDouble(0.8, 2.0).toFloat(),
            combDepth = if (targetGenre == AdditiveDrumGenre.COMB_TECHNO) random.nextDouble(0.50, 0.80).toFloat() else random.nextDouble(0.24, 0.52).toFloat(),
            noiseMix = random.nextDouble(0.72, 0.88).toFloat(),
            noiseDecayMs = random.nextDouble(95.0, 185.0).toFloat() *
                (if (shortNoiseTail) 0.65f else 1f),
            noiseHpHz = if (targetGenre == AdditiveDrumGenre.CRYSTAL_GLASS) 1550f else random.nextDouble(950.0, 1550.0).toFloat(),
            toneHz = random.nextDouble(8800.0, 12600.0).toFloat(),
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
        val clapName = if (targetGenre == AdditiveDrumGenre.COMB_TECHNO) "Comb Clap" else "Spec Clap"
        pads.add(KitPad(3, clapName, ShortArray(0), muteGroup = 0, additivePatch = clap))

        // Pads 05, 06, 07: Genre-Shaped Metallic Hats (MG 1)
        val hatStretch = random.nextDouble(0.32, 0.88).toFloat()
        val hatShift = random.nextDouble(140.0, 440.0).toFloat()
        val hatMode = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.COMB_TECHNO -> AdditiveSpectralMode.COMB_PHASER
            AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.GAMELAN_BRONZE -> AdditiveSpectralMode.CLUSTER_STACK
            else -> AdditiveSpectralMode.METALLIC_INHARMONIC
        }
        val hatTag = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL -> "Laser"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Hollow"
            AdditiveDrumGenre.KAWAI_K5000 -> "K5K"
            AdditiveDrumGenre.GAMELAN_BRONZE -> "Ceng"
            AdditiveDrumGenre.WOOD_MALLET_SPEC -> "Wood"
            AdditiveDrumGenre.COMB_TECHNO -> "Comb"
            AdditiveDrumGenre.AMBIENT_SHIMMER -> "Shmr"
            AdditiveDrumGenre.CHURCH_CARILLON -> "Bronze"
            else -> "Glass"
        }
        val hatClosed = AdditiveDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            fundamentalHz = random.nextDouble(395.0, 650.0).toFloat(),
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.COMB_TECHNO -> random.nextDouble(28.0, 52.0).toFloat()
                AdditiveDrumGenre.CRYSTAL_GLASS -> random.nextDouble(34.0, 62.0).toFloat()
                else -> random.nextDouble(44.0, 86.0).toFloat()
            },
            spectralMode = hatMode,
            partialCount = if (targetGenre == AdditiveDrumGenre.KAWAI_K5000) random.nextInt(18, 24) else random.nextInt(16, 23),
            harmonicStretch = hatStretch,
            spectralTilt = random.nextDouble(0.84, 1.0).toFloat(),
            highPartialDecayExp = random.nextDouble(0.72, 1.05).toFloat(),
            combRate = if (hatMode == AdditiveSpectralMode.COMB_PHASER) random.nextDouble(3.2, 6.2).toFloat() else random.nextDouble(0.6, 1.4).toFloat(),
            combDepth = if (hatMode == AdditiveSpectralMode.COMB_PHASER) random.nextDouble(0.45, 0.72).toFloat() else random.nextDouble(0.14, 0.28).toFloat(),
            spectralShiftHz = hatShift,
            noiseMix = if (targetGenre == AdditiveDrumGenre.CRYSTAL_GLASS) 0.42f else random.nextDouble(0.44, 0.62).toFloat(),
            noiseDecayMs = random.nextDouble(38.0, 56.0).toFloat(),
            noiseHpHz = random.nextDouble(5600.0, 7400.0).toFloat(),
            toneHz = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 5800f else random.nextDouble(7600.0, 10800.0).toFloat(),
            resonance = random.nextDouble(1.15, 1.75).toFloat(),
            drive = 0.14f,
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
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> random.nextDouble(22.0, 46.0).toFloat()
                AdditiveDrumGenre.COMB_TECHNO -> random.nextDouble(24.0, 50.0).toFloat()
                else -> random.nextDouble(44.0, 98.0).toFloat()
            },
            spectralMode = if (targetGenre == AdditiveDrumGenre.COMB_TECHNO) AdditiveSpectralMode.COMB_PHASER else AdditiveSpectralMode.ODD_HOLLOW_SQUARE,
            partialCount = random.nextInt(10, 16),
            harmonicStretch = if (targetGenre in setOf(AdditiveDrumGenre.KOTO_PLUCK_SPEC, AdditiveDrumGenre.WOOD_MALLET_SPEC)) random.nextDouble(0.10, 0.22).toFloat() else random.nextDouble(0.22, 0.38).toFloat(),
            oddEvenBalance = random.nextDouble(-0.85, -0.55).toFloat(),
            spectralTilt = random.nextDouble(0.62, 0.84).toFloat(),
            highPartialDecayExp = random.nextDouble(1.55, 2.20).toFloat(),
            spectralShiftHz = if (targetGenre == AdditiveDrumGenre.COMB_TECHNO) 75f else 0f,
            pitchSweepSemi = random.nextDouble(5.0, 11.0).toFloat(),
            pitchDecayMs = 8f,
            noiseMix = random.nextDouble(0.16, 0.30).toFloat(),
            noiseDecayMs = 15f,
            toneHz = if (targetGenre == AdditiveDrumGenre.WOOD_MALLET_SPEC) random.nextDouble(6200.0, 9200.0).toFloat() else random.nextDouble(7800.0, 11500.0).toFloat(),
            resonance = random.nextDouble(1.6, 2.6).toFloat(),
            drive = random.nextDouble(0.14, 0.30).toFloat(),
            attackMs = 0.3f,
            transientPunch = if (targetGenre == AdditiveDrumGenre.WOOD_MALLET_SPEC) random.nextDouble(0.48, 0.68).toFloat() else random.nextDouble(0.32, 0.54).toFloat(),
            level = 0.85f,
            vintageMode = vintage,
            articulation = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.KOTO_PLUCK_SPEC, AdditiveDrumGenre.WOOD_MALLET_SPEC)) {
                VoiceArticulation.SIDESTICK
            } else {
                VoiceArticulation.STANDARD
            },
            seed = nextSeed(),
            malletHardness = if (targetGenre == AdditiveDrumGenre.WOOD_MALLET_SPEC) 0.88f else random.nextDouble(0.72, 0.92).toFloat()
        )
        val rimName = when (targetGenre) {
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Bamboo Clack"
            AdditiveDrumGenre.WOOD_MALLET_SPEC -> "Woodblock Rim"
            AdditiveDrumGenre.KAWAI_K5000 -> "K5K Rim"
            AdditiveDrumGenre.COMB_TECHNO -> "Comb Click"
            else -> "Hollow Rim"
        }
        pads.add(KitPad(7, rimName, ShortArray(0), muteGroup = 0, additivePatch = rim))

        // Pad 09: Low Formant / Harmonic Tom (scale-tuned)
        val lowTomMidi = scale.octaveNote(subKickMidi, 1)
        val tomMode = when (targetGenre) {
            AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.KOTO_PLUCK_SPEC, AdditiveDrumGenre.KAWAI_K5000 -> AdditiveSpectralMode.FORMANT_RESONANT
            AdditiveDrumGenre.WOOD_MALLET_SPEC -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
            AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.GAMELAN_BRONZE -> AdditiveSpectralMode.CLUSTER_STACK
            AdditiveDrumGenre.COMB_TECHNO -> AdditiveSpectralMode.COMB_PHASER
            else -> AdditiveSpectralMode.HARMONIC_ORGAN
        }
        val tomUseComb = targetGenre in setOf(
            AdditiveDrumGenre.LASER_SPECTRAL,
            AdditiveDrumGenre.DUB_CHORD_PARTIAL,
            AdditiveDrumGenre.COMB_TECHNO
        )
        val lowTom = AdditiveDrumPatch(
            voice = DrumVoice.TOM,
            fundamentalHz = Sub808Synth.noteToHz(lowTomMidi).toFloat(),
            decayMs = if (targetGenre == AdditiveDrumGenre.WOOD_MALLET_SPEC) random.nextDouble(130.0, 210.0).toFloat() else random.nextDouble(160.0, 300.0).toFloat(),
            spectralMode = tomMode,
            partialCount = random.nextInt(10, 16),
            harmonicStretch = random.nextDouble(0.03, 0.10).toFloat(),
            oddEvenBalance = if (targetGenre == AdditiveDrumGenre.WOOD_MALLET_SPEC) -0.68f else 0.0f,
            spectralTilt = random.nextDouble(0.46, 0.68).toFloat(),
            highPartialDecayExp = random.nextDouble(1.45, 2.15).toFloat() + if (shortNoiseTail) 0.65f else 0f,
            formantCenter = random.nextDouble(2.6, 4.4).toFloat(),
            formantDepth = if (tomMode == AdditiveSpectralMode.FORMANT_RESONANT) random.nextDouble(0.55, 0.80).toFloat() else random.nextDouble(0.14, 0.30).toFloat(),
            formantSweep = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL)) 2.4f else 0f,
            combRate = if (tomUseComb) random.nextDouble(1.1, 2.2).toFloat() else 0f,
            combDepth = if (tomUseComb && targetGenre != AdditiveDrumGenre.SYNTH_ORGAN_BASS) random.nextDouble(0.28, 0.45).toFloat() else 0f,
            pitchSweepSemi = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL)) random.nextDouble(14.0, 22.0).toFloat() else random.nextDouble(9.0, 15.0).toFloat(),
            pitchDecayMs = random.nextDouble(26.0, 42.0).toFloat(),
            noiseMix = random.nextDouble(0.04, 0.09).toFloat(),
            noiseDecayMs = if (shortNoiseTail) 9f else 18f,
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
                AdditiveDrumGenre.AMBIENT_SHIMMER -> random.nextDouble(340.0, 580.0).toFloat()
                AdditiveDrumGenre.KOTO_PLUCK_SPEC -> random.nextDouble(85.0, 185.0).toFloat()
                else -> random.nextDouble(140.0, 290.0).toFloat()
            },
            spectralMode = mainMode,
            partialCount = random.nextInt(14, 22),
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG -> random.nextDouble(0.28, 0.72).toFloat()
                AdditiveDrumGenre.GAMELAN_BRONZE -> random.nextDouble(0.14, 0.28).toFloat()
                AdditiveDrumGenre.CHURCH_CARILLON -> random.nextDouble(0.0, 0.06).toFloat()
                else -> random.nextDouble(0.0, 0.26).toFloat()
            },
            oddEvenBalance = if (targetGenre == AdditiveDrumGenre.WOOD_MALLET_SPEC) -0.75f else 0.0f,
            spectralTilt = random.nextDouble(0.62, 0.88).toFloat(),
            highPartialDecayExp = if (targetGenre == AdditiveDrumGenre.AMBIENT_SHIMMER) 0.65f else random.nextDouble(1.05, 1.75).toFloat(),
            formantCenter = random.nextDouble(3.0, 9.5).toFloat(),
            formantDepth = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.KAWAI_K5000 -> random.nextDouble(0.68, 0.88).toFloat()
                AdditiveDrumGenre.KOTO_PLUCK_SPEC -> random.nextDouble(0.62, 0.82).toFloat()
                AdditiveDrumGenre.CRYSTAL_GLASS -> 0.48f
                else -> random.nextDouble(0.20, 0.42).toFloat()
            },
            formantSweep = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> -2.8f
                AdditiveDrumGenre.KAWAI_K5000 -> -2.2f
                AdditiveDrumGenre.SYNTH_ORGAN_BASS -> 2.2f
                AdditiveDrumGenre.KOTO_PLUCK_SPEC -> -2.4f
                else -> 0f
            },
            combRate = if (mainMode == AdditiveSpectralMode.COMB_PHASER) random.nextDouble(3.0, 6.2).toFloat() else random.nextDouble(0.8, 1.8).toFloat(),
            combDepth = if (mainMode == AdditiveSpectralMode.COMB_PHASER || targetGenre in setOf(AdditiveDrumGenre.AMBIENT_SHIMMER)) random.nextDouble(0.48, 0.72).toFloat() else random.nextDouble(0.18, 0.36).toFloat(),
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL -> random.nextDouble(16.0, 26.0).toFloat()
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
            attackMs = if (targetGenre in setOf(AdditiveDrumGenre.AMBIENT_SHIMMER)) random.nextDouble(3.5, 9.0).toFloat() else 0.5f,
            transientPunch = random.nextDouble(0.16, 0.34).toFloat(),
            level = 0.86f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = when (targetGenre) {
                AdditiveDrumGenre.AMBIENT_SHIMMER -> 58f
                AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON -> 36f
                else -> 0f
            },
            phaseCoupling = when {
                mainMode == AdditiveSpectralMode.METALLIC_INHARMONIC -> 0.24f
                else -> 0f
            },
            malletHardness = genreMallet
        )
        pads.add(KitPad(10, "${targetGenre.shortLabel} Perc", ShortArray(0), muteGroup = 0, additivePatch = sigPerc))

        // Pad 12: Bronze Gong / Steel Clang / Drill Bell / Carillon / Crystal Bell (scale-locked)
        val bellTargetMidi = scale.octaveNote(subKickMidi, if (targetGenre in setOf(AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON)) 1 else 2)
        val gongBell = AdditiveDrumPatch(
            voice = if (targetGenre in setOf(AdditiveDrumGenre.METALLIC_GONG)) DrumVoice.CYMBAL else DrumVoice.COWBELL,
            fundamentalHz = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON, AdditiveDrumGenre.GAMELAN_BRONZE -> percussionScaleHz(bellTargetMidi + 7, subKickMidi, scale, 145f, 240f)
                else -> percussionScaleHz(bellTargetMidi + 14, subKickMidi, scale, 420f, 760f)
            },
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.CHURCH_CARILLON, AdditiveDrumGenre.GAMELAN_BRONZE -> random.nextDouble(480.0, 780.0).toFloat()
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> random.nextDouble(180.0, 340.0).toFloat()
                else -> random.nextDouble(220.0, 440.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS -> AdditiveSpectralMode.HARMONIC_ORGAN
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                else -> AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = random.nextInt(18, 24),
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.CHURCH_CARILLON -> random.nextDouble(0.0, 0.02).toFloat()
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS -> random.nextDouble(0.04, 0.14).toFloat()
                AdditiveDrumGenre.GAMELAN_BRONZE -> random.nextDouble(0.14, 0.28).toFloat()
                else -> random.nextDouble(0.18, 0.58).toFloat()
            },
            oddEvenBalance = if (targetGenre == AdditiveDrumGenre.WOOD_MALLET_SPEC) -0.78f else 0.0f,
            spectralTilt = random.nextDouble(0.72, 0.92).toFloat(),
            highPartialDecayExp = random.nextDouble(0.68, 1.05).toFloat(),
            spectralShiftHz = when (targetGenre) {
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.CHURCH_CARILLON -> 0f
                else -> random.nextDouble(20.0, 65.0).toFloat()
            },
            combRate = random.nextDouble(1.2, 2.4).toFloat(),
            combDepth = random.nextDouble(0.22, 0.42).toFloat(),
            noiseMix = 0.05f,
            noiseDecayMs = 20f,
            toneHz = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG -> random.nextDouble(6200.0, 8800.0).toFloat()
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> random.nextDouble(6800.0, 9800.0).toFloat()
                else -> random.nextDouble(11500.0, 15500.0).toFloat()
            },
            resonance = random.nextDouble(1.2, 2.0).toFloat(),
            drive = random.nextDouble(0.10, 0.22).toFloat(),
            driveCharacter = driveChar,
            attackMs = 0.8f,
            transientPunch = random.nextDouble(0.14, 0.30).toFloat(),
            level = 0.85f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON -> 82f
                AdditiveDrumGenre.GAMELAN_BRONZE -> 35f
                AdditiveDrumGenre.AMBIENT_SHIMMER -> 64f
                else -> 12f
            },
            phaseCoupling = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON, AdditiveDrumGenre.GAMELAN_BRONZE -> 0.44f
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
            AdditiveDrumGenre.GAMELAN_BRONZE -> "Gamelan Gong"
            AdditiveDrumGenre.KAWAI_K5000 -> "K5K Chime"
            AdditiveDrumGenre.WOOD_MALLET_SPEC -> "Marimba Bar"
            AdditiveDrumGenre.COMB_TECHNO -> "Comb Clang"
            AdditiveDrumGenre.CRYSTAL_GLASS -> "Crystal Bell"
            AdditiveDrumGenre.SYNTH_ORGAN_BASS -> "Organ Bell"
            AdditiveDrumGenre.CHURCH_CARILLON -> "Carillon Bell"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Temple Chime"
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
                    AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.KOTO_PLUCK_SPEC
                )
            ) VoiceArticulation.MUTED else VoiceArticulation.SLAP,
            seed = nextSeed()
        ).validated()
        val ghostSnareName = when (targetGenre) {
            AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.AMBIENT_SHIMMER -> "Glass Brush Ghst"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Bamboo Ghost"
            AdditiveDrumGenre.WOOD_MALLET_SPEC -> "Wood Ghost"
            AdditiveDrumGenre.COMB_TECHNO -> "Comb Ghost"
            AdditiveDrumGenre.KAWAI_K5000 -> "K5K Ghost"
            else -> "Spec Ghost Snr"
        }

        val partialShaker = AdditiveDrumPatch(
            voice = DrumVoice.SHAKER,
            fundamentalHz = random.nextDouble(860.0, 1780.0).toFloat(),
            decayMs = random.nextDouble(65.0, 138.0).toFloat(),
            spectralMode = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.COMB_TECHNO)) {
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
            AdditiveDrumGenre.LASER_SPECTRAL -> "Comb Cabasa"
            AdditiveDrumGenre.COMB_TECHNO -> "Comb Shaker"
            AdditiveDrumGenre.GAMELAN_BRONZE -> "Ceng Shaker"
            AdditiveDrumGenre.WOOD_MALLET_SPEC -> "Wood Shaker"
            AdditiveDrumGenre.METALLIC_GONG -> "Bronze Maraca"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Bamboo Shaker"
            else -> "Spec Shaker"
        }

        val secondPercTargetMidi = scale.fifthNote(scale.octaveNote(subKickMidi, 2))
        val secondPerc = AdditiveDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL ->
                    percussionScaleHz(secondPercTargetMidi + 5, subKickMidi, scale, 320f, 640f)
                AdditiveDrumGenre.DUB_CHORD_PARTIAL ->
                    percussionScaleHz(secondPercTargetMidi, subKickMidi, scale, 210f, 400f)
                else -> percussionScaleHz(secondPercTargetMidi, subKickMidi, scale, 260f, 540f)
            },
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL -> random.nextDouble(85.0, 170.0).toFloat()
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.METALLIC_GONG -> random.nextDouble(240.0, 460.0).toFloat()
                else -> random.nextDouble(125.0, 250.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.GAMELAN_BRONZE -> AdditiveSpectralMode.CLUSTER_STACK
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.KOTO_PLUCK_SPEC, AdditiveDrumGenre.KAWAI_K5000 -> AdditiveSpectralMode.FORMANT_RESONANT
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.COMB_TECHNO -> AdditiveSpectralMode.COMB_PHASER
                AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.CRYSTAL_GLASS -> AdditiveSpectralMode.HARMONIC_ORGAN
                else -> AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = random.nextInt(12, 18),
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.KOTO_PLUCK_SPEC -> 0.16f
                AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.CRYSTAL_GLASS -> 0.04f
                else -> random.nextDouble(0.20, 0.44).toFloat()
            },
            oddEvenBalance = when (targetGenre) {
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> -0.7f
                AdditiveDrumGenre.SYNTH_ORGAN_BASS -> 0.30f
                else -> random.nextDouble(-0.25, 0.25).toFloat()
            },
            spectralTilt = random.nextDouble(0.58, 0.80).toFloat(),
            highPartialDecayExp = random.nextDouble(1.15, 1.85).toFloat(),
            formantCenter = random.nextDouble(3.4, 5.8).toFloat(),
            formantDepth = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.KAWAI_K5000)) random.nextDouble(0.54, 0.78).toFloat() else random.nextDouble(0.20, 0.40).toFloat(),
            formantSweep = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 3.2f else 0f,
            combRate = random.nextDouble(2.2, 4.2).toFloat(),
            combDepth = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.COMB_TECHNO, AdditiveDrumGenre.AMBIENT_SHIMMER)) random.nextDouble(0.38, 0.62).toFloat() else random.nextDouble(0.12, 0.28).toFloat(),
            spectralShiftHz = if (targetGenre == AdditiveDrumGenre.COMB_TECHNO) 55f else 0f,
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL -> 22f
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
                AdditiveDrumGenre.AMBIENT_SHIMMER -> 45f
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.CHURCH_CARILLON -> 24f
                else -> 0f
            },
            phaseCoupling = if (targetGenre == AdditiveDrumGenre.METALLIC_GONG) 0.26f else if (targetGenre in setOf(AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS)) 0f else 0.10f,
            malletHardness = genreMallet
        ).validated()
        val secondPercName = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL -> "Laser Zap"
            AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON -> "Bronze Bowl"
            AdditiveDrumGenre.GAMELAN_BRONZE -> "Saron Bar"
            AdditiveDrumGenre.KAWAI_K5000 -> "K5K Formant"
            AdditiveDrumGenre.WOOD_MALLET_SPEC -> "Vibe Hit"
            AdditiveDrumGenre.COMB_TECHNO -> "Comb Perc"
            AdditiveDrumGenre.DUB_CHORD_PARTIAL -> "Dub Formant"
            AdditiveDrumGenre.SYNTH_ORGAN_BASS -> "Organ Clave"
            AdditiveDrumGenre.CRYSTAL_GLASS -> "Crystal Ping"
            AdditiveDrumGenre.AMBIENT_SHIMMER -> "Shmr Mallet"
            AdditiveDrumGenre.KOTO_PLUCK_SPEC -> "Koto Pluck"
            else -> "Spec Perc 2"
        }

        val isRide = targetGenre in setOf(
            AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.CRYSTAL_GLASS,
            AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.KAWAI_K5000,
            AdditiveDrumGenre.SYNTH_ORGAN_BASS
        )
        val cymbal = AdditiveDrumPatch(
            voice = DrumVoice.CYMBAL,
            fundamentalHz = random.nextDouble(480.0, 860.0).toFloat(),
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.KAWAI_K5000 -> random.nextDouble(340.0, 540.0).toFloat()
                AdditiveDrumGenre.GAMELAN_BRONZE -> random.nextDouble(420.0, 680.0).toFloat()
                else -> if (isRide) random.nextDouble(400.0, 680.0).toFloat() else random.nextDouble(260.0, 480.0).toFloat()
            },
            spectralMode = if (targetGenre in setOf(AdditiveDrumGenre.AMBIENT_SHIMMER)) {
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
            spectralShiftHz = random.nextDouble(65.0, 125.0).toFloat(),
            noiseMix = random.nextDouble(0.24, 0.40).toFloat(),
            noiseDecayMs = random.nextDouble(210.0, 420.0).toFloat(),
            noiseHpHz = random.nextDouble(4600.0, 6800.0).toFloat(),
            toneHz = when (targetGenre) {
                AdditiveDrumGenre.KAWAI_K5000 -> random.nextDouble(7800.0, 10800.0).toFloat()
                AdditiveDrumGenre.SYNTH_ORGAN_BASS -> random.nextDouble(8200.0, 11400.0).toFloat()
                else -> random.nextDouble(10800.0, 14200.0).toFloat()
            },
            resonance = random.nextDouble(1.15, 1.75).toFloat(),
            drive = random.nextDouble(0.08, 0.18).toFloat(),
            driveCharacter = kickDriveChar,
            attackMs = if (targetGenre in setOf(AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.GAMELAN_BRONZE)) 8.0f else 0.8f,
            transientPunch = 0.16f,
            level = 0.84f,
            vintageMode = vintage,
            articulation = if (isRide && random.nextBoolean()) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
            seed = nextSeed(),
            partialBloomMs = if (isRide) 24f else random.nextDouble(32.0, 62.0).toFloat(),
            phaseCoupling = if (targetGenre == AdditiveDrumGenre.GAMELAN_BRONZE) 0.48f else 0.34f,
            malletHardness = random.nextDouble(0.64, 0.88).toFloat()
        ).validated()
        val cymbalName = when {
            targetGenre in setOf(AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.CHURCH_CARILLON) -> "Bronze Crash"
            targetGenre == AdditiveDrumGenre.GAMELAN_BRONZE -> "Ceng-Ceng"
            targetGenre == AdditiveDrumGenre.KAWAI_K5000 -> "K5K Ride"
            targetGenre == AdditiveDrumGenre.COMB_TECHNO -> "Comb Crash"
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
            pad.copy(additivePatch = pad.additivePatch!!.validated())
        }
        return renderBank(prepared, activePadIndices, checked)
    }

    private fun renderBank(pads: List<KitPad>, active: Set<Int>, checked: () -> Unit): List<KitPad> =
        renderPreparedBank(pads, active, checked) { pad ->
            AdditiveDrumSynth.render(pad.additivePatch!!, checkCancelled = checked)
        }
}
