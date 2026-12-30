package com.dedanche.sp404companion.core.audio

// Rounded medians of one-shots, not synthesis presets. See docs/fm-old-calibration.md.
internal data class DrumReference(
    val count: Int,
    val t95Ms: Int,
    val first10Percent: Int,
    val centroidHz: Int,
    val weightedDbAtUnitPeak: Float
)

internal object DrumReferences {
    private fun hit(n: Int, ms: Int, attack: Int, hz: Int, db: Float) = DrumReference(n, ms, attack, hz, db)

    // One vote per machine with a matching voice. This only guides newly generated sounds.
    private val machineMedians = mapOf(
        DrumVoice.KICK to hit(12, 53, 29, 120, -14.2f),
        DrumVoice.SNARE to hit(12, 54, 33, 705, -12.4f),
        DrumVoice.CLAP to hit(10, 62, 16, 2173, -13.8f),
        DrumVoice.CLOSED_HAT to hit(12, 47, 40, 7547, -15.6f),
        DrumVoice.OPEN_HAT to hit(11, 283, 6, 7730, -9.4f),
        DrumVoice.TOM to hit(13, 184, 16, 405, -11.9f),
        DrumVoice.CYMBAL to hit(12, 532, 6, 5523, -9.4f),
        DrumVoice.RIMSHOT to hit(11, 23, 72, 1819, -17.3f),
        DrumVoice.COWBELL to hit(11, 52, 44, 1516, -15.1f),
        DrumVoice.SHAKER to hit(10, 65, 20, 7683, -13.6f),
        DrumVoice.PERC to hit(4, 117, 9, 2387, -9.9f)
    )

    fun machineMedian(voice: DrumVoice): DrumReference = machineMedians.getValue(voice)

    private val ambient_bell = mapOf(
        DrumVoice.KICK to hit(5, 42, 42, 151, -16.2f),
        DrumVoice.SNARE to hit(4, 99, 29, 2584, -13.5f),
        DrumVoice.CLAP to hit(2, 81, 28, 3490, -16.1f),
        DrumVoice.CLOSED_HAT to hit(1, 52, 38, 10686, -15.0f),
        DrumVoice.OPEN_HAT to hit(1, 212, 12, 9095, -10.8f),
        DrumVoice.TOM to hit(4, 215, 15, 854, -15.0f),
        DrumVoice.CYMBAL to hit(10, 390, 9, 7195, -12.0f),
        DrumVoice.RIMSHOT to hit(3, 36, 65, 2165, -16.8f),
        DrumVoice.COWBELL to hit(12, 130, 20, 3890, -12.4f),
        DrumVoice.SHAKER to hit(6, 98, 5, 7608, -12.6f),
        DrumVoice.PERC to hit(31, 167, 15, 2182, -13.7f)
    )

    private val dancehall_90s = mapOf(
        DrumVoice.KICK to hit(52, 95, 10, 115, -11.5f),
        DrumVoice.SNARE to hit(52, 57, 33, 1491, -14.2f),
        DrumVoice.CLAP to hit(43, 53, 19, 2344, -15.4f),
        DrumVoice.CLOSED_HAT to hit(48, 27, 61, 7726, -16.8f),
        DrumVoice.OPEN_HAT to hit(22, 154, 11, 7195, -10.8f),
        DrumVoice.TOM to hit(19, 125, 16, 289, -11.9f),
        DrumVoice.CYMBAL to hit(21, 661, 2, 5930, -9.7f),
        DrumVoice.RIMSHOT to hit(32, 25, 65, 1939, -17.8f),
        DrumVoice.COWBELL to hit(7, 40, 40, 1968, -15.8f),
        DrumVoice.SHAKER to hit(35, 49, 10, 7093, -14.9f),
        DrumVoice.PERC to hit(47, 50, 40, 1822, -16.6f)
    )

