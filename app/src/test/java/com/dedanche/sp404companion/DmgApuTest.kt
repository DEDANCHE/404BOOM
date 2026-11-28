package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.ChipDrumGenre
import com.dedanche.sp404companion.core.audio.ChipDrumSynth
import com.dedanche.sp404companion.core.audio.ChipWaveform
import com.dedanche.sp404companion.core.audio.DmgApu
import com.dedanche.sp404companion.core.audio.DmgChipKit
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.validated
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.PadTweakEngine
import com.dedanche.sp404companion.ui.viewmodel.tweakDisplayValues
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class DmgApuTest {
    private fun kit(activePads: Set<Int> = (0..15).toSet()) =
        ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.GAMEBOY_DMG, 36, MusicalScale.NATURAL_MINOR, Random(0x1989), activePads
        )

    private fun isolatedApu(channel: Int) = DmgApu().apply {
        write(0xFF26, 0x80)
        write(0xFF24, 0x77)
        write(0xFF25, channel or (channel shl 4))
    }

    @Test fun waveReadsTheSecondNibbleFirstAndRetriggersFromTheBufferedHighNibble() {
        val apu = isolatedApu(4)
        apu.write(0xFF30, 0xC3)
        apu.write(0xFF1A, 0x80)
        apu.write(0xFF1C, 0x20)
        apu.write(0xFF1D, 0xFC)
        apu.write(0xFF1E, 0x87)
        repeat(13) { apu.clock() }
        assertEquals(0.25, apu.monoOutput(), 1e-9)
        apu.clock()
        assertEquals(0.15, apu.monoOutput(), 1e-9)
        apu.write(0xFF1E, 0x87)
        assertEquals(-0.15, apu.monoOutput(), 1e-9)
        apu.write(0xFF1C, 0x40)
        assertEquals(0.05, apu.monoOutput(), 1e-9)
    }

    @Test fun waveAttenuationCanWaitForALowerNibbleWithinItsDeadline() {
        val apu = isolatedApu(4)
        apu.write(0xFF30, 0xC3)
        apu.write(0xFF31, 0x52)
        apu.write(0xFF1A, 0x80)
        apu.write(0xFF1C, 0x20)
        apu.write(0xFF1D, 0xFC)
        apu.write(0xFF1E, 0x87)
        repeat(14) { apu.clock() }
        assertEquals(0, apu.cyclesToQuietestWaveSample(15))
        assertEquals(16, apu.cyclesToQuietestWaveSample(16))
        assertEquals(20, apu.cyclesToQuietestWaveSample(20))
        assertEquals(24, apu.cyclesToQuietestWaveSample(24))
        repeat(16) { apu.clock() }
        val before = apu.monoOutput()
        apu.write(0xFF1C, 0x40)
        assertEquals(1.0 / 30, apu.monoOutput() - before, 1e-9)
    }

    @Test fun downwardKickSweepStopsBeforeTheFirstTickThatWouldUndershoot() {
        val sweepCycles = 150_995 // Approximately 36 ms, four CH1 sweep ticks.
        assertEquals(DmgChipKit.KickSweep(0x19, sweepCycles), DmgChipKit.kickSweep(1_518, 44, sweepCycles))
        assertEquals(DmgChipKit.KickSweep(0x1A, 122_879), DmgChipKit.kickSweep(1_700, 700, sweepCycles))
        assertNull(DmgChipKit.kickSweep(2_046, 2_037, sweepCycles))
        assertNull(DmgChipKit.kickSweep(1_700, 700, 24_576))
    }

    @Test fun pulseLengthExpiresAtTheDividerAndLeavesItsDacConnected() {
        val apu = isolatedApu(2)
        apu.write(0xFF16, 0xFF)
        apu.write(0xFF17, 0xF0)
        apu.write(0xFF18, 0x00)
        apu.write(0xFF19, 0xC7)
        assertEquals(0.25, apu.monoOutput(), 1e-9)
        repeat(1024) { apu.clock() }
        assertEquals(-0.25, apu.monoOutput(), 1e-9)
        repeat(8192 - 1024) { apu.clock() }
        assertEquals(0.25, apu.monoOutput(), 1e-9)
        apu.write(0xFF17, 0)
        assertEquals(0.0, apu.monoOutput(), 1e-9)
    }

    @Test fun volumeEnvelopeDropsARegisterStepAt64Hz() {
        val apu = isolatedApu(2)
        apu.write(0xFF16, 0x40)
        apu.write(0xFF17, 0xB1)
        apu.write(0xFF18, 0x00)
        apu.write(0xFF19, 0x87)
        repeat(DmgApu.CLOCK_HZ / 64 - 1) { apu.clock() }
        assertEquals(-7.0 / 60, apu.monoOutput(), 1e-9)
        apu.clock()
        assertEquals(-5.0 / 60, apu.monoOutput(), 1e-9)
    }

    @Test fun noiseDivisorsAndBothFeedbackWidthsAdvanceAtTheDmgClock() {
        val period = 128
        assertEquals(period, DmgApu.noisePeriod(0x14))
        assertEquals(period, DmgApu.noisePeriod(0x1C))
        for ((mode, width) in listOf(0 to 15, 8 to 7)) {
            val apu = isolatedApu(8)
            apu.write(0xFF21, 0xF0)
            apu.write(0xFF22, 0x14 or mode)
            apu.write(0xFF23, 0x80)
            // The first rising edge precedes the first feedback latch and shifts in zero.
            repeat(period * width + period / 2 - 1) { apu.clock() }
            assertEquals(0.25, apu.monoOutput(), 1e-9)
            apu.clock()
            assertEquals(-0.25, apu.monoOutput(), 1e-9)
            repeat(period * (width - 2)) { apu.clock() }
            assertEquals(-0.25, apu.monoOutput(), 1e-9)
            repeat(period) { apu.clock() }
            assertEquals(0.25, apu.monoOutput(), 1e-9)
        }
    }

    @Test fun noiseClockSwitchKeepsTheDividerPhaseAndTheLfsrHistory() {
        val apu = isolatedApu(8)
        apu.write(0xFF21, 0xF0)
        apu.write(0xFF22, 0x1C)
        apu.write(0xFF23, 0x80)
        repeat(944) { apu.clock() }
        assertFalse(apu.isNoisePulseHigh())
        apu.write(0xFF22, 0x2C)
        repeat(1151 - 944) { apu.clock() }
        assertFalse(apu.isNoisePulseHigh())
        apu.clock()
        assertTrue(apu.isNoisePulseHigh())
    }

    @Test fun metallicHatRepeatsAfter127ShiftsAtTheSameClockAsTheWideHat() {
        val patch = checkNotNull(kit(emptySet())[4].chipPatch).copy(decayMs = 70f, lfsrRateHz = 32_768f)
        fun repeatCorrelation(pcm: ShortArray): Double {
            val window = 288 until 648
            val lag = 186 // 127 shifts at 32,768 Hz, measured at 48 kHz.
            val leftMean = window.map { pcm[it].toInt() }.average()
            val rightMean = window.map { pcm[it + lag].toInt() }.average()
            val leftEnergy = window.sumOf {
                val value = pcm[it] - leftMean
                value * value
            }
            val rightEnergy = window.sumOf {
                val value = pcm[it + lag] - rightMean
                value * value
            }
            val cross = window.sumOf { (pcm[it] - leftMean) * (pcm[it + lag] - rightMean) }
            return cross / sqrt(leftEnergy * rightEnergy)
        }
        val short = repeatCorrelation(ChipDrumSynth.render(patch.copy(waveform = ChipWaveform.LFSR_7BIT)))
        val wide = repeatCorrelation(ChipDrumSynth.render(patch.copy(waveform = ChipWaveform.LFSR_15BIT)))
        assertTrue("7-bit correlation $short", short > 0.9)
        assertTrue("15-bit correlation $wide", wide < 0.5)
    }

    @Test fun noiseClockControlsTrackHardwareRatesIndependentlyOfTonalPitch() {
        val kit = kit(emptySet())
        fun tweak(pad: KitPad, pitch: Float = 0f, tone: Float = 1f) =
            PadTweakEngine.applyPadTweak(pad, pitch, 1f, tone, 0f, 0f, 0f, null, null) {}

        val hat = kit[5]
        val fasterHat = tweak(hat, pitch = 1f)
        val hatPatch = checkNotNull(hat.chipPatch)
        val fasterHatPatch = checkNotNull(fasterHat.chipPatch)
        assertEquals(hatPatch.baseHz, fasterHatPatch.baseHz, 0f)
        assertEquals(DmgChipKit.stepNoiseClock(hatPatch.lfsrRateHz, 1), fasterHatPatch.lfsrRateHz, 0f)
        assertNotEquals(hat.tweakDisplayValues().pit, fasterHat.tweakDisplayValues().pit)
        assertEquals(hatPatch.lfsrRateHz, checkNotNull(tweak(fasterHat, pitch = -1f).chipPatch).lfsrRateHz, 0f)

        val snare = kit[2]
        val snarePatch = checkNotNull(snare.chipPatch)
        val brighter = tweak(snare, tone = 1.25f)
        val brighterPatch = checkNotNull(brighter.chipPatch)
        assertEquals(snarePatch.baseHz, brighterPatch.baseHz, 0f)
        assertTrue(brighterPatch.lfsrRateHz > snarePatch.lfsrRateHz)
        assertNotEquals(snare.tweakDisplayValues().ton, brighter.tweakDisplayValues().ton)
        val pitched = checkNotNull(tweak(snare, pitch = 1f).chipPatch)
        assertTrue(pitched.baseHz > snarePatch.baseHz)
        assertEquals(snarePatch.lfsrRateHz, pitched.lfsrRateHz, 0f)
    }

    @Test fun lowestNoiseClockPlaysEvenAtTheShortestDecay() {
        val kit = kit(emptySet())
        val hat = checkNotNull(kit[5].chipPatch).copy(decayMs = 20f, lfsrRateHz = 300f).validated()
        assertEquals(1_024f, hat.lfsrRateHz, 0f)
        assertTrue(ChipDrumSynth.render(hat).any { abs(it.toInt()) > 400 })
        val clap = checkNotNull(kit[3].chipPatch).copy(decayMs = 20f, lfsrRateHz = 300f).validated()
        val pcm = ChipDrumSynth.render(clap)
        assertTrue(pcm.take(2 * 48).any { abs(it.toInt()) > 400 })
        assertTrue("The last burst must begin near 11 ms even at the lowest clock",
            (500 until 570).any { pcm[it - 1] - pcm[it] > 140 })
    }

    @Test fun allSixteenPadsRenderAndShareExactlyAndExportNativeWaveAudio() {
        val raw = kit()
        assertEquals((0..15).toList(), raw.map { it.padIndex })
        assertEquals(listOf(4, 5, 6), raw.filter { it.muteGroup == 1 }.map { it.padIndex })
        assertEquals(16, raw.map { it.pcm.contentHashCode() }.toSet().size)
        for (pad in raw) {
            val pcm = pad.pcm
            assertTrue(pad.chipPatch?.dmgApu == true)
            assertEquals(pad.name, 0, pcm.first().toInt())
            assertEquals(pad.name, 0, pcm.last().toInt())
            assertTrue(pad.name, pcm.maxOf { abs(it.toInt()) } in 400..32000)
        }

        val config = KitShapingConfig(KitDynamicsMode.HARD_127, TailLimitMode.FULL, 0x1989)
        val playable = KitShaper.shapeKit(raw, config.dynamics, config.tailLimit, config.seed)
        val slots = playable.map { PadSlotUi(it.padIndex, it, isLocked = it.padIndex == 2) }
        val code = KitShareCodec.encodeSnapshot("CHP", ChipDrumGenre.GAMEBOY_DMG.name,
            36, MusicalScale.NATURAL_MINOR, 125, "1989", slots, config)
        val snapshot = checkNotNull(checkNotNull(KitShareCodec.decode(code)).padSnapshot)
        assertEquals(16, snapshot.size)
        assertTrue(snapshot[2].slot.isLocked)
        for ((reference, decoded) in playable.zip(snapshot)) {
            assertEquals(reference.chipPatch, decoded.slot.kitPad.chipPatch)
            val restored = KitShaper.recreatePad(decoded.slot.kitPad) {}
            assertArrayEquals(reference.pcm, restored.pcm)
            assertEquals(decoded.pcmChecksum, restored.pcm.contentHashCode())
        }

        val (pcm, channels) = KitShaper.resolvePadFloatForExport(
            playable[2], playable, config, exportStereo = false, sampleRate = 96000
        )
        assertEquals(1, channels)
        assertTrue(abs(pcm.size - 2 * playable[2].pcm.size) <= 1)
        assertTrue(pcm.all { it.isFinite() && abs(it) < 1f })
        assertTrue(pcm.any { abs(it) > 0.015f })
        val wav = Sp404UsbProtocol.floatPcmToWav(pcm, WavBitFormat.PCM_24BIT, 96000, channels)
        val header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(96000, header.getInt(24))
        assertEquals(24, header.getShort(34).toInt())
    }
}
