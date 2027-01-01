package com.dedanche.sp404companion.core.audio

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class Sub808Metrics(
    val frames: Int,
    val sampleRate: Int,
    val durationMs: Float,
    val d10Ms: Float,
    val d20Ms: Float,
    val peakMs: Float,
    val rmsDbfs: Float,
    val peak: Float,
    val crestDb: Float,
    val dcOffset: Float,
    val centroidHz: Float,
    val dominantFundamentalHz: Float,
    val lowBandRatio: Float,
    val midBandRatio: Float,
    val highBandRatio: Float,
    val fingerprint: String
) {
    val dc: Float get() = dcOffset
    val spectralCentroidHz: Float get() = centroidHz
    val fundamentalHz: Float get() = dominantFundamentalHz
    val lowRatio: Float get() = lowBandRatio
    val midRatio: Float get() = midBandRatio
    val highRatio: Float get() = highBandRatio
    val signature: String get() = fingerprint
}

data class Sub808Fixture(
    val genre: Sub808Genre,
    val rootNote: Int,
    val seed: Int,
    val patch: Sub808Patch
)

object Sub808Analyzer {
    const val SAMPLE_RATE = 48_000
    const val ANALYSIS_WINDOW_MS = 150
    const val LOW_BAND_MAX_HZ = 120.0
    const val MID_BAND_MAX_HZ = 1_200.0

    val concreteGenres: List<Sub808Genre> = Sub808Genre.entries.filter { it != Sub808Genre.ANY }

    fun fixtureSeed(genre: Sub808Genre): Int {
        require(genre != Sub808Genre.ANY) { "ANY is not a concrete fixture genre." }
        return 8_080_000 + genre.ordinal * 101
    }

    fun calibratedFixture(
        genre: Sub808Genre,
        seed: Int = fixtureSeed(genre),
        rootNote: Int = 36
    ): Sub808Fixture {
        require(genre != Sub808Genre.ANY) { "ANY is not a concrete fixture genre." }
        val patch = Sub808Synth.randomPatch(genre, rootNote, Random(seed)).validated()
        return Sub808Fixture(genre, patch.rootNote, seed, patch)
    }

    fun fixtures(rootNote: Int = 36): List<Sub808Fixture> =
        concreteGenres.map { calibratedFixture(it, rootNote = rootNote) }

    fun rawFixtures(rootNote: Int = 36): List<Sub808Fixture> =
        concreteGenres.map { genre ->
            val seed = fixtureSeed(genre)
            val patch = Sub808Synth.randomPatchUncalibrated(genre, rootNote, Random(seed)).validated()
            Sub808Fixture(genre, patch.rootNote, seed, patch)
        }

    fun renderFixture(fixture: Sub808Fixture): FloatArray =
        SynthesisRenderProfile.at(SynthesisRenderProfile.EXPRESSIVE) {
            OfflineRenderRate.at(SAMPLE_RATE) {
                FloatRenderCapture.capture {
                    Sub808Synth.render(fixture.patch)
                }
            }
        }

    fun fixtureMetrics(fixture: Sub808Fixture): Sub808Metrics =
        analyze(renderFixture(fixture), SAMPLE_RATE)

    fun analyze(
        samples: FloatArray,
        sampleRate: Int = SAMPLE_RATE,
        windowMs: Int = ANALYSIS_WINDOW_MS
    ): Sub808Metrics {
        require(sampleRate > 0) { "sampleRate must be positive." }
        require(windowMs > 0) { "windowMs must be positive." }
        val requestedFrames = sampleRate.toLong() * windowMs / 1_000L
        val windowFrames = minOf(samples.size.toLong(), requestedFrames.coerceAtLeast(1L)).toInt()
        var sum = 0.0
        var sumSquares = 0.0
        var peak = 0.0
        for (index in 0 until windowFrames) {
            val sample = finiteSample(samples[index]).toDouble()
            sum += sample
            sumSquares += sample * sample
            peak = maxOf(peak, abs(sample))
        }
        val divisor = windowFrames.coerceAtLeast(1)
        val dc = (sum / divisor).toFloat()
        val rms = sqrt(sumSquares / divisor)
        val spectrum = spectrum(samples, windowFrames, sampleRate)
        val envelope = envelopeMetrics(samples, sampleRate)
        return Sub808Metrics(
            frames = samples.size,
            sampleRate = sampleRate,
            durationMs = samples.size * 1_000f / sampleRate,
            d10Ms = envelope.d10Ms,
            d20Ms = envelope.d20Ms,
            peakMs = envelope.peakMs,
            rmsDbfs = (if (rms > 1e-12) 20.0 * log10(rms) else -240.0).toFloat(),
            peak = peak.toFloat(),
            crestDb = (if (rms > 1e-12 && peak > 0.0) 20.0 * log10(peak / rms) else 0.0).toFloat(),
            dcOffset = dc,
            centroidHz = spectralCentroid(spectrum, sampleRate),
            dominantFundamentalHz = dominantFrequency(spectrum, sampleRate, 20.0, 180.0),
            lowBandRatio = spectrum.bandRatio(sampleRate, 0.0, LOW_BAND_MAX_HZ),
            midBandRatio = spectrum.bandRatio(sampleRate, LOW_BAND_MAX_HZ, MID_BAND_MAX_HZ),
            highBandRatio = spectrum.bandRatio(sampleRate, MID_BAND_MAX_HZ, sampleRate / 2.0),
            fingerprint = fingerprint(samples)
        )
    }

