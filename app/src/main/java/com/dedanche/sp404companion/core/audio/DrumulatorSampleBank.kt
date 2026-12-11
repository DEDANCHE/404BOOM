package com.dedanche.sp404companion.core.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Bundled E-mu Drumulator Stock Set and factory μ-law voice dumps.
 * All files are decoded locally; no externally sourced samples are used.
 */
internal object DrumulatorSampleBank {
    const val FIRST_ID = 136
    const val PRESET_SIZE = 16
    const val PRESET_COUNT = 6
    const val VOICE_COUNT = PRESET_SIZE * PRESET_COUNT
    const val MACHINE = 6
    const val PLAYBACK_HZ = 26_042

    private data class Voice(
        val id: Int,
        val name: String,
        val resource: String,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice? = null,
        val nominalDecayMs: Float = 160f
    )

    private data class Preset(
        val genre: VintageDrumGenre,
        val folder: String,
        val voices: List<Voice>
    )

    private fun compactPadLabel(fullName: String): String = when {
        fullName == "DRUMULATOR ALT ELECTRIC KICK" -> "DRM ALT E-KICK"
        fullName.startsWith("DRUMULATOR STOCK ") -> "DRM STK " + fullName.removePrefix("DRUMULATOR STOCK ")
        fullName.startsWith("DRUMULATOR ROCK ") -> "DRM RCK " + fullName.removePrefix("DRUMULATOR ROCK ")
        fullName.startsWith("DRUMULATOR JAZZ ") -> "DRM JZZ " + fullName.removePrefix("DRUMULATOR JAZZ ")
        fullName.startsWith("DRUMULATOR E1 ") -> "DRM E1 " + fullName.removePrefix("DRUMULATOR E1 ")
        fullName.startsWith("DRUMULATOR E2 ") -> "DRM E2 " + fullName.removePrefix("DRUMULATOR E2 ")
        fullName.startsWith("DRUMULATOR ALT ") -> "DRM ALT " + fullName.removePrefix("DRUMULATOR ALT ")
        else -> fullName.take(16)
    }

