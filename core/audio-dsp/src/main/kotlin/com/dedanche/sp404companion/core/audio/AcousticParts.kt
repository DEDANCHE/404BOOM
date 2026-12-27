package com.dedanche.sp404companion.core.audio

import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.random.Random

/** Optional instruments are chosen before rendering. Slots, choke groups and the kit RNG stay fixed. */
internal class AcousticSeat<T>(
    val slot: Int,
    val name: String,
    val source: AcousticSource,
    val model: T,
    private val centerHz: Int
) {
    fun frequency(root: Int, scale: MusicalScale): Float {
        val note = (69.0 + 12.0 * log2(centerHz / 440.0)).roundToInt()
        return percussionScaleHz(note, root, scale, centerHz * .77f, centerHz * 1.30f)
    }
}

internal class AcousticParts<T>(private val first: AcousticSeat<T>, private val second: AcousticSeat<T>) {
    fun select(slot: Int, seed: Int): AcousticSeat<T>? {
        val seat = when (slot) {
            first.slot -> first
            second.slot -> second
            else -> return null
        }
        return seat.takeIf { Random(seed xor (slot * 7919) xor 0x53454154).nextBoolean() }
    }
}

internal fun MembraneDrumGenre.acousticParts(): AcousticParts<MembraneReference>? = when (this) {
    MembraneDrumGenre.TAIKO_CINEMA -> AcousticParts(
        AcousticSeat(6, "Okedo Rope", AcousticSource.OKEDO, MembraneReference.TAIKO, 146),
        AcousticSeat(9, "Chu Daiko", AcousticSource.CHU_DAIKO, MembraneReference.TAIKO, 105)
    )
    MembraneDrumGenre.ORCHESTRAL_TOM -> AcousticParts(
        AcousticSeat(8, "Gran Tom", AcousticSource.TOMS, MembraneReference.FLOOR_TOM, 97),
        AcousticSeat(10, "Piccolo Tom", AcousticSource.TOMS, MembraneReference.TENOR, 284)
    )
    MembraneDrumGenre.MARCHING_CORPS -> AcousticParts(
        AcousticSeat(5, "Tenor Six", AcousticSource.TOMS, MembraneReference.TENOR, 148),
        AcousticSeat(9, "Mini Spock", AcousticSource.TOMS, MembraneReference.TENOR, 430)
    )
    MembraneDrumGenre.JAZZ_BRUSH_MEM -> AcousticParts(
        AcousticSeat(6, "Brush Rack", AcousticSource.BRUSHES, MembraneReference.RACK_TOM, 175),
        AcousticSeat(13, "Concert Floor", AcousticSource.TOMS, MembraneReference.FLOOR_TOM, 92)
    )
    MembraneDrumGenre.FRAME_BODHRAN -> AcousticParts(
        AcousticSeat(5, "Doira", AcousticSource.DOIRA, MembraneReference.FRAME, 238),
        AcousticSeat(7, "Duff", AcousticSource.DUFF, MembraneReference.BENDIR, 146)
    )
    MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> AcousticParts(
        AcousticSeat(4, "Tonbak", AcousticSource.ZARB, MembraneReference.DOUM, 142),
        AcousticSeat(9, "Dumbek", AcousticSource.DUMBEK, MembraneReference.DOUM, 113)
    )
    MembraneDrumGenre.TABLA_DOHOL -> AcousticParts(
        AcousticSeat(8, "Pakhawaj", AcousticSource.PAKHAWAJ, MembraneReference.DOHOL, 151),
        AcousticSeat(9, "Dholak", AcousticSource.DHOLAK, MembraneReference.FRAME, 201)
    )
    MembraneDrumGenre.BRAZIL_BATUCADA -> AcousticParts(
        AcousticSeat(6, "Rebolo", AcousticSource.REBOLO, MembraneReference.FRAME, 130),
        AcousticSeat(7, "Atabaque", AcousticSource.ATABAQUE, MembraneReference.DJEMBE_TONE, 195)
    )
    MembraneDrumGenre.AFRO_DJEMBE_MEM -> AcousticParts(
        AcousticSeat(5, "Bougarabou", AcousticSource.BOUGARABOU, MembraneReference.DUNUN, 103),
        AcousticSeat(14, "Kpanlogo", AcousticSource.KPANLOGO, MembraneReference.DJEMBE_TONE, 175)
    )
    MembraneDrumGenre.DUB_NYABINGHI_MEM -> AcousticParts(
        AcousticSeat(6, "Nyah Bass", AcousticSource.NYAHBINGI, MembraneReference.NYABINGHI_FUNDEH, 101),
        AcousticSeat(9, "Bongo Mute", AcousticSource.BONGO, MembraneReference.TEK, 327)
    )
    MembraneDrumGenre.INDUSTRIAL_MEM -> AcousticParts(
        AcousticSeat(6, "Plate Drum", AcousticSource.ANVIL, MembraneReference.INDUSTRIAL_SHELL, 274),
        AcousticSeat(14, "Tank Tom", AcousticSource.TOMS, MembraneReference.FLOOR_TOM, 118)
    )
    MembraneDrumGenre.ROTO_OCTOBAN -> AcousticParts(
        AcousticSeat(6, "Concert Six", AcousticSource.TOMS, MembraneReference.TENOR, 232),
        AcousticSeat(10, "Tube Tenor", AcousticSource.TOMS, MembraneReference.ROTO_TOM, 165)
    )
    MembraneDrumGenre.ANY -> null
    MembraneDrumGenre.BATA_CUBANO -> AcousticParts(
        AcousticSeat(6, "Itotele Open", AcousticSource.KIT_BATA, MembraneReference.BATA, 188),
        AcousticSeat(10, "Chacha Dry", AcousticSource.KIT_BATA, MembraneReference.BATA, 413)
    )
    MembraneDrumGenre.FORRO_ZABUMBA -> AcousticParts(
        AcousticSeat(6, "Rebolo", AcousticSource.REBOLO, MembraneReference.FRAME, 138),
        AcousticSeat(10, "Tamborim", AcousticSource.TAMBORIM, MembraneReference.REPINIQUE, 392)
    )
    MembraneDrumGenre.PERSIAN_TOMBAK -> AcousticParts(
        AcousticSeat(5, "Doira", AcousticSource.DOIRA, MembraneReference.FRAME, 232),
        AcousticSeat(6, "Daf Open", AcousticSource.KIT_DAF, MembraneReference.DAF, 185)
    )
    MembraneDrumGenre.GHANA_DRUMS -> AcousticParts(
        AcousticSeat(5, "Apentemma", AcousticSource.APENTEMMA, MembraneReference.DJEMBE_TONE, 169),
        AcousticSeat(6, "Kpanlogo", AcousticSource.KPANLOGO, MembraneReference.FRAME, 208)
    )
}

