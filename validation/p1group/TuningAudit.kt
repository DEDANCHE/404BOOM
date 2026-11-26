package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main(){
 println("note,target,measured,cents,dc,peak")
 for(n in 12..84){
 val p=Sub808Patch(rootNote=n,punchSemi=0f,drive=0f,secondHarmonic=0f,attackMs=5f,decayMs=900f,releaseMs=150f)
 val x=Sub808Synth.render(p); val a=4800; val b=minOf(x.size,28800); val crossings=mutableListOf<Double>()
 for(i in a+1 until b) if(x[i-1]<0 && x[i]>=0) crossings.add(i-1-x[i-1].toDouble()/(x[i]-x[i-1]))
 check(crossings.size>=2); val hz=48000.0*(crossings.size-1)/(crossings.last()-crossings.first()); val target=Sub808Synth.noteToHz(n); val cents=1200*ln(hz/target)/ln(2.0); val peak=x.maxOf{abs(it.toInt())}; check(peak in 1..32766); println("$n,$target,$hz,$cents,${x.average()},$peak"); check(abs(cents)<15)
 }
}
