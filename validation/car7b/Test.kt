package com.dedanche.sp404companion.core.audio
fun main(){
 val ids=listOf("LEWOZ","TOUMBLACK","KALADJA","GRAJ","WOULE","MENDE","PADJANBEL","BELE_DOU","BELE_PIK")
 for(id in ids){val p=CaribbeanGrooves.pattern(id); val h=CaribbeanGrooves.performance(p); check(h==CaribbeanGrooves.performance(p)); check(h.all{it.tick in 0..1859 && it.velocity in 1..127 && it.pad in 0..15}); check(h.map{it.tick}==h.map{it.tick}.sorted()); check(h.map{it.velocity}.distinct().size>1); check(p.steps.size==16); println("$id ${h.size} expressive hits OK")}
}
