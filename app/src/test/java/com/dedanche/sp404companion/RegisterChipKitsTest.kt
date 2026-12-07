package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class RegisterChipKitsTest {
    private val scale = MusicalScale.NATURAL_MINOR

    @Test fun registerPatchRejectsMultipleEngines() {
        val base = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.NES_NTSC, 36, scale, Random(404), emptySet()
        ).first().chipPatch!!

        val vrc6 = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.NES_VRC6, 36, scale, Random(404), emptySet()
        ).first().chipPatch!!
        vrc6.validated()

        assertThrows(IllegalArgumentException::class.java) {
            base.copy(dmgApu = true).validated()
        }
        assertThrows(IllegalArgumentException::class.java) {
            base.copy(
                nesExpansionProfile = NesExpansionProfile.VRC6,
                dmgApu = true
            ).validated()
        }
        assertThrows(IllegalArgumentException::class.java) {
            base.copy(
                nesProgramVersion = 0,
                nesExpansionProfile = NesExpansionProfile.NONE,
                ay38910 = true,
                ay38910ProgramVersion = Ay38910Kit.VERSION,
                sid6581 = true
            ).validated()
        }
        val conflict = assertThrows(IllegalArgumentException::class.java) {
            ChipDrumPatch(DrumVoice.PERC, 440f, 120f, dmgApu = true, megaDrivePsg = true).validated()
        }
        assertEquals("Chip drum patch selects multiple register engines", conflict.message)
        assertThrows(IllegalArgumentException::class.java) {
            base.copy(
                pokeyProgramVersion = AtariPokeyKit.VERSION,
                pokeyXor = false
            ).validated()
        }
    }

    @Test fun roadmapProfilesGenerateDistinctRegisterAndStandaloneKits() {
        val profiles = mapOf(
            ChipDrumGenre.NES_VRC6 to NesExpansionProfile.VRC6,
            ChipDrumGenre.NES_VRC7 to NesExpansionProfile.VRC7,
            ChipDrumGenre.NES_MMC5 to NesExpansionProfile.MMC5,
            ChipDrumGenre.NES_N163 to NesExpansionProfile.NAMCO_163,
            ChipDrumGenre.NES_SUNSOFT_5B to NesExpansionProfile.SUNSOFT_5B
        )
        for ((genre, profile) in profiles) {
            val pads = ChipDrumSynth.generateRandomChipKit(genre, 36, scale, Random(404), emptySet())
            assertEquals(16, pads.size)
            assertTrue(pads.all { it.chipPatch?.nesExpansionProfile == profile })
            val program = NesChipKit.program(checkNotNull(pads.first().chipPatch), 127)
            assertEquals(profile, program.expansionProfile)
            assertTrue(program.writes.any { it.address >= 0x4800 })
        }

        val ay = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.AY_3_8910, 36, scale, Random(404), emptySet()
        )
        assertEquals(16, ay.size)
        assertTrue(ay.all {
            it.chipPatch?.ay38910 == true &&
                it.chipPatch?.ay38910ProgramVersion == Ay38910Kit.VERSION
        })

        val huc = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.HUC6280, 36, scale, Random(404), emptySet()
        )
        assertEquals(16, huc.size)
        assertTrue(huc.all {
            it.chipPatch?.huc6280 == true &&
                it.chipPatch?.huc6280ProgramVersion == Huc6280Kit.VERSION
        })

        assertThrows(IllegalArgumentException::class.java) {
            ay.first().chipPatch!!.copy(waveform = ChipWaveform.SID_RING_MOD).validated()
        }
        assertThrows(IllegalArgumentException::class.java) {
            huc.first().chipPatch!!.copy(waveform = ChipWaveform.SID_RING_MOD).validated()
        }
        assertThrows(IllegalArgumentException::class.java) {
            ay.first().chipPatch!!.copy(ay38910 = false, ay38910ProgramVersion = Ay38910Kit.VERSION).validated()
        }
        assertThrows(IllegalArgumentException::class.java) {
            huc.first().chipPatch!!.copy(huc6280 = false, huc6280ProgramVersion = Huc6280Kit.VERSION).validated()
        }
    }

    @Test fun ayAndHuC6280HaveIndependentVoiceBanksAndRenderEngines() {
        val activePads = (0..15).toSet()
        val ay = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.AY_3_8910, 36, scale, Random(8910), activePads
        )
        val huc = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.HUC6280, 36, scale, Random(8910), activePads
        )

        assertTrue(ay.all { it.chipPatch?.ay38910 == true && it.chipPatch?.huc6280 == false })
        assertTrue(huc.all { it.chipPatch?.huc6280 == true && it.chipPatch?.ay38910 == false })
        assertTrue(
            ay.zip(huc).count { (ayPad, hucPad) ->
                ayPad.chipPatch?.waveform != hucPad.chipPatch?.waveform
            } >= 8
        )
        assertTrue(
            ay.zip(huc).count { (ayPad, hucPad) ->
                !ayPad.pcm.contentEquals(hucPad.pcm)
            } >= 8
        )
    }

    private val families = setOf(
        ChipDrumGenre.GAMEBOY_DMG, ChipDrumGenre.NES_NTSC,
        ChipDrumGenre.MEGA_DRIVE_PSG, ChipDrumGenre.SID_6581_PAL, ChipDrumGenre.ATARI_POKEY_NTSC,
        ChipDrumGenre.NES_VRC6, ChipDrumGenre.NES_VRC7, ChipDrumGenre.NES_MMC5,
        ChipDrumGenre.NES_N163, ChipDrumGenre.NES_SUNSOFT_5B,
        ChipDrumGenre.AY_3_8910, ChipDrumGenre.HUC6280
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
                        ChipDrumGenre.NES_VRC6 ->
                            patch.nesExpansionProfile == NesExpansionProfile.VRC6 && NesVrc6Kit.supports(patch.waveform)
                        ChipDrumGenre.NES_VRC7 ->
                            patch.nesExpansionProfile == NesExpansionProfile.VRC7 && NesVrc7Kit.supports(patch.waveform)
                        ChipDrumGenre.NES_MMC5 ->
                            patch.nesExpansionProfile == NesExpansionProfile.MMC5 && NesMmc5Kit.supports(patch.waveform)
                        ChipDrumGenre.NES_N163 ->
                            patch.nesExpansionProfile == NesExpansionProfile.NAMCO_163 && Namco163Kit.supports(patch.waveform)
                        ChipDrumGenre.NES_SUNSOFT_5B ->
                            patch.nesExpansionProfile == NesExpansionProfile.SUNSOFT_5B && Sunsoft5bKit.supports(patch.waveform)
                        ChipDrumGenre.AY_3_8910 ->
                            patch.ay38910 && patch.ay38910ProgramVersion == Ay38910Kit.VERSION && Ay38910Kit.supports(patch.waveform)
                        ChipDrumGenre.HUC6280 ->
                            patch.huc6280 && patch.huc6280ProgramVersion == Huc6280Kit.VERSION && Huc6280Kit.supports(patch.waveform)
                        else -> false
                    })
                    assertNotEquals(patch.copy(seed = 0), after.chipPatch?.copy(seed = 0))
                }
            }
        }
    }

    @Test fun lofiTapeKickAppliesItsNegativeScaleOffset() {
        val pads = ChipDrumSynth.generateRandomChipKit(
            ChipDrumGenre.NES_LOFI_TAPE, 36, scale, Random(2026), emptySet()
        )
        val expectedHz = (440.0 * StrictMath.pow(2.0, (34 - 69) / 12.0)).toFloat()
        assertEquals(expectedHz, checkNotNull(pads[0].chipPatch).baseHz, 0.001f)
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
