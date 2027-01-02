package com.dedanche.sp404companion.core.audio

import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Pure-JVM descriptor for one rotary potentiometer shown in the 4x2 panel below the 16 pads.
 * Slots 0..2 are always mandatory: PITCH, DECAY, TONE. Slots 3..7 are the 5 highest-impact
 * sound-sculpting parameters audited for the active synth engine and voice.
 */
data class SynthKnobSpec(
    val id: String,
    val label: String,
    val min: Float,
    val max: Float,
    val unit: String = "",
    val bipolar: Boolean = false,
    val logScale: Boolean = false,
    val isNote: Boolean = false,
    val isInt: Boolean = false
)

object SynthKnobBank {
    private fun spec(
        id: String,
        label: String,
        min: Float,
        max: Float,
        unit: String = "",
        bipolar: Boolean = false,
        logScale: Boolean = false,
        isNote: Boolean = false,
        isInt: Boolean = false
    ) = SynthKnobSpec(id, label, min, max, unit, bipolar, logScale, isNote, isInt)

    fun supportsPad(pad: KitPad?): Boolean = pad != null && when {
        pad.drumPatch != null -> true
        pad.sub808Patch != null -> true
        pad.fmPatch != null -> true
        pad.modalPatch != null -> true
        pad.hybridPatch != null -> true
        pad.additivePatch != null -> true
        pad.chipPatch != null -> true
        pad.percPatch != null -> true
        pad.membranePatch != null -> true
        pad.africanPercPatch != null -> true
        pad.asianPercPatch != null -> true
        pad.malletPatch != null -> true
        pad.skankPatch != null -> true
        pad.sfxPatch != null -> true
        pad.arcadePatch != null -> true
        pad.glitchPatch != null -> true
        pad.vintageDrumPatch != null -> true
        else -> false
    }

    /** Returns 8 voice-aware knobs (or 6..8 exact live knobs on register APUs) for every synth engine including `[OLD]`. */
    fun knobsForPad(pad: KitPad?): List<SynthKnobSpec> {
        if (pad == null) return emptyList()
        return pad.drumPatch?.let(::vaKnobs)
            ?: pad.sub808Patch?.let(::sub808Knobs)
            ?: pad.fmPatch?.let(::fmKnobs)
            ?: pad.modalPatch?.let(::modalKnobs)
            ?: pad.hybridPatch?.let(::hybridKnobs)
            ?: pad.additivePatch?.let(::additiveKnobs)
            ?: pad.chipPatch?.let(::chipKnobs)
            ?: pad.percPatch?.let(::latKnobs)
            ?: pad.membranePatch?.let(::prcKnobs)
            ?: pad.africanPercPatch?.let(::afrKnobs)
            ?: pad.asianPercPatch?.let(::asiKnobs)
            ?: pad.malletPatch?.let(::malletKnobs)
            ?: pad.skankPatch?.let(::skankKnobs)
            ?: pad.sfxPatch?.let(::sfxKnobs)
            ?: pad.arcadePatch?.let(::arcadeKnobs)
            ?: pad.glitchPatch?.let(::glitchKnobs)
            ?: pad.vintageDrumPatch?.let(::vintageKnobs)
            ?: emptyList()
    }

    private fun vaKnobs(p: DrumPatch): List<SynthKnobSpec> {
        if (p.rhythmModel == VaRhythmModel.SDSV) return sdsVKnobs(p)
        if (p.rhythmModel == VaRhythmModel.TR606) {
            val id = Tr606Hardware.FIRST_ID + Tr606Hardware.voiceIndex(p.seed)
            val info = requireNotNull(Tr606Hardware.info(id))
            val range = p.pitchRange
            val minTone = if (p.voice == DrumVoice.KICK || p.voice == DrumVoice.TOM) 180f else 800f
            val minPitch = maxOf(range.start, info.nominalHz * .5f)
            val maxPitch = minOf(range.endInclusive, info.nominalHz * 2f)
            val safeMin = if (minPitch <= maxPitch) minPitch else range.start
            val safeMax = if (minPitch <= maxPitch) maxPitch else range.endInclusive
            return listOf(
                spec("pitch", "PITCH", safeMin, safeMax, "Hz", logScale = true),
                spec("decay", "DECAY", maxOf(p.minimumDecayMs, info.nominalDecayMs * .1f),
                    info.nominalDecayMs * 1.8f, "ms", logScale = true),
                spec("tone", "TONE", minTone, 18000f, "Hz", logScale = true),
                spec("va.drive", "ACCENT", 0f, 100f, "%"),
                spec("va.noise", "SNAPPY", 0f, 100f, "%"),
                spec("va.attack", "ATTACK", .1f, 30f, "ms", logScale = true),
                spec("va.punch", "PUNCH", -100f, 100f, "%", bipolar = true),
                spec("va.damp", "DAMP", 0f, 100f, "%")
            )
        }
        val maxDecay = when (p.voice) {
            DrumVoice.KICK, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> 2200f
            DrumVoice.CLAP, DrumVoice.TOM -> 1200f
            else -> 600f
        }
        val minTone = if (p.voice == DrumVoice.KICK || p.voice == DrumVoice.TOM || p.voice == DrumVoice.PERC) 180f else 800f
        val pRange = p.pitchRange
        val head = listOf(
            spec("pitch", "PITCH", pRange.start, pRange.endInclusive, "Hz", logScale = true),
            spec("decay", "DECAY", p.minimumDecayMs, maxDecay, "ms", logScale = true),
            spec("tone", "TONE", minTone, 18000f, "Hz", logScale = true)
        )
        val tail = when (p.voice) {
            DrumVoice.KICK -> listOf(
                spec("va.sweep", "SWEEP", 0f, 100f, "%"),
                spec("va.pdec", "P.DEC", 1f, 300f, "ms", logScale = true),
                spec("va.drive", "DRIVE", 0f, 100f, "%"),
                spec("va.bridge", "BRIDGE", 0f, 100f, "%"),
                spec("va.attack", "ATTACK", 0.1f, 30f, "ms", logScale = true)
            )
            DrumVoice.TOM -> listOf(
                spec("va.sweep", "SWEEP", 0f, 100f, "%"),
                spec("va.pdec", "P.DEC", 1f, 300f, "ms", logScale = true),
                spec("va.drive", "DRIVE", 0f, 100f, "%"),
                if (p.rhythmModel == VaRhythmModel.TR909) spec("va.punch", "PUNCH", -100f, 100f, "%", bipolar = true)
                else spec("va.bridge", "BRIDGE", 0f, 100f, "%"),
                spec("va.res", "RES", 0.5f, 8f, "Q")
            )
            DrumVoice.SNARE -> listOf(
                spec("va.snappy", "SNAPPY", 0f, 100f, "%"),
                spec("va.noise", "NOISE", 0f, 100f, "%"),
                spec("va.sweep", "SWEEP", 0f, 100f, "%"),
                spec("va.drive", "DRIVE", 0f, 100f, "%"),
                spec("va.color", "COLOR", 0f, 6f, "Q")
            )
            DrumVoice.CLAP -> listOf(
                spec("va.spread", "SPREAD", 4f, 28f, "ms"),
                spec("va.noise", "NOISE", 0f, 100f, "%"),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.drive", "DRIVE", 0f, 100f, "%"),
                spec("va.punch", "PUNCH", -100f, 100f, "%", bipolar = true)
            )
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> listOf(
                spec("va.noise", "NOISE", 0f, 100f, "%"),
                spec("va.attack", "ATTACK", 0.1f, 30f, "ms", logScale = true),
                spec("va.punch", "PUNCH", -100f, 100f, "%", bipolar = true),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.drive", "DRIVE", 0f, 100f, "%")
            )
            DrumVoice.CYMBAL -> listOf(
                spec("va.noise", "NOISE", 0f, 100f, "%"),
                spec("va.ndec", "N.DEC", 5f, maxDecay, "ms", logScale = true),
                spec("va.attack", "ATTACK", 0.1f, 30f, "ms", logScale = true),
                spec("va.punch", "PUNCH", -100f, 100f, "%", bipolar = true),
                spec("va.drive", "DRIVE", 0f, 100f, "%")
            )
            DrumVoice.COWBELL -> listOf(
                spec("va.bell", "BELL", 1f, 3f),
                spec("va.damp", "DAMP", 0f, 100f, "%"),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.drive", "DRIVE", 0f, 100f, "%"),
                spec("va.noise", "NOISE", 0f, 100f, "%")
            )
            DrumVoice.RIMSHOT -> listOf(
                if (p.rhythmModel == VaRhythmModel.TR909) spec("va.punch", "PUNCH", -100f, 100f, "%", bipolar = true)
                else spec("va.bridge", "BRIDGE", 0f, 100f, "%"),
                spec("va.attack", "ATTACK", 0.1f, 30f, "ms", logScale = true),
                spec("va.noise", "NOISE", 0f, 100f, "%"),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.drive", "DRIVE", 0f, 100f, "%")
            )
            DrumVoice.SHAKER -> listOf(
                spec("va.attack", "ATTACK", 0.1f, 30f, "ms", logScale = true),
                spec("va.noise", "NOISE", 0f, 100f, "%"),
                spec("va.color", "COLOR", 0f, 6f, "Q"),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.drive", "DRIVE", 0f, 100f, "%")
            )
            DrumVoice.PERC -> listOf(
                spec("va.sweep", "SWEEP", 0f, 100f, "%"),
                if (p.percMode == PercMode.AGOGO) spec("va.pdec", "P.DEC", 1f, 300f, "ms", logScale = true)
                else spec("va.bridge", "BRIDGE", 0f, 100f, "%"),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.drive", "DRIVE", 0f, 100f, "%"),
                spec("va.noise", "NOISE", 0f, 100f, "%")
            )
        }
        return head + tail
    }

