package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.PadPatchStorage
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.random.Random

class VaRhythmKitsTest {
    private val titles = listOf(KitFlavor.TR808_CLASSIC, KitFlavor.TR909_CLASSIC)

    @Test fun machineMenusCoverAllStylesExceptStandaloneCaribbeanKits() {
        val legacy = KitFlavor.entries.filter { it != KitFlavor.RANDOM && it.rhythmModel == VaRhythmModel.VA }
        val variants = KitFlavor.entries.filter { it.baseStyle != null }
        val standalone = setOf(KitFlavor.BELE, KitFlavor.GWO_KA)
        assertEquals(legacy.toSet() - standalone, variants.mapNotNull { it.baseStyle }.toSet())
        assertEquals(35, variants.size)

        for (variant in variants) {
            assertEquals(variant.baseStyle?.suggestedBpm(), variant.suggestedBpm())
            val pads = KitGenerator.generateRandomKit(variant, random = Random(123), activePadIndices = emptySet())
            assertEquals((0..15).toList(), pads.map { it.padIndex })
            assertTrue(pads.all { it.drumPatch?.rhythmModel == variant.rhythmModel && it.pcm.isEmpty() })
        }
        val wildcard = Random(404)
        val resolved = (1..30).map { KitGenerator.resolveFlavor(KitFlavor.RANDOM, wildcard) }
        assertTrue(resolved.all { it.rhythmModel == VaRhythmModel.TR808 || it.rhythmModel == VaRhythmModel.TR909 })
        assertTrue(resolved.any { it.rhythmModel == VaRhythmModel.TR808 })
        assertTrue(resolved.any { it.rhythmModel == VaRhythmModel.TR909 })
        assertFalse(KitFlavor.TR808_FACTORY in resolved)
        assertFalse(KitFlavor.TR808_SHORT in resolved)
        assertFalse(KitFlavor.TR909_FACTORY in resolved)
    }

    @Test fun machinePatchesRenderAllVoicesAndKeepTheirIdentity() {
        for (flavor in titles) {
            val kit = KitGenerator.generateRandomKit(flavor, random = Random(808909))
            val unrendered = KitGenerator.generateRandomKit(flavor, random = Random(808909), activePadIndices = emptySet())
            val reroll = KitGenerator.generateRandomKit(flavor, random = Random(909808), activePadIndices = emptySet())
            assertEquals(16, kit.size)
            assertEquals(kit.map { it.drumPatch }, unrendered.map { it.drumPatch })
            assertNotEquals(unrendered.map { it.drumPatch }, reroll.map { it.drumPatch })
            assertEquals(ChokeGroups.HATS, kit[4].muteGroup)
            assertEquals(ChokeGroups.HATS, kit[6].muteGroup)
            assertTrue("Open hat must ring longer", kit[6].pcm.size > kit[4].pcm.size)
            when (flavor) {
                KitFlavor.TR808_CLASSIC -> {
                    assertTrue("808 clave lost its upper resonance", highBandEnergyShare(kit[13].pcm, 1500.0) > 0.48)
                    assertTrue("808 rim should decay before the cowbell", energyTimeMs(kit[7].pcm) < energyTimeMs(kit[11].pcm))
                }
                KitFlavor.TR909_CLASSIC -> {
                    assertTrue("909 ride lost its upper modes", highBandEnergyShare(kit[11].pcm, 5500.0) > 0.35)
                    val kickTimes = listOf(kit[0], kit[2], kit[1]).map { energyTimeMs(it.pcm) }
                    assertTrue("909 kick decay settings should remain ordered", kickTimes.zipWithNext().all { (long, short) -> long > short })
                    assertTrue("909 main kick decay outside calibration range", kickTimes[1] in 53.0..104.0)
                }
                else -> error("Unexpected machine kit")
            }
            for (pad in kit) {
                val tag = "${flavor.name} ${pad.name}"
                assertTrue("$tag inaudible", pad.pcm.maxOf { abs(it.toInt()) } > 400)
                assertEquals("$tag start", 0, pad.pcm.first().toInt())
                assertTrue("$tag release", abs(pad.pcm.last().toInt()) < 32)
                assertEquals(flavor.rhythmModel, pad.drumPatch?.rhythmModel)
                assertNull(pad.sub808Patch)
                val restored = PadPatchStorage.restore(KitPad(pad.padIndex, pad.name, pad.pcm), PadPatchStorage.encode(pad).orEmpty())
                assertEquals(pad.drumPatch, restored.drumPatch)
            }
            val shaped = KitShaper.shapeKit(unrendered, KitDynamicsMode.HARD_127, TailLimitMode.FULL, 808909,
                activePadIndices = setOf(2, 4, 15))
            assertTrue(shaped.filter { it.padIndex in setOf(2, 4, 15) }.all { it.renderRecipe != null && it.pcm.isNotEmpty() })
        }
    }

