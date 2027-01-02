package com.dedanche.sp404companion.core.audio

import java.util.Locale
import kotlin.math.roundToInt

enum class EngineTweakKind {
    VA, SUB808, FM, MODAL, HYBRID, ADDITIVE, CHIP, LAT, PRC, AFR, ASI, MALLET, SKANK, SFX, ARCADE, GLITCH, VINTAGE
}

data class EngineTweakParameter(
    val label: String,
    val unit: String,
    val min: Float,
    val max: Float,
    val step: Float,
    val index: Int
)

object EngineTweakRegistry {
    private fun parameters(specs: List<Triple<String, String, Pair<Float, Float>>>): List<EngineTweakParameter> =
        specs.mapIndexed { index, spec ->
            EngineTweakParameter(spec.first, spec.second, spec.third.first, spec.third.second, 0.01f, index)
        }

    fun profile(pad: KitPad?): EngineTweakKind = when {
        pad?.sub808Patch != null -> EngineTweakKind.SUB808
        pad?.fmPatch != null -> EngineTweakKind.FM
        pad?.modalPatch != null -> EngineTweakKind.MODAL
        pad?.hybridPatch != null -> EngineTweakKind.HYBRID
        pad?.additivePatch != null -> EngineTweakKind.ADDITIVE
        pad?.chipPatch != null -> EngineTweakKind.CHIP
        pad?.percPatch != null -> EngineTweakKind.LAT
        pad?.membranePatch != null -> EngineTweakKind.PRC
        pad?.africanPercPatch != null -> EngineTweakKind.AFR
        pad?.asianPercPatch != null -> EngineTweakKind.ASI
        pad?.malletPatch != null -> EngineTweakKind.MALLET
        pad?.skankPatch != null -> EngineTweakKind.SKANK
        pad?.sfxPatch != null -> EngineTweakKind.SFX
        pad?.arcadePatch != null -> EngineTweakKind.ARCADE
        pad?.glitchPatch != null -> EngineTweakKind.GLITCH
        pad?.vintageDrumPatch != null -> EngineTweakKind.VINTAGE
        else -> EngineTweakKind.VA
    }