internal fun HandPercGenre.acousticParts(): AcousticParts<LatReferenceVoice>? = when (this) {
    HandPercGenre.AFRO_PERUVIAN -> AcousticParts(
        AcousticSeat(11, "Castanuelas", AcousticSource.CASTANETS, LatReferenceVoice.CLAVE, 1350),
        AcousticSeat(14, "Cajita Tap", AcousticSource.WOODBLOCK, LatReferenceVoice.CLAVE, 1040)
    )
    HandPercGenre.BAILE_FUNK_RIO -> AcousticParts(
        AcousticSeat(10, "Tamborim Rio", AcousticSource.TAMBORIM, LatReferenceVoice.PANDEIRO, 377),
        AcousticSeat(14, "Chocalho", AcousticSource.CHOCALHO, LatReferenceVoice.CABASA, 1440)
    )
    HandPercGenre.BOMBA_PLENA_PR -> AcousticParts(
        AcousticSeat(11, "Pandero Seco", AcousticSource.PANDERETA, LatReferenceVoice.PANDEIRO, 288),
        AcousticSeat(13, "Maraca Bomba", AcousticSource.MARACAS, LatReferenceVoice.MARACAS, 1350)
    )
    HandPercGenre.BOSSA_NOVA -> AcousticParts(
        AcousticSeat(13, "Ganza Leve", AcousticSource.GANZA, LatReferenceVoice.CABASA, 1160),
        AcousticSeat(14, "Caxixi Bossa", AcousticSource.CAXIXI, LatReferenceVoice.MARACAS, 1370)
    )
    HandPercGenre.CUMBIA_COLOMBIA -> AcousticParts(
        AcousticSeat(12, "Guache", AcousticSource.SHAKERS, LatReferenceVoice.CABASA, 1180),
        AcousticSeat(13, "Tablitas", AcousticSource.STICKS, LatReferenceVoice.CLAVE, 1080)
    )
    HandPercGenre.FLAMENCO_CAJON -> AcousticParts(
        AcousticSeat(11, "Palillos", AcousticSource.CASTANETS, LatReferenceVoice.CLAVE, 1460),
        AcousticSeat(14, "Pandereta", AcousticSource.PANDERETA, LatReferenceVoice.PANDEIRO, 251)
    )
    HandPercGenre.LATIN_JAZZ_70S -> AcousticParts(
        AcousticSeat(12, "Cabasa Jazz", AcousticSource.CABASA, LatReferenceVoice.CABASA, 1450),
        AcousticSeat(15, "Cha Cha Bell", AcousticSource.CHA_CHA_BELL, LatReferenceVoice.CAMPANA, 769)
    )
    HandPercGenre.MARACATU_NORDESTE -> AcousticParts(
        AcousticSeat(12, "Agbe", AcousticSource.AFOXE, LatReferenceVoice.CABASA, 1250),
        AcousticSeat(13, "Ganza Nacao", AcousticSource.GANZA, LatReferenceVoice.CABASA, 1470)
    )
    HandPercGenre.MERENGUE_BACHATA -> AcousticParts(
        AcousticSeat(12, "Bongo Seco", AcousticSource.BONGO, LatReferenceVoice.BONGO, 361),
        AcousticSeat(15, "Maraca Meren", AcousticSource.MARACAS, LatReferenceVoice.MARACAS, 1340)
    )
    HandPercGenre.REGGAETON_PERREO -> AcousticParts(
        AcousticSeat(11, "Guira Corta", AcousticSource.GUIRO, LatReferenceVoice.GUIRO, 1280),
        AcousticSeat(14, "Maraca Perreo", AcousticSource.MARACAS, LatReferenceVoice.MARACAS, 1560)
    )
    HandPercGenre.SALSA_CUBANA -> AcousticParts(
        AcousticSeat(10, "Cha Cha Bell", AcousticSource.CHA_CHA_BELL, LatReferenceVoice.CAMPANA, 846),
        AcousticSeat(14, "Maraca Son", AcousticSource.MARACAS, LatReferenceVoice.MARACAS, 1430)
    )
    HandPercGenre.SAMBA_BATUCADA -> AcousticParts(
        AcousticSeat(12, "Repique", AcousticSource.REPIQUE, LatReferenceVoice.TIMBALE, 261),
        AcousticSeat(14, "Chocalho", AcousticSource.CHOCALHO, LatReferenceVoice.CABASA, 1320)
    )
    HandPercGenre.SON_JAROCHO_MEX -> AcousticParts(
        AcousticSeat(14, "Quijada Tap", AcousticSource.WOODBLOCK, LatReferenceVoice.CLAVE, 1060),
        AcousticSeat(15, "Pandero Son", AcousticSource.PANDERETA, LatReferenceVoice.PANDEIRO, 195)
    )
    HandPercGenre.TIMBA_TIMBALES -> AcousticParts(
        AcousticSeat(12, "Charanga Bell", AcousticSource.CHARANGA_BELL, LatReferenceVoice.CAMPANA, 859),
        AcousticSeat(14, "Chekere", AcousticSource.CHEKERE, LatReferenceVoice.CABASA, 1110)
    )
    HandPercGenre.BELE -> AcousticParts(
        AcousticSeat(12, "Tibwa Cross", AcousticSource.STICKS, LatReferenceVoice.CLAVE, 1060),
        AcousticSeat(15, "Chacha Bele", AcousticSource.MARACAS, LatReferenceVoice.MARACAS, 1610)
    )
    HandPercGenre.GWO_KA -> AcousticParts(
        AcousticSeat(13, "Chacha Roll", AcousticSource.SHAKERS, LatReferenceVoice.CABASA, 1240),
        AcousticSeat(15, "Ka Rim", AcousticSource.WOODBLOCK, LatReferenceVoice.CLAVE, 969)
    )
    HandPercGenre.SHATTA -> AcousticParts(
        AcousticSeat(10, "Ka Slap", AcousticSource.TANBOU, LatReferenceVoice.CONGA, 258),
        AcousticSeat(12, "Chacha Cut", AcousticSource.MARACAS, LatReferenceVoice.MARACAS, 1470)
    )
    HandPercGenre.ANY -> null
}

