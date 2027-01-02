package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.*
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import org.json.JSONObject

object PadPatchStorage {
    private val gson = GsonBuilder().serializeNulls().create()

    fun encode(pad: KitPad): String? {
        val data = JSONObject()
        pad.drumPatch?.let { data.put("drumPatch", JSONObject(gson.toJson(it))) }
        pad.sub808Patch?.let { data.put("sub808Patch", JSONObject(gson.toJson(it))) }
        pad.fmPatch?.let { data.put("fmPatch", JSONObject(gson.toJson(it))) }
        pad.modalPatch?.let { data.put("modalPatch", JSONObject(gson.toJson(it))) }
        pad.hybridPatch?.let { data.put("hybridPatch", JSONObject(gson.toJson(it))) }
        pad.chipPatch?.let { data.put("chipPatch", JSONObject(gson.toJson(it))) }
        pad.additivePatch?.let { data.put("additivePatch", JSONObject(gson.toJson(it))) }
        pad.percPatch?.let { data.put("percPatch", JSONObject(gson.toJson(it))) }
        pad.membranePatch?.let { data.put("membranePatch", JSONObject(gson.toJson(it))) }
        pad.africanPercPatch?.let { data.put("africanPercPatch", JSONObject(gson.toJson(it))) }
        pad.asianPercPatch?.let { data.put("asianPercPatch", JSONObject(gson.toJson(it))) }
        pad.malletPatch?.let { data.put("malletPatch", JSONObject(gson.toJson(it))) }
        pad.skankPatch?.let { data.put("skankPatch", JSONObject(gson.toJson(it))) }
        pad.sfxPatch?.let { data.put("sfxPatch", JSONObject(gson.toJson(it))) }
        pad.arcadePatch?.let { data.put("arcadePatch", JSONObject(gson.toJson(it))) }
        pad.glitchPatch?.let { data.put("glitchPatch", JSONObject(gson.toJson(it))) }
        pad.vintageDrumPatch?.let { data.put("vintageDrumPatch", JSONObject(gson.toJson(it))) }
        if (data.length() == 0) return null
        val wrapper = JSONObject().put("version", 1).put("data", data)
        pad.renderRecipe?.let {
            val render = JSONObject().put("velocity", it.velocity)
                .put("tail", it.tailLimit.name).put("color", it.masterColor.name)
            if (it.profile != SynthesisRenderProfile.ORIGINAL) render.put("profile", it.profile.name)
            if (it.referenceBalance) render.put("referenceBalance", true)
            render.put("interactive", it.interactive)
            if (it.ensembleBalance) render.put("ensemble", true)
            if (it.attackDb != 0) render.put("attackDb", it.attackDb)
            if (it.bodyDb != 0) render.put("bodyDb", it.bodyDb)
            if (it.tailDb != 0) render.put("tailDb", it.tailDb)
            wrapper.put("render", render)
        }
        return wrapper.toString()
    }

    fun restore(pad: KitPad, encoded: String?): KitPad {
        if (encoded.isNullOrBlank()) return pad
        return runCatching {
            val wrapper = JSONObject(encoded)
            if (wrapper.optInt("version") != 1) return pad
            val data = wrapper.getJSONObject("data")
            val savedVintage = data.optJSONObject("vintageDrumPatch")
            val legacyVintage = savedVintage != null &&
                (!savedVintage.has("toneScale") || retiredVintageFields.any { savedVintage.has(it) })
            val vintage = decode(data, "vintageDrumPatch", VintageDrumPatch::class.java)
                ?.takeIf { VintageDrumSynth.hasActivePreset(it.presetId) }
                ?.validated()
            val preserveLegacyAudio = pad.pcm.isNotEmpty() && savedVintage != null &&
                (legacyVintage || vintage == null)
            val recipe = wrapper.optJSONObject("render")?.let(::decodeRecipe)
            val unreadableRecipe = pad.pcm.isNotEmpty() && wrapper.has("render") && recipe == null
            pad.copy(
                drumPatch = decode(data, "drumPatch", DrumPatch::class.java)?.validated(),
                sub808Patch = decode(data, "sub808Patch", Sub808Patch::class.java)?.validated(),
                fmPatch = runCatching { decode(data, "fmPatch", FmDrumPatch::class.java)?.validated() }.getOrNull(),
                modalPatch = decode(data, "modalPatch", ModalDrumPatch::class.java)?.validated(),
                hybridPatch = decode(data, "hybridPatch", HybridDrumPatch::class.java)?.validated(),
                chipPatch = decode(data, "chipPatch", ChipDrumPatch::class.java)?.validated(),
                additivePatch = decode(data, "additivePatch", AdditiveDrumPatch::class.java)?.validated(),
                percPatch = decode(data, "percPatch", HandPercPatch::class.java)?.validated(),
                membranePatch = decode(data, "membranePatch", MembraneDrumPatch::class.java)?.validated(),
                africanPercPatch = decode(data, "africanPercPatch", AfricanPercPatch::class.java)?.validated(),
                asianPercPatch = decode(data, "asianPercPatch", AsianPercPatch::class.java)?.validated(),
                malletPatch = decode(data, "malletPatch", MalletBarPatch::class.java)?.validated(),
                skankPatch = decode(data, "skankPatch", ReggaeSkankPatch::class.java)?.validated(),
                sfxPatch = decode(data, "sfxPatch", SfxPatch::class.java)?.validated(),
                arcadePatch = decode(data, "arcadePatch", ArcadePatch::class.java)?.validated(),
                glitchPatch = decode(data, "glitchPatch", GlitchPatch::class.java)?.validated(),
                vintageDrumPatch = vintage,
                preserveRenderedAudio = pad.preserveRenderedAudio || preserveLegacyAudio || unreadableRecipe,
                renderRecipe = recipe.takeUnless { preserveLegacyAudio },
            )
        }.getOrDefault(pad)
    }

