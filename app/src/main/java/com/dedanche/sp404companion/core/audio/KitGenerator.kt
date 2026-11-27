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
    val additivePatch: AdditiveDrumPatch? = null,
    val percPatch: HandPercPatch? = null,
    val sfx2Patch: Sfx2Patch? = null,
    val membranePatch: MembraneDrumPatch? = null,
    val africanPercPatch: AfricanPercPatch? = null,
    val asianPercPatch: AsianPercPatch? = null,
    val malletPatch: MalletBarPatch? = null,
    val stereoPcm: ShortArray? = null,
    val preserveRenderedAudio: Boolean = false,
    val renderRecipe: PadRenderRecipe? = null,
    private val floatAudio: PadFloatAudio? = null,
    private val stereoFloatAudio: PadFloatAudio? = null
)  {
    fun withFloatAudio(samples: FloatArray): KitPad =
        copy(floatAudio = PadFloatAudio.bind(pcm, samples))

    fun storedMonoFloat(): FloatArray? = floatAudio?.resolve(pcm)

    fun storedStereoFloat(): FloatArray? = stereoPcm?.let { stereoFloatAudio?.resolve(it) }

    fun resolvedMonoFloat(): FloatArray = floatAudio?.resolve(pcm)
        ?: FloatArray(pcm.size) { pcm[it] / 32768f }

    fun withStereoFloatAudio(samples: FloatArray): KitPad =
        copy(stereoFloatAudio = PadFloatAudio.bind(requireNotNull(stereoPcm), samples))

    fun resolvedStereoFloat(): FloatArray {
        val st = stereoPcm
        if (st != null) return stereoFloatAudio?.resolve(st)
            ?: FloatArray(st.size) { st[it] / 32768f }
        return SynthAudioCommon.renderStereoFromMonoFloat(this, resolvedMonoFloat())
    }

    fun resolvedPcm(stereo: Boolean): Pair<ShortArray, Int> {
        if (!stereo || pcm.isEmpty()) return pcm to 1
        val st = stereoPcm ?: SynthAudioCommon.renderStereoFromMonoPad(this)
        return if (st.size >= 2) st to 2 else pcm to 1
    }

    /** Deep-copies PCM arrays while preserving attached 32-bit float audio sidecars. */
    fun deepCopyAudio(padIndex: Int = this.padIndex): KitPad {
        val copiedPcm = pcm.copyOf()
        val copiedStereo = stereoPcm?.copyOf()
        var result = copy(padIndex = padIndex, pcm = copiedPcm, stereoPcm = copiedStereo)
        storedMonoFloat()?.let { result = result.withFloatAudio(it.copyOf()) }
        if (copiedStereo != null) {
            storedStereoFloat()?.let { result = result.withStereoFloatAudio(it.copyOf()) }
        }
        return result
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is KitPad) return false
        return padIndex == other.padIndex &&
            name == other.name &&
            muteGroup == other.muteGroup &&
            preserveRenderedAudio == other.preserveRenderedAudio &&
            renderRecipe == other.renderRecipe &&
            pcm.contentEquals(other.pcm) &&
            PadFloatAudio.same(floatAudio, pcm, other.floatAudio, other.pcm) &&
            PadFloatAudio.same(stereoFloatAudio, stereoPcm, other.stereoFloatAudio, other.stereoPcm) &&
            (stereoPcm?.contentEquals(other.stereoPcm) ?: (other.stereoPcm == null)) &&
            drumPatch == other.drumPatch &&
            sub808Patch == other.sub808Patch &&
            fmPatch == other.fmPatch &&
            modalPatch == other.modalPatch &&
            chipPatch == other.chipPatch &&
            additivePatch == other.additivePatch &&
            percPatch == other.percPatch &&
            sfx2Patch == other.sfx2Patch &&
            membranePatch == other.membranePatch &&
            africanPercPatch == other.africanPercPatch &&
            asianPercPatch == other.asianPercPatch &&
            malletPatch == other.malletPatch
    }

    override fun hashCode(): Int {
        var result = padIndex
        result = 31 * result + name.hashCode()
        result = 31 * result + muteGroup
        result = 31 * result + preserveRenderedAudio.hashCode()
        result = 31 * result + (renderRecipe?.hashCode() ?: 0)
        result = 31 * result + pcm.contentHashCode()
        result = 31 * result + (floatAudio?.contentHash(pcm) ?: 0)
        result = 31 * result + (stereoPcm?.let { stereoFloatAudio?.contentHash(it) } ?: 0)
        result = 31 * result + (stereoPcm?.contentHashCode() ?: 0)
        result = 31 * result + (drumPatch?.hashCode() ?: 0)
        result = 31 * result + (sub808Patch?.hashCode() ?: 0)
        result = 31 * result + (fmPatch?.hashCode() ?: 0)
        result = 31 * result + (modalPatch?.hashCode() ?: 0)
        result = 31 * result + (chipPatch?.hashCode() ?: 0)
        result = 31 * result + (additivePatch?.hashCode() ?: 0)
        result = 31 * result + (percPatch?.hashCode() ?: 0)
        result = 31 * result + (sfx2Patch?.hashCode() ?: 0)
        result = 31 * result + (membranePatch?.hashCode() ?: 0)
        result = 31 * result + (africanPercPatch?.hashCode() ?: 0)
        result = 31 * result + (asianPercPatch?.hashCode() ?: 0)
        result = 31 * result + (malletPatch?.hashCode() ?: 0)
        return result
    }
}

