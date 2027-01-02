package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM verification suite for [SynthKnobBank]: ensures every synth engine, voice, and
 * register-chip variant exposes unique, validly bounded knobs with no dead IDs (including `[OLD]`),
 * and produces measurable audio changes across the knob sweep.
 */
class SynthKnobProfileTest {

    private fun padWith(
        name: String = "TEST",
        drumPatch: DrumPatch? = null,
        sub808Patch: Sub808Patch? = null,
        fmPatch: FmDrumPatch? = null,
        modalPatch: ModalDrumPatch? = null,
        hybridPatch: HybridDrumPatch? = null,
        additivePatch: AdditiveDrumPatch? = null,
        chipPatch: ChipDrumPatch? = null,
        percPatch: HandPercPatch? = null,
        membranePatch: MembraneDrumPatch? = null,
        africanPercPatch: AfricanPercPatch? = null,
        asianPercPatch: AsianPercPatch? = null,
        malletPatch: MalletBarPatch? = null,
        vintageDrumPatch: VintageDrumPatch? = null
    ) = KitPad(
        padIndex = 0,
        name = name,
        pcm = ShortArray(0),
        drumPatch = drumPatch,
        sub808Patch = sub808Patch,
        fmPatch = fmPatch,
        modalPatch = modalPatch,
        hybridPatch = hybridPatch,
        chipPatch = chipPatch,
        additivePatch = additivePatch,
        percPatch = percPatch,
        membranePatch = membranePatch,
        africanPercPatch = africanPercPatch,
        asianPercPatch = asianPercPatch,
        malletPatch = malletPatch,
        vintageDrumPatch = vintageDrumPatch
    )

    private fun assertValidBank(label: String, pad: KitPad, expectedExactCount: Int? = 8) {
        assertTrue("$label should be supported", SynthKnobBank.supportsPad(pad))
        val specs = SynthKnobBank.knobsForPad(pad)
        if (expectedExactCount != null) {
            assertEquals("$label knob count", expectedExactCount, specs.size)
        } else {
            assertTrue("$label knob count in 5..8, got ${specs.size}", specs.size in 5..8)
        }
        val ids = specs.map { it.id }
        assertEquals("$label duplicate knob IDs: $ids", ids.size, ids.toSet().size)
        val labels = specs.map { it.label }
        assertEquals("$label duplicate knob labels: $labels", labels.size, labels.toSet().size)

        for (spec in specs) {
            assertTrue("$label.${spec.id} min < max", spec.min < spec.max)
            val norm = SynthKnobBank.readNormalized(pad, spec)
            assertTrue("$label.${spec.id} norm in 0..1 ($norm)", norm in 0f..1f)
            val formatted = SynthKnobBank.formatValue(pad, spec)
            assertTrue("$label.${spec.id} non-blank formatted value", formatted.isNotBlank())
            val low = SynthKnobBank.applyNormalized(pad, spec.id, 0f)
            val high = SynthKnobBank.applyNormalized(pad, spec.id, 1f)
            val lowNorm = SynthKnobBank.readNormalized(low, spec)
            val highNorm = SynthKnobBank.readNormalized(high, spec)
            assertTrue("$label.${spec.id} low<=high ($lowNorm <= $highNorm)", lowNorm <= highNorm + 1e-4f)
            assertFalse("$label.${spec.id} preserves render trigger", low.preserveRenderedAudio)
            assertFalse("$label.${spec.id} preserves render trigger", high.preserveRenderedAudio)
        }
    }

