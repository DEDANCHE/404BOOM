package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/** Sixteen original percussion and effect programs for a single NTSC POKEY. */
object AtariPokeyKit {
    const val VERSION = 1
    private const val SOURCE_RATE = 192_000
    private val square = ChipWaveform.PULSE_50
    private val short = ChipWaveform.LFSR_7BIT
    private val long = ChipWaveform.LFSR_15BIT
    private val layer = ChipWaveform.HYBRID_TRI_LFSR
    private val dualToneVoices = setOf(DrumVoice.KICK, DrumVoice.TOM, DrumVoice.COWBELL)

    private data class Voice(
        val name: String,
        val role: DrumVoice,
        val wave: ChipWaveform,
        val tune: Int,
        val decay: Float,
        val sweep: Float = 0f,
        val sweepMs: Float = 24f,
        val clock: Float = 13_000f,
        val noiseMix: Float = .52f,
        val articulation: VoiceArticulation = VoiceArticulation.STANDARD
    )

    private val voices = listOf(
        Voice("POKEY 16-Bit Kick", DrumVoice.KICK, square, -5, 144f, 27f, 38f),
        Voice("POKEY Noise Kick", DrumVoice.KICK, layer, -2, 124f, 21f, 30f, 9_700f, .24f),
        Voice("POKEY Poly Snare", DrumVoice.SNARE, layer, 20, 119f, 7f, 18f, 13_600f, .76f),
        Voice("POKEY Gate Clap", DrumVoice.CLAP, long, 0, 142f, clock = 18_400f),
        Voice("POKEY Tight Hat", DrumVoice.CLOSED_HAT, long, 0, 39f, clock = 30_200f),
        Voice("POKEY Poly4 Hat", DrumVoice.CLOSED_HAT, short, 0, 59f, clock = 25_700f),
        Voice("POKEY Open Hat", DrumVoice.OPEN_HAT, long, 0, 235f, clock = 27_500f),
        Voice("POKEY Rim Pop", DrumVoice.RIMSHOT, layer, 38, 43f, 5f, 11f, 14_800f, .25f),
        Voice("POKEY Deep Tom", DrumVoice.TOM, square, 18, 192f, 12f, 50f),
        Voice("POKEY High Tom", DrumVoice.TOM, square, 25, 117f, 7f, 29f),
        Voice("POKEY Poly4 Block", DrumVoice.PERC, short, 33, 72f, clock = 5_200f),
        Voice("POKEY Twin Bell", DrumVoice.COWBELL, square, 37, 174f),
        Voice("POKEY Poly5 Ghost", DrumVoice.SNARE, long, 0, 63f, clock = 8_100f),
        Voice("POKEY Poly9 Shaker", DrumVoice.SHAKER, long, 0, 106f, clock = 14_300f),
        Voice("POKEY XOR Laser", DrumVoice.PERC, square, 34, 146f, 24f, 108f,
            articulation = VoiceArticulation.SLAP),
        Voice("POKEY Long Crash", DrumVoice.CYMBAL, long, 0, 320f, clock = 32_500f)
    )

    fun supports(wave: ChipWaveform): Boolean = wave == square || wave == short || wave == long || wave == layer

    private val noisePeriods = ((4..259).toList() + (1..256).flatMap {
        listOf(it * AtariPokey.AUDIO_DIVIDER, it * AtariPokey.SLOW_DIVIDER)
    }).distinct()
        .filter { rate(it) in 300f..48_000f }
        .sortedDescending()
    // Sample complete polynomial cycles. A shared factor can turn a noise patch into DC.
    private val poly4Periods = noisePeriods.filter { it % 3 != 0 && it % 5 != 0 }
    private val gatedPoly4Periods = poly4Periods.filter { it % 31 != 0 }
    private val poly5Periods = noisePeriods.filter { it % 31 != 0 }
    private val poly9Periods = noisePeriods.filter { it % 7 != 0 && it % 73 != 0 }

    private fun rate(period: Int): Float = AtariPokey.CLOCK_HZ.toFloat() / period
    private fun periods(patch: ChipDrumPatch): List<Int> = when {
        patch.waveform == short -> if (pedalHat(patch) || patch.voice == DrumVoice.CLAP) gatedPoly4Periods else poly4Periods
        poly9(patch) -> poly9Periods
        clockMode(patch) == AtariPokey.GATED_NOISE || patch.voice == DrumVoice.CLAP -> poly5Periods
        else -> noisePeriods
    }