    private val digitone_club = mapOf(
        DrumVoice.KICK to hit(11, 138, 9, 170, -12.7f),
        DrumVoice.SNARE to hit(14, 117, 20, 1753, -13.7f),
        DrumVoice.CLAP to hit(5, 68, 19, 2510, -13.8f),
        DrumVoice.CLOSED_HAT to hit(12, 56, 31, 8403, -13.2f),
        DrumVoice.OPEN_HAT to hit(2, 357, 6, 8064, -9.1f),
        DrumVoice.TOM to hit(55, 181, 22, 1170, -14.6f),
        DrumVoice.CYMBAL to hit(2, 292, 5, 5159, -7.4f),
        DrumVoice.RIMSHOT to hit(2, 43, 58, 4152, -15.5f),
        DrumVoice.COWBELL to hit(5, 85, 37, 3531, -14.7f),
        DrumVoice.SHAKER to hit(5, 103, 7, 7280, -11.5f),
        DrumVoice.PERC to hit(38, 157, 16, 3435, -12.8f)
    )

    private val dx_80s_electro = mapOf(
        DrumVoice.KICK to hit(12, 84, 20, 130, -13.6f),
        DrumVoice.SNARE to hit(14, 60, 37, 1745, -14.4f),
        DrumVoice.CLAP to hit(4, 81, 14, 2464, -16.0f),
        DrumVoice.CLOSED_HAT to hit(37, 31, 54, 10547, -16.5f),
        DrumVoice.OPEN_HAT to hit(20, 196, 11, 9054, -11.2f),
        DrumVoice.TOM to hit(19, 119, 21, 247, -12.8f),
        DrumVoice.CYMBAL to hit(8, 330, 11, 6431, -9.9f),
        DrumVoice.RIMSHOT to hit(8, 18, 84, 1999, -18.0f),
        DrumVoice.COWBELL to hit(7, 85, 37, 3262, -15.9f),
        DrumVoice.SHAKER to hit(11, 70, 7, 7936, -13.7f),
        DrumVoice.PERC to hit(23, 167, 15, 4284, -12.9f)
    )

    private val efm_minimal = mapOf(
        DrumVoice.KICK to hit(14, 92, 18, 140, -13.4f),
        DrumVoice.SNARE to hit(15, 71, 36, 1586, -14.2f),
        DrumVoice.CLAP to hit(5, 87, 13, 2039, -13.6f),
        DrumVoice.CLOSED_HAT to hit(23, 38, 45, 7028, -15.0f),
        DrumVoice.OPEN_HAT to hit(13, 212, 8, 7163, -8.2f),
        DrumVoice.TOM to hit(21, 142, 17, 265, -12.3f),
        DrumVoice.CYMBAL to hit(9, 354, 11, 6152, -10.2f),
        DrumVoice.RIMSHOT to hit(7, 18, 86, 1833, -18.2f),
        DrumVoice.COWBELL to hit(2, 94, 50, 1429, -16.4f),
        DrumVoice.SHAKER to hit(8, 54, 14, 8265, -13.8f),
        DrumVoice.PERC to hit(2, 74, 21, 2125, -14.5f)
    )

    private val fs1r_formant = mapOf(
        DrumVoice.KICK to hit(6, 63, 27, 158, -15.4f),
        DrumVoice.SNARE to hit(6, 136, 17, 2584, -12.3f),
        DrumVoice.CLAP to hit(2, 115, 17, 2566, -14.8f),
        DrumVoice.CLOSED_HAT to hit(32, 31, 54, 10756, -16.7f),
        DrumVoice.OPEN_HAT to hit(17, 212, 11, 9859, -11.2f),
        DrumVoice.TOM to hit(6, 228, 16, 631, -12.3f),
        DrumVoice.CYMBAL to hit(3, 407, 15, 6152, -12.7f),
        DrumVoice.RIMSHOT to hit(2, 27, 69, 2438, -17.1f),
        DrumVoice.COWBELL to hit(6, 70, 37, 3396, -15.3f),
        DrumVoice.SHAKER to hit(7, 92, 7, 7280, -13.3f),
        DrumVoice.PERC to hit(63, 121, 27, 3394, -14.4f)
    )

