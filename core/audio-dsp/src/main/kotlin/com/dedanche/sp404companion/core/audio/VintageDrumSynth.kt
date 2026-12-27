package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

enum class VintageMachineGroup(
    val label: String,
    val shortLabel: String
) {
    DMX_SYNTH("DMX (1981)", "DMX SYNTH"),
    LM2_SYNTH("LM2 (1982)", "LM2 SYNTH"),
    DRUMTRAKS_SYNTH("DRUMTRAKS (1984)", "DRUMTRAKS SYNTH"),
    DRUMULATOR_SYNTH("DRUMULATOR (1985)", "DRUMULATOR SYNTH"),
    SP12_SYNTH("SP-12 (1985)", "SP-12 SYNTH"),
    TR606_SYNTH("TR-606 (1981)", "606 SYNTH"),
    TR505_SYNTH("505 (1986)", "505 SYNTH"),
    TR626_SYNTH("626 (1987)", "626 SYNTH"),
    TR707_SYNTH("707 (1985)", "707 SYNTH"),
    TR727_SYNTH("727 (1985)", "727 SYNTH"),
    DDD1_SYNTH("DDD-1 (1986)", "DDD1 SYNTH"),
    HR16_SYNTH("HR-16 (1987)", "HR16 SYNTH"),
    RX5_SYNTH("RX5 (1986)", "RX5 SYNTH")
}

/**
 * Genre / machine bank selector for the `[OLD]` VintageDrumEngine tab inside `[ENG2]`.
 * Synthesized kits are grouped by machine.
 */
