package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.CuicaBank
import com.dedanche.sp404companion.core.audio.HandPercBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CuicaBankTest {
    @Test
    fun bankAndSinglePadRollsUseOnlyCuica() {
        val indices = (0..15).toSet()
        val bank = CuicaBank.generate(Random(404), indices)
        val selective = CuicaBank.generate(Random(404), setOf(9))

        assertEquals(indices.toList(), bank.map { it.padIndex })
        assertEquals(16, bank.map { it.name }.distinct().size)
        assertTrue(bank.all { it.percPatch?.body == HandPercBody.CUICA })
        assertTrue(bank.all { pad -> pad.pcm.any { it != 0.toShort() } })
        assertEquals(16, bank.map { it.pcm.contentHashCode() }.distinct().size)
        assertEquals(bank.map { it.percPatch }, selective.map { it.percPatch })
        assertEquals(listOf(9), selective.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
        assertTrue(bank[9].pcm.contentEquals(selective[9].pcm))
    }
}