    private fun sdsVKnobs(p: DrumPatch): List<SynthKnobSpec> {
        val maxDecay = when (p.voice) {
            DrumVoice.KICK, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> 2200f
            DrumVoice.CLAP, DrumVoice.TOM -> 1200f
            else -> 600f
        }
        val minTone = if (p.voice == DrumVoice.KICK || p.voice == DrumVoice.TOM || p.voice == DrumVoice.PERC) 180f else 800f
        val pRange = p.pitchRange
        val head = listOf(
            spec("pitch", "PITCH", pRange.start, pRange.endInclusive, "Hz", logScale = true),
            spec("decay", "DECAY", p.minimumDecayMs, maxDecay, "ms", logScale = true),
            spec("tone", "TONE", minTone, 18000f, "Hz", logScale = true)
        )
        val tail = when (p.voice) {
            DrumVoice.KICK, DrumVoice.TOM -> listOf(
                spec("va.sweep", "BEND", 0f, 100f, "%"),
                spec("va.click", "CLICK", 0f, 100f, "%"),
                spec("va.noise", "NOISE", 0f, 100f, "%"),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.fenv", "F.ENV", -36f, 48f, "st", bipolar = true)
            )
            DrumVoice.SNARE -> listOf(
                spec("va.noise", "NOISE", 0f, 100f, "%"),
                spec("va.ndec", "N.DEC", 5f, 600f, "ms", logScale = true),
                spec("va.click", "CLICK", 0f, 100f, "%"),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.sweep", "BEND", 0f, 100f, "%")
            )
            DrumVoice.RIMSHOT, DrumVoice.PERC -> listOf(
                spec("va.sweep", "BEND", 0f, 100f, "%"),
                spec("va.click", "CLICK", 0f, 100f, "%"),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.fenv", "F.ENV", -36f, 48f, "st", bipolar = true),
                spec("va.drive", "DRIVE", 0f, 100f, "%")
            )
            DrumVoice.CLAP -> listOf(
                spec("va.spread", "SPREAD", 4f, 28f, "ms"),
                spec("va.noise", "NOISE", 0f, 100f, "%"),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.fenv", "F.ENV", -36f, 48f, "st", bipolar = true),
                spec("va.drive", "DRIVE", 0f, 100f, "%")
            )
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> listOf(
                spec("va.noise", "NOISE", 0f, 100f, "%"),
                spec("va.ndec", "N.DEC", 5f, maxDecay, "ms", logScale = true),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.fenv", "F.ENV", -36f, 48f, "st", bipolar = true),
                spec("va.drive", "DRIVE", 0f, 100f, "%")
            )
            DrumVoice.COWBELL -> listOf(
                spec("va.bell", "BELL", 1f, 3f),
                spec("va.damp", "DAMP", 0f, 100f, "%"),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.fenv", "F.ENV", -36f, 48f, "st", bipolar = true),
                spec("va.drive", "DRIVE", 0f, 100f, "%")
            )
            DrumVoice.SHAKER -> listOf(
                spec("va.attack", "ATTACK", 0.1f, 30f, "ms", logScale = true),
                spec("va.noise", "NOISE", 0f, 100f, "%"),
                spec("va.ndec", "N.DEC", 5f, 600f, "ms", logScale = true),
                spec("va.res", "RES", 0.5f, 8f, "Q"),
                spec("va.drive", "DRIVE", 0f, 100f, "%")
            )
        }
        return head + tail
    }

    private fun sub808Knobs(p: Sub808Patch): List<SynthKnobSpec> = listOf(
        spec("pitch", "PITCH", Sub808Synth.MIN_NOTE.toFloat(), Sub808Synth.MAX_NOTE.toFloat(), isNote = true, isInt = true),
        spec("decay", "DECAY", 50f, 3000f, "ms", logScale = true),
        spec("tone", "TONE", 150f, 12000f, "Hz", logScale = true),
        spec("808.punch", "PUNCH", -24f, 24f, "st", bipolar = true),
        spec("808.drive", "DRIVE", 0f, 100f, "%"),
        if (p.ladderFilter) {
            spec("808.res", "RES", 0.5f, 8f, "Q")
        } else {
            spec("808.sub", "SUB", 0f, 100f, "%")
        },
        spec("808.wave", "WAVE", 0f, 100f, "%"),
        when {
            p.glideFromNote != null -> spec("808.glide", "GLIDE", 0f, 300f, "ms")
            p.ladderFilter -> spec("808.accent", "ACCENT", 0f, 100f, "%")
            p.genre in setOf(Sub808Genre.DETROIT_REESE, Sub808Genre.DNB_ROLLER) -> spec("808.unison", "UNISON", 0f, 40f, "ct")
            else -> spec("808.harm2", "HARM2", 0f, 100f, "%")
        }
    )

    private fun fmKnobs(p: FmDrumPatch): List<SynthKnobSpec> {
        val (minPitch, maxPitch) = when (p.voice) {
            DrumVoice.KICK -> 28f to 600f
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL, DrumVoice.SHAKER -> 260f to 12000f
            else -> 36f to 3600f
        }
        val minDecay = if (p.voice == DrumVoice.CLOSED_HAT || p.voice == DrumVoice.RIMSHOT) 12f else 20f
        val head = listOf(
            spec("pitch", "PITCH", minPitch, maxPitch, "Hz", logScale = true),
            spec("decay", "DECAY", minDecay, 1400f, "ms", logScale = true),
            spec("tone", "TONE", 400f, 18000f, "Hz", logScale = true)
        )
        val tail = when (p.voice) {
            DrumVoice.KICK, DrumVoice.TOM -> listOf(
                spec("fm.mod1", "MOD1", 0f, 14f),
                spec("fm.sweep", "SWEEP", -24f, 42f, "st", bipolar = true),
                spec("fm.fb", "FB", 0f, 100f, "%"),
                spec("fm.drive", "DRIVE", 0f, 100f, "%"),
                spec("fm.punch", "PUNCH", -100f, 100f, "%", bipolar = true)
            )
            DrumVoice.SNARE -> listOf(
                spec("fm.shell", "SHELL", 0f, 160f, "%"),
                spec("fm.wire", "WIRE", 0f, 160f, "%"),
                spec("fm.mod1", "MOD1", 0f, 14f),
                spec("fm.noise", "NOISE", 0f, 100f, "%"),
                spec("fm.fb", "FB", 0f, 100f, "%")
            )
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> listOf(
                spec("fm.mod1", "MOD1", 0f, 14f),
                spec("fm.mod2", "MOD2", 0f, 14f),
                spec("fm.op4", "OP4", 0f, 14f),
                spec("fm.fb", "FB", 0f, 100f, "%"),
                spec("fm.noise", "NOISE", 0f, 100f, "%")
            )
            DrumVoice.CLAP, DrumVoice.SHAKER -> listOf(
                spec("fm.noise", "NOISE", 0f, 100f, "%"),
                spec("fm.mod1", "MOD1", 0f, 14f),
                spec("fm.fb", "FB", 0f, 100f, "%"),
                spec("fm.fenv", "FENV", -36f, 48f, "st", bipolar = true),
                spec("fm.drive", "DRIVE", 0f, 100f, "%")
            )
            else -> listOf(
                spec("fm.mod1", "MOD1", 0f, 14f),
                spec("fm.mod2", "MOD2", 0f, 14f),
                spec("fm.fb", "FB", 0f, 100f, "%"),
                spec("fm.sweep", "SWEEP", -24f, 42f, "st", bipolar = true),
                spec("fm.drive", "DRIVE", 0f, 100f, "%")
            )
        }
        return head + tail
    }

    private fun hybridKnobs(p: HybridDrumPatch): List<SynthKnobSpec> {
        val isHatFamily = p.voice == DrumVoice.CLOSED_HAT || p.voice == DrumVoice.OPEN_HAT ||
            p.voice == DrumVoice.CYMBAL || p.voice == DrumVoice.SHAKER
        val minPitch = if (isHatFamily) 400f else 28f
        val maxPitch = if (isHatFamily) 14000f else 2400f
        val head = listOf(
            spec("pitch", "PITCH", minPitch, maxPitch, "Hz", logScale = true),
            spec("decay", "DECAY", 20f, 2400f, "ms", logScale = true),
            spec("tone", "TONE", 120f, 19000f, "Hz", logScale = true)
        )
        val tail = when (p.voice) {
            DrumVoice.KICK, DrumVoice.TOM -> listOf(
                spec("hyb.sweep", "SWEEP", 0f, 48f, "st"),
                spec("hyb.body", "BODY", 0f, 100f, "%"),
                spec("hyb.atk", "ATK", 0f, 100f, "%"),
                spec("hyb.noise", "NOISE", 0f, 100f, "%"),
                spec("hyb.grit", "GRIT", 0f, 100f, "%")
            )
            DrumVoice.CLAP -> listOf(
                spec("hyb.micro", "MICRO", 0f, 18f, "ms"),
                spec("hyb.noise", "NOISE", 0f, 100f, "%"),
                spec("hyb.fenv", "F.ENV", -36f, 48f, "st", bipolar = true),
                spec("hyb.q", "RES Q", 0.5f, 6.5f, "Q"),
                spec("hyb.grit", "GRIT", 0f, 100f, "%")
            )
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL, DrumVoice.SHAKER -> listOf(
                spec("hyb.noise", "NOISE", 0f, 100f, "%"),
                if (p.transientMode == HybridTransientMode.FM_2OP && p.fmIndex > 0f)
                    spec("hyb.fmrat", "FM RAT", 0.5f, 9.5f, "")
                else spec("hyb.body", "BODY", 0f, 100f, "%"),
                spec("hyb.fenv", "F.ENV", -36f, 48f, "st", bipolar = true),
                spec("hyb.q", "RES Q", 0.5f, 6.5f, "Q"),
                spec("hyb.grit", "GRIT", 0f, 100f, "%")
            )
            else -> if (p.bodyMode == HybridBodyMode.MODAL_COMB) {
                listOf(
                    spec("hyb.body", "BODY", 0f, 100f, "%"),
                    spec("hyb.comb", "COMB", 0f, 100f, "%"),
                    spec("hyb.atk", "ATK", 0f, 100f, "%"),
                    spec("hyb.noise", "NOISE", 0f, 100f, "%"),
                    spec("hyb.grit", "GRIT", 0f, 100f, "%")
                )
            } else {
                listOf(
                    spec("hyb.body", "BODY", 0f, 100f, "%"),
                    spec("hyb.atk", "ATK", 0f, 100f, "%"),
                    spec("hyb.noise", "NOISE", 0f, 100f, "%"),
                    spec("hyb.q", "RES Q", 0.5f, 6.5f, "Q"),
                    spec("hyb.grit", "GRIT", 0f, 100f, "%")
                )
            }
        }
        return head + tail
    }

