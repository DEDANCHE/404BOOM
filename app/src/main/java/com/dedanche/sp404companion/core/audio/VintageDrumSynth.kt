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
    DMX("DMX (1981)", "DMX (1981)"),
    DMX_SYNTH("DMX (1981)", "DMX SYNTH"),
    LM2("LM2 (1982)", "LM2 (1982)"),
    LM2_SYNTH("LM2 (1982)", "LM2 SYNTH"),
    DRUMTRAKS("DRUMTRAKS (1984)", "DRUMTRAKS (1984)"),
    DRUMTRAKS_SYNTH("DRUMTRAKS (1984)", "DRUMTRAKS SYNTH"),
    TR707("707 (1985)", "707 (1985)"),
    TR727("727 (1985)", "727 (1985)"),
    DRUMULATOR("DRUMULATOR (1985)", "DRUMULATOR (1985)"),
    DRUMULATOR_SYNTH("DRUMULATOR (1985)", "DRUMULATOR SYNTH"),
    SP12("SP-12 (1985)", "SP-12 (1985)"),
    SP12_SYNTH("SP-12 (1985)", "SP-12 SYNTH"),
    TR505("505 (1986)", "505 (1986)"),
    TR505_SYNTH("505 (1986)", "505 SYNTH"),
    RZ1("RZ-1 (1986)", "RZ-1 (1986)"),
    TR626("626 (1987)", "626 (1987)"),
    TR626_SYNTH("626 (1987)", "626 SYNTH")
}

/**
 * Genre / machine bank selector for the `[OLD]` VintageDrumEngine tab inside `[ENG2]`.
 * Kits and available Modern Mode genres are grouped by machine.
 */