enum class VintageDrumGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String,
    val suggestedBpmValue: Int,
    val isModern: Boolean,
    val styleId: Int,
    val machineGroup: VintageMachineGroup?,
    val styleLabel: String
) {
    ANY("Any Vintage Synth", "ANY OLD", "Picks a synthesized vintage kit on each roll", 114, false, 0, null, "Any"),
    DMX_SYNTH("DMX SYNTH — Kit", "DMX SYNTH", "16-pad DMX kit by pure synthesis, calibrated on the DMX bank", 112, false, 0, VintageMachineGroup.DMX_SYNTH, "Kit"),
    LM2_SYNTH("LM2 SYNTH — Kit", "LM2 SYNTH", "16-pad LM2 kit by pure synthesis", 116, false, 0, VintageMachineGroup.LM2_SYNTH, "Kit"),

    // Drumulator (1985) kits
    DRUMULATOR_SYNTH_STOCK("Drumulator SYNTH — Stock Set", "DRUM SYNTH STK", "16-pad Drumulator Stock Set by pure synthesis", 112, false, 0, VintageMachineGroup.DRUMULATOR_SYNTH, "Stock Set"),
    DRUMULATOR_SYNTH_ROCK("Drumulator SYNTH — Rock Drums", "DRUM SYNTH RCK", "16-pad Drumulator Rock Drums by pure synthesis", 112, false, 0, VintageMachineGroup.DRUMULATOR_SYNTH, "Rock Drums"),
    DRUMULATOR_SYNTH_JAZZ("Drumulator SYNTH — Jazz Drums", "DRUM SYNTH JZZ", "16-pad Drumulator Jazz Drums by pure synthesis", 112, false, 0, VintageMachineGroup.DRUMULATOR_SYNTH, "Jazz Drums"),
    DRUMULATOR_SYNTH_ELECTRIC1("Drumulator SYNTH — Electric Set 1", "DRUM SYNTH E1", "16-pad Drumulator Electric Set 1 by pure synthesis", 112, false, 0, VintageMachineGroup.DRUMULATOR_SYNTH, "Electric Set 1"),
    DRUMULATOR_SYNTH_ELECTRIC2("Drumulator SYNTH — Electric Set 2", "DRUM SYNTH E2", "16-pad Drumulator Electric Set 2 by pure synthesis", 112, false, 0, VintageMachineGroup.DRUMULATOR_SYNTH, "Electric Set 2"),
    DRUMULATOR_SYNTH_ALTERNATIVE("Drumulator SYNTH — Alternative Drums", "DRUM SYNTH ALT", "16-pad Drumulator Alternative Drums by pure synthesis", 112, false, 0, VintageMachineGroup.DRUMULATOR_SYNTH, "Alternative Drums"),

    // 606 (1981) analog Drumatix kit
    TR606_SYNTH("606 SYNTH — Kit", "606 SYNTH", "16-pad Roland TR-606 Drumatix analog kit by pure synthesis", 126, false, 0, VintageMachineGroup.TR606_SYNTH, "Kit"),

    // 505 (1986) kit
    TR505_SYNTH("505 SYNTH — Kit", "505 SYNTH", "16-pad 505 kit by pure synthesis", 112, false, 0, VintageMachineGroup.TR505_SYNTH, "Kit"),

    // Drumtraks (1984) kit with 16-step tune
    DRUMTRAKS_SYNTH("DRUMTRAKS SYNTH — Kit", "DRUMTRAKS SYNTH", "16-pad Drumtraks kit by pure synthesis", 118, false, 0, VintageMachineGroup.DRUMTRAKS_SYNTH, "Kit"),

    // SP-12 (1985) kits
    SP12_SYNTH_A("SP-12 SYNTH — Kit A", "SP-12 SYNTH A", "16-pad SP-12 acoustic kit by pure synthesis", 96, false, 0, VintageMachineGroup.SP12_SYNTH, "Kit A"),
    SP12_SYNTH_B("SP-12 SYNTH — Kit B (E-Drums)", "SP-12 SYNTH B", "16-pad SP-12 electronic kit by pure synthesis", 96, false, 0, VintageMachineGroup.SP12_SYNTH, "Kit B (E-Drums)"),

    // 626 (1987) kits
    TR626_SYNTH_A("626 SYNTH — Kit A (Drums)", "626 SYNTH A", "16-pad 626 drum kit by pure synthesis", 118, false, 0, VintageMachineGroup.TR626_SYNTH, "Kit A (Drums)"),
    TR626_SYNTH_LATIN("626 SYNTH — Kit B (Alt & Latin)", "626 SYNTH B", "16-pad 626 alternative and Latin kit by pure synthesis", 118, false, 0, VintageMachineGroup.TR626_SYNTH, "Kit B (Alt & Latin)"),

    // 707 (1985) kit
    TR707_SYNTH("707 SYNTH — Kit", "707 SYNTH", "16-pad 707 kit by pure synthesis", 122, false, 0, VintageMachineGroup.TR707_SYNTH, "Kit"),

    // 727 (1985) Latin percussion kit
    TR727_SYNTH("727 SYNTH — Kit", "727 SYNTH", "16-pad 727 Latin percussion kit by pure synthesis", 120, false, 0, VintageMachineGroup.TR727_SYNTH, "Kit"),

    // Korg DDD-1 (1986) kit
    DDD1_SYNTH("DDD-1 SYNTH — Kit", "DDD1 SYNTH", "16-pad Korg DDD-1 kit by pure synthesis", 120, false, 0, VintageMachineGroup.DDD1_SYNTH, "Kit"),

    // Alesis HR-16 (1987) kit
    HR16_SYNTH("HR-16 SYNTH — Kit", "HR16 SYNTH", "16-pad Alesis HR-16 kit by pure synthesis", 120, false, 0, VintageMachineGroup.HR16_SYNTH, "Kit"),

    // Yamaha RX5 (1986) kits
    RX5_SYNTH("RX5 SYNTH — Kit A", "RX5 A", "16-pad Yamaha RX5 standard kit by pure synthesis", 118, false, 0, VintageMachineGroup.RX5_SYNTH, "Kit A"),
    RX5_SYNTH_B("RX5 SYNTH — Kit B (Heavy & E-Tom)", "RX5 B", "16-pad Yamaha RX5 heavy kicks, snares, E-toms & china kit", 118, false, 0, VintageMachineGroup.RX5_SYNTH, "Kit B (Heavy & E-Tom)"),
    RX5_SYNTH_C("RX5 SYNTH — Kit C (Latin & Perc)", "RX5 C", "16-pad Yamaha RX5 Latin, timbales, congas, agogo & FX kit", 118, false, 0, VintageMachineGroup.RX5_SYNTH, "Kit C (Latin & Perc)");

    fun suggestedBpm(): Int = suggestedBpmValue
}

