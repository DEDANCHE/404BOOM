import com.dedanche.sp404companion.core.usb.ExportRateConverter
fun main() {
 var n=0
 for (ch in 1..2) for (size in listOf(0,1,2,33,128)) for (v in listOf(Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY,Float.MAX_VALUE,0.25f)) {
  val x=FloatArray(size*ch){if(it%3==0)v else 0.1f}
  val a=ExportRateConverter.doubleRate(x,ch); val b=ExportRateConverter.halfRate(x,ch)
  check(a.size==size*ch*2 && b.size==(size/2+size%2)*ch)
  check(a.all{it.isFinite()} && b.all{it.isFinite()}); n++
 }
 println("PASS $n rate conversion cases")
}
