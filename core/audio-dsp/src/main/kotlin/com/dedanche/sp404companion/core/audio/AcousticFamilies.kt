package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.audio.AcousticSource.*

// Explicit pad labels distinguish instruments that use the same physical renderer.
internal fun MembraneDrumPatch.acousticSource(label: String): AcousticSource = when {
    label.startsWith("Brush") -> BRUSHES
    label.startsWith("Shime") -> SHIME_DAIKO
    label.startsWith("Nagado") -> NAGADO_DAIKO
    label == "Odaiko" -> ODAIKO
    label == "Okedo" -> OKEDO
    label == "Hira" -> HIRA_DAIKO
    label.startsWith("Tar") -> TAR
    label.startsWith("Riq") -> RIQQ
    label.startsWith("Bodhr") -> BODHRAN
    label.startsWith("Bendir") -> BENDIR
    label.startsWith("Ashiko") -> ASHIKO
    label.startsWith("Bongo") -> BONGOS
    label == "Sangban" -> SANGBAN
    label == "Kenkeni" -> KENKENI
    label == "Mridang" -> MRIDANGAM
    label.startsWith("Timbal") -> TIMBAL
    label == "Tamborim" -> TAMBORIM
    label == "CuicaHit" -> CUICA
    label == "AnvilShl" -> ANVIL
    label == "KettleRm" -> KETTLE_DRUM
    else -> when (reference) {
        MembraneReference.BATA -> KIT_BATA
        MembraneReference.ZABUMBA -> KIT_ZABUMBA
        MembraneReference.PANDEIRO -> KIT_PANDEIRO
        MembraneReference.TOMBAK -> KIT_TOMBAK
        MembraneReference.DAF -> KIT_DAF
        MembraneReference.SOGO -> KIT_SOGO
        MembraneReference.KAGAN -> KIT_KAGAN
        MembraneReference.GOME -> KIT_GOME
        MembraneReference.TAIKO -> TAIKOS
        MembraneReference.SURDO -> SURDO
        MembraneReference.DJEMBE_TONE, MembraneReference.DJEMBE_SLAP -> DJEMBE
        MembraneReference.BODHRAN -> BODHRAN
        MembraneReference.FRAME -> HAND_DRUM
        MembraneReference.JAZZ_KICK -> BASS_DRUMS
        MembraneReference.FLOOR_TOM, MembraneReference.RACK_TOM,
        MembraneReference.TENOR, MembraneReference.ROTO_TOM -> TOMS
        MembraneReference.MARCHING_SNARE -> SNARES
        MembraneReference.CROSS_STICK -> STICKS
        MembraneReference.TIMPANI -> TIMPANI
        MembraneReference.DOUM, MembraneReference.TEK -> DARBUKA
        MembraneReference.BAYAN, MembraneReference.DAYAN -> TABLA
        MembraneReference.CAIXA -> CAIXA
        MembraneReference.REPINIQUE -> REPINIQUE
        MembraneReference.DUNUN -> DOUN_DOUN
        MembraneReference.BENDIR -> BENDIR
        MembraneReference.DOHOL -> DHOL
        MembraneReference.INDUSTRIAL_SHELL -> ANVIL
        MembraneReference.NYABINGHI_FUNDEH -> NYAHBINGI
        null -> when (role) {
            MembranePadRole.RIM_CLICK -> RIMS
            MembranePadRole.TAIKO_BOOM -> BASS_DRUMS
            MembranePadRole.DEEP_TOM -> TOMS
            MembranePadRole.SNARE_MEMBRANE -> SNARES
            else -> HAND_DRUM
        }
    }
}

internal fun HandPercPatch.acousticSource(label: String): AcousticSource = when {
    label.startsWith("Tibwa") -> STICKS
    label.startsWith("Tanbou") || label.startsWith("Boula") || label.startsWith("Mak") -> TANBOU
    label.startsWith("Chacha") -> MARACAS
    label.startsWith("Alfaia") -> ALFAIA
    label.startsWith("Atabaque") -> ATABAQUE
    label.startsWith("Tambora ") -> TAMBORA
    label.startsWith("Tamborim") -> TAMBORIM
    label.startsWith("Caixa") -> CAIXA
    label.startsWith("Repinique") -> REPINIQUE
    label.startsWith("Pandereta") -> PANDERETA
    label.startsWith("Castanet") -> CASTANETS
    label.startsWith("Ganza") -> GANZA
    label.startsWith("Agogo") -> AGOGO_BELLS
    label.startsWith("Maraca") -> MARACAS
    label.startsWith("Cabasa") -> CABASA
    label.startsWith("Guira") || label.startsWith("Guacharaca") -> GUIROS
    else -> when (body) {
        HandPercBody.CONGA -> CONGA
        HandPercBody.BONGO -> BONGOS
        HandPercBody.SURDO_TAMBORA -> SURDO
        HandPercBody.CAJON -> CAJON
        HandPercBody.CLAVE_WOOD -> CLAVES
        HandPercBody.TIMBALE -> TIMBALES
        HandPercBody.CUICA -> CUICA
        HandPercBody.CAMPANA_AGOGO -> CAMPANA
        HandPercBody.PANDEIRO_FRAME -> PANDEIRO
        HandPercBody.SHAKER_GUIRO -> when (latReferenceVoice) {
            LatReferenceVoice.CABASA -> CABASA
            LatReferenceVoice.MARACAS -> MARACAS
            else -> if (articulation == HandPercArticulation.SCRAPE) GUIRO else SHAKERS
        }
    }
}

