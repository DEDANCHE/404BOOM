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
    val vintageMode: VintageMode = VintageMode.VINTAGE_12BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.LINEAR_PHASE_FIR,
    val level: Float = 0.88f,
    val seed: Int = 1973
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
        seed = if (seed == 0) 1973 else seed
    )
}

/**
 * [BRK] Breakbeat / Acoustic Room-Kit & Vinyl-Bus Engine.
 * Models acoustic drum shells (woody kick beater, dual-head snare + snare-wire buzz,
 * 6-osc metallic cymbals/brushes) summed into a shared 4-tap early-reflections room
 * tank and SP-303/404 Vinyl-Sim bus compressor + tape saturation stage.
 */
object BreakbeatKitSynth {
    private const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI
    private val CYMBAL_RATIOS = doubleArrayOf(1.0, 1.483, 1.932, 2.546, 3.191, 4.112)

    fun render(patch: BreakbeatPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val p = patch.validated()
        val rng = FastAudioRng(p.seed.toLong() xor 0x517CC1B727220A95L)
        val velScale = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)

        val oversample = 2
        val renderRate = SAMPLE_RATE * oversample
        val decaySec = p.decayMs / 1000.0
        val roomTail = p.roomMix * 0.24
        val totalSec = (decaySec * 5.6 + roomTail + 0.06).coerceIn(0.10, 2.8)
        val totalOut = (totalSec * SAMPLE_RATE).roundToInt().coerceAtLeast(256)
        val pcm = ShortArray(totalOut)

        val isHatOrCymbal = p.voice in setOf(DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.CYMBAL)
        val isShaker = p.voice == DrumVoice.SHAKER
        val baseHz = p.carrierHz.toDouble()
        var phaseA = 0.0
        var phaseB = 0.15
        val metalPhases = DoubleArray(CYMBAL_RATIOS.size) { rng.nextUnitDouble() }

        val ampStep = exp(-1.0 / (decaySec * renderRate))
        var ampEnv = 1.0
        val pitchStep = exp(-1.0 / ((if (p.voice == DrumVoice.KICK) 0.0085 else 0.024) * renderRate))
        var pitchEnv = 1.0
        val wireStep = exp(-1.0 / ((decaySec * 0.72).coerceAtLeast(0.03) * renderRate))
        var wireEnv = 1.0
        val beaterStep = exp(-1.0 / (0.0045 * renderRate))
        var beaterEnv = 1.0
        var shakerBeadAccum = 0.0
        var shakerBeadEnv = 0.0
        val shakerBeadStep = exp(-1.0 / (0.00055 * renderRate))

        val toneSvf = ResonantSvf(p.cutoffHz.toDouble(), if (isHatOrCymbal || isShaker) 0.95 else 1.15, renderRate)
        val wireSvfCutoff = when {
            p.voice == DrumVoice.CYMBAL -> 3400.0
            isHatOrCymbal || isShaker -> 6200.0
            else -> 3400.0
        }
        val wireSvf = ResonantSvf(wireSvfCutoff, if (isShaker) 1.65 else 1.35, renderRate)
        val clapBurstOffsets = intArrayOf(
            0,
            (0.011 * renderRate).roundToInt(),
            (0.022 * renderRate).roundToInt(),
            (0.034 * renderRate).roundToInt()
        )
        var clapBurstEnv = 0.0
        val clapBurstStep = exp(-1.0 / (0.0055 * renderRate))

        // Shared 4-tap early-reflections acoustic room tank
        val roomScale = when (p.roomTone) {
            BreakbeatRoomTone.STUDIO_TIGHT -> 0.55
            BreakbeatRoomTone.SOUL_70S_ROOM -> 1.0
            BreakbeatRoomTone.DUB_CHAMBER -> 1.45
            BreakbeatRoomTone.CONCRETE_GARAGE -> 1.85
        }
        val tapLens = intArrayOf(
            (0.0095 * roomScale * renderRate).roundToInt().coerceAtLeast(32),
            (0.0173 * roomScale * renderRate).roundToInt().coerceAtLeast(48),
            (0.0261 * roomScale * renderRate).roundToInt().coerceAtLeast(64),
            (0.0358 * roomScale * renderRate).roundToInt().coerceAtLeast(96)
        )
        val roomBuf = DoubleArray(tapLens.max() + 8)
        var roomWrite = 0
        var roomLp = 0.0
        val roomLpAlpha = 1.0 - exp(-TWO_PI * (if (p.roomTone == BreakbeatRoomTone.CONCRETE_GARAGE) 5200.0 else 3100.0) / renderRate)
        var roomDcPrev = 0.0
        var roomHpState = 0.0
        val roomHpAlpha = exp(-TWO_PI * 55.0 / renderRate)
        var roomApX1 = 0.0
        var roomApY1 = 0.0
        val busDcPole = exp(-TWO_PI * 4.0 / renderRate)
        var busDcX1 = 0.0
        var busDcY1 = 0.0
        var brushPhase = 0.0
        val brushAttackSamples = (0.022 * renderRate).roundToInt().coerceAtLeast(16)