data class VintageDrumPatch(
    val presetId: Int = DmxSynthBank.FIRST_ID,
    val machineId: Int = DmxSynthBank.MACHINE,
    val pitchSemitones: Float = 0f,
    val decayScale: Float = 1f,
    val toneScale: Float = 1f,
    val drive: Float = 0f,
    val transientPunch: Float = 0f,
    val resonance: Float = 0f,
    val level: Float = 1f,
    val seed: Int = 1001,
    val characterA: Float = 0f, // 0..1 machine-specific hardware knob #7 (neutral at 0)
    val characterB: Float = 0f  // 0..1 machine-specific hardware knob #8 (neutral at 0)
) {
    val isSp12Voice: Boolean get() = Sp12SynthBank.contains(presetId)
    val isTr626Voice: Boolean get() = Tr626SynthBank.contains(presetId)
    val isMachineVoice: Boolean get() = VintageDrumSynth.hasActivePreset(presetId)
    val hasSampleVoiceDecay: Boolean get() = isMachineVoice
    val hasSampleTuning: Boolean get() = isMachineVoice
    val hasSampleHatDecay: Boolean get() = Lm2SynthBank.drumVoice(presetId) == DrumVoice.CLOSED_HAT
    val hasNativePitch: Boolean get() =
        DmxSynthBank.contains(presetId) || Lm2SynthBank.hasTuning(presetId) ||
            DrumtraksSynthBank.contains(presetId) || isSp12Voice || isTr626Voice ||
            Tr606SynthBank.contains(presetId)
    val hasNativeDecay: Boolean get() =
        hasSampleHatDecay || isSp12Voice || isTr626Voice ||
            Tr606SynthBank.contains(presetId) ||
            DrumtraksSynthBank.drumVoice(presetId) == DrumVoice.CLOSED_HAT

    fun validated(): VintageDrumPatch {
        val rawPid = presetId.coerceIn(0, VintageDrumSynth.PRESET_COUNT - 1)
        val pid = if (VintageDrumSynth.hasActivePreset(rawPid)) rawPid else DmxSynthBank.FIRST_ID
        val info = VintageDrumSynth.presetInfo(pid)
        val pitchRange = when {
            Tr626SynthBank.contains(pid) ->
                Tr626Hardware.PITCH_MIN..Tr626Hardware.PITCH_MAX
            DrumtraksSynthBank.contains(pid) -> DrumtraksHardware.PITCH_MIN..DrumtraksHardware.PITCH_MAX
            DmxSynthBank.contains(pid) ->
                -DmxHardware.TUNING_LIMIT..DmxHardware.TUNING_LIMIT
            else -> -12f..12f
        }
        val decayRange = 0.10f..1f
        return VintageDrumPatch(
            presetId = pid,
            machineId = info.machineId,
            pitchSemitones = pitchSemitones.takeIf { it.isFinite() }?.coerceIn(pitchRange) ?: 0f,
            decayScale = decayScale.takeIf { it.isFinite() }?.coerceIn(decayRange) ?: 1f,
            toneScale = toneScale.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.25f, 4f) ?: 1f,
            drive = drive.takeIf { it.isFinite() }?.coerceIn(0f, 0.6f) ?: 0f,
            transientPunch = transientPunch.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f,
            resonance = resonance.takeIf { it.isFinite() }?.coerceIn(-0.5f, 0.5f) ?: 0f,
            level = level.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f,
            seed = seed,
            characterA = characterA.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            characterB = characterB.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        )
    }
}

data class VintagePresetInfo(
    val id: Int,
    val name: String,
    val padLabel: String,
    val machineId: Int,
    val familyId: Int,   // 0=Kick, 1=Snare, 2=TomConga, 3=CymbalHH, 4=Clap, 5=Metallic, 6=Shaker, 7=WoodRim
    val muteGroup: Int,  // 0 = independent, 1–10 = shared playback channels
    val nominalHz: Float,
    val nominalDecayMs: Float
) {
    val machineTag: String
        get() = when (machineId) {
            Lm2SynthBank.MACHINE -> "LM2 SYNTH"
            DrumulatorSynthBank.MACHINE -> "DRUMULATOR SYNTH"
            Tr606SynthBank.MACHINE -> "TR-606 SYNTH"
            Tr505SynthBank.MACHINE -> "TR-505 SYNTH"
            Tr626SynthBank.MACHINE -> "TR-626 SYNTH"
            Tr707SynthBank.MACHINE -> "TR-707 SYNTH"
            Tr727SynthBank.MACHINE -> "TR-727 SYNTH"
            Ddd1SynthBank.MACHINE -> "DDD-1 SYNTH"
            Hr16SynthBank.MACHINE -> "HR-16 SYNTH"
            Rx5SynthBank.MACHINE -> "RX5 SYNTH"
            DmxSynthBank.MACHINE -> "DMX SYNTH"
            Sp12SynthBank.MACHINE -> "SP-12 SYNTH"
            DrumtraksSynthBank.MACHINE -> "DRUMTRAKS SYNTH"
            else -> "OLD"
        }
}

