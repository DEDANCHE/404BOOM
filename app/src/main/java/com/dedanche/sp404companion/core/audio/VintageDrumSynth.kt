package com.dedanche.sp404companion.core.audio

import kotlin.math.roundToInt
import kotlin.random.Random

enum class VintageMachineGroup(
    val label: String,
    val shortLabel: String
) {
    DMX("Oberheim DMX (1981)", "DMX 81"),
    LM2("LinnDrum LM-2 (1982)", "LM-2 82"),
    TR707("Roland TR-707 (1985)", "TR-707"),
    TR727("Roland TR-727 (1985)", "TR-727"),
    DRUMULATOR("E-mu Drumulator (1985)", "DRUMULATOR"),
    TR505("Roland TR-505 (1986)", "TR-505"),
    RZ1("Casio RZ-1 (1986)", "RZ-1 86"),
    DRUMTRAKS("SCI Drumtraks (1984)", "DRUMTRAKS"),
    SP12("E-mu SP-12 (1985)", "SP-12"),
    TR626("Roland TR-626 (1987)", "TR-626")
}

/**
 * Genre / machine bank selector for the `[OLD]` VintageDrumEngine tab inside `[ENG2]`.
 * Original kits and available Modern Mode genres are grouped by machine.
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
    DMX_SAMPLES("Oberheim DMX — Original", "DMX", "16 sounds from the DMX sample bank", 112, false, 0, VintageMachineGroup.DMX, "Original", true),
    LM2_SAMPLES("LinnDrum LM-2 — Original", "LM-2 82", "16 pads from factory ROMs and LinnDrum recordings", 116, false, 0, VintageMachineGroup.LM2, "Original", true),

    // E-mu Drumulator (1985) — bundled μ-law preset banks
    DRUMULATOR_STOCK("E-mu Drumulator — Stock Set", "DRUM STOCK", "16 μ-law Stock Set samples", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Stock Set (1985)", true),
    DRUMULATOR_ROCK("E-mu Drumulator — Rock Drums", "DRUM ROCK", "16 μ-law Rock Drums samples", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Rock Drums", true),
    DRUMULATOR_JAZZ("E-mu Drumulator — Jazz Drums", "DRUM JAZZ", "16 μ-law Jazz Drums samples", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Jazz Drums", true),
    DRUMULATOR_ELECTRIC1("E-mu Drumulator — Electric Set 1", "DRUM ELEC1", "16 μ-law Electric Set 1 samples", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Electric Set 1", true),
    DRUMULATOR_ELECTRIC2("E-mu Drumulator — Electric Set 2", "DRUM ELEC2", "16 μ-law Electric Set 2 samples", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Electric Set 2", true),
    DRUMULATOR_ALTERNATIVE("E-mu Drumulator — Alternative Drums", "DRUM ALT", "16 μ-law Alternative Drums samples", 112, false, 0, VintageMachineGroup.DRUMULATOR, "Alternative Drums", true),

    // Roland TR-505 (1986) — IC11 128 KB ROM 8-bit / 25 kHz bank
    TR505_SAMPLES("Roland TR-505 — Original", "TR-505", "16 original 8-bit / 25 kHz IC11 ROM samples", 112, false, 0, VintageMachineGroup.TR505, "Original (1986)", true),

    // Roland TR-707 (1985) — IC34/35/19/22 8/6-bit ROM bank
    TR707_SAMPLES("Roland TR-707 — Original", "TR-707", "16 pads from 15 original 8/6-bit ROM samples (IC34/35/19/22)", 122, false, 0, VintageMachineGroup.TR707, "Original (1985)", true),

    // Roland TR-727 (1985) — Latin percussion hardware sample bank
    TR727_SAMPLES("Roland TR-727 — Original", "TR-727", "16 pads from 15 original Latin percussion hardware samples", 122, false, 0, VintageMachineGroup.TR727, "Original (1985)", true),

    // Casio RZ-1 (1986) — CM5/CM6 8-bit / 20 kHz stock PCM ROM bank
    RZ1_SAMPLES("Casio RZ-1 — Original", "RZ-1", "16 pads from 13 original 8-bit / 20 kHz PCM ROM samples", 118, false, 0, VintageMachineGroup.RZ1, "Original (1986)", true),

    // Sequential Circuits Drumtraks (1984) — AM6070 u-law EPROM bank (16-step tune)
    DRUMTRAKS_SAMPLES("SCI Drumtraks — Original", "DRUMTRAKS", "16 pads from 13 original 8-bit µ-law EPROM samples (16-step tune)", 118, false, 0, VintageMachineGroup.DRUMTRAKS, "Original (1984)", true),

    // E-mu SP-12 (1985) — 12-bit / 26,042 Hz factory EPROM sample kits (pure samples)
    SP12_SAMPLES("E-mu SP-12 — Factory Kit A", "SP-12 A", "16 original 12-bit / 26 kHz EPROM factory samples (Acoustic)", 96, false, 0, VintageMachineGroup.SP12, "Factory Kit A (1985)", true),
    SP12_ELEC_SAMPLES("E-mu SP-12 — Factory Kit B (E-Drums)", "SP-12 B", "16 original 12-bit / 26 kHz EPROM factory samples (E-Drums)", 96, false, 0, VintageMachineGroup.SP12, "Factory Kit B (E-Drums)", true),

    // Roland TR-626 (1987) — 8-bit / 25 kHz user PCM sample kits (2x16 pads covering all 30 voices)
    TR626_SAMPLES("Roland TR-626 — Kit A (Drums)", "TR-626 A", "16 original 8-bit / 25 kHz TR-626 drum samples", 118, false, 0, VintageMachineGroup.TR626, "Kit A (Drums)", true),
    TR626_LATIN_SAMPLES("Roland TR-626 — Kit B (Alt & Latin)", "TR-626 B", "16 original 8-bit / 25 kHz TR-626 alt toms, cymbals & Latin samples", 118, false, 0, VintageMachineGroup.TR626, "Kit B (Alt & Latin)", true),

    // Curated genre presets per machine (original factory sound preserved above)
    DRUMTRAKS_SAMPLES_ELECTRO("Drumtraks — Electro / Boogie", "DTRAK ELEC", "SCI Drumtraks sample kit for Electro & Boogie", 118, true, 8, VintageMachineGroup.DRUMTRAKS, "Electro / Boogie", true),
    DRUMTRAKS_SAMPLES_SYNTHPOP("Drumtraks — Synthpop", "DTRAK SYNT", "SCI Drumtraks sample kit for 80s Synthpop", 122, true, 10, VintageMachineGroup.DRUMTRAKS, "Synthpop", true),
    DRUMTRAKS_SAMPLES_INDUSTRIAL("Drumtraks — Industrial", "DTRAK IND", "SCI Drumtraks sample kit for Industrial & EBM", 124, true, 11, VintageMachineGroup.DRUMTRAKS, "Industrial", true),
    DRUMTRAKS_SAMPLES_BOOMBAP("Drumtraks — Boom Bap", "DTRAK BBAP", "SCI Drumtraks sample kit for Boom Bap", 92, true, 5, VintageMachineGroup.DRUMTRAKS, "Boom Bap", true),
    DRUMTRAKS_SAMPLES_REGGAE("Drumtraks — Reggae / Dub", "DTRAK DUB", "SCI Drumtraks sample kit for Reggae & Dub", 78, true, 7, VintageMachineGroup.DRUMTRAKS, "Reggae / Dub", true);

    fun suggestedBpm(): Int = suggestedBpmValue
}

data class VintageDrumPatch(
    val presetId: Int = OberheimSampleBank.FIRST_ID,
    val machineId: Int = 0,
    val pitchSemitones: Float = 0f,
    val decayScale: Float = 1f,
    val level: Float = 0.95f,
    val seed: Int = 1001
) {
    val isSp12Voice: Boolean get() = Sp12SampleBank.contains(presetId)
    val isTr626Voice: Boolean get() = Tr626SampleBank.contains(presetId)
    val hasSampleVoiceDecay: Boolean get() = isSp12Voice || isTr626Voice
    val usesSampleBank: Boolean get() = OberheimSampleBank.contains(presetId) ||
        LinnDrumSampleBank.contains(presetId) || DrumulatorSampleBank.contains(presetId) ||
        Tr505SampleBank.contains(presetId) ||
        Tr707SampleBank.contains(presetId) || Tr727SampleBank.contains(presetId) ||
        Rz1SampleBank.contains(presetId) || DrumtraksSampleBank.contains(presetId) ||
        Sp12SampleBank.contains(presetId) || Tr626SampleBank.contains(presetId)
    val hasSampleTuning: Boolean get() = OberheimSampleBank.contains(presetId) ||
        LinnDrumSampleBank.hasTuning(presetId) || DrumtraksSampleBank.contains(presetId) ||
        Sp12SampleBank.contains(presetId) || Tr626SampleBank.contains(presetId)
    val hasSampleHatDecay: Boolean get() =
        LinnDrumSampleBank.drumVoice(presetId) == DrumVoice.CLOSED_HAT

    fun validated(): VintageDrumPatch {
        val rawPid = presetId.coerceIn(0, VintageDrumSynth.PRESET_COUNT - 1)
        val pid = if (VintageDrumSynth.hasActivePreset(rawPid)) rawPid else OberheimSampleBank.FIRST_ID
        val info = VintageDrumSynth.presetInfo(pid)
        if (DrumtraksSampleBank.contains(pid)) {
            return VintageDrumPatch(
                presetId = pid,
                machineId = info.machineId,
                pitchSemitones = pitchSemitones.takeIf { it.isFinite() }
                    ?.coerceIn(DrumtraksSampleBank.PITCH_MIN, DrumtraksSampleBank.PITCH_MAX) ?: 0f,
                decayScale = 1f,
                level = level.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f,
                seed = seed
            )
        }
        if (Sp12SampleBank.contains(pid)) {
            return VintageDrumPatch(
                presetId = pid,
                machineId = info.machineId,
                pitchSemitones = pitchSemitones.takeIf { it.isFinite() }
                    ?.coerceIn(Sp12SampleBank.PITCH_MIN, Sp12SampleBank.PITCH_MAX) ?: 0f,
                decayScale = decayScale.takeIf { it.isFinite() }
                    ?.coerceIn(Sp12SampleBank.DECAY_MIN, Sp12SampleBank.DECAY_MAX) ?: 1f,
                level = level.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f,
                seed = seed
            )
        }
        if (Tr626SampleBank.contains(pid)) {
            return VintageDrumPatch(
                presetId = pid,
                machineId = info.machineId,
                pitchSemitones = pitchSemitones.takeIf { it.isFinite() }
                    ?.coerceIn(Tr626SampleBank.PITCH_MIN, Tr626SampleBank.PITCH_MAX) ?: 0f,
                decayScale = decayScale.takeIf { it.isFinite() }
                    ?.coerceIn(Tr626SampleBank.DECAY_MIN, Tr626SampleBank.DECAY_MAX) ?: 1f,
                level = level.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f,
                seed = seed
            )
        }
        if (OberheimSampleBank.contains(pid) || LinnDrumSampleBank.contains(pid) ||
            DrumulatorSampleBank.contains(pid) || Tr505SampleBank.contains(pid) ||
            Tr707SampleBank.contains(pid) || Tr727SampleBank.contains(pid) ||
            Rz1SampleBank.contains(pid)
        ) {
            val limit = when {
                OberheimSampleBank.contains(pid) -> OberheimSampleBank.TUNING_LIMIT
                LinnDrumSampleBank.contains(pid) && LinnDrumSampleBank.hasTuning(pid) ->
                    LinnDrumSampleBank.TUNING_LIMIT
                else -> 0f
            }
            val hasHatDecay = LinnDrumSampleBank.drumVoice(pid) == DrumVoice.CLOSED_HAT
            return VintageDrumPatch(
                presetId = pid,
                machineId = info.machineId,
                pitchSemitones = pitchSemitones.takeIf { it.isFinite() }?.coerceIn(-limit, limit) ?: 0f,
                decayScale = if (hasHatDecay && decayScale.isFinite()) decayScale.coerceIn(0f, 2f) else 1f,
                level = level.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f,
                seed = seed
            )
        }
        error("Inactive OLD preset $pid")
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
            3 -> "TR-707"
            4 -> "TR-727"
            6 -> "DRUMULATOR"
            8 -> "TR-505"
            9 -> "RZ-1"
            10 -> "DRUMTRAKS"
            11 -> "SP-12"
            12 -> "TR-626"
            else -> "OLD"
        }
}

/** [OLD] kit generation and playback from packaged sample banks. */
object VintageDrumSynth {
    const val TAB: Int = 31
    const val PRESET_COUNT: Int = Tr626SampleBank.FIRST_ID + Tr626SampleBank.VOICE_COUNT
    val factoryBanks: List<VintageDrumGenre> = listOf(
        VintageDrumGenre.DMX_SAMPLES,
        VintageDrumGenre.LM2_SAMPLES,
        VintageDrumGenre.TR707_SAMPLES,
        VintageDrumGenre.TR727_SAMPLES,
        VintageDrumGenre.TR505_SAMPLES,
        VintageDrumGenre.RZ1_SAMPLES,
        VintageDrumGenre.DRUMTRAKS_SAMPLES,
        VintageDrumGenre.DRUMULATOR_STOCK,
        VintageDrumGenre.DRUMULATOR_ROCK,
        VintageDrumGenre.DRUMULATOR_JAZZ,
        VintageDrumGenre.DRUMULATOR_ELECTRIC1,
        VintageDrumGenre.DRUMULATOR_ELECTRIC2,
        VintageDrumGenre.DRUMULATOR_ALTERNATIVE,
        VintageDrumGenre.SP12_SAMPLES,
        VintageDrumGenre.SP12_ELEC_SAMPLES,
        VintageDrumGenre.TR626_SAMPLES,
        VintageDrumGenre.TR626_LATIN_SAMPLES
    )

