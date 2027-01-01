package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

// Median T90 in ms and first-50-ms energy centroid in Hz. See docs/hyb-reference-touch.md.
// Rows follow kick, snare, closed hat, open hat, tom, clap, cymbal.
private enum class StrikeReference(val ms: IntArray, val hz: IntArray) {
    BOOM(intArrayOf(105, 45, 47, 181, 126, 62, 197), intArrayOf(132, 1256, 6497, 6431, 370, 2361, 6332)),
    TRAP(intArrayOf(109, 54, 26, 179, 118, 53, 255), intArrayOf(134, 2859, 9229, 7986, 372, 2925, 6433)),
    BRAZIL(intArrayOf(159, 45, 25, 204, 118, 62, 308), intArrayOf(155, 2740, 7814, 7089, 307, 2661, 7938)),
    MEMPHIS(intArrayOf(86, 47, 39, 223, 121, 52, 285), intArrayOf(140, 1797, 7808, 6798, 283, 2754, 7433)),
    AFRO(intArrayOf(61, 31, 32, 208, 122, 46, 0), intArrayOf(122, 1591, 7511, 7120, 282, 2481, 0)),
    HIPHOP(intArrayOf(102, 52, 33, 197, 112, 62, 212), intArrayOf(158, 1752, 8164, 8735, 313, 2870, 5929)),
    DANCE(intArrayOf(68, 44, 23, 0, 92, 41, 0), intArrayOf(129, 1569, 7956, 0, 237, 2312, 0)),
    REGGAETON(intArrayOf(97, 51, 32, 113, 0, 49, 194), intArrayOf(369, 1337, 8081, 10220, 0, 2760, 6977)),
    MACHINE(intArrayOf(0, 0, 31, 0, 114, 56, 356), intArrayOf(0, 0, 7648, 0, 241, 1932, 6131))
}

private fun HybridVoicing.referenceFor(index: Int): StrikeReference = when (this) {
        HybridVoicing.BOOM, HybridVoicing.JAZZ, HybridVoicing.SOUL -> StrikeReference.BOOM
        HybridVoicing.DRILL, HybridVoicing.HOODTRAP, HybridVoicing.RAGE -> StrikeReference.TRAP
        HybridVoicing.IDM, HybridVoicing.DETROIT, HybridVoicing.EBM, HybridVoicing.DUB ->
            if (StrikeReference.MACHINE.ms[index] > 0) StrikeReference.MACHINE else StrikeReference.TRAP
        HybridVoicing.BAILE -> StrikeReference.BRAZIL
        HybridVoicing.PHONK, HybridVoicing.GRIME -> StrikeReference.MEMPHIS
        HybridVoicing.AMA -> StrikeReference.AFRO
        HybridVoicing.SHATTA -> if (StrikeReference.DANCE.ms[index] > 0) StrikeReference.DANCE else StrikeReference.REGGAETON
        HybridVoicing.DUST, HybridVoicing.UKG, HybridVoicing.JUNGLE,
        HybridVoicing.BIG -> StrikeReference.HIPHOP
    }

fun shareHybridReference(a: HybridDrumGenre, b: HybridDrumGenre): Boolean {
    val left = HybridVoicing.entries.firstOrNull { it.genre == a } ?: return false
    val right = HybridVoicing.entries.firstOrNull { it.genre == b } ?: return false
    // Compare the snare and closed-hat banks so machine fallbacks stay distinct.
    return left.referenceFor(1) == right.referenceFor(1) && left.referenceFor(2) == right.referenceFor(2)
}

