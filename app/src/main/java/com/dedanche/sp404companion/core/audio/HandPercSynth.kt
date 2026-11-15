package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
    (if (isFinite()) this else fallback).coerceIn(min, max)

enum class HandPercGenre(val shortLabel: String) {
    ANY("ANY"),
    AFROBEATS_PERC("AFRO PERC"),
    DANCEHALL_NYABINGHI("NYABINGHI"),
    AMAPIANO_SHAKER("AMAPIANO"),
    LATIN_CONGA_SET("LATIN CONGA"),
    TABLA_FUSION("TABLA FUSION"),
    DUB_PERC("DUB PERC");
    val label: String get() = shortLabel
}

enum class HandPercBody(val shortLabel: String) {
    CONGA("CONGA"),
    TALKING_DRUM("TALKING"),
    TABLA("TABLA"),
    DJEMBE("DJEMBE"),
    UDU("UDU"),
    TIMBALE("TIMBALE"),
    SHAKER_GUIRO("SHAKER"),
    BONGO("BONGO")
}

enum class HandPercArticulation(val shortLabel: String) {
    OPEN("OPEN"),
    SLAP("SLAP"),
    MUFFLED("MUFFLED"),
    HEEL_TOE("HEEL-TOE"),
    SQUEEZE_BEND("SQUEEZE"),
    SCRAPE("SCRAPE")
}

data class HandPercPatch(
    val body: HandPercBody = HandPercBody.CONGA,
    val articulation: HandPercArticulation = HandPercArticulation.OPEN,
    val carrierHz: Float = 185f,
    val decayMs: Float = 260f,
    val cavityHz: Float = 115f,
    val cavityMix: Float = 0.42f,
    val squeezeSemi: Float = 3.5f,
    val slapSnap: Float = 0.45f,
    val beadDensity: Float = 0.55f,
    val toneHz: Float = 6800f,
    val resonanceQ: Float = 1.4f,
    val drive: Float = 0.22f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.LINEAR_PHASE_FIR,
    val level: Float = 0.88f,
    val seed: Int = 4041
) {
    fun validated(): HandPercPatch = copy(
        carrierHz = carrierHz.bounded(185f, 45f, 1800f),
        decayMs = decayMs.bounded(260f, 35f, 1400f),
        cavityHz = cavityHz.bounded(115f, 45f, 650f),
        cavityMix = cavityMix.bounded(0.42f, 0f, 1f),
        squeezeSemi = squeezeSemi.bounded(3.5f, -14f, 18f),
        slapSnap = slapSnap.bounded(0.45f, 0f, 1f),
        beadDensity = beadDensity.bounded(0.55f, 0.05f, 1f),
        toneHz = toneHz.bounded(6800f, 650f, 18500f),
        resonanceQ = resonanceQ.bounded(1.4f, 0.6f, 5.5f),
        drive = drive.bounded(0.22f, 0f, 1f),
        level = level.bounded(0.88f, 0.05f, 1f),
        seed = if (seed == 0) 4041 else seed
    )
}

/**
 * [PER] Articulated Afro-Latin & Hand-Percussion Specialist.
 * Combines coupled membrane modes (Bessel / Tabla Syahi overtones), Helmholtz air-cavity
 * resonance, talking-drum/udu pitch squeeze envelopes, and stochastic multi-bead shaker/guiro
 * exciters at 2x oversampling (96 kHz -> 48 kHz).
 */
object HandPercSynth {
    private const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI

    // Circular membrane modes vs Tabla Syahi harmonic-loaded modes
    private val MEMBRANE_RATIOS = doubleArrayOf(1.0, 1.594, 2.136, 2.296, 2.653, 3.156)
    private val TABLA_SYAHI_RATIOS = doubleArrayOf(1.0, 2.0, 2.98, 4.02, 5.14, 6.08)
    private val TIMBALE_RATIOS = doubleArrayOf(1.0, 1.48, 2.04, 2.71, 3.44, 4.22)

    fun render(patch: HandPercPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val p = patch.validated()
        val rng = FastAudioRng(p.seed.toLong() xor 0x6A09E667F3BCC909uL.toLong())
        val velScale = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)

