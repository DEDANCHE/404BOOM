package com.dedanche.sp404companion.core.audio

import kotlin.math.*


enum class DriveCharacter(val label: String) {
    CLEAN("Clean"),
    TAPE_WARMTH("Tape Warmth"),
    TUBE_ASYMMETRIC("Tube (Asymmetric)"),
    WAVEFOLD("Wavefold (Drill)")
}

enum class VintageMode(val label: String) {
    CLEAN_16BIT("Modern 16-bit"),
    VINTAGE_12BIT("Vintage 12-bit (SP-1200)"),
    LOFI_8BIT("Gritty 8-bit")
}

enum class Sub808Click(val label: String) {
    NONE("None"),
    ANALOG_TICK("Analog Tick"),
    TOP_KICK("Top Kick Pop"),
    WOOD_THUD("Wood Thud")
}

enum class GlideCurve(val label: String) {
    EXPONENTIAL("Exponential"),
    LINEAR("Linear"),
    S_CURVE("S-Curve (Drill)")
}

enum class PercMode(val label: String) {
    WOODBLOCK("Woodblock"),
    CONGA("Conga"),
    AGOGO("Agogo")
}

enum class Sub808Genre(
    val label: String,
    val shortLabel: String = label,
    val tagline: String = ""
) {
    ANY("Any 808 Style (Wildcard)", "Any 808", "Surprise cross-genre 808 sub randomization"),
    ACID_303("Acid 303 Squelch", "Acid 303", "Resonant 303 saw/square filter sweep & squelch"),
    AFROBEATS("Afrobeats Sub Bounce", "Afrobeats", "Warm syncopated bounce sub, soft knock & round body"),
    AMAPIANO_LOG("Amapiano Log Sub", "Log Drum", "Woody knock transient, bouncy 2nd/3rd harmonics"),
    BAILE_FUNK("Baile Funk Sub", "Baile Funk", "Tamborzao trunk punch, tube fuzz & bouncy fast drop"),
    BOOM_BAP("Boom-Bap Sub", "Boom-Bap", "Warm rounded punch & tape saturation"),
    DANCEHALL_90S("90s Dancehall / Bashment Sub", "90s Dancehall", "Heavyweight yard sub, rounded punch & octave bounce"),
    DETROIT_REESE("Detroit Reese", "Reese", "Tube saturation, 5th grit & LFO wobble"),
    DNB_ROLLER("DnB Sub Roller", "DnB", "Sustained sub pressure & modulated filter"),
    DONK_BOUNCE("UK Donk / Hard Bounce", "Donk Bounce", "Hollow FM-like octave bounce bass & steep pitch drop"),
    DUB_REGGAE("Dub & Dancehall Sub", "Dub Sub", "Heavyweight warm sine weight & bashment low-end"),
    ELECTRO_808("Electro / TR-808", "Electro 808", "Authentic clean TR-808 long boom"),
    JERSEY_CLUB("Jersey Club Sub", "Jersey", "Fast bouncing club sub, sharp pitch drop & tight release"),
    MIAMI_BASS("Miami Bass 808", "Miami Bass", "Extended booming trunk 808 sine & punchy attack"),
    NEO_SOUL("Neo-Soul Pocket Sub", "Neo-Soul", "Silky warm pocket sine sub, soft attack & tape glow"),
    PHONK_DRIFT("Phonk & Drift 808", "Phonk", "Memphis heavy overdrive & analog tick"),
    TECHNO_RUMBLE("Techno Rumble Sub", "Techno", "Dark warehouse sub pressure, tube rumble & long tail"),
    TRAP_DRILL("Trap & Drill 808", "Trap/Drill", "Clipped wavefold, S-glide & sharp click"),
    UK_GARAGE("UK Garage Organ Sub", "UKG", "Tight organ-sub punch, short snappy decay & bounce"),
    WEST_COAST("West Coast G-Funk", "G-Funk", "Smooth gliding sine wave & round thump"),
    SHATTA("Shatta Heavy Sub", "SHATTA", "Martinican-inspired deep bass, short punch and controlled harmonics"),
    BELE("Bèlè Inspired Sub", "BELE", "Short rounded bass accompaniment"),
    GWO_KA("Gwo Ka Inspired Sub", "GWO KA", "Deep articulated bass accompaniment"),
    DUB_TECHNO("Dub Techno Sub", "DubTech", "Deep clean sine weight, long hypnotic tail & gentle warmth"),
    REGGATON_PERREO("Reggaeton / Neo-Perreo", "Perreo", "Tight club-calibrated dembow sub, clean knock & short decay"),
    BALTIMORE_CLUB("Baltimore / Bmore Club", "Bmore", "Bouncy short club sub, fast pitch drop & gritty punch")
}