    @Test
    fun hybridEngineRendersNonSilentAudioAndAllEightKnobsAffectOutput() {
        val genres = listOf(
            HybridDrumGenre.BOOM_BAP_NY,
            HybridDrumGenre.SP1200_GRIME,
            HybridDrumGenre.INDUSTRIAL_EBM,
            HybridDrumGenre.UK_GARAGE
        )
        for (genre in genres) {
            val kit = HybridDrumSynth.generateRandomHybridKit(
                genre = genre,
                rootNote = 36,
                scale = MusicalScale.NATURAL_MINOR,
                random = kotlin.random.Random(1993 + genre.ordinal),
                activePadIndices = setOf(0, 2, 4)
            )
            assertEquals("16 pads for $genre", 16, kit.size)
            for (idx in listOf(0, 2, 4)) {
                val pcm = kit[idx].pcm
                assertTrue("$genre pad $idx non-empty", pcm.isNotEmpty())
                val peak = pcm.maxOf { kotlin.math.abs(it.toInt()) }
                assertTrue("$genre pad $idx non-silent (peak=$peak)", peak > 200)
                assertTrue("$genre pad $idx anti-click end (${pcm.last()})", kotlin.math.abs(pcm.last().toInt()) < 16)
            }
        }
        val longTail = HybridDrumSynth.render(
            HybridDrumPatch(voice = DrumVoice.KICK, baseHz = 50f, decayMs = 2400f, toneHz = 1800f, seed = 7)
        )
        assertTrue("long tail anti-click end (${longTail.last()})", kotlin.math.abs(longTail.last().toInt()) < 16)

        val modalOnly = HybridDrumSynth.render(
            HybridDrumPatch(
                voice = DrumVoice.SNARE,
                baseHz = 190f,
                decayMs = 180f,
                toneHz = 3600f,
                bodyMode = HybridBodyMode.MODAL_COMB,
                bodyMix = 0.9f,
                attackMix = 0f,
                noiseMix = 0f,
                grit = 0f,
                seed = 123
            )
        )
        val modalPeak = modalOnly.maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue("MODAL_COMB body alone is audible (peak=$modalPeak)", modalPeak > 400)

        for (p in listOf(
            HybridDrumPatch(voice = DrumVoice.KICK, baseHz = 52f, decayMs = 240f, toneHz = 1800f, bodyMode = HybridBodyMode.SUB_FOLD, grit = 0.5f, seed = 11),
            HybridDrumPatch(voice = DrumVoice.SNARE, baseHz = 190f, decayMs = 160f, toneHz = 3600f, transientMode = HybridTransientMode.NOISE_SNAP, attackMix = 0.8f, seed = 12),
            HybridDrumPatch(voice = DrumVoice.PERC, baseHz = 320f, decayMs = 140f, toneHz = 4200f, transientMode = HybridTransientMode.CHIRP_ZAP, filterEnvSemi = 18f, attackMix = 0.8f, seed = 13)
        )) {
            val out = HybridDrumSynth.renderFloat(p)
            assertTrue("New HYB mode finite", out.all { it.isFinite() })
            assertTrue("New HYB mode non-silent", out.any { kotlin.math.abs(it) > 0.01f })
        }

        val kickPad = padWith(
            hybridPatch = HybridDrumPatch(
                voice = DrumVoice.KICK,
                baseHz = 55f,
                decayMs = 260f,
                toneHz = 2200f,
                bodyMode = HybridBodyMode.VA_SINE,
                transientMode = HybridTransientMode.HP_CLICK,
                pitchEnvSemis = 24f,
                noiseMix = 0.25f,
                grit = 0.35f,
                seed = 101
            )
        )
        val snare = HybridDrumPatch(
            voice = DrumVoice.SNARE,
            baseHz = 190f,
            decayMs = 150f,
            toneHz = 3600f,
            bodyMode = HybridBodyMode.MODAL_COMB,
            bodyMix = 0.6f,
            transientMode = HybridTransientMode.FM_2OP,
            attackMix = 0.5f,
            noiseMode = HybridNoiseMode.PINK,
            filterMode = HybridFilterMode.BP,
            noiseMix = 0.5f,
            grit = 0.4f,
            seed = 404
        )
        val hatPad = padWith(
            hybridPatch = HybridDrumPatch(
                voice = DrumVoice.CLOSED_HAT,
                baseHz = 4400f,
                decayMs = 55f,
                toneHz = 8200f,
                bodyMode = HybridBodyMode.MODAL_COMB,
                transientMode = HybridTransientMode.FM_2OP,
                noiseMode = HybridNoiseMode.WHITE,
                filterMode = HybridFilterMode.HP,
                attackMix = 0.5f,
                noiseMix = 0.7f,
                filterQ = 1.6f,
                grit = 0.3f,
                seed = 505
            )
        )
        val snarePad = padWith(hybridPatch = snare).copy(pcm = ShortArray(16) { 1000 })
        for ((label, pad) in listOf("KICK" to kickPad, "SNARE" to snarePad, "HAT" to hatPad)) {
            val specs = SynthKnobBank.knobsForPad(pad)
            assertEquals("$label 8 contextual knobs", 8, specs.size)
            for (spec in specs) {
                val lowPad = SynthKnobBank.applyNormalized(pad, spec.id, 0.1f)
                val highPad = SynthKnobBank.applyNormalized(pad, spec.id, 0.9f)
                assertTrue("$label.${spec.id} clears pcm", lowPad.pcm.isEmpty() && highPad.pcm.isEmpty())
                val lowPcm = HybridDrumSynth.render(requireNotNull(lowPad.hybridPatch))
                val highPcm = HybridDrumSynth.render(requireNotNull(highPad.hybridPatch))
                val minLen = minOf(lowPcm.size, highPcm.size)
                var diff = 0L
                for (i in 0 until minLen) diff += kotlin.math.abs(lowPcm[i].toInt() - highPcm[i].toInt())
                assertTrue("HYB $label knob ${spec.id} changes audio (diff=$diff)", diff > 0L)
            }
        }
        val r48 = OfflineRenderRate.at(OfflineRenderRate.STANDARD) { HybridDrumSynth.renderFloat(snare) }
        val r96 = OfflineRenderRate.at(OfflineRenderRate.HIGH) { HybridDrumSynth.renderFloat(snare) }
        assertTrue("48k finite", r48.all { it.isFinite() })
        assertTrue("96k finite", r96.all { it.isFinite() })
        val rms48 = kotlin.math.sqrt(r48.sumOf { (it * it).toDouble() } / r48.size).coerceAtLeast(1e-9)
        val rms96 = kotlin.math.sqrt(r96.sumOf { (it * it).toDouble() } / r96.size).coerceAtLeast(1e-9)
        val dbDiff = kotlin.math.abs(20.0 * kotlin.math.log10(rms96 / rms48))
        assertTrue("48k vs 96k RMS within 2.0 dB (diff=$dbDiff)", dbDiff < 2.0)
    }

