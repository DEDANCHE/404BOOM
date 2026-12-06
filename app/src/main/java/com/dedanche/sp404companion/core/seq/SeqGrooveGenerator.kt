package com.dedanche.sp404companion.core.seq

import com.dedanche.sp404companion.core.audio.AsciiGrooveSequencer
import com.dedanche.sp404companion.core.audio.DrumVoice
import com.dedanche.sp404companion.core.audio.GroovePreset
import com.dedanche.sp404companion.core.audio.KitPad
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

internal enum class SeqGenStyle(
    val label: String,
    val preset: GroovePreset,
    val bpm: Int,
    val kickAnchors: List<Int>,
    val pickupSteps: List<Int>,
    val responseKicks: List<Int>,
    val hatAccents: List<Int>,
    val snareDelayMs: Int,
    val hatOffsetMs: Int,
    val openHatTicks: Int,
    val percussionAccents: List<Int> = hatAccents
) {
    BOOM_BAP("BOOM BAP", GroovePreset.BOOM_BAP, 90,
        kickAnchors = listOf(0, 8), pickupSteps = listOf(6, 14, 3, 11), responseKicks = listOf(7, 10, 3, 14),
        hatAccents = listOf(0, 4, 8, 12), snareDelayMs = 12, hatOffsetMs = 4, openHatTicks = 240),
    TRAP_DRILL("TRAP / DRILL", GroovePreset.TRAP_DRILL, 142,
        kickAnchors = listOf(0, 8, 10), pickupSteps = listOf(7, 11, 14, 3), responseKicks = listOf(6, 14, 7, 3),
        hatAccents = listOf(0, 6, 8, 14), snareDelayMs = 3, hatOffsetMs = -2, openHatTicks = 150),
    FOUR_FLOOR("HOUSE / TECHNO", GroovePreset.FOUR_FLOOR, 126,
        kickAnchors = listOf(0, 4, 8, 12), pickupSteps = listOf(7, 15, 11, 3), responseKicks = emptyList(),
        hatAccents = listOf(2, 6, 10, 14), snareDelayMs = 0, hatOffsetMs = 0, openHatTicks = 240),
    UK_GARAGE("UK GARAGE", GroovePreset.UKG_2STEP, 132,
        kickAnchors = listOf(0, 10), pickupSteps = listOf(3, 11, 7, 15), responseKicks = listOf(7, 15, 6, 11),
        hatAccents = listOf(2, 6, 10, 14), snareDelayMs = 6, hatOffsetMs = -5, openHatTicks = 180),
    DRUM_AND_BASS("DRUM & BASS", GroovePreset.DNB_BREAK, 172,
        kickAnchors = listOf(0, 10), pickupSteps = listOf(6, 11, 14, 3), responseKicks = listOf(6, 14, 7, 11),
        hatAccents = listOf(0, 4, 10, 14), snareDelayMs = 2, hatOffsetMs = -3, openHatTicks = 120),
    AFRO_DEMBOW("AFRO / DEMBOW", GroovePreset.AFRO_DEMBOW, 106,
        kickAnchors = listOf(0, 4, 8, 12), pickupSteps = listOf(6, 10, 14, 3), responseKicks = listOf(14, 6, 15, 10),
        hatAccents = listOf(0, 6, 10, 14), snareDelayMs = 5, hatOffsetMs = 3, openHatTicks = 180, percussionAccents = listOf(1, 6, 9, 14)),
    DANCEHALL("90s DANCEHALL", GroovePreset.DANCEHALL_90S, 94,
        kickAnchors = listOf(0, 8), pickupSteps = listOf(5, 13, 7, 11), responseKicks = listOf(15, 7, 10, 14),
        hatAccents = listOf(2, 6, 10, 14), snareDelayMs = 9, hatOffsetMs = 3, openHatTicks = 180, percussionAccents = listOf(1, 5, 9, 13)),
    SHATTA("SHATTA", GroovePreset.SHATTA, 102,
        kickAnchors = listOf(0, 6, 14), pickupSteps = listOf(7, 13, 11, 3), responseKicks = listOf(9, 11, 7, 15),
        hatAccents = listOf(0, 4, 8, 12), snareDelayMs = 2, hatOffsetMs = -2, openHatTicks = 120, percussionAccents = listOf(7, 15));

    val swing: Int get() = requireNotNull(AsciiGrooveSequencer.patternForPreset(preset)).swingPercent - 50
}