/** [OLD] kit generation and playback. */
object VintageDrumSynth {
    const val TAB: Int = 31
    const val PRESET_COUNT: Int = Tr606SynthBank.FIRST_ID + Tr606SynthBank.VOICE_COUNT
    val factoryBanks: List<VintageDrumGenre> = listOf(
        VintageDrumGenre.DMX_SYNTH,
        VintageDrumGenre.LM2_SYNTH,
        VintageDrumGenre.DRUMTRAKS_SYNTH,
        VintageDrumGenre.DRUMULATOR_SYNTH_STOCK,
        VintageDrumGenre.DRUMULATOR_SYNTH_ROCK,
        VintageDrumGenre.DRUMULATOR_SYNTH_JAZZ,
        VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC1,
        VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC2,
        VintageDrumGenre.DRUMULATOR_SYNTH_ALTERNATIVE,
        VintageDrumGenre.SP12_SYNTH_A,
        VintageDrumGenre.SP12_SYNTH_B,
        VintageDrumGenre.TR606_SYNTH,
        VintageDrumGenre.TR505_SYNTH,
        VintageDrumGenre.TR626_SYNTH_A,
        VintageDrumGenre.TR626_SYNTH_LATIN,
        VintageDrumGenre.TR707_SYNTH,
        VintageDrumGenre.TR727_SYNTH,
        VintageDrumGenre.DDD1_SYNTH,
        VintageDrumGenre.HR16_SYNTH,
        VintageDrumGenre.RX5_SYNTH,
        VintageDrumGenre.RX5_SYNTH_B,
        VintageDrumGenre.RX5_SYNTH_C
    )

    fun menuBanksFor(machine: VintageMachineGroup): List<VintageDrumGenre> =
        factoryBanks.filter { it.machineGroup == machine }

    fun hasActivePreset(id: Int): Boolean =
        DmxSynthBank.contains(id) || Lm2SynthBank.contains(id) || DrumtraksSynthBank.contains(id) ||
            DrumulatorSynthBank.contains(id) || Sp12SynthBank.contains(id) ||
            Tr505SynthBank.contains(id) || Tr626SynthBank.contains(id) ||
            Tr707SynthBank.contains(id) || Tr727SynthBank.contains(id) ||
            Ddd1SynthBank.contains(id) || Hr16SynthBank.contains(id) || Rx5SynthBank.contains(id) ||
            Tr606SynthBank.contains(id)

    fun presetInfo(id: Int): VintagePresetInfo =
        DmxSynthBank.info(id) ?: Lm2SynthBank.info(id) ?: DrumtraksSynthBank.info(id)
            ?: DrumulatorSynthBank.info(id) ?: Sp12SynthBank.info(id) ?: Tr505SynthBank.info(id)
            ?: Tr626SynthBank.info(id) ?: Tr707SynthBank.info(id) ?: Tr727SynthBank.info(id)
            ?: Ddd1SynthBank.info(id) ?: Hr16SynthBank.info(id) ?: Rx5SynthBank.info(id)
            ?: Tr606SynthBank.info(id)
            ?: error("No active OLD preset for id $id")

    fun drumVoice(presetId: Int): DrumVoice? =
        DmxSynthBank.drumVoice(presetId) ?: Lm2SynthBank.drumVoice(presetId)
            ?: DrumtraksSynthBank.drumVoice(presetId) ?: DrumulatorSynthBank.drumVoice(presetId)
            ?: Sp12SynthBank.drumVoice(presetId) ?: Tr505SynthBank.drumVoice(presetId)
            ?: Tr626SynthBank.drumVoice(presetId) ?: Tr707SynthBank.drumVoice(presetId)
            ?: Tr727SynthBank.drumVoice(presetId) ?: Ddd1SynthBank.drumVoice(presetId)
            ?: Hr16SynthBank.drumVoice(presetId) ?: Rx5SynthBank.drumVoice(presetId)
            ?: Tr606SynthBank.drumVoice(presetId)

    fun parseGenreOrNull(name: String?): VintageDrumGenre? {
        if (name.isNullOrBlank()) return null
        return runCatching { VintageDrumGenre.valueOf(name) }.getOrNull()
    }

    fun parseGenre(name: String?, fallback: VintageDrumGenre = VintageDrumGenre.DMX_SYNTH): VintageDrumGenre =
        parseGenreOrNull(name) ?: fallback

    fun resolveGenre(selected: VintageDrumGenre, rng: Random): VintageDrumGenre =
        if (selected == VintageDrumGenre.ANY) factoryBanks.random(rng) else selected