// Medians from docs/genre-contact.csv. Rows use the same voice order as
// referenceTouch, with crash separated from ride. Zero means no measured group.
private class ContactProfile(val duration: FloatArray, val front: FloatArray)
private val contactProfiles = mapOf(
    StrikeReference.BOOM to ContactProfile(
        floatArrayOf(102.91f, 60.06f, 58.54f, 236.0f, 151.93f, 0f, 192.96f, 372.94f),
        floatArrayOf(22.93f, 42.02f, 51.39f, 12.93f, 18.56f, 0f, 31.32f, 4.79f)),
    StrikeReference.TRAP to ContactProfile(
        floatArrayOf(87.83f, 55.31f, 41.63f, 237.37f, 151.95f, 0f, 217.53f, 508.63f),
        floatArrayOf(25.36f, 48.25f, 57.07f, 13.75f, 24.52f, 0f, 17.2f, 4.91f)),
    StrikeReference.BRAZIL to ContactProfile(
        floatArrayOf(179.69f, 66.47f, 0f, 195.27f, 118.61f, 0f, 322.13f, 584.42f),
        floatArrayOf(12.71f, 32.57f, 0f, 10.88f, 22.39f, 0f, 11.83f, 2.47f)),
    StrikeReference.MEMPHIS to ContactProfile(
        floatArrayOf(74.59f, 52.71f, 48.31f, 255.45f, 116.3f, 0f, 300.27f, 465.58f),
        floatArrayOf(29.49f, 43.03f, 49.04f, 12.06f, 27.82f, 0f, 27.57f, 3.8f)),
    StrikeReference.HIPHOP to ContactProfile(
        floatArrayOf(57.99f, 50.45f, 23.89f, 191.78f, 131.5f, 0f, 267.12f, 431.6f),
        floatArrayOf(59.18f, 53.51f, 83.94f, 16.39f, 44.44f, 0f, 24.42f, 4.04f)),
    StrikeReference.REGGAETON to ContactProfile(
        floatArrayOf(70.95f, 60.74f, 0f, 120.66f, 0f, 0f, 145.1f, 371.45f),
        floatArrayOf(30.86f, 38.94f, 0f, 29.0f, 0f, 0f, 46.8f, 21.25f)),
    StrikeReference.AFRO to ContactProfile(
        floatArrayOf(69.76f, 47.15f, 37.6f, 258.98f, 122.85f, 0f, 0f, 0f),
        floatArrayOf(46.0f, 57.31f, 68.33f, 11.28f, 33.91f, 0f, 0f, 0f))
)
// Source names are imperfect labels. Shrink sparse results toward the existing family.
private class StrikeWindow(val n: Int, val ms: Float, val front: Float, val high: Float)
private val styleWindows = mapOf(
    HybridVoicing.JAZZ to arrayOf<StrikeWindow?>(StrikeWindow(31, 64.54f, 46.66f, 0.0f), StrikeWindow(22, 73.21f, 56.45f, 5.09f), null, null, StrikeWindow(11, 230.75f, 17.57f, 0.39f), null, StrikeWindow(7, 161.97f, 49.44f, 93.17f)),
    HybridVoicing.UKG to arrayOf<StrikeWindow?>(StrikeWindow(5, 98.0f, 17.41f, 0.01f), null, null, null, null, null, null),
    HybridVoicing.EBM to arrayOf<StrikeWindow?>(StrikeWindow(8, 146.45f, 21.16f, 0.29f), null, null, null, null, null, null),
    HybridVoicing.JUNGLE to arrayOf<StrikeWindow?>(StrikeWindow(8, 119.16f, 25.11f, 0.1f), StrikeWindow(10, 54.1f, 49.61f, 17.02f), null, null, null, StrikeWindow(3, 80.14f, 18.08f, 9.01f), null),
    HybridVoicing.DUB to arrayOf<StrikeWindow?>(StrikeWindow(60, 86.22f, 18.8f, 0.04f), StrikeWindow(58, 52.24f, 52.85f, 7.47f), null, null, StrikeWindow(31, 115.17f, 20.33f, 0.12f), StrikeWindow(8, 70.77f, 24.83f, 9.99f), StrikeWindow(3, 276.24f, 10.29f, 90.08f)),
    HybridVoicing.DETROIT to arrayOf<StrikeWindow?>(StrikeWindow(28, 73.21f, 30.75f, 0.0f), StrikeWindow(28, 24.6f, 79.76f, 47.5f), null, null, null, StrikeWindow(13, 43.92f, 42.2f, 28.28f), null),
)
private val contactTime = floatArrayOf(86f, 56f, 48f, 204f, 138f, 55f, 207f, 394f)
private val contactFront = floatArrayOf(25f, 44f, 59f, 15f, 22f, 0f, 27f, 6f)

