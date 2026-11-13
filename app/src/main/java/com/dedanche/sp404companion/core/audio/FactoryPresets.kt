package com.dedanche.sp404companion.core.audio

object FactoryPresets {

    val DRUM_PRESETS: Map<String, DrumPatch> = linkedMapOf(
        "Boom Bap Kick" to DrumPatch(
            voice = DrumVoice.KICK, pitchHz = 52f, decayMs = 210f, sweep = 0.65f,
            noise = 0.03f, toneHz = 1800f, drive = 0.25f, attackMs = 1.2f, pitchDecayMs = 22f
        ),
        "808 Sub Kick" to DrumPatch(
            voice = DrumVoice.KICK, pitchHz = 45f, decayMs = 450f, sweep = 0.82f,
            noise = 0.01f, toneHz = 1200f, drive = 0.10f, attackMs = 0.8f, pitchDecayMs = 35f
        ),
        "Punchy Club Kick" to DrumPatch(
            voice = DrumVoice.KICK, pitchHz = 62f, decayMs = 160f, sweep = 0.85f,
            noise = 0.05f, toneHz = 3200f, drive = 0.35f, attackMs = 0.5f, pitchDecayMs = 18f
        ),
        "Classic 808 Snare" to DrumPatch(
            voice = DrumVoice.SNARE, pitchHz = 175f, decayMs = 150f, sweep = 0.20f,
            noise = 0.75f, toneHz = 9500f, drive = 0.15f, attackMs = 0.8f, noiseDecayMs = 120f
        ),
        "Tight Pop Snare" to DrumPatch(
            voice = DrumVoice.SNARE, pitchHz = 220f, decayMs = 110f, sweep = 0.35f,
            noise = 0.60f, toneHz = 7500f, drive = 0.22f, attackMs = 0.5f, noiseDecayMs = 85f
        ),
        "Vintage Crack Snare" to DrumPatch(
            voice = DrumVoice.SNARE, pitchHz = 190f, decayMs = 180f, sweep = 0.15f,
            noise = 0.85f, toneHz = 11000f, drive = 0.30f, attackMs = 0.6f, noiseDecayMs = 150f
        ),
        "Studio Handclap" to DrumPatch(
            voice = DrumVoice.CLAP, pitchHz = 320f, decayMs = 120f, sweep = 0f,
            noise = 0.95f, toneHz = 6500f, drive = 0.10f
        ),
        "Bright Room Clap" to DrumPatch(
            voice = DrumVoice.CLAP, pitchHz = 380f, decayMs = 190f, sweep = 0f,
            noise = 0.90f, toneHz = 8500f, drive = 0.20f, noiseDecayMs = 180f
        ),
        "Tight Closed Hat" to DrumPatch(
            voice = DrumVoice.CLOSED_HAT, pitchHz = 380f, decayMs = 28f, sweep = 0f,
            noise = 0.30f, toneHz = 14500f, drive = 0.10f
        ),
        "Sizzle Open Hat" to DrumPatch(
            voice = DrumVoice.OPEN_HAT, pitchHz = 360f, decayMs = 320f, sweep = 0f,
            noise = 0.50f, toneHz = 15500f, drive = 0.15f
        ),
        "Deep Floor Tom" to DrumPatch(
            voice = DrumVoice.TOM, pitchHz = 75f, decayMs = 320f, sweep = 0.45f,
            noise = 0.02f, toneHz = 2200f, drive = 0.15f, pitchDecayMs = 35f
        ),
        "Punchy Rack Tom" to DrumPatch(
            voice = DrumVoice.TOM, pitchHz = 160f, decayMs = 170f, sweep = 0.35f,
            noise = 0.04f, toneHz = 4500f, drive = 0.10f, pitchDecayMs = 20f
        ),
        "Roland 808 Cowbell" to DrumPatch(
            voice = DrumVoice.COWBELL, pitchHz = 540f, decayMs = 110f, sweep = 0.05f,
            noise = 0.02f, toneHz = 11000f, drive = 0.30f, bellRatio = 1.48f, bellDamping = 0f
        ),
        "Damped Wood Bell" to DrumPatch(
            voice = DrumVoice.COWBELL, pitchHz = 680f, decayMs = 65f, sweep = 0.02f,
            noise = 0.01f, toneHz = 8000f, drive = 0.15f, bellRatio = 1.54f, bellDamping = 0.65f
        ),
        "TR-808 Rimshot" to DrumPatch(
            voice = DrumVoice.RIMSHOT, pitchHz = 380f, decayMs = 70f, sweep = 0.15f,
            noise = 0.20f, toneHz = 4800f, drive = 0.15f, attackMs = 0.3f
        ),
        "Studio Sidestick" to DrumPatch(
            voice = DrumVoice.RIMSHOT, pitchHz = 440f, decayMs = 55f, sweep = 0.25f,
            noise = 0.15f, toneHz = 6200f, drive = 0.20f, attackMs = 0.2f
        ),
        "Latin Shaker" to DrumPatch(
            voice = DrumVoice.SHAKER, pitchHz = 8500f, decayMs = 95f, sweep = 0f,
            noise = 0.95f, toneHz = 13500f, drive = 0.05f, attackMs = 14f
        ),
        "Trap Shaker Roll" to DrumPatch(
            voice = DrumVoice.SHAKER, pitchHz = 9500f, decayMs = 60f, sweep = 0f,
            noise = 0.98f, toneHz = 15000f, drive = 0.10f, attackMs = 8f
        ),
        "Analog Crash Cymbal" to DrumPatch(
            voice = DrumVoice.CYMBAL, pitchHz = 4200f, decayMs = 580f, sweep = 0.02f,
            noise = 0.65f, toneHz = 14500f, drive = 0.15f, attackMs = 0.5f
        ),
        "Ride Bell Cymbal" to DrumPatch(
            voice = DrumVoice.CYMBAL, pitchHz = 5200f, decayMs = 420f, sweep = 0.01f,
            noise = 0.45f, toneHz = 12000f, drive = 0.20f, attackMs = 0.4f
        ),
        "Tuned Woodblock Perc" to DrumPatch(
            voice = DrumVoice.PERC, pitchHz = 480f, decayMs = 130f, sweep = 0.55f,
            noise = 0.04f, toneHz = 3600f, drive = 0.22f, attackMs = 0.3f
        ),
        "Agogo High Perc" to DrumPatch(
            voice = DrumVoice.PERC, pitchHz = 750f, decayMs = 160f, sweep = 0.35f,
            noise = 0.03f, toneHz = 4800f, drive = 0.18f, attackMs = 0.4f
        ),
        "Stadium Handclap" to DrumPatch(
            voice = DrumVoice.CLAP, pitchHz = 340f, decayMs = 220f, sweep = 0f,
            noise = 0.95f, toneHz = 7500f, drive = 0.25f, clapSpreadMs = 22f, noiseDecayMs = 210f
        ),
        "Afro Conga Slap" to DrumPatch(
            voice = DrumVoice.PERC, pitchHz = 240f, decayMs = 280f, sweep = 0.40f,
            noise = 0.08f, toneHz = 4200f, drive = 0.15f, percMode = PercMode.CONGA
        ),
        "Double Agogo Bell" to DrumPatch(
            voice = DrumVoice.PERC, pitchHz = 620f, decayMs = 180f, sweep = 0.25f,
            noise = 0.02f, toneHz = 6500f, drive = 0.20f, percMode = PercMode.AGOGO
        ),
        "Modern Click Kick" to DrumPatch(
            voice = DrumVoice.KICK, pitchHz = 55f, decayMs = 250f, sweep = 0.80f,
            noise = 0.02f, toneHz = 2500f, drive = 0.25f, clickType = Sub808Click.TOP_KICK, clickLevel = 0.75f
        )
    )

