package com.dedanche.sp404companion.core.audio
import com.dedanche.sp404companion.core.usb.*
import kotlin.system.measureNanoTime
fun main() {
 val x=FloatArray(192000){ kotlin.math.sin(it*0.017).toFloat() }
 val old={BaselineRateConverter.halfRate(x,2)}; val new={ExportRateConverter.halfRate(x,2)}
 check(old().contentEquals(new()))
 repeat(8){old();new()}
 val a=mutableListOf<Long>();val b=mutableListOf<Long>()
 repeat(20){if(it%2==0){a+=measureNanoTime{old()};b+=measureNanoTime{new()}}else{b+=measureNanoTime{new()};a+=measureNanoTime{old()}}}
 println("Bit-exact stereo; median baseline ms=${a.sorted()[10]/1e6}, current ms=${b.sorted()[10]/1e6}; 20 paired runs")
}