    private fun noiseIndex(periods: List<Int>, hz: Float): Int = periods.indices.minBy { abs(rate(periods[it]) - hz) }
    fun noiseClockHz(patch: ChipDrumPatch): Float {
        val periods = periods(patch)
        return rate(periods[noiseIndex(periods, patch.lfsrRateHz)])
    }

    fun stepNoiseClock(patch: ChipDrumPatch, steps: Int): Float {
        val periods = periods(patch)
        val hz = patch.lfsrRateHz
        val current = noiseIndex(periods, hz)
        if (steps == 0) return rate(periods[current])
        val musical = noiseIndex(periods, hz * 2f.pow(steps / 12f))
        val next = if (musical == current) current + steps.compareTo(0) else musical
        return rate(periods[next.coerceIn(periods.indices)])
    }

    private fun clockMode(patch: ChipDrumPatch): Int = when {
        patch.waveform == short -> if (pedalHat(patch)) AtariPokey.SHORT_NOISE and 0x7f else AtariPokey.SHORT_NOISE
        patch.waveform == long && pedalHat(patch) -> AtariPokey.GATED_NOISE
        patch.voice == DrumVoice.SNARE && patch.waveform == long -> AtariPokey.GATED_NOISE
        else -> AtariPokey.LONG_NOISE
    }

    private fun pedalHat(patch: ChipDrumPatch): Boolean =
        patch.voice == DrumVoice.CLOSED_HAT && patch.articulation == VoiceArticulation.PEDAL

    private fun poly9(patch: ChipDrumPatch): Boolean = patch.waveform == long && patch.voice == DrumVoice.SHAKER
    private fun xor(patch: ChipDrumPatch): Boolean =
        patch.waveform == square && (patch.pokeyXor ||
            patch.voice == DrumVoice.PERC && patch.articulation == VoiceArticulation.SLAP)

    private fun dualTone(patch: ChipDrumPatch): Boolean = patch.waveform == square && !xor(patch) &&
        patch.articulation != VoiceArticulation.MUTED && (patch.voice in dualToneVoices ||
            patch.voice == DrumVoice.RIMSHOT && patch.articulation == VoiceArticulation.SIDESTICK ||
            patch.voice == DrumVoice.PERC && patch.articulation == VoiceArticulation.RIDE)

    private const val LASER_CARRIER_HZ = 28_000.0
    private val laserClock = AtariPokey.fastDivisor(LASER_CARRIER_HZ, linked = false)
    private val laserCarrier = AtariPokey.CLOCK_HZ / (laserClock + 4.0)
    private fun laserBeatHz(divisor: Int): Double =
        abs(AtariPokey.CLOCK_HZ / (divisor + 4.0) - laserCarrier)

    private fun laserDivisor(hz: Double): Int {
        val target = hz.coerceAtMost(12_000.0)
        fun nearest(carrierHz: Double, range: IntRange): Int {
            val ideal = AtariPokey.CLOCK_HZ / carrierHz - 4.0
            val lower = ideal.toInt().coerceIn(range)
            val upper = (lower + 1).coerceAtMost(range.last)
            return if (abs(laserBeatHz(lower) - target) <= abs(laserBeatHz(upper) - target)) lower else upper
        }
        val above = nearest(laserCarrier + target, 0 until laserClock)
        val below = nearest(laserCarrier - target, (laserClock + 1)..255)
        return if (abs(laserBeatHz(above) - target) <= abs(laserBeatHz(below) - target)) above else below
    }

    fun toneHz(patch: ChipDrumPatch): Float = if (xor(patch)) {
        laserBeatHz(laserDivisor(patch.baseHz.toDouble())).toFloat()
    } else AtariPokey.toneHz(patch.baseHz)

