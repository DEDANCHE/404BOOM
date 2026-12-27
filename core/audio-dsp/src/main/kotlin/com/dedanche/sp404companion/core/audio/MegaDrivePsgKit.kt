package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/** Sixteen percussion programs written to the Sega VDP's PSG latch/data port. */
object MegaDrivePsgKit {
    private const val CLOCK = MegaDrivePsg.CLOCK_HZ
    private const val DIVIDER = MegaDrivePsg.DIVIDER
    private const val MASTER_RATE = 96_000
    private const val OVERSAMPLE_RATE = 4 * MASTER_RATE
    private const val ATTENUATION_WAIT_MS = 3.0
    private const val NOISE_PRIME_BELOW_HZ = 7_500f
    val MIN_TONE_HZ = (MegaDrivePsg.TONE_CLOCK_HZ / 1023).toFloat()
    private val dcRetention = StrictMath.exp(-2.0 * PI * 25 * DIVIDER / CLOCK)

    private val square = ChipWaveform.PULSE_50
    private val white = ChipWaveform.LFSR_15BIT
    private val periodic = ChipWaveform.LFSR_7BIT
    private val layered = ChipWaveform.HYBRID_TRI_LFSR
    private val crashClockSteps = listOf(0.26 to -3, 0.52 to -7, 0.76 to -12)
    private val shakerClockSteps = listOf(0.18 to 2, 0.44 to -3, 0.78 to -7)

    private data class Voice(
        val name: String,
        val role: DrumVoice,
        val wave: ChipWaveform,
        val pitch: Int,
        val decay: Float,
        val sweep: Float = 0f,
        val sweepMs: Float = 24f,
        val clock: Float = 11_200f,
        val choke: Int = 0,
        val level: Float = 0.86f,
        val noiseMix: Float = 0.55f,
        val articulation: VoiceArticulation = VoiceArticulation.STANDARD
    )

    private val voices = listOf(
        Voice("PSG Glide Kick", DrumVoice.KICK, square, 12, 128f, 26f, 34f),
        Voice("PSG Noise Kick", DrumVoice.KICK, layered, 12, 112f, 18f, 29f, 4_650f, noiseMix = 0.20f),
        Voice("PSG Square Snare", DrumVoice.SNARE, layered, 19, 118f, 7f, 16f, 12_400f, noiseMix = 0.68f),
        Voice("PSG White Clap", DrumVoice.CLAP, white, 0, 110f, clock = 14_000f),
        Voice("PSG Tight White Hat", DrumVoice.CLOSED_HAT, white, 0, 38f, clock = 27_964f, choke = 1),
        Voice("PSG Periodic Hat", DrumVoice.CLOSED_HAT, periodic, 0, 52f, clock = 22_372f, choke = 1),
        Voice("PSG Open White Hat", DrumVoice.OPEN_HAT, white, 0, 200f, clock = 22_372f, choke = 1),
        Voice("PSG Square Rim", DrumVoice.RIMSHOT, layered, 38, 41f, 5f, 12f, 6_991f, noiseMix = 0.24f),
        Voice("PSG Low Bongo", DrumVoice.TOM, square, 17, 145f, 12f, 35f),
        Voice("PSG High Bongo", DrumVoice.TOM, square, 24, 100f, 7f, 21f, articulation = VoiceArticulation.SLAP),
        Voice("PSG Square Block", DrumVoice.PERC, square, 35, 50f, 4f, 17f),
        Voice("PSG Three Tone Bell", DrumVoice.COWBELL, square, 34, 150f, level = 0.79f),
        Voice("PSG White Ghost", DrumVoice.SNARE, white, 0, 48f, clock = 6_991f, level = 0.62f),
        Voice("PSG Ring Shaker", DrumVoice.SHAKER, periodic, 0, 88f, clock = 11_186f, articulation = VoiceArticulation.FORWARD),
        Voice("PSG High Clave", DrumVoice.PERC, square, 45, 42f),
        Voice("PSG Tracking Crash", DrumVoice.CYMBAL, white, 0, 300f, clock = 37_287f)
    )