    private val gabber_dist_fm = mapOf(
        DrumVoice.KICK to hit(22, 138, 8, 111, -12.2f),
        DrumVoice.SNARE to hit(33, 84, 28, 1873, -13.8f),
        DrumVoice.CLAP to hit(4, 71, 22, 2845, -13.9f),
        DrumVoice.CLOSED_HAT to hit(11, 41, 48, 8125, -15.7f),
        DrumVoice.OPEN_HAT to hit(6, 152, 14, 7339, -10.4f),
        DrumVoice.TOM to hit(26, 143, 14, 161, -12.3f),
        DrumVoice.CYMBAL to hit(13, 409, 6, 7200, -9.5f),
        DrumVoice.RIMSHOT to hit(3, 21, 67, 1224, -19.6f),
        DrumVoice.SHAKER to hit(3, 92, 1, 8388, -13.7f),
        DrumVoice.PERC to hit(27, 91, 22, 2292, -13.8f)
    )

    private val industrial_clang = mapOf(
        DrumVoice.KICK to hit(16, 168, 7, 191, -9.8f),
        DrumVoice.SNARE to hit(32, 128, 25, 3608, -12.5f),
        DrumVoice.CLAP to hit(3, 143, 11, 3013, -11.3f),
        DrumVoice.CLOSED_HAT to hit(12, 49, 31, 9310, -14.4f),
        DrumVoice.OPEN_HAT to hit(4, 165, 16, 9239, -9.3f),
        DrumVoice.TOM to hit(18, 292, 13, 592, -10.1f),
        DrumVoice.CYMBAL to hit(8, 276, 13, 5965, -11.5f),
        DrumVoice.RIMSHOT to hit(3, 76, 44, 2700, -12.9f),
        DrumVoice.COWBELL to hit(2, 68, 43, 4228, -14.4f),
        DrumVoice.SHAKER to hit(2, 72, 6, 5012, -13.2f),
        DrumVoice.PERC to hit(34, 122, 16, 5146, -11.5f)
    )

    private val liquid_dnb = mapOf(
        DrumVoice.KICK to hit(73, 91, 10, 133, -13.6f),
        DrumVoice.SNARE to hit(64, 92, 24, 995, -14.0f),
        DrumVoice.CLAP to hit(11, 41, 31, 3642, -18.0f),
        DrumVoice.CLOSED_HAT to hit(62, 76, 26, 4281, -15.8f),
        DrumVoice.OPEN_HAT to hit(7, 174, 8, 3927, -13.1f),
        DrumVoice.TOM to hit(11, 82, 20, 232, -15.1f),
        DrumVoice.CYMBAL to hit(24, 152, 14, 3698, -13.1f),
        DrumVoice.RIMSHOT to hit(10, 38, 48, 1936, -14.0f),
        DrumVoice.SHAKER to hit(7, 155, 7, 5063, -14.3f),
        DrumVoice.PERC to hit(20, 145, 24, 1343, -16.9f)
    )

    private val lofi_tx81z = mapOf(
        DrumVoice.KICK to hit(40, 79, 7, 88, -12.3f),
        DrumVoice.SNARE to hit(34, 37, 25, 1223, -14.9f),
        DrumVoice.CLAP to hit(2, 60, 55, 2551, -18.2f),
        DrumVoice.CLOSED_HAT to hit(46, 38, 46, 5954, -16.5f),
        DrumVoice.OPEN_HAT to hit(15, 217, 10, 5742, -10.8f),
        DrumVoice.TOM to hit(6, 178, 15, 338, -12.8f),
        DrumVoice.CYMBAL to hit(7, 724, 6, 2790, -11.9f),
        DrumVoice.RIMSHOT to hit(3, 98, 0, 1879, -15.2f),
        DrumVoice.COWBELL to hit(2, 70, 35, 1350, -13.5f),
        DrumVoice.SHAKER to hit(8, 67, 3, 7529, -15.6f),
        DrumVoice.PERC to hit(21, 31, 35, 2022, -19.3f)
    )

