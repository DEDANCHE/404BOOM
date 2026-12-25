package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.random.Random

enum class RegisterChipStyle(val label: String, val shortLabel: String, internal val bpm: Int? = null) {
    ORIGINAL("Original Drum / Percussion", "Original"),
    ARCADE("Arcade 80s Coin & Laser", "Arcade", 135),
    DEMOSCENE("Demoscene / Tracker", "Demoscene", 128),
    SHMUP_OST("Shmup / 16-Bit Action", "Shmup", 140),
    LSDJ_ELECTRO("LSDJ / Chiptune Electro", "LSDJ", 132),
    CHIP_BREAK("Chip Breakbeat / Jungle", "Chip Break", 160),
    ELECTRO_SYNTH("Electro / Synthwave", "Electro", 120),
    ELECTRO_FUNK("Electro-Funk / Fusion", "Electro-Funk", 116),
    INDUSTRIAL_EBM("Industrial / Metallic EBM", "Industrial", 134),
    PHONK("Phonk 8-Bit", "Phonk", 132),
    BRAZIL_PHONK("Brazil Phonk / Funk 8-Bit", "Brazil Phonk", 130),
    TRAP("Trap / Drill 8-Bit", "Trap", 142),
    DANCEHALL("90s Dancehall / Digital", "Dancehall", 96),
    BOOM_BAP("Boom Bap 8-Bit", "Boom Bap", 90)
}

/** Each row follows the register kits' shared 16-pad drum and percussion layout. */
object RegisterChipKits {
    private enum class Sound { BODY, PULSE, SQUARE, BELL, NOISE, METAL, LAYER, DIGITAL }

    private data class Voice(
        val name: String,
        val sound: Sound,
        val semitones: Int,
        val decay: Float,
        val sweep: Float = 0f,
        val noiseHz: Float = 18_000f,
        val mix: Float = 0.58f
    )

    private val arcade = listOf(
        Voice("Coin Kick", Sound.PULSE, 5, 105f, 31f),
        Voice("Cabinet Thump", Sound.LAYER, 0, 140f, 20f, 6_200f, 0.26f),
        Voice("Blaster Snare", Sound.LAYER, 24, 99f, 18f, 25_000f),
        Voice("Pixel Clap", Sound.NOISE, 0, 87f, noiseHz = 31_000f),
        Voice("Spark Hat", Sound.METAL, 0, 33f, noiseHz = 47_500f),
        Voice("Tick Hat", Sound.NOISE, 0, 46f, noiseHz = 23_500f),
        Voice("Shield Hat", Sound.NOISE, 0, 158f, noiseHz = 40_500f),
        Voice("Zap Rim", Sound.PULSE, 36, 53f, -12f),
        Voice("Laser Drop", Sound.SQUARE, 19, 122f, 34f),
        Voice("Laser Rise", Sound.PULSE, 36, 105f, -20f),
        Voice("Coin Ping", Sound.SQUARE, 43, 69f, 5f),
        Voice("Bonus Bell", Sound.BELL, 43, 142f, 8f),
        Voice("Ghost Blip", Sound.DIGITAL, 26, 50f, 13f, 15_000f),
        Voice("Static Shaker", Sound.METAL, 0, 94f, noiseHz = 25_000f),
        Voice("Menu Click", Sound.PULSE, 48, 37f, -8f),
        Voice("Boss Burst", Sound.NOISE, 0, 258f, noiseHz = 47_500f)
    )

    private val phonk = listOf(
        Voice("Phonk Slide Kick", Sound.BODY, 0, 305f, 20f),
        Voice("Phonk Crush Kick", Sound.LAYER, 0, 159f, 28f, 6_800f, 0.25f),
        Voice("Phonk Crunch Snare", Sound.LAYER, 12, 151f, 9f, 14_000f, 0.78f),
        Voice("Phonk Slap Clap", Sound.NOISE, 0, 108f, noiseHz = 23_500f),
        Voice("Phonk Short Hat", Sound.METAL, 0, 36f, noiseHz = 32_000f),
        Voice("Phonk Roll Hat", Sound.METAL, 0, 55f, noiseHz = 44_000f),
        Voice("Phonk Air Hat", Sound.NOISE, 0, 160f, noiseHz = 33_500f),
        Voice("Phonk Rim", Sound.PULSE, 26, 50f, 8f),
        Voice("Phonk Bass Tom", Sound.BODY, 5, 175f, 18f),
        Voice("Phonk Pulse Tom", Sound.SQUARE, 17, 110f, 13f),
        Voice("Phonk Bell Low", Sound.BELL, 24, 131f, 4f),
        Voice("Phonk Cowbell", Sound.BELL, 36, 178f, 0f),
        Voice("Phonk Ghost Snare", Sound.DIGITAL, 12, 55f, 7f, 10_500f),
        Voice("Phonk Grain Shaker", Sound.METAL, 0, 91f, noiseHz = 11_000f),
        Voice("Phonk Tick Block", Sound.PULSE, 40, 43f, 0f),
        Voice("Phonk Grit Crash", Sound.NOISE, 0, 242f, noiseHz = 32_500f)
    )

