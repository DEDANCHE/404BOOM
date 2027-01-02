package com.dedanche.sp404companion.core.audio

import kotlin.math.abs

private val strikeLengths = floatArrayOf(.80f, 1.24f, .66f)
private val shortStrikes = floatArrayOf(.84f, .72f, .90f)

/** Resolve close pairs in pad order before dispatch. Never change pitch, RNG or choke assignment. */
internal fun KitPad.separateStrike(previous: List<KitPad>): KitPad {
    var fewest = previous.count { similarHit(it) }
    if (fewest == 0) return this
    var best = this
    val dry = voice == DrumVoice.KICK || voice == DrumVoice.SNARE || voice == DrumVoice.CLOSED_HAT
    val choices = if (dry) shortStrikes else strikeLengths
    for (i in choices.indices) {
        val length = choices[i]
        val tone = when (i) { 0 -> 1.12f; 1 -> .89f; else -> .78f }
        val candidate = when {
            drumPatch != null -> copy(drumPatch = drumPatch.copy(
                decayMs = drumPatch.decayMs * length, noiseDecayMs = drumPatch.noiseDecayMs * length,
                toneHz = drumPatch.toneHz * tone).validated())
            hybridPatch != null -> copy(hybridPatch = hybridPatch.copy(
                toneHz = hybridPatch.toneHz * tone,
                attackMix = hybridPatch.attackMix * (2f - tone)).validated())
            fmPatch != null -> copy(fmPatch = fmPatch.copy(
                decayMs = fmPatch.decayMs * length, noiseDecayMs = fmPatch.noiseDecayMs * length,
                toneHz = fmPatch.toneHz * tone).validated())
            additivePatch != null -> copy(additivePatch = additivePatch.copy(
                decayMs = additivePatch.decayMs * length, noiseDecayMs = additivePatch.noiseDecayMs * length,
                toneHz = additivePatch.toneHz * tone).validated())
            malletPatch != null -> copy(malletPatch = malletPatch.copy(
                strikePosition = malletPatch.strikePosition + (tone - 1f) * .6f,
                malletHardness = malletPatch.malletHardness + (1f - tone),
                decayMs = malletPatch.decayMs * (1f + .5f * (length - 1f))).validated())
            sub808Patch != null -> copy(sub808Patch = sub808Patch.copy(
                toneHz = sub808Patch.toneHz * tone,
                punchSemi = sub808Patch.punchSemi * (2f - tone)).validated())
            membranePatch != null -> copy(membranePatch = membranePatch.copy(
                decayMs = membranePatch.decayMs * length,
                cutoffHz = membranePatch.cutoffHz * tone).validated())
            africanPercPatch != null -> copy(africanPercPatch = africanPercPatch.copy(
                decayMs = africanPercPatch.decayMs * length,
                cutoffHz = africanPercPatch.cutoffHz * tone).validated())
            asianPercPatch != null -> copy(asianPercPatch = asianPercPatch.copy(
                decayMs = asianPercPatch.decayMs * length,
                cutoffHz = asianPercPatch.cutoffHz * tone).validated())
            percPatch != null -> copy(percPatch = percPatch.copy(
                decayMs = percPatch.decayMs * length,
                toneHz = percPatch.toneHz * tone).validated())
            skankPatch != null -> copy(skankPatch = skankPatch.copy(
                decayMs = skankPatch.decayMs * length,
                toneHz = skankPatch.toneHz * tone,
                strumMs = skankPatch.strumMs * (2f - tone)).validated())
            sfxPatch != null -> copy(sfxPatch = sfxPatch.copy(
                decayMs = sfxPatch.decayMs * length,
                toneHz = sfxPatch.toneHz * tone,
                lfoRateHz = sfxPatch.lfoRateHz * tone).validated())
            arcadePatch != null -> copy(arcadePatch = arcadePatch.copy(
                decayMs = arcadePatch.decayMs * length,
                toneHz = arcadePatch.toneHz * tone,
                arpRateHz = arcadePatch.arpRateHz * tone).validated())
            glitchPatch != null -> copy(glitchPatch = glitchPatch.copy(
                decayMs = glitchPatch.decayMs * length,
                toneHz = glitchPatch.toneHz * tone,
                rateHz = glitchPatch.rateHz * tone).validated())
            else -> return this
        }
        val overlaps = previous.count { candidate.similarHit(it) }
        if (overlaps == 0) return candidate
        if (overlaps < fewest) {
            best = candidate
            fewest = overlaps
        }
    }
    return best
}