    fun waveformTag(patch: ChipDrumPatch): String = when {
        xor(patch) -> "XOR"
        dualTone(patch) -> "2SQ16"
        patch.waveform == square -> "SQ16"
        patch.waveform == layer -> "SQ+N17"
        patch.waveform == short -> if (pedalHat(patch)) "P5+4" else "P4"
        poly9(patch) -> "P9"
        clockMode(patch) == AtariPokey.GATED_NOISE -> "P5+17"
        else -> "P17"
    }

    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> = voices.mapIndexed { index, spec ->
        val degree = Math.floorMod(spec.tune, 12)
        val note = (rootNote + spec.tune - degree + (scale.intervals.minByOrNull { abs(it - degree) } ?: degree))
            .coerceIn(21, 108)
        val patch = ChipDrumPatch(
            voice = spec.role,
            baseHz = (440.0 * 2.0.pow((note - 69) / 12.0)).toFloat(),
            decayMs = spec.decay * (.92f + random.nextFloat() * .16f),
            waveform = spec.wave,
            pitchSweepSemi = spec.sweep,
            pitchDecayMs = spec.sweepMs,
            lfsrRateHz = spec.clock * (.95f + random.nextFloat() * .10f),
            noiseMix = spec.noiseMix,
            articulation = spec.articulation,
            drive = 0f,
            transientPunch = when (spec.role) {
                DrumVoice.KICK, DrumVoice.RIMSHOT -> .34f
                DrumVoice.SNARE, DrumVoice.TOM -> .22f
                else -> .10f
            },
            level = .87f,
            seed = random.nextInt(),
            pokeyProgramVersion = VERSION
        ).validated()
        KitPad(index, spec.name, ShortArray(0), muteGroup = if (index in 4..6) ChokeGroups.HATS else 0, chipPatch = patch)
    }

    private data class Write(val cycle: Int, val register: Int, val value: Int)

    private fun cycles(ms: Double): Int = (ms * AtariPokey.CLOCK_HZ / 1000).roundToInt()

