package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

enum class TailLimitMode(val label: String, val maxSeconds: Float?) {
    FULL("FULL", null),
    MED_08S("MED 0.8S", 0.80f),
    TIGHT_035S("TIGHT 0.35S", 0.35f)
}

enum class KitDynamicsMode(val label: String) {
    HARD_127("HARD 127"),
    DYNAMIC("DYNAMIC 85-127"),
    WARM("WARM 70-100")
}

fun KitFlavor.suggestedBpm(): Int = when (this) {
    KitFlavor.TRAP_DRILL -> 142
    KitFlavor.BOOM_BAP -> 92
    KitFlavor.LOFI_CHILL -> 78
    KitFlavor.ELECTRO_808 -> 124
    KitFlavor.PHONK_DRIFT -> 130
    KitFlavor.HOUSE_909 -> 126
    KitFlavor.DNB_JUNGLE -> 174
    KitFlavor.UK_GARAGE -> 134
    KitFlavor.JERSEY_CLUB -> 140
    KitFlavor.RAGE_HYPER -> 152
    KitFlavor.TECHNO_CLUB -> 135
    KitFlavor.DUB_REGGAE -> 74
    KitFlavor.DANCEHALL_90S -> 96
    KitFlavor.BAILE_FUNK -> 130
    KitFlavor.NEO_SOUL -> 84
    KitFlavor.REGGAETON -> 94
    KitFlavor.FOOTWORK_JUKE -> 160
    KitFlavor.ACID_RAVE -> 136
    KitFlavor.AFROBEATS -> 104
    KitFlavor.AMAPIANO_LOG -> 113
    KitFlavor.BREAKCORE_IDM -> 178
    KitFlavor.MIAMI_BASS -> 128
    KitFlavor.SYNTHWAVE_80S -> 108
    KitFlavor.WEST_COAST -> 95
    KitFlavor.RANDOM -> 115
}

fun Sub808Genre.suggestedBpm(): Int = when (this) {
    Sub808Genre.ACID_303 -> 134
    Sub808Genre.AFROBEATS -> 104
    Sub808Genre.DONK_BOUNCE -> 148
    Sub808Genre.MIAMI_BASS -> 128
    Sub808Genre.TRAP_DRILL -> 142
    Sub808Genre.BOOM_BAP -> 92
    Sub808Genre.LOFI_CHILL -> 78
    Sub808Genre.ELECTRO_808 -> 124
    Sub808Genre.DETROIT_REESE -> 128
    Sub808Genre.FUTURE_SCOOP -> 130
    Sub808Genre.PHONK_DRIFT -> 130
    Sub808Genre.DNB_ROLLER -> 174
    Sub808Genre.WEST_COAST -> 95
    Sub808Genre.AMAPIANO_LOG -> 113
    Sub808Genre.UK_GARAGE -> 134
    Sub808Genre.JERSEY_CLUB -> 140
    Sub808Genre.RAGE_HYPER -> 152
    Sub808Genre.TECHNO_RUMBLE -> 135
    Sub808Genre.DUB_REGGAE -> 74
    Sub808Genre.DANCEHALL_90S -> 96
    Sub808Genre.BAILE_FUNK -> 130
    Sub808Genre.NEO_SOUL -> 84
    Sub808Genre.FOOTWORK_JUKE -> 160
    Sub808Genre.ANY -> 125
}


fun FmDrumGenre.suggestedBpm(): Int = when (this) {
    FmDrumGenre.DIGITONE_CLUB -> 128
    FmDrumGenre.VOLCA_METALLIC -> 132
    FmDrumGenre.DX_80S_ELECTRO -> 122
    FmDrumGenre.INDUSTRIAL_CLANG -> 138
    FmDrumGenre.GLITCH_IDM -> 145
    FmDrumGenre.DUB_TECHNO_STAB -> 120
    FmDrumGenre.HYPER_ZAP -> 152
    FmDrumGenre.AMBIENT_BELL -> 90
    FmDrumGenre.LIQUID_DNB -> 174
    FmDrumGenre.PC98_ARCADE_FM -> 132
    FmDrumGenre.DANCEHALL_90S -> 96
    FmDrumGenre.ANY -> 126
}


fun ModalDrumGenre.suggestedBpm(): Int = when (this) {
    ModalDrumGenre.AMAPIANO_LOG -> 113
    ModalDrumGenre.TABLA_INDIAN -> 100
    ModalDrumGenre.AFRO_TALKING -> 108
    ModalDrumGenre.DUB_ROOTS -> 76
    ModalDrumGenre.BAILE_ATABAQUE -> 130
    ModalDrumGenre.CARIBBEAN_STEEL -> 118
    ModalDrumGenre.DANCEHALL_90S -> 96
    ModalDrumGenre.NEO_SOUL_WOOD -> 85
    ModalDrumGenre.GAMELAN_BRONZE -> 96
    ModalDrumGenre.JAPANESE_TAIKO -> 124
    ModalDrumGenre.INDUSTRIAL_PIPE -> 136
    ModalDrumGenre.ANY -> 112
}


