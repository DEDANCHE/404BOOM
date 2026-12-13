package com.dedanche.sp404companion.core.audio

// 64 master-rate frames cover the rate converter's FIR radius plus the color processor's edge fade.
const val PREVIEW_ATTACK_LOOKAHEAD = 64

interface PreparedPadPreview {
    val attacks: ShortArray
    val bytes: Long get() = attacks.size * 2L
}
