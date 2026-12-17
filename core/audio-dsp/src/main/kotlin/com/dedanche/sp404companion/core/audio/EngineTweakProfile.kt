package com.dedanche.sp404companion.core.audio

import kotlin.math.roundToInt

enum class EngineTweakKind {
    VA, SUB808, FM, MODAL, ADDITIVE, CHIP, LAT, PRC, AFR, ASI, MALLET, VINTAGE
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
        pad?.additivePatch != null -> EngineTweakKind.ADDITIVE
        pad?.chipPatch != null -> EngineTweakKind.CHIP
        pad?.percPatch != null -> EngineTweakKind.LAT
        pad?.membranePatch != null -> EngineTweakKind.PRC
        pad?.africanPercPatch != null -> EngineTweakKind.AFR
        pad?.asianPercPatch != null -> EngineTweakKind.ASI
        pad?.malletPatch != null -> EngineTweakKind.MALLET
        pad?.vintageDrumPatch != null -> EngineTweakKind.VINTAGE
        else -> EngineTweakKind.VA
    }

    fun parameters(kind: EngineTweakKind): List<EngineTweakParameter> = when (kind) {
        EngineTweakKind.VA -> parameters(listOf(
            Triple("SWEEP", "%", 0f to 100f), Triple("NOISE", "%", 0f to 100f),
            Triple("ATTACK", "ms", 0.1f to 500f), Triple("SNAPPY", "%", 0f to 100f),
            Triple("BRIDGE", "%", 0f to 100f), Triple("FENV", "st", -36f to 48f),
            Triple("COLOR", "Q", 0f to 6f), Triple("Q", "Q", 0.5f to 8f),
            Triple("LEVEL", "%", 15f to 125f)
        ))
        EngineTweakKind.SUB808 -> parameters(listOf(
            Triple("SUB", "%", 0f to 100f), Triple("HARM2", "%", 0f to 100f),
            Triple("HARM3", "%", 0f to 100f), Triple("SHAPE", "%", 0f to 100f),
            Triple("ATTACK", "ms", 0.5f to 500f), Triple("REL", "ms", 10f to 1000f),
            Triple("GLIDE", "ms", 0f to 300f), Triple("GRIT", "%", 0f to 100f),
            Triple("UNISON", "ct", 0f to 40f)
        ))
        EngineTweakKind.FM -> parameters(listOf(
            Triple("MOD1", "", 0f to 12f), Triple("MOD2", "", 0f to 12f),
            Triple("FEEDBACK", "%", 0f to 100f), Triple("NOISE", "%", 0f to 100f),
            Triple("SWEEP", "st", -24f to 42f), Triple("ATTACK", "ms", 0.1f to 30f),
            Triple("OP4", "", 0f to 12f), Triple("PHASE", "deg", 0f to 360f),
            Triple("FIL D", "ms", 5f to 800f)
        ))
        EngineTweakKind.MODAL -> parameters(listOf(
            Triple("Q", "Q", 3f to 140f), Triple("HARD", "%", 0f to 100f),
            Triple("WIRE", "%", 0f to 100f), Triple("WG FB", "", 0.75f to 0.997f),
            Triple("STIFF", "", 0f to 0.15f), Triple("ROOM", "%", 0f to 50f),
            Triple("BEND", "st", -18f to 24f), Triple("POS", "%", 5f to 50f),
            Triple("DAMP", "%", 0f to 100f)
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
            Triple("LEVEL", "%", 15f to 125f)
        ))
        EngineTweakKind.LAT -> parameters(listOf(
            Triple("CAVITY", "%", 0f to 100f), Triple("SNAP", "%", 0f to 100f),
            Triple("DENSITY", "%", 0f to 100f), Triple("SQUEEZE", "st", -24f to 24f),
            Triple("Q", "Q", 0.5f to 12f), Triple("TONE", "Hz", 500f to 16000f),
            Triple("CAV Hz", "Hz", 38f to 1200f), Triple("DRV", "%", 0f to 100f),
            Triple("LEVEL", "%", 15f to 125f)
        ))
        EngineTweakKind.PRC -> parameters(listOf(
            Triple("SHELL", "%", 0f to 100f), Triple("WIRE", "%", 0f to 100f),
            Triple("HARD", "%", 0f to 100f), Triple("BLOOM", "%", 0f to 100f),
            Triple("RADIUS", "%", 5f to 95f), Triple("Q", "Q", 0.5f to 12f),
            Triple("ROLL", "%", 0f to 100f), Triple("CUT", "Hz", 200f to 16000f),
            Triple("LEVEL", "%", 15f to 125f)
        ))
        EngineTweakKind.AFR -> parameters(listOf(
            Triple("BEND", "st", -18f to 18f), Triple("CAVITY", "%", 0f to 100f),
            Triple("BUZZ", "%", 0f to 100f), Triple("RATTLE", "%", 0f to 100f),
            Triple("CAV Hz", "Hz", 38f to 1200f), Triple("CUT", "Hz", 500f to 16000f),
            Triple("Q", "Q", 0.5f to 12f), Triple("DRV", "%", 0f to 100f),
            Triple("LEVEL", "%", 15f to 125f)
        ))
        EngineTweakKind.ASI -> parameters(listOf(
            Triple("OMBAK", "Hz", 0f to 16f), Triple("GLIDE", "st", -24f to 24f),
            Triple("GL D", "ms", 0f to 300f), Triple("BARREL", "%", 0f to 100f),
            Triple("BRIGHT", "%", 0f to 100f), Triple("CUT", "Hz", 500f to 16000f),
            Triple("Q", "Q", 0.5f to 12f), Triple("DRV", "%", 0f to 100f),
            Triple("LEVEL", "%", 15f to 125f)
        ))
        EngineTweakKind.MALLET -> parameters(listOf(
            Triple("HARD", "%", 0f to 100f), Triple("POS", "%", 8f to 50f),
            Triple("RES MIX", "%", 0f to 100f), Triple("RES Q", "Q", 1.5f to 12f),
            Triple("BUZZ", "%", 0f to 100f), Triple("DAMP", "%", 0f to 100f),
            Triple("Q", "Q", 0.1f to 3f), Triple("DETUNE", "", 0.94f to 1.06f),
            Triple("LEVEL", "%", 15f to 125f)
        ))
        EngineTweakKind.VINTAGE -> parameters(listOf(
            Triple("PITCH", "st", -24f to 24f), Triple("DECAY", "X", 0.25f to 3f),
            Triple("TONE", "X", 0.25f to 3f), Triple("DRV", "%", 0f to 100f),
            Triple("PNC", "", -1f to 1f), Triple("RES", "Q", 0.1f to 3f)
        ))
    }

    fun normalized(pad: KitPad?, index: Int): Float {
        val kind = profile(pad)
        val parameter = parameters(kind).getOrNull(index) ?: return 0.5f
        val raw = when (kind) {
            EngineTweakKind.SUB808 -> pad?.sub808Patch?.let {
                listOf(it.subOsc * 100f, it.secondHarmonic * 100f, it.thirdHarmonic * 100f, it.waveShapeMix * 100f,
                    it.attackMs, it.releaseMs, it.glideMs, it.noiseGrit * 100f, it.detuneCents)[index]
            }
            EngineTweakKind.FM -> pad?.fmPatch?.let {
                listOf(it.mod1Index, it.mod2Index, it.feedback * 100f, it.noiseMix * 100f, it.pitchSweepSemi,
                    it.attackMs, it.op4Index, it.phaseStartDeg, it.filterDecayMs)[index]
            }
            EngineTweakKind.MODAL -> pad?.modalPatch?.let {
                listOf(it.resonanceQ, it.malletHardness * 100f, it.wireMix * 100f, it.waveguideFeedback,
                    it.stiffness, it.shellRoomMix * 100f, it.pitchBendSemi, it.strikePosition * 100f, it.damping * 100f)[index]
            }
            EngineTweakKind.ADDITIVE -> pad?.additivePatch?.let {
                listOf(it.partialCount.toFloat(), it.harmonicStretch, it.oddEvenBalance,
                    it.formantDepth * 100f, it.combDepth * 100f, it.noiseMix * 100f, it.phaseCoupling * 100f,
                    it.partialBloomMs, it.spectralShiftHz)[index]
            }
            EngineTweakKind.CHIP -> pad?.chipPatch?.let {
                listOf(it.noiseMix * 100f, it.pitchSweepSemi, it.tickRateHz,
                    it.arpSemitones.firstOrNull()?.toFloat() ?: 0f,
                    if (it.dutyCycleEnd >= 0f) it.dutyCycleEnd * 100f else 50f,
                    it.filterEnvSemi, it.bitDepth.toFloat(), it.lfsrRateHz, it.level * 100f)[index]
            }
            EngineTweakKind.LAT -> pad?.percPatch?.let {
                listOf(it.cavityMix * 100f, it.slapSnap * 100f, it.beadDensity * 100f, it.squeezeSemi, it.resonanceQ,
                    it.toneHz, it.cavityHz, it.drive * 100f, it.level * 100f)[index]
            }
            EngineTweakKind.PRC -> pad?.membranePatch?.let {
                listOf(it.shellResonance * 100f, it.wireBuzz * 100f, it.malletHardness * 100f, it.tensionBloom * 100f,
                    it.strikeRadius * 100f, it.resonanceQ, it.rollStrength * 100f, it.cutoffHz, it.level * 100f)[index]
            }
            EngineTweakKind.AFR -> pad?.africanPercPatch?.let {
                listOf(it.pitchBendSemi, it.cavityMix * 100f, it.buzzAmount * 100f, it.rattleDensity * 100f,
                    it.cavityHz, it.cutoffHz, it.resonanceQ, it.drive * 100f, it.level * 100f)[index]
            }
            EngineTweakKind.ASI -> pad?.asianPercPatch?.let {
                listOf(it.ombakBeatHz, it.pitchGlideSemi, it.pitchGlideMs, it.barrelResonance * 100f,
                    it.brightness * 100f, it.cutoffHz, it.resonanceQ, it.drive * 100f, it.level * 100f)[index]
            }
            EngineTweakKind.MALLET -> pad?.malletPatch?.let {
                listOf(it.malletHardness * 100f, it.strikePosition * 100f, it.resonatorMix * 100f, it.resonatorQ,
                    it.buzzAmount * 100f, it.woodDamping * 100f, it.resonance, it.resonatorDetune, it.level * 100f)[index]
            }
            EngineTweakKind.VINTAGE -> pad?.vintageDrumPatch?.let {
                listOf(it.pitchSemitones, it.decayScale, it.toneScale,
                    it.drive * 100f, it.transientPunch, it.resonance)[index]
            }
            EngineTweakKind.VA -> pad?.drumPatch?.let {
                listOf(it.sweep * 100f, it.noise * 100f, it.attackMs, it.snareSnappy * 100f, it.bridgeMix * 100f,
                    it.filterEnvSemi, it.noiseColorQ, it.resonance, it.level * 100f)[index]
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
            "%" -> "${(value.coerceIn(0f, 100f)).roundToInt()}%"
            "X" -> "%.2f".format(value) + "x"
            "ms" -> "${value.roundToInt()}ms"
            "Hz" -> "${value.roundToInt()}Hz"
            "st" -> "${value.roundToInt()}st"
            "ct" -> "${value.roundToInt()}ct"
            "deg" -> "${value.roundToInt()}°"
            "b" -> "${value.roundToInt()}b"
            "Q" -> "%.1f".format(value)
            "" -> if (kind == EngineTweakKind.MALLET && parameter.label == "DETUNE") "%.3f".format(value) else "%.2f".format(value)
            else -> "${value.roundToInt()}${parameter.unit}"
        }
    }
}
