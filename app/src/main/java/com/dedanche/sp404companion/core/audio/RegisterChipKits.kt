package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.random.Random

enum class RegisterChipStyle(val label: String, val shortLabel: String, internal val bpm: Int? = null) {
    ORIGINAL("Original Drum / Percussion", "Original"),
    ARCADE("Arcade 80s Coin & Laser", "Arcade", 135),
    PHONK("Phonk 8-Bit", "Phonk", 132),
    DANCEHALL("90s Dancehall Casio / 8-Bit", "Dancehall", 96),
    BOOM_BAP("Boom Bap", "Boom Bap", 90)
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
        }
        val color = when (style) {
            RegisterChipStyle.ARCADE -> 1.28f
            RegisterChipStyle.PHONK -> 0.84f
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
            val degree = voice.semitones % 12
            val scaleNote = scale.intervals.minByOrNull { abs(it - degree) } ?: degree
            val midi = (rootNote + voice.semitones - degree + scaleNote).coerceIn(21, 108)
            val detune = if (base.voice == DrumVoice.KICK) 0.0 else random.nextDouble(-0.32, 0.32)
            val patch = base.copy(
                baseHz = (440.0 * StrictMath.pow(2.0, (midi - 69 + detune) / 12.0)).toFloat(),
                waveform = waveform,
                decayMs = voice.decay * random.nextDouble(0.83, 1.18).toFloat(),
                pitchSweepSemi = voice.sweep * random.nextDouble(0.81, 1.19).toFloat(),
                pitchDecayMs = minOf(voice.decay * 0.39f, base.pitchDecayMs) * random.nextDouble(0.80, 1.21).toFloat(),
                lfsrRateHz = voice.noiseHz * random.nextDouble(0.77, 1.24).toFloat(),
                lfsr7Bit = waveform == ChipWaveform.LFSR_7BIT,
                noiseMix = voice.mix + random.nextDouble(-0.09, 0.09).toFloat(),
                toneHz = if (base.sid6581) base.toneHz * color * random.nextDouble(0.92, 1.09).toFloat() else base.toneHz,
                ringModRatio = if (base.sid6581 && waveform == ChipWaveform.SID_RING_MOD) {
                    base.ringModRatio * random.nextDouble(0.94, 1.07).toFloat()
                } else base.ringModRatio,
                articulation = when {
                    style == RegisterChipStyle.BOOM_BAP && base.voice == DrumVoice.CYMBAL -> VoiceArticulation.RIDE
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
        val phonk = style == RegisterChipStyle.PHONK
        val dancehall = style == RegisterChipStyle.DANCEHALL
        val boomBap = style == RegisterChipStyle.BOOM_BAP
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
        val detune = if (base.voice == DrumVoice.KICK || xor) 0.0 else random.nextDouble(-0.25, 0.25)
        val punch = when {
            arcade -> .46f
            phonk && index in 0..3 -> .50f
            dancehall && (index == 2 || index == 7 || index == 9) -> .35f
            boomBap -> -.16f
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
            noiseMix = voice.mix + random.nextDouble(-.07, .07).toFloat(),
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
