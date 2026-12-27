package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

object Sid6581Kit {
    private const val CLOCK = Sid6581.CLOCK_HZ
    private const val MASTER_RATE = 96_000
    private const val RENDER_RATE = 2 * MASTER_RATE
    private const val REGISTER_WRITE_SPACING = 4
    private val dcRetention = exp(-2.0 * PI * 16 / RENDER_RATE)
    private val boardLowPass = 1.0 - exp(-2.0 * PI * 16_000 / RENDER_RATE)

    private val tri = ChipWaveform.TRIANGLE_4BIT
    private val pulse = ChipWaveform.PULSE_25
    private val narrow = ChipWaveform.PULSE_12_5
    private val noise = ChipWaveform.LFSR_15BIT
    private val hybrid = ChipWaveform.HYBRID_TRI_LFSR
    private val ring = ChipWaveform.SID_RING_MOD

    private data class Voice(
        val name: String, val role: DrumVoice, val wave: ChipWaveform, val pitch: Int, val ms: Float,
        val cutoff: Float, val q: Float = 1.1f, val filterSweep: Float = 0f, val sweep: Float = 0f,
        val sweepMs: Float = 24f, val clock: Float = 18_000f, val mix: Float = 0.65f,
        val ratio: Float = 1.4142f, val level: Float = 0.92f, val choke: Int = 0,
        val articulation: VoiceArticulation = VoiceArticulation.STANDARD
    )

    private val voices = listOf(
        Voice("SID Pulse Kick", DrumVoice.KICK, pulse, 0, 142f, 415f, 1.3f, 28f, 30f, 27f),
        Voice("SID Triangle Kick", DrumVoice.KICK, tri, 0, 208f, 720f, sweep = 18f, sweepMs = 36f),
        Voice("SID Filter Snare", DrumVoice.SNARE, hybrid, 19, 132f, 1920f, 1.6f, 13f, 8f, clock = 19_500f, mix = 0.68f),
        Voice("SID Gate Clap", DrumVoice.CLAP, noise, 0, 115f, 1540f, 1.8f, 10f, clock = 29_500f),
        Voice("SID Closed Hat", DrumVoice.CLOSED_HAT, noise, 0, 36f, 5250f, clock = 54_000f, choke = 1),
        Voice("SID Pedal Hat", DrumVoice.CLOSED_HAT, noise, 0, 55f, 2980f, 2.1f, -6f, clock = 31_000f, choke = 1,
            articulation = VoiceArticulation.PEDAL),
        Voice("SID Open Hat", DrumVoice.OPEN_HAT, noise, 0, 180f, 3450f, filterSweep = 7f, clock = 46_000f, choke = 1),
        Voice("SID Sync Rim", DrumVoice.RIMSHOT, narrow, 44, 47f, 1730f, 2.6f, 8f, 5f, ratio = 0.74f,
            articulation = VoiceArticulation.SIDESTICK),
        Voice("SID Low Tom", DrumVoice.TOM, tri, 17, 170f, 680f, 1.4f, 16f, 14f, 33f),
        Voice("SID High Tom", DrumVoice.TOM, pulse, 26, 124f, 1290f, 1.2f, 14f, 8f, 25f),
        Voice("SID Pulse Block", DrumVoice.PERC, narrow, 40, 58f, 1950f, 2.3f, 5f, 3f),
        Voice("SID Ring Bell", DrumVoice.COWBELL, ring, 42, 164f, 2080f, 1.8f, 7f, ratio = 1.37f),
        Voice("SID Ghost Snare", DrumVoice.SNARE, noise, 0, 51f, 2200f, 1.35f, clock = 10_500f, level = 0.56f),
        Voice("SID Band Shaker", DrumVoice.SHAKER, noise, 0, 100f, 4200f, 1.9f, 5f, clock = 35_000f,
            articulation = VoiceArticulation.FORWARD),
        Voice("SID Ring Clave", DrumVoice.PERC, ring, 48, 41f, 2550f, 2.5f, ratio = 2.31f),
        Voice("SID Sweep Crash", DrumVoice.CYMBAL, noise, 0, 325f, 2350f, 1.4f, 19f, clock = 58_000f)
    )

