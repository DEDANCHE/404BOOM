package com.dedanche.sp404companion.core.audio
fun main() {
 val ids = listOf("LEWOZ","TOUMBLACK","KALADJA","GRAJ","WOULE","MENDE","PADJANBEL","BELE_DOU","BELE_PIK")
 val patterns=ids.map { CaribbeanGrooves.pattern(it) }
 check(patterns.map { it.steps }.distinct().size==9)
 for(p in patterns){check(p.steps.size==16); check(p.steps.flatten().all{it in 0..13}); check(p.steps.all{it.distinct()==it}); check(CaribbeanGrooves.isCaribbean(p)); println("${p.name}: ${p.steps.sumOf{it.size}} hits OK")}
}
