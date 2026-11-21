package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.*
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import org.json.JSONObject

internal object PadPatchStorage {
    private val gson = GsonBuilder().serializeNulls().create()

    fun encode(pad: KitPad): String? {
        val data = JSONObject()
        pad.drumPatch?.let { data.put("drumPatch", JSONObject(gson.toJson(it))) }
        pad.sub808Patch?.let { data.put("sub808Patch", JSONObject(gson.toJson(it))) }
        pad.fmPatch?.let { data.put("fmPatch", JSONObject(gson.toJson(it))) }
        pad.modalPatch?.let { data.put("modalPatch", JSONObject(gson.toJson(it))) }
        pad.chipPatch?.let { data.put("chipPatch", JSONObject(gson.toJson(it))) }
        pad.additivePatch?.let { data.put("additivePatch", JSONObject(gson.toJson(it))) }
        pad.chordPatch?.let { data.put("chordPatch", JSONObject(gson.toJson(it))) }
        pad.percPatch?.let { data.put("percPatch", JSONObject(gson.toJson(it))) }
        pad.sfxPatch?.let { data.put("sfxPatch", JSONObject(gson.toJson(it))) }
        pad.bentPatch?.let { data.put("bentPatch", JSONObject(gson.toJson(it))) }
        pad.membranePatch?.let { data.put("membranePatch", JSONObject(gson.toJson(it))) }
        pad.brassPatch?.let { data.put("brassPatch", JSONObject(gson.toJson(it))) }
        pad.pluckPatch?.let { data.put("pluckPatch", JSONObject(gson.toJson(it))) }
        pad.clubStabPatch?.let { data.put("clubStabPatch", JSONObject(gson.toJson(it))) }
        pad.africanPercPatch?.let { data.put("africanPercPatch", JSONObject(gson.toJson(it))) }
        pad.asianPercPatch?.let { data.put("asianPercPatch", JSONObject(gson.toJson(it))) }
        return if (data.length() == 0) null else JSONObject().put("version", 1).put("data", data).toString()
    }

    fun restore(pad: KitPad, encoded: String?): KitPad {
        if (encoded.isNullOrBlank()) return pad
        return runCatching {
            val wrapper = JSONObject(encoded)
            if (wrapper.optInt("version") != 1) return pad
            val data = wrapper.getJSONObject("data")
            pad.copy(
                drumPatch = decode(data, "drumPatch", DrumPatch::class.java),
                sub808Patch = decode(data, "sub808Patch", Sub808Patch::class.java),
                fmPatch = decode(data, "fmPatch", FmDrumPatch::class.java),
                modalPatch = decode(data, "modalPatch", ModalDrumPatch::class.java),
                chipPatch = decode(data, "chipPatch", ChipDrumPatch::class.java),
                additivePatch = decode(data, "additivePatch", AdditiveDrumPatch::class.java),
                chordPatch = decode(data, "chordPatch", ChordStabPatch::class.java),
                percPatch = decode(data, "percPatch", HandPercPatch::class.java),
                sfxPatch = decode(data, "sfxPatch", DubSirenPatch::class.java),
                bentPatch = decode(data, "bentPatch", CircuitBentPatch::class.java),
                membranePatch = decode(data, "membranePatch", MembraneDrumPatch::class.java),
                brassPatch = decode(data, "brassPatch", BrassHornPatch::class.java),
                pluckPatch = decode(data, "pluckPatch", SuperPluckPatch::class.java),
                clubStabPatch = decode(data, "clubStabPatch", ClubStabPatch::class.java),
                africanPercPatch = decode(data, "africanPercPatch", AfricanPercPatch::class.java),
                asianPercPatch = decode(data, "asianPercPatch", AsianPercPatch::class.java),
            )
        }.getOrDefault(pad)
    }

    private fun <T> decode(data: JSONObject, key: String, type: Class<T>): T? {
        val json = data.optJSONObject(key) ?: return null
        val tree = JsonParser.parseString(json.toString())
        val restored = gson.fromJson(tree, type)
        return restored.takeIf { JsonParser.parseString(gson.toJson(it)) == tree }
    }
}