        // SP-303/404 Vinyl-Sim bus compressor envelope follower
        var compEnv = 0.0
        val compAttack = 1.0 - exp(-1.0 / (0.003 * renderRate))
        val releaseSec = if (p.busMode == BreakbeatBusMode.SP303_VINYL_SIM) (0.055 + p.busCrush * 0.075) else 0.085
        val compRelease = 1.0 - exp(-1.0 / (releaseSec * renderRate))
        var hpPrev = 0.0
        var hpNoiseLp = 0.0
        val hpNoiseLpAlpha = 1.0 - exp(-TWO_PI * 12500.0 / renderRate)

        val postChain = PostChainProcessor(
            drive = p.drive.toDouble(),
            driveCharacter = p.driveCharacter,
            vintageMode = p.vintageMode,
            filterType = p.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = p.voice == DrumVoice.KICK || baseHz < 120.0
        )

        val totalRender = totalOut * oversample
        val fadeSamples = (totalRender * 0.16).roundToInt().coerceIn((0.025 * renderRate).roundToInt(), (0.160 * renderRate).roundToInt())
        val gainScale = p.level * velScale * 0.78

        for (outIdx in 0 until totalOut) {
            if ((outIdx and 255) == 0) checkCancelled()
            for (os in 0 until oversample) {
                val sampleIdx = outIdx * oversample + os
                val white = rng.nextSignedDouble()
                val rawHpNoise = white - hpPrev * 0.85
                hpPrev = white
                hpNoiseLp += hpNoiseLpAlpha * (rawHpNoise - hpNoiseLp)
                val hpNoise = hpNoiseLp

                val dry = when {
                    isHatOrCymbal -> {
                        var metal = 0.0
                        for (i in CYMBAL_RATIOS.indices) {
                            val dt = (baseHz * 0.72 * CYMBAL_RATIOS[i]) / renderRate
                            metalPhases[i] += dt
                            if (metalPhases[i] >= 1.0) metalPhases[i] -= floor(metalPhases[i])
                            val ph = metalPhases[i]
                            var sq = if (ph < 0.5) 1.0 else -1.0
                            sq += SynthAudioCommon.polyBlep(ph, dt)
                            sq -= SynthAudioCommon.polyBlep((ph + 0.5).let { if (it >= 1.0) it - 1.0 else it }, dt)
                            metal += sq
                        }
                        val sizzle = wireSvf.processHighPass((metal / CYMBAL_RATIOS.size) * 0.58 + hpNoise * 0.42)
                        val rideBell = if (p.voice == DrumVoice.CYMBAL) {
                            val bFreq = (baseHz * 2.546).coerceIn(400.0, 6500.0)
                            brushPhase = (brushPhase + bFreq / renderRate) % 1.0
                            SynthAudioCommon.fastSinNorm(brushPhase) * 0.24 * exp(-sampleIdx.toDouble() / (0.14 * renderRate))
                        } else 0.0
                        sizzle * ampEnv + rideBell
                    }
                    isShaker -> {
                        shakerBeadAccum += (1550.0 + rng.nextUnitDouble() * 1450.0) / renderRate
                        if (shakerBeadAccum >= 1.0) {
                            shakerBeadAccum -= 1.0
                            shakerBeadEnv = 0.55 + rng.nextUnitDouble() * 0.65
                        }
                        val jingle = SynthAudioCommon.fastSinNorm((sampleIdx * (14.5 / renderRate)).let { it - floor(it) })
                        val grain = wireSvf.processBandPass((hpNoise * 0.55 + white * shakerBeadEnv * 0.55) * (0.65 + 0.35 * abs(jingle)))
                        shakerBeadEnv *= shakerBeadStep
                        grain * ampEnv * 1.45
                    }
                    p.voice == DrumVoice.KICK -> {
                        val f = baseHz * (1.0 + 2.25 * pitchEnv)
                        phaseA += f / renderRate
                        if (phaseA >= 1.0) phaseA -= floor(phaseA)
                        val body = SynthAudioCommon.fastSinNorm(phaseA) * ampEnv
                        val beater = (hpNoise * 0.45 + SynthAudioCommon.fastSinNorm((phaseA * 3.0).let { it - floor(it) }) * 0.32) * beaterEnv
                        body * 0.88 + beater * 0.58
                    }
                    p.voice == DrumVoice.CLAP -> {
                        if (sampleIdx in clapBurstOffsets) clapBurstEnv = 1.0
                        val bpNoise = wireSvf.processBandPass(hpNoise)
                        val burst = bpNoise * clapBurstEnv * 1.05
                        val tailGate = if (sampleIdx >= clapBurstOffsets[2]) 1.0 else 0.22
                        val bodyTail = bpNoise * wireEnv * p.wireSnareMix * 0.58 * tailGate
                        clapBurstEnv *= clapBurstStep
                        burst + bodyTail
                    }
                    p.voice == DrumVoice.RIMSHOT -> {
                        val f1 = baseHz * (1.45 + 0.4 * pitchEnv)
                        val f2 = f1 * 2.18
                        phaseA += f1 / renderRate
                        phaseB += f2 / renderRate
                        if (phaseA >= 1.0) phaseA -= floor(phaseA)
                        if (phaseB >= 1.0) phaseB -= floor(phaseB)
                        val wood = (SynthAudioCommon.fastSinNorm(phaseA) * 0.6 + SynthAudioCommon.fastSinNorm(phaseB) * 0.4) * ampEnv
                        val snap = wireSvf.processBandPass(hpNoise) * beaterEnv * 0.75
                        wood * 0.82 + snap
                    }
                    p.voice == DrumVoice.SNARE -> {
                        val f1 = baseHz * (1.0 + 0.65 * pitchEnv)
                        val f2 = f1 * 1.52
                        phaseA += f1 / renderRate
                        phaseB += f2 / renderRate
                        if (phaseA >= 1.0) phaseA -= floor(phaseA)
                        if (phaseB >= 1.0) phaseB -= floor(phaseB)
                        val shell = (SynthAudioCommon.fastSinNorm(phaseA) * 0.65 + SynthAudioCommon.fastSinNorm(phaseB) * 0.35) * ampEnv
                        val brushAtk = if (p.brushSwish > 0.05f && sampleIdx < brushAttackSamples) {
                            val r = sampleIdx.toDouble() / brushAttackSamples
                            (1.0 - p.brushSwish) + p.brushSwish * r
                        } else 1.0
                        val wires = wireSvf.processBandPass(hpNoise) * wireEnv * p.wireSnareMix * (1.0 + 0.35 * abs(shell)) * 1.25 * brushAtk
                        val stickBeater = hpNoise * beaterEnv * 0.32 * (1.0 - p.brushSwish * 0.85)
                        shell * 0.62 * (1.0 - p.brushSwish * 0.45) + wires * 0.88 + stickBeater
                    }
                    else -> {
                        val f = baseHz * (1.0 + 0.55 * pitchEnv)
                        phaseA += f / renderRate
                        phaseB += (f * 1.41) / renderRate
                        if (phaseA >= 1.0) phaseA -= floor(phaseA)
                        if (phaseB >= 1.0) phaseB -= floor(phaseB)
                        (SynthAudioCommon.fastSinNorm(phaseA) * 0.72 + SynthAudioCommon.fastSinNorm(phaseB) * 0.28) * ampEnv + hpNoise * beaterEnv * 0.25
                    }
                }

                // 4-tap early reflections room bus (with allpass diffusion + 55 Hz DC-blocking HPF)
                val roomLen = roomBuf.size
                val tapSum = (0..3).sumOf { t ->
                    val idx = (roomWrite - tapLens[t] + roomLen) % roomLen
                    roomBuf[idx] * (0.45 - t * 0.08)
                }
                val diffused = -0.45 * tapSum + roomApX1 + 0.45 * roomApY1
                roomApX1 = tapSum
                roomApY1 = diffused
                roomLp += roomLpAlpha * (diffused - roomLp)
                roomHpState = roomHpAlpha * (roomHpState + roomLp - roomDcPrev)
                roomDcPrev = roomLp
                roomBuf[roomWrite] = dry + roomHpState * 0.28
                roomWrite = (roomWrite + 1) % roomLen

                val busRaw = toneSvf.process(dry + roomHpState * p.roomMix)

                // Shared SP-303 Vinyl-Sim / Cassette bus compressor
                val absIn = abs(busRaw)
                compEnv += (if (absIn > compEnv) compAttack else compRelease) * (absIn - compEnv)
                val compGain = when (p.busMode) {
                    BreakbeatBusMode.RAW_ROOM -> 1.0
                    BreakbeatBusMode.SP303_VINYL_SIM -> 1.0 / (1.0 + (compEnv * (1.5 + p.busCrush * 4.5)).coerceAtLeast(0.0))
                    BreakbeatBusMode.CASSETTE_CRUSH -> 1.0 / (1.0 + (compEnv * (1.2 + p.busCrush * 3.5)).coerceAtLeast(0.0))
                    BreakbeatBusMode.TAPE_COMP_70S -> 1.0 / (1.0 + (compEnv * (0.9 + p.busCrush * 2.8)).coerceAtLeast(0.0))
                }
                val makeup = if (p.busMode == BreakbeatBusMode.RAW_ROOM) 1.0 else (1.0 + p.busCrush * 0.48)
                val busDrivenRaw = when (p.busMode) {
                    BreakbeatBusMode.SP303_VINYL_SIM -> tanh(busRaw * compGain * makeup * (1.25 + p.busCrush * 1.4))
                    BreakbeatBusMode.CASSETTE_CRUSH -> {
                        val tapeAsym = busRaw + 0.12 * busRaw * busRaw
                        tanh(tapeAsym * compGain * makeup * (1.35 + p.busCrush * 1.8)) * 0.94
                    }
                    BreakbeatBusMode.TAPE_COMP_70S -> tanh(busRaw * compGain * makeup * (1.15 + p.busCrush * 1.1))
                    BreakbeatBusMode.RAW_ROOM -> busRaw
                }
                // 1-pole DC blocker after asymmetric tape/bus saturation
                val busDriven = busDrivenRaw - busDcX1 + busDcPole * busDcY1
                busDcX1 = busDrivenRaw
                busDcY1 = busDriven

                val attackFade = if (sampleIdx < 20) sampleIdx / 20.0 else 1.0
                val tailRem = totalRender - 1 - sampleIdx
                val endFade = if (tailRem < fadeSamples) 0.5 * (1.0 - cos(PI * tailRem.toDouble() / fadeSamples)) else 1.0
                if (postChain.step(sampleIdx, busDriven, gainScale * attackFade * endFade)) {
                    pcm[outIdx] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }

                ampEnv *= ampStep
                pitchEnv *= pitchStep
                wireEnv *= wireStep
                beaterEnv *= beaterStep
            }
        }