    private fun tonePeriod(hz: Double): Int {
        val ideal = (MegaDrivePsg.TONE_CLOCK_HZ / hz).coerceIn(1.0, 1023.0)
        val lower = ideal.toInt()
        // Equal pitch error in cents lies at the geometric mean of the adjacent dividers.
        return if (lower < 1023 && ideal * ideal > lower * (lower + 1)) lower + 1 else lower
    }
    private fun shiftHz(period: Int): Float = (MegaDrivePsg.TONE_CLOCK_HZ / period).toFloat()
    fun toneClockHz(hz: Float): Float = shiftHz(tonePeriod(hz.toDouble()))

    // Use the actual counter periods with approximately semitone spacing on the NCLK control.
    private val noisePeriods = ((0..60).map {
        tonePeriod(1_100.0 * StrictMath.pow(2.0, it / 12.0))
    } + listOf(16, 32, 64)).distinct().filter { shiftHz(it) <= 48_000f }.sortedDescending()

    private fun noiseIndex(hz: Float): Int = noisePeriods.indices.minBy { abs(shiftHz(noisePeriods[it]) - hz) }
    fun noiseClockHz(hz: Float): Float = shiftHz(noisePeriods[noiseIndex(hz)])
    fun stepNoiseClock(hz: Float, steps: Int): Float =
        shiftHz(noisePeriods[(noiseIndex(hz) + steps).coerceIn(noisePeriods.indices)])

    fun supports(wave: ChipWaveform): Boolean =
        wave == square || wave == white || wave == periodic || wave == layered

    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> = voices.mapIndexed { index, spec ->
        val degree = spec.pitch % 12
        val offset = scale.intervals.minByOrNull { abs(it - degree) } ?: degree
        val midi = (rootNote + spec.pitch - degree + offset).coerceIn(21, 108)
        val patch = ChipDrumPatch(
            voice = spec.role, waveform = spec.wave,
            baseHz = (440.0 * StrictMath.pow(2.0, (midi - 69) / 12.0)).toFloat(),
            decayMs = spec.decay * (0.94f + random.nextFloat() * 0.12f),
            pitchSweepSemi = spec.sweep, pitchDecayMs = spec.sweepMs,
            lfsrRateHz = spec.clock, noiseMix = spec.noiseMix, drive = 0f, transientPunch = 0f, level = spec.level,
            seed = random.nextInt(), articulation = spec.articulation, megaDrivePsg = true
        ).validated()
        KitPad(index, spec.name, ShortArray(0), muteGroup = spec.choke, chipPatch = patch)
    }

    private data class Write(val tick: Int, val value: Int, val deadline: Int = tick)
    private data class NoisePrime(val control: Int, val period: Int)
    private data class NoiseRetune(val tick: Int, val period: Int)
    private data class Program(val writes: List<Write>, val noisePrime: NoisePrime?, val noiseRetune: NoiseRetune?)

    private fun toneLatch(channel: Int, period: Int): Int = 0x80 or (channel shl 5) or (period and 15)

    private fun attenuationSteps(amplitude: Float): Int =
        if (amplitude == 0f) 15 else (-10.0 * StrictMath.log10(amplitude.toDouble())).roundToInt().coerceAtMost(15)