    fun parameters(kind: EngineTweakKind): List<EngineTweakParameter> = when (kind) {
        EngineTweakKind.VA -> parameters(listOf(
            Triple("SWEEP", "%", 0f to 100f), Triple("NOISE", "%", 0f to 100f),
            Triple("ATTACK", "ms", 0.1f to 30f), Triple("SNAPPY", "%", 0f to 100f),
            Triple("BRIDGE", "%", 0f to 100f), Triple("FENV", "st", -36f to 48f),
            Triple("COLOR", "Q", 0f to 6f), Triple("Q", "Q", 0.5f to 8f),
            Triple("LEVEL", "%", 0f to 100f)
        ))
        EngineTweakKind.SUB808 -> parameters(listOf(
            Triple("SUB", "%", 0f to 100f), Triple("HARM2", "%", 0f to 100f),
            Triple("HARM3", "%", 0f to 100f), Triple("SHAPE", "%", 0f to 100f),
            Triple("ATTACK", "ms", 0.5f to 500f), Triple("REL", "ms", 10f to 1000f),
            Triple("GLIDE", "ms", 0f to 300f), Triple("GRIT", "%", 0f to 100f),
            Triple("UNISON", "ct", 0f to 40f)
        ))
        EngineTweakKind.FM -> parameters(listOf(
            Triple("MOD1", "", 0f to 14f), Triple("MOD2", "", 0f to 14f),
            Triple("FEEDBACK", "%", 0f to 100f), Triple("NOISE", "%", 0f to 100f),
            Triple("SWEEP", "st", -24f to 42f), Triple("ATTACK", "ms", 0.1f to 30f),
            Triple("OP4", "", 0f to 14f), Triple("PHASE", "deg", 0f to 360f),
            Triple("FIL D", "ms", 5f to 800f)
        ))
        EngineTweakKind.MODAL -> parameters(listOf(
            Triple("Q", "Q", 3f to 140f), Triple("HARD", "%", 0f to 100f),
            Triple("WIRE", "%", 0f to 100f), Triple("WG FB", "", 0.75f to 0.997f),
            Triple("STIFF", "", 0f to 0.15f), Triple("ROOM", "%", 0f to 50f),
            Triple("BEND", "st", -18f to 24f), Triple("POS", "%", 5f to 50f),
            Triple("DAMP", "%", 0f to 100f)
        ))
        EngineTweakKind.HYBRID -> parameters(listOf(
            Triple("BODY", "%", 0f to 100f), Triple("ATK", "%", 0f to 100f),
            Triple("NOISE", "%", 0f to 100f), Triple("COMB", "%", 0f to 100f),
            Triple("GRIT", "%", 0f to 100f), Triple("FM IDX", "", 0f to 10f),
            Triple("FM RAT", "", 0.5f to 9.5f), Triple("POCKET", "ms", 0f to 18f),
            Triple("Q", "Q", 0.5f to 6.5f)
        ))
        EngineTweakKind.ADDITIVE -> parameters(listOf(
            Triple("PARTS", "", 4f to 24f), Triple("STRETCH", "", -0.35f to 1.5f),
            Triple("OD/EV", "", -1f to 1f), Triple("FRM", "%", 0f to 100f),
            Triple("COMB", "%", 0f to 100f), Triple("NOISE", "%", 0f to 100f),
            Triple("PHASE", "%", 0f to 100f), Triple("BLOOM", "ms", 0f to 180f),
            Triple("SHIFT", "Hz", -350f to 700f)
        ))
        EngineTweakKind.CHIP -> parameters(listOf(
            Triple("NOISE", "%", 0f to 100f), Triple("SWEEP", "st", -24f to 42f),
            Triple("CLOCK", "Hz", 0f to 240f), Triple("ARP", "st", -24f to 36f),
            Triple("DUTY", "%", 5f to 95f), Triple("FENV", "st", -36f to 48f),
            Triple("BITS", "b", 3f to 8f), Triple("LFSR", "Hz", 300f to 48000f),
            Triple("LEVEL", "%", 0f to 100f)
        ))
        EngineTweakKind.LAT -> parameters(listOf(
            Triple("CAVITY", "%", 0f to 100f), Triple("SNAP", "%", 0f to 100f),
            Triple("DENSITY", "%", 5f to 100f), Triple("SQUEEZE", "st", -14f to 18f),
            Triple("Q", "Q", 0.6f to 5.5f), Triple("TONE", "Hz", 650f to 18500f),
            Triple("CAV Hz", "Hz", 45f to 950f), Triple("DRV", "%", 0f to 100f),
            Triple("LEVEL", "%", 0f to 100f)
        ))
        EngineTweakKind.PRC -> parameters(listOf(
            Triple("SHELL", "%", 0f to 100f), Triple("WIRE", "%", 0f to 100f),
            Triple("HARD", "%", 5f to 100f), Triple("BLOOM", "%", 0f to 100f),
            Triple("RADIUS", "%", 5f to 95f), Triple("Q", "Q", 0.5f to 6f),
            Triple("ROLL", "%", 0f to 100f), Triple("CUT", "Hz", 350f to 16000f),
            Triple("LEVEL", "%", 0f to 100f)
        ))
        EngineTweakKind.AFR -> parameters(listOf(
            Triple("BEND", "st", -18f to 18f), Triple("CAVITY", "%", 0f to 100f),
            Triple("BUZZ", "%", 0f to 100f), Triple("RATTLE", "%", 0f to 100f),
            Triple("CAV Hz", "Hz", 45f to 950f), Triple("CUT", "Hz", 400f to 16000f),
            Triple("Q", "Q", 0.5f to 6f), Triple("DRV", "%", 0f to 100f),
            Triple("LEVEL", "%", 0f to 100f)
        ))
        EngineTweakKind.ASI -> parameters(listOf(
            Triple("OMBAK", "Hz", 0f to 16f), Triple("GLIDE", "st", -16f to 16f),
            Triple("GL D", "ms", 10f to 450f), Triple("BARREL", "%", 0f to 100f),
            Triple("BRIGHT", "%", 5f to 100f), Triple("CUT", "Hz", 350f to 16000f),
            Triple("Q", "Q", 0.5f to 6f), Triple("DRV", "%", 0f to 100f),
            Triple("LEVEL", "%", 0f to 100f)
        ))
        EngineTweakKind.MALLET -> parameters(listOf(
            Triple("HARD", "%", 5f to 100f), Triple("POS", "%", 8f to 50f),
            Triple("RES MIX", "%", 0f to 100f), Triple("RES Q", "Q", 1.5f to 12f),
            Triple("BUZZ", "%", 0f to 100f), Triple("DAMP", "%", 8f to 95f),
            Triple("Q", "Q", 0.5f to 6f), Triple("DETUNE", "", 0.94f to 1.06f),
            Triple("LEVEL", "%", 0f to 100f)
        ))
        EngineTweakKind.SKANK -> parameters(listOf(
            Triple("STRUM", "ms", 0f to 22f), Triple("DECAY", "ms", 32f to 750f),
            Triple("TONE", "Hz", 400f to 9500f), Triple("DRV", "%", 0f to 100f),
            Triple("INV", "skinv", 0f to 2f), Triple("DETUNE", "ct", 0f to 28f),
            Triple("BRIGHT", "%", 5f to 100f), Triple("VOIC", "skvoic", 0f to ReggaeSkankSynth.VOICING_NAMES.lastIndex.toFloat()),
            Triple("LEVEL", "%", 0f to 100f)
        ))
        EngineTweakKind.SFX -> parameters(listOf(
            Triple("START", "Hz", 80f to 6400f), Triple("END", "Hz", 40f to 6400f),
            Triple("DECAY", "ms", 40f to 1800f), Triple("RATE", "Hz", 0.2f to 28f),
            Triple("DEPTH", "%", 0f to 100f), Triple("TONE", "Hz", 350f to 12000f),
            Triple("RES", "%", 0f to 90f), Triple("DRV", "%", 0f to 100f),
            Triple("LEVEL", "%", 8f to 100f)
        ))
        EngineTweakKind.ARCADE -> parameters(listOf(
            Triple("FREQ", "Hz", 65f to 4800f), Triple("DECAY", "ms", 35f to 1600f),
            Triple("ARP", "Hz", 3f to 60f), Triple("DUTY", "%", 12.5f to 75f),
            Triple("BITS", "b", 3f to 12f), Triple("TONE", "Hz", 450f to 14000f),
            Triple("NOISE", "%", 0f to 100f), Triple("DRV", "%", 0f to 100f),
            Triple("LEVEL", "%", 8f to 100f)
        ))
        EngineTweakKind.GLITCH -> parameters(listOf(
            Triple("FREQ", "Hz", 80f to 8000f), Triple("DECAY", "ms", 40f to 1600f),
            Triple("RATE", "Hz", 4f to 90f), Triple("CRUSH", "%", 0f to 100f),
            Triple("BITS", "b", 3f to 12f), Triple("TONE", "Hz", 400f to 14000f),
            Triple("NOISE", "%", 0f to 100f), Triple("DRV", "%", 0f to 100f),
            Triple("LEVEL", "%", 8f to 100f)
        ))
        EngineTweakKind.VINTAGE -> parameters(listOf(
            Triple("PITCH", "st", -12f to 12f), Triple("DECAY", "X", 0.10f to 1f),
            Triple("TONE", "X", 0.25f to 4f), Triple("DRV", "%", 0f to 60f),
            Triple("PNC", "", -1f to 1f), Triple("RES", "Q", -0.5f to 0.5f)
        ))
    }