    @Test
    fun allTwelveVintageMachinesExposeEightValidUniqueKnobs() {
        val machines = listOf(
            "OLD.DMX" to DmxSynthBank.FIRST_ID,
            "OLD.LM2" to Lm2SynthBank.FIRST_ID,
            "OLD.DRUMTRAKS" to DrumtraksSynthBank.FIRST_ID,
            "OLD.DRUMULATOR" to DrumulatorSynthBank.FIRST_ID,
            "OLD.SP12" to Sp12SynthBank.FIRST_ID,
            "OLD.TR505" to Tr505SynthBank.FIRST_ID,
            "OLD.TR626" to Tr626SynthBank.FIRST_ID,
            "OLD.TR707" to Tr707SynthBank.FIRST_ID,
            "OLD.TR727" to Tr727SynthBank.FIRST_ID,
            "OLD.DDD1" to Ddd1SynthBank.FIRST_ID,
            "OLD.HR16" to Hr16SynthBank.FIRST_ID,
            "OLD.RX5" to Rx5SynthBank.FIRST_ID
        )
        for ((name, id) in machines) {
            val pad = padWith(name = name, vintageDrumPatch = VintageDrumPatch(presetId = id))
            assertValidBank(name, pad, expectedExactCount = 8)
            assertEquals("$name pitch label", "PITCH", SynthKnobBank.knobsForPad(pad).first().label)
        }
    }

    @Test
    fun allStandardEnginesAndVoicesExposeValidUniqueKnobs() {
        for (v in DrumVoice.entries) {
            assertValidBank("VA.$v", padWith(drumPatch = DrumPatch.default(v)))
            assertValidBank("TR808.$v", padWith(drumPatch = DrumPatch.default(v).copy(rhythmModel = VaRhythmModel.TR808)))
            assertValidBank("TR909.$v", padWith(drumPatch = DrumPatch.default(v).copy(rhythmModel = VaRhythmModel.TR909)))
            val sdsPad = padWith(drumPatch = DrumPatch.default(v).copy(rhythmModel = VaRhythmModel.SDSV, bridgeMix = 0f))
            assertValidBank("SDSV.$v", sdsPad)
            assertFalse("SDSV.$v has no dead bridge knob", SynthKnobBank.knobsForPad(sdsPad).any { it.id == "va.bridge" })
            assertValidBank("FM.$v", padWith(fmPatch = FmDrumPatch(voice = v, carrierHz = 120f, decayMs = 200f)))
            assertValidBank("MDL.$v", padWith(modalPatch = ModalDrumPatch(voice = v, fundamentalHz = 120f, decayMs = 200f)))
            assertValidBank("HYB.$v", padWith(hybridPatch = HybridDrumPatch(voice = v, baseHz = 120f, decayMs = 200f, toneHz = 4000f)))
            assertValidBank("ADD.$v", padWith(additivePatch = AdditiveDrumPatch(voice = v, fundamentalHz = 120f, decayMs = 200f)))
        }
        assertValidBank("808", padWith(sub808Patch = Sub808Patch()))
        assertValidBank("808.GLIDE", padWith(sub808Patch = Sub808Patch(glideFromNote = 36, glideMs = 80f)))
        for (body in HandPercBody.entries) {
            assertValidBank("LAT.$body", padWith(percPatch = HandPercPatch(body = body)))
        }
        for (role in MembranePadRole.entries) {
            assertValidBank("PRC.$role", padWith(membranePatch = MembraneDrumPatch(role = role)))
        }
        for (v in AfricanPercVoice.entries) {
            assertValidBank("AFR.$v", padWith(africanPercPatch = AfricanPercPatch(voiceType = v)))
        }
        for (v in AsianPercVoice.entries) {
            assertValidBank("ASI.$v", padWith(asianPercPatch = AsianPercPatch(voiceType = v)))
        }
        for (inst in MalletInstrument.entries) {
            assertValidBank("MLT.$inst", padWith(malletPatch = MalletBarPatch(instrument = inst)))
        }
    }

