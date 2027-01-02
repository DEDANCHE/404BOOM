package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

enum class DrumHitBank(val tab: Int, val tag: String, val label: String) {
    BASS_DRUM(24, "BD", "BASS DRUM / KICK"),
    SNARE_DRUM(25, "SN", "SNARE DRUM"),
    COWBELL(26, "CB", "COWBELL / BELLS"),
    HI_HAT(27, "HH", "HI-HAT"),
    HANDCLAP(32, "HC", "HANDCLAPS");

    companion object {
        const val BPM = 120
        const val GENRE = "ANY"
        const val MIN_SNARE_WIRE = 0.20f
        private const val CLOSED_HAT_SLOTS = 6
        private const val OPEN_HAT_SLOTS = 5
        fun forTab(tab: Int): DrumHitBank? = entries.firstOrNull { it.tab == tab }
    }

    fun accepts(pad: KitPad): Boolean {
        val voice = pad.drumVoice()
        val membrane = pad.membranePatch
        return when (this) {
            BASS_DRUM -> voice == DrumVoice.KICK || membrane?.role == MembranePadRole.TAIKO_BOOM ||
                pad.name.startsWith("808 Kick ") && pad.sub808Patch != null ||
                pad.name.startsWith("LAT ") && pad.percPatch != null ||
                pad.name.startsWith("AFR ") && pad.africanPercPatch != null ||
                pad.name.startsWith("ASI ") && pad.asianPercPatch != null
            SNARE_DRUM -> (voice == DrumVoice.SNARE && pad.fmPatch?.ghost != true) ||
                membrane != null && membrane.role == MembranePadRole.SNARE_MEMBRANE && membrane.wireBuzz >= MIN_SNARE_WIRE ||
                pad.percPatch?.body == HandPercBody.CAJON && pad.name.endsWith(" Snare", ignoreCase = true)
            COWBELL -> pad.isCowbellOrBell()
            HANDCLAP -> voice == DrumVoice.CLAP
            HI_HAT -> pad.hatGroup() != null
        }
    }

    fun acceptsAt(index: Int, pad: KitPad): Boolean {
        if (index !in 0..15) return false
        return when (this) {
            HI_HAT -> {
                val group = when {
                    index < CLOSED_HAT_SLOTS -> Group.CLOSED_HAT
                    index < CLOSED_HAT_SLOTS + OPEN_HAT_SLOTS -> Group.OPEN_HAT
                    else -> Group.PEDAL_HAT
                }
                pad.hatGroup() == group
            }
            else -> accepts(pad)
        }
    }

    fun generate(
        rootNote: Int,
        scale: MusicalScale,
        random: Random,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val groups = when (this) {
            BASS_DRUM, SNARE_DRUM, COWBELL, HANDCLAP -> listOf(Group.DEFAULT to 16)
            HI_HAT -> listOf(
                Group.CLOSED_HAT to CLOSED_HAT_SLOTS,
                Group.OPEN_HAT to OPEN_HAT_SLOTS,
                Group.PEDAL_HAT to (16 - CLOSED_HAT_SLOTS - OPEN_HAT_SLOTS)
            )
        }
        return groups.flatMap { (group, size) ->
            generateGroup(group, size, rootNote, scale, random, checkCancelled)
        }.mapIndexed { index, pad ->
            pad.copy(padIndex = index, muteGroup = if (this == HI_HAT) ChokeGroups.HATS else 0)
        }
    }

