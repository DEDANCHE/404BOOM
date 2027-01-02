package com.dedanche.sp404companion.core.trxs

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.dedanche.sp404companion.core.audio.PadPreviewPlayer
import java.util.LinkedHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

class TrXsAudioPlayer(
    private val previewPlayer: PadPreviewPlayer? = null
) : TrXsAudioBackend {
    companion object {
        private const val MAX_STATIC_BYTES = 512 * 1024 // 512 KB cap for MODE_STATIC; larger clips use MODE_STREAM
        private const val TR_XS_MUTE_GROUP = 31
        private const val ROM_SAMPLE_RATE = 44100
        private const val ROM_CACHE_MAX = 24
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val playGeneration = AtomicInteger(0)
    private var currentFuture: Future<*>? = null
    private var currentTrack: AudioTrack? = null
    private var currentTrackIsStreaming: Boolean = false
    @Volatile
    private var released = false

    private val romCacheLock = Any()
    private val romCache = object : LinkedHashMap<String, ShortArray>(ROM_CACHE_MAX + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ShortArray>?): Boolean =
            size > ROM_CACHE_MAX
    }

    override fun play(audio: ShortArray, sampleRate: Int, channels: Int, gain: Float) {
        if (audio.isEmpty() || released) return
        val safeSr = sampleRate.coerceIn(8000, 96000)
        val safeCh = channels.coerceIn(1, 2)
        if (!gain.isFinite() || gain <= 0f) {
            stop()
            return
        }
        val safeGain = gain.coerceAtMost(1.5f)
        val oboe = previewPlayer
        if (oboe != null) {
            oboe.playPcm(
                pcm = audio,
                sampleRate = safeSr,
                channels = safeCh,
                muteGroup = TR_XS_MUTE_GROUP,
                gain = safeGain
            )
            return
        }
        val generation = playGeneration.incrementAndGet()
        synchronized(this) {
            if (released) return
            currentFuture?.cancel(true)
            stopCurrentTrackLocked()
            val snapshot = audio.clone()
            currentFuture = runCatching {
                executor.submit {
                    playInternal(snapshot, safeSr, safeCh, generation, safeGain)
                }
            }.getOrNull()
        }
    }

    /**
     * Synthesizes and auditions a lightweight built-in 909-style preview hit for default ROM pads
     * so every TR-6S / TR-8S pad responds with instant audio even before loading user samples.
     */
    override fun playRomPreview(padId: String, tune: Int, decay: Int, level: Int) {
        if (released) return
        val id = padId.uppercase()
        val tuneQ = (tune.coerceIn(-100, 100) / 4) * 4
        val decayQ = (decay.coerceIn(0, 127) / 4) * 4
        val key = "$id:$tuneQ:$decayQ"
        val pcm = synchronized(romCacheLock) {
            romCache[key] ?: synthesize909Preview(id, tuneQ, decayQ).also { romCache[key] = it }
        }
        val gain = (level.coerceIn(0, 127) / 127f)
        play(pcm, sampleRate = ROM_SAMPLE_RATE, channels = 1, gain = gain)
    }

    private fun synthesize909Preview(padId: String, tune: Int, decay: Int): ShortArray {
        val sr = ROM_SAMPLE_RATE.toDouble()
        val pitchMult = 2.0.pow((tune / 100.0) * 1.0) // +/- 1 octave range
        val decayMult = 0.35 + (decay / 127.0) * 1.45
        val durationSec = when (padId) {
            "BD" -> (0.34 * decayMult).coerceIn(0.10, 0.75)
            "SD" -> (0.24 * decayMult).coerceIn(0.08, 0.55)
            "LT", "MT", "HT" -> (0.30 * decayMult).coerceIn(0.10, 0.65)
            "RS" -> 0.08
            "HC" -> (0.22 * decayMult).coerceIn(0.09, 0.45)
            "CH" -> (0.075 * decayMult).coerceIn(0.03, 0.20)
            "OH" -> (0.36 * decayMult).coerceIn(0.12, 0.85)
            "CC", "RC" -> (0.55 * decayMult).coerceIn(0.20, 1.10)
            else -> 0.18
        }
        val frames = (sr * durationSec).roundToInt().coerceIn(512, ROM_SAMPLE_RATE * 2)
        val out = ShortArray(frames)
        var phase = 0.0
        var phase2 = 0.0
        var rng = 0x9091A3B5.toInt() xor padId.hashCode()
        fun nextNoise(): Double {
            rng = rng xor (rng shl 13)
            rng = rng xor (rng ushr 17)
            rng = rng xor (rng shl 5)
            return ((rng and 0xFFFF) / 32768.0) - 1.0
        }
        var hpPrev = 0.0
        var hpOut = 0.0

        for (i in 0 until frames) {
            val t = i / sr
            val n = nextNoise()
            hpOut = 0.86 * (hpOut + n - hpPrev)
            hpPrev = n

            val sample = when (padId) {
                "BD" -> {
                    val freq = (48.0 + 185.0 * exp(-t / 0.022)) * pitchMult
                    phase += 2.0 * PI * freq / sr
                    val click = exp(-t / 0.0025) * n * 0.45
                    val body = sin(phase) * exp(-t / (0.14 * decayMult))
                    tanh((body * 1.45 + click) * 1.2) * 0.90
                }
                "SD" -> {
                    val freq = (185.0 + 95.0 * exp(-t / 0.014)) * pitchMult
                    phase += 2.0 * PI * freq / sr
                    val tone = sin(phase) * exp(-t / 0.065) * 0.65
                    val snappy = hpOut * exp(-t / (0.095 * decayMult)) * 0.72
                    tanh((tone + snappy) * 1.25) * 0.85
                }
                "LT", "MT", "HT" -> {
                    val baseHz = when (padId) { "LT" -> 86.0; "MT" -> 122.0; else -> 168.0 }
                    val freq = (baseHz + baseHz * 0.75 * exp(-t / 0.028)) * pitchMult
                    phase += 2.0 * PI * freq / sr
                    val attack = n * exp(-t / 0.004) * 0.25
                    tanh((sin(phase) * exp(-t / (0.12 * decayMult)) + attack) * 1.25) * 0.85
                }
                "RS" -> {
                    val f1 = 440.0 * pitchMult
                    val f2 = 1660.0 * pitchMult
                    phase += 2.0 * PI * f1 / sr
                    phase2 += 2.0 * PI * f2 / sr
                    val env = exp(-t / 0.012)
                    tanh((sin(phase) * 0.55 + sin(phase2) * 0.65 + hpOut * 0.25) * env * 1.8) * 0.82
                }
                "HC" -> {
                    val burst = when {
                        t < 0.011 -> exp(-t / 0.0045)
                        t < 0.022 -> exp(-(t - 0.011) / 0.0045)
                        t < 0.033 -> exp(-(t - 0.022) / 0.005)
                        else -> 0.75 * exp(-(t - 0.033) / (0.065 * decayMult))
                    }
                    tanh(hpOut * burst * 1.65) * 0.82
                }
                "CH", "OH" -> {
                    val tau = if (padId == "CH") 0.024 * decayMult else 0.16 * decayMult
                    val f1 = 3110.0 * pitchMult
                    val f2 = 4680.0 * pitchMult
                    phase += 2.0 * PI * f1 / sr
                    phase2 += 2.0 * PI * f2 / sr
                    val metal = (if (sin(phase) >= 0.0) 1.0 else -1.0) * 0.35 +
                        (if (sin(phase2) >= 0.0) 1.0 else -1.0) * 0.35 + hpOut * 0.55
                    metal * exp(-t / tau) * 0.62
                }
                "CC", "RC" -> {
                    val tau = (if (padId == "CC") 0.26 else 0.22) * decayMult
                    val f1 = (if (padId == "CC") 2480.0 else 3420.0) * pitchMult
                    val f2 = (if (padId == "CC") 3710.0 else 5180.0) * pitchMult
                    phase += 2.0 * PI * f1 / sr
                    phase2 += 2.0 * PI * f2 / sr
                    val metal = (sin(phase) * 0.4 + sin(phase2) * 0.35 + hpOut * 0.6)
                    metal * exp(-t / tau) * 0.60
                }
                else -> {
                    phase += 2.0 * PI * (220.0 * pitchMult) / sr
                    sin(phase) * exp(-t / 0.06) * 0.75
                }
            }
            val fadeOut = if (i > frames - 64) (frames - i) / 64.0 else 1.0
            out[i] = (sample * fadeOut * 30000.0).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun playInternal(audio: ShortArray, sampleRate: Int, channels: Int, generation: Int, gain: Float) {
        if (released || generation != playGeneration.get()) return
        var track: AudioTrack? = null
        var ownsStreamRelease = false
        try {
            val chConfig = if (channels == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
            val frameSizeInBytes = channels * 2
            val rawByteCount = (audio.size * 2) - ((audio.size * 2) % frameSizeInBytes)
            if (rawByteCount <= 0) return

            val minBuf = AudioTrack.getMinBufferSize(sampleRate, chConfig, AudioFormat.ENCODING_PCM_16BIT)
                .coerceAtLeast(frameSizeInBytes * 64)
            val useStream = rawByteCount > MAX_STATIC_BYTES
            val bufBytes = if (useStream) {
                maxOf(minBuf, 32768)
            } else {
                maxOf(rawByteCount, minBuf)
            }
            val transferMode = if (useStream) AudioTrack.MODE_STREAM else AudioTrack.MODE_STATIC

            val built = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(chConfig)
                        .build()
                )
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(transferMode)
                .build()
            track = built

            if (built.state != AudioTrack.STATE_INITIALIZED) {
                built.release()
                track = null
                return
            }

            built.setVolume(gain.coerceAtMost(1f))
            val totalShorts = rawByteCount / 2
            if (!useStream) {
                val writeBuffer = if (bufBytes > rawByteCount) {
                    ShortArray(bufBytes / 2).also { System.arraycopy(audio, 0, it, 0, totalShorts) }
                } else audio
                val writeCount = if (writeBuffer === audio) totalShorts else writeBuffer.size
                val written = built.write(writeBuffer, 0, writeCount)
                if (written < writeCount) {
                    built.release()
                    track = null
                    return
                }
                synchronized(this) {
                    if (released || generation != playGeneration.get()) {
                        built.release()
                        track = null
                        return
                    }
                    currentTrack = built
                    currentTrackIsStreaming = false
                    built.setPlaybackPositionUpdateListener(
                        object : AudioTrack.OnPlaybackPositionUpdateListener {
                            override fun onMarkerReached(track: AudioTrack) {
                                if (released) {
                                    releaseCompletedStaticTrack(track, generation)
                                    return
                                }
                                runCatching {
                                    executor.execute { releaseCompletedStaticTrack(track, generation) }
                                }.onFailure {
                                    releaseCompletedStaticTrack(track, generation)
                                }
                            }

                            override fun onPeriodicNotification(track: AudioTrack) = Unit
                        },
                        mainHandler
                    )
                    check(built.setNotificationMarkerPosition(totalShorts / channels) == AudioTrack.SUCCESS) {
                        "Failed to schedule static AudioTrack completion."
                    }
                    built.play()
                }
            } else {
                ownsStreamRelease = true
                synchronized(this) {
                    if (released || generation != playGeneration.get()) {
                        return
                    }
                    currentTrack = built
                    currentTrackIsStreaming = true
                    built.play()
                }
                var offset = 0
                val chunkShorts = 4096
                while (offset < totalShorts && !released && generation == playGeneration.get() && !Thread.currentThread().isInterrupted) {
                    val toWrite = minOf(chunkShorts, totalShorts - offset)
                    val w = built.write(audio, offset, toWrite)
                    if (w <= 0) break
                    offset += w
                }
                // Normal completion: stop() in MODE_STREAM drains the remaining hardware buffer cleanly.
                if (!released && generation == playGeneration.get() && !Thread.currentThread().isInterrupted) {
                    runCatching { built.stop() }
                    val tailMs = ((bufBytes.toLong() * 1000L) / (sampleRate.toLong() * frameSizeInBytes)).coerceIn(20L, 400L)
                    runCatching { Thread.sleep(tailMs) }
                }
            }
        } catch (e: Exception) {
            Log.e("TrXsAudioPlayer", "AudioTrack playback error", e)
            if (!ownsStreamRelease && track != null) {
                synchronized(this) {
                    if (currentTrack === track) {
                        currentTrack = null
                        currentTrackIsStreaming = false
                    }
                }
                runCatching { track.release() }
            }
        } finally {
            // Streaming track is ALWAYS released exclusively by this executor thread after write() exits.
            if (ownsStreamRelease && track != null) {
                synchronized(this) {
                    if (currentTrack === track) {
                        currentTrack = null
                        currentTrackIsStreaming = false
                    }
                }
                runCatching {
                    if (track.state == AudioTrack.STATE_INITIALIZED && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                        track.flush()
                        track.stop()
                    }
                }
                runCatching { track.release() }
            }
        }
    }

    private fun releaseCompletedStaticTrack(track: AudioTrack, generation: Int) {
        synchronized(this) {
            if (currentTrack !== track || generation != playGeneration.get()) return
            currentTrack = null
            currentTrackIsStreaming = false
        }
        runCatching { track.setPlaybackPositionUpdateListener(null) }
        runCatching { track.release() }
    }

    private fun stopCurrentTrackLocked() {
        val t = currentTrack ?: return
        val isStreaming = currentTrackIsStreaming
        currentTrack = null
        currentTrackIsStreaming = false
        runCatching {
            if (t.state == AudioTrack.STATE_INITIALIZED && t.playState == AudioTrack.PLAYSTATE_PLAYING) {
                t.pause()
                t.flush()
                t.stop()
            }
        }
        // Only release non-streaming tracks immediately; streaming tracks release in playInternal() finally
        // to avoid concurrent release() while AudioTrack.write() is unblocking.
        if (!isStreaming) {
            runCatching { t.setPlaybackPositionUpdateListener(null) }
            runCatching { t.release() }
        }
    }

    override fun stop() {
        playGeneration.incrementAndGet()
        previewPlayer?.releaseAll()
        synchronized(this) {
            currentFuture?.cancel(true)
            currentFuture = null
            stopCurrentTrackLocked()
        }
    }

    override fun release() {
        released = true
        stop()
        runCatching { executor.shutdownNow() }
    }
}