    private fun program(patch: ChipDrumPatch, velocity: Int): Program {
        val writes = ArrayList<Write>()
        val duration = patch.decayMs.toDouble()
        val hasArp = patch.arpSemitones.size > 1
        val arpStepMs = 1000.0 / ((if (patch.tickRateHz > 0f) patch.tickRateHz.coerceIn(15f, 240f).toDouble() else 60.0) / patch.arpTickDiv.coerceIn(1, 4))
        var noisePrime: NoisePrime? = null
        var noiseRetune: NoiseRetune? = null
        fun write(ms: Double, value: Int) {
            writes += Write(ticks(ms), value)
        }
        fun tone(ms: Double, channel: Int, period: Int) {
            write(ms, toneLatch(channel, period))
            write(ms, period ushr 4)
        }
        fun quietAttenuation(ms: Double, value: Int, untilMs: Double) {
            val scheduled = ticks(ms)
            val deadline = minOf(ticks(ms + ATTENUATION_WAIT_MS), ticks(untilMs) - 1)
            writes += Write(scheduled, value, maxOf(scheduled, deadline))
        }
        fun envelope(channel: Int, start: Double, length: Double, initial: Int, curve: Double = 1.0) {
            if (initial >= 15) return
            val address = 0x90 or (channel shl 5)
            fun stepTime(step: Int): Double {
                val progress = (step - initial).toDouble() / (15 - initial)
                return start + length * StrictMath.pow(progress, curve)
            }
            write(start, address or initial)
            for (step in initial + 1..14) {
                quietAttenuation(stepTime(step), address or step, stepTime(step + 1))
            }
            val end = start + length
            quietAttenuation(end, address or 15, end + ATTENUATION_WAIT_MS)
        }

        val velocityAttenuation = (127 - velocity.coerceIn(1, 127)) / 22
        val toneMix = if (patch.hasRegisterNoiseBlend) 1f - patch.noiseMix else 1f
        val noiseMix = if (patch.hasRegisterNoiseBlend) patch.noiseMix else 1f
        val dominantLevel = maxOf(toneMix, noiseMix)
        val toneAttenuation = velocityAttenuation + attenuationSteps(toneMix / dominantLevel)
        val noiseAttenuation = velocityAttenuation + attenuationSteps(noiseMix / dominantLevel)
        val hasNoise = patch.waveform != square
        if (!patch.waveform.isNoiseOnly && toneAttenuation < 15) {
            val sweepTime = minOf(duration * 0.72, patch.pitchDecayMs.toDouble())
            val body = when {
                !hasNoise -> duration
                patch.voice == DrumVoice.KICK -> duration * 0.88
                patch.voice == DrumVoice.RIMSHOT -> duration * 0.76
                else -> duration * 0.40
            }
            val bongo = patch.voice == DrumVoice.TOM
            val muted = bongo && patch.articulation == VoiceArticulation.MUTED
            val toneBody = if (muted) body * 0.62 else body
            fun pitch(channel: Int, ratio: Double, span: Double = sweepTime, arpEndMs: Double = 0.0) {
                val steps = if (patch.pitchSweepSemi == 0f) 1 else (span / 2.0).roundToInt().coerceIn(4, 24)
                var previousPeriod = -1
                for (step in 0..steps) {
                    val fraction = step.toDouble() / steps
                    val remaining = 1.0 - fraction
                    val tMs = span * fraction
                    val arpSemi = if (hasArp) chipArpOffsetSemis(patch, tMs / 1000.0) else 0.0
                    val hz = patch.baseHz * ratio * StrictMath.pow(2.0, (patch.pitchSweepSemi * remaining * remaining + arpSemi) / 12.0)
                    val period = tonePeriod(hz)
                    if (period != previousPeriod) {
                        tone(tMs, channel, period)
                        previousPeriod = period
                    }
                }
                if (hasArp && arpEndMs > 0.0) {
                    var tick = 1
                    while (true) {
                        val tMs = tick * arpStepMs
                        if (tMs >= arpEndMs) break
                        if (patch.pitchSweepSemi == 0f || tMs > span) {
                            val arpSemi = chipArpOffsetSemis(patch, tMs / 1000.0)
                            val period = tonePeriod(patch.baseHz * ratio * StrictMath.pow(2.0, arpSemi / 12.0))
                            if (period != previousPeriod) {
                                tone(tMs, channel, period)
                                previousPeriod = period
                            }
                        }
                        tick++
                    }
                }
            }
            pitch(0, 1.0, arpEndMs = toneBody)
            val curve = when (patch.voice) {
                DrumVoice.RIMSHOT, DrumVoice.PERC -> 1.55
                DrumVoice.KICK -> 1.28
                DrumVoice.TOM -> 0.88
                else -> 1.0
            }
            envelope(0, 0.0, toneBody, toneAttenuation, curve)
            if (bongo) {
                val slap = patch.articulation == VoiceArticulation.SLAP
                val accentLimit = if (slap) 14.0 else 28.0
                val accentShare = if (slap || muted) 0.22 else 0.36
                val accent = minOf(accentLimit, toneBody * accentShare)
                val accentAttenuation = when {
                    muted -> 7
                    slap -> 2
                    else -> 4
                }
                pitch(1, if (slap) 2.38 else 1.56, minOf(sweepTime, accent * 0.8), arpEndMs = accent)
                envelope(1, 0.0, accent, toneAttenuation + accentAttenuation, curve = 1.6)
            } else if (patch.voice == DrumVoice.COWBELL && !hasNoise) {
                val overtoneStart = minOf(1.35, duration * 0.06)
                pitch(1, 1.51, arpEndMs = duration * 0.72)
                pitch(2, 2.37, minOf(sweepTime, duration * 0.32), arpEndMs = duration * 0.40)
                envelope(1, 0.0, duration * 0.72, velocityAttenuation + 3)
                envelope(2, overtoneStart, duration * 0.40 - overtoneStart, velocityAttenuation + 4, curve = 1.55)
            } else if (patch.voice == DrumVoice.PERC && !hasNoise) {
                // Multi-channel PSG unison detune thickens square claves & blocks with subtle beating.
                val detuneStart = minOf(1.2, duration * 0.04)
                pitch(1, 1.007, arpEndMs = duration * 0.85)
                envelope(1, detuneStart, duration * 0.85 - detuneStart, (toneAttenuation + 4).coerceAtMost(14), curve = 1.45)
            } else if (patch.voice == DrumVoice.RIMSHOT) {
                // Short metallic 1.49x overtone on ch1 reinforces PSG rimshot snap without muddying noise.
                pitch(1, 1.49, minOf(sweepTime, duration * 0.35), arpEndMs = duration * 0.38)
                envelope(1, 0.0, duration * 0.38, (toneAttenuation + 4).coerceAtMost(14), curve = 1.65)
            } else if (!hasNoise && patch.voice == DrumVoice.KICK && patch.baseHz < 126f) {
                // Authentic Sega SN76489 sub-bass technique: Tone 2 clocks 16-shift periodic noise at 8x baseHz (sub-octave).
                pitch(2, 8.0, arpEndMs = duration)
                write(0.0, 0xE3)
                envelope(3, 0.0, duration, (toneAttenuation + 2).coerceAtMost(14), curve = 1.22)
            }
        }

        if (hasNoise && noiseAttenuation < 15) {
            val requestedIndex = noiseIndex(patch.lfsrRateHz)
            val period = noisePeriods[requestedIndex]
            val mode = if (patch.waveform == periodic) 0 else 4
            val clap = patch.voice == DrumVoice.CLAP
            val crash = patch.voice == DrumVoice.CYMBAL
            val shaker = patch.voice == DrumVoice.SHAKER && patch.waveform == periodic
            val fixed = if (clap || crash || shaker) -1 else when (period) {
                16 -> 0
                32 -> 1
                64 -> 2
                else -> -1
            }
            val control = 0xE0 or mode or (if (fixed < 0) 3 else fixed)
            if (clap) {
                val spacing = minOf(9.0, duration / 6.0)
                val tapPeriod = minOf(period, 5)
                for (burst in 0..3) {
                    val start = spacing * burst
                    tone(start, 2, tapPeriod)
                    write(start, control)
                    if (burst == 3) {
                        if (tapPeriod != period) noiseRetune = NoiseRetune(ticks(start), period)
                        envelope(3, start, duration - start, noiseAttenuation + 2, curve = 1.25)
                    } else {
                        write(start, 0xF0 or (noiseAttenuation + 5 - burst).coerceAtMost(15))
                        val end = start + minOf(3.8, spacing * 0.45)
                        quietAttenuation(end, 0xFF, (end + start + spacing) / 2.0)
                    }
                }
            } else {
                val clockSteps = when {
                    crash -> crashClockSteps
                    shaker -> shakerClockSteps
                    else -> emptyList()
                }
                val hasPeriodicSweep = patch.waveform == periodic && fixed < 0 && clockSteps.isEmpty() && patch.pitchSweepSemi != 0f
                if (shiftHz(period) < NOISE_PRIME_BELOW_HZ) {
                    noisePrime = NoisePrime(control, period)
                } else {
                    if (fixed < 0 && !hasPeriodicSweep) tone(0.0, 2, period)
                    write(0.0, control)
                }
                var previousIndex = requestedIndex
                for ((at, offset) in clockSteps) {
                    val nextIndex = (requestedIndex + offset).coerceIn(noisePeriods.indices)
                    if (nextIndex == previousIndex) continue
                    tone(duration * at, 2, noisePeriods[nextIndex])
                    previousIndex = nextIndex
                }
                if (hasPeriodicSweep) {
                    // Tone 2-clocked periodic noise pitch sweep for punchy Mega Drive PSG bass/tom transients.
                    val sweepSpan = minOf(duration * 0.65, patch.pitchDecayMs.toDouble())
                    var prevP = -1
                    for (step in 0..6) {
                        val frac = step / 6.0
                        val rem = 1.0 - frac
                        val targetHz = patch.lfsrRateHz * StrictMath.pow(2.0, patch.pitchSweepSemi * rem * rem / 12.0)
                        val p = tonePeriod(targetHz).coerceIn(1, 1023)
                        if (p != prevP) {
                            tone(sweepSpan * frac, 2, p)
                            prevP = p
                        }
                    }
                }
                val body = when {
                    patch.hasRegisterNoiseBlend && patch.voice == DrumVoice.KICK -> duration * 0.42
                    patch.hasRegisterNoiseBlend && patch.voice == DrumVoice.RIMSHOT -> duration * 0.34
                    else -> duration
                }
                val attenuation = if (patch.waveform == periodic) 1 else 0
                val curve = when (patch.voice) {
                    DrumVoice.CLOSED_HAT -> 1.45
                    DrumVoice.OPEN_HAT -> 1.18
                    DrumVoice.CYMBAL -> 0.85
                    else -> 1.0
                }
                if (shaker) {
                    // Gate two strokes on the same ring, keeping its phase across the silent gap.
                    val backward = patch.articulation == VoiceArticulation.BACKWARD
                    val rebound = duration * 0.55
                    val firstAccent = if (backward) 4 else 1
                    val secondAccent = if (backward) 1 else 4
                    envelope(3, 0.0, duration * 0.37, noiseAttenuation + firstAccent, curve = 1.35)
                    envelope(3, rebound, duration - rebound, noiseAttenuation + secondAccent, curve = 1.15)
                } else {
                    envelope(3, 0.0, body, noiseAttenuation + attenuation, curve)
                }
            }
        }
        return Program(writes.sortedBy { it.tick }, noisePrime, noiseRetune)
    }