internal enum class SeqGenRole(val label: String, val preferredPad: Int) {
    KICK("KICK", 0),
    SNARE("SNARE / CLAP", 3),
    CLOSED_HAT("CLOSED HH", 4),
    OPEN_HAT("OPEN HH", 6),
    PERCUSSION("PERC", 8)
}

internal data class SeqGeneratedDraft(
    val style: SeqGenStyle,
    val seed: Int,
    val sourceBank: Int,
    val pattern: SeqPattern,
    val roles: Map<SeqGenRole, Int>,
    val variation: Int
)

internal object SeqGrooveGenerator {
    private data class Hit(val role: SeqGenRole, val event: SeqEvent)

    fun assign(pads: Map<Int, KitPad>, automaticRoles: Set<SeqGenRole> = SeqGenRole.entries.toSet()): Map<SeqGenRole, Int> {
        val available = pads.filterValues { it.pcm.isNotEmpty() }
        val roles = available.mapValues { inferRole(it.value) }
        val result = linkedMapOf<SeqGenRole, Int>()
        val eligible = SeqGenRole.entries.filter { it in automaticRoles }
        for (role in eligible) {
            val matching = roles.keys.filter { roles[it] == role }
            val selected = matching.minByOrNull { kotlin.math.abs(it - role.preferredPad) }
            if (selected != null) result[role] = selected
        }
        val unclassified = roles.keys.filter { roles[it] == null }.toMutableList()
        for (role in eligible) {
            if (role in result) continue
            val fallback = unclassified.minByOrNull { kotlin.math.abs(it - role.preferredPad) } ?: continue
            unclassified.remove(fallback)
            result[role] = fallback
        }
        return result
    }

    fun rerollSeed(previousSeed: Int, random: Random): Int {
        // Choose one of the three other rhythmic shapes, then randomize the accents independently.
        val shape = ((previousSeed and 3) + random.nextInt(1, 4)) and 3
        return (random.nextInt() and -4) or shape
    }

