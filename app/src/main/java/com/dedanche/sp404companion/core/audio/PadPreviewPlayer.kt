package com.dedanche.sp404companion.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class PreviewAudioRouting(val label: String) {
    PHONE_LOCAL("PHONE LOCAL"),
    SYSTEM_USB("SYSTEM / USB")
}

/**
 * Low-latency 16-voice polyphonic PCM preview engine backed by a persistent [AudioTrack.MODE_STREAM].
 * - Feeds trailing zero blocks ([DRAIN_TAIL_BLOCKS]) before pausing so short percussion hits (< 40 ms)
 *   finish draining through the hardware DAC buffer without truncation.
 * - Supports selectable local phone routing ([PreviewAudioRouting.PHONE_LOCAL]) vs system/USB routing.
 * - Publishes real-time block peak levels ([peakLevel]) for the ASCII OLED VU meter.
 */
class PadPreviewPlayer(
    private val scope: CoroutineScope,
    context: Context? = null
) {
    companion object {
        private const val MAX_VOICES = 16
        private const val BLOCK_FRAMES = 256
        private const val CHOKE_FADE_SAMPLES = 160
        private const val ATTACK_FADE_SAMPLES = 64
        private const val DRAIN_TAIL_BLOCKS = 20 // ~106 ms at 48 kHz to flush hardware DAC ring buffer
    }

    private class VoiceSlot {
        @Volatile var active = false
        var pcm: ShortArray = ShortArray(0)
        var position = 0
        var muteGroup = 0
        var choking = false
        var chokeRemain = 0
    }

    private val appContext = context?.applicationContext
    private val voices = Array(MAX_VOICES) { VoiceSlot() }
    private val voiceLock = Object()
    private var nextSlot = 0

    @Volatile
    private var released = false

    @Volatile
    var routingMode: PreviewAudioRouting = PreviewAudioRouting.PHONE_LOCAL

    private val _peakLevel = MutableStateFlow(0f)
    val peakLevel: StateFlow<Float> = _peakLevel.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            runMixerLoop()
        }
    }

    fun play(pcm: ShortArray, muteGroup: Int = 0, sampleRate: Int = DrumSynth.SAMPLE_RATE) {
        if (pcm.isEmpty() || released) return
        val playbackPcm = if (sampleRate > 0 && sampleRate != DrumSynth.SAMPLE_RATE) {
            AudioDecoder.resampleLinear(pcm, channels = 1, srcRate = sampleRate, dstRate = DrumSynth.SAMPLE_RATE)
        } else {
            pcm
        }
        if (playbackPcm.isEmpty()) return

        synchronized(voiceLock) {
            for (slot in voices) {
                if (slot.active && !slot.choking && (muteGroup > 0 && slot.muteGroup == muteGroup)) {
                    slot.choking = true
                    slot.chokeRemain = CHOKE_FADE_SAMPLES
                }
            }

            var chosen: VoiceSlot? = null
            for (i in 0 until MAX_VOICES) {
                val candidate = voices[(nextSlot + i) % MAX_VOICES]
                if (!candidate.active) {
                    chosen = candidate
                    nextSlot = (nextSlot + i + 1) % MAX_VOICES
                    break
                }
            }
            if (chosen == null) {
                // Prefer stealing a slot that is already choking/fading out rather than cutting an active 808 mid-cycle
                chosen = voices.firstOrNull { it.choking } ?: voices[nextSlot]
                nextSlot = (nextSlot + 1) % MAX_VOICES
            }

            chosen.pcm = playbackPcm
            chosen.position = 0
            chosen.muteGroup = muteGroup
            chosen.choking = false
            chosen.chokeRemain = 0
            chosen.active = true
            voiceLock.notifyAll()
        }
    }

    fun releaseAll() {
        synchronized(voiceLock) {
            for (slot in voices) {
                slot.active = false
                slot.pcm = ShortArray(0)
                slot.position = 0
            }
            voiceLock.notifyAll()
        }
        _peakLevel.value = 0f
    }

    fun shutdown() {
        released = true
        releaseAll()
    }

    private fun runMixerLoop() {
        val sampleRate = DrumSynth.SAMPLE_RATE
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(BLOCK_FRAMES * 2)
        val bufferBytes = maxOf(minBufBytes, BLOCK_FRAMES * 2 * 4)

        val track = buildStreamTrack(sampleRate, bufferBytes) ?: return
        applyRoutingPreference(track)

        val mixAccum = FloatArray(BLOCK_FRAMES)
        val outShort = ShortArray(BLOCK_FRAMES)
        var isPlaying = false
        var drainBlocksRemaining = 0
        var lastAppliedRouting = routingMode

        try {
            while (scope.isActive && !released) {
                var hasAnyActive = false
                var needsPauseFlush = false
                synchronized(voiceLock) {
                    if (!released && voices.none { it.active } && drainBlocksRemaining <= 0) {
                        if (isPlaying) {
                            needsPauseFlush = true
                            isPlaying = false
                        }
                        _peakLevel.value = 0f
                    }
                    hasAnyActive = voices.any { it.active }
                }
                if (needsPauseFlush) {
                    runCatching {
                        track.pause()
                        track.flush()
                    }
                }
                if (!hasAnyActive && drainBlocksRemaining <= 0 && !released) {
                    synchronized(voiceLock) {
                        if (!released && voices.none { it.active } && drainBlocksRemaining <= 0) {
                            voiceLock.wait(250L)
                        }
                        hasAnyActive = voices.any { it.active }
                    }
                }

                if (released) break
                if (hasAnyActive) {
                    drainBlocksRemaining = DRAIN_TAIL_BLOCKS
                } else if (drainBlocksRemaining > 0) {
                    drainBlocksRemaining--
                } else {
                    continue
                }

                if (!isPlaying || lastAppliedRouting != routingMode) {
                    applyRoutingPreference(track)
                    lastAppliedRouting = routingMode
                    if (!isPlaying) {
                        runCatching { track.play() }
                        isPlaying = true
                    }
                }

                mixAccum.fill(0f)
                synchronized(voiceLock) {
                    for (slot in voices) {
                        if (!slot.active) continue
                        val src = slot.pcm
                        var pos = slot.position
                        val len = src.size
                        if (pos >= len) {
                            slot.active = false
                            continue
                        }

                        val framesToMix = minOf(BLOCK_FRAMES, len - pos)
                        if (slot.choking) {
                            for (i in 0 until framesToMix) {
                                val fade = (slot.chokeRemain.toFloat() / CHOKE_FADE_SAMPLES).coerceIn(0f, 1f)
                                mixAccum[i] += src[pos + i] * fade
                                slot.chokeRemain--
                                if (slot.chokeRemain <= 0) {
                                    slot.active = false
                                    break
                                }
                            }
                            pos += framesToMix
                            slot.position = pos
                            if (slot.chokeRemain <= 0 || pos >= len) slot.active = false
                        } else {
                            for (i in 0 until framesToMix) {
                                val sampleIdx = pos + i
                                val envIn = if (sampleIdx < ATTACK_FADE_SAMPLES) {
                                    sampleIdx.toFloat() / ATTACK_FADE_SAMPLES
                                } else 1f
                                mixAccum[i] += src[sampleIdx] * envIn
                            }
                            pos += framesToMix
                            slot.position = pos
                            if (pos >= len) {
                                slot.active = false
                            }
                        }
                    }
                }

                var blockPeak = 0.0
                for (i in 0 until BLOCK_FRAMES) {
                    val norm = mixAccum[i] / 32768.0
                    val limited = SynthAudioCommon.softLimit(norm)
                    val a = abs(limited)
                    if (a > blockPeak) blockPeak = a
                    outShort[i] = (limited * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }

                val prevPeak = _peakLevel.value
                val nextPeak = max(blockPeak.toFloat(), prevPeak * 0.72f)
                _peakLevel.value = if (nextPeak < 0.01f) 0f else nextPeak.coerceIn(0f, 1f)

                val written = track.write(outShort, 0, BLOCK_FRAMES, AudioTrack.WRITE_BLOCKING)
                if (written < 0) {
                    isPlaying = false
                }
            }
        } finally {
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track.release()
            }
        }
    }

    private fun buildStreamTrack(sampleRate: Int, bufferBytes: Int): AudioTrack? {
        val builder = AudioTrack.Builder()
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
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }

        val track = runCatching { builder.build() }.getOrNull() ?: return null
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return null
        }
        return track
    }

    private fun applyRoutingPreference(track: AudioTrack) {
        val ctx = appContext ?: return
        if (routingMode == PreviewAudioRouting.SYSTEM_USB) {
            runCatching { track.preferredDevice = null }
            return
        }
        val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val preferred = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        if (preferred != null) {
            runCatching { track.preferredDevice = preferred }
        }
    }
}
