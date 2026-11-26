package com.dedanche.sp404companion.core.audio
fun main() {
    check(bassOversample(55.0,55.0,0.0,.5,0.0,false,false)==2)
    check(bassOversample(55.0,220.0,0.0,.5,0.0,false,false)==4)
    check(bassOversample(55.0,55.0,24.0,.5,0.0,false,false)==4)
    check(bassOversample(55.0,55.0,-24.0,.5,0.0,false,false)==2)
    check(bassOversample(55.0,55.0,0.0,0.0,0.0,false,true)==4)
    check(bassOversample(55.0,55.0,0.0,.5,0.0,true,false)==4)
    var count=6
    for (target in 16..2000 step 13) for (origin in 16..2000 step 17) {
        val low=bassOversample(target.toDouble(),origin.toDouble(),0.0,.5,0.0,false,false)
        val high=bassOversample(target.toDouble(),origin.toDouble(),24.0,.5,0.0,false,false)
        check(high>=low); count++
    }
    println("$count checks passed")
}