        pcm[0] = 0
        pcm[pcm.lastIndex] = 0
        return SynthAudioCommon.trimRenderedTail(pcm)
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
        val targetGenre = resolveGenre(genre, random)
        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        fun renderPad(idx: Int, patch: BreakbeatPatch): ShortArray {
            checkCancelled()
            if (idx !in activePadIndices) return ShortArray(0)
            return render(patch, checkCancelled = checkCancelled)
        }

        val scaleNotes = Sub808Synth.padNotes(rootNote, scale)
        val kickHz = Sub808Synth.noteToHz(MusicalScale.subKickMidiNote(rootNote)).toFloat().coerceIn(48f, 68f)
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
        val vintage = if (targetGenre in setOf(BreakbeatGenre.DUSTY_BOOM_BAP, BreakbeatGenre.SOUL_BREAK_70S, BreakbeatGenre.YARD_LIVE_RIDDIM)) {
            VintageMode.VINTAGE_12BIT
        } else VintageMode.CLEAN_16BIT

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
            carrierHz = vary(hz, 0.06f),
            decayMs = vary(decayMs, 0.16f),
            roomMix = vary(roomMix * if (targetGenre == BreakbeatGenre.YARD_LIVE_RIDDIM) 1.35f else 1.0f, 0.16f).coerceAtMost(0.85f),
            wireSnareMix = vary(wireMix, 0.15f),
            busCrush = random.nextDouble(0.24, 0.62).toFloat(),
            cutoffHz = vary(cutoffHz, 0.14f),
            drive = if (targetGenre == BreakbeatGenre.JAZZ_BRUSHES) random.nextDouble(0.12, 0.24).toFloat() else random.nextDouble(0.20, 0.42).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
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
        val k2 = makeBrk(DrumVoice.KICK, kickHz * 1.12f, 155f * decayScale, 0.18f, 0f, 2900f)
        val s1 = makeBrk(DrumVoice.SNARE, snareHz, 210f * decayScale, 0.34f, snareWire, 8200f)
        val s2 = makeBrk(DrumVoice.RIMSHOT, 235f, 130f * decayScale, 0.26f, 0.38f, 9400f)
        pads.add(KitPad(0, "Room Kick", renderPad(0, k1), breakbeatPatch = k1))
        pads.add(KitPad(1, "Ghost Kick", renderPad(1, k2), breakbeatPatch = k2))
        pads.add(KitPad(2, "Break Snare", renderPad(2, s1), breakbeatPatch = s1))
        pads.add(KitPad(3, "Ghost/Rim", renderPad(3, s2), breakbeatPatch = s2))