    /**
     * Generates a curated 16-pad SP-404 kit aligned with 404BOOM's standard drum-engine layout
     * so `[PLAY GROOVE]` and `AsciiGrooveSequencer.forEngineLayout` hit the exact intended voices:
     *   0: Main Kick, 1: Alt Kick, 2: Main Snare, 3: Clap / Alt Snare,
     *   4: Closed HH, 5: Accented CHH / Sidestick / Timbale, 6: Open HH, 7: Rim / Clave / Alt Snare,
     *   8..10: High / Mid / Low Toms, 11: Cowbell / Agogo,
     *   12: Conga / Ghost Snare, 13: Shaker / Cabasa / Tambourine, 14: Ride, 15: Crash / China.
     */
    fun generateRandomKit(
        genre: VintageDrumGenre,
        rng: Random,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): Pair<VintageDrumGenre, List<KitPad>> {
        val resolved = resolveGenre(genre, rng)
        val pads = when (requireNotNull(resolved.machineGroup)) {
            VintageMachineGroup.DMX_SYNTH -> DmxSynthBank.generateKit(activePadIndices, checkCancelled)
            VintageMachineGroup.LM2_SYNTH -> Lm2SynthBank.generateKit(activePadIndices, checkCancelled)
            VintageMachineGroup.DRUMTRAKS_SYNTH -> DrumtraksSynthBank.generateKit(activePadIndices, checkCancelled)
            VintageMachineGroup.DRUMULATOR_SYNTH -> DrumulatorSynthBank.generateKit(resolved, activePadIndices, checkCancelled)
            VintageMachineGroup.SP12_SYNTH -> Sp12SynthBank.generateKit(resolved, activePadIndices, checkCancelled)
            VintageMachineGroup.TR606_SYNTH -> Tr606SynthBank.generateKit(activePadIndices, checkCancelled)
            VintageMachineGroup.TR505_SYNTH -> Tr505SynthBank.generateKit(activePadIndices, checkCancelled)
            VintageMachineGroup.TR626_SYNTH -> Tr626SynthBank.generateKit(resolved, activePadIndices, checkCancelled)
            VintageMachineGroup.TR707_SYNTH -> Tr707SynthBank.generateKit(activePadIndices, checkCancelled)
            VintageMachineGroup.TR727_SYNTH -> Tr727SynthBank.generateKit(activePadIndices, checkCancelled)
            VintageMachineGroup.DDD1_SYNTH -> Ddd1SynthBank.generateKit(activePadIndices, checkCancelled)
            VintageMachineGroup.HR16_SYNTH -> Hr16SynthBank.generateKit(activePadIndices, checkCancelled)
            VintageMachineGroup.RX5_SYNTH -> Rx5SynthBank.generateKit(resolved, activePadIndices, checkCancelled)
        }
        return resolved to pads
    }

    private fun renderSynthBank(
        patch: VintageDrumPatch,
        velocity: Int,
        checkCancelled: () -> Unit
    ): FloatArray {
        val rate = OfflineRenderRate.current
        val id = patch.presetId
        val output = when {
            DmxSynthBank.contains(id) -> DmxSynthBank.render(patch, rate, checkCancelled)
            Lm2SynthBank.contains(id) -> Lm2SynthBank.render(patch, rate, checkCancelled)
            DrumtraksSynthBank.contains(id) -> DrumtraksSynthBank.render(patch, rate, checkCancelled)
            DrumulatorSynthBank.contains(id) -> DrumulatorSynthBank.render(patch, rate, checkCancelled)
            Sp12SynthBank.contains(id) -> Sp12SynthBank.render(patch, rate, checkCancelled)
            Tr505SynthBank.contains(id) -> Tr505SynthBank.render(patch, rate, checkCancelled)
            Tr626SynthBank.contains(id) -> Tr626SynthBank.render(patch, rate, checkCancelled)
            Tr707SynthBank.contains(id) -> Tr707SynthBank.render(patch, rate, checkCancelled)
            Tr727SynthBank.contains(id) -> Tr727SynthBank.render(patch, rate, checkCancelled)
            Ddd1SynthBank.contains(id) -> Ddd1SynthBank.render(patch, rate, checkCancelled)
            Hr16SynthBank.contains(id) -> Hr16SynthBank.render(patch, rate, checkCancelled)
            Rx5SynthBank.contains(id) -> Rx5SynthBank.render(patch, rate, checkCancelled)
            Tr606SynthBank.contains(id) -> Tr606SynthBank.render(patch, rate, checkCancelled)
            else -> error("No active OLD preset for id $id")
        }
        val tweaked = applyIndependentTweaks(output, patch, checkCancelled)
        VintageDacDsp.applyVelocityInPlace(tweaked, rate, velocity)
        return tweaked
    }