    fun generate(style: SeqGenStyle, bank: Int, roles: Map<SeqGenRole, Int>, bpm: Int, swing: Int,
                 bars: Int, seed: Int, variation: Int = 50): SeqGeneratedDraft {
        require(bank in 0 until SEQ_BANKS && roles.values.all { it in 0 until SEQ_PADS })
        val steps = requireNotNull(AsciiGrooveSequencer.patternForPreset(style.preset)).steps.take(SEQ_PADS)
        val amount = variation.coerceIn(0, 100)
        val pattern = SeqPattern(bpm.coerceIn(40, 200), swing.coerceIn(-50, 50), bars = bars.coerceIn(1, 64))
        val addresses = roles.mapValues { SeqAddress(bank, it.value) }
        val randomByRole = SeqGenRole.entries.associateWith { Random(seed.toLong() + 1_000_003L * (it.ordinal + 1)) }
        val spread = amount / 10
        val preferredFill = when (style) {
            SeqGenStyle.TRAP_DRILL, SeqGenStyle.FOUR_FLOOR, SeqGenStyle.UK_GARAGE -> SeqGenRole.CLOSED_HAT
            SeqGenStyle.BOOM_BAP, SeqGenStyle.DRUM_AND_BASS -> SeqGenRole.SNARE
            SeqGenStyle.AFRO_DEMBOW, SeqGenStyle.DANCEHALL, SeqGenStyle.SHATTA -> SeqGenRole.PERCUSSION
        }
        val preferredPickup = if (preferredFill == SeqGenRole.PERCUSSION || style == SeqGenStyle.FOUR_FLOOR) preferredFill else SeqGenRole.KICK
        val pickup = preferredPickup.takeIf { it in addresses } ?: SeqGenRole.entries.firstOrNull { it in addresses }
        val fillRole = listOf(preferredFill, SeqGenRole.SNARE, SeqGenRole.PERCUSSION, SeqGenRole.CLOSED_HAT, SeqGenRole.KICK,
            SeqGenRole.OPEN_HAT).firstOrNull { it in addresses }
        val halfTime = style == SeqGenStyle.TRAP_DRILL && amount >= 70 && (seed and 1) == 1
        val hasOpenHat = SeqGenRole.OPEN_HAT in addresses
        val addOpenHat = hasOpenHat && steps.none { 6 in it }
        val hits = ArrayList<Hit>()
        // Convert the feel from milliseconds at this tempo and leave space for short rolls.
        val timingScale = pattern.bpm * SEQ_TICKS_PER_BEAT * amount / 6_000_000.0
        fun timingTicks(ms: Int): Int = (ms * timingScale).roundToInt().coerceIn(-12, 12)

        repeat(pattern.bars) { bar ->
            val phraseBar = bar % 4
            val turnaround = phraseBar == 3 || bar == pattern.bars - 1
            val answer = phraseBar == 1 || turnaround
            val sectionEnd = bar % 8 == 7 || bar == pattern.bars - 1
            val phraseShape = (seed ushr ((bar / 4) * 2)) and 3
            val shape = when {
                bar == 0 -> phraseShape
                turnaround -> phraseShape xor 2
                answer -> phraseShape xor 1
                else -> phraseShape
            }
            val responseKick = if (amount >= 40 && answer) style.responseKicks.getOrNull(shape) else null
            val barStart = bar * pattern.barTicks
            val barEnd = barStart + pattern.barTicks - 1
            val barHits = mutableMapOf<Pair<Int, SeqAddress>, Hit>()

            fun add(role: SeqGenRole, localTick: Int, accent: Int, offset: Int = 0, short: Boolean = false) {
                val sound = addresses[role] ?: return
                val tick = barStart + localTick
                val swung = pattern.playbackTick(tick)
                val duration = when {
                    short -> SEQ_STEP / 4
                    role == SeqGenRole.OPEN_HAT -> style.openHatTicks
                    else -> SEQ_STEP / 2
                }
                val gate = role == SeqGenRole.OPEN_HAT || (short && role == SeqGenRole.CLOSED_HAT)
                val note = SeqEvent(tick, sound, accent.coerceIn(1, 127), duration,
                    offset = offset.coerceIn(barStart - swung, barEnd - swung), gate = gate)
                val key = tick to sound
                if ((barHits[key]?.event?.velocity ?: 0) < note.velocity) barHits[key] = Hit(role, note)
            }

            steps.forEachIndexed { step, indices ->
                val tick = step * SEQ_STEP
                val openAtStep = 6 in indices || (addOpenHat && step == 10)
                val base = if (addOpenHat && step == 10) indices + 6 else indices
                for (index in base) {
                    if (halfTime && index == 3) continue
                    val role = if (index == 6 && !hasOpenHat) SeqGenRole.CLOSED_HAT else sourceRole(index)
                    if (role !in addresses) continue
                    if (role == SeqGenRole.CLOSED_HAT && hasOpenHat && openAtStep) continue
                    if (role == SeqGenRole.KICK && amount >= 60 && responseKick != null && step !in style.kickAnchors) continue
                    val ghost = index == 7 || index == 12
                    val optional = ghost || (role == SeqGenRole.CLOSED_HAT && step % 2 == 1) ||
                        (role == SeqGenRole.PERCUSSION && step !in style.percussionAccents)
                    val random = randomByRole.getValue(role)
                    val dropRate = amount * (if (answer) 30 else 15) / 100
                    if (optional && dropRate > 0 && random.nextInt(100) < dropRate) continue

                    val accent = when (role) {
                        SeqGenRole.KICK -> when {
                            step == 0 -> 118
                            step in style.kickAnchors -> 109
                            else -> 94
                        }
                        SeqGenRole.SNARE -> if (ghost) 54 else 109
                        SeqGenRole.CLOSED_HAT -> when {
                            step in style.hatAccents -> 91
                            step % 2 == 0 -> 75
                            else -> 62
                        }
                        SeqGenRole.OPEN_HAT -> if (step in style.hatAccents) 95 else 85
                        SeqGenRole.PERCUSSION -> if (step in style.percussionAccents) 87 else 68
                    }
                    val offset = when (role) {
                        SeqGenRole.KICK -> 0
                        SeqGenRole.SNARE -> timingTicks(style.snareDelayMs + if (ghost) 5 else 0)
                        SeqGenRole.CLOSED_HAT, SeqGenRole.OPEN_HAT ->
                            if (step % 4 != 0) timingTicks(style.hatOffsetMs) else 0
                        SeqGenRole.PERCUSSION ->
                            if (step in style.percussionAccents) 0 else timingTicks(style.snareDelayMs / 2)
                    }
                    add(role, tick, accent + random.nextInt(-spread, spread + 1), offset)
                }
                if (step == responseKick) add(SeqGenRole.KICK, tick, 92 + amount / 10)
                if (halfTime && step == 8) add(SeqGenRole.SNARE, tick, 112, timingTicks(style.snareDelayMs))
            }

            if (amount > 0 && pickup != null) {
                val step = style.pickupSteps[shape]
                val openAtPickup = 6 in steps.getOrElse(step) { emptyList() } || (addOpenHat && step == 10)
                val closedOverOpen = pickup == SeqGenRole.CLOSED_HAT && hasOpenHat && openAtPickup
                if (!closedOverOpen) add(pickup, step * SEQ_STEP + SEQ_STEP / 2, 48 + amount / 5, short = true)
            }

            if (fillRole != null && ((amount >= 45 && turnaround) || (amount >= 80 && answer))) {
                val step = when (style) {
                    SeqGenStyle.TRAP_DRILL -> listOf(14, 15, 11, 15)[shape]
                    SeqGenStyle.FOUR_FLOOR, SeqGenStyle.UK_GARAGE -> listOf(15, 11, 7, 15)[shape]
                    SeqGenStyle.BOOM_BAP, SeqGenStyle.DRUM_AND_BASS -> listOf(15, 14, 15, 11)[shape]
                    SeqGenStyle.AFRO_DEMBOW, SeqGenStyle.DANCEHALL, SeqGenStyle.SHATTA -> listOf(15, 11, 15, 13)[shape]
                }
                val openAtFill = 6 in steps[step] || (addOpenHat && step == 10)
                val fillStep = if (fillRole == SeqGenRole.CLOSED_HAT && hasOpenHat && openAtFill) step - 1 else step
                val offsets = when {
                    fillRole == SeqGenRole.KICK || fillRole == SeqGenRole.OPEN_HAT -> listOf(90)
                    !sectionEnd -> if (turnaround) listOf(60, 100) else listOf(90)
                    style == SeqGenStyle.TRAP_DRILL && fillRole == SeqGenRole.CLOSED_HAT && shape % 2 == 1 -> listOf(40, 80)
                    fillRole == SeqGenRole.CLOSED_HAT && amount >= 80 -> listOf(30, 60, 90)
                    fillRole == SeqGenRole.SNARE && amount >= 80 -> listOf(30, 90)
                    fillRole == SeqGenRole.PERCUSSION -> listOf(40, 90)
                    else -> listOf(90)
                }
                val leadInRole = when (fillRole) {
                    SeqGenRole.SNARE -> SeqGenRole.PERCUSSION
                    SeqGenRole.PERCUSSION, SeqGenRole.CLOSED_HAT -> SeqGenRole.SNARE
                    else -> null
                }
                if (sectionEnd && pattern.bars > 1 && amount >= 65 && leadInRole != null) {
                    add(leadInRole, (fillStep - 1) * SEQ_STEP + 90, 55, short = true)
                }
                for ((index, offset) in offsets.withIndex()) {
                    val accentPosition = if (style == SeqGenStyle.TRAP_DRILL && shape % 2 == 1) offsets.lastIndex - index else index
                    val accent = 46 + amount / 8 + accentPosition * 7 + if (sectionEnd) 8 else 0
                    add(fillRole, fillStep * SEQ_STEP + offset, accent, short = true)
                }
            }
            hits.addAll(barHits.values.sortedWith(compareBy<Hit>({ it.event.tick }, { it.event.sound.index })))
        }
        if (hasOpenHat) articulateHats(pattern, hits)
        return SeqGeneratedDraft(style, seed, bank, pattern.copy(events = hits.map(Hit::event)), roles.toMap(), amount)
    }

