package com.dedanche.sp404companion.core.audio
import kotlin.random.Random
fun main() {
 for(seed in listOf(17,91)) {
 val banks = listOf("CUICA" to CuicaBank.generate(Random(seed),(0..15).toSet()), "CLAVES_GUIRO" to ClavesGuiroBank.generate(Random(seed),(0..15).toSet())) + DrumHitBank.entries.map { it.name to it.generate(36, MusicalScale.entries.first(),Random(seed)) }
 for((name,raw) in banks) {
 val pads=KitShaper.shapeKit(raw,KitDynamicsMode.entries.first(),TailLimitMode.entries.first(),seed)
 check(pads.size==16)
 val indices=pads.map{it.padIndex}.toSet()==(0..15).toSet()
 val silent=pads.count{it.pcm.isEmpty() || it.pcm.all{v->v==0.toShort()}}
 val peaks=pads.map{p->p.pcm.maxOfOrNull{ kotlin.math.abs(it.toInt()) } ?: 0}
 println("$seed,$name,${pads.size},${peaks.max()},${peaks.count{it>=32767}},$indices,$silent")
 }
 }
}