    val SUB_808_PRESETS: Map<String, Sub808Patch> = linkedMapOf(
        "Classic Deep 808" to Sub808Patch(
            rootNote = 36, attackMs = 4f, decayMs = 900f, sustainLevel = 0.65f, releaseMs = 150f,
            punchSemi = 12f, punchDecayMs = 25f, drive = 0.15f, toneHz = 2800f, subOsc = 0f, secondHarmonic = 0.15f,
            subProtect = true
        ),
        "Gritty Tube 808" to Sub808Patch(
            rootNote = 36, attackMs = 2f, decayMs = 800f, sustainLevel = 0.70f, releaseMs = 120f,
            punchSemi = 14f, punchDecayMs = 22f, drive = 0.55f, toneHz = 1900f, subOsc = 0f, secondHarmonic = 0.35f,
            driveCharacter = DriveCharacter.TUBE_ASYMMETRIC, subProtect = true
        ),
        "Hard Kick-Punch 808" to Sub808Patch(
            rootNote = 36, attackMs = 0.8f, decayMs = 1100f, sustainLevel = 0.75f, releaseMs = 180f,
            punchSemi = 24f, punchDecayMs = 16f, drive = 0.28f, toneHz = 3500f, subOsc = 0.10f, secondHarmonic = 0.20f,
            clickType = Sub808Click.TOP_KICK, clickLevel = 0.5f, subProtect = true
        ),
        "Sub-Octave Rumble" to Sub808Patch(
            rootNote = 36, attackMs = 6f, decayMs = 1300f, sustainLevel = 0.80f, releaseMs = 220f,
            punchSemi = 7f, punchDecayMs = 35f, drive = 0.20f, toneHz = 1500f, subOsc = 0.75f, secondHarmonic = 0.10f,
            subProtect = true
        ),
        "Pluck 808 Bass" to Sub808Patch(
            rootNote = 36, attackMs = 1f, decayMs = 260f, sustainLevel = 0.05f, releaseMs = 80f,
            punchSemi = 10f, punchDecayMs = 18f, drive = 0.35f, toneHz = 3200f, subOsc = 0f, secondHarmonic = 0.25f,
            clickType = Sub808Click.WOOD_THUD, clickLevel = 0.4f, subProtect = true
        ),
        "Warm Vintage Sub" to Sub808Patch(
            rootNote = 36, attackMs = 14f, decayMs = 1000f, sustainLevel = 0.70f, releaseMs = 200f,
            punchSemi = 5f, punchDecayMs = 40f, drive = 0.12f, toneHz = 550f, subOsc = 0.20f, secondHarmonic = 0.08f,
            vintageMode = VintageMode.VINTAGE_12BIT, subProtect = true
        ),
        "Aggressive Drill 808" to Sub808Patch(
            rootNote = 36, attackMs = 1.5f, decayMs = 750f, sustainLevel = 0.85f, releaseMs = 100f,
            punchSemi = 16f, punchDecayMs = 20f, drive = 0.70f, toneHz = 4800f, subOsc = 0f, secondHarmonic = 0.45f,
            driveCharacter = DriveCharacter.WAVEFOLD, glideCurve = GlideCurve.S_CURVE, glideMs = 85f, subProtect = true
        ),
        "UK Drill Wavefold 808" to Sub808Patch(
            rootNote = 36, attackMs = 1.2f, decayMs = 850f, sustainLevel = 0.80f, releaseMs = 110f,
            punchSemi = 18f, punchDecayMs = 18f, drive = 0.65f, toneHz = 5200f, subOsc = 0f, secondHarmonic = 0.30f,
            thirdHarmonic = 0.25f, driveCharacter = DriveCharacter.WAVEFOLD, glideCurve = GlideCurve.S_CURVE,
            glideMs = 95f, clickType = Sub808Click.ANALOG_TICK, clickLevel = 0.6f, subProtect = true
        ),
        "Clean Punch Sub" to Sub808Patch(
            rootNote = 36, attackMs = 1.0f, decayMs = 950f, sustainLevel = 0.70f, releaseMs = 160f,
            punchSemi = 14f, punchDecayMs = 22f, drive = 0.25f, toneHz = 2600f, subOsc = 0.15f, secondHarmonic = 0.10f,
            clickType = Sub808Click.TOP_KICK, clickLevel = 0.7f, transientPunch = 0.35f, subProtect = true
        ),
        "Detroit Reese 808" to Sub808Patch(
            rootNote = 36, attackMs = 8f, decayMs = 1200f, sustainLevel = 0.85f, releaseMs = 200f,
            punchSemi = 4f, punchDecayMs = 30f, drive = 0.45f, toneHz = 3600f, subOsc = 0.25f, secondHarmonic = 0.35f,
            thirdHarmonic = 0.40f, driveCharacter = DriveCharacter.TUBE_ASYMMETRIC, subProtect = true
        ),
        "Thugga Sliding 808" to Sub808Patch(
            rootNote = 36, attackMs = 2f, decayMs = 1050f, sustainLevel = 0.75f, releaseMs = 150f,
            punchSemi = 12f, punchDecayMs = 25f, drive = 0.30f, toneHz = 3200f, subOsc = 0f, secondHarmonic = 0.25f,
            glideMs = 120f, glideCurve = GlideCurve.EXPONENTIAL, subProtect = true
        ),
        "Ambient Swell Sub" to Sub808Patch(
            rootNote = 36, attackMs = 160f, decayMs = 2200f, sustainLevel = 0.90f, releaseMs = 350f,
            punchSemi = 0f, punchDecayMs = 10f, drive = 0.18f, toneHz = 1200f, subOsc = 0.30f, secondHarmonic = 0.12f,
            subProtect = true
        ),
        "Laser Scoop 808" to Sub808Patch(
            rootNote = 36, attackMs = 2f, decayMs = 950f, sustainLevel = 0.70f, releaseMs = 150f,
            punchSemi = -12f, punchDecayMs = 35f, drive = 0.35f, toneHz = 3200f, subProtect = true
        ),
        "Instant Peak Punch 808" to Sub808Patch(
            rootNote = 36, attackMs = 0.5f, decayMs = 900f, sustainLevel = 0.65f, releaseMs = 140f,
            punchSemi = 14f, punchDecayMs = 20f, drive = 0.22f, phaseStartDeg = 90f, subProtect = true
        ),
        "Detroit Reese Wobble" to Sub808Patch(
            rootNote = 36, attackMs = 6f, decayMs = 1300f, sustainLevel = 0.85f, releaseMs = 200f,
            punchSemi = 4f, punchDecayMs = 30f, drive = 0.40f, toneHz = 3400f, subOsc = 0.20f,
            secondHarmonic = 0.35f, thirdHarmonic = 0.30f, lfoRate = 3.5f, lfoDepth = 0.45f, subProtect = true
        ),
        "Lo-Fi Tape Grit 808" to Sub808Patch(
            rootNote = 36, attackMs = 4f, decayMs = 850f, sustainLevel = 0.60f, releaseMs = 130f,
            punchSemi = 8f, punchDecayMs = 25f, drive = 0.30f, toneHz = 2200f, noiseGrit = 0.40f,
            vintageMode = VintageMode.VINTAGE_12BIT, subProtect = true
        )
    )
}