    fun restoreSnapshot(pad: KitPad, encoded: String): KitPad? = runCatching {
        val format = JSONObject(encoded)
        if (format.optInt("version") != 1 || format.getJSONObject("data").length() != 1) return null
        val restored = restore(pad, encoded)
        restored.takeIf { it !== pad && it.renderRecipe != null && KitShaper.hasPatch(it) }
    }.getOrNull()

    private fun decodeRecipe(data: JSONObject): PadRenderRecipe? = runCatching {
        val velocity = data.getInt("velocity")
        if (velocity !in 1..127) return null
        PadRenderRecipe(velocity, TailLimitMode.valueOf(data.getString("tail")),
            MasterColorMode.valueOf(data.getString("color")),
            if (data.has("profile")) SynthesisRenderProfile.valueOf(data.getString("profile")) else SynthesisRenderProfile.ORIGINAL,
            referenceBalance = data.optBoolean("referenceBalance", false),
            interactive = data.optBoolean("interactive", false),
            ensembleBalance = data.optBoolean("ensemble", false),
            attackDb = data.optInt("attackDb", 0).coerceIn(-12, 6),
            bodyDb = data.optInt("bodyDb", 0).coerceIn(-12, 6),
            tailDb = data.optInt("tailDb", 0).coerceIn(-12, 6))
    }.getOrNull()

