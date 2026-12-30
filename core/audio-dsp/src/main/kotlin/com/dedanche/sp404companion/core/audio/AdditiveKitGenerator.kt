package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/**
 * 16-pad spectral additive drum kit & single-patch generator for `[ADD]` ([AdditiveDrumSynth]).
 * Driven by [AdditiveGenreProfile] so all 16 genres have dedicated acoustic calibration and
 * idiomatic names on every single pad (0..15).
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
        val prof = additiveGenreProfile(targetGenre)
        val pads = ArrayList<KitPad>(16)

        val vintage = prof.vintage
        val shortNoiseTail = prof.shortNoiseTail
        val driveChar = prof.driveChar
        val kickDriveChar = if (driveChar == DriveCharacter.WAVEFOLD) DriveCharacter.TUBE_ASYMMETRIC else driveChar
        val mainMode = prof.mainMode

        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        fun r(range: ClosedFloatingPointRange<Double>): Float =
            if (range.endInclusive <= range.start) range.start.toFloat()
            else random.nextDouble(range.start, range.endInclusive).toFloat()
        fun rInt(range: IntRange): Int =
            if (range.last <= range.first) range.first else random.nextInt(range.first, range.last + 1)
        fun tone(hz: Double): Float = (hz * prof.toneScale).coerceIn(900.0, 18000.0).toFloat()

        val genreMallet = r(prof.malletRange)
        val kickStretch = when (targetGenre) {
            AdditiveDrumGenre.GAMELAN_BRONZE -> r(0.06..0.14)
            AdditiveDrumGenre.HANDPAN_STEEL -> r(0.02..0.05)
            else -> 0.0f
        }

        // Pad 01: Key-Locked Harmonic Sub Kick
        val subKickMidi = MusicalScale.subKickMidiNote(36 + Math.floorMod(rootNote, 12))
        val subKickBaseHz = Sub808Synth.noteToHz(subKickMidi).toFloat()
        val kick1 = AdditiveDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = subKickBaseHz,
            decayMs = r(prof.kick1Decay),
            spectralMode = prof.kickMode,
            partialCount = rInt(prof.kickPartials),
            harmonicStretch = kickStretch,
            oddEvenBalance = if (prof.oddEven != 0f) prof.oddEven * 0.85f else r(-0.25..0.12),
            spectralTilt = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) r(0.08..0.18) else r(0.10..0.24),
            highPartialDecayExp = r(2.7..3.8),
            formantCenter = if (prof.kickMode == AdditiveSpectralMode.FORMANT_RESONANT) r(2.2..3.6) else 4.0f,
            formantDepth = if (prof.kickMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantDepthBase.coerceAtMost(0.82f) else 0.0f,
            formantSweep = if (targetGenre == AdditiveDrumGenre.VOCAL_FORMANT) prof.formantSweepMain * 0.5f else 0f,
            combRate = if (prof.kickMode == AdditiveSpectralMode.COMB_PHASER) r(prof.combRateRange) else 0f,
            combDepth = if (prof.kickMode == AdditiveSpectralMode.COMB_PHASER) prof.combDepthBase else 0f,
            pitchSweepSemi = r(prof.kickPitchSweep),
            pitchDecayMs = r(prof.kickPitchDecayMs),
            noiseMix = if (targetGenre in setOf(
                    AdditiveDrumGenre.DUB_CHORD_PARTIAL,
                    AdditiveDrumGenre.CHURCH_CARILLON,
                    AdditiveDrumGenre.HANDPAN_STEEL
                )
            ) 0f else r(0.0..0.015),
            noiseDecayMs = r(2.5..5.2),
            noiseHpHz = 1100f,
            toneHz = tone(if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) random.nextDouble(950.0, 1600.0) else random.nextDouble(1050.0, 1950.0)),
            resonance = if (targetGenre == AdditiveDrumGenre.KAWAI_K5000 || targetGenre == AdditiveDrumGenre.VOCAL_FORMANT) 1.55f else r(0.95..1.40),
            drive = r(prof.driveRange) * 0.85f,
            driveCharacter = kickDriveChar,
            attackMs = r(0.25..0.75),
            transientPunch = if (targetGenre in setOf(AdditiveDrumGenre.WOOD_MALLET_SPEC, AdditiveDrumGenre.SYNCLAVIER_RESYN)) r(0.42..0.64) else r(0.30..0.56),
            level = 0.94f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = prof.kickBloomMs,
            phaseCoupling = prof.kickCoupling,
            malletHardness = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 0.22f else genreMallet
        )
        pads.add(KitPad(0, "${prof.kick1Prefix} ${Sub808Synth.noteName(subKickMidi)}", ShortArray(0), muteGroup = 0, additivePatch = kick1))

        // Pad 02: Genre-Shaped Secondary Kick (scale-locked)
        val kick2 = AdditiveDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = percussionScaleHz(subKickMidi + 3, subKickMidi, scale, 48f, 92f),
            decayMs = r(prof.kick2Decay),
            spectralMode = prof.kick2Mode,
            partialCount = rInt(prof.kickPartials).coerceAtLeast(6),
            harmonicStretch = if (targetGenre == AdditiveDrumGenre.HANDPAN_STEEL) r(0.02..0.05) else 0.0f,
            oddEvenBalance = if (prof.oddEven != 0f) prof.oddEven * 0.9f else r(-0.35..0.15),
            spectralTilt = r(0.14..0.28),
            highPartialDecayExp = r(2.4..3.5),
            formantCenter = if (prof.kick2Mode == AdditiveSpectralMode.FORMANT_RESONANT) r(2.6..4.4) else 4.0f,
            formantDepth = if (prof.kick2Mode == AdditiveSpectralMode.FORMANT_RESONANT) (prof.formantDepthBase * 0.9f).coerceAtMost(0.84f) else 0f,
            formantSweep = if (targetGenre == AdditiveDrumGenre.VOCAL_FORMANT) prof.formantSweepAlt * 0.45f else 0f,
            combRate = if (prof.kick2Mode == AdditiveSpectralMode.COMB_PHASER) r(prof.combRateRange) else 0f,
            combDepth = if (prof.kick2Mode == AdditiveSpectralMode.COMB_PHASER) prof.combDepthBase else 0f,
            pitchSweepSemi = r(prof.kickPitchSweep) * 1.08f,
            pitchDecayMs = r(prof.kickPitchDecayMs) * 1.15f,
            noiseMix = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 0f else r(0.0..0.018),
            noiseDecayMs = r(2.8..5.5),
            noiseHpHz = 1350f,
            toneHz = tone(random.nextDouble(1250.0, 2350.0)),
            resonance = r(1.0..1.45),
            drive = r(prof.driveRange) * 0.9f,
            driveCharacter = kickDriveChar,
            attackMs = 0.4f,
            transientPunch = r(0.36..0.62),
            level = 0.90f,
            vintageMode = vintage,
            seed = nextSeed(),
            phaseCoupling = prof.kickCoupling * 0.7f,
            malletHardness = genreMallet
        )
        pads.add(KitPad(1, prof.kick2Name, ShortArray(0), muteGroup = 0, additivePatch = kick2))

        // Pad 03: Spectral Snare
        val snare = AdditiveDrumPatch(
            voice = DrumVoice.SNARE,
            fundamentalHz = r(160.0..236.0),
            decayMs = r(prof.snareDecay),
            spectralMode = prof.snareMode,
            partialCount = rInt(prof.snarePartials),
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.KOTO_PLUCK_SPEC -> r(0.02..0.08)
                AdditiveDrumGenre.GAMELAN_BRONZE -> r(0.14..0.28)
                AdditiveDrumGenre.HANDPAN_STEEL -> r(0.02..0.05)
                else -> r(0.03..0.14)
            },
            oddEvenBalance = if (prof.oddEven != 0f) prof.oddEven * 0.8f else r(-0.25..0.25),
            spectralTilt = r(0.34..0.58),
            highPartialDecayExp = r(1.85..2.75),
            formantCenter = r(3.0..7.5),
            formantDepth = if (prof.snareMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantDepthBase else r(0.14..0.38),
            formantSweep = if (prof.snareMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantSweepMain * 0.7f else 0f,
            combRate = if (prof.snareMode == AdditiveSpectralMode.COMB_PHASER) r(prof.combRateRange) else r(0.3..1.4),
            combDepth = if (prof.snareMode == AdditiveSpectralMode.COMB_PHASER) prof.combDepthBase else r(0.10..0.28),
            spectralShiftHz = if (prof.shiftHz > 0f) r((prof.shiftHz * 0.5).toDouble()..(prof.shiftHz * 1.4).toDouble()) else 0f,
            pitchSweepSemi = r(7.0..12.5),
            pitchDecayMs = r(8.0..16.0),
            noiseMix = if (targetGenre == AdditiveDrumGenre.VOCAL_FORMANT) r(0.28..0.46) else r(0.32..0.54),
            noiseDecayMs = r(75.0..155.0) * (if (shortNoiseTail) 0.68f else 1f),
            noiseHpHz = r(1200.0..2100.0),
            toneHz = tone(random.nextDouble(8200.0, 12400.0)),
            resonance = r(1.10..1.75),
            drive = r(prof.driveRange),
            driveCharacter = kickDriveChar,
            attackMs = 0.4f,
            transientPunch = if (targetGenre in setOf(AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNCLAVIER_RESYN)) r(0.42..0.64) else r(0.26..0.46),
            level = 0.88f,
            vintageMode = vintage,
            seed = nextSeed(),
            phaseCoupling = prof.snareCoupling,
            malletHardness = genreMallet
        )
        pads.add(KitPad(2, prof.snareName, ShortArray(0), muteGroup = 0, additivePatch = snare))

        // Pad 04: Genre-Specialized Clap / Slap
        val clap = AdditiveDrumPatch(
            voice = DrumVoice.CLAP,
            fundamentalHz = r(270.0..440.0),
            decayMs = r(prof.clapDecay),
            spectralMode = prof.clapMode,
            partialCount = rInt(prof.snarePartials),
            harmonicStretch = r(0.12..0.34),
            oddEvenBalance = prof.oddEven * 0.5f,
            spectralTilt = r(0.48..0.72),
            highPartialDecayExp = r(1.6..2.4),
            formantCenter = r(3.8..7.2),
            formantDepth = prof.formantDepthBase.coerceAtLeast(0.42f),
            formantSweep = if (prof.formantSweepAlt != 0f) prof.formantSweepAlt * 0.7f else r(-2.2..2.2),
            combRate = if (prof.clapMode == AdditiveSpectralMode.COMB_PHASER) r(prof.combRateRange) else r(0.8..2.0),
            combDepth = if (prof.clapMode == AdditiveSpectralMode.COMB_PHASER) prof.combDepthBase else r(0.22..0.48),
            noiseMix = if (targetGenre in setOf(AdditiveDrumGenre.WOOD_MALLET_SPEC, AdditiveDrumGenre.HANDPAN_STEEL)) r(0.56..0.74) else r(0.70..0.88),
            noiseDecayMs = r(85.0..175.0) * (if (shortNoiseTail) 0.65f else 1f),
            noiseHpHz = if (targetGenre == AdditiveDrumGenre.CRYSTAL_GLASS) 1550f else r(950.0..1550.0),
            toneHz = tone(random.nextDouble(8400.0, 12400.0)),
            resonance = r(1.15..1.85),
            drive = r(prof.driveRange),
            driveCharacter = kickDriveChar,
            attackMs = 0.4f,
            transientPunch = r(0.22..0.44),
            level = 0.86f,
            vintageMode = vintage,
            seed = nextSeed(),
            malletHardness = genreMallet
        )
        pads.add(KitPad(3, prof.clapName, ShortArray(0), muteGroup = 0, additivePatch = clap))

        // Pads 05, 06, 07: Genre-Shaped Metallic Hats (MG 1)
        val hatStretch = if (prof.hatMode == AdditiveSpectralMode.FORMANT_RESONANT) r(0.08..0.24) else r(0.30..0.84)
        val hatShift = if (prof.shiftHz > 0f) r(180.0..460.0) else r(110.0..340.0)
        val hatClosed = AdditiveDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            fundamentalHz = r(395.0..650.0),
            decayMs = r(prof.chhDecay),
            spectralMode = prof.hatMode,
            partialCount = rInt(prof.hatPartials),
            harmonicStretch = hatStretch,
            spectralTilt = r(0.84..1.0),
            highPartialDecayExp = r(0.72..1.05),
            formantCenter = r(5.5..9.5),
            formantDepth = if (prof.hatMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantDepthBase else 0f,
            formantSweep = if (prof.hatMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantSweepMain * 0.6f else 0f,
            combRate = if (prof.hatMode == AdditiveSpectralMode.COMB_PHASER) r(prof.combRateRange) else r(0.6..1.5),
            combDepth = if (prof.hatMode == AdditiveSpectralMode.COMB_PHASER) prof.combDepthBase else r(0.14..0.28),
            spectralShiftHz = hatShift,
            noiseMix = if (targetGenre == AdditiveDrumGenre.CRYSTAL_GLASS) 0.42f else r(0.44..0.62),
            noiseDecayMs = r(prof.chhDecay) * 0.92f,
            noiseHpHz = r(5400.0..7400.0),
            toneHz = tone(random.nextDouble(7600.0, 11000.0)),
            resonance = r(1.15..1.75),
            drive = r(prof.driveRange) * 0.7f,
            attackMs = 0.3f,
            level = 0.82f,
            vintageMode = vintage,
            seed = nextSeed(),
            phaseCoupling = prof.hatCoupling
        )
        pads.add(KitPad(4, "${prof.hatTag} Cl Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, additivePatch = hatClosed))

        val hatPedal = hatClosed.copy(
            decayMs = r(prof.phhDecay),
            articulation = VoiceArticulation.PEDAL,
            noiseMix = 0.54f,
            noiseDecayMs = r(prof.phhDecay) * 0.88f,
            toneHz = tone(6800.0),
            seed = nextSeed()
        )
        pads.add(KitPad(5, "${prof.hatTag} Pd Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, additivePatch = hatPedal))

        val hatOpen = hatClosed.copy(
            voice = DrumVoice.OPEN_HAT,
            decayMs = r(prof.ohhDecay),
            combRate = if (prof.hatMode == AdditiveSpectralMode.COMB_PHASER) r(prof.combRateRange) * 0.65f else r(1.8..3.4),
            combDepth = if (prof.hatMode == AdditiveSpectralMode.COMB_PHASER) prof.combDepthBase * 0.85f else r(0.28..0.48),
            noiseDecayMs = r(prof.ohhDecay) * 0.92f,
            toneHz = tone(random.nextDouble(7200.0, 9800.0)),
            partialBloomMs = prof.hatBloomMs,
            phaseCoupling = prof.hatCoupling.coerceAtLeast(0.20f),
            seed = nextSeed()
        )
        pads.add(KitPad(6, "${prof.hatTag} Op Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, additivePatch = hatOpen))

        // Pad 08: Genre-Specialized Rimshot / Clack
        val rim = AdditiveDrumPatch(
            voice = DrumVoice.RIMSHOT,
            fundamentalHz = r(440.0..790.0),
            decayMs = r(prof.rimDecay),
            spectralMode = prof.rimMode,
            partialCount = rInt(10..16),
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.WOOD_MALLET_SPEC, AdditiveDrumGenre.KOTO_PLUCK_SPEC -> r(0.14..0.28)
                AdditiveDrumGenre.HANDPAN_STEEL -> r(0.02..0.05)
                else -> r(0.20..0.38)
            },
            oddEvenBalance = if (prof.rimMode == AdditiveSpectralMode.ODD_HOLLOW_SQUARE) r(-0.85..-0.55) else prof.oddEven * 0.4f,
            spectralTilt = r(0.62..0.84),
            highPartialDecayExp = r(1.55..2.20),
            formantCenter = r(4.0..7.0),
            formantDepth = if (prof.rimMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantDepthBase else 0f,
            spectralShiftHz = if (prof.shiftHz > 0f) prof.shiftHz else 0f,
            pitchSweepSemi = r(5.0..11.0),
            pitchDecayMs = 8f,
            noiseMix = r(0.16..0.30),
            noiseDecayMs = 15f,
            toneHz = tone(random.nextDouble(7400.0, 11400.0)),
            resonance = r(1.6..2.6),
            drive = r(prof.driveRange),
            attackMs = 0.3f,
            transientPunch = if (targetGenre == AdditiveDrumGenre.WOOD_MALLET_SPEC) r(0.48..0.68) else r(0.32..0.54),
            level = 0.85f,
            vintageMode = vintage,
            articulation = if (targetGenre in setOf(
                    AdditiveDrumGenre.DUB_CHORD_PARTIAL,
                    AdditiveDrumGenre.KOTO_PLUCK_SPEC,
                    AdditiveDrumGenre.WOOD_MALLET_SPEC,
                    AdditiveDrumGenre.HANDPAN_STEEL
                )
            ) VoiceArticulation.SIDESTICK else VoiceArticulation.STANDARD,
            seed = nextSeed(),
            malletHardness = if (targetGenre == AdditiveDrumGenre.WOOD_MALLET_SPEC) 0.88f else r(0.68..0.92)
        )
        pads.add(KitPad(7, prof.rimName, ShortArray(0), muteGroup = 0, additivePatch = rim))

        // Pad 09: Low Genre-Tuned Tom / Membrane / Bar (scale-locked)
        val lowTomMidi = scale.octaveNote(subKickMidi, 1)
        val lowTom = AdditiveDrumPatch(
            voice = DrumVoice.TOM,
            fundamentalHz = Sub808Synth.noteToHz(lowTomMidi).toFloat(),
            decayMs = r(prof.tomLoDecay),
            spectralMode = prof.tomMode,
            partialCount = rInt(10..16),
            harmonicStretch = r(prof.tomStretch),
            oddEvenBalance = prof.oddEven,
            spectralTilt = r(0.46..0.68),
            highPartialDecayExp = r(1.45..2.15) + (if (shortNoiseTail) 0.6f else 0f),
            formantCenter = r(2.6..4.4),
            formantDepth = if (prof.tomMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantDepthBase else r(0.14..0.30),
            formantSweep = if (prof.tomMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantSweepAlt * 0.6f else 0f,
            combRate = if (prof.tomMode == AdditiveSpectralMode.COMB_PHASER) r(prof.combRateRange) * 0.5f else 0f,
            combDepth = if (prof.tomMode == AdditiveSpectralMode.COMB_PHASER) prof.combDepthBase * 0.85f else 0f,
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.KALIMBA_MBIRA, AdditiveDrumGenre.ANGKLUNG_BAMBOO -> r(.2..1.6)
                AdditiveDrumGenre.UDU_CLAY -> r(-4.5..-1.0)
                AdditiveDrumGenre.WATERPHONE -> r(-2.2..1.6)
                AdditiveDrumGenre.HANDPAN_STEEL -> r(1.5..4.0)
                else -> r(8.0..15.0)
            },
            pitchDecayMs = r(24.0..42.0),
            noiseMix = if (targetGenre == AdditiveDrumGenre.HANDPAN_STEEL) r(0.02..0.05) else r(0.04..0.09),
            noiseDecayMs = if (shortNoiseTail) 9f else 18f,
            toneHz = tone(random.nextDouble(3800.0, 5800.0)),
            resonance = r(1.2..1.8),
            drive = r(prof.driveRange) * 0.85f,
            attackMs = 0.6f,
            transientPunch = r(0.20..0.38),
            level = 0.88f,
            vintageMode = vintage,
            seed = nextSeed(),
            phaseCoupling = prof.kickCoupling * 0.9f,
            malletHardness = genreMallet
        )
        pads.add(KitPad(8, prof.tomLoName, ShortArray(0), muteGroup = 0, additivePatch = lowTom))

        // Pad 10: High Genre-Tuned Tom / Membrane / Bar (scale-5th tuned)
        val hiTomMidi = scale.fifthNote(lowTomMidi)
        val hiTom = lowTom.copy(
            fundamentalHz = Sub808Synth.noteToHz(hiTomMidi).toFloat(),
            decayMs = r(prof.tomHiDecay),
            formantCenter = r(4.0..6.2),
            seed = nextSeed()
        )
        pads.add(KitPad(9, prof.tomHiName, ShortArray(0), muteGroup = 0, additivePatch = hiTom))

        // Pad 11: Signature Genre Spectral Perc (scale-locked)
        val sigPercTargetMidi = scale.octaveNote(subKickMidi, 2)
        val sigPerc = AdditiveDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = percussionScaleHz(sigPercTargetMidi, subKickMidi, scale, 220f, 580f),
            decayMs = r(prof.perc1Decay),
            spectralMode = mainMode,
            partialCount = rInt(14..22),
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.GAMELAN_BRONZE -> r(0.14..0.28)
                AdditiveDrumGenre.CHURCH_CARILLON -> r(0.0..0.04)
                AdditiveDrumGenre.HANDPAN_STEEL -> r(0.02..0.05)
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> r(0.18..0.34)
                else -> r(0.0..0.22)
            },
            oddEvenBalance = prof.oddEven,
            spectralTilt = r(0.62..0.88),
            highPartialDecayExp = r(1.05..1.75),
            formantCenter = r(3.0..9.5),
            formantDepth = if (mainMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantDepthBase else r(0.20..0.42),
            formantSweep = prof.formantSweepMain,
            combRate = if (mainMode == AdditiveSpectralMode.COMB_PHASER) r(prof.combRateRange) else r(0.8..1.8),
            combDepth = if (mainMode == AdditiveSpectralMode.COMB_PHASER) prof.combDepthBase else r(0.18..0.36),
            spectralShiftHz = if (prof.shiftHz > 0f) prof.shiftHz * 0.7f else 0f,
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.UDU_CLAY -> r(-6.0..-2.0)
                AdditiveDrumGenre.WATERPHONE -> r(-2.8..-1.0)
                AdditiveDrumGenre.KOTO_PLUCK_SPEC -> r(4.0..8.0)
                AdditiveDrumGenre.COMB_TECHNO -> r(6.0..12.0)
                else -> 0f
            },
            pitchDecayMs = 28f,
            noiseMix = r(0.04..0.12),
            noiseDecayMs = 24f,
            toneHz = tone(random.nextDouble(9200.0, 14000.0)),
            resonance = r(1.4..2.4),
            drive = r(prof.driveRange),
            driveCharacter = driveChar,
            attackMs = prof.attackMsPerc,
            transientPunch = r(0.16..0.34),
            level = 0.86f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = prof.percBloomMs,
            phaseCoupling = if (mainMode == AdditiveSpectralMode.METALLIC_INHARMONIC || targetGenre == AdditiveDrumGenre.HANDPAN_STEEL) 0.28f else 0f,
            malletHardness = genreMallet
        )
        pads.add(KitPad(10, prof.perc1Name, ShortArray(0), muteGroup = 0, additivePatch = sigPerc))

        // Pad 12: Genre Bell / Gong / Marimba Bar / Choir Bell / Steel Ping (scale-locked)
        val bellTargetMidi = scale.octaveNote(subKickMidi, if (prof.bellLowOctave) 1 else 2)
        val gongBell = AdditiveDrumPatch(
            voice = if (prof.bellAsCymbal) DrumVoice.CYMBAL else DrumVoice.COWBELL,
            fundamentalHz = if (prof.bellLowOctave) {
                percussionScaleHz(bellTargetMidi + 7, subKickMidi, scale, 145f, 240f)
            } else {
                percussionScaleHz(bellTargetMidi + 14, subKickMidi, scale, 420f, 760f)
            },
            decayMs = r(prof.bellDecay),
            spectralMode = prof.bellMode,
            partialCount = rInt(18..24),
            harmonicStretch = r(prof.bellStretch),
            oddEvenBalance = prof.oddEven,
            spectralTilt = r(0.72..0.92),
            highPartialDecayExp = r(0.68..1.05),
            formantCenter = r(4.0..8.0),
            formantDepth = if (prof.bellMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantDepthBase else 0f,
            formantSweep = if (prof.bellMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantSweepAlt * 0.5f else 0f,
            spectralShiftHz = when (targetGenre) {
                AdditiveDrumGenre.KALIMBA_MBIRA, AdditiveDrumGenre.ANGKLUNG_BAMBOO,
                AdditiveDrumGenre.UDU_CLAY -> 0f
                AdditiveDrumGenre.CRYSTAL_GLASS,
                AdditiveDrumGenre.SYNTH_ORGAN_BASS,
                AdditiveDrumGenre.CHURCH_CARILLON,
                AdditiveDrumGenre.HANDPAN_STEEL -> 0f
                else -> r(20.0..65.0)
            },
            combRate = r(1.2..2.4),
            combDepth = r(0.20..0.40),
            noiseMix = 0.05f,
            noiseDecayMs = 20f,
            toneHz = tone(random.nextDouble(10200.0, 14800.0)),
            resonance = r(1.2..2.0),
            drive = r(prof.driveRange) * 0.7f,
            driveCharacter = driveChar,
            attackMs = 0.8f,
            transientPunch = r(0.14..0.30),
            level = 0.85f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = prof.bellBloomMs,
            phaseCoupling = prof.bellCoupling,
            malletHardness = genreMallet
        )
        pads.add(KitPad(11, prof.bellName, ShortArray(0), muteGroup = 0, additivePatch = gongBell))

        // Pad 13: Genre-Specialized Ghost Snare
        val ghostSnare = snare.copy(
            fundamentalHz = (snare.fundamentalHz * r(1.16..1.38)).coerceIn(195f, 340f),
            decayMs = r(prof.ghostDecay),
            partialCount = rInt(8..13),
            noiseMix = r(0.36..0.54),
            noiseDecayMs = r(prof.ghostDecay) * 0.82f,
            level = 0.82f,
            articulation = if (targetGenre in setOf(
                    AdditiveDrumGenre.CRYSTAL_GLASS,
                    AdditiveDrumGenre.DUB_CHORD_PARTIAL,
                    AdditiveDrumGenre.VOCAL_FORMANT,
                    AdditiveDrumGenre.KOTO_PLUCK_SPEC,
                    AdditiveDrumGenre.HANDPAN_STEEL
                )
            ) VoiceArticulation.MUTED else VoiceArticulation.SLAP,
            seed = nextSeed()
        ).validated()

        // Pad 14: Genre-Specialized Shaker / Grains / Breath
        val partialShaker = AdditiveDrumPatch(
            voice = DrumVoice.SHAKER,
            fundamentalHz = r(860.0..1780.0),
            decayMs = r(prof.shakerDecay),
            spectralMode = prof.shakerMode,
            partialCount = rInt(14..20),
            harmonicStretch = if (prof.shakerMode == AdditiveSpectralMode.FORMANT_RESONANT) r(0.06..0.22) else r(0.28..0.76),
            spectralTilt = r(0.84..0.98),
            highPartialDecayExp = r(0.65..0.95),
            formantCenter = r(4.5..9.5),
            formantDepth = if (prof.shakerMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantDepthBase else 0f,
            formantSweep = if (prof.shakerMode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantSweepMain * 0.5f else 0f,
            combRate = if (prof.shakerMode == AdditiveSpectralMode.COMB_PHASER) r(prof.combRateRange) else r(2.6..5.4),
            combDepth = if (prof.shakerMode == AdditiveSpectralMode.COMB_PHASER) prof.combDepthBase else r(0.30..0.56),
            spectralShiftHz = if (prof.shiftHz > 0f) r(180.0..340.0) else r(140.0..280.0),
            noiseMix = r(0.58..0.82),
            noiseDecayMs = r(prof.shakerDecay) * 0.92f,
            noiseHpHz = r(4000.0..6400.0),
            toneHz = tone(random.nextDouble(8800.0, 13800.0)),
            resonance = r(1.2..1.9),
            drive = r(prof.driveRange) * 0.65f,
            attackMs = r(5.0..15.0),
            transientPunch = 0.10f,
            level = 0.82f,
            vintageMode = vintage,
            articulation = if (random.nextBoolean()) VoiceArticulation.FORWARD else VoiceArticulation.BACKWARD,
            seed = nextSeed(),
            phaseCoupling = prof.hatCoupling * 0.75f
        ).validated()

        // Pad 15: Genre-Specialized Secondary Melodic/Textural Perc (scale-5th tuned)
        val secondPercTargetMidi = scale.fifthNote(scale.octaveNote(subKickMidi, 2))
        val secondPerc = AdditiveDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = percussionScaleHz(secondPercTargetMidi, subKickMidi, scale, 240f, 560f),
            decayMs = r(prof.perc2Decay),
            spectralMode = prof.perc2Mode,
            partialCount = rInt(12..18),
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.KOTO_PLUCK_SPEC -> 0.16f
                AdditiveDrumGenre.WOOD_MALLET_SPEC -> r(0.18..0.34)
                AdditiveDrumGenre.HANDPAN_STEEL -> r(0.02..0.05)
                AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.CRYSTAL_GLASS -> 0.04f
                else -> r(0.16..0.38)
            },
            oddEvenBalance = prof.oddEven,
            spectralTilt = r(0.58..0.80),
            highPartialDecayExp = r(1.15..1.85),
            formantCenter = r(3.4..6.4),
            formantDepth = if (prof.perc2Mode == AdditiveSpectralMode.FORMANT_RESONANT) prof.formantDepthBase else r(0.20..0.40),
            formantSweep = prof.formantSweepAlt,
            combRate = if (prof.perc2Mode == AdditiveSpectralMode.COMB_PHASER) r(prof.combRateRange) else r(2.0..4.0),
            combDepth = if (prof.perc2Mode == AdditiveSpectralMode.COMB_PHASER) prof.combDepthBase else r(0.12..0.28),
            spectralShiftHz = if (prof.shiftHz > 0f) prof.shiftHz * 0.7f else 0f,
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.KALIMBA_MBIRA, AdditiveDrumGenre.ANGKLUNG_BAMBOO -> 0f
                AdditiveDrumGenre.UDU_CLAY -> r(1.0..3.0)
                AdditiveDrumGenre.WATERPHONE -> r(.5..2.0)
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.HANDPAN_STEEL -> 0f
                AdditiveDrumGenre.COMB_TECHNO -> r(10.0..18.0)
                else -> r(4.0..10.0)
            },
            pitchDecayMs = 24f,
            noiseMix = 0.06f,
            noiseDecayMs = 18f,
            toneHz = tone(random.nextDouble(8200.0, 12000.0)),
            resonance = r(1.4..2.3),
            drive = r(prof.driveRange) * 0.85f,
            driveCharacter = driveChar,
            attackMs = prof.attackMsPerc,
            transientPunch = r(0.20..0.36),
            level = 0.85f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = prof.percBloomMs * 0.8f,
            phaseCoupling = if (targetGenre == AdditiveDrumGenre.HANDPAN_STEEL) 0.28f else if (targetGenre in setOf(AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS)) 0f else 0.12f,
            malletHardness = genreMallet
        ).validated()

        // Pad 16: Genre-Specialized Crash / Ride / Ceng-Ceng / Air
        val cymbal = AdditiveDrumPatch(
            voice = DrumVoice.CYMBAL,
            fundamentalHz = r(480.0..860.0),
            decayMs = r(prof.cymbalDecay),
            spectralMode = prof.cymbalMode,
            partialCount = rInt(20..24),
            harmonicStretch = r(0.28..0.68),
            spectralTilt = r(0.80..0.94),
            highPartialDecayExp = if (prof.isRide) r(0.55..0.75) else r(0.72..0.98),
            combRate = r(1.0..2.2),
            combDepth = r(0.08..0.22),
            spectralShiftHz = r(65.0..125.0),
            noiseMix = r(0.24..0.40),
            noiseDecayMs = r(prof.cymbalDecay) * 0.72f,
            noiseHpHz = r(4600.0..6800.0),
            toneHz = tone(random.nextDouble(9600.0, 14000.0)),
            resonance = r(1.15..1.75),
            drive = r(prof.driveRange) * 0.65f,
            driveCharacter = kickDriveChar,
            attackMs = prof.attackMsCymbal,
            transientPunch = 0.16f,
            level = 0.84f,
            vintageMode = vintage,
            articulation = if (prof.isRide && random.nextBoolean()) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
            seed = nextSeed(),
            partialBloomMs = if (prof.isRide) 24f else r(32.0..62.0),
            phaseCoupling = prof.cymbalCoupling,
            malletHardness = r(0.64..0.88)
        ).validated()

        listOf(
            ghostSnare to prof.ghostName,
            partialShaker to prof.shakerName,
            secondPerc to prof.perc2Name,
            cymbal to prof.cymbalName
        ).forEachIndexed { idx, (patch, label) ->
            checked()
            pads.add(
                KitPad(
                    12 + idx,
                    label,
                    ShortArray(0),
                    muteGroup = 0,
                    additivePatch = patch
                )
            )
        }

        // Resolve once before dispatch so complete kits, isolated rolls and single patches agree.
        val material = if (SynthesisRenderProfile.current.expressive) additiveMaterial(targetGenre) else null
        val prepared = ArrayList<KitPad>(pads.size)
        for (pad in pads) {
            checked()
            val source = requireNotNull(pad.additivePatch).validated()
            val calibrated = material?.voice(source, pad.padIndex, prepared) ?: source
            // Reference banks describe the resonating material, not the kick and snare envelopes.
            val factor = if (material == null || calibrated.voice !in resonatingVoices) 1f else when (targetGenre) {
                AdditiveDrumGenre.WOOD_MALLET_SPEC, AdditiveDrumGenre.CRYSTAL_GLASS -> .91f
                AdditiveDrumGenre.COMB_TECHNO, AdditiveDrumGenre.DUB_CHORD_PARTIAL -> 1f
                AdditiveDrumGenre.UDU_CLAY, AdditiveDrumGenre.ANGKLUNG_BAMBOO, AdditiveDrumGenre.HANDPAN_STEEL -> 1.04f
                else -> 1.10f
            }
            val voiced = if (factor == 1f) calibrated else calibrated.copy(decayMs = calibrated.decayMs * factor).validated()
            val candidate = pad.copy(additivePatch = voiced)
            prepared.add(if (SynthesisRenderProfile.current.expressive) candidate.separateStrike(prepared) else candidate)
        }
        return renderBank(prepared, activePadIndices, checked)
    }

    private val resonatingVoices = setOf(DrumVoice.TOM, DrumVoice.PERC, DrumVoice.COWBELL, DrumVoice.CYMBAL)

    private fun renderBank(pads: List<KitPad>, active: Set<Int>, checked: () -> Unit): List<KitPad> =
        renderPreparedBank(pads, active, checked) { pad ->
            AdditiveDrumSynth.render(pad.additivePatch!!, checkCancelled = checked)
        }
}