    private fun ticks(ms: Double): Int = (ms * CLOCK / (1000 * DIVIDER)).roundToInt()

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray = OfflineFloatAdmission.run {
        val p = patch.validated()
        val checked = chipCancellation(checkCancelled)
        val rate = OfflineRenderRate.current
        if (velocity <= 0 || p.level <= 0f) return@run FloatRenderCapture.silence(rate / 10)
        val source = sample(program(p, velocity), ticks(p.decayMs + 32.0), checked)
        val master = ExportRateConverter.halfRate(ExportRateConverter.halfRate(source, 1), 1)
        val pcm = if (rate == MASTER_RATE) master else ExportRateConverter.halfRate(master, 1)
        val attack = (rate * p.attackMs / 1000).roundToInt().coerceAtLeast(1)
        val release = rate / 200
        var peak = 0.86f
        for (i in pcm.indices) {
            if ((i and 1023) == 0) checked()
            pcm[i] *= p.level * minOf(1f, i.toFloat() / attack, (pcm.lastIndex - i).toFloat() / release)
            peak = maxOf(peak, kotlin.math.abs(pcm[i]))
        }
        val headroom = 0.86f / peak
        if (FloatRenderCapture.nativeOnly()) {
            for (i in pcm.indices) {
                if ((i and 1023) == 0) checked()
                FloatRenderCapture.record((pcm[i] * headroom).toDouble())
            }
            FloatRenderCapture.finishNative(pcm.size, exactLength = true, fadeEnd = false)
            ShortArray(0)
        } else OfflineFloatAdmission.shorts(pcm.size) { i ->
            if ((i and 1023) == 0) checked()
            (pcm[i] * headroom * 32767f).roundToInt().toShort()
        }
    }