    @Test
    fun chipStandardAndRegisterVariantsExposeValidUniqueLiveKnobs() {
        assertValidBank(
            "CHP.STD",
            padWith(chipPatch = ChipDrumPatch(voice = DrumVoice.KICK, baseHz = 110f, decayMs = 180f)),
            expectedExactCount = 8
        )
        assertValidBank(
            "CHP.SID",
            padWith(
                chipPatch = ChipDrumPatch(
                    voice = DrumVoice.KICK,
                    baseHz = 110f,
                    decayMs = 200f,
                    waveform = ChipWaveform.PULSE_25,
                    sid6581 = true
                )
            ),
            expectedExactCount = 8
        )
        assertValidBank(
            "CHP.SID.RING",
            padWith(
                chipPatch = ChipDrumPatch(
                    voice = DrumVoice.COWBELL,
                    baseHz = 440f,
                    decayMs = 200f,
                    waveform = ChipWaveform.SID_RING_MOD,
                    sid6581 = true
                )
            ),
            expectedExactCount = 8
        )
        assertValidBank(
            "CHP.MD.BLEND",
            padWith(
                chipPatch = ChipDrumPatch(
                    voice = DrumVoice.SNARE,
                    baseHz = 180f,
                    decayMs = 160f,
                    waveform = ChipWaveform.HYBRID_TRI_LFSR,
                    megaDrivePsg = true
                )
            ),
            expectedExactCount = null
        )
        assertValidBank(
            "CHP.DMG.NOISE",
            padWith(
                chipPatch = ChipDrumPatch(
                    voice = DrumVoice.CLOSED_HAT,
                    baseHz = 400f,
                    decayMs = 90f,
                    waveform = ChipWaveform.LFSR_15BIT,
                    dmgApu = true
                )
            ),
            expectedExactCount = 4
        )
        assertValidBank(
            "CHP.POKEY.TONE",
            padWith(
                chipPatch = ChipDrumPatch(
                    voice = DrumVoice.KICK,
                    baseHz = 110f,
                    decayMs = 200f,
                    waveform = ChipWaveform.PULSE_50,
                    pokeyProgramVersion = AtariPokeyKit.VERSION
                )
            ),
            expectedExactCount = null
        )
    }

    @Test
    fun vaKickPitchDecayAndToneProduceMeasurableAudioDifference() {
        val base = padWith(name = "KICK", drumPatch = DrumPatch.default(DrumVoice.KICK))
        for (id in listOf("pitch", "decay", "tone", "va.sweep", "va.drive")) {
            val lowPatch = SynthKnobBank.applyNormalized(base, id, 0.1f).drumPatch!!
            val highPatch = SynthKnobBank.applyNormalized(base, id, 0.9f).drumPatch!!
            val lowPcm = DrumSynth.render(lowPatch, 127)
            val highPcm = DrumSynth.render(highPatch, 127)
            assertNotEquals("VA kick $id should alter rendered audio", lowPcm.toList(), highPcm.toList())
        }
        // Verify TR-808 clap PITCH and cymbal N.DEC/ATTACK knobs are live (no longer no-op)
        val clap808 = padWith(name = "CLAP", drumPatch = DrumPatch.default(DrumVoice.CLAP).copy(rhythmModel = VaRhythmModel.TR808))
        val clapLo = DrumSynth.render(SynthKnobBank.applyNormalized(clap808, "pitch", 0.05f).drumPatch!!, 127)
        val clapHi = DrumSynth.render(SynthKnobBank.applyNormalized(clap808, "pitch", 0.95f).drumPatch!!, 127)
        assertNotEquals("TR-808 clap pitch knob should alter audio", clapLo.toList(), clapHi.toList())

        val cym909 = padWith(name = "CYM", drumPatch = DrumPatch.default(DrumVoice.CYMBAL).copy(rhythmModel = VaRhythmModel.TR909))
        val cymSpecs = SynthKnobBank.knobsForPad(cym909).map { it.id }
        assertFalse("TR-909 cymbal must not expose dead va.bell", "va.bell" in cymSpecs)
        assertFalse("TR-909 cymbal must not expose dead va.damp", "va.damp" in cymSpecs)
    }