    fun normalized(pad: KitPad?, index: Int): Float {
        val kind = profile(pad)
        val parameter = parameters(kind).getOrNull(index) ?: return 0.5f
        val raw = when (kind) {
            EngineTweakKind.SUB808 -> pad?.sub808Patch?.let {
                when (index) {
                    0 -> it.subOsc * 100f; 1 -> it.secondHarmonic * 100f; 2 -> it.thirdHarmonic * 100f
                    3 -> it.waveShapeMix * 100f; 4 -> it.attackMs; 5 -> it.releaseMs
                    6 -> it.glideMs; 7 -> it.noiseGrit * 100f; else -> it.detuneCents
                }
            }
            EngineTweakKind.FM -> pad?.fmPatch?.let {
                when (index) {
                    0 -> it.mod1Index; 1 -> it.mod2Index; 2 -> it.feedback * 100f
                    3 -> it.noiseMix * 100f; 4 -> it.pitchSweepSemi; 5 -> it.attackMs
                    6 -> it.op4Index; 7 -> it.phaseStartDeg; else -> it.filterDecayMs
                }
            }
            EngineTweakKind.MODAL -> pad?.modalPatch?.let {
                when (index) {
                    0 -> it.resonanceQ; 1 -> it.malletHardness * 100f; 2 -> it.wireMix * 100f
                    3 -> it.waveguideFeedback; 4 -> it.stiffness; 5 -> it.shellRoomMix * 100f
                    6 -> it.pitchBendSemi; 7 -> it.strikePosition * 100f; else -> it.damping * 100f
                }
            }
            EngineTweakKind.HYBRID -> pad?.hybridPatch?.let {
                when (index) {
                    0 -> it.bodyMix * 100f; 1 -> it.attackMix * 100f; 2 -> it.noiseMix * 100f
                    3 -> it.combMix * 100f; 4 -> it.grit * 100f; 5 -> it.fmIndex
                    6 -> it.fmRatio; 7 -> it.microDelayMs; else -> it.filterQ
                }
            }
            EngineTweakKind.ADDITIVE -> pad?.additivePatch?.let {
                when (index) {
                    0 -> it.partialCount.toFloat(); 1 -> it.harmonicStretch; 2 -> it.oddEvenBalance
                    3 -> it.formantDepth * 100f; 4 -> it.combDepth * 100f; 5 -> it.noiseMix * 100f
                    6 -> it.phaseCoupling * 100f; 7 -> it.partialBloomMs; else -> it.spectralShiftHz
                }
            }
            EngineTweakKind.CHIP -> pad?.chipPatch?.let {
                when (index) {
                    0 -> it.noiseMix * 100f; 1 -> it.pitchSweepSemi; 2 -> it.tickRateHz
                    3 -> it.arpSemitones.getOrElse(1) { 0 }.toFloat()
                    4 -> if (it.dutyCycleEnd >= 0f) it.dutyCycleEnd * 100f else 50f
                    5 -> it.filterEnvSemi; 6 -> it.bitDepth.toFloat(); 7 -> it.lfsrRateHz; else -> it.level * 100f
                }
            }
            EngineTweakKind.LAT -> pad?.percPatch?.let {
                when (index) {
                    0 -> it.cavityMix * 100f; 1 -> it.slapSnap * 100f; 2 -> it.beadDensity * 100f
                    3 -> it.squeezeSemi; 4 -> it.resonanceQ; 5 -> it.toneHz
                    6 -> it.cavityHz; 7 -> it.drive * 100f; else -> it.level * 100f
                }
            }
            EngineTweakKind.PRC -> pad?.membranePatch?.let {
                when (index) {
                    0 -> it.shellResonance * 100f; 1 -> it.wireBuzz * 100f; 2 -> it.malletHardness * 100f
                    3 -> it.tensionBloom * 100f; 4 -> it.strikeRadius * 100f; 5 -> it.resonanceQ
                    6 -> it.rollStrength * 100f; 7 -> it.cutoffHz; else -> it.level * 100f
                }
            }
            EngineTweakKind.AFR -> pad?.africanPercPatch?.let {
                when (index) {
                    0 -> it.pitchBendSemi; 1 -> it.cavityMix * 100f; 2 -> it.buzzAmount * 100f
                    3 -> it.rattleDensity * 100f; 4 -> it.cavityHz; 5 -> it.cutoffHz
                    6 -> it.resonanceQ; 7 -> it.drive * 100f; else -> it.level * 100f
                }
            }
            EngineTweakKind.ASI -> pad?.asianPercPatch?.let {
                when (index) {
                    0 -> it.ombakBeatHz; 1 -> it.pitchGlideSemi; 2 -> it.pitchGlideMs
                    3 -> it.barrelResonance * 100f; 4 -> it.brightness * 100f; 5 -> it.cutoffHz
                    6 -> it.resonanceQ; 7 -> it.drive * 100f; else -> it.level * 100f
                }
            }
            EngineTweakKind.MALLET -> pad?.malletPatch?.let {
                when (index) {
                    0 -> it.malletHardness * 100f; 1 -> it.strikePosition * 100f; 2 -> it.resonatorMix * 100f
                    3 -> it.resonatorQ; 4 -> it.buzzAmount * 100f; 5 -> it.woodDamping * 100f
                    6 -> it.resonance; 7 -> it.resonatorDetune; else -> it.level * 100f
                }
            }
            EngineTweakKind.SKANK -> pad?.skankPatch?.let {
                when (index) {
                    0 -> it.strumMs; 1 -> it.decayMs; 2 -> it.toneHz
                    3 -> it.drive * 100f; 4 -> it.inversion.toFloat(); 5 -> it.detuneCents
                    6 -> it.brightness * 100f; 7 -> it.voicing.toFloat(); else -> it.level * 100f
                }
            }
            EngineTweakKind.SFX -> pad?.sfxPatch?.let {
                when (index) {
                    0 -> it.freqHz; 1 -> it.endFreqHz; 2 -> it.decayMs; 3 -> it.lfoRateHz
                    4 -> it.lfoDepth * 100f; 5 -> it.toneHz; 6 -> it.resonance * 100f
                    7 -> it.drive * 100f; else -> it.level * 100f
                }
            }
            EngineTweakKind.ARCADE -> pad?.arcadePatch?.let {
                when (index) {
                    0 -> it.freqHz; 1 -> it.decayMs; 2 -> it.arpRateHz; 3 -> it.duty * 100f
                    4 -> it.bits.toFloat(); 5 -> it.toneHz; 6 -> it.noiseMix * 100f
                    7 -> it.drive * 100f; else -> it.level * 100f
                }
            }
            EngineTweakKind.GLITCH -> pad?.glitchPatch?.let {
                when (index) {
                    0 -> it.freqHz; 1 -> it.decayMs; 2 -> it.rateHz; 3 -> it.crush * 100f
                    4 -> it.bits.toFloat(); 5 -> it.toneHz; 6 -> it.noiseMix * 100f
                    7 -> it.drive * 100f; else -> it.level * 100f
                }
            }
            EngineTweakKind.VINTAGE -> pad?.vintageDrumPatch?.let {
                when (index) {
                    0 -> it.pitchSemitones; 1 -> it.decayScale; 2 -> it.toneScale
                    3 -> it.drive * 100f; 4 -> it.transientPunch; else -> it.resonance
                }
            }
            EngineTweakKind.VA -> pad?.drumPatch?.let {
                when (index) {
                    0 -> it.sweep * 100f; 1 -> it.noise * 100f; 2 -> it.attackMs
                    3 -> it.snareSnappy * 100f; 4 -> it.bridgeMix * 100f; 5 -> it.filterEnvSemi
                    6 -> it.noiseColorQ; 7 -> it.resonance; else -> it.level * 100f
                }
            }
        } ?: parameter.min
        return ((raw - parameter.min) / (parameter.max - parameter.min)).coerceIn(0f, 1f)
    }

