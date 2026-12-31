package com.dedanche.sp404companion.core.audio

import kotlin.math.ln
import kotlin.math.pow

/** External one-shot medians, applied once when a new kit is generated. See docs/mlt-calibration.md. */
internal object MalletCalibration {
    // Dominant frequencies of the three register groups, measured D20 in ms, attack HF energy in %.
    private class Curve(
        val low: Float, val mid: Float, val high: Float,
        val a: Float, val b: Float, val c: Float, val hf: Float
    ) {
        fun duration(hz: Float): Float {
            fun between(x: Float, y: Float, start: Float, end: Float): Float {
                val t = (ln(hz / x) / ln(y / x)).coerceIn(0f, 1f)
                return start * (end / start).pow(t)
            }
            return if (hz < mid) between(low, mid, a, b) else between(mid, high, b, c)
        }
    }

    private val openBar = Curve(313.5f, 638.7f, 1469.2f, 180f, 150f, 90f, 3.33f)
    private val hardVibe = Curve(443.8f, 878.9f, 2352.5f, 4555f, 2910f, 410f, 2.78f)
    private val kalimba = Curve(295.9f, 558.1f, 927.2f, 540f, 335f, 140f, 2.66f)
    private val mavembe = Curve(184.6f, 388.2f, 665f, 1150f, 1365f, 790f, 37.84f)
    private val nyamaropa = Curve(215.3f, 471.7f, 839.4f, 810f, 1020f, 430f, 30.99f)
    private val mutedBar = Curve(451.2f, 969.7f, 1532.2f, 60f, 50f, 60f, 1.55f)
    private val softVibe = Curve(328.1f, 697.3f, 1318.4f, 4365f, 3480f, 1640f, 0.04f)
    private val hardBar = Curve(522.9f, 1045.9f, 2261.7f, 120f, 170f, 135f, 1.56f)
    private val softBar = Curve(314.9f, 610.8f, 1215.8f, 300f, 205f, 170f, 0.36f)
    private val tradBar = Curve(351.6f, 700.2f, 1385.7f, 195f, 220f, 170f, 2.67f)
    private val marimba = Curve(131.8f, 436.5f, 1356.4f, 1805f, 870f, 370f, 0.23f)
    private val hardXylo = Curve(527.3f, 1582f, 3169.9f, 320f, 230f, 110f, 44.37f)
    private val mediumXylo = Curve(527.3f, 1582f, 3169.9f, 530f, 250f, 130f, 5.22f)
    private val softXylo = Curve(527.3f, 1582f, 3169.9f, 755f, 240f, 110f, 0.04f)
    private val box = Curve(824.7f, 1397.5f, 2274.9f, 785f, 335f, 360f, 1.24f)
    private val celesta = Curve(155.3f, 392.6f, 1110.4f, 2080f, 2060f, 1680f, 0.09f)
    private val handpan = Curve(146.8f, 293.7f, 587.3f, 1650f, 1180f, 680f, 0.45f)

    // Art direction relative to the reference, not additional recorded instruments.
    private class Voicing(val curve: Curve, val sustain: Float, val contact: Float, val body: Float)