    private fun sample(program: Program, length: Int, checkCancelled: () -> Unit): FloatArray {
        val unitsPerTick = DIVIDER * OVERSAMPLE_RATE
        val frames = ((length.toLong() * unitsPerTick + CLOCK - 1) / CLOCK).toInt()
        val pcm = OfflineFloatAdmission.floats(frames)
        val psg = MegaDrivePsg()
        program.noisePrime?.let { prime ->
            // Advance the muted chip to the first noise pulse at the requested hardware rate.
            if (prime.control and 3 == 3) {
                psg.write(toneLatch(2, prime.period))
                psg.write(prime.period ushr 4)
            }
            psg.write(prime.control)
            for (tick in 0 until 32 * prime.period) {
                if ((tick and 2047) == 0) checkCancelled()
                if (psg.isHigh(3)) break
                psg.clock()
            }
            // Tone 1 and 2 still run at their reset period; start them low as for an unprimed note.
            if (psg.isHigh(0)) psg.clock()
        }
        val writes = program.writes
        val attenuation = arrayOfNulls<Write>(4)
        var noiseRetune = program.noiseRetune
        var cursor = 0
        var frame = 0
        var remaining = CLOCK
        var charge = 0.0
        var accumulator = 0.0
        for (tick in 0 until length) {
            if ((tick and 2047) == 0) checkCancelled()
            while (cursor < writes.size && writes[cursor].tick == tick) {
                val event = writes[cursor++]
                if (event.value and 0x90 == 0x90) {
                    val channel = event.value ushr 5 and 3
                    if (event.deadline > tick) {
                        attenuation[channel] = event
                        continue
                    }
                    attenuation[channel] = null
                }
                psg.write(event.value)
            }
            // Once the final clap burst produces its first pulse, retune tone 3 without resetting the LFSR.
            val retune = noiseRetune
            if (retune != null && tick >= retune.tick && psg.isHigh(3)) {
                psg.write(toneLatch(2, retune.period))
                psg.write(retune.period ushr 4)
                noiseRetune = null
            }
            // The attenuation writes are independent per channel and never pass the next step.
            for (channel in attenuation.indices) {
                val event = attenuation[channel] ?: continue
                if (!psg.isHigh(channel) || tick >= event.deadline) {
                    psg.write(event.value)
                    attenuation[channel] = null
                }
            }
            val input = psg.monoOutput()
            val filtered = input - charge
            charge = input - filtered * dcRetention
            var units = unitsPerTick
            while (units != 0) {
                val span = minOf(remaining, units)
                accumulator += filtered * span
                remaining -= span
                units -= span
                if (remaining == 0) {
                    pcm[frame++] = (accumulator / CLOCK).toFloat()
                    remaining = CLOCK
                    accumulator = 0.0
                }
            }
            psg.clock()
        }
        if (frame < frames) pcm[frame] = (accumulator / maxOf(1, CLOCK - remaining)).toFloat()
        checkCancelled()
        return pcm
    }
}