    private val dancehall = listOf(
        Voice("Dancehall Round Kick", Sound.BODY, 0, 176f, 15f),
        Voice("Dancehall Square Kick", Sound.SQUARE, 7, 106f, 24f),
        Voice("Dancehall Snap Snare", Sound.LAYER, 19, 95f, 5f, 18_500f, 0.65f),
        Voice("Dancehall Clap", Sound.NOISE, 0, 103f, noiseHz = 19_500f),
        Voice("Dancehall Tight Hat", Sound.NOISE, 0, 34f, noiseHz = 38_000f),
        Voice("Dancehall Pedal Hat", Sound.METAL, 0, 57f, noiseHz = 22_500f),
        Voice("Dancehall Open Hat", Sound.NOISE, 0, 131f, noiseHz = 33_000f),
        Voice("Dancehall Dry Rim", Sound.PULSE, 36, 38f, 2f),
        Voice("Dancehall Low Bongo", Sound.BODY, 12, 132f, 9f),
        Voice("Dancehall High Bongo", Sound.PULSE, 24, 83f, 8f),
        Voice("Dancehall Woodblock", Sound.PULSE, 36, 54f, 3f),
        Voice("Dancehall Yard Bell", Sound.BELL, 33, 154f, 1f),
        Voice("Dancehall Ghost Snare", Sound.NOISE, 0, 62f, noiseHz = 8_900f),
        Voice("Dancehall Shaker", Sound.NOISE, 0, 120f, noiseHz = 17_500f),
        Voice("Dancehall Clave", Sound.PULSE, 43, 39f, 2f),
        Voice("Dancehall Splash", Sound.NOISE, 0, 183f, noiseHz = 35_000f)
    )

    private val boomBap = listOf(
        Voice("Boom Bap Sub Kick", Sound.BODY, 0, 194f, 13f),
        Voice("Boom Bap Break Kick", Sound.LAYER, 0, 139f, 17f, 5_200f, 0.22f),
        Voice("Boom Bap Break Snare", Sound.LAYER, 14, 155f, 4f, 13_500f, 0.72f),
        Voice("Boom Bap Dust Clap", Sound.NOISE, 0, 125f, noiseHz = 16_000f),
        Voice("Boom Bap Dust Hat", Sound.NOISE, 0, 44f, noiseHz = 23_000f),
        Voice("Boom Bap Pedal Hat", Sound.METAL, 0, 63f, noiseHz = 14_500f),
        Voice("Boom Bap Open Hat", Sound.NOISE, 0, 163f, noiseHz = 25_000f),
        Voice("Boom Bap Stick", Sound.PULSE, 32, 49f, 2f),
        Voice("Boom Bap Floor Tom", Sound.BODY, 9, 167f, 7f),
        Voice("Boom Bap Rack Tom", Sound.BODY, 19, 103f, 8f),
        Voice("Boom Bap Woodblock", Sound.PULSE, 33, 57f, 3f),
        Voice("Boom Bap Bell", Sound.BELL, 29, 115f, 0f),
        Voice("Boom Bap Ghost Snare", Sound.DIGITAL, 9, 52f, 0f, 8_700f),
        Voice("Boom Bap Brush Shaker", Sound.NOISE, 0, 114f, noiseHz = 13_000f),
        Voice("Boom Bap Clave", Sound.PULSE, 38, 45f, -2f),
        Voice("Boom Bap Ride", Sound.NOISE, 0, 290f, noiseHz = 27_000f)
    )

