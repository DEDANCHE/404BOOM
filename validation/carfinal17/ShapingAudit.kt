package com.dedanche.sp404companion.core.audio
import kotlin.random.Random
import kotlin.math.*
fun main(args: Array<String>) {
 println("engine,genre,pad,mode,tail,velocity,frames,peak,rms,dc,centroid_hz,attack_ms")
 fun audit(engine:String, genre:String, pads:List<KitPad>) {
 if(args.isNotEmpty() && engine !in args) return
 for(mode in KitDynamicsMode.entries) for(tail in TailLimitMode.entries) {
 val cfg=KitShapingConfig(mode,tail,17)
 for(p in pads) {
 val (x,ch)=KitShaper.resolvePadFloatForExport(p,pads,cfg,false,sampleRate=48000)
 check(ch==1 && x.isNotEmpty() && x.all{it.isFinite()})
 val peak=x.maxOf{abs(it)}; check(peak>0 && peak<=1f)
 check(tail.maxSeconds==null || x.size <= (tail.maxSeconds!!*48000).toInt()+1)
 val rms=sqrt(x.sumOf{it.toDouble()*it}/x.size)
 val n=256; var power=0.0; var weighted=0.0
 for(k in 1..n/2) { var re=0.0; var im=0.0; for(i in 0 until minOf(n,x.size)) { val a=2*PI*k*i/n; val w=x[i]*(0.5-0.5*cos(2*PI*i/(n-1))); re+=w*cos(a); im-=w*sin(a) }; val e=re*re+im*im; power+=e; weighted+=e*k*48000/n }
 val attack=x.indexOfFirst{abs(it)>=peak*0.9f}/48.0
 println("$engine,$genre,${p.padIndex},$mode,$tail,configured,${x.size},$peak,$rms,${x.average()},${if(power>0) weighted/power else 0.0},$attack")
 }
 }
 }
 audit("VA","SHATTA",KitGenerator.generateRandomKit(KitFlavor.SHATTA, random=Random(17)))
 audit("VA","BELE",KitGenerator.generateRandomKit(KitFlavor.BELE, random=Random(17)))
 audit("VA","GWO_KA",KitGenerator.generateRandomKit(KitFlavor.GWO_KA, random=Random(17)))
 audit("FM","SHATTA",FmKitGenerator.generateRandomFmKit(FmDrumGenre.SHATTA, random=Random(17)))
 audit("FM","BELE",FmKitGenerator.generateRandomFmKit(FmDrumGenre.BELE, random=Random(17)))
 audit("FM","GWO_KA",FmKitGenerator.generateRandomFmKit(FmDrumGenre.GWO_KA, random=Random(17)))
 audit("MDL","SHATTA",ModalKitGenerator.generateRandomModalKit(ModalDrumGenre.SHATTA, random=Random(17)))
 audit("MDL","BELE",ModalKitGenerator.generateRandomModalKit(ModalDrumGenre.BELE, random=Random(17)))
 audit("MDL","GWO_KA",ModalKitGenerator.generateRandomModalKit(ModalDrumGenre.GWO_KA, random=Random(17)))
 audit("ADD","SHATTA",AdditiveKitGenerator.generateRandomAdditiveKit(AdditiveDrumGenre.SHATTA, random=Random(17)))
 audit("ADD","BELE",AdditiveKitGenerator.generateRandomAdditiveKit(AdditiveDrumGenre.BELE, random=Random(17)))
 audit("ADD","GWO_KA",AdditiveKitGenerator.generateRandomAdditiveKit(AdditiveDrumGenre.GWO_KA, random=Random(17)))
 audit("808","SHATTA",Sub808KitGenerator.generateRandom808Kit(Sub808Genre.SHATTA, random=Random(17)))
 audit("808","BELE",Sub808KitGenerator.generateRandom808Kit(Sub808Genre.BELE, random=Random(17)))
 audit("808","GWO_KA",Sub808KitGenerator.generateRandom808Kit(Sub808Genre.GWO_KA, random=Random(17)))
 audit("CHP","SHATTA",ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.SHATTA, random=Random(17)))
 audit("CHP","BELE",ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.BELE, random=Random(17)))
 audit("CHP","GWO_KA",ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.GWO_KA, random=Random(17)))
 audit("PRC","SHATTA",MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.SHATTA, random=Random(17)))
 audit("PRC","BELE",MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.BELE, random=Random(17)))
 audit("PRC","GWO_KA",MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.GWO_KA, random=Random(17)))
 audit("LAT","SHATTA",HandPercSynth.generateRandomPercKit(HandPercGenre.SHATTA, random=Random(17)))
 audit("LAT","BELE",HandPercSynth.generateRandomPercKit(HandPercGenre.BELE, random=Random(17)))
 audit("LAT","GWO_KA",HandPercSynth.generateRandomPercKit(HandPercGenre.GWO_KA, random=Random(17)))
 audit("AFR","SHATTA",AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.SHATTA, random=Random(17)))
 audit("AFR","BELE",AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.BELE, random=Random(17)))
 audit("AFR","GWO_KA",AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.GWO_KA, random=Random(17)))
}
