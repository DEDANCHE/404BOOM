package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlin.random.Random

private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
    (if (isFinite()) this else fallback).coerceIn(min, max)

enum class BreakbeatGenre(val shortLabel: String) {
    ANY("ANY"),
    SOUL_BREAK_70S("70s SOUL"),
    JUNGLE_AMEN("AMEN JUNGLE"),
    YARD_LIVE_RIDDIM("YARD RIDDIM"),
    DUSTY_BOOM_BAP("DUSTY BREAK"),
    JAZZ_BRUSHES("JAZZ BRUSH"),
    GARAGE_LIVE_KIT("UK LIVE");
    val label: String get() = shortLabel
}

enum class BreakbeatRoomTone(val shortLabel: String) {
    STUDIO_TIGHT("TIGHT"),
    SOUL_70S_ROOM("70s ROOM"),
    DUB_CHAMBER("DUB ROOM"),
    CONCRETE_GARAGE("GARAGE")
}

enum class BreakbeatBusMode(val shortLabel: String) {
    SP303_VINYL_SIM("303 VINYL"),
    CASSETTE_CRUSH("CASSETTE"),
    TAPE_COMP_70S("70s TAPE"),
    RAW_ROOM("RAW ROOM")
}

enum class BreakbeatCymbalProfile { BELL, BOW, EDGE }
enum class BreakbeatTomProfile { FLOOR, RACK, TIMBALE }
enum class BreakbeatRimProfile { RIMSHOT, CROSS_STICK }

data class BreakbeatPatch(
    val voice: DrumVoice = DrumVoice.KICK,
    val roomTone: BreakbeatRoomTone = BreakbeatRoomTone.SOUL_70S_ROOM,
    val busMode: BreakbeatBusMode = BreakbeatBusMode.SP303_VINYL_SIM,
    val carrierHz: Float = 58f,
    val decayMs: Float = 240f,
    val roomMix: Float = 0.28f,
    val wireSnareMix: Float = 0.55f,
    val busCrush: Float = 0.35f,
    val cutoffHz: Float = 7400f,
    val drive: Float = 0.28f,
    val brushSwish: Float = 0f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.LINEAR_PHASE_FIR,
    val level: Float = 0.88f,
    val seed: Int = 1973,
    val pitchSweepSemi: Float = 12f,
    val pitchDecayMs: Float = 18f,
    val strikePosition: Float = .35f,
    val wireDecayMs: Float = 0f, // Zero follows the body decay.
    val bellDecayMs: Float = 0f, // Zero follows DEC; positive values are an independent override.
    val shakerDensity: Float = .55f,
    val strokeRateHz: Float = 14.5f,
    val shakerDirection: Float = 1f, // Negative values reverse the stroke accent.
    val cymbalProfile: BreakbeatCymbalProfile = BreakbeatCymbalProfile.BOW,
    val tomProfile: BreakbeatTomProfile = BreakbeatTomProfile.RACK,
    val rimProfile: BreakbeatRimProfile = BreakbeatRimProfile.RIMSHOT
) {
    fun validated(): BreakbeatPatch = copy(
        carrierHz = carrierHz.bounded(58f, 34f, 1600f),
        decayMs = decayMs.bounded(240f, 35f, 1400f),
        roomMix = roomMix.bounded(0.28f, 0f, 0.85f),
        wireSnareMix = wireSnareMix.bounded(0.55f, 0f, 1f),
        busCrush = busCrush.bounded(0.35f, 0f, 1f),
        cutoffHz = cutoffHz.bounded(7400f, 450f, 18500f),
        drive = drive.bounded(0.28f, 0f, 1f),
        brushSwish = brushSwish.bounded(0f, 0f, 1f),
        level = level.bounded(0.88f, 0f, 1f),
        seed = if (seed == 0) 1973 else seed,
        pitchSweepSemi = pitchSweepSemi.bounded(12f, -18f, 30f),
        pitchDecayMs = pitchDecayMs.bounded(18f, 2f, 180f),
        strikePosition = strikePosition.bounded(.35f, 0f, 1f),
        wireDecayMs = wireDecayMs.bounded(0f, 0f, 1400f),
        bellDecayMs = bellDecayMs.bounded(0f, 0f, 1400f),
        shakerDensity = shakerDensity.bounded(.55f, 0f, 1f),
        strokeRateHz = strokeRateHz.bounded(14.5f, 2f, 32f),
        shakerDirection = shakerDirection.bounded(1f, -1f, 1f)
    )
}