    private fun energyTimeMs(pcm: ShortArray, fraction: Double = 0.9): Double {
        val targetEnergy = pcm.sumOf { it.toLong() * it } * fraction
        var energy = 0L
        for ((i, sample) in pcm.withIndex()) {
            energy += sample.toLong() * sample
            if (energy >= targetEnergy) return i * 1000.0 / DrumSynth.SAMPLE_RATE
        }
        error("No energy in render")
    }

    private fun highBandEnergyShare(pcm: ShortArray, cutoff: Double): Double {
        val filter = BiquadFilter(cutoff, DrumSynth.SAMPLE_RATE, highPass = true)
        var total = 0.0
        var high = 0.0
        for (sample in pcm) {
            val x = sample / 32768.0
            val y = filter.process(x)
            total += x * x
            high += y * y
        }
        return high / total
    }

    private fun tonePower(pcm: ShortArray, frequency: Double): Double {
        val frames = minOf(pcm.size, DrumSynth.SAMPLE_RATE / 20)
        val step = 2.0 * PI * frequency / DrumSynth.SAMPLE_RATE
        var cosine = 0.0
        var sine = 0.0
        for (frame in 0 until frames) {
            val window = 0.5 - 0.5 * cos(2 * PI * frame / (frames - 1))
            cosine += pcm[frame] * window * cos(step * frame)
            sine += pcm[frame] * window * sin(step * frame)
        }
        return cosine * cosine + sine * sine
    }

    @Test fun tr808FactoryPresetHasFixedTuningAndRestoresItsCalibratedAudio() {
        val flavor = KitFlavor.TR808_FACTORY
        val reference = KitGenerator.generateRandomKit(flavor, random = Random(808), activePadIndices = emptySet())
        val anotherRoll = KitGenerator.generateRandomKit(
            flavor, rootNote = 48, scale = MusicalScale.CHROMATIC, random = Random(123), activePadIndices = emptySet()
        )
        assertEquals(16, reference.size)
        assertEquals(reference, anotherRoll)
        assertEquals(ChokeGroups.HATS, reference[4].muteGroup)
        assertEquals(ChokeGroups.HATS, reference[6].muteGroup)
        assertTrue(reference.all { it.drumPatch?.calibratedTr808 == true })
        assertTrue(reference.all { it.drumPatch?.refinedTr808Transients == true })
        val tunedPads = listOf(0 to 185f, 1 to 280f, 9 to 90f, 10 to 185f, 12 to 400f, 14 to 135f)
        for ((index, frequency) in tunedPads) assertEquals(frequency, reference[index].drumPatch!!.pitchHz, 0f)

        val raw = KitGenerator.generateRandomKit(flavor, random = Random(8))
        assertTrue(raw.all { pad -> pad.pcm.maxOf { abs(it.toInt()) } > 400 })
        val decayWindows = listOf(
            2 to 200.0..305.0, 3 to 17.0..50.0, 4 to 15.0..36.0, 6 to 180.0..285.0,
            8 to 35.0..80.0, 11 to 29.0..75.0, 13 to 6.0..21.0, 15 to 295.0..355.0
        )
        for ((index, range) in decayWindows) {
            val ms = energyTimeMs(raw[index].pcm)
            assertTrue("${raw[index].name} energy decay ${ms}ms outside $range", ms in range)
        }
        assertTrue(energyTimeMs(raw[6].pcm, 0.5) in 75.0..106.0)
        assertTrue(energyTimeMs(raw[8].pcm, 0.5) in 28.0..42.0)
        assertTrue(energyTimeMs(raw[15].pcm, 0.5) in 30.0..70.0)
        val maracas = raw[5].pcm
        assertTrue(energyTimeMs(maracas, 0.5) in 13.0..21.0)
        assertTrue(energyTimeMs(maracas) in 17.0..28.0)
        assertTrue(energyTimeMs(raw[7].pcm) in 4.0..9.0)
        val cymbalAttackFrames = 18 * DrumSynth.SAMPLE_RATE / 1000
        val oldCymbal = DrumSynth.render(requireNotNull(raw[15].drumPatch).copy(refinedTr808Transients = false))
        assertTrue(
            highBandEnergyShare(raw[15].pcm.copyOf(cymbalAttackFrames), 10000.0) >
                highBandEnergyShare(oldCymbal.copyOf(cymbalAttackFrames), 10000.0)
        )
        val cowbell = raw[11].pcm
        val lowToHighDb = 10.0 * log10(tonePower(cowbell, 540.0) / tonePower(cowbell, 800.0))
        assertTrue("Cowbell partial balance ${lowToHighDb}dB", lowToHighDb in -22.0..-11.0)

        val config = KitShapingConfig(seed = 808)
        val shaped = KitShaper.shapeKit(reference, config.dynamics, config.tailLimit, config.seed, config.masterColor)
        val code = KitShareCodec.encodeSnapshot(
            "VA", flavor.name, 36, MusicalScale.NATURAL_MINOR, flavor.suggestedBpm(), "0328",
            shaped.map { PadSlotUi(it.padIndex, it) }, config
        )
        val restored = requireNotNull(KitShareCodec.decode(code)?.padSnapshot)
        for (index in listOf(0, 3, 5, 7, 11, 15)) {
            val pad = restored[index].slot.kitPad
            assertEquals(shaped[index].drumPatch, pad.drumPatch)
            assertArrayEquals(shaped[index].pcm, KitShaper.recreatePad(pad) {}.pcm)
        }

        val legacyPatch = DrumPatch.default(DrumVoice.SNARE).copy(rhythmModel = VaRhythmModel.TR808)
        val legacyPad = KitPad(3, "Legacy snare", ShortArray(0), drumPatch = legacyPatch)
        val legacyJson = JSONObject(requireNotNull(PadPatchStorage.encode(legacyPad)))
        legacyJson.getJSONObject("data").getJSONObject("drumPatch").remove("calibratedTr808")
        legacyJson.getJSONObject("data").getJSONObject("drumPatch").remove("refinedTr808Transients")
        val restoredLegacy = PadPatchStorage.restore(legacyPad.copy(drumPatch = null), legacyJson.toString())
        assertEquals(legacyPatch, restoredLegacy.drumPatch)
    }

