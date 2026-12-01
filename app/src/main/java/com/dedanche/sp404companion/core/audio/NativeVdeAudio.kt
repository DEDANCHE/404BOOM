package com.dedanche.sp404companion.core.audio

/**
 * JNI bridge to the native C++17 VintageDrumEngine compiled into `libboom_audio.so`.
 * Gracefully reports `isAvailable = false` on host JVM unit-test runs where Android `.so`
 * is absent so VintageDrumSynth can fall back cleanly without UnsatisfiedLinkError.
 */
internal object NativeVdeAudio {
    val isAvailable: Boolean = try {
        System.loadLibrary("boom_audio")
        true
    } catch (_: Throwable) {
        false
    }

    external fun nativeGetPresetCount(): Int
    external fun nativeGetPresetName(presetId: Int): String
    external fun nativeGetPresetMachine(presetId: Int): Int
    external fun nativeGetPresetFamily(presetId: Int): Int
    external fun nativeGetPresetChokeGroup(presetId: Int): Int
    external fun nativeRenderPreset(
        presetId: Int,
        sampleRateHz: Float,
        mode: Int,
        styleId: Int,
        modernParams: FloatArray,
        velocity: Float,
        pan: Float,
        seed: Int,
        maxFrames: Int,
        outStereo: Boolean
    ): ShortArray?

    external fun nativeRenderPresetFloat(
        presetId: Int,
        sampleRateHz: Float,
        mode: Int,
        styleId: Int,
        modernParams: FloatArray,
        velocity: Float,
        pan: Float,
        seed: Int,
        maxFrames: Int,
        outStereo: Boolean
    ): FloatArray?
}