enum class KitFlavor(val label: String, val shortLabel: String, val tagline: String = "") {
    RANDOM("Any VA Genre (Wildcard)", "Any VA", "Picks a fresh analog drum genre on each roll"),
    ACID_RAVE("Acid 909 & 303 Rave", "Acid Rave", "Pounding 909 rave drums, acid claves, zaps & crash cymbals"),
    AFROBEATS("Afrobeats Bounce", "Afrobeats", "Warm syncopated rim/shaker groove, talking congas, agogo & splash"),
    AMAPIANO_LOG("Amapiano Log & Shaker", "Amapiano", "Log-drum 808s, persistent shakers, log blocks & club agogos"),
    BAILE_FUNK("Baile Funk", "Baile Funk", "Tamborzao chest kicks, dry slap snares, agogo & sub 808"),
    BOOM_BAP("Boom-Bap 90s", "Boom-Bap", "Punchy dusty kicks, brush ghost snares & dusty woodblocks"),
    BREAKCORE_IDM("Breakcore / IDM", "Breakcore", "Hyper-chopped amen ghost snares, analog zaps & drill crashes"),
    DANCEHALL_90S("90s Dancehall / Bashment", "90s Dancehall", "Punchy digital riddim kicks, crisp crack snares, timbales, zaps & sub"),
    DISCO_BOOGIE("70s Disco & Boogie", "Disco", "Tight dampened studio kicks, hand-clap stacks, lush open hats & woodblocks"),
    DNB_JUNGLE("DnB & Jungle", "DnB/Jungle", "Fast tight kicks, break ghost snares, jungle claves & cowbells"),
    DRILL_UK_SLIDE("UK Drill & Slide", "UK Drill", "Sliding sub 808s, razor counter-snares, crisp hats & dark bells"),
    DUB_REGGAE("Dub & Dancehall", "Dub/Dancehall", "One-drop & stepper kicks, roots ghost snares, woodblocks & dub bells"),
    DUBSTEP_BROSTEP("Dubstep & Halftime", "Dubstep", "Massive chest-cannon kicks, 200Hz punch snares, metallic rides & sub drops"),
    ELECTRO_808("Electro / 808 Classic", "Electro 808", "Iconic analog 808 kicks, 808 ghost snares, claves & splash cymbals"),
    FOOTWORK_JUKE("Footwork / Juke", "Footwork", "Stutter-ready 808 kicks, juke ghost snares, claves & analog zaps"),
    GABBER_HARD("Gabber / Hardcore 909", "Gabber", "Distorted tearing 909 kicks, screaming claps, crisp hats & industrial clangs"),
    HOUSE_909("House & Club 909", "House/Club", "909 club punch, ghost snares, club claves & 909 splash cymbals"),
    INDUSTRIAL_EBM("Industrial / EBM 80s", "EBM", "Punched 12-bit EBM kicks, metallic gated snares, anvil clangs & cold rides"),
    JERSEY_CLUB("Jersey Club", "Jersey", "Bouncy club kicks, tight snaps, 2-step blocks & club crashes"),
    LOFI_CHILL("Lo-Fi Chillhop", "Lo-Fi", "Warm tape wobble, brush ghost snares, tape wood & soft bells"),
    MIAMI_BASS("Miami Bass 808", "Miami Bass", "Trunk-rattling extended 808 boom, 808 claves, zaps & splash cymbals"),
    MINIMAL_MICRO("Minimal & Microhouse", "Minimal", "Warm micro-click kicks, surgical rimshots, ultra-tight hats & woody percs"),
    NEO_SOUL("Neo-Soul & R&B", "Neo-Soul", "Dampened pocket kicks, brush ghosts, pocket blocks & silk bells"),
    PHONK_DRIFT("Phonk & Drift", "Phonk", "Memphis cowbells, roll snares, phonk blocks & trap crashes"),
    RAGE_HYPER("Rage / Hyperpop", "Rage", "Distorted wavefold 808s, roll snares, hyper claves & analog zaps"),
    REGGAETON("Reggaeton / Dembow", "Reggaeton", "Punchy dembow kicks, dembow claves, high agogos & crashes"),
    SYNTH_FUNK_LINN("80s Synth-Funk & Linn", "Synth-Funk", "Punchy 12-bit Linn/DMX kicks, snappy clap-snares, crisp cowbells & zaps"),
    SYNTHWAVE_80S("Synthwave 80s", "Synthwave", "Retro Linn/DX punch, gated ghost snares, zaps & 80s crashes"),
    TECH_HOUSE_GROOVE("Tech House & Rolling", "Tech House", "Rolling sub-club kicks, surgical claps, crisp 909 hats & tribal percs"),
    TECHNO_CLUB("Techno / Industrial", "Techno", "Pounding warehouse 909 kicks, metal blocks, zaps & acid crashes"),
    TRAP_DRILL("Trap & Drill", "Trap/Drill", "Hard clipping 808s, roll snares, trap woods, trap bells & crashes"),
    UK_GARAGE("UK Garage / 2-Step", "UKG", "Knocky 2-step kicks, 2-step ghost snares, skippy blocks & splash"),
    WEST_COAST("West Coast G-Funk", "G-Funk", "Smooth sine glides, G-funk ghost snares, west claves & splash"),
    SHATTA("Shatta VA", "Shatta"), BELE("Bèlè VA", "Bèlè"), GWO_KA("Gwo Ka VA", "Gwo Ka")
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
     * - Pad 12: Ghost / Brush Snare
     * - Pad 13: Woodblock / Clave Perc
     * - Pad 14: Agogo / Analog Zap Perc
     * - Pad 15: Splash Cymbal / Accent Cowbell
     */
    fun generateRandomKit(
        flavor: KitFlavor = KitFlavor.RANDOM,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = vaCancellation(checkCancelled)
        checked()
        val targetFlavor = resolveFlavor(flavor, random)

        if (targetFlavor == KitFlavor.BELE || targetFlavor == KitFlavor.GWO_KA) {
            val unrendered = CaribbeanVoicing.specs(targetFlavor == KitFlavor.BELE).mapIndexed { index, spec ->
                checked()
                val patch = VaPatchGenerator.caribbeanPatch(spec, random, rootNote)
                val tag = when {
                    patch.vintageMode == VintageMode.VINTAGE_12BIT -> "12b"
                    patch.bridgeMix > 0.45f -> "Warm"
                    patch.drive > 0.24f -> "Raw"
                    patch.decayMs < spec.decay * 0.82f -> "Dry"
                    patch.decayMs > spec.decay * 1.18f -> "Long"
                    else -> ""
                }
                val label = if (tag.isNotEmpty()) "${spec.name} $tag" else spec.name
                KitPad(index, label, ShortArray(0), drumPatch = patch)
            }
            val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
                checked()
                if (pad.padIndex in activePadIndices) pad.copy(pcm = DrumSynth.render(pad.drumPatch!!, checkCancelled = checked)) else pad
            }
            return if (activePadIndices.size >= 4) AudioRenderWorkers.mapIndexed(unrendered, renderPad) else unrendered.mapIndexed(renderPad)
        }
        val pads = mutableListOf<KitPad>()
        val genre808 = when (targetFlavor) {
            KitFlavor.SHATTA -> Sub808Genre.SHATTA
            KitFlavor.BELE -> Sub808Genre.BELE
            KitFlavor.GWO_KA -> Sub808Genre.GWO_KA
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
            KitFlavor.DANCEHALL_90S -> Sub808Genre.DANCEHALL_90S
            KitFlavor.BAILE_FUNK -> Sub808Genre.BAILE_FUNK
            KitFlavor.NEO_SOUL -> Sub808Genre.NEO_SOUL
            KitFlavor.REGGAETON -> Sub808Genre.BAILE_FUNK
            KitFlavor.FOOTWORK_JUKE -> Sub808Genre.FOOTWORK_JUKE
            KitFlavor.SYNTHWAVE_80S -> Sub808Genre.NEO_SOUL
            KitFlavor.WEST_COAST -> Sub808Genre.WEST_COAST
            KitFlavor.AFROBEATS -> Sub808Genre.AFROBEATS
            KitFlavor.MIAMI_BASS -> Sub808Genre.MIAMI_BASS
            KitFlavor.BREAKCORE_IDM -> Sub808Genre.DNB_ROLLER
            KitFlavor.DISCO_BOOGIE -> Sub808Genre.NEO_SOUL
            KitFlavor.DRILL_UK_SLIDE -> Sub808Genre.TRAP_DRILL
            KitFlavor.DUBSTEP_BROSTEP -> Sub808Genre.DETROIT_REESE
            KitFlavor.GABBER_HARD -> Sub808Genre.RAGE_HYPER
            KitFlavor.INDUSTRIAL_EBM -> Sub808Genre.TECHNO_RUMBLE
            KitFlavor.MINIMAL_MICRO -> Sub808Genre.UK_GARAGE
            KitFlavor.SYNTH_FUNK_LINN -> Sub808Genre.ELECTRO_808
            KitFlavor.TECH_HOUSE_GROOVE -> Sub808Genre.UK_GARAGE
            else -> Sub808Genre.ANY
        }

