package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.random.Random

enum class RegisterChipStyle(val label: String, val shortLabel: String, internal val bpm: Int? = null) {
    ORIGINAL("Original Drum / Percussion", "Original"),
    ARCADE("Arcade 80s Coin & Laser", "Arcade", 135),
    PHONK("Phonk 8-Bit", "Phonk", 132),
    DANCEHALL("90s Dancehall Casio / 8-Bit", "Dancehall", 96),
    BOOM_BAP("Boom Bap", "Boom Bap", 90),
    LOFI_DUST("Lo-Fi Dust", "Lo-Fi Dust", 82),
    LOFI_TAPE("Lo-Fi Tape", "Lo-Fi Tape", 76),
    LOFI_CRUNCH("Lo-Fi Crunch", "Lo-Fi Crunch", 88),
    LOFI_RADIO("Lo-Fi Radio", "Lo-Fi Radio", 80)
}

/** Each row follows the register kits' shared 16-pad drum and percussion layout. */
internal object RegisterChipKits {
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

    private val lofiDust = listOf(
        Voice("Dusty Sub Kick", Sound.BODY, 0, 182f, 8f, 5_400f, 0.28f),
        Voice("Dusty Break Kick", Sound.LAYER, 0, 143f, 12f, 6_200f, 0.38f),
        Voice("Vinyl Break Snare", Sound.LAYER, 12, 138f, 4f, 10_800f, 0.72f),
        Voice("Dust Clap", Sound.NOISE, 0, 104f, noiseHz = 9_600f),
        Voice("Dust Closed Hat", Sound.METAL, 0, 42f, noiseHz = 7_800f),
        Voice("Dust Pedal Hat", Sound.NOISE, 0, 61f, noiseHz = 6_800f),
        Voice("Roomy Dust Hat", Sound.NOISE, 0, 168f, noiseHz = 10_200f),
        Voice("Break Stick", Sound.PULSE, 31, 47f, 2f, 6_500f),
        Voice("Warm Floor Tom", Sound.BODY, 8, 166f, 7f, 5_000f, 0.24f),
        Voice("Warm Rack Tom", Sound.BODY, 17, 108f, 6f, 5_800f, 0.22f),
        Voice("Muted Woodblock", Sound.PULSE, 34, 52f, 1f, 6_200f),
        Voice("Dusty Bell", Sound.BELL, 28, 132f, -1f, 7_600f),
        Voice("Ghost Break Snare", Sound.DIGITAL, 9, 59f, 0f, 7_100f, 0.52f),
        Voice("Brush Dust Shaker", Sound.NOISE, 0, 116f, noiseHz = 8_400f),
        Voice("Soft Vinyl Clave", Sound.PULSE, 38, 41f, 1f, 5_800f),
        Voice("Dusty Ride Tail", Sound.NOISE, 0, 228f, noiseHz = 11_200f)
    )

    private val lofiTape = listOf(
        Voice("Tape Wow Kick", Sound.BODY, -2, 205f, 10f, 4_800f, 0.32f),
        Voice("Tape Saturated Kick", Sound.LAYER, 1, 154f, 15f, 5_600f, 0.44f),
        Voice("Soft Tape Snare", Sound.LAYER, 10, 151f, 3f, 9_200f, 0.66f),
        Voice("Tape Clap", Sound.NOISE, 0, 112f, noiseHz = 8_600f),
        Voice("Flutter Closed Hat", Sound.METAL, 0, 48f, noiseHz = 7_200f),
        Voice("Tape Pedal Hat", Sound.NOISE, 0, 69f, noiseHz = 6_400f),
        Voice("Soft Open Hat", Sound.NOISE, 0, 190f, noiseHz = 9_800f),
        Voice("Tape Rim Knock", Sound.PULSE, 29, 53f, 3f, 5_200f),
        Voice("Worn Floor Tom", Sound.BODY, 6, 178f, 8f, 4_600f, 0.24f),
        Voice("Worn Rack Tom", Sound.BODY, 15, 119f, 7f, 5_400f, 0.22f),
        Voice("Tape Woodblock", Sound.PULSE, 32, 58f, 2f, 6_000f),
        Voice("Warbled Tape Bell", Sound.BELL, 25, 148f, -2f, 7_000f),
        Voice("Tape Ghost Snare", Sound.DIGITAL, 8, 66f, 1f, 6_600f, 0.48f),
        Voice("Tape Hiss Shaker", Sound.NOISE, 0, 128f, noiseHz = 7_800f),
        Voice("Soft Tape Clave", Sound.PULSE, 36, 46f, 2f, 5_400f),
        Voice("Worn Tape Cymbal", Sound.NOISE, 0, 246f, noiseHz = 10_400f)
    )

