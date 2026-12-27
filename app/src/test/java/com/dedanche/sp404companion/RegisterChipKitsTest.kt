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
        ChipDrumGenre.AY_3_8910, ChipDrumGenre.HUC6280,
        ChipDrumGenre.SID_8580_PAL, ChipDrumGenre.SAA1099, ChipDrumGenre.AMIGA_PAULA
    )

    @Test fun eachChipOffersItsStylesAndRerollsReproduceTheSelectedStyle() {
        val byFamily = ChipDrumGenre.entries.filter { it.registerFamily != null }.groupBy { it.registerFamily }
        assertEquals(families, byFamily.keys)
        val usedStyles = mutableSetOf<RegisterChipStyle>()
        for ((family, genres) in byFamily) {
            val styles = genres.mapNotNull { it.registerStyle }
            assertEquals("Duplicate styles in $family", styles.size, styles.toSet().size)
            assertTrue("Missing ORIGINAL in $family", RegisterChipStyle.ORIGINAL in styles)
            assertTrue("Missing DANCEHALL in $family", RegisterChipStyle.DANCEHALL in styles)
            assertTrue("Missing TRAP in $family", RegisterChipStyle.TRAP in styles)
            assertTrue("Missing BRAZIL_PHONK in $family", RegisterChipStyle.BRAZIL_PHONK in styles)
            assertEquals("Expected 8 curated styles in $family, got ${styles.size}", 8, styles.size)
            usedStyles += styles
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
                        ChipDrumGenre.SID_8580_PAL ->
                            patch.sid8580 && patch.sid8580ProgramVersion == Sid8580Kit.VERSION && Sid8580Kit.supports(patch.waveform)
                        ChipDrumGenre.SAA1099 ->
                            patch.saa1099 && patch.saa1099ProgramVersion == Saa1099Kit.VERSION && Saa1099Kit.supports(patch.waveform)
                        ChipDrumGenre.AMIGA_PAULA ->
                            patch.amigaPaula && patch.amigaPaulaProgramVersion == AmigaPaulaKit.VERSION && AmigaPaulaKit.supports(patch.waveform)
                        else -> false
                    })
                    assertNotEquals(patch.copy(seed = 0), after.chipPatch?.copy(seed = 0))
                }
            }
        }
        assertEquals(RegisterChipStyle.entries.toSet(), usedStyles)
    }

    @Test fun ayLfsrModesHucLowNoiseClocksAndNesExpansionsAreDistinct() {
        val ayBase = ChipDrumPatch(
            voice = DrumVoice.CLOSED_HAT, baseHz = 440f, decayMs = 120f,
            lfsrRateHz = 18000f, seed = 8910, ay38910 = true, ay38910ProgramVersion = Ay38910Kit.VERSION
        ).validated()
        assertFalse(
            Ay38910Kit.render(ayBase.copy(waveform = ChipWaveform.LFSR_7BIT), 127) {}
                .contentEquals(Ay38910Kit.render(ayBase.copy(waveform = ChipWaveform.LFSR_15BIT), 127) {})
        )

        val hucBase = ChipDrumPatch(
            voice = DrumVoice.SHAKER, baseHz = 440f, decayMs = 120f, waveform = ChipWaveform.LFSR_15BIT,
            seed = 6280, huc6280 = true, huc6280ProgramVersion = Huc6280Kit.VERSION
        ).validated()
        assertFalse(
            Huc6280Kit.render(hucBase.copy(lfsrRateHz = 2500f), 127) {}
                .contentEquals(Huc6280Kit.render(hucBase.copy(lfsrRateHz = 5000f), 127) {})
        )

        val expGenres = listOf(
            ChipDrumGenre.NES_VRC6, ChipDrumGenre.NES_VRC7, ChipDrumGenre.NES_MMC5,
            ChipDrumGenre.NES_N163, ChipDrumGenre.NES_SUNSOFT_5B
        )
        val hashes = expGenres.map { g ->
            ChipDrumSynth.generateRandomChipKit(g, 36, scale, Random(404), setOf(0))[0].pcm.contentHashCode()
        }.toSet()
        assertEquals("Expected all 5 NES expansions to render distinct kick PCM", 5, hashes.size)
    }

    @Test fun sid8580Saa1099AndAmigaPaulaAreDistinctAndSupportArpKnob() {
        for (g in ChipDrumGenre.entries) {
            val bpm = g.suggestedBpm()
            assertTrue("Out-of-range BPM for $g: $bpm", bpm in 60..200)
        }
        assertEquals(ChipDrumGenre.SID_6581_PAL, ChipDrumSynth.parseGenreOrNull("SID_LOFI_DUST"))
        assertEquals(ChipDrumGenre.GAMEBOY_DMG, ChipDrumSynth.parseGenreOrNull("DMG_LOFI_TAPE"))
        assertEquals(ChipDrumGenre.NES_VRC6, ChipDrumSynth.parseGenreOrNull("VRC6_ARCADE"))
        assertNull(ChipDrumSynth.parseGenreOrNull("TOTALLY_INVALID_GENRE"))

        val newChips = listOf(ChipDrumGenre.SID_8580_PAL, ChipDrumGenre.SAA1099, ChipDrumGenre.AMIGA_PAULA)
        val kickHashes = newChips.map { g ->
            val kit = ChipDrumSynth.generateRandomChipKit(g, 36, scale, Random(2026), setOf(0))
            val pcm = kit[0].pcm
            assertTrue(pcm.any { it.toInt() != 0 })
            val meanDc = kotlin.math.abs(pcm.sumOf { it.toLong() }.toDouble() / pcm.size) / 32768.0
            assertTrue("Excess DC offset on $g kick: $meanDc", meanDc < 0.03)
            // Verify non-DC oscillation (peak-to-peak spread)
            val minS = pcm.minOrNull()?.toInt() ?: 0
            val maxS = pcm.maxOrNull()?.toInt() ?: 0
            assertTrue("Expected oscillating waveform on $g kick", maxS - minS > 2000)
            pcm.contentHashCode()
        }.toSet()
        assertEquals("Expected SID 8580, SAA1099 and Amiga Paula to render distinct kicks", 3, kickHashes.size)

        val sidBell = ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.SID_8580_PAL, 36, scale, Random(8580), emptySet())[11]
        assertTrue("Expected CUT/RES knobs on SID 8580", SynthKnobBank.knobsForPad(sidBell).map { it.id }.containsAll(listOf("tone", "chp.res")))

        val sidPulse125 = checkNotNull(sidBell.chipPatch).copy(waveform = ChipWaveform.PULSE_12_5, baseHz = 110f, decayMs = 200f)
        val p125Pcm = ChipDrumSynth.render(sidPulse125, 127) {}
        val p125Mean = p125Pcm.sumOf { it.toLong() }.toDouble() / p125Pcm.size
        val p125Var = p125Pcm.sumOf { val d = it - p125Mean; d * d } / p125Pcm.size
        assertTrue("Expected SID 8580 PULSE_12_5 to oscillate instead of constant DC", kotlin.math.sqrt(p125Var) > 1000.0)

        val saaBell = ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.SAA1099, 36, scale, Random(1099), emptySet())[11]
        val arpSpec = SynthKnobBank.knobsForPad(saaBell).firstOrNull { it.id == "chp.arp" }
        assertNotNull("Expected chp.arp knob on SAA1099 bell", arpSpec)
        val withArp = SynthKnobBank.applyNormalized(saaBell, arpSpec!!.id, 0.25f) // 5TH [0, 7, 12]
        val pcmFlat = ChipDrumSynth.render(checkNotNull(saaBell.chipPatch), 127) {}
        val pcmArp = ChipDrumSynth.render(checkNotNull(withArp.chipPatch), 127) {}
        assertFalse("Expected chp.arp to audibly alter rendered PCM", pcmFlat.contentEquals(pcmArp))

        for (g in listOf(ChipDrumGenre.SID_8580_PAL, ChipDrumGenre.SAA1099, ChipDrumGenre.AMIGA_PAULA, ChipDrumGenre.AY_3_8910, ChipDrumGenre.HUC6280)) {
            val kit = ChipDrumSynth.generateRandomChipKit(g, 36, scale, Random(42), emptySet())
            for (pad in kit) {
                val knobs = SynthKnobBank.knobsForPad(pad)
                assertTrue("Knob count out of 5..8 range for $g ${pad.name}: ${knobs.size}", knobs.size in 5..8)
            }
        }
    }

    @Test fun legacyRegisterChipsRenderArpSemitonesDistinctly() {
        val arpChips = listOf(
            ChipDrumGenre.SID_6581_PAL,
            ChipDrumGenre.NES_NTSC,
            ChipDrumGenre.GAMEBOY_DMG,
            ChipDrumGenre.MEGA_DRIVE_PSG
        )
        for (genre in arpChips) {
            val bell = ChipDrumSynth.generateRandomChipKit(genre, 36, scale, Random(404), emptySet())[11]
            val basePatch = checkNotNull(bell.chipPatch)
            assertFalse("Expected tonal patch for $genre pad 11", basePatch.waveform.isNoiseOnly)
            val flatPcm = ChipDrumSynth.render(basePatch.copy(arpSemitones = intArrayOf(0)), 127) {}
            val arpPcm = ChipDrumSynth.render(basePatch.copy(arpSemitones = intArrayOf(0, 7, 12)), 127) {}
            assertTrue("Expected non-silent arp PCM for $genre", arpPcm.any { it.toInt() != 0 })
            assertFalse("Expected arpSemitones to audibly alter PCM on $genre", flatPcm.contentEquals(arpPcm))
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
