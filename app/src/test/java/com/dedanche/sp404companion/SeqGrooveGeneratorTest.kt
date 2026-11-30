package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.seq.SEQ_MAX_EVENTS
import com.dedanche.sp404companion.core.seq.SEQ_STEP
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqGenRole
import com.dedanche.sp404companion.core.seq.SeqGenStyle
import com.dedanche.sp404companion.core.seq.SeqGrooveGenerator
import com.dedanche.sp404companion.core.seq.SeqPattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SeqGrooveGeneratorTest {
    @Test
    fun automaticRolesPreferNamedSoundsAndSkipEmptyPads() {
        val pads = mapOf(
            0 to KitPad(0, "Untitled", shortArrayOf(20)),
            7 to KitPad(7, "Vinyl Kick", shortArrayOf(20)),
            9 to KitPad(9, "Open HH", shortArrayOf(20)),
            3 to KitPad(3, "Snare", shortArrayOf())
        )
        val roles = SeqGrooveGenerator.assign(pads)
        assertEquals(7, roles[SeqGenRole.KICK])
        assertEquals(9, roles[SeqGenRole.OPEN_HAT])
        assertEquals(0, roles[SeqGenRole.SNARE])
        assertTrue(3 !in roles.values)
    }

    @Test
    fun fourShapesMoveOnsetsWithOnlyOnePadAndKeepTheStyleAnchors() {
        val roles = mapOf(SeqGenRole.KICK to 7)
        for (style in SeqGenStyle.entries) {
            val patterns = (404..407).map { seed ->
                SeqGrooveGenerator.generate(style, 4, roles, 126, 0, 1, seed).pattern
            }
            val onsets = patterns.map { pattern -> pattern.events.map { it.tick }.toSet() }
            assertEquals(style.label, 4, onsets.distinct().size)
            assertTrue(onsets.all { ticks -> style.kickAnchors.all { it * SEQ_STEP in ticks } })
            if (style == SeqGenStyle.FOUR_FLOOR) {
                assertTrue(onsets.all { ticks -> ticks.filter { it % SEQ_STEP == 0 }.sorted() == listOf(0, 480, 960, 1440) })
            }
        }
        val random = Random(404)
        var seed = 404
        repeat(16) {
            val next = SeqGrooveGenerator.rerollSeed(seed, random)
            assertNotEquals(seed and 3, next and 3)
            seed = next
        }
    }

    @Test
    fun trapUsesStraightAndTripletRollsAndCanAnswerInHalfTime() {
        val roles = mapOf(SeqGenRole.KICK to 0, SeqGenRole.SNARE to 3, SeqGenRole.CLOSED_HAT to 4, SeqGenRole.OPEN_HAT to 6)
        fun generate(seed: Int, variation: Int) =
            SeqGrooveGenerator.generate(SeqGenStyle.TRAP_DRILL, 0, roles, 142, 0, 1, seed, variation).pattern
        fun hatRoll(pattern: SeqPattern): List<Int> =
            pattern.events.filter { it.sound.pad == 4 && it.tick % SEQ_STEP != 0 }.map { it.tick % SEQ_STEP }

        assertEquals(generate(404, 0), generate(405, 0))
        val straight = generate(404, 100)
        val triplet = generate(405, 100)
        assertEquals(listOf(30, 60, 90), hatRoll(straight))
        assertEquals(listOf(40, 80), hatRoll(triplet))
        assertTrue(straight.events.any { it.sound.pad == 3 && it.tick == 480 && it.velocity >= 99 })
        assertTrue(triplet.events.any { it.sound.pad == 3 && it.tick == 960 && it.velocity >= 99 })
        assertTrue(triplet.events.none { it.sound.pad == 3 && it.tick == 480 && it.velocity >= 99 })
    }

    @Test
    fun boomBapRepeatsTheMotifAndVariesTheAnswerAndTheTurnaround() {
        val draft = SeqGrooveGenerator.generate(SeqGenStyle.BOOM_BAP, 0, mapOf(SeqGenRole.KICK to 0), 90, 0, 4, 404)
        val barTicks = draft.pattern.barTicks
        val onsetsByBar = draft.pattern.events.groupBy { it.tick / barTicks }
            .mapValues { (_, events) -> events.map { it.tick % barTicks } }
        assertEquals(onsetsByBar[0], onsetsByBar[2])
        assertNotEquals(onsetsByBar[0], onsetsByBar[1])
        assertNotEquals(onsetsByBar[1], onsetsByBar[3])
    }

    @Test
    fun heavierSectionEndUsesALeadInAndSparseKitsKeepTheirFill() {
        val full = mapOf(SeqGenRole.KICK to 0, SeqGenRole.SNARE to 3, SeqGenRole.CLOSED_HAT to 4)
        val pattern = SeqGrooveGenerator.generate(SeqGenStyle.FOUR_FLOOR, 0, full, 126, 0, 8, 404, 100).pattern
        fun extraHits(bar: Int, pad: Int) = pattern.events.filter {
            it.tick / pattern.barTicks == bar && it.sound.pad == pad && it.tick % SEQ_STEP != 0
        }
        assertTrue(extraHits(3, 3).isEmpty())
        assertEquals(1, extraHits(7, 3).size)
        assertTrue(extraHits(7, 4).maxOf { it.velocity } > extraHits(3, 4).maxOf { it.velocity })

        val snareOnly = SeqGrooveGenerator.generate(SeqGenStyle.SHATTA, 0, mapOf(SeqGenRole.SNARE to 3), 102, 0, 2, 404, 100).pattern
        assertTrue(snareOnly.events.count { it.tick >= snareOnly.barTicks && it.tick % SEQ_STEP != 0 } > 1)
    }

    @Test
    fun trapHalfTimeKeepsTheSameBackbeatOverTheWholePhrase() {
        val snareOnly = mapOf(SeqGenRole.SNARE to 3)
        val pattern = SeqGrooveGenerator.generate(SeqGenStyle.TRAP_DRILL, 0, snareOnly, 142, 0, 4, 405, 100).pattern
        val backbeats = pattern.events.filter { it.velocity >= 99 && it.tick % SEQ_STEP == 0 }
        assertEquals(listOf(960, 2880, 4800, 6720), backbeats.map { it.tick })
    }

    @Test
    fun openHatsFollowTheNextSwungHatAndRetainTheirTailOnSparseKits() {
        val hats = mapOf(SeqGenRole.CLOSED_HAT to 4, SeqGenRole.OPEN_HAT to 6)
        fun generate(roles: Map<SeqGenRole, Int>) =
            SeqGrooveGenerator.generate(SeqGenStyle.FOUR_FLOOR, 0, roles, 126, 40, 1, 404, 0).pattern

        val full = generate(hats)
        val open = full.events.first { it.sound.pad == 6 }
        val close = full.events.first { it.sound.pad == 4 && it.tick > open.tick }
        assertTrue(open.gate)
        assertEquals(full.startOf(close) - full.startOf(open), open.duration)
        assertEquals(168, open.duration)

        val sparse = generate(hats - SeqGenRole.CLOSED_HAT)
        val alone = sparse.events.first { it.sound.pad == 6 }
        assertEquals(240, alone.duration)

        val rolls = SeqGrooveGenerator.generate(SeqGenStyle.TRAP_DRILL, 0, hats, 142, -50, 1, 405, 100).pattern
            .events.filter { it.sound.pad == 4 && it.tick % SEQ_STEP != 0 }
        assertTrue(rolls.isNotEmpty())
        assertTrue(rolls.all { it.gate && it.duration in 1..SEQ_STEP / 4 })
    }

    @Test
    fun snarePocketScalesWithTempoAndLeavesKickAnchorsOnGrid() {
        val roles = mapOf(SeqGenRole.KICK to 0, SeqGenRole.SNARE to 3)
        fun generate(bpm: Int, amount: Int) =
            SeqGrooveGenerator.generate(SeqGenStyle.BOOM_BAP, 0, roles, bpm, 0, 1, 404, amount).pattern

        val slow = generate(80, 100)
        val fast = generate(120, 100)
        assertEquals(8, slow.events.single { it.sound.pad == 3 && it.tick == 480 }.offset)
        assertEquals(12, fast.events.single { it.sound.pad == 3 && it.tick == 480 }.offset)
        assertTrue(fast.events.filter { it.sound.pad == 0 }.all { it.offset == 0 })
        assertTrue(generate(120, 0).events.all { it.offset == 0 })
    }

    @Test
    fun sparseKitsAndLongGroovesStayWithinTheirAssignedPadsAndBars() {
        for (style in SeqGenStyle.entries) {
            for (role in SeqGenRole.entries) {
                val draft = SeqGrooveGenerator.generate(style, 9, mapOf(role to 15), 174, -50, 2, 405, 0)
                assertTrue("${style.label} / ${role.label}", draft.pattern.events.isNotEmpty())
                assertTrue(draft.pattern.events.all { it.sound == SeqAddress(9, 15) })
            }
        }
        val roles = SeqGenRole.entries.associateWith { it.ordinal }
        for (swing in listOf(-50, 50)) {
            val pattern = SeqGrooveGenerator.generate(SeqGenStyle.TRAP_DRILL, 0, roles, 142, swing, 64, -1, 100).pattern
            assertEquals(64, pattern.bars)
            assertTrue(pattern.events.size <= SEQ_MAX_EVENTS)
            assertEquals(pattern.events.size, pattern.loopTimeline().size)
            assertTrue(pattern.events.all {
                it.tick in 0 until pattern.lengthTicks && it.velocity in 1..127 &&
                    it.tick / pattern.barTicks == pattern.startOf(it) / pattern.barTicks
            })
        }
    }

    @Test
    fun seededVariantsUseOnlyAssignedSoundsAndPreserveLength() {
        val assignments = mapOf(SeqGenRole.KICK to 7, SeqGenRole.SNARE to 10, SeqGenRole.CLOSED_HAT to 12)
        fun generate(seed: Int) =
            SeqGrooveGenerator.generate(SeqGenStyle.BOOM_BAP, 4, assignments, 94, 12, 4, seed)

        val draft = generate(404)
        assertEquals(draft, generate(404))
        assertNotEquals(draft.pattern.events, generate(405).pattern.events)
        assertEquals(4 * 4 * 480, draft.pattern.lengthTicks)
        assertEquals(94, draft.pattern.bpm)
        assertEquals(12, draft.pattern.swing)
        val sounds = assignments.values.mapTo(HashSet()) { SeqAddress(4, it) }
        assertTrue(draft.pattern.events.isNotEmpty())
        assertTrue(draft.pattern.events.all { it.sound in sounds && it.tick in 0 until draft.pattern.lengthTicks })
    }
}
