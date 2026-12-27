package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/**
 * Sound-design genres (+ ANY wildcard) for the [AFR] African Percussion & Poly-Rhythmic Ensemble Engine.
 */
enum class AfricanPercGenre(
    val displayName: String,
    val shortLabel: String,
    val description: String
) {
    WEST_AFRICAN_MANDE("West African Mande", "Mande", "Dunun trio, goblet djembe, tama talking drum & balafon"),
    AFROBEAT_LAGOS("Afrobeat Lagos", "Afrobeat", "Punchy ashiko/conga groove, gankogui bells & crisp shekere"),
    AMAPIANO_LOG("Amapiano & Afro-Log", "Amapiano", "Deep wooden log-drum sub thumps, shaker sweeps & rim clicks"),
    ETHIO_GROOVE("Ethio-Jazz Groove", "Ethio", "Warm kebero skin & rim, talking-drum bends, balafon & mbira"),
    CONGOLESE_SOUKOUS("Congolese Soukous", "Soukous", "Bright talking drums, lokole slit-log & high iron bells"),
    NYABINGHI_ROOTS("Nyabinghi Roots", "Nyabinghi", "Deep fundeh/repeater drums, calabash thuds & gourd rattle"),
    GNAGA_MOROCCAN("Moroccan Gnawa & Krakeb", "Gnawa", "Deep tbel pulse, iron qraqeb clatters & trance buzz"),
    AFRO_HOUSE_TRIBAL("Afro-House & Tribal Tech", "Afro House", "Tight club djembe/conga rollers, crisp shakers & warm log bass"),
    SHONA_MBIRA_ZIM("Zimbabwe Shona Mbira", "Shona Mbira", "Interlocking hosho gourd shakers, deep ngoma & buzzing dezze mbira"),
    SENEGAL_SABAR("Senegalese Sabar & Tama", "Sabar", "High-tension sabar stick cracks, rapid tama pitch bends & bass gorong"),
    GHANA_KPATSA_EWE("Ghana Ewe & Kpanlogo", "Kpanlogo", "Tight Ewe atsimevu/kagan drums, interlocking gankogui bells & axatse rattles"),
    NIGERIA_FUJI_BATA("Nigeria Fuji & Bata", "Fuji Bata", "Hyper-expressive talking-drum bends, sharp bata slap & sekere groove"),
    SOUTH_AFRICA_GQOM("South Africa Gqom & Kwaito", "Gqom", "Dark sub-heavy broken log-drums, hypnotic tom thuds & gritty warehouse snaps"),
    DESERT_TUAREG_TINDE("Tuareg Tinde & Sahara", "Tuareg", "Deep mortar tinde thumps, dry desert claps, hypnotic calabash & sand shakers"),
    ANY("Random / Any", "Any", "Randomly pick an African percussion style"),
    SHATTA("Shatta Martinique", "Shatta", "Deep kicks and dry percussion"),
    BELE("Bèlè Martinique", "Bèlè", "Tanbou and tibwa"),
    GWO_KA("Gwo Ka Guadeloupe", "Gwo Ka", "Boula, makè and chacha");

    val label: String get() = displayName
    val tagline: String get() = description
}

enum class AfricanPercVoice(val shortLabel: String) {
    DUNUN_BASS("DUN"),
    LOG_DRUM("LOG"),
    DJEMBE_OPEN("DJM"),
    DJEMBE_SLAP("SLP"),
    DJEMBE_MUTE("MUT"),
    TAMA_TALKING("TAM"),
    GANKOGUI_BELL("BEL"),
    SHEKERE_RATTLE("SHK"),
    BALAFON_BAR("BLF"),
    MBIRA_TINE("MBR"),
    KEBERO_RIM("RIM"),
    KEBERO_SKIN("KEB"),
    DJEMBE_BASS("DBS"),
    DJEMBE_FLAM("DFL")
}

data class AfricanPercPatch(
    val voiceType: AfricanPercVoice = AfricanPercVoice.DJEMBE_OPEN,
    val fundamentalHz: Float = 165f,
    val decayMs: Float = 280f,
    val pitchBendSemi: Float = 4f,
    val pitchBendMs: Float = 55f,
    val pitchBendUp: Boolean = false,
    val cavityHz: Float = 92f,
    val cavityMix: Float = 0.42f,
    val buzzAmount: Float = 0.18f,
    val rattleDensity: Float = 0.45f,
    val cutoffHz: Float = 6200f,
    val resonanceQ: Float = 1.4f,
    val drive: Float = 0.22f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val level: Float = 0.88f,
    val seed: Int = 1,
    val referenceCalibrated: Boolean = false
) {
    fun validated(): AfricanPercPatch = copy(
        fundamentalHz = (if (fundamentalHz.isFinite()) fundamentalHz else 165f).coerceIn(38f, 1800f),
        decayMs = (if (decayMs.isFinite()) decayMs else 280f).coerceIn(45f, 1600f),
        pitchBendSemi = (if (pitchBendSemi.isFinite()) pitchBendSemi else 4f).coerceIn(-18f, 18f),
        pitchBendMs = (if (pitchBendMs.isFinite()) pitchBendMs else 55f).coerceIn(10f, 360f),
        cavityHz = (if (cavityHz.isFinite()) cavityHz else 92f).coerceIn(45f, 950f),
        cavityMix = (if (cavityMix.isFinite()) cavityMix else 0.42f).coerceIn(0f, 1f),
        buzzAmount = (if (buzzAmount.isFinite()) buzzAmount else 0.18f).coerceIn(0f, 1f),
        rattleDensity = (if (rattleDensity.isFinite()) rattleDensity else 0.45f).coerceIn(0f, 1f),
        cutoffHz = (if (cutoffHz.isFinite()) cutoffHz else 6200f).coerceIn(400f, 16000f),
        resonanceQ = (if (resonanceQ.isFinite()) resonanceQ else 1.4f).coerceIn(0.5f, 6.0f),
        drive = (if (drive.isFinite()) drive else 0.22f).coerceIn(0f, 1f),
        level = (if (level.isFinite()) level else 0.88f).coerceIn(0f, 1f)
    )
}

private data class AfricanGenreProfile(
    val decay: Float = 1f,
    val bend: Float = 1f,
    val cavity: Float = 0f,
    val buzz: Float = 0f,
    val rattle: Float = 0f,
    val cutoff: Float = 1f,
    val resonance: Float = 1f,
    val drive: Float = 0f,
    val character: DriveCharacter? = null
)

private fun AfricanPercGenre.profile(): AfricanGenreProfile = when (this) {
    AfricanPercGenre.ANY -> AfricanGenreProfile()
    AfricanPercGenre.WEST_AFRICAN_MANDE -> AfricanGenreProfile(1.08f, 1.05f, .05f, .04f, .04f, .98f, 1.04f)
    AfricanPercGenre.AFROBEAT_LAGOS -> AfricanGenreProfile(.92f, .92f, -.02f, -.02f, .06f, 1.10f, 1.02f, .02f)
    AfricanPercGenre.AMAPIANO_LOG -> AfricanGenreProfile(1.06f, 1.22f, -.04f, -.02f, -.04f, .72f, .92f, .10f, DriveCharacter.TUBE_ASYMMETRIC)
    AfricanPercGenre.ETHIO_GROOVE -> AfricanGenreProfile(1.14f, 1.08f, .08f, .04f, -.02f, .86f, 1.12f, .02f, DriveCharacter.TAPE_WARMTH)
    AfricanPercGenre.CONGOLESE_SOUKOUS -> AfricanGenreProfile(.84f, 1.18f, .02f, .00f, .04f, 1.08f, 1.06f, .04f)
    AfricanPercGenre.NYABINGHI_ROOTS -> AfricanGenreProfile(1.20f, .90f, .10f, .04f, .04f, .76f, 1.04f, .03f, DriveCharacter.TAPE_WARMTH)
    AfricanPercGenre.GNAGA_MOROCCAN -> AfricanGenreProfile(.94f, .82f, .08f, .18f, .12f, 1.00f, 1.18f, .07f, DriveCharacter.WAVEFOLD)
    AfricanPercGenre.AFRO_HOUSE_TRIBAL -> AfricanGenreProfile(.80f, 1.04f, -.04f, -.02f, .02f, 1.04f, 1.10f, .08f, DriveCharacter.TUBE_ASYMMETRIC)
    AfricanPercGenre.SHONA_MBIRA_ZIM -> AfricanGenreProfile(1.10f, .94f, .04f, .16f, .10f, .92f, 1.16f, .02f)
    AfricanPercGenre.SENEGAL_SABAR -> AfricanGenreProfile(.76f, 1.30f, -.02f, .10f, -.04f, 1.18f, 1.22f, .08f, DriveCharacter.WAVEFOLD)
    AfricanPercGenre.GHANA_KPATSA_EWE -> AfricanGenreProfile(.88f, 1.02f, -.02f, .06f, .06f, 1.12f, 1.10f, .04f)
    AfricanPercGenre.NIGERIA_FUJI_BATA -> AfricanGenreProfile(.96f, 1.38f, .02f, .08f, .00f, 1.08f, 1.16f, .09f, DriveCharacter.WAVEFOLD)
    AfricanPercGenre.SOUTH_AFRICA_GQOM -> AfricanGenreProfile(1.16f, 1.20f, -.04f, -.02f, -.06f, .66f, .94f, .14f, DriveCharacter.TUBE_ASYMMETRIC)
    AfricanPercGenre.DESERT_TUAREG_TINDE -> AfricanGenreProfile(.86f, .86f, .12f, .10f, .14f, .82f, 1.08f, .04f)
    AfricanPercGenre.SHATTA -> AfricanGenreProfile(.72f, 1.26f, -.06f, .02f, .04f, 1.14f, 1.12f, .12f, DriveCharacter.TUBE_ASYMMETRIC)
    AfricanPercGenre.BELE -> AfricanGenreProfile(.88f, 1.12f, .04f, .04f, .10f, 1.06f, 1.12f, .03f)
    AfricanPercGenre.GWO_KA -> AfricanGenreProfile(.96f, 1.18f, .07f, .08f, .12f, 1.10f, 1.16f, .04f)
}

