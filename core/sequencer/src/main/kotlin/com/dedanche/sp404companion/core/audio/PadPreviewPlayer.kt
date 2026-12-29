package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.seq.SEQ_STEP
import com.dedanche.sp404companion.core.seq.SEQ_TRACKS
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqPattern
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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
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
        const val GROOVE_EVENT_WORDS = 5
        const val MAX_PREPARED_BYTES = 16L * 1024 * 1024
        val GROOVE_RETRY_DELAY_NS = TimeUnit.MILLISECONDS.toNanos(40)
        val GROOVE_RETRY_LIMIT_NS = TimeUnit.SECONDS.toNanos(2)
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
    private var meterActiveUntilNs = 0L
    private var meterEnvelope = 0f
    private val maxCacheBytes = 32L * 1024 * 1024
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
    private class Request(
        val id: Long,
        val pads: List<KitPad>,
        val pattern: GroovePattern,
        val bpm: Int,
        val onTimedHit: (PlayedGrooveStep) -> Unit,
        val onFailure: (String) -> Unit
    ) {
        val masks = CaribbeanGrooves.previewMasks(pattern)
        private val usedPadsMask = masks.fold(0) { all, step -> all or step }
        fun usesPad(index: Int): Boolean = index in 0..15 && (usedPadsMask and (1 shl index)) != 0

        var retryStartedNs: Long? = null
        var nextAttemptNs: Long? = null
        var reclaiming = false
        var waitingForAttacks = false

        fun clearRetry() {
            retryStartedNs = null
            nextAttemptNs = null
            reclaiming = false
        }
    }
    private var nextGrooveId = 0L
    private var requestedGroove: Request? = null
    private var needsGrooveInstall = false
    data class SequencePosition(val id: Long = 0L, val tick: Int = 0)
    private val _sequencePosition = MutableStateFlow(SequencePosition())
    val sequencePosition = _sequencePosition.asStateFlow()
    private var sequencePanelOpen = false
    private var performance = PreviewPerformance()
    private val _peakBars = MutableStateFlow(0)
    val peakBars: StateFlow<Int> = _peakBars.asStateFlow()
    data class PlayedGrooveStep(
        val frame: Long,
        val step: Int,
        val mask: Int,
        val bpm: Int,
        private val velocitiesLow: Long = 0L,
        private val velocitiesHigh: Long = 0L,
        val presentationNs: Long = 0L
    ) {
        fun velocityAt(pad: Int): Int {
            require(pad in 0..15)
            val packed = if (pad < 8) velocitiesLow else velocitiesHigh
            return ((packed ushr ((pad % 8) * 8)) and 0x7f).toInt()
        }
    }
    private val grooveEvents = Channel<PlayedGrooveStep>(128)
    private val nativeGrooveEvents = LongArray(128 * GROOVE_EVENT_WORDS)
    private var droppedGrooveEvents = 0L
    val grooveEvent = grooveEvents.receiveAsFlow()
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
        if (result != 0) publishError("Audio stream error $result; retrying")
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
        requestedGroove?.clearRetry()
        needsGrooveInstall = requestedGroove != null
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
            if (needsGrooveInstall) installGroove()
            if (sequencePanelOpen) {
                val position = NativeAudio.sequencePosition(handle)
                _sequencePosition.value = SequencePosition(position ushr NativeAudio.SEQUENCE_TICK_BITS,
                    (position and ((1L shl NativeAudio.SEQUENCE_TICK_BITS) - 1)).toInt())
            }
            val peak = NativeAudio.peak(handle).let { if (it.isFinite()) it else 0f }
            meterEnvelope = max(peak, meterEnvelope * .89f).coerceIn(0f, 1f)
            _peakBars.value = (meterEnvelope * 8f).toInt()
            val requestId = requestedGroove?.id
            if (requestId != null) {
                val count = NativeAudio.drainGrooveEvents(handle, nativeGrooveEvents)
                var firstFrame = 0L
                var firstPresentation = 0L
                var resolvedFirst = false
                for (i in 0 until count.coerceIn(0, nativeGrooveEvents.size / GROOVE_EVENT_WORDS)) {
                    val at = i * GROOVE_EVENT_WORDS
                    if (nativeGrooveEvents[at + 2] != requestId) continue
                    val word = nativeGrooveEvents[at + 1]
                    val frame = nativeGrooveEvents[at]
                    if (!resolvedFirst) {
                        firstFrame = frame
                        firstPresentation = NativeAudio.presentationTime(handle, firstFrame)
                        resolvedFirst = true
                    }
                    val presentation = if (firstPresentation > 0) {
                        firstPresentation + (frame - firstFrame) * 1_000_000_000L / DrumSynth.SAMPLE_RATE
                    } else 0L
                    val event = PlayedGrooveStep(frame, (word and 15).toInt(),
                        ((word ushr 4) and 0xffff).toInt(), (word ushr 20).toInt(),
                        nativeGrooveEvents[at + 3], nativeGrooveEvents[at + 4], presentation)
                    requestedGroove?.onTimedHit?.invoke(event)
                    if (grooveEvents.trySend(event).isFailure) droppedGrooveEvents++
                }
            }
            if (nextMetricsNs == 0L || now - nextMetricsNs >= 0L) {
                nextMetricsNs = now + TimeUnit.SECONDS.toNanos(1)
                applyDevice()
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
                    droppedCommands = metrics[2] + NativeAudio.grooveEventDrops(handle) + droppedGrooveEvents,
                    engineMode = engineMode
                )
                _performance.value = performance
            }
        }.onFailure { publishError("Audio control error: ${it.message}") }
        val active = requestedGroove != null || _sequencePosition.value.id != 0L || _peakBars.value > 0 ||
            (meterActiveUntilNs != 0L && now - meterActiveUntilNs < 0L)
        schedulePoll(if (active) 10 else 50)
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
        val stereo = pad.sequenceStereoPcm()
        val patch = if (stereo == null && !renderedOnly) {
            MalletPreviewSample.patch(pad) ?: FmPreviewSample.patch(pad) ?: VaPreviewSample.patch(pad) ?: HybridPreviewSample.patch(pad)
        } else null
        return PcmCacheKey(stereo ?: pad.pcm, DrumSynth.SAMPLE_RATE, patch, pad.renderRecipe.takeIf { patch != null },
            stereo = stereo != null, hat = pad.hatPriority(), expressive = pad.expressiveStrikes(), strike = pad.strikeFamily())
    }

    fun prepareKit(pads: List<KitPad>, selectedPadIndex: Int) = submit {
        val targets = pads.associateBy { sampleKey(it) }.filterKeys { it.patch != null }
        val grooveKeys = requestedGroove?.pads.orEmpty().mapTo(HashSet()) { sampleKey(it) }
        val expired = preparing.keys.filter { it !in targets && it !in grooveKeys }
        for (key in expired) preparing.remove(key)?.job?.cancel()
        targets.entries.firstOrNull { it.value.padIndex == selectedPadIndex }?.let {
            prepareSample(it.key, it.value)
        }
        for ((key, pad) in targets) prepareSample(key, pad, delayMs = 150L)
    }

    private fun prepareSample(key: PcmCacheKey, pad: KitPad, delayMs: Long = 0L) {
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
                val groove = requestedGroove
                if (groove?.waitingForAttacks == true) {
                    val keys = groove.pads.mapIndexedNotNull { index, pad ->
                        if (groove.usesPad(index)) sampleKey(pad) else null
                    }
                    if (keys.none { it in preparing } && keys.any { it in prepared }) needsGrooveInstall = true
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
    fun updateGroove(
        pads: List<KitPad>,
        pattern: GroovePattern,
        bpm: Int,
        onTimedHit: (PlayedGrooveStep) -> Unit = {},
        onFailure: (String) -> Unit = {}
    ) {
        submit(onUnavailable = { onFailure("Audio engine unavailable") }) {
            val request = Request(++nextGrooveId, pads,
                pattern, GrooveTempo.clamp(bpm), onTimedHit, onFailure)
            requestedGroove = request
            pads.take(16).forEachIndexed { index, pad ->
                if (request.usesPad(index)) prepareSample(sampleKey(pad), pad)
            }
            needsGrooveInstall = true
            while (grooveEvents.tryReceive().isSuccess) Unit
            schedulePoll(0)
        }
    }
    private fun installGroove() {
        val request = requestedGroove ?: run {
            needsGrooveInstall = false
            return
        }
        ensureEngineActiveForNativePlay()
        val now = System.nanoTime()
        if (request.nextAttemptNs?.let { now - it < 0 } == true) return
        val ids = LongArray(16); val groups = IntArray(16)
        try {
            val pads = request.pads.take(16)
            val sampleKeys = pads.asSequence()
                .filter { it.pcm.isNotEmpty() }
                .map { sampleKey(it) }.toSet()
            val bytes = sampleKeys.sumOf { key ->
                val extra = when (val patch = key.patch) {
                    is MalletBarPatch -> MalletPreviewSample.extraFrames(key.pcm.size, patch)
                    is FmDrumPatch -> FmPreviewSample.attackFrames(key.pcm.size) * FmPreviewSample.VARIANTS
                    is DrumPatch -> VaPreviewSample.attackFrames(key.pcm.size) * VaPreviewSample.VARIANTS
                    is HybridDrumPatch -> HybridPreviewSample.attackFrames(key.pcm.size) * HybridPreviewSample.VARIANTS
                    else -> 0
                }
                (key.pcm.size + extra) * 4L
            }
            require(bytes <= maxCacheBytes) { "Groove exceeds audio sample budget" }
            var waitingForAttacks = false
            pads.forEachIndexed { i, pad ->
                groups[i] = pad.muteGroup
                if (pad.pcm.isNotEmpty()) {
                    val used = request.usesPad(i)
                    ids[i] = sample(pad.pcm, reserved = sampleKeys, pad = pad, prioritizeAttacks = used)
                    waitingForAttacks = waitingForAttacks || (used && sampleKey(pad) in preparing)
                }
            }
            val installed = NativeAudio.groove(handle, request.id, ids, groups, request.masks,
                request.bpm.toFloat(), request.pattern.swingPercent.toFloat(),
                CaribbeanGrooves.previewVelocities(request.pattern),
                CaribbeanGrooves.previewDelays(request.pattern))
            if (installed) {
                request.clearRetry()
                request.waitingForAttacks = waitingForAttacks
                needsGrooveInstall = false
            } else {
                deferGrooveInstall(request, "Audio command queue full; groove installation failed")
            }
        } catch (_: NativeSampleLoadException) {
            if (!request.reclaiming) {
                request.reclaiming = true
                NativeAudio.stopGrooveForReload(handle)
            }
            deferGrooveInstall(request, "Groove samples could not be loaded into the audio engine")
        } catch (e: Exception) {
            failGrooveInstall(request, e.message ?: "Groove sample load failed")
        } catch (_: OutOfMemoryError) {
            failGrooveInstall(request, "Not enough memory to install the groove")
        }
    }

    private fun deferGrooveInstall(request: Request, message: String) {
        val now = System.nanoTime()
        val started = request.retryStartedNs ?: now.also { request.retryStartedNs = it }
        if (now - started >= GROOVE_RETRY_LIMIT_NS) {
            failGrooveInstall(request, message)
        } else {
            request.nextAttemptNs = now + GROOVE_RETRY_DELAY_NS
        }
    }

    private fun failGrooveInstall(request: Request, message: String) {
        clearGroove()
        publishError(message)
        request.onFailure(message)
    }

    private fun clearGroove() {
        requestedGroove = null
        needsGrooveInstall = false
        accepted(NativeAudio.command(handle, 1))
        NativeAudio.drainGrooveEvents(handle, nativeGrooveEvents)
        while (grooveEvents.tryReceive().isSuccess) Unit
    }
    fun stopGroove() = submit { clearGroove() }

    fun setSequencePanelOpen(open: Boolean) = submit {
        sequencePanelOpen = open
        if (open) {
            schedulePoll(0)
        } else {
            _sequencePosition.value = SequencePosition()
        }
    }

    fun setSequenceMix(gains: FloatArray) = submit {
        NativeAudio.sequenceMix(handle, gains)
    }

    fun setSequenceMetronome(level: Int) = submit {
        NativeAudio.sequenceMetronome(handle, level)
    }

    fun captureSequence(timeNs: Long, trace: LongArray? = null, onPosition: (SequencePosition?) -> Unit) =
        submit(onUnavailable = { onPosition(null) }) {
            val position = try {
                NativeAudio.sequenceCapture(handle, timeNs, trace)
            } catch (error: Exception) {
                onPosition(null)
                throw error
            }
            onPosition(if (position == 0L) null else SequencePosition(position ushr NativeAudio.SEQUENCE_TICK_BITS,
                (position and ((1L shl NativeAudio.SEQUENCE_TICK_BITS) - 1)).toInt()))
        }

    fun cancelSequence(address: SeqAddress, through: Long) {
        // Publish the native cutoff without waiting behind sample preparation on the worker.
        synchronized(handleLifetime) {
            if (!released.get() && handle != 0L) NativeAudio.cancelSequence(handle, address.index, through)
        }
        submit { schedulePoll(0) }
    }

    fun stopSequence() = submit {
        NativeAudio.stopSequence(handle)
        _sequencePosition.value = SequencePosition()
        schedulePoll(0)
    }

    fun playSequencePad(address: SeqAddress, pad: KitPad, velocity: Int) = submit {
        if (!foreground || !sequencePanelOpen || pad.pcm.isEmpty()) return@submit
        ensureEngineActiveForNativePlay()
        val id = sample(pad.pcm, pad = pad, renderedOnly = true)
        accepted(NativeAudio.playSeqPad(handle, id, pad.muteGroup, address.index, velocity.coerceIn(1, 127) / 127f))
        wakeMeter(pad.pcm.size)
    }

    fun playSequence(
        requestId: Long,
        slot: Int,
        pattern: SeqPattern,
        resolveSound: (SeqAddress) -> KitPad?,
        immediate: Boolean,
        countInBars: Int,
        countInVolume: Int,
        oneShot: Boolean,
        afterId: Long,
        onQueued: (Int) -> Unit,
        onFailure: (String) -> Unit
    ) = submit(onUnavailable = { onFailure("Audio engine unavailable") }) {
        if (!foreground || !sequencePanelOpen) {
            onFailure("Sequencer audio inactive")
            return@submit
        }
        ensureEngineActiveForNativePlay()
        try {
            val timeline = pattern.loopTimeline()
            val used = timeline.mapTo(LinkedHashSet()) { it.event.sound }
            val sounds = used.mapNotNull { address -> resolveSound(address)?.let { address to it } }.toMap()
            require(sounds.isNotEmpty() || used.isEmpty()) { "PATTERN SOUNDS ARE MISSING FROM [PADS]" }
            val hits = timeline.filter { it.event.sound in sounds }
            val keys = sounds.values.mapTo(HashSet()) { sampleKey(it, renderedOnly = true) }
            require(keys.sumOf { it.pcm.size * 4L } <= maxCacheBytes) { "Pattern exceeds audio sample budget" }
            val ids = LongArray(SEQ_TRACKS)
            val groups = IntArray(SEQ_TRACKS)
            for ((address, pad) in sounds) {
                ids[address.index] = sample(pad.pcm, reserved = keys, pad = pad, renderedOnly = true)
                groups[address.index] = pad.muteGroup
            }
            val words = hits.nativeSequenceWords()
            check(NativeAudio.sequence(handle, requestId, slot, pattern.bpm, pattern.loopLengthTicks, pattern.beats,
                ids, groups, words, immediate, countInBars, countInVolume, oneShot, afterId)) {
                "Audio engine could not queue the pattern"
            }
            requestedGroove = null
            needsGrooveInstall = false
            while (grooveEvents.tryReceive().isSuccess) Unit
            schedulePoll(0)
            onQueued(used.size - sounds.size)
        } catch (_: NativeSampleLoadException) {
            onFailure("Pattern could not fit in the live audio cache")
        } catch (failure: Exception) {
            onFailure(failure.message ?: "Pattern playback failed")
        } catch (_: OutOfMemoryError) {
            onFailure("Not enough memory to prepare the pattern")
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
                if (handle != 0L) NativeAudio.suspend(handle, true)
                pendingPoll?.cancel(false)
                pendingPoll = null
                meterActiveUntilNs = 0L
                meterEnvelope = 0f
                _peakBars.value = 0
                _sequencePosition.value = SequencePosition()
                while (grooveEvents.tryReceive().isSuccess) Unit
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
        grooveEvents.close()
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
                requestedGroove = null
                _peakBars.value = 0
            }
        }
        worker.shutdown()
        runCatching { worker.awaitTermination(500, java.util.concurrent.TimeUnit.MILLISECONDS) }
    }
}
