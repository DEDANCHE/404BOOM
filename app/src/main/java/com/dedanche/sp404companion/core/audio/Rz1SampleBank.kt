package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Bundled Casio RZ-1 (1986) CM5/CM6 stock PCM ROM bank.
 * Signed 8-bit linear PCM at native 20,000 Hz with fixed clock and CHH/OHH mute group.
 */
internal object Rz1SampleBank {
    const val FIRST_ID = Tr727SampleBank.FIRST_ID + Tr727SampleBank.VOICE_COUNT
    const val VOICE_COUNT = 13
    const val MACHINE = 9
    const val PLAYBACK_HZ = 20_000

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

    private val slots: List<Voice?> = listOf(
        Voice(362, "RZ-1 KICK", "RZ1 KICK", "kick.bin", 0, 0, DrumVoice.KICK, 82f),
        null,
        Voice(363, "RZ-1 SNARE", "RZ1 SNARE", "snare.bin", 1, 0, DrumVoice.SNARE, 161f),
        Voice(364, "RZ-1 CLAP", "RZ1 CLAP", "clap.bin", 4, 0, DrumVoice.CLAP, 126f),
        Voice(365, "RZ-1 CLOSED HH", "RZ1 CHH", "chh.bin", 3, 1, DrumVoice.CLOSED_HAT, 61f),
        null,
        Voice(366, "RZ-1 OPEN HH", "RZ1 OHH", "ohh.bin", 3, 1, DrumVoice.OPEN_HAT, 601f),
        Voice(367, "RZ-1 RIMSHOT", "RZ1 RIM", "rim.bin", 7, 0, DrumVoice.RIMSHOT, 65f),
        Voice(368, "RZ-1 TOM 1", "RZ1 TOM 1", "tom1.bin", 2, 0, DrumVoice.TOM, 190f),
        Voice(369, "RZ-1 TOM 2", "RZ1 TOM 2", "tom2.bin", 2, 0, DrumVoice.TOM, 192f),
        Voice(370, "RZ-1 TOM 3", "RZ1 TOM 3", "tom3.bin", 2, 0, DrumVoice.TOM, 204f),
        Voice(371, "RZ-1 COWBELL", "RZ1 COWBELL", "cowbell.bin", 5, 0, DrumVoice.COWBELL, 98f),
        null,
        Voice(372, "RZ-1 CLICK", "RZ1 CLICK", "click.bin", 7, 0, DrumVoice.PERC, 83f),
        Voice(373, "RZ-1 RIDE", "RZ1 RIDE", "ride.bin", 3, 0, DrumVoice.CYMBAL, 697f),
        Voice(374, "RZ-1 CRASH", "RZ1 CRASH", "crash.bin", 3, 0, DrumVoice.CYMBAL, 718f)
    )

    private val voiceLookup = slots.filterNotNull().associateBy { it.id }
    private val samples = ConcurrentHashMap<Int, FloatArray>()

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Voice? = voiceLookup[id]

    fun isEmptyPad(genreName: String, index: Int): Boolean =
        VintageDrumGenre.entries.firstOrNull { it.name == genreName }
            ?.let { it.usesSampleBanks && it.machineGroup == VintageMachineGroup.RZ1 } == true &&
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
        val source = samples.computeIfAbsent(v.id) {
            val path = "/old/rz1/${v.resource}"
            val bytes = checkNotNull(javaClass.getResourceAsStream(path)) {
                "Missing Casio RZ-1 sample: $path"
            }.use { it.readBytes() }
            FloatArray(bytes.size) { i ->
                if ((i and 4095) == 0) checkCancelled()
                bytes[i] / 128f
            }
        }
        val audio = WavFileDecoder.resampleFloat(source, 1, PLAYBACK_HZ, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio
        val dacProfile = when (v.family) {
            0 -> VintageDacDsp.DacProfile(
                cutoffHz = 7_600f,
                poles = 4,
                resonance = 0.10f,
                drive = 0.15f,
                asymmetry = 0.03f,
                eqFreqHz = 92f,
                eqGainDb = 1.0f,
                eqQ = 0.9f
            )
            2 -> VintageDacDsp.DacProfile(
                cutoffHz = 1_150f,
                envSweepHz = 6_000f,
                envDecayMs = 18f,
                poles = 4,
                resonance = 0.02f,
                drive = 0.01f
            )
            3 -> VintageDacDsp.DacProfile(
                cutoffHz = 8_600f,
                poles = 4,
                resonance = 0.08f,
                drive = 0.11f,
                asymmetry = 0.02f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = 8_200f,
                poles = 4,
                resonance = 0.10f,
                drive = 0.14f,
                asymmetry = 0.03f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val headroom = if (peak > 0.96f) 0.96f / peak else 1f
        val gain = patch.level * headroom
        val out = OfflineFloatAdmission.floats(audio.size) { audio[it] * gain }
        VintageDacDsp.applyCosineEdgeFadesInPlace(out, sampleRate)
        return out
    }
}
