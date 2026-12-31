package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

object Sub808KitGenerator {

    /**
     * Generates a cohesive 16-pad 808 sub-bass kit quantized to [rootNote] and [scale]:
     * - Pads 01..08: Lower-octave scale degrees (Root, Punchy Alt Root, 2nd..7th)
     * - Pads 09..12: Upper-octave scale tones (Octave Root, Color, 5th, Double Octave)
     * - Pads 13..16: Expressive in-key pitch slides & octave drops (5th->Root, Oct->Root, Root->Oct, Oct5th->5th)
     * All 16 pads use a shared core patch with organic analog drift and the bass mute group for mono choke.
     */
    val ALL_PADS: Set<Int> = (0..15).toSet()

    fun generateRandom808Kit(
        genre: Sub808Genre = Sub808Genre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = bassCancellation(checkCancelled)
        checked()
        val targetGenre = Sub808Synth.resolveGenre(genre, random)
        val kitRoot = Sub808Synth.fitRoot(rootNote, 24)
        val scaleNotes = scale.generateNotes(kitRoot, 7)
        val basePatch = Sub808Synth.randomPatch(targetGenre, kitRoot, random)
        val pads = ArrayList<KitPad>(16)

        val prefix = when (targetGenre) {
            Sub808Genre.TRAP_DRILL -> "DRILL"
            Sub808Genre.BOOM_BAP -> "BAP"
            Sub808Genre.ELECTRO_808 -> "808"
            Sub808Genre.DETROIT_REESE -> "REESE"
            Sub808Genre.ACID_303 -> "303"
            Sub808Genre.DONK_BOUNCE -> "DONK"
            Sub808Genre.PHONK_DRIFT -> "PHONK"
            Sub808Genre.DNB_ROLLER -> "ROLLER"
            Sub808Genre.WEST_COAST -> "GFUNK"
            Sub808Genre.AMAPIANO_LOG -> "LOG"
            Sub808Genre.UK_GARAGE -> "UKG"
            Sub808Genre.JERSEY_CLUB -> "JERSEY"
            Sub808Genre.TECHNO_RUMBLE -> "RUMBLE"
            Sub808Genre.DUB_REGGAE -> "DUB"
            Sub808Genre.SHATTA -> "SHATTA"
            Sub808Genre.BELE -> "BELE"
            Sub808Genre.GWO_KA -> "GWOKA"
            Sub808Genre.DANCEHALL_90S -> "YARD"
            Sub808Genre.BAILE_FUNK -> "TAMBOR"
            Sub808Genre.NEO_SOUL -> "SILK"
            Sub808Genre.AFROBEATS -> "AFRO"
            Sub808Genre.MIAMI_BASS -> "MIAMI"
            Sub808Genre.DUB_TECHNO -> "DUBTEC"
            Sub808Genre.REGGATON_PERREO -> "PERREO"
            Sub808Genre.BALTIMORE_CLUB -> "BMORE"
            Sub808Genre.ANY -> "808"
        }

        fun analogVariation(
            note: Int,
            extraDrive: Float = 0f,
            extraPunch: Float = 0f,
            decayScale: Float = 1f
        ): Sub808Patch {
            // Keep the lowest octave stable while preserving drift up the keyboard.
            val centsDrift = random.nextDouble(-3.5, 3.5).toFloat() *
                (.45f + (note - 24) * .55f / 24f).coerceIn(.45f, 1f)
            val toneJitter = random.nextDouble(0.94, 1.06).toFloat()
            val minOctaveCutoff = (Sub808Synth.noteToHz(note) * 2.2).toFloat()
            val notePunchCap = if (note > 48) (22f - (note - 48) * 0.7f).coerceAtLeast(10f) else 24f
            // Natural register decay scaling keeps higher 808 runs tight and mud-free
            val registerDecayMult = Math.pow(2.0, ((kitRoot - note) / 42.0).coerceIn(-0.35, 0.15)).toFloat()
            return basePatch.copy(
                rootNote = note,
                decayMs = (basePatch.decayMs * decayScale * registerDecayMult).coerceIn(85f, 2400f),
                tuneCents = (basePatch.tuneCents + centsDrift).coerceIn(-50f, 50f),
                toneHz = maxOf(basePatch.toneHz * toneJitter, minOctaveCutoff).coerceIn(150f, 12000f),
                drive = (basePatch.drive + extraDrive).coerceIn(0f, 1f),
                punchSemi = (basePatch.punchSemi + extraPunch).coerceIn(-24f, notePunchCap),
                glideMs = 0f,
                glideFromNote = null
            )
        }

        val lowNotes = listOf(
            scaleNotes.getOrElse(0) { kitRoot },
            scaleNotes.getOrElse(0) { kitRoot },
            scaleNotes.getOrElse(1) { kitRoot + 2 },
            scaleNotes.getOrElse(2) { kitRoot + 3 },
            scaleNotes.getOrElse(3) { kitRoot + 5 },
            scaleNotes.getOrElse(4) { kitRoot + 7 },
            scaleNotes.getOrElse(5) { kitRoot + 8 },
            scaleNotes.getOrElse(6) { kitRoot + 10 }
        )

        lowNotes.forEachIndexed { idx, note ->
            checked()
            val patch = if (idx == 1) {
                // Pad 2: Genre-specialized alternate root (staccato, accented 303, clipped drill, or tight log pocket)
                val (altDrive, altPunch, altDecay) = when (targetGenre) {
                    Sub808Genre.MIAMI_BASS, Sub808Genre.ELECTRO_808 -> Triple(0.08f, 3f, 0.42f)
                    Sub808Genre.ACID_303 -> Triple(0.08f, 2f, 0.65f)
                    Sub808Genre.TRAP_DRILL, Sub808Genre.PHONK_DRIFT -> Triple(0.12f, 4f, 0.58f)
                    Sub808Genre.AMAPIANO_LOG -> Triple(0.06f, 5f, 0.68f)
                    else -> Triple(0.14f, 4f, 0.64f)
                }
                val base = analogVariation(note, extraDrive = altDrive, extraPunch = altPunch, decayScale = altDecay)
                if (targetGenre == Sub808Genre.ACID_303) {
                    base.copy(
                        accent = (basePatch.accent + 0.25f).coerceIn(0f, 1f),
                        filterEnvSemi = (basePatch.filterEnvSemi + 8f).coerceIn(-24f, 36f)
                    )
                } else base
            } else {
                analogVariation(note)
            }
            val noteLabel = Sub808Synth.noteName(note)
            val label = if (idx == 1) "$prefix ALT $noteLabel" else "$prefix $noteLabel"
            val pcm = ShortArray(0)
            pads.add(KitPad(padIndex = idx, name = label, pcm = pcm, muteGroup = ChokeGroups.BASS, sub808Patch = patch))
        }

        val highNotes = scale.stabNotes(kitRoot, baseOctaveShift = 12)
        highNotes.forEachIndexed { offset, note ->
            checked()
            val padIdx = 8 + offset
            val isPocketGhost = offset == 3
            val effNote = if (isPocketGhost) scale.fifthNote(kitRoot).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE) else note
            val patch = analogVariation(
                effNote,
                extraDrive = if (offset == 2) 0.08f else if (isPocketGhost) -0.04f else 0.03f,
                extraPunch = if (offset == 1 || isPocketGhost) 3.0f else 0f,
                decayScale = if (isPocketGhost) 0.52f else 0.76f
            ).let {
                if (isPocketGhost) {
                    it.copy(
                        toneHz = (it.toneHz * 0.84f).coerceIn(180f, 12000f),
                        level = (it.level * 0.88f).coerceIn(0.45f, 0.95f)
                    )
                } else it
            }
            val label = if (isPocketGhost) "$prefix GHOST ${Sub808Synth.noteName(effNote)}" else "$prefix ${Sub808Synth.noteName(effNote)}"
            val pcm = ShortArray(0)
            pads.add(KitPad(padIndex = padIdx, name = label, pcm = pcm, muteGroup = ChokeGroups.BASS, sub808Patch = patch))
        }

