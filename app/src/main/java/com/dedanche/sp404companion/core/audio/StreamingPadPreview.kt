package com.dedanche.sp404companion.core.audio

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/** One-shot playback for clips larger than the native mixer cache can hold. */
internal object StreamingPadPreview {
    suspend fun play(pcm: ShortArray, sampleRate: Int, channels: Int, gain: Float, device: AudioDeviceInfo?) {
        require(channels in 1..2 && pcm.isNotEmpty() && pcm.size % channels == 0)
        val mask = if (channels == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val minimum = AudioTrack.getMinBufferSize(sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT)
        check(minimum > 0) { "Long audio preview format is unavailable" }
        val format = AudioFormat.Builder().setSampleRate(sampleRate)
            .setChannelMask(mask).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minimum, sampleRate * channels * 2 / 10))
            .build()
        try {
            if (device != null) track.setPreferredDevice(device)
            track.setVolume(gain)
            track.play()
            var offset = 0
            var lastHead = 0
            var lastProgress = System.nanoTime()
            while (lastHead < pcm.size / channels) {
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
                }
                check(System.nanoTime() - lastProgress < 5_000_000_000L) { "Long audio preview stalled" }
                delay(10)
            }
        } finally {
            track.release()
        }
    }
}