    private fun articulateHats(pattern: SeqPattern, hits: MutableList<Hit>) {
        // Use swung onsets, including the first closed hat in the following measure.
        val hats = hits.indices.filter { hits[it].role == SeqGenRole.CLOSED_HAT || hits[it].role == SeqGenRole.OPEN_HAT }
            .sortedByDescending { pattern.startOf(hits[it].event) }
        var nextHat = pattern.lengthTicks
        for (index in hats) {
            val hit = hits[index]
            val start = pattern.startOf(hit.event)
            if (hit.event.gate) {
                val duration = minOf(hit.event.duration, (nextHat - start).coerceAtLeast(1))
                hits[index] = hit.copy(event = hit.event.copy(duration = duration, gate = duration > 1))
            }
            nextHat = start
        }
    }

    private fun sourceRole(pad: Int): SeqGenRole = when (pad) {
        0, 1, 2 -> SeqGenRole.KICK
        3, 7, 12 -> SeqGenRole.SNARE
        4, 5 -> SeqGenRole.CLOSED_HAT
        6 -> SeqGenRole.OPEN_HAT
        else -> SeqGenRole.PERCUSSION
    }

    private fun inferRole(pad: KitPad): SeqGenRole? {
        val voice = pad.drumPatch?.voice ?: pad.fmPatch?.voice ?: pad.modalPatch?.voice ?:
            pad.chipPatch?.voice ?: pad.additivePatch?.voice
        if (voice != null) return when (voice) {
            DrumVoice.KICK -> SeqGenRole.KICK
            DrumVoice.SNARE, DrumVoice.CLAP, DrumVoice.RIMSHOT -> SeqGenRole.SNARE
            DrumVoice.CLOSED_HAT -> SeqGenRole.CLOSED_HAT
            DrumVoice.OPEN_HAT -> SeqGenRole.OPEN_HAT
            else -> SeqGenRole.PERCUSSION
        }
        if (pad.sub808Patch != null) return SeqGenRole.KICK
        val words = pad.name.lowercase(Locale.ROOT).split(Regex("[^a-z0-9]+")).toSet()
        return when {
            words.any { it in setOf("kick", "bd", "bassdrum") } -> SeqGenRole.KICK
            words.any { it in setOf("snare", "sn", "clap", "rim", "rimshot") } -> SeqGenRole.SNARE
            ("open" in words && words.any { it in setOf("hat", "hh", "hihat") }) || "oh" in words -> SeqGenRole.OPEN_HAT
            words.any { it in setOf("hat", "hh", "ch", "hihat") } -> SeqGenRole.CLOSED_HAT
            words.any { it in setOf("perc", "tom", "shaker", "cowbell", "crash", "ride") } -> SeqGenRole.PERCUSSION
            else -> null
        }
    }
}