internal fun AfricanPercPatch.acousticSource(label: String): AcousticSource = when {
    label.startsWith("Tibwa") -> STICKS
    label.startsWith("Tanbou") || label.startsWith("Boula") || label.startsWith("Mak") -> TANBOU
    label.startsWith("Chacha") -> MARACAS
    label.startsWith("Axatse") -> AXATSE
    label.startsWith("Bata") -> BATA
    label.startsWith("Kagan") -> KAGAN
    label.startsWith("Sogo") -> SOGO
    label.startsWith("Sangban") -> SANGBAN
    label.startsWith("Kpanlogo") -> KPANLOGO
    label.startsWith("Ashiko") -> ASHIKO
    label.startsWith("Fundeh") || label.startsWith("Repeater") -> NYAHBINGI
    label.startsWith("Agogo") -> AGOGO_BELLS
    label.startsWith("Gourd") || label.startsWith("Hosho") -> GOURD
    label.startsWith("Bendir") -> BENDIR
    label.startsWith("Conga") -> CONGA
    else -> when (voiceType) {
        AfricanPercVoice.DUNUN_BASS -> DOUN_DOUN
        AfricanPercVoice.LOG_DRUM -> LOG_DRUM
        AfricanPercVoice.TAMA_TALKING -> TALKING_DRUM
        AfricanPercVoice.GANKOGUI_BELL -> GANKOGUI
        AfricanPercVoice.SHEKERE_RATTLE -> CHEKERE
        AfricanPercVoice.BALAFON_BAR -> BALAFON
        AfricanPercVoice.MBIRA_TINE -> MBIRA
        AfricanPercVoice.KEBERO_SKIN -> HAND_DRUM
        AfricanPercVoice.KEBERO_RIM -> RIMS
        else -> DJEMBE
    }
}

internal fun AsianPercPatch.acousticSource(label: String): AcousticSource = when {
    referenceVoice == AsianReferenceVoice.CHENDA -> KIT_CHENDA
    referenceVoice == AsianReferenceVoice.UDAKU -> KIT_UDAKU
    referenceVoice == AsianReferenceVoice.BIANZHONG -> KIT_BIANZHONG
    referenceVoice == AsianReferenceVoice.TANGGU -> KIT_TANGGU
    referenceVoice == AsianReferenceVoice.LUO -> KIT_LUO
    label.startsWith("Ilathalam") -> KIT_THALAMS
    label.startsWith("Bo ") -> CHINESE_CYMBALS
    label.startsWith("Shime") -> SHIME_DAIKO
    label.startsWith("Nagado") -> NAGADO_DAIKO
    label.contains("Odaiko") || label.startsWith("O-Daiko") -> ODAIKO
    label.startsWith("Kendang") -> KENDANG
    label.startsWith("Naobo") -> CHINESE_CYMBALS
    label.startsWith("Xiaoluo") || label.startsWith("Daluo") -> LUO_GONG
    label.startsWith("Chimta") -> CHIMTA
    label.startsWith("Ceng-Ceng") -> CENG_CENG
    label.startsWith("Ching") -> CHING
    label.startsWith("Tingsha") -> TINGSHA
    label.startsWith("Rolmo") -> TIBETAN_CYMBALS
    label.startsWith("Rin Bowl") || label.startsWith("Keisu") -> TIBETAN_SINGING_BOWLS
    label.startsWith("Ghatam") -> GHATAM
    label.startsWith("Mridangam") || label.startsWith("Thoppi") || label == "Valanthalai" -> MRIDANGAM
    label.startsWith("Kanjira") -> KANJEERA
    label.startsWith("Morsing") -> MORSING
    label.startsWith("Manjira") -> MANJEERA
    label.startsWith("Kkwaenggwari") -> KKWENGGWARI
    label.startsWith("Dholak") -> DHOLAK
    label.startsWith("Dhol ") -> DHOL
    label.contains("tsuzumi") -> TSUZUMI
    label.startsWith("Reyong") -> REYONG
    label.startsWith("Kenong") -> KENONG
    label.startsWith("Bonang") -> BONANG
    label.startsWith("Gong Ageng") -> INDONESIAN_GONG
    label.startsWith("Khong") -> THAI_GONG
    label.startsWith("Atarigane") -> ATARIGANE
    label.contains("Bamboo") -> BAMBOOS
    else -> when (voiceType) {
        AsianPercVoice.TAIKO_BARREL -> TAIKOS
        AsianPercVoice.TAIKO_RIM -> RIMS
        AsianPercVoice.JANGGU_HEAD -> CHANGGO
        AsianPercVoice.CHAPPA_CYMBAL -> CHAPPA
        AsianPercVoice.MOKUGYO_WOOD -> TEMPLE_BLOCKS
        AsianPercVoice.HYOSHIGI_CLACK -> HYOUSHIGI
        AsianPercVoice.OPERA_GONG -> CHINESE_GONGS
        AsianPercVoice.GAMELAN_BRONZE -> GAMELAN
    }
}
