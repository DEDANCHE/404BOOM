package com.dedanche.sp404companion.core.trxs

const val BLOCK_SIZE = 131072 // 128 KB per Roland sample flash block

enum class MachineType(val displayName: String, val extension: String, val padCount: Int) {
    TR_8S("TR-8S", ".t8k", 11),
    TR_6S("TR-6S", ".t6k", 6);

    companion object {
        fun fromString(str: String): MachineType {
            return if (str.contains("6", ignoreCase = true)) TR_6S else TR_8S
        }
    }
}

data class PadSlot(
    val index: Int,
    val padId: String,
    var name: String = "",
    var audio: ShortArray? = null,
    var sampleRate: Int = 44100,
    var channels: Int = 1,
    var category: Int = 0,
    var romToneId: Int? = null,
    var color: Int = 0,
    var level: Int = 100,
    var pan: Int = 64,
    var tune: Int = 0,
    var decay: Int = 64
) {
    val isUserSample: Boolean get() = audio != null && audio!!.isNotEmpty()
    val frameCount: Int get() = if (isUserSample) audio!!.size / channels.coerceAtLeast(1) else 0
    val durationSeconds: Float get() = if (isUserSample && sampleRate > 0) frameCount.toFloat() / sampleRate else 0f

    val allocatedBytes: Int
        get() {
            if (!isUserSample) return 0
            val raw = frameCount * channels.coerceAtLeast(1) * 2
            if (raw <= 0) return 0
            return ((raw + BLOCK_SIZE - 1) / BLOCK_SIZE) * BLOCK_SIZE
        }

    val allocatedBlocks: Int get() = allocatedBytes / BLOCK_SIZE

    fun deepCopy(): PadSlot = copy(audio = audio?.clone())

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as PadSlot
        return index == other.index && padId == other.padId && name == other.name &&
                sampleRate == other.sampleRate && channels == other.channels &&
                category == other.category && romToneId == other.romToneId && color == other.color &&
                level == other.level && pan == other.pan && tune == other.tune && decay == other.decay &&
                (audio contentEquals other.audio)
    }

    override fun hashCode(): Int {
        var result = index
        result = 31 * result + padId.hashCode()
        result = 31 * result + level
        result = 31 * result + pan
        result = 31 * result + tune
        result = 31 * result + decay
        result = 31 * result + name.hashCode()
        result = 31 * result + (audio?.contentHashCode() ?: 0)
        result = 31 * result + sampleRate
        result = 31 * result + channels
        result = 31 * result + category
        result = 31 * result + (romToneId ?: 0)
        result = 31 * result + color
        return result
    }
}

