package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

internal enum class DrumHitBank(val tab: Int, val tag: String, val label: String) {
    BASS_DRUM(24, "BD", "BASS DRUM / KICK"),
    SNARE_DRUM(25, "SN", "SNARE DRUM"),
    COWBELL_AGOGO(26, "CB", "COWBELL / AGOGO"),
    HI_HAT(27, "HH", "HI-HAT");

    companion object {
        const val BPM = 120
        const val GENRE = "ANY"
        const val MIN_SNARE_WIRE = 0.20f
        private const val COWBELL_SLOTS = 8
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
            SNARE_DRUM -> voice == DrumVoice.SNARE ||
                membrane != null && membrane.role == MembranePadRole.SNARE_MEMBRANE && membrane.wireBuzz >= MIN_SNARE_WIRE ||
                pad.percPatch?.body == HandPercBody.CAJON && pad.name.endsWith(" Snare", ignoreCase = true)
            COWBELL_AGOGO -> pad.bellGroup() != null
            HI_HAT -> pad.hatGroup() != null
        }
    }

    fun acceptsAt(index: Int, pad: KitPad): Boolean {
        if (index !in 0..15) return false
        return when (this) {
            COWBELL_AGOGO -> pad.bellGroup() == (if (index < COWBELL_SLOTS) Group.COWBELL else Group.AGOGO)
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
            BASS_DRUM, SNARE_DRUM -> listOf(Group.DEFAULT to 16)
            COWBELL_AGOGO -> listOf(Group.COWBELL to COWBELL_SLOTS, Group.AGOGO to (16 - COWBELL_SLOTS))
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

        if (group != Group.AGOGO) {
            addSource("VA", KitFlavor.entries.filter { it.rhythmModel == VaRhythmModel.VA }, KitGenerator::generateRandomKit)
            addSource("FM", FmDrumGenre.entries, FmDrumSynth::generateRandomFmKit)
            addSource("MDL", ModalDrumGenre.entries, ModalDrumSynth::generateRandomModalKit)
            addSource("ADD", AdditiveDrumGenre.entries, AdditiveDrumSynth::generateRandomAdditiveKit)
            addSource("CHP", ChipDrumGenre.entries.filterNot { it == ChipDrumGenre.ANY || it.registerFamily == ChipDrumGenre.NES_NTSC }, ChipDrumSynth::generateRandomChipKit)
            if (group != Group.PEDAL_HAT) {
                addSource("OLD", VintageDrumGenre.entries, ::oldDrumKit)
            }
        }
        if (group == Group.DEFAULT) {
            addSource("PRC", MembraneDrumGenre.entries, MembraneDrumSynth::generateRandomMembraneKit)
        }
        if (group == Group.DEFAULT || group == Group.COWBELL) {
            addSource("LAT", HandPercGenre.entries, HandPercSynth::generateRandomPercKit)
        }
        if (group == Group.AGOGO) {
            addSource("LAT", HandPercGenre.entries, ::latinAgogos)
            addSource("AFR", AfricanPercGenre.entries, AfricanPercSynth::generateRandomAfricanPercKit)
            addSource("OLD", VintageDrumGenre.entries.filter { it.machineGroup == VintageMachineGroup.R100 }, ::oldAgogos)
        }
        if (this == BASS_DRUM) {
            addSource("AFR", AfricanPercGenre.entries, AfricanPercSynth::generateRandomAfricanPercKit)
            addSource("ASI", AsianPercGenre.entries, AsianPercSynth::generateRandomAsianPercKit)
            addSource("808", Sub808Genre.entries, Sub808KitGenerator::generateRandom808Kit)
        }

        // Give each engine a turn before taking another genre from it.
        val pending = ArrayDeque(sources.shuffled(random))
        val pads = ArrayList<KitPad>(size)
        while (pads.size < size && pending.isNotEmpty()) {
            checkCancelled()
            val source = pending.removeFirst()
            val hit = draw(source, group, pads.size, random, checkCancelled)
            if (source.kits.hasNext()) pending.addLast(source)
            if (hit != null) pads += hit
        }
        check(pads.size == size) { "Insufficient $tag $group patches" }
        return pads
    }

    private fun draw(source: Source, group: Group, position: Int, random: Random, checkCancelled: () -> Unit): KitPad? {
        while (source.kits.hasNext()) {
            checkCancelled()
            val kit = source.kits.next()
            val candidates = when {
                source.tag == "808" -> listOfNotNull(kit.getOrNull(1)?.as808Kick())
                this == BASS_DRUM && source.tag in BASS_FOUNDATION_ENGINES -> kit.take(1)
                group == Group.AGOGO && source.tag == "AFR" -> africanAgogos(kit)
                else -> kit
            }.map { it.copy(name = "${source.tag} ${it.name}") }.filter { pad ->
                when (group) {
                    Group.DEFAULT -> accepts(pad)
                    Group.COWBELL, Group.AGOGO -> pad.bellGroup() == group
                    else -> pad.hatGroup() == group
                }
            }
            if (candidates.isNotEmpty()) {
                if (group == Group.AGOGO) {
                    // Balance the two bell registers across the full Agogo group.
                    return candidates[(position + position / 2) % candidates.size]
                }
                return candidates.random(random)
            }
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

    private enum class Group { DEFAULT, COWBELL, AGOGO, CLOSED_HAT, OPEN_HAT, PEDAL_HAT }

    private fun KitPad.bellGroup(): Group? {
        val isAgogo = name.contains("Agogo", ignoreCase = true)
        val latinBell = percPatch?.body == HandPercBody.CAMPANA_AGOGO
        val africanBell = africanPercPatch?.voiceType == AfricanPercVoice.GANKOGUI_BELL
        val vintageAgogo = vintageDrumPatch?.presetId == OLD_AGOGO_ID
        return when {
            vintageAgogo -> Group.AGOGO
            isAgogo && (latinBell || africanBell) -> Group.AGOGO
            drumVoice() == DrumVoice.COWBELL -> Group.COWBELL
            latinBell && (name.contains("Bell", ignoreCase = true) || name.contains("Campana", ignoreCase = true)) -> Group.COWBELL
            else -> null
        }
    }

    private fun KitPad.hatGroup(): Group? = when (drumVoice()) {
        DrumVoice.OPEN_HAT -> Group.OPEN_HAT
        DrumVoice.CLOSED_HAT -> if (hatArticulation() == VoiceArticulation.PEDAL) Group.PEDAL_HAT else Group.CLOSED_HAT
        else -> null
    }

    private fun KitPad.drumVoice(): DrumVoice? = drumPatch?.voice ?: fmPatch?.voice
        ?: modalPatch?.voice ?: chipPatch?.voice ?: additivePatch?.voice ?: vintageDrumVoice()

    private fun KitPad.vintageDrumVoice(): DrumVoice? {
        val patch = vintageDrumPatch ?: return null
        val info = VintageDrumSynth.presetInfo(patch.presetId)
        return when {
            info.familyId == 0 -> DrumVoice.KICK
            info.familyId == 1 -> DrumVoice.SNARE
            patch.presetId in OLD_COWBELL_IDS -> DrumVoice.COWBELL
            patch.presetId in OLD_CLOSED_HAT_IDS -> DrumVoice.CLOSED_HAT
            patch.presetId in OLD_OPEN_HAT_IDS -> DrumVoice.OPEN_HAT
            else -> null
        }
    }

    private fun KitPad.hatArticulation(): VoiceArticulation? = drumPatch?.articulation ?: fmPatch?.articulation
        ?: modalPatch?.articulation ?: chipPatch?.articulation ?: additivePatch?.articulation
}

private val BASS_FOUNDATION_ENGINES = setOf("LAT", "AFR", "ASI")
private val ALL_OLD_PAD_INDICES = (0 until 16).toSet()
private val OLD_COWBELL_IDS = setOf(20, 34, 54)
private const val OLD_AGOGO_ID = 56
private val OLD_CLOSED_HAT_IDS = setOf(9, 10, 24, 46)
private val OLD_OPEN_HAT_IDS = setOf(11, 25, 47)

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
    lockedPads = ALL_OLD_PAD_INDICES,
    checkCancelled = checkCancelled
).second

@Suppress("UNUSED_PARAMETER")
private fun oldAgogos(
    genre: VintageDrumGenre,
    rootNote: Int,
    scale: MusicalScale,
    random: Random,
    activePadIndices: Set<Int>,
    checkCancelled: () -> Unit
): List<KitPad> {
    checkCancelled()
    val info = VintageDrumSynth.presetInfo(OLD_AGOGO_ID)
    val jitter = if (genre.isModern) (random.nextFloat() * 2f - 1f) * 1.2f else 0f
    val decayScale = if (genre.isModern) 0.90f + random.nextFloat() * 0.22f else 1f
    val low = VintageDrumPatch(
        presetId = OLD_AGOGO_ID,
        machineId = info.machineId,
        modernMode = genre.isModern,
        modernStyle = genre.styleId,
        pitchSemitones = -2.0f + jitter,
        decayScale = decayScale,
        seed = random.nextInt(1, Int.MAX_VALUE)
    ).validated()
    val high = low.copy(
        pitchSemitones = 3.5f + jitter,
        decayScale = (decayScale * 0.86f).coerceIn(0.25f, 4f),
        seed = random.nextInt(1, Int.MAX_VALUE)
    ).validated()
    return listOf(
        KitPad(0, "R100 Agogo Low", ShortArray(0), vintageDrumPatch = low),
        KitPad(1, "R100 Agogo High", ShortArray(0), vintageDrumPatch = high)
    )
}

private fun latinAgogos(
    genre: HandPercGenre,
    rootNote: Int,
    scale: MusicalScale,
    random: Random,
    activePadIndices: Set<Int>,
    checkCancelled: () -> Unit
): List<KitPad> {
    val kit = HandPercSynth.generatePercKit(
        genre, rootNote, scale, random, activePadIndices, referenceVoicing = false, checkCancelled = checkCancelled
    )
    val stock = kit.filter { it.name.startsWith("Agogo") }
        .mapNotNull { it.percPatch }.sortedBy { it.carrierHz }
    val low = stock.firstOrNull() ?: HandPercSynth.randomPatch(
        HandPercBody.CAMPANA_AGOGO, genre, rootNote, scale, random
    ).let { it.copy(carrierHz = it.carrierHz.coerceIn(480f, 760f)) }
    val high = stock.getOrNull(1) ?: low.copy(
        carrierHz = low.carrierHz * 1.42f,
        cavityHz = low.cavityHz * 1.18f,
        decayMs = low.decayMs * 0.84f,
        seed = random.nextInt(1, Int.MAX_VALUE)
    )
    return listOf(
        KitPad(0, "Agogo Low ${genre.shortLabel}", ShortArray(0), percPatch = low.validated()),
        KitPad(1, "Agogo High ${genre.shortLabel}", ShortArray(0), percPatch = high.validated())
    )
}

private fun africanAgogos(kit: List<KitPad>): List<KitPad> =
    kit.filter { it.africanPercPatch?.voiceType == AfricanPercVoice.GANKOGUI_BELL && it.name.startsWith("Agogo ") }
        .sortedBy { it.africanPercPatch?.fundamentalHz }
