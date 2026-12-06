package com.dedanche.sp404companion.core.audio

import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.io.File
import kotlin.math.abs
import kotlin.math.pow
import org.json.JSONObject

/**
 * E-mu SP-12 factory sample bank.
 *
 * This object deliberately exposes no synthetic fallback: the bank is available only when
 * /old/sp12/manifest.json or the app-private sp12/ directory declares exactly 24 verified, mono WAV voices and every voice is
 * present with an optional SHA-256 checksum match.
 */
internal object Sp12SampleBank {
    const val FIRST_ID = DrumtraksSampleBank.FIRST_ID + DrumtraksSampleBank.VOICE_COUNT
    const val VOICE_COUNT = 24
    const val MACHINE = 11
    const val PLAYBACK_HZ = 26_040

    private data class Voice(
        val id: Int,
        val name: String,
        val padLabel: String,
        val resource: String,
        val privateFile: File?,
        val family: Int,
        val muteGroup: Int,
        val drumVoice: DrumVoice?,
        val decayMs: Float,
        val sha256: String?
    )

    private data class Sample(val pcm: FloatArray, val playbackHz: Int)
    private val samples = ConcurrentHashMap<Int, Sample>()
    @Volatile
    private var voiceCache: List<Voice>? = null
    @Volatile
    private var privateRoot: File? = null

    fun configure(privateRoot: File?) {
        this.privateRoot = privateRoot
        voiceCache = null
        samples.clear()
    }