/**
 * [BRK] Breakbeat / Acoustic Room-Kit & Vinyl-Bus Engine.
 * Models acoustic drum shells (woody kick beater, dual-head snare + snare-wire buzz,
 * distinct metal/contact/brush sources) with per-pad early reflections and an optional colored bus.
 * Offline pads have independent room/compressor state; this is not a shared live kit bus.
 */
object BreakbeatKitSynth {
    private const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI
    private val CYMBAL_RATIOS = doubleArrayOf(1.0, 1.483, 1.932, 2.546, 3.191, 4.112)
    private val CLAP_TIMES = doubleArrayOf(0.0, .011, .022, .034)
    private val CLAP_WEIGHTS = doubleArrayOf(.65, .82, .96, .90)

    private fun cancellationCheck(callback: () -> Unit): () -> Unit = {
        if (Thread.currentThread().isInterrupted) {
            throw java.util.concurrent.CancellationException("Superseded BRK render")
        }
        callback()
        if (Thread.currentThread().isInterrupted) {
            throw java.util.concurrent.CancellationException("Superseded BRK render")
        }
    }

    fun render(patch: BreakbeatPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = cancellationCheck(checkCancelled)
        checked()
        val p = patch.validated()
        if (p.level == 0f) return ShortArray(SAMPLE_RATE / 10)
        val rng = FastAudioRng(p.seed.toLong() xor 0x517CC1B727220A95L)
        val velScale = (velocity.coerceIn(1, 127) / 127.0).pow(.75)
        val strikeEnergy = .55 + .45 * velScale
        val oversample = 2
        val renderRate = SAMPLE_RATE * oversample
        val baseHz = p.carrierHz.toDouble()
        val decaySec = p.decayMs / 1000.0
        val isHat = p.voice == DrumVoice.CLOSED_HAT || p.voice == DrumVoice.OPEN_HAT
        val isMetal = isHat || p.voice == DrumVoice.CYMBAL
        val isShaker = p.voice == DrumVoice.SHAKER
        val brush = p.brushSwish.toDouble()
        val brushing = brush > 0.0 && (p.voice == DrumVoice.SNARE || p.voice == DrumVoice.TOM)
        val body = BreakbeatVoiceModels.body(p, renderRate, velScale, rng)
        val room = if (p.roomMix > 0f) BreakbeatRoom(p.roomTone, renderRate) else null
        val wireTau = if (p.wireDecayMs > 0f) p.wireDecayMs / 1000.0 else (decaySec * (.72 + .38 * brush)).coerceAtLeast(.03)
        val bellTau = if (p.bellDecayMs > 0f) p.bellDecayMs / 1000.0 else (decaySec * .55).coerceAtLeast(.012)
        val metalTau = decaySec * (if (p.voice == DrumVoice.CLOSED_HAT) .62 else 1.12)
        val sourceTau = when (p.voice) {
            DrumVoice.SNARE -> maxOf(decaySec, wireTau)
            DrumVoice.CLAP -> wireTau
            DrumVoice.CYMBAL -> maxOf(decaySec, bellTau)
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> maxOf(decaySec, metalTau)
            else -> decaySec
        }
        // A peak-relative quiet window normally ends rendering; this ceiling also bounds memory/time.
        val maxSeconds = (sourceTau * 9.5 + (room?.tailSeconds ?: .03) + .05).coerceIn(.18, 14.0)
        val totalOut = (maxSeconds * SAMPLE_RATE).roundToInt()
        val pcm = ShortArray(totalOut)
        val totalRender = totalOut * oversample
        val quietHold = (maxOf(.05, room?.quietHoldSeconds ?: 0.0) * SAMPLE_RATE).roundToInt()
        val minimumOut = (SAMPLE_RATE * .18).roundToInt()
        val fadeSamples = (.16 * renderRate).roundToInt().coerceAtMost(totalRender / 3)
        val attack = DoubleArray(32) { .5 * (1.0 - cos(PI * it / 32.0)) }
        var usedOut = totalOut
        var quietFrames = 0
        var peakAbs = 0

        var ampEnv = 1.0
        val ampStep = exp(-1.0 / (decaySec * renderRate))
        var pitchEnv = 1.0
        val pitchStep = exp(-1.0 / (p.pitchDecayMs * .001 * renderRate))
        val pitchDestination = 2.0.pow(p.pitchSweepSemi / 12.0)
        var wireEnv = 1.0
        val wireStep = exp(-1.0 / (wireTau * renderRate))
        var beaterEnv = 1.0
        val beaterTau = (.003 + .003 * (1.0 - velScale))
        val beaterStep = exp(-1.0 / (beaterTau * renderRate))
        var beaterPhase = 0.0
        val beaterInc = baseHz * 3.0 / renderRate
        var contactEnv = 1.0
        val contactStep = exp(-1.0 / ((if (p.voice == DrumVoice.CLOSED_HAT) .0035 else .009) * renderRate))
        var metalEnv = 1.0
        val metalStep = exp(-1.0 / (metalTau * renderRate))
        var bellEnv = 1.0
        val bellStep = exp(-1.0 / (bellTau * renderRate))
        var bellPhase = 0.0
        val bellInc = (baseHz * 2.546).coerceAtMost(19500.0) / renderRate
        val bellGain = when (p.cymbalProfile) {
            BreakbeatCymbalProfile.BELL -> .42
            BreakbeatCymbalProfile.BOW -> .18
            BreakbeatCymbalProfile.EDGE -> .07
        }
        val metalPhases = if (isHat) DoubleArray(CYMBAL_RATIOS.size) { rng.nextUnitDouble() } else DoubleArray(0)
        val metalIncrements = if (isHat) DoubleArray(CYMBAL_RATIOS.size) { baseHz * .72 * CYMBAL_RATIOS[it] / renderRate } else DoubleArray(0)
        val toneSvf = ResonantSvf(p.cutoffHz.toDouble(), if (isMetal || isShaker) .95 else 1.15, renderRate)
        // Noise instruments map PIT to a resonator, without changing their timing or low-band routing.
        val wireCutoff = when (p.voice) {
            DrumVoice.CLAP -> 3200.0 * (baseHz / 250.0).pow(.60)
            DrumVoice.SHAKER -> 6200.0 * (baseHz / 720.0).pow(.48)
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> 6200.0
            DrumVoice.CYMBAL -> 3400.0
            else -> 3400.0
        }
        val wireSvf = ResonantSvf(wireCutoff.coerceIn(450.0, 16000.0), if (isShaker) 1.65 else 1.15, renderRate)
        val clapOffsets = if (p.voice == DrumVoice.CLAP) IntArray(CLAP_TIMES.size) { i ->
            if (i == 0) 0 else ((CLAP_TIMES[i] + rng.nextDouble(-.0018, .0018)) * renderRate).roundToInt()
        } else IntArray(0)
        val clapGains = if (p.voice == DrumVoice.CLAP) DoubleArray(CLAP_WEIGHTS.size) {
            CLAP_WEIGHTS[it] * rng.nextDouble(.92, 1.08)
        } else DoubleArray(0)
        var clapIndex = 0
        var clapBurstEnv = 0.0
        var clapBodyEnv = 0.0
        val clapBurstStep = exp(-1.0 / (.0065 * renderRate))
        var shakerAccum = 0.0
        var shakerEnv = 0.0
        val shakerStep = exp(-1.0 / (.00055 * renderRate))
        val beadRate = (800.0 + p.shakerDensity * 3200.0) / renderRate
        var strokePhase = 0.0
        val strokeInc = p.strokeRateHz / renderRate
        var brushPhase = 0.0
        val brushInc = (2.2 + 2.0 * p.strikePosition) / renderRate
        val brushAttackSamples = (.022 * renderRate).roundToInt()
        var hpPrev = 0.0
        var noiseLp = 0.0
        val noiseLpAlpha = 1.0 - exp(-TWO_PI * 12500.0 / renderRate)
        val coloredBus = p.busMode != BreakbeatBusMode.RAW_ROOM
        var compEnv = 0.0
        val compAttack = 1.0 - exp(-1.0 / (.003 * renderRate))
        val releaseSec = if (p.busMode == BreakbeatBusMode.SP303_VINYL_SIM) .055 + p.busCrush * .075 else .085
        val compRelease = 1.0 - exp(-1.0 / (releaseSec * renderRate))
        val compStrength = when (p.busMode) {
            BreakbeatBusMode.SP303_VINYL_SIM -> 1.5 + p.busCrush * 4.5
            BreakbeatBusMode.CASSETTE_CRUSH -> 1.2 + p.busCrush * 3.5
            BreakbeatBusMode.TAPE_COMP_70S -> .9 + p.busCrush * 2.8
            BreakbeatBusMode.RAW_ROOM -> 0.0
        }
        val makeup = if (coloredBus) 1.0 + p.busCrush * .48 else 1.0
        val busDcPole = exp(-TWO_PI * 4.0 / renderRate)
        var busDcX = 0.0
        var busDcY = 0.0
        val postChain = PostChainProcessor(
            drive = p.drive.toDouble(), driveCharacter = p.driveCharacter,
            vintageMode = p.vintageMode, filterType = p.filter,
            sampleRate = SAMPLE_RATE, oversample = oversample,
            subProtect = p.voice == DrumVoice.KICK || (p.voice == DrumVoice.TOM && baseHz < 120.0)
        )
        val gainScale = p.level * velScale * .78

        for (outIdx in 0 until totalOut) {
            if ((outIdx and 255) == 0) checked()
            for (os in 0 until oversample) {
                val sampleIdx = outIdx * oversample + os
                val white = rng.nextSignedDouble()
                val rawNoise = white - hpPrev * .85
                hpPrev = white
                noiseLp += noiseLpAlpha * (rawNoise - noiseLp)
                val hpNoise = noiseLp
                val pitchRatio = 1.0 + (pitchDestination - 1.0) * pitchEnv
                val brushAttack = if (brushing) (sampleIdx.toDouble() / brushAttackSamples).coerceAtMost(1.0) else 1.0
                val brushMotion = if (brushing) {
                    brushPhase += brushInc
                    if (brushPhase >= 1.0) brushPhase -= 1.0
                    .6 + .4 * abs(SynthAudioCommon.fastSinNorm(brushPhase))
                } else 1.0
                val dry = when (p.voice) {
                    DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> {
                        var metal = 0.0
                        for (i in metalPhases.indices) {
                            val dt = metalIncrements[i]
                            metalPhases[i] += dt
                            if (metalPhases[i] >= 1.0) metalPhases[i] -= floor(metalPhases[i])
                            val phase = metalPhases[i]
                            var square = if (phase < .5) 1.0 else -1.0
                            square += SynthAudioCommon.polyBlep(phase, dt)
                            square -= SynthAudioCommon.polyBlep(if (phase + .5 >= 1.0) phase - .5 else phase + .5, dt)
                            metal += square
                        }
                        val closed = p.voice == DrumVoice.CLOSED_HAT
                        val ring = wireSvf.processHighPass(metal / metalPhases.size * metalEnv * (if (closed) .48 else .67) + hpNoise * ampEnv * .36)
                        (ring + hpNoise * contactEnv * (if (closed) .27 else .16)) * strikeEnergy
                    }
                    DrumVoice.CYMBAL -> {
                        bellPhase += bellInc
                        if (bellPhase >= 1.0) bellPhase -= floor(bellPhase)
                        val bow = body!!.step()
                        val edge = wireSvf.processHighPass(hpNoise) * ampEnv
                        val edgeMix = when (p.cymbalProfile) {
                            BreakbeatCymbalProfile.BELL -> .10
                            BreakbeatCymbalProfile.BOW -> .24
                            BreakbeatCymbalProfile.EDGE -> .42
                        }
                        bow + edge * edgeMix * strikeEnergy + SynthAudioCommon.fastSinNorm(bellPhase) * bellEnv * bellGain * strikeEnergy
                    }
                    DrumVoice.SHAKER -> {
                        shakerAccum += beadRate * (.55 + .9 * rng.nextUnitDouble())
                        if (shakerAccum >= 1.0) {
                            shakerAccum -= 1.0
                            shakerEnv = (.55 + .65 * rng.nextUnitDouble()) * strikeEnergy
                        }
                        strokePhase += strokeInc
                        if (strokePhase >= 1.0) strokePhase -= 1.0
                        val stroke = .775 + .225 * SynthAudioCommon.fastSinNorm(strokePhase) * p.shakerDirection
                        val grain = wireSvf.processBandPass((hpNoise * .42 + white * shakerEnv * .72) * stroke)
                        shakerEnv *= shakerStep
                        grain * ampEnv * 1.45
                    }
                    DrumVoice.KICK -> {
                        beaterPhase += beaterInc * pitchRatio
                        if (beaterPhase >= 1.0) beaterPhase -= floor(beaterPhase)
                        val beater = (hpNoise * .48 + SynthAudioCommon.fastSinNorm(beaterPhase) * .22) * beaterEnv * strikeEnergy
                        body!!.step(pitchRatio) * .88 + beater * (.35 + .30 * p.strikePosition)
                    }
                    DrumVoice.CLAP -> {
                        if (clapIndex < clapOffsets.size && sampleIdx == clapOffsets[clapIndex]) {
                            clapBurstEnv = clapGains[clapIndex]
                            if (clapIndex >= 2) clapBodyEnv = 1.0
                            clapIndex++
                        }
                        // Shape the burst noise, then support it with a fuller decaying body.
                        val noise = tanh(wireSvf.processBandPass(hpNoise) * 1.8) * .85
                        val envelope = clapBurstEnv * .55 + clapBodyEnv * (.75 + .35 * p.wireSnareMix)
                        clapBurstEnv *= clapBurstStep
                        clapBodyEnv *= wireStep
                        noise * envelope * strikeEnergy
                    }
                    DrumVoice.SNARE -> {
                        val shell = body!!.step(pitchRatio)
                        val noise = wireSvf.processBandPass(hpNoise * (1.0 - brush * .45) + white * brush * .45)
                        val contact = (1.0 - brush) + brush * brushAttack * brushMotion
                        val wires = noise * wireEnv * p.wireSnareMix * (1.0 + .28 * abs(shell)) * contact * strikeEnergy
                        shell * .64 * (1.0 - brush * .42) + wires * 1.10 + hpNoise * beaterEnv * .18 * (1.0 - brush * .85) * strikeEnergy
                    }
                    DrumVoice.TOM -> {
                        val shell = body!!.step(pitchRatio)
                        val brushNoise = if (brush > 0.0) wireSvf.processBandPass(white) * ampEnv * brush * brushAttack * brushMotion * .28 else 0.0
                        shell + hpNoise * beaterEnv * .18 * (1.0 - brush * .8) * strikeEnergy + brushNoise * strikeEnergy
                    }
                    DrumVoice.RIMSHOT -> {
                        val snap = wireSvf.processBandPass(hpNoise) * beaterEnv * strikeEnergy
                        body!!.step(pitchRatio) * .82 + snap * (if (p.rimProfile == BreakbeatRimProfile.CROSS_STICK) .18 else .55)
                    }
                    DrumVoice.COWBELL -> body!!.step(pitchRatio) * .82 + hpNoise * beaterEnv * .09 * strikeEnergy
                    DrumVoice.PERC -> body!!.step(pitchRatio) * .90 + hpNoise * beaterEnv * .12 * strikeEnergy
                }
                val busRaw = toneSvf.process(dry + (room?.process(dry) ?: 0.0) * p.roomMix)
                if (coloredBus) {
                    val magnitude = abs(busRaw)
                    compEnv += (if (magnitude > compEnv) compAttack else compRelease) * (magnitude - compEnv)
                }
                val compGain = if (coloredBus) 1.0 / (1.0 + compEnv * compStrength) else 1.0
                val busSignal = when (p.busMode) {
                    BreakbeatBusMode.SP303_VINYL_SIM -> tanh(busRaw * compGain * makeup * (1.25 + p.busCrush * 1.4))
                    BreakbeatBusMode.CASSETTE_CRUSH -> tanh((busRaw + .12 * busRaw * busRaw) * compGain * makeup * (1.35 + p.busCrush * 1.8)) * .94
                    BreakbeatBusMode.TAPE_COMP_70S -> tanh(busRaw * compGain * makeup * (1.15 + p.busCrush * 1.1))
                    BreakbeatBusMode.RAW_ROOM -> busRaw
                }
                val dc = busSignal - busDcX + busDcPole * busDcY
                busDcX = busSignal
                busDcY = dc
                val startGain = if (sampleIdx < attack.size) attack[sampleIdx] else 1.0
                val remaining = totalRender - 1 - sampleIdx
                val endGain = if (remaining < fadeSamples) .5 * (1.0 - cos(PI * remaining / fadeSamples)) else 1.0
                if (postChain.step(sampleIdx, dc, gainScale * startGain * endGain)) {
                    pcm[outIdx] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
                ampEnv *= ampStep
                pitchEnv *= pitchStep
                wireEnv *= wireStep
                beaterEnv *= beaterStep
                contactEnv *= contactStep
                metalEnv *= metalStep
                bellEnv *= bellStep
            }
            val magnitude = abs(pcm[outIdx].toInt())
            peakAbs = maxOf(peakAbs, magnitude)
            quietFrames = if (magnitude <= maxOf(2.0, peakAbs * .0002511886)) quietFrames + 1 else 0
            if (outIdx >= minimumOut && quietFrames >= quietHold) {
                usedOut = outIdx + 1
                break
            }
        }
        checked()
        val rendered = if (usedOut < pcm.size) pcm.copyOf(usedOut) else pcm
        rendered[0] = 0
        rendered[rendered.lastIndex] = 0
        val trimmed = SynthAudioCommon.trimRenderedTail(rendered)
        checked()
        return trimmed
    }

    fun resolveGenre(genre: BreakbeatGenre, random: Random): BreakbeatGenre =
        if (genre == BreakbeatGenre.ANY) {
            BreakbeatGenre.entries.filter { it != BreakbeatGenre.ANY }.random(random)
        } else genre

    fun generateRandomBreakbeatKit(
        genre: BreakbeatGenre = BreakbeatGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = cancellationCheck(checkCancelled)
        checked()
        val targetGenre = resolveGenre(genre, random)
        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        // Fold whole octaves, never clamp the frequency of a requested note.
        val musicalRoot = rootNote.coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
        val kickHz = Sub808Synth.noteToHz(MusicalScale.subKickMidiNote(musicalRoot)).toFloat()
        val roomTone = when (targetGenre) {
            BreakbeatGenre.YARD_LIVE_RIDDIM -> BreakbeatRoomTone.DUB_CHAMBER
            BreakbeatGenre.GARAGE_LIVE_KIT, BreakbeatGenre.JUNGLE_AMEN -> BreakbeatRoomTone.CONCRETE_GARAGE
            BreakbeatGenre.JAZZ_BRUSHES -> BreakbeatRoomTone.STUDIO_TIGHT
            else -> BreakbeatRoomTone.SOUL_70S_ROOM
        }
        val busMode = when (targetGenre) {
            BreakbeatGenre.DUSTY_BOOM_BAP -> BreakbeatBusMode.SP303_VINYL_SIM
            BreakbeatGenre.JAZZ_BRUSHES, BreakbeatGenre.SOUL_BREAK_70S -> BreakbeatBusMode.TAPE_COMP_70S
            BreakbeatGenre.GARAGE_LIVE_KIT -> BreakbeatBusMode.CASSETTE_CRUSH
            else -> BreakbeatBusMode.SP303_VINYL_SIM
        }
        val vintage = VintageMode.CLEAN_16BIT

        fun vary(base: Float, pct: Float): Float =
            base * (1f + (random.nextFloat() * 2f - 1f) * pct)

        fun makeBrk(
            voice: DrumVoice,
            hz: Float,
            decayMs: Float,
            roomMix: Float = 0.28f,
            wireMix: Float = 0.58f,
            cutoffHz: Float = 7400f
        ) = BreakbeatPatch(
            voice = voice,
            roomTone = roomTone,
            busMode = busMode,
            carrierHz = if (voice == DrumVoice.KICK || voice == DrumVoice.TOM) {
                (hz * 2.0.pow(random.nextDouble(-4.0, 4.0) / 1200.0)).toFloat()
            } else vary(hz, .06f),
            decayMs = vary(decayMs, 0.16f),
            roomMix = vary(roomMix * if (targetGenre == BreakbeatGenre.YARD_LIVE_RIDDIM) 1.35f else 1.0f, 0.16f).coerceAtMost(0.85f),
            wireSnareMix = vary(wireMix, 0.15f),
            busCrush = random.nextDouble(0.24, 0.62).toFloat(),
            cutoffHz = vary(cutoffHz, 0.14f),
            drive = if (targetGenre == BreakbeatGenre.JAZZ_BRUSHES) random.nextDouble(0.12, 0.24).toFloat() else random.nextDouble(0.20, 0.42).toFloat(),
            vintageMode = vintage,
            seed = nextSeed(),
            pitchSweepSemi = when (voice) {
                DrumVoice.KICK -> 20.4f
                DrumVoice.SNARE -> 8.6f
                DrumVoice.TOM -> 7.6f
                DrumVoice.RIMSHOT -> 3f
                DrumVoice.PERC -> 4f
                else -> 0f
            },
            pitchDecayMs = if (voice == DrumVoice.KICK) 8.5f else 24f,
            strikePosition = random.nextDouble(.22, .64).toFloat(),
            shakerDensity = if (voice == DrumVoice.SHAKER) random.nextDouble(.35, .8).toFloat() else .55f,
            strokeRateHz = if (voice == DrumVoice.SHAKER) random.nextDouble(8.0, 17.0).toFloat() else 14.5f,
            shakerDirection = if (voice == DrumVoice.SHAKER && random.nextBoolean()) -1f else 1f
        ).validated()

        val snareHz = when (targetGenre) {
            BreakbeatGenre.JUNGLE_AMEN -> 222f
            BreakbeatGenre.GARAGE_LIVE_KIT -> 205f
            BreakbeatGenre.JAZZ_BRUSHES -> 172f
            else -> 185f
        }
        val snareWire = when (targetGenre) {
            BreakbeatGenre.JAZZ_BRUSHES -> 0.92f
            BreakbeatGenre.JUNGLE_AMEN -> 0.78f
            else -> 0.68f
        }
        val decayScale = when (targetGenre) {
            BreakbeatGenre.JUNGLE_AMEN -> 0.78f
            BreakbeatGenre.YARD_LIVE_RIDDIM -> 1.18f
            BreakbeatGenre.JAZZ_BRUSHES -> 1.12f
            else -> 1.0f
        }
        val pads = mutableListOf<KitPad>()
        val k1 = makeBrk(DrumVoice.KICK, kickHz, 230f * decayScale, 0.24f, 0f, 3800f)
        val k2 = makeBrk(DrumVoice.KICK, kickHz, 155f * decayScale, .18f, 0f, 2900f).copy(level = .64f, strikePosition = .55f)
        val s1 = makeBrk(DrumVoice.SNARE, snareHz, 210f * decayScale, 0.34f, snareWire, 8200f)
        val s2 = makeBrk(DrumVoice.RIMSHOT, 235f, 130f * decayScale, .26f, .38f, 9400f).copy(level = .70f, rimProfile = BreakbeatRimProfile.CROSS_STICK)
        pads.add(KitPad(0, "Room Kick", ShortArray(0), breakbeatPatch = k1))
        pads.add(KitPad(1, "Ghost Kick", ShortArray(0), breakbeatPatch = k2))
        pads.add(KitPad(2, "Break Snare", ShortArray(0), breakbeatPatch = s1))
        pads.add(KitPad(3, "Ghost/Rim", ShortArray(0), breakbeatPatch = s2))

        val ch = makeBrk(DrumVoice.CLOSED_HAT, 520f, 65f, 0.22f, 0f, 11800f)
        val ph = makeBrk(DrumVoice.CLOSED_HAT, 540f, 115f, 0.26f, 0f, 10800f)
        val oh = makeBrk(DrumVoice.OPEN_HAT, 490f, 340f, 0.35f, 0f, 12400f)
        val rd = makeBrk(DrumVoice.CYMBAL, 410f, 520f, .42f, 0f, 10200f).copy(cymbalProfile = BreakbeatCymbalProfile.BELL)
        pads.add(KitPad(4, "Break Hat C", ShortArray(0), muteGroup = ChokeGroups.HATS, breakbeatPatch = ch))
        pads.add(KitPad(5, "Pedal Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, breakbeatPatch = ph))
        pads.add(KitPad(6, "Break Hat O", ShortArray(0), muteGroup = ChokeGroups.HATS, breakbeatPatch = oh))
        pads.add(KitPad(7, "Ride Bell", ShortArray(0), breakbeatPatch = rd))

        var tomRoot = musicalRoot
        while (tomRoot < 40) tomRoot += 12
        while (tomRoot > 51) tomRoot -= 12
        val tomLoHz = Sub808Synth.noteToHz(tomRoot).toFloat()
        val tomMidHz = Sub808Synth.noteToHz(scale.quantizeSemitoneOffset(tomRoot, 5)).toFloat()
        val tomHiHz = Sub808Synth.noteToHz(scale.quantizeSemitoneOffset(tomRoot, 7)).toFloat()

        val extras = when (targetGenre) {
            BreakbeatGenre.JAZZ_BRUSHES -> listOf(
                "Brush Lo Tom" to makeBrk(DrumVoice.TOM, tomLoHz, 260f, .28f, .25f, 4400f).copy(tomProfile = BreakbeatTomProfile.FLOOR, brushSwish = .65f),
                "Brush Hi Tom" to makeBrk(DrumVoice.TOM, tomHiHz, 210f, .25f, .25f, 5200f).copy(brushSwish = .55f),
                "Brush Swish" to makeBrk(DrumVoice.SNARE, 185f, 340f, 0.18f, 0.92f, 8200f).copy(brushSwish = 0.88f),
                "Cabasa Brush" to makeBrk(DrumVoice.SHAKER, 720f, 130f, 0.14f, 0f, 12400f),
                "Sizzle Ride" to makeBrk(DrumVoice.CYMBAL, 410f, 840f, 0.36f, 0f, 11800f).copy(cymbalProfile = BreakbeatCymbalProfile.EDGE),
                "Ghost Brush" to makeBrk(DrumVoice.SNARE, 192f, 135f, 0.24f, 0.65f, 5400f).copy(brushSwish = .65f, level = .68f),
                "Club Clap" to makeBrk(DrumVoice.CLAP, 250f, 185f, 0.34f, 0.65f, 7400f),
                "Tape Brush" to makeBrk(DrumVoice.TOM, tomMidHz, 250f, 0.36f, 0.45f, 5600f).copy(busCrush = .42f, brushSwish = .75f)
            )
            BreakbeatGenre.YARD_LIVE_RIDDIM -> listOf(
                "Dub Lo Tom" to makeBrk(DrumVoice.TOM, tomLoHz, 310f, 0.44f, 0.15f, 3800f).copy(tomProfile = BreakbeatTomProfile.FLOOR),
                "Timbale Tom" to makeBrk(DrumVoice.TOM, tomHiHz, 185f, .32f, .22f, 6800f).copy(tomProfile = BreakbeatTomProfile.TIMBALE),
                "Nyabinghi Rim" to makeBrk(DrumVoice.RIMSHOT, 420f, 145f, 0.48f, 0.15f, 7600f),
                "Yard Shaker" to makeBrk(DrumVoice.SHAKER, 640f, 115f, 0.26f, 0f, 12600f),
                "Splash Crash" to makeBrk(DrumVoice.CYMBAL, 390f, 590f, 0.48f, 0f, 10800f).copy(cymbalProfile = BreakbeatCymbalProfile.EDGE),
                "Spring Snare" to makeBrk(DrumVoice.SNARE, 205f, 280f, 0.56f, 0.85f, 6400f).copy(roomMix = 0.62f),
                "Dub Clap" to makeBrk(DrumVoice.CLAP, 275f, 250f, 0.52f, 0.78f, 7200f).copy(roomMix = 0.58f),
                "Tape Tom" to makeBrk(DrumVoice.TOM, tomMidHz, 270f, 0.48f, 0.35f, 5200f).copy(busCrush = 0.58f)
            )
            BreakbeatGenre.GARAGE_LIVE_KIT -> listOf(
                "2Step Lo Tom" to makeBrk(DrumVoice.TOM, tomLoHz, 230f, 0.28f, 0.10f, 4600f).copy(tomProfile = BreakbeatTomProfile.FLOOR),
                "Skippy Tom" to makeBrk(DrumVoice.TOM, tomHiHz, 175f, 0.26f, 0.12f, 5800f),
                "2Step Rim" to makeBrk(DrumVoice.RIMSHOT, 445f, 110f, 0.22f, 0f, 8800f),
                "Garage Shaker" to makeBrk(DrumVoice.SHAKER, 740f, 88f, 0.18f, 0f, 13400f),
                "Crisp Crash" to makeBrk(DrumVoice.CYMBAL, 385f, 540f, 0.32f, 0f, 12200f).copy(cymbalProfile = BreakbeatCymbalProfile.EDGE),
                "Tight Snare" to makeBrk(DrumVoice.SNARE, 212f, 170f, 0.42f, 0.84f, 7600f),
                "Garage Clap" to makeBrk(DrumVoice.CLAP, 285f, 175f, 0.35f, 0.70f, 8400f),
                "Shuffle Fill" to makeBrk(DrumVoice.TOM, tomMidHz, 220f, 0.38f, 0.30f, 6400f)
            )
            else -> listOf(
                "Floor Tom" to makeBrk(DrumVoice.TOM, tomLoHz, 280f, 0.36f, 0.12f, 4200f).copy(tomProfile = BreakbeatTomProfile.FLOOR),
                "Mid Tom" to makeBrk(DrumVoice.TOM, tomMidHz, 230f, 0.34f, 0.12f, 4800f),
                "Rack Tom" to makeBrk(DrumVoice.TOM, tomHiHz, 195f, 0.32f, 0.12f, 5400f),
                "Break Shaker" to makeBrk(DrumVoice.SHAKER, 680f, 105f, 0.20f, 0f, 12800f),
                "Amen Crash" to makeBrk(DrumVoice.CYMBAL, 365f, 680f, 0.48f, 0f, 11200f).copy(cymbalProfile = BreakbeatCymbalProfile.EDGE),
                "Crushed Snare" to makeBrk(DrumVoice.SNARE, 198f, 250f, 0.52f, 0.82f, 6800f).copy(busCrush = 0.72f),
                "Room Clap" to makeBrk(DrumVoice.CLAP, 265f, 220f, 0.48f, 0.72f, 7800f),
                "Vinyl Fill" to makeBrk(DrumVoice.TOM, tomMidHz, 290f, 0.55f, 0.42f, 6200f).copy(busCrush = 0.65f)
            )
        }
        extras.forEachIndexed { idx, (label, patch) ->
            pads.add(KitPad(8 + idx, label, ShortArray(0), breakbeatPatch = patch))
        }
        // Finish every seeded patch before dispatching render work to another thread.
        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            if (pad.padIndex !in activePadIndices) pad
            else pad.copy(pcm = render(pad.breakbeatPatch!!, checkCancelled = checked))
        }
        val activeCount = pads.count { it.padIndex in activePadIndices }
        val rendered = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(pads, renderPad) else pads.mapIndexed(renderPad)
        checked()
        return rendered
    }
}