    private fun program(p: ChipDrumPatch, velocity: Int): List<Write> {
        val events = ArrayList<Write>()
        val duration = p.decayMs.toDouble()
        val withTone = !p.waveform.isNoiseOnly
        val withNoise = p.waveform != square
        val combined = p.waveform == layer
        val voiceLevel = (velocity.coerceIn(1, 127) * 15f / 127f).roundToInt().coerceAtLeast(1)
        val periods = periods(p)
        val noisePeriod = periods[noiseIndex(periods, p.lfsrRateHz)]
        val fastNoise = noisePeriod <= 259
        val slowNoise = withNoise && !fastNoise && noisePeriod % AtariPokey.AUDIO_DIVIDER != 0
        val useXor = xor(p)
        val dualTone = dualTone(p)
        val noiseLevel = if (combined) (voiceLevel * p.noiseMix).roundToInt() else voiceLevel
        val toneLevel = if (combined) voiceLevel - noiseLevel else voiceLevel

        fun at(ms: Double, register: Int, value: Int) { events += Write(cycles(ms), register, value) }
        fun volume(channel: Int, mode: Int, ms: Double, level: Int) = at(ms, channel * 2 + 1, mode or level)
        fun fade(channel: Int, mode: Int, start: Double, length: Double, level: Int, curve: Double = 1.0) {
            if (level <= 0) return
            for (step in 0..level) {
                val progress = step.toDouble() / level
                volume(channel, mode, start + length * progress.pow(curve), level - step)
            }
        }
        fun sweep(
            lowChannel: Int, ratio: Double, span: Double, semitones: Double,
            xorClock: Boolean = false, notes: IntArray? = null, spacing: Double = 0.0,
            audibleMs: Double = duration
        ) {
            val steps = if (semitones == 0.0) 0 else (span / 1.7).roundToInt().coerceIn(4, 48)
            // Both note changes and glide steps write the same AUDF registers.
            val timeline = sortedMapOf<Int, Int?>()
            val endOfSweep = cycles(span)
            for (step in 0..steps) timeline[if (steps == 0) 0 else cycles(span * step / steps)] = null
            val muteCycle = cycles(audibleMs)
            notes?.forEachIndexed { index, note ->
                val cycle = cycles(spacing * index)
                if (cycle < muteCycle) timeline[cycle] = note
            }
            var previous = -1
            var note = 0
            for ((cycle, nextNote) in timeline) {
                if (nextNote != null) note = nextNote
                val remaining = if (endOfSweep <= 0) 0.0 else (1.0 - cycle.toDouble() / endOfSweep).coerceAtLeast(0.0)
                val pitch = note + semitones * remaining * remaining
                val hz = p.baseHz * ratio * 2.0.pow(pitch / 12)
                val word = if (xorClock) laserDivisor(hz)
                    else AtariPokey.fastDivisor(2 * hz.coerceAtMost(18_000.0), linked = true)
                if (word == previous) continue
                if (previous == -1 || (word and 255) != (previous and 255)) {
                    events += Write(cycle, lowChannel * 2, word and 255)
                }
                if (!xorClock && (word ushr 8) != (previous ushr 8)) {
                    events += Write(cycle, (lowChannel + 1) * 2, word ushr 8)
                }
                previous = word
            }
        }

        // Most tones use channel 2 in 16-bit mode. The laser uses two fast counters
        // to expose their audible difference frequency through channel 1's XOR.
        val clocks = if (useXor) AtariPokey.FAST_1 or AtariPokey.FAST_3 or AtariPokey.FILTER_13 else
            (if (withTone) AtariPokey.FAST_1 or AtariPokey.LINK_12 else 0) or
                (if (dualTone) AtariPokey.FAST_3 or AtariPokey.LINK_34
                    else if (withNoise && fastNoise) AtariPokey.FAST_3 else 0) or
                (if (slowNoise) AtariPokey.SLOW_CLOCK else 0) or
                (if (poly9(p)) AtariPokey.POLY9 else 0)
        at(0.0, AtariPokey.AUDCTL, clocks)

        if (withTone) {
            if (useXor) at(0.0, 4, laserClock)
            val body = when {
                p.articulation == VoiceArticulation.MUTED -> duration * .60
                p.articulation == VoiceArticulation.SIDESTICK -> duration * .62
                combined && p.voice == DrumVoice.SNARE -> duration * .38
                combined && p.voice == DrumVoice.RIMSHOT -> duration * .66
                else -> duration
            }
            val sweepTime = minOf(body * .82, p.pitchDecayMs.toDouble())
            val hasArp = p.arpSemitones.size > 1
            val notes: IntArray?
            val spacing: Double
            if (hasArp) {
                val tickHz = if (p.tickRateHz > 0f) p.tickRateHz.coerceIn(15f, 240f).toDouble() else 60.0
                spacing = 1000.0 / (tickHz / p.arpTickDiv.coerceIn(1, 4))
                val count = (body / spacing).toInt() + 1
                notes = IntArray(count) { idx -> chipArpOffsetSemis(p, idx * spacing / 1000.0).roundToInt() }
            } else {
                notes = p.arpSemitones
                spacing = 0.0
            }
            sweep(0, 1.0, sweepTime, p.pitchSweepSemi.toDouble(), useXor, notes, spacing, body)
            val bodyCurve = when (p.voice) {
                DrumVoice.KICK -> 1.16
                DrumVoice.TOM -> 1.34
                DrumVoice.COWBELL -> 1.62
                DrumVoice.RIMSHOT -> if (p.articulation == VoiceArticulation.SIDESTICK) 1.06 else 1.38
                else -> 1.45
            }
            var bodyLevel = toneLevel
            if (dualTone) {
                val ratio = when (p.voice) {
                    DrumVoice.KICK -> 2.09
                    DrumVoice.TOM -> if (p.articulation == VoiceArticulation.SLAP) 2.36 else 1.63
                    DrumVoice.RIMSHOT -> 2.71
                    else -> 1.52
                }
                val time = when (p.voice) {
                    DrumVoice.KICK -> minOf(19.0, duration * .22)
                    DrumVoice.TOM -> duration * .32
                    DrumVoice.RIMSHOT -> minOf(10.0, duration * .23)
                    else -> duration * .68
                }
                val mix = when (p.voice) {
                    DrumVoice.KICK -> .16
                    DrumVoice.TOM -> if (p.articulation == VoiceArticulation.SLAP) .39 else .28
                    DrumVoice.RIMSHOT -> .32
                    else -> .53
                }
                val peak = (toneLevel * (mix + p.transientPunch * .12).coerceIn(0.0, .68)).roundToInt()
                    .coerceAtMost(toneLevel - 1)
                // Reserve part of the DAC budget for the overtone at high velocities.
                bodyLevel = minOf(toneLevel, 15 - peak)
                if (peak > 0) {
                    val sweepAmount = when (p.voice) {
                        DrumVoice.KICK -> p.pitchSweepSemi * .84
                        DrumVoice.TOM -> p.pitchSweepSemi * .57
                        else -> p.pitchSweepSemi * .24
                    }
                    val overtoneCurve = if (p.voice == DrumVoice.COWBELL) 1.10 else 1.64
                    // Track the same notes while keeping this partial's own pitch decay.
                    sweep(2, ratio, minOf(sweepTime, time * .75), sweepAmount,
                        notes = notes, spacing = spacing, audibleMs = time)
                    fade(3, AtariPokey.SQUARE, 0.0, time, peak, curve = overtoneCurve)
                }
            }
            fade(if (useXor) 0 else 1, AtariPokey.SQUARE, 0.0, body, bodyLevel,
                curve = bodyCurve + p.transientPunch * .33)
        }
        if (withNoise) {
            val prescaler = if (slowNoise) AtariPokey.SLOW_DIVIDER else AtariPokey.AUDIO_DIVIDER
            fun noiseDivider(period: Int): Int = if (fastNoise) period - 4 else period / prescaler - 1
            fun darkenNoise(stages: List<Pair<Double, Float>>) {
                // Keep AUDCTL fixed so retuning does not disturb the other voices.
                val reachable = periods.filter {
                    if (fastNoise) it <= 259 else it % prescaler == 0 && it / prescaler in 1..256
                }
                var previous = noisePeriod
                for ((position, ratio) in stages) {
                    val period = reachable[noiseIndex(reachable, rate(noisePeriod) * ratio)]
                    if (period <= previous) continue
                    at(duration * position, 4, noiseDivider(period))
                    previous = period
                }
            }
            at(0.0, 4, noiseDivider(noisePeriod))
            val mode = clockMode(p)
            val level = noiseLevel
            when (p.voice) {
                DrumVoice.SNARE -> {
                    if (combined && level >= 4) {
                        // Keep the 4-bit level budget. AUDC4 carries a brighter, short gated wire transient.
                        val wireLevel = (level * (.24 + p.transientPunch * .12)).roundToInt()
                            .coerceIn(1, level - 1)
                        val dividerBase = if (slowNoise) AtariPokey.SLOW_DIVIDER else AtariPokey.AUDIO_DIVIDER
                        val wireTicks = (noisePeriod * .61 / dividerBase).roundToInt().coerceIn(1, 256)
                        // Avoid repeatedly sampling the same phase of the poly5 gate.
                        at(0.0, 6, if (wireTicks % 31 == 0) wireTicks - 2 else wireTicks - 1)
                        val wireDecay = minOf(25.0, duration * .23)
                        fade(2, mode, 0.0, duration, level - wireLevel, curve = 1.10 + p.transientPunch * .36)
                        fade(3, AtariPokey.GATED_NOISE, 0.0, wireDecay, wireLevel, curve = 1.42)
                    } else {
                        fade(2, mode, 0.0, duration, level, curve = 1.12 + p.transientPunch * .36)
                    }
                }
                DrumVoice.CLAP -> {
                    val gated = mode and 0x7f
                    // Keep the attacks grouped even when the tail is lengthened.
                    val spacing = minOf(11.0, duration * .075)
                    fade(2, gated, 0.0, spacing * .72, (level * .72).roundToInt())
                    fade(2, gated, spacing, spacing * .76, (level * .90).roundToInt())
                    fade(2, gated, spacing * 2, spacing * .74, level)
                    val tail = spacing * 2.85
                    fade(2, mode, tail, duration - tail, (level * .78).roundToInt(),
                        curve = 1.60 + p.transientPunch * .35)
                }
                DrumVoice.CYMBAL -> {
                    val ride = p.articulation == VoiceArticulation.RIDE
                    if (!ride) darkenNoise(listOf(.24 to .83f, .52 to .65f, .76 to .49f))
                    val curve = if (ride) .86 else 1.35
                    fade(2, mode, 0.0, duration, level, curve = curve + p.transientPunch * .32)
                }
                DrumVoice.OPEN_HAT -> {
                    darkenNoise(listOf(.31 to .88f, .65 to .73f))
                    fade(2, mode, 0.0, duration, level, curve = 1.48 + p.transientPunch * .32)
                }
                DrumVoice.CLOSED_HAT -> {
                    if (pedalHat(p)) {
                        fade(2, mode, 0.0, duration * .56, level, curve = 1.78 + p.transientPunch * .24)
                    } else {
                        val contour = if (p.waveform == short) 1.10 else 1.72
                        fade(2, mode, 0.0, duration, level, curve = contour + p.transientPunch * .30)
                    }
                }
                DrumVoice.SHAKER -> {
                    // Shape the grain's rise with successive 4-bit AUDC writes.
                    val rise = when (p.articulation) {
                        VoiceArticulation.FORWARD -> .18
                        VoiceArticulation.BACKWARD -> .47
                        else -> .29
                    } * duration
                    val backward = p.articulation == VoiceArticulation.BACKWARD
                    val startFraction = if (backward) .10 else .25
                    val start = (level * (startFraction + p.transientPunch * .15).coerceIn(.04, .55))
                        .roundToInt()
                    val riseCurve = if (backward) .63 else 1.38
                    if (level > 0) for (value in start until level) {
                        val progress = (value - start).toDouble() / (level - start)
                        volume(2, mode, rise * progress.pow(riseCurve), value)
                    }
                    darkenNoise(listOf((rise / duration + .12) to .84f, .77 to .67f))
                    fade(2, mode, rise, duration - rise, level, curve = if (backward) 1.46 else .91)
                }
                DrumVoice.RIMSHOT -> {
                    val tail = if (combined) minOf(15.0, duration * .34) else duration
                    fade(2, mode, 0.0, tail, level, curve = 1.55 + p.transientPunch * .24)
                }
                DrumVoice.PERC -> {
                    // A poly4 block keeps a short pitched grain before dropping to zero.
                    val curve = if (p.waveform == short) .82 else 1.12
                    fade(2, mode, 0.0, duration, level, curve = curve + p.transientPunch * .36)
                }
                else -> {
                    val tail = when {
                        combined && p.voice == DrumVoice.KICK -> duration * .24
                        else -> duration
                    }
                    fade(2, mode, 0.0, tail, level, curve = 1.12 + p.transientPunch * .36)
                }
            }
        }
        at(0.0, AtariPokey.STIMER, 0)
        return events.sortedBy { it.cycle }
    }

