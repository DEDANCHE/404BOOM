package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

enum class ChipWaveform(val label: String) {
    PULSE_12_5("Pulse 12.5%"),
    PULSE_25("Pulse 25%"),
    PULSE_50("Square 50%"),
    PULSE_75("Pulse 75%"),
    TRIANGLE_4BIT("4-Bit Triangle"),
    LFSR_15BIT("15-Bit LFSR Noise"),
    LFSR_7BIT("7-Bit Metallic LFSR"),
    HYBRID_TRI_LFSR("Triangle + LFSR"),
    SID_RING_MOD("C64 SID Ring-Mod"),
    DPCM_1BIT("1-Bit DPCM Drum");

    val isNoiseOnly: Boolean get() = this == LFSR_15BIT || this == LFSR_7BIT
}

enum class ChipDrumGenre(
    val label: String,
    val shortLabel: String = label,
    val tagline: String = ""
) {
    ANY("Any Chip Style (Wildcard)", "Any Chip", "Surprise cross-console 8-bit roll"),
    ARCADE_ZAP("Arcade 80s Coin & Laser", "Arcade", "Retro coin blocks, laser sweeps, noise explosions & bells"),
    SID_C64("C64 SID 6581 Drum", "C64 SID", "Resonant 6581 filter sweeps, SID ring perc, ghosts & cowbells"),
    CHIP_PHONK("Chip Phonk 8-Bit", "Chip Phonk", "Lo-fi crushed cowbells, DPCM ghosts, 3-bit shakers & crash"),
    DANCEHALL_90S("90s Dancehall Casio / 8-Bit", "90s Dancehall", "Sleng Teng MT-40 square drums, digital sirens, ghosts & yard bells"),
    FOOTWORK_8BIT("Footwork 8-Bit Juke", "8-Bit Juke", "Tight triangle subs, razor 7-bit claps, juke ghosts & claves"),
    GAMEBOY_DMG("Game Boy DMG-01", "Game Boy", "DMG register-driven pulse, wave-table and noise percussion"),
    HYPER_CHIP("Hyperpop Bit-Crush", "Hyper Chip", "Extreme laser sweeps, SID ring perc, hyper ghosts & cowbells"),
    NES_2A03("NES / Famicom 2A03", "NES 2A03", "4-bit triangle kicks, DPCM ghosts, NES claves & 15-bit shakers"),
    MEGA_DRIVE_PSG("Mega Drive PSG NTSC", "MD PSG", "Sega VDP squares, periodic and white noise percussion"),
    YM2149_ATARI("YM2149 / Atari ST PSG", "YM2149", "Buzzy square drums, YM ghosts, 7-bit shakers & woodblocks"),
    SHATTA("Shatta 8-Bit", "Shatta", "Deep triangle kicks and short digital percussion"),
    BELE("Bèlè 8-Bit", "Bèlè", "Tanbou and tibwa PSG voices"),
    GWO_KA("Gwo Ka 8-Bit", "Gwo Ka", "Boula, makè and chacha PSG voices"),
    NES_NTSC("NES 2A03 NTSC", "NES NTSC", "Register-driven triangle, pulse, noise and DMC percussion"),
    SID_6581_PAL("C64 SID 6581 PAL", "SID PAL", "PAL SID pulse, triangle, ring, sync and filtered noise percussion")
}

data class ChipDrumPatch(
    val voice: DrumVoice,
    val baseHz: Float,
    val decayMs: Float,
    val waveform: ChipWaveform = ChipWaveform.PULSE_25,
    val pitchSweepSemi: Float = 0f,       // -24..+42 semitones stepped pitch drop/rise
    val pitchDecayMs: Float = 24f,
    val tickRateHz: Float = 60f,          // 0..240 Hz frame-stepped envelope/pitch clock (0 = continuous)
    val arpSemitones: IntArray = intArrayOf(0), // Frame-stepped arpeggio offsets (e.g. [0, 7, 12])
    val arpTickDiv: Int = 1,              // 1..4 tracker frame divider for arpeggio speed
    val arpMode: Int = 0,                 // 0 = UP, 1 = DOWN, 2 = RANDOM
    val nonLinearDac: Boolean = true,     // NES 2A03 resistor-ladder nonlinear DAC curve
    val dutyCycleEnd: Float = -1f,        // Optional duty morph target (0.125..0.75, <0 = fixed)
    val noiseMix: Float = 0f,             // 0..1 LFSR noise blend for HYBRID_TRI_LFSR / snares
    val lfsrRateHz: Float = 14000f,       // LFSR shift clock frequency (300..48000 Hz)
    val lfsr7Bit: Boolean = false,        // true = 7-bit metallic tonal LFSR, false = 15-bit white LFSR
    val bitDepth: Int = 4,                // 3..8 bit volume / noise DAC and DPCM accumulator resolution; triangle stays 4-bit
    val toneHz: Float = 14000f,
    val resonance: Float = 1.0f,
    val filterEnvSemi: Float = 0f,
    val drive: Float = 0.12f,
    val driveCharacter: DriveCharacter = DriveCharacter.CLEAN,
    val attackMs: Float = 0.4f,
    val transientPunch: Float = 0.15f,
    val level: Float = 0.85f,
    val seed: Int = 404,
    val ringModRatio: Float = 1.4142f,  // 0.25..8.0 tunable SID ring-modulation ratio
    val articulation: VoiceArticulation = VoiceArticulation.STANDARD,
    val sidNonlinearFilter: Boolean = false, // MOS 6581 asymmetric integrator saturation in resonant filter
    val nesProgramVersion: Int = 0,
    val dmgApu: Boolean = false,
    val megaDrivePsg: Boolean = false,
    val sid6581: Boolean = false,
    val sidProgramVersion: Int = 0
) {
    internal val usesRegisterChip: Boolean get() = nesProgramVersion != 0 || dmgApu || megaDrivePsg || sid6581
    internal val usesRefinedSid: Boolean
        get() = sid6581 && sidProgramVersion in Sid6581.REFINED_PROGRAM..Sid6581.CYCLE_TIMED_PROGRAM
    internal val usesCycleTimedSid: Boolean get() = sid6581 && sidProgramVersion == Sid6581.CYCLE_TIMED_PROGRAM
    internal val hasRegisterNoiseBlend: Boolean
        get() = (megaDrivePsg || sid6581) && waveform == ChipWaveform.HYBRID_TRI_LFSR

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ChipDrumPatch) return false
        return voice == other.voice &&
            baseHz == other.baseHz &&
            decayMs == other.decayMs &&
            waveform == other.waveform &&
            pitchSweepSemi == other.pitchSweepSemi &&
            pitchDecayMs == other.pitchDecayMs &&
            tickRateHz == other.tickRateHz &&
            arpSemitones.contentEquals(other.arpSemitones) &&
            arpTickDiv == other.arpTickDiv &&
            arpMode == other.arpMode &&
            nonLinearDac == other.nonLinearDac &&
            dutyCycleEnd == other.dutyCycleEnd &&
            noiseMix == other.noiseMix &&
            lfsrRateHz == other.lfsrRateHz &&
            lfsr7Bit == other.lfsr7Bit &&
            bitDepth == other.bitDepth &&
            toneHz == other.toneHz &&
            resonance == other.resonance &&
            filterEnvSemi == other.filterEnvSemi &&
            drive == other.drive &&
            driveCharacter == other.driveCharacter &&
            attackMs == other.attackMs &&
            transientPunch == other.transientPunch &&
            level == other.level &&
            seed == other.seed &&
            ringModRatio == other.ringModRatio &&
            sidNonlinearFilter == other.sidNonlinearFilter && articulation == other.articulation &&
            nesProgramVersion == other.nesProgramVersion && dmgApu == other.dmgApu &&
            megaDrivePsg == other.megaDrivePsg && sid6581 == other.sid6581 && sidProgramVersion == other.sidProgramVersion
    }

    override fun hashCode(): Int {
        var result = voice.hashCode()
        result = 31 * result + baseHz.hashCode()
        result = 31 * result + decayMs.hashCode()
        result = 31 * result + waveform.hashCode()
        result = 31 * result + pitchSweepSemi.hashCode()
        result = 31 * result + pitchDecayMs.hashCode()
        result = 31 * result + tickRateHz.hashCode()
        result = 31 * result + arpSemitones.contentHashCode()
        result = 31 * result + arpTickDiv
        result = 31 * result + arpMode
        result = 31 * result + nonLinearDac.hashCode()
        result = 31 * result + dutyCycleEnd.hashCode()
        result = 31 * result + noiseMix.hashCode()
        result = 31 * result + lfsrRateHz.hashCode()
        result = 31 * result + lfsr7Bit.hashCode()
        result = 31 * result + bitDepth
        result = 31 * result + toneHz.hashCode()
        result = 31 * result + resonance.hashCode()
        result = 31 * result + filterEnvSemi.hashCode()
        result = 31 * result + drive.hashCode()
        result = 31 * result + driveCharacter.hashCode()
        result = 31 * result + attackMs.hashCode()
        result = 31 * result + transientPunch.hashCode()
        result = 31 * result + level.hashCode()
        result = 31 * result + seed
        result = 31 * result + ringModRatio.hashCode()
        result = 31 * result + sidNonlinearFilter.hashCode()
        result = 31 * result + articulation.hashCode()
        if (nesProgramVersion != 0) result = 31 * result + nesProgramVersion
        if (dmgApu) result = 31 * result + dmgApu.hashCode()
        if (megaDrivePsg) result = 31 * result + megaDrivePsg.hashCode()
        if (sid6581) result = 31 * result + sid6581.hashCode()
        if (sidProgramVersion != 0) result = 31 * result + sidProgramVersion
        return result
    }
}

object ChipDrumSynth {
    const val SAMPLE_RATE = 48000
    private val offlineRate get() = OfflineRenderRate.current

    // Authentic 16-step NES 2A03 4-bit Triangle lookup table (0..15 -> -1.0..+1.0)
    private val TRIANGLE_4BIT_TABLE = DoubleArray(32) { step ->
        val lvl = if (step < 16) 15 - step else step - 16
        (lvl / 7.5) - 1.0
    }

    // Interpolation avoids exp/pow inside continuous pitch and filter-envelope updates.
    private val PITCH_RATIOS = DoubleArray(144 * 16 + 1) { idx ->
        2.0.pow((idx / 16.0 - 60.0) / 12.0)
    }

