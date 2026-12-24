package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.VintageMachineGroup
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.PadTweakEngine
import com.dedanche.sp404companion.ui.viewmodel.telemetrySummary
import com.dedanche.sp404companion.ui.viewmodel.tweakDisplayValues
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VintageRolandKitsTest {
    @Test
    fun everyOldVoiceHasSixIndependentNeutralControls() {
        val machineBases = VintageDrumSynth.factoryBanks
            .mapNotNull { it.machineGroup }
            .distinct()
        assertEquals(11, machineBases.size)
        val renderedMachines = mutableSetOf<VintageMachineGroup>()

        for (genre in VintageDrumSynth.factoryBanks) {
            val (_, pads) = VintageDrumSynth.generateRandomKit(
                genre,
                Random(1985),
                activePadIndices = emptySet()
            )
            for (pad in pads) {
                val original = requireNotNull(pad.vintageDrumPatch)
                assertEquals(0f, original.pitchSemitones, 0f)
                assertEquals(1f, original.decayScale, 0f)
                assertEquals(1f, original.toneScale, 0f)
                assertEquals(0f, original.drive, 0f)
                assertEquals(0f, original.transientPunch, 0f)
                assertEquals(0f, original.resonance, 0f)
                assertEquals(1f, original.level, 0f)
                assertEquals(1f, original.copy(level = 0.25f).validated().level, 0f)

                val tweakedPad = PadTweakEngine.applyPadTweak(
                    pad, 1f, 0.8f, 1.25f, 0.1f, 0.1f, 0.1f, null, null
                ) {}
                val tweaked = requireNotNull(tweakedPad.vintageDrumPatch)
                assertEquals(1f, tweaked.pitchSemitones, 0f)
                assertEquals(0.8f, tweaked.decayScale, 0.001f)
                assertEquals(1.25f, tweaked.toneScale, 0.001f)
                assertEquals(0.1f, tweaked.drive, 0.001f)
                assertEquals(0.1f, tweaked.transientPunch, 0.001f)
                assertEquals(0.1f, tweaked.resonance, 0.001f)
                assertEquals(1f, tweaked.level, 0f)
                assertEquals(
                    listOf("+1st", "80%", "125%", "10%", "+10%", "+0.1"),
                    with(tweakedPad.tweakDisplayValues()) { listOf(pit, dec, ton, drv, pnc, res) }
                )

                if (renderedMachines.add(requireNotNull(genre.machineGroup))) {
                    val originalAudio = VintageDrumSynth.renderFloat(original)
                    assertArrayEquals(
                        originalAudio,
                        VintageDrumSynth.renderFloat(original.copy().validated()),
                        0f
                    )
                    assertFalse(VintageDrumSynth.renderFloat(tweaked).contentEquals(originalAudio))
                }
            }
        }
        assertEquals(machineBases.toSet(), renderedMachines)
    }

    @Test
    fun oldSelectionAndWildcardUseOnlySynthesizers() {
        val synthBanks = VintageDrumSynth.factoryBanks
        assertEquals(11, synthBanks.map { it.machineGroup }.distinct().size)
        assertTrue(synthBanks.all { it.machineGroup?.name?.endsWith("_SYNTH") == true })
        val random = Random(505)
        repeat(64) {
            assertTrue(VintageDrumSynth.resolveGenre(VintageDrumGenre.ANY, random) in synthBanks)
        }
    }

    @Test
    fun everyOldMachineExposesOnlyItsFactoryBanks() {
        val machines = VintageDrumSynth.factoryBanks.mapNotNull { it.machineGroup }.distinct()
        assertEquals(11, machines.size)
        for (machine in machines) {
            val menu = VintageDrumSynth.menuBanksFor(machine)
            val factory = menu.filter { !it.isModern }
            val curated = menu.filter { it.isModern }
            assertTrue("Expected factory bank(s) for $machine", factory.isNotEmpty())
            assertTrue("Unexpected styles for $machine", curated.isEmpty())
            assertEquals(factory, menu)
            for (genre in menu) {
                val (resolved, pads) = VintageDrumSynth.generateRandomKit(
                    genre, Random(1985), activePadIndices = emptySet()
                )
                assertEquals(genre, resolved)
                assertEquals(16, pads.size)
            }
        }
    }

}