    fun analyze(
        samples: ShortArray,
        sampleRate: Int = SAMPLE_RATE,
        windowMs: Int = ANALYSIS_WINDOW_MS
    ): Sub808Metrics = analyze(
        FloatArray(samples.size) { samples[it] / 32_768f },
        sampleRate,
        windowMs
    )

    fun dominantFrequency(
        samples: FloatArray,
        sampleRate: Int,
        minHz: Double = 20.0,
        maxHz: Double = 180.0
    ): Float {
        require(sampleRate > 0) { "sampleRate must be positive." }
        val windowFrames = minOf(samples.size, maxOf(1, sampleRate * ANALYSIS_WINDOW_MS / 1_000))
        return dominantFrequency(spectrum(samples, windowFrames, sampleRate), sampleRate, minHz, maxHz)
    }

    fun fingerprint(samples: FloatArray): String {
        var hash = -3750763034362895579L
        hash = hash xor samples.size.toLong()
        hash *= 1099511628211L
        for (sample in samples) {
            val quantized = (finiteSample(sample).coerceIn(-1f, 1f) * 32_767f).roundToInt()
            hash = hash xor (quantized.toInt() and 0xffff).toLong()
            hash *= 1099511628211L
        }
        return hash.toULong().toString(16).padStart(16, '0')
    }

    fun documentationMarkdown(): String {
        val rows = fixtures().map { fixture -> fixture to fixtureMetrics(fixture) }
        return buildString {
            appendLine("<!-- Generated by RenderSub808Metrics. Regenerate instead of editing this file manually. -->")
            appendLine()
            appendLine("# Métriques synthétiques `[808]`")
            appendLine()
            appendLine(
                "Les fixtures sont des patches aléatoires de genre calibré, produits avec une graine fixe, " +
                    "la note MIDI 36 et un rendu 48 kHz. Les mesures RMS, crête, facteur de crête, décalage " +
                    "DC, spectre et bandes utilisent les 150 premières ms; la durée couvre le rendu complet."
            )
            appendLine()
            appendLine(
                "Les bandes cumulent l'énergie spectrale jusqu'à 120 Hz (basse), de 120 à 1 200 Hz " +
                    "(médium), puis de 1 200 Hz à Nyquist (haute). Les ratios sont exprimés en pourcentage " +
                    "de l'énergie 20 Hz–Nyquist."
            )
            appendLine()
            append(markdownTable(rows))
            appendLine()
            appendLine("## Reproduction")
            appendLine()
            appendLine("```sh")
            appendLine("./gradlew :core:audio-dsp:compileKotlin")
            appendLine(
                "KOTLIN_VERSION=\"\$(sed -n 's/^kotlin = \"\\(.*\\)\"/\\1/p' " +
                    "gradle/libs.versions.toml)\""
            )
            appendLine(
                "KOTLIN_STDLIB=\"\$(find \"${'$'}{GRADLE_USER_HOME:-${'$'}HOME/.gradle}\" " +
                    "-name \"kotlin-stdlib-${'$'}KOTLIN_VERSION.jar\" -print -quit)\""
            )
            appendLine(
                "javac -cp \"core/audio-dsp/build/classes/kotlin/main:${'$'}KOTLIN_STDLIB\" " +
                    "tools/audio/RenderSub808Metrics.java"
            )
            appendLine(
                "java -cp \"tools/audio:core/audio-dsp/build/classes/kotlin/main:${'$'}KOTLIN_STDLIB\" " +
                    "RenderSub808Metrics --check docs/sub808-synthetic-metrics.md"
            )
            appendLine("```")
            appendLine()
            appendLine(
                "`Sub808MetricsTest` verrouille les signatures de Trap, Boom-Bap, Electro, Detroit Reese, " +
                    "Acid, Donk, Amapiano, DnB, Techno Rumble et Dub Reggae."
            )
        }
    }

