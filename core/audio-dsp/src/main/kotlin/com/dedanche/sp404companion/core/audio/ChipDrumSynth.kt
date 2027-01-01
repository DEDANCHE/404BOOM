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

enum class NesExpansionProfile(val label: String, val channelCount: Int) {
    NONE("None", 0),
    VRC6("Konami VRC6", 3),
    VRC7("Konami VRC7", 6),
    MMC5("Nintendo MMC5", 3),
    NAMCO_163("Namco 163", 8),
    SUNSOFT_5B("Sunsoft 5B", 3)
}

enum class ChipDrumGenre(
    val label: String,
    val shortLabel: String = label,
    val tagline: String = "",
    val registerStyle: RegisterChipStyle? = null,
    private val hardware: ChipDrumGenre? = null
) {
    ANY("Any Chip Style (Wildcard)", "Any Chip", "Surprise cross-console 8-bit roll"),
    GAMEBOY_DMG("Game Boy DMG-01", "Game Boy", "DMG register-driven pulse, wave-table and noise percussion",
        RegisterChipStyle.ORIGINAL),
    MEGA_DRIVE_PSG("Mega Drive PSG NTSC", "MD PSG", "Sega VDP squares, periodic and white noise percussion",
        RegisterChipStyle.ORIGINAL),
    NES_NTSC("NES 2A03 NTSC", "NES NTSC", "Register-driven triangle, pulse, noise and DMC percussion",
        RegisterChipStyle.ORIGINAL),
    SID_6581_PAL("C64 SID 6581 PAL", "SID PAL", "PAL SID pulse, triangle, ring, sync and filtered noise percussion",
        RegisterChipStyle.ORIGINAL),
    DMG_LSDJ_ELECTRO(GAMEBOY_DMG, RegisterChipStyle.LSDJ_ELECTRO),
    DMG_CHIP_BREAK(GAMEBOY_DMG, RegisterChipStyle.CHIP_BREAK),
    DMG_ARCADE(GAMEBOY_DMG, RegisterChipStyle.ARCADE),
    DMG_BOOM_BAP(GAMEBOY_DMG, RegisterChipStyle.BOOM_BAP),
    DMG_DANCEHALL(GAMEBOY_DMG, RegisterChipStyle.DANCEHALL),
    DMG_TRAP(GAMEBOY_DMG, RegisterChipStyle.TRAP),
    DMG_BRAZIL_PHONK(GAMEBOY_DMG, RegisterChipStyle.BRAZIL_PHONK),
    NES_ARCADE(NES_NTSC, RegisterChipStyle.ARCADE),
    NES_PHONK(NES_NTSC, RegisterChipStyle.PHONK),
    NES_CHIP_BREAK(NES_NTSC, RegisterChipStyle.CHIP_BREAK),
    NES_BOOM_BAP(NES_NTSC, RegisterChipStyle.BOOM_BAP),
    NES_DANCEHALL(NES_NTSC, RegisterChipStyle.DANCEHALL),
    NES_TRAP(NES_NTSC, RegisterChipStyle.TRAP),
    NES_BRAZIL_PHONK(NES_NTSC, RegisterChipStyle.BRAZIL_PHONK),
    PSG_ARCADE(MEGA_DRIVE_PSG, RegisterChipStyle.ARCADE),
    PSG_ELECTRO_FUNK(MEGA_DRIVE_PSG, RegisterChipStyle.ELECTRO_FUNK),
    PSG_PHONK(MEGA_DRIVE_PSG, RegisterChipStyle.PHONK),
    PSG_BOOM_BAP(MEGA_DRIVE_PSG, RegisterChipStyle.BOOM_BAP),
    PSG_DANCEHALL(MEGA_DRIVE_PSG, RegisterChipStyle.DANCEHALL),
    PSG_TRAP(MEGA_DRIVE_PSG, RegisterChipStyle.TRAP),
    PSG_BRAZIL_PHONK(MEGA_DRIVE_PSG, RegisterChipStyle.BRAZIL_PHONK),
    SID_DEMOSCENE(SID_6581_PAL, RegisterChipStyle.DEMOSCENE),
    SID_ELECTRO_SYNTH(SID_6581_PAL, RegisterChipStyle.ELECTRO_SYNTH),
    SID_INDUSTRIAL_EBM(SID_6581_PAL, RegisterChipStyle.INDUSTRIAL_EBM),
    SID_BOOM_BAP(SID_6581_PAL, RegisterChipStyle.BOOM_BAP),
    SID_DANCEHALL(SID_6581_PAL, RegisterChipStyle.DANCEHALL),
    SID_TRAP(SID_6581_PAL, RegisterChipStyle.TRAP),
    SID_BRAZIL_PHONK(SID_6581_PAL, RegisterChipStyle.BRAZIL_PHONK),
    ATARI_POKEY_NTSC("Atari POKEY NTSC", "POKEY", "Four-channel Atari tone, polynomial noise and XOR percussion",
        RegisterChipStyle.ORIGINAL),
    POKEY_ARCADE(ATARI_POKEY_NTSC, RegisterChipStyle.ARCADE),
    POKEY_INDUSTRIAL_EBM(ATARI_POKEY_NTSC, RegisterChipStyle.INDUSTRIAL_EBM),
    POKEY_ELECTRO_SYNTH(ATARI_POKEY_NTSC, RegisterChipStyle.ELECTRO_SYNTH),
    POKEY_BOOM_BAP(ATARI_POKEY_NTSC, RegisterChipStyle.BOOM_BAP),
    POKEY_DANCEHALL(ATARI_POKEY_NTSC, RegisterChipStyle.DANCEHALL),
    POKEY_TRAP(ATARI_POKEY_NTSC, RegisterChipStyle.TRAP),
    POKEY_BRAZIL_PHONK(ATARI_POKEY_NTSC, RegisterChipStyle.BRAZIL_PHONK),
    NES_VRC6("NES Konami VRC6", "VRC6", "NES 2A03 with two VRC6 pulse channels and a sawtooth channel",
        RegisterChipStyle.ORIGINAL),
    NES_VRC7("NES Konami VRC7", "VRC7", "NES 2A03 with six FM channels",
        RegisterChipStyle.ORIGINAL),
    NES_MMC5("NES Nintendo MMC5", "MMC5", "NES 2A03 with two MMC5 pulse channels and PCM",
        RegisterChipStyle.ORIGINAL),
    NES_N163("NES Namco 163", "Namco 163", "NES 2A03 with up to eight Namco wavetable channels",
        RegisterChipStyle.ORIGINAL),
    NES_SUNSOFT_5B("NES Sunsoft 5B", "Sunsoft 5B", "NES 2A03 with three Sunsoft PSG channels",
        RegisterChipStyle.ORIGINAL),
    AY_3_8910("GI AY-3-8910", "AY-3-8910", "Three tone channels, noise and a hardware envelope",
        RegisterChipStyle.ORIGINAL),
    HUC6280("HuC6280", "HuC6280", "Wave-table, noise and DDA-style PC Engine percussion",
        RegisterChipStyle.ORIGINAL),
    VRC6_SHMUP_OST(NES_VRC6, RegisterChipStyle.SHMUP_OST),
    VRC6_ELECTRO_SYNTH(NES_VRC6, RegisterChipStyle.ELECTRO_SYNTH),
    VRC6_DEMOSCENE(NES_VRC6, RegisterChipStyle.DEMOSCENE),
    VRC6_PHONK(NES_VRC6, RegisterChipStyle.PHONK),
    VRC6_DANCEHALL(NES_VRC6, RegisterChipStyle.DANCEHALL),
    VRC6_TRAP(NES_VRC6, RegisterChipStyle.TRAP),
    VRC6_BRAZIL_PHONK(NES_VRC6, RegisterChipStyle.BRAZIL_PHONK),
    VRC7_SHMUP_OST(NES_VRC7, RegisterChipStyle.SHMUP_OST),
    VRC7_ELECTRO_FUNK(NES_VRC7, RegisterChipStyle.ELECTRO_FUNK),
    VRC7_INDUSTRIAL_EBM(NES_VRC7, RegisterChipStyle.INDUSTRIAL_EBM),
    VRC7_PHONK(NES_VRC7, RegisterChipStyle.PHONK),
    VRC7_DANCEHALL(NES_VRC7, RegisterChipStyle.DANCEHALL),
    VRC7_TRAP(NES_VRC7, RegisterChipStyle.TRAP),
    VRC7_BRAZIL_PHONK(NES_VRC7, RegisterChipStyle.BRAZIL_PHONK),
    MMC5_BOOM_BAP(NES_MMC5, RegisterChipStyle.BOOM_BAP),
    MMC5_CHIP_BREAK(NES_MMC5, RegisterChipStyle.CHIP_BREAK),
    MMC5_ARCADE(NES_MMC5, RegisterChipStyle.ARCADE),
    MMC5_ELECTRO_FUNK(NES_MMC5, RegisterChipStyle.ELECTRO_FUNK),
    MMC5_DANCEHALL(NES_MMC5, RegisterChipStyle.DANCEHALL),
    MMC5_TRAP(NES_MMC5, RegisterChipStyle.TRAP),
    MMC5_BRAZIL_PHONK(NES_MMC5, RegisterChipStyle.BRAZIL_PHONK),
    N163_ELECTRO_FUNK(NES_N163, RegisterChipStyle.ELECTRO_FUNK),
    N163_SHMUP_OST(NES_N163, RegisterChipStyle.SHMUP_OST),
    N163_DEMOSCENE(NES_N163, RegisterChipStyle.DEMOSCENE),
    N163_BOOM_BAP(NES_N163, RegisterChipStyle.BOOM_BAP),
    N163_DANCEHALL(NES_N163, RegisterChipStyle.DANCEHALL),
    N163_TRAP(NES_N163, RegisterChipStyle.TRAP),
    N163_BRAZIL_PHONK(NES_N163, RegisterChipStyle.BRAZIL_PHONK),
    SUNSOFT_5B_DEMOSCENE(NES_SUNSOFT_5B, RegisterChipStyle.DEMOSCENE),
    SUNSOFT_5B_ARCADE(NES_SUNSOFT_5B, RegisterChipStyle.ARCADE),
    SUNSOFT_5B_PHONK(NES_SUNSOFT_5B, RegisterChipStyle.PHONK),
    SUNSOFT_5B_BOOM_BAP(NES_SUNSOFT_5B, RegisterChipStyle.BOOM_BAP),
    SUNSOFT_5B_DANCEHALL(NES_SUNSOFT_5B, RegisterChipStyle.DANCEHALL),
    SUNSOFT_5B_TRAP(NES_SUNSOFT_5B, RegisterChipStyle.TRAP),
    SUNSOFT_5B_BRAZIL_PHONK(NES_SUNSOFT_5B, RegisterChipStyle.BRAZIL_PHONK),
    AY_3_8910_DEMOSCENE(AY_3_8910, RegisterChipStyle.DEMOSCENE),
    AY_3_8910_ARCADE(AY_3_8910, RegisterChipStyle.ARCADE),
    AY_3_8910_CHIP_BREAK(AY_3_8910, RegisterChipStyle.CHIP_BREAK),
    AY_3_8910_ELECTRO_SYNTH(AY_3_8910, RegisterChipStyle.ELECTRO_SYNTH),
    AY_3_8910_DANCEHALL(AY_3_8910, RegisterChipStyle.DANCEHALL),
    AY_3_8910_TRAP(AY_3_8910, RegisterChipStyle.TRAP),
    AY_3_8910_BRAZIL_PHONK(AY_3_8910, RegisterChipStyle.BRAZIL_PHONK),
    HUC6280_SHMUP_OST(HUC6280, RegisterChipStyle.SHMUP_OST),
    HUC6280_ELECTRO_FUNK(HUC6280, RegisterChipStyle.ELECTRO_FUNK),
    HUC6280_PHONK(HUC6280, RegisterChipStyle.PHONK),
    HUC6280_CHIP_BREAK(HUC6280, RegisterChipStyle.CHIP_BREAK),
    HUC6280_DANCEHALL(HUC6280, RegisterChipStyle.DANCEHALL),
    HUC6280_TRAP(HUC6280, RegisterChipStyle.TRAP),
    HUC6280_BRAZIL_PHONK(HUC6280, RegisterChipStyle.BRAZIL_PHONK),
    SID_8580_PAL("C64 SID 8580 PAL", "SID 8580", "Clean 12 dB filter, combined waveforms and ring-mod percussion",
        RegisterChipStyle.ORIGINAL),
    SID8580_DEMOSCENE(SID_8580_PAL, RegisterChipStyle.DEMOSCENE),
    SID8580_ELECTRO_SYNTH(SID_8580_PAL, RegisterChipStyle.ELECTRO_SYNTH),
    SID8580_INDUSTRIAL_EBM(SID_8580_PAL, RegisterChipStyle.INDUSTRIAL_EBM),
    SID8580_ELECTRO_FUNK(SID_8580_PAL, RegisterChipStyle.ELECTRO_FUNK),
    SID8580_DANCEHALL(SID_8580_PAL, RegisterChipStyle.DANCEHALL),
    SID8580_TRAP(SID_8580_PAL, RegisterChipStyle.TRAP),
    SID8580_BRAZIL_PHONK(SID_8580_PAL, RegisterChipStyle.BRAZIL_PHONK),
    SAA1099("Philips SAA1099", "SAA1099", "Six-oscillator dual detuned squares, envelope and noise percussion",
        RegisterChipStyle.ORIGINAL),
    SAA1099_ARCADE(SAA1099, RegisterChipStyle.ARCADE),
    SAA1099_DEMOSCENE(SAA1099, RegisterChipStyle.DEMOSCENE),
    SAA1099_ELECTRO_SYNTH(SAA1099, RegisterChipStyle.ELECTRO_SYNTH),
    SAA1099_CHIP_BREAK(SAA1099, RegisterChipStyle.CHIP_BREAK),
    SAA1099_DANCEHALL(SAA1099, RegisterChipStyle.DANCEHALL),
    SAA1099_TRAP(SAA1099, RegisterChipStyle.TRAP),
    SAA1099_BRAZIL_PHONK(SAA1099, RegisterChipStyle.BRAZIL_PHONK),
    AMIGA_PAULA("Amiga Paula 8-Bit", "Paula", "8-bit signed DMAPCM with analog 3.3 kHz LED filter",
        RegisterChipStyle.ORIGINAL),
    PAULA_CHIP_BREAK(AMIGA_PAULA, RegisterChipStyle.CHIP_BREAK),
    PAULA_DEMOSCENE(AMIGA_PAULA, RegisterChipStyle.DEMOSCENE),
    PAULA_ELECTRO_FUNK(AMIGA_PAULA, RegisterChipStyle.ELECTRO_FUNK),
    PAULA_BOOM_BAP(AMIGA_PAULA, RegisterChipStyle.BOOM_BAP),
    PAULA_DANCEHALL(AMIGA_PAULA, RegisterChipStyle.DANCEHALL),
    PAULA_TRAP(AMIGA_PAULA, RegisterChipStyle.TRAP),
    PAULA_BRAZIL_PHONK(AMIGA_PAULA, RegisterChipStyle.BRAZIL_PHONK);

    constructor(hardware: ChipDrumGenre, style: RegisterChipStyle) : this(
        "${hardware.label} / ${style.label}", "${hardware.shortLabel} ${style.shortLabel}",
        registerStyle = style, hardware = hardware
    )

    val registerFamily: ChipDrumGenre?
        get() = if (registerStyle == null) null else hardware ?: this
}