fun ChipDrumGenre.suggestedBpm(): Int = when (this) {
    ChipDrumGenre.GAMEBOY_DMG -> 125
    ChipDrumGenre.NES_2A03 -> 130
    ChipDrumGenre.YM2149_ATARI -> 120
    ChipDrumGenre.SID_C64 -> 118
    ChipDrumGenre.CHIP_PHONK -> 132
    ChipDrumGenre.HYPER_CHIP -> 154
    ChipDrumGenre.FOOTWORK_8BIT -> 160
    ChipDrumGenre.MEGA_DRIVE_PSG -> 128
    ChipDrumGenre.ARCADE_ZAP -> 135
    ChipDrumGenre.DANCEHALL_90S -> 96
    ChipDrumGenre.ANY -> 128
}

fun AdditiveDrumGenre.suggestedBpm(): Int = when (this) {
    AdditiveDrumGenre.CRYSTAL_GLASS -> 124
    AdditiveDrumGenre.METALLIC_GONG -> 110
    AdditiveDrumGenre.LASER_SPECTRAL -> 148
    AdditiveDrumGenre.DRILL_BELL_DARK -> 142
    AdditiveDrumGenre.DUB_CHORD_PARTIAL -> 118
    AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> 156
    AdditiveDrumGenre.HOLLOW_CHIME -> 106
    AdditiveDrumGenre.WAREHOUSE_CLANK -> 136
    AdditiveDrumGenre.AMBIENT_SHIMMER -> 88
    AdditiveDrumGenre.SYNTH_ORGAN_BASS -> 122
    AdditiveDrumGenre.DANCEHALL_90S -> 96
    AdditiveDrumGenre.ANY -> 128
}

fun WestCoastGenre.suggestedBpm(): Int = when (this) {
    WestCoastGenre.BUCHLA_BONGO -> 120
    WestCoastGenre.SERGE_MODULAR -> 128
    WestCoastGenre.WEST_INDUSTRIAL -> 136
    WestCoastGenre.DON_CONGA -> 118
    WestCoastGenre.LIQUID_ACID_FOLD -> 132
    WestCoastGenre.TAPE_MODULAR_LOFI -> 86
    WestCoastGenre.COMPLEX_LASER_TRAP -> 140
    WestCoastGenre.BRONZE_FOLD -> 124
    WestCoastGenre.VACTROL_GLITCH -> 134
    WestCoastGenre.CLUB_WEST_GROOVE -> 126
    WestCoastGenre.DANCEHALL_90S -> 96
    WestCoastGenre.ANY -> 126
}

fun ChordStabGenre.suggestedBpm(): Int = when (this) {
    ChordStabGenre.DUB_TECHNO -> 122
    ChordStabGenre.HOUSE_90S_M1 -> 124
    ChordStabGenre.LOFI_JAZZ_SP -> 84
    ChordStabGenre.NEO_SOUL_CHORD -> 88
    ChordStabGenre.DETROIT_RAVE -> 134
    ChordStabGenre.TRANCE_EUPHORIA -> 138
    ChordStabGenre.BOOM_BAP_SOUL -> 90
    ChordStabGenre.TRAP_DARK_PAD -> 138
    ChordStabGenre.SYNTHWAVE_BRASS -> 116
    ChordStabGenre.UKG_SPEED_CHORD -> 134
    ChordStabGenre.DANCEHALL_90S -> 96
    ChordStabGenre.ANY -> 118
}

fun HybridKitGenre.suggestedBpm(): Int = when (this) {
    HybridKitGenre.ACID_TECHNO_HYBRID -> 136
    HybridKitGenre.PHONK_MEMPHIS_HYBRID -> 130
    HybridKitGenre.TRAP_DRILL_HYBRID -> 142
    HybridKitGenre.UKG_2STEP_HYBRID -> 134
    HybridKitGenre.AMAPIANO_AFRO_HYBRID -> 113
    HybridKitGenre.INDUSTRIAL_HYBRID -> 138
    HybridKitGenre.HYPER_GLITCH_HYBRID -> 150
    HybridKitGenre.BOOMBAP_90S_HYBRID -> 92
    HybridKitGenre.DUB_SOUNDSYSTEM_HYBRID -> 84
    HybridKitGenre.DANCEHALL_90S_HYBRID -> 96
    HybridKitGenre.DNB_JUNGLE_HYBRID -> 174
    HybridKitGenre.ANY -> 128
}

object KitShaper {

