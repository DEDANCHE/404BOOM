package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Bundled Yamaha RX5 (1986) WRC01-WRC04 ROM cartridge voices.
 * Preserves exact original 8-bit and 12-bit linear PCM quantization at 25,000 Hz.
 */
internal object Rx5SampleBank {
    const val FIRST_ID = DrumulatorSampleBank.FIRST_ID + DrumulatorSampleBank.VOICE_COUNT
    const val PRESET_SIZE = 16
    const val PRESET_COUNT = 6
    const val VOICE_COUNT = 84
    const val MACHINE = 7
    const val PLAYBACK_HZ = 25_000
    const val PITCH_MIN = -36f
    const val PITCH_MAX = 24f
    const val ATTACK_MAX_MS = 200f
    const val DECAY_MIN = 0.05f
    const val DECAY_MAX = 1.0f
    const val BEND_LIMIT = 24f

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val folder: String,
        val resource: String,
        val bitDepth: Int,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice? = null,
        val nominalDecayMs: Float = 200f
    )

    private data class Preset(
        val genre: VintageDrumGenre,
        val slots: List<Voice?>
    )

    private val presets = listOf(
        Preset(
            VintageDrumGenre.RX5_WRC01A,
            listOf(
                Voice(232, "RX5 WRC01A BD 3", "RX5 01A BD 3", "wrc01a", "bd_3.bin", 12, 0, 0, DrumVoice.KICK, 166f),
                Voice(233, "RX5 WRC01A TIMPAN", "RX5 01A TIMPAN", "wrc01a", "timpn.bin", 12, 2, 0, DrumVoice.TOM, 730f),
                Voice(234, "RX5 WRC01A SD 3", "RX5 01A SD 3", "wrc01a", "sd_3.bin", 8, 1, 0, DrumVoice.SNARE, 153f),
                Voice(235, "RX5 WRC01A CASTNT", "RX5 01A CASTNT", "wrc01a", "cstnt.bin", 8, 7, 0, DrumVoice.PERC, 160f),
                Voice(236, "RX5 WRC01A BGO HI", "RX5 01A BGO HI", "wrc01a", "bgohi.bin", 8, 2, 0, DrumVoice.PERC, 108f),
                Voice(237, "RX5 WRC01A BGO LO", "RX5 01A BGO LO", "wrc01a", "bgolo.bin", 12, 2, 0, DrumVoice.PERC, 159f),
                Voice(238, "RX5 WRC01A CGA MT", "RX5 01A CGA MT", "wrc01a", "cgahmt.bin", 8, 2, 0, DrumVoice.PERC, 110f),
                Voice(239, "RX5 WRC01A CGA OP", "RX5 01A CGA OP", "wrc01a", "cgahop.bin", 12, 2, 0, DrumVoice.PERC, 164f),
                Voice(240, "RX5 WRC01A TMB HI", "RX5 01A TMB HI", "wrc01a", "timblh.bin", 8, 2, 0, DrumVoice.PERC, 324f),
                Voice(241, "RX5 WRC01A TMB LO", "RX5 01A TMB LO", "wrc01a", "timbll.bin", 12, 2, 0, DrumVoice.PERC, 326f),
                Voice(242, "RX5 WRC01A CGA LO", "RX5 01A CGA LO", "wrc01a", "cgalo.bin", 12, 2, 0, DrumVoice.PERC, 203f),
                Voice(243, "RX5 WRC01A AGO HI", "RX5 01A AGO HI", "wrc01a", "agohi.bin", 8, 5, 0, DrumVoice.COWBELL, 405f),
                Voice(244, "RX5 WRC01A AGO LO", "RX5 01A AGO LO", "wrc01a", "agolo.bin", 8, 5, 0, DrumVoice.COWBELL, 407f),
                Voice(245, "RX5 WRC01A CUICA", "RX5 01A CUICA", "wrc01a", "cuica.bin", 12, 2, 0, DrumVoice.PERC, 96f),
                Voice(246, "RX5 WRC01A WHSTL", "RX5 01A WHSTL", "wrc01a", "whstl.bin", 8, 7, 0, DrumVoice.PERC, 324f),
                Voice(247, "RX5 WRC01A GLASS", "RX5 01A GLASS", "wrc01a", "glscsh.bin", 8, 3, 0, DrumVoice.CYMBAL, 325f)
            )
        ),
        Preset(
            VintageDrumGenre.RX5_WRC01B,
            listOf(
                Voice(248, "RX5 WRC01B BASS L", "RX5 01B BASS L", "wrc01b", "ebassl.bin", 12, 0, 0, DrumVoice.PERC, 322f),
                Voice(249, "RX5 WRC01B BASS H", "RX5 01B BASS H", "wrc01b", "ebassh.bin", 12, 0, 0, DrumVoice.PERC, 324f),
                Voice(250, "RX5 WRC01B GUN", "RX5 01B GUN", "wrc01b", "gun.bin", 8, 4, 0, DrumVoice.PERC, 761f),
                Voice(251, "RX5 WRC01B ORCH", "RX5 01B ORCH", "wrc01b", "dxorch.bin", 8, 5, 0, DrumVoice.PERC, 393f),
                Voice(252, "RX5 WRC01B FM P1", "RX5 01B FM P1", "wrc01b", "fmprc1.bin", 8, 5, 0, DrumVoice.PERC, 325f),
                Voice(253, "RX5 WRC01B FM P2", "RX5 01B FM P2", "wrc01b", "fmprc2.bin", 8, 5, 0, DrumVoice.PERC, 327f),
                Voice(254, "RX5 WRC01B FM P3", "RX5 01B FM P3", "wrc01b", "fmprc3.bin", 12, 5, 0, DrumVoice.PERC, 296f),
                Voice(255, "RX5 WRC01B CLAV", "RX5 01B CLAV", "wrc01b", "dxclav.bin", 8, 7, 0, DrumVoice.PERC, 320f),
                Voice(256, "RX5 WRC01B MARIMB", "RX5 01B MARIMB", "wrc01b", "dxmrmb.bin", 12, 2, 0, DrumVoice.PERC, 244f),
                Voice(257, "RX5 WRC01B HEY", "RX5 01B HEY", "wrc01b", "hey.bin", 8, 7, 0, DrumVoice.PERC, 326f),
                Voice(258, "RX5 WRC01B WAO", "RX5 01B WAO", "wrc01b", "wao.bin", 8, 7, 0, DrumVoice.PERC, 409f),
                Voice(259, "RX5 WRC01B OOO", "RX5 01B OOO", "wrc01b", "ooo.bin", 8, 7, 0, DrumVoice.PERC, 243f),
                null,
                null,
                null,
                null
            )
        ),
        Preset(
            VintageDrumGenre.RX5_WRC02A,
            listOf(
                Voice(260, "RX5 WRC02A J.BD 1", "RX5 02A J.BD 1", "wrc02a", "j_bd_1.bin", 12, 0, 0, DrumVoice.KICK, 245f),
                Voice(261, "RX5 WRC02A J.BD 2", "RX5 02A J.BD 2", "wrc02a", "j_bd_2.bin", 12, 0, 0, DrumVoice.KICK, 128f),
                Voice(262, "RX5 WRC02A J.SD 1", "RX5 02A J.SD 1", "wrc02a", "j_sd_1.bin", 8, 1, 0, DrumVoice.SNARE, 237f),
                Voice(263, "RX5 WRC02A J.SD 2", "RX5 02A J.SD 2", "wrc02a", "j_sd_2.bin", 8, 1, 0, DrumVoice.SNARE, 258f),
                Voice(264, "RX5 WRC02A F.BD 1", "RX5 02A F.BD 1", "wrc02a", "f_bd_1.bin", 12, 0, 0, DrumVoice.KICK, 129f),
                Voice(265, "RX5 WRC02A F.BD 2", "RX5 02A F.BD 2", "wrc02a", "f_bd_2.bin", 12, 0, 0, DrumVoice.KICK, 162f),
                Voice(266, "RX5 WRC02A E.BD", "RX5 02A E.BD", "wrc02a", "e_bd.bin", 12, 0, 0, DrumVoice.KICK, 153f),
                Voice(267, "RX5 WRC02A PCL SD", "RX5 02A PCL SD", "wrc02a", "pcl_sd.bin", 8, 1, 0, DrumVoice.SNARE, 244f),
                Voice(268, "RX5 WRC02A F.SD", "RX5 02A F.SD", "wrc02a", "f_sd.bin", 8, 1, 0, DrumVoice.SNARE, 162f),
                Voice(269, "RX5 WRC02A E.SD", "RX5 02A E.SD", "wrc02a", "e_sd.bin", 8, 1, 0, DrumVoice.SNARE, 225f),
                null,
                null,
                Voice(270, "RX5 WRC02A GTR D", "RX5 02A GTR D", "wrc02a", "gtr_d.bin", 8, 7, 0, DrumVoice.PERC, 160f),
                Voice(271, "RX5 WRC02A GTR U", "RX5 02A GTR U", "wrc02a", "gtr_u.bin", 8, 7, 0, DrumVoice.PERC, 121f),
                Voice(272, "RX5 WRC02A RIDE", "RX5 02A RIDE", "wrc02a", "ride.bin", 8, 3, 0, DrumVoice.CYMBAL, 1144f),
                Voice(273, "RX5 WRC02A BRUSH", "RX5 02A BRUSH", "wrc02a", "brush.bin", 8, 6, 0, DrumVoice.SHAKER, 1301f)
            )
        ),
        Preset(
            VintageDrumGenre.RX5_WRC02B,
            listOf(
                Voice(274, "RX5 WRC02B BASS", "RX5 02B BASS", "wrc02b", "bass.bin", 12, 0, 0, DrumVoice.PERC, 642f),
                null,
                null,
                null,
                Voice(275, "RX5 WRC02B CHH", "RX5 02B CHH", "wrc02b", "close.bin", 8, 3, 1, DrumVoice.CLOSED_HAT, 156f),
                Voice(276, "RX5 WRC02B PEDAL", "RX5 02B PEDAL", "wrc02b", "pedal.bin", 8, 3, 1, DrumVoice.CLOSED_HAT, 160f),
                Voice(277, "RX5 WRC02B OHH", "RX5 02B OHH", "wrc02b", "open.bin", 8, 3, 1, DrumVoice.OPEN_HAT, 626f),
                null,
                Voice(278, "RX5 WRC02B J.TOM1", "RX5 02B J.TOM1", "wrc02b", "j_tom1.bin", 12, 2, 0, DrumVoice.TOM, 325f),
                Voice(279, "RX5 WRC02B J.TOM2", "RX5 02B J.TOM2", "wrc02b", "j_tom2.bin", 12, 2, 0, DrumVoice.TOM, 324f),
                Voice(280, "RX5 WRC02B J.TOM3", "RX5 02B J.TOM3", "wrc02b", "j_tom3.bin", 12, 2, 0, DrumVoice.TOM, 321f),
                Voice(281, "RX5 WRC02B COWBEL", "RX5 02B COWBEL", "wrc02b", "cowbel.bin", 12, 5, 0, DrumVoice.COWBELL, 98f),
                Voice(282, "RX5 WRC02B F.TOM1", "RX5 02B F.TOM1", "wrc02b", "f_tom1.bin", 8, 2, 0, DrumVoice.TOM, 323f),
                Voice(283, "RX5 WRC02B F.TOM2", "RX5 02B F.TOM2", "wrc02b", "f_tom2.bin", 12, 2, 0, DrumVoice.TOM, 355f),
                Voice(284, "RX5 WRC02B F.TOM3", "RX5 02B F.TOM3", "wrc02b", "f_tom3.bin", 12, 2, 0, DrumVoice.TOM, 374f),
                null
            )
        ),
        Preset(
            VintageDrumGenre.RX5_WRC03,
            listOf(
                Voice(285, "RX5 WRC03 H.BD 1", "RX5 03 H.BD 1", "wrc03", "h_bd_1.bin", 12, 0, 0, DrumVoice.KICK, 160f),
                Voice(286, "RX5 WRC03 H.BD 2", "RX5 03 H.BD 2", "wrc03", "h_bd_2.bin", 12, 0, 0, DrumVoice.KICK, 324f),
                Voice(287, "RX5 WRC03 H.SD 1", "RX5 03 H.SD 1", "wrc03", "h_sd_1.bin", 8, 1, 0, DrumVoice.SNARE, 322f),
                Voice(288, "RX5 WRC03 H.SD 2", "RX5 03 H.SD 2", "wrc03", "h_sd_2.bin", 12, 1, 0, DrumVoice.SNARE, 358f),
                Voice(289, "RX5 WRC03 H.SD 3", "RX5 03 H.SD 3", "wrc03", "h_sd_3.bin", 8, 1, 0, DrumVoice.SNARE, 324f),
                Voice(290, "RX5 WRC03 H.SD 4", "RX5 03 H.SD 4", "wrc03", "h_sd_4.bin", 8, 1, 0, DrumVoice.SNARE, 238f),
                Voice(291, "RX5 WRC03 H.BD 3", "RX5 03 H.BD 3", "wrc03", "h_bd_3.bin", 12, 0, 0, DrumVoice.KICK, 1305f),
                null,
                Voice(292, "RX5 WRC03 H.TOM1", "RX5 03 H.TOM1", "wrc03", "h_tom1.bin", 12, 2, 0, DrumVoice.TOM, 489f),
                Voice(293, "RX5 WRC03 H.TOM2", "RX5 03 H.TOM2", "wrc03", "h_tom2.bin", 12, 2, 0, DrumVoice.TOM, 475f),
                Voice(294, "RX5 WRC03 H.TOM3", "RX5 03 H.TOM3", "wrc03", "h_tom3.bin", 12, 2, 0, DrumVoice.TOM, 469f),
                Voice(295, "RX5 WRC03 H.TOM4", "RX5 03 H.TOM4", "wrc03", "h_tom4.bin", 12, 2, 0, DrumVoice.TOM, 534f),
                Voice(296, "RX5 WRC03 P.BASS", "RX5 03 P.BASS", "wrc03", "p_bass.bin", 12, 0, 0, DrumVoice.PERC, 627f),
                Voice(297, "RX5 WRC03 GTR S", "RX5 03 GTR S", "wrc03", "gtr_s.bin", 8, 7, 0, DrumVoice.PERC, 626f),
                Voice(298, "RX5 WRC03 GTR5TH", "RX5 03 GTR5TH", "wrc03", "gtr5th.bin", 8, 7, 0, DrumVoice.PERC, 625f),
                Voice(299, "RX5 WRC03 CRASH", "RX5 03 CRASH", "wrc03", "crash.bin", 8, 3, 0, DrumVoice.CYMBAL, 972f)
            )
        ),
        Preset(
            VintageDrumGenre.RX5_WRC04,
            listOf(
                Voice(300, "RX5 WRC04 P.BD 1", "RX5 04 P.BD 1", "wrc04", "p_bd_1.bin", 12, 0, 0, DrumVoice.KICK, 241f),
                Voice(301, "RX5 WRC04 P.BD 2", "RX5 04 P.BD 2", "wrc04", "p_bd_2.bin", 8, 0, 0, DrumVoice.KICK, 246f),
                Voice(302, "RX5 WRC04 P.SD 1", "RX5 04 P.SD 1", "wrc04", "p_sd_1.bin", 8, 1, 0, DrumVoice.SNARE, 259f),
                Voice(303, "RX5 WRC04 P.SD 2", "RX5 04 P.SD 2", "wrc04", "p_sd_2.bin", 8, 1, 0, DrumVoice.SNARE, 244f),
                Voice(304, "RX5 WRC04 P.SD 3", "RX5 04 P.SD 3", "wrc04", "p_sd_3.bin", 8, 1, 0, DrumVoice.SNARE, 316f),
                Voice(305, "RX5 WRC04 P.SD 4", "RX5 04 P.SD 4", "wrc04", "p_sd_4.bin", 8, 1, 0, DrumVoice.SNARE, 450f),
                Voice(306, "RX5 WRC04 P.BD 3", "RX5 04 P.BD 3", "wrc04", "p_bd_3.bin", 12, 0, 0, DrumVoice.KICK, 291f),
                Voice(307, "RX5 WRC04 FM SD", "RX5 04 FM SD", "wrc04", "fm_sd.bin", 8, 1, 0, DrumVoice.SNARE, 351f),
                Voice(308, "RX5 WRC04 P.TOM1", "RX5 04 P.TOM1", "wrc04", "p_tom1.bin", 8, 2, 0, DrumVoice.TOM, 455f),
                Voice(309, "RX5 WRC04 P.TOM2", "RX5 04 P.TOM2", "wrc04", "p_tom2.bin", 8, 2, 0, DrumVoice.TOM, 574f),
                Voice(310, "RX5 WRC04 P.TOM3", "RX5 04 P.TOM3", "wrc04", "p_tom3.bin", 8, 2, 0, DrumVoice.TOM, 433f),
                Voice(311, "RX5 WRC04 FM TOM", "RX5 04 FM TOM", "wrc04", "fm_tom.bin", 8, 2, 0, DrumVoice.TOM, 661f),
                Voice(312, "RX5 WRC04 P.SD 5", "RX5 04 P.SD 5", "wrc04", "p_sd_5.bin", 8, 1, 0, DrumVoice.SNARE, 251f),
                Voice(313, "RX5 WRC04 P.SD 6", "RX5 04 P.SD 6", "wrc04", "p_sd_6.bin", 8, 1, 0, DrumVoice.SNARE, 215f),
                Voice(314, "RX5 WRC04 P.ROTO", "RX5 04 P.ROTO", "wrc04", "p_roto.bin", 8, 2, 0, DrumVoice.TOM, 523f),
                Voice(315, "RX5 WRC04 DOOR", "RX5 04 DOOR", "wrc04", "door.bin", 12, 7, 0, DrumVoice.PERC, 623f)
            )
        )
    )

    private val voiceLookup = presets.flatMap { preset ->
        preset.slots.filterNotNull().map { voice -> voice.id to voice }
    }.toMap()
    private val presetByGenreName = presets.associateBy { it.genre.name }
    private val samples = ConcurrentHashMap<Int, FloatArray>()

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Voice? = voiceLookup[id]

    fun baseGenre(genre: VintageDrumGenre): VintageDrumGenre = when (genre) {
        VintageDrumGenre.RX5_BOOMBAP,
        VintageDrumGenre.RX5_DANCEHALL -> VintageDrumGenre.RX5_WRC01A
        VintageDrumGenre.RX5_INDUSTRIAL -> VintageDrumGenre.RX5_WRC01B
        VintageDrumGenre.RX5_SYNTHPOP -> VintageDrumGenre.RX5_WRC02A
        VintageDrumGenre.RX5_ELECTRO -> VintageDrumGenre.RX5_WRC04
        else -> genre
    }

    fun isEmptyPad(genreName: String, index: Int): Boolean {
        val resolvedName = VintageDrumGenre.entries.firstOrNull { it.name == genreName }
            ?.let { baseGenre(it).name } ?: genreName
        val preset = presetByGenreName[resolvedName] ?: return false
        return index in preset.slots.indices && preset.slots[index] == null
    }

    fun info(id: Int): VintagePresetInfo? = voice(id)?.let { v ->
        VintagePresetInfo(
            v.id,
            v.name,
            v.padLabel,
            MACHINE,
            v.family,
            v.muteGroup,
            0f,
            v.nominalDecayMs
        )
    }

    fun drumVoice(id: Int): DrumVoice? = voice(id)?.drumVoice

    fun bitDepth(id: Int): Int? = voice(id)?.bitDepth

    fun generateKit(
        genre: VintageDrumGenre,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val target = baseGenre(genre)
        val preset = presets.firstOrNull { it.genre == target }
            ?: error("No Yamaha RX5 preset for ${genre.name}")
        return preset.slots.mapIndexed { index, voice ->
            checkCancelled()
            if (voice == null) {
                KitPad(index, "", ShortArray(0))
            } else {
                val patch = VintageDrumPatch(presetId = voice.id, machineId = MACHINE, level = 1f)
                KitPad(
                    padIndex = index,
                    name = voice.padLabel,
                    pcm = if (index in activePadIndices) {
                        VintageDrumSynth.render(patch, checkCancelled = checkCancelled)
                    } else ShortArray(0),
                    muteGroup = voice.muteGroup,
                    vintageDrumPatch = patch
                )
            }
        }
    }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val v = requireNotNull(voice(patch.presetId))
        val raw = samples.computeIfAbsent(v.id) {
            val path = "/old/rx5/${v.folder}/${v.resource}"
            val bytes = checkNotNull(javaClass.getResourceAsStream(path)) {
                "Missing Yamaha RX5 sample: $path"
            }.use { it.readBytes() }
            if (v.bitDepth == 8) decode8Bit(bytes, checkCancelled) else decode12Bit(bytes, checkCancelled)
        }
        // Reverse raw PCM first so pitch bend & envelope still shape the playback forward (per RX5 manual).
        val src = if (patch.reverse) {
            FloatArray(raw.size) { i -> raw[raw.size - 1 - i] }
        } else raw
        val maxFrames = sampleRate * 4
        val tunedClock = (PLAYBACK_HZ * 2.0.pow(patch.pitchSemitones / 12.0))
            .roundToInt().coerceAtLeast(1000)
        val audio = if (abs(patch.pitchEnvSemitones) < 0.01f) {
            WavFileDecoder.resampleFloat(src, 1, tunedClock, sampleRate, checkCancelled, maxFrames)
        } else {
            resamplePitchBend(src, sampleRate, patch.pitchSemitones, patch.pitchEnvSemitones, maxFrames, checkCancelled)
        }
        if (audio.isEmpty()) return audio
        val dacProfile = when {
            v.bitDepth == 12 && v.drumVoice == DrumVoice.KICK -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(11_800f, tunedClock * 0.44f),
                poles = 2,
                resonance = 0.03f,
                drive = 0.06f,
                asymmetry = 0.01f,
                eqFreqHz = 82f,
                eqGainDb = 0.8f,
                eqQ = 0.9f
            )
            v.bitDepth == 12 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(12_200f, tunedClock * 0.44f),
                poles = 2,
                resonance = 0.02f,
                drive = 0.05f
            )
            v.bitDepth == 8 && v.family == 2 -> VintageDacDsp.DacProfile(
                cutoffHz = 1_650f,
                envSweepHz = 6_500f,
                envDecayMs = 20f,
                poles = 4,
                resonance = 0.02f,
                drive = 0.01f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(10_400f, tunedClock * 0.42f),
                poles = 2,
                resonance = 0.05f,
                drive = 0.09f,
                asymmetry = 0.02f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val headroom = if (peak > 0.96f) 0.96f / peak else 1f
        val baseGain = patch.level * headroom

        val atkFrames = (patch.attackMs * sampleRate / 1000f).roundToInt().coerceIn(0, audio.size)
        val hasDecay = patch.decayScale < 0.999f
        val holdFrames = minOf(audio.size / 8, sampleRate / 200)
        val tauSec = ((audio.size.toDouble() / sampleRate) * patch.decayScale * 0.45).coerceAtLeast(0.012)
        val decayCoeff = if (hasDecay) exp(-1.0 / (tauSec * sampleRate)) else 1.0
        var decGain = 1.0
        val shaped = OfflineFloatAdmission.floats(audio.size) { index ->
            val atkGain = if (atkFrames > 0 && index < atkFrames) {
                0.5f * (1f - kotlin.math.cos((kotlin.math.PI * index / atkFrames).toFloat()))
            } else 1f
            if (hasDecay && index >= holdFrames) decGain *= decayCoeff
            audio[index] * (baseGain * atkGain * decGain.toFloat())
        }
        VintageDacDsp.applyCosineEdgeFadesInPlace(
            shaped,
            sampleRate,
            attackCheckThreshold = 0.03f,
            attackFadeMs = 0.8f,
            releaseFadeMs = 4.0f
        )
        return shaped
    }

    private fun resamplePitchBend(
        src: FloatArray,
        sampleRate: Int,
        pitchSemis: Float,
        bendSemis: Float,
        maxFrames: Int,
        checkCancelled: () -> Unit
    ): FloatArray {
        if (src.size < 2) return src
        val bendTauSec = ((src.size.toDouble() / PLAYBACK_HZ) * 0.28).coerceIn(0.025, 0.14)
        val tmp = FloatArray(maxFrames)
        var phase = 0.0
        var outCount = 0
        val lastIdx = src.size - 1
        while (outCount < maxFrames && phase < lastIdx) {
            if ((outCount and 511) == 0) checkCancelled()
            val t = outCount.toDouble() / sampleRate
            // Negative bend drops from pitchSemis downward; positive bend rises upward.
            val curSemis = pitchSemis + bendSemis * (1.0 - exp(-t / bendTauSec))
            val instClock = PLAYBACK_HZ.toDouble() * 2.0.pow(curSemis / 12.0)
            val step = instClock / sampleRate
            val fc = if (step > 1.0) (0.90 / step) else 0.92
            val halfW = if (step > 1.0) (4.0 * step).roundToInt().coerceIn(4, 24) else 4
            val i0 = kotlin.math.floor(phase).toInt()
            var acc = 0.0
            var wSum = 0.0
            for (k in (i0 - halfW + 1)..(i0 + halfW)) {
                val dx = phase - k
                val normPos = dx / halfW
                if (abs(normPos) >= 1.0) continue
                val win = 0.5 * (1.0 + kotlin.math.cos(kotlin.math.PI * normPos))
                val sinc = if (abs(dx) < 1e-6) {
                    fc
                } else {
                    val x = kotlin.math.PI * fc * dx
                    kotlin.math.sin(x) / (kotlin.math.PI * dx)
                }
                val w = win * sinc
                val s = src[k.coerceIn(0, lastIdx)]
                acc += s * w
                wSum += w
            }
            tmp[outCount++] = if (abs(wSum) > 1e-9) (acc / wSum).toFloat() else src[i0.coerceIn(0, lastIdx)]
            phase += step
        }
        return OfflineFloatAdmission.floats(outCount) { tmp[it] }
    }

    private fun decode8Bit(bytes: ByteArray, checkCancelled: () -> Unit): FloatArray =
        FloatArray(bytes.size) { i ->
            if ((i and 4095) == 0) checkCancelled()
            bytes[i] / 128f
        }

    private fun decode12Bit(bytes: ByteArray, checkCancelled: () -> Unit): FloatArray {
        val sampleCount = (bytes.size * 2) / 3
        val out = FloatArray(sampleCount)
        var pos = 0
        var outIdx = 0
        val pairs = sampleCount / 2
        for (p in 0 until pairs) {
            if ((p and 2047) == 0) checkCancelled()
            val b0 = bytes[pos].toInt() and 0xFF
            val b1 = bytes[pos + 1].toInt() and 0xFF
            val b2 = bytes[pos + 2].toInt() and 0xFF
            pos += 3
            val u0 = b0 or ((b1 and 0x0F) shl 8)
            val u1 = (b1 ushr 4) or (b2 shl 4)
            val s0 = if ((u0 and 0x800) != 0) u0 - 4096 else u0
            val s1 = if ((u1 and 0x800) != 0) u1 - 4096 else u1
            out[outIdx++] = s0 / 2048f
            out[outIdx++] = s1 / 2048f
        }
        if ((sampleCount and 1) != 0) {
            val b0 = bytes[pos].toInt() and 0xFF
            val b1 = bytes[pos + 1].toInt() and 0xFF
            val u0 = b0 or ((b1 and 0x0F) shl 8)
            val s0 = if ((u0 and 0x800) != 0) u0 - 4096 else u0
            out[outIdx] = s0 / 2048f
        }
        return out
    }
}