/** Compare recipes before rendering. Keep deliberate ghost/lead and open/closed pairs distinct. */
internal fun KitPad.similarHit(other: KitPad): Boolean {
    if (voice != other.voice || articulation != other.articulation) return false
    fun near(a: Float, b: Float, tolerance: Float) = abs(a - b) <= maxOf(a, b) * tolerance
    fun close(hz: Float, hz2: Float, ms: Float, ms2: Float, tone: Float, tone2: Float) =
        near(hz, hz2, .035f) && near(ms, ms2, .09f) && near(tone, tone2, .08f)
    vintageDrumPatch?.let { return it.presetId == other.vintageDrumPatch?.presetId }
    hybridPatch?.let { a ->
        val b = other.hybridPatch ?: return false
        return a.stroke == b.stroke && a.noiseMode == b.noiseMode && a.bodyMode == b.bodyMode &&
            abs(a.attackMix - b.attackMix) < .09f && abs(a.noiseMix - b.noiseMix) < .09f &&
            close(a.baseHz, b.baseHz, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    drumPatch?.let { a ->
        val b = other.drumPatch ?: return false
        return a.rhythmModel == b.rhythmModel && abs(a.noise - b.noise) < .08f &&
            close(a.pitchHz, b.pitchHz, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    fmPatch?.let { a ->
        val b = other.fmPatch ?: return false
        return a.ghost == b.ghost && a.algorithm == b.algorithm && abs(a.noiseMix - b.noiseMix) < .08f &&
            close(a.carrierHz, b.carrierHz, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    additivePatch?.let { a ->
        val b = other.additivePatch ?: return false
        return a.partialCount == b.partialCount && abs(a.noiseMix - b.noiseMix) < .08f &&
            close(a.fundamentalHz, b.fundamentalHz, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    chipPatch?.let { a ->
        val b = other.chipPatch ?: return false
        return a.waveform == b.waveform && a.bitDepth == b.bitDepth &&
            a.dmgApu == b.dmgApu && a.megaDrivePsg == b.megaDrivePsg &&
            a.sid6581 == b.sid6581 && a.sid8580 == b.sid8580 &&
            a.ay38910 == b.ay38910 && a.huc6280 == b.huc6280 &&
            a.saa1099 == b.saa1099 && a.amigaPaula == b.amigaPaula &&
            a.pokeyProgramVersion == b.pokeyProgramVersion && a.pokeyXor == b.pokeyXor &&
            a.nesProgramVersion == b.nesProgramVersion &&
            a.nesExpansionProfile == b.nesExpansionProfile &&
            abs(a.noiseMix - b.noiseMix) < .08f &&
            close(a.baseHz, b.baseHz, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    modalPatch?.let { a ->
        val b = other.modalPatch ?: return false
        return a.geometry == b.geometry && a.exciter == b.exciter &&
            close(a.fundamentalHz, b.fundamentalHz, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    membranePatch?.let { a ->
        val b = other.membranePatch ?: return false
        return a.role == b.role && abs(a.shellResonance - b.shellResonance) < .08f &&
            close(a.fundamentalHz, b.fundamentalHz, a.decayMs, b.decayMs, a.cutoffHz, b.cutoffHz)
    }
    percPatch?.let { a ->
        val b = other.percPatch ?: return false
        return a.body == b.body && a.articulation == b.articulation &&
            close(a.carrierHz, b.carrierHz, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    africanPercPatch?.let { a ->
        val b = other.africanPercPatch ?: return false
        return a.voiceType == b.voiceType &&
            close(a.fundamentalHz, b.fundamentalHz, a.decayMs, b.decayMs, a.cutoffHz, b.cutoffHz)
    }
    asianPercPatch?.let { a ->
        val b = other.asianPercPatch ?: return false
        return a.voiceType == b.voiceType &&
            close(a.fundamentalHz, b.fundamentalHz, a.decayMs, b.decayMs, a.cutoffHz, b.cutoffHz)
    }
    malletPatch?.let { a ->
        val b = other.malletPatch ?: return false
        return a.instrument == b.instrument && a.articulation == b.articulation &&
            near(a.fundamentalHz, b.fundamentalHz, .025f) && near(a.decayMs, b.decayMs, .09f) &&
            abs(a.malletHardness - b.malletHardness) < .09f && abs(a.strikePosition - b.strikePosition) < .05f
    }
    sub808Patch?.let { a ->
        val b = other.sub808Patch ?: return false
        if (a.rootNote != b.rootNote || a.glideFromNote != b.glideFromNote || abs(a.glideMs - b.glideMs) > 10f) return false
        val fa = (440.0 * Math.pow(2.0, (a.rootNote + a.tuneCents / 100.0 - 69.0) / 12.0)).toFloat()
        val fb = (440.0 * Math.pow(2.0, (b.rootNote + b.tuneCents / 100.0 - 69.0) / 12.0)).toFloat()
        return a.ladderFilter == b.ladderFilter &&
            abs(a.waveShapeMix - b.waveShapeMix) < .08f &&
            close(fa, fb, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    skankPatch?.let { a ->
        val b = other.skankPatch ?: return false
        return a.style == b.style && a.articulation == b.articulation &&
            a.rootMidi == b.rootMidi && a.voicing == b.voicing &&
            a.inversion == b.inversion && a.upstroke == b.upstroke &&
            near(a.toneHz, b.toneHz, .08f) && near(a.decayMs, b.decayMs, .09f) &&
            abs(a.strumMs - b.strumMs) < 1.5f
    }
    sfxPatch?.let { a ->
        val b = other.sfxPatch ?: return false
        return a.style == b.style &&
            near(a.freqHz, b.freqHz, .08f) && near(a.endFreqHz, b.endFreqHz, .10f) &&
            near(a.decayMs, b.decayMs, .10f) && near(a.lfoRateHz, b.lfoRateHz, .12f)
    }
    arcadePatch?.let { a ->
        val b = other.arcadePatch ?: return false
        return a.style == b.style &&
            near(a.freqHz, b.freqHz, .08f) && near(a.decayMs, b.decayMs, .10f) &&
            near(a.arpRateHz, b.arpRateHz, .12f) && a.bits == b.bits
    }
    glitchPatch?.let { a ->
        val b = other.glitchPatch ?: return false
        return a.style == b.style &&
            near(a.freqHz, b.freqHz, .08f) && near(a.decayMs, b.decayMs, .10f) &&
            near(a.rateHz, b.rateHz, .12f) && a.bits == b.bits
    }
    return false
}
