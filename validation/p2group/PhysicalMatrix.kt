package com.dedanche.sp404companion.core.audio
import kotlin.math.*
import kotlin.random.Random
fun main(args:Array<String>){
 println("engine,genre,seed,pad,peak,rms,centroid_hz,upper_band_fraction")
 var count=0
 fun audit(engine:String,g:String,seed:Int,pads:List<KitPad>){ check(pads.size==16)
 for(p in pads){ val x=p.pcm; check(x.isNotEmpty()); val peak=x.maxOf{abs(it.toInt())}; check(peak>0); val rms=sqrt(x.sumOf{it.toDouble()*it}/x.size); val n=1024; val re=DoubleArray(n); val im=DoubleArray(n); for(i in 0 until minOf(n,x.size)) re[i]=x[i]*(0.5-0.5*cos(2*PI*i/(n-1))); var j=0; for(i in 1 until n){var bit=n shr 1; while(j and bit !=0){j=j xor bit;bit=bit shr 1};j=j xor bit;if(i<j){val t=re[i];re[i]=re[j];re[j]=t}}; var len=2;while(len<=n){for(a in 0 until n step len) for(k in 0 until len/2){val b=a+k+len/2;val c=a+k;val w=-2*PI*k/len;val r=re[b]*cos(w)-im[b]*sin(w);val q=re[b]*sin(w)+im[b]*cos(w);re[b]=re[c]-r;im[b]=im[c]-q;re[c]+=r;im[c]+=q};len*=2}; var sum=0.0;var weighted=0.0;var upper=0.0;for(k in 1..n/2){val e=re[k]*re[k]+im[k]*im[k];val f=k*48000.0/n;sum+=e;weighted+=e*f;if(f>=19700)upper+=e};check(sum>0 && sum.isFinite());println("$engine,$g,$seed,${p.padIndex},$peak,$rms,${weighted/sum},${upper/sum}");count++ }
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
