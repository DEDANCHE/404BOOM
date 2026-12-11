package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Bundled E-mu SP-12 (1985) 12-bit / 26,042 Hz factory EPROM sample bank.
 *
 * Decodes all 24 factory sounds directly from 6 original 32 KB factory ROM dumps
 * stored as randomized `.dtc` resources and exposes two complete 16-pad factory
 * sample kits (`SP12_SAMPLES` and `SP12_ELEC_SAMPLES`).
 */
internal object Sp12SampleBank {
    const val FIRST_ID = DrumtraksSampleBank.FIRST_ID + DrumtraksSampleBank.VOICE_COUNT
    const val VOICE_COUNT = 24
    const val MACHINE = 11
    const val PLAYBACK_HZ = 26_042
    const val PITCH_MIN = -12f
    const val PITCH_MAX = 12f
    const val DECAY_MIN = 0.10f
    const val DECAY_MAX = 1.0f
    private const val ROM_BYTES = 32_768
    private const val BANK_SAMPLES = 65_536
    private const val PRE_SKIP = 5

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val bank: Int,
        val start: Int,
        val length: Int,
        val basePitchSemitones: Float,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice,
        val nominalDecayMs: Float,
        val decayHoldMs: Float? = null,
        val decayTauMs: Float? = null
    )

    private data class SliceKey(val bank: Int, val start: Int, val length: Int)

    internal data class DecayProfile(
        val drumVoice: DrumVoice,
        val nominalDecayMs: Float,
        val decayHoldMs: Float?,
        val decayTauMs: Float?
    )

    private val voices: List<Voice> = listOf(
        Voice(FIRST_ID + 0,  "SP-12 BASS 1",   "SP12 BASS 1",   0, 0x8000,  3918,  0f, 0, 2, DrumVoice.KICK,       150f),
        Voice(FIRST_ID + 1,  "SP-12 BASS 2",   "SP12 BASS 2",   0, 0x8000,  3918, -2f, 0, 2, DrumVoice.KICK,       169f),
        Voice(FIRST_ID + 2,  "SP-12 SNARE 1",  "SP12 SNARE 1",  1, 0x6106,  7004,  0f, 1, 3, DrumVoice.SNARE,      269f),
        Voice(FIRST_ID + 3,  "SP-12 SNARE 2",  "SP12 SNARE 2",  1, 0x6106,  7004, -1f, 1, 3, DrumVoice.SNARE,      285f),
        Voice(FIRST_ID + 4,  "SP-12 ESNARE 1", "SP12 ESNARE 1", 0, 0x0000, 10757,  7f, 1, 3, DrumVoice.SNARE,      276f),
        Voice(FIRST_ID + 5,  "SP-12 ESNARE 2", "SP12 ESNARE 2", 0, 0x0000, 10757,  0f, 1, 3, DrumVoice.SNARE,      413f),
        Voice(FIRST_ID + 6,  "SP-12 RIM",      "SP12 RIM",      0, 0x2a05,  3333,  0f, 7, 3, DrumVoice.RIMSHOT,    128f),
        Voice(FIRST_ID + 7,  "SP-12 COWBELL",  "SP12 COWBELL",  0, 0x370a,  3333,  0f, 5, 0, DrumVoice.COWBELL,    128f),
        Voice(FIRST_ID + 8,  "SP-12 TOM 1",    "SP12 TOM 1",    0, 0x440f, 15343, 12f, 2, 5, DrumVoice.TOM,        295f),
        Voice(FIRST_ID + 9,  "SP-12 TOM 2",    "SP12 TOM 2",    0, 0x440f, 15343,  9f, 2, 6, DrumVoice.TOM,        350f),
        Voice(FIRST_ID + 10, "SP-12 TOM 3",    "SP12 TOM 3",    0, 0x440f, 15343,  5f, 2, 5, DrumVoice.TOM,        441f),
        Voice(FIRST_ID + 11, "SP-12 TOM 4",    "SP12 TOM 4",    0, 0x440f, 15343,  2f, 2, 6, DrumVoice.TOM,        525f),
        Voice(FIRST_ID + 12, "SP-12 E TOM 1",  "SP12 ETOM 1",   0, 0x8f4e, 10495,  7f, 2, 5, DrumVoice.TOM,        269f),
        Voice(FIRST_ID + 13, "SP-12 E TOM 2",  "SP12 ETOM 2",   0, 0x8f4e, 10495,  4f, 2, 6, DrumVoice.TOM,        320f),
        Voice(FIRST_ID + 14, "SP-12 E TOM 3",  "SP12 ETOM 3",   0, 0x8f4e, 10495,  1f, 2, 5, DrumVoice.TOM,        380f),
        Voice(FIRST_ID + 15, "SP-12 E TOM 4",  "SP12 ETOM 4",   0, 0x8f4e, 10495, -4f, 2, 6, DrumVoice.TOM,        508f),
        Voice(FIRST_ID + 16, "SP-12 HIHAT 1",  "SP12 HH 1",     0, 0xb854, 13736,  0f, 3, 1, DrumVoice.CLOSED_HAT,  75f,  6f,  32f),
        Voice(FIRST_ID + 17, "SP-12 HIHAT 2",  "SP12 HH 2",     0, 0xb854, 13736,  0f, 3, 1, DrumVoice.CLOSED_HAT, 190f, 18f,  95f),
        Voice(FIRST_ID + 18, "SP-12 HIHAT 3",  "SP12 HH 3",     0, 0xb854, 13736,  0f, 3, 1, DrumVoice.OPEN_HAT,   527f),
        Voice(FIRST_ID + 19, "SP-12 CLAPS 1",  "SP12 CLAPS 1",  0, 0xedfc,  4092, -2f, 4, 4, DrumVoice.CLAP,       176f),
        Voice(FIRST_ID + 20, "SP-12 CLAPS 2",  "SP12 CLAPS 2",  0, 0xedfc,  4092, -3f, 4, 4, DrumVoice.CLAP,       187f),
        Voice(FIRST_ID + 21, "SP-12 RIDE 1",   "SP12 RIDE 1",   1, 0x0000, 24838,  0f, 3, 7, DrumVoice.CYMBAL,     520f, 80f, 260f),
        Voice(FIRST_ID + 22, "SP-12 RIDE 2",   "SP12 RIDE 2",   1, 0x0000, 24838,  0f, 3, 7, DrumVoice.CYMBAL,     954f),
        Voice(FIRST_ID + 23, "SP-12 CRASH",    "SP12 CRASH",    1, 0x8000, 32257,  0f, 3, 7, DrumVoice.CYMBAL,    1239f)
    )

    private val kitAIndices = intArrayOf(0, 1, 2, 19, 16, 17, 18, 6, 8, 9, 10, 7, 3, 11, 21, 23)
    private val kitBIndices = intArrayOf(0, 1, 4, 20, 16, 17, 18, 6, 12, 13, 14, 7, 5, 15, 22, 23)

    private val banks = ConcurrentHashMap<Int, FloatArray>()
    private val slices = ConcurrentHashMap<SliceKey, FloatArray>()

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

    internal fun basePitchSemitones(id: Int): Float = voice(id)?.basePitchSemitones ?: 0f

    internal fun decayProfile(id: Int): DecayProfile? = voice(id)?.let {
        DecayProfile(it.drumVoice, it.nominalDecayMs, it.decayHoldMs, it.decayTauMs)
    }

    fun generateKit(
        genre: VintageDrumGenre,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val layout = if (genre == VintageDrumGenre.SP12_ELEC_SAMPLES) kitBIndices else kitAIndices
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

    private fun readRom(name: String): ByteArray {
        val path = "/old/sp12/$name"
        val bytes = checkNotNull(javaClass.getResourceAsStream(path)) {
            "Missing E-mu SP-12 EPROM: $path"
        }.use { it.readBytes() }
        check(bytes.size == ROM_BYTES) {
            "Unexpected E-mu SP-12 EPROM size for $path: ${bytes.size}"
        }
        return bytes
    }

    private fun decodeBank(bank: Int, checkCancelled: () -> Unit): FloatArray =
        banks.computeIfAbsent(bank) { b ->
            val (msLoName, msHiName, lsName) = if (b == 0) {
                Triple("1829805229.dtc", "5083924085.dtc", "2831304015.dtc")
            } else {
                Triple("3529155157.dtc", "5923681525.dtc", "8309762283.dtc")
            }
            val msLo = readRom(msLoName)
            val msHi = readRom(msHiName)
            val ls = readRom(lsName)
            FloatArray(BANK_SAMPLES) { pos ->
                if ((pos and 4095) == 0) checkCancelled()
                val ms = (if (pos < ROM_BYTES) msLo[pos] else msHi[pos - ROM_BYTES]).toInt() and 0xFF
                val lsByte = ls[pos ushr 1].toInt() and 0xFF
                val nibble = if ((pos and 1) == 0) (lsByte and 0x0F) else (lsByte ushr 4)
                val sample12 = (ms shl 4) or nibble
                (sample12 - 0x800) / 2048f
            }
        }

    /**
     * SP-12 clock/DAC reconstruction shared by the original EPROM bank and SP-12 SYNTH.
     * [dac] is held at the native SP-12 clock; [tunedClock] includes the voice base pitch.
     */
    internal fun reconstruct(
        dac: FloatArray,
        tunedClock: Int,
        family: Int,
        patch: VintageDrumPatch,
        profile: DecayProfile,
        sampleRate: Int,
        checkCancelled: () -> Unit
    ): FloatArray {
        val audio = WavFileDecoder.resampleFloat(dac, 1, tunedClock, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio

        val dacProfile = when {
            family == 0 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(9_200f, tunedClock * 0.40f),
                poles = 4,
                resonance = 0.08f,
                drive = 0.12f,
                asymmetry = 0.02f,
                eqFreqHz = 85f,
                eqGainDb = 0.8f,
                eqQ = 0.9f
            )
            family == 2 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(2_200f, tunedClock * 0.35f),
                envSweepHz = minOf(6_800f, tunedClock * 0.38f),
                envDecayMs = 36f,
                poles = 4,
                resonance = 0.09f,
                drive = 0.09f,
                asymmetry = 0.015f
            )
            family == 1 || family == 7 || family == 4 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(9_800f, tunedClock * 0.42f),
                poles = 4,
                resonance = 0.07f,
                drive = 0.10f,
                asymmetry = 0.02f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(10_800f, tunedClock * 0.44f),
                poles = 4,
                resonance = 0.05f,
                drive = 0.06f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)

        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val headroom = if (peak > 0.96f) 0.96f / peak else 1f
        val gain = patch.level * headroom

        val decayScale = patch.decayScale.coerceIn(DECAY_MIN, DECAY_MAX)
        val out = when {
            profile.decayHoldMs != null && profile.decayTauMs != null -> {
                val holdFrames = (sampleRate * (profile.decayHoldMs / 1000.0)).toInt()
                val tauSec = ((profile.decayTauMs * decayScale) / 1000.0).coerceAtLeast(0.008)
                val decay = exp(-1.0 / (tauSec * sampleRate))
                val outLen = minOf(
                    audio.size,
                    (holdFrames + (sampleRate * tauSec * 6.0).toInt()).coerceAtLeast(128)
                )
                var env = 1.0
                OfflineFloatAdmission.floats(outLen) { i ->
                    if (i >= holdFrames) env *= decay
                    audio[i] * (gain * env.toFloat())
                }
            }
            decayScale < 0.999f -> {
                val holdFrames = minOf(audio.size / 8, sampleRate / 125)
                val tauSec = ((audio.size.toDouble() / sampleRate) * decayScale * 0.45).coerceAtLeast(0.012)
                val decay = exp(-1.0 / (tauSec * sampleRate))
                val outLen = minOf(
                    audio.size,
                    (holdFrames + (sampleRate * tauSec * 6.0).toInt()).coerceAtLeast(128)
                )
                var env = 1.0
                OfflineFloatAdmission.floats(outLen) { i ->
                    if (i >= holdFrames) env *= decay
                    audio[i] * (gain * env.toFloat())
                }
            }
            else -> OfflineFloatAdmission.floats(audio.size) { audio[it] * gain }
        }

        VintageDacDsp.applyCosineEdgeFadesInPlace(
            out,
            sampleRate,
            releaseFadeMs = if (profile.drumVoice == DrumVoice.OPEN_HAT || profile.drumVoice == DrumVoice.CYMBAL) 15f else 3f
        )
        return out
    }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val v = requireNotNull(voice(patch.presetId))
        val key = SliceKey(v.bank, v.start, v.length)
        val source = slices.computeIfAbsent(key) {
            val bankPcm = decodeBank(v.bank, checkCancelled)
            val count = (v.length - PRE_SKIP).coerceAtLeast(0)
            FloatArray(count) { i ->
                if ((i and 4095) == 0) checkCancelled()
                bankPcm[(v.start + PRE_SKIP + i) and 0xFFFF]
            }
        }
        val totalPitch = v.basePitchSemitones + patch.pitchSemitones
        val tunedClock = (PLAYBACK_HZ * 2.0.pow(totalPitch / 12.0))
            .roundToInt()
            .coerceIn(4_000, 192_000)
        return reconstruct(
            source,
            tunedClock,
            v.family,
            patch,
            DecayProfile(v.drumVoice, v.nominalDecayMs, v.decayHoldMs, v.decayTauMs),
            sampleRate,
            checkCancelled
        )
    }
}
