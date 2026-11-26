import com.dedanche.sp404companion.core.audio.*
fun main() {
 var n=0
 for (mode in MasterColorMode.values()) {
  for (rate in listOf(48000,96000)) {
   val x=FloatArray(128){if(it%2==0) Float.MAX_VALUE else -Float.MAX_VALUE}
   check(MasterColorProcessor.processFloat(x,mode,rate).all{it.isFinite()}); n++
   val (l,r)=MasterColorProcessor.processStereoFloat(x,x,mode,rate)
   check(l.all{it.isFinite()} && r.all{it.isFinite()}); n++
  }
  for(ch in listOf(0,3,Int.MAX_VALUE,2)) {
   check(runCatching{MasterColorProcessor.processInterleaved(ShortArray(3),ch,mode,48000)}.isFailure); n++
  }
  check(runCatching{MasterColorProcessor.process(shortArrayOf(),mode){error("cancel")}}.isFailure); n++
 }
 println("PASS $n checks")
}