        val ch = makeBrk(DrumVoice.CLOSED_HAT, 520f, 65f, 0.22f, 0f, 11800f)
        val ph = makeBrk(DrumVoice.CLOSED_HAT, 540f, 115f, 0.26f, 0f, 10800f)
        val oh = makeBrk(DrumVoice.OPEN_HAT, 490f, 340f, 0.35f, 0f, 12400f)
        val rd = makeBrk(DrumVoice.CYMBAL, 410f, 520f, 0.42f, 0f, 10200f)
        pads.add(KitPad(4, "Break Hat C", renderPad(4, ch), muteGroup = ChokeGroups.HATS, breakbeatPatch = ch))
        pads.add(KitPad(5, "Pedal Hat", renderPad(5, ph), muteGroup = ChokeGroups.HATS, breakbeatPatch = ph))
        pads.add(KitPad(6, "Break Hat O", renderPad(6, oh), muteGroup = ChokeGroups.HATS, breakbeatPatch = oh))
        pads.add(KitPad(7, "Ride Bell", renderPad(7, rd), breakbeatPatch = rd))

        val tomLoHz = Sub808Synth.noteToHz(scaleNotes.getOrElse(0) { rootNote } + 12).toFloat().coerceIn(72f, 135f)
        val tomMidHz = Sub808Synth.noteToHz(scaleNotes.getOrElse(3) { rootNote + 5 } + 12).toFloat().coerceIn(105f, 185f)
        val tomHiHz = Sub808Synth.noteToHz(scaleNotes.getOrElse(4) { rootNote + 7 } + 12).toFloat().coerceIn(145f, 245f)