        val oversample = 2
        val renderRate = SAMPLE_RATE * oversample
        val artDecayMult = when (p.articulation) {
            HandPercArticulation.MUFFLED -> 0.42
            HandPercArticulation.SLAP -> 0.62
            HandPercArticulation.HEEL_TOE -> 0.55
            HandPercArticulation.SCRAPE -> 0.85
            else -> 1.0
        }
        val decaySec = (p.decayMs / 1000.0) * artDecayMult
        val totalSec = (decaySec * 3.8 + 0.06).coerceIn(0.08, 2.2)
        val totalOut = (totalSec * SAMPLE_RATE).roundToInt().coerceAtLeast(256)
        val pcm = ShortArray(totalOut)

        val baseHz = p.carrierHz.toDouble()
        val cavHz = p.cavityHz.toDouble()
        val ratios = when (p.body) {
            HandPercBody.TABLA -> TABLA_SYAHI_RATIOS
            HandPercBody.TIMBALE -> TIMBALE_RATIOS
            else -> MEMBRANE_RATIOS
        }
        val modeCount = ratios.size
        val modePhase = DoubleArray(modeCount) { if (it == 0) 0.0 else rng.nextUnitDouble() }
        val modeAmp = DoubleArray(modeCount)
        val modeDecayStep = DoubleArray(modeCount)
        for (m in 0 until modeCount) {
            val slapBoost = if (p.articulation == HandPercArticulation.SLAP && m >= 1) 1.65 else 1.0
            val muffleAtten = if (p.articulation == HandPercArticulation.MUFFLED && m >= 1) 0.35 else 1.0
            val baseW = when (p.body) {
                HandPercBody.SHAKER_GUIRO -> if (m == 0) 0.12 else 0.25 / (m + 1)
                HandPercBody.UDU -> if (m == 0) 0.95 else 0.18 / (m + 1)
                else -> (1.0 / (1.0 + m * 0.72)) * slapBoost * muffleAtten
            }
            modeAmp[m] = baseW
            val modeTau = (decaySec / (1.0 + m * 0.65)).coerceAtLeast(0.004)
            modeDecayStep[m] = exp(-1.0 / (modeTau * renderRate))
        }
        val modeEnv = DoubleArray(modeCount) { 1.0 }

        // Helmholtz air-cavity resonator (conga / djembe / udu bloom)
        val cavityQ = if (p.body == HandPercBody.UDU) 5.8 else 2.4
        val cavityFilter = ResonantSvf(cavHz.coerceIn(45.0, 900.0), cavityQ, renderRate)
        val toneSvf = ResonantSvf(p.toneHz.toDouble(), p.resonanceQ.toDouble(), renderRate)
        val shakerBandSvf = ResonantSvf((baseHz * 2.2).coerceIn(1400.0, 11500.0), 1.85, renderRate)

        val squeezeTau = when (p.body) {
            HandPercBody.TALKING_DRUM -> decaySec * 0.62
            HandPercBody.UDU -> 0.045
            else -> 0.028
        }.coerceAtLeast(0.008)
        val squeezeStep = exp(-1.0 / (squeezeTau * renderRate))
        var squeezeEnv = 1.0
        val slapStep = exp(-1.0 / (0.011 * renderRate))
        var slapEnv = 1.0
        val heelStep = exp(-1.0 / (0.022 * renderRate))
        var heelEnv = if (p.articulation == HandPercArticulation.HEEL_TOE) 1.0 else 0.0
        val toeDelaySamples = (0.021 * renderRate).roundToInt()
        val toeRampSamples = (0.0015 * renderRate).roundToInt().coerceAtLeast(16)
        val toeStep = exp(-1.0 / (0.009 * renderRate))
        var toeEnv = 0.0
        var timbalePingPhase = 0.0

        // Short wooden-room dispersion tap (11ms & 19ms) for natural acoustic body
        val roomTapA = (0.011 * renderRate).roundToInt()
        val roomTapB = (0.019 * renderRate).roundToInt()
        val roomBuf = DoubleArray(roomTapB + 4)
        var roomWrite = 0

        // Multi-bead shaker / guiro ratchet scheduler
        val beadRate = (420.0 + p.beadDensity * 3800.0) / renderRate
        var beadAccum = 0.0
        var beadGrainEnv = 0.0
        var beadGrainSign = 1.0
        val beadGrainStep = exp(-1.0 / (0.0006 * renderRate))
        var scrapePhase = 0.0
        val scrapeInc = (22.0 + p.beadDensity * 65.0) / renderRate
        var hpPrev = 0.0
        val fadeSamples = (0.006 * renderRate).roundToInt().coerceAtLeast(16)
        val totalRender = totalOut * oversample

