package com.dedanche.sp404companion.core.audio
import kotlin.math.*
import kotlin.random.Random
fun main(args:Array<String>){
 println("engine,genre,seed,pad,frames48,frames96,t60_48,t60_96,peak48,peak96,ms48,ms96")
 var count=0
 fun audit(engine:String,g:String,seed:Int,pads:List<KitPad>){
 if(g != args[2]) return
 val cfg=KitShapingConfig(KitDynamicsMode.HARD_127,TailLimitMode.FULL,seed)
 fun decay(x:FloatArray,rate:Int):Double { val w=rate/100; val e=x.asList().chunked(w).map{v->v.sumOf{it.toDouble()*it}/v.size}; val m=e.maxOrNull()!!; val start=e.indexOf(m); val end=e.indexOfLast{it>m*1e-6}; return (end-start)*0.01 }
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