data class ChipDrumPatch(
    val voice: DrumVoice = DrumVoice.KICK,
    val baseHz: Float = 120f,
    val decayMs: Float = 180f,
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
    val nesExpansionProfile: NesExpansionProfile = NesExpansionProfile.NONE,
    val ay38910: Boolean = false,
    val ay38910ProgramVersion: Int = 0,
    val huc6280: Boolean = false,
    val huc6280ProgramVersion: Int = 0,
    val sid8580: Boolean = false,
    val sid8580ProgramVersion: Int = 0,
    val saa1099: Boolean = false,
    val saa1099ProgramVersion: Int = 0,
    val amigaPaula: Boolean = false,
    val amigaPaulaProgramVersion: Int = 0,
    val dmgApu: Boolean = false,
    val megaDrivePsg: Boolean = false,
    val sid6581: Boolean = false,
    val sidProgramVersion: Int = 0,
    val pokeyProgramVersion: Int = 0,
    val pokeyXor: Boolean = false
) {
    val usesRegisterChip: Boolean
        get() = nesProgramVersion != 0 || nesExpansionProfile != NesExpansionProfile.NONE ||
            ay38910 || huc6280 || sid8580 || saa1099 || amigaPaula ||
            dmgApu || megaDrivePsg || sid6581 || pokeyProgramVersion != 0
    val usesRefinedSid: Boolean
        get() = sid6581 && sidProgramVersion in Sid6581.REFINED_PROGRAM..Sid6581.CYCLE_TIMED_PROGRAM
    val usesCycleTimedSid: Boolean get() = sid6581 && sidProgramVersion == Sid6581.CYCLE_TIMED_PROGRAM
    val hasRegisterNoiseBlend: Boolean
        get() = (dmgApu || megaDrivePsg || sid6581 || sid8580 || saa1099 || amigaPaula ||
            pokeyProgramVersion != 0 || ay38910 || huc6280) &&
            waveform == ChipWaveform.HYBRID_TRI_LFSR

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
            nesProgramVersion == other.nesProgramVersion &&
            nesExpansionProfile == other.nesExpansionProfile &&
            ay38910 == other.ay38910 && ay38910ProgramVersion == other.ay38910ProgramVersion &&
            huc6280 == other.huc6280 && huc6280ProgramVersion == other.huc6280ProgramVersion &&
            sid8580 == other.sid8580 && sid8580ProgramVersion == other.sid8580ProgramVersion &&
            saa1099 == other.saa1099 && saa1099ProgramVersion == other.saa1099ProgramVersion &&
            amigaPaula == other.amigaPaula && amigaPaulaProgramVersion == other.amigaPaulaProgramVersion &&
            dmgApu == other.dmgApu &&
            megaDrivePsg == other.megaDrivePsg && sid6581 == other.sid6581 &&
            sidProgramVersion == other.sidProgramVersion && pokeyProgramVersion == other.pokeyProgramVersion &&
            pokeyXor == other.pokeyXor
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
        if (nesExpansionProfile != NesExpansionProfile.NONE) result = 31 * result + nesExpansionProfile.hashCode()
        if (ay38910) result = 31 * result + ay38910.hashCode()
        if (ay38910ProgramVersion != 0) result = 31 * result + ay38910ProgramVersion
        if (huc6280) result = 31 * result + huc6280.hashCode()
        if (huc6280ProgramVersion != 0) result = 31 * result + huc6280ProgramVersion
        if (sid8580) result = 31 * result + sid8580.hashCode()
        if (sid8580ProgramVersion != 0) result = 31 * result + sid8580ProgramVersion
        if (saa1099) result = 31 * result + saa1099.hashCode()
        if (saa1099ProgramVersion != 0) result = 31 * result + saa1099ProgramVersion
        if (amigaPaula) result = 31 * result + amigaPaula.hashCode()
        if (amigaPaulaProgramVersion != 0) result = 31 * result + amigaPaulaProgramVersion
        if (dmgApu) result = 31 * result + dmgApu.hashCode()
        if (megaDrivePsg) result = 31 * result + megaDrivePsg.hashCode()
        if (sid6581) result = 31 * result + sid6581.hashCode()
        if (sidProgramVersion != 0) result = 31 * result + sidProgramVersion
        if (pokeyProgramVersion != 0) result = 31 * result + pokeyProgramVersion
        if (pokeyXor) result = 31 * result + pokeyXor.hashCode()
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

    fun parseGenreOrNull(name: String?): ChipDrumGenre? {
        if (name.isNullOrBlank()) return null
        runCatching { return ChipDrumGenre.valueOf(name) }
        val legacyPrefixes = listOf(
            "DMG_" to ChipDrumGenre.GAMEBOY_DMG,
            "NES_" to ChipDrumGenre.NES_NTSC,
            "PSG_" to ChipDrumGenre.MEGA_DRIVE_PSG,
            "SID8580_" to ChipDrumGenre.SID_8580_PAL,
            "SID_" to ChipDrumGenre.SID_6581_PAL,
            "POKEY_" to ChipDrumGenre.ATARI_POKEY_NTSC,
            "VRC6_" to ChipDrumGenre.NES_VRC6,
            "VRC7_" to ChipDrumGenre.NES_VRC7,
            "MMC5_" to ChipDrumGenre.NES_MMC5,
            "N163_" to ChipDrumGenre.NES_N163,
            "SUNSOFT_5B_" to ChipDrumGenre.NES_SUNSOFT_5B,
            "AY_3_8910_" to ChipDrumGenre.AY_3_8910,
            "HUC6280_" to ChipDrumGenre.HUC6280,
            "SAA1099_" to ChipDrumGenre.SAA1099,
            "PAULA_" to ChipDrumGenre.AMIGA_PAULA
        )
        val removedSuffixes = listOf(
            "LOFI_DUST", "LOFI_TAPE", "LOFI_CRUNCH", "LOFI_RADIO",
            "ARCADE", "PHONK", "BOOM_BAP"
        )
        for ((prefix, fallbackFamily) in legacyPrefixes) {
            if (name.startsWith(prefix)) {
                val suffix = name.removePrefix(prefix)
                if (suffix in removedSuffixes) return fallbackFamily
            }
        }
        return null
    }

    fun parseGenre(name: String?, fallback: ChipDrumGenre = ChipDrumGenre.GAMEBOY_DMG): ChipDrumGenre =
        parseGenreOrNull(name) ?: fallback

    fun resolveGenre(genre: ChipDrumGenre, random: Random = Random.Default): ChipDrumGenre {
        if (genre != ChipDrumGenre.ANY) return genre
        return registerGenres[random.nextInt(registerGenres.size)]
    }

    private val registerGenres by lazy {
        ChipDrumGenre.entries.filter { it.registerFamily != null }
    }

    /**
     * Renders an 8-bit chiptune PSG, SID, or 1-bit DPCM percussion patch at adaptive 2x/4x rate.
     */
    fun render(patch: ChipDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = chipCancellation(checkCancelled)
        checked()
        // Keep each device's native volume quantization. At soft velocities also
        // reduce the sweep and noise attack on voices that provide those registers.
        val strike = if (patch.usesRegisterChip && velocity in 1..126) {
            val soft = (127 - velocity) / 126f
            patch.copy(
                pitchSweepSemi = patch.pitchSweepSemi * (1f - .18f * soft),
                transientPunch = patch.transientPunch * (1f - .32f * soft),
                noiseMix = if (patch.hasRegisterNoiseBlend) patch.noiseMix * (1f - .22f * soft) else patch.noiseMix
            )
        } else patch
        if (patch.pokeyProgramVersion != 0) return AtariPokeyKit.render(strike.validated(), velocity, checked)
        if (patch.dmgApu) return DmgChipKit.render(strike.validated(), velocity, checked)
        if (patch.megaDrivePsg) return MegaDrivePsgKit.render(strike.validated(), velocity, checked)
        if (patch.sid6581) return Sid6581Kit.render(strike.validated(), velocity, checked)
        if (patch.nesExpansionProfile != NesExpansionProfile.NONE) {
            return NesChipKit.render(strike.validated(), velocity, checked)
        }
        if (patch.ay38910) {
            return Ay38910Kit.render(strike.validated(), velocity, checked)
        }
        if (patch.huc6280) {
            return Huc6280Kit.render(strike.validated(), velocity, checked)
        }
        if (patch.sid8580) {
            return Sid8580Kit.render(strike.validated(), velocity, checked)
        }
        if (patch.saa1099) {
            return Saa1099Kit.render(strike.validated(), velocity, checked)
        }
        if (patch.amigaPaula) {
            return AmigaPaulaKit.render(strike.validated(), velocity, checked)
        }
        if (patch.nesProgramVersion != 0) {
            return NesChipKit.render(strike.validated(), velocity, checked)
        }
        if (velocity <= 0 || patch.level <= 0f) {
            checked()
            return FloatRenderCapture.silence(offlineRate / 10)
        }
        return ChipRenderSession(patch, velocity, checked).execute()
    }

    private class ChipRenderSession(
        private val patch: ChipDrumPatch,
        velocity: Int,
        private val checked: () -> Unit
    ) {
        private val random = FastAudioRng(patch.seed.toLong() xor 0x510E527FADE682D1UL.toLong())
        private val clapRandom = FastAudioRng(patch.seed.toLong() xor 0x13198A2E03707344L)
        private val baseHz = patch.baseHz.bounded(140f, 28f, 12000f).toDouble()
        private val decaySec = patch.decayMs.bounded(160f, 20f, 1200f) / 1000.0
        private val sweepSemi = patch.pitchSweepSemi.bounded(0f, -24f, 42f).toDouble()
        private val pitchDecaySec = patch.pitchDecayMs.bounded(24f, 2f, 300f) / 1000.0
        private val tickRateHz = patch.tickRateHz.bounded(60f, 0f, 240f).toDouble()
        private val arpSteps = patch.arpSemitones.take(64).map { it.coerceIn(-24, 36) }.toIntArray().let { if (it.isEmpty()) intArrayOf(0) else it }
        private val noiseMix = patch.noiseMix.bounded(0f, 0f, 1f).toDouble()
        private val lfsrRateHz = patch.lfsrRateHz.bounded(14000f, 300f, 48000f).toDouble()
        private val bitDepth = patch.bitDepth.coerceIn(3, 8)
        private val dacLevels = ((1 shl bitDepth) - 1).toDouble()
        private val ringModRatio = patch.ringModRatio.bounded(1.4142f, 0.25f, 8.0f).toDouble()

        private val dynamic = velocity.coerceIn(1, 127) / 127.0
        private val velGain = 0.30 + 0.70 * dynamic.pow(1.25)
        private val cutoff = patch.toneHz.bounded(14000f, 500f, 18000f) * (0.75 + 0.25 * dynamic)
        private val drive = patch.drive.bounded(0f, 0f, 1f).toDouble()
        private val attackSeconds = (patch.attackMs.bounded(0.4f, 0.1f, 30f) / 1000.0) *
            (1.0 + (1.0 - dynamic) * 1.2)
        private val level = patch.level.bounded(0.85f, 0f, 1f)
        private val transientPunch = patch.transientPunch.bounded(0f, -1f, 1f)

        private val oversample = if (!OfflineRenderRate.isInteractivePreview && (
            (patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.35) ||
            patch.waveform == ChipWaveform.SID_RING_MOD ||
            patch.sidNonlinearFilter ||
            patch.voice == DrumVoice.CYMBAL ||
            patch.voice == DrumVoice.COWBELL ||
            abs(sweepSemi) > 16.0
        )) 4 else 2
        private val renderRate = offlineRate * oversample

        private val tailDecay = if (patch.articulation == VoiceArticulation.RIDE)
            maxOf(decaySec, (decaySec * .55).coerceIn(.10, .28)) else decaySec
        private val tail = PercussionRenderTail(offlineRate, tailDecay, lastStrikeSeconds = .035, maximumSeconds = 12.0)
        private val pcm = FloatRenderCapture.shadow(tail.maxFrames)
        private var frames = tail.maxFrames

        private val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decaySec, baseHz, spreadRide = false)
        private val dt = 1.0 / renderRate
        private val decayStep = exp(-dt / decaySec.coerceAtLeast(1e-5))
        private val pitchStep = exp(-dt / pitchDecaySec.coerceAtLeast(1e-5))
        private val isKick = patch.voice == DrumVoice.KICK
        private val isTom = patch.voice == DrumVoice.TOM
        private val isSnare = patch.voice == DrumVoice.SNARE
        private val isCowbell = patch.voice == DrumVoice.COWBELL
        private val isClap = patch.voice == DrumVoice.CLAP
        private val isHatOrCymbal = patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT || patch.voice == DrumVoice.CYMBAL
        private val isHat = patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT
        private val isOpenHat = patch.voice == DrumVoice.OPEN_HAT
        private val isCymbal = patch.voice == DrumVoice.CYMBAL
        private val isShaker = patch.voice == DrumVoice.SHAKER
        private val shakerPeakSec = (decaySec * 0.28).coerceAtLeast(0.010)
        private val snareBodyStep = exp(-dt / (decaySec * 0.34).coerceIn(0.018, 0.048))
        private val openHatFastStep = exp(-dt / 0.022)
        private val cymShimmerStep = exp(-dt / (decaySec * 0.42).coerceIn(0.035, 0.16))
        private val chipHatHpf = if (isHatOrCymbal || isShaker) {
            val hpfHz = when {
                isShaker -> 3000.0
                isCymbal -> 2400.0
                else -> 3600.0
            }
            ResonantSvf(hpfHz, 0.80, renderRate)
        } else null
        private val chipCymAirHpf = if (isCymbal) ResonantSvf(6800.0, 0.85, renderRate) else null
        private val chipHatAirHpf = if (isHat) ResonantSvf(8400.0, 0.85, renderRate) else null
        private val chipShakerAirHpf = if (isShaker) ResonantSvf(7400.0, 0.95, renderRate) else null
        private val chipSnareLfsrHpf = if (isSnare) ResonantSvf(1800.0, 0.75, renderRate) else null
        private val chipSnareBodyBpf = if (isSnare) ResonantSvf((baseHz * 6.5).coerceIn(1100.0, 2600.0), 1.35, renderRate) else null
        private val chipClapBpf = if (isClap) ResonantSvf(1350.0, 1.65, renderRate) else null
        private val chipCowbellHpf = if (isCowbell) ResonantSvf((baseHz * 0.78).coerceIn(320.0, 520.0), 0.75, renderRate) else null
        private val chipCowbellBpf = if (isCowbell) ResonantSvf((baseHz * 1.48).coerceIn(680.0, 1850.0), 1.45, renderRate) else null
        private val chipRimBlockBpf = if (patch.voice == DrumVoice.RIMSHOT || patch.voice == DrumVoice.PERC) {
            ResonantSvf((baseHz * 2.4).coerceIn(850.0, 3400.0), 1.40, renderRate)
        } else null
        private val velDacScale = 0.58 + 0.42 * dynamic
        private var ampEnv = 1.0
        private var snareBodyEnv = 1.0
        private var openHatFastEnv = 1.0
        private var cymShimmerEnv = 1.0
        private var pitchEnv = 1.0
        private var kickPopPhase = 0.0
        private var hatClickPhase = 0.0
        private var cymPhase1 = 0.0
        private var cymPhase2 = 0.0
        private val cymBaseToneHz = (baseHz * 5.2).coerceIn(2400.0, 6200.0)
        private val hatClickInc = (5400.0 / renderRate).coerceAtMost(0.42)

        private val samplesPerTick = if (tickRateHz > 0.0) renderRate / tickRateHz else 0.0
        private var tickCounter = 0.0
        private var arpTickCounter = 0
        private val safeArpDiv = patch.arpTickDiv.coerceIn(1, 4)
        private val orderedArpSteps = if (patch.arpMode == 1) arpSteps.reversedArray() else arpSteps
        private var arpIdx = 0
        private var randomArpSemi = orderedArpSteps[0]
        private var steppedAmp = 1.0
        private var steppedPitchMult = 1.0

        private val startDuty = when (patch.waveform) {
            ChipWaveform.PULSE_12_5 -> 0.125
            ChipWaveform.PULSE_25 -> 0.25
            ChipWaveform.PULSE_50 -> 0.50
            ChipWaveform.PULSE_75 -> 0.75
            else -> 0.25
        }
        private val endDuty = if (patch.dutyCycleEnd.isFinite() && patch.dutyCycleEnd > 0f) {
            patch.dutyCycleEnd.coerceIn(0.05f, 0.95f).toDouble()
        } else {
            startDuty
        }

        private var oscPhase = 0.0
        private var ringPhase = 0.0
        private var steppedDuty = startDuty
        private var smoothDuty = startDuty
        private var smoothAmp = 1.0
        private val dutySlew = 1.0 - exp(-dt / .001)
        private val ampSlew = 1.0 - exp(-dt / .00035)
        private val filterEnvSemi = patch.filterEnvSemi.bounded(0f, -36f, 48f).toDouble()
        private val initialSvfCutoff = if (filterEnvSemi != 0.0) {
            (cutoff * semitoneRatio(filterEnvSemi)).coerceIn(180.0, 17500.0)
        } else cutoff
        private var targetSvfCutoff = initialSvfCutoff
        private var smoothSvfCutoff = initialSvfCutoff
        private var lastSvfCutoff = initialSvfCutoff
        private val filterSlew = 1.0 - exp(-(dt * oversample) / 0.0012)
        private var lfsr15Reg = (patch.seed and 0x7FFE) or 1
        private var lfsr7Reg = (patch.seed and 0x7E) or 1
        private var lfsrPhase = 0.0
        private var lfsrOut = 1.0

        private var dpcmPhase = 0.0
        private val dpcmClockStep = lfsrRateHz.coerceIn(4000.0, 33144.0) / renderRate
        private var dpcmAccum = 0.0
        private val dpcmDeltaStep = 2.0 / dacLevels

        private val useNonlinearSid = patch.sidNonlinearFilter
        private val resonantSvf = ResonantSvf(initialSvfCutoff, patch.resonance.bounded(0.707f, 0.5f, 8.0f).toDouble(), renderRate, sidNonlinear = useNonlinearSid)

        private val postChain = PostChainProcessor(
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

        private val clapBurstStart = DoubleArray(4) { b ->
            if (isClap && b > 0) (b * 0.011 + clapRandom.nextDouble(-0.0015, 0.0015)).coerceAtLeast(0.0) else b * 0.011
        }
        private val clapBurstEnv = DoubleArray(4)
        private val clapBurstStarted = BooleanArray(4)
        private val clapBurstStep = exp(-dt / 0.0042)

        private val noiseOnly = patch.waveform.isNoiseOnly
        private val fixedArpMult = semitoneRatio(orderedArpSteps[0].toDouble())
        private val needsRing = patch.waveform == ChipWaveform.SID_RING_MOD ||
            (isCowbell && patch.waveform in setOf(ChipWaveform.PULSE_12_5, ChipWaveform.PULSE_25, ChipWaveform.PULSE_50, ChipWaveform.PULSE_75))
        private val useSidWaveTableSnap = (patch.waveform == ChipWaveform.SID_RING_MOD || useNonlinearSid) &&
            (isKick || isTom || isSnare || patch.voice == DrumVoice.PERC)
        private val needsLfsr = noiseOnly || noiseMix > 0.0 || useSidWaveTableSnap
        private val carrierLimit = if (needsRing) 20000.0 / maxOf(1.0, ringModRatio) else 20000.0

        private fun stepFrameRegisters(sampleIdx: Int) {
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
                val sweepMult = if (sweepSemi != 0.0) semitoneRatio(sweepSemi * pitchEnv) else 1.0
                steppedPitchMult = sweepMult * fixedArpMult
                steppedAmp = ampEnv
                steppedDuty = startDuty + (endDuty - startDuty) * (1.0 - ampEnv)
                if (sampleIdx % oversample == 0 && filterEnvSemi != 0.0) {
                    targetSvfCutoff = (cutoff * semitoneRatio(filterEnvSemi * ampEnv)).coerceIn(180.0, 17500.0)
                }
            }
            if (filterEnvSemi != 0.0 && sampleIdx % oversample == 0) {
                smoothSvfCutoff += filterSlew * (targetSvfCutoff - smoothSvfCutoff)
                if (abs(smoothSvfCutoff - lastSvfCutoff) > 2.0) {
                    resonantSvf.setCutoff(smoothSvfCutoff)
                    lastSvfCutoff = smoothSvfCutoff
                }
            }
        }

        private val useShortRegister = patch.waveform == ChipWaveform.LFSR_7BIT ||
            (patch.waveform != ChipWaveform.LFSR_15BIT && patch.lfsr7Bit)
        private val fixedLfsrStep = lfsrRateHz / renderRate
        private val sweepNoiseClock = isSnare && sweepSemi != 0.0

        private fun stepLfsr(): Double {
            if (!needsLfsr) return lfsrOut
            val lfsrStep = when {
                noiseOnly -> (lfsrRateHz * steppedPitchMult).coerceIn(300.0, 48000.0) / renderRate
                sweepNoiseClock -> {
                    val multiplier = (1.0 + .35 * (steppedPitchMult - 1.0)).coerceIn(.5, 2.5)
                    (lfsrRateHz * multiplier).coerceIn(300.0, 48000.0) / renderRate
                }
                else -> fixedLfsrStep
            }
            lfsrPhase += lfsrStep
            return if (lfsrPhase >= 1.0) {
                val prevLfsr = lfsrOut
                lfsrPhase -= 1.0
                if (useShortRegister) {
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
        }

        private fun stepActiveEnv(t: Double, envAmp: Double): Double = if (isClap) {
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

        private fun stepWaveform(
            t: Double,
            phaseInc: Double,
            ringInc: Double,
            curDuty: Double,
            dutyChange: Double,
            lfsrSample: Double,
            activeEnv: Double
        ): Double {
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

            val kickNoiseGain = if (isKick && noiseMix > 0.0) {
                val fade = ((t - 0.008) / 0.036).coerceIn(0.0, 1.0)
                1.0 - fade * fade * (3.0 - 2.0 * fade)
            } else 1.0
            return (when (patch.waveform) {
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
                        pulse * (1.0 - noiseMix * 0.45) + qNoise * noiseMix * kickNoiseGain
                    } else {
                        pulse
                    }
                }
                ChipWaveform.TRIANGLE_4BIT -> {
                    val tri = chipTriangle4Bit(oscPhase, phaseInc, TRIANGLE_4BIT_TABLE)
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
                    val bodyEnv = if (isSnare) snareBodyEnv else activeEnv
                    val tri = chipTriangle4Bit(oscPhase, phaseInc, TRIANGLE_4BIT_TABLE) * bodyEnv
                    val rawLfsr = ((lfsrSample * activeEnv * dacLevels).roundToInt() / dacLevels)
                    val qLfsr = if (chipSnareLfsrHpf != null && chipSnareBodyBpf != null) {
                        chipSnareLfsrHpf.processHighPass(rawLfsr) * 0.72 + chipSnareBodyBpf.processBandPass(rawLfsr) * 0.48
                    } else rawLfsr
                    tri * (1.0 - noiseMix * 0.42) + qLfsr * noiseMix * 1.12 * kickNoiseGain
                }
                ChipWaveform.SID_RING_MOD -> {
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
        }

        private fun stepVoiceFilter(dacShaped: Double): Double = when {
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

        fun execute(): ShortArray {
            val totalSamples = tail.maxFrames * oversample
            for (i in 0 until totalSamples) {
                if (i % 1024 == 0) checked()
                val t = i * dt
                stepFrameRegisters(i)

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

                val lfsrSample = stepLfsr()
                smoothAmp += ampSlew * (steppedAmp - smoothAmp)
                val envAmp = if (samplesPerTick > 0.0) smoothAmp else steppedAmp
                val activeEnv = stepActiveEnv(t, envAmp)
                val previousDuty = smoothDuty
                smoothDuty += dutySlew * (steppedDuty - smoothDuty)
                val curDuty = smoothDuty
                val dutyChange = curDuty - previousDuty

                val chipSignal = stepWaveform(t, phaseInc, ringInc, curDuty, dutyChange, lfsrSample, activeEnv)
                val dacShaped = if (patch.nonLinearDac) chipNonlinearDac(chipSignal) else chipSignal
                val voiceFiltered = stepVoiceFilter(dacShaped)
                val filterOutput = resonantSvf.process(voiceFiltered)

                val frame = i / oversample
                val attack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * (t / attackSeconds))) else 1.0
                val release = tail.fade(frame)
                val punch = SynthAudioCommon.transientMultiplier(t, transientPunch, 0.015, 0f)
                if (postChain.step(i, voiceRefinement.process(filterOutput, t, instHz), attack * release * level * velGain * punch)) {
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
        val registerPads = when (targetGenre.registerFamily) {
            ChipDrumGenre.NES_NTSC -> NesChipKit.patches(rootNote, scale, random)
            ChipDrumGenre.NES_VRC6 -> NesVrc6Kit.patches(rootNote, scale, random)
            ChipDrumGenre.NES_VRC7 -> NesVrc7Kit.patches(rootNote, scale, random)
            ChipDrumGenre.NES_MMC5 -> NesMmc5Kit.patches(rootNote, scale, random)
            ChipDrumGenre.NES_N163 -> Namco163Kit.patches(rootNote, scale, random)
            ChipDrumGenre.NES_SUNSOFT_5B -> Sunsoft5bKit.patches(rootNote, scale, random)
            ChipDrumGenre.AY_3_8910 -> Ay38910Kit.patches(rootNote, scale, random)
            ChipDrumGenre.HUC6280 -> Huc6280Kit.patches(rootNote, scale, random)
            ChipDrumGenre.SID_8580_PAL -> Sid8580Kit.patches(rootNote, scale, random)
            ChipDrumGenre.SAA1099 -> Saa1099Kit.patches(rootNote, scale, random)
            ChipDrumGenre.AMIGA_PAULA -> AmigaPaulaKit.patches(rootNote, scale, random)
            ChipDrumGenre.GAMEBOY_DMG -> DmgChipKit.patches(rootNote, scale, random)
            ChipDrumGenre.MEGA_DRIVE_PSG -> MegaDrivePsgKit.patches(rootNote, scale, random)
            ChipDrumGenre.SID_6581_PAL -> Sid6581Kit.patches(rootNote, scale, random)
            ChipDrumGenre.ATARI_POKEY_NTSC -> AtariPokeyKit.patches(rootNote, scale, random)
            else -> error("No register engine for ${targetGenre.name}")
        }
        val styled = RegisterChipKits.applyStyle(targetGenre, rootNote, scale, registerPads, random)
        val pads = ChipKitVoicing.prepare(targetGenre, styled, random)
        checked()
        if (activePadIndices.isEmpty()) return pads
        return AudioRenderWorkers.mapIndexed(pads, if (activePadIndices.size < 4) 1 else Int.MAX_VALUE) { index, pad ->
            checked()
            if (index in activePadIndices) pad.copy(pcm = render(checkNotNull(pad.chipPatch), checkCancelled = checked))
            else pad
        }
    }
}