    private fun applyIndependentTweaks(
        source: FloatArray,
        patch: VintageDrumPatch,
        checkCancelled: () -> Unit
    ): FloatArray {
        val sampleRate = OfflineRenderRate.current
        var audio = source

        if (!patch.hasNativePitch && abs(patch.pitchSemitones) > 0.001f) {
            val ratio = 2.0.pow(patch.pitchSemitones / 12.0)
            val targetRate = (sampleRate / ratio).roundToInt().coerceIn(8_000, 384_000)
            audio = WavFileDecoder.resampleFloat(audio, 1, sampleRate, targetRate, checkCancelled)
        }

        if (!patch.hasNativeDecay && patch.decayScale < 0.999f) {
            val frames = if (audio.size <= 32) audio.size
                else (audio.size * patch.decayScale).roundToInt().coerceIn(32, audio.size)
            audio = audio.copyOf(frames)
            val hold = minOf(sampleRate / 200, frames / 8)
            for (i in hold until audio.size) {
                if ((i and 4095) == 0) checkCancelled()
                val progress = (i - hold).toFloat() / (audio.size - hold).coerceAtLeast(1)
                audio[i] *= (1f - progress) * (1f - progress)
            }
        }

        if (abs(patch.toneScale - 1f) > 0.001f) {
            VintageDacDsp.applyPeakingEqInPlace(
                audio,
                sampleRate,
                3_800f * patch.toneScale.pow(0.35f),
                log2(patch.toneScale) * 6f,
                0.85f
            )
        }
        if (patch.drive > 0.001f) {
            VintageDacDsp.applyAnalogStageInPlace(audio, patch.drive, patch.drive * 0.05f)
            VintageDacDsp.dcBlockInPlace(audio, sampleRate)
        }
        if (abs(patch.transientPunch) > 0.001f) {
            for (i in audio.indices) {
                if ((i and 4095) == 0) checkCancelled()
                audio[i] *= SynthAudioCommon.transientMultiplier(
                    i.toDouble() / sampleRate,
                    patch.transientPunch
                ).toFloat()
            }
        }
        if (abs(patch.resonance) > 0.001f) {
            VintageDacDsp.applyPeakingEqInPlace(
                audio,
                sampleRate,
                650f * patch.toneScale.pow(0.5f),
                patch.resonance * 10f,
                1.8f
            )
        }
        if (patch.characterA > 0.001f || patch.characterB > 0.001f) {
            applyMachineSignatureTweaks(audio, sampleRate, patch, checkCancelled)
        }
        if (patch.toneScale != 1f || patch.drive != 0f ||
            patch.transientPunch != 0f || patch.resonance != 0f ||
            patch.characterA > 0.001f || patch.characterB > 0.001f
        ) {
            for (i in audio.indices) {
                audio[i] = SynthAudioCommon.softLimit(audio[i].toDouble(), 0.98, 0.82).toFloat()
            }
        }
        return audio
    }