internal fun HybridVoicing.referenceTouch(p: HybridDrumPatch, slot: Int, vary: Boolean): HybridDrumPatch {
    val index = when (p.voice) {
        DrumVoice.KICK -> 0
        DrumVoice.SNARE -> 1
        DrumVoice.CLOSED_HAT -> 2
        DrumVoice.OPEN_HAT -> 3
        DrumVoice.TOM -> if (p.stroke == 3 || slot == 1) return p else 4
        DrumVoice.CLAP -> 5
        DrumVoice.CYMBAL -> 6
        else -> return p
    }
    val ref = referenceFor(index)
    if (ref.ms[index] == 0) return p
    // Compare to the midpoint of two contrasting banks, never equate a T90 to a decay constant.
    val duration = 2f * ref.ms[index] / (StrikeReference.BOOM.ms[index] + StrikeReference.TRAP.ms[index])
    val color = 2f * ref.hz[index] / (StrikeReference.BOOM.hz[index] + StrikeReference.TRAP.hz[index])
    val shortBody = index <= 1
    val time = (1f + .18f * (duration - 1f)).coerceIn(.93f, if (shortBody) 1f else 1.055f)
    val tone = (1f + .22f * (color - 1f)).coerceIn(.91f, 1.075f)
    // Separate deterministic streams for contact and damping without advancing the kit RNG.
    val bits = (p.seed xor (slot * 0x45d9f3b) xor (id shl 17)) * 0x119de1f3
    val contact = if (vary) ((bits ushr 24) - 127.5f) / 127.5f else 0f
    val damping = if (vary) ((bits ushr 12) and 255).toFloat() / 255f else 0f
    // Residual energy at -20 dB: closed hats 96 ms (Boom), 48 ms (Trap), 44 ms (Baile).
    val tail = when {
        // Explicit closed hats reach T95 at 45 ms. Keep long, open strokes independent.
        index == 2 && ref == StrikeReference.BOOM -> .965f
        index == 2 && (ref == StrikeReference.TRAP || ref == StrikeReference.BRAZIL) -> .94f
        index == 1 && this == HybridVoicing.BOOM -> .93f
        index == 4 && p.stroke == 2 -> .96f
        else -> 1f
    }
    val front = when {
        index == 1 && this == HybridVoicing.BOOM -> 1.045f
        index == 2 && tail < 1f -> 1.035f
        index == 6 && p.stroke == 1 -> 1.04f
        index == 6 && p.stroke == 3 -> .96f
        else -> 1f
    }
    // Reserve a little headroom on harder contacts. Leave intentional drive and soft hits alone.
    // The short-window crest of closed hats rises from 15.2 dB (Boom) to
    // 17.5 dB (Trap). Limit random contact changes on the sharper material.
    val contactSpread = when {
        index == 2 && ref == StrikeReference.TRAP -> .035f
        index == 2 && ref == StrikeReference.BRAZIL -> .045f
        index == 5 && ref == StrikeReference.BRAZIL -> .052f
        else -> .065f
    }
    // Measured spectral evolution (docs/genre-evolution.csv). A brightening
    // snare can keep some wire after the strike without extending the shell.
    val wireSlope = if (index != 1) 1f else when (ref) {
        StrikeReference.AFRO -> 2443f / 1504f
        StrikeReference.DANCE -> 1790f / 1301f
        StrikeReference.REGGAETON -> 1739f / 1169f
        StrikeReference.MEMPHIS -> 2433f / 1170f
        StrikeReference.HIPHOP -> 2631f / 1589f
        else -> 1f
    }
    val wireShift = ((wireSlope - 1f) * .045f).coerceIn(0f, .05f)
    val column = if (index == 6 && p.stroke == 3) 7 else index
    val profile = if (drive >= 2.0 || this == HybridVoicing.DUST) null else contactProfiles[ref]
    val window = styleWindows[this]?.getOrNull(column)
    val weight = if (window == null || drive >= 2.0) 0f else window.n / (window.n + 24f)
    val familyTime = profile?.duration?.get(column) ?: 0f
    val baseTime = if (familyTime > 0f) familyTime else contactTime[column]
    val observed = if (window == null) familyTime else baseTime + weight * (window.ms - baseTime)
    val timeBias = if (observed > 0f)
        ((observed / contactTime[column] - 1f) * .10f).coerceIn(-.055f, if (shortBody) .025f else .06f)
        else 0f
    val familyFront = if (familyTime > 0f && profile != null) profile.front[column] else contactFront[column]
    val measuredFront = familyFront + weight * ((window?.front ?: familyFront) - familyFront)
    val frontBias = ((measuredFront - contactFront[column]) * .002f).coerceIn(-.045f, .045f)
    val wireTint = if (index == 1 && window != null)
        1f + weight * ((window.high - 14f) * .002f).coerceIn(-.04f, .04f) else 1f
    // External 0–40 vs 40–80 ms windows. Separate the wire tail from the shell.
    // UKG loses treble after contact (5.01 → 3.55%), Jungle gains it (17.77 → 29.73%).
    val wireDuration = when {
        index != 1 || drive >= 2.0 -> 1f
        // Boom snares carry 77% of their energy in 30 ms, with 2.12% above 4 kHz.
        this == HybridVoicing.BOOM -> .953f
        this == HybridVoicing.UKG -> .958f
        this == HybridVoicing.JUNGLE -> 1.048f
        else -> 1f
    }
    val onsetBias = when {
        index != 1 || drive >= 2.0 -> 0f
        this == HybridVoicing.BOOM -> .018f
        this == HybridVoicing.UKG -> .032f
        this == HybridVoicing.JUNGLE -> -.012f
        else -> 0f
    }
    val excitation = front * (1f + contactSpread * contact + frontBias + onsetBias)
    // Only nudge the noise band, never force the oscillator to a spectral peak.
    val band = when (index) {
        2 -> when (ref) {
            StrikeReference.BOOM -> 4780f
            StrikeReference.TRAP -> 7390f
            StrikeReference.BRAZIL -> 7220f
            StrikeReference.MACHINE -> 7040f
            else -> null
        }
        3 -> when (ref) {
            StrikeReference.BOOM -> 5300f
            StrikeReference.TRAP -> 7220f
            StrikeReference.BRAZIL -> 6660f
            else -> null
        }
        else -> null
    }
    val resonance = if (band == null) 1f else 1f + .08f *
        (band / p.toneHz.coerceAtLeast(1f) - 1f).coerceIn(-.4f, .4f)
    // Peak-relative RMS over 80 ms. Apply only a fraction of measured differences
    // and attenuate only. Retain the original driven profiles and velocity curves.
    val dense = when (ref) {
        StrikeReference.TRAP -> when (index) { 0 -> 1.1f; 1 -> .6f; 4 -> .9f; 6 -> 2.7f; else -> 0f }
        StrikeReference.BRAZIL -> when (index) { 0 -> 2.1f; 4 -> 3.1f; 5 -> 4.5f; else -> 0f }
        StrikeReference.BOOM -> if (index == 2) 2.5f else 0f
        StrikeReference.MACHINE -> when (index) { 2 -> 1.3f; 4 -> 1.2f; 6 -> 1.9f; else -> 0f }
        else -> 0f
    }
    val trim = if (drive >= 2.0 || this == HybridVoicing.DUST) 1f
        else (1f - .012f * dense) / (1f + .24f * p.attackMix * (excitation - 1f).coerceAtLeast(0f))
    return p.copy(
        level = p.level * trim,
        // Boom kicks reach T95 at 74.5 ms. Only tighten the long end of the range.
        decayMs = p.decayMs * time * (1f - .04f * damping + timeBias) *
            (if (index == 0 && this == HybridVoicing.BOOM)
                1f - .045f * ((p.decayMs - 90f) / 110f).coerceIn(0f, 1f) else 1f),
        toneHz = p.toneHz * tone * resonance * wireTint * (1f + .025f * contact) *
            when {
                index == 1 && ref == StrikeReference.BOOM -> .96f
                index == 2 && ref == StrikeReference.TRAP -> 1.035f
                index == 4 && ref == StrikeReference.BRAZIL -> .97f
                else -> 1f
            },
        attackMix = p.attackMix * excitation,
        noiseDecayRatio = p.noiseDecayRatio * wireDuration * tail * (1f - .05f * damping) * (1f + wireShift),
        noiseMix = p.noiseMix * (1f - .5f * wireShift) *
            (if (this == HybridVoicing.BOOM && index == 1) .91f else 1f)
    ).validated()
}

