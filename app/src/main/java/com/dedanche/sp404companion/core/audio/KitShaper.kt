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

fun HandPercGenre.suggestedBpm(): Int = when (this) {
    HandPercGenre.SALSA_CUBANA -> 118
    HandPercGenre.SAMBA_BATUCADA -> 132
    HandPercGenre.CUMBIA_COLOMBIA -> 98
    HandPercGenre.BOSSA_NOVA -> 124
    HandPercGenre.AFRO_PERUVIAN -> 108
    HandPercGenre.MERENGUE_BACHATA -> 136
    HandPercGenre.REGGAETON_PERREO -> 94
    HandPercGenre.BAILE_FUNK_RIO -> 130
    HandPercGenre.TIMBA_TIMBALES -> 116
    HandPercGenre.MARACATU_NORDESTE -> 104
    HandPercGenre.ANY -> 116
}

fun DubSirenGenre.suggestedBpm(): Int = when (this) {
    DubSirenGenre.ROOTS_DUB_SIREN -> 78
    DubSirenGenre.STEPPERS_ALARM -> 136
    DubSirenGenre.DANCEHALL_LASER -> 96
    DubSirenGenre.SOUNDSYSTEM_DROP -> 84
    DubSirenGenre.SPACE_ECHO_SFX -> 88
    DubSirenGenre.JUNGLE_RUDEBOY -> 172
    DubSirenGenre.ANY -> 96
}

fun CircuitBentGenre.suggestedBpm(): Int = when (this) {
    CircuitBentGenre.SPEAK_BENT -> 110
    CircuitBentGenre.CLOCK_STARVED_TOY -> 124
    CircuitBentGenre.DATA_CORRUPTION -> 144
    CircuitBentGenre.ATARI_PUNK_ZAP -> 136
    CircuitBentGenre.GLITCH_TOY_PERC -> 150
    CircuitBentGenre.LOFI_MODEM_CHAOS -> 132
    CircuitBentGenre.ANY -> 128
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
    HybridKitGenre.AFRO_WORLD_HYBRID -> 116
    HybridKitGenre.EAST_ASIAN_CINEMA -> 104
    HybridKitGenre.RAVE_CLUB_90S -> 136
    HybridKitGenre.GLITCH_CIRCUIT_HYB -> 148
    HybridKitGenre.ANY -> 128
}

fun MembraneDrumGenre.suggestedBpm(): Int = when (this) {
    MembraneDrumGenre.TAIKO_CINEMA -> 108
    MembraneDrumGenre.FRAME_BODHRAN -> 116
    MembraneDrumGenre.ORCHESTRAL_TOM -> 100
    MembraneDrumGenre.TABLA_DOHOL -> 104
    MembraneDrumGenre.INDUSTRIAL_MEM -> 136
    MembraneDrumGenre.MARCHING_CORPS -> 124
    MembraneDrumGenre.BRAZIL_BATUCADA -> 130
    MembraneDrumGenre.TRIBAL_RITUAL -> 98
    MembraneDrumGenre.ANY -> 112
}

fun BrassHornGenre.suggestedBpm(): Int = when (this) {
    BrassHornGenre.TRAP_TUBA -> 142
    BrassHornGenre.FUNK_SECTION -> 106
    BrassHornGenre.MIAMI_BASS_HORN -> 128
    BrassHornGenre.JAZZ_MUTED -> 90
    BrassHornGenre.ORCH_STAB -> 132
    BrassHornGenre.AFROBEAT_HORNS -> 112
    BrassHornGenre.REGGAE_STEPPERS_HORN -> 82
    BrassHornGenre.DRILL_DARK_BRASS -> 144
    BrassHornGenre.ANY -> 120
}

fun SuperPluckGenre.suggestedBpm(): Int = when (this) {
    SuperPluckGenre.PROG_HOUSE_PLK -> 126
    SuperPluckGenre.MELODIC_TRAP -> 140
    SuperPluckGenre.SYNTHWAVE_80S -> 112
    SuperPluckGenre.UKG_PLUCK -> 134
    SuperPluckGenre.TRANCE_ARP -> 138
    SuperPluckGenre.AFRO_DANCEHALL_PLK -> 108
    SuperPluckGenre.HYPERPOP_GLITCH_PLK -> 152
    SuperPluckGenre.LOFI_TAPE_HARP -> 86
    SuperPluckGenre.ANY -> 128
}