    private val demoscene = listOf(
        Voice("Tracker Punch Kick", Sound.BODY, 0, 152f, 24f),
        Voice("Demo Sub Drop", Sound.LAYER, -2, 198f, 29f, 5_600f, 0.22f),
        Voice("Amiga Noise Snare", Sound.LAYER, 16, 134f, 10f, 20_500f, 0.72f),
        Voice("Demo Gate Clap", Sound.NOISE, 0, 108f, noiseHz = 26_000f),
        Voice("Tracker Crisp Hat", Sound.METAL, 0, 31f, noiseHz = 42_000f),
        Voice("Demo Pedal Hat", Sound.NOISE, 0, 52f, noiseHz = 24_500f),
        Voice("Demo Open Hat", Sound.NOISE, 0, 174f, noiseHz = 36_000f),
        Voice("Sync Rim Tick", Sound.PULSE, 37, 44f, 9f),
        Voice("Demo Low Tom", Sound.BODY, 11, 148f, 14f),
        Voice("Demo High Tom", Sound.PULSE, 22, 98f, 12f),
        Voice("Arp Pulse Block", Sound.SQUARE, 36, 52f, 6f),
        Voice("Tracker Ring Bell", Sound.BELL, 39, 162f, 2f),
        Voice("Demo Ghost Snare", Sound.DIGITAL, 14, 52f, 4f, 12_800f, 0.56f),
        Voice("Mod Shaker", Sound.NOISE, 0, 96f, noiseHz = 19_500f),
        Voice("Tracker Clave", Sound.PULSE, 44, 38f, 5f),
        Voice("Demo Sweep Crash", Sound.NOISE, 0, 290f, noiseHz = 38_000f)
    )

    private val shmupOst = listOf(
        Voice("Shmup Tight Kick", Sound.PULSE, 2, 118f, 30f),
        Voice("Stage Layer Kick", Sound.LAYER, 0, 136f, 22f, 7_200f, 0.28f),
        Voice("Action Snare", Sound.LAYER, 20, 116f, 13f, 24_000f, 0.74f),
        Voice("Arcade Burst Clap", Sound.NOISE, 0, 94f, noiseHz = 28_500f),
        Voice("Rapid Fire Hat", Sound.METAL, 0, 26f, noiseHz = 46_000f),
        Voice("Stage Pedal Hat", Sound.METAL, 0, 44f, noiseHz = 29_000f),
        Voice("Turbo Open Hat", Sound.NOISE, 0, 152f, noiseHz = 41_000f),
        Voice("Laser Rim", Sound.PULSE, 38, 40f, -10f),
        Voice("Boss Floor Tom", Sound.BODY, 12, 138f, 18f),
        Voice("Boss Rack Tom", Sound.SQUARE, 23, 92f, 15f),
        Voice("Powerup Block", Sound.SQUARE, 41, 56f, 8f),
        Voice("FM-Style Bell", Sound.BELL, 40, 150f, 4f),
        Voice("Rapid Ghost Snare", Sound.DIGITAL, 18, 44f, 10f, 16_000f),
        Voice("Spark Shaker", Sound.METAL, 0, 84f, noiseHz = 26_500f),
        Voice("Shot Clave", Sound.PULSE, 47, 32f, -6f),
        Voice("Explosion Crash", Sound.NOISE, 0, 275f, noiseHz = 44_000f)
    )

    private val lsdjElectro = listOf(
        Voice("LSDJ Wave Kick", Sound.BODY, 0, 162f, 26f),
        Voice("LSDJ Hard Kick", Sound.PULSE, 3, 124f, 32f),
        Voice("LSDJ Snap Snare", Sound.LAYER, 15, 118f, 11f, 19_000f, 0.70f),
        Voice("LSDJ Bit Clap", Sound.NOISE, 0, 98f, noiseHz = 22_500f),
        Voice("LSDJ Tick Hat", Sound.METAL, 0, 29f, noiseHz = 39_000f),
        Voice("LSDJ Pedal Hat", Sound.NOISE, 0, 49f, noiseHz = 26_000f),
        Voice("LSDJ Air Hat", Sound.NOISE, 0, 182f, noiseHz = 43_000f),
        Voice("LSDJ Pulse Rim", Sound.PULSE, 39, 39f, 8f),
        Voice("LSDJ Sub Tom", Sound.BODY, 9, 154f, 14f),
        Voice("LSDJ Pulse Tom", Sound.PULSE, 21, 102f, 10f),
        Voice("LSDJ Wood Blip", Sound.PULSE, 36, 48f, 4f),
        Voice("LSDJ Chime Bell", Sound.BELL, 34, 146f, 2f),
        Voice("LSDJ Ghost Hit", Sound.DIGITAL, 12, 46f, 6f, 11_800f),
        Voice("LSDJ Noise Shaker", Sound.METAL, 0, 86f, noiseHz = 16_000f),
        Voice("LSDJ Clave", Sound.PULSE, 45, 36f, 2f),
        Voice("LSDJ White Crash", Sound.NOISE, 0, 298f, noiseHz = 35_000f)
    )

