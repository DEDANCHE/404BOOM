package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/** Provisional physical-model profiles, not calibrated instrument measurements. */
internal object CaribbeanModalProfiles {
    fun patches(genre: ModalDrumGenre, random: Random, rootNote: Int = 36): List<Pair<String, ModalDrumPatch>> {
        val rootMult = CaribbeanVoicing.rootMultiplier(rootNote)
        val kitTuneMult = CaribbeanVoicing.semiJitter(rootMult, 0.8, random)
        fun drum(name: String, hz: Float, stroke: Int): Pair<String, ModalDrumPatch> {
            val bend = stroke == 4 || stroke == 5
            val baseDecay = listOf(285f, 255f, 92f, 48f, 240f, 180f, 55f, 65f)[stroke]
            val baseQ = when (stroke) { 0 -> 28f; 1 -> 24f; 2 -> 16f; 3, 6 -> 9f; else -> 20f }
            val baseDamp = when (stroke) { 0 -> .58f; 1 -> .48f; 2 -> .28f; 3, 6 -> .84f; 7 -> .38f; else -> .65f }
            val baseHard = when (stroke) { 0 -> .30f; 1 -> .48f; 2 -> .94f; 3, 6 -> .36f; 7 -> .88f; else -> .45f }
            val basePos = when (stroke) { 0 -> .49f; 1 -> .24f; 2, 7 -> .12f; else -> .18f }
            return name to ModalDrumPatch(
                voice = if (stroke == 0) DrumVoice.KICK else DrumVoice.PERC,
                fundamentalHz = CaribbeanVoicing.semiJitter(hz * kitTuneMult, 1.3, random),
                decayMs = CaribbeanVoicing.jitter(baseDecay, 0.22, random),
                resonanceQ = CaribbeanVoicing.jitter(baseQ, 0.22, random),
                damping = (baseDamp + CaribbeanVoicing.range(-0.12, 0.12, random)).coerceIn(0.12f, 0.94f),
                malletHardness = (baseHard + CaribbeanVoicing.range(-0.12, 0.12, random)).coerceIn(0.15f, 0.98f),
                strikePosition = (basePos + CaribbeanVoicing.range(-0.07, 0.07, random)).coerceIn(0.05f, 0.49f),
                pitchBendSemi = if (bend) CaribbeanVoicing.range(3.5, 7.2, random) else CaribbeanVoicing.range(0.0, 1.6, random),
                pitchBendUp = bend,
                pitchBendMs = CaribbeanVoicing.jitter(95f, 0.22, random),
                shellRoomMix = CaribbeanVoicing.range(0.02, 0.14, random),
                caribbeanCavity = true,
                drive = CaribbeanVoicing.range(0.03, 0.16, random),
                seed = random.nextInt(1, Int.MAX_VALUE)
            ).validated()
        }
        fun wood(name: String, hz: Float, followKitRoot: Boolean = true) = name to ModalDrumPatch(
            DrumVoice.RIMSHOT,
            CaribbeanVoicing.semiJitter(if (followKitRoot) hz * kitTuneMult else hz, 1.5, random),
            CaribbeanVoicing.jitter(65f, 0.24, random),
            geometry = ModalGeometry.BAR_MARIMBA,
            resonanceQ = CaribbeanVoicing.jitter(12f, 0.24, random),
            damping = CaribbeanVoicing.range(0.62, 0.88, random),
            malletHardness = CaribbeanVoicing.range(0.76, 0.98, random),
            strikePosition = CaribbeanVoicing.range(0.12, 0.34, random),
            drive = CaribbeanVoicing.range(0.02, 0.14, random),
            seed = random.nextInt(1, Int.MAX_VALUE)
        ).validated()
        fun noise(name: String, decay: Float) = name to ModalDrumPatch(
            DrumVoice.SHAKER,
            CaribbeanVoicing.semiJitter(1800f, 2.0, random),
            CaribbeanVoicing.jitter(decay, 0.22, random),
            geometry = ModalGeometry.PLATE_METAL,
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = CaribbeanVoicing.range(3.8, 7.2, random),
            damping = CaribbeanVoicing.range(0.74, 0.92, random),
            wireMix = CaribbeanVoicing.range(0.68, 0.92, random),
            wireDecayMs = CaribbeanVoicing.jitter(decay, 0.22, random),
            drive = CaribbeanVoicing.range(0.01, 0.10, random),
            seed = random.nextInt(1, Int.MAX_VALUE),
            caribbeanChacha = name.startsWith("Chacha")
        ).validated()
        if (genre == ModalDrumGenre.SHATTA) {
            fun hit(name: String, voice: DrumVoice, hz: Float, ms: Float, metal: Boolean = false, noise: Boolean = false) =
                name to ModalDrumPatch(
                    voice,
                    if (voice == DrumVoice.KICK) hz else
                        CaribbeanVoicing.semiJitter(hz, 1.8, random),
                    CaribbeanVoicing.jitter(ms, 0.24, random),
                    geometry = if (metal) ModalGeometry.PLATE_METAL else ModalGeometry.MEMBRANE_CIRCULAR,
                    exciter = if (noise) ModalExciter.BRUSH_BURST else ModalExciter.MALLET_IMPULSE,
                    resonanceQ = CaribbeanVoicing.jitter(if (voice == DrumVoice.KICK) 32f else 12f, 0.24, random),
                    damping = CaribbeanVoicing.range(0.62, 0.86, random),
                    malletHardness = CaribbeanVoicing.range(0.68, 0.95, random),
                    strikePosition = CaribbeanVoicing.range(0.10, 0.42, random),
                    pitchBendSemi = if (voice == DrumVoice.KICK) CaribbeanVoicing.range(13.0, 23.0, random) else CaribbeanVoicing.range(0.0, 3.5, random),
                    pitchBendMs = CaribbeanVoicing.jitter(22f, 0.25, random),
                    wireMix = if (noise) CaribbeanVoicing.range(0.50, 0.82, random) else 0f,
                    wireDecayMs = CaribbeanVoicing.jitter(ms, 0.24, random),
                    shellRoomMix = CaribbeanVoicing.range(0.01, 0.08, random),
                    drive = CaribbeanVoicing.range(0.14, 0.36, random),
                    transientPunch = if (voice == DrumVoice.KICK) {
                        if (hz < 55f) CaribbeanVoicing.range(0.36, 0.62, random) else CaribbeanVoicing.range(0.50, 0.78, random)
                    } else CaribbeanVoicing.range(0.34, 0.66, random),
                    seed = random.nextInt(1, Int.MAX_VALUE)
                ).validated()
            val subHz = CaribbeanVoicing.shattaKickHz(rootNote, false, random)
            val punchHz = maxOf(
                CaribbeanVoicing.shattaKickHz(rootNote, true, random),
                subHz * 1.05946309436f
            ).coerceIn(49f, 82f)
            return listOf(
                hit("Shatta Sub Kick", DrumVoice.KICK, subHz, 185f),
                hit("Shatta Punch Kick", DrumVoice.KICK, punchHz, 105f),
                hit("Dry Snare", DrumVoice.SNARE, 205f * rootMult, 78f, noise = true),
                hit("Sharp Clap", DrumVoice.CLAP, 310f * rootMult, 58f, noise = true),
                wood("Dry Rim", 820f),
                hit("Closed Hat", DrumVoice.CLOSED_HAT, 6500f, 42f, true, true),
                hit("Open Hat", DrumVoice.OPEN_HAT, 5800f, 155f, true, true),
                wood("Shatta Click", 1050f),
                hit("Low Tom", DrumVoice.TOM, 105f * rootMult, 110f),
                hit("High Tom", DrumVoice.TOM, 180f * rootMult, 80f),
                hit("Metal Bell", DrumVoice.COWBELL, 780f * rootMult, 90f, true),
                noise("Short Shaker", 45f),
                hit("Ghost Snare", DrumVoice.SNARE, 240f, 55f, noise = true),
                hit("Metal Accent", DrumVoice.PERC, 950f, 65f, true),
                wood("Wood Accent", 700f),
                hit("Short Splash", DrumVoice.CYMBAL, 4200f, 140f, true, true))
        }
        return if (genre == ModalDrumGenre.BELE) {
            listOf("Bass","Open","Slap","Mute","Heel","Bend","Ghost","Rim").mapIndexed { i,n -> drum("Tanbou $n",110f * listOf(1f,1.16f,1.30f,1f,1f,1.15f,1.05f,1.32f)[i],i) } +
                listOf("Low","High","Ghost","Accent","Dry","Bright").mapIndexed { i,n -> wood("Tibwa $n",650f+i*95f, false) } +
                listOf(noise("Hand Clap",45f),drum("Tanbou Accent",125f,2))
        } else {
            require(genre == ModalDrumGenre.GWO_KA)
            listOf("Boula 1" to 85f,"Boula 2" to 105f,"Make" to 165f).flatMap { (name,hz) ->
                listOf("Bass","Open","Slap","Mute").mapIndexed { i,n -> drum("$name $n",hz * listOf(1f,1.16f,1.30f,1f)[i],i) }
            } + listOf(noise("Chacha Short",65f),noise("Chacha Long",140f),wood("Tibwa",850f, false),noise("Hand Clap",45f))
        }
    }
}
