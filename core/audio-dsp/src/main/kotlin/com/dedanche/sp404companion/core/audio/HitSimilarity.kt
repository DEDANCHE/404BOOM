package com.dedanche.sp404companion.core.audio

import kotlin.math.abs

private val strikeLengths = floatArrayOf(.80f, 1.24f, .66f)

/** Resolve close pairs in pad order before dispatch. Never change pitch, RNG or choke assignment. */
internal fun KitPad.separateStrike(previous: List<KitPad>): KitPad {
    if (previous.none { similarHit(it) }) return this
    for (length in strikeLengths) {
        val tone = if (length < 1f) 1.12f else .89f
        val candidate = when {
            drumPatch != null -> copy(drumPatch = drumPatch.copy(
                decayMs = drumPatch.decayMs * length, noiseDecayMs = drumPatch.noiseDecayMs * length,
                toneHz = drumPatch.toneHz * tone).validated())
            fmPatch != null -> copy(fmPatch = fmPatch.copy(
                decayMs = fmPatch.decayMs * length, noiseDecayMs = fmPatch.noiseDecayMs * length,
                toneHz = fmPatch.toneHz * tone).validated())
            additivePatch != null -> copy(additivePatch = additivePatch.copy(
                decayMs = additivePatch.decayMs * length, noiseDecayMs = additivePatch.noiseDecayMs * length,
                toneHz = additivePatch.toneHz * tone).validated())
            else -> return this
        }
        if (previous.none { candidate.similarHit(it) }) return candidate
    }
    return this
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
        return a.algorithm == b.algorithm && abs(a.noiseMix - b.noiseMix) < .08f &&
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
        return a.body == b.body &&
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
    sub808Patch?.let { a ->
        val b = other.sub808Patch ?: return false
        val fa = (440.0 * Math.pow(2.0, (a.rootNote + a.tuneCents / 100.0 - 69.0) / 12.0)).toFloat()
        val fb = (440.0 * Math.pow(2.0, (b.rootNote + b.tuneCents / 100.0 - 69.0) / 12.0)).toFloat()
        return a.rootNote == b.rootNote && a.ladderFilter == b.ladderFilter &&
            abs(a.waveShapeMix - b.waveShapeMix) < .08f &&
            close(fa, fb, a.decayMs, b.decayMs, a.toneHz, b.toneHz)
    }
    return false
}