    private fun voicing(style: MalletGenre): Voicing = when (style) {
        MalletGenre.ANY -> error("Resolve MLT style before calibration")
        MalletGenre.CONCERT_MARIMBA -> Voicing(marimba, 1f, -.02f, .025f)
        MalletGenre.BASS_MARIMBA -> Voicing(marimba, 1.10f, -.04f, .05f)
        MalletGenre.LOFI_DUSTY_MARIMBA -> Voicing(marimba, .75f, -.025f, -.015f)
        MalletGenre.GUATEMALAN_CHIRMIA -> Voicing(marimba, .65f, .035f, .035f)
        MalletGenre.MARIMBA_ROLLS -> Voicing(marimba, .65f, -.045f, -.015f)

        MalletGenre.ORCHESTRAL_XYLOPHONE -> Voicing(hardXylo, 1f, -.025f, .005f)
        MalletGenre.ORCHESTRAL_XYLO_ROLLS -> Voicing(mediumXylo, .80f, -.04f, -.015f)
        MalletGenre.JAZZ_RAGTIME_XYLO -> Voicing(mediumXylo, .94f, .025f, .025f)
        MalletGenre.VINTAGE_XYLO -> Voicing(softXylo, .77f, -.02f, .015f)
        MalletGenre.DEAD_STROKE_XYLO -> Voicing(hardXylo, .80f, -.055f, -.045f)

        MalletGenre.MANDE_BALAFON -> Voicing(tradBar, 1f, -.015f, .025f)
        MalletGenre.GHANAIAN_GYIL -> Voicing(softBar, 1.25f, -.04f, .045f)
        MalletGenre.CHOPI_TIMBILA -> Voicing(hardBar, 1f, .04f, .01f)
        MalletGenre.CASSETTE_BALAFON -> Voicing(openBar, 1.08f, -.035f, -.01f)
        MalletGenre.AFRO_GROOVE_BALAFON -> Voicing(openBar, .92f, .02f, -.02f)

        MalletGenre.CEL_CONCERT -> Voicing(celesta, .85f, -.015f, .025f)
        MalletGenre.CEL_SOFT -> Voicing(celesta, .78f, -.025f, .03f)
        MalletGenre.CEL_BRIGHT -> Voicing(celesta, .72f, .065f, -.02f)
        MalletGenre.CEL_DREAMY -> Voicing(celesta, 1.15f, -.035f, .035f)
        MalletGenre.CEL_VINTAGE -> Voicing(celesta, .55f, -.01f, -.02f)

        MalletGenre.KAL_CLASSIC -> Voicing(kalimba, 1f, -.01f, .015f)
        MalletGenre.KAL_WARM -> Voicing(kalimba, 1.13f, -.03f, .035f)
        MalletGenre.KAL_BRIGHT -> Voicing(kalimba, .91f, .045f, -.025f)
        MalletGenre.KAL_DEEP -> Voicing(kalimba, 1.32f, -.035f, .05f)
        MalletGenre.KAL_MBIRA -> Voicing(nyamaropa, 1f, -.015f, .035f)

        MalletGenre.MUB_CLASSIC -> Voicing(box, 1f, .015f, .01f)
        MalletGenre.MUB_ANTIQUE -> Voicing(box, 1.12f, -.035f, .03f)
        MalletGenre.MUB_CRYSTAL -> Voicing(box, 1.4f, .045f, -.03f)
        MalletGenre.MUB_DARK -> Voicing(box, .95f, -.04f, .04f)
        MalletGenre.MUB_BROKEN -> Voicing(box, .72f, .03f, -.02f)

        MalletGenre.VIB_CONCERT -> Voicing(hardVibe, .92f, .04f, .015f)
        MalletGenre.VIB_JAZZ -> Voicing(softVibe, 1f, -.02f, .03f)
        MalletGenre.VIB_SOUL -> Voicing(hardVibe, .82f, .015f, .025f)
        MalletGenre.VIB_MOTOR_OFF -> Voicing(hardVibe, 1f, .025f, -.01f)
        MalletGenre.VIB_DARK -> Voicing(softVibe, .94f, -.025f, .04f)
        MalletGenre.HNP_KURD -> Voicing(handpan, 1f, -.015f, .025f)
        MalletGenre.HNP_CELTIC -> Voicing(handpan, 1.12f, .02f, .01f)
        MalletGenre.HNP_DEEP -> Voicing(handpan, 1.24f, -.035f, .05f)
        MalletGenre.HNP_MUTED -> Voicing(handpan, .55f, .03f, -.03f)
        MalletGenre.HNP_AMBIENT -> Voicing(handpan, 1.38f, -.03f, .04f)
    }

    fun apply(style: MalletGenre, p: MalletBarPatch): MalletBarPatch {
        val v = voicing(style)
        val muted = p.instrument == MalletInstrument.BALAFON && p.articulation == MalletArticulation.DEAD_STROKE
        val curve = if (muted) mutedBar else v.curve
        val hz = p.fundamentalHz
        val mbira = style == MalletGenre.KAL_MBIRA
        val d20 = when {
            // The renderer applies the dead-stroke shortening after patch generation.
            muted -> curve.duration(hz) / .24f
            mbira -> .8f * curve.duration(hz) + .2f * mavembe.duration(hz)
            else -> curve.duration(hz)
        }
        // D20 includes room, beating and mechanisms. Pull the model partway towards a
        // single exponential, preserving the original kit spread and limiting long tails.
        val nominal = 3f * d20 * v.sustain
        val knee = if (p.instrument.usesWoodDecay()) 2900f else 2300f
        val excess = (nominal - knee).coerceAtLeast(0f)
        val target = nominal.coerceAtMost(knee) + excess / (1f + excess / 1600f)
        val scale = (target / p.decayT60Ms).pow(.55f).coerceIn(.60f, 1.65f)
        val brightness = (ln((curve.hf + .5f) / 3f) * .022f).coerceIn(-.04f, .055f)
        // Keep the measured register curve and vary the contact on each new strike.
        val gesture = PadVariation.from(p.seed, 0)
        val contactSpread = when {
            muted -> .018f
            mbira -> .026f
            p.instrument.usesWoodDecay() -> .048f
            else -> .034f
        }
        // Short struck bars: median E10 29%, E50 85%. Keep the measured register tuning.
        val dryBar = p.instrument.usesWoodDecay() && !muted && !mbira
        val contact = brightness + v.contact + gesture.force * contactSpread + if (dryBar) .014f else 0f
        return p.copy(
            decayMs = p.decayMs * scale * if (dryBar) .975f else 1f,
            malletHardness = p.malletHardness + contact,
            strikePosition = p.strikePosition + gesture.texture * (if (muted) .006f else .018f),
            toneHz = p.toneHz * (1f + contact * 1.25f),
            woodDamping = p.woodDamping - contact * .55f + when {
                muted -> 0f
                curve == marimba -> .018f
                curve == kalimba -> .026f
                else -> 0f
            },
            resonatorMix = p.resonatorMix + v.body + (if (muted) 0f else .024f * gesture.length) +
                (if (curve == marimba) .018f else 0f),
            buzzAmount = when {
                muted -> p.buzzAmount * .65f
                mbira -> p.buzzAmount * 1.07f
                else -> p.buzzAmount
            }
        ).validated()
    }
}
