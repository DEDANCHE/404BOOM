package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.LinkedHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

enum class PreviewAudioRouting(val label: String) {
    PHONE_LOCAL("PHONE LOCAL"), SYSTEM_USB("SYSTEM / USB")
}

enum class LiveMacroFilterPreset(
    val label: String,
    val mode: Int,
    val cutoffHz: Float,
    val resonanceQ: Float
) {
    OFF("OFF (BYPASS)", 0, 18000f, 0.707f),
    LPF_WARM("LPF 2.4KHZ WARM", 1, 2400f, 1.0f),
    LPF_DARK("LPF 650HZ SUB", 1, 650f, 1.45f),
    HPF_CLEAN("HPF 240HZ CUT", 2, 240f, 1.1f),
    HPF_RADIO("HPF 900HZ LOFI", 2, 900f, 1.55f)
}

/** A serialized control worker feeds a bounded native queue. The callback performs no JVM work. */
class PadPreviewPlayer(
    private val scope: CoroutineScope,
    private val bridge: AudioPlatformBridge = NoOpAudioPlatformBridge
) {
    private companion object {
        const val MAX_PREPARED_BYTES = 16L * 1024 * 1024
    }

    private val worker = ScheduledThreadPoolExecutor(1) { task -> Thread(task, "404BOOM audio control").apply { isDaemon = true } }
        .apply { removeOnCancelPolicy = true }
    private val released = AtomicBoolean(false)
    private val handleLifetime = Any()
    private var handle = 0L
    private var foreground = bridge.isForegroundByDefault
    private var pendingPoll: ScheduledFuture<*>? = null
    private var nextServiceNs = 0L
    private var nextMetricsNs = 0L
    private var nextDeviceCheckNs = 0L
    private var meterActiveUntilNs = 0L
    private var meterEnvelope = 0f
    // Keep 8 MiB headroom under the 32 MiB native sample budget so retiring tails don't block new uploads.
    private val maxCacheBytes = 24L * 1024 * 1024
    private val maxDirectPcmCacheBytes = 8L * 1024 * 1024
    private val maxSyncResampleShorts = 480_000
    private var streamingPreview: Job? = null
    private var streamingReleaseLatch: java.util.concurrent.CountDownLatch? = null
    private var streamingPreviewToken = 0L
    private var streamingSuspendedNative = false
    private class PcmCacheKey(
        val pcm: ShortArray, val sampleRate: Int, val patch: Any? = null, val recipe: PadRenderRecipe? = null,
        val stereo: Boolean = false, val hat: Int = 0, val expressive: Boolean = false, val strike: Int = 0
    ) {
        override fun equals(other: Any?): Boolean =
            other is PcmCacheKey && pcm === other.pcm && sampleRate == other.sampleRate && patch == other.patch &&
                recipe == other.recipe && stereo == other.stereo && hat == other.hat && expressive == other.expressive && strike == other.strike
        override fun hashCode(): Int {
            var hash = System.identityHashCode(pcm)
            hash = 31 * hash + sampleRate
            hash = 31 * hash + patch.hashCode()
            hash = 31 * hash + recipe.hashCode()
            hash = 31 * hash + stereo.hashCode()
            return 31 * (31 * (31 * hash + hat) + expressive.hashCode()) + strike
        }
    }
    private data class CachedSample(val id: Long, val bytes: Long, val hasPreparedAttacks: Boolean)
    private var cacheBytes = 0L
    private val cache = LinkedHashMap<PcmCacheKey, CachedSample>(16, .75f, true)
    private val retiredProvisionalIds = HashMap<PcmCacheKey, Long>()
    private val preparationSlots = Semaphore(1)
    private class AttackPreparation(val pad: KitPad, val background: Boolean) {
        val claimed = AtomicBoolean(false)
        lateinit var job: Job
    }

    private val preparing = LinkedHashMap<PcmCacheKey, AttackPreparation>()
    private val prepared = LinkedHashMap<PcmCacheKey, PreparedPadPreview>(16, .75f, true)
    private class NativeSampleLoadException : IllegalStateException("Audio sample exceeds engine limits")
    private var performance = PreviewPerformance()
    private val _peakBars = MutableStateFlow(0)
    val peakBars: StateFlow<Int> = _peakBars.asStateFlow()
    private val _performance = MutableStateFlow(performance)
    val settings: StateFlow<PreviewPerformance> = _performance.asStateFlow()

    @Volatile var routingMode = PreviewAudioRouting.PHONE_LOCAL
        set(value) {
            field = value
            submit(requiresNativeHandle = false) {
                streamingPreview?.cancel()
                if (handle != 0L) applyDevice()
                nextServiceNs = 0L
                schedulePoll(0)
            }
        }

    init {
        worker.execute {
            if (!NativeAudio.isAvailable) return@execute
            try {
                val created = NativeAudio.create()
                synchronized(handleLifetime) { handle = created }
                if (handle == 0L) publishError("Audio engine allocation failed") else {
                    applyDevice()
                    schedulePoll(0)
                }
            }
            catch (e: LinkageError) { publishError("Audio engine unavailable: ${e.message}") }
        }
    }

    private fun schedulePoll(delayMs: Long) {
        if (released.get() || !foreground) return
        val current = pendingPoll
        if (current != null && current.getDelay(TimeUnit.NANOSECONDS) <= TimeUnit.MILLISECONDS.toNanos(delayMs)) return
        current?.cancel(false)
        pendingPoll = worker.schedule({
            pendingPoll = null
            pollAudio()
        }, delayMs, TimeUnit.MILLISECONDS)
    }

    private fun serviceNativeNow() {
        if (handle == 0L || !foreground || streamingSuspendedNative) return
        val now = System.nanoTime()
        val result = NativeAudio.service(handle)
        nextServiceNs = now + TimeUnit.MILLISECONDS.toNanos(if (result == 0) 50 else 500)
        if (result != 0) {
            nextDeviceCheckNs = 0L
            publishError("Audio stream error $result; retrying")
        }
        else if (performance.error?.startsWith("Audio stream error") == true) {
            performance = performance.copy(error = null)
            _performance.value = performance
        }
    }

    private fun resumeNativeAudio() {
        if (handle == 0L || !foreground) return
        NativeAudio.suspend(handle, false)
        nextServiceNs = 0L
        serviceNativeNow()
        if (lastMacroMode != 0) {
            accepted(NativeAudio.macroFilter(handle, lastMacroMode, lastMacroCutoffHz, lastMacroResonanceQ))
        }
        schedulePoll(0)
    }

    private fun ensureEngineActiveForNativePlay() {
        val prevLatch = streamingReleaseLatch
        if (streamingPreview != null) {
            streamingPreviewToken++
            streamingPreview?.cancel()
            streamingPreview = null
            streamingReleaseLatch = null
            // Wait briefly for AudioTrack.release() so Oboe Exclusive MMAP reopens cleanly without downgrading to Shared.
            runCatching { prevLatch?.await(200, TimeUnit.MILLISECONDS) }
        }
        if (streamingSuspendedNative) {
            streamingSuspendedNative = false
            if (foreground && handle != 0L) {
                resumeNativeAudio()
            }
        } else if (foreground && handle != 0L && nextServiceNs == 0L) {
            serviceNativeNow()
        }
    }

    private fun pollAudio() {
        if (released.get() || handle == 0L || !foreground) return
        val now = System.nanoTime()
        runCatching {
            if (!streamingSuspendedNative && (nextServiceNs == 0L || now - nextServiceNs >= 0L)) {
                serviceNativeNow()
            }
            val peak = NativeAudio.peak(handle).let { if (it.isFinite()) it else 0f }
            meterEnvelope = max(peak, meterEnvelope * .89f).coerceIn(0f, 1f)
            _peakBars.value = (meterEnvelope * 8f).toInt()
            if (nextDeviceCheckNs == 0L || now - nextDeviceCheckNs >= 0L) {
                nextDeviceCheckNs = now + TimeUnit.SECONDS.toNanos(5)
                applyDevice()
            }
            if (nextMetricsNs == 0L || now - nextMetricsNs >= 0L) {
                nextMetricsNs = now + TimeUnit.SECONDS.toNanos(1)
                val metrics = NativeAudio.metrics(handle)
                val engineMode = when {
                    metrics.size > 6 && metrics[6] == 1L -> "WASAPI EVENT-DRIVEN"
                    metrics.size > 6 && metrics[6] == 2L -> "CORE AUDIO CALLBACK"
                    metrics.size > 6 && metrics[6] == 3L -> "ALSA PCM"
                    metrics.size > 6 && metrics[6] == 10L -> "OBOE AAUDIO"
                    metrics.size > 6 && metrics[6] == 11L -> "OBOE OPENSLES"
                    metrics.size > 6 && metrics[6] == -1L -> "SILENT FALLBACK"
                    metrics.size > 6 -> "WASAPI POLLING"
                    else -> "NATIVE"
                }
                bridge.logDebug("404BOOM_AUDIO", "Oboe frames=" + metrics[0] + " xruns=" + metrics[1] + " dropped=" + metrics[2] +
                    " maxNs=" + metrics[3] + " callbacks=" + metrics[4] + " p99usUpper=" + metrics[5])
                performance = performance.copy(
                    bufferFrames = metrics[0].toInt(),
                    underruns = metrics[1],
                    droppedCommands = metrics[2],
                    engineMode = engineMode
                )
                _performance.value = performance
            }
        }.onFailure { publishError("Audio control error: ${it.message}") }
        val active = _peakBars.value > 0 || (meterActiveUntilNs != 0L && now - meterActiveUntilNs < 0L)
        schedulePoll(if (active) 10 else 150)
    }

    private fun wakeMeter(frames: Int, sampleRate: Int = DrumSynth.SAMPLE_RATE) {
        val now = System.nanoTime()
        val durationMs = (frames * 1000L / sampleRate).coerceIn(250L, 30_000L)
        val untilNs = now + TimeUnit.MILLISECONDS.toNanos(durationMs)
        if (meterActiveUntilNs == 0L || untilNs - meterActiveUntilNs > 0L) meterActiveUntilNs = untilNs
        schedulePoll(0)
    }

    private fun submit(onUnavailable: (() -> Unit)? = null, requiresNativeHandle: Boolean = true, block: () -> Unit) {
        if (released.get()) {
            onUnavailable?.invoke()
            return
        }
        try {
            worker.execute {
                if (released.get() || (requiresNativeHandle && handle == 0L)) onUnavailable?.invoke()
                else runCatching(block).onFailure { publishError(it.message ?: "Audio operation failed") }
            }
        } catch (_: RejectedExecutionException) {
            onUnavailable?.invoke()
        }
    }
    private fun publishError(message: String) { performance = performance.copy(error = message); _performance.value = performance }
    fun clearError() = submit {
        if (performance.error != null) {
            performance = performance.copy(error = null)
            _performance.value = performance
        }
    }
    private fun accepted(ok: Boolean) { if (!ok) publishError("Audio command queue full; event skipped") }
    private fun sample(
        pcm: ShortArray, sampleRate: Int = DrumSynth.SAMPLE_RATE, reserved: Set<PcmCacheKey> = emptySet(),
        pad: KitPad? = null, renderedOnly: Boolean = false, channels: Int = 1, prioritizeAttacks: Boolean = true
    ): Long {
        require(sampleRate > 0) { "Invalid sample rate" }
        val key = pad?.let { sampleKey(it, renderedOnly) } ?: PcmCacheKey(pcm, sampleRate, stereo = channels == 2)
        val fmPatch = key.patch as? FmDrumPatch
        val vaPatch = key.patch as? DrumPatch
        val hybPatch = key.patch as? HybridDrumPatch
        val malletPatch = key.patch as? MalletBarPatch
        val layers = prepared[key]
        val fm = layers as? FmPreviewSample
        val va = layers as? VaPreviewSample
        val hyb = layers as? HybridPreviewSample
        val mallet = layers as? MalletPreviewSample
        val cached = cache[key]
        if (pad != null && layers == null && cached?.hasPreparedAttacks != true) {
            prepareSample(key, pad, delayMs = if (prioritizeAttacks) 0L else 150L)
        }
        if (cached != null && (layers == null || cached.hasPreparedAttacks)) return cached.id
        if (key.pcm.size * 4L * DrumSynth.SAMPLE_RATE / sampleRate > maxCacheBytes) throw NativeSampleLoadException()
        val channelCount = if (key.stereo) 2 else 1
        val loadPcm = when (sampleRate) {
            DrumSynth.SAMPLE_RATE -> key.pcm
            OfflineRenderRate.HIGH -> ExportRateConverter.halfRatePcm16(key.pcm, channelCount)
            else -> PcmResampler.resample(key.pcm, channelCount, sampleRate, DrumSynth.SAMPLE_RATE)
        }
        var bytes = ((mallet?.pcm?.size ?: loadPcm.size).toLong() + (layers?.attacks?.size ?: 0)) * 4L
        val baseBytes = loadPcm.size * 4L
        val neededBytes = maxOf(bytes, baseBytes)
        if (neededBytes > maxCacheBytes) throw NativeSampleLoadException()
        val maxEntries = maxOf(128, reserved.size)
        // NativeAudio.retire(cached.id) runs only after load succeeds, so native memory temporarily holds both.
        while (cache.isNotEmpty() && (cacheBytes + neededBytes > maxCacheBytes || (cached == null && cache.size >= maxEntries))) {
            val oldest = cache.entries.firstOrNull { it.key != key && it.key !in reserved }
                ?: throw NativeSampleLoadException()
            NativeAudio.retire(handle, oldest.value.id); cacheBytes -= oldest.value.bytes; cache.remove(oldest.key); retiredProvisionalIds.remove(oldest.key)
        }
        // The provisional PCM already contains the offline motor. Only enable the damper.
        fun loadPlain(): Long {
            val p = malletPatch ?: return NativeAudio.load(handle, loadPcm, key.hat, key.stereo, key.expressive, key.strike)
            val vibe = p.instrument == MalletInstrument.VIBRAPHONE
            return NativeAudio.loadMallet(handle, loadPcm, null, 0,
                if (vibe) p.fundamentalHz * p.resonatorDetune else 0f,
                if (vibe) p.resonatorQ else 0f, 0f, 0f, key.expressive, p.stagePosition, p.stageWidth)
        }
        var loadedWithAttacks = layers != null
        var id = when {
            mallet != null -> NativeAudio.loadMallet(
                handle, mallet.pcm, mallet.attacks, mallet.attackFrames,
                mallet.tubeHz, mallet.tubeQ, mallet.motorHz, mallet.motorDepth, key.expressive,
                requireNotNull(malletPatch).stagePosition, malletPatch.stageWidth
            )
            fmPatch != null -> NativeAudio.loadFm(handle, loadPcm, fm?.attacks, fm?.frames ?: 0, key.hat, key.expressive, key.strike)
            vaPatch != null -> NativeAudio.loadFm(handle, loadPcm, va?.attacks, va?.frames ?: 0, key.hat, key.expressive, key.strike)
            hybPatch != null -> NativeAudio.loadFm(handle, loadPcm, hyb?.attacks, hyb?.frames ?: 0, key.hat, key.expressive, key.strike)
            else -> loadPlain()
        }
        if (id == 0L && (mallet != null || fm != null || va != null || hyb != null)) {
            if (cached != null) return cached.id
            loadedWithAttacks = false
            bytes = baseBytes
            id = loadPlain()
        }
        if (id == 0L) throw NativeSampleLoadException()
        if (cached != null) {
            if (!cached.hasPreparedAttacks && loadedWithAttacks) {
                retiredProvisionalIds[key] = cached.id
            }
            NativeAudio.retire(handle, cached.id)
            cacheBytes -= cached.bytes
        }
        if (loadedWithAttacks) prepared.remove(key)
        cache[key] = CachedSample(id, bytes, hasPreparedAttacks = loadedWithAttacks)
        cacheBytes += bytes
        return id
    }
    private fun sampleKey(pad: KitPad, renderedOnly: Boolean = false): PcmCacheKey {
        val stereo = pad.stereoPcm?.takeIf { it.isNotEmpty() && it.size % 2 == 0 }
        val patch = if (stereo == null && !renderedOnly) {
            MalletPreviewSample.patch(pad) ?: FmPreviewSample.patch(pad) ?: VaPreviewSample.patch(pad) ?: HybridPreviewSample.patch(pad)
        } else null
        return PcmCacheKey(stereo ?: pad.pcm, DrumSynth.SAMPLE_RATE, patch, pad.renderRecipe.takeIf { patch != null },
            stereo = stereo != null, hat = pad.hatPriority(), expressive = pad.expressiveStrikes(), strike = pad.strikeFamily())
    }

    fun prepareKit(pads: List<KitPad>, selectedPadIndex: Int) = submit {
        val targets = pads.associateBy { sampleKey(it) }.filterKeys { it.patch != null }
        val expired = preparing.keys.filter { it !in targets }
        for (key in expired) preparing.remove(key)?.job?.cancel()
        val runtime = Runtime.getRuntime()
        val available = runtime.maxMemory() - runtime.totalMemory() + runtime.freeMemory()
        if (available < 64L * 1024 * 1024) {
            prepared.keys.retainAll(targets.keys)
        }
        if (!foreground || available < 24L * 1024 * 1024) return@submit
        targets.entries.firstOrNull { it.value.padIndex == selectedPadIndex }?.let {
            prepareSample(it.key, it.value)
        }
        for ((key, pad) in targets) prepareSample(key, pad, delayMs = 150L)
    }

    private fun prepareSample(key: PcmCacheKey, pad: KitPad, delayMs: Long = 0L) {
        if (!foreground || released.get()) return
        val patch = key.patch ?: return
        if (pad.pcm.size < 64 || cache[key]?.hasPreparedAttacks == true ||
            key in prepared
        ) return
        preparing[key]?.let { pending ->
            if (delayMs > 0L || !pending.background || !pending.claimed.compareAndSet(false, true)) return
            preparing.remove(key)
            pending.job.cancel()
        }
        if (preparing.size >= 32) return
        val deferred = if (delayMs == 0L) {
            preparing.entries.filter { (_, pending) ->
                pending.background && pending.claimed.compareAndSet(false, true)
            }.map { (queuedKey, pending) ->
                preparing.remove(queuedKey)
                pending.job.cancel()
                queuedKey to pending.pad
            }
        } else emptyList()
        val preparation = AttackPreparation(pad, background = delayMs > 0L)
        preparation.job = scope.launch(Dispatchers.Default) {
            if (delayMs > 0L) delay(delayMs)
            val result = preparationSlots.withPermit {
                // A promoted request claims the queued job before replacing it.
                if (!preparation.claimed.compareAndSet(false, true)) return@launch
                runCatching {
                    when (patch) {
                        is MalletBarPatch -> MalletPreviewSample.build(pad) { ensureActive() }
                        is FmDrumPatch -> FmPreviewSample.build(pad) { ensureActive() }
                        is DrumPatch -> VaPreviewSample.build(pad) { ensureActive() }
                        is HybridDrumPatch -> HybridPreviewSample.build(pad) { ensureActive() }
                        else -> null
                    }
                }
            }
            submit {
                if (preparing[key] !== preparation) return@submit
                preparing.remove(key)
                result.onFailure { error ->
                    if (error !is CancellationException) bridge.logWarn("404BOOM_AUDIO", "Could not prepare pad attack", error)
                }.getOrNull()?.let { sample ->
                    prepared[key] = sample
                    var bytes = prepared.values.sumOf { it.bytes }
                    while (prepared.size > 32 || bytes > MAX_PREPARED_BYTES) {
                        val oldest = prepared.entries.first()
                        bytes -= oldest.value.bytes
                        prepared.remove(oldest.key)
                    }
                }
            }
        }
        preparing[key] = preparation
        for ((queuedKey, queuedPad) in deferred) prepareSample(queuedKey, queuedPad, delayMs = 150L)
    }

    fun toggleMalletPedal() = setMalletPedal(!performance.malletPedalOpen)

    fun setMalletPedal(open: Boolean) {
        submit {
            if (performance.malletPedalOpen == open) return@submit
            val applied = NativeAudio.malletPedal(handle, open)
            accepted(applied)
            if (applied) {
                performance = performance.copy(malletPedalOpen = open)
                _performance.value = performance
            }
        }
    }

    fun play(pcm: ShortArray, muteGroup: Int = 0, sampleRate: Int = DrumSynth.SAMPLE_RATE) {
        playPcm(pcm, sampleRate = sampleRate, channels = 1, muteGroup = muteGroup, gain = 1f)
    }

    fun playPcm(
        pcm: ShortArray,
        sampleRate: Int = DrumSynth.SAMPLE_RATE,
        channels: Int = 1,
        muteGroup: Int = 0,
        gain: Float = 1f
    ) {
        val safeCh = channels.coerceIn(1, 2)
        val alignedSize = pcm.size - (pcm.size % safeCh)
        if (alignedSize <= 0) return
        val alignedPcm = if (alignedSize == pcm.size) pcm else pcm.copyOf(alignedSize)
        val safeSr = sampleRate.coerceIn(8000, 96000)
        submit(requiresNativeHandle = false) {
            if (!foreground) return@submit
            require(gain.isFinite()) { "Invalid audio preview gain" }
            playSample(alignedPcm, safeSr, muteGroup, gain.coerceIn(0f, 1.5f), pad = null, channels = safeCh)
            if (handle != 0L) wakeMeter(alignedSize / safeCh, safeSr)
        }
    }

    fun dampPad(pad: KitPad, ms: Int) = submit {
        val key = sampleKey(pad)
        cache[key]?.let { accepted(NativeAudio.damp(handle, it.id, ms)) }
        retiredProvisionalIds[key]?.let { oldId -> accepted(NativeAudio.damp(handle, oldId, ms)) }
    }

    fun playPad(pad: KitPad, token: Int = pad.padIndex, velocity: Int = 127) {
        submit(requiresNativeHandle = false) {
            if (!foreground) return@submit
            if (pad.pcm.isNotEmpty() && velocity > 0) {
                playSample(pad.pcm, DrumSynth.SAMPLE_RATE, pad.muteGroup, velocity.coerceAtMost(127) / 127f, pad)
                if (handle != 0L) wakeMeter(pad.pcm.size)
            }
        }
    }

    private fun playSample(
        pcm: ShortArray,
        sampleRate: Int,
        group: Int,
        gain: Float,
        pad: KitPad? = null,
        channels: Int = 1
    ) {
        val key = pad?.let { sampleKey(it) } ?: PcmCacheKey(pcm, sampleRate, stereo = channels == 2)
        val rawFloatBytes = key.pcm.size.toLong() * 4L
        val estimatedBytes = rawFloatBytes * DrumSynth.SAMPLE_RATE / sampleRate
        val shouldStreamDirectly = if (pad == null) {
            maxOf(rawFloatBytes, estimatedBytes) > maxDirectPcmCacheBytes ||
                (sampleRate != DrumSynth.SAMPLE_RATE && key.pcm.size > maxSyncResampleShorts)
        } else {
            estimatedBytes > maxCacheBytes
        }
        if (handle != 0L && !shouldStreamDirectly) {
            ensureEngineActiveForNativePlay()
            try {
                val id = sample(pcm, sampleRate, pad = pad, channels = channels)
                accepted(NativeAudio.play(handle, id, group, 0, gain))
                return
            } catch (_: NativeSampleLoadException) {
                // Native cache temporarily full or sample rejected; fall through to streaming AudioTrack.
            } catch (_: OfflineAllocationLimitException) {
                // Resampler scratch budget exceeded; fall through to hardware-rate streaming AudioTrack.
            } catch (_: OutOfMemoryError) {
                // Avoid failing audition when Oboe cache allocation is tight; stream directly instead.
            }
        }
        launchStreamingPreview(key.pcm, sampleRate, if (key.stereo) 2 else 1, gain)
    }

    private fun launchStreamingPreview(pcm: ShortArray, sampleRate: Int, channels: Int, gain: Float) {
        val previousPreview = streamingPreview
        previousPreview?.cancel()
        val myToken = ++streamingPreviewToken
        val releaseLatch = java.util.concurrent.CountDownLatch(1)
        streamingReleaseLatch = releaseLatch
        val currentRouting = routingMode
        // Suspend Oboe's Exclusive MMAP stream while AudioTrack streams long clips so Android HAL
        // does not mute AudioTrack on devices with Exclusive AAudio (e.g. Pixel 8 Pro).
        if (!streamingSuspendedNative && handle != 0L) {
            streamingSuspendedNative = true
            NativeAudio.suspend(handle, true)
        }
        streamingPreview = scope.launch(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.ATOMIC) {
            try {
                previousPreview?.join()
                bridge.playStreaming(pcm, sampleRate, channels, gain, currentRouting)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                submit { publishError(failure.message ?: "Long audio preview failed") }
            } finally {
                releaseLatch.countDown()
                submit {
                    if (streamingPreviewToken == myToken) {
                        streamingPreview = null
                        if (streamingReleaseLatch === releaseLatch) streamingReleaseLatch = null
                        if (streamingSuspendedNative) {
                            streamingSuspendedNative = false
                            if (foreground && handle != 0L) {
                                resumeNativeAudio()
                            }
                        }
                    }
                }
            }
        }
    }
    private var lastMacroMode = 0
    private var lastMacroCutoffHz = 18000f
    private var lastMacroResonanceQ = 1.2f

    fun setMacroFilter(mode: Int, cutoffHz: Float, resonanceQ: Float = 1.2f) {
        submit {
            lastMacroMode = mode
            lastMacroCutoffHz = cutoffHz
            lastMacroResonanceQ = resonanceQ
            accepted(NativeAudio.macroFilter(handle, mode, cutoffHz, resonanceQ))
        }
    }

    fun releaseAll() = submit(requiresNativeHandle = false) {
        if (streamingSuspendedNative) {
            // Cancel without bumping streamingPreviewToken so launchStreamingPreview's finally
            // resumes Oboe only AFTER AudioTrack.release() completes (and skips if backgrounded).
            streamingPreview?.cancel()
        } else {
            streamingPreview?.cancel()
            streamingPreview = null
            retiredProvisionalIds.clear()
            if (handle != 0L) accepted(NativeAudio.command(handle, 0))
        }
    }
    fun setForeground(value: Boolean) {
        submit(requiresNativeHandle = false) {
            if (foreground == value) return@submit
            foreground = value
            if (value) {
                if (!streamingSuspendedNative) {
                    val latch = streamingReleaseLatch
                    if (latch != null) latch.await(200, TimeUnit.MILLISECONDS)
                    if (handle != 0L) resumeNativeAudio()
                } else {
                    schedulePoll(0)
                }
            }
            else {
                streamingPreviewToken++
                streamingPreview?.cancel()
                streamingPreview = null
                streamingSuspendedNative = false
                preparing.values.forEach { it.job.cancel() }
                preparing.clear()
                if (handle != 0L) NativeAudio.suspend(handle, true)
                pendingPoll?.cancel(false)
                pendingPoll = null
                meterActiveUntilNs = 0L
                meterEnvelope = 0f
                _peakBars.value = 0
            }
        }
    }
    private var lastAppliedDeviceId = Int.MIN_VALUE

    fun refreshOutputDevice() {
        submit { applyDevice(force = true) }
    }

    private fun applyDevice(force: Boolean = false) {
        if (handle == 0L) return
        val id = bridge.preferredOutputDeviceId(routingMode)
        if (force || id != lastAppliedDeviceId) {
            lastAppliedDeviceId = id
            NativeAudio.device(handle, id)
        }
    }
    fun shutdown() {
        if (!released.compareAndSet(false, true)) return
        worker.execute {
            try {
                pendingPoll?.cancel(false)
                pendingPoll = null
                streamingPreview?.cancel()
                val closing = synchronized(handleLifetime) { handle.also { handle = 0L } }
                if (closing != 0L) NativeAudio.destroy(closing)
            } finally {
                cache.clear()
                preparing.values.forEach { it.job.cancel() }
                preparing.clear()
                prepared.clear()
                cacheBytes = 0L
                _peakBars.value = 0
            }
        }
        worker.shutdown()
        runCatching { worker.awaitTermination(500, java.util.concurrent.TimeUnit.MILLISECONDS) }
    }
}
