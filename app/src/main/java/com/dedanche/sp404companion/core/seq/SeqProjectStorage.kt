package com.dedanche.sp404companion.core.seq

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.util.StringTokenizer
import java.util.WeakHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Project metadata lives separately from the collector's audio. */
internal class SeqProjectStorage(
    private val prefs: SharedPreferences,
    private val warn: (String, Throwable?) -> Unit = { message, error -> Log.w("SeqProjectStorage", message, error) }
) {
    constructor(context: Context) : this(context.getSharedPreferences("seq_project_v1", Context.MODE_PRIVATE))

    private class PatternWrite(val pattern: SeqPattern?)
    private class MetadataWrite(val value: Any?)

    private class ProjectWrites {
        val pending = mutableMapOf<SeqAddress, PatternWrite>()
        val metadata = mutableMapOf<String, MetadataWrite>()
        val failed = MutableStateFlow(false)
        var scheduled = false
        var retryDelayMs = 1_000L
    }

    private companion object {
        val writer = Executors.newSingleThreadScheduledExecutor()
        val writesByPrefs = WeakHashMap<SharedPreferences, ProjectWrites>()
    }

    private val writes = synchronized(writesByPrefs) { writesByPrefs.getOrPut(prefs, ::ProjectWrites) }
    val projectSaveFailed = writes.failed.asStateFlow()

    // A recreated session reads after the previous session's already queued edits.
    fun load(): SeqProject = writer.submit<SeqProject>(::readProject).get()

    private fun readProject(): SeqProject {
        val values = mutableMapOf<String, Any?>().apply { putAll(prefs.all) }
        val pendingPatterns = synchronized(writes) {
            for ((key, write) in writes.metadata) {
                if (write.value == null) values.remove(key) else values[key] = write.value
            }
            writes.pending.toMap()
        }
        val patterns = mutableMapOf<SeqAddress, SeqPattern>()
        val mix = mutableMapOf<SeqAddress, SeqMix>()
        for (bank in 0 until SEQ_BANKS) for (pad in 0 until SEQ_PADS) {
            val address = SeqAddress(bank, pad)
            (values["pattern_${address.index}"] as? String)?.let { raw ->
                val decoded = decodePattern(raw)
                if (decoded != null) patterns[address] = decoded
                else Log.w("SeqProjectStorage", "Skipped unreadable pattern at ${address.index}")
            }
            (values["mix_${address.index}"] as? Int)?.let {
                val current = (it and 512) != 0
                val pan = values["pan_${address.index}"] as? Int ?: 0
                val level = it and 127
                mix[address] = SeqMix(
                    if (current) level else (level.coerceAtMost(100) * 127 + 50) / 100,
                    (it and 128) != 0,
                    (if (current) pan else pan / 2).coerceIn(-50, 50)
                )
            }
        }
        val protection = values["protected_banks"] as? Int ?: 0
        val protectedBanks = (0 until SEQ_BANKS).filterTo(mutableSetOf()) { protection and (1 shl it) != 0 }
        val chains = buildMap {
            for (index in 0 until SEQ_CHAIN_LIMIT) {
                val fields = (values["chain_$index"] as? String)?.split(',') ?: continue
                if (fields.size !in 1..(SEQ_CHAIN_LIMIT + 1)) continue
                val repeat = SeqChainRepeat.entries.firstOrNull { it.name == fields.first() } ?: continue
                val addresses = fields.drop(1).mapNotNull { field ->
                    field.toIntOrNull()?.takeIf { it in 0 until SEQ_TRACKS }
                        ?.let { SeqAddress(it / SEQ_PADS, it % SEQ_PADS) }
                }
                if (addresses.size == fields.size - 1) put(index, SeqPatternChain(addresses, repeat))
            }
        }
        val soundBanks = buildMap {
            for (bank in 0 until SEQ_BANKS) {
                val collector = (values["sound_bank_$bank"] as? Int)?.takeIf { it >= 0 } ?: continue
                if (collector != bank) put(bank, collector)
            }
        }
        for ((address, write) in pendingPatterns) {
            val pattern = write.pattern
            if (pattern == null) patterns.remove(address) else patterns[address] = pattern
        }
        return SeqProject(patterns, mix, protectedBanks, chains, soundBanks)
    }

    fun savePattern(address: SeqAddress, pattern: SeqPattern?) = savePatterns(mapOf(address to pattern))

    fun savePatterns(patterns: Map<SeqAddress, SeqPattern?>) {
        if (patterns.isEmpty()) return
        synchronized(writes) {
            for ((address, pattern) in patterns) writes.pending[address] = PatternWrite(pattern)
            scheduleWrite()
        }
    }

    private fun saveMetadata(vararg entries: Pair<String, Any?>) {
        synchronized(writes) {
            for ((key, value) in entries) writes.metadata[key] = MetadataWrite(value)
            scheduleWrite()
        }
    }

    // Called with the project write lock held.
    private fun scheduleWrite() {
        if (writes.scheduled) return
        writes.scheduled = true
        writer.execute(::writePending)
    }

    private fun writePending() {
        val (batch, metadata) = synchronized(writes) { writes.pending.toMap() to writes.metadata.toMap() }
        val saved = try {
            val editor = prefs.edit()
            for ((address, write) in batch) {
                val key = "pattern_${address.index}"
                val pattern = write.pattern
                if (pattern == null) editor.remove(key) else editor.putString(key, encodePattern(pattern))
            }
            for ((key, write) in metadata) {
                when (val value = write.value) {
                    null -> editor.remove(key)
                    is Int -> editor.putInt(key, value)
                    is String -> editor.putString(key, value)
                    else -> error("Unsupported project preference: $key")
                }
            }
            editor.commit()
        } catch (error: Exception) {
            warn("Could not write sequencer project", error)
            false
        }
        synchronized(writes) {
            if (saved) {
                for ((address, write) in batch) {
                    if (writes.pending[address] === write) writes.pending.remove(address)
                }
                for ((key, write) in metadata) {
                    if (writes.metadata[key] === write) writes.metadata.remove(key)
                }
                writes.retryDelayMs = 1_000L
                writes.failed.value = false
                writes.scheduled = false
                if (writes.pending.isNotEmpty() || writes.metadata.isNotEmpty()) scheduleWrite()
            } else {
                if (!writes.failed.value) warn("Sequencer project save failed; retrying", null)
                writes.failed.value = true
                writer.schedule(Runnable(::writePending), writes.retryDelayMs, TimeUnit.MILLISECONDS)
                writes.retryDelayMs = (writes.retryDelayMs * 2).coerceAtMost(8_000L)
            }
        }
    }

    fun saveSoundBank(bank: Int, collector: Int) {
        if (bank !in 0 until SEQ_BANKS) return
        saveMetadata("sound_bank_$bank" to collector.takeIf { it >= 0 && it != bank })
    }

    fun saveChain(index: Int, chain: SeqPatternChain) {
        if (index !in 0 until SEQ_CHAIN_LIMIT) return
        val bounded = chain.slots.take(SEQ_CHAIN_LIMIT).map { it.index.toString() }
        saveMetadata("chain_$index" to (listOf(chain.repeat.name) + bounded).joinToString(","))
    }

    fun saveBankProtection(banks: Set<Int>) {
        val mask = banks.filter { it in 0 until SEQ_BANKS }.fold(0) { result, bank -> result or (1 shl bank) }
        saveMetadata("protected_banks" to mask)
    }

    fun saveMix(address: SeqAddress, mix: SeqMix) {
        val packed = if (mix == SeqMix()) null else 512 or mix.level.coerceIn(0, 127) or (if (mix.muted) 128 else 0)
        saveMetadata("mix_${address.index}" to packed, "pan_${address.index}" to mix.pan.takeIf { it != 0 })
    }

    private fun encodePattern(pattern: SeqPattern): String = buildString {
        val native = pattern.binMeterCode != null || pattern.events.any { it.nativeNote != null }
        append(if (native) "5|" else "3|").append(pattern.bpm).append(',').append(pattern.swing).append(',')
        append(pattern.beats).append(',').append(pattern.bars).append(',')
        append(pattern.loopStartBar).append(',').append(pattern.loopBars)
        if (native) append(',').append(pattern.binMeterCode ?: -1)
        for (event in pattern.events) {
            append(',').append(event.tick).append(',').append(event.sound.index)
            append(',').append(event.velocity).append(',').append(event.duration)
            append(',').append(event.pitch).append(',').append(event.offset)
            append(',').append(event.shuffleGrid).append(',').append(if (event.gate) 1 else 0)
            if (native) {
                val note = event.nativeNote
                append(',').append(note?.pitchCode ?: -1).append(',').append(note?.offVelocity ?: 0)
                    .append(',').append(note?.flags ?: 0)
            }
        }
    }

    private fun decodePattern(encoded: String): SeqPattern? {
        val version5 = encoded.startsWith("5|")
        val hasNativeMetadata = version5 || encoded.startsWith("4|")
        val version3 = hasNativeMetadata || encoded.startsWith("3|")
        val version2 = version3 || encoded.startsWith("2|")
        val tokens = StringTokenizer(if (version2) encoded.substring(2) else encoded, ",")
        fun nextInt(): Int? = if (tokens.hasMoreTokens()) tokens.nextToken().toIntOrNull() else null
        val bpm = nextInt()?.takeIf { it in 40..200 } ?: return null
        val swing = nextInt()?.takeIf { it in -50..50 } ?: return null
        val beats = nextInt()?.takeIf { it in 1..7 } ?: return null
        val bars = nextInt()?.takeIf { it in 1..64 } ?: return null
        val loopStart = if (version3) nextInt()?.takeIf { it in 0 until bars } ?: return null else 0
        val loopBars = if (version3) nextInt()?.takeIf { it in 0..bars - loopStart } ?: return null else 0
        if (loopBars == 0 && loopStart != 0) return null
        val meterCode = if (hasNativeMetadata) nextInt()?.takeIf { it in -1..255 } ?: return null else -1
        val pattern = SeqPattern(bpm, swing, beats, bars, loopStartBar = loopStart, loopBars = loopBars,
            binMeterCode = meterCode.takeIf { it >= 0 })
        val events = ArrayList<SeqEvent>()
        val used = HashSet<SeqEvent>()
        while (tokens.hasMoreTokens()) {
            if (events.size >= SEQ_MAX_EVENTS) return null
            val tick = nextInt()?.takeIf { it in 0 until pattern.lengthTicks && (version2 || it % SEQ_STEP == 0) } ?: return null
            val sound = nextInt()?.takeIf { it in 0 until SEQ_BANKS * SEQ_PADS } ?: return null
            val velocity = nextInt()?.takeIf { it in (if (version2) 0 else 1)..127 } ?: return null
            val duration = nextInt()?.takeIf { it in 1..64 * 7 * SEQ_TICKS_PER_BEAT } ?: return null
            val address = SeqAddress(sound / SEQ_PADS, sound % SEQ_PADS)
            val event = if (version2) {
                val pitch = nextInt()?.takeIf { it in -12..12 } ?: return null
                val offset = nextInt()?.takeIf { it in -216000..216000 } ?: return null
                val grid = nextInt()?.takeIf { it == 0 || it == SEQ_STEP || it == SEQ_STEP * 2 } ?: return null
                val gate = nextInt()?.takeIf { it in 0..1 } ?: return null
                val native = if (hasNativeMetadata) {
                    val code = nextInt()?.takeIf { it == -1 || it in 0..255 } ?: return null
                    val off = nextInt()?.takeIf { it in 0..127 } ?: return null
                    val flags = nextInt()?.takeIf { it in 0..240 && it % 16 == 0 } ?: return null
                    if (code < 0) null else SeqNativeNote(code, off, flags)
                } else null
                // Version 4 used the raw inclusive BIN gate for imported notes.
                val length = if (!version5 && native != null && gate == 1 && duration in 1..0xffff) {
                    duration + 1
                } else duration
                SeqEvent(tick, address, velocity, length, pitch, offset, grid, gate == 1, native)
            } else SeqEvent(tick, address, velocity, duration)
            if (!used.add(event)) return null
            events += event
        }
        return pattern.copy(events = events)
    }
}