    fun menuBanksFor(machine: VintageMachineGroup): List<VintageDrumGenre> = when (machine) {
        VintageMachineGroup.DMX -> listOf(
            VintageDrumGenre.DMX_SAMPLES
        )
        VintageMachineGroup.LM2 -> listOf(
            VintageDrumGenre.LM2_SAMPLES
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
        VintageMachineGroup.RZ1 -> listOf(
            VintageDrumGenre.RZ1_SAMPLES
        )
        VintageMachineGroup.DRUMTRAKS -> listOf(
            VintageDrumGenre.DRUMTRAKS_SAMPLES,
            VintageDrumGenre.DRUMTRAKS_SAMPLES_ELECTRO,
            VintageDrumGenre.DRUMTRAKS_SAMPLES_SYNTHPOP,
            VintageDrumGenre.DRUMTRAKS_SAMPLES_INDUSTRIAL,
            VintageDrumGenre.DRUMTRAKS_SAMPLES_BOOMBAP,
            VintageDrumGenre.DRUMTRAKS_SAMPLES_REGGAE
        )
        VintageMachineGroup.DRUMULATOR -> listOf(
            VintageDrumGenre.DRUMULATOR_STOCK,
            VintageDrumGenre.DRUMULATOR_ROCK,
            VintageDrumGenre.DRUMULATOR_JAZZ,
            VintageDrumGenre.DRUMULATOR_ELECTRIC1,
            VintageDrumGenre.DRUMULATOR_ELECTRIC2,
            VintageDrumGenre.DRUMULATOR_ALTERNATIVE
        )
        VintageMachineGroup.SP12 -> listOf(
            VintageDrumGenre.SP12_SAMPLES,
            VintageDrumGenre.SP12_ELEC_SAMPLES
        )
        VintageMachineGroup.TR626 -> listOf(
            VintageDrumGenre.TR626_SAMPLES,
            VintageDrumGenre.TR626_LATIN_SAMPLES
        )
        else -> factoryBanks.filter { it.machineGroup == machine }
    }

    private val wildcardBanks: List<VintageDrumGenre> = factoryBanks
        .mapNotNull { it.machineGroup }
        .distinct()
        .flatMap(::menuBanksFor)
        .distinct()

    internal fun hasActivePreset(id: Int): Boolean =
        OberheimSampleBank.contains(id) || LinnDrumSampleBank.contains(id) ||
            DrumulatorSampleBank.contains(id) || Tr505SampleBank.contains(id) ||
            Tr707SampleBank.contains(id) || Tr727SampleBank.contains(id) ||
            Rz1SampleBank.contains(id) || DrumtraksSampleBank.contains(id) ||
            Sp12SampleBank.contains(id) || Tr626SampleBank.contains(id)

    fun presetInfo(presetId: Int): VintagePresetInfo {
        val id = presetId.coerceIn(0, PRESET_COUNT - 1)
        return OberheimSampleBank.info(id) ?: LinnDrumSampleBank.info(id)
            ?: DrumulatorSampleBank.info(id)
            ?: Tr505SampleBank.info(id) ?: Tr707SampleBank.info(id)
            ?: Tr727SampleBank.info(id) ?: Rz1SampleBank.info(id)
            ?: DrumtraksSampleBank.info(id) ?: Sp12SampleBank.info(id)
            ?: Tr626SampleBank.info(id)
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
            ?: Tr626SampleBank.drumVoice(presetId)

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
            val initialPads = if (resolved.isModern) emptySet() else activePadIndices
            val pads = when (machine) {
                VintageMachineGroup.LM2 -> LinnDrumSampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.DRUMULATOR ->
                    DrumulatorSampleBank.generateKit(resolved, initialPads, checkCancelled)
                VintageMachineGroup.TR505 ->
                    Tr505SampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.TR707 ->
                    Tr707SampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.TR727 ->
                    Tr727SampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.RZ1 ->
                    Rz1SampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.DRUMTRAKS ->
                    DrumtraksSampleBank.generateKit(initialPads, checkCancelled)
                VintageMachineGroup.SP12 ->
                    Sp12SampleBank.generateKit(resolved, initialPads, checkCancelled)
                VintageMachineGroup.TR626 ->
                    Tr626SampleBank.generateKit(resolved, initialPads, checkCancelled)
                else -> OberheimSampleBank.generateKit(machine, initialPads, checkCancelled)
            }
            return resolved to if (resolved.isModern) {
                VintageSampleStyle.apply(resolved, pads, activePadIndices, checkCancelled)
            } else pads
        }
        error("OLD genre ${resolved.name} has no sample bank")
    }

    private fun renderSampleBank(
        patch: VintageDrumPatch,
        velocity: Int = 127,
        checkCancelled: () -> Unit
    ): FloatArray {
        val out = when {
            LinnDrumSampleBank.contains(patch.presetId) ->
                LinnDrumSampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            DrumulatorSampleBank.contains(patch.presetId) ->
                DrumulatorSampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr505SampleBank.contains(patch.presetId) ->
                Tr505SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr707SampleBank.contains(patch.presetId) ->
                Tr707SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr727SampleBank.contains(patch.presetId) ->
                Tr727SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Rz1SampleBank.contains(patch.presetId) ->
                Rz1SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            DrumtraksSampleBank.contains(patch.presetId) ->
                DrumtraksSampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Sp12SampleBank.contains(patch.presetId) ->
                Sp12SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            Tr626SampleBank.contains(patch.presetId) ->
                Tr626SampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
            else -> OberheimSampleBank.render(patch, OfflineRenderRate.current, checkCancelled)
        }
        VintageDacDsp.applyVelocityInPlace(out, OfflineRenderRate.current, velocity)
        return out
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
