package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

internal object OberheimSampleBank {
    const val FIRST_ID = 91
    const val VOICE_COUNT = 16
    const val DMX_CLAP_ID = 135
    const val DMX_MACHINE = 0
    const val TUNING_LIMIT = 6f

    private data class Voice(
        val id: Int,
        val path: String,
        val label: String,
        val family: Int,
        val channel: Int,
        val playbackHz: Int? = null,
        val drumVoice: DrumVoice? = null
    ) {
        val info = VintagePresetInfo(id, label, label, DMX_MACHINE, family, channel, 0f, 0f)
    }

    // Keep the original ZIP voices addressable by saved kit recipes.
    // Fixed factory playback clocks are taken from the Oberheim Prommer manual.
    private val voices = listOf(
        Voice(91, "DMX/9263425491.dtc", "DMX KICK", 0, 2, 24000),
        Voice(92, "DMX/3323627492.dtc", "DMX REGGAE SD", 1, 3),
        Voice(93, "DMX/7339653599.dtc", "DMX SNARE", 1, 3, 32000),
        Voice(94, "DMX/7970782110.dtc", "DMX CLAP", 4, 8),
        Voice(95, "DMX/8201198831.dtc", "DMX HI-HAT", 3, 1, 24000, DrumVoice.CLOSED_HAT),
        Voice(96, "DMX/8034713198.dtc", "DMX CLICK", 7, 8),
        Voice(97, "DMX/9717693158.dtc", "DMX LONG HH", 3, 1, drumVoice = DrumVoice.OPEN_HAT),
        Voice(98, "DMX/9677619239.dtc", "DMX RIM", 7, 7),
        Voice(99, "DMX/8410219252.dtc", "DMX TOM 1", 2, 4, 12000),
        Voice(100, "DMX/4886554214.dtc", "DMX TOM 2", 2, 5, 12000),
        Voice(101, "DMX/7745950760.dtc", "DMX CLAVES", 7, 7),
        Voice(102, "DMX/5972184783.dtc", "DMX COWBELL", 5, 7, drumVoice = DrumVoice.COWBELL),
        Voice(103, "DMX/4791564966.dtc", "DMX TAMB", 6, 7),
        Voice(104, "DMX/3623425135.dtc", "DMX SHAKER", 6, 8),
        Voice(105, "DMX/5464695196.dtc", "DMX RIDE", 3, 6, 24000),
        Voice(106, "DMX/6909191790.dtc", "DMX CRASH", 3, 6, 24000)
    )
    private val dmxClap = Voice(DMX_CLAP_ID, "DMX/7139595696.dtc", "DMX CLAP", 4, 8)
    private val dmxPads = listOf(91, 92, 93, DMX_CLAP_ID, 95, 96, 97, 98, 99, 100, 101, 102, 103, 104, 105, 106)
    private data class Sample(val pcm: FloatArray, val playbackHz: Int)
    private val samples = ConcurrentHashMap<Int, Sample>()

    fun contains(id: Int): Boolean = id == DMX_CLAP_ID || id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Voice? = if (id == DMX_CLAP_ID) dmxClap else voices.getOrNull(id - FIRST_ID)

    fun info(id: Int): VintagePresetInfo? = voice(id)?.info

    fun drumVoice(id: Int): DrumVoice? = voice(id)?.drumVoice

    fun generateKit(
        machine: VintageMachineGroup,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        require(machine == VintageMachineGroup.DMX)
        return dmxPads.mapIndexed { index, id ->
            checkCancelled()
            val voice = requireNotNull(voice(id))
            val patch = VintageDrumPatch(presetId = id, machineId = DMX_MACHINE, level = 1f)
            KitPad(
                padIndex = index,
                name = voice.label,
                pcm = if (index in activePadIndices) VintageDrumSynth.render(patch, checkCancelled = checkCancelled) else ShortArray(0),
                muteGroup = voice.channel,
                vintageDrumPatch = patch
            )
        }
    }

    /** Decoded 8-bit DAC levels of a bank voice and its factory playback clock. */
    internal fun dacLevels(id: Int, checkCancelled: () -> Unit = {}): Pair<FloatArray, Int> =
        sample(requireNotNull(voice(id)), checkCancelled).let { it.pcm to it.playbackHz }

