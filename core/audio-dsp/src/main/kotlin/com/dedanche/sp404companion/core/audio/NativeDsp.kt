package com.dedanche.sp404companion.core.audio

/**
 * Native C++17 DSP kernels backed by `libboom_audio.so`.
 * Falls back cleanly to Kotlin when running on host JVM unit tests.
 */
object NativeDsp {
    val available: Boolean get() = NativeBoomLibrary.isAvailable

    external fun decimateSteepToFloats(
        input: FloatArray,
        frames: Int,
        channels: Int,
        halfTaps: DoubleArray,
        radius: Int,
        output: FloatArray
    ): Boolean

    external fun decimateSteepToShorts(
        input: FloatArray,
        frames: Int,
        channels: Int,
        halfTaps: DoubleArray,
        radius: Int,
        output: ShortArray
    ): Boolean
}
