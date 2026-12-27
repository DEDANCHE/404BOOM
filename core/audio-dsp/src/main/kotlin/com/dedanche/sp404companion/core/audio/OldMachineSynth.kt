package com.dedanche.sp404companion.core.audio

import java.io.InputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-synthesis voice model for an `[OLD]` machine, calibrated offline against the machine's
 * bundled bank by `tools/audio/calibrate_old_synth.py` (which holds the reference renderer this
 * object mirrors).  A model stores no audio: only per-frame partial trajectories (frequency and
 * complex amplitude), one trigger pulse through the band filterbank, and 32 per-frame band gains
 * for independent noise generators.
 */
class OldSynthModel(
    val id: Int,
    val clock: Int,
    val length: Int,
    val seed: Int,
    val partials: List<Partial>,
    val transientOnset: Int,
    val transientGains: DoubleArray,
    val noise: Array<IntArray>
) {
    class Partial(val freq: IntArray, val amp: IntArray, val phase: IntArray)
}

object OldMachineSynth {
    const val BANDS = 32
    private const val BAND_LO_HZ = 30.0
    private const val SILENT_CODE = 255
    private const val CHAIN = 3
    private val butterQ = doubleArrayOf(0.5411961001461970, 1.3065629648763766)
    private val norms = java.util.concurrent.ConcurrentHashMap<Int, DoubleArray>()
    private val sectionsCache = java.util.concurrent.ConcurrentHashMap<Int, Array<List<DoubleArray>>>()

    fun parse(input: InputStream, machine: String): Map<Int, OldSynthModel> {
        val lines = input.bufferedReader().readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        require(lines.firstOrNull() == "OSM1 $machine") { "Not an OSM1 $machine model" }
        val models = LinkedHashMap<Int, OldSynthModel>()
        var i = 1
        fun next(tag: String): List<String> {
            val parts = lines[i++].trim().split(' ')
            require(parts[0] == tag) { "Expected '$tag' at model line $i" }
            return parts.drop(1)
        }
        fun hex(tag: String, frames: Int): IntArray {
            val text = next(tag).single()
            require(text.length == frames * 2) { "Bad '$tag' length at model line $i" }
            return IntArray(frames) { text.substring(it * 2, it * 2 + 2).toInt(16) }
        }
        while (i < lines.size) {
            val (id, clock, length, seed, count) = next("voice").map(String::toLong)
            val frames = framePositions(length.toInt(), clock.toInt()).size
            val partials = List(count.toInt()) {
                val freq = next("f").map(String::toInt).toIntArray()
                require(freq.size == frames) { "Bad 'f' length for voice $id" }
                OldSynthModel.Partial(freq, hex("a", frames), hex("q", frames))
            }
            val t = next("t")
            val gains = t.drop(1).map(String::toDouble).toDoubleArray()
            require(gains.size == BANDS) { "Bad trigger pulse for voice $id" }
            val noise = Array(BANDS) { hex("n", frames) }
            models[id.toInt()] = OldSynthModel(
                id.toInt(), clock.toInt(), length.toInt(), seed.toInt(), partials, t[0].toInt(), gains, noise
            )
        }
        return models
    }

    /** 1 ms hops for 50 ms, 2.5 ms to 120 ms, 5 ms to 300 ms, then 10 ms; last sample always a frame. */
    fun framePositions(length: Int, clock: Int): IntArray {
        val pos = ArrayList<Int>()
        var t = 0L
        while (t < length) {
            pos += t.toInt()
            val ms = t * 1000 / clock
            val hopMs10 = when {
                ms < 50 -> 10
                ms < 120 -> 25
                ms < 300 -> 50
                else -> 100
            }
            t += maxOf(1L, clock.toLong() * hopMs10 / 10000)
        }
        if (pos.last() != length - 1) pos += length - 1
        return pos.toIntArray()
    }

    /** ERB-rate spaced band edges from 30 Hz to 0.49 clock. */
    fun bandEdges(clock: Int): DoubleArray {
        fun erb(f: Double) = 21.4 * log10(1 + 0.00437 * f)
        val lo = erb(BAND_LO_HZ)
        val hi = erb(clock * 0.49)
        return DoubleArray(BANDS + 1) { (10.0.pow((lo + (hi - lo) * it / BANDS) / 21.4) - 1) / 0.00437 }
    }

    /** Fourth-order Butterworth crossovers (power complementary): HP chain of the band's lower edges, then LP. */
    private fun bandSections(band: Int, clock: Int): List<DoubleArray> =
        sectionsCache.computeIfAbsent(clock) { clk ->
            val edges = bandEdges(clk)
            Array(BANDS) { b ->
                val sections = ArrayList<DoubleArray>()
                for (e in maxOf(1, b - CHAIN + 1)..b) {
                    butterQ.forEach { sections += crossover(edges[e], it, clk, high = true) }
                }
                if (b < BANDS - 1) butterQ.forEach { sections += crossover(edges[b + 1], it, clk, high = false) }
                sections
            }
        }[band]