    private val chipBreak = listOf(
        Voice("Break Punch Kick", Sound.BODY, 2, 112f, 19f),
        Voice("Jungle Sub Kick", Sound.LAYER, 0, 148f, 15f, 5_800f, 0.20f),
        Voice("Break Crack Snare", Sound.LAYER, 19, 104f, 8f, 23_500f, 0.78f),
        Voice("Break Snap Clap", Sound.NOISE, 0, 78f, noiseHz = 27_500f),
        Voice("Jungle Tick Hat", Sound.METAL, 0, 24f, noiseHz = 44_000f),
        Voice("Break Pedal Hat", Sound.NOISE, 0, 42f, noiseHz = 25_000f),
        Voice("Amen Open Hat", Sound.NOISE, 0, 138f, noiseHz = 39_500f),
        Voice("Break Side Stick", Sound.PULSE, 36, 36f, 5f),
        Voice("Break Floor Tom", Sound.BODY, 11, 126f, 12f),
        Voice("Break Rack Tom", Sound.BODY, 22, 84f, 10f),
        Voice("Break Rim Block", Sound.PULSE, 38, 43f, 3f),
        Voice("Break Cowbell", Sound.BELL, 35, 112f, 1f),
        Voice("Shuffle Ghost Snare", Sound.DIGITAL, 16, 41f, 3f, 14_200f, 0.62f),
        Voice("Fast Brush Shaker", Sound.NOISE, 0, 72f, noiseHz = 21_500f),
        Voice("Break Clave", Sound.PULSE, 44, 31f, 2f),
        Voice("Break Ride Crash", Sound.NOISE, 0, 226f, noiseHz = 33_500f)
    )

    private val electroSynth = listOf(
        Voice("Electro Pulse Kick", Sound.PULSE, 0, 168f, 27f),
        Voice("Electro Sub Kick", Sound.BODY, -2, 220f, 22f),
        Voice("Synthwave Snare", Sound.LAYER, 14, 164f, 8f, 17_500f, 0.76f),
        Voice("Gated Synth Clap", Sound.NOISE, 0, 146f, noiseHz = 21_000f),
        Voice("Electro Closed Hat", Sound.METAL, 0, 33f, noiseHz = 37_500f),
        Voice("Electro Pedal Hat", Sound.NOISE, 0, 56f, noiseHz = 22_000f),
        Voice("Electro Open Hat", Sound.NOISE, 0, 192f, noiseHz = 34_000f),
        Voice("Electro Sync Rim", Sound.PULSE, 35, 48f, 7f),
        Voice("Simmons Low Tom", Sound.BODY, 10, 184f, 17f),
        Voice("Simmons High Tom", Sound.SQUARE, 21, 128f, 15f),
        Voice("Electro Woodblock", Sound.SQUARE, 33, 55f, 3f),
        Voice("Electro Ring Bell", Sound.BELL, 36, 176f, 0f),
        Voice("Electro Ghost Snare", Sound.DIGITAL, 11, 58f, 4f, 11_200f),
        Voice("Synth Shaker", Sound.NOISE, 0, 108f, noiseHz = 18_000f),
        Voice("Electro Clave", Sound.PULSE, 43, 41f, -3f),
        Voice("Gated Synth Crash", Sound.NOISE, 0, 320f, noiseHz = 31_000f)
    )

    private val electroFunk = listOf(
        Voice("Funk Round Kick", Sound.BODY, 0, 156f, 18f),
        Voice("Funk Tight Kick", Sound.LAYER, 3, 116f, 22f, 6_000f, 0.24f),
        Voice("Funk Pop Snare", Sound.LAYER, 17, 128f, 9f, 18_500f, 0.68f),
        Voice("Funk Hand Clap", Sound.NOISE, 0, 102f, noiseHz = 20_500f),
        Voice("Funk Tight Hat", Sound.NOISE, 0, 30f, noiseHz = 35_000f),
        Voice("Funk Pedal Hat", Sound.METAL, 0, 54f, noiseHz = 20_000f),
        Voice("Funk Open Hat", Sound.NOISE, 0, 148f, noiseHz = 31_500f),
        Voice("Funk Rimshot", Sound.PULSE, 34, 42f, 6f),
        Voice("Fusion Low Tom", Sound.BODY, 11, 144f, 11f),
        Voice("Fusion High Tom", Sound.BODY, 20, 96f, 9f),
        Voice("Fusion Woodblock", Sound.PULSE, 36, 49f, 4f),
        Voice("Funk Cowbell", Sound.BELL, 33, 138f, 1f),
        Voice("Funk Ghost Snare", Sound.DIGITAL, 14, 48f, 2f, 10_400f),
        Voice("Cabasa Shaker", Sound.NOISE, 0, 94f, noiseHz = 19_000f),
        Voice("Funk Clave", Sound.PULSE, 42, 37f, 2f),
        Voice("Fusion Ride", Sound.NOISE, 0, 265f, noiseHz = 28_500f)
    )