    private val volca_metallic = mapOf(
        DrumVoice.KICK to hit(7, 251, 10, 421, -11.2f),
        DrumVoice.SNARE to hit(22, 146, 22, 4701, -12.5f),
        DrumVoice.CLAP to hit(2, 144, 11, 3004, -12.4f),
        DrumVoice.CLOSED_HAT to hit(5, 61, 24, 8979, -14.5f),
        DrumVoice.OPEN_HAT to hit(1, 328, 5, 7882, -3.0f),
        DrumVoice.TOM to hit(10, 250, 16, 604, -11.3f),
        DrumVoice.CYMBAL to hit(9, 286, 8, 6916, -12.1f),
        DrumVoice.RIMSHOT to hit(2, 78, 52, 5077, -13.8f),
        DrumVoice.COWBELL to hit(7, 81, 37, 3531, -14.7f),
        DrumVoice.SHAKER to hit(5, 103, 7, 7129, -11.5f),
        DrumVoice.PERC to hit(42, 158, 15, 4631, -11.5f)
    )

    private val west_coast_fm = mapOf(
        DrumVoice.KICK to hit(7, 84, 13, 155, -14.7f),
        DrumVoice.SNARE to hit(6, 136, 17, 2584, -12.3f),
        DrumVoice.CLAP to hit(3, 87, 24, 3201, -13.7f),
        DrumVoice.CLOSED_HAT to hit(2, 57, 29, 9257, -11.4f),
        DrumVoice.OPEN_HAT to hit(2, 270, 8, 8488, -6.9f),
        DrumVoice.TOM to hit(30, 196, 17, 377, -11.9f),
        DrumVoice.CYMBAL to hit(4, 381, 17, 4685, -13.0f),
        DrumVoice.RIMSHOT to hit(3, 36, 65, 2165, -16.8f),
        DrumVoice.COWBELL to hit(6, 70, 37, 3396, -15.3f),
        DrumVoice.SHAKER to hit(7, 92, 7, 7280, -13.3f),
        DrumVoice.PERC to hit(71, 121, 27, 2938, -14.6f)
    )

    private val new_jack_swing = mapOf(
        DrumVoice.KICK to hit(18, 130, 13, 184, -12.7f),
        DrumVoice.SNARE to hit(23, 67, 33, 2235, -13.0f),
        DrumVoice.CLAP to hit(4, 62, 30, 4093, -16.9f),
        DrumVoice.CLOSED_HAT to hit(8, 33, 54, 9196, -15.8f),
        DrumVoice.OPEN_HAT to hit(6, 323, 8, 9160, -10.4f),
        DrumVoice.TOM to hit(18, 118, 25, 1012, -13.7f),
        DrumVoice.CYMBAL to hit(5, 282, 37, 8642, -15.7f),
        DrumVoice.RIMSHOT to hit(8, 25, 61, 2414, -14.7f),
        DrumVoice.COWBELL to hit(6, 95, 51, 7942, -15.6f),
        DrumVoice.SHAKER to hit(13, 75, 7, 9450, -14.0f),
        DrumVoice.PERC to hit(4, 37, 24, 2591, -15.3f)
    )

    private val uk_garage = mapOf(
        DrumVoice.KICK to hit(16, 129, 6, 119, -12.4f),
        DrumVoice.SNARE to hit(29, 109, 11, 2199, -13.8f),
        DrumVoice.CLAP to hit(8, 62, 20, 2462, -14.7f),
        DrumVoice.CLOSED_HAT to hit(13, 50, 29, 7645, -14.4f),
        DrumVoice.OPEN_HAT to hit(2, 171, 16, 5737, -11.9f),
        DrumVoice.TOM to hit(13, 191, 17, 209, -12.6f),
        DrumVoice.CYMBAL to hit(2, 465, 9, 4460, -11.2f),
        DrumVoice.RIMSHOT to hit(5, 20, 69, 718, -17.0f),
        DrumVoice.PERC to hit(14, 57, 37, 1015, -15.7f)
    )

