package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/**
 * 16-pad physical-modeling kit & single-patch generator for `[MDL]` ([ModalDrumSynth]).
 */
internal object ModalKitGenerator {
    fun randomPatch(
        voice: DrumVoice,
        genre: ModalDrumGenre = ModalDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default
    ): ModalDrumPatch {
        val targetGenre = ModalDrumSynth.resolveGenre(genre, random)
        val kit = generateRandomModalKit(
            genre = targetGenre,
            rootNote = rootNote,
            scale = scale,
            random = random,
            activePadIndices = emptySet()
        )
        val matching = kit.mapNotNull { it.modalPatch }.filter { it.voice == voice }
        if (matching.isNotEmpty()) return matching[random.nextInt(matching.size)]
        if (targetGenre == ModalDrumGenre.BELE || targetGenre == ModalDrumGenre.GWO_KA) {
            return randomPatch(voice, ModalDrumGenre.DANCEHALL_90S, rootNote, scale, random)
        }
        return kit.first().modalPatch!!.copy(voice = voice).validated()
    }

    /**
     * Generates a 16-pad physical modeling & world drum/percussion kit tailored to [genre], [rootNote], and [scale].
     */
    fun generateRandomModalKit(
        genre: ModalDrumGenre = ModalDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = modalCancellation(checkCancelled)
        checked()
        val targetGenre = ModalDrumSynth.resolveGenre(genre, random)
        if (targetGenre in setOf(ModalDrumGenre.BELE, ModalDrumGenre.GWO_KA, ModalDrumGenre.SHATTA)) {
            return CaribbeanModalProfiles.patches(targetGenre, random, rootNote).mapIndexed { index, (name, raw) ->
                checked()
                val patch = raw.validated()
                val mg = if (patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT) ChokeGroups.HATS else 0
                KitPad(index, name, if (index in activePadIndices) ModalDrumSynth.render(patch, checkCancelled = checked) else ShortArray(0), muteGroup = mg, modalPatch = patch)
            }
        }
        val pads = ArrayList<KitPad>(16)

        val vintage = when (targetGenre) {
            ModalDrumGenre.DANCEHALL_90S, ModalDrumGenre.BOOM_BAP -> VintageMode.VINTAGE_12BIT
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> if (random.nextInt(4) == 0) VintageMode.LOFI_8BIT else VintageMode.CLEAN_16BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (targetGenre) {
            ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS -> DriveCharacter.WAVEFOLD
            ModalDrumGenre.BAILE_ATABAQUE, ModalDrumGenre.JAPANESE_TAIKO, ModalDrumGenre.LATIN_TIMBALES, ModalDrumGenre.TRAP -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }
        val kickDriveChar = if (driveChar == DriveCharacter.WAVEFOLD) DriveCharacter.TUBE_ASYMMETRIC else driveChar
        val kickVintage = if (vintage == VintageMode.LOFI_8BIT) VintageMode.CLEAN_16BIT else vintage

        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFF).toInt()
        fun <T> pick(vararg items: T): T = items[random.nextInt(items.size)]

        // Pad 01: Key-Locked Modal Acoustic Kick (multi-archetype mallet, strike radius & damping)
        val subKickMidi = MusicalScale.subKickMidiNote(36 + Math.floorMod(rootNote, 12))
        val subKickBaseHz = Sub808Synth.noteToHz(subKickMidi).toFloat()
        val kick1 = ModalDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = subKickBaseHz,
            decayMs = when (targetGenre) {
                ModalDrumGenre.JAPANESE_TAIKO, ModalDrumGenre.CELTIC_BODHRAN -> random.nextDouble(270.0, 460.0).toFloat()
                ModalDrumGenre.TRAP -> random.nextDouble(185.0, 340.0).toFloat()
                ModalDrumGenre.BOOM_BAP -> random.nextDouble(145.0, 235.0).toFloat()
                ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> random.nextDouble(125.0, 195.0).toFloat()
                ModalDrumGenre.MINIMAL_GLITCH_PHYS -> random.nextDouble(95.0, 165.0).toFloat()
                ModalDrumGenre.CRYSTAL_GLASS_BOW -> random.nextDouble(220.0, 360.0).toFloat()
                else -> random.nextDouble(155.0, 275.0).toFloat()
            },
            geometry = when (targetGenre) {
                ModalDrumGenre.AMAPIANO_LOG -> ModalGeometry.TUBE_HOLLOW
                ModalDrumGenre.MINIMAL_GLITCH_PHYS -> pick(ModalGeometry.TUBE_HOLLOW, ModalGeometry.MEMBRANE_CIRCULAR)
                else -> ModalGeometry.MEMBRANE_CIRCULAR
            },
            exciter = ModalExciter.MALLET_IMPULSE,
            resonanceQ = if (targetGenre == ModalDrumGenre.ACOUSTIC_JAZZ_KIT) random.nextDouble(32.0, 46.0).toFloat() else random.nextDouble(16.0, 34.0).toFloat(),
            damping = when (targetGenre) {
                ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> random.nextDouble(0.28, 0.44).toFloat()
                ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.BOOM_BAP, ModalDrumGenre.DUB_ROOTS -> random.nextDouble(0.68, 0.88).toFloat()
                ModalDrumGenre.TRAP -> random.nextDouble(0.64, 0.84).toFloat()
                else -> random.nextDouble(0.56, 0.84).toFloat()
            },
            malletHardness = when (targetGenre) {
                ModalDrumGenre.JAPANESE_TAIKO -> random.nextDouble(0.72, 0.92).toFloat()
                ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT, ModalDrumGenre.CRYSTAL_GLASS_BOW, ModalDrumGenre.CELTIC_BODHRAN -> random.nextDouble(0.18, 0.38).toFloat()
                ModalDrumGenre.BOOM_BAP -> random.nextDouble(0.24, 0.46).toFloat()
                ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS, ModalDrumGenre.TRAP -> random.nextDouble(0.42, 0.70).toFloat()
                else -> random.nextDouble(0.26, 0.58).toFloat()
            },
            pitchBendSemi = if (targetGenre == ModalDrumGenre.TRAP) random.nextDouble(14.0, 24.0).toFloat() else random.nextDouble(8.0, 20.0).toFloat(),
            pitchBendMs = if (targetGenre == ModalDrumGenre.TRAP) random.nextDouble(14.0, 26.0).toFloat() else random.nextDouble(16.0, 36.0).toFloat(),
            strikePosition = random.nextDouble(0.32, 0.49).toFloat(),
            stiffness = random.nextDouble(0.004, 0.020).toFloat(),
            shellRoomMix = when (targetGenre) {
                ModalDrumGenre.ACOUSTIC_JAZZ_KIT, ModalDrumGenre.JAPANESE_TAIKO -> random.nextDouble(0.28, 0.42).toFloat()
                else -> random.nextDouble(0.04, 0.14).toFloat()
            },
            waveguideMix = when (targetGenre) {
                ModalDrumGenre.DUB_ROOTS -> random.nextDouble(0.20, 0.34).toFloat()
                ModalDrumGenre.CELTIC_BODHRAN -> random.nextDouble(0.04, 0.10).toFloat()
                else -> 0f
            },
            waveguideFeedback = if (targetGenre == ModalDrumGenre.DUB_ROOTS) 0.90f else 0.85f,
            waveguideDamp = 0.78f,
            toneHz = if (targetGenre in setOf(ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT, ModalDrumGenre.BOOM_BAP)) random.nextDouble(1100.0, 2050.0).toFloat() else random.nextDouble(1450.0, 2600.0).toFloat(),
            drive = random.nextDouble(0.10, 0.28).toFloat(),
            driveCharacter = kickDriveChar,
            transientPunch = if (targetGenre in setOf(ModalDrumGenre.TRAP, ModalDrumGenre.BOOM_BAP)) random.nextDouble(0.28, 0.52).toFloat() else random.nextDouble(0.22, 0.44).toFloat(),
            vintageMode = kickVintage,
            seed = nextSeed()
        ).validated()
        val kick1Label = when (targetGenre) {
            ModalDrumGenre.JAPANESE_TAIKO -> "Taiko ${Sub808Synth.noteName(subKickMidi)}"
            ModalDrumGenre.CELTIC_BODHRAN -> "Bodhran ${Sub808Synth.noteName(subKickMidi)}"
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "JazzBd ${Sub808Synth.noteName(subKickMidi)}"
            ModalDrumGenre.BOOM_BAP -> "BoomBd ${Sub808Synth.noteName(subKickMidi)}"
            ModalDrumGenre.TRAP -> "TrapBd ${Sub808Synth.noteName(subKickMidi)}"
            else -> "MdlKick ${Sub808Synth.noteName(subKickMidi)}"
        }
        pads.add(KitPad(0, kick1Label, ShortArray(0), muteGroup = 0, modalPatch = kick1))