enum class VintageDrumGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String,
    val suggestedBpmValue: Int,
    val isModern: Boolean,
    val styleId: Int,
    val machineGroup: VintageMachineGroup?,
    val styleLabel: String,
    val usesSampleBanks: Boolean = false
) {
    ANY("Any Vintage / Modern (Wildcard)", "ANY OLD", "Picks a classic machine or modern style on each roll", 114, false, 0, null, "Any"),
    DMX_SAMPLES("DMX (1981) — Kit", "DMX (1981)", "16-pad DMX kit", 112, false, 0, VintageMachineGroup.DMX, "Kit", true),
    DMX_SYNTH("DMX SYNTH — Kit", "DMX SYNTH", "16-pad DMX kit by pure synthesis, calibrated on the DMX bank", 112, false, 0, VintageMachineGroup.DMX_SYNTH, "Kit", true),
    LM2_SAMPLES("LM2 (1982) — Kit", "LM2 (1982)", "16-pad LM2 kit", 116, false, 0, VintageMachineGroup.LM2, "Kit", true),
    LM2_SYNTH("LM2 SYNTH — Kit", "LM2 SYNTH", "16-pad LM2 kit by pure synthesis", 116, false, 0, VintageMachineGroup.LM2_SYNTH, "Kit", true),

    // Drumulator (1985) kits
    DRUMULATOR_STOCK("Drumulator — Stock Set", "DRUM STOCK", "16-pad Stock Set", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Stock Set (1985)", true),
    DRUMULATOR_ROCK("Drumulator — Rock Drums", "DRUM ROCK", "16-pad Rock Drums kit", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Rock Drums", true),
    DRUMULATOR_JAZZ("Drumulator — Jazz Drums", "DRUM JAZZ", "16-pad Jazz Drums kit", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Jazz Drums", true),
    DRUMULATOR_ELECTRIC1("Drumulator — Electric Set 1", "DRUM ELEC1", "16-pad Electric Set 1", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Electric Set 1", true),
    DRUMULATOR_ELECTRIC2("Drumulator — Electric Set 2", "DRUM ELEC2", "16-pad Electric Set 2", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Electric Set 2", true),
    DRUMULATOR_ALTERNATIVE("Drumulator — Alternative Drums", "DRUM ALT", "16-pad Alternative Drums kit", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Alternative Drums", true),
    DRUMULATOR_SYNTH_STOCK("Drumulator SYNTH — Stock Set", "DRUM SYNTH STK", "16-pad Drumulator Stock Set by pure synthesis", 112, false, 0, VintageMachineGroup.DRUMULATOR_SYNTH, "Stock Set", true),
    DRUMULATOR_SYNTH_ROCK("Drumulator SYNTH — Rock Drums", "DRUM SYNTH RCK", "16-pad Drumulator Rock Drums by pure synthesis", 112, false, 0, VintageMachineGroup.DRUMULATOR_SYNTH, "Rock Drums", true),
    DRUMULATOR_SYNTH_JAZZ("Drumulator SYNTH — Jazz Drums", "DRUM SYNTH JZZ", "16-pad Drumulator Jazz Drums by pure synthesis", 112, false, 0, VintageMachineGroup.DRUMULATOR_SYNTH, "Jazz Drums", true),
    DRUMULATOR_SYNTH_ELECTRIC1("Drumulator SYNTH — Electric Set 1", "DRUM SYNTH E1", "16-pad Drumulator Electric Set 1 by pure synthesis", 112, false, 0, VintageMachineGroup.DRUMULATOR_SYNTH, "Electric Set 1", true),
    DRUMULATOR_SYNTH_ELECTRIC2("Drumulator SYNTH — Electric Set 2", "DRUM SYNTH E2", "16-pad Drumulator Electric Set 2 by pure synthesis", 112, false, 0, VintageMachineGroup.DRUMULATOR_SYNTH, "Electric Set 2", true),
    DRUMULATOR_SYNTH_ALTERNATIVE("Drumulator SYNTH — Alternative Drums", "DRUM SYNTH ALT", "16-pad Drumulator Alternative Drums by pure synthesis", 112, false, 0, VintageMachineGroup.DRUMULATOR_SYNTH, "Alternative Drums", true),

    // 505 (1986) kit
    TR505_SAMPLES("505 (1986) — Kit", "505 (1986)", "16-pad 505 kit", 112, false, 0, VintageMachineGroup.TR505, "Kit", true),
    TR505_SYNTH("505 SYNTH — Kit", "505 SYNTH", "16-pad 505 kit by pure synthesis", 112, false, 0, VintageMachineGroup.TR505_SYNTH, "Kit", true),

    // 707 (1985) kit
    TR707_SAMPLES("707 (1985) — Kit", "707 (1985)", "16-pad 707 kit", 122, false, 0, VintageMachineGroup.TR707, "Kit", true),

    // 727 (1985) kit
    TR727_SAMPLES("727 (1985) — Kit", "727 (1985)", "16-pad 727 kit", 122, false, 0, VintageMachineGroup.TR727, "Kit", true),

    // RZ-1 (1986) kit
    RZ1_SAMPLES("RZ-1 (1986) — Kit", "RZ-1 (1986)", "16-pad RZ-1 kit", 118, false, 0, VintageMachineGroup.RZ1, "Kit", true),

    // Drumtraks (1984) kit with 16-step tune
    DRUMTRAKS_SAMPLES("Drumtraks (1984) — Kit", "DRUMTRAKS (1984)", "16-pad Drumtraks kit with 16-step tune", 118, false, 0, VintageMachineGroup.DRUMTRAKS, "Kit", true),
    DRUMTRAKS_SYNTH("DRUMTRAKS SYNTH — Kit", "DRUMTRAKS SYNTH", "16-pad Drumtraks kit by pure synthesis", 118, false, 0, VintageMachineGroup.DRUMTRAKS_SYNTH, "Kit", true),

    // SP-12 (1985) kits
    SP12_SAMPLES("SP-12 (1985) — Kit A", "SP-12 A", "16-pad SP-12 acoustic kit", 96, false, 0, VintageMachineGroup.SP12, "Kit A", true),
    SP12_ELEC_SAMPLES("SP-12 (1985) — Kit B (E-Drums)", "SP-12 B", "16-pad SP-12 electronic kit", 96, false, 0, VintageMachineGroup.SP12, "Kit B (E-Drums)", true),
    SP12_SYNTH_A("SP-12 SYNTH — Kit A", "SP-12 SYNTH A", "16-pad SP-12 acoustic kit by pure synthesis", 96, false, 0, VintageMachineGroup.SP12_SYNTH, "Kit A", true),
    SP12_SYNTH_B("SP-12 SYNTH — Kit B (E-Drums)", "SP-12 SYNTH B", "16-pad SP-12 electronic kit by pure synthesis", 96, false, 0, VintageMachineGroup.SP12_SYNTH, "Kit B (E-Drums)", true),

    // 626 (1987) kits
    TR626_SAMPLES("626 (1987) — Kit A (Drums)", "626 A", "16-pad 626 drum kit", 118, false, 0, VintageMachineGroup.TR626, "Kit A (Drums)", true),
    TR626_LATIN_SAMPLES("626 (1987) — Kit B (Alt & Latin)", "626 B", "16-pad 626 alternative and Latin kit", 118, false, 0, VintageMachineGroup.TR626, "Kit B (Alt & Latin)", true),
    TR626_SYNTH_A("626 SYNTH — Kit A (Drums)", "626 SYNTH A", "16-pad 626 drum kit by pure synthesis", 118, false, 0, VintageMachineGroup.TR626_SYNTH, "Kit A (Drums)", true),
    TR626_SYNTH_LATIN("626 SYNTH — Kit B (Alt & Latin)", "626 SYNTH B", "16-pad 626 alternative and Latin kit by pure synthesis", 118, false, 0, VintageMachineGroup.TR626_SYNTH, "Kit B (Alt & Latin)", true);

    fun suggestedBpm(): Int = suggestedBpmValue
}

data class VintageDrumPatch(
    val presetId: Int = OberheimSampleBank.FIRST_ID,
    val machineId: Int = 0,
    val pitchSemitones: Float = 0f,
    val decayScale: Float = 1f,
    val toneScale: Float = 1f,
    val drive: Float = 0f,
    val transientPunch: Float = 0f,
    val resonance: Float = 0f,
    val level: Float = 1f,
    val seed: Int = 1001
) {
    val isSp12Voice: Boolean get() = Sp12SampleBank.contains(presetId) || Sp12SynthBank.contains(presetId)
    val isTr626Voice: Boolean get() = Tr626SampleBank.contains(presetId) || Tr626SynthBank.contains(presetId)
    val hasSampleVoiceDecay: Boolean get() = usesSampleBank
    /** Dry six-control `[OLD]` machine voice (EPROM bank or calibrated DMX SYNTH). */
    val usesSampleBank: Boolean get() = OberheimSampleBank.contains(presetId) || DmxSynthBank.contains(presetId) ||
        LinnDrumSampleBank.contains(presetId) || Lm2SynthBank.contains(presetId) || DrumulatorSampleBank.contains(presetId) ||
        DrumulatorSynthBank.contains(presetId) ||
        Tr505SampleBank.contains(presetId) ||
        Tr505SynthBank.contains(presetId) ||
        Tr707SampleBank.contains(presetId) || Tr727SampleBank.contains(presetId) ||
        Rz1SampleBank.contains(presetId) || DrumtraksSampleBank.contains(presetId) ||
        DrumtraksSynthBank.contains(presetId) ||
        Sp12SampleBank.contains(presetId) || Sp12SynthBank.contains(presetId) || Tr626SampleBank.contains(presetId) ||
        Tr626SynthBank.contains(presetId)
    val hasSampleTuning: Boolean get() = usesSampleBank
    val hasSampleHatDecay: Boolean get() =
        LinnDrumSampleBank.drumVoice(presetId) == DrumVoice.CLOSED_HAT ||
        Lm2SynthBank.drumVoice(presetId) == DrumVoice.CLOSED_HAT
    val hasNativePitch: Boolean get() =
        OberheimSampleBank.contains(presetId) || DmxSynthBank.contains(presetId) ||
            LinnDrumSampleBank.hasTuning(presetId) ||
            Lm2SynthBank.hasTuning(presetId) ||
            DrumtraksSampleBank.contains(presetId) ||
            DrumtraksSynthBank.contains(presetId) ||
            Sp12SampleBank.contains(presetId) ||
            Sp12SynthBank.contains(presetId) ||
            Tr626SampleBank.contains(presetId) ||
            Tr626SynthBank.contains(presetId)
    val hasNativeDecay: Boolean get() =
        hasSampleHatDecay || isSp12Voice || isTr626Voice ||
            DrumtraksSampleBank.drumVoice(presetId) == DrumVoice.CLOSED_HAT ||
            DrumtraksSynthBank.drumVoice(presetId) == DrumVoice.CLOSED_HAT

    fun validated(): VintageDrumPatch {
        val rawPid = presetId.coerceIn(0, VintageDrumSynth.PRESET_COUNT - 1)
        val pid = if (VintageDrumSynth.hasActivePreset(rawPid)) rawPid else OberheimSampleBank.FIRST_ID
        val info = VintageDrumSynth.presetInfo(pid)
        val pitchRange = when {
            DrumtraksSampleBank.contains(pid) -> DrumtraksSampleBank.PITCH_MIN..DrumtraksSampleBank.PITCH_MAX
            Tr626SampleBank.contains(pid) || Tr626SynthBank.contains(pid) ->
                Tr626SampleBank.PITCH_MIN..Tr626SampleBank.PITCH_MAX
            DrumtraksSynthBank.contains(pid) -> DrumtraksSampleBank.PITCH_MIN..DrumtraksSampleBank.PITCH_MAX
            OberheimSampleBank.contains(pid) || DmxSynthBank.contains(pid) ->
                -OberheimSampleBank.TUNING_LIMIT..OberheimSampleBank.TUNING_LIMIT
            else -> -12f..12f
        }
        val decayRange = if (LinnDrumSampleBank.drumVoice(pid) == DrumVoice.CLOSED_HAT) 0f..2f else 0.10f..1f
        return VintageDrumPatch(
            presetId = pid,
            machineId = info.machineId,
            pitchSemitones = pitchSemitones.takeIf { it.isFinite() }?.coerceIn(pitchRange) ?: 0f,
            decayScale = decayScale.takeIf { it.isFinite() }?.coerceIn(decayRange) ?: 1f,
            toneScale = toneScale.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.25f, 4f) ?: 1f,
            drive = drive.takeIf { it.isFinite() }?.coerceIn(0f, 0.6f) ?: 0f,
            transientPunch = transientPunch.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f,
            resonance = resonance.takeIf { it.isFinite() }?.coerceIn(-0.5f, 0.5f) ?: 0f,
            level = 1f,
            seed = seed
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
            0 -> "DMX"
            1 -> "LM2"
            Lm2SynthBank.MACHINE -> "LM2 SYNTH"
            3 -> "TR-707"
            4 -> "TR-727"
            6 -> "DRUMULATOR"
            DrumulatorSynthBank.MACHINE -> "DRUMULATOR SYNTH"
            8 -> "TR-505"
            Tr505SynthBank.MACHINE -> "TR-505 SYNTH"
            9 -> "RZ-1"
            10 -> "DRUMTRAKS"
            11 -> "SP-12"
            12 -> "TR-626"
            Tr626SynthBank.MACHINE -> "TR-626 SYNTH"
            DmxSynthBank.MACHINE -> "DMX SYNTH"
            Sp12SynthBank.MACHINE -> "SP-12 SYNTH"
            DrumtraksSynthBank.MACHINE -> "DRUMTRAKS SYNTH"
            else -> "OLD"
        }
}

/** [OLD] kit generation and playback. */
object VintageDrumSynth {
    const val TAB: Int = 31
    const val PRESET_COUNT: Int = Tr505SynthBank.FIRST_ID + Tr505SynthBank.VOICE_COUNT
    val factoryBanks: List<VintageDrumGenre> = listOf(
        VintageDrumGenre.DMX_SAMPLES,
        VintageDrumGenre.DMX_SYNTH,
        VintageDrumGenre.LM2_SAMPLES,
        VintageDrumGenre.LM2_SYNTH,
        VintageDrumGenre.DRUMTRAKS_SAMPLES,
        VintageDrumGenre.DRUMTRAKS_SYNTH,
        VintageDrumGenre.TR707_SAMPLES,
        VintageDrumGenre.TR727_SAMPLES,
        VintageDrumGenre.DRUMULATOR_STOCK,
        VintageDrumGenre.DRUMULATOR_ROCK,
        VintageDrumGenre.DRUMULATOR_JAZZ,
        VintageDrumGenre.DRUMULATOR_ELECTRIC1,
        VintageDrumGenre.DRUMULATOR_ELECTRIC2,
        VintageDrumGenre.DRUMULATOR_ALTERNATIVE,
        VintageDrumGenre.DRUMULATOR_SYNTH_STOCK,
        VintageDrumGenre.DRUMULATOR_SYNTH_ROCK,
        VintageDrumGenre.DRUMULATOR_SYNTH_JAZZ,
        VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC1,
        VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC2,
        VintageDrumGenre.DRUMULATOR_SYNTH_ALTERNATIVE,
        VintageDrumGenre.SP12_SAMPLES,
        VintageDrumGenre.SP12_ELEC_SAMPLES,
        VintageDrumGenre.SP12_SYNTH_A,
        VintageDrumGenre.SP12_SYNTH_B,
        VintageDrumGenre.TR505_SAMPLES,
        VintageDrumGenre.TR505_SYNTH,
        VintageDrumGenre.RZ1_SAMPLES,
        VintageDrumGenre.TR626_SAMPLES,
        VintageDrumGenre.TR626_LATIN_SAMPLES,
        VintageDrumGenre.TR626_SYNTH_A,
        VintageDrumGenre.TR626_SYNTH_LATIN
    )

    fun menuBanksFor(machine: VintageMachineGroup): List<VintageDrumGenre> = when (machine) {
        VintageMachineGroup.DMX -> listOf(
            VintageDrumGenre.DMX_SAMPLES
        )
        VintageMachineGroup.DMX_SYNTH -> listOf(
            VintageDrumGenre.DMX_SYNTH
        )
        VintageMachineGroup.LM2 -> listOf(
            VintageDrumGenre.LM2_SAMPLES
        )
        VintageMachineGroup.LM2_SYNTH -> listOf(
            VintageDrumGenre.LM2_SYNTH
        )
        VintageMachineGroup.TR707 -> listOf(
            VintageDrumGenre.TR707_SAMPLES
        )
        VintageMachineGroup.TR727 -> listOf(
            VintageDrumGenre.TR727_SAMPLES
        )
        VintageMachineGroup.TR505 -> listOf(
            VintageDrumGenre.TR505_SAMPLES
        )
        VintageMachineGroup.TR505_SYNTH -> listOf(
            VintageDrumGenre.TR505_SYNTH
        )
        VintageMachineGroup.RZ1 -> listOf(
            VintageDrumGenre.RZ1_SAMPLES
        )
        VintageMachineGroup.DRUMTRAKS -> listOf(
            VintageDrumGenre.DRUMTRAKS_SAMPLES
        )
        VintageMachineGroup.DRUMTRAKS_SYNTH -> listOf(
            VintageDrumGenre.DRUMTRAKS_SYNTH
        )
        VintageMachineGroup.DRUMULATOR -> listOf(
            VintageDrumGenre.DRUMULATOR_STOCK,
            VintageDrumGenre.DRUMULATOR_ROCK,
            VintageDrumGenre.DRUMULATOR_JAZZ,
            VintageDrumGenre.DRUMULATOR_ELECTRIC1,
            VintageDrumGenre.DRUMULATOR_ELECTRIC2,
            VintageDrumGenre.DRUMULATOR_ALTERNATIVE
        )
        VintageMachineGroup.DRUMULATOR_SYNTH -> listOf(
            VintageDrumGenre.DRUMULATOR_SYNTH_STOCK,
            VintageDrumGenre.DRUMULATOR_SYNTH_ROCK,
            VintageDrumGenre.DRUMULATOR_SYNTH_JAZZ,
            VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC1,
            VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC2,
            VintageDrumGenre.DRUMULATOR_SYNTH_ALTERNATIVE
        )
        VintageMachineGroup.SP12 -> listOf(
            VintageDrumGenre.SP12_SAMPLES,
            VintageDrumGenre.SP12_ELEC_SAMPLES
        )
        VintageMachineGroup.SP12_SYNTH -> listOf(
            VintageDrumGenre.SP12_SYNTH_A,
            VintageDrumGenre.SP12_SYNTH_B
        )
        VintageMachineGroup.TR626 -> listOf(
            VintageDrumGenre.TR626_SAMPLES,
            VintageDrumGenre.TR626_LATIN_SAMPLES
        )
        VintageMachineGroup.TR626_SYNTH -> listOf(
            VintageDrumGenre.TR626_SYNTH_A,
            VintageDrumGenre.TR626_SYNTH_LATIN
        )
        else -> factoryBanks.filter { it.machineGroup == machine }
    }

    private val synthMachines = mapOf(
        VintageMachineGroup.DMX to VintageMachineGroup.DMX_SYNTH,
        VintageMachineGroup.LM2 to VintageMachineGroup.LM2_SYNTH,
        VintageMachineGroup.DRUMTRAKS to VintageMachineGroup.DRUMTRAKS_SYNTH,
        VintageMachineGroup.DRUMULATOR to VintageMachineGroup.DRUMULATOR_SYNTH,
        VintageMachineGroup.SP12 to VintageMachineGroup.SP12_SYNTH,
        VintageMachineGroup.TR505 to VintageMachineGroup.TR505_SYNTH,
        VintageMachineGroup.TR626 to VintageMachineGroup.TR626_SYNTH
    )

    val selectableBanks: List<VintageDrumGenre> = factoryBanks.filter { it.machineGroup in synthMachines.values }

    fun playableSelection(genre: VintageDrumGenre): VintageDrumGenre =
        if (genre == VintageDrumGenre.ANY || genre in selectableBanks) genre
        else selectableBanks.firstOrNull { it.machineGroup == synthMachines[genre.machineGroup] }
            ?: VintageDrumGenre.DMX_SYNTH

    private val wildcardBanks = selectableBanks

    internal fun hasActivePreset(id: Int): Boolean =
        OberheimSampleBank.contains(id) || LinnDrumSampleBank.contains(id) ||
            DrumulatorSampleBank.contains(id) || Tr505SampleBank.contains(id) ||
            Tr707SampleBank.contains(id) || Tr727SampleBank.contains(id) ||
            Rz1SampleBank.contains(id) || DrumtraksSampleBank.contains(id) ||
            Sp12SampleBank.contains(id) || Tr626SampleBank.contains(id) ||
            DmxSynthBank.contains(id) || Sp12SynthBank.contains(id) ||
            DrumtraksSynthBank.contains(id) || Lm2SynthBank.contains(id) ||
            DrumulatorSynthBank.contains(id) || Tr626SynthBank.contains(id)
            || Tr505SynthBank.contains(id)

    fun presetInfo(presetId: Int): VintagePresetInfo {
        val id = presetId.coerceIn(0, PRESET_COUNT - 1)
        return OberheimSampleBank.info(id) ?: LinnDrumSampleBank.info(id)
            ?: DrumulatorSampleBank.info(id)
            ?: Tr505SampleBank.info(id) ?: Tr707SampleBank.info(id)
            ?: Tr727SampleBank.info(id) ?: Rz1SampleBank.info(id)
            ?: DrumtraksSampleBank.info(id) ?: Sp12SampleBank.info(id)
            ?: Tr626SampleBank.info(id) ?: DmxSynthBank.info(id)
            ?: Sp12SynthBank.info(id)
            ?: DrumtraksSynthBank.info(id)
            ?: Lm2SynthBank.info(id)
            ?: DrumulatorSynthBank.info(id)
            ?: Tr626SynthBank.info(id)
            ?: Tr505SynthBank.info(id)
            ?: error("No active OLD preset for id $id")
    }

    fun factoryBank(machine: VintageMachineGroup?): VintageDrumGenre =
        factoryBanks.firstOrNull { it.machineGroup == machine } ?: factoryBanks.first()

    internal fun sampleDrumVoice(presetId: Int): DrumVoice? =
        OberheimSampleBank.drumVoice(presetId) ?: LinnDrumSampleBank.drumVoice(presetId)
            ?: DrumulatorSampleBank.drumVoice(presetId)
            ?: Tr505SampleBank.drumVoice(presetId) ?: Tr707SampleBank.drumVoice(presetId)
            ?: Tr727SampleBank.drumVoice(presetId) ?: Rz1SampleBank.drumVoice(presetId)
            ?: DrumtraksSampleBank.drumVoice(presetId) ?: Sp12SampleBank.drumVoice(presetId)
            ?: Tr626SampleBank.drumVoice(presetId) ?: DmxSynthBank.drumVoice(presetId)
            ?: Sp12SynthBank.drumVoice(presetId)
            ?: DrumtraksSynthBank.drumVoice(presetId)
            ?: Lm2SynthBank.drumVoice(presetId)
            ?: DrumulatorSynthBank.drumVoice(presetId)
            ?: Tr626SynthBank.drumVoice(presetId)
            ?: Tr505SynthBank.drumVoice(presetId)

    fun parseGenreOrNull(name: String?): VintageDrumGenre? {
        if (name.isNullOrBlank()) return null
        return runCatching { VintageDrumGenre.valueOf(name) }.getOrNull()
    }

    fun parseGenre(name: String?, fallback: VintageDrumGenre = VintageDrumGenre.DMX_SAMPLES): VintageDrumGenre =
        parseGenreOrNull(name) ?: fallback

    fun normalizeGenre(genre: VintageDrumGenre): VintageDrumGenre = genre

    fun resolveGenre(selected: VintageDrumGenre, rng: Random): VintageDrumGenre {
        val normalized = normalizeGenre(selected)
        if (normalized != VintageDrumGenre.ANY) return normalized
        return wildcardBanks[rng.nextInt(wildcardBanks.size)]
    }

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
        if (resolved.usesSampleBanks) {
            val machine = requireNotNull(resolved.machineGroup)
            val initialPads = activePadIndices
            val pads = when (machine) {
                VintageMachineGroup.LM2 -> LinnDrumSampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.LM2_SYNTH ->
                    Lm2SynthBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.DRUMULATOR ->
                    DrumulatorSampleBank.generateKit(resolved, initialPads, checkCancelled)
                VintageMachineGroup.DRUMULATOR_SYNTH ->
                    DrumulatorSynthBank.generateKit(resolved, initialPads, checkCancelled)
                VintageMachineGroup.TR505 ->
                    Tr505SampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.TR505_SYNTH ->
                    Tr505SynthBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.TR707 ->
                    Tr707SampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.TR727 ->
                    Tr727SampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.RZ1 ->
                    Rz1SampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.DRUMTRAKS ->
                    DrumtraksSampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.DRUMTRAKS_SYNTH ->
                    DrumtraksSynthBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.SP12 ->
                    Sp12SampleBank.generateKit(resolved, initialPads, checkCancelled)
                VintageMachineGroup.SP12_SYNTH ->
                    Sp12SynthBank.generateKit(resolved, initialPads, checkCancelled)
                VintageMachineGroup.TR626 ->
                    Tr626SampleBank.generateKit(resolved, initialPads, checkCancelled)
                VintageMachineGroup.TR626_SYNTH ->
                    Tr626SynthBank.generateKit(resolved, initialPads, checkCancelled)
                VintageMachineGroup.DMX_SYNTH ->
                    DmxSynthBank.generateKit(initialPads, checkCancelled)
                else -> OberheimSampleBank.generateKit(machine, initialPads, checkCancelled)
            }
            return resolved to pads
        }
        error("OLD genre ${resolved.name} has no kit")
    }

    private fun renderSampleBank(
        patch: VintageDrumPatch,
        velocity: Int = 127,
        checkCancelled: () -> Unit
    ): FloatArray {
        val out = when {
            LinnDrumSampleBank.contains(patch.presetId) ->
                LinnDrumSampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Lm2SynthBank.contains(patch.presetId) ->
                Lm2SynthBank.render(patch, OfflineRenderRate.current, checkCancelled)
            DrumulatorSampleBank.contains(patch.presetId) ->
                DrumulatorSampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            DrumulatorSynthBank.contains(patch.presetId) ->
                DrumulatorSynthBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr505SampleBank.contains(patch.presetId) ->
                Tr505SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr505SynthBank.contains(patch.presetId) ->
                Tr505SynthBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr707SampleBank.contains(patch.presetId) ->
                Tr707SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr727SampleBank.contains(patch.presetId) ->
                Tr727SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Rz1SampleBank.contains(patch.presetId) ->
                Rz1SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            DrumtraksSampleBank.contains(patch.presetId) ->
                DrumtraksSampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            DrumtraksSynthBank.contains(patch.presetId) ->
                DrumtraksSynthBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Sp12SampleBank.contains(patch.presetId) ->
                Sp12SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Sp12SynthBank.contains(patch.presetId) ->
                Sp12SynthBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr626SampleBank.contains(patch.presetId) ->
                Tr626SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr626SynthBank.contains(patch.presetId) ->
                Tr626SynthBank.render(patch, OfflineRenderRate.current, checkCancelled)
            DmxSynthBank.contains(patch.presetId) ->
                DmxSynthBank.render(patch, OfflineRenderRate.current, checkCancelled)
            else -> OberheimSampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
        }
        val tweaked = applyIndependentTweaks(out, patch, checkCancelled)
        VintageDacDsp.applyVelocityInPlace(tweaked, OfflineRenderRate.current, velocity)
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
        if (patch.toneScale != 1f || patch.drive != 0f ||
            patch.transientPunch != 0f || patch.resonance != 0f
        ) {
            for (i in audio.indices) {
                audio[i] = SynthAudioCommon.softLimit(audio[i].toDouble(), 0.98, 0.82).toFloat()
            }
        }
        return audio
    }

    fun renderFloat(
        patch: VintageDrumPatch,
        velocity: Int = 127,
        checkCancelled: () -> Unit = {}
    ): FloatArray {
        checkCancelled()
        return renderSampleBank(patch.validated(), velocity, checkCancelled)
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