    private fun sample(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): FloatArray {
        val writes = program(patch, velocity)
        val chip = AtariPokey(Math.floorMod(patch.seed, 131_071))
        val frames = ceil((patch.decayMs + 24.0) * SOURCE_RATE / 1000).toInt()
        val source = OfflineFloatAdmission.floats(frames)
        val aperture = 2.0 * AtariPokey.CLOCK_HZ / SOURCE_RATE
        val dcRetention = exp(-1.0 / (.0026 * SOURCE_RATE))
        var cursor = 0
        var fractionalCarry = 0.0
        var charge = 0.0
        for (frame in source.indices) {
            if (frame and 1023 == 0) checkCancelled()
            val end = (frame + 1) * aperture
            val whole = end.toInt()
            var area = -fractionalCarry
            while (cursor < writes.size && 2 * writes[cursor].cycle <= whole) {
                val event = writes[cursor++]
                area += chip.integrateTo(2 * event.cycle)
                chip.write(event.register, event.value)
            }
            area += chip.integrateTo(whole)
            fractionalCarry = chip.mono * (end - whole)
            val input = (area + fractionalCarry) / aperture
            val ac = input - charge
            charge = input - ac * dcRetention
            source[frame] = (ac * 2.15).toFloat()
        }
        return source
    }

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray = OfflineFloatAdmission.run {
        val p = patch.validated()
        val rate = OfflineRenderRate.current
        if (velocity <= 0 || p.level <= 0f) return@run FloatRenderCapture.silence(rate / 10)
        val master = ExportRateConverter.halfRate(sample(p, velocity, checkCancelled), 1)
        // Shape and level the 96 kHz master before deriving the 48 kHz version.
        val attack = (OfflineRenderRate.HIGH * p.attackMs / 1000f).roundToInt().coerceAtLeast(1)
        val release = OfflineRenderRate.HIGH / 200
        var peak = .86f
        for (i in master.indices) {
            if (i and 1023 == 0) checkCancelled()
            val rise = (i.toFloat() / attack).coerceAtMost(1f)
            val tail = ((master.lastIndex - i).toFloat() / release).coerceAtMost(1f)
            // Smooth both endpoints so the gain ramps do not add a sharp edge.
            val ramp = minOf(rise, tail)
            master[i] *= p.level * ramp * ramp * (3f - 2f * ramp)
            peak = maxOf(peak, abs(master[i]))
        }
        val pcm = if (rate == OfflineRenderRate.HIGH) master else ExportRateConverter.halfRate(master, 1)
        // The symmetric decimator can leak the attack into the first frame.
        // Keep zero endpoints at the playback and export boundaries.
        pcm[0] = 0f
        pcm[pcm.lastIndex] = 0f
        val gain = .86f / peak
        fun output(i: Int): Float = (pcm[i] * gain).coerceIn(-1f, 1f)
        if (FloatRenderCapture.nativeOnly()) {
            for (i in pcm.indices) {
                if (i and 1023 == 0) checkCancelled()
                FloatRenderCapture.record(output(i).toDouble())
            }
            FloatRenderCapture.finishNative(pcm.size, exactLength = true, fadeEnd = false)
            ShortArray(0)
        } else OfflineFloatAdmission.shorts(pcm.size) { i ->
            if (i and 1023 == 0) checkCancelled()
            (output(i) * 32767f).roundToInt().toShort()
        }
    }
}
