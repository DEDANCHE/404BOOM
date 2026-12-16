package com.dedanche.sp404companion.core.trxs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTrXsSmokeTest {
    @Test
    fun formatT8kT6kRoundtripsKitMetadata() {
        val kit = KitData(machine = MachineType.TR_8S, name = "SMOKE_KIT")
        val serialized = FormatT8kT6k.serializeAutosave(kit)
        assertTrue(serialized.isNotEmpty())
        val parsed = FormatT8kT6k.readKitBytes(serialized, "SMOKE_KIT.T8K")
        assertEquals(MachineType.TR_8S, parsed.machine)
        assertEquals("SMOKE_KIT", parsed.name.trim())
    }
}
