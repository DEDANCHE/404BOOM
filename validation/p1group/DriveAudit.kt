package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main(){
 println("character,note,drive,peak,fullscale,h2_db,h3_db,dc")
 for(c in DriveCharacter.values()) for(n in listOf(24,36,48,60)) for(d in listOf(0f,.25f,.5f,.75f,1f)){
 val p=Sub808Patch(rootNote=n,punchSemi=0f,drive=d,driveCharacter=c,secondHarmonic=0f,attackMs=5f,decayMs=900f,releaseMs=150f)
 val x=Sub808Synth.render(p); val peak=x.maxOf{abs(it.toInt())}; check(peak>0)
 val hz=Sub808Synth.noteToHz(n); val a=4800; val b=minOf(x.size,28800); check(b>a)
 fun mag(k:Int):Double {var re=0.0;var im=0.0;for(i in a until b){val w=.5-.5*cos(2*PI*(i-a)/(b-a-1));val t=2*PI*k*hz*i/48000;re+=x[i]*w*cos(t);im+=x[i]*w*sin(t)};return hypot(re,im)}
 val f=mag(1);check(f>0);val h2=20*log10(maxOf(1e-12,mag(2)/f));val h3=20*log10(maxOf(1e-12,mag(3)/f));check(h2.isFinite()&&h3.isFinite());println("$c,$n,$d,$peak,${x.count{abs(it.toInt())>=32767}},$h2,$h3,${x.average()}")
 }
}