    private val presets = listOf(
        Preset(VintageDrumGenre.DRUMULATOR_STOCK, "stock", listOf(
            Voice(136, "DRUMULATOR STOCK KICK 1", "7470497986.dtc", 0, 0, DrumVoice.KICK, 180f),
            Voice(137, "DRUMULATOR STOCK KICK 2", "1856380323.dtc", 0, 0, DrumVoice.KICK, 160f),
            Voice(138, "DRUMULATOR STOCK SNARE 1", "4781084384.dtc", 1, 0, DrumVoice.SNARE, 180f),
            Voice(139, "DRUMULATOR STOCK CLAP", "9317198589.dtc", 4, 0, DrumVoice.CLAP, 180f),
            Voice(140, "DRUMULATOR STOCK CHH 1", "4585216567.dtc", 3, 1, DrumVoice.CLOSED_HAT, 90f),
            Voice(141, "DRUMULATOR STOCK CHH 2", "9216725502.dtc", 3, 1, DrumVoice.CLOSED_HAT, 110f),
            Voice(142, "DRUMULATOR STOCK OHH", "7140902029.dtc", 3, 1, DrumVoice.OPEN_HAT, 900f),
            Voice(143, "DRUMULATOR STOCK RIM", "5512414139.dtc", 7, 0, DrumVoice.RIMSHOT, 90f),
            Voice(144, "DRUMULATOR STOCK TOM 1", "1302157775.dtc", 2, 0, DrumVoice.TOM, 300f),
            Voice(145, "DRUMULATOR STOCK TOM 2", "3665314945.dtc", 2, 0, DrumVoice.TOM, 340f),
            Voice(146, "DRUMULATOR STOCK TOM 3", "9061062556.dtc", 2, 0, DrumVoice.TOM, 380f),
            Voice(147, "DRUMULATOR STOCK COWBELL", "9220300695.dtc", 5, 0, DrumVoice.COWBELL, 300f),
            Voice(148, "DRUMULATOR STOCK SNARE 2", "8181144456.dtc", 1, 0, DrumVoice.SNARE, 170f),
            Voice(149, "DRUMULATOR STOCK CLAVE", "1082732431.dtc", 7, 0, DrumVoice.PERC, 80f),
            Voice(150, "DRUMULATOR STOCK RIDE", "1349157017.dtc", 3, 2, DrumVoice.CYMBAL, 900f),
            Voice(151, "DRUMULATOR STOCK SNARE 3", "5711374463.dtc", 1, 0, DrumVoice.SNARE, 220f)
        )),
        Preset(VintageDrumGenre.DRUMULATOR_ROCK, "rock", listOf(
            Voice(152, "DRUMULATOR ROCK KICK 1", "7470497986.dtc", 0, 0, DrumVoice.KICK, 220f),
            Voice(153, "DRUMULATOR ROCK KICK 2", "1856380323.dtc", 0, 0, DrumVoice.KICK, 210f),
            Voice(154, "DRUMULATOR ROCK SNARE 1", "4781084384.dtc", 1, 0, DrumVoice.SNARE, 230f),
            Voice(155, "DRUMULATOR ROCK CLAP", "9317198589.dtc", 4, 0, DrumVoice.CLAP, 180f),
            Voice(156, "DRUMULATOR ROCK CHH", "7412932519.dtc", 3, 1, DrumVoice.CLOSED_HAT, 100f),
            Voice(157, "DRUMULATOR ROCK SNARE 2", "8181144456.dtc", 1, 0, DrumVoice.SNARE, 220f),
            Voice(158, "DRUMULATOR ROCK OHH", "7140902029.dtc", 3, 1, DrumVoice.OPEN_HAT, 900f),
            Voice(159, "DRUMULATOR ROCK SNARE 4", "7941429108.dtc", 1, 0, DrumVoice.SNARE, 190f),
            Voice(160, "DRUMULATOR ROCK TOM 1", "1302157775.dtc", 2, 0, DrumVoice.TOM, 320f),
            Voice(161, "DRUMULATOR ROCK TOM 2", "3665314945.dtc", 2, 0, DrumVoice.TOM, 360f),
            Voice(162, "DRUMULATOR ROCK T00", "7799899236.dtc", 2, 0, DrumVoice.TOM, 260f),
            Voice(163, "DRUMULATOR ROCK T01", "9242094973.dtc", 2, 0, DrumVoice.TOM, 280f),
            Voice(164, "DRUMULATOR ROCK KICK 3", "4463253969.dtc", 0, 0, DrumVoice.KICK, 200f),
            Voice(165, "DRUMULATOR ROCK SNARE 3", "5711374463.dtc", 1, 0, DrumVoice.SNARE, 260f),
            Voice(166, "DRUMULATOR ROCK RIDE", "8907241080.dtc", 3, 2, DrumVoice.CYMBAL, 1000f),
            Voice(167, "DRUMULATOR ROCK CRASH", "1707606557.dtc", 3, 2, DrumVoice.CYMBAL, 1200f)
        )),
        Preset(VintageDrumGenre.DRUMULATOR_JAZZ, "jazz", listOf(
            Voice(168, "DRUMULATOR JAZZ KICK", "4759576040.dtc", 0, 0, DrumVoice.KICK, 180f),
            Voice(169, "DRUMULATOR JAZZ K03", "4570938920.dtc", 0, 0, DrumVoice.KICK, 180f),
            Voice(170, "DRUMULATOR JAZZ SNARE", "3568649828.dtc", 1, 0, DrumVoice.SNARE, 200f),
            Voice(171, "DRUMULATOR JAZZ S04", "4592395426.dtc", 1, 0, DrumVoice.SNARE, 140f),
            Voice(172, "DRUMULATOR JAZZ CHH", "7412932519.dtc", 3, 1, DrumVoice.CLOSED_HAT, 100f),
            Voice(173, "DRUMULATOR JAZZ RIM", "4446193718.dtc", 7, 0, DrumVoice.RIMSHOT, 90f),
            Voice(174, "DRUMULATOR JAZZ OHH", "7140902029.dtc", 3, 1, DrumVoice.OPEN_HAT, 900f),
            Voice(175, "DRUMULATOR JAZZ S03", "6560653051.dtc", 1, 0, DrumVoice.SNARE, 220f),
            Voice(176, "DRUMULATOR JAZZ TOM 1", "1302157775.dtc", 2, 0, DrumVoice.TOM, 300f),
            Voice(177, "DRUMULATOR JAZZ TOM 2", "3665314945.dtc", 2, 0, DrumVoice.TOM, 340f),
            Voice(178, "DRUMULATOR JAZZ TOM 3", "9061062556.dtc", 2, 0, DrumVoice.TOM, 380f),
            Voice(179, "DRUMULATOR JAZZ K04", "7294535896.dtc", 0, 0, DrumVoice.KICK, 190f),
            Voice(180, "DRUMULATOR JAZZ RIDE 2", "8660436126.dtc", 3, 2, DrumVoice.CYMBAL, 900f),
            Voice(181, "DRUMULATOR JAZZ RIDE", "8907241080.dtc", 3, 2, DrumVoice.CYMBAL, 1100f),
            Voice(182, "DRUMULATOR JAZZ CRASH", "1707606557.dtc", 3, 2, DrumVoice.CYMBAL, 1200f),
            Voice(183, "DRUMULATOR JAZZ CHINA", "1937553597.dtc", 3, 2, DrumVoice.CYMBAL, 1300f)
        )),
        Preset(VintageDrumGenre.DRUMULATOR_ELECTRIC1, "electric1", listOf(
            Voice(184, "DRUMULATOR E1 KICK", "4759576040.dtc", 0, 0, DrumVoice.KICK, 190f),
            Voice(185, "DRUMULATOR E1 K01", "2302169695.dtc", 0, 0, DrumVoice.KICK, 170f),
            Voice(186, "DRUMULATOR E1 S00", "8781773108.dtc", 1, 0, DrumVoice.SNARE, 150f),
            Voice(187, "DRUMULATOR E1 CLAP", "9317198589.dtc", 4, 0, DrumVoice.CLAP, 180f),
            Voice(188, "DRUMULATOR E1 CHH", "7412932519.dtc", 3, 1, DrumVoice.CLOSED_HAT, 90f),
            Voice(189, "DRUMULATOR E1 RIM", "4446193718.dtc", 7, 0, DrumVoice.RIMSHOT, 80f),
            Voice(190, "DRUMULATOR E1 OHH", "7140902029.dtc", 3, 1, DrumVoice.OPEN_HAT, 800f),
            Voice(191, "DRUMULATOR E1 K02", "5047879539.dtc", 0, 0, DrumVoice.KICK, 180f),
            Voice(192, "DRUMULATOR E1 TOM 1", "1302157775.dtc", 2, 0, DrumVoice.TOM, 300f),
            Voice(193, "DRUMULATOR E1 TOM 2", "3665314945.dtc", 2, 0, DrumVoice.TOM, 340f),
            Voice(194, "DRUMULATOR E1 TOM 3", "9061062556.dtc", 2, 0, DrumVoice.TOM, 380f),
            Voice(195, "DRUMULATOR E1 COWBELL", "9220300695.dtc", 5, 0, DrumVoice.COWBELL, 280f),
            Voice(196, "DRUMULATOR E1 S01", "7625217868.dtc", 1, 0, DrumVoice.SNARE, 210f),
            Voice(197, "DRUMULATOR E1 TAMB", "4446187293.dtc", 6, 0, DrumVoice.SHAKER, 180f),
            Voice(198, "DRUMULATOR E1 SLAP", "4004845409.dtc", 1, 0, DrumVoice.SNARE, 130f),
            Voice(199, "DRUMULATOR E1 SNARE", "3568649828.dtc", 1, 0, DrumVoice.SNARE, 220f)
        )),
        Preset(VintageDrumGenre.DRUMULATOR_ELECTRIC2, "electric2", listOf(
            Voice(200, "DRUMULATOR E2 KICK 1", "7470497986.dtc", 0, 0, DrumVoice.KICK, 180f),
            Voice(201, "DRUMULATOR E2 KICK 2", "1856380323.dtc", 0, 0, DrumVoice.KICK, 170f),
            Voice(202, "DRUMULATOR E2 SNARE 1", "4781084384.dtc", 1, 0, DrumVoice.SNARE, 200f),
            Voice(203, "DRUMULATOR E2 SNARE 2", "8181144456.dtc", 1, 0, DrumVoice.SNARE, 190f),
            Voice(204, "DRUMULATOR E2 CHH", "7412932519.dtc", 3, 1, DrumVoice.CLOSED_HAT, 90f),
            Voice(205, "DRUMULATOR E2 KICK 3", "4463253969.dtc", 0, 0, DrumVoice.KICK, 160f),
            Voice(206, "DRUMULATOR E2 OHH", "7140902029.dtc", 3, 1, DrumVoice.OPEN_HAT, 800f),
            Voice(207, "DRUMULATOR E2 SLAP", "4004845409.dtc", 1, 0, DrumVoice.SNARE, 130f),
            Voice(208, "DRUMULATOR E2 TOM 1", "1302157775.dtc", 2, 0, DrumVoice.TOM, 300f),
            Voice(209, "DRUMULATOR E2 TOM 2", "3665314945.dtc", 2, 0, DrumVoice.TOM, 340f),
            Voice(210, "DRUMULATOR E2 TOM 3", "9061062556.dtc", 2, 0, DrumVoice.TOM, 380f),
            Voice(211, "DRUMULATOR E2 TAMB", "4446187293.dtc", 6, 0, DrumVoice.SHAKER, 180f),
            Voice(212, "DRUMULATOR E2 SNARE 3", "5711374463.dtc", 1, 0, DrumVoice.SNARE, 210f),
            Voice(213, "DRUMULATOR E2 SYNC CYM", "5533041985.dtc", 3, 2, DrumVoice.CYMBAL, 1000f),
            Voice(214, "DRUMULATOR E2 RIDE", "8907241080.dtc", 3, 2, DrumVoice.CYMBAL, 900f),
            Voice(215, "DRUMULATOR E2 CHINA", "1937553597.dtc", 3, 2, DrumVoice.CYMBAL, 1200f)
        )),
        Preset(VintageDrumGenre.DRUMULATOR_ALTERNATIVE, "alternative", listOf(
            Voice(216, "DRUMULATOR ALT KICK", "4759576040.dtc", 0, 0, DrumVoice.KICK, 180f),
            Voice(217, "DRUMULATOR ALT ELECTRIC KICK", "3752310402.dtc", 0, 0, DrumVoice.KICK, 160f),
            Voice(218, "DRUMULATOR ALT SNARE", "3568649828.dtc", 1, 0, DrumVoice.SNARE, 200f),
            Voice(219, "DRUMULATOR ALT CLAP", "9317198589.dtc", 4, 0, DrumVoice.CLAP, 180f),
            Voice(220, "DRUMULATOR ALT CHH", "9538572691.dtc", 3, 1, DrumVoice.CLOSED_HAT, 90f),
            Voice(221, "DRUMULATOR ALT RIM", "4446193718.dtc", 7, 0, DrumVoice.RIMSHOT, 80f),
            Voice(222, "DRUMULATOR ALT OHH", "7140902029.dtc", 3, 1, DrumVoice.OPEN_HAT, 800f),
            Voice(223, "DRUMULATOR ALT SHOT", "3399417000.dtc", 7, 0, DrumVoice.PERC, 100f),
            Voice(224, "DRUMULATOR ALT TOM 1", "1302157775.dtc", 2, 0, DrumVoice.TOM, 300f),
            Voice(225, "DRUMULATOR ALT TOM 2", "3665314945.dtc", 2, 0, DrumVoice.TOM, 340f),
            Voice(226, "DRUMULATOR ALT CAR BEEP", "5737800254.dtc", 7, 0, DrumVoice.PERC, 120f),
            Voice(227, "DRUMULATOR ALT CABASA", "4758244547.dtc", 6, 0, DrumVoice.SHAKER, 180f),
            Voice(228, "DRUMULATOR ALT DOG", "4111635605.dtc", 7, 0, DrumVoice.PERC, 160f),
            Voice(229, "DRUMULATOR ALT GUN FIRE", "5008158710.dtc", 7, 0, DrumVoice.PERC, 180f),
            Voice(230, "DRUMULATOR ALT RIDE", "8907241080.dtc", 3, 2, DrumVoice.CYMBAL, 900f),
            Voice(231, "DRUMULATOR ALT CRASH", "1707606557.dtc", 3, 2, DrumVoice.CYMBAL, 1200f)
        ))
    )