        val postChain = PostChainProcessor(
            drive = p.drive.toDouble(),
            driveCharacter = p.driveCharacter,
            vintageMode = p.vintageMode,
            filterType = p.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = baseHz < 125.0
        )

        val gainScale = p.level * velScale * 0.92
        val uduDipSign = if (p.body == HandPercBody.UDU) -1.0 else 1.0

        for (outIdx in 0 until totalOut) {
            if ((outIdx and 255) == 0) checkCancelled()
            for (os in 0 until oversample) {
                val sampleIdx = outIdx * oversample + os
                // Talking drum & Udu pitch contour
                val pitchSemi = when (p.body) {
                    HandPercBody.TALKING_DRUM -> {
                        // S-curve tension cord rise then fall
                        val tNorm = sampleIdx.toDouble() / (decaySec * renderRate).coerceAtLeast(1.0)
                        val bell = sin((tNorm * PI).coerceIn(0.0, PI))
                        p.squeezeSemi * (0.45 * squeezeEnv + 0.55 * bell)
                    }
                    HandPercBody.UDU -> uduDipSign * abs(p.squeezeSemi) * 0.85 * squeezeEnv
                    else -> p.squeezeSemi * squeezeEnv
                }
                val pitchMult = 2.0.pow(pitchSemi / 12.0)

                var membraneSum = 0.0
                for (m in 0 until modeCount) {
                    val f = (baseHz * ratios[m] * pitchMult).coerceIn(22.0, 19500.0)
                    modePhase[m] += f / renderRate
                    if (modePhase[m] >= 1.0) modePhase[m] -= floor(modePhase[m])
                    membraneSum += SynthAudioCommon.fastSinNorm(modePhase[m]) * modeAmp[m] * modeEnv[m]
                    modeEnv[m] *= modeDecayStep[m]
                }

                // Helmholtz air-cavity bandpass bloom (adds warm low-mid body on congas, djembe, udu)
                if (p.body == HandPercBody.UDU && (sampleIdx and 15) == 0) {
                    val uduWaterDrop = 1.0 - 0.35 * squeezeEnv + 0.18 * (1.0 - squeezeEnv)
                    cavityFilter.setCutoff((cavHz * uduWaterDrop).coerceIn(45.0, 900.0))
                }
                val cavSig = cavityFilter.processBandPass(membraneSum) * p.cavityMix * 1.45

                // Smoothly ramp delayed toe-tap impulse & membrane re-excitation for HEEL_TOE (no phase-step click)
                if (p.articulation == HandPercArticulation.HEEL_TOE && sampleIdx in toeDelaySamples until (toeDelaySamples + toeRampSamples)) {
                    val inc = 1.0 / toeRampSamples
                    toeEnv = (toeEnv + inc).coerceAtMost(1.0)
                    for (m in 0 until minOf(3, modeCount)) {
                        modeEnv[m] = (modeEnv[m] + (0.45 / (1.0 + m)) * inc).coerceAtMost(1.0)
                    }
                }

                // Hand-slap / palm transient & Shaker/Guiro bead burst
                val white = rng.nextSignedDouble()
                val hpNoise = white - hpPrev * 0.85
                hpPrev = white

                val slapTransient = if (p.body == HandPercBody.SHAKER_GUIRO || p.articulation == HandPercArticulation.SCRAPE) {
                    val jitter = if (p.articulation == HandPercArticulation.SCRAPE) 1.0 else (0.45 + 1.1 * rng.nextUnitDouble())
                    beadAccum += beadRate * jitter
                    if (beadAccum >= 1.0) {
                        beadAccum -= 1.0
                        beadGrainEnv = 0.55 + rng.nextUnitDouble() * 0.65
                        beadGrainSign = if (rng.nextUnitDouble() < 0.5) 1.0 else -1.0
                    }
                    val grain = beadGrainEnv * beadGrainSign * (0.6 + 0.4 * white)
                    beadGrainEnv *= beadGrainStep
                    val ratchet = if (p.articulation == HandPercArticulation.SCRAPE) {
                        val strokePos = (sampleIdx.toDouble() / (decaySec * renderRate).coerceAtLeast(1.0)).coerceIn(0.0, 1.0)
                        val arch = sin(strokePos * PI).coerceAtLeast(0.15)
                        (0.45 + 0.55 * (0.5 + 0.5 * SynthAudioCommon.fastSinNorm(scrapePhase))) * arch
                    } else 1.0
                    scrapePhase += scrapeInc
                    if (scrapePhase >= 1.0) scrapePhase -= floor(scrapePhase)
                    shakerBandSvf.processBandPass((hpNoise * 0.38 + grain * 0.82) * ratchet) * modeEnv[0] * (0.85 + p.slapSnap * 0.75)
                } else {
                    val heelBurst = if (heelEnv > 0.01) hpNoise * heelEnv * 0.42 else 0.0
                    val toeBurst = if (toeEnv > 0.01) shakerBandSvf.processBandPass(hpNoise) * toeEnv * (0.65 + p.slapSnap * 0.5) else 0.0
                    val slapScale = if (p.articulation == HandPercArticulation.MUFFLED) 0.35 else 1.0
                    val timbaleShell = if (p.body == HandPercBody.TIMBALE && (p.articulation == HandPercArticulation.SLAP || p.articulation == HandPercArticulation.MUFFLED)) {
                        timbalePingPhase = (timbalePingPhase + (3150.0 / renderRate)) % 1.0
                        SynthAudioCommon.fastSinNorm(timbalePingPhase) * slapEnv * 0.28
                    } else 0.0
                    (hpNoise * p.slapSnap * slapEnv * 0.85 * slapScale) + heelBurst + toeBurst + timbaleShell
                }

                val bodyDry = if (p.body == HandPercBody.SHAKER_GUIRO) {
                    slapTransient * 1.25 + membraneSum * 0.12
                } else {
                    membraneSum * 0.76 + cavSig * 0.65 + slapTransient * 0.68
                }
                val roomLen = roomBuf.size
                val rTap1 = roomBuf[(roomWrite - roomTapA + roomLen) % roomLen]
                val rTap2 = roomBuf[(roomWrite - roomTapB + roomLen) % roomLen]
                roomBuf[roomWrite] = bodyDry
                roomWrite = (roomWrite + 1) % roomLen
                val raw = bodyDry + (rTap1 * 0.14 + rTap2 * 0.09) * (0.3 + p.cavityMix * 0.7)

                val shaped = toneSvf.process(raw)
                val attackFade = if (sampleIdx < 24) sampleIdx / 24.0 else 1.0
                val tailRem = totalRender - 1 - sampleIdx
                val endFade = if (tailRem < fadeSamples) tailRem.toDouble() / fadeSamples else 1.0
                val saturated = tanh(shaped * 1.1)
                if (postChain.step(sampleIdx, saturated, gainScale * attackFade * endFade)) {
                    pcm[outIdx] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }

                squeezeEnv *= squeezeStep
                slapEnv *= slapStep
                heelEnv *= heelStep
                toeEnv *= toeStep
            }
        }