    private fun <T : Any> decode(data: JSONObject, key: String, type: Class<T>): T? {
        val json = data.optJSONObject(key) ?: return null
        val tree = JsonParser.parseString(json.toString())
        if (!tree.isJsonObject) return null
        if (type == MalletBarPatch::class.java) {
            if (json.optInt("renderVersion", -1) != MalletBarSynth.REFINED_VERSION) return null
            if (!json.has("stagePosition") || json.optJSONArray("glissSteps")?.length() != 4) return null
            val material = MalletMaterial.entries.firstOrNull { it.name == json.optString("material") } ?: return null
            if (material.instrument.name != json.optString("instrument")) return null
        }
        if (type == VintageDrumPatch::class.java) {
            val vintage = tree.asJsonObject
            vintage.get("saturation")?.takeIf { !vintage.has("drive") }?.let { vintage.add("drive", it) }
            vintage.get("transientShaper")?.takeIf { !vintage.has("transientPunch") }
                ?.let { vintage.add("transientPunch", it) }
            retiredVintageFields.forEach { vintage.remove(it) }
        }
        if (type == ChipDrumPatch::class.java) {
            val chipPatch = tree.asJsonObject
            if (!chipPatch.has("nesExpansionProfile")) {
                chipPatch.addProperty("nesExpansionProfile", NesExpansionProfile.NONE.name)
            }
            if (!chipPatch.has("ay38910")) chipPatch.addProperty("ay38910", false)
            if (!chipPatch.has("ay38910ProgramVersion")) chipPatch.addProperty("ay38910ProgramVersion", 0)
            if (!chipPatch.has("huc6280")) chipPatch.addProperty("huc6280", false)
            if (!chipPatch.has("huc6280ProgramVersion")) chipPatch.addProperty("huc6280ProgramVersion", 0)
            if (!chipPatch.has("sid8580")) chipPatch.addProperty("sid8580", false)
            if (!chipPatch.has("sid8580ProgramVersion")) chipPatch.addProperty("sid8580ProgramVersion", 0)
            if (!chipPatch.has("saa1099")) chipPatch.addProperty("saa1099", false)
            if (!chipPatch.has("saa1099ProgramVersion")) chipPatch.addProperty("saa1099ProgramVersion", 0)
            if (!chipPatch.has("amigaPaula")) chipPatch.addProperty("amigaPaula", false)
            if (!chipPatch.has("amigaPaulaProgramVersion")) chipPatch.addProperty("amigaPaulaProgramVersion", 0)
        }
        if (type == com.dedanche.sp404companion.core.audio.HybridDrumPatch::class.java) {
            val hyb = tree.asJsonObject
            if (!hyb.has("density")) hyb.addProperty("density", 0.5f)
            if (!hyb.has("roughness")) hyb.addProperty("roughness", 0.5f)
            if (!hyb.has("stroke")) hyb.addProperty("stroke", 0)
            if (!hyb.has("familySeed")) hyb.addProperty("familySeed", 0)
            if (!hyb.has("filterEnvSemi")) hyb.addProperty("filterEnvSemi", 0f)
        }
        if (type == MembraneDrumPatch::class.java) {
            val mem = tree.asJsonObject
            if (!mem.has("rollSpacingMs")) mem.addProperty("rollSpacingMs", 44f)
            if (!mem.has("rollStrength")) mem.addProperty("rollStrength", 0.55f.toString().toDouble())
            if (!mem.has("bloomDirection")) mem.addProperty("bloomDirection", 1f)
        }
        if (type == Sub808Patch::class.java) {
            val sub = tree.asJsonObject
            if (!sub.has("tempoBpm")) sub.addProperty("tempoBpm", 128f)
        }
        if (type == ReggaeSkankPatch::class.java) {
            val sk = tree.asJsonObject
            val rawName = sk.get("style")?.takeIf { it.isJsonPrimitive }?.asString ?: return null
            val style = ReggaeSkankStyle.entries.firstOrNull { it.name == rawName } ?: ReggaeSkankStyle.STRAT_CHOP
            sk.addProperty("style", style.name)
            sk.remove("fxMix")
            val artName = sk.get("articulation")?.takeIf { it.isJsonPrimitive }?.asString
            val art = ReggaeSkankArticulation.entries.firstOrNull { it.name == artName } ?: ReggaeSkankArticulation.CHOP
            sk.addProperty("articulation", art.name)
            fun defaultFloat(key: String, value: Float) {
                if (!sk.has(key)) sk.addProperty(key, value.toString().toDouble())
            }
            if (!sk.has("rootMidi")) sk.addProperty("rootMidi", 60)
            if (!sk.has("voicing")) sk.addProperty("voicing", 0)
            if (!sk.has("inversion")) sk.addProperty("inversion", 0)
            defaultFloat("strumMs", style.defaultStrumMs)
            defaultFloat("decayMs", style.defaultDecayMs)
            defaultFloat("toneHz", style.defaultToneHz)
            defaultFloat("drive", style.defaultDrive)
            defaultFloat("detuneCents", style.defaultDetune)
            defaultFloat("brightness", style.defaultBrightness)
            defaultFloat("level", 0.92f)
            if (!sk.has("seed")) sk.addProperty("seed", 1)
            if (!sk.has("upstroke")) sk.addProperty("upstroke", true)
            if (!sk.has("bpm")) sk.addProperty("bpm", ReggaeSkankSynth.BPM)
        }
        if (type == SfxPatch::class.java) {
            val sfx = tree.asJsonObject
            val rawStyle = sfx.get("style")?.takeIf { it.isJsonPrimitive }?.asString ?: return null
            val style = SfxStyle.entries.firstOrNull { it.name == rawStyle } ?: SfxStyle.LASER_BEAM
            sfx.addProperty("style", style.name)
            fun defaultFloat(key: String, value: Float) {
                if (!sfx.has(key)) sfx.addProperty(key, value.toString().toDouble())
            }
            defaultFloat("freqHz", style.defaultFreqHz)
            defaultFloat("endFreqHz", style.defaultEndFreqHz)
            defaultFloat("decayMs", style.defaultDecayMs)
            defaultFloat("lfoRateHz", style.defaultLfoRateHz)
            defaultFloat("lfoDepth", style.defaultLfoDepth)
            defaultFloat("toneHz", style.defaultToneHz)
            defaultFloat("resonance", style.defaultResonance)
            defaultFloat("drive", style.defaultDrive)
            defaultFloat("level", 0.92f)
            if (!sfx.has("seed")) sfx.addProperty("seed", 1)
            if (!sfx.has("bpm")) sfx.addProperty("bpm", SfxSynth.BPM)
        }
        if (type == ArcadePatch::class.java) {
            val arc = tree.asJsonObject
            val rawStyle = arc.get("style")?.takeIf { it.isJsonPrimitive }?.asString ?: return null
            val style = ArcadeStyle.entries.firstOrNull { it.name == rawStyle } ?: ArcadeStyle.COIN_PICKUP
            arc.addProperty("style", style.name)
            fun defaultFloat(key: String, value: Float) {
                if (!arc.has(key)) arc.addProperty(key, value.toString().toDouble())
            }
            defaultFloat("freqHz", style.defaultFreqHz)
            defaultFloat("decayMs", style.defaultDecayMs)
            defaultFloat("arpRateHz", style.defaultArpRateHz)
            defaultFloat("duty", style.defaultDuty)
            if (!arc.has("bits")) arc.addProperty("bits", style.defaultBits)
            defaultFloat("toneHz", style.defaultToneHz)
            defaultFloat("noiseMix", style.defaultNoiseMix)
            defaultFloat("drive", style.defaultDrive)
            defaultFloat("level", 0.92f)
            if (!arc.has("seed")) arc.addProperty("seed", 1)
            if (!arc.has("bpm")) arc.addProperty("bpm", ArcadeSynth.BPM)
        }
        if (type == GlitchPatch::class.java) {
            val glt = tree.asJsonObject
            val rawStyle = glt.get("style")?.takeIf { it.isJsonPrimitive }?.asString ?: return null
            val style = GlitchStyle.entries.firstOrNull { it.name == rawStyle } ?: GlitchStyle.MODEM_FSK
            glt.addProperty("style", style.name)
            fun defaultFloat(key: String, value: Float) {
                if (!glt.has(key)) glt.addProperty(key, value.toString().toDouble())
            }
            defaultFloat("freqHz", style.defaultFreqHz)
            defaultFloat("decayMs", style.defaultDecayMs)
            defaultFloat("rateHz", style.defaultRateHz)
            defaultFloat("crush", style.defaultCrush)
            if (!glt.has("bits")) glt.addProperty("bits", style.defaultBits)
            defaultFloat("toneHz", style.defaultToneHz)
            defaultFloat("noiseMix", style.defaultNoiseMix)
            defaultFloat("drive", style.defaultDrive)
            defaultFloat("level", 0.92f)
            if (!glt.has("seed")) glt.addProperty("seed", 1)
            if (!glt.has("bpm")) glt.addProperty("bpm", GlitchSynth.BPM)
        }
        if (type == DrumPatch::class.java) {
            val dp = tree.asJsonObject
            fun defaultStr(key: String, value: String) {
                if (!dp.has(key) || dp.get(key).isJsonNull) dp.addProperty(key, value)
            }
            fun defaultFloat(key: String, value: Float) {
                if (!dp.has(key) || dp.get(key).isJsonNull) dp.addProperty(key, value.toString().toDouble())
            }
            defaultStr("filter", AntiAliasFilter.BUTTERWORTH_IIR.name)
            defaultStr("driveCharacter", DriveCharacter.TAPE_WARMTH.name)
            defaultStr("vintageMode", VintageMode.CLEAN_16BIT.name)
            defaultStr("clickType", Sub808Click.NONE.name)
            defaultStr("percMode", PercMode.WOODBLOCK.name)
            defaultStr("articulation", VoiceArticulation.STANDARD.name)
            defaultFloat("bridgeMix", 0.25f)
            defaultFloat("snareSnappy", 0.5f)
            defaultFloat("resonance", 1.0f)
            defaultFloat("bellRatio", 1.48f)
            defaultFloat("clapSpreadMs", 12f)
            defaultFloat("filterDecayMs", 45f)
            defaultFloat("pitchDecayMs", 25f)
            defaultFloat("attackMs", 0.8f)
            defaultFloat("level", 0.85f)
        }
        if (type == FmDrumPatch::class.java && tree.isJsonObject) {
            val fp = tree.asJsonObject
            fun defaultStr(key: String, value: String) {
                if (!fp.has(key) || fp.get(key).isJsonNull) fp.addProperty(key, value)
            }
            fun defaultFloat(key: String, value: Float) {
                if (!fp.has(key) || fp.get(key).isJsonNull) fp.addProperty(key, value.toString().toDouble())
            }
            fun defaultInt(key: String, value: Int) {
                if (!fp.has(key) || fp.get(key).isJsonNull) fp.addProperty(key, value)
            }
            defaultStr("voice", DrumVoice.KICK.name)
            defaultStr("algorithm", FmAlgorithm.SERIAL_3_2_1.name)
            defaultStr("driveCharacter", DriveCharacter.TAPE_WARMTH.name)
            defaultStr("vintageMode", VintageMode.CLEAN_16BIT.name)
            defaultStr("filter", AntiAliasFilter.BUTTERWORTH_IIR.name)
            defaultStr("operatorWaveform", FmOperatorWaveform.SINE.name)
            defaultStr("articulation", VoiceArticulation.STANDARD.name)
            if (!fp.has("chordSemitones") || fp.get("chordSemitones").isJsonNull) {
                fp.add("chordSemitones", JsonArray())
            }
            defaultFloat("carrierHz", 120f)
            defaultFloat("decayMs", 180f)
            defaultFloat("mod1Ratio", 1.414f)
            defaultFloat("mod1Index", 2.2f)
            defaultFloat("mod1DecayMs", 45f)
            defaultFloat("mod2Ratio", 3.50f)
            defaultFloat("mod2Index", 1.1f)
            defaultFloat("mod2DecayMs", 22f)
            defaultFloat("feedback", 0.15f)
            defaultFloat("pitchDecayMs", 20f)
            defaultFloat("noiseHpHz", 2200f)
            defaultFloat("toneHz", 9500f)
            defaultFloat("resonance", 1.0f)
            defaultFloat("drive", 0.15f)
            defaultFloat("attackMs", 0.6f)
            defaultFloat("transientPunch", 0.15f)
            defaultFloat("level", 0.85f)
            defaultFloat("filterDecayMs", 60f)
            defaultFloat("fbDecayMs", 38f)
            defaultInt("seed", 404)
            defaultFloat("op4Ratio", 5.14f)
            defaultFloat("op4DecayMs", 18f)
        }
        val restored = gson.fromJson(tree, type) ?: return null
        if (!hasValidNonNullProperties(restored)) return null
        val reEncoded = JsonParser.parseString(gson.toJson(restored))
        if (!reEncoded.isJsonObject) return null
        val originalObj = tree.asJsonObject
        val reEncodedObj = reEncoded.asJsonObject
        for ((fieldName, originalVal) in originalObj.entrySet()) {
            val reEncodedVal = reEncodedObj.get(fieldName) ?: return null
            if (reEncodedVal != originalVal) return null
        }
        return restored
    }