enum class MusicalScale(val label: String, val intervals: IntArray) {
    CHROMATIC("Chromatic", intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11)),
    NATURAL_MINOR("Natural Minor (Aeolian)", intArrayOf(0, 2, 3, 5, 7, 8, 10)),
    MINOR_PENTATONIC("Minor Pentatonic", intArrayOf(0, 3, 5, 7, 10)),
    HARMONIC_MINOR("Harmonic Minor", intArrayOf(0, 2, 3, 5, 7, 8, 11)),
    PHRYGIAN("Phrygian (Dark b2)", intArrayOf(0, 1, 3, 5, 7, 8, 10)),
    DORIAN("Dorian", intArrayOf(0, 2, 3, 5, 7, 9, 10)),
    BLUES_MINOR("Minor Blues (b5)", intArrayOf(0, 3, 5, 6, 7, 10)),
    HIRAJOSHI("Hirajoshi (Japanese)", intArrayOf(0, 2, 3, 7, 8)),
    MAJOR("Major", intArrayOf(0, 2, 4, 5, 7, 9, 11));

    fun generateNotes(rootNote: Int, count: Int = 16): List<Int> {
        val notes = ArrayList<Int>(count)
        var oct = 0
        var step = 0
        while (notes.size < count) {
            val semitone = oct * 12 + intervals[step]
            val note = (rootNote + semitone).coerceIn(12, 84)
            notes.add(note)
            step++
            if (step >= intervals.size) {
                step = 0
                oct++
            }
        }
        return notes
    }

    /**
     * Quantizes a target semitone offset relative to [rootNote] onto the nearest scale degree
     * across octaves, avoiding index-assumption bugs on 5-, 6-, 7-, or 12-note scales.
     */
    fun quantizeSemitoneOffset(rootNote: Int, targetOffsetSemis: Int): Int {
        var bestSemi = targetOffsetSemis
        var bestDist = Int.MAX_VALUE
        for (oct in -2..4) {
            for (iv in intervals) {
                val candidate = oct * 12 + iv
                val dist = abs(candidate - targetOffsetSemis)
                if (dist < bestDist) {
                    bestDist = dist
                    bestSemi = candidate
                }
            }
        }
        return (rootNote + bestSemi).coerceIn(12, 84)
    }

    fun fifthNote(rootNote: Int): Int = quantizeSemitoneOffset(rootNote, 7)

    fun octaveNote(rootNote: Int, octaves: Int = 1): Int = (rootNote + 12 * octaves).coerceIn(12, 84)

    /**
     * Returns 4 distinct, scale-quantized melodic stab MIDI notes for Pads 13..16
     * ([Root, 3rd/Color, 5th, Octave] shifted by [baseOctaveShift] semitones).
     */
    fun stabNotes(rootNote: Int, baseOctaveShift: Int = 12): IntArray {
        val effectiveShift = if (rootNote + baseOctaveShift + 12 > 84) baseOctaveShift - 12 else baseOctaveShift
        val colorTarget = if (this == MAJOR) 4 else 3
        val n0 = quantizeSemitoneOffset(rootNote, effectiveShift)
        val n1 = quantizeSemitoneOffset(rootNote, effectiveShift + colorTarget)
        val n2 = quantizeSemitoneOffset(rootNote, effectiveShift + 7)
        val n3 = quantizeSemitoneOffset(rootNote, effectiveShift + 12)
        return intArrayOf(n0, n1, n2, n3)
    }

    companion object {
        /**
         * Folds [rootNote] into the sub-kick fundamental octave (MIDI 28..39, ~41.2..77.8 Hz)
         * so drum kicks sit in key with the sub-bass and melodic pads.
         */
        fun subKickMidiNote(rootNote: Int): Int {
            var n = rootNote
            while (n > 39) n -= 12
            while (n < 28) n += 12
            return n
        }
    }
}

/**
 * Precomputed L1-resident LUTs for hot-loop DSP transcendentals (SVF tan(pi * f / sr) and pitch ratios).
 */
