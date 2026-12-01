package com.dedanche.sp404companion.core.trxs

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger

class TrXsAudioPlayer {
    companion object {
        private const val MAX_STATIC_BYTES = 512 * 1024 // 512 KB cap for MODE_STATIC; larger clips use MODE_STREAM
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val playGeneration = AtomicInteger(0)
    private var currentFuture: Future<*>? = null
    private var currentTrack: AudioTrack? = null
    private var currentTrackIsStreaming: Boolean = false
    @Volatile
    private var released = false

    fun play(audio: ShortArray, sampleRate: Int = 44100, channels: Int = 1) {
        if (audio.isEmpty() || released) return
        val safeSr = sampleRate.coerceIn(8000, 96000)
        val safeCh = channels.coerceIn(1, 2)
        val generation = playGeneration.incrementAndGet()
        synchronized(this) {
            if (released) return
            currentFuture?.cancel(true)
            stopCurrentTrackLocked()
            val snapshot = audio.clone()
            currentFuture = runCatching {
                executor.submit {
                    playInternal(snapshot, safeSr, safeCh, generation)
                }
            }.getOrNull()
        }
    }

    private fun playInternal(audio: ShortArray, sampleRate: Int, channels: Int, generation: Int) {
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

            val totalShorts = rawByteCount / 2
            if (!useStream) {
                val writeBuffer = if (bufBytes > rawByteCount) {
                    ShortArray(bufBytes / 2).also { System.arraycopy(audio, 0, it, 0, totalShorts) }
                } else audio
                val writeCount = if (writeBuffer === audio) totalShorts else writeBuffer.size
                val written = built.write(writeBuffer, 0, writeCount)
                if (written < 0) {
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
            runCatching { t.release() }
        }
    }

    fun stop() {
        playGeneration.incrementAndGet()
        synchronized(this) {
            currentFuture?.cancel(true)
            currentFuture = null
            stopCurrentTrackLocked()
        }
    }

    fun release() {
        released = true
        stop()
        runCatching { executor.shutdownNow() }
    }
}