    private val voiceLookup = presets.flatMap { preset ->
        preset.voices.map { voice -> voice.id to (preset to voice) }
    }.toMap()
    private val samples = ConcurrentHashMap<Int, FloatArray>()

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Pair<Preset, Voice>? = voiceLookup[id]

    fun info(id: Int): VintagePresetInfo? = voice(id)?.let { (_, itVoice) ->
        VintagePresetInfo(
            itVoice.id,
            itVoice.name,
            compactPadLabel(itVoice.name),
            MACHINE,
            itVoice.family,
            itVoice.muteGroup,
            0f,
            itVoice.nominalDecayMs
        )
    }

    fun baseGenre(genre: VintageDrumGenre): VintageDrumGenre = when (genre) {
        VintageDrumGenre.DRUMULATOR_SYNTH_STOCK -> VintageDrumGenre.DRUMULATOR_STOCK
        VintageDrumGenre.DRUMULATOR_SYNTH_ROCK -> VintageDrumGenre.DRUMULATOR_ROCK
        VintageDrumGenre.DRUMULATOR_SYNTH_JAZZ -> VintageDrumGenre.DRUMULATOR_JAZZ
        VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC1 -> VintageDrumGenre.DRUMULATOR_ELECTRIC1
        VintageDrumGenre.DRUMULATOR_SYNTH_ELECTRIC2 -> VintageDrumGenre.DRUMULATOR_ELECTRIC2
        VintageDrumGenre.DRUMULATOR_SYNTH_ALTERNATIVE -> VintageDrumGenre.DRUMULATOR_ALTERNATIVE
        else -> genre
    }

