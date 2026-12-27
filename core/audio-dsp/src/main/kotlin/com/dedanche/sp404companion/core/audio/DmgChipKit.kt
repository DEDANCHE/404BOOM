package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.random.Random

/** The GAMEBOY_DMG genre uses timestamped writes to the DMG APU. */
object DmgChipKit {
    private const val CLOCK = DmgApu.CLOCK_HZ
    private const val MASTER_RATE = 96_000
    private const val OVERSAMPLE_RATE = 2 * MASTER_RATE
    private const val HIGH_PASS_RETENTION = 0.999958

    private data class Voice(
        val name: String,
        val role: DrumVoice,
        val waveform: ChipWaveform,
        val semitones: Int,
        val durationMs: Float,
        val sweep: Float = 0f,
        val sweepMs: Float = 24f,
        val noiseHz: Float = 16_000f,
        val muteGroup: Int = 0
    )

    private val voices = listOf(
        Voice("DMG Sweep Kick", DrumVoice.KICK, ChipWaveform.PULSE_25, 0, 132f, 23f, 36f),
        Voice("DMG Wave Kick", DrumVoice.KICK, ChipWaveform.TRIANGLE_4BIT, 0, 155f, 19f, 37f),
        Voice("DMG Wave Snare", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 12, 114f, 4f, noiseHz = 17_000f),
        Voice("DMG Noise Clap", DrumVoice.CLAP, ChipWaveform.LFSR_15BIT, 0, 113f, noiseHz = 21_000f),
        Voice("DMG Metallic Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_7BIT, 0, 37f, noiseHz = 37_000f, muteGroup = 1),
        Voice("DMG Pedal Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_15BIT, 0, 59f, noiseHz = 28_000f, muteGroup = 1),
        Voice("DMG Open Hat", DrumVoice.OPEN_HAT, ChipWaveform.LFSR_15BIT, 0, 198f, noiseHz = 43_690f, muteGroup = 1),
        Voice("DMG Pulse Rim", DrumVoice.RIMSHOT, ChipWaveform.PULSE_12_5, 39, 39f, 8f, 18f),
        Voice("DMG Low Wave Tom", DrumVoice.TOM, ChipWaveform.TRIANGLE_4BIT, 7, 148f, 10f, 40f),
        Voice("DMG High Wave Tom", DrumVoice.TOM, ChipWaveform.TRIANGLE_4BIT, 19, 109f, 7f),
        Voice("DMG Pulse Block", DrumVoice.PERC, ChipWaveform.PULSE_25, 36, 55f, 3f, 21f),
        Voice("DMG Twin Pulse Bell", DrumVoice.COWBELL, ChipWaveform.PULSE_50, 34, 144f),
        Voice("DMG Noise Ghost", DrumVoice.SNARE, ChipWaveform.LFSR_15BIT, 0, 44f, noiseHz = 10_500f),
        Voice("DMG Metallic Shaker", DrumVoice.SHAKER, ChipWaveform.LFSR_7BIT, 0, 86f, noiseHz = 14_500f),
        Voice("DMG Inverted Pulse Clave", DrumVoice.PERC, ChipWaveform.PULSE_75, 45, 43f),
        Voice("DMG Noise Crash", DrumVoice.CYMBAL, ChipWaveform.LFSR_15BIT, 0, 318f, noiseHz = 31_500f)
    )

    private data class NoiseRate(val code: Int, val hz: Float)
    // At the shortest decay, the 15-bit LFSR still needs 15 clocks to produce its first pulse.
    private val noiseRates = (0..13).flatMap { shift ->
        (0..7).map { divisor ->
            val code = (shift shl 4) or divisor
            NoiseRate(code, CLOCK.toFloat() / DmgApu.noisePeriod(code))
        }
    }.filter { it.hz in 1_024f..48_000f }.distinctBy { it.hz }.sortedBy { it.hz }

    private fun noiseIndex(rateHz: Float): Int = noiseRates.indices.minBy { abs(noiseRates[it].hz - rateHz) }

    fun noiseClockHz(rateHz: Float): Float = noiseRates[noiseIndex(rateHz)].hz

    fun stepNoiseClock(rateHz: Float, steps: Int): Float {
        val current = noiseIndex(rateHz)
        val next = (current + steps).coerceIn(noiseRates.indices)
        return if (next == current) rateHz else noiseRates[next].hz
    }

    fun supports(waveform: ChipWaveform): Boolean =
        waveform != ChipWaveform.SID_RING_MOD && waveform != ChipWaveform.DPCM_1BIT

    fun minimumPitch(waveform: ChipWaveform): Float = when {
        waveform.isNoiseOnly -> 28f
        waveform == ChipWaveform.TRIANGLE_4BIT || waveform == ChipWaveform.HYBRID_TRI_LFSR -> 32f
        else -> 64f
    }

    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> = voices.mapIndexed { index, spec ->
        val octave = spec.semitones / 12
        val degree = spec.semitones % 12
        val offset = scale.intervals.minByOrNull { abs(it - degree) } ?: degree
        val midi = (rootNote + octave * 12 + offset).coerceIn(21, 108)
        val patch = ChipDrumPatch(
            voice = spec.role,
            articulation = if (index == 5) VoiceArticulation.PEDAL else VoiceArticulation.STANDARD,
            baseHz = (440.0 * StrictMath.pow(2.0, (midi - 69) / 12.0)).toFloat(),
            decayMs = spec.durationMs * (0.94f + 0.12f * random.nextFloat()),
            waveform = spec.waveform,
            pitchSweepSemi = spec.sweep,
            pitchDecayMs = spec.sweepMs,
            lfsrRateHz = noiseClockHz(spec.noiseHz),
            drive = 0f,
            transientPunch = 0f,
            level = if (spec.name == "DMG Noise Ghost") 0.64f else 0.86f,
            seed = random.nextInt(),
            dmgApu = true
        ).validated()
        KitPad(index, spec.name, ShortArray(0), muteGroup = spec.muteGroup, chipPatch = patch)
    }

    private data class Write(
        val cycle: Int,
        val address: Int,
        val value: Int,
        val waveLevelDelay: Int = 0,
        val onNoisePulse: Boolean = false
    )

    data class KickSweep(val register: Int, val stopCycle: Int)

    fun kickSweep(startPeriod: Int, targetPeriod: Int, sweepCycles: Int): KickSweep? {
        val firstTick = 3 * 8192
        val tickCycles = CLOCK / 128
        var bestPeriod = startPeriod
        var best: KickSweep? = null
        for (shift in 1..7) {
            var period = startPeriod
            var tick = firstTick
            while (tick < sweepCycles) {
                val next = period - (period ushr shift)
                if (next < targetPeriod || next == period) break
                period = next
                tick += tickCycles
            }
            if (period < bestPeriod) {
                bestPeriod = period
                // Writes precede each dot clock. Disable sweep before the tick that would overshoot.
                best = KickSweep(0x18 or shift, minOf(sweepCycles, tick - 1))
            }
        }
        return best
    }

    private fun program(patch: ChipDrumPatch, velocity: Int): List<Write> {
        val writes = ArrayList<Write>()
        val duration = patch.decayMs.toDouble()
        val hasArp = patch.arpSemitones.size > 1
        val arpStepMs = 1000.0 / ((if (patch.tickRateHz > 0f) patch.tickRateHz.coerceIn(15f, 240f).toDouble() else 60.0) / patch.arpTickDiv.coerceIn(1, 4))
        fun write(ms: Double, address: Int, value: Int) {
            writes += Write(toCycles(ms), address, value)
        }

        val hasWave = patch.waveform == ChipWaveform.TRIANGLE_4BIT || patch.waveform == ChipWaveform.HYBRID_TRI_LFSR
        val hasNoise = patch.waveform.isNoiseOnly || patch.waveform == ChipWaveform.HYBRID_TRI_LFSR
        val hasPulse = !hasWave && !hasNoise
        val twin = hasPulse && patch.voice == DrumVoice.COWBELL
        val usePulse2 = hasPulse && patch.voice == DrumVoice.PERC
        val pulseMask = if (!hasPulse) 0 else if (twin) 3 else if (usePulse2) 2 else 1
        val mask = pulseMask or (if (hasWave) 4 else 0) or (if (hasNoise) 8 else 0)
        write(0.0, 0xFF26, 0x80)
        write(0.0, 0xFF24, 0x77)
        write(0.0, 0xFF25, mask or (mask shl 4))

        val volume = (7 + 8 * velocity / 127).coerceIn(1, 15)
        fun envelope(peak: Int, timeMs: Double): Int {
            val ticks = (timeMs * 64 / 1000).toInt().coerceAtLeast(1)
            val pace = (ticks / peak.coerceAtLeast(1)).coerceIn(1, 7)
            return (peak.coerceIn(1, 15) shl 4) or pace
        }

        fun length(maximum: Int, timeMs: Double): Pair<Int, Int> {
            val ticks = ceil(timeMs * 256 / 1000).toInt().coerceAtLeast(1)
            return if (ticks < maximum) maximum - ticks to 0x40 else 0 to 0
        }

        fun periodFor(hz: Double, wave: Boolean): Int {
            val divider = if (wave) 65_536.0 else 131_072.0
            return (2048 - (divider / hz).roundToInt()).coerceIn(0, 2047)
        }

        fun pitch(ms: Double, low: Int, hz: Double, wave: Boolean, control: Int) {
            val period = periodFor(hz, wave)
            write(ms, low, period and 255)
            write(ms, low + 1, (period ushr 8) or control)
        }

        val base = patch.baseHz.toDouble()
        val startingHz = base * StrictMath.pow(2.0, patch.pitchSweepSemi / 12.0)
        val sweepTime = minOf(patch.pitchDecayMs.toDouble(), duration * 0.68)
        fun retune(low: Int, wave: Boolean, ratio: Double, lengthFlag: Int, nativeSweep: KickSweep? = null, noteEndMs: Double = duration) {
            val arp0 = if (hasArp) chipArpOffsetSemis(patch, 0.0) else 0.0
            val initialHz = if (arp0 == 0.0) startingHz else startingHz * StrictMath.pow(2.0, arp0 / 12.0)
            pitch(0.0, low, initialHz * ratio, wave, lengthFlag or 0x80)
            if (!hasArp) {
                if (patch.pitchSweepSemi == 0f) return
                if (nativeSweep != null) {
                    // Keep negate set after using a downward sweep, then land on the tuned note.
                    writes += Write(nativeSweep.stopCycle, 0xFF10, 8)
                    pitch(sweepTime, low, base * ratio, wave, lengthFlag)
                    return
                }
                for (step in 1..6) {
                    val remaining = (6 - step) / 6.0
                    val hz = base * StrictMath.pow(2.0, patch.pitchSweepSemi * remaining * remaining / 12.0)
                    pitch(sweepTime * step / 6, low, hz * ratio, wave, lengthFlag)
                }
                return
            }
            if (patch.pitchSweepSemi != 0f) {
                for (step in 1..6) {
                    val remaining = (6 - step) / 6.0
                    val tMs = sweepTime * step / 6
                    val arpSemi = chipArpOffsetSemis(patch, tMs / 1000.0)
                    val hz = base * StrictMath.pow(2.0, (patch.pitchSweepSemi * remaining * remaining + arpSemi) / 12.0)
                    pitch(tMs, low, hz * ratio, wave, lengthFlag)
                }
            }
            var tick = 1
            while (true) {
                val tMs = tick * arpStepMs
                if (tMs >= noteEndMs) break
                if (patch.pitchSweepSemi == 0f || tMs > sweepTime) {
                    val arpSemi = chipArpOffsetSemis(patch, tMs / 1000.0)
                    val hz = base * StrictMath.pow(2.0, arpSemi / 12.0)
                    pitch(tMs, low, hz * ratio, wave, lengthFlag)
                }
                tick++
            }
        }

        if (hasPulse) {
            val duty = when (patch.waveform) {
                ChipWaveform.PULSE_12_5 -> 0
                ChipWaveform.PULSE_25 -> 1
                ChipWaveform.PULSE_50 -> 2
                else -> 3
            }
            val (lengthValue, lengthFlag) = length(64, duration)
            if (pulseMask and 1 != 0) {
                val sweep = if (!hasArp && patch.voice == DrumVoice.KICK && patch.pitchSweepSemi > 0f) {
                    kickSweep(periodFor(startingHz, false), periodFor(base, false), toCycles(sweepTime))
                } else null
                write(0.0, 0xFF10, sweep?.register ?: 0)
                write(0.0, 0xFF11, (duty shl 6) or lengthValue)
                write(0.0, 0xFF12, envelope(volume, duration))
                retune(0xFF13, false, 1.0, lengthFlag, sweep)
            }
            if (pulseMask and 2 != 0) {
                val ratio = if (twin) 1.47 else 1.0
                write(0.0, 0xFF16, ((if (twin) 1 else duty) shl 6) or lengthValue)
                write(0.0, 0xFF17, envelope(if (twin) (volume * 3 / 4).coerceAtLeast(1) else volume, duration))
                retune(0xFF18, false, ratio, lengthFlag)
            }
        }

        if (hasWave) {
            val isHybridKick = hasNoise && (patch.voice == DrumVoice.KICK || patch.noiseMix < 0.40f)
            val waveDuration = when {
                isHybridKick -> duration * 0.90
                hasNoise -> duration * 0.43
                else -> duration
            }
            // The 256 Hz length tick must not cut off the scheduled NR32 attenuation.
            val (lengthValue, lengthFlag) = length(256, waveDuration + 4.0)
            val searchMs = minOf(4.0, waveDuration * 0.12)
            fun attenuate(ms: Double, level: Int) {
                val start = toCycles(ms - searchMs)
                writes += Write(start, 0xFF1C, level, toCycles(ms) - start)
            }
            val table = waveTable(patch)
            for (index in 0..15) {
                write(0.0, 0xFF30 + index, (table[index * 2] shl 4) or table[index * 2 + 1])
            }
            write(0.0, 0xFF1A, 0x80)
            write(0.0, 0xFF1B, lengthValue)
            write(0.0, 0xFF1C, if (hasNoise && !isHybridKick) 0x40 else 0x20)
            retune(0xFF1D, true, 1.0, lengthFlag, noteEndMs = waveDuration)
            if (!hasNoise || isHybridKick) {
                val firstStep = if (patch.voice == DrumVoice.KICK) 0.58 else 0.40
                attenuate(waveDuration * firstStep, 0x40)
            }
            attenuate(waveDuration * 0.76, 0x60)
            attenuate(waveDuration, 0)
        }

        if (hasNoise && !(hasWave && patch.noiseMix <= 0.001f)) {
            val mode = if (patch.waveform == ChipWaveform.LFSR_7BIT) 8 else 0
            val initialClock = noiseIndex(patch.lfsrRateHz)
            write(0.0, 0xFF22, noiseRates[initialClock].code or mode)
            if (patch.voice == DrumVoice.CYMBAL) {
                write(duration * 0.31, 0xFF22, noiseRates[(initialClock - 2).coerceAtLeast(0)].code or mode)
                write(duration * 0.68, 0xFF22, noiseRates[(initialClock - 5).coerceAtLeast(0)].code or mode)
            }
            val isHybridKick = hasWave && (patch.voice == DrumVoice.KICK || patch.noiseMix < 0.40f)
            val noiseVolume = when {
                isHybridKick -> (volume * (0.35f + 0.85f * patch.noiseMix)).roundToInt().coerceIn(1, 15)
                hasWave -> (volume * (0.65f + 0.48f * patch.noiseMix)).roundToInt().coerceIn(1, 15)
                else -> volume
            }
            val noiseTotalDuration = if (isHybridKick) minOf(duration, 42.0) else duration
            val clap = patch.voice == DrumVoice.CLAP
            val bursts = if (clap) 4 else 1
            // At low NCLK the LFSR can take longer to start than an entire clap burst.
            val tapClock = if (clap) maxOf(initialClock, noiseIndex(16_384f)) else initialClock
            for (burst in 0 until bursts) {
                val start = burst * minOf(9.5, noiseTotalDuration / 6)
                val last = burst == bursts - 1
                val burstDuration = if (last) noiseTotalDuration - start else minOf(4.2, noiseTotalDuration / 10)
                val (lengthValue, lengthFlag) = length(64, burstDuration)
                if (tapClock != initialClock) {
                    write(start, 0xFF22, noiseRates[tapClock].code or mode)
                }
                write(start, 0xFF20, lengthValue)
                val volumeRegister = if (last) envelope(noiseVolume, burstDuration) else (noiseVolume * (burst + 2) / 5) shl 4
                write(start, 0xFF21, volumeRegister)
                write(start, 0xFF23, lengthFlag or 0x80)
                if (last && tapClock != initialClock) {
                    // Start the last burst at the tap rate, then keep its LFSR and switch to the dialled clock.
                    writes += Write(toCycles(start), 0xFF22, noiseRates[initialClock].code or mode, onNoisePulse = true)
                }
                if (!last) {
                    val end = start + burstDuration
                    write(end, 0xFF21, 0x08)
                    write(end, 0xFF23, 0x80)
                }
            }
        }
        return writes.sortedBy { it.cycle }
    }

    private fun waveTable(patch: ChipDrumPatch): IntArray {
        val phaseOffset = ((patch.seed ushr 28) and 3) * (PI / 16)
        return IntArray(32) { index ->
            val phase = index * (2 * PI / 32) + phaseOffset
            val sample = when (patch.voice) {
                DrumVoice.KICK -> 0.84 * StrictMath.sin(phase) + 0.12 * StrictMath.sin(phase * 2.0) + 0.04 * StrictMath.sin(phase * 3.0)
                DrumVoice.TOM -> 0.74 * StrictMath.sin(phase) + 0.18 * StrictMath.sin(phase * 2.0) + 0.08 * StrictMath.sin(phase * 3.0)
                DrumVoice.SNARE -> 0.68 * StrictMath.sin(phase) + 0.32 * StrictMath.sin(phase * 2.0 + PI / 2)
                DrumVoice.COWBELL, DrumVoice.PERC -> 0.68 * StrictMath.sin(phase) + 0.24 * StrictMath.sin(phase * 3.0) + 0.08 * StrictMath.sin(phase * 5.0)
                else -> 2.0 * StrictMath.asin(StrictMath.sin(phase)) / PI
            }
            (7.5 + 7.5 * sample).roundToInt().coerceIn(0, 15)
        }
    }

    private fun toCycles(ms: Double): Int = (ms * CLOCK / 1000).roundToInt()

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray = OfflineFloatAdmission.run {
        val checked = chipCancellation(checkCancelled)
        val rate = OfflineRenderRate.current
        if (velocity <= 0 || patch.level <= 0f) return@run FloatRenderCapture.silence(rate / 10)
        val oversampled = sample(program(patch, velocity.coerceAtMost(127)), toCycles(patch.decayMs + 40.0), checked)
        val master = ExportRateConverter.halfRate(oversampled, 1)
        val pcm = if (rate == MASTER_RATE) master else ExportRateConverter.halfRate(master, 1)
        val gain = patch.level * (0.30f + 0.70f * velocity.coerceAtMost(127) / 127f)
        val attack = (rate * patch.attackMs / 1000f).roundToInt().coerceAtLeast(1)
        val release = rate / 200
        var peak = 0.86f
        for (index in pcm.indices) {
            if ((index and 1023) == 0) checked()
            pcm[index] *= gain * minOf(1f, index.toFloat() / attack, (pcm.lastIndex - index).toFloat() / release)
            peak = maxOf(peak, kotlin.math.abs(pcm[index]))
        }
        val headroom = 0.86f / peak

        if (FloatRenderCapture.nativeOnly()) {
            for (index in pcm.indices) {
                if ((index and 1023) == 0) checked()
                FloatRenderCapture.record((pcm[index] * headroom).toDouble())
            }
            FloatRenderCapture.finishNative(pcm.size, exactLength = true, fadeEnd = false)
            ShortArray(0)
        } else OfflineFloatAdmission.shorts(pcm.size) { index ->
            if ((index and 1023) == 0) checked()
            (pcm[index] * headroom * 32767f).roundToInt().toShort()
        }
    }

    private fun sample(writes: List<Write>, length: Int, checkCancelled: () -> Unit): FloatArray {
        val apu = DmgApu()
        val frames = ((length.toLong() * OVERSAMPLE_RATE + CLOCK - 1) / CLOCK).toInt()
        val pcm = OfflineFloatAdmission.floats(frames)
        var cursor = 0
        var frame = 0
        var remaining = CLOCK
        var charge = 0.0
        var lpf = 0.0
        // 14 kHz one-pole anti-aliasing LPF at CLOCK = 4_194_304 Hz before decimation.
        val lpfStep = 0.020751978859214017
        var accumulator = 0.0
        var waveLevel: Write? = null
        var noiseClock: Write? = null
        for (cycle in 0 until length) {
            if ((cycle and 8191) == 0) checkCancelled()
            while (cursor < writes.size && writes[cursor].cycle == cycle) {
                val write = writes[cursor++]
                if (write.onNoisePulse) {
                    noiseClock = write
                } else if (write.waveLevelDelay == 0) {
                    apu.write(write.address, write.value)
                } else {
                    // NR32 shifts the sample itself. Making the change on a low nibble reduces the step.
                    val nextRetune = writes.subList(cursor, writes.size)
                        .firstOrNull { it.address == 0xFF1D || it.address == 0xFF1E }?.cycle ?: Int.MAX_VALUE
                    val window = minOf(write.waveLevelDelay, (nextRetune - cycle - 1).coerceAtLeast(0))
                    waveLevel = write.copy(cycle = cycle + apu.cyclesToQuietestWaveSample(window))
                }
            }
            val pending = waveLevel
            if (pending != null && pending.cycle == cycle) {
                apu.write(pending.address, pending.value)
                waveLevel = null
            }
            val pendingClock = noiseClock
            if (pendingClock != null && apu.isNoisePulseHigh()) {
                apu.write(pendingClock.address, pendingClock.value)
                noiseClock = null
            }
            val input = apu.monoOutput()
            if (cycle == 0) charge = input
            val filtered = input - charge
            charge = input - filtered * HIGH_PASS_RETENTION
            lpf += (filtered - lpf) * lpfStep
            val span = minOf(OVERSAMPLE_RATE, remaining)
            accumulator += lpf * span
            remaining -= span
            if (remaining == 0) {
                pcm[frame++] = (accumulator / CLOCK).toFloat()
                val rest = OVERSAMPLE_RATE - span
                accumulator = lpf * rest
                remaining = CLOCK - rest
            }
            apu.clock()
        }
        if (frame < frames) pcm[frame] = (accumulator / maxOf(1, CLOCK - remaining)).toFloat()
        checkCancelled()
        return pcm
    }
}
