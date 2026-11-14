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
    DEFAULT("Studio Standard", "Standard", "Balanced punchy studio drums & clean sub"),
    BAILE_FUNK("Baile Funk", "Baile Funk", "Tamborzao chest kicks, dry slap snares, agogo & sub 808"),
    BOOM_BAP("Boom-Bap 90s", "Boom-Bap", "Gritty 12-bit dusty kicks, crack snares & hats"),
    DNB_JUNGLE("DnB & Jungle", "DnB/Jungle", "Fast tight kicks, break snares & sub rollers"),
    DUB_REGGAE("Dub & Dancehall", "Dub/Dancehall", "One-drop & stepper kicks, rim snares, congas & dub sub"),
    ELECTRO_808("Electro / 808 Classic", "Electro 808", "Iconic analog 808 kicks, cowbell & clave"),
    FOOTWORK_JUKE("Footwork / Juke", "Footwork", "Stutter-ready 808 kicks, razor claps, chopped hats & fast 808"),
    HOUSE_909("House & Club 909", "House/Club", "909 club punch, wide claps & open hats"),
    JERSEY_CLUB("Jersey Club", "Jersey", "Bouncy club kicks, tight snaps & metallic perc drops"),
    LOFI_CHILL("Lo-Fi Chillhop", "Lo-Fi", "Warm tape wobble, soft thump & dusty texture"),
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
     * Generates a 16-pad kit tailored to a specific musical flavor and scale.
     */
    fun generateKit(
        flavor: KitFlavor = KitFlavor.DEFAULT,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        randomize: Boolean = false,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        if (randomize || flavor == KitFlavor.RANDOM) {
            return generateRandomKit(flavor = flavor, rootNote = rootNote, scale = scale, checkCancelled = checkCancelled)
        }
        val pads = mutableListOf<KitPad>()
        val scaleNotes = Sub808Synth.padNotes(rootNote, scale)

        when (flavor) {
            KitFlavor.TRAP_DRILL -> {
                // Pad 0: Punchy Drill 808 Root
                val p808Root = Sub808Patch(rootNote = rootNote, drive = 0.55f, driveCharacter = DriveCharacter.WAVEFOLD,
                    subProtect = true, clickType = Sub808Click.ANALOG_TICK, clickLevel = 0.6f, transientPunch = 0.3f)
                pads.add(KitPad(0, "Drill 808 ${Sub808Synth.noteName(rootNote)}", Sub808Synth.render(p808Root, overrideNote = rootNote, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = p808Root))

                // Pad 1: Drill Slide 808
                val slideFrom = scaleNotes.getOrElse(4) { rootNote + 7 }
                val p808Slide = p808Root.copy(glideMs = 110f, glideCurve = GlideCurve.S_CURVE, glideFromNote = slideFrom)
                pads.add(KitPad(1, "Drill Slide", Sub808Synth.render(p808Slide, overrideNote = rootNote, fromNote = slideFrom, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = p808Slide))

                // Pad 2: Clipped Kick
                val kick = DrumPatch(DrumVoice.KICK, pitchHz = 58f, decayMs = 150f, sweep = 0.88f, noise = 0.04f, toneHz = 3500f, drive = 0.45f, attackMs = 0.4f, transientPunch = 0.4f)
                pads.add(KitPad(2, "Drill Kick", DrumSynth.render(kick, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = kick))

                // Pad 3: Snappy Trap Snare
                val snare = DrumPatch(DrumVoice.SNARE, pitchHz = 210f, decayMs = 130f, sweep = 0.25f, noise = 0.80f, toneHz = 9500f, drive = 0.25f, attackMs = 0.4f, snareSnappy = 0.85f)
                pads.add(KitPad(3, "Trap Snare", DrumSynth.render(snare, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = snare))

                // Pad 4: Trap Rimshot
                val rim = DrumPatch(DrumVoice.RIMSHOT, pitchHz = 420f, decayMs = 65f, sweep = 0.20f, noise = 0.20f, toneHz = 5500f, drive = 0.20f, attackMs = 0.2f)
                pads.add(KitPad(4, "Drill Rim", DrumSynth.render(rim, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = rim))

                // Pad 5: Closed Hat (Choke Group 1)
                val hatClosed = DrumPatch(DrumVoice.CLOSED_HAT, pitchHz = 420f, decayMs = 25f, sweep = 0f, noise = 0.35f, toneHz = 16000f, drive = 0.10f)
                pads.add(KitPad(5, "Closed Hat", DrumSynth.render(hatClosed, checkCancelled = checkCancelled), muteGroup = 1, drumPatch = hatClosed))

                // Pad 6: Roll Hat (Choke Group 1)
                val hatRoll = hatClosed.copy(decayMs = 45f, drive = 0.15f)
                pads.add(KitPad(6, "Roll Hat", DrumSynth.render(hatRoll, checkCancelled = checkCancelled), muteGroup = 1, drumPatch = hatRoll))

                // Pad 7: Open Hat (Choke Group 1)
                val hatOpen = DrumPatch(DrumVoice.OPEN_HAT, pitchHz = 400f, decayMs = 280f, sweep = 0f, noise = 0.50f, toneHz = 16000f, drive = 0.15f)
                pads.add(KitPad(7, "Open Hat", DrumSynth.render(hatOpen, checkCancelled = checkCancelled), muteGroup = 1, drumPatch = hatOpen))

                // Pad 8: Drill Clap
                val clap = DrumPatch(DrumVoice.CLAP, pitchHz = 340f, decayMs = 130f, sweep = 0f, noise = 0.95f, toneHz = 7500f, drive = 0.20f)
                pads.add(KitPad(8, "Trap Clap", DrumSynth.render(clap, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = clap))

                // Pad 9: Trap Shaker
                val shaker = DrumPatch(DrumVoice.SHAKER, pitchHz = 9500f, decayMs = 70f, sweep = 0f, noise = 0.98f, toneHz = 15000f, drive = 0.08f)
                pads.add(KitPad(9, "Trap Shaker", DrumSynth.render(shaker, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = shaker))

                // Pad 10: Perc Wood
                val perc = DrumPatch(DrumVoice.PERC, pitchHz = 520f, decayMs = 120f, sweep = 0.60f, noise = 0.04f, toneHz = 4200f, drive = 0.25f)
                pads.add(KitPad(10, "Trap Perc", DrumSynth.render(perc, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = perc))

                // Pad 11: Crash Cymbal
                val cymbal = DrumPatch(DrumVoice.CYMBAL, pitchHz = 4500f, decayMs = 520f, sweep = 0.02f, noise = 0.70f, toneHz = 15000f, drive = 0.18f)
                pads.add(KitPad(11, "Crash", DrumSynth.render(cymbal, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = cymbal))

                // Pads 12-15: Scale-quantized in-key 808 notes
                listOf(2, 3, 4, 7).forEachIndexed { idx, scaleIdx ->
                    val note = scaleNotes.getOrElse(scaleIdx) { rootNote + scaleIdx }
                    val pNote = p808Root.copy(rootNote = note)
                    pads.add(KitPad(12 + idx, "808 ${Sub808Synth.noteName(note)}", Sub808Synth.render(pNote, overrideNote = note, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = pNote))
                }
            }

            KitFlavor.BOOM_BAP -> {
                // SP-1200 Vintage 12-bit punch
                val vm = VintageMode.VINTAGE_12BIT
                val p808 = Sub808Patch(rootNote = rootNote, attackMs = 12f, decayMs = 950f, drive = 0.20f, toneHz = 1200f, vintageMode = vm, subProtect = true)
                pads.add(KitPad(0, "12-bit Sub ${Sub808Synth.noteName(rootNote)}", Sub808Synth.render(p808, overrideNote = rootNote, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = p808))

                val sub5th = scaleNotes.getOrElse(4) { rootNote + 7 }
                val p808_5th = p808.copy(rootNote = sub5th)
                pads.add(KitPad(1, "12-bit Sub ${Sub808Synth.noteName(sub5th)}", Sub808Synth.render(p808_5th, overrideNote = sub5th, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = p808_5th))

                val kick = DrumPatch(DrumVoice.KICK, pitchHz = 52f, decayMs = 210f, sweep = 0.65f, noise = 0.05f, toneHz = 1800f, drive = 0.30f, vintageMode = vm, transientPunch = 0.3f)
                pads.add(KitPad(2, "Boom Kick", DrumSynth.render(kick, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = kick))

                val snare = DrumPatch(DrumVoice.SNARE, pitchHz = 185f, decayMs = 160f, sweep = 0.20f, noise = 0.80f, toneHz = 8500f, drive = 0.25f, vintageMode = vm, snareSnappy = 0.6f)
                pads.add(KitPad(3, "Fat Snare", DrumSynth.render(snare, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = snare))

                val rim = DrumPatch(DrumVoice.RIMSHOT, pitchHz = 360f, decayMs = 70f, sweep = 0.15f, noise = 0.20f, toneHz = 4800f, drive = 0.15f, vintageMode = vm)
                pads.add(KitPad(4, "Rimshot", DrumSynth.render(rim, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = rim))

                val hatC = DrumPatch(DrumVoice.CLOSED_HAT, pitchHz = 360f, decayMs = 38f, sweep = 0f, noise = 0.35f, toneHz = 12000f, drive = 0.15f, vintageMode = vm, analogDrift = 0.3f)
                pads.add(KitPad(5, "12-bit Hat", DrumSynth.render(hatC, checkCancelled = checkCancelled), muteGroup = 1, drumPatch = hatC))

                val hatP = hatC.copy(decayMs = 80f)
                pads.add(KitPad(6, "Loose Hat", DrumSynth.render(hatP, checkCancelled = checkCancelled), muteGroup = 1, drumPatch = hatP))

                val hatO = DrumPatch(DrumVoice.OPEN_HAT, pitchHz = 350f, decayMs = 240f, sweep = 0f, noise = 0.45f, toneHz = 13000f, drive = 0.15f, vintageMode = vm)
                pads.add(KitPad(7, "Open Hat", DrumSynth.render(hatO, checkCancelled = checkCancelled), muteGroup = 1, drumPatch = hatO))

                val clap = DrumPatch(DrumVoice.CLAP, pitchHz = 320f, decayMs = 140f, sweep = 0f, noise = 0.90f, toneHz = 6500f, drive = 0.15f, vintageMode = vm)
                pads.add(KitPad(8, "Vinyl Clap", DrumSynth.render(clap, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = clap))

                val tomL = DrumPatch(DrumVoice.TOM, pitchHz = 80f, decayMs = 260f, sweep = 0.45f, noise = 0.03f, toneHz = 2200f, drive = 0.20f, vintageMode = vm)
                pads.add(KitPad(9, "Low Tom", DrumSynth.render(tomL, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = tomL))

                val tomH = DrumPatch(DrumVoice.TOM, pitchHz = 150f, decayMs = 180f, sweep = 0.35f, noise = 0.03f, toneHz = 3500f, drive = 0.15f, vintageMode = vm)
                pads.add(KitPad(10, "Hi Tom", DrumSynth.render(tomH, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = tomH))

                val cowbell = DrumPatch(DrumVoice.COWBELL, pitchHz = 560f, decayMs = 85f, sweep = 0.02f, noise = 0.01f, toneHz = 7500f, drive = 0.20f, bellDamping = 0.5f, vintageMode = vm)
                pads.add(KitPad(11, "Wood Bell", DrumSynth.render(cowbell, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = cowbell))

                val perc = DrumPatch(DrumVoice.PERC, pitchHz = 480f, decayMs = 110f, sweep = 0.50f, noise = 0.04f, toneHz = 3200f, drive = 0.20f, vintageMode = vm)
                pads.add(KitPad(12, "Perc Block", DrumSynth.render(perc, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = perc))

                val shaker = DrumPatch(DrumVoice.SHAKER, pitchHz = 8000f, decayMs = 85f, sweep = 0f, noise = 0.95f, toneHz = 12000f, drive = 0.05f, vintageMode = vm)
                pads.add(KitPad(13, "Shaker", DrumSynth.render(shaker, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = shaker))

                val cymbal = DrumPatch(DrumVoice.CYMBAL, pitchHz = 4200f, decayMs = 450f, sweep = 0.01f, noise = 0.55f, toneHz = 11000f, drive = 0.15f, vintageMode = vm)
                pads.add(KitPad(14, "Cymbal", DrumSynth.render(cymbal, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = cymbal))

                val subNote3 = scaleNotes.getOrElse(2) { rootNote + 3 }
                val p808_3rd = p808.copy(rootNote = subNote3)
                pads.add(KitPad(15, "12-bit Sub ${Sub808Synth.noteName(subNote3)}", Sub808Synth.render(p808_3rd, overrideNote = subNote3, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = p808_3rd))
            }

            KitFlavor.LOFI_CHILL -> {
                val vm = VintageMode.LOFI_8BIT
                val p808 = Sub808Patch(rootNote = rootNote, attackMs = 18f, decayMs = 1100f, drive = 0.15f, toneHz = 600f, vintageMode = vm, subProtect = true)
                pads.add(KitPad(0, "Lofi Sub ${Sub808Synth.noteName(rootNote)}", Sub808Synth.render(p808, overrideNote = rootNote, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = p808))

                val sub5th = scaleNotes.getOrElse(4) { rootNote + 7 }
                val p808_5th = p808.copy(rootNote = sub5th)
                pads.add(KitPad(1, "Lofi Sub ${Sub808Synth.noteName(sub5th)}", Sub808Synth.render(p808_5th, overrideNote = sub5th, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = p808_5th))

                val kick = DrumPatch(DrumVoice.KICK, pitchHz = 48f, decayMs = 240f, sweep = 0.55f, noise = 0.02f, toneHz = 1200f, drive = 0.20f, attackMs = 2.5f, vintageMode = vm)
                pads.add(KitPad(2, "Pillow Kick", DrumSynth.render(kick, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = kick))

                val rim = DrumPatch(DrumVoice.RIMSHOT, pitchHz = 350f, decayMs = 80f, sweep = 0.12f, noise = 0.25f, toneHz = 3800f, drive = 0.15f, vintageMode = vm)
                pads.add(KitPad(3, "Lofi Rim", DrumSynth.render(rim, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = rim))

                val snare = DrumPatch(DrumVoice.SNARE, pitchHz = 170f, decayMs = 140f, sweep = 0.15f, noise = 0.65f, toneHz = 5500f, drive = 0.15f, vintageMode = vm, snareSnappy = 0.4f)
                pads.add(KitPad(4, "Dusty Snare", DrumSynth.render(snare, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = snare))

                val hatC = DrumPatch(DrumVoice.CLOSED_HAT, pitchHz = 320f, decayMs = 32f, sweep = 0f, noise = 0.30f, toneHz = 9500f, drive = 0.10f, vintageMode = vm)
                pads.add(KitPad(5, "Warm Hat", DrumSynth.render(hatC, checkCancelled = checkCancelled), muteGroup = 1, drumPatch = hatC))

                val hatP = hatC.copy(decayMs = 70f)
                pads.add(KitPad(6, "Chill Hat", DrumSynth.render(hatP, checkCancelled = checkCancelled), muteGroup = 1, drumPatch = hatP))

                val hatO = DrumPatch(DrumVoice.OPEN_HAT, pitchHz = 320f, decayMs = 220f, sweep = 0f, noise = 0.40f, toneHz = 10000f, drive = 0.10f, vintageMode = vm)
                pads.add(KitPad(7, "Open Hat", DrumSynth.render(hatO, checkCancelled = checkCancelled), muteGroup = 1, drumPatch = hatO))

                val clap = DrumPatch(DrumVoice.CLAP, pitchHz = 280f, decayMs = 120f, sweep = 0f, noise = 0.85f, toneHz = 4800f, drive = 0.10f, vintageMode = vm)
                pads.add(KitPad(8, "Soft Clap", DrumSynth.render(clap, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = clap))

                val shaker = DrumPatch(DrumVoice.SHAKER, pitchHz = 7500f, decayMs = 110f, sweep = 0f, noise = 0.90f, toneHz = 9000f, drive = 0.05f, vintageMode = vm)
                pads.add(KitPad(9, "Mellow Shaker", DrumSynth.render(shaker, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = shaker))

                val tom = DrumPatch(DrumVoice.TOM, pitchHz = 90f, decayMs = 220f, sweep = 0.30f, noise = 0.02f, toneHz = 1800f, drive = 0.10f, vintageMode = vm)
                pads.add(KitPad(10, "Warm Tom", DrumSynth.render(tom, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = tom))

                val perc = DrumPatch(DrumVoice.PERC, pitchHz = 440f, decayMs = 150f, sweep = 0.40f, noise = 0.02f, toneHz = 2400f, drive = 0.12f, vintageMode = vm)
                pads.add(KitPad(11, "Wood Perc", DrumSynth.render(perc, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = perc))

                val bell = DrumPatch(DrumVoice.COWBELL, pitchHz = 480f, decayMs = 70f, sweep = 0.01f, noise = 0.01f, toneHz = 5200f, drive = 0.15f, bellDamping = 0.7f, vintageMode = vm)
                pads.add(KitPad(12, "Soft Bell", DrumSynth.render(bell, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = bell))

                val cymbal = DrumPatch(DrumVoice.CYMBAL, pitchHz = 3800f, decayMs = 380f, sweep = 0.01f, noise = 0.45f, toneHz = 8500f, drive = 0.10f, vintageMode = vm)
                pads.add(KitPad(13, "Lofi Cymbal", DrumSynth.render(cymbal, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = cymbal))

                val subNote3 = scaleNotes.getOrElse(2) { rootNote + 3 }
                val p808_3rd = p808.copy(rootNote = subNote3)
                pads.add(KitPad(14, "Lofi Sub ${Sub808Synth.noteName(subNote3)}", Sub808Synth.render(p808_3rd, overrideNote = subNote3, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = p808_3rd))

                val subNote7 = scaleNotes.getOrElse(6) { rootNote + 10 }
                val p808_7th = p808.copy(rootNote = subNote7)
                pads.add(KitPad(15, "Lofi Sub ${Sub808Synth.noteName(subNote7)}", Sub808Synth.render(p808_7th, overrideNote = subNote7, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = p808_7th))
            }

            KitFlavor.ELECTRO_808 -> {
                // Authentic Roland TR-808 electronic drum & sub kit
                val p808 = Sub808Patch(rootNote = rootNote, attackMs = 2.5f, decayMs = 1200f, punchSemi = 14f, drive = 0.22f, subProtect = true)
                pads.add(KitPad(0, "Electro 808 ${Sub808Synth.noteName(rootNote)}", Sub808Synth.render(p808, overrideNote = rootNote, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = p808))

                val slideFrom = scaleNotes.getOrElse(4) { rootNote + 7 }
                val p808Slide = p808.copy(glideMs = 90f, glideCurve = GlideCurve.EXPONENTIAL, glideFromNote = slideFrom)
                pads.add(KitPad(1, "808 Slide", Sub808Synth.render(p808Slide, overrideNote = rootNote, fromNote = slideFrom, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = p808Slide))

                val kickLow = DrumPatch(DrumVoice.KICK, pitchHz = 45f, decayMs = 380f, sweep = 0.82f, noise = 0.01f, toneHz = 1200f, drive = 0.15f, attackMs = 0.8f)
                pads.add(KitPad(2, "808 Sub Kick", DrumSynth.render(kickLow, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = kickLow))

                val kickPunch = DrumPatch(DrumVoice.KICK, pitchHz = 58f, decayMs = 160f, sweep = 0.85f, noise = 0.03f, toneHz = 2400f, drive = 0.28f, attackMs = 0.5f, transientPunch = 0.35f)
                pads.add(KitPad(3, "808 Punch Kick", DrumSynth.render(kickPunch, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = kickPunch))

                val snare = DrumPatch(DrumVoice.SNARE, pitchHz = 175f, decayMs = 150f, sweep = 0.20f, noise = 0.75f, toneHz = 9500f, drive = 0.15f, attackMs = 0.8f, snareSnappy = 0.75f)
                pads.add(KitPad(4, "808 Snare", DrumSynth.render(snare, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = snare))

                val rim = DrumPatch(DrumVoice.RIMSHOT, pitchHz = 380f, decayMs = 70f, sweep = 0.15f, noise = 0.20f, toneHz = 4800f, drive = 0.15f)
                pads.add(KitPad(5, "808 Rimshot", DrumSynth.render(rim, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = rim))

                val clap = DrumPatch(DrumVoice.CLAP, pitchHz = 320f, decayMs = 120f, sweep = 0f, noise = 0.95f, toneHz = 6500f, drive = 0.10f)
                pads.add(KitPad(6, "808 Clap", DrumSynth.render(clap, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = clap))

                val hatC = DrumPatch(DrumVoice.CLOSED_HAT, pitchHz = 380f, decayMs = 28f, sweep = 0f, noise = 0.30f, toneHz = 14500f, drive = 0.10f)
                pads.add(KitPad(7, "808 Closed Hat", DrumSynth.render(hatC, checkCancelled = checkCancelled), muteGroup = 1, drumPatch = hatC))

                val hatO = DrumPatch(DrumVoice.OPEN_HAT, pitchHz = 360f, decayMs = 320f, sweep = 0f, noise = 0.50f, toneHz = 15500f, drive = 0.15f)
                pads.add(KitPad(8, "808 Open Hat", DrumSynth.render(hatO, checkCancelled = checkCancelled), muteGroup = 1, drumPatch = hatO))

                val tomL = DrumPatch(DrumVoice.TOM, pitchHz = 85f, decayMs = 280f, sweep = 0.45f, noise = 0.02f, toneHz = 2200f, drive = 0.15f)
                pads.add(KitPad(9, "808 Low Tom", DrumSynth.render(tomL, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = tomL))

                val tomM = DrumPatch(DrumVoice.TOM, pitchHz = 135f, decayMs = 220f, sweep = 0.40f, noise = 0.03f, toneHz = 3200f, drive = 0.12f)
                pads.add(KitPad(10, "808 Mid Tom", DrumSynth.render(tomM, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = tomM))

                val tomH = DrumPatch(DrumVoice.TOM, pitchHz = 195f, decayMs = 180f, sweep = 0.35f, noise = 0.04f, toneHz = 4200f, drive = 0.10f)
                pads.add(KitPad(11, "808 Hi Tom", DrumSynth.render(tomH, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = tomH))

                val cowbell = DrumPatch(DrumVoice.COWBELL, pitchHz = 540f, decayMs = 110f, sweep = 0.05f, noise = 0.02f, toneHz = 11000f, drive = 0.30f, bellRatio = 1.48f, bellDamping = 0f)
                pads.add(KitPad(12, "808 Cowbell", DrumSynth.render(cowbell, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = cowbell))

                val cymbal = DrumPatch(DrumVoice.CYMBAL, pitchHz = 4200f, decayMs = 550f, sweep = 0.02f, noise = 0.65f, toneHz = 14500f, drive = 0.15f)
                pads.add(KitPad(13, "808 Cymbal", DrumSynth.render(cymbal, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = cymbal))

                val perc = DrumPatch(DrumVoice.PERC, pitchHz = 780f, decayMs = 80f, sweep = 0.45f, noise = 0.02f, toneHz = 4500f, drive = 0.20f)
                pads.add(KitPad(14, "808 Clave", DrumSynth.render(perc, checkCancelled = checkCancelled), muteGroup = 0, drumPatch = perc))

                val octNote = (rootNote + 12).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
                val p808Oct = p808.copy(rootNote = octNote)
                pads.add(KitPad(15, "808 ${Sub808Synth.noteName(octNote)}", Sub808Synth.render(p808Oct, overrideNote = octNote, checkCancelled = checkCancelled), muteGroup = 0, sub808Patch = p808Oct))
            }

            KitFlavor.DEFAULT -> {
                // Classic standard kit
                return generate16PadKit(
                    sub808BasePatch = Sub808Patch(rootNote = rootNote, subProtect = true),
                    checkCancelled = checkCancelled
                )
            }
            else -> return generateRandomKit(flavor = flavor, rootNote = rootNote, scale = scale, checkCancelled = checkCancelled)
        }

        // Normalize loudness across all 16 kit pads to guaranteed -14 LUFS / -1.5 dBFS studio standard
        val normalizedPads = pads.map { pad ->
            pad.copy(pcm = AudioDecoder.matchHeadroom(pad.pcm, targetRmsDbfs = -15f))
        }
        return normalizedPads
    }

    /**
     * Resolves [KitFlavor.RANDOM] to a concrete style flavor.
     */
    fun resolveFlavor(
        flavor: KitFlavor,
        random: Random = Random.Default
    ): KitFlavor {
        if (flavor != KitFlavor.RANDOM) return flavor
        val candidates = KitFlavor.entries.filter { it != KitFlavor.RANDOM && it != KitFlavor.DEFAULT }
        return candidates[random.nextInt(candidates.size)]
    }

    /**
     * Generates a unique, musically cohesive 16-pad drum and bass kit randomized according to genre rules.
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
            KitFlavor.TRAP_DRILL -> Sub808Genre.TRAP_DRILL
            KitFlavor.BOOM_BAP -> Sub808Genre.BOOM_BAP
            KitFlavor.LOFI_CHILL -> Sub808Genre.LOFI_CHILL
            KitFlavor.ELECTRO_808 -> Sub808Genre.ELECTRO_808
            KitFlavor.PHONK_DRIFT -> Sub808Genre.PHONK_DRIFT
            KitFlavor.HOUSE_909 -> Sub808Genre.CLEAN_SUB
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
            else -> Sub808Genre.ANY
        }

        val subPrefix = when (targetFlavor) {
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
            KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.REGGAETON
        )
        if (isOctaveBassGenre) {
            val octaveNote = (rootNote + 12).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
            val p808Oct = p808Root.copy(rootNote = octaveNote)
            val octLabel = when (targetFlavor) {
                KitFlavor.DUB_REGGAE -> "Dub ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.NEO_SOUL -> "Silk ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.REGGAETON -> "Perreo ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.UK_GARAGE -> "2-Step ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.TECHNO_CLUB -> "Rumble ${Sub808Synth.noteName(octaveNote)}"
                else -> "Oct ${Sub808Synth.noteName(octaveNote)}"
            }
            pads.add(KitPad(1, octLabel, if (1 in activePadIndices) Sub808Synth.render(p808Oct, overrideNote = octaveNote, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, sub808Patch = p808Oct))
        } else {
            val slideFrom = scaleNotes.getOrElse(4) { rootNote + 7 }
            val fastSlide = targetFlavor in setOf(KitFlavor.RAGE_HYPER, KitFlavor.FOOTWORK_JUKE, KitFlavor.BAILE_FUNK)
            val p808Slide = p808Root.copy(
                glideMs = random.nextDouble(if (fastSlide) 38.0 else 70.0, if (fastSlide) 85.0 else 140.0).toFloat(),
                glideCurve = if (targetFlavor == KitFlavor.TRAP_DRILL || targetFlavor == KitFlavor.RAGE_HYPER) GlideCurve.S_CURVE else GlideCurve.EXPONENTIAL,
                glideFromNote = slideFrom
            )
            val slideLabel = when (targetFlavor) {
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

        // Pad 3: Alt Kick / Boom Kick
        val kick2 = DrumSynth.randomPatch(DrumVoice.KICK, targetFlavor, random).let {
            it.copy(pitchHz = (it.pitchHz * 0.9f).coerceIn(DrumVoice.KICK.pitchRange), decayMs = (it.decayMs * 1.3f).coerceIn(20f, 600f))
        }
        pads.add(KitPad(3, "Sub Kick", if (3 in activePadIndices) DrumSynth.render(kick2, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = kick2))

        // Pad 4: Snare
        val snare1 = DrumSynth.randomPatch(DrumVoice.SNARE, targetFlavor, random)
        val snareLabel = when (targetFlavor) {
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
        pads.add(KitPad(4, snareLabel, if (4 in activePadIndices) DrumSynth.render(snare1, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = snare1))

        // Pad 5: Closed Hat (Choke Group 1)
        val hatClosed = DrumSynth.randomPatch(DrumVoice.CLOSED_HAT, targetFlavor, random)
        pads.add(KitPad(5, "Closed Hat", if (5 in activePadIndices) DrumSynth.render(hatClosed, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, drumPatch = hatClosed))

        // Pad 6: Half-Open / Pedal Hat (Choke Group 1)
        val hatPedal = hatClosed.copy(
            decayMs = (hatClosed.decayMs * random.nextDouble(2.0, 3.5)).toFloat().coerceIn(40f, 160f),
            noise = (hatClosed.noise * 1.15f).coerceIn(0f, 1f)
        )
        pads.add(KitPad(6, "Pedal Hat", if (6 in activePadIndices) DrumSynth.render(hatPedal, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, drumPatch = hatPedal))

        // Pad 7: Open Hat (Choke Group 1)
        val hatOpen = DrumSynth.randomPatch(DrumVoice.OPEN_HAT, targetFlavor, random)
        val openHatLabel = when (targetFlavor) {
            KitFlavor.HOUSE_909 -> "909 Open Hat"
            KitFlavor.TECHNO_CLUB -> "909 Offbeat Hat"
            KitFlavor.FOOTWORK_JUKE -> "Juke Open Hat"
            KitFlavor.NEO_SOUL -> "Silk Open Hat"
            else -> "Open Hat"
        }
        pads.add(KitPad(7, openHatLabel, if (7 in activePadIndices) DrumSynth.render(hatOpen, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, drumPatch = hatOpen))

        // Pad 8: Handclap
        val clap = DrumSynth.randomPatch(DrumVoice.CLAP, targetFlavor, random)
        val clapLabel = when (targetFlavor) {
            KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB -> "909 Clap"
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

        // Pad 9: Secondary Snare / Rimshot
        val preferRim = targetFlavor in setOf(
            KitFlavor.UK_GARAGE,
            KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL,
            KitFlavor.REGGAETON, KitFlavor.WEST_COAST, KitFlavor.ELECTRO_808
        ) || random.nextBoolean()
        val snareOrRim = if (preferRim) {
            DrumSynth.randomPatch(DrumVoice.RIMSHOT, targetFlavor, random)
        } else {
            DrumSynth.randomPatch(DrumVoice.SNARE, targetFlavor, random).let {
                it.copy(pitchHz = (it.pitchHz * 1.15f).coerceIn(DrumVoice.SNARE.pitchRange))
            }
        }
        val pad9Label = if (snareOrRim.voice == DrumVoice.RIMSHOT) {
            when (targetFlavor) {
                KitFlavor.UK_GARAGE -> "2-Step Rim"
                KitFlavor.DUB_REGGAE -> "Dub Cross"
                KitFlavor.BAILE_FUNK -> "Favela Rim"
                KitFlavor.NEO_SOUL -> "Sidestick"
                KitFlavor.REGGAETON -> "Dembow Rim"
                KitFlavor.FOOTWORK_JUKE, KitFlavor.ELECTRO_808 -> "808 Rim"
                KitFlavor.WEST_COAST -> "G-Rim"
                else -> "Rimshot"
            }
        } else "Alt Snare"
        pads.add(KitPad(9, pad9Label, if (9 in activePadIndices) DrumSynth.render(snareOrRim, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = snareOrRim))

        // Pad 10: Low Floor Tom
        val tomLow = DrumSynth.randomPatch(DrumVoice.TOM, targetFlavor, random).let {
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
        val pad10Label = when (targetFlavor) {
            KitFlavor.SYNTHWAVE_80S -> "Gated Tom"
            KitFlavor.ELECTRO_808 -> "808 Tom"
            KitFlavor.JERSEY_CLUB -> "Club Tom"
            KitFlavor.DUB_REGGAE -> "Roots Tom"
            KitFlavor.BAILE_FUNK -> "Atabaque Tom"
            KitFlavor.REGGAETON -> "Timbale Tom"
            KitFlavor.FOOTWORK_JUKE -> "Juke Tom"
            else -> "Low Tom"
        }
        pads.add(KitPad(10, pad10Label, if (10 in activePadIndices) DrumSynth.render(tomLow, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = tomLow))

        // Pad 11: High Rack Tom / Shaker
        val useShaker = when (targetFlavor) {
            KitFlavor.LOFI_CHILL,
            KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.REGGAETON -> true
            KitFlavor.SYNTHWAVE_80S, KitFlavor.JERSEY_CLUB, KitFlavor.TECHNO_CLUB -> false
            else -> random.nextBoolean()
        }
        val pad11 = if (!useShaker) {
            DrumSynth.randomPatch(DrumVoice.TOM, targetFlavor, random).let {
                it.copy(pitchHz = random.nextDouble(135.0, 195.0).toFloat(), decayMs = random.nextDouble(140.0, 220.0).toFloat())
            }
        } else {
            DrumSynth.randomPatch(DrumVoice.SHAKER, targetFlavor, random)
        }
        val pad11Label = if (pad11.voice == DrumVoice.TOM) {
            "High Tom"
        } else {
            when (targetFlavor) {
                KitFlavor.DUB_REGGAE -> "Dub Shaker"
                KitFlavor.BAILE_FUNK -> "Baile Shaker"
                KitFlavor.NEO_SOUL -> "Silk Shaker"
                KitFlavor.REGGAETON -> "Maraca Shk"
                KitFlavor.LOFI_CHILL -> "Dusty Shaker"
                else -> "Shaker"
            }
        }
        pads.add(KitPad(11, pad11Label, if (11 in activePadIndices) DrumSynth.render(pad11, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = pad11))

        // Pad 12: Percussion / Woodblock / Conga
        val perc = DrumSynth.randomPatch(DrumVoice.PERC, targetFlavor, random)
        pads.add(KitPad(12, perc.percMode.label, if (12 in activePadIndices) DrumSynth.render(perc, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = perc))

        // Pad 13: Cowbell
        val cowbell = DrumSynth.randomPatch(DrumVoice.COWBELL, targetFlavor, random)
        val cowbellLabel = when (targetFlavor) {
            KitFlavor.PHONK_DRIFT -> "Phonk Cowbell"
            KitFlavor.TECHNO_CLUB -> "Metal Clang"
            KitFlavor.RAGE_HYPER -> "Rage Bell"
            KitFlavor.BAILE_FUNK -> "Baile Bell"
            KitFlavor.NEO_SOUL -> "Muted Bell"
            KitFlavor.REGGAETON -> "Timbale Bell"
            KitFlavor.FOOTWORK_JUKE -> "Juke Cowbell"
            KitFlavor.ELECTRO_808, KitFlavor.TRAP_DRILL -> "808 Cowbell"
            KitFlavor.HOUSE_909 -> "House Bell"
            else -> "Cowbell"
        }
        pads.add(KitPad(13, cowbellLabel, if (13 in activePadIndices) DrumSynth.render(cowbell, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = cowbell))

        // Pad 14: Crash / Ride Cymbal
        val cymbal = DrumSynth.randomPatch(DrumVoice.CYMBAL, targetFlavor, random)
        val cymbalLabel = when (targetFlavor) {
            KitFlavor.HOUSE_909 -> "909 Ride"
            KitFlavor.TECHNO_CLUB -> "Techno Ride"
            KitFlavor.DNB_JUNGLE -> "Break Ride"
            KitFlavor.DUB_REGGAE -> "Dub Crash"
            KitFlavor.NEO_SOUL -> "Dark Crash"
            KitFlavor.FOOTWORK_JUKE -> "808 Cymbal"
            else -> "Cymbal"
        }
        pads.add(KitPad(14, cymbalLabel, if (14 in activePadIndices) DrumSynth.render(cymbal, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = cymbal))

        // Pad 15: In-Scale Higher 808 Note (Octave or 5th)
        val highScaleIdx = if (random.nextBoolean()) 7 else 4
        val highNote = scaleNotes.getOrElse(highScaleIdx) { rootNote + 12 }
        val p808High = p808Root.copy(rootNote = highNote)
        pads.add(KitPad(15, "Sub ${Sub808Synth.noteName(highNote)}", if (15 in activePadIndices) Sub808Synth.render(p808High, overrideNote = highNote, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, sub808Patch = p808High))

        // Normalize loudness across all 16 kit pads to guaranteed -14 LUFS / -1.5 dBFS studio standard
        val normalizedPads = pads.map { pad ->
            pad.copy(pcm = AudioDecoder.matchHeadroom(pad.pcm, targetRmsDbfs = -15f))
        }
        return normalizedPads
    }

    /**
     * Generates a complete 16-pad drum and bass kit:
     * - Pad 0 (Pad 1): Sub 808 Root C2
     * - Pad 1 (Pad 2): Sub 808 5th G1
     * - Pad 2 (Pad 3): Boom Bap Sub Kick
     * - Pad 3 (Pad 4): Punchy Club Kick
     * - Pad 4 (Pad 5): Classic 808 Snare
     * - Pad 5 (Pad 6): Tight Closed Hat (Mute Group 1)
     * - Pad 6 (Pad 7): Pedal / Half-Open Hat (Mute Group 1)
     * - Pad 7 (Pad 8): Sizzle Open Hat (Mute Group 1)
     * - Pad 8 (Pad 9): Studio Handclap
     * - Pad 9 (Pad 10): Vintage Crack Snare
     * - Pad 10 (Pad 11): Deep Floor Tom
     * - Pad 11 (Pad 12): Punchy Rack Tom
     * - Pad 12 (Pad 13): Roland 808 Cowbell
     * - Pad 13 (Pad 14): Damped Wood Bell
     * - Pad 14 (Pad 15): Sub 808 Portamento Glide
     * - Pad 15 (Pad 16): Crash / Accent Cymbal
     */
    fun generate16PadKit(
        sub808BasePatch: Sub808Patch = Sub808Patch(),
        drumPatches: Map<DrumVoice, DrumPatch>? = null,
        activePadIndices: Set<Int> = (0..15).toSet(),
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val pads = mutableListOf<KitPad>()

        // Pad 0 (Pad 1): Sub 808 C2
        val p808C2 = sub808BasePatch.copy(rootNote = 36)
        pads.add(KitPad(0, "Sub 808 C2", if (0 in activePadIndices) Sub808Synth.render(p808C2, overrideNote = 36, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, sub808Patch = p808C2))

        // Pad 1 (Pad 2): Sub 808 G1
        val p808G1 = sub808BasePatch.copy(rootNote = 31)
        pads.add(KitPad(1, "Sub 808 G1", if (1 in activePadIndices) Sub808Synth.render(p808G1, overrideNote = 31, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, sub808Patch = p808G1))

        // Pad 2 (Pad 3): Boom Bap Sub Kick
        val kick1 = drumPatches?.get(DrumVoice.KICK) ?: FactoryPresets.DRUM_PRESETS["Boom Bap Kick"] ?: DrumPatch.default(DrumVoice.KICK)
        pads.add(KitPad(2, "Sub Kick", if (2 in activePadIndices) DrumSynth.render(kick1, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = kick1))

        // Pad 3 (Pad 4): Punchy Club Kick
        val kick2 = FactoryPresets.DRUM_PRESETS["Punchy Club Kick"] ?: DrumPatch.default(DrumVoice.KICK).copy(pitchHz = 62f, sweep = 0.85f, decayMs = 160f)
        pads.add(KitPad(3, "Punch Kick", if (3 in activePadIndices) DrumSynth.render(kick2, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = kick2))

        // Pad 4 (Pad 5): Classic 808 Snare
        val snare1 = drumPatches?.get(DrumVoice.SNARE) ?: FactoryPresets.DRUM_PRESETS["Classic 808 Snare"] ?: DrumPatch.default(DrumVoice.SNARE)
        pads.add(KitPad(4, "Snare 808", if (4 in activePadIndices) DrumSynth.render(snare1, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = snare1))

        // Pad 5 (Pad 6): Tight Closed Hat (Mute Group 1)
        val hatClosed = drumPatches?.get(DrumVoice.CLOSED_HAT) ?: FactoryPresets.DRUM_PRESETS["Tight Closed Hat"] ?: DrumPatch.default(DrumVoice.CLOSED_HAT)
        pads.add(KitPad(5, "Closed Hat", if (5 in activePadIndices) DrumSynth.render(hatClosed, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, drumPatch = hatClosed))

        // Pad 6 (Pad 7): Pedal / Half-Open Hat (Mute Group 1)
        val hatPedal = hatClosed.copy(decayMs = 80f, noise = 0.38f)
        pads.add(KitPad(6, "Pedal Hat", if (6 in activePadIndices) DrumSynth.render(hatPedal, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, drumPatch = hatPedal))

        // Pad 7 (Pad 8): Sizzle Open Hat (Mute Group 1)
        val hatOpen = drumPatches?.get(DrumVoice.OPEN_HAT) ?: FactoryPresets.DRUM_PRESETS["Sizzle Open Hat"] ?: DrumPatch.default(DrumVoice.OPEN_HAT)
        pads.add(KitPad(7, "Open Hat", if (7 in activePadIndices) DrumSynth.render(hatOpen, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 1, drumPatch = hatOpen))

        // Pad 8 (Pad 9): Studio Handclap
        val clap = drumPatches?.get(DrumVoice.CLAP) ?: FactoryPresets.DRUM_PRESETS["Studio Handclap"] ?: DrumPatch.default(DrumVoice.CLAP)
        pads.add(KitPad(8, "Clap", if (8 in activePadIndices) DrumSynth.render(clap, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = clap))

        // Pad 9 (Pad 10): Vintage Crack Snare
        val snare2 = FactoryPresets.DRUM_PRESETS["Vintage Crack Snare"] ?: DrumPatch.default(DrumVoice.SNARE).copy(pitchHz = 190f, noise = 0.85f, decayMs = 180f)
        pads.add(KitPad(9, "Crack Snare", if (9 in activePadIndices) DrumSynth.render(snare2, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = snare2))

        // Pad 10 (Pad 11): Deep Floor Tom
        val tomLow = FactoryPresets.DRUM_PRESETS["Deep Floor Tom"] ?: DrumPatch.default(DrumVoice.TOM).copy(pitchHz = 75f, decayMs = 320f)
        pads.add(KitPad(10, "Floor Tom", if (10 in activePadIndices) DrumSynth.render(tomLow, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = tomLow))

        // Pad 11 (Pad 12): Punchy Rack Tom
        val tomHigh = drumPatches?.get(DrumVoice.TOM) ?: FactoryPresets.DRUM_PRESETS["Punchy Rack Tom"] ?: DrumPatch.default(DrumVoice.TOM)
        pads.add(KitPad(11, "Rack Tom", if (11 in activePadIndices) DrumSynth.render(tomHigh, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = tomHigh))

        // Pad 12 (Pad 13): Roland 808 Cowbell
        val cowbell1 = drumPatches?.get(DrumVoice.COWBELL) ?: FactoryPresets.DRUM_PRESETS["Roland 808 Cowbell"] ?: DrumPatch.default(DrumVoice.COWBELL)
        pads.add(KitPad(12, "Cowbell 808", if (12 in activePadIndices) DrumSynth.render(cowbell1, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = cowbell1))

        // Pad 13 (Pad 14): Damped Wood Bell
        val cowbell2 = FactoryPresets.DRUM_PRESETS["Damped Wood Bell"] ?: DrumPatch.default(DrumVoice.COWBELL).copy(pitchHz = 680f, decayMs = 65f, bellDamping = 0.65f)
        pads.add(KitPad(13, "Wood Bell", if (13 in activePadIndices) DrumSynth.render(cowbell2, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = cowbell2))

        // Pad 14 (Pad 15): Sub 808 Glide D2 -> C2
        val p808Glide = sub808BasePatch.copy(rootNote = 36, glideMs = 120f)
        pads.add(KitPad(14, "Sub 808 Glide", if (14 in activePadIndices) Sub808Synth.render(p808Glide, overrideNote = 36, fromNote = 38, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, sub808Patch = p808Glide))

        // Pad 15 (Pad 16): Long Sizzle Hat / Crash
        val cymbal = hatOpen.copy(decayMs = 450f, toneHz = 16000f, noise = 0.6f)
        pads.add(KitPad(15, "Crash Hat", if (15 in activePadIndices) DrumSynth.render(cymbal, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, drumPatch = cymbal))

        // Normalize loudness across all 16 kit pads to guaranteed -14 LUFS / -1.5 dBFS studio standard
        val normalizedPads = pads.map { pad ->
            pad.copy(pcm = AudioDecoder.matchHeadroom(pad.pcm, targetRmsDbfs = -15f))
        }
        return normalizedPads
    }

    /**
     * Assigns all 16 generated pads directly to bank pads in the workspace.
     */
}