    private fun modalKnobs(p: ModalDrumPatch): List<SynthKnobSpec> {
        val head = listOf(
            spec("pitch", "PITCH", 32f, 8000f, "Hz", logScale = true),
            spec("decay", "DECAY", 25f, 1600f, "ms", logScale = true),
            spec("tone", "TONE", 500f, 18000f, "Hz", logScale = true)
        )
        val tail = when (p.voice) {
            DrumVoice.KICK, DrumVoice.TOM -> listOf(
                spec("mdl.hard", "HARD", 0f, 100f, "%"),
                spec("mdl.bend", "BEND", -18f, 24f, "st", bipolar = true),
                spec("mdl.q", "RES Q", 3f, 140f, "Q", logScale = true),
                spec("mdl.damp", "DAMP", 0f, 100f, "%"),
                spec("mdl.drive", "DRIVE", 0f, 100f, "%")
            )
            DrumVoice.SNARE -> listOf(
                spec("mdl.wire", "WIRE", 0f, 100f, "%"),
                spec("mdl.hard", "HARD", 0f, 100f, "%"),
                spec("mdl.q", "RES Q", 3f, 140f, "Q", logScale = true),
                spec("mdl.shell", "SHELL", 0f, 50f, "%"),
                spec("mdl.damp", "DAMP", 0f, 100f, "%")
            )
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> listOf(
                spec("mdl.stiff", "STIFF", 0f, 0.15f),
                spec("mdl.q", "RES Q", 3f, 140f, "Q", logScale = true),
                spec("mdl.wire", "WIRE", 0f, 100f, "%"),
                spec("mdl.damp", "DAMP", 0f, 100f, "%"),
                spec("mdl.hard", "HARD", 0f, 100f, "%")
            )
            DrumVoice.CLAP, DrumVoice.SHAKER -> listOf(
                spec("mdl.wire", "WIRE", 0f, 100f, "%"),
                spec("mdl.hard", "HARD", 0f, 100f, "%"),
                spec("mdl.q", "RES Q", 3f, 140f, "Q", logScale = true),
                spec("mdl.pos", "POS", 5f, 50f, "%"),
                spec("mdl.drive", "DRIVE", 0f, 100f, "%")
            )
            else -> listOf(
                spec("mdl.hard", "HARD", 0f, 100f, "%"),
                spec("mdl.stiff", "STIFF", 0f, 0.15f),
                spec("mdl.q", "RES Q", 3f, 140f, "Q", logScale = true),
                spec("mdl.pos", "POS", 5f, 50f, "%"),
                spec("mdl.wgmix", "WGMIX", 0f, 100f, "%")
            )
        }
        return head + tail
    }

    private fun additiveKnobs(p: AdditiveDrumPatch): List<SynthKnobSpec> {
        val head = listOf(
            spec("pitch", "PITCH", 28f, 8000f, "Hz", logScale = true),
            spec("decay", "DECAY", 25f, 1800f, "ms", logScale = true),
            spec("tone", "TONE", 400f, 18500f, "Hz", logScale = true)
        )
        val tail = when (p.voice) {
            DrumVoice.KICK, DrumVoice.TOM -> listOf(
                spec("add.sweep", "SWEEP", -24f, 48f, "st", bipolar = true),
                spec("add.parts", "PARTS", 4f, 24f, isInt = true),
                spec("add.stretch", "STRCH", -0.35f, 1.5f),
                spec("add.tilt", "TILT", 0f, 100f, "%"),
                spec("add.drive", "DRIVE", 0f, 100f, "%")
            )
            DrumVoice.SNARE -> listOf(
                spec("add.noise", "NOISE", 0f, 100f, "%"),
                spec("add.parts", "PARTS", 4f, 24f, isInt = true),
                spec("add.odev", "OD/EV", -1f, 1f, bipolar = true),
                spec("add.frm", "FRM", 0f, 100f, "%"),
                spec("add.drive", "DRIVE", 0f, 100f, "%")
            )
            DrumVoice.CLAP, DrumVoice.SHAKER -> listOf(
                spec("add.noise", "NOISE", 0f, 100f, "%"),
                spec("add.frm", "FRM", 0f, 100f, "%"),
                spec("add.comb", "COMB", 0f, 100f, "%"),
                spec("add.tilt", "TILT", 0f, 100f, "%"),
                spec("add.drive", "DRIVE", 0f, 100f, "%")
            )
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> listOf(
                spec("add.stretch", "STRCH", -0.35f, 1.5f),
                spec("add.bloom", "BLOOM", 0f, 180f, "ms"),
                spec("add.phase", "PHASE", 0f, 100f, "%"),
                spec("add.noise", "NOISE", 0f, 100f, "%"),
                spec("add.shift", "SHIFT", -350f, 700f, "Hz", bipolar = true)
            )
            else -> listOf(
                spec("add.stretch", "STRCH", -0.35f, 1.5f),
                spec("add.odev", "OD/EV", -1f, 1f, bipolar = true),
                spec("add.frm", "FRM", 0f, 100f, "%"),
                spec("add.shift", "SHIFT", -350f, 700f, "Hz", bipolar = true),
                spec("add.hard", "HARD", 0f, 100f, "%")
            )
        }
        return head + tail
    }

    private fun chipKnobs(p: ChipDrumPatch): List<SynthKnobSpec> {
        val minHz = when {
            p.dmgApu -> DmgChipKit.minimumPitch(p.waveform)
            p.megaDrivePsg && !p.waveform.isNoiseOnly -> MegaDrivePsgKit.MIN_TONE_HZ
            else -> 28f
        }
        val maxHz = if (p.sid6581 || p.sid8580) Sid6581.frequencyHz(65535).toFloat() else 12000f
        if (p.sid6581 || p.sid8580) {
            val noiseOnly = p.waveform.isNoiseOnly
            val isPulse = p.waveform == ChipWaveform.PULSE_12_5 ||
                p.waveform == ChipWaveform.PULSE_25 ||
                p.waveform == ChipWaveform.PULSE_50 ||
                p.waveform == ChipWaveform.PULSE_75
            val extra = when {
                p.hasRegisterNoiseBlend -> spec("chp.noise", "NOISE", 0f, 100f, "%")
                p.waveform == ChipWaveform.SID_RING_MOD || (p.sid6581 && p.voice == DrumVoice.RIMSHOT) || (p.sid8580 && p.voice == DrumVoice.RIMSHOT && p.waveform == ChipWaveform.PULSE_12_5) -> spec("chp.ring", "RING", 0.25f, 8f)
                isPulse -> spec("chp.duty", "DUTY", 5f, 95f, "%")
                else -> spec("chp.pdec", "P.DEC", 2f, 300f, "ms", logScale = true)
            }
            return listOf(
                if (noiseOnly) spec("chp.lfsr", "LFSR", 300f, if (p.sid6581) Sid6581.MAX_NOISE_HZ else 48000f, "Hz", logScale = true)
                else spec("pitch", "PITCH", minHz, maxHz, "Hz", logScale = true),
                spec("decay", "DECAY", 20f, 1200f, "ms", logScale = true),
                spec("tone", "CUT", Sid6581.MIN_CUTOFF_HZ, 18000f, "Hz", logScale = true),
                spec("chp.res", "RES", 0.7f, 3.55f, "Q"),
                spec("chp.fenv", "FENV", -36f, 48f, "st", bipolar = true),
                if (noiseOnly) spec("chp.level", "LEVEL", 0f, 100f, "%") else spec("chp.sweep", "SWEEP", -24f, 42f, "st", bipolar = true),
                extra,
                spec("chp.attack", "ATTACK", 0.1f, 30f, "ms", logScale = true)
            )
        }
        if (p.usesRegisterChip) {
            val noiseOnly = p.waveform.isNoiseOnly
            val hasNoiseOsc = noiseOnly || p.waveform == ChipWaveform.HYBRID_TRI_LFSR || p.hasRegisterNoiseBlend
            val list = mutableListOf<SynthKnobSpec>()
            if (noiseOnly) {
                list += spec("chp.lfsr", "LFSR", 300f, 48000f, "Hz", logScale = true)
            } else {
                list += spec("pitch", "PITCH", minHz, maxHz, "Hz", logScale = true)
            }
            list += spec("decay", "DECAY", 20f, 1200f, "ms", logScale = true)
            if (!noiseOnly || (p.megaDrivePsg && p.waveform == ChipWaveform.LFSR_7BIT)) {
                list += spec("chp.sweep", "SWEEP", -24f, 42f, "st", bipolar = true)
                list += spec("chp.pdec", "P.DEC", 2f, 300f, "ms", logScale = true)
            }
            if (hasNoiseOsc && !noiseOnly) {
                list += spec("chp.lfsr", "LFSR", 300f, 48000f, "Hz", logScale = true)
            }
            if (p.hasRegisterNoiseBlend) {
                list += spec("chp.noise", "NOISE", 0f, 100f, "%")
            }
            if (p.amigaPaula && list.size <= 5) {
                list += spec("tone", "LED", 800f, 12000f, "Hz", logScale = true)
            } else if (noiseOnly && (p.ay38910 || p.huc6280 || p.saa1099) && list.size <= 5) {
                list += spec("tone", "TONE", 400f, 16000f, "Hz", logScale = true)
            }
            if (!noiseOnly && list.size <= 5) {
                list += spec("chp.arp", "ARP", 0f, 4f, "arp", isInt = true)
            }
            if ((p.pokeyProgramVersion != 0 || p.ay38910 || p.huc6280 || p.saa1099 || p.amigaPaula) && list.size <= 5) {
                list += spec("chp.punch", "PUNCH", -100f, 100f, "%", bipolar = true)
            }
            list += spec("chp.attack", "ATTACK", 0.1f, 30f, "ms", logScale = true)
            list += spec("chp.level", "LEVEL", 0f, 100f, "%")
            return list
        }
        return listOf(
            spec("pitch", "PITCH", minHz, maxHz, "Hz", logScale = true),
            spec("decay", "DECAY", 20f, 1200f, "ms", logScale = true),
            spec("tone", "TONE", 500f, 18000f, "Hz", logScale = true),
            spec("chp.sweep", "SWEEP", -24f, 42f, "st", bipolar = true),
            spec("chp.noise", "NOISE", 0f, 100f, "%"),
            spec("chp.duty", "DUTY", 5f, 95f, "%"),
            spec("chp.clock", "CLOCK", 0f, 240f, "Hz"),
            spec("chp.bits", "BITS", 3f, 8f, "b", isInt = true)
        )
    }

    private fun latKnobs(p: HandPercPatch): List<SynthKnobSpec> {
        val head = listOf(
            spec("pitch", "PITCH", 45f, 3200f, "Hz", logScale = true),
            spec("decay", "DECAY", 35f, 1400f, "ms", logScale = true),
            spec("tone", "TONE", 650f, 18500f, "Hz", logScale = true)
        )
        val tail = when (p.body) {
            HandPercBody.SHAKER_GUIRO, HandPercBody.PANDEIRO_FRAME -> listOf(
                spec("lat.beads", "BEADS", 5f, 100f, "%"),
                spec("lat.slap", "SLAP", 0f, 100f, "%"),
                spec("lat.cavmix", "CAVTY", 0f, 100f, "%"),
                spec("lat.q", "RES Q", 0.6f, 5.5f, "Q"),
                spec("lat.drive", "DRIVE", 0f, 100f, "%")
            )
            HandPercBody.CUICA -> listOf(
                spec("lat.squeeze", "SQUZ", -14f, 18f, "st", bipolar = true),
                spec("lat.slap", "SLAP", 0f, 100f, "%"),
                spec("lat.cavmix", "CAVTY", 0f, 100f, "%"),
                spec("lat.q", "RES Q", 0.6f, 5.5f, "Q"),
                spec("lat.drive", "DRIVE", 0f, 100f, "%")
            )
            HandPercBody.CAMPANA_AGOGO, HandPercBody.CLAVE_WOOD -> listOf(
                spec("lat.slap", "SLAP", 0f, 100f, "%"),
                spec("lat.cavhz", "CAVHZ", 45f, 950f, "Hz", logScale = true),
                spec("lat.cavmix", "CAVTY", 0f, 100f, "%"),
                spec("lat.q", "RES Q", 0.6f, 5.5f, "Q"),
                spec("lat.drive", "DRIVE", 0f, 100f, "%")
            )
            else -> listOf(
                spec("lat.cavmix", "CAVTY", 0f, 100f, "%"),
                spec("lat.cavhz", "CAVHZ", 45f, 950f, "Hz", logScale = true),
                spec("lat.squeeze", "SQUZ", -14f, 18f, "st", bipolar = true),
                spec("lat.slap", "SLAP", 0f, 100f, "%"),
                spec("lat.drive", "DRIVE", 0f, 100f, "%")
            )
        }
        return head + tail
    }

