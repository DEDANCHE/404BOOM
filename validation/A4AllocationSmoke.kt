package com.dedanche.sp404companion.core.audio
import com.dedanche.sp404companion.core.usb.ExportRateConverter
fun main() {
 val a=OfflineFloatAdmission
 repeat(10) {
  a.run { a.charge(64*1024*1024,4); check(runCatching { a.run { a.floats(1) } }.isFailure) }
  a.run { check(a.floats(4){it.toFloat()}.contentEquals(floatArrayOf(0f,1f,2f,3f))) }
 }
 check(runCatching { a.run { a.charge(Int.MAX_VALUE,8) } }.isFailure)
 check(runCatching { a.run { a.charge(-1,4) } }.isFailure)
 a.run { val x=FloatArray(128){0.2f}; val y=ExportRateConverter.halfRate(ExportRateConverter.doubleRate(x,2),2); check(y.size==x.size); check(y.all { kotlin.math.abs(it-0.2f)<1e-5 }); check(ExportDspMastering.limitTruePeakFloat(y,2)===y) }
 println("23 checks passed")
}