        val rootLow = kitRoot.coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
        val halfStepHigh = (rootLow + 1).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
        val fifthLow = scale.fifthNote(kitRoot).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
        val seventhLow = (kitRoot + scale.intervals.last()).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
        val rootHigh = scale.octaveNote(kitRoot, 1).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
        val isDarkSlideGenre = targetGenre in setOf(
            Sub808Genre.TRAP_DRILL, Sub808Genre.PHONK_DRIFT,
            Sub808Genre.TECHNO_RUMBLE, Sub808Genre.BAILE_FUNK,
            Sub808Genre.SHATTA, Sub808Genre.JERSEY_CLUB
        )

        val slidePairs = listOf(
            Triple("SLD", fifthLow, rootLow),
            Triple("DRP", rootHigh, rootLow),
            Triple("RIS", rootLow, rootHigh),
            if (isDarkSlideGenre) Triple("SLD", halfStepHigh, rootLow) else Triple("SLD", seventhLow, rootLow)
        )

        slidePairs.forEachIndexed { offset, (tag, fromN, toN) ->
            checked()
            val padIdx = 12 + offset
            val curve = if (targetGenre in setOf(Sub808Genre.TRAP_DRILL, Sub808Genre.PHONK_DRIFT, Sub808Genre.SHATTA, Sub808Genre.BAILE_FUNK)) {
                GlideCurve.S_CURVE
            } else {
                GlideCurve.EXPONENTIAL
            }
            val (slideMinMs, slideMaxMs) = when (targetGenre) {
                Sub808Genre.ACID_303 -> 52.0 to 78.0
                Sub808Genre.AMAPIANO_LOG -> 55.0 to 95.0
                Sub808Genre.JERSEY_CLUB, Sub808Genre.DNB_ROLLER, Sub808Genre.UK_GARAGE -> 65.0 to 110.0
                Sub808Genre.TRAP_DRILL, Sub808Genre.PHONK_DRIFT -> if (offset == 3) 95.0 to 145.0 else 120.0 to 195.0
                Sub808Genre.DUB_REGGAE -> 125.0 to 210.0
                else -> 95.0 to 175.0
            }
            val minOctaveCutoff = (Sub808Synth.noteToHz(maxOf(fromN, toN)) * 2.2).toFloat()
            val slideAccent = if (targetGenre == Sub808Genre.ACID_303) (basePatch.accent + 0.16f).coerceIn(0f, 1f) else basePatch.accent
            val slideDrive = if (offset == 1 && targetGenre in setOf(Sub808Genre.TRAP_DRILL, Sub808Genre.PHONK_DRIFT)) {
                (basePatch.drive + 0.06f).coerceIn(0f, 1f)
            } else basePatch.drive
            val retainedKnock = if (fromN < toN) {
                if (targetGenre in setOf(Sub808Genre.TRAP_DRILL, Sub808Genre.PHONK_DRIFT, Sub808Genre.BAILE_FUNK)) {
                    (basePatch.punchSemi * 0.12f).coerceIn(0f, 2.5f)
                } else 0f
            } else {
                (basePatch.punchSemi * 0.32f).coerceIn(-12f, 10f)
            }
            val patch = basePatch.copy(
                rootNote = toN,
                toneHz = maxOf(basePatch.toneHz, minOctaveCutoff).coerceIn(150f, 12000f),
                drive = slideDrive,
                accent = slideAccent,
                punchSemi = retainedKnock,
                // Smooth octave jumps without extending small portamentos.
                glideMs = maxOf(random.nextDouble(slideMinMs, slideMaxMs).toFloat(),
                    (kotlin.math.abs(toN - fromN) * 3.5f).coerceAtMost(slideMaxMs.toFloat())),
                glideCurve = curve,
                glideFromNote = fromN
            )
            val label = "$tag ${Sub808Synth.noteName(fromN)}>${Sub808Synth.noteName(toN)}"
            val pcm = ShortArray(0)
            pads.add(KitPad(padIndex = padIdx, name = label, pcm = pcm, muteGroup = ChokeGroups.BASS, sub808Patch = patch))
        }

        checked()
        val validatedPads = pads.map { pad -> pad.copy(sub808Patch = pad.sub808Patch?.validated()) }
        return AudioRenderWorkers.render808Pads(validatedPads, activePadIndices, checked)
    }
}