    private fun semitoneRatio(semi: Double): Double {
        val position = (semi.coerceIn(-60.0, 84.0) + 60.0) * 16.0
        val index = position.toInt().coerceAtMost(PITCH_RATIOS.lastIndex - 1)
        return PITCH_RATIOS[index] + (PITCH_RATIOS[index + 1] - PITCH_RATIOS[index]) * (position - index)
    }

    private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
        (if (isFinite()) this else fallback).coerceIn(min, max)

    fun resolveGenre(genre: ChipDrumGenre, random: Random = Random.Default): ChipDrumGenre {
        if (genre != ChipDrumGenre.ANY) return genre
        val candidates = ChipDrumGenre.entries.filter {
            it != ChipDrumGenre.ANY && it != ChipDrumGenre.NES_NTSC && it != ChipDrumGenre.SID_6581_PAL
        }
        return candidates[random.nextInt(candidates.size)]
    }

    /**
     * Renders an 8-bit chiptune PSG, SID, or 1-bit DPCM percussion patch at adaptive 2x/4x rate.
     */
    fun render(patch: ChipDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = chipCancellation(checkCancelled)
        checked()
        if (patch.dmgApu) return DmgChipKit.render(patch.validated(), velocity, checked)
        if (patch.megaDrivePsg) return MegaDrivePsgKit.render(patch.validated(), velocity, checked)
        if (patch.sid6581) return Sid6581Kit.render(patch.validated(), velocity, checked)
        if (patch.nesProgramVersion != 0) {
            return NesChipKit.render(patch.validated(), velocity, checked)
        }
        if (velocity <= 0 || patch.level <= 0f) {
            checked()
            return FloatRenderCapture.silence(offlineRate / 10)
        }
        val random = FastAudioRng(patch.seed.toLong() xor 0x510E527FADE682D1UL.toLong())
        val clapRandom = FastAudioRng(patch.seed.toLong() xor 0x13198A2E03707344L)
        val baseHz = patch.baseHz.bounded(140f, 28f, 12000f).toDouble()
        val decaySec = patch.decayMs.bounded(160f, 20f, 1200f) / 1000.0
        val sweepSemi = patch.pitchSweepSemi.bounded(0f, -24f, 42f).toDouble()
        val pitchDecaySec = patch.pitchDecayMs.bounded(24f, 2f, 300f) / 1000.0
        val tickRateHz = patch.tickRateHz.bounded(60f, 0f, 240f).toDouble()
        val arpSteps = patch.arpSemitones.take(64).map { it.coerceIn(-24, 36) }.toIntArray().let { if (it.isEmpty()) intArrayOf(0) else it }
        val noiseMix = patch.noiseMix.bounded(0f, 0f, 1f).toDouble()
        val lfsrRateHz = patch.lfsrRateHz.bounded(14000f, 300f, 48000f).toDouble()
        val bitDepth = patch.bitDepth.coerceIn(3, 8)
        val dacLevels = ((1 shl bitDepth) - 1).toDouble()
        val ringModRatio = patch.ringModRatio.bounded(1.4142f, 0.25f, 8.0f).toDouble()

        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.30 + 0.70 * dynamic.pow(1.25)
        val cutoff = patch.toneHz.bounded(14000f, 500f, 18000f) * (0.75 + 0.25 * dynamic)
        val drive = patch.drive.bounded(0f, 0f, 1f).toDouble()
        val attackSeconds = (patch.attackMs.bounded(0.4f, 0.1f, 30f) / 1000.0) *
            (1.0 + (1.0 - dynamic) * 1.2)
        val level = patch.level.bounded(0.85f, 0f, 1f)
        val transientPunch = patch.transientPunch.bounded(0f, -1f, 1f)

        val oversample = if ((patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.35) ||
            patch.waveform == ChipWaveform.SID_RING_MOD ||
            patch.sidNonlinearFilter ||
            patch.voice == DrumVoice.CYMBAL ||
            patch.voice == DrumVoice.COWBELL ||
            abs(sweepSemi) > 16.0
        ) 4 else 2
        val renderRate = offlineRate * oversample

        // RIDE adds a bell whose independent envelope can outlast a short source decay.
        val tailDecay = if (patch.articulation == VoiceArticulation.RIDE)
            maxOf(decaySec, (decaySec * .55).coerceIn(.10, .28)) else decaySec
        val tail = PercussionRenderTail(offlineRate, tailDecay, lastStrikeSeconds = .035, maximumSeconds = 12.0)
        val pcm = FloatRenderCapture.shadow(tail.maxFrames)
        var frames = tail.maxFrames

        val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decaySec)
        val dt = 1.0 / renderRate
        val decayStep = exp(-dt / decaySec.coerceAtLeast(1e-5))
        val pitchStep = exp(-dt / pitchDecaySec.coerceAtLeast(1e-5))
        val isKick = patch.voice == DrumVoice.KICK
        val isTom = patch.voice == DrumVoice.TOM
        val isSnare = patch.voice == DrumVoice.SNARE
        val isCowbell = patch.voice == DrumVoice.COWBELL
        val isClap = patch.voice == DrumVoice.CLAP
        val isHatOrCymbal = patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT || patch.voice == DrumVoice.CYMBAL
        val isHat = patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT
        val isOpenHat = patch.voice == DrumVoice.OPEN_HAT
        val isCymbal = patch.voice == DrumVoice.CYMBAL
        val isShaker = patch.voice == DrumVoice.SHAKER
        val shakerPeakSec = (decaySec * 0.28).coerceAtLeast(0.010)
        val snareBodyStep = exp(-dt / (decaySec * 0.34).coerceIn(0.018, 0.048))
        val openHatFastStep = exp(-dt / 0.022)
        val cymShimmerStep = exp(-dt / (decaySec * 0.42).coerceIn(0.035, 0.16))
        val chipHatHpf = if (isHatOrCymbal || isShaker) {
            val hpfHz = when {
                isShaker -> 3000.0
                isCymbal -> 2400.0
                else -> 3600.0
            }
            ResonantSvf(hpfHz, 0.80, renderRate)
        } else null
        val chipCymAirHpf = if (isCymbal) ResonantSvf(6800.0, 0.85, renderRate) else null
        val chipHatAirHpf = if (isHat) ResonantSvf(8400.0, 0.85, renderRate) else null
        val chipShakerAirHpf = if (isShaker) ResonantSvf(7400.0, 0.95, renderRate) else null
        val chipSnareLfsrHpf = if (isSnare) ResonantSvf(1800.0, 0.75, renderRate) else null
        val chipSnareBodyBpf = if (isSnare) ResonantSvf((baseHz * 6.5).coerceIn(1100.0, 2600.0), 1.35, renderRate) else null
        val chipClapBpf = if (isClap) ResonantSvf(1350.0, 1.65, renderRate) else null
        val chipCowbellHpf = if (isCowbell) ResonantSvf((baseHz * 0.78).coerceIn(320.0, 520.0), 0.75, renderRate) else null
        val chipCowbellBpf = if (isCowbell) ResonantSvf((baseHz * 1.48).coerceIn(680.0, 1850.0), 1.45, renderRate) else null
        val chipRimBlockBpf = if (patch.voice == DrumVoice.RIMSHOT || patch.voice == DrumVoice.PERC) {
            ResonantSvf((baseHz * 2.4).coerceIn(850.0, 3400.0), 1.40, renderRate)
        } else null
        val velDacScale = 0.58 + 0.42 * dynamic
        var ampEnv = 1.0
        var snareBodyEnv = 1.0
        var openHatFastEnv = 1.0
        var cymShimmerEnv = 1.0
        var pitchEnv = 1.0
        var kickPopPhase = 0.0
        var hatClickPhase = 0.0
        var cymPhase1 = 0.0
        var cymPhase2 = 0.0
        val cymBaseToneHz = (baseHz * 5.2).coerceIn(2400.0, 6200.0)
        val hatClickInc = (5400.0 / renderRate).coerceAtMost(0.42)

        // Frame-stepped PSG tick counter (e.g. 50/60 Hz NTSC/PAL or 120 Hz double-speed tracker)
        val samplesPerTick = if (tickRateHz > 0.0) renderRate / tickRateHz else 0.0
        var tickCounter = 0.0
        var arpTickCounter = 0
        val safeArpDiv = patch.arpTickDiv.coerceIn(1, 4)
        val orderedArpSteps = if (patch.arpMode == 1) arpSteps.reversedArray() else arpSteps
        var arpIdx = 0
        var randomArpSemi = orderedArpSteps[0]
        var steppedAmp = 1.0
        var steppedPitchMult = 1.0

        val startDuty = when (patch.waveform) {
            ChipWaveform.PULSE_12_5 -> 0.125
            ChipWaveform.PULSE_25 -> 0.25
            ChipWaveform.PULSE_50 -> 0.50
            ChipWaveform.PULSE_75 -> 0.75
            else -> 0.25
        }
        val endDuty = if (patch.dutyCycleEnd.isFinite() && patch.dutyCycleEnd > 0f) {
            patch.dutyCycleEnd.coerceIn(0.05f, 0.95f).toDouble()
        } else {
            startDuty
        }

        var oscPhase = 0.0 // Normalized 0.0..1.0 phase accumulator
        var ringPhase = 0.0
        var steppedDuty = startDuty
        var smoothDuty = startDuty
        var smoothAmp = 1.0
        val dutySlew = 1.0 - exp(-dt / .001)
        val ampSlew = 1.0 - exp(-dt / .00035)
        val filterEnvSemi = patch.filterEnvSemi.bounded(0f, -36f, 48f).toDouble()
        val initialSvfCutoff = if (filterEnvSemi != 0.0) {
            (cutoff * semitoneRatio(filterEnvSemi)).coerceIn(180.0, 17500.0)
        } else cutoff
        var targetSvfCutoff = initialSvfCutoff
        var smoothSvfCutoff = initialSvfCutoff
        var lastSvfCutoff = initialSvfCutoff
        val filterSlew = 1.0 - exp(-(dt * oversample) / 0.0012)
        var lfsr15Reg = (patch.seed and 0x7FFE) or 1
        var lfsr7Reg = (patch.seed and 0x7E) or 1
        var lfsrPhase = 0.0
        var lfsrOut = 1.0

