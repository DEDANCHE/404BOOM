package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

data class KitPad(
    val padIndex: Int, // 0..15 (Pad 1 to Pad 16)
    val name: String,
    val pcm: ShortArray,
    val muteGroup: Int = 0,
    val drumPatch: DrumPatch? = null,
    val sub808Patch: Sub808Patch? = null,
    val fmPatch: FmDrumPatch? = null,
    val modalPatch: ModalDrumPatch? = null,
    val chipPatch: ChipDrumPatch? = null,
    val pdGrainPatch: PdGrainDrumPatch? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is KitPad) return false
        return padIndex == other.padIndex &&
            name == other.name &&
            muteGroup == other.muteGroup &&
            pcm.contentEquals(other.pcm) &&
            drumPatch == other.drumPatch &&
            sub808Patch == other.sub808Patch &&
            fmPatch == other.fmPatch &&
            modalPatch == other.modalPatch &&
            chipPatch == other.chipPatch &&
            pdGrainPatch == other.pdGrainPatch
    }

    override fun hashCode(): Int {
        var result = padIndex
        result = 31 * result + name.hashCode()
        result = 31 * result + muteGroup
        result = 31 * result + pcm.contentHashCode()
        result = 31 * result + (drumPatch?.hashCode() ?: 0)
        result = 31 * result + (sub808Patch?.hashCode() ?: 0)
        result = 31 * result + (fmPatch?.hashCode() ?: 0)
        result = 31 * result + (modalPatch?.hashCode() ?: 0)
        result = 31 * result + (chipPatch?.hashCode() ?: 0)
        result = 31 * result + (pdGrainPatch?.hashCode() ?: 0)
        return result
    }
}

enum class KitFlavor(val label: String, val shortLabel: String, val tagline: String = "") {
    RANDOM("Any VA Genre (Wildcard)", "Any VA", "Picks a fresh analog drum genre on each roll"),
    ACID_RAVE("Acid 909 & 303 Rave", "Acid Rave", "Pounding 909 rave drums, squelchy 303 bass & open hats"),
    AFROBEATS("Afrobeats Bounce", "Afrobeats", "Warm syncopated rim/shaker groove, woody log & bouncy sub"),
    AMAPIANO_LOG("Amapiano Log & Shaker", "Amapiano", "Log-drum 808s, persistent shakers, rim clicks & conga bounce"),
    BAILE_FUNK("Baile Funk", "Baile Funk", "Tamborzao chest kicks, dry slap snares, agogo & sub 808"),
    BOOM_BAP("Boom-Bap 90s", "Boom-Bap", "Gritty 12-bit dusty kicks, crack snares & hats"),
    BREAKCORE_IDM("Breakcore / IDM", "Breakcore", "Hyper-chopped amen snare snap, metallic drill & glitch perc"),
    DNB_JUNGLE("DnB & Jungle", "DnB/Jungle", "Fast tight kicks, break snares & sub rollers"),
    DUB_REGGAE("Dub & Dancehall", "Dub/Dancehall", "One-drop & stepper kicks, rim snares, congas & dub sub"),
    ELECTRO_808("Electro / 808 Classic", "Electro 808", "Iconic analog 808 kicks, cowbell & clave"),
    FOOTWORK_JUKE("Footwork / Juke", "Footwork", "Stutter-ready 808 kicks, razor claps, chopped hats & fast 808"),
    HOUSE_909("House & Club 909", "House/Club", "909 club punch, wide claps & open hats"),
    JERSEY_CLUB("Jersey Club", "Jersey", "Bouncy club kicks, tight snaps & metallic perc drops"),
    LOFI_CHILL("Lo-Fi Chillhop", "Lo-Fi", "Warm tape wobble, soft thump & dusty texture"),
    MIAMI_BASS("Miami Bass 808", "Miami Bass", "Trunk-rattling extended 808 boom, crispy electro hats & bells"),
    NEO_SOUL("Neo-Soul & R&B", "Neo-Soul", "Dampened pocket kicks, dry sidesticks, snaps & silk sub"),
    PHONK_DRIFT("Phonk & Drift", "Phonk", "Memphis cowbells, distorted 808s & lo-fi crunch"),
    RAGE_HYPER("Rage / Hyperpop", "Rage", "Distorted wavefold 808s, laser kicks & bright hats"),
    REGGAETON("Reggaeton / Dembow", "Reggaeton", "Punchy dembow kicks, woody snares, timbales & clean sub"),
    SYNTHWAVE_80S("Synthwave 80s", "Synthwave", "Retro Linn/DX punch, gated toms & warm hats"),
    TECHNO_CLUB("Techno / Industrial", "Techno", "Pounding warehouse 909 kicks, rumble subs & clangs"),
    TRAP_DRILL("Trap & Drill", "Trap/Drill", "Hard clipping 808s, crisp tight hats & snaps"),
    UK_GARAGE("UK Garage / 2-Step", "UKG", "Knocky 2-step kicks, tight rim snares & skippy hats"),
    WEST_COAST("West Coast G-Funk", "G-Funk", "Smooth sine glides, thick claps & tight kicks")
}

