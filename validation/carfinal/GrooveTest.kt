package com.dedanche.sp404companion.core.audio
data class GroovePattern(val name:String,val swingPercent:Int,val steps:List<List<Int>>)
fun main(){
 for(id in listOf("LEWOZ","TOUMBLACK","KALADJA","GRAJ","WOULE","MENDE","PADJANBEL","BELE_DOU","BELE_PIK","BELE_DOU_VAR","LEWOZ_VAR")){
 val p=CaribbeanGrooves.pattern(id); val masks=CaribbeanGrooves.previewMasks(p); val n=masks.size
 check(n==if(id in listOf("WOULE","PADJANBEL","BELE_PIK"))12 else 16)
 for((step,pads) in p.steps.withIndex()) for(pad in pads) check(masks[((step*n+8)/16).coerceAtMost(n-1)] and (1 shl pad)!=0)
 val d=CaribbeanGrooves.previewDelays(p); check(d.size==n*16); check(d.all{it in 0..12}); check(d.any{it>0}); val v=CaribbeanGrooves.previewVelocities(p); check(v.size==n*16); check(v.all{it in 1..127}); check(v.any{it<127}); check(CaribbeanGrooves.performance(p).all{it.velocity in 1..127 && it.tick in 0..1859}); println("$id: $n subdivisions OK")
 }
 val p=GroovePattern("SHATTA",50,List(16){listOf(it)});check(CaribbeanGrooves.previewMasks(p).contentEquals(IntArray(16){1 shl it}));check(CaribbeanGrooves.previewVelocities(p).any{it<127});check(CaribbeanGrooves.previewDelays(p).any{it>0});println("SHATTA: expressive 16 steps OK")
}
