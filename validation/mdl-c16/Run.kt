package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main(args: Array<String>){
 if (args.firstOrNull() == "probe") { probe(); return }
 for(rate in listOf(48000,96000).filter { args.isEmpty() || it.toString() == args[0] }) OfflineRenderRate.at(rate){
 for(g in ModalGeometry.entries) for(e in ModalExciter.entries){
 val p=ModalDrumPatch(DrumVoice.PERC,220f,220f,geometry=g,exciter=e)
 val start=System.nanoTime(); val a=ModalVoiceRenderer.renderFloat(p,100){}; val ms=(System.nanoTime()-start)/1e6
 val b=ModalVoiceRenderer.renderFloat(p,100){}
 check(a.isNotEmpty() && a.all{it.isFinite()} && a.contentEquals(b)); val peak=a.maxOf{abs(it)}; check(peak>0 && peak<=1.01f)
 java.io.File("validation/mdl-c16/$rate-$g-$e.f32").outputStream().use { out -> val buf=java.nio.ByteBuffer.allocate(a.size*4).order(java.nio.ByteOrder.LITTLE_ENDIAN); a.forEach{buf.putFloat(it)}; out.write(buf.array()) }
 println("$rate,$g,$e,${a.size},$peak,$ms")
 }
 }
}