    private fun generateGroup(
        group: Group,
        size: Int,
        rootNote: Int,
        scale: MusicalScale,
        random: Random,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val sources = mutableListOf<Source>()

        fun <G : Enum<G>> addSource(
            tag: String,
            genres: List<G>,
            factory: (G, Int, MusicalScale, Random, Set<Int>, () -> Unit) -> List<KitPad>
        ) {
            val candidates = genres.filterNot { it.name == GENRE || it.name == "RANDOM" }.shuffled(random)
            sources += Source(tag, candidates.asSequence().map { genre ->
                factory(genre, rootNote, scale, random, emptySet(), checkCancelled)
            }.iterator())
        }

        val vaPool = when (this) {
            COWBELL -> CuratedGenreSets.va808
            HI_HAT -> if (group == Group.PEDAL_HAT) CuratedGenreSets.va909 else CuratedGenreSets.va
            else -> CuratedGenreSets.va
        }
        addSource("VA", vaPool, KitGenerator::generateRandomKit)
        addSource("FM", CuratedGenreSets.fm, FmDrumSynth::generateRandomFmKit)
        addSource("HYB", CuratedGenreSets.hybrid, HybridDrumSynth::generateRandomHybridKit)
        addSource("ADD", CuratedGenreSets.additive, AdditiveDrumSynth::generateRandomAdditiveKit)
        addSource("CHP", ChipDrumGenre.entries.filterNot { it == ChipDrumGenre.ANY }, ChipDrumSynth::generateRandomChipKit)
        addSource("OLD", VintageDrumSynth.factoryBanks, ::oldDrumKit)
        if (this == BASS_DRUM || this == SNARE_DRUM) {
            addSource("PRC", MembraneDrumGenre.entries, MembraneDrumSynth::generateRandomMembraneKit)
        }
        if (group == Group.DEFAULT && this != HANDCLAP) {
            val latPool = if (this == SNARE_DRUM) {
                HandPercGenre.entries.filter {
                    it == HandPercGenre.AFRO_PERUVIAN || it == HandPercGenre.FLAMENCO_CAJON || it == HandPercGenre.BAILE_FUNK_RIO
                }.ifEmpty { HandPercGenre.entries }
            } else HandPercGenre.entries
            addSource("LAT", latPool, HandPercSynth::generateRandomPercKit)
        }
        if (this == COWBELL) {
            addSource("AFR", AfricanPercGenre.entries, AfricanPercSynth::generateRandomAfricanPercKit)
        }
        if (this == BASS_DRUM) {
            addSource("AFR", AfricanPercGenre.entries, AfricanPercSynth::generateRandomAfricanPercKit)
            addSource("ASI", AsianPercGenre.entries, AsianPercSynth::generateRandomAsianPercKit)
            addSource("808", CuratedGenreSets.sub808, Sub808KitGenerator::generateRandom808Kit)
        }

        // Give each engine a turn before taking another genre from it.
        val pending = ArrayDeque(sources.shuffled(random))
        val pads = ArrayList<KitPad>(size)
        val reserve = ArrayList<KitPad>()
        while (pads.size < size && pending.isNotEmpty()) {
            checkCancelled()
            val source = pending.removeFirst()
            val hit = draw(source, group, random, checkCancelled)
            if (source.kits.hasNext()) pending.addLast(source)
            if (hit != null) {
                if (SynthesisRenderProfile.current.expressive && pads.any { hit.similarHit(it) }) reserve += hit
                else pads += hit
            }
        }
        // A small factory pool can run out of distinct hits. Preserve the bank layout in that case.
        if (pads.size < size) pads += reserve.take(size - pads.size)
        check(pads.size == size) { "Insufficient $tag $group patches" }
        return pads
    }

    private fun draw(source: Source, group: Group, random: Random, checkCancelled: () -> Unit): KitPad? {
        while (source.kits.hasNext()) {
            checkCancelled()
            val kit = source.kits.next()
            val prefix = "${source.tag} "
            val candidates = when {
                source.tag == "808" -> listOfNotNull(kit.getOrNull(1)?.as808Kick())
                this == BASS_DRUM && source.tag in BASS_FOUNDATION_ENGINES -> kit.take(1)
                else -> kit
            }.filter { pad ->
                if (group == Group.DEFAULT) accepts(pad) else pad.hatGroup() == group
            }.let { filtered ->
                val seenOld = HashSet<Int>()
                filtered.filter { pad ->
                    val oldId = pad.vintageDrumPatch?.presetId ?: return@filter true
                    seenOld.add(oldId)
                }
            }.map {
                if (it.name.startsWith(prefix, ignoreCase = true)) it else it.copy(name = "$prefix${it.name}")
            }
            if (candidates.isNotEmpty()) return candidates.random(random)
        }
        return null
    }

