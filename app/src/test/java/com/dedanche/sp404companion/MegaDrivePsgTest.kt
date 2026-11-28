package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.PadTweakEngine
import com.dedanche.sp404companion.ui.viewmodel.tweakDisplayValues
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class MegaDrivePsgTest {
    private val genre = ChipDrumGenre.MEGA_DRIVE_PSG
    private val scale = MusicalScale.NATURAL_MINOR
    private val seed = 0x1988
    private fun patches() = MegaDrivePsgKit.patches(36, scale, Random(seed))

    @Test fun latchAndDataSetTenBitToneAndLogarithmicVolume() {
        val psg = MegaDrivePsg()
        psg.write(0x83)
        psg.write(0x12)
        psg.write(0x90)
        assertEquals(0f, psg.monoOutput(), 0f)
        psg.clock()
        assertEquals(-0.25f, psg.monoOutput(), 0f)
        repeat(290) { psg.clock() }
        assertEquals(-0.25f, psg.monoOutput(), 0f)
        psg.write(1)
        assertEquals(-0.198582f, psg.monoOutput(), 1e-5f)
        psg.clock()
        assertEquals(0f, psg.monoOutput(), 0f)
        repeat(291) { psg.clock() }
        assertEquals(-0.198582f, psg.monoOutput(), 1e-5f)
        psg.write(0x9F)
        assertEquals(0f, psg.monoOutput(), 0f)
    }

    @Test fun segaNoiseUsesSixteenShiftRingAndCanFollowToneThree() {
        fun pulses(mode: Int, period: Int): List<Int> {
            val psg = MegaDrivePsg()
            psg.write(0xC5)
            psg.write(0)
            psg.write(0xE0 or mode)
            psg.write(0xF0)
            psg.clock()
            return buildList {
                repeat(48) { shift ->
                    if (psg.isHigh(3)) add(shift)
                    repeat(period) { psg.clock() }
                }
            }
        }
        assertEquals(listOf(14, 30, 46), pulses(0, 32))
        assertEquals(listOf(14, 30, 46), pulses(3, 10))
        assertNotEquals(pulses(0, 32), pulses(4, 32))
    }

    @Test fun lowNoiseClockStillProducesEarlyHatAndFinalClapBurst() {
        val pads = patches()
        fun shortHit(index: Int) = ChipDrumSynth.render(
            checkNotNull(pads[index].chipPatch).copy(decayMs = 20f, lfsrRateHz = 300f).validated()
        )
        assertTrue("Hat's first pulse", shortHit(4).take(96).any { abs(it.toInt()) > 400 })
        val clap = shortHit(3)
        assertTrue("First clap tap", clap.take(96).any { abs(it.toInt()) > 400 })
        assertTrue("Final clap burst by 12 ms", (500 until 576).any { abs(clap[it] - clap[it - 1]) > 140 })
    }

    @Test fun hybridMixAndNoiseClockLeaveTheSquarePitchAlone() {
        val snare = patches()[2]
        val orig = checkNotNull(snare.chipPatch)
        fun tweak(tone: Float = 1f, mix: Float = 0f) =
            PadTweakEngine.applyPadTweak(snare, 0f, 1f, tone, mix, 0f, 0f, null, null) {}

        val brighter = tweak(tone = 1.28f)
        assertEquals(snare.tweakDisplayValues().pit, brighter.tweakDisplayValues().pit)
        assertNotEquals(snare.tweakDisplayValues().ton, brighter.tweakDisplayValues().ton)
        val blended = checkNotNull(tweak(mix = 0.05f).chipPatch)
        assertEquals(orig.noiseMix + 0.05f, blended.noiseMix, 1e-6f)
        assertEquals(orig.baseHz, blended.baseHz, 0f)
        assertEquals(orig.lfsrRateHz, blended.lfsrRateHz, 0f)
        assertFalse(
            ChipDrumSynth.render(orig.copy(noiseMix = 0f))
                .contentEquals(ChipDrumSynth.render(orig.copy(noiseMix = 1f)))
        )
    }

    @Test fun bongoArticulationsChangeAndTheShakerHasTwoStrokes() {
        val pads = patches()
        val lowBongo = checkNotNull(pads[8].chipPatch)
        assertEquals(VoiceArticulation.SLAP, pads[9].chipPatch?.articulation)
        val open = ChipDrumSynth.render(lowBongo)
        val slap = ChipDrumSynth.render(lowBongo.copy(articulation = VoiceArticulation.SLAP))
        assertFalse(open.contentEquals(slap))

        val shaker = checkNotNull(pads[13].chipPatch)
        val pcm = ChipDrumSynth.render(shaker)
        fun edgeRms(from: Double, to: Double): Double {
            val samples = (shaker.decayMs * 48 * from).roundToInt() until (shaker.decayMs * 48 * to).roundToInt()
            return sqrt(samples.sumOf {
                val edge = pcm[it].toDouble() - pcm[it - 1]
                edge * edge
            } / samples.count())
        }
        val gap = edgeRms(0.43, 0.53)
        assertTrue(gap < edgeRms(0.12, 0.32) * 0.20)
        assertTrue(gap < edgeRms(0.56, 0.82) * 0.20)
    }

    @Test fun kitProducesSixteenDistinctPadsAndRoundTripsAsExactShareCode() {
        val raw = ChipDrumSynth.generateRandomChipKit(genre, 36, scale, Random(seed))
        assertEquals((0..15).toList(), raw.map { it.padIndex })
        assertEquals(listOf(4, 5, 6), raw.filter { it.muteGroup == 1 }.map { it.padIndex })
        assertEquals(16, raw.map { it.pcm.contentHashCode() }.toSet().size)
        for (pad in raw) {
            assertTrue(pad.chipPatch?.megaDrivePsg == true)
            assertEquals(pad.name, 0, pad.pcm.first().toInt())
            assertEquals(pad.name, 0, pad.pcm.last().toInt())
            assertTrue(pad.name, pad.pcm.maxOf { abs(it.toInt()) } in 400..32000)
        }
        val config = KitShapingConfig(seed = seed)
        val shaped = KitShaper.shapeKit(raw, config.dynamics, config.tailLimit, seed, config.masterColor)
        val slots = shaped.map { PadSlotUi(it.padIndex, it) }
        val code = KitShareCodec.encodeSnapshot("CHP", genre.name, 36, scale, 128, "1988", slots, config)
        val decoded = checkNotNull(checkNotNull(KitShareCodec.decode(code)).padSnapshot)
        assertEquals(16, decoded.size)
        for ((pad, snapshot) in shaped.zip(decoded)) {
            assertEquals(pad.chipPatch, snapshot.slot.kitPad.chipPatch)
            val restored = KitShaper.recreatePad(snapshot.slot.kitPad) {}
            assertArrayEquals(pad.pcm, restored.pcm)
            assertEquals(snapshot.pcmChecksum, restored.pcm.contentHashCode())
        }

        val (samples, channels) = KitShaper.resolvePadFloatForExport(shaped[2], shaped, config, false, sampleRate = 96_000)
        assertEquals(1, channels)
        assertTrue(abs(samples.size - 2 * shaped[2].pcm.size) <= 1)
        assertTrue(samples.all { it.isFinite() && abs(it) < 1f })
        val wav = Sp404UsbProtocol.floatPcmToWav(samples, WavBitFormat.PCM_24BIT, 96_000, channels)
        val header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(96000, header.getInt(24))
        assertEquals(24, header.getShort(34).toInt())
    }
}