    @Test fun tr808ShortPresetKeepsTheFactoryLayoutAndFourFixedAlternatives() {
        fun roll(flavor: KitFlavor, seed: Int) =
            KitGenerator.generateRandomKit(flavor, random = Random(seed), activePadIndices = emptySet())
        val factory = roll(KitFlavor.TR808_FACTORY, 1)
        val short = roll(KitFlavor.TR808_SHORT, 2)
        assertEquals(16, short.size)
        assertEquals(short, roll(KitFlavor.TR808_SHORT, 3))
        val changed = mapOf(2 to (59f to 20f), 7 to (481f to 16f), 11 to (578f to 74f), 13 to (870f to 8f))
        for ((original, alternative) in factory.zip(short)) {
            val settings = changed[original.padIndex]
            val expected = if (settings == null) original else original.copy(
                drumPatch = original.drumPatch!!.copy(pitchHz = settings.first, decayMs = settings.second)
            )
            assertEquals(expected, alternative)
        }
        val shortKick = DrumSynth.render(short[2].drumPatch!!)
        val factoryKick = DrumSynth.render(factory[2].drumPatch!!)
        assertTrue(energyTimeMs(shortKick) < energyTimeMs(factoryKick) * 0.2)
    }

    @Test fun tr909FactoryRetainsFixedRecipesAcrossRollsAndShares() {
        val flavor = KitFlavor.TR909_FACTORY
        val source = KitGenerator.generateRandomKit(flavor, random = Random(909), activePadIndices = emptySet())
        val anotherRoll = KitGenerator.generateRandomKit(
            flavor, rootNote = 48, scale = MusicalScale.CHROMATIC, random = Random(123), activePadIndices = emptySet()
        )
        assertEquals(16, source.size)
        assertEquals(source, anotherRoll)
        assertTrue(source.all { val dp = it.drumPatch; dp?.calibratedTr909 == true && !dp.calibratedTr808 })
        assertEquals(ChokeGroups.HATS, source[4].muteGroup)
        assertEquals(ChokeGroups.HATS, source[6].muteGroup)
        assertEquals(VoiceArticulation.RIDE, source[11].drumPatch?.articulation)

        val raw = KitGenerator.generateRandomKit(flavor, random = Random(909))
        for (pad in raw) {
            val peak = pad.pcm.maxOf { abs(it.toInt()) }
            assertTrue("${pad.name} peak outside usable PCM range: $peak", peak in 401..32766)
        }
        assertTrue(energyTimeMs(raw[1].pcm) < energyTimeMs(raw[2].pcm))
        assertTrue(energyTimeMs(raw[2].pcm) < energyTimeMs(raw[0].pcm))
        assertTrue(energyTimeMs(raw[5].pcm) < energyTimeMs(raw[4].pcm))
        assertTrue(energyTimeMs(raw[4].pcm) < energyTimeMs(raw[6].pcm))
        for (index in listOf(1, 3, 12)) {
            val attack = energyTimeMs(raw[index].pcm, 0.1)
            assertTrue("${raw[index].name} should reach 10% energy in 3–5 ms: $attack", attack in 3.0..5.0)
        }
        assertTrue(energyTimeMs(raw[6].pcm, 0.1) in 6.0..10.0)
        assertTrue(energyTimeMs(raw[8].pcm) in 40.0..78.0)
        assertTrue(energyTimeMs(raw[11].pcm) in 200.0..365.0)
        assertTrue(highBandEnergyShare(raw[11].pcm, 6800.0) > 0.45)
        val crash = raw[15].pcm
        assertTrue(energyTimeMs(crash) in 355.0..435.0)
        val crashAttack = crash.copyOf(18 * DrumSynth.SAMPLE_RATE / 1000)
        assertTrue(highBandEnergyShare(crashAttack, 4500.0) < 0.43)

        val config = KitShapingConfig(seed = 909)
        val shaped = KitShaper.shapeKit(source, config.dynamics, config.tailLimit, config.seed, config.masterColor)
        val code = KitShareCodec.encodeSnapshot(
            "VA", flavor.name, 36, MusicalScale.NATURAL_MINOR, flavor.suggestedBpm(), "038D",
            shaped.map { PadSlotUi(it.padIndex, it) }, config
        )
        val restored = requireNotNull(KitShareCodec.decode(code)?.padSnapshot)
        for (index in listOf(2, 3, 11, 15)) {
            val pad = restored[index].slot.kitPad
            assertEquals(shaped[index].drumPatch, pad.drumPatch)
            assertArrayEquals(shaped[index].pcm, KitShaper.recreatePad(pad) {}.pcm)
        }

        val legacy = DrumPatch.default(DrumVoice.SNARE).copy(rhythmModel = VaRhythmModel.TR909)
        val bare = KitPad(3, "Legacy snare", ShortArray(0))
        val legacyJson = JSONObject(requireNotNull(PadPatchStorage.encode(bare.copy(drumPatch = legacy))))
        legacyJson.getJSONObject("data").getJSONObject("drumPatch").remove("calibratedTr909")
        val restoredLegacy = requireNotNull(PadPatchStorage.restore(bare, legacyJson.toString()).drumPatch)
        assertFalse(restoredLegacy.calibratedTr909)
        assertArrayEquals(DrumSynth.render(legacy), DrumSynth.render(restoredLegacy))
    }