    private fun KitPad.as808Kick(): KitPad? {
        val patch = sub808Patch ?: return null
        return copy(
            name = "Kick $name",
            sub808Patch = patch.copy(
                attackMs = patch.attackMs.coerceIn(0.5f, 3f),
                decayMs = patch.decayMs.coerceIn(85f, 360f),
                sustainLevel = 0f,
                releaseMs = patch.releaseMs.coerceIn(20f, 100f),
                punchSemi = patch.punchSemi.coerceIn(8f, 24f),
                punchDecayMs = patch.punchDecayMs.coerceIn(12f, 45f),
                lfoDepth = 0f,
                glideMs = 0f,
                glideFromNote = null,
                organDrawbars = false
            )
        )
    }

    private data class Source(val tag: String, val kits: Iterator<List<KitPad>>)

    private enum class Group { DEFAULT, CLOSED_HAT, OPEN_HAT, PEDAL_HAT }

    private fun KitPad.isCowbellOrBell(): Boolean {
        if (name.contains("Agogo", ignoreCase = true) ||
            name.contains("Agogô", ignoreCase = true) ||
            name.contains("AGO ", ignoreCase = true)
        ) return false
        return drumVoice() == DrumVoice.COWBELL ||
            africanPercPatch?.voiceType == AfricanPercVoice.GANKOGUI_BELL ||
            percPatch?.body == HandPercBody.CAMPANA_AGOGO &&
                (name.contains("Bell", ignoreCase = true) || name.contains("Campana", ignoreCase = true))
    }

    private fun KitPad.hatGroup(): Group? = when (drumVoice()) {
        DrumVoice.OPEN_HAT -> Group.OPEN_HAT
        DrumVoice.CLOSED_HAT -> {
            val isPedal = hatArticulation() == VoiceArticulation.PEDAL ||
                hybridPatch?.stroke == 2 ||
                ((vintageDrumPatch != null || hybridPatch != null) &&
                    (name.contains("PHH", ignoreCase = true) || name.contains("PEDAL", ignoreCase = true)))
            if (isPedal) Group.PEDAL_HAT else Group.CLOSED_HAT
        }
        else -> null
    }

    private fun KitPad.hatArticulation(): VoiceArticulation? = drumPatch?.articulation ?: fmPatch?.articulation
        ?: modalPatch?.articulation ?: chipPatch?.articulation ?: additivePatch?.articulation
}

fun KitPad.drumVoice(): DrumVoice? = drumPatch?.voice ?: fmPatch?.voice
    ?: modalPatch?.voice ?: hybridPatch?.voice ?: chipPatch?.voice ?: additivePatch?.voice ?: vintageDrumVoice()

private fun KitPad.vintageDrumVoice(): DrumVoice? {
    val patch = vintageDrumPatch ?: return null
    VintageDrumSynth.drumVoice(patch.presetId)?.let { return it }
    if (!VintageDrumSynth.hasActivePreset(patch.presetId)) return null
    val info = VintageDrumSynth.presetInfo(patch.presetId)
    return when (info.familyId) {
        0 -> DrumVoice.KICK
        1 -> DrumVoice.SNARE
        4 -> DrumVoice.CLAP
        else -> null
    }
}

private val BASS_FOUNDATION_ENGINES = setOf("LAT", "AFR", "ASI")

@Suppress("UNUSED_PARAMETER")
private fun oldDrumKit(
    genre: VintageDrumGenre,
    rootNote: Int,
    scale: MusicalScale,
    random: Random,
    activePadIndices: Set<Int>,
    checkCancelled: () -> Unit
): List<KitPad> = VintageDrumSynth.generateRandomKit(
    genre = genre,
    rng = random,
    activePadIndices = emptySet(),
    checkCancelled = checkCancelled
).second