    private val industrialEbm = listOf(
        Voice("EBM Stomp Kick", Sound.LAYER, -3, 162f, 25f, 4_800f, 0.30f),
        Voice("Metallic Hammer Kick", Sound.PULSE, 0, 128f, 34f),
        Voice("Clang Snare", Sound.LAYER, 13, 148f, 12f, 15_500f, 0.80f),
        Voice("Steel Plate Clap", Sound.NOISE, 0, 124f, noiseHz = 18_000f),
        Voice("Rivet Closed Hat", Sound.METAL, 0, 28f, noiseHz = 30_000f),
        Voice("Steam Pedal Hat", Sound.METAL, 0, 50f, noiseHz = 16_500f),
        Voice("Factory Open Hat", Sound.NOISE, 0, 178f, noiseHz = 26_000f),
        Voice("Anvil Rim", Sound.PULSE, 29, 46f, -11f),
        Voice("Pipe Low Tom", Sound.BODY, 7, 172f, 16f),
        Voice("Pipe High Tom", Sound.SQUARE, 18, 114f, 14f),
        Voice("Piston Block", Sound.BELL, 26, 62f, 6f),
        Voice("Clang Bell", Sound.BELL, 31, 188f, -2f),
        Voice("Grind Ghost Snare", Sound.DIGITAL, 10, 54f, 9f, 9_800f),
        Voice("Wire Shaker", Sound.METAL, 0, 88f, noiseHz = 14_500f),
        Voice("Industrial Zap", Sound.PULSE, 38, 49f, -18f),
        Voice("Metallic Crash", Sound.NOISE, 0, 315f, noiseHz = 24_500f)
    )

    private val trap = listOf(
        Voice("Trap Sub 808 Kick", Sound.BODY, -2, 340f, 22f),
        Voice("Trap Punch Kick", Sound.LAYER, 0, 115f, 29f, 6_400f, 0.24f),
        Voice("Trap Snap Snare", Sound.LAYER, 15, 122f, 10f, 22_000f, 0.78f),
        Voice("Trap Tight Clap", Sound.NOISE, 0, 96f, noiseHz = 25_000f),
        Voice("Trap Razor Hat", Sound.METAL, 0, 24f, noiseHz = 46_000f),
        Voice("Trap Roll Hat", Sound.METAL, 0, 40f, noiseHz = 36_000f),
        Voice("Trap Airy Open Hat", Sound.NOISE, 0, 165f, noiseHz = 38_000f),
        Voice("Trap Dry Rim", Sound.PULSE, 30, 42f, 6f),
        Voice("Trap Deep Tom", Sound.BODY, 7, 178f, 16f),
        Voice("Trap Mid Tom", Sound.BODY, 16, 112f, 12f),
        Voice("Trap Dark Block", Sound.PULSE, 36, 48f, 2f),
        Voice("Trap Tuned Bell", Sound.BELL, 34, 162f, 0f),
        Voice("Trap Ghost Snare", Sound.DIGITAL, 12, 46f, 6f, 11_800f),
        Voice("Trap Rattle Shaker", Sound.METAL, 0, 88f, noiseHz = 18_500f),
        Voice("Trap Sharp Clave", Sound.PULSE, 42, 34f, 0f),
        Voice("Trap Dark Crash", Sound.NOISE, 0, 260f, noiseHz = 32_000f)
    )

    private val brazilPhonk = listOf(
        Voice("Baile Sub Kick", Sound.BODY, -1, 265f, 25f),
        Voice("Baile Hard Kick", Sound.LAYER, 0, 142f, 31f, 7_200f, 0.30f),
        Voice("Baile Dry Snare", Sound.LAYER, 13, 110f, 11f, 16_500f, 0.72f),
        Voice("Baile Slap Clap", Sound.NOISE, 0, 104f, noiseHz = 24_000f),
        Voice("Baile Tight Hat", Sound.METAL, 0, 28f, noiseHz = 35_000f),
        Voice("Baile Pedal Hat", Sound.METAL, 0, 48f, noiseHz = 22_000f),
        Voice("Baile Open Hat", Sound.NOISE, 0, 145f, noiseHz = 31_000f),
        Voice("Baile Sharp Rim", Sound.PULSE, 33, 38f, 9f),
        Voice("Baile Surdo Tom", Sound.BODY, 6, 168f, 18f),
        Voice("Baile Atabaque", Sound.PULSE, 19, 92f, 14f),
        Voice("Baile Agogo Low", Sound.BELL, 28, 118f, 3f),
        Voice("Brazil Phonk Cowbell", Sound.BELL, 37, 172f, 0f),
        Voice("Baile Ghost Snare", Sound.DIGITAL, 12, 46f, 8f, 12_200f),
        Voice("Baile Ganza Shaker", Sound.METAL, 0, 94f, noiseHz = 17_500f),
        Voice("Baile Whistle Clave", Sound.PULSE, 41, 42f, 3f),
        Voice("Baile Crash Burst", Sound.NOISE, 0, 235f, noiseHz = 30_000f)
    )