    private fun crossover(fc: Double, q: Double, clock: Int, high: Boolean): DoubleArray {
        val w0 = 2 * PI * fc / clock
        val cw = cos(w0)
        val alpha = sin(w0) / (2 * q)
        val a0 = 1 + alpha
        val g = if (high) (1 + cw) / 2 else (1 - cw) / 2
        val b1 = if (high) -(1 + cw) else 1 - cw
        // b0, b1, b2, a1, a2
        return doubleArrayOf(g / a0, b1 / a0, g / a0, -2 * cw / a0, (1 - alpha) / a0)
    }

    /** In-place transposed direct form II, matching scipy's lfilter. */
    private fun filter(x: DoubleArray, sections: List<DoubleArray>, from: Int = 0) {
        for (c in sections) {
            var z1 = 0.0
            var z2 = 0.0
            for (n in from until x.size) {
                val input = x[n]
                val y = c[0] * input + z1
                z1 = c[1] * input - c[3] * y + z2
                z2 = c[2] * input - c[4] * y
                x[n] = y
            }
        }
    }

    private fun bandNorms(clock: Int): DoubleArray = norms.computeIfAbsent(clock) {
        DoubleArray(BANDS) { band ->
            val imp = DoubleArray(1 shl 15).also { it[0] = 1.0 }
            filter(imp, bandSections(band, clock))
            sqrt(imp.sumOf { it * it })
        }
    }

    private fun codeToAmp(code: Int): Double = if (code >= SILENT_CODE) 0.0 else 10.0.pow(-code / 40.0)

    fun noiseSeed(seed: Int, band: Int): Int = seed * 0x9E3779B1.toInt() + band * 0x85EBCA6B.toInt()

    /** Renders the model at its native clock, before any converter. */
    fun render(model: OldSynthModel, seed: Int = model.seed, checkCancelled: () -> Unit = {}): DoubleArray {
        val length = model.length
        if (length <= 0) return DoubleArray(0)
        val clock = model.clock
        val pos = framePositions(length, clock)
        val out = DoubleArray(length)
        val lastK = pos.size - 1
        for (p in model.partials) {
            checkCancelled()
            val freqs = DoubleArray(pos.size) { p.freq[it] / 10.0 }
            val amps = DoubleArray(pos.size) { codeToAmp(p.amp[it]) }
            val reFrames = DoubleArray(pos.size) { amps[it] * cos(p.phase[it] * (2 * PI / 256)) }
            val imFrames = DoubleArray(pos.size) { amps[it] * sin(p.phase[it] * (2 * PI / 256)) }
            var phi = 0.0
            for (k in 0 until lastK) {
                val a = pos[k]
                val b = pos[k + 1]
                val invSpan = 1.0 / (b - a).toDouble()
                val f0 = freqs[k]
                val df = (freqs[k + 1] - f0) * invSpan
                val r0 = reFrames[k]
                val dr = (reFrames[k + 1] - r0) * invSpan
                val i0 = imFrames[k]
                val di = (imFrames[k + 1] - i0) * invSpan
                for (n in a until b) {
                    val t = (n - a).toDouble()
                    out[n] += (r0 + dr * t) * cos(phi) - (i0 + di * t) * sin(phi)
                    phi += 2 * PI * (f0 + df * t) / clock
                }
            }
            out[length - 1] += reFrames[lastK] * cos(phi) - imFrames[lastK] * sin(phi)
        }
        val norm = bandNorms(clock)
        val band = DoubleArray(length)
        for (b in 0 until BANDS) {
            checkCancelled()
            val sections = bandSections(b, clock)
            val gain = model.transientGains[b]
            if (gain != 0.0 && model.transientOnset < length) {
                band.fill(0.0)
                band[model.transientOnset] = 1.0
                filter(band, sections, model.transientOnset)
                val scale = gain / norm[b]
                for (n in model.transientOnset until length) out[n] += band[n] * scale
            }
            val codes = model.noise[b]
            if (codes.all { it >= SILENT_CODE }) continue
            var s = noiseSeed(seed, b).takeIf { it != 0 } ?: 0x9E3779B9.toInt()
            for (n in 0 until length) {
                s = s xor (s shl 13)
                s = s xor (s ushr 17)
                s = s xor (s shl 5)
                band[n] = ((s.toLong() and 0xFFFFFFFFL) / 2147483648.0 - 1.0) * SQRT3
            }
            filter(band, sections)
            val envFrames = DoubleArray(pos.size) { codeToAmp(codes[it]) }
            val scale = 1.0 / norm[b]
            for (k in 0 until lastK) {
                val a = pos[k]
                val end = pos[k + 1]
                val invSpan = 1.0 / (end - a).toDouble()
                val e0 = envFrames[k]
                val de = (envFrames[k + 1] - e0) * invSpan
                for (n in a until end) {
                    out[n] += band[n] * scale * (e0 + de * (n - a))
                }
            }
            out[length - 1] += band[length - 1] * scale * envFrames[lastK]
        }
        return out
    }

    /** Mixes a user seed into the calibrated model seed; the default seed renders the calibrated noise. */
    fun voiceSeed(model: OldSynthModel, patchSeed: Int, defaultSeed: Int): Int =
        if (patchSeed == defaultSeed) model.seed else model.seed xor (patchSeed * 0x2545F491)

    private val SQRT3 = sqrt(3.0)
}