    fun drumVoice(id: Int): DrumVoice? = voice(id)?.second?.drumVoice

    internal fun family(id: Int): Int = voice(id)?.second?.family ?: -1

    internal fun clock(id: Int): Int = PLAYBACK_HZ

    fun generateKit(
        genre: VintageDrumGenre,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val target = baseGenre(genre)
        val preset = presets.firstOrNull { it.genre == target }
            ?: error("No Drumulator preset for ${genre.name}")
        return preset.voices.mapIndexed { index, voice ->
            checkCancelled()
            val patch = VintageDrumPatch(presetId = voice.id, machineId = MACHINE, level = 1f)
            KitPad(
                padIndex = index,
                name = compactPadLabel(voice.name),
                pcm = if (index in activePadIndices) {
                    VintageDrumSynth.render(patch, checkCancelled = checkCancelled)
                } else ShortArray(0),
                muteGroup = voice.muteGroup,
                vintageDrumPatch = patch
            )
        }
    }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val (preset, voice) = requireNotNull(voice(patch.presetId))
        val source = samples.computeIfAbsent(voice.id) {
            val path = "/old/drumulator/${preset.folder}/${voice.resource}"
            val bytes = checkNotNull(javaClass.getResourceAsStream(path)) {
                "Missing E-mu Drumulator preset sample: $path"
            }.use { it.readBytes() }
            FloatArray(bytes.size) { i ->
                if ((i and 4095) == 0) checkCancelled()
                decodeMuLaw(bytes[i].toInt() and 255)
            }
        }
        return reconstruct(source, voice.family, patch, sampleRate, checkCancelled)
    }

    /** Shared μ-law clock/DAC reconstruction for the original bank and DRUMULATOR SYNTH. */
    internal fun reconstruct(
        dac: FloatArray,
        family: Int,
        patch: VintageDrumPatch,
        sampleRate: Int,
        checkCancelled: () -> Unit
    ): FloatArray {
        val audio = WavFileDecoder.resampleFloat(dac, 1, PLAYBACK_HZ, sampleRate, checkCancelled)
        if (audio.isEmpty()) return audio
        val dacProfile = when (family) {
            0 -> VintageDacDsp.DacProfile(
                cutoffHz = 7_600f,
                envSweepHz = 2_800f,
                envDecayMs = 20f,
                poles = 4,
                resonance = 0.12f,
                drive = 0.14f,
                asymmetry = 0.03f,
                eqFreqHz = 95f,
                eqGainDb = 0.9f,
                eqQ = 0.9f
            )
            2 -> VintageDacDsp.DacProfile(
                cutoffHz = 1_250f,
                envSweepHz = 6_800f,
                envDecayMs = 18f,
                poles = 4,
                resonance = 0.02f,
                drive = 0.01f
            )
            1, 4, 7 -> VintageDacDsp.DacProfile(
                cutoffHz = 9_200f,
                envSweepHz = 2_200f,
                envDecayMs = 22f,
                poles = 4,
                resonance = 0.13f,
                drive = 0.14f,
                asymmetry = 0.03f,
                eqFreqHz = 1_800f,
                eqGainDb = 0.7f,
                eqQ = 1.2f
            )
            else -> VintageDacDsp.DacProfile(
                cutoffHz = 10_800f,
                poles = 4,
                resonance = 0.08f,
                drive = 0.10f,
                asymmetry = 0.02f
            )
        }
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, dacProfile)
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val makeup = if (peak in 0.01f..0.48f) minOf(2.0f, 0.72f / peak) else 1f
        val headroom = if (peak > 1e-6f) minOf(makeup, 0.94f / peak) else 1f
        val level = patch.level * headroom
        val out = OfflineFloatAdmission.floats(audio.size) { audio[it] * level }
        VintageDacDsp.applyCosineEdgeFadesInPlace(out, sampleRate)
        return out
    }

    internal fun decodeMuLaw(code: Int): Float {
        val negative = code and 0x80 != 0
        val chord = (code ushr 4) and 7
        val step = code and 15
        val units = (((2 * step + 33) shl chord) - 33).coerceAtLeast(0)
        val magnitude = units / 8031f
        return if (negative) -magnitude else magnitude
    }

    internal fun encodeMuLaw(sample: Float): Float {
        val magnitude = sample.coerceIn(-1f, 1f)
        var bestCode = 0
        var bestError = Float.POSITIVE_INFINITY
        for (code in 0 until 256) {
            val candidate = decodeMuLaw(code)
            val error = abs(candidate - magnitude)
            if (error < bestError) {
                bestError = error
                bestCode = code
            }
        }
        return decodeMuLaw(bestCode)
    }
}