    @Test fun selectedGenreAffectsTheMachineControls() {
        fun kick(flavor: KitFlavor): DrumPatch = KitGenerator.generateRandomKit(
            flavor, random = Random(8765), activePadIndices = emptySet()
        )[2].drumPatch!!
        assertNotEquals(kick(KitFlavor.TR808_MIAMI_BASS).decayMs, kick(KitFlavor.TR808_BOOM_BAP).decayMs)
        assertNotEquals(kick(KitFlavor.TR909_ACID_RAVE).decayMs, kick(KitFlavor.TR909_UK_GARAGE).decayMs)
        assertEquals(0f, kick(KitFlavor.TR909_ACID_RAVE).bridgeMix, 0f)
        assertTrue(kick(KitFlavor.TR808_MIAMI_BASS).bridgeMix > .8f)
        assertTrue(kick(KitFlavor.TR808_MIAMI_BASS).calibratedTr808)
        assertFalse(kick(KitFlavor.TR808_CLASSIC).calibratedTr808)
        assertFalse(kick(KitFlavor.TR909_ACID_RAVE).calibratedTr808)
        assertTrue(kick(KitFlavor.TR909_ACID_RAVE).calibratedTr909)
        assertFalse(kick(KitFlavor.TR909_CLASSIC).calibratedTr909)
        val legacyPatch = DrumPatch.default(DrumVoice.KICK)
        val legacyPad = KitPad(0, "Kick", ShortArray(0), drumPatch = legacyPatch)
        assertEquals(legacyPatch, PadPatchStorage.restore(
            legacyPad.copy(drumPatch = null), PadPatchStorage.encode(legacyPad).orEmpty()
        ).drumPatch)
    }

    @Test fun machineFallbackVoicesPreserveTheirRhythmIdentity() {
        for (voice in listOf(DrumVoice.SHAKER, DrumVoice.COWBELL, DrumVoice.PERC)) {
            val absent909 = VaRhythmKits.randomPatch(voice, KitFlavor.TR909_CLASSIC, Random(909 + voice.ordinal))
            assertEquals(VaRhythmModel.TR909, absent909.rhythmModel)
            assertEquals(voice, absent909.voice)
        }
    }