        val extras = when (targetGenre) {
            BreakbeatGenre.JAZZ_BRUSHES -> listOf(
                "Brush Lo Tom" to makeBrk(DrumVoice.TOM, tomLoHz, 260f, 0.28f, 0.25f, 4400f),
                "Brush Hi Tom" to makeBrk(DrumVoice.TOM, tomHiHz, 210f, 0.25f, 0.25f, 5200f),
                "Brush Swish" to makeBrk(DrumVoice.SNARE, 185f, 340f, 0.18f, 0.92f, 8200f).copy(brushSwish = 0.88f),
                "Cabasa Brush" to makeBrk(DrumVoice.SHAKER, 720f, 130f, 0.14f, 0f, 12400f),
                "Sizzle Ride" to makeBrk(DrumVoice.CYMBAL, 410f, 840f, 0.36f, 0f, 11800f),
                "Ghost Brush" to makeBrk(DrumVoice.SNARE, 192f, 135f, 0.24f, 0.65f, 5400f).copy(brushSwish = 0.65f),
                "Club Clap" to makeBrk(DrumVoice.CLAP, 250f, 185f, 0.34f, 0.65f, 7400f),
                "Tape Brush" to makeBrk(DrumVoice.TOM, tomMidHz * 1.08f, 250f, 0.36f, 0.45f, 5600f).copy(busCrush = 0.42f)
            )
            BreakbeatGenre.YARD_LIVE_RIDDIM -> listOf(
                "Dub Lo Tom" to makeBrk(DrumVoice.TOM, tomLoHz * 0.92f, 310f, 0.44f, 0.15f, 3800f),
                "Timbale Tom" to makeBrk(DrumVoice.TOM, tomHiHz * 1.18f, 185f, 0.32f, 0.22f, 6800f),
                "Nyabinghi Rim" to makeBrk(DrumVoice.RIMSHOT, 420f, 145f, 0.48f, 0.15f, 7600f),
                "Yard Shaker" to makeBrk(DrumVoice.SHAKER, 640f, 115f, 0.26f, 0f, 12600f),
                "Splash Crash" to makeBrk(DrumVoice.CYMBAL, 390f, 590f, 0.48f, 0f, 10800f),
                "Spring Snare" to makeBrk(DrumVoice.SNARE, 205f, 280f, 0.56f, 0.85f, 6400f).copy(roomMix = 0.62f),
                "Dub Clap" to makeBrk(DrumVoice.CLAP, 275f, 250f, 0.52f, 0.78f, 7200f).copy(roomMix = 0.58f),
                "Tape Tom" to makeBrk(DrumVoice.TOM, tomMidHz, 270f, 0.48f, 0.35f, 5200f).copy(busCrush = 0.58f)
            )
            BreakbeatGenre.GARAGE_LIVE_KIT -> listOf(
                "2Step Lo Tom" to makeBrk(DrumVoice.TOM, tomLoHz, 230f, 0.28f, 0.10f, 4600f),
                "Skippy Tom" to makeBrk(DrumVoice.TOM, tomHiHz, 175f, 0.26f, 0.12f, 5800f),
                "2Step Rim" to makeBrk(DrumVoice.RIMSHOT, 445f, 110f, 0.22f, 0f, 8800f),
                "Garage Shaker" to makeBrk(DrumVoice.SHAKER, 740f, 88f, 0.18f, 0f, 13400f),
                "Crisp Crash" to makeBrk(DrumVoice.CYMBAL, 385f, 540f, 0.32f, 0f, 12200f),
                "Tight Snare" to makeBrk(DrumVoice.SNARE, 212f, 170f, 0.42f, 0.84f, 7600f),
                "Garage Clap" to makeBrk(DrumVoice.CLAP, 285f, 175f, 0.35f, 0.70f, 8400f),
                "Shuffle Fill" to makeBrk(DrumVoice.TOM, tomMidHz * 1.12f, 220f, 0.38f, 0.30f, 6400f)
            )
            else -> listOf(
                "Floor Tom" to makeBrk(DrumVoice.TOM, tomLoHz, 280f, 0.36f, 0.12f, 4200f),
                "Mid Tom" to makeBrk(DrumVoice.TOM, tomMidHz, 230f, 0.34f, 0.12f, 4800f),
                "Rack Tom" to makeBrk(DrumVoice.TOM, tomHiHz, 195f, 0.32f, 0.12f, 5400f),
                "Break Shaker" to makeBrk(DrumVoice.SHAKER, 680f, 105f, 0.20f, 0f, 12800f),
                "Amen Crash" to makeBrk(DrumVoice.CYMBAL, 365f, 680f, 0.48f, 0f, 11200f),
                "Crushed Snare" to makeBrk(DrumVoice.SNARE, 198f, 250f, 0.52f, 0.82f, 6800f).copy(busCrush = 0.72f),
                "Room Clap" to makeBrk(DrumVoice.CLAP, 265f, 220f, 0.48f, 0.72f, 7800f),
                "Vinyl Fill" to makeBrk(DrumVoice.TOM, tomMidHz * 1.15f, 290f, 0.55f, 0.42f, 6200f).copy(busCrush = 0.65f)
            )
        }
        extras.forEachIndexed { idx, (label, patch) ->
            pads.add(KitPad(8 + idx, label, renderPad(8 + idx, patch), breakbeatPatch = patch))
        }
        return pads
    }
}