    private fun prcKnobs(p: MembraneDrumPatch): List<SynthKnobSpec> {
        val maxHz = if (p.role == MembranePadRole.RIM_CLICK) 1600f else 920f
        val head = listOf(
            spec("pitch", "PITCH", 32f, maxHz, "Hz", logScale = true),
            spec("decay", "DECAY", 45f, 1800f, "ms", logScale = true),
            spec("tone", "TONE", 350f, 16000f, "Hz", logScale = true)
        )
        val tail = when (p.role) {
            MembranePadRole.MALLET_ROLL -> listOf(
                spec("prc.roll", "ROLL", 0f, 100f, "%"),
                spec("prc.rspc", "R.SPC", 12f, 140f, "ms"),
                spec("prc.shell", "SHELL", 0f, 100f, "%"),
                spec("prc.hard", "HARD", 5f, 100f, "%"),
                spec("prc.drive", "DRIVE", 0f, 100f, "%")
            )
            MembranePadRole.SNARE_MEMBRANE -> listOf(
                spec("prc.wire", "WIRE", 0f, 100f, "%"),
                spec("prc.shell", "SHELL", 0f, 100f, "%"),
                spec("prc.hard", "HARD", 5f, 100f, "%"),
                spec("prc.rad", "RAD", 5f, 95f, "%"),
                spec("prc.drive", "DRIVE", 0f, 100f, "%")
            )
            MembranePadRole.HIGH_TABLA -> listOf(
                spec("prc.syahi", "SYAHI", 0f, 100f, "%"),
                spec("prc.bloom", "BLOOM", 0f, 100f, "%"),
                spec("prc.rad", "RAD", 5f, 95f, "%"),
                spec("prc.shell", "SHELL", 0f, 100f, "%"),
                spec("prc.q", "RES Q", 0.5f, 6f, "Q")
            )
            MembranePadRole.RIM_CLICK -> listOf(
                spec("prc.hard", "HARD", 5f, 100f, "%"),
                spec("prc.rad", "RAD", 5f, 95f, "%"),
                spec("prc.wire", "WIRE", 0f, 100f, "%"),
                spec("prc.q", "RES Q", 0.5f, 6f, "Q"),
                spec("prc.drive", "DRIVE", 0f, 100f, "%")
            )
            else -> listOf(
                spec("prc.bloom", "BLOOM", 0f, 100f, "%"),
                spec("prc.shell", "SHELL", 0f, 100f, "%"),
                spec("prc.rad", "RAD", 5f, 95f, "%"),
                spec("prc.hard", "HARD", 5f, 100f, "%"),
                spec("prc.drive", "DRIVE", 0f, 100f, "%")
            )
        }
        return head + tail
    }

    private fun afrKnobs(p: AfricanPercPatch): List<SynthKnobSpec> {
        val head = listOf(
            spec("pitch", "PITCH", 38f, 1800f, "Hz", logScale = true),
            spec("decay", "DECAY", 45f, 1600f, "ms", logScale = true),
            spec("tone", "TONE", 400f, 16000f, "Hz", logScale = true)
        )
        val tail = when (p.voiceType) {
            AfricanPercVoice.SHEKERE_RATTLE -> listOf(
                spec("afr.rattle", "RATTL", 0f, 100f, "%"),
                spec("afr.buzz", "BUZZ", 0f, 100f, "%"),
                spec("afr.cavmix", "CAVTY", 0f, 100f, "%"),
                spec("afr.q", "RES Q", 0.5f, 6f, "Q"),
                spec("afr.drive", "DRIVE", 0f, 100f, "%")
            )
            AfricanPercVoice.TAMA_TALKING -> listOf(
                spec("afr.bend", "BEND", -18f, 18f, "st", bipolar = true),
                spec("afr.bms", "B.MS", 10f, 360f, "ms"),
                spec("afr.cavmix", "CAVTY", 0f, 100f, "%"),
                spec("afr.q", "RES Q", 0.5f, 6f, "Q"),
                spec("afr.drive", "DRIVE", 0f, 100f, "%")
            )
            AfricanPercVoice.BALAFON_BAR, AfricanPercVoice.MBIRA_TINE, AfricanPercVoice.GANKOGUI_BELL -> listOf(
                spec("afr.buzz", "BUZZ", 0f, 100f, "%"),
                spec("afr.cavmix", "CAVTY", 0f, 100f, "%"),
                spec("afr.cavhz", "CAVHZ", 45f, 950f, "Hz", logScale = true),
                spec("afr.q", "RES Q", 0.5f, 6f, "Q"),
                spec("afr.drive", "DRIVE", 0f, 100f, "%")
            )
            else -> listOf(
                spec("afr.bend", "BEND", -18f, 18f, "st", bipolar = true),
                spec("afr.cavmix", "CAVTY", 0f, 100f, "%"),
                spec("afr.buzz", "BUZZ", 0f, 100f, "%"),
                spec("afr.q", "RES Q", 0.5f, 6f, "Q"),
                spec("afr.drive", "DRIVE", 0f, 100f, "%")
            )
        }
        return head + tail
    }

    private fun asiKnobs(p: AsianPercPatch): List<SynthKnobSpec> {
        val head = listOf(
            spec("pitch", "PITCH", 32f, 2200f, "Hz", logScale = true),
            spec("decay", "DECAY", 45f, 2400f, "ms", logScale = true),
            spec("tone", "TONE", 350f, 16000f, "Hz", logScale = true)
        )
        val tail = if (p.supportsOmbak) {
            listOf(
                spec("asi.ombak", "OMBAK", 0f, 16f, "Hz"),
                spec("asi.bright", "BRGHT", 5f, 100f, "%"),
                spec("asi.barrel", "BARRL", 0f, 100f, "%"),
                spec("asi.q", "RES Q", 0.5f, 6f, "Q"),
                spec("asi.drive", "DRIVE", 0f, 100f, "%")
            )
        } else {
            listOf(
                spec("asi.glide", "GLIDE", -16f, 16f, "st", bipolar = true),
                spec("asi.glms", "GL.MS", 10f, 450f, "ms"),
                spec("asi.barrel", "BARRL", 0f, 100f, "%"),
                spec("asi.bright", "BRGHT", 5f, 100f, "%"),
                spec("asi.drive", "DRIVE", 0f, 100f, "%")
            )
        }
        return head + tail
    }

    private fun malletKnobs(p: MalletBarPatch): List<SynthKnobSpec> {
        val maxDecay = if (p.instrument.usesWoodDecay()) 5500f else 4000f
        val head = listOf(
            spec("pitch", "PITCH", 55f, 3520f, "Hz", logScale = true),
            spec("decay", "T60", 24f * p.decayFactor, maxDecay, "ms", logScale = true),
            spec("tone", "TONE", 900f, 18000f, "Hz", logScale = true)
        )
        val tail = when {
            p.instrument == MalletInstrument.VIBRAPHONE -> listOf(
                spec("mlt.motor", "MOTOR", 0f, 8.5f, "Hz"),
                spec("mlt.mdep", "M.DEP", 0f, 85f, "%"),
                spec("mlt.hard", "HARD", 5f, 100f, "%"),
                spec("mlt.pos", "POS", 8f, 50f, "%"),
                spec("mlt.resmix", "RESMX", 0f, 100f, "%")
            )
            p.buzzControlAvailable -> listOf(
                spec("mlt.buzz", "BUZZ", 0f, 100f, "%"),
                spec("mlt.hard", "HARD", 5f, 100f, "%"),
                spec("mlt.pos", "POS", 8f, 50f, "%"),
                spec("mlt.resmix", "RESMX", 0f, 100f, "%"),
                spec("mlt.resq", "RES Q", 1.5f, 12f, "Q")
            )
            else -> listOf(
                spec("mlt.hard", "HARD", 5f, 100f, "%"),
                spec("mlt.pos", "POS", 8f, 50f, "%"),
                spec("mlt.resmix", "RESMX", 0f, 100f, "%"),
                spec("mlt.resq", "RES Q", 1.5f, 12f, "Q"),
                spec("mlt.damp", "DAMP", 8f, 95f, "%")
            )
        }
        return head + tail
    }

    private fun skankKnobs(@Suppress("UNUSED_PARAMETER") p: ReggaeSkankPatch): List<SynthKnobSpec> = listOf(
        spec("sk.root", "ROOT", 43f, 76f, "st", isNote = true),
        spec("sk.voic", "VOIC", 0f, (ReggaeSkankSynth.VOICING_NAMES.lastIndex).toFloat(), "skvoic", isInt = true),
        spec("sk.strum", "STRM", 0f, 22f, "ms"),
        spec("decay", "DCAY", 32f, 750f, "ms", logScale = true),
        spec("tone", "TONE", 400f, 9500f, "Hz", logScale = true),
        spec("drive", "DRVE", 0f, 100f, "%"),
        spec("sk.inv", "INV", 0f, 2f, "skinv", isInt = true),
        spec("sk.brgt", "BRGT", 5f, 100f, "%")
    )

    private fun sfxKnobs(@Suppress("UNUSED_PARAMETER") p: SfxPatch): List<SynthKnobSpec> = listOf(
        spec("sfx.f0", "STRT", 80f, 6400f, "Hz", logScale = true),
        spec("sfx.f1", "END", 40f, 6400f, "Hz", logScale = true),
        spec("decay", "DCAY", 40f, 1800f, "ms", logScale = true),
        spec("sfx.rate", "RATE", 0.2f, 28f, "Hz", logScale = true),
        spec("sfx.dep", "DPTH", 0f, 100f, "%"),
        spec("tone", "TONE", 350f, 12000f, "Hz", logScale = true),
        spec("sfx.res", "RES", 0f, 90f, "%"),
        spec("drive", "DRVE", 0f, 100f, "%")
    )