    private fun applyMachineSignatureTweaks(
        audio: FloatArray,
        sampleRate: Int,
        patch: VintageDrumPatch,
        checkCancelled: () -> Unit
    ) {
        val id = patch.presetId
        val a = patch.characterA.coerceIn(0f, 1f)
        val b = patch.characterB.coerceIn(0f, 1f)
        when {
            DmxSynthBank.contains(id) -> {
                if (a > 0.001f) applySampleHoldClockInPlace(audio, sampleRate, a, checkCancelled)
                if (b > 0.001f) applyAm6070CompandInPlace(audio, b, checkCancelled)
            }
            Lm2SynthBank.contains(id) -> {
                if (a > 0.001f) {
                    val cutoff = 18_000f * (1f - 0.86f * a)
                    VintageDacDsp.applyDynamicVcfInPlace(
                        audio, sampleRate, cutoff,
                        envSweepHz = 4_200f * a, envDecayMs = 34f, poles = 2, resonance = 0.28f * a
                    )
                }
                if (b > 0.001f) applyMuLawGritInPlace(audio, b, checkCancelled)
            }
            DrumtraksSynthBank.contains(id) -> {
                if (a > 0.001f) applySampleHoldClockInPlace(audio, sampleRate, a, checkCancelled)
                if (b > 0.001f) {
                    val cutoff = 18_000f * (900f / 18_000f).pow(b)
                    VintageDacDsp.applyDynamicVcfInPlace(
                        audio, sampleRate, cutoff,
                        envSweepHz = 0f, envDecayMs = 20f, poles = 2, resonance = 0.35f * b
                    )
                }
            }
            DrumulatorSynthBank.contains(id) -> {
                if (a > 0.001f) applyMuLawGritInPlace(audio, a, checkCancelled)
                if (b > 0.001f) {
                    VintageDacDsp.applyPeakingEqInPlace(audio, sampleRate, 5_200f, b * 9f, 0.9f)
                }
            }
            Sp12SynthBank.contains(id) -> {
                if (a > 0.001f) applyBitCrushInPlace(audio, 12f - a * 6f, checkCancelled)
                if (b > 0.001f) {
                    val cutoff = 16_000f * (1_100f / 16_000f).pow(b)
                    VintageDacDsp.applyDynamicVcfInPlace(
                        audio, sampleRate, cutoff,
                        envSweepHz = 0f, envDecayMs = 24f, poles = 2, resonance = 0.42f * b
                    )
                }
            }
            Tr505SynthBank.contains(id) -> {
                if (a > 0.001f) {
                    val targetDecayMs = 450f * (25f / 450f).pow(a)
                    VintageDacDsp.applyHardwareVcaDecayInPlace(audio, sampleRate, decayMs = targetDecayMs, holdMs = 4f)
                }
                if (b > 0.001f) {
                    val hpfHz = 20f * (950f / 20f).pow(b)
                    applyOnePoleHighPassInPlace(audio, sampleRate, hpfHz, checkCancelled)
                }
            }
            Tr626SynthBank.contains(id) -> {
                if (a > 0.001f) applyBitCrushInPlace(audio, 12f - a * 6f, checkCancelled)
                if (b > 0.001f) {
                    val cutoff = 18_000f * (1_200f / 18_000f).pow(b)
                    VintageDacDsp.applyDynamicVcfInPlace(
                        audio, sampleRate, cutoff,
                        envSweepHz = 0f, envDecayMs = 20f, poles = 2, resonance = 0.25f * b
                    )
                }
            }
            Tr707SynthBank.contains(id) -> {
                if (a > 0.001f) {
                    val targetDecayMs = 450f * (25f / 450f).pow(a)
                    VintageDacDsp.applyHardwareVcaDecayInPlace(audio, sampleRate, decayMs = targetDecayMs, holdMs = 4f)
                }
                if (b > 0.001f) {
                    val hpfHz = 20f * (950f / 20f).pow(b)
                    applyOnePoleHighPassInPlace(audio, sampleRate, hpfHz, checkCancelled)
                }
            }
            Tr727SynthBank.contains(id) -> {
                if (a > 0.001f) {
                    val targetDecayMs = 450f * (25f / 450f).pow(a)
                    VintageDacDsp.applyHardwareVcaDecayInPlace(audio, sampleRate, decayMs = targetDecayMs, holdMs = 4f)
                }
                if (b > 0.001f) {
                    VintageDacDsp.applyPeakingEqInPlace(audio, sampleRate, 4_600f, b * 9f, 0.9f)
                }
            }
            Ddd1SynthBank.contains(id) -> {
                if (a > 0.001f) {
                    val targetDecayMs = 450f * (25f / 450f).pow(a)
                    VintageDacDsp.applyHardwareVcaDecayInPlace(audio, sampleRate, decayMs = targetDecayMs, holdMs = 4f)
                }
                if (b > 0.001f) {
                    val hpfHz = 20f * (950f / 20f).pow(b)
                    applyOnePoleHighPassInPlace(audio, sampleRate, hpfHz, checkCancelled)
                }
            }
            Hr16SynthBank.contains(id) -> {
                if (a > 0.001f) {
                    val targetDecayMs = 450f * (25f / 450f).pow(a)
                    VintageDacDsp.applyHardwareVcaDecayInPlace(audio, sampleRate, decayMs = targetDecayMs, holdMs = 4f)
                }
                if (b > 0.001f) {
                    val hpfHz = 20f * (950f / 20f).pow(b)
                    applyOnePoleHighPassInPlace(audio, sampleRate, hpfHz, checkCancelled)
                }
            }
            Rx5SynthBank.contains(id) -> {
                if (a > 0.001f) {
                    val targetDecayMs = 450f * (25f / 450f).pow(a)
                    VintageDacDsp.applyHardwareVcaDecayInPlace(audio, sampleRate, decayMs = targetDecayMs, holdMs = 4f)
                }
                if (b > 0.001f) {
                    val hpfHz = 20f * (950f / 20f).pow(b)
                    applyOnePoleHighPassInPlace(audio, sampleRate, hpfHz, checkCancelled)
                }
            }
            Tr606SynthBank.contains(id) -> {
                // characterA (ACCENT) and characterB (SNAPPY) are synthesized natively in Tr606Hardware.render.
            }
        }
    }