        // 1-bit DPCM delta-modulation state
        var dpcmPhase = 0.0
        val dpcmClockStep = lfsrRateHz.coerceIn(4000.0, 33144.0) / renderRate
        var dpcmAccum = 0.0
        val dpcmDeltaStep = 2.0 / dacLevels

        val useNonlinearSid = patch.sidNonlinearFilter
        val resonantSvf = ResonantSvf(initialSvfCutoff, patch.resonance.bounded(0.707f, 0.5f, 8.0f).toDouble(), renderRate, sidNonlinear = useNonlinearSid)

        val postChain = PostChainProcessor(
            drive = drive,
            driveCharacter = patch.driveCharacter,
            vintageMode = VintageMode.CLEAN_16BIT,
            filterType = AntiAliasFilter.BUTTERWORTH_IIR,
            sampleRate = offlineRate,
            oversample = oversample,
            subProtect = (isKick && drive > 0.0),
            subCutoffHz = 95.0,
            dcCutoffHz = 4.0,
            applyVintageQuantize = false
        ).apply { outputHeadroom = 0.60 }

        // Seeded multi-burst clap timing for 8-bit burst claps
        val clapBurstStart = DoubleArray(4) { b ->
            if (isClap && b > 0) (b * 0.011 + clapRandom.nextDouble(-0.0015, 0.0015)).coerceAtLeast(0.0) else b * 0.011
        }
        val clapBurstEnv = DoubleArray(4)
        val clapBurstStarted = BooleanArray(4)
        val clapBurstStep = exp(-dt / 0.0042)

