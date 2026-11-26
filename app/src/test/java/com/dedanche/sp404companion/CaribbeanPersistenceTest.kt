package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class CaribbeanPersistenceTest {
    private val gson = Gson()
    private fun <T> roundTrip(value: T, type: Class<T>): T = gson.fromJson(gson.toJson(value), type)
    @Test fun flagsRoundTrip() {
        val mdl = ModalDrumPatch(DrumVoice.PERC, 110f, 200f, caribbeanCavity = true, caribbeanChacha = true)
        val prc = MembraneDrumPatch(caribbeanCavity = true, caribbeanHeel = true, caribbeanChacha = true)
        val lat = HandPercPatch(caribbeanHeel = true, caribbeanChacha = true)
        assertEquals(mdl, roundTrip(mdl, ModalDrumPatch::class.java))
        assertEquals(prc, roundTrip(prc, MembraneDrumPatch::class.java))
        assertEquals(lat, roundTrip(lat, HandPercPatch::class.java))
    }
    @Test fun missingFlagsDefaultToFalse() {
        val mdl = gson.fromJson("""{"voice":"PERC","fundamentalHz":110,"decayMs":200}""", ModalDrumPatch::class.java)
        val prc = gson.fromJson("{}", MembraneDrumPatch::class.java)
        val lat = gson.fromJson("{}", HandPercPatch::class.java)
        assertFalse(mdl.caribbeanCavity || mdl.caribbeanChacha)
        assertFalse(prc.caribbeanCavity || prc.caribbeanHeel || prc.caribbeanChacha)
        assertFalse(lat.caribbeanHeel || lat.caribbeanChacha)
    }
}
