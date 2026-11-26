package com.dedanche.sp404companion.core.audio

/** Provisional instrument targets, not measured acoustic references. */
internal object CaribbeanVoicing {
    data class Voice(val name: String, val hz: Float, val decay: Float, val kind: Int, val stroke: Int)
    fun specs(bele: Boolean): List<Voice> {
        fun drum(name: String, hz: Float) = listOf(
            Voice("$name Bass", hz, 285f, 0, 0), Voice("$name Open", hz*1.16f, 255f, 0, 0),
            Voice("$name Slap", hz*1.30f, 92f, 0, 1), Voice("$name Mute", hz, 48f, 0, 2))
        return if (bele) drum("Tanbou", 105f) + listOf(
            Voice("Tanbou Heel", 105f, 260f, 0, 3), Voice("Tanbou Bend", 125f, 220f, 0, 3),
            Voice("Tanbou Ghost", 110f, 55f, 0, 2), Voice("Tanbou Edge", 145f, 90f, 0, 1)) +
            List(8) { i -> Voice("Tibwa ${i+1}", 780f+i*65f, 55f+i*5f, 1, i%3) }
        else drum("Boula 1", 85f) + drum("Boula 2", 105f) + drum("Makè", 165f) + listOf(
            Voice("Chacha Forward", 1200f, 145f, 2, 0), Voice("Chacha Short", 1450f, 58f, 2, 2),
            Voice("Tibwa Low", 820f, 65f, 1, 0), Voice("Tibwa High", 1150f, 50f, 1, 1))
    }
}
