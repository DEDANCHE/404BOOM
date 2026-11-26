package com.dedanche.sp404companion.core.audio
import kotlin.random.Random
import kotlin.math.*
fun main(args:Array<String>) {
 println("engine,genre,pad,velocity,peak,rms,centroidHz,dominantHz,clipped")
 fun audit(engine:String,genre:String,pads:List<KitPad>) {
 check(pads.size==16)
 for(p in pads) for(v in listOf(32,64,96,127)) {
 val x=when {
 p.drumPatch!=null -> DrumSynth.render(p.drumPatch!!,velocity=v)
 p.fmPatch!=null -> FmDrumSynth.render(p.fmPatch!!,velocity=v)
 p.modalPatch!=null -> ModalDrumSynth.render(p.modalPatch!!,velocity=v)
 p.chipPatch!=null -> ChipDrumSynth.render(p.chipPatch!!,velocity=v)
 p.additivePatch!=null -> AdditiveDrumSynth.render(p.additivePatch!!,velocity=v)
 p.percPatch!=null -> HandPercSynth.render(p.percPatch!!,velocity=v)
 p.membranePatch!=null -> MembraneDrumSynth.renderPad(p.membranePatch!!,velocity=v)
 p.africanPercPatch!=null -> AfricanPercSynth.renderPad(p.africanPercPatch!!,velocity=v)
 p.sub808Patch!=null -> Sub808Synth.render(p.sub808Patch!!,overrideNote=p.sub808Patch!!.rootNote,velocity=v,fromNote=p.sub808Patch!!.glideFromNote)
 else -> error("Missing patch")
 }
 check(x.isNotEmpty())
 val n=8192; val re=DoubleArray(n); val im=DoubleArray(n)
 for(i in 0 until n) re[i]=x.getOrElse(i){0}.toDouble()*(0.5-0.5*cos(2*PI*i/(n-1)))
 var j=0; for(i in 1 until n){var b=n shr 1; while(j and b !=0){j=j xor b;b=b shr 1};j=j xor b;if(i<j){val t=re[i];re[i]=re[j];re[j]=t}}
 var len=2;while(len<=n){for(k in 0 until n step len)for(i in 0 until len/2){val a=-2*PI*i/len;val l=k+i;val r=l+len/2;val u=re[r]*cos(a)-im[r]*sin(a);val w=re[r]*sin(a)+im[r]*cos(a);re[r]=re[l]-u;im[r]=im[l]-w;re[l]+=u;im[l]+=w};len*=2}
 val power=(1 until n/2).sumOf{re[it]*re[it]+im[it]*im[it]};val centroid=(1 until n/2).sumOf{it*(re[it]*re[it]+im[it]*im[it])} / power * DrumSynth.SAMPLE_RATE/n

 val dominant=(1 until n/2).maxByOrNull{re[it]*re[it]+im[it]*im[it]}!! * DrumSynth.SAMPLE_RATE.toDouble()/n
 println("$engine,$genre,${p.padIndex},$v,${x.maxOf{abs(it.toInt())}},${sqrt(x.sumOf{it.toDouble()*it}/x.size)},$centroid,$dominant,${x.count{abs(it.toInt())>=32767}}")
 }
 }
 if(args.isEmpty() || "VA" in args) audit("VA","SHATTA",KitGenerator.generateRandomKit(KitFlavor.SHATTA, random=Random(17)))
 if(args.isEmpty() || "VA" in args) audit("VA","BELE",KitGenerator.generateRandomKit(KitFlavor.BELE, random=Random(17)))
 if(args.isEmpty() || "VA" in args) audit("VA","GWO_KA",KitGenerator.generateRandomKit(KitFlavor.GWO_KA, random=Random(17)))
 if(args.isEmpty() || "FM" in args) audit("FM","SHATTA",FmKitGenerator.generateRandomFmKit(FmDrumGenre.SHATTA, random=Random(17)))
 if(args.isEmpty() || "FM" in args) audit("FM","BELE",FmKitGenerator.generateRandomFmKit(FmDrumGenre.BELE, random=Random(17)))
 if(args.isEmpty() || "FM" in args) audit("FM","GWO_KA",FmKitGenerator.generateRandomFmKit(FmDrumGenre.GWO_KA, random=Random(17)))
 if(args.isEmpty() || "MDL" in args) audit("MDL","SHATTA",ModalKitGenerator.generateRandomModalKit(ModalDrumGenre.SHATTA, random=Random(17)))
 if(args.isEmpty() || "MDL" in args) audit("MDL","BELE",ModalKitGenerator.generateRandomModalKit(ModalDrumGenre.BELE, random=Random(17)))
 if(args.isEmpty() || "MDL" in args) audit("MDL","GWO_KA",ModalKitGenerator.generateRandomModalKit(ModalDrumGenre.GWO_KA, random=Random(17)))
 if(args.isEmpty() || "ADD" in args) audit("ADD","SHATTA",AdditiveKitGenerator.generateRandomAdditiveKit(AdditiveDrumGenre.SHATTA, random=Random(17)))
 if(args.isEmpty() || "ADD" in args) audit("ADD","BELE",AdditiveKitGenerator.generateRandomAdditiveKit(AdditiveDrumGenre.BELE, random=Random(17)))
 if(args.isEmpty() || "ADD" in args) audit("ADD","GWO_KA",AdditiveKitGenerator.generateRandomAdditiveKit(AdditiveDrumGenre.GWO_KA, random=Random(17)))
 if(args.isEmpty() || "808" in args) audit("808","SHATTA",Sub808KitGenerator.generateRandom808Kit(Sub808Genre.SHATTA, random=Random(17)))
 if(args.isEmpty() || "808" in args) audit("808","BELE",Sub808KitGenerator.generateRandom808Kit(Sub808Genre.BELE, random=Random(17)))
 if(args.isEmpty() || "808" in args) audit("808","GWO_KA",Sub808KitGenerator.generateRandom808Kit(Sub808Genre.GWO_KA, random=Random(17)))
 if(args.isEmpty() || "CHP" in args) audit("CHP","SHATTA",ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.SHATTA, random=Random(17)))
 if(args.isEmpty() || "CHP" in args) audit("CHP","BELE",ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.BELE, random=Random(17)))
 if(args.isEmpty() || "CHP" in args) audit("CHP","GWO_KA",ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.GWO_KA, random=Random(17)))
 if(args.isEmpty() || "PRC" in args) audit("PRC","SHATTA",MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.SHATTA, random=Random(17)))
 if(args.isEmpty() || "PRC" in args) audit("PRC","BELE",MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.BELE, random=Random(17)))
 if(args.isEmpty() || "PRC" in args) audit("PRC","GWO_KA",MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.GWO_KA, random=Random(17)))
 if(args.isEmpty() || "LAT" in args) audit("LAT","SHATTA",HandPercSynth.generateRandomPercKit(HandPercGenre.SHATTA, random=Random(17)))
 if(args.isEmpty() || "LAT" in args) audit("LAT","BELE",HandPercSynth.generateRandomPercKit(HandPercGenre.BELE, random=Random(17)))
 if(args.isEmpty() || "LAT" in args) audit("LAT","GWO_KA",HandPercSynth.generateRandomPercKit(HandPercGenre.GWO_KA, random=Random(17)))
 if(args.isEmpty() || "AFR" in args) audit("AFR","SHATTA",AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.SHATTA, random=Random(17)))
 if(args.isEmpty() || "AFR" in args) audit("AFR","BELE",AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.BELE, random=Random(17)))
 if(args.isEmpty() || "AFR" in args) audit("AFR","GWO_KA",AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.GWO_KA, random=Random(17)))
}