    fun format(pad: KitPad?, index: Int): String {
        val kind = profile(pad)
        val parameter = parameters(kind).getOrNull(index) ?: return ""
        val normalizedValue = normalized(pad, index)
        val value = parameter.min + normalizedValue * (parameter.max - parameter.min)
        return when (parameter.unit) {
            "%" -> "${value.coerceIn(parameter.min, parameter.max).roundToInt()}%"
            "X" -> "%.2f".format(Locale.ROOT, value) + "x"
            "ms" -> "${value.roundToInt()}ms"
            "Hz" -> "${value.roundToInt()}Hz"
            "st" -> "${value.roundToInt()}st"
            "ct" -> "${value.roundToInt()}ct"
            "deg" -> "${value.roundToInt()}°"
            "b" -> "${value.roundToInt()}b"
            "Q" -> "%.1f".format(Locale.ROOT, value)
            "skvoic" -> ReggaeSkankSynth.VOICING_NAMES.getOrElse(value.roundToInt()) { "MIN" }
            "skinv" -> when (value.roundToInt()) {
                1 -> "1ST"
                2 -> "2ND"
                else -> "ROOT"
            }
            "" -> if (kind == EngineTweakKind.MALLET && parameter.label == "DETUNE") "%.3f".format(Locale.ROOT, value) else "%.2f".format(Locale.ROOT, value)
            else -> "${value.roundToInt()}${parameter.unit}"
        }
    }
}
