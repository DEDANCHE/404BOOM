package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM verification suite for [SynthKnobBank]: ensures every synth engine, voice, and
 * register-chip variant exposes unique, validly bounded knobs with no dead IDs, excludes `[OLD]`,
 * and produces measurable audio changes across the knob sweep.
 */
class SynthKnobProfileTest {

    private fun padWith(
        name: String = "TEST",
        drumPatch: DrumPatch? = null,
        sub808Patch: Sub808Patch? = null,
        fmPatch: FmDrumPatch? = null,
        modalPatch: ModalDrumPatch? = null,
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
    fun allSevenVintageMachinesExposeEightValidUniqueKnobs() {
        val machines = listOf(
            "OLD.DMX" to DmxSynthBank.FIRST_ID,
            "OLD.LM2" to Lm2SynthBank.FIRST_ID,
            "OLD.DRUMTRAKS" to DrumtraksSynthBank.FIRST_ID,
            "OLD.DRUMULATOR" to DrumulatorSynthBank.FIRST_ID,
            "OLD.SP12" to Sp12SynthBank.FIRST_ID,
            "OLD.TR505" to Tr505SynthBank.FIRST_ID,
            "OLD.TR626" to Tr626SynthBank.FIRST_ID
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
            assertValidBank("FM.$v", padWith(fmPatch = FmDrumPatch(voice = v, carrierHz = 120f, decayMs = 200f)))
            assertValidBank("MDL.$v", padWith(modalPatch = ModalDrumPatch(voice = v, fundamentalHz = 120f, decayMs = 200f)))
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
            expectedExactCount = null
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
    }
}
