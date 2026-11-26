package com.dedanche.sp404companion.core.audio
import kotlin.math.*
import kotlin.random.Random
fun main() {
 println("seed,velocity,peak,rms,centroidHz")
 for(seed in 17..26) {
 val p=AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.SHATTA,random=Random(seed)).last().africanPercPatch!!
 for(v in listOf(32,64,96,127)) {
 val x=AfricanPercSynth.renderPad(p,v); val n=2048; val re=DoubleArray(n); val im=DoubleArray(n)
 for(i in 0 until n) re[i]=x.getOrElse(i){0}.toDouble()*(0.5-0.5*cos(2*PI*i/(n-1)))
 var j=0; for(i in 1 until n){var b=n shr 1; while(j and b !=0){j=j xor b;b=b shr 1};j=j xor b;if(i<j){val t=re[i];re[i]=re[j];re[j]=t}}
 var len=2;while(len<=n){for(k in 0 until n step len)for(i in 0 until len/2){val a=-2*PI*i/len;val l=k+i;val r=l+len/2;val u=re[r]*cos(a)-im[r]*sin(a);val w=re[r]*sin(a)+im[r]*cos(a);re[r]=re[l]-u;im[r]=im[l]-w;re[l]+=u;im[l]+=w};len*=2}
 val power=(1 until n/2).sumOf{re[it]*re[it]+im[it]*im[it]};val centroid=(1 until n/2).sumOf{it*(re[it]*re[it]+im[it]*im[it])} / power * DrumSynth.SAMPLE_RATE/n
 println("$seed,$v,${x.maxOf{abs(it.toInt())}},${sqrt(x.sumOf{it.toDouble()*it}/x.size)},$centroid")
 }
 }
}
