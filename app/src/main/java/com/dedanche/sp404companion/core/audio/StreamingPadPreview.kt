package com.dedanche.sp404companion.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/** One-shot playback for clips larger than the native mixer cache can hold. */
internal object StreamingPadPreview {
    suspend fun play(pcm: ShortArray, sampleRate: Int, channels: Int, gain: Float, device: AudioDeviceInfo?) {
        require(channels in 1..2 && pcm.isNotEmpty() && pcm.size % channels == 0)
        val mask = if (channels == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val frameBytes = channels * 2
        val minimum = AudioTrack.getMinBufferSize(sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT)
        check(minimum > 0) { "Long audio preview format is unavailable" }
        val rawBuf = maxOf(minimum, sampleRate * frameBytes / 10)
        val bufferBytes = ((rawBuf + frameBytes - 1) / frameBytes) * frameBytes
        val format = AudioFormat.Builder().setSampleRate(sampleRate)
            .setChannelMask(mask).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(bufferBytes)
            .build()
        try {
            check(track.state == AudioTrack.STATE_INITIALIZED) { "Long audio preview failed to initialize" }
            coroutineContext.ensureActive()
            if (device != null) track.setPreferredDevice(device)
            track.setVolume(gain.coerceIn(0f, 1f))
            val totalFrames = pcm.size / channels
            val expectedClipNs = (totalFrames.toLong() * 1_000_000_000L) / sampleRate.coerceAtLeast(1)
            var offset = 0
            while (offset < pcm.size) {
                val pre = track.write(pcm, offset, minOf(pcm.size - offset, 4096), AudioTrack.WRITE_NON_BLOCKING)
                check(pre >= 0) { "Long audio preview could not buffer ($pre)" }
                if (pre == 0) break
                offset += pre
            }
            track.play()
            val playStartedNs = System.nanoTime()
            var lastHead = 0
            var lastProgress = playStartedNs
            var stopRequested = false
            while (lastHead < totalFrames) {
                coroutineContext.ensureActive()
                val head = track.playbackHeadPosition
                if (head > lastHead) {
                    lastHead = head
                    lastProgress = System.nanoTime()
                }
                if (offset < pcm.size) {
                    val count = track.write(pcm, offset, minOf(pcm.size - offset, 4096), AudioTrack.WRITE_NON_BLOCKING)
                    check(count >= 0) { "Long audio preview stopped ($count)" }
                    if (count > 0) {
                        offset += count
                        lastProgress = System.nanoTime()
                        continue
                    }
                    check(System.nanoTime() - lastProgress < 5_000_000_000L) { "Long audio preview stalled" }
                } else {
                    if (!stopRequested) {
                        stopRequested = true
                        track.stop()
                    }
                    // Some HALs stop advancing playbackHeadPosition a few frames before totalFrames during drain,
                    // or complete tiny clips before playbackHeadPosition is ever polled > 0.
                    val nowNs = System.nanoTime()
                    val idleNs = nowNs - lastProgress
                    if (idleNs >= 250_000_000L && (lastHead > 0 || nowNs - playStartedNs >= expectedClipNs + 350_000_000L)) break
                    check(idleNs < 5_000_000_000L) { "Long audio preview stalled" }
                }
                delay(10)
            }
        } finally {
            runCatching {
                track.setVolume(0f)
                track.pause()
                track.flush()
            }
            track.release()
        }
    }
}

class AndroidAudioPlatformBridge(context: Context) : AudioPlatformBridge {
    private val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    override val isForegroundByDefault: Boolean = false

    private fun preferredDevice(routingMode: PreviewAudioRouting): AudioDeviceInfo? {
        if (routingMode == PreviewAudioRouting.SYSTEM_USB) return null
        val outputs = manager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
        val types = buildList {
            add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
            add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
            add(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
        }
        return types.asSequence().mapNotNull { type -> outputs.firstOrNull { it.type == type } }.firstOrNull()
    }

    override fun preferredOutputDeviceId(routingMode: PreviewAudioRouting): Int =
        preferredDevice(routingMode)?.id ?: 0

    override suspend fun playStreaming(
        pcm: ShortArray,
        sampleRate: Int,
        channels: Int,
        gain: Float,
        routingMode: PreviewAudioRouting
    ) {
        StreamingPadPreview.play(pcm, sampleRate, channels, gain, preferredDevice(routingMode))
    }

    override fun logDebug(tag: String, message: String) {
        Log.d(tag, message)
    }

    override fun logWarn(tag: String, message: String, error: Throwable) {
        Log.w(tag, message, error)
    }
}
