package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp

/**
 * Bundled Roland TR-707 (1985) sound ROM bank (IC34, IC35, IC19, IC22).
 * Authentic 25,000 Hz / 12,500 Hz gate-array clocks, 8-bit/6-bit DAC, and 10-fader mute groups.
 */
internal object Tr707SampleBank {
    const val FIRST_ID = Tr505SampleBank.FIRST_ID + Tr505SampleBank.VOICE_COUNT
    const val VOICE_COUNT = 15
    const val MACHINE = 3

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val resource: String,
        val clockHz: Int,
        val bitDepth: Int,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice? = null,
        val nominalDecayMs: Float = 160f
    )

    private val slots: List<Voice?> = listOf(
        Voice(332, "TR-707 BASS DRUM 1", "707 BD 1", "bd1.wav", 25_000, 8, 0, 2, DrumVoice.KICK, 104f),
        Voice(333, "TR-707 BASS DRUM 2", "707 BD 2", "bd2.wav", 25_000, 8, 0, 2, DrumVoice.KICK, 107f),
        Voice(334, "TR-707 SNARE 1", "707 SD 1", "sd1.wav", 25_000, 8, 1, 3, DrumVoice.SNARE, 140f),
        Voice(335, "TR-707 HAND CLAP", "707 CLAP", "clap.wav", 25_000, 8, 4, 5, DrumVoice.CLAP, 161f),
        Voice(336, "TR-707 CLOSED HH", "707 CHH", "hihat.wav", 25_000, 8, 3, 1, DrumVoice.CLOSED_HAT, 120f),
        Voice(337, "TR-707 SNARE 2", "707 SD 2", "sd2.wav", 25_000, 8, 1, 3, DrumVoice.SNARE, 152f),
        Voice(338, "TR-707 OPEN HH", "707 OHH", "hihat.wav", 25_000, 8, 3, 1, DrumVoice.OPEN_HAT, 325f),
        Voice(339, "TR-707 RIM SHOT", "707 RIM", "rim.wav", 25_000, 8, 7, 4, DrumVoice.RIMSHOT, 108f),
        Voice(340, "TR-707 HI TOM", "707 TOM HI", "tom_hi.wav", 12_500, 8, 2, 0, DrumVoice.TOM, 652f),
        Voice(341, "TR-707 MID TOM", "707 TOM MID", "tom_mid.wav", 12_500, 8, 2, 0, DrumVoice.TOM, 653f),
        Voice(342, "TR-707 LOW TOM", "707 TOM LOW", "tom_low.wav", 12_500, 8, 2, 0, DrumVoice.TOM, 651f),
        Voice(343, "TR-707 COWBELL", "707 COWBELL", "cowbell.wav", 25_000, 8, 5, 4, DrumVoice.COWBELL, 160f),
        null,
        Voice(344, "TR-707 TAMBOURINE", "707 TAMB", "tamb.wav", 25_000, 8, 6, 5, DrumVoice.SHAKER, 163f),
        Voice(345, "TR-707 RIDE", "707 RIDE", "ride.wav", 25_000, 6, 3, 0, DrumVoice.CYMBAL, 1310f),
        Voice(346, "TR-707 CRASH", "707 CRASH", "crash.wav", 25_000, 6, 3, 0, DrumVoice.CYMBAL, 1278f)
    )

    private val voiceLookup = slots.filterNotNull().associateBy { it.id }
    private val samples = ConcurrentHashMap<String, FloatArray>()

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Voice? = voiceLookup[id]

    fun bitDepth(id: Int): Int? = voice(id)?.bitDepth

    fun clockHz(id: Int): Int? = voice(id)?.clockHz

    fun isEmptyPad(genreName: String, index: Int): Boolean =
        VintageDrumGenre.entries.firstOrNull { it.name == genreName }
            ?.let { it.usesSampleBanks && it.machineGroup == VintageMachineGroup.TR707 } == true &&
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
            val path = "/old/tr707/${v.resource}"
            val bytes = checkNotNull(javaClass.getResourceAsStream(path)) {
                "Missing Roland TR-707 sample: $path"
            }.use {
                checkNotNull(WavFileDecoder.readRiff(it, 64 * 1024, checkCancelled)) {
                    "Invalid Roland TR-707 WAV: $path"
                }
            }
            val wav = checkNotNull(WavFileDecoder.decodeAtSourceRate(bytes, checkCancelled)) {
                "Invalid Roland TR-707 WAV: $path"
            }
            check(wav.channels == 1 && wav.sampleRate == v.clockHz) {
                "Unexpected TR-707 WAV format: $path"
            }
            FloatArray(wav.pcmData.size) { wav.pcmData[it] / 32768f }
        }
        val audio = WavFileDecoder.resampleFloat(source, 1, v.clockHz, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio
        val dacProfile = when {
            v.clockHz <= 13_000 -> VintageDacDsp.DacProfile(
                cutoffHz = 5_000f,
                poles = 4,
                resonance = 0.08f,
                zohAmount = 0.14f,
                drive = 0.10f,
                asymmetry = 0.02f
            )
            v.bitDepth == 6 -> VintageDacDsp.DacProfile(
                cutoffHz = 10_600f,
                poles = 2,
                resonance = 0.03f,
                zohAmount = 0.06f,
                drive = 0.06f,
                tailVcaMs = 120f
            )
            v.family == 0 -> VintageDacDsp.DacProfile(
                cutoffHz = 9_600f,
                poles = 2,
                resonance = 0.04f,
                zohAmount = 0.08f,
                drive = 0.10f,
                asymmetry = 0.02f,
                eqFreqHz = 105f,
                eqGainDb = 0.8f,
                eqQ = 1.0f
            )
            v.drumVoice == DrumVoice.CLOSED_HAT || v.drumVoice == DrumVoice.OPEN_HAT -> VintageDacDsp.DacProfile(
                cutoffHz = 11_400f,
                poles = 2,
                resonance = 0.02f,
                zohAmount = 0.06f,
                drive = 0.06f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = 10_200f,
                poles = 2,
                resonance = 0.04f,
                zohAmount = 0.08f,
                drive = 0.09f,
                asymmetry = 0.015f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, v.clockHz, dacProfile)
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val headroom = if (peak > 0.96f) 0.96f / peak else 1f
        val gain = patch.level * headroom

        val out = when (v.drumVoice) {
            DrumVoice.CLOSED_HAT -> {
                // Extra transistor VCA envelope applied after the shared Hi-Hat S&H buffer.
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