    private fun applySampleHoldClockInPlace(
        audio: FloatArray,
        sampleRate: Int,
        amount: Float,
        checkCancelled: () -> Unit
    ) {
        val targetHz = (48_000f * (8_000f / 48_000f).pow(amount)).coerceIn(4_000f, sampleRate.toFloat())
        val step = (sampleRate / targetHz).coerceAtLeast(1f)
        var phase = 0f
        var held = if (audio.isNotEmpty()) audio[0] else 0f
        for (i in audio.indices) {
            if ((i and 4095) == 0) checkCancelled()
            if (phase >= step) {
                phase -= step
                held = audio[i]
            }
            audio[i] = held
            phase += 1f
        }
    }

    private fun applyAm6070CompandInPlace(
        audio: FloatArray,
        amount: Float,
        checkCancelled: () -> Unit
    ) {
        for (i in audio.indices) {
            if ((i and 4095) == 0) checkCancelled()
            val s = audio[i]
            val q = OberheimEprom.decode(OberheimEprom.encode(s.toDouble()))
            audio[i] = s + (q - s) * amount
        }
    }

    private fun applyMuLawGritInPlace(
        audio: FloatArray,
        amount: Float,
        checkCancelled: () -> Unit
    ) {
        val mu = 255.0
        val ln1pMu = kotlin.math.ln(1.0 + mu)
        val levels = (127.0 * (1.0 - 0.78 * amount)).coerceAtLeast(12.0)
        for (i in audio.indices) {
            if ((i and 4095) == 0) checkCancelled()
            val x = audio[i].toDouble().coerceIn(-1.0, 1.0)
            val sign = if (x >= 0.0) 1.0 else -1.0
            val comp = sign * (kotlin.math.ln(1.0 + mu * abs(x)) / ln1pMu)
            val quant = (comp * levels).roundToInt() / levels
            val exp = sign * ((1.0 / mu) * ((1.0 + mu).pow(abs(quant)) - 1.0))
            audio[i] = (x + (exp - x) * amount).toFloat()
        }
    }

    private fun applyBitCrushInPlace(
        audio: FloatArray,
        bits: Float,
        checkCancelled: () -> Unit
    ) {
        val levels = 2.0.pow(bits.coerceIn(4f, 16f).toDouble()) * 0.5
        for (i in audio.indices) {
            if ((i and 4095) == 0) checkCancelled()
            audio[i] = ((audio[i] * levels).roundToInt() / levels).toFloat().coerceIn(-1f, 1f)
        }
    }

    private fun applyOnePoleHighPassInPlace(
        audio: FloatArray,
        sampleRate: Int,
        cutoffHz: Float,
        checkCancelled: () -> Unit
    ) {
        val rc = 1.0 / (2.0 * kotlin.math.PI * cutoffHz.coerceIn(15f, sampleRate * 0.45f))
        val dt = 1.0 / sampleRate
        val alpha = rc / (rc + dt)
        var prevX = 0.0
        var prevY = 0.0
        for (i in audio.indices) {
            if ((i and 4095) == 0) checkCancelled()
            val x = audio[i].toDouble()
            val y = alpha * (prevY + x - prevX)
            prevX = x
            prevY = y
            audio[i] = y.toFloat()
        }
    }

    fun renderFloat(
        patch: VintageDrumPatch,
        velocity: Int = 127,
        checkCancelled: () -> Unit = {}
    ): FloatArray {
        checkCancelled()
        val validated = patch.validated()
        if (velocity <= 0 || validated.level <= 0f) {
            return FloatArray(OfflineRenderRate.current / 10)
        }
        val samples = renderSynthBank(validated, velocity, checkCancelled)
        if (validated.level < 1f) {
            for (i in samples.indices) {
                if ((i and 4095) == 0) checkCancelled()
                samples[i] *= validated.level
            }
        }
        return samples
    }

    fun render(
        patch: VintageDrumPatch,
        velocity: Int = 127,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        val samples = renderFloat(patch, velocity, checkCancelled)
        return ShortArray(samples.size) {
            (samples[it] * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }

}