    private fun arcadeKnobs(@Suppress("UNUSED_PARAMETER") p: ArcadePatch): List<SynthKnobSpec> = listOf(
        spec("arc.f0", "FREQ", 65f, 4800f, "Hz", logScale = true),
        spec("decay", "DCAY", 35f, 1600f, "ms", logScale = true),
        spec("arc.arp", "ARP", 3f, 60f, "Hz", logScale = true),
        spec("arc.duty", "DUTY", 12.5f, 75f, "%"),
        spec("arc.bits", "BITS", 3f, 12f, "b", isInt = true),
        spec("tone", "TONE", 450f, 14000f, "Hz", logScale = true),
        spec("arc.nois", "NOIS", 0f, 100f, "%"),
        spec("drive", "DRVE", 0f, 100f, "%")
    )

    private fun glitchKnobs(@Suppress("UNUSED_PARAMETER") p: GlitchPatch): List<SynthKnobSpec> = listOf(
        spec("glt.f0", "FREQ", 80f, 8000f, "Hz", logScale = true),
        spec("decay", "DCAY", 40f, 1600f, "ms", logScale = true),
        spec("glt.rate", "RATE", 4f, 90f, "Hz", logScale = true),
        spec("glt.crsh", "CRSH", 0f, 100f, "%"),
        spec("glt.bits", "BITS", 3f, 12f, "b", isInt = true),
        spec("tone", "TONE", 400f, 14000f, "Hz", logScale = true),
        spec("glt.nois", "NOIS", 0f, 100f, "%"),
        spec("drive", "DRVE", 0f, 100f, "%")
    )

    private fun vintageKnobs(p: VintageDrumPatch): List<SynthKnobSpec> {
        val pid = p.presetId
        val pitchRange = when {
            Tr626SynthBank.contains(pid) -> Tr626Hardware.PITCH_MIN..Tr626Hardware.PITCH_MAX
            DrumtraksSynthBank.contains(pid) -> DrumtraksHardware.PITCH_MIN..DrumtraksHardware.PITCH_MAX
            DmxSynthBank.contains(pid) -> -DmxHardware.TUNING_LIMIT..DmxHardware.TUNING_LIMIT
            else -> -12f..12f
        }
        val pitchLabel = "PITCH"
        val (labelA, labelB) = when {
            DmxSynthBank.contains(pid) -> "CLOCK" to "AM6070"
            Lm2SynthBank.contains(pid) -> "VCF" to "MULAW"
            DrumtraksSynthBank.contains(pid) -> "CLOCK" to "CEMLPF"
            DrumulatorSynthBank.contains(pid) -> "CRUSH" to "BRIGHT"
            Sp12SynthBank.contains(pid) -> "BITS" to "SSMLPF"
            Tr505SynthBank.contains(pid) -> "VCA" to "HPF"
            Tr626SynthBank.contains(pid) -> "BITS" to "LPF"
            Tr707SynthBank.contains(pid) -> "VCA" to "HPF"
            Tr727SynthBank.contains(pid) -> "VCA" to "BRIGHT"
            Ddd1SynthBank.contains(pid) -> "VCA" to "HPF"
            Hr16SynthBank.contains(pid) -> "VCA" to "HPF"
            Rx5SynthBank.contains(pid) -> "VCA" to "HPF"
            else -> "CLOCK" to "CHAR"
        }
        val specA = if (labelA == "BITS") {
            spec("old.a", labelA, 6f, 12f, "b", isInt = true)
        } else {
            spec("old.a", labelA, 0f, 100f, "%")
        }
        return listOf(
            spec("old.pitch", pitchLabel, pitchRange.start, pitchRange.endInclusive, "st", bipolar = true),
            spec("old.decay", "DECAY", 10f, 100f, "%"),
            spec("old.tone", "TONE", 25f, 400f, "%", logScale = true),
            spec("old.drive", "DRIVE", 0f, 60f, "%"),
            spec("old.punch", "PUNCH", -100f, 100f, "%", bipolar = true),
            spec("old.res", "RES", -50f, 50f, "%", bipolar = true),
            specA,
            spec("old.b", labelB, 0f, 100f, "%")
        )
    }

    private fun readRaw(pad: KitPad, id: String): Float {
        pad.drumPatch?.let { p ->
            return when (id) {
                "pitch" -> p.pitchHz
                "decay" -> p.decayMs
                "tone" -> p.toneHz
                "va.sweep" -> p.sweep * 100f
                "va.pdec" -> p.pitchDecayMs
                "va.drive" -> p.drive * if (p.rhythmModel == VaRhythmModel.TR606) 115f else 100f
                "va.bridge" -> p.bridgeMix * 100f
                "va.attack" -> p.attackMs
                "va.res" -> p.resonance
                "va.snappy" -> p.snareSnappy * 100f
                "va.noise" -> p.noise * if (p.rhythmModel == VaRhythmModel.TR606) 115f else 100f
                "va.color" -> p.noiseColorQ
                "va.spread" -> p.clapSpreadMs
                "va.punch" -> p.transientPunch * 100f
                "va.bell" -> p.bellRatio
                "va.damp" -> p.bellDamping * 100f
                "va.click" -> p.clickLevel * 100f
                "va.fenv" -> p.filterEnvSemi
                "va.ndec" -> if (p.noiseDecayMs > 0f) p.noiseDecayMs else p.decayMs
                else -> 0f
            }
        }
        pad.sub808Patch?.let { p ->
            return when (id) {
                "pitch" -> p.rootNote.toFloat()
                "decay" -> p.decayMs
                "tone" -> p.toneHz
                "808.punch" -> p.punchSemi
                "808.drive" -> p.drive * 100f
                "808.sub" -> p.subOsc * 100f
                "808.res" -> p.resonance
                "808.wave" -> p.waveShapeMix * 100f
                "808.glide" -> p.glideMs
                "808.accent" -> p.accent * 100f
                "808.unison" -> p.detuneCents
                "808.harm2" -> p.secondHarmonic * 100f
                else -> 0f
            }
        }
        pad.fmPatch?.let { p ->
            return when (id) {
                "pitch" -> p.carrierHz
                "decay" -> p.decayMs
                "tone" -> p.toneHz
                "fm.mod1" -> p.mod1Index
                "fm.mod2" -> p.mod2Index
                "fm.op4" -> p.op4Index
                "fm.fb" -> p.feedback * 100f
                "fm.sweep" -> p.pitchSweepSemi
                "fm.noise" -> p.noiseMix * 100f
                "fm.drive" -> p.drive * 100f
                "fm.punch" -> p.transientPunch * 100f
                "fm.fenv" -> p.filterEnvSemi
                "fm.shell" -> (p.snareShellGain ?: 0.66f) * 100f
                "fm.wire" -> (p.snareWireGain ?: 1f) * 100f
                else -> 0f
            }
        }
        pad.hybridPatch?.let { p ->
            return when (id) {
                "pitch" -> p.baseHz
                "decay" -> p.decayMs
                "tone" -> p.toneHz
                "hyb.sweep" -> p.pitchEnvSemis
                "hyb.comb" -> p.combMix * 100f
                "hyb.fmrat" -> p.fmRatio
                "hyb.body" -> p.bodyMix * 100f
                "hyb.atk" -> p.attackMix * 100f
                "hyb.noise" -> p.noiseMix * 100f
                "hyb.q" -> p.filterQ
                "hyb.grit" -> p.grit * 100f
                "hyb.fenv" -> p.filterEnvSemi
                "hyb.micro" -> p.microDelayMs
                else -> 0f
            }
        }
        pad.modalPatch?.let { p ->
            return when (id) {
                "pitch" -> p.fundamentalHz
                "decay" -> p.decayMs
                "tone" -> p.toneHz
                "mdl.hard" -> p.malletHardness * 100f
                "mdl.bend" -> p.pitchBendSemi
                "mdl.q" -> p.resonanceQ
                "mdl.damp" -> p.damping * 100f
                "mdl.drive" -> p.drive * 100f
                "mdl.wire" -> p.wireMix * 100f
                "mdl.shell" -> p.shellRoomMix * 100f
                "mdl.stiff" -> p.stiffness
                "mdl.pos" -> p.strikePosition * 100f
                "mdl.wgmix" -> p.waveguideMix * 100f
                else -> 0f
            }
        }
        pad.additivePatch?.let { p ->
            return when (id) {
                "pitch" -> p.fundamentalHz
                "decay" -> p.decayMs
                "tone" -> p.toneHz
                "add.sweep" -> p.pitchSweepSemi
                "add.parts" -> p.partialCount.toFloat()
                "add.stretch" -> p.harmonicStretch
                "add.tilt" -> p.spectralTilt * 100f
                "add.drive" -> p.drive * 100f
                "add.noise" -> p.noiseMix * 100f
                "add.odev" -> p.oddEvenBalance
                "add.frm" -> p.formantDepth * 100f
                "add.comb" -> p.combDepth * 100f
                "add.bloom" -> p.partialBloomMs
                "add.phase" -> p.phaseCoupling * 100f
                "add.shift" -> p.spectralShiftHz
                "add.hard" -> p.malletHardness * 100f
                else -> 0f
            }
        }
        pad.chipPatch?.let { p ->
            return when (id) {
                "pitch" -> p.baseHz
                "decay" -> p.decayMs
                "tone" -> p.toneHz
                "chp.sweep" -> p.pitchSweepSemi
                "chp.noise" -> p.noiseMix * 100f
                "chp.res" -> p.resonance
                "chp.fenv" -> p.filterEnvSemi
                "chp.pdec" -> p.pitchDecayMs
                "chp.attack" -> p.attackMs
                "chp.ring" -> p.ringModRatio
                "chp.lfsr" -> p.lfsrRateHz
                "chp.level" -> p.level * 100f
                "chp.punch" -> p.transientPunch * 100f
                "chp.clock" -> p.tickRateHz
                "chp.bits" -> p.bitDepth.toFloat()
                "chp.arp" -> when {
                    p.arpSemitones.contentEquals(intArrayOf(0, 7, 12)) -> 1f
                    p.arpSemitones.contentEquals(intArrayOf(0, 3, 7)) -> 2f
                    p.arpSemitones.contentEquals(intArrayOf(0, 4, 7)) -> 3f
                    p.arpSemitones.contentEquals(intArrayOf(0, 12)) -> 4f
                    else -> 0f
                }
                "chp.duty" -> if (p.dutyCycleEnd >= 0f) p.dutyCycleEnd * 100f else 50f
                else -> 0f
            }
        }
        pad.percPatch?.let { p ->
            return when (id) {
                "pitch" -> p.carrierHz
                "decay" -> p.decayMs
                "tone" -> p.toneHz
                "lat.beads" -> p.beadDensity * 100f
                "lat.slap" -> p.slapSnap * 100f
                "lat.cavmix" -> p.cavityMix * 100f
                "lat.cavhz" -> p.cavityHz
                "lat.squeeze" -> p.squeezeSemi
                "lat.q" -> p.resonanceQ
                "lat.drive" -> p.drive * 100f
                else -> 0f
            }
        }
        pad.membranePatch?.let { p ->
            return when (id) {
                "pitch" -> p.fundamentalHz
                "decay" -> p.decayMs
                "tone" -> p.cutoffHz
                "prc.roll" -> p.rollStrength * 100f
                "prc.rspc" -> p.rollSpacingMs
                "prc.shell" -> p.shellResonance * 100f
                "prc.hard" -> p.malletHardness * 100f
                "prc.drive" -> p.drive * 100f
                "prc.wire" -> p.wireBuzz * 100f
                "prc.rad" -> p.strikeRadius * 100f
                "prc.syahi" -> p.syahiHarmonic * 100f
                "prc.bloom" -> p.tensionBloom * 100f
                "prc.q" -> p.resonanceQ
                else -> 0f
            }
        }
        pad.africanPercPatch?.let { p ->
            return when (id) {
                "pitch" -> p.fundamentalHz
                "decay" -> p.decayMs
                "tone" -> p.cutoffHz
                "afr.rattle" -> p.rattleDensity * 100f
                "afr.buzz" -> p.buzzAmount * 100f
                "afr.cavmix" -> p.cavityMix * 100f
                "afr.cavhz" -> p.cavityHz
                "afr.bend" -> p.pitchBendSemi
                "afr.bms" -> p.pitchBendMs
                "afr.q" -> p.resonanceQ
                "afr.drive" -> p.drive * 100f
                else -> 0f
            }
        }
        pad.asianPercPatch?.let { p ->
            return when (id) {
                "pitch" -> p.fundamentalHz
                "decay" -> p.decayMs
                "tone" -> p.cutoffHz
                "asi.ombak" -> p.ombakBeatHz
                "asi.bright" -> p.brightness * 100f
                "asi.barrel" -> p.barrelResonance * 100f
                "asi.q" -> p.resonanceQ
                "asi.drive" -> p.drive * 100f
                "asi.glide" -> p.pitchGlideSemi
                "asi.glms" -> p.pitchGlideMs
                else -> 0f
            }
        }
        pad.malletPatch?.let { p ->
            return when (id) {
                "pitch" -> p.fundamentalHz
                "decay" -> p.decayT60Ms
                "tone" -> p.toneHz
                "mlt.motor" -> p.motorSettingHz
                "mlt.mdep" -> p.motorSettingDepth * 100f
                "mlt.hard" -> p.malletHardness * 100f
                "mlt.pos" -> p.strikePosition * 100f
                "mlt.resmix" -> p.resonatorMix * 100f
                "mlt.resq" -> p.resonatorQ
                "mlt.buzz" -> p.buzzAmount * 100f
                "mlt.damp" -> p.woodDamping * 100f
                else -> 0f
            }
        }
        pad.skankPatch?.let { p ->
            return when (id) {
                "sk.root" -> p.rootMidi.toFloat()
                "sk.voic" -> p.voicing.toFloat()
                "sk.strum" -> p.strumMs
                "decay" -> p.decayMs
                "tone" -> p.toneHz
                "drive" -> p.drive * 100f
                "sk.inv" -> p.inversion.toFloat()
                "sk.brgt" -> p.brightness * 100f
                else -> 0f
            }
        }
        pad.sfxPatch?.let { p ->
            return when (id) {
                "sfx.f0" -> p.freqHz
                "sfx.f1" -> p.endFreqHz
                "decay" -> p.decayMs
                "sfx.rate" -> p.lfoRateHz
                "sfx.dep" -> p.lfoDepth * 100f
                "tone" -> p.toneHz
                "sfx.res" -> p.resonance * 100f
                "drive" -> p.drive * 100f
                else -> 0f
            }
        }
        pad.arcadePatch?.let { p ->
            return when (id) {
                "arc.f0" -> p.freqHz
                "decay" -> p.decayMs
                "arc.arp" -> p.arpRateHz
                "arc.duty" -> p.duty * 100f
                "arc.bits" -> p.bits.toFloat()
                "tone" -> p.toneHz
                "arc.nois" -> p.noiseMix * 100f
                "drive" -> p.drive * 100f
                else -> 0f
            }
        }
        pad.glitchPatch?.let { p ->
            return when (id) {
                "glt.f0" -> p.freqHz
                "decay" -> p.decayMs
                "glt.rate" -> p.rateHz
                "glt.crsh" -> p.crush * 100f
                "glt.bits" -> p.bits.toFloat()
                "tone" -> p.toneHz
                "glt.nois" -> p.noiseMix * 100f
                "drive" -> p.drive * 100f
                else -> 0f
            }
        }
        pad.vintageDrumPatch?.let { p ->
            val isBits = Sp12SynthBank.contains(p.presetId) || Tr626SynthBank.contains(p.presetId)
            return when (id) {
                "old.pitch" -> p.pitchSemitones
                "old.decay" -> p.decayScale * 100f
                "old.tone" -> p.toneScale * 100f
                "old.drive" -> p.drive * 100f
                "old.punch" -> p.transientPunch * 100f
                "old.res" -> p.resonance * 100f
                "old.a" -> if (isBits) 12f - p.characterA * 6f else p.characterA * 100f
                "old.b" -> p.characterB * 100f
                else -> 0f
            }
        }
        return 0f
    }