    private val dub_techno = mapOf(
        DrumVoice.KICK to hit(31, 102, 8, 88, -10.9f),
        DrumVoice.SNARE to hit(20, 66, 35, 1215, -15.0f),
        DrumVoice.CLAP to hit(10, 62, 18, 2413, -12.9f),
        DrumVoice.CLOSED_HAT to hit(13, 42, 59, 8047, -18.0f),
        DrumVoice.OPEN_HAT to hit(2, 225, 6, 6576, -10.4f),
        DrumVoice.TOM to hit(11, 187, 13, 875, -13.6f),
        DrumVoice.CYMBAL to hit(3, 465, 4, 5050, -7.7f),
        DrumVoice.RIMSHOT to hit(12, 33, 67, 1470, -16.5f),
        DrumVoice.SHAKER to hit(3, 302, 0, 4097, -9.8f),
        DrumVoice.PERC to hit(25, 104, 33, 1023, -14.9f)
    )

    private val amapiano_log = mapOf(
        DrumVoice.KICK to hit(48, 89, 11, 109, -11.8f),
        DrumVoice.SNARE to hit(48, 45, 44, 1913, -14.9f),
        DrumVoice.CLAP to hit(28, 51, 24, 2351, -15.2f),
        DrumVoice.CLOSED_HAT to hit(46, 45, 45, 6987, -15.9f),
        DrumVoice.OPEN_HAT to hit(19, 252, 6, 7143, -10.2f),
        DrumVoice.TOM to hit(96, 158, 24, 456, -14.4f),
        DrumVoice.CYMBAL to hit(17, 466, 8, 5145, -10.8f),
        DrumVoice.RIMSHOT to hit(46, 24, 68, 2544, -17.3f),
        DrumVoice.COWBELL to hit(10, 121, 47, 3301, -19.4f),
        DrumVoice.SHAKER to hit(36, 73, 2, 7479, -13.9f),
        DrumVoice.PERC to hit(45, 74, 27, 1333, -16.3f)
    )

    fun fm(genre: FmDrumGenre, voice: DrumVoice): DrumReference? = when (genre) {
        FmDrumGenre.AMBIENT_BELL -> ambient_bell[voice]
        FmDrumGenre.DANCEHALL_90S -> dancehall_90s[voice]
        FmDrumGenre.DIGITONE_CLUB -> digitone_club[voice]
        FmDrumGenre.DX_80S_ELECTRO -> dx_80s_electro[voice]
        FmDrumGenre.EFM_MINIMAL -> efm_minimal[voice]
        FmDrumGenre.FS1R_FORMANT -> fs1r_formant[voice]
        FmDrumGenre.GABBER_DIST_FM -> gabber_dist_fm[voice]
        FmDrumGenre.INDUSTRIAL_CLANG -> industrial_clang[voice]
        FmDrumGenre.LIQUID_DNB -> liquid_dnb[voice]
        FmDrumGenre.LOFI_TX81Z -> lofi_tx81z[voice]
        FmDrumGenre.VOLCA_METALLIC -> volca_metallic[voice]
        FmDrumGenre.WEST_COAST_FM -> west_coast_fm[voice]
        FmDrumGenre.NEW_JACK_SWING -> new_jack_swing[voice]
        FmDrumGenre.UK_GARAGE -> uk_garage[voice]
        FmDrumGenre.DUB_TECHNO -> dub_techno[voice]
        FmDrumGenre.AMAPIANO_LOG -> amapiano_log[voice]
        // Nearest measured families, retaining the target genre's operator patch.
        FmDrumGenre.IDM_GLITCH -> efm_minimal[voice]
        FmDrumGenre.HYPERPOP -> volca_metallic[voice]
        FmDrumGenre.FOOTWORK_JUKE -> dx_80s_electro[voice]
        FmDrumGenre.ANY -> null
    }
}