    fun applyStyle(
        genre: ChipDrumGenre, rootNote: Int, scale: MusicalScale, pads: List<KitPad>, random: Random
    ): List<KitPad> {
        val style = requireNotNull(genre.registerStyle)
        val voices = when (style) {
            RegisterChipStyle.ORIGINAL -> return pads
            RegisterChipStyle.ARCADE -> arcade
            RegisterChipStyle.DEMOSCENE -> demoscene
            RegisterChipStyle.SHMUP_OST -> shmupOst
            RegisterChipStyle.LSDJ_ELECTRO -> lsdjElectro
            RegisterChipStyle.CHIP_BREAK -> chipBreak
            RegisterChipStyle.ELECTRO_SYNTH -> electroSynth
            RegisterChipStyle.ELECTRO_FUNK -> electroFunk
            RegisterChipStyle.INDUSTRIAL_EBM -> industrialEbm
            RegisterChipStyle.PHONK -> phonk
            RegisterChipStyle.BRAZIL_PHONK -> brazilPhonk
            RegisterChipStyle.TRAP -> trap
            RegisterChipStyle.DANCEHALL -> dancehall
            RegisterChipStyle.BOOM_BAP -> boomBap
        }
        val color = when (style) {
            RegisterChipStyle.ARCADE, RegisterChipStyle.SHMUP_OST -> 1.28f
            RegisterChipStyle.DEMOSCENE, RegisterChipStyle.ELECTRO_SYNTH -> 1.12f
            RegisterChipStyle.INDUSTRIAL_EBM -> 0.78f
            RegisterChipStyle.PHONK -> 0.84f
            RegisterChipStyle.BRAZIL_PHONK -> 0.80f
            RegisterChipStyle.TRAP -> 0.86f
            RegisterChipStyle.BOOM_BAP -> 0.67f
            else -> 1f
        }
        check(pads.size == voices.size)
        return pads.zip(voices) { pad, voice ->
            val base = checkNotNull(pad.chipPatch)
            if (base.pokeyProgramVersion != 0) {
                return@zip stylePokey(style, pad, base, voice, rootNote, scale, random)
            }
            val waveform = waveform(voice.sound, base, random)
            val degree = Math.floorMod(voice.semitones, 12)
            val scaleNote = scale.intervals.minByOrNull { abs(it - degree) } ?: degree
            val midi = (rootNote + voice.semitones - degree + scaleNote).coerceIn(21, 108)
            val detune = if (base.voice == DrumVoice.KICK) 0.0 else random.nextDouble(-0.32, 0.32)
            val sidToneBase = if (base.sid6581 || base.sid8580) base.toneHz * color * random.nextDouble(0.92, 1.09).toFloat() else base.toneHz
            val tunedToneHz = when {
                (base.sid6581 || base.sid8580) && (style == RegisterChipStyle.TRAP || style == RegisterChipStyle.BRAZIL_PHONK) && pad.padIndex == 0 ->
                    minOf(sidToneBase, 520f)
                base.sid6581 || base.sid8580 -> sidToneBase
                base.ay38910 || base.huc6280 || base.saa1099 || base.amigaPaula -> when (style) {
                    RegisterChipStyle.BOOM_BAP -> if (base.amigaPaula) 3_300f else 9_200f
                    RegisterChipStyle.PHONK, RegisterChipStyle.BRAZIL_PHONK, RegisterChipStyle.TRAP -> if (base.amigaPaula) 5_600f else 11_200f
                    RegisterChipStyle.INDUSTRIAL_EBM -> if (base.amigaPaula) 4_800f else 10_400f
                    else -> if (base.amigaPaula) base.toneHz else 14_000f
                }
                else -> base.toneHz
            }
            val tunedResonance = if (base.sid6581 || base.sid8580) when (style) {
                RegisterChipStyle.INDUSTRIAL_EBM -> (base.resonance + 0.85f).coerceIn(0.7f, 3.45f)
                RegisterChipStyle.DEMOSCENE, RegisterChipStyle.ELECTRO_SYNTH -> (base.resonance + 0.35f).coerceIn(0.7f, 3.45f)
                RegisterChipStyle.TRAP, RegisterChipStyle.BRAZIL_PHONK -> (base.resonance + 0.45f).coerceIn(0.7f, 3.45f)
                else -> base.resonance
            } else base.resonance
            val tunedFilterEnv = if (base.sid6581 || base.sid8580) when (style) {
                RegisterChipStyle.INDUSTRIAL_EBM -> if (pad.padIndex in setOf(0, 1, 2, 11)) base.filterEnvSemi + 10f else base.filterEnvSemi
                RegisterChipStyle.DEMOSCENE, RegisterChipStyle.ELECTRO_SYNTH -> base.filterEnvSemi + 5f
                RegisterChipStyle.TRAP, RegisterChipStyle.BRAZIL_PHONK -> if (pad.padIndex == 10 || pad.padIndex == 11) base.filterEnvSemi + 6f else base.filterEnvSemi
                else -> base.filterEnvSemi
            } else base.filterEnvSemi
            val styleArp = when {
                style in setOf(RegisterChipStyle.DEMOSCENE, RegisterChipStyle.LSDJ_ELECTRO, RegisterChipStyle.SHMUP_OST, RegisterChipStyle.ARCADE) &&
                    pad.padIndex == 10 && !waveform.isNoiseOnly -> intArrayOf(0, 7, 12)
                style in setOf(RegisterChipStyle.DEMOSCENE, RegisterChipStyle.LSDJ_ELECTRO, RegisterChipStyle.SHMUP_OST) &&
                    pad.padIndex == 11 && !waveform.isNoiseOnly -> intArrayOf(0, 3, 7)
                else -> base.arpSemitones
            }
            val patch = base.copy(
                baseHz = (440.0 * StrictMath.pow(2.0, (midi - 69 + detune) / 12.0)).toFloat(),
                waveform = waveform,
                decayMs = voice.decay * random.nextDouble(0.83, 1.18).toFloat(),
                pitchSweepSemi = voice.sweep * random.nextDouble(0.81, 1.19).toFloat(),
                pitchDecayMs = minOf(voice.decay * 0.39f, base.pitchDecayMs) * random.nextDouble(0.80, 1.21).toFloat(),
                lfsrRateHz = voice.noiseHz * random.nextDouble(0.77, 1.24).toFloat(),
                lfsr7Bit = waveform == ChipWaveform.LFSR_7BIT,
                noiseMix = (voice.mix + random.nextDouble(-0.09, 0.09).toFloat()).coerceIn(0f, 1f),
                toneHz = tunedToneHz,
                resonance = tunedResonance,
                filterEnvSemi = tunedFilterEnv,
                sidNonlinearFilter = if (base.sid6581 && style == RegisterChipStyle.INDUSTRIAL_EBM) true else base.sidNonlinearFilter,
                arpSemitones = styleArp,
                ringModRatio = if ((base.sid6581 || base.sid8580) && waveform == ChipWaveform.SID_RING_MOD) {
                    base.ringModRatio * random.nextDouble(0.94, 1.07).toFloat()
                } else base.ringModRatio,
                articulation = when {
                    (style == RegisterChipStyle.BOOM_BAP || style == RegisterChipStyle.ELECTRO_FUNK) &&
                        base.voice == DrumVoice.CYMBAL -> VoiceArticulation.RIDE
                    base.voice == DrumVoice.CLOSED_HAT ->
                        if (voice.name.contains("Pedal", ignoreCase = true)) VoiceArticulation.PEDAL else VoiceArticulation.STANDARD
                    else -> base.articulation
                },
                attackMs = base.attackMs * random.nextDouble(0.77, 1.24).toFloat(),
                level = base.level * random.nextDouble(0.89, 1.06).toFloat(),
                seed = random.nextInt()
            ).validated()
            pad.copy(name = voice.name, chipPatch = patch)
        }
    }

