package com.dedanche.sp404companion.core.audio
import kotlin.random.Random
import kotlin.math.*
fun main(args: Array<String>) {
 println("engine,genre,pad,stereo,frames96,frames48,peak96,peak16,rms16")
 fun audit(engine:String, genre:String, pads:List<KitPad>) {
 if(args.isNotEmpty() && engine !in args) return
 val cfg=KitShapingConfig(KitDynamicsMode.HARD_127,TailLimitMode.FULL,17)
 for(p in pads) for(stereo in listOf(false,true)) {
 val (x,ch)=KitShaper.resolvePadFloatForExport(p,pads,cfg,stereo,sampleRate=96000)
 val (y,c)=KitShaper.resolvePadMastered16BitForExport(p,pads,cfg,stereo)
 check(ch==c && ch==(if(stereo) 2 else 1) && x.isNotEmpty() && y.isNotEmpty() && x.all{it.isFinite()})
 check(abs(x.size/ch-2*(y.size/c))<=1)
 val peak=x.maxOf{abs(it)}; val peak16=y.maxOf{abs(it.toInt())}; check(peak>0 && peak16 in 1..32766)
 println("$engine,$genre,${p.padIndex},$stereo,${x.size/ch},${y.size/c},$peak,$peak16,${sqrt(y.sumOf{it.toDouble()*it}/y.size)}")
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