    fun markdownTable(rows: List<Pair<Sub808Fixture, Sub808Metrics>>): String = buildString {
        appendLine("## Tableau de référence")
        appendLine()
        appendLine(
            "| Genre | Graine | Trames | Durée | D10 | D20 | Pic env. | RMS 150 ms | Pic | Crête | DC | Fondamental | Centroïde | Basse | Médium | Haut | Signature |"
        )
        appendLine(
        "| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |"
        )
        for ((fixture, metrics) in rows) {
            appendLine(
                "| ${fixture.genre.label} | ${fixture.seed} | ${metrics.frames} | " +
                    "${format("%.1f", metrics.durationMs)} ms | ${format("%.0f", metrics.d10Ms)} ms | " +
                    "${format("%.0f", metrics.d20Ms)} ms | ${format("%.0f", metrics.peakMs)} ms | " +
                    "${format("%.2f", metrics.rmsDbfs)} dBFS | " +
                    "${format("%.5f", metrics.peak)} | ${format("%.2f", metrics.crestDb)} dB | " +
                    "${format("%+.6f", metrics.dcOffset)} | " +
                    "${format("%.1f", metrics.dominantFundamentalHz)} Hz | " +
                    "${format("%.0f", metrics.centroidHz)} Hz | ${format("%.1f", metrics.lowBandRatio * 100f)} % | " +
                    "${format("%.1f", metrics.midBandRatio * 100f)} % | " +
                    "${format("%.1f", metrics.highBandRatio * 100f)} % | `${metrics.fingerprint}` |"
            )
        }
    }

    private fun finiteSample(sample: Float): Float = sample.takeIf { it.isFinite() } ?: 0f

    private fun format(pattern: String, value: Float): String =
        String.format(Locale.ROOT, pattern, value)

    private data class Spectrum(val power: DoubleArray, val fftSize: Int)
    private data class EnvelopeMetrics(val d10Ms: Float, val d20Ms: Float, val peakMs: Float)

    private fun envelopeMetrics(samples: FloatArray, sampleRate: Int): EnvelopeMetrics {
        if (samples.isEmpty() || sampleRate <= 0) return EnvelopeMetrics(0f, 0f, 0f)
        val hop = (sampleRate / 100).coerceAtLeast(1)
        val blocks = samples.size / hop
        if (blocks == 0) return EnvelopeMetrics(0f, 0f, 0f)
        val rms = DoubleArray(blocks)
        for (block in 0 until blocks) {
            var sum = 0.0
            val start = block * hop
            for (index in start until start + hop) {
                val value = finiteSample(samples[index]).toDouble()
                sum += value * value
            }
            rms[block] = sqrt(sum / hop)
        }
        val peak = rms.maxOrNull() ?: 0.0
        if (peak <= 1e-12) return EnvelopeMetrics(0f, 0f, 0f)
        var peakBlock = 0
        for (block in 1 until rms.size) if (rms[block] > rms[peakBlock]) peakBlock = block
        fun crossing(thresholdDb: Double, sustainedBlocks: Int): Float {
            var run = 0
            for (block in peakBlock until rms.size) {
                val db = 20.0 * log10((rms[block] + 1e-12) / peak)
                if (db < thresholdDb) run++ else run = 0
                if (run >= sustainedBlocks) return (block - sustainedBlocks + 1) * 10f
            }
            return blocks * 10f
        }
        return EnvelopeMetrics(
            d10Ms = crossing(-10.0, 2),
            d20Ms = crossing(-20.0, 4),
            peakMs = peakBlock * 10f
        )
    }