/** Resolve the room and materials once per roll. Only the resulting patch is persisted.
 * No global EQ, clipping detector, post-render mutation or extra synthesis pass. */
private class StrikeFamily(short: Float, middle: Float, long: Float, earlyShort: Float, earlyLong: Float) {
    val spread = (.18f * (long - short) / middle).coerceIn(.08f, .20f)
    val frontContrast = ((earlyShort - earlyLong) / 400f).coerceIn(0f, .10f)
}
private val strikeFamilies = mapOf(
    DrumVoice.KICK to StrikeFamily(59.24f, 92.44f, 132.9f, 37.77f, 17.34f),
    DrumVoice.SNARE to StrikeFamily(38.83f, 55.15f, 76.83f, 64.12f, 32.21f),
    DrumVoice.TOM to StrikeFamily(66.72f, 161.86f, 286.62f, 52.57f, 13.21f),
    DrumVoice.CLOSED_HAT to StrikeFamily(36.4f, 56.06f, 92.96f, 70.1f, 33.64f),
    DrumVoice.CYMBAL to StrikeFamily(139.06f, 216.55f, 364.14f, 31.35f, 9.23f),
    DrumVoice.CLAP to StrikeFamily(47.56f, 66.01f, 96.21f, 43.34f, 24.33f),
    DrumVoice.SHAKER to StrikeFamily(38.63f, 62.93f, 117.71f, 39.13f, 7.29f)
)

