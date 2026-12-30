package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.audio.DrumVoice.*

/**
 * Rounded one-shot medians. A missing measurement keeps the machine/style blend.
 * See docs/va-calibration.md for the source groups and minimum population.
 * Values are resolved during patch generation, never in the sample loop.
 */
internal class VaReference(
    private val kick: Int, private val snare: Int?, private val clap: Int?,
    private val closed: Int?, private val open: Int?, private val tom: Int?,
    private val cymbal: Int?, private val rim: Int?, private val shaker: Int?, private val bell: Int?,
    private val kickAttack: Int, private val snarePeak: Int?,
    private val snareCentroid: Int?, private val hatCentroid: Int?
) {
    // Scale time constants relative to measured T95 on the same circuit. The main
    // kick, snare and mid tom stand in for their short/soft/tuned counterparts.
    fun decayScale(center: DrumPatch, style: Float, flavor: KitFlavor): Float {
        val tr808 = center.rhythmModel == VaRhythmModel.TR808
        val ratio = when (center.voice) {
            KICK -> kick / (if (tr808) 330.6f else 115f)
            SNARE -> snare?.div(if (tr808) 40.2f else 79.9f)
            CLAP -> clap?.div(if (tr808) 63.3f else 68.1f)
            CLOSED_HAT -> closed?.div(if (tr808) 27.1f else 46.4f)
            OPEN_HAT -> open?.div(if (tr808) 270.4f else 143.1f)
            TOM -> tom?.div(if (tr808) 84.7f else 128.4f)
            // External cymbal pools mix rides and crashes. Move the 909 pair
            // together relative to the crash to retain the factory contrast.
            CYMBAL -> cymbal?.div(if (tr808) 513.8f else 499.2f)
            RIMSHOT -> rim?.div(if (tr808) 7.2f else 16.8f)
            SHAKER -> if (tr808) shaker?.div(21.6f) else null
            COWBELL -> if (tr808) bell?.div(87.1f) else null
            PERC -> null // A generic tom or rim is a poor proxy for a conga or clave.
        } ?: return style
        if (center.voice == KICK) {
            if (!tr808) {
                // All three bass drums share a reference. Limit independent patch
                // variation so the long/normal/short ordering survives the 6% jitter.
                val target = ratio.coerceIn(.75f, 1.35f)
                return target * (1f + .19f * (style - 1f)).coerceIn(.94f, 1.06f)
            }
            // Bass-led kits retain their sustained 808. Drum-led kits use shorter bodies.
            val weight = when (flavor) {
                KitFlavor.TR808_MIAMI_BASS, KitFlavor.TR808_ELECTRO_808 -> .26f
                KitFlavor.TR808_TRAP_DRILL, KitFlavor.TR808_DRILL_UK_SLIDE,
                KitFlavor.TR808_PHONK_DRIFT -> .47f
                else -> .76f
            }
            return style + weight * (ratio.coerceIn(.22f, 1.2f) - style)
        }
        val weight = when (center.voice) {
            SNARE, CLAP, CLOSED_HAT, OPEN_HAT -> .46f
            TOM, RIMSHOT -> .35f
            else -> .25f
        }
        return style + weight * (ratio.coerceIn(.58f, 1.65f) - style)
    }

    fun pitchScale(center: DrumPatch, style: Float): Float {
        if (center.voice != SNARE || snarePeak == null) return style
        // A band peak can be an upper mode. Keep both snare levels near the shell tuning.
        val target = (snarePeak / center.pitchHz).coerceIn(.88f, 1.28f)
        return style + .32f * (target - style)
    }

    fun toneScale(center: DrumPatch): Float {
        val tr808 = center.rhythmModel == VaRhythmModel.TR808
        val ratio = when (center.voice) {
            CLOSED_HAT, OPEN_HAT -> hatCentroid?.div(if (tr808) 10702f else 7213f)
            SNARE -> snareCentroid?.div(if (tr808) 1785f else 1846f)
            else -> null
        } ?: return 1f
        val influence = when (center.voice) {
            OPEN_HAT -> .41f
            CLOSED_HAT -> .34f
            else -> .36f
        }
        return 1f + influence * (ratio - 1f).coerceIn(-.55f, .45f)
    }

    fun snappyOffset(): Float = snareCentroid?.let {
        ((it - 1800f) / 10000f).coerceIn(-.11f, .12f)
    } ?: 0f

    fun kickPunch(): Float = ((kickAttack - 10f) * .014f).coerceIn(-.09f, .10f)

    companion object {
        // T95 ms: BD, SD, CP, CH, OH, TM, CY, RM, SH, CB. Then BD energy at 10 ms (%),
        // SD band peak, SD centroid and CH centroid (Hz). Null means fewer than five takes.
        private val byFlavor = mapOf(
            KitFlavor.TR808_AFROBEATS          to VaReference(  89,   40,   53,   43,  236,  137,  452,   23,   66, null,   11,  280, 1968, 7041),
            KitFlavor.TR808_AMAPIANO_LOG       to VaReference(  90,   40,   53,   42,  229,  125,  395,   24,   65,  136,   11,  280, 1968, 7173),
            KitFlavor.TR808_BAILE_FUNK         to VaReference( 160,   53,  129,   39,  147,   81,  318, null,   81, null,    7,  248, 2311, 8581),
            KitFlavor.TR808_BOOM_BAP           to VaReference(  95,   66,   79,   60,  199,  254,  321,   37, null, null,    7,  217, 1541, 5678),
            KitFlavor.TR808_DANCEHALL_90S      to VaReference(  99,   58,   53,   29,  118,   89,  665,   25,   49,   40,   11,  215, 1763, 7967),
            KitFlavor.TR808_DRILL_UK_SLIDE     to VaReference( 101,   45,   46,   25, null, null,  641,   22, null, null,   11,  334, 3166, 7724),
            KitFlavor.TR808_DUB_REGGAE         to VaReference(  95,   54,   62,   31, null,  174, null,   44, null, null,    4,  242,  810, 7647),
            KitFlavor.TR808_ELECTRO_808        to VaReference(  81,   45,   80,   39,  166,   87,  372, null,   23, null,   18,  178,  697, 10255),
            KitFlavor.TR808_LOFI_CHILL         to VaReference(  78,   32, null,   40,  204, null,  645, null,   69, null,    8,  221,  881, 4590),
            KitFlavor.TR808_MIAMI_BASS         to VaReference( 128, null,   85,   39,  144,   89,  333, null,   23, null,    9, null, null, 10071),
            KitFlavor.TR808_NEO_SOUL           to VaReference(  92,   54,   55,   50,  195,  139,  568, null,   98, null,   11,  246, 1541, 7507),
            KitFlavor.TR808_PHONK_DRIFT        to VaReference( 119,   63,   45,   80, null, null, null,   67, null,  220,   11,  237, 2761, 6336),
            KitFlavor.TR808_SYNTHWAVE_80S      to VaReference(  53,   48, null, null, null, null,  528, null, null, null,   17,  156,  550, null),
            KitFlavor.TR808_TRAP_DRILL         to VaReference( 107,   49,   53,   27,  211,  181,  641,   27,   66, null,   10,  296, 2665, 7748),
            KitFlavor.TR808_WEST_COAST         to VaReference( 125,   65,   70,   36,  166, null,  527,   31,   76, null,   10,  232, 2505, 9443),
            KitFlavor.TR808_SHATTA             to VaReference( 102,   59,   53,   31,  139,  134,  459,   27,   49,   40,   10,  226, 1467, 8089),
            KitFlavor.TR909_ACID_RAVE          to VaReference( 129,   54, null,   37,  148,  151,  459, null, null, null,    7,  167,  731, 7270),
            KitFlavor.TR909_DETROIT_TECHNO     to VaReference( 123,   54,   64,   39,  147,  153,  480, null, null, null,    6,  167,  597, 9220),
            KitFlavor.TR909_DISCO_BOOGIE       to VaReference(  83,   45,   68,   45,  166,  132,  597, null, null, null,   13,  223, 1233, 8110),
            KitFlavor.TR909_DNB_JUNGLE         to VaReference(  94,   78,   41,  101,  174,   82,  142,   38, null, null,   11,  210,  958, 4079),
            KitFlavor.TR909_FRENCH_HOUSE       to VaReference( 150,   45,   68,   48, null, null, null, null, null, null,    3,  176,  550, 8287),
            KitFlavor.TR909_HARDCORE_909       to VaReference( 138,   58, null,   42,  150,  168,  474, null, null, null,    8,  167, 1161, 7828),
            KitFlavor.TR909_HOUSE_909          to VaReference( 151,   54,   64,   43, null,  155,  519, null, null, null,    4,  167,  597, 8167),
            KitFlavor.TR909_INDUSTRIAL_EBM     to VaReference( 131,   56,   85,   43,  143,  138,  400, null, null, null,    9,  167, 1148, 8547),
            KitFlavor.TR909_JERSEY_CLUB        to VaReference( 102,   41,   52,   23,  235,  225,  523,   26, null,   44,   10,  264, 2634, 7683),
            KitFlavor.TR909_REGGAETON          to VaReference( 108,   57,   54,   37,  144,  139,  397,   34,   67, null,    9,  237, 1276, 7863),
            KitFlavor.TR909_TECH_HOUSE_GROOVE  to VaReference( 139, null,   63,   41, null, null, null, null, null, null,    4, null, null, 8115),
            KitFlavor.TR909_TECHNO_CLUB        to VaReference( 166,   54,   60,   41,  150,  160,  518, null, null, null,    5,  167,  673, 8047),
            KitFlavor.TR909_UK_GARAGE          to VaReference( 152, null,   65,   43, null,  197, null, null, null, null,    3, null, null, 8468),
            KitFlavor.TR909_HARDGROOVE         to VaReference( 120,   54,   60,   40, null,  151,  459, null, null, null,    7,  167,  960, 7680),
            KitFlavor.TR909_TRANCE             to VaReference( 154, null,   64,   45, null,  211, null, null, null, null,    3, null, null, 8184),
            KitFlavor.TR909_BREAKS             to VaReference(  92,   58,   64,   46,  169,   80,  358,   29,   81, null,   10,  221, 1291, 6521)
        )

        operator fun get(flavor: KitFlavor): VaReference? = byFlavor[when (flavor) {
            KitFlavor.TR808_ELECTRO_FUNK -> KitFlavor.TR808_ELECTRO_808
            KitFlavor.TR909_MICRO_HOUSE -> KitFlavor.TR909_HOUSE_909
            KitFlavor.TR909_AFRO_TECH -> KitFlavor.TR909_TECHNO_CLUB
            else -> flavor
        }]
    }
}