    private val lofiCrunch = listOf(
        Voice("Crunch Bit Kick", Sound.PULSE, -1, 138f, 27f, 8_400f),
        Voice("Clipped Layer Kick", Sound.LAYER, 2, 103f, 22f, 10_200f, 0.34f),
        Voice("Crushed Digital Snare", Sound.DIGITAL, 13, 118f, 7f, 14_800f, 0.76f),
        Voice("Crushed Clap", Sound.NOISE, 0, 82f, noiseHz = 18_600f),
        Voice("Bit Hat", Sound.METAL, 0, 31f, noiseHz = 21_600f),
        Voice("Crushed Pedal Hat", Sound.METAL, 0, 46f, noiseHz = 12_800f),
        Voice("Grit Open Hat", Sound.NOISE, 0, 134f, noiseHz = 19_400f),
        Voice("Digital Rim Snap", Sound.PULSE, 35, 38f, 9f, 12_400f),
        Voice("Crushed Floor Tom", Sound.BODY, 7, 136f, 15f, 7_600f),
        Voice("Crushed Rack Tom", Sound.PULSE, 18, 83f, 12f, 9_800f),
        Voice("Bit Wood Click", Sound.DIGITAL, 37, 39f, 5f, 11_600f),
        Voice("Crunch Bell", Sound.BELL, 31, 102f, 3f, 13_200f),
        Voice("Low-Bit Ghost Snare", Sound.LAYER, 9, 43f, 8f, 12_000f, 0.62f),
        Voice("Crushed Shaker", Sound.METAL, 0, 77f, noiseHz = 16_200f),
        Voice("Bit Clave", Sound.PULSE, 42, 34f, 4f, 10_800f),
        Voice("Crunch Cymbal", Sound.NOISE, 0, 197f, noiseHz = 22_800f)
    )

    private val lofiRadio = listOf(
        Voice("AM Radio Kick", Sound.BODY, 4, 126f, 18f, 3_900f, 0.22f),
        Voice("Band-Limited Kick", Sound.SQUARE, 7, 91f, 16f, 4_800f),
        Voice("Narrowband Radio Snare", Sound.LAYER, 16, 104f, 5f, 7_200f, 0.70f),
        Voice("Radio Clap Burst", Sound.NOISE, 0, 78f, noiseHz = 6_900f),
        Voice("AM Closed Hat", Sound.NOISE, 0, 30f, noiseHz = 5_800f),
        Voice("Radio Pedal Hat", Sound.METAL, 0, 49f, noiseHz = 4_600f),
        Voice("Band-Limited Open Hat", Sound.NOISE, 0, 119f, noiseHz = 7_900f),
        Voice("Radio Rim Click", Sound.PULSE, 33, 35f, 4f, 4_300f),
        Voice("Boxy Floor Tom", Sound.BODY, 11, 124f, 9f, 3_600f, 0.18f),
        Voice("Boxy Rack Tom", Sound.PULSE, 20, 77f, 8f, 4_100f),
        Voice("Radio Wood Tick", Sound.PULSE, 36, 42f, 3f, 4_700f),
        Voice("Narrowband Bell", Sound.BELL, 30, 99f, 1f, 5_600f),
        Voice("Radio Ghost Snare", Sound.DIGITAL, 12, 42f, 4f, 5_200f, 0.58f),
        Voice("AM Noise Shaker", Sound.NOISE, 0, 89f, noiseHz = 5_900f),
        Voice("Radio Clave", Sound.PULSE, 41, 31f, 2f, 4_400f),
        Voice("Filtered Radio Crash", Sound.NOISE, 0, 162f, noiseHz = 8_200f)
    )