    private fun sample(voice: Voice, checkCancelled: () -> Unit): Sample =
        samples.computeIfAbsent(voice.id) {
            val path = "/old/oberheim/${voice.path}"
            val bytes = checkNotNull(javaClass.getResourceAsStream(path)) { "Missing Oberheim WAV: $path" }
                .use { checkNotNull(WavFileDecoder.readRiff(it, 128 * 1024, checkCancelled)) { "Invalid WAV: $path" } }
            val decoded = checkNotNull(WavFileDecoder.decodeAtSourceRate(bytes, checkCancelled)) { "Invalid WAV: $path" }
            check(decoded.channels == 1) { "Expected mono Oberheim WAV: $path" }
            val eprom = OberheimEprom.recover(decoded.pcmData, checkCancelled)
            val dac = FloatArray(eprom.size) { i ->
                if ((i and 4095) == 0) checkCancelled()
                OberheimEprom.decode(eprom[i])
            }
            val playbackHz = voice.playbackHz ?: decoded.sampleRate
            Sample(VintageDacDsp.trimLeadingSilence(dac, playbackHz), playbackHz)
        }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val voice = requireNotNull(voice(patch.presetId))
        val sample = sample(voice, checkCancelled)
        return reconstruct(sample.pcm, sample.playbackHz, voice.family, patch, sampleRate, checkCancelled)
    }

    /**
     * DMX playback stage shared by the EPROM bank and DMX SYNTH: tuned playback clock,
     * bandlimited reconstruction, per-family DAC/output filter, headroom and edge fades.
     * [dac] holds the 8-bit DAC levels at [playbackHz].
     */
    internal fun reconstruct(
        dac: FloatArray,
        playbackHz: Int,
        family: Int,
        patch: VintageDrumPatch,
        sampleRate: Int,
        checkCancelled: () -> Unit
    ): FloatArray {
        val tunedClock = (playbackHz * 2.0.pow(patch.pitchSemitones / 12.0)).roundToInt()
        // Reconstruct the tuned DAC output with the existing bandlimited interpolator.
        val audio = WavFileDecoder.resampleFloat(dac, 1, tunedClock, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio
        if (sampleRate > playbackHz) {
            val dacProfile = when (family) {
                0 -> VintageDacDsp.DacProfile(
                    cutoffHz = minOf(6_800f, tunedClock * 0.36f),
                    envSweepHz = 4_200f,
                    envDecayMs = 24f,
                    poles = 4,
                    resonance = 0.08f,
                    drive = 0.14f,
                    asymmetry = 0.03f,
                    eqFreqHz = 88f,
                    eqGainDb = 1.0f,
                    eqQ = 0.9f
                )
                1, 7 -> VintageDacDsp.DacProfile(
                    cutoffHz = minOf(8_600f, tunedClock * 0.40f),
                    envSweepHz = 3_600f,
                    envDecayMs = 22f,
                    poles = 4,
                    resonance = 0.06f,
                    drive = 0.13f,
                    asymmetry = 0.025f,
                    eqFreqHz = 220f,
                    eqGainDb = 0.7f,
                    eqQ = 1.1f
                )
                2 -> VintageDacDsp.DacProfile(
                    cutoffHz = 1_050f,
                    envSweepHz = 6_500f,
                    envDecayMs = 20f,
                    poles = 4,
                    resonance = 0.02f,
                    drive = 0.01f
                )
                4, 5, 6 -> VintageDacDsp.DacProfile(
                    cutoffHz = minOf(10_800f, tunedClock * 0.42f),
                    poles = 4,
                    resonance = 0.05f,
                    drive = 0.10f,
                    asymmetry = 0.02f
                )
                else -> VintageDacDsp.DacProfile(
                    cutoffHz = minOf(12_400f, tunedClock * 0.44f),
                    poles = 2,
                    resonance = 0.03f,
                    drive = 0.07f
                )
            }
            VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)
        }
        // Apply one gain when sinc reconstruction overshoots full scale (preserves 24 kHz source-rate exactness).
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val ceiling = if (sampleRate > playbackHz) 0.96f else 0.98f
        val headroom = if (peak > ceiling) ceiling / peak else 1f
        val gain = patch.level * headroom
        val out = OfflineFloatAdmission.floats(audio.size) { audio[it] * gain }
        if (sampleRate > playbackHz) {
            VintageDacDsp.applyCosineEdgeFadesInPlace(out, sampleRate)
        }
        return out
    }
}