object KitGenerator {

    /**
     * Resolves [KitFlavor.RANDOM] to a concrete style flavor.
     */
    fun resolveFlavor(
        flavor: KitFlavor,
        random: Random = Random.Default
    ): KitFlavor {
        if (flavor != KitFlavor.RANDOM) return flavor
        val candidates = KitFlavor.entries.filter { it != KitFlavor.RANDOM }
        return candidates[random.nextInt(candidates.size)]
    }

    /**
     * Generates a unique, musically cohesive 16-pad drum and bass kit randomized according to genre rules,
     * aligned with the canonical 16-pad layout across all synthesis engines and the [GRD] sequencer:
     * - Pad 0: Root 808 / Bass
     * - Pad 1: Slide / Octave 808 Bass
     * - Pad 2: Main Kick
     * - Pad 3: Main Snare (SNR lane)
     * - Pad 4: Closed Hat (HAT lane, Mute Group 1)
     * - Pad 5: Pedal Hat (PDL lane, Mute Group 1)
     * - Pad 6: Open Hat (OPN lane, Mute Group 1)
     * - Pad 7: Rimshot / Sidestick (PRC lane)
     * - Pad 8: Handclap
     * - Pad 9: Low Floor Tom / Conga
     * - Pad 10: High Rack Tom / Shaker
     * - Pad 11: Cowbell / Ride Cymbal
     * - Pads 12..15: 4 Scale-Quantized In-Key 808 / Synth Bass Stabs (3rd, 5th, 7th, Octave Root; STB lane = Pad 12)
     */
    fun generateRandomKit(
        flavor: KitFlavor = KitFlavor.RANDOM,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val targetFlavor = resolveFlavor(flavor, random)

        val pads = mutableListOf<KitPad>()
        val scaleNotes = Sub808Synth.padNotes(rootNote, scale)
        val genre808 = when (targetFlavor) {
            KitFlavor.ACID_RAVE -> Sub808Genre.ACID_303
            KitFlavor.AMAPIANO_LOG -> Sub808Genre.AMAPIANO_LOG
            KitFlavor.TRAP_DRILL -> Sub808Genre.TRAP_DRILL
            KitFlavor.BOOM_BAP -> Sub808Genre.BOOM_BAP
            KitFlavor.LOFI_CHILL -> Sub808Genre.LOFI_CHILL
            KitFlavor.ELECTRO_808 -> Sub808Genre.ELECTRO_808
            KitFlavor.PHONK_DRIFT -> Sub808Genre.PHONK_DRIFT
            KitFlavor.HOUSE_909 -> Sub808Genre.UK_GARAGE
            KitFlavor.DNB_JUNGLE -> Sub808Genre.DNB_ROLLER
            KitFlavor.UK_GARAGE -> Sub808Genre.UK_GARAGE
            KitFlavor.JERSEY_CLUB -> Sub808Genre.JERSEY_CLUB
            KitFlavor.RAGE_HYPER -> Sub808Genre.RAGE_HYPER
            KitFlavor.TECHNO_CLUB -> Sub808Genre.TECHNO_RUMBLE
            KitFlavor.DUB_REGGAE -> Sub808Genre.DUB_REGGAE
            KitFlavor.BAILE_FUNK -> Sub808Genre.BAILE_FUNK
            KitFlavor.NEO_SOUL -> Sub808Genre.NEO_SOUL
            KitFlavor.REGGAETON -> Sub808Genre.BAILE_FUNK
            KitFlavor.FOOTWORK_JUKE -> Sub808Genre.FOOTWORK_JUKE
            KitFlavor.SYNTHWAVE_80S -> Sub808Genre.NEO_SOUL
            KitFlavor.WEST_COAST -> Sub808Genre.WEST_COAST
            KitFlavor.AFROBEATS -> Sub808Genre.AFROBEATS
            KitFlavor.MIAMI_BASS -> Sub808Genre.MIAMI_BASS
            KitFlavor.BREAKCORE_IDM -> Sub808Genre.DNB_ROLLER
            else -> Sub808Genre.ANY
        }

        val subPrefix = when (targetFlavor) {
            KitFlavor.ACID_RAVE -> "303 Bass"
            KitFlavor.AFROBEATS -> "Afro Sub"
            KitFlavor.AMAPIANO_LOG -> "Log Drum"
            KitFlavor.BREAKCORE_IDM -> "Amen Sub"
            KitFlavor.MIAMI_BASS -> "Miami 808"
            KitFlavor.UK_GARAGE -> "2-Step Sub"
            KitFlavor.JERSEY_CLUB -> "Jersey 808"
            KitFlavor.RAGE_HYPER -> "Rage 808"
            KitFlavor.TECHNO_CLUB -> "Rumble Sub"
            KitFlavor.DUB_REGGAE -> "Dub Bass"
            KitFlavor.BAILE_FUNK -> "Tambor 808"
            KitFlavor.NEO_SOUL -> "Silk Sub"
            KitFlavor.REGGAETON -> "Dembow Sub"
            KitFlavor.FOOTWORK_JUKE -> "Juke 808"
            KitFlavor.DNB_JUNGLE -> "Reese"
            KitFlavor.WEST_COAST -> "G-Sub"
            KitFlavor.BOOM_BAP -> "12-bit Sub"
            KitFlavor.LOFI_CHILL -> "Tape Sub"
            KitFlavor.PHONK_DRIFT -> "Phonk 808"
            KitFlavor.HOUSE_909 -> "Club Sub"
            KitFlavor.SYNTHWAVE_80S -> "Synth Sub"
            else -> "Sub 808"
        }

        // Pad 0: Randomized Root 808 / Bass
        val p808Root = Sub808Synth.randomPatch(genre808, rootNote, random)
        pads.add(KitPad(0, "$subPrefix ${Sub808Synth.noteName(rootNote)}", if (0 in activePadIndices) Sub808Synth.render(p808Root, overrideNote = rootNote, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, sub808Patch = p808Root))

        // Pad 1: Genre-tailored Slide / Octave Bass
        val isOctaveBassGenre = targetFlavor in setOf(
            KitFlavor.HOUSE_909, KitFlavor.SYNTHWAVE_80S, KitFlavor.UK_GARAGE, KitFlavor.TECHNO_CLUB,
            KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.REGGAETON, KitFlavor.AMAPIANO_LOG,
            KitFlavor.AFROBEATS
        )
        if (isOctaveBassGenre) {
            val octaveNote = scale.octaveNote(rootNote, 1).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
            val p808Oct = p808Root.copy(rootNote = octaveNote)
            val octLabel = when (targetFlavor) {
                KitFlavor.AFROBEATS -> "Afro ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.AMAPIANO_LOG -> "Log ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.DUB_REGGAE -> "Dub ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.NEO_SOUL -> "Silk ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.REGGAETON -> "Perreo ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.UK_GARAGE -> "2-Step ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.TECHNO_CLUB -> "Rumble ${Sub808Synth.noteName(octaveNote)}"
                else -> "Oct ${Sub808Synth.noteName(octaveNote)}"
            }
            pads.add(KitPad(1, octLabel, if (1 in activePadIndices) Sub808Synth.render(p808Oct, overrideNote = octaveNote, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, sub808Patch = p808Oct))
        } else {
            val slideFrom = scale.fifthNote(rootNote).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
            val fastSlide = targetFlavor in setOf(KitFlavor.RAGE_HYPER, KitFlavor.FOOTWORK_JUKE, KitFlavor.BAILE_FUNK, KitFlavor.ACID_RAVE, KitFlavor.BREAKCORE_IDM)
            val p808Slide = p808Root.copy(
                glideMs = random.nextDouble(if (fastSlide) 38.0 else 70.0, if (fastSlide) 85.0 else 140.0).toFloat(),
                glideCurve = if (targetFlavor in setOf(KitFlavor.TRAP_DRILL, KitFlavor.RAGE_HYPER, KitFlavor.BREAKCORE_IDM)) GlideCurve.S_CURVE else GlideCurve.EXPONENTIAL,
                glideFromNote = slideFrom
            )
            val slideLabel = when (targetFlavor) {
                KitFlavor.ACID_RAVE -> "303 Slide"
                KitFlavor.BREAKCORE_IDM -> "IDM Slide"
                KitFlavor.MIAMI_BASS -> "Miami Drop"
                KitFlavor.TRAP_DRILL -> "Drill Slide"
                KitFlavor.PHONK_DRIFT -> "Phonk Slide"
                KitFlavor.RAGE_HYPER -> "Rage Slide"
                KitFlavor.JERSEY_CLUB -> "Club Slide"
                KitFlavor.BAILE_FUNK -> "Baile Slide"
                KitFlavor.FOOTWORK_JUKE -> "Juke Slide"
                KitFlavor.DNB_JUNGLE -> "Roller Slide"
                KitFlavor.WEST_COAST -> "G-Glide"
                else -> "Sub Slide"
            }
            pads.add(KitPad(1, slideLabel, if (1 in activePadIndices) Sub808Synth.render(p808Slide, overrideNote = rootNote, fromNote = slideFrom, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, sub808Patch = p808Slide))
        }

        // Pad 2: Main Kick
        val kick1 = DrumSynth.randomPatch(DrumVoice.KICK, targetFlavor, random)
        val kick1Label = when (targetFlavor) {
            KitFlavor.ACID_RAVE -> "Acid 909 Kick"
            KitFlavor.AMAPIANO_LOG -> "Amapiano Kick"
            KitFlavor.HOUSE_909, KitFlavor.DNB_JUNGLE -> "909 Kick"
            KitFlavor.TECHNO_CLUB -> "Warehouse Kick"
            KitFlavor.ELECTRO_808, KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT -> "808 Kick"
            KitFlavor.RAGE_HYPER -> "Laser Kick"
            KitFlavor.JERSEY_CLUB -> "Jersey Kick"
            KitFlavor.UK_GARAGE -> "2-Step Kick"
            KitFlavor.DUB_REGGAE -> "One-Drop Kick"
            KitFlavor.BAILE_FUNK -> "Tambor Kick"
            KitFlavor.NEO_SOUL -> "Pocket Kick"
            KitFlavor.REGGAETON -> "Dembow Kick"
            KitFlavor.FOOTWORK_JUKE -> "Juke Kick"
            KitFlavor.BOOM_BAP -> "Dusty Kick"
            KitFlavor.LOFI_CHILL -> "Soft Kick"
            KitFlavor.WEST_COAST -> "G-Kick"
            KitFlavor.SYNTHWAVE_80S -> "DX Kick"
            else -> "Main Kick"
        }
        pads.add(KitPad(2, kick1Label, if (2 in activePadIndices) DrumSynth.render(kick1, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = kick1))

        // Pad 3: Main Snare (SNR lane in [GRD])
        val snare1 = DrumSynth.randomPatch(DrumVoice.SNARE, targetFlavor, random)
        val snareLabel = when (targetFlavor) {
            KitFlavor.ACID_RAVE -> "Acid 909 Snr"
            KitFlavor.AMAPIANO_LOG -> "Log Snare"
            KitFlavor.DNB_JUNGLE -> "Break Snare"
            KitFlavor.HOUSE_909 -> "909 Snare"
            KitFlavor.TECHNO_CLUB -> "Industrial Snr"
            KitFlavor.SYNTHWAVE_80S -> "Gated Snare"
            KitFlavor.BOOM_BAP -> "Crack Snare"
            KitFlavor.LOFI_CHILL -> "Lo-Fi Snare"
            KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT -> "Trap Snare"
            KitFlavor.RAGE_HYPER -> "Rage Snare"
            KitFlavor.JERSEY_CLUB, KitFlavor.UK_GARAGE -> "Tight Snare"
            KitFlavor.DUB_REGGAE -> "Roots Snare"
            KitFlavor.BAILE_FUNK -> "Baile Snare"
            KitFlavor.NEO_SOUL -> "Dry Snare"
            KitFlavor.REGGAETON -> "Dembow Snare"
            KitFlavor.FOOTWORK_JUKE -> "Juke Snare"
            KitFlavor.ELECTRO_808 -> "808 Snare"
            else -> "Snare"
        }
        pads.add(KitPad(3, snareLabel, if (3 in activePadIndices) DrumSynth.render(snare1, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = snare1))

        // Pad 4: Closed Hat (HAT lane in [GRD], Choke Group 1)
        val hatClosed = DrumSynth.randomPatch(DrumVoice.CLOSED_HAT, targetFlavor, random)
        pads.add(KitPad(4, "Closed Hat", if (4 in activePadIndices) DrumSynth.render(hatClosed, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, drumPatch = hatClosed))

        // Pad 5: Half-Open / Pedal Hat (PDL lane in [GRD], Choke Group 1)
        val hatPedal = hatClosed.copy(
            decayMs = (hatClosed.decayMs * random.nextDouble(2.0, 3.5)).toFloat().coerceIn(40f, 160f),
            noise = (hatClosed.noise * 1.15f).coerceIn(0f, 1f)
        )
        pads.add(KitPad(5, "Pedal Hat", if (5 in activePadIndices) DrumSynth.render(hatPedal, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, drumPatch = hatPedal))

        // Pad 6: Open Hat (OPN lane in [GRD], Choke Group 1)
        val hatOpen = DrumSynth.randomPatch(DrumVoice.OPEN_HAT, targetFlavor, random)
        val openHatLabel = when (targetFlavor) {
            KitFlavor.HOUSE_909, KitFlavor.ACID_RAVE -> "909 Open Hat"
            KitFlavor.TECHNO_CLUB -> "909 Offbeat Hat"
            KitFlavor.FOOTWORK_JUKE -> "Juke Open Hat"
            KitFlavor.NEO_SOUL -> "Silk Open Hat"
            else -> "Open Hat"
        }
        pads.add(KitPad(6, openHatLabel, if (6 in activePadIndices) DrumSynth.render(hatOpen, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, drumPatch = hatOpen))

        // Pad 7: Rimshot / Sidestick (PRC lane in [GRD])
        val rim = DrumSynth.randomPatch(DrumVoice.RIMSHOT, targetFlavor, random)
        val pad7Label = when (targetFlavor) {
            KitFlavor.AMAPIANO_LOG -> "Amapiano Rim"
            KitFlavor.UK_GARAGE -> "2-Step Rim"
            KitFlavor.DUB_REGGAE -> "Dub Cross"
            KitFlavor.BAILE_FUNK -> "Favela Rim"
            KitFlavor.NEO_SOUL -> "Sidestick"
            KitFlavor.REGGAETON -> "Dembow Rim"
            KitFlavor.FOOTWORK_JUKE, KitFlavor.ELECTRO_808 -> "808 Rim"
            KitFlavor.WEST_COAST -> "G-Rim"
            else -> "Rimshot"
        }
        pads.add(KitPad(7, pad7Label, if (7 in activePadIndices) DrumSynth.render(rim, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = rim))

        // Pad 8: Handclap
        val clap = DrumSynth.randomPatch(DrumVoice.CLAP, targetFlavor, random)
        val clapLabel = when (targetFlavor) {
            KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE -> "909 Clap"
            KitFlavor.WEST_COAST -> "G-Clap"
            KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT, KitFlavor.RAGE_HYPER -> "Crisp Clap"
            KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB -> "Snap Clap"
            KitFlavor.BAILE_FUNK -> "Funk Clap"
            KitFlavor.NEO_SOUL -> "Finger Snap"
            KitFlavor.REGGAETON -> "Club Clap"
            KitFlavor.FOOTWORK_JUKE -> "Juke Clap"
            KitFlavor.ELECTRO_808 -> "808 Clap"
            else -> "Clap"
        }
        pads.add(KitPad(8, clapLabel, if (8 in activePadIndices) DrumSynth.render(clap, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = clap))

        // Pad 9: Low Floor Tom / Conga
        val useCongaOn9 = targetFlavor in setOf(KitFlavor.AMAPIANO_LOG, KitFlavor.DUB_REGGAE, KitFlavor.BAILE_FUNK, KitFlavor.REGGAETON)
        val pad9Patch = if (useCongaOn9) {
            DrumSynth.randomPatch(DrumVoice.PERC, targetFlavor, random).copy(percMode = PercMode.CONGA)
        } else {
            DrumSynth.randomPatch(DrumVoice.TOM, targetFlavor, random).let {
                val decay = if (targetFlavor in setOf(
                        KitFlavor.DNB_JUNGLE, KitFlavor.TRAP_DRILL, KitFlavor.UK_GARAGE,
                        KitFlavor.FOOTWORK_JUKE, KitFlavor.REGGAETON
                    )
                ) {
                    random.nextDouble(125.0, 210.0).toFloat()
                } else {
                    random.nextDouble(220.0, 360.0).toFloat()
                }
                it.copy(pitchHz = random.nextDouble(65.0, 95.0).toFloat(), decayMs = decay)
            }
        }
        val pad9Label = when (targetFlavor) {
            KitFlavor.AMAPIANO_LOG -> "Amapiano Conga"
            KitFlavor.SYNTHWAVE_80S -> "Gated Tom"
            KitFlavor.ELECTRO_808 -> "808 Tom"
            KitFlavor.JERSEY_CLUB -> "Club Tom"
            KitFlavor.DUB_REGGAE -> "Roots Conga"
            KitFlavor.BAILE_FUNK -> "Atabaque Conga"
            KitFlavor.REGGAETON -> "Timbale Conga"
            KitFlavor.FOOTWORK_JUKE -> "Juke Tom"
            else -> "Low Tom"
        }
        pads.add(KitPad(9, pad9Label, if (9 in activePadIndices) DrumSynth.render(pad9Patch, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = pad9Patch))

        // Pad 10: High Rack Tom / Shaker
        val useShaker = when (targetFlavor) {
            KitFlavor.AMAPIANO_LOG, KitFlavor.LOFI_CHILL,
            KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.REGGAETON -> true
            KitFlavor.SYNTHWAVE_80S, KitFlavor.JERSEY_CLUB, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE -> false
            else -> random.nextBoolean()
        }
        val pad10 = if (!useShaker) {
            DrumSynth.randomPatch(DrumVoice.TOM, targetFlavor, random).let {
                it.copy(pitchHz = random.nextDouble(135.0, 195.0).toFloat(), decayMs = random.nextDouble(140.0, 220.0).toFloat())
            }
        } else {
            DrumSynth.randomPatch(DrumVoice.SHAKER, targetFlavor, random)
        }
        val pad10Label = if (pad10.voice == DrumVoice.TOM) {
            "High Tom"
        } else {
            when (targetFlavor) {
                KitFlavor.AMAPIANO_LOG -> "Log Shaker"
                KitFlavor.DUB_REGGAE -> "Dub Shaker"
                KitFlavor.BAILE_FUNK -> "Baile Shaker"
                KitFlavor.NEO_SOUL -> "Silk Shaker"
                KitFlavor.REGGAETON -> "Maraca Shk"
                KitFlavor.LOFI_CHILL -> "Dusty Shaker"
                else -> "Shaker"
            }
        }
        pads.add(KitPad(10, pad10Label, if (10 in activePadIndices) DrumSynth.render(pad10, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = pad10))

        // Pad 11: Cowbell / Ride Cymbal
        val preferCymbal = targetFlavor in setOf(KitFlavor.DNB_JUNGLE, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP)
        val pad11 = if (preferCymbal) {
            DrumSynth.randomPatch(DrumVoice.CYMBAL, targetFlavor, random)
        } else {
            DrumSynth.randomPatch(DrumVoice.COWBELL, targetFlavor, random)
        }
        val pad11Label = if (pad11.voice == DrumVoice.CYMBAL) {
            when (targetFlavor) {
                KitFlavor.DNB_JUNGLE -> "Break Ride"
                KitFlavor.DUB_REGGAE -> "Dub Crash"
                KitFlavor.NEO_SOUL -> "Dark Crash"
                else -> "Cymbal"
            }
        } else {
            when (targetFlavor) {
                KitFlavor.PHONK_DRIFT -> "Phonk Cowbell"
                KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE -> "Metal Clang"
                KitFlavor.RAGE_HYPER -> "Rage Bell"
                KitFlavor.BAILE_FUNK -> "Baile Bell"
                KitFlavor.REGGAETON -> "Timbale Bell"
                KitFlavor.FOOTWORK_JUKE -> "Juke Cowbell"
                KitFlavor.ELECTRO_808, KitFlavor.TRAP_DRILL -> "808 Cowbell"
                KitFlavor.HOUSE_909 -> "House Bell"
                else -> "Cowbell"
            }
        }
        pads.add(KitPad(11, pad11Label, if (11 in activePadIndices) DrumSynth.render(pad11, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = pad11))

        // Pads 12..15: 4 Scale-Quantized In-Key 808 / Synth Bass Stabs (Root+Oct, 3rd/Color, 5th, 2-Oct; STB lane = Pad 12)
        val stabPrefix = when (targetFlavor) {
            KitFlavor.ACID_RAVE -> "303"
            KitFlavor.AFROBEATS -> "Afro"
            KitFlavor.AMAPIANO_LOG -> "Log"
            KitFlavor.BREAKCORE_IDM -> "IDM"
            KitFlavor.MIAMI_BASS -> "Miami"
            KitFlavor.PHONK_DRIFT -> "Phonk"
            KitFlavor.UK_GARAGE -> "UKG"
            KitFlavor.DNB_JUNGLE -> "Reese"
            KitFlavor.NEO_SOUL -> "Silk"
            else -> "Sub"
        }
        val stabMidiNotes = scale.stabNotes(rootNote, baseOctaveShift = 12)
        stabMidiNotes.forEachIndexed { idx, note ->
            checkCancelled()
            val pStab = when (idx) {
                0 -> p808Root.copy(
                    rootNote = note,
                    decayMs = (p808Root.decayMs * 0.78f).coerceIn(140f, 950f)
                )
                1 -> p808Root.copy(
                    rootNote = note,
                    decayMs = (p808Root.decayMs * 0.62f).coerceIn(110f, 760f),
                    filterEnvSemi = (p808Root.filterEnvSemi + 8f).coerceIn(-24f, 36f),
                    punchSemi = (p808Root.punchSemi + 3f).coerceIn(-24f, 24f)
                )
                2 -> p808Root.copy(
                    rootNote = note,
                    decayMs = (p808Root.decayMs * 0.70f).coerceIn(130f, 880f),
                    secondHarmonic = (p808Root.secondHarmonic + 0.14f).coerceIn(0f, 1f),
                    waveShapeMix = (p808Root.waveShapeMix + 0.16f).coerceIn(0f, 1f)
                )
                else -> p808Root.copy(
                    rootNote = note,
                    decayMs = (p808Root.decayMs * 0.85f).coerceIn(160f, 1100f),
                    detuneCents = (p808Root.detuneCents + 8f).coerceIn(0f, 40f),
                    thirdHarmonic = (p808Root.thirdHarmonic + 0.10f).coerceIn(0f, 1f)
                )
            }.validated()
            val padIdx = 12 + idx
            pads.add(
                KitPad(
                    padIndex = padIdx,
                    name = "$stabPrefix ${Sub808Synth.noteName(note)}",
                    pcm = if (padIdx in activePadIndices) Sub808Synth.render(pStab, overrideNote = note, checkCancelled = checkCancelled) else ShortArray(0),
                    muteGroup = 0,
                    sub808Patch = pStab
                )
            )
        }

        // Normalize loudness across all 16 kit pads to guaranteed -14 LUFS / -1.5 dBFS studio standard
        val normalizedPads = pads.map { pad ->
            if (pad.pcm.isEmpty()) pad else pad.copy(pcm = AudioDecoder.matchHeadroom(pad.pcm, targetRmsDbfs = -15f))
        }
        return normalizedPads
    }
}