        val subPrefix = when (targetFlavor) {
            KitFlavor.ACID_RAVE -> "303 Bass"
            KitFlavor.AFROBEATS -> "Afro Sub"
            KitFlavor.AMAPIANO_LOG -> "Log Drum"
            KitFlavor.BREAKCORE_IDM -> "Amen Sub"
            KitFlavor.DISCO_BOOGIE -> "Boogie Sub"
            KitFlavor.DRILL_UK_SLIDE -> "UK Drill 808"
            KitFlavor.DUBSTEP_BROSTEP -> "Wobble Sub"
            KitFlavor.GABBER_HARD -> "Gabber Sub"
            KitFlavor.INDUSTRIAL_EBM -> "EBM Seq"
            KitFlavor.MIAMI_BASS -> "Miami 808"
            KitFlavor.MINIMAL_MICRO -> "Micro Sub"
            KitFlavor.SYNTH_FUNK_LINN -> "Linn Funk"
            KitFlavor.TECH_HOUSE_GROOVE -> "Rolling Sub"
            KitFlavor.UK_GARAGE -> "2-Step Sub"
            KitFlavor.JERSEY_CLUB -> "Jersey 808"
            KitFlavor.RAGE_HYPER -> "Rage 808"
            KitFlavor.TECHNO_CLUB -> "Rumble Sub"
            KitFlavor.DUB_REGGAE -> "Dub Bass"
            KitFlavor.DANCEHALL_90S -> "Yard Sub"
            KitFlavor.BAILE_FUNK -> "Tambor 808"
            KitFlavor.NEO_SOUL -> "Silk Sub"
            KitFlavor.REGGAETON -> "Dembow Sub"
            KitFlavor.FOOTWORK_JUKE -> "Juke 808"
            KitFlavor.DNB_JUNGLE -> "Reese"
            KitFlavor.WEST_COAST -> "G-Sub"
            KitFlavor.BOOM_BAP -> "Boom Sub"
            KitFlavor.LOFI_CHILL -> "Tape Sub"
            KitFlavor.PHONK_DRIFT -> "Phonk 808"
            KitFlavor.HOUSE_909 -> "Club Sub"
            KitFlavor.SYNTHWAVE_80S -> "Synth Sub"
            else -> "Sub 808"
        }

