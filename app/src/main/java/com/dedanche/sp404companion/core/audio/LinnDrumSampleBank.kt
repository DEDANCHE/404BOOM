package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

internal object LinnDrumSampleBank {
    const val FIRST_ID = OberheimSampleBank.FIRST_ID + OberheimSampleBank.VOICE_COUNT
    const val VOICE_COUNT = 16
    const val TUNING_LIMIT = 12f
    private const val MACHINE = 1
    private const val MUX_CLOCK = 24_836
    private const val SNARE_CLOCK = 23_286
    // Leave room for reconstruction overshoot without compressing individual transients.
    private const val OUTPUT_GAIN = 0.90f

    private data class Voice(
        val name: String,
        val resource: String,
        val family: Int,
        val clock: Int = MUX_CLOCK,
        val tuningKnob: Int = 0,
        val drumVoice: DrumVoice? = null
    )

    // Pad order follows the standard drum layout. The spare kick slot holds the low conga.
    // Variable clocks are estimates at the default knob positions in MAME's LinnDrum circuit model.
    // https://github.com/mamedev/mame/blob/master/src/mame/linn/linndrum.cpp
    private val voices = listOf(
        Voice("KICK", "kick.wav", 0),
        Voice("CNGL", "conga.bin", 2, 34_261, 6),
        Voice("SNAR", "snare.bin", 1, SNARE_CLOCK, 1),
        Voice("CLAP", "clap.wav", 4),
        Voice("CHH", "hat.bin", 3, drumVoice = DrumVoice.CLOSED_HAT),
        Voice("SIDE", "sidestick.bin", 7, SNARE_CLOCK, 1),
        Voice("OHH", "hat.bin", 3, drumVoice = DrumVoice.OPEN_HAT),
        Voice("SHAK", "shaker.bin", 6),
        Voice("TOMH", "tom.bin", 2, 47_392, 2),
        Voice("TOMM", "tom.bin", 2, 40_827, 3),
        Voice("TOML", "tom.bin", 2, 34_261, 4),
        Voice("COWB", "cowbell.bin", 5, drumVoice = DrumVoice.COWBELL),
        Voice("CNGH", "conga.bin", 2, 42_140, 5),
        Voice("TAMB", "tambourine.bin", 6),
        Voice("RIDE", "ride.bin", 3),
        Voice("CRSH", "crash.bin", 3)
    )
    private val samples = ConcurrentHashMap<String, FloatArray>()

    private fun voice(id: Int): Voice? = voices.getOrNull(id - FIRST_ID)

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    fun hasTuning(id: Int): Boolean = tuningKnob(id) != 0

    fun tuningKnob(id: Int): Int = voice(id)?.tuningKnob ?: 0

    fun drumVoice(id: Int): DrumVoice? = voice(id)?.drumVoice

    fun sharesLevel(first: Int, second: Int): Boolean =
        first == second || (voice(first)?.resource == "hat.bin" && voice(second)?.resource == "hat.bin")

    fun info(id: Int): VintagePresetInfo? = voice(id)?.let {
        val label = "LM2 ${it.name}"
        VintagePresetInfo(id, label, label, MACHINE, it.family, if (it.resource == "hat.bin") 1 else 0, 0f, 0f)
    }

    fun generateKit(activePadIndices: Set<Int>, checkCancelled: () -> Unit): List<KitPad> =
        voices.mapIndexed { index, voice ->
            checkCancelled()
            val id = FIRST_ID + index
            val patch = VintageDrumPatch(presetId = id, machineId = MACHINE, level = 1f)
            KitPad(
                padIndex = index,
                name = "LM2 ${voice.name}",
                pcm = if (index in activePadIndices) VintageDrumSynth.render(patch, checkCancelled = checkCancelled) else ShortArray(0),
                muteGroup = if (voice.resource == "hat.bin") 1 else 0,
                vintageDrumPatch = patch
            )
        }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val voice = requireNotNull(voice(patch.presetId))
        val recorded = voice.resource.endsWith(".wav")
        val source = samples.computeIfAbsent(voice.resource) {
            val path = "/old/lm2/${voice.resource}"
            checkNotNull(javaClass.getResourceAsStream(path)) { "Missing LinnDrum sample: $path" }.use { stream ->
                if (recorded) {
                    val bytes = checkNotNull(WavFileDecoder.readRiff(stream, 64 * 1024, checkCancelled))
                    val wav = checkNotNull(WavFileDecoder.decodeAtSourceRate(bytes, checkCancelled))
                    check(wav.channels == 1 && wav.sampleRate == 44_100) { "Unexpected LinnDrum WAV format: $path" }
                    FloatArray(wav.pcmData.size) { wav.pcmData[it] / 32768f }
                } else {
                    val rom = stream.readBytes()
                    check(rom.isNotEmpty() && rom.size % 4096 == 0) { "Invalid LinnDrum ROM size: $path" }
                    FloatArray(rom.size) { i ->
                        if ((i and 4095) == 0) checkCancelled()
                        OberheimEprom.decode(rom[i])
                    }
                }
            }
        }
        val clock = if (recorded) 44_100 else (voice.clock * 2.0.pow(patch.pitchSemitones / 12.0)).roundToInt()
        val audio = WavFileDecoder.resampleFloat(source, 1, clock, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio
        val dacProfile = when {
            recorded -> VintageDacDsp.DacProfile(
                cutoffHz = 15_500f,
                poles = 2,
                drive = 0.05f,
                asymmetry = 0.015f
            )
            voice.family == 1 || voice.family == 7 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(9_200f, clock * 0.40f),
                envSweepHz = 3_400f,
                envDecayMs = 18f,
                poles = 4,
                resonance = 0.05f,
                zohAmount = 0.06f,
                drive = 0.08f,
                asymmetry = 0.015f,
                eqFreqHz = 3_200f,
                eqGainDb = 0.8f,
                eqQ = 1.1f
            )
            voice.family == 2 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(7_600f, clock * 0.38f),
                envSweepHz = 3_600f,
                envDecayMs = 30f,
                poles = 4,
                resonance = 0.06f,
                zohAmount = 0.07f,
                drive = 0.08f,
                asymmetry = 0.015f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(13_000f, clock * 0.44f),
                poles = 2,
                resonance = 0.02f,
                zohAmount = 0.05f,
                drive = 0.05f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, clock, dacProfile)
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val level = patch.level * (if (peak > 1e-6f) minOf(OUTPUT_GAIN, 0.96f / peak) else OUTPUT_GAIN)
        // Both hats read the same chips. The original switched RC circuit shortens the closed hat.
        val release = when (voice.drumVoice) {
            DrumVoice.CLOSED_HAT -> {
                val closedResistanceKohm = 10.125 + 50 * patch.decayScale
                closedResistanceKohm / (1000.0 + closedResistanceKohm)
            }
            DrumVoice.OPEN_HAT -> 1.0
            else -> {
                val out = OfflineFloatAdmission.floats(audio.size) { audio[it] * level }
                VintageDacDsp.applyCosineEdgeFadesInPlace(out, sampleRate)
                return out
            }
        }
        val holdFrames = sampleRate / 200
        val decay = exp(-1.0 / (release * sampleRate)).toFloat()
        var gain = level
        val out = OfflineFloatAdmission.floats(audio.size) { index ->
            if (index >= holdFrames) gain *= decay
            audio[index] * gain
        }
        VintageDacDsp.applyCosineEdgeFadesInPlace(out, sampleRate)
        return out
    }
}