    @Test
    fun fmKnobsPromoteLegacySnaresFixMod1CoupleDecayPitchAndClearStereoPcm() {
        // Legacy snare fm.shell / fm.wire promote renderVersion and alter audio
        val legacySnare = padWith(
            name = "SNARE",
            fmPatch = FmDrumPatch(voice = DrumVoice.SNARE, carrierHz = 200f, decayMs = 150f, renderVersion = 0)
        ).copy(stereoPcm = ShortArray(64) { 10 })
        val shellLo = SynthKnobBank.applyNormalized(legacySnare, "fm.shell", 0.05f)
        val shellHi = SynthKnobBank.applyNormalized(legacySnare, "fm.shell", 0.95f)
        assertNull("FM knob edit should clear stale stereoPcm", shellLo.stereoPcm)
        assertEquals(FmDrumSynth.REFINED_VERSION, shellLo.fmPatch!!.renderVersion)
        assertNotEquals(
            "FM shell knob on legacy snare should alter audio",
            FmDrumSynth.render(shellLo.fmPatch!!, 127).toList(),
            FmDrumSynth.render(shellHi.fmPatch!!, 127).toList()
        )

        // PARALLEL_4_CARRIER fm.mod1 alters audio (no longer hardcoded * 0.42)
        val par4 = padWith(
            name = "BELL",
            fmPatch = FmDrumPatch(
                voice = DrumVoice.PERC,
                carrierHz = 330f,
                decayMs = 220f,
                algorithm = FmAlgorithm.PARALLEL_4_CARRIER,
                mod1Index = 1f,
                mod2Index = 1f,
                op4Index = 0.5f,
                renderVersion = FmDrumSynth.REFINED_VERSION,
                filterStages = 1
            )
        )
        val mLo = FmDrumSynth.render(SynthKnobBank.applyNormalized(par4, "fm.mod1", 0.0f).fmPatch!!, 127)
        val mHi = FmDrumSynth.render(SynthKnobBank.applyNormalized(par4, "fm.mod1", 0.9f).fmPatch!!, 127)
        assertNotEquals("PARALLEL_4_CARRIER fm.mod1 should alter audio", mLo.toList(), mHi.toList())

        // SHAKER + STANDARD decay knob couples noiseDecayMs and alters audio
        val shaker = padWith(
            name = "SHK",
            fmPatch = FmDrumPatch(
                voice = DrumVoice.SHAKER,
                carrierHz = 1100f,
                decayMs = 120f,
                noiseMix = 0.7f,
                noiseDecayMs = 120f,
                articulation = VoiceArticulation.STANDARD,
                renderVersion = FmDrumSynth.REFINED_VERSION,
                filterStages = 1
            )
        )
        val shLo = SynthKnobBank.applyNormalized(shaker, "decay", 0.1f)
        val shHi = SynthKnobBank.applyNormalized(shaker, "decay", 0.9f)
        assertTrue("Shaker noiseDecayMs should scale with decay", shHi.fmPatch!!.noiseDecayMs > shLo.fmPatch!!.noiseDecayMs)
        assertNotEquals(
            "SHAKER STANDARD decay knob should alter audio",
            FmDrumSynth.render(shLo.fmPatch!!, 127).toList(),
            FmDrumSynth.render(shHi.fmPatch!!, 127).toList()
        )

        // Refined hat pitch knob scales metalBaseHz proportionally
        val hat = padWith(
            name = "HAT",
            fmPatch = FmDrumPatch(
                voice = DrumVoice.CLOSED_HAT,
                carrierHz = 800f,
                decayMs = 35f,
                metalBaseHz = 2400f,
                renderVersion = FmDrumSynth.REFINED_VERSION,
                filterStages = 1
            )
        )
        val hatHi = SynthKnobBank.applyNormalized(hat, "pitch", 0.85f).fmPatch!!
        assertTrue("Hat metalBaseHz should scale up with pitch", hatHi.metalBaseHz > 2400f)
    }
}