fun ClubStabGenre.suggestedBpm(): Int = when (this) {
    ClubStabGenre.HOUSE_90S_M1 -> 124
    ClubStabGenre.UKG_2STEP -> 134
    ClubStabGenre.JUNGLE_RAVE -> 168
    ClubStabGenre.DEEP_HOUSE -> 120
    ClubStabGenre.FRENCH_TOUCH -> 125
    ClubStabGenre.DETROIT_TECHNO_CHORD -> 132
    ClubStabGenre.HARDCORE_BREAKBEAT_92 -> 154
    ClubStabGenre.AMAPIANO_JAZZ_CHORD -> 113
    ClubStabGenre.ANY -> 126
}

fun AfricanPercGenre.suggestedBpm(): Int = when (this) {
    AfricanPercGenre.WEST_AFRICAN_MANDE -> 118
    AfricanPercGenre.AFROBEAT_LAGOS -> 114
    AfricanPercGenre.AMAPIANO_LOG -> 113
    AfricanPercGenre.ETHIO_GROOVE -> 108
    AfricanPercGenre.CONGOLESE_SOUKOUS -> 132
    AfricanPercGenre.NYABINGHI_ROOTS -> 86
    AfricanPercGenre.GNAGA_MOROCCAN -> 104
    AfricanPercGenre.AFRO_HOUSE_TRIBAL -> 123
    AfricanPercGenre.SHONA_MBIRA_ZIM -> 116
    AfricanPercGenre.SENEGAL_SABAR -> 134
    AfricanPercGenre.ANY -> 116
}

fun AsianPercGenre.suggestedBpm(): Int = when (this) {
    AsianPercGenre.TAIKO_MATSURI -> 126
    AsianPercGenre.JAVANESE_GAMELAN -> 88
    AsianPercGenre.BALINESE_KECAK -> 136
    AsianPercGenre.CHINESE_OPERA_PERC -> 122
    AsianPercGenre.KOREAN_SAMULNORI -> 132
    AsianPercGenre.ZEN_TEMPLE -> 74
    AsianPercGenre.OKINAWA_EISA -> 118
    AsianPercGenre.TIBETAN_SINGING -> 68
    AsianPercGenre.INDIAN_MRIDANGAM -> 106
    AsianPercGenre.VIETNAMESE_DAN_DA -> 94
    AsianPercGenre.ANY -> 118
}

