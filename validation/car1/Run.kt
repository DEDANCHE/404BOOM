package com.dedanche.sp404companion.core.audio
import kotlin.random.Random
import kotlin.math.abs
fun main() {
 for (g in listOf(ModalDrumGenre.BELE,ModalDrumGenre.GWO_KA)) {
  val p=CaribbeanModalProfiles.patches(g,Random(404)); check(p.size==16); check(p==CaribbeanModalProfiles.patches(g,Random(404)))
  for(rate in listOf(48000,96000)) OfflineRenderRate.at(rate) {
   for((name,patch) in p) { val a=ModalVoiceRenderer.renderFloat(patch,100){}; check(a.isNotEmpty() && a.all{it.isFinite()} && a.maxOf{abs(it)}>0); println("$g,$rate,$name,${a.size},${a.maxOf{abs(it)}},${spectralMetrics(a,rate)}") }
  }
 }
}