        pcm[0] = 0
        pcm[pcm.lastIndex] = 0
        return SynthAudioCommon.trimRenderedTail(pcm)
    }

    fun resolveGenre(genre: HandPercGenre, random: Random): HandPercGenre =
        if (genre == HandPercGenre.ANY) {
            HandPercGenre.entries.filter { it != HandPercGenre.ANY }.random(random)
        } else genre

    fun generateRandomPercKit(
        genre: HandPercGenre = HandPercGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val targetGenre = resolveGenre(genre, random)
        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        fun renderPad(idx: Int, patch: HandPercPatch): ShortArray {
            checkCancelled()
            if (idx !in activePadIndices) return ShortArray(0)
            return AudioDecoder.matchHeadroom(render(patch, checkCancelled = checkCancelled), -15f)
        }

        val scaleNotes = Sub808Synth.padNotes(rootNote, scale)
        val rootBassHz = Sub808Synth.noteToHz(MusicalScale.subKickMidiNote(rootNote)).toFloat().coerceIn(55f, 115f)
        val lowCongaHz = Sub808Synth.noteToHz(scaleNotes.getOrElse(0) { rootNote } + 12).toFloat().coerceIn(135f, 220f)
        val midCongaHz = Sub808Synth.noteToHz(scaleNotes.getOrElse(3) { rootNote + 5 } + 12).toFloat().coerceIn(185f, 290f)
        val highCongaHz = Sub808Synth.noteToHz(scaleNotes.getOrElse(4) { rootNote + 7 } + 12).toFloat().coerceIn(245f, 380f)

        val vintage = when (targetGenre) {
            HandPercGenre.DANCEHALL_NYABINGHI, HandPercGenre.DUB_PERC, HandPercGenre.LATIN_CONGA_SET -> VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (targetGenre) {
            HandPercGenre.DUB_PERC, HandPercGenre.DANCEHALL_NYABINGHI -> DriveCharacter.TAPE_WARMTH
            HandPercGenre.AFROBEATS_PERC, HandPercGenre.AMAPIANO_SHAKER -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }

        val decayScale = when (targetGenre) {
            HandPercGenre.DUB_PERC -> 1.32f
            HandPercGenre.DANCEHALL_NYABINGHI -> 1.15f
            HandPercGenre.LATIN_CONGA_SET -> 0.88f
            else -> 1.0f
        }
        val toneScale = when (targetGenre) {
            HandPercGenre.DUB_PERC -> 0.72f
            HandPercGenre.AMAPIANO_SHAKER -> 1.18f
            else -> 1.0f
        }

        fun vary(base: Float, pct: Float): Float =
            base * (1f + (random.nextFloat() * 2f - 1f) * pct)

        fun makePatch(
            body: HandPercBody,
            art: HandPercArticulation,
            hz: Float,
            decayMs: Float,
            cavHz: Float = hz * 0.62f,
            cavMix: Float = 0.42f,
            squeeze: Float = 2.5f,
            slap: Float = 0.42f,
            bead: Float = 0.55f,
            toneHz: Float = 6800f
        ) = HandPercPatch(
            body = body,
            articulation = art,
            carrierHz = vary(hz, 0.07f),
            decayMs = vary(decayMs * decayScale, 0.16f),
            cavityHz = vary(cavHz, 0.10f),
            cavityMix = vary(cavMix, 0.14f),
            squeezeSemi = vary(squeeze, 0.20f),
            slapSnap = vary(slap, 0.16f),
            beadDensity = vary(bead, 0.14f),
            toneHz = vary(toneHz * toneScale, 0.14f).coerceIn(650f, 18500f),
            resonanceQ = vary(1.25f, 0.22f),
            drive = random.nextDouble(0.14, 0.36).toFloat(),
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()

        val pads = mutableListOf<KitPad>()
        // Pad 0: Deep Djembe/Bayan Bass / Udu Sub
        val p0 = when (targetGenre) {
            HandPercGenre.TABLA_FUSION -> makePatch(HandPercBody.TABLA, HandPercArticulation.SQUEEZE_BEND, rootBassHz * 1.15f, 340f, rootBassHz, 0.58f, 4.5f, 0.28f, toneHz = 3200f)
            HandPercGenre.AMAPIANO_SHAKER -> makePatch(HandPercBody.UDU, HandPercArticulation.OPEN, rootBassHz * 1.35f, 290f, rootBassHz, 0.68f, 5.2f, 0.25f, toneHz = 2800f)
            else -> makePatch(HandPercBody.DJEMBE, HandPercArticulation.OPEN, rootBassHz * 1.25f, 310f, rootBassHz, 0.62f, 3.8f, 0.35f, toneHz = 4200f)
        }
        pads.add(KitPad(0, if (targetGenre == HandPercGenre.TABLA_FUSION) "Bayan Bass" else "Djembe Bass", renderPad(0, p0), percPatch = p0))

        // Pad 1: Talking Drum Squeeze / Low Conga Tumba
        val p1 = when (targetGenre) {
            HandPercGenre.AFROBEATS_PERC, HandPercGenre.AMAPIANO_SHAKER -> makePatch(HandPercBody.TALKING_DRUM, HandPercArticulation.SQUEEZE_BEND, lowCongaHz * 0.95f, 320f, 110f, 0.45f, 7.5f, 0.38f)
            else -> makePatch(HandPercBody.CONGA, HandPercArticulation.OPEN, lowCongaHz, 280f, 105f, 0.48f, 2.2f, 0.35f)
        }
        pads.add(KitPad(1, if (p1.body == HandPercBody.TALKING_DRUM) "TalkDrum Low" else "Tumba Open", renderPad(1, p1), percPatch = p1))

        // Pad 2: Snappy Hand Slap / Timbale Rimshot
        val p2 = makePatch(HandPercBody.CONGA, HandPercArticulation.SLAP, midCongaHz * 1.18f, 175f, 145f, 0.30f, 3.0f, 0.88f, toneHz = 9500f)
        pads.add(KitPad(2, "Conga Slap", renderPad(2, p2), percPatch = p2))

        // Pad 3: Tabla Na / High Bongo Pop
        val p3 = if (targetGenre == HandPercGenre.TABLA_FUSION) {
            makePatch(HandPercBody.TABLA, HandPercArticulation.OPEN, highCongaHz * 1.15f, 240f, 180f, 0.28f, 1.4f, 0.52f, toneHz = 8800f)
        } else {
            makePatch(HandPercBody.BONGO, HandPercArticulation.SLAP, highCongaHz * 1.25f, 145f, 165f, 0.26f, 2.8f, 0.72f, toneHz = 9200f)
        }
        pads.add(KitPad(3, if (targetGenre == HandPercGenre.TABLA_FUSION) "Tabla Na" else "Bongo Pop", renderPad(3, p3), percPatch = p3))

        // Pads 4..6: Choke Group 1 Shakers / Shekere / Guiro Scrape
        val shakerDens = if (targetGenre == HandPercGenre.AMAPIANO_SHAKER) 0.92f else 0.76f
        val p4 = makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.MUFFLED, 1400f, 58f, 800f, 0.1f, 0f, 0.45f, shakerDens, 11500f)
        val p5 = makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.OPEN, 1150f, 115f, 650f, 0.15f, 0f, 0.62f, (shakerDens + 0.08f).coerceAtMost(1f), 10200f)
        val p6 = makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.SCRAPE, 980f, 240f, 550f, 0.2f, 0f, 0.75f, 0.45f, 9400f)
        pads.add(KitPad(4, "Shaker Chick", renderPad(4, p4), muteGroup = ChokeGroups.HATS, percPatch = p4))
        pads.add(KitPad(5, "Shekere Hit", renderPad(5, p5), muteGroup = ChokeGroups.HATS, percPatch = p5))
        pads.add(KitPad(6, "Guiro Scrape", renderPad(6, p6), muteGroup = ChokeGroups.HATS, percPatch = p6))

        // Pad 7: Timbale Rim / Cascara
        val p7 = makePatch(HandPercBody.TIMBALE, HandPercArticulation.SLAP, highCongaHz * 1.65f, 210f, 220f, 0.2f, 1.5f, 0.82f, toneHz = 12500f)
        pads.add(KitPad(7, "Timbale Rim", renderPad(7, p7), percPatch = p7))

        // Pads 8..15: Genre-Tailored Articulated Ensemble Variations
        val extras = when (targetGenre) {
            HandPercGenre.TABLA_FUSION -> listOf(
                "Tabla Tun" to makePatch(HandPercBody.TABLA, HandPercArticulation.OPEN, highCongaHz * 0.95f, 280f, 160f, 0.32f, 1.2f, 0.40f, toneHz = 7800f),
                "Tabla Tin" to makePatch(HandPercBody.TABLA, HandPercArticulation.MUFFLED, highCongaHz * 1.12f, 165f, 175f, 0.22f, 0.8f, 0.55f, toneHz = 8400f),
                "Bayan Ge" to makePatch(HandPercBody.TABLA, HandPercArticulation.SQUEEZE_BEND, rootBassHz * 1.38f, 320f, 92f, 0.58f, -5.0f, 0.26f, toneHz = 3600f),
                "Bayan Ka" to makePatch(HandPercBody.TABLA, HandPercArticulation.SLAP, lowCongaHz * 0.88f, 110f, 105f, 0.25f, 0.5f, 0.84f, toneHz = 7200f),
                "Udu Clay Drop" to makePatch(HandPercBody.UDU, HandPercArticulation.OPEN, midCongaHz * 0.88f, 260f, 110f, 0.72f, 6.2f, 0.22f, toneHz = 3400f),
                "Ghungroo" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.OPEN, 1680f, 95f, 700f, 0.14f, 0f, 0.68f, 0.92f, 12800f),
                "Dholak Bass" to makePatch(HandPercBody.DJEMBE, HandPercArticulation.OPEN, rootBassHz * 1.48f, 270f, 108f, 0.52f, 3.2f, 0.34f),
                "Tabla Te" to makePatch(HandPercBody.TABLA, HandPercArticulation.HEEL_TOE, highCongaHz * 1.05f, 155f, 150f, 0.28f, 1.5f, 0.62f)
            )
            HandPercGenre.AMAPIANO_SHAKER -> listOf(
                "Log Perc Lo" to makePatch(HandPercBody.UDU, HandPercArticulation.OPEN, rootBassHz * 1.55f, 235f, 98f, 0.68f, 4.8f, 0.28f, toneHz = 2600f),
                "Log Perc Hi" to makePatch(HandPercBody.UDU, HandPercArticulation.SLAP, midCongaHz * 0.95f, 175f, 128f, 0.56f, 5.4f, 0.52f, toneHz = 3800f),
                "Cabasa Pull" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.SCRAPE, 1320f, 185f, 650f, 0.16f, 0f, 0.74f, 0.94f, 11800f),
                "Shaker Ghost" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.MUFFLED, 1520f, 68f, 760f, 0.12f, 0f, 0.42f, 0.88f, 12200f),
                "TalkDrum Up" to makePatch(HandPercBody.TALKING_DRUM, HandPercArticulation.SQUEEZE_BEND, midCongaHz, 270f, 130f, 0.42f, 9.5f, 0.35f),
                "Conga HeelToe" to makePatch(HandPercBody.CONGA, HandPercArticulation.HEEL_TOE, lowCongaHz * 1.08f, 185f, 120f, 0.42f, 1.8f, 0.48f),
                "Bongo Pop" to makePatch(HandPercBody.BONGO, HandPercArticulation.SLAP, highCongaHz * 1.18f, 145f, 155f, 0.30f, 2.5f, 0.78f),
                "Djembe Slap" to makePatch(HandPercBody.DJEMBE, HandPercArticulation.SLAP, highCongaHz * 1.08f, 165f, 135f, 0.35f, 3.6f, 0.92f, toneHz = 10500f)
            )
            HandPercGenre.DUB_PERC, HandPercGenre.DANCEHALL_NYABINGHI -> listOf(
                "Funde Drum" to makePatch(HandPercBody.DJEMBE, HandPercArticulation.OPEN, lowCongaHz * 0.92f, 340f, 98f, 0.58f, 2.4f, 0.32f, toneHz = 3400f),
                "Repeater Slap" to makePatch(HandPercBody.CONGA, HandPercArticulation.SLAP, highCongaHz * 1.12f, 210f, 148f, 0.34f, 3.2f, 0.88f, toneHz = 7400f),
                "Heel-Toe Conga" to makePatch(HandPercBody.CONGA, HandPercArticulation.HEEL_TOE, lowCongaHz * 1.05f, 215f, 120f, 0.46f, 1.8f, 0.45f),
                "Udu Dub Drop" to makePatch(HandPercBody.UDU, HandPercArticulation.OPEN, midCongaHz * 0.84f, 310f, 102f, 0.78f, 6.8f, 0.20f, toneHz = 2900f),
                "Bongo Muff" to makePatch(HandPercBody.BONGO, HandPercArticulation.MUFFLED, midCongaHz * 1.12f, 155f, 140f, 0.32f, 1.4f, 0.36f),
                "Timbale Dub" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.OPEN, highCongaHz * 1.45f, 265f, 195f, 0.24f, 2.0f, 0.65f, toneHz = 8600f),
                "TalkDrum Dub" to makePatch(HandPercBody.TALKING_DRUM, HandPercArticulation.SQUEEZE_BEND, midCongaHz * 0.94f, 340f, 118f, 0.48f, 8.2f, 0.32f),
                "Djembe Slap" to makePatch(HandPercBody.DJEMBE, HandPercArticulation.SLAP, highCongaHz * 1.08f, 180f, 135f, 0.35f, 3.6f, 0.90f, toneHz = 8200f)
            )
            HandPercGenre.AFROBEATS_PERC -> listOf(
                "Shekere Pull" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.SCRAPE, 1380f, 160f, 680f, 0.16f, 0f, 0.72f, 0.92f, 12400f),
                "Djembe Bass" to makePatch(HandPercBody.DJEMBE, HandPercArticulation.OPEN, rootBassHz * 1.42f, 290f, 96f, 0.56f, 3.0f, 0.32f, toneHz = 3600f),
                "Djembe Tone" to makePatch(HandPercBody.DJEMBE, HandPercArticulation.OPEN, midCongaHz * 1.02f, 220f, 132f, 0.42f, 2.2f, 0.52f),
                "TalkDrum Up" to makePatch(HandPercBody.TALKING_DRUM, HandPercArticulation.SQUEEZE_BEND, midCongaHz, 285f, 128f, 0.44f, 9.8f, 0.36f),
                "Udu Log Bass" to makePatch(HandPercBody.UDU, HandPercArticulation.OPEN, midCongaHz * 0.82f, 250f, 102f, 0.74f, 5.6f, 0.24f, toneHz = 3000f),
                "Conga HeelToe" to makePatch(HandPercBody.CONGA, HandPercArticulation.HEEL_TOE, lowCongaHz * 1.06f, 185f, 122f, 0.44f, 1.8f, 0.46f),
                "Bongo Pop" to makePatch(HandPercBody.BONGO, HandPercArticulation.SLAP, highCongaHz * 1.15f, 145f, 152f, 0.32f, 2.4f, 0.82f),
                "Djembe Slap" to makePatch(HandPercBody.DJEMBE, HandPercArticulation.SLAP, highCongaHz * 1.08f, 165f, 135f, 0.35f, 3.6f, 0.92f, toneHz = 10500f)
            )
            HandPercGenre.LATIN_CONGA_SET -> listOf(
                "Heel-Toe Conga" to makePatch(HandPercBody.CONGA, HandPercArticulation.HEEL_TOE, lowCongaHz * 1.05f, 195f, 120f, 0.46f, 1.8f, 0.45f),
                "Muffled Tumba" to makePatch(HandPercBody.CONGA, HandPercArticulation.MUFFLED, lowCongaHz * 0.90f, 160f, 94f, 0.50f, 1.0f, 0.28f, toneHz = 3400f),
                "Quinto Open" to makePatch(HandPercBody.CONGA, HandPercArticulation.OPEN, highCongaHz, 240f, 155f, 0.40f, 2.8f, 0.50f),
                "Quinto Slap" to makePatch(HandPercBody.CONGA, HandPercArticulation.SLAP, highCongaHz * 1.10f, 165f, 152f, 0.34f, 3.4f, 0.88f, toneHz = 8800f),
                "Guiro Scrape" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.SCRAPE, 1280f, 195f, 640f, 0.14f, 0f, 0.78f, 0.94f, 11800f),
                "Bongo Martillo" to makePatch(HandPercBody.BONGO, HandPercArticulation.HEEL_TOE, midCongaHz * 1.18f, 155f, 150f, 0.32f, 2.0f, 0.54f),
                "Timbale Cascara" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.MUFFLED, highCongaHz * 1.65f, 120f, 210f, 0.18f, 1.2f, 0.74f, toneHz = 9600f),
                "Timbale Open" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.OPEN, highCongaHz * 1.48f, 250f, 190f, 0.26f, 2.2f, 0.68f, toneHz = 9200f)
            )
            else -> listOf(
                "Heel-Toe Conga" to makePatch(HandPercBody.CONGA, HandPercArticulation.HEEL_TOE, lowCongaHz * 1.05f, 190f, 120f, 0.44f, 1.8f, 0.45f),
                "Muffled Tumba" to makePatch(HandPercBody.CONGA, HandPercArticulation.MUFFLED, lowCongaHz * 0.92f, 155f, 95f, 0.48f, 1.0f, 0.30f, toneHz = 3600f),
                "Quinto Open" to makePatch(HandPercBody.CONGA, HandPercArticulation.OPEN, highCongaHz, 235f, 155f, 0.38f, 2.8f, 0.48f),
                "TalkDrum Up" to makePatch(HandPercBody.TALKING_DRUM, HandPercArticulation.SQUEEZE_BEND, midCongaHz, 290f, 130f, 0.42f, 9.5f, 0.35f),
                "Udu Clay Drop" to makePatch(HandPercBody.UDU, HandPercArticulation.OPEN, midCongaHz * 0.88f, 260f, 110f, 0.72f, 6.2f, 0.22f, toneHz = 3400f),
                "Bongo Lo Open" to makePatch(HandPercBody.BONGO, HandPercArticulation.OPEN, midCongaHz * 1.15f, 185f, 150f, 0.32f, 2.2f, 0.45f),
                "Tabla Ge Bend" to makePatch(HandPercBody.TABLA, HandPercArticulation.SQUEEZE_BEND, rootBassHz * 1.45f, 310f, 95f, 0.55f, -4.5f, 0.26f, toneHz = 3800f),
                "Djembe Slap" to makePatch(HandPercBody.DJEMBE, HandPercArticulation.SLAP, highCongaHz * 1.08f, 165f, 135f, 0.35f, 3.6f, 0.92f, toneHz = 10500f)
            )
        }
        extras.forEachIndexed { idx, (label, patch) ->
            pads.add(KitPad(8 + idx, label, renderPad(8 + idx, patch), percPatch = patch))
        }
        return pads
    }
}
