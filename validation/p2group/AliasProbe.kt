package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main(){
 println("rate,oversample,filter,input_hz,fold_hz,gain_db")
 for(rate in listOf(48000,96000)) for(os in listOf(2,4)) for(filter in AntiAliasFilter.entries) for(ratio in listOf(.1,.4,.49,.51,.6,.75,.9,1.1,1.4,1.75).filter{it<os/2.0}){
 val f=rate*ratio; val fold=abs(f-round(f/rate)*rate); val p=PostChainProcessor(0.0,DriveCharacter.CLEAN,VintageMode.CLEAN_16BIT,filter,rate,os); var re=0.0;var im=0.0;var n=0
 for(t in 0 until rate*os/5){if(p.step(t,.01*sin(2*PI*f*t/(rate*os))) && t>=rate*os/10){val phase=2*PI*fold*n/rate;re+=p.outputSample*cos(phase);im+=p.outputSample*sin(phase);n++}}
 val db=20*log10(maxOf(1e-15,2*hypot(re,im)/n/.01));check(db.isFinite());println("$rate,$os,$filter,$f,$fold,$db")
 }
}