internal fun AfricanPercGenre.acousticParts(): AcousticParts<AfricanPercVoice>? = when (this) {
    AfricanPercGenre.WEST_AFRICAN_MANDE -> AcousticParts(
        AcousticSeat(7, "Kenkeni", AcousticSource.KENKENI, AfricanPercVoice.KEBERO_SKIN, 152),
        AcousticSeat(13, "Krin", AcousticSource.SLIT_DRUM, AfricanPercVoice.LOG_DRUM, 243)
    )
    AfricanPercGenre.AFROBEAT_LAGOS -> AcousticParts(
        AcousticSeat(7, "Sakara", AcousticSource.SAKARA, AfricanPercVoice.KEBERO_SKIN, 214),
        AcousticSeat(13, "Agogo Tap", AcousticSource.AGOGO_BELL, AfricanPercVoice.GANKOGUI_BELL, 850)
    )
    AfricanPercGenre.AMAPIANO_LOG -> AcousticParts(
        AcousticSeat(7, "Log Knock", AcousticSource.LOG_DRUM, AfricanPercVoice.LOG_DRUM, 142),
        AcousticSeat(13, "Caxixi Log", AcousticSource.CAXIXI, AfricanPercVoice.SHEKERE_RATTLE, 190)
    )
    AfricanPercGenre.ETHIO_GROOVE -> AcousticParts(
        AcousticSeat(7, "Kebero Tap", AcousticSource.HAND_DRUM, AfricanPercVoice.KEBERO_SKIN, 178),
        AcousticSeat(13, "Sistrum", AcousticSource.SISTRUM, AfricanPercVoice.SHEKERE_RATTLE, 205)
    )
    AfricanPercGenre.CONGOLESE_SOUKOUS -> AcousticParts(
        AcousticSeat(7, "Lokole Tap", AcousticSource.SLIT_DRUM, AfricanPercVoice.LOG_DRUM, 198),
        AcousticSeat(13, "Likembe", AcousticSource.LIKEMBE, AfricanPercVoice.MBIRA_TINE, 487)
    )
    AfricanPercGenre.NYABINGHI_ROOTS -> AcousticParts(
        AcousticSeat(7, "Kette Tap", AcousticSource.NYAHBINGI, AfricanPercVoice.KEBERO_SKIN, 183),
        AcousticSeat(13, "Binghi Bell", AcousticSource.AFRICAN_BELL, AfricanPercVoice.GANKOGUI_BELL, 750)
    )
    AfricanPercGenre.GNAGA_MOROCCAN -> AcousticParts(
        AcousticSeat(7, "Tbel Edge", AcousticSource.MOROCCO_DRUM, AfricanPercVoice.KEBERO_SKIN, 174),
        AcousticSeat(13, "Qraqeb Snap", AcousticSource.ANVIL, AfricanPercVoice.GANKOGUI_BELL, 910)
    )
    AfricanPercGenre.AFRO_HOUSE_TRIBAL -> AcousticParts(
        AcousticSeat(7, "Tribal Slit", AcousticSource.SLIT_DRUM, AfricanPercVoice.LOG_DRUM, 220),
        AcousticSeat(13, "Axatse House", AcousticSource.AXATSE, AfricanPercVoice.SHEKERE_RATTLE, 187)
    )
    AfricanPercGenre.SHONA_MBIRA_ZIM -> AcousticParts(
        AcousticSeat(7, "Ngoma Edge", AcousticSource.HAND_DRUM, AfricanPercVoice.KEBERO_SKIN, 172),
        AcousticSeat(13, "Sanza", AcousticSource.SANZA, AfricanPercVoice.MBIRA_TINE, 610)
    )
    AfricanPercGenre.SENEGAL_SABAR -> AcousticParts(
        AcousticSeat(7, "Sabar Rim", AcousticSource.STICKS, AfricanPercVoice.KEBERO_RIM, 716),
        AcousticSeat(13, "Calabash", AcousticSource.GOURD, AfricanPercVoice.SHEKERE_RATTLE, 172)
    )
    AfricanPercGenre.GHANA_KPATSA_EWE -> AcousticParts(
        AcousticSeat(7, "Apentemma", AcousticSource.APENTEMMA, AfricanPercVoice.KEBERO_SKIN, 184),
        AcousticSeat(13, "Atoke", AcousticSource.ATOKE, AfricanPercVoice.GANKOGUI_BELL, 874)
    )
    AfricanPercGenre.NIGERIA_FUJI_BATA -> AcousticParts(
        AcousticSeat(7, "Bata Edge", AcousticSource.BATA, AfricanPercVoice.KEBERO_SKIN, 210),
        AcousticSeat(13, "Asalato", AcousticSource.TELEVI, AfricanPercVoice.SHEKERE_RATTLE, 189)
    )
    AfricanPercGenre.SOUTH_AFRICA_GQOM -> AcousticParts(
        AcousticSeat(7, "Gqom Knock", AcousticSource.NIGERIAN_LOG_DRUM, AfricanPercVoice.LOG_DRUM, 122),
        AcousticSeat(13, "Gqom Metal Hit", AcousticSource.AFRICAN_BELL, AfricanPercVoice.GANKOGUI_BELL, 820)
    )
    AfricanPercGenre.DESERT_TUAREG_TINDE -> AcousticParts(
        AcousticSeat(7, "Tinde Skin", AcousticSource.HAND_DRUM, AfricanPercVoice.KEBERO_SKIN, 169),
        AcousticSeat(13, "Gourd Tap", AcousticSource.GOURD, AfricanPercVoice.KEBERO_RIM, 399)
    )
    AfricanPercGenre.SHATTA -> AcousticParts(
        AcousticSeat(11, "Tibwa Rim", AcousticSource.STICKS, AfricanPercVoice.KEBERO_RIM, 885),
        AcousticSeat(13, "Chacha Cut", AcousticSource.MARACAS, AfricanPercVoice.SHEKERE_RATTLE, 197)
    )
    AfricanPercGenre.BELE -> AcousticParts(
        AcousticSeat(12, "Tibwa Cross", AcousticSource.STICKS, AfricanPercVoice.KEBERO_RIM, 1010),
        AcousticSeat(15, "Chacha Bele", AcousticSource.MARACAS, AfricanPercVoice.SHEKERE_RATTLE, 167)
    )
    AfricanPercGenre.GWO_KA -> AcousticParts(
        AcousticSeat(13, "Chacha Roll", AcousticSource.SHAKERS, AfricanPercVoice.SHEKERE_RATTLE, 198),
        AcousticSeat(15, "Ka Rim", AcousticSource.WOODBLOCK, AfricanPercVoice.KEBERO_RIM, 964)
    )
    AfricanPercGenre.ANY -> null
}