    @Test fun tr909TomsAlwaysStayOrderedLowMidHigh() {
        for (seed in 1..20) {
            val kit = KitGenerator.generateRandomKit(
                KitFlavor.TR909_TECHNO_CLUB,
                random = Random(seed),
                activePadIndices = emptySet()
            )
            val lt = kit[9].drumPatch!!.pitchHz
            val mt = kit[13].drumPatch!!.pitchHz
            val ht = kit[10].drumPatch!!.pitchHz
            assertTrue("Seed $seed inverted 909 toms: LT=$lt MT=$mt HT=$ht", lt < mt && mt < ht)
        }
    }

    @Test fun tr808CowbellAndMaracasHaveHealthySpectraAndNoEnvelopeInversion() {
        val kit = KitGenerator.generateRandomKit(KitFlavor.TR808_CLASSIC, random = Random(808))
        val maracas = kit[5].pcm
        val cowbell = kit[11].pcm
        assertTrue("808 Maracas should keep bright energy > 4 kHz", highBandEnergyShare(maracas, 4000.0) > 0.35)
        assertTrue("808 Cowbell should sustain past 120 ms", energyTimeMs(cowbell) > 120.0)
        assertTrue("808 Cowbell should keep audible body < 1.2 kHz", highBandEnergyShare(cowbell, 1200.0) < 0.92)
    }

    @Test fun sdsvAllFourGenresRenderAndRoundTripStorageAndShareCode() {
        val flavors = listOf(
            KitFlavor.SDSV_CLASSIC, KitFlavor.SDSV_ELECTRO,
            KitFlavor.SDSV_SYNTHWAVE, KitFlavor.SDSV_INDUSTRIAL
        )
        val kicks = mutableListOf<ShortArray>()
        for (flavor in flavors) {
            val kit = KitGenerator.generateRandomKit(flavor, random = Random(5050))
            assertEquals(16, kit.size)
            assertTrue(kit.all { it.drumPatch?.rhythmModel == VaRhythmModel.SDSV })
            for (pad in kit) {
                assertTrue("${flavor.name} ${pad.name} empty", pad.pcm.isNotEmpty())
                assertTrue("${flavor.name} ${pad.name} silent", pad.pcm.maxOf { abs(it.toInt()) } > 200)
                val restored = PadPatchStorage.restore(KitPad(pad.padIndex, pad.name, pad.pcm), PadPatchStorage.encode(pad).orEmpty())
                assertEquals(pad.drumPatch, restored.drumPatch)
            }
            kicks += kit[2].pcm
        }
        assertFalse(kicks[0].contentEquals(kicks[1]))
        assertFalse(kicks[1].contentEquals(kicks[2]))
        assertFalse(kicks[2].contentEquals(kicks[3]))
    }

    @Test fun shapePadPreservesStoredAudioFlagAndLegacyDrumPatchBackfillsDefaults() {
        val base = DrumPatch.default(DrumVoice.KICK).copy(rhythmModel = VaRhythmModel.TR808)
        val preserved = KitPad(
            padIndex = 0, name = "Preserved", pcm = ShortArray(2048) { (sin(it * 0.08) * 16000).toInt().toShort() },
            drumPatch = base, preserveRenderedAudio = true, renderRecipe = null
        )
        val shaped = KitShaper.shapeKit(listOf(preserved), KitDynamicsMode.HARD_127, TailLimitMode.FULL, 123).first()
        assertTrue("Preserved procedural pad must stay stored audio", KitShaper.usesStoredAudio(shaped))
        assertNull("Stored audio branch must keep renderRecipe null", shaped.renderRecipe)

        val encoded = JSONObject(requireNotNull(PadPatchStorage.encode(KitPad(0, "Legacy", ShortArray(0), drumPatch = base))))
        val dp = encoded.getJSONObject("data").getJSONObject("drumPatch")
        for (removed in listOf("articulation", "percMode", "clickType", "vintageMode", "driveCharacter", "filter", "level", "bridgeMix")) {
            dp.remove(removed)
        }
        val restored = PadPatchStorage.restore(KitPad(0, "Legacy", ShortArray(0)), encoded.toString()).drumPatch
        assertNotNull("Legacy DrumPatch missing enums/defaults must restore cleanly", restored)
        assertEquals(0.85f, restored!!.level, 0.001f)
        assertEquals(0.25f, restored.bridgeMix, 0.001f)
    }
}