private fun AfricanPercPatch.withGenreProfile(genre: AfricanPercGenre): AfricanPercPatch {
    val p = genre.profile()
    return copy(
        decayMs = decayMs * p.decay,
        pitchBendSemi = pitchBendSemi * p.bend,
        cavityMix = cavityMix + p.cavity,
        buzzAmount = buzzAmount + p.buzz,
        rattleDensity = rattleDensity + p.rattle,
        cutoffHz = cutoffHz * p.cutoff,
        resonanceQ = resonanceQ * p.resonance,
        drive = drive + p.drive,
        driveCharacter = p.character ?: driveCharacter
    ).validated()
}

/**
 * Pure Kotlin [AFR] African Percussion Ensemble Orchestrator.
 *
 * Routes every African percussion voice exclusively to the best-suited specialized engine:
 * - [MembraneDrumSynth]: Dunun, Gorong, Tbel, and Kebero skin drums
 * - [ModalDrumSynth]: Tama talking drum bends, Kebero rim, Gankogui bells, Balafon bars, Mbira tines & Lokole log drums
 * - [HandPercSynth]: Djembe / Ashiko / Sabar open, slap, flam & mute strokes plus Shekere / Hosho gourd shakers
 */
object AfricanPercSynth {
    private val SR get() = OfflineRenderRate.current

    fun resolveGenre(genre: AfricanPercGenre, random: Random): AfricanPercGenre {
        if (genre != AfricanPercGenre.ANY) return genre
        return AfricanPercGenre.entries.filter { it != AfricanPercGenre.ANY }.random(random)
    }