    private fun isFmIndexSpec(id: String): Boolean = id == "fm.mod1" || id == "fm.mod2" || id == "fm.op4"

    private fun toNormalized(value: Float, spec: SynthKnobSpec): Float {
        if (!value.isFinite()) return 0f
        val clamped = value.coerceIn(spec.min, spec.max)
        if (spec.logScale && spec.min > 0f && spec.max > spec.min) {
            return (ln(clamped / spec.min) / ln(spec.max / spec.min)).coerceIn(0f, 1f)
        }
        val span = spec.max - spec.min
        if (spec.id == "808.glide") return kotlin.math.sqrt(clamped / spec.max)
        if (isFmIndexSpec(spec.id) && span > 0f) {
            return Math.pow(((clamped - spec.min) / span).toDouble().coerceIn(0.0, 1.0), 1.0 / 1.6).toFloat().coerceIn(0f, 1f)
        }
        return if (span > 0f) ((clamped - spec.min) / span).coerceIn(0f, 1f) else 0f
    }

    private fun fromNormalized(normalized: Float, spec: SynthKnobSpec): Float {
        val n = if (normalized.isFinite()) normalized.coerceIn(0f, 1f) else 0f
        val raw = if (spec.id == "808.glide") n * n * spec.max
        else if (isFmIndexSpec(spec.id)) spec.min + Math.pow(n.toDouble(), 1.6).toFloat() * (spec.max - spec.min)
        else if (spec.logScale && spec.min > 0f && spec.max > spec.min) {
            spec.min * exp(n * ln(spec.max / spec.min))
        } else {
            spec.min + n * (spec.max - spec.min)
        }
        if (!raw.isFinite()) return spec.min
        return if (spec.isInt) raw.roundToInt().toFloat().coerceIn(spec.min, spec.max) else raw.coerceIn(spec.min, spec.max)
    }

    fun readNormalized(pad: KitPad, spec: SynthKnobSpec): Float = toNormalized(readRaw(pad, spec.id), spec)

    /** Compact value formatted specifically to sit cleanly inside the circular rotary gauge. */
    /** Return a note only for an oscillator pitch, never a filter frequency. */
    fun pitchNote(normalized: Float, spec: SynthKnobSpec): String? {
        if (spec.id != "pitch" || spec.unit != "Hz" || !normalized.isFinite()) return null
        val hz = fromNormalized(normalized.coerceIn(0f, 1f), spec)
        if (!hz.isFinite() || hz <= 0f) return null
        val midi = (69.0 + 12.0 * kotlin.math.log2(hz / 440.0)).roundToInt()
        return if (midi in 0..127) Sub808Synth.noteName(midi) else null
    }

    fun formatValue(pad: KitPad, spec: SynthKnobSpec): String =
        formatRaw(readRaw(pad, spec.id), spec)

    fun formatNormalized(normalized: Float, spec: SynthKnobSpec): String =
        formatRaw(fromNormalized(normalized, spec), spec)

    private fun formatRaw(raw: Float, spec: SynthKnobSpec): String {
        val v = if (raw.isFinite()) raw.coerceIn(spec.min, spec.max) else spec.min
        if (spec.isNote) return Sub808Synth.noteName(v.roundToInt())
        if (spec.isInt) return when (spec.unit) {
            "b" -> "${v.roundToInt()}b"
            "arp" -> when (v.roundToInt()) {
                1 -> "5TH"
                2 -> "MIN"
                3 -> "MAJ"
                4 -> "OCT"
                else -> "OFF"
            }
            "skvoic" -> ReggaeSkankSynth.VOICING_NAMES.getOrElse(v.roundToInt()) { "MIN" }
            "skinv" -> when (v.roundToInt()) {
                1 -> "1ST"
                2 -> "2ND"
                else -> "ROOT"
            }
            else -> "${v.roundToInt()}"
        }
        return when (spec.unit) {
            "Hz" -> when {
                v >= 1000f -> "%.2fk".format(Locale.ROOT, v / 1000f)
                v < 10f -> "%.2f".format(Locale.ROOT, v)
                v < 100f -> "%.1f".format(Locale.ROOT, v)
                else -> "${v.roundToInt()}"
            }
            "ms" -> when {
                v >= 1000f -> "%.1fs".format(Locale.ROOT, v / 1000f)
                v < 10f -> "%.1f".format(Locale.ROOT, v)
                else -> "${v.roundToInt()}"
            }
            "%" -> {
                val n = v.roundToInt()
                if (spec.bipolar && n > 0) "+$n" else "$n"
            }
            "st" -> {
                val n = v.roundToInt()
                if (n > 0) "+$n" else "$n"
            }
            "ct" -> "${v.roundToInt()}ct"
            "Q" -> "%.1f".format(Locale.ROOT, v)
            else -> {
                if (spec.max <= 0.2f) "%.2f".format(Locale.ROOT, v)
                else if (spec.bipolar && v >= 0.01f) "+%.1f".format(Locale.ROOT, v)
                else "%.1f".format(Locale.ROOT, v)
            }
        }
    }

    /** Returns the default/reset normalized value (zero for bipolar, midpoint for unipolar). */
    fun defaultNormalized(spec: SynthKnobSpec): Float = if (spec.bipolar) toNormalized(0f, spec) else 0.5f