        // Pad 0: Randomized Root 808 / Bass
        val p808Base = Sub808Synth.randomPatch(genre808, rootNote, random)
        val p808Root = when (targetFlavor) {
            KitFlavor.MINIMAL_MICRO -> p808Base.copy(organDrawbars = false, decayMs = 190f, toneHz = 380f, drive = 0.09f, clickType = Sub808Click.WOOD_THUD)
            KitFlavor.TECH_HOUSE_GROOVE -> p808Base.copy(organDrawbars = false, waveShapeMix = 0.24f, filterEnvSemi = 16f, decayMs = 320f, driveCharacter = DriveCharacter.TUBE_ASYMMETRIC)
            KitFlavor.SYNTHWAVE_80S -> p808Base.copy(attackMs = 2.0f, waveShapeMix = 0.78f, detuneCents = 12f, filterEnvSemi = 22f, filterDecayMs = 110f)
            KitFlavor.DISCO_BOOGIE -> p808Base.copy(attackMs = 3.5f, decayMs = 420f, toneHz = 1050f, secondHarmonic = 0.34f, clickType = Sub808Click.WOOD_THUD)
            KitFlavor.GABBER_HARD -> p808Base.copy(decayMs = 480f, drive = 0.90f, driveCharacter = DriveCharacter.WAVEFOLD, punchSemi = 20f, punchDecayMs = 36f)
            KitFlavor.DUBSTEP_BROSTEP -> p808Base.copy(lfoRate = 3.2f, lfoDepth = 0.78f, filterEnvSemi = 24f)
            else -> p808Base
        }.validated()
        pads.add(KitPad(0, "$subPrefix ${Sub808Synth.noteName(rootNote)}", if (0 in activePadIndices) Sub808Synth.render(p808Root, overrideNote = rootNote, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, sub808Patch = p808Root))

        // Pad 1: Genre-tailored Slide / Octave Bass
        val isOctaveBassGenre = targetFlavor in setOf(
            KitFlavor.HOUSE_909, KitFlavor.SYNTHWAVE_80S, KitFlavor.SYNTH_FUNK_LINN, KitFlavor.TECH_HOUSE_GROOVE,
            KitFlavor.UK_GARAGE, KitFlavor.TECHNO_CLUB, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S,
            KitFlavor.NEO_SOUL, KitFlavor.REGGAETON, KitFlavor.AMAPIANO_LOG, KitFlavor.AFROBEATS,
            KitFlavor.DISCO_BOOGIE, KitFlavor.INDUSTRIAL_EBM, KitFlavor.MINIMAL_MICRO
        )
        if (isOctaveBassGenre) {
            val octaveNote = scale.octaveNote(rootNote, 1).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
            val p808Oct = p808Root.copy(rootNote = octaveNote)
            val octLabel = when (targetFlavor) {
                KitFlavor.AFROBEATS -> "Afro ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.AMAPIANO_LOG -> "Log ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.DISCO_BOOGIE -> "Boogie ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.DUB_REGGAE -> "Dub ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.DANCEHALL_90S -> "Yard ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.INDUSTRIAL_EBM -> "EBM ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.MINIMAL_MICRO -> "Micro ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.NEO_SOUL -> "Silk ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.REGGAETON -> "Perreo ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.SYNTH_FUNK_LINN -> "Linn ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.TECH_HOUSE_GROOVE -> "Tech ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.UK_GARAGE -> "2-Step ${Sub808Synth.noteName(octaveNote)}"
                KitFlavor.TECHNO_CLUB -> "Rumble ${Sub808Synth.noteName(octaveNote)}"
                else -> "Oct ${Sub808Synth.noteName(octaveNote)}"
            }
            pads.add(KitPad(1, octLabel, if (1 in activePadIndices) Sub808Synth.render(p808Oct, overrideNote = octaveNote, checkCancelled = checkCancelled) else ShortArray(0), muteGroup = 0, sub808Patch = p808Oct))
        } else {
            val slideFrom = scale.fifthNote(rootNote).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
            val fastSlide = targetFlavor in setOf(KitFlavor.RAGE_HYPER, KitFlavor.FOOTWORK_JUKE, KitFlavor.BAILE_FUNK, KitFlavor.ACID_RAVE, KitFlavor.BREAKCORE_IDM, KitFlavor.GABBER_HARD, KitFlavor.DRILL_UK_SLIDE)
            val p808Slide = p808Root.copy(
                glideMs = random.nextDouble(if (fastSlide) 38.0 else 70.0, if (fastSlide) 85.0 else 140.0).toFloat(),
                glideCurve = if (targetFlavor in setOf(KitFlavor.TRAP_DRILL, KitFlavor.DRILL_UK_SLIDE, KitFlavor.DUBSTEP_BROSTEP, KitFlavor.RAGE_HYPER, KitFlavor.BREAKCORE_IDM, KitFlavor.GABBER_HARD)) GlideCurve.S_CURVE else GlideCurve.EXPONENTIAL,
                glideFromNote = slideFrom
            )
            val slideLabel = when (targetFlavor) {
                KitFlavor.ACID_RAVE -> "303 Slide"
                KitFlavor.BREAKCORE_IDM -> "IDM Slide"
                KitFlavor.DRILL_UK_SLIDE -> "UK Glide"
                KitFlavor.DUBSTEP_BROSTEP -> "Sub Drop"
                KitFlavor.GABBER_HARD -> "Hard Slide"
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

        // Pad 2: Main Kick (tuned in-key with the kit's sub-bass fundamental while preserving genre register)
        val subKickMidi = MusicalScale.subKickMidiNote(36 + Math.floorMod(rootNote, 12))
        val kick1 = DrumSynth.randomPatch(DrumVoice.KICK, targetFlavor, random).let {
            val minKickHz = (it.pitchHz * 0.82f).coerceIn(38f, 70f)
            val maxKickHz = (it.pitchHz * 1.22f).coerceIn(minKickHz + 6f, 78f)
            val rootKickHz = percussionScaleHz(subKickMidi, subKickMidi, scale, minKickHz, maxKickHz)
            val fifthKickHz = percussionScaleHz(scale.fifthNote(subKickMidi), subKickMidi, scale, minKickHz, maxKickHz)
            val tunedKickHz = if (kotlin.math.abs(fifthKickHz - it.pitchHz) < kotlin.math.abs(rootKickHz - it.pitchHz) * 0.85f) {
                fifthKickHz
            } else {
                rootKickHz
            }
            it.copy(pitchHz = tunedKickHz).validated()
        }
        val kick1Label = when (targetFlavor) {
            KitFlavor.ACID_RAVE -> "Acid 909 Kick"
            KitFlavor.AMAPIANO_LOG -> "Amapiano Kick"
            KitFlavor.DISCO_BOOGIE -> "Disco Studio Kick"
            KitFlavor.DRILL_UK_SLIDE -> "Drill Punch Kick"
            KitFlavor.DUBSTEP_BROSTEP -> "Dubstep Cannon"
            KitFlavor.GABBER_HARD -> "Gabber 909 Kick"
            KitFlavor.INDUSTRIAL_EBM -> "EBM Punch Kick"
            KitFlavor.MINIMAL_MICRO -> "Micro Click Kick"
            KitFlavor.SYNTH_FUNK_LINN -> "Linn Funk Kick"
            KitFlavor.TECH_HOUSE_GROOVE -> "Tech House Kick"
            KitFlavor.HOUSE_909, KitFlavor.DNB_JUNGLE -> "909 Kick"
            KitFlavor.TECHNO_CLUB -> "Warehouse Kick"
            KitFlavor.ELECTRO_808, KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT -> "808 Kick"
            KitFlavor.RAGE_HYPER -> "Laser Kick"
            KitFlavor.JERSEY_CLUB -> "Jersey Kick"
            KitFlavor.UK_GARAGE -> "2-Step Kick"
            KitFlavor.DUB_REGGAE -> "One-Drop Kick"
            KitFlavor.DANCEHALL_90S -> "Riddim Kick"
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
        pads.add(KitPad(2, kick1Label, ShortArray(0), muteGroup = 0, drumPatch = kick1))

        // Pad 3: Main Snare (SNR lane in [GRD], shell fundamental quantized in-key within genre register)
        val snareMidi = scale.octaveNote(subKickMidi, 2)
        val snare1 = DrumSynth.randomPatch(DrumVoice.SNARE, targetFlavor, random).let {
            val minSnr = (it.pitchHz * 0.86f).coerceIn(155f, 260f)
            val maxSnr = (it.pitchHz * 1.16f).coerceIn(minSnr + 18f, 305f)
            it.copy(pitchHz = percussionScaleHz(snareMidi, subKickMidi, scale, minSnr, maxSnr)).validated()
        }
        val snareLabel = when (targetFlavor) {
            KitFlavor.ACID_RAVE -> "Acid 909 Snr"
            KitFlavor.AMAPIANO_LOG -> "Log Snare"
            KitFlavor.DISCO_BOOGIE -> "Disco Fat Snr"
            KitFlavor.DNB_JUNGLE -> "Break Snare"
            KitFlavor.DRILL_UK_SLIDE -> "Drill Counter"
            KitFlavor.DUBSTEP_BROSTEP -> "Dubstep 200Hz"
            KitFlavor.GABBER_HARD -> "Hardcore Snare"
            KitFlavor.HOUSE_909 -> "909 Snare"
            KitFlavor.INDUSTRIAL_EBM -> "EBM Gate Snr"
            KitFlavor.MINIMAL_MICRO -> "Micro Snare"
            KitFlavor.SYNTH_FUNK_LINN -> "Linn Crack Snr"
            KitFlavor.TECH_HOUSE_GROOVE -> "Tech Tight Snr"
            KitFlavor.TECHNO_CLUB -> "Industrial Snr"
            KitFlavor.SYNTHWAVE_80S -> "Gated Snare"
            KitFlavor.BOOM_BAP -> "Crack Snare"
            KitFlavor.LOFI_CHILL -> "Lo-Fi Snare"
            KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT -> "Trap Snare"
            KitFlavor.RAGE_HYPER -> "Rage Snare"
            KitFlavor.JERSEY_CLUB, KitFlavor.UK_GARAGE -> "Tight Snare"
            KitFlavor.DUB_REGGAE -> "Roots Snare"
            KitFlavor.DANCEHALL_90S -> "Bashment Snare"
            KitFlavor.BAILE_FUNK -> "Baile Snare"
            KitFlavor.NEO_SOUL -> "Dry Snare"
            KitFlavor.REGGAETON -> "Dembow Snare"
            KitFlavor.FOOTWORK_JUKE -> "Juke Snare"
            KitFlavor.ELECTRO_808 -> "808 Snare"
            else -> "Snare"
        }
        pads.add(KitPad(3, snareLabel, ShortArray(0), muteGroup = 0, drumPatch = snare1))

        // Pad 4: Closed Hat (HAT lane in [GRD], Choke Group 1)
        val hatClosed = DrumSynth.randomPatch(DrumVoice.CLOSED_HAT, targetFlavor, random)
        pads.add(KitPad(4, "Closed Hat", ShortArray(0), muteGroup = 1, drumPatch = hatClosed))

        // Pad 5: Half-Open / Pedal Hat (PDL lane in [GRD], Choke Group 1)
        val hatPedal = hatClosed.copy(
            articulation = VoiceArticulation.PEDAL,
            decayMs = (hatClosed.decayMs * random.nextDouble(2.0, 3.5)).toFloat().coerceIn(40f, 160f),
            noise = (hatClosed.noise * 1.15f).coerceIn(0f, 1f)
        )
        pads.add(KitPad(5, "Pedal Hat", ShortArray(0), muteGroup = 1, drumPatch = hatPedal))

        // Pad 6: Open Hat (OPN lane in [GRD], Choke Group 1) - matched to Closed Hat bronze register
        val hatOpen = DrumSynth.randomPatch(DrumVoice.OPEN_HAT, targetFlavor, random).let {
            it.copy(
                pitchHz = (hatClosed.pitchHz * random.nextDouble(0.96, 1.04)).toFloat()
                    .coerceIn(DrumVoice.OPEN_HAT.pitchRange),
                analogDrift = hatClosed.analogDrift,
                vintageMode = hatClosed.vintageMode
            ).validated()
        }
        val openHatLabel = when (targetFlavor) {
            KitFlavor.HOUSE_909, KitFlavor.ACID_RAVE -> "909 Open Hat"
            KitFlavor.TECHNO_CLUB -> "909 Offbeat Hat"
            KitFlavor.DISCO_BOOGIE -> "Disco Open Hat"
            KitFlavor.GABBER_HARD -> "Hard Open Hat"
            KitFlavor.INDUSTRIAL_EBM -> "EBM Crisp Hat"
            KitFlavor.MINIMAL_MICRO -> "Micro Open Hat"
            KitFlavor.FOOTWORK_JUKE -> "Juke Open Hat"
            KitFlavor.NEO_SOUL -> "Silk Open Hat"
            else -> "Open Hat"
        }
        pads.add(KitPad(6, openHatLabel, ShortArray(0), muteGroup = 1, drumPatch = hatOpen))

        // Pad 7: Rimshot / Sidestick (PRC lane in [GRD], woody shell mode tuned in-key)
        val rimMidi = scale.fifthNote(scale.octaveNote(subKickMidi, 3))
        val rim = DrumSynth.randomPatch(DrumVoice.RIMSHOT, targetFlavor, random).let {
            val minRim = (it.pitchHz * 0.86f).coerceIn(310f, 520f)
            val maxRim = (it.pitchHz * 1.16f).coerceIn(minRim + 35f, 640f)
            it.copy(pitchHz = percussionScaleHz(rimMidi, subKickMidi, scale, minRim, maxRim)).validated()
        }
        val pad7Label = when (targetFlavor) {
            KitFlavor.AMAPIANO_LOG -> "Amapiano Rim"
            KitFlavor.DISCO_BOOGIE -> "Studio Rim"
            KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> "Metal Rim"
            KitFlavor.MINIMAL_MICRO -> "Micro Click Rim"
            KitFlavor.UK_GARAGE -> "2-Step Rim"
            KitFlavor.DUB_REGGAE -> "Dub Cross"
            KitFlavor.DANCEHALL_90S -> "Timbale Rim"
            KitFlavor.BAILE_FUNK -> "Favela Rim"
            KitFlavor.NEO_SOUL -> "Sidestick"
            KitFlavor.REGGAETON -> "Dembow Rim"
            KitFlavor.FOOTWORK_JUKE, KitFlavor.ELECTRO_808 -> "808 Rim"
            KitFlavor.WEST_COAST -> "G-Rim"
            else -> "Rimshot"
        }
        pads.add(KitPad(7, pad7Label, ShortArray(0), muteGroup = 0, drumPatch = rim))

        // Pad 8: Handclap
        val clap = DrumSynth.randomPatch(DrumVoice.CLAP, targetFlavor, random)
        val clapLabel = when (targetFlavor) {
            KitFlavor.HOUSE_909, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE -> "909 Clap"
            KitFlavor.DISCO_BOOGIE -> "Disco Handclap"
            KitFlavor.GABBER_HARD -> "Scream Clap"
            KitFlavor.INDUSTRIAL_EBM -> "EBM Trash Clap"
            KitFlavor.MINIMAL_MICRO -> "Micro Snap"
            KitFlavor.WEST_COAST -> "G-Clap"
            KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT, KitFlavor.RAGE_HYPER -> "Crisp Clap"
            KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB -> "Snap Clap"
            KitFlavor.BAILE_FUNK -> "Funk Clap"
            KitFlavor.NEO_SOUL -> "Finger Snap"
            KitFlavor.REGGAETON -> "Club Clap"
            KitFlavor.DANCEHALL_90S -> "90s Yard Clap"
            KitFlavor.FOOTWORK_JUKE -> "Juke Clap"
            KitFlavor.ELECTRO_808 -> "808 Clap"
            else -> "Clap"
        }
        pads.add(KitPad(8, clapLabel, ShortArray(0), muteGroup = 0, drumPatch = clap))

        // Pad 9: Low Floor Tom / Conga (scale-locked to tonic octave)
        val lowTomMidi = scale.octaveNote(subKickMidi, 1)
        val lowTomHz = percussionScaleHz(lowTomMidi, subKickMidi, scale, 62f, 112f)
        val useCongaOn9 = targetFlavor in setOf(KitFlavor.AMAPIANO_LOG, KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.BAILE_FUNK, KitFlavor.REGGAETON)
        val pad9Patch = if (useCongaOn9) {
            val congaHz = percussionScaleHz(scale.octaveNote(lowTomMidi, 1), subKickMidi, scale, 200f, 320f)
            DrumSynth.randomPatch(DrumVoice.PERC, targetFlavor, random).copy(
                pitchHz = congaHz,
                percMode = PercMode.CONGA
            ).validated()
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
                it.copy(pitchHz = lowTomHz, decayMs = decay).validated()
            }
        }
        val pad9Label = when (targetFlavor) {
            KitFlavor.AMAPIANO_LOG -> "Amapiano Conga"
            KitFlavor.SYNTHWAVE_80S -> "Gated Tom"
            KitFlavor.ELECTRO_808 -> "808 Tom"
            KitFlavor.JERSEY_CLUB -> "Club Tom"
            KitFlavor.DUB_REGGAE -> "Roots Conga"
            KitFlavor.DANCEHALL_90S -> "Yard Conga"
            KitFlavor.BAILE_FUNK -> "Atabaque Conga"
            KitFlavor.REGGAETON -> "Timbale Conga"
            KitFlavor.FOOTWORK_JUKE -> "Juke Tom"
            else -> "Low Tom"
        }
        pads.add(KitPad(9, pad9Label, ShortArray(0), muteGroup = 0, drumPatch = pad9Patch))

        // Pad 10: High Rack Tom / Shaker
        val useShaker = when (targetFlavor) {
            KitFlavor.AMAPIANO_LOG, KitFlavor.LOFI_CHILL, KitFlavor.DISCO_BOOGIE,
            KitFlavor.DUB_REGGAE, KitFlavor.DANCEHALL_90S, KitFlavor.NEO_SOUL, KitFlavor.REGGAETON -> true
            KitFlavor.SYNTHWAVE_80S, KitFlavor.JERSEY_CLUB, KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> false
            else -> random.nextBoolean()
        }
        val hiTomMidi = scale.fifthNote(lowTomMidi)
        val pad10 = if (!useShaker) {
            DrumSynth.randomPatch(DrumVoice.TOM, targetFlavor, random).let {
                it.copy(
                    pitchHz = percussionScaleHz(hiTomMidi, subKickMidi, scale, 120f, 215f),
                    decayMs = random.nextDouble(140.0, 220.0).toFloat()
                ).validated()
            }
        } else {
            DrumSynth.randomPatch(DrumVoice.SHAKER, targetFlavor, random)
        }
        val pad10Label = if (pad10.voice == DrumVoice.TOM) {
            "High Tom"
        } else {
            when (targetFlavor) {
                KitFlavor.AMAPIANO_LOG -> "Log Shaker"
                KitFlavor.DISCO_BOOGIE -> "Disco Cabasa"
                KitFlavor.DUB_REGGAE -> "Dub Shaker"
                KitFlavor.DANCEHALL_90S -> "Yard Shaker"
                KitFlavor.BAILE_FUNK -> "Baile Shaker"
                KitFlavor.MINIMAL_MICRO -> "Micro Shaker"
                KitFlavor.NEO_SOUL -> "Silk Shaker"
                KitFlavor.REGGAETON -> "Maraca Shk"
                KitFlavor.LOFI_CHILL -> "Dusty Shaker"
                else -> "Shaker"
            }
        }
        pads.add(KitPad(10, pad10Label, ShortArray(0), muteGroup = 0, drumPatch = pad10))

        // Pad 11: Cowbell / Ride Cymbal
        val cowbellMidi = scale.fifthNote(scale.octaveNote(subKickMidi, 3))
        val preferCymbal = when (targetFlavor) {
            KitFlavor.DNB_JUNGLE, KitFlavor.DUB_REGGAE, KitFlavor.NEO_SOUL, KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DISCO_BOOGIE -> true
            KitFlavor.MINIMAL_MICRO, KitFlavor.INDUSTRIAL_EBM, KitFlavor.HOUSE_909 -> random.nextDouble() < 0.35
            else -> false
        }
        val pad11 = if (preferCymbal) {
            DrumSynth.randomPatch(DrumVoice.CYMBAL, targetFlavor, random)
        } else {
            DrumSynth.randomPatch(DrumVoice.COWBELL, targetFlavor, random).let {
                val minBell = (it.pitchHz * 0.88f).coerceIn(460f, 760f)
                val maxBell = (it.pitchHz * 1.14f).coerceIn(minBell + 45f, 890f)
                it.copy(pitchHz = percussionScaleHz(cowbellMidi, subKickMidi, scale, minBell, maxBell)).validated()
            }
        }
        val pad11Label = if (pad11.voice == DrumVoice.CYMBAL) {
            when (targetFlavor) {
                KitFlavor.DNB_JUNGLE -> "Break Ride"
                KitFlavor.DISCO_BOOGIE -> "Disco Ride"
                KitFlavor.DUB_REGGAE -> "Dub Crash"
                KitFlavor.NEO_SOUL -> "Dark Crash"
                KitFlavor.INDUSTRIAL_EBM -> "Cold Ride"
                else -> "Cymbal"
            }
        } else {
            when (targetFlavor) {
                KitFlavor.PHONK_DRIFT -> "Phonk Cowbell"
                KitFlavor.TECHNO_CLUB, KitFlavor.ACID_RAVE, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM -> "Metal Clang"
                KitFlavor.RAGE_HYPER -> "Rage Bell"
                KitFlavor.MINIMAL_MICRO -> "Micro Bell"
                KitFlavor.BAILE_FUNK -> "Baile Bell"
                KitFlavor.DANCEHALL_90S -> "Riddim Cowbell"
                KitFlavor.REGGAETON -> "Timbale Bell"
                KitFlavor.FOOTWORK_JUKE -> "Juke Cowbell"
                KitFlavor.ELECTRO_808, KitFlavor.TRAP_DRILL -> "808 Cowbell"
                KitFlavor.HOUSE_909 -> "House Bell"
                else -> "Cowbell"
            }
        }
        pads.add(KitPad(11, pad11Label, ShortArray(0), muteGroup = 0, drumPatch = pad11))

        // Pads 12..15: 4 VA Drum & Percussion Voices (Ghost Snare, Woodblock/Clave, Agogo/Zap, Splash/Cowbell contrast)
        val ghostSnareArticulation = when (targetFlavor) {
            KitFlavor.NEO_SOUL, KitFlavor.LOFI_CHILL, KitFlavor.BOOM_BAP, KitFlavor.DUB_REGGAE, KitFlavor.WEST_COAST, KitFlavor.DISCO_BOOGIE ->
                VoiceArticulation.MUTED
            KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT, KitFlavor.FOOTWORK_JUKE ->
                if (random.nextBoolean()) VoiceArticulation.STANDARD else VoiceArticulation.MUTED
            else -> if (random.nextDouble() < 0.72) VoiceArticulation.SLAP else VoiceArticulation.MUTED
        }
        val ghostSnarePatch = snare1.copy(
            pitchHz = (snare1.pitchHz * random.nextDouble(0.99, 1.05)).toFloat().coerceIn(165f, 325f),
            decayMs = (snare1.decayMs * random.nextDouble(0.42, 0.58)).toFloat().coerceIn(48f, 112f),
            noiseDecayMs = random.nextDouble(38.0, 88.0).toFloat(),
            toneHz = (snare1.toneHz * random.nextDouble(0.76, 0.88)).toFloat().coerceIn(2400f, 14000f),
            snareSnappy = (snare1.snareSnappy * random.nextDouble(0.78, 0.96)).toFloat().coerceIn(0.35f, 0.94f),
            drive = (snare1.drive * 0.72f).coerceIn(0f, 1f),
            level = (snare1.level * 0.84f).coerceIn(0.45f, 0.90f),
            articulation = ghostSnareArticulation
        ).validated()
        val ghostSnareLabel = when (targetFlavor) {
            KitFlavor.ACID_RAVE, KitFlavor.HOUSE_909, KitFlavor.TECH_HOUSE_GROOVE -> "909 Ghost Snr"
            KitFlavor.TECHNO_CLUB -> "909 Tight Ghost"
            KitFlavor.GABBER_HARD -> "Gabber Ghost"
            KitFlavor.INDUSTRIAL_EBM -> "EBM Gate Ghost"
            KitFlavor.DISCO_BOOGIE -> "Disco Ghost"
            KitFlavor.MINIMAL_MICRO -> "Micro Ghost"
            KitFlavor.DNB_JUNGLE, KitFlavor.BREAKCORE_IDM -> "Break Ghost"
            KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL, KitFlavor.NEO_SOUL -> "Brush Ghost"
            KitFlavor.TRAP_DRILL, KitFlavor.DRILL_UK_SLIDE, KitFlavor.PHONK_DRIFT, KitFlavor.RAGE_HYPER -> "Roll Snare"
            KitFlavor.DUBSTEP_BROSTEP -> "Halftime Ghost"
            KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS -> "808 Ghost Snr"
            KitFlavor.SYNTH_FUNK_LINN -> "Linn Ghost"
            KitFlavor.AFROBEATS -> "Afro Ghost"
            KitFlavor.AMAPIANO_LOG -> "Log Ghost"
            KitFlavor.BAILE_FUNK -> "Tambor Ghost"
            KitFlavor.DANCEHALL_90S -> "Yard Ghost"
            KitFlavor.REGGAETON -> "Dembow Ghost"
            KitFlavor.DUB_REGGAE -> "Roots Ghost"
            KitFlavor.UK_GARAGE -> "2-Step Ghost"
            KitFlavor.JERSEY_CLUB -> "Club Ghost"
            KitFlavor.FOOTWORK_JUKE -> "Juke Ghost"
            KitFlavor.SYNTHWAVE_80S -> "Gated Ghost"
            KitFlavor.WEST_COAST -> "G-Funk Ghost"
            KitFlavor.SHATTA, KitFlavor.BELE, KitFlavor.GWO_KA, KitFlavor.RANDOM -> "Ghost Snare"
        }

        val woodblockMidi = scale.octaveNote(subKickMidi, 3)
        val woodblockPatch = DrumSynth.randomPatch(DrumVoice.PERC, targetFlavor, random).copy(
            pitchHz = percussionScaleHz(woodblockMidi, subKickMidi, scale, 420f, 820f),
            decayMs = random.nextDouble(54.0, 120.0).toFloat(),
            sweep = random.nextDouble(0.16, 0.44).toFloat(),
            percMode = PercMode.WOODBLOCK
        ).validated()
        val woodblockLabel = when (targetFlavor) {
            KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS, KitFlavor.FOOTWORK_JUKE -> "808 Clave"
            KitFlavor.ACID_RAVE -> "Acid Clave"
            KitFlavor.HOUSE_909, KitFlavor.TECH_HOUSE_GROOVE -> "Club Clave"
            KitFlavor.DISCO_BOOGIE -> "Studio Block"
            KitFlavor.TECHNO_CLUB, KitFlavor.GABBER_HARD, KitFlavor.INDUSTRIAL_EBM, KitFlavor.DUBSTEP_BROSTEP -> "Metal Block"
            KitFlavor.MINIMAL_MICRO -> "Micro Click"
            KitFlavor.REGGAETON, KitFlavor.BAILE_FUNK, KitFlavor.AFROBEATS -> "Dembow Clave"
            KitFlavor.DANCEHALL_90S -> "Yard Clave"
            KitFlavor.UK_GARAGE, KitFlavor.JERSEY_CLUB -> "2-Step Block"
            KitFlavor.AMAPIANO_LOG -> "Log Block"
            KitFlavor.DUB_REGGAE -> "Roots Wood"
            KitFlavor.BOOM_BAP -> "Dusty Block"
            KitFlavor.LOFI_CHILL -> "Tape Wood"
            KitFlavor.NEO_SOUL -> "Pocket Block"
            KitFlavor.TRAP_DRILL, KitFlavor.DRILL_UK_SLIDE, KitFlavor.PHONK_DRIFT -> "Trap Wood"
            KitFlavor.DNB_JUNGLE -> "Jungle Clave"
            KitFlavor.BREAKCORE_IDM -> "Drill Block"
            KitFlavor.RAGE_HYPER -> "Hyper Clave"
            KitFlavor.SYNTHWAVE_80S, KitFlavor.SYNTH_FUNK_LINN -> "Linn Woodblock"
            KitFlavor.WEST_COAST -> "West Clave"
            KitFlavor.SHATTA, KitFlavor.BELE, KitFlavor.GWO_KA, KitFlavor.RANDOM -> "Woodblock"
        }

        val isZapPercGenre = targetFlavor in setOf(
            KitFlavor.ACID_RAVE, KitFlavor.ELECTRO_808, KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER,
            KitFlavor.SYNTHWAVE_80S, KitFlavor.SYNTH_FUNK_LINN, KitFlavor.BREAKCORE_IDM, KitFlavor.FOOTWORK_JUKE,
            KitFlavor.MIAMI_BASS, KitFlavor.JERSEY_CLUB, KitFlavor.DANCEHALL_90S, KitFlavor.GABBER_HARD,
            KitFlavor.INDUSTRIAL_EBM, KitFlavor.DUBSTEP_BROSTEP
        )
        val agogoMidi = scale.fifthNote(woodblockMidi)
        val agogoPatch = DrumSynth.randomPatch(DrumVoice.PERC, targetFlavor, random).copy(
            pitchHz = percussionScaleHz(agogoMidi, subKickMidi, scale, if (isZapPercGenre) 580f else 500f, if (isZapPercGenre) 960f else 880f),
            decayMs = random.nextDouble(if (isZapPercGenre) 105.0 else 125.0, if (isZapPercGenre) 200.0 else 235.0).toFloat(),
            sweep = random.nextDouble(if (isZapPercGenre) 0.45 else 0.20, if (isZapPercGenre) 0.80 else 0.48).toFloat(),
            drive = random.nextDouble(if (isZapPercGenre) 0.22 else 0.10, if (isZapPercGenre) 0.48 else 0.28).toFloat(),
            percMode = PercMode.AGOGO
        ).validated()
        val agogoLabel = when (targetFlavor) {
            KitFlavor.DANCEHALL_90S -> "Riddim Zap"
            KitFlavor.ACID_RAVE, KitFlavor.ELECTRO_808, KitFlavor.TECHNO_CLUB,
            KitFlavor.RAGE_HYPER, KitFlavor.SYNTHWAVE_80S, KitFlavor.SYNTH_FUNK_LINN,
            KitFlavor.BREAKCORE_IDM, KitFlavor.FOOTWORK_JUKE, KitFlavor.GABBER_HARD,
            KitFlavor.INDUSTRIAL_EBM, KitFlavor.DUBSTEP_BROSTEP -> "Analog Zap"
            KitFlavor.DISCO_BOOGIE -> "Disco Bell"
            KitFlavor.MINIMAL_MICRO -> "Micro Blip"
            KitFlavor.MIAMI_BASS -> "Miami Zap"
            KitFlavor.JERSEY_CLUB -> "Club Zap"
            KitFlavor.BAILE_FUNK, KitFlavor.AFROBEATS, KitFlavor.REGGAETON -> "Agogo High"
            KitFlavor.AMAPIANO_LOG, KitFlavor.HOUSE_909, KitFlavor.TECH_HOUSE_GROOVE -> "Club Agogo"
            KitFlavor.UK_GARAGE -> "Skip Agogo"
            KitFlavor.DUB_REGGAE -> "Dub Agogo"
            KitFlavor.TRAP_DRILL, KitFlavor.DRILL_UK_SLIDE -> "Drill Bell"
            KitFlavor.PHONK_DRIFT -> "Memphis Perc"
            KitFlavor.DNB_JUNGLE -> "Jungle Perc"
            KitFlavor.BOOM_BAP -> "Boom Agogo"
            KitFlavor.LOFI_CHILL -> "Dusty Agogo"
            KitFlavor.NEO_SOUL -> "Pocket Agogo"
            KitFlavor.WEST_COAST -> "G-Funk Perc"
            KitFlavor.SHATTA, KitFlavor.BELE, KitFlavor.GWO_KA, KitFlavor.RANDOM -> "Agogo Bell"
        }

        val pad15Pair = if (preferCymbal) {
            val bellPatch = DrumSynth.randomPatch(DrumVoice.COWBELL, targetFlavor, random).let {
                val minBell = (it.pitchHz * 0.88f).coerceIn(460f, 760f)
                val maxBell = (it.pitchHz * 1.14f).coerceIn(minBell + 45f, 890f)
                it.copy(pitchHz = percussionScaleHz(cowbellMidi, subKickMidi, scale, minBell, maxBell)).validated()
            }
            val bellLabel = when (targetFlavor) {
                KitFlavor.DNB_JUNGLE -> "Break Cowbell"
                KitFlavor.DUB_REGGAE -> "Dub Cowbell"
                KitFlavor.NEO_SOUL -> "Silk Bell"
                KitFlavor.LOFI_CHILL -> "Lo-Fi Bell"
                KitFlavor.BOOM_BAP -> "Boom Cowbell"
                else -> "Cowbell"
            }
            bellPatch to bellLabel
        } else {
            val splashPatch = DrumSynth.randomPatch(DrumVoice.CYMBAL, targetFlavor, random).copy(
                decayMs = random.nextDouble(210.0, 395.0).toFloat(),
                toneHz = random.nextDouble(12800.0, 16800.0).toFloat(),
                articulation = if (targetFlavor in setOf(KitFlavor.HOUSE_909, KitFlavor.UK_GARAGE, KitFlavor.WEST_COAST) && random.nextBoolean()) {
                    VoiceArticulation.RIDE
                } else {
                    VoiceArticulation.STANDARD
                }
            ).validated()
            val splashLabel = when (targetFlavor) {
                KitFlavor.DANCEHALL_90S -> "Yard Splash"
                KitFlavor.DISCO_BOOGIE -> "Disco Splash"
                KitFlavor.HOUSE_909 -> "909 Splash"
                KitFlavor.GABBER_HARD -> "Gabber Crash"
                KitFlavor.INDUSTRIAL_EBM -> "EBM Crash"
                KitFlavor.MINIMAL_MICRO -> "Micro Splash"
                KitFlavor.ELECTRO_808, KitFlavor.MIAMI_BASS -> "808 Splash"
                KitFlavor.ACID_RAVE, KitFlavor.TECHNO_CLUB, KitFlavor.RAGE_HYPER -> "Acid Crash"
                KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT -> "Trap Crash"
                KitFlavor.BREAKCORE_IDM -> "Amen Crash"
                KitFlavor.SYNTHWAVE_80S -> "80s Crash"
                KitFlavor.REGGAETON -> "Dembow Crash"
                KitFlavor.JERSEY_CLUB -> "Club Crash"
                KitFlavor.UK_GARAGE -> "2-Step Splash"
                KitFlavor.AFROBEATS -> "Afro Splash"
                KitFlavor.AMAPIANO_LOG -> "Log Splash"
                KitFlavor.BAILE_FUNK -> "Baile Splash"
                KitFlavor.FOOTWORK_JUKE -> "Juke Splash"
                KitFlavor.WEST_COAST -> "West Splash"
                else -> "Splash Cym"
            }
            splashPatch to splashLabel
        }

        val upperDrumPads = listOf(
            ghostSnarePatch to ghostSnareLabel,
            woodblockPatch to woodblockLabel,
            agogoPatch to agogoLabel,
            pad15Pair
        )
        upperDrumPads.forEachIndexed { idx, (patch, label) ->
            checked()
            val padIdx = 12 + idx
            pads.add(
                KitPad(
                    padIndex = padIdx,
                    name = label,
                    pcm = ShortArray(0),
                    muteGroup = 0,
                    drumPatch = patch
                )
            )
        }

        // The paired 808 pads keep their established rendering path; batch the VA drum pads only.
        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            val patch = pad.drumPatch
            if (patch != null && pad.padIndex in activePadIndices) pad.copy(pcm = DrumSynth.render(patch, checkCancelled = checked)) else pad
        }
        val activeCount = pads.count { it.drumPatch != null && it.padIndex in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(pads, renderPad) else pads.mapIndexed(renderPad)
        checked()
        return result
    }
}
