package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class RegisterChipKitsTest {
    private val scale = MusicalScale.NATURAL_MINOR
    private val families = setOf(
        ChipDrumGenre.GAMEBOY_DMG, ChipDrumGenre.NES_NTSC,
        ChipDrumGenre.MEGA_DRIVE_PSG, ChipDrumGenre.SID_6581_PAL, ChipDrumGenre.ATARI_POKEY_NTSC
    )

    @Test fun eachChipOffersItsStylesAndRerollsReproduceTheSelectedStyle() {
        val byFamily = ChipDrumGenre.entries.filter { it.registerFamily != null }.groupBy { it.registerFamily }
        assertEquals(families, byFamily.keys)
        for ((family, genres) in byFamily) {
            assertEquals(RegisterChipStyle.entries.toSet(), genres.map { it.registerStyle }.toSet())
            for (genre in genres) {
                fun generate(seed: Int, activePads: Set<Int> = emptySet()) =
                    ChipDrumSynth.generateRandomChipKit(genre, 36, scale, Random(seed), activePads)

                val first = generate(2026)
                val repeated = generate(2026)
                val rerolled = generate(404, setOf(11))
                assertEquals((0..15).toList(), first.map { it.padIndex })
                assertEquals(listOf(4, 5, 6), first.filter { it.muteGroup == 1 }.map { it.padIndex })
                assertEquals(first.map { it.name }, rerolled.map { it.name })
                assertEquals(first.map { it.chipPatch }, repeated.map { it.chipPatch })
                assertEquals(first.map { it.chipPatch?.voice }, rerolled.map { it.chipPatch?.voice })
                assertEquals(listOf(11), rerolled.filter { it.pcm.isNotEmpty() }.map { it.padIndex })
                assertTrue(rerolled[11].pcm.any { it.toInt() != 0 })
                for ((before, after) in first.zip(rerolled)) {
                    val patch = checkNotNull(before.chipPatch)
                    assertTrue(genre.name, when (family) {
                        ChipDrumGenre.GAMEBOY_DMG -> patch.dmgApu && DmgChipKit.supports(patch.waveform)
                        ChipDrumGenre.NES_NTSC -> patch.nesProgramVersion != 0 && NesChipKit.supports(patch.waveform)
                        ChipDrumGenre.MEGA_DRIVE_PSG -> patch.megaDrivePsg && MegaDrivePsgKit.supports(patch.waveform)
                        ChipDrumGenre.SID_6581_PAL -> patch.sid6581 && Sid6581Kit.supports(patch.waveform)
                        ChipDrumGenre.ATARI_POKEY_NTSC ->
                            patch.pokeyProgramVersion == AtariPokeyKit.VERSION && AtariPokeyKit.supports(patch.waveform)
                        else -> false
                    })
                    assertNotEquals(patch.copy(seed = 0), after.chipPatch?.copy(seed = 0))
                }
            }
        }
    }

    @Test fun aStyledKitPreservesItsGenreAndExactPadSnapshots() {
        val genre = ChipDrumGenre.SID_BOOM_BAP
        val seed = 0x6581
        val raw = ChipDrumSynth.generateRandomChipKit(genre, 36, scale, Random(seed), emptySet())
        val config = KitShapingConfig(seed = seed)
        val shaped = KitShaper.shapeKit(raw, config.dynamics, config.tailLimit, seed, config.masterColor)
        val slots = shaped.map { PadSlotUi(it.padIndex, it, isLocked = it.padIndex == 11) }
        val code = KitShareCodec.encodeSnapshot("CHP", genre.name, 36, scale, genre.suggestedBpm(), "6581", slots, config)
        val decoded = checkNotNull(KitShareCodec.decode(code))
        assertEquals(genre.name, decoded.genreName)
        assertEquals(90, decoded.bpm)
        val snapshot = checkNotNull(decoded.padSnapshot)
        assertEquals(listOf(11), snapshot.filter { it.slot.isLocked }.map { it.slot.index })
        assertEquals(shaped.map { it.chipPatch }, snapshot.map { it.slot.kitPad.chipPatch })
        assertArrayEquals(shaped[11].pcm, KitShaper.recreatePad(snapshot[11].slot.kitPad) {}.pcm)
    }
}