        val noiseOnly = patch.waveform.isNoiseOnly
        val fixedArpMult = semitoneRatio(orderedArpSteps[0].toDouble())
        val needsRing = patch.waveform == ChipWaveform.SID_RING_MOD ||
            (isCowbell && patch.waveform in setOf(ChipWaveform.PULSE_12_5, ChipWaveform.PULSE_25, ChipWaveform.PULSE_50, ChipWaveform.PULSE_75))
        // C64 SID wavetable drum routine ($81 noise -> $41/$15 tone on frame 0)
        val useSidWaveTableSnap = (patch.waveform == ChipWaveform.SID_RING_MOD || useNonlinearSid) &&
            (isKick || isTom || isSnare || patch.voice == DrumVoice.PERC)
        val needsLfsr = noiseOnly || noiseMix > 0.0 || useSidWaveTableSnap
        val carrierLimit = if (needsRing) 20000.0 / maxOf(1.0, ringModRatio) else 20000.0
        for (i in 0 until tail.maxFrames * oversample) {
            if (i % 1024 == 0) checked()
            val t = i * dt

            // Update stepped PSG frame registers (pitch sweep, arpeggio table, stepped volume)
            if (samplesPerTick > 0.0) {
                if (tickCounter <= 0.0) {
                    tickCounter += samplesPerTick
                    if (patch.arpMode == 2 && arpTickCounter == 0) {
                        randomArpSemi = arpSteps[((random.nextLong() ushr 1) % arpSteps.size).toInt()]
                    }
                    val arpSemi = if (patch.arpMode == 2) randomArpSemi else orderedArpSteps[arpIdx % orderedArpSteps.size]
                    val arpMult = semitoneRatio(arpSemi.toDouble())
                    val sweepMult = if (sweepSemi != 0.0) semitoneRatio(sweepSemi * pitchEnv) else 1.0
                    steppedPitchMult = sweepMult * arpMult
                    // Quantize envelope: linear N-bit DAC (NES 2A03 / DMG) vs logarithmic 2 dB/step PSG attenuator (YM2149 / SN76489)
                    steppedAmp = if (patch.nonLinearDac) {
                        ((ampEnv * velDacScale) * dacLevels).roundToInt().coerceIn(0, dacLevels.toInt()) / (dacLevels * velDacScale)
                    } else {
                        val eff = ampEnv * velDacScale
                        val dbRange = dacLevels * 2.0
                        if (eff <= 1e-4) {
                            0.0
                        } else {
                            val attenDb = (-20.0 * log10(eff)).coerceIn(0.0, dbRange)
                            val stepIdx = (attenDb / 2.0).roundToInt().coerceIn(0, dacLevels.toInt())
                            if (stepIdx >= dacLevels.toInt()) 0.0 else (10.0.pow(-(stepIdx * 2.0) / 20.0) / velDacScale).coerceIn(0.0, 1.0)
                        }
                    }
                    steppedDuty = startDuty + (endDuty - startDuty) * (1.0 - ampEnv)
                    if (filterEnvSemi != 0.0) {
                        targetSvfCutoff = (cutoff * semitoneRatio(filterEnvSemi * ampEnv)).coerceIn(180.0, 17500.0)
                    }
                    arpTickCounter++
                    if (arpTickCounter >= safeArpDiv) {
                        arpTickCounter = 0
                        arpIdx++
                    }
                }
                tickCounter -= 1.0
            } else {
                val arpMult = fixedArpMult
                val sweepMult = if (sweepSemi != 0.0) semitoneRatio(sweepSemi * pitchEnv) else 1.0
                steppedPitchMult = sweepMult * arpMult
                steppedAmp = ampEnv
                steppedDuty = startDuty + (endDuty - startDuty) * (1.0 - ampEnv)
                if (i % oversample == 0 && filterEnvSemi != 0.0) {
                    targetSvfCutoff = (cutoff * semitoneRatio(filterEnvSemi * ampEnv)).coerceIn(180.0, 17500.0)
                }
            }
            // RC-smoothed SVF cutoff prevents resonant 6581 zipper pops on stepped 60/120 Hz frames
            if (filterEnvSemi != 0.0 && i % oversample == 0) {
                smoothSvfCutoff += filterSlew * (targetSvfCutoff - smoothSvfCutoff)
                if (abs(smoothSvfCutoff - lastSvfCutoff) > 2.0) {
                    resonantSvf.setCutoff(smoothSvfCutoff)
                    lastSvfCutoff = smoothSvfCutoff
                }
            }

            val instHz = (baseHz * steppedPitchMult).coerceIn(24.0, carrierLimit)
            val phaseInc = instHz / renderRate
            if (!noiseOnly) {
                oscPhase += phaseInc
                if (oscPhase >= 1.0) oscPhase -= 1.0
            }
            val ringInc = if (needsRing) phaseInc * ringModRatio else 0.0
            if (needsRing) {
                ringPhase += ringInc
                if (ringPhase >= 1.0) ringPhase -= 1.0
            }

            // Clock-divided LFSR noise shift register with fractional sub-sample transition anti-aliasing
            val lfsrPitchMult = if (noiseOnly) {
                steppedPitchMult
            } else if (isSnare && sweepSemi != 0.0) {
                (1.0 + 0.35 * (steppedPitchMult - 1.0)).coerceIn(0.5, 2.5)
            } else 1.0
            val lfsrStep = if (needsLfsr) (lfsrRateHz * lfsrPitchMult)
                .coerceIn(300.0, 48000.0) / renderRate else 0.0
            lfsrPhase += lfsrStep
            val lfsrSample = if (needsLfsr && lfsrPhase >= 1.0) {
                val prevLfsr = lfsrOut
                lfsrPhase -= 1.0
                if (patch.waveform == ChipWaveform.LFSR_7BIT || (patch.waveform != ChipWaveform.LFSR_15BIT && patch.lfsr7Bit)) {
                    val b0 = lfsr7Reg and 1
                    val b6 = (lfsr7Reg shr 6) and 1
                    lfsr7Reg = ((lfsr7Reg shr 1) or ((b0 xor b6) shl 6)) and 0x7F
                    lfsrOut = if ((lfsr7Reg and 1) == 0) 1.0 else -1.0
                } else {
                    val b0 = lfsr15Reg and 1
                    val b1 = (lfsr15Reg shr 1) and 1
                    lfsr15Reg = ((lfsr15Reg shr 1) or ((b0 xor b1) shl 14)) and 0x7FFF
                    lfsrOut = if ((lfsr15Reg and 1) == 0) 1.0 else -1.0
                }
                val frac = if (lfsrStep > 1e-9) (lfsrPhase / lfsrStep).coerceIn(0.0, 1.0) else 1.0
                prevLfsr * (1.0 - frac) + lfsrOut * frac
            } else {
                lfsrOut
            }

            // Console RC de-click slew keeps discrete 60/120 Hz tracker staircase steps crisp without Nyquist zipper clicks
            smoothAmp += ampSlew * (steppedAmp - smoothAmp)
            val envAmp = if (samplesPerTick > 0.0) smoothAmp else steppedAmp

            val activeEnv = if (isClap) {
                var bursts = 0.0
                for (b in 0..3) {
                    if (t >= clapBurstStart[b]) {
                        if (!clapBurstStarted[b]) { clapBurstStarted[b] = true; clapBurstEnv[b] = 1.0 }
                        bursts += clapBurstEnv[b] * 0.72
                        clapBurstEnv[b] *= clapBurstStep
                    }
                }
                minOf(bursts + if (t >= clapBurstStart[3]) 0.45 * envAmp else 0.0, 1.15)
            } else {
                envAmp
            }

            val previousDuty = smoothDuty
            smoothDuty += dutySlew * (steppedDuty - smoothDuty)
            val curDuty = smoothDuty
            val dutyChange = curDuty - previousDuty

            // Famitracker / LSDJ Frame-0 Kick/Tom Pulse Pop + C64 SID Wavetable ($81->$41) Noise Snap + Hat Stick Click
            val trackerKickPop = if ((isKick || isTom) && sweepSemi > 6.0 && t < 0.0038) {
                val popRatio = 1.0 - (t / 0.0038)
                val popHz = 420.0 + 1450.0 * popRatio * popRatio
                val popInc = (popHz / renderRate).coerceAtMost(0.42)
                kickPopPhase = (kickPopPhase + popInc).let { if (it >= 1.0) it - 1.0 else it }
                chipPulse(kickPopPhase, popInc, 0.25) * sin(PI * (t / 0.0038)) * 0.18 * dynamic
            } else 0.0
            val sidWaveSnap = if (useSidWaveTableSnap && t < 0.0045) {
                lfsrSample * (1.0 - t / 0.0045) * 0.22 * dynamic * activeEnv
            } else 0.0
            val hatStickClick = if (isHat && patch.articulation != VoiceArticulation.PEDAL && t < 0.0022) {
                hatClickPhase = (hatClickPhase + hatClickInc).let { if (it >= 1.0) it - 1.0 else it }
                chipPulse(hatClickPhase, hatClickInc, 0.25) * sin(PI * (t / 0.0022)) * 0.14 * dynamic
            } else 0.0
            val cymMetallicShimmer = if (isCymbal && noiseOnly && cymShimmerEnv > 1e-4) {
                val cymHz = (cymBaseToneHz * steppedPitchMult).coerceIn(1400.0, 12500.0)
                val cymInc1 = (cymHz / renderRate).coerceAtMost(0.42)
                val cymInc2 = ((cymHz * 1.4815) / renderRate).coerceAtMost(0.44)
                cymPhase1 += cymInc1
                if (cymPhase1 >= 1.0) cymPhase1 -= 1.0
                cymPhase2 += cymInc2
                if (cymPhase2 >= 1.0) cymPhase2 -= 1.0
                val p1 = chipPulse(cymPhase1, cymInc1, 0.25)
                val p2 = chipPulse(cymPhase2, cymInc2, 0.50)
                val rawShim = (p1 * p2) * cymShimmerEnv * 0.24
                ((rawShim * dacLevels).roundToInt() / dacLevels)
            } else 0.0

            // Quantize non-BLEP stepped waveforms to N-bit DAC while keeping PolyBLEP pulse edges anti-aliased
            val chipSignal = (when (patch.waveform) {
                ChipWaveform.PULSE_12_5, ChipWaveform.PULSE_25, ChipWaveform.PULSE_50, ChipWaveform.PULSE_75 -> {
                    val p1 = chipPulse(oscPhase, phaseInc, curDuty, dutyChange)
                    val pulse = if (isCowbell) {
                        val p2 = chipPulse(ringPhase, ringInc, curDuty, dutyChange)
                        val interMod = p1 * p2 * 0.22
                        (p1 * 0.52 + p2 * 0.48 + interMod) * activeEnv
                    } else {
                        p1 * (if (isSnare) (snareBodyEnv * 0.72 + activeEnv * 0.28) else activeEnv)
                    }
                    if (noiseMix > 0.0) {
                        val rawNoise = ((lfsrSample * activeEnv * dacLevels).roundToInt() / dacLevels)
                        val qNoise = if (chipSnareLfsrHpf != null && chipSnareBodyBpf != null) {
                            chipSnareLfsrHpf.processHighPass(rawNoise) * 0.68 + chipSnareBodyBpf.processBandPass(rawNoise) * 0.52
                        } else rawNoise
                        pulse * (1.0 - noiseMix * 0.45) + qNoise * noiseMix
                    } else {
                        pulse
                    }
                }
                ChipWaveform.TRIANGLE_4BIT -> {
                    val tri = chipTriangle4Bit(oscPhase, phaseInc, TRIANGLE_4BIT_TABLE)
                    // NES 2A03 Linear-Counter sub hold curve keeps 4-bit triangle kicks fat and blocky
                    val triEnv = if ((isKick || isTom) && activeEnv > 0.0) activeEnv.pow(0.72) else activeEnv
                    tri * triEnv
                }
                ChipWaveform.LFSR_15BIT, ChipWaveform.LFSR_7BIT -> {
                    val envEff = when {
                        isShaker -> {
                            val x = t / shakerPeakSec
                            val swell = if (x > 0.0) x * (0.35 + 0.65 * sqrt(x)) * exp(1.35 * (1.0 - x)) else 0.0
                            (swell.coerceIn(0.0, 1.0) * (0.55 + 0.45 * activeEnv)).coerceIn(0.0, 1.0)
                        }
                        isOpenHat -> openHatFastEnv * 0.28 + activeEnv * 0.72
                        else -> activeEnv
                    }
                    val qLfsr = ((lfsrSample * envEff * dacLevels).roundToInt() / dacLevels)
                    if (isCymbal) qLfsr * 0.86 + cymMetallicShimmer else qLfsr
                }
                ChipWaveform.HYBRID_TRI_LFSR -> {
                    // NES/DMG snare: fast-decaying 4-bit triangle shell thump + box formant + high-passed LFSR wire tail
                    val bodyEnv = if (isSnare) snareBodyEnv else activeEnv
                    val tri = chipTriangle4Bit(oscPhase, phaseInc, TRIANGLE_4BIT_TABLE) * bodyEnv
                    val rawLfsr = ((lfsrSample * activeEnv * dacLevels).roundToInt() / dacLevels)
                    val qLfsr = if (chipSnareLfsrHpf != null && chipSnareBodyBpf != null) {
                        chipSnareLfsrHpf.processHighPass(rawLfsr) * 0.72 + chipSnareBodyBpf.processBandPass(rawLfsr) * 0.48
                    } else rawLfsr
                    tri * (1.0 - noiseMix * 0.42) + qLfsr * noiseMix * 1.12
                }
                ChipWaveform.SID_RING_MOD -> {
                    // Authentic MOS 6581/8580 12-bit triangle blended with 4-bit step grit * ring-mod MSB pulse
                    val sidTri12 = SynthAudioCommon.bandLimitedTriangle(oscPhase, phaseInc.coerceIn(1e-7, 0.44))
                    val tri4 = chipTriangle4Bit(oscPhase, phaseInc, TRIANGLE_4BIT_TABLE)
                    val carrierTri = sidTri12 * 0.68 + tri4 * 0.32
                    val ringMod = chipPulse(ringPhase, ringInc, 0.5)
                    val ringSig = (carrierTri * ringMod) * activeEnv
                    if (noiseMix > 0.0 && (isSnare || isClap || isHatOrCymbal)) {
                        val rawNoise = ((lfsrSample * activeEnv * dacLevels).roundToInt() / dacLevels)
                        val qNoise = if (chipSnareLfsrHpf != null && chipSnareBodyBpf != null) {
                            chipSnareLfsrHpf.processHighPass(rawNoise) * 0.68 + chipSnareBodyBpf.processBandPass(rawNoise) * 0.52
                        } else rawNoise
                        ringSig * (1.0 - noiseMix * 0.45) + qNoise * noiseMix
                    } else {
                        ringSig
                    }
                }
                ChipWaveform.DPCM_1BIT -> {
                    dpcmPhase += dpcmClockStep
                    if (dpcmPhase >= 1.0) {
                        dpcmPhase -= floor(dpcmPhase)
                        // Sunsoft / Konami NES 2A03 DMC drum source: fundamental + 2nd harmonic shell + transient punch
                        val bodyScale = if (isSnare) (snareBodyEnv * 0.78 + 0.22) else 1.0
                        val drumSrc = (sin(2.0 * PI * oscPhase) +
                            0.26 * sin(4.0 * PI * oscPhase) +
                            0.32 * sin(6.0 * PI * oscPhase) * pitchEnv) * bodyScale
                        val target = (drumSrc * (0.64 + 0.14 * dynamic)) * (1.0 - noiseMix * 0.5) + lfsrSample * noiseMix * 0.8
                        dpcmAccum = if (target >= dpcmAccum) {
                            (dpcmAccum + dpcmDeltaStep).coerceAtMost(1.0)
                        } else {
                            (dpcmAccum - dpcmDeltaStep).coerceAtLeast(-1.0)
                        }
                    }
                    val dpcmSig = dpcmAccum * activeEnv
                    if (isSnare && noiseMix > 0.0 && chipSnareLfsrHpf != null && chipSnareBodyBpf != null) {
                        dpcmSig * 0.62 + (chipSnareLfsrHpf.processHighPass(dpcmSig) * 0.34 + chipSnareBodyBpf.processBandPass(dpcmSig) * 0.28)
                    } else {
                        dpcmSig
                    }
                }
            } + trackerKickPop + sidWaveSnap + hatStickClick).coerceIn(-1.25, 1.25)

            // Hardware-calibrated NES 2A03 / DMG resistor-ladder nonlinear DAC curve
            val dacShaped = if (patch.nonLinearDac) {
                chipNonlinearDac(chipSignal)
            } else {
                chipSignal
            }

            val voiceFiltered = when {
                chipHatHpf != null -> {
                    val hp = chipHatHpf.processHighPass(dacShaped)
                    when {
                        chipShakerAirHpf != null -> (hp * 0.92 + chipShakerAirHpf.processHighPass(hp) * 0.36) * 1.24
                        chipCymAirHpf != null -> (hp * 0.88 + chipCymAirHpf.processHighPass(hp) * 0.32) * 1.18
                        chipHatAirHpf != null -> (hp * 0.90 + chipHatAirHpf.processHighPass(hp) * 0.28) * 1.16
                        else -> hp * 1.22
                    }
                }
                chipCowbellHpf != null -> {
                    val hp = chipCowbellHpf.processHighPass(dacShaped)
                    val bp = chipCowbellBpf?.processBandPass(hp) ?: hp
                    hp * 0.62 + bp * 0.68
                }
                chipClapBpf != null -> chipClapBpf.processBandPass(dacShaped) * 0.76 + dacShaped * 0.48
                chipRimBlockBpf != null -> chipRimBlockBpf.processBandPass(dacShaped) * 0.46 + dacShaped * 0.72
                else -> dacShaped
            }

            val filterOutput = resonantSvf.process(voiceFiltered)

            val frame = i / oversample
            val attack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * (t / attackSeconds))) else 1.0
            val release = tail.fade(frame)
            val punch = SynthAudioCommon.transientMultiplier(t, transientPunch, 0.015, 0f)
            if (postChain.step(i, voiceRefinement.process(filterOutput, t, instHz.toDouble()), attack * release * level * velGain * punch)) {
                val limited = postChain.outputSample
                if (pcm.isNotEmpty()) pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                if (tail.shouldStop(frame, pcm.getOrElse(frame) { 0.toShort() })) { frames = frame + 1; break }
            }

            ampEnv *= decayStep
            if (isSnare) snareBodyEnv *= snareBodyStep
            if (isOpenHat) openHatFastEnv *= openHatFastStep
            if (isCymbal) cymShimmerEnv *= cymShimmerStep
            pitchEnv *= pitchStep
        }

        val result = if (FloatRenderCapture.nativeOnly()) {
            FloatRenderCapture.finishNative(frames)
            ShortArray(0)
        } else tail.finish(pcm, frames)
        checked()
        return result
    }

    /**
     * Generates a console-calibrated 16-pad 8-bit Chiptune PSG & LFSR drum/percussion kit tailored to [genre], [rootNote], and [scale].
     */
    fun generateRandomChipKit(
        genre: ChipDrumGenre = ChipDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = chipCancellation(checkCancelled)
        checked()
        val targetGenre = resolveGenre(genre, random)
        val registerPads = when (targetGenre) {
            ChipDrumGenre.NES_NTSC -> NesChipKit.patches(rootNote, scale, random)
            ChipDrumGenre.GAMEBOY_DMG -> DmgChipKit.patches(rootNote, scale, random)
            ChipDrumGenre.MEGA_DRIVE_PSG -> MegaDrivePsgKit.patches(rootNote, scale, random)
            ChipDrumGenre.SID_6581_PAL -> Sid6581Kit.patches(rootNote, scale, random)
            else -> null
        }
        if (registerPads != null) {
            return AudioRenderWorkers.mapIndexed(registerPads) { index, pad ->
                checked()
                if (index in activePadIndices) pad.copy(pcm = render(pad.chipPatch!!, checkCancelled = checked))
                else pad
            }
        }
        if (targetGenre == ChipDrumGenre.BELE || targetGenre == ChipDrumGenre.GWO_KA) {
            val kitTuneMult = CaribbeanVoicing.semiJitter(CaribbeanVoicing.rootMultiplier(rootNote), 0.8, random)
            val caribbeanPads = CaribbeanVoicing.specs(targetGenre == ChipDrumGenre.BELE).mapIndexed { index, spec ->
                checked()
                val patch = ChipDrumPatch(
                    voice = when (spec.kind) { 0 -> DrumVoice.TOM; 1 -> DrumVoice.PERC; else -> DrumVoice.SHAKER },
                    baseHz = CaribbeanVoicing.semiJitter(spec.hz * kitTuneMult, 1.3, random),
                    decayMs = CaribbeanVoicing.jitter(spec.decay, 0.22, random),
                    waveform = when (spec.kind) { 0 -> ChipWaveform.HYBRID_TRI_LFSR; 1 -> ChipWaveform.PULSE_12_5; else -> ChipWaveform.LFSR_15BIT },
                    dutyCycleEnd = if (spec.kind == 1) 0.375f else -1f,
                    pitchSweepSemi = when (spec.kind) {
                        0 -> if (spec.stroke == 3) CaribbeanVoicing.range(6.5, 11.5, random) else CaribbeanVoicing.range(2.2, 6.0, random)
                        1 -> CaribbeanVoicing.range(2.0, 5.0, random)
                        else -> 0f
                    },
                    pitchDecayMs = if (spec.kind == 1) 8f else CaribbeanVoicing.jitter(18f, 0.25, random),
                    tickRateHz = if (random.nextBoolean()) 120f else 60f,
                    noiseMix = if (spec.kind == 0) {
                        if (spec.stroke == 1) CaribbeanVoicing.range(0.30, 0.56, random) else CaribbeanVoicing.range(0.08, 0.22, random)
                    } else 0f,
                    lfsrRateHz = CaribbeanVoicing.jitter(if (spec.kind == 2) 19000f else 8500f, 0.18, random),
                    bitDepth = random.nextInt(4, 7),
                    toneHz = CaribbeanVoicing.jitter(if (spec.kind == 0) 2600f else 8500f, 0.22, random),
                    attackMs = if (spec.kind == 2) CaribbeanVoicing.range(6.0, 12.0, random) else 0.4f,
                    transientPunch = if (spec.stroke == 1) CaribbeanVoicing.range(0.50, 0.80, random) else CaribbeanVoicing.range(0.16, 0.40, random),
                    articulation = when {
                        spec.kind == 2 -> if (spec.stroke == 2) VoiceArticulation.BACKWARD else VoiceArticulation.FORWARD
                        spec.stroke == 1 -> VoiceArticulation.SLAP
                        spec.stroke == 2 -> VoiceArticulation.MUTED
                        else -> VoiceArticulation.STANDARD
                    },
                    seed = random.nextInt(1, Int.MAX_VALUE)
                ).validated()
                KitPad(index, spec.name, ShortArray(0), chipPatch = patch)
            }
            val renderCarib: (Int, KitPad) -> KitPad = { _, pad ->
                checked()
                if (pad.padIndex in activePadIndices) pad.copy(pcm = render(pad.chipPatch!!, checkCancelled = checked)) else pad
            }
            val caribCount = caribbeanPads.count { it.padIndex in activePadIndices }
            return if (caribCount >= 4) AudioRenderWorkers.mapIndexed(caribbeanPads, renderCarib) else caribbeanPads.mapIndexed(renderCarib)
        }
        val pads = ArrayList<KitPad>(16)

        val tickRate = when (targetGenre) {
            ChipDrumGenre.HYPER_CHIP, ChipDrumGenre.FOOTWORK_8BIT -> 120f
            else -> 60f
        }
        val useSidResonance = targetGenre in setOf(ChipDrumGenre.SID_C64, ChipDrumGenre.HYPER_CHIP)
        val useNonlinearDac = targetGenre != ChipDrumGenre.YM2149_ATARI
        val driveChar = when (targetGenre) {
            ChipDrumGenre.CHIP_PHONK, ChipDrumGenre.HYPER_CHIP -> DriveCharacter.WAVEFOLD
            ChipDrumGenre.SID_C64 -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }

        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFF).toInt()

        // Pad 01: Key-Locked 4-Bit Triangle / DPCM / Square Sub Kick
        val subKickMidi = MusicalScale.subKickMidiNote(36 + Math.floorMod(rootNote, 12))
        val subKickBaseHz = Sub808Synth.noteToHz(subKickMidi).toFloat()
        val kick1 = ChipDrumPatch(
            voice = DrumVoice.KICK,
            baseHz = subKickBaseHz,
            decayMs = when (targetGenre) {
                ChipDrumGenre.FOOTWORK_8BIT -> random.nextDouble(110.0, 145.0).toFloat()
                else -> random.nextDouble(145.0, 260.0).toFloat()
            },
            waveform = when (targetGenre) {
                ChipDrumGenre.YM2149_ATARI, ChipDrumGenre.DANCEHALL_90S -> ChipWaveform.PULSE_50
                ChipDrumGenre.ARCADE_ZAP -> ChipWaveform.PULSE_25
                ChipDrumGenre.CHIP_PHONK -> ChipWaveform.DPCM_1BIT
                else -> ChipWaveform.TRIANGLE_4BIT
            },
            dutyCycleEnd = when (targetGenre) {
                ChipDrumGenre.DANCEHALL_90S -> 0.25f
                ChipDrumGenre.ARCADE_ZAP -> 0.125f
                else -> 0.50f
            },
            pitchSweepSemi = when (targetGenre) {
                ChipDrumGenre.HYPER_CHIP -> random.nextDouble(28.0, 38.0).toFloat()
                ChipDrumGenre.ARCADE_ZAP -> random.nextDouble(26.0, 34.0).toFloat()
                else -> random.nextDouble(18.0, 28.0).toFloat()
            },
            pitchDecayMs = random.nextDouble(18.0, 32.0).toFloat(),
            tickRateHz = if (targetGenre == ChipDrumGenre.NES_2A03) 60f else 120f,
            lfsrRateHz = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 22050f else 14000f,
            bitDepth = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 3 else 4,
            toneHz = when (targetGenre) {
                ChipDrumGenre.SID_C64 -> random.nextDouble(2100.0, 2800.0).toFloat()
                ChipDrumGenre.HYPER_CHIP -> 3600f
                else -> 6500f
            },
            resonance = if (useSidResonance) 2.8f else 1.0f,
            filterEnvSemi = when (targetGenre) {
                ChipDrumGenre.SID_C64 -> 24f
                ChipDrumGenre.HYPER_CHIP -> 20f
                else -> 0f
            },
            drive = when (targetGenre) {
                ChipDrumGenre.CHIP_PHONK -> 0.48f
                ChipDrumGenre.HYPER_CHIP -> 0.42f
                else -> 0.16f
            },
            driveCharacter = driveChar,
            transientPunch = 0.25f,
            nonLinearDac = useNonlinearDac,
            sidNonlinearFilter = (targetGenre == ChipDrumGenre.SID_C64),
            seed = nextSeed()
        ).validated()
        val kick1Label = (when (kick1.waveform) {
            ChipWaveform.DPCM_1BIT -> "DPCM "
            ChipWaveform.TRIANGLE_4BIT -> "TriKick "
            else -> "PulseKick "
        }) + Sub808Synth.noteName(subKickMidi)
        pads.add(KitPad(0, kick1Label, ShortArray(0), muteGroup = 0, chipPatch = kick1))

        // Pad 02: Pulse-Sweep / NES DMC Punch Kick (scale-locked to 5th sub degree)
        val kick2 = ChipDrumPatch(
            voice = DrumVoice.KICK,
            baseHz = percussionScaleHz(scale.fifthNote(subKickMidi), subKickMidi, scale, 50f, 84f),
            decayMs = random.nextDouble(110.0, 195.0).toFloat(),
            waveform = when (targetGenre) {
                ChipDrumGenre.NES_2A03 -> ChipWaveform.DPCM_1BIT
                else -> if (random.nextBoolean()) ChipWaveform.PULSE_25 else ChipWaveform.PULSE_12_5
            },
            dutyCycleEnd = 0.50f,
            pitchSweepSemi = if (targetGenre in setOf(ChipDrumGenre.ARCADE_ZAP, ChipDrumGenre.HYPER_CHIP, ChipDrumGenre.DANCEHALL_90S)) 36f else 26f,
            pitchDecayMs = random.nextDouble(14.0, 26.0).toFloat(),
            tickRateHz = if (targetGenre == ChipDrumGenre.YM2149_ATARI) 120f else tickRate,
            lfsrRateHz = if (targetGenre == ChipDrumGenre.NES_2A03) random.nextDouble(22000.0, 31000.0).toFloat() else 14000f,
            bitDepth = 4,
            toneHz = if (targetGenre == ChipDrumGenre.SID_C64) 2800f else 8500f,
            resonance = if (useSidResonance) 2.6f else 1.0f,
            filterEnvSemi = if (targetGenre == ChipDrumGenre.SID_C64) 20f else 0f,
            drive = 0.24f,
            driveCharacter = driveChar,
            nonLinearDac = useNonlinearDac,
            sidNonlinearFilter = (targetGenre == ChipDrumGenre.SID_C64),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(1, if (kick2.waveform == ChipWaveform.DPCM_1BIT) "DPCM Punch Kk" else "Pulse Sweep Kk", ShortArray(0), muteGroup = 0, chipPatch = kick2))

        // Pad 03: LFSR Noise + Console Body Snare
        val snare = ChipDrumPatch(
            voice = DrumVoice.SNARE,
            baseHz = random.nextDouble(175.0, 240.0).toFloat(),
            decayMs = random.nextDouble(110.0, 185.0).toFloat(),
            waveform = when (targetGenre) {
                ChipDrumGenre.YM2149_ATARI -> ChipWaveform.PULSE_50
                ChipDrumGenre.DANCEHALL_90S -> ChipWaveform.PULSE_25
                else -> ChipWaveform.HYBRID_TRI_LFSR
            },
            pitchSweepSemi = 12f,
            pitchDecayMs = 14f,
            tickRateHz = if (targetGenre == ChipDrumGenre.YM2149_ATARI) 120f else tickRate,
            noiseMix = random.nextDouble(0.58, 0.82).toFloat(),
            lfsrRateHz = when (targetGenre) {
                ChipDrumGenre.DANCEHALL_90S -> 18500f
                else -> 16500f
            },
            lfsr7Bit = targetGenre == ChipDrumGenre.YM2149_ATARI,
            bitDepth = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 3 else 4,
            toneHz = when (targetGenre) {
                ChipDrumGenre.SID_C64 -> 5200f
                ChipDrumGenre.CHIP_PHONK -> 7800f
                else -> 12500f
            },
            resonance = if (useSidResonance) 2.4f else 1.0f,
            filterEnvSemi = if (targetGenre == ChipDrumGenre.SID_C64) 16f else 0f,
            drive = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 0.36f else 0.22f,
            driveCharacter = driveChar,
            nonLinearDac = useNonlinearDac,
            sidNonlinearFilter = (targetGenre == ChipDrumGenre.SID_C64),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(2, "LFSR Snare", ShortArray(0), muteGroup = 0, chipPatch = snare))

        // Pad 04: 8-Bit Burst Clap
        val clap = ChipDrumPatch(
            voice = DrumVoice.CLAP,
            baseHz = 320f,
            decayMs = random.nextDouble(120.0, 195.0).toFloat(),
            waveform = if (targetGenre == ChipDrumGenre.FOOTWORK_8BIT) ChipWaveform.LFSR_7BIT else ChipWaveform.LFSR_15BIT,
            tickRateHz = if (targetGenre == ChipDrumGenre.YM2149_ATARI) 120f else tickRate,
            lfsrRateHz = random.nextDouble(12000.0, 22000.0).toFloat(),
            lfsr7Bit = (targetGenre == ChipDrumGenre.FOOTWORK_8BIT),
            bitDepth = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 3 else 4,
            toneHz = if (targetGenre == ChipDrumGenre.SID_C64) 5600f else 11500f,
            resonance = if (useSidResonance) 2.4f else 1.1f,
            filterEnvSemi = if (targetGenre == ChipDrumGenre.SID_C64) 14f else 0f,
            drive = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 0.30f else 0.18f,
            driveCharacter = driveChar,
            nonLinearDac = useNonlinearDac,
            sidNonlinearFilter = (targetGenre == ChipDrumGenre.SID_C64),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(3, "8Bit Clap", ShortArray(0), muteGroup = 0, chipPatch = clap))

        // Pad 05: Clocked LFSR Closed Hat (Mute Group 1)
        val hatClosed = ChipDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            baseHz = 440f,
            decayMs = random.nextDouble(22.0, 44.0).toFloat(),
            waveform = if (targetGenre == ChipDrumGenre.YM2149_ATARI) ChipWaveform.LFSR_7BIT else ChipWaveform.LFSR_15BIT,
            tickRateHz = if (targetGenre == ChipDrumGenre.YM2149_ATARI) 120f else tickRate,
            lfsrRateHz = random.nextDouble(24000.0, 44000.0).toFloat(),
            lfsr7Bit = targetGenre == ChipDrumGenre.YM2149_ATARI,
            bitDepth = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 3 else 4,
            toneHz = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 12000f else 16000f,
            resonance = if (useSidResonance) 2.2f else 1.0f,
            drive = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 0.24f else 0.10f,
            driveCharacter = driveChar,
            nonLinearDac = useNonlinearDac,
            sidNonlinearFilter = (targetGenre == ChipDrumGenre.SID_C64),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(4, "LFSR Cl Hat", ShortArray(0), muteGroup = 1, chipPatch = hatClosed))

        // Pad 06: Clocked LFSR Pedal Hat (Mute Group 1) - Foot-closed chick articulation
        val hatPedal = hatClosed.copy(
            articulation = VoiceArticulation.PEDAL,
            decayMs = random.nextDouble(48.0, 82.0).toFloat(),
            lfsrRateHz = (hatClosed.lfsrRateHz * 0.72f).coerceIn(14000f, 32000f),
            filterEnvSemi = -12f,
            attackMs = random.nextDouble(2.2, 4.0).toFloat(),
            toneHz = 10500f,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(5, "LFSR Pd Hat", ShortArray(0), muteGroup = 1, chipPatch = hatPedal))

        // Pad 07: Clocked LFSR Open Hat (Mute Group 1) - matched to Closed Hat PSG noise clock divider
        val hatOpen = hatClosed.copy(
            voice = DrumVoice.OPEN_HAT,
            decayMs = random.nextDouble(200.0, 360.0).toFloat(),
            lfsrRateHz = (hatClosed.lfsrRateHz * 0.96f).coerceIn(22000f, 44000f),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(6, "LFSR Op Hat", ShortArray(0), muteGroup = 1, chipPatch = hatOpen))

        // Pad 08: Console-Authentic Rim / Metallic Blip
        val rimWaveform = when (targetGenre) {
            ChipDrumGenre.SID_C64, ChipDrumGenre.HYPER_CHIP -> ChipWaveform.SID_RING_MOD
            ChipDrumGenre.NES_2A03, ChipDrumGenre.DANCEHALL_90S, ChipDrumGenre.FOOTWORK_8BIT -> ChipWaveform.PULSE_12_5
            else -> ChipWaveform.LFSR_7BIT
        }
        val rim = ChipDrumPatch(
            voice = DrumVoice.RIMSHOT,
            baseHz = random.nextDouble(420.0, 680.0).toFloat(),
            decayMs = random.nextDouble(38.0, 75.0).toFloat(),
            waveform = rimWaveform,
            pitchSweepSemi = if (rimWaveform == ChipWaveform.PULSE_12_5) 8f else 0f,
            pitchDecayMs = 8f,
            noiseMix = if (rimWaveform == ChipWaveform.PULSE_12_5) 0.24f else 0f,
            lfsrRateHz = random.nextDouble(4800.0, 9600.0).toFloat(),
            lfsr7Bit = true,
            ringModRatio = 1.618f,
            tickRateHz = if (targetGenre == ChipDrumGenre.YM2149_ATARI) 120f else tickRate,
            bitDepth = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 3 else 4,
            toneHz = 12000f,
            resonance = if (useSidResonance) 2.2f else 1.0f,
            drive = 0.16f,
            driveCharacter = driveChar,
            nonLinearDac = useNonlinearDac,
            sidNonlinearFilter = (targetGenre == ChipDrumGenre.SID_C64),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(7, if (rimWaveform == ChipWaveform.LFSR_7BIT) "7Bit Rim Blip" else "8Bit Rim Crack", ShortArray(0), muteGroup = 0, chipPatch = rim))

        // Pad 09: Genre-Authentic Low Tom (Scale-Root Tuned)
        val isSquareOnlyPsg = targetGenre == ChipDrumGenre.YM2149_ATARI
        val tomLowHz = Sub808Synth.noteToHz(scale.octaveNote(subKickMidi, 1)).toFloat()
        val tomLow = ChipDrumPatch(
            voice = DrumVoice.TOM,
            baseHz = tomLowHz,
            decayMs = random.nextDouble(160.0, 270.0).toFloat(),
            waveform = when (targetGenre) {
                ChipDrumGenre.NES_2A03 -> ChipWaveform.TRIANGLE_4BIT
                ChipDrumGenre.CHIP_PHONK -> ChipWaveform.DPCM_1BIT
                ChipDrumGenre.SID_C64, ChipDrumGenre.DANCEHALL_90S -> ChipWaveform.PULSE_25
                else -> ChipWaveform.PULSE_50
            },
            dutyCycleEnd = if (isSquareOnlyPsg) -1f else 0.25f,
            pitchSweepSemi = if (targetGenre == ChipDrumGenre.ARCADE_ZAP) 20f else 14f,
            pitchDecayMs = 28f,
            tickRateHz = if (targetGenre == ChipDrumGenre.YM2149_ATARI) 120f else tickRate,
            lfsrRateHz = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 22050f else 14000f,
            bitDepth = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 3 else 4,
            toneHz = if (useSidResonance) 3600f else 4800f,
            resonance = if (useSidResonance) 2.8f else 1.1f,
            filterEnvSemi = if (useSidResonance) 18f else 0f,
            drive = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 0.30f else 0.15f,
            driveCharacter = driveChar,
            sidNonlinearFilter = (targetGenre == ChipDrumGenre.SID_C64),
            nonLinearDac = useNonlinearDac,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(8, "PSG Low Tom", ShortArray(0), muteGroup = 0, chipPatch = tomLow))

        // Pad 10: Genre-Authentic High Tom (Scale-5th Tuned)
        val tomHighHz = Sub808Synth.noteToHz(scale.fifthNote(scale.octaveNote(subKickMidi, 1))).toFloat()
        val tomHigh = tomLow.copy(
            baseHz = tomHighHz,
            decayMs = (tomLow.decayMs * 0.78f).coerceIn(85f, 220f),
            waveform = when (targetGenre) {
                ChipDrumGenre.NES_2A03 -> ChipWaveform.TRIANGLE_4BIT
                ChipDrumGenre.CHIP_PHONK -> ChipWaveform.DPCM_1BIT
                ChipDrumGenre.SID_C64 -> ChipWaveform.SID_RING_MOD
                ChipDrumGenre.YM2149_ATARI -> ChipWaveform.PULSE_50
                else -> ChipWaveform.PULSE_75
            },
            dutyCycleEnd = if (isSquareOnlyPsg) -1f else 0.25f,
            nonLinearDac = useNonlinearDac,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(9, "PSG High Tom", ShortArray(0), muteGroup = 0, chipPatch = tomHigh))

        // Pad 11: Bit-Arp Zap Percussion
        val zapMidi = 60 + Math.floorMod(rootNote, 12)
        val rawArp = when (targetGenre) {
            ChipDrumGenre.ARCADE_ZAP -> intArrayOf(0, 5, 12)
            ChipDrumGenre.SID_C64 -> intArrayOf(0, 3, 7, 12)
            ChipDrumGenre.DANCEHALL_90S -> intArrayOf(0, 12)
            ChipDrumGenre.FOOTWORK_8BIT -> intArrayOf(0, 7, 12)
            else -> intArrayOf(0, 12, 7, 19)
        }
        val zap = ChipDrumPatch(
            voice = DrumVoice.PERC,
            baseHz = Sub808Synth.noteToHz(zapMidi).toFloat(),
            decayMs = random.nextDouble(95.0, 175.0).toFloat(),
            waveform = if (targetGenre == ChipDrumGenre.SID_C64) ChipWaveform.PULSE_25 else ChipWaveform.PULSE_12_5,
            dutyCycleEnd = 0.75f,
            pitchSweepSemi = when {
                targetGenre == ChipDrumGenre.DANCEHALL_90S -> 32f
                targetGenre == ChipDrumGenre.ARCADE_ZAP || random.nextBoolean() -> 28f
                else -> -16f
            },
            pitchDecayMs = 35f,
            tickRateHz = 120f,
            arpSemitones = rawArp.map { scale.quantizeSemitoneOffset(zapMidi - 24, it) - (zapMidi - 24) }.toIntArray(),
            arpTickDiv = if (targetGenre in setOf(ChipDrumGenre.HYPER_CHIP, ChipDrumGenre.ARCADE_ZAP)) 1 else 2,
            arpMode = if (targetGenre == ChipDrumGenre.ARCADE_ZAP) 0 else random.nextInt(3),
            bitDepth = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 3 else 4,
            toneHz = if (targetGenre == ChipDrumGenre.SID_C64) 4800f else 13500f,
            resonance = if (useSidResonance) 3.0f else 1.2f,
            filterEnvSemi = if (useSidResonance) 20f else 0f,
            drive = 0.20f,
            driveCharacter = driveChar,
            nonLinearDac = useNonlinearDac,
            sidNonlinearFilter = (targetGenre == ChipDrumGenre.SID_C64),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(10, "Bit Arp Zap", ShortArray(0), muteGroup = 0, chipPatch = zap))

        // Pad 12: Retro Cowbell / Metallic Clank (canonical Pad 12)
        val cowbell = if (targetGenre == ChipDrumGenre.CHIP_PHONK) {
            ChipDrumPatch(
                voice = DrumVoice.COWBELL,
                baseHz = 540f,
                ringModRatio = 1.4815f,
                decayMs = 150f,
                waveform = ChipWaveform.PULSE_50,
                arpSemitones = intArrayOf(0, 7),
                tickRateHz = 120f,
                bitDepth = 4,
                toneHz = 9500f,
                drive = 0.42f,
                driveCharacter = DriveCharacter.WAVEFOLD,
                nonLinearDac = useNonlinearDac,
                seed = nextSeed()
            ).validated()
        } else {
            val bellWave = when (targetGenre) {
                ChipDrumGenre.SID_C64, ChipDrumGenre.HYPER_CHIP, ChipDrumGenre.ARCADE_ZAP, ChipDrumGenre.FOOTWORK_8BIT -> ChipWaveform.SID_RING_MOD
                else -> ChipWaveform.PULSE_50
            }
            ChipDrumPatch(
                voice = DrumVoice.COWBELL,
                baseHz = random.nextDouble(520.0, 610.0).toFloat(),
                decayMs = random.nextDouble(115.0, 210.0).toFloat(),
                waveform = bellWave,
                ringModRatio = if (targetGenre == ChipDrumGenre.ARCADE_ZAP) 1.618f else 1.4815f,
                pitchSweepSemi = if (targetGenre in setOf(ChipDrumGenre.ARCADE_ZAP, ChipDrumGenre.HYPER_CHIP)) 4f else 0f,
                pitchDecayMs = 16f,
                tickRateHz = if (targetGenre == ChipDrumGenre.YM2149_ATARI) 120f else tickRate,
                bitDepth = 4,
                toneHz = if (targetGenre == ChipDrumGenre.SID_C64) 6400f else 11500f,
                resonance = if (useSidResonance) 2.4f else 1.1f,
                filterEnvSemi = if (targetGenre == ChipDrumGenre.SID_C64) 14f else 0f,
                drive = if (targetGenre == ChipDrumGenre.HYPER_CHIP) 0.34f else 0.22f,
                driveCharacter = driveChar,
                nonLinearDac = useNonlinearDac,
                sidNonlinearFilter = (targetGenre == ChipDrumGenre.SID_C64),
                seed = nextSeed()
            ).validated()
        }
        val pad12Name = when (targetGenre) {
            ChipDrumGenre.CHIP_PHONK -> "8Bit Cowbell"
            ChipDrumGenre.SID_C64 -> "SID Cowbell"
            ChipDrumGenre.NES_2A03 -> "NES Clank"
            ChipDrumGenre.ARCADE_ZAP -> "Arcade Bell"
            ChipDrumGenre.DANCEHALL_90S -> "Yard Cowbell"
            ChipDrumGenre.HYPER_CHIP -> "Hyper Cowbell"
            ChipDrumGenre.FOOTWORK_8BIT -> "Juke Bell"
            ChipDrumGenre.YM2149_ATARI -> "YM Bell"
            else -> "8Bit Cowbell"
        }
        pads.add(KitPad(11, pad12Name, ShortArray(0), muteGroup = 0, chipPatch = cowbell))

        // Pads 13..16: 4 Console-Calibrated 8-Bit Drum & Percussion Voices (DPCM/Pulse Ghost Snare, LFSR Shaker, PSG Wood/Ring Perc, Cowbell/Crash contrast)
        val ghostSnare = snare.copy(
            baseHz = (snare.baseHz * random.nextDouble(1.25, 1.48).toFloat()).coerceIn(220f, 360f),
            decayMs = random.nextDouble(52.0, 92.0).toFloat(),
            waveform = when (targetGenre) {
                ChipDrumGenre.NES_2A03, ChipDrumGenre.CHIP_PHONK, ChipDrumGenre.DANCEHALL_90S -> ChipWaveform.DPCM_1BIT
                else -> ChipWaveform.PULSE_12_5
            },
            dutyCycleEnd = 0.50f,
            noiseMix = random.nextDouble(0.45, 0.72).toFloat(),
            drive = (snare.drive * 0.72f).coerceIn(0f, 0.8f),
            articulation = if (targetGenre in setOf(
                    ChipDrumGenre.SID_C64, ChipDrumGenre.YM2149_ATARI
                )
            ) VoiceArticulation.MUTED else VoiceArticulation.SLAP,
            seed = nextSeed()
        ).validated()
        val ghostSnareLabel = when (targetGenre) {
            ChipDrumGenre.NES_2A03 -> "DPCM Ghost"
            ChipDrumGenre.CHIP_PHONK -> "Phonk Ghost"
            ChipDrumGenre.DANCEHALL_90S -> "Sleng Ghost Snr"
            ChipDrumGenre.SID_C64, ChipDrumGenre.SID_6581_PAL -> "SID Ghost Snr"
            ChipDrumGenre.ARCADE_ZAP -> "Arcade Ghost"
            ChipDrumGenre.HYPER_CHIP -> "Hyper Ghost"
            ChipDrumGenre.FOOTWORK_8BIT -> "Juke Ghost"
            ChipDrumGenre.YM2149_ATARI -> "YM Ghost Snr"
            ChipDrumGenre.ANY, ChipDrumGenre.SHATTA, ChipDrumGenre.BELE, ChipDrumGenre.GWO_KA,
            ChipDrumGenre.NES_NTSC, ChipDrumGenre.GAMEBOY_DMG, ChipDrumGenre.MEGA_DRIVE_PSG -> "8Bit Ghost Snr"
        }

        val shaker = ChipDrumPatch(
            voice = DrumVoice.SHAKER,
            baseHz = random.nextDouble(1200.0, 2200.0).toFloat(),
            decayMs = random.nextDouble(58.0, 118.0).toFloat(),
            waveform = if (targetGenre == ChipDrumGenre.YM2149_ATARI) {
                ChipWaveform.LFSR_7BIT
            } else {
                ChipWaveform.LFSR_15BIT
            },
            tickRateHz = if (targetGenre == ChipDrumGenre.YM2149_ATARI) 120f else tickRate,
            lfsrRateHz = when (targetGenre) {
                ChipDrumGenre.DANCEHALL_90S -> random.nextDouble(16000.0, 24000.0).toFloat()
                else -> random.nextDouble(18000.0, 36000.0).toFloat()
            },
            lfsr7Bit = targetGenre == ChipDrumGenre.YM2149_ATARI,
            bitDepth = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 3 else 4,
            toneHz = if (targetGenre == ChipDrumGenre.SID_C64) 6400f else random.nextDouble(11500.0, 16200.0).toFloat(),
            resonance = if (useSidResonance) 2.2f else 1.0f,
            filterEnvSemi = if (targetGenre == ChipDrumGenre.SID_C64) 12f else 0f,
            attackMs = random.nextDouble(7.0, 15.0).toFloat(),
            drive = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 0.24f else 0.12f,
            driveCharacter = driveChar,
            nonLinearDac = useNonlinearDac,
            sidNonlinearFilter = (targetGenre == ChipDrumGenre.SID_C64),
            articulation = if (random.nextBoolean()) VoiceArticulation.FORWARD else VoiceArticulation.BACKWARD,
            seed = nextSeed()
        ).validated()
        val shakerLabel = when (targetGenre) {
            ChipDrumGenre.YM2149_ATARI -> "YM Shaker"
            ChipDrumGenre.SID_C64, ChipDrumGenre.SID_6581_PAL -> "SID Shaker"
            ChipDrumGenre.ARCADE_ZAP -> "Arcade Shaker"
            ChipDrumGenre.CHIP_PHONK -> "3Bit Shaker"
            ChipDrumGenre.DANCEHALL_90S -> "MT-40 Shaker"
            ChipDrumGenre.FOOTWORK_8BIT -> "Juke Shaker"
            ChipDrumGenre.HYPER_CHIP -> "Hyper Shaker"
            ChipDrumGenre.NES_2A03 -> "NES Shaker"
            ChipDrumGenre.ANY, ChipDrumGenre.SHATTA, ChipDrumGenre.BELE, ChipDrumGenre.GWO_KA,
            ChipDrumGenre.NES_NTSC, ChipDrumGenre.GAMEBOY_DMG, ChipDrumGenre.MEGA_DRIVE_PSG -> "LFSR Shaker"
        }

        val chipBlockMidi = scale.octaveNote(subKickMidi, 3)
        val blockPerc = ChipDrumPatch(
            voice = DrumVoice.PERC,
            baseHz = percussionScaleHz(chipBlockMidi, subKickMidi, scale, 390f, 760f),
            decayMs = random.nextDouble(75.0, 145.0).toFloat(),
            waveform = when (targetGenre) {
                ChipDrumGenre.SID_C64, ChipDrumGenre.HYPER_CHIP -> ChipWaveform.SID_RING_MOD
                ChipDrumGenre.NES_2A03, ChipDrumGenre.FOOTWORK_8BIT -> ChipWaveform.TRIANGLE_4BIT
                ChipDrumGenre.YM2149_ATARI -> ChipWaveform.PULSE_50
                else -> ChipWaveform.PULSE_25
            },
            dutyCycleEnd = if (isSquareOnlyPsg) -1f else 0.75f,
            pitchSweepSemi = if (targetGenre == ChipDrumGenre.ARCADE_ZAP) 18f else random.nextDouble(4.0, 12.0).toFloat(),
            pitchDecayMs = random.nextDouble(12.0, 28.0).toFloat(),
            tickRateHz = if (targetGenre == ChipDrumGenre.YM2149_ATARI) 120f else tickRate,
            ringModRatio = 1.732f,
            bitDepth = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 3 else 4,
            toneHz = if (targetGenre == ChipDrumGenre.SID_C64) 5600f else 9500f,
            resonance = if (useSidResonance) 2.6f else 1.2f,
            filterEnvSemi = if (useSidResonance) 16f else 0f,
            drive = if (targetGenre == ChipDrumGenre.CHIP_PHONK) 0.28f else 0.18f,
            driveCharacter = driveChar,
            nonLinearDac = useNonlinearDac,
            sidNonlinearFilter = (targetGenre == ChipDrumGenre.SID_C64),
            seed = nextSeed()
        ).validated()
        val blockLabel = when (targetGenre) {
            ChipDrumGenre.SID_C64, ChipDrumGenre.SID_6581_PAL, ChipDrumGenre.HYPER_CHIP -> "SID Ring Perc"
            ChipDrumGenre.NES_2A03 -> "NES Clave"
            ChipDrumGenre.ARCADE_ZAP -> "Coin Block"
            ChipDrumGenre.CHIP_PHONK -> "8Bit Block"
            ChipDrumGenre.DANCEHALL_90S -> "Sleng Perc"
            ChipDrumGenre.FOOTWORK_8BIT -> "Juke Clave"
            ChipDrumGenre.YM2149_ATARI -> "YM Woodblock"
            ChipDrumGenre.ANY, ChipDrumGenre.SHATTA, ChipDrumGenre.BELE, ChipDrumGenre.GWO_KA,
            ChipDrumGenre.NES_NTSC, ChipDrumGenre.GAMEBOY_DMG, ChipDrumGenre.MEGA_DRIVE_PSG -> "8Bit Wood"
        }

        // Pad 16: Console-Authentic 8-Bit Crash / Ride Cymbal (canonical Pad 16; arpSemitones stays size 1)
        val is7BitCym = targetGenre == ChipDrumGenre.YM2149_ATARI
        val cymPatch = ChipDrumPatch(
            voice = DrumVoice.CYMBAL,
            baseHz = when (targetGenre) {
                ChipDrumGenre.FOOTWORK_8BIT -> random.nextDouble(740.0, 960.0).toFloat()
                ChipDrumGenre.ARCADE_ZAP -> random.nextDouble(480.0, 660.0).toFloat()
                else -> random.nextDouble(560.0, 820.0).toFloat()
            },
            decayMs = when (targetGenre) {
                ChipDrumGenre.FOOTWORK_8BIT -> random.nextDouble(220.0, 320.0).toFloat()
                ChipDrumGenre.ARCADE_ZAP -> random.nextDouble(380.0, 520.0).toFloat()
                ChipDrumGenre.CHIP_PHONK -> random.nextDouble(280.0, 380.0).toFloat()
                else -> random.nextDouble(320.0, 480.0).toFloat()
            },
            waveform = if (is7BitCym) ChipWaveform.LFSR_7BIT else ChipWaveform.LFSR_15BIT,
            pitchSweepSemi = if (targetGenre == ChipDrumGenre.ARCADE_ZAP) -10f else 0f,
            pitchDecayMs = if (targetGenre == ChipDrumGenre.ARCADE_ZAP) 120f else 24f,
            lfsrRateHz = when (targetGenre) {
                ChipDrumGenre.DANCEHALL_90S -> random.nextDouble(18000.0, 24000.0).toFloat()
                ChipDrumGenre.CHIP_PHONK -> random.nextDouble(22000.0, 28000.0).toFloat()
                else -> random.nextDouble(26000.0, 38000.0).toFloat()
            },
            lfsr7Bit = is7BitCym,
            tickRateHz = if (targetGenre == ChipDrumGenre.YM2149_ATARI) 120f else tickRate,
            bitDepth = if (targetGenre in setOf(ChipDrumGenre.CHIP_PHONK, ChipDrumGenre.HYPER_CHIP)) 3 else 4,
            toneHz = when (targetGenre) {
                ChipDrumGenre.SID_C64 -> 6200f
                ChipDrumGenre.DANCEHALL_90S -> 11500f
                ChipDrumGenre.CHIP_PHONK -> 13200f
                else -> 15500f
            },
            resonance = if (useSidResonance) 2.5f else 1.0f,
            filterEnvSemi = if (targetGenre == ChipDrumGenre.SID_C64) 16f else 0f,
            drive = when (targetGenre) {
                ChipDrumGenre.HYPER_CHIP -> 0.34f
                ChipDrumGenre.CHIP_PHONK -> 0.30f
                else -> 0.14f
            },
            driveCharacter = driveChar,
            nonLinearDac = useNonlinearDac,
            sidNonlinearFilter = (targetGenre == ChipDrumGenre.SID_C64),
            articulation = if (targetGenre == ChipDrumGenre.FOOTWORK_8BIT) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
            seed = nextSeed()
        ).validated()
        val cymLabel = when (targetGenre) {
            ChipDrumGenre.CHIP_PHONK -> "3Bit Crash"
            ChipDrumGenre.SID_C64, ChipDrumGenre.SID_6581_PAL -> "SID Crash"
            ChipDrumGenre.YM2149_ATARI -> "YM Crash"
            ChipDrumGenre.ARCADE_ZAP -> "Arcade Crash"
            ChipDrumGenre.HYPER_CHIP -> "Hyper Crash"
            ChipDrumGenre.FOOTWORK_8BIT -> "Juke Ride"
            ChipDrumGenre.DANCEHALL_90S -> "MT-40 Crash"
            ChipDrumGenre.NES_2A03 -> "NES Crash"
            ChipDrumGenre.ANY, ChipDrumGenre.SHATTA, ChipDrumGenre.BELE, ChipDrumGenre.GWO_KA,
            ChipDrumGenre.NES_NTSC, ChipDrumGenre.GAMEBOY_DMG, ChipDrumGenre.MEGA_DRIVE_PSG -> "LFSR Crash"
        }
        val pad15Pair = cymPatch to cymLabel

        val upperChipPads = listOf(
            ghostSnare to ghostSnareLabel,
            shaker to shakerLabel,
            blockPerc to blockLabel,
            pad15Pair
        )
        upperChipPads.forEachIndexed { idx, (patch, label) ->
            checked()
            val padIdx = 12 + idx
            pads.add(
                KitPad(
                    padIndex = padIdx,
                    name = label,
                    pcm = ShortArray(0),
                    muteGroup = 0,
                    chipPatch = patch
                )
            )
        }

        if (targetGenre == ChipDrumGenre.SHATTA) {
            for (i in pads.indices) {
                val pad = pads[i]
                val p = pad.chipPatch!!
                val shaped = when (p.voice) {
                    DrumVoice.KICK -> p.copy(waveform = ChipWaveform.TRIANGLE_4BIT, decayMs = if (i == 0) 240f else 115f, pitchSweepSemi = 24f, pitchDecayMs = 22f, tickRateHz = 120f, drive = .28f, transientPunch = .55f)
                    DrumVoice.SNARE -> p.copy(
                        decayMs = (p.decayMs * .72f).coerceIn(48f, 95f),
                        noiseMix = (p.noiseMix + 0.08f).coerceIn(0.62f, 0.88f),
                        transientPunch = .65f
                    )
                    DrumVoice.CLAP -> p.copy(
                        decayMs = (p.decayMs * .72f).coerceIn(48f, 95f),
                        transientPunch = .65f
                    )
                    else -> p.copy(decayMs = (p.decayMs * .65f).coerceAtLeast(20f), transientPunch = .4f)
                }.validated()
                val shattaName = if (i == 1) "Shatta Tri Punch Kk" else "Shatta ${pad.name}"
                pads[i] = pad.copy(name = shattaName, chipPatch = shaped)
            }
        }
        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            if (pad.padIndex in activePadIndices) pad.copy(pcm = render(pad.chipPatch!!, checkCancelled = checked)) else pad
        }
        val activeCount = pads.count { it.padIndex in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(pads, renderPad) else pads.mapIndexed(renderPad)
        checked()
        return result
    }
}