        // Pad 02: Modal Resonant / Dub / Bodhran Kick (scale-locked sub fundamental)
        val kick2 = ModalDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = percussionScaleHz(subKickMidi, subKickMidi, scale, 40f, 65f),
            decayMs = when (targetGenre) {
                ModalDrumGenre.CELTIC_BODHRAN -> random.nextDouble(260.0, 440.0).toFloat()
                ModalDrumGenre.TRAP -> random.nextDouble(280.0, 460.0).toFloat()
                ModalDrumGenre.BOOM_BAP -> random.nextDouble(185.0, 310.0).toFloat()
                else -> random.nextDouble(210.0, 400.0).toFloat()
            },
            geometry = if (targetGenre in setOf(ModalDrumGenre.BOOM_BAP, ModalDrumGenre.TRAP)) ModalGeometry.MEMBRANE_CIRCULAR else pick(ModalGeometry.MEMBRANE_CIRCULAR, ModalGeometry.TUBE_HOLLOW),
            exciter = ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(20.0, 40.0).toFloat(),
            damping = random.nextDouble(0.54, 0.82).toFloat(),
            malletHardness = if (targetGenre == ModalDrumGenre.CELTIC_BODHRAN) random.nextDouble(0.18, 0.38).toFloat() else random.nextDouble(0.24, 0.56).toFloat(),
            pitchBendSemi = if (targetGenre == ModalDrumGenre.CELTIC_BODHRAN) random.nextDouble(4.0, 9.0).toFloat() else random.nextDouble(6.0, 15.0).toFloat(),
            pitchBendMs = random.nextDouble(22.0, 48.0).toFloat(),
            pitchBendUp = targetGenre == ModalDrumGenre.CELTIC_BODHRAN && random.nextBoolean(),
            strikePosition = random.nextDouble(0.30, 0.48).toFloat(),
            stiffness = random.nextDouble(0.005, 0.022).toFloat(),
            shellRoomMix = random.nextDouble(0.05, 0.14).toFloat(),
            waveguideMix = if (targetGenre in setOf(ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.CELTIC_BODHRAN)) random.nextDouble(0.05, 0.12).toFloat() else 0f,
            waveguideDamp = 0.80f,
            waveguideFeedback = random.nextDouble(0.78, 0.86).toFloat(),
            toneHz = random.nextDouble(1200.0, 2400.0).toFloat(),
            drive = random.nextDouble(0.10, 0.28).toFloat(),
            driveCharacter = kickDriveChar,
            vintageMode = kickVintage,
            seed = nextSeed()
        ).validated()
        val kick2Label = when (targetGenre) {
            ModalDrumGenre.CELTIC_BODHRAN -> "Tipper Kick"
            ModalDrumGenre.BOOM_BAP -> "Dusty Sub"
            ModalDrumGenre.TRAP -> "808 Sub Kick"
            else -> "Reso Dub Kick"
        }
        pads.add(KitPad(1, kick2Label, ShortArray(0), muteGroup = 0, modalPatch = kick2))

        // Pad 03: Genre-Differentiated Modal Snare (multi-archetype)
        val snareArche = random.nextInt(3)
        val snare = when (targetGenre) {
            ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT, ModalDrumGenre.BOOM_BAP -> ModalDrumPatch(
                voice = DrumVoice.SNARE,
                fundamentalHz = if (targetGenre == ModalDrumGenre.BOOM_BAP) random.nextDouble(160.0, 215.0).toFloat() else random.nextDouble(150.0, 205.0).toFloat(),
                decayMs = if (targetGenre == ModalDrumGenre.BOOM_BAP) random.nextDouble(95.0, 160.0).toFloat() else random.nextDouble(98.0, 175.0).toFloat(),
                geometry = ModalGeometry.MEMBRANE_CIRCULAR,
                exciter = ModalExciter.MALLET_IMPULSE,
                resonanceQ = if (targetGenre == ModalDrumGenre.ACOUSTIC_JAZZ_KIT) random.nextDouble(20.0, 34.0).toFloat() else random.nextDouble(15.0, 28.0).toFloat(),
                damping = if (targetGenre == ModalDrumGenre.ACOUSTIC_JAZZ_KIT) random.nextDouble(0.38, 0.56).toFloat() else random.nextDouble(0.50, 0.72).toFloat(),
                malletHardness = if (targetGenre in setOf(ModalDrumGenre.ACOUSTIC_JAZZ_KIT, ModalDrumGenre.BOOM_BAP)) random.nextDouble(0.48, 0.74).toFloat() else random.nextDouble(0.32, 0.58).toFloat(),
                pitchBendSemi = random.nextDouble(3.5, 7.0).toFloat(),
                pitchBendMs = random.nextDouble(10.0, 19.0).toFloat(),
                wireMix = if (targetGenre in setOf(ModalDrumGenre.ACOUSTIC_JAZZ_KIT, ModalDrumGenre.BOOM_BAP)) random.nextDouble(0.36, 0.56).toFloat() else random.nextDouble(0.26, 0.44).toFloat(),
                wireDecayMs = random.nextDouble(85.0, 150.0).toFloat(),
                wireHpHz = random.nextDouble(1350.0, 2200.0).toFloat(),
                strikePosition = random.nextDouble(0.26, 0.44).toFloat(),
                shellRoomMix = random.nextDouble(0.12, 0.26).toFloat(),
                toneHz = if (targetGenre == ModalDrumGenre.BOOM_BAP) random.nextDouble(5800.0, 9400.0).toFloat() else random.nextDouble(5200.0, 8800.0).toFloat(),
                drive = random.nextDouble(0.16, 0.30).toFloat(),
                transientPunch = if (targetGenre == ModalDrumGenre.BOOM_BAP) random.nextDouble(0.24, 0.42).toFloat() else 0.20f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            ModalDrumGenre.TRAP -> ModalDrumPatch(
                voice = DrumVoice.SNARE,
                fundamentalHz = random.nextDouble(195.0, 255.0).toFloat(),
                decayMs = random.nextDouble(85.0, 140.0).toFloat(),
                geometry = ModalGeometry.MEMBRANE_CIRCULAR,
                exciter = ModalExciter.MALLET_IMPULSE,
                resonanceQ = random.nextDouble(16.0, 28.0).toFloat(),
                damping = random.nextDouble(0.44, 0.64).toFloat(),
                malletHardness = random.nextDouble(0.65, 0.88).toFloat(),
                pitchBendSemi = random.nextDouble(5.0, 9.0).toFloat(),
                pitchBendMs = random.nextDouble(9.0, 16.0).toFloat(),
                wireMix = random.nextDouble(0.42, 0.62).toFloat(),
                wireDecayMs = random.nextDouble(80.0, 135.0).toFloat(),
                wireHpHz = random.nextDouble(1750.0, 2600.0).toFloat(),
                strikePosition = random.nextDouble(0.26, 0.42).toFloat(),
                shellRoomMix = random.nextDouble(0.06, 0.16).toFloat(),
                toneHz = random.nextDouble(8200.0, 12400.0).toFloat(),
                drive = random.nextDouble(0.18, 0.34).toFloat(),
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                transientPunch = random.nextDouble(0.30, 0.48).toFloat(),
                vintageMode = vintage,
                seed = nextSeed()
            )
            ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.DANCEHALL_90S, ModalDrumGenre.LATIN_TIMBALES -> ModalDrumPatch(
                voice = DrumVoice.SNARE,
                fundamentalHz = random.nextDouble(190.0, 265.0).toFloat(),
                decayMs = random.nextDouble(105.0, 180.0).toFloat(),
                geometry = if (snareArche == 2) ModalGeometry.TUBE_HOLLOW else ModalGeometry.MEMBRANE_CIRCULAR,
                exciter = ModalExciter.MALLET_IMPULSE,
                resonanceQ = random.nextDouble(18.0, 34.0).toFloat(),
                damping = random.nextDouble(0.38, 0.60).toFloat(),
                malletHardness = random.nextDouble(0.62, 0.88).toFloat(),
                pitchBendSemi = random.nextDouble(5.0, 9.5).toFloat(),
                pitchBendMs = random.nextDouble(12.0, 20.0).toFloat(),
                wireMix = random.nextDouble(0.36, 0.56).toFloat(),
                wireDecayMs = random.nextDouble(95.0, 165.0).toFloat(),
                wireHpHz = random.nextDouble(1600.0, 2500.0).toFloat(),
                strikePosition = random.nextDouble(0.24, 0.40).toFloat(),
                stiffness = random.nextDouble(0.010, 0.032).toFloat(),
                shellRoomMix = random.nextDouble(0.10, 0.24).toFloat(),
                toneHz = random.nextDouble(7800.0, 12200.0).toFloat(),
                drive = random.nextDouble(0.16, 0.34).toFloat(),
                driveCharacter = kickDriveChar,
                transientPunch = random.nextDouble(0.26, 0.44).toFloat(),
                vintageMode = vintage,
                seed = nextSeed()
            )
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> ModalDrumPatch(
                voice = DrumVoice.SNARE,
                fundamentalHz = random.nextDouble(185.0, 265.0).toFloat(),
                decayMs = random.nextDouble(72.0, 130.0).toFloat(),
                geometry = pick(ModalGeometry.MEMBRANE_CIRCULAR, ModalGeometry.TUBE_HOLLOW, ModalGeometry.BAR_MARIMBA),
                exciter = if (random.nextInt(3) == 0) ModalExciter.PLUCK_WAVEGUIDE else ModalExciter.MALLET_IMPULSE,
                waveguideMix = random.nextDouble(0.12, 0.26).toFloat(),
                waveguideFeedback = random.nextDouble(0.78, 0.87).toFloat(),
                resonanceQ = random.nextDouble(18.0, 34.0).toFloat(),
                damping = random.nextDouble(0.42, 0.66).toFloat(),
                malletHardness = random.nextDouble(0.65, 0.88).toFloat(),
                wireMix = random.nextDouble(0.30, 0.50).toFloat(),
                wireDecayMs = random.nextDouble(55.0, 110.0).toFloat(),
                wireHpHz = random.nextDouble(1600.0, 2500.0).toFloat(),
                strikePosition = random.nextDouble(0.24, 0.42).toFloat(),
                toneHz = random.nextDouble(7600.0, 12500.0).toFloat(),
                drive = random.nextDouble(0.16, 0.32).toFloat(),
                driveCharacter = kickDriveChar,
                vintageMode = kickVintage,
                seed = nextSeed()
            )
            else -> ModalDrumPatch(
                voice = DrumVoice.SNARE,
                fundamentalHz = random.nextDouble(160.0, 235.0).toFloat(),
                decayMs = random.nextDouble(95.0, 170.0).toFloat(),
                geometry = if (snareArche == 2) ModalGeometry.TUBE_HOLLOW else ModalGeometry.MEMBRANE_CIRCULAR,
                exciter = ModalExciter.MALLET_IMPULSE,
                resonanceQ = random.nextDouble(14.0, 26.0).toFloat(),
                damping = random.nextDouble(0.48, 0.72).toFloat(),
                malletHardness = random.nextDouble(0.52, 0.86).toFloat(),
                pitchBendSemi = random.nextDouble(4.0, 9.0).toFloat(),
                pitchBendMs = random.nextDouble(11.0, 22.0).toFloat(),
                wireMix = random.nextDouble(0.36, 0.62).toFloat(),
                wireDecayMs = random.nextDouble(85.0, 160.0).toFloat(),
                wireHpHz = random.nextDouble(1350.0, 2350.0).toFloat(),
                strikePosition = random.nextDouble(0.24, 0.42).toFloat(),
                shellRoomMix = random.nextDouble(0.12, 0.28).toFloat(),
                toneHz = random.nextDouble(6800.0, 11800.0).toFloat(),
                drive = random.nextDouble(0.14, 0.32).toFloat(),
                driveCharacter = kickDriveChar,
                transientPunch = random.nextDouble(0.20, 0.38).toFloat(),
                vintageMode = vintage,
                seed = nextSeed()
            )
        }.validated()
        val snareLabel = when (targetGenre) {
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Brush Snare"
            ModalDrumGenre.BOOM_BAP -> "BoomBap Snr"
            ModalDrumGenre.TRAP -> "Trap Snare"
            else -> "Modal Snare"
        }
        pads.add(KitPad(2, snareLabel, ShortArray(0), muteGroup = 0, modalPatch = snare))

        // Pad 04: Modal Brush / Hand Clap / Clack
        val clap = ModalDrumPatch(
            voice = DrumVoice.CLAP,
            fundamentalHz = random.nextDouble(260.0, 400.0).toFloat(),
            decayMs = random.nextDouble(95.0, 185.0).toFloat(),
            geometry = when {
                targetGenre in setOf(ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.MINIMAL_GLITCH_PHYS) -> ModalGeometry.PLATE_METAL
                targetGenre == ModalDrumGenre.CELTIC_BODHRAN -> ModalGeometry.BAR_MARIMBA
                else -> pick(ModalGeometry.BAR_MARIMBA, ModalGeometry.MEMBRANE_CIRCULAR)
            },
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = random.nextDouble(8.0, 18.0).toFloat(),
            damping = random.nextDouble(0.50, 0.76).toFloat(),
            malletHardness = random.nextDouble(0.52, 0.84).toFloat(),
            wireMix = if (targetGenre in setOf(ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT)) random.nextDouble(0.56, 0.74).toFloat() else random.nextDouble(0.52, 0.72).toFloat(),
            wireDecayMs = random.nextDouble(85.0, 165.0).toFloat(),
            wireHpHz = random.nextDouble(1100.0, 1850.0).toFloat(),
            shellRoomMix = random.nextDouble(0.10, 0.24).toFloat(),
            toneHz = random.nextDouble(6500.0, 11500.0).toFloat(),
            drive = random.nextDouble(0.12, 0.26).toFloat(),
            driveCharacter = kickDriveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val clapLabel = when (targetGenre) {
            ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Brush Clap"
            ModalDrumGenre.CELTIC_BODHRAN -> "Bone Clack"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Glass Slap"
            ModalDrumGenre.LATIN_TIMBALES -> "Palmas Clap"
            ModalDrumGenre.BOOM_BAP -> "Dusty Clap"
            ModalDrumGenre.TRAP -> "Trap Clap"
            else -> "Modal Clap"
        }
        pads.add(KitPad(3, clapLabel, ShortArray(0), muteGroup = 0, modalPatch = clap))

        // Pad 05: Modal Closed Hat / Shaker (Mute Group 1)
        val isWoodShaker = targetGenre in setOf(
            ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.AFRO_TALKING, ModalDrumGenre.DUB_ROOTS,
            ModalDrumGenre.LATIN_TIMBALES, ModalDrumGenre.CELTIC_BODHRAN
        )
        val hatClosed = ModalDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            fundamentalHz = if (isWoodShaker) random.nextDouble(580.0, 920.0).toFloat() else random.nextDouble(410.0, 720.0).toFloat(),
            decayMs = if (targetGenre == ModalDrumGenre.MINIMAL_GLITCH_PHYS) random.nextDouble(24.0, 48.0).toFloat() else random.nextDouble(40.0, 72.0).toFloat(),
            geometry = if (isWoodShaker) ModalGeometry.BAR_MARIMBA else pick(ModalGeometry.PLATE_METAL, ModalGeometry.BELL_BRONZE),
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = random.nextDouble(22.0, 50.0).toFloat(),
            damping = if (isWoodShaker) random.nextDouble(0.38, 0.56).toFloat() else random.nextDouble(0.20, 0.36).toFloat(),
            malletHardness = random.nextDouble(0.60, 0.90).toFloat(),
            wireMix = if (isWoodShaker) random.nextDouble(0.56, 0.74).toFloat() else random.nextDouble(0.56, 0.74).toFloat(),
            wireDecayMs = random.nextDouble(38.0, 58.0).toFloat(),
            wireHpHz = if (isWoodShaker) 5400f else 6200f,
            toneHz = if (targetGenre == ModalDrumGenre.ACOUSTIC_JAZZ_KIT) random.nextDouble(9800.0, 14000.0).toFloat() else random.nextDouble(12500.0, 17400.0).toFloat(),
            drive = random.nextDouble(0.08, 0.22).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(4, if (isWoodShaker) "Seed Cl Hat" else "Plate Cl Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, modalPatch = hatClosed))

        // Pad 06: Modal Pedal Hat (Mute Group 1) - Foot-clamped chick articulation
        val hatPedal = hatClosed.copy(
            articulation = VoiceArticulation.PEDAL,
            decayMs = random.nextDouble(52.0, 92.0).toFloat(),
            wireDecayMs = random.nextDouble(48.0, 82.0).toFloat(),
            pitchBendSemi = -5f,
            pitchBendMs = 20f,
            damping = (hatClosed.damping + 0.18f).coerceAtMost(0.85f),
            attackMs = random.nextDouble(2.2, 4.2).toFloat(),
            toneHz = (hatClosed.toneHz * 0.78f).coerceIn(6800f, 13000f),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(5, if (isWoodShaker) "Seed Pd Hat" else "Plate Pd Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, modalPatch = hatPedal))

        // Pad 07: Modal Open Hat / Ride (Mute Group 1)
        val hatOpen = hatClosed.copy(
            voice = DrumVoice.OPEN_HAT,
            decayMs = random.nextDouble(235.0, 440.0).toFloat(),
            wireMix = (hatClosed.wireMix * 0.78f).coerceIn(0.18f, 0.36f),
            wireDecayMs = random.nextDouble(190.0, 280.0).toFloat(),
            resonanceQ = random.nextDouble(34.0, 68.0).toFloat(),
            seed = nextSeed()
        ).validated()
        val openLabel = if (targetGenre in setOf(ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.ACOUSTIC_JAZZ_KIT)) "Modal Ride" else "Plate Op Hat"
        pads.add(KitPad(6, openLabel, ShortArray(0), muteGroup = ChokeGroups.HATS, modalPatch = hatOpen))

        // Pad 08: Sidestick / Rimshot / Clave (multi-archetype geometry & waveguide)
        val rimArche = random.nextInt(3)
        val rim = ModalDrumPatch(
            voice = DrumVoice.RIMSHOT,
            fundamentalHz = random.nextDouble(330.0, 560.0).toFloat(),
            decayMs = if (targetGenre == ModalDrumGenre.LATIN_TIMBALES) random.nextDouble(45.0, 85.0).toFloat() else random.nextDouble(52.0, 115.0).toFloat(),
            geometry = if (targetGenre in setOf(ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.DANCEHALL_90S, ModalDrumGenre.LATIN_TIMBALES, ModalDrumGenre.INDUSTRIAL_PIPE)) ModalGeometry.PLATE_METAL else ModalGeometry.BAR_MARIMBA,
            exciter = if (rimArche == 2) ModalExciter.PLUCK_WAVEGUIDE else ModalExciter.MALLET_IMPULSE,
            waveguideMix = if (rimArche == 2) random.nextDouble(0.20, 0.42).toFloat() else 0f,
            resonanceQ = random.nextDouble(26.0, 56.0).toFloat(),
            damping = random.nextDouble(0.32, 0.56).toFloat(),
            malletHardness = random.nextDouble(0.72, 0.96).toFloat(),
            pitchBendSemi = random.nextDouble(3.0, 8.0).toFloat(),
            pitchBendMs = random.nextDouble(8.0, 16.0).toFloat(),
            strikePosition = random.nextDouble(0.08, 0.22).toFloat(),
            stiffness = random.nextDouble(0.018, 0.055).toFloat(),
            shellRoomMix = random.nextDouble(0.10, 0.24).toFloat(),
            toneHz = random.nextDouble(7500.0, 12500.0).toFloat(),
            drive = random.nextDouble(0.12, 0.28).toFloat(),
            articulation = if (rimArche == 0) VoiceArticulation.SIDESTICK else VoiceArticulation.STANDARD,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val rimLabel = when (targetGenre) {
            ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.DANCEHALL_90S, ModalDrumGenre.LATIN_TIMBALES -> "Timbale Rim"
            ModalDrumGenre.CELTIC_BODHRAN -> "Bodhran Rim"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Glass Tap"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Micro Clack"
            else -> "Maple Rimshot"
        }
        pads.add(KitPad(7, rimLabel, ShortArray(0), muteGroup = 0, modalPatch = rim))

        // Pad 09: Conga / Bayan / Bongo / Bowed Low Perc (scale-tuned)
        val bayanMidi = scale.octaveNote(subKickMidi, 2)
        val conga = ModalDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = Sub808Synth.noteToHz(bayanMidi).toFloat(),
            decayMs = if (targetGenre == ModalDrumGenre.CRYSTAL_GLASS_BOW) random.nextDouble(280.0, 520.0).toFloat() else random.nextDouble(135.0, 240.0).toFloat(),
            geometry = when (targetGenre) {
                ModalDrumGenre.CRYSTAL_GLASS_BOW -> ModalGeometry.BAR_MARIMBA
                ModalDrumGenre.MINIMAL_GLITCH_PHYS -> pick(ModalGeometry.TUBE_HOLLOW, ModalGeometry.BELL_BRONZE)
                else -> ModalGeometry.MEMBRANE_CIRCULAR
            },
            exciter = if (targetGenre == ModalDrumGenre.CRYSTAL_GLASS_BOW) ModalExciter.BOW_FRICTION else ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(16.0, 32.0).toFloat(),
            damping = random.nextDouble(0.32, 0.60).toFloat(),
            malletHardness = random.nextDouble(0.38, 0.68).toFloat(),
            pitchBendSemi = random.nextDouble(2.5, 9.0).toFloat(),
            pitchBendMs = random.nextDouble(32.0, 65.0).toFloat(),
            strikePosition = random.nextDouble(0.18, 0.40).toFloat(),
            shellRoomMix = random.nextDouble(0.14, 0.30).toFloat(),
            toneHz = random.nextDouble(4400.0, 7600.0).toFloat(),
            drive = random.nextDouble(0.10, 0.24).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val congaLabel = when (targetGenre) {
            ModalDrumGenre.TABLA_INDIAN -> "Tabla Bayan"
            ModalDrumGenre.BAILE_ATABAQUE -> "Atabaque Low"
            ModalDrumGenre.AFRO_TALKING -> "Djembe Bass"
            ModalDrumGenre.LATIN_TIMBALES -> "Tumba Conga"
            ModalDrumGenre.CELTIC_BODHRAN -> "Frame Bass"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Bowed Glass Lo"
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Floor Brush"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Pluck Pipe"
            else -> "Modal Conga"
        }
        pads.add(KitPad(8, congaLabel, ShortArray(0), muteGroup = 0, modalPatch = conga))

        // Pad 10: Tabla / Talking Drum / Cuica / Bongo Macho (Expressive Pitch-Bend, scale-5th tuned)
        val isSqueezeUp = targetGenre in setOf(ModalDrumGenre.AFRO_TALKING, ModalDrumGenre.BAILE_ATABAQUE, ModalDrumGenre.TABLA_INDIAN, ModalDrumGenre.CELTIC_BODHRAN)
        val dayanMidi = scale.fifthNote(scale.octaveNote(subKickMidi, 2))
        val talkingDrum = ModalDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = Sub808Synth.noteToHz(dayanMidi).toFloat(),
            decayMs = random.nextDouble(150.0, 260.0).toFloat(),
            geometry = if (targetGenre == ModalDrumGenre.CRYSTAL_GLASS_BOW) ModalGeometry.BELL_BRONZE else ModalGeometry.MEMBRANE_CIRCULAR,
            exciter = if (targetGenre in setOf(ModalDrumGenre.BAILE_ATABAQUE, ModalDrumGenre.CRYSTAL_GLASS_BOW)) ModalExciter.BOW_FRICTION else ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(18.0, 36.0).toFloat(),
            damping = random.nextDouble(0.26, 0.48).toFloat(),
            malletHardness = random.nextDouble(0.45, 0.78).toFloat(),
            pitchBendSemi = random.nextDouble(6.0, 15.0).toFloat(),
            pitchBendMs = random.nextDouble(68.0, 165.0).toFloat(),
            pitchBendUp = isSqueezeUp,
            strikePosition = random.nextDouble(0.22, 0.42).toFloat(),
            shellRoomMix = random.nextDouble(0.14, 0.28).toFloat(),
            toneHz = random.nextDouble(5200.0, 8800.0).toFloat(),
            drive = random.nextDouble(0.12, 0.26).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val talkLabel = when (targetGenre) {
            ModalDrumGenre.TABLA_INDIAN -> "Tabla Dayan"
            ModalDrumGenre.AFRO_TALKING -> "Talking Drum"
            ModalDrumGenre.BAILE_ATABAQUE -> "Cuica Bend"
            ModalDrumGenre.LATIN_TIMBALES -> "Bongo Macho"
            ModalDrumGenre.CELTIC_BODHRAN -> "Bodhran Bend"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Bowed Glass Hi"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Bend Waveguide"
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Rack Tom Jazz"
            else -> "Bend Conga"
        }
        pads.add(KitPad(9, talkLabel, ShortArray(0), muteGroup = 0, modalPatch = talkingDrum))

        // Pad 11: Hollow Woodblock / Log Drum / Clave / Hyoshigi (scale-locked)
        val woodLogTargetMidi = scale.octaveNote(subKickMidi, if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) 1 else 3)
        val isPluckLog = targetGenre in setOf(ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS) || random.nextInt(4) == 0
        val woodLog = ModalDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = percussionScaleHz(
                woodLogTargetMidi, subKickMidi, scale,
                if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) 95f else 360f,
                if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) 180f else 660f
            ),
            decayMs = when {
                targetGenre in setOf(ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.CRYSTAL_GLASS_BOW) -> random.nextDouble(230.0, 440.0).toFloat()
                targetGenre == ModalDrumGenre.JAPANESE_TAIKO -> random.nextDouble(45.0, 85.0).toFloat()
                else -> random.nextDouble(115.0, 210.0).toFloat()
            },
            geometry = when {
                targetGenre in setOf(ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.AFRO_TALKING, ModalDrumGenre.MINIMAL_GLITCH_PHYS) -> ModalGeometry.TUBE_HOLLOW
                targetGenre == ModalDrumGenre.CARIBBEAN_STEEL -> ModalGeometry.PLATE_METAL
                else -> ModalGeometry.BAR_MARIMBA
            },
            exciter = ModalExciter.MALLET_IMPULSE,
            waveguideMix = if (isPluckLog) random.nextDouble(0.28, 0.46).toFloat() else 0f,
            waveguideFeedback = random.nextDouble(0.88, 0.945).toFloat(),
            waveguideDamp = random.nextDouble(0.18, 0.42).toFloat(),
            resonanceQ = if (targetGenre == ModalDrumGenre.JAPANESE_TAIKO) random.nextDouble(70.0, 105.0).toFloat() else random.nextDouble(30.0, 68.0).toFloat(),
            damping = random.nextDouble(0.30, 0.54).toFloat(),
            malletHardness = random.nextDouble(0.62, 0.92).toFloat(),
            pitchBendSemi = if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) random.nextDouble(5.0, 9.0).toFloat() else 0f,
            pitchBendMs = 24f,
            strikePosition = random.nextDouble(0.15, 0.42).toFloat(),
            toneHz = random.nextDouble(5200.0, 9200.0).toFloat(),
            drive = random.nextDouble(0.14, 0.30).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val woodLabel = when (targetGenre) {
            ModalDrumGenre.AMAPIANO_LOG -> "Log Drum"
            ModalDrumGenre.JAPANESE_TAIKO -> "Hyoshigi"
            ModalDrumGenre.LATIN_TIMBALES -> "Rosewood Clave"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Glass Marimba"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Pluck Ping"
            ModalDrumGenre.CELTIC_BODHRAN -> "Boxwood Clack"
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Jazz Woodblock"
            else -> "Modal Wood"
        }
        pads.add(KitPad(10, woodLabel, ShortArray(0), muteGroup = 0, modalPatch = woodLog))

        // Pad 12: Bronze Gong / Bell / Anvil Pipe / Agogo / Temple Chime
        val isIndustrialPipe = targetGenre in setOf(ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS)
        val metalBell = ModalDrumPatch(
            voice = DrumVoice.COWBELL,
            fundamentalHz = when (targetGenre) {
                ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.CRYSTAL_GLASS_BOW -> random.nextDouble(240.0, 440.0).toFloat()
                ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS -> random.nextDouble(310.0, 580.0).toFloat()
                else -> random.nextDouble(460.0, 760.0).toFloat()
            },
            decayMs = if (targetGenre in setOf(ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.CRYSTAL_GLASS_BOW)) random.nextDouble(420.0, 780.0).toFloat() else random.nextDouble(160.0, 340.0).toFloat(),
            geometry = if (isIndustrialPipe || targetGenre == ModalDrumGenre.CARIBBEAN_STEEL) ModalGeometry.PLATE_METAL else ModalGeometry.BELL_BRONZE,
            exciter = if ((targetGenre in setOf(ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.CRYSTAL_GLASS_BOW)) && random.nextBoolean()) ModalExciter.BOW_FRICTION else ModalExciter.MALLET_IMPULSE,
            resonanceQ = when (targetGenre) {
                ModalDrumGenre.GAMELAN_BRONZE -> random.nextDouble(75.0, 115.0).toFloat()
                ModalDrumGenre.CARIBBEAN_STEEL -> random.nextDouble(56.0, 88.0).toFloat()
                else -> random.nextDouble(42.0, 98.0).toFloat()
            },
            damping = when (targetGenre) {
                ModalDrumGenre.GAMELAN_BRONZE -> random.nextDouble(0.08, 0.20).toFloat()
                ModalDrumGenre.CARIBBEAN_STEEL -> random.nextDouble(0.16, 0.28).toFloat()
                else -> random.nextDouble(0.14, 0.34).toFloat()
            },
            malletHardness = if (targetGenre == ModalDrumGenre.CARIBBEAN_STEEL) random.nextDouble(0.35, 0.55).toFloat() else random.nextDouble(0.68, 0.94).toFloat(),
            waveguideMix = if (isIndustrialPipe) random.nextDouble(0.32, 0.52).toFloat() else 0f,
            waveguideFeedback = 0.975f,
            strikePosition = random.nextDouble(0.14, 0.32).toFloat(),
            stiffness = if (isIndustrialPipe || targetGenre == ModalDrumGenre.CARIBBEAN_STEEL) random.nextDouble(0.028, 0.065).toFloat() else random.nextDouble(0.008, 0.022).toFloat(),
            shellRoomMix = random.nextDouble(0.18, 0.34).toFloat(),
            toneHz = random.nextDouble(9500.0, 14500.0).toFloat(),
            drive = if (isIndustrialPipe) random.nextDouble(0.26, 0.44).toFloat() else random.nextDouble(0.10, 0.24).toFloat(),
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val bellLabel = when (targetGenre) {
            ModalDrumGenre.GAMELAN_BRONZE -> "Bronze Gong"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Anvil Pipe"
            ModalDrumGenre.BAILE_ATABAQUE, ModalDrumGenre.LATIN_TIMBALES -> "Agogo Bell"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Temple Chime"
            ModalDrumGenre.CELTIC_BODHRAN -> "Silver Spoons"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Micro Pipe"
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Ride Bell"
            else -> "Modal Bell"
        }
        pads.add(KitPad(11, bellLabel, ShortArray(0), muteGroup = 0, modalPatch = metalBell))

        // Pads 13..16: 4 Physical Modeling World Drum & Percussion Voices (Frame Ghost Snare, Caxixi/Ganza Shaker, Kendang/Timbale Tom, Bronze/Plate Cymbal)
        val ghostSnare = snare.copy(
            fundamentalHz = (snare.fundamentalHz * random.nextDouble(1.25, 1.50).toFloat()).coerceIn(210f, 355f),
            decayMs = random.nextDouble(55.0, 108.0).toFloat(),
            wireMix = (snare.wireMix * 1.05f).coerceIn(0.24f, 0.62f),
            wireDecayMs = random.nextDouble(50.0, 100.0).toFloat(),
            malletHardness = random.nextDouble(0.58, 0.84).toFloat(),
            strikePosition = random.nextDouble(0.10, 0.22).toFloat(),
            drive = (snare.drive * 0.75f).coerceIn(0f, 0.7f),
            articulation = if (targetGenre in setOf(
                    ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.JAPANESE_TAIKO, ModalDrumGenre.ACOUSTIC_JAZZ_KIT
                )
            ) VoiceArticulation.MUTED else VoiceArticulation.SLAP,
            seed = nextSeed()
        ).validated()
        val ghostSnareLabel = when (targetGenre) {
            ModalDrumGenre.CARIBBEAN_STEEL -> "Timbale Ghost"
            ModalDrumGenre.DANCEHALL_90S -> "Yard Rim Ghost"
            ModalDrumGenre.TABLA_INDIAN -> "Dayan Ghost"
            ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Brush Ghost"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Pipe Ghost"
            ModalDrumGenre.JAPANESE_TAIKO -> "Shimedaiko"
            ModalDrumGenre.AFRO_TALKING -> "Djembe Ghost"
            ModalDrumGenre.AMAPIANO_LOG -> "Log Ghost"
            ModalDrumGenre.BAILE_ATABAQUE -> "Caixa Ghost"
            ModalDrumGenre.GAMELAN_BRONZE -> "Kendang Ghost"
            ModalDrumGenre.CELTIC_BODHRAN -> "Tipper Ghost"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Felt Ghost"
            ModalDrumGenre.LATIN_TIMBALES -> "Cascara Ghost"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Wave Ghost"
            ModalDrumGenre.BOOM_BAP -> "Dusty Ghost"
            ModalDrumGenre.TRAP -> "Trap Ghost"
            ModalDrumGenre.SHATTA, ModalDrumGenre.BELE, ModalDrumGenre.GWO_KA, ModalDrumGenre.ANY -> "Modal Ghost"
        }

        val isMetalShaker = targetGenre in setOf(
            ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.GAMELAN_BRONZE,
            ModalDrumGenre.TABLA_INDIAN, ModalDrumGenre.MINIMAL_GLITCH_PHYS
        )
        val shaker = ModalDrumPatch(
            voice = DrumVoice.SHAKER,
            fundamentalHz = random.nextDouble(500.0, 920.0).toFloat(),
            decayMs = random.nextDouble(72.0, 150.0).toFloat(),
            geometry = if (isMetalShaker) ModalGeometry.PLATE_METAL else ModalGeometry.BAR_MARIMBA,
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = random.nextDouble(12.0, 26.0).toFloat(),
            damping = if (isMetalShaker) random.nextDouble(0.28, 0.44).toFloat() else random.nextDouble(0.42, 0.62).toFloat(),
            malletHardness = random.nextDouble(0.48, 0.78).toFloat(),
            wireMix = random.nextDouble(0.42, 0.62).toFloat(),
            wireDecayMs = random.nextDouble(70.0, 145.0).toFloat(),
            wireHpHz = random.nextDouble(3800.0, 6600.0).toFloat(),
            shellRoomMix = random.nextDouble(0.12, 0.24).toFloat(),
            toneHz = random.nextDouble(8200.0, 13200.0).toFloat(),
            attackMs = random.nextDouble(5.0, 14.0).toFloat(),
            drive = random.nextDouble(0.08, 0.20).toFloat(),
            driveCharacter = driveChar,
            vintageMode = vintage,
            articulation = if (random.nextBoolean()) VoiceArticulation.FORWARD else VoiceArticulation.BACKWARD,
            seed = nextSeed()
        ).validated()
        val shakerLabel = when (targetGenre) {
            ModalDrumGenre.BAILE_ATABAQUE -> "Ganza Shaker"
            ModalDrumGenre.AFRO_TALKING -> "Shekere"
            ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.CARIBBEAN_STEEL -> "Caxixi"
            ModalDrumGenre.DANCEHALL_90S -> "Yard Maraca"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Metal Rattle"
            ModalDrumGenre.TABLA_INDIAN -> "Ghungroo"
            ModalDrumGenre.GAMELAN_BRONZE -> "Kecer Shaker"
            ModalDrumGenre.JAPANESE_TAIKO -> "Suzu Rattle"
            ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Soft Shaker"
            ModalDrumGenre.CELTIC_BODHRAN -> "Spoon Rattle"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Glass Bead Shk"
            ModalDrumGenre.LATIN_TIMBALES -> "Guiro Shaker"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Micro Grain Shk"
            ModalDrumGenre.BOOM_BAP -> "Dusty Shaker"
            ModalDrumGenre.TRAP -> "Trap Shaker"
            ModalDrumGenre.SHATTA, ModalDrumGenre.BELE, ModalDrumGenre.GWO_KA, ModalDrumGenre.ANY -> "Modal Shaker"
        }

        val modalTomTargetMidi = scale.quantizeSemitoneOffset(subKickMidi, 15)
        val tomExciter = if (targetGenre == ModalDrumGenre.MINIMAL_GLITCH_PHYS && random.nextBoolean()) {
            ModalExciter.PLUCK_WAVEGUIDE
        } else {
            ModalExciter.MALLET_IMPULSE
        }
        val tom = ModalDrumPatch(
            voice = DrumVoice.TOM,
            fundamentalHz = percussionScaleHz(modalTomTargetMidi, subKickMidi, scale, 125f, 235f),
            decayMs = random.nextDouble(155.0, 325.0).toFloat(),
            geometry = when (targetGenre) {
                ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS -> ModalGeometry.TUBE_HOLLOW
                else -> ModalGeometry.MEMBRANE_CIRCULAR
            },
            exciter = tomExciter,
            waveguideMix = if (tomExciter == ModalExciter.PLUCK_WAVEGUIDE) random.nextDouble(0.24, 0.44).toFloat() else 0f,
            waveguideFeedback = if (tomExciter == ModalExciter.PLUCK_WAVEGUIDE) random.nextDouble(0.92, 0.965).toFloat() else 0.965f,
            waveguideDamp = if (tomExciter == ModalExciter.PLUCK_WAVEGUIDE) random.nextDouble(0.22, 0.40).toFloat() else 0.35f,
            resonanceQ = random.nextDouble(18.0, 40.0).toFloat(),
            damping = random.nextDouble(0.32, 0.56).toFloat(),
            malletHardness = random.nextDouble(0.42, 0.78).toFloat(),
            pitchBendSemi = random.nextDouble(4.0, 12.0).toFloat(),
            pitchBendMs = random.nextDouble(20.0, 50.0).toFloat(),
            strikePosition = random.nextDouble(0.20, 0.38).toFloat(),
            shellRoomMix = random.nextDouble(0.16, 0.32).toFloat(),
            toneHz = random.nextDouble(4000.0, 9000.0).toFloat(),
            drive = random.nextDouble(0.12, 0.26).toFloat(),
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val tomLabel = when (targetGenre) {
            ModalDrumGenre.GAMELAN_BRONZE -> "Kendang Tom"
            ModalDrumGenre.BAILE_ATABAQUE -> "Surdo Tom"
            ModalDrumGenre.TABLA_INDIAN -> "Dholak Tom"
            ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.DANCEHALL_90S, ModalDrumGenre.LATIN_TIMBALES -> "Timbale Tom"
            ModalDrumGenre.JAPANESE_TAIKO -> "Shime Tom"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Spring Tom"
            ModalDrumGenre.AFRO_TALKING -> "Djembe Tom"
            ModalDrumGenre.AMAPIANO_LOG -> "Hollow Log Tom"
            ModalDrumGenre.DUB_ROOTS -> "Nyabinghi Tom"
            ModalDrumGenre.NEO_SOUL_WOOD -> "Maple Tom"
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Calfskin Tom"
            ModalDrumGenre.CELTIC_BODHRAN -> "Frame Tom"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Bowed Tom"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Wave Tom"
            ModalDrumGenre.BOOM_BAP -> "BoomBap Tom"
            ModalDrumGenre.TRAP -> "Trap Tom"
            ModalDrumGenre.SHATTA, ModalDrumGenre.BELE, ModalDrumGenre.GWO_KA, ModalDrumGenre.ANY -> "Modal Tom"
        }

        val isLongRide = targetGenre in setOf(
            ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS,
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT, ModalDrumGenre.CRYSTAL_GLASS_BOW, ModalDrumGenre.BOOM_BAP
        )
        val cymbal = ModalDrumPatch(
            voice = DrumVoice.CYMBAL,
            fundamentalHz = random.nextDouble(480.0, 880.0).toFloat(),
            decayMs = if (isLongRide) random.nextDouble(400.0, 680.0).toFloat() else random.nextDouble(260.0, 460.0).toFloat(),
            geometry = if (targetGenre in setOf(ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.JAPANESE_TAIKO, ModalDrumGenre.TABLA_INDIAN, ModalDrumGenre.CRYSTAL_GLASS_BOW, ModalDrumGenre.ACOUSTIC_JAZZ_KIT)) {
                ModalGeometry.BELL_BRONZE
            } else {
                ModalGeometry.PLATE_METAL
            },
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = if (targetGenre == ModalDrumGenre.ACOUSTIC_JAZZ_KIT) random.nextDouble(58.0, 85.0).toFloat() else random.nextDouble(32.0, 64.0).toFloat(),
            damping = random.nextDouble(0.18, 0.34).toFloat(),
            malletHardness = random.nextDouble(0.64, 0.88).toFloat(),
            wireMix = random.nextDouble(0.24, 0.42).toFloat(),
            wireDecayMs = random.nextDouble(180.0, 290.0).toFloat(),
            wireHpHz = random.nextDouble(5200.0, 7400.0).toFloat(),
            waveguideMix = 0f,
            stiffness = random.nextDouble(0.05, 0.11).toFloat(),
            strikePosition = random.nextDouble(0.12, 0.28).toFloat(),
            shellRoomMix = random.nextDouble(0.14, 0.26).toFloat(),
            toneHz = if (targetGenre in setOf(ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.ACOUSTIC_JAZZ_KIT, ModalDrumGenre.BOOM_BAP)) random.nextDouble(9500.0, 12500.0).toFloat() else random.nextDouble(11500.0, 15800.0).toFloat(),
            drive = if (targetGenre == ModalDrumGenre.INDUSTRIAL_PIPE) 0.22f else random.nextDouble(0.08, 0.18).toFloat(),
            driveCharacter = kickDriveChar,
            vintageMode = kickVintage,
            articulation = if (isLongRide && random.nextBoolean()) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
            seed = nextSeed()
        ).validated()
        val cymbalLabel = when (targetGenre) {
            ModalDrumGenre.GAMELAN_BRONZE -> "Kempul Crash"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Anvil Crash"
            ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Warm Ride"
            ModalDrumGenre.CARIBBEAN_STEEL -> "Splash Pan"
            ModalDrumGenre.DANCEHALL_90S -> "Yard Splash"
            ModalDrumGenre.JAPANESE_TAIKO -> "Chappa Cym"
            ModalDrumGenre.AFRO_TALKING -> "Cymbal Wash"
            ModalDrumGenre.AMAPIANO_LOG -> "Log Splash"
            ModalDrumGenre.BAILE_ATABAQUE -> "Prato Crash"
            ModalDrumGenre.TABLA_INDIAN -> "Manjira Crash"
            ModalDrumGenre.CELTIC_BODHRAN -> "Celtic Chime"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Bowed Splash"
            ModalDrumGenre.LATIN_TIMBALES -> "Plato Splash"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Micro Plate"
            ModalDrumGenre.BOOM_BAP -> "Dusty Ride"
            ModalDrumGenre.TRAP -> "Trap Crash"
            ModalDrumGenre.SHATTA, ModalDrumGenre.BELE, ModalDrumGenre.GWO_KA, ModalDrumGenre.ANY -> "Modal Cymbal"
        }

        val upperModalPads = listOf(
            ghostSnare to ghostSnareLabel,
            shaker to shakerLabel,
            tom to tomLabel,
            cymbal to cymbalLabel
        )
        upperModalPads.forEachIndexed { idx, (patch, label) ->
            checked()
            val padIdx = 12 + idx
            pads.add(
                KitPad(
                    padIndex = padIdx,
                    name = label,
                    pcm = ShortArray(0),
                    muteGroup = 0,
                    modalPatch = patch
                )
            )
        }

        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            if (pad.padIndex in activePadIndices) pad.copy(pcm = ModalDrumSynth.render(pad.modalPatch!!, checkCancelled = checked)) else pad
        }
        val activeCount = pads.count { it.padIndex in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(pads, renderPad) else pads.mapIndexed(renderPad)
        checked()
        return result
    }
}
