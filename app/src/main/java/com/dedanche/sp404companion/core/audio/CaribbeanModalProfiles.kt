package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/** Provisional physical-model profiles, not calibrated instrument measurements. */
internal object CaribbeanModalProfiles {
    fun patches(genre: ModalDrumGenre, random: Random): List<Pair<String, ModalDrumPatch>> {
        fun drum(name: String, hz: Float, stroke: Int): Pair<String, ModalDrumPatch> {
            val bend = stroke == 4 || stroke == 5
            return name to ModalDrumPatch(
                voice = if (stroke == 0) DrumVoice.KICK else DrumVoice.PERC,
                fundamentalHz = hz, decayMs = listOf(285f,255f,92f,48f,240f,180f,55f,65f)[stroke],
                resonanceQ = when (stroke) { 0 -> 28f; 1 -> 24f; 2 -> 16f; 3, 6 -> 9f; else -> 20f },
                damping = when (stroke) { 0 -> .58f; 1 -> .48f; 2 -> .28f; 3, 6 -> .84f; 7 -> .38f; else -> .65f },
                malletHardness = when (stroke) { 0 -> .30f; 1 -> .48f; 2 -> .94f; 3, 6 -> .36f; 7 -> .88f; else -> .45f },
                strikePosition = when (stroke) { 0 -> .49f; 1 -> .24f; 2, 7 -> .12f; else -> .18f },
                pitchBendSemi = if (bend) 5f else 0f, pitchBendUp = bend,
                pitchBendMs = 95f, caribbeanCavity = true, drive = .04f, seed = random.nextInt(1, Int.MAX_VALUE))
        }
        fun wood(name: String, hz: Float) = name to ModalDrumPatch(DrumVoice.RIMSHOT,hz,65f,
            geometry = ModalGeometry.BAR_MARIMBA, resonanceQ = 12f, damping = .78f,
            malletHardness = .9f, drive = .03f, seed = random.nextInt(1,Int.MAX_VALUE))
        fun noise(name: String, decay: Float) = name to ModalDrumPatch(DrumVoice.SHAKER,1800f,decay,
            geometry = ModalGeometry.PLATE_METAL, exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = 5f, damping = .85f, wireMix = .8f, wireDecayMs = decay,
            drive = .02f, seed = random.nextInt(1,Int.MAX_VALUE), caribbeanChacha = name.startsWith("Chacha"))
        if (genre == ModalDrumGenre.SHATTA) {
            fun hit(name: String, voice: DrumVoice, hz: Float, ms: Float, metal: Boolean = false, noise: Boolean = false) =
                name to ModalDrumPatch(voice, hz, ms,
                    geometry = if (metal) ModalGeometry.PLATE_METAL else ModalGeometry.MEMBRANE_CIRCULAR,
                    exciter = if (noise) ModalExciter.BRUSH_BURST else ModalExciter.MALLET_IMPULSE,
                    resonanceQ = if (voice == DrumVoice.KICK) 32f else 12f,
                    damping = .76f, malletHardness = .82f,
                    pitchBendSemi = if (voice == DrumVoice.KICK) 18f else 0f,
                    pitchBendMs = 22f, wireMix = if (noise) .65f else 0f,
                    wireDecayMs = ms, shellRoomMix = .03f, drive = .22f,
                    transientPunch = if (voice == DrumVoice.KICK) (if (hz < 55f) .48f else .64f) else .48f, seed = random.nextInt(1, Int.MAX_VALUE))
            return listOf(
                hit("Shatta Sub Kick", DrumVoice.KICK, 48f, 185f),
                hit("Shatta Punch Kick", DrumVoice.KICK, 61f, 105f),
                hit("Dry Snare", DrumVoice.SNARE, 205f, 78f, noise = true),
                hit("Sharp Clap", DrumVoice.CLAP, 310f, 58f, noise = true),
                hit("Closed Hat", DrumVoice.CLOSED_HAT, 6500f, 42f, true, true),
                hit("Open Hat", DrumVoice.OPEN_HAT, 5800f, 155f, true, true),
                wood("Dry Rim", 820f), wood("Shatta Click", 1050f),
                hit("Low Tom", DrumVoice.TOM, 105f, 110f),
                hit("High Tom", DrumVoice.TOM, 180f, 80f),
                hit("Metal Bell", DrumVoice.COWBELL, 780f, 90f, true),
                noise("Short Shaker", 45f),
                hit("Ghost Snare", DrumVoice.SNARE, 240f, 55f, noise = true),
                hit("Metal Accent", DrumVoice.PERC, 950f, 65f, true),
                wood("Wood Accent", 700f),
                hit("Short Splash", DrumVoice.CYMBAL, 4200f, 140f, true, true))
        }
        return if (genre == ModalDrumGenre.BELE) {
            listOf("Bass","Open","Slap","Mute","Heel","Bend","Ghost","Rim").mapIndexed { i,n -> drum("Tanbou $n",110f * listOf(1f,1.16f,1.30f,1f,1f,1.15f,1.05f,1.32f)[i],i) } +
                listOf("Low","High","Ghost","Accent","Dry","Bright").mapIndexed { i,n -> wood("Tibwa $n",650f+i*95f) } +
                listOf(noise("Hand Clap",45f),drum("Tanbou Accent",125f,2))
        } else {
            require(genre == ModalDrumGenre.GWO_KA)
            listOf("Boula 1" to 85f,"Boula 2" to 105f,"Make" to 165f).flatMap { (name,hz) ->
                listOf("Bass","Open","Slap","Mute").mapIndexed { i,n -> drum("$name $n",hz * listOf(1f,1.16f,1.30f,1f)[i],i) }
            } + listOf(noise("Chacha Short",65f),noise("Chacha Long",140f),wood("Tibwa",850f),noise("Hand Clap",45f))
        }
    }
}