    /** Applies a normalized [0f..1f] value for [specId] directly onto the matching patch field. */
    fun applyNormalized(pad: KitPad, specId: String, normalized: Float, coupleDependent: Boolean = true): KitPad {
        if (!normalized.isFinite()) return pad
        val spec = knobsForPad(pad).firstOrNull { it.id == specId } ?: return pad
        val value = fromNormalized(normalized, spec)
        pad.drumPatch?.let { p ->
            val q = when (specId) {
                "pitch" -> p.copy(pitchHz = value)
                "decay" -> p.copy(
                    decayMs = value,
                    noiseDecayMs = if (coupleDependent && p.noiseDecayMs > 0f && p.decayMs > 0f) p.noiseDecayMs * (value / p.decayMs) else p.noiseDecayMs
                )
                "tone" -> p.copy(toneHz = value)
                "va.sweep" -> p.copy(sweep = value / 100f)
                "va.pdec" -> p.copy(pitchDecayMs = value)
                "va.drive" -> p.copy(drive = value / if (p.rhythmModel == VaRhythmModel.TR606) 115f else 100f)
                "va.bridge" -> p.copy(bridgeMix = value / 100f)
                "va.attack" -> p.copy(attackMs = value)
                "va.res" -> p.copy(resonance = value)
                "va.snappy" -> p.copy(snareSnappy = value / 100f)
                "va.noise" -> p.copy(noise = value / if (p.rhythmModel == VaRhythmModel.TR606) 115f else 100f)
                "va.color" -> p.copy(noiseColorQ = value)
                "va.spread" -> p.copy(clapSpreadMs = value)
                "va.punch" -> p.copy(transientPunch = value / 100f)
                "va.bell" -> p.copy(bellRatio = value)
                "va.damp" -> p.copy(bellDamping = value / 100f)
                "va.click" -> p.copy(
                    clickLevel = value / 100f,
                    clickType = if (value > 0f && p.clickType == Sub808Click.NONE) Sub808Click.ANALOG_TICK else p.clickType
                )
                "va.fenv" -> p.copy(filterEnvSemi = value)
                "va.ndec" -> p.copy(noiseDecayMs = value)
                else -> p
            }.validated()
            return pad.copy(drumPatch = q, pcm = ShortArray(0), stereoPcm = null, preserveRenderedAudio = false)
        }
        pad.sub808Patch?.let { p ->
            val q = when (specId) {
                "pitch" -> {
                    val newRoot = value.roundToInt().coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
                    val delta = newRoot - p.rootNote
                    p.copy(
                        rootNote = newRoot,
                        glideFromNote = p.glideFromNote?.let { (it + delta).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE) }
                    )
                }
                "decay" -> p.copy(decayMs = value)
                "tone" -> p.copy(toneHz = value)
                "808.punch" -> p.copy(punchSemi = value)
                "808.drive" -> p.copy(drive = value / 100f)
                "808.sub" -> p.copy(subOsc = value / 100f)
                "808.res" -> p.copy(resonance = value)
                "808.wave" -> p.copy(waveShapeMix = value / 100f)
                "808.glide" -> p.copy(glideMs = value)
                "808.accent" -> p.copy(accent = value / 100f)
                "808.unison" -> p.copy(detuneCents = value)
                "808.harm2" -> p.copy(secondHarmonic = value / 100f)
                else -> p
            }.validated()
            val updatedName = if (specId == "pitch" && q.rootNote != p.rootNote) {
                val oldRootName = Sub808Synth.noteName(p.rootNote)
                val newRootName = Sub808Synth.noteName(q.rootNote)
                val og = p.glideFromNote
                val ng = q.glideFromNote
                if (og != null && ng != null) {
                    pad.name.replace(
                        "${Sub808Synth.noteName(og)}>$oldRootName",
                        "${Sub808Synth.noteName(ng)}>$newRootName"
                    )
                } else {
                    pad.name.replace(oldRootName, newRootName)
                }
            } else pad.name
            return pad.copy(name = updatedName, sub808Patch = q, pcm = ShortArray(0), preserveRenderedAudio = false)
        }
        pad.fmPatch?.let { p ->
            fun promoteForSnareGain(base: FmDrumPatch): FmDrumPatch =
                if (base.refined) base else base.copy(
                    renderVersion = FmDrumSynth.REFINED_VERSION,
                    filterStages = if (base.filterStages > 0) base.filterStages
                    else if (base.resonance > 1.65f || kotlin.math.abs(base.filterEnvSemi) > 8f) 2 else 1
                )
            val q = when (specId) {
                "pitch" -> p.copy(
                    carrierHz = value,
                    metalBaseHz = if (coupleDependent && p.metalBaseHz > 0f && p.carrierHz > 0f &&
                        (p.voice == DrumVoice.CLOSED_HAT || p.voice == DrumVoice.OPEN_HAT)
                    ) (p.metalBaseHz * (value / p.carrierHz)).coerceIn(800f, 3500f) else p.metalBaseHz
                )
                "decay" -> p.copy(
                    decayMs = value,
                    noiseDecayMs = if (coupleDependent && p.noiseDecayMs > 0f && p.decayMs > 0f)
                        (p.noiseDecayMs * (value / p.decayMs)).coerceIn(5f, 1400f) else p.noiseDecayMs
                )
                "tone" -> p.copy(toneHz = value)
                "fm.mod1" -> p.copy(mod1Index = value)
                "fm.mod2" -> p.copy(mod2Index = value)
                "fm.op4" -> p.copy(op4Index = value)
                "fm.fb" -> p.copy(feedback = value / 100f)
                "fm.sweep" -> p.copy(pitchSweepSemi = value)
                "fm.noise" -> p.copy(noiseMix = value / 100f)
                "fm.drive" -> p.copy(drive = value / 100f)
                "fm.punch" -> p.copy(transientPunch = value / 100f)
                "fm.fenv" -> p.copy(filterEnvSemi = value)
                "fm.shell" -> promoteForSnareGain(p).copy(snareShellGain = value / 100f)
                "fm.wire" -> promoteForSnareGain(p).copy(snareWireGain = value / 100f)
                else -> p
            }.validated()
            val updatedName = if (specId == "pitch") {
                val midi = (69.0 + 12.0 * kotlin.math.log2(q.carrierHz.toDouble().coerceAtLeast(1.0) / 440.0)).roundToInt().coerceIn(0, 127)
                val note = Sub808Synth.noteName(midi)
                when {
                    pad.name.startsWith("FM Kick ") -> "FM Kick $note"
                    pad.name.startsWith("FMKick ") -> "FMKick $note"
                    pad.name.startsWith("FM Log ") -> "FM Log $note"
                    pad.name.startsWith("FMLog ") -> "FMLog $note"
                    else -> pad.name
                }
            } else pad.name
            return pad.copy(name = updatedName, fmPatch = q, pcm = ShortArray(0), stereoPcm = null, preserveRenderedAudio = false)
        }
        pad.hybridPatch?.let { p ->
            val q = when (specId) {
                "pitch" -> p.copy(baseHz = value.coerceIn(28f, 14000f))
                "decay" -> p.copy(decayMs = value.coerceIn(20f, 2400f))
                "tone" -> p.copy(toneHz = value.coerceIn(120f, 19000f))
                "hyb.sweep" -> p.copy(pitchEnvSemis = value.coerceIn(0f, 48f))
                "hyb.comb" -> p.copy(combMix = (value / 100f).coerceIn(0f, 1f))
                "hyb.fmrat" -> p.copy(fmRatio = value.coerceIn(0.5f, 9.5f))
                "hyb.body" -> p.copy(bodyMix = (value / 100f).coerceIn(0f, 1f))
                "hyb.atk" -> p.copy(attackMix = (value / 100f).coerceIn(0f, 1f))
                "hyb.noise" -> p.copy(noiseMix = (value / 100f).coerceIn(0f, 1f))
                "hyb.q" -> p.copy(filterQ = value.coerceIn(0.5f, 6.5f))
                "hyb.grit" -> p.copy(grit = (value / 100f).coerceIn(0f, 1f))
                "hyb.fenv" -> p.copy(filterEnvSemi = value.coerceIn(-36f, 48f))
                "hyb.micro" -> p.copy(microDelayMs = value.coerceIn(0f, 18f))
                else -> return pad
            }.validated()
            return pad.copy(hybridPatch = q, pcm = ShortArray(0), stereoPcm = null, preserveRenderedAudio = false)
        }
        pad.modalPatch?.let { p ->
            val q = when (specId) {
                "pitch" -> p.copy(fundamentalHz = value)
                "decay" -> p.copy(decayMs = value)
                "tone" -> p.copy(toneHz = value)
                "mdl.hard" -> p.copy(malletHardness = value / 100f)
                "mdl.bend" -> p.copy(pitchBendSemi = value)
                "mdl.q" -> p.copy(resonanceQ = value)
                "mdl.damp" -> p.copy(damping = value / 100f)
                "mdl.drive" -> p.copy(drive = value / 100f)
                "mdl.wire" -> p.copy(wireMix = value / 100f)
                "mdl.shell" -> p.copy(shellRoomMix = value / 100f)
                "mdl.stiff" -> p.copy(stiffness = value)
                "mdl.pos" -> p.copy(strikePosition = value / 100f)
                "mdl.wgmix" -> p.copy(waveguideMix = value / 100f)
                else -> p
            }.validated()
            return pad.copy(modalPatch = q, pcm = ShortArray(0), preserveRenderedAudio = false)
        }
        pad.additivePatch?.let { p ->
            val q = when (specId) {
                "pitch" -> p.copy(fundamentalHz = value)
                "decay" -> p.copy(decayMs = value)
                "tone" -> p.copy(toneHz = value)
                "add.sweep" -> p.copy(pitchSweepSemi = value)
                "add.parts" -> p.copy(partialCount = value.roundToInt())
                "add.stretch" -> p.copy(harmonicStretch = value)
                "add.tilt" -> p.copy(spectralTilt = value / 100f)
                "add.drive" -> p.copy(drive = value / 100f)
                "add.noise" -> p.copy(noiseMix = value / 100f)
                "add.odev" -> p.copy(oddEvenBalance = value)
                "add.frm" -> p.copy(formantDepth = value / 100f)
                "add.comb" -> p.copy(combDepth = value / 100f)
                "add.bloom" -> p.copy(partialBloomMs = value)
                "add.phase" -> p.copy(phaseCoupling = value / 100f)
                "add.shift" -> p.copy(spectralShiftHz = value)
                "add.hard" -> p.copy(malletHardness = value / 100f)
                else -> p
            }.validated()
            return pad.copy(additivePatch = q, pcm = ShortArray(0), preserveRenderedAudio = false)
        }
        pad.chipPatch?.let { p ->
            val q = when (specId) {
                "pitch" -> p.copy(baseHz = value)
                "decay" -> p.copy(decayMs = value)
                "tone" -> p.copy(toneHz = value)
                "chp.sweep" -> p.copy(pitchSweepSemi = value)
                "chp.noise" -> p.copy(noiseMix = value / 100f)
                "chp.res" -> p.copy(resonance = value)
                "chp.fenv" -> p.copy(filterEnvSemi = value)
                "chp.pdec" -> p.copy(pitchDecayMs = value)
                "chp.attack" -> p.copy(attackMs = value)
                "chp.ring" -> p.copy(ringModRatio = value)
                "chp.lfsr" -> p.copy(lfsrRateHz = value)
                "chp.level" -> p.copy(level = value / 100f)
                "chp.punch" -> p.copy(transientPunch = value / 100f)
                "chp.clock" -> p.copy(tickRateHz = value)
                "chp.bits" -> p.copy(bitDepth = value.roundToInt())
                "chp.arp" -> p.copy(arpSemitones = when (value.roundToInt()) {
                    1 -> intArrayOf(0, 7, 12)
                    2 -> intArrayOf(0, 3, 7)
                    3 -> intArrayOf(0, 4, 7)
                    4 -> intArrayOf(0, 12)
                    else -> intArrayOf(0)
                })
                "chp.duty" -> p.copy(dutyCycleEnd = value / 100f)
                else -> p
            }.validated()
            return pad.copy(chipPatch = q, pcm = ShortArray(0), preserveRenderedAudio = false)
        }
        pad.percPatch?.let { p ->
            val ratio = if (specId == "pitch" && p.carrierHz > 0f) value / p.carrierHz else 1f
            val q = when (specId) {
                "pitch" -> p.copy(carrierHz = value, cavityHz = p.cavityHz * ratio)
                "decay" -> p.copy(decayMs = value)
                "tone" -> p.copy(toneHz = value)
                "lat.beads" -> p.copy(beadDensity = value / 100f)
                "lat.slap" -> p.copy(slapSnap = value / 100f)
                "lat.cavmix" -> p.copy(cavityMix = value / 100f)
                "lat.cavhz" -> p.copy(cavityHz = value)
                "lat.squeeze" -> p.copy(squeezeSemi = value)
                "lat.q" -> p.copy(resonanceQ = value)
                "lat.drive" -> p.copy(drive = value / 100f)
                else -> p
            }.validated()
            return pad.copy(percPatch = q, pcm = ShortArray(0), preserveRenderedAudio = false)
        }
        pad.membranePatch?.let { p ->
            val q = when (specId) {
                "pitch" -> p.copy(fundamentalHz = value)
                "decay" -> p.copy(
                    decayMs = value,
                    wireDecayMs = if (p.wireDecayMs > 0f && p.decayMs > 0f) p.wireDecayMs * (value / p.decayMs) else p.wireDecayMs
                )
                "tone" -> p.copy(cutoffHz = value)
                "prc.roll" -> p.copy(rollStrength = value / 100f)
                "prc.rspc" -> p.copy(rollSpacingMs = value)
                "prc.shell" -> p.copy(shellResonance = value / 100f)
                "prc.hard" -> p.copy(malletHardness = value / 100f)
                "prc.drive" -> p.copy(drive = value / 100f)
                "prc.wire" -> p.copy(wireBuzz = value / 100f)
                "prc.rad" -> p.copy(strikeRadius = value / 100f)
                "prc.syahi" -> p.copy(syahiHarmonic = value / 100f)
                "prc.bloom" -> p.copy(tensionBloom = value / 100f)
                "prc.q" -> p.copy(resonanceQ = value)
                else -> p
            }.validated()
            return pad.copy(membranePatch = q, pcm = ShortArray(0), preserveRenderedAudio = false)
        }
        pad.africanPercPatch?.let { p ->
            val ratio = if (specId == "pitch" && p.fundamentalHz > 0f) value / p.fundamentalHz else 1f
            val q = when (specId) {
                "pitch" -> p.copy(fundamentalHz = value, cavityHz = p.cavityHz * ratio)
                "decay" -> p.copy(decayMs = value)
                "tone" -> p.copy(cutoffHz = value)
                "afr.rattle" -> p.copy(rattleDensity = value / 100f)
                "afr.buzz" -> p.copy(buzzAmount = value / 100f)
                "afr.cavmix" -> p.copy(cavityMix = value / 100f)
                "afr.cavhz" -> p.copy(cavityHz = value)
                "afr.bend" -> p.copy(pitchBendSemi = value)
                "afr.bms" -> p.copy(pitchBendMs = value)
                "afr.q" -> p.copy(resonanceQ = value)
                "afr.drive" -> p.copy(drive = value / 100f)
                else -> p
            }.validated()
            return pad.copy(africanPercPatch = q, pcm = ShortArray(0), preserveRenderedAudio = false)
        }
        pad.asianPercPatch?.let { p ->
            val q = when (specId) {
                "pitch" -> p.copy(fundamentalHz = value)
                "decay" -> p.copy(decayMs = value)
                "tone" -> p.copy(cutoffHz = value)
                "asi.ombak" -> p.copy(ombakBeatHz = value)
                "asi.bright" -> p.copy(brightness = value / 100f)
                "asi.barrel" -> p.copy(barrelResonance = value / 100f)
                "asi.q" -> p.copy(resonanceQ = value)
                "asi.drive" -> p.copy(drive = value / 100f)
                "asi.glide" -> p.copy(pitchGlideSemi = value)
                "asi.glms" -> p.copy(pitchGlideMs = value)
                else -> p
            }.validated()
            return pad.copy(asianPercPatch = q, pcm = ShortArray(0), preserveRenderedAudio = false)
        }
        pad.malletPatch?.let { p ->
            if (specId == "mlt.motor" && p.articulation == MalletArticulation.DEAD_STROKE) return pad
            if (specId == "mlt.mdep" && p.motorHz <= 0f) return pad
            if (specId == "mlt.buzz" && !p.buzzControlAvailable) return pad
            val q = when (specId) {
                "pitch" -> {
                    val ratio = if (p.fundamentalHz > 0f) value / p.fundamentalHz else 1f
                    p.copy(
                        fundamentalHz = value,
                        lowerBarHz = p.lowerBarHz * ratio,
                        upperBarHz = p.upperBarHz * ratio
                    )
                }
                "decay" -> p.copy(decayMs = value / p.decayFactor)
                "tone" -> p.copy(toneHz = value)
                "mlt.motor" -> p.copy(
                    vibMotorHz = value
                )
                "mlt.mdep" -> p.copy(
                    vibMotorHz = p.motorSettingHz,
                    vibMotorDepth = value / 100f
                )
                "mlt.hard" -> p.copy(malletHardness = value / 100f)
                "mlt.pos" -> p.copy(strikePosition = value / 100f)
                "mlt.resmix" -> p.copy(resonatorMix = value / 100f)
                "mlt.resq" -> p.copy(resonatorQ = value)
                "mlt.buzz" -> p.copy(buzzAmount = value / 100f)
                "mlt.damp" -> p.copy(woodDamping = value / 100f)
                else -> p
            }.validated()
            val name = if (specId == "pitch") p.retunedName(pad.name, q.fundamentalHz) else pad.name
            return pad.copy(name = name, malletPatch = q, pcm = ShortArray(0), stereoPcm = null, preserveRenderedAudio = false)
        }
        pad.skankPatch?.let { p ->
            val q = when (specId) {
                "sk.root" -> p.copy(rootMidi = value.roundToInt())
                "sk.voic" -> p.copy(voicing = value.roundToInt())
                "sk.strum" -> p.copy(strumMs = value)
                "decay" -> p.copy(decayMs = value)
                "tone" -> p.copy(toneHz = value)
                "drive" -> p.copy(drive = value / 100f)
                "sk.inv" -> p.copy(inversion = value.roundToInt())
                "sk.brgt" -> p.copy(brightness = value / 100f)
                else -> p
            }.validated()
            val name = if (specId == "sk.root" || specId == "sk.voic") q.formattedName() else pad.name
            return pad.copy(name = name, skankPatch = q, pcm = ShortArray(0), stereoPcm = null, preserveRenderedAudio = false)
        }
        pad.sfxPatch?.let { p ->
            val q = when (specId) {
                "sfx.f0" -> p.copy(freqHz = value)
                "sfx.f1" -> p.copy(endFreqHz = value)
                "decay" -> p.copy(decayMs = value)
                "sfx.rate" -> p.copy(lfoRateHz = value)
                "sfx.dep" -> p.copy(lfoDepth = value / 100f)
                "tone" -> p.copy(toneHz = value)
                "sfx.res" -> p.copy(resonance = value / 100f)
                "drive" -> p.copy(drive = value / 100f)
                else -> p
            }.validated()
            val name = if (specId == "sfx.f0") q.formattedName() else pad.name
            return pad.copy(name = name, sfxPatch = q, pcm = ShortArray(0), stereoPcm = null, preserveRenderedAudio = false)
        }
        pad.arcadePatch?.let { p ->
            val q = when (specId) {
                "arc.f0" -> p.copy(freqHz = value)
                "decay" -> p.copy(decayMs = value)
                "arc.arp" -> p.copy(arpRateHz = value)
                "arc.duty" -> p.copy(duty = value / 100f)
                "arc.bits" -> p.copy(bits = value.roundToInt())
                "tone" -> p.copy(toneHz = value)
                "arc.nois" -> p.copy(noiseMix = value / 100f)
                "drive" -> p.copy(drive = value / 100f)
                else -> p
            }.validated()
            val name = if (specId == "arc.f0") q.formattedName() else pad.name
            return pad.copy(name = name, arcadePatch = q, pcm = ShortArray(0), stereoPcm = null, preserveRenderedAudio = false)
        }
        pad.glitchPatch?.let { p ->
            val q = when (specId) {
                "glt.f0" -> p.copy(freqHz = value)
                "decay" -> p.copy(decayMs = value)
                "glt.rate" -> p.copy(rateHz = value)
                "glt.crsh" -> p.copy(crush = value / 100f)
                "glt.bits" -> p.copy(bits = value.roundToInt())
                "tone" -> p.copy(toneHz = value)
                "glt.nois" -> p.copy(noiseMix = value / 100f)
                "drive" -> p.copy(drive = value / 100f)
                else -> p
            }.validated()
            val name = if (specId == "glt.f0") q.formattedName() else pad.name
            return pad.copy(name = name, glitchPatch = q, pcm = ShortArray(0), stereoPcm = null, preserveRenderedAudio = false)
        }
        pad.vintageDrumPatch?.let { p ->
            val isBits = Sp12SynthBank.contains(p.presetId) || Tr626SynthBank.contains(p.presetId)
            val q = when (specId) {
                "old.pitch" -> p.copy(pitchSemitones = value)
                "old.decay" -> p.copy(decayScale = value / 100f)
                "old.tone" -> p.copy(toneScale = value / 100f)
                "old.drive" -> p.copy(drive = value / 100f)
                "old.punch" -> p.copy(transientPunch = value / 100f)
                "old.res" -> p.copy(resonance = value / 100f)
                "old.a" -> p.copy(characterA = if (isBits) ((12f - value) / 6f).coerceIn(0f, 1f) else value / 100f)
                "old.b" -> p.copy(characterB = value / 100f)
                else -> p
            }.validated()
            return pad.copy(vintageDrumPatch = q, pcm = ShortArray(0), preserveRenderedAudio = false)
        }
        return pad
    }
}