internal class HybridFamily(shellSeed: Int, private val plateSeed: Int, bpm: Int, private val style: HybridVoicing) {
    private val beatMs = 60000f / bpm.coerceIn(40, 300)
    private val shell = Random(shellSeed xor 0x544f4d).nextFloat() - .5f
    private val alloy = Random(plateSeed xor 0x42525a).nextFloat() - .5f
    private val damping = Random(shellSeed xor plateSeed).nextFloat() - .5f

    // Median energy in the first 10 ms (%), docs/hyb-reference-medians.csv.
    // Brazilian one-shots and the two remaining proxies are documented in docs/hyb-calibration.md.
    private class Front(val kick: Float, val snare: Float, val closed: Float, val open: Float)
    private val front = when (style.genre) {
        // Blend 25% of the second E10 survey into the earlier style anchors.
        HybridDrumGenre.BOOM_BAP_NY -> Front(7f, 24.5f, 25.475f, 8.825f)
        HybridDrumGenre.SP1200_GRIME -> Front(13.9f, 30.1f, 53.8f, 7.1f)
        HybridDrumGenre.DUSTY_LOFI -> Front(8.1f, 34.8f, 37.8f, 4.7f)
        HybridDrumGenre.JAZZ_HOP -> Front(4.5f, 18.5f, 40.3f, 6.6f)
        HybridDrumGenre.UK_GARAGE -> Front(3.3f, 25.7f, 38.7f, 12.9f)
        HybridDrumGenre.JUNGLE_BREAK -> Front(10.9f, 24.4f, 26.2f, 8.1f)
        HybridDrumGenre.DUB_TECHNO -> Front(4.1f, 34.7f, 53.4f, 6.3f)
        HybridDrumGenre.INDUSTRIAL_EBM -> Front(9.3f, 31.6f, 37.2f, 13.6f)
        HybridDrumGenre.ELECTRO_DETROIT -> Front(6.5f, 34.8f, 42f, 13.5f)
        HybridDrumGenre.IDM_GLITCH -> Front(11.2f, 17.2f, 35.6f, 5.3f)
        HybridDrumGenre.AMAPIANO_SHATTA -> Front(10.1f, 36.9f, 38.2f, 7f)
        HybridDrumGenre.TRAP_PHONK -> Front(10.7f, 38.1f, 39.6f, 6.6f)
        HybridDrumGenre.HOODTRAP_JERSEY -> Front(10.5f, 29.2f, 65.4f, 8f)
        HybridDrumGenre.DRILL -> Front(11f, 28.8f, 65.7f, 9.4f)
        HybridDrumGenre.NEO_SOUL -> Front(10.8f, 29f, 31.6f, 5.4f)
        HybridDrumGenre.BIG_BEAT -> Front(9.8f, 26.3f, 37f, 10.4f)
        // Bank medians carry equal weight even when one pack contains hundreds of kicks.
        HybridDrumGenre.BAILE_FUNK -> Front(7.12f, 22.165f, 49.855f, 11.24f)
        // For BD/SD, blend 25% of the measured DRUMS proxies with the style estimate.
        HybridDrumGenre.SHATTA_BOUYON -> Front(9.365f, 30.73f, 45f, 7.25f)
        HybridDrumGenre.PLUGGNB_RAGE -> Front(9.974f, 29.78f, 53.375f, 7.725f)
        HybridDrumGenre.ANY -> null
    }

