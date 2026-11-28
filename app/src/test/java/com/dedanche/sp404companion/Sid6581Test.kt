package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.PadTweakEngine
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class Sid6581Test {
    @Test fun palFrequencyWordRingAndHardSyncUseTheAdjacentOscillator() {
        val chip = Sid6581(192_000)
        chip.write(8, 0x80)
        chip.write(15, 0x80)
        chip.write(18, Sid6581.SAW or Sid6581.SYNC)
        repeat(255) { chip.clock() }
        assertEquals(127, chip.read(0x1B))
        chip.clock()
        assertEquals(0, chip.read(0x1B))
        chip.write(18, Sid6581.TRIANGLE or Sid6581.RING)
        assertEquals(0, chip.read(0x1B))
        chip.write(15, 0)
        repeat(256) { chip.clock() }
        assertEquals(255, chip.read(0x1B))
        chip.write(18, Sid6581.TRIANGLE)
        assertEquals(0, chip.read(0x1B))
        assertEquals(440.0, Sid6581.frequencyHz(Sid6581.frequencyWord(440.0)), 0.03)
    }

    @Test fun filterRoutingAndVoiceThreeMuteFollowTheModeRegister() {
        val chip = Sid6581(192_000)
        chip.write(0x18, 15)
        assertEquals(0.2, chip.mix(0.3, 0.0, 0.3), 1e-9)
        chip.write(0x18, 0x8F)
        assertEquals(0.1, chip.mix(0.3, 0.0, 0.3), 1e-9)
        chip.write(0x17, 1)
        assertEquals(0.0, chip.mix(0.3, 0.0, 0.3), 1e-9)
        chip.write(0x18, 0x8F or Sid6581.LOW_PASS)
        assertTrue(chip.mix(0.3, 0.0, 0.3) > 0.0)
    }

    @Test fun adsrAndNoiseAdvanceOnSidCycles() {
        val chip = Sid6581(192_000)
        chip.write(15, 0x80)
        chip.write(18, Sid6581.NOISE or Sid6581.GATE)
        repeat(8) { chip.clock() }
        assertEquals(0, chip.read(0x1C))
        chip.clock()
        assertEquals(1, chip.read(0x1C))
        repeat(8) { chip.clock() }
        assertEquals(0xFF, chip.read(0x1B))
        chip.clock()
        assertEquals(0xFE, chip.read(0x1B))
        assertEquals(2, chip.read(0x1C))
        repeat(64) { chip.clock() }
        assertEquals(0xFC, chip.read(0x1B))
        chip.write(18, Sid6581.NOISE)
        repeat(26) { chip.clock() }
        assertEquals(6, chip.read(0x1C))
        // At envelope level six, each release step takes 30 periods of nine cycles.
        repeat(269) { chip.clock() }
        assertEquals(6, chip.read(0x1C))
        chip.clock()
        assertEquals(5, chip.read(0x1C))
        repeat(5 * 270) { chip.clock() }
        assertEquals(0, chip.read(0x1C))
    }

    @Test fun cycleTimedAdsrLatchesTheLevelBeforeTheEnvelopeStep() {
        val chip = Sid6581(192_000, refined = true, cycleTimed = true)
        chip.write(18, Sid6581.PULSE or Sid6581.GATE)
        repeat(13) { chip.clock() }
        assertEquals(0, chip.read(0x1C))
        chip.clock()
        assertEquals(1, chip.read(0x1C))
        repeat(10) { chip.clock() }
        assertEquals(2, chip.read(0x1C))
        chip.write(18, Sid6581.PULSE)
        repeat(9) { chip.clock() }
        assertEquals(2, chip.read(0x1C))
        chip.clock()
        assertEquals(1, chip.read(0x1C))
        repeat(10) { chip.clock() }
        assertEquals(0, chip.read(0x1C))
        repeat(300) { chip.clock() }
        assertEquals(0, chip.read(0x1C))
    }

    @Test fun filterCanStillUseVoiceThreeWhenItsDirectOutputIsMuted() {
        val chip = Sid6581(192_000, refined = true, cycleTimed = true)
        chip.write(0x18, 0x8F or Sid6581.LOW_PASS)
        assertEquals(0.0, chip.mix(0.0, 0.0, 0.3), 0.0)
        chip.write(0x17, 4)
        assertTrue(chip.mix(0.0, 0.0, 0.3) > 0.0)
    }

    @Test fun registerKitRendersSixteenPadsAndRoundTripsThroughK3() {
        val genre = ChipDrumGenre.SID_6581_PAL
        val scale = MusicalScale.NATURAL_MINOR
        val seed = 6581
        val pads = ChipDrumSynth.generateRandomChipKit(genre, 36, scale, Random(seed))
        assertEquals((0..15).toList(), pads.map { it.padIndex })
        assertEquals(listOf(4, 5, 6), pads.filter { it.muteGroup == 1 }.map { it.padIndex })
        assertEquals(16, pads.map { it.pcm.contentHashCode() }.toSet().size)
        for (pad in pads) {
            assertEquals(Sid6581.CYCLE_TIMED_PROGRAM, pad.chipPatch?.sidProgramVersion)
            assertEquals(pad.name, 0, pad.pcm.first().toInt())
            assertEquals(pad.name, 0, pad.pcm.last().toInt())
            assertTrue(pad.name, pad.pcm.maxOf { abs(it.toInt()) } in 400..32_766)
        }

        val config = KitShapingConfig(seed = seed)
        val shaped = KitShaper.shapeKit(pads, config.dynamics, config.tailLimit, seed, config.masterColor)
        val slots = shaped.map { PadSlotUi(it.padIndex, it) }
        val code = KitShareCodec.encodeSnapshot("CHP", genre.name, 36, scale, 118, "PAL", slots, config)
        val restored = checkNotNull(checkNotNull(KitShareCodec.decode(code)).padSnapshot)
        assertEquals(16, restored.size)
        for ((before, after) in shaped.zip(restored)) {
            val pad = KitShaper.recreatePad(after.slot.kitPad) {}
            assertEquals(before.chipPatch, pad.chipPatch)
            assertArrayEquals(before.pcm, pad.pcm)
        }
        val (pcm, channels) = KitShaper.resolvePadFloatForExport(shaped[11], shaped, config, false, sampleRate = 96_000)
        assertEquals(1, channels)
        assertTrue(abs(pcm.size - 2 * shaped[11].pcm.size) <= 1)
        assertTrue(pcm.any { abs(it) > 0.01f } && pcm.all { it.isFinite() && abs(it) < 1f })
    }

    @Test fun cutoffAndNoiseClockControlsChangeIndependentRegisters() {
        val pads = Sid6581Kit.patches(36, MusicalScale.NATURAL_MINOR, Random(6581))
        val hat = pads[4]
        val original = checkNotNull(hat.chipPatch)
        fun tweak(pitch: Float, cutoff: Float, res: Float) = checkNotNull(
            PadTweakEngine.applyPadTweak(hat, pitch, 1f, cutoff, 0f, 0f, res, null, null) {}.chipPatch
        )
        val retuned = tweak(-1f, 1f, 0f)
        assertTrue(retuned.lfsrRateHz < original.lfsrRateHz)
        assertEquals(original.baseHz, retuned.baseHz, 0f)
        assertEquals(original.toneHz, retuned.toneHz, 0f)
        val brighter = tweak(0f, 1.28f, 0.35f)
        assertTrue(brighter.toneHz > original.toneHz)
        assertTrue(brighter.resonance > original.resonance)
        assertEquals(original.lfsrRateHz, brighter.lfsrRateHz, 0f)
        assertFalse(ChipDrumSynth.render(original).contentEquals(ChipDrumSynth.render(brighter)))
    }
}