    private val retiredVintageFields = setOf(
        "modernMode", "modernStyle", "damping", "saturation", "transientShaper",
        "bitDepth", "clockHz", "noiseLevel", "modalBalance", "harmonicBalance", "fmAmount",
        "softClip", "hardClip", "reverse", "sustainLevel", "attackMs", "releaseMs",
        "pitchEnvSemitones", "stereoWidth"
    )
    private val sub808NullableFields = setOf("glideFromNote", "genre")
    private val fmNullableFields = setOf("operator1", "operator2", "operator3", "operator4", "snareShellGain", "snareWireGain")
    private val malletNullableFields = setOf("musicBoxProfile", "vibMotorHz", "vibMotorDepth")

    private fun hasValidNonNullProperties(obj: Any): Boolean {
        for (field in obj.javaClass.declaredFields) {
            if (java.lang.reflect.Modifier.isStatic(field.modifiers) || field.isSynthetic) continue
            field.isAccessible = true
            val value = runCatching { field.get(obj) }.getOrNull()
            if (value == null) {
                val allowedNull = (obj is DrumPatch && field.name == "rhythmModel") ||
                    (obj is MembraneDrumPatch && field.name == "reference") ||
                    (obj is Sub808Patch && field.name in sub808NullableFields) ||
                    (obj is MalletBarPatch && field.name in malletNullableFields) ||
                    (obj is FmDrumPatch && field.name in fmNullableFields) ||
                    (obj is com.dedanche.sp404companion.core.audio.HandPercPatch && field.name == "latReferenceVoice") ||
                    (obj is com.dedanche.sp404companion.core.audio.AsianPercPatch && field.name == "referenceVoice")
                if (!allowedNull) return false
            } else if (value is Float && !value.isFinite()) {
                return false
            } else if (value is Double && !value.isFinite()) {
                return false
            } else if (value is Collection<*> && value.any { it == null }) {
                return false
            } else if (value is FmOperatorShape && !hasValidNonNullProperties(value)) {
                return false
            }
        }
        return true
    }
}