internal fun AsianPercGenre.acousticParts(): AcousticParts<AsianPercVoice>? = when (this) {
    AsianPercGenre.TAIKO_MATSURI -> AcousticParts(
        AcousticSeat(4, "Okedo", AcousticSource.OKEDO, AsianPercVoice.TAIKO_BARREL, 152),
        AcousticSeat(9, "Atarigane", AcousticSource.ATARIGANE, AsianPercVoice.GAMELAN_BRONZE, 869)
    )
    AsianPercGenre.JAVANESE_GAMELAN -> AcousticParts(
        AcousticSeat(8, "Saron Demung", AcousticSource.SARON_DEMUNG, AsianPercVoice.GAMELAN_BRONZE, 319),
        AcousticSeat(9, "Ketuk", AcousticSource.KETUK, AsianPercVoice.GAMELAN_BRONZE, 489)
    )
    AsianPercGenre.BALINESE_KECAK -> AcousticParts(
        AcousticSeat(8, "Pemade", AcousticSource.PEMADE, AsianPercVoice.GAMELAN_BRONZE, 530),
        AcousticSeat(9, "Kantil", AcousticSource.KANTIL, AsianPercVoice.GAMELAN_BRONZE, 1050)
    )
    AsianPercGenre.CHINESE_OPERA_PERC -> AcousticParts(
        AcousticSeat(4, "Tanggu", AcousticSource.TANGKU, AsianPercVoice.TAIKO_BARREL, 169),
        AcousticSeat(9, "Bianzhong", AcousticSource.BIANZHONG, AsianPercVoice.GAMELAN_BRONZE, 699)
    )
    AsianPercGenre.KOREAN_SAMULNORI -> AcousticParts(
        AcousticSeat(8, "Janggu Rim", AcousticSource.STICKS, AsianPercVoice.TAIKO_RIM, 866),
        AcousticSeat(9, "Sogo Tap", AcousticSource.HAND_DRUM, AsianPercVoice.JANGGU_HEAD, 234)
    )
    AsianPercGenre.ZEN_TEMPLE -> AcousticParts(
        AcousticSeat(4, "Keisu Low", AcousticSource.TIBETAN_SINGING_BOWLS, AsianPercVoice.GAMELAN_BRONZE, 249),
        AcousticSeat(9, "Rin Chime", AcousticSource.TEMPLE_BELLS, AsianPercVoice.GAMELAN_BRONZE, 968)
    )
    AsianPercGenre.OKINAWA_EISA -> AcousticParts(
        AcousticSeat(4, "Uchiwa", AcousticSource.UCHIWA_DAIKO, AsianPercVoice.TAIKO_BARREL, 178),
        AcousticSeat(8, "Paranku Tap", AcousticSource.HIRA_DAIKO, AsianPercVoice.JANGGU_HEAD, 293)
    )
    AsianPercGenre.TIBETAN_SINGING -> AcousticParts(
        AcousticSeat(8, "Damaru Tap", AcousticSource.DAMROO, AsianPercVoice.JANGGU_HEAD, 309),
        AcousticSeat(9, "Drilbu", AcousticSource.TIBETAN_TEMPLE_BELLS, AsianPercVoice.GAMELAN_BRONZE, 1010)
    )
    AsianPercGenre.INDIAN_MRIDANGAM -> AcousticParts(
        AcousticSeat(8, "Ghatam Tap", AcousticSource.GHATAM, AsianPercVoice.MOKUGYO_WOOD, 481),
        AcousticSeat(9, "Manjira", AcousticSource.MANJEERA, AsianPercVoice.CHAPPA_CYMBAL, 1160)
    )
    AsianPercGenre.VIETNAMESE_DAN_DA -> AcousticParts(
        AcousticSeat(4, "Trong Tap", AcousticSource.HAND_DRUM, AsianPercVoice.JANGGU_HEAD, 201),
        AcousticSeat(9, "Phach", AcousticSource.STICKS, AsianPercVoice.HYOSHIGI_CLACK, 1174)
    )
    AsianPercGenre.KABUKI_HAYASHI -> AcousticParts(
        AcousticSeat(8, "Tsuke Board", AcousticSource.WOODBLOCK, AsianPercVoice.MOKUGYO_WOOD, 637),
        AcousticSeat(9, "Suzu", AcousticSource.SUZU, AsianPercVoice.CHAPPA_CYMBAL, 1290)
    )
    AsianPercGenre.BHANGRA_DHOL_PUNJAB -> AcousticParts(
        AcousticSeat(8, "Khartal", AcousticSource.KHARTALS, AsianPercVoice.HYOSHIGI_CLACK, 1038),
        AcousticSeat(9, "Chimta Ring", AcousticSource.CHIMTA, AsianPercVoice.CHAPPA_CYMBAL, 1120)
    )
    AsianPercGenre.THAI_PIPHAT -> AcousticParts(
        AcousticSeat(4, "Klong Hit", AcousticSource.HAND_DRUM, AsianPercVoice.TAIKO_BARREL, 132),
        AcousticSeat(9, "Ching Tap", AcousticSource.CHING, AsianPercVoice.CHAPPA_CYMBAL, 1272)
    )
    AsianPercGenre.SHAKUHACHI_LOFI_ZEN -> AcousticParts(
        AcousticSeat(4, "Bamboo Node", AcousticSource.BAMBOOS, AsianPercVoice.MOKUGYO_WOOD, 380),
        AcousticSeat(9, "Temple Bell", AcousticSource.TEMPLE_BELLS, AsianPercVoice.GAMELAN_BRONZE, 720)
    )
    AsianPercGenre.ANY -> null
    AsianPercGenre.KERALA_CHENDA -> AcousticParts(
        AcousticSeat(8, "Manjira Tap", AcousticSource.MANJEERA, AsianPercVoice.CHAPPA_CYMBAL, 1060),
        AcousticSeat(9, "Wood Clap", AcousticSource.STICKS, AsianPercVoice.HYOSHIGI_CLACK, 881)
    )
    AsianPercGenre.BIANZHONG_COURT -> AcousticParts(
        AcousticSeat(4, "Wood Block", AcousticSource.TEMPLE_BLOCKS, AsianPercVoice.MOKUGYO_WOOD, 455),
        AcousticSeat(9, "Bronze Clash", AcousticSource.CHINESE_CYMBALS, AsianPercVoice.CHAPPA_CYMBAL, 982)
    )
}
