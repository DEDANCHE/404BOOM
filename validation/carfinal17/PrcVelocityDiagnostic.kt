package com.dedanche.sp404companion.core.audio
import kotlin.random.Random
import kotlin.math.*
fun main() {
 println("seed,velocity,frames,peak,rms,energy,fixed120msRms")
 for(seed in listOf(17,1,2,3,4,5,6,7,8,9)) {
 val p=MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.BELE,random=Random(seed)).first{it.padIndex==8}.membranePatch!!
 for(v in listOf(32,64,96,127)) {
 val x=MembraneDrumSynth.renderPad(p,velocity=v)
 val e=x.sumOf{it.toDouble()*it}; val n=5760
 println("$seed,$v,${x.size},${x.maxOf{abs(it.toInt())}},${sqrt(e/x.size)},$e,${sqrt(x.take(n).sumOf{it.toDouble()*it}/n)}")
 }
 }
}
