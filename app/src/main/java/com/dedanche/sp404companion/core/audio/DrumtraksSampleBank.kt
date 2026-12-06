package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Bundled Sequential Circuits Drumtraks (1984) 8-bit AM6070 u-law EPROM bank.
 * Per-voice 16-step VCO tuning (-8..+7 st) and authentic 6-channel hardware mute groups.
 */
internal object DrumtraksSampleBank {
    const val FIRST_ID = Rz1SampleBank.FIRST_ID + Rz1SampleBank.VOICE_COUNT
    const val VOICE_COUNT = 13
    const val MACHINE = 10
    const val BASE_CLOCK_HZ = 24_000
    const val TOM2_CLOCK_HZ = 16_000
    const val PITCH_MIN = -8f
    const val PITCH_MAX = 7f

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val resource: String,
        val clockHz: Int,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice? = null,
        val nominalDecayMs: Float = 171f
    )

    private val slots: List<Voice?> = listOf(
        Voice(375, "DRUMTRAKS BASS", "SCI BASS", "bass.bin", BASE_CLOCK_HZ, 0, 0, DrumVoice.KICK, 171f),
        null,
        Voice(376, "DRUMTRAKS SNARE", "SCI SNARE", "snare.bin", BASE_CLOCK_HZ, 1, 2, DrumVoice.SNARE, 171f),
        Voice(377, "DRUMTRAKS CLAP", "SCI CLAP", "clap.bin", BASE_CLOCK_HZ, 4, 5, DrumVoice.CLAP, 171f),
        Voice(378, "DRUMTRAKS CLOSED HH", "SCI CHH", "hat.bin", BASE_CLOCK_HZ, 3, 1, DrumVoice.CLOSED_HAT, 100f),
        null,
        Voice(379, "DRUMTRAKS OPEN HH", "SCI OHH", "hat.bin", BASE_CLOCK_HZ, 3, 1, DrumVoice.OPEN_HAT, 341f),
        Voice(380, "DRUMTRAKS RIM", "SCI RIM", "rim.bin", BASE_CLOCK_HZ, 7, 2, DrumVoice.RIMSHOT, 171f),
        Voice(381, "DRUMTRAKS TOM 1", "SCI TOM 1", "tom.bin", BASE_CLOCK_HZ, 2, 3, DrumVoice.TOM, 341f),
        Voice(382, "DRUMTRAKS TOM 2", "SCI TOM 2", "tom.bin", TOM2_CLOCK_HZ, 2, 3, DrumVoice.TOM, 512f),
        null,
        Voice(383, "DRUMTRAKS COWBELL", "SCI COWBELL", "cowbell.bin", BASE_CLOCK_HZ, 5, 5, DrumVoice.COWBELL, 171f),
        Voice(384, "DRUMTRAKS CABASA", "SCI CABASA", "cabasa.bin", BASE_CLOCK_HZ, 6, 5, DrumVoice.SHAKER, 171f),
        Voice(385, "DRUMTRAKS TAMBOURINE", "SCI TAMB", "tamb.bin", BASE_CLOCK_HZ, 6, 5, DrumVoice.SHAKER, 171f),
        Voice(386, "DRUMTRAKS RIDE", "SCI RIDE", "ride.bin", BASE_CLOCK_HZ, 3, 4, DrumVoice.CYMBAL, 1365f),
        Voice(387, "DRUMTRAKS CRASH", "SCI CRASH", "crash.bin", BASE_CLOCK_HZ, 3, 4, DrumVoice.CYMBAL, 1365f)
    )

    private val voiceLookup = slots.filterNotNull().associateBy { it.id }
    private val samples = ConcurrentHashMap<String, FloatArray>()

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Voice? = voiceLookup[id]

    fun isEmptyPad(genreName: String, index: Int): Boolean =
        VintageDrumGenre.entries.firstOrNull { it.name == genreName }
            ?.let { it.usesSampleBanks && it.machineGroup == VintageMachineGroup.DRUMTRAKS } == true &&
            index in slots.indices && slots[index] == null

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

    fun generateKit(activePadIndices: Set<Int>, checkCancelled: () -> Unit): List<KitPad> =
        slots.mapIndexed { index, voice ->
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

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val v = requireNotNull(voice(patch.presetId))
        val source = samples.computeIfAbsent(v.resource) {
            val path = "/old/drumtraks/${v.resource}"
            val bytes = checkNotNull(javaClass.getResourceAsStream(path)) {
                "Missing SCI Drumtraks EPROM: $path"
            }.use { it.readBytes() }
            FloatArray(bytes.size) { i ->
                if ((i and 4095) == 0) checkCancelled()
                OberheimEprom.decode(bytes[i])
            }
        }
        val tunedClock = (v.clockHz * 2.0.pow(patch.pitchSemitones / 12.0)).roundToInt()
        val audio = WavFileDecoder.resampleFloat(source, 1, tunedClock, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio
        val dacProfile = when (v.family) {
            0 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(6_500f, tunedClock * 0.36f),
                envSweepHz = 3_800f,
                envDecayMs = 26f,
                poles = 4,
                resonance = 0.10f,
                drive = 0.14f,
                asymmetry = 0.025f,
                eqFreqHz = 85f,
                eqGainDb = 0.9f,
                eqQ = 0.9f
            )
            2 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(8_200f, tunedClock * 0.39f),
                envSweepHz = 2_800f,
                envDecayMs = 28f,
                poles = 4,
                resonance = 0.04f,
                drive = 0.03f
            )
            1, 7 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(8_200f, tunedClock * 0.39f),
                envSweepHz = 3_200f,
                envDecayMs = 28f,
                poles = 4,
                resonance = 0.10f,
                drive = 0.13f,
                asymmetry = 0.025f
            )
            4, 5, 6 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(10_500f, tunedClock * 0.42f),
                poles = 4,
                resonance = 0.07f,
                drive = 0.11f,
                asymmetry = 0.02f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(12_000f, tunedClock * 0.44f),
                poles = 2,
                resonance = 0.04f,
                drive = 0.08f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val headroom = if (peak > 0.96f) 0.96f / peak else 1f
        val gain = patch.level * headroom

        val out = when (v.drumVoice) {
            DrumVoice.CLOSED_HAT -> {
                val holdFrames = (sampleRate * 0.004).toInt()
                val decay = exp(-1.0 / (0.055 * sampleRate))
                var env = 1.0
                OfflineFloatAdmission.floats(audio.size) { i ->
                    if (i >= holdFrames) env *= decay
                    audio[i] * (gain * env.toFloat())
                }
            }
            else -> OfflineFloatAdmission.floats(audio.size) { audio[it] * gain }
        }
        VintageDacDsp.applyCosineEdgeFadesInPlace(
            out,
            sampleRate,
            releaseFadeMs = if (v.drumVoice == DrumVoice.OPEN_HAT) 15f else 3f
        )
        return out
    }
}