    private fun stylePokey(
        style: RegisterChipStyle, pad: KitPad, base: ChipDrumPatch, voice: Voice,
        rootNote: Int, scale: MusicalScale, random: Random
    ): KitPad {
        val index = pad.padIndex
        val arcade = style == RegisterChipStyle.ARCADE
        val industrial = style == RegisterChipStyle.INDUSTRIAL_EBM
        val electro = style == RegisterChipStyle.ELECTRO_SYNTH
        val phonk = style == RegisterChipStyle.PHONK
        val brazilPhonk = style == RegisterChipStyle.BRAZIL_PHONK
        val trap = style == RegisterChipStyle.TRAP
        val dancehall = style == RegisterChipStyle.DANCEHALL
        val boomBap = style == RegisterChipStyle.BOOM_BAP
        val xor = (arcade && (index == 8 || index == 9)) || (industrial && (index == 11 || index == 14))
        val waveform = when (voice.sound) {
            Sound.BODY, Sound.PULSE, Sound.SQUARE, Sound.BELL -> ChipWaveform.PULSE_50
            Sound.NOISE -> ChipWaveform.LFSR_15BIT
            Sound.METAL -> ChipWaveform.LFSR_7BIT
            Sound.LAYER -> ChipWaveform.HYBRID_TRI_LFSR
            Sound.DIGITAL -> if (phonk || brazilPhonk || trap || industrial) ChipWaveform.HYBRID_TRI_LFSR else ChipWaveform.LFSR_15BIT
        }
        val tuning = voice.semitones + when {
            base.voice == DrumVoice.KICK && (phonk || brazilPhonk || trap || industrial) -> -5
            base.voice == DrumVoice.KICK && !arcade -> -3
            else -> 0
        }
        val degree = Math.floorMod(tuning, 12)
        val scaleNote = scale.intervals.minByOrNull { abs(it - degree) } ?: degree
        val midi = (rootNote + tuning - degree + scaleNote).coerceIn(21, 108)
        val detune = if (base.voice == DrumVoice.KICK || xor) 0.0 else random.nextDouble(-0.25, 0.25)
        val punch = when {
            arcade -> .46f
            industrial && index in 0..3 -> .54f
            (brazilPhonk || trap) && index in 0..3 -> .52f
            electro && index in 0..2 -> .30f
            phonk && index in 0..3 -> .50f
            dancehall && (index == 2 || index == 7 || index == 9) -> .35f
            boomBap -> -.16f
            else -> .16f
        }
        val articulation = when {
            index == 5 && (dancehall || boomBap || brazilPhonk) -> VoiceArticulation.PEDAL
            index == 7 && (dancehall || boomBap) -> VoiceArticulation.SIDESTICK
            index == 9 && (dancehall || brazilPhonk) -> VoiceArticulation.SLAP
            index == 10 && (phonk || brazilPhonk) -> VoiceArticulation.RIDE
            index == 13 && dancehall -> VoiceArticulation.FORWARD
            index == 13 && boomBap -> VoiceArticulation.BACKWARD
            index == 15 && boomBap -> VoiceArticulation.RIDE
            else -> VoiceArticulation.STANDARD
        }
        val duration = voice.decay * random.nextDouble(.86, 1.16).toFloat()
        val noiseColor = if (boomBap) .82f else 1f
        val patch = base.copy(
            baseHz = (440.0 * StrictMath.pow(2.0, (midi - 69 + detune) / 12)).toFloat(),
            waveform = waveform,
            decayMs = duration,
            pitchSweepSemi = voice.sweep * random.nextDouble(.86, 1.16).toFloat(),
            pitchDecayMs = (duration * when {
                xor -> .86f
                phonk && index == 0 -> .53f
                else -> .26f
            }).coerceIn(3f, 260f),
            lfsrRateHz = voice.noiseHz * noiseColor * random.nextDouble(.86, 1.14).toFloat(),
            noiseMix = (voice.mix + random.nextDouble(-.07, .07).toFloat()).coerceIn(0f, 1f),
            lfsr7Bit = waveform == ChipWaveform.LFSR_7BIT,
            articulation = articulation,
            transientPunch = punch + random.nextDouble(-.08, .08).toFloat(),
            attackMs = (if (boomBap) .75f else .24f) * random.nextDouble(.85, 1.15).toFloat(),
            level = base.level * random.nextDouble(.92, 1.05).toFloat(),
            arpSemitones = if (arcade && index == 10) intArrayOf(0, 7, 12) else base.arpSemitones,
            seed = random.nextInt(),
            pokeyXor = xor
        ).validated()
        return pad.copy(name = voice.name, chipPatch = patch)
    }