    fun applyStyle(
        genre: ChipDrumGenre, rootNote: Int, scale: MusicalScale, pads: List<KitPad>, random: Random
    ): List<KitPad> {
        val style = requireNotNull(genre.registerStyle)
        val voices = when (style) {
            RegisterChipStyle.ORIGINAL -> return pads
            RegisterChipStyle.ARCADE -> arcade
            RegisterChipStyle.PHONK -> phonk
            RegisterChipStyle.DANCEHALL -> dancehall
            RegisterChipStyle.BOOM_BAP -> boomBap
            RegisterChipStyle.LOFI_DUST -> lofiDust
            RegisterChipStyle.LOFI_TAPE -> lofiTape
            RegisterChipStyle.LOFI_CRUNCH -> lofiCrunch
            RegisterChipStyle.LOFI_RADIO -> lofiRadio
        }
        val color = when (style) {
            RegisterChipStyle.ARCADE -> 1.28f
            RegisterChipStyle.PHONK -> 0.84f
            RegisterChipStyle.BOOM_BAP -> 0.67f
            RegisterChipStyle.LOFI_DUST -> 0.62f
            RegisterChipStyle.LOFI_TAPE -> 0.74f
            RegisterChipStyle.LOFI_CRUNCH -> 0.92f
            RegisterChipStyle.LOFI_RADIO -> 0.48f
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
            val detuneRange = if (style == RegisterChipStyle.LOFI_TAPE) 0.72 else 0.32
            val detune = if (base.voice == DrumVoice.KICK) 0.0 else random.nextDouble(-detuneRange, detuneRange)
            val noiseColor = when (style) {
                RegisterChipStyle.LOFI_DUST -> 0.78f
                RegisterChipStyle.LOFI_TAPE -> 0.88f
                RegisterChipStyle.LOFI_CRUNCH -> 1.16f
                RegisterChipStyle.LOFI_RADIO -> 0.64f
                else -> 1f
            }
            val loFiTone = when (style) {
                RegisterChipStyle.LOFI_DUST -> minOf(base.toneHz, 6800f)
                RegisterChipStyle.LOFI_TAPE -> minOf(base.toneHz, 8200f)
                RegisterChipStyle.LOFI_CRUNCH -> minOf(base.toneHz, 11200f)
                RegisterChipStyle.LOFI_RADIO -> minOf(base.toneHz, 3900f)
                else -> if (base.sid6581) base.toneHz * color * random.nextDouble(0.92, 1.09).toFloat() else base.toneHz
            }
            val patch = base.copy(
                baseHz = (440.0 * StrictMath.pow(2.0, (midi - 69 + detune) / 12.0)).toFloat(),
                waveform = waveform,
                decayMs = voice.decay * random.nextDouble(0.83, 1.18).toFloat(),
                pitchSweepSemi = voice.sweep * random.nextDouble(0.81, 1.19).toFloat(),
                pitchDecayMs = minOf(voice.decay * 0.39f, base.pitchDecayMs) * random.nextDouble(0.80, 1.21).toFloat(),
                lfsrRateHz = voice.noiseHz * noiseColor * random.nextDouble(0.77, 1.24).toFloat(),
                lfsr7Bit = waveform == ChipWaveform.LFSR_7BIT,
                noiseMix = (voice.mix + random.nextDouble(-0.09, 0.09).toFloat()).coerceIn(0f, 1f),
                toneHz = loFiTone,
                ringModRatio = if (base.sid6581 && waveform == ChipWaveform.SID_RING_MOD) {
                    base.ringModRatio * random.nextDouble(0.94, 1.07).toFloat()
                } else base.ringModRatio,
                articulation = when {
                    style == RegisterChipStyle.BOOM_BAP && base.voice == DrumVoice.CYMBAL -> VoiceArticulation.RIDE
                    base.voice == DrumVoice.CLOSED_HAT ->
                        if (voice.name.contains("Pedal", ignoreCase = true)) VoiceArticulation.PEDAL else VoiceArticulation.STANDARD
                    else -> base.articulation
                },
                attackMs = base.attackMs *
                    (if (style == RegisterChipStyle.LOFI_CRUNCH) 0.76f else if (style == RegisterChipStyle.LOFI_RADIO) 1.24f else 1f) *
                    random.nextDouble(0.77, 1.24).toFloat(),
                bitDepth = when (style) {
                    RegisterChipStyle.LOFI_DUST -> minOf(base.bitDepth, 5)
                    RegisterChipStyle.LOFI_TAPE -> minOf(base.bitDepth, 6)
                    RegisterChipStyle.LOFI_CRUNCH -> 3
                    RegisterChipStyle.LOFI_RADIO -> 4
                    else -> base.bitDepth
                },
                drive = when (style) {
                    RegisterChipStyle.LOFI_DUST -> maxOf(base.drive, 0.18f)
                    RegisterChipStyle.LOFI_TAPE -> maxOf(base.drive, 0.24f)
                    RegisterChipStyle.LOFI_CRUNCH -> maxOf(base.drive, 0.62f)
                    RegisterChipStyle.LOFI_RADIO -> maxOf(base.drive, 0.20f)
                    else -> base.drive
                },
                driveCharacter = when (style) {
                    RegisterChipStyle.LOFI_DUST, RegisterChipStyle.LOFI_TAPE -> DriveCharacter.TAPE_WARMTH
                    RegisterChipStyle.LOFI_CRUNCH -> DriveCharacter.WAVEFOLD
                    RegisterChipStyle.LOFI_RADIO -> DriveCharacter.CLEAN
                    else -> base.driveCharacter
                },
                transientPunch = when (style) {
                    RegisterChipStyle.LOFI_DUST, RegisterChipStyle.LOFI_RADIO -> -0.16f
                    RegisterChipStyle.LOFI_TAPE -> -0.08f
                    RegisterChipStyle.LOFI_CRUNCH -> 0.28f
                    else -> base.transientPunch
                },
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
        val phonk = style == RegisterChipStyle.PHONK
        val dancehall = style == RegisterChipStyle.DANCEHALL
        val boomBap = style == RegisterChipStyle.BOOM_BAP
        val lofiDust = style == RegisterChipStyle.LOFI_DUST
        val lofiTape = style == RegisterChipStyle.LOFI_TAPE
        val lofiCrunch = style == RegisterChipStyle.LOFI_CRUNCH
        val lofiRadio = style == RegisterChipStyle.LOFI_RADIO
        val xor = arcade && (index == 8 || index == 9)
        val waveform = when (voice.sound) {
            Sound.BODY, Sound.PULSE, Sound.SQUARE, Sound.BELL -> ChipWaveform.PULSE_50
            Sound.NOISE -> ChipWaveform.LFSR_15BIT
            Sound.METAL -> ChipWaveform.LFSR_7BIT
            Sound.LAYER -> ChipWaveform.HYBRID_TRI_LFSR
            Sound.DIGITAL -> if (phonk) ChipWaveform.HYBRID_TRI_LFSR else ChipWaveform.LFSR_15BIT
        }
        val tuning = voice.semitones + when {
            base.voice == DrumVoice.KICK && phonk -> -5
            base.voice == DrumVoice.KICK && !arcade -> -3
            else -> 0
        }
        val degree = Math.floorMod(tuning, 12)
        val scaleNote = scale.intervals.minByOrNull { abs(it - degree) } ?: degree
        val midi = (rootNote + tuning - degree + scaleNote).coerceIn(21, 108)
        val detuneRange = if (lofiTape) 0.65 else 0.25
        val detune = if (base.voice == DrumVoice.KICK || xor) 0.0 else random.nextDouble(-detuneRange, detuneRange)
        val punch = when {
            arcade -> .46f
            phonk && index in 0..3 -> .50f
            dancehall && (index == 2 || index == 7 || index == 9) -> .35f
            boomBap -> -.16f
            lofiDust || lofiRadio -> -.16f
            lofiTape -> -.08f
            lofiCrunch -> .28f
            else -> .16f
        }
        val articulation = when {
            index == 5 && (dancehall || boomBap) -> VoiceArticulation.PEDAL
            index == 7 && (dancehall || boomBap) -> VoiceArticulation.SIDESTICK
            index == 9 && dancehall -> VoiceArticulation.SLAP
            index == 10 && phonk -> VoiceArticulation.RIDE
            index == 13 && dancehall -> VoiceArticulation.FORWARD
            index == 13 && boomBap -> VoiceArticulation.BACKWARD
            index == 15 && boomBap -> VoiceArticulation.RIDE
            else -> VoiceArticulation.STANDARD
        }
        val duration = voice.decay *
            (when {
                lofiDust -> .92f
                lofiTape -> 1.12f
                lofiCrunch -> .78f
                lofiRadio -> 1.06f
                else -> 1f
            }) * random.nextDouble(.86, 1.16).toFloat()
        val noiseColor = when {
            boomBap -> .82f
            lofiDust -> .78f
            lofiTape -> .88f
            lofiCrunch -> 1.16f
            lofiRadio -> .64f
            else -> 1f
        }
        val toneHz = when {
            lofiDust -> minOf(base.toneHz, 6800f)
            lofiTape -> minOf(base.toneHz, 8200f)
            lofiCrunch -> minOf(base.toneHz, 11200f)
            lofiRadio -> minOf(base.toneHz, 3900f)
            else -> base.toneHz
        }
        val styleAttack = when {
            lofiCrunch -> .76f
            lofiRadio -> 1.24f
            else -> 1f
        }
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
            toneHz = toneHz,
            lfsr7Bit = waveform == ChipWaveform.LFSR_7BIT,
            articulation = articulation,
            transientPunch = punch + random.nextDouble(-.08, .08).toFloat(),
            attackMs = (if (boomBap) .75f else .24f) * styleAttack * random.nextDouble(.85, 1.15).toFloat(),
            bitDepth = when {
                lofiDust -> minOf(base.bitDepth, 5)
                lofiTape -> minOf(base.bitDepth, 6)
                lofiCrunch -> 3
                lofiRadio -> 4
                else -> base.bitDepth
            },
            drive = when {
                lofiDust -> maxOf(base.drive, .18f)
                lofiTape -> maxOf(base.drive, .24f)
                lofiCrunch -> maxOf(base.drive, .62f)
                lofiRadio -> maxOf(base.drive, .20f)
                else -> base.drive
            },
            driveCharacter = when {
                lofiDust || lofiTape -> DriveCharacter.TAPE_WARMTH
                lofiCrunch -> DriveCharacter.WAVEFOLD
                lofiRadio -> DriveCharacter.CLEAN
                else -> base.driveCharacter
            },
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
        Sound.BELL -> if (base.sid6581) ChipWaveform.SID_RING_MOD else ChipWaveform.PULSE_50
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