    fun installPrivateBank(sourceRoot: File): Boolean {
        val root = privateRoot ?: return false
        val sourceManifest = File(sourceRoot, "manifest.json")
        if (!sourceManifest.isFile) return false
        val source = try {
            loadPrivateManifest(sourceRoot)
        } catch (_: Exception) {
            null
        } ?: return false
        if (source.size != VOICE_COUNT) return false
        root.mkdirs()
        for (voice in source) {
            val destination = File(root, voice.resource)
            voice.privateFile?.let { privateFile ->
                destination.parentFile?.mkdirs()
                privateFile.copyTo(destination, overwrite = true)
            }
        }
        sourceManifest.copyTo(File(root, "manifest.json"), overwrite = true)
        configure(root)
        return available()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2, '0')
        }

    private fun loadPrivateManifest(root: File): List<Voice>? {
        val manifest = File(root, "manifest.json")
        if (!manifest.isFile) return null
        val json = try {
            JSONObject(manifest.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        } ?: return null
        val voicesJson = json.optJSONArray("voices") ?: return null
        if (voicesJson.length() != VOICE_COUNT) return null
        val result = ArrayList<Voice>(VOICE_COUNT)
        for (index in 0 until VOICE_COUNT) {
            val item = voicesJson.optJSONObject(index) ?: return null
            val resource = item.optString("resource").takeIf { it.isNotBlank() } ?: return null
            val privateFile = File(root, resource)
            if (!privateFile.isFile) return null
            val wavBytes = privateFile.readBytes()
            val expectedSha = item.optString("sha256").trim().takeIf { it.isNotBlank() }?.lowercase()
            if (expectedSha != null && expectedSha != sha256(wavBytes)) return null
            val wav = try {
                val riff = WavFileDecoder.readRiff(wavBytes.inputStream(), 64 * 1024 * 1024) {}
                riff?.let { WavFileDecoder.decodeAtSourceRate(it) {} }
            } catch (_: Exception) {
                null
            } ?: return null
            if (wav.channels != 1 || wav.pcmData.isEmpty()) return null
            if (wav.sampleRate < 8_000 || wav.sampleRate > 96_000) return null
            val drumVoice = when (item.optString("drumVoice")) {
                "KICK" -> DrumVoice.KICK
                "SNARE" -> DrumVoice.SNARE
                "CLAP" -> DrumVoice.CLAP
                "CLOSED_HAT" -> DrumVoice.CLOSED_HAT
                "OPEN_HAT" -> DrumVoice.OPEN_HAT
                "RIMSHOT" -> DrumVoice.RIMSHOT
                "TOM" -> DrumVoice.TOM
                "COWBELL" -> DrumVoice.COWBELL
                "CYMBAL" -> DrumVoice.CYMBAL
                "SHAKER" -> DrumVoice.SHAKER
                "PERC" -> DrumVoice.PERC
                else -> null
            }
            result += Voice(
                id = FIRST_ID + index,
                name = item.optString("name").takeIf { it.isNotBlank() } ?: "SP-12 ${index + 1}",
                padLabel = item.optString("padLabel").takeIf { it.isNotBlank() } ?: "SP12 ${index + 1}",
                resource = resource,
                privateFile = privateFile,
                family = item.optInt("family", 7),
                muteGroup = item.optInt("muteGroup", 0).coerceIn(0, 16),
                drumVoice = drumVoice,
                decayMs = item.optDouble("decayMs", 171.0).toFloat().coerceIn(20f, 4000f),
                sha256 = expectedSha
            )
        }
        return result
    }

    private fun loadManifest(): List<Voice>? {
        voiceCache?.let { return it }
        privateRoot?.let { root ->
            loadPrivateManifest(root)?.let { privateVoices ->
                voiceCache = privateVoices
                return privateVoices
            }
        }
        val manifestStream = javaClass.getResourceAsStream("/old/sp12/manifest.json") ?: return null
        val manifest = manifestStream.use {
            JSONObject(it.bufferedReader(Charsets.UTF_8).use { reader -> reader.readText() })
        }
        val voicesJson = manifest.optJSONArray("voices") ?: return null
        if (voicesJson.length() != VOICE_COUNT) return null
        val result = ArrayList<Voice>(VOICE_COUNT)
        for (index in 0 until VOICE_COUNT) {
            val item = voicesJson.getJSONObject(index)
            val resource = item.optString("resource").takeIf { it.isNotBlank() } ?: return null
            val expectedSha = item.optString("sha256").trim().takeIf { it.isNotBlank() }?.lowercase()
            val wavBytes = javaClass.getResourceAsStream("/old/sp12/$resource")?.use { it.readBytes() } ?: return null
            if (expectedSha != null && expectedSha != sha256(wavBytes)) return null
            val wav = try {
                val riff = WavFileDecoder.readRiff(wavBytes.inputStream(), 64 * 1024 * 1024) {}
                riff?.let { WavFileDecoder.decodeAtSourceRate(it) {} }
            } catch (_: Exception) {
                null
            } ?: return null
            if (wav.channels != 1 || wav.pcmData.isEmpty()) return null
            if (wav.sampleRate < 8_000 || wav.sampleRate > 96_000) return null
            val drumVoice = when (item.optString("drumVoice")) {
                "KICK" -> DrumVoice.KICK
                "SNARE" -> DrumVoice.SNARE
                "CLAP" -> DrumVoice.CLAP
                "CLOSED_HAT" -> DrumVoice.CLOSED_HAT
                "OPEN_HAT" -> DrumVoice.OPEN_HAT
                "RIMSHOT" -> DrumVoice.RIMSHOT
                "TOM" -> DrumVoice.TOM
                "COWBELL" -> DrumVoice.COWBELL
                "CYMBAL" -> DrumVoice.CYMBAL
                "SHAKER" -> DrumVoice.SHAKER
                "PERC" -> DrumVoice.PERC
                else -> null
            }
            result += Voice(
                id = FIRST_ID + index,
                name = item.optString("name").takeIf { it.isNotBlank() } ?: "SP-12 ${index + 1}",
                padLabel = item.optString("padLabel").takeIf { it.isNotBlank() } ?: "SP12 ${index + 1}",
                resource = resource,
                privateFile = null,
                family = item.optInt("family", 7),
                muteGroup = item.optInt("muteGroup", 0).coerceIn(0, 16),
                drumVoice = drumVoice,
                decayMs = item.optDouble("decayMs", 171.0).toFloat().coerceIn(20f, 4000f),
                sha256 = expectedSha
            )
        }
        voiceCache = result
        return result
    }

    fun available(): Boolean = loadManifest() != null

    fun contains(id: Int): Boolean = id in FIRST_ID until FIRST_ID + VOICE_COUNT

    private fun voice(id: Int): Voice? =
        loadManifest()?.getOrNull(id - FIRST_ID)

    fun info(id: Int): VintagePresetInfo? = voice(id)?.let {
        VintagePresetInfo(
            it.id,
            it.name,
            it.padLabel,
            MACHINE,
            it.family,
            it.muteGroup,
            0f,
            it.decayMs
        )
    }

    fun drumVoice(id: Int): DrumVoice? = voice(id)?.drumVoice

    fun generateKit(activePadIndices: Set<Int>, checkCancelled: () -> Unit): List<KitPad> {
        val voices = loadManifest() ?: error("E-mu SP-12 verified factory WAV bank is not packaged")
        return voices.mapIndexed { index, voice ->
            checkCancelled()
            val patch = VintageDrumPatch(presetId = voice.id, machineId = MACHINE, level = 1f)
            KitPad(
                padIndex = index,
                name = voice.padLabel,
                pcm = if (index in activePadIndices) {
                    VintageDrumSynth.render(patch, checkCancelled = checkCancelled)
                } else ShortArray(0),
                muteGroup = voice.muteGroup,
                vintageDrumPatch = patch
            )
        }
    }

    fun render(patch: VintageDrumPatch, sampleRate: Int, checkCancelled: () -> Unit): FloatArray {
        val voice = requireNotNull(voice(patch.presetId))
        val sample = samples.computeIfAbsent(voice.id) {
            val wavBytes = if (voice.privateFile != null) {
                val file = voice.privateFile
                if (!file.isFile) error("Missing private E-mu SP-12 WAV: ${file.path}")
                file.readBytes()
            } else {
                val path = "/old/sp12/${voice.resource}"
                checkNotNull(javaClass.getResourceAsStream(path)) {
                    "Missing verified E-mu SP-12 WAV: $path"
                }.use { it.readBytes() }
            }
            val sourceName = voice.privateFile?.path ?: "/old/sp12/${voice.resource}"
            if (voice.sha256 != null && sha256(wavBytes) != voice.sha256) {
                error("E-mu SP-12 WAV checksum mismatch: $sourceName")
            }
            val riff = checkNotNull(
                WavFileDecoder.readRiff(wavBytes.inputStream(), 64 * 1024 * 1024) {
                    checkCancelled()
                }
            ) { "Invalid E-mu SP-12 WAV: $sourceName" }
            val decoded = checkNotNull(
                WavFileDecoder.decodeAtSourceRate(riff) { checkCancelled() }
            ) { "Invalid E-mu SP-12 WAV: $sourceName" }
            check(decoded.channels == 1) { "E-mu SP-12 WAV must be mono: $sourceName" }
            val pcm = FloatArray(decoded.pcmData.size) { index ->
                if ((index and 4095) == 0) checkCancelled()
                decoded.pcmData[index] / 32768f
            }
            Sample(pcm, decoded.sampleRate)
        }
        val tunedClock = (sample.playbackHz * 2.0.pow(patch.pitchSemitones / 12.0)).toInt()
        val audio = WavFileDecoder.resampleFloat(
            sample.pcm,
            1,
            tunedClock,
            sampleRate,
            checkCancelled
        )
        if (audio.isEmpty()) return audio
        val profile = VintageDacDsp.DacProfile(
            cutoffHz = minOf(10_800f, tunedClock * 0.42f),
            poles = 4,
            resonance = 0.12f,
            drive = 0.12f,
            asymmetry = 0.015f,
            eqFreqHz = 165f,
            eqGainDb = 0.8f,
            eqQ = 0.9f
        )
        VintageDacDsp.processMachineDacInPlace(audio, sampleRate, profile)
        val peak = audio.maxOfOrNull { abs(it) } ?: 0f
        val gain = if (peak * patch.level > 0.94f) 0.94f / peak * patch.level else patch.level
        val out = OfflineFloatAdmission.floats(audio.size) { audio[it] * gain }
        VintageDacDsp.applyCosineEdgeFadesInPlace(
            out,
            sampleRate,
            attackFadeMs = 0.35f,
            releaseFadeMs = 3.5f
        )
        return out
    }
}
