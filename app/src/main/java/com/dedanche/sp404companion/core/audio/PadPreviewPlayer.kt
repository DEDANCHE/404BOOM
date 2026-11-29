package com.dedanche.sp404companion.core.audio

import android.app.Activity
import android.app.Application
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections
import java.util.IdentityHashMap
import java.util.LinkedHashMap
import java.util.concurrent.RejectedExecutionException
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
class PadPreviewPlayer(private val scope: CoroutineScope, context: Context? = null) {
    private companion object {
        const val GROOVE_EVENT_WORDS = 5
        val GROOVE_RETRY_DELAY_NS = TimeUnit.MILLISECONDS.toNanos(40)
        val GROOVE_RETRY_LIMIT_NS = TimeUnit.SECONDS.toNanos(2)
    }

    private val application = context?.applicationContext as? Application
    private val manager = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val worker = ScheduledThreadPoolExecutor(1) { task -> Thread(task, "404BOOM audio control").apply { isDaemon = true } }
    private val released = AtomicBoolean(false)
    private var handle = 0L
    @Volatile private var foreground = true
    private var serviceRetry = 0
    private var poll = 0
    private val maxCacheBytes = 32L * 1024 * 1024
    private val maxNativeFrames = DrumSynth.SAMPLE_RATE * 30
    private class PcmCacheKey(
        val pcm: ShortArray, val sampleRate: Int, val patch: Any? = null, val recipe: PadRenderRecipe? = null
    ) {
        override fun equals(other: Any?): Boolean =
            other is PcmCacheKey && pcm === other.pcm && sampleRate == other.sampleRate && patch == other.patch && recipe == other.recipe
        override fun hashCode(): Int = 31 * (31 * (31 * System.identityHashCode(pcm) + sampleRate) + patch.hashCode()) + recipe.hashCode()
    }
    private data class CachedSample(val id: Long, val bytes: Long, val hasFmAttacks: Boolean = false)
    private var cacheBytes = 0L
    private val cache = LinkedHashMap<PcmCacheKey, CachedSample>(16, .75f, true)
    private val fmPreparationSlots = Semaphore(2)
    private val fmPreparing = LinkedHashMap<PcmCacheKey, Job>()
    private val fmPrepared = LinkedHashMap<PcmCacheKey, FmPreviewSample>(16, .75f, true)
    private class NativeSampleLoadException : IllegalStateException("Audio sample exceeds engine limits")
    private class Request(
        val id: Long,
        val pads: List<KitPad>,
        val pattern: GroovePattern,
        val bpm: Int,
        val onFailure: (String) -> Unit
    ) {
        var retryStartedNs: Long? = null
        var nextAttemptNs: Long? = null
        var reclaiming = false
        var waitingForFmAttacks = false

        fun clearRetry() {
            retryStartedNs = null
            nextAttemptNs = null
            reclaiming = false
        }
    }
    private var nextGrooveId = 0L
    private var requestedGroove: Request? = null
    private var needsGrooveInstall = false
    private var performance = PreviewPerformance()
    private val _peakLevel = MutableStateFlow(0f)
    val peakLevel: StateFlow<Float> = _peakLevel.asStateFlow()
    data class PlayedGrooveStep(
        val frame: Long,
        val step: Int,
        val mask: Int,
        val bpm: Int,
        private val velocitiesLow: Long = 0L,
        private val velocitiesHigh: Long = 0L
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
        set(value) { field = value; submit { applyDevice() } }

    private val activeActivities = Collections.newSetFromMap(IdentityHashMap<Activity, Boolean>())
    private val lifecycle = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            val wasEmpty = activeActivities.isEmpty()
            activeActivities.add(activity)
            if (wasEmpty || !foreground) setForeground(true)
        }
        override fun onActivityResumed(activity: Activity) {
            if (activeActivities.add(activity) && !foreground) setForeground(true)
        }
        override fun onActivityStopped(activity: Activity) {
            activeActivities.remove(activity)
            if (activeActivities.isEmpty()) setForeground(false)
        }
        override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) {
            activeActivities.remove(activity)
            if (activeActivities.isEmpty()) setForeground(false)
        }
    }

    init {
        application?.registerActivityLifecycleCallbacks(lifecycle)
        worker.execute {
            try {
                handle = NativeAudio.create()
                if (handle == 0L) publishError("Audio engine allocation failed") else applyDevice()
            }
            catch (e: LinkageError) { publishError("Audio engine unavailable: ${e.message}") }
        }
        worker.scheduleAtFixedRate({
            if (!released.get() && handle != 0L && foreground) runCatching {
                if (serviceRetry-- <= 0) {
                    val result = NativeAudio.service(handle)
                    serviceRetry = if (result == 0) 0 else 50
                    if (result != 0) publishError("Audio stream error $result; retrying")
                    else if (performance.error?.startsWith("Audio stream error") == true) { performance = performance.copy(error = null); _performance.value = performance }
                }
                if (needsGrooveInstall) installGroove()
                val peak = NativeAudio.peak(handle).let { if (it.isFinite()) it else 0f }
                _peakLevel.value = max(peak, _peakLevel.value * .89f).coerceIn(0f, 1f)
                val count = NativeAudio.drainGrooveEvents(handle, nativeGrooveEvents)
                val requestId = requestedGroove?.id
                for (i in 0 until count.coerceIn(0, nativeGrooveEvents.size / GROOVE_EVENT_WORDS)) {
                    val at = i * GROOVE_EVENT_WORDS
                    if (nativeGrooveEvents[at + 2] != requestId) continue
                    val word = nativeGrooveEvents[at + 1]
                    val event = PlayedGrooveStep(nativeGrooveEvents[at], (word and 15).toInt(),
                        ((word ushr 4) and 0xffff).toInt(), (word ushr 20).toInt(),
                        nativeGrooveEvents[at + 3], nativeGrooveEvents[at + 4])
                    if (grooveEvents.trySend(event).isFailure) droppedGrooveEvents++
                }
                if (++poll % 100 == 0) {
                    applyDevice()
                    val metrics = NativeAudio.metrics(handle)
                    Log.d("404BOOM_AUDIO", "Oboe frames=" + metrics[0] + " xruns=" + metrics[1] + " dropped=" + metrics[2] +
                        " maxNs=" + metrics[3] + " callbacks=" + metrics[4] + " p99usUpper=" + metrics[5])
                    performance = performance.copy(bufferFrames = metrics[0].toInt(), underruns = metrics[1], droppedCommands = metrics[2] + NativeAudio.grooveEventDrops(handle) + droppedGrooveEvents)
                    _performance.value = performance
                }
            }.onFailure { publishError("Audio control error: ${it.message}") }
        }, 0, 10, TimeUnit.MILLISECONDS)
    }

    private fun submit(onUnavailable: (() -> Unit)? = null, block: () -> Unit) {
        if (released.get()) return
        try {
            worker.execute {
                if (!released.get()) {
                    if (handle == 0L) onUnavailable?.invoke()
                    else runCatching(block).onFailure { publishError(it.message ?: "Audio operation failed") }
                }
            }
        } catch (_: RejectedExecutionException) {
            // Shutdown raced with submit(); ignore safely.
        }
    }
    private fun publishError(message: String) { performance = performance.copy(error = message); _performance.value = performance }
    private fun accepted(ok: Boolean) { if (!ok) publishError("Audio command queue full; event skipped") }
    private fun sample(
        pcm: ShortArray, sampleRate: Int = DrumSynth.SAMPLE_RATE, reserved: Set<PcmCacheKey> = emptySet(), pad: KitPad? = null
    ): Long {
        require(sampleRate > 0) { "Invalid sample rate" }
        val key = pad?.let(::sampleKey) ?: PcmCacheKey(pcm, sampleRate)
        val fmPatch = key.patch as? FmDrumPatch
        val fm = if (fmPatch != null) fmPrepared[key] else null
        val cached = cache[key]
        if (fmPatch != null && fm == null && cached?.hasFmAttacks != true && pad != null) prepareFm(key, pad)
        if (cached != null && (fm == null || cached.hasFmAttacks)) return cached.id
        val sourceLimit = ((maxNativeFrames.toLong() * sampleRate + DrumSynth.SAMPLE_RATE - 1) / DrumSynth.SAMPLE_RATE).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
        val bounded = if (pcm.size > sourceLimit) pcm.copyOf(sourceLimit) else pcm
        val resampled = if (sampleRate != DrumSynth.SAMPLE_RATE) {
            AudioDecoder.resampleLinear(bounded, 1, sampleRate, DrumSynth.SAMPLE_RATE)
        } else bounded
        val loadPcm = if (resampled.size > maxNativeFrames) resampled.copyOf(maxNativeFrames) else resampled
        val mallet = pad?.let(MalletPreviewSample::build)
        val bytes = ((mallet?.pcm?.size ?: loadPcm.size) + (mallet?.attacks?.size ?: fm?.attacks?.size ?: 0)) * 4L
        while (cache.isNotEmpty() && (cacheBytes + bytes - (cached?.bytes ?: 0L) > maxCacheBytes || (cached == null && cache.size >= 128))) {
            val oldest = checkNotNull(cache.entries.firstOrNull { it.key != key && it.key !in reserved }) {
                "Groove exceeds audio sample budget"
            }
            NativeAudio.retire(handle, oldest.value.id); cacheBytes -= oldest.value.bytes; cache.remove(oldest.key)
        }
        val id = when {
            mallet != null -> NativeAudio.loadMallet(
                handle, mallet.pcm, mallet.attacks, mallet.attackFrames,
                mallet.tubeHz, mallet.motorHz, mallet.motorDepth
            )
            fmPatch != null -> NativeAudio.loadFm(handle, loadPcm, fm?.attacks, fm?.frames ?: 0, FmPreviewSample.choke(fmPatch))
            else -> NativeAudio.load(handle, loadPcm)
        }
        if (id == 0L) return cached?.id ?: throw NativeSampleLoadException()
        if (cached != null) NativeAudio.retire(handle, cached.id)
        if (fm != null) fmPrepared.remove(key)
        cache[key] = CachedSample(id, bytes, hasFmAttacks = fm != null)
        cacheBytes += bytes - (cached?.bytes ?: 0L)
        return id
    }
    private fun sampleKey(pad: KitPad): PcmCacheKey {
        val patch = MalletPreviewSample.patch(pad) ?: FmPreviewSample.patch(pad)
        return PcmCacheKey(pad.pcm, DrumSynth.SAMPLE_RATE, patch, pad.renderRecipe.takeIf { patch != null })
    }

    internal fun prepareFmKit(pads: List<KitPad>) = submit {
        val targets = pads.filter { FmPreviewSample.patch(it) != null }.associateBy(::sampleKey)
        val grooveKeys = requestedGroove?.pads.orEmpty().mapTo(HashSet(), ::sampleKey)
        val expired = fmPreparing.keys.filter { it !in targets && it !in grooveKeys }
        for (key in expired) fmPreparing.remove(key)?.cancel()
        for ((key, pad) in targets) prepareFm(key, pad)
    }

    private fun prepareFm(key: PcmCacheKey, pad: KitPad) {
        if (FmPreviewSample.attackFrames(pad.pcm.size) < 32 || cache[key]?.hasFmAttacks == true ||
            key in fmPrepared || key in fmPreparing || fmPreparing.size >= 32
        ) return
        fmPreparing[key] = scope.launch(Dispatchers.Default) {
            val job = checkNotNull(coroutineContext[Job])
            val result = fmPreparationSlots.withPermit {
                runCatching { FmPreviewSample.build(pad) { ensureActive() } }
            }
            submit {
                if (fmPreparing[key] !== job) return@submit
                fmPreparing.remove(key)
                result.getOrNull()?.let { sample ->
                    fmPrepared[key] = sample
                    while (fmPrepared.size > 32) fmPrepared.remove(fmPrepared.keys.first())
                }
                val groove = requestedGroove
                if (groove?.waitingForFmAttacks == true) {
                    val keys = groove.pads.map(::sampleKey)
                    if (keys.none { it in fmPreparing } && keys.any { it in fmPrepared }) needsGrooveInstall = true
                }
            }
        }
    }

    fun toggleMalletPedal() {
        submit {
            val open = !performance.malletPedalOpen
            val applied = NativeAudio.malletPedal(handle, open)
            accepted(applied)
            if (applied) {
                performance = performance.copy(malletPedalOpen = open)
                _performance.value = performance
            }
        }
    }

    fun play(pcm: ShortArray, muteGroup: Int = 0, sampleRate: Int = DrumSynth.SAMPLE_RATE) {
        if (pcm.isEmpty()) return
        submit {
            if (!foreground) return@submit
            accepted(NativeAudio.play(handle, sample(pcm, sampleRate), muteGroup, 0, 1f))
        }
    }
    fun playPad(pad: KitPad, token: Int = pad.padIndex, allowLive: Boolean = true, velocity: Int = 127) {
        submit {
            if (!foreground) return@submit
            if (performance.live808 && allowLive && pad.sub808Patch != null) {
                val patch = pad.sub808Patch
                accepted(NativeAudio.note(handle, patch.liveValues(), patch.rootNote, token, 1f, performance.legato, performance.hold, 0))
            } else if (pad.pcm.isNotEmpty() && velocity > 0) {
                accepted(NativeAudio.play(handle, sample(pad.pcm, pad = pad), pad.muteGroup, 0, velocity.coerceAtMost(127) / 127f))
            }
        }
    }
    fun noteOff(token: Int) { submit { if (performance.hold) accepted(NativeAudio.command(handle, 2, token)) } }
    fun setMacroFilter(mode: Int, cutoffHz: Float, resonanceQ: Float = 1.2f) {
        submit { accepted(NativeAudio.macroFilter(handle, mode, cutoffHz, resonanceQ)) }
    }
    fun setPerformance(live808: Boolean? = null, legato: Boolean? = null, hold: Boolean? = null) {
        submit {
            performance = performance.copy(live808 = live808 ?: performance.live808, legato = legato ?: performance.legato, hold = hold ?: performance.hold)
            _performance.value = performance
            accepted(NativeAudio.command(handle, 0, -1)); needsGrooveInstall = requestedGroove != null
        }
    }
    fun updateGroove(
        pads: List<KitPad>,
        pattern: GroovePattern,
        bpm: Int,
        allowLive: Boolean = true,
        onFailure: (String) -> Unit = {}
    ) {
        submit(onUnavailable = { onFailure("Audio engine unavailable") }) {
            requestedGroove = Request(++nextGrooveId, if (allowLive) pads else pads.map { it.copy(sub808Patch = null) },
                pattern, bpm, onFailure)
            needsGrooveInstall = true
            while (grooveEvents.tryReceive().isSuccess) Unit
        }
    }
    private fun installGroove() {
        val request = requestedGroove ?: run {
            needsGrooveInstall = false
            return
        }
        val now = System.nanoTime()
        if (request.nextAttemptNs?.let { now - it < 0 } == true) return
        val ids = LongArray(16); val groups = IntArray(16); val notes = IntArray(16) { -1 }; val values = FloatArray(640)
        try {
            val pads = request.pads.take(16)
            val sampleKeys = pads.asSequence()
                .filter { it.pcm.isNotEmpty() && !(performance.live808 && it.sub808Patch != null) }
                .map(::sampleKey).toSet()
            val bytes = sampleKeys.sumOf { key ->
                val extra = when (val patch = key.patch) {
                    is MalletBarPatch -> MalletPreviewSample.extraFrames(key.pcm.size, patch)
                    is FmDrumPatch -> FmPreviewSample.attackFrames(key.pcm.size) * FmPreviewSample.VARIANTS
                    else -> 0
                }
                (minOf(key.pcm.size, maxNativeFrames) + extra) * 4L
            }
            require(bytes <= maxCacheBytes) { "Groove exceeds audio sample budget" }
            var waitingForFmAttacks = false
            pads.forEachIndexed { i, pad ->
                groups[i] = pad.muteGroup
                val bass = pad.sub808Patch
                if (performance.live808 && bass != null) {
                    notes[i] = bass.rootNote; bass.liveValues().copyInto(values, i * 40)
                } else if (pad.pcm.isNotEmpty()) {
                    ids[i] = sample(pad.pcm, reserved = sampleKeys, pad = pad)
                    waitingForFmAttacks = waitingForFmAttacks || sampleKey(pad) in fmPreparing
                }
            }
            val masks = CaribbeanGrooves.previewMasks(request.pattern)
            val installed = NativeAudio.groove(handle, request.id, ids, groups, masks,
                request.bpm.toFloat(), request.pattern.swingPercent.toFloat(), values, notes,
                performance.legato, CaribbeanGrooves.previewVelocities(request.pattern),
                CaribbeanGrooves.previewDelays(request.pattern))
            if (installed) {
                request.clearRetry()
                request.waitingForFmAttacks = waitingForFmAttacks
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
        accepted(NativeAudio.command(handle, 1, -1))
        NativeAudio.drainGrooveEvents(handle, nativeGrooveEvents)
        while (grooveEvents.tryReceive().isSuccess) Unit
    }
    fun stopGroove() = submit { clearGroove() }
    fun releaseAll() { submit { accepted(NativeAudio.command(handle, 0, -1)) } }
    private fun setForeground(value: Boolean) {
        submit {
            foreground = value; NativeAudio.suspend(handle, !value)
            if (value) {
                serviceRetry = 0
                requestedGroove?.clearRetry()
                needsGrooveInstall = requestedGroove != null
            }
            else {
                _peakLevel.value = 0f
                while (grooveEvents.tryReceive().isSuccess) Unit
            }
        }
    }
    private fun applyDevice() {
        val outputs = manager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
        val preferred = if (routingMode == PreviewAudioRouting.SYSTEM_USB) null else {
            val types = intArrayOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
            types.asSequence().mapNotNull { type -> outputs.firstOrNull { it.type == type } }.firstOrNull()
        }
        NativeAudio.device(handle, preferred?.id ?: 0)
    }
    fun shutdown() {
        if (!released.compareAndSet(false, true)) return
        application?.unregisterActivityLifecycleCallbacks(lifecycle)
        grooveEvents.close()
        worker.execute {
            try {
                if (handle != 0L) NativeAudio.destroy(handle)
            } finally {
                handle = 0L
                cache.clear()
                fmPreparing.values.forEach { it.cancel() }
                fmPreparing.clear()
                fmPrepared.clear()
                cacheBytes = 0L
                requestedGroove = null
                _peakLevel.value = 0f
            }
        }
        worker.shutdown()
        runCatching { worker.awaitTermination(500, java.util.concurrent.TimeUnit.MILLISECONDS) }
    }
}