    fun supports(wave: ChipWaveform): Boolean = when (wave) {
        ChipWaveform.PULSE_12_5, ChipWaveform.PULSE_25, ChipWaveform.PULSE_50, ChipWaveform.PULSE_75,
        ChipWaveform.TRIANGLE_4BIT, ChipWaveform.LFSR_15BIT, ChipWaveform.HYBRID_TRI_LFSR,
        ChipWaveform.SID_RING_MOD -> true
        else -> false
    }

    fun noiseClockHz(hz: Float): Float = (Sid6581.frequencyHz(Sid6581.noiseWord(hz.toDouble())) * 16).toFloat()

    private fun resonanceWord(q: Float): Int = ((q.coerceIn(0.7f, 3.55f) - 0.7f) / 0.19f).roundToInt()
    fun resonanceQ(q: Float): Float = 0.7f + resonanceWord(q) * 0.19f

    fun patches(root: Int, scale: MusicalScale, random: Random): List<KitPad> = voices.mapIndexed { index, spec ->
        val degree = spec.pitch % 12
        val offset = scale.intervals.minByOrNull { abs(it - degree) } ?: degree
        val midi = (root + spec.pitch - degree + offset).coerceIn(21, 108)
        val patch = ChipDrumPatch(
            voice = spec.role,
            waveform = spec.wave,
            baseHz = (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat(),
            decayMs = spec.ms * (0.96f + random.nextFloat() * 0.08f),
            pitchSweepSemi = spec.sweep, pitchDecayMs = spec.sweepMs,
            attackMs = if (spec.role == DrumVoice.SHAKER) 8f else 2.3f,
            dutyCycleEnd = when (index) { 0 -> 0.48f; 9 -> 0.41f; else -> -1f },
            toneHz = spec.cutoff, resonance = spec.q, filterEnvSemi = spec.filterSweep,
            ringModRatio = spec.ratio, lfsrRateHz = spec.clock, noiseMix = spec.mix,
            level = spec.level, seed = random.nextInt(), articulation = spec.articulation,
            sid6581 = true, sidProgramVersion = Sid6581.CYCLE_TIMED_PROGRAM
        ).validated()
        KitPad(index, spec.name, ShortArray(0), muteGroup = spec.choke, chipPatch = patch)
    }

    private data class Write(val cycle: Int, val address: Int, val value: Int)
    private data class Program(
        val writes: List<Write>, val endCycle: Int, val startsNoise: Boolean, val usesThirdVoice: Boolean
    )

    private fun cycles(ms: Double): Int = (ms * CLOCK / 1000.0).roundToInt()

    private fun program(patch: ChipDrumPatch, velocity: Int): Program {
        val writes = ArrayList<Write>()
        val duration = patch.decayMs.toDouble()
        val hasArp = patch.arpSemitones.size > 1
        val arpStepMs = 1000.0 / ((if (patch.tickRateHz > 0f) patch.tickRateHz.coerceIn(15f, 240f).toDouble() else 60.0) / patch.arpTickDiv.coerceIn(1, 4))
        val refined = patch.usesRefinedSid
        val cycleTimed = patch.usesCycleTimedSid
        val isClap = patch.voice == DrumVoice.CLAP && patch.waveform == noise
        val isShaker = refined && patch.voice == DrumVoice.SHAKER && patch.waveform == noise
        val noiseSnare = refined && patch.hasRegisterNoiseBlend && patch.voice == DrumVoice.SNARE
        val toneMix = if (patch.hasRegisterNoiseBlend) 1f - patch.noiseMix else 1f
        val noiseMix = if (patch.hasRegisterNoiseBlend) patch.noiseMix else 1f
        val loudest = maxOf(toneMix, noiseMix)
        val toneEnabled = !patch.waveform.isNoiseOnly && toneMix > 0f
        val noiseEnabled = (patch.waveform.isNoiseOnly || patch.hasRegisterNoiseBlend) && noiseMix > 0f
        val cymbal = patch.voice == DrumVoice.CYMBAL
        val metalLayer = cycleTimed && patch.waveform == noise && (cymbal || patch.voice == DrumVoice.OPEN_HAT)
        val ride = metalLayer && patch.articulation == VoiceArticulation.RIDE
        val pedal = cycleTimed && patch.waveform == noise && patch.voice == DrumVoice.CLOSED_HAT &&
            patch.articulation == VoiceArticulation.PEDAL
        val sync = patch.voice == DrumVoice.RIMSHOT && patch.waveform == narrow
        val sidestick = cycleTimed && sync && patch.articulation == VoiceArticulation.SIDESTICK
        val ringMod = patch.waveform == ring
        val standardGateOff = minOf(0.22 * duration, 32.0)
        val gateOff = when {
            refined && isClap -> 0.32 * duration
            isClap -> 0.34 * duration
            isShaker -> duration * (if (cycleTimed && patch.articulation == VoiceArticulation.BACKWARD) 0.55 else 0.48)
            pedal -> minOf(0.13 * duration, 12.0)
            sidestick -> 0.16 * duration
            refined && patch.voice == DrumVoice.KICK -> minOf(0.17 * duration, 26.0)
            else -> standardGateOff
        }
        val attack = Sid6581.attackRate(patch.attackMs.toDouble())
        val releaseStart = if (!refined && isClap) standardGateOff else gateOff
        val release = Sid6581.releaseRate(duration - releaseStart)
        fun write(ms: Double, address: Int, value: Int) {
            writes += Write(cycles(ms), address, value)
        }
        fun frequency(ms: Double, voice: Int, word: Int) {
            write(ms, voice * 7, word and 0xFF)
            write(ms, voice * 7 + 1, word ushr 8)
        }
        fun pulseWidth(ms: Double, voice: Int, duty: Double) {
            val width = ((1.0 - duty) * 4096).roundToInt()
            write(ms, voice * 7 + 2, width and 0xFF)
            write(ms, voice * 7 + 3, width ushr 8)
        }
        fun adsr(
            voice: Int, control: Int, mix: Float, stopMs: Double = gateOff,
            releaseRate: Int = release, attackRate: Int = attack
        ) {
            val base = voice * 7
            val sustain = (15f * mix / loudest).roundToInt()
            val repeated = isClap || isShaker
            write(0.0, base + 5, attackRate shl 4)
            write(0.0, base + 6, (sustain shl 4) or (if (repeated) 0 else releaseRate))
            write(0.0, base + 4, control or Sid6581.GATE)
            if (isClap) {
                write(duration * 0.065, base + 4, control)
                write(duration * 0.12, base + 4, control or Sid6581.GATE)
                write(duration * 0.18, base + 4, control)
                write(duration * 0.26, base + 6, (sustain shl 4) or releaseRate)
                write(duration * 0.26, base + 4, control or Sid6581.GATE)
            } else if (isShaker) {
                val backward = cycleTimed && patch.articulation == VoiceArticulation.BACKWARD
                val secondStroke = duration * (if (backward) 0.37 else 0.30)
                write(duration * (if (backward) 0.13 else 0.17), base + 4, control)
                write(secondStroke, base + 6, (sustain shl 4) or releaseRate)
                write(secondStroke, base + 4, control or Sid6581.GATE)
            }
            write(stopMs, base + 4, control)
        }

        val filterMode = when (patch.voice) {
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> Sid6581.HIGH_PASS
            DrumVoice.CLAP, DrumVoice.SHAKER, DrumVoice.RIMSHOT, DrumVoice.COWBELL -> Sid6581.BAND_PASS
            DrumVoice.SNARE -> if (noiseSnare) Sid6581.BAND_PASS else Sid6581.LOW_PASS
            else -> Sid6581.LOW_PASS
        }
        val velocityValue = velocity.coerceIn(1, 127)
        val volume = if (refined) (2.0 + 13.0 * (velocityValue / 127.0).pow(0.85)).roundToInt()
            else (7.0 + 8.0 * velocityValue / 127).roundToInt()
        val routing = when {
            noiseSnare -> 2
            metalLayer -> 7
            else -> 3
        }
        write(0.0, 0x17, (resonanceWord(patch.resonance) shl 4) or routing)
        write(0.0, 0x18, (if (metalLayer) 0 else 0x80) or filterMode or volume)

        if (toneEnabled) {
            val duty = when (patch.waveform) {
                ChipWaveform.PULSE_12_5 -> 0.125
                ChipWaveform.PULSE_25 -> 0.25
                ChipWaveform.PULSE_50 -> 0.50
                ChipWaveform.PULSE_75 -> 0.75
                else -> 0.0
            }
            val control = when {
                ringMod -> Sid6581.TRIANGLE or Sid6581.RING
                sidestick -> Sid6581.TRIANGLE or Sid6581.PULSE or Sid6581.SYNC
                sync -> Sid6581.PULSE or Sid6581.SYNC
                duty > 0 -> Sid6581.PULSE
                else -> Sid6581.TRIANGLE
            }
            val sweepMs = minOf(patch.pitchDecayMs.toDouble(), duration)
            val steps = if (patch.pitchSweepSemi == 0f && patch.dutyCycleEnd < 0f) {
                if (refined) 0 else 1
            } else 32
            val bellPulse = refined && ringMod && patch.voice == DrumVoice.COWBELL
            if (!hasArp) {
                for (step in 0..steps) {
                    val fraction = if (steps == 0) 0.0 else step.toDouble() / steps
                    val remaining = 1.0 - fraction
                    val tMs = fraction * sweepMs
                    val hz = patch.baseHz * 2.0.pow(patch.pitchSweepSemi * remaining * remaining / 12.0)
                    frequency(tMs, 0, Sid6581.frequencyWord(hz))
                    if (ringMod || sync) frequency(tMs, 2, Sid6581.frequencyWord(hz * patch.ringModRatio))
                    if (bellPulse) frequency(tMs, 1, Sid6581.frequencyWord(hz * 1.51))
                    if (duty > 0.0) {
                        val pulseDuty = when {
                            sidestick -> 0.23 - 0.10 * fraction
                            patch.dutyCycleEnd >= 0f -> duty + (patch.dutyCycleEnd - duty) * fraction
                            else -> duty
                        }
                        pulseWidth(tMs, 0, pulseDuty)
                    }
                }
            } else {
                val times = sortedSetOf<Double>()
                for (step in 0..steps) times += (if (steps == 0) 0.0 else step.toDouble() / steps) * sweepMs
                var tick = 1
                while (true) {
                    val tMs = tick * arpStepMs
                    if (tMs >= duration) break
                    times += tMs
                    tick++
                }
                for (tMs in times) {
                    val fraction = if (sweepMs > 0.0) (tMs / sweepMs).coerceIn(0.0, 1.0) else 1.0
                    val rem = 1.0 - fraction
                    val arpSemi = chipArpOffsetSemis(patch, tMs / 1000.0)
                    val hz = patch.baseHz * 2.0.pow((patch.pitchSweepSemi * rem * rem + arpSemi) / 12.0)
                    frequency(tMs, 0, Sid6581.frequencyWord(hz))
                    if (ringMod || sync) frequency(tMs, 2, Sid6581.frequencyWord(hz * patch.ringModRatio))
                    if (bellPulse) frequency(tMs, 1, Sid6581.frequencyWord(hz * 1.51))
                    if (duty > 0.0 && tMs <= sweepMs) {
                        val pulseDuty = when {
                            sidestick -> 0.23 - 0.10 * fraction
                            patch.dutyCycleEnd >= 0f -> duty + (patch.dutyCycleEnd - duty) * fraction
                            else -> duty
                        }
                        pulseWidth(tMs, 0, pulseDuty)
                    }
                }
            }
            if (noiseSnare && noiseEnabled) {
                adsr(0, control, toneMix, gateOff * 0.72, Sid6581.releaseRate(duration * 0.32))
            } else {
                adsr(0, control, toneMix)
            }
            if (bellPulse) {
                pulseWidth(0.0, 1, 0.25)
                adsr(1, Sid6581.PULSE or Sid6581.SAW, 0.4f, gateOff, Sid6581.releaseRate(duration * 0.42))
            }
        }
        if (noiseEnabled) {
            frequency(0.0, 1, Sid6581.noiseWord(patch.lfsrRateHz.toDouble()))
            if (refined && cymbal) {
                for (step in 1..12) {
                    val fraction = step / 12.0
                    val hz = patch.lfsrRateHz * (1.0 - 0.42 * fraction)
                    frequency(duration * 0.72 * fraction, 1, Sid6581.noiseWord(hz))
                }
            } else if (pedal) {
                frequency(duration * 0.08, 1, Sid6581.noiseWord(patch.lfsrRateHz * 0.79))
                frequency(duration * 0.24, 1, Sid6581.noiseWord(patch.lfsrRateHz * 0.57))
            }
            adsr(1, Sid6581.NOISE, noiseMix)
        }
        var metalEnd = 0
        if (metalLayer) {
            // Voice 3 is both an audible pulse and the ring source for voice 1.
            val carrierHz = if (cymbal) 3070.0 else 2580.0
            val sourceHz = if (cymbal) 2480.0 else 1930.0
            val metalStop = minOf(duration * (if (ride) 0.28 else 0.16), if (ride) 32.0 else 15.0)
            val metalRelease = Sid6581.releaseRate(if (ride) 45.0 else 18.0)
            val metalAttack = Sid6581.attackRate(8.0)
            frequency(0.0, 0, Sid6581.frequencyWord(carrierHz))
            frequency(0.0, 2, Sid6581.frequencyWord(sourceHz))
            pulseWidth(0.0, 2, if (ride) 0.18 else 0.11)
            adsr(0, Sid6581.TRIANGLE or Sid6581.RING, 0.27f, metalStop, metalRelease, metalAttack)
            adsr(2, Sid6581.PULSE, 0.16f, metalStop * 0.7, metalRelease, metalAttack)
            metalEnd = cycles(metalStop) + Sid6581.releaseCycles(metalRelease, cycleTimed)
        }
        val filterSteps = if (patch.filterEnvSemi == 0f) 0 else 32
        val steadyCutoff = Sid6581.cutoffWord(patch.toneHz.toDouble(), refined)
        val initialCutoff = Sid6581.cutoffWord(patch.toneHz * 2.0.pow(patch.filterEnvSemi / 12.0), refined)
        for (step in 0..filterSteps) {
            val fraction = if (filterSteps == 0) 1.0 else step.toDouble() / filterSteps
            val remaining = 1.0 - fraction
            val word = if (refined) {
                (steadyCutoff + (initialCutoff - steadyCutoff) * remaining * remaining).roundToInt()
            } else {
                val hz = patch.toneHz * 2.0.pow(patch.filterEnvSemi * remaining * remaining / 12.0)
                Sid6581.cutoffWord(hz)
            }
            write(fraction * duration * 0.62, 0x15, word and 7)
            write(fraction * duration * 0.62, 0x16, word ushr 3)
        }
        val scheduled = if (cycleTimed) scheduleWrites(writes) else writes.sortedBy(Write::cycle)
        val endCycle = when {
            cycleTimed -> {
                // Reserve time for an ADSR counter wrap and for the output filter to settle.
                val envelopeEnd = cycles(gateOff) + Sid6581.releaseCycles(release, true)
                maxOf(envelopeEnd, metalEnd, scheduled.last().cycle) + cycles(18.0) + 0x7FFF
            }
            refined -> cycles(gateOff + 18.0) + Sid6581.releaseCycles(release, false) + 0x7FFF
            else -> cycles(duration * 1.32 + 34.0)
        }
        return Program(scheduled, endCycle, noiseEnabled, metalLayer)
    }

    private fun scheduleWrites(writes: List<Write>): List<Write> {
        // Initial gate writes follow the register setup. Subsequent writes keep their source order.
        val ordered = writes.sortedWith(compareBy<Write> { it.cycle }.thenBy {
            if (it.cycle == 0 && it.address < 21 && it.address % 7 == 4 && it.value and Sid6581.GATE != 0) 1 else 0
        })
        var nextCycle = 0
        return ordered.map { write ->
            val cycle = maxOf(nextCycle, write.cycle)
            nextCycle = cycle + REGISTER_WRITE_SPACING
            write.copy(cycle = cycle)
        }
    }

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray = OfflineFloatAdmission.run {
        val p = patch.validated()
        val checked = chipCancellation(checkCancelled)
        checked()
        val rate = OfflineRenderRate.current
        if (velocity <= 0 || p.level <= 0f) return@run FloatRenderCapture.silence(rate / 10)
        val source = sample(p, program(p, velocity), checked)
        val master = ExportRateConverter.halfRate(source, 1)
        val pcm = if (rate == MASTER_RATE) master else ExportRateConverter.halfRate(master, 1)
        val fade = rate / 200
        val fadeIn = rate / 5000
        var peak = 0.86f
        for (i in pcm.indices) {
            if (i and 1023 == 0) checked()
            pcm[i] *= p.level * minOf(1f, i.toFloat() / fadeIn, (pcm.lastIndex - i).toFloat() / fade)
            peak = maxOf(peak, kotlin.math.abs(pcm[i]))
        }
        val headroom = 0.86f / peak
        if (FloatRenderCapture.nativeOnly()) {
            for (i in pcm.indices) {
                if (i and 1023 == 0) checked()
                FloatRenderCapture.record((pcm[i] * headroom).toDouble())
            }
            FloatRenderCapture.finishNative(pcm.size, exactLength = true, fadeEnd = false)
            ShortArray(0)
        } else OfflineFloatAdmission.shorts(pcm.size) { i ->
            if (i and 1023 == 0) checked()
            (pcm[i] * headroom * 32767f).roundToInt().toShort()
        }
    }

    private fun sample(patch: ChipDrumPatch, program: Program, checkCancelled: () -> Unit): FloatArray {
        val length = program.endCycle
        val frames = ((length.toLong() * RENDER_RATE + CLOCK - 1) / CLOCK).toInt()
        val pcm = OfflineFloatAdmission.floats(frames)
        val refined = patch.usesRefinedSid
        val sid = Sid6581(RENDER_RATE, refined, patch.usesCycleTimedSid)
        val shifts = 32 + ((patch.seed ushr 1) and 31)
        if (refined) {
            if (program.startsNoise) sid.primeNoise(1, shifts)
        } else if (patch.waveform.isNoiseOnly || patch.hasRegisterNoiseBlend) {
            val word = Sid6581.noiseWord(patch.lfsrRateHz.toDouble())
            sid.write(7, word and 255)
            sid.write(8, word ushr 8)
            val warmup = (CLOCK.toDouble() * shifts / noiseClockHz(patch.lfsrRateHz)).roundToInt()
            repeat(warmup) { cycle ->
                if (cycle and 2047 == 0) checkCancelled()
                sid.clock()
            }
        }
        val writes = program.writes
        var remaining = CLOCK
        var cursor = 0
        var frame = 0
        var voice1Sum = 0.0
        var voice2Sum = 0.0
        var voice3Sum = 0.0
        var dc = 0.0
        var boardOut = 0.0
        fun writeSample(units: Int = CLOCK) {
            val denom = maxOf(1, units).toDouble()
            val out = sid.mix(voice1Sum / denom, voice2Sum / denom, voice3Sum / denom)
            if (refined) boardOut += (out - boardOut) * boardLowPass else boardOut = out
            val ac = boardOut - dc
            dc = boardOut - ac * dcRetention
            pcm[frame++] = ac.toFloat()
            voice1Sum = 0.0
            voice2Sum = 0.0
            voice3Sum = 0.0
        }
        repeat(length) { cycle ->
            if (cycle and 2047 == 0) checkCancelled()
            while (cursor < writes.size && writes[cursor].cycle == cycle) {
                val event = writes[cursor++]
                sid.write(event.address, event.value)
            }
            sid.clock()
            val voice1 = sid.voiceOutput(0)
            val voice2 = sid.voiceOutput(1)
            val voice3 = if (program.usesThirdVoice) sid.voiceOutput(2) else 0.0
            val span = minOf(RENDER_RATE, remaining)
            voice1Sum += voice1 * span
            voice2Sum += voice2 * span
            voice3Sum += voice3 * span
            remaining -= span
            if (remaining == 0) {
                writeSample(CLOCK)
                val carry = RENDER_RATE - span
                remaining = CLOCK - carry
                voice1Sum = voice1 * carry
                voice2Sum = voice2 * carry
                voice3Sum = voice3 * carry
            }
        }
        if (frame < frames) writeSample(CLOCK - remaining)
        return pcm
    }
}