    fun randomPatch(
        voiceType: AfricanPercVoice,
        genre: AfricanPercGenre = AfricanPercGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default
    ): AfricanPercPatch {
        val g = resolveGenre(genre, random)
        val subMidi = MusicalScale.subKickMidiNote(rootNote)
        val seed = random.nextInt(1, 999999)
        val spec = when (voiceType) {
            AfricanPercVoice.DUNUN_BASS -> floatArrayOf(46f, 165f, 380f, 10.5f, 0.62f, 3100f)
            AfricanPercVoice.LOG_DRUM -> floatArrayOf(44f, 185f, 410f, 12.0f, 0.48f, 2500f)
            AfricanPercVoice.DJEMBE_BASS -> floatArrayOf(75f, 112f, 235f, 9.0f, 0.66f, 3200f)
            AfricanPercVoice.DJEMBE_OPEN -> floatArrayOf(290f, 440f, 240f, 5.5f, 0.44f, 5600f)
            AfricanPercVoice.DJEMBE_SLAP -> floatArrayOf(290f, 460f, 145f, 7.5f, 0.24f, 9200f)
            AfricanPercVoice.DJEMBE_FLAM -> floatArrayOf(215f, 440f, 185f, 6.5f, 0.30f, 8400f)
            AfricanPercVoice.DJEMBE_MUTE -> floatArrayOf(140f, 290f, 115f, 3.0f, 0.38f, 4200f)
            AfricanPercVoice.TAMA_TALKING -> floatArrayOf(150f, 390f, 290f, 8.5f, 0.34f, 6800f)
            AfricanPercVoice.GANKOGUI_BELL -> floatArrayOf(420f, 1580f, 270f, 0.8f, 0.22f, 11200f)
            AfricanPercVoice.SHEKERE_RATTLE -> floatArrayOf(920f, 1780f, 195f, 0f, 0.18f, 11800f)
            AfricanPercVoice.BALAFON_BAR -> floatArrayOf(220f, 760f, 340f, 0.5f, 0.46f, 7400f)
            AfricanPercVoice.MBIRA_TINE -> floatArrayOf(320f, 1180f, 460f, 0.4f, 0.30f, 8600f)
            AfricanPercVoice.KEBERO_RIM -> floatArrayOf(480f, 980f, 88f, 0.8f, 0.16f, 9200f)
            AfricanPercVoice.KEBERO_SKIN -> floatArrayOf(64f, 260f, 285f, 6.5f, 0.54f, 4600f)
        }
        val minHz = spec[0]
        val maxHz = spec[1]
        val baseDecay = spec[2]
        val baseBend = spec[3]
        val baseCavMix = spec[4]
        val baseCut = spec[5]
        val hz = percussionScaleHz(subMidi + random.nextInt(0, 36), subMidi, scale, minHz, maxHz)
        val vintage = when {
            g == AfricanPercGenre.SOUTH_AFRICA_GQOM || g == AfricanPercGenre.DESERT_TUAREG_TINDE ->
                if (random.nextBoolean()) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
            random.nextInt(7) == 0 -> VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (g) {
            AfricanPercGenre.AMAPIANO_LOG, AfricanPercGenre.AFRO_HOUSE_TRIBAL, AfricanPercGenre.SOUTH_AFRICA_GQOM -> DriveCharacter.TUBE_ASYMMETRIC
            AfricanPercGenre.SENEGAL_SABAR, AfricanPercGenre.GNAGA_MOROCCAN, AfricanPercGenre.NIGERIA_FUJI_BATA -> DriveCharacter.WAVEFOLD
            else -> DriveCharacter.entries[random.nextInt(3)]
        }
        val bendUp = voiceType == AfricanPercVoice.TAMA_TALKING && (g == AfricanPercGenre.NIGERIA_FUJI_BATA || random.nextBoolean())
        val patch = AfricanPercPatch(
            voiceType = voiceType,
            fundamentalHz = hz,
            decayMs = baseDecay * (0.68f + random.nextFloat() * 0.64f),
            pitchBendSemi = if (baseBend == 0f) 0f else baseBend * (0.62f + random.nextFloat() * 0.72f),
            pitchBendMs = 22f + random.nextFloat() * 78f,
            pitchBendUp = bendUp,
            cavityHz = (hz * (0.65f + random.nextFloat() * 0.45f)).coerceIn(48f, 720f),
            cavityMix = (baseCavMix + (random.nextFloat() - 0.5f) * 0.24f).coerceIn(0.08f, 0.85f),
            buzzAmount = if (g == AfricanPercGenre.GNAGA_MOROCCAN || g == AfricanPercGenre.SHONA_MBIRA_ZIM) {
                0.26f + random.nextFloat() * 0.34f
            } else {
                0.08f + random.nextFloat() * 0.26f
            },
            rattleDensity = 0.28f + random.nextFloat() * 0.62f,
            cutoffHz = (baseCut * (0.76f + random.nextFloat() * 0.48f)).coerceIn(900f, 14800f),
            resonanceQ = 0.9f + random.nextFloat() * 1.8f,
            drive = 0.14f + random.nextFloat() * 0.32f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = seed
        )
        val p = AfricanPercCalibration.voice(patch).withGenreProfile(g)
        return if (SynthesisRenderProfile.current.expressive) p.acousticStrike(0, p.acousticSource("")) else p
    }

    fun generateRandomAfricanPercKit(
        genre: AfricanPercGenre = AfricanPercGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val g = resolveGenre(genre, random)
        val parts = if (SynthesisRenderProfile.current.expressive) g.acousticParts() else null
        if (g in setOf(AfricanPercGenre.SHATTA, AfricanPercGenre.BELE, AfricanPercGenre.GWO_KA)) {
            val rootMult = CaribbeanVoicing.rootMultiplier(rootNote)
            val kitTuneMult = CaribbeanVoicing.semiJitter(rootMult, 0.8, random)
            val specs = if (g == AfricanPercGenre.SHATTA) {
                val names = listOf("Kick Sub", "Kick Short", "Kick Punch", "Rim", "Slap", "Mute", "Flam", "Shaker", "Tom Low", "Tom Mid", "Tom High", "Stick", "Rattle", "Shaker Short", "Wood", "Metal")
                val voices = listOf(AfricanPercVoice.DUNUN_BASS, AfricanPercVoice.DUNUN_BASS, AfricanPercVoice.LOG_DRUM, AfricanPercVoice.KEBERO_RIM, AfricanPercVoice.DJEMBE_SLAP, AfricanPercVoice.DJEMBE_MUTE, AfricanPercVoice.DJEMBE_FLAM, AfricanPercVoice.SHEKERE_RATTLE, AfricanPercVoice.KEBERO_SKIN, AfricanPercVoice.DJEMBE_OPEN, AfricanPercVoice.DJEMBE_OPEN, AfricanPercVoice.KEBERO_RIM, AfricanPercVoice.SHEKERE_RATTLE, AfricanPercVoice.SHEKERE_RATTLE, AfricanPercVoice.BALAFON_BAR, AfricanPercVoice.GANKOGUI_BELL)
                val hz = listOf(46f, 54f, 65f, 850f, 310f, 220f, 280f, 1250f, 100f, 160f, 240f, 950f, 1100f, 1500f, 650f, 1200f)
                names.indices.map { i ->
                    val baseDecay = if (i == 0) 340f else if (i < 3) 180f else 90f
                    val tunedHz = when (i) {
                        0 -> CaribbeanVoicing.shattaKickHz(rootNote, false, random)
                        1, 2 -> CaribbeanVoicing.shattaKickHz(rootNote, true, random)
                        else -> CaribbeanVoicing.semiJitter(if (voices[i] != AfricanPercVoice.SHEKERE_RATTLE) hz[i] * rootMult else hz[i], 1.5, random)
                    }
                    names[i] to AfricanPercPatch(
                        voiceType = voices[i],
                        fundamentalHz = tunedHz,
                        decayMs = CaribbeanVoicing.jitter(baseDecay, 0.24, random),
                        pitchBendSemi = if (i < 3) CaribbeanVoicing.range(9.0, 15.5, random) else CaribbeanVoicing.range(0.4, 2.4, random),
                        cavityMix = if (i < 3) CaribbeanVoicing.range(0.42, 0.72, random) else CaribbeanVoicing.range(0.18, 0.48, random),
                        rattleDensity = CaribbeanVoicing.range(0.48, 0.88, random),
                        cutoffHz = if (i < 3) CaribbeanVoicing.range(2100.0, 3800.0, random) else CaribbeanVoicing.range(8200.0, 13000.0, random),
                        drive = CaribbeanVoicing.range(0.18, 0.44, random),
                        level = if (i == 15) 0.66f else 0.88f,
                        seed = random.nextInt(1, 999999)
                    )
                }
            } else CaribbeanVoicing.specs(g == AfricanPercGenre.BELE).map { v ->
                val voice = when (v.kind) {
                    1 -> AfricanPercVoice.KEBERO_RIM
                    2 -> AfricanPercVoice.SHEKERE_RATTLE
                    else -> when (v.stroke) {
                        1 -> AfricanPercVoice.DJEMBE_SLAP
                        2 -> AfricanPercVoice.DJEMBE_MUTE
                        3 -> AfricanPercVoice.TAMA_TALKING
                        else -> if (v.name.endsWith("Bass")) AfricanPercVoice.DUNUN_BASS else AfricanPercVoice.KEBERO_SKIN
                    }
                }
                v.name to AfricanPercPatch(
                    voiceType = voice,
                    fundamentalHz = CaribbeanVoicing.semiJitter(v.hz * kitTuneMult, 1.3, random),
                    decayMs = CaribbeanVoicing.jitter(v.decay, 0.22, random),
                    pitchBendSemi = if (v.stroke == 3 && v.kind == 0) CaribbeanVoicing.range(2.2, 4.8, random) else CaribbeanVoicing.range(0.0, 1.2, random),
                    pitchBendUp = v.stroke == 3 && v.kind == 0,
                    cavityMix = if (v.kind == 0) CaribbeanVoicing.range(0.36, 0.64, random) else CaribbeanVoicing.range(0.08, 0.26, random),
                    rattleDensity = CaribbeanVoicing.range(0.45, 0.85, random),
                    cutoffHz = if (v.kind == 0) CaribbeanVoicing.range(5000.0, 8200.0, random) else CaribbeanVoicing.range(9200.0, 13600.0, random),
                    drive = CaribbeanVoicing.range(0.06, 0.22, random),
                    seed = random.nextInt(1, 999999)
                )
            }
            return specs.mapIndexed { idx, (name, raw) ->
                checkCancelled()
                val alt = parts?.select(idx, raw.seed)
                val voiced = (alt?.african(raw, rootNote, scale) ?: raw).withGenreProfile(g)
                val patch = if (parts == null) voiced else voiced.acousticStrike(idx, alt?.source ?: voiced.acousticSource(name))
                KitPad(padIndex = idx, name = alt?.name ?: name,
                    pcm = if (idx in activePadIndices) renderPad(patch, checkCancelled = checkCancelled) else ShortArray(0),
                    muteGroup = if (g == AfricanPercGenre.SHATTA && idx < 3) ChokeGroups.BASS else 0, africanPercPatch = patch)
            }
        }
        val subMidi = MusicalScale.subKickMidiNote(rootNote)
        val scaleNotes = scale.generateNotes(subMidi, 24)
        fun pickScaleMidi(minIdx: Int, maxIdx: Int): Int {
            val lo = minIdx.coerceIn(0, scaleNotes.lastIndex)
            val hi = maxIdx.coerceIn(lo, scaleNotes.lastIndex)
            return scaleNotes[random.nextInt(lo, hi + 1)]
        }

        val bassHz = Sub808Synth.midiToHz(subMidi).toFloat().coerceIn(42f, 88f)
        val djembeBassMidi = scale.quantizeSemitoneOffset(subMidi, 5)
        val djembeCavityHz = percussionScaleHz(djembeBassMidi, subMidi, scale, 75f, 112f)
        val fifthMidi = pickScaleMidi(3, 6)
        val octMidi = pickScaleMidi(5, 9)
        val thirdMidi = pickScaleMidi(7, 12)
        val upperFifthMidi = pickScaleMidi(10, 15)
        val upperOctMidi = pickScaleMidi(13, 19)
        val melodicMidiA = pickScaleMidi(14, 21)
        val melodicMidiB = pickScaleMidi(15, 23)
        val bellLoHz = percussionScaleHz(upperOctMidi + 7, subMidi, scale, 400f, 820f)
        val bellHiHz = percussionScaleHz(upperOctMidi + 14, subMidi, scale, maxOf(620f, bellLoHz * 1.20f), 1640f)

        val isTuareg = g == AfricanPercGenre.DESERT_TUAREG_TINDE
        val isKpatsa = g == AfricanPercGenre.GHANA_KPATSA_EWE
        val isAfroHouse = g == AfricanPercGenre.AFRO_HOUSE_TRIBAL
        val vintage = VintageMode.CLEAN_16BIT
        val driveChar = when (g) {
            AfricanPercGenre.AMAPIANO_LOG, AfricanPercGenre.AFRO_HOUSE_TRIBAL, AfricanPercGenre.SOUTH_AFRICA_GQOM -> DriveCharacter.TUBE_ASYMMETRIC
            AfricanPercGenre.SENEGAL_SABAR, AfricanPercGenre.GNAGA_MOROCCAN, AfricanPercGenre.NIGERIA_FUJI_BATA -> DriveCharacter.WAVEFOLD
            else -> if (random.nextInt(4) == 0) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH
        }
        val driveBase = when (g) {
            AfricanPercGenre.AMAPIANO_LOG, AfricanPercGenre.AFROBEAT_LAGOS, AfricanPercGenre.AFRO_HOUSE_TRIBAL, AfricanPercGenre.GHANA_KPATSA_EWE -> 0.28f
            AfricanPercGenre.NYABINGHI_ROOTS, AfricanPercGenre.SENEGAL_SABAR, AfricanPercGenre.GNAGA_MOROCCAN, AfricanPercGenre.SOUTH_AFRICA_GQOM, AfricanPercGenre.NIGERIA_FUJI_BATA -> 0.34f
            AfricanPercGenre.DESERT_TUAREG_TINDE -> 0.24f
            else -> 0.20f
        }
        fun nextSeed() = random.nextInt(1, 999999)
        fun vary(base: Float, pct: Float) = base * (1f + (random.nextFloat() * 2f - 1f) * pct)

        val isAmapiano = g == AfricanPercGenre.AMAPIANO_LOG || g == AfricanPercGenre.AFRO_HOUSE_TRIBAL || g == AfricanPercGenre.SOUTH_AFRICA_GQOM
        val isGqom = g == AfricanPercGenre.SOUTH_AFRICA_GQOM
        val isAfrobeat = g == AfricanPercGenre.AFROBEAT_LAGOS || g == AfricanPercGenre.GHANA_KPATSA_EWE
        val isFuji = g == AfricanPercGenre.NIGERIA_FUJI_BATA
        val isEthio = g == AfricanPercGenre.ETHIO_GROOVE
        val isSoukous = g == AfricanPercGenre.CONGOLESE_SOUKOUS
        val isNyabinghi = g == AfricanPercGenre.NYABINGHI_ROOTS
        val isGnawa = g == AfricanPercGenre.GNAGA_MOROCCAN
        val isShona = g == AfricanPercGenre.SHONA_MBIRA_ZIM
        val isSabar = g == AfricanPercGenre.SENEGAL_SABAR

        val bassLabel0 = when (g) {
            AfricanPercGenre.AMAPIANO_LOG -> "Log Drum Lo"
            AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Tribal Log Sub"
            AfricanPercGenre.SOUTH_AFRICA_GQOM -> "Gqom Sub Log"
            AfricanPercGenre.AFROBEAT_LAGOS -> "Ashiko Bass"
            AfricanPercGenre.GHANA_KPATSA_EWE -> "Atsimevu Bass"
            AfricanPercGenre.NIGERIA_FUJI_BATA -> "Iya Ilu Bass"
            AfricanPercGenre.DESERT_TUAREG_TINDE -> "Tinde Mortar"
            AfricanPercGenre.ETHIO_GROOVE -> "Kebero Bass"
            AfricanPercGenre.CONGOLESE_SOUKOUS -> "Lokole Bass"
            AfricanPercGenre.NYABINGHI_ROOTS -> "Nyabinghi Bass"
            AfricanPercGenre.GNAGA_MOROCCAN -> "Tbel Bass"
            AfricanPercGenre.SHONA_MBIRA_ZIM -> "Ngoma Bass"
            AfricanPercGenre.SENEGAL_SABAR -> "Gorong Bass"
            else -> "Dunun Bass"
        }
        val bassLabel1 = when (g) {
            AfricanPercGenre.AMAPIANO_LOG -> "Log Drum Hi"
            AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Afro Kick Log"
            AfricanPercGenre.SOUTH_AFRICA_GQOM -> "Gqom Tom Lo"
            AfricanPercGenre.AFROBEAT_LAGOS -> "Conga Lo"
            AfricanPercGenre.GHANA_KPATSA_EWE -> "Kpanlogo Lo"
            AfricanPercGenre.NIGERIA_FUJI_BATA -> "Bata Omele"
            AfricanPercGenre.DESERT_TUAREG_TINDE -> "Calabash Sub"
            AfricanPercGenre.ETHIO_GROOVE -> "Kebero Mid"
            AfricanPercGenre.CONGOLESE_SOUKOUS -> "Lokole Hi"
            AfricanPercGenre.NYABINGHI_ROOTS -> "Fundeh Lo"
            AfricanPercGenre.GNAGA_MOROCCAN -> "Tbel Lo"
            AfricanPercGenre.SHONA_MBIRA_ZIM -> "Mutumba Lo"
            AfricanPercGenre.SENEGAL_SABAR -> "Mbung Mbung"
            else -> "Kenkeni"
        }
        val bassLabel2 = when (g) {
            AfricanPercGenre.AMAPIANO_LOG -> "Log Thump"
            AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Tom Roller"
            AfricanPercGenre.SOUTH_AFRICA_GQOM -> "Gqom Knock"
            AfricanPercGenre.AFROBEAT_LAGOS -> "Conga Hi"
            AfricanPercGenre.GHANA_KPATSA_EWE -> "Kagan Tight"
            AfricanPercGenre.NIGERIA_FUJI_BATA -> "Bata Mid"
            AfricanPercGenre.DESERT_TUAREG_TINDE -> "Tinde Rim"
            AfricanPercGenre.ETHIO_GROOVE -> "Kebero Rim"
            AfricanPercGenre.CONGOLESE_SOUKOUS -> "Tam-Tam Mid"
            AfricanPercGenre.NYABINGHI_ROOTS -> "Repeater Lo"
            AfricanPercGenre.GNAGA_MOROCCAN -> "Tbel Rim"
            AfricanPercGenre.SHONA_MBIRA_ZIM -> "Ngoma Mid"
            AfricanPercGenre.SENEGAL_SABAR -> "Lambe Mid"
            else -> "Sangban"
        }
        val midLabel4 = when (g) {
            AfricanPercGenre.AMAPIANO_LOG -> "Afro Wood"
            AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Club Conga"
            AfricanPercGenre.SOUTH_AFRICA_GQOM -> "Gqom Perc"
            AfricanPercGenre.AFROBEAT_LAGOS -> "Ashiko Tone"
            AfricanPercGenre.GHANA_KPATSA_EWE -> "Kpanlogo Open"
            AfricanPercGenre.NIGERIA_FUJI_BATA -> "Bata Open"
            AfricanPercGenre.DESERT_TUAREG_TINDE -> "Tinde Open"
            AfricanPercGenre.ETHIO_GROOVE -> "Kebero Open"
            AfricanPercGenre.CONGOLESE_SOUKOUS -> "Ngoma Tone"
            AfricanPercGenre.NYABINGHI_ROOTS -> "Repeater Open"
            AfricanPercGenre.GNAGA_MOROCCAN -> "Tarija Open"
            AfricanPercGenre.SHONA_MBIRA_ZIM -> "Ngoma Open"
            AfricanPercGenre.SENEGAL_SABAR -> "Nder Open"
            else -> "Djembe Tone"
        }
        val slapLabel5 = when (g) {
            AfricanPercGenre.AMAPIANO_LOG -> "Amapiano Rim"
            AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Tribal Slap"
            AfricanPercGenre.SOUTH_AFRICA_GQOM -> "Gqom Snap"
            AfricanPercGenre.AFROBEAT_LAGOS -> "Conga Slap"
            AfricanPercGenre.GHANA_KPATSA_EWE -> "Kpanlogo Slap"
            AfricanPercGenre.NIGERIA_FUJI_BATA -> "Bata Crack"
            AfricanPercGenre.DESERT_TUAREG_TINDE -> "Sahara Clap"
            AfricanPercGenre.ETHIO_GROOVE -> "Kebero Slap"
            AfricanPercGenre.CONGOLESE_SOUKOUS -> "Ngoma Slap"
            AfricanPercGenre.NYABINGHI_ROOTS -> "Repeater Slap"
            AfricanPercGenre.GNAGA_MOROCCAN -> "Tarija Slap"
            AfricanPercGenre.SHONA_MBIRA_ZIM -> "Ngoma Slap"
            AfricanPercGenre.SENEGAL_SABAR -> "Sabar Stick"
            else -> "Djembe Slap"
        }
        val bellLoLabel = when {
            isFuji -> "Agogo Fuji Lo"
            isAfrobeat -> "Agogo Lo"
            isSoukous -> "Toke Bell Lo"
            isGnawa -> "Qraqeb Open"
            isShona -> "Ngororombe Lo"
            isTuareg -> "Desert Clack"
            else -> "Gankogui Lo"
        }
        val bellHiLabel = when {
            isFuji -> "Agogo Fuji Hi"
            isAfrobeat -> "Agogo Hi"
            isSoukous -> "Toke Bell Hi"
            isGnawa -> "Qraqeb Shut"
            isShona -> "Ngororombe Hi"
            isGqom -> "Gqom Metal"
            else -> "Gankogui Hi"
        }
        val melodicLabel14 = when {
            isEthio -> "Ethio Balafon"
            isAmapiano -> "Marimba Log"
            isGnawa -> "Gnawa Balafon"
            isShona -> "Dezze Low"
            isTuareg -> "Sahara Pluck"
            else -> "Balafon Buzz"
        }
        val melodicLabel15 = when {
            isNyabinghi -> "Kalimba Thmb"
            isEthio -> "Ethio Mbira"
            isShona -> "Nhare Mbira"
            isSabar -> "Sabar Mbira"
            isFuji -> "Sakara Tone"
            else -> "Mbira Tine"
        }

        val specs = listOf(
            // Pads 0..3: Low / Bass & Dunun / Log Foundation
            Triple(bassLabel0, ChokeGroups.BASS, AfricanPercPatch(
                voiceType = when {
                    isEthio -> AfricanPercVoice.KEBERO_SKIN
                    isAmapiano || isSoukous -> AfricanPercVoice.LOG_DRUM
                    else -> AfricanPercVoice.DUNUN_BASS
                },
                fundamentalHz = vary(if (isKpatsa) bassHz * 1.18f else bassHz, if (isAmapiano) 0.004f else if (isSoukous) 0.012f else 0.025f),
                decayMs = vary(if (isGqom) 580f else if (isAfroHouse) 260f else if (isAmapiano) 510f else if (isSoukous) 285f else if (isTuareg) 240f else if (isKpatsa) 305f else if (isNyabinghi || isGnawa) 490f else 420f, 0.14f),
                pitchBendSemi = vary(if (isGqom) 15.0f else if (isAfroHouse) 7.5f else if (isAmapiano) 13.5f else if (isSabar || isFuji) 12.5f else if (isTuareg) 4.5f else if (isSoukous) 7.5f else 11f, 0.14f),
                pitchBendMs = vary(if (isGqom) 72f else if (isAmapiano && !isAfroHouse) 62f else if (isSoukous || isAfroHouse) 34f else 48f, 0.15f),
                cavityHz = vary((bassHz * 1.12f).coerceIn(48f, 120f), 0.08f),
                cavityMix = vary(if (isTuareg) 0.72f else if (isKpatsa) 0.32f else if (isAfrobeat) 0.56f else if (isAmapiano) 0.48f else if (isSoukous) 0.52f else 0.62f, 0.12f),
                buzzAmount = if (isGnawa) vary(0.28f, 0.2f) else 0.12f,
                cutoffHz = vary(if (isGqom) 1750f else if (isAfroHouse || isSoukous) 3400f else if (isAmapiano) 2100f else if (isTuareg) 3600f else if (isAfrobeat && !isKpatsa) 6200f else 2800f, 0.15f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(bassLabel1, 0, AfricanPercPatch(
                voiceType = when {
                    isEthio -> AfricanPercVoice.KEBERO_SKIN
                    isAmapiano || isSoukous || (isShona && random.nextBoolean()) -> AfricanPercVoice.LOG_DRUM
                    else -> AfricanPercVoice.DUNUN_BASS
                },
                fundamentalHz = vary(percussionScaleHz(octMidi, subMidi, scale, 72f, 240f), if (isAmapiano) 0.006f else 0.025f),
                decayMs = vary(if (isAmapiano) 290f else if (isSoukous) 190f else 210f, 0.15f),
                pitchBendSemi = vary(if (isAmapiano) 9f else if (isSoukous) 5.5f else 6.5f, 0.16f),
                pitchBendMs = vary(28f, 0.16f),
                cavityHz = vary(if (isAmapiano || isSoukous) 134f else 185f, 0.10f),
                cavityMix = vary(if (isSoukous) 0.48f else 0.38f, 0.14f),
                buzzAmount = if (isGnawa) vary(0.35f, 0.2f) else 0.10f,
                cutoffHz = vary(if (isAmapiano) 3200f else if (isSoukous) 4400f else 4600f, 0.14f),
                drive = vary(driveBase * 0.85f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(bassLabel2, 0, AfricanPercPatch(
                voiceType = if (isEthio || isGnawa) AfricanPercVoice.KEBERO_RIM else if (isAmapiano) AfricanPercVoice.LOG_DRUM else AfricanPercVoice.DUNUN_BASS,
                fundamentalHz = if (isEthio || isGnawa) {
                    percussionScaleHz(upperOctMidi + 12, subMidi, scale, 540f, 920f)
                } else {
                    vary(percussionScaleHz(fifthMidi, subMidi, scale, 75f, 175f), if (isAmapiano) 0.006f else 0.025f)
                },
                decayMs = vary(if (isEthio || isGnawa) 85f else 280f, 0.15f),
                pitchBendSemi = vary(if (isEthio || isGnawa) 0.7f else 8f, 0.16f),
                pitchBendMs = vary(34f, 0.15f),
                cavityHz = vary(132f, 0.12f),
                cavityMix = vary(if (isEthio || isGnawa) 0.14f else 0.48f, 0.12f),
                cutoffHz = vary(if (isEthio || isGnawa) 8800f else 3600f, 0.14f),
                drive = vary(driveBase * 0.9f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(if (isAmapiano && !isGqom) "Log Drum 4th" else if (isNyabinghi) "Calabash Bass" else if (isSabar) "Tulli Bass" else "Djembe Bass", if (isAmapiano && !isGqom) ChokeGroups.BASS else ChokeGroups.HATS, AfricanPercPatch(
                voiceType = if (isAmapiano && !isGqom) AfricanPercVoice.LOG_DRUM else AfricanPercVoice.DJEMBE_BASS,
                fundamentalHz = if (isAmapiano && !isGqom) {
                    vary(percussionScaleHz(djembeBassMidi, subMidi, scale, 56f, 128f), 0.006f)
                } else {
                    vary(djembeCavityHz, 0.025f)
                },
                decayMs = vary(if (isAmapiano) 340f else 165f, 0.14f),
                pitchBendSemi = vary(if (isAmapiano) 10.5f else 9f, 0.15f),
                pitchBendMs = vary(36f, 0.15f),
                cavityHz = vary(82f, 0.10f),
                cavityMix = vary(if (isAmapiano) 0.46f else 0.68f, 0.10f),
                cutoffHz = vary(if (isAmapiano) 2600f else 3200f, 0.14f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 4..7: Hand Drum / Djembe / Conga Articulations (Choke Group)
            Triple(midLabel4, ChokeGroups.HATS, AfricanPercPatch(
                voiceType = if (isEthio) AfricanPercVoice.KEBERO_SKIN else AfricanPercVoice.DJEMBE_OPEN,
                fundamentalHz = vary(
                    if (isEthio) percussionScaleHz(thirdMidi, subMidi, scale, 165f, 310f)
                    else percussionScaleHz(thirdMidi, subMidi, scale, 290f, 440f),
                    0.04f
                ),
                decayMs = vary(240f, 0.14f),
                pitchBendSemi = vary(5.5f, 0.18f),
                pitchBendMs = vary(28f, 0.15f),
                cavityHz = vary(115f, 0.12f),
                cavityMix = vary(0.45f, 0.12f),
                cutoffHz = vary(5400f, 0.14f),
                drive = vary(driveBase * 0.8f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(slapLabel5, ChokeGroups.HATS, AfricanPercPatch(
                voiceType = if (isEthio) AfricanPercVoice.KEBERO_SKIN else AfricanPercVoice.DJEMBE_SLAP,
                fundamentalHz = vary(
                    percussionScaleHz(
                        upperFifthMidi, subMidi, scale,
                        if (isEthio || isKpatsa || isSabar) 250f else 290f, 460f
                    ) * if (isKpatsa) 1.18f else 1.0f,
                    0.04f
                ),
                decayMs = vary(if (isAfroHouse) 120f else if (isAmapiano) 115f else if (isSabar || isKpatsa) 125f else 155f, 0.15f),
                pitchBendSemi = vary(if (isSabar) 9.5f else 7f, 0.16f),
                pitchBendMs = vary(18f, 0.15f),
                cavityHz = vary(128f, 0.10f),
                cavityMix = vary(if (isKpatsa) 0.20f else 0.25f, 0.15f),
                buzzAmount = if (isSabar) vary(0.36f, 0.15f) else 0.18f,
                cutoffHz = vary(if (isSabar) 10800f else if (isAfroHouse) 9800f else 8800f, 0.12f),
                resonanceQ = vary(1.8f, 0.15f),
                drive = vary(driveBase + 0.08f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(when (g) {
                AfricanPercGenre.AMAPIANO_LOG -> "Log Flam"
                AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Club Flam"
                AfricanPercGenre.SOUTH_AFRICA_GQOM -> "Gqom Double"
                AfricanPercGenre.SENEGAL_SABAR -> "Sabar Flam"
                AfricanPercGenre.NIGERIA_FUJI_BATA -> "Bata Flam"
                AfricanPercGenre.GHANA_KPATSA_EWE -> "Kagan Flam"
                AfricanPercGenre.CONGOLESE_SOUKOUS -> "Ngoma Flam"
                AfricanPercGenre.GNAGA_MOROCCAN -> "Tarija Flam"
                AfricanPercGenre.DESERT_TUAREG_TINDE -> "Tinde Flam"
                AfricanPercGenre.ETHIO_GROOVE -> "Kebero Flam"
                AfricanPercGenre.NYABINGHI_ROOTS -> "Repeater Flam"
                AfricanPercGenre.SHONA_MBIRA_ZIM -> "Ngoma Flam"
                else -> "Djembe Flam"
            }, ChokeGroups.HATS, AfricanPercPatch(
                voiceType = AfricanPercVoice.DJEMBE_FLAM,
                fundamentalHz = vary(percussionScaleHz(upperFifthMidi - 2, subMidi, scale, 230f, 430f), 0.04f),
                decayMs = vary(185f, 0.14f),
                pitchBendSemi = vary(6.5f, 0.16f),
                pitchBendMs = vary(22f, 0.15f),
                cavityHz = vary(120f, 0.10f),
                cavityMix = vary(0.30f, 0.14f),
                buzzAmount = if (isSabar) vary(0.34f, 0.15f) else 0.18f,
                rattleDensity = vary(0.72f, 0.15f),
                cutoffHz = vary(if (isSabar) 9600f else 8200f, 0.12f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(when (g) {
                AfricanPercGenre.AMAPIANO_LOG -> "Log Mute"
                AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Tribal Mute"
                AfricanPercGenre.SOUTH_AFRICA_GQOM -> "Gqom Choke"
                AfricanPercGenre.SENEGAL_SABAR -> "Nder Mute"
                AfricanPercGenre.NIGERIA_FUJI_BATA -> "Bata Mute"
                AfricanPercGenre.GHANA_KPATSA_EWE -> "Kpanlogo Mute"
                AfricanPercGenre.CONGOLESE_SOUKOUS -> "Ngoma Mute"
                AfricanPercGenre.GNAGA_MOROCCAN -> "Tarija Mute"
                AfricanPercGenre.DESERT_TUAREG_TINDE -> "Tinde Mute"
                AfricanPercGenre.ETHIO_GROOVE -> "Kebero Mute"
                AfricanPercGenre.NYABINGHI_ROOTS -> "Fundeh Mute"
                AfricanPercGenre.SHONA_MBIRA_ZIM -> "Mutumba Mute"
                else -> "Djembe Mute"
            }, ChokeGroups.HATS, AfricanPercPatch(
                voiceType = AfricanPercVoice.DJEMBE_MUTE,
                fundamentalHz = vary(percussionScaleHz(octMidi + 5, subMidi, scale, 140f, 245f), 0.04f),
                decayMs = vary(82f, 0.16f),
                pitchBendSemi = vary(3.2f, 0.18f),
                pitchBendMs = vary(16f, 0.15f),
                cavityHz = vary(95f, 0.10f),
                cavityMix = vary(0.35f, 0.14f),
                cutoffHz = vary(2900f, 0.14f),
                drive = vary(driveBase * 0.7f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 8..11: Talking Drum & Forged Iron Bells
            Triple(when (g) {
                AfricanPercGenre.NIGERIA_FUJI_BATA -> "Gangan Up"
                AfricanPercGenre.SENEGAL_SABAR -> "Tama Glide Up"
                AfricanPercGenre.AMAPIANO_LOG -> "Log Slide Up"
                AfricanPercGenre.SOUTH_AFRICA_GQOM -> "Gqom Bend Up"
                AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Conga Bend Up"
                AfricanPercGenre.CONGOLESE_SOUKOUS -> "Soukous Up"
                AfricanPercGenre.GNAGA_MOROCCAN -> "Bendir Up"
                AfricanPercGenre.DESERT_TUAREG_TINDE -> "Tinde Bend Up"
                AfricanPercGenre.ETHIO_GROOVE -> "Kebero Bend+"
                AfricanPercGenre.NYABINGHI_ROOTS -> "Kete Bend Up"
                AfricanPercGenre.GHANA_KPATSA_EWE -> "Sogo Up"
                AfricanPercGenre.SHONA_MBIRA_ZIM -> "Ngoma Bend Up"
                else -> "Tama Lo-Hi"
            }, 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.TAMA_TALKING,
                fundamentalHz = vary(percussionScaleHz(thirdMidi - 2, subMidi, scale, 135f, 245f), 0.04f),
                decayMs = vary(if (isFuji) 325f else 290f, 0.14f),
                pitchBendSemi = vary(if (isFuji) 13.5f else if (isSoukous || isSabar) 11.5f else 9.5f, 0.15f),
                pitchBendMs = vary(if (isFuji) 125f else 110f, 0.18f),
                pitchBendUp = true,
                cavityHz = vary(148f, 0.10f),
                cavityMix = vary(0.32f, 0.14f),
                cutoffHz = vary(if (isFuji) 6200f else 5200f, 0.12f),
                drive = vary(driveBase * 0.85f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(when (g) {
                AfricanPercGenre.NIGERIA_FUJI_BATA -> "Gangan Down"
                AfricanPercGenre.SENEGAL_SABAR -> "Tama Glide Dn"
                AfricanPercGenre.AMAPIANO_LOG -> "Log Slide Dn"
                AfricanPercGenre.SOUTH_AFRICA_GQOM -> "Gqom Bend Dn"
                AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Conga Bend Dn"
                AfricanPercGenre.CONGOLESE_SOUKOUS -> "Soukous Dn"
                AfricanPercGenre.GNAGA_MOROCCAN -> "Bendir Dn"
                AfricanPercGenre.DESERT_TUAREG_TINDE -> "Tinde Bend Dn"
                AfricanPercGenre.ETHIO_GROOVE -> "Kebero Bend-"
                AfricanPercGenre.NYABINGHI_ROOTS -> "Kete Bend Dn"
                AfricanPercGenre.GHANA_KPATSA_EWE -> "Sogo Dn"
                AfricanPercGenre.SHONA_MBIRA_ZIM -> "Ngoma Bend Dn"
                else -> "Tama Hi-Lo"
            }, 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.TAMA_TALKING,
                fundamentalHz = vary(percussionScaleHz(thirdMidi, subMidi, scale, 145f, 260f), 0.04f),
                decayMs = vary(if (isFuji) 285f else 260f, 0.14f),
                pitchBendSemi = vary(if (isFuji) 12.5f else if (isSabar) 10.5f else 8.5f, 0.15f),
                pitchBendMs = vary(if (isFuji) 110f else 95f, 0.18f),
                pitchBendUp = false,
                cavityHz = vary(165f, 0.10f),
                cavityMix = vary(0.30f, 0.14f),
                cutoffHz = vary(if (isFuji) 6400f else 5600f, 0.12f),
                drive = vary(driveBase * 0.85f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(bellLoLabel, 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.GANKOGUI_BELL,
                fundamentalHz = bellLoHz,
                decayMs = vary(if (isGnawa) 195f else 210f, 0.14f),
                pitchBendSemi = 0.4f,
                pitchBendMs = 14f,
                buzzAmount = vary(if (isGnawa) 0.48f else 0.16f, 0.18f),
                cutoffHz = vary(9800f, 0.10f),
                resonanceQ = vary(if (isGnawa) 2.3f else 2.0f, 0.15f),
                drive = vary(0.18f, 0.15f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(bellHiLabel, 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.GANKOGUI_BELL,
                fundamentalHz = bellHiHz,
                decayMs = vary(if (isGnawa) 110f else 175f, 0.14f),
                pitchBendSemi = 0.4f,
                pitchBendMs = 12f,
                buzzAmount = vary(if (isGnawa) 0.56f else 0.18f, 0.18f),
                cutoffHz = vary(11400f, 0.10f),
                resonanceQ = vary(if (isGnawa) 2.4f else 2.1f, 0.15f),
                drive = vary(0.18f, 0.15f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 12..15: Shakers, Balafon & Mbira
            Triple(when (g) {
                AfricanPercGenre.NYABINGHI_ROOTS -> "Gourd Rattle"
                AfricanPercGenre.SHONA_MBIRA_ZIM -> "Hosho Shake"
                AfricanPercGenre.AMAPIANO_LOG -> "Log Shaker Dn"
                AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "House Shk Dn"
                AfricanPercGenre.SOUTH_AFRICA_GQOM -> "Gqom Shake"
                AfricanPercGenre.GHANA_KPATSA_EWE -> "Axatse Down"
                AfricanPercGenre.DESERT_TUAREG_TINDE -> "Sand Shaker"
                AfricanPercGenre.GNAGA_MOROCCAN -> "Krakeb Rattle"
                AfricanPercGenre.NIGERIA_FUJI_BATA -> "Sekere Down"
                AfricanPercGenre.ETHIO_GROOVE -> "Tsena Rattle"
                else -> "Shekere Down"
            }, 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.SHEKERE_RATTLE,
                fundamentalHz = percussionScaleHz(upperFifthMidi, subMidi, scale, 260f, 460f),
                decayMs = vary(if (isAmapiano || isShona) 175f else 145f, 0.15f),
                cavityHz = vary(340f, 0.12f),
                cavityMix = vary(0.28f, 0.14f),
                rattleDensity = vary(0.88f, 0.10f),
                cutoffHz = vary(12500f, 0.08f),
                resonanceQ = vary(1.45f, 0.14f),
                drive = 0.10f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(when (g) {
                AfricanPercGenre.SHONA_MBIRA_ZIM -> "Hosho Accent"
                AfricanPercGenre.AMAPIANO_LOG -> "Log Shaker Ak"
                AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "House Shk Ak"
                AfricanPercGenre.SOUTH_AFRICA_GQOM -> "Gqom Grit Shk"
                AfricanPercGenre.GHANA_KPATSA_EWE -> "Axatse Slap"
                AfricanPercGenre.DESERT_TUAREG_TINDE -> "Sand Accent"
                AfricanPercGenre.GNAGA_MOROCCAN -> "Krakeb Accent"
                AfricanPercGenre.NIGERIA_FUJI_BATA -> "Sekere Slap"
                AfricanPercGenre.NYABINGHI_ROOTS -> "Gourd Slap"
                AfricanPercGenre.ETHIO_GROOVE -> "Tsena Accent"
                else -> "Shekere Slap"
            }, 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.SHEKERE_RATTLE,
                fundamentalHz = percussionScaleHz(thirdMidi, subMidi, scale, 160f, 280f),
                decayMs = vary(98f, 0.15f),
                cavityHz = vary(210f, 0.12f),
                cavityMix = vary(0.58f, 0.12f),
                rattleDensity = vary(0.68f, 0.14f),
                cutoffHz = vary(11200f, 0.10f),
                resonanceQ = vary(1.65f, 0.14f),
                drive = 0.16f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(melodicLabel14, 0, AfricanPercPatch(
                voiceType = if (isShona) AfricanPercVoice.MBIRA_TINE else AfricanPercVoice.BALAFON_BAR,
                fundamentalHz = percussionScaleHz(melodicMidiA, subMidi, scale, 310f, 820f),
                pitchBendSemi = 0f,
                rattleDensity = 0f,
                decayMs = vary(if (isShona) 420f else 340f, 0.14f),
                buzzAmount = vary(if (g == AfricanPercGenre.WEST_AFRICAN_MANDE || isEthio || isShona || isGnawa) 0.52f else 0.26f, 0.18f),
                cavityHz = percussionScaleHz(melodicMidiA, subMidi, scale, 280f, 800f),
                cavityMix = vary(0.52f, 0.12f),
                cutoffHz = vary(7600f, 0.12f),
                resonanceQ = vary(1.6f, 0.15f),
                drive = 0.20f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(melodicLabel15, 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.MBIRA_TINE,
                fundamentalHz = percussionScaleHz(melodicMidiB, subMidi, scale, 380f, 980f),
                pitchBendSemi = 0f,
                rattleDensity = 0f,
                decayMs = vary(if (isShona) 340f else 285f, 0.14f),
                buzzAmount = vary(if (isNyabinghi) 0.22f else if (isShona) 0.62f else 0.48f, 0.16f),
                cavityHz = vary(260f, 0.12f),
                cavityMix = vary(0.45f, 0.12f),
                cutoffHz = vary(8800f, 0.12f),
                resonanceQ = vary(1.5f, 0.15f),
                drive = 0.16f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            ))
        )

        val render: (Int, Triple<String, Int, AfricanPercPatch>) -> KitPad = { idx, (label, muteGroup, rawPatch) ->
            checkCancelled()
            // The Shona kit uses the shaker renderer for hosho, a different gourd instrument.
            val alt = parts?.select(idx, rawPatch.seed)
            val instrument = alt?.african(rawPatch, subMidi, scale) ?: if (isShona && rawPatch.voiceType == AfricanPercVoice.SHEKERE_RATTLE) {
                rawPatch
            } else {
                AfricanPercCalibration.voice(rawPatch, djembeCavityHz)
            }
            val voiced = instrument.withGenreProfile(g)
            val patch = if (parts == null) voiced else voiced.acousticStrike(idx, alt?.source ?: voiced.acousticSource(label))
            val pcm = if (idx in activePadIndices) renderPad(patch, checkCancelled = checkCancelled) else ShortArray(0)
            KitPad(padIndex = idx, name = alt?.name ?: label, pcm = pcm, muteGroup = muteGroup, africanPercPatch = patch)
        }
        return if (activePadIndices.size >= 4) AudioRenderWorkers.mapIndexed(specs, render) else specs.mapIndexed(render)
    }

    fun renderPad(patch: AfricanPercPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val p = patch.validated()
        val checked: () -> Unit = {
            if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded AFR render")
            checkCancelled()
            if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded AFR render")
        }
        checked()
        val config = AfricanRenderConfig(
            p.fundamentalHz, p.pitchBendSemi, p.pitchBendMs, p.pitchBendUp,
            p.cutoffHz, p.resonanceQ, p.cavityHz, p.cavityMix,
            outputGain = when (p.voiceType) {
                AfricanPercVoice.MBIRA_TINE -> 32.0
                AfricanPercVoice.LOG_DRUM, AfricanPercVoice.TAMA_TALKING -> 6.0
                AfricanPercVoice.GANKOGUI_BELL, AfricanPercVoice.BALAFON_BAR, AfricanPercVoice.KEBERO_RIM -> 8.0
                else -> 1.0
            },
            modeCount = 12,
            decayMs = p.decayMs,
            referenceCalibrated = p.referenceCalibrated,
            acousticModes = if (p.referenceCalibrated) AfricanPercCalibration.modalModes(p) else null,
            djembeStroke = when (p.voiceType) {
                AfricanPercVoice.DJEMBE_BASS -> DjembeStroke.BASS
                AfricanPercVoice.DJEMBE_OPEN -> DjembeStroke.TONE
                AfricanPercVoice.DJEMBE_SLAP -> DjembeStroke.SLAP
                AfricanPercVoice.DJEMBE_MUTE -> DjembeStroke.MUTE
                AfricanPercVoice.DJEMBE_FLAM -> DjembeStroke.FLAM
                else -> null
            }
        )

        return when (p.voiceType) {
            AfricanPercVoice.DUNUN_BASS -> MembraneDrumSynth.renderAfrican(
                MembraneDrumPatch(
                    role = MembranePadRole.DEEP_TOM,
                    fundamentalHz = p.fundamentalHz,
                    strikeRadius = 0.24f,
                    tensionBloom = 0f,
                    decayMs = p.decayMs.coerceIn(45f, 1800f),
                    shellResonance = p.cavityMix.coerceIn(0f, 1f),
                    wireBuzz = (p.buzzAmount * 0.25f).coerceIn(0f, 1f),
                    malletHardness = 0.58f,
                    cutoffHz = p.cutoffHz.coerceIn(350f, 16000f),
                    resonanceQ = p.resonanceQ.coerceIn(0.5f, 6.0f),
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    vintageMode = p.vintageMode,
                    level = p.level,
                    seed = p.seed
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.KEBERO_SKIN -> {
                // Smoothly interpolate strike radius and hardness across bass-to-slap register (no jump at 250 Hz)
                val highReg = ((p.fundamentalHz - 140f) / 180f).coerceIn(0f, 1f)
                MembraneDrumSynth.renderAfrican(
                    MembraneDrumPatch(
                        role = MembranePadRole.MID_FRAME,
                        fundamentalHz = p.fundamentalHz,
                        strikeRadius = 0.28f + 0.44f * highReg,
                        tensionBloom = 0f,
                        decayMs = p.decayMs.coerceIn(45f, 1800f),
                        shellResonance = p.cavityMix.coerceIn(0f, 1f),
                        wireBuzz = (p.buzzAmount * 0.22f).coerceIn(0f, 1f),
                        malletHardness = 0.46f + 0.30f * highReg,
                        cutoffHz = p.cutoffHz.coerceIn(350f, 16000f),
                        resonanceQ = p.resonanceQ.coerceIn(0.5f, 6.0f),
                        drive = p.drive,
                        driveCharacter = p.driveCharacter,
                        vintageMode = p.vintageMode,
                        level = p.level,
                        seed = p.seed
                    ),
                    velocity = velocity,
                    checkCancelled = checked,
                    config = config
                )
            }

            AfricanPercVoice.LOG_DRUM -> ModalDrumSynth.renderAfrican(
                ModalDrumPatch(
                    voice = DrumVoice.TOM,
                    fundamentalHz = p.fundamentalHz,
                    decayMs = p.decayMs,
                    geometry = ModalGeometry.TUBE_HOLLOW,
                    exciter = ModalExciter.MALLET_IMPULSE,
                    resonanceQ = 28f,
                    damping = 0.42f,
                    malletHardness = 0.56f,
                    pitchBendSemi = p.pitchBendSemi,
                    pitchBendMs = p.pitchBendMs,
                    pitchBendUp = p.pitchBendUp,
                    wireMix = (p.buzzAmount * 0.15f).coerceIn(0f, 1f),
                    shellRoomMix = (p.cavityMix * 0.40f).coerceIn(0f, 0.5f),
                    toneHz = p.cutoffHz,
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    level = p.level,
                    vintageMode = p.vintageMode,
                    seed = p.seed,
                    strikePosition = 0.26f
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.TAMA_TALKING -> ModalDrumSynth.renderAfrican(
                ModalDrumPatch(
                    voice = DrumVoice.TOM,
                    fundamentalHz = p.fundamentalHz,
                    decayMs = p.decayMs,
                    geometry = ModalGeometry.MEMBRANE_CIRCULAR,
                    exciter = ModalExciter.MALLET_IMPULSE,
                    resonanceQ = 32f,
                    damping = 0.36f,
                    malletHardness = 0.52f,
                    pitchBendSemi = p.pitchBendSemi,
                    pitchBendMs = p.pitchBendMs,
                    pitchBendUp = p.pitchBendUp,
                    wireMix = p.buzzAmount * 0.25f,
                    shellRoomMix = (p.cavityMix * 0.38f).coerceIn(0f, 0.5f),
                    toneHz = p.cutoffHz,
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    level = p.level,
                    vintageMode = p.vintageMode,
                    seed = p.seed,
                    strikePosition = 0.34f
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.KEBERO_RIM -> ModalDrumSynth.renderAfrican(
                ModalDrumPatch(
                    voice = DrumVoice.RIMSHOT,
                    fundamentalHz = p.fundamentalHz,
                    decayMs = p.decayMs,
                    geometry = ModalGeometry.BAR_MARIMBA,
                    exciter = ModalExciter.MALLET_IMPULSE,
                    resonanceQ = 40f,
                    damping = 0.54f,
                    malletHardness = 0.88f,
                    pitchBendSemi = 0f,
                    wireMix = (p.buzzAmount * 0.25f + p.rattleDensity * 0.05f).coerceIn(0f, 1f),
                    shellRoomMix = 0.04f,
                    toneHz = p.cutoffHz,
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    level = p.level,
                    vintageMode = p.vintageMode,
                    seed = p.seed,
                    strikePosition = 0.22f
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.GANKOGUI_BELL -> {
                val bellQ = (42f + (p.fundamentalHz / 1600f) * 24f - p.buzzAmount * 12f).coerceIn(28f, 68f)
                val mainPcm = ModalDrumSynth.renderAfrican(
                    ModalDrumPatch(
                        voice = DrumVoice.COWBELL,
                        fundamentalHz = p.fundamentalHz,
                        decayMs = p.decayMs,
                        geometry = ModalGeometry.BELL_BRONZE,
                        exciter = ModalExciter.MALLET_IMPULSE,
                        resonanceQ = bellQ,
                        damping = (0.28f + p.buzzAmount * 0.22f).coerceIn(0.18f, 0.58f),
                        malletHardness = (0.78f + p.buzzAmount * 0.16f).coerceIn(0.68f, 0.96f),
                        stiffness = (0.018f + p.buzzAmount * 0.024f).coerceIn(0.012f, 0.055f),
                        wireMix = (p.buzzAmount * 0.30f).coerceIn(0f, 1f),
                        wireDecayMs = (p.decayMs * 0.30f).coerceIn(18f, 110f),
                        wireHpHz = 3600f,
                        shellRoomMix = (p.cavityMix * 0.22f).coerceIn(0f, 0.5f),
                        toneHz = p.cutoffHz,
                        drive = p.drive,
                        driveCharacter = p.driveCharacter,
                        level = p.level,
                        vintageMode = p.vintageMode,
                        seed = p.seed,
                        strikePosition = (0.24f + (1f - p.buzzAmount) * 0.12f).coerceIn(0.16f, 0.40f)
                    ),
                    velocity = velocity,
                    checkCancelled = checked,
                    config = config
                )
                // Moroccan Gnawa Qraqeb iron double-clack when buzzAmount is high
                val mainFrames = if (FloatRenderCapture.nativeOnly()) FloatRenderCapture.capturedFrames() else mainPcm.size
                if (p.buzzAmount >= 0.34f && mainFrames > SR / 60) {
                    val clackOffset = ((0.011 + (p.seed and 7) * 0.00045) * SR).toInt().coerceIn(SR / 100, SR * 15 / 1000)
                    if (FloatRenderCapture.nativeOnly()) {
                        FloatRenderCapture.applyDelayedClack(clackOffset)
                        return ShortArray(0)
                    }
                    val out = ShortArray(mainPcm.size + clackOffset)
                    for (i in mainPcm.indices) {
                        val a = mainPcm[i].toDouble()
                        val b = if (i >= clackOffset) mainPcm[i - clackOffset].toDouble() * 0.32 else 0.0
                        val summed = FastDspMath.fastTanh((a + b) / 26000.0) * 26000.0
                        out[i] = summed.toInt().coerceIn(-32767, 32767).toShort()
                    }
                    for (i in mainPcm.size until out.size) {
                        out[i] = (mainPcm[i - clackOffset].toInt() * 0.32).toInt().coerceIn(-32767, 32767).toShort()
                    }
                    out[0] = 0
                    out[out.lastIndex] = 0
                    FloatRenderCapture.applyDelayedClack(clackOffset)
                    out
                } else mainPcm
            }

            AfricanPercVoice.BALAFON_BAR -> ModalDrumSynth.renderAfrican(
                ModalDrumPatch(
                    voice = DrumVoice.PERC,
                    fundamentalHz = p.fundamentalHz,
                    decayMs = p.decayMs,
                    geometry = ModalGeometry.BAR_MARIMBA,
                    exciter = ModalExciter.MALLET_IMPULSE,
                    resonanceQ = (36f + (p.fundamentalHz / 1200f) * 20f).coerceIn(28f, 62f),
                    damping = (0.38f + (1f - p.cavityMix) * 0.22f).coerceIn(0.28f, 0.65f),
                    malletHardness = (0.48f + p.buzzAmount * 0.26f).coerceIn(0.42f, 0.82f),
                    stiffness = (0.010f + p.buzzAmount * 0.018f).coerceIn(0.008f, 0.036f),
                    wireMix = (p.buzzAmount * 0.42f).coerceIn(0f, 1f),
                    wireDecayMs = (p.decayMs * 0.45f).coerceIn(30f, 180f),
                    wireHpHz = 1250f,
                    shellRoomMix = (p.cavityMix * 0.44f).coerceIn(0f, 0.5f),
                    toneHz = p.cutoffHz,
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    level = p.level,
                    vintageMode = p.vintageMode,
                    seed = p.seed,
                    strikePosition = (0.22f + (p.seed and 15) * 0.010f).coerceIn(0.20f, 0.38f)
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.MBIRA_TINE -> ModalDrumSynth.renderAfrican(
                ModalDrumPatch(
                    voice = DrumVoice.PERC,
                    fundamentalHz = p.fundamentalHz,
                    decayMs = p.decayMs,
                    geometry = ModalGeometry.PLATE_METAL,
                    exciter = ModalExciter.PLUCK_WAVEGUIDE,
                    resonanceQ = (56f + (p.fundamentalHz / 1400f) * 14f).coerceIn(54f, 70f),
                    damping = (0.18f + (1f - p.buzzAmount) * 0.05f).coerceIn(0.16f, 0.24f),
                    malletHardness = (0.56f + p.buzzAmount * 0.12f).coerceIn(0.54f, 0.70f),
                    waveguideMix = (0.34f + p.buzzAmount * 0.06f).coerceIn(0.32f, 0.42f),
                    waveguideFeedback = 0.968f,
                    waveguideDamp = (0.22f + (1f - p.buzzAmount) * 0.05f).coerceIn(0.20f, 0.28f),
                    wireMix = (p.buzzAmount * 0.30f).coerceIn(0f, 1f),
                    wireDecayMs = (p.decayMs * 0.38f).coerceIn(28f, 160f),
                    wireHpHz = 1900f,
                    shellRoomMix = (p.cavityMix * 0.36f).coerceIn(0f, 0.5f),
                    toneHz = p.cutoffHz,
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    level = p.level,
                    vintageMode = p.vintageMode,
                    seed = p.seed,
                    strikePosition = (0.20f + (p.seed and 7) * 0.014f).coerceIn(0.18f, 0.34f)
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.DJEMBE_OPEN, AfricanPercVoice.DJEMBE_BASS -> HandPercSynth.renderAfrican(
                HandPercPatch(
                    body = HandPercBody.CONGA,
                    articulation = HandPercArticulation.OPEN,
                    carrierHz = p.fundamentalHz,
                    decayMs = p.decayMs.coerceIn(35f, 1400f),
                    cavityHz = p.cavityHz.coerceIn(45f, 950f),
                    cavityMix = p.cavityMix,
                    squeezeSemi = p.pitchBendSemi.coerceIn(-14f, 18f),
                    slapSnap = 0.28f * (0.55f + p.buzzAmount * 0.45f),
                    beadDensity = p.rattleDensity.coerceIn(0.05f, 1f),
                    toneHz = p.cutoffHz.coerceIn(650f, 18500f),
                    resonanceQ = p.resonanceQ.coerceIn(0.6f, 5.5f),
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    vintageMode = p.vintageMode,
                    level = p.level,
                    seed = p.seed
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.DJEMBE_SLAP, AfricanPercVoice.DJEMBE_FLAM -> HandPercSynth.renderAfrican(
                HandPercPatch(
                    body = HandPercBody.CONGA,
                    articulation = HandPercArticulation.SLAP,
                    carrierHz = p.fundamentalHz,
                    decayMs = p.decayMs.coerceIn(35f, 1400f),
                    cavityHz = p.cavityHz.coerceIn(45f, 950f),
                    cavityMix = p.cavityMix,
                    squeezeSemi = p.pitchBendSemi.coerceIn(-14f, 18f),
                    slapSnap = 0.84f * (0.55f + p.buzzAmount * 0.45f),
                    beadDensity = p.rattleDensity.coerceIn(0.05f, 1f),
                    toneHz = p.cutoffHz.coerceIn(650f, 18500f),
                    resonanceQ = p.resonanceQ.coerceIn(0.6f, 5.5f),
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    vintageMode = p.vintageMode,
                    level = p.level,
                    seed = p.seed
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.DJEMBE_MUTE -> HandPercSynth.renderAfrican(
                HandPercPatch(
                    body = HandPercBody.CONGA,
                    articulation = HandPercArticulation.MUFFLED,
                    carrierHz = p.fundamentalHz,
                    decayMs = p.decayMs.coerceIn(35f, 1400f),
                    cavityHz = p.cavityHz.coerceIn(45f, 950f),
                    cavityMix = p.cavityMix * 0.5f,
                    squeezeSemi = p.pitchBendSemi.coerceIn(-14f, 18f),
                    slapSnap = 0.22f * (0.55f + p.buzzAmount * 0.45f),
                    beadDensity = p.rattleDensity.coerceIn(0.05f, 1f),
                    toneHz = p.cutoffHz.coerceIn(650f, 18500f),
                    resonanceQ = p.resonanceQ.coerceIn(0.6f, 5.5f),
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    vintageMode = p.vintageMode,
                    level = p.level,
                    seed = p.seed
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.SHEKERE_RATTLE -> HandPercSynth.renderAfrican(
                HandPercPatch(
                    body = HandPercBody.SHAKER_GUIRO,
                    articulation = HandPercArticulation.OPEN,
                    carrierHz = p.fundamentalHz,
                    decayMs = p.decayMs.coerceIn(35f, 1400f),
                    cavityHz = p.cavityHz.coerceIn(45f, 950f),
                    cavityMix = p.cavityMix,
                    squeezeSemi = 0f,
                    slapSnap = 0.35f * (0.55f + p.buzzAmount * 0.45f),
                    beadDensity = p.rattleDensity.coerceIn(0.05f, 1f),
                    toneHz = p.cutoffHz.coerceIn(650f, 18500f),
                    resonanceQ = p.resonanceQ.coerceIn(0.6f, 5.5f),
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    vintageMode = p.vintageMode,
                    level = p.level,
                    seed = p.seed
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )
        }
    }
}