    // External snare quartiles and spectral residuals, docs/band-distributions.csv.
    private class WireRange(val q1: Float, val median: Float, val q3: Float, val crest: Float, val lateHigh: Float)
    private val wireRange = when (style) {
        HybridVoicing.BOOM -> WireRange(48.22f, 63.97f, 87.74f, 13.97f, 36.07f)
        HybridVoicing.JAZZ -> WireRange(44.9f, 56.88f, 65.67f, 12.63f, 23.96f)
        HybridVoicing.UKG -> WireRange(41.79f, 44.92f, 49.9f, 12.1f, 8.81f)
        HybridVoicing.JUNGLE -> WireRange(67.04f, 73.47f, 81.47f, 10.58f, 35.58f)
        HybridVoicing.DRILL -> WireRange(37.49f, 47.15f, 66.57f, 13.3f, 8.57f)
        HybridVoicing.PHONK -> WireRange(46.8f, 65.49f, 84.1f, 11.69f, 20.71f)
        HybridVoicing.BAILE -> WireRange(56.82f, 70.25f, 89.05f, 11.99f, 46.89f)
        HybridVoicing.HOODTRAP -> WireRange(45.02f, 65.43f, 84.43f, 12.11f, 28.66f)
        else -> null
    }

    private fun snareContact(p: HybridDrumPatch, slot: Int): HybridDrumPatch {
        val range = wireRange ?: return p
        if (p.voice != DrumVoice.SNARE) return p
        // Share the shell response, but shorten the secondary strike. No new RNG calls.
        val rank = (1.45f * damping + .45f * shell - (if (slot == 10) .32f else 0f)).coerceIn(-1f, 1f)
        val spread = if (rank < 0f) range.median - range.q1 else range.q3 - range.median
        // The separate BOOMBAP collection has a longer upper quartile. Keep its
        // influence on short contacts only so already long snares stay dry.
        val time = range.median + spread * rank +
            if (style == HybridVoicing.BOOM && rank < 0f) (51.99f - range.q1) * -rank * .35f else 0f
        val amount = if (style.drive >= 2.0) .45f else 1f
        // T−20 is the time to 1% residual energy, independent of the T95 spread.
        // Leave the shorter earlier envelopes intact for UKG and small pools.
        val residualMs = when (style) {
            HybridVoicing.BOOM -> 94.69f
            HybridVoicing.JAZZ -> 80.06f
            HybridVoicing.BAILE -> 119.82f
            HybridVoicing.DRILL -> 69.85f
            HybridVoicing.PHONK -> 120.74f
            HybridVoicing.HOODTRAP -> 88.68f
            else -> 100f
        }
        val tail = ((time - 60f) * .0012f + (range.lateHigh - 30f) * .001f +
            (residualMs - 100f) * .0008f).coerceIn(-.065f, .055f)
        val contact = ((range.crest - 12f) * .009f - rank * .015f).coerceIn(-.04f, .04f)
        return p.copy(noiseDecayRatio = p.noiseDecayRatio * (1f + tail * amount),
            attackMix = p.attackMix * (1f + contact * amount)).validated()
    }

    private fun contactBalance(p: HybridDrumPatch): HybridDrumPatch {
        val ref = front ?: return p
        val ratio = when (p.voice) {
            DrumVoice.KICK -> ref.kick / 9f
            DrumVoice.SNARE -> ref.snare / 30f
            DrumVoice.CLOSED_HAT -> ref.closed / 40f
            DrumVoice.OPEN_HAT -> ref.open / 8f
            else -> return p
        }
        // The measured fraction is a direction, not a linear gain target.
        val amount = if (style.drive >= 2.0 || style == HybridVoicing.DUST) .045f else .09f
        val delta = (ratio - 1f).coerceIn(-.65f, .65f) * amount
        return p.copy(attackMix = (p.attackMix * (1f + delta)).coerceIn(0f, 1f))
    }

