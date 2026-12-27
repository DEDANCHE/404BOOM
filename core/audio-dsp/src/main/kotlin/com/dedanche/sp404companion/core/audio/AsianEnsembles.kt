package com.dedanche.sp404companion.core.audio

import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.random.Random

/** Dedicated drum and bell layouts. Timings are patch controls, before the voice-specific decay scale. */
internal object AsianEnsembles {
    private class Part(
        val label: String,
        val reference: AsianReferenceVoice?,
        val hz: Int,
        val decay: Int,
        val brightness: Float,
        val bend: Float = 0f,
        val voice: AsianPercVoice = requireNotNull(reference).engineVoice
    ) {
        fun patch(root: Int, scale: MusicalScale, rng: Random): AsianPercPatch {
            val center = (69.0 + 12.0 * log2(hz / 440.0)).roundToInt()
            val note = center + rng.nextInt(-1, 2)
            val metal = voice == AsianPercVoice.GAMELAN_BRONZE || voice == AsianPercVoice.OPERA_GONG
            val skin = voice == AsianPercVoice.TAIKO_BARREL || voice == AsianPercVoice.JANGGU_HEAD
            return AsianPercPatch(
                voiceType = voice,
                referenceVoice = reference,
                fundamentalHz = percussionScaleHz(note, root, scale, hz * .81f, hz * 1.22f),
                decayMs = decay * (.91f + .18f * rng.nextFloat()),
                brightness = brightness,
                barrelResonance = if (skin) .41f + .24f * rng.nextFloat() else .20f,
                pitchGlideSemi = bend,
                pitchGlideMs = if (metal) 170f else if (voice == AsianPercVoice.JANGGU_HEAD) 72f else 19f,
                ombakBeatHz = if (metal) 1.3f + 2.8f * rng.nextFloat() else 0f,
                cutoffHz = 2400f + brightness * 10600f,
                resonanceQ = .92f + .48f * rng.nextFloat(),
                drive = if (skin) .15f else .08f,
                seed = rng.nextInt(1, 999999)
            ).validated()
        }
    }

    private val chenda = listOf(
        Part("Chenda Bass", AsianReferenceVoice.CHENDA, 80, 252, .40f, 4f),
        Part("Chenda Open", AsianReferenceVoice.CHENDA, 148, 166, .54f, 2.4f),
        Part("Chenda Crack", AsianReferenceVoice.CHENDA, 375, 82, .88f, 1.8f),
        Part("Chenda Rim", null, 795, 78, .82f, voice = AsianPercVoice.TAIKO_RIM),
        Part("Udukku Low", AsianReferenceVoice.UDAKU, 132, 266, .43f, 2.8f),
        Part("Udukku High", AsianReferenceVoice.UDAKU, 256, 186, .62f, -3.4f),
        Part("Ilathalam Cut", null, 1380, 94, .74f, voice = AsianPercVoice.CHAPPA_CYMBAL),
        Part("Ilathalam Ring", null, 1060, 248, .92f, voice = AsianPercVoice.CHAPPA_CYMBAL),
        Part("Chenda Stick", null, 920, 81, .78f, voice = AsianPercVoice.HYOSHIGI_CLACK),
        Part("Chenda Edge", AsianReferenceVoice.CHENDA, 493, 75, .83f, 1.3f),
        Part("Udukku Rise", AsianReferenceVoice.UDAKU, 186, 306, .53f, -6.2f),
        Part("Udukku Fall", AsianReferenceVoice.UDAKU, 216, 288, .49f, 5.2f),
        Part("Chenda Low", AsianReferenceVoice.CHENDA, 194, 139, .53f, 2f),
        Part("Chenda High", AsianReferenceVoice.CHENDA, 392, 98, .73f, 1.6f),
        Part("Udukku Tap", AsianReferenceVoice.UDAKU, 344, 125, .63f, -1.7f),
        Part("Chenda Call", AsianReferenceVoice.CHENDA, 256, 184, .72f, 3f)
    )

    private val court = listOf(
        Part("Dagu Bass", AsianReferenceVoice.TANGGU, 67, 392, .39f, 3.8f),
        Part("Tanggu Low", AsianReferenceVoice.TANGGU, 134, 211, .48f, 2.1f),
        Part("Tanggu Sharp", AsianReferenceVoice.TANGGU, 295, 124, .78f, 1.7f),
        Part("Tanggu Rim", null, 745, 85, .79f, voice = AsianPercVoice.TAIKO_RIM),
        Part("Tanggu Open", AsianReferenceVoice.TANGGU, 177, 174, .57f, 1.4f),
        Part("Tanggu Mute", AsianReferenceVoice.TANGGU, 195, 86, .46f, .8f),
        Part("Bo Mute", null, 1240, 117, .61f, voice = AsianPercVoice.CHAPPA_CYMBAL),
        Part("Bo Ring", null, 950, 434, .76f, voice = AsianPercVoice.CHAPPA_CYMBAL),
        Part("Ban Clack", null, 1010, 90, .71f, voice = AsianPercVoice.HYOSHIGI_CLACK),
        Part("Bianzhong Mid", AsianReferenceVoice.BIANZHONG, 644, 393, .62f),
        Part("Luo Lift", AsianReferenceVoice.LUO, 540, 780, .69f, 1.2f),
        Part("Luo Drop", AsianReferenceVoice.LUO, 317, 1090, .51f, -1.7f),
        Part("Bianzhong Lo", AsianReferenceVoice.BIANZHONG, 345, 577, .47f),
        Part("Bianzhong Hi", AsianReferenceVoice.BIANZHONG, 1020, 339, .68f),
        Part("Bianzhong Top", AsianReferenceVoice.BIANZHONG, 1530, 272, .76f),
        Part("Luo Bass", AsianReferenceVoice.LUO, 137, 1540, .38f, -.6f)
    )

    private fun parts(genre: AsianPercGenre) = when (genre) {
        AsianPercGenre.KERALA_CHENDA -> chenda
        AsianPercGenre.BIANZHONG_COURT -> court
        else -> null
    }

    fun single(genre: AsianPercGenre, voice: AsianPercVoice, root: Int, scale: MusicalScale, rng: Random): AsianPercPatch? {
        val bank = parts(genre) ?: return null
        val index = bank.indices.filter { bank[it].voice == voice }.randomOrNull(rng) ?: return null
        val part = bank[index]
        val p = part.patch(root, scale, rng).withGenreProfile(genre)
        return if (SynthesisRenderProfile.current.expressive) p.acousticStrike(index, p.acousticSource(part.label)) else p
    }

    fun prepare(
        genre: AsianPercGenre, root: Int, scale: MusicalScale, rng: Random, checked: () -> Unit
    ): List<Triple<String, Int, AsianPercPatch>>? = parts(genre)?.mapIndexed { index, part ->
        checked()
        val group = when (index) {
            0 -> ChokeGroups.BASS
            6, 7 -> ChokeGroups.HATS
            else -> 0
        }
        Triple(part.label, group, part.patch(root, scale, rng))
    }
}
