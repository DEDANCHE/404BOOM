package com.dedanche.sp404companion.core.audio
import kotlin.math.*
import kotlin.random.Random
fun main(args:Array<String>){
 println("engine,genre,seed,pad,frames48,frames96,t30_extrapolated48,t30_extrapolated96,peak48,peak96,ms48,ms96")
 var count=0
 fun audit(engine:String,g:String,seed:Int,pads:List<KitPad>){
 if(g != args[2]) return
 val cfg=KitShapingConfig(KitDynamicsMode.HARD_127,TailLimitMode.FULL,seed)
 fun decay(x:FloatArray,rate:Int):Double {
 val w=rate/1000; val e=DoubleArray((x.size+w-1)/w); for(i in x.indices) e[i/w]+=x[i].toDouble()*x[i]/rate
 for(i in e.lastIndex-1 downTo 0) e[i]+=e[i+1]
 val top=e[0]; if(top<=0.0) return 0.0
 var n=0; var sx=0.0; var sy=0.0; var sxx=0.0; var sxy=0.0
 for(i in e.indices){val db=10*log10(e[i]/top); if(db in -35.0..-5.0){val t=i*0.001;n++;sx+=t;sy+=db;sxx+=t*t;sxy+=t*db}}
 val slope=(n*sxy-sx*sy)/(n*sxx-sx*sx); return if(n>2 && slope.isFinite() && slope<0) -60/slope else Double.NaN
 }
 for(p in pads){ val t=System.nanoTime(); val x=KitShaper.resolvePadFloatForExport(p,pads,cfg,false,sampleRate=48000).first; val u=System.nanoTime(); val y=KitShaper.resolvePadFloatForExport(p,pads,cfg,false,sampleRate=96000).first; val v=System.nanoTime(); check(x.isNotEmpty() && y.isNotEmpty() && x.all{it.isFinite()} && y.all{it.isFinite()}); println("$engine,$g,$seed,${p.padIndex},${x.size},${y.size},${decay(x,48000)},${decay(y,96000)},${x.maxOf{abs(it)}},${y.maxOf{abs(it)}},${(u-t)/1e6},${(v-u)/1e6}");count++ }
 }
 for(seed in listOf(args[1].toInt())) {
 if(args[0]=="MDL") for(g in ModalDrumGenre.entries.filter{it.name!="ANY"}) audit("MDL",g.name,seed,ModalDrumSynth.generateRandomModalKit(g,random=Random(seed)))
 if(args[0]=="PRC") for(g in MembraneDrumGenre.entries.filter{it.name!="ANY"}) audit("PRC",g.name,seed,MembraneDrumSynth.generateRandomMembraneKit(g,random=Random(seed)))
 if(args[0]=="LAT") for(g in HandPercGenre.entries.filter{it.name!="ANY"}) audit("LAT",g.name,seed,HandPercSynth.generateRandomPercKit(g,random=Random(seed)))
 if(args[0]=="AFR") for(g in AfricanPercGenre.entries.filter{it.name!="ANY"}) audit("AFR",g.name,seed,AfricanPercSynth.generateRandomAfricanPercKit(g,random=Random(seed)))
 if(args[0]=="ASI") for(g in AsianPercGenre.entries.filter{it.name!="ANY"}) audit("ASI",g.name,seed,AsianPercSynth.generateRandomAsianPercKit(g,random=Random(seed)))
 if(args[0]=="MLT") for(g in MalletGenre.entries.filter{it.name!="ANY"}) audit("MLT",g.name,seed,MalletBarSynth.generateRandomMalletKit(g,random=Random(seed)))
 };System.err.println("PASS $count renders")
}