    // docs/strike-band-survey.csv. Relative trends only: T90 is not a patch time constant.
    private fun bandBalance(p: HybridDrumPatch): HybridDrumPatch {
        val boom = style == HybridVoicing.BOOM
        val trap = style == HybridVoicing.HOODTRAP || style == HybridVoicing.DRILL
        val baile = style == HybridVoicing.BAILE
        // First 40 ms vs 30–100 ms peaks (strike-windows.csv). Blend only a small
        // part of the observed pitch drop. Never retune the settled fundamental.
        fun sweep(early: Float, late: Float): Float {
            val semis = 12f * kotlin.math.log2(early / late)
            return p.pitchEnvSemis * (1f + .12f * (semis / p.pitchEnvSemis.coerceAtLeast(1f) - 1f)
                .coerceIn(-.6f, .6f))
        }
        // Driven kits keep their decay, drive and filters.
        if (trap || baile) {
            return when (p.voice) {
                DrumVoice.SNARE -> p.copy(noiseMix = p.noiseMix * (if (trap) 1.045f else .98f),
                    attackMix = p.attackMix * (if (trap) 1.02f else 1.04f))
                DrumVoice.KICK -> p.copy(noiseMix = p.noiseMix * .94f,
                    pitchEnvSemis = if (trap) sweep(96f, 55f) else sweep(102.5f, 55.5f))
                DrumVoice.TOM -> p.copy(noiseMix = p.noiseMix * (if (baile) .94f else .91f),
                    pitchEnvSemis = if (trap) sweep(134f, 123f) else sweep(135f, 100f))
                DrumVoice.CLAP -> p.copy(attackMix = p.attackMix * (if (trap) .97f else 1.045f))
                else -> return p
            }.validated()
        }
        if (!boom) return p
        return when (p.voice) {
            DrumVoice.SNARE -> p.copy(bodyMix = p.bodyMix * 1.10f, noiseMix = p.noiseMix * .91f)
            DrumVoice.KICK -> p.copy(pitchEnvSemis = sweep(91f, 50f))
            DrumVoice.TOM -> p.copy(noiseDecayRatio = p.noiseDecayRatio * .84f, pitchEnvSemis = sweep(141f, 121f))
            DrumVoice.CLAP -> p.copy(noiseDecayRatio = p.noiseDecayRatio * .91f)
            DrumVoice.CYMBAL -> p.copy(noiseDecayRatio = p.noiseDecayRatio * .93f)
            else -> return p
        }.validated()
    }

    fun voice(input: HybridDrumPatch, slot: Int): HybridDrumPatch {
        val base = contactBalance(if (style == HybridVoicing.BOOM) input.boom(slot) else input)
        val p = snareContact(bandBalance(base), slot)
        val pairedHat = p.voice == DrumVoice.CLOSED_HAT || p.voice == DrumVoice.OPEN_HAT
        val metal = p.voice == DrumVoice.CYMBAL || pairedHat
        // One attack balance per kit. Keep paired metal and both toms correlated.
        val pressure = when (p.voice) {
            DrumVoice.KICK -> shell * .12f + if (slot == 0) .02f else -.025f
            DrumVoice.SNARE -> if (slot == 10) -.08f else -shell * .10f + .03f * damping
            DrumVoice.TOM -> shell * .14f
            DrumVoice.CLAP -> -shell * .08f
            else -> if (metal) alloy * .10f else 0f
        }
        val skin = p.voice == DrumVoice.TOM || p.voice == DrumVoice.SNARE || p.voice == DrumVoice.KICK
        // No additional envelope or spectral changes on driven and clocked voices.
        if (style.drive >= 2.0 || style == HybridVoicing.DUST) {
            return if (pairedHat && p.familySeed != plateSeed) p.copy(familySeed = plateSeed) else p
        }
        val color = if (metal) alloy else shell
        val contact = when (p.voice) {
            DrumVoice.KICK -> 1.05f
            DrumVoice.RIMSHOT -> if (style == HybridVoicing.BOOM) 1.12f else 1.09f
            DrumVoice.SNARE -> if (slot == 10) .95f else 1.04f
            DrumVoice.CLAP -> .94f
            else -> if (metal) .94f else 1f
        }
        // Durations from docs/strike-families.csv. Map the relative distance
        // between tertiles to one bounded variation, not a second decay multiplier.
        val profile = strikeFamilies[p.voice]
        val position = (.68f * damping + .32f * (p.density - .5f)).coerceIn(-.5f, .5f)
        // Share shell damping but keep tom contact shorter than the pitched body.
        // T90 is an energy percentile, not an exponential time constant.
        val timeScale = when {
            p.voice == DrumVoice.TOM && p.stroke != 3 && style == HybridVoicing.BOOM -> 1.025f
            p.voice == DrumVoice.TOM && p.stroke != 3 && style == HybridVoicing.JAZZ -> 1.035f
            p.voice == DrumVoice.RIMSHOT && style == HybridVoicing.BOOM -> .95f
            else -> 1f
        }
        val varied = p.decayMs * timeScale * (1f + position * (profile?.spread ?: .10f))
        // BOOMBAP first-channel energy remaining after 120 ms: BD 1.05%,
        // SD .45%, CH .03%. Soften the upper range only, leaving long metal intact.
        val knee = if (style != HybridVoicing.BOOM) null else when (p.voice) {
            DrumVoice.KICK -> if (slot == 0) 52f else 42f
            DrumVoice.SNARE -> if (slot == 10) 31f else 44f
            DrumVoice.CLOSED_HAT -> 30f
            else -> null
        }
        val decay = if (knee == null || varied <= knee) varied else knee + .35f * (varied - knee)
        val wire = when {
            p.voice == DrumVoice.SNARE -> if (style == HybridVoicing.BOOM) .865f else .92f
            p.voice == DrumVoice.KICK -> if (style == HybridVoicing.BOOM) .846f else .90f
            p.voice == DrumVoice.CLOSED_HAT && p.stroke == 2 -> .84f
            p.voice == DrumVoice.TOM -> .89f + .035f * shell
            metal -> 1f + .06f * alloy
            else -> 1f
        }
        return p.copy(
            familySeed = if (metal) plateSeed else p.familySeed,
            toneHz = p.toneHz * (1f + color * .115f) * if (style != HybridVoicing.BOOM) 1f else when (p.voice) {
                // Initial 45 ms above 5 kHz in BOOMBAP: CH 67%, OH 70%, cymbal 45%.
                DrumVoice.CLOSED_HAT -> 1.012f
                DrumVoice.OPEN_HAT -> 1.025f
                DrumVoice.CYMBAL -> .955f
                else -> 1f
            },
            attackMix = p.attackMix * contact * (1f + pressure - position * (profile?.frontContrast ?: 0f)),
            modalQ = if (style == HybridVoicing.BOOM) p.modalQ else p.modalQ * (1f + color * .13f),
            combMix = p.combMix * (1f + color * .12f) * if (metal && p.stroke != 1) .92f else 1f,
            fmDecayMs = when {
                p.voice == DrumVoice.TOM -> p.fmDecayMs * .81f
                skin -> p.fmDecayMs * .91f
                else -> p.fmDecayMs
            },
            decayMs = decay, noiseDecayRatio = p.noiseDecayRatio * wire,
            microDelayMs = if (p.voice == DrumVoice.CLAP) p.microDelayMs * (1f + .25f * shell) else p.microDelayMs
        ).validated()
    }

