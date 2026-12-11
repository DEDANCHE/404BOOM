package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Bundled Roland TR-626 (1987) 8-bit / 25,000 Hz user PCM voice bank.
 * Exposes all 30 voices across two 16-pad kits (`TR626_SAMPLES` and `TR626_LATIN_SAMPLES`)
 * with per-voice TUNE (±12 st), DEC (10%–100%), and VOL (0%–100%).
 */
internal object Tr626SampleBank {
    const val FIRST_ID = Sp12SampleBank.FIRST_ID + Sp12SampleBank.VOICE_COUNT
    const val VOICE_COUNT = 30
    const val MACHINE = 12
    const val PLAYBACK_HZ = 25_000
    const val PITCH_MIN = -12f
    const val PITCH_MAX = 12f
    const val DECAY_MIN = 0.10f
    const val DECAY_MAX = 1.0f

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val resource: String,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice? = null,
        val nominalDecayMs: Float = 160f
    )

    private val voices: List<Voice> = listOf(
        Voice(FIRST_ID + 0,  "TR-626 BASS DRUM 1",   "626 BD 1",     "9795585728.dtc",     0, 2, DrumVoice.KICK,       65f),
        Voice(FIRST_ID + 1,  "TR-626 BASS DRUM 2",   "626 BD 2",     "2594875041.dtc",     0, 2, DrumVoice.KICK,       115f),
        Voice(FIRST_ID + 2,  "TR-626 SNARE 1",       "626 SD 1",     "6846947956.dtc",     1, 3, DrumVoice.SNARE,      217f),
        Voice(FIRST_ID + 3,  "TR-626 SNARE 2",       "626 SD 2",     "5571264402.dtc",     1, 3, DrumVoice.SNARE,      323f),
        Voice(FIRST_ID + 4,  "TR-626 SNARE 3",       "626 SD 3",     "3315849626.dtc",     1, 3, DrumVoice.SNARE,      143f),
        Voice(FIRST_ID + 5,  "TR-626 HAND CLAP",     "626 CLAP",     "2950609143.dtc",     4, 0, DrumVoice.CLAP,       160f),
        Voice(FIRST_ID + 6,  "TR-626 RIM SHOT",      "626 RIM",      "5177434252.dtc",     7, 0, DrumVoice.RIMSHOT,    67f),
        Voice(FIRST_ID + 7,  "TR-626 CLOSED HH",     "626 CHH",      "8537872055.dtc",     3, 1, DrumVoice.CLOSED_HAT, 165f),
        Voice(FIRST_ID + 8,  "TR-626 OPEN HH",       "626 OHH",      "7024355751.dtc",     3, 1, DrumVoice.OPEN_HAT,   324f),
        Voice(FIRST_ID + 9,  "TR-626 HI TOM 1",      "626 TOM HI 1", "2143427863.dtc",     2, 0, DrumVoice.TOM,        326f),
        Voice(FIRST_ID + 10, "TR-626 MID TOM 1",     "626 TOM MD 1", "7222397259.dtc",     2, 0, DrumVoice.TOM,        326f),
        Voice(FIRST_ID + 11, "TR-626 LOW TOM 1",     "626 TOM LO 1", "8137600958.dtc",     2, 0, DrumVoice.TOM,        323f),
        Voice(FIRST_ID + 12, "TR-626 HI TOM 2",      "626 TOM HI 2", "7680701562.dtc",     2, 0, DrumVoice.TOM,        325f),
        Voice(FIRST_ID + 13, "TR-626 MID TOM 2",     "626 TOM MD 2", "3348993708.dtc",     2, 0, DrumVoice.TOM,        325f),
        Voice(FIRST_ID + 14, "TR-626 LOW TOM 2",     "626 TOM LO 2", "3217077649.dtc",     2, 0, DrumVoice.TOM,        326f),
        Voice(FIRST_ID + 15, "TR-626 COWBELL",       "626 COWBELL",  "9654230560.dtc",      5, 0, DrumVoice.COWBELL,    162f),
        Voice(FIRST_ID + 16, "TR-626 CLAVES",        "626 CLAVES",   "1090579645.dtc",  7, 0, DrumVoice.PERC,       89f),
        Voice(FIRST_ID + 17, "TR-626 TAMBOURINE",    "626 TAMB",     "8502102066.dtc",   6, 0, DrumVoice.SHAKER,     160f),
        Voice(FIRST_ID + 18, "TR-626 SHAKER",        "626 SHAKER",   "6049732318.dtc",  6, 0, DrumVoice.SHAKER,     159f),
        Voice(FIRST_ID + 19, "TR-626 RIDE",          "626 RIDE",     "9522707424.dtc",     3, 6, DrumVoice.CYMBAL,     654f),
        Voice(FIRST_ID + 20, "TR-626 CRASH",         "626 CRASH",    "2326341704.dtc",     3, 6, DrumVoice.CYMBAL,     1275f),
        Voice(FIRST_ID + 21, "TR-626 CUP",           "626 CUP",      "8659062980.dtc",     3, 6, DrumVoice.CYMBAL,     643f),
        Voice(FIRST_ID + 22, "TR-626 CHINA",         "626 CHINA",    "4983538525.dtc",     3, 6, DrumVoice.CYMBAL,     1296f),
        Voice(FIRST_ID + 23, "TR-626 HI AGOGO",      "626 AGOGO HI", "7837908065.dtc", 5, 5, DrumVoice.COWBELL,    162f),
        Voice(FIRST_ID + 24, "TR-626 LOW AGOGO",     "626 AGOGO LO", "2678642266.dtc", 5, 5, DrumVoice.COWBELL,    161f),
        Voice(FIRST_ID + 25, "TR-626 MUTE HI CONGA", "626 CONGA MT", "3342289552.dtc",   2, 4, DrumVoice.PERC,       88f),
        Voice(FIRST_ID + 26, "TR-626 OPEN HI CONGA", "626 CONGA OP", "4991463073.dtc",   2, 4, DrumVoice.PERC,       160f),
        Voice(FIRST_ID + 27, "TR-626 LOW CONGA",     "626 CONGA LO", "2869392547.dtc",     2, 0, DrumVoice.PERC,       320f),
        Voice(FIRST_ID + 28, "TR-626 HI TIMBALE",    "626 TIMBAL H", "5868472556.dtc",     2, 7, DrumVoice.PERC,       322f),
        Voice(FIRST_ID + 29, "TR-626 LOW TIMBALE",   "626 TIMBAL L", "8461034281.dtc",     2, 7, DrumVoice.PERC,       316f)
    )

    private val kitAIndices = intArrayOf(0, 1, 2, 5, 7, 3, 8, 6, 9, 10, 11, 15, 16, 17, 19, 20)
    private val kitBIndices = intArrayOf(1, 27, 4, 26, 7, 28, 18, 25, 12, 13, 14, 23, 29, 24, 21, 22)

    private val samples = ConcurrentHashMap<Int, FloatArray>()

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Voice? = voices.getOrNull(id - FIRST_ID)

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

    internal fun family(id: Int): Int = voice(id)?.family ?: -1

    internal fun clock(id: Int): Int = PLAYBACK_HZ

    fun generateKit(
        genre: VintageDrumGenre,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val layout = if (genre == VintageDrumGenre.TR626_LATIN_SAMPLES) kitBIndices else kitAIndices
        return layout.mapIndexed { padIndex, voiceIdx ->
            checkCancelled()
            val v = voices[voiceIdx]
            val patch = VintageDrumPatch(presetId = v.id, machineId = MACHINE, level = 1f)
            KitPad(
                padIndex = padIndex,
                name = v.padLabel,
                pcm = if (padIndex in activePadIndices) {
                    VintageDrumSynth.render(patch, checkCancelled = checkCancelled)
                } else ShortArray(0),
                muteGroup = v.muteGroup,
                vintageDrumPatch = patch
            )
        }
    }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val v = requireNotNull(voice(patch.presetId))
        val source = samples.computeIfAbsent(v.id) {
            val path = "/old/tr626/${v.resource}"
            val bytes = checkNotNull(javaClass.getResourceAsStream(path)) {
                "Missing Roland TR-626 sample: $path"
            }.use {
                checkNotNull(WavFileDecoder.readRiff(it, 64 * 1024, checkCancelled)) {
                    "Invalid Roland TR-626 WAV: $path"
                }
            }
            val wav = checkNotNull(WavFileDecoder.decodeAtSourceRate(bytes, checkCancelled)) {
                "Invalid Roland TR-626 WAV: $path"
            }
            check(wav.channels == 1 && wav.sampleRate == PLAYBACK_HZ) {
                "Unexpected TR-626 WAV format: $path"
            }
            FloatArray(wav.pcmData.size) { wav.pcmData[it] / 32768f }.also { pcm ->
                if (pcm.size >= 8 && abs(pcm[0]) > 0.04f) {
                    val atkLen = minOf((PLAYBACK_HZ * 0.0005f).roundToInt().coerceAtLeast(4), pcm.size / 8)
                    for (i in 0 until atkLen) {
                        pcm[i] *= 0.5f * (1f - cos((PI * i / atkLen).toFloat()))
                    }
                }
            }
        }
        val tunedClock = (PLAYBACK_HZ * 2.0.pow(patch.pitchSemitones / 12.0))
            .roundToInt()
            .coerceIn(4_000, 192_000)
        return reconstruct(source, tunedClock, v.id, v.family, v.drumVoice, patch, sampleRate, checkCancelled)
    }

    /** Shared TR-626 clock/DAC reconstruction for the sample bank and TR-626 SYNTH. */
    internal fun reconstruct(
        dac: FloatArray,
        tunedClock: Int,
        voiceId: Int,
        family: Int,
        drumVoice: DrumVoice?,
        patch: VintageDrumPatch,
        sampleRate: Int,
        checkCancelled: () -> Unit
    ): FloatArray {
        val audio = WavFileDecoder.resampleFloat(dac, 1, tunedClock, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio

        val dacProfile = when (family) {
            0 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(8_800f, tunedClock * 0.40f),
                poles = 2,
                resonance = 0.04f,
                drive = 0.08f,
                asymmetry = 0.02f,
                eqFreqHz = 95f,
                eqGainDb = 0.8f,
                eqQ = 0.9f
            )
            2 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(if (drumVoice == DrumVoice.TOM) 1_350f else 2_100f, tunedClock * 0.36f),
                envSweepHz = minOf(7_000f, tunedClock * 0.38f),
                envDecayMs = 22f,
                poles = 4,
                resonance = 0.02f,
                drive = 0.01f,
                tailVcaMs = when (voiceId) {
                    in (FIRST_ID + 9)..(FIRST_ID + 11) -> 85f
                    in (FIRST_ID + 12)..(FIRST_ID + 14) -> 60f
                    else -> 0f
                }
            )
            3 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(10_800f, tunedClock * 0.44f),
                poles = 2,
                resonance = 0.02f,
                drive = 0.05f,
                tailVcaMs = if (drumVoice == DrumVoice.CYMBAL) 100f else 0f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(9_600f, tunedClock * 0.42f),
                poles = 2,
                resonance = 0.04f,
                drive = 0.07f,
                asymmetry = 0.015f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)

        val voiceTrim = when {
            family == 2 -> 0.82f
            voiceId == FIRST_ID + 20 || voiceId == FIRST_ID + 22 -> 0.78f
            family == 0 -> 0.90f
            else -> 0.94f
        }
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val headroom = if (peak * voiceTrim > 0.94f) 0.94f / peak else voiceTrim
        val gain = patch.level * headroom

        val decayScale = patch.decayScale.coerceIn(DECAY_MIN, DECAY_MAX)
        val out = if (decayScale < 0.999f) {
            val holdFrames = minOf(audio.size / 8, sampleRate / 125)
            val tauSec = ((audio.size.toDouble() / sampleRate) * decayScale * 0.45).coerceAtLeast(0.012)
            val decay = exp(-1.0 / (tauSec * sampleRate))
            val wet = ((1.0 - decayScale) / 0.15).coerceIn(0.0, 1.0)
            val outLen = if (decayScale <= 0.85f) {
                minOf(audio.size, (holdFrames + (sampleRate * tauSec * 6.0).toInt()).coerceAtLeast(128))
            } else {
                audio.size
            }
            var env = 1.0
            OfflineFloatAdmission.floats(outLen) { i ->
                if (i >= holdFrames) env *= decay
                val envGain = 1.0 - wet + wet * env
                audio[i] * (gain * envGain.toFloat())
            }
        } else {
            OfflineFloatAdmission.floats(audio.size) { audio[it] * gain }
        }

        VintageDacDsp.applyCosineEdgeFadesInPlace(
            out,
            sampleRate,
            attackFadeMs = 0.6f,
            releaseFadeMs = when {
                drumVoice == DrumVoice.OPEN_HAT || drumVoice == DrumVoice.CYMBAL -> 15f
                voiceId == FIRST_ID -> 12f
                else -> 4f
            }
        )
        return out
    }
}
