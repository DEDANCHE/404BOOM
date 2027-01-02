package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.AdditiveDrumGenre
import com.dedanche.sp404companion.core.audio.ArcadeGenre
import com.dedanche.sp404companion.core.audio.FmDrumGenre
import com.dedanche.sp404companion.core.audio.GlitchGenre
import com.dedanche.sp404companion.core.audio.KitFlavor
import com.dedanche.sp404companion.core.audio.MembraneDrumGenre
import com.dedanche.sp404companion.core.audio.ReggaeSkankGenre
import com.dedanche.sp404companion.core.audio.SfxGenre
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class KitShareCodecAuditTest {

    @Test
    fun shareCodecValidatesAddAndPrcGenres() {
        val validAdd = "SP404K1|ADD|${AdditiveDrumGenre.GAMELAN_BRONZE.name}|C2|NATURAL_MINOR|120|0404|0000"
        val invalidAdd = "SP404K1|ADD|NOT_A_REAL_GENRE|C2|NATURAL_MINOR|120|0404|0000"
        assertNotNull(KitShareCodec.decode(validAdd))
        assertNull(KitShareCodec.decode(invalidAdd))

        val validPrc = "SP404K1|PRC|${MembraneDrumGenre.TAIKO_CINEMA.name}|C2|NATURAL_MINOR|120|0404|0000"
        val invalidPrc = "SP404K1|PRC|BOGUS_PERC|C2|NATURAL_MINOR|120|0404|0000"
        assertNotNull(KitShareCodec.decode(validPrc))
        assertNull(KitShareCodec.decode(invalidPrc))
    }

    @Test
    fun shareCodecValidatesSkGenres() {
        for (genre in ReggaeSkankGenre.entries) {
            val validSk = "SP404K1|SK|${genre.name}|C2|NATURAL_MINOR|76|0404|0000"
            assertNotNull("Expected valid SK share code for $genre", KitShareCodec.decode(validSk))
        }
        val invalidSk = "SP404K1|SK|BOGUS_SKANK|C2|NATURAL_MINOR|76|0404|0000"
        assertNull(KitShareCodec.decode(invalidSk))
    }

    @Test
    fun shareCodecValidatesSfxGenres() {
        for (genre in SfxGenre.entries) {
            val validSfx = "SP404K1|SFX|${genre.name}|C2|NATURAL_MINOR|120|5F70|0000"
            assertNotNull("Expected valid SFX share code for $genre", KitShareCodec.decode(validSfx))
        }
        val invalidSfx = "SP404K1|SFX|BOGUS_SFX|C2|NATURAL_MINOR|120|5F70|0000"
        assertNull(KitShareCodec.decode(invalidSfx))
    }

    @Test
    fun shareCodecValidatesArcadeGenres() {
        for (genre in ArcadeGenre.entries) {
            val validArc = "SP404K1|ARC|${genre.name}|C2|NATURAL_MINOR|120|A8C2|0000"
            assertNotNull("Expected valid ARC share code for $genre", KitShareCodec.decode(validArc))
        }
        val invalidArc = "SP404K1|ARC|BOGUS_ARC|C2|NATURAL_MINOR|120|A8C2|0000"
        assertNull(KitShareCodec.decode(invalidArc))
    }

    @Test
    fun shareCodecValidatesGlitchGenres() {
        for (genre in GlitchGenre.entries) {
            val validGlt = "SP404K1|GLT|${genre.name}|C2|NATURAL_MINOR|120|D47A|0000"
            assertNotNull("Expected valid GLT share code for $genre", KitShareCodec.decode(validGlt))
        }
        val invalidGlt = "SP404K1|GLT|BOGUS_GLT|C2|NATURAL_MINOR|120|D47A|0000"
        assertNull(KitShareCodec.decode(invalidGlt))
    }

    @Test
    fun shareCodecValidatesVaGenresAndRetiredAliases() {
        for (flavor in KitFlavor.entries) {
            val validVa = "SP404K1|VA|${flavor.name}|C2|NATURAL_MINOR|120|0404|0000"
            assertNotNull("Expected valid VA share code for $flavor", KitShareCodec.decode(validVa))
        }
        for (alias in listOf("TR808_BELE", "TR808_GWO_KA", "TR909_SHATTA")) {
            val validAlias = "SP404K1|VA|$alias|C2|NATURAL_MINOR|120|0404|0000"
            assertNotNull("Expected valid retired VA alias $alias", KitShareCodec.decode(validAlias))
        }
        val invalidVa = "SP404K1|VA|BOGUS_VA_GENRE|C2|NATURAL_MINOR|120|0404|0000"
        assertNull(KitShareCodec.decode(invalidVa))
    }

    @Test
    fun shareCodecValidatesFmGenres() {
        for (genre in FmDrumGenre.entries) {
            val validFm = "SP404K2|FM|${genre.name}|C2|NATURAL_MINOR|120|0404|0000|HARD_127|FULL|CLEAN"
            assertNotNull("Expected valid FM share code for $genre", KitShareCodec.decode(validFm))
        }
        val invalidFm = "SP404K2|FM|BOGUS_FM_GENRE|C2|NATURAL_MINOR|120|0404|0000|HARD_127|FULL|CLEAN"
        assertNull(KitShareCodec.decode(invalidFm))
    }
}
