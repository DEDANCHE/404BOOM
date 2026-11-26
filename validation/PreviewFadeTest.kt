package com.dedanche.sp404companion.core.audio
fun main() {
 for(c in 1..2) for(n in listOf(0,1,2,3,4,12,24,100)) {
  val p=ShortArray(n*c){10000}; PreviewEdgeFade.apply(p,c,48000)
  if(n>0) for(k in 0 until c) {check(p[k]==0.toShort());check(p[(n-1)*c+k]==0.toShort())}
  if(n>=24) check(p[(n/2)*c]==10000.toShort())
  if(c==2) for(i in 0 until n) check(p[i*2]==p[i*2+1])
 }; println("PASS: 16 mono/stereo boundary cases")
}
