package com.dedanche.sp404companion.core.audio
import kotlin.random.Random
import kotlin.math.*
fun main(args: Array<String>) {
 val seeds = if(args.isEmpty()) (17..26).toList() else args.map{it.toInt()}
 for(seed in seeds) {
 if(seed == seeds.first()) println("seed,engine,genre,pad,name,samples,peak,rms,clipped,dc,crest,zeroCrossRate")
 fun audit(engine:String, genre:String, pads:List<KitPad>) {
 check(pads.size==16 && pads.map{it.padIndex}.toSet()==(0..15).toSet())
 for(p in pads) { val x=p.pcm; check(x.isNotEmpty()); val peak=x.maxOf{abs(it.toInt())}; check(peak>0); val rms=sqrt(x.sumOf{it.toDouble()*it}/x.size); println("$seed,$engine,$genre,${p.padIndex},${p.name.replace(',', ' ')},${x.size},$peak,$rms,${x.count{abs(it.toInt()) >= 32767}},${x.average()},${peak/rms},${(1 until x.size).count{(x[it]<0)!=(x[it-1]<0)}.toDouble()/x.size}") }
 }
 audit("VA","SHATTA",KitGenerator.generateRandomKit(KitFlavor.SHATTA, random=Random(seed)))
 audit("VA","BELE",KitGenerator.generateRandomKit(KitFlavor.BELE, random=Random(seed)))
 audit("VA","GWO_KA",KitGenerator.generateRandomKit(KitFlavor.GWO_KA, random=Random(seed)))
 audit("FM","SHATTA",FmKitGenerator.generateRandomFmKit(FmDrumGenre.SHATTA, random=Random(seed)))
 audit("FM","BELE",FmKitGenerator.generateRandomFmKit(FmDrumGenre.BELE, random=Random(seed)))
 audit("FM","GWO_KA",FmKitGenerator.generateRandomFmKit(FmDrumGenre.GWO_KA, random=Random(seed)))
 audit("MDL","SHATTA",ModalKitGenerator.generateRandomModalKit(ModalDrumGenre.SHATTA, random=Random(seed)))
 audit("MDL","BELE",ModalKitGenerator.generateRandomModalKit(ModalDrumGenre.BELE, random=Random(seed)))
 audit("MDL","GWO_KA",ModalKitGenerator.generateRandomModalKit(ModalDrumGenre.GWO_KA, random=Random(seed)))
 audit("ADD","SHATTA",AdditiveKitGenerator.generateRandomAdditiveKit(AdditiveDrumGenre.SHATTA, random=Random(seed)))
 audit("ADD","BELE",AdditiveKitGenerator.generateRandomAdditiveKit(AdditiveDrumGenre.BELE, random=Random(seed)))
 audit("ADD","GWO_KA",AdditiveKitGenerator.generateRandomAdditiveKit(AdditiveDrumGenre.GWO_KA, random=Random(seed)))
 audit("808","SHATTA",Sub808KitGenerator.generateRandom808Kit(Sub808Genre.SHATTA, random=Random(seed)))
 audit("808","BELE",Sub808KitGenerator.generateRandom808Kit(Sub808Genre.BELE, random=Random(seed)))
 audit("808","GWO_KA",Sub808KitGenerator.generateRandom808Kit(Sub808Genre.GWO_KA, random=Random(seed)))
 audit("CHP","SHATTA",ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.SHATTA, random=Random(seed)))
 audit("CHP","BELE",ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.BELE, random=Random(seed)))
 audit("CHP","GWO_KA",ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.GWO_KA, random=Random(seed)))
 audit("PRC","SHATTA",MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.SHATTA, random=Random(seed)))
 audit("PRC","BELE",MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.BELE, random=Random(seed)))
 audit("PRC","GWO_KA",MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.GWO_KA, random=Random(seed)))
 audit("LAT","SHATTA",HandPercSynth.generateRandomPercKit(HandPercGenre.SHATTA, random=Random(seed)))
 audit("LAT","BELE",HandPercSynth.generateRandomPercKit(HandPercGenre.BELE, random=Random(seed)))
 audit("LAT","GWO_KA",HandPercSynth.generateRandomPercKit(HandPercGenre.GWO_KA, random=Random(seed)))
 audit("AFR","SHATTA",AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.SHATTA, random=Random(seed)))
 audit("AFR","BELE",AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.BELE, random=Random(seed)))
 audit("AFR","GWO_KA",AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.GWO_KA, random=Random(seed)))
}
}
