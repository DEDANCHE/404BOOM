package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main(){
 for(rate in listOf(48000,96000)) OfflineRenderRate.at(rate){
 for(g in ModalGeometry.entries) for(e in ModalExciter.entries){
 val p=ModalDrumPatch(DrumVoice.PERC,220f,220f,geometry=g,exciter=e)
 val start=System.nanoTime(); val a=ModalVoiceRenderer.renderFloat(p,100){}; val ms=(System.nanoTime()-start)/1e6
 val b=ModalVoiceRenderer.renderFloat(p,100){}
 check(a.isNotEmpty() && a.all{it.isFinite()} && a.contentEquals(b)); val peak=a.maxOf{abs(it)}; check(peak>0 && peak<=1.01f)
 println("$rate,$g,$e,${a.size},$peak,$ms")
 }
 }
}