data class KitShapingConfig(
    val dynamics: KitDynamicsMode = KitDynamicsMode.HARD_127,
    val tailLimit: TailLimitMode = TailLimitMode.FULL,
    val seed: Int = 404,
    val masterColor: MasterColorMode = MasterColorMode.CLEAN
)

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
            val stereo = pad.stereoPcm
            if (stereo != null && stereo.isNotEmpty()) {
                val rate = DrumSynth.SAMPLE_RATE
                val frames = stereo.size / 2
                val left = applyTailLimit(ShortArray(frames) { stereo[it * 2] }, tailLimit.maxSeconds, rate)
                val right = applyTailLimit(ShortArray(frames) { stereo[it * 2 + 1] }, tailLimit.maxSeconds, rate)
                val interleaved = ShortArray(left.size * 2) { if (it % 2 == 0) left[it / 2] else right[it / 2] }
                val colored = MasterColorProcessor.processInterleaved(interleaved, 2, masterColor, rate)
                val velocity = vel.coerceIn(1, 127) / 127.0
                val offset = (20 * kotlin.math.log10(0.28 + 0.72 * Math.pow(velocity, 1.3))).toFloat()
                val shaped = AudioDecoder.matchHeadroom(colored, voiceHeadroomDbfs(pad) + offset)
                val mono = ShortArray(shaped.size / 2) { ((shaped[it * 2].toInt() + shaped[it * 2 + 1]) / 2).toShort() }
                return@mapIndexed pad.copy(pcm = mono, stereoPcm = shaped)
            }
            val basePcm = if (vel == 127 && pad.pcm.isNotEmpty()) {
                pad.pcm
            } else {
                when {
                    pad.drumPatch != null -> DrumSynth.render(pad.drumPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.fmPatch != null -> FmDrumSynth.render(pad.fmPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.modalPatch != null -> ModalDrumSynth.render(pad.modalPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.chipPatch != null -> ChipDrumSynth.render(pad.chipPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.additivePatch != null -> AdditiveDrumSynth.render(pad.additivePatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.chordPatch != null -> ChordStabSynth.render(pad.chordPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.percPatch != null -> HandPercSynth.render(pad.percPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.sfxPatch != null -> DubSirenSynth.render(pad.sfxPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.bentPatch != null -> CircuitBentSynth.render(pad.bentPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.membranePatch != null -> MembraneDrumSynth.renderPad(pad.membranePatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.brassPatch != null -> BrassHornSynth.renderPad(pad.brassPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.pluckPatch != null -> SuperPluckSynth.renderPad(pad.pluckPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.clubStabPatch != null -> ClubStabSynth.renderPad(pad.clubStabPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.africanPercPatch != null -> AfricanPercSynth.renderPad(pad.africanPercPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                    pad.asianPercPatch != null -> AsianPercSynth.renderPad(pad.asianPercPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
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
            val padGain = pad.drumPatch?.level ?: pad.fmPatch?.level ?: pad.modalPatch?.level ?: pad.chipPatch?.level ?: pad.additivePatch?.level ?: pad.chordPatch?.level ?: pad.percPatch?.level ?: pad.sfxPatch?.level ?: pad.bentPatch?.level ?: pad.membranePatch?.level ?: pad.brassPatch?.level ?: pad.pluckPatch?.level ?: pad.clubStabPatch?.level ?: pad.africanPercPatch?.level ?: pad.asianPercPatch?.level ?: pad.sub808Patch?.level ?: 1f
            val scaled = AudioDecoder.matchHeadroom(colored, targetRmsDbfs = targetDbfs, postGain = padGain.toDouble().coerceIn(0.0, 1.0))
            pad.copy(pcm = if (pad.isWorldPercussion()) reservePercussionHeadroom(scaled) else scaled, stereoPcm = null)
        }
    }

    private fun voiceHeadroomDbfs(pad: KitPad): Float {
        if (pad.sub808Patch != null) return -13.5f
        if (pad.chordPatch != null || pad.clubStabPatch != null) return -15.5f
        if (pad.brassPatch != null || pad.pluckPatch != null) return -15.0f
        if (pad.africanPercPatch != null) {
            return if (pad.africanPercPatch.voiceType == AfricanPercVoice.SHEKERE_RATTLE) -18.0f else -14.5f
        }
        if (pad.asianPercPatch != null) {
            return when (pad.asianPercPatch.voiceType) {
                AsianPercVoice.CHAPPA_CYMBAL, AsianPercVoice.TAIKO_RIM, AsianPercVoice.HYOSHIGI_CLACK -> -17.5f
                else -> -14.5f
            }
        }
        if (pad.membranePatch != null) {
            return if (pad.membranePatch.role == MembranePadRole.RIM_CLICK) -17.5f else -14.0f
        }
        if (pad.sfxPatch != null) return -16.5f
        if (pad.bentPatch != null) return -15.0f
        if (pad.percPatch != null) {
            return if (pad.percPatch.body == HandPercBody.SHAKER_GUIRO) -18.5f else -14.5f
        }
        val voice = pad.drumPatch?.voice
            ?: pad.fmPatch?.voice
            ?: pad.modalPatch?.voice
            ?: pad.chipPatch?.voice
            ?: pad.additivePatch?.voice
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
        if (kotlin.math.abs(gain - 1.0) < 1e-5) return pcm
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

    private fun applyTailLimitFloat(pcm: FloatArray, maxSeconds: Float?, sampleRate: Int): FloatArray {
        if (maxSeconds == null || pcm.isEmpty()) return pcm
        val maxSamples = (maxSeconds * sampleRate).toInt().coerceAtLeast(sampleRate / 20)
        if (pcm.size <= maxSamples) return pcm

        val out = pcm.copyOf(maxSamples)
        val fadeSamples = maxOf((maxSamples * 0.25).toInt(), (sampleRate * 0.015).toInt()).coerceAtMost(maxSamples)
        val fadeStart = maxSamples - fadeSamples
        for (i in 0 until fadeSamples) {
            val phase = PI * i.toDouble() / fadeSamples.toDouble()
            val env = 0.5 * (1.0 + cos(phase))
            out[fadeStart + i] = (out[fadeStart + i] * env).toFloat()
        }
        out[out.lastIndex] = 0f
        return out
    }

    fun hasPatch(pad: KitPad): Boolean =
        pad.drumPatch != null || pad.fmPatch != null || pad.modalPatch != null ||
            pad.chipPatch != null || pad.additivePatch != null || pad.chordPatch != null ||
            pad.percPatch != null || pad.sfxPatch != null || pad.bentPatch != null ||
            pad.membranePatch != null || pad.brassPatch != null || pad.pluckPatch != null ||
            pad.clubStabPatch != null || pad.africanPercPatch != null || pad.asianPercPatch != null ||
            pad.sub808Patch != null

    private fun renderPatchFloat(pad: KitPad, velocity: Int, checkCancelled: () -> Unit): FloatArray? {
        if (!hasPatch(pad)) return null
        return FloatRenderCapture.capture {
            when {
                pad.drumPatch != null -> DrumSynth.render(pad.drumPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.fmPatch != null -> FmDrumSynth.render(pad.fmPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.modalPatch != null -> ModalDrumSynth.render(pad.modalPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.chipPatch != null -> ChipDrumSynth.render(pad.chipPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.additivePatch != null -> AdditiveDrumSynth.render(pad.additivePatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.chordPatch != null -> ChordStabSynth.render(pad.chordPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.percPatch != null -> HandPercSynth.render(pad.percPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.sfxPatch != null -> DubSirenSynth.render(pad.sfxPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.bentPatch != null -> CircuitBentSynth.render(pad.bentPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.membranePatch != null -> MembraneDrumSynth.renderPad(pad.membranePatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.brassPatch != null -> BrassHornSynth.renderPad(pad.brassPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.pluckPatch != null -> SuperPluckSynth.renderPad(pad.pluckPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.clubStabPatch != null -> ClubStabSynth.renderPad(pad.clubStabPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.africanPercPatch != null -> AfricanPercSynth.renderPad(pad.africanPercPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.asianPercPatch != null -> AsianPercSynth.renderPad(pad.asianPercPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.sub808Patch != null -> Sub808Synth.render(
                    patch = pad.sub808Patch.copy(level = 1f),
                    overrideNote = pad.sub808Patch.rootNote,
                    velocity = velocity,
                    fromNote = pad.sub808Patch.glideFromNote,
                    checkCancelled = checkCancelled
                )
                else -> ShortArray(0)
            }
        }
    }

    /**
     * Convenience single-pad overload returning the mono/interleaved Float32 export array directly.
     */
    fun resolvePadFloatForExport(
        pad: KitPad,
        dynamics: KitDynamicsMode = KitDynamicsMode.HARD_127,
        tailLimit: TailLimitMode = TailLimitMode.FULL,
        seed: Int = 404,
        masterColor: MasterColorMode = MasterColorMode.CLEAN,
        exportStereo: Boolean = false,
        checkCancelled: () -> Unit = {}
    ): FloatArray = resolvePadFloatForExport(
        pad = pad,
        padsInKit = listOf(pad),
        config = KitShapingConfig(dynamics = dynamics, tailLimit = tailLimit, seed = seed, masterColor = masterColor),
        exportStereo = exportStereo,
        checkCancelled = checkCancelled
    ).first

    /**
     * Re-renders [pad] in native 32-bit float from its patch (when available) through the full
     * float shaping chain, avoiding any 16-bit intermediate quantization for 24-bit and 32-bit float exports.
     */
    fun resolvePadFloatForExport(
        pad: KitPad,
        padsInKit: List<KitPad>,
        config: KitShapingConfig?,
        exportStereo: Boolean,
        checkCancelled: () -> Unit = {}
    ): Pair<FloatArray, Int> {
        if (pad.pcm.isEmpty()) return FloatArray(0) to 1
        if (pad.preserveRenderedAudio) {
            val (pcm, channels) = pad.resolvedPcm(exportStereo)
            return FloatArray(pcm.size) { pcm[it] / 32768f } to channels
        }
        val cfg = config ?: KitShapingConfig()
        val rng = Random(cfg.seed xor 0x5A17)
        var vel = 127
        for (p in padsInKit) {
            val drawn = pickVelocityForPad(p.padIndex, cfg.dynamics, rng)
            if (p.padIndex == pad.padIndex) {
                vel = drawn
                break
            }
        }

        val rawFloat = renderPatchFloat(pad, vel, checkCancelled)
        if (rawFloat == null || rawFloat.isEmpty()) {
            val (shortPcm, ch) = pad.resolvedPcm(exportStereo)
            return FloatArray(shortPcm.size) { shortPcm[it] / 32768.0f } to ch
        }

        val trimmed = applyTailLimitFloat(rawFloat, cfg.tailLimit.maxSeconds, DrumSynth.SAMPLE_RATE)
        val voiceBaseDbfs = voiceHeadroomDbfs(pad)
        val dynamic = vel.coerceIn(1, 127) / 127.0
        val velOffsetDb = (20.0 * kotlin.math.log10(0.28 + 0.72 * Math.pow(dynamic, 1.3))).toFloat()
        val targetDbfs = voiceBaseDbfs + velOffsetDb
        val colored = MasterColorProcessor.processFloat(trimmed, cfg.masterColor, DrumSynth.SAMPLE_RATE)
        val padGain = pad.drumPatch?.level ?: pad.fmPatch?.level ?: pad.modalPatch?.level ?: pad.chipPatch?.level ?: pad.additivePatch?.level ?: pad.chordPatch?.level ?: pad.percPatch?.level ?: pad.sfxPatch?.level ?: pad.bentPatch?.level ?: pad.membranePatch?.level ?: pad.brassPatch?.level ?: pad.pluckPatch?.level ?: pad.clubStabPatch?.level ?: pad.africanPercPatch?.level ?: pad.asianPercPatch?.level ?: pad.sub808Patch?.level ?: 1f
        val scaled = AudioDecoder.matchHeadroomFloat(colored, targetRmsDbfs = targetDbfs, postGain = padGain.toDouble().coerceIn(0.0, 1.0))
        val monoFloat = if (pad.isWorldPercussion()) reservePercussionHeadroomFloat(scaled) else scaled
        if (!exportStereo || monoFloat.isEmpty()) return monoFloat to 1
        val stereoFloat = SynthAudioCommon.renderStereoFromMonoFloat(pad, monoFloat)
        return if (stereoFloat.size >= 2) stereoFloat to 2 else monoFloat to 1
    }

    /**
     * Resolves a -1.0 dBTP true-peak limited and TPDF noise-shaped 16-bit PCM array directly
     * from native Float32 synthesis when [pad] has a patch; falls back to [pad.resolvedPcm] otherwise.
     */
    fun resolvePadMastered16BitForExport(
        pad: KitPad,
        padsInKit: List<KitPad>,
        config: KitShapingConfig?,
        exportStereo: Boolean,
        checkCancelled: () -> Unit = {}
    ): Pair<ShortArray, Int> {
        if (pad.pcm.isEmpty() || !hasPatch(pad)) return pad.resolvedPcm(exportStereo)
        val (floatPcm, ch) = resolvePadFloatForExport(pad, padsInKit, config, exportStereo, checkCancelled)
        val limited = ExportDspMastering.limitTruePeakFloat(floatPcm, ch, DrumSynth.SAMPLE_RATE, ceilingDb = -1.0)
        return ExportDspMastering.ditherFloatTo16Bit(limited, ch, noiseShape = true) to ch
    }
}
