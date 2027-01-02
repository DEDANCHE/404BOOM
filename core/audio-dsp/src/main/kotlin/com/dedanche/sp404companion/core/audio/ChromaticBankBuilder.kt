package com.dedanche.sp404companion.core.audio

/**
 * Pure-JVM builder that renders a 16-pad chromatic/scale-quantized bank from a single source pad
 * using the active root note and [MusicalScale].
 */
object ChromaticBankBuilder {
    const val PAD_COUNT = 16
    const val MAX_OUTPUT_FRAMES = 48000 * 6 // 6 seconds cap per pitched pad
    private const val TRUNCATION_FADE_FRAMES = 240 // 5 ms @ 48 kHz

    private fun applyFadeOut(pcm: ShortArray, channels: Int, fadeFrames: Int) {
        val totalFrames = pcm.size / channels
        val n = minOf(fadeFrames, totalFrames)
        if (n <= 1) return
        val startFrame = totalFrames - n
        for (i in 0 until n) {
            val gain = (n - 1 - i).toFloat() / (n - 1).toFloat()
            val base = (startFrame + i) * channels
            for (c in 0 until channels) {
                pcm[base + c] = (pcm[base + c] * gain).toInt().coerceIn(-32768, 32767).toShort()
            }
        }
    }

    fun buildChromaticBank(
        sourcePad: KitPad,
        rootNote: Int,
        scale: MusicalScale,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        require(sourcePad.pcm.isNotEmpty()) { "Source pad has no audio" }
        val notes = scale.generateNotes(rootNote, count = PAD_COUNT)
        val baseNote = notes.first()
        val baseLabel = sourcePad.name.trim().ifBlank { "PAD" }.take(11)
        val chokeGroup = if (sourcePad.muteGroup > 0) sourcePad.muteGroup else 1
        val srcStereo = sourcePad.stereoPcm?.takeIf { it.size == sourcePad.pcm.size * 2 }

        return List(PAD_COUNT) { i ->
            checkCancelled()
            val semitones = (notes[i] - baseNote).toFloat()
            val noteName = Sub808Synth.noteName(notes[i])
            val monoRaw = if (semitones == 0f) {
                sourcePad.pcm.copyOf(minOf(sourcePad.pcm.size, MAX_OUTPUT_FRAMES))
            } else {
                PcmResampler.pitchShiftPcm(
                    pcm = sourcePad.pcm,
                    channels = 1,
                    semitones = semitones,
                    checkCancelled = checkCancelled,
                    maxOutputFrames = MAX_OUTPUT_FRAMES
                )
            }
            val monoTruncated = monoRaw.size >= MAX_OUTPUT_FRAMES
            if (monoTruncated) applyFadeOut(monoRaw, channels = 1, fadeFrames = TRUNCATION_FADE_FRAMES)

            val stereoPcm = srcStereo?.let { st ->
                val raw = if (semitones == 0f) {
                    st.copyOf(minOf(st.size, MAX_OUTPUT_FRAMES * 2))
                } else {
                    PcmResampler.pitchShiftPcm(
                        pcm = st,
                        channels = 2,
                        semitones = semitones,
                        checkCancelled = checkCancelled,
                        maxOutputFrames = MAX_OUTPUT_FRAMES
                    )
                }
                if (raw.size >= MAX_OUTPUT_FRAMES * 2) applyFadeOut(raw, channels = 2, fadeFrames = TRUNCATION_FADE_FRAMES)
                raw
            }?.takeIf { it.size == monoRaw.size * 2 }

            KitPad(
                padIndex = i,
                name = "$baseLabel $noteName".take(16),
                pcm = monoRaw,
                muteGroup = chokeGroup,
                stereoPcm = stereoPcm
            )
        }
    }
}