data class KitData(
    var machine: MachineType = MachineType.TR_8S,
    var name: String = "USER KIT",
    val slots: MutableList<PadSlot> = mutableListOf(),
    var kitBody: ByteArray? = null,
    var devId: ByteArray = DEFAULT_DEVID.clone(),
    var baseAddress: Int = SAMPLE_MEM_BASE
) {
    val padCount: Int get() = machine.padCount
    val extension: String get() = machine.extension
    val userSampleCount: Int get() = slots.take(padCount).count { it.isUserSample }
    val totalAllocatedBlocks: Int get() = slots.take(padCount).sumOf { it.allocatedBlocks }
    val totalAllocatedBytes: Int get() = totalAllocatedBlocks * BLOCK_SIZE
    val memoryUsagePercent: Float get() = (totalAllocatedBlocks.toFloat() / TOTAL_HARDWARE_BLOCKS).coerceIn(0f, 1f)
    val kitLimitPercent: Float get() = (totalAllocatedBlocks.toFloat() / MAX_KIT_BLOCKS).coerceIn(0f, 1f)
    val exceedsKitLimit: Boolean get() = totalAllocatedBlocks > MAX_KIT_BLOCKS

    init {
        if (slots.isEmpty()) {
            val padIds = if (machine == MachineType.TR_6S) TR6S_PADS else TR8S_PADS
            for (i in padIds.indices) {
                val pid = padIds[i]
                slots.add(
                    PadSlot(
                        index = i,
                        padId = pid,
                        name = DEFAULT_ROM_NAMES[pid] ?: "909 TONE",
                        audio = null,
                        sampleRate = 44100,
                        channels = 1,
                        category = DEFAULT_PAD_CATEGORIES[pid] ?: 0,
                        romToneId = DEFAULT_ROM_TONE_IDS[pid] ?: 27,
                        color = DEFAULT_PAD_COLORS[pid] ?: 0
                    )
                )
            }
        }
    }

    fun deepCopy(newName: String = name): KitData {
        return KitData(
            machine = machine,
            name = newName,
            slots = slots.map { it.deepCopy() }.toMutableList(),
            kitBody = kitBody?.clone(),
            devId = devId.clone(),
            baseAddress = baseAddress
        )
    }

    /** Copies kit metadata & slot descriptors without cloning unchanged PCM ShortArrays (fast for UI sliders/renames). */
    fun shallowCopyWithUpdatedSlot(slotIndex: Int = -1, newName: String = name, mutateSlot: ((PadSlot) -> Unit)? = null): KitData {
        val copiedSlots = slots.mapIndexed { idx, s ->
            val sc = s.copy()
            if (idx == slotIndex && mutateSlot != null) mutateSlot(sc)
            sc
        }.toMutableList()
        return KitData(
            machine = machine,
            name = newName,
            slots = copiedSlots,
            kitBody = kitBody,
            devId = devId,
            baseAddress = baseAddress
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as KitData
        return machine == other.machine &&
                name == other.name &&
                slots == other.slots &&
                (kitBody contentEquals other.kitBody) &&
                (devId contentEquals other.devId) &&
                baseAddress == other.baseAddress
    }

    override fun hashCode(): Int {
        var result = machine.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + slots.hashCode()
        result = 31 * result + (kitBody?.contentHashCode() ?: 0)
        result = 31 * result + devId.contentHashCode()
        result = 31 * result + baseAddress
        return result
    }

    fun swapPads(idxA: Int, idxB: Int) {
        if (idxA in slots.indices && idxB in slots.indices && idxA != idxB) {
            val a = slots[idxA]
            val b = slots[idxB]
            val tempAudio = a.audio?.clone()
            val tempRate = a.sampleRate
            val tempCh = a.channels
            val tempName = a.name
            val tempCat = a.category
            val tempRom = a.romToneId
            val tempColor = a.color
            val tempLevel = a.level
            val tempPan = a.pan
            val tempTune = a.tune
            val tempDecay = a.decay

            a.audio = b.audio?.clone()
            a.sampleRate = b.sampleRate
            a.channels = b.channels
            a.name = b.name
            a.category = b.category
            a.romToneId = b.romToneId
            a.color = b.color
            a.level = b.level
            a.pan = b.pan
            a.tune = b.tune
            a.decay = b.decay

            b.audio = tempAudio
            b.sampleRate = tempRate
            b.channels = tempCh
            b.name = tempName
            b.category = tempCat
            b.romToneId = tempRom
            b.color = tempColor
            b.level = tempLevel
            b.pan = tempPan
            b.tune = tempTune
            b.decay = tempDecay
        }
    }

    fun copyPad(sourceIdx: Int, targetIdx: Int) {
        if (sourceIdx in slots.indices && targetIdx in slots.indices && sourceIdx != targetIdx) {
            val src = slots[sourceIdx]
            val dst = slots[targetIdx]
            dst.audio = src.audio?.clone()
            dst.sampleRate = src.sampleRate
            dst.channels = src.channels
            dst.name = src.name
            dst.category = src.category
            dst.romToneId = src.romToneId
            dst.color = src.color
            dst.level = src.level
            dst.pan = src.pan
            dst.tune = src.tune
            dst.decay = src.decay
        }
    }

    companion object {
        const val BLOCK_SIZE = 131072 // 128 KB
        const val TOTAL_HARDWARE_BLOCKS = 408 // 408 blocks = 51 MB total Roland user sample flash memory
        const val MAX_SAMPLE_BYTES = 4 * 1024 * 1024 // 4 MB max per sample (32 blocks)
        const val MAX_KIT_BYTES = 12 * 1024 * 1024   // 12 MB max per kit (96 blocks)
        const val MAX_KIT_BLOCKS = MAX_KIT_BYTES / BLOCK_SIZE // 96 blocks
        const val USER_TONE_BASE = 0x0270            // 624: Tone ID of US 1
        const val SAMPLE_MEM_BASE = 0x00D00000       // Base address for imported kit samples

        val DEFAULT_DEVID = byteArrayOf(
            0x00, 0x83.toByte(), 0x00, 0x05, 0x55, 0x14,
            0x05, 0xA0.toByte(), 0x02, 0x13, 0x93.toByte(), 0x74
        )

        val TR8S_PADS = listOf("BD", "SD", "LT", "MT", "HT", "RS", "HC", "CH", "OH", "CC", "RC")
        val TR6S_PADS = listOf("BD", "SD", "LT", "HC", "CH", "OH")

        val COLORS = listOf(
            "Red", "Orange", "Yellow", "Lime", "Green", "SkyBlue",
            "LightBlue", "Blue", "Purple", "Magenta", "Pink", "White"
        )

        val CATEGORIES = listOf(
            "IMPORT", "BD", "SD", "TOM", "RS", "HC", "CH/OH", "CC/RC",
            "PERC1", "PERC2", "PERC3", "PERC4", "PERC5", "FX/HIT",
            "VOICE", "SYNTH1", "SYNTH2", "BASS", "SCALED", "CHORD", "OTHERS"
        )

        val DEFAULT_ROM_NAMES = mapOf(
            "BD" to "909 Bass2",
            "SD" to "909 Snare2",
            "LT" to "909 Low Tom",
            "MT" to "909 Mid Tom",
            "HT" to "909 High Tom",
            "RS" to "909 Rim Shot",
            "HC" to "909 Hand Clap",
            "CH" to "909 Closed HH",
            "OH" to "909 Open HH",
            "CC" to "909 Crash Cymbal",
            "RC" to "909 Ride Cymbal"
        )

        val DEFAULT_ROM_TONE_IDS = mapOf(
            "BD" to 27, "SD" to 31, "LT" to 33, "MT" to 34, "HT" to 35,
            "RS" to 36, "HC" to 37, "CH" to 38, "OH" to 39, "CC" to 40, "RC" to 41
        )

        val DEFAULT_PAD_COLORS = mapOf(
            "BD" to 8, "SD" to 7, "LT" to 4, "MT" to 4, "HT" to 4,
            "RS" to 3, "HC" to 10, "CH" to 6, "OH" to 6, "CC" to 5, "RC" to 5
        )

        val DEFAULT_PAD_CATEGORIES = mapOf(
            "BD" to 1, "SD" to 2, "LT" to 3, "MT" to 3, "HT" to 3,
            "RS" to 4, "HC" to 5, "CH" to 6, "OH" to 6, "CC" to 7, "RC" to 7
        )
    }
}
