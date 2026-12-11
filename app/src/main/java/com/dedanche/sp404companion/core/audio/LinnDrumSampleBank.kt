package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

internal object LinnDrumSampleBank {
    const val FIRST_ID = 119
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
        val drumVoice: DrumVoice? = null,
        val recorded: Boolean = false
    )

    // Pad order follows the standard drum layout. The spare kick slot holds the low conga.
    // Variable clocks are estimates at the default knob positions in MAME's LinnDrum circuit model.
    // https://github.com/mamedev/mame/blob/master/src/mame/linn/linndrum.cpp
    private val voices = listOf(
        Voice("KICK", "4510782580.dtc", 0, recorded = true),
        Voice("CNGL", "3079923005.dtc", 2, 34_261, 6),
        Voice("SNAR", "7694427897.dtc", 1, SNARE_CLOCK, 1),
        Voice("CLAP", "5106172972.dtc", 4, recorded = true),
        Voice("CHH", "3075248330.dtc", 3, drumVoice = DrumVoice.CLOSED_HAT),
        Voice("SIDE", "2732322103.dtc", 7, SNARE_CLOCK, 1),
        Voice("OHH", "3075248330.dtc", 3, drumVoice = DrumVoice.OPEN_HAT),
        Voice("SHAK", "5439191988.dtc", 6),
        Voice("TOMH", "2539138100.dtc", 2, 47_392, 2, drumVoice = DrumVoice.TOM),
        Voice("TOMM", "2539138100.dtc", 2, 40_827, 3, drumVoice = DrumVoice.TOM),
        Voice("TOML", "2539138100.dtc", 2, 34_261, 4, drumVoice = DrumVoice.TOM),
        Voice("COWB", "6035878729.dtc", 5, drumVoice = DrumVoice.COWBELL),
        Voice("CNGH", "3079923005.dtc", 2, 42_140, 5),
        Voice("TAMB", "6544340429.dtc", 6),
        Voice("RIDE", "8095280368.dtc", 3),
        Voice("CRSH", "5830207396.dtc", 3)
    )
    private val samples = ConcurrentHashMap<String, FloatArray>()

    private fun voice(id: Int): Voice? = voices.getOrNull(id - FIRST_ID)

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    fun hasTuning(id: Int): Boolean = tuningKnob(id) != 0

    fun tuningKnob(id: Int): Int = voice(id)?.tuningKnob ?: 0

    fun drumVoice(id: Int): DrumVoice? = voice(id)?.drumVoice

    internal fun recorded(id: Int): Boolean = voice(id)?.recorded == true

    internal fun family(id: Int): Int = voice(id)?.family ?: -1

    internal fun playbackClock(id: Int, pitchSemitones: Float = 0f): Int {
        val v = requireNotNull(voice(id))
        return if (v.recorded) 44_100
        else if (v.tuningKnob != 0) (v.clock * 2.0.pow(pitchSemitones / 12.0)).roundToInt()
        else v.clock
    }

    private fun isHat(id: Int): Boolean =
        voice(id)?.drumVoice == DrumVoice.CLOSED_HAT || voice(id)?.drumVoice == DrumVoice.OPEN_HAT

    fun sharesLevel(first: Int, second: Int): Boolean =
        first == second || (isHat(first) && isHat(second))

    fun info(id: Int): VintagePresetInfo? = voice(id)?.let {
        val label = "LM2 ${it.name}"
        VintagePresetInfo(id, label, label, MACHINE, it.family, if (isHat(id)) 1 else 0, 0f, 0f)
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
                muteGroup = if (isHat(id)) 1 else 0,
                vintageDrumPatch = patch
            )
        }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val voice = requireNotNull(voice(patch.presetId))
        val recorded = voice.recorded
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
        val clock = playbackClock(patch.presetId, patch.pitchSemitones)
        return reconstruct(
            source,
            clock,
            recorded,
            voice.family,
            voice.drumVoice,
            patch,
            sampleRate,
            checkCancelled
        )
    }

    /** Shared LM-2 clock/DAC reconstruction for the original bank and LM2 SYNTH. */
    internal fun reconstruct(
        source: FloatArray,
        clock: Int,
        recorded: Boolean,
        family: Int,
        drumVoice: DrumVoice?,
        patch: VintageDrumPatch,
        sampleRate: Int,
        checkCancelled: () -> Unit
    ): FloatArray {
        val audio = WavFileDecoder.resampleFloat(source, 1, clock, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio
        val dacProfile = when {
            recorded -> VintageDacDsp.DacProfile(
                cutoffHz = 15_500f,
                poles = 2,
                drive = 0.05f,
                asymmetry = 0.015f
            )
            family == 1 || family == 7 -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(9_200f, clock * 0.40f),
                envSweepHz = 3_400f,
                envDecayMs = 18f,
                poles = 4,
                resonance = 0.05f,
                drive = 0.08f,
                asymmetry = 0.015f,
                eqFreqHz = 3_200f,
                eqGainDb = 0.8f,
                eqQ = 1.1f
            )
            family == 2 -> VintageDacDsp.DacProfile(
                cutoffHz = if (drumVoice == DrumVoice.TOM) 1_100f else 1_750f,
                envSweepHz = 7_200f,
                envDecayMs = 18f,
                poles = 4,
                resonance = 0.02f,
                drive = 0.01f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = minOf(13_000f, clock * 0.44f),
                poles = 2,
                resonance = 0.02f,
                drive = 0.05f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val level = patch.level * (if (peak > 1e-6f) minOf(OUTPUT_GAIN, 0.96f / peak) else OUTPUT_GAIN)
        // Both hats read the same chips. The original switched RC circuit shortens the closed hat.
        val release = when (drumVoice) {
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