    // Measured on 1,179 usable one-shots. Keep the two kicks and the ghost distinct.
    private fun HybridDrumPatch.boom(slot: Int): HybridDrumPatch = when (voice) {
        // Boom kicks fall from 118 to 65 Hz in two adjacent 25 ms windows.
        // Settle the longer sweeps sooner without altering the tuned body.
        DrumVoice.KICK -> copy(
            pitchEnvMs = pitchEnvMs - .14f * (pitchEnvMs - 18f).coerceAtLeast(0f),
            decayMs = minOf(decayMs * if (slot == 0) 1.27f else 1.07f, beatMs * .104f))
        DrumVoice.SNARE -> copy(
            decayMs = minOf(decayMs * if (slot == 10) 1f else 1.12f, beatMs * .095f),
            bodyMix = bodyMix * .87f, attackMix = attackMix * .98f,
            noiseMix = noiseMix * 1.18f, toneHz = toneHz * .93f, filterQ = filterQ * 1.18f)
        DrumVoice.CLAP -> copy(stroke = 2, decayMs = minOf(decayMs * 1.28f, beatMs * .11f),
            toneHz = toneHz * .77f, filterQ = filterQ * 1.14f)
        DrumVoice.CLOSED_HAT -> copy(decayMs = minOf(decayMs * 1.13f, beatMs * .095f), toneHz = toneHz * 1.09f)
        DrumVoice.OPEN_HAT -> copy(toneHz = toneHz * 1.15f)
        DrumVoice.RIMSHOT -> copy(decayMs = minOf(decayMs * 1.32f, beatMs * .08f), bodyMix = bodyMix * 1.13f)
        DrumVoice.TOM -> copy(decayMs = minOf(decayMs * 1.72f, beatMs * .245f * if (slot == 9) .74f else 1f),
            noiseMix = noiseMix * 1.24f, attackMix = attackMix * 1.08f, pitchEnvSemis = pitchEnvSemis * .84f)
        DrumVoice.CYMBAL -> copy(decayMs = minOf(decayMs * 1.5f, beatMs * .53f),
            attackMix = attackMix * .76f, noiseDecayRatio = noiseDecayRatio * 1.06f)
        else -> this
    }
}