    fun shapeKit(
        pads: List<KitPad>,
        dynamics: KitDynamicsMode,
        tailLimit: TailLimitMode,
        seed: Int,
        masterColor: MasterColorMode = MasterColorMode.CLEAN,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val rng = Random(seed xor 0x5A17)
        val velocities = pads.map { pickVelocityForPad(it.padIndex, dynamics, rng) }
        return AudioRenderWorkers.mapIndexed(pads) { index, pad ->
            checkCancelled()
            val vel = velocities[index]
            if (pad.padIndex !in activePadIndices) return@mapIndexed pad
            val basePcm = if (vel == 127 && pad.pcm.isNotEmpty()) {
                pad.pcm
            } else {
                when {
                    pad.drumPatch != null -> DrumSynth.render(pad.drumPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.fmPatch != null -> FmDrumSynth.render(pad.fmPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.modalPatch != null -> ModalDrumSynth.render(pad.modalPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.chipPatch != null -> ChipDrumSynth.render(pad.chipPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.additivePatch != null -> AdditiveDrumSynth.render(pad.additivePatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.westCoastPatch != null -> WestCoastDrumSynth.render(pad.westCoastPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.chordPatch != null -> ChordStabSynth.render(pad.chordPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.sub808Patch != null -> Sub808Synth.render(
                        patch = pad.sub808Patch.copy(level = 1f),
                        overrideNote = pad.sub808Patch.rootNote,
                        velocity = vel,
                        fromNote = pad.sub808Patch.glideFromNote,
                        checkCancelled = checkCancelled
                    )
                    else -> scalePcmLinear(pad.pcm, vel / 127.0)
                }
            }
            val trimmed = applyTailLimit(basePcm, tailLimit.maxSeconds, DrumSynth.SAMPLE_RATE)
            val voiceBaseDbfs = voiceHeadroomDbfs(pad)
            val dynamic = vel.coerceIn(1, 127) / 127.0
            val velOffsetDb = (20.0 * kotlin.math.log10(0.28 + 0.72 * Math.pow(dynamic, 1.3))).toFloat()
            val targetDbfs = voiceBaseDbfs + velOffsetDb
            val colored = MasterColorProcessor.process(trimmed, masterColor, DrumSynth.SAMPLE_RATE)
            val normalized = AudioDecoder.matchHeadroom(colored, targetRmsDbfs = targetDbfs)
            val padGain = pad.drumPatch?.level ?: pad.fmPatch?.level ?: pad.modalPatch?.level ?: pad.chipPatch?.level ?: pad.additivePatch?.level ?: pad.westCoastPatch?.level ?: pad.chordPatch?.level ?: pad.sub808Patch?.level ?: 1f
            pad.copy(pcm = scalePcmLinear(normalized, padGain.toDouble().coerceIn(0.0, 1.0)))
        }
    }

    private fun voiceHeadroomDbfs(pad: KitPad): Float {
        if (pad.sub808Patch != null) return -13.5f
        if (pad.chordPatch != null) return -15.5f
        val voice = pad.drumPatch?.voice
            ?: pad.fmPatch?.voice
            ?: pad.modalPatch?.voice
            ?: pad.chipPatch?.voice
            ?: pad.additivePatch?.voice
            ?: pad.westCoastPatch?.voice
        return when (voice) {
            DrumVoice.KICK -> -13.5f
            DrumVoice.SNARE, DrumVoice.CLAP -> -14.5f
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.SHAKER, DrumVoice.CYMBAL -> -18.5f
            else -> -15.5f
        }
    }

    private fun pickVelocityForPad(padIndex: Int, mode: KitDynamicsMode, rng: Random): Int = when (mode) {
        KitDynamicsMode.HARD_127 -> 127
        KitDynamicsMode.DYNAMIC -> {
            if (padIndex in setOf(0, 2, 3)) rng.nextInt(118, 128) else rng.nextInt(85, 115)
        }
        KitDynamicsMode.WARM -> rng.nextInt(70, 101)
    }

    private fun scalePcmLinear(pcm: ShortArray, gain: Double): ShortArray {
        val out = ShortArray(pcm.size)
        for (i in pcm.indices) {
            out[i] = (pcm[i] * gain).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun applyTailLimit(pcm: ShortArray, maxSeconds: Float?, sampleRate: Int): ShortArray {
        if (maxSeconds == null || pcm.isEmpty()) return pcm
        val maxSamples = (maxSeconds * sampleRate).toInt().coerceAtLeast(sampleRate / 20)
        if (pcm.size <= maxSamples) return pcm

        val out = pcm.copyOf(maxSamples)
        val fadeSamples = maxOf((maxSamples * 0.25).toInt(), (sampleRate * 0.015).toInt()).coerceAtMost(maxSamples)
        val fadeStart = maxSamples - fadeSamples
        for (i in 0 until fadeSamples) {
            val phase = PI * i.toDouble() / fadeSamples.toDouble()
            val env = 0.5 * (1.0 + cos(phase))
            out[fadeStart + i] = (out[fadeStart + i] * env).toInt().coerceIn(-32767, 32767).toShort()
        }
        out[out.lastIndex] = 0
        return out
    }
}
