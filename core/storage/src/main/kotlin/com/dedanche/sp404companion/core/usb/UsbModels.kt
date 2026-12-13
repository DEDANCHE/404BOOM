package com.dedanche.sp404companion.core.usb

import com.dedanche.sp404companion.core.audio.OfflineRenderRate

enum class UsbExportTarget(val label: String) {
    DIRECT_BANK("DIRECT BANK SMP"),
    SD_IMPORT_DIR("USB SD /IMPORT"),
    LOCAL_SD_ZIP("LOCAL SD / FILES")
}

enum class UsbMidiLiveTarget(val label: String, val bankIndex: Int?) {
    OFF("OFF", null),
    BANK_A("BANK A (CH 1)", 0),
    BANK_B("BANK B (CH 2)", 1),
    BANK_C("BANK C (CH 3)", 2),
    BANK_D("BANK D (CH 4)", 3),
    BANK_E("BANK E (CH 5)", 4),
    BANK_F("BANK F (CH 6)", 5),
    BANK_G("BANK G (CH 7)", 6),
    BANK_H("BANK H (CH 8)", 7),
    BANK_I("BANK I (CH 9)", 8),
    BANK_J("BANK J (CH 10)", 9)
}

enum class WavBitFormat(
    val label: String,
    val shortTag: String,
    val folderName: String,
    val bitsPerSample: Int
) {
    PCM_16BIT("16-BIT 48KHZ (SP-404MK2)", "16B", "16bit_48kHz_SP404MK2", 16),
    PCM_24BIT("24-BIT 96KHZ", "24B", "24bit_96kHz", 24),
    FLOAT_32BIT("32-BIT FLOAT", "32F", "32bit_float_48kHz", 32);

    val exportSampleRate: Int get() = if (this == PCM_24BIT) OfflineRenderRate.HIGH else OfflineRenderRate.STANDARD

    companion object {
        val exportFormats = listOf(PCM_16BIT, PCM_24BIT)
        fun normalizeExports(formats: Set<WavBitFormat>): Set<WavBitFormat> =
            formats.map { if (it == FLOAT_32BIT) PCM_24BIT else it }.toSet()
    }
}

enum class BusFxRoutingMode(val label: String) {
    AUTO_MIX("AUTO MIX"),   // 808/Kicks -> DRY (0), Snares/Hats/Percs -> BUS 1 (1)
    ALL_DRY("ALL DRY"),     // All 16 pads -> DRY (0)
    ALL_BUS1("ALL BUS 1"),  // All 16 pads -> BUS 1 (1)
    ALL_BUS2("ALL BUS 2");  // All 16 pads -> BUS 2 (2)

    fun resolveForPad(padIndex: Int, is808Kit: Boolean = false): Int = when (this) {
        AUTO_MIX -> if (is808Kit || padIndex in setOf(0, 1, 2, 3, 15)) 0 else 1
        ALL_DRY -> 0
        ALL_BUS1 -> 1
        ALL_BUS2 -> 2
    }
}

enum class Sp404FxBus(val label: String, val shortLabel: String, val midiChannel0: Int) {
    BUS_1("BUS 1 (CH 1)", "BUS1", 0),
    BUS_2("BUS 2 (CH 2)", "BUS2", 1),
    BUS_3("BUS 3 (CH 3)", "BUS3", 2),
    BUS_4("BUS 4 (CH 4)", "BUS4", 3),
    INPUT_FX("INPUT FX (CH 5)", "INFX", 4)
}