    private fun spectrum(samples: FloatArray, windowFrames: Int, sampleRate: Int): Spectrum {
        if (windowFrames < 2 || samples.size < 2) return Spectrum(DoubleArray(0), 0)
        val fftSize = largestPowerOfTwoAtLeast(windowFrames).coerceAtMost(16_384)
        if (fftSize < 2) return Spectrum(DoubleArray(0), 0)
        val usedFrames = minOf(windowFrames, fftSize)
        val real = DoubleArray(fftSize)
        val imag = DoubleArray(fftSize)
        for (index in 0 until usedFrames) {
            val window = 0.5 - 0.5 * cos(2.0 * PI * index / (usedFrames - 1))
            real[index] = finiteSample(samples[index]).toDouble() * window
        }
        fft(real, imag)
        val power = DoubleArray(fftSize / 2 + 1)
        for (bin in power.indices) {
            power[bin] = real[bin] * real[bin] + imag[bin] * imag[bin]
        }
        require(sampleRate > 0)
        return Spectrum(power, fftSize)
    }

    private fun spectralCentroid(spectrum: Spectrum, sampleRate: Int): Float {
        if (spectrum.fftSize == 0) return 0f
        var weighted = 0.0
        var energy = 0.0
        for (bin in 1 until spectrum.power.size) {
            val frequency = bin.toDouble() * sampleRate / spectrum.fftSize
            if (frequency < 20.0) continue
            weighted += frequency * spectrum.power[bin]
            energy += spectrum.power[bin]
        }
        return if (energy > 1e-24) (weighted / energy).toFloat() else 0f
    }

    private fun dominantFrequency(
        spectrum: Spectrum,
        sampleRate: Int,
        minHz: Double,
        maxHz: Double
    ): Float {
        if (spectrum.fftSize == 0) return 0f
        require(minHz >= 0.0)
        require(maxHz >= minHz)
        val binHz = sampleRate.toDouble() / spectrum.fftSize
        val first = (minHz / binHz).toInt().coerceIn(1, spectrum.power.lastIndex)
        val last = (maxHz / binHz).toInt().coerceIn(first, spectrum.power.lastIndex)
        var bestBin = first
        var bestMagnitude = -1.0
        for (bin in first..last) {
            if (spectrum.power[bin] > bestMagnitude) {
                bestMagnitude = spectrum.power[bin]
                bestBin = bin
            }
        }
        return if (bestMagnitude > 1e-24) (bestBin * binHz).toFloat() else 0f
    }

    private fun Spectrum.bandRatio(sampleRate: Int, minHz: Double, maxHz: Double): Float {
        if (fftSize == 0) return 0f
        val binHz = sampleRate.toDouble() / fftSize
        var band = 0.0
        var total = 0.0
        for (bin in 1 until power.size) {
            val frequency = bin * binHz
            if (frequency < 20.0) continue
            total += power[bin]
            val upperInclusive = maxHz >= sampleRate / 2.0
            if (frequency >= minHz && (frequency < maxHz || upperInclusive && frequency <= maxHz)) {
                band += power[bin]
            }
        }
        return if (total > 1e-24) (band / total).toFloat() else 0f
    }

    private fun fft(real: DoubleArray, imag: DoubleArray) {
        var j = 0
        for (i in 1 until real.size) {
            var bit = real.size shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                real[i] = real[j].also { real[j] = real[i] }
                imag[i] = imag[j].also { imag[j] = imag[i] }
            }
        }
        var length = 2
        while (length <= real.size) {
            val angle = -2.0 * PI / length
            val lengthReal = cos(angle)
            val lengthImag = sin(angle)
            for (start in 0 until real.size step length) {
                var weightReal = 1.0
                var weightImag = 0.0
                val half = length / 2
                for (offset in 0 until half) {
                    val a = start + offset
                    val b = a + half
                    val rotatedReal = real[b] * weightReal - imag[b] * weightImag
                    val rotatedImag = real[b] * weightImag + imag[b] * weightReal
                    real[b] = real[a] - rotatedReal
                    imag[b] = imag[a] - rotatedImag
                    real[a] += rotatedReal
                    imag[a] += rotatedImag
                    val nextReal = weightReal * lengthReal - weightImag * lengthImag
                    weightImag = weightReal * lengthImag + weightImag * lengthReal
                    weightReal = nextReal
                }
            }
            length = length shl 1
        }
    }

    private fun largestPowerOfTwoAtLeast(value: Int): Int {
        var result = 2
        while (result < value && result < 16_384) result = result shl 1
        return result
    }
}
