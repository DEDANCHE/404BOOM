package com.dedanche.sp404companion.core.audio
fun main() { for (b in listOf(true,false)) { val v=CaribbeanVoicing.specs(b); check(v.size==16); check(v.map{it.name}.distinct().size==16); v.forEach { check(it.hz in 45f..3200f); check(it.decay in 45f..1400f) } }; println("32 voice specifications validated") }
