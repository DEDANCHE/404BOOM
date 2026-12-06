package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

internal object OberheimSampleBank {
    const val FIRST_ID = 91
    const val VOICE_COUNT = 28
    const val DMX_CLAP_ID = 135
    const val DMX_MACHINE = 0
    const val DX_MACHINE = 5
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
        val machineId = if (path.startsWith("DMX/")) DMX_MACHINE else DX_MACHINE
        val info = VintagePresetInfo(id, label, label, machineId, family, channel, 0f, 0f)
    }

    // Keep the original ZIP voices addressable by saved kit recipes.
    // Fixed factory playback clocks are taken from the Oberheim Prommer manual.
    private val voices = listOf(
        Voice(91, "DMX/DMX_Kick.wav", "DMX KICK", 0, 2, 24000),
        Voice(92, "DMX/Oberheim_Reggae_Snare.wav", "DMX REGGAE SD", 1, 3),
        Voice(93, "DMX/DMX_Snare.wav", "DMX SNARE", 1, 3, 32000),
        Voice(94, "DMX/DMX_Handclaps_Old_Style.wav", "DMX CLAP", 4, 8),
        Voice(95, "DMX/DMX_Hi-Hat.wav", "DMX HI-HAT", 3, 1, 24000, DrumVoice.CLOSED_HAT),
        Voice(96, "DMX/DMX_Click.wav", "DMX CLICK", 7, 8),
        Voice(97, "DMX/Oberheim_Long_Hi-Hat.wav", "DMX LONG HH", 3, 1, drumVoice = DrumVoice.OPEN_HAT),
        Voice(98, "DMX/DMX_Rimshot.wav", "DMX RIM", 7, 7),
        Voice(99, "DMX/DMX_Tom_Small.wav", "DMX TOM 1", 2, 4, 12000),
        Voice(100, "DMX/DMX_Tom_Large.wav", "DMX TOM 2", 2, 5, 12000),
        Voice(101, "DMX/DMX_Claves.wav", "DMX CLAVES", 7, 7),
        Voice(102, "DMX/DMX_Cowbell.wav", "DMX COWBELL", 5, 7, drumVoice = DrumVoice.COWBELL),
        Voice(103, "DMX/DMX_Tambourine.wav", "DMX TAMB", 6, 7),
        Voice(104, "DMX/DMX_Shaker_Old_Style.wav", "DMX SHAKER", 6, 8),
        Voice(105, "DMX/DMX_Ride_Standard.wav", "DMX RIDE", 3, 6, 24000),
        Voice(106, "DMX/DMX_Crash_Standard.wav", "DMX CRASH", 3, 6, 24000),
        Voice(107, "DX/DX_Kick_64.wav", "DX KICK", 0, 2, 24000),
        Voice(108, "DX/DX_Snare.wav", "DX SNARE", 1, 3, 32000),
        Voice(109, "DX/DX_Handclap.wav", "DX CLAP", 4, 6),
        Voice(110, "DX/DX_Hi-Hat.wav", "DX HI-HAT", 3, 1, 24000, DrumVoice.CLOSED_HAT),
        Voice(111, "DX/DX_Rimshot.wav", "DX RIM", 7, 6),
        Voice(112, "DX/DX_Tom.wav", "DX TOM", 2, 4),
        Voice(113, "DX/DX_Conga.wav", "DX CONGA", 2, 6),
        Voice(114, "DX/DX_Cowbell.wav", "DX COWBELL", 5, 6, drumVoice = DrumVoice.COWBELL),
        Voice(115, "DX/DX_Tambourine.wav", "DX TAMB", 6, 6),
        Voice(116, "DX/DX_Shaker.wav", "DX SHAKER", 6, 6),
        Voice(117, "DX/DMX_DX_Ride_Cymbal-3.wav", "DX RIDE", 3, 5, 24000),
        Voice(118, "DX/DMX_DX_Crash_Cymbal-3.wav", "DX CRASH", 3, 5, 24000)
    )
    private val dmxClap = Voice(DMX_CLAP_ID, "DMX/DMX_Clap.wav", "DMX CLAP", 4, 8)
    private val dmxPads = listOf(91, 92, 93, DMX_CLAP_ID, 95, 96, 97, 98, 99, 100, 101, 102, 103, 104, 105, 106)
    private val dxPads = listOf(107, null, 108, 109, 110, null, null, 111, 112, null, 113, 114, 115, 116, 117, 118)
    private data class Sample(val pcm: FloatArray, val playbackHz: Int)
    private val samples = ConcurrentHashMap<Int, Sample>()

    fun contains(id: Int): Boolean = id == DMX_CLAP_ID || id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Voice? = if (id == DMX_CLAP_ID) dmxClap else voices.getOrNull(id - FIRST_ID)

    fun info(id: Int): VintagePresetInfo? = voice(id)?.info

    fun drumVoice(id: Int): DrumVoice? = voice(id)?.drumVoice

    fun isDxEmptyPad(index: Int): Boolean = index in dxPads.indices && dxPads[index] == null

    fun generateKit(
        machine: VintageMachineGroup,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> = (if (machine == VintageMachineGroup.DX) dxPads else dmxPads).mapIndexed { index, id ->
        checkCancelled()
        if (id == null) KitPad(index, "", ShortArray(0))
        else {
            val voice = requireNotNull(voice(id))
            val patch = VintageDrumPatch(presetId = id, machineId = voice.machineId, level = 1f)
            KitPad(
                padIndex = index,
                name = voice.label,
                pcm = if (index in activePadIndices) VintageDrumSynth.render(patch, checkCancelled = checkCancelled) else ShortArray(0),
                muteGroup = voice.channel,
                vintageDrumPatch = patch
            )
        }
    }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val voice = requireNotNull(voice(patch.presetId))
        val sample = samples.computeIfAbsent(voice.id) {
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
        val tunedClock = (sample.playbackHz * 2.0.pow(patch.pitchSemitones / 12.0)).roundToInt()
        // Reconstruct the tuned DAC output with the existing bandlimited interpolator.
        val audio = WavFileDecoder.resampleFloat(sample.pcm, 1, tunedClock, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio
        if (sampleRate > sample.playbackHz) {
            val dacProfile = when (voice.family) {
                0 -> VintageDacDsp.DacProfile(
                    cutoffHz = minOf(6_800f, tunedClock * 0.36f),
                    envSweepHz = 4_200f,
                    envDecayMs = 24f,
                    poles = 4,
                    resonance = 0.08f,
                    zohAmount = 0.08f,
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
                    zohAmount = 0.10f,
                    drive = 0.13f,
                    asymmetry = 0.025f,
                    eqFreqHz = 220f,
                    eqGainDb = 0.7f,
                    eqQ = 1.1f
                )
                2 -> VintageDacDsp.DacProfile(
                    cutoffHz = minOf(7_200f, tunedClock * 0.38f),
                    envSweepHz = 3_800f,
                    envDecayMs = 32f,
                    poles = 4,
                    resonance = 0.09f,
                    zohAmount = 0.09f,
                    drive = 0.12f,
                    asymmetry = 0.025f
                )
                4, 5, 6 -> VintageDacDsp.DacProfile(
                    cutoffHz = minOf(10_800f, tunedClock * 0.42f),
                    poles = 4,
                    resonance = 0.05f,
                    zohAmount = 0.08f,
                    drive = 0.10f,
                    asymmetry = 0.02f
                )
                else -> VintageDacDsp.DacProfile(
                    cutoffHz = minOf(12_400f, tunedClock * 0.44f),
                    poles = 2,
                    resonance = 0.03f,
                    zohAmount = 0.06f,
                    drive = 0.07f
                )
            }
            VintageDacDsp.processMachineDacInPlace(audio, sampleRate, tunedClock, dacProfile)
        }
        // Apply one gain when sinc reconstruction overshoots full scale (preserves 24 kHz source-rate exactness).
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val ceiling = if (sampleRate > sample.playbackHz) 0.96f else 0.98f
        val headroom = if (peak > ceiling) ceiling / peak else 1f
        val gain = patch.level * headroom
        val out = OfflineFloatAdmission.floats(audio.size) { audio[it] * gain }
        if (sampleRate > sample.playbackHz) {
            VintageDacDsp.applyCosineEdgeFadesInPlace(out, sampleRate)
        }
        return out
    }
}