    private fun waveform(sound: Sound, base: ChipDrumPatch, random: Random): ChipWaveform = when (sound) {
        Sound.BODY -> if (base.megaDrivePsg) ChipWaveform.PULSE_50 else ChipWaveform.TRIANGLE_4BIT
        Sound.PULSE -> when {
            base.megaDrivePsg -> ChipWaveform.PULSE_50
            base.sid6581 && base.voice == DrumVoice.RIMSHOT -> ChipWaveform.PULSE_12_5
            random.nextBoolean() -> ChipWaveform.PULSE_12_5
            else -> ChipWaveform.PULSE_25
        }
        Sound.SQUARE -> ChipWaveform.PULSE_50
        Sound.BELL -> if (base.sid6581 || base.sid8580) ChipWaveform.SID_RING_MOD else ChipWaveform.PULSE_50
        Sound.NOISE -> ChipWaveform.LFSR_15BIT
        Sound.METAL -> if (base.sid6581) ChipWaveform.LFSR_15BIT else ChipWaveform.LFSR_7BIT
        Sound.LAYER -> ChipWaveform.HYBRID_TRI_LFSR
        Sound.DIGITAL -> when {
            base.nesProgramVersion != 0 -> ChipWaveform.DPCM_1BIT
            base.dmgApu -> ChipWaveform.TRIANGLE_4BIT
            else -> ChipWaveform.HYBRID_TRI_LFSR
        }
    }
}
